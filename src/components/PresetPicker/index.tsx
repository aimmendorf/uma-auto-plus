import React, { useContext, useMemo, useState } from "react"
import { Alert, Modal, SectionList, TextInput, TouchableOpacity, View } from "react-native"
import { BadgeCheck, Download, FlaskConical, Plus, Search, Share2, Star, ThumbsUp, Trash2, TriangleAlert, Upload, X } from "lucide-react-native"
import { Text } from "../ui/text"
import { useSafeAreaInsets } from "react-native-safe-area-context"
import { BotStateContext } from "../../context/BotStateContext"
import { useSettings } from "../../context/SettingsContext"
import { useTheme } from "../../context/ThemeContext"
import { useKeyboardHeight } from "../../hooks/useKeyboardHeight"
import { avoidAdvisoryFor, characterPresets, trainerAdvisories } from "../../data/characterPresets"
import { presetCharacter, presetOutfit, presetValidation } from "../../data/presetMeta"
import {
    deriveInGameNameFromTrainee,
    getAppliedCustomPresetId,
    MAX_IMPORT_FILE_BYTES,
    normalizePresetNameKey,
    parseAndValidateCustomPresetImport,
    reapplyOverwrittenCustomPresetIfApplied,
    serializeCustomPresetBundleExport,
    serializeCustomPresetExport,
    summarizeCustomPreset,
    toCustomPresetKey,
    utf8ByteLength,
    type CustomPreset,
    type CustomPresetImportPlan,
} from "../../lib/customPresets"
import { customPresetsStore, useCustomPresets } from "../../lib/customPresetsStore"
import { bumpSettingsRevision } from "../../lib/launchConfig"
import { logErrorWithTimestamp } from "../../lib/logger"
import { presetOutfitLabel, presetTraineeName, reconcileRotationEntriesForCustomPresets, type RotationEntry } from "../../lib/rotationSnapshots"
import { useFavoritePresets } from "../../lib/uiPrefs"
import { pickCustomPresetJsonFile, promptCustomPresetExport } from "./customPresetFiles"
import CustomPresetImportModal from "./CustomPresetImportModal"
import SaveCustomPresetModal from "./SaveCustomPresetModal"

/** Career scenarios in display order, with the short labels used on the scenario chips. */
const SCENARIOS: { name: string; short: string }[] = [
    { name: "URA Finale", short: "URA" },
    { name: "Unity Cup", short: "UC" },
    { name: "Trackblazer", short: "TB" },
    { name: "Grand Concert", short: "GC" },
    { name: "Grandmasters", short: "GM" },
]

const GREEN = "#22c55e"
const AMBER = "#eab308"
const PURPLE = "#8b5cf6"
const RED = "#ef4444"

/** Deterministic avatar background per character so the list reads consistently across opens. */
const AVATAR_COLORS = ["#7c3aed", "#2563eb", "#0891b2", "#059669", "#ca8a04", "#dc2626", "#db2777", "#9333ea"]

interface BuiltInPickerRow {
    isCustom: false
    /** The preset name, the persistence key shared by all of this row's scenario presets. */
    presetName: string
    character: string
    outfit: string
    /** The outfit as shown to the player: bracketed title, or "<variant> build". */
    outfitLabel: string
    /** Scenarios a preset exists for, in SCENARIOS order. */
    scenarios: string[]
}

interface CustomPickerRow {
    isCustom: true
    /** Namespaced external key ("custom:<id>"), collision-free with built-in names. */
    presetName: string
    customPreset: CustomPreset
    character: string
    outfit: string
    outfitLabel: string
    scenarios: string[]
}

type PickerRow = BuiltInPickerRow | CustomPickerRow

/** Advisory state of one (preset, scenario) pair, driving chip and card colors. */
type AdvisoryState = { kind: "recommend" } | { kind: "avoid"; reason: string } | { kind: "neutral" } | { kind: "missing" }

interface PresetPickerProps {
    /** Whether the picker modal is shown. */
    visible: boolean
    /** Called when the user dismisses the picker without applying. */
    onClose: () => void
    /** Called when the user applies a preset for a scenario. The caller owns the settings mutation. */
    onApply: (presetName: string, scenario: string) => void
    /** Optional picker context; hides "Save Current" when picking for rotation slots. */
    mode?: "home" | "rotation"
    /** Called when an overwrite replaces the custom preset currently applied on Home so the caller can re-apply and verify it. */
    onAppliedPresetOverwritten?: (preset: CustomPreset, reconciledRotation?: RotationEntry[]) => Promise<void> | void
}

/** Resolves the advisory state for a (trainee, scenario) pair from trainerAdvisories. */
const advisoryFor = (traineeName: string, scenario: string, exists: boolean): AdvisoryState => {
    if (!exists) return { kind: "missing" }
    const advisory = trainerAdvisories[traineeName]
    const avoid = advisory?.avoid?.find((a) => a.scenario === scenario)
    if (avoid) return { kind: "avoid", reason: avoid.reason }
    if (advisory?.recommended?.includes(scenario)) return { kind: "recommend" }
    return { kind: "neutral" }
}

/** One-line build summary for a built-in preset's scenario entry ("Stamina-first · 8 planned races"). */
const buildSummary = (presetName: string, scenario: string): string => {
    const preset = characterPresets.find((p) => p.name === presetName && p.scenario === scenario)
    if (!preset) return ""
    const parts: string[] = []
    const priority = (preset.settings as any)?.training?.statPrioritization?.[0]
    if (priority) parts.push(`${priority}-first`)
    const rawPlan = (preset.settings as any)?.racing?.racingPlan
    if (rawPlan) {
        try {
            const count = JSON.parse(rawPlan).length
            if (count > 0) parts.push(`${count} planned races`)
        } catch {
            // A malformed plan string only affects the summary line; the apply path re-parses it.
        }
    }
    return parts.join(" · ")
}

const scenarioShortLabel = (scenario: string): string => SCENARIOS.find((s) => s.name === scenario)?.short ?? scenario

/**
 * Full-screen trainee/preset picker: searchable, grouped by Favorites, Custom Presets, and built-in
 * trainees, with scenario advisory chips, validation badges, Save Current, Import/Export, and Delete.
 */
const PresetPicker: React.FC<PresetPickerProps> = ({ visible, onClose, onApply, mode = "home", onAppliedPresetOverwritten }) => {
    const { colors } = useTheme()
    const insets = useSafeAreaInsets()
    const keyboardHeight = useKeyboardHeight()
    const bsc = useContext(BotStateContext)
    const { flushAndVerifyLaunchConfig } = useSettings()
    const customPresets = useCustomPresets()

    const [query, setQuery] = useState("")
    const [expandedPreset, setExpandedPreset] = useState<string | null>(null)
    const [favorites, toggleFavorite] = useFavoritePresets()
    const [saveModalOpen, setSaveModalOpen] = useState(false)
    const [importPlan, setImportPlan] = useState<CustomPresetImportPlan | null>(null)
    const [importFileName, setImportFileName] = useState<string | undefined>(undefined)

    // Pre-fill trainee name for "Save Current" from the currently applied preset if available.
    const currentAppliedTrainee = useMemo(() => {
        try {
            const raw = bsc.settings.racing.appliedRacingSnapshot
            const parsed = typeof raw === "string" && raw ? JSON.parse(raw) : null
            if (typeof parsed?.traineeName === "string") return parsed.traineeName
            if (typeof parsed?.presetName === "string" && parsed.presetName) return presetTraineeName(parsed.presetName, customPresets)
        } catch {
            // Ignore malformed snapshot
        }
        return undefined
    }, [bsc.settings.racing.appliedRacingSnapshot, customPresets])

    // One row per built-in preset name (= per outfit), with the scenarios that name has presets for.
    const builtInRows = useMemo<BuiltInPickerRow[]>(() => {
        const byName = new Map<string, Set<string>>()
        for (const preset of characterPresets) {
            if (!byName.has(preset.name)) byName.set(preset.name, new Set())
            byName.get(preset.name)!.add(preset.scenario)
        }
        return Array.from(byName.entries())
            .map(([presetName, scenarios]) => ({
                isCustom: false as const,
                presetName,
                character: presetCharacter(presetName),
                outfit: presetOutfit(presetName),
                outfitLabel: presetOutfitLabel(presetName),
                scenarios: SCENARIOS.filter((s) => scenarios.has(s.name)).map((s) => s.name),
            }))
            .sort((a, b) => a.character.localeCompare(b.character) || a.outfit.localeCompare(b.outfit))
    }, [])

    const customRows = useMemo<CustomPickerRow[]>(() => {
        return [...customPresets]
            .sort((a, b) => normalizePresetNameKey(a.name).localeCompare(normalizePresetNameKey(b.name)) || a.scenario.localeCompare(b.scenario))
            .map((customPreset) => {
                const isUniversal = customPreset.traineeName.trim() === ""
                const character = isUniversal ? "Any Trainee" : presetCharacter(customPreset.traineeName)
                const outfit = isUniversal ? "" : presetOutfit(customPreset.traineeName)
                const outfitLabel = isUniversal ? "Universal" : outfit ? `[${outfit}]` : ""
                return {
                    isCustom: true as const,
                    presetName: toCustomPresetKey(customPreset.id),
                    customPreset,
                    character,
                    outfit,
                    outfitLabel,
                    scenarios: [customPreset.scenario],
                }
            })
    }, [customPresets])

    const sections = useMemo(() => {
        const q = query.trim().toLowerCase()
        const matchingCustom =
            q.length === 0
                ? customRows
                : customRows.filter((r) =>
                      [r.customPreset.name, r.customPreset.traineeName, r.character, r.outfit, r.outfitLabel, r.customPreset.scenario, r.customPreset.notes ?? ""].some((text) =>
                          text.toLowerCase().includes(q)
                      )
                  )
        const matchingBuiltIn =
            q.length === 0 ? builtInRows : builtInRows.filter((r) => [r.character, r.outfit, r.outfitLabel].some((text) => text.toLowerCase().includes(q)))

        // Per-preset favorites: supports both built-in preset names and "custom:<id>" keys without collision.
        const favoriteRows: PickerRow[] = [
            ...matchingCustom.filter((r) => favorites.includes(r.presetName)),
            ...matchingBuiltIn.filter((r) => favorites.includes(r.presetName)),
        ]
        const result: { title: string; data: PickerRow[] }[] = []
        if (favoriteRows.length > 0) result.push({ title: "Favorites", data: favoriteRows })
        if (matchingCustom.length > 0) result.push({ title: "Custom", data: matchingCustom })
        if (matchingBuiltIn.length > 0) result.push({ title: "All Trainees", data: matchingBuiltIn })
        return result
    }, [builtInRows, customRows, favorites, query])

    const syncAfterCustomPresetMutation = async (overwrittenPresets: readonly CustomPreset[], previousPresets: readonly CustomPreset[]) => {
        const latestCustom = customPresetsStore.getSnapshot()
        const currentSettings = bsc.settings
        const currentRotation = currentSettings.runQueue?.traineeRotation
        const rotationCheck =
            currentRotation && currentRotation.length > 0
                ? reconcileRotationEntriesForCustomPresets(currentRotation, latestCustom, previousPresets)
                : { rotation: currentRotation ?? [], changed: false }

        const appliedId = getAppliedCustomPresetId(currentSettings)
        const appliedOverwritten = appliedId ? overwrittenPresets.find((p) => p.id === appliedId) ?? null : null

        if (appliedOverwritten && onAppliedPresetOverwritten) {
            await onAppliedPresetOverwritten(appliedOverwritten, rotationCheck.changed ? rotationCheck.rotation : undefined)
            return
        }

        if (appliedOverwritten) {
            const baseWithRotation = rotationCheck.changed
                ? {
                      ...currentSettings,
                      runQueue: {
                          ...currentSettings.runQueue,
                          traineeRotation: rotationCheck.rotation,
                      },
                  }
                : currentSettings
            const { settings: reapplied } = reapplyOverwrittenCustomPresetIfApplied(baseWithRotation, [appliedOverwritten])
            const bumped = bumpSettingsRevision(reapplied)
            bsc.setSettings(bumped)
            await flushAndVerifyLaunchConfig(bumped)
            return
        }

        if (!rotationCheck.changed) return
        bsc.setSettings((prev) => {
            const prevRotation = prev.runQueue?.traineeRotation
            if (!prevRotation || prevRotation.length === 0) return prev
            const reconciled = reconcileRotationEntriesForCustomPresets(prevRotation, latestCustom, previousPresets)
            if (!reconciled.changed) return prev
            return {
                ...prev,
                runQueue: {
                    ...prev.runQueue,
                    traineeRotation: reconciled.rotation,
                },
            }
        })
    }

    const handleImportPress = async () => {
        try {
            const picked = await pickCustomPresetJsonFile()
            if (picked.error) {
                Alert.alert("File Too Large", picked.error)
                return
            }
            if (picked.canceled || picked.rawJson === undefined) return
            const latestCustom = await customPresetsStore.getAll()
            const plan = parseAndValidateCustomPresetImport(picked.rawJson, latestCustom)
            setImportFileName(picked.fileName)
            setImportPlan(plan)
        } catch (error) {
            logErrorWithTimestamp("[PresetPicker] Failed to open custom preset file:", error)
            Alert.alert("Could Not Read File", "Could not read that file. Make sure it is a valid JSON custom preset file.")
        }
    }

    const handleExportAllPress = () => {
        if (customPresets.length === 0) return
        const json = serializeCustomPresetBundleExport(customPresets, "All Custom Presets")
        if (utf8ByteLength(json) > MAX_IMPORT_FILE_BYTES) {
            Alert.alert("Export Too Large", "Your custom presets exceed the 2 MB single-file import limit even when compacted. Export presets individually instead.")
            return
        }
        promptCustomPresetExport("Export All Custom Presets", json, "all-custom-presets")
    }

    const handleExportSingle = (preset: CustomPreset) => {
        const json = serializeCustomPresetExport(preset)
        promptCustomPresetExport(`Export "${preset.name}"`, json, preset.name)
    }

    const confirmDeleteCustomPreset = async (target: CustomPreset) => {
        try {
            await customPresetsStore.delete(target.id)
            const key = toCustomPresetKey(target.id)
            if (favorites.includes(key)) {
                toggleFavorite(key)
            }
            if (expandedPreset === key) {
                setExpandedPreset(null)
            }
        } catch (error) {
            logErrorWithTimestamp("[PresetPicker] Failed to delete custom preset:", error)
            Alert.alert("Could Not Delete Preset", "Could not delete that custom preset. Try again.")
        }
    }

    const handleDeleteCustomPreset = (target: CustomPreset) => {
        Alert.alert(
            "Delete Custom Preset",
            `Delete "${target.name}"? Any Trainee Rotation entries referencing it will need a new preset.`,
            [
                { text: "Cancel", style: "cancel" },
                { text: "Delete", style: "destructive", onPress: () => { void confirmDeleteCustomPreset(target) } },
            ],
        )
    }

    const avatarColor = (character: string) => {
        let sum = 0
        for (let i = 0; i < character.length; i++) sum += character.charCodeAt(i)
        return AVATAR_COLORS[sum % AVATAR_COLORS.length]
    }

    const monogram = (character: string) =>
        character
            .split(/\s+/)
            .slice(0, 2)
            .map((word) => word[0])
            .join("")
            .toUpperCase()

    const chipColors = (state: AdvisoryState): { bg: string; fg: string } => {
        switch (state.kind) {
            case "recommend":
                return { bg: "rgba(34, 197, 94, 0.18)", fg: GREEN }
            case "avoid":
                return { bg: "rgba(234, 179, 8, 0.18)", fg: AMBER }
            case "neutral":
                return { bg: colors.muted, fg: colors.foreground }
            case "missing":
                return { bg: "transparent", fg: colors.border }
        }
    }

    const renderBuiltInScenarioCard = (row: BuiltInPickerRow, scenario: { name: string; short: string }) => {
        const exists = row.scenarios.includes(scenario.name)
        const advisory = advisoryFor(row.presetName, scenario.name, exists)
        const validation = presetValidation(row.presetName, scenario.name)
        const summary = exists ? buildSummary(row.presetName, scenario.name) : ""

        return (
            <View
                key={scenario.name}
                style={{
                    marginTop: 6,
                    padding: 10,
                    borderRadius: 8,
                    backgroundColor: colors.muted,
                    borderLeftWidth: 3,
                    borderLeftColor: advisory.kind === "recommend" ? GREEN : advisory.kind === "avoid" ? AMBER : colors.border,
                    opacity: exists ? 1 : 0.5,
                }}
            >
                <View style={{ flexDirection: "row", alignItems: "center", justifyContent: "space-between" }}>
                    <View style={{ flexDirection: "row", alignItems: "center", flex: 1 }}>
                        <Text style={{ fontSize: 14, fontWeight: "700", color: colors.foreground }}>{scenario.name}</Text>
                        {exists && (
                            <View style={{ flexDirection: "row", alignItems: "center", marginLeft: 8 }}>
                                {validation === "validated" ? <BadgeCheck size={13} color={GREEN} /> : <FlaskConical size={13} color={colors.foreground} opacity={0.6} />}
                                <Text style={{ fontSize: 11, marginLeft: 3, color: validation === "validated" ? GREEN : colors.foreground, opacity: validation === "validated" ? 1 : 0.6 }}>
                                    {validation === "validated" ? "Validated" : "Research"}
                                </Text>
                            </View>
                        )}
                    </View>
                    {exists ? (
                        <TouchableOpacity
                            onPress={() => onApply(row.presetName, scenario.name)}
                            style={{ paddingHorizontal: 14, paddingVertical: 6, backgroundColor: colors.primary, borderRadius: 6 }}
                        >
                            <Text style={{ fontSize: 12, fontWeight: "700", color: colors.background }}>Apply</Text>
                        </TouchableOpacity>
                    ) : (
                        <Text style={{ fontSize: 11, color: colors.foreground, opacity: 0.5 }}>No preset</Text>
                    )}
                </View>
                {summary.length > 0 && <Text style={{ fontSize: 12, color: colors.foreground, opacity: 0.75, marginTop: 4 }}>{summary}</Text>}
                {advisory.kind === "recommend" && (
                    <View style={{ flexDirection: "row", alignItems: "center", marginTop: 4 }}>
                        <ThumbsUp size={12} color={GREEN} style={{ marginRight: 4 }} />
                        <Text style={{ fontSize: 12, color: GREEN }}>Recommended fit</Text>
                    </View>
                )}
                {advisory.kind === "avoid" && (
                    <View style={{ flexDirection: "row", alignItems: "flex-start", marginTop: 4 }}>
                        <TriangleAlert size={12} color={AMBER} style={{ marginRight: 4, marginTop: 2 }} />
                        <Text style={{ flex: 1, fontSize: 12, color: colors.foreground, opacity: 0.85, lineHeight: 16 }}>{advisory.reason}</Text>
                    </View>
                )}
            </View>
        )
    }

    const renderCustomExpandedCard = (row: CustomPickerRow) => {
        const preset = row.customPreset
        const summary = summarizeCustomPreset(preset)
        const targetInGame = deriveInGameNameFromTrainee(preset.traineeName) || "Any Trainee (Universal)"
        const avoid = preset.traineeName.trim() ? avoidAdvisoryFor(preset.traineeName, preset.scenario) : undefined

        return (
            <View
                style={{
                    marginTop: 6,
                    padding: 10,
                    borderRadius: 8,
                    backgroundColor: colors.muted,
                    borderLeftWidth: 3,
                    borderLeftColor: avoid ? AMBER : PURPLE,
                }}
            >
                <View style={{ flexDirection: "row", alignItems: "center", justifyContent: "space-between", gap: 8 }}>
                    <View style={{ flexDirection: "row", alignItems: "center", flex: 1, flexWrap: "wrap", gap: 6 }}>
                        <Text style={{ fontSize: 14, fontWeight: "700", color: colors.foreground }}>{preset.scenario}</Text>
                        <View style={{ paddingHorizontal: 6, paddingVertical: 2, borderRadius: 4, backgroundColor: "rgba(139, 92, 246, 0.18)" }}>
                            <Text style={{ fontSize: 10, fontWeight: "700", color: PURPLE }}>Custom</Text>
                        </View>
                    </View>
                    <TouchableOpacity
                        onPress={() => onApply(row.presetName, preset.scenario)}
                        style={{ paddingHorizontal: 14, paddingVertical: 6, backgroundColor: colors.primary, borderRadius: 6 }}
                    >
                        <Text style={{ fontSize: 12, fontWeight: "700", color: colors.background }}>Apply</Text>
                    </TouchableOpacity>
                </View>

                <Text style={{ fontSize: 12, color: colors.foreground, opacity: 0.75, marginTop: 4 }}>Target: {targetInGame}</Text>
                {summary.length > 0 && <Text style={{ fontSize: 12, color: colors.foreground, opacity: 0.75, marginTop: 2 }}>{summary}</Text>}
                {preset.notes && <Text style={{ fontSize: 12, color: colors.foreground, opacity: 0.75, marginTop: 4 }}>{preset.notes}</Text>}

                {avoid && (
                    <View style={{ flexDirection: "row", alignItems: "flex-start", marginTop: 6 }}>
                        <TriangleAlert size={12} color={AMBER} style={{ marginRight: 4, marginTop: 2 }} />
                        <Text style={{ flex: 1, fontSize: 12, color: colors.foreground, opacity: 0.85, lineHeight: 16 }}>{avoid.reason}</Text>
                    </View>
                )}

                <View style={{ flexDirection: "row", gap: 8, marginTop: 10 }}>
                    <TouchableOpacity
                        onPress={() => handleExportSingle(preset)}
                        style={{
                            flexDirection: "row",
                            alignItems: "center",
                            paddingHorizontal: 10,
                            paddingVertical: 6,
                            borderRadius: 6,
                            borderWidth: 1,
                            borderColor: colors.border,
                            backgroundColor: colors.background,
                            gap: 5,
                        }}
                    >
                        <Share2 size={13} color={colors.foreground} />
                        <Text style={{ fontSize: 12, fontWeight: "600", color: colors.foreground }}>Export</Text>
                    </TouchableOpacity>
                    <TouchableOpacity
                        onPress={() => handleDeleteCustomPreset(preset)}
                        style={{
                            flexDirection: "row",
                            alignItems: "center",
                            paddingHorizontal: 10,
                            paddingVertical: 6,
                            borderRadius: 6,
                            borderWidth: 1,
                            borderColor: "rgba(239, 68, 68, 0.45)",
                            backgroundColor: "rgba(239, 68, 68, 0.1)",
                            gap: 5,
                        }}
                    >
                        <Trash2 size={13} color={RED} />
                        <Text style={{ fontSize: 12, fontWeight: "600", color: RED }}>Delete</Text>
                    </TouchableOpacity>
                </View>
            </View>
        )
    }

    const renderRow = ({ item }: { item: PickerRow }) => {
        const expanded = expandedPreset === item.presetName
        const isFavorite = favorites.includes(item.presetName)

        if (item.isCustom) {
            const preset = item.customPreset
            const advisory = preset.traineeName.trim() ? advisoryFor(preset.traineeName, preset.scenario, true) : ({ kind: "neutral" } as const)
            const { bg, fg } = chipColors(advisory)
            const traineeSubtitle = [item.character, item.outfitLabel].filter(Boolean).join(" · ")

            return (
                <View style={{ paddingHorizontal: 12, paddingVertical: 2 }}>
                    <TouchableOpacity
                        onPress={() => setExpandedPreset(expanded ? null : item.presetName)}
                        style={{
                            flexDirection: "row",
                            alignItems: "center",
                            paddingVertical: 10,
                            paddingHorizontal: 10,
                            borderRadius: 10,
                            backgroundColor: expanded ? colors.muted : "transparent",
                        }}
                    >
                        <View style={{ width: 38, height: 38, borderRadius: 19, backgroundColor: avatarColor(item.character), alignItems: "center", justifyContent: "center", marginRight: 10 }}>
                            <Text style={{ fontSize: 14, fontWeight: "700", color: "#ffffff" }}>{monogram(item.character)}</Text>
                        </View>
                        <View style={{ flex: 1, paddingRight: 8 }}>
                            <View style={{ flexDirection: "row", alignItems: "center", gap: 6 }}>
                                <Text numberOfLines={1} style={{ fontSize: 15, fontWeight: "600", color: colors.foreground, flexShrink: 1 }}>
                                    {preset.name}
                                </Text>
                                <View style={{ paddingHorizontal: 5, paddingVertical: 1, borderRadius: 4, backgroundColor: "rgba(139, 92, 246, 0.18)" }}>
                                    <Text style={{ fontSize: 10, fontWeight: "700", color: PURPLE }}>Custom</Text>
                                </View>
                            </View>
                            {traineeSubtitle.length > 0 && (
                                <Text numberOfLines={1} style={{ fontSize: 12, color: colors.foreground, opacity: 0.6 }}>
                                    {traineeSubtitle}
                                </Text>
                            )}
                        </View>
                        <View style={{ flexDirection: "row", alignItems: "center" }}>
                            <View style={{ paddingHorizontal: 6, paddingVertical: 2, borderRadius: 4, backgroundColor: bg }}>
                                <Text style={{ fontSize: 10, fontWeight: "700", color: fg }}>{scenarioShortLabel(preset.scenario)}</Text>
                            </View>
                            <TouchableOpacity onPress={() => toggleFavorite(item.presetName)} hitSlop={{ top: 8, bottom: 8, left: 8, right: 8 }} style={{ marginLeft: 8 }}>
                                <Star size={18} color={isFavorite ? AMBER : colors.border} fill={isFavorite ? AMBER : "transparent"} />
                            </TouchableOpacity>
                        </View>
                    </TouchableOpacity>
                    {expanded && <View style={{ paddingLeft: 12, paddingBottom: 8 }}>{renderCustomExpandedCard(item)}</View>}
                </View>
            )
        }

        return (
            <View style={{ paddingHorizontal: 12, paddingVertical: 2 }}>
                <TouchableOpacity
                    onPress={() => setExpandedPreset(expanded ? null : item.presetName)}
                    style={{
                        flexDirection: "row",
                        alignItems: "center",
                        paddingVertical: 10,
                        paddingHorizontal: 10,
                        borderRadius: 10,
                        backgroundColor: expanded ? colors.muted : "transparent",
                    }}
                >
                    <View style={{ width: 38, height: 38, borderRadius: 19, backgroundColor: avatarColor(item.character), alignItems: "center", justifyContent: "center", marginRight: 10 }}>
                        <Text style={{ fontSize: 14, fontWeight: "700", color: "#ffffff" }}>{monogram(item.character)}</Text>
                    </View>
                    <View style={{ flex: 1 }}>
                        <Text style={{ fontSize: 15, fontWeight: "600", color: colors.foreground }}>{item.character}</Text>
                        {item.outfitLabel.length > 0 && <Text style={{ fontSize: 12, color: colors.foreground, opacity: 0.6 }}>{item.outfitLabel}</Text>}
                    </View>
                    <View style={{ flexDirection: "row", alignItems: "center" }}>
                        {SCENARIOS.map((scenario) => {
                            const state = advisoryFor(item.presetName, scenario.name, item.scenarios.includes(scenario.name))
                            const { bg, fg } = chipColors(state)
                            return (
                                <View
                                    key={scenario.short}
                                    style={{
                                        paddingHorizontal: 6,
                                        paddingVertical: 2,
                                        borderRadius: 4,
                                        backgroundColor: bg,
                                        marginLeft: 4,
                                        borderWidth: state.kind === "missing" ? 1 : 0,
                                        borderColor: colors.border,
                                    }}
                                >
                                    <Text style={{ fontSize: 10, fontWeight: "700", color: fg }}>{scenario.short}</Text>
                                </View>
                            )
                        })}
                        <TouchableOpacity onPress={() => toggleFavorite(item.presetName)} hitSlop={{ top: 8, bottom: 8, left: 8, right: 8 }} style={{ marginLeft: 8 }}>
                            <Star size={18} color={isFavorite ? AMBER : colors.border} fill={isFavorite ? AMBER : "transparent"} />
                        </TouchableOpacity>
                    </View>
                </TouchableOpacity>
                {expanded && <View style={{ paddingLeft: 12, paddingBottom: 8 }}>{SCENARIOS.map((scenario) => renderBuiltInScenarioCard(item, scenario))}</View>}
            </View>
        )
    }

    return (
        <Modal visible={visible} animationType="slide" onRequestClose={onClose}>
            <View style={{ flex: 1, backgroundColor: colors.background, paddingTop: 40 }}>
                <View style={{ flexDirection: "row", alignItems: "center", paddingHorizontal: 16, marginBottom: 8 }}>
                    <Text style={{ flex: 1, fontSize: 20, fontWeight: "700", color: colors.foreground }}>Select Trainee</Text>
                    <TouchableOpacity onPress={onClose} hitSlop={{ top: 10, bottom: 10, left: 10, right: 10 }}>
                        <X size={22} color={colors.foreground} />
                    </TouchableOpacity>
                </View>

                <View style={{ flexDirection: "row", alignItems: "center", flexWrap: "wrap", gap: 8, paddingHorizontal: 16, marginBottom: 8 }}>
                    {mode !== "rotation" && (
                        <TouchableOpacity
                            onPress={() => setSaveModalOpen(true)}
                            style={{
                                flexDirection: "row",
                                alignItems: "center",
                                gap: 5,
                                paddingHorizontal: 10,
                                paddingVertical: 6,
                                borderRadius: 6,
                                borderWidth: 1,
                                borderColor: colors.border,
                                backgroundColor: colors.muted,
                            }}
                        >
                            <Plus size={14} color={colors.foreground} />
                            <Text style={{ fontSize: 12, fontWeight: "600", color: colors.foreground }}>Save Current</Text>
                        </TouchableOpacity>
                    )}

                    <TouchableOpacity
                        onPress={() => {
                            void handleImportPress()
                        }}
                        style={{
                            flexDirection: "row",
                            alignItems: "center",
                            gap: 5,
                            paddingHorizontal: 10,
                            paddingVertical: 6,
                            borderRadius: 6,
                            borderWidth: 1,
                            borderColor: colors.border,
                            backgroundColor: colors.muted,
                        }}
                    >
                        <Upload size={14} color={colors.foreground} />
                        <Text style={{ fontSize: 12, fontWeight: "600", color: colors.foreground }}>Import</Text>
                    </TouchableOpacity>

                    {customPresets.length > 0 && (
                        <TouchableOpacity
                            onPress={handleExportAllPress}
                            style={{
                                flexDirection: "row",
                                alignItems: "center",
                                gap: 5,
                                paddingHorizontal: 10,
                                paddingVertical: 6,
                                borderRadius: 6,
                                borderWidth: 1,
                                borderColor: colors.border,
                                backgroundColor: colors.muted,
                            }}
                        >
                            <Download size={14} color={colors.foreground} />
                            <Text style={{ fontSize: 12, fontWeight: "600", color: colors.foreground }}>Export All</Text>
                        </TouchableOpacity>
                    )}
                </View>

                <View
                    style={{
                        flexDirection: "row",
                        alignItems: "center",
                        marginHorizontal: 16,
                        marginBottom: 8,
                        paddingHorizontal: 10,
                        borderRadius: 8,
                        borderWidth: 1,
                        borderColor: colors.border,
                        backgroundColor: colors.background,
                    }}
                >
                    <Search size={16} color={colors.foreground} opacity={0.5} />
                    <TextInput
                        value={query}
                        onChangeText={setQuery}
                        placeholder="Search trainee, outfit, or custom preset..."
                        placeholderTextColor={colors.border}
                        style={{ flex: 1, paddingVertical: 8, paddingHorizontal: 8, fontSize: 14, color: colors.foreground }}
                    />
                    {query.length > 0 && (
                        <TouchableOpacity onPress={() => setQuery("")} hitSlop={{ top: 8, bottom: 8, left: 8, right: 8 }}>
                            <X size={16} color={colors.foreground} opacity={0.5} />
                        </TouchableOpacity>
                    )}
                </View>

                <SectionList
                    sections={sections}
                    keyExtractor={(item, index) => `${item.presetName}-${index}`}
                    renderItem={renderRow}
                    renderSectionHeader={({ section }) => (
                        <View style={{ flexDirection: "row", alignItems: "center", paddingHorizontal: 22, paddingTop: 10, paddingBottom: 4, backgroundColor: colors.background }}>
                            {section.title === "Favorites" && <Star size={13} color={AMBER} fill={AMBER} style={{ marginRight: 5 }} />}
                            <Text style={{ fontSize: 13, fontWeight: "700", color: colors.foreground, opacity: 0.7 }}>{section.title}</Text>
                        </View>
                    )}
                    ListEmptyComponent={
                        <View style={{ alignItems: "center", paddingTop: 40 }}>
                            <Text style={{ fontSize: 14, color: colors.foreground, opacity: 0.6 }}>No trainee matches your search.</Text>
                        </View>
                    }
                    stickySectionHeadersEnabled={false}
                    contentContainerStyle={{ paddingBottom: insets.bottom + keyboardHeight }}
                    keyboardShouldPersistTaps="handled"
                />
            </View>

            <SaveCustomPresetModal
                visible={saveModalOpen}
                existingPresets={customPresets}
                initialTraineeName={currentAppliedTrainee}
                onClose={() => setSaveModalOpen(false)}
                onSaved={(saved, previousPreset) => {
                    void syncAfterCustomPresetMutation(previousPreset ? [saved] : [], previousPreset ? [previousPreset] : [])
                    setSaveModalOpen(false)
                    setExpandedPreset(toCustomPresetKey(saved.id))
                    Alert.alert("Custom Preset Saved", `Saved "${saved.name}" (${saved.scenario}) under Custom presets.`)
                }}
            />

            <CustomPresetImportModal
                plan={importPlan}
                fileName={importFileName}
                onClose={() => {
                    setImportPlan(null)
                    setImportFileName(undefined)
                }}
                onCommitted={(result, previousPresets) => {
                    void syncAfterCustomPresetMutation(result.updatedPresets, previousPresets)
                    setImportPlan(null)
                    setImportFileName(undefined)
                }}
            />
        </Modal>
    )
}

export default React.memo(PresetPicker)