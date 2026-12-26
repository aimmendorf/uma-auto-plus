import { Settings } from "../context/BotStateContext"
import { characterPresets } from "../data/characterPresets"
import characterOutfits from "../data/character_outfits.json"
import {
    isCustomPresetKey,
    parseCustomPresetId,
    parsePresetName,
    presetTraineeName,
    type CustomPresetRef,
} from "./presetNames"
import { applyCustomPresetToSettings, type CustomPreset } from "./customPresets"
import { presetObjectiveOf } from "./adaptiveSkillPolicy"
import { formatSettingsForLog } from "./formatSettingsForLog"
import { presetMoodFloorOf } from "./moodFloorPolicy"
import { keepPersonalSettings } from "./personalSettings"
import { BUNDLED_DATA_KEYS, convertSettingsToBatch, normalizeSkillPlanDefaults } from "./settingsUtils"

export {
    CUSTOM_PRESET_KEY_PREFIX,
    isCustomPresetKey,
    parseCustomPresetId,
    parsePresetName,
    presetLine,
    presetOutfitLabel,
    presetSubtitle,
    presetTraineeName,
    toCustomPresetKey,
    type CustomPresetRef,
} from "./presetNames"

/**
 * One trainee in a rotation cycle. Mirrors `Settings["runQueue"]["traineeRotation"]`.
 *
 * - `inGameName`   full "[Outfit] Name" the in-game Trainee Select preview shows. This is what
 *                  the Kotlin navigator OCR-matches against, so it must read exactly as the game
 *                  renders it (outfit prefix included — the same character can own several outfits).
 * - `presetKey`    the `characterPresets` entry name ("Name" or "Name (Outfit)").
 * - `scenario`     which of that trainee's per-scenario presets to apply, and the authoritative
 *                  scenario the career runs under.
 */
export interface RotationEntry {
    inGameName: string
    presetKey: string
    scenario: string
    /** Sibling-outfit names the in-game matcher must skip for a bare base-name target (see BotStateContext). */
    excludeOutfits?: string[]
    /** Optional saved support deck (1..10) for this rotation entry; absent or 0 falls back to the queue deck. */
    supportDeckIndex?: number
    /** Optional preferred Smart Borrow card or character name for this rotation entry; blank falls back to the queue borrow. */
    preferredBorrowName?: string
    /** Cached display name when presetKey is "custom:<id>", used only for UI/error copy if the custom preset is later deleted. */
    customPresetName?: string
}

/** Base character name, for "did the picked character actually change?" comparisons. */
export function baseCharacter(presetName: string): string {
    return parsePresetName(presetName).base
}

/**
 * The Trainee Select target to auto-fill when a preset is picked: "[Outfit] Name" for
 * outfit-specific presets, the bare character name otherwise (bare targets are
 * outfit-insensitive in the Kotlin matcher). Resolves `traineeName` first, so a variant display name
 * never leaks a phantom "[Variant] Name" outfit into the selection target.
 */
export function deriveInGameName(presetName: string, customPresets?: readonly CustomPresetRef[]): string {
    const canonical = presetTraineeName(presetName, customPresets)
    if (!canonical) return ""
    const { base, outfit } = parsePresetName(canonical)
    return outfit ? `[${outfit}] ${base}` : base
}

const squashName = (name: string) => name.toLowerCase().replace(/[^a-z0-9]/g, "")

/**
 * Outfits a bare base-name target must skip: all the outfit data (unreleased included) or presets name,
 * except the base card. Outfit targets get none; build-variant presets ("(Some Build)") count as bare.
 */
export function deriveExcludeOutfits(presetName: string, customPresets?: readonly CustomPresetRef[]): string[] {
    const canonical = presetTraineeName(presetName, customPresets)
    if (!canonical) return []
    if (parsePresetName(canonical).outfit) return []
    const base = baseCharacter(canonical)
    const outfits = new Set<string>()
    // The data spells "TM Opera O" where presets and the game say "T.M. Opera O".
    const data = Object.values(characterOutfits as Record<string, { name: string; outfits: { title: string; cardId: number }[] }>).find(
        (c) => squashName(c.name) === squashName(base)
    )
    const byCard = [...(data?.outfits ?? [])].sort((a, b) => a.cardId - b.cardId)
    byCard.forEach((o) => outfits.add(o.title))
    for (const p of characterPresets) {
        // Resolve each roster entry to its canonical trainee too, so a variant display name's suffix
        // (e.g. "(Some Build)") is never mistaken for a real sibling outfit to exclude.
        const parsed = parsePresetName(presetTraineeName(p.name))
        if (parsed.outfit && parsed.base === base) outfits.add(parsed.outfit)
    }
    if (byCard.length > 0) outfits.delete(byCard[0].title)
    return [...outfits]
}

/**
 * Builds the patch for a rotation row when a preset is selected.
 *
 * Updates `inGameName` whenever the field is blank or the selected character/outfit changes
 * (including switching between outfits of the same character), while preserving a user-customized
 * name when only the scenario changes for the same character and outfit. Universal custom presets
 * (empty `traineeName`) preserve the row's existing `inGameName` and `excludeOutfits`.
 */
export function patchRotationEntryForPreset(
    entry: RotationEntry,
    presetName: string,
    scenario: string,
    customPresets?: readonly CustomPresetRef[]
): Partial<RotationEntry> {
    const customId = parseCustomPresetId(presetName)
    const customPreset = customId !== null ? customPresets?.find((p) => p.id === customId) : undefined
    const customPresetName = customPreset?.name
    const isUniversalCustom = customPreset !== undefined && customPreset.traineeName.trim() === ""
    const patch: Partial<RotationEntry> = {
        presetKey: presetName,
        scenario,
        customPresetName,
    }
    if (!isUniversalCustom) {
        const nextInGameName = deriveInGameName(presetName, customPresets)
        patch.excludeOutfits = deriveExcludeOutfits(presetName, customPresets)
        if (!entry.inGameName.trim() || deriveInGameName(entry.presetKey, customPresets) !== nextInGameName) {
            patch.inGameName = nextInGameName
        }
    }
    return patch
}

/**
 * Reconciles rotation entries that reference custom presets against the latest custom preset metadata.
 *
 * Refreshes `inGameName` and `excludeOutfits` from the preset whenever:
 * - the slot's `inGameName` is blank,
 * - the preset's target changed (including base-to-outfit or outfit-to-outfit changes when
 *   `previousPresets` is supplied, or universal-to-trainee transitions), or
 * - the slot targets a different base character than the trainee-specific preset.
 *
 * When a trainee-specific preset's target did NOT change, a user-chosen same-character alt outfit
 * is preserved. When a preset transitions to universal (`traineeName === ""`), the slot's existing
 * `inGameName` and `excludeOutfits` are preserved so an already-configured rotation slot stays
 * runnable. Also keeps `customPresetName` synchronized with `custom.name` and preserves original
 * entry references when unchanged.
 */
export function reconcileRotationEntriesForCustomPresets(
    rotation: readonly RotationEntry[],
    customPresets: readonly CustomPresetRef[],
    previousPresets?: readonly CustomPresetRef[],
): { rotation: RotationEntry[]; changed: boolean } {
    let changed = false
    const nextRotation = rotation.map((entry) => {
        if (!isCustomPresetKey(entry.presetKey)) return entry
        const customId = parseCustomPresetId(entry.presetKey)
        const custom = customId ? customPresets.find((p) => p.id === customId) : undefined
        if (!custom) return entry

        let nextInGameName = entry.inGameName
        let nextExcludeOutfits = entry.excludeOutfits
        let entryChanged = false

        const customTrainee = custom.traineeName.trim()
        if (customTrainee !== "") {
            const prev = previousPresets?.find((p) => p.id === custom.id)
            const derivedInGame = deriveInGameName(entry.presetKey, customPresets)
            const prevDerivedInGame = prev !== undefined ? deriveInGameName(entry.presetKey, previousPresets) : undefined
            const targetChanged = prev !== undefined && squashName(prevDerivedInGame ?? "") !== squashName(derivedInGame)
            const trimmedInGame = entry.inGameName.trim()
            const strippedInGame = trimmedInGame.replace(/^\[[^\]]+\]\s*/, "")
            const baseChanged = !trimmedInGame || squashName(baseCharacter(strippedInGame)) !== squashName(baseCharacter(customTrainee))
            const expectedOutfit = parsePresetName(customTrainee).outfit ?? ""
            const outfitMismatch = expectedOutfit !== "" && squashName(trimmedInGame) !== squashName(derivedInGame)

            if (targetChanged || baseChanged || outfitMismatch) {
                const derivedExcludes = deriveExcludeOutfits(entry.presetKey, customPresets)
                if (nextInGameName !== derivedInGame) {
                    nextInGameName = derivedInGame
                    entryChanged = true
                }
                const prevExcludes = entry.excludeOutfits ?? []
                const excludesEqual = prevExcludes.length === derivedExcludes.length && prevExcludes.every((val, idx) => val === derivedExcludes[idx])
                if (!excludesEqual) {
                    nextExcludeOutfits = derivedExcludes
                    entryChanged = true
                }
            }
        }

        let nextCustomPresetName = entry.customPresetName
        if (nextCustomPresetName !== custom.name) {
            nextCustomPresetName = custom.name
            entryChanged = true
        }

        if (!entryChanged) return entry
        changed = true
        return {
            ...entry,
            inGameName: nextInGameName,
            ...(nextExcludeOutfits !== undefined ? { excludeOutfits: nextExcludeOutfits } : {}),
            customPresetName: nextCustomPresetName,
        }
    })
    return { rotation: nextRotation, changed }
}

export interface RotationBatchRow {
    category: string
    key: string
    value: unknown
}

export interface MissingRotationPreset {
    index: number
    presetKey: string
    scenario: string
    reason?: "deleted_custom_preset" | "scenario_mismatch" | "missing_trainee_name" | "trainee_mismatch"
    displayName?: string
}

/** Formats a single unresolved rotation entry with its failure reason for the Start snackbar. */
export function formatMissingRotationPreset(missing: MissingRotationPreset): string {
    const label = missing.displayName ?? (isCustomPresetKey(missing.presetKey) ? "Deleted custom preset" : missing.presetKey)
    if (missing.reason === "deleted_custom_preset") {
        return `#${missing.index + 1} ${label} (${missing.scenario}) was deleted`
    }
    if (missing.reason === "missing_trainee_name") {
        return `#${missing.index + 1} ${label} (${missing.scenario}) needs an In-Game Name`
    }
    if (missing.reason === "trainee_mismatch") {
        return `#${missing.index + 1} ${label} (${missing.scenario}) trainee changed`
    }
    if (missing.reason === "scenario_mismatch") {
        return `#${missing.index + 1} ${label} (${missing.scenario}) scenario changed`
    }
    return `#${missing.index + 1} ${label} (${missing.scenario})`
}

export interface BuildRotationResult {
    /** Namespaced rows to persist: `rot{i}_{category}` so the Kotlin queue can copy them verbatim. */
    rows: RotationBatchRow[]
    /** Entries whose (presetKey, scenario) did not resolve to a preset — a config error to surface. */
    missing: MissingRotationPreset[]
}

// Categories that must NEVER be swapped per-trainee: they hold the queue/rotation control state
// itself (and the persisted run cursor). Swapping them mid-queue would clobber the very config
// driving the rotation. Everything else is the trainee's active gameplay config.
// `discord` is global config (one webhook for the user, not per-trainee) and holds the bot token -
// snapshotting it duplicated the secret into a rot{i}_discord row for every trainee. Excluded so the
// live discord rows are left untouched at a switch (same as runQueue/queueState).
// `debug` is device/session-level (Debug Mode, OCR tuning, test flags): stale snapshot rows kept
// reverting the user's Debug Mode toggle at every run start while the UI still showed it enabled.
const SNAPSHOT_DENYLIST = new Set(["runQueue", "queueState", "discord", "debug"])

// `category.key` rows that are static reference data, identical across every trainee: the bundled
// event databases (written at bootstrap by useBootstrap.populateEventData) and the bulk race
// database. Snapshotting them would replicate ~580 KB per rotation entry for no benefit. Safe to
// omit because applyRotationSnapshot upserts (INSERT OR REPLACE) only the snapshot rows, so at a
// switch the live rows for these keys are left in place — and they are the same for every trainee.
// Mirrors the bulk-data fields the export path already strips in useSettingsManager.
// The bulk reference databases (above) plus the transient misc key currentProfileName, the active
// profile label: reapplying the label captured when the rotation was built would clobber the live one.
const SNAPSHOT_KEY_DENYLIST = new Set([...BUNDLED_DATA_KEYS.map(([category, key]) => `${category}.${key}`), "misc.currentProfileName"])

/**
 * Builds each rotation trainee's full settings snapshot as namespaced SQLite rows.
 *
 * The merge mirrors Home's `handlePresetChange` exactly — deep-merge the preset onto the current
 * `base`, preserve the user's per-event override maps and skill-spend threshold, force the entry's
 * scenario, and stamp the racing-drift snapshot — so a rotation run behaves identically to the user
 * having hand-applied that preset. Each resulting row is re-keyed `rot{i}_{category}`; at a switch boundary the Kotlin
 * queue copies `rot{i}_*` straight into the live `settings` rows, so no serialization logic is
 * duplicated on the Kotlin side.
 *
 * @param base     the settings to merge each preset onto (the user's live settings at queue start).
 * @param rotation the ordered trainee cycle.
 */
export function buildRotationSnapshotRows(base: Settings, rotation: RotationEntry[], customPresets: readonly CustomPreset[] = []): BuildRotationResult {
    const rows: RotationBatchRow[] = []
    const missing: BuildRotationResult["missing"] = []

    rotation.forEach((entry, i) => {
        if (isCustomPresetKey(entry.presetKey)) {
            const customId = parseCustomPresetId(entry.presetKey)
            const custom = customId ? customPresets.find((p) => p.id === customId) : undefined
            if (!custom) {
                missing.push({
                    index: i,
                    presetKey: entry.presetKey,
                    scenario: entry.scenario,
                    reason: "deleted_custom_preset",
                    ...(entry.customPresetName ? { displayName: entry.customPresetName } : {}),
                })
                return
            }
            if (custom.scenario !== entry.scenario) {
                missing.push({
                    index: i,
                    presetKey: entry.presetKey,
                    scenario: entry.scenario,
                    reason: "scenario_mismatch",
                    displayName: custom.name,
                })
                return
            }

            // Validate the saved rotation entry itself rather than silently patching a copy:
            // Kotlin reads `runQueue.traineeRotation` to pick who gets launched, so patching only
            // `rot{i}_*` would launch the stale trainee with the updated preset's build.
            const trimmedInGame = entry.inGameName.trim()
            if (!trimmedInGame) {
                missing.push({
                    index: i,
                    presetKey: entry.presetKey,
                    scenario: entry.scenario,
                    reason: "missing_trainee_name",
                    displayName: custom.name,
                })
                return
            }

            const customTrainee = custom.traineeName.trim()
            if (customTrainee !== "") {
                const strippedInGame = trimmedInGame.replace(/^\[[^\]]+\]\s*/, "")
                const baseMismatch = squashName(baseCharacter(strippedInGame)) !== squashName(baseCharacter(customTrainee))
                const expectedOutfit = parsePresetName(customTrainee).outfit ?? ""
                const outfitMismatch = expectedOutfit !== "" && squashName(trimmedInGame) !== squashName(deriveInGameName(entry.presetKey, [custom]))
                if (baseMismatch || outfitMismatch) {
                    missing.push({
                        index: i,
                        presetKey: entry.presetKey,
                        scenario: entry.scenario,
                        reason: "trainee_mismatch",
                        displayName: custom.name,
                    })
                    return
                }
            }

            const merged = applyCustomPresetToSettings(base, custom, { rotationEntry: entry })
            if (merged.misc) {
                try {
                    merged.misc.formattedSettingsString = formatSettingsForLog(merged)
                } catch {
                    merged.misc.formattedSettingsString = ""
                }
            }

            const batch = convertSettingsToBatch(merged).filter((r) => !SNAPSHOT_DENYLIST.has(r.category) && !SNAPSHOT_KEY_DENYLIST.has(`${r.category}.${r.key}`))
            for (const r of batch) {
                rows.push({ category: `rot${i}_${r.category}`, key: r.key, value: r.value })
            }
            return
        }

        const preset = characterPresets.find((p) => p.name === entry.presetKey && p.scenario === entry.scenario)
        if (!preset) {
            missing.push({ index: i, presetKey: entry.presetKey, scenario: entry.scenario })
            return
        }

        // Deep-merge preset onto a clone of the base (same shallow-per-category merge Home uses).
        const merged: any = JSON.parse(JSON.stringify(base))
        for (const [category, values] of Object.entries(preset.settings)) {
            if (typeof values === "object" && values !== null && !Array.isArray(values)) {
                merged[category] = { ...(merged[category] ?? {}), ...values }
            } else {
                merged[category] = values
            }
        }

        // Preserve the user's per-event override maps: presets ship empty `{}` placeholders that a
        // naive spread would clobber. (Identical to handlePresetChange — these maps are deck/scenario
        // specific, not character specific.)
        if (merged.trainingEvent) {
            const presetSupport = (preset.settings as any)?.trainingEvent?.supportEventOverrides || {}
            const presetScenario = (preset.settings as any)?.trainingEvent?.scenarioEventOverrides || {}
            merged.trainingEvent.supportEventOverrides = { ...(base.trainingEvent?.supportEventOverrides || {}), ...presetSupport }
            merged.trainingEvent.scenarioEventOverrides = { ...(base.trainingEvent?.scenarioEventOverrides || {}), ...presetScenario }
        }

        // Preserve the user's skill-spend threshold + on/off switch. Every preset ships a uniform
        // skillPointCheck (350) that the spread above would otherwise apply over whatever the user set
        // in Skill Settings, silently discarding it at every rotation switch. The per-preset skill plan
        // (which skills to buy) still comes from the preset; only the spend timing and enable flag are
        // the user's global choice. (Mirrors handlePresetChange.)
        if (merged.skills && base.skills) {
            merged.skills.skillPointCheck = base.skills.skillPointCheck
            merged.skills.enableSkillPointCheck = base.skills.enableSkillPointCheck
            // Stamp the preset's objective on every snapshot (absent -> "rank"), mirroring the
            // Home apply: the spread merges over the base settings, so an objective-less preset
            // would otherwise inherit whatever objective the base happened to carry.
            merged.skills.skillSpendObjective = presetObjectiveOf(preset.settings)
            merged.skills.plans = normalizeSkillPlanDefaults(merged.skills.plans, base.skills.plans) ?? merged.skills.plans
        }

        // Same for the player's device timing, OCR tuning, display and stop points (PERSONAL_SETTINGS):
        // the queue copies these rows straight into the live settings, so a preset value would reset them.
        keepPersonalSettings(merged, base)

        // Same stamp for the mood floor (absent -> "Good"). A rotation is exactly where the silent
        // carry-over bit: a strict-floor trainee earlier in the cycle left her floor on every entry
        // built after her, so the snapshots disagreed with the presets they were built from.
        if (merged.training) {
            merged.training.moodFloor = presetMoodFloorOf(preset.settings)
        }

        // The rotation entry's scenario is authoritative for which Campaign subclass runs.
        if (merged.general) merged.general.scenario = entry.scenario

        // Stamp the entry's own trainee identity into its snapshot: the snapshot rows become the
        // LIVE settings when the rotation applies them, and a stale appliedPresetTrainee inherited
        // from the last Home apply would otherwise ride along - a later single run would then
        // verify Trainee Select against the wrong trainee ON PURPOSE. (The Kotlin rotation apply
        // also overwrites these for snapshots built before the fields existed.)
        if (merged.general) {
            merged.general.appliedPresetTrainee = entry.inGameName
            merged.general.appliedPresetTraineeExcludes = (entry.excludeOutfits ?? []).join("\n")
            const deck = entry.supportDeckIndex
            merged.general.appliedRotationSupportDeckIndex = typeof deck === "number" && Number.isInteger(deck) && deck >= 1 && deck <= 10 ? deck : 0
            merged.general.appliedRotationPreferredBorrowName = typeof entry.preferredBorrowName === "string" ? entry.preferredBorrowName.trim() : ""
        }

        // Stamp the racing-drift snapshot so Game.warnOnRacingConfigDrift can flag a mismatch at
        // career start, per trainee (a silently-off mandatory flag cost a career).
        if (merged.racing) {
            let plannedRaceCount = 0
            try {
                plannedRaceCount = merged.racing.racingPlan ? JSON.parse(merged.racing.racingPlan).length : 0
            } catch {
                plannedRaceCount = 0
            }
            merged.racing.appliedRacingSnapshot = JSON.stringify({
                presetName: entry.presetKey,
                scenario: entry.scenario,
                enableRacingPlan: merged.racing.enableRacingPlan,
                enableMandatoryRacingPlan: merged.racing.enableMandatoryRacingPlan,
                plannedRaceCount,
            })
        }

        // Game.start prints this text as the run's settings block, so each slot carries its own. Empty
        // rather than the base's text when it cannot be built: a wrong block misled bug reports.
        if (merged.misc) {
            try {
                merged.misc.formattedSettingsString = formatSettingsForLog(merged)
            } catch {
                merged.misc.formattedSettingsString = ""
            }
        }

        const batch = convertSettingsToBatch(merged).filter((r) => !SNAPSHOT_DENYLIST.has(r.category) && !SNAPSHOT_KEY_DENYLIST.has(`${r.category}.${r.key}`))
        for (const r of batch) {
            rows.push({ category: `rot${i}_${r.category}`, key: r.key, value: r.value })
        }
    })

    return { rows, missing }
}