import { useEffect, useMemo, useContext, useRef, useState } from "react"
import { View, ScrollView, StyleSheet, TextInput, Text, TouchableOpacity } from "react-native"
import { ChevronRight, TriangleAlert } from "lucide-react-native"
import { useTheme } from "../../context/ThemeContext"
import { BotStateContext, defaultSettings } from "../../context/BotStateContext"
import CustomSlider from "../../components/CustomSlider"
import CustomCheckbox from "../../components/CustomCheckbox"
import CustomSelect from "../../components/CustomSelect"
import PresetPicker from "../../components/PresetPicker"
import CustomButton from "../../components/CustomButton"
import CustomTitle from "../../components/CustomTitle"
import PageHeader from "../../components/PageHeader"
import WarningContainer from "../../components/WarningContainer"
import { avoidAdvisoryFor } from "../../data/characterPresets"
import { deriveExcludeOutfitsFromTrainee, isCustomPresetKey, parseCustomPresetId } from "../../lib/customPresets"
import { useCustomPresets, useCustomPresetsHydrated } from "../../lib/customPresetsStore"
import { patchRotationEntryForPreset, presetLine, presetTraineeName, reconcileRotationEntriesForCustomPresets } from "../../lib/rotationSnapshots"
import { SearchPageProvider } from "../../context/SearchPageContext"
import { usePerformanceLogging } from "../../hooks/usePerformanceLogging"

/**
 * The Run Queue Settings page.
 * Provides controls for queueing multiple consecutive training runs
 * so the bot can run unattended for extended periods.
 */
const RunQueueSettings = () => {
    usePerformanceLogging("RunQueueSettings")
    const { colors, isDark } = useTheme()
    const bsc = useContext(BotStateContext)
    const scrollViewRef = useRef<ScrollView>(null)

    const styles = useMemo(
        () =>
            StyleSheet.create({
                root: {
                    flex: 1,
                    flexDirection: "column",
                    justifyContent: "center",
                    margin: 10,
                    backgroundColor: colors.background,
                },
                rotationCard: {
                    borderWidth: 1,
                    borderColor: isDark ? "#444" : "#ccc",
                    borderRadius: 8,
                    padding: 12,
                    marginTop: 10,
                    backgroundColor: isDark ? "#161616" : "#fafafa",
                },
                rotationHeader: {
                    fontSize: 14,
                    fontWeight: "700",
                    color: colors.foreground,
                    marginBottom: 8,
                },
                inputLabel: {
                    fontSize: 13,
                    fontWeight: "600",
                    color: colors.foreground,
                    marginTop: 10,
                    marginBottom: 4,
                },
                inputDescription: {
                    fontSize: 12,
                    color: colors.foreground + "99",
                    marginBottom: 6,
                    lineHeight: 17,
                },
                textInput: {
                    borderWidth: 1,
                    borderColor: isDark ? "#444" : "#ccc",
                    borderRadius: 8,
                    padding: 10,
                    fontSize: 14,
                    color: colors.foreground,
                    backgroundColor: isDark ? "#1a1a1a" : "#f9f9f9",
                },
            }),
        [colors, isDark]
    )

    const runQueueSettings = { ...defaultSettings.runQueue, ...bsc.settings.runQueue }

    const updateSetting = (key: keyof typeof bsc.settings.runQueue, value: any) => {
        bsc.setSettings({
            ...bsc.settings,
            runQueue: { ...bsc.settings.runQueue, [key]: value },
        })
    }

    // Which rotation row the preset picker is currently open for, or null when closed.
    const [pickerForRow, setPickerForRow] = useState<number | null>(null)
    const customPresets = useCustomPresets()
    const customPresetsHydrated = useCustomPresetsHydrated()

    const rotation = runQueueSettings.traineeRotation

    useEffect(() => {
        if (!customPresetsHydrated) return
        const reconciled = reconcileRotationEntriesForCustomPresets(rotation, customPresets)
        if (reconciled.changed) {
            updateSetting("traineeRotation", reconciled.rotation)
        }
    }, [customPresetsHydrated, customPresets, rotation])
    const rotationDeckOptions = useMemo(
        () => [
            { value: "0", label: "Use queue default" },
            ...Array.from({ length: 10 }, (_, idx) => ({ value: String(idx + 1), label: `Deck ${idx + 1}` })),
        ],
        []
    )
    const updateRotationEntry = (index: number, patch: Partial<(typeof rotation)[number]>) => {
        updateSetting(
            "traineeRotation",
            rotation.map((entry, i) => (i === index ? { ...entry, ...patch } : entry))
        )
    }
    const addRotationEntry = () => {
        updateSetting("traineeRotation", [...rotation, { inGameName: "", presetKey: "", scenario: bsc.settings.general.scenario }])
    }
    const removeRotationEntry = (index: number) => {
        updateSetting(
            "traineeRotation",
            rotation.filter((_, i) => i !== index)
        )
    }

    return (
        <View style={styles.root}>
            <PageHeader title="Run Queue Settings" />

            <SearchPageProvider page="RunQueueSettings" scrollViewRef={scrollViewRef}>
                <ScrollView ref={scrollViewRef} nestedScrollEnabled={true} showsVerticalScrollIndicator={false} showsHorizontalScrollIndicator={false} contentContainerStyle={{ flexGrow: 1 }}>
                    <View className="m-1">
                        <CustomTitle
                            title="Run Queue"
                            description="Queue multiple consecutive runs of the same scenario with the same settings. After each run completes, the bot navigates back to the career start and begins the next run automatically."
                        />

                        <CustomCheckbox
                            searchId="run-queue-enable"
                            checked={runQueueSettings.enableRunQueue}
                            onCheckedChange={(checked) => updateSetting("enableRunQueue", checked)}
                            label="Enable Run Queue"
                            description="When enabled, the bot will automatically start additional runs after the first one completes, using the same scenario and settings."
                            className="mt-4"
                        />

                        {runQueueSettings.enableRunQueue && (
                            <View style={{ marginTop: 8 }}>
                                <CustomSlider
                                    searchId="run-queue-total-runs"
                                    value={runQueueSettings.totalRuns}
                                    placeholder={defaultSettings.runQueue.totalRuns}
                                    onValueChange={(value) => updateSetting("totalRuns", value)}
                                    onSlidingComplete={(value) => updateSetting("totalRuns", value)}
                                    min={2}
                                    max={20}
                                    step={1}
                                    label="Number of Runs"
                                    showValue={true}
                                    showLabels={true}
                                    description="Total number of runs to perform in the queue. Each run uses the same scenario and settings."
                                />

                                <CustomSlider
                                    searchId="run-queue-delay"
                                    value={runQueueSettings.delayBetweenRunsSeconds}
                                    placeholder={defaultSettings.runQueue.delayBetweenRunsSeconds}
                                    onValueChange={(value) => updateSetting("delayBetweenRunsSeconds", value)}
                                    onSlidingComplete={(value) => updateSetting("delayBetweenRunsSeconds", value)}
                                    min={5}
                                    max={120}
                                    step={5}
                                    label="Delay Between Runs"
                                    labelUnit="s"
                                    showValue={true}
                                    showLabels={true}
                                    description="Seconds to pause between runs. In a career queue the next career has normally started by then, so this only lets the game settle. To stop before the next career starts, use Stop after this career."
                                />

                                <CustomSlider
                                    searchId="run-queue-max-runtime"
                                    value={runQueueSettings.maxRuntimePerRunMinutes}
                                    placeholder={defaultSettings.runQueue.maxRuntimePerRunMinutes}
                                    onValueChange={(value) => updateSetting("maxRuntimePerRunMinutes", value)}
                                    onSlidingComplete={(value) => updateSetting("maxRuntimePerRunMinutes", value)}
                                    min={30}
                                    max={360}
                                    step={15}
                                    label="Max Runtime Per Run"
                                    labelUnit="m"
                                    showValue={true}
                                    showLabels={true}
                                    description="Per-run safety timeout in minutes. If a single run takes longer than this it ends with a timeout result. Default 180 (3 hours) is comfortable for any scenario; raise it if you run on a very slow device."
                                />

                                <CustomCheckbox
                                    searchId="run-queue-stop-on-error"
                                    checked={runQueueSettings.stopOnError}
                                    onCheckedChange={(checked) => updateSetting("stopOnError", checked)}
                                    label="Stop Queue on Error"
                                    description="When enabled, the queue stops if any run ends in an error or timeout. When disabled (recommended), the queue moves on to the next run if a run fails before starting a career (or during a daily task). Either way, the queue stops if a run reaches a breakpoint, needs you to finish a screen by hand, ends with its career still unfinished, cannot get back to career start, or cannot recover the game."
                                    className="mt-4"
                                />

                                <CustomCheckbox
                                    searchId="run-queue-reuse-setup"
                                    checked={runQueueSettings.reuseLastLaunchSetup}
                                    onCheckedChange={(checked) => updateSetting("reuseLastLaunchSetup", checked)}
                                    label="Reuse Last Launch Setup"
                                    description="Keep the game's last trainee, support deck and scenario setup when the bot launches the next career. Needed whenever the bot launches careers itself (run queues, rotation, starting from the game's Home screen). With this off, the bot stops at the support deck screen instead of starting a career."
                                    className="mt-4"
                                />

                                <CustomCheckbox
                                    searchId="run-queue-auto-fill-supports"
                                    checked={runQueueSettings.autoFillSupports}
                                    onCheckedChange={(checked) => updateSetting("autoFillSupports", checked)}
                                    label="Auto-Fill Support Deck"
                                    description="When enabled, clicks the game's own Auto-Fill button on the support deck screen before each career starts. The game then rebuilds the deck with its own logic, which may replace cards you placed yourself as well as fill empty slots, including the friend (borrow) slot. The bot borrows a card itself only if the friend slot is still empty after Auto-Fill, or if the friend card is a duplicate or the trainee's own character (replacing those needs Smart Borrow on). With Smart Borrow off it takes a recognised preferred friend card if one is visible, otherwise the first card in the Borrow list that is not a duplicate or the trainee's own character. Disable this to keep your hand-built deck exactly as you left it."
                                    className="mt-4"
                                />

                                <CustomSlider
                                    searchId="run-queue-support-deck-index"
                                    value={runQueueSettings.supportDeckIndex}
                                    placeholder={defaultSettings.runQueue.supportDeckIndex}
                                    onValueChange={(value) => updateSetting("supportDeckIndex", value)}
                                    onSlidingComplete={(value) => updateSetting("supportDeckIndex", value)}
                                    min={0}
                                    max={10}
                                    step={1}
                                    label="Required Support Deck"
                                    showValue={true}
                                    showLabels={true}
                                    description="Require a specific saved support formation (Deck 1-10) at career start. The bot selects that deck on the Support Formation screen, verifies it before and after the friend borrow, and refuses to start the career (no TP spent) if it cannot -- so it can never launch on the game's default deck by mistake. Setting this also suppresses Auto-Fill. 0 = off: use whatever deck the game shows."
                                    className="mt-4"
                                />

                                <CustomCheckbox
                                    searchId="run-queue-event-boost"
                                    checked={runQueueSettings.enableEventBoost}
                                    onCheckedChange={(checked) => updateSetting("enableEventBoost", checked)}
                                    label="Tick Event Boost (TP Usage x2)"
                                    description="On the Start Career screen, tick 'Event Boost (TP Usage x2)' so each career earns double event rewards. The TP cost also doubles. Turn on Restore TP with Items if you want the queue to refill TP for it. Only worth it while a TP event is running; turn this off once the event ends, or you spend double TP for no extra reward."
                                    className="mt-4"
                                />

                                <CustomCheckbox
                                    searchId="run-queue-legacy-include-guests"
                                    checked={runQueueSettings.enableLegacyIncludeGuests}
                                    onCheckedChange={(checked) => updateSetting("enableLegacyIncludeGuests", checked)}
                                    label="Include Guests in Legacy Auto-Select"
                                    description="On the Confirm Auto-Select legacy screen, tick 'Include Guests' so Auto-Select may borrow a guest (rental) parent. Borrowing a guest costs monies. OFF by default - Auto-Select then uses only your owned umas (free), which suits farming your own spark parents; turn it on if your owned parents are weak and you would rather inherit stronger borrowed 3-star parents. Note: during the rare Racing Carnival event this also leaves the free Carnival spark-bonus tick off, so enable it then if you want that bonus."
                                    className="mt-4"
                                />

                                <CustomCheckbox
                                    searchId="run-queue-lineage-capture"
                                    checked={runQueueSettings.enableLineageCapture}
                                    onCheckedChange={(checked) => updateSetting("enableLineageCapture", checked)}
                                    label="Capture Lineage Data"
                                    description="After Auto-Select fills the legacy slots, briefly open the Legacy Select 'Sparks' view and record the six ancestors (both parents and all four grandparents) with their inherited factors, saved as data for later analysis. OFF by default. Purely observational: it never changes the selected parents and never blocks a career - if the read fails for any reason the launch continues normally. Adds a few seconds and some extra taps to each launch while it reads the list."
                                    className="mt-4"
                                />

                                <View style={styles.rotationCard}>
                                    <CustomCheckbox
                                        searchId="run-queue-trainee-rotation"
                                        checked={runQueueSettings.enableTraineeRotation}
                                        onCheckedChange={(checked) => updateSetting("enableTraineeRotation", checked)}
                                        label="Rotate Trainees"
                                        description="Instead of repeating one trainee, cycle through the list below, switching every N runs. Each trainee plays under HER own preset. The bot picks and verifies the trainee in-game at each switch; if the on-screen name does not match the target it stops rather than run the wrong career."
                                    />

                                    {runQueueSettings.enableTraineeRotation && (
                                        <View style={{ marginTop: 8 }}>
                                            <CustomSlider
                                                searchId="run-queue-switch-every"
                                                value={runQueueSettings.switchEveryNRuns}
                                                placeholder={defaultSettings.runQueue.switchEveryNRuns}
                                                onValueChange={(value) => updateSetting("switchEveryNRuns", value)}
                                                onSlidingComplete={(value) => updateSetting("switchEveryNRuns", value)}
                                                min={1}
                                                max={10}
                                                step={1}
                                                label="Switch Every N Runs"
                                                showValue={true}
                                                showLabels={true}
                                                description="How many consecutive careers each trainee plays before the queue switches to the next. With 3 trainees and a value of 3, a 9-run queue plays 3 careers each."
                                            />

                                            {rotation.map((entry, i) => {
                                                const isCustom = isCustomPresetKey(entry.presetKey)
                                                const customId = parseCustomPresetId(entry.presetKey)
                                                const resolvedCustom = customId ? customPresets.find((p) => p.id === customId) : undefined
                                                const isOrphanedCustom = customPresetsHydrated && isCustom && !resolvedCustom
                                                const isScenarioMismatch = customPresetsHydrated && isCustom && resolvedCustom !== undefined && resolvedCustom.scenario !== entry.scenario
                                                const isUniversalMissingName = customPresetsHydrated && isCustom && resolvedCustom !== undefined && resolvedCustom.traineeName.trim() === "" && entry.inGameName.trim() === ""
                                                const advisoryTarget = entry.presetKey ? presetTraineeName(entry.presetKey, customPresetsHydrated ? customPresets : undefined) : ""
                                                const avoid = advisoryTarget ? avoidAdvisoryFor(advisoryTarget, entry.scenario) : null

                                                return (
                                                <View key={i} style={styles.rotationCard}>
                                                    <View style={{ flexDirection: "row", alignItems: "center", gap: 6, marginBottom: 8 }}>
                                                        <Text style={[styles.rotationHeader, { marginBottom: 0 }]}>Trainee #{i + 1}</Text>
                                                        {isCustom && (
                                                            <View style={{ paddingHorizontal: 6, paddingVertical: 2, borderRadius: 4, backgroundColor: "rgba(139, 92, 246, 0.18)" }}>
                                                                <Text style={{ fontSize: 10, fontWeight: "700", color: "#8b5cf6" }}>Custom</Text>
                                                            </View>
                                                        )}
                                                    </View>

                                                    <Text style={styles.inputLabel}>Preset (character + scenario)</Text>
                                                    <TouchableOpacity
                                                        onPress={() => setPickerForRow(i)}
                                                        style={{
                                                            flexDirection: "row",
                                                            alignItems: "center",
                                                            paddingHorizontal: 10,
                                                            paddingVertical: 9,
                                                            borderRadius: 6,
                                                            borderWidth: 1,
                                                            borderColor: isOrphanedCustom || isScenarioMismatch ? "#eab308" : colors.border,
                                                            backgroundColor: colors.background,
                                                        }}
                                                    >
                                                        <Text style={{ flex: 1, fontSize: 13, color: colors.foreground, opacity: entry.presetKey ? 1 : 0.6 }}>
                                                            {entry.presetKey ? presetLine(entry.presetKey, entry.scenario, customPresetsHydrated ? customPresets : undefined, entry.customPresetName) : "Pick a preset..."}
                                                        </Text>
                                                        <ChevronRight size={16} color={colors.foreground} opacity={0.5} />
                                                    </TouchableOpacity>

                                                    {isOrphanedCustom && (
                                                        <View
                                                            style={{
                                                                flexDirection: "row",
                                                                alignItems: "flex-start",
                                                                marginTop: 10,
                                                                paddingHorizontal: 10,
                                                                paddingVertical: 8,
                                                                backgroundColor: "rgba(234, 179, 8, 0.15)",
                                                                borderLeftWidth: 3,
                                                                borderLeftColor: "#eab308",
                                                                borderRadius: 6,
                                                            }}
                                                        >
                                                            <TriangleAlert size={16} color="#eab308" style={{ marginRight: 6, marginTop: 2 }} />
                                                            <Text style={{ flex: 1, fontSize: 12, color: colors.foreground, lineHeight: 16 }}>
                                                                Custom preset &quot;{entry.customPresetName || "Unknown"}&quot; was deleted. Pick a replacement preset before starting.
                                                            </Text>
                                                        </View>
                                                    )}

                                                    {isScenarioMismatch && resolvedCustom && (
                                                        <View
                                                            style={{
                                                                marginTop: 10,
                                                                paddingHorizontal: 10,
                                                                paddingVertical: 8,
                                                                backgroundColor: "rgba(234, 179, 8, 0.15)",
                                                                borderLeftWidth: 3,
                                                                borderLeftColor: "#eab308",
                                                                borderRadius: 6,
                                                                gap: 8,
                                                            }}
                                                        >
                                                            <View style={{ flexDirection: "row", alignItems: "flex-start" }}>
                                                                <TriangleAlert size={16} color="#eab308" style={{ marginRight: 6, marginTop: 2 }} />
                                                                <Text style={{ flex: 1, fontSize: 12, color: colors.foreground, lineHeight: 16 }}>
                                                                    Custom preset &quot;{resolvedCustom.name}&quot; now uses {resolvedCustom.scenario} (this slot is set to {entry.scenario}).
                                                                </Text>
                                                            </View>
                                                            <TouchableOpacity
                                                                onPress={() =>
                                                                    updateRotationEntry(
                                                                        i,
                                                                        patchRotationEntryForPreset(entry, entry.presetKey, resolvedCustom.scenario, customPresets)
                                                                    )
                                                                }
                                                                style={{
                                                                    alignSelf: "flex-start",
                                                                    paddingHorizontal: 10,
                                                                    paddingVertical: 6,
                                                                    borderRadius: 6,
                                                                    borderWidth: 1,
                                                                    borderColor: "#eab308",
                                                                    backgroundColor: colors.background,
                                                                }}
                                                            >
                                                                <Text style={{ fontSize: 12, fontWeight: "600", color: colors.foreground }}>
                                                                    Update slot to {resolvedCustom.scenario}
                                                                </Text>
                                                            </TouchableOpacity>
                                                        </View>
                                                    )}

                                                    {avoid ? (
                                                        <View
                                                            style={{
                                                                flexDirection: "row",
                                                                alignItems: "flex-start",
                                                                marginTop: 10,
                                                                paddingHorizontal: 10,
                                                                paddingVertical: 8,
                                                                backgroundColor: "rgba(234, 179, 8, 0.15)",
                                                                borderLeftWidth: 3,
                                                                borderLeftColor: "#eab308",
                                                                borderRadius: 6,
                                                            }}
                                                        >
                                                            <TriangleAlert size={16} color="#eab308" style={{ marginRight: 6, marginTop: 2 }} />
                                                            <Text style={{ flex: 1, fontSize: 12, color: colors.foreground, lineHeight: 16 }}>
                                                                <Text style={{ fontWeight: "700", color: "#eab308" }}>Mismatch: </Text>
                                                                {avoid.reason}
                                                            </Text>
                                                        </View>
                                                    ) : null}

                                                    <Text style={styles.inputLabel}>In-Game Name</Text>
                                                    {isUniversalMissingName && (
                                                        <View
                                                            style={{
                                                                flexDirection: "row",
                                                                alignItems: "flex-start",
                                                                marginBottom: 8,
                                                                paddingHorizontal: 10,
                                                                paddingVertical: 8,
                                                                backgroundColor: "rgba(234, 179, 8, 0.15)",
                                                                borderLeftWidth: 3,
                                                                borderLeftColor: "#eab308",
                                                                borderRadius: 6,
                                                            }}
                                                        >
                                                            <TriangleAlert size={16} color="#eab308" style={{ marginRight: 6, marginTop: 2 }} />
                                                            <Text style={{ flex: 1, fontSize: 12, color: colors.foreground, lineHeight: 16 }}>
                                                                This &quot;Any Trainee&quot; preset needs an In-Game Name for rotation slots before starting the queue.
                                                            </Text>
                                                        </View>
                                                    )}
                                                    <TextInput
                                                        style={[styles.textInput, isUniversalMissingName ? { borderColor: "#eab308" } : null]}
                                                        value={entry.inGameName}
                                                        onChangeText={(text) => {
                                                            const isUniversalCustom = isCustom && resolvedCustom?.traineeName.trim() === ""
                                                            if (isUniversalCustom && text.trim() !== entry.inGameName.trim()) {
                                                                updateRotationEntry(i, { inGameName: text, excludeOutfits: deriveExcludeOutfitsFromTrainee(text) })
                                                            } else {
                                                                updateRotationEntry(i, { inGameName: text })
                                                            }
                                                        }}
                                                        placeholder="e.g. [Kukulkan Warrior] El Condor Pasa"
                                                        placeholderTextColor={colors.foreground + "55"}
                                                        autoCapitalize="none"
                                                        autoCorrect={false}
                                                    />

                                                    <Text style={styles.inputLabel}>Support Deck (optional)</Text>
                                                    <Text style={styles.inputDescription}>
                                                        Override Required Support Deck for this trainee (Deck 1-10). Leave on Use queue default to follow the queue setting above.
                                                    </Text>
                                                    <CustomSelect
                                                        options={rotationDeckOptions}
                                                        value={String(entry.supportDeckIndex && entry.supportDeckIndex >= 1 && entry.supportDeckIndex <= 10 ? entry.supportDeckIndex : 0)}
                                                        onValueChange={(value) => {
                                                            const parsed = Number(value)
                                                            updateRotationEntry(i, {
                                                                supportDeckIndex: Number.isInteger(parsed) && parsed >= 1 && parsed <= 10 ? parsed : undefined,
                                                            })
                                                        }}
                                                        placeholder="Use queue default"
                                                    />

                                                    <Text style={styles.inputLabel}>Preferred Borrow (optional)</Text>
                                                    <Text style={styles.inputDescription}>
                                                        Card or character name to pin ahead of the Smart Borrow list for this trainee. Leave blank to use the Smart Borrow list. Only used when Smart Borrow is on.
                                                    </Text>
                                                    <TextInput
                                                        style={styles.textInput}
                                                        value={entry.preferredBorrowName ?? ""}
                                                        onChangeText={(text) =>
                                                            updateRotationEntry(i, {
                                                                preferredBorrowName: text.length > 0 ? text : undefined,
                                                            })
                                                        }
                                                        placeholder="e.g. Light Hello or Progenitors and Guides"
                                                        placeholderTextColor={colors.foreground + "55"}
                                                        autoCapitalize="none"
                                                        autoCorrect={false}
                                                    />

                                                    <CustomButton variant="destructive" size="sm" style={{ marginTop: 10 }} onPress={() => removeRotationEntry(i)}>
                                                        {`Remove Trainee #${i + 1}`}
                                                    </CustomButton>
                                                </View>
                                                )
                                            })}

                                            <CustomButton variant="outline" style={{ marginTop: 12 }} onPress={addRotationEntry}>
                                                + Add Trainee
                                            </CustomButton>

                                            <PresetPicker
                                                visible={pickerForRow !== null}
                                                mode="rotation"
                                                onClose={() => setPickerForRow(null)}
                                                onApply={(presetName, scenario) => {
                                                    const row = pickerForRow
                                                    setPickerForRow(null)
                                                    if (row === null || row >= rotation.length) return
                                                    const entry = rotation[row]
                                                    updateRotationEntry(row, patchRotationEntryForPreset(entry, presetName, scenario, customPresets))
                                                }}
                                            />

                                            <WarningContainer style={{ marginTop: 12 }}>
                                                The In-Game Name must match exactly what the Trainee Select preview shows, including the [Outfit] prefix — the bot reads that banner to confirm it
                                                picked the right unit. Mixed scenarios are supported: the bot pages the Scenario Select carousel to each trainee&apos;s scenario between runs. Snapshots
                                                are rebuilt from your current settings each time you press Start.
                                            </WarningContainer>
                                        </View>
                                    )}
                                </View>

                                <WarningContainer style={{ marginTop: 16 }}>
                                    The run queue navigates the game menus between runs automatically. If the bot encounters an unexpected screen it cannot handle, the queue will stop and report what
                                    happened. Make sure the game is in a stable state before starting a queued session.
                                </WarningContainer>
                            </View>
                        )}

                        <CustomCheckbox
                            searchId="run-queue-tp-restore-items"
                            checked={runQueueSettings.enableTpRestoreWithItems}
                            onCheckedChange={(checked) => updateSetting("enableTpRestoreWithItems", checked)}
                            label="Restore TP with Items"
                            description="When the game asks to restore TP before a career starts (single runs and queued runs) or for a spark reroll, restore it and continue: Toughness 30 first, then Star Fruit, then Carats if allowed below, each filling TP with the game's Max button (a single + tap if Max is not found). If Carats are not allowed and the items run out, the restore is declined: a spark reroll is skipped, and a career start stops the run or queue and says why. At most 10 restores per bot session, or twice the number of queued runs plus 2 if that is more."
                            className="mt-4"
                        />

                        {runQueueSettings.enableTpRestoreWithItems && (
                            <CustomCheckbox
                                searchId="run-queue-tp-restore-carats"
                                checked={runQueueSettings.allowCaratsForTpRestore}
                                onCheckedChange={(checked) => updateSetting("allowCaratsForTpRestore", checked)}
                                label="Allow Carats for TP Restore"
                                description="Carats are premium currency (they can be bought with real money). On by default: when Toughness 30 and Star Fruit have run out, the bot restores TP with Carats, filling with the Max button like the items, so the run or queue keeps going. Carat restores count toward the same per-session limit. Turn this off to stop instead: a career start stops the run or queue and says why, and a spark reroll is skipped."
                                className="mt-4"
                            />
                        )}

                        <CustomCheckbox
                            searchId="run-queue-spark-reroll"
                            checked={runQueueSettings.enableSparkReroll}
                            onCheckedChange={(checked) => updateSetting("enableSparkReroll", checked)}
                            label="Auto-Reroll Sparks (30 TP)"
                            description="On the career-end Sparks screen, spend 30 TP to redraw the spark set once when it prices below a fresh roll: a 2 or 3-star stat spark is always kept, and a 1-star stat spark is redrawn unless every stat finished under 600 (a redraw cannot roll a 3-star there) or the set holds a 3-star aptitude or skill spark worth protecting. After the spend, the bot reads both sets on the game's selection screen and keeps the better one, verifying which set is named on the final confirmation before committing; if it cannot verify the selection it stops safely and you finish the choice by hand (keeping the original is always available there). Experimental: supervise the first spends. This spends TP."
                            className="mt-4"
                        />

                        <CustomCheckbox
                            searchId="run-queue-evolve-skills"
                            checked={runQueueSettings.evolveSkillsOnCompletion}
                            onCheckedChange={(checked) => updateSetting("evolveSkillsOnCompletion", checked)}
                            label="Evolve Skills On Completion"
                            description="Evolve skills in the post-career Skill Evolution dialog when the bot finishes a career (queues and runs finalized to Home). Turn off to pick Don't evolve for every skill instead. Runs that stop at the career end screen still leave evolution to you."
                            className="mt-4"
                        />

                        <CustomCheckbox
                            searchId="run-queue-smart-borrow"
                            checked={runQueueSettings.enableSmartBorrow}
                            onCheckedChange={(checked) => updateSetting("enableSmartBorrow", checked)}
                            label="Smart Borrow"
                            description="Whenever the bot fills the empty friend slot before starting a career - queued runs and single-run launches alike - it scrolls down through the Borrow Card list and borrows the best card it finds from a curated list of great picks (Kitasan Black first). Cards marked '! Duplicate Support' are skipped, and if a duplicate lands in the slot anyway it is swapped for the next-best pick instead of blocking the career start. Follow trainers with strong cards to give it good options. Off = the default pick: your strong friend card when spotted, otherwise the top row."
                            className="mt-4"
                        />

                        <CustomCheckbox
                            searchId="run-queue-build-aware-launch"
                            checked={runQueueSettings.enableBuildAwareLaunch}
                            onCheckedChange={(checked) => updateSetting("enableBuildAwareLaunch", checked)}
                            label="Build-Aware Launch (advanced)"
                            description="Advanced. When on, a career launch borrows and starts through the build-aware launch transaction: it re-scans the live borrow pool for freshness, selects and verifies the exact card named by a pushed BUILD_AWARE intent (outcomes/smart_borrow_intent.json), checks the owned deck is unchanged, and presses Start Career only when everything verifies. If no fresh valid build-aware intent is available, the launch is blocked and no career starts - there is no fallback to the normal borrow. Leave OFF for the normal hands-off launch; turn on only when you are pushing build-aware intents per launch."
                            className="mt-4"
                        />
                    </View>
                </ScrollView>
            </SearchPageProvider>
        </View>
    )
}

export default RunQueueSettings
