import fs from "fs"
import path from "path"
import { defaultSettings, type Settings } from "../../context/BotStateContext"
import { characterPresets } from "../../data/characterPresets"
import { formatSettingsForLog } from "../formatSettingsForLog"
import { buildRotationSnapshotRows } from "../rotationSnapshots"

// Import the real defaults without loading the provider's native styling runtime.
jest.mock("react-native-css-interop/jsx-runtime", () => jest.requireActual("react/jsx-runtime"))

const slotText = (rows: { category: string; key: string; value: unknown }[], i: number) =>
    rows.find((r) => r.category === `rot${i}_misc` && r.key === "formattedSettingsString")?.value as string | undefined

describe("formatSettingsForLog", () => {
    it("prints the default settings exactly as the message log did before it moved here", () => {
        const golden: { text: string } = JSON.parse(fs.readFileSync(path.join(__dirname, "../__fixtures__/settingsLogDefault.json"), "utf8"))
        expect(formatSettingsForLog(defaultSettings)).toBe(golden.text)
    })

    it("prints Buy Skills Ready to Evolve per enabled plan and Evolve Skills On Completion", () => {
        const custom: Settings = JSON.parse(JSON.stringify(defaultSettings))
        custom.skills.plans.preFinals.buyReadyToEvolve = true
        custom.skills.plans.careerComplete.buyReadyToEvolve = false
        custom.runQueue.evolveSkillsOnCompletion = false
        const text = formatSettingsForLog(custom)
        expect(text).toContain("📅 Pre-Finals Skill Plan: ✅\n\t💲 Buy All Inherited Unique Skills: ✅\n\t💲 Buy All Negative Skills: ❌\n\t🧬 Buy Skills Ready to Evolve: ✅")
        expect(text).toContain("📅 CareerComplete Skill Plan: ✅\n\t💲 Buy All Inherited Unique Skills: ✅\n\t💲 Buy All Negative Skills: ❌\n\t🧬 Buy Skills Ready to Evolve: ❌")
        expect(text).toContain("🧬 Evolve Skills On Completion: ❌")
    })

    it("prints Target Course Conditions only when at least one course condition is active", () => {
        const custom: Settings = JSON.parse(JSON.stringify(defaultSettings))
        expect(formatSettingsForLog(custom)).not.toContain("Target Course Conditions:")

        custom.skills.preferredCourseRotation = "right"
        custom.skills.preferredSeason = "spring"
        custom.skills.preferredGroundCondition = "firm"
        custom.skills.preferredWeather = "sunny"
        custom.skills.preferredDistanceStandard = "standard"
        custom.skills.preferredTrackId = 10008

        const text = formatSettingsForLog(custom)
        expect(text).toContain(
            "🛣️ Track Surface Override: no_preference\n🏟️ Target Course Conditions: Turn Direction: Right-Handed, Season: Spring, Track Condition: Firm, Weather: Sunny, Standard Distance: Standard (400m multiples), Racecourse: Kyoto Racecourse"
        )
    })

    it("preserves per-plan buyReadyToEvolve when building rotation snapshots from presets that omit it", () => {
        const base: Settings = JSON.parse(JSON.stringify(defaultSettings))
        base.skills.plans.preFinals.buyReadyToEvolve = false
        base.skills.plans.careerComplete.buyReadyToEvolve = true
        const ura = characterPresets.find((p) => p.scenario === "URA Finale")!
        const { rows, missing } = buildRotationSnapshotRows(base, [{ inGameName: "A", presetKey: ura.name, scenario: ura.scenario }])
        expect(missing).toHaveLength(0)
        const plansRow = rows.find((r) => r.category === "rot0_skills" && r.key === "plans")?.value as Record<string, any>
        expect(plansRow.preFinals.buyReadyToEvolve).toBe(false)
        expect(plansRow.careerComplete.buyReadyToEvolve).toBe(true)
        expect(plansRow.skillPointCheck.buyReadyToEvolve).toBe(true)
    })
})

describe("rotation snapshots carry each slot's own settings block", () => {
    const priorityOf = (p: (typeof characterPresets)[number]) => (p.settings as any)?.training?.statPrioritization as string[] | undefined
    const ura = characterPresets.find((p) => p.scenario === "URA Finale" && priorityOf(p)?.length)!
    const unity = characterPresets.find((p) => p.scenario === "Unity Cup" && priorityOf(p)?.length && priorityOf(p)!.join() !== priorityOf(ura)!.join())!
    const base: Settings = JSON.parse(JSON.stringify(defaultSettings))
    base.misc.formattedSettingsString = formatSettingsForLog(base)
    const baseText = base.misc.formattedSettingsString
    const { rows, missing } = buildRotationSnapshotRows(base, [
        { inGameName: "A", presetKey: ura.name, scenario: ura.scenario },
        { inGameName: "B", presetKey: unity.name, scenario: unity.scenario },
    ])

    it("resolves two presets with different scenarios and stat priorities", () => {
        expect(missing).toHaveLength(0)
        expect(base.general.scenario).not.toBe("URA Finale")
    })

    it("writes each slot's scenario and stat priority into its own text", () => {
        expect(slotText(rows, 0)).toContain("🏁 Campaign Selected: URA Finale\n")
        expect(slotText(rows, 0)).toContain(`📊 Stat Prioritization: ${priorityOf(ura)!.join(", ")}\n`)
        expect(slotText(rows, 1)).toContain("🏁 Campaign Selected: Unity Cup\n")
        expect(slotText(rows, 1)).toContain(`📊 Stat Prioritization: ${priorityOf(unity)!.join(", ")}\n`)
        expect(slotText(rows, 0)).not.toBe(baseText)
        expect(slotText(rows, 1)).not.toBe(slotText(rows, 0))
    })

    it("formats the same settings the slot applies", () => {
        const slot: any = JSON.parse(JSON.stringify(base))
        for (const r of rows.filter((row) => row.category.startsWith("rot0_"))) {
            const category = r.category.slice("rot0_".length)
            slot[category] = { ...(slot[category] ?? {}), [r.key]: r.value }
        }
        expect(slotText(rows, 0)).toBe(formatSettingsForLog(slot))
    })

    it("leaves the base settings and their text untouched", () => {
        expect(base.misc.formattedSettingsString).toBe(baseText)
        expect(formatSettingsForLog(base)).toBe(baseText)
    })
})
