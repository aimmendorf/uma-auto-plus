import fs from "fs"
import path from "path"
import { transformSync } from "@babel/core"
import { defaultSettings } from "../../context/BotStateContext"
import { characterPresets } from "../../data/characterPresets"
import { DatabaseManager } from "../../lib/database"
import { buildRotationSnapshotRows, RotationEntry } from "../../lib/rotationSnapshots"
import type { CustomPreset } from "../../lib/customPresets"
import type { SqlValue, TransactionStep } from "../../lib/settingsDb"
import { identityFromRows, launchConfigIdentity, verifyLaunchConfigPersisted } from "../../lib/launchConfig"
import { applyMigrations, changedSettingsRows, convertSettingsToBatch, deepMerge, rememberPersistedRows, withBundledData } from "../../lib/settingsUtils"
import { performSettingsImport } from "../../lib/settingsImport"
import { diagnosticRequest, markDiagnosticClearedByImport, requestDiagnostic } from "../../lib/diagnosticLaunch"

// Import the real defaults without loading the provider's native styling runtime.
jest.mock("react-native-css-interop/jsx-runtime", () => jest.requireActual("react/jsx-runtime"))
// The Kotlin module behind it needs a device; the rotation tests give DatabaseManager a real SQLite database instead.
jest.mock("../../lib/settingsDb", () => ({ settingsDb: null }))

const MANAGER = path.join(process.cwd(), "src/hooks/useSettingsManager.tsx")

function callback(name: string, bindings: Record<string, unknown>) {
    const source = fs.readFileSync(MANAGER, "utf8")
    const start = source.indexOf(`    const ${name} = `)
    const end = source.indexOf("\n", source.indexOf("\n    }", start) + 1)
    if (start < 0 || end < start) throw new Error(`Missing callback ${name}`)
    const code = transformSync(`${source.slice(start, end)}\nreturn ${name}`, {
        configFile: false,
        babelrc: false,
        parserOpts: { allowReturnOutsideFunction: true },
        presets: ["@babel/preset-typescript"],
        filename: "callback.ts",
    })!.code!
    return new Function(...Object.keys(bindings), code)(...Object.values(bindings))
}

type Row = { category: string; key: string; value: unknown }

/** The settings manager's real callbacks over an in-memory settings table that the bot can also write. */
function app(database?: DatabaseManager, customPresets: readonly CustomPreset[] = []) {
    const rows: Record<string, string> = {}
    const writes: Row[][] = []
    const base = deepMerge(JSON.parse(JSON.stringify(defaultSettings)), { general: { scenario: "URA Finale" }, training: { maximumFailureChance: 20 } } as any)
    for (const row of convertSettingsToBatch(base)) rows[`${row.category}.${row.key}`] = JSON.stringify(row.value)

    const databaseManager = database ?? {
        initialize: async () => {},
        loadAllSettings: async () => {
            const out: Record<string, Record<string, unknown>> = {}
            for (const [id, value] of Object.entries(rows)) {
                const [category, key] = id.split(".")
                out[category] = { ...out[category], [key]: JSON.parse(value) }
            }
            return out
        },
        saveSettingsBatch: async (batch: Row[]) => {
            writes.push(batch)
            for (const row of batch) rows[`${row.category}.${row.key}`] = JSON.stringify(row.value)
        },
        loadSettingsRowsSnapshot: async () => Object.fromEntries(Object.entries(rows).map(([id, value]) => [id, JSON.parse(value)])),
        failStalledWriter: jest.fn(),
        getCurrentProfileName: async () => null,
        replaceAllProfiles: jest.fn(),
        setCurrentProfileName: jest.fn(),
    }
    const bsc = {
        settings: JSON.parse(JSON.stringify(defaultSettings)),
        setSettings: (next: any) => {
            bsc.settings = next
        },
        setReadyStatus: jest.fn(),
    }
    let fileText = ""
    const bindings: Record<string, unknown> = {
        bsc,
        settingsRef: {
            get current() {
                return bsc.settings
            },
        },
        hasLoadedRef: { current: false },
        persistedRef: { current: {} },
        autoSaveTimerRef: { current: null },
        databaseManager,
        customPresetsStore: { getAll: async () => [...customPresets] },
        defaultSettings,
        deepMerge,
        applyMigrations,
        convertSettingsToBatch,
        changedSettingsRows,
        rememberPersistedRows,
        withBundledData,
        buildRotationSnapshotRows,
        launchConfigIdentity,
        verifyLaunchConfigPersisted,
        identityFromRows,
        performSettingsImport,
        diagnosticRequest,
        markDiagnosticClearedByImport,
        requestDiagnostic,
        revokeSupersededDiagnostic: jest.fn(),
        FileSystem: { readAsStringAsync: async () => fileText },
        useCallback: (fn: unknown) => fn,
        startTiming: () => jest.fn(),
        logWithTimestamp: jest.fn(),
        logErrorWithTimestamp: jest.fn(),
        setIsSaving: jest.fn(),
        isSQLiteInitialized: true,
        LAUNCH_FLUSH_TIMEOUT_MS: 1000,
        setTimeout,
        clearTimeout,
    }
    bindings.saveChangedSettings = callback("saveChangedSettings", bindings)
    bindings.fixSettings = callback("fixSettings", bindings)
    bindings.loadFromJSONFile = callback("loadFromJSONFile", bindings)
    return {
        rows,
        writes,
        bsc,
        /** The bot copying a rotation slot into the live rows. */
        botApplies: (values: Record<string, unknown>) => {
            for (const [id, value] of Object.entries(values)) rows[id] = JSON.stringify(value)
        },
        setFile: (text: string) => {
            fileText = text
        },
        load: () => callback("loadSettings", bindings)(true),
        backgroundSave: () => callback("saveSettingsImmediate", bindings)(),
        saveImmediate: (settings: any) => callback("saveSettingsImmediate", bindings)(settings),
        autoSave: () => (bindings.saveChangedSettings as (s: any) => Promise<void>)(bsc.settings),
        start: () => callback("flushAndVerifyLaunchConfig", bindings)(bsc.settings),
        prepareRotation: () => callback("prepareTraineeRotation", bindings)(() => true),
        importSettings: () => callback("importSettings", bindings)("file://settings.json"),
        resetSettings: () => callback("resetSettings", bindings)(),
    }
}

const ROW_COUNT = convertSettingsToBatch(defaultSettings).length
const slot = { "general.scenario": "Grand Concert", "training.maximumFailureChance": 35 }

describe("routine settings saves write only what the player changed", () => {
    it("leaving the app after Start writes no row over the slot the bot applied", async () => {
        const a = app()
        await a.load()
        expect((await a.start()).ok).toBe(true)
        a.writes.length = 0
        a.botApplies(slot)

        await a.backgroundSave()

        expect(a.writes.flat()).toEqual([])
        expect(JSON.parse(a.rows["general.scenario"])).toBe("Grand Concert")
        expect(JSON.parse(a.rows["training.maximumFailureChance"])).toBe(35)
    })

    it("leaving the app right after loading writes no row, even when the database already holds other values", async () => {
        const a = app()
        await a.load()
        a.botApplies(slot)

        await a.backgroundSave()

        expect(a.writes.flat()).toEqual([])
        expect(JSON.parse(a.rows["general.scenario"])).toBe("Grand Concert")
    })

    it("a setting changed during a queue is saved alone, by an explicit save and by the auto-save", async () => {
        const a = app()
        await a.load()
        await a.start()
        a.writes.length = 0
        a.botApplies(slot)

        const edited = { ...a.bsc.settings, debug: { ...a.bsc.settings.debug, enableDebugMode: !a.bsc.settings.debug.enableDebugMode } }
        a.bsc.setSettings(edited)
        await a.saveImmediate(edited)
        expect(a.writes.flat().map((row) => `${row.category}.${row.key}`)).toEqual(["debug.enableDebugMode"])

        a.writes.length = 0
        a.bsc.setSettings({ ...a.bsc.settings, discord: { ...a.bsc.settings.discord, discordToken: "token" } })
        await a.autoSave()
        await a.backgroundSave()
        expect(a.writes.flat().map((row) => `${row.category}.${row.key}`)).toEqual(["discord.discordToken"])
        expect(JSON.parse(a.rows["general.scenario"])).toBe("Grand Concert")
    })

    it("the auto-save timer saves through the changed-rows path", () => {
        const source = fs.readFileSync(MANAGER, "utf8")
        const timer = source.slice(source.indexOf("autoSaveTimerRef.current = setTimeout"), source.indexOf("}, 500)"))
        expect(timer).toContain("await saveChangedSettings(settingsRef.current)")
        expect(timer).not.toContain("saveSettingsBatch")
    })
})

describe("deliberate replacements still write every row", () => {
    it("Start writes every row even when nothing changed", async () => {
        const a = app()
        await a.load()
        a.writes.length = 0
        expect((await a.start()).ok).toBe(true)
        expect(a.writes).toHaveLength(1)
        expect(a.writes[0]).toHaveLength(ROW_COUNT)
    })

    it("Reset Settings writes every row", async () => {
        const a = app()
        await a.load()
        a.writes.length = 0
        expect(await a.resetSettings()).toBe(true)
        expect(a.writes).toHaveLength(1)
        expect(a.writes[0]).toHaveLength(ROW_COUNT)
    })

    it("an import writes every row, then a background save writes none", async () => {
        const a = app()
        await a.load()
        a.setFile(JSON.stringify({ ...JSON.parse(JSON.stringify(a.bsc.settings)), general: { ...a.bsc.settings.general, scenario: "Trackblazer" } }))
        a.writes.length = 0
        expect((await a.importSettings()).outcome).toBe("success")
        expect(a.writes).toHaveLength(1)
        expect(a.writes[0]).toHaveLength(ROW_COUNT)

        a.botApplies(slot)
        a.writes.length = 0
        await a.backgroundSave()
        expect(a.writes.flat()).toEqual([])
    })

    it("loading partial legacy settings from SQLite does not mutate defaultSettings in memory", async () => {
        const defaultsBefore = JSON.stringify(defaultSettings)
        const a = app()
        for (const id of Object.keys(a.rows)) {
            if (id.startsWith("trainingEvent.") || id.startsWith("debug.")) delete a.rows[id]
        }
        a.rows["ocr.ocrConfidence"] = JSON.stringify(88)
        a.rows["ocr.ocrThreshold"] = JSON.stringify(160)

        await a.load()

        expect(a.bsc.settings.trainingEvent.ocrConfidence).toBe(88)
        expect(a.bsc.settings.debug.ocrThreshold).toBe(160)
        expect(JSON.stringify(defaultSettings)).toBe(defaultsBefore)
    })
})

describe("a trainee rotation leaves the player their own settings", () => {
    const KOTLIN = fs.readFileSync(path.join(process.cwd(), "android/app/src/main/java/com/steve1316/uma_android_automation/StartModule.kt"), "utf8").replace(/\r\n/g, "\n")
    /** The SQL text of a Kotlin constant. */
    const kotlinSql = (name: string) => {
        const text = KOTLIN.split(`const val ${name} =`)[1]?.split("\n\n")[0] ?? ""
        return [...text.matchAll(/"([^"]*)"/g)].map((part) => part[1]).join("")
    }
    const MIRRORS = [
        ...KOTLIN.split("internal val ROTATION_LIVE_MIRROR_KEYS =")[1]
            .split(")")[0]
            .matchAll(/"([^"]+)"/g),
    ].map((key) => key[1])

    const slot = (name: string, scenario: string, more: Partial<RotationEntry> = {}): RotationEntry => ({ inGameName: name, presetKey: name, scenario, ...more })
    const TWO = [slot("Mejiro Dober", "URA Finale", { supportDeckIndex: 3 }), slot("Satono Diamond", "Trackblazer")]

    const LIVE = /^(?!own_|rot\d)/

    /** One phone: a real SQLite file with the app's real load and save on it, and the bot running StartModule's statements. */
    async function phone(rotation: RotationEntry[] = TWO) {
        const { DatabaseSync } = (process as any).getBuiltinModule("node:sqlite")
        const file = new DatabaseSync(":memory:")
        file.exec(
            "CREATE TABLE settings (id INTEGER PRIMARY KEY AUTOINCREMENT, category TEXT NOT NULL, key TEXT NOT NULL, value TEXT NOT NULL, updated_at DATETIME DEFAULT CURRENT_TIMESTAMP, UNIQUE(category, key))"
        )
        const inTransaction = (work: () => void) => {
            file.exec("BEGIN")
            try {
                work()
                file.exec("COMMIT")
            } catch (error) {
                file.exec("ROLLBACK")
                throw error
            }
        }
        const database = new DatabaseManager()
        ;(database as any).db = {
            run: async (sql: string, args: SqlValue[] = []) => file.prepare(sql).run(...args),
            query: async (sql: string, args: SqlValue[] = []) => file.prepare(sql).all(...args),
            transaction: async (steps: TransactionStep[]) => inTransaction(() => steps.forEach((step) => step.rows.forEach((row) => file.prepare(step.sql).run(...row)))),
        }
        const rows = (category: RegExp): Record<string, string> =>
            Object.fromEntries(
                file
                    .prepare("SELECT category, key, value FROM settings")
                    .all()
                    .filter((row: any) => category.test(row.category))
                    .map((row: any) => [`${row.category}.${row.key}`, row.value])
            )

        let a = app(database)
        const change = async (values: Record<string, unknown>) => {
            const next = JSON.parse(JSON.stringify(a.bsc.settings))
            for (const [id, value] of Object.entries(values)) next[id.split(".")[0]][id.split(".")[1]] = value
            a.bsc.setSettings(next)
            await a.autoSave()
        }
        await a.load()
        await a.start()
        await change({
            "runQueue.enableRunQueue": true,
            "runQueue.enableTraineeRotation": rotation.length > 0,
            "runQueue.traineeRotation": rotation,
            "discord.discordToken": "secret",
            "training.maximumFailureChance": 27,
            "training.preferredDistanceOverride": "Sprint",
            "racing.preferredGrades": ["G1"],
            "trainingStatTarget.trainingMediumStatTarget_speedStatTarget": 1111,
            "general.appliedPresetTrainee": "[My Own] Trainee",
        })
        return {
            rows,
            change,
            settings: () => JSON.parse(JSON.stringify(a.bsc.settings)),
            /** Start on Home: every setting is saved, then the slots are built. */
            start: async () => {
                expect((await a.start()).ok).toBe(true)
                expect(await a.prepareRotation()).toEqual([])
            },
            /** StartModule.applyRotationSnapshot and the mirrors written after it. */
            botSwitchesTo: (index: number, version: "this" | "before the update" = "this") =>
                inTransaction(() => {
                    const prefix = `rot${index}_`
                    const slotRows = Object.entries(rows(new RegExp(`^${prefix}`)))
                    expect(slotRows.length).toBeGreaterThan(100)
                    if (version === "this") file.prepare(kotlinSql("KEEP_OWN_SETTINGS_SQL")).run(prefix.length + 1, `${prefix}*`)
                    const write = file.prepare("INSERT OR REPLACE INTO settings (category, key, value) VALUES (?, ?, ?)")
                    for (const [id, value] of slotRows) {
                        const [category, key] = id.slice(prefix.length).split(/\.(.*)/s)
                        if (category !== "debug" && !MIRRORS.includes(`${category}.${key}`)) write.run(category, key, value)
                    }
                    write.run("general", "appliedRotationSupportDeckIndex", String(rotation[index].supportDeckIndex ?? 0))
                }),
            /** Versions before the skip stored the debug rows in the slots too. */
            addOldFormatRow: () => file.exec("INSERT INTO settings (category, key, value) VALUES ('ocr', 'ocrConfidence', '88')"),
            addOldDebugRow: (index: number) => file.prepare("INSERT INTO settings (category, key, value) VALUES (?, 'enableDebugMode', 'true')").run(`rot${index}_debug`),
            /** StartModule.setAppliedPresetTrainee, which every run calls, also without a switch. */
            botNamesTheTrainee: (index: number) =>
                inTransaction(() => {
                    const write = KOTLIN.split("fun setAppliedPresetTrainee(")[1].split("/** Keeps the per-rotation support deck")[0]
                    for (const [key, value] of [
                        ["appliedPresetTrainee", rotation[index].inGameName],
                        ["appliedPresetTraineeExcludes", ""],
                    ]) {
                        if (write.includes("db.execSQL(KEEP_OWN_ROW_SQL,")) file.prepare(kotlinSql("KEEP_OWN_ROW_SQL")).run("general", key)
                        file.prepare("INSERT OR REPLACE INTO settings (category, key, value) VALUES (?, ?, ?)").run("general", key, value)
                    }
                }),
            /** The app process ended, for whatever reason, and starts again. */
            restartApp: async () => {
                a = app(database)
                await a.load()
            },
            leaveApp: () => a.backgroundSave(),
        }
    }

    it("after a finished rotation the next app start shows them", async () => {
        const p = await phone()
        const own = p.settings()
        await p.start()
        p.botSwitchesTo(0)
        p.botSwitchesTo(1)
        await p.leaveApp()
        expect(p.rows(LIVE)["training.maximumFailureChance"]).not.toBe("27")

        await p.restartApp()

        expect(p.settings()).toEqual(own)
        expect(own.training.maximumFailureChance).toBe(27)
    })

    it("a queue killed in the middle resumes with its trainee's settings, from Home and from the overlay, and ends with the player's own", async () => {
        const p = await phone()
        const own = p.settings()
        await p.start()
        p.botSwitchesTo(0)
        const live = p.rows(LIVE)
        const slots = p.rows(/^rot\d/)
        await p.restartApp()
        expect(p.settings()).toEqual(own)
        expect(p.rows(LIVE)).toEqual(live)

        // The overlay's play button saves nothing first.
        p.botSwitchesTo(0)
        expect(p.rows(LIVE)).toEqual(live)
        await p.restartApp()
        expect(p.settings()).toEqual(own)

        await p.start()
        expect(p.rows(/^own_/)).toEqual({})
        expect(p.rows(/^rot\d/)).toEqual(slots)
        p.botSwitchesTo(0)
        expect(p.rows(LIVE)).toEqual(live)
        p.botSwitchesTo(1)
        await p.restartApp()
        expect(p.settings()).toEqual(own)
    })

    it("opening the app again during a career keeps the trainee's settings in play, also when old rows are converted at every load", async () => {
        const p = await phone()
        p.addOldFormatRow()
        await p.restartApp()
        const own = p.settings()
        expect(own.trainingEvent.ocrConfidence).toBe(88)
        await p.start()
        p.botSwitchesTo(0)
        const live = p.rows(LIVE)

        await p.restartApp()

        expect(p.rows(LIVE)).toEqual(live)
        expect(p.settings()).toEqual(own)
    })

    it("a setting changed during or after the rotation stays changed", async () => {
        const p = await phone()
        await p.start()
        p.botSwitchesTo(0)
        await p.change({ "training.maximumFailureChance": 31, "racing.disableRaceRetries": true })
        p.botSwitchesTo(1)
        await p.change({ "racing.preferredGrades": ["G2"] })
        const own = p.settings()

        await p.restartApp()
        expect(p.settings()).toEqual(own)

        await p.change({ "training.maximumFailureChance": 12 })
        await p.restartApp()
        expect(p.settings()).toEqual({ ...own, training: { ...own.training, maximumFailureChance: 12 } })
    })

    it("a preset picked while a trainee has more runs to play keeps its own trainee name", async () => {
        const p = await phone()
        await p.start()
        p.botSwitchesTo(0)
        p.botNamesTheTrainee(0)
        await p.change({ "general.appliedPresetTrainee": "Kitasan Black", "general.appliedPresetTraineeExcludes": "[Other] Kitasan Black", "general.scenario": "Trackblazer" })
        const own = p.settings()

        // The next run of the same slot: the name first, then the slot again because the live rows differ.
        p.botNamesTheTrainee(0)
        p.botSwitchesTo(0)
        expect(p.rows(LIVE)["general.appliedPresetTrainee"]).toBe("Mejiro Dober")

        await p.restartApp()
        expect(p.settings()).toEqual(own)
        await p.start()
        expect(p.rows(LIVE)["general.appliedPresetTrainee"]).toBe("Kitasan Black")
        const write = KOTLIN.split("fun setAppliedPresetTrainee(")[1].split("db.endTransaction()")[0]
        const order = ["db.beginTransaction()", "db.execSQL(KEEP_OWN_ROW_SQL,", '"INSERT OR REPLACE INTO settings', "db.setTransactionSuccessful()"].map((part) => write.indexOf(part))
        expect(order[0]).toBeGreaterThan(0)
        expect(order).toEqual([...order].sort((x, y) => x - y))
    })

    it("a Start with the rotation switched off plays them", async () => {
        const p = await phone()
        await p.start()
        const own = p.rows(LIVE)
        p.botSwitchesTo(1)
        await p.restartApp()

        await p.change({ "runQueue.enableTraineeRotation": false })
        await p.start()

        expect(p.rows(LIVE)).toEqual({ ...own, "runQueue.enableTraineeRotation": "false", "general.settingsRevision": p.rows(LIVE)["general.settingsRevision"] })
        expect(p.rows(/^own_/)).toEqual({})
    })

    it("a file cannot bring rows into the bot's or the put-aside categories", () => {
        const file = { general: { scenario: "Trackblazer" }, own_queueState: { active: "true" }, own_racing: { x: 1 }, rot0_general: { x: 1 }, queueState: { active: "true" } }
        expect(convertSettingsToBatch(file as any)).toEqual([{ category: "general", key: "scenario", value: "Trackblazer" }])
    })

    it("the first start after the update loads what the old version left, and the player's corrections last", async () => {
        const p = await phone()
        await p.start()
        p.botSwitchesTo(1, "before the update")
        await p.restartApp()
        // The old version overwrote the only copy, so there is nothing to bring back.
        expect(p.settings().training.maximumFailureChance).not.toBe(27)

        await p.change({ "training.maximumFailureChance": 27 })
        const own = p.settings()
        await p.start()
        p.botSwitchesTo(0)
        p.botSwitchesTo(1)
        await p.restartApp()
        expect(p.settings()).toEqual(own)
    })

    it("without a rotation nothing is put aside and nothing changes", async () => {
        const p = await phone([])
        const own = p.settings()
        await p.start()
        await p.restartApp()
        expect(p.settings()).toEqual(own)
        expect(p.rows(/^own_/)).toEqual({})
    })

    it("the copy is made once, in the transaction that replaces the rows, and holds no secret", async () => {
        const p = await phone()
        await p.start()
        p.addOldDebugRow(0)
        p.botSwitchesTo(0)
        const copy = p.rows(/^own_/)
        for (let i = 0; i < 6; i++) p.botSwitchesTo(i % 2)
        expect(p.rows(/^own_/)).toEqual(copy)
        expect(Object.keys(copy).length).toBeLessThanOrEqual(ROW_COUNT)
        expect(Object.keys(copy).filter((id) => /^own_(discord|debug|runQueue|queueState|own|rot)/.test(id))).toEqual([])

        const apply = KOTLIN.split("fun applyRotationSnapshot(")[1].split("db.setTransactionSuccessful()")[0]
        const keep = apply.indexOf('db.execSQL(KEEP_OWN_SETTINGS_SQL, arrayOf<Any>(prefix.length + 1, "$prefix*"))')
        expect(keep).toBeGreaterThan(apply.indexOf("db.beginTransaction()"))
        expect(keep).toBeLessThan(apply.indexOf("for ((category, key, value) in rows) {"))
    })

    it("no preset brings a setting that the player's own rows lack", () => {
        const known = new Set(convertSettingsToBatch(defaultSettings).map((row) => `${row.category}.${row.key}`))
        const brought = characterPresets.flatMap((preset) =>
            buildRotationSnapshotRows(defaultSettings, [{ inGameName: preset.name, presetKey: preset.name, scenario: preset.scenario }])
                .rows.map((row) => `${row.category.replace("rot0_", "")}.${row.key}`)
                .filter((id) => !known.has(id))
        )
        expect([...new Set(brought)]).toEqual([])
    })

    it("refuses an out-of-date custom preset rotation slot at Start and leaves no partial rot* rows in SQLite", async () => {
        const stalePreset: CustomPreset = {
            id: "cp_stale",
            schemaVersion: 1,
            name: "Tachyon Ace",
            traineeName: "Agnes Tachyon",
            scenario: "Grandmasters",
            overrides: {},
            createdAt: "2026-12-01T00:00:00.000Z",
            updatedAt: "2026-12-01T00:00:00.000Z",
        }
        const { DatabaseSync } = (process as any).getBuiltinModule("node:sqlite")
        const file = new DatabaseSync(":memory:")
        file.exec(
            "CREATE TABLE settings (id INTEGER PRIMARY KEY AUTOINCREMENT, category TEXT NOT NULL, key TEXT NOT NULL, value TEXT NOT NULL, updated_at DATETIME DEFAULT CURRENT_TIMESTAMP, UNIQUE(category, key))"
        )
        const database = new DatabaseManager()
        ;(database as any).db = {
            run: async (sql: string, args: SqlValue[] = []) => file.prepare(sql).run(...args),
            query: async (sql: string, args: SqlValue[] = []) => file.prepare(sql).all(...args),
            transaction: async (steps: TransactionStep[]) => {
                file.exec("BEGIN")
                try {
                    steps.forEach((step) => step.rows.forEach((row) => file.prepare(step.sql).run(...row)))
                    file.exec("COMMIT")
                } catch (error) {
                    file.exec("ROLLBACK")
                    throw error
                }
            },
        }
        const a = app(database, [stalePreset])
        await a.load()
        a.bsc.settings.runQueue.enableRunQueue = true
        a.bsc.settings.runQueue.enableTraineeRotation = true
        a.bsc.settings.runQueue.traineeRotation = [
            slot("Mejiro Dober", "URA Finale"),
            { inGameName: "Oguri Cap", presetKey: "custom:cp_stale", customPresetName: "Old Oguri Ace", scenario: "Grandmasters" },
        ]
        expect((await a.start()).ok).toBe(true)

        const missing = await a.prepareRotation()
        expect(missing).toEqual([
            {
                index: 1,
                presetKey: "custom:cp_stale",
                scenario: "Grandmasters",
                reason: "trainee_mismatch",
                displayName: "Tachyon Ace",
            },
        ])
        const rotRows = file.prepare("SELECT category, key FROM settings WHERE category GLOB 'rot[0-9]*'").all()
        expect(rotRows).toEqual([])
    })
})
