import React, { useEffect, useMemo, useState } from "react"
import { Alert, Modal, ScrollView, TouchableOpacity, View } from "react-native"
import { AlertCircle, AlertTriangle, X } from "lucide-react-native"
import { useSafeAreaInsets } from "react-native-safe-area-context"
import { Text } from "../ui/text"
import { useTheme } from "../../context/ThemeContext"
import { deriveInGameNameFromTrainee, summarizeCustomPreset, type ConflictResolution, type CustomPreset, type CustomPresetImportPlan, type ImportResolution } from "../../lib/customPresets"
import { customPresetsStore, type CommitImportResult } from "../../lib/customPresetsStore"
import { logErrorWithTimestamp } from "../../lib/logger"

const AMBER = "#eab308"
const RED = "#ef4444"
const MAX_DIFF_ROWS = 8

interface CustomPresetImportModalProps {
    plan: CustomPresetImportPlan | null
    fileName?: string
    onClose: () => void
    onCommitted: (result: CommitImportResult, previousPresets: readonly CustomPreset[]) => void
}

const CustomPresetImportModal: React.FC<CustomPresetImportModalProps> = ({ plan, fileName, onClose, onCommitted }) => {
    const { colors } = useTheme()
    const insets = useSafeAreaInsets()
    const [resolutions, setResolutions] = useState<Record<number, ImportResolution>>({})
    const [isCommitting, setIsCommitting] = useState(false)

    useEffect(() => {
        if (!plan) {
            setResolutions({})
            setIsCommitting(false)
            return
        }
        const initial: Record<number, ImportResolution> = {}
        for (const entry of plan.entries) {
            initial[entry.index] = entry.defaultResolution
        }
        setResolutions(initial)
        setIsCommitting(false)
    }, [plan])

    const summary = useMemo(() => {
        if (!plan) return { total: 0, newCount: 0, conflictCount: 0, warningCount: 0, errorCount: 0, activeWrites: 0 }
        const errorCount = plan.globalErrors.length + plan.entries.reduce((sum, e) => sum + e.errors.length, 0)
        const warningCount = plan.entries.reduce((sum, e) => sum + e.warnings.length, 0)
        const conflictCount = plan.entries.filter((e) => e.conflict !== null).length
        const newCount = plan.entries.length - conflictCount
        const activeWrites = plan.entries.filter((e) => (resolutions[e.index] ?? e.defaultResolution) !== "skip").length
        return {
            total: plan.entries.length,
            newCount,
            conflictCount,
            warningCount,
            errorCount,
            activeWrites,
        }
    }, [plan, resolutions])

    const setAllConflicts = (choice: ConflictResolution) => {
        if (!plan) return
        setResolutions((prev) => {
            const next = { ...prev }
            for (const entry of plan.entries) {
                if (entry.conflict) next[entry.index] = choice
            }
            return next
        })
    }

    const handleConfirm = async () => {
        if (!plan || !plan.ok || summary.activeWrites === 0 || isCommitting) return
        setIsCommitting(true)
        try {
            const previousPresets = [...customPresetsStore.getSnapshot()]
            const result = await customPresetsStore.commitImportPlan(plan, resolutions)
            Alert.alert("Custom Presets Imported", `Imported ${result.added + result.updated} preset(s) (${result.added} added, ${result.updated} updated, ${result.skipped} skipped).`)
            onCommitted(result, previousPresets)
        } catch (err) {
            logErrorWithTimestamp("[CustomPresetImportModal] Import commit failed:", err)
            Alert.alert("Import Failed", err instanceof Error && err.message ? err.message : "Could not import custom presets.")
        } finally {
            setIsCommitting(false)
        }
    }

    if (!plan) return null

    return (
        <Modal visible={Boolean(plan)} animationType="slide" onRequestClose={onClose}>
            <View style={{ flex: 1, backgroundColor: colors.background, paddingTop: Math.max(40, insets.top + 10) }}>
                <View style={{ flexDirection: "row", alignItems: "center", paddingHorizontal: 16, paddingBottom: 10, borderBottomWidth: 1, borderBottomColor: colors.border }}>
                    <View style={{ flex: 1 }}>
                        <Text style={{ fontSize: 18, fontWeight: "700", color: colors.foreground }}>Import Custom Presets</Text>
                        {fileName && <Text style={{ fontSize: 12, color: colors.foreground, opacity: 0.6 }}>{fileName}</Text>}
                    </View>
                    <TouchableOpacity onPress={onClose} hitSlop={{ top: 10, bottom: 10, left: 10, right: 10 }}>
                        <X size={22} color={colors.foreground} />
                    </TouchableOpacity>
                </View>

                <ScrollView style={{ flex: 1 }} contentContainerStyle={{ padding: 16, paddingBottom: insets.bottom + 24 }}>
                    {!plan.ok ? (
                        <View>
                            <View
                                style={{
                                    flexDirection: "row",
                                    alignItems: "flex-start",
                                    padding: 12,
                                    borderRadius: 8,
                                    backgroundColor: "rgba(239, 68, 68, 0.14)",
                                    borderLeftWidth: 3,
                                    borderLeftColor: RED,
                                    marginBottom: 14,
                                }}
                            >
                                <AlertCircle size={18} color={RED} style={{ marginRight: 8, marginTop: 1 }} />
                                <Text style={{ flex: 1, fontSize: 13, fontWeight: "700", color: RED }}>
                                    Cannot import this file — {summary.errorCount} error{summary.errorCount === 1 ? "" : "s"} found.
                                </Text>
                            </View>

                            {plan.globalErrors.map((err, idx) => (
                                <View key={`g-${idx}`} style={{ padding: 10, borderRadius: 8, backgroundColor: colors.muted, marginBottom: 8 }}>
                                    {err.path.length > 0 && <Text style={{ fontSize: 11, fontWeight: "700", color: RED }}>{err.path}</Text>}
                                    <Text style={{ fontSize: 13, color: colors.foreground, marginTop: 2 }}>{err.message}</Text>
                                </View>
                            ))}

                            {plan.entries
                                .filter((entry) => entry.errors.length > 0)
                                .map((entry) => (
                                    <View key={`e-${entry.index}`} style={{ padding: 10, borderRadius: 8, backgroundColor: colors.muted, marginBottom: 10 }}>
                                        <Text style={{ fontSize: 14, fontWeight: "700", color: colors.foreground, marginBottom: 4 }}>
                                            #{entry.index + 1} {entry.rawName}
                                        </Text>
                                        {entry.errors.map((err, idx) => (
                                            <Text key={idx} style={{ fontSize: 12, color: colors.foreground, marginTop: 3 }}>
                                                • <Text style={{ fontWeight: "700", color: RED }}>{err.path || err.code}:</Text> {err.message}
                                            </Text>
                                        ))}
                                    </View>
                                ))}
                        </View>
                    ) : (
                        <View>
                            <View style={{ padding: 12, borderRadius: 8, backgroundColor: colors.muted, marginBottom: 12 }}>
                                {plan.bundleName && <Text style={{ fontSize: 14, fontWeight: "700", color: colors.foreground, marginBottom: 4 }}>{plan.bundleName}</Text>}
                                <Text style={{ fontSize: 13, color: colors.foreground }}>
                                    {summary.total} preset{summary.total === 1 ? "" : "s"} · {summary.newCount} new · {summary.conflictCount} conflict
                                    {summary.conflictCount === 1 ? "" : "s"} · {summary.warningCount} warning{summary.warningCount === 1 ? "" : "s"}
                                </Text>
                            </View>

                            {summary.conflictCount >= 2 && (
                                <View style={{ flexDirection: "row", alignItems: "center", gap: 6, marginBottom: 12 }}>
                                    <Text style={{ fontSize: 12, fontWeight: "600", color: colors.foreground, opacity: 0.75, marginRight: 4 }}>All conflicts:</Text>
                                    {(
                                        [
                                            { id: "skip", label: "Skip All" },
                                            { id: "rename", label: "Rename All" },
                                            { id: "overwrite", label: "Overwrite All" },
                                        ] as const
                                    ).map((btn) => (
                                        <TouchableOpacity
                                            key={btn.id}
                                            onPress={() => setAllConflicts(btn.id)}
                                            style={{
                                                paddingHorizontal: 10,
                                                paddingVertical: 6,
                                                borderRadius: 6,
                                                borderWidth: 1,
                                                borderColor: colors.border,
                                                backgroundColor: colors.muted,
                                            }}
                                        >
                                            <Text style={{ fontSize: 11, fontWeight: "600", color: colors.foreground }}>{btn.label}</Text>
                                        </TouchableOpacity>
                                    ))}
                                </View>
                            )}

                            {plan.entries.map((entry) => {
                                const preset = entry.sanitized!
                                const buildLine = summarizeCustomPreset(preset)
                                const chosen = resolutions[entry.index] ?? entry.defaultResolution
                                const targetLabel = deriveInGameNameFromTrainee(preset.traineeName) || "Any Trainee (Universal)"

                                return (
                                    <View
                                        key={entry.index}
                                        style={{
                                            padding: 12,
                                            borderRadius: 8,
                                            borderWidth: 1,
                                            borderColor: entry.conflict ? AMBER : colors.border,
                                            backgroundColor: colors.muted,
                                            marginBottom: 10,
                                        }}
                                    >
                                        <View style={{ flexDirection: "row", alignItems: "center", justifyContent: "space-between" }}>
                                            <Text style={{ flex: 1, fontSize: 15, fontWeight: "700", color: colors.foreground }}>{preset.name}</Text>
                                            <View style={{ paddingHorizontal: 8, paddingVertical: 2, borderRadius: 4, backgroundColor: colors.background }}>
                                                <Text style={{ fontSize: 11, fontWeight: "600", color: colors.foreground }}>{preset.scenario}</Text>
                                            </View>
                                        </View>
                                        <Text style={{ fontSize: 12, color: colors.foreground, opacity: 0.75, marginTop: 2 }}>Target: {targetLabel}</Text>
                                        {buildLine.length > 0 && <Text style={{ fontSize: 12, color: colors.foreground, opacity: 0.7, marginTop: 2 }}>{buildLine}</Text>}
                                        {preset.notes && <Text style={{ fontSize: 12, color: colors.foreground, opacity: 0.7, marginTop: 3 }}>{preset.notes}</Text>}

                                        {entry.warnings.length > 0 && (
                                            <View
                                                style={{
                                                    marginTop: 8,
                                                    padding: 8,
                                                    borderRadius: 6,
                                                    backgroundColor: "rgba(234, 179, 8, 0.14)",
                                                    borderLeftWidth: 3,
                                                    borderLeftColor: AMBER,
                                                }}
                                            >
                                                {entry.warnings.map((w, idx) => (
                                                    <View key={idx} style={{ flexDirection: "row", alignItems: "flex-start", marginTop: idx > 0 ? 4 : 0 }}>
                                                        <AlertTriangle size={12} color={AMBER} style={{ marginRight: 5, marginTop: 2 }} />
                                                        <Text style={{ flex: 1, fontSize: 11, color: colors.foreground, lineHeight: 15 }}>{w.message}</Text>
                                                    </View>
                                                ))}
                                            </View>
                                        )}

                                        {entry.conflict && (
                                            <View style={{ marginTop: 10, paddingTop: 8, borderTopWidth: 1, borderTopColor: colors.border }}>
                                                <Text style={{ fontSize: 12, fontWeight: "700", color: AMBER, marginBottom: 4 }}>
                                                    Conflicts with existing &quot;{entry.conflict.existing.name}&quot; ({entry.conflict.existing.scenario})
                                                </Text>

                                                {entry.conflict.diff.length > 0 ? (
                                                    <View style={{ marginBottom: 8 }}>
                                                        {entry.conflict.diff.slice(0, MAX_DIFF_ROWS).map((d, idx) => (
                                                            <Text key={idx} style={{ fontSize: 11, color: colors.foreground, opacity: 0.85, marginTop: 2 }}>
                                                                • {d.path}: {d.oldText} → {d.newText}
                                                            </Text>
                                                        ))}
                                                        {entry.conflict.diff.length > MAX_DIFF_ROWS && (
                                                            <Text style={{ fontSize: 11, color: colors.foreground, opacity: 0.6, marginTop: 2 }}>
                                                                +{entry.conflict.diff.length - MAX_DIFF_ROWS} more change(s)
                                                            </Text>
                                                        )}
                                                    </View>
                                                ) : (
                                                    <Text style={{ fontSize: 11, color: colors.foreground, opacity: 0.65, marginBottom: 8 }}>
                                                        Metadata and override values are identical to your existing preset.
                                                    </Text>
                                                )}

                                                <View style={{ flexDirection: "row", gap: 6 }}>
                                                    {(
                                                        [
                                                            { id: "skip", label: "Skip" },
                                                            { id: "rename", label: "Rename" },
                                                            { id: "overwrite", label: "Overwrite" },
                                                        ] as const
                                                    ).map((opt) => {
                                                        const active = chosen === opt.id
                                                        return (
                                                            <TouchableOpacity
                                                                key={opt.id}
                                                                onPress={() => setResolutions((prev) => ({ ...prev, [entry.index]: opt.id }))}
                                                                style={{
                                                                    flex: 1,
                                                                    paddingVertical: 7,
                                                                    borderRadius: 6,
                                                                    borderWidth: 1,
                                                                    borderColor: active ? colors.primary : colors.border,
                                                                    backgroundColor: active ? colors.primary : colors.background,
                                                                    alignItems: "center",
                                                                }}
                                                            >
                                                                <Text style={{ fontSize: 12, fontWeight: "700", color: active ? colors.background : colors.foreground }}>{opt.label}</Text>
                                                            </TouchableOpacity>
                                                        )
                                                    })}
                                                </View>

                                                {chosen === "rename" && (
                                                    <Text style={{ fontSize: 11, color: colors.foreground, opacity: 0.75, marginTop: 6 }}>
                                                        Will save as &quot;{entry.conflict.suggestedRename}&quot;.
                                                    </Text>
                                                )}
                                                {chosen === "overwrite" && (
                                                    <Text style={{ fontSize: 11, color: AMBER, marginTop: 6 }}>
                                                        Replaces your existing custom preset while keeping its Trainee Rotation links and favorite status.
                                                    </Text>
                                                )}
                                            </View>
                                        )}
                                    </View>
                                )
                            })}
                        </View>
                    )}
                </ScrollView>

                <View
                    style={{
                        flexDirection: "row",
                        gap: 10,
                        paddingHorizontal: 16,
                        paddingTop: 10,
                        paddingBottom: Math.max(16, insets.bottom + 10),
                        borderTopWidth: 1,
                        borderTopColor: colors.border,
                    }}
                >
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
                        <Text style={{ fontSize: 14, fontWeight: "600", color: colors.foreground }}>Close</Text>
                    </TouchableOpacity>

                    {plan.ok && (
                        <TouchableOpacity
                            onPress={() => {
                                void handleConfirm()
                            }}
                            disabled={summary.activeWrites === 0 || isCommitting}
                            style={{
                                flex: 1,
                                paddingVertical: 11,
                                borderRadius: 8,
                                backgroundColor: colors.primary,
                                opacity: summary.activeWrites === 0 || isCommitting ? 0.45 : 1,
                                alignItems: "center",
                            }}
                        >
                            <Text style={{ fontSize: 14, fontWeight: "700", color: colors.background }}>{isCommitting ? "Importing..." : `Confirm Import (${summary.activeWrites})`}</Text>
                        </TouchableOpacity>
                    )}
                </View>
            </View>
        </Modal>
    )
}

export default CustomPresetImportModal