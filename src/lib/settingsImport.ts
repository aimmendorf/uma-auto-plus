import type { Settings } from "../context/BotStateContext"
import { CUSTOM_PRESET_BUNDLE_KIND, CUSTOM_PRESET_SCHEMA_VERSION, CUSTOM_PRESET_SINGLE_KIND } from "./customPresets"
import { applyMigrations, BUNDLED_DATA_KEYS, deepMerge, withBundledData } from "./settingsUtils"

export const CUSTOM_PRESET_IMPORT_MISROUTE_MESSAGE = "This file is a custom preset export, not a full settings file. Import it from Select Trainee > Import."

export function isCustomPresetMisrouteError(error: unknown): boolean {
    return error instanceof Error && error.message === CUSTOM_PRESET_IMPORT_MISROUTE_MESSAGE
}

/** The true outcome of a settings import: the player must be able to tell these apart (see docs/UI_TRUTHFULNESS.md rule 3). */
export type ImportSettingsOutcome = "success" | "partial" | "failure"

/** A single profile as read from or written to the settings file / database. */
export interface ImportedProfile {
    name: string
    settings: any
}

/** The structured result of an import: a player-safe summary, never raw error text (docs/UI_TRUTHFULNESS.md rule 4). */
export interface ImportSettingsResult {
    outcome: ImportSettingsOutcome
    message: string
    profilesImported: number
}

/**
 * Dependencies `performSettingsImport` needs, injected so the import sequencing and failure handling
 * are testable without a live database, file system, or React context (same shape as
 * `LaunchBarrierDeps` in `lib/launchConfig.ts`).
 */
export interface SettingsImportDeps {
    /** Read and parse the settings file. Throws on a missing, unreadable, or malformed file. */
    readFile: () => Promise<{ settings: Settings; profiles?: ImportedProfile[] }>
    /** Persist the imported `Settings` object durably. Throws on failure; must not have touched profiles yet. */
    saveSettings: (settings: Settings) => Promise<void>
    /** Apply the imported `Settings` object to in-memory app state. Called only after `saveSettings` succeeds. */
    applySettings: (settings: Settings) => void
    /**
     * Whether a profile is currently active, to decide whether to point the active-profile pointer at the
     * import. Read before `saveSettings` runs: the imported file's `misc.currentProfileName` is always the
     * export's stripped-empty default, so calling this after `saveSettings` has already overwritten the
     * real prior value would always read back false.
     */
    hasActiveProfile: () => Promise<boolean>
    /**
     * Atomically replace every stored profile with `profiles`. Must leave the previous profiles exactly as
     * they were on failure (a single transaction, or an equivalent write-then-delete ordering that never
     * leaves zero profiles visible).
     */
    replaceAllProfiles: (profiles: ImportedProfile[]) => Promise<void>
    /** Point the active-profile pointer at `name`. Best-effort: a failure here does not change the outcome. */
    setActiveProfileName: (name: string) => Promise<void>
}

/**
 * Imports a settings file: read it, save the settings, then replace profiles if the file has any.
 * Returns a structured result instead of a bare boolean so the caller can show the player the true
 * outcome (success, partial, or failure) instead of always claiming success.
 *
 * Order matters: settings are only applied to app state after they are durably saved, and profiles are
 * only touched after settings succeed, through `replaceAllProfiles`, which the caller must implement so
 * a failure there leaves the previous profiles intact.
 */
export async function performSettingsImport(deps: SettingsImportDeps): Promise<ImportSettingsResult> {
    let loaded: { settings: Settings; profiles?: ImportedProfile[] }
    try {
        loaded = await deps.readFile()
    } catch {
        return { outcome: "failure", message: "Could not read that file. Make sure it is a UMA Auto+ settings export.", profilesImported: 0 }
    }

    // Captured before saveSettings writes the imported settings, which always carry a stripped-empty
    // currentProfileName: reading this any later would always see "no profile active", regardless of
    // what was actually active before the import.
    let wasProfileActiveBefore = false
    try {
        wasProfileActiveBefore = await deps.hasActiveProfile()
    } catch {
        wasProfileActiveBefore = false
    }

    try {
        await deps.saveSettings(loaded.settings)
    } catch {
        return { outcome: "failure", message: "Could not save the imported settings. Your previous settings were not changed.", profilesImported: 0 }
    }
    deps.applySettings(loaded.settings)

    const profiles = loaded.profiles
    if (!profiles || !Array.isArray(profiles) || profiles.length === 0) {
        return { outcome: "success", message: "Settings imported.", profilesImported: 0 }
    }

    try {
        await deps.replaceAllProfiles(profiles)
    } catch {
        return {
            outcome: "partial",
            message: "Settings imported, but your saved profiles could not be replaced and were left unchanged.",
            profilesImported: 0,
        }
    }

    if (wasProfileActiveBefore) {
        try {
            await deps.setActiveProfileName(profiles[0].name)
        } catch {
            // Best-effort pointer update: the profiles themselves are already safely imported either way.
        }
    }

    return {
        outcome: "success",
        message: `Settings imported with ${profiles.length} profile${profiles.length === 1 ? "" : "s"}.`,
        profilesImported: profiles.length,
    }
}

const PREVIEW_SKIPPED_KEYS = new Set([
    ...BUNDLED_DATA_KEYS.map(([category, key]) => `${category}.${key}`),
    "misc.formattedSettingsString",
    "misc.currentProfileName",
    "discord.discordToken",
    "debug.hostInputPairingCode",
])

const isPlainObject = (value: unknown): value is Record<string, any> => Boolean(value) && typeof value === "object" && !Array.isArray(value)

/** Deep equality (recurses objects/arrays) so preview detects real value changes, not reference identity. */
const deepEqual = (a: any, b: any): boolean => {
    if (a === b) return true
    if (a == null || b == null || typeof a !== typeof b) return false

    if (Array.isArray(a) || Array.isArray(b)) {
        return Array.isArray(a) && Array.isArray(b) && a.length === b.length && a.every((item, i) => deepEqual(item, b[i]))
    }

    if (typeof a === "object" && typeof b === "object") {
        const keysA = Object.keys(a).filter((k) => a[k] !== undefined).sort()
        const keysB = Object.keys(b).filter((k) => b[k] !== undefined).sort()
        return keysA.length === keysB.length && keysA.every((key) => keysB.includes(key) && deepEqual(a[key], b[key]))
    }

    return false
}

/**
 * Normalizes a parsed settings export the same way `useSettingsManager.importSettings` does:
 * strips `profiles`, merges onto a deep clone of `defaults` so live singletons are never mutated,
 * runs migrations, preserves live bundled datasets, and keeps live secrets (`discordToken`,
 * `hostInputPairingCode`) untouched.
 */
export function prepareSettingsForImport(rawParsed: unknown, defaults: Settings, current: Settings): { settings: Settings; profileCount: number } {
    if (!isPlainObject(rawParsed)) {
        throw new Error("Settings file must contain a JSON object.")
    }

    const isBareCustomPreset =
        rawParsed.kind === undefined &&
        rawParsed.schemaVersion === CUSTOM_PRESET_SCHEMA_VERSION &&
        typeof rawParsed.name === "string" &&
        typeof rawParsed.scenario === "string" &&
        isPlainObject(rawParsed.overrides)
    if (rawParsed.kind === CUSTOM_PRESET_SINGLE_KIND || rawParsed.kind === CUSTOM_PRESET_BUNDLE_KIND || isBareCustomPreset) {
        throw new Error(CUSTOM_PRESET_IMPORT_MISROUTE_MESSAGE)
    }

    const { profiles, ...settingsPayload } = rawParsed
    const profileCount = Array.isArray(profiles) ? profiles.length : 0

    // Deep-clone defaults so applyMigrations cannot mutate shared category objects on defaultSettings.
    const clonedDefaults = JSON.parse(JSON.stringify(defaults)) as Settings
    const merged = deepMerge(clonedDefaults, settingsPayload as Partial<Settings>)
    const { settings: migrated } = applyMigrations(merged)
    const prepared = withBundledData(migrated, current)

    if (isPlainObject(prepared.discord)) {
        prepared.discord = {
            ...prepared.discord,
            discordToken: current.discord?.discordToken ?? "",
        }
    }
    if (isPlainObject(prepared.debug)) {
        prepared.debug = {
            ...prepared.debug,
            hostInputPairingCode: current.debug?.hostInputPairingCode ?? "",
        }
    }

    return { settings: prepared, profileCount }
}

/**
 * Diffs two `Settings` objects for Import Settings Preview, skipping bundled reference datasets,
 * transient display/profile fields, and secret credentials so they never render in plaintext or
 * appear as false wipe diffs.
 */
export function compareImportedSettings(current: Settings, imported: Settings): { category: string; key: string; oldValue: any; newValue: any }[] {
    const changes: { category: string; key: string; oldValue: any; newValue: any }[] = []

    for (const category of Object.keys(imported) as (keyof Settings)[]) {
        const currentCategory: unknown = current[category]
        const importedCategory: unknown = imported[category]

        if (!isPlainObject(currentCategory) || !isPlainObject(importedCategory)) continue

        for (const key of Object.keys(importedCategory)) {
            if (PREVIEW_SKIPPED_KEYS.has(`${String(category)}.${key}`)) {
                continue
            }

            const currentValue = currentCategory[key]
            const importedValue = importedCategory[key]

            if (!deepEqual(currentValue, importedValue)) {
                changes.push({ category, key, oldValue: currentValue, newValue: importedValue })
            }
        }
    }

    return changes
}
