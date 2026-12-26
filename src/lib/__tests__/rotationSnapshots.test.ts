import {
    buildRotationSnapshotRows,
    baseCharacter,
    deriveInGameName,
    deriveExcludeOutfits,
    formatMissingRotationPreset,
    patchRotationEntryForPreset,
    presetLine,
    presetOutfitLabel,
    presetSubtitle,
    presetTraineeName,
    reconcileRotationEntriesForCustomPresets,
} from "../rotationSnapshots"
import { characterPresets } from "../../data/characterPresets"
import { createCustomPresetBaseline, type CustomPreset } from "../customPresets"

// ===========================================================================
// buildRotationSnapshotRows
// ===========================================================================

describe("buildRotationSnapshotRows", () => {
    // Use a real preset so the (presetKey, scenario) lookup resolves; index 0 keeps the test robust
    // to preset renames/reordering (it asserts on structure, never on a specific preset's content).
    const preset = characterPresets[0]

    // A base that carries both the big static reference DBs (which must be EXCLUDED from snapshots)
    // and ordinary per-trainee keys (which must be RETAINED), plus the control categories.
    const baseSettings = {
        general: { scenario: "Placeholder Scenario", enablePopupCheck: true },
        trainingEvent: {
            characterEventData: { huge: "x".repeat(1000) },
            supportEventData: { huge: "y".repeat(1000) },
            scenarioEventData: { huge: "z".repeat(1000) },
            supportEventOverrides: {},
            scenarioEventOverrides: {},
            ocrConfidence: 80,
        },
        racing: {
            racingPlanData: "B".repeat(1000),
            racingPlan: "[]",
            enableRacingPlan: true,
            enableMandatoryRacingPlan: false,
        },
        runQueue: { enableRunQueue: true, enableTraineeRotation: true },
        queueState: { currentRun: 2 },
        // discord holds the bot token (global config, must NOT be snapshotted per-trainee); misc holds
        // the profile label that must be excluded, the cached settings text the snapshot replaces, and
        // an ordinary key that must be retained.
        discord: { discordToken: "secret-token-123", enableDiscordNotifications: false },
        misc: { currentProfileName: "MyProfile", formattedSettingsString: "cached dump", enableSettingsDisplay: true },
        // skills carries the user's global skill-spend choice: threshold 750 with the mid-career check
        // turned OFF ("Career end"). Every preset ships skillPointCheck 350 AND enableSkillPointCheck true,
        // so BOTH base values must survive the merge - the enable flag is deliberately the opposite of the
        // preset's so its assertion actually discriminates (regression guard for the clobber bug).
        skills: { skillPointCheck: 750, enableSkillPointCheck: false, preferredRunningStyle: "inherit" },
    } as any

    const { rows, missing } = buildRotationSnapshotRows(baseSettings, [{ inGameName: "Test", presetKey: preset.name, scenario: preset.scenario }])

    it("resolves the preset (no missing entries) and produces rows", () => {
        expect(missing).toHaveLength(0)
        expect(rows.length).toBeGreaterThan(0)
    })

    it("namespaces every row with the rot0_ prefix", () => {
        expect(rows.every((r) => r.category.startsWith("rot0_"))).toBe(true)
    })

    it("excludes the static reference databases (the keys that bloated the DB)", () => {
        for (const key of ["characterEventData", "supportEventData", "scenarioEventData", "racingPlanData"]) {
            expect(rows.find((r) => r.key === key)).toBeUndefined()
        }
    })

    it("retains per-trainee config keys in the snapshot", () => {
        expect(rows.find((r) => r.category === "rot0_trainingEvent" && r.key === "supportEventOverrides")).toBeDefined()
        expect(rows.find((r) => r.category === "rot0_racing" && r.key === "racingPlan")).toBeDefined()
    })

    it("excludes the queue/rotation control categories", () => {
        expect(rows.find((r) => r.category === "rot0_runQueue" || r.category === "rot0_queueState")).toBeUndefined()
    })

    it("excludes the discord category and the profile label (no secret/stale-state leak into snapshots)", () => {
        expect(rows.find((r) => r.category === "rot0_discord")).toBeUndefined()
        expect(rows.find((r) => r.value === "secret-token-123")).toBeUndefined()
        expect(rows.find((r) => r.category === "rot0_misc" && r.key === "currentProfileName")).toBeUndefined()
    })

    it("replaces the base's cached settings text, with an empty one when these partial settings cannot be printed", () => {
        expect(rows.find((r) => r.category === "rot0_misc" && r.key === "formattedSettingsString")?.value).toBe("")
    })

    it("retains ordinary (non-denylisted) misc keys", () => {
        expect(rows.find((r) => r.category === "rot0_misc" && r.key === "enableSettingsDisplay")).toBeDefined()
    })

    it("forces the entry's scenario into general.scenario", () => {
        const scenarioRow = rows.find((r) => r.category === "rot0_general" && r.key === "scenario")
        expect(scenarioRow?.value).toBe(preset.scenario)
    })

    it("stamps the entry's own trainee identity into the snapshot (single-run verification source)", () => {
        // The snapshot rows become the LIVE settings when the rotation applies them, so each entry
        // must carry ITS trainee - a stale appliedPresetTrainee inherited from the base would make
        // a later single run verify Trainee Select against the wrong trainee on purpose.
        const traineeRow = rows.find((r) => r.category === "rot0_general" && r.key === "appliedPresetTrainee")
        expect(traineeRow?.value).toBe("Test")
        const excludesRow = rows.find((r) => r.category === "rot0_general" && r.key === "appliedPresetTraineeExcludes")
        expect(excludesRow?.value).toBe("")
    })

    it("stamps each rotation entry's optional support deck and resets stale base decks to 0", () => {
        const dirtyBase = { ...baseSettings, general: { ...baseSettings.general, appliedRotationSupportDeckIndex: 8 } }
        const { rows: deckRows, missing: deckMissing } = buildRotationSnapshotRows(dirtyBase, [
            { inGameName: "First", presetKey: preset.name, scenario: preset.scenario, supportDeckIndex: 4 },
            { inGameName: "Second", presetKey: preset.name, scenario: preset.scenario },
            { inGameName: "Third", presetKey: preset.name, scenario: preset.scenario, supportDeckIndex: 0 },
            { inGameName: "Fourth", presetKey: preset.name, scenario: preset.scenario, supportDeckIndex: 11 },
        ])
        expect(deckMissing).toHaveLength(0)
        expect(deckRows.find((r) => r.category === "rot0_general" && r.key === "appliedRotationSupportDeckIndex")?.value).toBe(4)
        expect(deckRows.find((r) => r.category === "rot1_general" && r.key === "appliedRotationSupportDeckIndex")?.value).toBe(0)
        expect(deckRows.find((r) => r.category === "rot2_general" && r.key === "appliedRotationSupportDeckIndex")?.value).toBe(0)
        expect(deckRows.find((r) => r.category === "rot3_general" && r.key === "appliedRotationSupportDeckIndex")?.value).toBe(0)
    })

    it("stamps each rotation entry's optional preferred borrow and clears stale base borrows", () => {
        const dirtyBase = { ...baseSettings, general: { ...baseSettings.general, appliedRotationPreferredBorrowName: "Progenitors and Guides" } }
        const { rows: borrowRows, missing: borrowMissing } = buildRotationSnapshotRows(dirtyBase, [
            { inGameName: "First", presetKey: preset.name, scenario: preset.scenario, preferredBorrowName: " Light Hello " },
            { inGameName: "Second", presetKey: preset.name, scenario: preset.scenario },
            { inGameName: "Third", presetKey: preset.name, scenario: preset.scenario, preferredBorrowName: "   " },
        ])
        expect(borrowMissing).toHaveLength(0)
        expect(borrowRows.find((r) => r.category === "rot0_general" && r.key === "appliedRotationPreferredBorrowName")?.value).toBe("Light Hello")
        expect(borrowRows.find((r) => r.category === "rot1_general" && r.key === "appliedRotationPreferredBorrowName")?.value).toBe("")
        expect(borrowRows.find((r) => r.category === "rot2_general" && r.key === "appliedRotationPreferredBorrowName")?.value).toBe("")
    })

    it("preserves the user's skill-spend threshold + enable flag over the preset's uniform values", () => {
        // Base = user's choice (threshold 750, mid-career check OFF); every preset ships 350 + check ON.
        // Both base values must win the merge. The threshold assertion (750 vs the preset's 350) and the
        // enable assertion (false vs the preset's true) each fail if their own preservation line is dropped
        // - the class of bug this change prevents (a "Career end" user silently re-enabled at every switch).
        const thresholdRow = rows.find((r) => r.category === "rot0_skills" && r.key === "skillPointCheck")
        expect(thresholdRow?.value).toBe(750)
        const enableRow = rows.find((r) => r.category === "rot0_skills" && r.key === "enableSkillPointCheck")
        expect(enableRow?.value).toBe(false)
    })

    it("stamps rank for an objective-less preset even when the base carries another objective", () => {
        // The leakage bug this stamp prevents: apply Copano URA (race_reward), then snapshot an
        // old preset - the spread over the base would carry race_reward onto a preset that never
        // asked for it. Index-0 is a pre-2A preset with no objective, and the base deliberately
        // carries the "wrong" one.
        const leakyBase = { ...baseSettings, skills: { ...baseSettings.skills, skillSpendObjective: "race_reward" } }
        const { rows: stampedRows } = buildRotationSnapshotRows(leakyBase, [{ inGameName: "Test", presetKey: preset.name, scenario: preset.scenario }])
        const objectiveRow = stampedRows.find((r) => r.category === "rot0_skills" && r.key === "skillSpendObjective")
        expect(objectiveRow?.value).toBe("rank")
    })

    it("stamps the preset's own objective when it declares one (Copano URA race_reward)", () => {
        const copanoUra = characterPresets.find((p) => p.name === "Copano Rickey" && p.scenario === "URA Finale")
        expect(copanoUra).toBeDefined()
        const { rows: copanoRows, missing: copanoMissing } = buildRotationSnapshotRows(baseSettings, [
            { inGameName: "Copano Rickey", presetKey: copanoUra!.name, scenario: copanoUra!.scenario },
        ])
        expect(copanoMissing).toHaveLength(0)
        const objectiveRow = copanoRows.find((r) => r.category === "rot0_skills" && r.key === "skillSpendObjective")
        expect(objectiveRow?.value).toBe("race_reward")
    })

    it("reports a removed preset as missing and still builds every valid row, leaving the rotation intact", () => {
        // A queue saved before a preset was removed must not throw or lose its other entries.
        const [first, second] = characterPresets
        const rotation = [
            { inGameName: "First", presetKey: first.name, scenario: first.scenario },
            { inGameName: "Daiwa Scarlet", presetKey: "Daiwa Scarlet (Legacy Farm)", scenario: "URA Finale" },
            { inGameName: "Third", presetKey: second.name, scenario: second.scenario },
        ]
        const before = JSON.parse(JSON.stringify(rotation))
        let result: ReturnType<typeof buildRotationSnapshotRows> | undefined
        expect(() => {
            result = buildRotationSnapshotRows(baseSettings, rotation)
        }).not.toThrow()
        expect(result!.missing).toEqual([{ index: 1, presetKey: "Daiwa Scarlet (Legacy Farm)", scenario: "URA Finale" }])
        const prefixes = new Set(result!.rows.map((r) => r.category.split("_")[0]))
        expect(prefixes).toEqual(new Set(["rot0", "rot2"]))
        expect(rotation).toEqual(before)
    })
})

// ===========================================================================
// preset-name parsing (In-Game Name / exclude-outfit derivation)
// ===========================================================================

describe("preset-name derivation", () => {
    it("derives '[Outfit] Name' for outfit-specific presets", () => {
        expect(deriveInGameName("El Condor Pasa (Kukulkan Warrior)")).toBe("[Kukulkan Warrior] El Condor Pasa")
    })

    it("passes plain character names through unchanged", () => {
        expect(deriveInGameName("Symboli Rudolf")).toBe("Symboli Rudolf")
    })

    it("derives the bare character name for removed build-variant names - no such banner exists in-game", () => {
        // Regression: "[Legacy Farm] Air Groove" as the OCR target scanned all 32 roster trainees at
        // 0.437 best score (threshold 0.86) and stopped the queue with "trainee not found". The presets
        // are gone, but saved settings and queues can still carry their names.
        expect(deriveInGameName("Air Groove (Legacy Farm)")).toBe("Air Groove")
        expect(deriveInGameName("Daiwa Scarlet (Legacy Farm)")).toBe("Daiwa Scarlet")
        expect(deriveInGameName("El Condor Pasa (Legacy Farm)")).toBe("El Condor Pasa")
        expect(deriveInGameName("Super Creek (Blue Farm)")).toBe("Super Creek")
    })

    it("strips both outfit and variant suffixes for character-identity comparison", () => {
        expect(baseCharacter("El Condor Pasa (Kukulkan Warrior)")).toBe("El Condor Pasa")
        expect(baseCharacter("Air Groove (Legacy Farm)")).toBe("Air Groove")
        expect(baseCharacter("Super Creek (Blue Farm)")).toBe("Super Creek")
        expect(baseCharacter("Air Groove")).toBe("Air Groove")
    })

    it("gives a removed variant name the same sibling-outfit protection as the plain base name", () => {
        // The bare "El Condor Pasa" target would also match "[Kukulkan Warrior] El Condor Pasa" on the
        // grid, so a stale legacy name must exclude the sibling outfit exactly like the plain preset does.
        expect(deriveExcludeOutfits("El Condor Pasa (Legacy Farm)")).toContain("Kukulkan Warrior")
        expect(deriveExcludeOutfits("El Condor Pasa")).toContain("Kukulkan Warrior")
    })

    it("never collects a build variant as an outfit to exclude", () => {
        for (const name of ["El Condor Pasa", "Air Groove", "Daiwa Scarlet", "Super Creek (Blue Farm)", "El Condor Pasa (Legacy Farm)"]) {
            expect(deriveExcludeOutfits(name)).not.toContain("Legacy Farm")
            expect(deriveExcludeOutfits(name)).not.toContain("Blue Farm")
        }
    })

    it("gives outfit-specific presets no exclusions (their full-banner target already disambiguates)", () => {
        expect(deriveExcludeOutfits("El Condor Pasa (Kukulkan Warrior)")).toEqual([])
    })

    it("excludes every non-base outfit in the outfit data, including ones without a preset", () => {
        expect(deriveExcludeOutfits("Agnes Tachyon")).toContain("Lunatic Lab")
        expect(deriveExcludeOutfits("Agnes Tachyon")).not.toContain("tach-nology")
    })

    it("finds the outfit data under its 'TM Opera O' spelling", () => {
        expect(deriveExcludeOutfits("T.M. Opera O")).toEqual(["New Year, Same Radiance!"])
    })
})

describe("preset display name vs trainee selection identity (traineeName)", () => {
    it("targets the real trainee 'Super Creek', never the phantom '[Blue Farm] Super Creek'", () => {
        // The live failure: deriveInGameName turned the display name into a nonexistent outfit target,
        // scored 0.000 against '[Murmuring Stream] Super Creek', and stopped the queue. A stale saved
        // name must still resolve to the real trainee now that the preset itself is gone.
        expect(deriveInGameName("Super Creek (Blue Farm)")).toBe("Super Creek")
        expect(deriveInGameName("Super Creek (Blue Farm)")).not.toBe("[Blue Farm] Super Creek")
        expect(deriveExcludeOutfits("Super Creek (Blue Farm)")).not.toContain("Blue Farm")
    })

    it("leaves presets without traineeName unchanged (backward compatible)", () => {
        expect(presetTraineeName("Symboli Rudolf")).toBe("Symboli Rudolf")
        expect(presetTraineeName("El Condor Pasa (Kukulkan Warrior)")).toBe("El Condor Pasa (Kukulkan Warrior)")
        expect(deriveInGameName("El Condor Pasa (Kukulkan Warrior)")).toBe("[Kukulkan Warrior] El Condor Pasa")
        expect(deriveInGameName("Super Creek")).toBe("Super Creek")
    })

    it("resolves each removed farm name to its real trainee, not '[Legacy Farm] <name>'", () => {
        for (const [display, trainee] of [
            ["Air Groove (Legacy Farm)", "Air Groove"],
            ["Daiwa Scarlet (Legacy Farm)", "Daiwa Scarlet"],
            ["El Condor Pasa (Legacy Farm)", "El Condor Pasa"],
        ] as const) {
            expect(deriveInGameName(display)).toBe(trainee)
            expect(deriveInGameName(display)).not.toBe(`[Legacy Farm] ${trainee}`)
        }
    })
})

// ===========================================================================
// Grass Wonder outfit disambiguation (Saintly Jade Cleric)
// ===========================================================================

describe("Grass Wonder outfit disambiguation (Saintly Jade Cleric)", () => {
    // Second owned outfit of the same character: the SJC presets are real-outfit presets
    // ("Grass Wonder (Saintly Jade Cleric)"), so they target the full banner, while the base
    // "Grass Wonder" presets keep a bare target and must now exclude the sibling outfit.
    it("targets the full '[Saintly Jade Cleric] Grass Wonder' banner for the SJC presets", () => {
        expect(presetTraineeName("Grass Wonder (Saintly Jade Cleric)")).toBe("Grass Wonder (Saintly Jade Cleric)")
        expect(deriveInGameName("Grass Wonder (Saintly Jade Cleric)")).toBe("[Saintly Jade Cleric] Grass Wonder")
    })

    it("keeps the base presets on the bare 'Grass Wonder' target", () => {
        expect(presetTraineeName("Grass Wonder")).toBe("Grass Wonder")
        expect(deriveInGameName("Grass Wonder")).toBe("Grass Wonder")
    })

    it("arms the base target's exclusion against the SJC banner (base never launches SJC)", () => {
        expect(deriveExcludeOutfits("Grass Wonder")).toContain("Saintly Jade Cleric")
    })

    it("gives the SJC target no exclusions (its outfit-prefixed banner already disambiguates)", () => {
        expect(deriveExcludeOutfits("Grass Wonder (Saintly Jade Cleric)")).toEqual([])
    })

    it("stamps the SJC identity and safe_completion objective into a rotation snapshot", () => {
        const base = {
            general: { scenario: "Placeholder", enablePopupCheck: true, appliedPresetTrainee: "Stale Trainee", appliedPresetTraineeExcludes: "Stale Outfit" },
            skills: { skillPointCheck: 750, enableSkillPointCheck: false, skillSpendObjective: "rank" },
        } as any
        const { rows, missing } = buildRotationSnapshotRows(base, [
            {
                inGameName: deriveInGameName("Grass Wonder (Saintly Jade Cleric)"),
                presetKey: "Grass Wonder (Saintly Jade Cleric)",
                scenario: "Unity Cup",
                excludeOutfits: deriveExcludeOutfits("Grass Wonder (Saintly Jade Cleric)"),
            },
        ])
        expect(missing).toHaveLength(0)
        expect(rows.find((r) => r.category === "rot0_general" && r.key === "appliedPresetTrainee")?.value).toBe("[Saintly Jade Cleric] Grass Wonder")
        expect(rows.find((r) => r.category === "rot0_general" && r.key === "appliedPresetTraineeExcludes")?.value).toBe("")
        expect(rows.find((r) => r.category === "rot0_skills" && r.key === "skillSpendObjective")?.value).toBe("safe_completion")
    })

    it("stamps the base identity, the SJC exclusion, and rank into a base Grass Wonder snapshot", () => {
        // A stale applied-SJC base would otherwise ride along; the base entry must carry its own
        // bare target plus the sibling exclusion, and must stamp rank over a leaky objective.
        const base = {
            general: { scenario: "Placeholder", enablePopupCheck: true },
            skills: { skillPointCheck: 750, enableSkillPointCheck: false, skillSpendObjective: "safe_completion" },
        } as any
        const { rows, missing } = buildRotationSnapshotRows(base, [
            {
                inGameName: deriveInGameName("Grass Wonder"),
                presetKey: "Grass Wonder",
                scenario: "Unity Cup",
                excludeOutfits: deriveExcludeOutfits("Grass Wonder"),
            },
        ])
        expect(missing).toHaveLength(0)
        expect(rows.find((r) => r.category === "rot0_general" && r.key === "appliedPresetTrainee")?.value).toBe("Grass Wonder")
        expect(rows.find((r) => r.category === "rot0_general" && r.key === "appliedPresetTraineeExcludes")?.value).toBe("Saintly Jade Cleric")
        expect(rows.find((r) => r.category === "rot0_skills" && r.key === "skillSpendObjective")?.value).toBe("rank")
    })
})

describe("outfit text shown to the player", () => {
    it("brackets an alternate outfit the way the game titles the card", () => {
        expect(presetOutfitLabel("Biwa Hayahide (Rouge Caroler)")).toBe("[Rouge Caroler]")
    })

    it("brackets a base outfit title that reads like code", () => {
        expect(presetOutfitLabel("Mihono Bourbon")).toBe("[MB-19890425]")
        expect(presetOutfitLabel("Biwa Hayahide")).toBe("[pf. Winning Equation...]")
    })

    it("shows a removed farm name as a build, never as an outfit", () => {
        expect(presetOutfitLabel("Daiwa Scarlet (Legacy Farm)")).toBe("Legacy Farm build")
        expect(presetOutfitLabel("Super Creek (Blue Farm)")).toBe("Blue Farm build")
    })

    it("labels every removed farm name in Home and rotation text as a build, never a bracketed outfit", () => {
        const removed = [
            ["Daiwa Scarlet (Legacy Farm)", "URA Finale", "Daiwa Scarlet"],
            ["El Condor Pasa (Legacy Farm)", "URA Finale", "El Condor Pasa"],
            ["Air Groove (Legacy Farm)", "URA Finale", "Air Groove"],
            ["Super Creek (Blue Farm)", "Unity Cup", "Super Creek"],
        ] as const
        for (const [name, scenario, trainee] of removed) {
            for (const text of [presetLine(name, scenario), presetSubtitle(name, scenario)]) {
                expect(text).toMatch(/ build/)
                expect(text).not.toMatch(/\[(Legacy|Blue) Farm\]/)
                expect(text).not.toContain("(")
            }
            expect(presetLine(name, scenario).startsWith(`${trainee} · `)).toBe(true)
        }
    })

    it("shows nothing for a preset with no known outfit", () => {
        expect(presetOutfitLabel("Nobody At All")).toBe("")
    })

    it("builds the Home and rotation subtitle with dots and no raw preset key", () => {
        expect(presetSubtitle("Biwa Hayahide (Rouge Caroler)", "URA Finale")).toBe("[Rouge Caroler] · URA Finale")
        expect(presetSubtitle("Super Creek (Blue Farm)", "Unity Cup")).toBe("Blue Farm build · Unity Cup")
        expect(presetSubtitle("Nobody At All", "URA Finale")).toBe("URA Finale")
        for (const p of characterPresets) {
            const text = presetSubtitle(p.name, p.scenario)
            expect(text).not.toContain("(")
            expect(text).not.toContain("\u2014")
        }
    })

    it("names a preset in warnings and the rotation row as character, outfit and scenario", () => {
        expect(presetLine("Biwa Hayahide (Rouge Caroler)", "URA Finale")).toBe("Biwa Hayahide · [Rouge Caroler] · URA Finale")
        expect(presetLine("Super Creek (Blue Farm)", "Unity Cup")).toBe("Super Creek · Blue Farm build · Unity Cup")
        expect(presetLine("Nobody At All", "URA Finale")).toBe("Nobody At All · URA Finale")
        for (const p of characterPresets) expect(presetLine(p.name, p.scenario)).not.toMatch(/[()\u2014]/)
    })
})

describe("patchRotationEntryForPreset", () => {
    it("updates inGameName and excludeOutfits when switching from an alternate outfit back to the base outfit", () => {
        const entry = {
            inGameName: "[Kukulkan Warrior] El Condor Pasa",
            presetKey: "El Condor Pasa (Kukulkan Warrior)",
            scenario: "URA Finale",
            excludeOutfits: [],
        }
        const patch = patchRotationEntryForPreset(entry, "El Condor Pasa", "URA Finale")
        expect(patch.presetKey).toBe("El Condor Pasa")
        expect(patch.inGameName).toBe("El Condor Pasa")
        expect(patch.excludeOutfits).toContain("Kukulkan Warrior")
    })

    it("updates inGameName and clears exclusions when switching from base to an alternate outfit", () => {
        const entry = {
            inGameName: "El Condor Pasa",
            presetKey: "El Condor Pasa",
            scenario: "URA Finale",
            excludeOutfits: ["Kukulkan Warrior"],
        }
        const patch = patchRotationEntryForPreset(entry, "El Condor Pasa (Kukulkan Warrior)", "Unity Cup")
        expect(patch).toEqual({
            presetKey: "El Condor Pasa (Kukulkan Warrior)",
            scenario: "Unity Cup",
            inGameName: "[Kukulkan Warrior] El Condor Pasa",
            excludeOutfits: [],
        })
    })

    it("updates inGameName when switching between two alternate outfits of the same character", () => {
        const entry = {
            inGameName: "[Frontline Elegance] Mejiro McQueen",
            presetKey: "Mejiro McQueen (Frontline Elegance)",
            scenario: "URA Finale",
            excludeOutfits: [],
        }
        const patch = patchRotationEntryForPreset(entry, "Mejiro McQueen (End of the Skies)", "URA Finale")
        expect(patch.inGameName).toBe("[End of the Skies] Mejiro McQueen")
    })

    it("preserves a user-customized inGameName when only the scenario changes for the same outfit", () => {
        const entry = {
            inGameName: "[El Numero 1] El Condor Pasa",
            presetKey: "El Condor Pasa",
            scenario: "URA Finale",
            excludeOutfits: ["Kukulkan Warrior"],
        }
        const patch = patchRotationEntryForPreset(entry, "El Condor Pasa", "Unity Cup")
        expect(patch.scenario).toBe("Unity Cup")
        expect(patch.inGameName).toBeUndefined()
    })

    it("fills a blank inGameName even when re-selecting the same preset", () => {
        const entry = {
            inGameName: "   ",
            presetKey: "El Condor Pasa",
            scenario: "URA Finale",
            excludeOutfits: [],
        }
        const patch = patchRotationEntryForPreset(entry, "El Condor Pasa", "URA Finale")
        expect(patch.inGameName).toBe("El Condor Pasa")
    })
})

// ===========================================================================
// Custom Presets in Trainee Rotation
// ===========================================================================

describe("custom presets in trainee rotation", () => {
    const customOguriGM: CustomPreset = {
        id: "cp_oguri_gm",
        schemaVersion: 1,
        name: "GM Mile Ace",
        traineeName: "Oguri Cap (Ashen Miracle)",
        scenario: "Grandmasters",
        overrides: {
            general: { scenario: "Grandmasters" },
            training: { moodFloor: "Great" },
            trainingStatTarget: { trainingMileStatTarget_speedStatTarget: 1500 },
            skills: { skillSpendObjective: "safe_completion" },
        },
        createdAt: "2026-12-01T00:00:00.000Z",
        updatedAt: "2026-12-01T00:00:00.000Z",
    }

    const customBaseOguri: CustomPreset = {
        id: "cp_base",
        schemaVersion: 1,
        name: "My Base Oguri",
        traineeName: "Oguri Cap",
        scenario: "Grandmasters",
        overrides: {},
        createdAt: "2026-12-01T00:00:00.000Z",
        updatedAt: "2026-12-01T00:00:00.000Z",
    }

    const customAltOguri: CustomPreset = {
        id: "cp_alt",
        schemaVersion: 1,
        name: "My Alt Oguri",
        traineeName: "Oguri Cap (Ashen Miracle)",
        scenario: "Grandmasters",
        overrides: {},
        createdAt: "2026-12-01T00:00:00.000Z",
        updatedAt: "2026-12-01T00:00:00.000Z",
    }

    const makeRotationBase = () => {
        const baseline = createCustomPresetBaseline()
        return {
            ...baseline,
            general: {
                ...baseline.general,
                scenario: "Placeholder Scenario",
                enablePopupCheck: true,
                waitDelay: 0.85,
            },
            trainingEvent: {
                ...baseline.trainingEvent,
                characterEventData: { huge: "x".repeat(500) },
                supportEventData: { huge: "y".repeat(500) },
                scenarioEventData: { huge: "z".repeat(500) },
                supportEventOverrides: { "Kitasan Black|Ah, Friendship": 1 },
                scenarioEventOverrides: {},
            },
            racing: {
                ...baseline.racing,
                racingPlanData: "B".repeat(500),
            },
            skills: {
                ...baseline.skills,
                skillPointCheck: 750,
                enableSkillPointCheck: false,
            },
            runQueue: { enableRunQueue: true, enableTraineeRotation: true },
            queueState: { currentRun: 2 },
            discord: { discordToken: "secret-token-123", enableDiscordNotifications: false },
            debug: { enableDebugMode: false, hostInputPairingCode: "123456" },
            misc: { currentProfileName: "MyProfile", formattedSettingsString: "cached dump", enableSettingsDisplay: true },
        } as any
    }

    it("hydrates mixed custom + built-in rotation slots cleanly without leaking secrets or bundled data", () => {
        const base = makeRotationBase()
        const copanoUra = characterPresets.find((p) => p.name === "Copano Rickey" && p.scenario === "URA Finale")
        expect(copanoUra).toBeDefined()

        const { rows, missing } = buildRotationSnapshotRows(
            base,
            [
                {
                    inGameName: "[Ashen Miracle] Oguri Cap",
                    presetKey: "custom:cp_oguri_gm",
                    customPresetName: "GM Mile Ace",
                    scenario: "Grandmasters",
                    excludeOutfits: [],
                    supportDeckIndex: 3,
                    preferredBorrowName: "Progenitors and Guides",
                },
                {
                    inGameName: "Copano Rickey",
                    presetKey: "Copano Rickey",
                    scenario: "URA Finale",
                },
            ],
            [customOguriGM]
        )

        expect(missing).toEqual([])
        const findRow = (category: string, key: string) => rows.find((r) => r.category === category && r.key === key)?.value

        expect(findRow("rot0_general", "scenario")).toBe("Grandmasters")
        expect(findRow("rot0_general", "appliedPresetTrainee")).toBe("[Ashen Miracle] Oguri Cap")
        expect(findRow("rot0_general", "appliedPresetTraineeExcludes")).toBe("")
        expect(findRow("rot0_general", "appliedRotationSupportDeckIndex")).toBe(3)
        expect(findRow("rot0_general", "appliedRotationPreferredBorrowName")).toBe("Progenitors and Guides")
        expect(findRow("rot0_training", "moodFloor")).toBe("Great")
        expect(findRow("rot0_skills", "skillSpendObjective")).toBe("safe_completion")
        expect(findRow("rot0_skills", "skillPointCheck")).toBe(750)
        expect(findRow("rot0_skills", "enableSkillPointCheck")).toBe(false)
        expect(findRow("rot0_trainingStatTarget", "trainingMileStatTarget_speedStatTarget")).toBe(1500)

        const racingSnap = JSON.parse(String(findRow("rot0_racing", "appliedRacingSnapshot")))
        expect(racingSnap).toMatchObject({
            presetName: "GM Mile Ace",
            presetKey: "custom:cp_oguri_gm",
            isCustom: true,
            scenario: "Grandmasters",
        })

        expect(rows.some((r) => /^rot0_(discord|debug|runQueue|queueState)$/.test(r.category))).toBe(false)
        expect(findRow("rot0_misc", "currentProfileName")).toBeUndefined()
        for (const bundledKey of ["characterEventData", "supportEventData", "scenarioEventData", "racingPlanData"]) {
            expect(rows.some((r) => r.category.startsWith("rot0_") && r.key === bundledKey)).toBe(false)
        }

        expect(findRow("rot1_skills", "skillSpendObjective")).toBe("race_reward")
    })

    it("patches rotation entries for custom base/alt outfits and clears customPresetName when switching to built-in", () => {
        const list = [customBaseOguri, customAltOguri]
        const blank = { inGameName: "", presetKey: "", scenario: "" }

        const patch1 = patchRotationEntryForPreset(blank, "custom:cp_base", "Grandmasters", list)
        expect(patch1).toMatchObject({
            presetKey: "custom:cp_base",
            customPresetName: "My Base Oguri",
            scenario: "Grandmasters",
            inGameName: "Oguri Cap",
            excludeOutfits: ["Ashen Miracle"],
        })

        const entryAfter1 = { ...blank, ...patch1 } as any
        const patch2 = patchRotationEntryForPreset(entryAfter1, "custom:cp_alt", "Grandmasters", list)
        expect(patch2).toMatchObject({
            presetKey: "custom:cp_alt",
            customPresetName: "My Alt Oguri",
            scenario: "Grandmasters",
            inGameName: "[Ashen Miracle] Oguri Cap",
            excludeOutfits: [],
        })

        const entryAfter2 = { ...entryAfter1, ...patch2 }
        const patch3 = patchRotationEntryForPreset(entryAfter2, "El Condor Pasa", "URA Finale", list)
        expect(patch3.customPresetName).toBeUndefined()
        expect(patch3.inGameName).toBe("El Condor Pasa")
        expect(patch3.excludeOutfits).toContain("Kukulkan Warrior")
    })

    it("handles deleted custom presets and scenario mismatches without throwing or mutating rotation", () => {
        const base = makeRotationBase()
        const validBuiltIn = characterPresets[0]
        const aliveCustom: CustomPreset = {
            ...customBaseOguri,
            id: "cp_alive",
            name: "Alive Ace",
        }
        const rotation = [
            { inGameName: "BuiltIn", presetKey: validBuiltIn.name, scenario: validBuiltIn.scenario },
            {
                inGameName: "[Ashen Miracle] Oguri Cap",
                presetKey: "custom:cp_deleted",
                customPresetName: "Deleted Ace",
                scenario: "Grandmasters",
                supportDeckIndex: 4,
                preferredBorrowName: "Light Hello",
            },
            { inGameName: "Oguri Cap", presetKey: "custom:cp_alive", customPresetName: "Alive Ace", scenario: "Grandmasters" },
        ]
        const snapshotBefore = JSON.stringify(rotation)

        const { rows, missing } = buildRotationSnapshotRows(base, rotation, [aliveCustom])
        expect(JSON.parse(snapshotBefore)).toEqual(rotation)
        expect(rotation[1].supportDeckIndex).toBe(4)
        expect(rotation[1].preferredBorrowName).toBe("Light Hello")
        expect(missing).toEqual([
            {
                index: 1,
                presetKey: "custom:cp_deleted",
                scenario: "Grandmasters",
                reason: "deleted_custom_preset",
                displayName: "Deleted Ace",
            },
        ])
        const prefixes = new Set(rows.map((r) => r.category.split("_")[0]))
        expect(prefixes).toEqual(new Set(["rot0", "rot2"]))

        const deletedLine = presetLine("custom:cp_deleted", "Grandmasters", [aliveCustom], "Deleted Ace")
        expect(deletedLine).toContain("Deleted Ace")
        expect(deletedLine).toContain("Deleted custom preset")
        expect(deletedLine).not.toContain("custom:cp_deleted")
        expect(presetLine("custom:cp_live", "", undefined, "Live Ace")).toBe("Live Ace · Custom")
        expect(deriveInGameName("custom:cp_deleted", [aliveCustom])).toBe("")
        expect(deriveExcludeOutfits("custom:cp_deleted", [aliveCustom])).toEqual([])

        const mismatchRes = buildRotationSnapshotRows(
            base,
            [{ inGameName: "Oguri Cap", presetKey: "custom:cp_alive", customPresetName: "Alive Ace", scenario: "URA Finale" }],
            [aliveCustom]
        )
        expect(mismatchRes.missing).toEqual([
            {
                index: 0,
                presetKey: "custom:cp_alive",
                scenario: "URA Finale",
                reason: "scenario_mismatch",
                displayName: "Alive Ace",
            },
        ])
    })

    it("preserves existing inGameName and excludeOutfits when applying a universal custom preset to a rotation slot", () => {
        const base = makeRotationBase()
        const universal: CustomPreset = {
            ...customBaseOguri,
            id: "cp_universal_gm",
            name: "Grandmasters Universal",
            traineeName: "",
            scenario: "Grandmasters",
        }
        const existingSlot = {
            inGameName: "[Crane's Ambition] Kitasan Black",
            presetKey: "Kitasan Black (Crane's Ambition)",
            scenario: "Grandmasters",
            excludeOutfits: ["Some Sibling"],
        }
        const patch = patchRotationEntryForPreset(existingSlot, "custom:cp_universal_gm", "Grandmasters", [universal])
        expect(patch).toEqual({
            presetKey: "custom:cp_universal_gm",
            scenario: "Grandmasters",
            customPresetName: "Grandmasters Universal",
        })
        expect("inGameName" in patch).toBe(false)
        expect("excludeOutfits" in patch).toBe(false)

        const mergedEntry = { ...existingSlot, ...patch }
        const { rows, missing } = buildRotationSnapshotRows(base, [mergedEntry], [universal])
        expect(missing).toEqual([])
        const traineeRow = rows.find((r) => r.category === "rot0_general" && r.key === "appliedPresetTrainee")
        const excludesRow = rows.find((r) => r.category === "rot0_general" && r.key === "appliedPresetTraineeExcludes")
        expect(traineeRow?.value).toBe("[Crane's Ambition] Kitasan Black")
        expect(excludesRow?.value).toBe("Some Sibling")
    })

    it("reconciles rotation slots interactively, and refuses out-of-date slots at Start instead of patching only rot* snapshots", () => {
        const base = makeRotationBase()
        const overwritten: CustomPreset = {
            ...customBaseOguri,
            id: "cp_1",
            name: "Tachyon Ace",
            traineeName: "Agnes Tachyon",
            scenario: "Grandmasters",
        }
        const staleSlot = {
            inGameName: "Oguri Cap",
            presetKey: "custom:cp_1",
            customPresetName: "Old Oguri Ace",
            scenario: "Grandmasters",
            excludeOutfits: deriveExcludeOutfits("Oguri Cap"),
        }

        // At Start, an un-reconciled slot (e.g. from importing an older settings file) must refuse
        // with trainee_mismatch and emit zero rot0_* rows — otherwise Kotlin would launch Oguri Cap
        // (from runQueue.traineeRotation) with Agnes Tachyon's prepared build.
        const staleResult = buildRotationSnapshotRows(base, [staleSlot], [overwritten])
        expect(staleResult.rows).toEqual([])
        expect(staleResult.missing).toEqual([
            {
                index: 0,
                presetKey: "custom:cp_1",
                scenario: "Grandmasters",
                reason: "trainee_mismatch",
                displayName: "Tachyon Ace",
            },
        ])

        // Same-character outfit-specific preset vs stale base/other-outfit slot is also refused at Start.
        const outfitPreset: CustomPreset = {
            ...customBaseOguri,
            id: "cp_kita_alt",
            name: "Kitasan Crane",
            traineeName: "Kitasan Black (Crane's Ambition)",
            scenario: "Grandmasters",
        }
        const staleOutfitSlot = {
            inGameName: "Kitasan Black",
            presetKey: "custom:cp_kita_alt",
            customPresetName: "Kitasan Crane",
            scenario: "Grandmasters",
            excludeOutfits: deriveExcludeOutfits("Kitasan Black"),
        }
        const staleOutfitResult = buildRotationSnapshotRows(base, [staleOutfitSlot], [outfitPreset])
        expect(staleOutfitResult.rows).toEqual([])
        expect(staleOutfitResult.missing).toEqual([
            {
                index: 0,
                presetKey: "custom:cp_kita_alt",
                scenario: "Grandmasters",
                reason: "trainee_mismatch",
                displayName: "Kitasan Crane",
            },
        ])
        // Opening Run Queue Settings repairs that outfit-specific stale slot even without previousPresets.
        const reconciledOutfit = reconcileRotationEntriesForCustomPresets([staleOutfitSlot], [outfitPreset])
        expect(reconciledOutfit.changed).toBe(true)
        expect(reconciledOutfit.rotation[0].inGameName).toBe("[Crane's Ambition] Kitasan Black")
        expect(reconciledOutfit.rotation[0].excludeOutfits).toEqual([])
        expect(buildRotationSnapshotRows(base, reconciledOutfit.rotation, [outfitPreset]).missing).toEqual([])

        // A blank slot pointing at a trainee-specific preset is also refused at Start rather than
        // silently filled only in rot0_*.
        const blankSpecificResult = buildRotationSnapshotRows(
            base,
            [{ inGameName: "   ", presetKey: "custom:cp_1", customPresetName: "Tachyon Ace", scenario: "Grandmasters" }],
            [overwritten]
        )
        expect(blankSpecificResult.rows).toEqual([])
        expect(blankSpecificResult.missing).toEqual([
            {
                index: 0,
                presetKey: "custom:cp_1",
                scenario: "Grandmasters",
                reason: "missing_trainee_name",
                displayName: "Tachyon Ace",
            },
        ])

        // Once the saved rotation list is reconciled, both the list and rot0_* agree and Start succeeds.
        const expectedTachyonExcludes = deriveExcludeOutfits("Agnes Tachyon")
        const reconciled = reconcileRotationEntriesForCustomPresets([staleSlot], [overwritten])
        expect(reconciled.changed).toBe(true)
        expect(reconciled.rotation[0].inGameName).toBe("Agnes Tachyon")
        expect(reconciled.rotation[0].excludeOutfits).toEqual(expectedTachyonExcludes)
        expect(reconciled.rotation[0].customPresetName).toBe("Tachyon Ace")

        const { rows, missing } = buildRotationSnapshotRows(base, reconciled.rotation, [overwritten])
        expect(missing).toEqual([])
        expect(rows.find((r) => r.category === "rot0_general" && r.key === "appliedPresetTrainee")?.value).toBe("Agnes Tachyon")
        expect(rows.find((r) => r.category === "rot0_general" && r.key === "appliedPresetTraineeExcludes")?.value).toBe(expectedTachyonExcludes.join("\n"))
    })

    it("fills blank inGameName and excludeOutfits when a formerly universal custom preset is overwritten to a trainee", () => {
        const overwritten: CustomPreset = {
            ...customBaseOguri,
            id: "cp_2",
            name: "Gold Ship GM",
            traineeName: "Gold Ship",
            scenario: "Grandmasters",
        }
        const blankSlot = {
            inGameName: "",
            presetKey: "custom:cp_2",
            customPresetName: "Gold Ship GM",
            scenario: "Grandmasters",
            excludeOutfits: [],
        }

        const reconciled = reconcileRotationEntriesForCustomPresets([blankSlot], [overwritten])
        expect(reconciled.changed).toBe(true)
        expect(reconciled.rotation[0].inGameName).toBe("Gold Ship")
        expect(reconciled.rotation[0].excludeOutfits).toEqual(deriveExcludeOutfits("Gold Ship"))
    })

    it("preserves a user-chosen same-character alt outfit during reconciliation when the preset target did not change", () => {
        const preset: CustomPreset = {
            ...customBaseOguri,
            id: "cp_3",
            name: "Oguri GM",
            traineeName: "Oguri Cap",
            scenario: "Grandmasters",
        }
        const altSlot = {
            inGameName: "[Christmas] Oguri Cap",
            presetKey: "custom:cp_3",
            customPresetName: "Oguri GM",
            scenario: "Grandmasters",
            excludeOutfits: [],
        }

        const reconciled = reconcileRotationEntriesForCustomPresets([altSlot], [preset])
        expect(reconciled.changed).toBe(false)
        expect(reconciled.rotation[0]).toBe(altSlot)
        expect(reconciled.rotation[0].inGameName).toBe("[Christmas] Oguri Cap")

        // Passing previousPresets with the same traineeName also preserves the user-chosen alt outfit
        const reconciledWithSamePrev = reconcileRotationEntriesForCustomPresets([altSlot], [preset], [preset])
        expect(reconciledWithSamePrev.changed).toBe(false)
        expect(reconciledWithSamePrev.rotation[0]).toBe(altSlot)

        // Start-time snapshot building also accepts a user-chosen same-character alt outfit on a base-character preset.
        const snap = buildRotationSnapshotRows(makeRotationBase(), [altSlot], [preset])
        expect(snap.missing).toEqual([])
        expect(snap.rows.find((r) => r.category === "rot0_general" && r.key === "appliedPresetTrainee")?.value).toBe("[Christmas] Oguri Cap")
    })

    it("updates linked rotation slot outfit and excludes when a preset is overwritten between outfits of the same character", () => {
        const prevPreset: CustomPreset = {
            ...customBaseOguri,
            id: "cp_kita",
            name: "Kitasan CM",
            traineeName: "Kitasan Black",
            scenario: "Grandmasters",
        }
        const nextPreset: CustomPreset = {
            ...prevPreset,
            traineeName: "Kitasan Black (Crane's Ambition)",
        }
        const slot = {
            inGameName: "Kitasan Black",
            presetKey: "custom:cp_kita",
            customPresetName: "Kitasan CM",
            scenario: "Grandmasters",
            excludeOutfits: deriveExcludeOutfits("Kitasan Black"),
        }

        const toOutfit = reconcileRotationEntriesForCustomPresets([slot], [nextPreset], [prevPreset])
        expect(toOutfit.changed).toBe(true)
        expect(toOutfit.rotation[0].inGameName).toBe("[Crane's Ambition] Kitasan Black")
        expect(toOutfit.rotation[0].excludeOutfits).toEqual([])

        // Reverse overwrite: outfit -> base restores bare name and sibling excludes
        const backToBase = reconcileRotationEntriesForCustomPresets(toOutfit.rotation, [prevPreset], [nextPreset])
        expect(backToBase.changed).toBe(true)
        expect(backToBase.rotation[0].inGameName).toBe("Kitasan Black")
        expect(backToBase.rotation[0].excludeOutfits).toEqual(deriveExcludeOutfits("Kitasan Black"))
    })

    it("handles overwrite transitions to and from Any Trainee cleanly for linked rotation slots", () => {
        const universal: CustomPreset = {
            ...customBaseOguri,
            id: "cp_uni_switch",
            name: "Flex GM",
            traineeName: "",
            scenario: "Grandmasters",
        }
        const specific: CustomPreset = {
            ...universal,
            traineeName: "Kitasan Black (Crane's Ambition)",
        }

        // Universal -> specific outfit updates even when slot previously had base Kitasan Black
        const prevSlot = {
            inGameName: "Kitasan Black",
            presetKey: "custom:cp_uni_switch",
            customPresetName: "Flex GM",
            scenario: "Grandmasters",
            excludeOutfits: deriveExcludeOutfits("Kitasan Black"),
        }
        const toSpecific = reconcileRotationEntriesForCustomPresets([prevSlot], [specific], [universal])
        expect(toSpecific.changed).toBe(true)
        expect(toSpecific.rotation[0].inGameName).toBe("[Crane's Ambition] Kitasan Black")
        expect(toSpecific.rotation[0].excludeOutfits).toEqual([])

        // Specific -> universal preserves the slot's existing inGameName so the rotation slot stays runnable
        const toUniversal = reconcileRotationEntriesForCustomPresets(toSpecific.rotation, [universal], [specific])
        expect(toUniversal.changed).toBe(false)
        expect(toUniversal.rotation[0].inGameName).toBe("[Crane's Ambition] Kitasan Black")
    })

    it("rejects Any Trainee custom preset rotation slots that have no inGameName instead of stopping at Trainee Select", () => {
        const base = makeRotationBase()
        const universal: CustomPreset = {
            ...customBaseOguri,
            id: "cp_uni_blank",
            name: "Universal GM",
            traineeName: "",
            scenario: "Grandmasters",
        }
        const blankSlot = {
            inGameName: "   ",
            presetKey: "custom:cp_uni_blank",
            customPresetName: "Universal GM",
            scenario: "Grandmasters",
        }

        const blankResult = buildRotationSnapshotRows(base, [blankSlot], [universal])
        expect(blankResult.rows).toEqual([])
        expect(blankResult.missing).toEqual([
            {
                index: 0,
                presetKey: "custom:cp_uni_blank",
                scenario: "Grandmasters",
                reason: "missing_trainee_name",
                displayName: "Universal GM",
            },
        ])

        // Once the player fills an In-Game Name, snapshot generation succeeds
        const namedResult = buildRotationSnapshotRows(base, [{ ...blankSlot, inGameName: "Oguri Cap" }], [universal])
        expect(namedResult.missing).toEqual([])
        expect(namedResult.rows.find((r) => r.category === "rot0_general" && r.key === "appliedPresetTrainee")?.value).toBe("Oguri Cap")
    })

    it("forces skillPointCheck plan enabled in rotation snapshots and preserves alarmClockPolicy", () => {
        const base = makeRotationBase()
        base.racing.alarmClockPolicy = "G1Only"
        const legacyPreset: CustomPreset = {
            ...customBaseOguri,
            id: "cp_rot_guard",
            name: "Legacy Guards",
            traineeName: "Oguri Cap",
            scenario: "Grandmasters",
            overrides: {
                racing: { alarmClockPolicy: "Always" as any },
                skills: {
                    plans: {
                        skillPointCheck: { enabled: false, strategy: "optimize_skills", plan: "" },
                    },
                },
            },
        }
        const { rows, missing } = buildRotationSnapshotRows(
            base,
            [{ inGameName: "Oguri Cap", presetKey: "custom:cp_rot_guard", scenario: "Grandmasters" }],
            [legacyPreset]
        )
        expect(missing).toEqual([])
        const alarmRow = rows.find((r) => r.category === "rot0_racing" && r.key === "alarmClockPolicy")
        expect(alarmRow?.value).toBe("G1Only")
        const plansRow = rows.find((r) => r.category === "rot0_skills" && r.key === "plans")
        expect((plansRow?.value as any)?.skillPointCheck?.enabled).toBe(true)
    })

    it("formats every unresolved rotation reason cleanly for the Start snackbar", () => {
        expect(
            formatMissingRotationPreset({
                index: 0,
                presetKey: "custom:cp_1",
                scenario: "Grandmasters",
                reason: "scenario_mismatch",
                displayName: "My Ace",
            })
        ).toBe("#1 My Ace (Grandmasters) scenario changed")

        expect(
            formatMissingRotationPreset({
                index: 1,
                presetKey: "custom:cp_2",
                scenario: "Unity Cup",
                reason: "trainee_mismatch",
                displayName: "Flex",
            })
        ).toBe("#2 Flex (Unity Cup) trainee changed")

        expect(
            formatMissingRotationPreset({
                index: 2,
                presetKey: "custom:cp_3",
                scenario: "Grandmasters",
                reason: "missing_trainee_name",
                displayName: "Universal",
            })
        ).toBe("#3 Universal (Grandmasters) needs an In-Game Name")

        expect(
            formatMissingRotationPreset({
                index: 3,
                presetKey: "custom:cp_4",
                scenario: "Trackblazer",
                reason: "deleted_custom_preset",
                displayName: "Old Build",
            })
        ).toBe("#4 Old Build (Trackblazer) was deleted")

        expect(
            formatMissingRotationPreset({
                index: 4,
                presetKey: "Oguri Cap",
                scenario: "URA Finale",
            })
        ).toBe("#5 Oguri Cap (URA Finale)")
    })
})
