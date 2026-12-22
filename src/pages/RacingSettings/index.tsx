import { useMemo, useContext, useRef } from "react"
import { View, Text, TextInput, ScrollView, StyleSheet, TouchableOpacity } from "react-native"
import { useNavigation } from "@react-navigation/native"
import { useTheme } from "../../context/ThemeContext"
import { BotStateContext, defaultSettings } from "../../context/BotStateContext"
import { SearchPageProvider } from "../../context/SearchPageContext"
import CustomCheckbox from "../../components/CustomCheckbox"
import CustomSelect from "../../components/CustomSelect"
import CustomTitle from "../../components/CustomTitle"
import { Input } from "../../components/ui/input"
import NavigationLink from "../../components/NavigationLink"
import PageHeader from "../../components/PageHeader"
import WarningContainer from "../../components/WarningContainer"
import SearchableItem from "../../components/SearchableItem"
import { usePerformanceLogging } from "../../hooks/usePerformanceLogging"

/**
 * The Racing Settings page.
 * Provides configuration for fan farming, race retries, mandatory race handling, race strategies (Junior vs. Original),
 * force racing, in-game race agenda, and navigation to the Racing Plan Settings sub-page.
 */
const RacingSettings = () => {
    usePerformanceLogging("RacingSettings")
    const { colors } = useTheme()
    const navigation = useNavigation()
    const bsc = useContext(BotStateContext)
    const scrollViewRef = useRef<ScrollView>(null)

    const { settings, setSettings } = bsc
    // Merge current racing settings with defaults to handle missing properties.
    const racingSettings = { ...defaultSettings.racing, ...settings.racing }
    const {
        enableFarmingFans,
        ignoreConsecutiveRaceWarning,
        ignoreLowEnergyRacingBlock,
        daysToRunExtraRaces,
        disableRaceRetries,
        enableFreeRaceRetry,
        alarmClockPolicy,
        enableCompleteCareerOnFailure,
        enableStopOnMandatoryRaces,
        enableForceRacing,
        juniorYearRaceStrategy,
        originalRaceStrategy,
        enableUserInGameRaceAgenda,
        limitRacesToInGameAgenda,
        skipSummerTrainingForAgenda,
        customAgendaTitle,
        preferredTerrain,
        preferredDistances,
    } = racingSettings

    /**
     * Update a racing setting with special handling for the in-game race agenda.
     * When the in-game race agenda is enabled, it automatically disables the Farming Fans and Racing Plan settings to prevent conflicts.
     * @param key The key of the setting to update.
     * @param value The value to set the setting to.
     */
    const updateRacingSetting = (key: keyof typeof settings.racing, value: any) => {
        if (key === "enableUserInGameRaceAgenda" && value) {
            setSettings({
                ...bsc.settings,
                racing: {
                    // Disable the Farming Fans and Racing Plan settings when User In Game Race Agenda is enabled.
                    ...bsc.settings.racing,
                    enableFarmingFans: false,
                    enableUserInGameRaceAgenda: true,
                    enableRacingPlan: false,
                },
            })
        } else {
            setSettings({
                ...bsc.settings,
                racing: {
                    ...bsc.settings.racing,
                    [key]: value,
                },
            })
        }
    }

    const toggleDistance = (distance: string) => {
        if (preferredDistances.includes(distance)) {
            updateRacingSetting(
                "preferredDistances",
                preferredDistances.filter((d: string) => d !== distance)
            )
        } else {
            updateRacingSetting("preferredDistances", [...preferredDistances, distance])
        }
    }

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
                section: {
                    marginBottom: 24,
                },
                inputContainer: {
                    marginBottom: 16,
                },
                inputLabel: {
                    fontSize: 16,
                    color: colors.foreground,
                    marginBottom: 8,
                },
                input: {
                    borderWidth: 1,
                    borderColor: colors.border,
                    borderRadius: 8,
                    padding: 12,
                    fontSize: 16,
                    color: colors.foreground,
                    backgroundColor: colors.background,
                },
                inputDescription: {
                    fontSize: 14,
                    color: colors.foreground,
                    opacity: 0.7,
                    marginTop: 4,
                },
                sectionTitle: {
                    fontSize: 18,
                    fontWeight: "600",
                    color: colors.foreground,
                    marginBottom: 8,
                },
                terrainButton: {
                    padding: 12,
                    borderRadius: 8,
                    marginRight: 8,
                    marginTop: 8,
                },
                terrainButtonText: {
                    fontSize: 14,
                    fontWeight: "600",
                },
            }),
        [colors]
    )

    return (
        <View style={styles.root}>
            <PageHeader title="Racing Settings" />

            <SearchPageProvider page="RacingSettings" scrollViewRef={scrollViewRef}>
                <ScrollView ref={scrollViewRef} nestedScrollEnabled={true} showsVerticalScrollIndicator={false} showsHorizontalScrollIndicator={false} contentContainerStyle={{ flexGrow: 1 }}>
                    <View className="m-1">
                        <View style={styles.section}>
                            <CustomCheckbox
                                searchId="enable-farming-fans"
                                checked={enableFarmingFans}
                                onCheckedChange={(checked) => updateRacingSetting("enableFarmingFans", checked)}
                                label="Enable Farming Fans"
                                description="When enabled, the bot will start running extra races to gain fans."
                                className="my-2"
                            />
                        </View>

                        <SearchableItem id="days-to-run-extra-races" title="Days to Run Extra Races" description="Controls when extra races can be run using modulo arithmetic." style={styles.section}>
                            <Text style={styles.inputLabel}>Days to Run Extra Races</Text>
                            <Input
                                style={styles.input}
                                value={daysToRunExtraRaces.toString()}
                                onChangeText={(text) => {
                                    const value = parseInt(text) || 1
                                    updateRacingSetting("daysToRunExtraRaces", value)
                                }}
                                keyboardType="numeric"
                                placeholder="5"
                            />
                            <Text style={styles.inputDescription}>
                                Controls when extra races can be run using modulo arithmetic. For example, if set to 5, extra races will only be available on days 5, 10, 15, etc. (when current day % 5
                                = 0). Note: This setting has no effect when Racing Plan is enabled, as Racing Plan controls when races occur based on opportunity cost analysis or mandatory race
                                detection.
                            </Text>
                        </SearchableItem>

                        <View style={styles.section}>
                            <CustomCheckbox
                                searchId="ignore-consecutive-race-warning"
                                checked={ignoreConsecutiveRaceWarning}
                                onCheckedChange={(checked) => updateRacingSetting("ignoreConsecutiveRaceWarning", checked)}
                                label="Ignore Consecutive Race Warning"
                                description="When enabled, the bot will ignore the warning popup about consecutive races and continue racing."
                                className="my-2"
                            />
                            <CustomCheckbox
                                searchId="ignore-low-energy-racing-block"
                                checked={ignoreLowEnergyRacingBlock}
                                onCheckedChange={(checked) => updateRacingSetting("ignoreLowEnergyRacingBlock", checked)}
                                label="Ignore Low Energy Racing Block"
                                description="When enabled, the Trackblazer bot will not block racing when energy is critically low with consecutive races."
                                className="my-2"
                            />
                        </View>

                        <CustomTitle title="Mandatory Race Settings" />

                        <View style={styles.inputContainer}>
                            <CustomCheckbox
                                searchId="disable-race-retries"
                                checked={disableRaceRetries}
                                onCheckedChange={(checked) => updateRacingSetting("disableRaceRetries", checked)}
                                label="Disable Race Retries"
                                description="When enabled, the bot does not retry lost races, and it stops when a mandatory race fails."
                                className="my-2"
                            />
                            <CustomCheckbox
                                searchId="enable-free-race-retry"
                                searchCondition={disableRaceRetries}
                                parentId="disable-race-retries"
                                checked={enableFreeRaceRetry}
                                onCheckedChange={(checked) => updateRacingSetting("enableFreeRaceRetry", checked)}
                                label="Allow Daily Free Race Retry"
                                description="When enabled, the bot retries a failed mandatory race, or a lost G1, G2 or G3 race once, only if the daily free race retry is available."
                                className="my-2"
                            />
                            <CustomCheckbox
                                searchId="enable-complete-career-on-failure"
                                searchCondition={disableRaceRetries}
                                parentId="disable-race-retries"
                                checked={enableCompleteCareerOnFailure}
                                onCheckedChange={(checked) => updateRacingSetting("enableCompleteCareerOnFailure", checked)}
                                label="Complete Career on Failure"
                                description="Only applies when Disable Race Retries is on. When enabled, a failed mandatory race ends the career and the bot goes on to the career completion screen instead of stopping at the Try Again dialog. With race retries on, the bot always does this once its retries run out."
                                className="my-2"
                            />
                            <Text style={styles.inputLabel}>Alarm Clock Carat Policy</Text>
                            <CustomSelect
                                searchId="alarm-clock-policy"
                                searchTitle="Alarm Clock Carat Policy"
                                searchDescription="When a race retry has no free retry or Alarm Clock left, the game offers to buy an Alarm Clock for 10 carats. This decides whether the bot buys one: never, only for a lost career goal race, or by the race's grade."
                                options={[
                                    { value: "Never", label: "Never (cancel popup, save carats)" },
                                    { value: "GoalRaces", label: "Goal races only" },
                                    { value: "G1Only", label: "G1 only" },
                                    { value: "G1AndFinale", label: "G1 + Finale (all scenario finales)" },
                                    { value: "Always", label: "Always (spend carats every time)" },
                                ]}
                                value={alarmClockPolicy}
                                onValueChange={(value) => updateRacingSetting("alarmClockPolicy", value)}
                                placeholder="Select policy"
                            />
                            <Text style={styles.inputDescription}>
                                A race retry uses a free retry or an Alarm Clock you hold. When neither is left, the game offers to buy an Alarm Clock for 10 carats, and this setting decides whether
                                the bot buys one. A lost career goal race can use the career retry budget (3 retries, 5 in Trackblazer). Any other lost G1, G2 or G3 race is retried once while more
                                than 1 retry is left (more than 2 in Trackblazer), so the rest stay for goal races and the finale. The bot never retries a won race or a goal it passed.
                                {"\n\n"}
                                <Text style={{ fontWeight: "bold", color: colors.foreground }}>Never</Text>: always cancel and continue the run without retry. Default: never spends carats without
                                opt-in.
                                {"\n"}
                                <Text style={{ fontWeight: "bold", color: colors.foreground }}>Goal races only</Text>: spend 10 carats only when a career goal race was lost, because losing it ends the
                                career.
                                {"\n"}
                                <Text style={{ fontWeight: "bold", color: colors.foreground }}>G1 only</Text>: spend 10 carats only for failed G1 races.
                                {"\n"}
                                <Text style={{ fontWeight: "bold", color: colors.foreground }}>G1 + Finale</Text>: G1 races plus all scenario finale races (URA Finale, Unity Cup, Trackblazer Twinkle Star
                                Climax, and Grand Concert turns 73-75, plus the Grandmasters finale on turn 78). Recommended for active players.
                                {"\n"}
                                <Text style={{ fontWeight: "bold", color: colors.foreground }}>Always</Text>: spend 10 carats on every alarm clock prompt.
                            </Text>
                            <CustomCheckbox
                                searchId="enable-stop-on-mandatory-races"
                                checked={enableStopOnMandatoryRaces}
                                onCheckedChange={(checked) => updateRacingSetting("enableStopOnMandatoryRaces", checked)}
                                label="Stop on Mandatory Races"
                                description="When enabled, the bot will automatically stop when it encounters a mandatory race, allowing you to manually handle them."
                                className="my-2"
                            />
                        </View>

                        <View style={styles.inputContainer}>
                            <Text style={styles.inputLabel}>Junior Year Race Strategy</Text>
                            <CustomSelect
                                searchId="junior-year-race-strategy"
                                searchTitle="Junior Year Race Strategy"
                                searchDescription="The race strategy to use for all races during Junior Year."
                                options={[
                                    { value: "Default", label: "Default" },
                                    { value: "Auto", label: "Auto" },
                                    { value: "Front", label: "Front" },
                                    { value: "Pace", label: "Pace" },
                                    { value: "Late", label: "Late" },
                                    { value: "End", label: "End" },
                                ]}
                                value={juniorYearRaceStrategy}
                                onValueChange={(value) => updateRacingSetting("juniorYearRaceStrategy", value)}
                                placeholder="Select strategy"
                            />
                            <Text style={styles.inputDescription}>
                                The race strategy to use for all races during Junior Year. If Auto is selected, the bot will auto-select the best strategy that puts them closest to the front of the
                                pack.
                            </Text>
                        </View>
                        <View style={styles.inputContainer}>
                            <Text style={styles.inputLabel}>Original Race Strategy</Text>
                            <CustomSelect
                                searchId="original-race-strategy"
                                searchTitle="Original Race Strategy"
                                searchDescription="The race strategy to reset to after Junior Year. The bot will use this strategy for races in Year 2 and beyond."
                                options={[
                                    { value: "Default", label: "Default" },
                                    { value: "Auto", label: "Auto" },
                                    { value: "Front", label: "Front" },
                                    { value: "Pace", label: "Pace" },
                                    { value: "Late", label: "Late" },
                                    { value: "End", label: "End" },
                                ]}
                                value={originalRaceStrategy}
                                onValueChange={(value) => updateRacingSetting("originalRaceStrategy", value)}
                                placeholder="Select strategy"
                            />
                            <Text style={styles.inputDescription}>
                                The race strategy to reset to after Junior Year. The bot will use this strategy for races in Year 2 and beyond. If Auto is selected, the bot will auto-select the best
                                strategy that puts them closest to the front of the pack. If Default is selected, the bot will not change whatever strategy is currently in effect.
                            </Text>
                        </View>

                        <View style={styles.section}>
                            <CustomCheckbox
                                searchId="enable-force-racing"
                                checked={enableForceRacing}
                                onCheckedChange={(checked) => updateRacingSetting("enableForceRacing", checked)}
                                label="Force Racing"
                                description="When enabled, the bot will skip all training, rest, and mood recovery activities and focus exclusively on racing every day."
                                className="my-2"
                            />
                            {enableForceRacing && <WarningContainer>⚠️ Warning: Enabling this will override all other racing settings and they will be ignored.</WarningContainer>}
                        </View>

                        <CustomCheckbox
                            searchId="enable-user-in-game-race-agenda"
                            checked={enableUserInGameRaceAgenda}
                            onCheckedChange={(checked) => updateRacingSetting("enableUserInGameRaceAgenda", checked)}
                            label="Enable User In-Game Race Agenda"
                            description={
                                "When enabled, the bot will load your selected in-game race agenda instead of using the racing plan settings. Note that this will disable the farming fans and racing plan settings."
                            }
                            style={{ marginBottom: 16 }}
                        />

                        <CustomSelect
                            searchId="user-in-game-race-agenda"
                            searchTitle="Select User In-Game Race Agenda"
                            searchDescription="The in-game race agenda to use when 'Enable User In-Game Race Agenda' is enabled."
                            searchCondition={enableUserInGameRaceAgenda}
                            parentId="enable-user-in-game-race-agenda"
                            placeholder="Select an Agenda"
                            width="100%"
                            options={[
                                { value: "Agenda 1", label: "Agenda 1" },
                                { value: "Agenda 2", label: "Agenda 2" },
                                { value: "Agenda 3", label: "Agenda 3" },
                                { value: "Agenda 4", label: "Agenda 4" },
                                { value: "Agenda 5", label: "Agenda 5" },
                                { value: "Agenda 6", label: "Agenda 6" },
                                { value: "Agenda 7", label: "Agenda 7" },
                                { value: "Agenda 8", label: "Agenda 8" },
                            ]}
                            value={racingSettings.selectedUserAgenda}
                            onValueChange={(value) => updateRacingSetting("selectedUserAgenda", value)}
                            style={{ marginBottom: 16 }}
                        />

                        <SearchableItem
                            id="custom-agenda-title"
                            title="Custom Agenda Title"
                            description="If you renamed your agenda in-game, enter the custom title here. Leave blank to use the selected agenda name above."
                            condition={enableUserInGameRaceAgenda}
                            parentId="enable-user-in-game-race-agenda"
                            style={{ marginBottom: 16 }}
                        >
                            <Text style={styles.inputLabel}>Custom Agenda Title (Optional)</Text>
                            <Text style={styles.inputDescription}>If you renamed your agenda in-game, enter the custom title here. Leave blank to use the selected agenda name above.</Text>
                            <TextInput
                                style={[styles.input, !enableUserInGameRaceAgenda && { opacity: 0.5 }]}
                                value={customAgendaTitle}
                                onChangeText={(text) => updateRacingSetting("customAgendaTitle", text)}
                                placeholder="Leave blank to use selected agenda name"
                                placeholderTextColor={"gray"}
                                editable={enableUserInGameRaceAgenda}
                                autoCapitalize="none"
                                autoCorrect={false}
                            />
                        </SearchableItem>

                        <CustomCheckbox
                            searchId="limit-races-to-in-game-agenda"
                            searchCondition={enableUserInGameRaceAgenda}
                            parentId="enable-user-in-game-race-agenda"
                            checked={limitRacesToInGameAgenda}
                            onCheckedChange={(checked) => updateRacingSetting("limitRacesToInGameAgenda", checked)}
                            label="Limit Extra Races to Agenda"
                            description="When enabled, the bot will override the racing behavior of any scenario such that it will not run any extra races except for the ones scheduled by the selected user's in-game racing agenda."
                            style={{ marginBottom: 16 }}
                        />

                        <CustomCheckbox
                            searchId="skip-summer-training-for-agenda"
                            searchCondition={enableUserInGameRaceAgenda}
                            parentId="enable-user-in-game-race-agenda"
                            checked={skipSummerTrainingForAgenda}
                            onCheckedChange={(checked) => updateRacingSetting("skipSummerTrainingForAgenda", checked)}
                            label="Skip Summer Training for Agenda"
                            description="When enabled, the bot will perform scheduled races from the in-game racing agenda during Summer instead of prioritizing Summer training. Note that this requires 'Enable User In-Game Race Agenda' to be enabled."
                            style={{ marginBottom: 16 }}
                        />

                        <SearchableItem
                            id="preferred-terrain"
                            title="Preferred Terrain"
                            description="Prefer Turf or Dirt when picking extra and fan races. Standard racing and fan emergencies choose matching races first and fall back to an off-surface race only if none match and the trainee has B+ aptitude on that surface (Force Racing overrides the lock if nothing else matches). Racing Plan skips racing on a check turn if no race matches the filters; once on the race screen (or in a fan emergency), it prefers matching terrain and falls back to B+ aptitude-qualified races when none match."
                            style={styles.section}
                        >
                            <Text style={styles.sectionTitle}>Preferred Terrain</Text>
                            <Text style={styles.inputDescription}>
                                Prefer Turf or Dirt when picking extra and fan races. Standard racing and fan emergencies choose matching races first and fall back to an off-surface race only if none
                                match and the trainee has B+ aptitude on that surface (Force Racing overrides the lock if nothing else matches). Racing Plan skips racing on a check turn if no race
                                matches the filters; once on the race screen (or in a fan emergency), it prefers matching terrain and falls back to B+ aptitude-qualified races when none match.
                            </Text>
                            <View style={{ flexDirection: "row" }}>
                                {["Any", "Turf", "Dirt"].map((terrain) => (
                                    <TouchableOpacity
                                        key={terrain}
                                        onPress={() => updateRacingSetting("preferredTerrain", terrain)}
                                        style={[
                                            styles.terrainButton,
                                            {
                                                backgroundColor: preferredTerrain === terrain ? colors.primary : colors.card,
                                            },
                                        ]}
                                    >
                                        <Text
                                            style={[
                                                styles.terrainButtonText,
                                                {
                                                    color: preferredTerrain === terrain ? colors.background : colors.foreground,
                                                },
                                            ]}
                                        >
                                            {terrain}
                                        </Text>
                                    </TouchableOpacity>
                                ))}
                            </View>
                        </SearchableItem>

                        <SearchableItem
                            id="preferred-race-distances"
                            title="Preferred Race Distances"
                            description="Prefer specific race distances for extra and fan races. Standard racing chooses matching distances first, skips off-distance voluntary races when none match, and falls back for required fan or trophy goals, goal race points requirements, fan emergencies, or Force Racing. Racing Plan skips racing on a check turn if no race matches the filters; once on the race screen, it prefers matching distances and falls back to B+ aptitude-qualified races when none match (and in fan emergencies)."
                            style={styles.section}
                        >
                            <Text style={styles.sectionTitle}>Preferred Race Distances</Text>
                            <Text style={styles.inputDescription}>
                                Prefer specific race distances for extra and fan races. Standard racing chooses matching distances first, skips off-distance voluntary races when none match, and falls
                                back for required fan or trophy goals, goal race points requirements, fan emergencies, or Force Racing. Racing Plan skips racing on a check turn if no race matches the
                                filters; once on the race screen, it prefers matching distances and falls back to B+ aptitude-qualified races when none match (and in fan emergencies).
                            </Text>
                            <View style={{ flexDirection: "row", flexWrap: "wrap" }}>
                                {["Short", "Mile", "Medium", "Long"].map((distance) => (
                                    <TouchableOpacity
                                        key={distance}
                                        onPress={() => toggleDistance(distance)}
                                        style={[
                                            styles.terrainButton,
                                            {
                                                backgroundColor: preferredDistances.includes(distance) ? colors.primary : colors.card,
                                            },
                                        ]}
                                    >
                                        <Text
                                            style={[
                                                styles.terrainButtonText,
                                                {
                                                    color: preferredDistances.includes(distance) ? colors.background : colors.foreground,
                                                },
                                            ]}
                                        >
                                            {distance}
                                        </Text>
                                    </TouchableOpacity>
                                ))}
                            </View>
                        </SearchableItem>

                        <NavigationLink
                            title="Go to Racing Plan Settings"
                            description="Configure prioritized races to target including enabling additional filters for race selection."
                            disabled={!enableFarmingFans || enableForceRacing || enableUserInGameRaceAgenda}
                            disabledDescription="Farming Fans must be enabled and Force Racing and User In-Game Race Agenda settings must be disabled in order to use the Racing Plan Settings."
                            onPress={() => navigation.navigate("RacingPlanSettings" as never)}
                            style={{ ...styles.section, marginTop: 0 }}
                        />
                    </View>
                </ScrollView>
            </SearchPageProvider>
        </View>
    )
}

export default RacingSettings
