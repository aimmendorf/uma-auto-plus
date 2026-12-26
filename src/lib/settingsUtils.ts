import { logWithTimestamp } from "./logger"
import { presetLine } from "./presetNames"

/**
 * Deep merges two objects, preserving nested structure.
 * @param target - The target object to merge into.
 * @param source - The source object to merge from.
 * @returns A new object with merged values from both target and source.
 */
export const deepMerge = <T extends Record<string, any>>(target: T, source: Partial<T>): T => {
    const output = { ...target }
    for (const key in source) {
        if (source[key] && typeof source[key] === "object" && !Array.isArray(source[key]) && source[key] !== null) {
            output[key] = deepMerge((target[key] || {}) as Record<string, any>, source[key] as any) as T[Extract<keyof T, string>]
        } else if (source[key] !== undefined) {
            output[key] = source[key] as T[Extract<keyof T, string>]
        }
    }
    return output
}

/**
 * Reference datasets the app writes into the settings table on every start (useBootstrap), keyed
 * as `[category, key]`. They are not the player's settings: Export, bug reports and rotation
 * snapshots leave them out, and a settings object applied without them no longer matches the rows
 * on disk, which the Start check refuses until the app is restarted and reloads every row.
 */
export const BUNDLED_DATA_KEYS: readonly (readonly [string, string])[] = [
    ["trainingEvent", "characterEventData"],
    ["trainingEvent", "supportEventData"],
    ["trainingEvent", "scenarioEventData"],
    ["racing", "racingPlanData"],
]

/**
 * Copies the bundled datasets from the settings the app is running with into settings about to
 * replace them (an import or a reset), so a file can neither drop them nor bring an older copy.
 * @param next - The settings about to be applied.
 * @param current - The settings the app is running with.
 * @returns `next` with the current bundled datasets.
 */
export const withBundledData = <T extends Record<string, any>>(next: T, current: Record<string, any>): T => {
    const output: Record<string, any> = { ...next }
    for (const [category, key] of BUNDLED_DATA_KEYS) {
        if (current?.[category]?.[key] === undefined) continue
        output[category] = { ...output[category], [key]: current[category][key] }
    }
    return output as T
}

/**
 * Converts `Settings` object to database batch format.
 * @param settings - The `Settings` object to convert.
 * @returns An array of objects in the format `{ category: string; key: string; value: any }`.
 */
export const convertSettingsToBatch = (settings: Record<string, any>) => {
    const batch: { category: string; key: string; value: any }[] = []

    Object.entries(settings).forEach(([category, categorySettings]) => {
        // Never serialize trainee-rotation snapshot categories (`rot{i}_*`). They are produced only by
        // buildRotationSnapshotRows (which re-prefixes this function's output) and consumed only by the
        // Kotlin queue. If a polluted in-memory Settings object carried them in, re-emitting them here
        // would let buildRotationSnapshotRows compound the prefix (`rot0_` -> `rot0_rot0_` ...) every
        // run — the runaway that ballooned settings.db to 319 MB. Skip them at the serialization gate.
        // `queueState` is likewise Kotlin-owned live state (active/currentRun/phase/...) written raw by
        // StartModule mid-run; re-emitting a bootstrap-time snapshot of it here clobbered rotation
        // switches and resurrected dead queues whenever a background save fired during a run.
        // `own_*` rows are the player's values the bot put aside; only an edited import file could carry them here.
        if (/^(rot[0-9]|own_)/.test(category) || category === "queueState") return
        Object.entries(categorySettings).forEach(([key, value]) => {
            batch.push({ category, key, value })
        })
    })

    return batch
}

/** The last value written to or read from each settings row, keyed `category.key` and held as JSON. */
export type PersistedSettingsRows = Record<string, string | undefined>

/** Records rows that are now on disk. */
export const rememberPersistedRows = (persisted: PersistedSettingsRows, rows: { category: string; key: string; value: any }[]) => {
    for (const row of rows) persisted[`${row.category}.${row.key}`] = JSON.stringify(row.value)
}

/** The rows of `settings` whose value differs from the last persisted value. */
export const changedSettingsRows = (settings: Record<string, any>, persisted: PersistedSettingsRows) =>
    convertSettingsToBatch(settings).filter((row) => {
        const id = `${row.category}.${row.key}`
        return !(id in persisted) || persisted[id] !== JSON.stringify(row.value)
    })

/**
 * Ensures every skill plan carries an explicit boolean `buyReadyToEvolve` after a preset merge.
 * Presets omit `buyReadyToEvolve`, so without this a shallow category spread leaves it undefined
 * and drops the player's per-plan setting.
 */
export const normalizeSkillPlanDefaults = (
    plans: Record<string, any> | undefined,
    basePlans: Record<string, any> | undefined
): Record<string, any> | undefined => {
    if (!plans || typeof plans !== "object") return plans
    const normalized: Record<string, any> = {}
    for (const [planKey, planVal] of Object.entries(plans)) {
        if (planVal && typeof planVal === "object") {
            const basePlan = basePlans?.[planKey]
            normalized[planKey] = {
                ...planVal,
                buyReadyToEvolve: planVal.buyReadyToEvolve ?? basePlan?.buyReadyToEvolve ?? true,
            }
        } else {
            normalized[planKey] = planVal
        }
    }
    return normalized
}

/**
 * Applies all registered migrations to the Settings object.
 * @param settings - The Settings object to apply migrations to.
 * @returns An object containing the migrated Settings object and a boolean indicating whether any migrations were applied.
 */
export const applyMigrations = (settings: any): { settings: any; anyMigrated: boolean } => {
    let anyMigrated = false
    let migratedSettings = settings

    // Migration: Move Training Event specific OCR settings to trainingEvent category.
    const ocr = (migratedSettings as any).ocr
    const debug = (migratedSettings as any).debug

    // Ensure the migration DESTINATION categories exist before assigning into them. A legacy or
    // partial imported settings file can carry an `ocr` (or `debug`) block without the newer
    // `trainingEvent` category, in which case the assignments below threw "Cannot set property of
    // undefined" - an uncaught crash on the bootstrap settings-load path. Only created when there is
    // something to migrate, so a clean settings object is untouched.
    if (ocr || debug) {
        ;(migratedSettings as any).trainingEvent ??= {}
        ;(migratedSettings as any).debug ??= {}
    }

    if (ocr?.ocrConfidence !== undefined) {
        migratedSettings.trainingEvent.ocrConfidence = ocr.ocrConfidence
        delete ocr.ocrConfidence
        anyMigrated = true
        logWithTimestamp("[SettingsManager] Migrated ocrConfidence to trainingEvent category.")
    }

    if (ocr?.enableAutomaticOCRRetry !== undefined) {
        migratedSettings.trainingEvent.enableAutomaticOCRRetry = ocr.enableAutomaticOCRRetry
        delete ocr.enableAutomaticOCRRetry
        anyMigrated = true
        logWithTimestamp("[SettingsManager] Migrated enableAutomaticOCRRetry to trainingEvent category.")
    }

    if (debug?.enableHideOCRComparisonResults !== undefined) {
        migratedSettings.trainingEvent.enableHideOCRComparisonResults = debug.enableHideOCRComparisonResults
        delete debug.enableHideOCRComparisonResults
        anyMigrated = true
        logWithTimestamp("[SettingsManager] Migrated enableHideOCRComparisonResults to trainingEvent category.")
    }

    if (ocr?.ocrThreshold !== undefined) {
        migratedSettings.debug.ocrThreshold = ocr.ocrThreshold
        delete ocr.ocrThreshold
        anyMigrated = true
        logWithTimestamp("[SettingsManager] Migrated ocrThreshold to debug category.")
    }

    // After moving all OCR settings, delete the empty ocr object.
    if (migratedSettings && (migratedSettings as any).ocr && Object.keys((migratedSettings as any).ocr).length === 0) {
        delete (migratedSettings as any).ocr
    }

    // Migration: Convert single stopAtDate string to stopAtDates array.
    const general = migratedSettings.general as any
    if (general?.stopAtDate !== undefined && typeof general.stopAtDate === "string") {
        migratedSettings.general.stopAtDates = [general.stopAtDate]
        delete general.stopAtDate
        anyMigrated = true
        logWithTimestamp("[SettingsManager] Migrated stopAtDate to stopAtDates array.")
    }

    // Older releases stored Victory! Option 2 under a label the select no longer offers, so it showed "ERROR".
    const victory = (migratedSettings as any).trainingEvent?.specialEventOverrides?.["Victory!"]
    if (victory?.selectedOption === "Option 2: Energy -5 and random stat gain") {
        victory.selectedOption = "Option 2: Energy -5/-20 and random stat gain"
        anyMigrated = true
        logWithTimestamp("[SettingsManager] Migrated the Victory! Option 2 label.")
    }

    // Support card renames (e.g. GameTora "Ancestors & Guides" -> in-game "Progenitors and Guides"):
    // rewrite saved supportEventOverrides keys so prior selections stay active under the renamed card.
    const supportCardRenames: Record<string, string> = {
        "Ancestors & Guides": "Progenitors and Guides",
    }
    const supportOverrides = (migratedSettings as any).trainingEvent?.supportEventOverrides
    if (supportOverrides && typeof supportOverrides === "object" && !Array.isArray(supportOverrides)) {
        for (const oldKey of Object.keys(supportOverrides)) {
            const sep = oldKey.indexOf("|")
            if (sep <= 0) continue
            const oldCard = oldKey.slice(0, sep)
            if (!Object.hasOwn(supportCardRenames, oldCard)) continue
            const newCard = supportCardRenames[oldCard]
            const newKey = `${newCard}${oldKey.slice(sep)}`
            if (!Object.hasOwn(supportOverrides, newKey)) {
                supportOverrides[newKey] = supportOverrides[oldKey]
            }
            delete supportOverrides[oldKey]
            anyMigrated = true
            logWithTimestamp(`[SettingsManager] Migrated supportEventOverrides key "${oldKey}" to "${newKey}".`)
        }
    }

    // The removed Trackblazer race-retry settings leave stored rows nothing reads; drop them on load and Export without flagging a save.
    const overrides = (migratedSettings as any).scenarioOverrides
    if (overrides) {
        delete overrides.trackblazerMaxRetriesPerRace
        delete overrides.trackblazerRetryRacesBeforeFinalGrades
    }

    return { settings: migratedSettings, anyMigrated }
}

/** Name an entry with its scenario; `detailed` adds the preset and excluded outfits for entries that differ only there. */
const formatListItem = (item: any, detailed: boolean): string => {
    if (item == null) return ""
    if (typeof item !== "object") return String(item)
    if (!("inGameName" in item || "name" in item || "scenario" in item)) return JSON.stringify(item)
    const name = item.inGameName ?? item.name
    const scenario = typeof item.scenario === "string" ? item.scenario : ""
    const hasName = typeof name === "string" && name !== ""
    const label = hasName ? name : scenario ? `(empty ${scenario} entry)` : "(empty entry)"
    const extra: string[] = hasName && scenario ? [scenario] : []
    if (detailed) {
        if (typeof item.presetKey === "string" && item.presetKey !== "") extra.push(`preset ${presetLine(item.presetKey, "", undefined, item.customPresetName)}`)
        if (Array.isArray(item.excludeOutfits) && item.excludeOutfits.length > 0) extra.push(`excluding ${item.excludeOutfits.join(", ")}`)
    }
    return extra.length > 0 ? `${label} (${extra.join(", ")})` : label
}

const formatText = (value: any, detailed: boolean): string => {
    if (value == null) return "null"
    if (typeof value === "boolean") return value ? "Enabled" : "Disabled"
    if (Array.isArray(value)) return value.length === 0 ? "[]" : value.map((item) => formatListItem(item, detailed)).join(", ")
    if (typeof value === "object") return JSON.stringify(value)
    return String(value)
}

/** Format a setting value as human-readable text for the import preview. */
export const formatValue = (value: any): string => formatText(value, false)

/** Format the old and new value of a changed setting; a real change never reads as the same text on both sides. */
export const formatChange = (oldValue: any, newValue: any): { oldText: string; newText: string } => {
    let oldText = formatText(oldValue, false)
    let newText = formatText(newValue, false)
    if (oldText === newText) {
        oldText = formatText(oldValue, true)
        newText = formatText(newValue, true)
    }
    if (oldText === newText) {
        oldText = JSON.stringify(oldValue) ?? "null"
        newText = JSON.stringify(newValue) ?? "null"
    }
    return { oldText, newText }
}
