package com.steve1316.uma_android_automation.types

import com.steve1316.automation_library.utils.MessageLog
import com.steve1316.automation_library.utils.TextUtils
import com.steve1316.uma_android_automation.MainActivity
import com.steve1316.uma_android_automation.bot.GrandmastersScenario
import com.steve1316.uma_android_automation.components.LabelEnergy
import com.steve1316.uma_android_automation.types.DateMonth
import com.steve1316.uma_android_automation.types.DatePhase
import com.steve1316.uma_android_automation.types.DateYear
import com.steve1316.uma_android_automation.utils.CustomImageUtils
import com.steve1316.uma_android_automation.utils.ProgressEvent
import com.steve1316.uma_android_automation.utils.ProgressTracker

/**
 * Represents the Game's date in the training scenario.
 *
 * This class stores the game's date representation (Year, Month, Phase) and the corresponding turn number (Day). It provides functions to convert between these formats and to detect the current date
 * from the screen using OCR.
 *
 * The game is structured into three years: Junior, Classic, and Senior. Each year has 12 months, and each month is split into two phases: Early and Late. Total turns: 3 years * 12 months * 2 phases =
 * 72 turns. The Finale season starts after turn 72.
 */
class GameDate {
    /** The date's year (Junior, Classic, Senior). */
    var year: DateYear = DateYear.JUNIOR

    /** The date's month (January to December). */
    var month: DateMonth = DateMonth.JANUARY

    /** The date's phase (Early, Late). */
    var phase: DatePhase = DatePhase.EARLY

    /** The current turn number (1 to 72, with 73-75 for the Finale). */
    var day: Int = 1

    /**
     * Whether [day] came from an on-screen read rather than the value this object was built with.
     * A career resumed at its Complete Career screen finalizes without ever reaching [update], so
     * [day] still holds its initial 1. Recording that as a real turn 1 made a full arc look like a
     * turn-1 crash and let one physical career land in the outcome corpus twice.
     */
    var dayObserved: Boolean = false

    /** Whether the most recent [update] (or [updateDay]) call produced a fresh date read, rather than leaving [day] at a prior turn's value. */
    var lastUpdateSucceeded: Boolean = false

    /** Whether the most recent successful [update] (or [updateDay]) read the exact turn rather than defaulting an unreadable Finale round to turn 73. */
    var lastUpdateDayExact: Boolean = false

    /** Whether the game is in the Pre-Debut phase (Turns 1-11). */
    var bIsPreDebut: Boolean = false

    /** Whether the game is in the Finale season (Turns 73-75, or 73-78 in Grandmasters). */
    var bIsFinaleSeason: Boolean = false

    /** Active scenario name, used to format scenario-specific Finale labels in [toString]. */
    var scenario: String? = null

    /**
     * Constructor that takes year/month/phase arguments to calculate the day.
     *
     * @param year The date's year.
     * @param month The date's month.
     * @param phase The date's phase.
     */
    constructor(year: DateYear, month: DateMonth, phase: DatePhase) {
        // Calculate the turn number based on the components.
        val day = toDay(year, month, phase)

        this.year = year
        this.month = month
        this.phase = phase
        this.day = day

        // Update season flags. Pre-Debut is the first 11 turns (Junior Year Early Jan to Late June).
        bIsPreDebut = this.day < 12
        // Finale season starts after turn 72 (Senior Year Late Dec).
        bIsFinaleSeason = this.day > 72
    }

    /**
     * Constructor that takes a day argument (turn number) to calculate the year/month/phase.
     *
     * @param day The turn number to convert.
     * @param scenario Optional active scenario name for scenario-specific Finale labels in [toString].
     */
    @JvmOverloads
    constructor(day: Int, scenario: String? = null) {
        // Calculate the components based on the turn number.
        val tmpDate = fromDay(day, scenario)
        this.year = tmpDate.year
        this.month = tmpDate.month
        this.phase = tmpDate.phase
        this.day = day
        this.scenario = scenario

        // Update season flags.
        bIsPreDebut = this.day < 12
        bIsFinaleSeason = this.day > 72
    }

    companion object {
        const val TAG: String = "[${MainActivity.loggerTag}]GameDate"

        /**
         * Splits the date string on any run of whitespace. The date banner OCR wraps onto two lines
         * ("Senior Year\nLate Sep") and pads with repeated spaces, so a single-space split produced a
         * short or index-shifted token list for a perfectly readable date.
         */
        private val DATE_TOKEN_SEPARATOR = Regex("\\s+")

        /**
         * Converts a year/month/phase to a day number (turn number).
         *
         * The formula calculates the offset from the start of the Junior year. There are 24 turns (2 per month * 12 months) per year.
         *
         * @param year The date's year.
         * @param month The date's month.
         * @param phase The date's phase.
         * @return The calculated day number (1-indexed).
         */
        fun toDay(year: DateYear, month: DateMonth, phase: DatePhase): Int {
            // formula: (YearIndex * 24) + ((MonthIndex + 1) * 2) + PhaseIndex - 1.
            return ((year.ordinal * (DateMonth.entries.size * 2)) + (((month.ordinal + 1) * 2) + phase.ordinal)) - 1
        }

        /**
         * Converts a day (or turn number) into a [GameDate] object.
         *
         * @param day The day number (turn number) to convert.
         * @param scenario Optional active scenario name for scenario-specific Finale labels in [toString].
         * @return The [GameDate] object generated from the day number.
         */
        @JvmOverloads
        fun fromDay(day: Int, scenario: String? = null): GameDate {
            // Clamp minimum day to 1 (Junior Year Early Jan).
            if (day < 1) {
                return GameDate(
                    year = DateYear.JUNIOR,
                    month = DateMonth.JANUARY,
                    phase = DatePhase.EARLY,
                ).also { it.scenario = scenario }
            }

            // Values over 72 will break the division-based formula below, so we return a capped Senior Year Late Dec object.
            if (day > 72) {
                val tmpDate = GameDate(year = DateYear.SENIOR, month = DateMonth.DECEMBER, phase = DatePhase.LATE)
                tmpDate.day = day
                tmpDate.bIsFinaleSeason = true
                tmpDate.scenario = scenario
                return tmpDate
            }

            // Day starts at 1, not 0, so we need to decrement for the following formula to work properly.
            val day = day - 1
            val y = day.floorDiv(24)
            val m = (day % 24).floorDiv(2)
            val p = day % 2

            val year: DateYear = DateYear.fromOrdinal(y)!!
            val month: DateMonth = DateMonth.fromOrdinal(m)!!
            val phase: DatePhase = DatePhase.fromOrdinal(p)!!

            return GameDate(
                year = year,
                month = month,
                phase = phase,
            ).also { it.scenario = scenario }
        }

        /**
         * Detects the date on the screen.
         *
         * This is just a simple wrapper around [fromDateString].
         *
         * @param imageUtils A reference to a [CustomImageUtils] instance.
         * @param scenario The scenario name for special handling.
         * @return The detected [GameDate] object, or null if nothing could be detected.
         */
        fun detectDate(imageUtils: CustomImageUtils, scenario: String? = null): GameDate? {
            return fromDateString(imageUtils = imageUtils, scenario = scenario)
        }

        /**
         * Converts a date string recognized via OCR to a [GameDate] object.
         *
         * @param s The date string to convert from. If null, [imageUtils] will detect it.
         * @param turnsLeft The number turns left until the next goal. If null, [imageUtils] will detect it.
         * @param imageUtils The [CustomImageUtils] instance used for OCR detection.
         * @param scenario The current scenario name for special handling.
         * @return The [GameDate] object, or null if conversion failed.
         */
        fun fromDateString(s: String? = null, turnsLeft: Int? = null, imageUtils: CustomImageUtils, scenario: String? = null): GameDate? {
            // Determine the date string from the screen if it wasn't provided.
            val dayString: String = s ?: imageUtils.determineDayString()
            if (dayString == null || dayString == "") {
                MessageLog.d(TAG, "[DEBUG] fromDateString:: Passed string is null or empty.")
                return null
            }

            // Special case for Pre-Debut where year/month aren't explicitly shown.
            if (dayString.lowercase().contains("debut")) {
                val remainingTurns: Int = turnsLeft ?: imageUtils.determineTurnsRemainingBeforeNextGoal()
                if (remainingTurns == null) {
                    MessageLog.e(TAG, "[ERROR] fromDateString:: In Pre-Debut but received turnsLeft=null. Cannot calculate date without turnsLeft.")
                    return null
                }

                return parsePreDebutDate(remainingTurns)
            }

            // Special case for Finale season (Turns 73-75) and for date strings that indicate it is the Finale season.
            if (isFinaleString(dayString, scenario)) {
                // Pass the cached day string to avoid redundant OCR operations.
                val finalsRead = getFinalsDayWithExactness(imageUtils = imageUtils, cachedDayString = dayString, scenario = scenario)
                if (finalsRead.day == null) {
                    MessageLog.w(TAG, "[WARN] fromDateString:: Could not determine day in finale season. Defaulting to first day of finale (Turn 73).")
                }
                return dateFromFinalsRead(finalsRead, scenario)
            }

            return parseYearPhaseMonth(dayString)?.apply { lastUpdateDayExact = true }
        }

        /**
         * Computes the Pre-Debut [GameDate] from remaining turns until Debut (turns 1-12).
         * Marks the day exact when [remainingTurns] >= 0 (11 down to 1 for turns 1-11, and 0 for a
         * genuine Race Day read on the debut turn). A failed read (-1, including Grand Concert
         * pre-debut where [CustomImageUtils.determineTurnsRemainingBeforeNextGoal] returns -1)
         * keeps day 12 for existing stop logic without claiming an exact Turn 12 read.
         */
        internal fun parsePreDebutDate(remainingTurns: Int): GameDate {
            if (remainingTurns < 0) {
                // Failed read (-1, including Grand Concert pre-debut): keep day 12 for stop logic without claiming an exact Turn 12 read or leaving pre-debut.
                return GameDate(DateYear.JUNIOR, DateMonth.JUNE, DatePhase.LATE).apply {
                    lastUpdateDayExact = false
                    bIsPreDebut = true
                }
            }
            if (remainingTurns == 0) {
                // Genuine Race Day read on the debut turn (Junior Year Late June, Turn 12).
                return GameDate(DateYear.JUNIOR, DateMonth.JUNE, DatePhase.LATE).apply { lastUpdateDayExact = true }
            }
            val turnsInPreDebut = 12
            val currTurn = (turnsInPreDebut - remainingTurns).coerceIn(1, 11)
            return fromDay(currTurn).apply { lastUpdateDayExact = true }
        }

        /**
         * Parses the regular "<Year> Year <Phase> <Month>" date banner (e.g. "Classic Year Early Feb").
         *
         * Pure and Context-free: [fromDateString] handles the Pre-Debut and Finale strings before this
         * runs, so this only sees the 4-token format. Extracted so JUnit can exercise the tokenizer and
         * the fail-closed paths without an OCR pipeline.
         *
         * @param dayString The date string recognized via OCR.
         * @return The [GameDate], or null when year, month or phase cannot be recognized.
         */
        fun parseYearPhaseMonth(dayString: String): GameDate? {
            // Gather possible names for fuzzy matching.
            val years: List<String> = DateYear.entries.map { it.name }
            val months: List<String> = DateMonth.entries.map { it.shortName }
            val phases: List<String> = DatePhase.entries.map { it.name }

            // Tokenize on whitespace RUNS, e.g. "Classic Year Early Feb". Splitting on a single space
            // dropped a wrapped read ("Senior Year\nLate Sep" -> 3 tokens) and shifted the indices of a
            // double-spaced one, discarding dates the OCR had actually read correctly. Require 4 tokens:
            // the month is read at index 3, so fewer tokens defaults monthPart to JANUARY and fabricates
            // a wrong date that mis-keys mandatory-race/summer/finale turns.
            val parts = dayString.trim().split(DATE_TOKEN_SEPARATOR)
            if (parts.size < 4) {
                MessageLog.w(TAG, "[WARN] fromDateString:: Invalid date string format: $dayString")
                return null
            }

            // Extract with safe indexing: year at index 0, month at the end of the format.
            val yearPart: String = parts.getOrNull(0) ?: DateYear.SENIOR.name
            val phasePart: String = parts.getOrNull(2) ?: DatePhase.EARLY.name
            val monthPart: String = parts.getOrNull(3) ?: DateMonth.JANUARY.shortName

            // Find the best match for the strings using Jaro Winkler fuzzy matching.
            val yearString: String? = TextUtils.matchStringInList(yearPart, years)
            if (yearString == null) {
                MessageLog.w(TAG, "[WARN] fromDateString:: Invalid date format. Could not detect YEAR from $yearPart.")
                return null
            }

            val monthString: String? = TextUtils.matchStringInList(monthPart, months)
            if (monthString == null) {
                MessageLog.w(TAG, "[WARN] fromDateString:: Invalid date format. Could not detect MONTH from $monthPart.")
                return null
            }

            val phaseString: String? = TextUtils.matchStringInList(phasePart, phases)
            if (phaseString == null) {
                MessageLog.w(TAG, "[WARN] fromDateString:: Invalid date format. Could not detect PHASE from $phasePart.")
                return null
            }

            // Convert the matched strings to their respective enums.
            val yearEnum: DateYear? = DateYear.fromName(yearString)
            if (yearEnum == null) {
                MessageLog.w(TAG, "[WARN] fromDateString:: Invalid yearString: $yearString")
                return null
            }
            val monthEnum: DateMonth? = DateMonth.fromShortName(monthString)
            if (monthEnum == null) {
                MessageLog.w(TAG, "[WARN] fromDateString:: Invalid monthString: $monthString")
                return null
            }
            val phaseEnum: DatePhase? = DatePhase.fromName(phaseString)
            if (phaseEnum == null) {
                MessageLog.w(TAG, "[WARN] fromDateString:: Invalid phaseString: $phaseString")
                return null
            }

            val result = GameDate(yearEnum, monthEnum, phaseEnum)
            return result
        }

        /**
         * Determines whether a day string indicates the game is in the Finale season.
         *
         * For most scenarios, the string contains "finale". For Trackblazer, it may instead contain "climax races underway".
         *
         * @param dayString The day string detected from the screen.
         * @param scenario The current scenario name (e.g., "Trackblazer").
         * @return True if the day string indicates the Finale season.
         */
        fun isFinaleString(dayString: String, scenario: String? = null): Boolean {
            val lower = dayString.lowercase()
            return lower.contains("finale") ||
                (scenario == "Trackblazer" && lower.contains("climax races underway")) ||
                (GrandmastersScenario.matches(scenario) && (lower.contains("gm underway") || lower.contains("grandmasters")))
        }

        /** Maps the remaining-turns counter on the 5-turn Grandmasters finale phase (5..1, or 0 on race day) to turn 73..78. */
        internal fun parseGrandmastersFinaleDay(turnsRemaining: Int?): Int? =
            when (turnsRemaining) {
                in 0..5 -> 78 - turnsRemaining!!
                else -> null
            }

        /** Result of reading a Finale screen's round; [exact] is false when the round could not be read and defaulted to turn 73. */
        internal data class FinalsDayRead(val day: Int?, val exact: Boolean, val dayString: String?)

        /** Converts a [FinalsDayRead] into a [GameDate], preserving [scenario] and defaulting an unreadable round to turn 73 with exactness false. */
        internal fun dateFromFinalsRead(finalsRead: FinalsDayRead, scenario: String? = null): GameDate =
            if (finalsRead.day == null) {
                GameDate(day = 73, scenario = scenario).apply { lastUpdateDayExact = false }
            } else {
                GameDate(day = finalsRead.day, scenario = scenario).apply { lastUpdateDayExact = finalsRead.exact }
            }

        /** Pure resolution of a Finale round read so exactness rules are directly testable without OCR fixtures. */
        internal fun resolveFinalsDayRead(
            dayString: String?,
            scenario: String?,
            readTrackblazerText: () -> String?,
            readGoalText: () -> String,
            readTurnsRemaining: () -> Int = { -1 },
        ): FinalsDayRead {
            if (dayString == null) return FinalsDayRead(null, false, null)
            if (!isFinaleString(dayString, scenario)) return FinalsDayRead(null, false, dayString)
            if (scenario == "Trackblazer") {
                val detectedText = readTrackblazerText() ?: return FinalsDayRead(73, false, dayString)
                val exactDay = parseTrackblazerFinaleDayOrNull(detectedText)
                return if (exactDay != null) FinalsDayRead(exactDay, true, dayString) else FinalsDayRead(73, false, dayString)
            }
            if (GrandmastersScenario.matches(scenario)) {
                val exactDay = parseGrandmastersFinaleDay(readTurnsRemaining())
                return if (exactDay != null) FinalsDayRead(exactDay, true, dayString) else FinalsDayRead(73, false, dayString)
            }
            val exactDay = parseFinaleGoalDay(readGoalText())
            return if (exactDay != null) FinalsDayRead(exactDay, true, dayString) else FinalsDayRead(73, false, dayString)
        }

        /** Parses the Trackblazer Finale "X / 3" indicator, returning null when the round cannot be read. */
        internal fun parseTrackblazerFinaleDayOrNull(detectedText: String): Int? {
            val text = detectedText.lowercase()
            return when {
                text.contains("0/3") -> 73
                text.contains("1/3") -> 74
                text.contains("2/3") -> 75
                else -> null
            }
        }

        /**
         * Parses OCR text from the Trackblazer Finale screen to determine the turn number.
         *
         * Trackblazer displays "X / 3" on the Finale screen where X is 0, 1, or 2 representing
         * the number of completed finals races (Qualifier, Semi-Final, Finals).
         *
         * @param detectedText The OCR text detected from the Trackblazer Finale indicator.
         * @return The turn number (73, 74, or 75). Defaults to 73 if text is unrecognizable.
         */
        fun parseTrackblazerFinaleDay(detectedText: String): Int =
            parseTrackblazerFinaleDayOrNull(detectedText) ?: 73

        /** Parses the Finale round from standard scenario goal text ("Qualifier", "Semi-Final", "Finals"), or null when unreadable. */
        internal fun parseFinaleGoalDay(goalText: String): Int? {
            val normalized = goalText.trim().lowercase()
            if (normalized.isEmpty()) return null
            fun goalTextMatch(query: String, threshold: Double = 0.9): Boolean =
                TextUtils.findMostSimilarSubstring(normalized, query, threshold) != null
            return when {
                goalTextMatch("qualifier") -> 73
                goalTextMatch("semifinal") -> 74
                goalTextMatch("finals") -> 75
                else -> null
            }
        }

        /**
         * Determines whether a specific day number falls within the Summer training dates.
         *
         * Summer takes place during July and August in the Classic and Senior years. (Turns 37-40 and 61-64).
         *
         * @param dayToCheck The day number (turn number) to check.
         * @return True if the turn falls within Summer, false otherwise.
         */
        fun isSummer(dayToCheck: Int): Boolean {
            // Summer only takes place in Classic and Senior years.
            for (year in listOf(DateYear.CLASSIC, DateYear.SENIOR)) {
                if (
                    dayToCheck >= GameDate(year, DateMonth.JULY, DatePhase.EARLY).day &&
                    dayToCheck <= GameDate(year, DateMonth.AUGUST, DatePhase.LATE).day
                ) {
                    return true
                }
            }

            return false
        }

        /**
         * Determines the day number in the Finale season (Turns 73-75).
         *
         * Since the Finale season doesn't show standard date strings like "Junior Year Early Jan", we must use other on-screen cues like the goal text or scenario-specific indicators.
         *
         * @param imageUtils A reference to a [CustomImageUtils] instance.
         * @param cachedDayString Optional cached day string to avoid redundant OCR.
         * @param isOnMainScreen If true, skip the check for the training/race button in OCR.
         * @param scenario The current scenario name for special handling.
         * @return A Pair containing the detected day number (73-75) and the day string.
         */
        fun getFinalsDay(imageUtils: CustomImageUtils, cachedDayString: String? = null, isOnMainScreen: Boolean = false, scenario: String? = null): Pair<Int?, String?> {
            val read = getFinalsDayWithExactness(imageUtils, cachedDayString, isOnMainScreen, scenario)
            return Pair(read.day, read.dayString)
        }

        internal fun getFinalsDayWithExactness(imageUtils: CustomImageUtils, cachedDayString: String? = null, isOnMainScreen: Boolean = false, scenario: String? = null): FinalsDayRead {
            // Get the day string first to check if we're in finals before doing expensive OCR operations.
            val dayString: String? = cachedDayString ?: imageUtils.determineDayString(isOnMainScreen)
            if (dayString == null) {
                MessageLog.w(TAG, "[WARN] getFinalsDay:: Could not detect day string.")
                return FinalsDayRead(null, false, null)
            }
            val read =
                resolveFinalsDayRead(
                    dayString = dayString,
                    scenario = scenario,
                    readTrackblazerText = {
                        val (energyLocation, sourceBitmap) = LabelEnergy.find(imageUtils)
                        if (energyLocation == null) {
                            MessageLog.w(TAG, "[WARN] getFinalsDay:: Could not find energy asset for Trackblazer finale detection. Defaulting to turn 73.")
                            null
                        } else {
                            imageUtils.performOCROnRegion(
                                sourceBitmap,
                                imageUtils.relX(energyLocation.x, -245),
                                imageUtils.relY(energyLocation.y, 280),
                                imageUtils.relWidth(145),
                                imageUtils.relHeight(35),
                                useThreshold = true,
                                useGrayscale = true,
                                scale = 2.0,
                                ocrEngine = "mlkit",
                                debugName = "TrackblazerFinaleDay",
                            ).lowercase()
                        }
                    },
                    readGoalText = { imageUtils.getGoalText() },
                    readTurnsRemaining = { imageUtils.determineTurnsRemainingBeforeNextGoal() },
                )
            if (read.day == null) return read
            if (scenario == "Trackblazer") {
                if (read.exact) {
                    when (read.day) {
                        73 -> MessageLog.i(TAG, "[DATE] Trackblazer Finale Qualifier (Turn 73).")
                        74 -> MessageLog.i(TAG, "[DATE] Trackblazer Finale Semi-Final (Turn 74).")
                        75 -> MessageLog.i(TAG, "[DATE] Trackblazer Finale Finals (Turn 75).")
                    }
                } else {
                    MessageLog.w(TAG, "[WARN] getFinalsDay:: Could not parse Trackblazer finale round. Defaulting to turn 73.")
                }
            } else if (GrandmastersScenario.matches(scenario)) {
                if (read.exact) {
                    when (read.day) {
                        in 73..77 -> MessageLog.i(TAG, "[DATE] Grandmasters Phase (Turn ${read.day}).")
                        78 -> MessageLog.i(TAG, "[DATE] Grandmasters Finale (Turn 78).")
                    }
                } else {
                    MessageLog.w(TAG, "[WARN] getFinalsDay:: Could not determine Grandmasters finale turn. Defaulting to turn 73.")
                }
            } else {
                if (read.exact) {
                    when (read.day) {
                        73 -> MessageLog.i(TAG, "[DATE] Finale Qualifier (Turn 73).")
                        74 -> MessageLog.i(TAG, "[DATE] Finale Semi-Final (Turn 74).")
                        75 -> MessageLog.i(TAG, "[DATE] Finale Finals (Turn 75).")
                    }
                } else {
                    MessageLog.w(TAG, "[WARN] getFinalsDay:: Could not determine Finals date. Defaulting to turn 73.")
                }
            }
            return read
        }
    }

    // //////////////////////////////////////////////////////////////////////////////////////////////////
    // //////////////////////////////////////////////////////////////////////////////////////////////////

    /**
     * Converts the current date to its corresponding turn number.
     *
     * This is an instance wrapper around the static [GameDate.toDay] function.
     *
     * @return The current turn number.
     */
    fun toDay(): Int {
        return toDay(this.year, this.month, this.phase)
    }

    /**
     * Checks whether the current day falls within the Summer date range.
     *
     * This is an instance wrapper around the static [GameDate.isSummer] function.
     *
     * @return True if the current date is in the Summer date range.
     */
    fun isSummer(): Boolean {
        return isSummer(this.day)
    }

    /**
     * Updates all class property members to reflect the provided day (turn number).
     *
     * This will recalculate the year, month, and phase based on the turn number.
     *
     * @param day The turn number to update to.
     */
    fun updateDay(day: Int) {
        val tmpDate: GameDate = fromDay(day)
        this.year = tmpDate.year
        this.month = tmpDate.month
        this.phase = tmpDate.phase
        this.day = day
        // Every real date advance funnels through here (both branches of update()), so this is the
        // one place that can distinguish a read turn from the constructed default.
        this.dayObserved = true
        this.lastUpdateSucceeded = true
        this.lastUpdateDayExact = true

        // Recalculate season flags.
        bIsPreDebut = this.day < 12
        bIsFinaleSeason = this.day > 72
    }

    /**
     * Returns a new [GameDate] object representing the next turn.
     *
     * @return The next turn's [GameDate] object.
     */
    fun getNextDate(): GameDate {
        return fromDay(this.day + 1, this.scenario)
    }

    /**
     * Returns a human-readable string representation of the current date.
     *
     * For example: "Junior Year Early Jan (Turn 1)" or "Finale Qualifier (Turn 73)".
     *
     * @return The string representation.
     */
    override fun toString(): String {
        // Special strings for the Finale season.
        if (bIsFinaleSeason) {
            if (GrandmastersScenario.matches(scenario)) {
                return when (this.day) {
                    in 73..77 -> "Grandmasters Phase (Turn ${this.day})"
                    78 -> "Grandmasters Finale (Turn ${this.day})"
                    else -> "INVALID FINALE DAY (> 78): ${this.day}"
                }
            }
            return when (this.day) {
                73 -> "Finale Qualifier (Turn ${this.day})"
                74 -> "Finale Semi-Final (Turn ${this.day})"
                75 -> "Finale Finals (Turn ${this.day})"
                else -> "INVALID FINALE DAY (> 75): ${this.day}"
            }
        }
        return "${this.year.longName} ${this.phase} ${this.month} (Turn ${this.day})"
    }

    // //////////////////////////////////////////////////////////////////////////////////////////////////
    // //////////////////////////////////////////////////////////////////////////////////////////////////

    /** Applies an OCR-parsed day, clearing [lastUpdateSucceeded] without disturbing [day] or [dayObserved] when the read failed. */
    internal fun applyParsedDay(parsedDay: Int?, exact: Boolean = true): Boolean {
        if (parsedDay == null) {
            this.lastUpdateSucceeded = false
            this.lastUpdateDayExact = false
            return false
        }
        updateDay(parsedDay)
        this.lastUpdateDayExact = exact
        if (!exact && parsedDay <= 12) {
            this.bIsPreDebut = true
        }
        return true
    }

    /**
     * Updates the current date by detecting it from the screen.
     *
     * Checks for the Finale season first, then falls back to parsing the date string.
     *
     * @param imageUtils A reference to a CustomImageUtils instance.
     * @param scenario The current scenario name for special handling.
     * @param isOnMainScreen If true, skip the check for the training/race button in OCR.
     * @return True if the date was updated successfully, false otherwise.
     */
    fun update(imageUtils: CustomImageUtils, scenario: String? = null, isOnMainScreen: Boolean = false): Boolean =
        updateWithResolver(imageUtils, scenario = scenario, isOnMainScreen = isOnMainScreen) { parsedDay, _ -> parsedDay }

    /**
     * Same as [update], but lets scenario subclasses remap an inferred pre-debut fallback day
     * before [applyParsedDay] writes [day] or fires [ProgressEvent.DATE_CHANGE].
     */
    internal fun updateWithResolver(
        imageUtils: CustomImageUtils,
        scenario: String? = null,
        isOnMainScreen: Boolean = false,
        resolveDay: (parsedDay: Int, exact: Boolean) -> Int,
    ): Boolean {
        if (!scenario.isNullOrBlank()) this.scenario = scenario
        val dayBefore = day
        // First try to detect if we're in the Finale season.
        val finalsRead = getFinalsDayWithExactness(imageUtils, isOnMainScreen = isOnMainScreen, scenario = scenario)
        val rawParsedDay: Int?
        val exact: Boolean
        if (finalsRead.day != null) {
            rawParsedDay = finalsRead.day
            exact = finalsRead.exact
        } else {
            val parsedDate = fromDateString(s = finalsRead.dayString, imageUtils = imageUtils, scenario = scenario)
            rawParsedDay = parsedDate?.day
            exact = parsedDate?.lastUpdateDayExact ?: false
        }
        val parsedDay = rawParsedDay?.let { resolveDay(it, exact) }
        if (!applyParsedDay(parsedDay, exact = exact)) {
            MessageLog.e(TAG, "[ERROR] GameDate.update:: fromDateString returned null.")
            return false
        }
        if (day != dayBefore) ProgressTracker.noteProgress(ProgressEvent.DATE_CHANGE)
        return true
    }
}
