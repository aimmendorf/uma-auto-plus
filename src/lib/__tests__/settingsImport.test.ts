import { compareImportedSettings, CUSTOM_PRESET_IMPORT_MISROUTE_MESSAGE, performSettingsImport, prepareSettingsForImport, SettingsImportDeps, ImportedProfile } from "../settingsImport"
import type { Settings } from "../../context/BotStateContext"

const SETTINGS = { general: { scenario: "URA Finale" } } as unknown as Settings

const DEFAULT_IMPLS = {
    readFile: async () => ({ settings: SETTINGS }) as { settings: Settings; profiles?: ImportedProfile[] },
    saveSettings: async () => {},
    applySettings: () => {},
    hasActiveProfile: async () => true,
    replaceAllProfiles: async () => {},
    setActiveProfileName: async () => {},
}

/**
 * A deps object where every call records that it happened (even when overridden), and every step
 * defaults to succeeding. Recording wraps the override itself, so a test can both customize behavior
 * (e.g. throw) and still see the call show up in `calls` up to the point of the throw.
 */
function makeDeps(overrides: Partial<typeof DEFAULT_IMPLS> = {}): SettingsImportDeps & { calls: string[] } {
    const calls: string[] = []
    const impls = { ...DEFAULT_IMPLS, ...overrides }

    const record =
        <A extends unknown[], R>(name: string, fn: (...args: A) => R) =>
        (...args: A): R => {
            calls.push(name)
            return fn(...args)
        }

    return {
        calls,
        readFile: record("readFile", impls.readFile),
        saveSettings: record("saveSettings", impls.saveSettings),
        applySettings: record("applySettings", impls.applySettings),
        hasActiveProfile: record("hasActiveProfile", impls.hasActiveProfile),
        replaceAllProfiles: record("replaceAllProfiles", impls.replaceAllProfiles),
        setActiveProfileName: record("setActiveProfileName", impls.setActiveProfileName),
    }
}

describe("performSettingsImport", () => {
    it("succeeds with no profiles in the file: settings are saved and applied, profiles are never touched", async () => {
        const deps = makeDeps()

        const result = await performSettingsImport(deps)

        expect(result).toEqual({ outcome: "success", message: "Settings imported.", profilesImported: 0 })
        expect(deps.calls).toEqual(["readFile", "hasActiveProfile", "saveSettings", "applySettings"])
    })

    it("succeeds with profiles: the active pointer is read before saveSettings runs, then settings are saved, then profiles are replaced, then the pointer is restored (this is the guard: read it after saveSettings instead, and it always sees no active profile, since the imported settings always carry a stripped-empty currentProfileName)", async () => {
        const profiles: ImportedProfile[] = [
            { name: "Career A", settings: {} },
            { name: "Career B", settings: {} },
        ]
        const deps = makeDeps({
            readFile: async () => ({ settings: SETTINGS, profiles }),
        })

        const result = await performSettingsImport(deps)

        expect(result).toEqual({ outcome: "success", message: "Settings imported with 2 profiles.", profilesImported: 2 })
        expect(deps.calls).toEqual(["readFile", "hasActiveProfile", "saveSettings", "applySettings", "replaceAllProfiles", "setActiveProfileName"])
    })

    it("does not point the active-profile pointer at the import when no profile was previously active", async () => {
        const deps = makeDeps({
            readFile: async () => ({ settings: SETTINGS, profiles: [{ name: "Career A", settings: {} }] }),
            hasActiveProfile: async () => false,
        })

        const result = await performSettingsImport(deps)

        expect(result.outcome).toBe("success")
        expect(deps.calls).not.toContain("setActiveProfileName")
    })

    it("an unreadable file returns failure and never touches settings or profiles (this is the guard: remove the try/catch around readFile and this fails)", async () => {
        const deps = makeDeps({
            readFile: async () => {
                throw new Error("ENOENT: no such file")
            },
        })

        const result = await performSettingsImport(deps)

        expect(result.outcome).toBe("failure")
        expect(result.message).not.toMatch(/ENOENT/)
        expect(deps.calls).toEqual(["readFile"])
    })

    it("a failed settings save returns failure without applying the settings or touching profiles", async () => {
        const deps = makeDeps({
            readFile: async () => ({ settings: SETTINGS, profiles: [{ name: "Career A", settings: {} }] }),
            saveSettings: async () => {
                throw new Error("disk full")
            },
        })

        const result = await performSettingsImport(deps)

        expect(result.outcome).toBe("failure")
        expect(result.message).not.toMatch(/disk full/)
        expect(deps.calls).toEqual(["readFile", "hasActiveProfile", "saveSettings"])
        expect(deps.calls).not.toContain("applySettings")
    })

    it(
        "a profile-write failure reports partial, and never calls any deps step that could delete the old profiles " +
            "outside of replaceAllProfiles's own atomic contract (this is the guard: performSettingsImport has no " +
            "separate delete step to call, so old profiles can only be lost if replaceAllProfiles itself is unsafe)",
        async () => {
            const deps = makeDeps({
                readFile: async () => ({ settings: SETTINGS, profiles: [{ name: "Career A", settings: {} }] }),
                replaceAllProfiles: async () => {
                    throw new Error("UNIQUE constraint failed")
                },
            })

            const result = await performSettingsImport(deps)

            expect(result).toEqual({
                outcome: "partial",
                message: "Settings imported, but your saved profiles could not be replaced and were left unchanged.",
                profilesImported: 0,
            })
            expect(result.message).not.toMatch(/UNIQUE constraint/)
            // Settings were still saved and applied; only the profile replacement failed.
            expect(deps.calls).toEqual(["readFile", "hasActiveProfile", "saveSettings", "applySettings", "replaceAllProfiles"])
            // In particular, the active-profile pointer is never touched after a failed replace.
            expect(deps.calls).not.toContain("setActiveProfileName")
        }
    )

    it(
        "restores the active-profile pointer even though saveSettings would make hasActiveProfile read back false " +
            "afterward (the real bug: an exported file's misc.currentProfileName is always stripped to \"\", so " +
            "reading the pointer after saveSettings runs always sees no active profile, whatever was active before " +
            "the import). This is the guard: read hasActiveProfile after saveSettings instead of before, and this fails",
        async () => {
            // Models the real database: a profile is active until saveSettings persists the imported
            // settings, at which point the stored currentProfileName becomes the export's stripped "".
            let settingsSaved = false
            const deps = makeDeps({
                readFile: async () => ({ settings: SETTINGS, profiles: [{ name: "Career A", settings: {} }] }),
                saveSettings: async () => {
                    settingsSaved = true
                },
                hasActiveProfile: async () => !settingsSaved,
            })

            const result = await performSettingsImport(deps)

            expect(result.outcome).toBe("success")
            expect(deps.calls).toContain("setActiveProfileName")
        }
    )

    it("a failure setting the active-profile pointer does not turn a successful import into a failure", async () => {
        const deps = makeDeps({
            readFile: async () => ({ settings: SETTINGS, profiles: [{ name: "Career A", settings: {} }] }),
            setActiveProfileName: async () => {
                throw new Error("write conflict")
            },
        })

        const result = await performSettingsImport(deps)

        expect(result.outcome).toBe("success")
        expect(result.profilesImported).toBe(1)
    })
})

describe("prepareSettingsForImport and compareImportedSettings", () => {
    const makeDefaults = (): Settings =>
        ({
            general: { scenario: "URA Finale", stopAtDates: [] },
            discord: { enableDiscordNotifications: false, discordToken: "", discordUserID: "" },
            debug: { ocrThreshold: 230, hostInputPairingCode: "" },
            misc: { currentProfileName: "", formattedSettingsString: "" },
            racing: { enableRacingPlan: false, racingPlanData: "" },
            trainingEvent: {
                ocrConfidence: 80,
                enableAutomaticOCRRetry: true,
                enableHideOCRComparisonResults: true,
                specialEventOverrides: {},
            },
            runQueue: { traineeRotation: [] },
        }) as unknown as Settings

    it("preserves secrets and bundled datasets while skipping secrets, bundled data and active profile pointer from the preview diff", () => {
        const defaults = makeDefaults()
        const current = {
            ...defaults,
            discord: { ...defaults.discord, discordToken: "secret-bot-token" },
            debug: { ...defaults.debug, hostInputPairingCode: "987654" },
            misc: { ...defaults.misc, currentProfileName: "Main Profile", formattedSettingsString: "live summary" },
            trainingEvent: {
                ...defaults.trainingEvent,
                characterEventData: { "Event A": { options: [] } },
                supportEventData: { "Support A": { options: [] } },
                scenarioEventData: { "Scenario A": { options: [] } },
            },
            racing: { ...defaults.racing, racingPlanData: "{\"live\":true}" },
        } as unknown as Settings

        // Export strips secrets, currentProfileName, formattedSettingsString, and bundled datasets.
        const exported = {
            general: { scenario: "Unity Cup" },
            trainingEvent: { characterEventData: { "Stale Event": { options: [] } } },
            profiles: [{ name: "P1", settings: {} }],
        }

        const { settings: prepared, profileCount } = prepareSettingsForImport(exported, defaults, current)
        expect(profileCount).toBe(1)
        expect(prepared.discord.discordToken).toBe("secret-bot-token")
        expect(prepared.debug.hostInputPairingCode).toBe("987654")
        expect((prepared.trainingEvent as Record<string, unknown>).characterEventData).toEqual(
            (current.trainingEvent as Record<string, unknown>).characterEventData,
        )
        expect((prepared as unknown as Record<string, unknown>).profiles).toBeUndefined()

        const changes = compareImportedSettings(current, prepared)
        expect(changes).toEqual([{ category: "general", key: "scenario", oldValue: "URA Finale", newValue: "Unity Cup" }])
    })

    it("never includes secret keys in compareImportedSettings even when passed raw unprepared settings", () => {
        const defaults = makeDefaults()
        const current = {
            ...defaults,
            discord: { ...defaults.discord, discordToken: "live-secret" },
            debug: { ...defaults.debug, hostInputPairingCode: "111222" },
        } as unknown as Settings
        const rawImported = {
            ...defaults,
            discord: { ...defaults.discord, discordToken: "" },
            debug: { ...defaults.debug, hostInputPairingCode: "" },
        } as unknown as Settings

        expect(compareImportedSettings(current, rawImported)).toEqual([])
    })

    it("applies migrations during preview preparation without mutating defaults or the parsed input", () => {
        const defaults = makeDefaults()
        const legacyExport = {
            general: { stopAtDate: "Senior Year Late Dec" },
            ocr: { ocrThreshold: 72 },
        }
        const rawSnapshot = JSON.stringify(legacyExport)

        const { settings: prepared } = prepareSettingsForImport(legacyExport, defaults, defaults)
        expect(defaults.debug.ocrThreshold).toBe(230)
        expect(defaults.general.stopAtDates).toEqual([])
        expect(JSON.stringify(legacyExport)).toBe(rawSnapshot)

        const changes = compareImportedSettings(defaults, prepared)
        expect(changes).toEqual(
            expect.arrayContaining([
                { category: "general", key: "stopAtDates", oldValue: [], newValue: ["Senior Year Late Dec"] },
                { category: "debug", key: "ocrThreshold", oldValue: 230, newValue: 72 },
            ]),
        )
        expect(changes.some((c) => c.category === "ocr" || c.key === "stopAtDate")).toBe(false)
    })

    it("compares arrays, plain objects, key order and undefined optional fields accurately", () => {
        const defaults = makeDefaults()
        const current = {
            ...defaults,
            runQueue: {
                traineeRotation: [{ inGameName: "Oguri Cap", presetKey: "Oguri Cap", scenario: "URA Finale", excludeOutfits: undefined }],
            },
            trainingEvent: { ...defaults.trainingEvent, specialEventOverrides: { a: { selectedOption: "1", requiresConfirmation: false }, b: { selectedOption: "2", requiresConfirmation: true } } },
        } as unknown as Settings
        const equivalent = {
            ...defaults,
            runQueue: {
                traineeRotation: [{ inGameName: "Oguri Cap", presetKey: "Oguri Cap", scenario: "URA Finale" }],
            },
            trainingEvent: { ...defaults.trainingEvent, specialEventOverrides: { b: { requiresConfirmation: true, selectedOption: "2" }, a: { requiresConfirmation: false, selectedOption: "1" } } },
        } as unknown as Settings
        expect(compareImportedSettings(current, equivalent)).toEqual([])

        // An array and an empty plain object are not equal.
        const arrayVsObject = {
            ...defaults,
            runQueue: { traineeRotation: {} },
        } as unknown as Settings
        expect(compareImportedSettings(defaults, arrayVsObject)).toEqual([
            { category: "runQueue", key: "traineeRotation", oldValue: [], newValue: {} },
        ])
    })

    it("rejects non-object JSON roots", () => {
        const defaults = makeDefaults()
        expect(() => prepareSettingsForImport(null, defaults, defaults)).toThrow(/JSON object/)
        expect(() => prepareSettingsForImport([], defaults, defaults)).toThrow(/JSON object/)
        expect(() => prepareSettingsForImport("text", defaults, defaults)).toThrow(/JSON object/)
    })

    it("migrates legacy Ancestors & Guides supportEventOverrides keys to Progenitors and Guides while keeping explicit new keys", () => {
        const defaults = {
            ...makeDefaults(),
            trainingEvent: {
                ...makeDefaults().trainingEvent,
                supportEventOverrides: {},
            },
        } as unknown as Settings
        const legacyExport = {
            trainingEvent: {
                supportEventOverrides: {
                    "Ancestors & Guides|A New Horizon": 1,
                    "Ancestors & Guides|Guided Path": 0,
                    "Progenitors and Guides|Guided Path": 2,
                    "Kitasan Black|Paying It Forward": 0,
                    "toString|Prototype Key": 1,
                },
            },
        }

        const { settings: prepared } = prepareSettingsForImport(legacyExport, defaults, defaults)
        expect(prepared.trainingEvent.supportEventOverrides).toEqual({
            "Progenitors and Guides|A New Horizon": 1,
            "Progenitors and Guides|Guided Path": 2,
            "Kitasan Black|Paying It Forward": 0,
            "toString|Prototype Key": 1,
        })
    })

    it("rejects custom-preset single, bundle, and bare exports in prepareSettingsForImport", () => {
        const defaults = makeDefaults()
        expect(() =>
            prepareSettingsForImport({ kind: "uma-auto-plus.custom-preset", schemaVersion: 1, preset: {} }, defaults, defaults)
        ).toThrow(CUSTOM_PRESET_IMPORT_MISROUTE_MESSAGE)
        expect(() =>
            prepareSettingsForImport({ kind: "uma-auto-plus.custom-preset-bundle", schemaVersion: 1, presets: [] }, defaults, defaults)
        ).toThrow(CUSTOM_PRESET_IMPORT_MISROUTE_MESSAGE)
        expect(() =>
            prepareSettingsForImport(
                { schemaVersion: 1, name: "Bare Ace", traineeName: "", scenario: "Grandmasters", overrides: {} },
                defaults,
                defaults
            )
        ).toThrow(CUSTOM_PRESET_IMPORT_MISROUTE_MESSAGE)
    })
})
