package com.steve1316.uma_android_automation.bot

import android.accessibilityservice.AccessibilityService
import android.graphics.Bitmap
import android.os.Build
import android.os.SystemClock
import android.util.Log
import com.steve1316.automation_library.utils.BotService
import com.steve1316.automation_library.utils.DiscordUtils
import com.steve1316.automation_library.utils.ImageUtils.ScaleConfidenceResult
import com.steve1316.automation_library.utils.MessageLog
import com.steve1316.automation_library.utils.SQLiteSettingsManager
import com.steve1316.automation_library.utils.SettingsHelper
import com.steve1316.uma_android_automation.BuildConfig
import com.steve1316.uma_android_automation.CareerLaunchNavigator
import com.steve1316.uma_android_automation.SessionTally
import com.steve1316.uma_android_automation.StartModule
import com.steve1316.uma_android_automation.VeteranInspirationReader
import com.steve1316.uma_android_automation.VeteranInspirationScanner
import com.steve1316.uma_android_automation.VeteranProtectionScanner
import com.steve1316.uma_android_automation.VeteranRosterReader
import com.steve1316.uma_android_automation.VeteranRosterScanner
import com.steve1316.uma_android_automation.careerResultAtEnd
import com.steve1316.uma_android_automation.components.ButtonBack
import com.steve1316.uma_android_automation.components.ButtonCancel
import com.steve1316.uma_android_automation.components.ButtonCareerEndSkills
import com.steve1316.uma_android_automation.components.ButtonChangeRunningStyle
import com.steve1316.uma_android_automation.components.ButtonClose
import com.steve1316.uma_android_automation.components.ButtonCloseWide
import com.steve1316.uma_android_automation.components.ButtonCompleteCareer
import com.steve1316.uma_android_automation.components.ButtonConfirm
import com.steve1316.uma_android_automation.components.ButtonCraneGame
import com.steve1316.uma_android_automation.components.ButtonCraneGameOk
import com.steve1316.uma_android_automation.components.ButtonDetails
import com.steve1316.uma_android_automation.components.ButtonEventProgressChevron
import com.steve1316.uma_android_automation.components.ButtonHomeFansInfo
import com.steve1316.uma_android_automation.components.ButtonHomeFullStats
import com.steve1316.uma_android_automation.components.ButtonInfirmary
import com.steve1316.uma_android_automation.components.ButtonInfirmaryGrandConcert
import com.steve1316.uma_android_automation.components.ButtonInfirmaryGrandmasters
import com.steve1316.uma_android_automation.components.ButtonInheritance
import com.steve1316.uma_android_automation.components.ButtonNext
import com.steve1316.uma_android_automation.components.ButtonNextRaceEnd
import com.steve1316.uma_android_automation.components.ButtonOk
import com.steve1316.uma_android_automation.components.ButtonRace
import com.steve1316.uma_android_automation.components.ButtonRaceExclamation
import com.steve1316.uma_android_automation.components.ButtonRaces
import com.steve1316.uma_android_automation.components.ButtonSkillListFullStats
import com.steve1316.uma_android_automation.components.ButtonRaceStrategyEnd
import com.steve1316.uma_android_automation.components.ButtonRaceStrategyFront
import com.steve1316.uma_android_automation.components.ButtonRaceStrategyLate
import com.steve1316.uma_android_automation.components.ButtonRaceStrategyPace
import com.steve1316.uma_android_automation.components.ButtonRecreation
import com.steve1316.uma_android_automation.components.ButtonRecreationGrandmasters
import com.steve1316.uma_android_automation.components.ButtonRest
import com.steve1316.uma_android_automation.components.ButtonRestAndRecreation
import com.steve1316.uma_android_automation.components.ButtonInterface
import com.steve1316.uma_android_automation.components.ButtonRacesGrandConcert
import com.steve1316.uma_android_automation.components.ButtonTreeGrandmasters
import com.steve1316.uma_android_automation.components.ButtonShop
import com.steve1316.uma_android_automation.components.ButtonShopTrackblazer
import com.steve1316.uma_android_automation.components.ButtonSkills
import com.steve1316.uma_android_automation.components.ButtonSkip
import com.steve1316.uma_android_automation.components.ButtonSkipOff
import com.steve1316.uma_android_automation.components.ButtonSkipOn
import com.steve1316.uma_android_automation.components.ButtonTraining
import com.steve1316.uma_android_automation.components.ButtonTryAgain
import com.steve1316.uma_android_automation.components.ButtonUnityCupRace
import com.steve1316.uma_android_automation.components.ButtonUnityCupRaceFinal
import com.steve1316.uma_android_automation.components.ButtonViewResults
import com.steve1316.uma_android_automation.components.isGestureAborted
import com.steve1316.uma_android_automation.components.DialogInterface
import com.steve1316.uma_android_automation.components.DialogUtils
import com.steve1316.uma_android_automation.components.IconDialogScrollListBottomRight
import com.steve1316.uma_android_automation.components.IconDialogScrollListTopLeft
import com.steve1316.uma_android_automation.components.IconGoalRibbon
import com.steve1316.uma_android_automation.components.IconInfirmaryEventHeader
import com.steve1316.uma_android_automation.components.IconOneFreePerDayTooltip
import com.steve1316.uma_android_automation.components.IconRaceDayRibbon
import com.steve1316.uma_android_automation.components.IconRaceNotEnoughFans
import com.steve1316.uma_android_automation.components.IconRecreationDate
import com.steve1316.uma_android_automation.components.IconRecreationDateOpen
import com.steve1316.uma_android_automation.components.IconTazuna
import com.steve1316.uma_android_automation.components.IconTrainingEventHorseshoe
import com.steve1316.uma_android_automation.components.LabelEnergy
import com.steve1316.uma_android_automation.components.LabelEventProgress
import com.steve1316.uma_android_automation.components.LabelOrdinaryCuties
import com.steve1316.uma_android_automation.components.LabelRecreationDateComplete
import com.steve1316.uma_android_automation.components.LabelRecreationUmamusume
import com.steve1316.uma_android_automation.components.LabelScheduledRace
import com.steve1316.uma_android_automation.components.LabelStatTableHeaderSkillPoints
import com.steve1316.uma_android_automation.components.LabelUmamusumeClassFans
import com.steve1316.uma_android_automation.components.LabelSkillListScreenSkillPoints
import com.steve1316.uma_android_automation.components.LabelSkillListScreenSkillPointsV2
import com.steve1316.uma_android_automation.types.Aptitude
import com.steve1316.uma_android_automation.types.BoundingBox
import com.steve1316.uma_android_automation.types.DateMonth
import com.steve1316.uma_android_automation.types.DatePhase
import com.steve1316.uma_android_automation.types.DateYear
import com.steve1316.uma_android_automation.types.FanCountClass
import com.steve1316.uma_android_automation.types.GameDate
import com.steve1316.uma_android_automation.types.Mood
import com.steve1316.uma_android_automation.types.RunningStyle
import com.steve1316.uma_android_automation.types.SkillList
import com.steve1316.uma_android_automation.types.StatName
import com.steve1316.uma_android_automation.types.TrackDistance
import com.steve1316.uma_android_automation.types.Trainee
import com.steve1316.uma_android_automation.types.withPurchasedTiers
import com.steve1316.uma_android_automation.utils.OutcomeCorpus
import com.steve1316.uma_android_automation.utils.OwnInputProbeResult
import com.steve1316.uma_android_automation.utils.InCareerSkipFix
import com.steve1316.uma_android_automation.utils.PersistentSkipState
import com.steve1316.uma_android_automation.utils.PersistentSkipStateLog
import com.steve1316.uma_android_automation.utils.SKIP_PILL_CENTRE_X_FRACTION
import com.steve1316.uma_android_automation.utils.SKIP_PILL_CENTRE_Y_FRACTION
import com.steve1316.uma_android_automation.utils.ScreenBand
import com.steve1316.uma_android_automation.utils.gameY
import com.steve1316.uma_android_automation.utils.isMappedSurface
import com.steve1316.uma_android_automation.utils.onScreen
import com.steve1316.uma_android_automation.utils.SkipFixOutcome
import com.steve1316.uma_android_automation.utils.SparkPixelSampler
import com.steve1316.uma_android_automation.utils.grandConcertCareerScreenMarkersPresent
import com.steve1316.uma_android_automation.utils.grandConcertTopHeaderPresent
import com.steve1316.uma_android_automation.utils.grandmastersCareerScreenMarkersPresent
import com.steve1316.uma_android_automation.utils.grandmastersTreeButtonPresent
import com.steve1316.uma_android_automation.utils.scenarioTopBandGoalCardWhite
import com.steve1316.uma_android_automation.utils.PagedHelpGeometry
import com.steve1316.uma_android_automation.utils.miscNextBackSwapStreak
import com.steve1316.uma_android_automation.utils.pagedHelpDialogPresent
import com.steve1316.uma_android_automation.utils.skipOffPillByColour
import com.steve1316.uma_android_automation.utils.ProgressEvent
import com.steve1316.uma_android_automation.utils.ProgressNotification
import com.steve1316.uma_android_automation.utils.ProgressTracker
import com.steve1316.uma_android_automation.utils.StatReadPlausibility
import com.steve1316.uma_android_automation.utils.RssGc
import com.steve1316.uma_android_automation.utils.StatusBoard
import com.steve1316.uma_android_automation.utils.pillVisible
import com.steve1316.uma_android_automation.utils.classifyPersistentSkip
import com.steve1316.uma_android_automation.utils.ScrollList
import com.steve1316.uma_android_automation.utils.TraineeNameMatcher
import com.steve1316.uma_android_automation.utils.VeteranIdentityNames
import com.steve1316.uma_android_automation.utils.VeteranIdentityCatalog
import com.steve1316.uma_android_automation.utils.tapCanonical
import com.steve1316.uma_scoring.RankAptitudes
import com.steve1316.uma_scoring.SkillScoreInput
import com.steve1316.uma_scoring.estimateRank
import org.json.JSONArray
import org.json.JSONObject
import org.opencv.core.Point
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** Defines an exception for breaking from the main loop when conditions are met.
 *
 * @param message A helpful message describing what breakpoint we hit.
 */
class CampaignBreakpointException(message: String) : Exception(message)

/** Runs [fallback] only when a scenario Try Again hook returns null. */
internal fun <T> dispatchTryAgainWithScenarioHook(
    scenarioHookResult: T?,
    fallback: () -> T,
): T = scenarioHookResult ?: fallback()

/**
 * Action for an uncovered Try Again dialog (no active race record from this run):
 * - With `disableRaceRetries` on and `enableCompleteCareerOnFailure` off, stop cleanly with the
 *   dialog left open so a mandatory goal race is not ended by Cancel against the player's setting.
 * - Otherwise fail closed with Cancel (no Alarm Clock or Carat spend).
 */
internal enum class UncoveredTryAgainAction {
    CANCEL_DIALOG,
    STOP_KEEPING_DIALOG_OPEN,
}

internal fun decideUncoveredTryAgainAction(
    disableRaceRetries: Boolean,
    enableCompleteCareerOnFailure: Boolean,
): UncoveredTryAgainAction =
    if (disableRaceRetries && !enableCompleteCareerOnFailure) {
        UncoveredTryAgainAction.STOP_KEEPING_DIALOG_OPEN
    } else {
        UncoveredTryAgainAction.CANCEL_DIALOG
    }

/** Action for a covered Try Again dialog when `disableRaceRetries` is enabled. */
internal enum class DisabledRetriesTryAgainAction {
    USE_FREE_RETRY,
    CANCEL_ORDINARY_RACE,
    COMPLETE_CAREER_ON_FAILURE,
    STOP_AT_DIALOG,
}

internal fun decideDisabledRetriesTryAgainAction(
    enableFreeRaceRetry: Boolean,
    freeRetryShown: Boolean,
    runningGoalRace: Boolean,
    enableCompleteCareerOnFailure: Boolean,
    alarmClockPolicySkipped: Boolean = false,
    raceRetriesRemaining: Int = 1,
): DisabledRetriesTryAgainAction =
    when {
        enableFreeRaceRetry && freeRetryShown && !alarmClockPolicySkipped && raceRetriesRemaining > 0 ->
            DisabledRetriesTryAgainAction.USE_FREE_RETRY
        !runningGoalRace -> DisabledRetriesTryAgainAction.CANCEL_ORDINARY_RACE
        enableCompleteCareerOnFailure -> DisabledRetriesTryAgainAction.COMPLETE_CAREER_ON_FAILURE
        else -> DisabledRetriesTryAgainAction.STOP_AT_DIALOG
    }

/**
 * Routes a Try Again dialog through the uncovered fail-closed guard BEFORE any scenario hook or
 * standard retry path so an unknown resumed dialog never spends an Alarm Clock or Carats.
 */
internal fun <T> dispatchTryAgainDialog(
    hasActiveRaceContext: Boolean,
    runningGoalRace: Boolean,
    onUncovered: () -> T,
    onCovered: () -> T,
): T =
    if (Racing.shouldFailClosedOnUncoveredTryAgain(hasActiveRaceContext, runningGoalRace)) {
        onUncovered()
    } else {
        onCovered()
    }

/**
 * Persists incremented retry counters BEFORE tapping Try Again.
 * - If persistence fails, rolls back in-memory counters and returns false so the caller declines
 *   without tapping Try Again (preventing an unpersisted spend past the per-race cap).
 * - If the Try Again tap misses, rolls back and re-persists the prior count while returning true
 *   so the caller leaves the dialog open for the next tick instead of immediately tapping Cancel.
 */
internal fun executeStandardTryAgainRetry(
    applyRetryingFlag: () -> Unit,
    restoreRetryingFlag: () -> Unit,
    getRaceRetries: () -> Int,
    setRaceRetries: (Int) -> Unit,
    getRetriesThisRace: () -> Int,
    setRetriesThisRace: (Int) -> Unit,
    persistProgress: () -> Boolean,
    onPersistFailed: () -> Unit,
    waitBeforeTap: () -> Unit,
    tapTryAgain: () -> Boolean,
    onTapMissed: () -> Unit,
): Boolean {
    val prevRaceRetries = getRaceRetries()
    val prevRetriesThisRace = getRetriesThisRace()
    applyRetryingFlag()
    setRaceRetries(prevRaceRetries - 1)
    setRetriesThisRace(prevRetriesThisRace + 1)
    if (!persistProgress()) {
        restoreRetryingFlag()
        setRaceRetries(prevRaceRetries)
        setRetriesThisRace(prevRetriesThisRace)
        onPersistFailed()
        return false
    }
    waitBeforeTap()
    if (!tapTryAgain()) {
        restoreRetryingFlag()
        setRaceRetries(prevRaceRetries)
        setRetriesThisRace(prevRetriesThisRace)
        persistProgress()
        onTapMissed()
    }
    return true
}

/**
 * Executes the daily free retry when `disableRaceRetries` is enabled.
 * Counts the retry only after the dialog closes so a stuck free-retry dialog or
 * ineffective tap never inflates [retriesThisRace] (which scales the race timeout budget).
 */
internal fun executeDisabledFreeRetry(
    getRaceRetries: () -> Int,
    setRaceRetries: (Int) -> Unit,
    getRetriesThisRace: () -> Int,
    setRetriesThisRace: (Int) -> Unit,
    tapFreeRetryOk: () -> Boolean,
    waitAfterTap: () -> Unit,
    isTryAgainStillOpen: () -> Boolean,
    persistProgress: () -> Boolean,
): Boolean {
    val tapped = tapFreeRetryOk()
    waitAfterTap()
    if (tapped && !isTryAgainStillOpen()) {
        setRaceRetries((getRaceRetries() - 1).coerceAtLeast(0))
        setRetriesThisRace(getRetriesThisRace() + 1)
        persistProgress()
        return true
    }
    return false
}

/**
 * Bounds consecutive failed mandatory-prep or standalone-race entries before yielding to
 * [Campaign]'s unknown-screen recovery ladder. After a game restart increments
 * `gameRestartAttemptsThisEpisode` while exhausted, grants one bounded post-restart retry.
 */
internal class RaceScreenAbortGuard(
    val maxConsecutiveAborts: Int = 2,
    val maxPostRestartRetries: Int = 1,
) {
    var consecutiveAborts: Int = 0
        private set
    private var lastSeenRestartAttempts: Int = 0
    private var postRestartRetriesGranted: Int = 0

    fun isExhausted(): Boolean = consecutiveAborts >= maxConsecutiveAborts

    fun recordAbort(): Boolean {
        consecutiveAborts++
        return isExhausted()
    }

    fun syncRestartAttempts(restartAttempts: Int) {
        if (restartAttempts < lastSeenRestartAttempts) {
            lastSeenRestartAttempts = restartAttempts
            return
        }
        if (restartAttempts > lastSeenRestartAttempts) {
            lastSeenRestartAttempts = restartAttempts
            if (isExhausted() && postRestartRetriesGranted < maxPostRestartRetries) {
                postRestartRetriesGranted++
                consecutiveAborts = (maxConsecutiveAborts - 1).coerceAtLeast(0)
            }
        }
    }

    fun reset() {
        consecutiveAborts = 0
        lastSeenRestartAttempts = 0
        postRestartRetriesGranted = 0
    }
}

internal enum class SpecialRacePreCheckOutcome {
    PROCEED,
    STOP_BEFORE_FINALS,
    STOP_AT_DATE,
    STOP_ON_MANDATORY_RACE,
}

/**
 * Special race screens (GR/WBC/SWBC) have no date banner, so a fresh date either came from a
 * live update or from an exact prior-turn observation; an inexact/unobserved date stays stale.
 */
internal fun specialRaceDateIsFresh(
    lastUpdateSucceeded: Boolean,
    dayObserved: Boolean,
    lastUpdateDayExact: Boolean,
): Boolean = lastUpdateSucceeded || (dayObserved && lastUpdateDayExact)

/**
 * Shared pre-flight stop gate for standalone special race days (GR/WBC/SWBC) so they honor
 * scenario detection, career observation, Stop Before Finals, Stop at Date, and Stop on Mandatory
 * Race before any Race button is tapped.
 */
internal fun evaluateSpecialRacePreChecks(
    enableStopBeforeFinals: Boolean,
    enableStopAtDate: Boolean,
    enableStopOnMandatoryRace: Boolean,
    isFinaleSeason: Boolean,
    dayAlreadyObserved: Boolean = false,
    onCheckScenario: () -> Unit,
    onMarkCareerObserved: () -> Unit,
    onResetTurnFlags: () -> Unit,
    onTryUpdateDate: () -> Unit,
    readDateFresh: () -> Boolean,
    onCheckFinalsStop: (Boolean) -> Boolean,
    onCheckStopAtDate: (Boolean) -> Boolean,
): SpecialRacePreCheckOutcome {
    onCheckScenario()
    onMarkCareerObserved()
    onResetTurnFlags()
    if ((enableStopBeforeFinals || enableStopAtDate) && !isFinaleSeason && !dayAlreadyObserved) {
        onTryUpdateDate()
    }
    val dateFresh = readDateFresh()
    if (enableStopBeforeFinals && onCheckFinalsStop(dateFresh)) {
        return SpecialRacePreCheckOutcome.STOP_BEFORE_FINALS
    }
    if (enableStopAtDate && onCheckStopAtDate(dateFresh)) {
        return SpecialRacePreCheckOutcome.STOP_AT_DATE
    }
    if (enableStopOnMandatoryRace) {
        return SpecialRacePreCheckOutcome.STOP_ON_MANDATORY_RACE
    }
    return SpecialRacePreCheckOutcome.PROCEED
}

/** Defines an enum representing the various actions the bot can take when at the Main screen.
 */
enum class MainScreenAction {
    /** Indicates a racing action. */
    RACE,

    /** Indicates a training action. */
    TRAIN,

    /** Indicates a resting action. */
    REST,

    /** Indicates a mood recovery action. */
    RECOVER_MOOD,

    /** Indicates a scheduled support-card recreation ("dating") outing. */
    DATE,

    /** Indicates no action. */
    NONE,
}

/** [turnAdvanced] lets the RACE branch rearm the shadow CareerState latch when the fallback trained or recovered instead of just backing out. */
data class RaceFallbackOutcome(
    val shouldStopForMandatoryRace: Boolean,
    val turnAdvanced: Boolean,
)

/** Runs [action]; when it stops the run, runs [close] once and passes the stop on. */
internal inline fun closingOnStop(close: () -> Unit, action: () -> Unit) {
    try {
        action()
    } catch (e: InterruptedException) {
        close()
        throw e
    }
}

/**
 * Safe canonical tap coordinates inside the upper character portrait viewport for advancing event cutscenes.
 * Kept strictly below top HUD/event title banners (`y <= 390`), strictly above all 3- and 5-option event
 * cards (`y >= 720`, including "Those Who Ran Before" rows at `874/1072/1270`), strictly above all Main
 * screen stats and action buttons (`y >= 1150`, where `(360, 1620)` landed on Recreation), and clear of
 * left/right scenario sidebars so an advance tap is a harmless no-op if the screen transitions to Main.
 */
internal const val EVENT_CUTSCENE_ADVANCE_TAP_X: Double = 540.0
internal const val EVENT_CUTSCENE_ADVANCE_TAP_Y: Double = 520.0

/**
 * Stop predicate for closing the Umamusume Details dialog after a bot-initiated trainee-mismatch
 * stop: bypasses the bot's own stop flag (which carries [StartModule.queueStopReason] != null)
 * while still aborting on a player Stop, service shutdown, or thread interrupt.
 */
internal fun isDetailsCloseAbortedByUserStop(): Boolean =
    !BotService.isRunning ||
        Thread.currentThread().isInterrupted ||
        (StartModule.queueStopRequested && StartModule.queueStopReason == null)

/** A trainee name without its leading "[Outfit]" title. */
internal fun deOutfitTraineeName(name: String): String {
    val stripped = name.replace(Regex("^\\s*\\[[^\\]]*\\]\\s*"), "").trim()
    return stripped.ifEmpty { name.trim() }
}

/**
 * The known character [inCareer] confidently names when that is not [target]'s own character, else null. Only a read that matches a real
 * character name at [threshold] counts, and any candidate that is the target's character wins, so a noisy read never stops a career.
 */
internal fun confidentOtherTrainee(inCareer: String, target: String, characters: List<String>, threshold: Double): String? {
    val read = deOutfitTraineeName(inCareer)
    val targetCharacter = deOutfitTraineeName(target)
    val named = characters.filter { TraineeNameMatcher.score(it, read) >= threshold }
    if (named.isEmpty() || named.any { TraineeNameMatcher.score(it, targetCharacter) >= threshold }) return null
    return named.maxByOrNull { TraineeNameMatcher.score(it, read) }
}

/** The Campaign subclass is fixed when Game is built, so a slot whose scenario differs from the running one cannot be repaired mid-career. */
internal fun rotationSlotScenarioMismatch(slotScenario: String, runningScenario: String): Boolean =
    slotScenario.isNotEmpty() && GrandConcertScenario.normalizeScenarioKey(slotScenario) != runningScenario

/** The slot a career-start check compares: the run's live slot when it holds [target], else the first [target] slot in [runningScenario] (one
 * trainee may hold slots in several scenarios), else her first slot; -1 when she holds none. */
internal fun rotationSlotForCheck(names: List<String>, slotScenario: (Int) -> String, target: String, liveSlot: Int, runningScenario: String): Int {
    if (names.getOrNull(liveSlot) == target) return liveSlot
    val slots = names.indices.filter { names[it] == target }
    return slots.firstOrNull { !rotationSlotScenarioMismatch(slotScenario(it), runningScenario) } ?: slots.firstOrNull() ?: -1
}

/** An Infirmary read that allows a tap: only an explicit enabled read. A null (button not found on this frame) or a disabled read means no tap. */
internal fun infirmaryReadsEnabled(disabledRead: Boolean?): Boolean = disabledRead == false

/**
 * Recreation buttons tried in order for a given scenario. Non-Grandmasters scenarios check only
 * [ButtonRecreation] once, preserving their exact single-template lookup path.
 */
internal fun recreationButtonsForScenario(scenario: String): List<ButtonInterface> =
    if (GrandmastersScenario.matches(scenario)) {
        listOf(ButtonRecreationGrandmasters, ButtonRecreation)
    } else {
        listOf(ButtonRecreation)
    }

/**
 * The scenarios whose own button shows on every career-screen turn, with its name for the player. Only these are proven wrong by a
 * missing button: Unity Cup's race button shows on race turns only, and URA Finale has none.
 */
internal val STEADY_SCENARIO_BUTTONS: Map<String, String> =
    mapOf(
        GrandConcertScenario.KEY to "Races button or top markers",
        GrandmastersScenario.KEY to "Tree button or top header",
    )

/**
 * Resolves scenario-button matches plus the Grand Concert and Grandmasters top-band probes.
 * - The Grandmasters header fallback only proves Grandmasters when no other scenario's own
 *   exclusive marker (Grand Concert Performance Points/Hype, Trackblazer Shop, Unity Cup
 *   Race/Final) matched on the same frame. A locked-Tree Grandmasters turn-1/2 frame may still
 *   match [ButtonRacesGrandConcert] on the shared narrow 4-button Races slot, which is not an
 *   exclusive Grand Concert marker.
 * - Grand Concert is suppressed only when it came solely from that shared narrow Races button,
 *   never when [grandConcertMarkersMatched] proved Grand Concert's own top-band markers.
 */
internal fun resolveDetectedCareerScenarios(
    buttonMatches: Set<String>,
    grandConcertMarkersMatched: Boolean,
    grandmastersHeaderMatched: Boolean,
): Set<String> {
    val exclusiveNonGm =
        (buttonMatches - GrandmastersScenario.KEY - GrandConcertScenario.KEY) +
            if (grandConcertMarkersMatched) setOf(GrandConcertScenario.KEY) else emptySet()
    val gmByTree = GrandmastersScenario.KEY in buttonMatches
    val gmDetected = gmByTree || (grandmastersHeaderMatched && exclusiveNonGm.isEmpty())
    val detected =
        buildSet {
            addAll(buttonMatches)
            if (grandConcertMarkersMatched) add(GrandConcertScenario.KEY)
            if (gmDetected) add(GrandmastersScenario.KEY)
        }
    return if (gmDetected && !grandConcertMarkersMatched) {
        detected - GrandConcertScenario.KEY
    } else {
        detected
    }
}

/** Unproven passes in a row whose career screen did not hold for the recheck before the check fails closed. */
internal const val MAX_INCONCLUSIVE_SCENARIO_CHECKS = 3

/** Retries waiting for a heads-up notification or Connecting banner to clear the top Goal card before look 1. */
internal const val SCENARIO_HEADER_CLEAR_MAX_TRIES = 6

/** Delay between top-band clear checks, sized to outlast the "Automation is now running" notification. */
internal const val SCENARIO_HEADER_CLEAR_WAIT_SECONDS = 1.5

internal enum class ScenarioCheckStep { PLAY, RETRY, STOP }

/**
 * An unproven pass stops when the career screen still shows ([screenHeld]). One that lost the screen plays no turn and checks again on
 * the next pass, until the [MAX_INCONCLUSIVE_SCENARIO_CHECKS]th in a row, counted from [inconclusiveBefore], stops too: never play on unproven.
 */
internal fun scenarioCheckStep(unproven: Boolean, screenHeld: Boolean, inconclusiveBefore: Int): ScenarioCheckStep =
    when {
        !unproven -> ScenarioCheckStep.PLAY
        screenHeld || inconclusiveBefore + 1 >= MAX_INCONCLUSIVE_SCENARIO_CHECKS -> ScenarioCheckStep.STOP
        else -> ScenarioCheckStep.RETRY
    }

/**
 * Combines raw scenario-button template hits with the pixel probes for the Grandmasters Tree slot,
 * top-band Goal-card clearance, Grand Concert Performance Points/Hype markers, and Grandmasters
 * top-band chrome into one [ScenarioScreenRead].
 */
internal fun readScenarioScreenFromProbes(
    matchedButtons: Set<String>,
    sampler: SparkPixelSampler,
    width: Int,
    height: Int,
): ScenarioScreenRead {
    val matched = matchedButtons.toMutableSet()
    if (GrandmastersScenario.KEY !in matched && grandmastersTreeButtonPresent(sampler, width, height)) {
        matched.add(GrandmastersScenario.KEY)
    }
    val headerClear = scenarioTopBandGoalCardWhite(sampler, width, height)
    val grandConcertMarkers = grandConcertCareerScreenMarkersPresent(sampler, width, height)
    val grandConcertHeader = grandConcertTopHeaderPresent(sampler, width, height)
    val grandmastersHeader =
        GrandmastersScenario.KEY !in matched &&
            !grandConcertMarkers &&
            !grandConcertHeader &&
            (matched - GrandConcertScenario.KEY).isEmpty() &&
            grandmastersCareerScreenMarkersPresent(sampler, width, height)
    val scenarios =
        resolveDetectedCareerScenarios(
            buttonMatches = matched,
            grandConcertMarkersMatched = grandConcertMarkers,
            grandmastersHeaderMatched = grandmastersHeader,
        )
    return ScenarioScreenRead(
        scenarios = scenarios,
        grandConcertMarkersMatched = grandConcertMarkers,
        headerClear = headerClear,
        grandConcertHeaderMatched = grandConcertHeader,
    )
}

/** One capture's detected scenarios plus whether Grand Concert's own markers, clear header, or lavender top chrome were seen. */
internal data class ScenarioScreenRead(
    val scenarios: Set<String>,
    val grandConcertMarkersMatched: Boolean = false,
    val headerClear: Boolean = true,
    val grandConcertHeaderMatched: Boolean = false,
)

/**
 * Captures until [isHeaderClear] passes or [maxTries] captures have been taken, waiting via [waitSettle]
 * between tries. Returns the first clear capture, or the last capture taken if the top band stayed covered.
 */
internal inline fun <T> awaitScenarioHeaderClear(
    maxTries: Int = SCENARIO_HEADER_CLEAR_MAX_TRIES,
    capture: () -> T,
    isHeaderClear: (T) -> Boolean,
    waitSettle: () -> Unit,
    onFinished: (tries: Int, cleared: Boolean) -> Unit = { _, _ -> },
): T {
    var last = capture()
    var attempt = 1
    var cleared = isHeaderClear(last)
    while (!cleared && attempt < maxTries) {
        waitSettle()
        last = capture()
        attempt++
        cleared = isHeaderClear(last)
    }
    onFinished(attempt, cleared)
    return last
}

/** One INFO log line when [awaitScenarioHeaderClear] needed more than one try or timed out; null when try 1 was clear. */
internal fun scenarioHeaderWaitLogMessage(
    tries: Int,
    cleared: Boolean,
    waitSecondsPerRetry: Double = SCENARIO_HEADER_CLEAR_WAIT_SECONDS,
): String? {
    if (cleared && tries <= 1) return null
    val waitedSeconds = (tries - 1).coerceAtLeast(0) * waitSecondsPerRetry
    val waitedText = String.format(java.util.Locale.US, "%.1f", waitedSeconds)
    val tryLabel = if (tries == 1) "1 try" else "$tries tries"
    return if (cleared) {
        "[CONFIG_DRIFT] Top header cleared after $tryLabel (${waitedText}s wait)."
    } else {
        "[CONFIG_DRIFT] Top header stayed covered after $tryLabel (${waitedText}s wait); continuing scenario check."
    }
}

/**
 * Whether a single capture proves [configured]. For Grand Concert, the shared narrow Races button
 * alone is ambiguous with a locked-Tree Grandmasters career when the top band is covered, so
 * Grand Concert requires either its own top-band markers or a clear Goal-card top band.
 */
internal fun provesScenario(configured: String, read: ScenarioScreenRead): Boolean =
    when (configured) {
        GrandConcertScenario.KEY ->
            read.scenarios == setOf(GrandConcertScenario.KEY) &&
                (read.grandConcertMarkersMatched || (read.headerClear && read.grandConcertHeaderMatched))
        else -> read.scenarios == setOf(configured)
    }

/**
 * True only when every core stat has a positive read so [Campaign.updateEstimatedRank] never feeds
 * unread `-1` stats (clamped to 0 by `statScore`) into a 10x-low score estimate after a resume.
 */
internal fun hasCompleteStatsForRankEstimate(
    hasUpdatedStats: Boolean,
    speed: Int,
    stamina: Int,
    power: Int,
    guts: Int,
    wit: Int,
): Boolean = hasUpdatedStats && speed > 0 && stamina > 0 && power > 0 && guts > 0 && wit > 0

/**
 * Coordinates inconclusive re-entered scenario retries with [Campaign.process] so a deferred
 * [ReEnteredScenarioDecision.Retry] or [ReEnteredScenarioDecision.RetryHeaderCovered] returns
 * immediately before any event, race, or misc turn action can run on that tick.
 */
internal class ReEnteredScenarioTickGate {
    var inconclusiveChecks: Int = 0
        private set
    var deferredThisTick: Boolean = false
        private set

    fun beginTick() {
        deferredThisTick = false
    }

    fun consumeDeferredTick(): Boolean {
        if (!deferredThisTick) return false
        deferredThisTick = false
        return true
    }

    fun applyDecision(
        decision: ReEnteredScenarioDecision,
        onRetry: (headerCovered: Boolean, attempt: Int) -> Unit,
        onTerminal: (ReEnteredScenarioDecision) -> Boolean,
    ): Boolean {
        if (decision == ReEnteredScenarioDecision.Retry || decision == ReEnteredScenarioDecision.RetryHeaderCovered) {
            inconclusiveChecks++
            deferredThisTick = true
            onRetry(decision == ReEnteredScenarioDecision.RetryHeaderCovered, inconclusiveChecks)
            return false
        }
        inconclusiveChecks = 0
        return onTerminal(decision)
    }
}

/** Whether [checkReEnteredCareerScenario] must take a second capture after [first]. */
internal fun needsSecondMainScenarioLook(configured: String, first: ScenarioScreenRead): Boolean =
    when {
        // Grand Concert shares the narrow Races button with locked-Tree Grandmasters, so never skip
        // the second look under Grand Concert settings.
        configured == GrandConcertScenario.KEY -> true
        provesScenario(configured, first) -> false
        first.scenarios.isEmpty() && configured !in STEADY_SCENARIO_BUTTONS -> false
        else -> true
    }

/** Whether [checkRaceDayCareerScenario] must take a second capture after [first]. */
internal fun needsSecondRaceDayScenarioLook(configured: String, first: ScenarioScreenRead): Boolean =
    when {
        configured == GrandConcertScenario.KEY -> true
        provesScenario(configured, first) -> false
        first.scenarios.isEmpty() -> false
        else -> true
    }

internal sealed class ReEnteredScenarioDecision {
    data class Play(val confirmed: Boolean) : ReEnteredScenarioDecision()

    data object Retry : ReEnteredScenarioDecision()

    data object RetryHeaderCovered : ReEnteredScenarioDecision()

    data object StopUnproven : ReEnteredScenarioDecision()

    data object StopHeaderCovered : ReEnteredScenarioDecision()

    data class StopForeign(val foreign: String) : ReEnteredScenarioDecision()
}

/**
 * Whether a [ReEnteredScenarioDecision.Play] result should latch `bCareerScenarioChecked = true`.
 * Unconfirmed plays that still saw a foreign scenario hit stay unlatched so the next main-screen
 * pass re-checks once the ambiguous frame clears.
 */
internal fun shouldLatchCareerScenarioChecked(
    decision: ReEnteredScenarioDecision,
    configured: String,
    first: ScenarioScreenRead,
    second: ScenarioScreenRead,
): Boolean =
    decision is ReEnteredScenarioDecision.Play &&
        (decision.confirmed || ((first.scenarios + second.scenarios) - configured).isEmpty())

/**
 * True when Grand Concert matched only via the shared narrow Races button and both captures had a
 * covered top band with no Grand Concert top-band markers, so Grand Concert could not be told apart
 * from a locked-Tree Grandmasters career.
 */
internal fun isCoveredGrandConcertHeader(
    configured: String,
    first: ScenarioScreenRead,
    second: ScenarioScreenRead,
): Boolean =
    configured in setOf(GrandConcertScenario.KEY, GrandmastersScenario.KEY) &&
        (first.scenarios + second.scenarios) == setOf(GrandConcertScenario.KEY) &&
        !first.grandConcertMarkersMatched &&
        !second.grandConcertMarkersMatched &&
        !first.headerClear &&
        !second.headerClear

internal fun reEnteredScenarioRetryLogMessage(
    headerCovered: Boolean,
    attempt: Int,
    seenOther: Set<String> = emptySet(),
): String =
    when {
        headerCovered ->
            "[CONFIG_DRIFT] Top of the screen stayed covered so Grand Concert could not be told from Grandmasters, " +
                "and the career screen did not hold for the recheck; checking again on the next pass ($attempt/$MAX_INCONCLUSIVE_SCENARIO_CHECKS)."
        seenOther.isNotEmpty() ->
            "[CONFIG_DRIFT] Scenario markers disagreed across two looks (saw ${seenOther.sorted().joinToString()}), " +
                "and the career screen did not hold for the recheck; checking again on the next pass ($attempt/$MAX_INCONCLUSIVE_SCENARIO_CHECKS)."
        else ->
            "[CONFIG_DRIFT] No scenario button on two looks, but the career screen did not hold for the recheck; " +
                "checking again on the next pass ($attempt/$MAX_INCONCLUSIVE_SCENARIO_CHECKS)."
    }

internal fun reEnteredScenarioUnprovenStopMessage(
    configured: String,
    seenOther: Set<String> = emptySet(),
    seenOnBothLooks: Boolean = false,
): String =
    if (seenOther.isNotEmpty()) {
        val lookPhrase = if (seenOnBothLooks) "across two looks" else "on one look"
        "Stopped: this career's screen showed ${seenOther.sorted().joinToString()} $lookPhrase and never confirmed $configured on two looks, " +
            "so it may be another scenario's career. The career is kept in the game."
    } else {
        "Stopped: this career's screen did not show the $configured ${STEADY_SCENARIO_BUTTONS.getValue(configured)} on two looks, " +
            "so it may be another scenario's career. The career is kept in the game."
    }

internal fun reEnteredScenarioHeaderCoveredStopMessage(): String =
    "Stopped: the top of the screen stayed covered on two looks, so Grand Concert could not be told from Grandmasters. " +
        "The career is kept in the game."

private val SHARED_NARROW_SCENARIOS: Set<String> = setOf(GrandmastersScenario.KEY, GrandConcertScenario.KEY)

internal const val AMBIGUOUS_NARROW_FOREIGN_SCENARIO: String = "Grandmasters or Grand Concert"

internal fun foreignScenarioMismatchMessage(foreign: String, configured: String): String =
    "Stopped on a scenario mismatch: the career in the game is a $foreign career, but this run loaded $configured settings. The career is kept in the game."

/**
 * When [configured] is neither Grandmasters nor Grand Concert and was not seen on either look,
 * restores 1.10.0's singleton-intersection foreign stop when one look mixed another button with the
 * shared foreign scenario (for example `{GM, TB}` then `{GM}` under URA Finale) and stops two
 * non-empty looks that stay within or anchor on the Grandmasters / Grand Concert narrow-Races pair.
 * Names [AMBIGUOUS_NARROW_FOREIGN_SCENARIO] whenever neither Grandmasters nor Grand Concert can be
 * told apart (for example two covered-header shared-Races captures).
 */
private fun sharedNarrowForeignScenario(
    configured: String,
    first: ScenarioScreenRead,
    second: ScenarioScreenRead,
): String? {
    if (configured in SHARED_NARROW_SCENARIOS) return null
    if (configured in first.scenarios || configured in second.scenarios) return null
    if (first.scenarios.isEmpty() || second.scenarios.isEmpty()) return null
    val singletonIntersection = (first.scenarios intersect second.scenarios).singleOrNull()
    if (singletonIntersection != null && singletonIntersection !in SHARED_NARROW_SCENARIOS) {
        return singletonIntersection
    }
    val firstOnlyNarrow = first.scenarios.all { it in SHARED_NARROW_SCENARIOS }
    val secondOnlyNarrow = second.scenarios.all { it in SHARED_NARROW_SCENARIOS }
    val bothTouchNarrow =
        first.scenarios.any { it in SHARED_NARROW_SCENARIOS } &&
            second.scenarios.any { it in SHARED_NARROW_SCENARIOS }
    if (singletonIntersection == null && !(bothTouchNarrow && (firstOnlyNarrow || secondOnlyNarrow))) {
        return null
    }
    val sawGm = GrandmastersScenario.KEY in first.scenarios || GrandmastersScenario.KEY in second.scenarios
    val sawGcExclusive = first.grandConcertMarkersMatched || second.grandConcertMarkersMatched
    val gcProven = provesScenario(GrandConcertScenario.KEY, first) || provesScenario(GrandConcertScenario.KEY, second)
    return when {
        sawGm && !sawGcExclusive -> GrandmastersScenario.KEY
        !sawGm && gcProven -> GrandConcertScenario.KEY
        else -> AMBIGUOUS_NARROW_FOREIGN_SCENARIO
    }
}

/**
 * Pure two-look decision for a career screen whose scenario this run did not pick.
 * - Under Grand Concert settings, Grandmasters seen on either look stops as a foreign mismatch.
 * - Another scenario seen on both looks without proving [configured] stops as a foreign mismatch.
 * - Under a third scenario, two looks that stay within Grandmasters/Grand Concert stop as foreign.
 * - Scenarios in [STEADY_SCENARIO_BUTTONS] never play on unless [configured] was proven on at
 *   least one look (including when the top band stayed covered on every capture or a non-matching
 *   first look was followed by an empty second look).
 */
internal fun evaluateReEnteredCareerScenario(
    configured: String,
    first: ScenarioScreenRead,
    second: ScenarioScreenRead,
    screenHeldAfterMiss: () -> Boolean,
    inconclusiveBefore: Int,
): ReEnteredScenarioDecision {
    if (configured == GrandConcertScenario.KEY &&
        !first.grandConcertMarkersMatched &&
        !second.grandConcertMarkersMatched &&
        (GrandmastersScenario.KEY in first.scenarios || GrandmastersScenario.KEY in second.scenarios)
    ) {
        return ReEnteredScenarioDecision.StopForeign(GrandmastersScenario.KEY)
    }
    val hasConflictingLook = configured == GrandConcertScenario.KEY && ((first.scenarios + second.scenarios) - configured).isNotEmpty()
    val proven = !hasConflictingLook && (provesScenario(configured, first) || provesScenario(configured, second))
    val foreign =
        if (proven) {
            null
        } else {
            (first.scenarios intersect second.scenarios).singleOrNull()?.takeIf { other ->
                other != configured && provesScenario(other, first) && provesScenario(other, second)
            } ?: sharedNarrowForeignScenario(configured, first, second)
        }
    if (foreign != null) return ReEnteredScenarioDecision.StopForeign(foreign)
    val unproven = configured in STEADY_SCENARIO_BUTTONS && !proven
    if (unproven) {
        val headerCovered = isCoveredGrandConcertHeader(configured, first, second)
        return when (scenarioCheckStep(unproven = true, screenHeld = screenHeldAfterMiss(), inconclusiveBefore = inconclusiveBefore)) {
            ScenarioCheckStep.RETRY -> if (headerCovered) ReEnteredScenarioDecision.RetryHeaderCovered else ReEnteredScenarioDecision.Retry
            ScenarioCheckStep.STOP -> if (headerCovered) ReEnteredScenarioDecision.StopHeaderCovered else ReEnteredScenarioDecision.StopUnproven
            ScenarioCheckStep.PLAY -> ReEnteredScenarioDecision.Play(confirmed = false)
        }
    }
    // Non-steady scenario (e.g. URA Finale): if one look saw a foreign scenario and the screen did
    // not hold for the other look, retry on the next pass rather than locking in Play(false).
    val seenOther = (first.scenarios + second.scenarios) - configured
    if (!proven && seenOther.isNotEmpty() && !screenHeldAfterMiss() && inconclusiveBefore + 1 < MAX_INCONCLUSIVE_SCENARIO_CHECKS) {
        return ReEnteredScenarioDecision.Retry
    }
    return ReEnteredScenarioDecision.Play(confirmed = proven)
}

internal sealed class RaceDayScenarioDecision {
    data object Confirm : RaceDayScenarioDecision()

    data class StopForeign(val foreign: String) : RaceDayScenarioDecision()

    data object LeaveUnconfirmed : RaceDayScenarioDecision()
}

/**
 * Pure two-look decision for a race-day career screen whose scenario this run did not pick.
 * Acts only on a proof (confirming [configured] or stopping on a foreign scenario) and leaves an
 * unconfirmed or covered read open for later passes.
 */
internal fun evaluateRaceDayCareerScenario(
    configured: String,
    first: ScenarioScreenRead,
    second: ScenarioScreenRead,
): RaceDayScenarioDecision {
    if (configured == GrandConcertScenario.KEY &&
        !first.grandConcertMarkersMatched &&
        !second.grandConcertMarkersMatched &&
        (GrandmastersScenario.KEY in first.scenarios || GrandmastersScenario.KEY in second.scenarios)
    ) {
        return RaceDayScenarioDecision.StopForeign(GrandmastersScenario.KEY)
    }
    val hasConflictingLook = configured == GrandConcertScenario.KEY && ((first.scenarios + second.scenarios) - configured).isNotEmpty()
    if (!hasConflictingLook && (provesScenario(configured, first) || provesScenario(configured, second))) {
        return RaceDayScenarioDecision.Confirm
    }
    val foreign =
        (first.scenarios intersect second.scenarios).singleOrNull()?.takeIf { other ->
            other != configured && provesScenario(other, first) && provesScenario(other, second)
        } ?: sharedNarrowForeignScenario(configured, first, second)
    if (foreign != null) return RaceDayScenarioDecision.StopForeign(foreign)
    return RaceDayScenarioDecision.LeaveUnconfirmed
}

// The stock Races button on every other scenario's career screen scores about 0.70 against the Grand Concert one,
// while a raised template confidence above 0.80 can miss a genuine Grand Concert Races button and trigger a false
// CAREER_SCENARIO_UNPROVEN stop. Keep a fixed bar between the ~0.70 cross-match score and real matches.
private const val SCENARIO_BUTTON_CONFIDENCE = 0.8

internal fun preHookObservedDateChange(
    dayBefore: Int,
    observedBefore: Boolean,
    dayAfter: Int,
    observedAfter: Boolean,
): Boolean = observedAfter && (!observedBefore || dayAfter != dayBefore)

/**
 * True when [Campaign.onBeforeMainScreenUpdate] already obtained a fresh exact date read on this
 * turn, so [Campaign.handleMainScreen] can skip a redundant follow-up `updateDate()` that could
 * otherwise misread Finale turns (for example clobbering Turn 74 with an inexact 73).
 */
internal fun shouldSkipFollowUpDateRead(
    preHookFresh: Boolean,
    preHookDayExact: Boolean,
    dayObserved: Boolean,
): Boolean = preHookFresh && preHookDayExact && dayObserved

/**
 * Keeps a fresh date read obtained during [Campaign.onBeforeMainScreenUpdate] intact when
 * [Campaign.handleMainScreen]'s follow-up date read on the same turn fails OCR, so Stop at Date
 * and Stop Before Finals are never skipped on that turn.
 */
internal fun preserveFreshPreHookDateRead(
    date: GameDate,
    preHookFresh: Boolean,
    preHookDayExact: Boolean,
    preHookDay: Int = date.day,
) {
    if (!preHookFresh || !date.dayObserved) return
    if (!date.lastUpdateSucceeded) {
        date.lastUpdateSucceeded = true
        date.lastUpdateDayExact = preHookDayExact
    } else if (preHookDayExact && !date.lastUpdateDayExact) {
        date.applyParsedDay(preHookDay, exact = true)
    }
}

/** The fixed match bar for the scenario buttons, independent of player template confidence overrides. */
internal fun scenarioButtonConfidence(playerConfidence: Double): Double = SCENARIO_BUTTON_CONFIDENCE

// Position of the "Group Event Progress X/Y" text relative to the right edge of the matched "Group Event Progress" pill ([LabelEventProgress]), for OCR. Tune if the "GroupEventProgress" debug crop misses the digits.
private const val GROUP_PROGRESS_GAP_X = 15
private const val GROUP_PROGRESS_WIDTH = 120

/** Parses a group-event outing counter such as `"1/5"` or `"3 / 4"` into `(completed, total)`, or null when unreadable or implausible. */
internal fun parseGroupEventProgress(text: String): Pair<Int, Int>? {
    val slashMatch = Regex("(\\d+)\\s*/\\s*(\\d+)").find(text)
    val (completed, total) =
        if (slashMatch != null) {
            val c = slashMatch.groupValues[1].toIntOrNull() ?: return null
            val t = slashMatch.groupValues[2].toIntOrNull() ?: return null
            c to t
        } else {
            val numbers = Regex("\\d+").findAll(text).mapNotNull { it.value.toIntOrNull() }.toList()
            if (numbers.size < 2) return null
            numbers[0] to numbers[1]
        }
    if (total !in 1..10 || completed < 0 || completed > total) return null
    return Pair(completed, total)
}

internal data class CriticalRaceCandidate(val raceName: String, val turnNumber: Int)

internal data class CriticalRaceDue(val raceName: String, val raceTurn: Int, val turnsUntil: Int, val source: String)

/**
 * Picks the next unhandled critical race within [CRITICAL_RACE_MIN_TURNS]..[CRITICAL_RACE_MAX_TURNS] turns.
 * The mandatory goal-OCR arm takes precedence over planned races; both consult [handledTurns] so two races on
 * different turns in the same window cannot overwrite a single handled marker and loop.
 */
internal fun selectUnhandledCriticalRace(
    day: Int,
    goalRaceName: String?,
    goalTurnsRemaining: Int?,
    plannedRaces: List<CriticalRaceCandidate>,
    handledTurns: Set<Int>,
): CriticalRaceDue? {
    if (goalRaceName != null && goalTurnsRemaining != null && goalTurnsRemaining in CRITICAL_RACE_MIN_TURNS..CRITICAL_RACE_MAX_TURNS) {
        val raceTurn = day + goalTurnsRemaining
        if (raceTurn !in handledTurns) {
            return CriticalRaceDue(goalRaceName, raceTurn, goalTurnsRemaining, "goal_ocr")
        }
    }

    val planned =
        plannedRaces
            .filter { it.turnNumber - day in CRITICAL_RACE_MIN_TURNS..CRITICAL_RACE_MAX_TURNS && it.turnNumber !in handledTurns }
            .minByOrNull { it.turnNumber }
    if (planned != null) {
        return CriticalRaceDue(planned.raceName, planned.turnNumber, planned.turnNumber - day, "racing_plan")
    }
    return null
}

/**
 * Tracks distinct prior turns observed before the first exact date read so Stop at Date can seed
 * an accurate initial-turn upper bound instead of seeding from the later exact read and skipping
 * targets crossed while date OCR was unreadable or inexact.
 *
 * Counts every genuine turn advance before seeding (including unreadable turns before the first
 * inexact Pre-Debut read), while excluding an in-progress turn's own inexact read before a
 * same-turn exact read.
 */
internal class InexactPreDebutStopBacktracker {
    private var observedInexactPreDebut: Boolean = false
    private var priorTurns: Int = 0

    val sawInexactPreDebut: Boolean
        get() = observedInexactPreDebut

    fun noteTurnAdvanced() {
        priorTurns = (priorTurns + 1).coerceAtMost(75)
    }

    fun noteInexactPreDebutObserved() {
        observedInexactPreDebut = true
    }

    /**
     * Number of distinct turns strictly prior to the current turn before the first exact date read.
     * Excludes the current turn when it was already observed inexact before a same-turn exact read
     * (for example Grand Concert Debut Day Main reading inexact before the Race List reads exact Turn 12).
     */
    fun priorObservedTurns(): Int = priorTurns

    fun reset() {
        observedInexactPreDebut = false
        priorTurns = 0
    }
}

/**
 * Seeds the run's initial turn only after a real date read, backtracking across every prior turn
 * that advanced before the first fresh read. When the first fresh read is an inexact Finale
 * fallback (`!dayExact && currentDay > 72`), subtracts from [maxInexactFinaleDay] so a Turn 72+
 * resume cannot backtrack across the Turn 72 boundary and stop falsely; if the upper bound is still
 * >= 72, defers seeding until an exact read or enough prior turns prove the run started before 72.
 */
internal fun seedStopInitialTurn(
    initialTurn: Int,
    currentDay: Int,
    dayObserved: Boolean,
    inexactPreDebutTurnsObserved: Int = 0,
    dayExact: Boolean = true,
    maxInexactFinaleDay: Int = 75,
): Int {
    if (initialTurn != -1 || !dayObserved) return initialTurn
    if (inexactPreDebutTurnsObserved > 0) {
        if (!dayExact && currentDay > 72) {
            val upperStart = (maxInexactFinaleDay - inexactPreDebutTurnsObserved).coerceAtLeast(1)
            return if (upperStart >= 72) initialTurn else upperStart
        }
        return (currentDay - inexactPreDebutTurnsObserved).coerceAtLeast(1)
    }
    return currentDay
}

/** Defers Stop at Date on an inexact pre-debut read unless the scenario tracks fresh pre-debut turns from Turn 1. */
internal fun shouldDeferStopAtDateForInexactPreDebut(
    day: Int,
    dayExact: Boolean,
    preDebutTurnReliable: Boolean,
): Boolean = !dayExact && day <= 12 && !preDebutTurnReliable

internal data class ParsedStopAtDate(
    val raw: String,
    val targetDay: Int,
)

/**
 * Parses configured Stop at Date strings and returns them sorted ascending by [ParsedStopAtDate.targetDay]
 * so the earliest crossed target always triggers first regardless of list order.
 */
internal fun parseAndSortStopAtDates(
    stopAtDates: List<String>,
    onInvalidFormat: (String) -> Unit = {},
    onInvalidComponents: (String) -> Unit = {},
): List<ParsedStopAtDate> =
    stopAtDates
        .mapNotNull { stopAtDate ->
            val parts = stopAtDate.split(" ")
            if (parts.size != 3) {
                onInvalidFormat(stopAtDate)
                return@mapNotNull null
            }
            val targetYear =
                try {
                    DateYear.valueOf(parts[0].uppercase())
                } catch (_: IllegalArgumentException) {
                    null
                }
            val targetMonth =
                try {
                    DateMonth.valueOf(parts[1].uppercase())
                } catch (_: IllegalArgumentException) {
                    null
                }
            val targetPhase =
                try {
                    DatePhase.valueOf(parts[2].uppercase())
                } catch (_: IllegalArgumentException) {
                    null
                }
            if (targetYear == null || targetMonth == null || targetPhase == null) {
                onInvalidComponents(stopAtDate)
                return@mapNotNull null
            }
            ParsedStopAtDate(raw = stopAtDate, targetDay = GameDate.toDay(targetYear, targetMonth, targetPhase))
        }.sortedBy { it.targetDay }

internal fun findEarliestTriggeredStopAtDate(
    stopAtDates: List<String>,
    currentDay: Int,
    initialTurn: Int,
    dateReadFresh: Boolean,
    inferredFromPreDebut: Boolean = false,
    onInvalidFormat: (String) -> Unit = {},
    onInvalidComponents: (String) -> Unit = {},
    onContinuedPastInferred: (ParsedStopAtDate) -> Unit = {},
): ParsedStopAtDate? {
    val parsedTargets =
        parseAndSortStopAtDates(
            stopAtDates,
            onInvalidFormat = onInvalidFormat,
            onInvalidComponents = onInvalidComponents,
        )
    for (target in parsedTargets) {
        if (shouldStopAtDate(currentDay, target.targetDay, initialTurn, dateReadFresh)) {
            return target
        } else if (inferredFromPreDebut && target.targetDay in initialTurn..currentDay) {
            onContinuedPastInferred(target)
        }
    }
    return null
}

/**
 * Completes the post-Recreation-tap step inside [Campaign.recoverMood]. Preserves in-game skip
 * confirmation (neither trainee picker nor OK dialog appears and Main is left immediately), while
 * returning false when the picker or confirmation dialog stays open or Main never transitioned.
 */
internal fun completeMoodRecreationStep(
    clickTraineeRow: () -> Boolean,
    clickConfirmOk: () -> Boolean,
    waitForLoading: () -> Unit,
    traineeRowStillOpen: () -> Boolean,
    dialogStillOpen: () -> Boolean,
    stillOnMainScreen: () -> Boolean,
    onTraineeClicked: () -> Unit = {},
): Boolean {
    if (clickTraineeRow()) {
        onTraineeClicked()
        waitForLoading()
        return !traineeRowStillOpen() && !dialogStillOpen() && !stillOnMainScreen()
    }
    val okClicked = clickConfirmOk()
    waitForLoading()
    if (okClicked) {
        return !dialogStillOpen() && !traineeRowStillOpen() && !stillOnMainScreen()
    }
    if (traineeRowStillOpen() || dialogStillOpen() || stillOnMainScreen()) {
        return false
    }
    return true
}

/**
 * Fallback trainee recreation inside [Campaign.handleRecreationDate] when the date chain is
 * already completed or unselectable. Returns true only if the trainee tap lands, closes the
 * popup, and leaves the Main screen; otherwise cancels the popup and returns false.
 */
internal fun completeFallbackTraineeRecreation(
    clickTraineeRow: () -> Boolean,
    waitForLoading: () -> Unit,
    traineeRowStillOpen: () -> Boolean,
    clickCancel: () -> Boolean,
    dialogStillOpen: () -> Boolean = { false },
    stillOnMainScreen: () -> Boolean = { false },
): Boolean {
    if (clickTraineeRow()) {
        waitForLoading()
        if (!traineeRowStillOpen() && !dialogStillOpen() && !stillOnMainScreen()) return true
    }
    clickCancel()
    waitForLoading()
    return false
}

/**
 * Taps a partner date row inside Choose Recreation Partner and verifies the tap succeeded,
 * closed the partner dialog, and left the Main screen.
 */
internal fun completePartnerDateTap(
    tapRow: () -> Boolean,
    waitForLoading: () -> Unit,
    partnerDialogStillOpen: () -> Boolean,
    stillOnMainScreen: () -> Boolean,
    dialogStillOpen: () -> Boolean = { false },
): Boolean {
    if (!tapRow()) return false
    waitForLoading()
    return !partnerDialogStillOpen() && !dialogStillOpen() && !stillOnMainScreen()
}

internal fun shouldCountEventProgressDateOuting(
    dialogStillOpen: () -> Boolean,
    stillOnMainScreen: () -> Boolean,
): Boolean = !dialogStillOpen() && !stillOnMainScreen()

/**
 * Verifies an Event Progress date tap closed any open dialog and left the Main screen. If a dialog
 * stayed open, closes it before returning false so fallback recovery or training never clicks on top
 * of the open dialog.
 */
internal fun completeEventProgressDateOuting(
    dialogStillOpen: () -> Boolean,
    stillOnMainScreen: () -> Boolean,
    closeOpenDialog: () -> Boolean,
    onCleanupFailed: () -> Unit = {},
): Boolean {
    val dialogOpen = dialogStillOpen()
    if (shouldCountEventProgressDateOuting(dialogStillOpen = { dialogOpen }, stillOnMainScreen = stillOnMainScreen)) {
        return true
    }
    if (dialogOpen) {
        val closed = closeOpenDialog()
        if (!closed || dialogStillOpen()) {
            onCleanupFailed()
        }
    }
    return false
}

/**
 * Stops before the finals when a fresh date read shows the run reached turn 72 (or reached a Finale
 * screen after unread turn-72 race-day reads) from an earlier turn, so resuming on turn 72+ continues cleanly.
 */
internal fun shouldStopBeforeFinals(currentDay: Int, initialTurn: Int, dateReadFresh: Boolean = true): Boolean =
    dateReadFresh && currentDay >= 72 && initialTurn in 0 until 72

/** Notification and log wording for the Finals stop: turn 72-73 stops before the finals, turn 74+ notes the missed turn 72 date read, and an unreadable finale round omits a turn number. */
internal fun finalsStopNotificationMessage(currentDay: Int, exactTurnKnown: Boolean = true): String =
    when {
        !exactTurnKnown -> "Stopping bot at the finals; the exact finale turn could not be read."
        currentDay >= 74 -> "Stopping bot at the finals (turn $currentDay); the turn 72 date was not read."
        else -> "Stopping bot before the finals on turn $currentDay."
    }

/** The Skill List screen's green Confirm pill shares most of Next's template pixels; never match Next, NextRaceEnd, or Skip there so misc checks exit via Back instead. */
internal fun shouldCheckMiscNextOnScreen(onSkillListScreen: Boolean): Boolean = !onSkillListScreen

internal enum class CareerEndSkillScreenAction {
    RUN_PLAN,
    RETRY_CONFIRM,
    CANCEL_AND_EXIT,
}

/**
 * Chooses what the career-end skill screen handler should do on the next tick.
 * When the plan already staged selections whose Confirm failed to verify, retries Confirm instead of
 * running Reset and Back (which would discard the pending career-end purchases).
 */
internal fun planCareerEndSkillScreenAction(
    alreadyHandled: Boolean,
    lastCommitUnverified: Boolean,
): CareerEndSkillScreenAction =
    when {
        !alreadyHandled -> CareerEndSkillScreenAction.RUN_PLAN
        lastCommitUnverified -> CareerEndSkillScreenAction.RETRY_CONFIRM
        else -> CareerEndSkillScreenAction.CANCEL_AND_EXIT
    }

internal enum class CareerEndRetryConfirmOutcome {
    COMMITTED,
    FELL_BACK_TO_CANCEL,
    RETRY_NEXT_TICK,
}

internal fun resolveCareerEndRetryConfirm(
    confirmed: Boolean,
    committedOnServer: Boolean,
    emptySelectionConfirmed: Boolean,
    isStopped: Boolean,
    onCommitStaged: () -> Unit,
    onClearUnverified: () -> Unit,
    onFallbackCancelAndExit: () -> Unit,
): CareerEndRetryConfirmOutcome =
    when {
        confirmed || committedOnServer -> {
            onCommitStaged()
            onClearUnverified()
            CareerEndRetryConfirmOutcome.COMMITTED
        }
        !isStopped && emptySelectionConfirmed -> {
            onClearUnverified()
            onFallbackCancelAndExit()
            CareerEndRetryConfirmOutcome.FELL_BACK_TO_CANCEL
        }
        else -> CareerEndRetryConfirmOutcome.RETRY_NEXT_TICK
    }

/** Notification and log wording for Stop at Date: reports the actual stop turn, noting when it fired after passing the target turn or on an unreadable finale/pre-debut turn. */
internal fun stopAtDateNotificationMessage(
    stopAtDate: String,
    targetDay: Int,
    currentDay: Int,
    exactTurnKnown: Boolean = true,
): String =
    when {
        !exactTurnKnown && currentDay >= 73 -> "Stopping bot at the finals after passing the specified date: $stopAtDate (Turn $targetDay); the exact finale turn could not be read."
        !exactTurnKnown -> "Stopping bot during Pre-Debut for the specified date: $stopAtDate (Turn $targetDay); the exact pre-debut turn could not be read."
        currentDay > targetDay -> "Stopping bot on turn $currentDay after passing the specified date: $stopAtDate (Turn $targetDay)."
        else -> "Stopping bot at the specified date: $stopAtDate (Turn $currentDay)."
    }

/** Stops at a configured date only when a fresh date read shows the run crossed into [targetDay] from an earlier turn, so resuming on [targetDay] continues cleanly. */
internal fun shouldStopAtDate(currentDay: Int, targetDay: Int, initialTurn: Int, dateReadFresh: Boolean = true): Boolean =
    dateReadFresh && currentDay >= targetDay && initialTurn in 0 until targetDay

/**
 * Defines the base campaign class that contains all shared logic for campaign automation.
 *
 * Campaign-specific logic should be implemented in subclasses by overriding the appropriate methods.
 *
 * @property game The [Game] instance for interacting with the game state.
 */
abstract class Campaign(game: Game) : Task(game) {
    /** Required instance of the Racing class. */
    protected var racing: Racing = Racing(game, this)

    /** Required instance of the SkillPlan class. */
    protected var skillPlan: SkillPlan = SkillPlan(game, this)

    private val skipStateLog = PersistentSkipStateLog(TAG, "cutscene")

    /** A Campaign is one career, so a pill that would not leave Off is left alone until the next one. */
    private val skipFix = InCareerSkipFix()

    /** Lazy: constructing a SkillList generates the full skill entries map from the database. */
    private val careerEndScreenChecker: SkillList by lazy { SkillList(game, this) }

    /** Stops the End-screen and Learn-screen handlers from running the careerComplete plan twice. */
    private var bCareerEndSkillsHandled: Boolean = false

    /** True when the career-end skill plan staged selections whose Confirm commit did not verify. */
    private var bCareerEndSkillsCommitUnverified: Boolean = false

    /** Set on a lost mandatory race the game will not let us retry, or at the career end when it came before the Finale season ([endedBeforeFinale]):
     * a goal race lost again after the last retry shows no Try Again, and fan / Result-Pts checkpoint misses are not observable at their trigger. */
    private var careerForceEnded: Boolean = false

    private var forceEndReason: String? = null

    /** Idempotent: keeps the first reason so a later dialog redraw cannot overwrite it. */
    private fun markCareerForceEnded(reason: String) {
        if (!careerForceEnded) {
            careerForceEnded = true
            forceEndReason = reason
        }
    }

    /** Finale-race results for the ledger win/lose signal: finaleRaces == 0 never reached a finale, finaleRaces1st < finaleRaces lost one. */
    private var finaleRaces: Int = 0
    private var finaleRaces1st: Int = 0
    private var priorFinaleSnapshotLoaded: Boolean = false
    private var priorFinaleRaces: Int = 0
    private var priorFinaleWins: Int = 0
    private var careerProgressRestored: Boolean = false

    private fun resolvedTraineeToken(): String =
        trainee.name.ifEmpty { SettingsHelper.getStringSetting("misc", "currentProfileName") }.ifEmpty { "unknown" }.replace(" ", "_")

    private fun resolvedScenarioToken(): String =
        game.scenario.ifEmpty { "unknown" }.replace(" ", "_")

    private fun ensurePriorCareerProgressLoaded(traineeToken: String, scenarioToken: String, nowMs: Long) {
        if (game.careerLaunched || priorFinaleSnapshotLoaded) return
        if (traineeToken == "unknown" || scenarioToken == "unknown") return
        val raw =
            try {
                StartModule.queueStateValue(game.myContext, CAREER_PROGRESS_SETTING)
            } catch (_: Exception) {
                return
            }
        priorFinaleSnapshotLoaded = true
        val saved = parseCareerProgressSnapshot(raw)
        val restored = restoreCareerProgress(saved, traineeToken, scenarioToken, game.careerLaunched, nowMs) ?: return
        priorFinaleRaces = restored.finaleRaces
        priorFinaleWins = restored.finaleWins
        careerProgressRestored = true
    }

    fun noteFinaleRaceResult(won: Boolean) {
        val nowMs = System.currentTimeMillis()
        val traineeToken = resolvedTraineeToken()
        val scenarioToken = resolvedScenarioToken()
        ensurePriorCareerProgressLoaded(traineeToken, scenarioToken, nowMs)
        finaleRaces++
        if (won) finaleRaces1st++
        if (traineeToken != "unknown" && scenarioToken != "unknown") {
            val snapshot =
                CareerProgressSnapshot(
                    trainee = traineeToken,
                    scenario = scenarioToken,
                    finaleRaces = priorFinaleRaces + finaleRaces,
                    finaleWins = priorFinaleWins + finaleRaces1st,
                    atMs = nowMs,
                )
            runCatching { StartModule.setQueueStateValue(game.myContext, CAREER_PROGRESS_SETTING, careerProgressSnapshotValue(snapshot)) }
        }
    }

    /** Whether FINALE-graded races show the 1st-place banner [Racing.finalizeRaceResults] reads. Only URA Finale is verified: Trackblazer's Climax
     * races use a different result UI and would mislabel a good career FINALE_LOST. */
    open val capturesFinaleWins: Boolean = false
    internal open val raceObservations: GrandmastersRaceObservations? = null
    internal open val specialRaceResult: Boolean get() = false
    internal fun observeRaceResult(firstSeen: Boolean) {
        val day = date.day.takeIf { date.dayObserved && date.lastUpdateSucceeded && date.lastUpdateDayExact }
        raceObservations?.observe(day, specialRaceResult, firstSeen)
    }

    private var careerEndExitAttempts: Int = 0

    private val maxCareerEndExitAttempts: Int = 5

    /** The Learn screen can take several seconds to load, so entry is screen-confirmed rather than a fixed wait (a slow career-end once dropped 544 SP).
     * Bounded so an abnormal Learn button completes the career instead of looping. */
    private var careerEndEntryAttempts: Int = 0

    private val maxCareerEndEntryAttempts: Int = 6

    /** One controlled re-run of the careerComplete plan per career; the second large-balance verdict is terminal. */
    private var careerEndSpendRetryUsed: Boolean = false

    /** A RETRY_SPEND re-entry runs the end block again: it must not overwrite an accepted fan total, nor floor a re-read on a -1 it wrote. */
    private var careerEndHeldFans: Int? = null

    private var careerEndFansAccepted: Boolean = false

    private var careerEndLastKnownStats: List<String> = emptyList()

    /** The game refused a purchase the skill-screen balance allowed, so the ledger's skillPts may be a misread. */
    private var careerEndSkillPointsDisputed: Boolean = false
    private var observedEndSkills: List<String>? = null

    /** Fallback when running outside a real career task (debug harness, helper instance); throwaway Campaigns must never mint the primary identity. */
    private val fallbackFinalizeNonce: String = java.util.UUID.randomUUID().toString().substring(0, 8)

    private val careerFinalizeNonce: String
        get() = CareerFinalizeGate.context?.nonce ?: fallbackFinalizeNonce

    /** A long streak means the back-press changes nothing (10+ minutes observed on a wedged career-end skill screen). */
    private var consecutiveMiscBackPresses: Int = 0

    /** Stop bound, ~75s at the observed tick rate. */
    private val maxConsecutiveMiscBackPresses: Int = 25

    /** A Back streak on a frozen game reaches the bound without ever leaving the screen, so its frames are watched for a freeze. */
    private val backStreak = BackStreakWatch()

    /** A frozen game that still shows the Main screen never moves the turn, so the Main screen frames of one turn are watched for a freeze. */
    private val sameTurn = SameTurnWatch()
    private val blankTransitionWatch = BlankTransitionWatch()

    private var bMiscBackPressedThisTick: Boolean = false

    /** Each Next undoes a Back, so a Next/Back ping-pong never reaches the Back-press bound. Stop bound, ~80s at the observed tick rate. */
    private var miscNextBackSwaps: Int = 0
    private val maxMiscNextBackSwaps: Int = 12
    private var lastMiscStepWasNext: Boolean? = null

    private var pagedHelpCloseTaps: Int = 0
    private val maxPagedHelpCloseTaps: Int = 5

    /** A tick without a misc Next, Back or help Close reached some other screen, which ends both streaks. */
    private var bMiscStepTakenLastTick: Boolean = false

    /** Required instance of the Trainee class. */
    val trainee: Trainee = Trainee()

    /** Reassignable so [reloadTraineeConfig] can rebuild it onto a resynced preset; Training and TrainingEvent cache their config at construction. */
    var training: Training = Training(game, this)

    protected var trainingEvent: TrainingEvent = TrainingEvent(game, this)

    /** Rebuilds [training] and [trainingEvent] after a rotation resync: both cache their config at construction, so a mid-flight snapshot swap
     * would otherwise leave the career on the wrong preset. */
    private fun reloadTraineeConfig() {
        // The Trainee and this Campaign outlive the swap, so re-read every preset-owned setting they cache.
        trainee.setStatTargetsByDistances()
        mustRestBeforeSummer = readMustRestBeforeSummer()
        moodFloor = readMoodFloor()
        skillSpendObjective = readSkillSpendObjective()
        resolvedSkillThreshold = resolveAndLogSkillThreshold()
        training = Training(game, this)
        trainingEvent = TrainingEvent(game, this)
        // Racing and SkillPlan also cache career-shaping config at construction. Reconstruction resets their per-career heuristics (e.g. the
        // consecutive-race counter), acceptable at the turn-1/re-entry point where the resync fires.
        racing = Racing(game, this)
        skillPlan = SkillPlan(game, this)
        // Refresh so the outcome record fingerprints the config the career now runs on.
        outcomeConfigSnapshot = buildOutcomeConfigSnapshot()
    }

    /** Null when the slot has no stored scenario, so callers skip the comparison instead of warning on noise. */
    private fun rotationSlotFingerprint(index: Int): String? {
        if (index < 0) return null
        val slotScenario = SettingsHelper.getStringSetting("rot${index}_general", "scenario").ifEmpty { return null }
        return outcomeConfigFingerprint(BuildConfig.VERSION_NAME, buildOutcomeConfigSnapshot("rot${index}_", slotScenario))
    }

    private fun rotationCheckSlot(target: String, liveSlot: Int): Int =
        rotationSlotForCheck(
            StartModule.loadRotationConfig().inGameNames,
            { SettingsHelper.getStringSetting("rot${it}_general", "scenario", "") },
            target,
            liveSlot,
            game.scenario,
        )

    /** The explicit OK line is the observable proof a career runs the intended preset; silence proves nothing in a rotated-away log. */
    private fun warnOnTraineeConfigDrift(slotIndex: Int, context: String) {
        // Compared on its own: the fingerprint does not cover the scenario, and presets often match across scenarios.
        val slotScenario = if (slotIndex >= 0) SettingsHelper.getStringSetting("rot${slotIndex}_general", "scenario", "") else ""
        if (rotationSlotScenarioMismatch(slotScenario, game.scenario)) stopOnSlotScenarioMismatch(slotIndex, slotScenario)
        val slotFp = rotationSlotFingerprint(slotIndex) ?: return
        val liveFp = outcomeConfigFingerprint(BuildConfig.VERSION_NAME, buildOutcomeConfigSnapshot())
        if (liveFp == slotFp) {
            MessageLog.i(TAG, "[CONFIG_DRIFT] $context: live config fp=$liveFp matches rotation slot #${slotIndex + 1}'s snapshot. This career runs the intended preset.")
        } else {
            MessageLog.w(
                TAG,
                "[CONFIG_DRIFT] $context: live config fp=$liveFp does NOT match rotation slot #${slotIndex + 1}'s snapshot fp=$slotFp - " +
                    "this career may be running another preset's settings.",
            )
        }
    }

    /** Buttons only one scenario's career screen shows. URA Finale has none, so a URA career is never proven by what is missing. */
    private val scenarioButtons: Map<String, ButtonInterface> =
        mapOf(
            GrandConcertScenario.KEY to ButtonRacesGrandConcert,
            GrandmastersScenario.KEY to ButtonTreeGrandmasters,
            "Trackblazer" to ButtonShopTrackblazer,
            "Unity Cup" to ButtonUnityCupRace,
        )

    /** Additional scenario-only buttons (such as Unity Cup's Finals showdown button) checked alongside [scenarioButtons]. */
    private val extraScenarioButtons: List<Pair<String, ButtonInterface>> =
        listOf(
            "Unity Cup" to ButtonUnityCupRaceFinal,
        )

    private fun captureClearScenarioBitmap(): android.graphics.Bitmap =
        awaitScenarioHeaderClear(
            capture = { game.imageUtils.getSourceBitmap() },
            isHeaderClear = { bitmap ->
                scenarioTopBandGoalCardWhite(
                    SparkPixelSampler { x, y -> bitmap.getPixel(x, y) },
                    bitmap.width,
                    bitmap.height,
                )
            },
            waitSettle = { game.wait(SCENARIO_HEADER_CLEAR_WAIT_SECONDS, skipWaitingForLoading = true) },
            onFinished = { tries, cleared ->
                scenarioHeaderWaitLogMessage(tries, cleared)?.let { MessageLog.i(TAG, it) }
            },
        )

    private fun readScenarioScreen(bitmap: android.graphics.Bitmap): ScenarioScreenRead {
        val confidence = scenarioButtonConfidence(game.imageUtils.confidence)
        val matched = scenarioButtons.filterValues { it.check(game.imageUtils, sourceBitmap = bitmap, confidence = confidence) }.keys.toMutableSet()
        for ((scenario, button) in extraScenarioButtons) {
            if (scenario !in matched && button.check(game.imageUtils, sourceBitmap = bitmap, confidence = confidence)) {
                matched.add(scenario)
            }
        }
        return readScenarioScreenFromProbes(
            matchedButtons = matched,
            sampler = SparkPixelSampler { x, y -> bitmap.getPixel(x, y) },
            width = bitmap.width,
            height = bitmap.height,
        )
    }

    private fun scenariosOnScreen(): ScenarioScreenRead = readScenarioScreen(game.imageUtils.getSourceBitmap())

    /**
     * A career whose scenario this run did not pick can belong to another scenario, and the campaign is fixed when Game is built: stop before its first turn.
     * False means the check was inconclusive and this pass must play no turn.
     */
    private fun checkReEnteredCareerScenario(): Boolean {
        val first = readScenarioScreen(captureClearScenarioBitmap())
        val second =
            if (!needsSecondMainScenarioLook(game.scenario, first)) {
                ScenarioScreenRead(emptySet())
            } else {
                game.wait(1.0, skipWaitingForLoading = true)
                scenariosOnScreen()
            }
        // A dialog rising between the looks hides the button too, so the miss counts only while the career screen still shows.
        val decision =
            evaluateReEnteredCareerScenario(
                configured = game.scenario,
                first = first,
                second = second,
                screenHeldAfterMiss = { checkMainScreen() },
                inconclusiveBefore = reEnteredScenarioGate.inconclusiveChecks,
            )
        val seenOther = (first.scenarios + second.scenarios) - game.scenario
        val seenOtherOnBothLooks = (first.scenarios - game.scenario).isNotEmpty() && (second.scenarios - game.scenario).isNotEmpty()
        return reEnteredScenarioGate.applyDecision(
            decision = decision,
            onRetry = { headerCovered, attempt ->
                MessageLog.i(
                    TAG,
                    reEnteredScenarioRetryLogMessage(
                        headerCovered = headerCovered,
                        attempt = attempt,
                        seenOther = seenOther,
                    ),
                )
            },
            onTerminal = {
                when (decision) {
                    ReEnteredScenarioDecision.StopUnproven -> {
                        val reason = reEnteredScenarioUnprovenStopMessage(game.scenario, seenOther, seenOtherOnBothLooks)
                        MessageLog.e(TAG, "[CONFIG_DRIFT] $reason")
                        StartModule.queueStopKey = "CAREER_SCENARIO_UNPROVEN"
                        StartModule.queueStopReason = reason
                        StartModule.queueStopRequested = true
                        throw InterruptedException(reason)
                    }
                    ReEnteredScenarioDecision.StopHeaderCovered -> {
                        val reason = reEnteredScenarioHeaderCoveredStopMessage()
                        MessageLog.e(TAG, "[CONFIG_DRIFT] $reason")
                        StartModule.queueStopKey = "CAREER_SCENARIO_HEADER_COVERED"
                        StartModule.queueStopReason = reason
                        StartModule.queueStopRequested = true
                        throw InterruptedException(reason)
                    }
                    is ReEnteredScenarioDecision.StopForeign -> stopOnForeignCareerScenario(decision.foreign)
                    is ReEnteredScenarioDecision.Play -> {
                        if (decision.confirmed) bCareerScenarioConfirmed = true
                        bCareerScenarioChecked = shouldLatchCareerScenarioChecked(decision, game.scenario, first, second)
                        val seen = first.scenarios.ifEmpty { second.scenarios }.ifEmpty { setOf("no scenario button") }.joinToString()
                        MessageLog.i(TAG, "[CONFIG_DRIFT] Career screen of a career whose scenario this run did not pick shows $seen; playing it as ${game.scenario}.")
                        true
                    }
                    ReEnteredScenarioDecision.Retry, ReEnteredScenarioDecision.RetryHeaderCovered -> false
                }
            },
        )
    }

    /**
     * A race day hides the career screen's Training button, so a career whose scenario this run did not pick races before [handleMainScreen] can check it.
     * Only a proof acts here: another scenario's button on two looks stops, the configured one's own button ends the check, and anything
     * else leaves it to the next main-screen or race-day pass.
     */
    private fun checkRaceDayCareerScenario() {
        if (bCareerScenarioConfirmed || game.careerScenarioPicked) return
        val first = readScenarioScreen(captureClearScenarioBitmap())
        val second =
            if (!needsSecondRaceDayScenarioLook(game.scenario, first)) {
                ScenarioScreenRead(emptySet())
            } else {
                game.wait(1.0, skipWaitingForLoading = true)
                scenariosOnScreen()
            }
        when (val decision = evaluateRaceDayCareerScenario(game.scenario, first, second)) {
            RaceDayScenarioDecision.Confirm -> {
                bCareerScenarioChecked = true
                bCareerScenarioConfirmed = true
                MessageLog.i(TAG, "[CONFIG_DRIFT] Race-day screen of a career whose scenario this run did not pick matched ${game.scenario}; playing it.")
            }
            is RaceDayScenarioDecision.StopForeign -> stopOnForeignCareerScenario(decision.foreign)
            RaceDayScenarioDecision.LeaveUnconfirmed -> Unit
        }
    }

    private fun stopOnForeignCareerScenario(foreign: String): Nothing {
        val reason = foreignScenarioMismatchMessage(foreign, game.scenario)
        MessageLog.e(TAG, "[CONFIG_DRIFT] $reason")
        StartModule.queueStopKey = "CAREER_SCENARIO_MISMATCH"
        StartModule.queueStopReason = reason
        StartModule.queueStopRequested = true
        throw InterruptedException(reason)
    }

    /** Stops before any further tap: playing on would run the career under another scenario's campaign logic. */
    private fun stopOnSlotScenarioMismatch(slotIndex: Int, slotScenario: String): Nothing {
        val reason =
            "Stopped on a scenario mismatch: rotation slot #${slotIndex + 1} plays $slotScenario, but this run loaded ${game.scenario} settings. " +
                "The career is kept in the game."
        MessageLog.e(TAG, "[CONFIG_DRIFT] $reason")
        StartModule.queueStopKey = "SCENARIO_MISMATCH"
        StartModule.queueStopReason = reason
        StartModule.queueStopRequested = true
        throw InterruptedException(reason)
    }

    /** Required instance of the GameDate class. */
    var date: GameDate = GameDate(day = 1, scenario = game.scenario)

    /** Operator opt-in for the lightweight per-turn decision corpus (decision_trace + career_state), independent of Debug Mode. */
    private val recordDecisionData: Boolean = SettingsHelper.getBooleanSetting("misc", "recordDecisionData", true)

    /** A debug build or Debug Mode: enables the heavy bundle (Decision Report, fixture capture, shadow_advisor stream). */
    private val debugDiagnosticsEnabled: Boolean = com.steve1316.uma_android_automation.BuildConfig.DEBUG || game.debugMode

    /** Opted in or debug active; decision_trace and career_state share this gate so they stay joinable. */
    private val factualCorpusEnabled: Boolean = DecisionCorpusGate.factualCorpusEnabled(recordDecisionData, debugDiagnosticsEnabled)

    /** Non-null whenever the factual corpus records; the heavy Decision Report block is written only under [debugDiagnosticsEnabled]. */
    val decisionTracer: DecisionTracer? =
        if (factualCorpusEnabled) DecisionTracer(humanReportEnabled = DecisionCorpusGate.humanReportEnabled(debugDiagnosticsEnabled)) else null

    init {
        // emit() fires after the turn's action has executed, so a failure in this sink cannot reach the decision path.
        decisionTracer?.traceSink = { evidence -> appendDecisionTrace(evidence) }
        // Only a freshly launched career clears any prior-career finale progress snapshot or
        // stall-restart budget; cold-start probe and resumed campaigns keep them intact so a
        // mid-career restart can restore prior-process state.
        if (game.careerLaunched) {
            runCatching { StartModule.clearPersistedCareerEndKey(game.myContext) }
            runCatching { StartModule.setQueueStateValue(game.myContext, CAREER_PROGRESS_SETTING, "") }
            runCatching { Racing.resetStallRestartBudget(game.myContext) }
            runCatching { Racing.resetActiveRaceAttempt(game.myContext) }
            runCatching { Racing.resetCareerRetryBudget(game.myContext) }
        }
    }

    /** Clears live and persisted active race-attempt state when [Game.start] launches a fresh career after init. */
    internal fun resetActiveRaceAttemptForFreshCareer() {
        racing.clearActiveRaceAttempt()
    }

    /** Takes up the career's race retry budget when [Game.start] attaches to the career. */
    internal fun attachCareerRetryBudget() = racing.attachCareerRetryBudget()

    /** Hook for scenario subclasses to clear scenario-scoped race markers whenever an active race attempt finishes. */
    internal open fun onActiveRaceAttemptCleared() {}

    /** Hook for scenario subclasses to sample passive training-screen state once per turn during [Training.analyzeTrainings]. */
    internal open fun onTrainingFacilityAnalyzed(
        statName: StatName,
        selectedIndex: Int,
        sourceBitmap: Bitmap,
    ) {}

    /** Hook for scenario subclasses when [Training] commits a facility tap for the turn. */
    internal open fun onTrainingExecuted(statName: StatName) {}

    /** Hook for scenario subclasses to steer normal training-event option picks using carried scenario state. */
    internal open fun selectScenarioEventOptionOverride(
        eventTitle: String,
        eventRewards: List<String>,
        selectionWeights: List<Int>,
    ): Int? = null

    /**
     * Restores persisted active race-attempt state when [Game.start] attaches to a resumed career
     * so an open Try Again dialog or resumed paddock enforces the per-race retry limit and keeps
     * goal/finale race identity across restarts.
     */
    internal fun restoreActiveRaceAttemptForResumedCareer() {
        if (game.careerLaunched) return
        val currentTrainee =
            Racing.raceAttemptTraineeToken(
                appliedPresetTrainee = SettingsHelper.getStringSetting("general", "appliedPresetTrainee"),
                currentProfileName = SettingsHelper.getStringSetting("misc", "currentProfileName"),
                ocrTraineeName = trainee.name,
            )
        val restored = runCatching { Racing.restoreActiveRaceAttempt(game.myContext, game.scenario, currentTrainee) }.getOrNull() ?: return
        racing.applyRestoredActiveRaceAttempt(restored)
        MessageLog.i(
            TAG,
            "[RACE] Restored active race attempt for resumed career " +
                "(retriesThisRace=${restored.retriesThisRace}, goal=${restored.runningGoalRace}, " +
                "finale=${restored.finaleSeason}, grade=${restored.raceGrade}, alarmClockSkipped=${restored.alarmClockSkipped}).",
        )
    }

    /** Observational only. Stays on the debug gate even though the tracer records on the broader corpus gate; never influences a decision and
     * swallows its own failures. */
    val shadowAdvisorSink: com.steve1316.uma_android_automation.bot.shadowadvisor.ShadowAdvisorSink? =
        if (debugDiagnosticsEnabled) {
            com.steve1316.uma_android_automation.bot.shadowadvisor.ShadowAdvisorSink()
        } else {
            null
        }

    /** Retained so the Shadow Advisor sink can pair the serialized pre-decision state to this turn's decision_trace by seq. */
    private var retainedShadowCareerStateJson: String? = null
    private var retainedShadowCareerStateSeq: Int? = null

    /** Failures propagate to [DecisionTracer.emit], which swallows them. Identity is read at emit time so the trace joins the career_finalize and
     * career-outcome rows on `careerToken` and `fp`. */
    private fun appendDecisionTrace(evidence: TurnEvidence) {
        val preset: String = SettingsHelper.getStringSetting("general", "appliedPresetTrainee").trim()
        val traineeIdentity: String = preset.ifEmpty { trainee.name }
        val queueRun: Int = CareerFinalizeGate.context?.queueRun ?: SettingsHelper.getIntSetting("queueState", "currentRun", 0)
        val record =
            DecisionTrace.buildRecord(
                timestamp = System.currentTimeMillis(),
                evidence = evidence,
                app = BuildConfig.VERSION_NAME,
                fp = currentConfigFingerprint(),
                scenario = game.scenario,
                trainee = trainee.name,
                preset = preset,
                careerToken = buildCareerFinalizeToken(traineeIdentity, game.scenario, queueRun.takeIf { it > 0 }, careerFinalizeNonce),
                queueRun = queueRun.takeIf { it > 0 },
                // Joins this trace to its career_state record; null when no CareerState was built this turn.
                seq = careerStateSeq.current(),
                // Null unless a proven completion tail recorded a race this turn.
                enteredRace = pendingEnteredRace.current(),
            )
        OutcomeCorpus.append(game.myContext, record, OutcomeCorpus.DECISIONS_PATH, DecisionTrace.MAX_FILE_BYTES)

        // Shadow Advisor: invoked strictly after the factual append and isolated from the turn; record.toString() hands over an immutable copy.
        shadowAdvisorSink?.onDecisionTraceAppended(
            context = game.myContext,
            serializedTrace = record.toString(),
            traceSeq = careerStateSeq.current(),
            serializedState = retainedShadowCareerStateJson,
            retainedStateSeq = retainedShadowCareerStateSeq,
        )
    }

    /** Pure serialization plus [OutcomeCorpus.append]; a telemetry failure here can never change a turn. */
    private fun appendCareerState(careerState: CareerState, seq: Int) {
        val record = CareerStateSerializer.buildRecord(careerState, seq, System.currentTimeMillis())
        // Retained before the append so it is captured regardless of the write result.
        retainedShadowCareerStateJson = record.toString()
        retainedShadowCareerStateSeq = seq
        OutcomeCorpus.append(game.myContext, record, OutcomeCorpus.CAREER_STATE_PATH, CareerStateSerializer.MAX_FILE_BYTES)
    }

    /** Pure over live in-memory state: no OCR, screenshot, navigation or tap. Shadow-only: no decision path reads it. */
    protected fun buildCareerState(): CareerState {
        val presetRaw: String = SettingsHelper.getStringSetting("general", "appliedPresetTrainee").trim()
        val queueRunRaw: Int = CareerFinalizeGate.context?.queueRun ?: SettingsHelper.getIntSetting("queueState", "currentRun", 0)
        val identity =
            CareerStateBuilder.buildIdentity(
                scenario = game.scenario,
                traineeName = trainee.name,
                presetRaw = presetRaw,
                queueRunRaw = queueRunRaw,
                careerNonce = careerFinalizeNonce,
                configFingerprint = currentConfigFingerprint(),
            )
        return CareerStateBuilder.build(
            identity = identity,
            date = date,
            trainee = trainee,
            mandatoryRaceDay = cachedMandatoryRaceDay,
            scheduledRaceDay = cachedScheduledRaceDay,
            goalRibbonDay = cachedGoalRibbonDay,
            scenario = scenarioStateSnapshot(),
        )
    }

    /** Debug-only and non-fatal; emits one compact `[CAREER_STATE]` line. */
    private fun compareCareerStateToTracer(careerState: CareerState) {
        val turnLabel: String = careerState.date.observedTurn?.toString() ?: "?"
        val scenarioName = careerState.scenario?.let { it::class.simpleName } ?: "none"
        // Compare only when the tracer opened a window this turn: its startTurn is skipped when date OCR failed, and an earlier-turn snapshot would
        // manufacture a mismatch.
        val open = if (careerStateLatch.tracerWindowFresh()) decisionTracer?.turnEvidence()?.state else null
        if (open == null) {
            MessageLog.i(TAG, "[CAREER_STATE] turn=$turnLabel built compare=unavailable scenario=$scenarioName")
            return
        }
        val openTurn = decisionTracer?.currentTurnDate()?.let { if (it.dayObserved) it.day else null }
        val result = CareerStateShadow.compare(careerState, open, openTurn)
        if (result.strictMismatches.isNotEmpty()) {
            MessageLog.w(
                TAG,
                "[CAREER_STATE] turn=$turnLabel STRICT-MISMATCH ${result.strictMismatches.joinToString("; ")}" +
                    if (result.expectedDrift.isNotEmpty()) " | drift ${result.expectedDrift.joinToString(", ")}" else "",
            )
        } else {
            MessageLog.i(
                TAG,
                "[CAREER_STATE] turn=$turnLabel built strict=ok scenario=$scenarioName" +
                    if (result.expectedDrift.isNotEmpty()) " drift=[${result.expectedDrift.joinToString(", ")}]" else "",
            )
        }
    }

    /** Flag to track whether the bot should force Wit training during the pre-summer turn. */
    var bForcedWitTraining: Boolean = false

    /** Flag to track if the bot should force a specific target mood during recovery. */
    var forcedTargetMood: Mood? = null

    /** Recovers mood below this floor ("Normal", "Good", "Great"). "Great" guards trainees with single-option mood-trap events (e.g. Agnes Tachyon's
     * NHK Mile redirect), at the cost of more Recreation/Date turns. */
    protected var moodFloor: Mood = readMoodFloor()
        private set

    /** Unrecognized strings fall back to GOOD. */
    private fun readMoodFloor(): Mood =
        when (SettingsHelper.getStringSetting("training", "moodFloor", "Good").lowercase()) {
            "normal" -> Mood.NORMAL
            "great" -> Mood.GREAT
            else -> Mood.GOOD
        }

    /** Informational pre-career check that the preferred-distance/style aptitudes meet [deckValidationMinAptitude]; warns, never halts the run. */
    protected val enableDeckValidation: Boolean = SettingsHelper.getBooleanSetting("training", "enableDeckValidation", true)

    /** Captured at construction while THIS run's settings are live: a rotation switch rewrites the active settings between runs. A field added
     * here changes every fingerprint, deliberately starting new arms. */
    private var outcomeConfigSnapshot: Map<String, String> = buildOutcomeConfigSnapshot()

    /** With [categoryPrefix] (e.g. "rot2_") reads a rotation slot's stored snapshot over the identical key set, so the two fingerprints compare
     * directly for [CONFIG_DRIFT]. */
    private fun buildOutcomeConfigSnapshot(categoryPrefix: String = "", scenarioForKeys: String = game.scenario): Map<String, String> {
        val training = "${categoryPrefix}training"
        val racing = "${categoryPrefix}racing"
        val skills = "${categoryPrefix}skills"
        val scenarioOverrides = "${categoryPrefix}scenarioOverrides"
        val cfg =
            linkedMapOf(
                "statPrioritization" to SettingsHelper.getStringArraySetting(training, "statPrioritization").joinToString(","),
                "preferredDistanceOverride" to SettingsHelper.getStringSetting(training, "preferredDistanceOverride"),
                "maximumFailureChance" to SettingsHelper.getIntSetting(training, "maximumFailureChance").toString(),
                "focusOnSparkStatTarget" to SettingsHelper.getStringArraySetting(training, "focusOnSparkStatTarget").joinToString(","),
                "enableRainbowTrainingBonus" to SettingsHelper.getBooleanSetting(training, "enableRainbowTrainingBonus").toString(),
                "enablePrioritizeNearMaxFriendship" to SettingsHelper.getBooleanSetting(training, "enablePrioritizeNearMaxFriendship", true).toString(),
                "enableRiskyTraining" to SettingsHelper.getBooleanSetting(training, "enableRiskyTraining").toString(),
                "moodFloor" to SettingsHelper.getStringSetting(training, "moodFloor", "Good"),
                "enableFarmingFans" to SettingsHelper.getBooleanSetting(racing, "enableFarmingFans").toString(),
                "daysToRunExtraRaces" to SettingsHelper.getIntSetting(racing, "daysToRunExtraRaces").toString(),
                "minFansThreshold" to SettingsHelper.getIntSetting(racing, "minFansThreshold").toString(),
                "enableRacingPlan" to SettingsHelper.getBooleanSetting(racing, "enableRacingPlan").toString(),
                "enableMandatoryRacingPlan" to SettingsHelper.getBooleanSetting(racing, "enableMandatoryRacingPlan").toString(),
                "disableRaceRetries" to SettingsHelper.getBooleanSetting(racing, "disableRaceRetries").toString(),
                "skillPointCheck" to SettingsHelper.getIntSetting(skills, "skillPointCheck").toString(),
            )
        // Plan content, not just the flag, shapes how the career races, so it must split arms.
        val racingPlan = SettingsHelper.getStringSetting(racing, "racingPlan")
        cfg["racingPlanDigest"] = if (racingPlan.isEmpty()) "none" else shortSha1(racingPlan)
        if (scenarioForKeys == "Trackblazer") {
            cfg["trackblazerEnergyThreshold"] = SettingsHelper.getIntSetting(scenarioOverrides, "trackblazerEnergyThreshold", 40).toString()
            cfg["trackblazerConsecutiveRacesLimit"] = SettingsHelper.getIntSetting(scenarioOverrides, "trackblazerConsecutiveRacesLimit", 2).toString()
            cfg["trackblazerEnableIrregularTraining"] = SettingsHelper.getBooleanSetting(scenarioOverrides, "trackblazerEnableIrregularTraining", false).toString()
        }
        return cfg
    }

    /** "B" matches the in-game soft requirement for race-bonus uplift; "A" is the strict meta-deck floor. */
    private val deckValidationMinString: String = SettingsHelper.getStringSetting("training", "deckValidationMinAptitude", "B")

    protected val deckValidationMinAptitude: Aptitude = Aptitude.fromName(deckValidationMinString) ?: Aptitude.B

    private var bDeckValidationChecked: Boolean = false

    /** Independent of [bDeckValidationChecked]: the verify runs regardless of the deck-validation setting. */
    private var bRotationTraineeVerified: Boolean = false

    /** Once per run, at the first career screen. */
    private var bCareerScenarioChecked: Boolean = false

    /** True only after this run's own scenario button matched on screen; keeps race-day checks active until confirmed. */
    private var bCareerScenarioConfirmed: Boolean = false
    private val reEnteredScenarioGate = ReEnteredScenarioTickGate()

    /** Jaro-Winkler floor for the rotation trainee verify; slightly lenient versus the navigator's 0.86 select threshold because a STOP halts the
     * whole unattended queue. */
    private val rotationVerifyMatchThreshold: Double = 0.85

    /** Drives [recoverFromUnknownScreen]'s escalation; reset when any known screen or dialog is handled. */
    private var consecutiveUnknownScreenCount: Int = 0

    /** A long streak means taps are not landing (MuMu's enabled-but-dispatch-dead mode); mirrors the 13/19/25 ladder of recoverFromUnknownScreen. */
    private var consecutiveDialogTicks: Int = 0

    /** A mid-career bounce to the outer lobby is re-entered in place; capped so dead gesture dispatch falls through to the stop instead of thrashing. */
    private var lobbyReentryAttempts: Int = 0

    /** True once in-career UI was seen. A bot started at the lobby must not drive the launch flow: a stale trainee target could silently start a
     * career for the wrong trainee. */
    private var careerScreenObservedThisTask: Boolean = false

    protected fun markCareerScreenObserved() {
        careerScreenObservedThisTask = true
    }

    /** ~25 ticks is roughly a minute of being stuck. */
    private val maxUnknownScreenBeforeStop: Int = 25

    private val maxLobbyReentryAttempts: Int = 3

    /** MuMu can silently kill gesture dispatch while the service still reads "enabled", so blind taps no-op. These sit above the observed
     * healthy-transition max (~12 unknown cycles for a long event animation). */
    private val gestureRebindThresholds: Set<Int> = setOf(13, 19)

    /** Relaunch rung for a game-side soft-lock that is not gesture death: after both rebinds (13, 19), before the stop (25). */
    private val gameRestartThreshold: Int = 22

    /** Bounded so a relaunch that restores no driveable screen cannot storm; once spent, the stop is flagged game-unrecoverable so the queue pauses.
     * Each attempt gets a fresh unknown-screen budget so a cold boot can land. */
    protected var gameRestartAttemptsThisEpisode: Int = 0

    private val maxGameRestartAttempts: Int = 3

    private var unresponsiveGameReopens: Int = 0

    /** Higher than [maxUnknownScreenBeforeStop]: a support-card chain event can run 20+ dialogue bubbles before its choices render. */
    private val maxCutsceneAdvanceBeforeStop: Int = 50

    /** Two rebind attempts in case gesture dispatch silently died and the dialogue never moves. */
    private val cutsceneRebindThresholds: Set<Int> = setOf(15, 30)

    /** The rebinds each stuck ladder asked for in its current episode, for its stop reason and the ledger. */
    private val dialogRebinds = RebindEpisode { SessionTally.accessibilityRebindsWithoutChange.incrementAndGet() }
    private val cutsceneRebinds = RebindEpisode { SessionTally.accessibilityRebindsWithoutChange.incrementAndGet() }
    private val unknownScreenRebinds = RebindEpisode { SessionTally.accessibilityRebindsWithoutChange.incrementAndGet() }

    /** Where the dialog-tick and cutscene ladders stop; the run's one stronger toggle moves this out once. */
    private val dialogTicksBeforeStop: Int = 25
    private var dialogStopAt: Int = dialogTicksBeforeStop
    private var cutsceneStopAt: Int = maxCutsceneAdvanceBeforeStop

    /** Whether the bot should attempt the crane game. On by default: it spends nothing. */
    protected val enableCraneGameAttempt: Boolean = SettingsHelper.getBooleanSetting("general", "enableCraneGameAttempt", true)

    /** Whether the bot should check for a skill point threshold. */
    protected val enableSkillPointCheck: Boolean = SettingsHelper.getBooleanSetting("skills", "enableSkillPointCheck")

    /** Whether the bot should stop at a specified date. */
    protected val enableStopAtDate: Boolean = SettingsHelper.getBooleanSetting("general", "enableStopAtDate")

    /** Whether the bot should stop before the final race. */
    protected val enableStopBeforeFinals: Boolean = SettingsHelper.getBooleanSetting("general", "enableStopBeforeFinals")

    /** Whether the bot must rest before Summer. */
    protected var mustRestBeforeSummer: Boolean = readMustRestBeforeSummer()
        private set

    private fun readMustRestBeforeSummer(): Boolean = SettingsHelper.getBooleanSetting("training", "mustRestBeforeSummer")

    /** Preset-owned; a preset that never set it reads back `rank`, which keeps both dynamic triggers inert. Manual mode ignores it. */
    internal var skillSpendObjective: SkillSpendObjective = readSkillSpendObjective()
        private set

    private fun readSkillSpendObjective(): SkillSpendObjective =
        SkillSpendObjective.fromPersisted(SettingsHelper.getStringSetting("skills", "skillSpendObjective", "rank"))

    /** Deliberately NOT part of the outcome-config fingerprint: resolving there would rotate every arm and flag phantom [CONFIG_DRIFT],
     * so the skill_spend records carry the resolved threshold/tier/reason instead. */
    internal var resolvedSkillThreshold: ResolvedSkillThreshold = resolveAndLogSkillThreshold()
        private set

    private fun resolveAndLogSkillThreshold(): ResolvedSkillThreshold =
        resolveSkillThresholdFromSettings().also {
            MessageLog.i(TAG, "[SKILLS] Skill spend policy: ${it.reason}; objective: ${skillSpendObjective.token()}.")
        }

    /** The number of skill points required to trigger a check. */
    protected val skillPointsRequired: Int
        get() = resolvedSkillThreshold.value

    /** Instance fields so a new career resets them; never move these to the companion. */

    /** Valid only while its `turn` equals `date.day`. */
    private var currentGoalSnapshot: GoalDeadlineSnapshot? = null

    /** Both CRITICAL_RACE arms and LONG_GOAL_RECOVERY share this set, so firing 2 turns out suppresses the 1-turn re-fire and distinct race turns in the same window cannot overwrite each other. */
    private val handledCriticalRaceTurns: MutableSet<Int> = mutableSetOf()

    internal val plannedSkillEvidence = PlannedSkillEvidenceStore()

    internal var activeTriggerContext: SkillTriggerContext? = null

    /** Empty on any failure so the matcher stays inert. */
    private val goalRaceNameCandidates: Set<String> by lazy { loadGoalRaceNameCandidates() }

    private fun loadGoalRaceNameCandidates(): Set<String> {
        val settingsManager = SQLiteSettingsManager(game.myContext)
        return try {
            if (!settingsManager.isAvailable()) return emptySet()
            val database = settingsManager.readableDatabase ?: return emptySet()
            val names = mutableSetOf<String>()
            database.query("races", arrayOf("name", "nameFormatted"), null, null, null, null, null).use { cursor ->
                while (cursor.moveToNext()) {
                    cursor.getString(0)?.takeIf { it.isNotBlank() }?.let { names.add(it) }
                    cursor.getString(1)?.takeIf { it.isNotBlank() }?.let { names.add(it) }
                }
            }
            names
        } catch (e: Exception) {
            MessageLog.w(TAG, "[SKILLS] Failed to load race names for goal matching: ${e.message}. Critical-race goal arm stays inert.")
            emptySet()
        } finally {
            settingsManager.close()
        }
    }

    /** The list of date strings at which the bot should stop. */
    protected val stopAtDates: List<String> =
        run {
            val json = SettingsHelper.getStringSetting("general", "stopAtDates", "[\"Senior January Early\"]")
            try {
                org.json.JSONArray(json).let { arr ->
                    (0 until arr.length()).map { arr.getString(it) }
                }
            } catch (_: Exception) {
                listOf()
            }
        }

    /** Whether a recreation date event has been completed today. */
    protected var recreationDateCompleted: Boolean = false

    /** Whether the support-card recreation ("dating") schedule is enabled. */
    protected val enableDatingSchedule: Boolean = SettingsHelper.getBooleanSetting("general", "enableDatingSchedule", false)

    /** Whether a scheduled recreation outing that got pre-empted (a race, or recreation not yet available) should be made up on the next available turn. */
    protected val enableRecreationCatchUp: Boolean = SettingsHelper.getBooleanSetting("general", "enableRecreationCatchUp", true)

    /** The set of 1-indexed career turns (1-72) pinned for regular recreation outings. */
    protected val recreationTurns: Set<Int> =
        run {
            val json = SettingsHelper.getStringSetting("general", "recreationTurns", "[29,35,43,47,52,55,58]")
            try {
                org.json.JSONArray(json).let { arr -> (0 until arr.length()).map { arr.getInt(it) }.toSet() }
            } catch (_: Exception) {
                setOf()
            }
        }

    /** The single career turn pinned for the final outing / Pure Passion activation, or a non-positive value when unset. */
    protected val purePassionTurn: Int = SettingsHelper.getIntSetting("general", "purePassionTurn", -1)

    /** The total outings in the active support card's recreation chain (Team Sirius 7, Heirs to the Throne 5). */
    protected val recreationTotalOutings: Int = SettingsHelper.getIntSetting("general", "recreationTotalOutings", 7)

    /** Run-lifetime chain state the schedule keys on. Distinct from [recreationDateCompleted], which means "handled TODAY" and resets every turn
     * (load-bearing for the recovery paths); upstream overloads one flag for both. */
    protected var recreationChainComplete: Boolean = false

    /** The number of recreation outings actually started this run. Used to hold the final outing for the Pure Passion turn. */
    protected var recreationOutingsStarted: Int = 0

    /** The group-event chain length as last read from the game's "X/Y" progress, or the configured fallback until the partner dialog is first read. */
    protected var recreationTotalOutingsKnown: Int = recreationTotalOutings

    /** Bounds repeated failed mandatory-race prep entries so a stuck prep screen yields to unknown-screen recovery. */
    internal val mandatoryRacePrepAbortGuard = RaceScreenAbortGuard()

    /** Bounds repeated failed standalone-race entries so a stuck paddock or hanging race yields to unknown-screen recovery. */
    private val standaloneRaceAbortGuard = RaceScreenAbortGuard()

    protected open fun resetRaceScreenAbortGuards() {
        mandatoryRacePrepAbortGuard.reset()
        standaloneRaceAbortGuard.reset()
    }

    /** Backing out does not advance the game turn, so without this latch the decision loop would re-choose DATE and reopen the same dialog forever. */
    protected var recreationAttemptFailedThisTurn: Boolean = false

    private val unmovedEnergyRecoveries = UnmovedEnergyRecoveries()

    /** The turn number when the stop-at-date check first started. */
    protected var stopAtDateInitialTurnNumber: Int = -1
    private val inexactPreDebutStopBacktracker = InexactPreDebutStopBacktracker()

    /** The turn number when the pre-finals stop check first started. */
    protected var stopBeforeFinalsInitialTurnNumber: Int = -1

    /** Flag indicating if the bot needs to check its fan count. */
    protected var bNeedToCheckFans: Boolean = true

    /** Flag indicating if the bot has already tried checking fans today. */
    protected var bHasTriedCheckingFansToday: Boolean = false

    /** Flag indicating if the skill point threshold has been handled.
     * This is necessary since the user may have enabled the skill point check
     * skill spending plan. If their plan ends up not purchasing many skills,
     * then it is possible that we could get stuck in a loop of hitting the
     * skill point threshold and attempting to buy skills every single turn.
     * To resolve this, we only allow the skill point check to be handled
     * once per run.
     */
    protected var bHasHandledSkillPointCheck: Boolean = false

    protected var skillPointCheckAttempts: Int = 0

    protected val skillPointCheckMaxAttempts: Int = 3

    /** Set by a completed high-water or pre-finals session that held SP for a Grand Concert gold; see [shouldRearmHighWater]. */
    protected var heldGoldCost: Int? = null

    protected var heldGoldAtSkillPoints: Int = 0

    /** True once a Grandmasters mid-career HIGH_WATER session confirms the velocity ramp target is met with no non-velocity planned skills pending. */
    protected var gmVelocityRampComplete: Boolean = false

    /** Last turn on which a Grandmasters HIGH_WATER velocity ramp check completed, used to pace re-checks when incomplete. */
    protected var gmVelocityRampLastCheckDay: Int? = null

    /** Flag indicating if the pre-finals check has been handled. */
    protected var bHasHandledPreFinalsCheck: Boolean = false

    protected var preFinalsCheckAttempts: Int = 0

    protected val preFinalsCheckMaxAttempts: Int = 3

    /** Flag indicating if the bot has checked for a maiden race today. */
    var bHasCheckedForMaidenRaceToday: Boolean = false

    /** Flag indicating if the date has been checked during the current turn.
     * This is necessary to prevent redundant date checks when no game-advancing action was taken.
     * Reset to false when training, resting, racing, or other game-advancing actions complete.
     */
    protected var bHasCheckedDateThisTurn: Boolean = false

    /** Set when [onBeforeMainScreenUpdate] advances or first observes the date so [handleMainScreen] keeps `dateChanged = true`. */
    protected var pendingPreUpdateDateChange: Boolean = false

    /** Set when [onBeforeMainScreenUpdate] completes a fresh date read on the current turn so a failed follow-up read does not clear freshness. */
    protected var bPreHookDateReadFresh: Boolean = false

    private val racingPopupTurn = RacingPopupTurn()

    /** Computed once at the top of [handleMainScreen] and reused, avoiding three template-match scans per turn; reset on every fresh turn. */
    protected var cachedScheduledRaceDay: Boolean = false
    protected var cachedMandatoryRaceDay: Boolean = false

    /** Separate from [cachedMandatoryRaceDay]: the goal ribbon stays visible for any active objective, so it must not feed the forced-RACE branch.
     * Backs only the Trackblazer irregular-training gate, where over-blocking is conservative. */
    protected var cachedGoalRibbonDay: Boolean = false

    /** Shadow-only: the latest pre-decision main-screen snapshot, read by no gameplay path. */
    var shadowCareerState: CareerState? = null
        private set

    private val careerStateLatch = CareerStateTurnLatch { inexactPreDebutStopBacktracker.noteTurnAdvanced() }

    /** The `careerToken + seq` join authority between the career_state and decision_trace streams; restarts at seq 1 per Campaign. */
    private val careerStateSeq = CareerStateDecisionSequence()

    /** Cleared at the start of each decision turn and written only from a proven race-completion tail, so a completed-race fact never leaks into a
     * turn that completed no race. */
    private val pendingEnteredRace = PendingEnteredRace()

    /** Last write wins, so a scenario override can replace the base path's weaker identity. Observability only: read solely at trace-emit time. */
    fun recordEnteredRace(entry: EnteredRace) {
        pendingEnteredRace.record(entry)
        StatusBoard.raceRun()
    }

    /** The same per-career seq stamped on decision_trace and career_state, read-only so it cannot advance the sequence. Grand Concert's
     * `[GC_PP_INCOME]` uses it to tell apart Pre-Debut trainings that share one canonical turn number. */
    fun currentDecisionSeq(): Int? = careerStateSeq.current()

    /** Hook for scenario-specific state that should be cleared after a lobby re-entry or game reopen (e.g. Grand Concert's same-turn no-buy mark). */
    protected open fun onCareerReenteredFromLobby() {}

    protected fun invalidateDateAfterTurnAdvance() {
        bHasCheckedDateThisTurn = false
        date.lastUpdateSucceeded = false
        date.lastUpdateDayExact = false
    }

    protected fun invalidateDateReadState() {
        invalidateDateAfterTurnAdvance()
        onCareerReenteredFromLobby()
    }

    /** Monotonic turn-advance counter incremented on every turn-start reset and every turn-advancing action. */
    protected var turnAdvanceEpoch: Long = 0L
        private set

    /** Advances [turnAdvanceEpoch] so scenario latches keyed on turn progress reset even when date OCR misses. */
    protected fun advanceTurnEpoch() {
        turnAdvanceEpoch++
    }

    /** Every turn-advancing path that resets [bHasCheckedDateThisTurn] must also rearm CareerState, or that turn produces no shadow snapshot.
     * [executeAction] does this inline; overrides that bypass it (e.g. Trackblazer's TRAIN fast path) call this directly. */
    protected fun armCareerStateForNewTurn() {
        careerStateLatch.armForNewTurn()
        advanceTurnEpoch()
    }

    /** Rearms CareerState and advances [turnAdvanceEpoch] only when the action actually advanced the game turn. */
    protected fun armCareerStateForNewTurnIf(advanced: Boolean) {
        careerStateLatch.armForNewTurnIf(advanced)
        if (advanced) {
            advanceTurnEpoch()
        }
    }

    // //////////////////////////////////////////////////////////////////////////////////////////////////
    // //////////////////////////////////////////////////////////////////////////////////////////////////
    // Debug Tests

    /**
     * Starts the automated tests for the campaign.
     *
     * @return True if any tests were run, false otherwise.
     */
    override fun startTests(): Boolean {
        val fnMap: Map<String, () -> Unit> =
            mapOf(
                "debugMode_startTemplateMatchingTest" to ::startTemplateMatchingTest,
                "debugMode_startSingleTrainingOCRTest" to training::startSingleTrainingOCRTest,
                "debugMode_startComprehensiveTrainingOCRTest" to training::startComprehensiveTrainingOCRTest,
                "debugMode_startRaceListDetectionTest" to racing::startRaceListDetectionTest,
                "debugMode_startMainScreenUpdateTest" to this::startMainScreenUpdateTest,
                "debugMode_startScrollBarDetectionTest" to ::startScrollBarDetectionTest,
                "debugMode_startSkillListBuyTest" to skillPlan::startSkillListBuyTest,
                "debugMode_startTraineeSelectTest" to ::startTraineeSelectTest,
                "debugMode_startDeckStatReadTest" to ::startDeckStatReadTest,
                "debugMode_startDeckNumberReadTest" to ::startDeckNumberReadTest,
                "debugMode_startHostBorrowSwipeTest" to ::startHostBorrowSwipeTest,
                "debugMode_startHostLegacySwipeTest" to ::startHostLegacySwipeTest,
                "debugMode_startSupportDeckRehearsalTest" to ::startSupportDeckRehearsalTest,
                "debugMode_startSmartBorrowRehearsalTest" to ::startSmartBorrowRehearsalTest,
                "debugMode_startSmartBorrowLocateTest" to ::startSmartBorrowLocateTest,
                "debugMode_startBorrowRemoveProbeTest" to ::startBorrowRemoveProbeTest,
                "debugMode_startSmartBorrowSelectRollbackTest" to ::startSmartBorrowSelectRollbackTest,
                "debugMode_startBuildAwareLaunchGateTest" to ::startBuildAwareLaunchGateTest,
                "debugMode_startBorrowPoolScanTest" to ::startBorrowPoolScanTest,
                "debugMode_startRainbowDetectionTest" to ::startRainbowDetectionTest,
                "debugMode_startVeteranRosterReadTest" to ::startVeteranRosterReadTest,
                "debugMode_startVeteranRosterScanTest" to ::startVeteranRosterScanTest,
                "debugMode_startVeteranInspirationReadTest" to ::startVeteranInspirationReadTest,
                "debugMode_startVeteranInspirationScanTest" to ::startVeteranInspirationScanTest,
                "debugMode_startVeteranProtectionScanTest" to ::startVeteranProtectionScanTest,
                "debugMode_startGameRestartTest" to ::startGameRestartTest,
            )

        return game.diagnosticSelection?.dispatch(fnMap) ?: false
    }

    /**
     * Live check of the stuck-game restart on a healthy game: the own-input probe, then the restart the unknown-screen ladder's
     * second attempt makes ([Game.reopenGame], attempt 2). Taps nothing in the game; the career resumes via Continue Career. Tagged [RESTART-TEST].
     */
    open fun startGameRestartTest() {
        MessageLog.i(TAG, "\n[TEST] [RESTART-TEST] Checking the bot's own taps, then restarting the game the way a stuck episode's second attempt does. Nothing in the game is tapped.")
        // The Home check trusts the window in front, so this proves the read names the game while it is in front.
        val front = game.frontWindowPackage()
        MessageLog.i(TAG, "[TEST] [RESTART-TEST] Window in front before Home: ${front ?: "unreadable"}.")
        MessageLog.i(TAG, "[TEST] [RESTART-TEST] Not-responding check (reads only): ${game.anrCheckReport()}.")
        if (front != Game.GAME_PACKAGE) {
            MessageLog.w(TAG, "[TEST] [RESTART-TEST] Stopping: the game must be in front, and the window read named ${front ?: "nothing"}. Nothing was tapped or closed.")
            return
        }
        val ownInput = game.ownInputReachesScreen()
        MessageLog.i(TAG, "[TEST] [RESTART-TEST] Own-input probe: $ownInput (ARRIVED: the bot's taps reach the screen; LOST: they do not; INCONCLUSIVE: not proven either way).")
        val reopen = game.reopenGame(attempt = 2)
        MessageLog.i(TAG, "[TEST] [RESTART-TEST] Result $reopen: ${reopenOutcomeWords(reopen)}. Start the bot normally to resume a career in progress.")
    }

    /** Debug: samples rainbow-ring detection on the Training screen for ~5s and saves an annotated crop for calibration. */
    open fun startRainbowDetectionTest() {
        MessageLog.i(TAG, "\n[TEST] Now beginning the Rainbow Detection test. Point the game at the Training screen so the support face circles are visible.")
        val passes = 5
        for (pass in 1..passes) {
            MessageLog.i(TAG, "[TEST] Rainbow detection pass $pass/$passes:")
            game.imageUtils.debugRainbowDetection()
            if (pass < passes) game.wait(1.0)
        }
        MessageLog.i(TAG, "[TEST] Rainbow Detection test complete. Check the logged metrics and the saved debugRainbowDetection.png crop to calibrate geometry/thresholds.")
    }

    /** Read-only Trainee Select OCR diagnostic: logs the header detector and name-banner reads without tapping. Park on Trainee Select first. */
    open fun startTraineeSelectTest() {
        MessageLog.i(TAG, "\n[TEST] Running read-only Trainee Select OCR diagnostic...")
        CareerLaunchNavigator(game.myContext).debugTraineeSelectRead(game.imageUtils)
    }

    /** Read-only deck composition diagnostic: logs stat-type counts off the deck screen. Park on the deck-selection screen first. */
    open fun startDeckStatReadTest() {
        MessageLog.i(TAG, "\n[TEST] Running read-only deck composition OCR diagnostic...")
        CareerLaunchNavigator(game.myContext).debugDeckStatRead(game.imageUtils)
    }

    /** Read-only diagnostic: logs the raw OCR and parsed deck number off the career-start Support Formation screen. */
    open fun startDeckNumberReadTest() {
        MessageLog.i(TAG, "\n[TEST] Running read-only Deck-number OCR diagnostic...")
        CareerLaunchNavigator(game.myContext).debugDeckNumberRead(game.imageUtils)
    }

    /** Runs one authenticated host swipe on an already-open Borrow Card list, then stops. */
    open fun startHostBorrowSwipeTest() {
        MessageLog.i(TAG, "\n[HOST-INPUT] Borrow list diagnostic starting. Park the game on the open Borrow Card list.")
        val report = CareerLaunchNavigator(game.myContext).rehearseHostBorrowSwipe(game.imageUtils)
        MessageLog.i(TAG, "[HOST-INPUT] scope=${report.scope.wire} transport=${report.execution.status.wire} foreground=${report.execution.foreground} movement=${report.movement} result=${report.execution.detailCode}")
    }

    /** Runs one authenticated host swipe on an already-open Legacy Sparks list, then stops. */
    open fun startHostLegacySwipeTest() {
        MessageLog.i(TAG, "\n[HOST-INPUT] Legacy Sparks diagnostic starting. Park the game on the already-open Sparks list.")
        val report = CareerLaunchNavigator(game.myContext).rehearseHostLegacySwipe(game.imageUtils)
        MessageLog.i(TAG, "[HOST-INPUT] scope=${report.scope.wire} transport=${report.execution.status.wire} foreground=${report.execution.foreground} movement=${report.movement} result=${report.execution.detailCode}")
    }

    /** Read-only Veteran Roster / Umamusume Details diagnostic: logs every readable field off the parked screen without tapping. */
    open fun startVeteranRosterReadTest() {
        MessageLog.i(TAG, "\n[TEST] Running read-only Veteran Roster OCR diagnostic...")
        VeteranRosterReader(game.imageUtils, VeteranIdentityCatalog.loadFromAssets(game.myContext)).debugRead()
    }

    /** Read-only roster enumeration: opens the first card once, walks the next chevron, and writes a roster_scan header plus roster_entry rows to
     * outcomes/roster_scan.jsonl. Every coordinate is checked against the deny list; `veteranRosterScanLimit` caps entries (0 = whole roster). */
    open fun startVeteranRosterScanTest() {
        val selected = requireNotNull(game.diagnosticSelection)
        val limit = selected.rosterLimit
        val evidence = selected.rosterEvidence
        MessageLog.i(
            TAG,
            "\n[TEST] Running read-only Veteran Roster enumeration (entryLimit=${if (limit > 0) limit.toString() else "none"}, evidence=${if (evidence) "on" else "off"})...",
        )
        VeteranRosterScanner(game).runScan(limit, evidence)
    }

    /** Read-only: logs every Inspiration factor name, kind and star count off an open Umamusume Details dialog, tagged `[INSPIRATION-TEST]`.
     * Swipes only inside the panel and persists nothing. */
    open fun startVeteranInspirationReadTest() {
        MessageLog.i(TAG, "\n[TEST] Running read-only Veteran Inspiration diagnostic...")
        VeteranInspirationReader(game, com.steve1316.uma_android_automation.utils.VeteranFactorDomain.loadFromAssets(game.myContext)).debugRead()
    }

    /** Read-only: walks the roster with the next chevron and writes veteran_inspiration records plus a scan header to outcomes/veteran_inspiration.jsonl.
     * `veteranInspirationScanLimit` caps captures (0 = all); `veteranInspirationScanStartIndex` resumes a stopped crawl. */
    open fun startVeteranInspirationScanTest() {
        val selected = requireNotNull(game.diagnosticSelection)
        val limit = selected.inspirationLimit
        val startIndex = selected.inspirationStartIndex
        MessageLog.i(
            TAG,
            "\n[TEST] Running read-only Veteran Inspiration capture (entryLimit=${if (limit > 0) limit.toString() else "none"}, startIndex=$startIndex)...",
        )
        VeteranInspirationScanner(game).runScan(limit, startIndex)
    }

    /** Read-only: probes via Display Settings > Filter whether any Veteran is favorited or has a memo (the markers that block a release), using the
     * game's "OK disabled when the selection is empty" signal without applying a filter. Writes outcomes/veteran_protection.jsonl and leaves through Cancel. */
    open fun startVeteranProtectionScanTest() {
        MessageLog.i(TAG, "\n[TEST] Running read-only Veteran protection probe...")
        VeteranProtectionScanner(game).runScan()
    }

    /** Rehearses the production saved-deck selector (real OCR and arrow taps) for runQueue.supportDeckIndex, then stops. Never borrows, never presses
     * Start Career, spends no TP. Tagged `[DECK-REHEARSAL]`. */
    open fun startSupportDeckRehearsalTest() {
        MessageLog.i(TAG, "\n[TEST] Running support-deck selector rehearsal diagnostic...")
        CareerLaunchNavigator(game.myContext).rehearseRequiredSupportDeck(game.imageUtils)
    }

    /** Runs the production Smart Borrow sub-flow on the Support Formation screen, then verifies the required deck is still active. Never presses
     * Start Career, spends no TP. Tagged `[BORROW-REHEARSAL]`. */
    open fun startSmartBorrowRehearsalTest() {
        MessageLog.i(TAG, "\n[TEST] Running Smart Borrow rehearsal diagnostic...")
        CareerLaunchNavigator(game.myContext).rehearseSmartBorrowForRequiredDeck(game.imageUtils)
    }

    /** Read-only: reads the offline borrow intent, opens the Borrow Card picker and reports which live row is the recommended card. Taps no card,
     * spends nothing. Tagged `[BORROW-LOCATE]`. */
    open fun startSmartBorrowLocateTest() {
        MessageLog.i(TAG, "\n[TEST] Running read-only Smart Borrow locate rehearsal...")
        CareerLaunchNavigator(game.myContext).apply { attachLiveGame(game) }.locateSmartBorrowIntentReadOnly(game.imageUtils)
    }

    /** Probes the picker's Remove control on a throwaway card the operator borrowed first; the only borrow diagnostic that mutates anything. Never
     * presses Start Career. Tagged `[BORROW-REMOVE-PROBE]`. */
    open fun startBorrowRemoveProbeTest() {
        MessageLog.i(TAG, "\n[TEST] Running Borrow Remove behaviour probe...")
        CareerLaunchNavigator(game.myContext).probeBorrowRemoveBehavior(game.imageUtils)
    }

    /** Selects the intent's row, verifies the committed slot via the picker's "Selected" marker, Removes it and confirms the slot is empty, twice.
     * Both steps are reversible; never presses Start Career. Tagged `[BORROW-SELECT]`. */
    open fun startSmartBorrowSelectRollbackTest() {
        MessageLog.i(TAG, "\n[TEST] Running Smart Borrow select-verify-rollback rehearsal...")
        CareerLaunchNavigator(game.myContext).apply { attachLiveGame(game) }.rehearseSmartBorrowSelectAndRollback(game.imageUtils)
    }

    /** Dry-runs the production build-aware launch transaction to READY_TO_START_CAREER, then rolls the borrow back via Remove instead of pressing
     * Start Career. Fails closed with no legacy fallback. Tagged `[LAUNCH-GATE]`. */
    open fun startBuildAwareLaunchGateTest() {
        MessageLog.i(TAG, "\n[TEST] Running build-aware launch-gate dry-run...")
        CareerLaunchNavigator(game.myContext).apply { attachLiveGame(game) }.dryRunBuildAwareLaunchGate(game.imageUtils)
    }

    /** Read-only census of the Borrow Card pool into outcomes/borrow_pool.jsonl; never taps a row or presses Start Career. `borrowPoolScanLimit`
     * caps rows (0 = all); `borrowPoolScanEvidence` enables raw-read logging. Tagged `[BORROW-POOL]`. */
    open fun startBorrowPoolScanTest() {
        val limit = SettingsHelper.getIntSetting("debug", "borrowPoolScanLimit", 0)
        val evidence = SettingsHelper.getBooleanSetting("debug", "borrowPoolScanEvidence", false)
        MessageLog.i(TAG, "\n[TEST] Running read-only Borrow pool census (entryLimit=${if (limit > 0) limit.toString() else "none"}, evidence=${if (evidence) "on" else "off"})...")
        CareerLaunchNavigator(game.myContext).apply { attachLiveGame(game) }.scanBorrowPoolReadOnly(game.imageUtils, entryLimit = limit, captureEvidence = evidence)
    }

    /**
     * Performs a basic template matching test on the Home screen to determine the best scale for the device.
     */
    open fun startTemplateMatchingTest() {
        MessageLog.i(TAG, "\n[TEST] Now beginning basic template match test on the Home screen.")
        MessageLog.i(TAG, "[TEST] Template match confidence setting will be overridden for the test.\n")
        var results =
            mutableMapOf<String, MutableList<ScaleConfidenceResult>>(
                LabelEnergy.template.path to mutableListOf(),
                IconTazuna.template.path to mutableListOf(),
                LabelStatTableHeaderSkillPoints.template.path to mutableListOf(),
            )
        results = game.imageUtils.startTemplateMatchingTest(results)
        MessageLog.i(TAG, "\n[TEST] Basic template match test complete.")

        // Print all scale/confidence combinations that worked for each template.
        for ((templateName, scaleConfidenceResults) in results) {
            if (scaleConfidenceResults.isNotEmpty()) {
                MessageLog.i(TAG, "[TEST] All working scale/confidence combinations for $templateName:")
                for (result in scaleConfidenceResults) {
                    MessageLog.i(TAG, "[TEST]\tScale: ${result.scale}, Confidence: ${result.confidence}")
                }
            } else {
                MessageLog.w(TAG, "[WARN] startTemplateMatchingTest:: No working scale/confidence combinations found for $templateName")
            }
        }

        // Then print the median scales and confidences.
        val medianScales = mutableListOf<Double>()
        val medianConfidences = mutableListOf<Double>()
        for ((templateName, scaleConfidenceResults) in results) {
            if (scaleConfidenceResults.isNotEmpty()) {
                val sortedScales = scaleConfidenceResults.map { it.scale }.sorted()
                val sortedConfidences = scaleConfidenceResults.map { it.confidence }.sorted()
                val medianScale = sortedScales[sortedScales.size / 2]
                val medianConfidence = sortedConfidences[sortedConfidences.size / 2]
                medianScales.add(medianScale)
                medianConfidences.add(medianConfidence)
                MessageLog.i(TAG, "[TEST] Median scale for $templateName: $medianScale")
                MessageLog.i(TAG, "[TEST] Median confidence for $templateName: $medianConfidence")
            }
        }

        if (medianScales.isNotEmpty()) {
            MessageLog.i(TAG, "\n[TEST] The following are the recommended scales to set: $medianScales.")
            MessageLog.i(TAG, "[TEST] The following are the recommended confidences to set: $medianConfidences.")
        } else {
            MessageLog.e(TAG, "\n[ERROR] startTemplateMatchingTest:: No median scale/confidence can be found.")
        }
    }

    /**
     * Performs a comprehensive update test on the Main screen and perform all Main screen updates.
     */
    open fun startMainScreenUpdateTest() {
        MessageLog.i(TAG, "\n[TEST] Now beginning the Main Screen update test.")

        // Update the date.
        updateDate()

        // Perform parallel turn-start updates (stats, mood, energy, skill points, etc.).
        val sourceBitmap = game.imageUtils.getSourceBitmap()
        performTurnStartUpdates(sourceBitmap)

        // Update the aptitudes.
        openAptitudesDialog()
        handleDialogs()

        // Update the fan count.
        openFansDialog()
        handleDialogs()

        trainee.logInfo()
        MessageLog.i(TAG, "\n[TEST] Main Screen update test complete.")
    }

    /**
     * Performs a scrollbar detection and functionality test on the current screen.
     *
     * Detects the scrollbar and attempts to scroll it up and down.
     */
    fun startScrollBarDetectionTest() {
        MessageLog.i(TAG, "\n[TEST] Now beginning scrollbar detection test on the current screen.")

        // Initial detection pass.
        val scrollList = ScrollList.create(game)
        if (scrollList == null) {
            MessageLog.i(TAG, "[TEST] Could not detect a list on the current screen.")
            return
        }

        val scrollBarRegion = scrollList.getListScrollBarBoundingRegion()
        if (scrollBarRegion.first != null) {
            MessageLog.i(TAG, "[TEST] Scrollbar detected at: ${scrollBarRegion.first}")
            if (scrollBarRegion.second != null) {
                MessageLog.i(TAG, "[TEST] Scrollbar thumb detected at: ${scrollBarRegion.second}")
            } else {
                MessageLog.i(TAG, "[TEST] No scrollbar thumb detected.")
            }

            // Try scrolling down.
            MessageLog.i(TAG, "[TEST] Attempting to scroll DOWN...")
            scrollList.scrollDown()
            MessageLog.i(TAG, "[TEST] Scroll DOWN attempted.")

            game.wait(1.0)

            // Try scrolling up.
            MessageLog.i(TAG, "[TEST] Attempting to scroll UP...")
            scrollList.scrollUp()
            MessageLog.i(TAG, "[TEST] Scroll UP attempted.")

            MessageLog.i(TAG, "[TEST] Scrollbar detection test complete.")
        } else {
            MessageLog.i(TAG, "[TEST] No scrollbar detected on the current screen.")
        }
    }

    // //////////////////////////////////////////////////////////////////////////////////////////////////
    // //////////////////////////////////////////////////////////////////////////////////////////////////

    /**
     * Handles game dialogs by identifying them and performing the appropriate responses.
     *
     * @param dialog The optional dialog interface to handle.
     * @param args Additional arguments for dialog handling logic.
     * @return The result of the dialog handling operation.
     */
    override fun handleDialogs(dialog: DialogInterface?, args: Map<String, Any>): DialogHandlerResult {
        val result: DialogHandlerResult = super.handleDialogs(dialog, args)
        if (result !is DialogHandlerResult.Unhandled) {
            return result
        }

        when (result.dialog.name) {
            "consecutive_race_warning" -> {
                return handleConsecutiveRaceWarning(result.dialog, args)
            }

            "insufficient_goal_race_result_pts" -> {
                if (!bHasCheckedDateThisTurn) {
                    MessageLog.i(TAG, "[RACE] Insufficient Goal Race Result Pts dialog detected before turn-start updates. Closing it to perform checks first.")
                    result.dialog.close(game.imageUtils)
                } else {
                    MessageLog.i(TAG, "[RACE] Insufficient Goal Race Result Pts dialog! Forced to race...")
                    racing.hasInsufficientGoalRacePtsRequirement = true
                    result.dialog.ok(game.imageUtils)
                    game.wait(2.0)
                }
            }

            "goal_not_reached" -> {
                // We are handling the logic for when to race on our own. Thus, we just close this warning.
                markRacingPopup("the game showed its goal-not-reached popup")
                result.dialog.close(game.imageUtils)
            }

            "insufficient_fans" -> {
                // We are handling the logic for when to race on our own. Thus, we just close this warning.
                markRacingPopup("the game showed its insufficient-fans popup")
                result.dialog.close(game.imageUtils)
            }

            "scheduled_race_available" -> {
                MessageLog.i(TAG, "[INFO] There is a scheduled race today. Closing to perform turn-start updates...")
                result.dialog.close(game.imageUtils)
                game.waitForLoading()
            }

            "strategy" -> {
                if (!trainee.bHasUpdatedAptitudes) {
                    trainee.bTemporaryRunningStyleAptitudesUpdated = racing.updateRaceScreenRunningStyleAptitudes()
                }

                if (!date.dayObserved) {
                    MessageLog.i(TAG, "[DIALOG] Unknown date. Using Original race strategy.")
                }

                var runningStyle: RunningStyle?
                val runningStyleString: String =
                    when {
                        // Special case for when the bot has not been able to check the date i.e. when the bot starts at the race screen.
                        !date.dayObserved -> racing.resolveStrategyForCurrentRace(isJuniorYear = false)

                        date.year == DateYear.JUNIOR -> racing.resolveStrategyForCurrentRace(isJuniorYear = true)

                        else -> racing.resolveStrategyForCurrentRace(isJuniorYear = false)
                    }
                when (runningStyleString.uppercase()) {
                    // Do not select a strategy. Use what is already selected.
                    "DEFAULT" -> {
                        MessageLog.i(TAG, "[DIALOG] Using the default running style.")
                        result.dialog.ok(game.imageUtils)
                        // Confirming this dialog triggers connection to server.
                        game.waitForLoading()
                        // If date is unknown we want to set style next time we're at race prep screen.
                        trainee.bHasSetRunningStyle = date.day != 1
                        racing.bHasSetTemporaryRunningStyle = true
                        return DialogHandlerResult.Handled(result.dialog)
                    }

                    // Auto-select the optimal running style based on trainee aptitudes.
                    "AUTO" -> {
                        MessageLog.i(TAG, "[DIALOG] Auto-selecting the trainee's optimal running style.")
                        runningStyle = trainee.runningStyle
                    }

                    else -> {
                        MessageLog.i(TAG, "[DIALOG] Using user-specified running style: $runningStyleString")
                        runningStyle = RunningStyle.fromShortName(runningStyleString)
                    }
                }

                when (runningStyle) {
                    RunningStyle.FRONT_RUNNER -> {
                        ButtonRaceStrategyFront.click(game.imageUtils)
                    }

                    RunningStyle.PACE_CHASER -> {
                        ButtonRaceStrategyPace.click(game.imageUtils)
                    }

                    RunningStyle.LATE_SURGER -> {
                        ButtonRaceStrategyLate.click(game.imageUtils)
                    }

                    RunningStyle.END_CLOSER -> {
                        ButtonRaceStrategyEnd.click(game.imageUtils)
                    }

                    null -> {
                        // This indicates programmer error.
                        MessageLog.e(TAG, "[ERROR] handleDialogs:: Invalid running style: $runningStyle")
                        result.dialog.close(game.imageUtils)
                        trainee.bHasSetRunningStyle = false
                        return DialogHandlerResult.Handled(result.dialog)
                    }
                }

                // We only want to set this flag if the date has been checked.
                // Otherwise, if the day is still 1, that means we probably started the bot at the racing screen.
                // In this case, we still want to set the running style the next time we get back to the race selection screen after verifying the date.
                if (date.day != 1) {
                    trainee.bHasSetRunningStyle = true
                }
                racing.bHasSetTemporaryRunningStyle = true
                result.dialog.ok(game.imageUtils)
            }

            "try_again" -> {
                return handleTryAgainDialog(result.dialog, args)
            }

            "umamusume_class" -> {
                val bitmap: Bitmap = game.imageUtils.getSourceBitmap()
                val templateBitmap: Bitmap? = game.imageUtils.getBitmaps(LabelUmamusumeClassFans.template.path).second
                if (templateBitmap == null) {
                    MessageLog.e(TAG, "[ERROR] handleDialogs:: Could not get template bitmap for LabelUmamusumeClassFans: ${LabelUmamusumeClassFans.template.path}.")
                    result.dialog.close(game.imageUtils)
                    return DialogHandlerResult.Handled(result.dialog)
                }
                val point: Point? = LabelUmamusumeClassFans.find(game.imageUtils).first
                if (point == null) {
                    MessageLog.w(TAG, "[WARN] handleDialogs:: Could not find LabelUmamusumeClassFans.")
                    result.dialog.close(game.imageUtils)
                    return DialogHandlerResult.Handled(result.dialog)
                }

                // Add a small 8px buffer to vertical component.
                val bbox =
                    BoundingBox(
                        x = game.imageUtils.relX(0.0, (point.x + (templateBitmap.width / 2)).toInt()),
                        y = game.imageUtils.relY(0.0, (point.y - (templateBitmap.height / 2) - 4).toInt()),
                        w = game.imageUtils.relWidth(300),
                        h = game.imageUtils.relHeight(templateBitmap.height + 4),
                    )

                val croppedBitmap =
                    game.imageUtils.createSafeBitmap(
                        bitmap,
                        bbox.x,
                        bbox.y,
                        bbox.w,
                        bbox.h,
                        "dialog::umamusume_class: Cropped bitmap.",
                    )
                if (croppedBitmap == null) {
                    MessageLog.e(TAG, "[ERROR] handleDialogs:: Failed to crop bitmap.")
                    result.dialog.close(game.imageUtils)
                    return DialogHandlerResult.Handled(result.dialog)
                }
                val fans = game.imageUtils.getUmamusumeClassDialogFanCount(croppedBitmap)
                if (fans != null) {
                    trainee.observeFanCount(fans)
                    bNeedToCheckFans = false
                    MessageLog.i(TAG, "[INFO] Updated fan count: ${trainee.fans}")
                } else {
                    MessageLog.w(TAG, "[WARN] handleDialogs:: getUmamusumeClassDialogFanCount returned null.")
                }

                result.dialog.close(game.imageUtils)
            }

            "umamusume_details" -> {
                val prevRunningStyle = trainee.runningStyle
                trainee.updateAptitudes(game.imageUtils)
                trainee.updateStats(game.imageUtils, isAptitudeDialog = true)
                trainee.bTemporaryRunningStyleAptitudesUpdated = false

                // Read the trainee's name once per run while the dialog is still open.
                if (trainee.name.isEmpty()) {
                    trainee.readName(game.imageUtils)
                }

                // Rotation backstop: the only trainee check on the resume path (no Trainee Select). Runs once per career regardless of deck validation.
                if (!bRotationTraineeVerified) {
                    // A stop here must not leave the dialog up: the next Start cannot see the career-end screen behind it.
                    closingOnStop({ result.dialog.close(game.imageUtils, isStopped = ::isDetailsCloseAbortedByUserStop) }) { verifyRotationTrainee() }
                    bRotationTraineeVerified = true
                }

                if (trainee.runningStyle != prevRunningStyle) {
                    // Reset this flag since our preferred running style has changed.
                    trainee.bHasSetRunningStyle = false
                }

                if (enableDeckValidation && !bDeckValidationChecked && trainee.bHasUpdatedAptitudes) {
                    runDeckValidation()
                    bDeckValidationChecked = true
                }

                result.dialog.close(game.imageUtils, isStopped = ::isDetailsCloseAbortedByUserStop)
            }

            "choose_recreation_partner" -> {
                // Close both Choose Recreation Partner and the outer Recreation popup underneath it;
                // a single Cancel exposes the outer popup on the next tryHandleAllDialogs() pass,
                // where DialogHandler would tap the trainee outing and spend the turn.
                MessageLog.i(TAG, "[RECREATION_DATE] Choose Recreation Partner dialog left open. Closing it.")
                if (cancelPartnerDialogConfirmed()) {
                    markRecoveryDialogCancelled("recreation")
                }
            }

            "continue_career" -> {
                // The game fell back to its Home screen mid-career (the daily reset) and its Career button opened this. Resume re-enters this
                // career and never starts a new one; it shares the lobby re-entry's gate and budget, so a Resume that never lands ends as unhandled.
                if (!careerScreenObservedThisTask || lobbyReentryAttempts >= maxLobbyReentryAttempts) {
                    Log.w(TAG, "[WARN] handleDialogs:: Continue Career left open: no career screen seen this run, or the re-entry budget is spent.")
                    return DialogHandlerResult.Unhandled(result.dialog)
                }
                lobbyReentryAttempts++
                if (result.dialog.ok(game.imageUtils)) {
                    SessionTally.lobbyReentries.incrementAndGet()
                    bHasCheckedDateThisTurn = false
                    date.lastUpdateSucceeded = false
                    onCareerReenteredFromLobby()
                    MessageLog.w(TAG, "[RECOVERY] Continue Career dialog mid-career: pressed Resume to re-enter this career (attempt $lobbyReentryAttempts/$maxLobbyReentryAttempts).")
                    game.waitForLoading()
                    game.wait(1.0)
                    settleResumedCareerOrHalt()
                } else {
                    MessageLog.w(TAG, "[RECOVERY] Continue Career dialog mid-career: Resume was not found (attempt $lobbyReentryAttempts/$maxLobbyReentryAttempts).")
                }
            }

            else -> {
                if (!isScenarioHandledDialog(result.dialog.name)) {
                    Log.w(TAG, "[WARN] handleDialogs:: Unknown dialog \"${result.dialog.name}\" detected so it will not be handled.")
                }
                return DialogHandlerResult.Unhandled(result.dialog)
            }
        }

        game.wait(0.5)
        return DialogHandlerResult.Handled(result.dialog)
    }

    /** Subclasses override this to silence base unknown-dialog warnings for dialogs they handle in [handleDialogs]. */
    protected open fun isScenarioHandledDialog(name: String): Boolean = false

    /**
     * Performs campaign-specific checks for special screens or conditions.
     *
     * @return True if the conditions are met, false otherwise.
     */
    open fun checkCampaignSpecificConditions(): Boolean {
        return false
    }

    /** Scenario-specific cleanup that must run at career end even when the `careerComplete` skill plan is off; returns true to re-check Complete Career before skills or Details. */
    open fun prepareCareerEnd(): Boolean = false

    /** The default is the URA-style Learn button; Grand Concert's Complete Career screen overrides it to use its own Skills button. */
    open fun openCareerEndSkillScreen() {
        ButtonCareerEndSkills.click(game.imageUtils)
    }

    /**
     * Handles campaign-specific Training Events.
     */
    open fun handleTrainingEvent() {
        trainingEvent.handleTrainingEvent()
    }

    /**
     * Handles campaign-specific race events.
     *
     * @param isScheduledRace True if the race is scheduled, false otherwise.
     * @return True if the race was handled successfully, false otherwise.
     */
    /** Runs a standalone race when the bot resumes directly on paddock/lineup. Overridden by scenarios that track special races. */
    protected open fun handleStandaloneRace(): Boolean = racing.handleStandaloneRace()

    open fun handleRaceEvents(isScheduledRace: Boolean = false): Boolean {
        val bDidRace: Boolean = racing.handleRaceEvents(isScheduledRace)
        bNeedToCheckFans = bDidRace
        return bDidRace
    }

    /**
     * Performs campaign-specific logic to handle a race win.
     */
    open fun onRaceWin() {
        return
    }

    /** Observation hooks for a scenario's end-of-career record; none changes a decision. */
    open fun onSkillBought(name: String, spPaid: Int, gold: Boolean) {}

    open fun onSkillOffered(name: String, price: Int, discountPct: Int, scanComplete: Boolean) {}

    open fun onTrainingEventResolved(title: String, owner: String, option: Int, rewardLines: List<String>) {}

    /** Appended to the outcome corpus right after the career-end record; null for scenarios that keep none. */
    open fun scenarioCareerEndRecord(fp: String, trainee: String, scenario: String, outcome: String): JSONObject? = null

    /**
     * Executes logic at the very beginning of [handleMainScreen].
     */
    open fun onBeforeMainScreenUpdate() {
        return
    }

    /**
     * Resets any scenario-specific daily flags when a new day is detected.
     */
    open fun resetDailyFlags() {
        return
    }

    /**
     * Called when a consecutive race warning dialog is first detected, before any decision is made.
     *
     * Subclasses can override this to perform pre-processing such as OCR reads.
     * This is called regardless of whether force-race flags are active.
     *
     * @param dialog The detected dialog.
     * @param args Additional arguments from dialog handling.
     */
    open fun onConsecutiveRaceWarningDetected(dialog: DialogInterface, args: Map<String, Any>) {
        return
    }

    /**
     * Determines whether to proceed with a consecutive race despite the warning.
     *
     * Called after [onConsecutiveRaceWarningDetected] and after force-race flags have been checked.
     * This is only called when force-race flags are NOT active - if they are, the race proceeds unconditionally.
     *
     * @param args Additional arguments from dialog handling.
     * @return True to proceed with the race, false to abort and clear racing requirement flags.
     */
    open fun shouldAllowConsecutiveRace(args: Map<String, Any>): Boolean {
        // Default behavior: if force-race flags are not active, abort.
        return false
    }

    /**
     * Determines whether to retry a race after failing.
     *
     * Called when [Racing.disableRaceRetries] is false (non-mandatory race retries).
     * The implementation should handle clicking the retry button if returning true.
     *
     * @param dialog The Try Again dialog.
     * @param args Additional arguments from dialog handling.
     * @param lostGoalRace True after a lost goal race, which may use the career's whole retry budget.
     * @return True if the retry was initiated (button clicked), false to close the dialog without retrying.
     */
    open fun shouldRetryRace(dialog: DialogInterface, args: Map<String, Any>, lostGoalRace: Boolean): Boolean {
        if (racing.bAlarmClockPolicySkippedThisRace) return false
        if (racing.openedTryAgainItself && racing.ordinaryRetryRefusal() != null) return false
        val raceLimit = Racing.raceRetryLimit(lostGoalRace, racing.retriesThisRace, racing.raceRetries, racing.maxRetriesPerRace)
        if (Racing.retryAllowed(lostGoalRace, racing.retriesThisRace, racing.raceRetries, racing.maxRetriesPerRace)) {
            val policy = SettingsHelper.getStringSetting("racing", "alarmClockPolicy", "Never")
            val freeRetryShown = IconOneFreePerDayTooltip.check(game.imageUtils)
            MessageLog.i(TAG, Racing.raceRetryText(freeRetryShown, racing.retriesThisRace + 1, raceLimit, racing.raceRetries - 1, policy, racing.lastRaceGrade, lostGoalRace))
            val prevRetryingLostGoalRace = racing.bRetryingLostGoalRace
            return executeStandardTryAgainRetry(
                applyRetryingFlag = { if (lostGoalRace) racing.bRetryingLostGoalRace = true },
                restoreRetryingFlag = { racing.bRetryingLostGoalRace = prevRetryingLostGoalRace },
                getRaceRetries = { racing.raceRetries },
                setRaceRetries = { racing.raceRetries = it },
                getRetriesThisRace = { racing.retriesThisRace },
                setRetriesThisRace = { racing.retriesThisRace = it },
                persistProgress = { racing.persistActiveRaceAttemptProgress() },
                onPersistFailed = {
                    MessageLog.w(TAG, "[RACE] Failed to persist race retry count before tapping Try Again; declining retry to prevent overspend.")
                },
                waitBeforeTap = { game.wait(0.5) },
                tapTryAgain = { ButtonTryAgain.click(game.imageUtils) },
                onTapMissed = {
                    MessageLog.w(TAG, "[RACE] Try Again click did not land; rolled back retry counter and keeping dialog open for next tick.")
                },
            )
        }
        return false
    }

    /**
     * Handles the consecutive race warning dialog using hook methods for extensibility.
     *
     * @param dialog The detected dialog.
     * @param args Additional arguments from dialog handling.
     * @return The result of the dialog handling operation.
     */
    private fun handleConsecutiveRaceWarning(dialog: DialogInterface, args: Map<String, Any>): DialogHandlerResult {
        val overrideIgnoreConsecutiveRaceWarning = args["overrideIgnoreConsecutiveRaceWarning"] as? Boolean ?: false

        // Pre-processing hook (e.g. Trackblazer OCR).
        onConsecutiveRaceWarningDetected(dialog, args)

        val forceRace = overrideIgnoreConsecutiveRaceWarning || racing.enableForceRacing || racing.ignoreConsecutiveRaceWarning

        val shouldProceed = forceRace || shouldAllowConsecutiveRace(args)

        if (shouldProceed) {
            // Clear the gate so a downstream race-entry abort that does not advance the day can still retry this turn.
            racing.raceRepeatWarningCheck = false
            // If the bot hasn't checked the date yet, it usually means it started on the prep screen or it is the Finale season.
            // If we are explicitly overriding the warning (mandatory race), we should proceed even if the date check hasn't finished.
            if (!bHasCheckedDateThisTurn && !overrideIgnoreConsecutiveRaceWarning && !date.bIsFinaleSeason) {
                MessageLog.i(TAG, "[RACE] Consecutive race warning detected before turn-start updates. Closing it to perform checks first.")
                dialog.close(game.imageUtils)
            } else {
                val isScheduledRace = args["isScheduledRace"] as? Boolean ?: false
                val isMandatoryRace = args["isMandatoryRace"] as? Boolean ?: false

                when {
                    isScheduledRace -> MessageLog.i(TAG, "[RACE] Consecutive race warning! Racing anyway as this is a scheduled race...")
                    isMandatoryRace -> MessageLog.i(TAG, "[RACE] Consecutive race warning! Racing anyway as this is a required race...")
                    else -> MessageLog.i(TAG, "[RACE] Consecutive race warning! Racing anyway...")
                }

                dialog.ok(game.imageUtils)
                game.wait(2.0)
            }
        } else {
            racing.raceRepeatWarningCheck = true
            MessageLog.i(TAG, "[RACE] Consecutive race warning! Aborting racing...")
            racing.clearRacingRequirementFlags()
            dialog.close(game.imageUtils)
        }

        game.wait(0.5)
        return DialogHandlerResult.Handled(dialog)
    }

    /**
     * Handles the Try Again dialog using a hook method for the retry decision.
     *
     * The mandatory-race-failure path (disableRaceRetries == true) is handled here as shared logic.
     * The non-mandatory retry decision is delegated to [shouldRetryRace].
     *
     * @param dialog The Try Again dialog.
     * @param args Additional arguments from dialog handling.
     * @return The result of the dialog handling operation.
     */
    /** Scenario hook for custom Try Again behavior (e.g., non-fatal scenario races). Return null to use shared handling. */
    open fun handleScenarioTryAgain(dialog: DialogInterface, args: Map<String, Any>): DialogHandlerResult? = null

    private fun handleTryAgainDialog(dialog: DialogInterface, args: Map<String, Any>): DialogHandlerResult {
        racing.restoreActiveRaceAttemptIfPresent(preserveOnNextStandalone = false)
        return dispatchTryAgainDialog(
            hasActiveRaceContext = racing.hasActiveRaceContext,
            runningGoalRace = racing.bRunningGoalRace,
            onUncovered = {
                when (decideUncoveredTryAgainAction(racing.disableRaceRetries, racing.enableCompleteCareerOnFailure)) {
                    UncoveredTryAgainAction.STOP_KEEPING_DIALOG_OPEN -> {
                        val reason = "Stopping the bot on an open Try Again dialog with race retries disabled (leaving the dialog open)."
                        MessageLog.i(TAG, "[RACE] $reason")
                        game.notificationMessage = reason
                        throw CampaignBreakpointException(reason)
                    }
                    UncoveredTryAgainAction.CANCEL_DIALOG -> {
                        MessageLog.i(
                            TAG,
                            "[RACE] Open Try Again dialog has no active race record from this run; failing closed with Cancel (no Alarm Clock or Carat spend).",
                        )
                        dialog.close(game.imageUtils)
                        game.wait(0.5)
                        DialogHandlerResult.Handled(dialog)
                    }
                }
            },
            onCovered = {
                dispatchTryAgainWithScenarioHook(handleScenarioTryAgain(dialog, args)) {
                    handleStandardTryAgainDialog(dialog, args)
                }
            },
        )
    }

    private fun handleStandardTryAgainDialog(dialog: DialogInterface, args: Map<String, Any>): DialogHandlerResult {
        // All branches need a slight delay to allow the dialog to close since the runRaceWithRetries() loop handles dialogs at the start of each iteration.
        // Can cause problem where we handle one branch then immediately handle dialogs again and handle a second branch for the same dialog instance.
        // A dialog the bot opened from the results screen is an ordinary retry: closing it fails no goal.
        val ownDialog = racing.openedTryAgainItself
        val runningGoalRace = racing.bRunningGoalRace && !ownDialog
        val ordinaryRefusal = if (ownDialog) racing.ordinaryRetryRefusal() else null
        if (racing.disableRaceRetries) {
            val freeRetryShown = racing.enableFreeRaceRetry && IconOneFreePerDayTooltip.check(game.imageUtils)
            when (
                decideDisabledRetriesTryAgainAction(
                    enableFreeRaceRetry = racing.enableFreeRaceRetry,
                    freeRetryShown = freeRetryShown,
                    runningGoalRace = runningGoalRace,
                    enableCompleteCareerOnFailure = racing.enableCompleteCareerOnFailure,
                    alarmClockPolicySkipped = racing.bAlarmClockPolicySkippedThisRace,
                    raceRetriesRemaining = if (ordinaryRefusal != null) 0 else racing.raceRetries,
                )
            ) {
                DisabledRetriesTryAgainAction.USE_FREE_RETRY -> {
                    MessageLog.i(TAG, "[RACE] Failed race with retries disabled. Using daily free race retry...")
                    executeDisabledFreeRetry(
                        getRaceRetries = { racing.raceRetries },
                        setRaceRetries = { racing.raceRetries = it },
                        getRetriesThisRace = { racing.retriesThisRace },
                        setRetriesThisRace = { racing.retriesThisRace = it },
                        tapFreeRetryOk = { dialog.ok(game.imageUtils) },
                        waitAfterTap = { game.wait(0.5) },
                        isTryAgainStillOpen = { DialogUtils.getDialog(game.imageUtils)?.name == "try_again" },
                        persistProgress = { racing.persistActiveRaceAttemptProgress() },
                    )
                    return DialogHandlerResult.Handled(dialog)
                }
                DisabledRetriesTryAgainAction.CANCEL_ORDINARY_RACE -> {
                    MessageLog.i(TAG, "[RACE] Lost a non-goal race with retries disabled; closing Try Again without aborting the career.")
                    dialog.close(game.imageUtils)
                    game.wait(0.5)
                    return DialogHandlerResult.Handled(dialog)
                }
                DisabledRetriesTryAgainAction.COMPLETE_CAREER_ON_FAILURE -> {
                    MessageLog.i(TAG, "[RACE] Failed a mandatory race and no retries remaining. Completing career...")
                    if (Racing.declinedRetryFailsGoal(runningGoalRace, date.bIsFinaleSeason || racing.bRunningFinaleRace)) {
                        markCareerForceEnded("MANDATORY_RACE_LOST")
                    }
                    // Manually set retries to -1 to break the race retry loop.
                    racing.raceRetries = -1
                    racing.retryBudget.save()
                    dialog.close(game.imageUtils)
                    game.wait(0.5)
                    return DialogHandlerResult.Handled(dialog)
                }
                DisabledRetriesTryAgainAction.STOP_AT_DIALOG -> {
                    val reason = "Stopping the bot due to failing a mandatory race."
                    MessageLog.v(TAG, "\n[END] $reason")
                    MessageLog.v(TAG, "********************")
                    game.notificationMessage = reason
                    if (DiscordUtils.enableDiscordNotifications) {
                        DiscordUtils.queue.add("```diff\n- ${MessageLog.getSystemTimeString()} $reason\n```")
                    }
                    throw CampaignBreakpointException(reason)
                }
            }
        }

        // The game offers Try Again by itself on a goal race only when the goal failed.
        val lostGoalRace = runningGoalRace
        if (shouldRetryRace(dialog, args, lostGoalRace)) {
            // Retry was initiated by the hook.
        } else {
            val policy = SettingsHelper.getStringSetting("racing", "alarmClockPolicy", "Never")
            val raceLimit = Racing.raceRetryLimit(lostGoalRace, racing.retriesThisRace, racing.raceRetries, racing.maxRetriesPerRace)
            MessageLog.i(
                TAG,
                ordinaryRefusal?.let { "[RACE] Not retrying the failed race: $it. Closing the Try Again dialog." }
                    ?: Racing.raceRetryDeclinedText(racing.bAlarmClockPolicySkippedThisRace, racing.retriesThisRace, raceLimit, racing.raceRetries, policy),
            )
            if (Racing.declinedRetryFailsGoal(runningGoalRace, date.bIsFinaleSeason || racing.bRunningFinaleRace)) markCareerForceEnded("MANDATORY_RACE_LOST")
            dialog.close(game.imageUtils)
        }

        game.wait(0.5)
        return DialogHandlerResult.Handled(dialog)
    }

    /**
     * Executes logic after the parallel turn-start updates (stat, mood, energy, etc.) have completed.
     */
    open fun onAfterTurnStartUpdates() {
        return
    }

    /**
     * Executes logic after all updates and global checks have completed, but before decision-making.
     */
    open fun onMainScreenEntry() {
        return
    }

    /** Null when the scenario carries no persistent decision state; subclasses build it from their own fields. */
    open fun scenarioStateSnapshot(): ScenarioState? {
        return null
    }

    /**
     * Determines whether item-based mood recovery should override the default mood recovery logic.
     *
     * Called when mood is below Good and the firstTrainingCheck guard has passed.
     * Subclasses can override this to make item-aware mood recovery decisions.
     *
     * @param sourceBitmap Current screen bitmap.
     * @return True to proceed with rest/recreation recovery, false to skip recovery (items will handle it),
     *         or null to fall through to the default Campaign behavior.
     */
    open fun shouldRecoverMoodFromItems(sourceBitmap: Bitmap): Boolean? {
        return null
    }

    /**
     * Determines if mood recovery should be attempted.
     *
     * @param sourceBitmap Current screen bitmap.
     * @return True if mood recovery is needed and possible, false otherwise.
     */
    open fun shouldRecoverMood(sourceBitmap: Bitmap): Boolean {
        // Guard: During the first training check, skip mood recovery for Normal mood to allow training analysis first.
        if (training.firstTrainingCheck && trainee.mood == Mood.NORMAL && !ButtonRestAndRecreation.check(game.imageUtils, sourceBitmap = sourceBitmap)) {
            MessageLog.i(
                TAG,
                "[MOOD] Current mood is Normal. Not recovering mood due to firstTrainingCheck flag being active. Will need to complete a training first before being allowed to recover mood.",
            )
            return false
        }

        // Allow subclasses to make item-aware mood recovery decisions. Only below the floor: recovery targets the floor, so at the floor it would do
        // nothing and leave the turn unspent.
        if (trainee.mood <= Mood.NORMAL && trainee.mood < moodFloor) {
            val itemDecision = shouldRecoverMoodFromItems(sourceBitmap)
            if (itemDecision != null) {
                return itemDecision
            }
        }

        return (trainee.mood < moodFloor)
    }

    /**
     * Performs mood recovery for the trainee.
     *
     * @param sourceBitmap Current screen bitmap.
     * @param targetMood The mood level to recover to. Defaults to GOOD.
     * @return True if mood was successfully recovered, false otherwise.
     */
    open fun performMoodRecovery(sourceBitmap: Bitmap, targetMood: Mood = Mood.GOOD): Boolean {
        return recoverMood(sourceBitmap, targetMood = targetMood)
    }

    protected open fun shouldForcePreSummerPrep(): Boolean = mustRestBeforeSummer

    /** Informational only. Subclasses may extend it (e.g. Trackblazer's mixed turf/dirt schedule) but should call super() first. */
    protected open fun runDeckValidation() {
        val distance = trainee.trackDistance
        val style = trainee.runningStyle
        val distAptitude = trainee.trackDistanceAptitudes[distance] ?: Aptitude.G
        val styleAptitude = trainee.runningStyleAptitudes[style] ?: Aptitude.G

        val distOk = distAptitude >= deckValidationMinAptitude
        val styleOk = styleAptitude >= deckValidationMinAptitude

        if (distOk && styleOk) {
            MessageLog.i(
                TAG,
                "[DECK_VALIDATION] Deck OK — preferred distance ${distance.name} aptitude=$distAptitude, " +
                    "preferred style ${style.name} aptitude=$styleAptitude, floor=$deckValidationMinAptitude.",
            )
        } else {
            val shortfalls =
                buildList {
                    if (!distOk) add("distance ${distance.name}=$distAptitude (need $deckValidationMinAptitude+)")
                    if (!styleOk) add("style ${style.name}=$styleAptitude (need $deckValidationMinAptitude+)")
                }.joinToString(", ")

            MessageLog.w(
                TAG,
                "[DECK_VALIDATION] [WARN] Deck below aptitude floor: $shortfalls. The bot will continue, " +
                    "but expect lower race-finishing positions and reduced fan/skill-point gains. " +
                    "Consider rebuilding the deck with stronger support cards for this distance/style, " +
                    "or pick a scenario that better matches the trainee's signature aptitudes.",
            )
        }

        // Prediction visibility, not aptitude, gates the race finder (the game computes prediction stars from stats AND aptitudes): a trainee with no
        // strong distance aptitude draws single-star predictions across its early pool, so the fan checkpoint can still be missed. Runs for every trainee.
        val bestDistAptitude = trainee.trackDistanceAptitudes.values.maxOrNull() ?: Aptitude.G
        if (bestDistAptitude < Aptitude.B) {
            MessageLog.w(
                TAG,
                "[DECK_VALIDATION] [WARN] Prediction-visibility risk: best distance aptitude is " +
                    "$bestDistAptitude (below B). Expect mostly single-star race predictions early on. " +
                    "The bot will still enter the best available race when a fan goal deadline is near, " +
                    "but placements and fan gains will be poor and the checkpoint may still be missed. " +
                    "Consider stronger support cards or 7+ pink aptitude sparks before relying on this deck.",
            )
        }
    }

    /** The only trainee check on the resume path (a resume after process death skips Trainee Select). Names are compared de-outfitted because the
     * in-career name has no "[Outfit]" prefix; outfit-level discrimination is impossible there. Conservative because a STOP halts the whole
     * unattended queue: a match passes; a confident match to a different roster trainee resyncs the rotation onto her entry (stop only if the
     * snapshot is missing or the character holds several slots, where a wrong guess would apply the wrong preset); an unreadable or off-roster
     * name warns and continues. */
    private fun verifyRotationTrainee() {
        // A single run never applies a rotation slot, so the rotation's last trainee is not its target.
        if (!SettingsHelper.getBooleanSetting("runQueue", "enableRunQueue", true) || !SettingsHelper.getBooleanSetting("runQueue", "enableTraineeRotation", false)) return

        val inCareer = trainee.name.trim()
        if (inCareer.isEmpty() || inCareer.equals("null", ignoreCase = true)) {
            MessageLog.w(TAG, "[ROTATION] Trainee verify skipped: in-career name unreadable. Continuing without the match check.")
            return
        }

        val target = SettingsHelper.getStringSetting("queueState", "currentTrainee", "").trim()
        if (target.isEmpty()) return // No rotation target recorded for this career; nothing to check against.

        // De-outfit, and also score the full form in case a screen includes the outfit.
        fun matchScore(candidate: String): Double =
            maxOf(
                TraineeNameMatcher.score(inCareer, candidate),
                TraineeNameMatcher.score(inCareer, deOutfit(candidate)),
            )

        val targetScore = matchScore(target)
        if (targetScore >= rotationVerifyMatchThreshold) {
            MessageLog.i(TAG, "[ROTATION] Trainee verify OK: career '$inCareer' matches the loaded preset for '$target' (score=${"%.2f".format(targetScore)}).")
            // Identity and config can diverge (a resume that re-applied the wrong slot); the fingerprint comparison catches what the name check cannot.
            warnOnTraineeConfigDrift(rotationCheckSlot(target, StartModule.liveRotationSlot()), "career-start check")
            return
        }

        // Act only on a CONFIDENT match to a different roster trainee; a noisy or off-roster read warns instead of halting.
        var best: String? = null
        var bestScore = 0.0
        var bestIndex = -1
        val rotationNames = StartModule.loadRotationConfig().inGameNames
        for ((i, candidate) in rotationNames.withIndex()) {
            val s = matchScore(candidate)
            if (s > bestScore) {
                bestScore = s
                best = candidate
                bestIndex = i
            }
        }

        val matched = best
        if (matched != null && bestScore >= rotationVerifyMatchThreshold && deOutfit(matched) != deOutfit(target)) {
            // An externally interrupted queue restarted from entry 0 while the game resumed the old career: resync onto her entry. Refused when the
            // character holds several rotation slots (the bare in-career name cannot tell outfits apart).
            val duplicateSlots = rotationNames.count { deOutfit(it) == deOutfit(matched) }
            if (duplicateSlots == 1 && StartModule.resyncRotationOntoCareer(game.myContext, bestIndex)) {
                // Without this the career keeps the wrong preset's construction-cached stat priorities and event overrides.
                reloadTraineeConfig()
                MessageLog.w(
                    TAG,
                    "[ROTATION] Resynced onto interrupted career: this career is '$inCareer' (rotation entry #${bestIndex + 1} '$matched', " +
                        "score=${"%.2f".format(bestScore)}) but the queue had loaded the preset for '$target'. Applied the snapshot for " +
                        "'$matched', fast-forwarded the rotation cursor, and rebuilt the training config so the career now runs on her preset.",
                )
                val targets = trainee.getStatTargetsByDistance().entries.joinToString(", ") { "${it.key}=${it.value}" }
                MessageLog.i(
                    TAG,
                    "[CONFIG_DRIFT] trainee settings reloaded: distance=${trainee.trackDistance} targets=[$targets] " +
                        "mustRestBeforeSummer=$mustRestBeforeSummer moodFloor=$moodFloor skillPointCheck=$skillPointsRequired " +
                        "objective=${skillSpendObjective.token()}",
                )
                warnOnTraineeConfigDrift(rotationCheckSlot(matched, bestIndex), "post-resync verification")
                return
            }
            if (duplicateSlots > 1) {
                MessageLog.e(
                    TAG,
                    "[ROTATION] Resync refused: '${deOutfit(matched)}' occupies $duplicateSlots rotation slots and the in-career name " +
                        "cannot tell their outfits apart, so the queue cannot know which entry this career belongs to.",
                )
            }
            MessageLog.e(
                TAG,
                "[ROTATION] Trainee MISMATCH: this career is '$inCareer' (best roster match '$matched', score=${"%.2f".format(bestScore)}) " +
                    "but the queue loaded the preset for '$target', and the rotation could not be resynced onto '$matched' " +
                    "(missing snapshot, different scenario, or duplicate rotation slots). " +
                    "Stopping the queue rather than play a career under the wrong trainee's settings — restart the queue from the game's home screen.",
            )
            StartModule.queueStopKey = "TRAINEE_MISMATCH"
            StartModule.queueStopReason =
                "Stopped on trainee mismatch - career was '$inCareer' but the queue loaded the preset for '$target' and the resync onto '$matched' failed. Restart from the home screen."
            StartModule.queueStopRequested = true
            return
        }

        // A trainee outside the rotation reads as a real name, not noise: a leftover career of hers would otherwise finish under this slot's preset.
        confidentOtherTrainee(inCareer, target, VeteranIdentityNames.CHARACTERS, rotationVerifyMatchThreshold)?.let { other ->
            val reason = "Stopped on trainee mismatch - career was '$other' but the queue loaded the preset for '$target'. The career is kept in the game."
            MessageLog.e(TAG, "[ROTATION] Trainee MISMATCH: this career is '$inCareer' (read as '$other', not in the rotation) but the queue loaded the preset for '$target'.")
            StartModule.queueStopKey = "TRAINEE_MISMATCH"
            StartModule.queueStopReason = reason
            StartModule.queueStopRequested = true
            throw InterruptedException(reason)
        }

        MessageLog.w(
            TAG,
            "[ROTATION] Trainee verify inconclusive: career '$inCareer' vs loaded target '$target' scored ${"%.2f".format(targetScore)} " +
                "(best roster match ${"%.2f".format(bestScore)}). Likely an OCR misread of the name — continuing without stopping.",
        )
    }

    private fun deOutfit(name: String): String = deOutfitTraineeName(name)

    /**
     * Checks if the bot is currently at the Main screen or the screen with available options.
     *
     * This also ensures that the Main screen does not contain the option to select a race.
     *
     * @return True if the bot is at the Main screen, false otherwise.
     */
    open fun checkMainScreen(): Boolean {
        return checkMainScreen(game.imageUtils.getSourceBitmap())
    }

    protected fun checkMainScreen(sourceBitmap: Bitmap): Boolean =
        !DialogUtils.check(game.imageUtils, sourceBitmap = sourceBitmap) &&
            ButtonHomeFullStats.check(game.imageUtils, sourceBitmap = sourceBitmap) &&
            IconTazuna.check(game.imageUtils, sourceBitmap = sourceBitmap) &&
            ButtonTraining.check(game.imageUtils, sourceBitmap = sourceBitmap)

    /** Observation only: a goal ribbon or a successful Back tap is not proof of Race Prep on this frame. */
    protected fun checkMandatoryRacePrepScreen(sourceBitmap: Bitmap): Boolean =
        IconRaceDayRibbon.check(game.imageUtils, sourceBitmap = sourceBitmap) &&
            !DialogUtils.check(game.imageUtils, sourceBitmap = sourceBitmap)

    /**
     * Checks if the bot is currently at the Training Event screen with an active event.
     *
     * @return True if the bot is at the Training Event screen, false otherwise.
     */
    open fun checkTrainingEventScreen(): Boolean {
        MessageLog.i(TAG, "\n[INFO] Checking if the bot is sitting on the Training Event screen.")
        return if (IconTrainingEventHorseshoe.check(game.imageUtils)) {
            MessageLog.v(TAG, "[INFO] Bot is at the Training Event screen.")
            true
        } else {
            MessageLog.i(TAG, "[INFO] Bot is not at the Training Event screen.")
            false
        }
    }

    /**
     * Checks if the bot is currently at the preparation screen for a mandatory race.
     *
     * @return True if the bot is at the Race Preparation screen for a mandatory race, false otherwise.
     */
    open fun checkMandatoryRacePrepScreen(): Boolean {
        mandatoryRacePrepAbortGuard.syncRestartAttempts(gameRestartAttemptsThisEpisode)
        if (mandatoryRacePrepAbortGuard.isExhausted()) {
            MessageLog.w(TAG, "[WARN] checkMandatoryRacePrepScreen:: Skipping mandatory race prep re-entry after repeated aborts so unknown-screen recovery can escalate.")
            return false
        }
        MessageLog.i(TAG, "\n[INFO] Checking if the bot is sitting on the Race Preparation screen for a mandatory race.")
        val sourceBitmap = game.imageUtils.getSourceBitmap()
        return if (IconRaceDayRibbon.check(game.imageUtils, sourceBitmap = sourceBitmap)) {
            MessageLog.v(TAG, "[INFO] Bot is at the preparation screen with a mandatory race ready to be completed.")
            if (game.scenario == "Unity Cup") game.wait(1.0)
            true
        } else if (game.scenario != "Unity Cup" &&
            !bCareerScenarioConfirmed &&
            !game.careerScenarioPicked &&
            (
                ButtonUnityCupRace.check(game.imageUtils, sourceBitmap = sourceBitmap, confidence = scenarioButtonConfidence(game.imageUtils.confidence)) ||
                    ButtonUnityCupRaceFinal.check(game.imageUtils, sourceBitmap = sourceBitmap, confidence = scenarioButtonConfidence(game.imageUtils.confidence))
            )
        ) {
            // Checked ahead of IconGoalRibbon (which also appears on career screens with active goals) so a non-Unity-Cup run
            // that passed an earlier turn with no scenario button still catches Unity Cup showdown or finals days.
            checkRaceDayCareerScenario()
            false
        } else if (IconGoalRibbon.check(game.imageUtils, sourceBitmap = sourceBitmap)) {
            // Most likely the user started the bot here so a delay will need to be placed to allow the start banner of the Service to disappear.
            game.wait(2.0)
            // The goal ribbon also shows on Main and behind blocking popups (e.g. the "Umamusume Class" popup), so it does not prove Race Selection:
            // require a Back button that is actually clicked, else return false so process() falls through to real recovery instead of looping on a no-op tap.
            if (ButtonBack.click(game.imageUtils)) {
                MessageLog.v(TAG, "[INFO] Bot is at the Race Selection screen with a mandatory race needing to be selected.")
                game.wait(1.0)
                true
            } else {
                MessageLog.w(TAG, "[WARN] checkMandatoryRacePrepScreen:: Goal ribbon detected but no Back button is present — not the Race Selection screen. Deferring to misc recovery.")
                false
            }
        } else if (game.scenario == "Unity Cup" &&
            (ButtonUnityCupRace.check(game.imageUtils, sourceBitmap = sourceBitmap) || ButtonUnityCupRaceFinal.check(game.imageUtils, sourceBitmap = sourceBitmap))
        ) {
            MessageLog.v(TAG, "[INFO] Bot is awaiting opponent selection for a Unity Cup race.")
            true
        } else {
            MessageLog.i(TAG, "[INFO] Bot is not at the Race Preparation screen for a mandatory race.")
            false
        }
    }

    /**
     * Checks if the bot is currently at the Racing screen.
     *
     * @return True if the bot is at the Racing screen, false otherwise.
     */
    open fun checkRacingScreen(): Boolean {
        standaloneRaceAbortGuard.syncRestartAttempts(gameRestartAttemptsThisEpisode)
        if (standaloneRaceAbortGuard.isExhausted()) {
            MessageLog.w(TAG, "[WARN] checkRacingScreen:: Skipping standalone race re-entry after repeated aborts so unknown-screen recovery can escalate.")
            return false
        }
        MessageLog.i(TAG, "\n[INFO] Checking if the bot is sitting on the Racing screen.")
        return if (ButtonChangeRunningStyle.check(game.imageUtils) || ButtonViewResults.check(game.imageUtils)) {
            MessageLog.v(TAG, "[INFO] Bot is at the Racing screen waiting to be skipped or done manually.")
            true
        } else if (ButtonRace.check(game.imageUtils) || ButtonRaceExclamation.check(game.imageUtils)) {
            // The lineup screen (entrants + green "Race!" button) has no ButtonChangeRunningStyle and no other check matches it; a Continue-Career resume
            // lands here. Checked after the strategy screen so the normal prep flow is unaffected.
            MessageLog.v(TAG, "[INFO] Bot is at the race lineup screen (Race! button present); entering the race.")
            true
        } else {
            MessageLog.i(TAG, "[INFO] Bot is not at the Racing screen.")
            false
        }
    }

    /**
     * Checks if the bot is currently at the Ending screen detailing overall results.
     *
     * @return True if the bot is at the Ending screen, false otherwise.
     */
    open fun checkEndScreen(): Boolean {
        MessageLog.i(TAG, "\n[INFO] Checking if the bot is sitting on the End screen.")
        return if (ButtonCompleteCareer.check(game.imageUtils)) {
            MessageLog.v(TAG, "[INFO] Bot is at the End screen.")
            true
        } else {
            MessageLog.i(TAG, "[INFO] Bot is not at the End screen and can keep going.")
            false
        }
    }

    /** Covers starting the bot directly on that screen, where [checkEndScreen] cannot match because Complete Career is not reliably visible
     * inside the list. */
    private fun checkCareerEndSkillListScreen(): Boolean {
        if (!(skillPlan.skillPlans["careerComplete"]?.bIsEnabled ?: false)) return false
        return careerEndScreenChecker.checkCareerCompleteSkillListScreen()
    }

    /**
     * Checks if the bot should stop before the finals on turn 72.
     *
     * @return True if the bot should stop, false otherwise.
     */
    open fun checkFinalsStop(dateReadFresh: Boolean = date.lastUpdateSucceeded): Boolean {
        if (!enableStopBeforeFinals) {
            Log.d(TAG, "\n[DEBUG] checkFinalsStop:: Flag is false so skipping Finals check.")
            return false
        } else if (!date.dayObserved || !dateReadFresh) {
            Log.d(TAG, "\n[DEBUG] checkFinalsStop:: Date not freshly read for this turn; skipping Finals check.")
            return false
        }

        // Track initial turn number on first fresh observed turn so resuming on turn 72+ continues instead of re-stopping.
        val priorInitialTurn = stopBeforeFinalsInitialTurnNumber
        val observedPriorTurns = inexactPreDebutStopBacktracker.priorObservedTurns()
        stopBeforeFinalsInitialTurnNumber =
            seedStopInitialTurn(
                stopBeforeFinalsInitialTurnNumber,
                date.day,
                date.dayObserved && dateReadFresh,
                observedPriorTurns,
                dayExact = date.lastUpdateDayExact,
                maxInexactFinaleDay = if (GrandmastersScenario.matches(game.scenario)) 78 else 75,
            )
        if (priorInitialTurn == -1 && stopBeforeFinalsInitialTurnNumber != -1 && stopBeforeFinalsInitialTurnNumber < date.day) {
            MessageLog.i(
                TAG,
                "[FINALS] Stop Before Finals inferred initial turn <= $stopBeforeFinalsInitialTurnNumber from $observedPriorTurns prior turn(s) observed before Turn ${date.day}.",
            )
        }

        if (date.day > 72 && stopBeforeFinalsInitialTurnNumber >= 72) {
            // If resumed on or past turn 72, skip the check to prevent re-checking on Finale turns.
            Log.d(TAG, "\n[DEBUG] checkFinalsStop:: Turn is greater than 72 and run started on turn $stopBeforeFinalsInitialTurnNumber so skipping Finals check.")
            return false
        }

        MessageLog.i(TAG, "\n[FINALS] Checking if bot should stop before the finals.")

        // Stop on turn 72 (or on the next freshly read Finale turn if turn-72 race-day reads failed) only when the run progressed from before turn 72.
        if (shouldStopBeforeFinals(date.day, stopBeforeFinalsInitialTurnNumber, dateReadFresh)) {
            val stopMessage = finalsStopNotificationMessage(date.day, exactTurnKnown = date.lastUpdateDayExact)
            val turnLabel = if (date.lastUpdateDayExact) "turn ${date.day}" else "the finals (exact turn unreadable)"
            MessageLog.v(TAG, "\n[END] Detected $turnLabel. $stopMessage")
            game.notificationMessage = stopMessage
            return true
        }

        return false
    }

    /** True when an inexact pre-debut day is a fresh career tracked from Turn 1 rather than an unanchored fallback. */
    protected open fun isInexactPreDebutTurnReliableForStop(): Boolean = false

    /**
     * Checks if the bot should stop at any of the user-specified dates.
     *
     * @return True if the bot should stop, false otherwise.
     */
    open fun checkStopAtDate(dateReadFresh: Boolean = date.lastUpdateSucceeded): Boolean {
        if (!enableStopAtDate) {
            Log.d(TAG, "\n[DEBUG] checkStopAtDate:: Flag is false so skipping Stop at Date check.")
            return false
        } else if (!date.dayObserved || !dateReadFresh) {
            Log.d(TAG, "\n[DEBUG] checkStopAtDate:: Date not freshly read for this turn; skipping Stop at Date check.")
            return false
        } else if (shouldDeferStopAtDateForInexactPreDebut(date.day, date.lastUpdateDayExact, isInexactPreDebutTurnReliableForStop())) {
            if (stopAtDateInitialTurnNumber == -1) {
                inexactPreDebutStopBacktracker.noteInexactPreDebutObserved()
            }
            Log.d(TAG, "\n[DEBUG] checkStopAtDate:: Pre-Debut date is inexact; waiting for an exact date read before Stop at Date.")
            return false
        }

        MessageLog.i(TAG, "\n[DATE] Checking if bot should stop at any specified date. Current date: $date.")

        // Track initial turn number on first fresh observed turn to avoid stopping immediately if bot starts on or after the target date.
        val priorInitialTurn = stopAtDateInitialTurnNumber
        val observedPreDebutTurns = inexactPreDebutStopBacktracker.priorObservedTurns()
        val sawInexactPreDebut = inexactPreDebutStopBacktracker.sawInexactPreDebut
        stopAtDateInitialTurnNumber =
            seedStopInitialTurn(
                stopAtDateInitialTurnNumber,
                date.day,
                date.dayObserved && dateReadFresh,
                observedPreDebutTurns,
                dayExact = date.lastUpdateDayExact,
                maxInexactFinaleDay = if (GrandmastersScenario.matches(game.scenario)) 78 else 75,
            )
        val inferredFromPreDebut =
            priorInitialTurn == -1 &&
                stopAtDateInitialTurnNumber != -1 &&
                stopAtDateInitialTurnNumber < date.day
        if (priorInitialTurn == -1 && stopAtDateInitialTurnNumber != -1) {
            inexactPreDebutStopBacktracker.reset()
        }
        if (inferredFromPreDebut) {
            val turnKind = if (sawInexactPreDebut) "resumed pre-debut" else "prior unreadable-date"
            MessageLog.i(
                TAG,
                "[DATE] Stop at Date inferred initial turn <= $stopAtDateInitialTurnNumber from $observedPreDebutTurns $turnKind turn(s) observed before Turn ${date.day}.",
            )
        }

        val triggered =
            findEarliestTriggeredStopAtDate(
                stopAtDates = stopAtDates,
                currentDay = date.day,
                initialTurn = stopAtDateInitialTurnNumber,
                dateReadFresh = dateReadFresh,
                inferredFromPreDebut = inferredFromPreDebut,
                onInvalidFormat = { MessageLog.e(TAG, "[ERROR] checkStopAtDate:: Invalid Stop at Date format for '$it'. Expected 'YEAR MONTH PHASE'") },
                onInvalidComponents = { MessageLog.e(TAG, "[ERROR] checkStopAtDate:: Invalid Stop at Date components for '$it'.") },
                onContinuedPastInferred = { (stopAtDate, targetDay) ->
                    MessageLog.i(
                        TAG,
                        "[DATE] Continuing past Stop at Date '$stopAtDate' (Turn $targetDay): inferred resume turn <= $stopAtDateInitialTurnNumber from $observedPreDebutTurns pre-debut turn(s) before Turn ${date.day} is not provably before the target.",
                    )
                },
            )
        if (triggered != null) {
            val (stopAtDate, targetDay) = triggered
            val stopMessage = stopAtDateNotificationMessage(stopAtDate, targetDay, date.day, exactTurnKnown = date.lastUpdateDayExact)
            val actualTurnLabel =
                when {
                    date.lastUpdateDayExact -> "Turn ${date.day}"
                    date.day >= 73 -> "the finals (exact turn unreadable)"
                    else -> "Pre-Debut (exact turn unreadable)"
                }
            MessageLog.v(TAG, "\n[END] Reached target date: $stopAtDate (target Turn $targetDay, stopped on $actualTurnLabel). $stopMessage")
            game.notificationMessage = stopMessage
            return true
        }

        return false
    }

    // A negative status that persists while the Infirmary reads disabled is a button-state misread or an incurable condition (e.g. Super Creek's
    // story-locked "Under the Weather"). One forced click per episode settles the misread; the loud log captures the rest.
    private var turnsWithPersistentNegativeStatus = 0
    private var bForcedInfirmaryAttempted = false

    /** Whether the last [checkInjury] tap opened and accepted the Infirmary confirmation, which is what uses the turn; a tap on a disabled pill opens none. */
    protected var bInfirmaryVisitUsedTurn = false

    /** Whether the last [executeAction] TRAIN call actually advanced the turn (from [Training.handleTrainingWithOutcome]). */
    protected var bLastTrainingTurnAdvanced = false

    /** Whether the last [executeAction] call (of any action kind) actually advanced the game turn. */
    protected var bLastActionTurnAdvanced = false

    /**
     * Infirmary buttons for the active scenario's career screen, first match wins. Grand Concert draws a smaller pill that only its own template finds,
     * while its summer camp shows the standard-size one, so the stock template stays as the fallback. Resolved per access because the scenario is live game state.
     */
    private val infirmaryButtons: List<ButtonInterface>
        get() =
            when {
                GrandConcertScenario.matches(game.scenario) -> listOf(ButtonInfirmaryGrandConcert, ButtonInfirmary)
                GrandmastersScenario.matches(game.scenario) -> listOf(ButtonInfirmaryGrandmasters, ButtonInfirmary)
                else -> listOf(ButtonInfirmary)
            }

    private val recreationButtons: List<ButtonInterface>
        get() = recreationButtonsForScenario(game.scenario)

    /**
     * Checks if the trainee has an injury and attempts to heal it.
     *
     * @param sourceBitmap Optional pre-captured bitmap to analyze.
     * @return True if an injury was detected and healing was attempted, false otherwise.
     */
    open fun checkInjury(sourceBitmap: Bitmap? = null): Boolean {
        MessageLog.i(TAG, "\n[INJURY] Checking if there is an injury that needs healing on $date.")
        bInfirmaryVisitUsedTurn = false
        val sourceBitmap = sourceBitmap ?: game.imageUtils.getSourceBitmap()

        val found = infirmaryButtons.firstNotNullOfOrNull { button -> button.checkDisabled(game.imageUtils, sourceBitmap)?.let { button to it } }
        val infirmary = found?.first ?: ButtonInfirmary
        return when (found?.second) {
            true -> {
                val statuses = trainee.currentNegativeStatuses
                if (statuses.isEmpty()) {
                    turnsWithPersistentNegativeStatus = 0
                    bForcedInfirmaryAttempted = false
                    MessageLog.i(TAG, "[INJURY] No injury detected.")
                    false
                } else {
                    turnsWithPersistentNegativeStatus++
                    if (turnsWithPersistentNegativeStatus >= 2 && !bForcedInfirmaryAttempted) {
                        bForcedInfirmaryAttempted = true
                        MessageLog.w(
                            TAG,
                            "[INJURY] Infirmary button reads disabled but negative status (${statuses.joinToString(", ")}) has persisted for " +
                                "$turnsWithPersistentNegativeStatus turns. Forcing one infirmary attempt in case the disabled read is wrong.",
                        )
                        StatusBoard.action("infirmary", null)
                        if (infirmary.click(game.imageUtils)) {
                            game.wait(game.dialogWaitDelay)
                            bInfirmaryVisitUsedTurn = ButtonOk.click(game.imageUtils, region = game.imageUtils.regionMiddle)
                            game.wait(game.dialogWaitDelay)
                            MessageLog.i(TAG, "[INJURY] Forced infirmary attempt clicked through. If the status persists next turn, the infirmary cannot cure it.")
                            true
                        } else {
                            MessageLog.i(
                                TAG,
                                "[INJURY] Forced infirmary attempt found no clickable button - the disabled read was genuine and the current status is not infirmary-curable. Continuing without healing.",
                            )
                            false
                        }
                    } else {
                        MessageLog.i(
                            TAG,
                            "[INJURY] No injury detected (Infirmary disabled; negative status \"${statuses.joinToString(", ")}\" present, turn $turnsWithPersistentNegativeStatus of episode).",
                        )
                        false
                    }
                }
            }

            false -> {
                // Grand Concert's turn-start "Concert in N turns" banner washes the screen white, which lifts a disabled pill to the template's luminance.
                // Confirm on fresh captures before tapping; the phone captures saw the banner gone 5.4 s after a washed frame.
                val confirmed =
                    (1..2).all {
                        game.wait(3.0)
                        infirmaryReadsEnabled(infirmary.checkDisabled(game.imageUtils))
                    }
                if (!confirmed) {
                    MessageLog.i(TAG, "[INJURY] The Infirmary read enabled on one frame but not on a fresh capture (a turn-start banner or a transition). Not tapping it.")
                    return false
                }
                MessageLog.v(TAG, "[INJURY] Injury detected. Attempting to heal...")
                StatusBoard.action("infirmary", null)
                if (infirmary.click(game.imageUtils)) {
                    game.wait(game.dialogWaitDelay)
                    bInfirmaryVisitUsedTurn = ButtonOk.click(game.imageUtils, region = game.imageUtils.regionMiddle)
                    game.wait(game.dialogWaitDelay)

                    // The click already fired the heal server-side; the event-header match is only a best-effort visual confirmation, so a miss (template drift,
                    // "Connecting" overlay) must not make the bot believe injuries persist.
                    if (IconInfirmaryEventHeader.check(game.imageUtils)) {
                        MessageLog.v(TAG, "[INJURY] Injury detected and attempted to heal.")
                    } else {
                        MessageLog.v(TAG, "[INJURY] Injury detected and no follow-up Infirmary event appeared.")
                    }
                    true
                } else {
                    MessageLog.w(TAG, "[WARN] checkInjury:: Injury detected but failed to click Infirmary button.")
                    false
                }
            }

            null -> {
                MessageLog.w(TAG, "[WARN] checkInjury:: Failed to detect the Infirmary button.")
                false
            }
        }
    }

    /**
     * Returns whether the trainee is currently in the finale season.
     *
     * @return True if in the finale season, false otherwise.
     */
    open fun checkFinals(): Boolean {
        return date.bIsFinaleSeason
    }

    /**
     * Whether to skip the Infirmary injury check during the Finale season. Most scenarios have no
     * Infirmary during Finale turns; Grandmasters turns 73-77 are normal training turns with one.
     */
    protected open fun shouldSkipInjuryCheckForFinals(): Boolean = checkFinals()

    /** [balances] is what the training panel showed this turn; non-Grand Concert campaigns return null, which disarms the bias. */
    open fun grandConcertPointContext(balances: Map<PerformancePointType, Int?>?): GrandConcertPointContext? = null

    /** This turn's Grandmasters fragment badges and free tree slots; null outside Grandmasters or when the read failed. */
    open fun grandmastersFragmentContext(): GrandmastersFragmentContext? = null

    /** Grandmasters Layer 2 context for the current turn; non-Grandmasters campaigns return null so scoring stays unchanged. */
    open fun grandmastersPolicyContext(
        currentStats: Map<StatName, Int> = emptyMap(),
        statTargets: Map<StatName, Int> = emptyMap(),
    ): GrandmastersPolicyContext? = null

    /** Grandmasters only: resolves a deferred Blue/Yellow Wisdom using the live 5-facility training board. */
    open fun maybeAbsorbDeferredGrandmastersWisdom(boardSummary: GrandmastersBoardSummary): DeferredGrandmastersWisdomOutcome =
        DeferredGrandmastersWisdomOutcome.NOT_APPLICABLE

    /** Scenario callback after a training facility is actually executed; no-op outside Grandmasters. */
    open fun onTrainingExecuted(selected: StatName, option: Training.TrainingOption?) {}

    /** Scenario callback when a support/training event is confidently recognized; no-op outside Grandmasters. */
    open fun onSupportEventRecognized(supportName: String, eventTitle: String) {}

    /** Scenario callback when a group support icon is observed during training analysis; no-op outside Grandmasters. */
    open fun onGroupSupportObserved() {}

    /** Grandmasters only: chooses the fragment color for *A Change of Pace with the Goddesses*; null outside Grandmasters. */
    open fun chooseGrandmastersAncestorsEventOption(): GrandmastersEventChoiceResult? = null

    /** Whether energy recovery should attempt a recreation date before resting; base always permits it when available. */
    protected open fun shouldAttemptDateDuringEnergyRecovery(bitmap: Bitmap): Boolean = true

    /** Whether mood recovery should attempt a recreation date before trainee recreation; base always permits it when available. */
    protected open fun shouldAttemptDateDuringMoodRecovery(bitmap: Bitmap, targetMood: Mood): Boolean = true

    /** The committed goal-chain facts, loaded once; null when missing or malformed, which disables every reader (fan pressure reports UNKNOWN). */
    internal val goalChainFacts: GrandConcertFanFacts? by lazy { GrandConcertFanFacts.loadFromAssets(game.myContext) }

    /** The base returns false (race a fan requirement immediately); Grand Concert overrides with a fail-closed slack policy. Only the fan arm is
     * eligible: trophy and goal-points requirements always race. */
    open fun considerFanRaceDeferral(): Boolean = false

    /** The scenario's plain reason for the fan requirement a race is entered for, or null when it has none; the base has none. */
    open fun fanRaceReasonForLine(): String? = null

    /** The base returns the no-scenario-facts sentinel, keeping the legacy template-driven requirement; Grand Concert overrides it because its
     * `race_criteria_fans` template is dead. Pure. */
    open fun currentFanRequirementFromScenarioFacts(): GrandConcertFanRequirement.Result =
        GrandConcertFanRequirement.Result.Unknown(GrandConcertFanRequirement.REASON_NO_SCENARIO_FACTS)

    /** Exposes the protected [racing.lastRaceGrade] to [DialogHandler] (alarm-clock carat policy) without reflection. */
    fun getLastRaceGrade(): com.steve1316.uma_android_automation.types.RaceGrade? = racing.lastRaceGrade

    /** Race grade gated on active race context so stale grades never authorize an Alarm Clock purchase. */
    fun getActiveRaceGradeForAlarmClock(): com.steve1316.uma_android_automation.types.RaceGrade? =
        Racing.activeRaceGradeForAlarmClock(racing.attemptState)

    fun isRetryingLostGoalRace(): Boolean = racing.bRetryingLostGoalRace

    /** Lets [DialogHandler]'s purchase_alarm_clock branch set Racing's protected skipped flag; reset in Racing's post-race cleanup. */
    fun markAlarmClockPolicySkipped() {
        racing.markAlarmClockDeclined()
        if (racing.hasActiveRaceContext) {
            racing.persistActiveRaceAttemptProgress()
        }
    }

    /** Hook for scenario subclasses to resolve an inferred pre-debut day before [GameDate] mutates or logs `DATE_CHANGE`. */
    protected open fun resolveParsedDateDay(parsedDay: Int, exact: Boolean): Int = parsedDay

    /**
     * Updates the current date by detecting it on screen.
     *
     * @param isOnMainScreen If true, checks the Main screen for the date directly. Defaults to true.
     * @return True if the date changed, false otherwise.
     */
    open fun updateDate(isOnMainScreen: Boolean = true): Boolean {
        MessageLog.i(TAG, "[DATE] Attempting to update the current date.")
        val prevDay: Int = date.day
        if (!date.updateWithResolver(game.imageUtils, scenario = game.scenario, isOnMainScreen = isOnMainScreen, resolveDay = ::resolveParsedDateDay)) {
            MessageLog.e(TAG, "[ERROR] updateDate:: date.update() failed to update date.")
            return false
        }

        if (date.day == prevDay) {
            Log.d(TAG, "[DEBUG] updateDate:: Date did not change.")
            return false
        } else {
            MessageLog.v(TAG, "[DATE] New date: $date")
            return true
        }
    }

    /**
     * Counts the Main screen date reads of one turn. A frozen game is reopened once its frames read frozen and the probe shows the bot's taps
     * arriving; a live game that never moves the turn gets one Rest at [SAME_TURN_REST_READS] and stops at [SAME_TURN_STOP_READS].
     *
     * @return True when the game was reopened or the Rest was tried, so this pass ends without another action.
     */
    private fun watchSameTurn(sourceBitmap: Bitmap): Boolean {
        val reads = sameTurn.dateRead(date.day, game.frozenFrameGridOf(sourceBitmap), ProgressTracker.taps(), System.currentTimeMillis())
        Log.d(TAG, "[DEBUG] watchSameTurn:: Main screen read $reads of turn ${date.day}, cells changed since the last read: ${sameTurn.changedCells}.")
        val probe = sameTurnProbe()
        when (backStreakStep(reads, SAME_TURN_STOP_READS, probe)) {
            BackStreakStep.REOPEN_FROZEN_GAME -> {
                // No MessageLog before the reopen: its lock is process-wide, so a blocked log line would hold the recovery back.
                stopForStuckInput(RebindEpisode(), "The Main screen showed turn ${date.day} $reads times in a row on a screen that never changed. Stopping.", probe)
                return true
            }
            BackStreakStep.STOP -> {
                // A breakpoint, so a queue halts: its next run would re-enter this career on the same turn and loop again.
                val reason =
                    "The bot read turn ${date.day} on the Main screen $reads times in a row and the turn never moved on, so the run stopped instead of " +
                        "repeating it. Play that turn in the game, then press Start."
                game.notificationMessage = reason
                throw CampaignBreakpointException(reason)
            }
            BackStreakStep.CONTINUE -> return restOnRepeatedTurn(reads)
        }
    }

    private fun sameTurnProbe(): OwnInputProbeResult? = if (sameTurn.probeNow(System.currentTimeMillis()) { game.otherAppInFront() }) game.ownInputReachesScreen() else null

    private fun restOnRepeatedTurn(reads: Int): Boolean {
        val restDue =
            sameTurn.restNow(System.currentTimeMillis()) {
                checkMainScreen() && !IconRaceDayRibbon.check(game.imageUtils) && !LabelScheduledRace.check(game.imageUtils)
            }
        if (!restDue) return false
        // Cleared before and after: with earlier recoveries this Rest could reach their limit, and its own count could make a later one reach it.
        // Either would end the run before SAME_TURN_STOP_READS.
        clearUnmovedEnergyRecoveries()
        // Through executeAction, so the scenario's end-of-turn counters follow.
        executeAction(MainScreenAction.REST, false)
        clearUnmovedEnergyRecoveries()
        MessageLog.w(TAG, "[ENERGY] Turn ${date.day} was read $reads times without moving on, so the bot tried one Rest instead of its own choice.")
        return true
    }

    /**
     * Handles the Inheritance event if detected on the screen.
     *
     * @return True if the Inheritance event occurred and was accepted, false otherwise.
     */
    open fun handleInheritanceEvent(): Boolean {
        // Stop checking after Senior Year Early Apr.
        return if (date.day <= 56) {
            if (ButtonInheritance.click(game.imageUtils)) {
                MessageLog.v(TAG, "\n[INFO] Claimed an inheritance on $date.")
                trainee.bHasUpdatedAptitudes = false
                true
            } else {
                false
            }
        } else {
            false
        }
    }

    /**
     * Attempts to recover the trainee's energy.
     *
     * @param sourceBitmap Optional pre-captured bitmap to analyze.
     * @return False when the turn provably did not move; true when it moved or could not be confirmed either way (see [recoverEnergyAndConfirmTurn]).
     */
    open fun recoverEnergy(sourceBitmap: Bitmap? = null): Boolean {
        MessageLog.v(TAG, "\n[ENERGY] Now starting attempt to recover energy on $date.")
        var bitmap: Bitmap = sourceBitmap ?: game.imageUtils.getSourceBitmap()
        val day = date.day
        val energyBefore = game.imageUtils.analyzeEnergyBar()
        val moodBefore = trainee.checkMood(game.imageUtils, bitmap)
        var via = "rest"
        var moved: Boolean? = null
        var outingOpened = false

        val recovered =
            recoverEnergyAndConfirmTurn(
                day = day,
                unmoved = unmovedEnergyRecoveries,
                tryOuting = {
                    // Skip recreation date if it's already completed (will only be used for mood recovery) or could not start this turn.
                    if (recreationDateCompleted || recreationAttemptFailedThisTurn || !IconRecreationDate.check(game.imageUtils, sourceBitmap = bitmap)) {
                        false
                    } else if (!isScheduleActive() && !shouldAttemptDateDuringEnergyRecovery(bitmap)) {
                        false
                    } else if (
                        // With an active dating schedule the chain is the scheduler's: recover on the trainee instead of consuming a scheduled outing.
                        handleRecreationDate(recoverMoodIfCompleted = false, doDateRecreation = !isScheduleActive())
                    ) {
                        via = "recreation date"
                        outingOpened = true
                        true
                    } else {
                        // The Recreation popup may have opened and been cancelled: a Rest tap during its close animation is dropped, and the capture
                        // from before the popup is stale.
                        game.waitForLoading()
                        game.wait(game.dialogWaitDelay)
                        bitmap = game.imageUtils.getSourceBitmap()
                        outingOpened = outingStarted(handlerStarted = false) { checkMainScreen() }
                        false
                    }
                },
                rest = {
                    if (DialogUtils.check(game.imageUtils, sourceBitmap = bitmap)) {
                        MessageLog.w(TAG, "[WARN] recoverEnergy:: Dialog is still open after recreation attempt; skipping fallback Rest.")
                        false
                    } else {
                        val button =
                            when {
                                ButtonRest.click(game.imageUtils, sourceBitmap = bitmap) -> "rest"
                                ButtonRestAndRecreation.click(game.imageUtils, sourceBitmap = bitmap) -> "Summer rest"
                                else -> null
                            }
                        if (button == null) {
                            MessageLog.w(TAG, "[WARN] recoverEnergy:: No Rest button found.")
                            // Nothing was tapped, so a move proven now is the outing's event.
                            via = "outing event"
                            false
                        } else {
                            via = button
                            ButtonOk.click(game.imageUtils, region = game.imageUtils.regionMiddle)
                            // Another OK tap for the possibility of a scheduled race warning popup.
                            game.wait(game.dialogWaitDelay)
                            ButtonOk.click(game.imageUtils, region = game.imageUtils.regionMiddle)
                            game.waitForLoading()
                            true
                        }
                    }
                },
                raceDay = { IconRaceDayRibbon.check(game.imageUtils) },
                turnMoved = { turnMovedSince(day, energyBefore.takeUnless { outingOpened }, moodBefore).also { moved = it } },
                warn = { MessageLog.w(TAG, "[WARN] recoverEnergy:: $it") },
                reopenFrozenGame = {
                    // The bound comes on the 2nd unmoved Rest, before a 3rd Main screen read could show the freeze, so one more frame goes in first.
                    sameTurn.frame(game.frozenFrameGridOf(game.imageUtils.getSourceBitmap()), ProgressTracker.taps(), System.currentTimeMillis())
                    val probe = sameTurnProbe()
                    if (probe == OwnInputProbeResult.ARRIVED) {
                        // No MessageLog before the reopen, as in watchSameTurn.
                        stopForStuckInput(RebindEpisode(), "Energy recovery did not move turn $day on a screen that never changed. Stopping.", probe)
                        true
                    } else {
                        false
                    }
                },
                stop = { reason ->
                    game.notificationMessage = reason
                    throw CampaignBreakpointException(reason)
                },
            )
        if (moved == true) MessageLog.v(TAG, "[ENERGY] Successfully recovered energy via $via.")
        return recovered
    }

    /** A training spent the turn, so failed recoveries before it are no longer in a row. */
    internal fun clearUnmovedEnergyRecoveries() = unmovedEnergyRecoveries.clear()

    override fun onRecoveryDialogCompletedTurn(dialogName: String) {
        forcedTargetMood = null
        invalidateDateAfterTurnAdvance()
        careerStateLatch.armForNewTurn()
        unmovedEnergyRecoveries.clear()
        MessageLog.i(TAG, "[DIALOG] Reconciled turn advance after recovery dialog \"$dialogName\" completed.")
    }

    /** Called when [checkInjury] actually consumed the turn via an accepted Infirmary visit. */
    protected open fun onInfirmaryVisitCompletedTurn() {
        return
    }

    /** Reads the date into a scratch object so the turn-start date-change check still sees the change. */
    protected fun turnMovedSince(
        day: Int,
        energyBefore: Int?,
        moodBefore: Mood?,
    ): Boolean? =
        confirmTurnMoved(
            day,
            energyBefore,
            moodBefore,
            read = {
                if (checkMainScreen()) {
                    val probe = GameDate(day = day)
                    val dateRead = probe.update(game.imageUtils, scenario = game.scenario, isOnMainScreen = true)
                    TurnScreen(
                        mainScreen = true,
                        day = if (dateRead) probe.day else null,
                        energy = game.imageUtils.analyzeEnergyBar(),
                        mood = trainee.checkMood(game.imageUtils, game.imageUtils.getSourceBitmap()),
                    )
                } else if (IconTrainingEventHorseshoe.check(game.imageUtils)) {
                    TurnScreen(mainScreen = false, trainingEvent = true)
                } else {
                    TurnScreen(mainScreen = false, eventScene = isEventCutsceneSkipPillVisible(), dialog = DialogUtils.check(game.imageUtils, sourceBitmap = game.imageUtils.getSourceBitmap()))
                }
            },
            wait = { game.wait(1.0) },
        )

    /**
     * Attempts to recover mood to maintain at least "Above Normal" status.
     *
     * @param sourceBitmap Optional pre-captured bitmap to analyze.
     * @param targetMood The mood level to recover to. Defaults to GREAT.
     * @return True if mood was successfully recovered, false otherwise.
     */
    open fun recoverMood(sourceBitmap: Bitmap? = null, targetMood: Mood = Mood.GOOD): Boolean {
        MessageLog.v(TAG, "\n[MOOD] Detecting current mood on $date.")

        val sourceBitmap = sourceBitmap ?: game.imageUtils.getSourceBitmap()

        // Make sure the trainee's mood is up to date.
        trainee.updateMood(game.imageUtils, sourceBitmap)

        MessageLog.v(TAG, "[MOOD] Detected mood to be ${trainee.mood}.")

        // Only recover mood if its below target mood and it's not Summer.
        return if (training.firstTrainingCheck && trainee.mood == Mood.NORMAL && !ButtonRestAndRecreation.check(game.imageUtils, sourceBitmap = sourceBitmap)) {
            MessageLog.v(
                TAG,
                "[MOOD] Current mood is Normal. Not recovering mood due to firstTrainingCheck flag being active. Will need to complete a training first before being allowed to recover mood.",
            )
            false
        } else if ((trainee.mood < targetMood) &&
            (
                recreationButtons.any { it.check(game.imageUtils, sourceBitmap = sourceBitmap) } ||
                    ButtonRestAndRecreation.check(
                        game.imageUtils,
                        sourceBitmap = sourceBitmap,
                    )
            )
        ) {
            MessageLog.v(TAG, "[MOOD] Current mood is not good (${trainee.mood}). Recovering mood now.")

            // Check if a date is available.
            val dateAvailable =
                !recreationDateCompleted && !recreationAttemptFailedThisTurn && IconRecreationDate.check(game.imageUtils, sourceBitmap = sourceBitmap) &&
                    (isScheduleActive() || shouldAttemptDateDuringMoodRecovery(sourceBitmap, targetMood))
            var recovered = false
            // With an active dating schedule the chain is the scheduler's: recover on the trainee instead of consuming a scheduled outing.
            if (dateAvailable && handleRecreationDate(recoverMoodIfCompleted = true, doDateRecreation = !isScheduleActive())) {
                MessageLog.v(TAG, "[MOOD] Successfully recovered mood via recreation date.")
                recovered = true
            } else if (!dateAvailable || recreationAttemptFailedThisTurn) {
                // Otherwise, recover mood as normal (also after a date that could not start, so this pass still recovers).
                // Note that if a date was already completed, the Recreation popup will still show so it will require an additional step to recover mood.
                // Do NOT speculatively set `recreationDateCompleted = true` here - `IconRecreationDate.check` may have
                // returned false due to a transient OCR / timing miss rather than the date actually being consumed.
                // Setting the flag here permanently disables recreation-date checking for the rest of the run; instead,
                // we rely on the genuine "complete" detection at line ~1274 (LabelRecreationDateComplete.check) AND
                // the daily reset in handleMainScreen so a fresh icon-check happens every turn.
                // A tap during the cancelled date popup's close animation is dropped, and the capture from before that popup is stale.
                val recreationBitmap =
                    if (dateAvailable) {
                        game.waitForLoading()
                        game.wait(game.dialogWaitDelay)
                        game.imageUtils.getSourceBitmap()
                    } else {
                        sourceBitmap
                    }
                val clicked =
                    if (dateAvailable && DialogUtils.check(game.imageUtils, sourceBitmap = recreationBitmap)) {
                        MessageLog.w(TAG, "[MOOD] Dialog is still open after recreation date attempt; skipping fallback recreation.")
                        false
                    } else if (recreationButtons.none { it.click(game.imageUtils, sourceBitmap = recreationBitmap) }) {
                        ButtonRestAndRecreation.click(game.imageUtils, sourceBitmap = recreationBitmap)
                    } else {
                        true
                    }
                if (!clicked) {
                    MessageLog.w(TAG, "[MOOD] Could not click Recreation button; turn did not advance.")
                } else {
                    // Tap OK for the possibility of a scheduled race warning popup.
                    game.wait(game.dialogWaitDelay)
                    if (ButtonOk.click(game.imageUtils, region = game.imageUtils.regionMiddle)) {
                        game.waitForLoading()
                    }

                    // The Recreation popup is now open so an additional step is required to recover mood.
                    recovered =
                        completeMoodRecreationStep(
                            clickTraineeRow = { LabelRecreationUmamusume.click(game.imageUtils) },
                            clickConfirmOk = { ButtonOk.click(game.imageUtils, region = game.imageUtils.regionMiddle) },
                            waitForLoading = { game.waitForLoading() },
                            traineeRowStillOpen = { LabelRecreationUmamusume.check(game.imageUtils) },
                            dialogStillOpen = { DialogUtils.check(game.imageUtils) },
                            stillOnMainScreen = { checkMainScreen() },
                            onTraineeClicked = {
                                val dateState = if (recreationAttemptFailedThisTurn) "could not be started this turn" else "is already completed"
                                MessageLog.v(TAG, "[MOOD] Recreation date $dateState. Recovering mood with the Umamusume now...")
                            },
                        )
                    if (recovered) {
                        if (ButtonRestAndRecreation.check(game.imageUtils, sourceBitmap = sourceBitmap)) {
                            MessageLog.v(TAG, "[MOOD] Successfully recovered mood via Summer rest.")
                        } else {
                            MessageLog.v(TAG, "[MOOD] Successfully recovered mood.")
                        }
                    } else {
                        MessageLog.w(TAG, "[MOOD] Recreation confirmation did not complete; turn did not advance.")
                    }
                }
            }
            recovered
        } else {
            MessageLog.i(TAG, "[MOOD] Current mood is good enough or its the Summer event. Moving on...")
            false
        }
    }

    /**
     * Whether the bot should spend this turn on a scheduled recreation outing. True only when the dating schedule is enabled, the chain is not yet
     * complete, a recreation date is on screen, the current turn is pinned (regular or Pure Passion), and no mandatory career-goal race is present.
     * Scheduled (in-game agenda) races do NOT block it - a pinned recreation outranks them.
     *
     * @param sourceBitmap An already-captured screen frame to reuse, or null to capture lazily only after the cheap pinned-turn checks pass.
     * @return True if the bot should perform a recreation outing this turn.
     */
    open fun shouldDoRecreationToday(sourceBitmap: Bitmap? = null): Boolean {
        if (!isScheduleActive() || recreationChainComplete || recreationDateCompleted) return false
        // A back-out (held final, no rows) does not advance the game; retrying before the date changes would reopen the same dialog forever.
        if (recreationAttemptFailedThisTurn) return false
        // Do an outing on a pinned turn, or - when catch-up is on - on any turn where a missed outing has left us behind schedule.
        val pinnedOrBehind =
            DatingSchedule.isPinnedRecreationTurn(date.day, recreationTurns, purePassionTurn) ||
                (enableRecreationCatchUp && DatingSchedule.isBehindSchedule(date.day, recreationTurns, recreationOutingsStarted))
        if (!pinnedOrBehind) return false
        // If only the final outing remains and this is not the Pure Passion turn, hold it: spend the turn on a normal action instead of opening the recreation.
        if (DatingSchedule.shouldHoldFinalOuting(recreationOutingsStarted, recreationTotalOutingsKnown, allowFinalOutingNow())) return false
        val bitmap = sourceBitmap ?: game.imageUtils.getSourceBitmap()
        // Mandatory goal races outrank a recreation; scheduled (in-game agenda) races do not. Upstream also blocks on IconGoalRibbon, deliberately
        // dropped: here the ribbon persists for any active objective (see cachedGoalRibbonDay) and would dead-block the schedule on most turns.
        if (cachedMandatoryRaceDay || IconRaceDayRibbon.check(game.imageUtils, sourceBitmap = bitmap)) {
            return false
        }
        if (!IconRecreationDate.check(game.imageUtils, sourceBitmap = bitmap)) return false
        return true
    }

    /**
     * Reads the in-game "Group Event Progress X/Y" (e.g. "3/4") from the open Choose Recreation Partner dialog by OCR-ing just to the right of the [LabelEventProgress] label.
     * This is the authoritative chain position - unlike the per-run counter it survives a bot restart and any dates done manually. The offset region is display-dependent,
     * so it may need on-device calibration. The debugName dumps the cropped region for tuning.
     *
     * @param sourceBitmap The current screen capture with the partner dialog open.
     * @return The (completed, total) outing counts, or null when the label or the numbers could not be read.
     */
    open fun getGroupEventProgress(sourceBitmap: Bitmap): Pair<Int, Int>? {
        val templateBitmap = LabelEventProgress.template.getBitmap(game.imageUtils) ?: return null
        val point = LabelEventProgress.findImageWithBitmap(game.imageUtils, sourceBitmap = sourceBitmap) ?: return null
        val cropX = game.imageUtils.relX(0.0, (point.x + (templateBitmap.width / 2)).toInt() + GROUP_PROGRESS_GAP_X)
        val cropY = game.imageUtils.relY(0.0, (point.y - (templateBitmap.height / 2) - 4).toInt())
        val cropW = game.imageUtils.relWidth(GROUP_PROGRESS_WIDTH)
        val cropH = game.imageUtils.relHeight(templateBitmap.height + 8)
        // The "X/Y" sits just right of the "Group Event Progress" pill, so anchor to the pill's right edge and match its height. This survives scrolling and resolution changes.
        val text =
            game.imageUtils.performOCROnRegion(
                sourceBitmap,
                cropX,
                cropY,
                cropW,
                cropH,
                useThreshold = true,
                useGrayscale = true,
                scale = 2.0,
                ocrEngine = "tesseract",
                debugName = "GroupEventProgress",
            )
        parseGroupEventProgress(text)?.let { return it }
        // Fall back to MLKit on the same crop when Tesseract thresholding drops digits or clips the pill border.
        val mlkitText =
            game.imageUtils.performOCROnRegion(
                sourceBitmap,
                cropX,
                cropY,
                cropW,
                cropH,
                useThreshold = false,
                useGrayscale = false,
                scale = 2.0,
                ocrEngine = "mlkit",
                debugName = "GroupEventProgressMlkit",
            )
        parseGroupEventProgress(mlkitText)?.let { return it }
        MessageLog.w(TAG, "[WARN] getGroupEventProgress:: Could not read an X/Y progress from \"$text\" (mlkit=\"$mlkitText\").")
        return null
    }

    /**
     * Backs out of the open Choose Recreation Partner dialog and, if the outer Recreation popup
     * stays open underneath it, cancels that outer popup too so the Main screen is restored.
     *
     * @return Always false, so a caller can return it directly as the "did not start an outing" result.
     */
    private fun cancelPartnerDialogConfirmed(): Boolean =
        cancelPartnerDialogConfirmed(
            clickCancel = { ButtonCancel.click(game.imageUtils, tries = 3) },
            waitAfterCancel = {
                game.waitForLoading()
                game.wait(game.dialogWaitDelay)
            },
            isOuterRecreationOpen = { LabelRecreationUmamusume.check(game.imageUtils, tries = 3) },
            isPartnerPickerOpen = { DialogUtils.getDialog(game.imageUtils)?.name == "choose_recreation_partner" },
        )

    private fun cancelPartnerDialog(): Boolean =
        dismissPartnerDialog(
            clickCancel = { ButtonCancel.click(game.imageUtils, tries = 3) },
            waitAfterCancel = {
                game.waitForLoading()
                game.wait(game.dialogWaitDelay)
            },
            isOuterRecreationOpen = { LabelRecreationUmamusume.check(game.imageUtils, tries = 3) },
            isPartnerPickerOpen = { DialogUtils.getDialog(game.imageUtils)?.name == "choose_recreation_partner" },
        )

    /** Hook notified whenever an authoritative recreation chain progress read succeeds (chevrons or X/Y OCR). */
    protected open fun onRecreationChainProgressSynced(completed: Int, total: Int) {}
    protected open fun onRecreationCompletionObserved() {}
    protected open fun onRecreationDateStarted(outingsStarted: Int) {}

    /** Applies an authoritative recreation chain position read from either the chevron row or X/Y text OCR. */
    private fun applyRecreationChainProgress(source: String, progress: Pair<Int, Int>?): Boolean {
        val (completed, total) = progress ?: return false
        if (total <= 0 || completed !in 0..total) return false
        if (GrandmastersScenario.matches(game.scenario) && total == GrandmastersMechanics.PG_DATES.size) {
            val confirmed = grandmastersPolicyContext()?.pgDatesCompleted
            if (confirmed != null && completed < confirmed) return false
            recreationChainComplete = completed == total
        }
        recreationOutingsStarted = completed
        recreationTotalOutingsKnown = total
        MessageLog.i(TAG, "[RECREATION_DATE] Event progress read from $source as $completed/$total.")
        onRecreationChainProgressSynced(completed, total)
        return true
    }

    /** Whether the final chain outing may be taken right now - only on the Pure Passion turn (or when the schedule or Pure Passion turn is off). */
    protected fun allowFinalOutingNow(): Boolean = DatingSchedule.allowFinalOuting(enableDatingSchedule, purePassionTurn, date.day)

    /** Enabled and not abandoned (the Pure Passion window passed with the chain unfinished). Protected so Trackblazer's budget override can exempt scheduled outings. */
    protected fun isScheduleActive(): Boolean = enableDatingSchedule && !DatingSchedule.isScheduleAbandoned(purePassionTurn, date.day, recreationChainComplete)

    /**
     * Handles the Recreation date event if detected on the screen.
     *
     * @param recoverMoodIfCompleted If true, recovers mood if the date was already completed.
     * @param allowFinalOuting If false, the final outing in the chain is held back (the bot backs out of the partner dialog) so it can be done on the Pure Passion turn.
     * @param doDateRecreation If true, advance the support-card date chain (tap the group event). If false, recreate with the trainee instead - used for opportunistic mood / energy recovery so the schedule alone drives the date chain.
     * @return True if the Recreation date event was successfully completed, false otherwise.
     */
    open fun handleRecreationDate(recoverMoodIfCompleted: Boolean = false, allowFinalOuting: Boolean = true, doDateRecreation: Boolean = true): Boolean {
        return if (recreationButtons.any { it.click(game.imageUtils) }) {
            // Tap OK for the possibility of a scheduled race warning popup.
            game.wait(game.dialogWaitDelay)
            ButtonOk.click(game.imageUtils, region = game.imageUtils.regionMiddle)

            MessageLog.v(TAG, "\n[RECREATION_DATE] Recreation has a possible date available.")
            game.wait(1.0)
            // Multiple tries: a single-frame check against the popup's open animation can miss and send the flow to the dead Event Progress pill below.
            if (LabelRecreationDateComplete.check(game.imageUtils, tries = 3)) {
                MessageLog.v(TAG, "[RECREATION_DATE] Recreation date is already completed.")
                onRecreationCompletionObserved()
                recreationDateCompleted = true
                recreationChainComplete = true
                if (recoverMoodIfCompleted) {
                    MessageLog.v(TAG, "[RECREATION_DATE] Mood requires recovery. Recovering mood with the Umamusume now...")
                    completeFallbackTraineeRecreation(
                        clickTraineeRow = { LabelRecreationUmamusume.click(game.imageUtils) },
                        waitForLoading = { game.waitForLoading() },
                        traineeRowStillOpen = { LabelRecreationUmamusume.check(game.imageUtils) },
                        clickCancel = { ButtonCancel.click(game.imageUtils) },
                        dialogStillOpen = { DialogUtils.check(game.imageUtils) },
                        stillOnMainScreen = { checkMainScreen() },
                    )
                } else {
                    MessageLog.i(TAG, "[RECREATION_DATE] Mood does not require recovery. Moving on...")
                    ButtonCancel.click(game.imageUtils)
                    // No date was consumed (already completed), so the Trackblazer override must not count it against its recreation budget.
                    false
                }
            } else {
                // Read chain progress from the Event Progress chevron row on the outer Recreation popup (blue = done, gray = pending).
                // Do not apply it yet: the partner dialog may expose authoritative "X/Y" OCR text, and this serves as the fallback for
                // chevron-only group/pal cards that show no "X/Y" text.
                val popupBitmap = game.imageUtils.getSourceBitmap()
                val chevronProgress =
                    if (GrandmastersScenario.matches(game.scenario)) {
                        game.imageUtils.countEventProgressChevrons(popupBitmap)
                    } else {
                        null
                    }

                // If not complete, handle both regular support dates and Group Support Card dates.
                // Group Support Cards open a "Choose Recreation Partner" dialog.
                if (IconRecreationDateOpen.click(game.imageUtils, sourceBitmap = popupBitmap)) {
                    game.wait(1.0)
                    MessageLog.v(TAG, "[RECREATION_DATE] Choose Recreation Partner dialog opened.")

                    if (!doDateRecreation) {
                        applyRecreationChainProgress("chevrons", chevronProgress)
                        // The schedule drives the date chain, so an opportunistic recovery recreation goes to the trainee (normal recreation) and leaves the chain alone.
                        val startedTrainee =
                            completeFallbackTraineeRecreation(
                                clickTraineeRow = { LabelRecreationUmamusume.click(game.imageUtils) },
                                waitForLoading = { game.waitForLoading() },
                                traineeRowStillOpen = { LabelRecreationUmamusume.check(game.imageUtils) },
                                clickCancel = { cancelPartnerDialog() },
                                dialogStillOpen = { DialogUtils.check(game.imageUtils) },
                                stillOnMainScreen = { checkMainScreen() },
                            )
                        if (startedTrainee) {
                            MessageLog.v(TAG, "[RECREATION_DATE] Recreating with the trainee (normal recreation), leaving the date chain for the schedule.")
                            true
                        } else {
                            // The trainee option was not found or did not start an outing; partner dialog was cancelled above.
                            MessageLog.w(TAG, "[WARN] handleRecreationDate:: Could not find the trainee recreation option. Backing out of the partner dialog.")
                            recreationAttemptFailedThisTurn = true
                            false
                        }
                    } else {
                        // Prefer authoritative in-game "X/Y" OCR first, falling back to the outer popup chevron count only when OCR returns null.
                        if (!applyRecreationChainProgress("the X/Y text", getGroupEventProgress(game.imageUtils.getSourceBitmap()))) {
                            applyRecreationChainProgress("chevrons", chevronProgress)
                        }

                        if (recreationChainComplete || isGroupDateChainComplete(recreationOutingsStarted, recreationTotalOutingsKnown)) {
                            MessageLog.i(
                                TAG,
                                "[RECREATION_DATE] Group date chain is already complete ($recreationOutingsStarted/$recreationTotalOutingsKnown). Marking completed.",
                            )
                            recreationDateCompleted = true
                            recreationChainComplete = true
                            if (recoverMoodIfCompleted) {
                                completeFallbackTraineeRecreation(
                                    clickTraineeRow = { LabelRecreationUmamusume.click(game.imageUtils) },
                                    waitForLoading = { game.waitForLoading() },
                                    traineeRowStillOpen = { LabelRecreationUmamusume.check(game.imageUtils) },
                                    clickCancel = { cancelPartnerDialog() },
                                    dialogStillOpen = { DialogUtils.check(game.imageUtils) },
                                    stillOnMainScreen = { checkMainScreen() },
                                )
                            } else {
                                cancelPartnerDialog()
                            }
                        } else if (DatingSchedule.shouldHoldFinalOuting(recreationOutingsStarted, recreationTotalOutingsKnown, allowFinalOuting)) {
                            // The next outing would complete the chain and trigger Pure Passion. This is not the Pure Passion turn, so back out and leave the final for that turn.
                            MessageLog.i(TAG, "[RECREATION_DATE] Next outing is the final one. Holding it for the Pure Passion turn. Backing out.")
                            cancelPartnerDialog()
                        } else {
                            // Use the ScrollList processor to find and click the first available date progress label.
                            var dateRowTapped = false
                            val bResult =
                                ScrollList.processWithFallback(
                                    game,
                                    fallbackComponent = ButtonEventProgressChevron,
                                    bForceComponentDetection = true,
                                    listTopLeftComponent = IconDialogScrollListTopLeft,
                                    listBottomRightComponent = IconDialogScrollListBottomRight,
                                    onEntry = { _, entry ->
                                        MessageLog.i(TAG, "[INFO] Found entry: $entry at ${entry.bbox.cx}, ${entry.bbox.cy}")
                                        val startedPartnerDate =
                                            completePartnerDateTap(
                                                tapRow = { game.tap(entry.bbox.cx.toDouble(), entry.bbox.cy.toDouble()) },
                                                waitForLoading = { game.waitForLoading() },
                                                partnerDialogStillOpen = {
                                                    DialogUtils.getDialog(game.imageUtils)?.name == "choose_recreation_partner" ||
                                                        LabelRecreationUmamusume.check(game.imageUtils)
                                                },
                                                stillOnMainScreen = { checkMainScreen() },
                                                dialogStillOpen = { DialogUtils.check(game.imageUtils) },
                                            )
                                        if (startedPartnerDate) {
                                            dateRowTapped = true
                                        }
                                        // Stop iterating after the first row tap attempt so ScrollList never taps a second entry from the pre-tap capture.
                                        true
                                    },
                                )

                            if (bResult && dateRowTapped) {
                                recreationOutingsStarted++
                                onRecreationDateStarted(recreationOutingsStarted)
                                MessageLog.v(TAG, "[RECREATION_DATE] Started a date from the partner selection dialog. Outings started this run: $recreationOutingsStarted.")
                                game.waitForLoading()
                                true
                            } else {
                                // Back out and latch the turn failure so recoverMood falls through to trainee recreation instead of looping.
                                MessageLog.e(TAG, "[ERROR] handleRecreationDate:: Failed to find any date progress labels in the partner selection dialog. Backing out.")
                                recreationAttemptFailedThisTurn = true
                                cancelPartnerDialog()
                            }
                        }
                    }
                } else if (LabelEventProgress.click(game.imageUtils)) {
                    // Legacy support cards or situations where the dialog doesn't apply.
                    applyRecreationChainProgress("chevrons", chevronProgress)
                    val closeCheckWait = maxOf(game.dialogWaitDelay, 0.5)
                    game.wait(closeCheckWait)
                    game.waitForLoading()
                    // A completed Pal row keeps its "Event Progress" pill but ignores taps; poll for the close transition before declaring it completed,
                    // or a modal still fading into the outing scene latches recreationDateCompleted and stops scheduled outings for the rest of the career.
                    if (
                        !awaitEventProgressPopupClosed(
                            isPopupStillOpen = { LabelRecreationUmamusume.check(game.imageUtils) },
                            waitSettle = {
                                game.wait(closeCheckWait)
                                game.waitForLoading()
                            },
                        )
                    ) {
                        MessageLog.w(
                            TAG,
                            "[RECREATION_DATE] Popup still open after tapping Event Progress - the date row is not selectable.",
                        )
                        if (GrandmastersScenario.matches(game.scenario)) {
                            recreationAttemptFailedThisTurn = true
                        } else {
                            recreationDateCompleted = true
                            recreationChainComplete = true
                        }
                        if (recoverMoodIfCompleted) {
                            completeFallbackTraineeRecreation(
                                clickTraineeRow = { LabelRecreationUmamusume.click(game.imageUtils) },
                                waitForLoading = { game.waitForLoading() },
                                traineeRowStillOpen = { LabelRecreationUmamusume.check(game.imageUtils) },
                                clickCancel = { ButtonCancel.click(game.imageUtils) },
                                dialogStillOpen = { DialogUtils.check(game.imageUtils) },
                                stillOnMainScreen = { checkMainScreen() },
                            )
                        } else {
                            ButtonCancel.click(game.imageUtils)
                            false
                        }
                    } else if (
                        completeEventProgressDateOuting(
                            dialogStillOpen = { DialogUtils.check(game.imageUtils) },
                            stillOnMainScreen = { checkMainScreen() },
                            closeOpenDialog = {
                                val cancelled = cancelPartnerDialogConfirmed()
                                if (!cancelled && DialogUtils.check(game.imageUtils)) {
                                    ButtonClose.click(game.imageUtils)
                                    game.waitForLoading()
                                }
                                !DialogUtils.check(game.imageUtils)
                            },
                            onCleanupFailed = {
                                MessageLog.w(TAG, "[RECREATION_DATE] Dialog remained open after Event Progress cleanup.")
                            },
                        )
                    ) {
                        recreationOutingsStarted++
                        onRecreationDateStarted(recreationOutingsStarted)
                        MessageLog.v(TAG, "[RECREATION_DATE] Recreation date can be done.")
                        true
                    } else {
                        MessageLog.w(TAG, "[RECREATION_DATE] Event Progress tap did not close dialogs and leave Main screen; not counting outing.")
                        recreationAttemptFailedThisTurn = true
                        false
                    }
                } else {
                    MessageLog.e(TAG, "[ERROR] handleRecreationDate:: Failed to find a way to start the recreation date. Backing out.")
                    // Left open, the popup eats the next Rest tap as a backdrop tap and the same date is retried all turn.
                    recreationAttemptFailedThisTurn = true
                    if (!ButtonCancel.click(game.imageUtils)) {
                        MessageLog.w(TAG, "[WARN] handleRecreationDate:: No Cancel button found. The Recreation popup may still be open.")
                    }
                    game.waitForLoading()
                    false
                }
            }
        } else {
            false
        }
    }

    /**
     * Handles the Crane Game event by attempting to complete it with three long-press attempts.
     *
     * @return True if the crane game was successfully completed, false otherwise.
     */
    open fun handleCraneGame(): Boolean {
        MessageLog.v(TAG, "\n[CRANE_GAME] Starting Crane Game attempt...")

        // Find the Crane Game button location.
        val buttonLocation = ButtonCraneGame.find(game.imageUtils)
        val buttonPoint = buttonLocation.first
        if (buttonPoint == null) {
            MessageLog.w(TAG, "[WARN] handleCraneGame:: Could not find the Crane Game button. Aborting.")
            return false
        }

        val imageName = ButtonCraneGame.template.path
        val pressDurations = listOf(1.90, 1.00, 0.65)

        // Perform three attempts with different press durations.
        for (attempt in 1..3) {
            val pressDuration = pressDurations[attempt - 1]
            MessageLog.i(TAG, "[CRANE_GAME] Attempt $attempt: Long pressing for ${pressDuration}s...")

            OwnUiForeground.waitForGame()
            // Perform long press on the button.
            game.gestureUtils.tapCanonical(buttonPoint.x, buttonPoint.y, imageName, longPress = true, pressDuration = pressDuration)

            if (attempt < 3) {
                // After attempts 1 and 2, wait for the button to reappear.
                MessageLog.i(TAG, "[CRANE_GAME] Waiting for the Crane Game button to reappear after attempt $attempt...")
                var buttonReappeared = false
                val maxWaitTime = 30.0
                val checkInterval = 1.0
                var elapsedTime = 0.0

                while (elapsedTime < maxWaitTime) {
                    if (ButtonCraneGame.check(game.imageUtils)) {
                        buttonReappeared = true
                        break
                    }
                    game.wait(checkInterval, skipWaitingForLoading = true)
                    elapsedTime += checkInterval
                }

                if (!buttonReappeared) {
                    MessageLog.w(TAG, "[WARN] handleCraneGame:: The Crane Game button did not reappear within $maxWaitTime seconds after attempt $attempt.")
                }

                game.wait(1.0)
            } else {
                MessageLog.v(TAG, "[CRANE_GAME] Final attempt completed.")
                return true
            }
        }

        return false
    }

    /**
     * Handles the skill list screen to purchase skills.
     *
     * This function initiates the skill purchasing process using the specified
     * skill plan. If no plan name is provided, the default skill plan is used.
     *
     * @param skillPlanName The optional name of the skill plan to use.
     * @param trigger Why the skill screen was opened, recorded on the skill-spend telemetry record.
     *   Null when the caller has no reason to name (the debug harness).
     * @return True if the skill purchasing process was successful, false otherwise.
     */
    open fun handleSkillListScreen(skillPlanName: String? = null, trigger: SkillCheckTrigger? = null): Boolean {
        StatusBoard.action("skills", null)
        MessageLog.v(TAG, "[SKILLS] Beginning process to purchase skills...")
        return skillPlan.start(skillPlanName, trigger)
    }

    /** Same helper as the [CAREER_END] record, so a mid-career record joins the arm its career lands in; two fingerprint implementations would
     * silently split arms. */
    internal fun currentConfigFingerprint(): String = outcomeConfigFingerprint(BuildConfig.VERSION_NAME, outcomeConfigSnapshot)

    /** Re-reads Skill Points from the Main screen to confirm a candidate high-water crossing: the per-turn read is the one trigger input nothing
     * else validates (a contaminated read once dispatched a purchase whose skill screen showed 71 points against a 350 bar). Not the skill screen:
     * opening it is the navigation this gate prevents. A rejection rewrites the trusted value so the next turn re-arms, and never marks the
     * threshold handled, so a genuine later crossing still fires. Returns true to dispatch. */
    private fun confirmHighWaterCrossing(threshold: Int): Boolean {
        val candidate: Int = trainee.skillPoints
        val fresh: Int = game.imageUtils.determineSkillPoints()
        return when (confirmHighWater(fresh, threshold)) {
            SkillPointConfirmation.CONFIRMED -> {
                if (fresh != candidate) {
                    trainee.skillPoints = fresh
                }
                true
            }
            SkillPointConfirmation.REJECTED -> {
                MessageLog.w(
                    TAG,
                    "[SKILLS] High-water candidate $candidate rejected: a fresh read says $fresh, below the $threshold threshold. " +
                        "Not opening the skill screen. The threshold stays eligible for a later crossing.",
                )
                trainee.skillPoints = fresh
                false
            }
            SkillPointConfirmation.UNREADABLE -> {
                MessageLog.w(
                    TAG,
                    "[SKILLS] High-water candidate $candidate could not be confirmed (fresh read failed). Skipping this turn; the threshold stays eligible.",
                )
                false
            }
        }
    }

    /** Records a careerComplete pass whose Learn screen never opened; [SkillPlan] cannot report it because its session never started. Best-effort:
     * must not change the completion path. */
    private fun recordAbortedSkillEntry() {
        runCatching {
            val record =
                SkillSpendTelemetry.buildRecord(
                    timestamp = System.currentTimeMillis(),
                    outcome = SkillSpendOutcome.ABORTED_ENTRY,
                    trigger = SkillCheckTrigger.CAREER_COMPLETE,
                    planKey = PLAN_CAREER_COMPLETE,
                    strategy = skillPlan.skillPlans[PLAN_CAREER_COMPLETE]?.strategy?.name,
                    trainee = trainee.name.ifEmpty { null }?.replace(" ", "_"),
                    scenario = game.scenario.ifEmpty { null }?.replace(" ", "_"),
                    fp = currentConfigFingerprint(),
                    turn = date.day,
                    // The Learn screen never opened, so the last per-turn OCR is the only points reading.
                    spBefore = trainee.skillPoints,
                    spAfter = trainee.skillPoints,
                    proposed = emptyList(),
                    confirmed = emptyList(),
                    skipped = emptyList(),
                )
            OutcomeCorpus.append(game.myContext, record)
        }.onFailure {
            MessageLog.w(TAG, "[SKILL_SPEND] Failed to append the aborted-entry record: $it")
        }
    }

    /**
     * Opens the Umamusume Details dialog to update trainee aptitudes.
     *
     * This function only opens the dialog - the actual aptitude update is performed
     * by [handleDialogs] when it processes the "umamusume_details" dialog.
     */
    open fun openAptitudesDialog() {
        MessageLog.d(TAG, "[DEBUG] openAptitudesDialog:: Opening aptitudes dialog...")
        ButtonHomeFullStats.click(game.imageUtils)
        game.wait(game.dialogWaitDelay, skipWaitingForLoading = true)
    }

    /**
     * Opens the Umamusume Class dialog to update trainee fan count.
     *
     * This function only opens the dialog - the actual fan count update is performed
     * by [handleDialogs] when it processes the "umamusume_class" dialog.
     */
    open fun openFansDialog() {
        MessageLog.d(TAG, "[DEBUG] openFansDialog:: Opening fans dialog...")
        ButtonHomeFansInfo.click(game.imageUtils, region = game.imageUtils.regionBottomHalf, tries = 10)
        bHasTriedCheckingFansToday = true
        game.wait(game.dialogWaitDelay, skipWaitingForLoading = true)
    }

    /**
     * Detects the trainee's current fan count class from the main screen.
     *
     * This reads the fan count class label directly from the screen using OCR
     * without opening any dialogs.
     *
     * @param bitmap Optional pre-captured bitmap to analyze.
     * @return The detected [FanCountClass], or null if detection failed.
     */
    open fun getFanCountClass(bitmap: Bitmap? = null): FanCountClass? {
        val bitmap: Bitmap = bitmap ?: game.imageUtils.getSourceBitmap()
        val templateBitmap: Bitmap? = ButtonHomeFansInfo.template.getBitmap(game.imageUtils)
        if (templateBitmap == null) {
            MessageLog.e(TAG, "[ERROR] getFanCountClass:: Could not get template bitmap for ButtonHomeFansInfo: ${ButtonHomeFansInfo.template.path}.")
            return null
        }
        val point: Point? = ButtonHomeFansInfo.findImageWithBitmap(game.imageUtils, sourceBitmap = bitmap)
        if (point == null) {
            MessageLog.w(TAG, "[WARN] getFanCountClass:: Could not find ButtonHomeFansInfo.")
            return null
        }

        val bbox =
            BoundingBox(
                x = game.imageUtils.relX(0.0, (point.x - (templateBitmap.width / 2)).toInt() - 180),
                // Add a small buffer to vertical component.
                y = game.imageUtils.relY(0.0, (point.y - 16).toInt()),
                w = game.imageUtils.relWidth(180),
                // 32px minimum for Google ML Kit.
                h = game.imageUtils.relHeight(32),
            )

        val text: String =
            game.imageUtils.performOCROnRegion(
                bitmap,
                bbox.x,
                bbox.y,
                bbox.w,
                bbox.h,
                useThreshold = false,
                useGrayscale = true,
                scale = 1.0,
                ocrEngine = "tesseract",
                debugName = "getFanCountClass",
            )
        val fanCountClass: FanCountClass? = FanCountClass.fromName(text.replace(" ", "_"))
        if (fanCountClass == null) {
            MessageLog.w(TAG, "[WARN] getFanCountClass:: Failed to match text to a FanCountClass: $text")
        }
        return fanCountClass
    }

    /**
     * Called when the bot encounters a scheduled race and reaches the Race Prep screen
     * before starting the race.
     *
     * This provides a hook for scenarios to perform actions such as using race items.
     */
    open fun onScheduledRacePrepScreen() {}

    /**
     * Handles the fallback logic when racing fails.
     *
     * This includes checking for mandatory race detection and falling back to training.
     *
     * @return A [RaceFallbackOutcome] whose [RaceFallbackOutcome.shouldStopForMandatoryRace] is true when
     * a mandatory race forces the bot to stop, and whose [RaceFallbackOutcome.turnAdvanced] is true when
     * the fallback trained or recovered (advancing the turn) rather than backing out onto the same turn.
     */
    open fun handleRaceEventFallback(): RaceFallbackOutcome {
        if (racing.detectedMandatoryRaceCheck) {
            MessageLog.v(TAG, "\n[END] Stopping bot due to detection of Mandatory Race.")
            game.notificationMessage = "Stopping bot due to detection of Mandatory Race."
            if (DiscordUtils.enableDiscordNotifications) {
                DiscordUtils.queue.add("```diff\n- ${MessageLog.getSystemTimeString()} Stopping bot due to detection of Mandatory Race.\n```")
            }
            return RaceFallbackOutcome(shouldStopForMandatoryRace = true, turnAdvanced = false)
        }
        ButtonBack.click(game.imageUtils)
        ButtonCancel.click(game.imageUtils)
        ButtonClose.click(game.imageUtils)
        game.wait(1.0)
        // turnAdvanced covers facility training, forced Wit and recovery; the selected-stat return is null on recovery paths that still advance.
        val trainingOutcome = training.handleTrainingWithOutcome()
        return RaceFallbackOutcome(shouldStopForMandatoryRace = false, turnAdvanced = trainingOutcome.turnAdvanced)
    }

    /** Read-only check for the Skill List screen so misc checks never mistake its green Confirm pill for Next. */
    private fun isSkillListScreenBitmap(bitmap: Bitmap): Boolean =
        ButtonSkillListFullStats.check(game.imageUtils, sourceBitmap = bitmap) &&
            (
                LabelSkillListScreenSkillPoints.check(game.imageUtils, sourceBitmap = bitmap, confidence = 0.60) ||
                    LabelSkillListScreenSkillPointsV2.check(game.imageUtils, sourceBitmap = bitmap, confidence = 0.60)
            )

    /**
     * Performs miscellaneous checks to resolve instances where the bot might be stuck.
     *
     * @return True if the checks passed, false if the bot encountered a warning popup and needs to exit.
     */
    open fun performMiscChecks(): Boolean {
        MessageLog.i(TAG, "\n[MISC] Beginning check for misc cases...")

        val sourceBitmap = game.imageUtils.getSourceBitmap()
        val onSkillListScreen = isSkillListScreenBitmap(sourceBitmap)

        if (game.enablePopupCheck && ButtonCancel.check(game.imageUtils, sourceBitmap = sourceBitmap)) {
            MessageLog.v(TAG, "\n[END] Bot may have encountered a warning popup. Exiting now...")
            game.notificationMessage = "Bot may have encountered a warning popup"
            if (DiscordUtils.enableDiscordNotifications) {
                DiscordUtils.queue.add("```diff\n- ${MessageLog.getSystemTimeString()} Bot may have encountered a warning popup. Exiting now...\n```")
            }
            throw CampaignBreakpointException(game.notificationMessage)
        } else if (shouldCheckMiscNextOnScreen(onSkillListScreen) && ButtonNext.click(game.imageUtils, sourceBitmap = sourceBitmap)) {
            // Now confirm the completion of a Training Goal popup.
            MessageLog.i(TAG, "[MISC] Popup detected that needs to be dismissed with the \"Next\" button.")
            recordMiscNextOrBack(nextNow = true)
            game.wait(2.0)
            ButtonNext.click(game.imageUtils)
            game.wait(1.0)
            return true
        } else if (ButtonCraneGame.check(game.imageUtils, sourceBitmap = sourceBitmap)) {
            if (enableCraneGameAttempt) {
                handleCraneGame()
                return true
            } else {
                // Stop when the bot has reached the Crane Game Event.
                MessageLog.v(TAG, "\n[END] Bot will stop due to the detection of the Crane Game Event.")
                game.notificationMessage = "Bot will stop due to the detection of the Crane Game Event."
                if (DiscordUtils.enableDiscordNotifications) {
                    DiscordUtils.queue.add("```diff\n- ${MessageLog.getSystemTimeString()} Bot will stop due to the detection of the Crane Game Event.\n```")
                }
                throw CampaignBreakpointException(game.notificationMessage)
            }
        } else if (
            LabelOrdinaryCuties.check(game.imageUtils, sourceBitmap = sourceBitmap) &&
            ButtonCraneGameOk.check(game.imageUtils, sourceBitmap = sourceBitmap)
        ) {
            ButtonCraneGameOk.click(game.imageUtils, sourceBitmap = sourceBitmap)
            game.waitForLoading()
            MessageLog.v(TAG, "[CRANE_GAME] Event exited.")
            return true
        } else if (shouldCheckMiscNextOnScreen(onSkillListScreen) && ButtonNextRaceEnd.click(game.imageUtils, sourceBitmap = sourceBitmap)) {
            MessageLog.i(TAG, "[MISC] Ended a leftover race.")
            runCatching { racing.clearActiveRaceAttempt() }
            // Clicking this button triggers connection to server.
            game.waitForLoading()
            return true
        } else if (IconRaceNotEnoughFans.check(game.imageUtils, sourceBitmap = sourceBitmap)) {
            MessageLog.i(TAG, "[MISC] There was a popup about insufficient fans.")
            markRacingPopup("the game showed its insufficient-fans popup")
            ButtonCancel.click(game.imageUtils, sourceBitmap = sourceBitmap)
            return true
        } else if (LabelUmamusumeClassFans.check(game.imageUtils, sourceBitmap = sourceBitmap) && ButtonClose.click(game.imageUtils, sourceBitmap = sourceBitmap)) {
            // Dismiss ONLY the "Umamusume Class" popup the bot opens itself: its blue title bar is invisible to the green-header detector, so it would trap
            // the bot. Scope strictly via LabelUmamusumeClassFans: a blanket ButtonClose would also close the Details / Strategy dialogs handleDialogs must
            // read later (aptitudes stay "G" in an open/close loop).
            MessageLog.i(TAG, "[MISC] Dismissed the Umamusume Class popup via its Close button.")
            game.wait(0.5)
            return true
        } else if (isMappedSurface(sourceBitmap.width, sourceBitmap.height) &&
            pagedHelpDialogPresent(SparkPixelSampler { x, y -> sourceBitmap.getPixel(x, y) }.onScreen(ScreenBand.DIALOG, sourceBitmap.width, sourceBitmap.height))
        ) {
            // Its Back button only turns to the previous page, which the Next branch then turns forward again.
            bMiscStepTakenLastTick = true
            pagedHelpCloseTaps++
            if (pagedHelpCloseTaps > maxPagedHelpCloseTaps) {
                game.imageUtils.saveBitmap(filename = "misc_paged_help_stuck", fullRes = true)
                throw InterruptedException(
                    "Bot tapped Close on a paged help dialog $maxPagedHelpCloseTaps times without it closing. Stopping. " +
                        "A screenshot was saved to the temp folder as misc_paged_help_stuck.",
                )
            }
            MessageLog.i(TAG, "[MISC] Paged help dialog detected; closing it with its Close button (tap $pagedHelpCloseTaps).")
            game.tapCoordinate(
                PagedHelpGeometry.CLOSE_X.toDouble(),
                gameY(PagedHelpGeometry.CLOSE_Y.toDouble(), ScreenBand.DIALOG, sourceBitmap.width, sourceBitmap.height),
                "paged_help_close",
            )
            game.wait(1.0)
            return true
        } else if (onSkillListScreen && (skillPlan.skillPlans["careerComplete"]?.bIsEnabled == true) && careerEndScreenChecker.checkCareerCompleteSkillListScreen(sourceBitmap)) {
            // Career-end Skill List with an enabled plan is handled by Campaign.process(); never raw-Back out and risk discarding selections.
            return false
        } else if (ButtonBack.click(game.imageUtils, sourceBitmap = sourceBitmap)) {
            bMiscBackPressedThisTick = true
            // The frame is from before this press, so it shows the presses so far; each tick sends exactly one.
            backStreak.backPressed(game.frozenFrameGridOf(sourceBitmap), consecutiveMiscBackPresses.toLong(), System.currentTimeMillis())
            consecutiveMiscBackPresses++
            if (consecutiveMiscBackPresses == 2) {
                // An open notification shade absorbs back-presses and can let a misc match tap the bot's own STOP BOT notification action; clear it.
                dismissNotificationShade("misc back-press streak")
            }
            val probe = if (backStreak.probeNow(System.currentTimeMillis()) { game.otherAppInFront() }) game.ownInputReachesScreen() else null
            when (backStreakStep(consecutiveMiscBackPresses, maxConsecutiveMiscBackPresses, probe)) {
                BackStreakStep.REOPEN_FROZEN_GAME -> {
                    // Returns after a reopen; with no reopen left (or no career seen yet) it halts as GAME_NOT_RESPONDING.
                    stopForStuckInput(RebindEpisode(), "Bot pressed Back $consecutiveMiscBackPresses times on a screen that never changed. Stopping.", probe)
                    consecutiveMiscBackPresses = 0
                    return true
                }
                BackStreakStep.STOP -> {
                    game.imageUtils.saveBitmap(filename = "misc_backpress_stuck", fullRes = true)
                    throw InterruptedException(
                        "Bot pressed Back $consecutiveMiscBackPresses consecutive times without reaching a known screen - the press is not changing anything. Stopping. " +
                            "A screenshot was saved to the temp folder as misc_backpress_stuck.",
                    )
                }
                BackStreakStep.CONTINUE -> {}
            }
            recordMiscNextOrBack(nextNow = false)
            MessageLog.i(TAG, "[MISC] Navigating back a screen since all the other misc checks have been completed. (consecutive back-presses: $consecutiveMiscBackPresses)")
            // ButtonBack.click does not auto-wait (Components.tap bypasses Game.tap). 0.5s settles the animation; game.wait() still polls waitForLoading().
            game.wait(0.5)
            return true
        } else if (shouldCheckMiscNextOnScreen(onSkillListScreen) && ButtonSkip.click(game.imageUtils, sourceBitmap = sourceBitmap)) {
            MessageLog.i(TAG, "[MISC] Clicked skip button.")
            return true
        } else if (!BotService.isRunning) {
            MessageLog.v(TAG, "\n[END] BotService is not running. Exiting now...")
            throw InterruptedException()
        } else {
            MessageLog.i(TAG, "[MISC] Did not detect any popups or the Crane Game on the screen. Moving on...")
        }

        return false
    }

    private fun recordMiscNextOrBack(nextNow: Boolean) {
        bMiscStepTakenLastTick = true
        miscNextBackSwaps = miscNextBackSwapStreak(miscNextBackSwaps, lastMiscStepWasNext, nextNow)
        lastMiscStepWasNext = nextNow
        if (miscNextBackSwaps >= maxMiscNextBackSwaps) {
            game.imageUtils.saveBitmap(filename = "misc_next_back_loop", fullRes = true)
            throw InterruptedException(
                "Bot alternated Next and Back $miscNextBackSwaps times without reaching a known screen - each press undid the other. Stopping. " +
                    "A screenshot was saved to the temp folder as misc_next_back_loop.",
            )
        }
    }

    private fun markRacingPopup(note: String) {
        racing.encounteredRacingPopup = true
        racing.racingPopupNote = note
        racingPopupTurn.closed(dateReadThisTurn = bHasCheckedDateThisTurn)
    }

    /**
     * Handles all main screen logic including daily updates, racing decisions, and training.
     *
     * This is the primary decision-making function that determines what action the bot
     * should take when at the main screen. It handles date changes, aptitude/fan updates,
     * race detection, mood recovery, and training.
     *
     * @return True if the main screen was detected and handled, false otherwise.
     */
    open fun handleMainScreen(): Boolean {
        if (!checkMainScreen()) {
            return false
        }

        if (!bCareerScenarioChecked) {
            bCareerScenarioChecked = true
            if (!game.careerScenarioPicked && !checkReEnteredCareerScenario()) {
                bCareerScenarioChecked = false
                return false
            }
        }

        val dayBeforeHook = date.day
        val observedBeforeHook = date.dayObserved
        bPreHookDateReadFresh = false
        // Scenario-specific pre-update hook.
        onBeforeMainScreenUpdate()
        if (preHookObservedDateChange(dayBeforeHook, observedBeforeHook, date.day, date.dayObserved)) {
            pendingPreUpdateDateChange = true
        }

        // The hook above may have left the main screen (e.g. a misfired Trackblazer shop entry): bail out rather than run updateDate() against the
        // wrong UI, where date-OCR offsets can fall outside the bitmap ("y must be >= 0").
        if (!checkMainScreen()) {
            MessageLog.w(TAG, "[WARN] handleMainScreen:: After onBeforeMainScreenUpdate, bot is no longer on the main screen. Bailing out so the main loop can re-detect.")
            return false
        }

        // Perform first-time setup of loading the user's race agenda if needed.
        racing.loadUserRaceAgenda()

        val sourceBitmap = game.imageUtils.getSourceBitmap()

        // Operations to be done every time the date changes.
        // Skip if we've already checked the date this turn and no game-advancing action was taken.
        if (!bHasCheckedDateThisTurn) {
            val preHookFresh = bPreHookDateReadFresh
            val preHookDayExact = date.lastUpdateDayExact
            val preHookDay = date.day
            bPreHookDateReadFresh = false
            val preHookChanged = pendingPreUpdateDateChange
            pendingPreUpdateDateChange = false
            val dateChanged =
                if (shouldSkipFollowUpDateRead(preHookFresh, preHookDayExact, date.dayObserved)) {
                    false
                } else {
                    updateDate()
                }
            preserveFreshPreHookDateRead(date, preHookFresh, preHookDayExact, preHookDay)
            if (watchSameTurn(sourceBitmap)) return true
            val effectiveDateChanged = dateChanged || preHookChanged
            val newTurn = effectiveDateChanged || !trainee.bHasUpdatedStats
            racing.encounteredRacingPopup = racingPopupTurn.armedAfterDateRead(newTurn, racing.encounteredRacingPopup)
            if (newTurn) {
                val dateChanged = effectiveDateChanged
                // Reset common daily flags.
                racing.raceRepeatWarningCheck = false
                racing.fanRequirementDeferred = false
                bHasTriedCheckingFansToday = false
                bHasCheckedForMaidenRaceToday = false
                // The flag only short-circuits re-checks within one recovery sequence; reset it so a fresh icon detection runs every turn.
                recreationDateCompleted = false
                recreationAttemptFailedThisTurn = false

                // Advance turn epoch and reset scenario-specific daily flags.
                advanceTurnEpoch()
                resetDailyFlags()

                // Perform parallel turn-start updates (stats, mood, energy, fans, etc.).
                performTurnStartUpdates(sourceBitmap)

                // Opens this turn's Decision Report window; emit() flushes it after the action executes.
                decisionTracer?.startTurn(
                    date = date,
                    trainee = trainee,
                    settings = DecisionTracer.SettingsSnapshot().add("Mood Floor", moodFloor),
                )

                // The CareerState build latch is rearmed from the action-completion lifecycle (see executeAction), not here, so a turn still snapshots when
                // date OCR failed and the tracer opened no window.
                careerStateLatch.markTracerWindowOpened()

                // Debug build or Debug Mode: one labeled positive fixture per new turn for the offline replay corpus.
                if ((com.steve1316.uma_android_automation.BuildConfig.DEBUG || game.debugMode) && dateChanged) {
                    game.imageUtils.saveFixture(
                        "turn_t${date.day}",
                        sourceBitmap,
                        mapOf(
                            "scenario" to game.scenario,
                            "trainee" to trainee.name,
                            "turn" to date.day,
                            "date" to date.toString(),
                            "spd" to trainee.stats.speed,
                            "sta" to trainee.stats.stamina,
                            "pwr" to trainee.stats.power,
                            "grt" to trainee.stats.guts,
                            "wit" to trainee.stats.wit,
                            "energy" to trainee.energy,
                            "mood" to trainee.mood.name,
                            "fans" to trainee.fans,
                            "skillPts" to trainee.skillPoints,
                        ),
                    )
                }

                // Scenario-specific post-update hook.
                onAfterTurnStartUpdates()
            } else {
                // A date the reader cannot see change (Grand Concert pre-debut reads every turn as 12) skips the turn-start updates, which left the
                // energy that the failure-chance cross-check reads at its first value.
                trainee.updateEnergy(game.imageUtils)
            }

            // Since we're at the main screen, we don't need to worry about this
            // flag anymore since we will update our aptitudes here if needed.
            trainee.bTemporaryRunningStyleAptitudesUpdated = false

            if (!trainee.bHasUpdatedAptitudes) {
                openAptitudesDialog()
                if (tryHandleAllDialogs()) return true
            }

            val bIsScheduledRaceDayInitial = LabelScheduledRace.check(game.imageUtils, sourceBitmap = sourceBitmap)
            val bIsMandatoryRaceDayInitial = IconRaceDayRibbon.check(game.imageUtils, sourceBitmap = sourceBitmap)

            cachedScheduledRaceDay = bIsScheduledRaceDayInitial
            cachedMandatoryRaceDay = bIsMandatoryRaceDayInitial
            // Not folded into cachedMandatoryRaceDay: the goal ribbon persists for any active objective and must never reach decideNextAction's forced-RACE branch.
            cachedGoalRibbonDay = IconGoalRibbon.check(game.imageUtils, sourceBitmap = sourceBitmap)

            if (!date.bIsFinaleSeason && !bIsMandatoryRaceDayInitial && !bIsScheduledRaceDayInitial && bNeedToCheckFans && !bHasTriedCheckingFansToday) {
                openFansDialog()
                if (tryHandleAllDialogs()) return true
            }

            // Mark that we've checked the date this turn.
            bHasCheckedDateThisTurn = true
        }

        // Perform global checks (skill point check, stop at date, finals stop).
        // These can throw CampaignBreakpointException or InterruptedException to stop the bot.
        if (performGlobalChecks()) {
            return true
        }

        // Compute the estimated overall rank, then print the trainee info after all turn-start updates and potential fan count updates.
        updateEstimatedRank()
        trainee.logInfo()

        Racing.exactObservedTurnForStallBudget(date.dayObserved, date.lastUpdateDayExact, date.day)?.let { exactTurn ->
            runCatching { Racing.clearStallRestartBudgetIfTurnAdvanced(game.myContext, exactTurn) }
            racing.retryBudget.onTurn(exactTurn)
        }
        runCatching { racing.clearActiveRaceAttempt() }

        setFastSkipIfOff("main screen")

        // Scenario-specific main screen entry hook (e.g. for item usage).
        onMainScreenEntry()

        // Snapshot the pre-decision state once per turn, after all state-changing prep. It shares the decision_trace gate so both streams record
        // together and stay joinable by seq. Non-fatal: it must never change the decision.
        if (factualCorpusEnabled && careerStateLatch.shouldBuild()) {
            // currentTurnSeq stays null until the build succeeds, so a swallowed build leaves the trace without a seq rather than a stale one; the
            // counter still advances so seq N is never reused.
            val seq = careerStateSeq.allocate()
            try {
                val careerState = buildCareerState()
                shadowCareerState = careerState
                // Retain the seq before the append so a later serialize/append failure still leaves the trace correctly stamped.
                careerStateSeq.retain(seq)
                appendCareerState(careerState, seq)
                // Debug gate keeps corpus-only runs free of per-turn log noise.
                if (debugDiagnosticsEnabled) compareCareerStateToTracer(careerState)
            } catch (e: Exception) {
                // Swallowed so a snapshot/compare fault cannot stop or alter the turn.
                Log.e(TAG, "[CAREER_STATE] shadow snapshot failed (ignored): ${e.message}")
            }
        }

        publishTurnStatus()

        // Cleared so a completed-race fact from a prior turn can never attach to this turn's trace.
        pendingEnteredRace.clear()

        // Decision-making process.
        val action = decideNextAction()
        // Reuse the cached value: nothing since performTurnStartUpdates() could have changed scheduled-race status.
        val actionExecuted = executeAction(action, cachedScheduledRaceDay)
        // Flushed after the action so selections recorded inside executeAction land in the block; emit() is idempotent per turn.
        decisionTracer?.emit()
        return actionExecuted
    }

    private fun publishTurnStatus() {
        val (year, label) = StatusBoard.dateLabels(date.year.longName, date.phase.name, date.month.name, date.day, game.scenario)
        val stats = listOf(trainee.stats.speed, trainee.stats.stamina, trainee.stats.power, trainee.stats.guts, trainee.stats.wit)
        StatusBoard.careerTurn(trainee.name.ifEmpty { null }, game.scenario, year, label, date.day, stats, trainee.energy, trainee.mood.name)
        ProgressNotification.refresh()
    }

        /** Mirrors the UmaTools calculator (an approximation of the game's unpublished formula), so it is labeled "Est." wherever shown. */
    fun updateEstimatedRank() {
        if (!hasCompleteStatsForRankEstimate(
                trainee.bHasUpdatedStats,
                trainee.stats.speed,
                trainee.stats.stamina,
                trainee.stats.power,
                trainee.stats.guts,
                trainee.stats.wit,
            )
        ) {
            trainee.estimatedRank = null
            return
        }
        val aptitudes =
            RankAptitudes(
                sprint = trainee.trackDistanceAptitudes[TrackDistance.SPRINT]?.name ?: "G",
                mile = trainee.trackDistanceAptitudes[TrackDistance.MILE]?.name ?: "G",
                medium = trainee.trackDistanceAptitudes[TrackDistance.MEDIUM]?.name ?: "G",
                long = trainee.trackDistanceAptitudes[TrackDistance.LONG]?.name ?: "G",
                front = trainee.runningStyleAptitudes[RunningStyle.FRONT_RUNNER]?.name ?: "G",
                pace = trainee.runningStyleAptitudes[RunningStyle.PACE_CHASER]?.name ?: "G",
                late = trainee.runningStyleAptitudes[RunningStyle.LATE_SURGER]?.name ?: "G",
                end = trainee.runningStyleAptitudes[RunningStyle.END_CLOSER]?.name ?: "G",
            )
        val skillInputs =
            trainee.ownedSkillNames.toList().mapNotNull { skillName ->
                val data = game.skillDatabase.getSkillData(skillName) ?: return@mapNotNull null
                SkillScoreInput(data.evalPt, SkillDatabase.rankCheckType(data))
            }
        trainee.estimatedRank =
            estimateRank(
                trainee.stats.speed,
                trainee.stats.stamina,
                trainee.stats.power,
                trainee.stats.guts,
                trainee.stats.wit,
                skillInputs,
                aptitudes,
                trainee.uniqueSkillLevel,
            )
    }

    /**
     * Performs parallel turn-start updates for stats, skill points, mood, energy, and racing requirements.
     *
     * @param sourceBitmap Current screen bitmap.
     */
    open fun performTurnStartUpdates(sourceBitmap: Bitmap) {
        // Update the fan count class every time we're at the main screen.
        val fanCountClass: FanCountClass? = getFanCountClass(sourceBitmap)
        if (fanCountClass != null) {
            trainee.fanCountClass = fanCountClass
        }

        val skillPointsLocation = LabelStatTableHeaderSkillPoints.findImageWithBitmap(game.imageUtils, sourceBitmap = sourceBitmap)

        if (!BotService.isRunning) {
            return
        }

        // Use CountDownLatch to run the operations in parallel.
        // 1 racingRequirements (skipped during summer) + 5 stats + 1 skill points + 1 mood + 1 energy = 9 (or 8) threads.
        val latch = if (date.isSummer() && !(racing.skipSummerTrainingForAgenda && racing.enableUserInGameRaceAgenda)) CountDownLatch(8) else CountDownLatch(9)

        MessageLog.disableOutput = true

        // Threads 1-5: Update stats.
        trainee.updateStats(game.imageUtils, sourceBitmap, skillPointsLocation, latch)

        // Thread 6: Update skill points.
        Thread {
            try {
                trainee.updateSkillPoints(game.imageUtils, sourceBitmap, skillPointsLocation)
            } catch (e: Exception) {
                MessageLog.e(TAG, "[ERROR] performTurnStartUpdates:: Error in updateSkillPoints thread: ${e.stackTraceToString()}")
            } finally {
                latch.countDown()
            }
        }.apply { isDaemon = true }.start()

        // Thread 7: Update mood.
        Thread {
            try {
                trainee.updateMood(game.imageUtils, sourceBitmap)
            } catch (e: Exception) {
                MessageLog.e(TAG, "[ERROR] performTurnStartUpdates:: Error in updateMood thread: ${e.stackTraceToString()}")
            } finally {
                latch.countDown()
            }
        }.apply { isDaemon = true }.start()

        // Thread 8: Update racing requirements.
        if (!date.isSummer() || (racing.skipSummerTrainingForAgenda && racing.enableUserInGameRaceAgenda)) {
            Thread {
                try {
                    racing.checkRacingRequirements(sourceBitmap)
                } catch (e: Exception) {
                    MessageLog.e(TAG, "[ERROR] performTurnStartUpdates:: Error in checkRacingRequirements thread: ${e.stackTraceToString()}")
                } finally {
                    latch.countDown()
                }
            }.apply { isDaemon = true }.start()
        }

        // Thread 9: Update energy.
        Thread {
            try {
                trainee.updateEnergy(game.imageUtils)
            } catch (e: Exception) {
                MessageLog.e(TAG, "[ERROR] performTurnStartUpdates:: Error in updateEnergy thread: ${e.stackTraceToString()}")
            } finally {
                latch.countDown()
            }
        }.apply { isDaemon = true }.start()

        // Wait for all threads to complete.
        // 5s is the worst-case bound for the parallel update set (5 stat OCRs + skill points + mood +
        // racing reqs + energy on a single bitmap typically completes in well under 2 s on a healthy
        // device). The previous 10s timeout served only to bound a hung thread - narrowing it to 5s
        // halves the worst-case turn-start stall when something genuinely doesn't decrement the latch
        // (e.g. an OCR thread stuck inside Tesseract). On timeout the bot logs and proceeds with stale
        // values for one turn rather than crashing.
        try {
            latch.await(5, TimeUnit.SECONDS)
        } catch (_: InterruptedException) {
            MessageLog.e(TAG, "[ERROR] performTurnStartUpdates:: Date change operations threads timed out.")
        } finally {
            MessageLog.disableOutput = false
        }
    }

    /**
     * Performs global bot checks such as skill point thresholds and target date stops.
     *
     * @return True if a check was handled, false otherwise.
     */
    open fun performGlobalChecks(): Boolean {
        val highWaterPlanEnabled = skillPlan.skillPlans[PLAN_SKILL_POINT_CHECK]?.bIsEnabled ?: false
        val effectiveThreshold =
            effectiveHighWaterThreshold(
                globalThreshold = skillPointsRequired,
                scenario = game.scenario,
                day = date.day,
                velocityRampEnabled = skillPlan.grandmastersMidCareerVelocityRamp,
                highWaterPlanEnabled = highWaterPlanEnabled,
                midCareerVelocityRampComplete = gmVelocityRampComplete,
            )

        // Owned here because the flag is this instance's mutable state; decideSkillCheck only reads the resulting value.
        if (trainee.skillPoints < effectiveThreshold) {
            bHasHandledSkillPointCheck = false
            skillPointCheckAttempts = 0
            heldGoldCost = null
        }
        if (shouldRearmHighWater(bHasHandledSkillPointCheck, heldGoldCost, heldGoldAtSkillPoints, trainee.skillPoints)) {
            MessageLog.i(TAG, "[SKILLS] Skill Points ${trainee.skillPoints} now cover the held Grand Concert gold ($heldGoldCost SP). Re-arming the skill point check.")
            bHasHandledSkillPointCheck = false
            heldGoldCost = null
        } else if (shouldRearmAtCareerEnd(bHasHandledSkillPointCheck, heldGoldCost, GrandConcertScenario.matches(game.scenario), date.day)) {
            MessageLog.i(TAG, "[SKILLS] Last turn with a Grand Concert gold still held ($heldGoldCost SP). Re-arming the skill point check for the Finals.")
            bHasHandledSkillPointCheck = false
            heldGoldCost = null
        } else if (
            shouldRearmGrandmastersVelocityRamp(
                alreadyHandledHighWater = bHasHandledSkillPointCheck,
                scenario = game.scenario,
                day = date.day,
                lastRampCheckDay = gmVelocityRampLastCheckDay,
                rampComplete = gmVelocityRampComplete,
                skillPoints = trainee.skillPoints,
                highWaterThreshold = effectiveThreshold,
                velocityRampEnabled = skillPlan.grandmastersMidCareerVelocityRamp,
            )
        ) {
            MessageLog.i(TAG, "[SKILLS] Grandmasters mid-career velocity ramp incomplete (last check day $gmVelocityRampLastCheckDay). Re-arming skill point check on day ${date.day}.")
            bHasHandledSkillPointCheck = false
        }

        // The two adaptive-only trigger inputs. Everything defaults inert (manual mode, rank objective, disabled plan, OCR failure, finals adjacency).
        val adaptive = resolvedSkillThreshold.mode == SkillSpendMode.ADAPTIVE
        produceGoalSnapshotIfDue(adaptive)
        val critical = computeCriticalRace(adaptive)
        val longGoal = computeLongGoalRecovery()
        val affordableCandidate =
            if (adaptive && skillSpendObjective.allowsPlannedSkillAffordable()) {
                val planNames = skillPlan.skillPlans[PLAN_SKILL_POINT_CHECK]?.skillNames ?: emptyList()
                plannedSkillEvidence.affordableCandidate(planNames, trainee.skillPoints)
            } else {
                null
            }

        val suppressGmHighWater =
            shouldSuppressGrandmastersHighWater(
                scenario = game.scenario,
                day = date.day,
                careerCompletePlanEnabled = skillPlan.skillPlans[PLAN_CAREER_COMPLETE]?.bIsEnabled == true,
                midCareerVelocityRampComplete = gmVelocityRampComplete,
                velocityRampEnabled = skillPlan.grandmastersMidCareerVelocityRamp,
            )

        // Pure decision: navigation, the Main-screen confirmation, the attempt counters and the flags all stay below.
        val skillCheck: SkillCheckDecision =
            decideSkillCheck(
                skillPoints = trainee.skillPoints,
                highWaterThreshold = effectiveThreshold,
                enableSkillPointCheck = enableSkillPointCheck,
                highWaterPlanEnabled = highWaterPlanEnabled,
                alreadyHandledHighWater = bHasHandledSkillPointCheck,
                day = date.day,
                preFinalsPlanEnabled = skillPlan.skillPlans[PLAN_PRE_FINALS]?.bIsEnabled ?: false,
                alreadyHandledPreFinals = bHasHandledPreFinalsCheck,
                criticalRaceDue = critical != null,
                affordableSkillDue = affordableCandidate != null,
                longGoalRecoveryDue = longGoal != null,
                suppressHighWaterPlan = suppressGmHighWater,
            )

        // Handled/re-arm bookkeeping differs per trigger, so each gets its own branch instead of piggybacking on the high-water flags.
        if (skillCheck.action == SkillCheckAction.RUN_PLAN && skillCheck.trigger == SkillCheckTrigger.LONG_GOAL_RECOVERY && longGoal != null) {
            if (!checkMainScreen()) {
                MessageLog.i(TAG, "[SKILLS] Skipping the long-goal recovery session for now - not confirmed on the Main screen.")
                return false
            }
            MessageLog.i(
                TAG,
                "[SKILLS] Goal race '${longGoal.raceName}' (${longGoal.distanceMeters}m) in ${longGoal.turnsUntil} turn(s) with no recovery skill owned. Buying one before it...",
            )
            activeTriggerContext =
                SkillTriggerContext(
                    trigger = SkillCheckTrigger.LONG_GOAL_RECOVERY,
                    criticalRace = longGoal.raceName,
                    criticalRaceSource = "goal_chain",
                    turnsUntilRace = longGoal.turnsUntil,
                )
            ButtonSkills.click(game.imageUtils)
            game.wait(1.0)
            val handled = handleSkillListScreen(PLAN_SKILL_POINT_CHECK, SkillCheckTrigger.LONG_GOAL_RECOVERY)
            activeTriggerContext = null
            if (handled) {
                handledCriticalRaceTurns.add(longGoal.goalTurn)
            } else {
                MessageLog.w(TAG, "[WARN] performGlobalChecks:: Long-goal recovery session did not complete.")
            }
            return true
        }
        if (skillCheck.action == SkillCheckAction.RUN_PLAN && skillCheck.trigger == SkillCheckTrigger.CRITICAL_RACE && critical != null) {
            if (!checkMainScreen()) {
                MessageLog.i(TAG, "[SKILLS] Skipping the critical-race skill session for now - not confirmed on the Main screen.")
                return false
            }
            MessageLog.i(TAG, "[SKILLS] Critical race '${critical.raceName}' in ${critical.turnsUntil} turn(s) (${critical.source}). Spending before it...")
            activeTriggerContext =
                SkillTriggerContext(
                    trigger = SkillCheckTrigger.CRITICAL_RACE,
                    criticalRace = critical.raceName,
                    criticalRaceSource = critical.source,
                    turnsUntilRace = critical.turnsUntil,
                )
            ButtonSkills.click(game.imageUtils)
            game.wait(1.0)
            val handled = handleSkillListScreen(PLAN_SKILL_POINT_CHECK, SkillCheckTrigger.CRITICAL_RACE)
            activeTriggerContext = null
            if (handled) {
                // Any handled session (completed or aborted for this trigger) covers this race turn so the same turn does not re-open Skills in a loop.
                handledCriticalRaceTurns.add(critical.raceTurn)
            } else {
                MessageLog.w(TAG, "[WARN] performGlobalChecks:: Critical-race skill session did not complete.")
            }
            return true
        }
        if (skillCheck.action == SkillCheckAction.RUN_PLAN && skillCheck.trigger == SkillCheckTrigger.PLANNED_SKILL_AFFORDABLE && affordableCandidate != null) {
            if (!checkMainScreen()) {
                MessageLog.i(TAG, "[SKILLS] Skipping the planned-skill session for now - not confirmed on the Main screen.")
                return false
            }
            val (skillName, observedPrice) = affordableCandidate
            MessageLog.i(TAG, "[SKILLS] Planned skill '$skillName' affordable at observed $observedPrice SP (have ${trainee.skillPoints}). Locking it in...")
            // Arms on the firing itself, so even an aborted or no-buy session cannot re-fire until SP grows: the bound on repeated opens.
            plannedSkillEvidence.markAffordableFired(trainee.skillPoints)
            activeTriggerContext =
                SkillTriggerContext(
                    trigger = SkillCheckTrigger.PLANNED_SKILL_AFFORDABLE,
                    plannedSkill = skillName,
                    plannedSkillObservedPrice = observedPrice,
                )
            ButtonSkills.click(game.imageUtils)
            game.wait(1.0)
            handleSkillListScreen(PLAN_SKILL_POINT_CHECK, SkillCheckTrigger.PLANNED_SKILL_AFFORDABLE)
            activeTriggerContext = null
            return true
        }

        // Now check if we need to handle skills before finals.
        if (skillCheck.action == SkillCheckAction.RUN_PLAN && skillCheck.trigger == SkillCheckTrigger.SCENARIO_FINALS) {
            val skillPointsBeforeSession: Int = trainee.skillPoints
            ButtonSkills.click(game.imageUtils)
            game.wait(1.0)
            // Plan name stays null so start() resolves it from the screen; only the trigger is threaded through, for telemetry.
            if (!handleSkillListScreen(trigger = SkillCheckTrigger.SCENARIO_FINALS)) {
                preFinalsCheckAttempts++
                if (preFinalsCheckAttempts >= preFinalsCheckMaxAttempts) {
                    MessageLog.w(
                        TAG,
                        "[WARN] performGlobalChecks:: Pre-Finals skill purchase exhausted max attempts ($preFinalsCheckMaxAttempts). Marking it handled for this run so execution can continue.",
                    )
                    bHasHandledPreFinalsCheck = true
                } else {
                    MessageLog.w(
                        TAG,
                        "[WARN] performGlobalChecks:: handleSkillList() for Pre-Finals failed (attempt $preFinalsCheckAttempts/$preFinalsCheckMaxAttempts). Will retry next turn...",
                    )
                }
                return false
            }
            bHasHandledPreFinalsCheck = true
            preFinalsCheckAttempts = 0
            heldGoldCost = skillPlan.sessionHeldGoldCost
            heldGoldAtSkillPoints = skillPointsBeforeSession
            return true
        }

        // The confirmation gates BOTH branches: an unconfirmed reading must not open the skill screen, and must not throw the breakpoint either (with
        // the plan disabled a bad read would kill a healthy run). It only re-reads once the trigger fired; an unconfirmed turn falls through to the stop
        // checks below.
        if (skillCheck.trigger == SkillCheckTrigger.HIGH_WATER && confirmHighWaterCrossing(effectiveThreshold)) {
            if (skillCheck.action == SkillCheckAction.RUN_PLAN) {
                // Ensure we are actually at the Main screen before attempting to navigate.
                // If not, we skip the skill purchase for now and retry on the next turn.
                if (checkMainScreen()) {
                    MessageLog.i(TAG, "[SKILLS] Beginning process to purchase skills...")
                    val skillPointsBeforeSession: Int = trainee.skillPoints
                    ButtonSkills.click(game.imageUtils)
                    game.wait(1.0)
                    // A cancelled check may not report a chain count. Start its cooldown independently of ownership.
                    val gmRampCheck = GrandmastersScenario.matches(game.scenario) && skillPlan.grandmastersMidCareerVelocityRamp && date.day in 1..PRE_FINALS_DAY
                    if (gmRampCheck) gmVelocityRampLastCheckDay = date.day
                    if (!handleSkillListScreen(PLAN_SKILL_POINT_CHECK, SkillCheckTrigger.HIGH_WATER)) {
                        skillPointCheckAttempts++
                        if (skillPointCheckAttempts >= skillPointCheckMaxAttempts) {
                            MessageLog.w(
                                TAG,
                                "[WARN] performGlobalChecks:: Skill Point Check exhausted max attempts ($skillPointCheckMaxAttempts). Marking it handled for this run so execution can continue.",
                            )
                            bHasHandledSkillPointCheck = true
                        } else {
                            MessageLog.e(
                                TAG,
                                "[ERROR] performGlobalChecks:: Failed to handle Skill Point Check (attempt $skillPointCheckAttempts/$skillPointCheckMaxAttempts). Will retry next turn...",
                            )
                        }
                        return true
                    }
                    bHasHandledSkillPointCheck = true
                    skillPointCheckAttempts = 0
                    heldGoldCost = skillPlan.sessionHeldGoldCost
                    heldGoldAtSkillPoints = skillPointsBeforeSession
                    if (gmRampCheck) {
                        val ownedChains = skillPlan.sessionGmVelocityChainsOwned
                        if (ownedChains != null) {
                            if (ownedChains >= SkillPlan.GRANDMASTERS_MID_CAREER_VELOCITY_TARGET && !skillPlan.sessionGmHasPendingNonVelocityPlan) {
                                gmVelocityRampComplete = true
                                MessageLog.i(TAG, "[SKILLS] Grandmasters mid-career velocity ramp reached $ownedChains/${SkillPlan.GRANDMASTERS_MID_CAREER_VELOCITY_TARGET}; suppressing further mid-career HIGH_WATER checks.")
                            }
                        }
                    }
                    return true
                } else {
                    MessageLog.i(TAG, "[SKILLS] Skipping skill purchase check for now since we are not confirmed to be sitting on the Main screen.")
                }
            } else {
                throw CampaignBreakpointException("Bot reached skill point check threshold. Stopping bot...")
            }
        }

        checkConfiguredTurnStops(dateReadFresh = date.lastUpdateSucceeded)

        return false
    }

    /** Enforces Stop before Finals and Stop at Date from both the Main screen and mandatory race days, requiring a fresh date read. */
    internal fun checkConfiguredTurnStops(dateReadFresh: Boolean = date.lastUpdateSucceeded) {
        if (!dateReadFresh) return

        if (checkFinalsStop(dateReadFresh)) {
            StartModule.queueStopKey = "STOP_BEFORE_FINALS"
            StartModule.queueStopTurn = date.day.takeIf { date.lastUpdateDayExact }
            StartModule.queueStopReason = game.notificationMessage
            StartModule.queueStopRequested = true
            throw InterruptedException(game.notificationMessage)
        }

        if (checkStopAtDate(dateReadFresh)) {
            StartModule.queueStopKey = "STOP_AT_DATE"
            StartModule.queueStopTurn = date.day.takeIf { date.lastUpdateDayExact }
            StartModule.queueStopReason = game.notificationMessage
            StartModule.queueStopRequested = true
            throw InterruptedException(game.notificationMessage)
        }
    }

    /**
     * Runs the same scenario-detection, career-observation, date-stop, and mandatory-race-stop
     * checks as [process]'s mandatory-race branch for scenarios with standalone special race days
     * (Grandmasters GR/WBC/SWBC) that bypass [checkMandatoryRacePrepScreen].
     */
    protected fun runSpecialRacePreChecks() {
        val outcome =
            evaluateSpecialRacePreChecks(
                enableStopBeforeFinals = enableStopBeforeFinals,
                enableStopAtDate = enableStopAtDate,
                enableStopOnMandatoryRace = racing.enableStopOnMandatoryRace,
                isFinaleSeason = date.bIsFinaleSeason,
                dayAlreadyObserved = date.dayObserved,
                onCheckScenario = { checkRaceDayCareerScenario() },
                onMarkCareerObserved = { careerScreenObservedThisTask = true },
                onResetTurnFlags = {
                    bHasCheckedDateThisTurn = false
                },
                onTryUpdateDate = {
                    val priorExact = date.lastUpdateDayExact
                    if (!updateDate(isOnMainScreen = false)) {
                        date.lastUpdateDayExact = priorExact
                    }
                },
                readDateFresh = { specialRaceDateIsFresh(date.lastUpdateSucceeded, date.dayObserved, date.lastUpdateDayExact) },
                onCheckFinalsStop = { fresh -> checkFinalsStop(fresh) },
                onCheckStopAtDate = { fresh -> checkStopAtDate(fresh) },
            )
        when (outcome) {
            SpecialRacePreCheckOutcome.STOP_BEFORE_FINALS -> {
                StartModule.queueStopKey = "STOP_BEFORE_FINALS"
                StartModule.queueStopTurn = date.day.takeIf { date.lastUpdateDayExact }
                StartModule.queueStopReason = game.notificationMessage
                StartModule.queueStopRequested = true
                throw InterruptedException(game.notificationMessage)
            }
            SpecialRacePreCheckOutcome.STOP_AT_DATE -> {
                StartModule.queueStopKey = "STOP_AT_DATE"
                StartModule.queueStopTurn = date.day.takeIf { date.lastUpdateDayExact }
                StartModule.queueStopReason = game.notificationMessage
                StartModule.queueStopRequested = true
                throw InterruptedException(game.notificationMessage)
            }
            SpecialRacePreCheckOutcome.STOP_ON_MANDATORY_RACE -> {
                racing.detectedMandatoryRaceCheck = true
                throw CampaignBreakpointException("Mandatory race detected. Stopping bot...")
            }
            SpecialRacePreCheckOutcome.PROCEED -> Unit
        }
    }

    /** At most once per `date.day`, and only when the critical-race gate is open. Racing's own goal read is not consumed: it refreshes after this
     * runs and can skip turns, handing the skill check stale data. The goal-text OCR runs only when the countdown reads 1-2 turns. */
    private fun produceGoalSnapshotIfDue(adaptive: Boolean) {
        val gateOpen =
            adaptive &&
                skillSpendObjective.allowsCriticalRace() &&
                date.day < PRE_FINALS_DAY - 1
        if (!gateOpen || currentGoalSnapshot?.turn == date.day) return

        val turnsRemaining = game.imageUtils.determineTurnsRemainingBeforeNextGoal()
        StatusBoard.goal(date.day, turnsRemaining)
        currentGoalSnapshot =
            if (turnsRemaining < 0) {
                // OCR failed: inert for the whole turn, never a guess.
                GoalDeadlineSnapshot(date.day, null, null, GoalKind.UNKNOWN, null)
            } else if (turnsRemaining !in CRITICAL_RACE_MIN_TURNS..CRITICAL_RACE_MAX_TURNS) {
                GoalDeadlineSnapshot(date.day, turnsRemaining, null, GoalKind.UNKNOWN, null)
            } else {
                val text = game.imageUtils.getGoalText()
                val (kind, raceName) = classifyGoalText(text, goalRaceNameCandidates)
                if (kind == GoalKind.RACE) {
                    MessageLog.i(TAG, "[SKILLS] Critical race '$raceName' in $turnsRemaining turn(s) from goal OCR.")
                    StatusBoard.goal(date.day, turnsRemaining, name = raceName)
                }
                GoalDeadlineSnapshot(date.day, turnsRemaining, text, kind, raceName)
            }
    }

    /** The mandatory goal-OCR arm wins over the planned-race arm; they share [handledCriticalRaceTurns], so no race turn fires twice. */
    private fun computeCriticalRace(adaptive: Boolean): CriticalRaceDue? {
        if (!adaptive || !skillSpendObjective.allowsCriticalRace()) return null
        if (date.day >= PRE_FINALS_DAY - 1) return null
        if (trainee.skillPoints < MIN_CRITICAL_SPEND) return null

        val snapshot = currentGoalSnapshot?.takeIf { it.turn == date.day }
        val goalRaceName = if (snapshot != null && snapshot.kind == GoalKind.RACE) snapshot.raceName else null
        return selectUnhandledCriticalRace(
            day = date.day,
            goalRaceName = goalRaceName,
            goalTurnsRemaining = snapshot?.turnsRemaining,
            plannedRaces = racing.plannedRacesForTriggers.map { CriticalRaceCandidate(it.raceName, it.turnNumber) },
            handledTurns = handledCriticalRaceTurns,
        )
    }

    /** Manual and Adaptive alike, from the goal-chain facts (no OCR). The owned check reads tracked skills only; the session re-checks on screen. */
    private fun computeLongGoalRecovery(): LongGoalRace? {
        if (trainee.skillPoints < MIN_CRITICAL_SPEND) return null
        val race = longGoalRecoveryRace(goalChainFacts, trainee.name, date.day, game.scenario == "Trackblazer") ?: return null
        if (race.goalTurn in handledCriticalRaceTurns) return null
        if (
            shouldSkipLongGoalRecoveryForStamina(
                scenario = game.scenario,
                distanceMeters = race.distanceMeters,
                stamina = trainee.stats.stamina,
                guts = trainee.stats.guts,
            )
        ) {
            return null
        }
        if (skillPlan.ownsUsableRecovery(trainee.ownedSkillNames)) return null
        return race
    }

    /**
     * Decides the next action to take based on the current trainee and game state.
     *
     * @return The decided [MainScreenAction].
     */
    open fun decideNextAction(): MainScreenAction {
        racing.fanRequirementDeferred = false
        // DecisionTracer: accumulate ruled-out alternatives down the priority cascade and record the chosen action where it wins.
        val tracerRejected = mutableListOf<DecisionTracer.RejectedAlternative>()

        fun choose(action: MainScreenAction, reason: String): MainScreenAction {
            decisionTracer?.recordActionChoice(action, reason, tracerRejected.toList())
            return action
        }

        // Use the cached race-day flags from handleMainScreen. The bitmap is captured lazily: only the late branches (checkInjury, shouldRecoverMood)
        // use it, so earlier fast paths skip the MediaProjection cost (~50-150 ms). Mandatory is split from scheduled so a pinned recreation outing can
        // sit between them: shouldDoRecreationToday is a settings-only no-op while the dating schedule is disabled.
        if (cachedMandatoryRaceDay) {
            return choose(MainScreenAction.RACE, "mandatory race day")
        }

        // Asked at most once per decision: the Grand Concert policy logs its decision and tracks race payouts.
        val fanRaceDeferred by lazy { considerFanRaceDeferral() }

        if (racing.encounteredRacingPopup) {
            // Consume the flag at decision time so a failed race attempt does not spin on RACE turn after turn over a popup from two turns ago. Sits
            // above DATE: an open popup must be consumed before any Recreation tap can land.
            val popupForcesRace = RacingPopupTurn.forcesRace(armed = true) { fanRaceDeferred }
            racing.encounteredRacingPopup = false
            if (popupForcesRace) {
                racing.popupForcedTurn = date.day
                return choose(MainScreenAction.RACE, "a racing popup was encountered")
            }
            MessageLog.i(TAG, "[INFO] The racing popup does not force a race: the scenario fan policy deferred this turn's fan requirement.")
        }

        if (shouldDoRecreationToday()) {
            return choose(MainScreenAction.DATE, "dating schedule: pinned recreation turn ${date.day}")
        }

        if (cachedScheduledRaceDay) {
            return choose(MainScreenAction.RACE, "scheduled race day")
        }

        if (racing.enableForceRacing) {
            MessageLog.i(TAG, "[INFO] Force racing enabled - skipping all other activities and going straight to racing.")
            return choose(MainScreenAction.RACE, "force racing is enabled")
        }

        if (!bHasCheckedForMaidenRaceToday && !date.bIsPreDebut && !trainee.bHasCompletedMaidenRace) {
            MessageLog.i(TAG, "[INFO] Bot has not yet completed maiden race. Checking for valid maiden race...")
            return choose(MainScreenAction.RACE, "maiden race not yet completed")
        }

        val sourceBitmap = game.imageUtils.getSourceBitmap()

        // A mandatory requirement (fan / trophy / goal-pts) can only be met by racing, so it outranks the pre-summer prep, whose forced rest/mood turn
        // would eat the turn it needed. With no races available Racing resets the flags and the turn falls back to training.
        val isRacingRequirementActive = racing.hasFanRequirement || racing.hasTrophyRequirement || racing.hasInsufficientGoalRacePtsRequirement
        // True only when the fan-requirement arm was deferred this turn; the later extra-race eligibility gate uses it so the same fan requirement
        // cannot re-force the race it was just deferred from.
        var fanRequirementDeferredThisTurn = false
        if (isRacingRequirementActive) {
            if (fanRaceDeferred) {
                // A scenario fan policy proved enough slack to train instead of racing the fan requirement; the base never defers.
                fanRequirementDeferredThisTurn = true
                // The rest of this turn's racing reads the fan arm as off, so a race the user's settings allow is chosen by those settings.
                racing.fanRequirementDeferred = true
                MessageLog.i(TAG, "[INFO] Fan requirement deferred for a training turn by the scenario policy.")
            } else {
                MessageLog.i(TAG, "[INFO] Racing requirement is active. Bypassing health and mood checks.")
                return choose(MainScreenAction.RACE, "racing requirement active (fan/trophy/goal-pts)")
            }
        }

        if (shouldForcePreSummerPrep() && (date.year == DateYear.CLASSIC || date.year == DateYear.SENIOR) && date.month == DateMonth.JUNE && date.phase == DatePhase.LATE) {
            // An explicit mandatory plan entry or a due fan goal outranks summer prep: this forced rest once consumed the turn of a mandatory planned race
            // (Unicorn Stakes) while a 5000-fan goal was due. bFanEmergencyActive carries the previous turn's evaluation, current enough across the window.
            if (racing.hasMandatoryPlannedRaceToday() || racing.bFanEmergencyActive) {
                MessageLog.i(
                    TAG,
                    "[INFO] Skipping pre-summer prep: ${if (racing.bFanEmergencyActive) "a fan emergency is active" else "a mandatory planned race is scheduled for today"}.",
                )
            } else if (trainee.energy < 70) {
                MessageLog.i(TAG, "[INFO] Energy is low (${trainee.energy}% < 70%). Forcing rest during $date in preparation for Summer Training.")
                return choose(MainScreenAction.REST, "pre-summer prep: energy ${trainee.energy}% < 70%")
            } else if (trainee.mood < Mood.GREAT) {
                // firstTrainingCheck refuses mood recovery: train first to clear it, then recover next turn.
                if (training.firstTrainingCheck) {
                    MessageLog.i(TAG, "[INFO] Mood is ${trainee.mood} but firstTrainingCheck is active. Doing a training first to clear the flag before mood recovery can proceed.")
                    return choose(MainScreenAction.TRAIN, "pre-summer prep: train first to clear firstTrainingCheck before mood recovery")
                }
                MessageLog.i(TAG, "[INFO] Energy is sufficient (>= 70%) but Mood is not Great (${trainee.mood}). Forcing mood recovery during $date in preparation for Summer Training.")
                forcedTargetMood = Mood.GREAT
                return choose(MainScreenAction.RECOVER_MOOD, "pre-summer prep: mood ${trainee.mood} below Great")
            } else {
                MessageLog.i(TAG, "[INFO] Energy is sufficient (>= 70%) and mood is Great. Performing Wit training during $date in preparation for Summer Training.")
                bForcedWitTraining = true
                return choose(MainScreenAction.TRAIN, "pre-summer prep: forced Wit training (energy and mood sufficient)")
            }
        }

        val skipInjuryForFinals = shouldSkipInjuryCheckForFinals()
        val hasInjury =
            if (skipInjuryForFinals) {
                MessageLog.i(TAG, "[INFO] Skipping injury check due to it being the Finals.")
                false
            } else {
                checkInjury(sourceBitmap)
            }

        if (hasInjury) {
            // The next pass must re-read the date, stats and race-day flags like every executed action; without this it ran on the previous turn's date.
            // CareerState is rearmed only when the visit used the turn, so a forced tap on a disabled pill cannot yield a duplicate same-turn snapshot.
            bHasCheckedDateThisTurn = false
            careerStateLatch.armForNewTurnIf(bInfirmaryVisitUsedTurn)
            if (bInfirmaryVisitUsedTurn) {
                onInfirmaryVisitCompletedTurn()
                advanceTurnEpoch()
            }
            return choose(MainScreenAction.NONE, "injury handled; re-evaluating next tick")
        }

        if (shouldRecoverMood(sourceBitmap)) {
            return choose(MainScreenAction.RECOVER_MOOD, "mood ${trainee.mood} below floor $moodFloor")
        }
        tracerRejected.add(DecisionTracer.RejectedAlternative("RECOVER_MOOD", "mood ${trainee.mood} at/above floor $moodFloor"))

        val extraRaceEligible = racing.checkEligibilityToStartExtraRacingProcess(ignoreFanRequirement = fanRequirementDeferredThisTurn)
        // Recorded from the caller so it fires on every turn an extra race is considered: checkEligibility has early returns (Trackblazer interval,
        // fan emergency, mandatory plan) that bypass its standard-racing block, so recording inside it missed Trackblazer.
        decisionTracer?.recordRaceEligibility(
            extraRaceEligible,
            if (extraRaceEligible) "extra races can be run today" else "not eligible for an extra race this turn (see [RACE] log for the gate)",
        )
        if (extraRaceEligible) {
            MessageLog.i(TAG, "[INFO] Bot has no injuries, mood is sufficient and extra races can be run today. Setting the action to RACE.")
            return choose(MainScreenAction.RACE, "extra races can be run today")
        }
        tracerRejected.add(DecisionTracer.RejectedAlternative("RACE", "extra-race eligibility gate not met (see Race eligibility)"))

        return choose(MainScreenAction.TRAIN, "default action: no race required, no recovery needed, no extra race eligible")
    }

    /**
     * Executes the specified action.
     *
     * @param action The action to execute.
     * @param bIsScheduledRaceDay Whether it is a scheduled race day.
     * @return True if the action was executed successfully, false otherwise.
     */
    open fun executeAction(action: MainScreenAction, bIsScheduledRaceDay: Boolean): Boolean {
        bLastActionTurnAdvanced = false
        StatusBoard.action(
            when (action) {
                MainScreenAction.RACE -> "race"
                MainScreenAction.TRAIN -> "training"
                MainScreenAction.REST -> "rest"
                MainScreenAction.RECOVER_MOOD, MainScreenAction.DATE -> "recreation"
                MainScreenAction.NONE -> "other"
            },
            null,
        )
        // Force Wit Training if requested by the pre-summer logic.
        if (action == MainScreenAction.TRAIN && bForcedWitTraining) {
            MessageLog.i(TAG, "[INFO] Executing forced Wit training as requested by pre-summer logic.")
            val outcome = training.handleTrainingWithOutcome(StatName.WIT)
            bLastTrainingTurnAdvanced = outcome.turnAdvanced
            bLastActionTurnAdvanced = outcome.turnAdvanced
            bForcedWitTraining = false
            bHasCheckedDateThisTurn = false
            // Shadow-only: forced-Wit training advances to a new decision turn; rearm the CareerState build latch.
            armCareerStateForNewTurnIf(outcome.turnAdvanced)
            return true
        }

        when (action) {
            MainScreenAction.RACE -> {
                MessageLog.i(TAG, "[INFO] All checks are cleared for racing.")
                // bDidRace is true only when a race actually ran. An aborted race returns false but its fallback may train/recover and advance the turn, so
                // track advancement from both sources.
                val bDidRace = handleRaceEvents(bIsScheduledRaceDay)
                var turnAdvanced = bDidRace
                if (!bDidRace) {
                    val fallback = handleRaceEventFallback()
                    if (fallback.shouldStopForMandatoryRace) {
                        throw CampaignBreakpointException("Mandatory race detected. Stopping bot...")
                    }
                    turnAdvanced = fallback.turnAdvanced
                }
                bLastActionTurnAdvanced = turnAdvanced
                // Always re-evaluate the same turn (a failed race must pick another action); rearm CareerState only when the race or its fallback advanced it.
                bHasCheckedDateThisTurn = false
                armCareerStateForNewTurnIf(turnAdvanced)
            }

            MainScreenAction.TRAIN -> {
                MessageLog.i(TAG, "[INFO] Decision made to train.")
                val outcome = training.handleTrainingWithOutcome()
                bLastTrainingTurnAdvanced = outcome.turnAdvanced
                bLastActionTurnAdvanced = outcome.turnAdvanced
                bHasCheckedDateThisTurn = false
                armCareerStateForNewTurnIf(outcome.turnAdvanced) // shadow-only: training advances the turn
            }

            MainScreenAction.REST -> {
                // RACE/TRAIN (most turns) need no fresh screenshot here; capture only for REST/RECOVER_MOOD.
                val rested = recoverEnergy(game.imageUtils.getSourceBitmap())
                bLastActionTurnAdvanced = rested
                bHasCheckedDateThisTurn = false
                armCareerStateForNewTurnIf(rested) // shadow-only: resting advances the turn
            }

            MainScreenAction.RECOVER_MOOD -> {
                // Target the configured floor, not a hardcoded GOOD: with moodFloor=GREAT a GOOD-targeted recovery no-ops (GOOD < GOOD is false) while the
                // decision gate keeps choosing RECOVER_MOOD, a livelock that ran to the runtime cap.
                val target = forcedTargetMood ?: moodFloor
                val recovered = performMoodRecovery(game.imageUtils.getSourceBitmap(), targetMood = target)
                // Always clear so the next main-screen pass re-runs updateDate/stats and can pick another action; clearing only on success let a failed mood
                // recovery (buttons missing from a mid-transition screenshot) spin on the same screenshot forever.
                bHasCheckedDateThisTurn = false
                if (recovered) {
                    bLastActionTurnAdvanced = true
                    forcedTargetMood = null
                    // Shadow-only: a successful recovery advances the turn; a failed one re-dispatches to TRAIN, which rearms.
                    armCareerStateForNewTurn()
                } else if (trainee.mood >= Mood.GOOD) {
                    // Recovery made no progress while only a high floor (GREAT) is unmet: the floor is a preference, training is progress. Re-dispatch through
                    // executeAction so a scenario override's TRAIN handling stays in effect.
                    MessageLog.w(TAG, "[WARN] Mood recovery made no progress toward the $target floor. Training this turn instead.")
                    return executeAction(MainScreenAction.TRAIN, bIsScheduledRaceDay)
                }
            }

            MainScreenAction.DATE -> {
                MessageLog.i(TAG, "[INFO] Decision made to perform a scheduled recreation outing.")
                val started = handleRecreationDate(recoverMoodIfCompleted = false, allowFinalOuting = allowFinalOutingNow(), doDateRecreation = true)
                bLastActionTurnAdvanced = started
                if (!started) {
                    // Backing out (held final, no selectable rows) does not advance the turn; latch it or decideNextAction re-picks DATE and reopens the dialog forever.
                    recreationAttemptFailedThisTurn = true
                    MessageLog.i(TAG, "[RECREATION_DATE] Scheduled outing did not start. Deferring to the normal action flow for the rest of this turn.")
                }
                bHasCheckedDateThisTurn = false
                if (started) armCareerStateForNewTurn()
            }

            MainScreenAction.NONE -> {
                return false
            }
        }
        return true
    }

    // //////////////////////////////////////////////////////////////////////////////////////////////////
    // //////////////////////////////////////////////////////////////////////////////////////////////////

    /** The process-lifetime buffer survives across queued careers (clearing it would blank the on-screen RN log); [writePerCareerLog] slices from
     * this size so each per-career file holds only that career's lines. */
    private val careerLogStartIndex: Int = MessageLog.getMessageLogCopy().size

    /** One structured outcome line per career, greppable as `[CAREER_END]`. The game shows the SAME end screen for a clean finish and an early
     * force-end, so [result] is COMPLETE for both and `turn` is the real discriminator (a full arc ends near the scenario's last turn, URA finals = 75;
     * a Junior fan-checkpoint death lands around turn 24). `outcome=` is INCOMPLETE for a non-COMPLETE result (user stop or bot failure), FORCE_END for a
     * force-end confirmed at its source ([careerForceEnded]), and COMPLETED for the still-ambiguous rest. Fields come from memory or already-OCR'd
     * state, so building the line triggers no capture.
     *
     * `spd/sta/pwr/grt/wit/fans` come from the post-finale re-read of the Umamusume Details dialog (`ButtonDetails`, confidence lowered to 0.65 so the
     * match lands). If that re-read fails the stats fall back to the last in-career OCR and understate the finale rewards (~+40 per stat), so trust
     * `turn`/`result`; `fans` is then -1 (unknown). A stat the result screen contradicts is logged as -1 and no estRank/estScore is written. */
    override fun careerEndLedgerLine(result: TaskResult): String {
        val shownName = trainee.name.ifEmpty { SettingsHelper.getStringSetting("misc", "currentProfileName") }
        val resolvedName = shownName.ifEmpty { "unknown" }.replace(" ", "_")
        val scenarioToken = game.scenario.ifEmpty { "unknown" }.replace(" ", "_")
        val st = trainee.stats
        // For the career-end SPARKS screen: the reroll gate reads the final stats after this Campaign instance is gone.
        StartModule.lastCareerEndStats =
            mapOf(
                "Speed" to st.speed,
                "Stamina" to st.stamina,
                "Power" to st.power,
                "Guts" to st.guts,
                "Wit" to st.wit,
            )
        StartModule.lastCareerEndTrainee = resolvedName
        StartModule.lastCareerEndTraineeName = shownName.ifEmpty { null }
        // The same fingerprint and scenario the career-end record carries, so SPARKS records appended later join this exact career/arm; computed once,
        // never from settings a queued run may have changed since.
        val careerEndFp = outcomeConfigFingerprint(BuildConfig.VERSION_NAME, outcomeConfigSnapshot)
        StartModule.lastCareerEndScenario = scenarioToken
        StartModule.lastCareerEndFp = careerEndFp
        if (endedBeforeFinale(result.code, if (date.dayObserved) date.day else null)) markCareerForceEnded("ENDED_BEFORE_FINALE")
        val outcome = classifyCareerOutcome(result.code, careerForceEnded)
        StartModule.lastCareerEndOutcome = outcome
        StartModule.lastCareerEndTurn = if (date.dayObserved) date.day else null
        val nowMs = System.currentTimeMillis()
        ensurePriorCareerProgressLoaded(resolvedName, scenarioToken, nowMs)
        val totalFinaleRaces = priorFinaleRaces + finaleRaces
        val totalFinaleWins = priorFinaleWins + finaleRaces1st
        val careerResumed = !game.careerLaunched
        val (reportedFinaleRaces, reportedFinaleWins) =
            reportedFinaleCounts(totalFinaleRaces, totalFinaleWins, careerResumed, careerProgressRestored)
        StartModule.lastCareerEndResult =
            careerResultAtEnd(
                outcome,
                trainee.estimatedRank?.rankLabel,
                trainee.estimatedRank?.totalScore,
                trainee.fans,
                totalFinaleRaces,
                totalFinaleWins,
                listOf(st.speed, st.stamina, st.power, st.guts, st.wit),
                careerEndLastKnownStats,
            )
        // Bumped last, after every stash above, so the queue report attributes them to this run only.
        StartModule.lastCareerEndSeq++
        if (outcome != "INCOMPLETE") ProgressTracker.noteProgress(ProgressEvent.CAREER_END)
        val quality = classifyCareerQuality(outcome, totalFinaleRaces, totalFinaleWins)
        // The deck this career's launch read: claimed by launch id on the live launch, or restored for a resumed
        // career when trainee, scenario, and age match the last launch that clicked Start Career.
        val launchDeck =
            LaunchDeckObservation.forCareer(LaunchTransactionGate.active?.id)
                ?: restoreLaunchDeckForResumedCareer(
                    careerResumed = careerResumed,
                    raw = StartModule.queueStateValue(game.myContext, LAUNCH_DECK_OBSERVATION_SETTING),
                    trainee = resolvedName,
                    scenario = scenarioToken,
                    nowMs = nowMs,
                )
        val skillPts = reportedSkillPoints(trainee.skillPoints, trainee.skillPointsReads)

        // A restart or a lost Finish re-enters an end screen already recorded: the hand-off above still runs for the sparks, the records do not.
        val completed = result.code == TaskResultCode.TASK_RESULT_COMPLETE
        val recordedKey = parseCareerEndKey(StartModule.queueStateValue(game.myContext, CAREER_END_KEY_SETTING))
        StartModule.lastCareerEndAlreadyRecorded = false
        StartModule.lastCareerEndKey = null
        if (careerEndAlreadyRecorded(recordedKey, resolvedName, scenarioToken, trainee.fans, game.careerLaunched, completed, nowMs)) {
            StartModule.lastCareerEndAlreadyRecorded = true
            StartModule.lastCareerEndKey = recordedKey
            if (completed) {
                runCatching { StartModule.setQueueStateValue(game.myContext, CAREER_PROGRESS_SETTING, "") }
                runCatching { StartModule.setQueueStateValue(game.myContext, LAUNCH_DECK_OBSERVATION_SETTING, "") }
                runCatching { Racing.resetStallRestartBudget(game.myContext) }
                runCatching { Racing.resetActiveRaceAttempt(game.myContext) }
                runCatching { Racing.resetCareerRetryBudget(game.myContext) }
                runCatching { com.steve1316.uma_android_automation.bot.campaigns.GrandConcert.clearPersistedLessonVisitState(game.myContext) }
            }
            return "[CAREER_END] Already recorded for this career ($resolvedName, $scenarioToken); not recording it again. Re-read: fans=${trainee.fans} " +
                "spd=${st.speed} sta=${st.stamina} pwr=${st.power} grt=${st.guts} wit=${st.wit} skillPts=$skillPts estScore=${trainee.estimatedRank?.totalScore ?: "none"}"
        }

        // Same fields as the ledger line, appended to the on-device corpus; the write swallows its own failures, so the ledger line always logs.
        val record =
            JSONObject().apply {
                put("ts", System.currentTimeMillis())
                put("app", BuildConfig.VERSION_NAME)
                put("fp", careerEndFp)
                // The launch-transaction id adopted at attachment (Game.start), joining this career's Veteran to its launch lineage read; absent for hand-played or restart-resumed careers.
                LaunchTransactionGate.active?.id?.let { put("launchTransactionId", it) }
                raceObservations?.let { put("raceRecord", it.report()) }
                observedEndSkills?.let { names ->
                    put("observedSkillNames", JSONArray(names))
                    put("observedSkillIds", JSONArray(names.map { game.skillDatabase.getSkillData(it)?.id ?: JSONObject.NULL }))
                }
                if (trainee.bHasUpdatedAptitudes) {
                    put("lastReadAptitudes", JSONObject()
                        .put("surface", JSONObject(trainee.trackSurfaceAptitudes.entries.associate { it.key.name to it.value.name }))
                        .put("distance", JSONObject(trainee.trackDistanceAptitudes.entries.associate { it.key.name to it.value.name }))
                        .put("style", JSONObject(trainee.runningStyleAptitudes.entries.associate { it.key.name to it.value.name })))
                }
                put("result", careerLedgerResult(result.code, StartModule.queueStopReason))
                put("outcome", outcome)
                forceEndReason?.let { put("forceEndReason", it) }
                if (careerResumed) put("resumed", true)
                put("trainee", resolvedName)
                put("scenario", scenarioToken)
                // Only record a turn the bot actually read. A career resumed at its Complete Career screen never reads a date and GameDate.day keeps its
                // initial 1, which produced COMPLETED rows at turn 1 for full arcs. A null turn is kept out of the arm summaries.
                put("turn", if (date.dayObserved) date.day else JSONObject.NULL)
                put("fans", trainee.fans)
                put("spd", st.speed)
                put("sta", st.stamina)
                put("pwr", st.power)
                put("grt", st.guts)
                put("wit", st.wit)
                if (careerEndLastKnownStats.isNotEmpty()) put("lastKnown", JSONArray(careerEndLastKnownStats))
                put("skillPts", skillPts)
                if (careerEndSkillPointsDisputed) put("skillPtsDisputed", true)
                put("finaleRaces", reportedFinaleRaces ?: JSONObject.NULL)
                put("finaleWins", reportedFinaleWins ?: JSONObject.NULL)
                put("quality", quality)
                trainee.estimatedRank?.let {
                    put("estRank", it.rankLabel)
                    put("estScore", it.totalScore)
                }
                if (result.code == TaskResultCode.TASK_RESULT_MANUALLY_STOPPED) {
                    StartModule.queueStopReason?.let { put("stopReason", it) }
                    StartModule.queueStopKey?.let { put("stopKey", it) }
                }
                put("deck", launchDeckJson(launchDeck))
                put("cfg", JSONObject(outcomeConfigSnapshot as Map<*, *>))
            }
        OutcomeCorpus.append(game.myContext, record)
        runCatching {
            scenarioCareerEndRecord(careerEndFp, resolvedName, scenarioToken, outcome)?.let { OutcomeCorpus.append(game.myContext, it) }
        }.onFailure { MessageLog.w(TAG, "[OUTCOME] Failed to append the scenario career-end record: $it") }
        val writtenKey = if (completed && trainee.fans > 0) CareerEndKey(resolvedName, scenarioToken, trainee.fans, nowMs) else null
        if (completed && trainee.fans > 0) StartModule.setQueueStateValue(game.myContext, CAREER_END_KEY_SETTING, careerEndKeyValue(writtenKey!!))
        StartModule.lastCareerEndKey = writtenKey
        if (completed) {
            runCatching { StartModule.setQueueStateValue(game.myContext, CAREER_PROGRESS_SETTING, "") }
            runCatching { Racing.resetStallRestartBudget(game.myContext) }
            runCatching { Racing.resetActiveRaceAttempt(game.myContext) }
            runCatching { Racing.resetCareerRetryBudget(game.myContext) }
            runCatching { com.steve1316.uma_android_automation.bot.campaigns.GrandConcert.clearPersistedLessonVisitState(game.myContext) }
        }

        return buildString {
            append("[CAREER_END] result=").append(careerLedgerResult(result.code, StartModule.queueStopReason))
            append(" outcome=").append(outcome)
            forceEndReason?.let { append(" forceEndReason=\"").append(it).append('"') }
            if (careerResumed) append(" resumed=true")
            append(" trainee=").append(resolvedName)
            append(" scenario=").append(scenarioToken)
            append(" turn=").append(if (date.dayObserved) date.day.toString() else "unknown")
            append(" fans=").append(trainee.fans)
            append(" spd=").append(st.speed)
            append(" sta=").append(st.stamina)
            append(" pwr=").append(st.power)
            append(" grt=").append(st.guts)
            append(" wit=").append(st.wit)
            if (careerEndLastKnownStats.isNotEmpty()) append(" lastKnown=").append(careerEndLastKnownStats.joinToString(","))
            append(" skillPts=").append(skillPts)
            if (careerEndSkillPointsDisputed) append(" skillPtsDisputed=true")
            append(" finaleRaces=").append(reportedFinaleRaces?.toString() ?: "unknown")
            append(" finaleWins=").append(reportedFinaleWins?.toString() ?: "unknown")
            append(" quality=").append(quality)
            trainee.estimatedRank?.let {
                append(" estRank=").append(it.rankLabel)
                append(" estScore=").append(it.totalScore)
            }
            append(launchDeckLedgerTokens(launchDeck))
            if (result.code == TaskResultCode.TASK_RESULT_MANUALLY_STOPPED) {
                StartModule.queueStopReason?.let { append(" stopReason=\"").append(it).append('"') }
                StartModule.queueStopKey?.let { append(" stopKey=").append(it) }
            }
        }
    }

    /** The library's own per-career .txt silently stopped on a long-lived queue session, so write our own copy from the readable buffer. Runs after
     * the [CAREER_END] line (Task.handleTaskEnd ordering) so the file contains it, and slices from [careerLogStartIndex]. Best-effort: must never
     * abort the run. */
    override fun writePerCareerLog(result: TaskResult) {
        try {
            val filesDir = game.myContext.getExternalFilesDir(null) ?: return
            val logsDir = java.io.File(filesDir, "logs")
            if (!logsDir.exists() && !logsDir.mkdirs()) return
            val resolvedName =
                trainee.name.ifEmpty {
                    SettingsHelper.getStringSetting("misc", "currentProfileName").ifEmpty { "unknown" }
                }.replace(" ", "_")
            val buffer = MessageLog.getMessageLogCopy()
            // Defensive: write the full copy rather than a wrong slice if the buffer was trimmed below the start snapshot.
            val lines = if (careerLogStartIndex <= buffer.size) buffer.subList(careerLogStartIndex, buffer.size) else buffer
            val stamp = java.text.SimpleDateFormat("yyyy-MM-dd HH_mm_ss", java.util.Locale.US).format(java.util.Date())
            val logFile = java.io.File(logsDir, "${resolvedName}_$stamp.txt")
            logFile.writeText(lines.joinToString("\n"))
            // App-written files land u0_a75:u0_a75 on this emulator image, which locks the adb shell out of triage pulls; best-effort world-read.
            logFile.setReadable(true, false)
        } catch (e: Exception) {
            MessageLog.w(TAG, "[WARN] writePerCareerLog:: Failed to write the per-career log file: ${e.message}")
        }
    }

    // //////////////////////////////////////////////////////////////////////////////////////////////////
    // //////////////////////////////////////////////////////////////////////////////////////////////////

    /**
     * Picks an earlier attempt left on the Learn screen are unknown to this run's plan, which could drop them with Reset or buy them with its own
     * Confirm. Leaving the Learn screen drops them, so a visit this run opened from the End screen starts empty.
     */
    private fun stopOnKeptSkillPicks() {
        if (!StartModule.skillPicksPending(game.myContext)) return
        if (careerEndEntryAttempts == 0 && !careerEndScreenChecker.provesNothingSelected()) {
            // A Stop during the looks is the player's own stop, not this one.
            if (isGestureAborted()) throw InterruptedException("Stopped while checking the Learn screen for skill picks.")
            val reason =
                "Stopped on the career-end Learn screen: skills picked in an earlier attempt may still be selected, and they were never confirmed. " +
                    "The picks and the career are kept."
            MessageLog.e(TAG, "[SKILLS] $reason")
            StartModule.queueStopKey = "CAREER_END_PICKS_KEPT"
            StartModule.queueStopReason = reason
            StartModule.queueStopRequested = true
            throw InterruptedException(reason)
        }
        StartModule.setSkillPicksPending(game.myContext, false)
    }

    /**
     * Executes the main processing loop for the campaign task.
     *
     * @return The result of the task execution, or null if the loop should continue.
     */
    internal fun handleCareerEndSkillListTick() {
        when (planCareerEndSkillScreenAction(bCareerEndSkillsHandled, bCareerEndSkillsCommitUnverified)) {
            CareerEndSkillScreenAction.RUN_PLAN -> {
                stopOnKeptSkillPicks()
                // Started directly on the career-end Learn screen: buy per the plan; the End screen branch above does the final bookkeeping on a later tick.
                MessageLog.i(TAG, "[INFO] Bot is on the career-end skill purchase screen. Running the careerComplete skill plan...")
                bCareerEndSkillsHandled = true
                if (!handleSkillListScreen(trigger = SkillCheckTrigger.CAREER_COMPLETE)) {
                    MessageLog.w(TAG, "[WARN] process:: careerComplete skill plan failed on the career-end skill purchase screen.")
                }
                bCareerEndSkillsCommitUnverified = skillPlan.lastSpendOutcome == SkillSpendOutcome.COMMIT_UNVERIFIED
                if (!bCareerEndSkillsCommitUnverified) runCatching { StartModule.setSkillPicksPending(game.myContext, false) }
            }
            CareerEndSkillScreenAction.RETRY_CONFIRM -> {
                careerEndExitAttempts++
                if (careerEndExitAttempts >= maxCareerEndExitAttempts) {
                    runCatching { game.imageUtils.saveBitmap(filename = "career_end_exit_stuck", fullRes = true) }
                    throw InterruptedException(
                        "Bot could not confirm the pending career-end skill purchases after $maxCareerEndExitAttempts attempts. Stopping. " +
                            "A screenshot was saved to the temp folder as career_end_exit_stuck.",
                    )
                }
                MessageLog.w(
                    TAG,
                    "[WARN] process:: Career-end skill purchases were not confirmed yet (attempt $careerEndExitAttempts/$maxCareerEndExitAttempts). Retrying Confirm instead of discarding selections...",
                )
                val confirmed = careerEndScreenChecker.confirmAndExit()
                resolveCareerEndRetryConfirm(
                    confirmed = confirmed,
                    committedOnServer = careerEndScreenChecker.lastConfirmCommittedOnServer,
                    emptySelectionConfirmed = careerEndScreenChecker.lastConfirmEmptySelection,
                    isStopped = isGestureAborted(),
                    onCommitStaged = { skillPlan.commitStagedPurchasesOnRetry(true) },
                    onClearUnverified = {
                        bCareerEndSkillsCommitUnverified = false
                        runCatching { StartModule.setSkillPicksPending(game.myContext, false) }
                    },
                    onFallbackCancelAndExit = {
                        MessageLog.w(
                            TAG,
                            "[WARN] process:: Confirm retry proved no selection remains on the Skill List. Falling back to Reset and Back...",
                        )
                        careerEndScreenChecker.cancelAndExit()
                    },
                )
            }
            CareerEndSkillScreenAction.CANCEL_AND_EXIT -> {
                // The plan already ran without uncommitted selections, but the bot is STILL on the Learn screen.
                // cancelAndExit resets any stray selection, presses Back and drains the "unused skill points - exit anyway?" dialog.
                careerEndExitAttempts++
                if (careerEndExitAttempts >= maxCareerEndExitAttempts) {
                    runCatching { game.imageUtils.saveBitmap(filename = "career_end_exit_stuck", fullRes = true) }
                    throw InterruptedException(
                        "Bot could not exit the career-end skill screen after $maxCareerEndExitAttempts attempts. Stopping. " +
                            "A screenshot was saved to the temp folder as career_end_exit_stuck.",
                    )
                }
                MessageLog.w(
                    TAG,
                    "[WARN] process:: Still on the career-end skill screen after the plan ran (exit attempt $careerEndExitAttempts/$maxCareerEndExitAttempts). Resetting and backing out...",
                )
                careerEndScreenChecker.cancelAndExit()
            }
        }
    }

    override fun process(): TaskResult? {
        try {
            // The emulator can wipe the Accessibility grant mid-run (gestures die while screen reads keep working). Self-heal BEFORE the dialog and
            // main-screen ticks: both early-return, so a gesture-death during a dialog looped unbounded to the runtime cap.
            if (!game.ensureAccessibilityService()) {
                val reason =
                    "The Accessibility Service was turned off mid-run and could not be turned back on automatically. " +
                        "Turn UMA Auto+ back on in Settings > Accessibility, then press Start."
                requestAccessibilityHalt(A11Y_GRANT_MISSING)
                throw InterruptedException(reason)
            }

            // Reset here, not at the end of the tick: dialog and main-screen ticks return early.
            if (!bMiscStepTakenLastTick) {
                miscNextBackSwaps = 0
                lastMiscStepWasNext = null
                pagedHelpCloseTaps = 0
            }
            bMiscStepTakenLastTick = false
            backStreak.startTick()

            // We always check for dialogs first.
            if (tryHandleAllDialogs()) {
                consecutiveUnknownScreenCount = 0
                consecutiveDialogTicks++
                // The string-only ensure above cannot see MuMu's enabled-but-dispatch-dead mode; a long dialog streak is its signature, so hard-rebind at the
                // ladder points and stop cleanly.
                if (consecutiveDialogTicks == 13 || consecutiveDialogTicks == 19) {
                    if (consecutiveDialogTicks == 13) dialogRebinds.start()
                    if (StartModule.secureSettingsGrant) {
                        MessageLog.w(TAG, "[WARN] process:: $consecutiveDialogTicks consecutive dialog ticks without progress - forcing an accessibility service rebind.")
                        dialogRebinds.record(game.forceRebindAccessibilityService())
                    } else if (consecutiveDialogTicks == 13) {
                        stopIfTapsStopped("a dialog")
                    }
                } else if (consecutiveDialogTicks >= dialogStopAt) {
                    dialogRebinds.closeLast()
                    if (shouldTryStrongToggle(dialogRebinds, game.strongToggleUsed)) {
                        dialogRebinds.record(game.strongToggleAccessibilityService())
                        dialogStopAt = consecutiveDialogTicks + STRONG_TOGGLE_GRACE_TICKS
                        return null
                    }
                    stopForStuckInput(dialogRebinds, "Dialog handling made no progress for $consecutiveDialogTicks ticks, and accessibility rebinds did not help.")
                }
                return null
            }
            consecutiveDialogTicks = 0
            dialogStopAt = dialogTicksBeforeStop

            reEnteredScenarioGate.beginTick()
            if (handleMainScreen()) {
                consecutiveUnknownScreenCount = 0
                resetRaceScreenAbortGuards()
                careerScreenObservedThisTask = true
                endDataDownloadWait()
                onTurnBoundary()
                return null
            }
            if (reEnteredScenarioGate.consumeDeferredTick()) {
                return null
            }

            // Reset the unknown-screen counter only when something was actually handled, so a transient blip does not accumulate toward the stop.
            var detectedKnownScreen = true
            bMiscBackPressedThisTick = false

            if (checkTrainingEventScreen()) {
                // If the bot is at the Training Event screen, that means there are selectable options for rewards.
                resetRaceScreenAbortGuards()
                StatusBoard.action("event", null)
                handleTrainingEvent()
            } else if (checkMandatoryRacePrepScreen()) {
                checkRaceDayCareerScenario()
                // If the bot is at the Main screen with the button to select a race visible, that means the bot needs to handle a mandatory race.
                // Race screens only exist in-career, so they count as having observed the career -
                // without this, a task resumed directly onto a race day never arms the lobby
                // re-entry or the game-restart net, both gated on this flag.
                careerScreenObservedThisTask = true
                // Reached without a decision, and a race day can skip the Main-screen turn start: drop the previous turn's fan
                // deferral and ensure the next Main screen always performs a fresh date read.
                racing.fanRequirementDeferred = false
                bHasCheckedDateThisTurn = false
                if ((enableStopBeforeFinals || enableStopAtDate) && !date.bIsFinaleSeason) {
                    updateDate(isOnMainScreen = false)
                    checkConfiguredTurnStops(dateReadFresh = date.lastUpdateSucceeded)
                }
                if (!handleRaceEvents()) {
                    if (racing.detectedMandatoryRaceCheck) {
                        return TaskResult.Success(
                            TaskResultCode.TASK_RESULT_BREAKPOINT_REACHED,
                            "Mandatory race detected. Stopping bot...",
                        )
                    }
                    // A failed race/showdown handler must not reset consecutiveUnknownScreenCount
                    // or mask recovery escalation on repeated aborts.
                    mandatoryRacePrepAbortGuard.recordAbort()
                    detectedKnownScreen = false
                } else {
                    mandatoryRacePrepAbortGuard.reset()
                    inexactPreDebutStopBacktracker.noteTurnAdvanced()
                }
                invalidateDateAfterTurnAdvance()
            } else if (checkRacingScreen()) {
                // If the bot is already at the Racing screen, then complete this standalone race.
                careerScreenObservedThisTask = true
                if (!handleStandaloneRace()) {
                    standaloneRaceAbortGuard.recordAbort()
                    detectedKnownScreen = false
                } else {
                    resetRaceScreenAbortGuards()
                    inexactPreDebutStopBacktracker.noteTurnAdvanced()
                    invalidateDateAfterTurnAdvance()
                }
            } else if (checkEndScreen()) {
                resetRaceScreenAbortGuards()
                if (prepareCareerEnd()) {
                    game.wait(1.0)
                    return null
                }
                // Stop when the bot has reached the screen where it details the overall result of the run.
                if (!bCareerEndSkillsHandled && (skillPlan.skillPlans["careerComplete"]?.bIsEnabled ?: false)) {
                    // Open the Learn screen, then hand off: the next tick runs the plan once the screen is present (an inline buy after a fixed 1s wait failed when
                    // it loaded slower). Marked handled only on a confirmed buy in that branch, so this stays retryable.
                    careerEndEntryAttempts++
                    if (careerEndEntryAttempts <= maxCareerEndEntryAttempts) {
                        MessageLog.i(
                            TAG,
                            "[INFO] Career end reached. Opening the Learn skill screen for the careerComplete plan (attempt $careerEndEntryAttempts/$maxCareerEndEntryAttempts)...",
                        )
                        game.wait(0.5)
                        openCareerEndSkillScreen()
                        game.wait(1.0)
                        // If the click did not navigate, this branch fires again and retries.
                        return null
                    }
                    // Out of attempts: complete the career rather than hang; unspent skill points are a smaller loss than a wedged run.
                    MessageLog.e(
                        TAG,
                        "[ERROR] process:: Could not open the career-end skill screen after $maxCareerEndEntryAttempts attempts. Completing the career without the careerComplete plan (skill points may remain unspent).",
                    )
                    // SkillPlan cannot report this pass (its session never began); record it only once every bounded attempt is spent.
                    recordAbortedSkillEntry()
                    bCareerEndSkillsHandled = true
                }

                // Perform a final update of the fan count.
                // ButtonDetails carries a lowered match confidence (see Button.kt): on the career-end
                // screen it renders just under the default 0.8 threshold, which silently skipped this
                // whole post-finale fan+stat re-read every career and left [CAREER_END] on the stale
                // pre-finale values (~+40/stat short of the real result screen). A few retries also
                // cover a mid-render capture.
                trainee.detailsFloorRejections.clear()
                trainee.detailsUnacceptedReads.clear()
                trainee.detailsUnacceptedReads.addAll(StatName.entries)
                game.wait(1.0)
                val buttonLocation = ButtonDetails.find(game.imageUtils, tries = 5).first
                val heldFans = careerEndHeldFans ?: trainee.fans.also { careerEndHeldFans = it }
                if (buttonLocation != null) {
                    if (!careerEndFansAccepted) {
                        val fansText =
                            game.imageUtils.performOCROnRegion(
                                game.imageUtils.getSourceBitmap(),
                                game.imageUtils.relX(buttonLocation.x, 280),
                                game.imageUtils.relY(buttonLocation.y, -735),
                                game.imageUtils.relWidth(220),
                                game.imageUtils.relHeight(50),
                                useThreshold = false,
                                useGrayscale = true,
                                scale = 2.0,
                                ocrEngine = "tesseract",
                                debugName = "final_fan_count",
                            )

                        // The pre-finale count misses the finale's fans, so an unusable read is reported as unknown (-1), never kept.
                        val finalFans = parseCareerEndFans(fansText, heldFans)
                        if (finalFans != null) {
                            trainee.observeFanCount(finalFans)
                            careerEndFansAccepted = true
                            MessageLog.i(TAG, "[CAREER_END] Final fan count: $finalFans (read \"$fansText\").")
                        } else {
                            MessageLog.w(TAG, "[CAREER_END] Unusable final fan count read \"$fansText\" (in-career $heldFans); the ledger reports fans=-1.")
                            trainee.fans = -1
                        }
                    }

                    OwnUiForeground.waitForGame()
                    // Now click the button to open the details dialog for aptitude and stat updates.
                    game.gestureUtils.tapCanonical(buttonLocation.x, buttonLocation.y, ButtonDetails.template.path)
                    game.wait(1.0)
                    ButtonDetails.click(game.imageUtils)
                    game.wait(1.0)
                } else {
                    MessageLog.w(TAG, "[WARN] process:: Could not find ButtonDetails to perform final updates for the end of the Career.")
                    if (!careerEndFansAccepted) trainee.fans = -1
                }

                val notAccepted =
                    readCareerEndStats(
                        read = {
                            handleDialogs()
                            trainee.detailsUnacceptedReads.toSet()
                        },
                        reopen = { unread ->
                            MessageLog.i(TAG, "[CAREER_END] The final Details read left ${unread.joinToString { it.name }} without a usable value. Reading once more.")
                            game.wait(1.0)
                            val opened = buttonLocation != null && ButtonDetails.click(game.imageUtils)
                            if (opened) {
                                trainee.detailsFloorRejections.clear()
                                game.wait(1.0)
                            }
                            opened
                        },
                    )

                // Re-open Details to read the owned skills from its Skills tab: the first open was consumed by the standard dialog handler. The skills and
                // unique level feed the estimated rank. Gate on the re-click landing, else the tab tap, swipes and close-fallback would fire blind.
                observedEndSkills = null
                if (buttonLocation != null && ButtonDetails.click(game.imageUtils)) {
                    game.wait(1.0)
                    val ownedSkills = SkillList(game, this).parseDetailsSkillsTab()
                    // The Skills tab always holds at least the unique skill, so an empty read is a failed read: keep the purchase-tracked set rather than
                    // dropping every skill the career bought.
                    if (ownedSkills.skillNames.isNotEmpty()) {
                        observedEndSkills = ownedSkills.skillNames.toList()
                        val owned = withPurchasedTiers(ownedSkills.skillNames, trainee.ownedSkillNames)
                        if (owned != ownedSkills.skillNames) {
                            MessageLog.i(TAG, "[CAREER_END] Verified buys raise the Details read to: ${(owned - ownedSkills.skillNames.toSet()).joinToString(", ")}")
                        }
                        trainee.ownedSkillNames.clear()
                        trainee.ownedSkillNames.addAll(owned)
                        trainee.uniqueSkillLevel = ownedSkills.uniqueLevel
                    }
                    // Dismiss directly: the dialog now shows the Skills tab, which the generic details handler must not read as stats. Same close idiom as the
                    // between-run navigator (wide Close template, else the card's fixed bottom-center Close).
                    val closeBitmap = game.imageUtils.getSourceBitmap()
                    if (!ButtonCloseWide.click(game.imageUtils, sourceBitmap = closeBitmap)) {
                        CoordinateTap.tap(game.gestureUtils, closeBitmap.width * 0.5, closeBitmap.height * 0.86, "umamusume_details_close")
                    }
                    game.wait(1.0)
                }

                // A final Details read the floor rejected leaves the result screen and the in-career value disagreeing: the stat goes out unread and no rank is claimed.
                val contradicted = trainee.detailsFloorRejections.filter { (stat, read) -> StatReadPlausibility.contradictsHeldValue(read, trainee.getStat(stat)) }
                if (contradicted.isEmpty()) {
                    updateEstimatedRank()
                } else {
                    contradicted.forEach { (stat, read) ->
                        MessageLog.w(TAG, "[STAT_FLOOR] The result screen reads $stat as $read but the career held ${trainee.getStat(stat)}. Recording $stat as unread and no estimated rank.")
                        trainee.stats.setStat(stat, -1)
                    }
                    trainee.estimatedRank = null
                }
                careerEndLastKnownStats = lastKnownLedgerKeys(notAccepted, contradicted.keys)
                if (careerEndLastKnownStats.isNotEmpty()) {
                    MessageLog.w(TAG, "[CAREER_END] No usable final read for ${careerEndLastKnownStats.joinToString(",")}; the ledger reports their last-known values as lastKnown.")
                }

                // Print the final Trainee information.
                trainee.logInfo()

                // Finalization guard (Adaptive mode only): the game DISCARDS every unspent skill point at Finish (one sparks career handed 716 points to the
                // Finish click). Decide from EVIDENCE (the careerComplete session's scan/planner/confirmation completeness and candidate-exhaustion counts),
                // never a fixed balance threshold. An unproven balance gets one re-run of the plan through the Learn-screen machinery; after that the gate
                // is armed with a career-scoped verdict the between-run navigator consults before pressing Finish. Manual mode never arms it.
                if (resolvedSkillThreshold.mode == SkillSpendMode.ADAPTIVE) {
                    val evidence =
                        skillPlan.lastSessionEvidence?.takeIf { it.trigger == SkillCheckTrigger.CAREER_COMPLETE }
                    val evaluation =
                        evaluateCareerFinalization(
                            mode = resolvedSkillThreshold.mode,
                            detailsSp = trainee.skillPoints,
                            evidence = evidence,
                            retryUsed = careerEndSpendRetryUsed,
                        )
                    if (evaluation.decision == FinalizeDecision.RETRY_SPEND) {
                        MessageLog.w(TAG, "[FINALIZE] ${evaluation.reason} Re-running the careerComplete skill plan once...")
                        careerEndSpendRetryUsed = true
                        bCareerEndSkillsHandled = false
                        careerEndEntryAttempts = 0
                        careerEndExitAttempts = 0
                        return null
                    }
                    val approved = evaluation.decision == FinalizeDecision.FINISH
                    if (approved) {
                        MessageLog.i(TAG, "[FINALIZE] ${evaluation.reason} Finish is approved.")
                    } else {
                        MessageLog.e(TAG, "[FINALIZE] ${evaluation.reason}")
                    }
                    // The verdict token combines the applied preset's outfit-bearing trainee identity (else the OCR'd name), the scenario, the queue run and the
                    // per-career construction nonce. The navigator captures the token when its finalization starts; a non-matching verdict (previous career, run
                    // or arming) is unusable. The run number comes from the career task, else the persisted queue cursor.
                    val queueRun: Int =
                        CareerFinalizeGate.context?.queueRun ?: SettingsHelper.getIntSetting("queueState", "currentRun", 0)
                    val traineeIdentity: String =
                        SettingsHelper.getStringSetting("general", "appliedPresetTrainee").trim().ifEmpty { trainee.name }
                    val verdict =
                        FinalizeVerdict(
                            careerToken = buildCareerFinalizeToken(traineeIdentity, game.scenario, queueRun.takeIf { it > 0 }, careerFinalizeNonce),
                            queueRun = queueRun.takeIf { it > 0 },
                            trainee = traineeIdentity,
                            scenario = game.scenario,
                            objective = skillSpendObjective.token(),
                            approved = approved,
                            verifiedRemainingSp = evidence?.verifiedRemainingSp ?: trainee.skillPoints,
                            sessionTimestampMs = evidence?.timestampMs,
                            reason = evaluation.reason,
                            armedAtMs = System.currentTimeMillis(),
                            dialogResolvableBelowSp = evaluation.dialogResolvableBelowSp,
                        )
                    careerEndSkillPointsDisputed = verdict.blockResolvableByDialog()
                    CareerFinalizeGate.arm(verdict)
                    MessageLog.i(TAG, "[FINALIZE] Verdict armed for token ${verdict.careerToken} (queueRun=${verdict.queueRun ?: "-"}).")
                    runCatching {
                        OutcomeCorpus.append(
                            game.myContext,
                            SkillSpendTelemetry.buildCareerFinalizeRecord(
                                timestamp = System.currentTimeMillis(),
                                decision = evaluation.decision.name,
                                reason = evaluation.reason,
                                careerToken = verdict.careerToken,
                                trainee = trainee.name.ifEmpty { null }?.replace(" ", "_"),
                                scenario = game.scenario.ifEmpty { null }?.replace(" ", "_"),
                                objective = skillSpendObjective.token(),
                                queueRun = verdict.queueRun,
                                verifiedRemainingSp = verdict.verifiedRemainingSp,
                                retryUsed = careerEndSpendRetryUsed,
                                evidence = evidence,
                            ),
                        )
                    }.onFailure {
                        MessageLog.w(TAG, "[FINALIZE] Failed to append the career_finalize record: $it")
                    }
                }

                // Reaching here means the plan already committed, was disabled, or was skipped after exhausting the Learn-screen open attempts.
                return TaskResult.Success(
                    TaskResultCode.TASK_RESULT_COMPLETE,
                    "Bot has reached end of run. Stopping bot...",
                )
            } else if (checkCareerEndSkillListScreen()) {
                resetRaceScreenAbortGuards()
                handleCareerEndSkillListTick()
            } else if (checkCampaignSpecificConditions()) {
                MessageLog.i(TAG, "[INFO] Campaign-specific checks complete.")
            } else if (handleInheritanceEvent()) {
                // If the bot is at the Inheritance screen, then accept the inheritance.
                resetRaceScreenAbortGuards()
            } else if (performMiscChecks()) {
                MessageLog.i(TAG, "[INFO] Misc checks complete.")
            } else if (game.holdBlindInputForOwnUi()) {
                // The capture is our own screen, not the game: no blind tap, and the streak holds.
                detectedKnownScreen = false
            } else if (dataDownloadRunning()) {
                // The game's download screens after its Data Download OK: waited out, tapping nothing.
                detectedKnownScreen = false
                game.wait(2.0, skipWaitingForLoading = true)
            } else {
                detectedKnownScreen = false
                consecutiveUnknownScreenCount++
                if ((com.steve1316.uma_android_automation.BuildConfig.DEBUG || game.debugMode) &&
                    (consecutiveUnknownScreenCount == 6 || consecutiveUnknownScreenCount == 13 || consecutiveUnknownScreenCount == 22)
                ) {
                    game.imageUtils.saveFixture(
                        "unknown_t${date.day}_n$consecutiveUnknownScreenCount",
                        null,
                        mapOf(
                            "scenario" to game.scenario,
                            "trainee" to trainee.name,
                            "turn" to date.day,
                            "date" to date.toString(),
                            "stuckCount" to consecutiveUnknownScreenCount,
                            "spd" to trainee.stats.speed,
                            "sta" to trainee.stats.stamina,
                            "pwr" to trainee.stats.power,
                            "grt" to trainee.stats.guts,
                            "wit" to trainee.stats.wit,
                            "energy" to trainee.energy,
                            "mood" to trainee.mood.name,
                            "fans" to trainee.fans,
                        ),
                    )
                }
                MessageLog.i(
                    TAG,
                    "[INFO] Did not detect the bot being at the following screens: Main, Training Event, Inheritance, Mandatory Race Preparation, Racing and Career End. (unknown screen #$consecutiveUnknownScreenCount)",
                )
                recoverFromUnknownScreen(consecutiveUnknownScreenCount)
            }

            if (detectedKnownScreen) {
                endDataDownloadWait()
                consecutiveUnknownScreenCount = 0
                lobbyReentryAttempts = 0
                gameRestartAttemptsThisEpisode = 0
            }
            if (!bMiscBackPressedThisTick) {
                consecutiveMiscBackPresses = 0
            }
        } catch (e: CampaignBreakpointException) {
            return TaskResult.Success(
                TaskResultCode.TASK_RESULT_BREAKPOINT_REACHED,
                e.message ?: "Campaign breakpoint reached. Stopping bot...",
            )
        }

        return null
    }

    /** A pulled-down shade covers the top-region detection anchors and absorbs taps, and a misc template can match shade content and tap the bot's
     * own STOP BOT notification action. Free no-op when already closed; needs API 31+, older devices skip silently. */
    protected fun dismissNotificationShade(reason: String) {
        if (Build.VERSION.SDK_INT >= 31) {
            val dispatched = game.gestureUtils.performGlobalAction(AccessibilityService.GLOBAL_ACTION_DISMISS_NOTIFICATION_SHADE)
            MessageLog.i(TAG, "[INFO] Dismissed the notification shade in case it was open ($reason, dispatched=$dispatched).")
            settleAfterShadeDismiss(dispatched, waitForShadeClose = { game.wait(0.5) }, waitForLoading = { game.waitForLoading() })
        }
    }

    private fun dataDownloadRunning(): Boolean {
        val acceptedAt = game.dataDownloadAcceptedAtMs ?: return false
        if (Game.dataDownloadActive(acceptedAt, SystemClock.elapsedRealtime())) return true
        game.dataDownloadAcceptedAtMs = null
        MessageLog.w(TAG, "[DIALOG] The game data download did not finish within ${Game.LOADING_HARD_LIMIT_MS / 60_000} minutes. Back to the usual unknown-screen handling.")
        return false
    }

    private fun endDataDownloadWait() {
        val acceptedAt = game.dataDownloadAcceptedAtMs ?: return
        game.dataDownloadAcceptedAtMs = null
        MessageLog.i(TAG, "[DIALOG] The game data download finished after ${(SystemClock.elapsedRealtime() - acceptedAt) / 1000}s.")
    }

    /** After a main-screen tick, whose analysis threads are done: the turn's "[MEM]" line and, when due, the Tesseract re-creation test. */
    private fun onTurnBoundary() {
        RssGc.shared.check("turn")
        val phase = if (date.bIsFinaleSeason) "FINALE" else "${date.year.name}_${date.phase.name}_${date.month.name}"
        if (!game.memoryLog.turnEnd(date.day, phase, StatusBoard.snapshot().career?.actionKind)) return
        if (!game.tesseractReinit.turnEnded()) return
        try {
            if (game.imageUtils.reinitTesseractWhenIdle()) {
                game.tesseractReinit.reinitDone()
                MessageLog.i(TAG, "[MEM] Re-created both Tesseract engines after turn ${date.day}.")
            } else {
                MessageLog.i(TAG, "[MEM] Tesseract re-creation waits: OCR was busy after turn ${date.day}.")
            }
        } catch (e: InterruptedException) {
            throw e
        } catch (t: Throwable) {
            // The old engines are back in place; a test arm must not keep retrying on a run whose re-creation failed once.
            game.tesseractReinit.stop()
            MessageLog.w(TAG, "[MEM] Tesseract re-creation failed after turn ${date.day} (${t.javaClass.simpleName}: ${t.message}). Kept the old engines; no more re-creations this run.")
        }
    }

    /** The escalation replaces a single unbounded blind tap at (350, 450) that wedged the bot forever on an unrecognized overlay (notably an open
     * dialog whose title OCR returned empty, so [DialogUtils.getDialog] returned null). A visible dialog title banner means an unidentified dialog:
     * close it; otherwise nudge; after [maxUnknownScreenBeforeStop] ticks stop with a diagnostic capture. */

    /** The green "Skip >>" affordance is NOT cutscene-exclusive: it also sits on the main screen, skill list and race-day screens. A leading guard
     * on controls a real cutscene never shows (Training / Rest / Confirm / race-day ribbon) rules them out; without it the bot body-tapped
     * momentarily unrecognized normal screens and nudged the persistent Skip toggle to a slower speed (frequent in Unity Cup). */
    private fun isEventCutsceneSkipPillVisible(): Boolean {
        val sourceBitmap = game.imageUtils.getSourceBitmap()

        // A normal-screen control is present: a real screen that merely shows the ubiquitous "Skip >>" button.
        if (ButtonTraining.check(game.imageUtils, sourceBitmap = sourceBitmap) ||
            ButtonRest.check(game.imageUtils, sourceBitmap = sourceBitmap) ||
            ButtonRecreation.check(game.imageUtils, sourceBitmap = sourceBitmap) ||
            ButtonRecreationGrandmasters.check(game.imageUtils, sourceBitmap = sourceBitmap) ||
            ButtonTreeGrandmasters.check(game.imageUtils, sourceBitmap = sourceBitmap) ||
            ButtonSkills.check(game.imageUtils, sourceBitmap = sourceBitmap) ||
            ButtonRaces.check(game.imageUtils, sourceBitmap = sourceBitmap) ||
            ButtonConfirm.check(game.imageUtils, sourceBitmap = sourceBitmap) ||
            IconRaceDayRibbon.check(game.imageUtils, sourceBitmap = sourceBitmap)
        ) {
            return false
        }

        // A dialog dims every control above it but leaves its own Skip pill readable, so none vetoes: a Grand Concert popup was once
        // advanced as a cutscene. A cutscene shows no dialog banner.
        if (DialogUtils.check(game.imageUtils, sourceBitmap = sourceBitmap)) {
            return false
        }

        val skipState = readSkipPill(sourceBitmap)
        skipStateLog.record(skipState)
        return skipState.pillVisible
    }

    /** The persistent Skip pill's state on [bitmap]; Off is the template or the pill's colours ([skipOffPillByColour]). */
    private fun readSkipPill(bitmap: Bitmap): PersistentSkipState =
        classifyPersistentSkip(
            offPillMatched = { skipOffPill(bitmap) },
            onPillMatched = { ButtonSkipOn.check(game.imageUtils, sourceBitmap = bitmap) },
            skipTextFound = { skipPillTextFound(bitmap) },
        )

    private fun skipOffPill(bitmap: Bitmap): Boolean =
        ButtonSkipOff.check(game.imageUtils, sourceBitmap = bitmap) ||
            skipOffPillByColour(SparkPixelSampler { x, y -> bitmap.getPixel(x, y) }, bitmap.width, bitmap.height)

    /** Tapping the pill's measured centre. A screen without an Off pill costs one template match and a colour read, and taps nothing. */
    private fun setFastSkipIfOff(screen: String) {
        val bitmap = game.imageUtils.getSourceBitmap()
        if (!skipOffPill(bitmap)) return
        val outcome =
            skipFix.attempt(
                PersistentSkipState.OFF,
                tapPillTwice = {
                    repeat(2) {
                        game.tapCoordinate(bitmap.width * SKIP_PILL_CENTRE_X_FRACTION, gameY(1920 * SKIP_PILL_CENTRE_Y_FRACTION, ScreenBand.BOTTOM, bitmap.width, bitmap.height), "skip_pill")
                        game.wait(0.6)
                    }
                },
                reRead = { readSkipPill(game.imageUtils.getSourceBitmap()) },
            )
        when (outcome) {
            SkipFixOutcome.LEFT_OFF -> MessageLog.i(TAG, "[SKIP_PILL] The Skip pill read Off on the $screen; switched it to fast.")
            SkipFixOutcome.GIVING_UP -> MessageLog.w(TAG, "[SKIP_PILL] The Skip pill still reads Off on the $screen after two taps; leaving it for the rest of this career.")
            SkipFixOutcome.NOT_OFF, SkipFixOutcome.GAVE_UP_EARLIER -> {}
        }
    }

    private fun skipPillTextFound(sourceBitmap: Bitmap): Boolean {
        return try {
            val skipPillOcr =
                game.imageUtils.performOCROnRegion(
                    sourceBitmap,
                    (sourceBitmap.width * 0.22).toInt(),
                    gameY(1920 * 0.94, ScreenBand.BOTTOM, sourceBitmap.width, sourceBitmap.height).toInt(),
                    (sourceBitmap.width * 0.31).toInt(),
                    (sourceBitmap.height * 0.04).toInt(),
                    useThreshold = false,
                    useGrayscale = false,
                    scale = 2.0,
                    debugName = "unknown_skip_pill_ocr",
                )
            if (skipPillOcr.uppercase().contains("SKIP")) {
                true
            } else {
                // Day-end event / result screens (support-card and scenario event dialogue, hint-level-up, goal-result) render the Skip button lower and
                // further left than the intro pill; the wider bottom-left scan catches them and they advance with the same body-tap.
                val skipButtonOcr =
                    game.imageUtils.performOCROnRegion(
                        sourceBitmap,
                        (sourceBitmap.width * 0.03).toInt(),
                        (sourceBitmap.height * 0.86).toInt(),
                        (sourceBitmap.width * 0.52).toInt(),
                        (sourceBitmap.height * 0.13).toInt(),
                        useThreshold = false,
                        useGrayscale = false,
                        scale = 2.0,
                        debugName = "unknown_skip_button_ocr",
                    )
                skipButtonOcr.uppercase().contains("SKIP")
            }
        } catch (e: InterruptedException) {
            throw e
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Ends a ladder whose taps changed nothing on a known screen. If the own-input probe shows the bot's taps still land, the game has
     * stopped responding: it is restarted ([Game.reopenGame]) or, on Android 14+, brought to the front once ([unresponsiveReopensAfter]).
     * Otherwise, or when the run's tries are spent, the run stops with the truthful key.
     */
    private fun stopForStuckInput(
        episode: RebindEpisode,
        message: String,
        probed: OwnInputProbeResult? = null,
    ) {
        // A caller that already probed passes its result, so one stuck episode probes once.
        val ownInput = probed ?: game.ownInputReachesScreen()
        val key = stuckInputKey(episode.stopKey(), ownInput) ?: noGrantStuckKey(ownInput).takeUnless { StartModule.secureSettingsGrant }
        if (reopensUnresponsiveGame(key, careerScreenObservedThisTask, unresponsiveGameReopens)) {
            val reopen = game.reopenGame(attempt = 2)
            val attempt = unresponsiveGameReopens + 1
            unresponsiveGameReopens = unresponsiveReopensAfter(reopen, attempt, Build.VERSION.SDK_INT)
            if (reopen != GameReopen.NOT_DISPATCHED) {
                invalidateDateReadState()
                val tried =
                    if (unresponsiveGameReopens > attempt) {
                        "a re-front, the run's last try (this Android version does not let the bot close the game)"
                    } else {
                        "closing try $attempt/$MAX_UNRESPONSIVE_GAME_REOPENS_PER_RUN"
                    }
                MessageLog.w(TAG, "[RECOVERY] The game stopped responding on a screen the bot knows (its own taps still reach the screen): $tried ${reopenOutcomeWords(reopen)}.")
                sameTurn.reset()
                backStreak.reset()
                consecutiveUnknownScreenCount = 0
                lobbyReentryAttempts = 0
                consecutiveDialogTicks = 0
                dialogStopAt = dialogTicksBeforeStop
                cutsceneStopAt = maxCutsceneAdvanceBeforeStop
                return
            }
        }
        MessageLog.w(TAG, "[RECOVERY] Stopping for taps that changed nothing: own-input probe $ownInput, reason ${key ?: "none"}.")
        key?.let { requestAccessibilityHalt(it) }
        throw InterruptedException(if (key == GAME_NOT_RESPONDING) "$message The bot's own taps still reached the screen, so the game stopped responding." else message)
    }

    /** Without the grant, the first threshold of a stuck episode probes once instead of rebinding; only taps Android dropped stop the run. */
    private fun stopIfTapsStopped(where: String) {
        if (rebindStep(StartModule.secureSettingsGrant) { game.ownInputReachesScreen() } != RebindStep.HALT) return
        requestAccessibilityHalt(A11Y_TAPS_STOPPED)
        throw InterruptedException("Android stopped delivering the bot's taps on $where. Turn UMA Auto+ off and on again in Settings > Accessibility, then press Start.")
    }

    private fun settleResumedCareerOrHalt() {
        game.settleResumedCareerAndCheckUnsettled()?.let { unsettled ->
            StartModule.queueStopKey = "RESUME_DIALOG_UNSETTLED"
            StartModule.queueStopReason = unsettled.message
            StartModule.queueStopRequested = true
            throw InterruptedException(unsettled.message)
        }
    }

    private fun recoverFromUnknownScreen(count: Int) {
        // Before every tap and the reopen rung: a restarted game shows the prompt again.
        if (DialogUtils.gameUpdatePromptShown(game.imageUtils)) DialogUtils.stopForGameUpdate()
        // Android's "isn't responding" dialog is a system window: no tap, nudge or rebind below reaches it.
        if (closesAnrDialog(unresponsiveGameReopens) && game.closeAnrDialog()) {
            unresponsiveGameReopens++
            val reopen = game.relaunchAfterAnrClose()
            invalidateDateReadState()
            MessageLog.w(
                TAG,
                "[RECOVERY] Android reported the game as not responding; pressed Close app and relaunched it " +
                    "(closing try $unresponsiveGameReopens/$MAX_UNRESPONSIVE_GAME_REOPENS_PER_RUN): ${reopenOutcomeWords(reopen)}.",
            )
            sameTurn.reset()
            consecutiveUnknownScreenCount = 0
            lobbyReentryAttempts = 0
            return
        }
        if (count == 1) {
            blankTransitionWatch.reset()
            // First unrecognized tick: clear a notification shade that may be covering the top-region anchors.
            dismissNotificationShade("unknown screen")
        }

        // Story / chain support-card events (e.g. Air Shakur's "Both High and Low") open with an intro cutscene to tap through before the choices
        // render. There is no choice horseshoe then, so every other screen check misses; the bottom-left Skip pill renders only during these cutscenes
        // and is the signal to body-tap (the misc skip handler only knows the distinct `skip` template). Bounded by maxCutsceneAdvanceBeforeStop.
        if (isEventCutsceneSkipPillVisible()) {
            if (count >= cutsceneStopAt) {
                cutsceneRebinds.closeLast()
                if (shouldTryStrongToggle(cutsceneRebinds, game.strongToggleUsed)) {
                    cutsceneRebinds.record(game.strongToggleAccessibilityService())
                    cutsceneStopAt = count + STRONG_TOGGLE_GRACE_TICKS
                } else {
                    game.imageUtils.saveBitmap(filename = "event_cutscene_stuck", fullRes = true)
                    stopForStuckInput(
                        cutsceneRebinds,
                        "Bot stuck advancing an event cutscene for $count consecutive cycles. Stopping. " +
                            "A screenshot was saved to the temp folder as event_cutscene_stuck.",
                    )
                    return
                }
            }
            if (count in cutsceneRebindThresholds) {
                if (count == cutsceneRebindThresholds.min()) {
                    cutsceneRebinds.start()
                    cutsceneStopAt = maxCutsceneAdvanceBeforeStop
                }
                if (StartModule.secureSettingsGrant) {
                    MessageLog.w(
                        TAG,
                        "[WARN] recoverFromUnknownScreen:: Event cutscene not advancing after $count taps - forcing an Accessibility Service rebind in case gesture dispatch died.",
                    )
                    cutsceneRebinds.record(game.forceRebindAccessibilityService())
                } else if (count == cutsceneRebindThresholds.min()) {
                    stopIfTapsStopped("an event cutscene")
                }
            }
            // Before the rebind ladder starts only: a stuck-input episode must not gain pill taps.
            if (count < cutsceneRebindThresholds.min()) setFastSkipIfOff("event screen")
            MessageLog.i(TAG, "[MISC] Event cutscene intro detected (Skip pill present); tapping to advance the dialogue toward the choices (tap $count).")
            game.tap(EVENT_CUTSCENE_ADVANCE_TAP_X, EVENT_CUTSCENE_ADVANCE_TAP_Y, taps = 1)
            return
        }

        // A mid-career bounce to the outer Home lobby (the 17:00 JST daily-reset reload, an app resume, a crash-to-title) is invisible to every
        // in-career check; the between-run path would treat it as a finished run, advance the rotation cursor and rebuild Training/TrainingEvent
        // on the wrong preset. Re-enter THIS career in place through the navigator instead. Gated at >=2 cycles (a one-frame misdetect must not
        // trigger it) and on careerScreenObservedThisTask (a bot started at the lobby must not launch a career on stale state); a failure falls
        // through to the standard ladder.
        if (count >= 2 && careerScreenObservedThisTask && lobbyReentryAttempts < maxLobbyReentryAttempts) {
            val navigator = CareerLaunchNavigator(game.myContext)
            navigator.attachLiveGame(game)
            if (navigator.isOnHomeScreen()) {
                lobbyReentryAttempts++
                SessionTally.lobbyReentries.incrementAndGet()
                MessageLog.w(TAG, "[RECOVERY] Detected the game's Home lobby mid-career (likely a daily-reset bounce). Re-entering the in-progress career in place (attempt $lobbyReentryAttempts/$maxLobbyReentryAttempts)...")
                val result = navigator.navigate(reuseLastLaunchSetup = true, resumeInProgressCareer = true)
                if (result.success && !result.careerLaunched) {
                    MessageLog.i(TAG, "[RECOVERY] Re-entered the career via the navigator; settling any restored dialogs before resuming the in-career loop.")
                    bHasCheckedDateThisTurn = false
                    date.lastUpdateSucceeded = false
                    onCareerReenteredFromLobby()
                    game.wait(1.0)
                    settleResumedCareerOrHalt()
                    consecutiveUnknownScreenCount = 0
                    lobbyReentryAttempts = 0
                    return
                }
                if (result.reasonKey == "CAREER_SLOT_EMPTY_MID_RUN") {
                    val reason =
                        "Stopped: mid-career lobby recovery found no in-progress career to re-enter (game opened fresh career setup). " +
                            "No new career was started and no TP was spent."
                    MessageLog.e(TAG, "[RECOVERY] $reason")
                    StartModule.queueStopKey = "CAREER_SLOT_EMPTY_MID_RUN"
                    StartModule.queueStopReason = reason
                    StartModule.queueStopRequested = true
                    throw InterruptedException(reason)
                }
                midCareerLobbyReentryHaltKey(result.success, result.reasonKey)?.let { haltKey ->
                    val reason =
                        result.failureReason.ifBlank {
                            "Stopped: mid-career lobby recovery could not tap the game ($haltKey)."
                        }
                    MessageLog.e(TAG, "[RECOVERY] $reason")
                    requestAccessibilityHalt(haltKey)
                    throw InterruptedException(reason)
                }
                MessageLog.w(TAG, "[RECOVERY] Lobby re-entry failed (${result.failureReason.ifBlank { "fresh career launch refused" }}); falling through to the standard recovery ladder.")
            }
        }

        // A blank white/black or uniform striped loading wipe that holds unchanged across ticks is a stalled transition,
        // not a dead gesture dispatcher: reopen early instead of wasting two Accessibility Service rebinds.
        val blankTransitionStuck =
            careerScreenObservedThisTask &&
                !OwnUiForeground.resumed &&
                blankTransitionWatch.record(game.frozenFrameGridOf(game.imageUtils.getSourceBitmap()), System.currentTimeMillis())

        // MuMu can leave the Accessibility Service "enabled" while gesture dispatch silently dies, so the string check passes and blind taps no-op,
        // wedging even a recognizable screen to the stop cap. Past a normal transition, force a hard off->on rebind. Falls through to the stop if it
        // cannot help (e.g. WRITE_SECURE_SETTINGS missing).
        if (count in gestureRebindThresholds) {
            if (!blankTransitionStuck) {
                if (count == gestureRebindThresholds.min()) unknownScreenRebinds.start()
                if (StartModule.secureSettingsGrant) {
                    MessageLog.w(
                        TAG,
                        "[WARN] recoverFromUnknownScreen:: Stuck for $count cycles - forcing an Accessibility Service rebind in case gesture dispatch died silently.",
                    )
                    unknownScreenRebinds.record(game.forceRebindAccessibilityService())
                } else if (count == gestureRebindThresholds.min()) {
                    stopIfTapsStopped("an unrecognized screen")
                }
            }
        }

        // Last resort: reopen the game, for a GAME-side soft-lock a rebind cannot fix or a game that has gone away. Gated to a career in
        // progress (careerScreenObservedThisTask) so a bot parked at the lobby never relaunches, bounded by [maxGameRestartAttempts].
        // Each attempt resets the unknown-screen budget so a cold boot has time to land; the career resumes via Continue Career.
        // The reopen acts before anything is logged.
        if (shouldRelaunchGame(count, gameRestartThreshold, gameRestartAttemptsThisEpisode, maxGameRestartAttempts, careerScreenObservedThisTask, earlyBlankTransition = blankTransitionStuck)) {
            unknownScreenRebinds.closeLast()
            blankTransitionWatch.reset()
            gameRestartAttemptsThisEpisode++
            val reopen = game.reopenGame(gameRestartAttemptsThisEpisode)
            if (reopen != GameReopen.NOT_DISPATCHED) {
                invalidateDateReadState()
                val detail =
                    if (blankTransitionStuck) {
                        "Stuck on an unchanged blank or striped transition screen for $count cycles; skipping gesture rebinds and reopening the game"
                    } else {
                        "Stuck for $count cycles and gesture rebinds did not help - reopening the game"
                    }
                MessageLog.w(
                    TAG,
                    "[RECOVERY] $detail (attempt $gameRestartAttemptsThisEpisode/$maxGameRestartAttempts): ${reopenOutcomeWords(reopen)}.",
                )
                // Fresh window for the reopened game: the lobby re-entry branch resumes the career. If the game did not come back,
                // the counter climbs to the threshold again and the next attempt fires.
                sameTurn.reset()
                consecutiveUnknownScreenCount = 0
                lobbyReentryAttempts = 0
                return
            }
            MessageLog.w(TAG, "[RECOVERY] The game could not be reopened; falling through to the standard stop.")
        }

        val dialogBannerUp = DialogUtils.check(game.imageUtils)
        if (dialogBannerUp) {
            MessageLog.w(TAG, "[WARN] recoverFromUnknownScreen:: A dialog banner is present but could not be identified (tick $count). Closing it.")
            if (ButtonClose.click(game.imageUtils)) {
                game.wait(0.5)
                return
            }
            // The Trackblazer Shop "lineup has been refreshed" dialog has Cancel/Shop buttons and flaky title OCR, so getDialog fails to name it and it
            // would be unclosable (it killed a queue after 25 stuck cycles). ButtonShop renders only on shop dialogs, so tapping it enters the shop; it
            // no-ops on any other dialog.
            if (ButtonShop.click(game.imageUtils)) {
                MessageLog.i(TAG, "[INFO] recoverFromUnknownScreen:: Entered the Shop via its button on an unidentified shop dialog.")
                game.wait(1.0)
                return
            }
            MessageLog.w(TAG, "[WARN] recoverFromUnknownScreen:: No Close or Shop button found on the unidentified dialog; nudging instead.")
        }

        if (count >= maxUnknownScreenBeforeStop) {
            unknownScreenRebinds.closeLast()
            game.imageUtils.saveBitmap(filename = "unknown_screen_stuck", fullRes = true)
            // If a relaunch was tried and no game screen came back, the game is unrecoverable: flag it so the queue PAUSES instead of launching the next
            // run onto a dead/foreign screen, regardless of stopOnError. A stop with no relaunch attempted stays a generic error.
            if (stopIsGameUnrecoverable(gameRestartAttemptsThisEpisode)) {
                StartModule.gameRecoveryFailed = true
                MessageLog.e(
                    TAG,
                    "[RECOVERY] The game could not be recovered after $gameRestartAttemptsThisEpisode reopen " +
                        "attempt(s); the bot is on an unrecognized screen. Pausing the queue.",
                )
            }
            val reason =
                "Bot stuck on an unrecognized screen for $count consecutive cycles. Stopping. " +
                    "A screenshot was saved to the temp folder as unknown_screen_stuck."
            // An unrecognized screen may be the game's fault, so issued rebinds prove nothing about input here; a refused one proves the repair could not be tried.
            if (unknownScreenRebinds.refused > 0 && !StartModule.gameRecoveryFailed) requestAccessibilityHalt(A11Y_GRANT_MISSING)
            throw InterruptedException(reason)
        }

        // Award/ceremony screens (the first-time trophy popup after a finals win, ending cards) have no dialog banner and no Cancel button.
        // Never tap generic OK while either a dialog banner or ButtonCancel is present on the same frame.
        val recoveryBitmap = game.imageUtils.getSourceBitmap()
        val cancelButtonPresent = ButtonCancel.check(game.imageUtils, sourceBitmap = recoveryBitmap)
        if (allowUnknownScreenGenericOk(dialogBannerUp, cancelButtonPresent) && ButtonOk.click(game.imageUtils, sourceBitmap = recoveryBitmap)) {
            MessageLog.i(TAG, "[INFO] recoverFromUnknownScreen:: Dismissed an unrecognized screen via its OK button.")
            game.wait(1.0)
            return
        }
        // First-win trophy popups use Close instead of OK (the URA Finals dirt-champion trophy sat through OK attempts and both nudges).
        if (ButtonClose.click(game.imageUtils)) {
            MessageLog.i(TAG, "[INFO] recoverFromUnknownScreen:: Dismissed an unrecognized screen via its Close button.")
            game.wait(1.0)
            return
        }
        // Post-turn result / event screens (GOAL COMPLETE!, race results, achievement and hint popups) advance via Next or Skip, not OK/Close. Tap
        // the affordance directly; each no-ops when absent, and the screen is already unknown so advancing is safe.
        if (ButtonNext.click(game.imageUtils)) {
            MessageLog.i(TAG, "[INFO] recoverFromUnknownScreen:: Advanced a result/continue screen via its Next button.")
            game.wait(1.0)
            return
        }
        if (ButtonNextRaceEnd.click(game.imageUtils)) {
            MessageLog.i(TAG, "[INFO] recoverFromUnknownScreen:: Advanced a race-result screen via its Next button.")
            runCatching { racing.clearActiveRaceAttempt() }
            game.wait(1.0)
            return
        }
        if (ButtonSkip.click(game.imageUtils)) {
            MessageLog.i(TAG, "[INFO] recoverFromUnknownScreen:: Skipped through a result/event screen via its Skip button.")
            game.wait(1.0)
            return
        }
        if (!dialogBannerUp) {
            val probeBmp = game.imageUtils.getSourceBitmap()
            if (Racing.isLetterboxedRaceScene(SparkPixelSampler { x, y -> probeBmp.getPixel(x, y) }, probeBmp.width, probeBmp.height)) {
                val (cx, cy) = Racing.raceFallbackTapPoint(isLetterboxed = true, width = probeBmp.width, height = probeBmp.height)
                MessageLog.i(TAG, "[INFO] recoverFromUnknownScreen:: Letterboxed scene detected; tapping picture centre ($cx, $cy).")
                game.tap(cx, cy, taps = 1)
                return
            }
        }
        val (nudgeX, nudgeY) = unknownScreenNudge(count, dialogBannerUp)
        game.tap(nudgeX, nudgeY, taps = 1)
    }
}
