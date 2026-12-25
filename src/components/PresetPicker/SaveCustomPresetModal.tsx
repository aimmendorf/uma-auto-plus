import React, { useContext, useEffect, useMemo, useRef, useState } from "react"
import { Alert, Modal, ScrollView, TextInput, TouchableOpacity, View } from "react-native"
import { AlertTriangle, Check, Search, X } from "lucide-react-native"
import { useSafeAreaInsets } from "react-native-safe-area-context"
import { Text } from "../ui/text"
import { BotStateContext } from "../../context/BotStateContext"
import { useTheme } from "../../context/ThemeContext"
import { useKeyboardHeight } from "../../hooks/useKeyboardHeight"
import characterOutfitsData from "../../data/character_outfits.json"
import {
    buildCustomPresetFromSettings,
    canonicalBaseTraineeName,
    CAREER_SCENARIOS,
    MAX_PRESET_NAME_LENGTH,
    MAX_PRESET_NOTES_LENGTH,
    normalizePresetNameKey,
    type CareerScenario,
    type CharacterOutfitRecord,
    type CustomPreset,
} from "../../lib/customPresets"
import { customPresetsStore } from "../../lib/customPresetsStore"
import { logErrorWithTimestamp } from "../../lib/logger"

const AMBER = "#eab308"
const RED = "#ef4444"

interface TraineeOption {
    value: string
    label: string
    searchKey: string
}

const ALL_TRAINEE_OPTIONS: TraineeOption[] = (() => {
    const options: TraineeOption[] = [
        { value: "", label: "Any Trainee (Universal)", searchKey: "any trainee universal generic all" },
    ]
    const records = Object.values(characterOutfitsData as Record<string, CharacterOutfitRecord>).sort((a, b) => a.name.localeCompare(b.name))
    for (const rec of records) {
        const baseName = canonicalBaseTraineeName(rec.name)
        const sortedOutfits = [...rec.outfits].sort((a, b) => a.cardId - b.cardId)
        const baseTitle = sortedOutfits[0]?.title
        options.push({
            value: baseName,
            label: baseTitle ? `${baseName} (Base · [${baseTitle}])` : baseName,
            searchKey: `${baseName} ${rec.name} ${baseTitle ?? ""} base`.toLowerCase(),
        })
        for (let i = 1; i < sortedOutfits.length; i++) {
            const title = sortedOutfits[i].title
            const val = `${baseName} (${title})`
            options.push({
                value: val,
                label: `${baseName} · [${title}]`,
                searchKey: `${baseName} ${rec.name} ${title}`.toLowerCase(),
            })
        }
    }
    return options
})()

interface SaveCustomPresetModalProps {
    visible: boolean
    existingPresets: readonly CustomPreset[]
    initialTraineeName?: string
    onClose: () => void
    onSaved: (preset: CustomPreset, previousPreset: CustomPreset | null) => void
}

const SaveCustomPresetModal: React.FC<SaveCustomPresetModalProps> = ({ visible, existingPresets, initialTraineeName, onClose, onSaved }) => {
    const { colors } = useTheme()
    const insets = useSafeAreaInsets()
    const keyboardHeight = useKeyboardHeight()
    const bsc = useContext(BotStateContext)

    const initialScenario: CareerScenario = (CAREER_SCENARIOS as readonly string[]).includes(bsc.settings.general.scenario) ? (bsc.settings.general.scenario as CareerScenario) : "Grandmasters"

    const [name, setName] = useState("")
    const [traineeName, setTraineeName] = useState("")
    const [traineeQuery, setTraineeQuery] = useState("")
    const [scenario, setScenario] = useState<CareerScenario>(initialScenario)
    const [notes, setNotes] = useState("")
    const [includeSupportAndScenario, setIncludeSupportAndScenario] = useState(false)
    const [isSaving, setIsSaving] = useState(false)

    const wasVisibleRef = useRef(false)

    useEffect(() => {
        if (visible && !wasVisibleRef.current) {
            const nextScenario: CareerScenario = (CAREER_SCENARIOS as readonly string[]).includes(bsc.settings.general.scenario) ? (bsc.settings.general.scenario as CareerScenario) : "Grandmasters"
            setName("")
            setTraineeName(initialTraineeName?.trim() || "")
            setTraineeQuery("")
            setScenario(nextScenario)
            setNotes("")
            setIncludeSupportAndScenario(false)
            setIsSaving(false)
        }
        wasVisibleRef.current = visible
    }, [visible, bsc.settings.general.scenario, initialTraineeName])

    const filteredTrainees = useMemo(() => {
        const q = traineeQuery.trim().toLowerCase()
        if (!q) {
            const defaults = ALL_TRAINEE_OPTIONS.slice(0, 12)
            if (traineeName && !defaults.some((opt) => opt.value === traineeName)) {
                const selectedOption = ALL_TRAINEE_OPTIONS.find((opt) => opt.value === traineeName)
                if (selectedOption) {
                    return [defaults[0], selectedOption, ...defaults.slice(1)]
                }
            }
            return defaults
        }
        return ALL_TRAINEE_OPTIONS.filter((opt) => opt.searchKey.includes(q)).slice(0, 20)
    }, [traineeQuery, traineeName])

    const matchingExisting = useMemo(() => {
        const key = normalizePresetNameKey(name)
        if (!key) return null
        return existingPresets.find((p) => normalizePresetNameKey(p.name) === key && p.scenario === scenario) ?? null
    }, [name, scenario, existingPresets])

    const preview = useMemo(() => {
        if (!name.trim()) return null
        return buildCustomPresetFromSettings(bsc.settings, {
            id: matchingExisting?.id,
            name,
            traineeName,
            scenario,
            notes: notes.trim() ? notes : undefined,
            includeSupportAndScenarioOverrides: includeSupportAndScenario,
        })
    }, [bsc.settings, matchingExisting, name, traineeName, scenario, notes, includeSupportAndScenario])

    const canSave = Boolean(preview?.preset && preview.validation.ok && !isSaving)

    const commitSave = async (presetToSave: CustomPreset) => {
        setIsSaving(true)
        try {
            const previousPreset = matchingExisting
            const finalPreset: CustomPreset = previousPreset
                ? {
                      ...presetToSave,
                      id: previousPreset.id,
                      createdAt: previousPreset.createdAt,
                      updatedAt: new Date().toISOString(),
                  }
                : presetToSave
            const saved = await customPresetsStore.save(finalPreset)
            onSaved(saved, previousPreset)
        } catch (err) {
            logErrorWithTimestamp("[SaveCustomPresetModal] Failed to save custom preset:", err)
            Alert.alert("Save Failed", err instanceof Error && err.message ? err.message : "Could not save custom preset.")
        } finally {
            setIsSaving(false)
        }
    }

    const handleSavePress = () => {
        if (!preview?.preset || !preview.validation.ok) return
        const presetToSave = preview.preset
        if (matchingExisting) {
            const targetChanged = matchingExisting.traineeName !== presetToSave.traineeName
            const oldTarget = matchingExisting.traineeName || "Any Trainee (Universal)"
            const newTarget = presetToSave.traineeName || "Any Trainee (Universal)"
            const targetNote = targetChanged
                ? presetToSave.traineeName.trim() === ""
                    ? `\n\nTarget will change from ${oldTarget} to ${newTarget}. Linked Trainee Rotation slots will keep their current In-Game Name.`
                    : `\n\nTarget will change from ${oldTarget} to ${newTarget}. Linked Trainee Rotation slots will also update.`
                : ""
            Alert.alert(
                "Overwrite Existing Custom Preset?",
                `A custom preset named "${matchingExisting.name}" for ${scenario} already exists. Overwriting replaces its saved settings while keeping its Trainee Rotation links and favorite status.${targetNote}`,
                [
                    { text: "Cancel", style: "cancel" },
                    {
                        text: "Overwrite",
                        style: "destructive",
                        onPress: () => {
                            void commitSave(presetToSave)
                        },
                    },
                ]
            )
            return
        }
        void commitSave(presetToSave)
    }

    return (
        <Modal visible={visible} animationType="slide" onRequestClose={onClose}>
            <View style={{ flex: 1, backgroundColor: colors.background, paddingTop: Math.max(40, insets.top + 10) }}>
                <View style={{ flexDirection: "row", alignItems: "center", paddingHorizontal: 16, paddingBottom: 10, borderBottomWidth: 1, borderBottomColor: colors.border }}>
                    <Text style={{ flex: 1, fontSize: 18, fontWeight: "700", color: colors.foreground }}>Save Current Settings</Text>
                    <TouchableOpacity onPress={onClose} hitSlop={{ top: 10, bottom: 10, left: 10, right: 10 }}>
                        <X size={22} color={colors.foreground} />
                    </TouchableOpacity>
                </View>

                <ScrollView style={{ flex: 1 }} contentContainerStyle={{ padding: 16, paddingBottom: insets.bottom + keyboardHeight + 24 }} keyboardShouldPersistTaps="handled">
                    <Text style={{ fontSize: 12, color: colors.foreground, opacity: 0.7, marginBottom: 12, lineHeight: 17 }}>
                        Saves your current gameplay settings (training, stat targets, racing, skill plans, character events, and scenario overrides) as a portable custom preset. Device timing,
                        Discord, Debug, and Run Queue settings are never included.
                    </Text>

                    <Text style={{ fontSize: 13, fontWeight: "600", color: colors.foreground, marginBottom: 6 }}>Preset Name</Text>
                    <TextInput
                        value={name}
                        onChangeText={setName}
                        maxLength={MAX_PRESET_NAME_LENGTH}
                        placeholder="e.g. Mile Ace Build"
                        placeholderTextColor={colors.border}
                        style={{
                            borderWidth: 1,
                            borderColor: colors.border,
                            borderRadius: 8,
                            paddingHorizontal: 12,
                            paddingVertical: 10,
                            fontSize: 14,
                            color: colors.foreground,
                            backgroundColor: colors.muted,
                            marginBottom: 14,
                        }}
                    />

                    <Text style={{ fontSize: 13, fontWeight: "600", color: colors.foreground, marginBottom: 6 }}>Scenario</Text>
                    <View style={{ flexDirection: "row", flexWrap: "wrap", gap: 6, marginBottom: 14 }}>
                        {CAREER_SCENARIOS.map((sc) => {
                            const selected = sc === scenario
                            return (
                                <TouchableOpacity
                                    key={sc}
                                    onPress={() => setScenario(sc)}
                                    style={{
                                        paddingHorizontal: 10,
                                        paddingVertical: 7,
                                        borderRadius: 6,
                                        borderWidth: 1,
                                        borderColor: selected ? colors.primary : colors.border,
                                        backgroundColor: selected ? colors.primary : colors.muted,
                                    }}
                                >
                                    <Text style={{ fontSize: 12, fontWeight: "600", color: selected ? colors.background : colors.foreground }}>{sc}</Text>
                                </TouchableOpacity>
                            )
                        })}
                    </View>

                    <Text style={{ fontSize: 13, fontWeight: "600", color: colors.foreground, marginBottom: 4 }}>Trainee & Outfit</Text>
                    <Text style={{ fontSize: 12, color: colors.foreground, opacity: 0.65, marginBottom: 6 }}>Selected: {traineeName ? traineeName : "Any Trainee (Universal)"}</Text>
                    <View
                        style={{
                            flexDirection: "row",
                            alignItems: "center",
                            borderWidth: 1,
                            borderColor: colors.border,
                            borderRadius: 8,
                            paddingHorizontal: 10,
                            backgroundColor: colors.muted,
                            marginBottom: 8,
                        }}
                    >
                        <Search size={15} color={colors.foreground} opacity={0.5} />
                        <TextInput
                            value={traineeQuery}
                            onChangeText={setTraineeQuery}
                            placeholder="Search trainee or outfit..."
                            placeholderTextColor={colors.border}
                            style={{ flex: 1, paddingVertical: 8, paddingHorizontal: 8, fontSize: 13, color: colors.foreground }}
                        />
                        {traineeQuery.length > 0 && (
                            <TouchableOpacity onPress={() => setTraineeQuery("")} hitSlop={{ top: 8, bottom: 8, left: 8, right: 8 }}>
                                <X size={15} color={colors.foreground} opacity={0.5} />
                            </TouchableOpacity>
                        )}
                    </View>

                    <View
                        style={{
                            borderWidth: 1,
                            borderColor: colors.border,
                            borderRadius: 8,
                            maxHeight: 190,
                            marginBottom: 14,
                            overflow: "hidden",
                        }}
                    >
                        <ScrollView nestedScrollEnabled keyboardShouldPersistTaps="handled">
                            {filteredTrainees.map((opt) => {
                                const selected = traineeName === opt.value
                                return (
                                    <TouchableOpacity
                                        key={opt.value || "__universal__"}
                                        onPress={() => setTraineeName(opt.value)}
                                        style={{
                                            flexDirection: "row",
                                            alignItems: "center",
                                            paddingHorizontal: 10,
                                            paddingVertical: 8,
                                            backgroundColor: selected ? colors.muted : "transparent",
                                            borderBottomWidth: 1,
                                            borderBottomColor: colors.border,
                                        }}
                                    >
                                        <Text style={{ flex: 1, fontSize: 13, color: colors.foreground, fontWeight: selected ? "700" : "400" }}>{opt.label}</Text>
                                        {selected && <Check size={16} color={colors.primary} />}
                                    </TouchableOpacity>
                                )
                            })}
                        </ScrollView>
                    </View>

                    <Text style={{ fontSize: 13, fontWeight: "600", color: colors.foreground, marginBottom: 6 }}>Notes (optional)</Text>
                    <TextInput
                        value={notes}
                        onChangeText={setNotes}
                        maxLength={MAX_PRESET_NOTES_LENGTH}
                        multiline
                        placeholder="Short build notes (max 280 chars)"
                        placeholderTextColor={colors.border}
                        style={{
                            borderWidth: 1,
                            borderColor: colors.border,
                            borderRadius: 8,
                            paddingHorizontal: 12,
                            paddingVertical: 8,
                            minHeight: 60,
                            fontSize: 13,
                            color: colors.foreground,
                            backgroundColor: colors.muted,
                            textAlignVertical: "top",
                            marginBottom: 14,
                        }}
                    />

                    <TouchableOpacity
                        onPress={() => setIncludeSupportAndScenario((prev) => !prev)}
                        style={{
                            flexDirection: "row",
                            alignItems: "center",
                            paddingVertical: 8,
                            marginBottom: 12,
                        }}
                    >
                        <View
                            style={{
                                width: 20,
                                height: 20,
                                borderRadius: 4,
                                borderWidth: 1.5,
                                borderColor: includeSupportAndScenario ? colors.primary : colors.border,
                                backgroundColor: includeSupportAndScenario ? colors.primary : "transparent",
                                alignItems: "center",
                                justifyContent: "center",
                                marginRight: 10,
                            }}
                        >
                            {includeSupportAndScenario && <Check size={14} color={colors.background} />}
                        </View>
                        <Text style={{ flex: 1, fontSize: 13, color: colors.foreground }}>Include current support & scenario event overrides</Text>
                    </TouchableOpacity>

                    {matchingExisting && (
                        <View
                            style={{
                                flexDirection: "row",
                                alignItems: "flex-start",
                                padding: 10,
                                borderRadius: 8,
                                backgroundColor: "rgba(234, 179, 8, 0.15)",
                                borderLeftWidth: 3,
                                borderLeftColor: AMBER,
                                marginBottom: 10,
                            }}
                        >
                            <AlertTriangle size={15} color={AMBER} style={{ marginRight: 6, marginTop: 2 }} />
                            <Text style={{ flex: 1, fontSize: 12, color: colors.foreground, lineHeight: 16 }}>
                                A custom preset named &quot;{matchingExisting.name}&quot; for {scenario} already exists. Saving will ask before overwriting it.
                            </Text>
                        </View>
                    )}

                    {preview && preview.validation.errors.length > 0 && (
                        <View
                            style={{
                                padding: 10,
                                borderRadius: 8,
                                backgroundColor: "rgba(239, 68, 68, 0.14)",
                                borderLeftWidth: 3,
                                borderLeftColor: RED,
                                marginBottom: 10,
                            }}
                        >
                            <Text style={{ fontSize: 12, fontWeight: "700", color: RED, marginBottom: 4 }}>Cannot save — {preview.validation.errors.length} validation error(s):</Text>
                            {preview.validation.errors.map((err, idx) => (
                                <Text key={idx} style={{ fontSize: 12, color: colors.foreground, marginTop: 2 }}>
                                    • {err.path ? `${err.path}: ` : ""}
                                    {err.message}
                                </Text>
                            ))}
                        </View>
                    )}

                    {preview && preview.validation.warnings.length > 0 && (
                        <View
                            style={{
                                padding: 10,
                                borderRadius: 8,
                                backgroundColor: "rgba(234, 179, 8, 0.14)",
                                borderLeftWidth: 3,
                                borderLeftColor: AMBER,
                                marginBottom: 10,
                            }}
                        >
                            <Text style={{ fontSize: 12, fontWeight: "700", color: AMBER, marginBottom: 4 }}>Warnings ({preview.validation.warnings.length}):</Text>
                            {preview.validation.warnings.map((warn, idx) => (
                                <Text key={idx} style={{ fontSize: 12, color: colors.foreground, marginTop: 2 }}>
                                    • {warn.message}
                                </Text>
                            ))}
                        </View>
                    )}

                    <View style={{ flexDirection: "row", gap: 10, marginTop: 8 }}>
                        <TouchableOpacity
                            onPress={onClose}
                            style={{
                                flex: 1,
                                paddingVertical: 11,
                                borderRadius: 8,
                                borderWidth: 1,
                                borderColor: colors.border,
                                alignItems: "center",
                            }}
                        >
                            <Text style={{ fontSize: 14, fontWeight: "600", color: colors.foreground }}>Cancel</Text>
                        </TouchableOpacity>
                        <TouchableOpacity
                            onPress={handleSavePress}
                            disabled={!canSave}
                            style={{
                                flex: 1,
                                paddingVertical: 11,
                                borderRadius: 8,
                                backgroundColor: colors.primary,
                                opacity: canSave ? 1 : 0.45,
                                alignItems: "center",
                            }}
                        >
                            <Text style={{ fontSize: 14, fontWeight: "700", color: colors.background }}>{isSaving ? "Saving..." : matchingExisting ? "Overwrite Preset" : "Save Preset"}</Text>
                        </TouchableOpacity>
                    </View>
                </ScrollView>
            </View>
        </Modal>
    )
}

export default SaveCustomPresetModal