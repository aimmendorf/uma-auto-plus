import fs from "node:fs"
import path from "node:path"
import React, { useState } from "react"
import { transformSync } from "@babel/core"
import type { Settings } from "../../context/BotStateContext"
import skillsData from "../../data/skills.json"
import { characterPresets } from "../../data/characterPresets"
import * as courseConditionsLib from "../courseConditions"
import {
    COURSE_DISTANCE_STANDARD_OPTIONS,
    COURSE_GROUND_CONDITION_OPTIONS,
    COURSE_KEYS,
    COURSE_ROTATION_OPTIONS,
    COURSE_SEASON_OPTIONS,
    COURSE_TRACK_OPTIONS,
    COURSE_WEATHER_OPTIONS,
    formatCourseConditionFiltersForLog,
    presetCourseOf,
} from "../courseConditions"
import { applyCustomPresetToSettings, createCustomPresetBaseline, validateCustomPreset } from "../customPresets"
import { buildRotationSnapshotRows, deriveExcludeOutfits, deriveInGameName } from "../rotationSnapshots"
import * as adaptiveSkillPolicy from "../adaptiveSkillPolicy"
import { presetMoodFloorOf } from "../moodFloorPolicy"
import { keepPersonalSettings } from "../personalSettings"
import { normalizeSkillPlanDefaults } from "../settingsUtils"
import { bumpSettingsRevision } from "../launchConfig"

jest.mock("react-native", () => ({}))
jest.mock("react-native-css-interop", () => {
    const actualReact = jest.requireActual("react")
    return {
        createInteropElement: actualReact.createElement,
    }
})
jest.mock("react-native-css-interop/jsx-runtime", () => jest.requireActual("react/jsx-runtime"))
jest.mock("../settingsDb", () => ({ settingsDb: null }))

// eslint-disable-next-line @typescript-eslint/no-require-imports
const TestRenderer = require("react-test-renderer") as {
    create: (el: React.ReactElement) => { root: any; update: (el: React.ReactElement) => void; unmount: () => void }
    act: (cb: () => void | Promise<void>) => any
}
const { act } = TestRenderer

;(globalThis as Record<string, unknown>).IS_REACT_ACT_ENVIRONMENT = true

const SRC_ROOT = path.resolve(__dirname, "../..")

function host(name: string): React.FC<any> {
    const Comp: React.FC<any> = ({ children, ...props }) => React.createElement(name, props, children)
    Comp.displayName = name
    return Comp
}

const MockCustomSelect = host("CustomSelect")
const MockTouchableOpacity = host("TouchableOpacity")
const MockText = host("Text")
const MockView = host("View")
const MockScrollView = host("ScrollView")

function collectText(node: { children: Array<string | { children: any[] }> }): string {
    return node.children.map((c) => (typeof c === "string" ? c : collectText(c))).join("")
}

function loadSkillSettingsModule(overrides: Record<string, unknown>) {
    const absPath = path.join(SRC_ROOT, "pages/SkillSettings/index.tsx")
    const source = fs.readFileSync(absPath, "utf8")
    const transformed = transformSync(source, {
        configFile: false,
        babelrc: false,
        presets: [
            ["@babel/preset-env", { targets: { node: "current" } }],
            ["@babel/preset-react", { runtime: "automatic" }],
            "@babel/preset-typescript",
        ],
        filename: absPath,
    })!.code!

    const moduleObj: { exports: Record<string, any> } = { exports: {} }
    const baseDir = path.dirname(absPath)
    const wrapOverride = (val: unknown) =>
        val && typeof val === "object" && Object.hasOwn(val, "default") && !Object.hasOwn(val, "__esModule")
            ? { __esModule: true, ...(val as Record<string, unknown>) }
            : val

    const customRequire = (specifier: string): any => {
        if (Object.hasOwn(overrides, specifier)) return wrapOverride(overrides[specifier])
        if (specifier.startsWith(".")) {
            const resolvedRel = path.relative(SRC_ROOT, path.resolve(baseDir, specifier)).replace(/\\/g, "/")
            if (Object.hasOwn(overrides, resolvedRel)) return wrapOverride(overrides[resolvedRel])
        }
        return require(specifier.startsWith(".") ? path.resolve(baseDir, specifier) : specifier)
    }

    new Function("require", "module", "exports", transformed)(customRequire, moduleObj, moduleObj.exports)
    return moduleObj.exports
}

function makeTestSettings(): Settings {
    const baseline = createCustomPresetBaseline()
    return {
        ...baseline,
        general: {
            ...baseline.general,
            scenario: "Grandmasters",
            appliedPresetTrainee: "",
            appliedPresetTraineeExcludes: "",
            appliedRotationSupportDeckIndex: 0,
            appliedRotationPreferredBorrowName: "",
            settingsRevision: 1,
        },
        racing: {
            ...baseline.racing,
            appliedRacingSnapshot: "",
            alarmClockPolicy: "Never",
        },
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

describe("courseConditions", () => {
    it("normalizes valid and invalid course axes and clears omitted axes", () => {
        expect(COURSE_KEYS).toEqual([
            "preferredCourseRotation",
            "preferredGroundCondition",
            "preferredSeason",
            "preferredWeather",
            "preferredDistanceStandard",
            "preferredTrackId",
        ])

        expect(presetCourseOf(null)).toEqual({
            preferredCourseRotation: "any",
            preferredGroundCondition: "any",
            preferredSeason: "any",
            preferredWeather: "any",
            preferredDistanceStandard: "any",
            preferredTrackId: 0,
        })

        expect(
            presetCourseOf({
                skills: {
                    preferredCourseRotation: "right",
                    preferredGroundCondition: "firm",
                    preferredSeason: "spring",
                    preferredWeather: "sunny",
                    preferredDistanceStandard: "standard",
                    preferredTrackId: 10008,
                },
            })
        ).toEqual({
            preferredCourseRotation: "right",
            preferredGroundCondition: "firm",
            preferredSeason: "spring",
            preferredWeather: "sunny",
            preferredDistanceStandard: "standard",
            preferredTrackId: 10008,
        })

        expect(
            presetCourseOf({
                skills: {
                    preferredCourseRotation: "diagonal",
                    preferredGroundCondition: "mud",
                    preferredSeason: "monsoon",
                    preferredWeather: "hail",
                    preferredDistanceStandard: "weird",
                    preferredTrackId: -5,
                },
            })
        ).toEqual(presetCourseOf(null))

        // Unknown positive racecourse IDs must normalize to 0 instead of passing through to CustomSelect or SkillPlan.
        expect(presetCourseOf({ skills: { preferredTrackId: 99999 } })).toEqual(presetCourseOf(null))

        expect(formatCourseConditionFiltersForLog(presetCourseOf(null))).toBeNull()
        expect(formatCourseConditionFiltersForLog({ preferredTrackId: 99999 })).toBeNull()
        expect(
            formatCourseConditionFiltersForLog({
                preferredCourseRotation: "left",
                preferredTrackId: 10006,
            })
        ).toBe("Turn Direction: Left-Handed, Racecourse: Tokyo Racecourse")
    })

    it("covers every track_id referenced in skills.json in COURSE_TRACK_OPTIONS", () => {
        const optionIds = new Set(COURSE_TRACK_OPTIONS.map((o) => Number(o.value)))
        expect(optionIds.has(0)).toBe(true)

        const skillTrackIds = new Set<number>()
        for (const skill of Object.values(skillsData as Record<string, { condition?: string; precondition?: string }>)) {
            const combined = `${skill.condition ?? ""} ${skill.precondition ?? ""}`
            for (const match of combined.matchAll(/track_id\s*==\s*(\d+)/g)) {
                skillTrackIds.add(Number(match[1]))
            }
        }
        expect(skillTrackIds.size).toBeGreaterThan(0)
        for (const tid of skillTrackIds) {
            expect(optionIds.has(tid)).toBe(true)
        }
        expect(COURSE_ROTATION_OPTIONS.map((o) => o.value)).toEqual(["any", "right", "left"])
        expect(COURSE_SEASON_OPTIONS.map((o) => o.value)).toEqual(["any", "spring", "summer", "fall", "winter"])
        expect(COURSE_GROUND_CONDITION_OPTIONS.map((o) => o.value)).toEqual(["any", "firm", "good", "soft", "heavy"])
        expect(COURSE_WEATHER_OPTIONS.map((o) => o.value)).toEqual(["any", "sunny", "cloudy", "rainy", "snowy"])
        expect(COURSE_DISTANCE_STANDARD_OPTIONS.map((o) => o.value)).toEqual(["any", "standard", "non_standard"])
    })

    it("validates, applies, and resets course axes cleanly through customPresets and rotationSnapshots", () => {
        const valid = validateCustomPreset({
            name: "CM24 Kyoto 3200m",
            traineeName: "Narita Brian",
            scenario: "Grandmasters",
            overrides: {
                skills: {
                    preferredCourseRotation: "right",
                    preferredGroundCondition: "firm",
                    preferredSeason: "spring",
                    preferredWeather: "sunny",
                    preferredDistanceStandard: "standard",
                    preferredTrackId: 10008,
                },
            },
        })
        expect(valid.ok).toBe(true)
        expect(valid.sanitized).not.toBeNull()

        const bad = validateCustomPreset({
            name: "Invalid Season",
            traineeName: "Narita Brian",
            scenario: "Grandmasters",
            overrides: {
                skills: {
                    preferredSeason: "monsoon" as any,
                },
            },
        })
        expect(bad.ok).toBe(false)
        expect(bad.errors.some((e) => e.code === "INVALID_ENUM_VALUE")).toBe(true)

        const badTrack = validateCustomPreset({
            name: "Unknown Track",
            traineeName: "Narita Brian",
            scenario: "Grandmasters",
            overrides: {
                skills: {
                    preferredTrackId: 99999,
                },
            },
        })
        expect(badTrack.ok).toBe(false)
        expect(badTrack.errors.some((e) => e.code === "INVALID_ENUM_VALUE" && e.path === "overrides.skills.preferredTrackId")).toBe(true)

        const base = makeTestSettings()
        const applied = applyCustomPresetToSettings(base, valid.sanitized!)
        expect(applied.skills.preferredCourseRotation).toBe("right")
        expect(applied.skills.preferredSeason).toBe("spring")
        expect(applied.skills.preferredTrackId).toBe(10008)

        // Switching to a preset that omits course axes must clear the previous course filter.
        const plain = validateCustomPreset({
            name: "Plain GM",
            traineeName: "Oguri Cap",
            scenario: "Grandmasters",
            overrides: { general: { scenario: "Grandmasters" } },
        })
        expect(plain.ok).toBe(true)
        const cleared = applyCustomPresetToSettings(applied, plain.sanitized!)
        expect(cleared.skills.preferredCourseRotation).toBe("any")
        expect(cleared.skills.preferredSeason).toBe("any")
        expect(cleared.skills.preferredTrackId).toBe(0)

        // Built-in rotation snapshots also clear inherited course axes from base settings.
        const builtIn = characterPresets[0]
        const snap = buildRotationSnapshotRows(applied, [
            { inGameName: builtIn.name, presetKey: builtIn.name, scenario: builtIn.scenario },
        ])
        expect(snap.missing).toEqual([])
        const rowMap = new Map(snap.rows.map((r) => [`${r.category}.${r.key}`, r.value]))
        expect(rowMap.get("rot0_skills.preferredCourseRotation")).toBe("any")
        expect(rowMap.get("rot0_skills.preferredTrackId")).toBe(0)
    })

    it("SkillSettings renders all 6 Target Course Condition selectors, writes updates to settings, and resets cleanly", () => {
        const origError = console.error
        const spy = jest.spyOn(console, "error").mockImplementation((...args: unknown[]) => {
            if (typeof args[0] === "string" && args[0].includes("react-test-renderer is deprecated")) return
            origError(...args)
        })

        try {
            const BotStateContext = React.createContext<any>(null)
            const initial = makeTestSettings()
            const mod = loadSkillSettingsModule({
                "react-native": {
                    View: MockView,
                    Text: MockText,
                    ScrollView: MockScrollView,
                    StyleSheet: { create: (s: any) => s },
                    TouchableOpacity: MockTouchableOpacity,
                },
                "@react-navigation/native": { useNavigation: () => ({ navigate: jest.fn() }) },
                "react-native-paper": { Divider: host("Divider") },
                "context/ThemeContext": {
                    useTheme: () => ({
                        isDark: false,
                        colors: { background: "#fff", foreground: "#111", border: "#ccc", muted: "#eee", primary: "#2563eb" },
                    }),
                },
                "components/NavigationLink": { default: host("NavigationLink") },
                "components/CustomSelect": { default: MockCustomSelect },
                "components/CustomCheckbox": { default: host("CustomCheckbox") },
                "components/CustomSlider": { default: host("CustomSlider") },
                "components/CustomTitle": { default: host("CustomTitle") },
                "components/PageHeader": { default: host("PageHeader") },
                "components/InfoContainer": { default: host("InfoContainer") },
                "context/BotStateContext": { BotStateContext, defaultSettings: makeTestSettings() },
                "context/SearchPageContext": { SearchPageProvider: host("SearchPageProvider") },
                "pages/SkillPlanSettings/config": { skillPlanSettingsPages: {} },
                "hooks/usePerformanceLogging": { usePerformanceLogging: () => {} },
                "lib/adaptiveSkillPolicy": adaptiveSkillPolicy,
                "lib/courseConditions": courseConditionsLib,
            })
            const SkillSettings = mod.default

            let latest = initial
            const Harness: React.FC = () => {
                const [settings, setSettingsState] = useState<Settings>(initial)
                const setSettings = (next: Settings | ((prev: Settings) => Settings)) => {
                    setSettingsState((prev) => {
                        const resolved = typeof next === "function" ? next(prev) : next
                        latest = resolved
                        return resolved
                    })
                }
                return React.createElement(BotStateContext.Provider, { value: { settings, setSettings, defaultSettings: initial } }, React.createElement(SkillSettings))
            }

            let tree!: ReturnType<typeof TestRenderer.create>
            act(() => {
                tree = TestRenderer.create(React.createElement(Harness))
            })

            const findSelect = (searchId: string) => {
                const match = tree.root.findAllByType(MockCustomSelect).find((n: any) => n.props.searchId === searchId)
                expect(match).toBeDefined()
                return match!
            }

            act(() => {
                findSelect("preferred-course-rotation").props.onValueChange("right")
            })
            act(() => {
                findSelect("preferred-season").props.onValueChange("spring")
            })
            act(() => {
                findSelect("preferred-ground-condition").props.onValueChange("firm")
            })
            act(() => {
                findSelect("preferred-weather").props.onValueChange("sunny")
            })
            act(() => {
                findSelect("preferred-distance-standard").props.onValueChange("standard")
            })
            act(() => {
                findSelect("preferred-track-id").props.onValueChange("10008")
            })

            expect(latest.skills.preferredCourseRotation).toBe("right")
            expect(latest.skills.preferredSeason).toBe("spring")
            expect(latest.skills.preferredGroundCondition).toBe("firm")
            expect(latest.skills.preferredWeather).toBe("sunny")
            expect(latest.skills.preferredDistanceStandard).toBe("standard")
            expect(latest.skills.preferredTrackId).toBe(10008)

            const resetBtn = tree.root.findAllByType(MockTouchableOpacity).find((b: any) => collectText(b).trim() === "Reset Course Conditions")
            expect(resetBtn).toBeDefined()
            act(() => {
                resetBtn!.props.onPress()
            })

            expect(latest.skills.preferredCourseRotation).toBe("any")
            expect(latest.skills.preferredSeason).toBe("any")
            expect(latest.skills.preferredGroundCondition).toBe("any")
            expect(latest.skills.preferredWeather).toBe("any")
            expect(latest.skills.preferredDistanceStandard).toBe("any")
            expect(latest.skills.preferredTrackId).toBe(0)
        } finally {
            spy.mockRestore()
        }
    })

    it("Home handlePresetChange clears active target course conditions when applying a built-in preset", async () => {
        const homeSource = fs.readFileSync(path.join(SRC_ROOT, "pages/Home/index.tsx"), "utf8").replace(/\r\n/g, "\n")
        const start = homeSource.indexOf("    const handlePresetChange = ")
        const end = homeSource.indexOf("\n", homeSource.indexOf("\n    }", start) + 1)
        expect(start).toBeGreaterThanOrEqual(0)
        expect(end).toBeGreaterThan(start)

        const code = transformSync(`${homeSource.slice(start, end)}\nreturn handlePresetChange`, {
            configFile: false,
            babelrc: false,
            parserOpts: { allowReturnOutsideFunction: true },
            presets: ["@babel/preset-typescript"],
            filename: "handlePresetChange.ts",
        })!.code!

        const initial = makeTestSettings()
        initial.skills.preferredCourseRotation = "right"
        initial.skills.preferredGroundCondition = "firm"
        initial.skills.preferredSeason = "spring"
        initial.skills.preferredWeather = "sunny"
        initial.skills.preferredDistanceStandard = "standard"
        initial.skills.preferredTrackId = 10008

        const bsc = {
            settings: initial,
            setSettings: (next: Settings) => {
                bsc.settings = next
            },
        }
        let flushed: Settings | null = null
        const bindings: Record<string, unknown> = {
            bsc,
            characterPresets,
            setSelectedPreset: jest.fn(),
            presetCourseOf,
            presetObjectiveOf: adaptiveSkillPolicy.presetObjectiveOf,
            presetMoodFloorOf,
            keepPersonalSettings,
            normalizeSkillPlanDefaults,
            deriveInGameName,
            deriveExcludeOutfits,
            bumpSettingsRevision,
            startGate: { cancel: jest.fn() },
            setPresetSaveState: jest.fn(),
            logWithTimestamp: jest.fn(),
            logErrorWithTimestamp: jest.fn(),
            showSnackbar: jest.fn(),
            flushAndVerifyLaunchConfig: async (merged: Settings) => {
                flushed = merged
                return { ok: true, persisted: { trainee: merged.general.appliedPresetTrainee, revision: merged.general.settingsRevision, hash: "ok" } }
            },
        }

        const handlePresetChange = new Function(...Object.keys(bindings), code)(...Object.values(bindings)) as (
            presetName: string | undefined,
            scenarioOverride?: string
        ) => Promise<void>

        const builtIn = characterPresets[0]
        await handlePresetChange(builtIn.name, builtIn.scenario)

        expect(flushed).not.toBeNull()
        for (const target of [bsc.settings.skills, flushed!.skills]) {
            expect(target.preferredCourseRotation).toBe("any")
            expect(target.preferredGroundCondition).toBe("any")
            expect(target.preferredSeason).toBe("any")
            expect(target.preferredWeather).toBe("any")
            expect(target.preferredDistanceStandard).toBe("any")
            expect(target.preferredTrackId).toBe(0)
        }
    })
})
