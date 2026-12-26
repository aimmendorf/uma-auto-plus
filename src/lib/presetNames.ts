import { characterPresets } from "../data/characterPresets"
import { presetCharacter, presetOutfit } from "../data/presetMeta"

// Preset-name parsing and the player-facing outfit text. Imports no other lib module, so settingsUtils
// and rotationSnapshots can both use it without importing each other.

/**
 * Preset names read "Character" or "Character (Suffix)". Usually the suffix is an OUTFIT
 * ("El Condor Pasa (Kukulkan Warrior)"), which the Trainee Select banner renders as
 * "[Kukulkan Warrior] El Condor Pasa". Build variants are NOT outfits: no "[Legacy Farm]" banner
 * exists in-game, and deriving one as an OCR target makes the navigator scan the entire roster,
 * find nothing above the match threshold, and stop the queue. These suffixes belong to removed
 * build-variant presets that saved settings may still name, so they read as a build, never as an
 * outfit. Keep this set in sync with any future non-outfit suffix presets.
 */
const NON_OUTFIT_SUFFIXES = new Set(["Legacy Farm", "Blue Farm"])

/** Splits a preset name into base character name and outfit (absent for plain/variant names). */
export function parsePresetName(presetName: string): { base: string; outfit?: string } {
    const m = presetName.match(/^(.*?)\s*\(([^)]*)\)\s*$/)
    if (!m) return { base: presetName.trim() }
    const suffix = m[2].trim()
    return NON_OUTFIT_SUFFIXES.has(suffix) ? { base: m[1].trim() } : { base: m[1].trim(), outfit: suffix }
}

/** Minimal custom-preset metadata shape usable by presetNames.ts and rotationSnapshots.ts without circular deps. */
export interface CustomPresetRef {
    id: string
    name: string
    traineeName: string
    scenario: string
}

export const CUSTOM_PRESET_KEY_PREFIX = "custom:" as const

/** Encodes a custom preset ID into its collision-free external preset key ("custom:<id>"). */
export function toCustomPresetKey(id: string): string {
    return `${CUSTOM_PRESET_KEY_PREFIX}${id}`
}

/** True when `key` is a namespaced custom preset key ("custom:<non-empty-id>"). */
export function isCustomPresetKey(key: string | null | undefined): key is string {
    return typeof key === "string" && key.startsWith(CUSTOM_PRESET_KEY_PREFIX) && key.length > CUSTOM_PRESET_KEY_PREFIX.length
}

/** Extracts the raw custom preset ID from a "custom:<id>" key, or null for built-in/blank keys. */
export function parseCustomPresetId(key: string | null | undefined): string | null {
    return isCustomPresetKey(key) ? key.slice(CUSTOM_PRESET_KEY_PREFIX.length) : null
}

/**
 * The canonical in-game trainee identity for a preset key:
 * - For a custom preset key ("custom:<id>"), resolves `custom.traineeName`, or "" if missing/deleted.
 * - For a built-in preset display name, returns the preset's explicit `traineeName` when set,
 *   otherwise the display name unchanged.
 */
export function presetTraineeName(presetKey: string, customPresets?: readonly CustomPresetRef[]): string {
    const customId = parseCustomPresetId(presetKey)
    if (customId !== null) {
        return customPresets?.find((p) => p.id === customId)?.traineeName ?? ""
    }
    return characterPresets.find((p) => p.name === presetKey)?.traineeName ?? presetKey
}

/**
 * The outfit text a player sees for a preset: "[Rouge Caroler]" or "[MB-19890425]" as the game
 * titles the card, "<Suffix> build" for a build variant, "" when no outfit is known.
 */
export function presetOutfitLabel(presetKey: string, customPresets?: readonly CustomPresetRef[]): string {
    const customId = parseCustomPresetId(presetKey)
    if (customId !== null) {
        const trainee = customPresets?.find((p) => p.id === customId)?.traineeName
        if (!trainee) return ""
        const outfit = presetOutfit(trainee)
        return outfit ? `[${outfit}]` : ""
    }
    const outfit = presetOutfit(presetKey)
    if (!outfit) return ""
    const hasSuffix = /\([^)]*\)\s*$/.test(presetKey)
    return hasSuffix && !parsePresetName(presetTraineeName(presetKey)).outfit ? `${outfit} build` : `[${outfit}]`
}

/** "[Outfit] · Scenario" under a preset's character name; either part is dropped when unknown. */
export function presetSubtitle(presetKey: string, scenario: string, customPresets?: readonly CustomPresetRef[]): string {
    return [presetOutfitLabel(presetKey, customPresets), scenario].filter(Boolean).join(" · ")
}

/**
 * Player-facing summary line for a preset, never exposing raw "custom:<id>" keys:
 * - Built-in: "Character · [Outfit] · Scenario"
 * - Custom (resolved): "<name> · Custom · <scenario>"
 * - Custom (no lookup list supplied): "<fallbackName> · Custom · <scenario>"
 * - Orphaned/deleted custom: "<fallbackName> · Deleted custom preset · <scenario>"
 */
export function presetLine(presetKey: string, scenario: string, customPresets?: readonly CustomPresetRef[], fallbackName?: string): string {
    const customId = parseCustomPresetId(presetKey)
    if (customId !== null) {
        const label = fallbackName?.trim() || "Custom preset"
        if (customPresets === undefined) {
            return [label, "Custom", scenario].filter(Boolean).join(" · ")
        }
        const custom = customPresets.find((p) => p.id === customId)
        if (custom) {
            return [custom.name, "Custom", scenario || custom.scenario].filter(Boolean).join(" · ")
        }
        return [label, "Deleted custom preset", scenario].filter(Boolean).join(" · ")
    }
    return [presetCharacter(presetKey), presetSubtitle(presetKey, scenario)].filter(Boolean).join(" · ")
}
