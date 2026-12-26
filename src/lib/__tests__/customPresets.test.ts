import type { Settings } from "../../context/BotStateContext"
import { characterPresets } from "../../data/characterPresets"
import {
    applyCustomPresetToSettings,
    buildCustomPresetFromSettings,
    computePresetConflictDiff,
    createCustomPresetBaseline,
    CUSTOM_PRESET_BUNDLE_KIND,
    CUSTOM_PRESET_ID_REGEX,
    CUSTOM_PRESET_SINGLE_KIND,
    deriveExcludeOutfitsFromTrainee,
    deriveInGameNameFromTrainee,
    getAppliedCustomPresetId,
    MAX_BUNDLE_PRESETS,
    MAX_IMPORT_FILE_BYTES,
    MAX_PRESET_OVERRIDES_BYTES,
    MAX_TOTAL_CUSTOM_PRESETS,
    normalizePresetNameKey,
    parseAndValidateCustomPresetImport,
    reapplyOverwrittenCustomPresetIfApplied,
    resolveImportCommitPlan,
    resolvePreset,
    sanitizeOverridesForExport,
    serializeCustomPresetBundleExport,
    serializeCustomPresetExport,
    toCustomPresetKey,
    validateCustomPreset,
    type CustomPreset,
    type CustomPresetImportPlan,
} from "../customPresets"
import { createCustomPresetsStore, type CustomPresetDbAdapter } from "../customPresetsStore"
import type { DatabaseCustomPreset } from "../database"
import { deriveExcludeOutfits, deriveInGameName, presetLine } from "../rotationSnapshots"
import { BUNDLED_DATA_KEYS, formatChange } from "../settingsUtils"

jest.mock("../settingsDb", () => ({
    get settingsDb() {
        return null
    },
}))

function makeTestSettings(): Settings {
    const baseline = createCustomPresetBaseline()
    return {
        ...baseline,
        misc: {
            enableSettingsDisplay: false,
            formattedSettingsString: "",
            enableMessageIdDisplay: false,
            currentProfileName: "",
            messageLogFontSize: 8,
            overlayButtonSizeDP: 40,
            recordDecisionData: true,
            collectDailyRewards: false,
            enableClubItemRequest: false,
            clubRequestItem: "Lowest held Winner's Sash",
            buyDailySales: false,
            enableDailyLegendRace: false,
            dailyLegendRaceLegend: "First legend that can still unlock a star",
        },
        miscDailyRace: { ensureMultiRaceOn: true, targetRace: "Moonlight Sho", targetDifficulty: "VERY_HARD" },
        miscTeamTrials: { opponentPick: "BOTTOM", maxMatchesPerSession: 5 },
        debug: { enableDebugMode: false, hostInputPairingCode: "999111" },
        discord: { enableDiscordNotifications: false, discordToken: "smoke-secret", discordUserID: "123456" },
        runQueue: { enableRunQueue: false, traineeRotation: [] },
    } as unknown as Settings
}

function createFakeCustomPresetDb() {
    let rows: DatabaseCustomPreset[] = []
    let failOnRowAt: number | null = null
    let batchTransactionCount = 0

    const cloneRows = (src: DatabaseCustomPreset[]) => src.map((r) => ({ ...r }))

    const sortRows = (src: DatabaseCustomPreset[]) =>
        [...src].sort((a, b) => {
            if (a.name_key !== b.name_key) return a.name_key < b.name_key ? -1 : 1
            if (a.scenario !== b.scenario) return a.scenario < b.scenario ? -1 : 1
            return 0
        })

    const insertInto = (target: DatabaseCustomPreset[], row: DatabaseCustomPreset) => {
        if (target.some((r) => r.id === row.id)) {
            throw new Error("UNIQUE constraint failed: custom_presets.id (code 1555 SQLITE_CONSTRAINT_PRIMARYKEY)")
        }
        if (target.some((r) => r.name_key === row.name_key && r.scenario === row.scenario)) {
            throw new Error("UNIQUE constraint failed: custom_presets.name_key, custom_presets.scenario (code 2067 SQLITE_CONSTRAINT_UNIQUE)")
        }
        target.push({ ...row })
    }

    const updateInto = (target: DatabaseCustomPreset[], row: DatabaseCustomPreset) => {
        if (target.some((r) => r.name_key === row.name_key && r.scenario === row.scenario && r.id !== row.id)) {
            throw new Error("UNIQUE constraint failed: custom_presets.name_key, custom_presets.scenario (code 2067 SQLITE_CONSTRAINT_UNIQUE)")
        }
        const existing = target.find((r) => r.id === row.id)
        if (existing) {
            existing.schema_version = row.schema_version
            existing.name = row.name
            existing.name_key = row.name_key
            existing.trainee_name = row.trainee_name
            existing.scenario = row.scenario
            existing.notes = row.notes
            existing.overrides = row.overrides
            existing.updated_at = row.updated_at
        }
    }

    const adapter: CustomPresetDbAdapter = {
        isInitialized: () => true,
        initialize: async () => {},
        getAllCustomPresets: async () => cloneRows(sortRows(rows)),
        getCustomPresetById: async (id: string) => {
            const found = rows.find((r) => r.id === id)
            return found ? { ...found } : null
        },
        saveCustomPreset: async (row: DatabaseCustomPreset) => {
            const next = cloneRows(rows)
            if (next.some((r) => r.id === row.id)) {
                updateInto(next, row)
            } else {
                insertInto(next, row)
            }
            rows = next
        },
        commitCustomPresetBatch: async (batch) => {
            batchTransactionCount += 1
            const next = cloneRows(rows)
            let rowIdx = 0
            for (const row of batch.toUpdate) {
                if (failOnRowAt !== null && rowIdx === failOnRowAt) {
                    throw new Error("simulated batch failure")
                }
                rowIdx += 1
                updateInto(next, row)
            }
            for (const row of batch.toInsert) {
                if (failOnRowAt !== null && rowIdx === failOnRowAt) {
                    throw new Error("simulated batch failure")
                }
                rowIdx += 1
                insertInto(next, row)
            }
            rows = next
        },
        deleteCustomPreset: async (id: string) => {
            rows = rows.filter((r) => r.id !== id)
        },
    }

    return {
        adapter,
        getBatchTransactionCount: () => batchTransactionCount,
        setFailOnRowAt: (idx: number | null) => {
            failOnRowAt = idx
        },
        seedRawRows: (raw: DatabaseCustomPreset[]) => {
            rows = cloneRows(raw)
        },
        toRow: (preset: CustomPreset): DatabaseCustomPreset => ({
            id: preset.id,
            schema_version: preset.schemaVersion,
            name: preset.name,
            name_key: normalizePresetNameKey(preset.name),
            trainee_name: preset.traineeName,
            scenario: preset.scenario,
            notes: preset.notes ?? "",
            overrides: JSON.stringify(preset.overrides),
            created_at: preset.createdAt,
            updated_at: preset.updatedAt,
        }),
    }
}

describe("customPresets", () => {
    it("validates, normalizes, and persists a single-preset JSON import", async () => {
        const fakeDb = createFakeCustomPresetDb()
        const store = createCustomPresetsStore(fakeDb.adapter)

        const inputJson = JSON.stringify({
            kind: "uma-auto-plus.custom-preset",
            schemaVersion: 1,
            preset: {
                name: "  Oguri Mile Ace  ",
                traineeName: "Oguri Cap (Ashen Miracle)",
                scenario: "Grand Masters",
                notes: "  Mile ace with Wisdom tail  ",
                overrides: {
                    general: { scenario: "Grandmasters", enablePopupCheck: false },
                    training: {
                        preferredDistanceOverride: "Mile",
                        statPrioritization: ["Speed", "Power", "Wit", "Stamina", "Guts"],
                        moodFloor: "great",
                    },
                    trainingStatTarget: {
                        trainingMileStatTarget_speedStatTarget: 1500,
                        trainingMileStatTarget_staminaStatTarget: 700,
                        trainingMileStatTarget_powerStatTarget: 1200,
                        trainingMileStatTarget_gutsStatTarget: 400,
                        trainingMileStatTarget_witStatTarget: 1100,
                    },
                    racing: { enableRacingPlan: false, enableMandatoryRacingPlan: false, racingPlan: "" },
                    skills: {
                        skillSpendObjective: "rank",
                        preferredRunningStyle: "pace_chaser",
                        preferredTrackDistance: "mile",
                        preferredTrackSurface: "turf",
                        plans: {
                            careerComplete: {
                                enabled: true,
                                strategy: "optimize_knapsack",
                                enableBuyInheritedUniqueSkills: true,
                                enableBuyNegativeSkills: false,
                                plan: "200741,200742,210261,210281",
                            },
                        },
                    },
                    trainingEvent: {
                        characterEventOverrides: { "Oguri Cap|Dashing through the Snow": 0 },
                        supportEventOverrides: { "Kitasan Black|Ah, Friendship": 0 },
                    },
                },
            },
        })

        const plan = parseAndValidateCustomPresetImport(inputJson, await store.getAll())
        expect(plan.ok).toBe(true)
        expect(plan.fileKind).toBe("single")
        expect(plan.globalErrors).toEqual([])
        expect(plan.entries).toHaveLength(1)

        const entry = plan.entries[0]
        expect(entry.errors).toEqual([])
        expect(entry.warnings).toEqual([])
        expect(entry.conflict).toBeNull()
        expect(entry.defaultResolution).toBe("insert")
        expect(entry.sanitized?.name).toBe("Oguri Mile Ace")
        expect(entry.sanitized?.scenario).toBe("Grandmasters")
        expect(entry.sanitized?.notes).toBe("Mile ace with Wisdom tail")
        expect(entry.sanitized?.overrides.training?.moodFloor).toBe("Great")

        const commitResult = await store.commitImportPlan(plan)
        expect(commitResult.added).toBe(1)
        expect(commitResult.updated).toBe(0)
        expect(commitResult.skipped).toBe(0)

        const persisted = await store.getAll()
        expect(persisted).toHaveLength(1)
        expect(persisted[0].id).toMatch(CUSTOM_PRESET_ID_REGEX)
        expect(persisted[0].overrides).toEqual(entry.sanitized!.overrides)
    })

    it("imports a 3-preset bundle in one transaction and rolls back atomically on failure", async () => {
        const fakeDb = createFakeCustomPresetDb()
        const existing: CustomPreset = {
            id: "cp_existing_01",
            schemaVersion: 1,
            name: "Existing Preset",
            traineeName: "Oguri Cap",
            scenario: "URA Finale",
            overrides: {},
            createdAt: "2026-12-01T00:00:00.000Z",
            updatedAt: "2026-12-01T00:00:00.000Z",
        }
        fakeDb.seedRawRows([fakeDb.toRow(existing)])
        const store = createCustomPresetsStore(fakeDb.adapter)

        const bundleJson = JSON.stringify({
            kind: CUSTOM_PRESET_BUNDLE_KIND,
            schemaVersion: 1,
            bundleName: "Three-Ace Lineup",
            presets: [
                {
                    name: "Base Oguri",
                    traineeName: "Oguri Cap",
                    scenario: "URA Finale",
                    overrides: {},
                },
                {
                    name: "Opera Medium",
                    traineeName: "T.M. Opera O (O Sole Suo!)",
                    scenario: "Grandmasters",
                    overrides: {},
                },
                {
                    name: "Tachyon TB",
                    traineeName: "Agnes Tachyon",
                    scenario: "Trackblazer",
                    overrides: {
                        trainingEvent: {
                            scenarioEventOverrides: { "Trackblazer|Ordinary? Or Full Throttle?!": 0 },
                        },
                    },
                },
            ],
        })

        const plan = parseAndValidateCustomPresetImport(bundleJson, await store.getAll())
        expect(plan.ok).toBe(true)
        expect(plan.fileKind).toBe("bundle")
        expect(plan.entries).toHaveLength(3)
        expect(plan.entries.every((e) => e.errors.length === 0)).toBe(true)

        // Failure path: inject failure on row index 1 -> atomic rollback
        fakeDb.setFailOnRowAt(1)
        await expect(store.commitImportPlan(plan)).rejects.toThrow("simulated batch failure")
        expect(await store.getAll()).toHaveLength(1)
        expect((await store.getAll())[0].id).toBe("cp_existing_01")

        // Happy path: exactly 1 batch transaction commits all 3 presets
        fakeDb.setFailOnRowAt(null)
        const txBefore = fakeDb.getBatchTransactionCount()
        const result = await store.commitImportPlan(plan)
        expect(fakeDb.getBatchTransactionCount() - txBefore).toBe(1)
        expect(result.added).toBe(3)
        expect(await store.getAll()).toHaveLength(4)
    })

    it("handles Skip, Overwrite (preserving ID & createdAt), Rename, intra-bundle duplicates, and store limits", async () => {
        const preExisting: CustomPreset = {
            id: "cp_keep_01",
            schemaVersion: 1,
            name: "Pace Ace",
            traineeName: "Oguri Cap",
            scenario: "Grandmasters",
            overrides: { training: { maximumFailureChance: 15 } },
            createdAt: "2026-12-01T00:00:00.000Z",
            updatedAt: "2026-12-01T00:00:00.000Z",
        }
        const incomingJson = JSON.stringify({
            kind: CUSTOM_PRESET_SINGLE_KIND,
            schemaVersion: 1,
            preset: {
                name: "  pace   ace ",
                traineeName: "Oguri Cap",
                scenario: "Grandmasters",
                overrides: { training: { maximumFailureChance: 25 } },
            },
        })

        // 1. Conflict inspection + Skip
        {
            const fakeDb = createFakeCustomPresetDb()
            fakeDb.seedRawRows([fakeDb.toRow(preExisting)])
            const store = createCustomPresetsStore(fakeDb.adapter)

            const plan = parseAndValidateCustomPresetImport(incomingJson, await store.getAll())
            expect(plan.ok).toBe(true)
            const entry = plan.entries[0]
            expect(entry.conflict).not.toBeNull()
            expect(entry.conflict!.conflictKind).toBe("same_name_and_scenario")
            expect(entry.conflict!.existing.id).toBe("cp_keep_01")
            expect(entry.conflict!.suggestedRename).toBe("pace ace (2)")
            expect(entry.conflict!.diff).toEqual(
                expect.arrayContaining([
                    expect.objectContaining({
                        path: "training.maximumFailureChance",
                        oldValue: 15,
                        newValue: 25,
                    }),
                ])
            )
            expect(entry.defaultResolution).toBe("skip")

            const skipRes = await store.commitImportPlan(plan, { 0: "skip" })
            expect(skipRes).toMatchObject({ added: 0, updated: 0, skipped: 1 })
            const rows = await store.getAll()
            expect(rows).toHaveLength(1)
            expect(rows[0].overrides.training?.maximumFailureChance).toBe(15)
            expect(rows[0].updatedAt).toBe("2026-12-01T00:00:00.000Z")
        }

        // 2. Overwrite preserves id and createdAt, updates overrides and updatedAt
        {
            const fakeDb = createFakeCustomPresetDb()
            fakeDb.seedRawRows([fakeDb.toRow(preExisting)])
            const store = createCustomPresetsStore(fakeDb.adapter)
            const plan = parseAndValidateCustomPresetImport(incomingJson, await store.getAll())
            const commitNow = new Date("2026-12-18T12:00:00.000Z")

            const overwriteRes = await store.commitImportPlan(plan, { 0: "overwrite" }, { now: commitNow })
            expect(overwriteRes).toMatchObject({ added: 0, updated: 1, skipped: 0 })
            const rows = await store.getAll()
            expect(rows).toHaveLength(1)
            expect(rows[0].id).toBe("cp_keep_01")
            expect(rows[0].createdAt).toBe("2026-12-01T00:00:00.000Z")
            expect(rows[0].updatedAt).toBe("2026-12-18T12:00:00.000Z")
            expect(rows[0].overrides.training?.maximumFailureChance).toBe(25)
        }

        // 3. Rename creates "(2)", and repeating produces "(3)"
        {
            const fakeDb = createFakeCustomPresetDb()
            fakeDb.seedRawRows([fakeDb.toRow(preExisting)])
            const store = createCustomPresetsStore(fakeDb.adapter)

            const plan1 = parseAndValidateCustomPresetImport(incomingJson, await store.getAll())
            const res1 = await store.commitImportPlan(plan1, { 0: "rename" })
            expect(res1).toMatchObject({ added: 1, updated: 0, skipped: 0 })
            let rows = await store.getAll()
            expect(rows).toHaveLength(2)
            const renamed1 = rows.find((r) => r.id !== "cp_keep_01")!
            expect(renamed1.name).toBe("pace ace (2)")
            expect(rows.find((r) => r.id === "cp_keep_01")!.overrides.training?.maximumFailureChance).toBe(15)

            const plan2 = parseAndValidateCustomPresetImport(incomingJson, await store.getAll())
            await store.commitImportPlan(plan2, { 0: "rename" })
            rows = await store.getAll()
            expect(rows).toHaveLength(3)
            expect(rows.some((r) => r.name === "pace ace (3)")).toBe(true)
        }

        // 4. Intra-bundle duplicate rejected with zero DB writes
        {
            const fakeDb = createFakeCustomPresetDb()
            const store = createCustomPresetsStore(fakeDb.adapter)
            const dupBundle = JSON.stringify({
                kind: CUSTOM_PRESET_BUNDLE_KIND,
                schemaVersion: 1,
                presets: [
                    { name: "Dup Ace", traineeName: "Oguri Cap", scenario: "Grandmasters", overrides: {} },
                    { name: "dup  ace", traineeName: "Oguri Cap", scenario: "Grandmasters", overrides: {} },
                ],
            })
            const plan = parseAndValidateCustomPresetImport(dupBundle, [])
            expect(plan.ok).toBe(false)
            expect(plan.entries[1].errors.some((e) => e.code === "DUPLICATE_IN_BUNDLE")).toBe(true)
            await expect(store.commitImportPlan(plan)).rejects.toThrow()
            expect(fakeDb.getBatchTransactionCount()).toBe(0)
        }

        // 5. Overwrite by ID that collides with another existing preset's (name_key, scenario) fails closed
        {
            const other: CustomPreset = {
                ...preExisting,
                id: "cp_other_02",
                name: "Other Build",
            }
            const incomingById = JSON.stringify({
                kind: CUSTOM_PRESET_SINGLE_KIND,
                schemaVersion: 1,
                preset: {
                    id: "cp_keep_01",
                    name: "Other Build",
                    traineeName: "Oguri Cap",
                    scenario: "Grandmasters",
                    overrides: {},
                },
            })
            const plan = parseAndValidateCustomPresetImport(incomingById, [preExisting, other])
            expect(plan.ok).toBe(true)
            const commit = resolveImportCommitPlan(plan, [preExisting, other], { 0: "overwrite" })
            expect(commit.ok).toBe(false)
            expect(commit.errors.some((e) => e.code === "CONFLICT_COLLISION")).toBe(true)
        }

        // 6. Store capacity limit (MAX_TOTAL_CUSTOM_PRESETS = 500)
        {
            const existingFull: CustomPreset[] = Array.from({ length: MAX_TOTAL_CUSTOM_PRESETS }, (_, idx) => ({
                ...preExisting,
                id: `cp_full_${idx}`,
                name: `Full ${idx}`,
            }))
            const extraPlan = parseAndValidateCustomPresetImport(
                JSON.stringify({
                    kind: CUSTOM_PRESET_SINGLE_KIND,
                    schemaVersion: 1,
                    preset: { name: "One Too Many", traineeName: "Oguri Cap", scenario: "Grandmasters", overrides: {} },
                }),
                existingFull
            )
            expect(extraPlan.ok).toBe(true)
            const commit = resolveImportCommitPlan(extraPlan, existingFull)
            expect(commit.ok).toBe(false)
            expect(commit.errors.some((e) => e.code === "STORE_LIMIT_EXCEEDED")).toBe(true)
        }
    })

    it("coexists with built-in preset names without mutating characterPresets", async () => {
        const builtInSnapshot = JSON.stringify(characterPresets)
        const fakeDb = createFakeCustomPresetDb()
        const store = createCustomPresetsStore(fakeDb.adapter)

        const plan = parseAndValidateCustomPresetImport(
            JSON.stringify({
                kind: CUSTOM_PRESET_SINGLE_KIND,
                schemaVersion: 1,
                preset: {
                    name: "Oguri Cap",
                    traineeName: "Oguri Cap",
                    scenario: "Trackblazer",
                    overrides: { training: { maximumFailureChance: 30 } },
                },
            }),
            []
        )
        expect(plan.ok).toBe(true)
        expect(plan.entries[0].errors).toEqual([])
        expect(plan.entries[0].warnings.some((w) => w.code === "MATCHES_BUILTIN_NAME")).toBe(true)

        const saved = await store.save(plan.entries[0].sanitized!)
        const allCustom = await store.getAll()

        const builtInResolved = resolvePreset("Oguri Cap", "Trackblazer", allCustom)
        expect(builtInResolved).not.toBeNull()
        expect(builtInResolved!.isCustom).toBe(false)

        const customResolved = resolvePreset(toCustomPresetKey(saved.id), "Trackblazer", allCustom)
        expect(customResolved).not.toBeNull()
        expect(customResolved!.isCustom).toBe(true)
        if (customResolved && customResolved.isCustom) {
            expect(customResolved.customPreset.overrides.training?.maximumFailureChance).toBe(30)
        }

        expect(JSON.stringify(characterPresets)).toBe(builtInSnapshot)
    })

    it("rejects unknown trainee, unknown outfit, and non-outfit suffix; canonicalizes outfit punctuation", () => {
        const checkTrainee = (traineeName: string) =>
            parseAndValidateCustomPresetImport(
                JSON.stringify({
                    kind: CUSTOM_PRESET_SINGLE_KIND,
                    schemaVersion: 1,
                    preset: { name: "Test Trainee", traineeName, scenario: "Grandmasters", overrides: {} },
                }),
                []
            )

        const unknownTrainee = checkTrainee("Mystery Horse")
        expect(unknownTrainee.ok).toBe(false)
        expect(unknownTrainee.entries[0].errors).toEqual(expect.arrayContaining([expect.objectContaining({ code: "UNKNOWN_TRAINEE", path: "traineeName" })]))

        const unknownOutfit = checkTrainee("Oguri Cap (Nonexistent Outfit)")
        expect(unknownOutfit.ok).toBe(false)
        expect(unknownOutfit.entries[0].errors).toEqual(expect.arrayContaining([expect.objectContaining({ code: "UNKNOWN_OUTFIT", path: "traineeName" })]))

        const farmSuffix = checkTrainee("Daiwa Scarlet (Legacy Farm)")
        expect(farmSuffix.ok).toBe(false)
        expect(farmSuffix.entries[0].errors).toEqual(expect.arrayContaining([expect.objectContaining({ code: "UNKNOWN_OUTFIT", path: "traineeName" })]))

        const punctuationVariant = checkTrainee("Oguri Cap (Ashen Miracle!)")
        expect(punctuationVariant.ok).toBe(true)
        expect(punctuationVariant.entries[0].warnings).toEqual(expect.arrayContaining([expect.objectContaining({ code: "OUTFIT_SPELLING_CANONICALIZED", path: "traineeName" })]))
        expect(punctuationVariant.entries[0].sanitized?.traineeName).toBe("Oguri Cap (Ashen Miracle)")
    })

    it("rejects unknown skill IDs, malformed skill plans, unknown slots, and invalid strategies", () => {
        const runWithSkills = (skills: Record<string, unknown>) =>
            parseAndValidateCustomPresetImport(
                JSON.stringify({
                    kind: CUSTOM_PRESET_SINGLE_KIND,
                    schemaVersion: 1,
                    preset: {
                        name: "Skill Check",
                        traineeName: "Oguri Cap",
                        scenario: "Grandmasters",
                        overrides: { skills },
                    },
                }),
                []
            )

        const r1 = runWithSkills({ plans: { careerComplete: { plan: "200741,999999999" } } })
        expect(r1.ok).toBe(false)
        expect(r1.entries[0].errors).toEqual(
            expect.arrayContaining([
                expect.objectContaining({
                    code: "UNKNOWN_SKILL_ID",
                    path: "overrides.skills.plans.careerComplete.plan",
                    message: expect.stringContaining("999999999"),
                }),
            ])
        )

        const r2 = runWithSkills({ plans: { preFinals: { plan: "200741,notanumber" } } })
        expect(r2.ok).toBe(false)
        expect(r2.entries[0].errors).toEqual(
            expect.arrayContaining([
                expect.objectContaining({
                    code: "INVALID_SKILL_PLAN_FORMAT",
                    path: "overrides.skills.plans.preFinals.plan",
                }),
            ])
        )

        const r3 = runWithSkills({ plans: { preFinals: { plan: "200741,,200742" } } })
        expect(r3.ok).toBe(false)
        expect(r3.entries[0].errors).toEqual(expect.arrayContaining([expect.objectContaining({ code: "INVALID_SKILL_PLAN_FORMAT" })]))

        const r4 = runWithSkills({ plans: { unknownPhase: { enabled: true, plan: "" } } })
        expect(r4.ok).toBe(false)
        expect(r4.entries[0].errors).toEqual(expect.arrayContaining([expect.objectContaining({ code: "UNKNOWN_SKILL_PLAN_SLOT" })]))

        const r5 = runWithSkills({ plans: { careerComplete: { strategy: "invalid_strat" } } })
        expect(r5.ok).toBe(false)
        expect(r5.entries[0].errors).toEqual(expect.arrayContaining([expect.objectContaining({ code: "INVALID_ENUM_VALUE" })]))
    })

    it("validates stat targets against scenario caps + spark headroom and statPrioritization", () => {
        const runWithOverrides = (scenario: string, overrides: Record<string, unknown>) =>
            parseAndValidateCustomPresetImport(
                JSON.stringify({
                    kind: CUSTOM_PRESET_SINGLE_KIND,
                    schemaVersion: 1,
                    preset: { name: "Stat Check", traineeName: "Oguri Cap", scenario, overrides },
                }),
                []
            )

        const gmOverflow = runWithOverrides("Grandmasters", { trainingStatTarget: { trainingMediumStatTarget_speedStatTarget: 1700 } })
        expect(gmOverflow.ok).toBe(false)
        expect(gmOverflow.entries[0].errors.some((e) => e.code === "STAT_TARGET_EXCEEDS_CAP")).toBe(true)

        const tbOverflow = runWithOverrides("Trackblazer", { trainingStatTarget: { trainingMileStatTarget_speedStatTarget: 1350 } })
        expect(tbOverflow.ok).toBe(false)
        expect(tbOverflow.entries[0].errors.some((e) => e.code === "STAT_TARGET_EXCEEDS_CAP")).toBe(true)

        const gmSparkWarn = runWithOverrides("Grandmasters", { trainingStatTarget: { trainingMediumStatTarget_speedStatTarget: 1550 } })
        expect(gmSparkWarn.ok).toBe(true)
        expect(gmSparkWarn.entries[0].errors).toEqual([])
        expect(gmSparkWarn.entries[0].warnings.some((w) => w.code === "STAT_TARGET_ABOVE_BASE_CAP")).toBe(true)

        const gcBaseOk = runWithOverrides("Grand Concert", { trainingStatTarget: { trainingMileStatTarget_speedStatTarget: 1600 } })
        expect(gcBaseOk.ok).toBe(true)
        expect(gcBaseOk.entries[0].errors).toEqual([])
        expect(gcBaseOk.entries[0].warnings).toEqual([])

        const tbStaminaOk = runWithOverrides("Trackblazer", { trainingStatTarget: { trainingLongStatTarget_staminaStatTarget: 1900 } })
        expect(tbStaminaOk.ok).toBe(true)
        expect(tbStaminaOk.entries[0].errors).toEqual([])
        expect(tbStaminaOk.entries[0].warnings).toEqual([])

        const uraLow = runWithOverrides("URA Finale", { trainingStatTarget: { trainingSprintStatTarget_speedStatTarget: 50 } })
        expect(uraLow.ok).toBe(false)
        expect(uraLow.entries[0].errors.some((e) => e.code === "STAT_TARGET_OUT_OF_RANGE")).toBe(true)

        const badKey = runWithOverrides("URA Finale", { trainingStatTarget: { trainingSprintStatTarget_luckStatTarget: 500 } })
        expect(badKey.ok).toBe(false)
        expect(badKey.entries[0].errors.some((e) => e.code === "INVALID_STAT_TARGET_KEY")).toBe(true)

        const partialPriority = runWithOverrides("URA Finale", { training: { statPrioritization: ["Speed", "Power"] } })
        expect(partialPriority.ok).toBe(false)
        expect(partialPriority.entries[0].errors.some((e) => e.code === "INVALID_STAT_PRIORITIZATION")).toBe(true)
    })

    it("validates event override keys/bounds, support rename migration, and racing plans", () => {
        const runWithOverrides = (scenario: string, overrides: Record<string, unknown>) =>
            parseAndValidateCustomPresetImport(
                JSON.stringify({
                    kind: CUSTOM_PRESET_SINGLE_KIND,
                    schemaVersion: 1,
                    preset: { name: "Event Check", traineeName: "Oguri Cap", scenario, overrides },
                }),
                []
            )

        const idxHigh = runWithOverrides("Grandmasters", {
            trainingEvent: { characterEventOverrides: { "Oguri Cap|Dashing through the Snow": 2 } },
        })
        expect(idxHigh.ok).toBe(false)
        expect(idxHigh.entries[0].errors.some((e) => e.code === "INVALID_EVENT_OPTION_INDEX")).toBe(true)

        const idxNeg = runWithOverrides("Grandmasters", {
            trainingEvent: { characterEventOverrides: { "Oguri Cap|Dashing through the Snow": -1 } },
        })
        expect(idxNeg.ok).toBe(false)
        expect(idxNeg.entries[0].errors.some((e) => e.code === "INVALID_EVENT_OPTION_INDEX")).toBe(true)

        const unknownEvent = runWithOverrides("Grandmasters", {
            trainingEvent: { characterEventOverrides: { "Oguri Cap|Not A Real Event": 0 } },
        })
        expect(unknownEvent.ok).toBe(false)
        expect(unknownEvent.entries[0].errors.some((e) => e.code === "UNKNOWN_EVENT_KEY")).toBe(true)

        const operaHint = runWithOverrides("Grandmasters", {
            trainingEvent: { characterEventOverrides: { "T.M. Opera O|A New Allure": 0 } },
        })
        expect(operaHint.ok).toBe(false)
        expect(operaHint.entries[0].errors).toEqual(
            expect.arrayContaining([
                expect.objectContaining({
                    code: "UNKNOWN_EVENT_ENTITY",
                    message: expect.stringContaining("TM Opera O"),
                }),
            ])
        )

        const protoKey = runWithOverrides("Grandmasters", {
            trainingEvent: { characterEventOverrides: { "toString|Fake": 0 } },
        })
        expect(protoKey.ok).toBe(false)
        expect(protoKey.entries[0].errors.some((e) => e.code === "UNKNOWN_EVENT_ENTITY")).toBe(true)

        const supportMigrate = runWithOverrides("Grandmasters", {
            trainingEvent: { supportEventOverrides: { "Ancestors & Guides|Running with Mother Nature": 0 } },
        })
        expect(supportMigrate.ok).toBe(true)
        expect(supportMigrate.entries[0].warnings.some((w) => w.code === "MIGRATED_SUPPORT_KEY")).toBe(true)
        expect(supportMigrate.entries[0].sanitized?.overrides.trainingEvent?.supportEventOverrides).toEqual({
            "Progenitors and Guides|Running with Mother Nature": 0,
        })

        const scenarioBad = runWithOverrides("Trackblazer", {
            trainingEvent: { scenarioEventOverrides: { "Trackblazer|Fake Event": 0 } },
        })
        expect(scenarioBad.ok).toBe(false)
        expect(scenarioBad.entries[0].errors.some((e) => e.code === "UNKNOWN_EVENT_KEY")).toBe(true)

        const fakeRace = runWithOverrides("URA Finale", {
            racing: {
                racingPlan: JSON.stringify([{ raceName: "Fake Stakes", date: "Classic Class May, First Half", priority: 0, turnNumber: 33 }]),
            },
        })
        expect(fakeRace.ok).toBe(false)
        expect(fakeRace.entries[0].errors.some((e) => e.code === "UNKNOWN_RACE_IN_PLAN")).toBe(true)

        const wrongTurn = runWithOverrides("URA Finale", {
            racing: {
                racingPlan: JSON.stringify([{ raceName: "Arima Kinen", date: "Classic Class December, Second Half", priority: 0, turnNumber: 99 }]),
            },
        })
        expect(wrongTurn.ok).toBe(false)
        expect(wrongTurn.entries[0].errors.some((e) => e.code === "RACE_TURN_MISMATCH")).toBe(true)
    })

    it("enforces secret, personal, user-global, bundled-data, and unknown-key boundaries on import and export", () => {
        const runWithOverrides = (overrides: Record<string, unknown>) =>
            parseAndValidateCustomPresetImport(
                JSON.stringify({
                    kind: CUSTOM_PRESET_SINGLE_KIND,
                    schemaVersion: 1,
                    preset: { name: "Boundary Check", traineeName: "Oguri Cap", scenario: "Grandmasters", overrides },
                }),
                []
            )

        for (const forbidden of [{ discord: { discordToken: "abc" } }, { debug: { enableDebugMode: true } }, { runQueue: { totalRuns: 5 } }]) {
            const res = runWithOverrides(forbidden)
            expect(res.ok).toBe(false)
            expect(res.entries[0].errors.some((e) => e.code === "FORBIDDEN_CATEGORY")).toBe(true)
        }

        const secretKey = runWithOverrides({ training: { apiKey: "leak" } })
        expect(secretKey.ok).toBe(false)
        expect(secretKey.entries[0].errors.some((e) => e.code === "FORBIDDEN_SECRET_KEY")).toBe(true)

        for (const bundled of [{ racing: { racingPlanData: "{}" } }, { trainingEvent: { characterEventData: {} } }]) {
            const res = runWithOverrides(bundled)
            expect(res.ok).toBe(false)
            expect(res.entries[0].errors.some((e) => e.code === "BUNDLED_DATA_FORBIDDEN")).toBe(true)
        }

        const personalAndGlobal = runWithOverrides({
            general: { scenario: "Grandmasters", waitDelay: 0.9 },
            skills: { skillPointCheck: 500, skillSpendMode: "adaptive" },
        })
        expect(personalAndGlobal.ok).toBe(true)
        expect(personalAndGlobal.entries[0].warnings).toEqual(
            expect.arrayContaining([
                expect.objectContaining({ code: "IGNORED_PERSONAL_SETTING", path: "overrides.general.waitDelay" }),
                expect.objectContaining({ code: "IGNORED_USER_GLOBAL_SETTING", path: "overrides.skills.skillPointCheck" }),
                expect.objectContaining({ code: "IGNORED_USER_GLOBAL_SETTING", path: "overrides.skills.skillSpendMode" }),
            ])
        )
        expect((personalAndGlobal.entries[0].sanitized?.overrides.general as Record<string, unknown>)?.waitDelay).toBeUndefined()
        expect((personalAndGlobal.entries[0].sanitized?.overrides.skills as Record<string, unknown>)?.skillPointCheck).toBeUndefined()
        expect((personalAndGlobal.entries[0].sanitized?.overrides.skills as Record<string, unknown>)?.skillSpendMode).toBeUndefined()

        const typoKey = runWithOverrides({ training: { maxFailChanceTypo: 20 } })
        expect(typoKey.ok).toBe(false)
        expect(typoKey.entries[0].errors.some((e) => e.code === "UNKNOWN_OVERRIDE_KEY")).toBe(true)

        const dirtyPreset = {
            id: "cp_dirty_01",
            schemaVersion: 1,
            name: "Dirty Export",
            traineeName: "Oguri Cap",
            scenario: "Grandmasters",
            overrides: {
                general: { scenario: "Grandmasters", waitDelay: 0.9 },
                skills: { skillPointCheck: 500 },
                training: { maximumFailureChance: 20, apiKey: "secret-token" },
                racing: { racingPlanData: "999999" },
                trainingEvent: { characterEventData: { x: 1 } },
                discord: { discordToken: "secret-token" },
                debug: { hostInputPairingCode: "999999" },
                runQueue: { totalRuns: 3 },
                misc: { currentProfileName: "Main" },
            },
        } as unknown as CustomPreset

        for (const serialized of [serializeCustomPresetExport(dirtyPreset), serializeCustomPresetBundleExport([dirtyPreset], "Bundle")]) {
            for (const forbiddenNeedle of ["secret-token", "999999", "waitDelay", "skillPointCheck", "characterEventData", "racingPlanData"]) {
                expect(serialized).not.toContain(forbiddenNeedle)
            }
        }
    })

    it("rejects misrouted full settings, oversized payloads, bad schemaVersion, and empty/oversized bundles", () => {
        const fullSettingsExport = JSON.stringify({
            general: { scenario: "URA Finale" },
            training: { maximumFailureChance: 20 },
            discord: { enableDiscordNotifications: false },
            debug: { enableDebugMode: false },
        })
        const misrouted = parseAndValidateCustomPresetImport(fullSettingsExport, [])
        expect(misrouted.ok).toBe(false)
        expect(misrouted.globalErrors.some((e) => e.code === "SETTINGS_EXPORT_MISROUTED")).toBe(true)

        const tooBigFile = " ".repeat(MAX_IMPORT_FILE_BYTES + 1)
        const fileLimit = parseAndValidateCustomPresetImport(tooBigFile, [])
        expect(fileLimit.ok).toBe(false)
        expect(fileLimit.globalErrors.some((e) => e.code === "PAYLOAD_TOO_LARGE")).toBe(true)

        const hugeOverrides = parseAndValidateCustomPresetImport(
            JSON.stringify({
                kind: CUSTOM_PRESET_SINGLE_KIND,
                schemaVersion: 1,
                preset: {
                    name: "Too Big Overrides",
                    traineeName: "Oguri Cap",
                    scenario: "Grandmasters",
                    overrides: {
                        racing: { racingPlan: "x".repeat(MAX_PRESET_OVERRIDES_BYTES + 64) },
                    },
                },
            }),
            []
        )
        expect(hugeOverrides.ok).toBe(false)
        expect(hugeOverrides.entries[0].errors.some((e) => e.code === "PAYLOAD_TOO_LARGE")).toBe(true)

        for (const badVersion of [JSON.stringify({ kind: CUSTOM_PRESET_SINGLE_KIND, schemaVersion: 2, preset: {} }), JSON.stringify({ kind: CUSTOM_PRESET_SINGLE_KIND, preset: {} })]) {
            const res = parseAndValidateCustomPresetImport(badVersion, [])
            expect(res.ok).toBe(false)
            expect(res.globalErrors.some((e) => e.code === "UNSUPPORTED_SCHEMA_VERSION")).toBe(true)
        }

        const emptyBundle = parseAndValidateCustomPresetImport(JSON.stringify({ kind: CUSTOM_PRESET_BUNDLE_KIND, schemaVersion: 1, presets: [] }), [])
        expect(emptyBundle.ok).toBe(false)
        expect(emptyBundle.globalErrors.some((e) => e.code === "EMPTY_BUNDLE")).toBe(true)

        const oversizedBundle = parseAndValidateCustomPresetImport(
            JSON.stringify({
                kind: CUSTOM_PRESET_BUNDLE_KIND,
                schemaVersion: 1,
                presets: Array.from({ length: MAX_BUNDLE_PRESETS + 1 }, () => ({})),
            }),
            []
        )
        expect(oversizedBundle.ok).toBe(false)
        expect(oversizedBundle.globalErrors.some((e) => e.code === "BUNDLE_LIMIT_EXCEEDED")).toBe(true)
    })

    it("save current -> export -> re-import -> apply round-trips gameplay overrides with zero leakage", () => {
        const sourceSettings = makeTestSettings()
        sourceSettings.general.scenario = "URA Finale"
        sourceSettings.training.statPrioritization = ["Speed", "Stamina", "Power", "Wit", "Guts"]
        sourceSettings.training.moodFloor = "Great"
        sourceSettings.trainingStatTarget.trainingLongStatTarget_staminaStatTarget = 1200
        sourceSettings.racing.enableRacingPlan = true
        sourceSettings.racing.enableMandatoryRacingPlan = true
        sourceSettings.racing.racingPlan = JSON.stringify([{ raceName: "Arima Kinen", date: "Classic Class December, Second Half", priority: 0, turnNumber: 48 }])
        sourceSettings.skills.skillSpendObjective = "safe_completion"
        sourceSettings.skills.plans.careerComplete.plan = "200741,200742"
        sourceSettings.trainingEvent.characterEventOverrides = { "Oguri Cap|Dashing through the Snow": 1 }
        // Personal / global / secret / support values on source that must NOT leak
        sourceSettings.general.waitDelay = 0.9
        sourceSettings.general.enableStopBeforeFinals = true
        sourceSettings.skills.skillPointCheck = 850
        sourceSettings.skills.enableSkillPointCheck = false
        sourceSettings.discord.discordToken = "source-secret"
        sourceSettings.debug.hostInputPairingCode = "111222"
        sourceSettings.trainingEvent.supportEventOverrides = { "Kitasan Black|Ah, Friendship": 1 }

        const built = buildCustomPresetFromSettings(sourceSettings, {
            name: "Oguri Long Custom",
            traineeName: "Oguri Cap (Ashen Miracle)",
            scenario: "URA Finale",
        })
        expect(built.validation.ok).toBe(true)
        expect(built.preset).not.toBeNull()

        const exportedJson = serializeCustomPresetExport(built.preset!)
        for (const forbidden of ["source-secret", "111222", "waitDelay", "skillPointCheck", "Kitasan Black|Ah, Friendship"]) {
            expect(exportedJson).not.toContain(forbidden)
        }
        for (const [, bundledKey] of BUNDLED_DATA_KEYS) {
            expect(exportedJson).not.toContain(bundledKey)
        }

        const importPlan = parseAndValidateCustomPresetImport(exportedJson, [])
        expect(importPlan.ok).toBe(true)
        const reimported = importPlan.entries[0].sanitized!

        const dirtyTargetBase = makeTestSettings()
        dirtyTargetBase.racing.preferredTerrain = "Dirt"
        dirtyTargetBase.trainingEvent.characterEventOverrides = { "Copano Rickey|Some Event": 0 }
        dirtyTargetBase.training.moodFloor = "Normal"
        dirtyTargetBase.skills.skillSpendObjective = "sparks"
        dirtyTargetBase.general.waitDelay = 0.6
        dirtyTargetBase.general.enableStopBeforeFinals = true
        dirtyTargetBase.skills.skillPointCheck = 600
        dirtyTargetBase.skills.enableSkillPointCheck = true
        dirtyTargetBase.discord.discordToken = "target-secret"
        dirtyTargetBase.debug.hostInputPairingCode = "777888"
        dirtyTargetBase.trainingEvent.supportEventOverrides = { "Kitasan Black|Ah, Friendship": 0 }
        ;(dirtyTargetBase.racing as Record<string, unknown>).racingPlanData = '{"live":true}'
        ;(dirtyTargetBase.trainingEvent as Record<string, unknown>).characterEventData = { liveChar: true }
        ;(dirtyTargetBase.trainingEvent as Record<string, unknown>).supportEventData = { liveSupp: true }
        ;(dirtyTargetBase.trainingEvent as Record<string, unknown>).scenarioEventData = { liveScen: true }

        const applied = applyCustomPresetToSettings(dirtyTargetBase, reimported)
        expect(applied.training.moodFloor).toBe("Great")
        expect(applied.skills.skillSpendObjective).toBe("safe_completion")
        expect(applied.trainingStatTarget.trainingLongStatTarget_staminaStatTarget).toBe(1200)
        expect(applied.skills.plans.careerComplete.plan).toBe("200741,200742")
        expect(applied.trainingEvent.characterEventOverrides).toEqual({ "Oguri Cap|Dashing through the Snow": 1 })
        expect(applied.racing.enableRacingPlan).toBe(true)
        expect(applied.racing.enableMandatoryRacingPlan).toBe(true)
        expect(applied.racing.preferredTerrain).toBe("Any")

        expect(applied.general.waitDelay).toBe(0.6)
        expect(applied.general.enableStopBeforeFinals).toBe(true)
        expect(applied.skills.skillPointCheck).toBe(600)
        expect(applied.skills.enableSkillPointCheck).toBe(true)
        expect(applied.discord.discordToken).toBe("target-secret")
        expect(applied.debug.hostInputPairingCode).toBe("777888")
        expect(applied.trainingEvent.supportEventOverrides).toEqual({ "Kitasan Black|Ah, Friendship": 0 })
        expect((applied.racing as Record<string, unknown>).racingPlanData).toBe('{"live":true}')
        expect((applied.trainingEvent as Record<string, unknown>).characterEventData).toEqual({ liveChar: true })
        expect((applied.trainingEvent as Record<string, unknown>).supportEventData).toEqual({ liveSupp: true })
        expect((applied.trainingEvent as Record<string, unknown>).scenarioEventData).toEqual({ liveScen: true })

        expect(applied.general.appliedPresetTrainee).toBe("[Ashen Miracle] Oguri Cap")
        expect(applied.general.appliedPresetTraineeExcludes).toBe("")
    })

    it("formats deleted custom preset labels and isolates corrupted database rows on load", async () => {
        const line = presetLine("custom:cp_deleted", "Grandmasters", [], "Deleted Ace")
        expect(line).toContain("Deleted Ace")
        expect(line).toContain("Deleted custom preset")
        expect(line).not.toContain("custom:cp_deleted")
        expect(deriveInGameName("custom:cp_deleted", [])).toBe("")
        expect(deriveExcludeOutfits("custom:cp_deleted", [])).toEqual([])

        const fakeDb = createFakeCustomPresetDb()
        const healthy: CustomPreset = {
            id: "cp_healthy_01",
            schemaVersion: 1,
            name: "Healthy Ace",
            traineeName: "Oguri Cap",
            scenario: "Grandmasters",
            overrides: {},
            createdAt: "2026-12-01T00:00:00.000Z",
            updatedAt: "2026-12-01T00:00:00.000Z",
        }
        fakeDb.seedRawRows([
            fakeDb.toRow(healthy),
            {
                id: "cp_corrupt_01",
                schema_version: 1,
                name: "Corrupt Ace",
                name_key: "corrupt ace",
                trainee_name: "Oguri Cap",
                scenario: "Grandmasters",
                notes: "",
                overrides: "{not valid json",
                created_at: "2026-12-01T00:00:00.000Z",
                updated_at: "2026-12-01T00:00:00.000Z",
            },
        ])
        const errSpy = jest.spyOn(console, "error").mockImplementation(() => {})
        try {
            const store = createCustomPresetsStore(fakeDb.adapter)
            const loaded = await store.getAll()
            expect(loaded).toHaveLength(1)
            expect(loaded[0].id).toBe("cp_healthy_01")
            expect(errSpy).toHaveBeenCalled()
        } finally {
            errSpy.mockRestore()
        }
    })

    it("supports universal (empty or omitted traineeName) custom presets while still rejecting unknown non-empty names", () => {
        const emptyTraineePlan = parseAndValidateCustomPresetImport(
            JSON.stringify({
                kind: "uma-auto-plus.custom-preset",
                schemaVersion: 1,
                preset: {
                    name: "Grandmasters Universal",
                    traineeName: "",
                    scenario: "Grandmasters",
                    overrides: {
                        general: { scenario: "Grandmasters", enableDatingSchedule: false },
                        training: { moodFloor: "Great" },
                    },
                },
            }),
            []
        )
        expect(emptyTraineePlan.ok).toBe(true)
        expect(emptyTraineePlan.entries).toHaveLength(1)
        const universal = emptyTraineePlan.entries[0].sanitized!
        expect(universal.traineeName).toBe("")
        expect(deriveInGameNameFromTrainee(universal.traineeName)).toBe("")
        expect(deriveExcludeOutfitsFromTrainee(universal.traineeName)).toEqual([])

        const bareOmittedPlan = parseAndValidateCustomPresetImport(
            JSON.stringify({
                schemaVersion: 1,
                name: "Bare Universal GM",
                scenario: "Grandmasters",
                overrides: { training: { moodFloor: "Great" } },
            }),
            []
        )
        expect(bareOmittedPlan.ok).toBe(true)
        expect(bareOmittedPlan.entries[0].sanitized?.traineeName).toBe("")

        const badNamePlan = parseAndValidateCustomPresetImport(
            JSON.stringify({
                kind: "uma-auto-plus.custom-preset",
                schemaVersion: 1,
                preset: {
                    name: "Bad Trainee",
                    traineeName: "Not A Real Uma",
                    scenario: "Grandmasters",
                    overrides: {},
                },
            }),
            []
        )
        expect(badNamePlan.ok).toBe(false)
        expect(badNamePlan.entries[0].errors.some((e) => e.code === "UNKNOWN_TRAINEE")).toBe(true)

        const nonStringPlan = parseAndValidateCustomPresetImport(
            JSON.stringify({
                kind: "uma-auto-plus.custom-preset",
                schemaVersion: 1,
                preset: {
                    name: "Numeric Trainee",
                    traineeName: 42,
                    scenario: "Grandmasters",
                    overrides: {},
                },
            }),
            []
        )
        expect(nonStringPlan.ok).toBe(false)
        expect(nonStringPlan.entries[0].errors.some((e) => e.code === "UNKNOWN_TRAINEE")).toBe(true)

        const base = makeTestSettings()
        const standalone = applyCustomPresetToSettings(base, universal)
        expect(standalone.general.appliedPresetTrainee).toBe("")
        expect(standalone.general.appliedPresetTraineeExcludes).toBe("")
        expect(standalone.training.moodFloor).toBe("Great")

        const inRotation = applyCustomPresetToSettings(base, universal, {
            rotationEntry: {
                inGameName: "Daiwa Scarlet",
                excludeOutfits: ["Nuit Étoilée de Scarlet"],
            },
        })
        expect(inRotation.general.appliedPresetTrainee).toBe("Daiwa Scarlet")
        expect(inRotation.general.appliedPresetTraineeExcludes).toBe("Nuit Étoilée de Scarlet")
    })

    it("canonicalizes trainee base spelling including dotted names and outfits", () => {
        const checkTrainee = (traineeName: string) =>
            parseAndValidateCustomPresetImport(
                JSON.stringify({
                    kind: CUSTOM_PRESET_SINGLE_KIND,
                    schemaVersion: 1,
                    preset: { name: "Spelling Check", traineeName, scenario: "Grandmasters", overrides: {} },
                }),
                []
            )

        const lowerOguri = checkTrainee("oguri cap")
        expect(lowerOguri.ok).toBe(true)
        expect(lowerOguri.entries[0].sanitized?.traineeName).toBe("Oguri Cap")
        expect(lowerOguri.entries[0].warnings).toEqual(
            expect.arrayContaining([expect.objectContaining({ code: "TRAINEE_SPELLING_CANONICALIZED", path: "traineeName" })])
        )

        const operaNoDots = checkTrainee("TM Opera O")
        expect(operaNoDots.ok).toBe(true)
        expect(operaNoDots.entries[0].sanitized?.traineeName).toBe("T.M. Opera O")
        expect(operaNoDots.entries[0].warnings).toEqual(
            expect.arrayContaining([expect.objectContaining({ code: "TRAINEE_SPELLING_CANONICALIZED", path: "traineeName" })])
        )

        const operaOutfitNoDots = checkTrainee("TM Opera O (O Sole Suo!)")
        expect(operaOutfitNoDots.ok).toBe(true)
        expect(operaOutfitNoDots.entries[0].sanitized?.traineeName).toBe("T.M. Opera O (O Sole Suo!)")
        expect(operaOutfitNoDots.entries[0].warnings).toEqual(
            expect.arrayContaining([expect.objectContaining({ code: "TRAINEE_SPELLING_CANONICALIZED", path: "traineeName" })])
        )

        const operaCanonical = checkTrainee("T.M. Opera O (O Sole Suo!)")
        expect(operaCanonical.ok).toBe(true)
        expect(operaCanonical.entries[0].sanitized?.traineeName).toBe("T.M. Opera O (O Sole Suo!)")
        expect(operaCanonical.entries[0].warnings.some((w) => w.code === "TRAINEE_SPELLING_CANONICALIZED")).toBe(false)
    })

    it("avoids intra-bundle sibling rename collisions when committing rename and insert together", async () => {
        const fakeDb = createFakeCustomPresetDb()
        const existing: CustomPreset = {
            id: "cp_ace_01",
            schemaVersion: 1,
            name: "Ace",
            traineeName: "Oguri Cap",
            scenario: "Grandmasters",
            overrides: {},
            createdAt: "2026-12-01T00:00:00.000Z",
            updatedAt: "2026-12-01T00:00:00.000Z",
        }
        fakeDb.seedRawRows([fakeDb.toRow(existing)])
        const store = createCustomPresetsStore(fakeDb.adapter)

        const bundleJson = JSON.stringify({
            kind: CUSTOM_PRESET_BUNDLE_KIND,
            schemaVersion: 1,
            presets: [
                { name: "Ace", traineeName: "Oguri Cap", scenario: "Grandmasters", overrides: {} },
                { name: "Ace (2)", traineeName: "Oguri Cap", scenario: "Grandmasters", overrides: {} },
            ],
        })

        const plan = parseAndValidateCustomPresetImport(bundleJson, await store.getAll())
        expect(plan.ok).toBe(true)
        expect(plan.entries[0].conflict).not.toBeNull()
        expect(plan.entries[0].conflict!.suggestedRename).toBe("Ace (3)")
        expect(plan.entries[1].conflict).toBeNull()

        const txBefore = fakeDb.getBatchTransactionCount()
        const result = await store.commitImportPlan(plan, { 0: "rename" })
        expect(fakeDb.getBatchTransactionCount() - txBefore).toBe(1)
        expect(result).toMatchObject({ added: 2, updated: 0, skipped: 0 })

        const names = (await store.getAll()).map((p) => p.name).sort()
        expect(names).toEqual(["Ace", "Ace (2)", "Ace (3)"])
    })

    it("fails closed with OVERWRITE_TARGET_MISSING when an overwrite target disappears before commit", () => {
        const existing: CustomPreset = {
            id: "cp_keep_01",
            schemaVersion: 1,
            name: "Ace",
            traineeName: "Oguri Cap",
            scenario: "Grandmasters",
            overrides: {},
            createdAt: "2026-12-01T00:00:00.000Z",
            updatedAt: "2026-12-01T00:00:00.000Z",
        }
        const incomingJson = JSON.stringify({
            kind: CUSTOM_PRESET_SINGLE_KIND,
            schemaVersion: 1,
            preset: { name: "Ace", traineeName: "Oguri Cap", scenario: "Grandmasters", overrides: {} },
        })

        const plan = parseAndValidateCustomPresetImport(incomingJson, [existing])
        expect(plan.ok).toBe(true)
        expect(plan.entries[0].conflict?.existing.id).toBe("cp_keep_01")

        const commit = resolveImportCommitPlan(plan, [], { 0: "overwrite" })
        expect(commit.ok).toBe(false)
        expect(commit.errors.some((e) => e.code === "OVERWRITE_TARGET_MISSING")).toBe(true)
    })

    it("reports metadata diffs for traineeName, notes, and same_id name changes", () => {
        const existing: CustomPreset = {
            id: "cp_meta_01",
            schemaVersion: 1,
            name: "GM Ace",
            traineeName: "Oguri Cap",
            scenario: "Grandmasters",
            notes: "old",
            overrides: { training: { maximumFailureChance: 15 } },
            createdAt: "2026-12-01T00:00:00.000Z",
            updatedAt: "2026-12-01T00:00:00.000Z",
        }

        const metaPlan = parseAndValidateCustomPresetImport(
            JSON.stringify({
                kind: CUSTOM_PRESET_SINGLE_KIND,
                schemaVersion: 1,
                preset: {
                    name: "GM Ace",
                    traineeName: "",
                    scenario: "Grandmasters",
                    notes: "new",
                    overrides: { training: { maximumFailureChance: 15 } },
                },
            }),
            [existing]
        )
        expect(metaPlan.ok).toBe(true)
        expect(metaPlan.entries[0].conflict?.diff).toEqual(
            expect.arrayContaining([
                expect.objectContaining({
                    path: "traineeName",
                    oldValue: "Oguri Cap",
                    newValue: "",
                    oldText: "Oguri Cap",
                    newText: "Any Trainee (Universal)",
                }),
                expect.objectContaining({
                    path: "notes",
                    oldValue: "old",
                    newValue: "new",
                    oldText: "old",
                    newText: "new",
                }),
            ])
        )

        const renamedByIdPlan = parseAndValidateCustomPresetImport(
            JSON.stringify({
                kind: CUSTOM_PRESET_SINGLE_KIND,
                schemaVersion: 1,
                preset: {
                    id: "cp_meta_01",
                    name: "GM Ace Renamed",
                    traineeName: "Oguri Cap",
                    scenario: "Grandmasters",
                    notes: "old",
                    overrides: { training: { maximumFailureChance: 15 } },
                },
            }),
            [existing]
        )
        expect(renamedByIdPlan.ok).toBe(true)
        expect(renamedByIdPlan.entries[0].conflict?.conflictKind).toBe("same_id")
        expect(renamedByIdPlan.entries[0].conflict?.diff).toEqual(
            expect.arrayContaining([
                expect.objectContaining({
                    path: "name",
                    oldValue: "GM Ace",
                    newValue: "GM Ace Renamed",
                    oldText: "GM Ace",
                    newText: "GM Ace Renamed",
                }),
            ])
        )
    })

    it("strips extra and secret keys inside racingPlan on validation and export sanitization", () => {
        const plan = parseAndValidateCustomPresetImport(
            JSON.stringify({
                kind: CUSTOM_PRESET_SINGLE_KIND,
                schemaVersion: 1,
                preset: {
                    name: "Race Plan Strip",
                    traineeName: "Oguri Cap",
                    scenario: "URA Finale",
                    overrides: {
                        racing: {
                            enableRacingPlan: true,
                            racingPlan: JSON.stringify([
                                {
                                    raceName: "Arima Kinen",
                                    date: "Classic Class December, Second Half",
                                    priority: 0,
                                    turnNumber: 48,
                                    extraNote: "drop me",
                                },
                            ]),
                        },
                    },
                },
            }),
            []
        )
        expect(plan.ok).toBe(true)
        const validatedPlan = JSON.parse(plan.entries[0].sanitized!.overrides.racing!.racingPlan!)
        expect(validatedPlan).toEqual([
            {
                raceName: "Arima Kinen",
                date: "Classic Class December, Second Half",
                priority: 0,
                turnNumber: 48,
            },
        ])

        const sanitized = sanitizeOverridesForExport({
            racing: {
                racingPlan: JSON.stringify([
                    {
                        raceName: "Arima Kinen",
                        date: "Classic Class December, Second Half",
                        priority: 1,
                        turnNumber: 48,
                        extraNote: "drop me",
                        apiKey: "secret-leak",
                    },
                ]),
            },
        })
        expect(JSON.parse(sanitized.racing!.racingPlan!)).toEqual([
            {
                raceName: "Arima Kinen",
                date: "Classic Class December, Second Half",
                priority: 1,
                turnNumber: 48,
            },
        ])
        expect(sanitized.racing!.racingPlan).not.toContain("drop me")
        expect(sanitized.racing!.racingPlan).not.toContain("secret-leak")
    })

    it("round-trips a universal preset through build, export, re-import, and apply", () => {
        const source = makeTestSettings()
        source.general.scenario = "Grandmasters"
        source.training.moodFloor = "Great"
        source.training.maximumFailureChance = 12
        source.skills.skillSpendObjective = "safe_completion"

        const built = buildCustomPresetFromSettings(source, {
            name: "Universal GM Build",
            traineeName: "",
            scenario: "Grandmasters",
        })
        expect(built.validation.ok).toBe(true)
        expect(built.preset).not.toBeNull()
        expect(built.preset!.traineeName).toBe("")

        const exported = serializeCustomPresetExport(built.preset!)
        const importPlan = parseAndValidateCustomPresetImport(exported, [])
        expect(importPlan.ok).toBe(true)
        const reimported = importPlan.entries[0].sanitized!
        expect(reimported.traineeName).toBe("")

        const applied = applyCustomPresetToSettings(makeTestSettings(), reimported)
        expect(applied.general.scenario).toBe("Grandmasters")
        expect(applied.general.appliedPresetTrainee).toBe("")
        expect(applied.general.appliedPresetTraineeExcludes).toBe("")
        expect(applied.training.moodFloor).toBe("Great")
        expect(applied.training.maximumFailureChance).toBe(12)
        expect(applied.skills.skillSpendObjective).toBe("safe_completion")
    })

    it("enforces domain bounds on recreationTotalOutings, maximumFailureChance, deckValidationMinAptitude, and grandConcertQuickMode", () => {
        const runWithOverrides = (overrides: Record<string, unknown>) =>
            parseAndValidateCustomPresetImport(
                JSON.stringify({
                    kind: CUSTOM_PRESET_SINGLE_KIND,
                    schemaVersion: 1,
                    preset: { name: "Bounds Check", traineeName: "Oguri Cap", scenario: "Grand Concert", overrides },
                }),
                []
            )

        const outingsLow = runWithOverrides({ general: { recreationTotalOutings: 0 } })
        expect(outingsLow.ok).toBe(false)
        expect(outingsLow.entries[0].errors.some((e) => e.path === "overrides.general.recreationTotalOutings")).toBe(true)

        const outingsHigh = runWithOverrides({ general: { recreationTotalOutings: 11 } })
        expect(outingsHigh.ok).toBe(false)
        expect(outingsHigh.entries[0].errors.some((e) => e.path === "overrides.general.recreationTotalOutings")).toBe(true)

        const failChanceHigh = runWithOverrides({ training: { maximumFailureChance: 101 } })
        expect(failChanceHigh.ok).toBe(false)
        expect(failChanceHigh.entries[0].errors.some((e) => e.path === "overrides.training.maximumFailureChance")).toBe(true)

        const badAptitude = runWithOverrides({ training: { deckValidationMinAptitude: "Z" } })
        expect(badAptitude.ok).toBe(false)
        expect(badAptitude.entries[0].errors.some((e) => e.path === "overrides.training.deckValidationMinAptitude")).toBe(true)

        const badQuickMode = runWithOverrides({ scenarioOverrides: { grandConcertQuickMode: "invalid_mode" } })
        expect(badQuickMode.ok).toBe(false)
        expect(badQuickMode.entries[0].errors.some((e) => e.path === "overrides.scenarioOverrides.grandConcertQuickMode")).toBe(true)
    })

    it("skips rows with non-string trainee_name in the store without throwing", async () => {
        const fakeDb = createFakeCustomPresetDb()
        const healthy: CustomPreset = {
            id: "cp_valid_01",
            schemaVersion: 1,
            name: "Valid Ace",
            traineeName: "Oguri Cap",
            scenario: "Grandmasters",
            overrides: {},
            createdAt: "2026-12-01T00:00:00.000Z",
            updatedAt: "2026-12-01T00:00:00.000Z",
        }
        fakeDb.seedRawRows([
            fakeDb.toRow(healthy),
            {
                id: "cp_null_trainee",
                schema_version: 1,
                name: "Bad Trainee Row",
                name_key: "bad trainee row",
                trainee_name: null as any,
                scenario: "Grandmasters",
                notes: "",
                overrides: "{}",
                created_at: "2026-12-01T00:00:00.000Z",
                updated_at: "2026-12-01T00:00:00.000Z",
            },
        ])
        const errSpy = jest.spyOn(console, "error").mockImplementation(() => {})
        try {
            const store = createCustomPresetsStore(fakeDb.adapter)
            const loaded = await store.getAll()
            expect(loaded).toHaveLength(1)
            expect(loaded[0].id).toBe("cp_valid_01")
            expect(errSpy).toHaveBeenCalled()
        } finally {
            errSpy.mockRestore()
        }
    })

    it("serializes concurrent store.save calls at capacity so only one succeeds", async () => {
        const fakeDb = createFakeCustomPresetDb()
        const seed: DatabaseCustomPreset[] = Array.from({ length: MAX_TOTAL_CUSTOM_PRESETS - 1 }, (_, idx) => ({
            id: `cp_cap_${idx}`,
            schema_version: 1,
            name: `Cap ${idx}`,
            name_key: `cap ${idx}`,
            trainee_name: "Oguri Cap",
            scenario: "Grandmasters",
            notes: "",
            overrides: "{}",
            created_at: "2026-12-01T00:00:00.000Z",
            updated_at: "2026-12-01T00:00:00.000Z",
        }))
        fakeDb.seedRawRows(seed)
        const store = createCustomPresetsStore(fakeDb.adapter)

        const makePreset = (id: string, name: string): CustomPreset => ({
            id,
            schemaVersion: 1,
            name,
            traineeName: "Oguri Cap",
            scenario: "Grandmasters",
            overrides: {},
            createdAt: "2026-12-01T00:00:00.000Z",
            updatedAt: "2026-12-01T00:00:00.000Z",
        })

        const results = await Promise.allSettled([
            store.save(makePreset("cp_race_1", "Race One")),
            store.save(makePreset("cp_race_2", "Race Two")),
        ])

        const fulfilled = results.filter((r) => r.status === "fulfilled")
        const rejected = results.filter((r): r is PromiseRejectedResult => r.status === "rejected")
        expect(fulfilled).toHaveLength(1)
        expect(rejected).toHaveLength(1)
        expect(String(rejected[0].reason)).toMatch(new RegExp(`Maximum limit of ${MAX_TOTAL_CUSTOM_PRESETS} custom presets reached`))
        expect(await store.getAll()).toHaveLength(MAX_TOTAL_CUSTOM_PRESETS)
    })

    it("formats live custom preset keys without a lookup list as Custom in presetLine and formatChange", () => {
        expect(presetLine("custom:cp_live", "", undefined, "Live Ace")).toBe("Live Ace · Custom")
        expect(presetLine("custom:cp_live", "Grandmasters", [], "Live Ace")).toBe("Live Ace · Deleted custom preset · Grandmasters")

        const { oldText, newText } = formatChange(
            [{ inGameName: "Oguri Cap", presetKey: "Oguri Cap", scenario: "Grandmasters" }],
            [{ inGameName: "Oguri Cap", presetKey: "custom:cp_live", customPresetName: "Live Ace", scenario: "Grandmasters" }]
        )
        expect(oldText).not.toContain("Deleted custom preset")
        expect(newText).not.toContain("Deleted custom preset")
        expect(newText).toContain("preset Live Ace · Custom")
    })

    it("accepts real game event titles containing 'Secret' and rejects non-integer event override values fail-closed", () => {
        const validResult = validateCustomPreset({
            name: "Secret Event Titles",
            traineeName: "El Condor Pasa",
            scenario: "Grandmasters",
            overrides: {
                trainingEvent: {
                    characterEventOverrides: { "El Condor Pasa|Mile Secrets!": 0 },
                    supportEventOverrides: { "El Condor Pasa|Secret Notebook!": 1 },
                },
            },
        })
        expect(validResult.ok).toBe(true)
        expect(validResult.errors).toEqual([])
        expect(validResult.sanitized).not.toBeNull()

        const sanitized = sanitizeOverridesForExport(validResult.sanitized!.overrides)
        expect(sanitized.trainingEvent?.characterEventOverrides).toEqual({ "El Condor Pasa|Mile Secrets!": 0 })
        expect(sanitized.trainingEvent?.supportEventOverrides).toEqual({ "El Condor Pasa|Secret Notebook!": 1 })

        const invalidResult = validateCustomPreset({
            name: "Bad Event Value",
            traineeName: "El Condor Pasa",
            scenario: "Grandmasters",
            overrides: {
                trainingEvent: {
                    characterEventOverrides: { "El Condor Pasa|Mile Secrets!": "token_value" as any },
                },
            },
        })
        expect(invalidResult.ok).toBe(false)
        expect(invalidResult.errors.some((e) => e.code === "INVALID_FIELD_TYPE")).toBe(true)
    })

    it("keeps MAX_BUNDLE_PRESETS in parity with MAX_TOTAL_CUSTOM_PRESETS (500)", () => {
        expect(MAX_BUNDLE_PRESETS).toBe(MAX_TOTAL_CUSTOM_PRESETS)
        expect(MAX_TOTAL_CUSTOM_PRESETS).toBe(500)
    })

    it("rejects duplicate overwrite targets in a single import commit plan with CONFLICT_COLLISION", () => {
        const existing: CustomPreset = {
            id: "cp_dup_target",
            schemaVersion: 1,
            name: "Target Ace",
            traineeName: "Oguri Cap",
            scenario: "Grandmasters",
            overrides: {},
            createdAt: "2026-12-01T00:00:00.000Z",
            updatedAt: "2026-12-01T00:00:00.000Z",
        }
        const entry0Preset: CustomPreset = {
            ...existing,
            name: "Target Ace By ID",
        }
        const entry1Preset: CustomPreset = {
            ...existing,
            id: "cp_temp_other",
            name: "Target Ace",
        }
        const plan: CustomPresetImportPlan = {
            ok: true,
            fileKind: "bundle",
            globalErrors: [],
            entries: [
                {
                    index: 0,
                    rawName: entry0Preset.name,
                    sanitized: entry0Preset,
                    hasExplicitId: true,
                    errors: [],
                    warnings: [],
                    conflict: {
                        conflictKind: "same_id",
                        existing,
                        suggestedRename: "Target Ace By ID",
                        diff: [],
                    },
                    defaultResolution: "skip",
                },
                {
                    index: 1,
                    rawName: entry1Preset.name,
                    sanitized: entry1Preset,
                    hasExplicitId: false,
                    errors: [],
                    warnings: [],
                    conflict: {
                        conflictKind: "same_name_and_scenario",
                        existing,
                        suggestedRename: "Target Ace (2)",
                        diff: [],
                    },
                    defaultResolution: "skip",
                },
            ],
        }

        const commit = resolveImportCommitPlan(plan, [existing], { 0: "overwrite", 1: "overwrite" })
        expect(commit.ok).toBe(false)
        expect(commit.errors.some((e) => e.code === "CONFLICT_COLLISION")).toBe(true)
    })

    it("reports a scenario diff item in computePresetConflictDiff when scenarios differ", () => {
        const existing: CustomPreset = {
            id: "cp_scen_01",
            schemaVersion: 1,
            name: "Scenario Ace",
            traineeName: "Oguri Cap",
            scenario: "URA Finale",
            overrides: {},
            createdAt: "2026-12-01T00:00:00.000Z",
            updatedAt: "2026-12-01T00:00:00.000Z",
        }
        const incoming: CustomPreset = {
            ...existing,
            scenario: "Grandmasters",
        }

        const diff = computePresetConflictDiff(existing, incoming)
        expect(diff).toEqual(
            expect.arrayContaining([
                expect.objectContaining({
                    path: "scenario",
                    oldText: "URA Finale",
                    newText: "Grandmasters",
                }),
            ])
        )
    })

    it("keeps a free incoming name on same_id-only rename conflicts and inserts it without suffix", async () => {
        const existing: CustomPreset = {
            id: "cp_1",
            schemaVersion: 1,
            name: "Old Ace",
            traineeName: "Oguri Cap",
            scenario: "Grandmasters",
            overrides: {},
            createdAt: "2026-12-01T00:00:00.000Z",
            updatedAt: "2026-12-01T00:00:00.000Z",
        }
        const fakeDb = createFakeCustomPresetDb()
        fakeDb.seedRawRows([fakeDb.toRow(existing)])
        const store = createCustomPresetsStore(fakeDb.adapter)

        const incomingJson = JSON.stringify({
            kind: CUSTOM_PRESET_SINGLE_KIND,
            schemaVersion: 1,
            preset: {
                id: "cp_1",
                name: "Fresh Ace",
                traineeName: "Oguri Cap",
                scenario: "Grandmasters",
                overrides: {},
            },
        })

        const plan = parseAndValidateCustomPresetImport(incomingJson, await store.getAll())
        expect(plan.ok).toBe(true)
        const conflict = plan.entries[0].conflict
        expect(conflict).not.toBeNull()
        expect(conflict!.conflictKind).toBe("same_id")
        expect(conflict!.suggestedRename).toBe("Fresh Ace")

        const commitRes = await store.commitImportPlan(plan, { 0: "rename" })
        expect(commitRes).toMatchObject({ added: 1, updated: 0, skipped: 0 })
        const rows = await store.getAll()
        expect(rows).toHaveLength(2)
        expect(rows.some((r) => r.name === "Old Ace" && r.id === "cp_1")).toBe(true)
        expect(rows.some((r) => r.name === "Fresh Ace" && r.id !== "cp_1")).toBe(true)
    })

    it("rejects misrouted full settings exports even when schemaVersion is present", () => {
        const misrouted = parseAndValidateCustomPresetImport(
            JSON.stringify({
                schemaVersion: 1,
                general: { scenario: "Grandmasters" },
                training: { maximumFailureChance: 15 },
            }),
            []
        )
        expect(misrouted.ok).toBe(false)
        expect(misrouted.globalErrors.some((e) => e.code === "SETTINGS_EXPORT_MISROUTED")).toBe(true)
    })

    it("tracks hydration state via store.isHydrated() before and after hydrate()", async () => {
        const fakeDb = createFakeCustomPresetDb()
        const store = createCustomPresetsStore(fakeDb.adapter)
        expect(store.isHydrated()).toBe(false)
        await store.hydrate()
        expect(store.isHydrated()).toBe(true)
    })

    it("never saves, imports, exports, or applies racing.alarmClockPolicy (player-owned Carat setting)", () => {
        // 1. Import warns and strips alarmClockPolicy ("Always")
        const importPlan = parseAndValidateCustomPresetImport(
            JSON.stringify({
                kind: CUSTOM_PRESET_SINGLE_KIND,
                schemaVersion: 1,
                preset: {
                    name: "Clock Stripped",
                    traineeName: "Oguri Cap",
                    scenario: "Grandmasters",
                    overrides: {
                        racing: {
                            alarmClockPolicy: "Always",
                            enableFarmingFans: true,
                        },
                    },
                },
            }),
            []
        )
        expect(importPlan.ok).toBe(true)
        expect(importPlan.entries[0].errors).toEqual([])
        expect(importPlan.entries[0].warnings.some((w) => w.code === "IGNORED_USER_GLOBAL_SETTING" && w.path === "overrides.racing.alarmClockPolicy")).toBe(true)
        expect(importPlan.entries[0].sanitized!.overrides.racing?.alarmClockPolicy).toBeUndefined()
        expect(importPlan.entries[0].sanitized!.overrides.racing?.enableFarmingFans).toBe(true)

        // 2. Save current settings never captures alarmClockPolicy even when player has "Always"
        const live = makeTestSettings()
        live.general.scenario = "Grandmasters"
        live.racing.alarmClockPolicy = "Always"
        const built = buildCustomPresetFromSettings(live, {
            name: "Player Clock Build",
            traineeName: "Oguri Cap",
            scenario: "Grandmasters",
        })
        expect(built.validation.ok).toBe(true)
        expect(built.preset!.overrides.racing?.alarmClockPolicy).toBeUndefined()

        // 3. Export sanitizer strips alarmClockPolicy from a legacy/raw preset object
        const rawWithClock: CustomPreset = {
            ...built.preset!,
            overrides: {
                ...built.preset!.overrides,
                racing: {
                    ...(built.preset!.overrides.racing ?? {}),
                    alarmClockPolicy: "Always",
                },
            },
        }
        const exported = JSON.parse(serializeCustomPresetExport(rawWithClock))
        expect(exported.preset.overrides.racing?.alarmClockPolicy).toBeUndefined()

        // 4. Apply preserves the player's own alarmClockPolicy ("Never" and non-default "G1Only")
        const baseNever = makeTestSettings()
        baseNever.racing.alarmClockPolicy = "Never"
        const appliedNever = applyCustomPresetToSettings(baseNever, rawWithClock)
        expect(appliedNever.racing.alarmClockPolicy).toBe("Never")

        const baseG1 = makeTestSettings()
        baseG1.racing.alarmClockPolicy = "G1Only"
        const appliedG1 = applyCustomPresetToSettings(baseG1, rawWithClock)
        expect(appliedG1.racing.alarmClockPolicy).toBe("G1Only")
    })

    it("treats racing.disableRaceRetries as a personal setting (ignored on import, omitted on save/export, preserved on apply)", () => {
        const importPlan = parseAndValidateCustomPresetImport(
            JSON.stringify({
                kind: CUSTOM_PRESET_SINGLE_KIND,
                schemaVersion: 1,
                preset: {
                    name: "Retries Stripped",
                    traineeName: "Oguri Cap",
                    scenario: "Grandmasters",
                    overrides: {
                        racing: {
                            disableRaceRetries: true,
                            enableFarmingFans: true,
                        },
                    },
                },
            }),
            []
        )
        expect(importPlan.ok).toBe(true)
        expect(importPlan.entries[0].errors).toEqual([])
        expect(importPlan.entries[0].warnings.some((w) => w.code === "IGNORED_PERSONAL_SETTING" && w.path === "overrides.racing.disableRaceRetries")).toBe(true)
        expect(importPlan.entries[0].sanitized!.overrides.racing?.disableRaceRetries).toBeUndefined()
        expect(importPlan.entries[0].sanitized!.overrides.racing?.enableFarmingFans).toBe(true)

        const live = makeTestSettings()
        live.general.scenario = "Grandmasters"
        live.racing.disableRaceRetries = true
        const built = buildCustomPresetFromSettings(live, {
            name: "Player Retries Build",
            traineeName: "Oguri Cap",
            scenario: "Grandmasters",
        })
        expect(built.validation.ok).toBe(true)
        expect(built.preset!.overrides.racing?.disableRaceRetries).toBeUndefined()

        const baseKeep = makeTestSettings()
        baseKeep.racing.disableRaceRetries = true
        const applied = applyCustomPresetToSettings(baseKeep, built.preset!)
        expect(applied.racing.disableRaceRetries).toBe(true)
    })

    it("leaves built-in-omitted player settings untouched unless the custom preset explicitly sets them", () => {
        const base = makeTestSettings()
        // Built-in-omitted player settings customized by the player
        base.scenarioOverrides.grandConcertQuickMode = "shorten_all"
        base.scenarioOverrides.trackblazerConsecutiveRacesLimit = 4
        base.scenarioOverrides.trackblazerLowMainStatGainItemFloor = 22
        base.scenarioOverrides.trackblazerSkipEmpoweringMegaphoneBelowGain = 10
        base.scenarioOverrides.trackblazerSkipMotivatingMegaphoneBelowGain = 12
        base.scenarioOverrides.trackblazerSkipCoachingMegaphoneBelowGain = 14
        base.scenarioOverrides.trackblazerPreferredDistances = ["Mile"]
        base.scenarioOverrides.trackblazerPreferredSurfaces = ["Turf"]
        base.training.manualStatCap = 1500
        base.training.enableDeckValidation = false
        base.training.deckValidationMinAptitude = "A"
        base.training.enableDeckConcentrationCheck = true
        base.training.deckConcentrationCardFloor = 3
        base.training.enablePrioritizeNearMaxFriendship = false
        base.training.enableTrainingLevelWeighting = false
        base.racing.ignoreLowEnergyRacingBlock = false
        base.skills.skipDoubleCircleUpgrades = true
        base.general.enableDatingSchedule = true
        base.general.datingSchedulePreset = "custom"
        base.general.recreationTurns = [30, 40]
        base.general.purePassionTurn = 35
        base.general.recreationTotalOutings = 5
        base.general.enableRecreationCatchUp = false
        // Preset-owned settings from a previous trainee (must still reset)
        base.training.statPrioritization = ["Guts", "Power", "Stamina", "Speed", "Wit"]
        base.training.maximumFailureChance = 5
        base.training.moodFloor = "Great"
        base.racing.enableRacingPlan = true
        base.skills.skillSpendObjective = "safe_completion"

        const sparsePreset: CustomPreset = {
            id: "cp_sparse_gm",
            schemaVersion: 1,
            name: "Sparse GM",
            traineeName: "Oguri Cap",
            scenario: "Grandmasters",
            overrides: {
                general: { scenario: "Grandmasters" },
            },
            createdAt: "2026-12-20T00:00:00.000Z",
            updatedAt: "2026-12-20T00:00:00.000Z",
        }

        const appliedSparse = applyCustomPresetToSettings(base, sparsePreset)
        // Player settings left alone when omitted
        expect(appliedSparse.scenarioOverrides.grandConcertQuickMode).toBe("shorten_all")
        expect(appliedSparse.scenarioOverrides.trackblazerConsecutiveRacesLimit).toBe(4)
        expect(appliedSparse.scenarioOverrides.trackblazerLowMainStatGainItemFloor).toBe(22)
        expect(appliedSparse.scenarioOverrides.trackblazerSkipEmpoweringMegaphoneBelowGain).toBe(10)
        expect(appliedSparse.scenarioOverrides.trackblazerSkipMotivatingMegaphoneBelowGain).toBe(12)
        expect(appliedSparse.scenarioOverrides.trackblazerSkipCoachingMegaphoneBelowGain).toBe(14)
        expect(appliedSparse.scenarioOverrides.trackblazerPreferredDistances).toEqual(["Mile"])
        expect(appliedSparse.scenarioOverrides.trackblazerPreferredSurfaces).toEqual(["Turf"])
        expect(appliedSparse.training.manualStatCap).toBe(1500)
        expect(appliedSparse.training.enableDeckValidation).toBe(false)
        expect(appliedSparse.training.deckValidationMinAptitude).toBe("A")
        expect(appliedSparse.training.enableDeckConcentrationCheck).toBe(true)
        expect(appliedSparse.training.deckConcentrationCardFloor).toBe(3)
        expect(appliedSparse.training.enablePrioritizeNearMaxFriendship).toBe(false)
        expect(appliedSparse.training.enableTrainingLevelWeighting).toBe(false)
        expect(appliedSparse.racing.ignoreLowEnergyRacingBlock).toBe(false)
        expect(appliedSparse.skills.skipDoubleCircleUpgrades).toBe(true)
        expect(appliedSparse.general.enableDatingSchedule).toBe(true)
        expect(appliedSparse.general.datingSchedulePreset).toBe("custom")
        expect(appliedSparse.general.recreationTurns).toEqual([30, 40])
        expect(appliedSparse.general.purePassionTurn).toBe(35)
        expect(appliedSparse.general.recreationTotalOutings).toBe(5)
        expect(appliedSparse.general.enableRecreationCatchUp).toBe(false)
        // Preset-owned settings still reset to baseline
        expect(appliedSparse.training.statPrioritization).toEqual(["Wit", "Speed", "Power", "Stamina", "Guts"])
        expect(appliedSparse.training.maximumFailureChance).toBe(20)
        expect(appliedSparse.training.moodFloor).toBe("Good")
        expect(appliedSparse.racing.enableRacingPlan).toBe(false)
        expect(appliedSparse.skills.skillSpendObjective).toBe("rank")

        // When explicitly set by the preset, those settings ARE applied
        const explicitPreset: CustomPreset = {
            ...sparsePreset,
            id: "cp_explicit_gc",
            scenario: "Grand Concert",
            overrides: {
                general: { scenario: "Grand Concert" },
                training: { manualStatCap: 1600, enableDeckValidation: true },
                skills: { skipDoubleCircleUpgrades: false },
                scenarioOverrides: { grandConcertQuickMode: "trainee_only" },
            },
        }
        const appliedExplicit = applyCustomPresetToSettings(base, explicitPreset)
        expect(appliedExplicit.scenarioOverrides.grandConcertQuickMode).toBe("trainee_only")
        expect(appliedExplicit.training.manualStatCap).toBe(1600)
        expect(appliedExplicit.training.enableDeckValidation).toBe(true)
        expect(appliedExplicit.skills.skipDoubleCircleUpgrades).toBe(false)
        // Still leaves other omitted player settings untouched
        expect(appliedExplicit.training.deckValidationMinAptitude).toBe("A")
        expect(appliedExplicit.racing.ignoreLowEnergyRacingBlock).toBe(false)
    })

    it("warns and coerces skills.plans.skillPointCheck.enabled to true on import, export, and apply", () => {
        // 1. Import warns and coerces false -> true instead of rejecting
        const importPlan = parseAndValidateCustomPresetImport(
            JSON.stringify({
                kind: CUSTOM_PRESET_SINGLE_KIND,
                schemaVersion: 1,
                preset: {
                    name: "Threshold Disabled Import",
                    traineeName: "Oguri Cap",
                    scenario: "Grandmasters",
                    overrides: {
                        skills: {
                            plans: {
                                skillPointCheck: {
                                    enabled: false,
                                    strategy: "optimize_skills",
                                    plan: "",
                                },
                                preFinals: {
                                    enabled: false,
                                    strategy: "optimize_skills",
                                    plan: "",
                                },
                            },
                        },
                    },
                },
            }),
            []
        )
        expect(importPlan.ok).toBe(true)
        expect(importPlan.entries[0].errors).toEqual([])
        expect(importPlan.entries[0].warnings.some((w) => w.code === "SKILL_POINT_CHECK_PLAN_FORCED_ON" && w.path === "overrides.skills.plans.skillPointCheck.enabled")).toBe(true)
        expect(importPlan.entries[0].sanitized!.overrides.skills!.plans!.skillPointCheck!.enabled).toBe(true)
        // Other plans may still be disabled explicitly
        expect(importPlan.entries[0].sanitized!.overrides.skills!.plans!.preFinals!.enabled).toBe(false)

        // 2. Sanitizer and apply both coerce legacy/raw DB presets with enabled: false to true
        const legacyRawPreset: CustomPreset = {
            id: "cp_legacy_spc_off",
            schemaVersion: 1,
            name: "Legacy Disabled Threshold Plan",
            traineeName: "Oguri Cap",
            scenario: "Grandmasters",
            overrides: {
                skills: {
                    plans: {
                        skillPointCheck: {
                            enabled: false,
                            strategy: "optimize_skills",
                            plan: "",
                        },
                    },
                },
            },
            createdAt: "2026-12-20T00:00:00.000Z",
            updatedAt: "2026-12-20T00:00:00.000Z",
        }
        const sanitized = sanitizeOverridesForExport(legacyRawPreset.overrides)
        expect(sanitized.skills!.plans!.skillPointCheck!.enabled).toBe(true)

        const base = makeTestSettings()
        base.skills.enableSkillPointCheck = true
        base.skills.plans.skillPointCheck.enabled = false
        const applied = applyCustomPresetToSettings(base, legacyRawPreset)
        expect(applied.skills.plans.skillPointCheck.enabled).toBe(true)
    })

    it("re-applies an overwritten custom preset when it is the one currently applied on Home", () => {
        const original: CustomPreset = {
            id: "cp_kita_home",
            schemaVersion: 1,
            name: "Kitasan CM23",
            traineeName: "Kitasan Black",
            scenario: "Grandmasters",
            overrides: {
                general: { scenario: "Grandmasters" },
                training: { maximumFailureChance: 15 },
            },
            createdAt: "2026-12-20T00:00:00.000Z",
            updatedAt: "2026-12-20T00:00:00.000Z",
        }
        const appliedInitial = applyCustomPresetToSettings(makeTestSettings(), original)
        expect(getAppliedCustomPresetId(appliedInitial)).toBe("cp_kita_home")
        expect(appliedInitial.general.appliedPresetTrainee).toBe("Kitasan Black")
        expect(appliedInitial.general.appliedPresetTraineeExcludes).not.toBe("")

        // Overwriting an UNRELATED preset leaves Home settings untouched
        const unrelated: CustomPreset = {
            ...original,
            id: "cp_other",
            name: "Other Preset",
            traineeName: "Oguri Cap",
        }
        const untouched = reapplyOverwrittenCustomPresetIfApplied(appliedInitial, [unrelated])
        expect(untouched.reappliedPreset).toBeNull()
        expect(untouched.settings).toBe(appliedInitial)

        // Overwriting the APPLIED preset from base Kitasan -> Crane's Ambition updates Start trainee, excludes, snapshot, and overrides
        const overwritten: CustomPreset = {
            ...original,
            traineeName: "Kitasan Black (Crane's Ambition)",
            overrides: {
                general: { scenario: "Grandmasters" },
                training: { maximumFailureChance: 10 },
            },
            updatedAt: "2026-12-21T00:00:00.000Z",
        }
        const synced = reapplyOverwrittenCustomPresetIfApplied(appliedInitial, [overwritten])
        expect(synced.reappliedPreset?.id).toBe("cp_kita_home")
        expect(synced.settings.general.appliedPresetTrainee).toBe("[Crane's Ambition] Kitasan Black")
        expect(synced.settings.general.appliedPresetTraineeExcludes).toBe("")
        expect(synced.settings.training.maximumFailureChance).toBe(10)
        const snap = JSON.parse(synced.settings.racing.appliedRacingSnapshot)
        expect(snap.traineeName).toBe("Kitasan Black (Crane's Ambition)")
        expect(snap.customPresetUpdatedAt).toBe("2026-12-21T00:00:00.000Z")

        // Overwriting the applied preset to "Any Trainee" clears appliedPresetTrainee and excludes
        const overwrittenUniversal: CustomPreset = {
            ...overwritten,
            traineeName: "",
            updatedAt: "2026-12-22T00:00:00.000Z",
        }
        const syncedUniversal = reapplyOverwrittenCustomPresetIfApplied(synced.settings, [overwrittenUniversal])
        expect(syncedUniversal.settings.general.appliedPresetTrainee).toBe("")
        expect(syncedUniversal.settings.general.appliedPresetTraineeExcludes).toBe("")
    })
})
