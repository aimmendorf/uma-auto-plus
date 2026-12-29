import fs from "node:fs"
import path from "node:path"
import type { Settings } from "../../context/BotStateContext"
import { applyCustomPresetToSettings, createCustomPresetBaseline, parseAndValidateCustomPresetImport } from "../customPresets"

function makeMinimalSettings(): Settings {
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
        debug: { enableDebugMode: false, hostInputPairingCode: "" },
        discord: { enableDiscordNotifications: false, discordToken: "", discordUserID: "" },
        runQueue: { enableRunQueue: false, traineeRotation: [] },
    } as unknown as Settings
}

describe("bundled example custom preset JSON files", () => {
    it("ships a schema-valid universal (Any Trainee) Grandmasters example preset under presets/universal/ with zero warnings", () => {
        const dir = path.resolve(__dirname, "../../../presets/universal")
        const files = fs
            .readdirSync(dir)
            .filter((f) => f.endsWith(".json"))
            .sort()
        expect(files).toEqual(["grandmasters-universal-2spd-2wit-pg.json"])
        const raw = fs.readFileSync(path.join(dir, files[0]), "utf8")
        const plan = parseAndValidateCustomPresetImport(raw, [])
        expect(plan.globalErrors).toEqual([])
        expect(plan.ok).toBe(true)
        expect(plan.entries).toHaveLength(1)
        expect(plan.entries[0].errors).toEqual([])
        expect(plan.entries[0].warnings).toEqual([])
        const preset = plan.entries[0].sanitized!
        expect(preset.traineeName).toBe("")
        expect(preset.scenario).toBe("Grandmasters")

        // Verify the example leaves player-owned settings (dating schedule, manual stat cap,
        // support event picks, Alarm Clocks) untouched and keeps the default "Good" mood floor.
        const base = makeMinimalSettings()
        base.general.enableDatingSchedule = true
        base.general.recreationTurns = [29, 35, 43]
        base.training.manualStatCap = 1200
        base.training.moodFloor = "Great"
        base.racing.alarmClockPolicy = "G1Only"
        base.racing.ignoreLowEnergyRacingBlock = true
        base.trainingEvent.supportEventOverrides = { "Kitasan Black|Ah, Friendship": 0 }

        const applied = applyCustomPresetToSettings(base, preset)
        expect(applied.general.scenario).toBe("Grandmasters")
        expect(applied.general.appliedPresetTrainee).toBe("")
        expect(applied.general.enableDatingSchedule).toBe(true)
        expect(applied.general.recreationTurns).toEqual([29, 35, 43])
        expect(applied.training.manualStatCap).toBe(1200)
        expect(applied.training.moodFloor).toBe("Good")
        expect(applied.training.preferredDistanceOverride).toBe("Auto")
        expect(applied.training.statPrioritization).toEqual(["Speed", "Wit", "Guts", "Power", "Stamina"])
        expect(applied.racing.alarmClockPolicy).toBe("G1Only")
        expect(applied.racing.ignoreLowEnergyRacingBlock).toBe(true)
        expect(applied.trainingEvent.supportEventOverrides).toEqual({ "Kitasan Black|Ah, Friendship": 0 })
    })
})
