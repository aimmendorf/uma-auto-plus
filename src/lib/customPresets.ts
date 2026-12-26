import type { Settings } from "../context/BotStateContext"
import { avoidAdvisoryFor, characterPresets, type CharacterPreset } from "../data/characterPresets"
import characterOutfitsData from "../data/character_outfits.json"
import charactersData from "../data/characters.json"
import supportsData from "../data/supports.json"
import scenariosData from "../data/scenarios.json"
import skillsData from "../data/skills.json"
import racesData from "../data/races.json"
import { DEFAULT_ACCOUNT_TIER, DEFAULT_SKILL_SPEND_MODE, DEFAULT_SKILL_SPEND_OBJECTIVE, presetObjectiveOf, SKILL_SPEND_OBJECTIVES } from "./adaptiveSkillPolicy"
import { COURSE_KEYS, presetCourseOf } from "./courseConditions"
import { SECRET_KEY_PATTERN } from "./bugReport"
import { DEFAULT_MOOD_FLOOR, MOOD_FLOORS, presetMoodFloorOf } from "./moodFloorPolicy"
import { keepPersonalSettings, PERSONAL_SETTINGS } from "./personalSettings"
import { CUSTOM_PRESET_KEY_PREFIX, isCustomPresetKey, parseCustomPresetId, parsePresetName, toCustomPresetKey, type CustomPresetRef } from "./presetNames"
import { normalizeScenarioKey } from "./scenarioKey"
import { BUNDLED_DATA_KEYS, formatChange, withBundledData } from "./settingsUtils"

export { CUSTOM_PRESET_KEY_PREFIX, isCustomPresetKey, parseCustomPresetId, toCustomPresetKey, type CustomPresetRef }

export const CUSTOM_PRESET_SCHEMA_VERSION = 1 as const
export const CUSTOM_PRESET_SINGLE_KIND = "uma-auto-plus.custom-preset" as const
export const CUSTOM_PRESET_BUNDLE_KIND = "uma-auto-plus.custom-preset-bundle" as const

export const CAREER_SCENARIOS = ["URA Finale", "Unity Cup", "Trackblazer", "Grand Concert", "Grandmasters"] as const
export type CareerScenario = (typeof CAREER_SCENARIOS)[number]

export type DeepPartial<T> = {
    [P in keyof T]?: T[P] extends (infer U)[] ? U[] : T[P] extends object ? DeepPartial<T[P]> : T[P]
}

export type CustomPresetCategory = "general" | "training" | "trainingStatTarget" | "racing" | "skills" | "trainingEvent" | "scenarioOverrides"

export type CustomPresetOverrides = DeepPartial<Pick<Settings, CustomPresetCategory>>

export interface CustomPreset {
    id: string
    schemaVersion: typeof CUSTOM_PRESET_SCHEMA_VERSION
    name: string
    traineeName: string
    scenario: CareerScenario
    notes?: string
    overrides: CustomPresetOverrides
    createdAt: string
    updatedAt: string
}

export interface CustomPresetSingleFile {
    kind: typeof CUSTOM_PRESET_SINGLE_KIND
    schemaVersion: typeof CUSTOM_PRESET_SCHEMA_VERSION
    exportedAt: string
    preset: CustomPreset
}

export interface CustomPresetBundleFile {
    kind: typeof CUSTOM_PRESET_BUNDLE_KIND
    schemaVersion: typeof CUSTOM_PRESET_SCHEMA_VERSION
    exportedAt: string
    bundleName?: string
    presets: CustomPreset[]
}

// ============================================================================
// Constants & Limits
// ============================================================================

export const MAX_IMPORT_FILE_BYTES = 2 * 1024 * 1024
export const MAX_PRESET_OVERRIDES_BYTES = 256 * 1024
export const MAX_TOTAL_CUSTOM_PRESETS = 500
export const MAX_BUNDLE_PRESETS = MAX_TOTAL_CUSTOM_PRESETS
export const MAX_PRESET_NAME_LENGTH = 80
export const MAX_PRESET_NOTES_LENGTH = 280

export const SPARK_CAP_HEADROOM = 96
export const MIN_STAT_TARGET = 100
export const HARD_MAX_STAT_TARGET = 2000

export const CUSTOM_PRESET_ID_REGEX = /^[a-z0-9][a-z0-9_-]{2,63}$/

export type StatKey = "speed" | "stamina" | "power" | "guts" | "wit"

export const SCENARIO_STAT_CAPS: Readonly<Record<CareerScenario, Readonly<Record<StatKey, number>>>> = {
    "URA Finale": { speed: 1400, stamina: 1400, power: 1400, guts: 1400, wit: 1400 },
    "Unity Cup": { speed: 1300, stamina: 1300, power: 1300, guts: 1300, wit: 1800 },
    Trackblazer: { speed: 1200, stamina: 1900, power: 1200, guts: 1200, wit: 1500 },
    "Grand Concert": { speed: 1600, stamina: 1300, power: 1300, guts: 1500, wit: 1300 },
    Grandmasters: { speed: 1500, stamina: 1400, power: 1500, guts: 1300, wit: 1300 },
}

const CANONICAL_STATS = ["Speed", "Stamina", "Power", "Guts", "Wit"] as const
const CANONICAL_STATS_SET = new Set<string>(CANONICAL_STATS)
const VALID_PREFERRED_DISTANCES = new Set<string>(["Auto", "Default", "Sprint", "Mile", "Medium", "Long"])
const VALID_RUNNING_STYLES = new Set<string>(["inherit", "no_preference", "front_runner", "pace_chaser", "late_surger", "end_closer"])
const VALID_TRACK_DISTANCES = new Set<string>(["inherit", "no_preference", "sprint", "mile", "medium", "long"])
const VALID_TRACK_SURFACES = new Set<string>(["no_preference", "turf", "dirt"])
const VALID_PREFERRED_TERRAINS = new Set<string>(["Any", "Turf", "Dirt"])
const VALID_APTITUDES = new Set<string>(["S", "A", "B", "C", "D", "E", "F", "G"])
const VALID_GRAND_CONCERT_QUICK_MODES = new Set<string>(["dont_use", "shorten_all", "scenario_only", "trainee_only"])
const VALID_SKILL_PLAN_SLOTS = new Set<string>(["skillPointCheck", "preFinals", "careerComplete"])
const VALID_SKILL_STRATEGIES = new Set<string>(["default", "optimize_skills", "optimize_rank", "optimize_knapsack"])
const VALID_SKILL_PLAN_KEYS = new Set<string>(["enabled", "strategy", "enableBuyInheritedUniqueSkills", "enableBuyNegativeSkills", "buyReadyToEvolve", "plan"])

const SUPPORT_CARD_RENAMES: Readonly<Record<string, string>> = {
    "Ancestors & Guides": "Progenitors and Guides",
}

const ALLOWED_CATEGORIES = new Set<string>(["general", "training", "trainingStatTarget", "racing", "skills", "trainingEvent", "scenarioOverrides"])

/**
 * Pure TypeScript preset baseline mirroring `defaultSettings` across the 7 preset-owned categories
 * (with clean empty racing plan and empty event maps). Kept here instead of importing `defaultSettings`
 * from `BotStateContext.tsx` so pure-Node Jest tests never pull `react-native-css-interop` via `.tsx`.
 * Explicitly typed as `Pick<Settings, CustomPresetCategory>` so `tsc` enforces compile-time parity.
 */
const CUSTOM_PRESET_BASELINE: Pick<Settings, CustomPresetCategory> = {
    general: {
        scenario: "Trackblazer",
        enablePopupCheck: false,
        enableCraneGameAttempt: true,
        enableStopBeforeFinals: false,
        enableStopAtDate: false,
        stopAtDates: ["Senior January Early"],
        waitDelay: 0.5,
        dialogWaitDelay: 0.5,
        enableDatingSchedule: false,
        datingSchedulePreset: "siriusSenior",
        recreationTurns: [29, 35, 43, 47, 52, 55, 58],
        purePassionTurn: -1,
        recreationTotalOutings: 7,
        enableRecreationCatchUp: true,
        appliedPresetTrainee: "",
        appliedPresetTraineeExcludes: "",
        appliedRotationSupportDeckIndex: 0,
        appliedRotationPreferredBorrowName: "",
        settingsRevision: 0,
    },
    training: {
        trainingBlacklist: [],
        statPrioritization: ["Wit", "Speed", "Power", "Stamina", "Guts"],
        maximumFailureChance: 20,
        manualStatCap: 1200,
        disableTrainingOnMaxedStat: true,
        focusOnSparkStatTarget: ["Speed", "Stamina", "Power"],
        enableRainbowTrainingBonus: true,
        enablePrioritizeNearMaxFriendship: true,
        preferredDistanceOverride: "Auto",
        mustRestBeforeSummer: true,
        enableRiskyTraining: true,
        riskyTrainingMinStatGain: 30,
        riskyTrainingMaxFailureChance: 25,
        trainWitDuringFinale: false,
        enablePrioritizeSkillHints: true,
        enableTrainingLevelWeighting: true,
        enableTrainingAnalysisValidation: false,
        enableYoloStatDetection: false,
        moodFloor: DEFAULT_MOOD_FLOOR,
        enableDeckValidation: true,
        deckValidationMinAptitude: "B",
        enableDeckConcentrationCheck: false,
        deckConcentrationCardFloor: 4,
    },
    trainingStatTarget: {
        trainingSprintStatTarget_speedStatTarget: 1200,
        trainingSprintStatTarget_staminaStatTarget: 450,
        trainingSprintStatTarget_powerStatTarget: 900,
        trainingSprintStatTarget_gutsStatTarget: 500,
        trainingSprintStatTarget_witStatTarget: 1200,
        trainingMileStatTarget_speedStatTarget: 1200,
        trainingMileStatTarget_staminaStatTarget: 650,
        trainingMileStatTarget_powerStatTarget: 1000,
        trainingMileStatTarget_gutsStatTarget: 400,
        trainingMileStatTarget_witStatTarget: 800,
        trainingMediumStatTarget_speedStatTarget: 1200,
        trainingMediumStatTarget_staminaStatTarget: 800,
        trainingMediumStatTarget_powerStatTarget: 900,
        trainingMediumStatTarget_gutsStatTarget: 400,
        trainingMediumStatTarget_witStatTarget: 600,
        trainingLongStatTarget_speedStatTarget: 1200,
        trainingLongStatTarget_staminaStatTarget: 1100,
        trainingLongStatTarget_powerStatTarget: 1000,
        trainingLongStatTarget_gutsStatTarget: 500,
        trainingLongStatTarget_witStatTarget: 600,
    },
    racing: {
        enableFarmingFans: false,
        ignoreConsecutiveRaceWarning: false,
        ignoreLowEnergyRacingBlock: true,
        daysToRunExtraRaces: 5,
        disableRaceRetries: false,
        enableFreeRaceRetry: false,
        alarmClockPolicy: "Never",
        enableCompleteCareerOnFailure: false,
        enableStopOnMandatoryRaces: false,
        enableForceRacing: false,
        enableUserInGameRaceAgenda: false,
        limitRacesToInGameAgenda: true,
        skipSummerTrainingForAgenda: false,
        selectedUserAgenda: "Agenda 1",
        customAgendaTitle: "",
        enableRacingPlan: false,
        enableMandatoryRacingPlan: false,
        racingPlan: "",
        racingPlanData: "",
        minFansThreshold: 0,
        preferredTerrain: "Any",
        preferredGrades: ["G1", "G2", "G3"],
        preferredDistances: ["Short", "Mile", "Medium", "Long"],
        lookAheadDays: 10,
        smartRacingCheckInterval: 2,
        juniorYearRaceStrategy: "Default",
        originalRaceStrategy: "Default",
        minimumQualityThreshold: 50.0,
        timeDecayFactor: 0.7,
        improvementThreshold: 50.0,
        appliedRacingSnapshot: "",
    },
    skills: {
        skillSpendMode: DEFAULT_SKILL_SPEND_MODE,
        accountTier: DEFAULT_ACCOUNT_TIER,
        skillSpendObjective: DEFAULT_SKILL_SPEND_OBJECTIVE,
        enableSkillPointCheck: true,
        skillPointCheck: 350,
        preferredRunningStyle: "inherit",
        preferredTrackDistance: "inherit",
        preferredTrackSurface: "no_preference",
        ...presetCourseOf(null),
        skipDoubleCircleUpgrades: false,
        careerEndBuyAnySkill: false,
        plans: {
            skillPointCheck: {
                enabled: true,
                strategy: "optimize_skills",
                enableBuyInheritedUniqueSkills: true,
                enableBuyNegativeSkills: false,
                buyReadyToEvolve: true,
                plan: "",
            },
            preFinals: {
                enabled: true,
                strategy: "optimize_skills",
                enableBuyInheritedUniqueSkills: true,
                enableBuyNegativeSkills: false,
                buyReadyToEvolve: true,
                plan: "",
            },
            careerComplete: {
                enabled: true,
                strategy: "optimize_skills",
                enableBuyInheritedUniqueSkills: true,
                enableBuyNegativeSkills: false,
                buyReadyToEvolve: true,
                plan: "",
            },
        },
    },
    trainingEvent: {
        enablePrioritizeEnergyOptions: true,
        enableAutomaticOCRRetry: true,
        ocrConfidence: 90,
        enableHideOCRComparisonResults: true,
        specialEventOverrides: {
            "New Year's Resolutions": {
                selectedOption: "Option 2: Energy +20",
                requiresConfirmation: false,
            },
            "New Year's Shrine Visit": {
                selectedOption: "Option 1: Energy +30",
                requiresConfirmation: false,
            },
            "Victory!": {
                selectedOption: "Option 2: Energy -5/-20 and random stat gain",
                requiresConfirmation: false,
            },
            "Solid Showing": {
                selectedOption: "Option 1: Energy -15 and random stat gain",
                requiresConfirmation: false,
            },
            Defeat: {
                selectedOption: "Option 1: Energy -25 and random stat gain",
                requiresConfirmation: false,
            },
            "Get Well Soon!": {
                selectedOption: "Option 2: (Random) Mood -1 / Stat decrease / Get Practice Poor negative status",
                requiresConfirmation: false,
            },
            "Don't Overdo It!": {
                selectedOption: "Option 1: Energy +10 / Mood -2 / Stat decrease / Get Practice Poor negative status",
                requiresConfirmation: false,
            },
            "Extra Training": {
                selectedOption: "Option 2: Energy +5",
                requiresConfirmation: false,
            },
            "Acupuncture (Just an Acupuncturist, No Worries! ☆)": {
                selectedOption: "Option 5: Energy +10",
                requiresConfirmation: true,
            },
            "Etsuko's Exhaustive Coverage": {
                selectedOption: "Option 2: Energy Down / Gain skill points",
                requiresConfirmation: false,
            },
            "A Team at Last": {
                selectedOption: "Default",
                requiresConfirmation: false,
            },
        },
        characterEventOverrides: {},
        supportEventOverrides: {},
        scenarioEventOverrides: {},
    },
    scenarioOverrides: {
        trackblazerConsecutiveRacesLimit: 2,
        trackblazerEnergyThreshold: 40,
        trackblazerShopCheckGrades: ["G1", "G2", "G3"],
        trackblazerMinStatGainForCharm: 25,
        trackblazerLowMainStatGainItemFloor: 15,
        trackblazerSkipEmpoweringMegaphoneBelowGain: 0,
        trackblazerSkipMotivatingMegaphoneBelowGain: 0,
        trackblazerSkipCoachingMegaphoneBelowGain: 0,
        trackblazerWhistleForcesTraining: true,
        trackblazerEnableIrregularTraining: false,
        trackblazerIrregularTrainingMinStatGain: 30,
        trackblazerExcludedItems: ["Energy Drink MAX", "Energy Drink MAX EX", "Yummy Cat Food", "Coaching Megaphone"],
        trackblazerShopCheckFrequency: 1,
        trackblazerPreferredDistances: [],
        trackblazerPreferredSurfaces: [],
        grandConcertQuickMode: "dont_use",
    },
}

const ALLOWED_KEYS_BY_CATEGORY: Readonly<Record<CustomPresetCategory, ReadonlySet<string>>> = {
    general: new Set(["scenario", "enablePopupCheck", "enableDatingSchedule", "datingSchedulePreset", "recreationTurns", "purePassionTurn", "recreationTotalOutings", "enableRecreationCatchUp"]),
    training: new Set([
        "trainingBlacklist",
        "statPrioritization",
        "maximumFailureChance",
        "manualStatCap",
        "disableTrainingOnMaxedStat",
        "focusOnSparkStatTarget",
        "enableRainbowTrainingBonus",
        "enablePrioritizeNearMaxFriendship",
        "preferredDistanceOverride",
        "mustRestBeforeSummer",
        "enableRiskyTraining",
        "riskyTrainingMinStatGain",
        "riskyTrainingMaxFailureChance",
        "trainWitDuringFinale",
        "enablePrioritizeSkillHints",
        "enableTrainingLevelWeighting",
        "moodFloor",
        "enableDeckValidation",
        "deckValidationMinAptitude",
        "enableDeckConcentrationCheck",
        "deckConcentrationCardFloor",
    ]),
    trainingStatTarget: new Set(Object.keys(CUSTOM_PRESET_BASELINE.trainingStatTarget)),
    racing: new Set([
        "enableFarmingFans",
        "ignoreConsecutiveRaceWarning",
        "ignoreLowEnergyRacingBlock",
        "daysToRunExtraRaces",
        "enableFreeRaceRetry",
        "enableCompleteCareerOnFailure",
        "enableForceRacing",
        "enableUserInGameRaceAgenda",
        "limitRacesToInGameAgenda",
        "skipSummerTrainingForAgenda",
        "selectedUserAgenda",
        "customAgendaTitle",
        "enableRacingPlan",
        "enableMandatoryRacingPlan",
        "racingPlan",
        "minFansThreshold",
        "preferredTerrain",
        "preferredGrades",
        "preferredDistances",
        "lookAheadDays",
        "smartRacingCheckInterval",
        "juniorYearRaceStrategy",
        "originalRaceStrategy",
        "minimumQualityThreshold",
        "timeDecayFactor",
        "improvementThreshold",
    ]),
    skills: new Set([...COURSE_KEYS, "skillSpendObjective", "preferredRunningStyle", "preferredTrackDistance", "preferredTrackSurface", "skipDoubleCircleUpgrades", "plans"]),
    trainingEvent: new Set(["enablePrioritizeEnergyOptions", "specialEventOverrides", "characterEventOverrides", "supportEventOverrides", "scenarioEventOverrides"]),
    scenarioOverrides: new Set(Object.keys(CUSTOM_PRESET_BASELINE.scenarioOverrides)),
}

const USER_GLOBAL_SKILL_KEYS = new Set<string>(["skillSpendMode", "accountTier", "careerEndBuyAnySkill", "enableSkillPointCheck", "skillPointCheck"])
const USER_GLOBAL_RACING_KEYS = new Set<string>(["alarmClockPolicy"])
const USER_GLOBAL_KEYS_BY_CATEGORY: Readonly<Record<string, ReadonlySet<string>>> = {
    skills: USER_GLOBAL_SKILL_KEYS,
    racing: USER_GLOBAL_RACING_KEYS,
}

/**
 * Subset of `ALLOWED_KEYS_BY_CATEGORY` that built-in presets explicitly ship and reset on apply.
 * Keys in `ALLOWED_KEYS_BY_CATEGORY` outside these sets (such as `grandConcertQuickMode`,
 * `manualStatCap`, `enableDeckValidation`, `deckValidationMinAptitude`, `enableDeckConcentrationCheck`,
 * `deckConcentrationCardFloor`, `enablePrioritizeNearMaxFriendship`, `enableTrainingLevelWeighting`,
 * `ignoreLowEnergyRacingBlock`, `skipDoubleCircleUpgrades`, dating/recreation overrides, and extra
 * Trackblazer item tuning) are left at the player's current value unless the custom preset explicitly
 * sets them.
 */
const PRESET_RESET_KEYS_BY_CATEGORY: Readonly<Record<CustomPresetCategory, ReadonlySet<string>>> = {
    general: new Set(["scenario", "enablePopupCheck"]),
    training: new Set([
        "trainingBlacklist",
        "statPrioritization",
        "maximumFailureChance",
        "disableTrainingOnMaxedStat",
        "focusOnSparkStatTarget",
        "enableRainbowTrainingBonus",
        "preferredDistanceOverride",
        "mustRestBeforeSummer",
        "enableRiskyTraining",
        "riskyTrainingMinStatGain",
        "riskyTrainingMaxFailureChance",
        "trainWitDuringFinale",
        "enablePrioritizeSkillHints",
        "moodFloor",
    ]),
    trainingStatTarget: new Set(Object.keys(CUSTOM_PRESET_BASELINE.trainingStatTarget)),
    racing: new Set([
        "enableFarmingFans",
        "ignoreConsecutiveRaceWarning",
        "daysToRunExtraRaces",
        "enableFreeRaceRetry",
        "enableCompleteCareerOnFailure",
        "enableForceRacing",
        "enableUserInGameRaceAgenda",
        "limitRacesToInGameAgenda",
        "skipSummerTrainingForAgenda",
        "selectedUserAgenda",
        "customAgendaTitle",
        "enableRacingPlan",
        "enableMandatoryRacingPlan",
        "racingPlan",
        "minFansThreshold",
        "preferredTerrain",
        "preferredGrades",
        "preferredDistances",
        "lookAheadDays",
        "smartRacingCheckInterval",
        "juniorYearRaceStrategy",
        "originalRaceStrategy",
        "minimumQualityThreshold",
        "timeDecayFactor",
        "improvementThreshold",
    ]),
    skills: new Set([...COURSE_KEYS, "skillSpendObjective", "preferredRunningStyle", "preferredTrackDistance", "preferredTrackSurface", "plans"]),
    trainingEvent: new Set(["enablePrioritizeEnergyOptions", "specialEventOverrides", "characterEventOverrides"]),
    scenarioOverrides: new Set([
        "trackblazerConsecutiveRacesLimit",
        "trackblazerEnergyThreshold",
        "trackblazerShopCheckGrades",
        "trackblazerMinStatGainForCharm",
        "trackblazerWhistleForcesTraining",
        "trackblazerEnableIrregularTraining",
        "trackblazerIrregularTrainingMinStatGain",
        "trackblazerExcludedItems",
        "trackblazerShopCheckFrequency",
    ]),
}

const EVENT_OVERRIDE_MAP_KEYS = new Set<string>(["characterEventOverrides", "supportEventOverrides", "scenarioEventOverrides"])

const RUNTIME_KEYS_BY_CATEGORY: Readonly<Record<string, ReadonlySet<string>>> = {
    general: new Set(["appliedPresetTrainee", "appliedPresetTraineeExcludes", "appliedRotationSupportDeckIndex", "appliedRotationPreferredBorrowName", "settingsRevision"]),
    racing: new Set(["appliedRacingSnapshot"]),
}

const DEPRECATED_KEYS_BY_CATEGORY: Readonly<Record<string, ReadonlySet<string>>> = {
    scenarioOverrides: new Set(["trackblazerMaxRetriesPerRace", "trackblazerRetryRacesBeforeFinalGrades"]),
}

const BUNDLED_KEY_SET = new Set<string>(BUNDLED_DATA_KEYS.map(([cat, key]) => `${cat}.${key}`))

const PERSONAL_KEY_SETS: Readonly<Record<string, ReadonlySet<string>>> = Object.fromEntries(Object.entries(PERSONAL_SETTINGS).map(([cat, keys]) => [cat, new Set(keys)]))

// ============================================================================
// Validation Types
// ============================================================================

export type ValidationSeverity = "error" | "warning"

export type ValidationCode =
    // Envelope & resource limits
    | "INVALID_JSON"
    | "PAYLOAD_TOO_LARGE"
    | "INVALID_ENVELOPE"
    | "SETTINGS_EXPORT_MISROUTED"
    | "UNSUPPORTED_SCHEMA_VERSION"
    | "EMPTY_BUNDLE"
    | "BUNDLE_LIMIT_EXCEEDED"
    | "DUPLICATE_IN_BUNDLE"
    | "STORE_LIMIT_EXCEEDED"
    | "CONFLICT_COLLISION"
    | "OVERWRITE_TARGET_MISSING"
    // Identity & metadata
    | "INVALID_ID"
    | "INVALID_NAME"
    | "INVALID_NOTES"
    | "INVALID_TIMESTAMP"
    | "UNKNOWN_SCENARIO"
    | "SCENARIO_MISMATCH"
    | "UNKNOWN_TRAINEE"
    | "TRAINEE_SPELLING_CANONICALIZED"
    | "UNKNOWN_OUTFIT"
    | "OUTFIT_SPELLING_CANONICALIZED"
    | "MATCHES_BUILTIN_NAME"
    | "SCENARIO_AVOID_ADVISORY"
    // Security & schema boundary
    | "INVALID_OVERRIDES_ROOT"
    | "FORBIDDEN_CATEGORY"
    | "FORBIDDEN_SECRET_KEY"
    | "BUNDLED_DATA_FORBIDDEN"
    | "UNKNOWN_OVERRIDE_KEY"
    | "INVALID_FIELD_TYPE"
    | "INVALID_ENUM_VALUE"
    | "IGNORED_PERSONAL_SETTING"
    | "IGNORED_USER_GLOBAL_SETTING"
    | "IGNORED_RUNTIME_FIELD"
    | "IGNORED_DEPRECATED_KEY"
    // Domain validation
    | "INVALID_STAT_PRIORITIZATION"
    | "INVALID_STAT_TARGET_KEY"
    | "STAT_TARGET_OUT_OF_RANGE"
    | "STAT_TARGET_EXCEEDS_CAP"
    | "STAT_TARGET_ABOVE_BASE_CAP"
    | "UNKNOWN_SKILL_PLAN_SLOT"
    | "INVALID_SKILL_PLAN_FORMAT"
    | "UNKNOWN_SKILL_ID"
    | "SKILL_POINT_CHECK_PLAN_FORCED_ON"
    | "INVALID_EVENT_KEY_FORMAT"
    | "UNKNOWN_EVENT_ENTITY"
    | "UNKNOWN_EVENT_KEY"
    | "INVALID_EVENT_OPTION_INDEX"
    | "MIGRATED_SUPPORT_KEY"
    | "UNKNOWN_SPECIAL_EVENT"
    | "INVALID_SPECIAL_EVENT_OVERRIDE"
    | "INVALID_RACING_PLAN_JSON"
    | "UNKNOWN_RACE_IN_PLAN"
    | "RACE_TURN_MISMATCH"
    | "POPUP_CHECK_ENABLED"

export interface ValidationIssue {
    severity: ValidationSeverity
    code: ValidationCode
    path: string
    message: string
}

export interface CharacterOutfitRecord {
    name: string
    outfits: { title: string; cardId: number; releasedEn?: string | null }[]
}

export interface ValidationCatalog {
    characterOutfits: Record<string, CharacterOutfitRecord>
    characters: Record<string, Record<string, string[]>>
    supports: Record<string, Record<string, string[]>>
    scenarios: Record<string, Record<string, string[]>>
    knownSkillIds: ReadonlySet<number>
    races: Record<string, { name: string; date: string; turnNumber: number }>
    builtInPresets: readonly CharacterPreset[]
}

export interface ValidatePresetOptions {
    catalog?: ValidationCatalog
    now?: Date
    idGenerator?: () => string
    /** When true, require schemaVersion === 1 on the preset object itself (used for bare imports). */
    requireSchemaVersion?: boolean
}

export interface PresetValidationResult {
    ok: boolean
    sanitized: CustomPreset | null
    /** Whether the input explicitly specified a valid `id` (distinguishes explicit ID from generated ID for conflict matching). */
    hasExplicitId: boolean
    errors: ValidationIssue[]
    warnings: ValidationIssue[]
}

export type ConflictResolution = "skip" | "rename" | "overwrite"
export type ImportResolution = "insert" | ConflictResolution
export type ConflictKind = "same_id" | "same_name_and_scenario" | "same_id_and_name"

export interface OverrideDiffItem {
    path: string
    oldValue: unknown
    newValue: unknown
    oldText: string
    newText: string
}

export interface ImportConflict {
    conflictKind: ConflictKind
    existing: CustomPreset
    suggestedRename: string
    diff: OverrideDiffItem[]
}

export interface ImportPlanEntry {
    index: number
    rawName: string
    sanitized: CustomPreset | null
    hasExplicitId: boolean
    errors: ValidationIssue[]
    warnings: ValidationIssue[]
    conflict: ImportConflict | null
    defaultResolution: ImportResolution
}

export interface CustomPresetImportPlan {
    ok: boolean
    fileKind: "single" | "bundle" | "bare" | "unknown"
    bundleName?: string
    globalErrors: ValidationIssue[]
    entries: ImportPlanEntry[]
}

export interface ImportCommitPlan {
    ok: boolean
    toInsert: CustomPreset[]
    toUpdate: CustomPreset[]
    skipped: number
    errors: ValidationIssue[]
}

export interface BuildFromSettingsOptions {
    id?: string
    name: string
    traineeName: string
    scenario: CareerScenario
    notes?: string
    includeSupportAndScenarioOverrides?: boolean
    now?: Date
    idGenerator?: () => string
    catalog?: ValidationCatalog
}

export interface ApplyCustomPresetOptions {
    rotationEntry?: {
        inGameName: string
        excludeOutfits?: string[]
        supportDeckIndex?: number
        preferredBorrowName?: string
    }
}

export type ResolvedPreset =
    | { isCustom: false; key: string; name: string; traineeName: string; scenario: string; preset: CharacterPreset }
    | { isCustom: true; key: string; name: string; traineeName: string; scenario: CareerScenario; customPreset: CustomPreset }

// ============================================================================
// Pure Utilities
// ============================================================================

const isPlainObject = (value: unknown): value is Record<string, any> => typeof value === "object" && value !== null && !Array.isArray(value)

const squashName = (name: string): string => name.toLowerCase().replace(/[^a-z0-9]/g, "")

/** Normalized uniqueness key (case + internal whitespace insensitive) for `(name_key, scenario)`. */
export function normalizePresetNameKey(name: string): string {
    return name.trim().replace(/\s+/g, " ").toLowerCase()
}

/** Pure-JS UTF-8 byte counter (works identically in Node, Jest, and Hermes without Buffer/TextEncoder). */
export function utf8ByteLength(str: string): number {
    let bytes = 0
    for (let i = 0; i < str.length; i++) {
        const code = str.charCodeAt(i)
        if (code <= 0x7f) {
            bytes += 1
        } else if (code <= 0x7ff) {
            bytes += 2
        } else if (code >= 0xd800 && code <= 0xdbff && i + 1 < str.length) {
            const next = str.charCodeAt(i + 1)
            if (next >= 0xdc00 && next <= 0xdfff) {
                bytes += 4
                i += 1
            } else {
                bytes += 3
            }
        } else {
            bytes += 3
        }
    }
    return bytes
}

/** Generates a valid collision-resistant custom preset ID (`cp_<timestampBase36>_<8hex>`). */
export function generateCustomPresetId(now: Date = new Date()): string {
    const ts = Math.max(0, Math.floor(now.getTime())).toString(36)
    let hex = ""
    for (let i = 0; i < 8; i++) {
        hex += Math.floor(Math.random() * 16).toString(16)
    }
    return `cp_${ts}_${hex}`
}

const isCareerScenario = (value: string): value is CareerScenario => (CAREER_SCENARIOS as readonly string[]).includes(value)

let cachedDefaultCatalog: ValidationCatalog | null = null

export function getDefaultValidationCatalog(): ValidationCatalog {
    if (!cachedDefaultCatalog) {
        const knownSkillIds = new Set<number>()
        for (const skill of Object.values(skillsData as Record<string, { id: number }>)) {
            if (typeof skill?.id === "number") knownSkillIds.add(skill.id)
        }
        cachedDefaultCatalog = {
            characterOutfits: characterOutfitsData as Record<string, CharacterOutfitRecord>,
            characters: charactersData as unknown as Record<string, Record<string, string[]>>,
            supports: supportsData as unknown as Record<string, Record<string, string[]>>,
            scenarios: scenariosData as unknown as Record<string, Record<string, string[]>>,
            knownSkillIds,
            races: racesData as unknown as Record<string, { name: string; date: string; turnNumber: number }>,
            builtInPresets: characterPresets,
        }
    }
    return cachedDefaultCatalog
}

const deepEqual = (a: unknown, b: unknown): boolean => {
    if (a === b) return true
    if (a == null || b == null || typeof a !== typeof b) return false
    if (Array.isArray(a) || Array.isArray(b)) {
        return Array.isArray(a) && Array.isArray(b) && a.length === b.length && a.every((item, i) => deepEqual(item, b[i]))
    }
    if (isPlainObject(a) && isPlainObject(b)) {
        const keysA = Object.keys(a)
            .filter((k) => a[k] !== undefined)
            .sort()
        const keysB = Object.keys(b)
            .filter((k) => b[k] !== undefined)
            .sort()
        return keysA.length === keysB.length && keysA.every((k, idx) => k === keysB[idx] && deepEqual(a[k], b[k]))
    }
    return false
}

const cloneJson = <T>(value: T): T => JSON.parse(JSON.stringify(value)) as T

const stripSecretsDeep = (value: unknown): unknown => {
    if (Array.isArray(value)) return value.map(stripSecretsDeep)
    if (!isPlainObject(value)) return value
    const out: Record<string, unknown> = {}
    for (const [k, v] of Object.entries(value)) {
        if (!SECRET_KEY_PATTERN.test(k)) {
            out[k] = stripSecretsDeep(v)
        }
    }
    return out
}

const scanSecretsDeep = (value: unknown, basePath: string, issues: ValidationIssue[]): void => {
    if (Array.isArray(value)) {
        value.forEach((item, idx) => scanSecretsDeep(item, `${basePath}[${idx}]`, issues))
        return
    }
    if (!isPlainObject(value)) return
    for (const [k, v] of Object.entries(value)) {
        const nextPath = basePath ? `${basePath}.${k}` : k
        if (SECRET_KEY_PATTERN.test(k)) {
            issues.push({
                severity: "error",
                code: "FORBIDDEN_SECRET_KEY",
                path: nextPath,
                message: `Key "${nextPath}" looks like a credential or secret and is not allowed in custom presets.`,
            })
        } else {
            scanSecretsDeep(v, nextPath, issues)
        }
    }
}

const extractStatFromTargetKey = (key: string): StatKey | null => {
    const m = key.match(/_(speed|stamina|power|guts|wit)StatTarget$/)
    return m ? (m[1] as StatKey) : null
}

/** Returns the canonical base trainee name, preferring built-in preset spellings (e.g. `"T.M. Opera O"`) over `character_outfits.json` (e.g. `"TM Opera O"`). */
export function canonicalBaseTraineeName(outfitRecordName: string, builtInPresets: readonly CharacterPreset[] = characterPresets): string {
    const target = squashName(outfitRecordName)
    if (!target) return outfitRecordName
    for (const p of builtInPresets) {
        const parsedBase = parsePresetName(p.traineeName ?? p.name).base
        if (parsedBase && squashName(parsedBase) === target) {
            return parsedBase
        }
    }
    return outfitRecordName
}

/** Computes the in-game Trainee Select target string ("[Outfit] Base" or "Base") directly from a canonical `traineeName`. */
export function deriveInGameNameFromTrainee(traineeName: string): string {
    const trimmed = traineeName.trim()
    if (!trimmed) return ""
    const { base, outfit } = parsePresetName(trimmed)
    return outfit ? `[${outfit}] ${base}` : base
}

/** Computes sibling outfit exclusions for a bare base-name `traineeName`, mirroring `rotationSnapshots.deriveExcludeOutfits`. */
export function deriveExcludeOutfitsFromTrainee(traineeName: string, catalog: ValidationCatalog = getDefaultValidationCatalog()): string[] {
    const trimmed = traineeName.trim()
    if (!trimmed) return []
    if (parsePresetName(trimmed).outfit) return []
    const base = parsePresetName(trimmed).base
    const outfits = new Set<string>()
    const data = Object.values(catalog.characterOutfits).find((c) => squashName(c.name) === squashName(base))
    const byCard = [...(data?.outfits ?? [])].sort((a, b) => a.cardId - b.cardId)
    byCard.forEach((o) => outfits.add(o.title))
    for (const p of catalog.builtInPresets) {
        const resolved = p.traineeName ?? p.name
        const parsed = parsePresetName(resolved)
        if (parsed.outfit && squashName(parsed.base) === squashName(base)) outfits.add(parsed.outfit)
    }
    if (byCard.length > 0) outfits.delete(byCard[0].title)
    return [...outfits]
}

// ============================================================================
// Baseline & Export Sanitizer
// ============================================================================

/** Clean preset baseline across the 7 preset-owned categories (never includes prior trainee state or giant default race blob). */
export function createCustomPresetBaseline(): Pick<Settings, CustomPresetCategory> {
    return cloneJson(CUSTOM_PRESET_BASELINE)
}

/**
 * Defense-in-depth sanitizer used on export AND apply: strips any forbidden category,
 * personal setting, user-global skill setting, runtime field, bundled dataset, deprecated key,
 * or key matching `SECRET_KEY_PATTERN`.
 */
export function sanitizeOverridesForExport(overrides: unknown): CustomPresetOverrides {
    if (!isPlainObject(overrides)) return {}
    const out: Record<string, Record<string, unknown>> = {}

    for (const [category, rawCatValue] of Object.entries(overrides)) {
        if (!ALLOWED_CATEGORIES.has(category)) continue
        if (!isPlainObject(rawCatValue)) continue

        const cat = category as CustomPresetCategory
        const allowedKeys = ALLOWED_KEYS_BY_CATEGORY[cat]
        const personalSet = PERSONAL_KEY_SETS[cat]
        const runtimeSet = RUNTIME_KEYS_BY_CATEGORY[cat]
        const deprecatedSet = DEPRECATED_KEYS_BY_CATEGORY[cat]
        const sanitizedCat: Record<string, unknown> = {}

        for (const [key, value] of Object.entries(rawCatValue)) {
            if (value === undefined) continue
            if (SECRET_KEY_PATTERN.test(key)) continue
            if (BUNDLED_KEY_SET.has(`${cat}.${key}`)) continue
            if (personalSet?.has(key)) continue
            if (USER_GLOBAL_KEYS_BY_CATEGORY[cat]?.has(key)) continue
            if (runtimeSet?.has(key)) continue
            if (deprecatedSet?.has(key)) continue
            if (!allowedKeys.has(key)) continue

            if (cat === "racing" && key === "racingPlan" && typeof value === "string" && value.trim() !== "") {
                try {
                    const parsed = JSON.parse(value)
                    if (Array.isArray(parsed)) {
                        const cleanEntries = parsed
                            .filter(
                                (item): item is { raceName: string; date: string; priority: number; turnNumber: number } =>
                                    isPlainObject(item) &&
                                    typeof item.raceName === "string" &&
                                    typeof item.date === "string" &&
                                    typeof item.priority === "number" &&
                                    Number.isFinite(item.priority) &&
                                    typeof item.turnNumber === "number" &&
                                    Number.isInteger(item.turnNumber)
                            )
                            .map((item) => ({
                                raceName: item.raceName,
                                date: item.date,
                                priority: item.priority,
                                turnNumber: item.turnNumber,
                            }))
                        sanitizedCat[key] = JSON.stringify(cleanEntries)
                    } else {
                        sanitizedCat[key] = ""
                    }
                } catch {
                    sanitizedCat[key] = ""
                }
                continue
            }

            if (cat === "skills" && key === "plans" && isPlainObject(value)) {
                const cleanPlans: Record<string, Record<string, unknown>> = {}
                for (const [slot, slotVal] of Object.entries(value)) {
                    if (!VALID_SKILL_PLAN_SLOTS.has(slot) || !isPlainObject(slotVal)) continue
                    const cleanSlot: Record<string, unknown> = {}
                    for (const [sk, sv] of Object.entries(slotVal)) {
                        if (sv !== undefined && VALID_SKILL_PLAN_KEYS.has(sk) && !SECRET_KEY_PATTERN.test(sk)) {
                            cleanSlot[sk] = stripSecretsDeep(cloneJson(sv))
                        }
                    }
                    if (slot === "skillPointCheck" && cleanSlot.enabled === false) {
                        cleanSlot.enabled = true
                    }
                    if (Object.keys(cleanSlot).length > 0) cleanPlans[slot] = cleanSlot
                }
                if (Object.keys(cleanPlans).length > 0) sanitizedCat[key] = cleanPlans
                continue
            }

            if (cat === "trainingEvent" && EVENT_OVERRIDE_MAP_KEYS.has(key)) {
                if (!isPlainObject(value)) continue
                const cleanMap: Record<string, number> = {}
                let valid = true
                for (const [evKey, evVal] of Object.entries(value)) {
                    if (typeof evVal !== "number" || !Number.isFinite(evVal) || !Number.isInteger(evVal) || evVal < 0 || evVal > 10) {
                        valid = false
                        break
                    }
                    cleanMap[evKey] = evVal
                }
                if (valid && Object.keys(cleanMap).length > 0) {
                    sanitizedCat[key] = cleanMap
                }
                continue
            }

            sanitizedCat[key] = stripSecretsDeep(cloneJson(value))
        }

        if (Object.keys(sanitizedCat).length > 0) {
            out[cat] = sanitizedCat
        }
    }

    return out as CustomPresetOverrides
}

// ============================================================================
// Fail-Closed Validator
// ============================================================================

function validateFieldTypeAgainstDefault(category: CustomPresetCategory, key: string, value: unknown, path: string, errors: ValidationIssue[]): boolean {
    const defaultVal = (CUSTOM_PRESET_BASELINE[category] as Record<string, unknown>)[key]
    if (typeof defaultVal === "boolean") {
        if (typeof value !== "boolean") {
            errors.push({ severity: "error", code: "INVALID_FIELD_TYPE", path, message: `Expected a boolean at "${path}".` })
            return false
        }
        return true
    }
    if (typeof defaultVal === "number") {
        if (typeof value !== "number" || !Number.isFinite(value)) {
            errors.push({ severity: "error", code: "INVALID_FIELD_TYPE", path, message: `Expected a finite number at "${path}".` })
            return false
        }
        return true
    }
    if (typeof defaultVal === "string") {
        if (typeof value !== "string") {
            errors.push({ severity: "error", code: "INVALID_FIELD_TYPE", path, message: `Expected a string at "${path}".` })
            return false
        }
        return true
    }
    if (Array.isArray(defaultVal)) {
        if (!Array.isArray(value)) {
            errors.push({ severity: "error", code: "INVALID_FIELD_TYPE", path, message: `Expected an array at "${path}".` })
            return false
        }
        if (key === "recreationTurns") {
            if (!value.every((n) => typeof n === "number" && Number.isInteger(n))) {
                errors.push({ severity: "error", code: "INVALID_FIELD_TYPE", path, message: `Expected an array of integers at "${path}".` })
                return false
            }
            return true
        }
        if (!value.every((s) => typeof s === "string")) {
            errors.push({ severity: "error", code: "INVALID_FIELD_TYPE", path, message: `Expected an array of strings at "${path}".` })
            return false
        }
        return true
    }
    if (isPlainObject(defaultVal)) {
        if (!isPlainObject(value)) {
            errors.push({ severity: "error", code: "INVALID_FIELD_TYPE", path, message: `Expected an object at "${path}".` })
            return false
        }
        return true
    }
    return true
}

function validateEventOverridesMap(
    mapValue: unknown,
    catalogMap: Record<string, Record<string, string[]>>,
    path: string,
    options: { allowSupportRenames?: boolean; suggestEntitySquash?: boolean },
    errors: ValidationIssue[],
    warnings: ValidationIssue[]
): Record<string, number> {
    const sanitized: Record<string, number> = {}
    if (!isPlainObject(mapValue)) {
        errors.push({ severity: "error", code: "INVALID_FIELD_TYPE", path, message: `Expected an object map at "${path}".` })
        return sanitized
    }

    const entries = Object.entries(mapValue)
    // First pass: record explicit non-renamed target keys so a migrated legacy key does not overwrite an explicit new key.
    const explicitNewKeys = new Set<string>()
    if (options.allowSupportRenames) {
        for (const [rawKey] of entries) {
            const sep = rawKey.indexOf("|")
            if (sep > 0) {
                const ent = rawKey.slice(0, sep)
                if (!Object.hasOwn(SUPPORT_CARD_RENAMES, ent)) explicitNewKeys.add(rawKey)
            }
        }
    }

    for (const [rawKey, rawOptionIdx] of entries) {
        const entryPath = `${path}.${rawKey}`
        if (typeof rawOptionIdx !== "number" || !Number.isFinite(rawOptionIdx) || !Number.isInteger(rawOptionIdx)) {
            errors.push({
                severity: "error",
                code: "INVALID_FIELD_TYPE",
                path: entryPath,
                message: `Event option index for "${rawKey}" must be an integer.`,
            })
            continue
        }

        const sep = rawKey.indexOf("|")
        if (sep <= 0 || sep === rawKey.length - 1) {
            errors.push({
                severity: "error",
                code: "INVALID_EVENT_KEY_FORMAT",
                path: entryPath,
                message: `Event override key "${rawKey}" must use the format "<Entity>|<Event Name>".`,
            })
            continue
        }

        let entity = rawKey.slice(0, sep)
        const eventName = rawKey.slice(sep + 1)
        if (!entity.trim() || !eventName.trim()) {
            errors.push({
                severity: "error",
                code: "INVALID_EVENT_KEY_FORMAT",
                path: entryPath,
                message: `Event override key "${rawKey}" has an empty entity or event name.`,
            })
            continue
        }

        let effectiveKey = rawKey
        let skippedBecauseExplicitNewKeyExists = false
        if (options.allowSupportRenames && Object.hasOwn(SUPPORT_CARD_RENAMES, entity)) {
            const renamed = SUPPORT_CARD_RENAMES[entity]
            const migratedKey = `${renamed}|${eventName}`
            warnings.push({
                severity: "warning",
                code: "MIGRATED_SUPPORT_KEY",
                path: entryPath,
                message: `Migrated renamed support key "${rawKey}" to "${migratedKey}".`,
            })
            entity = renamed
            effectiveKey = migratedKey
            if (explicitNewKeys.has(migratedKey)) {
                skippedBecauseExplicitNewKeyExists = true
            }
        }

        if (!Object.hasOwn(catalogMap, entity)) {
            let hint = ""
            if (options.suggestEntitySquash) {
                const squashed = squashName(entity)
                const match = Object.keys(catalogMap).find((k) => squashName(k) === squashed)
                if (match) hint = ` Did you mean "${match}"?`
            }
            errors.push({
                severity: "error",
                code: "UNKNOWN_EVENT_ENTITY",
                path: entryPath,
                message: `Unknown event entity "${entity}" in "${rawKey}".${hint}`,
            })
            continue
        }

        const entityEvents = catalogMap[entity]
        if (!Object.hasOwn(entityEvents, eventName)) {
            errors.push({
                severity: "error",
                code: "UNKNOWN_EVENT_KEY",
                path: entryPath,
                message: `Unknown event "${eventName}" for "${entity}".`,
            })
            continue
        }

        const choices = entityEvents[eventName]
        const optionCount = Array.isArray(choices) ? choices.length : 0
        if (rawOptionIdx < 0 || rawOptionIdx >= optionCount) {
            const validRange = optionCount > 0 ? `0..${optionCount - 1}` : "none"
            errors.push({
                severity: "error",
                code: "INVALID_EVENT_OPTION_INDEX",
                path: entryPath,
                message: `Event option index ${rawOptionIdx} for "${rawKey}" is out of range (valid: ${validRange}).`,
            })
            continue
        }

        if (!skippedBecauseExplicitNewKeyExists) {
            sanitized[effectiveKey] = rawOptionIdx
        }
    }

    return sanitized
}

function validateSpecialEventOverrides(raw: unknown, path: string, errors: ValidationIssue[]): Record<string, { selectedOption: string; requiresConfirmation: boolean }> {
    const out: Record<string, { selectedOption: string; requiresConfirmation: boolean }> = {}
    if (!isPlainObject(raw)) {
        errors.push({ severity: "error", code: "INVALID_FIELD_TYPE", path, message: `Expected an object at "${path}".` })
        return out
    }
    const allowedSpecial = CUSTOM_PRESET_BASELINE.trainingEvent.specialEventOverrides
    for (const [eventKey, val] of Object.entries(raw)) {
        const entryPath = `${path}.${eventKey}`
        if (SECRET_KEY_PATTERN.test(eventKey)) {
            errors.push({
                severity: "error",
                code: "FORBIDDEN_SECRET_KEY",
                path: entryPath,
                message: `Key "${entryPath}" matches a restricted secret pattern.`,
            })
            continue
        }
        if (!Object.hasOwn(allowedSpecial, eventKey)) {
            errors.push({
                severity: "error",
                code: "UNKNOWN_SPECIAL_EVENT",
                path: entryPath,
                message: `Unknown special event "${eventKey}".`,
            })
            continue
        }
        if (!isPlainObject(val)) {
            errors.push({
                severity: "error",
                code: "INVALID_SPECIAL_EVENT_OVERRIDE",
                path: entryPath,
                message: `Special event override "${eventKey}" must be an object with selectedOption and requiresConfirmation.`,
            })
            continue
        }
        scanSecretsDeep(val, entryPath, errors)
        if (typeof val.selectedOption !== "string" || val.selectedOption.trim().length === 0 || typeof val.requiresConfirmation !== "boolean") {
            errors.push({
                severity: "error",
                code: "INVALID_SPECIAL_EVENT_OVERRIDE",
                path: entryPath,
                message: `Special event override "${eventKey}" requires a non-empty string "selectedOption" and boolean "requiresConfirmation".`,
            })
            continue
        }
        out[eventKey] = {
            selectedOption: val.selectedOption,
            requiresConfirmation: val.requiresConfirmation,
        }
    }
    return out
}

function validateSkillPlans(raw: unknown, path: string, catalog: ValidationCatalog, errors: ValidationIssue[], warnings: ValidationIssue[]): Record<string, Record<string, unknown>> {
    const out: Record<string, Record<string, unknown>> = {}
    if (!isPlainObject(raw)) {
        errors.push({ severity: "error", code: "INVALID_FIELD_TYPE", path, message: `Expected an object at "${path}".` })
        return out
    }

    for (const [slot, slotVal] of Object.entries(raw)) {
        const slotPath = `${path}.${slot}`
        if (SECRET_KEY_PATTERN.test(slot)) {
            errors.push({ severity: "error", code: "FORBIDDEN_SECRET_KEY", path: slotPath, message: `Key "${slotPath}" matches a restricted secret pattern.` })
            continue
        }
        if (!VALID_SKILL_PLAN_SLOTS.has(slot)) {
            errors.push({
                severity: "error",
                code: "UNKNOWN_SKILL_PLAN_SLOT",
                path: slotPath,
                message: `Unknown skill plan slot "${slot}". Valid slots: skillPointCheck, preFinals, careerComplete.`,
            })
            continue
        }
        if (!isPlainObject(slotVal)) {
            errors.push({ severity: "error", code: "INVALID_FIELD_TYPE", path: slotPath, message: `Skill plan slot "${slot}" must be an object.` })
            continue
        }

        const sanitizedSlot: Record<string, unknown> = {}
        for (const [k, v] of Object.entries(slotVal)) {
            const fieldPath = `${slotPath}.${k}`
            if (SECRET_KEY_PATTERN.test(k)) {
                errors.push({ severity: "error", code: "FORBIDDEN_SECRET_KEY", path: fieldPath, message: `Key "${fieldPath}" matches a restricted secret pattern.` })
                continue
            }
            if (!VALID_SKILL_PLAN_KEYS.has(k)) {
                errors.push({ severity: "error", code: "UNKNOWN_OVERRIDE_KEY", path: fieldPath, message: `Unrecognized skill plan field "${k}" at "${fieldPath}".` })
                continue
            }
            if (k === "enabled" || k === "enableBuyInheritedUniqueSkills" || k === "enableBuyNegativeSkills" || k === "buyReadyToEvolve") {
                if (typeof v !== "boolean") {
                    errors.push({ severity: "error", code: "INVALID_FIELD_TYPE", path: fieldPath, message: `Expected a boolean at "${fieldPath}".` })
                    continue
                }
                if (slot === "skillPointCheck" && k === "enabled" && v === false) {
                    warnings.push({
                        severity: "warning",
                        code: "SKILL_POINT_CHECK_PLAN_FORCED_ON",
                        path: fieldPath,
                        message: `The skillPointCheck plan cannot be disabled in a custom preset because reaching the threshold with its plan off stops queued runs; it was enabled automatically.`,
                    })
                    sanitizedSlot[k] = true
                    continue
                }
                sanitizedSlot[k] = v
            } else if (k === "strategy") {
                if (typeof v !== "string") {
                    errors.push({ severity: "error", code: "INVALID_FIELD_TYPE", path: fieldPath, message: `Expected a string at "${fieldPath}".` })
                    continue
                }
                if (!VALID_SKILL_STRATEGIES.has(v)) {
                    errors.push({
                        severity: "error",
                        code: "INVALID_ENUM_VALUE",
                        path: fieldPath,
                        message: `Invalid skill strategy "${v}". Valid values: ${[...VALID_SKILL_STRATEGIES].join(", ")}.`,
                    })
                    continue
                }
                sanitizedSlot[k] = v
            } else if (k === "plan") {
                if (typeof v !== "string") {
                    errors.push({ severity: "error", code: "INVALID_FIELD_TYPE", path: fieldPath, message: `Expected a string at "${fieldPath}".` })
                    continue
                }
                const trimmed = v.trim()
                if (trimmed === "") {
                    sanitizedSlot[k] = ""
                    continue
                }
                const tokens = trimmed.split(",")
                const badFormat = tokens.some((tok) => {
                    const t = tok.trim()
                    return t === "" || !/^\d+$/.test(t)
                })
                if (badFormat) {
                    errors.push({
                        severity: "error",
                        code: "INVALID_SKILL_PLAN_FORMAT",
                        path: fieldPath,
                        message: `Skill plan at "${fieldPath}" must be a comma-separated list of integer skill IDs.`,
                    })
                    continue
                }
                const parsedIds = tokens.map((tok) => Number(tok.trim()))
                const unknownIds = [...new Set(parsedIds.filter((id) => !catalog.knownSkillIds.has(id)))]
                if (unknownIds.length > 0) {
                    errors.push({
                        severity: "error",
                        code: "UNKNOWN_SKILL_ID",
                        path: fieldPath,
                        message: `Unknown skill ID(s) in "${fieldPath}": ${unknownIds.join(", ")}.`,
                    })
                    continue
                }
                sanitizedSlot[k] = parsedIds.join(",")
            }
        }
        out[slot] = sanitizedSlot
    }

    return out
}

function validateRacingPlanString(raw: string, path: string, catalog: ValidationCatalog, errors: ValidationIssue[]): string {
    const trimmed = raw.trim()
    if (trimmed === "") return ""

    let parsed: unknown
    try {
        parsed = JSON.parse(trimmed)
    } catch {
        errors.push({ severity: "error", code: "INVALID_RACING_PLAN_JSON", path, message: `Racing plan at "${path}" is not valid JSON.` })
        return raw
    }

    if (!Array.isArray(parsed)) {
        errors.push({ severity: "error", code: "INVALID_RACING_PLAN_JSON", path, message: `Racing plan at "${path}" must be a JSON array.` })
        return raw
    }

    const startErrorCount = errors.length
    const sanitizedEntries: { raceName: string; date: string; priority: number; turnNumber: number }[] = []

    for (let idx = 0; idx < parsed.length; idx++) {
        const item = parsed[idx]
        const itemPath = `${path}[${idx}]`
        if (!isPlainObject(item)) {
            errors.push({ severity: "error", code: "INVALID_RACING_PLAN_JSON", path: itemPath, message: `Racing plan entry at "${itemPath}" must be an object.` })
            continue
        }
        scanSecretsDeep(item, itemPath, errors)
        if (
            typeof item.raceName !== "string" ||
            item.raceName.trim() === "" ||
            typeof item.date !== "string" ||
            item.date.trim() === "" ||
            typeof item.priority !== "number" ||
            !Number.isFinite(item.priority) ||
            typeof item.turnNumber !== "number" ||
            !Number.isInteger(item.turnNumber)
        ) {
            errors.push({
                severity: "error",
                code: "INVALID_RACING_PLAN_JSON",
                path: itemPath,
                message: `Racing plan entry at "${itemPath}" must have raceName (string), date (string), priority (number), and turnNumber (integer).`,
            })
            continue
        }

        const raceKey = `${item.raceName} (${item.date})`
        if (!Object.hasOwn(catalog.races, raceKey)) {
            errors.push({
                severity: "error",
                code: "UNKNOWN_RACE_IN_PLAN",
                path: itemPath,
                message: `Unknown race "${raceKey}" in racing plan.`,
            })
            continue
        }

        const catalogRace = catalog.races[raceKey]
        if (catalogRace.turnNumber !== item.turnNumber) {
            errors.push({
                severity: "error",
                code: "RACE_TURN_MISMATCH",
                path: itemPath,
                message: `Race "${raceKey}" has turnNumber ${item.turnNumber}, expected ${catalogRace.turnNumber}.`,
            })
            continue
        }

        sanitizedEntries.push({
            raceName: item.raceName,
            date: item.date,
            priority: item.priority,
            turnNumber: item.turnNumber,
        })
    }

    if (errors.length === startErrorCount) {
        return JSON.stringify(sanitizedEntries)
    }

    return raw
}

/**
 * Validates and sanitizes a single custom preset object against the bundled catalogs and scenario caps.
 * Fail-closed: `ok` is true only when `errors.length === 0`.
 */
export function validateCustomPreset(input: unknown, options: ValidatePresetOptions = {}): PresetValidationResult {
    const catalog = options.catalog ?? getDefaultValidationCatalog()
    const now = options.now ?? new Date()
    const nowIso = now.toISOString()
    const errors: ValidationIssue[] = []
    const warnings: ValidationIssue[] = []

    if (!isPlainObject(input)) {
        errors.push({ severity: "error", code: "INVALID_ENVELOPE", path: "", message: "Custom preset must be a JSON object." })
        return { ok: false, sanitized: null, hasExplicitId: false, errors, warnings }
    }

    // Check top-level preset keys for secret patterns
    for (const [k, v] of Object.entries(input)) {
        if (k === "overrides") continue
        if (SECRET_KEY_PATTERN.test(k)) {
            errors.push({ severity: "error", code: "FORBIDDEN_SECRET_KEY", path: k, message: `Key "${k}" matches a restricted secret pattern.` })
        } else if (isPlainObject(v) || Array.isArray(v)) {
            scanSecretsDeep(v, k, errors)
        }
    }

    // schemaVersion
    if (options.requireSchemaVersion) {
        if (input.schemaVersion !== CUSTOM_PRESET_SCHEMA_VERSION) {
            errors.push({
                severity: "error",
                code: "UNSUPPORTED_SCHEMA_VERSION",
                path: "schemaVersion",
                message: `Unsupported schemaVersion "${String(input.schemaVersion)}". Expected ${CUSTOM_PRESET_SCHEMA_VERSION}.`,
            })
        }
    } else if (input.schemaVersion !== undefined && input.schemaVersion !== CUSTOM_PRESET_SCHEMA_VERSION) {
        errors.push({
            severity: "error",
            code: "UNSUPPORTED_SCHEMA_VERSION",
            path: "schemaVersion",
            message: `Unsupported schemaVersion "${String(input.schemaVersion)}". Expected ${CUSTOM_PRESET_SCHEMA_VERSION}.`,
        })
    }

    // id (optional on import; validated if present)
    let hasExplicitId = false
    let resolvedId = ""
    if (input.id !== undefined) {
        if (typeof input.id !== "string" || !CUSTOM_PRESET_ID_REGEX.test(input.id)) {
            errors.push({
                severity: "error",
                code: "INVALID_ID",
                path: "id",
                message: `Invalid preset id "${String(input.id)}". Must match ${CUSTOM_PRESET_ID_REGEX.source}.`,
            })
        } else {
            hasExplicitId = true
            resolvedId = input.id
        }
    } else {
        resolvedId = options.idGenerator ? options.idGenerator() : generateCustomPresetId(now)
    }

    // name
    let cleanName = ""
    if (typeof input.name !== "string") {
        errors.push({ severity: "error", code: "INVALID_NAME", path: "name", message: "Preset name must be a non-empty string." })
    } else {
        cleanName = input.name.trim().replace(/\s+/g, " ")
        if (cleanName.length < 1 || cleanName.length > MAX_PRESET_NAME_LENGTH) {
            errors.push({
                severity: "error",
                code: "INVALID_NAME",
                path: "name",
                message: `Preset name must be between 1 and ${MAX_PRESET_NAME_LENGTH} characters.`,
            })
        } else if (cleanName.toLowerCase().startsWith(CUSTOM_PRESET_KEY_PREFIX)) {
            errors.push({
                severity: "error",
                code: "INVALID_NAME",
                path: "name",
                message: `Preset name cannot start with "${CUSTOM_PRESET_KEY_PREFIX}".`,
            })
        }
    }

    // notes (optional)
    let cleanNotes: string | undefined
    if (input.notes !== undefined) {
        if (typeof input.notes !== "string") {
            errors.push({ severity: "error", code: "INVALID_NOTES", path: "notes", message: "Preset notes must be a string." })
        } else {
            const trimmedNotes = input.notes.trim()
            if (trimmedNotes.length > MAX_PRESET_NOTES_LENGTH) {
                errors.push({
                    severity: "error",
                    code: "INVALID_NOTES",
                    path: "notes",
                    message: `Preset notes cannot exceed ${MAX_PRESET_NOTES_LENGTH} characters.`,
                })
            } else if (trimmedNotes.length > 0) {
                cleanNotes = trimmedNotes
            }
        }
    }

    // timestamps (optional; warn and default to now if malformed)
    const resolveTimestamp = (raw: unknown, field: "createdAt" | "updatedAt"): string => {
        if (raw === undefined) return nowIso
        if (typeof raw === "string" && raw.trim() !== "" && !Number.isNaN(Date.parse(raw))) {
            return raw
        }
        warnings.push({
            severity: "warning",
            code: "INVALID_TIMESTAMP",
            path: field,
            message: `Invalid ${field} timestamp; replaced with current time.`,
        })
        return nowIso
    }
    const createdAt = resolveTimestamp(input.createdAt, "createdAt")
    const updatedAt = resolveTimestamp(input.updatedAt, "updatedAt")

    // scenario
    let canonicalScenario: CareerScenario | null = null
    if (typeof input.scenario !== "string" || input.scenario.trim() === "") {
        errors.push({
            severity: "error",
            code: "UNKNOWN_SCENARIO",
            path: "scenario",
            message: `Scenario is required. Valid career scenarios: ${CAREER_SCENARIOS.join(", ")}.`,
        })
    } else {
        const normalized = normalizeScenarioKey(input.scenario)
        if (!isCareerScenario(normalized)) {
            errors.push({
                severity: "error",
                code: "UNKNOWN_SCENARIO",
                path: "scenario",
                message: `Unknown or unsupported scenario "${input.scenario}". Valid career scenarios: ${CAREER_SCENARIOS.join(", ")}.`,
            })
        } else {
            canonicalScenario = normalized
        }
    }

    // traineeName: empty/omitted means a universal (any-trainee) preset; non-empty values must match
    // character_outfits.json and characters.json directly (never silently dropping non-outfit suffixes).
    let canonicalTraineeName = ""
    if (input.traineeName !== undefined && typeof input.traineeName !== "string") {
        errors.push({
            severity: "error",
            code: "UNKNOWN_TRAINEE",
            path: "traineeName",
            message: "traineeName must be a string naming a known character, or empty for a universal preset.",
        })
    } else if (typeof input.traineeName === "string" && input.traineeName.trim() !== "") {
        const trimmedTrainee = input.traineeName.trim()
        const suffixMatch = trimmedTrainee.match(/^(.*?)\s*\(([^)]*)\)\s*$/)
        const rawBase = suffixMatch ? suffixMatch[1].trim() : trimmedTrainee
        const rawOutfit = suffixMatch ? suffixMatch[2].trim() : undefined

        let outfitRecord: CharacterOutfitRecord | undefined
        if (rawBase) {
            if (Object.hasOwn(catalog.characterOutfits, rawBase)) {
                outfitRecord = catalog.characterOutfits[rawBase]
            } else {
                const sqBase = squashName(rawBase)
                outfitRecord = Object.values(catalog.characterOutfits).find((entry) => squashName(entry.name) === sqBase)
            }
        }

        const existsInCharacters =
            outfitRecord !== undefined &&
            (Object.hasOwn(catalog.characters, rawBase) ||
                Object.hasOwn(catalog.characters, outfitRecord.name) ||
                Object.keys(catalog.characters).some((k) => squashName(k) === squashName(outfitRecord!.name)))

        if (!outfitRecord || !existsInCharacters) {
            errors.push({
                severity: "error",
                code: "UNKNOWN_TRAINEE",
                path: "traineeName",
                message: `Unknown trainee "${trimmedTrainee}". Must match a character in the bundled roster.`,
            })
        } else {
            const canonicalBase = canonicalBaseTraineeName(outfitRecord.name, catalog.builtInPresets)
            if (rawBase !== canonicalBase) {
                warnings.push({
                    severity: "warning",
                    code: "TRAINEE_SPELLING_CANONICALIZED",
                    path: "traineeName",
                    message: `Canonicalized trainee spelling "${rawBase}" to "${canonicalBase}".`,
                })
            }
            if (rawOutfit !== undefined) {
                const exactOutfit = outfitRecord.outfits.find((o) => o.title === rawOutfit)
                if (exactOutfit) {
                    canonicalTraineeName = `${canonicalBase} (${exactOutfit.title})`
                } else {
                    const sqOutfit = squashName(rawOutfit)
                    const squashedOutfit = sqOutfit ? outfitRecord.outfits.find((o) => squashName(o.title) === sqOutfit) : undefined
                    if (squashedOutfit) {
                        canonicalTraineeName = `${canonicalBase} (${squashedOutfit.title})`
                        warnings.push({
                            severity: "warning",
                            code: "OUTFIT_SPELLING_CANONICALIZED",
                            path: "traineeName",
                            message: `Canonicalized outfit spelling "${rawOutfit}" to "${squashedOutfit.title}" for ${canonicalBase}.`,
                        })
                    } else {
                        const validOutfits = outfitRecord.outfits.map((o) => o.title).join(", ")
                        errors.push({
                            severity: "error",
                            code: "UNKNOWN_OUTFIT",
                            path: "traineeName",
                            message: `Unknown outfit "${rawOutfit}" for ${outfitRecord.name}. Valid outfits: ${validOutfits}.`,
                        })
                    }
                }
            } else {
                canonicalTraineeName = canonicalBase
            }
        }
    }

    // Informational warnings (built-in name sharing & avoid advisories)
    if (cleanName && canonicalScenario) {
        const cleanKey = normalizePresetNameKey(cleanName)
        if (catalog.builtInPresets.some((p) => normalizePresetNameKey(p.name) === cleanKey && p.scenario === canonicalScenario)) {
            warnings.push({
                severity: "warning",
                code: "MATCHES_BUILTIN_NAME",
                path: "name",
                message: `Shares the name "${cleanName}" with a built-in ${canonicalScenario} preset. Your custom preset will appear separately under Custom and will not modify the built-in preset.`,
            })
        }
    }
    if (canonicalTraineeName && canonicalScenario) {
        const avoid = avoidAdvisoryFor(canonicalTraineeName, canonicalScenario)
        if (avoid) {
            warnings.push({
                severity: "warning",
                code: "SCENARIO_AVOID_ADVISORY",
                path: "scenario",
                message: avoid.reason,
            })
        }
    }

    // overrides
    const sanitizedOverrides: Record<string, Record<string, unknown>> = {}
    if (!isPlainObject(input.overrides)) {
        errors.push({
            severity: "error",
            code: "INVALID_OVERRIDES_ROOT",
            path: "overrides",
            message: "Preset overrides must be a JSON object.",
        })
    } else {
        const rawOverridesBytes = utf8ByteLength(JSON.stringify(input.overrides))
        if (rawOverridesBytes > MAX_PRESET_OVERRIDES_BYTES) {
            errors.push({
                severity: "error",
                code: "PAYLOAD_TOO_LARGE",
                path: "overrides",
                message: `Preset overrides exceed the ${MAX_PRESET_OVERRIDES_BYTES}-byte limit (${rawOverridesBytes} bytes).`,
            })
        } else {
            for (const [category, rawCatVal] of Object.entries(input.overrides)) {
                const catPath = `overrides.${category}`
                if (!ALLOWED_CATEGORIES.has(category)) {
                    errors.push({
                        severity: "error",
                        code: "FORBIDDEN_CATEGORY",
                        path: catPath,
                        message: `Category "${category}" is not allowed in custom presets.`,
                    })
                    continue
                }
                if (!isPlainObject(rawCatVal)) {
                    errors.push({
                        severity: "error",
                        code: "INVALID_FIELD_TYPE",
                        path: catPath,
                        message: `Category "${catPath}" must be a JSON object.`,
                    })
                    continue
                }

                const cat = category as CustomPresetCategory
                const allowedKeys = ALLOWED_KEYS_BY_CATEGORY[cat]
                const personalSet = PERSONAL_KEY_SETS[cat]
                const runtimeSet = RUNTIME_KEYS_BY_CATEGORY[cat]
                const deprecatedSet = DEPRECATED_KEYS_BY_CATEGORY[cat]
                const catOut: Record<string, unknown> = {}

                for (const [key, val] of Object.entries(rawCatVal)) {
                    if (val === undefined) continue
                    const fieldPath = `${catPath}.${key}`

                    if (BUNDLED_KEY_SET.has(`${cat}.${key}`)) {
                        errors.push({
                            severity: "error",
                            code: "BUNDLED_DATA_FORBIDDEN",
                            path: fieldPath,
                            message: `Bundled reference dataset "${fieldPath}" cannot be included in a custom preset.`,
                        })
                        continue
                    }

                    if (SECRET_KEY_PATTERN.test(key)) {
                        errors.push({
                            severity: "error",
                            code: "FORBIDDEN_SECRET_KEY",
                            path: fieldPath,
                            message: `Key "${fieldPath}" looks like a credential or secret and is not allowed in custom presets.`,
                        })
                        continue
                    }

                    if (personalSet?.has(key)) {
                        warnings.push({
                            severity: "warning",
                            code: "IGNORED_PERSONAL_SETTING",
                            path: fieldPath,
                            message: `Personal device setting "${fieldPath}" was ignored (your own device setting will be preserved).`,
                        })
                        continue
                    }

                    if (USER_GLOBAL_KEYS_BY_CATEGORY[cat]?.has(key)) {
                        const settingLabel = cat === "racing" && key === "alarmClockPolicy" ? "Alarm Clock setting" : "global Skill Settings choice"
                        warnings.push({
                            severity: "warning",
                            code: "IGNORED_USER_GLOBAL_SETTING",
                            path: fieldPath,
                            message: `Player-owned setting "${fieldPath}" was ignored (your own ${settingLabel} will be preserved).`,
                        })
                        continue
                    }

                    if (runtimeSet?.has(key)) {
                        warnings.push({
                            severity: "warning",
                            code: "IGNORED_RUNTIME_FIELD",
                            path: fieldPath,
                            message: `Internal runtime field "${fieldPath}" was ignored.`,
                        })
                        continue
                    }

                    if (deprecatedSet?.has(key)) {
                        warnings.push({
                            severity: "warning",
                            code: "IGNORED_DEPRECATED_KEY",
                            path: fieldPath,
                            message: `Deprecated setting "${fieldPath}" was ignored.`,
                        })
                        continue
                    }

                    if (!allowedKeys.has(key)) {
                        if (cat === "trainingStatTarget") {
                            errors.push({
                                severity: "error",
                                code: "INVALID_STAT_TARGET_KEY",
                                path: fieldPath,
                                message: `Unknown stat target key "${key}" in overrides.trainingStatTarget.`,
                            })
                        } else {
                            errors.push({
                                severity: "error",
                                code: "UNKNOWN_OVERRIDE_KEY",
                                path: fieldPath,
                                message: `Unrecognized setting key "${fieldPath}".`,
                            })
                        }
                        continue
                    }

                    // Category-specific & domain validations
                    if (cat === "general") {
                        if (!validateFieldTypeAgainstDefault(cat, key, val, fieldPath, errors)) continue
                        if (key === "scenario") {
                            const normalizedInner = normalizeScenarioKey(val as string)
                            if (canonicalScenario && normalizedInner !== canonicalScenario) {
                                errors.push({
                                    severity: "error",
                                    code: "SCENARIO_MISMATCH",
                                    path: fieldPath,
                                    message: `overrides.general.scenario ("${val}") does not match top-level scenario ("${canonicalScenario}").`,
                                })
                                continue
                            }
                            catOut[key] = normalizedInner
                        } else if (key === "enablePopupCheck") {
                            if (val === true) {
                                warnings.push({
                                    severity: "warning",
                                    code: "POPUP_CHECK_ENABLED",
                                    path: fieldPath,
                                    message: `enablePopupCheck is enabled; unexpected popups will stop unattended runs.`,
                                })
                            }
                            catOut[key] = val
                        } else if (key === "recreationTotalOutings") {
                            const num = val as number
                            if (!Number.isInteger(num)) {
                                errors.push({
                                    severity: "error",
                                    code: "INVALID_FIELD_TYPE",
                                    path: fieldPath,
                                    message: `recreationTotalOutings must be an integer between 1 and 10.`,
                                })
                                continue
                            }
                            if (num < 1 || num > 10) {
                                errors.push({
                                    severity: "error",
                                    code: "INVALID_ENUM_VALUE",
                                    path: fieldPath,
                                    message: `recreationTotalOutings (${num}) must be between 1 and 10.`,
                                })
                                continue
                            }
                            catOut[key] = num
                        } else {
                            catOut[key] = cloneJson(val)
                        }
                        continue
                    }

                    if (cat === "training") {
                        if (!validateFieldTypeAgainstDefault(cat, key, val, fieldPath, errors)) continue
                        if (key === "statPrioritization") {
                            const arr = val as string[]
                            const unique = new Set(arr)
                            if (arr.length !== CANONICAL_STATS.length || unique.size !== CANONICAL_STATS.length || !arr.every((s) => CANONICAL_STATS_SET.has(s))) {
                                errors.push({
                                    severity: "error",
                                    code: "INVALID_STAT_PRIORITIZATION",
                                    path: fieldPath,
                                    message: `statPrioritization must contain all 5 stats (${CANONICAL_STATS.join(", ")}) exactly once.`,
                                })
                                continue
                            }
                            catOut[key] = [...arr]
                        } else if (key === "trainingBlacklist" || key === "focusOnSparkStatTarget") {
                            const arr = val as string[]
                            const unique = new Set(arr)
                            if (unique.size !== arr.length || !arr.every((s) => CANONICAL_STATS_SET.has(s))) {
                                errors.push({
                                    severity: "error",
                                    code: "INVALID_ENUM_VALUE",
                                    path: fieldPath,
                                    message: `${key} must contain unique stat names from: ${CANONICAL_STATS.join(", ")}.`,
                                })
                                continue
                            }
                            catOut[key] = [...arr]
                        } else if (key === "moodFloor") {
                            const matched = MOOD_FLOORS.find((f) => f.toLowerCase() === (val as string).trim().toLowerCase())
                            if (!matched) {
                                errors.push({
                                    severity: "error",
                                    code: "INVALID_ENUM_VALUE",
                                    path: fieldPath,
                                    message: `Invalid moodFloor "${val}". Valid values: ${MOOD_FLOORS.join(", ")}.`,
                                })
                                continue
                            }
                            catOut[key] = matched
                        } else if (key === "preferredDistanceOverride") {
                            if (!VALID_PREFERRED_DISTANCES.has(val as string)) {
                                errors.push({
                                    severity: "error",
                                    code: "INVALID_ENUM_VALUE",
                                    path: fieldPath,
                                    message: `Invalid preferredDistanceOverride "${val}". Valid values: ${[...VALID_PREFERRED_DISTANCES].join(", ")}.`,
                                })
                                continue
                            }
                            catOut[key] = val
                        } else if (key === "maximumFailureChance" || key === "riskyTrainingMaxFailureChance") {
                            const num = val as number
                            if (num < 0 || num > 100) {
                                errors.push({
                                    severity: "error",
                                    code: "INVALID_ENUM_VALUE",
                                    path: fieldPath,
                                    message: `${key} (${num}) must be between 0 and 100.`,
                                })
                                continue
                            }
                            catOut[key] = num
                        } else if (key === "deckValidationMinAptitude") {
                            if (!VALID_APTITUDES.has(val as string)) {
                                errors.push({
                                    severity: "error",
                                    code: "INVALID_ENUM_VALUE",
                                    path: fieldPath,
                                    message: `Invalid deckValidationMinAptitude "${val}". Valid values: ${[...VALID_APTITUDES].join(", ")}.`,
                                })
                                continue
                            }
                            catOut[key] = val
                        } else {
                            catOut[key] = cloneJson(val)
                        }
                        continue
                    }

                    if (cat === "trainingStatTarget") {
                        if (typeof val !== "number" || !Number.isInteger(val)) {
                            errors.push({
                                severity: "error",
                                code: "INVALID_FIELD_TYPE",
                                path: fieldPath,
                                message: `Stat target "${key}" must be an integer.`,
                            })
                            continue
                        }
                        if (val < MIN_STAT_TARGET || val > HARD_MAX_STAT_TARGET) {
                            errors.push({
                                severity: "error",
                                code: "STAT_TARGET_OUT_OF_RANGE",
                                path: fieldPath,
                                message: `${key} (${val}) must be between ${MIN_STAT_TARGET} and ${HARD_MAX_STAT_TARGET}.`,
                            })
                            continue
                        }
                        const statKey = extractStatFromTargetKey(key)
                        if (canonicalScenario && statKey) {
                            const baseCap = SCENARIO_STAT_CAPS[canonicalScenario][statKey]
                            const maxReachable = Math.min(HARD_MAX_STAT_TARGET, baseCap + SPARK_CAP_HEADROOM)
                            if (val > maxReachable) {
                                errors.push({
                                    severity: "error",
                                    code: "STAT_TARGET_EXCEEDS_CAP",
                                    path: fieldPath,
                                    message: `${key} (${val}) exceeds ${canonicalScenario} max reachable ${statKey} cap (${maxReachable}; base ${baseCap} + ${SPARK_CAP_HEADROOM} spark headroom).`,
                                })
                                continue
                            }
                            if (val > baseCap) {
                                warnings.push({
                                    severity: "warning",
                                    code: "STAT_TARGET_ABOVE_BASE_CAP",
                                    path: fieldPath,
                                    message: `${key} (${val}) exceeds ${canonicalScenario} base ${statKey} cap (${baseCap}) and requires blue-spark cap raises (up to ${maxReachable}).`,
                                })
                            }
                        }
                        catOut[key] = val
                        continue
                    }

                    if (cat === "racing") {
                        if (!validateFieldTypeAgainstDefault(cat, key, val, fieldPath, errors)) continue
                        if (key === "preferredTerrain") {
                            if (!VALID_PREFERRED_TERRAINS.has(val as string)) {
                                errors.push({
                                    severity: "error",
                                    code: "INVALID_ENUM_VALUE",
                                    path: fieldPath,
                                    message: `Invalid preferredTerrain "${val}". Valid values: ${[...VALID_PREFERRED_TERRAINS].join(", ")}.`,
                                })
                                continue
                            }
                            catOut[key] = val
                        } else if (key === "racingPlan") {
                            catOut[key] = validateRacingPlanString(val as string, fieldPath, catalog, errors)
                        } else {
                            catOut[key] = cloneJson(val)
                        }
                        continue
                    }

                    if (cat === "skills") {
                        if (key === "plans") {
                            const validatedPlans = validateSkillPlans(val, fieldPath, catalog, errors, warnings)
                            if (Object.keys(validatedPlans).length > 0) {
                                catOut[key] = validatedPlans
                            }
                            continue
                        }
                        if (!validateFieldTypeAgainstDefault(cat, key, val, fieldPath, errors)) continue
                        const courseKey = COURSE_KEYS.find((field) => field === key)
                        if (courseKey && presetCourseOf({ skills: rawCatVal })[courseKey] !== val) {
                            errors.push({
                                severity: "error",
                                code: "INVALID_ENUM_VALUE",
                                path: fieldPath,
                                message: `Invalid ${key}: ${val}.`,
                            })
                            continue
                        }
                        if (key === "skillSpendObjective") {
                            if (!SKILL_SPEND_OBJECTIVES.includes(val as any)) {
                                errors.push({
                                    severity: "error",
                                    code: "INVALID_ENUM_VALUE",
                                    path: fieldPath,
                                    message: `Invalid skillSpendObjective "${val}". Valid values: ${SKILL_SPEND_OBJECTIVES.join(", ")}.`,
                                })
                                continue
                            }
                            catOut[key] = val
                        } else if (key === "preferredRunningStyle") {
                            if (!VALID_RUNNING_STYLES.has(val as string)) {
                                errors.push({
                                    severity: "error",
                                    code: "INVALID_ENUM_VALUE",
                                    path: fieldPath,
                                    message: `Invalid preferredRunningStyle "${val}". Valid values: ${[...VALID_RUNNING_STYLES].join(", ")}.`,
                                })
                                continue
                            }
                            catOut[key] = val
                        } else if (key === "preferredTrackDistance") {
                            if (!VALID_TRACK_DISTANCES.has(val as string)) {
                                errors.push({
                                    severity: "error",
                                    code: "INVALID_ENUM_VALUE",
                                    path: fieldPath,
                                    message: `Invalid preferredTrackDistance "${val}". Valid values: ${[...VALID_TRACK_DISTANCES].join(", ")}.`,
                                })
                                continue
                            }
                            catOut[key] = val
                        } else if (key === "preferredTrackSurface") {
                            if (!VALID_TRACK_SURFACES.has(val as string)) {
                                errors.push({
                                    severity: "error",
                                    code: "INVALID_ENUM_VALUE",
                                    path: fieldPath,
                                    message: `Invalid preferredTrackSurface "${val}". Valid values: ${[...VALID_TRACK_SURFACES].join(", ")}.`,
                                })
                                continue
                            }
                            catOut[key] = val
                        } else {
                            catOut[key] = cloneJson(val)
                        }
                        continue
                    }

                    if (cat === "trainingEvent") {
                        if (key === "enablePrioritizeEnergyOptions") {
                            if (!validateFieldTypeAgainstDefault(cat, key, val, fieldPath, errors)) continue
                            catOut[key] = val
                        } else if (key === "specialEventOverrides") {
                            catOut[key] = validateSpecialEventOverrides(val, fieldPath, errors)
                        } else if (key === "characterEventOverrides") {
                            catOut[key] = validateEventOverridesMap(val, catalog.characters, fieldPath, { suggestEntitySquash: true }, errors, warnings)
                        } else if (key === "supportEventOverrides") {
                            catOut[key] = validateEventOverridesMap(val, catalog.supports, fieldPath, { allowSupportRenames: true }, errors, warnings)
                        } else if (key === "scenarioEventOverrides") {
                            catOut[key] = validateEventOverridesMap(val, catalog.scenarios, fieldPath, {}, errors, warnings)
                        }
                        continue
                    }

                    if (cat === "scenarioOverrides") {
                        if (!validateFieldTypeAgainstDefault(cat, key, val, fieldPath, errors)) continue
                        if (key === "grandConcertQuickMode") {
                            if (!VALID_GRAND_CONCERT_QUICK_MODES.has(val as string)) {
                                errors.push({
                                    severity: "error",
                                    code: "INVALID_ENUM_VALUE",
                                    path: fieldPath,
                                    message: `Invalid grandConcertQuickMode "${val}". Valid values: ${[...VALID_GRAND_CONCERT_QUICK_MODES].join(", ")}.`,
                                })
                                continue
                            }
                            catOut[key] = val
                        } else {
                            catOut[key] = cloneJson(val)
                        }
                        continue
                    }
                }

                if (Object.keys(catOut).length > 0) {
                    sanitizedOverrides[cat] = catOut
                }
            }
        }
    }

    if (errors.length > 0 || !canonicalScenario || !cleanName) {
        return { ok: false, sanitized: null, hasExplicitId, errors, warnings }
    }

    const sanitized: CustomPreset = {
        id: resolvedId,
        schemaVersion: CUSTOM_PRESET_SCHEMA_VERSION,
        name: cleanName,
        traineeName: canonicalTraineeName,
        scenario: canonicalScenario,
        ...(cleanNotes !== undefined ? { notes: cleanNotes } : {}),
        overrides: sanitizedOverrides as CustomPresetOverrides,
        createdAt,
        updatedAt,
    }

    return { ok: true, sanitized, hasExplicitId, errors, warnings }
}

// ============================================================================
// Diff & Conflict Planner
// ============================================================================

/** Computes human-readable field-level diffs between two custom preset override objects. */
export function computeOverridesDiff(existingOverrides: CustomPresetOverrides, incomingOverrides: CustomPresetOverrides): OverrideDiffItem[] {
    const diffs: OverrideDiffItem[] = []
    const categories = new Set([...Object.keys(existingOverrides ?? {}), ...Object.keys(incomingOverrides ?? {})])

    for (const category of [...categories].sort()) {
        const oldCat = (existingOverrides as Record<string, Record<string, unknown>>)?.[category] ?? {}
        const newCat = (incomingOverrides as Record<string, Record<string, unknown>>)?.[category] ?? {}
        const keys = new Set([...Object.keys(oldCat), ...Object.keys(newCat)])
        for (const key of [...keys].sort()) {
            const oldVal = oldCat[key]
            const newVal = newCat[key]
            if (!deepEqual(oldVal, newVal)) {
                const { oldText, newText } = formatChange(oldVal, newVal)
                diffs.push({
                    path: `${category}.${key}`,
                    oldValue: oldVal,
                    newValue: newVal,
                    oldText,
                    newText,
                })
            }
        }
    }

    return diffs
}

/** Computes conflict diff items covering preset metadata (`name`, `traineeName`, `scenario`, `notes`) and `overrides`. */
export function computePresetConflictDiff(existing: CustomPreset, incoming: CustomPreset): OverrideDiffItem[] {
    const diffs: OverrideDiffItem[] = []
    if (existing.name !== incoming.name) {
        diffs.push({
            path: "name",
            oldValue: existing.name,
            newValue: incoming.name,
            oldText: existing.name,
            newText: incoming.name,
        })
    }
    if (existing.traineeName !== incoming.traineeName) {
        diffs.push({
            path: "traineeName",
            oldValue: existing.traineeName,
            newValue: incoming.traineeName,
            oldText: existing.traineeName || "Any Trainee (Universal)",
            newText: incoming.traineeName || "Any Trainee (Universal)",
        })
    }
    if (existing.scenario !== incoming.scenario) {
        diffs.push({
            path: "scenario",
            oldValue: existing.scenario,
            newValue: incoming.scenario,
            oldText: existing.scenario,
            newText: incoming.scenario,
        })
    }
    const oldNotes = existing.notes ?? ""
    const newNotes = incoming.notes ?? ""
    if (oldNotes !== newNotes) {
        diffs.push({
            path: "notes",
            oldValue: oldNotes,
            newValue: newNotes,
            oldText: existing.notes || "(none)",
            newText: incoming.notes || "(none)",
        })
    }
    diffs.push(...computeOverridesDiff(existing.overrides, incoming.overrides))
    return diffs
}

/** Computes a collision-free `"<base> (N)"` rename capped at `MAX_PRESET_NAME_LENGTH`. */
export function suggestUniquePresetName(baseName: string, scenario: string, occupiedNameKeys: ReadonlySet<string>): string {
    const clean = baseName.trim().replace(/\s+/g, " ")
    for (let n = 2; n < 10000; n++) {
        const suffix = ` (${n})`
        const maxBase = Math.max(1, MAX_PRESET_NAME_LENGTH - suffix.length)
        const candidate = `${clean.slice(0, maxBase).trimEnd()}${suffix}`
        const compositeKey = `${normalizePresetNameKey(candidate)}|${scenario}`
        if (!occupiedNameKeys.has(compositeKey)) {
            return candidate
        }
    }
    return `${clean.slice(0, Math.max(1, MAX_PRESET_NAME_LENGTH - 12))} (${Date.now().toString(36)})`
}

export interface ParseImportOptions {
    catalog?: ValidationCatalog
    now?: Date
    idGenerator?: () => string
}

/**
 * Parses and validates a raw JSON string containing a single custom preset envelope,
 * a multi-preset bundle envelope, or a bare schemaVersion: 1 preset object.
 */
export function parseAndValidateCustomPresetImport(rawJson: string, existingPresets: readonly CustomPreset[] = [], options: ParseImportOptions = {}): CustomPresetImportPlan {
    const globalErrors: ValidationIssue[] = []

    if (typeof rawJson !== "string") {
        globalErrors.push({ severity: "error", code: "INVALID_JSON", path: "", message: "Import payload must be a JSON string." })
        return { ok: false, fileKind: "unknown", globalErrors, entries: [] }
    }

    const byteSize = utf8ByteLength(rawJson)
    if (byteSize > MAX_IMPORT_FILE_BYTES) {
        globalErrors.push({
            severity: "error",
            code: "PAYLOAD_TOO_LARGE",
            path: "",
            message: `File is too large (${byteSize} bytes). Maximum custom preset import size is ${MAX_IMPORT_FILE_BYTES} bytes (2 MB).`,
        })
        return { ok: false, fileKind: "unknown", globalErrors, entries: [] }
    }

    let parsed: unknown
    try {
        parsed = JSON.parse(rawJson)
    } catch {
        globalErrors.push({
            severity: "error",
            code: "INVALID_JSON",
            path: "",
            message: "File could not be parsed as valid JSON.",
        })
        return { ok: false, fileKind: "unknown", globalErrors, entries: [] }
    }

    if (!isPlainObject(parsed)) {
        globalErrors.push({
            severity: "error",
            code: "INVALID_ENVELOPE",
            path: "",
            message: "Custom preset file must contain a JSON object.",
        })
        return { ok: false, fileKind: "unknown", globalErrors, entries: [] }
    }

    // Detect misrouted full settings export before envelope/schemaVersion checks
    if (
        isPlainObject(parsed) &&
        parsed.kind === undefined &&
        !isPlainObject(parsed.overrides) &&
        isPlainObject(parsed.general) &&
        (isPlainObject(parsed.training) ||
            isPlainObject(parsed.racing) ||
            isPlainObject(parsed.skills) ||
            isPlainObject(parsed.runQueue) ||
            isPlainObject(parsed.discord) ||
            isPlainObject(parsed.debug) ||
            isPlainObject(parsed.trainingEvent) ||
            isPlainObject(parsed.scenarioOverrides))
    ) {
        globalErrors.push({
            severity: "error",
            code: "SETTINGS_EXPORT_MISROUTED",
            path: "",
            message: "This file is a full settings export, not a custom preset file. Import it under Settings > Import Settings.",
        })
        return { ok: false, fileKind: "unknown", globalErrors, entries: [] }
    }

    let fileKind: CustomPresetImportPlan["fileKind"] = "unknown"
    let bundleName: string | undefined
    let rawPresets: unknown[] = []
    let requirePresetSchemaVersion = false

    if (parsed.kind === CUSTOM_PRESET_SINGLE_KIND) {
        fileKind = "single"
        if (parsed.schemaVersion !== CUSTOM_PRESET_SCHEMA_VERSION) {
            globalErrors.push({
                severity: "error",
                code: "UNSUPPORTED_SCHEMA_VERSION",
                path: "schemaVersion",
                message: `Unsupported schemaVersion "${String(parsed.schemaVersion)}". Expected ${CUSTOM_PRESET_SCHEMA_VERSION}.`,
            })
            return { ok: false, fileKind, globalErrors, entries: [] }
        }
        if (!isPlainObject(parsed.preset)) {
            globalErrors.push({
                severity: "error",
                code: "INVALID_ENVELOPE",
                path: "preset",
                message: `Single custom preset envelope must contain a "preset" object.`,
            })
            return { ok: false, fileKind, globalErrors, entries: [] }
        }
        rawPresets = [parsed.preset]
    } else if (parsed.kind === CUSTOM_PRESET_BUNDLE_KIND) {
        fileKind = "bundle"
        if (parsed.schemaVersion !== CUSTOM_PRESET_SCHEMA_VERSION) {
            globalErrors.push({
                severity: "error",
                code: "UNSUPPORTED_SCHEMA_VERSION",
                path: "schemaVersion",
                message: `Unsupported schemaVersion "${String(parsed.schemaVersion)}". Expected ${CUSTOM_PRESET_SCHEMA_VERSION}.`,
            })
            return { ok: false, fileKind, globalErrors, entries: [] }
        }
        if (typeof parsed.bundleName === "string" && parsed.bundleName.trim()) {
            bundleName = parsed.bundleName.trim()
        }
        if (!Array.isArray(parsed.presets)) {
            globalErrors.push({
                severity: "error",
                code: "INVALID_ENVELOPE",
                path: "presets",
                message: `Bundle envelope must contain a "presets" array.`,
            })
            return { ok: false, fileKind, bundleName, globalErrors, entries: [] }
        }
        if (parsed.presets.length === 0) {
            globalErrors.push({
                severity: "error",
                code: "EMPTY_BUNDLE",
                path: "presets",
                message: "Preset bundle does not contain any presets.",
            })
            return { ok: false, fileKind, bundleName, globalErrors, entries: [] }
        }
        if (parsed.presets.length > MAX_BUNDLE_PRESETS) {
            globalErrors.push({
                severity: "error",
                code: "BUNDLE_LIMIT_EXCEEDED",
                path: "presets",
                message: `Bundle contains ${parsed.presets.length} presets; maximum allowed per import is ${MAX_BUNDLE_PRESETS}.`,
            })
            return { ok: false, fileKind, bundleName, globalErrors, entries: [] }
        }
        rawPresets = parsed.presets
    } else if (parsed.kind === undefined) {
        fileKind = "bare"
        if (parsed.schemaVersion !== CUSTOM_PRESET_SCHEMA_VERSION) {
            globalErrors.push({
                severity: "error",
                code: "UNSUPPORTED_SCHEMA_VERSION",
                path: "schemaVersion",
                message: `Unsupported or missing schemaVersion "${String(parsed.schemaVersion)}". Expected ${CUSTOM_PRESET_SCHEMA_VERSION}.`,
            })
            return { ok: false, fileKind, globalErrors, entries: [] }
        }
        if (!("name" in parsed) || !("scenario" in parsed) || !("overrides" in parsed)) {
            globalErrors.push({
                severity: "error",
                code: "INVALID_ENVELOPE",
                path: "",
                message: `Custom preset file must include "kind" or all bare preset fields (schemaVersion, name, scenario, overrides).`,
            })
            return { ok: false, fileKind, globalErrors, entries: [] }
        }
        requirePresetSchemaVersion = true
        rawPresets = [parsed]
    } else {
        globalErrors.push({
            severity: "error",
            code: "INVALID_ENVELOPE",
            path: "kind",
            message: `Unrecognized custom preset file kind "${String(parsed.kind)}".`,
        })
        return { ok: false, fileKind: "unknown", globalErrors, entries: [] }
    }

    // Check top-level envelope keys for secret patterns (excluding preset/presets which are validated per-entry)
    for (const [k, v] of Object.entries(parsed)) {
        if (k === "preset" || k === "presets" || fileKind === "bare") continue
        if (SECRET_KEY_PATTERN.test(k)) {
            globalErrors.push({
                severity: "error",
                code: "FORBIDDEN_SECRET_KEY",
                path: k,
                message: `Key "${k}" matches a restricted secret pattern.`,
            })
        } else if (isPlainObject(v) || Array.isArray(v)) {
            scanSecretsDeep(v, k, globalErrors)
        }
    }

    const existingById = new Map<string, CustomPreset>()
    const existingByNameScenario = new Map<string, CustomPreset>()
    const occupiedNameKeys = new Set<string>()
    for (const existing of existingPresets) {
        existingById.set(existing.id, existing)
        const nk = `${normalizePresetNameKey(existing.name)}|${existing.scenario}`
        existingByNameScenario.set(nk, existing)
        occupiedNameKeys.add(nk)
    }

    const seenInBundleNameScenario = new Set<string>()
    const seenInBundleExplicitIds = new Set<string>()
    const bundleNameKeyCounts = new Map<string, number>()

    interface PreValidatedEntry {
        index: number
        rawName: string
        validation: PresetValidationResult
        entryErrors: ValidationIssue[]
        entryWarnings: ValidationIssue[]
        bundleNameKey: string | null
    }

    // Pass 1: validate every entry, check intra-bundle duplicates, and reserve every valid entry's name key
    // before computing any suggestedRename so a rename cannot steal a sibling's name in the same bundle.
    const preValidated: PreValidatedEntry[] = []
    for (let index = 0; index < rawPresets.length; index++) {
        const rawEntry = rawPresets[index]
        const rawName = isPlainObject(rawEntry) && typeof rawEntry.name === "string" ? rawEntry.name.trim().replace(/\s+/g, " ") : `Preset #${index + 1}`

        const validation = validateCustomPreset(rawEntry, {
            catalog: options.catalog,
            now: options.now,
            idGenerator: options.idGenerator,
            requireSchemaVersion: requirePresetSchemaVersion,
        })

        const entryErrors = [...validation.errors]
        const entryWarnings = [...validation.warnings]
        let bundleNameKey: string | null = null

        if (validation.sanitized) {
            const sanitized = validation.sanitized
            bundleNameKey = `${normalizePresetNameKey(sanitized.name)}|${sanitized.scenario}`
            bundleNameKeyCounts.set(bundleNameKey, (bundleNameKeyCounts.get(bundleNameKey) ?? 0) + 1)
            if (seenInBundleNameScenario.has(bundleNameKey)) {
                entryErrors.push({
                    severity: "error",
                    code: "DUPLICATE_IN_BUNDLE",
                    path: "name",
                    message: `Duplicate preset "${sanitized.name}" (${sanitized.scenario}) within the same import bundle.`,
                })
            } else {
                seenInBundleNameScenario.add(bundleNameKey)
            }

            if (validation.hasExplicitId) {
                if (seenInBundleExplicitIds.has(sanitized.id)) {
                    entryErrors.push({
                        severity: "error",
                        code: "DUPLICATE_IN_BUNDLE",
                        path: "id",
                        message: `Duplicate preset ID "${sanitized.id}" within the same import bundle.`,
                    })
                } else {
                    seenInBundleExplicitIds.add(sanitized.id)
                }
            }

            occupiedNameKeys.add(bundleNameKey)
        }

        preValidated.push({ index, rawName, validation, entryErrors, entryWarnings, bundleNameKey })
    }

    // Pass 2: detect conflicts against existing presets and compute collision-free suggested renames.
    const claimedRenamedKeys = new Set<string>()
    const entries: ImportPlanEntry[] = []
    for (const item of preValidated) {
        const { index, rawName, validation, entryErrors, entryWarnings, bundleNameKey } = item
        let conflict: ImportConflict | null = null

        if (validation.sanitized && bundleNameKey !== null) {
            const sanitized = validation.sanitized
            const byIdMatch = validation.hasExplicitId ? existingById.get(sanitized.id) : undefined
            const byNameMatch = existingByNameScenario.get(bundleNameKey)

            if (byIdMatch || byNameMatch) {
                let conflictKind: ConflictKind
                let existingMatch: CustomPreset
                if (byIdMatch && byNameMatch && byIdMatch.id === byNameMatch.id) {
                    conflictKind = "same_id_and_name"
                    existingMatch = byIdMatch
                } else if (byIdMatch) {
                    conflictKind = "same_id"
                    existingMatch = byIdMatch
                } else {
                    conflictKind = "same_name_and_scenario"
                    existingMatch = byNameMatch!
                }

                let suggestedRename: string
                if (
                    conflictKind === "same_id" &&
                    !existingByNameScenario.has(bundleNameKey) &&
                    (bundleNameKeyCounts.get(bundleNameKey) ?? 0) <= 1 &&
                    !claimedRenamedKeys.has(bundleNameKey)
                ) {
                    suggestedRename = sanitized.name
                    claimedRenamedKeys.add(bundleNameKey)
                } else {
                    suggestedRename = suggestUniquePresetName(sanitized.name, sanitized.scenario, occupiedNameKeys)
                    occupiedNameKeys.add(`${normalizePresetNameKey(suggestedRename)}|${sanitized.scenario}`)
                }

                conflict = {
                    conflictKind,
                    existing: existingMatch,
                    suggestedRename,
                    diff: computePresetConflictDiff(existingMatch, sanitized),
                }
            }
        }

        const entryValid = entryErrors.length === 0 && validation.sanitized !== null
        entries.push({
            index,
            rawName,
            sanitized: entryValid ? validation.sanitized : null,
            hasExplicitId: validation.hasExplicitId,
            errors: entryErrors,
            warnings: entryWarnings,
            conflict,
            defaultResolution: conflict ? "skip" : "insert",
        })
    }

    const ok = globalErrors.length === 0 && entries.length > 0 && entries.every((e) => e.errors.length === 0 && e.sanitized !== null)
    return { ok, fileKind, bundleName, globalErrors, entries }
}

export interface ResolveCommitOptions {
    now?: Date
    idGenerator?: () => string
}

/**
 * Resolves a validated `CustomPresetImportPlan` + user conflict choices into an atomic DB commit plan.
 * Fails closed on invalid plan, ID/name cross-collisions, or store capacity overflow (> 500 presets).
 */
export function resolveImportCommitPlan(
    plan: CustomPresetImportPlan,
    existingPresets: readonly CustomPreset[],
    resolutions: Record<number, ImportResolution> = {},
    options: ResolveCommitOptions = {}
): ImportCommitPlan {
    const errors: ValidationIssue[] = []
    if (!plan.ok) {
        errors.push(...plan.globalErrors, ...plan.entries.flatMap((e) => e.errors))
        return { ok: false, toInsert: [], toUpdate: [], skipped: 0, errors }
    }

    const now = options.now ?? new Date()
    const nowIso = now.toISOString()

    const existingById = new Map<string, CustomPreset>()
    const occupiedIds = new Set<string>()
    // Map "nameKey|scenario" -> owning preset ID (tracks final post-commit ownership)
    const nameOwner = new Map<string, string>()

    for (const existing of existingPresets) {
        existingById.set(existing.id, existing)
        occupiedIds.add(existing.id)
        nameOwner.set(`${normalizePresetNameKey(existing.name)}|${existing.scenario}`, existing.id)
    }

    let fallbackCounter = 0
    const nextFreshId = (): string => {
        for (let attempt = 0; attempt < 32; attempt++) {
            const candidate = options.idGenerator ? options.idGenerator() : generateCustomPresetId(now)
            if (CUSTOM_PRESET_ID_REGEX.test(candidate) && !occupiedIds.has(candidate)) {
                occupiedIds.add(candidate)
                return candidate
            }
        }
        const ts = Math.max(0, Math.floor(now.getTime())).toString(36)
        while (true) {
            const candidate = generateCustomPresetId(now)
            if (CUSTOM_PRESET_ID_REGEX.test(candidate) && !occupiedIds.has(candidate)) {
                occupiedIds.add(candidate)
                return candidate
            }
            fallbackCounter += 1
            const suffix = `_${fallbackCounter}`
            const prefix = `cp_${ts}`
            const fallback = `${prefix.slice(0, Math.max(3, 64 - suffix.length))}${suffix}`
            if (CUSTOM_PRESET_ID_REGEX.test(fallback) && !occupiedIds.has(fallback)) {
                occupiedIds.add(fallback)
                return fallback
            }
        }
    }

    const toInsert: CustomPreset[] = []
    const toUpdate: CustomPreset[] = []
    const overwrittenTargetIds = new Set<string>()
    let skipped = 0

    // Process skip, overwrite, and insert before rename so renames never collide with sibling inserts or overwrites.
    const renameEntries: ImportPlanEntry[] = []

    for (const entry of plan.entries) {
        const sanitized = entry.sanitized!
        const resolution: ImportResolution = resolutions[entry.index] ?? entry.defaultResolution

        if (resolution === "skip") {
            skipped += 1
            continue
        }

        if (resolution === "rename") {
            renameEntries.push(entry)
            continue
        }

        if (resolution === "overwrite") {
            if (!entry.conflict) {
                // Defensive: treat overwrite without conflict as insert
                const id = entry.hasExplicitId && !occupiedIds.has(sanitized.id) ? sanitized.id : nextFreshId()
                occupiedIds.add(id)
                const composite = `${normalizePresetNameKey(sanitized.name)}|${sanitized.scenario}`
                if (nameOwner.has(composite)) {
                    errors.push({
                        severity: "error",
                        code: "CONFLICT_COLLISION",
                        path: `entries[${entry.index}].name`,
                        message: `Cannot insert "${sanitized.name}" (${sanitized.scenario}) because another preset already owns that name.`,
                    })
                    continue
                }
                nameOwner.set(composite, id)
                toInsert.push({ ...sanitized, id, createdAt: nowIso, updatedAt: nowIso })
                continue
            }

            const target = entry.conflict.existing
            if (!existingById.has(target.id)) {
                errors.push({
                    severity: "error",
                    code: "OVERWRITE_TARGET_MISSING",
                    path: `entries[${entry.index}].id`,
                    message: `Cannot overwrite "${target.name}" (${target.scenario}) because it no longer exists. Re-open the import to review.`,
                })
                continue
            }
            if (overwrittenTargetIds.has(target.id)) {
                errors.push({
                    severity: "error",
                    code: "CONFLICT_COLLISION",
                    path: `entries[${entry.index}].id`,
                    message: `Cannot overwrite "${target.name}" more than once in the same import batch.`,
                })
                continue
            }
            const oldComposite = `${normalizePresetNameKey(target.name)}|${target.scenario}`
            const newComposite = `${normalizePresetNameKey(sanitized.name)}|${sanitized.scenario}`
            const currentOwner = nameOwner.get(newComposite)

            if (currentOwner !== undefined && currentOwner !== target.id) {
                errors.push({
                    severity: "error",
                    code: "CONFLICT_COLLISION",
                    path: `entries[${entry.index}].name`,
                    message: `Overwriting "${target.name}" with "${sanitized.name}" (${sanitized.scenario}) collides with another existing custom preset.`,
                })
                continue
            }

            if (nameOwner.get(oldComposite) === target.id) {
                nameOwner.delete(oldComposite)
            }
            nameOwner.set(newComposite, target.id)

            overwrittenTargetIds.add(target.id)

            toUpdate.push({
                ...sanitized,
                id: target.id,
                createdAt: target.createdAt,
                updatedAt: nowIso,
            })
            continue
        }

        // "insert"
        const composite = `${normalizePresetNameKey(sanitized.name)}|${sanitized.scenario}`
        if (nameOwner.has(composite)) {
            errors.push({
                severity: "error",
                code: "CONFLICT_COLLISION",
                path: `entries[${entry.index}].name`,
                message: `A custom preset named "${sanitized.name}" for ${sanitized.scenario} already exists.`,
            })
            continue
        }
        const id = entry.hasExplicitId && !occupiedIds.has(sanitized.id) ? sanitized.id : nextFreshId()
        occupiedIds.add(id)
        nameOwner.set(composite, id)
        toInsert.push({
            ...sanitized,
            id,
            createdAt: sanitized.createdAt || nowIso,
            updatedAt: sanitized.updatedAt || nowIso,
        })
    }

    for (const entry of renameEntries) {
        const sanitized = entry.sanitized!
        const occupiedNames = new Set(nameOwner.keys())
        const preferred = entry.conflict?.conflictKind === "same_id" ? entry.conflict.suggestedRename : undefined
        const preferredKey = preferred ? `${normalizePresetNameKey(preferred)}|${sanitized.scenario}` : null
        const renamed = preferred && preferredKey && !nameOwner.has(preferredKey) ? preferred : suggestUniquePresetName(sanitized.name, sanitized.scenario, occupiedNames)
        const freshId = nextFreshId()
        nameOwner.set(`${normalizePresetNameKey(renamed)}|${sanitized.scenario}`, freshId)
        toInsert.push({
            ...sanitized,
            id: freshId,
            name: renamed,
            createdAt: nowIso,
            updatedAt: nowIso,
        })
    }

    if (existingPresets.length + toInsert.length > MAX_TOTAL_CUSTOM_PRESETS) {
        errors.push({
            severity: "error",
            code: "STORE_LIMIT_EXCEEDED",
            path: "",
            message: `Importing ${toInsert.length} new preset(s) would exceed the maximum limit of ${MAX_TOTAL_CUSTOM_PRESETS} custom presets (currently ${existingPresets.length}).`,
        })
    }

    if (errors.length > 0) {
        return { ok: false, toInsert: [], toUpdate: [], skipped: 0, errors }
    }

    return { ok: true, toInsert, toUpdate, skipped, errors: [] }
}

// ============================================================================
// Export Serializers
// ============================================================================

/** Serializes a single custom preset into the portable `uma-auto-plus.custom-preset` JSON envelope, stripping all secrets/personal/bundled keys. */
export function serializeCustomPresetExport(preset: CustomPreset, now: Date = new Date()): string {
    const cleanPreset: CustomPreset = {
        id: preset.id,
        schemaVersion: CUSTOM_PRESET_SCHEMA_VERSION,
        name: preset.name,
        traineeName: preset.traineeName,
        scenario: preset.scenario,
        ...(preset.notes ? { notes: preset.notes } : {}),
        overrides: sanitizeOverridesForExport(preset.overrides),
        createdAt: preset.createdAt,
        updatedAt: preset.updatedAt,
    }
    const envelope: CustomPresetSingleFile = {
        kind: CUSTOM_PRESET_SINGLE_KIND,
        schemaVersion: CUSTOM_PRESET_SCHEMA_VERSION,
        exportedAt: now.toISOString(),
        preset: cleanPreset,
    }
    return JSON.stringify(envelope, null, 4)
}

/** Serializes multiple custom presets into the portable `uma-auto-plus.custom-preset-bundle` JSON envelope. */
export function serializeCustomPresetBundleExport(presets: readonly CustomPreset[], bundleName?: string, now: Date = new Date()): string {
    const cleanPresets: CustomPreset[] = presets.map((preset) => ({
        id: preset.id,
        schemaVersion: CUSTOM_PRESET_SCHEMA_VERSION,
        name: preset.name,
        traineeName: preset.traineeName,
        scenario: preset.scenario,
        ...(preset.notes ? { notes: preset.notes } : {}),
        overrides: sanitizeOverridesForExport(preset.overrides),
        createdAt: preset.createdAt,
        updatedAt: preset.updatedAt,
    }))
    const envelope: CustomPresetBundleFile = {
        kind: CUSTOM_PRESET_BUNDLE_KIND,
        schemaVersion: CUSTOM_PRESET_SCHEMA_VERSION,
        exportedAt: now.toISOString(),
        ...(bundleName && bundleName.trim() ? { bundleName: bundleName.trim() } : {}),
        presets: cleanPresets,
    }
    const pretty = JSON.stringify(envelope, null, 4)
    return utf8ByteLength(pretty) <= MAX_IMPORT_FILE_BYTES ? pretty : JSON.stringify(envelope)
}

// ============================================================================
// Save Current Settings & Deterministic Apply
// ============================================================================

/**
 * Extracts a validated custom preset from live `Settings`, diffing against the clean baseline
 * across the 7 allowed categories while stripping all personal, user-global, runtime, bundled,
 * forbidden, and secret fields.
 */
export function buildCustomPresetFromSettings(settings: Settings, options: BuildFromSettingsOptions): { preset: CustomPreset | null; validation: PresetValidationResult } {
    const baseline = createCustomPresetBaseline()
    const overrides: Record<string, Record<string, unknown>> = {}

    for (const category of ALLOWED_CATEGORIES as Set<CustomPresetCategory>) {
        const liveCat = (settings as unknown as Record<string, Record<string, unknown> | undefined>)[category]
        const baseCat = (baseline as unknown as Record<string, Record<string, unknown>>)[category]
        if (!isPlainObject(liveCat)) continue

        const allowedKeys = ALLOWED_KEYS_BY_CATEGORY[category]
        const diffCat: Record<string, unknown> = {}

        for (const key of allowedKeys) {
            if (SECRET_KEY_PATTERN.test(key)) continue
            if (BUNDLED_KEY_SET.has(`${category}.${key}`)) continue
            if (PERSONAL_KEY_SETS[category]?.has(key)) continue
            if (USER_GLOBAL_KEYS_BY_CATEGORY[category]?.has(key)) continue
            if (RUNTIME_KEYS_BY_CATEGORY[category]?.has(key)) continue

            // Optional support/scenario event overrides are excluded by default so personal deck picks don't leak into portable presets.
            if (category === "trainingEvent" && (key === "supportEventOverrides" || key === "scenarioEventOverrides") && !options.includeSupportAndScenarioOverrides) {
                continue
            }

            // Handle racing plan trio explicitly below so disabled racing plans never serialize the 200-race default blob.
            if (category === "racing" && (key === "enableRacingPlan" || key === "enableMandatoryRacingPlan" || key === "racingPlan")) {
                continue
            }

            const liveVal = liveCat[key]
            const baseVal = baseCat[key]
            if (liveVal === undefined) continue

            if (category === "skills" && key === "plans" && isPlainObject(liveVal) && isPlainObject(baseVal)) {
                const planDiff: Record<string, unknown> = {}
                for (const slot of VALID_SKILL_PLAN_SLOTS) {
                    const liveSlot = liveVal[slot]
                    const baseSlot = baseVal[slot]
                    if (!isPlainObject(liveSlot)) continue
                    if (!deepEqual(liveSlot, baseSlot)) {
                        const cleanSlot: Record<string, unknown> = {}
                        for (const sk of VALID_SKILL_PLAN_KEYS) {
                            if (liveSlot[sk] !== undefined) cleanSlot[sk] = cloneJson(liveSlot[sk])
                        }
                        planDiff[slot] = cleanSlot
                    }
                }
                if (Object.keys(planDiff).length > 0) diffCat.plans = planDiff
                continue
            }

            if (category === "trainingEvent" && key === "specialEventOverrides" && isPlainObject(liveVal) && isPlainObject(baseVal)) {
                const specialDiff: Record<string, unknown> = {}
                for (const [evKey, evVal] of Object.entries(liveVal)) {
                    if (!Object.hasOwn(baseVal, evKey)) continue
                    if (!deepEqual(evVal, baseVal[evKey])) {
                        specialDiff[evKey] = cloneJson(evVal)
                    }
                }
                if (Object.keys(specialDiff).length > 0) diffCat.specialEventOverrides = specialDiff
                continue
            }

            if (category === "trainingEvent" && (key === "characterEventOverrides" || key === "supportEventOverrides" || key === "scenarioEventOverrides") && isPlainObject(liveVal)) {
                if (Object.keys(liveVal).length > 0) {
                    diffCat[key] = cloneJson(liveVal)
                }
                continue
            }

            if (!deepEqual(liveVal, baseVal)) {
                diffCat[key] = cloneJson(liveVal)
            }
        }

        if (Object.keys(diffCat).length > 0) {
            overrides[category] = diffCat
        }
    }

    // Always stamp general.scenario and the explicit racing-plan trio so exported presets are self-contained.
    overrides.general = { ...(overrides.general ?? {}), scenario: options.scenario }
    const enableRacingPlan = Boolean(settings.racing?.enableRacingPlan)
    const enableMandatoryRacingPlan = Boolean(settings.racing?.enableMandatoryRacingPlan)
    const racingPlan = enableRacingPlan ? (settings.racing?.racingPlan ?? "") : ""
    overrides.racing = {
        ...(overrides.racing ?? {}),
        enableRacingPlan,
        enableMandatoryRacingPlan,
        racingPlan,
    }

    const candidate = {
        ...(options.id !== undefined ? { id: options.id } : {}),
        schemaVersion: CUSTOM_PRESET_SCHEMA_VERSION,
        name: options.name,
        traineeName: options.traineeName,
        scenario: options.scenario,
        ...(options.notes !== undefined ? { notes: options.notes } : {}),
        overrides: sanitizeOverridesForExport(overrides),
    }

    const validation = validateCustomPreset(candidate, {
        catalog: options.catalog,
        now: options.now,
        idGenerator: options.idGenerator,
    })

    return {
        preset: validation.ok ? validation.sanitized : null,
        validation,
    }
}

/**
 * Deterministically applies a custom preset onto `base` Settings (used identically by Home apply
 * and Trainee Rotation snapshot generation).
 *
 * Resets preset-owned gameplay fields (mirroring what built-in presets ship) to a clean baseline
 * before overlaying `custom.overrides` so prior trainee builds never leak through, while leaving
 * built-in-omitted player settings (such as `grandConcertQuickMode`, `manualStatCap`, deck
 * validation, `skipDoubleCircleUpgrades`, `ignoreLowEnergyRacingBlock`, dating/recreation, and
 * extra Trackblazer tuning) intact unless explicitly set in `custom.overrides`. Strictly preserves
 * `PERSONAL_SETTINGS`, player-owned settings (`alarmClockPolicy`, user-global skill settings),
 * `BUNDLED_DATA_KEYS`, `supportEventOverrides`, `scenarioEventOverrides`, `debug`, `discord`,
 * `runQueue`, `misc*`, and `settingsRevision`.
 */
export function applyCustomPresetToSettings(base: Settings, custom: CustomPreset, options: ApplyCustomPresetOptions = {}): Settings {
    const merged = cloneJson(base)
    const baseline = createCustomPresetBaseline()
    const sanitized = sanitizeOverridesForExport(custom.overrides)

    // 1. Reset only the keys built-in presets own to a clean baseline; leave built-in-omitted
    //    player settings (e.g. Quick Mode, manualStatCap, deck validation) untouched unless the
    //    custom preset explicitly sets them.
    for (const key of PRESET_RESET_KEYS_BY_CATEGORY.general) {
        ;(merged.general as Record<string, unknown>)[key] = cloneJson((baseline.general as Record<string, unknown>)[key])
    }
    for (const key of PRESET_RESET_KEYS_BY_CATEGORY.training) {
        ;(merged.training as Record<string, unknown>)[key] = cloneJson((baseline.training as Record<string, unknown>)[key])
    }
    merged.trainingStatTarget = cloneJson(baseline.trainingStatTarget)
    for (const key of PRESET_RESET_KEYS_BY_CATEGORY.racing) {
        ;(merged.racing as Record<string, unknown>)[key] = cloneJson((baseline.racing as Record<string, unknown>)[key])
    }
    for (const key of PRESET_RESET_KEYS_BY_CATEGORY.skills) {
        ;(merged.skills as Record<string, unknown>)[key] = cloneJson((baseline.skills as Record<string, unknown>)[key])
    }
    if (merged.skills.plans) {
        for (const slot of VALID_SKILL_PLAN_SLOTS) {
            if (merged.skills.plans[slot]) {
                merged.skills.plans[slot].buyReadyToEvolve = base.skills?.plans?.[slot]?.buyReadyToEvolve ?? true
            }
        }
    }
    for (const key of PRESET_RESET_KEYS_BY_CATEGORY.trainingEvent) {
        ;(merged.trainingEvent as Record<string, unknown>)[key] = cloneJson((baseline.trainingEvent as Record<string, unknown>)[key])
    }
    merged.trainingEvent.supportEventOverrides = cloneJson(base.trainingEvent?.supportEventOverrides ?? {})
    merged.trainingEvent.scenarioEventOverrides = cloneJson(base.trainingEvent?.scenarioEventOverrides ?? {})
    if (custom.scenario === "Trackblazer") {
        for (const key of PRESET_RESET_KEYS_BY_CATEGORY.scenarioOverrides) {
            ;(merged.scenarioOverrides as Record<string, unknown>)[key] = cloneJson((baseline.scenarioOverrides as Record<string, unknown>)[key])
        }
    }

    // 2. Overlay sanitized overrides
    if (sanitized.general) {
        Object.assign(merged.general, cloneJson(sanitized.general))
    }
    if (sanitized.training) {
        Object.assign(merged.training, cloneJson(sanitized.training))
    }
    if (sanitized.trainingStatTarget) {
        Object.assign(merged.trainingStatTarget, cloneJson(sanitized.trainingStatTarget))
    }
    if (sanitized.racing) {
        Object.assign(merged.racing, cloneJson(sanitized.racing))
    }
    if (sanitized.skills) {
        const { plans, ...restSkills } = sanitized.skills
        Object.assign(merged.skills, cloneJson(restSkills))
        if (plans && isPlainObject(plans)) {
            for (const [slot, slotOverrides] of Object.entries(plans)) {
                if (!VALID_SKILL_PLAN_SLOTS.has(slot) || !isPlainObject(slotOverrides)) continue
                const baseSlot = merged.skills.plans[slot] ?? baseline.skills.plans[slot]
                merged.skills.plans[slot] = { ...cloneJson(baseSlot), ...cloneJson(slotOverrides) }
            }
        }
    }
    if (sanitized.trainingEvent) {
        const { specialEventOverrides, supportEventOverrides, scenarioEventOverrides, characterEventOverrides, ...restEvents } = sanitized.trainingEvent
        Object.assign(merged.trainingEvent, cloneJson(restEvents))
        if (specialEventOverrides && isPlainObject(specialEventOverrides)) {
            for (const [evKey, evVal] of Object.entries(specialEventOverrides)) {
                if (evVal && isPlainObject(evVal) && typeof evVal.selectedOption === "string" && typeof evVal.requiresConfirmation === "boolean") {
                    merged.trainingEvent.specialEventOverrides[evKey] = {
                        selectedOption: evVal.selectedOption,
                        requiresConfirmation: evVal.requiresConfirmation,
                    }
                }
            }
        }
        if (characterEventOverrides && isPlainObject(characterEventOverrides)) {
            merged.trainingEvent.characterEventOverrides = cloneJson(characterEventOverrides) as Record<string, number>
        }
        if (supportEventOverrides && isPlainObject(supportEventOverrides)) {
            merged.trainingEvent.supportEventOverrides = {
                ...merged.trainingEvent.supportEventOverrides,
                ...(cloneJson(supportEventOverrides) as Record<string, number>),
            }
        }
        if (scenarioEventOverrides && isPlainObject(scenarioEventOverrides)) {
            merged.trainingEvent.scenarioEventOverrides = {
                ...merged.trainingEvent.scenarioEventOverrides,
                ...(cloneJson(scenarioEventOverrides) as Record<string, number>),
            }
        }
    }
    if (sanitized.scenarioOverrides) {
        Object.assign(merged.scenarioOverrides, cloneJson(sanitized.scenarioOverrides))
    }

    // 3. Restore personal, player-owned (alarm clock & user-global skill), and bundled data settings from base
    keepPersonalSettings(merged, base)
    if (base.racing) {
        merged.racing.alarmClockPolicy = base.racing.alarmClockPolicy
    }
    if (base.skills) {
        merged.skills.skillPointCheck = base.skills.skillPointCheck
        merged.skills.enableSkillPointCheck = base.skills.enableSkillPointCheck
        merged.skills.skillSpendMode = base.skills.skillSpendMode
        merged.skills.accountTier = base.skills.accountTier
        merged.skills.careerEndBuyAnySkill = base.skills.careerEndBuyAnySkill
    }
    // Always keep the skillPointCheck plan enabled (matching SkillSettings): reaching the
    // threshold with this plan disabled stops queued runs via BREAKPOINT_STOP.
    if (merged.skills.plans?.skillPointCheck) {
        merged.skills.plans.skillPointCheck.enabled = true
    }
    const withBundled = withBundledData(merged, base)

    // 4. Stamp preset-owned defaults and identity
    withBundled.skills.skillSpendObjective = presetObjectiveOf(sanitized)
    withBundled.training.moodFloor = presetMoodFloorOf(sanitized)
    withBundled.general.scenario = custom.scenario

    if (options.rotationEntry) {
        withBundled.general.appliedPresetTrainee = options.rotationEntry.inGameName
        withBundled.general.appliedPresetTraineeExcludes = (options.rotationEntry.excludeOutfits ?? []).join("\n")
        const deck = options.rotationEntry.supportDeckIndex
        withBundled.general.appliedRotationSupportDeckIndex = typeof deck === "number" && Number.isInteger(deck) && deck >= 1 && deck <= 10 ? deck : 0
        withBundled.general.appliedRotationPreferredBorrowName = typeof options.rotationEntry.preferredBorrowName === "string" ? options.rotationEntry.preferredBorrowName.trim() : ""
    } else {
        withBundled.general.appliedPresetTrainee = deriveInGameNameFromTrainee(custom.traineeName)
        withBundled.general.appliedPresetTraineeExcludes = deriveExcludeOutfitsFromTrainee(custom.traineeName).join("\n")
        withBundled.general.appliedRotationSupportDeckIndex = 0
        withBundled.general.appliedRotationPreferredBorrowName = ""
    }

    let plannedRaceCount = 0
    try {
        plannedRaceCount = withBundled.racing.racingPlan ? JSON.parse(withBundled.racing.racingPlan).length : 0
    } catch {
        plannedRaceCount = 0
    }
    withBundled.racing.appliedRacingSnapshot = JSON.stringify({
        presetName: custom.name,
        presetKey: toCustomPresetKey(custom.id),
        isCustom: true,
        traineeName: custom.traineeName,
        scenario: custom.scenario,
        customPresetUpdatedAt: custom.updatedAt,
        enableRacingPlan: withBundled.racing.enableRacingPlan,
        enableMandatoryRacingPlan: withBundled.racing.enableMandatoryRacingPlan,
        plannedRaceCount,
    })

    return withBundled
}

/**
 * Extracts the custom preset ID currently recorded in `settings.racing.appliedRacingSnapshot`,
 * or `null` when a built-in preset or no preset is currently applied.
 */
export function getAppliedCustomPresetId(settings: Pick<Settings, "racing">): string | null {
    try {
        const rawSnapshot: unknown = settings.racing?.appliedRacingSnapshot
        const snapshot =
            typeof rawSnapshot === "string" && rawSnapshot
                ? JSON.parse(rawSnapshot)
                : rawSnapshot && typeof rawSnapshot === "object"
                  ? rawSnapshot
                  : null
        const presetKey = typeof snapshot?.presetKey === "string" ? snapshot.presetKey : ""
        if (snapshot?.isCustom === true || isCustomPresetKey(presetKey)) {
            return parseCustomPresetId(presetKey)
        }
    } catch {
        // Malformed snapshot means no reliable custom preset link.
    }
    return null
}

/**
 * Re-applies an overwritten custom preset onto `settings` when that preset is the one currently
 * applied on Home, so `appliedPresetTrainee`, `appliedPresetTraineeExcludes`, `appliedRacingSnapshot`,
 * and gameplay overrides stay in sync with the Home card before Start runs.
 */
export function reapplyOverwrittenCustomPresetIfApplied(
    settings: Settings,
    overwrittenPresets: readonly CustomPreset[],
): { settings: Settings; reappliedPreset: CustomPreset | null } {
    const appliedId = getAppliedCustomPresetId(settings)
    if (!appliedId) return { settings, reappliedPreset: null }
    const updated = overwrittenPresets.find((p) => p.id === appliedId)
    if (!updated) return { settings, reappliedPreset: null }
    return {
        settings: applyCustomPresetToSettings(settings, updated),
        reappliedPreset: updated,
    }
}

/**
 * Resolves either a built-in preset (`presetName`, `scenario`) or a custom preset (`"custom:<id>"`, `scenario`)
 * without mutating `characterPresets` or ever colliding between built-in and custom names.
 */
export function resolvePreset(presetKey: string, scenario: string, customPresets: readonly CustomPreset[] = []): ResolvedPreset | null {
    const customId = parseCustomPresetId(presetKey)
    if (customId !== null) {
        const custom = customPresets.find((p) => p.id === customId)
        if (!custom) return null
        if (scenario && custom.scenario !== scenario) return null
        return {
            isCustom: true,
            key: toCustomPresetKey(custom.id),
            name: custom.name,
            traineeName: custom.traineeName,
            scenario: custom.scenario,
            customPreset: custom,
        }
    }

    const builtIn = characterPresets.find((p) => p.name === presetKey && p.scenario === scenario)
    if (!builtIn) return null
    return {
        isCustom: false,
        key: builtIn.name,
        name: builtIn.name,
        traineeName: builtIn.traineeName ?? builtIn.name,
        scenario: builtIn.scenario,
        preset: builtIn,
    }
}

/** One-line build summary for a custom preset ("Speed-first · 4 planned races · 6 skills"). */
export function summarizeCustomPreset(preset: CustomPreset): string {
    const parts: string[] = []
    const priority = preset.overrides.training?.statPrioritization?.[0]
    if (priority) parts.push(`${priority}-first`)
    const rawPlan = preset.overrides.racing?.racingPlan
    if (preset.overrides.racing?.enableRacingPlan && rawPlan) {
        try {
            const count = JSON.parse(rawPlan).length
            if (count > 0) parts.push(`${count} planned ${count === 1 ? "race" : "races"}`)
        } catch {
            // Ignore malformed plan in display summary
        }
    }
    const plans = preset.overrides.skills?.plans
    if (plans) {
        const skillIds = new Set<string>()
        for (const slot of Object.values(plans)) {
            const planStr = slot?.plan?.trim()
            if (!planStr) continue
            for (const tok of planStr.split(",")) {
                const t = tok.trim()
                if (t) skillIds.add(t)
            }
        }
        if (skillIds.size > 0) parts.push(`${skillIds.size} ${skillIds.size === 1 ? "skill" : "skills"}`)
    }
    return parts.join(" · ")
}
