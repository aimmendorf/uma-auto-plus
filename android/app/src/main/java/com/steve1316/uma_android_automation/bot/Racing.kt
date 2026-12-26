package com.steve1316.uma_android_automation.bot

import android.database.sqlite.SQLiteDatabase
import android.graphics.Bitmap
import android.util.Log
import com.steve1316.automation_library.utils.MessageLog
import com.steve1316.automation_library.utils.SQLiteSettingsManager
import com.steve1316.automation_library.utils.SettingsHelper
import com.steve1316.uma_android_automation.MainActivity
import com.steve1316.uma_android_automation.StartModule
import com.steve1316.uma_android_automation.bot.Campaign
import com.steve1316.uma_android_automation.bot.DialogHandlerResult
import com.steve1316.uma_android_automation.components.ButtonAgenda
import com.steve1316.uma_android_automation.components.ButtonBack
import com.steve1316.uma_android_automation.components.ButtonCareerHomeTextActive
import com.steve1316.uma_android_automation.components.ButtonCareerHomeTextEvent
import com.steve1316.uma_android_automation.components.ButtonChangeRunningStyle
import com.steve1316.uma_android_automation.components.ButtonClose
import com.steve1316.uma_android_automation.components.ButtonInterface
import com.steve1316.uma_android_automation.components.ButtonMyAgendas
import com.steve1316.uma_android_automation.components.ButtonNext
import com.steve1316.uma_android_automation.components.ButtonNextRaceEnd
import com.steve1316.uma_android_automation.components.ButtonOk
import com.steve1316.uma_android_automation.components.ButtonRace
import com.steve1316.uma_android_automation.components.ButtonRaceAgendaLoadList
import com.steve1316.uma_android_automation.components.ButtonRaceExclamation
import com.steve1316.uma_android_automation.components.ButtonRaceListFullStats
import com.steve1316.uma_android_automation.components.ButtonRaceManual
import com.steve1316.uma_android_automation.components.ButtonRaces
import com.steve1316.uma_android_automation.components.ButtonRacesGrandConcert
import com.steve1316.uma_android_automation.components.ButtonSkip
import com.steve1316.uma_android_automation.components.ButtonTryAgainAlt
import com.steve1316.uma_android_automation.components.ButtonViewResults
import com.steve1316.uma_android_automation.components.ComponentInterface
import com.steve1316.uma_android_automation.components.DialogUtils
import com.steve1316.uma_android_automation.components.IconRaceAgendaEmpty
import com.steve1316.uma_android_automation.components.IconRaceDayRibbon
import com.steve1316.uma_android_automation.components.IconRaceListFansIcon
import com.steve1316.uma_android_automation.components.IconRaceListMaidenPill
import com.steve1316.uma_android_automation.components.IconRaceListPredictionDoubleStar
import com.steve1316.uma_android_automation.components.IconRaceListPredictionSingleStar
import com.steve1316.uma_android_automation.components.IconRaceListSelectionBracketBottomRight
import com.steve1316.uma_android_automation.components.IconScrollListBottomRight
import com.steve1316.uma_android_automation.components.IconScrollListTopLeft
import com.steve1316.uma_android_automation.components.LabelFirstPlace
import com.steve1316.uma_android_automation.components.LabelRaceCriteriaFans
import com.steve1316.uma_android_automation.components.LabelRaceCriteriaG1
import com.steve1316.uma_android_automation.components.LabelRaceCriteriaG3OrAbove
import com.steve1316.uma_android_automation.components.LabelRaceCriteriaMaiden
import com.steve1316.uma_android_automation.components.LabelRaceCriteriaPreOpOrAbove
import com.steve1316.uma_android_automation.components.LabelRaceCriteriaTrophies
import com.steve1316.uma_android_automation.components.LabelRaceSelectionFans
import com.steve1316.uma_android_automation.components.LabelRivalRacer
import com.steve1316.uma_android_automation.components.LabelThereAreNoRacesToCompeteIn
import com.steve1316.uma_android_automation.types.Aptitude
import com.steve1316.uma_android_automation.types.BoundingBox
import com.steve1316.uma_android_automation.utils.SparkPixelSampler
import com.steve1316.uma_android_automation.utils.editDistance
import com.steve1316.uma_android_automation.utils.grandmastersViewResultsLocked
import com.steve1316.uma_android_automation.types.DateYear
import com.steve1316.uma_android_automation.types.GameDate
import com.steve1316.uma_android_automation.types.PredictionTier
import com.steve1316.uma_android_automation.types.RaceGrade
import com.steve1316.uma_android_automation.types.RunningStyle
import com.steve1316.uma_android_automation.types.TrackDistance
import com.steve1316.uma_android_automation.types.TrackSurface
import com.steve1316.uma_android_automation.utils.CanonicalScreen
import com.steve1316.uma_android_automation.utils.CustomImageUtils.RaceDetails
import com.steve1316.uma_android_automation.utils.ScrollList
import com.steve1316.uma_android_automation.utils.StatusBoard
import com.steve1316.uma_android_automation.utils.isMappedSurface
import com.steve1316.uma_android_automation.utils.swipeCanonical
import com.steve1316.uma_android_automation.utils.tapCanonical
import net.ricecode.similarity.JaroWinklerStrategy
import net.ricecode.similarity.StringSimilarityServiceImpl
import org.json.JSONArray
import org.json.JSONObject
import org.opencv.core.Point
import java.util.Locale
import kotlin.math.abs

/**
 * Factors to shrink a career-goal criteria line template by, ordered most likely first.
 *
 * The game shrinks the criteria line to fit a fixed-width slot, so a long goal string renders smaller than the captured template and never matches at full size. Measured on
 * "In Pre-OP or above, earn first place 2 time(s)." the only passing factors were 0.88 and 0.89, so the step has to stay at 0.01 or a sweep can straddle the window entirely. The game only ever
 * shrinks text to fit, never enlarges it, so nothing above 1.0 is worth probing.
 *
 * The 0.80 floor is empirical rather than derived - the shrink is slot width over natural text width, which nothing bounds at 0.80. A goal string long enough to fall below it reads as an unknown
 * tier, which races anyway and logs a warning, so the warning is the tripwire for widening this.
 */
private val GOAL_CRITERIA_SHRINK_FACTORS: List<Double> = (100 downTo 80).map { it / 100.0 }

/**
 * A tall 1080-wide screen can draw the "fan(s) to go" and "time(s) left" counters below template size (0.94 on 1080x2340; other text down to 0.88 on
 * tall phones). Steps stay at 0.02: a counter drawn 0.02 off a factor already scores about 0.88, under the 0.9 bar.
 */
internal val TALL_GOAL_COUNTER_SHRINK_FACTORS: List<Double> = listOf(1.0, 0.98, 0.96, 0.94, 0.92, 0.90, 0.88)

/** The counter templates come from 1080x1920, where they match at full size, so only a taller 1080-wide screen gets the smaller sizes. */
internal fun hasTallGoalCounters(
    width: Int,
    height: Int,
): Boolean = isMappedSurface(width, height) && height > 1920

/** How far above the goal's progress counter the criteria line search band starts. The line sits ~28px above the counter's center, so this leaves room for a taller or wrapped one. */
private const val GOAL_CRITERIA_BAND_ABOVE_COUNTER = 90

/**
 * Which race grades satisfy a trophy goal, as named by the criteria line above the goal's progress counter. Declaration order is the order the lines are probed in.
 *
 * G1 has its own "In G1," line rather than being inferred from the other two failing to match, so that a goal the bot genuinely cannot read stays distinguishable from a real G1 goal. Conflating
 * the two is what let a missed Pre-OP line silently become "G1 races only" and cost a whole career.
 *
 * @property label The criteria line that identifies this tier on the main screen.
 * @property description How the tier reads in the log.
 */
enum class GoalCriteriaTier(val label: ComponentInterface, val description: String) {
    PRE_OP_OR_ABOVE(LabelRaceCriteriaPreOpOrAbove, "Pre-OP or above criteria"),
    G3_OR_ABOVE(LabelRaceCriteriaG3OrAbove, "G3 or above criteria"),
    G1_ONLY(LabelRaceCriteriaG1, "G1 criteria"),
}

/**
 * Manage and orchestrate the racing process, including mandatory, maiden, and extra races.
 *
 * @property game A reference to the bot's [Game] instance.
 * @property campaign A reference to the current [Campaign] instance.
 */
class Racing(private val game: Game, private val campaign: Campaign) {
    /** Races button for the active scenario; Grand Concert restyles it so the stock template misses. Resolved per access because the scenario is live game state. */
    private val racesButton: ButtonInterface
        get() = if (GrandConcertScenario.matches(game.scenario) || GrandmastersScenario.matches(game.scenario)) ButtonRacesGrandConcert else ButtonRaces

    /** Whether to enable farming fans through extra races. */
    private val enableFarmingFans = SettingsHelper.getBooleanSetting("racing", "enableFarmingFans")

    /** Whether to ignore the warning that appears when racing three times in a row. */
    val ignoreConsecutiveRaceWarning = SettingsHelper.getBooleanSetting("racing", "ignoreConsecutiveRaceWarning")

    /** Whether to bypass the low-energy racing block in Trackblazer. User opt-in to override the safety net. */
    val ignoreLowEnergyRacingBlock = SettingsHelper.getBooleanSetting("racing", "ignoreLowEnergyRacingBlock")

    /** The number of days to wait between running extra races. */
    // coerceAtLeast(1): used as a modulo divisor below; a 0 from a cleared field or imported DB throws ArithmeticException.
    private val daysToRunExtraRaces: Int = SettingsHelper.getIntSetting("racing", "daysToRunExtraRaces").coerceAtLeast(1)

    /** Whether to disable race retries. */
    internal val disableRaceRetries: Boolean = SettingsHelper.getBooleanSetting("racing", "disableRaceRetries")

    /** Whether to enable a free race retry if available. */
    internal val enableFreeRaceRetry: Boolean = SettingsHelper.getBooleanSetting("racing", "enableFreeRaceRetry")

    /** Whether to automatically complete the career on a failure. */
    internal val enableCompleteCareerOnFailure: Boolean = SettingsHelper.getBooleanSetting("racing", "enableCompleteCareerOnFailure")

    /** Whether to force the bot to race extra races regardless of other conditions. */
    val enableForceRacing = SettingsHelper.getBooleanSetting("racing", "enableForceRacing")

    /** Whether to enable the custom racing plan. */
    private val enableRacingPlan = SettingsHelper.getBooleanSetting("racing", "enableRacingPlan")

    /** The number of days to look ahead for better racing opportunities. */
    private val lookAheadDays = SettingsHelper.getIntSetting("racing", "lookAheadDays")

    /** The frequency (in turns) to perform a smart racing evaluation. */
    // coerceAtLeast(1): used as a modulo divisor; a cleared UI field or imported DB persists 0, which throws ArithmeticException.
    private val smartRacingCheckInterval = SettingsHelper.getIntSetting("racing", "smartRacingCheckInterval").coerceAtLeast(1)

    /** The minimum fan count required for a race to be considered. */
    private val minFansThreshold = SettingsHelper.getIntSetting("racing", "minFansThreshold")

    /** The user-preferred track surface for races. */
    private val preferredTrackSurfaceString = SettingsHelper.getStringSetting("racing", "preferredTerrain")

    /** The user-preferred race grades. */
    private val preferredGradesString = SettingsHelper.getStringSetting("racing", "preferredGrades")

    /** The user-preferred track distances. */
    private val preferredTrackDistanceString = SettingsHelper.getStringSetting("racing", "preferredDistances")

    /** The JSON string representing the user's custom racing plan. */
    private val racingPlanJson = SettingsHelper.getStringSetting("racing", "racingPlan")

    /** The minimum quality threshold for a race to be included in the plan. */
    private val minimumQualityThreshold = SettingsHelper.getDoubleSetting("racing", "minimumQualityThreshold")

    /** The factor used to decay race scores over time. */
    private val timeDecayFactor = SettingsHelper.getDoubleSetting("racing", "timeDecayFactor")

    /** Preserves [retriesThisRace] when re-entering [runRaceWithRetries] for a resumed special race. */
    private var preserveRetriesOnNextStandaloneRun: Boolean = false

    /** The minimum improvement required to prioritize a later race. */
    private val improvementThreshold = SettingsHelper.getDoubleSetting("racing", "improvementThreshold")

    /** Whether to strictly follow the racing plan and ignore non-planned races. */
    private val enableMandatoryRacingPlan = SettingsHelper.getBooleanSetting("racing", "enableMandatoryRacingPlan")

    /** Whether to use the in-game race agenda feature. */
    val enableUserInGameRaceAgenda = SettingsHelper.getBooleanSetting("racing", "enableUserInGameRaceAgenda")

    /** Whether to limit extra races to only those in the in-game agenda. */
    private val limitRacesToInGameAgenda = SettingsHelper.getBooleanSetting("racing", "limitRacesToInGameAgenda", true)

    /** The specific in-game race agenda selected by the user. */
    private val selectedUserAgenda = SettingsHelper.getStringSetting("racing", "selectedUserAgenda")

    /** Optional custom agenda title that overrides the selected agenda name for OCR matching. */
    private val customAgendaTitle = SettingsHelper.getStringSetting("racing", "customAgendaTitle")

    /** The effective agenda name used for OCR matching - custom title if provided, otherwise the selected agenda. */
    private val effectiveAgendaName = if (customAgendaTitle.isNotBlank()) customAgendaTitle else selectedUserAgenda

    /** Whether to skip Summer training to do races from the in-game agenda. */
    val skipSummerTrainingForAgenda = SettingsHelper.getBooleanSetting("racing", "skipSummerTrainingForAgenda")

    /** The current number of retries available for the run. */
    internal var raceRetries: Int
        get() = retryBudget.left
        set(value) {
            retryBudget.left = value
        }

    internal val retryBudget =
        CareerRetryBudget(
            scenario = game.scenario,
            trainee = ::currentRaceAttemptTraineeToken,
            load = { runCatching { StartModule.queueStateValue(game.myContext, CAREER_RETRY_BUDGET_STATE_KEY) }.getOrNull() },
            store = { runCatching { StartModule.setQueueStateValue(game.myContext, CAREER_RETRY_BUDGET_STATE_KEY, it) }.getOrDefault(false) },
            maxAgeMs = ACTIVE_RACE_ATTEMPT_MAX_AGE_MS,
        )

    /** Whether to check for the consecutive race warning. */
    internal var raceRepeatWarningCheck = false

    /** Whether a racing-related popup has been encountered. */
    var encounteredRacingPopup = false

    /** Whether this is the first time the bot is racing in the current career. */
    var firstTimeRacing = true

    /** Indicates that a fan requirement has been detected on the main screen. */
    var hasFanRequirement = false

    /**
     * Set when the current decision deferred the fan arm to training: its racing then follows the user's settings. Not keyed to
     * the live date, because race paths re-read it (smart racing's updateDate) before reading the fan arm.
     */
    var fanRequirementDeferred = false

    /** The fan requirement still forces racing: set, and not deferred by the current decision. */
    val fanRequirementForcesRace: Boolean
        get() = forcesFanRace(hasFanRequirement, fanRequirementDeferred)

    /** Indicates that a trophy requirement has been detected on the main screen. */
    var hasTrophyRequirement = false

    /** Which race grades the active trophy goal accepts, or null when a trophy goal is active but its criteria line matched none of the known tiers. */
    var goalCriteriaTier: GoalCriteriaTier? = null

    /** True only for a positively read G1-only requirement, never from a failed read of the other tiers (see [restrictsToG1Only]). */
    val hasG1OnlyRequirement: Boolean get() = restrictsToG1Only(goalCriteriaTier)

    /** The lowest race grade the active trophy goal counts, or null for an unread tier, which stays permissive. */
    private val goalMinimumGrade: RaceGrade? get() = minimumGoalGrade(goalCriteriaTier)

    /** How the active trophy goal's criteria reads in the log, including the case where its tier could not be read at all. */
    private val goalCriteriaDescription: String get() = goalCriteriaTier?.description ?: "an unread criteria tier"

    /** The shrink factor that last matched a goal criteria line, retried first so the full sweep only runs once per goal. */
    private var lastGoalCriteriaShrinkFactor: Double? = null

    /** Indicates that an insufficient goal race result pts requirement has been detected. */
    var hasInsufficientGoalRacePtsRequirement = false

    /** True when the next goal deadline is within [FAN_EMERGENCY_TURN_WINDOW] turns; cached on the main screen because the turns-remaining OCR anchors on the energy label, absent on the race list. */
    var bGoalDeadlineNear = false

    /** Cached turns-remaining behind [bGoalDeadlineNear]; Int.MAX_VALUE when unknown. */
    var goalDeadlineTurnsRemaining = Int.MAX_VALUE

    private val admitsGoalSingleStarRows: Boolean
        get() =
            admitsSingleStarRowsForGradedGoal(
                goalMinimumGrade != null,
                bGoalDeadlineNear,
                goalDeadlineTurnsRemaining,
                countdownReadable = !GrandConcertScenario.matches(game.scenario),
            )

    /**
     * An unmet fan goal is due within [FAN_EMERGENCY_TURN_WINDOW] turns. Gates the generic (non-Grand-Concert) path, admitting single-star
     * predictions and the Junior scroll. Grand Concert uses processGrandConcertForcedFanRace, which ignores the row star.
     */
    var bFanEmergencyActive = false

    /** Tracks the absolute career turn (`campaign.date.day`) to race on based on opportunity cost analysis. */
    private var nextSmartRaceDay: Int? = null

    /** Tracks if the user's race agenda has been loaded during this career. */
    private var hasLoadedUserRaceAgenda = false

    /** Per-race retry and grade state shared across normal races and scenario special races. */
    internal data class RaceAttemptState(
        var lastRaceGrade: RaceGrade? = null,
        var lastRaceFans: Int = 0,
        var bAlarmClockPolicySkippedThisRace: Boolean = false,
        var retriesThisRace: Int = 0,
        var bRunningGoalRace: Boolean = false,
        var bRunningFinaleRace: Boolean = false,
        var bRetryingLostGoalRace: Boolean = false,
        var hasActiveRaceContext: Boolean = false,
        var resultsRetry: ResultsRetry = ResultsRetry.NONE,
        /** Whether an extra race is a career goal; null when unknown. Read it through [isGoalRace]. */
        var extraRaceIsGoal: Boolean? = null,
        var pendingRaceLine: String? = null,
    ) {
        fun isGoalRace(): Boolean? = if (bRunningGoalRace || bRunningFinaleRace) true else extraRaceIsGoal
    }

    internal val attemptState: RaceAttemptState = RaceAttemptState()

    /** Tracks the grade of the last race that was selected. */
    var lastRaceGrade: RaceGrade?
        get() = attemptState.lastRaceGrade
        set(value) {
            attemptState.lastRaceGrade = value
        }
    var lastRaceFans: Int
        get() = attemptState.lastRaceFans
        set(value) {
            attemptState.lastRaceFans = value
        }

    /**
     * The alarm-clock purchase was rejected per `alarmClockPolicy`: [shouldRetryRace] stops retrying this race, else the bot loops
     * retry, popup, reject until [raceRetries] hits zero. Reset with [lastRaceGrade].
     */
    var bAlarmClockPolicySkippedThisRace: Boolean
        get() = attemptState.bAlarmClockPolicySkippedThisRace
        set(value) {
            attemptState.bAlarmClockPolicySkippedThisRace = value
        }

    /** Retries used on the current race. Shared by the button-based and dialog-based retry paths so both honor the per-race limit. */
    var retriesThisRace: Int
        get() = attemptState.retriesThisRace
        set(value) {
            attemptState.retriesThisRace = value
        }

    /** True while a goal race (the race-day ribbon's mandatory race) runs, so a declined Try Again is known to fail the goal. */
    var bRunningGoalRace: Boolean
        get() = attemptState.bRunningGoalRace
        set(value) {
            attemptState.bRunningGoalRace = value
        }

    /** True while a finale race runs or was restored from a persisted active race record. */
    var bRunningFinaleRace: Boolean
        get() = attemptState.bRunningFinaleRace
        set(value) {
            attemptState.bRunningFinaleRace = value
        }

    /** True when the current race attempt was entered by this run or restored from a matching persisted record. */
    var hasActiveRaceContext: Boolean
        get() = attemptState.hasActiveRaceContext
        set(value) {
            attemptState.hasActiveRaceContext = value
        }

    var bRetryingLostGoalRace: Boolean
        get() = attemptState.bRetryingLostGoalRace
        set(value) {
            attemptState.bRetryingLostGoalRace = value
        }

    /**
     * True while an open Try Again dialog is the one the bot opened from the results screen, not the game's own for a failed goal.
     * The bot never presses for a goal race, so there a pressed stage is left over from an older record.
     */
    val openedTryAgainItself: Boolean get() = attemptState.resultsRetry == ResultsRetry.PRESSED && attemptState.isGoalRace() != true

    /** Why this race may not use an ordinary retry, or null. Without an active race record its grade counts as unknown. */
    internal fun ordinaryRetryRefusal(): String? =
        ordinaryRetryRefusal(
            goalRace = attemptState.isGoalRace(),
            grade = activeRaceGradeForAlarmClock(attemptState),
            retriesThisRace = retriesThisRace,
            maxRetriesPerRace = maxRetriesPerRace,
            budgetUnconfirmed = retryBudget.unconfirmed,
            budgetKnown = retryBudget.known,
            budgetLeft = raceRetries,
            reserve = ordinaryRetryReserve(game.scenario),
            alarmClockDeclined = bAlarmClockPolicySkippedThisRace,
            disableRaceRetries = disableRaceRetries,
            enableFreeRaceRetry = enableFreeRaceRetry,
        )

    /** Tier of the LAST [lookupRaceInDatabase] call, reset at each lookup entry; read it immediately after a single lookup. */
    private var lastLookupTier: LookupTier = LookupTier.NONE

    internal enum class LookupTier { NONE, EXACT, FUZZY }

    /**
     * Ranked preference usability of a standard-racing list page for [searchStandardRacingPagesForSurface].
     * Surface fallback ([FALLBACK_B_PLUS], which guarantees B+ surface aptitude on a preferred distance)
     * ranks above distance fallback ([FALLBACK_DISTANCE], which relaxes the distance lock on a required
     * race without an aptitude guard), which ranks above relaxing both ([FALLBACK_SURFACE_AND_DISTANCE]).
     */
    internal enum class StandardRacingSurfaceTier {
        NONE,
        FORCE_FALLBACK,
        FALLBACK_SURFACE_AND_DISTANCE,
        FALLBACK_DISTANCE,
        FALLBACK_B_PLUS,
        PREFERRED_OR_UNKNOWN,
    }

    internal data class SurfaceSearchResult<T>(
        val page: T,
        val tier: StandardRacingSurfaceTier,
    )

    /**
     * Tracks a skip-locked race for the game-side playback hang where Skip disappears after being
     * pressed and no race control returns. Requires Skip to have been seen and pressed at least
     * once plus a pixel-still frame grid across the stall window (even if the playback overlay
     * exposes the Photo button), so a normal first-time race with a long intro or moving live
     * animation is never restarted. Fires at most once per race.
     */
    internal class SkipLockedRaceStallTracker(
        private val stallThresholdMs: Long = SKIP_LOCKED_STALL_MS,
        private val photoProbeDelayMs: Long = SKIP_LOCKED_PHOTO_PROBE_DELAY_MS,
    ) {
        var skipLocked: Boolean = false
            private set
        var skipPresses: Int = 0
            private set
        var lastControlMs: Long = 0L
            private set
        var photoSeenSinceLastControl: Boolean = false
            private set
        var postRaceSignalSeen: Boolean = false
            private set
        var resultsScreenSeen: Boolean = false
            private set
        var restartTriggered: Boolean = false
            private set
        private var stillReference: IntArray? = null
        private var stillSinceMs: Long = 0L
        private var stillCaptures: Int = 0
        private var venueStaticReference: IntArray? = null
        private var venueStaticSinceMs: Long = 0L
        private var venueStaticCaptures: Int = 0
        private var grantedPollDeadlineMs: Long = 0L

        fun onRaceStart(nowMs: Long, restartAlreadyUsedForRace: Boolean) {
            skipLocked = false
            skipPresses = 0
            lastControlMs = nowMs
            photoSeenSinceLastControl = false
            postRaceSignalSeen = false
            resultsScreenSeen = false
            restartTriggered = restartAlreadyUsedForRace
            grantedPollDeadlineMs = 0L
            resetStill()
        }

        fun onSkipLockedDetected(nowMs: Long) {
            skipLocked = true
            onControlActivity(nowMs)
        }

        fun onSkipPressed(nowMs: Long) {
            skipPresses++
            onControlActivity(nowMs)
        }

        fun onControlActivity(nowMs: Long) {
            lastControlMs = nowMs
            photoSeenSinceLastControl = false
            resetStill()
        }

        /**
         * Resets per-attempt playback latches when an accepted Try Again starts a replay inside the
         * same [runRaceWithRetries] loop, keeping [restartTriggered] intact so the once-per-turn
         * stall-restart budget is still enforced.
         */
        fun onRetryReplay(nowMs: Long) {
            skipPresses = 0
            postRaceSignalSeen = false
            resultsScreenSeen = false
            grantedPollDeadlineMs = 0L
            onControlActivity(nowMs)
        }

        fun onOwnUiHold(heldMs: Long) {
            if (heldMs <= 0L) return
            lastControlMs += heldMs
            if (stillReference != null) stillSinceMs += heldMs
            if (venueStaticReference != null) venueStaticSinceMs += heldMs
        }

        /**
         * Clears any in-flight stillness streak and shifts the no-control clock while another app is
         * in front, so foreign-app frames never accumulate stall evidence and returning to a healthy
         * race starts with a clean stillness window. Callers keep `raceStartMs` ticking so a game
         * that crashed to the launcher still exits the 210 s race budget cleanly.
         */
        fun onOtherAppHold(waitedMs: Long) {
            resetStill()
            if (waitedMs > 0L) {
                lastControlMs += waitedMs
            }
        }

        /**
         * True when the stall detector is armed: either on a skip-locked race after at least one
         * Skip press (frozen empty-track hang), or after a multi-Skip sequence (2+ Skip presses,
         * e.g. a finished race/retry that landed on a still letterboxed scene even if the paddock
         * was bypassed). Never armed during a normal intro before Skip (skipPresses == 0) or on
         * an unlocked View Results skip.
         */
        fun isEligibleForStallProbe(): Boolean = (skipLocked && skipPresses >= 1) || skipPresses >= 2

        fun shouldProbePhoto(nowMs: Long): Boolean =
            isEligibleForStallProbe() && !restartTriggered && !photoSeenSinceLastControl && nowMs - lastControlMs >= photoProbeDelayMs

        fun onPhotoVisible() {
            photoSeenSinceLastControl = true
        }

        /**
         * Latches non-frame-rule evidence that the race has moved past live track playback into a
         * letterboxed cutscene, making the 210 s venue-camera expiry restart ineligible while still
         * keeping strict 30 s pixel-still recovery armed for frozen dark cutscenes.
         */
        fun onPostRaceSignal() {
            postRaceSignalSeen = true
        }

        /**
         * Latches positive post-race results UI (1st-place laurel, race-end Next, Trackblazer Rival
         * popup, or TROPHY WON! dialog), disabling BOTH the 210 s venue-camera expiry restart and
         * the strict 30 s stall restart so a recognized finished race is never reopened.
         */
        fun onResultsScreenSeen() {
            postRaceSignalSeen = true
            resultsScreenSeen = true
        }

        /**
         * True when this race is eligible for the post-210 s static venue-camera restart:
         * a skip-locked race after its single pre-race intro Skip, before any post-race / results /
         * ending cutscene signal and before the per-race stall restart has been spent.
         */
        fun isEligibleForVenueExpiryRestart(): Boolean =
            skipLocked && skipPresses == 1 && !postRaceSignalSeen && !restartTriggered

        /**
         * Hard exit deadline for [runRaceWithRetries]: extends [budgetMs] by [VENUE_EXPIRY_POLL_WINDOW_MS]
         * while the race is eligible for a static venue-camera expiry restart, and latches that deadline
         * once [elapsedMs] approaches [budgetMs] (within [DEADLINE_LATCH_MARGIN_MS]) so a pass that starts
         * at e.g. 209 s and sees a post-race signal or 2nd Skip at 211 s never snaps the deadline backward
         * to 210 s before `ButtonNext` is read. Recognized post-race results UI near [budgetMs] also
         * receives a bounded [RESULTS_FINISH_GRACE_MS] finish grace so results cleanup is not cut short.
         */
        fun raceBudgetDeadlineMs(budgetMs: Long, elapsedMs: Long = 0L): Long {
            val nearOrPastBudget = elapsedMs + DEADLINE_LATCH_MARGIN_MS >= budgetMs
            if (nearOrPastBudget && isEligibleForVenueExpiryRestart()) {
                grantedPollDeadlineMs = maxOf(grantedPollDeadlineMs, budgetMs + VENUE_EXPIRY_POLL_WINDOW_MS)
            }
            if (nearOrPastBudget && resultsScreenSeen) {
                grantedPollDeadlineMs = maxOf(grantedPollDeadlineMs, budgetMs + RESULTS_FINISH_GRACE_MS)
            }
            val current = if (isEligibleForVenueExpiryRestart()) budgetMs + VENUE_EXPIRY_POLL_WINDOW_MS else budgetMs
            return maxOf(current, grantedPollDeadlineMs)
        }

        fun recordNoControlFrame(grid: IntArray?, nowMs: Long, gameInFront: Boolean = true) {
            if (!gameInFront) {
                resetStill()
                return
            }
            if (grid == null) return
            val still = stillReference?.let { framesStill(it, grid) } ?: false
            if (!still) {
                stillReference = grid
                stillSinceMs = nowMs
                stillCaptures = 1
            } else {
                stillCaptures++
            }
            val mostlyStatic = venueStaticReference?.let { framesMostlyStatic(it, grid, VENUE_CAMERA_MAX_CHANGED_CELLS) } ?: false
            if (!mostlyStatic) {
                venueStaticReference = grid
                venueStaticSinceMs = nowMs
                venueStaticCaptures = 1
            } else {
                venueStaticCaptures++
            }
        }

        fun isSceneStill(nowMs: Long): Boolean =
            stillCaptures >= FROZEN_MIN_CAPTURES && nowMs - stillSinceMs >= FROZEN_MIN_STILL_MS

        fun isVenueCameraStatic(nowMs: Long): Boolean =
            venueStaticCaptures >= FROZEN_MIN_CAPTURES && nowMs - venueStaticSinceMs >= FROZEN_MIN_STILL_MS

        fun shouldRestartNow(nowMs: Long): Boolean =
            isEligibleForStallProbe() &&
                !resultsScreenSeen &&
                !restartTriggered &&
                nowMs - lastControlMs >= stallThresholdMs &&
                isSceneStill(nowMs)

        /**
         * True when the 210 s race budget ran out on a static venue-camera scene (tolerating up to
         * [VENUE_CAMERA_MAX_CHANGED_CELLS] shimmering cells while the rest of the frame stays still).
         * Requires an eligible pre-finish skip-locked race, respects the once-per-race-turn restart
         * budget, and stays false once post-race / finale-ending signals appear or while a race plays.
         */
        fun shouldRestartOnBudgetExpiry(nowMs: Long): Boolean =
            isEligibleForVenueExpiryRestart() &&
                nowMs - lastControlMs >= stallThresholdMs &&
                isVenueCameraStatic(nowMs)

        fun markRestartTriggered() {
            restartTriggered = true
        }

        private fun resetStill() {
            stillReference = null
            stillSinceMs = 0L
            stillCaptures = 0
            venueStaticReference = null
            venueStaticSinceMs = 0L
            venueStaticCaptures = 0
        }
    }

    /** One suitable Trackblazer race row with the lookup provenance ([lookupTier] / [matchCount]) captured at its own lookup, since [lastLookupTier] is overwritten by later rows. */
    internal data class TrackblazerCandidate(
        val point: Point,
        val race: RaceData,
        val detectedName: String,
        val isRival: Boolean,
        val starTier: PredictionTier,
        val lookupTier: LookupTier,
        val matchCount: Int,
    )

    data class TrackblazerRaceSelection(val point: Point, val raceData: RaceData, val enteredRace: EnteredRace)

    /** The race the extra-race selection committed to this attempt, read at the completion tail; null yields an `unresolved` fact. Cleared at the top of [handleExtraRace]. */
    private var stagedExtraRaceEntry: EnteredRace? = null

    /** The plain "which race and why" line staged where a race is selected and logged once when the bot confirms it; cleared once logged. */
    private var pendingRaceLine: String?
        get() = attemptState.pendingRaceLine
        set(value) {
            attemptState.pendingRaceLine = value
        }

    /**
     * Clears stale grade, fan, goal-race, and retry-declined state before entering a standalone
     * non-goal scenario race (GR, WBC, SWBC) that bypasses [handleRaceEvents].
     *
     * Grade policy: GR, WBC, and SWBC are non-fatal EX scenario races (not G1, not goal races,
     * and not Finale), so [lastRaceGrade] is cleared to null and only explicit `Always` alarm-clock
     * policy may spend Carats on them. The Grandmasters finale race at turn 78 goes through
     * [handleMandatoryRace] and gets [RaceGrade.FINALE].
     */
    fun resetForSpecialRace(preserveRetries: Boolean = false) {
        resetStateForSpecialRace(attemptState, preserveRetries = preserveRetries)
        preserveRetriesOnNextStandaloneRun = preserveRetries
    }

    private fun currentRaceAttemptTraineeToken(): String =
        raceAttemptTraineeToken(
            appliedPresetTrainee = SettingsHelper.getStringSetting("general", "appliedPresetTrainee"),
            currentProfileName = SettingsHelper.getStringSetting("misc", "currentProfileName"),
            ocrTraineeName = campaign.trainee.name,
        )

    /** Records an entered race attempt in memory and SQLite so a restart preserves per-race retries and race identity. */
    internal fun beginActiveRaceAttempt(
        runningGoalRace: Boolean,
        finaleSeason: Boolean,
        grade: RaceGrade? = lastRaceGrade,
        extraRaceIsGoal: Boolean? = null,
    ) {
        attemptState.hasActiveRaceContext = true
        attemptState.extraRaceIsGoal = extraRaceIsGoal
        attemptState.bRunningGoalRace = runningGoalRace
        attemptState.bRunningFinaleRace = finaleSeason
        val record =
            ActiveRaceAttemptRecord(
                scenario = game.scenario,
                trainee = currentRaceAttemptTraineeToken(),
                turn = exactObservedTurnForStallBudget(campaign.date.dayObserved, campaign.date.lastUpdateDayExact, campaign.date.day),
                retriesThisRace = retriesThisRace.coerceAtLeast(0),
                alarmClockSkipped = bAlarmClockPolicySkippedThisRace,
                runningGoalRace = runningGoalRace,
                finaleSeason = finaleSeason,
                raceGrade = grade,
                atMs = System.currentTimeMillis(),
                retryingLostGoalRace = bRetryingLostGoalRace,
                resultsRetry = attemptState.resultsRetry,
                extraRaceIsGoal = attemptState.extraRaceIsGoal,
            )
        runCatching { persistActiveRaceAttempt(game.myContext, record) }
    }

    /** Persists updated retry or declined-purchase progress before tapping retry or closing; false if SQLite write failed. */
    internal fun persistActiveRaceAttemptProgress(): Boolean {
        val existing = activeRaceAttemptInMemory
        val nowMs = System.currentTimeMillis()
        val record =
            ActiveRaceAttemptRecord(
                scenario = game.scenario,
                trainee = currentRaceAttemptTraineeToken().ifEmpty { existing?.trainee.orEmpty() },
                turn =
                    exactObservedTurnForStallBudget(campaign.date.dayObserved, campaign.date.lastUpdateDayExact, campaign.date.day)
                        ?: existing?.turn,
                retriesThisRace = retriesThisRace.coerceAtLeast(0),
                alarmClockSkipped = bAlarmClockPolicySkippedThisRace,
                runningGoalRace = bRunningGoalRace || (existing?.runningGoalRace == true),
                finaleSeason = bRunningFinaleRace || campaign.date.bIsFinaleSeason || (existing?.finaleSeason == true),
                raceGrade = lastRaceGrade ?: existing?.raceGrade,
                atMs = nowMs,
                retryingLostGoalRace = bRetryingLostGoalRace,
                resultsRetry = attemptState.resultsRetry,
                extraRaceIsGoal = attemptState.extraRaceIsGoal,
            )
        val persisted = runCatching { persistActiveRaceAttempt(game.myContext, record) }.getOrDefault(false)
        if (persisted) {
            attemptState.hasActiveRaceContext = true
        }
        return saveRetryProgress(ownRetry = openedTryAgainItself, raceSaved = persisted, saveBudget = retryBudget::save)
    }

    /** Takes up the career's retry budget when [Game.start] attaches: full for a career the bot launched, else the saved one after a check. */
    internal fun attachCareerRetryBudget() {
        if (game.careerLaunched) return retryBudget.start()
        if (retryBudget.restore()) {
            MessageLog.i(TAG, "[RACE] Found a saved retry count for this career. The next main screen checks it; until then only failed goal races are retried.")
        } else {
            MessageLog.i(TAG, "[RACE] No saved retry budget for this career. Only failed goal races are retried.")
        }
    }

    /** Gives back the retry an ordinary race was counted for when the Alarm Clock purchase was declined, since nothing was spent. */
    internal fun markAlarmClockDeclined() {
        if (openedTryAgainItself && !bAlarmClockPolicySkippedThisRace && retriesThisRace > 0) raceRetries++
        bAlarmClockPolicySkippedThisRace = true
    }

    /** Called on every race control: after a results-screen Try Again these prove that the race restarted. */
    private fun noteRaceReplaying() {
        if (!openedTryAgainItself) return
        attemptState.resultsRetry = ResultsRetry.REPLAYING
        // The race restarted although no dialog counted the retry.
        if (retriesThisRace == 0) {
            retriesThisRace = 1
            raceRetries = (raceRetries - 1).coerceAtLeast(0)
        }
        persistActiveRaceAttemptProgress()
    }

    /** Presses the results screen's Try Again on the frame it was judged on. */
    private fun openTryAgainFromResults(bitmap: Bitmap): Boolean {
        MessageLog.i(TAG, "[RACE] Finished this $lastRaceGrade race below 1st. Pressing Try Again on the results screen.")
        val opened =
            pressResultsTryAgain(
                setStage = { attemptState.resultsRetry = it },
                saveProgress = { persistActiveRaceAttemptProgress() },
                press = { ButtonTryAgainAlt.click(game.imageUtils, sourceBitmap = bitmap) },
                waitForDialog = {
                    (1..10).any {
                        game.wait(0.5, skipWaitingForLoading = true)
                        DialogUtils.getDialog(game.imageUtils) != null || !ButtonNext.check(game.imageUtils)
                    }
                },
            )
        if (!opened) MessageLog.w(TAG, "[RACE] Not retrying this race: Try Again did not open. Pressing Next.")
        return opened
    }

    /** Applies a matching persisted race attempt on resume (covering both open Try Again and paddock resumes). */
    internal fun applyRestoredActiveRaceAttempt(
        record: ActiveRaceAttemptRecord,
        preserveOnNextStandalone: Boolean = true,
    ) {
        applyRestoredActiveRaceAttemptToState(attemptState, record)
        if (preserveOnNextStandalone) {
            preserveRetriesOnNextStandaloneRun = true
        }
    }

    /** Re-applies any matching persisted or in-memory race attempt (covers same-process reopen onto paddock or Try Again). */
    internal fun restoreActiveRaceAttemptIfPresent(preserveOnNextStandalone: Boolean = true): ActiveRaceAttemptRecord? {
        val restored = runCatching { restoreActiveRaceAttempt(game.myContext, game.scenario, currentRaceAttemptTraineeToken()) }.getOrNull() ?: return null
        applyRestoredActiveRaceAttempt(restored, preserveOnNextStandalone = preserveOnNextStandalone)
        return restored
    }

    /** Clears active race attempt state once results finish, a main screen is reached, or a fresh career launches. */
    internal fun clearActiveRaceAttempt() {
        clearActiveRaceAttemptState(attemptState)
        preserveRetriesOnNextStandaloneRun = false
        preselectedRaceStaged = false
        runCatching { resetActiveRaceAttempt(game.myContext) }
        campaign.onActiveRaceAttemptCleared()
    }

    /** The fan count the goal text named at the last eligibility check, for the reason line; null when it named none. */
    private var goalFanTargetRead: Int? = null

    /** What the game's racing popup said when the bot last saw one, and the turn that popup forced a race decision on; the note counts only on that turn. */
    var racingPopupNote: String? = null
    var popupForcedTurn: Int? = null

    private val requirementActive: Boolean
        get() = fanRequirementForcesRace || hasTrophyRequirement || hasInsufficientGoalRacePtsRequirement || bFanEmergencyActive

    /** Why a race is being entered when no race-specific reason applies, from the requirement flags and settings as they stand now. */
    private fun requirementReason(): String =
        plainRequirementReason(
            scenarioFanReason = campaign.fanRaceReasonForLine(),
            hasFanRequirement = fanRequirementForcesRace,
            fanEmergency = bFanEmergencyActive,
            fanGoalTarget = goalFanTargetRead,
            turnsToGoal = goalDeadlineTurnsRemaining.takeIf { it != Int.MAX_VALUE },
            fans = campaign.trainee.fans,
            hasResultPtsRequirement = hasInsufficientGoalRacePtsRequirement,
            trophyCriteria = if (hasTrophyRequirement) goalCriteriaDescription else null,
            popupNote = racingPopupNote.takeIf { popupForcedTurn == campaign.date.day },
            forceRacing = enableForceRacing,
            farmingInterval = daysToRunExtraRaces.takeIf { enableFarmingFans && !enableRacingPlan },
        )

    private fun stageRaceLine(name: String?, grade: RaceGrade?, fans: Int, reason: String) {
        pendingRaceLine = plainRaceLine(name, grade, fans, reason)
    }

    /** Logs the staged line once; without one, [fallbackReason] names an unread race, and a null fallback logs nothing. */
    private fun logPendingRaceLine(fallbackReason: String?) {
        val line = pendingRaceLine ?: fallbackReason?.let { plainRaceLine(null, lastRaceGrade, lastRaceFans, it) }
        pendingRaceLine = null
        if (line != null) MessageLog.i(TAG, line)
    }

    /** True only right after [stageTrackblazerRaceLine] staged a pre-selected race for [handleSelectedRace]. */
    private var preselectedRaceStaged: Boolean = false

    /** Stages the line for a Trackblazer pick that [handleSelectedRace] then confirms. */
    fun stageTrackblazerRaceLine(race: RaceData, consecutiveRaces: Int) {
        preselectedRaceStaged = true
        stageRaceLine(race.name, race.grade, race.fans, plainTrackblazerReason(race.isRival, consecutiveRaces, if (requirementActive) requirementReason() else null))
    }

    /** Logs the line for a race the bot enters without going through [handleRaceEvents], such as a Unity Cup showdown. */
    fun logPlainRace(name: String?, grade: RaceGrade?, fans: Int, reason: String) {
        MessageLog.i(TAG, plainRaceLine(name, grade, fans, reason))
    }

    /** Builds an [EnteredRace] fact from one turn-scoped lookup; an ambiguous set is never flattened to the first row. Call immediately after the lookup. */
    private fun enteredRaceFromLookup(path: EnteredRacePath, turn: Int, matches: List<RaceData>): EnteredRace =
        enteredRaceFromResolution(path, turn, lastLookupTier, matches.size, matches.singleOrNull()?.name)

    /** Whether to stop the bot when a mandatory race is detected. */
    internal val enableStopOnMandatoryRace: Boolean = SettingsHelper.getBooleanSetting("racing", "enableStopOnMandatoryRaces")

    /** Whether a mandatory race has been detected during the check. */
    internal var detectedMandatoryRaceCheck = false

    /** The race strategy override for the Junior Year. */
    internal val juniorYearRaceStrategy = SettingsHelper.getStringSetting("racing", "juniorYearRaceStrategy")

    /** The user's originally selected race strategy. */
    internal val userSelectedOriginalStrategy = SettingsHelper.getStringSetting("racing", "originalRaceStrategy")

    /** Whether the Junior Year strategy override has been applied. */
    private var bHasSetStrategyJunior: Boolean = false

    /** Whether the original strategy has been restored after Junior Year. */
    private var bHasSetStrategyOriginal: Boolean = false

    /** A control flag used between the dialog handler and [selectRaceStrategy]. Only set when a strategy is selected in the dialog handler and unset at the beginning of [selectRaceStrategy]. */
    var bHasSetTemporaryRunningStyle: Boolean = false

    /** Every race row of the bulk race data (the same races.json rows the races table holds), all turns. */
    val raceCalendar: List<RaceData> = loadRaceCalendar()

    /** The complete race database loaded at initialization, by race name. */
    private val raceData: Map<String, RaceData> = raceCalendar.associateBy { it.name }

    private fun racesOnTurn(): List<RaceData> = raceCalendar.filter { it.turnNumber == campaign.date.day }

    /** Every trainee's goal races by turn; the Grand Concert asset carries all of them, not only that scenario's. */
    private val goalFacts: GrandConcertFanFacts? by lazy { GrandConcertFanFacts.loadFromAssets(game.myContext) }

    /** The trainee's goal race names for [turn], empty when the trainee or the turn has none. */
    private fun goalRaceNamesForTurn(turn: Int): Set<String> = knownGoalRaceNamesForTurn(turn).orEmpty()

    /** Null when the trainee is not known, so that "no goal race" is never a guess. */
    private fun knownGoalRaceNamesForTurn(turn: Int): Set<String>? {
        val match = goalFacts?.match(campaign.trainee.name) as? GrandConcertFanFacts.Match.Matched ?: return null
        return goalRaceNames(match.facts.mandatoryGates, turn)
    }

    /** The user's defined planned races loaded at initialization. */
    private val userPlannedRaces: List<PlannedRace> = loadUserPlannedRaces()

    /** Retries a race may use from the Try Again dialog; a lost goal race may go beyond it (see [raceRetryLimit]). */
    internal val maxRetriesPerRace = 1

    /**
     * Information about a specific race.
     *
     * @property name The internal name of the race.
     * @property grade The grade of the race (e.g., G1, G2, G3).
     * @property fans The number of fans gained by winning the race.
     * @property nameFormatted The user-friendly formatted name of the race.
     * @property trackSurface The track surface (e.g., Turf, Dirt).
     * @property trackDistance The distance category of the race (e.g., Sprint, Mile).
     * @property turnNumber The specific turn number the race occurs on.
     * @property isRival Indicates if the race is a Rival Race.
     */
    data class RaceData(
        val name: String,
        val grade: RaceGrade,
        val fans: Int,
        val nameFormatted: String,
        val trackSurface: TrackSurface,
        val trackDistance: TrackDistance,
        val turnNumber: Int,
        var isRival: Boolean = false,
    ) {
        /**
         * Secondary constructor for initializing [RaceData] from raw database strings.
         *
         * @param name The internal name of the race.
         * @param grade The string representation of the race grade.
         * @param fans The number of fans gained.
         * @param nameFormatted The user-friendly formatted name.
         * @param trackSurface The string representation of the track surface.
         * @param trackDistance The string representation of the track distance.
         * @param turnNumber The specific turn number.
         */
        constructor(
            name: String,
            grade: String,
            fans: Int,
            nameFormatted: String,
            trackSurface: String,
            trackDistance: String,
            turnNumber: Int,
        ) : this(
            name,
            // Scraper source uses "Pre-Op" but we need "PRE_OP" for our enum.
            RaceGrade.fromName(grade.lowercase().replace("pre-op", "pre_op"))!!,
            fans,
            nameFormatted,
            TrackSurface.fromName(trackSurface)!!,
            // Scraper source uses "Short" instead of "Sprint" which is expected by our enum.
            TrackDistance.fromName(trackDistance.lowercase().replace("short", "sprint"))!!,
            turnNumber,
        )
    }

    /**
     * Represents a race that has been evaluated and assigned a score for smart racing.
     *
     * @property raceData The data for evaluated race.
     * @property score The final calculated score for the race.
     * @property fansScore The score component based on fan gains.
     * @property gradeScore The score component based on race grade.
     * @property aptitudeBonus The bonus applied based on the trainee's aptitudes.
     */
    data class ScoredRace(val raceData: RaceData, val score: Double, val fansScore: Double, val gradeScore: Double, val aptitudeBonus: Double)

    data class PredictionAnchor(val location: Point, val tier: PredictionTier)

    /**
     * Stores information about a race that the user has planned.
     *
     * @property raceName The name of the planned race.
     * @property date The date string assigned to the planned race.
     * @property priority The priority level of the planned race.
     * @property turnNumber The turn number the planned race occurs on.
     */
    data class PlannedRace(val raceName: String, val date: String, val priority: Int, val turnNumber: Int)

    companion object {
        private val TAG: String = "[${MainActivity.loggerTag}]Racing"

        /**
         * Refreshes the turn date from a mandatory race list via [Campaign.updateDate] so scenario
         * date resolvers and turn cycles stay reconciled, returning whether OCR succeeded.
         */
        internal fun refreshMandatoryRaceListDate(
            isFinaleSeason: Boolean,
            updateDate: () -> Unit,
            readUpdateSucceeded: () -> Boolean,
            onReadFailed: () -> Unit,
        ): Boolean {
            if (isFinaleSeason) return false
            updateDate()
            if (readUpdateSucceeded()) return true
            onReadFailed()
            return false
        }

        /** Queue-state key persisting the once-per-race-turn stall restart marker across process deaths. */
        internal const val STALL_RESTART_STATE_KEY = "stallRestartBudget"

        /** Max changed cells out of the 32x18 grid allowed for a static venue-camera hang on 210 s budget expiry. */
        internal const val VENUE_CAMERA_MAX_CHANGED_CELLS: Int = 4

        /** Bounded post-budget polling window so drifting clouds on a hung venue camera settle into a fixed-reference static window. */
        internal const val VENUE_EXPIRY_POLL_WINDOW_MS: Long = 60_000L

        /** Margin before budget expiry where an eligible poll deadline latches across the boundary pass. */
        internal const val DEADLINE_LATCH_MARGIN_MS: Long = 15_000L

        /** Extra finish grace once recognized post-race results UI appears near the race budget ceiling. */
        internal const val RESULTS_FINISH_GRACE_MS: Long = 30_000L

        /** Same 24-hour freshness window as saved queue state. */
        internal const val STALL_RESTART_MAX_AGE_MS: Long = 24 * 60 * 60 * 1000L

        internal data class StallRestartRecord(
            val queueRun: Int?,
            val scenario: String,
            val turn: Int?,
            val atMs: Long,
        )

        internal fun encodeStallRestartRecord(record: StallRestartRecord): String =
            org.json.JSONObject()
                .put("queueRun", record.queueRun ?: org.json.JSONObject.NULL)
                .put("scenario", record.scenario)
                .put("turn", record.turn ?: org.json.JSONObject.NULL)
                .put("atMs", record.atMs)
                .toString()

        internal fun parseStallRestartRecord(raw: String?, nowMs: Long): StallRestartRecord? {
            if (raw.isNullOrBlank()) return null
            return try {
                val json = org.json.JSONObject(raw)
                val atMs = json.getLong("atMs")
                if (nowMs - atMs !in 0..STALL_RESTART_MAX_AGE_MS) return null
                val queueRun = if (json.has("queueRun") && !json.isNull("queueRun")) json.getInt("queueRun") else null
                val turn = if (json.has("turn") && !json.isNull("turn")) json.getInt("turn") else null
                StallRestartRecord(
                    queueRun = queueRun,
                    scenario = json.getString("scenario"),
                    turn = turn,
                    atMs = atMs,
                )
            } catch (_: Exception) {
                null
            }
        }

        /** Observed exact career turn for stall-restart budgeting, or null when unread or inexact (e.g. GM default day 73). */
        internal fun exactObservedTurnForStallBudget(dayObserved: Boolean, lastUpdateDayExact: Boolean, day: Int): Int? =
            if (dayObserved && lastUpdateDayExact) day else null

        /**
         * Once-per-race-attempt budget for skip-locked stall restarts. Survives
         * [Campaign.reloadTraineeConfig] Racing rebuilds, same-run queue retries, and process death
         * (via `queueState.stallRestartBudget`). Clears when a race reaches its results screen
         * (`ButtonNext`, so a Try Again replay gets one bounded stall restart), when the career turn
         * advances, or when a new career is launched or finished.
         */
        internal class StallRestartTurnBudget {
            internal enum class TurnAdvanceAction {
                UNCHANGED,
                BOUND,
                CLEARED,
            }

            private var lastRecord: StallRestartRecord? = null

            @Synchronized
            fun hasRestartedThisTurn(
                queueRun: Int?,
                scenario: String,
                turnObserved: Int?,
                persistedRaw: String? = null,
                nowMs: Long = System.currentTimeMillis(),
            ): Boolean {
                val active = lastRecord ?: parseStallRestartRecord(persistedRaw, nowMs)?.also { lastRecord = it } ?: return false
                if (active.scenario != scenario || active.queueRun != queueRun) return false
                // When either the recorded restart or the resumed race had no exact date banner
                // (resumed directly onto the race screen or inexact finale fallback), treat the
                // matching (queueRun, scenario) marker as capping the same race until a new turn,
                // a completed race, or a new career clears it.
                return active.turn == null || turnObserved == null || active.turn == turnObserved
            }

            @Synchronized
            fun recordRestart(
                queueRun: Int?,
                scenario: String,
                turnObserved: Int?,
                nowMs: Long = System.currentTimeMillis(),
            ): StallRestartRecord {
                val rec = StallRestartRecord(queueRun = queueRun, scenario = scenario, turn = turnObserved, atMs = nowMs)
                lastRecord = rec
                return rec
            }

            /**
             * Reconciles a stored stall-restart marker against an exact main-screen [turnObserved]:
             * - null [turnObserved] (unread or inexact): leaves any stored marker untouched.
             * - active marker with null turn (recorded on a resumed race before any date read): binds
             *   it to [turnObserved] so the same turn stays capped and the next turn clears it.
             * - active marker on a different turn: clears the marker.
             */
            @Synchronized
            fun reconcileMainScreenTurn(
                turnObserved: Int?,
                persistedRaw: String? = null,
                nowMs: Long = System.currentTimeMillis(),
            ): Pair<TurnAdvanceAction, StallRestartRecord?> {
                val active = lastRecord ?: parseStallRestartRecord(persistedRaw, nowMs) ?: return TurnAdvanceAction.UNCHANGED to null
                if (turnObserved == null) {
                    lastRecord = active
                    return TurnAdvanceAction.UNCHANGED to active
                }
                if (active.turn == null) {
                    val bound = active.copy(turn = turnObserved)
                    lastRecord = bound
                    return TurnAdvanceAction.BOUND to bound
                }
                if (active.turn == turnObserved) {
                    lastRecord = active
                    return TurnAdvanceAction.UNCHANGED to active
                }
                lastRecord = null
                return TurnAdvanceAction.CLEARED to null
            }

            @Synchronized
            fun clearIfTurnAdvanced(
                turnObserved: Int?,
                persistedRaw: String? = null,
                nowMs: Long = System.currentTimeMillis(),
            ): Boolean = reconcileMainScreenTurn(turnObserved, persistedRaw, nowMs).first == TurnAdvanceAction.CLEARED

            /**
             * Clears a matching stall-restart marker once that race reaches results cleanly, so a
             * restart that landed straight on a race screen (with `turnObserved == null`) does not
             * keep later races blocked until a main screen is observed.
             */
            @Synchronized
            fun clearIfRaceCompleted(
                queueRun: Int?,
                scenario: String,
                turnObserved: Int?,
                persistedRaw: String? = null,
                nowMs: Long = System.currentTimeMillis(),
            ): Boolean {
                val active = lastRecord ?: parseStallRestartRecord(persistedRaw, nowMs) ?: return false
                if (active.scenario != scenario || active.queueRun != queueRun) return false
                if (active.turn != null && turnObserved != null && active.turn != turnObserved) return false
                lastRecord = null
                return true
            }

            @Synchronized
            fun reset() {
                lastRecord = null
            }
        }

        internal val stallRestartTurnBudget = StallRestartTurnBudget()

        /** True only when the game itself is in front (neither our own UI nor another foreground app). */
        internal fun gameInFrontForStallRestart(ownUiInFront: Boolean, otherAppInFront: Boolean): Boolean =
            !ownUiInFront && !otherAppInFront

        /**
         * True when the fallback tap must hold for another foreground app rather than tapping the
         * screen. Re-checks live foreground state whenever our own UI is not currently resumed so
         * an own-UI -> foreign-app transition or a switch during photo OCR never dispatches a blind tap.
         */
        internal fun shouldHoldForOtherAppBeforeFallbackTap(
            otherAppBeforeTap: Boolean,
            ownUiInFrontNow: Boolean,
            otherAppInFrontNow: () -> Boolean,
        ): Boolean = otherAppBeforeTap || (!ownUiInFrontNow && otherAppInFrontNow())

        /** Clears both in-memory and persisted stall-restart budget when a career launches or completes. */
        internal fun resetStallRestartBudget(context: android.content.Context) {
            stallRestartTurnBudget.reset()
            StartModule.setQueueStateValue(context, STALL_RESTART_STATE_KEY, "")
        }

        /** Binds a null-turn marker to the first observed exact turn, or clears an earlier turn's marker once the career advances. */
        internal fun clearStallRestartBudgetIfTurnAdvanced(context: android.content.Context, turnObserved: Int) {
            val raw = StartModule.queueStateValue(context, STALL_RESTART_STATE_KEY)
            val (action, record) = stallRestartTurnBudget.reconcileMainScreenTurn(turnObserved, persistedRaw = raw)
            when (action) {
                StallRestartTurnBudget.TurnAdvanceAction.CLEARED ->
                    StartModule.setQueueStateValue(context, STALL_RESTART_STATE_KEY, "")
                StallRestartTurnBudget.TurnAdvanceAction.BOUND ->
                    if (record != null) {
                        StartModule.setQueueStateValue(context, STALL_RESTART_STATE_KEY, encodeStallRestartRecord(record))
                    }
                StallRestartTurnBudget.TurnAdvanceAction.UNCHANGED -> Unit
            }
        }

        /** Clears a matching stall-restart marker once the race reaches results cleanly. */
        internal fun clearStallRestartBudgetAfterCompletedRace(
            context: android.content.Context,
            queueRun: Int?,
            scenario: String,
            turnObserved: Int?,
        ) {
            val raw = StartModule.queueStateValue(context, STALL_RESTART_STATE_KEY)
            if (stallRestartTurnBudget.clearIfRaceCompleted(queueRun, scenario, turnObserved, persistedRaw = raw)) {
                StartModule.setQueueStateValue(context, STALL_RESTART_STATE_KEY, "")
            }
        }

        internal const val ACTIVE_RACE_ATTEMPT_STATE_KEY: String = "activeRaceAttempt"
        internal const val CAREER_RETRY_BUDGET_STATE_KEY: String = "careerRetryBudget"
        internal const val ACTIVE_RACE_ATTEMPT_MAX_AGE_MS: Long = 24 * 60 * 60 * 1000L

        internal data class ActiveRaceAttemptRecord(
            val scenario: String,
            val trainee: String,
            val turn: Int?,
            val retriesThisRace: Int,
            val alarmClockSkipped: Boolean,
            val runningGoalRace: Boolean,
            val finaleSeason: Boolean,
            val raceGrade: RaceGrade?,
            val atMs: Long,
            val retryingLostGoalRace: Boolean = false,
            val resultsRetry: ResultsRetry = ResultsRetry.NONE,
            val extraRaceIsGoal: Boolean? = null,
        )

        @Volatile
        internal var activeRaceAttemptInMemory: ActiveRaceAttemptRecord? = null

        internal fun normalizeRaceAttemptTraineeToken(raw: String): String {
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) return ""
            return deOutfitTraineeName(trimmed)
                .trim()
                .lowercase(java.util.Locale.ROOT)
                .replace(Regex("\\s+"), " ")
        }

        internal fun raceAttemptTraineeToken(
            appliedPresetTrainee: String = "",
            currentProfileName: String = "",
            ocrTraineeName: String = "",
        ): String {
            val raw =
                appliedPresetTrainee
                    .ifBlank { currentProfileName }
                    .ifBlank { ocrTraineeName }
                    .trim()
            if (raw.isEmpty()) return ""
            return normalizeRaceAttemptTraineeToken(raw)
        }

        internal fun encodeActiveRaceAttemptRecord(record: ActiveRaceAttemptRecord): String =
            org.json.JSONObject()
                .put("scenario", record.scenario)
                .put("trainee", record.trainee)
                .put("turn", record.turn ?: org.json.JSONObject.NULL)
                .put("retriesThisRace", record.retriesThisRace.coerceAtLeast(0))
                .put("alarmClockSkipped", record.alarmClockSkipped)
                .put("runningGoalRace", record.runningGoalRace)
                .put("finaleSeason", record.finaleSeason)
                .put("raceGrade", record.raceGrade?.name ?: org.json.JSONObject.NULL)
                .put("atMs", record.atMs)
                .put("retryingLostGoalRace", record.retryingLostGoalRace)
                .put("resultsRetry", record.resultsRetry.name)
                .put("extraRaceIsGoal", record.extraRaceIsGoal ?: JSONObject.NULL)
                .toString()

        internal fun parseActiveRaceAttemptRecord(raw: String?, nowMs: Long): ActiveRaceAttemptRecord? {
            if (raw.isNullOrBlank()) return null
            return try {
                val json = org.json.JSONObject(raw)
                val scenario = json.getString("scenario").trim()
                if (scenario.isEmpty()) return null
                val atMs = json.getLong("atMs")
                if (nowMs - atMs !in 0..ACTIVE_RACE_ATTEMPT_MAX_AGE_MS) return null
                val retriesThisRace = json.getInt("retriesThisRace")
                if (retriesThisRace < 0) return null
                val alarmClockSkipped = json.getBoolean("alarmClockSkipped")
                val runningGoalRace = json.getBoolean("runningGoalRace")
                val finaleSeason = json.getBoolean("finaleSeason")
                val turn = if (json.has("turn") && !json.isNull("turn")) json.getInt("turn") else null
                val gradeRaw = if (json.has("raceGrade") && !json.isNull("raceGrade")) json.getString("raceGrade") else null
                val raceGrade = gradeRaw?.let { name -> RaceGrade.entries.firstOrNull { it.name == name } }
                ActiveRaceAttemptRecord(
                    scenario = scenario,
                    trainee = normalizeRaceAttemptTraineeToken(json.optString("trainee", "")),
                    turn = turn,
                    retriesThisRace = retriesThisRace,
                    alarmClockSkipped = alarmClockSkipped,
                    runningGoalRace = runningGoalRace,
                    finaleSeason = finaleSeason,
                    raceGrade = raceGrade,
                    atMs = atMs,
                    retryingLostGoalRace = json.optBoolean("retryingLostGoalRace", false),
                    resultsRetry = ResultsRetry.entries.firstOrNull { it.name == json.optString("resultsRetry", "") } ?: ResultsRetry.NONE,
                    extraRaceIsGoal = json.opt("extraRaceIsGoal") as? Boolean,
                )
            } catch (_: Exception) {
                null
            }
        }

        /**
         * Returns the active race-attempt record matching [scenario] and [currentTrainee] within
         * [ACTIVE_RACE_ATTEMPT_MAX_AGE_MS], merging in-memory and persisted state conservatively so
         * retry counts and skipped-purchase flags never decrease across a restart.
         */
        internal fun matchingActiveRaceAttemptRecord(
            inMemory: ActiveRaceAttemptRecord?,
            persistedRaw: String?,
            scenario: String,
            currentTrainee: String,
            nowMs: Long,
        ): ActiveRaceAttemptRecord? {
            val normCurrent = normalizeRaceAttemptTraineeToken(currentTrainee)
            fun matches(rec: ActiveRaceAttemptRecord?): ActiveRaceAttemptRecord? {
                if (rec == null) return null
                if (rec.scenario != scenario) return null
                if (nowMs - rec.atMs !in 0..ACTIVE_RACE_ATTEMPT_MAX_AGE_MS) return null
                val normSaved = normalizeRaceAttemptTraineeToken(rec.trainee)
                if (normSaved.isNotEmpty() && normCurrent.isNotEmpty() && normSaved != normCurrent) return null
                return rec
            }
            val mem = matches(inMemory)
            val disk = matches(parseActiveRaceAttemptRecord(persistedRaw, nowMs))
            return when {
                mem == null -> disk
                disk == null -> mem
                mem.turn != null && disk.turn != null && mem.turn != disk.turn ->
                    if (mem.atMs >= disk.atMs) mem else disk
                else ->
                    ActiveRaceAttemptRecord(
                        scenario = scenario,
                        trainee = disk.trainee.ifEmpty { mem.trainee },
                        turn = disk.turn ?: mem.turn,
                        retriesThisRace = maxOf(mem.retriesThisRace, disk.retriesThisRace),
                        alarmClockSkipped = mem.alarmClockSkipped || disk.alarmClockSkipped,
                        runningGoalRace = mem.runningGoalRace || disk.runningGoalRace,
                        finaleSeason = mem.finaleSeason || disk.finaleSeason,
                        raceGrade = disk.raceGrade ?: mem.raceGrade,
                        atMs = maxOf(mem.atMs, disk.atMs),
                        retryingLostGoalRace = mem.retryingLostGoalRace || disk.retryingLostGoalRace,
                        resultsRetry = maxOf(mem.resultsRetry, disk.resultsRetry),
                        extraRaceIsGoal = mem.extraRaceIsGoal ?: disk.extraRaceIsGoal,
                    )
            }
        }

        /**
         * True when a Try Again dialog appears without an in-process race entry or matching
         * persisted race-attempt record: fail closed with Cancel so a restart onto an unknown
         * Try Again dialog never spends Alarm Clocks or Carats or falsely force-ends the career.
         */
        internal fun shouldFailClosedOnUncoveredTryAgain(
            hasActiveRaceContext: Boolean,
            runningGoalRace: Boolean,
        ): Boolean = !hasActiveRaceContext && !runningGoalRace

        internal fun persistActiveRaceAttempt(context: android.content.Context, record: ActiveRaceAttemptRecord): Boolean {
            val persisted = StartModule.setQueueStateValue(context, ACTIVE_RACE_ATTEMPT_STATE_KEY, encodeActiveRaceAttemptRecord(record))
            if (persisted) {
                activeRaceAttemptInMemory = record
            }
            return persisted
        }

        internal fun resetActiveRaceAttempt(context: android.content.Context) {
            activeRaceAttemptInMemory = null
            StartModule.setQueueStateValue(context, ACTIVE_RACE_ATTEMPT_STATE_KEY, "")
        }

        internal fun resetCareerRetryBudget(context: android.content.Context) {
            StartModule.setQueueStateValue(context, CAREER_RETRY_BUDGET_STATE_KEY, "")
        }

        internal fun restoreActiveRaceAttempt(
            context: android.content.Context,
            scenario: String,
            currentTrainee: String,
            nowMs: Long = System.currentTimeMillis(),
        ): ActiveRaceAttemptRecord? {
            val raw = StartModule.queueStateValue(context, ACTIVE_RACE_ATTEMPT_STATE_KEY)
            return matchingActiveRaceAttemptRecord(activeRaceAttemptInMemory, raw, scenario, currentTrainee, nowMs)
        }

        internal fun applyRestoredActiveRaceAttemptToState(
            state: RaceAttemptState,
            record: ActiveRaceAttemptRecord,
        ) {
            state.retriesThisRace = maxOf(state.retriesThisRace, record.retriesThisRace.coerceAtLeast(0))
            state.bAlarmClockPolicySkippedThisRace = state.bAlarmClockPolicySkippedThisRace || record.alarmClockSkipped
            state.bRunningGoalRace = state.bRunningGoalRace || record.runningGoalRace
            state.bRunningFinaleRace = state.bRunningFinaleRace || record.finaleSeason
            state.bRetryingLostGoalRace = state.bRetryingLostGoalRace || record.retryingLostGoalRace
            state.resultsRetry = maxOf(state.resultsRetry, record.resultsRetry)
            state.extraRaceIsGoal = state.extraRaceIsGoal ?: record.extraRaceIsGoal
            if (state.lastRaceGrade == null && record.raceGrade != null) {
                state.lastRaceGrade = record.raceGrade
            }
            state.hasActiveRaceContext = true
        }

        /**
         * Grade eligible for Alarm Clock Carat purchase policy checks: requires active race context
         * so a stale [RaceAttemptState.lastRaceGrade] retained for post-race completion logs or
         * training events never authorizes a Carat purchase on an uncovered dialog.
         */
        internal fun activeRaceGradeForAlarmClock(state: RaceAttemptState): RaceGrade? =
            if (state.hasActiveRaceContext || state.bRunningGoalRace) state.lastRaceGrade else null

        internal fun clearActiveRaceAttemptState(state: RaceAttemptState) {
            state.hasActiveRaceContext = false
            state.bRunningGoalRace = false
            state.bRunningFinaleRace = false
            state.bRetryingLostGoalRace = false
            state.resultsRetry = ResultsRetry.NONE
            state.extraRaceIsGoal = null
            state.bAlarmClockPolicySkippedThisRace = false
            state.retriesThisRace = 0
        }

        /**
         * Resets per-race attempt flags on [handleRaceEvents] entry. Always clears retry/goal/finale
         * flags and active context; preserves [RaceAttemptState.lastRaceGrade] and
         * [RaceAttemptState.lastRaceFans] only when a caller explicitly staged a pre-selected race.
         */
        internal fun resetAttemptStateForHandleRaceEvents(
            state: RaceAttemptState,
            preservePreselected: Boolean,
        ) {
            if (!preservePreselected) {
                state.lastRaceGrade = null
                state.lastRaceFans = 0
            }
            clearActiveRaceAttemptState(state)
        }

        internal fun resetStateForSpecialRace(state: RaceAttemptState, preserveRetries: Boolean = false) {
            state.lastRaceGrade = null
            state.lastRaceFans = 0
            if (!preserveRetries) {
                state.bAlarmClockPolicySkippedThisRace = false
                state.retriesThisRace = 0
                state.hasActiveRaceContext = false
            }
            state.bRunningGoalRace = false
            state.bRunningFinaleRace = false
            state.bRetryingLostGoalRace = false
            state.resultsRetry = ResultsRetry.NONE
            state.extraRaceIsGoal = null
            state.pendingRaceLine = null
        }

        /**
         * Returns the manual FINALE grade and fan count for finale races that skip Race List OCR:
         * turns 73-75 in standard/Trackblazer finales, and the Grandmasters finale race (turn 78,
         * or any finale-phase mandatory race in Grandmasters).
         */
        internal fun finaleGradeAndFans(scenario: String, isFinaleSeason: Boolean, day: Int): Pair<RaceGrade, Int>? {
            if (!isFinaleSeason) return null
            if (day in 73..75 || GrandmastersScenario.matches(scenario)) {
                val fans = if (day >= 75 || GrandmastersScenario.matches(scenario)) 30000 else 10000
                return RaceGrade.FINALE to fans
            }
            return null
        }

        /** Grade ranking for Trackblazer candidate selection (lower = preferred). */
        private val trackblazerGradePriority: Map<RaceGrade, Int> =
            mapOf(RaceGrade.G1 to 1, RaceGrade.G2 to 2, RaceGrade.G3 to 3, RaceGrade.OP to 4, RaceGrade.PRE_OP to 5)

        /**
         * Shared mapping for every lookup-derived entered-race fact. Multi-row callers must capture [tier] and [matchCount] per row at its lookup,
         * since the mutable `lastLookupTier` is overwritten. [unitMatchCount] stamps a unique match (null omits it; Trackblazer passes 1 to keep its
         * `exact/1` shape); an ambiguous set always carries the real count and never a name.
         */
        internal fun enteredRaceFromResolution(
            path: EnteredRacePath,
            turn: Int,
            tier: LookupTier,
            matchCount: Int,
            uniqueName: String?,
            unitMatchCount: Int? = null,
        ): EnteredRace =
            when {
                matchCount == 0 -> EnteredRace(turn, EnteredRaceResolution.UNRESOLVED, path)
                tier == LookupTier.FUZZY && matchCount == 1 -> EnteredRace(turn, EnteredRaceResolution.FUZZY, path, name = uniqueName, matchCount = unitMatchCount)
                tier == LookupTier.FUZZY -> EnteredRace(turn, EnteredRaceResolution.FUZZY, path, matchCount = matchCount)
                matchCount == 1 -> EnteredRace(turn, EnteredRaceResolution.EXACT, path, name = uniqueName, matchCount = unitMatchCount)
                else -> EnteredRace(turn, EnteredRaceResolution.AMBIGUOUS_SET, path, matchCount = matchCount)
            }

        /** Pure Trackblazer winner selection: Rival first, then prediction tier, then grade, then fans. */
        internal fun trackblazerWinner(candidates: List<TrackblazerCandidate>): TrackblazerCandidate? {
            if (candidates.isEmpty()) return null
            return candidates
                .sortedWith(
                    compareByDescending<TrackblazerCandidate> { it.isRival }
                        .thenByDescending { it.starTier }
                        .thenBy { trackblazerGradePriority[it.race.grade] ?: 99 }
                        .thenByDescending { it.race.fans },
                ).first()
        }

        /** Entered-race fact for the Trackblazer-selected race, using the winner's own lookup provenance; `unitMatchCount=1` keeps the `exact/1` shape. Null when no candidate was suitable. */
        internal fun selectTrackblazerRaceFact(candidates: List<TrackblazerCandidate>, turn: Int): EnteredRace? {
            val winner = trackblazerWinner(candidates) ?: return null
            return enteredRaceFromResolution(EnteredRacePath.SMART, turn, winner.lookupTier, winner.matchCount, winner.race.name, unitMatchCount = 1)
        }

        /** The name of the races table in the database. */
        private const val TABLE_RACES = "races"

        /** The alternate courses a race can be drawn on, keyed to a races row by `key`. */
        private const val TABLE_RACE_VENUES = "race_venues"

        /** The name of the race name column. */
        private const val RACES_COLUMN_NAME = "name"

        /** The name of the race grade column. */
        private const val RACES_COLUMN_GRADE = "grade"

        /** The name of the fan count column. */
        private const val RACES_COLUMN_FANS = "fans"

        /** The name of the turn number column. */
        private const val RACES_COLUMN_TURN_NUMBER = "turnNumber"

        /** The name of the formatted race name column. */
        private const val RACES_COLUMN_NAME_FORMATTED = "nameFormatted"

        /** The name of the track surface column. */
        private const val RACES_COLUMN_TRACK_SURFACE = "terrain"

        /** The name of the track distance column. */
        private const val RACES_COLUMN_TRACK_DISTANCE = "distanceType"

        /** The threshold for fuzzy string matching (0.0 to 1.0). */
        private const val SIMILARITY_THRESHOLD = 0.7

        internal const val FAN_EMERGENCY_TURN_WINDOW = 6

        /** Score multiplier for single-star races: a weak predicted placement scales the fan payout down, so one must be roughly twice as good to outrank a double-star. */
        internal const val SINGLE_STAR_SCORE_MULTIPLIER = 0.5

        /** Center-to-center offset from a row's fans icon to its prediction-star column, measured on a 1080-wide capture (fixed-size rows). Lets an icon-less row reuse star-anchored geometry. */
        internal const val FANS_ICON_TO_STAR_OFFSET_X = 424.0
        internal const val FANS_ICON_TO_STAR_OFFSET_Y = 1.5

        /** Expected X of a row's fans icon (1080-wide); the same glyph on the goal banner and fans header must be ignored. */
        internal const val FANS_ICON_ROW_COLUMN_X = 457.0
        internal const val FANS_ICON_ROW_COLUMN_TOLERANCE = 25.0

        /** Star anchors this far above the Race button's center belong to rows that are fully inside the list, name line and selection bracket included (1080-wide). */
        internal const val WHOLE_ROW_HIGHEST_ABOVE_RACE_BUTTON = 491.0
        internal const val WHOLE_ROW_LOWEST_ABOVE_RACE_BUTTON = 170.0

        /** Center-to-center offset from a selected row's bottom right bracket back to its star anchor; the bracket pulses by about 4 px. */
        internal const val SELECTION_BRACKET_TO_STAR_OFFSET_X = -140.0
        internal const val SELECTION_BRACKET_TO_STAR_OFFSET_Y = -60.0

        /** A real bracket scores 0.97 or more; the corner of an unselected row reaches 0.82 and the race header 0.81, both above the default threshold. */
        internal const val SELECTION_BRACKET_CONFIDENCE = 0.9

        private const val PLANNED_ROW_TRIES = 2
        private const val PLANNED_ROW_MAX_SWIPES = 2
        private const val PLANNED_ROW_PROOF_READS = 4
        private const val PLANNED_ROW_REREADS = 2

        /** Letter errors at which a track or surface word of a race list label still counts as read; no two track names are closer than 3. */
        private const val COURSE_WORD_MAX_ERRORS = 2

        internal fun forcesFanRace(hasFanRequirement: Boolean, deferred: Boolean): Boolean = hasFanRequirement && !deferred

        internal fun isFanEmergency(hasFanRequirement: Boolean, turnsRemaining: Int): Boolean {
            return hasFanRequirement && turnsRemaining in 0..FAN_EMERGENCY_TURN_WINDOW
        }

        /**
         * Whether an active career race requirement forces an extra race. [ignoreFanRequirement] suppresses only the fan arm for this turn
         * (Grand Concert deferring fans to a training turn); force-racing, trophy and goal-points arms still apply, else the
         * still-set [hasFanRequirement] leaks a deferred requirement back into a forced race.
         */
        internal fun requirementForcesExtraRace(
            enableForceRacing: Boolean,
            hasFanRequirement: Boolean,
            hasTrophyRequirement: Boolean,
            hasInsufficientGoalRacePtsRequirement: Boolean,
            ignoreFanRequirement: Boolean,
        ): Boolean =
            enableForceRacing ||
                (hasFanRequirement && !ignoreFanRequirement) ||
                hasTrophyRequirement ||
                hasInsufficientGoalRacePtsRequirement

        /**
         * Resolves whether a G1-only trophy requirement should enter the racing screen on a turn without G1 races:
         * proceed only if the turn is already an eligible regular or smart racing day and repeat warnings are clear.
         */
        internal fun isG1TrophyTurnEligible(
            hasG1RacesAtTurn: Boolean,
            isRegularRacingDay: Boolean,
            isSmartRacingDay: Boolean,
            raceRepeatWarningCheck: Boolean,
        ): Boolean {
            if (!hasG1RacesAtTurn && !isRegularRacingDay && !isSmartRacingDay) return false
            return !raceRepeatWarningCheck
        }

        /**
         * Whether the extra race goes through [processSmartRacing] (true) or the standard picker. A fan or goal-points requirement forces the standard picker and a
         * trophy requirement filters by grade in smart racing, both ahead of the plan. Force racing (which overrides every other racing setting) and a fan emergency
         * (the standard picker admits single-star rows and scrolls for an enterable race) also keep the old rule. Otherwise a mandatory planned race takes the
         * by-name search in every year whatever the fan-farming setting says, since the standard picker never looks for it.
         */
        internal fun usesSmartRacing(
            fanOrGoalPtsRequirement: Boolean,
            hasTrophyRequirement: Boolean,
            hasMandatoryPlannedRace: Boolean,
            fanEmergency: Boolean,
            enableRacingPlan: Boolean,
            enableFarmingFans: Boolean,
            enableForceRacing: Boolean,
            isJuniorYear: Boolean,
        ): Boolean =
            when {
                fanOrGoalPtsRequirement -> false
                hasTrophyRequirement -> !isJuniorYear
                hasMandatoryPlannedRace && !fanEmergency && !enableForceRacing -> true
                enableRacingPlan && !isJuniorYear -> enableFarmingFans && !enableForceRacing
                else -> false
            }

        /**
         * True only for a positively read [GoalCriteriaTier.G1_ONLY]; Pre-OP, G3 and an unread tier stay permissive. Inferring G1-only from two
         * failed template reads once filtered a G1-less list to zero and cancelled required racing until the goal expired.
         */
        internal fun restrictsToG1Only(tier: GoalCriteriaTier?): Boolean = tier == GoalCriteriaTier.G1_ONLY

        /** The lowest race grade that counts for a trophy goal's tier; null for an unread tier. */
        internal fun minimumGoalGrade(tier: GoalCriteriaTier?): RaceGrade? =
            when (tier) {
                GoalCriteriaTier.PRE_OP_OR_ABOVE -> RaceGrade.PRE_OP
                GoalCriteriaTier.G3_OR_ABOVE -> RaceGrade.G3
                GoalCriteriaTier.G1_ONLY -> RaceGrade.G1
                null -> null
            }

        private val GOAL_GRADE_ORDER = listOf(RaceGrade.PRE_OP, RaceGrade.OP, RaceGrade.G3, RaceGrade.G2, RaceGrade.G1)

        /** Whether a race of [grade] counts for a goal of [minimum] or above. Maiden and debut races never count. */
        internal fun countsForGoalGrade(grade: RaceGrade, minimum: RaceGrade): Boolean {
            val rank = GOAL_GRADE_ORDER.indexOf(grade)
            return rank >= 0 && rank >= GOAL_GRADE_ORDER.indexOf(minimum)
        }

        /** The races-table spellings of every grade that counts for a goal of [minimum] or above; the table stores grades as the game labels them ("Pre-OP", "OP", "G3"). */
        internal fun goalGradeDbLabels(minimum: RaceGrade): List<String> =
            RaceGrade.entries.filter { countsForGoalGrade(it, minimum) }.map { if (it == RaceGrade.PRE_OP) "Pre-OP" else it.name }

        /**
         * Parses a JSON-array or comma-separated preference setting into uppercase non-blank tokens.
         * Blank, missing, or malformed JSON values return an empty list so a bad row fails open
         * instead of rejecting every race. Non-string JSON elements (including null) are skipped
         * identically on Android AOSP org.json and JVM org.json.
         */
        internal fun parsePreferenceList(raw: String): List<String> {
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) return emptyList()
            val entries =
                if (trimmed.startsWith("[") || trimmed.startsWith("{")) {
                    try {
                        val jsonArray = JSONArray(trimmed)
                        (0 until jsonArray.length()).mapNotNull { jsonArray.opt(it) as? String }
                    } catch (_: Exception) {
                        return emptyList()
                    }
                } else {
                    trimmed.split(",")
                }
            return entries.map { it.trim().uppercase() }.filter { it.isNotEmpty() }
        }

        /**
         * Maps preferred-grade setting entries to [RaceGrade] enum names. Settings and presets store
         * "Pre-OP" with a hyphen, while [RaceGrade.PRE_OP.name] uses an underscore.
         */
        internal fun normalizePreferredGrades(grades: List<String>): List<String> =
            grades.mapNotNull { grade ->
                val upper = grade.trim().uppercase()
                when {
                    upper.isEmpty() -> null
                    upper == "PRE-OP" -> RaceGrade.PRE_OP.name
                    else -> upper
                }
            }

        /**
         * Maps preferred-distance setting entries to [TrackDistance] enum names. Settings and presets
         * store "Short", while [TrackDistance.SPRINT.name] is "SPRINT".
         */
        internal fun normalizePreferredDistances(distances: List<String>): List<String> =
            distances.mapNotNull { distance ->
                val upper = distance.trim().uppercase()
                when {
                    upper.isEmpty() -> null
                    upper == "SHORT" -> TrackDistance.SPRINT.name
                    else -> upper
                }
            }

        /** Whether [raceSurface] satisfies [surfacePreference]; blank, "Any", or unrecognized values fail open. */
        internal fun matchesPreferredSurface(surfacePreference: String, raceSurface: TrackSurface): Boolean {
            val trimmed = surfacePreference.trim()
            if (trimmed.isEmpty() || trimmed.equals("Any", ignoreCase = true)) return true
            val expected = TrackSurface.fromName(trimmed) ?: return true
            return raceSurface == expected
        }

        /** True when [surfacePreference] explicitly restricts racing to Turf or Dirt. */
        internal fun isRestrictiveSurfacePreference(surfacePreference: String): Boolean {
            val trimmed = surfacePreference.trim()
            if (trimmed.isEmpty() || trimmed.equals("Any", ignoreCase = true)) return false
            return TrackSurface.fromName(trimmed) != null
        }

        /** Parses and normalizes the stored preferred-distances setting into a set of [TrackDistance] values. */
        internal fun normalizedPreferredDistanceSet(preferredDistancesRaw: String): Set<TrackDistance> =
            normalizePreferredDistances(parsePreferenceList(preferredDistancesRaw))
                .mapNotNull { TrackDistance.fromName(it) }
                .toSet()

        /** True when [preferredDistances] narrows races to a proper subset of the 4 track distances. */
        internal fun isRestrictiveDistancePreference(preferredDistances: Set<TrackDistance>): Boolean =
            preferredDistances.isNotEmpty() && preferredDistances.size < TrackDistance.entries.size

        private fun evaluateStandardRacingPreferences(
            rowSurfaces: List<Set<TrackSurface>>,
            surfacePreference: String,
            rowMeetsGoalGrade: List<Boolean>,
            requireGoalGrade: Boolean,
            allowOffSurfaceFallback: (Set<TrackSurface>) -> Boolean,
            rowDistances: List<Set<TrackDistance>>,
            preferredDistances: Set<TrackDistance>,
            allowDistanceFallback: Boolean,
            allowForceFallback: Boolean,
        ): Pair<StandardRacingSurfaceTier, List<Int>> {
            if (rowSurfaces.isEmpty()) return StandardRacingSurfaceTier.NONE to emptyList()
            val pool =
                if (requireGoalGrade) {
                    if (rowMeetsGoalGrade.size != rowSurfaces.size) return StandardRacingSurfaceTier.NONE to emptyList()
                    rowSurfaces.indices.filter { rowMeetsGoalGrade[it] }
                } else {
                    rowSurfaces.indices.toList()
                }
            if (pool.isEmpty()) return StandardRacingSurfaceTier.NONE to emptyList()
            val restrictiveSurf = isRestrictiveSurfacePreference(surfacePreference)
            val restrictiveDist = isRestrictiveDistancePreference(preferredDistances) && rowDistances.size == rowSurfaces.size
            if (!restrictiveSurf && !restrictiveDist) return StandardRacingSurfaceTier.PREFERRED_OR_UNKNOWN to pool

            fun surfacePreferred(idx: Int): Boolean {
                if (!restrictiveSurf) return true
                val surfaces = rowSurfaces[idx]
                return surfaces.isEmpty() || surfaces.any { matchesPreferredSurface(surfacePreference, it) }
            }

            fun surfaceUsable(idx: Int): Boolean = surfacePreferred(idx) || allowOffSurfaceFallback(rowSurfaces[idx])

            fun distancePreferred(idx: Int): Boolean {
                if (!restrictiveDist) return true
                val distances = rowDistances[idx]
                return distances.isEmpty() || distances.any { it in preferredDistances }
            }

            fun distanceUsable(idx: Int): Boolean = distancePreferred(idx) || allowDistanceFallback

            val preferred = pool.filter { surfacePreferred(it) && distancePreferred(it) }
            if (preferred.isNotEmpty()) return StandardRacingSurfaceTier.PREFERRED_OR_UNKNOWN to preferred

            val surfaceFallbackOnly = pool.filter { surfaceUsable(it) && distancePreferred(it) }
            if (surfaceFallbackOnly.isNotEmpty()) return StandardRacingSurfaceTier.FALLBACK_B_PLUS to surfaceFallbackOnly

            val distanceFallbackOnly = pool.filter { surfacePreferred(it) && distanceUsable(it) }
            if (distanceFallbackOnly.isNotEmpty()) return StandardRacingSurfaceTier.FALLBACK_DISTANCE to distanceFallbackOnly

            val bothFallbacks = pool.filter { surfaceUsable(it) && distanceUsable(it) }
            if (bothFallbacks.isNotEmpty()) return StandardRacingSurfaceTier.FALLBACK_SURFACE_AND_DISTANCE to bothFallbacks

            if (allowForceFallback) return StandardRacingSurfaceTier.FORCE_FALLBACK to pool

            return StandardRacingSurfaceTier.NONE to emptyList()
        }

        /**
         * Classifies a standard-racing page against [surfacePreference] and optional [preferredDistances].
         * When [requireGoalGrade] is true, only rows matching [rowMeetsGoalGrade] qualify so a non-goal
         * preferred-surface row or an off-surface goal row with aptitude below B cannot satisfy the page.
         */
        internal fun classifyStandardRacingSurfacePage(
            rowSurfaces: List<Set<TrackSurface>>,
            surfacePreference: String,
            rowMeetsGoalGrade: List<Boolean> = emptyList(),
            requireGoalGrade: Boolean = false,
            allowOffSurfaceFallback: (Set<TrackSurface>) -> Boolean = { true },
            rowDistances: List<Set<TrackDistance>> = emptyList(),
            preferredDistances: Set<TrackDistance> = emptySet(),
            allowDistanceFallback: Boolean = true,
            allowForceFallback: Boolean = false,
        ): StandardRacingSurfaceTier =
            evaluateStandardRacingPreferences(
                rowSurfaces = rowSurfaces,
                surfacePreference = surfacePreference,
                rowMeetsGoalGrade = rowMeetsGoalGrade,
                requireGoalGrade = requireGoalGrade,
                allowOffSurfaceFallback = allowOffSurfaceFallback,
                rowDistances = rowDistances,
                preferredDistances = preferredDistances,
                allowDistanceFallback = allowDistanceFallback,
                allowForceFallback = allowForceFallback,
            ).first

        /**
         * Filters candidate row indices in standard racing against [surfacePreference] and
         * [preferredDistances] using the same goal-grade pool and tiered preference cascade as
         * [classifyStandardRacingSurfacePage]. Keeping page ranking and row selection on one joint
         * evaluator guarantees every page kept by [searchStandardRacingPagesForSurface] yields at
         * least one enterable row.
         */
        internal fun selectStandardRacingPreferenceIndices(
            rowSurfaces: List<Set<TrackSurface>>,
            surfacePreference: String,
            rowMeetsGoalGrade: List<Boolean> = emptyList(),
            requireGoalGrade: Boolean = false,
            allowOffSurfaceFallback: (Set<TrackSurface>) -> Boolean = { true },
            rowDistances: List<Set<TrackDistance>> = emptyList(),
            preferredDistances: Set<TrackDistance> = emptySet(),
            allowDistanceFallback: Boolean = true,
            allowForceFallback: Boolean = false,
        ): List<Int> =
            evaluateStandardRacingPreferences(
                rowSurfaces = rowSurfaces,
                surfacePreference = surfacePreference,
                rowMeetsGoalGrade = rowMeetsGoalGrade,
                requireGoalGrade = requireGoalGrade,
                allowOffSurfaceFallback = allowOffSurfaceFallback,
                rowDistances = rowDistances,
                preferredDistances = preferredDistances,
                allowDistanceFallback = allowDistanceFallback,
                allowForceFallback = allowForceFallback,
            ).second

        /**
         * Searches pages of the standard race list for a preferred-surface race starting at [initialPage].
         * If scrolling down finds no preferred-surface page and moves past a higher-tier fallback page
         * (such as a B+ off-surface race), scrolls back up until that best tier is restored so a usable
         * page is never abandoned for an empty or unusable page.
         */
        internal fun <T> searchStandardRacingPagesForSurface(
            initialPage: T,
            maxScrollAttempts: Int = 5,
            hasEnterableRows: (T) -> Boolean = { true },
            evaluateTier: (T) -> StandardRacingSurfaceTier,
            scrollDown: (T) -> T?,
            scrollUp: (T) -> T?,
            samePage: (T, T) -> Boolean,
        ): SurfaceSearchResult<T> {
            var currentPage = initialPage
            if (!hasEnterableRows(currentPage)) {
                return SurfaceSearchResult(currentPage, StandardRacingSurfaceTier.NONE)
            }
            var currentTier = evaluateTier(currentPage)
            if (currentTier == StandardRacingSurfaceTier.PREFERRED_OR_UNKNOWN) {
                return SurfaceSearchResult(currentPage, currentTier)
            }
            var bestTier = currentTier
            var bestStep = 0
            var scrollsDown = 0
            for (attempt in 1..maxScrollAttempts) {
                val nextPage = scrollDown(currentPage)
                if (nextPage == null || samePage(nextPage, currentPage)) break
                currentPage = nextPage
                scrollsDown++
                if (!hasEnterableRows(currentPage)) {
                    currentTier = StandardRacingSurfaceTier.NONE
                    break
                }
                currentTier = evaluateTier(currentPage)
                if (currentTier.ordinal > bestTier.ordinal) {
                    bestTier = currentTier
                    bestStep = scrollsDown
                }
                if (currentTier == StandardRacingSurfaceTier.PREFERRED_OR_UNKNOWN) {
                    return SurfaceSearchResult(currentPage, currentTier)
                }
            }
            if (bestTier.ordinal > currentTier.ordinal && scrollsDown > bestStep) {
                // Allow one extra upward swipe to absorb slight swipe-offset drift on real lists,
                // and retry a single failed or no-op upward swipe once before giving up.
                val maxUpSwipes = (scrollsDown - bestStep) + 1
                var upSwipesSucceeded = 0
                var consecutiveFailures = 0
                var lastUsableUpStep = if (currentTier != StandardRacingSurfaceTier.NONE) 0 else -1
                while (upSwipesSucceeded < maxUpSwipes && currentTier.ordinal < bestTier.ordinal) {
                    val prevPage = scrollUp(currentPage)
                    if (prevPage == null || samePage(prevPage, currentPage)) {
                        consecutiveFailures++
                        if (consecutiveFailures >= 2) break
                        continue
                    }
                    consecutiveFailures = 0
                    upSwipesSucceeded++
                    currentPage = prevPage
                    currentTier = if (hasEnterableRows(currentPage)) evaluateTier(currentPage) else StandardRacingSurfaceTier.NONE
                    if (currentTier != StandardRacingSurfaceTier.NONE) {
                        lastUsableUpStep = upSwipesSucceeded
                    }
                }
                // If upward scroll-back drifted past or away from a usable fallback page onto a
                // page with no usable row, swipe back down until a usable page is back on screen.
                // Also covers a mid-search empty-page stop where scroll-up overshot the best page
                // without hitting any usable row on the way up (lastUsableUpStep == -1).
                val recoveryBaseStep = lastUsableUpStep.coerceAtLeast(0)
                if (currentTier == StandardRacingSurfaceTier.NONE && upSwipesSucceeded > recoveryBaseStep) {
                    val maxRecoveryDownSwipes = (upSwipesSucceeded - recoveryBaseStep) + 1
                    var downSwipesSucceeded = 0
                    var downFailures = 0
                    while (downSwipesSucceeded < maxRecoveryDownSwipes && currentTier == StandardRacingSurfaceTier.NONE) {
                        val recoveredPage = scrollDown(currentPage)
                        if (recoveredPage == null || samePage(recoveredPage, currentPage)) {
                            downFailures++
                            if (downFailures >= 2) break
                            continue
                        }
                        downFailures = 0
                        downSwipesSucceeded++
                        currentPage = recoveredPage
                        currentTier = if (hasEnterableRows(currentPage)) evaluateTier(currentPage) else StandardRacingSurfaceTier.NONE
                    }
                }
            }
            return SurfaceSearchResult(currentPage, currentTier)
        }

        /**
         * Calls [onPage] with every page of the race list from [firstPage] down to the end of the list, a failed scroll (null) or [maxScrolls], and returns how many
         * pages that were. [onPage] returns from the caller itself once it has picked a race. A swipe moves the list about 180 px and a row is 230 px tall, so the
         * last of 12 rows (the fullest turns) takes up to 14 swipes.
         */
        internal inline fun <T : Any> pageThroughRaceList(
            firstPage: T,
            maxScrolls: Int = 16,
            scrollDown: (attempt: Int) -> T?,
            onPage: (page: T, scrollsDone: Int) -> Unit,
        ): Int {
            var page = firstPage
            var pagesRead = 0
            var unmovedSwipes = 0
            for (scrollsDone in 0..maxScrolls) {
                // One swipe can be lost while the accessibility service rebinds; two in a row that move nothing are the end of the list.
                if (unmovedSwipes == 2) break
                if (unmovedSwipes == 0) {
                    pagesRead++
                    onPage(page, scrollsDone)
                }
                if (scrollsDone == maxScrolls) break
                val nextPage = scrollDown(scrollsDone + 1) ?: break
                unmovedSwipes = if (nextPage == page) unmovedSwipes + 1 else 0
                page = nextPage
            }
            return pagesRead
        }

        /** The star anchor of the row whose bottom right selection bracket is at [bracket]. */
        internal fun selectedRowAnchor(bracket: Point): Point = Point(bracket.x + SELECTION_BRACKET_TO_STAR_OFFSET_X, bracket.y + SELECTION_BRACKET_TO_STAR_OFFSET_Y)

        /**
         * Taps the planned race's row only while it is fully inside the list, and returns the proof that this row ended up selected, or null after two tries.
         *
         * @param raceButtonY Center of the Race button, which sits at a fixed distance below the list.
         * @param findRow The planned row's star anchor on a fresh frame, or null when its name is not readable there.
         * @param pause Waits a moment before [findRow] is repeated.
         * @param scroll Swipes the list; false when that failed.
         * @param readSelection Star anchor and proof of the selected row on a fresh frame, or null when it does not read as the planned race.
         */
        internal inline fun <T : Any> selectPlannedRow(
            raceButtonY: Double,
            findRow: () -> Point?,
            pause: () -> Unit,
            scroll: (down: Boolean) -> Boolean,
            tap: (Point) -> Unit,
            readSelection: () -> Pair<Point, T>?,
        ): T? {
            var rereadsLeft = PLANNED_ROW_REREADS
            for (attempt in 1..PLANNED_ROW_TRIES) {
                var row: Point? = null
                var previousY: Double? = null
                var unmovedSwipes = 0
                for (swipes in 0..PLANNED_ROW_MAX_SWIPES) {
                    var found = findRow()
                    // One failed read must not swipe a visible row out of the list.
                    while (found == null && rereadsLeft > 0) {
                        rereadsLeft--
                        pause()
                        found = findRow()
                    }
                    val aboveButton = found?.let { raceButtonY - it.y }
                    val cutOffBelow = aboveButton != null && aboveButton < WHOLE_ROW_LOWEST_ABOVE_RACE_BUTTON
                    val cutOffAbove = aboveButton != null && aboveButton > WHOLE_ROW_HIGHEST_ABOVE_RACE_BUTTON
                    unmovedSwipes = if (found != null && previousY != null && abs(found.y - previousY) < 5) unmovedSwipes + 1 else 0
                    // A taller screen's list may start higher up: a row that no swipe back up moves is its first one, and its star is below the name just read.
                    val atListTop = cutOffAbove && unmovedSwipes == PLANNED_ROW_MAX_SWIPES
                    if (found != null && !cutOffBelow && (!cutOffAbove || atListTop)) {
                        row = found
                        break
                    }
                    previousY = found?.y
                    // The search came from above, so a row that no longer reads slid out at the top.
                    if (swipes == PLANNED_ROW_MAX_SWIPES || !scroll(cutOffBelow)) break
                }
                if (row == null) continue
                tap(row)
                for (read in 1..PLANNED_ROW_PROOF_READS) {
                    val (selectedRow, proof) = readSelection() ?: continue
                    // Rows are 230 px apart.
                    if (abs(selectedRow.y - row.y) < 80) return proof
                }
            }
            return null
        }

        /** Whether the fans read on a row fit one of the races its label may name. Races with equal fans are the same to this check, read or not. */
        internal fun fansNameARace(
            matches: List<RaceData>,
            observedFans: Int?,
        ): Boolean = matches.distinctBy { it.fans }.size < 2 || matches.any { it.fans == observedFans }

        /** The [rows] besides the one whose star anchor is [selected]; rows are 230 px apart. */
        internal fun rowsBesides(
            selected: Point?,
            rows: List<Point>,
        ): List<Point> = if (selected == null) rows else rows.filter { abs(it.y - selected.y) >= 80 }

        /**
         * Two captured standard-racing pages are equal only when both carry at least one anchor and
         * their anchor positions and decoded row races match. Two anchorless pages (empty anchors on
         * both sides) are treated as distinct so scroll-back recovery never mistakes an empty-to-empty
         * swipe for a stuck list and aborts before returning to a usable page.
         */
        internal fun isSameStandardRacingPage(
            aLocations: List<Point>,
            aRaces: List<List<RaceData>>,
            bLocations: List<Point>,
            bRaces: List<List<RaceData>>,
        ): Boolean = aLocations.isNotEmpty() && aLocations == bLocations && aRaces == bRaces

        /**
         * Selects fan-emergency race candidates: always requires [aptitudeMatches] (surface and distance B+),
         * prefers races matching [surfacePreference] when any exist so a Dirt trainee is not sent onto Turf
         * while a Dirt race is available, and falls back to other aptitude-qualified races only if none match.
         */
        internal fun selectFanEmergencyCandidates(
            races: List<RaceData>,
            surfacePreference: String,
            aptitudeMatches: (RaceData) -> Boolean,
        ): List<RaceData> {
            val qualified = races.filter(aptitudeMatches)
            val surfaceMatched = qualified.filter { matchesPreferredSurface(surfacePreference, it.trackSurface) }
            return surfaceMatched.ifEmpty { qualified }
        }

        /** How long a skip-locked race must show zero controls after Skip before triggering one closing restart. */
        internal const val SKIP_LOCKED_STALL_MS: Long = 30_000L

        /** Wait before running bottom-bar Photo OCR during a skip-locked no-control stretch. */
        internal const val SKIP_LOCKED_PHOTO_PROBE_DELAY_MS: Long = 15_000L

        private val PHOTO_WORD_REGEX = Regex("\\bphoto\\b", RegexOption.IGNORE_CASE)

        /** True when bottom-bar OCR during race playback contains the Photo button label. */
        internal fun isRacePhotoOverlayText(ocrText: String?): Boolean =
            !ocrText.isNullOrBlank() && PHOTO_WORD_REGEX.containsMatchIn(ocrText)

        /**
         * True when the frame shows a letterboxed cutscene: pure-black top and bottom bars
         * (covering the standard fallback tap bands around y = 23% and y = 68%) framing a non-black
         * middle picture band. Rejects pure-black transition fades and normal bright results screens.
         */
        internal fun isLetterboxedRaceScene(sampler: SparkPixelSampler, width: Int, height: Int): Boolean {
            if (width < 360 || height < 640) return false
            val xs = intArrayOf((width * 0.20).toInt(), (width * 0.35).toInt(), (width * 0.50).toInt(), (width * 0.65).toInt(), (width * 0.80).toInt())
            val topYs = intArrayOf((height * 0.18).toInt(), (height * 0.23).toInt())
            val botYs = intArrayOf((height * 0.68).toInt(), (height * 0.74).toInt())
            val midYs = intArrayOf((height * 0.44).toInt(), (height * 0.50).toInt(), (height * 0.56).toInt())

            fun maxChannel(x: Int, y: Int): Int {
                val argb = sampler.argb(x, y)
                val r = (argb ushr 16) and 0xFF
                val g = (argb ushr 8) and 0xFF
                val b = argb and 0xFF
                return maxOf(r, g, b)
            }

            var maxBarChannel = 0
            for (y in topYs) {
                for (x in xs) {
                    val v = maxChannel(x, y)
                    if (v > 18) return false
                    if (v > maxBarChannel) maxBarChannel = v
                }
            }
            for (y in botYs) {
                for (x in xs) {
                    val v = maxChannel(x, y)
                    if (v > 18) return false
                    if (v > maxBarChannel) maxBarChannel = v
                }
            }
            // Dim letterboxed post-race scenes can have middle picture pixels in the 2-15 range
            // against pure-black bars (0), so check contrast above the bar floor instead of a high
            // absolute brightness threshold while still rejecting uniform black/near-black fades.
            var contrastPoints = 0
            var maxMiddleChannel = 0
            var minMiddleChannel = 255
            for (y in midYs) {
                for (x in xs) {
                    val v = maxChannel(x, y)
                    if (v > maxMiddleChannel) maxMiddleChannel = v
                    if (v < minMiddleChannel) minMiddleChannel = v
                    if (v >= maxBarChannel + 2) contrastPoints++
                }
            }
            // Dim letterboxed scenes must also show real internal picture contrast (min..max span >= 4;
            // real stuck frames measure min=2..max=15, span=13) so a uniform dark-grey fade (e.g. v=4)
            // cannot trigger letterboxing.
            val hasMiddlePictureContrast = maxMiddleChannel >= 28 || (maxMiddleChannel - minMiddleChannel) >= 4
            return contrastPoints >= 3 && maxMiddleChannel >= maxBarChannel + 4 && hasMiddlePictureContrast
        }

        /**
         * Fallback tap coordinates during race playback when no control matches: taps the picture
         * centre (540, 960 on 1080x1920) on letterboxed scenes instead of landing on the black bars,
         * and keeps (350, 450) on all other frames.
         */
        internal fun raceFallbackTapPoint(isLetterboxed: Boolean, width: Int, height: Int): Pair<Double, Double> =
            if (isLetterboxed) (width * 0.5) to (height * 0.5) else 350.0 to 450.0

        /** True when [nextSmartRaceTurn] (absolute career turn) matches [currentTurn]. */
        internal fun isSmartRaceDay(nextSmartRaceTurn: Int?, currentTurn: Int): Boolean =
            nextSmartRaceTurn != null && nextSmartRaceTurn == currentTurn

        /** How a goal's minimum grade reads in the log: "G1" for a G1-only goal, else e.g. "G3-or-above". */
        internal fun goalGradeLabel(minimum: RaceGrade): String =
            when (minimum) {
                RaceGrade.G1 -> "G1"
                RaceGrade.PRE_OP -> "Pre-OP-or-above"
                else -> "$minimum-or-above"
            }

        /**
         * A graded goal admits single-star rows near its deadline, or when the deadline could not be read: a missed goal ends the career, while a weak
         * race of the goal's grade risks one race. The Junior G1s run only on turns 23 and 24, and a weaker trainee often draws a single star on them. A
         * scenario whose countdown is never read (Grand Concert) would otherwise admit on every turn, so only a readable countdown's miss counts as unread.
         */
        internal fun admitsSingleStarRowsForGradedGoal(
            gradedGoal: Boolean,
            goalDeadlineNear: Boolean,
            goalDeadlineTurnsRemaining: Int,
            countdownReadable: Boolean,
        ): Boolean = gradedGoal && (goalDeadlineNear || (countdownReadable && goalDeadlineTurnsRemaining == Int.MAX_VALUE))

        internal fun enterablePredictionAnchors(anchors: List<PredictionAnchor>, allowSingles: Boolean): List<PredictionAnchor> =
            anchors.filter { allowSingles || it.tier == PredictionTier.DOUBLE }

        /**
         * Merges double- and single-star matches into one row-deduplicated list sorted top to bottom. A single within [rowProximityPx] (rows are
         * ~200px tall) of an accepted match is dropped; a [starless] fans-derived point on a star's row re-anchors that row on the fans glyph
         * (the reliable name line) while keeping the star's tier.
         */
        internal fun mergePredictionAnchors(
            doubles: List<Point>,
            singles: List<Point>,
            starless: List<Point> = emptyList(),
            rowProximityPx: Int = 80,
        ): List<PredictionAnchor> {
            val merged = doubles.map { PredictionAnchor(it, PredictionTier.DOUBLE) }.toMutableList()
            for (single in singles) {
                val sameRow =
                    merged.any {
                        abs(it.location.y - single.y) < rowProximityPx && abs(it.location.x - single.x) < rowProximityPx
                    }
                if (!sameRow) {
                    merged.add(PredictionAnchor(single, PredictionTier.SINGLE))
                }
            }
            for (point in starless) {
                val sameRowIndex =
                    merged.indexOfFirst {
                        abs(it.location.y - point.y) < rowProximityPx && abs(it.location.x - point.x) < rowProximityPx
                    }
                if (sameRowIndex < 0) {
                    merged.add(PredictionAnchor(point, PredictionTier.NONE))
                } else {
                    // A star can sit off the name line (a distance-aptitude star renders below it and cross-fires the single-star template): re-anchor on the fans point, keep the star's tier.
                    merged[sameRowIndex] = PredictionAnchor(point, merged[sameRowIndex].tier)
                }
            }
            return merged.sortedBy { it.location.y }
        }

        /** Index of the best extra-race entry (highest prediction tier, then most fans), or -1 when empty. */
        internal fun indexOfBestByTierThenFans(races: List<RaceDetails>): Int {
            var bestIndex = -1
            for (i in races.indices) {
                if (bestIndex == -1 ||
                    races[i].predictionTier > races[bestIndex].predictionTier ||
                    (races[i].predictionTier == races[bestIndex].predictionTier && races[i].fans > races[bestIndex].fans)
                ) {
                    bestIndex = i
                }
            }
            return bestIndex
        }

        /** A distance token: digits (or OCR-confused uppercase O) with at least one real digit, ending in "m"; keeps stray "Om" out. */
        private val DISTANCE_METER_TOKEN = Regex("\\b[0-9O]*[0-9][0-9O]*m\\b")

        /** A four-digit race distance in meters ("2000m"); every database distance is 1000 to 3600. */
        private val FOUR_DIGIT_DISTANCE = Regex("^[1-3][0-9]{3}m$")

        /**
         * Fixes the two proven OCR confusions inside a distance token: uppercase O read for 0 ("160Om" -> "1600m"), and a stray O added after the
         * four digits ("2000Om" -> "2000m", which O-to-0 alone would turn into a five-digit distance). Venue words (Tokyo, OP, Ooi) are never
         * touched; returns the input unchanged when nothing matches and never mutates a stored DB string.
         */
        internal fun canonicalizeRaceLabelForLookup(detectedName: String): String =
            DISTANCE_METER_TOKEN.replace(detectedName) { match ->
                val zeroed = match.value.replace('O', '0')
                val deleted = match.value.replace("O", "")
                if (!FOUR_DIGIT_DISTANCE.matches(zeroed) && FOUR_DIGIT_DISTANCE.matches(deleted)) deleted else zeroed
            }

        /**
         * The races [label] may name as a planned race. A fuzzy match counts only on the track, at the distance and on the surface the label shows: a
         * misread label can score another course or another track higher than the right race. The same course on the other surface is taken from
         * [turnRaces]. A surface word that is neither clearly Turf nor clearly Dirt names nothing when the track runs both at that distance.
         */
        internal fun matchesOnLabelCourse(
            label: String,
            matches: List<RaceData>,
            tier: LookupTier,
            turnRaces: List<RaceData>,
        ): List<RaceData> {
            if (tier != LookupTier.FUZZY) return matches
            val name = canonicalizeRaceLabelForLookup(label)
            val distance = DISTANCE_METER_TOKEN.find(name) ?: return emptyList()
            val track = name.trim().substringBefore(' ').lowercase()
            val surface = closerSurface(name.substring(0, distance.range.first).trim().substringAfterLast(' '))

            fun distanceOf(race: RaceData): String? = DISTANCE_METER_TOKEN.find(race.nameFormatted)?.value

            fun trackOf(race: RaceData): String = race.nameFormatted.substringBefore(' ')
            return matches
                .filter { distanceOf(it) == distance.value && editDistance(track, trackOf(it).lowercase()) <= COURSE_WORD_MAX_ERRORS }
                .flatMap { match ->
                    if (match.trackSurface == surface) return@flatMap listOf(match)
                    val otherSurface = turnRaces.filter { it.trackSurface != match.trackSurface && trackOf(it) == trackOf(match) && distanceOf(it) == distance.value }
                    when {
                        surface == null -> if (otherSurface.isEmpty()) listOf(match) else emptyList()
                        otherSurface.distinctBy { it.nameFormatted }.size == 1 -> otherSurface
                        else -> emptyList()
                    }
                }.distinct()
        }

        /** Turf or Dirt, whichever a misread [word] is closer to; null when it is as close to both or like neither. */
        private fun closerSurface(word: String): TrackSurface? {
            val turf = editDistance(word.lowercase(), "turf")
            val dirt = editDistance(word.lowercase(), "dirt")
            return when {
                turf == dirt || minOf(turf, dirt) > COURSE_WORD_MAX_ERRORS -> null
                turf < dirt -> TrackSurface.TURF
                else -> TrackSurface.DIRT
            }
        }

        /** The venue rows (each a base race refiled under an alternate course's label and distance type) whose label is [lookupName]. */
        internal fun venueMatches(
            lookupName: String,
            turnVenueRaces: List<RaceData>,
        ): List<RaceData> = turnVenueRaces.filter { it.nameFormatted == lookupName }

        /**
         * Some turns run two races on one course (Oka Sho and Arlington Cup, the Derby and the Oaks), and the race list label is the course, so
         * the lookup returns both. Keeps the trainee's goal for the turn when exactly one candidate is it; otherwise returns [matches] unchanged.
         */
        internal fun narrowToGoalRace(
            matches: List<RaceData>,
            goalRaceNames: Collection<String>,
        ): List<RaceData> {
            if (matches.size < 2) return matches
            val goal = matches.filter { it.name in goalRaceNames }
            return if (goal.size == 1) goal else matches
        }

        /** The race names of the goal gates due on [turn]. */
        internal fun goalRaceNames(
            gates: List<GrandConcertMandatoryGate>,
            turn: Int,
        ): Set<String> = gates.filter { it.turn == turn }.flatMap { gate -> gate.options.map { it.raceName } }.toSet()

        /**
         * Grades every grade consumer treats alike: the post-race event variant, the maiden-done flag, Trackblazer race items and the default
         * shop check (G1, G2, G3), and the alarm clock. Every other grade stands alone.
         */
        private fun gradeBand(grade: RaceGrade): Int =
            when (grade) {
                RaceGrade.PRE_OP, RaceGrade.OP -> -1
                RaceGrade.G3, RaceGrade.G2 -> -2
                else -> grade.ordinal
            }

        /**
         * The grade and fans every candidate shares: a shared course label must not pick one by row order. Grades in one [gradeBand] give
         * the band's lowest grade; fans, read only for a G1, stay null when they differ.
         */
        internal fun sharedGradeAndFans(matches: List<RaceData>): Pair<RaceGrade?, Int?> {
            val grades = matches.map { it.grade }.distinct()
            val grade = if (grades.map { gradeBand(it) }.distinct().size == 1) grades.minByOrNull { it.ordinal } else null
            return grade to matches.map { it.fans }.distinct().singleOrNull()
        }

        internal data class MandatoryTappedRaceResolution(
            val matches: List<RaceData>,
            val grade: RaceGrade?,
            val fans: Int,
            val displayName: String?,
            val enteredRace: EnteredRace,
        )

        private fun narrowMandatoryTappedMatches(
            matches: List<RaceData>,
            observedFans: Int?,
        ): List<RaceData> {
            if (matches.isEmpty()) return emptyList()
            return if (observedFans != null && observedFans > 0) {
                matches.filter { it.fans == observedFans }.ifEmpty { matches }
            } else {
                matches
            }
        }

        /**
         * Resolves the grade, fan count, display name, and entered-race telemetry fact for a tapped mandatory
         * planned race from the DB rows matching the tapped row's course text and, when multiple races share
         * that course, the selected row's OCR fan count. Never trusts the plan's identity blindly: an ambiguous
         * or unreadable row fails closed to null grade and non-EXACT telemetry.
         */
        internal fun resolveMandatoryTappedRace(
            turn: Int,
            matches: List<RaceData>,
            lookupTier: LookupTier,
            observedFans: Int? = null,
        ): MandatoryTappedRaceResolution {
            val narrowed = narrowMandatoryTappedMatches(matches, observedFans)
            val (grade, fans) = sharedGradeAndFans(narrowed)
            val enteredRace =
                enteredRaceFromResolution(
                    path = EnteredRacePath.PLANNED_MANDATORY,
                    turn = turn,
                    tier = lookupTier,
                    matchCount = narrowed.size,
                    uniqueName = narrowed.singleOrNull()?.name,
                    unitMatchCount = 1,
                )
            return MandatoryTappedRaceResolution(
                matches = narrowed,
                grade = grade,
                fans = fans ?: 0,
                displayName = plainRaceNames(narrowed),
                enteredRace = enteredRace,
            )
        }

        /**
         * Resolves the grade and fan count of a tapped mandatory planned race from the DB rows matching the tapped row's
         * course text and, when multiple races share that course, the selected row's OCR fan count. Never trusts the plan's
         * grade blindly: an ambiguous shared-course row whose fans do not disambiguate differing grades fails closed to null
         * so G1-only alarm clock retries cannot spend Carats on a mis-tapped lower-grade race.
         */
        internal fun resolveMandatoryTappedRaceGradeAndFans(
            matches: List<RaceData>,
            observedFans: Int? = null,
        ): Pair<RaceGrade?, Int> {
            val narrowed = narrowMandatoryTappedMatches(matches, observedFans)
            if (narrowed.isEmpty()) return null to 0
            val (grade, fans) = sharedGradeAndFans(narrowed)
            return grade to (fans ?: 0)
        }

        /** Log text for a lookup that stayed ambiguous after [narrowToGoalRace]. */
        internal fun sharedCourseNote(
            matches: List<RaceData>,
            grade: RaceGrade?,
        ): String {
            val names = matches.joinToString(" / ") { "\"${it.name}\"" }
            return if (grade != null && matches.map { it.grade }.distinct().size > 1) {
                "[RACE] The race is one of $names (same course this turn). Their grades act alike, so grade $grade is used."
            } else if (grade != null) {
                "[RACE] The race is one of $names (same course this turn). Grade: $grade."
            } else {
                "[RACE] The race is one of $names (same course this turn) and their grades differ, so the grade stays unknown for this race."
            }
        }

        private fun groupedCount(count: Int): String = String.format(Locale.US, "%,d", count)

        private fun plainGradeLabel(grade: RaceGrade): String =
            when (grade) {
                RaceGrade.PRE_OP -> "Pre-OP"
                RaceGrade.G1, RaceGrade.G2, RaceGrade.G3, RaceGrade.OP, RaceGrade.EX -> grade.name
                else -> grade.name.lowercase().replaceFirstChar { it.uppercase() }
            }

        /** The one line a player reads for a committed race: which race and why. An unread name or grade is left out or called unread, never guessed. */
        internal fun plainRaceLine(name: String?, grade: RaceGrade?, fans: Int, reason: String): String {
            val facts = listOfNotNull(grade?.let { plainGradeLabel(it) }, if (fans > 0) "${groupedCount(fans)} fans" else null)
            return "[RACE] Racing ${name ?: "an unread race"}${if (facts.isEmpty()) "" else " (${facts.joinToString(", ")})"}: $reason."
        }

        /**
         * A future turn as "turn 56 (SENIOR YEAR LATE APRIL)". The "(Turn N)" form is how the log viewer reads the current turn,
         * and a deadline is not the current turn.
         */
        internal fun plainDeadlineLabel(turn: Int): String {
            val date = GameDate(turn)
            return if (date.bIsFinaleSeason) "turn $turn" else "turn $turn (${date.year.longName} ${date.phase} ${date.month})"
        }

        /** A fan requirement with the numbers the bot has: the target and its turn (or turns left) when known, and the current fans. */
        internal fun plainFanReason(who: String, target: Int?, turn: Int?, turnsLeft: Int?, fans: Int, unreadAtOrBelow: Int = 0): String {
            val need = target?.let { "${groupedCount(it)} fans" } ?: "more fans"
            val due =
                when {
                    turn != null -> " by ${plainDeadlineLabel(turn)}"
                    turnsLeft != null && turnsLeft >= 0 -> ", due in $turnsLeft turn(s)"
                    else -> ""
                }
            return "$who needs $need$due; ${plainFansHave(fans, unreadAtOrBelow)}"
        }

        private fun plainFansHave(fans: Int, unreadAtOrBelow: Int = 0): String =
            if (fans > unreadAtOrBelow) "you have ${groupedCount(fans)}" else "your fan count is unread"

        /**
         * The Grand Concert fan requirement as the same-turn fan check saw it: its effective target, turn and current fans, plus [laterShortfall]
         * (fans still needed, turn) when a later requirement without slack decided the race (an upper bound: a choice gate counts at its highest option). A requirement with no exact target says so instead of naming an older one. The game's
         * 1 fan sentinel before the first read counts as unread, as the fan check treats it.
         */
        internal fun plainFanSnapshotReason(snapshot: GrandConcertFanPressure.Snapshot, laterShortfall: Pair<Int, Int>? = null): String {
            val who = if (snapshot.effectiveType == GrandConcertFanPressure.RequirementType.FAN_GOAL) "the career fan goal" else "Grand Concert"
            val target = snapshot.effectiveTarget
            val turn = snapshot.effectiveTurn
            val minimum = snapshot.gateMinThreshold
            val gateTurn = snapshot.gateTurn
            return when {
                snapshot.effectiveType == GrandConcertFanPressure.RequirementType.NONE ->
                    "a fan requirement armed earlier no longer applies at your current fans; ${plainFansHave(snapshot.currentFans, 1)}"
                snapshot.effectiveExact && target != null && turn != null ->
                    plainFanReason(who, target, turn, null, snapshot.currentFans, unreadAtOrBelow = 1) +
                        (laterShortfall?.let { (deficit, turn) -> "; a later fan requirement may need up to ${groupedCount(deficit)} more fans by ${plainDeadlineLabel(turn)}" } ?: "")
                snapshot.effectiveType == GrandConcertFanPressure.RequirementType.MANDATORY_GATE && minimum != null && gateTurn != null ->
                    "Grand Concert needs at least ${groupedCount(minimum)} fans by ${plainDeadlineLabel(gateTurn)} (the exact figure is not known); ${plainFansHave(snapshot.currentFans, 1)}"
                else -> "Grand Concert's fan requirement could not be worked out, so the bot races to be safe; ${plainFansHave(snapshot.currentFans, 1)}"
            }
        }

        /** Why a race was entered when no race-specific reason applies: the active goal first, then the game's own popup, Force Racing, then the fan-farming interval. */
        internal fun plainRequirementReason(
            scenarioFanReason: String?,
            hasFanRequirement: Boolean,
            fanEmergency: Boolean,
            fanGoalTarget: Int?,
            turnsToGoal: Int?,
            fans: Int,
            hasResultPtsRequirement: Boolean,
            trophyCriteria: String?,
            popupNote: String?,
            forceRacing: Boolean,
            farmingInterval: Int?,
        ): String =
            when {
                scenarioFanReason != null && hasFanRequirement -> scenarioFanReason
                hasFanRequirement || fanEmergency -> plainFanReason("the career fan goal", fanGoalTarget, null, turnsToGoal, fans)
                hasResultPtsRequirement ->
                    "the career goal still needs Result Points${turnsToGoal?.takeIf { it >= 0 }?.let { ", due in $it turn(s)" } ?: ""}"
                trophyCriteria != null -> "the career goal needs a win ($trophyCriteria)"
                popupNote != null -> popupNote
                forceRacing -> "Force Racing is on, so the bot races whenever a race is open"
                farmingInterval != null -> "fan farming is on and this turn falls on your racing interval (every $farmingInterval turn(s))"
                else -> "your racing settings allow a race this turn"
            }

        /** The race name a lookup resolved; a lookup that stayed ambiguous names every candidate, and an empty one names none. */
        internal fun plainRaceNames(matches: List<RaceData>): String? = matches.map { it.name }.distinct().joinToString(" or ").ifEmpty { null }

        @JvmOverloads
        internal fun plainGoalRaceReason(turn: Int, scenario: String? = null): String = "it is the mandatory career goal race on ${GameDate(turn, scenario)}"

        @JvmOverloads
        internal fun plainAgendaReason(turn: Int, scenario: String? = null): String = "it is a scheduled race (from your in-game race agenda or a career goal) on ${GameDate(turn, scenario)}"

        @JvmOverloads
        internal fun plainPlannedReason(turn: Int, scenario: String? = null): String = "your racing plan lists it for ${GameDate(turn, scenario)}"

        internal fun plainSmartReason(score: String, candidates: Int): String = "smart racing scored it highest of $candidates candidate(s), with a score of $score"

        /** A goal or popup that forces the race is the reason; otherwise Trackblazer's own pick order (Rival, prediction stars, grade, fans). */
        internal fun plainTrackblazerReason(isRival: Boolean, consecutiveRaces: Int, requirement: String?): String =
            (requirement ?: if (isRival) "Trackblazer picks a Rival race first" else "Trackblazer races whenever it can and picks by Rival, then prediction stars, then grade, then fans") +
                " ($consecutiveRaces race(s) in a row so far)"

        internal const val PLAIN_MAIDEN_REASON = "your trainee has not won a maiden race yet"

        internal const val PLAIN_OPEN_RACE_REASON = "the game was already showing a race screen"

        /** "GoalRaces" buys an Alarm Clock (10 carats) only to retry a lost goal race; an unknown policy never buys. */
        internal fun alarmClockPurchaseAllowed(
            policy: String,
            grade: RaceGrade?,
            lostGoalRace: Boolean,
            disableRaceRetries: Boolean = false,
        ): Boolean =
            if (disableRaceRetries) {
                false
            } else {
                when (policy) {
                    "GoalRaces" -> lostGoalRace
                    "G1Only" -> grade == RaceGrade.G1
                    "G1AndFinale" -> grade == RaceGrade.G1 || grade == RaceGrade.FINALE
                    "Always" -> true
                    else -> false
                }
            }

        /** A lost goal race ends the career, so it may use the rest of the career's retry budget; any other race keeps the per-race cap. */
        internal fun raceRetryLimit(
            lostGoalRace: Boolean,
            retriesThisRace: Int,
            budgetLeft: Int,
            maxRetriesPerRace: Int,
        ): Int = if (lostGoalRace) retriesThisRace + budgetLeft else maxRetriesPerRace

        internal fun retryAllowed(
            lostGoalRace: Boolean,
            retriesThisRace: Int,
            budgetLeft: Int,
            maxRetriesPerRace: Int,
        ): Boolean = budgetLeft > 0 && retriesThisRace < raceRetryLimit(lostGoalRace, retriesThisRace, budgetLeft, maxRetriesPerRace)

        internal fun raceRetryText(
            freeRetryShown: Boolean,
            retryNumber: Int,
            raceLimit: Int,
            budgetLeft: Int,
            policy: String,
            grade: RaceGrade?,
            lostGoalRace: Boolean,
        ): String {
            val spends =
                if (freeRetryShown) {
                    "the daily free retry"
                } else {
                    "an Alarm Clock (if none is held, alarmClockPolicy=$policy ${if (alarmClockPurchaseAllowed(policy, grade, lostGoalRace)) "buys one" else "buys none"})"
                }
            val race = if (lostGoalRace) "the lost goal race" else "the failed race"
            return "[RACE] Retrying $race with $spends: retry $retryNumber of $raceLimit for this race, $budgetLeft left in this career's retry budget."
        }

        internal fun raceRetryDeclinedText(
            alarmClockDeclined: Boolean,
            retriesThisRace: Int,
            raceLimit: Int,
            budgetLeft: Int,
            policy: String,
        ): String {
            val reason =
                when {
                    alarmClockDeclined -> "no Alarm Clock is held and alarmClockPolicy=$policy buys none for this race"
                    budgetLeft <= 0 -> "this career's retry budget is used up"
                    retriesThisRace >= raceLimit -> "this race already used its $raceLimit ${if (raceLimit == 1) "retry" else "retries"}"
                    else -> "the scenario's retry rules do not cover this race"
                }
            return "[RACE] Not retrying the failed race: $reason. Closing the Try Again dialog."
        }

        /** Finale losses stay out: the finale win count records them (quality FINALE_LOST). */
        internal fun declinedRetryFailsGoal(runningGoalRace: Boolean, finaleSeason: Boolean): Boolean = runningGoalRace && !finaleSeason
    }

    // //////////////////////////////////////////////////////////////////////////////////////////////////
    // //////////////////////////////////////////////////////////////////////////////////////////////////
    // Debug Tests

    /** Handles the test to detect the currently displayed races on the Race List screen. */
    fun startRaceListDetectionTest() {
        MessageLog.i(TAG, "\n[TEST] Now beginning detection test on the Race List screen for the currently displayed races.")
        if (!ButtonRaceListFullStats.check(game.imageUtils)) {
            MessageLog.i(TAG, "[TEST] Bot is not on the Race List screen. Ending the test.")
            return
        }

        // Detect the current date first.
        campaign.updateDate(isOnMainScreen = false)

        val anchors = findPredictionAnchors(includeSingles = true, includeStarless = true)
        MessageLog.i(
            TAG,
            "[TEST] Found ${anchors.size} races (${anchors.count { it.tier == PredictionTier.DOUBLE }} double-star, " +
                "${anchors.count { it.tier == PredictionTier.SINGLE }} single-star, ${anchors.count { it.tier == PredictionTier.NONE }} starless).",
        )

        anchors.forEachIndexed { index, anchor ->
            val location = anchor.location
            val raceName = game.imageUtils.extractRaceName(location)
            MessageLog.i(TAG, "[TEST] Race #${index + 1} - Detected name: \"$raceName\" (${anchor.tier}).")

            // Query database for race details (may return multiple matches with different fan counts).
            val raceDataList = lookupRaceInDatabase(campaign.date.day, raceName)

            if (raceDataList.isNotEmpty()) {
                MessageLog.i(TAG, "[TEST] Race #${index + 1} - Found ${raceDataList.size} match(es):")
                raceDataList.forEach { raceData ->
                    MessageLog.i(TAG, "[TEST]     Name: ${raceData.name}")
                    MessageLog.i(TAG, "[TEST]     Grade: ${raceData.grade}")
                    MessageLog.i(TAG, "[TEST]     Fans: ${raceData.fans}")
                    MessageLog.i(TAG, "[TEST]     Formatted: ${raceData.nameFormatted}")
                }
            } else {
                MessageLog.i(TAG, "[TEST] Race #${index + 1} - No match found for turn ${campaign.date.day}")
            }
        }
    }

    // //////////////////////////////////////////////////////////////////////////////////////////////////
    // //////////////////////////////////////////////////////////////////////////////////////////////////

    /** Resets all racing requirement flags to their default state. */
    fun clearRacingRequirementFlags() {
        hasFanRequirement = false
        hasTrophyRequirement = false
        goalCriteriaTier = null
        lastGoalCriteriaShrinkFactor = null
        hasInsufficientGoalRacePtsRequirement = false
    }

    private fun hasTallGoalCounters(): Boolean = hasTallGoalCounters(CanonicalScreen.width, CanonicalScreen.height)

    private fun findTallGoalCounter(label: ComponentInterface, sourceBitmap: Bitmap): Point? =
        label.findAtScales(game.imageUtils, sourceBitmap, TALL_GOAL_COUNTER_SHRINK_FACTORS, confidence = 0.9)

    /**
     * Reads which race grades satisfy the active trophy goal from the criteria line above the goal's progress counter.
     *
     * Both the tier order and the scale list are cached from the last successful read and retried first. A goal keeps the same wording for as long as it is active, so after the first turn this
     * settles into a single template match instead of sweeping every grade at every scale.
     *
     * @param sourceBitmap The screenshot to search.
     * @param counterLocation The center of the matched progress counter, used to anchor the search band onto the criteria line above it.
     * @return The grade tier that matched, or null when the line matched none of the known ones.
     */
    private fun readGoalCriteriaTier(sourceBitmap: Bitmap, counterLocation: Point): GoalCriteriaTier? {
        // Search a band above the counter rather than the whole top half, which keeps even a full miss - every tier at every factor - roughly ten times cheaper than searching the half screen.
        val bandTop = game.imageUtils.relY(counterLocation.y, -GOAL_CRITERIA_BAND_ABOVE_COUNTER).coerceAtLeast(0)
        val bandHeight = (game.imageUtils.relY(counterLocation.y, 5) - bandTop).coerceAtLeast(1)
        val region = intArrayOf(0, bandTop, game.imageUtils.displayWidth, bandHeight)

        // Try the factor that worked last time first, but always probe the tiers in their declared order. "In G1," is much shorter than the other two lines and so the most substring-prone, and
        // promoting it on the strength of a previous goal could let it shadow a longer line on the next one.
        val orderedFactors = GOAL_CRITERIA_SHRINK_FACTORS.sortedByDescending { it == lastGoalCriteriaShrinkFactor }

        GoalCriteriaTier.entries.forEach { tier ->
            val matchedFactor = tier.label.checkAtScales(game.imageUtils, sourceBitmap = sourceBitmap, shrinkFactors = orderedFactors, region = region, confidence = 0.9)
            if (matchedFactor != null) {
                if (matchedFactor != lastGoalCriteriaShrinkFactor && matchedFactor != 1.0) {
                    MessageLog.i(TAG, "[RACE] Matched \"${tier.label.template.basename}\" at ${matchedFactor}x - the game shrank the goal line to fit its slot.")
                }
                lastGoalCriteriaShrinkFactor = matchedFactor
                return tier
            }
        }

        return null
    }

    /** The parsed racing plan, memoized; empty when enableRacingPlan is off. */
    internal val plannedRacesForTriggers: List<PlannedRace> by lazy { loadUserPlannedRaces() }

    /**
     * Retrieves the user's planned races from saved settings.
     *
     * @return A list of [PlannedRace] entries defined by the user, or an empty list if none exist.
     */
    private fun loadUserPlannedRaces(): List<PlannedRace> {
        if (!enableRacingPlan) {
            MessageLog.i(TAG, "[RACE] Racing plan is disabled, returning empty planned races list.")
            return emptyList()
        }

        return try {
            if (racingPlanJson.isEmpty() || racingPlanJson == "[]") {
                MessageLog.i(TAG, "[RACE] User-selected racing plan is empty, returning empty list.")
                return emptyList()
            }

            val jsonArray = JSONArray(racingPlanJson)
            val plannedRaces = mutableListOf<PlannedRace>()

            for (i in 0 until jsonArray.length()) {
                val raceObj = jsonArray.getJSONObject(i)
                val plannedRace =
                    PlannedRace(
                        raceName = raceObj.getString("raceName"),
                        date = raceObj.getString("date"),
                        priority = raceObj.optInt("priority", 0),
                        turnNumber = raceObj.getInt("turnNumber"),
                    )
                plannedRaces.add(plannedRace)
            }

            MessageLog.i(TAG, "[RACE] Successfully loaded ${plannedRaces.size} user-selected planned races from settings.")
            plannedRaces
        } catch (e: Exception) {
            MessageLog.e(TAG, "[ERROR] loadUserPlannedRaces:: Failed to parse user-selected racing plan JSON: ${e.message}. Returning empty list.")
            emptyList()
        }
    }

    /**
     * Loads the complete race database from saved settings, including all race metadata such as names, grades, distances, and turn numbers.
     *
     * @return Every race row, or an empty list if racing plan data is missing or invalid.
     */
    private fun loadRaceCalendar(): List<RaceData> {
        return try {
            val racingPlanDataJson = SettingsHelper.getStringSetting("racing", "racingPlanData")
            if (racingPlanDataJson.isEmpty()) {
                MessageLog.i(TAG, "[RACE] Racing plan data is empty, returning empty map.")
                return emptyList()
            }

            val jsonObject = JSONObject(racingPlanDataJson)
            val rows = ArrayList<RaceData>()

            val keys = jsonObject.keys()
            var skippedRows = 0
            while (keys.hasNext()) {
                val key = keys.next()
                // Skip only an unparseable row: its RaceData ctor throws from fromName(...)!! and the outer catch would discard the whole database.
                try {
                    val raceObj = jsonObject.getJSONObject(key)
                    val raceData =
                        RaceData(
                            name = raceObj.getString(RACES_COLUMN_NAME),
                            grade = raceObj.getString(RACES_COLUMN_GRADE),
                            trackSurface = raceObj.getString(RACES_COLUMN_TRACK_SURFACE),
                            trackDistance = raceObj.getString(RACES_COLUMN_TRACK_DISTANCE),
                            fans = raceObj.getInt(RACES_COLUMN_FANS),
                            turnNumber = raceObj.getInt(RACES_COLUMN_TURN_NUMBER),
                            nameFormatted = raceObj.getString(RACES_COLUMN_NAME_FORMATTED),
                        )
                    rows.add(raceData)
                } catch (e: Exception) {
                    skippedRows++
                    MessageLog.w(TAG, "[WARN] loadRaceData:: Skipping unparseable race row \"$key\": ${e.message}")
                }
            }
            if (skippedRows > 0) {
                MessageLog.w(TAG, "[WARN] loadRaceData:: Skipped $skippedRows unparseable race row(s); loaded ${rows.size}.")
            }

            MessageLog.i(TAG, "[RACE] Successfully loaded ${rows.size} race entries from racing plan data.")
            rows
        } catch (e: Exception) {
            MessageLog.e(TAG, "[ERROR] loadRaceData:: Failed to parse racing plan data JSON: ${e.message}. Returning empty map.")
            emptyList()
        }
    }

    /**
     * Loads the user's selected in-game race agenda.
     *
     * This function navigates through the agenda UI, finds the matching agenda, and loads it. If the agenda is not immediately visible, it will scroll the list to find it.
     */
    fun loadUserRaceAgenda() {
        // Only load the agenda once per career.
        if (!enableUserInGameRaceAgenda || hasLoadedUserRaceAgenda || campaign.date.bIsFinaleSeason) {
            return
        } else if (LabelRaceCriteriaMaiden.check(game.imageUtils)) {
            MessageLog.i(TAG, "[RACE] A maiden race needs to be won first before applying the user's race agenda.")
            return
        }

        // Navigate to the race selection screen.
        // We only proceed if the button is enabled AND we successfully click it.
        // Everything else returns from this function.
        when (racesButton.checkDisabled(game.imageUtils)) {
            true -> {
                MessageLog.i(TAG, "[RACE] Races button is disabled. Skipping loading the race agenda.")
                return
            }

            false -> {
                if (racesButton.click(game.imageUtils)) {
                    MessageLog.i(TAG, "[RACE] Clicked the Races button. Proceeding to load the race agenda...")
                } else {
                    MessageLog.w(TAG, "[WARN] loadUserRaceAgenda:: Detected the Races button but failed to click it. Skipping loading the race agenda.")
                    return
                }
            }

            null -> {
                MessageLog.w(TAG, "[WARN] loadUserRaceAgenda:: Failed to detect the Races button. Skipping loading the race agenda.")
                return
            }
        }

        game.waitForLoading()

        // Wait for any dialog (e.g. consecutive race warning) to appear before checking.
        game.wait(game.dialogWaitDelay)

        // We are forced to race, so we need to ignore this warning dialog.
        campaign.handleDialogs(args = mapOf("overrideIgnoreConsecutiveRaceWarning" to true))

        game.waitForLoading()

        MessageLog.i(TAG, "[RACE] Loading user's in-game race agenda: $effectiveAgendaName")

        // It is assumed that the user is already at the screen with the list of selectable races.
        game.wait(game.dialogWaitDelay)

        // Taps on the Agenda button.
        if (!ButtonAgenda.click(game.imageUtils)) {
            MessageLog.w(TAG, "[WARN] loadUserRaceAgenda:: Could not find the Agenda button. Backing out and skipping agenda loading.")
            ButtonBack.click(game.imageUtils)
            game.waitForLoading()
            return
        }
        game.wait(game.dialogWaitDelay)

        // Taps on the My Agenda button.
        if (!ButtonMyAgendas.click(game.imageUtils)) {
            MessageLog.w(TAG, "[WARN] loadUserRaceAgenda:: Could not find the My Agenda button. Closing and backing out.")
            ButtonClose.click(game.imageUtils)
            game.wait(0.5)
            ButtonBack.click(game.imageUtils)
            game.waitForLoading()
            return
        }
        game.wait(game.dialogWaitDelay)

        // Check if an agenda is already loaded.
        // If so, then the user must have loaded this earlier in the career so no need to select it again.
        if (!IconRaceAgendaEmpty.check(game.imageUtils)) {
            MessageLog.i(TAG, "[RACE] A race agenda is already loaded. Skipping agenda selection.")

            // Mark as loaded so we don't try again this run and close the popup.
            hasLoadedUserRaceAgenda = true
            ButtonClose.click(game.imageUtils)
            game.wait(0.5)
            ButtonClose.click(game.imageUtils)
            game.wait(0.5)

            // Now back out of the race selection screen.
            ButtonBack.click(game.imageUtils)
            game.wait(0.5)
            return
        }

        var foundAgenda = false
        var swipeCount = 0
        val maxSwipes = 10

        while (!foundAgenda && swipeCount < maxSwipes) {
            val sourceBitmap = game.imageUtils.getSourceBitmap()

            // Find all the Load List buttons on the current screen.
            val loadListButtonLocations: ArrayList<Point> = ButtonRaceAgendaLoadList.findAll(game.imageUtils, sourceBitmap = sourceBitmap)
            if (loadListButtonLocations.isEmpty()) {
                MessageLog.w(TAG, "[WARN] loadUserRaceAgenda:: No Load List buttons found on screen.")
                break
            }

            MessageLog.i(TAG, "[RACE] Found ${loadListButtonLocations.size} Load List button(s) on screen.")

            // Get the mappings of button locations to agenda header texts via OCR.
            val agendaMappings = game.imageUtils.determineAgendaHeaderMappings(sourceBitmap, loadListButtonLocations)
            agendaMappings.forEach { (location, text) ->
                MessageLog.i(TAG, "[RACE] Detected agenda at (${location.x}, ${location.y}): \"$text\"")
            }

            // Search for the target agenda.
            for ((buttonLocation, agendaText) in agendaMappings) {
                if (agendaText == effectiveAgendaName) {
                    MessageLog.i(TAG, "[RACE] ✓ Found $effectiveAgendaName. Tapping the Load List button...")

                    OwnUiForeground.waitForGame()
                    // Clicking this button triggers connection to server.
                    // Or it could result in three other states:
                    // 1. The overwrite dialog appears.
                    // 2. The scheduled_race dialog appears.
                    // 3. The my_agendas dialog closes automatically and the scheduled_races dialog remains on screen.
                    game.gestureUtils.tapCanonical(buttonLocation.x, buttonLocation.y, ButtonRaceAgendaLoadList.template.path)

                    // Timeout after 5 seconds. Shouldn't ever take near that long.
                    val timeoutMs = 5000
                    val startTime: Long = System.currentTimeMillis()
                    while (System.currentTimeMillis() - startTime < timeoutMs) {
                        val result: DialogHandlerResult =
                            campaign.handleDialogs(
                                args =
                                    mapOf(
                                        "bShouldDefer" to true,
                                        "bShouldWait" to true,
                                        "bShouldWaitForLoading" to true,
                                    ),
                            )

                        if (result is DialogHandlerResult.NoDialogDetected) {
                            continue
                        }

                        if (result !is DialogHandlerResult.Deferred) {
                            val name =
                                when (result) {
                                    is DialogHandlerResult.Handled -> result.dialog.name
                                    is DialogHandlerResult.Unhandled -> result.dialog.name
                                    else -> "Unknown"
                                }
                            throw IllegalStateException("loadUserRaceAgenda: Received non-deferred dialog result ($name). Expected deferred.")
                        }

                        when (result.dialog.name) {
                            "overwrite" -> {
                                result.dialog.ok(game.imageUtils)
                            }

                            // Pops up when we try to load agenda with races that are in the past.
                            "scheduled_race" -> {
                                result.dialog.close(game.imageUtils)
                            }

                            // We've closed all the extra dialogs after loading agenda so break from the loop.
                            "scheduled_races" -> {
                                break
                            }

                            // We might detect the dialog too quick and find this one as it is in the process of closing. Ignore this and continue the loop.
                            "my_agendas" -> {}

                            // No dialog detected. This can happen if a dialog is closing. Not a problem, just continue with loop and timeout when the time comes.
                            null -> {}

                            // Fall back to the base dialog handler if we get a dialog that we weren't expecting.
                            else -> {
                                MessageLog.e(TAG, "[ERROR] loadUserRaceAgenda:: Unknown dialog detected: ${result.dialog.name}. Falling back to base dialog handler.")
                                campaign.handleDialogs()
                            }
                        }
                    }

                    foundAgenda = true
                    break
                }

                // Check if we've reached "Agenda 8" (end of list).
                if (agendaText == "Agenda 8") {
                    MessageLog.w(TAG, "[WARN] loadUserRaceAgenda:: Reached Agenda 8 but target $effectiveAgendaName not found.")
                    break
                }
            }

            if (!foundAgenda && swipeCount < maxSwipes - 1) {
                // Swipe up to reveal more buttons.
                // Use the Close button location as a reference point for swiping.
                val closeButtonLocation = ButtonClose.find(game.imageUtils).first
                if (closeButtonLocation != null) {
                    val swipeX = closeButtonLocation.x.toFloat()
                    val swipeY = closeButtonLocation.y.toFloat()
                    MessageLog.i(TAG, "[RACE] Swiping up to reveal more agendas (attempt ${swipeCount + 1}/$maxSwipes)...")
                    OwnUiForeground.waitForGame()
                    game.gestureUtils.swipeCanonical(swipeX, swipeY - 300f, swipeX, swipeY - 400f)
                    game.wait(0.5)
                } else {
                    // If we can't find the close button for reference, try using the first Load List button.
                    if (loadListButtonLocations.isNotEmpty()) {
                        val swipeX = loadListButtonLocations[0].x.toFloat()
                        val swipeY = loadListButtonLocations[0].y.toFloat()
                        MessageLog.i(TAG, "[RACE] Swiping up using Load List button reference (attempt ${swipeCount + 1}/$maxSwipes)...")
                        OwnUiForeground.waitForGame()
                        game.gestureUtils.swipeCanonical(swipeX, swipeY - 300f, swipeX, swipeY - 400f)
                        game.wait(0.5)
                    }
                }
                swipeCount++
            } else if (!foundAgenda) {
                swipeCount++
            }
        }

        if (!foundAgenda) {
            MessageLog.w(TAG, "[WARN] loadUserRaceAgenda:: Could not find $effectiveAgendaName after $swipeCount swipe(s). Closing agenda selection.")
        }

        // Mark as loaded so we don't try again this run and close the popup.
        hasLoadedUserRaceAgenda = true
        ButtonClose.click(game.imageUtils)
        game.waitForLoading()
        ButtonClose.click(game.imageUtils)
        game.waitForLoading()
        game.wait(0.25)

        // Now back out of the race selection screen.
        ButtonBack.click(game.imageUtils)
        game.waitForLoading()
    }

    /**
     * Finds a race location from a list of prediction locations by matching the race name.
     *
     * @param predictionLocations List of double-prediction locations to search through.
     * @param targetRaceName The race name to find.
     * @param logMatch If true, log when a match is found.
     * @param sourceBitmap The frame the locations were found on; a new capture per row when null.
     * @param onLabelCourse Whether a fuzzy match must have the distance and surface the row's label shows.
     * @return The Point location if found, null otherwise.
     */
    private fun findRaceLocationByName(
        predictionLocations: ArrayList<Point>,
        targetRaceName: String,
        logMatch: Boolean = false,
        sourceBitmap: Bitmap? = null,
        onLabelCourse: Boolean = false,
    ): Point? {
        return predictionLocations.find { location ->
            val raceName = game.imageUtils.extractRaceName(location, sourceBitmap)
            val lookup = lookupRaceInDatabase(campaign.date.day, raceName)
            val raceDataList = if (onLabelCourse) matchesOnLabelCourse(raceName, lookup, lastLookupTier, racesOnTurn()) else lookup
            val match = raceDataList.any { it.name == targetRaceName }
            if (match && logMatch) {
                MessageLog.i(TAG, "[RACE] ✓ Found target race at location (${location.x}, ${location.y}).")
            }
            match
        }
    }

    /** Prediction anchors in the source, row-deduplicated and sorted top to bottom. [includeStarless] also anchors icon-less rows via their fans icon and needs full-screen coordinates (the column filter assumes an uncropped frame). */
    private fun findPredictionAnchors(
        includeSingles: Boolean,
        sourceBitmap: Bitmap? = null,
        region: IntArray? = null,
        includeStarless: Boolean = false,
    ): List<PredictionAnchor> {
        // Reuse one bitmap for all template passes so the searches see the same frame.
        val bitmap = sourceBitmap ?: game.imageUtils.getSourceBitmap()
        val doubles = IconRaceListPredictionDoubleStar.findAll(game.imageUtils, sourceBitmap = bitmap, region = region)
        val singles =
            if (includeSingles) {
                IconRaceListPredictionSingleStar.findAll(game.imageUtils, sourceBitmap = bitmap, region = region)
            } else {
                arrayListOf()
            }
        val starless =
            if (includeStarless) {
                // The fans glyph is on every race row, so it anchors icon-less rows; only hits in the row column count (the goal banner and fans header carry it too).
                IconRaceListFansIcon.findAll(game.imageUtils, sourceBitmap = bitmap)
                    .filter { abs(it.x - FANS_ICON_ROW_COLUMN_X) <= FANS_ICON_ROW_COLUMN_TOLERANCE }
                    .map { Point(it.x + FANS_ICON_TO_STAR_OFFSET_X, it.y + FANS_ICON_TO_STAR_OFFSET_Y) }
            } else {
                emptyList()
            }
        return mergePredictionAnchors(doubles, singles, starless)
    }

    /**
     * Scrolls the list of races up or down and returns the updated list of prediction anchors.
     *
     * @param scrollDown If true, scroll down; if false, scroll up.
     * @param includeSingles Whether to also detect single-star predictions after the scroll.
     * @param includeStarless Whether to also anchor icon-less rows via their fans icon.
     * @return The updated list of prediction anchors after scrolling, or null if scroll failed.
     */
    private fun scrollRaceListAndRedetectAnchors(scrollDown: Boolean = true, includeSingles: Boolean = false, includeStarless: Boolean = false): List<PredictionAnchor>? {
        val confirmButtonLocation = ButtonRace.find(game.imageUtils).first
        if (confirmButtonLocation == null) {
            MessageLog.i(TAG, "[RACE] Could not find \"Race\" button for scroll reference.")
            return null
        }

        val startX = confirmButtonLocation.x.toFloat()
        val startY = (confirmButtonLocation.y - 300).toFloat()
        val endY = (confirmButtonLocation.y - 400).toFloat()

        if (scrollDown) {
            OwnUiForeground.waitForGame()
            game.gestureUtils.swipeCanonical(startX, startY, startX, endY)
        } else {
            OwnUiForeground.waitForGame()
            game.gestureUtils.swipeCanonical(startX, endY, startX, startY)
        }
        game.wait(2.0)

        return findPredictionAnchors(includeSingles, includeStarless = includeStarless)
    }

    /**
     * Scrolls the list of races up or down and returns the updated list of prediction locations.
     *
     * @param scrollDown If true, scroll down; if false, scroll up.
     * @param includeSingles Whether to also detect single-star predictions after the scroll.
     * @return The updated list of prediction locations after scrolling, or null if scroll failed.
     */
    private fun scrollRaceListAndRedetect(scrollDown: Boolean = true, includeSingles: Boolean = false, includeStarless: Boolean = false): ArrayList<Point>? {
        return scrollRaceListAndRedetectAnchors(scrollDown, includeSingles, includeStarless)?.let { anchors -> ArrayList(anchors.map { it.location }) }
    }

    /** The worse of the trainee's surface and distance aptitude for [raceData]. */
    fun worstRaceAptitude(raceData: RaceData): Aptitude =
        minOf(campaign.trainee.checkTrackSurfaceAptitude(raceData.trackSurface), campaign.trainee.checkTrackDistanceAptitude(raceData.trackDistance))

    /**
     * Checks if the racer's aptitudes match the race requirements (both terrain and distance must be B or greater).
     *
     * @param raceData The race data to check aptitudes against.
     * @return True if both track surface and distance aptitudes are B or greater; false otherwise.
     */
    private fun checkRaceAptitudeMatch(raceData: RaceData): Boolean {
        val trackSurfaceAptitude: Aptitude = campaign.trainee.checkTrackSurfaceAptitude(raceData.trackSurface)
        val trackDistanceAptitude: Aptitude = campaign.trainee.checkTrackDistanceAptitude(raceData.trackDistance)

        val trackSurfaceMatch: Boolean = trackSurfaceAptitude >= Aptitude.B
        val trackDistanceMatch: Boolean = trackDistanceAptitude >= Aptitude.B

        return trackSurfaceMatch && trackDistanceMatch
    }

    /**
     * Finds the mandatory planned race for the current turn number if mandatory mode is enabled.
     *
     * @return A Pair containing the PlannedRace and RaceData for the mandatory extra race if found, null otherwise.
     */
    private fun findMandatoryExtraRaceForCurrentTurn(): Pair<PlannedRace?, RaceData?> {
        if (!enableRacingPlan || !enableMandatoryRacingPlan) {
            Log.d(TAG, "[DEBUG] findMandatoryExtraRaceForCurrentTurn:: Mandatory racing plan is not enabled so skipping the search for a mandatory extra race.")
            return Pair(null, null)
        }

        val currentTurnNumber = campaign.date.day

        // Find planned race matching current turn number.
        val matchingPlannedRace = userPlannedRaces.find { it.turnNumber == currentTurnNumber }
        if (matchingPlannedRace == null) {
            Log.d(TAG, "[DEBUG] findMandatoryExtraRaceForCurrentTurn:: No mandatory extra race found for current turn number $currentTurnNumber.")
            return Pair(null, null)
        }

        // Look up race data from raceData map.
        val raceData = this.raceData[matchingPlannedRace.raceName]
        if (raceData == null) {
            MessageLog.e(TAG, "[ERROR] findMandatoryExtraRaceForCurrentTurn:: Planned race \"${matchingPlannedRace.raceName}\" not found in race data.")
            return Pair(null, null)
        }

        return Pair(matchingPlannedRace, raceData)
    }

    /** Whether the plan is in mandatory mode with a race scheduled this turn, so a rest or mood-recovery turn never consumes it. */
    fun hasMandatoryPlannedRaceToday(): Boolean = findMandatoryExtraRaceForCurrentTurn().first != null

    /**
     * Checks if there are fan or trophy requirements that need to be satisfied.
     *
     * @param sourceBitmap Optional source bitmap to use for detection.
     */
    fun checkRacingRequirements(sourceBitmap: Bitmap? = null) {
        // Skip racing requirements checks during Summer unless skipSummerTrainingForAgenda is enabled.
        if (campaign.date.isSummer() && !(skipSummerTrainingForAgenda && enableUserInGameRaceAgenda)) {
            if (hasFanRequirement || hasTrophyRequirement) {
                MessageLog.i(TAG, "[RACE] It is currently Summer. Skipping racing requirements checks and clearing flags.")
                clearRacingRequirementFlags()
            }
            return
        }

        // Check for fan requirement on the main screen.
        val sourceBitmapToUse = sourceBitmap ?: game.imageUtils.getSourceBitmap()
        val tallGoalCounters = hasTallGoalCounters()
        val needsFanRequirement =
            if (tallGoalCounters) {
                findTallGoalCounter(LabelRaceCriteriaFans, sourceBitmapToUse) != null
            } else {
                LabelRaceCriteriaFans.check(game.imageUtils, sourceBitmap = sourceBitmapToUse, confidence = 0.9)
            }
        if (needsFanRequirement) {
            hasFanRequirement = true
            MessageLog.i(TAG, "[RACE] Fan requirement criteria detected on main screen. Forcing racing to fulfill requirement.")
        } else {
            // Clear the flag if requirement is no longer present.
            if (hasFanRequirement) {
                MessageLog.i(TAG, "[RACE] Fan requirement no longer detected on main screen. Clearing flag.")
                hasFanRequirement = false
            }

            // Check for trophy requirement on the main screen. The counter doubles as the anchor for the criteria line sitting directly above it.
            val trophyCounterLocation =
                if (tallGoalCounters) {
                    findTallGoalCounter(LabelRaceCriteriaTrophies, sourceBitmapToUse)
                } else {
                    LabelRaceCriteriaTrophies.findImageWithBitmap(game.imageUtils, sourceBitmap = sourceBitmapToUse, confidence = 0.9)
                }
            if (trophyCounterLocation != null) {
                hasTrophyRequirement = true

                // Read which grades satisfy the goal positively, one explicit tier or unknown - never G1-only inferred from two failed reads.
                goalCriteriaTier = readGoalCriteriaTier(sourceBitmapToUse, trophyCounterLocation)
                when (val tier = goalCriteriaTier) {
                    // Which grades qualify is genuinely unknown, so race every turn rather than sit out. Skipping turns is what loses a career when the goal actually accepts lesser grades.
                    null -> MessageLog.w(TAG, "[WARN] checkRacingRequirements:: Trophy requirement detected but its criteria line matched none of the known grades. Racing every turn to be safe.")
                    else -> {
                        val label = minimumGoalGrade(tier)?.let { goalGradeLabel(it) }
                        MessageLog.i(TAG, "[RACE] Trophy requirement with ${tier.description} detected. Only $label races will fulfill the requirement.")
                    }
                }
            } else {
                // Clear the flags if requirement is no longer present.
                if (hasTrophyRequirement) {
                    MessageLog.i(TAG, "[RACE] Trophy requirement no longer detected on main screen. Clearing flags.")
                    // Clear trophy and criteria flags together since they are related.
                    hasTrophyRequirement = false
                    goalCriteriaTier = null
                    lastGoalCriteriaShrinkFactor = null
                }
            }
        }

        // Grand Concert derives its fan requirement from committed route facts, authoritative per turn: the race_criteria_fans template is dead there, so a miss must not veto it
        // and a met scope must clear it. Placed after the Summer early-return so a Summer turn never re-arms it.
        val scenarioFanRequirement = campaign.currentFanRequirementFromScenarioFacts()
        hasFanRequirement = GrandConcertFanRequirement.resolveHasFanRequirement(hasFanRequirement, scenarioFanRequirement)
        logScenarioFanRequirement(scenarioFanRequirement)
    }

    /** Logs one [GC_FAN_REQ] provenance line per refresh when the scenario supplied a facts signal; silent otherwise. */
    private fun logScenarioFanRequirement(result: GrandConcertFanRequirement.Result) {
        val fans = campaign.trainee.fans
        val turn = campaign.date.day
        when (result) {
            is GrandConcertFanRequirement.Result.Active ->
                MessageLog.i(
                    TAG,
                    "[GRAND_CONCERT] [GC_FAN_REQ] active=true source=GC_FACTS match=${result.match} type=${result.type} " +
                        "target=${result.targetFans} turn=${result.requirementTurn} fans=$fans deficit=${result.deficit} " +
                        "goalUnmet=${result.goalUnmet} gateUnmet=${result.gateUnmet}",
                )
            is GrandConcertFanRequirement.Result.Inactive ->
                MessageLog.i(
                    TAG,
                    "[GRAND_CONCERT] [GC_FAN_REQ] active=false source=GC_FACTS match=${result.match} " +
                        "reason=${result.reason} turn=$turn fans=$fans",
                )
            is GrandConcertFanRequirement.Result.Unknown ->
                if (result.reason != GrandConcertFanRequirement.REASON_NO_SCENARIO_FACTS) {
                    MessageLog.i(
                        TAG,
                        "[GRAND_CONCERT] [GC_FAN_REQ] active=$hasFanRequirement source=GC_FACTS match=UNKNOWN " +
                            "reason=${result.reason} turn=$turn fans=$fans",
                    )
                }
        }
    }

    /**
     * Reads the goal countdown and caches its proximity while the energy-label OCR anchor is visible on the main screen; the race list, where
     * selectMaidenRace and the G1-goal admission need it, has no anchor.
     *
     * @return The turns remaining before the next goal, or -1 when unread.
     */
    private fun refreshGoalDeadline(): Int {
        val turnsRemaining = game.imageUtils.determineTurnsRemainingBeforeNextGoal()
        StatusBoard.goal(campaign.date.day, turnsRemaining)
        bGoalDeadlineNear = turnsRemaining in 0..FAN_EMERGENCY_TURN_WINDOW
        goalDeadlineTurnsRemaining = if (turnsRemaining >= 0) turnsRemaining else Int.MAX_VALUE
        return turnsRemaining
    }

    /**
     * Determines if the extra racing process should be started now or later.
     *
     * @return True if the current date is okay to start the extra racing process and false otherwise.
     */
    fun checkEligibilityToStartExtraRacingProcess(ignoreFanRequirement: Boolean = false): Boolean {
        MessageLog.i(TAG, "\n[RACE] Now determining eligibility to start the extra racing process...")
        val turnsRemaining = refreshGoalDeadline()
        MessageLog.i(TAG, "[RACE] Current remaining number of days before the next mandatory race: $turnsRemaining.")

        // Fan emergency: re-detect the "fans to go" banner on a FRESH screenshot (the cached hasFanRequirement comes from a parallel thread and has missed it mid-transition).
        // Not gated on enableFarmingFans: an unmet fan goal force-ends the career. The primary signal is goal-text OCR since the race_criteria_* templates are dead;
        // both template arms stay as fast paths. Match "fans" (plural): "Japan Cup" goals contain "fan". OCR runs at most once per turn, near a deadline.
        val goalTextNearDeadline: String =
            if (bGoalDeadlineNear && !campaign.date.isSummer()) game.imageUtils.getGoalText() else ""
        if (bGoalDeadlineNear && goalTextNearDeadline.isNotEmpty()) {
            MessageLog.i(TAG, "[RACE] Goal deadline near ($turnsRemaining turn(s) left). Goal text: \"$goalTextNearDeadline\"")
        }
        // Stand down once the parsed goal count is met by the tracked fan count; if either is unavailable, err toward racing.
        val goalFanTarget: Int? =
            Regex("([0-9][0-9,]*)\\s*fans", RegexOption.IGNORE_CASE)
                .find(goalTextNearDeadline)?.groupValues?.get(1)?.replace(",", "")?.toIntOrNull()
        goalFanTargetRead = goalFanTarget
        val bFanGoalAlreadyMet: Boolean =
            goalFanTarget != null && campaign.trainee.fans > 0 && campaign.trainee.fans >= goalFanTarget
        if (bFanGoalAlreadyMet) {
            MessageLog.i(TAG, "[RACE] Fan goal already met (${campaign.trainee.fans}/$goalFanTarget). Fan emergency stands down.")
        }
        // Fan ENTRY-criteria goals show the shortfall on the criteria line ("Criteria: 1,223 fan(s) to go") while the title never says "fans", so the title arm
        // is blind to them. Read that line near a deadline; it only shows a number while the criteria is unmet.
        val criteriaFanShortfall: Int? =
            if (bGoalDeadlineNear &&
                !campaign.date.isSummer() &&
                !goalTextNearDeadline.contains("fans", ignoreCase = true)
            ) {
                game.imageUtils.getGoalCriteriaFanShortfall()
            } else {
                null
            }
        // A parsed 0 means the criteria just flipped to met (or a stray zero) - never arm on it.
        val criteriaFanShortfallUnmet = (criteriaFanShortfall ?: 0) > 0
        if (criteriaFanShortfallUnmet) {
            MessageLog.i(TAG, "[RACE] Goal entry criteria unmet: $criteriaFanShortfall fan(s) to go with $turnsRemaining turn(s) left.")
        }
        val fanGoalUnmet =
            bGoalDeadlineNear &&
                !campaign.date.isSummer() &&
                !bFanGoalAlreadyMet &&
                (
                    hasFanRequirement ||
                        goalTextNearDeadline.contains("fans", ignoreCase = true) ||
                        criteriaFanShortfallUnmet ||
                        if (hasTallGoalCounters()) {
                            findTallGoalCounter(LabelRaceCriteriaFans, game.imageUtils.getSourceBitmap()) != null
                        } else {
                            LabelRaceCriteriaFans.check(game.imageUtils, confidence = 0.9)
                        }
                )
        bFanEmergencyActive = isFanEmergency(fanGoalUnmet, turnsRemaining)
        if (bFanEmergencyActive) {
            MessageLog.i(TAG, "[RACE] Fan emergency: unmet fan goal due in $turnsRemaining turn(s). Forcing racing; single-star prediction races are acceptable entries.")
        }

        // Don't bother looking for races on Junior Year Early July (Turn 13) since they only start showing up on Turn 14.
        if (campaign.date.day == 13) {
            MessageLog.i(TAG, "[RACE] Junior Year Early July (Turn 13) detected. No races available until Turn 14. Skipping extra race check.")
            return false
        }

        // If the user wants to limit extra races to ONLY those scheduled in their in-game racing agenda.
        if (enableUserInGameRaceAgenda && limitRacesToInGameAgenda) {
            MessageLog.i(TAG, "[RACE] Skipping extra race check due to 'Limit Extra Races to Agenda' setting in favor of those scheduled by the user's in-game racing agenda.")
            return false
        }

        // For Trackblazer, we want to race as often as possible so we bypass most checks,
        // but Finals, Summer and a locked Races button are hard game restrictions that even
        // a proactive Result-Pts requirement cannot bypass.
        if (game.scenario == "Trackblazer") {
            MessageLog.i(TAG, "[RACE] Trackblazer scenario detected. Bypassing smart racing and interval checks.")

            // Still check for finals and summer as they are hard restrictions.
            if (campaign.checkFinals()) {
                MessageLog.i(TAG, "[RACE] It is UMA Finals right now so there will be no extra races. Stopping extra race check.")
                return false
            } else if (campaign.date.isSummer() && !(skipSummerTrainingForAgenda && enableUserInGameRaceAgenda)) {
                MessageLog.i(TAG, "[RACE] It is currently Summer right now. Stopping extra race check.")
                return false
            } else if (racesButton.checkDisabled(game.imageUtils) == true) {
                MessageLog.i(TAG, "[RACE] Extra Races button is currently locked. Stopping extra race check.")
                return false
            }

            if (!enableForceRacing && raceRepeatWarningCheck) {
                return false
            }

            // Result-Points emergency (Trackblazer): the game pops the "insufficient Result Pts" dialog only one turn before the deadline, too late for a weak-prediction
            // trainee. Raise the requirement proactively near an unmet deadline so single-star races become enterable (the admission site restricts them to
            // good-aptitude races); arm only after hard restrictions and repeat-warning guards clear so a blocked turn never latches a stale requirement.
            if (bGoalDeadlineNear &&
                !campaign.date.isSummer() &&
                !hasInsufficientGoalRacePtsRequirement &&
                goalTextNearDeadline.contains("Result Pt", ignoreCase = true) &&
                !goalTextNearDeadline.contains("Achieved", ignoreCase = true) &&
                !goalTextNearDeadline.contains("MAX", ignoreCase = true)
            ) {
                hasInsufficientGoalRacePtsRequirement = true
                MessageLog.i(
                    TAG,
                    "[RACE] Result-Pts goal unmet near deadline ($turnsRemaining turn(s) left): \"$goalTextNearDeadline\". Proactively allowing good-aptitude single-star races to bank points.",
                )
            }

            return true
        }

        // Fan emergency (non-Trackblazer): force racing this turn regardless of the interval/smart cadence, so single-star-only early pools still clear the Junior 3000-fan checkpoint.
        if (bFanEmergencyActive) {
            MessageLog.i(TAG, "[RACE] Fan emergency active. Forcing eligibility to race this turn.")
            return enableForceRacing || !raceRepeatWarningCheck
        }

        // If force racing or a career race requirement is active (excluding a deferred fan arm),
        // evaluate each requirement arm before smart racing and interval checks.
        if (requirementForcesExtraRace(enableForceRacing, hasFanRequirement, hasTrophyRequirement, hasInsufficientGoalRacePtsRequirement, ignoreFanRequirement)) {
            if (enableForceRacing) {
                Log.d(TAG, "[DEBUG] checkEligibilityToStartExtraRacingProcess:: Force racing is active so eligibility will be true.")
                return true
            }
            if (hasFanRequirement && !ignoreFanRequirement) {
                MessageLog.i(TAG, "[RACE] Fan requirement detected. Bypassing smart racing logic to fulfill requirement.")
                return !raceRepeatWarningCheck
            }
            if (hasTrophyRequirement) {
                if (!hasG1OnlyRequirement) {
                    // Pre-OP, G3, or an unread tier: no G1 availability gate. The race list filters a read tier to its grade, and an unread tier stays here rather than falling into the
                    // G1-only branch.
                    MessageLog.i(TAG, "[RACE] Trophy requirement with $goalCriteriaDescription detected. Proceeding to racing screen.")
                    return !raceRepeatWarningCheck
                }

                // Positively read G1-only: check if G1 races exist at current turn before proceeding.
                // If no G1 races are available, it will still allow regular racing if it's a regular race day or smart racing day.
                val hasG1Races = hasGoalGradeRacesAtTurn(campaign.date.day, RaceGrade.G1)
                val isRegularRacingDay = !hasG1Races && enableFarmingFans && !enableRacingPlan && (turnsRemaining % daysToRunExtraRaces == 0)
                val isSmartRacingDay = !hasG1Races && enableRacingPlan && enableFarmingFans && isSmartRaceDay(nextSmartRaceDay, campaign.date.day)
                if (hasG1Races) {
                    MessageLog.i(TAG, "[RACE] Trophy requirement detected. G1 races available at turn ${campaign.date.day}. Proceeding to racing screen.")
                } else if (isRegularRacingDay || isSmartRacingDay) {
                    MessageLog.i(TAG, "[RACE] Trophy requirement detected but no G1 races at turn ${campaign.date.day}. Allowing regular racing on eligible day.")
                } else {
                    MessageLog.i(TAG, "[RACE] Trophy requirement detected but no G1 races available at turn ${campaign.date.day} and not a regular/smart racing day. Skipping racing.")
                }

                return isG1TrophyTurnEligible(hasG1Races, isRegularRacingDay, isSmartRacingDay, raceRepeatWarningCheck)
            }
            Log.d(TAG, "[DEBUG] checkEligibilityToStartExtraRacingProcess:: Goal-points requirement is active.")
            return !raceRepeatWarningCheck
        }

        // Check for mandatory racing plan mode (before opportunity cost analysis and while still on the main screen).
        if (enableRacingPlan && enableMandatoryRacingPlan) {
            val currentTurnNumber = campaign.date.day

            // Find planned race matching current turn number.
            val matchingPlannedRace = userPlannedRaces.find { it.turnNumber == currentTurnNumber }

            if (matchingPlannedRace != null) {
                MessageLog.i(TAG, "[RACE] Found planned race \"${matchingPlannedRace.raceName}\" for turn $currentTurnNumber and mandatory mode for extra races is enabled.")
                return !raceRepeatWarningCheck
            } else {
                MessageLog.i(TAG, "[RACE] No planned race matches current turn $currentTurnNumber and mandatory mode for extra races is enabled. Continuing with normal eligibility checks.")
            }
        } else if (enableRacingPlan && enableFarmingFans) {
            // Log eligible planned races if any exist (informational).
            if (campaign.date.year != DateYear.JUNIOR && userPlannedRaces.isNotEmpty()) {
                val currentTurnNumber = campaign.date.day

                // Check each planned race for eligibility within the look-ahead window.
                val eligiblePlannedRaces =
                    userPlannedRaces.filter { plannedRace ->
                        val raceDetails = raceData[plannedRace.raceName]
                        if (raceDetails == null) {
                            MessageLog.e(TAG, "[ERROR] checkEligibilityToStartExtraRacingProcess::: Planned race \"${plannedRace.raceName}\" not found in race data.")
                            false
                        } else {
                            val turnDistance = raceDetails.turnNumber - currentTurnNumber

                            // Check if race is within look-ahead window.
                            if (turnDistance !in 0..lookAheadDays) {
                                if (turnDistance > lookAheadDays) {
                                    if (game.debugMode) {
                                        MessageLog.d(
                                            TAG,
                                            "[DEBUG] checkEligibilityToStartExtraRacingProcess:: Planned race \"${plannedRace.raceName}\" is too far ahead of the look-ahead window (distance $turnDistance > lookAheadDays $lookAheadDays).",
                                        )
                                    } else {
                                        Log.d(
                                            TAG,
                                            "[DEBUG] checkEligibilityToStartExtraRacingProcess:: Planned race \"${plannedRace.raceName}\" is too far ahead of the look-ahead window (distance $turnDistance > lookAheadDays $lookAheadDays).",
                                        )
                                    }
                                }
                                false
                            } else {
                                true
                            }
                        }
                    }

                if (eligiblePlannedRaces.isEmpty()) {
                    MessageLog.i(TAG, "[RACE] No user-selected races are eligible at turn $currentTurnNumber. Continuing with other checks.")
                } else {
                    MessageLog.i(TAG, "[RACE] Found ${eligiblePlannedRaces.size} eligible user-selected races: ${eligiblePlannedRaces.map { it.raceName }}.")
                }
            }
            // Smart racing: Check turn-based eligibility before screen checks.
            // Only run opportunity cost analysis with smartRacingCheckInterval.
            val isCheckInterval = campaign.date.day % smartRacingCheckInterval == 0

            if (isCheckInterval) {
                MessageLog.i(TAG, "[RACE] Running opportunity cost analysis at turn ${campaign.date.day} (smartRacingCheckInterval: every $smartRacingCheckInterval turns)...")

                // Check if there are any races available at the current turn.
                val currentTurnRaces = queryRacesFromDatabase(campaign.date.day, 0)
                if (currentTurnRaces.isEmpty()) {
                    MessageLog.i(TAG, "[RACE] No races available at turn ${campaign.date.day}.")
                    return false
                }

                MessageLog.i(TAG, "[RACE] Found ${currentTurnRaces.size} race(s) at the current turn ${campaign.date.day}.")

                // Query upcoming races in the look-ahead window for opportunity cost analysis.
                val upcomingRaces = queryRacesFromDatabase(campaign.date.day + 1, lookAheadDays)
                MessageLog.i(TAG, "[RACE] Found ${upcomingRaces.size} upcoming races in look-ahead window.")

                // Apply filters to both current and upcoming races.
                val filteredCurrentRaces = filterRacesByCriteria(currentTurnRaces)
                val filteredUpcomingRaces = filterRacesByCriteria(upcomingRaces)

                MessageLog.i(TAG, "[RACE] After filtering: ${filteredCurrentRaces.size} current races, ${filteredUpcomingRaces.size} upcoming races.")

                // If no filtered current races exist, we shouldn't race.
                if (filteredCurrentRaces.isEmpty()) {
                    MessageLog.i(TAG, "[RACE] No current races match the filter criteria. Skipping racing.")
                    return false
                }

                // If there are no upcoming races to compare against, race now if we have acceptable races.
                if (filteredUpcomingRaces.isEmpty()) {
                    MessageLog.i(TAG, "[RACE] No upcoming races to compare against. Racing now with available races.")
                    nextSmartRaceDay = campaign.date.day
                } else {
                    // Use opportunity cost logic to determine if we should race now or wait.
                    val shouldRace = evaluateOpportunityCost(filteredCurrentRaces, lookAheadDays)
                    if (!shouldRace) {
                        MessageLog.i(TAG, "[RACE] No suitable races at turn ${campaign.date.day} based on opportunity cost analysis.")
                        return false
                    }

                    // Opportunity cost analysis determined we should race now, so set the optimal race day to the current turn.
                    nextSmartRaceDay = campaign.date.day
                }

                MessageLog.i(TAG, "[RACE] Opportunity cost analysis completed, proceeding with screen checks...")
            } else {
                MessageLog.i(TAG, "[RACE] Skipping opportunity cost analysis (turn ${campaign.date.day} does not match smartRacingCheckInterval). Using cached optimal race day.")
            }

            // Check if current turn matches the optimal race turn or falls on the interval.
            val isOptimalDay = isSmartRaceDay(nextSmartRaceDay, campaign.date.day)
            val isIntervalDay = !enableRacingPlan && (turnsRemaining % daysToRunExtraRaces == 0)

            if (isOptimalDay) {
                MessageLog.i(TAG, "[RACE] Current turn (${campaign.date.day}) matches optimal race turn.")
                return !raceRepeatWarningCheck
            } else if (isIntervalDay) {
                MessageLog.i(TAG, "[RACE] Current day ($turnsRemaining) falls on racing interval ($daysToRunExtraRaces).")
                return !raceRepeatWarningCheck
            } else {
                if (enableRacingPlan) {
                    MessageLog.i(TAG, "[RACE] Current turn (${campaign.date.day}) is not optimal (next: $nextSmartRaceDay).")
                } else {
                    MessageLog.i(TAG, "[RACE] Current turn (${campaign.date.day}) is not optimal (next: $nextSmartRaceDay, interval: $daysToRunExtraRaces).")
                }
                return false
            }
        }

        // Conditionally start the standard racing process.
        // This fallback only applies when Racing Plan is disabled, so use interval-based logic.
        val eligibleForStandardRacing = enableFarmingFans && !enableRacingPlan && (turnsRemaining % daysToRunExtraRaces == 0) && !raceRepeatWarningCheck
        if (!eligibleForStandardRacing) {
            // Name the gate that closed: a silent return here once hid a career-killing config (mandatory plan with no Junior/Classic entries and fan farming off).
            val reason =
                when {
                    enableRacingPlan && enableMandatoryRacingPlan ->
                        "racing plan is mandatory and has no entry for this turn (voluntary racing only happens on planned turns; add plan entries or enable fan farming emergencies to race more)"
                    enableRacingPlan && !enableFarmingFans ->
                        "racing plan is non-mandatory but fan farming is disabled (smart racing requires both)"
                    !enableFarmingFans ->
                        "fan farming is disabled"
                    raceRepeatWarningCheck ->
                        "consecutive race warning is active"
                    else ->
                        "turn $turnsRemaining is not on the racing interval (every $daysToRunExtraRaces turns)"
                }
            MessageLog.i(TAG, "[RACE] Extra racing skipped this turn: $reason.")
        }
        return eligibleForStandardRacing
    }

    /**
     * Updates the running style aptitudes from the race screen.
     *
     * @return True if aptitudes were successfully updated; false otherwise.
     */
    internal fun updateRaceScreenRunningStyleAptitudes(): Boolean {
        val bitmap = game.imageUtils.getSourceBitmap()
        val bbox =
            BoundingBox(
                x = game.imageUtils.relX(0.0, 125),
                y = game.imageUtils.relY(0.0, 1140),
                w = game.imageUtils.relWidth(825),
                h = game.imageUtils.relHeight(45),
            )
        var text: String =
            game.imageUtils.performOCROnRegion(
                bitmap,
                bbox.x,
                bbox.y,
                bbox.w,
                bbox.h,
                useThreshold = false,
                useGrayscale = false,
                debugName = "updateRaceScreenRunningStyleAptitudes",
            )
        if (text == "") {
            MessageLog.w(TAG, "[WARN] updateRaceScreenRunningStyleAptitudes:: performOCROnRegion did not detect any text.")
            return false
        }
        text = text.replace("[^A-Za-z]".toRegex(), "").lowercase()
        val substrings = listOf("end", "late", "pace", "front")
        val parts = text.split(*substrings.toTypedArray()).filter { it.isNotBlank() }
        if (parts.size != 4) {
            MessageLog.w(TAG, "[WARN] updateRaceScreenRunningStyleAptitudes:: performOCROnRegion returned a malformed string: $text")
            return false
        }
        val styleMap: Map<String, String> = substrings.zip(parts).toMap()
        for ((styleString, aptitudeString) in styleMap) {
            val style: RunningStyle? = RunningStyle.fromShortName(styleString)
            if (style == null) {
                MessageLog.w(TAG, "[WARN] updateRaceScreenRunningStyleAptitudes:: performOCROnRegion returned invalid running style: $styleString")
                return false
            }
            val aptitude: Aptitude? = Aptitude.fromName(aptitudeString)
            if (aptitude == null) {
                MessageLog.w(TAG, "[WARN] updateRaceScreenRunningStyleAptitudes:: performOCROnRegion returned invalid aptitude for running style: $style -> $aptitudeString")
                return false
            }
            campaign.trainee.setRunningStyleAptitude(style, aptitude)
        }

        MessageLog.i(TAG, "[RACE] Updated running style aptitudes: ${campaign.trainee.runningStyleAptitudes}")
        return true
    }

    /**
     * Handles race strategy override for Junior Year races.
     *
     * During Junior Year: Applies the user-selected strategy and stores the original. After Junior Year: Restores the original strategy and disables the feature.
     *
     * If the date is unknown and the running style was never set, set it using the Original strategy. The next time we race with the date available, we re-set the running style unconditionally to
     * avoid edge cases. The alternative (set a temporary flag, reconcile on the next date detection) breaks on cases like racing in late December of Junior Year: with no idea how many turns have
     * passed since the initial set, we can wrongly conclude the Original strategy was already restored.
     *
     * @param timeoutMs The max time (in milliseconds) for this operation to run.
     * @return If no change needed to be made to running style, returns True. Otherwise, returns whether a running style was successfully selected.
     */
    fun selectRaceStrategy(timeoutMs: Int = 30000): Boolean {
        // Unset this flag so that we can validate that the dialog handler completed the operation successfully.
        // If this isn't set by the end of this function, then we know we failed to set the strategy.
        // We can't use `campaign.trainee.bHasSetRunningStyle` since that flag isn't set when day is 1, and
        // we need to be able to handle cases where we don't know the date in this function.
        bHasSetTemporaryRunningStyle = false

        val isJuniorYear = campaign.date.day != 1 && campaign.date.year == DateYear.JUNIOR
        val isPastJuniorYear = campaign.date.year.ordinal > DateYear.JUNIOR.ordinal

        // Determine if a strategy override or reversion is needed.
        val bShouldSetStrategyJunior = isJuniorYear && !bHasSetStrategyJunior && juniorYearRaceStrategy != userSelectedOriginalStrategy
        val bShouldSetStrategyOriginal = isPastJuniorYear && bHasSetStrategyJunior && !bHasSetStrategyOriginal

        when {
            bShouldSetStrategyJunior -> MessageLog.i(TAG, "[RACE] Junior Year detected. Applying Junior race strategy override: $juniorYearRaceStrategy")
            bShouldSetStrategyOriginal -> MessageLog.i(TAG, "[RACE] Past Junior Year detected. Reverting to original race strategy: $userSelectedOriginalStrategy")
            !campaign.trainee.bHasSetRunningStyle -> MessageLog.i(TAG, "[RACE] Setting initial race strategy for unknown date.")
            else -> return true
        }

        var numTries = 0
        val startTime: Long = System.currentTimeMillis()
        while (System.currentTimeMillis() - startTime < timeoutMs) {
            MessageLog.d(TAG, "[DEBUG] selectRaceStrategy:: Changing race strategy. Attempt #${numTries + 1}")
            if (ButtonChangeRunningStyle.click(game.imageUtils)) {
                game.wait(game.dialogWaitDelay, skipWaitingForLoading = true)
            }

            campaign.handleDialogs()

            if (bHasSetTemporaryRunningStyle) {
                break
            }

            numTries++
        }

        when {
            !bHasSetTemporaryRunningStyle -> {
                MessageLog.w(TAG, "[WARN] selectRaceStrategy:: Timed out setting the race strategy after $numTries tries.")
            }

            bShouldSetStrategyJunior -> {
                MessageLog.i(TAG, "[RACE] Successfully set Junior Year race strategy.")
                bHasSetStrategyJunior = true
            }

            bShouldSetStrategyOriginal -> {
                MessageLog.i(TAG, "[RACE] Successfully set Original race strategy.")
                bHasSetStrategyOriginal = true
            }

            else -> {
                MessageLog.i(TAG, "[RACE] Successfully set race strategy for unknown date.")
            }
        }

        return bHasSetTemporaryRunningStyle
    }

    /**
     * Resolves the strategy string to use for the current race context.
     *
     * @param isJuniorYear Whether the current year is Junior Year.
     * @return The strategy string (e.g. "Default", "Auto", "Front", "Pace", "Late", "End").
     */
    internal fun resolveStrategyForCurrentRace(isJuniorYear: Boolean): String {
        return if (isJuniorYear) juniorYearRaceStrategy else userSelectedOriginalStrategy
    }

    /**
     * Checks whether the skip button is genuinely locked.
     *
     * [ButtonViewResults.checkDisabled] reads a button as disabled whenever its crop is darker than the template, so a fading screen makes
     * every button look disabled. Only a true (locked) result is re-checked on a fresh frame, since that branch costs us a full manual race.
     *
     * @param sourceBitmap The frame that the first check is made against.
     * @return Whether the skip button is disabled, or null if the button could not be found.
     */
    private fun isSkipLocked(sourceBitmap: Bitmap): Boolean? {
        if (GrandmastersScenario.matches(game.scenario) &&
            grandmastersViewResultsLocked(SparkPixelSampler { x, y -> sourceBitmap.getPixel(x, y) }, sourceBitmap.width, sourceBitmap.height)
        ) {
            return true
        }
        val bIsLocked: Boolean? = ButtonViewResults.checkDisabled(game.imageUtils, sourceBitmap)
        if (bIsLocked != true) {
            return bIsLocked
        }

        // The first read said locked, but a mid-transition fade darkens every button. Settle and judge the lock on a current frame.
        game.wait(game.dialogWaitDelay, skipWaitingForLoading = true)
        return ButtonViewResults.checkDisabled(game.imageUtils)
    }

    /**
     * The game dropped from the race to its Home screen with this career still in the slot (the daily reset reloads it there), or the
     * career screen is already back. Blind taps move neither toward the race; the career loop's lobby re-entry resumes the career.
     */
    private fun raceLeftForCareerScreen(bitmap: Bitmap): Boolean {
        fun homeShowsCareerInProgress(frame: Bitmap) =
            ButtonCareerHomeTextActive.check(game.imageUtils, sourceBitmap = frame) || ButtonCareerHomeTextEvent.check(game.imageUtils, sourceBitmap = frame)
        if (homeShowsCareerInProgress(bitmap)) {
            game.wait(1.0, skipWaitingForLoading = true)
            if (homeShowsCareerInProgress(game.imageUtils.getSourceBitmap())) return true
        }
        return campaign.checkMainScreen()
    }

    /**
     * Executes the race with retry logic.
     *
     * @return True if the bot completed the race; otherwise false.
     */
    fun runRaceWithRetries(): Boolean {
        MessageLog.i(TAG, "[RACE] Proceeding to handle the race...")

        // Flag used to prevent us from attempting to select a running style after we've already successfully selected a running style once.
        var bDidSelectRaceStrategy = false
        var lookedAtResults = false
        // Reset the shared per-race retry counter on fresh race entry; preserve it when resuming
        // an in-progress special race on the same Game so retry caps cannot be exceeded by +1.
        val preserveRetries = preserveRetriesOnNextStandaloneRun.also { preserveRetriesOnNextStandaloneRun = false }
        if (!preserveRetries) {
            retriesThisRace = 0
        }
        bRetryingLostGoalRace = false

        // Wall-clock budget, not an iteration count: a first-time race has no View Results/Skip (both unlock after the first playthrough), so it must be watched live for
        // ~60-120s, which a fixed iteration cap outlasted before control fell to the campaign loop's unknown-screen stop. A genuinely hung race still bails.
        var raceStartMs = System.currentTimeMillis()
        val maxRaceDurationMs = 210_000L
        val currentTurnObserved = exactObservedTurnForStallBudget(campaign.date.dayObserved, campaign.date.lastUpdateDayExact, campaign.date.day)
        val currentQueueRun = CareerFinalizeGate.context?.queueRun
        val persistedStallRaw = runCatching { StartModule.queueStateValue(game.myContext, STALL_RESTART_STATE_KEY) }.getOrNull()
        val stallTracker = SkipLockedRaceStallTracker()
        stallTracker.onRaceStart(
            raceStartMs,
            restartAlreadyUsedForRace =
                stallRestartTurnBudget.hasRestartedThisTurn(
                    queueRun = currentQueueRun,
                    scenario = game.scenario,
                    turnObserved = currentTurnObserved,
                    persistedRaw = persistedStallRaw,
                    nowMs = raceStartMs,
                ),
        )

        do {
            // Scale the budget per attempt: a retried first-time race may replay live again.
            // Never trigger a closing restart here on a cached frame: dialogs, fresh capture, race
            // controls, and ButtonNext always run first below, and the post-expiry venue-camera
            // poll runs only after recording the fresh frame in the no-control branch.
            val budgetMs = maxRaceDurationMs * (1 + retriesThisRace)
            val budgetNowMs = System.currentTimeMillis()
            val expiryDeadlineMs = stallTracker.raceBudgetDeadlineMs(budgetMs, budgetNowMs - raceStartMs)
            if (budgetNowMs - raceStartMs > expiryDeadlineMs) {
                if (ButtonNext.check(game.imageUtils)) {
                    MessageLog.i(TAG, "[RACE] Reached race results screen right at budget expiry. Exiting race retry loop...")
                    runCatching { clearStallRestartBudgetAfterCompletedRace(game.myContext, currentQueueRun, game.scenario, currentTurnObserved) }
                    return true
                }
                MessageLog.w(TAG, "[WARN] runRaceWithRetries:: Race exceeded the ${expiryDeadlineMs / 1000}s budget without reaching results. Exiting race retry loop...")
                return false
            }

            val retriesBeforeDialog = retriesThisRace
            val raceRetriesBeforeDialog = raceRetries
            var handledRetryDialog = false
            if (campaign.tryHandleAllDialogs(
                    onHandled = {
                        if (it.name == "trophy_won") stallTracker.onResultsScreenSeen()
                        if (it.name == "try_again") handledRetryDialog = true
                    },
                )
            ) {
                val dialogNowMs = System.currentTimeMillis()
                if (handledRetryDialog &&
                    (retriesThisRace > retriesBeforeDialog || (raceRetries < raceRetriesBeforeDialog && raceRetries >= 0))
                ) {
                    stallTracker.onRetryReplay(dialogNowMs)
                } else {
                    stallTracker.onControlActivity(dialogNowMs)
                }
                continue
            }

            val ownUiInFrontBeforeCapture = OwnUiForeground.resumed
            val otherAppInFrontBeforeCapture = !ownUiInFrontBeforeCapture && game.otherAppInFront()
            var bitmap: Bitmap = game.imageUtils.getSourceBitmap()

            when {
                // Handle the race prep screen.
                // Check for both of these buttons in case one of them fails detection.
                // This helps prevent us from accidentally clicking the Race button.
                ButtonChangeRunningStyle.check(game.imageUtils, sourceBitmap = bitmap) ||
                    ButtonViewResults.check(game.imageUtils, sourceBitmap = bitmap) -> {
                    MessageLog.i(TAG, "[RACE] Detected ButtonChangeRunningStyle. Handling race prep screen...")
                    noteRaceReplaying()

                    // Always handle race strategy at this screen in case it hasn't been handled yet.
                    // Latch the result so we don't continuously try to handle strategy.
                    if (!bDidSelectRaceStrategy) {
                        bDidSelectRaceStrategy = selectRaceStrategy()
                        // The strategy dialog only opens when a running style actually had to be set, and it leaves the bitmap above
                        // seconds out of date. Settle and re-capture in that case so the skip lock is judged on a current frame.
                        if (bHasSetTemporaryRunningStyle) {
                            game.wait(game.dialogWaitDelay, skipWaitingForLoading = true)
                            bitmap = game.imageUtils.getSourceBitmap()
                        }
                    }

                    when (isSkipLocked(bitmap)) {
                        true -> {
                            if (ButtonRaceManual.click(game.imageUtils)) {
                                MessageLog.i(TAG, "[RACE] Skip is locked. Running race manually.")
                                // Clicking this button triggers connection to server.
                                game.waitForLoading()
                                stallTracker.onSkipLockedDetected(System.currentTimeMillis())
                            } else {
                                MessageLog.w(TAG, "[WARN] runRaceWithRetries:: Skip is locked. Failed to click manual race button.")
                            }
                        }

                        false -> {
                            if (ButtonViewResults.click(game.imageUtils, sourceBitmap = bitmap)) {
                                MessageLog.i(TAG, "[RACE] Clicked ViewResults button to skip race.")
                                // Clicking this button triggers connection to server.
                                game.waitForLoading()
                                stallTracker.onControlActivity(System.currentTimeMillis())
                            } else {
                                MessageLog.w(TAG, "[WARN] runRaceWithRetries:: Failed to click ViewResults button to skip race.")
                            }
                        }

                        null -> {
                            // ButtonViewResults can fall below the confidence threshold while visible; ButtonChangeRunningStyle confirms the race-prep screen, so press ButtonRaceManual to start (played unskipped).
                            if (ButtonRaceManual.click(game.imageUtils, sourceBitmap = bitmap)) {
                                MessageLog.i(TAG, "[RACE] ViewResults template did not match at threshold; fell back to clicking the Race button manually.")
                                game.waitForLoading()
                                stallTracker.onControlActivity(System.currentTimeMillis())
                            } else {
                                MessageLog.w(TAG, "[WARN] runRaceWithRetries:: At Race prep screen but failed to detect ViewResults button (and ButtonRaceManual fallback also failed to click).")
                            }
                        }
                    }
                }

                ButtonRace.click(game.imageUtils, sourceBitmap = bitmap) -> {
                    MessageLog.i(TAG, "[RACE] Dismissed the list of participants.")
                    noteRaceReplaying()
                    stallTracker.onControlActivity(System.currentTimeMillis())
                }

                ButtonRaceExclamation.click(game.imageUtils, sourceBitmap = bitmap) -> {
                    MessageLog.i(TAG, "[RACE] Dismissed the list of participants.")
                    noteRaceReplaying()
                    stallTracker.onControlActivity(System.currentTimeMillis())
                }

                ButtonSkip.click(game.imageUtils, sourceBitmap = bitmap) -> {
                    MessageLog.i(TAG, "[RACE] Clicked skip button.")
                    noteRaceReplaying()
                    stallTracker.onSkipPressed(System.currentTimeMillis())
                }

                // Handle post-race Rival popups.
                game.scenario == "Trackblazer" && ButtonClose.click(game.imageUtils, sourceBitmap = bitmap) -> {
                    MessageLog.i(TAG, "[TRACKBLAZER] Closed post-race Rival popup.")
                    campaign.onRaceWin()
                    game.wait(1.0)
                    stallTracker.onResultsScreenSeen()
                    stallTracker.onControlActivity(System.currentTimeMillis())
                }

                ButtonNext.check(game.imageUtils, sourceBitmap = bitmap) -> {
                    val pressedBefore = attemptState.resultsRetry != ResultsRetry.NONE
                    val refusal = ordinaryRetryRefusal() ?: "Try Again was already pressed for this race".takeIf { pressedBefore }
                    val tryAgainLit = ButtonTryAgainAlt.checkDisabled(game.imageUtils, sourceBitmap = bitmap) == false
                    val wonRace = LabelFirstPlace.check(game.imageUtils, sourceBitmap = bitmap)
                    when (resultsScreenStep(refusal, lookedAtResults, tryAgainLit, wonRace)) {
                        ResultsScreenStep.LOOK_AGAIN -> {
                            lookedAtResults = true
                            game.wait(1.0, skipWaitingForLoading = true)
                            continue
                        }
                        ResultsScreenStep.PRESS_TRY_AGAIN ->
                            if (openTryAgainFromResults(bitmap)) {
                                stallTracker.onControlActivity(System.currentTimeMillis())
                                continue
                            }
                        ResultsScreenStep.LEAVE ->
                            if (refusal != null && tryAgainLit && !wonRace) MessageLog.i(TAG, "[RACE] Not retrying this race: $refusal. Pressing Next.")
                    }
                    MessageLog.i(TAG, "[RACE] Reached race results screen. Exiting race retry loop...")
                    runCatching { clearStallRestartBudgetAfterCompletedRace(game.myContext, currentQueueRun, game.scenario, currentTurnObserved) }
                    return true
                }

                // Tap to reveal and dismiss the auto-hiding playback overlay (no buttons exist while a first-time race animates, since Skip is locked), then wait a beat. A single tap, not three, avoids toggling it back off.
                else -> {
                    if (raceLeftForCareerScreen(bitmap)) {
                        MessageLog.w(TAG, "[RACE] The game left the race for its Home screen or the career screen. Handing back to the career loop, which resumes the career.")
                        return false
                    }
                    val nowMs = System.currentTimeMillis()
                    val ownUiInFrontNow = OwnUiForeground.resumed
                    val ownUiInFront = ownUiInFrontBeforeCapture || ownUiInFrontNow
                    val otherAppInFront = otherAppInFrontBeforeCapture || (!ownUiInFrontNow && game.otherAppInFront())
                    val gameInFront = gameInFrontForStallRestart(ownUiInFront = ownUiInFront, otherAppInFront = otherAppInFront)
                    val letterboxed =
                        gameInFront &&
                            isLetterboxedRaceScene(SparkPixelSampler { x, y -> bitmap.getPixel(x, y) }, bitmap.width, bitmap.height)
                    if (gameInFront) {
                        if (letterboxed) {
                            stallTracker.onPostRaceSignal()
                        }
                        if (ButtonNextRaceEnd.check(game.imageUtils, sourceBitmap = bitmap) ||
                            LabelFirstPlace.check(game.imageUtils, sourceBitmap = bitmap)
                        ) {
                            stallTracker.onResultsScreenSeen()
                        }
                    }
                    if (gameInFront && stallTracker.isEligibleForStallProbe() && !stallTracker.restartTriggered) {
                        stallTracker.recordNoControlFrame(game.frozenFrameGridOf(bitmap), nowMs, gameInFront = true)
                        if (stallTracker.shouldProbePhoto(nowMs)) {
                            val stripY = (bitmap.height * 0.85).toInt()
                            val stripH = (bitmap.height - stripY).coerceAtLeast(1)
                            val bottomText =
                                try {
                                    game.imageUtils.performOCROnRegion(bitmap, 0, stripY, bitmap.width, stripH)
                                } catch (e: InterruptedException) {
                                    throw e
                                } catch (_: Exception) {
                                    ""
                                }
                            if (isRacePhotoOverlayText(bottomText)) {
                                stallTracker.onPhotoVisible()
                            }
                        }
                        if (stallTracker.shouldRestartNow(nowMs) &&
                            gameInFrontForStallRestart(ownUiInFront = OwnUiForeground.resumed, otherAppInFront = game.otherAppInFront())
                        ) {
                            val idleSeconds = (nowMs - stallTracker.lastControlMs) / 1000L
                            MessageLog.w(
                                TAG,
                                "[RACE] Race playback stalled (${idleSeconds}s with no race controls after ${stallTracker.skipPresses} Skip tap(s); " +
                                    "skipLocked=${stallTracker.skipLocked}, photo=${stallTracker.photoSeenSinceLastControl}, still=${stallTracker.isSceneStill(nowMs)}). Triggering closing restart.",
                            )
                            stallTracker.markRestartTriggered()
                            val restartTurnObserved = exactObservedTurnForStallBudget(campaign.date.dayObserved, campaign.date.lastUpdateDayExact, campaign.date.day)
                            val stallRecord = stallRestartTurnBudget.recordRestart(currentQueueRun, game.scenario, restartTurnObserved, nowMs)
                            runCatching { StartModule.setQueueStateValue(game.myContext, STALL_RESTART_STATE_KEY, encodeStallRestartRecord(stallRecord)) }
                            game.reopenGame(attempt = 2)
                            return false
                        }
                        if (nowMs - raceStartMs > budgetMs &&
                            stallTracker.shouldRestartOnBudgetExpiry(nowMs) &&
                            gameInFrontForStallRestart(ownUiInFront = OwnUiForeground.resumed, otherAppInFront = game.otherAppInFront())
                        ) {
                            val idleSeconds = (nowMs - stallTracker.lastControlMs) / 1000L
                            MessageLog.w(
                                TAG,
                                "[RACE] Race exceeded the ${budgetMs / 1000}s budget on a static venue-camera scene " +
                                    "(${idleSeconds}s with no race controls after ${stallTracker.skipPresses} Skip tap(s)). Triggering direct closing restart.",
                            )
                            stallTracker.markRestartTriggered()
                            val restartTurnObserved = exactObservedTurnForStallBudget(campaign.date.dayObserved, campaign.date.lastUpdateDayExact, campaign.date.day)
                            val stallRecord = stallRestartTurnBudget.recordRestart(currentQueueRun, game.scenario, restartTurnObserved, nowMs)
                            runCatching { StartModule.setQueueStateValue(game.myContext, STALL_RESTART_STATE_KEY, encodeStallRestartRecord(stallRecord)) }
                            game.reopenGame(attempt = 2)
                            return false
                        }
                    }
                    val beforeHoldMs = System.currentTimeMillis()
                    val otherAppInFrontForTap =
                        shouldHoldForOtherAppBeforeFallbackTap(otherAppInFront, OwnUiForeground.resumed) {
                            game.otherAppInFront()
                        }
                    if (otherAppInFrontForTap) {
                        // Keep the 210s race budget ticking in case the game crashed to the launcher, while
                        // never feeding foreign-app frames into stillness or sending blind taps into another app.
                        game.wait(1.5, skipWaitingForLoading = true)
                        stallTracker.onOtherAppHold(System.currentTimeMillis() - beforeHoldMs)
                    } else if (!game.holdBlindInputForOwnUi()) {
                        Log.d(TAG, "[DEBUG] runRaceWithRetries:: No components detected. Tapping to progress...")
                        if (letterboxed) {
                            val (tapX, tapY) = raceFallbackTapPoint(isLetterboxed = true, width = bitmap.width, height = bitmap.height)
                            Log.d(TAG, "[DEBUG] runRaceWithRetries:: Letterboxed scene detected. Tapping picture centre ($tapX, $tapY)...")
                            game.tap(tapX, tapY, taps = 1)
                        } else {
                            game.tap(350.0, 450.0, taps = 1)
                        }
                        game.wait(1.5, skipWaitingForLoading = true)
                    } else {
                        val heldMs = System.currentTimeMillis() - beforeHoldMs
                        raceStartMs += heldMs
                        stallTracker.onOwnUiHold(heldMs)
                    }
                }
            }
        } while (true)
    }

    /**
     * Finishes up and confirms the results of the race and its success.
     *
     * @param isExtra Flag to determine the following actions to finish up this mandatory or extra race.
     * @return True if race results were successfully finalized; false otherwise.
     */
    fun finalizeRaceResults(isExtra: Boolean = false): Boolean {
        MessageLog.i(TAG, "[RACE] Now performing cleanup and finishing the race.")

        // Always reset flags after successful race completion, regardless of UI flow.
        firstTimeRacing = false
        clearRacingRequirementFlags()

        // Bot should be at the screen where it shows the final positions of all participants.
        if (!ButtonNext.check(game.imageUtils, tries = 30)) {
            MessageLog.e(TAG, "[ERROR] finalizeRaceResults:: Cannot start the cleanup process for finishing the race. Moving on...")
            return false
        }

        // Any non-maiden grade proves the maiden requirement is cleared, stopping the maiden check re-firing on stale fan-tier OCR.
        campaign.trainee.noteCompletedRaceGrade(lastRaceGrade)

        // Close the outcome loop for the finale: read the gold "1st" laurel on the results screen, NOT the text banner (the URA Qualifier and
        // Semi-Final show "You did it!", only the Finals "Congratulations!", so the banner undercounts). Double-read: the graphic can lag a frame.
        fun firstSeen(): Boolean {
            if (LabelFirstPlace.check(game.imageUtils)) return true
            game.wait(0.5, skipWaitingForLoading = true)
            return LabelFirstPlace.check(game.imageUtils)
        }
        if (lastRaceGrade == RaceGrade.FINALE && campaign.capturesFinaleWins) {
            val wonFinaleRace = firstSeen()
            campaign.observeRaceResult(wonFinaleRace)
            campaign.noteFinaleRaceResult(wonFinaleRace)
            MessageLog.i(TAG, "[RACE] Finale race result recorded: ${if (wonFinaleRace) "1st place (won)" else "below 1st"}.")
        } else if (campaign.raceObservations != null) {
            campaign.observeRaceResult(firstSeen())
        }

        // Max time limit for the while loop to attempt to finalize race results.
        // It really shouldn't ever take this long.
        var startTime: Long = System.currentTimeMillis()
        val maxTimeMs: Long = 30000
        while (System.currentTimeMillis() - startTime < maxTimeMs) {
            if (campaign.tryHandleAllDialogs()) {
                // Don't want to start next iteration too quick since dialogs may still be in process of closing.
                game.wait(0.5, skipWaitingForLoading = true)
                continue
            }

            val bitmap: Bitmap = game.imageUtils.getSourceBitmap()

            when {
                ButtonNext.click(game.imageUtils, sourceBitmap = bitmap) -> {
                    MessageLog.i(TAG, "[RACE] Clicked on Next (race results) button.")
                }

                // If we see this button, click it a bunch to ensure we get a valid click.
                // This is also the exit point for this function.
                ButtonNextRaceEnd.click(game.imageUtils, sourceBitmap = bitmap, taps = 5) -> {
                    MessageLog.i(TAG, "[RACE] Clicked on Next (race end) button.")
                    clearActiveRaceAttempt()
                    // Clicking this button triggers connection to server.
                    game.waitForLoading()
                    return true
                }

                // Tap on the screen to progress through screens. Time held for our own screen stays off the cap.
                else -> {
                    val heldMs = game.heldMsForOwnUi()
                    if (heldMs != null) startTime += heldMs else game.tap(350.0, 750.0, taps = 3)
                }
            }
        }
        return false
    }

    /**
     * Race database lookup using exact and/or fuzzy matching. Returns multiple matches when races share the same name and date but have different fan counts.
     *
     * @param turnNumber The current turn number to match against.
     * @param detectedName The race name detected by OCR.
     * @return A list of [RaceData] objects matching the criteria, or an empty list if no matches found.
     */
    private fun lookupRaceInDatabase(turnNumber: Int, detectedName: String): ArrayList<RaceData> {
        // Default to NONE; only the two found-returns below promote it to EXACT/FUZZY for telemetry.
        lastLookupTier = LookupTier.NONE
        // Fix the proven O-for-0 OCR confusion inside distance tokens before matching; stored DB strings are never mutated.
        val lookupName = canonicalizeRaceLabelForLookup(detectedName)
        if (lookupName != detectedName) {
            MessageLog.i(TAG, "[RACE] Canonicalized race label for lookup: \"$detectedName\" -> \"$lookupName\".")
        }
        val settingsManager = SQLiteSettingsManager(game.myContext)
        if (!settingsManager.isAvailable()) {
            MessageLog.e(TAG, "[ERROR] lookupRaceInDatabase:: Database not available for race lookup.")
            settingsManager.close()
            return arrayListOf()
        }

        return try {
            MessageLog.i(TAG, "[RACE] Looking up race for turn $turnNumber with detected name: \"$detectedName\".")

            val database = settingsManager.readableDatabase
            if (database == null) {
                MessageLog.e(TAG, "[ERROR] lookupRaceInDatabase:: Database not available for race lookup.")
                return arrayListOf()
            }

            val matches = arrayListOf<RaceData>()

            // Do exact matching based on the info gathered.
            val exactCursor =
                database.query(
                    TABLE_RACES,
                    arrayOf(
                        RACES_COLUMN_NAME,
                        RACES_COLUMN_GRADE,
                        RACES_COLUMN_FANS,
                        RACES_COLUMN_NAME_FORMATTED,
                        RACES_COLUMN_TRACK_SURFACE,
                        RACES_COLUMN_TRACK_DISTANCE,
                        RACES_COLUMN_TURN_NUMBER,
                    ),
                    "$RACES_COLUMN_TURN_NUMBER = ? AND $RACES_COLUMN_NAME_FORMATTED = ?",
                    arrayOf(turnNumber.toString(), lookupName),
                    null,
                    null,
                    null,
                )

            // Collect all exact matches (may have different fan counts).
            if (exactCursor.moveToFirst()) {
                do {
                    // Skip only an unmappable row: its ctor throws from fromName(...)!! and the outer catch would drop every candidate this turn.
                    val race =
                        try {
                            RaceData(
                                name = exactCursor.getString(0),
                                grade = exactCursor.getString(1),
                                fans = exactCursor.getInt(2),
                                nameFormatted = exactCursor.getString(3),
                                trackSurface = exactCursor.getString(4),
                                trackDistance = exactCursor.getString(5),
                                turnNumber = exactCursor.getInt(6),
                            )
                        } catch (e: Exception) {
                            MessageLog.w(TAG, "[WARN] lookupRaceInDatabase:: Skipping exact-match row with unmappable fields: ${e.message}")
                            continue
                        }
                    matches.add(race)
                } while (exactCursor.moveToNext())

                exactCursor.close()

                if (matches.size == 1) {
                    MessageLog.i(TAG, "[RACE] Found exact match: \"${matches[0].name}\" AKA \"${matches[0].nameFormatted}\" (Fans: ${matches[0].fans}).")
                } else {
                    MessageLog.i(TAG, "[RACE] Found ${matches.size} exact matches with same name but different fan counts:")
                    matches.forEach { race ->
                        MessageLog.i(TAG, "[RACE]     - \"${race.name}\" (Fans: ${race.fans})")
                    }
                }
                lastLookupTier = LookupTier.EXACT
                return matches
            }
            exactCursor.close()

            // The label may name another course the race can be drawn on (a JBC venue, a trainee's Satsuki Sho, Tenno Sho or Takarazuka Kinen course).
            val venueRaces = venueMatches(lookupName, queryVenueRaces(database, turnNumber))
            if (venueRaces.isNotEmpty()) {
                MessageLog.i(TAG, "[RACE] Found venue match: ${venueRaces.joinToString { "\"${it.name}\" AKA \"${it.nameFormatted}\" (Fans: ${it.fans})" }}.")
                lastLookupTier = LookupTier.EXACT
                return ArrayList(venueRaces)
            }

            // Otherwise, do fuzzy matching to find matches using Jaro-Winkler.
            val fuzzyCursor =
                database.query(
                    TABLE_RACES,
                    arrayOf(
                        RACES_COLUMN_NAME,
                        RACES_COLUMN_GRADE,
                        RACES_COLUMN_FANS,
                        RACES_COLUMN_NAME_FORMATTED,
                        RACES_COLUMN_TRACK_SURFACE,
                        RACES_COLUMN_TRACK_DISTANCE,
                        RACES_COLUMN_TURN_NUMBER,
                    ),
                    "$RACES_COLUMN_TURN_NUMBER = ?",
                    arrayOf(turnNumber.toString()),
                    null,
                    null,
                    null,
                )

            if (!fuzzyCursor.moveToFirst()) {
                fuzzyCursor.close()
                MessageLog.i(TAG, "[RACE] No match found for turn $turnNumber with name \"$detectedName\".")
                return arrayListOf()
            }

            val similarityService = StringSimilarityServiceImpl(JaroWinklerStrategy())
            var bestScore = 0.0
            val fuzzyMatches = mutableListOf<Pair<RaceData, Double>>()

            do {
                val nameFormatted = fuzzyCursor.getString(3)
                val similarity = similarityService.score(lookupName, nameFormatted)

                if (similarity >= SIMILARITY_THRESHOLD) {
                    // Skip an unmappable row, as in the exact loop.
                    val race =
                        try {
                            RaceData(
                                name = fuzzyCursor.getString(0),
                                grade = fuzzyCursor.getString(1),
                                fans = fuzzyCursor.getInt(2),
                                nameFormatted = nameFormatted,
                                trackSurface = fuzzyCursor.getString(4),
                                trackDistance = fuzzyCursor.getString(5),
                                turnNumber = fuzzyCursor.getInt(6),
                            )
                        } catch (e: Exception) {
                            MessageLog.w(TAG, "[WARN] lookupRaceInDatabase:: Skipping fuzzy-match row with unmappable fields: ${e.message}")
                            continue
                        }
                    fuzzyMatches.add(Pair(race, similarity))
                    if (similarity > bestScore) bestScore = similarity
                    if (game.debugMode) {
                        MessageLog.d(
                            TAG,
                            "[DEBUG] lookupRaceInDatabase:: Fuzzy match candidate: \"${race.name}\" AKA \"$nameFormatted\" with similarity ${
                                game.decimalFormat.format(
                                    similarity,
                                )
                            } (Fans: ${race.fans}).",
                        )
                    } else {
                        Log.d(
                            TAG,
                            "[DEBUG] lookupRaceInDatabase:: Fuzzy match candidate: \"${race.name}\" AKA \"$nameFormatted\" with similarity ${
                                game.decimalFormat.format(
                                    similarity,
                                )
                            } (Fans: ${race.fans}).",
                        )
                    }
                }
            } while (fuzzyCursor.moveToNext())

            fuzzyCursor.close()

            // Return all matches with the best similarity score.
            val bestMatches = ArrayList(fuzzyMatches.filter { it.second == bestScore }.map { it.first })

            if (bestMatches.isNotEmpty()) {
                if (bestMatches.size == 1) {
                    MessageLog.i(
                        TAG,
                        "[RACE] Found fuzzy match: \"${bestMatches[0].name}\" AKA \"${bestMatches[0].nameFormatted}\" with similarity ${
                            game.decimalFormat.format(
                                bestScore,
                            )
                        } (Fans: ${bestMatches[0].fans}).",
                    )
                } else {
                    MessageLog.i(TAG, "[RACE] Found ${bestMatches.size} fuzzy matches with similarity ${game.decimalFormat.format(bestScore)} but different fan counts:")
                    bestMatches.forEach { race ->
                        MessageLog.i(TAG, "[RACE]     - \"${race.name}\" (Fans: ${race.fans})")
                    }
                }
                lastLookupTier = LookupTier.FUZZY
                return bestMatches
            }

            MessageLog.i(TAG, "[RACE] No match found for turn $turnNumber with name \"$detectedName\".")
            arrayListOf()
        } catch (e: Exception) {
            MessageLog.e(TAG, "[ERROR] lookupRaceInDatabase:: Error looking up race: ${e.message}.")
            arrayListOf()
        } finally {
            settingsManager.close()
        }
    }

    /**
     * Calculates a composite race score based on fan count, race grade, and aptitude performance.
     *
     * The score is derived from three weighted factors:
     * - **Fans:** Normalized to a 0–100 scale.
     * - **Grade:** Weighted to a map of values based on grade.
     * - **Aptitude:** Adds a bonus if both track surface and distance aptitudes are A or S.
     *
     * The final score is the average of these three components.
     *
     * @param race The [RaceData] instance to evaluate.
     * @return A [ScoredRace] object containing the final score and individual factor breakdowns.
     */
    private fun scoreRace(race: RaceData): ScoredRace {
        // Normalize fans to 0-100 scale (assuming max fans is 30000).
        val fansScore = (race.fans.toDouble() / 30000.0) * 100.0

        // Grade scoring: G1 = 75, G2 = 50, G3 = 25.
        val gradeScore =
            when (race.grade) {
                RaceGrade.G1 -> 75.0
                RaceGrade.G2 -> 50.0
                RaceGrade.G3 -> 25.0
                else -> 0.0
            }

        // Get the trainee's aptitude for this race's track surface/distance.
        val trackSurfaceAptitude: Aptitude = campaign.trainee.checkTrackSurfaceAptitude(race.trackSurface)
        val trackDistanceAptitude: Aptitude = campaign.trainee.checkTrackDistanceAptitude(race.trackDistance)

        // Aptitude bonus: 100 if both track surface and distance are >= B aptitude, else 0.
        val trackSurfaceMatch: Boolean = trackSurfaceAptitude >= Aptitude.B
        val trackDistanceMatch: Boolean = trackDistanceAptitude >= Aptitude.B

        val aptitudeBonus = if (trackSurfaceMatch && trackDistanceMatch) 100.0 else 0.0

        // Calculate final score with equal weights.
        val finalScore = (fansScore + gradeScore + aptitudeBonus) / 3.0

        // Log detailed scoring breakdown for debugging.
        if (game.debugMode) {
            MessageLog.d(
                TAG,
                """
                [DEBUG] Scoring ${race.name}:
                Fans            = ${race.fans} (${game.decimalFormat.format(fansScore)})
                Grade           = ${race.grade} (${game.decimalFormat.format(gradeScore)})
                Track Surface   = ${race.trackSurface} ($trackSurfaceAptitude)
                Track Distance  = ${race.trackDistance} ($trackDistanceAptitude)
                Aptitude        = ${game.decimalFormat.format(aptitudeBonus)}
                Final           = ${game.decimalFormat.format(finalScore)}
                """.trimIndent(),
            )
        }

        return ScoredRace(
            raceData = race,
            score = finalScore,
            fansScore = fansScore,
            gradeScore = gradeScore,
            aptitudeBonus = aptitudeBonus,
        )
    }

    /** Every race on [turnNumber] that has an alternate course, once per course: the base race's name, grade, fans and terrain under the course's label and distance type. */
    private fun queryVenueRaces(
        database: SQLiteDatabase,
        turnNumber: Int,
    ): List<RaceData> {
        val venueRaces = arrayListOf<RaceData>()
        try {
            val sql =
                "SELECT r.$RACES_COLUMN_NAME, r.$RACES_COLUMN_GRADE, r.$RACES_COLUMN_FANS, v.$RACES_COLUMN_NAME_FORMATTED, r.$RACES_COLUMN_TRACK_SURFACE, " +
                    "v.$RACES_COLUMN_TRACK_DISTANCE, r.$RACES_COLUMN_TURN_NUMBER FROM $TABLE_RACE_VENUES v JOIN $TABLE_RACES r ON r.key = v.raceKey " +
                    "WHERE r.$RACES_COLUMN_TURN_NUMBER = ?"
            database.rawQuery(sql, arrayOf(turnNumber.toString())).use { cursor ->
                while (cursor.moveToNext()) {
                    try {
                        venueRaces.add(
                            RaceData(
                                name = cursor.getString(0),
                                grade = cursor.getString(1),
                                fans = cursor.getInt(2),
                                nameFormatted = cursor.getString(3),
                                trackSurface = cursor.getString(4),
                                trackDistance = cursor.getString(5),
                                turnNumber = cursor.getInt(6),
                            ),
                        )
                    } catch (e: Exception) {
                        MessageLog.w(TAG, "[WARN] queryVenueRaces:: Skipping venue row with unmappable fields: ${e.message}")
                    }
                }
            }
        } catch (e: Exception) {
            // A database from before the venue table existed still falls through to the fuzzy match.
            MessageLog.w(TAG, "[WARN] queryVenueRaces:: Venue lookup unavailable: ${e.message}")
        }
        return venueRaces
    }

    /**
     * Database queries for races.
     *
     * @param currentTurn The current turn number used as the starting point.
     * @param lookAheadDays The number of days (turns) to look ahead for upcoming races.
     * @return A list of [RaceData] objects representing all races within the look-ahead window.
     */
    private fun queryRacesFromDatabase(currentTurn: Int, lookAheadDays: Int): List<RaceData> {
        val settingsManager = SQLiteSettingsManager(game.myContext)
        if (!settingsManager.isAvailable()) {
            MessageLog.e(TAG, "[ERROR] queryRacesFromDatabase:: Database not available for race lookup.")
            settingsManager.close()
            return emptyList()
        }

        return try {
            val database = settingsManager.readableDatabase
            if (database == null) {
                MessageLog.e(TAG, "[ERROR] queryRacesFromDatabase:: Database is null for race lookup.")
                return emptyList()
            }

            val endTurn = currentTurn + lookAheadDays
            val cursor =
                database.query(
                    TABLE_RACES,
                    arrayOf(
                        RACES_COLUMN_NAME,
                        RACES_COLUMN_GRADE,
                        RACES_COLUMN_FANS,
                        RACES_COLUMN_NAME_FORMATTED,
                        RACES_COLUMN_TRACK_SURFACE,
                        RACES_COLUMN_TRACK_DISTANCE,
                        RACES_COLUMN_TURN_NUMBER,
                    ),
                    "$RACES_COLUMN_TURN_NUMBER >= ? AND $RACES_COLUMN_TURN_NUMBER <= ?",
                    arrayOf(currentTurn.toString(), endTurn.toString()),
                    null,
                    null,
                    "$RACES_COLUMN_TURN_NUMBER ASC",
                )

            val races = mutableListOf<RaceData>()
            if (cursor.moveToFirst()) {
                do {
                    val race =
                        RaceData(
                            name = cursor.getString(0),
                            grade = cursor.getString(1),
                            fans = cursor.getInt(2),
                            nameFormatted = cursor.getString(3),
                            trackSurface = cursor.getString(4),
                            trackDistance = cursor.getString(5),
                            turnNumber = cursor.getInt(6),
                        )
                    races.add(race)
                } while (cursor.moveToNext())
            }
            cursor.close()

            MessageLog.i(TAG, "[RACE] Found ${races.size} races in look-ahead window (turns $currentTurn to $endTurn).")
            races
        } catch (e: Exception) {
            MessageLog.e(TAG, "[ERROR] queryRacesFromDatabase:: Error getting races from database: ${e.message}")
            emptyList()
        } finally {
            settingsManager.close()
        }
    }

    private fun turnFanValues(turnNumber: Int): Set<Int> {
        if (turnNumber <= 0) return emptySet()
        val fromCalendar = raceCalendar.filter { it.turnNumber == turnNumber }.mapTo(mutableSetOf()) { it.fans }
        if (fromCalendar.isNotEmpty()) return fromCalendar
        return queryRacesFromDatabase(turnNumber, 0).mapTo(mutableSetOf()) { it.fans }
    }

    /**
     * Checks if any race of [minimum] grade or above exists at the specified turn number in the database.
     *
     * @param turnNumber The turn number to check.
     * @param minimum The lowest grade that counts.
     * @return True if at least one such race exists at the specified turn, false otherwise.
     */
    private fun hasGoalGradeRacesAtTurn(turnNumber: Int, minimum: RaceGrade): Boolean {
        val settingsManager = SQLiteSettingsManager(game.myContext)
        if (!settingsManager.isAvailable()) {
            MessageLog.e(TAG, "[ERROR] hasGoalGradeRacesAtTurn:: Database not available for the goal-grade race check.")
            settingsManager.close()
            return false
        }

        return try {
            val database = settingsManager.readableDatabase
            if (database == null) {
                MessageLog.e(TAG, "[ERROR] hasGoalGradeRacesAtTurn:: Database is null for the goal-grade race check.")
                return false
            }

            val grades = goalGradeDbLabels(minimum)
            val cursor =
                database.query(
                    TABLE_RACES,
                    arrayOf(RACES_COLUMN_GRADE),
                    "$RACES_COLUMN_TURN_NUMBER = ? AND $RACES_COLUMN_GRADE IN (${grades.joinToString(",") { "?" }})",
                    arrayOf(turnNumber.toString()) + grades,
                    null,
                    null,
                    null,
                )

            val found = cursor.count > 0
            cursor.close()

            found
        } catch (e: Exception) {
            MessageLog.e(TAG, "[ERROR] hasGoalGradeRacesAtTurn:: Error checking for goal-grade races: ${e.message}")
            false
        } finally {
            settingsManager.close()
        }
    }

    /**
     * Filters the given list of races according to the user's Racing Plan settings.
     *
     * @param races The list of [RaceData] entries to filter.
     * @param bypassMinFans If true, bypasses the minimum fans threshold check (useful for trophy requirement).
     * @return A list of [RaceData] objects that satisfy all Racing Plan filter criteria.
     */
    private fun filterRacesByCriteria(races: List<RaceData>, bypassMinFans: Boolean = false): List<RaceData> {
        val preferredGrades = normalizePreferredGrades(parsePreferenceList(preferredGradesString))
        val preferredDistances = normalizePreferredDistances(parsePreferenceList(preferredTrackDistanceString))

        if (game.debugMode) {
            MessageLog.d(
                TAG,
                "[DEBUG] filterRacesByCriteria:: Filter criteria: Min fans: $minFansThreshold, trackSurface: $preferredTrackSurfaceString, grades: $preferredGrades, distances: $preferredDistances",
            )
        } else {
            Log.d(
                TAG,
                "[DEBUG] filterRacesByCriteria:: Filter criteria: Min fans: $minFansThreshold, trackSurface: $preferredTrackSurfaceString, grades: $preferredGrades, distances: $preferredDistances",
            )
        }

        val filteredRaces =
            races.filter { race ->
                val isRequirementActive = fanRequirementForcesRace || hasTrophyRequirement
                val meetsFansThreshold = bypassMinFans || isRequirementActive || race.fans >= minFansThreshold
                val meetsTrackSurfacePreference = matchesPreferredSurface(preferredTrackSurfaceString, race.trackSurface)
                val meetsGradePreference = isRequirementActive || preferredGrades.isEmpty() || preferredGrades.contains(race.grade.name)
                val meetsTrackDistancePreference = isRequirementActive || preferredDistances.isEmpty() || preferredDistances.contains(race.trackDistance.name)

                val passes = meetsFansThreshold && meetsTrackSurfacePreference && meetsGradePreference && meetsTrackDistancePreference

                // If the race did not pass any of the filters, print the reason why.
                if (!passes) {
                    val reasons = mutableListOf<String>()
                    if (!meetsFansThreshold) reasons.add("fans ${race.fans} < $minFansThreshold")
                    if (!meetsTrackSurfacePreference) reasons.add("trackSurface ${race.trackSurface} != $preferredTrackSurfaceString")
                    if (!meetsGradePreference) reasons.add("grade ${race.grade} not in $preferredGrades")
                    if (!meetsTrackDistancePreference) reasons.add("distance ${race.trackDistance} not in $preferredDistances")
                    if (game.debugMode) {
                        MessageLog.d(TAG, "[DEBUG] filterRacesByCriteria:: ✗ Filtered out ${race.name}: ${reasons.joinToString(", ")}")
                    } else {
                        Log.d(TAG, "[DEBUG] filterRacesByCriteria:: ✗ Filtered out ${race.name}: ${reasons.joinToString(", ")}")
                    }
                } else {
                    if (game.debugMode) {
                        MessageLog.d(
                            TAG,
                            "[DEBUG] filterRacesByCriteria:: ✓ Passed filter: ${race.name} (fans: ${race.fans}, trackSurface: ${race.trackSurface}, grade: ${race.grade}, distance: ${race.trackDistance})",
                        )
                    } else {
                        Log.d(
                            TAG,
                            "[DEBUG] filterRacesByCriteria:: ✓ Passed filter: ${race.name} (fans: ${race.fans}, trackSurface: ${race.trackSurface}, grade: ${race.grade}, distance: ${race.trackDistance})",
                        )
                    }
                }

                passes
            }

        return filteredRaces
    }

    /**
     * Evaluates opportunity cost to determine whether the bot should race immediately or wait for a better opportunity.
     *
     * @param currentRaces List of currently available [RaceData] races.
     * @param lookAheadDays Number of turns/days to consider for upcoming races.
     * @param bypassQualityBar Waives the absolute minimum-quality check. Used by the preference
     *    fallback: a grade-light pool (aptitude-matched OP races top out near 36 of the default
     *    50) can never reach the bar, and in fallback mode no better-graded race is ever coming.
     *    The worth-waiting comparison still applies.
     * @return True if the bot should race now, false if it is better to wait for a future race.
     */
    private fun evaluateOpportunityCost(currentRaces: List<RaceData>, lookAheadDays: Int, bypassQualityBar: Boolean = false): Boolean {
        MessageLog.i(TAG, "[RACE] Evaluating whether to race now using Opportunity Cost logic...")
        if (currentRaces.isEmpty()) {
            MessageLog.i(TAG, "[RACE] No current races available, cannot race now.")
            return false
        }

        // Score current races.
        MessageLog.i(TAG, "[RACE] Scoring ${currentRaces.size} current races (sorted by score descending):")
        val currentScoredRaces = currentRaces.map { scoreRace(it) }
        val sortedScoredRaces = currentScoredRaces.sortedByDescending { it.score }
        sortedScoredRaces.forEach { scoredRace ->
            MessageLog.i(TAG, "[RACE]     Current race: ${scoredRace.raceData.name} (score: ${game.decimalFormat.format(scoredRace.score)})")
        }
        val bestCurrentRace = sortedScoredRaces.maxByOrNull { it.score }

        if (bestCurrentRace == null) {
            MessageLog.i(TAG, "[RACE] Failed to score current races, cannot race now.")
            return false
        }

        MessageLog.i(TAG, "[RACE] Best current race: ${bestCurrentRace.raceData.name} (score: ${game.decimalFormat.format(bestCurrentRace.score)})")

        // Get and score upcoming races.
        MessageLog.i(TAG, "[RACE] Looking ahead $lookAheadDays days for upcoming races...")
        val upcomingRaces = queryRacesFromDatabase(campaign.date.day + 1, lookAheadDays)
        MessageLog.i(TAG, "[RACE] Found ${upcomingRaces.size} upcoming races in database.")

        val filteredUpcomingRaces = filterRacesByCriteria(upcomingRaces)
        MessageLog.i(TAG, "[RACE] After filtering: ${filteredUpcomingRaces.size} upcoming races remain.")

        if (filteredUpcomingRaces.isEmpty()) {
            MessageLog.i(TAG, "[RACE] No suitable upcoming races found, racing now with best current option.")
            return true
        }

        // Score all upcoming races and find the best one.
        val scoredUpcomingRaces = filteredUpcomingRaces.map { scoreRace(it) }
        val sortedUpcomingScoredRaces = scoredUpcomingRaces.sortedByDescending { it.score }
        val bestUpcomingRace = sortedUpcomingScoredRaces.maxByOrNull { it.score }

        if (bestUpcomingRace == null) {
            MessageLog.i(TAG, "[RACE] No suitable upcoming races found, racing now with best current option.")
            return true
        }

        MessageLog.i(TAG, "[RACE] Best upcoming race: ${bestUpcomingRace.raceData.name} (score: ${game.decimalFormat.format(bestUpcomingRace.score)}).")

        // Apply time decay to upcoming race score.
        val discountedUpcomingScore = bestUpcomingRace.score * timeDecayFactor

        // Calculate opportunity cost: How much better is waiting?
        val improvementFromWaiting = discountedUpcomingScore - bestCurrentRace.score

        // Decision criteria.
        val isGoodEnough = bypassQualityBar || bestCurrentRace.score >= minimumQualityThreshold
        val notWorthWaiting = improvementFromWaiting < improvementThreshold
        val shouldRace = isGoodEnough && notWorthWaiting

        MessageLog.i(TAG, "[RACE] Opportunity Cost Analysis:")
        MessageLog.i(TAG, "[RACE]     Current score: ${game.decimalFormat.format(bestCurrentRace.score)}")
        MessageLog.i(TAG, "[RACE]     Upcoming score (raw): ${game.decimalFormat.format(bestUpcomingRace.score)}")
        MessageLog.i(TAG, "[RACE]     Upcoming score (discounted by ${game.decimalFormat.format((1 - timeDecayFactor) * 100)}%): ${game.decimalFormat.format(discountedUpcomingScore)}")
        MessageLog.i(TAG, "[RACE]     Improvement from waiting: ${game.decimalFormat.format(improvementFromWaiting)}")
        MessageLog.i(TAG, "[RACE]     Quality check (≥$minimumQualityThreshold): ${if (isGoodEnough) "PASS" else "FAIL"}${if (bypassQualityBar) " (waived: preference fallback)" else ""}")
        MessageLog.i(TAG, "[RACE]     Worth waiting check (<$improvementThreshold): ${if (notWorthWaiting) "PASS" else "FAIL"}")
        MessageLog.i(TAG, "[RACE]     Decision: ${if (shouldRace) "RACE NOW" else "WAIT FOR BETTER OPPORTUNITY"}")

        // Print the reasoning for the decision.
        if (shouldRace) {
            MessageLog.i(
                TAG,
                "[RACE] Reasoning: Current race is good enough (${game.decimalFormat.format(bestCurrentRace.score)} ≥ $minimumQualityThreshold) and waiting only gives ${
                    game.decimalFormat.format(improvementFromWaiting)
                } more points (less than $improvementThreshold).",
            )
            // Race now - clear the next race day tracker.
            nextSmartRaceDay = null
        } else {
            val reason =
                if (!isGoodEnough) {
                    "Current race quality too low (${game.decimalFormat.format(bestCurrentRace.score)} < $minimumQualityThreshold)."
                } else {
                    "Worth waiting for better opportunity (+${game.decimalFormat.format(improvementFromWaiting)} points > $improvementThreshold)."
                }
            MessageLog.i(TAG, "[RACE] Reasoning: $reason")
            // Wait for better opportunity - store the turn number to race on.
            val bestUpcomingRaceData = upcomingRaces.find { it.name == bestUpcomingRace.raceData.name }
            nextSmartRaceDay = bestUpcomingRaceData?.turnNumber
            MessageLog.i(TAG, "[RACE] Setting next smart race day to turn $nextSmartRaceDay.")
        }

        return shouldRace
    }

    /**
     * Searches the race list for a race that meets Trackblazer criteria.
     *
     * Junior Year: G1/G2/G3 with double predictions. Classic/Senior: Priority racing, but if consecutive race count >= 3, only G1/G2/G3.
     *
     * @param consecutiveRaceCount Current number of consecutive races performed.
     * @return Pair of the best suitable race's location and [RaceData], or null if none found.
     */
    fun findSuitableTrackblazerRace(consecutiveRaceCount: Int): TrackblazerRaceSelection? {
        // Fan emergency, force racing, or a Trackblazer Grade-Point wall (the insufficient_goal_race_result_pts dialog) admits single-star races as last-resort candidates ranked below every
        // double-star. The flag is per-episode (set by that dialog, cleared by clearRacingRequirementFlags on race completion), so it cannot over-admit outside a real block.
        val allowSingles = bFanEmergencyActive || enableForceRacing || hasInsufficientGoalRacePtsRequirement

        val sb = StringBuilder()
        sb.appendLine("\n========== Trackblazer Race Analysis ==========")
        sb.appendLine("Current Date: ${campaign.date}")
        sb.appendLine("Consecutive Race Count: $consecutiveRaceCount")
        sb.appendLine("Fan Emergency: $bFanEmergencyActive")

        // ============================ PRE-FLIGHT CHECK ============================
        // The full scan takes ~12-15s on a full list with no eligible races, paid every Trackblazer turn. Short-circuit only on strong evidence: create the ScrollList first as a
        // render-readiness gate (no anchors means the page has not rendered, so an empty findAll is untrustworthy); declare nothing eligible only when the top is empty
        // and the list is non-scrollable or its bottom is empty.
        val preflightScrollList = ScrollList.create(game)
        if (preflightScrollList != null) {
            val preflightTopBitmap = game.imageUtils.getSourceBitmap()
            val preflightTopMatches = findPredictionAnchors(includeSingles = allowSingles, sourceBitmap = preflightTopBitmap)
            if (preflightTopMatches.isEmpty()) {
                val skipFullScan: Boolean =
                    if (!preflightScrollList.bIsScrollable) {
                        true
                    } else {
                        // List is scrollable — check the bottom too, in case later-dated races
                        // have different terrain/distance combos that match the trainee.
                        preflightScrollList.scrollToBottom()
                        game.wait(0.5, skipWaitingForLoading = true)
                        val preflightBottomBitmap = game.imageUtils.getSourceBitmap()
                        val preflightBottomMatches =
                            findPredictionAnchors(includeSingles = allowSingles, sourceBitmap = preflightBottomBitmap)
                        preflightBottomMatches.isEmpty()
                    }

                if (skipFullScan) {
                    MessageLog.i(TAG, "[RACE] Trackblazer pre-flight: zero eligible prediction icons visible at top + bottom of confirmed race list. Skipping full scroll-scan.")
                    sb.appendLine("\nSummary: No eligible races (pre-flight short-circuit; zero eligible prediction icons at top + bottom of list).")
                    sb.appendLine("================================================")
                    MessageLog.v(TAG, sb.toString())
                    return null
                }
            }
        }
        // ========================== END PRE-FLIGHT CHECK ==========================

        // Per-entry cache of (location, OCR'd name, tier), so the prediction findAll is not repeated inside onEntry.
        data class StarMatch(val location: Point, val name: String, val tier: PredictionTier)

        val allSuitableRaces = mutableListOf<TrackblazerCandidate>()

        val scrollList = ScrollList.create(game)
        if (scrollList != null) {
            MessageLog.i(TAG, "[RACE] Scanning the whole race list for suitable Trackblazer races...")
            val entryStarMatches = mutableMapOf<Int, List<StarMatch>>()
            scrollList.process(
                // Hard cap (10s) as a backstop against pathological lists.
                maxTimeMs = 10000,
                keyExtractor = { entry ->
                    val entryAnchors = findPredictionAnchors(includeSingles = allowSingles, sourceBitmap = entry.bitmap, region = intArrayOf(0, 0, 0, 0))
                    val matches =
                        entryAnchors.map { anchor ->
                            val screenPoint = Point(entry.bbox.x + anchor.location.x, entry.bbox.y + anchor.location.y)
                            StarMatch(anchor.location, game.imageUtils.extractRaceName(screenPoint), anchor.tier)
                        }
                    if (matches.isNotEmpty()) entryStarMatches[entry.index] = matches
                    if (matches.isEmpty()) null else matches.joinToString("|") { it.name }
                },
            ) { _, entry ->
                // ScrollList.process calls keyExtractor only for overlap detection on later pages, so compute matches inline on a cache miss to keep first-page races.
                val matchesForEntry: List<StarMatch> =
                    entryStarMatches[entry.index] ?: run {
                        val entryAnchors = findPredictionAnchors(includeSingles = allowSingles, sourceBitmap = entry.bitmap, region = intArrayOf(0, 0, 0, 0))
                        val inlineMatches =
                            entryAnchors.map { anchor ->
                                val screenPoint = Point(entry.bbox.x + anchor.location.x, entry.bbox.y + anchor.location.y)
                                StarMatch(anchor.location, game.imageUtils.extractRaceName(screenPoint), anchor.tier)
                            }
                        if (inlineMatches.isNotEmpty()) entryStarMatches[entry.index] = inlineMatches
                        inlineMatches
                    }
                for (sm in matchesForEntry) {
                    val predictionLocation = sm.location
                    // Check for Rival status on the entry's bitmap using relative coordinates.
                    val rivalBitmap =
                        game.imageUtils.createSafeBitmap(
                            entry.bitmap,
                            game.imageUtils.relX(predictionLocation.x, -165),
                            game.imageUtils.relY(predictionLocation.y, -165),
                            game.imageUtils.relWidth(340),
                            game.imageUtils.relHeight(80),
                            "findSuitableTrackblazerRace rival scan",
                        )
                    val rivalFound =
                        rivalBitmap != null &&
                            LabelRivalRacer.check(
                                game.imageUtils,
                                region = intArrayOf(0, 0, 0, 0),
                                sourceBitmap = rivalBitmap,
                            )

                    if (game.debugMode) {
                        game.imageUtils.saveBitmap(rivalBitmap, "rival_scan_${predictionLocation.x}_${predictionLocation.y}")
                    }

                    val screenPoint = Point(entry.bbox.x + predictionLocation.x, entry.bbox.y + predictionLocation.y)
                    val detectedName = sm.name
                    val matches = lookupRaceInDatabase(campaign.date.day, detectedName)
                    // Capture this row's lookup provenance before a later row overwrites lastLookupTier.
                    val rowLookupTier = lastLookupTier
                    val rowMatchCount = matches.size

                    for (race in matches) {
                        var isSuitable = false
                        val reasons = mutableListOf<String>()

                        // Set Rival status on the race object.
                        race.isRival = rivalFound

                        if (bFanEmergencyActive) {
                            // Fan emergency admits any race regardless of grade — fans are the point.
                            isSuitable = true
                        } else if (sm.tier == PredictionTier.SINGLE) {
                            // Single-star matches exist only when allowSingles admitted them; sorting keeps them below double-stars. For the Result-Pts case (not force-racing) require good aptitude so
                            // winnable races are entered, not poor-aptitude ones that burn energy for nothing.
                            isSuitable = if (hasInsufficientGoalRacePtsRequirement && !enableForceRacing) checkRaceAptitudeMatch(race) else true
                        } else if (campaign.date.year == DateYear.JUNIOR) {
                            // Junior Year: G1, G2, or G3 with double predictions.
                            if (listOf(RaceGrade.G1, RaceGrade.G2, RaceGrade.G3).contains(race.grade)) {
                                isSuitable = true
                            } else {
                                reasons.add("Junior Year: Grade ${race.grade} is not G1, G2, or G3")
                            }
                        } else {
                            // Classic/Senior Year: Allow extra races if there's a G1, G2, or G3 race when the consecutive race counter is 3 or above.
                            if (consecutiveRaceCount >= 3) {
                                if (listOf(RaceGrade.G1, RaceGrade.G2, RaceGrade.G3).contains(race.grade)) {
                                    isSuitable = true
                                } else {
                                    reasons.add("Consecutive races >= 3: Grade ${race.grade} is not G1, G2, or G3")
                                }
                            } else {
                                // If consecutive race count < 3, all races are suitable if they have double predictions.
                                isSuitable = true
                            }
                        }

                        if (isSuitable) {
                            allSuitableRaces.add(TrackblazerCandidate(screenPoint, race, detectedName, rivalFound, sm.tier, rowLookupTier, rowMatchCount))
                            sb.appendLine("\n- Found Suitable Race: \"${race.name}\" (${race.grade}) Rival: $rivalFound Prediction: ${sm.tier}")
                        } else {
                            sb.appendLine("\n- Ignored Race: \"${race.name}\" (${race.grade}). Reason: ${reasons.joinToString(", ")}")
                        }
                    }
                }
                false // Continue scanning all pages.
            }
        } else {
            MessageLog.w(TAG, "[WARN] findSuitableTrackblazerRace:: Failed to create ScrollList. Falling back to single-page detection.")
            val sourceBitmap = game.imageUtils.getSourceBitmap()
            val fallbackAnchors = findPredictionAnchors(includeSingles = allowSingles, sourceBitmap = sourceBitmap)
            for (fallbackAnchor in fallbackAnchors) {
                val location = fallbackAnchor.location
                // Check for Rival status.
                val rivalBitmap =
                    game.imageUtils.createSafeBitmap(
                        sourceBitmap,
                        game.imageUtils.relX(location.x, -165),
                        game.imageUtils.relY(location.y, -165),
                        game.imageUtils.relWidth(320),
                        game.imageUtils.relHeight(80),
                        "findSuitableTrackblazerRace rival fallback",
                    )
                val rivalFound =
                    rivalBitmap != null &&
                        LabelRivalRacer.check(
                            game.imageUtils,
                            region = intArrayOf(0, 0, 0, 0),
                            sourceBitmap = rivalBitmap,
                        )

                if (game.debugMode) {
                    game.imageUtils.saveBitmap(rivalBitmap, "rival_fallback_${location.x}_${location.y}")
                }

                val detectedName = game.imageUtils.extractRaceName(location)
                val matches = lookupRaceInDatabase(campaign.date.day, detectedName)
                val rowLookupTier = lastLookupTier
                val rowMatchCount = matches.size

                for (race in matches) {
                    var isSuitable = false
                    val reasons = mutableListOf<String>()

                    // Set Rival status on the race object.
                    race.isRival = rivalFound

                    if (bFanEmergencyActive) {
                        isSuitable = true
                    } else if (fallbackAnchor.tier == PredictionTier.SINGLE) {
                        // Same aptitude-gated admission as the scroll-scan path.
                        isSuitable = if (hasInsufficientGoalRacePtsRequirement && !enableForceRacing) checkRaceAptitudeMatch(race) else true
                    } else if (campaign.date.year == DateYear.JUNIOR) {
                        if (listOf(RaceGrade.G1, RaceGrade.G2, RaceGrade.G3).contains(race.grade)) {
                            isSuitable = true
                        } else {
                            reasons.add("Junior Year: Grade ${race.grade} is not G1, G2, or G3")
                        }
                    } else {
                        if (consecutiveRaceCount >= 3) {
                            if (listOf(RaceGrade.G1, RaceGrade.G2, RaceGrade.G3).contains(race.grade)) {
                                isSuitable = true
                            } else {
                                reasons.add("Consecutive races >= 3: Grade ${race.grade} is not G1, G2, or G3")
                            }
                        } else {
                            isSuitable = true
                        }
                    }

                    if (isSuitable) {
                        allSuitableRaces.add(TrackblazerCandidate(location, race, detectedName, rivalFound, fallbackAnchor.tier, rowLookupTier, rowMatchCount))
                    }
                }
            }
        }

        val winner = trackblazerWinner(allSuitableRaces)
        if (winner == null) {
            sb.appendLine("\nSummary: No suitable races found after analysis.")
            sb.appendLine("================================================")
            MessageLog.v(TAG, sb.toString())
            return null
        }

        val winnerEnteredRace = selectTrackblazerRaceFact(allSuitableRaces, campaign.date.day) ?: return null

        sb.appendLine("\nSelected Race: ${winner.race.name} (${winner.race.grade}) Rival: ${winner.isRival} Prediction: ${winner.starTier}")
        sb.appendLine("================================================")
        MessageLog.v(TAG, sb.toString())

        // Second pass to scroll to and return the winner's current clickable point.
        return if (scrollList != null) {
            MessageLog.i(TAG, "[RACE] Scrolling to selected race: \"${winner.race.name}\"...")
            var finalWinnerPoint: Point? = null
            scrollList.process { _, entry ->
                val entryAnchors = findPredictionAnchors(includeSingles = allowSingles, sourceBitmap = entry.bitmap, region = intArrayOf(0, 0, 0, 0))
                for (entryAnchor in entryAnchors) {
                    val screenPoint = Point(entry.bbox.x + entryAnchor.location.x, entry.bbox.y + entryAnchor.location.y)
                    val name = game.imageUtils.extractRaceName(screenPoint)
                    val matches = lookupRaceInDatabase(campaign.date.day, name)

                    if (matches.any { it.name == winner.race.name }) {
                        if (game.debugMode) {
                            MessageLog.d(TAG, "[DEBUG] Found winner \"${winner.race.name}\" (Detected: \"$name\", Target: \"${winner.detectedName}\")")
                        }
                        finalWinnerPoint = screenPoint
                        return@process true
                    }
                }
                false
            }
            if (finalWinnerPoint != null) TrackblazerRaceSelection(finalWinnerPoint, winner.race, winnerEnteredRace) else null
        } else {
            TrackblazerRaceSelection(winner.point, winner.race, winnerEnteredRace)
        }
    }

    // //////////////////////////////////////////////////////////////////////////////////////////////////
    // //////////////////////////////////////////////////////////////////////////////////////////////////

    /**
     * Orchestrates the handling of various race events, including mandatory and extra races.
     *
     * @param isScheduledRace True if a race is currently scheduled, false otherwise.
     * @return True if a race event was handled successfully, false otherwise.
     */
    fun handleRaceEvents(isScheduledRace: Boolean = false): Boolean {
        // Preserve a pre-selected race's grade and staged line only when a caller explicitly staged
        // it right before entering on the Race List; an un-staged Race List entry must clear any
        // prior race's lastRaceGrade so it cannot authorize a G1-only Carat purchase.
        val atRaceList = ButtonRace.check(game.imageUtils)
        val preservePreselected = atRaceList && preselectedRaceStaged
        preselectedRaceStaged = false
        resetAttemptStateForHandleRaceEvents(attemptState, preservePreselected = preservePreselected)
        preserveRetriesOnNextStandaloneRun = false
        if (!preservePreselected) {
            pendingRaceLine = null
        }
        MessageLog.v(TAG, "\n********************")
        MessageLog.v(TAG, "[RACE] Starting Racing process on ${campaign.date}.")

        // A requirement turn skips the eligibility check, so the countdown that gates graded-goal single-star admission is read here, on the main screen.
        val minimumGrade = goalMinimumGrade
        if (!atRaceList && minimumGrade != null) {
            val turnsRemaining = refreshGoalDeadline()
            val label = goalGradeLabel(minimumGrade)
            MessageLog.i(TAG, "[RACE] $label goal countdown: $turnsRemaining turn(s) left (single-star $label rows admitted: $admitsGoalSingleStarRows).")
        }

        // If the races button exists AND is disabled, we can exit early since we know that we're at the home screen and the bot cannot race.
        if (racesButton.checkDisabled(game.imageUtils) == true) {
            MessageLog.v(TAG, "[RACE] Races are locked. Canceling the racing process and doing something else.")
            clearRacingRequirementFlags()
            MessageLog.v(TAG, "********************")
            return false
        }

        // If there are no races available, cancel the racing process.
        if (LabelThereAreNoRacesToCompeteIn.check(game.imageUtils)) {
            MessageLog.v(TAG, "[RACE] There are no races to compete in. Canceling the racing process and doing something else.")
            MessageLog.v(TAG, "********************")
            // Clear requirement flags since we cannot proceed with racing.
            clearRacingRequirementFlags()
            return false
        }

        // First, check if there is a mandatory or an extra race available. If so, head into the Race Selection screen.
        // Note: If there is a mandatory race, the bot would be on the Home screen.
        // Otherwise, it would have found itself at the Race Selection screen already (by way of the insufficient fans popup).
        val loc: Point? = IconRaceDayRibbon.find(game.imageUtils).first
        if (loc != null) {
            tapRaceDayButton(loc)
            game.wait(0.5, skipWaitingForLoading = true)
            // Check for the consecutive race dialog before proceeding.
            campaign.handleDialogs(args = mapOf("overrideIgnoreConsecutiveRaceWarning" to true))
            return handleMandatoryRace()
        } else if (!campaign.trainee.bHasCompletedMaidenRace && !isScheduledRace && racesButton.click(game.imageUtils)) {
            game.wait(1.0, skipWaitingForLoading = true)
            // Check for the consecutive race dialog before proceeding.
            campaign.handleDialogs(args = mapOf("overrideIgnoreConsecutiveRaceWarning" to true))
            return handleMaidenRace()
        } else if ((!campaign.date.bIsPreDebut && racesButton.click(game.imageUtils)) || isScheduledRace) {
            var overrideIgnore = false
            if (isScheduledRace || fanRequirementForcesRace || hasTrophyRequirement || hasInsufficientGoalRacePtsRequirement) {
                MessageLog.v(TAG, "[RACE] Racing requirement is active. Ignoring consecutive race warning.")
                overrideIgnore = true
            }
            game.wait(0.5, skipWaitingForLoading = true)
            // Check for the consecutive race dialog before proceeding.
            val result: DialogHandlerResult =
                campaign.handleDialogs(
                    args =
                        mapOf(
                            "overrideIgnoreConsecutiveRaceWarning" to overrideIgnore,
                            "isScheduledRace" to isScheduledRace,
                            "isMandatoryRace" to (isScheduledRace || fanRequirementForcesRace || hasTrophyRequirement || hasInsufficientGoalRacePtsRequirement),
                        ),
                )
            if (result is DialogHandlerResult.Handled &&
                result.dialog.name == "consecutive_race_warning" &&
                !(overrideIgnore || enableForceRacing || ignoreConsecutiveRaceWarning)
            ) {
                MessageLog.v(TAG, "[RACE] Consecutive race warning but conditions dictate to not race. Skipping...")
                return false
            }
            return handleExtraRace(isScheduledRace = isScheduledRace)
        } else if (ButtonRace.check(game.imageUtils)) {
            MessageLog.v(TAG, "[RACE] The bot is already at the Race List screen and a race has already been selected.")
            return handleSelectedRace()
        } else if (ButtonChangeRunningStyle.check(game.imageUtils)) {
            MessageLog.i(TAG, "[RACE] The bot is currently sitting on the race screen. Most likely here for a scheduled race.")
            return handleStandaloneRace()
        }

        // Clear requirement flags if no race selection buttons were found.
        clearRacingRequirementFlags()
        MessageLog.v(TAG, "********************")
        return false
    }

    fun handleStandaloneRace(): Boolean {
        MessageLog.v(TAG, "\n********************")
        MessageLog.v(TAG, "[RACE] Starting Standalone Racing process...")
        logPlainRace(null, null, 0, PLAIN_OPEN_RACE_REASON)

        // Restore any matching active race attempt before entering the loop so a same-process
        // stall restart keeps per-race retries and goal/finale identity, while an unknown manual
        // paddock handoff leaves hasActiveRaceContext false and still fails closed on Try Again.
        restoreActiveRaceAttemptIfPresent(preserveOnNextStandalone = true)

        // Skip the race if possible, otherwise run it manually.
        val raceCompleted = runRaceWithRetries()
        val resultsFinalized = if (raceCompleted) finalizeRaceResults() else false
        val succeeded = raceCompleted && resultsFinalized

        if (!succeeded) {
            MessageLog.w(
                TAG,
                "[WARN] handleStandaloneRace:: Race did not complete cleanly (raceCompleted=$raceCompleted, resultsFinalized=$resultsFinalized). Reporting failure.",
            )
            MessageLog.v(TAG, "********************")
            return false
        }

        // Completed via the standalone entry tail with no source-proven selected identity.
        campaign.recordEnteredRace(EnteredRace(campaign.date.day, EnteredRaceResolution.UNRESOLVED, EnteredRacePath.STANDALONE))
        MessageLog.v(TAG, "[RACE] Racing process for Standalone Race is completed. Grade: ${lastRaceGrade ?: "Standalone"}")
        MessageLog.v(TAG, "********************")
        return true
    }

    /**
     * Handles a race that has already been selected, usually via custom racing logic.
     *
     * @return True if the race was completed successfully, false otherwise.
     */
    private fun handleSelectedRace(): Boolean {
        MessageLog.v(TAG, "[RACE] Starting process for a race that is already selected.")
        logPendingRaceLine(PLAIN_OPEN_RACE_REASON)

        // Confirm the selection and the resultant popup and then wait for the game to load.
        if (!ButtonRace.click(game.imageUtils, tries = 30)) {
            MessageLog.w(TAG, "[WARN] handleSelectedRace:: Failed to click the Race button. Aborting selected race.")
            MessageLog.v(TAG, "********************")
            return false
        }
        game.wait(1.0)
        ButtonRace.click(game.imageUtils, tries = 10)
        game.wait(2.0)

        game.waitForLoading()

        // Skip the race if possible, otherwise run it manually.
        beginActiveRaceAttempt(runningGoalRace = false, finaleSeason = campaign.date.bIsFinaleSeason, extraRaceIsGoal = false)
        val raceCompleted = runRaceWithRetries()
        val resultsFinalized = if (raceCompleted) finalizeRaceResults(isExtra = true) else false
        val succeeded = raceCompleted && resultsFinalized

        if (!succeeded) {
            MessageLog.w(
                TAG,
                "[WARN] handleSelectedRace:: Race did not complete cleanly (raceCompleted=$raceCompleted, resultsFinalized=$resultsFinalized). Leaving nextSmartRaceDay intact and reporting failure.",
            )
            MessageLog.v(TAG, "********************")
            return false
        }

        // Clear the next smart race day tracker since we just completed a race.
        nextSmartRaceDay = null

        // Completed via the already-selected tail. A scenario that entered a known race through here
        // (Trackblazer) overwrites this weaker identity after super returns; the base fact is unresolved.
        campaign.recordEnteredRace(EnteredRace(campaign.date.day, EnteredRaceResolution.UNRESOLVED, EnteredRacePath.STANDALONE))
        MessageLog.v(TAG, "[RACE] Racing process for already selected race is completed. Grade: ${lastRaceGrade ?: "OP"}")
        MessageLog.v(TAG, "********************")
        return true
    }

    /**
     * Taps the race-day button on the main screen to open the race list.
     *
     * Taps 100px below the race-day ribbon, which is not clickable itself. The ribbon location is re-found when it is not supplied.
     *
     * @param ribbonLocation The already-found race-day ribbon location, or null to look for it here.
     */
    private fun tapRaceDayButton(ribbonLocation: Point? = null) {
        val loc: Point = ribbonLocation ?: IconRaceDayRibbon.find(game.imageUtils).first ?: return
        game.tap(loc.x, loc.y + 100, IconRaceDayRibbon.template.path, ignoreWaiting = true)
    }

    /**
     * Handles the process for a mandatory race.
     *
     * @return True if the mandatory race process was completed successfully, false otherwise.
     */
    private fun handleMandatoryRace(): Boolean {
        MessageLog.v(TAG, "[RACE] Starting process for handling a mandatory race.")

        // Strongest identity resolved for this mandatory race; null until the lookup resolves something.
        var enteredRaceFact: EnteredRace? = null
        var mandatoryRaceName: String? = null

        if (enableStopOnMandatoryRace) {
            MessageLog.v(TAG, "********************")
            detectedMandatoryRaceCheck = true
            return false
        }

        // The caller already tapped the race-day button, but that tap gets swallowed while the turn's intro animation is still playing.
        // Everything below reads the race list, so re-tap until it factually opens instead of running the mandatory flow against the main screen.
        for (attempt in 1..3) {
            if (ButtonRaceListFullStats.check(game.imageUtils, tries = 10)) break
            MessageLog.i(TAG, "[RACE] The race list has not opened yet (attempt $attempt/3). Tapping the race-day button again.")
            tapRaceDayButton()
        }

        // A goal race day opens straight from training without the Main screen's date read, so the stored date is still the previous turn. Read it
        // from the race list so the lookup, its grade and the recorded race belong to the race run. Finale days are dated on the Main screen and the
        // race list does not name the finale round, so a read there could only move the date back.
        val lastMainScreenTurn = campaign.date.day
        val raceListDateRead =
            refreshMandatoryRaceListDate(
                isFinaleSeason = campaign.date.bIsFinaleSeason,
                updateDate = { campaign.updateDate(isOnMainScreen = false) },
                readUpdateSucceeded = { campaign.date.lastUpdateSucceeded },
                onReadFailed = { MessageLog.w(TAG, "[RACE] The race list date was not read. Using turn $lastMainScreenTurn from the last Main screen.") },
            )
        campaign.checkConfiguredTurnStops(dateReadFresh = raceListDateRead)

        // For Finale races, manually set the grade and fans.
        if (campaign.date.bIsFinaleSeason) {
            finaleGradeAndFans(game.scenario, campaign.date.bIsFinaleSeason, campaign.date.day)?.let { (grade, fans) ->
                lastRaceGrade = grade
                lastRaceFans = fans
            }
        }

        // OCR the mandatory race name so lastRaceGrade is known; without it the alarm-clock policies (G1Only / G1AndFinale) silently decline on the races where they matter most.
        if (lastRaceGrade == null) {
            // Anchor on any tier: a weak trainee's mandatory race can show a single-star prediction.
            val predictionAnchors = findPredictionAnchors(includeSingles = true)
            if (predictionAnchors.isNotEmpty()) {
                val raceName = game.imageUtils.extractRaceName(predictionAnchors[0].location)
                val raceDataList = narrowToGoalRace(lookupRaceInDatabase(campaign.date.day, raceName), goalRaceNamesForTurn(campaign.date.day))
                // Capture identity from the same lookup (turn-scoped) without copying its [0] grade flatten.
                enteredRaceFact = enteredRaceFromLookup(EnteredRacePath.MANDATORY_GOAL, campaign.date.day, raceDataList)
                mandatoryRaceName = plainRaceNames(raceDataList)
                if (raceDataList.isNotEmpty()) {
                    val (grade, fans) = sharedGradeAndFans(raceDataList)
                    lastRaceGrade = grade
                    if (lastRaceFans == 0 && fans != null) lastRaceFans = fans
                    if (raceDataList.size == 1) {
                        MessageLog.i(TAG, "[RACE] Detected mandatory race \"${raceDataList[0].name}\" (Grade: $grade).")
                    } else {
                        MessageLog.i(TAG, sharedCourseNote(raceDataList, grade))
                    }
                } else {
                    MessageLog.w(TAG, "[RACE] Prediction icon found but race lookup failed (OCR read \"$raceName\"). Race grade stays unknown.")
                }
            } else {
                MessageLog.i(TAG, "[RACE] No prediction icon found on mandatory race screen. Race grade stays unknown.")
            }
        }

        // Let the campaign handle any pre-race logic (e.g. using race items in Trackblazer).
        campaign.onScheduledRacePrepScreen()

        logPlainRace(mandatoryRaceName, lastRaceGrade, lastRaceFans, plainGoalRaceReason(campaign.date.day, game.scenario))

        // If there is a popup warning about racing too many times, confirm the popup to continue as this is a mandatory race.
        if (ButtonOk.click(game.imageUtils, region = game.imageUtils.regionMiddle)) {
            game.wait(2.0)
        }

        MessageLog.v(TAG, "[RACE] Confirming the mandatory race selection.")
        ButtonRace.click(game.imageUtils, tries = 3)
        game.wait(1.0)
        MessageLog.i(TAG, "[RACE] Confirming any popup from the mandatory race selection.")
        ButtonRace.click(game.imageUtils, tries = 3)
        game.wait(2.0)

        game.waitForLoading()

        // Skip the race if possible, otherwise run it manually. Mandatory races retry toward 1st.
        bRunningGoalRace = true
        beginActiveRaceAttempt(runningGoalRace = true, finaleSeason = campaign.date.bIsFinaleSeason)
        val (raceCompleted, resultsFinalized) =
            try {
                val completed = runRaceWithRetries()
                completed to if (completed) finalizeRaceResults() else false
            } finally {
                bRunningGoalRace = false
                bRunningFinaleRace = false
            }
        val succeeded = raceCompleted && resultsFinalized

        if (!succeeded) {
            MessageLog.w(
                TAG,
                "[WARN] handleMandatoryRace:: Race did not complete cleanly (raceCompleted=$raceCompleted, resultsFinalized=$resultsFinalized). Reporting failure.",
            )
            MessageLog.v(TAG, "********************")
            return false
        }

        // Record the completed race; unresolved when no lookup named it (e.g. a finale race).
        campaign.recordEnteredRace(enteredRaceFact ?: EnteredRace(campaign.date.day, EnteredRaceResolution.UNRESOLVED, EnteredRacePath.MANDATORY_GOAL))
        MessageLog.v(TAG, "[RACE] Racing process for Mandatory Race is completed. Grade: ${lastRaceGrade ?: "Mandatory"}")
        MessageLog.v(TAG, "********************")
        return true
    }

    /**
     * Searches for and selects a maiden race from the race list.
     *
     * @return True if a maiden race was successfully selected, false otherwise.
     */
    private fun selectMaidenRace(): Boolean {
        // Get the bounding region of the race list.
        val raceListTopLeftBitmap: Bitmap? = IconScrollListTopLeft.template.getBitmap(game.imageUtils)
        if (raceListTopLeftBitmap == null) {
            MessageLog.e(TAG, "[ERROR] selectMaidenRace:: Failed to load IconScrollListTopLeft bitmap.")
            return false
        }

        val raceListBottomRightBitmap: Bitmap? = IconScrollListBottomRight.template.getBitmap(game.imageUtils)
        if (raceListBottomRightBitmap == null) {
            MessageLog.e(TAG, "[ERROR] selectMaidenRace:: Failed to load IconScrollListBottomRight bitmap.")
            return false
        }

        val raceListTopLeft: Point? = IconScrollListTopLeft.find(game.imageUtils).first
        if (raceListTopLeft == null) {
            MessageLog.e(TAG, "[ERROR] selectMaidenRace:: Failed to find top left corner of race list.")
            return false
        }
        val raceListBottomRight: Point? = IconScrollListBottomRight.find(game.imageUtils).first
        if (raceListBottomRight == null) {
            MessageLog.e(TAG, "[ERROR] selectMaidenRace:: Failed to find bottom right corner of race list.")
            return false
        }
        val x0 = (raceListTopLeft.x - (raceListTopLeftBitmap.width / 2)).toInt()
        val y0 = (raceListTopLeft.y - (raceListTopLeftBitmap.height / 2)).toInt()
        val x1 = (raceListBottomRight.x + (raceListBottomRightBitmap.width / 2)).toInt()
        val y1 = (raceListBottomRight.y + (raceListBottomRightBitmap.height / 2)).toInt()
        val bboxRaceList =
            BoundingBox(
                x = x0,
                y = y0,
                w = x1 - x0,
                h = y1 - y0,
            )

        // Smaller region used to detect double star icons in the race list.
        val bboxRaceListDoubleStars =
            BoundingBox(
                x = game.imageUtils.relX(bboxRaceList.x.toDouble(), 845),
                y = bboxRaceList.y,
                w = game.imageUtils.relWidth(45),
                h = bboxRaceList.h,
            )

        val bboxScrollBar =
            BoundingBox(
                x = game.imageUtils.relX(bboxRaceList.x.toDouble(), 1034),
                y = bboxRaceList.y,
                w = 10,
                h = bboxRaceList.h,
            )

        // The selected race in the race list has green brackets that overlap the scroll bar a bit.
        // Thus, we are really only interested in a single column of pixels on the right side of the scroll bar when checking for changes.
        val bboxScrollBarSingleColumn =
            BoundingBox(
                // Give ourselves a few pixels of buffer.
                x = bboxScrollBar.x + bboxScrollBar.w - 3,
                y = bboxScrollBar.y,
                w = 1,
                h = bboxScrollBar.h,
            )

        OwnUiForeground.waitForGame()
        // Scroll to top of list.
        game.gestureUtils.swipeCanonical(
            (bboxRaceList.x + (bboxRaceList.w / 2)).toFloat(),
            (bboxRaceList.y + (bboxRaceList.h / 2)).toFloat(),
            (bboxRaceList.x + (bboxRaceList.w / 2)).toFloat(),
            // High value here ensures we go all the way to top of list.
            (bboxRaceList.y + (bboxRaceList.h * 10)).toFloat(),
        )
        game.wait(0.1, skipWaitingForLoading = true)
        // Tap to prevent overscrolling. This location shouldn't select any races.
        game.tap(
            game.imageUtils.relX(bboxRaceList.x.toDouble(), 15).toDouble(),
            game.imageUtils.relY(bboxRaceList.y.toDouble(), 15).toDouble(),
            ignoreWaiting = true,
        )
        // Small delay for scrolling to stop.
        game.wait(0.1, skipWaitingForLoading = true)

        var bitmap: Bitmap
        var prevScrollBarBitmap: Bitmap? = null

        // Max time limit for the while loop to search for a valid race.
        val startTime: Long = System.currentTimeMillis()
        val maxTimeMs: Long = 10000

        // One-shot log guard for the single-star deferral below (the scan loop iterates pages).
        var bSingleStarDeferralLogged = false

        while (System.currentTimeMillis() - startTime < maxTimeMs) {
            bitmap = game.imageUtils.getSourceBitmap()
            val scrollBarBitmap: Bitmap? =
                game.imageUtils.createSafeBitmap(
                    bitmap,
                    bboxScrollBarSingleColumn.x,
                    bboxScrollBarSingleColumn.y,
                    bboxScrollBarSingleColumn.w,
                    bboxScrollBarSingleColumn.h,
                    "race list scrollbar right half bitmap",
                )
            if (scrollBarBitmap == null) {
                MessageLog.e(TAG, "[ERROR] selectMaidenRace:: Failed to createSafeBitmap for scrollbar.")
                return false
            }

            // If after scrolling the scrollbar hasn't changed, that means we've reached the end of the list.
            if (prevScrollBarBitmap != null && scrollBarBitmap.sameAs(prevScrollBarBitmap)) {
                Log.d(TAG, "[DEBUG] selectMaidenRace:: Scrollbar has not changed, reached end of list.")
                return false
            }

            prevScrollBarBitmap = scrollBarBitmap

            val locations: ArrayList<Point> =
                IconRaceListPredictionDoubleStar.findAll(
                    game.imageUtils,
                    region = bboxRaceListDoubleStars.toIntArray(),
                    confidence = 0.0,
                )

            if (!locations.isEmpty()) {
                Log.d(TAG, "[DEBUG] selectMaidenRace:: Found double predictions at (${locations.first().x}, ${locations.first().y}).")
                game.tap(
                    locations.first().x,
                    locations.first().y,
                    IconRaceListPredictionDoubleStar.template.path,
                    ignoreWaiting = true,
                )
                return true
            }

            // Goal-deadline fallback: with the next goal (typically Make Debut) due within the emergency window and no double-star maiden visible, take a single-star one. Tiered, not unconditional:
            // an unguarded fallback lost four single-star maidens back-to-back while energy drained, since a single-star prediction forecasts a loss. With slack, defer to rest/train;
            // race only when forced (last turn) or energy allows (1-2 turns left: 30%; otherwise 50%).
            if (bGoalDeadlineNear) {
                val bSingleStarJustified: Boolean =
                    when {
                        goalDeadlineTurnsRemaining <= 0 -> true
                        goalDeadlineTurnsRemaining <= 2 -> campaign.trainee.energy >= 30
                        else -> campaign.trainee.energy >= 50
                    }
                if (bSingleStarJustified) {
                    val singleLocations: ArrayList<Point> =
                        IconRaceListPredictionSingleStar.findAll(
                            game.imageUtils,
                            region = bboxRaceListDoubleStars.toIntArray(),
                            confidence = 0.0,
                        )
                    if (!singleLocations.isEmpty()) {
                        MessageLog.i(TAG, "[RACE] Goal deadline near and no double-star maiden found. Selecting a single-star maiden race.")
                        game.tap(
                            singleLocations.first().x,
                            singleLocations.first().y,
                            IconRaceListPredictionSingleStar.template.path,
                            ignoreWaiting = true,
                        )
                        return true
                    }
                } else if (!bSingleStarDeferralLogged) {
                    bSingleStarDeferralLogged = true
                    MessageLog.w(
                        TAG,
                        "[RACE] Only single-star maidens available at ${campaign.trainee.energy}% energy with $goalDeadlineTurnsRemaining turn(s) of slack. Deferring to rest/train so the prediction can improve.",
                    )
                }
            }

            OwnUiForeground.waitForGame()
            // Longer swipe duration prevents overscrolling. Swipe up ~one entry (each is ~200px tall
            // with a 30px gap). Shorter durations overscroll; longer durations scroll less than the
            // pixel amount specified, so we use 500px to counter that.
            game.gestureUtils.swipeCanonical(
                (bboxRaceList.x + (bboxRaceList.w / 2)).toFloat(),
                (bboxRaceList.y + (bboxRaceList.h / 2)).toFloat(),
                (bboxRaceList.x + (bboxRaceList.w / 2)).toFloat(),
                ((bboxRaceList.y + (bboxRaceList.h / 2)) - 500).toFloat(),
                duration = 500,
            )
            game.wait(0.1, skipWaitingForLoading = true)
            // Tap to prevent overscrolling. This location shouldn't select any races.
            game.tap(
                game.imageUtils.relX(bboxRaceList.x.toDouble(), 15).toDouble(),
                game.imageUtils.relY(bboxRaceList.y.toDouble(), 15).toDouble(),
                ignoreWaiting = true,
            )
            game.wait(0.5, skipWaitingForLoading = true)
        }

        return false
    }

    /**
     * Handles the process for a maiden race.
     *
     * @return True if the maiden race process was completed successfully, false otherwise.
     */
    private fun handleMaidenRace(): Boolean {
        MessageLog.v(TAG, "[RACE] Starting process for handling a maiden race.")

        if (!ButtonRaceListFullStats.check(game.imageUtils, tries = 30)) {
            MessageLog.e(TAG, "[ERROR] handleMaidenRace:: Not at race list screen. Aborting racing...")
            // Clear requirement flags since we cannot proceed with racing.
            clearRacingRequirementFlags()
            return false
        }

        if (IconRaceListMaidenPill.check(game.imageUtils)) {
            MessageLog.i(TAG, "[RACE] Detected maiden races in race list.")
            if (selectMaidenRace()) {
                MessageLog.v(TAG, "[RACE] Found maiden race with good aptitudes. Racing...")
            } else {
                MessageLog.v(TAG, "[RACE] Could not find any maiden races with good aptitudes. Aborting racing...")
                ButtonBack.click(game.imageUtils)
                // Leave bHasCheckedForMaidenRaceToday unset so a later turn retries this transient failure.
                return false
            }
        } else {
            // No maiden races available on this day. Check for extra races instead.
            MessageLog.v(TAG, "[RACE] No maiden races available on this day. Checking for extra races instead...")
            campaign.bHasCheckedForMaidenRaceToday = true
            return handleExtraRace()
        }

        // Confirm the selection and the resultant popup and then wait for the game to load.
        ButtonRace.click(game.imageUtils)
        game.wait(game.dialogWaitDelay)
        val result: DialogHandlerResult = campaign.handleDialogs()
        if (result !is DialogHandlerResult.Handled || result.dialog.name != "race_details") {
            Log.w(TAG, "[WARN] handleMaidenRace:: Failed to handle dialogs. Aborting racing...")
            // Navigate back so the bot is not stranded on the race confirmation screen.
            ButtonBack.click(game.imageUtils)
            game.wait(0.5)
            return false
        }
        game.wait(2.0)
        logPlainRace(null, lastRaceGrade ?: RaceGrade.MAIDEN, lastRaceFans, PLAIN_MAIDEN_REASON)

        // Skip the race if possible, otherwise run it manually.
        beginActiveRaceAttempt(runningGoalRace = false, finaleSeason = false, grade = lastRaceGrade ?: RaceGrade.MAIDEN)
        val raceCompleted = runRaceWithRetries()
        val resultsFinalized = if (raceCompleted) finalizeRaceResults(isExtra = true) else false
        val succeeded = raceCompleted && resultsFinalized

        if (!succeeded) {
            MessageLog.w(
                TAG,
                "[WARN] handleMaidenRace:: Race did not complete cleanly (raceCompleted=$raceCompleted, resultsFinalized=$resultsFinalized). Leaving bHasCheckedForMaidenRaceToday unset so a subsequent turn can retry.",
            )
            MessageLog.v(TAG, "********************")
            return false
        }

        // Clear the next smart race day tracker since we just completed a race.
        nextSmartRaceDay = null

        // The maiden path knows only the current turn, not a catalog race name.
        campaign.recordEnteredRace(EnteredRace(campaign.date.day, EnteredRaceResolution.UNRESOLVED, EnteredRacePath.MAIDEN))
        MessageLog.v(TAG, "[RACE] Racing process for Maiden Race is completed. Grade: ${lastRaceGrade ?: "Maiden"}")
        MessageLog.v(TAG, "********************")
        campaign.bHasCheckedForMaidenRaceToday = true
        return true
    }

    /**
     * Handles the process for an extra race, including smart and standard racing logic.
     *
     * @param isScheduledRace True if an extra race is currently scheduled, false otherwise.
     * @return True if the extra race process was completed successfully, false otherwise.
     */
    private fun handleExtraRace(isScheduledRace: Boolean = false): Boolean {
        MessageLog.v(TAG, "[RACE] Starting process for handling a extra race${if (isScheduledRace) " (scheduled)" else ""}.")

        // Drop any target the previous extra-race attempt staged; only this attempt's selection counts.
        stagedExtraRaceEntry = null
        pendingRaceLine = null
        var scheduledEntry: EnteredRace? = null
        var scheduledRaceName: String? = null
        var extraRaceIsGoal: Boolean? = false

        // If there is a scheduled race pending, proceed to run it immediately.
        if (!isScheduledRace) {
            // Check for mandatory racing plan mode before any screen detection.
            // Bypass this check if a fan or trophy requirement is active.
            val (_, mandatoryExtraRaceData) =
                if (fanRequirementForcesRace || hasTrophyRequirement || hasInsufficientGoalRacePtsRequirement) {
                    Pair(null, null)
                } else {
                    findMandatoryExtraRaceForCurrentTurn()
                }

            if (mandatoryExtraRaceData != null) {
                // Check if aptitudes match (both track surface and distance must be B or greater) for double predictions.
                val aptitudesMatch = checkRaceAptitudeMatch(mandatoryExtraRaceData)
                if (!aptitudesMatch) {
                    // Get the trainee's aptitude for this race's track surface/distance.
                    val trackSurfaceAptitude: Aptitude = campaign.trainee.checkTrackSurfaceAptitude(mandatoryExtraRaceData.trackSurface)
                    val trackDistanceAptitude: Aptitude = campaign.trainee.checkTrackDistanceAptitude(mandatoryExtraRaceData.trackDistance)
                    MessageLog.v(
                        TAG,
                        "[RACE] Mandatory extra race \"${mandatoryExtraRaceData.name}\" aptitudes don't match requirements (TrackSurface: $trackSurfaceAptitude, TrackDistance: $trackDistanceAptitude). Both must be B or greater.",
                    )
                    return false
                } else {
                    MessageLog.v(TAG, "[RACE] Mandatory extra race \"${mandatoryExtraRaceData.name}\" aptitudes match requirements. Proceeding to navigate to the Extra Races screen.")
                }
            }

            // Check for the consecutive race dialog before proceeding.
            val overrideIgnore: Boolean = isScheduledRace || enableForceRacing || enableMandatoryRacingPlan || hasInsufficientGoalRacePtsRequirement
            val result: DialogHandlerResult = campaign.handleDialogs(args = mapOf("overrideIgnoreConsecutiveRaceWarning" to overrideIgnore))
            if (result is DialogHandlerResult.Handled &&
                result.dialog.name == "consecutive_race_warning" &&
                !overrideIgnore
            ) {
                MessageLog.v(TAG, "[RACE] Consecutive race warning but conditions dictate to not race. Skipping...")
                return false
            }

            // Check for the existence of the extra race list button.
            val statusLocation = ButtonRaceListFullStats.find(game.imageUtils, tries = 30).first
            if (statusLocation == null) {
                MessageLog.e(TAG, "[ERROR] handleExtraRace:: Unable to determine existence of list of extra races. Canceling the racing process and doing something else.")
                // Clear requirement flags since we cannot proceed with racing.
                clearRacingRequirementFlags()
                MessageLog.v(TAG, "********************")
                return false
            }

            val maxCount = LabelRaceSelectionFans.findAll(game.imageUtils).size
            if (maxCount == 0) {
                // If there is a fan/trophy/goal pts requirement but no races available, reset the flags and proceed with training to advance the day.
                if (fanRequirementForcesRace || hasTrophyRequirement || hasInsufficientGoalRacePtsRequirement) {
                    MessageLog.v(TAG, "[RACE] Requirement detected but no extra races available. Clearing requirement flags and proceeding with training to advance the day.")
                } else {
                    MessageLog.e(TAG, "[ERROR] handleExtraRace:: Was unable to find any extra races to select. Canceling the racing process and doing something else.")
                }
                // Always clear requirement flags when no races are available.
                clearRacingRequirementFlags()
                MessageLog.v(TAG, "********************")
                return false
            } else {
                MessageLog.i(TAG, "[RACE] There are $maxCount extra race options currently on screen.")
            }

            if (fanRequirementForcesRace) MessageLog.v(TAG, "[RACE] Fan requirement criteria detected. This race must be completed to meet the requirement.")
            if (hasInsufficientGoalRacePtsRequirement) MessageLog.v(TAG, "[RACE] Goal race result pts requirement criteria detected. This race must be completed to meet the requirement.")
            if (hasTrophyRequirement) {
                val selectable = goalMinimumGrade?.let { "Only ${goalGradeLabel(it)} races will be selected" } ?: "Any race can be selected"
                MessageLog.v(TAG, "[RACE] Trophy requirement with $goalCriteriaDescription detected. $selectable to meet the requirement.")
            }

            // Determine whether to use smart racing with user-selected races or standard racing.
            val useSmartRacing =
                usesSmartRacing(
                    fanOrGoalPtsRequirement = fanRequirementForcesRace || hasInsufficientGoalRacePtsRequirement,
                    hasTrophyRequirement = hasTrophyRequirement,
                    hasMandatoryPlannedRace = mandatoryExtraRaceData != null,
                    fanEmergency = bFanEmergencyActive,
                    enableRacingPlan = enableRacingPlan,
                    enableFarmingFans = enableFarmingFans,
                    enableForceRacing = enableForceRacing,
                    isJuniorYear = campaign.date.year == DateYear.JUNIOR,
                )

            val success =
                if (useSmartRacing) {
                    if (mandatoryExtraRaceData != null) {
                        MessageLog.v(TAG, "[RACE] Searching the list for planned race \"${mandatoryExtraRaceData.name}\" by name for Year ${campaign.date.year}.")
                    } else {
                        MessageLog.v(TAG, "[RACE] Using smart racing for Year ${campaign.date.year}.")
                    }
                    processSmartRacing(mandatoryExtraRaceData)
                } else {
                    // Use the standard racing logic.
                    // If needed, print the reason(s) to why the smart racing logic was not started.
                    if (enableRacingPlan && !fanRequirementForcesRace && !hasTrophyRequirement) {
                        MessageLog.i(TAG, "[RACE] Smart racing conditions not met due to current settings, using traditional racing logic...")
                        MessageLog.i(TAG, "[RACE] Reason: One or more conditions failed:")
                        if (campaign.date.year != DateYear.JUNIOR) {
                            if (!enableFarmingFans) MessageLog.i(TAG, "[RACE]   - enableFarmingFans is false")
                            if (enableForceRacing) MessageLog.i(TAG, "[RACE]   - enableForceRacing is true")
                        } else {
                            MessageLog.i(TAG, "[RACE]   - It is currently the Junior Year.")
                        }
                    }

                    processStandardRacing()
                }

            if (!success) {
                // Clear requirement flags if race selection failed.
                Log.w(TAG, "[WARN] handleExtraRace:: Failed to select a race. Aborting racing...")
                clearRacingRequirementFlags()
                return false
            }
        } else if (isScheduledRace) {
            // Attempt to update the date if the current day is 1. This handles cases where the bot starts at the race
            // prep screen and enters the race list directly via a scheduled race dialog, bypassing the home
            // screen's date detection.
            if (campaign.date.day == 1) {
                campaign.updateDate(isOnMainScreen = false)
            }

            // Detect the scheduled race's grade on every scenario: the alarm-clock policies need it and Trackblazer times its shop checks off it.
            run {
                var raceNames = emptyList<String>()
                val predictionAnchors = findPredictionAnchors(includeSingles = true)
                if (predictionAnchors.isNotEmpty()) {
                    val raceName = game.imageUtils.extractRaceName(predictionAnchors[0].location)
                    val raceDataList = lookupRaceInDatabase(campaign.date.day, raceName)
                    raceNames = raceDataList.map { it.name }
                    scheduledEntry = enteredRaceFromLookup(EnteredRacePath.SCHEDULED, campaign.date.day, raceDataList)
                    scheduledRaceName = plainRaceNames(raceDataList)
                    if (raceDataList.isNotEmpty()) {
                        val (grade, fans) = sharedGradeAndFans(raceDataList)
                        lastRaceGrade = grade
                        lastRaceFans = fans ?: 0
                        if (raceDataList.size > 1) MessageLog.i(TAG, sharedCourseNote(raceDataList, grade))
                        MessageLog.i(TAG, "[RACE] Detected scheduled race grade: $lastRaceGrade.")
                    }
                }
                val exactTurn = exactObservedTurnForStallBudget(campaign.date.dayObserved, campaign.date.lastUpdateDayExact, campaign.date.day)
                extraRaceIsGoal = scheduledRaceIsGoal(game.scenario, exactTurn?.let { knownGoalRaceNamesForTurn(it) }, raceNames)
            }

            // Let the campaign handle any necessary logic on the scheduled race's Race Prep screen (e.g. using race items).
            campaign.onScheduledRacePrepScreen()

            logPlainRace(scheduledRaceName, lastRaceGrade, lastRaceFans, plainAgendaReason(campaign.date.day, game.scenario))
            MessageLog.v(TAG, "[RACE] Confirming the scheduled race dialog...")
            ButtonRace.click(game.imageUtils, tries = 30)
            game.wait(game.dialogWaitDelay)
        }

        // Confirm the selection and the resultant popup and then wait for the game to load.
        if (!isScheduledRace) logPendingRaceLine(requirementReason())
        ButtonRace.click(game.imageUtils, tries = 30)
        game.wait(1.0)
        ButtonRace.click(game.imageUtils, tries = 10)
        game.wait(2.0)

        // Skip the race if possible, otherwise run it manually.
        beginActiveRaceAttempt(runningGoalRace = false, finaleSeason = campaign.date.bIsFinaleSeason, extraRaceIsGoal = extraRaceIsGoal)
        val raceCompleted = runRaceWithRetries()
        val resultsFinalized = if (raceCompleted) finalizeRaceResults(isExtra = true) else false
        val succeeded = raceCompleted && resultsFinalized

        if (!succeeded) {
            MessageLog.w(
                TAG,
                "[WARN] handleExtraRace:: Race did not complete cleanly (raceCompleted=$raceCompleted, resultsFinalized=$resultsFinalized). Leaving nextSmartRaceDay intact and reporting failure.",
            )
            MessageLog.v(TAG, "********************")
            return false
        }

        // Clear the next smart race day tracker since we just completed a race.
        nextSmartRaceDay = null

        // Record the completed extra race: scheduled races carry their lookup identity, others what smart racing staged, else unresolved (the positional picker names nothing).
        val extraFact =
            if (isScheduledRace) {
                scheduledEntry ?: EnteredRace(campaign.date.day, EnteredRaceResolution.UNRESOLVED, EnteredRacePath.SCHEDULED)
            } else {
                stagedExtraRaceEntry ?: EnteredRace(campaign.date.day, EnteredRaceResolution.UNRESOLVED, EnteredRacePath.STANDARD)
            }
        campaign.recordEnteredRace(extraFact)
        MessageLog.v(TAG, "[RACE] Racing process for Extra Race${if (isScheduledRace) " (scheduled) " else " "}is completed. Grade: ${lastRaceGrade ?: "OP"}")
        MessageLog.v(TAG, "********************")
        return true
    }

    /**
     * Handles extra races using Smart Racing logic.
     *
     * @param mandatoryExtraRaceData Race data for the extra race that is mandatory to run. If provided, this race will be selected immediately if found on the screen.
     * @return True if a race was successfully selected and ready to run, false if the process was canceled.
     */
    private fun processSmartRacing(mandatoryExtraRaceData: RaceData? = null): Boolean {
        MessageLog.v(TAG, "[RACE] Using Smart Racing Plan logic...")

        // Update the current date and aptitudes for accurate scoring.
        campaign.updateDate()

        // Detect all predictions. Singles are a scoring input only: without a double-star entry (or force racing, or a G1 goal near its deadline) smart racing still skips the day.
        // In mandatory mode icon-less rows are anchored via their fans icon, since a planned race is entered by name and some rows render no icon; starless anchors join only the
        // by-name search set.
        val allAnchors = findPredictionAnchors(includeSingles = true, includeStarless = mandatoryExtraRaceData != null)
        val anchors = allAnchors.filter { it.tier != PredictionTier.NONE }
        MessageLog.i(
            TAG,
            "[RACE] Found ${allAnchors.count { it.tier == PredictionTier.DOUBLE }} double-star, ${allAnchors.count { it.tier == PredictionTier.SINGLE }} single-star " +
                "and ${allAnchors.count { it.tier == PredictionTier.NONE }} starless prediction locations.",
        )
        if (allAnchors.isEmpty()) {
            MessageLog.i(TAG, "[RACE] No predictions found. Canceling racing process.")
            return false
        }
        if (mandatoryExtraRaceData == null && anchors.none { it.tier == PredictionTier.DOUBLE } && !enableForceRacing && !admitsGoalSingleStarRows) {
            MessageLog.i(TAG, "[RACE] Only single-star predictions on screen. Skipping racing in smart mode.")
            return false
        }
        val predictionPoints = ArrayList(allAnchors.map { it.location })

        // Extract race names from the screen and match them with the in-game database.
        // Track the best prediction tier seen per race name so scoring can penalize single-star entries.
        MessageLog.i(TAG, "[RACE] Extracting race names and matching with database...")
        val tierByName = mutableMapOf<String, PredictionTier>()
        // Per-name resolution (exact vs fuzzy) keeps the target's entered-race fact truthful; EXACT wins if a name resolved both ways.
        val resolutionByName = mutableMapOf<String, EnteredRaceResolution>()
        val currentRaces =
            anchors.flatMap { anchor ->
                val raceName = game.imageUtils.extractRaceName(anchor.location)
                val raceDataList = lookupRaceInDatabase(campaign.date.day, raceName)
                val lookupResolution = if (lastLookupTier == LookupTier.EXACT) EnteredRaceResolution.EXACT else EnteredRaceResolution.FUZZY
                if (raceDataList.isNotEmpty()) {
                    raceDataList.forEach { raceData ->
                        if (resolutionByName[raceData.name] != EnteredRaceResolution.EXACT) {
                            resolutionByName[raceData.name] = lookupResolution
                        }
                        val previousTier = tierByName[raceData.name]
                        if (previousTier == null || anchor.tier > previousTier) {
                            tierByName[raceData.name] = anchor.tier
                        }
                        MessageLog.i(
                            TAG,
                            "[RACE] ✓ Matched in database: ${raceData.name} (Grade: ${raceData.grade}, Fans: ${raceData.fans}, Track Surface: ${raceData.trackSurface}, Prediction: ${anchor.tier}).",
                        )
                    }
                    raceDataList
                } else {
                    MessageLog.i(TAG, "[RACE] ✗ No match found in database for \"$raceName\".")
                    emptyList()
                }
            }

        // If mandatory extra race data is provided, immediately find and select it on screen.
        if (mandatoryExtraRaceData != null) {
            MessageLog.v(TAG, "[RACE] Mandatory mode for extra races enabled. Looking for planned race \"${mandatoryExtraRaceData.name}\" on screen for turn ${campaign.date.day}.")

            // Set once the selected row's fans named the other race with the planned race's label; that row is then left out of the search.
            var otherRaceSelected = false

            fun findPlannedRow(): Point? {
                val frame = game.imageUtils.getSourceBitmap()
                val rows = findPredictionAnchors(includeSingles = true, sourceBitmap = frame, includeStarless = true).map { it.location }
                val bracket =
                    if (otherRaceSelected) IconRaceListSelectionBracketBottomRight.findImageWithBitmap(game.imageUtils, frame, confidence = SELECTION_BRACKET_CONFIDENCE) else null
                return findRaceLocationByName(ArrayList(rowsBesides(bracket?.let { selectedRowAnchor(it) }, rows)), mandatoryExtraRaceData.name, sourceBitmap = frame, onLabelCourse = true)
            }

            /** The selected row's anchor and race, or null when no selected row is visible, its label is not the planned race's or its fans do not say which race it is. */
            fun readPlannedSelection(): Pair<Point, MandatoryTappedRaceResolution>? {
                game.wait(0.4)
                val frame = game.imageUtils.getSourceBitmap()
                val bracket = IconRaceListSelectionBracketBottomRight.findImageWithBitmap(game.imageUtils, frame, confidence = SELECTION_BRACKET_CONFIDENCE) ?: return null
                val selectedRow = selectedRowAnchor(bracket)
                val selectedName = game.imageUtils.extractRaceName(selectedRow, frame)
                val lookup = lookupRaceInDatabase(campaign.date.day, selectedName)
                val tappedLookupTier = lastLookupTier
                val tappedMatches = matchesOnLabelCourse(selectedName, lookup, tappedLookupTier, racesOnTurn())
                if (tappedMatches.none { it.name == mandatoryExtraRaceData.name }) return null
                val observedFans =
                    if (tappedMatches.size > 1) {
                        game.imageUtils
                            .determineExtraRaceFans(
                                bracket,
                                frame,
                                forceRacing = true,
                                turnFanValues = tappedMatches.mapTo(mutableSetOf()) { it.fans },
                            ).fans
                    } else {
                        null
                    }
                if (!fansNameARace(tappedMatches, observedFans)) return null
                return selectedRow to resolveMandatoryTappedRace(campaign.date.day, tappedMatches, tappedLookupTier, observedFans)
            }

            /** True once the planned race is selected, false when it could not be confirmed, null when the row is the other race with its label (once, then false). */
            fun selectMandatoryRace(): Boolean? {
                val raceButtonY = ButtonRace.find(game.imageUtils).first?.y
                val resolved =
                    raceButtonY?.let { buttonY ->
                        selectPlannedRow(
                            raceButtonY = buttonY,
                            findRow = { findPlannedRow() },
                            pause = { game.wait(0.4) },
                            scroll = { down -> scrollRaceListAndRedetect(scrollDown = down, includeSingles = true, includeStarless = true) != null },
                            tap = { row -> game.tap(row.x, row.y, IconRaceListPredictionDoubleStar.template.path, ignoreWaiting = true) },
                            readSelection = { readPlannedSelection() },
                        )
                    }
                val isOtherRace = resolved != null && resolved.matches.none { it.name == mandatoryExtraRaceData.name }
                if (isOtherRace && !otherRaceSelected) {
                    otherRaceSelected = true
                    MessageLog.i(TAG, "[RACE] By its fans the selected row is ${resolved?.displayName}, which shares its course with the planned \"${mandatoryExtraRaceData.name}\". Looking for the other row.")
                    return null
                }
                if (resolved == null || isOtherRace) {
                    MessageLog.w(TAG, "[RACE] Planned race \"${mandatoryExtraRaceData.name}\" is in the race list but could not be confirmed as the selected race. Continuing the turn without it.")
                    return false
                }
                lastRaceGrade = resolved.grade
                lastRaceFans = resolved.fans
                stagedExtraRaceEntry = resolved.enteredRace
                stageRaceLine(mandatoryExtraRaceData.name, resolved.grade, resolved.fans, plainPlannedReason(campaign.date.day, game.scenario))
                return true
            }

            // Rows with the same label and the same fans cannot be told apart; different fans are checked on the selected row.
            val raceVariants = currentRaces.filter { it.nameFormatted == mandatoryExtraRaceData.nameFormatted }
            val hasEqualFanVariants = raceVariants.size > 1 && raceVariants.distinctBy { it.fans }.size == 1
            if (hasEqualFanVariants) {
                MessageLog.i(TAG, "[RACE] Found ${raceVariants.size} variants with the same course and fans.")
            }

            fun scrollToNextPage(attempt: Int): ArrayList<Point>? {
                MessageLog.i(TAG, "[RACE] Mandatory extra race \"${mandatoryExtraRaceData.name}\" not found on current screen. Scrolling down (attempt $attempt)...")

                val newPredictions = scrollRaceListAndRedetect(scrollDown = true, includeSingles = true, includeStarless = true)
                if (newPredictions == null) {
                    MessageLog.i(TAG, "[RACE] Stopping scroll attempts due to scroll failure.")
                    return null
                }

                MessageLog.i(TAG, "[RACE] After scrolling, found ${newPredictions.size} race row(s).")
                if (newPredictions.isEmpty()) {
                    MessageLog.i(TAG, "[RACE] No race rows found after scrolling. Stopping scroll attempts.")
                    return null
                }
                return newPredictions
            }

            // The list shows only two or three rows at a time, so the planned race can sit several pages down.
            val pagesRead = pageThroughRaceList(predictionPoints, scrollDown = ::scrollToNextPage) { pagePredictions, scrollAttempt ->
                var currentPredictions = pagePredictions

                // Find the mandatory extra race on screen.
                val mandatoryExtraRaceLocation =
                    if (otherRaceSelected) findPlannedRow() else findRaceLocationByName(currentPredictions, mandatoryExtraRaceData.name, onLabelCourse = true)

                if (mandatoryExtraRaceLocation != null) {
                    // If several rows look the same, scroll to try to find the lower one.
                    if (hasEqualFanVariants && scrollAttempt == 0) {
                        MessageLog.i(TAG, "[RACE] Found a match but several rows have its course and fans. Scrolling to check for a lower one...")

                        val newPredictions = scrollRaceListAndRedetect(scrollDown = true, includeSingles = true, includeStarless = true)
                        if (newPredictions != null) {
                            currentPredictions = newPredictions
                            val higherFanLocation = findRaceLocationByName(currentPredictions, mandatoryExtraRaceData.name, onLabelCourse = true)

                            if (higherFanLocation != null) {
                                MessageLog.i(TAG, "[RACE] ✓ Found a match after scrolling. Selecting it.")
                                return selectMandatoryRace() == true
                            } else {
                                // Not found after scroll, scroll back up and use the first found location.
                                MessageLog.i(TAG, "[RACE] No match after scrolling. Scrolling back up...")
                                val restoredPredictions = scrollRaceListAndRedetect(scrollDown = false, includeSingles = true, includeStarless = true)
                                if (restoredPredictions == null) MessageLog.i(TAG, "[RACE] Could not scroll back.")
                                return selectMandatoryRace() == true
                            }
                        }
                    }

                    MessageLog.v(
                        TAG,
                        "[RACE] Mandatory extra race \"${mandatoryExtraRaceData.name}\" found on screen with double predictions${if (scrollAttempt > 0) " after $scrollAttempt scroll(s)" else ""}. Selecting it immediately (skipping opportunity cost analysis).",
                    )
                    // Null: this row is the other race. The planned one is another row in view or further down.
                    (selectMandatoryRace() ?: if (findPlannedRow() != null) selectMandatoryRace() else null)?.let { return it }
                }
            }

            MessageLog.w(TAG, "[RACE] Planned race \"${mandatoryExtraRaceData.name}\" was not found in the race list ($pagesRead page(s) read). Continuing the turn without it.")
            return false
        }

        if (currentRaces.isEmpty()) {
            MessageLog.i(TAG, "[RACE] No races matched in database. Canceling racing process.")
            return false
        }
        MessageLog.i(TAG, "[RACE] Successfully matched ${currentRaces.size} races in database.")

        // The grade filter applies only to a positively read goal tier; an unread tier uses the full list, since restricting on it would cancel racing on a turn
        // with no race of a guessed grade.
        val minimumGrade = goalMinimumGrade
        val racesForSelection =
            if (minimumGrade != null) {
                val label = goalGradeLabel(minimumGrade)
                val goalRaces = currentRaces.filter { countsForGoalGrade(it.grade, minimumGrade) }
                if (goalRaces.isEmpty()) {
                    // A graded goal needs a race of its grade; a lower-grade race does not count toward it.
                    MessageLog.v(TAG, "[RACE] Trophy requirement active but no $label races available. Canceling racing process (independent of racing plan/farming fans).")
                    return false
                } else {
                    MessageLog.i(TAG, "[RACE] Trophy requirement active. Filtering to ${goalRaces.size} $label races: ${goalRaces.map { it.name }}.")
                    goalRaces
                }
            } else {
                if (hasTrophyRequirement) MessageLog.i(TAG, "[RACE] Trophy requirement with $goalCriteriaDescription active. Using all ${currentRaces.size} races.")
                currentRaces
            }

        // Separate matched races into planned vs unplanned.
        val (plannedRaces, regularRaces) =
            racesForSelection.partition { race ->
                userPlannedRaces.any { it.raceName == race.name }
            }

        // Log which races are user-selected vs regular.
        MessageLog.i(TAG, "[RACE] Found ${plannedRaces.size} user-selected races on screen: ${plannedRaces.map { it.name }}.")
        MessageLog.i(TAG, "[RACE] Found ${regularRaces.size} regular races on screen: ${regularRaces.map { it.name }}.")

        // Filter both lists by user Racing Plan settings.
        // If trophy requirement is active, bypass min fan filtering but still apply other filters.
        // A fan emergency bypasses the preference filters outright: the preferred-grades list can't
        // even express OP races, so an OP-heavy pool (dirt runners) starves to a failed fan goal
        // while perfectly raceable candidates sit on screen (the G1-G3 preference filtered every
        // aptitude-perfect OP dirt race, force-ending the career). Fans are the point in an
        // emergency — admit anything the trainee is competent in (terrain and distance aptitude B+)
        // and let tier-aware scoring rank the rest.
        val emergencyCandidates =
            if (bFanEmergencyActive) {
                selectFanEmergencyCandidates(racesForSelection, preferredTrackSurfaceString) { checkRaceAptitudeMatch(it) }
            } else {
                emptyList()
            }
        val filteredPlannedRaces =
            if (bFanEmergencyActive) {
                emergencyCandidates.filter { race -> userPlannedRaces.any { it.raceName == race.name } }
            } else if (hasTrophyRequirement) {
                if (hasG1OnlyRequirement) {
                    MessageLog.i(TAG, "[RACE] Trophy requirement active. Bypassing min fan threshold for G1 races.")
                } else {
                    MessageLog.i(TAG, "[RACE] Trophy requirement active. Bypassing min fan threshold for all valid races.")
                }
                filterRacesByCriteria(plannedRaces, bypassMinFans = true)
            } else {
                filterRacesByCriteria(plannedRaces)
            }
        val filteredRegularRaces =
            if (bFanEmergencyActive) {
                emergencyCandidates.filter { race -> userPlannedRaces.none { it.raceName == race.name } }
            } else if (hasTrophyRequirement) {
                filterRacesByCriteria(regularRaces, bypassMinFans = true)
            } else {
                filterRacesByCriteria(regularRaces)
            }
        if (bFanEmergencyActive) {
            MessageLog.i(
                TAG,
                "[RACE] Fan emergency: bypassing race preference filters and admitting aptitude-qualified races (${filteredPlannedRaces.size + filteredRegularRaces.size} candidates).",
            )
        }
        MessageLog.i(TAG, "[RACE] After filtering: ${filteredPlannedRaces.size} planned races and ${filteredRegularRaces.size} regular races remain.")

        // Combine all filtered races for Opportunity Cost analysis.
        // Preferences prefer — they don't forbid. The preferred-grades list can't express OP races
        // at all, so an OP-heavy pool (dirt trainees) would otherwise never race a normal smart-
        // racing turn and only bank fans in last-minute emergency bursts. When the filters leave
        // nothing, fall back to every aptitude-qualified race (terrain and distance B+) and let
        // scoring rank them.
        var effectivePlannedRaces = filteredPlannedRaces
        var effectiveRegularRaces = filteredRegularRaces
        var bPreferenceFallback = false
        if (filteredPlannedRaces.isEmpty() && filteredRegularRaces.isEmpty()) {
            val aptitudeQualified = racesForSelection.filter { checkRaceAptitudeMatch(it) }
            if (aptitudeQualified.isNotEmpty()) {
                bPreferenceFallback = true
                val (planned, regular) = aptitudeQualified.partition { race -> userPlannedRaces.any { it.raceName == race.name } }
                effectivePlannedRaces = planned
                effectiveRegularRaces = regular
                MessageLog.i(
                    TAG,
                    "[RACE] Preference filters left zero candidates. Falling back to ${aptitudeQualified.size} aptitude-qualified race(s); the quality bar is waived for this turn.",
                )
            }
        }
        val allFilteredRaces = effectivePlannedRaces + effectiveRegularRaces
        if (allFilteredRaces.isEmpty()) {
            MessageLog.i(TAG, "[RACE] No races match current settings after filtering. Canceling racing process.")
            return false
        }

        // Evaluate whether the bot should race now using Opportunity Cost logic.
        // If fan or trophy requirement is active, bypass opportunity cost to prioritize clearing the requirement.
        if (fanRequirementForcesRace || hasTrophyRequirement) {
            MessageLog.i(TAG, "[RACE] Bypassing opportunity cost analysis to prioritize satisfying the current requirement.")
        } else if (!evaluateOpportunityCost(allFilteredRaces, lookAheadDays, bypassQualityBar = bPreferenceFallback)) {
            MessageLog.i(TAG, "[RACE] Smart racing suggests waiting for better opportunities. Canceling racing process.")
            return false
        }

        // Decide which races to score based on availability.
        val racesToScore =
            if (effectivePlannedRaces.isNotEmpty()) {
                // Prefer planned races, but include regular races for comparison.
                MessageLog.i(TAG, "[RACE] Prioritizing ${effectivePlannedRaces.size} planned races with ${effectiveRegularRaces.size} regular races for comparison.")
                effectivePlannedRaces + effectiveRegularRaces
            } else {
                // No planned races available, use regular races only.
                MessageLog.i(TAG, "[RACE] No planned races available, using ${effectiveRegularRaces.size} regular races only.")
                effectiveRegularRaces
            }

        val scoredRaces =
            racesToScore.map { race ->
                var scored = scoreRace(race)
                if (tierByName[race.name] == PredictionTier.SINGLE) {
                    val penalized = scored.copy(score = scored.score * SINGLE_STAR_SCORE_MULTIPLIER)
                    MessageLog.i(
                        TAG,
                        "[RACE] Single-star prediction penalty for \"${race.name}\": ${game.decimalFormat.format(scored.score)} -> ${game.decimalFormat.format(penalized.score)}.",
                    )
                    scored = penalized
                }
                if (plannedRaces.contains(race)) {
                    // Add a bonus for planned races.
                    val bonusScore = scored.copy(score = scored.score + 50.0)
                    MessageLog.i(TAG, "[RACE] Planned race \"${race.name}\" gets a bonus: ${game.decimalFormat.format(scored.score)} -> ${game.decimalFormat.format(bonusScore.score)}.")
                    bonusScore
                } else {
                    scored
                }
            }

        // Sort by score and find the best race.
        val sortedScoredRaces = scoredRaces.sortedByDescending { it.score }
        val bestRace = sortedScoredRaces.first()

        // Stage the selection's identity (name and its own lookup tier, never overclaimed) for the completion tail.
        stagedExtraRaceEntry =
            EnteredRace(
                campaign.date.day,
                resolutionByName[bestRace.raceData.name] ?: EnteredRaceResolution.FUZZY,
                EnteredRacePath.SMART,
                name = bestRace.raceData.name,
            )

        MessageLog.v(TAG, "[RACE] Best race selected: ${bestRace.raceData.name} (score: ${game.decimalFormat.format(bestRace.score)}).")
        if (plannedRaces.contains(bestRace.raceData)) {
            MessageLog.i(TAG, "[RACE] Selected race is from user's planned races list.")
        } else {
            MessageLog.i(TAG, "[RACE] Selected race is from regular available races.")
        }

        // Check if there are multiple races with the same formatted name but different fan counts.
        // If so, we may need to scroll to find the higher-fan version (game sorts by fan count ascending and ordered by grade).
        // Reuse the already-extracted currentRaces list instead of querying the database again.
        val targetRaceMatches = currentRaces.filter { it.nameFormatted == bestRace.raceData.nameFormatted }
        val hasMultipleFanVariants = targetRaceMatches.size > 1

        // Locates the best race on screen and selects it.
        MessageLog.v(TAG, "[RACE] Looking for target race \"${bestRace.raceData.name}\" on screen...")
        var currentPredictions = predictionPoints
        var targetRaceLocation = findRaceLocationByName(currentPredictions, bestRace.raceData.name, logMatch = true)

        // If multiple fan variants exist, and we found one, try scrolling to find the higher-fan version.
        if (hasMultipleFanVariants && targetRaceLocation != null) {
            MessageLog.i(TAG, "[RACE] Found a match but there may be a higher-fan variant below (game sorts by fan count ascending).")
            val firstFoundLocation = targetRaceLocation

            // Scroll down to look for the higher-fan variant.
            MessageLog.i(TAG, "[RACE] Scrolling down to check for higher-fan variant...")
            val newPredictions = scrollRaceListAndRedetect(scrollDown = true, includeSingles = true)
            if (newPredictions != null) {
                currentPredictions = newPredictions
                val newTargetLocation = findRaceLocationByName(currentPredictions, bestRace.raceData.name)

                if (newTargetLocation != null) {
                    MessageLog.i(TAG, "[RACE] ✓ Found higher-fan variant at location (${newTargetLocation.x}, ${newTargetLocation.y}) after scrolling.")
                    targetRaceLocation = newTargetLocation
                } else {
                    // Not found after scroll, scroll back up and use the first found location.
                    MessageLog.i(TAG, "[RACE] Higher-fan variant not found after scrolling. Scrolling back up...")
                    val restoredPredictions = scrollRaceListAndRedetect(scrollDown = false, includeSingles = true)
                    if (restoredPredictions != null) {
                        currentPredictions = restoredPredictions
                        targetRaceLocation = findRaceLocationByName(currentPredictions, bestRace.raceData.name)

                        if (targetRaceLocation == null) {
                            MessageLog.i(TAG, "[RACE] Could not re-locate target race after scrolling back. Using last known position.")
                            targetRaceLocation = firstFoundLocation
                        } else {
                            MessageLog.i(TAG, "[RACE] ✓ Re-located target race at (${targetRaceLocation.x}, ${targetRaceLocation.y}) after scrolling back.")
                        }
                    } else {
                        MessageLog.i(TAG, "[RACE] Could not scroll back. Using first found position.")
                        targetRaceLocation = firstFoundLocation
                    }
                }
            }
        }

        if (targetRaceLocation == null) {
            MessageLog.v(TAG, "[RACE] Could not find target race \"${bestRace.raceData.name}\" on screen. Canceling racing process.")
            return false
        }

        val winnerTemplatePath =
            if (tierByName[bestRace.raceData.name] == PredictionTier.SINGLE) {
                IconRaceListPredictionSingleStar.template.path
            } else {
                IconRaceListPredictionDoubleStar.template.path
            }
        MessageLog.v(TAG, "[RACE] Selecting smart racing choice: ${bestRace.raceData.name} (score: ${game.decimalFormat.format(bestRace.score)}).")
        game.tap(targetRaceLocation.x, targetRaceLocation.y, winnerTemplatePath, ignoreWaiting = true)
        lastRaceGrade = bestRace.raceData.grade
        lastRaceFans = bestRace.raceData.fans
        val smartReason =
            if (requirementActive) {
                requirementReason()
            } else {
                plainSmartReason(game.decimalFormat.format(bestRace.score), scoredRaces.size)
            }
        stageRaceLine(bestRace.raceData.name, bestRace.raceData.grade, bestRace.raceData.fans, smartReason)

        return true
    }

    /**
     * Handles extra races using the standard or traditional racing logic.
     *
     * @return True if a race was successfully selected, false if the process was canceled.
     */
    private fun processStandardRacing(): Boolean {
        MessageLog.v(TAG, "[RACE] Using traditional racing logic for extra races...")

        // Pure Grand Concert fan pressure takes the fans-first branch, since its row star is absent/false; other contexts keep the generic tier-gated path.
        if (GrandConcertFanRaceSelector.appliesToForcedRace(
                scenarioIsGrandConcert = GrandConcertScenario.matches(game.scenario),
                fanPressureActive = bFanEmergencyActive || fanRequirementForcesRace,
                hasTrophyRequirement = hasTrophyRequirement,
                hasInsufficientGoalRacePtsRequirement = hasInsufficientGoalRacePtsRequirement,
            )
        ) {
            return processGrandConcertForcedFanRace()
        }

        // Fan emergency, force racing or a graded goal near its deadline admits single-star races; otherwise singles are logged only. The grade filter below keeps an
        // admitted single below the goal's grade out of a graded goal.
        val allowSingles = bFanEmergencyActive || enableForceRacing || admitsGoalSingleStarRows
        val minimumGrade = goalMinimumGrade

        var anchors = findPredictionAnchors(includeSingles = true)

        fun enterable(list: List<PredictionAnchor>) = enterablePredictionAnchors(list, allowSingles)

        // With no enterable race and an any-grade requirement active, scroll for more. bFanEmergencyActive counts on its own: the OCR-driven emergency arms without hasFanRequirement
        // (dead templates), and its weak-prediction trainee's visible rows draw no icon. A trophy goal with an unread tier also scrolls; a graded goal is gated separately.
        if (enterable(anchors).isEmpty() &&
            (campaign.date.year != DateYear.JUNIOR || bFanEmergencyActive) &&
            (fanRequirementForcesRace || bFanEmergencyActive || (hasTrophyRequirement && minimumGrade == null) || hasInsufficientGoalRacePtsRequirement)
        ) {
            val maxScrollAttempts = 5
            MessageLog.i(TAG, "[RACE] No enterable predictions found on initial screen. Scrolling to find races to satisfy requirements...")

            for (scrollAttempt in 1..maxScrollAttempts) {
                MessageLog.i(TAG, "[RACE] Scrolling down (attempt $scrollAttempt/$maxScrollAttempts)...")
                val newAnchors = scrollRaceListAndRedetectAnchors(scrollDown = true, includeSingles = true)

                if (newAnchors == null) {
                    MessageLog.i(TAG, "[RACE] Scroll failed. Stopping scroll attempts.")
                    break
                }

                anchors = newAnchors
                if (enterable(anchors).isNotEmpty()) {
                    MessageLog.i(TAG, "[RACE] Found ${enterable(anchors).size} enterable prediction(s) after $scrollAttempt scroll(s).")
                    break
                }
            }
        }

        // A graded goal looks past the first page when the race DB lists a race of its grade this turn: the race list shows only about two rows at a time.
        if (minimumGrade != null && hasGoalGradeRacesAtTurn(campaign.date.day, minimumGrade)) {
            val label = goalGradeLabel(minimumGrade)

            fun isGoalGradeRow(anchor: PredictionAnchor): Boolean =
                lookupRaceInDatabase(campaign.date.day, game.imageUtils.extractRaceName(anchor.location)).any { countsForGoalGrade(it.grade, minimumGrade) }

            val maxScrollAttempts = 5
            for (scrollAttempt in 1..maxScrollAttempts) {
                if (enterable(anchors).any { isGoalGradeRow(it) }) {
                    break
                }
                MessageLog.i(TAG, "[RACE] No enterable $label on this page of the race list. Scrolling down (attempt $scrollAttempt/$maxScrollAttempts)...")
                val newAnchors = scrollRaceListAndRedetectAnchors(scrollDown = true, includeSingles = true)
                if (newAnchors == null || newAnchors.map { it.location } == anchors.map { it.location }) {
                    MessageLog.i(TAG, "[RACE] The race list did not move. Stopping the $label search.")
                    break
                }
                anchors = newAnchors
            }
        }

        val restrictiveSurface = isRestrictiveSurfacePreference(preferredTrackSurfaceString)
        val preferredDistances = normalizedPreferredDistanceSet(preferredTrackDistanceString)
        val restrictiveDistance = isRestrictiveDistancePreference(preferredDistances)
        var cachedRowRaces: List<List<RaceData>>? = null

        fun readRowRaces(rows: List<PredictionAnchor>): List<List<RaceData>> =
            rows.map { anchor ->
                lookupRaceInDatabase(campaign.date.day, game.imageUtils.extractRaceName(anchor.location))
            }

        fun surfacesOf(rowRaces: List<List<RaceData>>): List<Set<TrackSurface>> =
            rowRaces.map { races -> races.map { it.trackSurface }.toSet() }

        fun distancesOf(rowRaces: List<List<RaceData>>): List<Set<TrackDistance>> =
            rowRaces.map { races -> races.map { it.trackDistance }.toSet() }

        fun goalFlagsOf(rowRaces: List<List<RaceData>>): List<Boolean> =
            if (minimumGrade != null) {
                rowRaces.map { races -> races.any { countsForGoalGrade(it.grade, minimumGrade) } }
            } else {
                emptyList()
            }

        val allowOffSurfaceFallback: (Set<TrackSurface>) -> Boolean = { surfaces ->
            surfaces.any { campaign.trainee.checkTrackSurfaceAptitude(it) >= Aptitude.B }
        }

        val initialEnterable = enterable(anchors)
        if ((restrictiveSurface || restrictiveDistance) && initialEnterable.isNotEmpty()) {
            campaign.updateDate(isOnMainScreen = false)
            val initialPage = anchors to readRowRaces(initialEnterable)
            var downAttempt = 0
            var upAttempt = 0
            val searchResult =
                searchStandardRacingPagesForSurface(
                    initialPage = initialPage,
                    maxScrollAttempts = 5,
                    hasEnterableRows = { (_, rowRaces) -> rowRaces.isNotEmpty() },
                    evaluateTier = { (_, rowRaces) ->
                        classifyStandardRacingSurfacePage(
                            rowSurfaces = surfacesOf(rowRaces),
                            surfacePreference = preferredTrackSurfaceString,
                            rowMeetsGoalGrade = goalFlagsOf(rowRaces),
                            requireGoalGrade = minimumGrade != null,
                            allowOffSurfaceFallback = allowOffSurfaceFallback,
                            rowDistances = distancesOf(rowRaces),
                            preferredDistances = preferredDistances,
                            allowDistanceFallback = requirementActive || enableForceRacing,
                            allowForceFallback = enableForceRacing,
                        )
                    },
                    scrollDown = { _ ->
                        downAttempt++
                        if (upAttempt == 0) {
                            MessageLog.i(TAG, "[RACE] No enterable preferred race on this page. Scrolling down (attempt $downAttempt/5)...")
                        } else {
                            MessageLog.i(TAG, "[RACE] Scroll-back landed on a page with no usable race. Scrolling back down to last usable page (attempt $downAttempt)...")
                        }
                        val newAnchors = scrollRaceListAndRedetectAnchors(scrollDown = true, includeSingles = true)
                        newAnchors?.let { it to readRowRaces(enterable(it)) }
                    },
                    scrollUp = { _ ->
                        upAttempt++
                        MessageLog.i(TAG, "[RACE] No preferred race found further down. Scrolling back up to best fallback page (attempt $upAttempt)...")
                        val prevAnchors = scrollRaceListAndRedetectAnchors(scrollDown = false, includeSingles = true)
                        prevAnchors?.let { it to readRowRaces(enterable(it)) }
                    },
                    samePage = { a, b ->
                        isSameStandardRacingPage(a.first.map { it.location }, a.second, b.first.map { it.location }, b.second)
                    },
                )
            anchors = searchResult.page.first
            cachedRowRaces = searchResult.page.second
        }

        val rawUsableAnchors = enterable(anchors)
        val skippedSingles = anchors.size - rawUsableAnchors.size
        val (usableAnchors, usableRowRaces) =
            if ((restrictiveSurface || restrictiveDistance) && rawUsableAnchors.isNotEmpty()) {
                val rowRaces = cachedRowRaces ?: readRowRaces(rawUsableAnchors)
                val rowSurfaces = surfacesOf(rowRaces)
                val rowDistances = distancesOf(rowRaces)
                val rowMeetsGoalGrade = goalFlagsOf(rowRaces)
                val keptIndices =
                    selectStandardRacingPreferenceIndices(
                        rowSurfaces = rowSurfaces,
                        surfacePreference = preferredTrackSurfaceString,
                        rowMeetsGoalGrade = rowMeetsGoalGrade,
                        requireGoalGrade = minimumGrade != null,
                        allowOffSurfaceFallback = allowOffSurfaceFallback,
                        rowDistances = rowDistances,
                        preferredDistances = preferredDistances,
                        allowDistanceFallback = requirementActive || enableForceRacing,
                        allowForceFallback = enableForceRacing,
                    )
                if (keptIndices.size < rawUsableAnchors.size) {
                    MessageLog.i(
                        TAG,
                        "[RACE] Preferred terrain ($preferredTrackSurfaceString) / distances ($preferredDistances): kept ${keptIndices.size}/${rawUsableAnchors.size} enterable race(s).",
                    )
                }
                keptIndices.map { rawUsableAnchors[it] } to keptIndices.map { rowRaces[it] }
            } else {
                rawUsableAnchors to null
            }
        if (skippedSingles > 0) {
            MessageLog.i(TAG, "[RACE] $skippedSingles single-star race(s) visible but not enterable (no fan emergency, force racing or graded goal near its deadline).")
            if (fanRequirementForcesRace || hasTrophyRequirement || hasInsufficientGoalRacePtsRequirement) {
                for (anchor in anchors.filter { it.tier != PredictionTier.DOUBLE }) {
                    val raceName = game.imageUtils.extractRaceName(anchor.location)
                    val grade = lookupRaceInDatabase(campaign.date.day, raceName).firstOrNull()?.grade
                    MessageLog.i(TAG, "[RACE] Skipped single-star row: \"$raceName\" (${grade ?: "grade unknown"}).")
                }
            }
        }

        val maxCount = usableAnchors.size
        if (maxCount == 0) {
            MessageLog.w(TAG, "[WARN] processStandardRacing:: No enterable extra races found on screen. Canceling racing process.")
            return false
        }
        if (allowSingles && usableAnchors.none { it.tier == PredictionTier.DOUBLE }) {
            MessageLog.i(TAG, "[RACE] Proceeding with single-star prediction races only (fan emergency, force racing or graded goal near its deadline).")
        }

        val onlyAnchor = usableAnchors[0]
        val onlyAnchorTemplatePath =
            if (onlyAnchor.tier == PredictionTier.SINGLE) IconRaceListPredictionSingleStar.template.path else IconRaceListPredictionDoubleStar.template.path

        // With one enterable race, require the goal's grade only for a positively read goal tier; an unread tier accepts any grade.
        if (maxCount == 1) {
            val raceDataList =
                usableRowRaces?.firstOrNull()
                    ?: run {
                        campaign.updateDate(isOnMainScreen = false)
                        lookupRaceInDatabase(campaign.date.day, game.imageUtils.extractRaceName(onlyAnchor.location))
                    }
            val (selectedGrade, selectedFans) = sharedGradeAndFans(raceDataList)
            if (minimumGrade != null) {
                val label = goalGradeLabel(minimumGrade)
                if (raceDataList.any { countsForGoalGrade(it.grade, minimumGrade) }) {
                    MessageLog.i(TAG, "[RACE] Only one enterable race (${onlyAnchor.tier}) and it's $label. Selecting it.")
                    lastRaceGrade = selectedGrade
                    lastRaceFans = selectedFans ?: 0
                    if (raceDataList.size > 1) MessageLog.i(TAG, sharedCourseNote(raceDataList, selectedGrade))
                    stageRaceLine(plainRaceNames(raceDataList), selectedGrade, selectedFans ?: 0, requirementReason())
                    game.tap(onlyAnchor.location.x, onlyAnchor.location.y, onlyAnchorTemplatePath, ignoreWaiting = true)
                    return true
                } else {
                    MessageLog.i(TAG, "[RACE] Trophy requirement active but only non-$label race available. Canceling racing process...")
                    return false
                }
            } else {
                if (hasTrophyRequirement) {
                    MessageLog.i(TAG, "[RACE] Only one enterable race (${onlyAnchor.tier}) and $goalCriteriaDescription active. Selecting it.")
                } else {
                    MessageLog.i(TAG, "[RACE] Only one enterable race (${onlyAnchor.tier}). Selecting it.")
                }
                lastRaceGrade = selectedGrade
                lastRaceFans = selectedFans ?: 0
                if (raceDataList.size > 1) MessageLog.i(TAG, sharedCourseNote(raceDataList, selectedGrade))
                stageRaceLine(plainRaceNames(raceDataList), selectedGrade, selectedFans ?: 0, requirementReason())
                game.tap(onlyAnchor.location.x, onlyAnchor.location.y, onlyAnchorTemplatePath, ignoreWaiting = true)
                return true
            }
        }

        // Select each anchor row directly: the old "one row below the bracket" walk assumed every visible row was an enterable double-star, which breaks with mixed tiers.
        campaign.updateDate(isOnMainScreen = false)
        val sourceBitmap: Bitmap = game.imageUtils.getSourceBitmap()
        val currentTurnFanValues = turnFanValues(campaign.date.day)
        val listOfRaces = ArrayList<RaceDetails>()
        val extraRaceLocations = ArrayList<Point>()
        // The prediction anchor of each row in extraRaceLocations: extractRaceName is calibrated for it, and the bracket point puts its crop off-frame.
        val rowAnchors = ArrayList<Point>()
        val raceNamesList = ArrayList<String>()

        for (anchor in usableAnchors) {
            val anchorTemplatePath =
                if (anchor.tier == PredictionTier.SINGLE) IconRaceListPredictionSingleStar.template.path else IconRaceListPredictionDoubleStar.template.path
            game.tap(anchor.location.x, anchor.location.y, anchorTemplatePath, ignoreWaiting = true)
            game.wait(0.5)

            val selectedExtraRace = IconRaceListSelectionBracketBottomRight.find(game.imageUtils).first ?: break
            extraRaceLocations.add(selectedExtraRace)
            rowAnchors.add(anchor.location)

            // Extract race name for the goal-grade filter if trophy requirement is active.
            if (hasTrophyRequirement) {
                val raceName = game.imageUtils.extractRaceName(anchor.location)
                raceNamesList.add(raceName)
            }

            val raceDetails =
                game.imageUtils.determineExtraRaceFans(
                    selectedExtraRace,
                    sourceBitmap,
                    forceRacing = enableForceRacing,
                    turnFanValues = currentTurnFanValues,
                )
            listOfRaces.add(raceDetails)
        }

        // Filter to the goal's grade only for a positively read goal tier; an unread tier keeps the full list.
        var filteredAnchors: List<Point> = rowAnchors
        val (filteredRaces, filteredLocations, filteredNames) =
            if (minimumGrade != null) {
                val label = goalGradeLabel(minimumGrade)
                val goalIndices =
                    raceNamesList.mapIndexedNotNull { index, raceName ->
                        val raceDataList = lookupRaceInDatabase(campaign.date.day, raceName)
                        if (raceDataList.any { countsForGoalGrade(it.grade, minimumGrade) }) index else null
                    }

                if (goalIndices.isEmpty()) {
                    // A graded goal needs a race of its grade; a lower-grade race does not count toward it.
                    // Trophy requirement is independent of racing plan and farming fans settings.
                    MessageLog.i(TAG, "[RACE] Trophy requirement active but no $label races available. Canceling racing process (independent of racing plan/farming fans).")
                    return false
                } else {
                    MessageLog.i(TAG, "[RACE] Trophy requirement active. Filtering to ${goalIndices.size} $label races.")
                    val filtered = goalIndices.map { listOfRaces[it] }
                    val filteredLocations = goalIndices.map { extraRaceLocations[it] }
                    val filteredNames = goalIndices.map { raceNamesList[it] }
                    filteredAnchors = goalIndices.map { rowAnchors[it] }
                    Triple(filtered, filteredLocations, filteredNames)
                }
            } else {
                if (hasTrophyRequirement) MessageLog.i(TAG, "[RACE] Trophy requirement with $goalCriteriaDescription active. Using all ${listOfRaces.size} races.")
                Triple(listOfRaces, extraRaceLocations, raceNamesList)
            }

        // Determine max fans and select the appropriate race.
        val maxFans = filteredRaces.maxOfOrNull { it.fans } ?: -1
        if (maxFans == -1) {
            Log.w(TAG, "[RACE] Failed to determine max fans. Aborting racing...")
            return false
        }
        MessageLog.v(
            TAG,
            "[RACE] Detected extra races (fans/tier): ${filteredRaces.joinToString(", ") { "${it.fans}/${it.predictionTier}" }}",
        )

        // Legacy pick: Rival first, then tier, then fans. Tier outranks raw fans because a weak predicted placement scales the realized payout down.
        fun legacyIndex(): Int =
            if (filteredRaces.any { it.isRival }) {
                MessageLog.v(TAG, "[RACE] Rival Race(s) detected. Prioritizing Rival Races.")
                val rivalIndices = filteredRaces.indices.filter { filteredRaces[it].isRival }
                rivalIndices[indexOfBestByTierThenFans(rivalIndices.map { filteredRaces[it] })]
            } else {
                indexOfBestByTierThenFans(filteredRaces)
            }

        // Pure GC fan pressure was handled earlier by processGrandConcertForcedFanRace(); this tail runs for the others.
        val index = legacyIndex()

        // Determine the grade of the selected race and store it for retry purposes.
        // IMPORTANT: `index` is a position into `filteredRaces` (potentially a subset of the original list
        // when the trophy-G1 filter applied). Use `filteredNames` / `filteredAnchors` here so we look up
        // the grade/fans for the actually-selected race rather than misindexing into the unfiltered lists.
        val selectedRaceName =
            if (hasTrophyRequirement && index < filteredNames.size) {
                filteredNames[index]
            } else {
                game.imageUtils.extractRaceName(filteredAnchors[index])
            }
        val raceDataList = lookupRaceInDatabase(campaign.date.day, selectedRaceName)
        val (selectedGrade, selectedFans) = sharedGradeAndFans(raceDataList)
        lastRaceGrade = selectedGrade
        lastRaceFans = selectedFans ?: 0
        if (raceDataList.size > 1) MessageLog.i(TAG, sharedCourseNote(raceDataList, selectedGrade))
        stageRaceLine(plainRaceNames(raceDataList), selectedGrade, selectedFans ?: 0, requirementReason())

        // Selects the determined race on screen.
        MessageLog.v(TAG, "[RACE] Selecting extra race at option #${index + 1}.")
        val target = filteredLocations[index]
        game.tap(
            target.x - game.imageUtils.relWidth((100 * 1.36).toInt()),
            target.y - game.imageUtils.relHeight(70),
            IconRaceListSelectionBracketBottomRight.template.path,
            ignoreWaiting = true,
        )

        return true
    }

    /**
     * Pure Grand Concert fan-pressure selection. GC rows carry no trustworthy prediction star (the aptitude star false-matches the single template), so it
     * enumerates visible rows from the fans anchors, resolves them via the turn-scoped DB (with the O/0 fix) and ranks fans-first, aptitude as a soft tie-break.
     * A required fan race is never skipped over an OCR miss: if rows exist but none resolves, a deterministic row is chosen. Visible page only.
     */
    private fun processGrandConcertForcedFanRace(): Boolean {
        val bitmap: Bitmap = game.imageUtils.getSourceBitmap()

        // Raw star counts are logged as evidence only; GC ranking ignores them.
        val doubleHits = IconRaceListPredictionDoubleStar.findAll(game.imageUtils, sourceBitmap = bitmap).size
        val singleHits = IconRaceListPredictionSingleStar.findAll(game.imageUtils, sourceBitmap = bitmap).size

        // Enumerate rows from the fans anchors only: singles are excluded because the aptitude star false-matches, and a genuine double's tier is ignored here.
        val anchors = findPredictionAnchors(includeSingles = false, sourceBitmap = bitmap, includeStarless = true)
        if (anchors.isEmpty()) {
            MessageLog.w(TAG, "[WARN] [GRAND_CONCERT] processGrandConcertForcedFanRace:: No visible race rows detected (fans-anchor CV failure). Canceling racing process.")
            return false
        }

        campaign.updateDate(isOnMainScreen = false)
        val turn = campaign.date.day

        val candidates = ArrayList<GrandConcertFanRaceSelector.Candidate>()
        val resolvedGrades = ArrayList<RaceGrade?>()
        val resolvedFans = ArrayList<Int>()
        val resolvedNames = ArrayList<String?>()
        for (anchor in anchors) {
            val detectedName = game.imageUtils.extractRaceName(anchor.location)
            val matches = lookupRaceInDatabase(turn, detectedName)
            // Trust DB fans and aptitude only for a unique exact resolution; fuzzy/ambiguous rows stay enterable with unknown fans.
            val trusted = lastLookupTier == LookupTier.EXACT && matches.size == 1
            val fans: Int? = if (trusted) matches[0].fans else null
            val aptitude: Aptitude? = if (trusted) worstRaceAptitude(matches[0]) else null
            val isRival = detectRowRival(bitmap, anchor.location)
            candidates.add(GrandConcertFanRaceSelector.Candidate(fans, aptitude, isRival))
            resolvedGrades.add(if (trusted) matches[0].grade else matches.firstOrNull()?.grade)
            resolvedFans.add(if (trusted) matches[0].fans else 0)
            resolvedNames.add(plainRaceNames(matches))
        }

        val selection = GrandConcertFanRaceSelector.select(candidates)
        MessageLog.i(
            TAG,
            "[GRAND_CONCERT] [GC_FAN_RACE_INPUT] turn=$turn rows=${anchors.size} doubleHits=$doubleHits singleHits=$singleHits tierIgnored=true",
        )
        MessageLog.i(TAG, GrandConcertFanRaceSelector.telemetryLine(turn, candidates, selection, scanScope = "visible-page"))
        if (selection.index < 0) {
            MessageLog.w(TAG, "[WARN] [GRAND_CONCERT] processGrandConcertForcedFanRace:: Selector returned no winner despite ${anchors.size} row(s). Canceling.")
            return false
        }

        lastRaceGrade = resolvedGrades[selection.index]
        lastRaceFans = resolvedFans[selection.index]
        stageRaceLine(resolvedNames[selection.index], lastRaceGrade, lastRaceFans, requirementReason())

        val winner = anchors[selection.index]
        MessageLog.i(
            TAG,
            "[GRAND_CONCERT] Selecting fan-pressure race at row #${selection.index + 1} (fans=${candidates[selection.index].fans ?: "unknown"}).",
        )
        // The same fresh fans anchor serves OCR and the winner tap.
        game.tap(winner.location.x, winner.location.y, IconRaceListFansIcon.template.path, ignoreWaiting = true)
        return true
    }

    /** Read-only Rival check on a visible row via the Rival badge near the fans anchor; a miss or crop failure reports false (Rival is only a tie-break). */
    private fun detectRowRival(sourceBitmap: Bitmap, anchorLocation: Point): Boolean {
        val rivalBitmap =
            game.imageUtils.createSafeBitmap(
                sourceBitmap,
                game.imageUtils.relX(anchorLocation.x, -165),
                game.imageUtils.relY(anchorLocation.y, -165),
                game.imageUtils.relWidth(340),
                game.imageUtils.relHeight(80),
                "gc fan race rival scan",
            )
        return rivalBitmap != null && LabelRivalRacer.check(game.imageUtils, region = intArrayOf(0, 0, 0, 0), sourceBitmap = rivalBitmap)
    }
}
