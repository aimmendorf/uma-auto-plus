package com.steve1316.uma_android_automation.bot

import com.steve1316.automation_library.utils.MessageLog
import com.steve1316.automation_library.utils.SettingsHelper
import com.steve1316.uma_android_automation.MainActivity
import com.steve1316.uma_android_automation.bot.Campaign
import com.steve1316.uma_android_automation.components.ButtonClose
import com.steve1316.uma_android_automation.components.ButtonNext
import com.steve1316.uma_android_automation.components.IconTrainingEventHorseshoe
import com.steve1316.uma_android_automation.types.Mood
import com.steve1316.uma_android_automation.types.NegativeStatus
import com.steve1316.uma_android_automation.types.PositiveStatus
import com.steve1316.uma_android_automation.utils.GrandmastersGeometry
import com.steve1316.uma_android_automation.utils.SparkPixelSampler
import com.steve1316.uma_android_automation.utils.grandmastersThoseWhoRanBeforeCharmedRows
import com.steve1316.uma_android_automation.utils.grandmastersThoseWhoRanBeforeRowTitleBounds
import com.steve1316.uma_android_automation.utils.grandmastersThoseWhoRanBeforeScreenPresent
import com.steve1316.uma_android_automation.utils.parseThoseWhoRanBeforeRowGoddess
import com.steve1316.uma_android_automation.utils.selectThoseWhoRanBeforeOption
import net.ricecode.similarity.JaroWinklerStrategy
import net.ricecode.similarity.StringSimilarityServiceImpl
import org.json.JSONObject
import org.opencv.core.Point

/**
 * This class is responsible for detecting, analyzing, and responding to Training Events.
 *
 * @property game The [Game] instance for interacting with the game state.
 * @property campaign The [Campaign] instance for accessing campaign-specific data.
 */
class TrainingEvent(private val game: Game, private val campaign: Campaign) {
    /** Recognizer used to perform OCR and string matching for Training Events. */
    private val trainingEventRecognizer: TrainingEventRecognizer = TrainingEventRecognizer(game, game.imageUtils)

    /**
     * The five-row Acupuncture choice last tapped, until the screen it opens is identified; null normally. Dropped by
     * [ACUPUNCTURE_GATE_WINDOW_MILLIS], the Main Screen early return and the identity checks in
     * [decideAcupunctureGateAction], so no single mechanism is relied on.
     */
    private var pendingAcupunctureTreatment: AcupuncturePendingTreatment? = null

    /** The turn on which a 2-option Tutorial was last answered with its last option; null before any. */
    private var tutorialLastOptionTurn: Int? = null

    /** Whether to prioritize options that provide energy gains. */
    private val enablePrioritizeEnergyOptions: Boolean = SettingsHelper.getBooleanSetting("trainingEvent", "enablePrioritizeEnergyOptions")

    /** Special event overrides loaded from SQLite settings. */
    private val specialEventOverrides: Map<String, EventOverride> =
        try {
            val overridesString = SettingsHelper.getStringSetting("trainingEvent", "specialEventOverrides")
            if (overridesString.isNotEmpty()) {
                val jsonObject = JSONObject(overridesString)
                val overridesMap = mutableMapOf<String, EventOverride>()
                jsonObject.keys().forEach { eventName ->
                    val eventData = jsonObject.getJSONObject(eventName)
                    overridesMap[eventName] =
                        EventOverride(
                            selectedOption = eventData.getString("selectedOption"),
                            requiresConfirmation = eventData.getBoolean("requiresConfirmation"),
                        )
                }
                overridesMap
            } else {
                emptyMap()
            }
        } catch (e: Exception) {
            MessageLog.w(TAG, "[WARN] specialEventOverrides:: Could not parse special event overrides: ${e.message}")
            emptyMap()
        }

    /** Character event overrides loaded from SQLite settings. */
    private val characterEventOverrides: Map<String, Int> =
        try {
            val overridesString = SettingsHelper.getStringSetting("trainingEvent", "characterEventOverrides")
            if (overridesString.isNotEmpty()) {
                val jsonObject = JSONObject(overridesString)
                val overridesMap = mutableMapOf<String, Int>()
                jsonObject.keys().forEach { eventKey ->
                    overridesMap[eventKey] = jsonObject.getInt(eventKey)
                }
                overridesMap
            } else {
                emptyMap()
            }
        } catch (e: Exception) {
            MessageLog.w(TAG, "[WARN] characterEventOverrides:: Could not parse character event overrides: ${e.message}")
            emptyMap()
        }

    /** Support event overrides loaded from SQLite settings. */
    private val supportEventOverrides: Map<String, Int> =
        try {
            val overridesString = SettingsHelper.getStringSetting("trainingEvent", "supportEventOverrides")
            parseSupportEventOverrides(overridesString)
        } catch (e: Exception) {
            MessageLog.w(TAG, "[WARN] supportEventOverrides:: Could not parse support event overrides: ${e.message}")
            emptyMap()
        }

    /** Trackblazer skill hints (Nimble Navigator, Uma Stan) that always win an option choice; lowercased for a single contains check. */
    private val priorityScenarioSkillHints: List<String> =
        listOf(
            "nimble navigator",
            "uma stan",
        )

    /** Scenario event overrides loaded from SQLite settings. */
    private val scenarioEventOverrides: Map<String, Int> =
        try {
            val overridesString = SettingsHelper.getStringSetting("trainingEvent", "scenarioEventOverrides")
            if (overridesString.isNotEmpty()) {
                val jsonObject = JSONObject(overridesString)
                val overridesMap = mutableMapOf<String, Int>()
                jsonObject.keys().forEach { eventKey ->
                    overridesMap[eventKey] = jsonObject.getInt(eventKey)
                }
                overridesMap
            } else {
                emptyMap()
            }
        } catch (e: Exception) {
            MessageLog.w(TAG, "[WARN] scenarioEventOverrides:: Could not parse scenario event overrides: ${e.message}")
            emptyMap()
        }

    /**
     * Store the override settings for a special Training Event.
     *
     * @property selectedOption The name of the option to select.
     * @property requiresConfirmation Whether the selection requires a confirmation dialog.
     */
    data class EventOverride(val selectedOption: String, val requiresConfirmation: Boolean)

    /** [acceptedAtIndex] indexes the confirming capture so the caller reuses its coordinates, not an earlier partial one's. */
    data class StableOptionCount(val count: Int, val acceptedAtIndex: Int)

    enum class OptionTapAction {
        USE_ROW,

        RESCAN,

        CLAMP_TO_LAST_ROW,

        NO_ROWS_AVAILABLE,
    }

    data class OptionTapPlan(val action: OptionTapAction, val rowIndex: Int)

    data class SpecialOptionDecision(val optionIndex: Int, val usedCharacterOverride: Boolean, val clamped: Boolean)

    /**
     * A five-row Acupuncture choice just tapped, held to recognize the second screen the game answers with.
     * [initialOptionTapped] is only ever true; checked so a state that says otherwise is discarded.
     */
    data class AcupuncturePendingTreatment(
        val eventKey: String,
        val traineeName: String,
        val optionIndex: Int,
        val expectedOptionCount: Int,
        val tappedAtMillis: Long,
        val initialOptionTapped: Boolean = true,
    )

    data class AcupunctureGateInput(
        val eventKey: String,
        val traineeName: String,
        val visibleOptionCount: Int?,
        val nowMillis: Long,
    )

    enum class AcupunctureGateAction {
        NONE,

        DECLINE_AND_CLEAR,

        CLEAR_STALE,
    }

    companion object {
        private val TAG: String = "[${MainActivity.loggerTag}]TrainingEvent"

        /** Legacy support card names aliased to their current in-game key so saved overrides keep resolving. */
        private val SUPPORT_CARD_NAME_ALIASES: Map<String, String> =
            mapOf("Ancestors & Guides" to "Progenitors and Guides")

        internal fun canonicalSupportEventOverrideKey(eventKey: String): String {
            val sep = eventKey.indexOf('|')
            if (sep <= 0) return eventKey
            val cardName = eventKey.substring(0, sep)
            val mapped = SUPPORT_CARD_NAME_ALIASES[cardName] ?: return eventKey
            return "$mapped${eventKey.substring(sep)}"
        }

        internal fun parseSupportEventOverrides(overridesString: String): Map<String, Int> {
            if (overridesString.isEmpty()) return emptyMap()
            val jsonObject = JSONObject(overridesString)
            val overridesMap = mutableMapOf<String, Int>()
            val legacyKeys = mutableListOf<String>()
            jsonObject.keys().forEach { eventKey ->
                val canonical = canonicalSupportEventOverrideKey(eventKey)
                if (canonical != eventKey) {
                    legacyKeys.add(eventKey)
                } else {
                    overridesMap[eventKey] = jsonObject.getInt(eventKey)
                }
            }
            for (legacyKey in legacyKeys) {
                val canonical = canonicalSupportEventOverrideKey(legacyKey)
                overridesMap.putIfAbsent(canonical, jsonObject.getInt(legacyKey))
            }
            return overridesMap
        }

        /**
         * Require OCR confidence to meet the configured floor before matching the Grandmasters
         * goddess choice event by title alone, so a weak misread on another 3-option event does
         * not hijack option selection. The visual pixel probe stays independent of OCR confidence.
         */
        internal fun isGrandmastersGoddessTitleMatch(
            eventTitle: String,
            confidence: Double,
            minimumConfidence: Double,
        ): Boolean = confidence >= minimumConfidence && eventTitle.lowercase().contains("those who ran before")

        /** Matches *Progenitors and Guides*' repeatable after-training fragment choice event by title substring. */
        internal fun isGrandmastersAncestorsEventTitle(eventTitle: String): Boolean =
            eventTitle.lowercase().contains("a change of pace with the goddesses")

        /**
         * Unity Cup's 2-option Tutorial ends on its last option. Grand Concert follows "That's all, thank you." with "Are you sure?"
         * ("Yep!" / "On second thought..."), where the last option reopens the menu. In Grand Concert, a 2-option Tutorial already
         * answered with its last option this turn is that loop, whatever the read.
         */
        internal fun tutorialTwoOptionChoice(
            firstText: String,
            lastText: String,
            answeredLastThisTurn: Boolean,
        ): Int {
            val confirm = firstText.trim().startsWith("yep", ignoreCase = true) || lastText.contains("thought", ignoreCase = true)
            return if (confirm || answeredLastThisTurn) 0 else 1
        }

        /**
         * With Prioritize Energy on, energy outweighs any stat only while it is short (below 50%): above that, a small energy gain beat a much
         * larger stat gain even at full energy. Otherwise the weight falls as energy rises and is zero from 90%.
         */
        internal fun eventEnergyMultiplier(currentEnergy: Int, prioritizeEnergy: Boolean): Int =
            when {
                prioritizeEnergy && currentEnergy < 50 -> 100
                currentEnergy < 30 -> 4
                currentEnergy < 50 -> 3
                currentEnergy < 70 -> 2
                currentEnergy >= 90 -> 0
                else -> 1
            }

        /** The "or (~N%)" line between two outcomes of a "Randomly either" option. */
        private val RANDOM_OUTCOME_CHANCE = Regex("(?i)^or \\(~?(\\d+)%\\)$")

        /**
         * A "Randomly either" option gives only one outcome (split by divider and "or (~N%)" lines), so it is weighed by what it is likely to give;
         * its header line keeps its own weight.
         */
        internal fun weighEventOption(lines: List<String>, weighLine: (String) -> Int): Int {
            val header = lines.indexOfFirst { it.isNotBlank() }
            if (header < 0 || !lines[header].trim().startsWith("Randomly either", ignoreCase = true)) return lines.sumOf(weighLine)
            val outcomes = mutableListOf<Pair<Int, Int?>>()
            var current: Int? = null
            var currentChance: Int? = null
            var statedChance: Int? = null
            for (line in lines.drop(header + 1)) {
                val trimmed = line.trim()
                val chance = RANDOM_OUTCOME_CHANCE.matchEntire(trimmed)
                if (trimmed.length >= 5 && trimmed.substring(0, 5).all { it == '-' } || chance != null) {
                    current?.let { outcomes.add(it to currentChance) }
                    current = null
                    if (chance != null) statedChance = chance.groupValues[1].toInt()
                } else if (trimmed.isNotEmpty()) {
                    if (current == null) {
                        currentChance = statedChance
                        statedChance = null
                    }
                    current = (current ?: 0) + weighLine(line)
                }
            }
            current?.let { outcomes.add(it to currentChance) }
            return weighLine(lines[header]) + expectedOutcomeWeight(outcomes)
        }

        /**
         * Each outcome at its stated chance, the rest shared evenly by outcomes stating none (the data states it only on the second of two,
         * "or (~70%)", leaving the first 30%). Without stated chances, or when they do not add up, outcomes count equally.
         */
        internal fun expectedOutcomeWeight(outcomes: List<Pair<Int, Int?>>): Int {
            if (outcomes.isEmpty()) return 0
            val stated = outcomes.sumOf { it.second ?: 0 }
            val unstated = outcomes.count { it.second == null }
            if (stated == 0 || stated > 100 || unstated == 0 && stated != 100) return outcomes.sumOf { it.first } / outcomes.size
            val shareOfRest = if (unstated == 0) 0.0 else (100 - stated).toDouble() / unstated
            return (outcomes.sumOf { (weight, chance) -> weight * (chance?.toDouble() ?: shareOfRest) } / 100.0).toInt()
        }

        const val OPTION_ROW_MAX_CAPTURES = 4

        /** Seconds between option-row captures; four captures add at most ~0.6s. */
        const val OPTION_ROW_CAPTURE_INTERVAL = 0.2

        /**
         * A partially rendered event screen reports fewer rows than it ends up having (the Unity Cup tutorial crashed on it). Two or more
         * rows are accepted once two consecutive captures agree and no earlier capture saw MORE (rows appear, they do not vanish). One row
         * only when every capture of the full budget saw exactly one: it is also what a half-drawn two-option screen reads and what hands a
         * race result to a one-option card event, so `[1,1,2,2]` settles on 2 and `[1,1,1,2]` on nothing. Zero never qualifies (a failed capture).
         */
        fun acceptStableOptionCount(observations: List<Int>, requiredObservationCount: Int = OPTION_ROW_MAX_CAPTURES): StableOptionCount? {
            // Counts of two or more: two consecutive agreeing captures, never below an earlier peak.
            var highestSeen = 0
            for (index in observations.indices) {
                val current = observations[index]
                if (index > 0 && current >= 2 && current == observations[index - 1] && current >= highestSeen) {
                    return StableOptionCount(current, index)
                }
                if (current > highestSeen) highestSeen = current
            }

            // A single row: only on a complete window that never showed anything else.
            if (observations.size >= requiredObservationCount && observations.all { it == 1 }) {
                return StableOptionCount(1, observations.size - 1)
            }

            return null
        }

        /**
         * The row list is read before OCR, so it can be short by tap time; tapping row 0 would silently drop the configured
         * option, so a short list gets one refresh and a still-short list is reported.
         */
        fun planOptionTap(selectedIndex: Int, availableRows: Int, rescanned: Boolean): OptionTapPlan =
            when {
                selectedIndex in 0 until availableRows -> OptionTapPlan(OptionTapAction.USE_ROW, selectedIndex)
                !rescanned -> OptionTapPlan(OptionTapAction.RESCAN, selectedIndex)
                availableRows > 0 -> OptionTapPlan(OptionTapAction.CLAMP_TO_LAST_ROW, availableRows - 1)
                else -> OptionTapPlan(OptionTapAction.NO_ROWS_AVAILABLE, -1)
            }

        /** False (safe first-option default) with no rewards or a non-special match below the confidence floor; special events bypass it, matched by distinctive substrings. */
        fun shouldActOnEventMatch(
            eventRewards: List<String>,
            specialEventHandled: Boolean,
            confidence: Double,
            minimumConfidence: Double,
        ): Boolean {
            if (eventRewards.isEmpty() || eventRewards[0] == "") return false
            return specialEventHandled || confidence >= minimumConfidence
        }

        /** "Option 5: Energy +10" -> 4; "Default" is the first option; null with no option number. */
        fun parseSpecialOverrideOptionIndex(selectedOption: String): Int? {
            if (selectedOption == "Default") return 0
            val optionMatch = Regex("Option (\\d+)").find(selectedOption) ?: return null
            return optionMatch.groupValues[1].toInt() - 1
        }

        /**
         * Pure so the index path is testable. Clamping is a last-resort repair for data disagreeing with the settings, NOT how a one- vs
         * two-option copy is chosen: that is [TrainingEventRecognizer.selectSpecialEvent], from the on-screen option count. An
         * [eventOptionCount] of 0 means unknown and passes the index through.
         */
        fun decideSpecialEventOption(specialOverrideIndex: Int, characterOverrideIndex: Int?, eventOptionCount: Int): SpecialOptionDecision {
            val requested = characterOverrideIndex ?: specialOverrideIndex
            val usedCharacterOverride = characterOverrideIndex != null
            val resolved =
                when {
                    requested < 0 -> 0
                    eventOptionCount > 0 && requested >= eventOptionCount -> eventOptionCount - 1
                    else -> requested
                }
            return SpecialOptionDecision(resolved, usedCharacterOverride, clamped = resolved != requested)
        }

        /**
         * The shared event whose option tap yields a second screen repeating its title: five treatments, then a two-row "Decline." /
         * "Reconsider." gate. Matched by exact identity, not "Acupuncture": Sasami Anshinzawa's support events carry that word too and
         * are ordinary single-stage events.
         */
        const val ACUPUNCTURE_TREATMENT_EVENT_KEY = "Acupuncture (Just an Acupuncturist, No Worries! ☆)"

        const val ACUPUNCTURE_TREATMENT_OPTION_COUNT = 5

        const val ACUPUNCTURE_GATE_OPTION_COUNT = 2

        /**
         * Row 0 ends the event (decline payout; the previous build tapped it and the game committed); row 1 returns to the
         * five choices, which is what the generic last-row repair was tapping.
         */
        const val ACUPUNCTURE_GATE_DECLINE_ROW = 0

        /** Recorded cycles took about 5.5s from option tap to gate; a screen arriving much later belongs to something else. */
        const val ACUPUNCTURE_GATE_WINDOW_MILLIS = 15_000L

        fun isAcupunctureTreatmentEvent(eventTitle: String): Boolean =
            TrainingEventRecognizer.cleanTitle(eventTitle) == TrainingEventRecognizer.cleanTitle(ACUPUNCTURE_TREATMENT_EVENT_KEY)

        /**
         * The gate answers an option tap with a two-row "Decline." / "Reconsider." screen carrying the same title; Reconsider returns to the
         * five choices, so the generic short-list repair taps it and loops (three cycles recorded live). A two-row screen proves nothing alone,
         * so the gate is only recognized against this class's own tap. Anything that CONTRADICTS the pending tap discards it; anything merely
         * UNPROVEN (an unreadable count) leaves it for the next look or to expire.
         */
        fun decideAcupunctureGateAction(pending: AcupuncturePendingTreatment?, input: AcupunctureGateInput): AcupunctureGateAction {
            if (pending == null) return AcupunctureGateAction.NONE
            if (input.nowMillis - pending.tappedAtMillis > ACUPUNCTURE_GATE_WINDOW_MILLIS) return AcupunctureGateAction.CLEAR_STALE
            // State is only ever built around an issued tap, so one that says otherwise is corrupt.
            if (!pending.initialOptionTapped) return AcupunctureGateAction.CLEAR_STALE
            if (TrainingEventRecognizer.cleanTitle(input.eventKey) != TrainingEventRecognizer.cleanTitle(pending.eventKey)) {
                return AcupunctureGateAction.CLEAR_STALE
            }
            if (input.traineeName != pending.traineeName) return AcupunctureGateAction.CLEAR_STALE
            // An unreadable count is not evidence about the shape of the screen, so it decides nothing.
            if (!TrainingEventRecognizer.isAuthoritativeOptionCount(input.visibleOptionCount)) return AcupunctureGateAction.NONE
            return when (input.visibleOptionCount) {
                ACUPUNCTURE_GATE_OPTION_COUNT -> AcupunctureGateAction.DECLINE_AND_CLEAR
                // The choice list is on screen again; ordinary handling picks from it as usual.
                pending.expectedOptionCount -> AcupunctureGateAction.NONE
                else -> AcupunctureGateAction.CLEAR_STALE
            }
        }
    }

    // //////////////////////////////////////////////////////////////////////////////////////////////////
    // //////////////////////////////////////////////////////////////////////////////////////////////////

    /**
     * Check if the given event title matches any special event overrides.
     *
     * @param eventTitle The detected event title from OCR.
     * @return A [Pair] containing the option index (0-based) and whether confirmation is required, or null if no override is found.
     */
    private fun checkSpecialEventOverride(eventTitle: String): Pair<Int, Boolean>? {
        for ((eventName, patterns) in trainingEventRecognizer.eventPatterns) {
            val override = specialEventOverrides[eventName]
            if (override != null) {
                // Check if any pattern matches the event title.
                val matches = patterns.any { pattern -> eventTitle.contains(pattern) }
                if (matches) {
                    MessageLog.v(TAG, "[TRAINING_EVENT] Detected special event: $eventName")

                    // Parse the option number from the setting (e.g., "Option 5: Energy +10" -> 5).
                    val optionIndex = parseSpecialOverrideOptionIndex(override.selectedOption)
                    if (optionIndex == null) {
                        MessageLog.w(TAG, "[WARN] checkSpecialEventOverride:: Could not parse option number from setting: ${override.selectedOption}. Using option 1 by default.")
                        return Pair(0, override.requiresConfirmation)
                    }
                    if (override.selectedOption == "Default") {
                        MessageLog.v(TAG, "[TRAINING_EVENT] Selecting Option 1 according to special event override.")
                    } else {
                        MessageLog.v(TAG, "[TRAINING_EVENT] Using setting: ${override.selectedOption} (Option ${optionIndex + 1})")
                    }

                    return Pair(optionIndex, override.requiresConfirmation)
                }
            }
        }

        return null
    }

    /**
     * Check if the given character event matches any character event overrides.
     *
     * @param characterName The detected character name.
     * @param eventTitle The detected event title from OCR.
     * @return The 0-based option index if an override is found, otherwise null.
     */
    private fun checkCharacterEventOverride(characterName: String, eventTitle: String): Int? {
        if (characterName.isEmpty()) return null

        val eventKey = "$characterName|$eventTitle"
        val override = characterEventOverrides[eventKey]
        if (override != null) {
            MessageLog.v(TAG, "[TRAINING_EVENT] Detected character event override: $eventKey -> Option ${override + 1}")
            return override
        }

        return null
    }

    /**
     * Check if the given support event matches any support event overrides.
     *
     * @param supportName The detected support card name.
     * @param eventTitle The detected event title from OCR.
     * @return The 0-based option index if an override is found, otherwise null.
     */
    private fun checkSupportEventOverride(supportName: String, eventTitle: String): Int? {
        if (supportName.isEmpty()) return null

        val eventKey = canonicalSupportEventOverrideKey("$supportName|$eventTitle")
        val override = supportEventOverrides[eventKey]
        if (override != null) {
            MessageLog.v(TAG, "[TRAINING_EVENT] Detected support event override: $eventKey -> Option ${override + 1}")
            return override
        }

        return null
    }

    /**
     * Check if the given scenario event matches any scenario event overrides.
     *
     * @param scenarioName The detected scenario name.
     * @param eventTitle The detected event title from OCR.
     * @return The 0-based option index if an override is found, otherwise null.
     */
    private fun checkScenarioEventOverride(scenarioName: String, eventTitle: String): Int? {
        if (scenarioName.isEmpty()) return null

        val eventKey = "$scenarioName|$eventTitle"
        val override = scenarioEventOverrides[eventKey]
        if (override != null) {
            MessageLog.v(TAG, "[TRAINING_EVENT] Detected scenario event override: $eventKey -> Option ${override + 1}")
            return override
        }

        return null
    }

    /** One option row's text, from the same crop beside its icon as the team-name read; empty when unreadable. */
    private fun readTutorialOptionText(
        optionCenter: Point,
        index: Int,
    ): String =
        game.imageUtils
            .performOCROnRegion(
                game.imageUtils.getSourceBitmap(),
                game.imageUtils.relX(optionCenter.x, 45),
                game.imageUtils.relY(optionCenter.y, -30),
                800,
                55,
                useThreshold = false,
                useGrayscale = true,
                scale = 1.0,
                ocrEngine = "tesseract",
                debugName = "tutorial_option_${index + 1}",
            ).trim()

    /**
     * Select the team name for the Unity Cup "A Team at Last" event.
     *
     * This event is unique because it may have between zero and five options. The last option is always the default "Team Carrot", while other options are character suggestions detected via OCR.
     *
     * @param optionLocations The list of detected option locations.
     * @return The 0-based index of the option to select, defaulting to 0 if no match is found.
     */
    private fun selectUnityCupTeamNameEvent(optionLocations: ArrayList<Point>): Int {
        val numOptions = optionLocations.size
        MessageLog.v(TAG, "[TRAINING_EVENT] Handling \"A Team at Last\" event with $numOptions option(s).")

        // If zero or one options are detected, return the first option index (auto-completed or single option).
        if (numOptions <= 1) {
            MessageLog.v(TAG, "[TRAINING_EVENT] Event has $numOptions option(s). Selecting first/only option.")
            return 0
        }

        // Retrieve the user preference for team name from settings.
        val override = specialEventOverrides["A Team at Last"]
        val selectedPreference = override?.selectedOption ?: "Default"
        MessageLog.i(TAG, "[TRAINING_EVENT] User preference for team name: $selectedPreference")

        // Return the first option index if the user preference is "Default".
        if (selectedPreference == "Default") {
            MessageLog.v(TAG, "[TRAINING_EVENT] Using default preference, selecting first option.")
            return 0
        }

        // Return the last option index if the user preference is "Team Carrot (Last Option)".
        if (selectedPreference == "Team Carrot (Last Option)") {
            MessageLog.v(TAG, "[TRAINING_EVENT] Using Team Carrot preference, selecting last option.")
            return numOptions - 1
        }

        // List possible team name character suggestions (excluding "Team Carrot").
        val teamNameOptions =
            listOf(
                "Happy Hoppers, like Taiki suggested",
                "Sunny Runners, like Fukukitaru suggested",
                "Carrot Pudding, like Urara suggested",
                "Blue Bloom, like Rice Shower suggested",
            )

        // Perform OCR on each option except the last one.
        val sourceBitmap = game.imageUtils.getSourceBitmap()
        val detectedOptions = mutableListOf<Pair<Int, String>>()

        for (i in 0 until numOptions - 1) {
            val optionCenter = optionLocations[i]
            val cropX = game.imageUtils.relX(optionCenter.x, 45)
            val cropY = game.imageUtils.relY(optionCenter.y, -30)
            val cropWidth = 800
            val cropHeight = 55

            val ocrText =
                game.imageUtils.performOCROnRegion(
                    sourceBitmap,
                    cropX,
                    cropY,
                    cropWidth,
                    cropHeight,
                    useThreshold = false,
                    useGrayscale = true,
                    scale = 1.0,
                    ocrEngine = "tesseract",
                    debugName = "selectUnityCupTeamNameEvent_option_${i + 1}",
                )

            MessageLog.i(TAG, "[TRAINING_EVENT] Option ${i + 1} OCR result: \"$ocrText\"")
            if (ocrText.isNotEmpty()) {
                detectedOptions.add(Pair(i, ocrText))
            }
        }

        // Find the best match for the user preference using string similarity.
        var bestMatchIndex = 0
        var bestMatchScore = 0.0

        for ((optionIndex, ocrText) in detectedOptions) {
            for (teamName in teamNameOptions) {
                // Perform exact containment check first.
                if (ocrText.contains(teamName, ignoreCase = true) || teamName.contains(ocrText, ignoreCase = true)) {
                    if (teamName == selectedPreference) {
                        MessageLog.v(TAG, "[TRAINING_EVENT] Found exact match for \"$selectedPreference\" at option ${optionIndex + 1}.")
                        return optionIndex
                    }
                }

                // Check similarity if this team name matches the user preference.
                if (teamName == selectedPreference) {
                    val score = StringSimilarityServiceImpl(JaroWinklerStrategy()).score(ocrText.lowercase(), teamName.lowercase())

                    if (score > bestMatchScore) {
                        bestMatchScore = score
                        bestMatchIndex = optionIndex
                        MessageLog.i(TAG, "[TRAINING_EVENT] Option ${optionIndex + 1} matches preference with score: ${game.decimalFormat.format(score)}")
                    }
                }
            }
        }

        // Return the best matching index if the similarity score is high enough.
        if (bestMatchScore >= 0.8) {
            MessageLog.v(TAG, "[TRAINING_EVENT] Selected option ${bestMatchIndex + 1} based on similarity match (score: ${game.decimalFormat.format(bestMatchScore)}).")
            return bestMatchIndex
        }

        // Fallback to selecting the first option if no suitable match is found.
        MessageLog.v(TAG, "[TRAINING_EVENT] No good match found for preference. Falling back to first option.")
        return 0
    }

    /**
     * Print a formatted summary of the Training Event and the selected option.
     *
     * @param eventTitle The detected event title from OCR.
     * @param ownerName The character or support card name that owns this event.
     * @param eventRewards List of reward strings for each option.
     * @param weights List of calculated weights for each option (can be null for override cases).
     * @param selectedOption The 0-based index of the selected option.
     * @param confidence The OCR matching confidence.
     */
    private fun printEventSummary(eventTitle: String, ownerName: String, eventRewards: ArrayList<String>, weights: List<Int>?, selectedOption: Int, confidence: Double) {
        val sb = StringBuilder()
        sb.appendLine("\n========== Training Event Summary ==========")

        val ownerInfo = if (ownerName.isNotEmpty()) " ($ownerName)" else ""
        val cleanedTitle = eventTitle.replace("\n", " ").replace("\r", "")
        sb.appendLine("Event: \"$cleanedTitle\"$ownerInfo [Confidence: ${game.decimalFormat.format(confidence)}]")
        sb.appendLine("Current Date: ${campaign.date}")
        sb.appendLine("")

        sb.appendLine("Options:")

        eventRewards.forEachIndexed { index, reward ->
            // Create a condensed reward summary by joining truncated lines.
            val rewardLines = reward.split("\n").filter { it.isNotBlank() && !it.startsWith("---") }
            val condensed =
                if (rewardLines.size <= 3) {
                    rewardLines.joinToString(", ")
                } else {
                    rewardLines.take(3).joinToString(", ") + "..."
                }

            val weightInfo = if (weights != null && index < weights.size) " [Weight: ${weights[index]}]" else ""
            val selectionMarker = if (index == selectedOption) " <---- SELECTED" else ""
            sb.appendLine("  Option ${index + 1}$weightInfo: $condensed$selectionMarker")
        }

        sb.appendLine("")
        sb.appendLine("Selected: Option ${selectedOption + 1}")
        sb.appendLine("============================================")
        MessageLog.v(TAG, sb.toString())
    }

    // //////////////////////////////////////////////////////////////////////////////////////////////////
    // //////////////////////////////////////////////////////////////////////////////////////////////////

    /** [trustedCount] null means unknown, never "no options"; [locations] come from the confirming capture, else the last one taken. */
    private data class OptionRowScan(val trustedCount: Int?, val locations: ArrayList<Point>, val observations: List<Int>)

    /** Gathers frames only; the acceptance rule lives in the pure [acceptStableOptionCount] so exact capture sequences can be tested. */
    private fun acquireStableOptionRows(): OptionRowScan {
        val observations = mutableListOf<Int>()
        val frames = mutableListOf<ArrayList<Point>>()
        var accepted: StableOptionCount? = null

        for (attempt in 0 until OPTION_ROW_MAX_CAPTURES) {
            if (attempt > 0) game.wait(OPTION_ROW_CAPTURE_INTERVAL)
            val locations: ArrayList<Point> = IconTrainingEventHorseshoe.findAll(game.imageUtils)
            observations.add(locations.size)
            frames.add(locations)
            accepted = acceptStableOptionCount(observations, requiredObservationCount = OPTION_ROW_MAX_CAPTURES)
            if (accepted != null) break
        }

        val trace = observations.joinToString(",")
        return if (accepted != null) {
            MessageLog.v(TAG, "[TRAINING_EVENT] Option rows settled at ${accepted.count} after ${observations.size} capture(s) [$trace].")
            OptionRowScan(accepted.count, frames[accepted.acceptedAtIndex], observations)
        } else {
            MessageLog.w(
                TAG,
                "[WARN] handleTrainingEvent:: Option row count never settled across ${observations.size} capture(s) [$trace]. " +
                    "Treating it as unknown; card-specific one-option events will not be selected on this event.",
            )
            OptionRowScan(null, frames.lastOrNull() ?: arrayListOf(), observations)
        }
    }

    /**
     * Handle the active Training Event. By default, it will select the first option.
     *
     * This method performs OCR to identify the event and its associated rewards. It then evaluates the options based on user preferences and character specific overrides to select the best possible
     * outcome.
     */
    private fun isGrandmastersGoddessChoiceEvent(eventTitle: String, confidence: Double): Boolean {
        if (isGrandmastersGoddessTitleMatch(eventTitle, confidence, trainingEventRecognizer.minimumConfidence)) return true
        val bitmap = game.imageUtils.getSourceBitmap()
        return grandmastersThoseWhoRanBeforeScreenPresent(SparkPixelSampler { x, y -> bitmap.getPixel(x, y) }, bitmap.width, bitmap.height)
    }

    fun handleTrainingEvent() {
        MessageLog.v(TAG, "\n********************")
        MessageLog.v(TAG, "[TRAINING_EVENT] Starting Training Event process on ${campaign.date}.")

        // Check if the bot is currently at the Main Screen.
        if (campaign.checkMainScreen()) {
            // The event flow is over; a pending treatment tap must not outlive this screen.
            pendingAcupunctureTreatment = null
            MessageLog.v(TAG, "[TRAINING_EVENT] Bot is at the Main Screen. Ending the Training Event process.")
            MessageLog.v(TAG, "********************")
            return
        }

        // Read option rows before recognition: the count is recognition input, since a one-option card-specific event (Gold City's race
        // results) and the two-option graded common event share a title and only the row count says which is showing. Repeated until
        // two captures agree, as one capture of a still-rendering screen can report fewer rows.
        game.wait(0.1)
        val optionRowScan = acquireStableOptionRows()
        val trainingOptionLocations: ArrayList<Point> = optionRowScan.locations

        val (eventRewards, confidence, eventTitle, characterOrSupportName) = trainingEventRecognizer.start(optionRowScan.trustedCount)

        // Answer the Acupuncture gate before choosing any option: its two rows repeat the five-choice event's title, so ordinary handling
        // would ask for the configured option again and the short-list repair would clamp onto the last row, which returns to the five choices.
        when (
            decideAcupunctureGateAction(
                pendingAcupunctureTreatment,
                AcupunctureGateInput(
                    eventKey = eventTitle,
                    traineeName = trainingEventRecognizer.resolveActiveTraineeName(),
                    visibleOptionCount = optionRowScan.trustedCount,
                    nowMillis = System.currentTimeMillis(),
                ),
            )
        ) {
            AcupunctureGateAction.DECLINE_AND_CLEAR -> {
                val declined = pendingAcupunctureTreatment
                // Cleared before the tap so no later pass can act on it a second time.
                pendingAcupunctureTreatment = null
                val declineRow = trainingOptionLocations.getOrNull(ACUPUNCTURE_GATE_DECLINE_ROW)
                if (declineRow != null) {
                    val configuredOption = (declined?.optionIndex ?: 0) + 1
                    // The last of the five rows is "Energy +10", the same no-treatment result as decline, so "not applied" would be false.
                    val configuredNote =
                        if (declined?.optionIndex == ACUPUNCTURE_TREATMENT_OPTION_COUNT - 1) {
                            "configured Option $configuredOption is the no-treatment choice this row already gives"
                        } else {
                            "configured treatment Option $configuredOption was not safely applied"
                        }
                    MessageLog.w(
                        TAG,
                        "[WARN] handleTrainingEvent:: Acupuncture treatment choice opened the Decline/Reconsider gate. " +
                            "Taking the decline row once to prevent a repeat loop; $configuredNote.",
                    )
                    game.tap(declineRow.x + game.imageUtils.relWidth(100), declineRow.y, IconTrainingEventHorseshoe.template.path)
                    MessageLog.v(TAG, "[TRAINING_EVENT] Process to handle detected Training Event completed.")
                    MessageLog.v(TAG, "********************")
                    return
                }
                MessageLog.w(TAG, "[WARN] handleTrainingEvent:: Recognized the Acupuncture decline gate but held no option row to tap. Falling through to ordinary handling.")
            }

            AcupunctureGateAction.CLEAR_STALE -> {
                pendingAcupunctureTreatment = null
                MessageLog.v(TAG, "[TRAINING_EVENT] Dropped the pending Acupuncture treatment state; this screen is not its gate.")
            }

            AcupunctureGateAction.NONE -> Unit
        }

        val regex = Regex("[a-zA-Z]+")
        var optionSelected = 0
        var specialEventHandled = false
        var isTutorialEvent = false
        var tutorialOptionCount = 0

        // Check for special event overrides first.
        val specialEventResult = checkSpecialEventOverride(eventTitle)

        // Handle Tutorial events by detecting the number of options on screen.
        if (eventTitle == "Tutorial") {
            isTutorialEvent = true
            // Its own scan: the Tutorial's 2-vs-5 branch turns on an exact count, and this runs after the OCR pass so a fresh tutorial panel has longer to render.
            val tutorialOptionLocations: ArrayList<Point> = IconTrainingEventHorseshoe.findAll(game.imageUtils)
            tutorialOptionCount = tutorialOptionLocations.size

            MessageLog.v(TAG, "[TRAINING_EVENT] Tutorial event detected for ${game.scenario}. Found $tutorialOptionCount option(s) on screen.")

            when (tutorialOptionCount) {
                2 -> {
                    val texts = tutorialOptionLocations.mapIndexed { i, location -> readTutorialOptionText(location, i) }
                    val turn = campaign.date.day
                    val repeated = GrandConcertScenario.matches(game.scenario) && tutorialLastOptionTurn == turn
                    optionSelected = tutorialTwoOptionChoice(texts[0], texts[1], repeated)
                    if (optionSelected == 1) {
                        tutorialLastOptionTurn = turn
                        MessageLog.v(TAG, "[TRAINING_EVENT] Selecting last option (option 2) to dismiss Tutorial.")
                    } else {
                        MessageLog.i(
                            TAG,
                            "[TRAINING_EVENT] Tutorial confirm (\"${texts[0]}\" / \"${texts[1]}\"${if (repeated) ", seen again this turn" else ""}): " +
                                "selecting option 1 to leave it; the last option reopens the menu.",
                        )
                    }
                }

                5 -> {
                    optionSelected = 4
                    MessageLog.v(TAG, "[TRAINING_EVENT] Selecting last option (option 5) first, then will select first option to close.")
                }

                else -> {
                    // Default to last option if count doesn't match expected values.
                    optionSelected = if (tutorialOptionCount > 0) tutorialOptionCount - 1 else 0
                    MessageLog.w(TAG, "[WARN] handleTrainingEvent:: Unexpected option count ($tutorialOptionCount). Selecting last option.")
                }
            }

            specialEventHandled = true
        } else if (eventTitle == "A Team at Last") {
            // Handle "A Team at Last" Unity Cup event specially.
            MessageLog.i(TAG, "[TRAINING_EVENT] \"A Team at Last\" event detected for Unity Cup.")
            // Its own scan for the same reason: this event's option count varies from zero to five and the OCR pass lets the panel settle.
            val teamNameOptionLocations: ArrayList<Point> = IconTrainingEventHorseshoe.findAll(game.imageUtils)
            optionSelected = selectUnityCupTeamNameEvent(teamNameOptionLocations)
            specialEventHandled = true
        } else if (GrandmastersScenario.matches(game.scenario) && trainingOptionLocations.size == 3 && isGrandmastersGoddessChoiceEvent(eventTitle, confidence)) {
            val bitmap = game.imageUtils.getSourceBitmap()
            val sampler = SparkPixelSampler { x, y -> bitmap.getPixel(x, y) }
            val charmedRows = grandmastersThoseWhoRanBeforeCharmedRows(sampler, bitmap.width, bitmap.height)
            val goddessLevels = campaign.grandmastersPolicyContext()?.goddessLevels
            val rowColors =
                GrandmastersGeometry.GODDESS_CHOICE_ROW_TOP_YS.indices.map { idx ->
                    val bounds = grandmastersThoseWhoRanBeforeRowTitleBounds(idx, bitmap.width, bitmap.height)
                    val text =
                        game.imageUtils.performOCROnRegion(
                            sourceBitmap = bitmap,
                            x = bounds[0],
                            y = bounds[1],
                            width = bounds[2],
                            height = bounds[3],
                            useThreshold = true,
                            useGrayscale = true,
                            scale = 1.0,
                            ocrEngine = "mlkit",
                            debugName = "gmGoddessRow_$idx",
                        )
                    parseThoseWhoRanBeforeRowGoddess(text)
                }
            val scenarioOverride = checkScenarioEventOverride(game.scenario, "Those Who Ran Before")
            optionSelected =
                if (scenarioOverride != null && scenarioOverride in 0 until trainingOptionLocations.size) {
                    scenarioOverride
                } else {
                    selectThoseWhoRanBeforeOption(
                        charmedRows = charmedRows,
                        goddessLevels = goddessLevels,
                        rowColors = rowColors,
                    )
                }
            val label = rowColors.getOrNull(optionSelected)?.displayName ?: "Row ${optionSelected + 1}"
            MessageLog.i(
                TAG,
                "[GRANDMASTERS] \"Those Who Ran Before\" goddess choice event: charmedRows=$charmedRows, " +
                    "levels=$goddessLevels, rows=$rowColors, selecting option ${optionSelected + 1} ($label).",
            )
            specialEventHandled = true
        } else if (specialEventResult != null) {
            val (selectedOptionIndex, _) = specialEventResult

            // A per-trainee override is more specific than the generic special pick and wins when both target this event (several presets
            // diverge on purpose, e.g. Maruzensky's Acupuncture). The special flow stays for the confidence bypass and confirmation tap.
            val characterOverride = checkCharacterEventOverride(characterOrSupportName, eventTitle)
            val decision = decideSpecialEventOption(selectedOptionIndex, characterOverride, eventRewards.size)
            if (decision.usedCharacterOverride) {
                MessageLog.v(TAG, "[TRAINING_EVENT] Character event override outranks the special event override for \"${eventTitle.replace("\n", " ")}\".")
            }
            if (decision.clamped) {
                // Either the setting names an option this event lacks, or the matched copy is the wrong shape from an unconfident read; name both:
                // blaming the setting alone once hid a recognition defect for a release.
                MessageLog.w(
                    TAG,
                    "[WARN] handleTrainingEvent:: Special event option ${(characterOverride ?: selectedOptionIndex) + 1} does not exist on the matched " +
                        "\"${eventTitle.replace("\n", " ")}\" (${eventRewards.size} option(s)). Using option ${decision.optionIndex + 1}. " +
                        "Check the setting, and the option-row count logged above if the event really has more options.",
                )
            }
            optionSelected = decision.optionIndex

            if (eventRewards.isNotEmpty()) {
                MessageLog.v(TAG, "[TRAINING_EVENT] Special event override applied: option ${optionSelected + 1}: \"${eventRewards[optionSelected]}\"")
            } else {
                MessageLog.v(TAG, "[TRAINING_EVENT] Special event override applied: option ${optionSelected + 1}")
            }
            specialEventHandled = true
        }

        // Guard against acting on a sub-threshold fuzzy match (mis-read title or un-imported support card returns the wrong event's rewards); below the floor, fall through to the safe first-option default.
        val matchAccepted = shouldActOnEventMatch(eventRewards, specialEventHandled, confidence, trainingEventRecognizer.minimumConfidence)
        if (matchAccepted) {
            campaign.onSupportEventRecognized(characterOrSupportName, eventTitle)
            if (!specialEventHandled) {
                // Check for character, support, or scenario event overrides.
                val characterOverride = checkCharacterEventOverride(characterOrSupportName, eventTitle)
                val supportOverride = checkSupportEventOverride(characterOrSupportName, eventTitle)
                val scenarioOverride = checkScenarioEventOverride(characterOrSupportName, eventTitle)
                val gmAncestorsChoice =
                    if (
                        characterOverride == null &&
                        supportOverride == null &&
                        scenarioOverride == null &&
                        GrandmastersScenario.matches(game.scenario) &&
                        eventRewards.size == 3 &&
                        isGrandmastersAncestorsEventTitle(eventTitle)
                    ) {
                        campaign.chooseGrandmastersAncestorsEventOption()
                    } else {
                        null
                    }

                if (characterOverride != null) {
                    optionSelected = characterOverride

                    // Ensure the selected option is within bounds.
                    if (optionSelected >= eventRewards.size) {
                        MessageLog.w(TAG, "[WARN] handleTrainingEvent:: Selected character event option $optionSelected is out of bounds. Using last option.")
                        optionSelected = eventRewards.size - 1
                    }

                    MessageLog.v(TAG, "[TRAINING_EVENT] Character event override applied.")
                    printEventSummary(eventTitle, characterOrSupportName, eventRewards, null, optionSelected, confidence)
                } else if (supportOverride != null) {
                    optionSelected = supportOverride

                    // Ensure the selected option is within bounds.
                    if (optionSelected >= eventRewards.size) {
                        MessageLog.w(TAG, "[WARN] handleTrainingEvent:: Selected support event option $optionSelected is out of bounds. Using last option.")
                        optionSelected = eventRewards.size - 1
                    }

                    MessageLog.v(TAG, "[TRAINING_EVENT] Support event override applied.")
                    printEventSummary(eventTitle, characterOrSupportName, eventRewards, null, optionSelected, confidence)
                } else if (scenarioOverride != null) {
                    optionSelected = scenarioOverride

                    // Ensure the selected option is within bounds.
                    if (optionSelected >= eventRewards.size) {
                        MessageLog.w(TAG, "[WARN] handleTrainingEvent:: Selected scenario event option $optionSelected is out of bounds. Using last option.")
                        optionSelected = eventRewards.size - 1
                    }

                    MessageLog.v(TAG, "[TRAINING_EVENT] Scenario event override applied.")
                    printEventSummary(eventTitle, characterOrSupportName, eventRewards, null, optionSelected, confidence)
                } else if (gmAncestorsChoice != null && gmAncestorsChoice.optionIndex in eventRewards.indices) {
                    optionSelected = gmAncestorsChoice.optionIndex
                    val scoresText =
                        gmAncestorsChoice.scoresByColor.entries.joinToString(",") { (c, s) ->
                            "${c.name}=${String.format(java.util.Locale.US, "%.2f", s)}"
                        }
                    MessageLog.i(
                        TAG,
                        "[GRANDMASTERS] [EVENT] \"A Change of Pace with the Goddesses\": " +
                            "picked ${gmAncestorsChoice.chosenColor.name} (option ${optionSelected + 1}) " +
                            "exact=${gmAncestorsChoice.usedExactSimulation} reason=${gmAncestorsChoice.reason} scores=[$scoresText].",
                    )
                    printEventSummary(eventTitle, characterOrSupportName, eventRewards, null, optionSelected, confidence)
                } else {
                    // Initialize the List for normal event processing.
                    val selectionWeight = List(eventRewards.size) { 0 }.toMutableList()

                    // Sum up the stat gains with additional weight applied to stats that are prioritized.
                    eventRewards.forEachIndexed { rewardIndex, reward ->
                        val formattedReward: List<String> = reward.split("\n")

                        selectionWeight[rewardIndex] = weighEventOption(formattedReward) { line ->
                            var lineWeight = 0
                            val formattedLine: String =
                                regex
                                    .replace(line, "")
                                    .replace("(", "")
                                    .replace(")", "")
                                    .trim()
                                    .lowercase()

                            // Skip empty strings and divider lines (lines that are all dashes or start with 5 dashes).
                            if (line.trim().isEmpty() || line.trim().length >= 5 && line.trim().substring(0, 5).all { it == '-' }) {
                                return@weighEventOption 0
                            }

                            var priorityStatCheck = false
                            if (line.lowercase().contains("can start dating")) {
                                lineWeight += 1000
                            } else if (line.lowercase().contains("event chain ended")) {
                                lineWeight += -300
                            } else if (line.lowercase().contains("(random)")) {
                                lineWeight += -10
                            } else if (line.lowercase().contains("randomly")) {
                                lineWeight += 50
                            } else if (line.lowercase().contains("energy")) {
                                val finalEnergyValue =
                                    try {
                                        val energyValue =
                                            if (formattedLine.contains("/")) {
                                                val splits = formattedLine.split("/")
                                                var sum = 0
                                                for (split in splits) {
                                                    sum +=
                                                        try {
                                                            split.trim().toInt()
                                                        } catch (_: NumberFormatException) {
                                                            20
                                                        }
                                                }
                                                sum
                                            } else {
                                                formattedLine.toInt()
                                            }

                                        energyValue * eventEnergyMultiplier(campaign.trainee.energy, enablePrioritizeEnergyOptions)
                                    } catch (_: NumberFormatException) {
                                        20
                                    }
                                lineWeight += finalEnergyValue
                            } else if (line.lowercase().contains("mood")) {
                                val moodMultiplier =
                                    when (campaign.trainee.mood) {
                                        Mood.AWFUL -> 150
                                        Mood.BAD -> 120
                                        Mood.NORMAL -> 100
                                        Mood.GOOD -> 80
                                        Mood.GREAT -> 0
                                    }
                                val moodWeight = if (formattedLine.contains("-")) -150 else moodMultiplier
                                lineWeight += moodWeight
                            } else if (line.lowercase().contains("bond")) {
                                val bondWeight = if (formattedLine.contains("-")) -20 else 20
                                lineWeight += bondWeight
                            } else if (priorityScenarioSkillHints.any { line.lowercase().contains(it) }) {
                                // Per Trackblazer guide: always grab Nimble Navigator and Uma Stan; the large bump beats stat-option alternatives.
                                lineWeight += 500
                                MessageLog.v(TAG, "[TRAINING_EVENT] Priority scenario-skill hint in option ${rewardIndex + 1}: +500 weight.")
                            } else if (line.lowercase().contains("hint")) {
                                lineWeight += 25
                            } else if (PositiveStatus.names.any { status -> line.contains(status) }) {
                                lineWeight += 25
                            } else if (NegativeStatus.names.any { status -> line.contains(status) }) {
                                lineWeight += -25
                            } else if (line.lowercase().contains("skill")) {
                                val finalSkillPoints =
                                    if (formattedLine.contains("/")) {
                                        val splits = formattedLine.split("/")
                                        var sum = 0
                                        for (split in splits) {
                                            sum +=
                                                try {
                                                    split.trim().toInt()
                                                } catch (_: NumberFormatException) {
                                                    10
                                                }
                                        }
                                        sum
                                    } else {
                                        // OCR can leave non-numeric chars the letter-stripping regex misses (e.g. the colon in "Skill points: 24"); the parse would
                                        // throw and crash the turn. The fallback of 10 matches the slash-separated branch.
                                        try {
                                            formattedLine.toInt()
                                        } catch (_: NumberFormatException) {
                                            MessageLog.w(TAG, "[WARN] Training event reward skill-points parse failed for \"$line\" (formatted=\"$formattedLine\"). Using fallback weight of 10.")
                                            10
                                        }
                                    }
                                lineWeight += finalSkillPoints
                            } else if (line.trim().lowercase().startsWith("all stats")) {
                                lineWeight +=
                                    try {
                                        formattedLine.toInt() * 5
                                    } catch (_: NumberFormatException) {
                                        10
                                    }
                            } else {
                                // Apply inflated weights to the prioritized stats based on their order.
                                campaign.training.statPrioritization.forEachIndexed { index, stat ->
                                    if (line.lowercase().contains(stat.name.lowercase())) {
                                        // Calculate weight bonus based on position (higher priority = higher bonus).
                                        val priorityBonus =
                                            when (index) {
                                                0 -> 50
                                                1 -> 40
                                                2 -> 30
                                                3 -> 20
                                                else -> 10
                                            }

                                        val finalStatValue =
                                            try {
                                                priorityStatCheck = true
                                                if (formattedLine.contains("/")) {
                                                    val splits = formattedLine.split("/")
                                                    var sum = 0
                                                    for (split in splits) {
                                                        sum +=
                                                            try {
                                                                split.trim().toInt()
                                                            } catch (_: NumberFormatException) {
                                                                10
                                                            }
                                                    }
                                                    sum + priorityBonus
                                                } else {
                                                    formattedLine.toInt() + priorityBonus
                                                }
                                            } catch (_: NumberFormatException) {
                                                priorityStatCheck = false
                                                10
                                            }
                                        lineWeight += finalStatValue
                                    }
                                }

                                // Apply normal weights to the rest of the stats.
                                if (!priorityStatCheck) {
                                    val finalStatValue =
                                        try {
                                            if (formattedLine.contains("/")) {
                                                val splits = formattedLine.split("/")
                                                var sum = 0
                                                for (split in splits) {
                                                    sum +=
                                                        try {
                                                            split.trim().toInt()
                                                        } catch (_: NumberFormatException) {
                                                            10
                                                        }
                                                }
                                                sum
                                            } else {
                                                formattedLine.toInt()
                                            }
                                        } catch (_: NumberFormatException) {
                                            10
                                        }
                                    lineWeight += finalStatValue
                                }
                            }
                            lineWeight
                        }
                    }

                    // Select the best option that aligns with the stat prioritization made in the Training options.
                    val max: Int? = selectionWeight.maxOrNull()
                    optionSelected =
                        if (max == null) {
                            0
                        } else {
                            selectionWeight.indexOf(max)
                        }
                    campaign.selectScenarioEventOptionOverride(eventTitle, eventRewards, selectionWeight)?.let { scenarioChoice ->
                        if (scenarioChoice in eventRewards.indices) {
                            optionSelected = scenarioChoice
                        }
                    }

                    // Print the selection weights.
                    printEventSummary(eventTitle, characterOrSupportName, eventRewards, selectionWeight, optionSelected, confidence)
                }
            }

            // Print summary for special event overrides (character/support overrides are handled in their branches).
            if (specialEventHandled) {
                printEventSummary(eventTitle, characterOrSupportName, eventRewards, null, optionSelected, confidence)
            }
        } else {
            if (!specialEventHandled) {
                // Record why no match was accepted: a best confidence just under threshold is a near-miss (minor OCR garble), a low one bad OCR or an unknown event.
                MessageLog.w(
                    TAG,
                    "[WARN] handleTrainingEvent:: No event match accepted; selecting first option. Best candidate was " +
                        "\"$eventTitle\" (${characterOrSupportName.ifEmpty { "?" }}) at confidence " +
                        "${game.decimalFormat.format(confidence)} vs threshold " +
                        "${game.decimalFormat.format(trainingEventRecognizer.minimumConfidence)}. " +
                        "Raw OCR title is on the recognizer's \"Now starting process to find most similar string to:\" line above.",
                )
                optionSelected = 0
            }
        }

        // Validate the row list against the chosen option: rows read before OCR may still have been rendering, and one refresh separates
        // honoring the configured option from tapping whatever row was captured first.
        var optionRows: ArrayList<Point> = trainingOptionLocations
        var tapPlan = planOptionTap(optionSelected, optionRows.size, rescanned = false)
        if (tapPlan.action == OptionTapAction.RESCAN) {
            val refreshed: ArrayList<Point> = IconTrainingEventHorseshoe.findAll(game.imageUtils)
            MessageLog.w(
                TAG,
                "[WARN] handleTrainingEvent:: Option ${optionSelected + 1} is outside the ${optionRows.size} row(s) read before recognition " +
                    "for \"${eventTitle.replace("\n", " ")}\" (trainee ${campaign.trainee.name.ifEmpty { "?" }}); rescanned and found ${refreshed.size} row(s).",
            )
            optionRows = refreshed
            tapPlan = planOptionTap(optionSelected, optionRows.size, rescanned = true)
        }

        // Handle Tutorial events specially.
        if (isTutorialEvent && optionRows.isNotEmpty()) {
            if (tutorialOptionCount == 5) {
                // Determine the last option location for a 5-option Tutorial.
                val lastOptionLocation =
                    try {
                        optionRows[4]
                    } catch (_: IndexOutOfBoundsException) {
                        optionRows[optionRows.size - 1]
                    }

                game.tap(lastOptionLocation.x + game.imageUtils.relWidth(100), lastOptionLocation.y, IconTrainingEventHorseshoe.template.path)
                MessageLog.i(TAG, "[TRAINING_EVENT] Selected last option (option 5) for Tutorial to back out.")

                game.wait(1.0)

                // Refresh training option locations.
                val updatedTrainingOptionLocations: ArrayList<Point> = IconTrainingEventHorseshoe.findAll(game.imageUtils)
                if (updatedTrainingOptionLocations.isNotEmpty()) {
                    // Select the first option to close the Tutorial.
                    val firstOptionLocation = updatedTrainingOptionLocations[0]
                    game.tap(firstOptionLocation.x + game.imageUtils.relWidth(100), firstOptionLocation.y, IconTrainingEventHorseshoe.template.path)
                    MessageLog.i(TAG, "[TRAINING_EVENT] Selected first option (option 1) to close Tutorial.")
                } else {
                    MessageLog.w(TAG, "[WARN] handleTrainingEvent:: Could not find Training Event options after waiting. Tutorial may have already closed.")
                }
            } else {
                // Select the determined option for standard Tutorial cases.
                val selectedLocation =
                    try {
                        optionRows[optionSelected]
                    } catch (_: IndexOutOfBoundsException) {
                        optionRows[optionRows.size - 1]
                    }

                game.tap(selectedLocation.x + game.imageUtils.relWidth(100), selectedLocation.y, IconTrainingEventHorseshoe.template.path)
                MessageLog.i(TAG, "[TRAINING_EVENT] Selected option ${optionSelected + 1} for Tutorial.")
            }

            // Exclude handling for certain scenarios that do not require this logic.
            if (game.scenario != "Trackblazer") {
                // Wait three seconds before processing Next/Close buttons for the Tutorial.
                MessageLog.i(TAG, "[TRAINING_EVENT] Waiting 3 seconds before handling Next/Close buttons for Tutorial.")
                game.wait(3.0)

                // Search for and click Next buttons until the Close button is detected.
                var closeButtonFound = false
                val maxIterations = 20 // Set a limit to prevent infinite loops.
                var iterationCount = 0

                while (!closeButtonFound && iterationCount < maxIterations) {
                    iterationCount++

                    // Check for the Close button first.
                    if (ButtonClose.click(game.imageUtils)) {
                        MessageLog.i(TAG, "[TRAINING_EVENT] Close button found and clicked. Tutorial event handling complete.")
                        closeButtonFound = true
                        break
                    }

                    // Look for the Next button if the Close button is not found.
                    if (ButtonNext.click(game.imageUtils)) {
                        MessageLog.i(TAG, "[TRAINING_EVENT] Next button found and clicked. Waiting for next screen...")
                        game.wait(1.0)
                    } else {
                        // Wait briefly and retry if neither button is found.
                        MessageLog.i(TAG, "[TRAINING_EVENT] Neither Next nor Close button found. Waiting...")
                        game.wait(0.5)
                    }
                }

                if (!closeButtonFound && iterationCount >= maxIterations) {
                    MessageLog.w(TAG, "[WARN] handleTrainingEvent:: Reached maximum iterations while searching for Close button. Tutorial handling may be incomplete.")
                }
            }
        } else {
            // A shortfall that survived the refresh is reported, not absorbed: a tap on a row the selection did not ask for looks like success in the log.
            val selectedLocation: Point? =
                when (tapPlan.action) {
                    OptionTapAction.USE_ROW -> optionRows[tapPlan.rowIndex]

                    OptionTapAction.CLAMP_TO_LAST_ROW -> {
                        MessageLog.w(
                            TAG,
                            "[WARN] handleTrainingEvent:: Option ${optionSelected + 1} was selected for \"${eventTitle.replace("\n", " ")}\" but only " +
                                "${optionRows.size} row(s) are on screen after a rescan. Tapping row ${tapPlan.rowIndex + 1}; the configured option was not applied.",
                        )
                        optionRows[tapPlan.rowIndex]
                    }

                    OptionTapAction.NO_ROWS_AVAILABLE -> {
                        MessageLog.w(TAG, "[WARN] handleTrainingEvent:: No option rows detected after a rescan. Falling back to a single retrying search for one row.")
                        IconTrainingEventHorseshoe.find(game.imageUtils, tries = 5).first
                    }

                    OptionTapAction.RESCAN -> null
                }

            if (selectedLocation != null) {
                game.tap(selectedLocation.x + game.imageUtils.relWidth(100), selectedLocation.y, IconTrainingEventHorseshoe.template.path)
                if (matchAccepted && tapPlan.action == OptionTapAction.USE_ROW) {
                    campaign.onTrainingEventResolved(
                        eventTitle.replace("\n", " "),
                        characterOrSupportName,
                        tapPlan.rowIndex + 1,
                        eventRewards.getOrNull(tapPlan.rowIndex)?.split("\n").orEmpty(),
                    )
                }

                // Remember a five-row Acupuncture choice so the two-row gate it opens is recognized next pass. Only the full choice screen
                // qualifies: the gate, an untrusted row count and a clamped tap all fail to show that a treatment was chosen.
                if (tapPlan.action == OptionTapAction.USE_ROW &&
                    isAcupunctureTreatmentEvent(eventTitle) &&
                    optionRowScan.trustedCount == ACUPUNCTURE_TREATMENT_OPTION_COUNT &&
                    eventRewards.size == ACUPUNCTURE_TREATMENT_OPTION_COUNT &&
                    optionSelected in 0 until ACUPUNCTURE_TREATMENT_OPTION_COUNT
                ) {
                    pendingAcupunctureTreatment =
                        AcupuncturePendingTreatment(
                            eventKey = eventTitle,
                            traineeName = trainingEventRecognizer.resolveActiveTraineeName(),
                            optionIndex = optionSelected,
                            expectedOptionCount = eventRewards.size,
                            tappedAtMillis = System.currentTimeMillis(),
                        )
                    MessageLog.v(
                        TAG,
                        "[TRAINING_EVENT] Tapped Acupuncture option ${optionSelected + 1} of $ACUPUNCTURE_TREATMENT_OPTION_COUNT; " +
                            "watching for the Decline/Reconsider gate it may open.",
                    )
                }

                // Verify if a confirmation dialog is required for this special event.
                if (specialEventResult != null) {
                    val (_, requiresConfirmation) = specialEventResult
                    if (requiresConfirmation) {
                        MessageLog.i(TAG, "[TRAINING_EVENT] Special event requires confirmation, waiting for dialog...")

                        // Wait for the confirmation dialog to appear.
                        game.wait(1.0)

                        // Select the first confirmation option (Yes).
                        val confirmationLocations: ArrayList<Point> = IconTrainingEventHorseshoe.findAll(game.imageUtils)
                        if (confirmationLocations.isNotEmpty()) {
                            val confirmLocation = confirmationLocations[0]
                            game.tap(confirmLocation.x + game.imageUtils.relWidth(100), confirmLocation.y, IconTrainingEventHorseshoe.template.path)
                            MessageLog.i(TAG, "[TRAINING_EVENT] Special event confirmed.")
                        } else {
                            MessageLog.w(TAG, "[WARN] handleTrainingEvent:: Could not find confirmation options for special event.")
                        }
                    }
                }
            }
        }

        MessageLog.v(TAG, "[TRAINING_EVENT] Process to handle detected Training Event completed.")
        MessageLog.v(TAG, "********************")
    }
}
