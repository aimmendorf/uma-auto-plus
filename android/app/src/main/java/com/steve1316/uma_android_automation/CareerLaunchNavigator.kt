package com.steve1316.uma_android_automation

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.os.SystemClock
import com.steve1316.automation_library.data.SharedData
import com.steve1316.automation_library.utils.BotService
import com.steve1316.automation_library.utils.MessageLog
import com.steve1316.automation_library.utils.MyAccessibilityService
import com.steve1316.automation_library.utils.SettingsHelper
import com.steve1316.uma_android_automation.bot.SkillListExitConfirmResult
import com.steve1316.uma_android_automation.bot.SkillListExitDialogRead
import com.steve1316.uma_android_automation.bot.confirmValidatedSkillListExitResult
import com.steve1316.uma_android_automation.components.isGestureAborted
import com.steve1316.uma_android_automation.bot.CareerFinalizeGate
import com.steve1316.uma_android_automation.bot.ConnectionOutageBudget
import com.steve1316.uma_android_automation.bot.OwnUiForeground
import com.steve1316.uma_android_automation.bot.STUCK_ON_SCREEN
import com.steve1316.uma_android_automation.bot.navigatorStuckKey
import com.steve1316.uma_android_automation.bot.EvolutionOcrBlock
import com.steve1316.uma_android_automation.bot.SkillEvolutionDevice
import com.steve1316.uma_android_automation.bot.SkillEvolutionFrame
import com.steve1316.uma_android_automation.bot.SkillEvolutionOutcome
import com.steve1316.uma_android_automation.bot.SkillEvolutionRunner
import com.steve1316.uma_android_automation.bot.analyzeSkillEvolutionFrameDetailed
import com.steve1316.uma_android_automation.bot.isAllowedSkillEvolutionFollowUpTitle
import com.steve1316.uma_android_automation.bot.isSkillEvolutionConfirmEnabled
import com.steve1316.uma_android_automation.bot.isSkillEvolutionTitle
import com.steve1316.uma_android_automation.types.BoundingBox
import com.steve1316.uma_android_automation.bot.GAME_NOT_RESPONDING
import com.steve1316.uma_android_automation.bot.GameReopen
import com.steve1316.uma_android_automation.bot.reopenOutcomeWords
import com.steve1316.uma_android_automation.bot.stuckCountAfter
import com.steve1316.uma_android_automation.bot.stuckKeyAfterProbe
import com.steve1316.uma_android_automation.bot.A11Y_TAPS_STOPPED
import com.steve1316.uma_android_automation.bot.RebindStep
import com.steve1316.uma_android_automation.bot.rebindStep
import com.steve1316.uma_android_automation.bot.CoordinateTap
import com.steve1316.uma_android_automation.bot.dismissUmaOutingPopup
import com.steve1316.uma_android_automation.bot.campaigns.GrandConcert
import com.steve1316.uma_android_automation.bot.misc.GameExtrasDevice
import com.steve1316.uma_android_automation.bot.FinalizeVerdict
import com.steve1316.uma_android_automation.bot.Game
import com.steve1316.uma_android_automation.bot.LaunchDeckObservation
import com.steve1316.uma_android_automation.bot.LaunchTransactionGate
import com.steve1316.uma_android_automation.bot.RosterEntryDiagnostics
import com.steve1316.uma_android_automation.bot.RosterEntryObservation
import com.steve1316.uma_android_automation.bot.launchBorrowFromTap
import com.steve1316.uma_android_automation.bot.launchDeckLogLine
import com.steve1316.uma_android_automation.bot.GrandConcertScenario
import com.steve1316.uma_android_automation.bot.GrandmastersScenario
import com.steve1316.uma_android_automation.bot.rotationSlotScenarioMismatch
import com.steve1316.uma_android_automation.bot.SPARK_UNREADABLE_NAME
import com.steve1316.uma_android_automation.bot.SparkChooserProfile
import com.steve1316.uma_android_automation.bot.SparkConfirmationPill
import com.steve1316.uma_android_automation.bot.SparkSpendDiagnostics
import com.steve1316.uma_android_automation.bot.SparkKeepPolicy
import com.steve1316.uma_android_automation.bot.SparkKeepVerdict
import com.steve1316.uma_android_automation.bot.SparkPagerResolution
import com.steve1316.uma_android_automation.bot.SparkReadAuthority
import com.steve1316.uma_android_automation.bot.SparkReadAuthorityResult
import com.steve1316.uma_android_automation.bot.SparkReadReconcile
import com.steve1316.uma_android_automation.bot.SparkReconcileRefusal
import com.steve1316.uma_android_automation.bot.SparkRerollGate
import com.steve1316.uma_android_automation.bot.SparkRerollPolicy
import com.steve1316.uma_android_automation.bot.SparkRerollTransaction
import com.steve1316.uma_android_automation.bot.SparkRowFact
import com.steve1316.uma_android_automation.bot.SparkRowKind
import com.steve1316.uma_android_automation.bot.SparkScanTermination
import com.steve1316.uma_android_automation.bot.SparkScrollMerge
import com.steve1316.uma_android_automation.bot.SparkSelectionAction
import com.steve1316.uma_android_automation.bot.SparkSelectionInputs
import com.steve1316.uma_android_automation.bot.SparkSelectionPolicy
import com.steve1316.uma_android_automation.bot.SparkSetReading
import com.steve1316.uma_android_automation.bot.SparkSetSide
import com.steve1316.uma_android_automation.bot.SparkSideBreakdown
import com.steve1316.uma_android_automation.bot.SparkStarEvidence
import com.steve1316.uma_android_automation.bot.SparkTextNorm
import com.steve1316.uma_android_automation.bot.SparkTxState
import com.steve1316.uma_android_automation.bot.SparkWhiteClass
import com.steve1316.uma_android_automation.bot.finalizeVerdictUsable
import com.steve1316.uma_android_automation.bot.keepDialogVerdict
import com.steve1316.uma_android_automation.bot.CompleteCareerBalances
import com.steve1316.uma_android_automation.bot.classifyCompleteCareerBalances
import com.steve1316.uma_android_automation.bot.popupContradictsVerifiedBalance
import com.steve1316.uma_android_automation.bot.blockResolvableByDialog
import com.steve1316.uma_android_automation.bot.dialogBalanceResolvesBlock
import com.steve1316.uma_android_automation.bot.FinalizeDecision
import com.steve1316.uma_android_automation.bot.SkillSpendTelemetry
import com.steve1316.uma_android_automation.bot.sanitizeOcrExcerpt
import com.steve1316.uma_android_automation.bot.SparkPagerAction
import com.steve1316.uma_android_automation.bot.SparkPagerNav
import com.steve1316.uma_android_automation.bot.SparkPagerRepaint
import com.steve1316.uma_android_automation.bot.classifySparkPagerRepaint
import com.steve1316.uma_android_automation.bot.resolvePagerSide
import com.steve1316.uma_android_automation.bot.sparkPagerDotSide
import com.steve1316.uma_android_automation.bot.sparkSelectionDrivable
import com.steve1316.uma_android_automation.bot.sparkWhiteClass
import com.steve1316.uma_android_automation.bot.isTurfAptitude
import com.steve1316.uma_android_automation.bot.sparkPagerClosing
import com.steve1316.uma_android_automation.bot.sparkReadsAgree
import com.steve1316.uma_android_automation.components.*
import com.steve1316.uma_android_automation.bot.QuickModeAction
import com.steve1316.uma_android_automation.bot.QuickModePlanner
import com.steve1316.uma_android_automation.utils.BoundedExecution
import com.steve1316.uma_android_automation.utils.CanonicalScreen
import com.steve1316.uma_android_automation.utils.CustomImageUtils
import com.steve1316.uma_android_automation.utils.OutcomeCorpus
import com.steve1316.uma_android_automation.utils.OwnInputProbeResult
import com.steve1316.uma_android_automation.utils.PersistentSkipStateLog
import com.steve1316.uma_android_automation.utils.pillVisible
import com.steve1316.uma_android_automation.utils.PostCareerScreenProbes
import com.steve1316.uma_android_automation.utils.TitleScreenProbe
import com.steve1316.uma_android_automation.utils.TraineeInDeckProbe
import com.steve1316.uma_android_automation.utils.TrainingSelectionProbe
import com.steve1316.uma_android_automation.utils.VeteranIdentityCatalog
import com.steve1316.uma_android_automation.utils.ProgressEvent
import com.steve1316.uma_android_automation.utils.ProgressTracker
import com.steve1316.uma_android_automation.utils.QuickModeGeometry
import com.steve1316.uma_android_automation.utils.QuickModeOption
import com.steve1316.uma_android_automation.utils.RosterScanPolicy
import com.steve1316.uma_android_automation.utils.grandConcertCareerCompleteScreenPresent
import com.steve1316.uma_android_automation.utils.grandConcertConcertPendingScreenPresent
import com.steve1316.uma_android_automation.utils.InCareerSkipFix
import com.steve1316.uma_android_automation.utils.PersistentSkipState
import com.steve1316.uma_android_automation.utils.SKIP_PILL_CENTRE_X_FRACTION
import com.steve1316.uma_android_automation.utils.SKIP_PILL_CENTRE_Y_FRACTION
import com.steve1316.uma_android_automation.utils.ScreenBand
import com.steve1316.uma_android_automation.utils.gameY
import com.steve1316.uma_android_automation.utils.isMappedSurface
import com.steve1316.uma_android_automation.utils.onScreen
import com.steve1316.uma_android_automation.utils.rememberScreenTopInset
import com.steve1316.uma_android_automation.utils.SkipFixOutcome
import com.steve1316.uma_android_automation.utils.classifyPersistentSkip
import com.steve1316.uma_android_automation.utils.skipOffPillByColour
import com.steve1316.uma_android_automation.utils.isLaunchQuickModePrompt
import com.steve1316.uma_android_automation.utils.quickModeDialogPresent
import com.steve1316.uma_android_automation.utils.quickModeSelectedIndex
import com.steve1316.uma_android_automation.utils.SPARKS_CONFIRM_GEOMETRY
import com.steve1316.uma_android_automation.utils.SPARKS_SCREEN_GEOMETRY
import com.steve1316.uma_android_automation.utils.SPARK_CONFIRMATION_CANCEL_X
import com.steve1316.uma_android_automation.utils.SPARK_CONFIRMATION_CANCEL_Y
import com.steve1316.uma_android_automation.utils.SPARK_CONFIRMATION_CONFIRM_X
import com.steve1316.uma_android_automation.utils.SPARK_CONFIRMATION_CONFIRM_Y
import com.steve1316.uma_android_automation.utils.SPARK_CONFIRMATION_SET_NAME_OCR_REGION
import com.steve1316.uma_android_automation.utils.SPARK_INTRO_BUTTON_X
import com.steve1316.uma_android_automation.utils.SPARK_INTRO_BUTTON_Y
import com.steve1316.uma_android_automation.utils.SPARK_INTRO_TITLE_OCR_REGION
import com.steve1316.uma_android_automation.utils.SPARK_PAGER_CONFIRM_X
import com.steve1316.uma_android_automation.utils.SPARK_PAGER_CONFIRM_Y
import com.steve1316.uma_android_automation.utils.SPARK_PAGER_GEOMETRY
import com.steve1316.uma_android_automation.utils.SPARK_PAGER_HEADING_OCR_REGION
import com.steve1316.uma_android_automation.utils.SPARK_REROLLED_TITLE_OCR_REGION
import com.steve1316.uma_android_automation.utils.SparkListGeometry
import com.steve1316.uma_android_automation.utils.SparkPixelSampler
import com.steve1316.uma_android_automation.utils.SupportDeckTypeProbe
import com.steve1316.uma_android_automation.utils.FinalConfirmationMode
import com.steve1316.uma_android_automation.utils.FinalConfirmationTabGeometry
import com.steve1316.uma_android_automation.utils.classifyFinalConfirmationMode
import com.steve1316.uma_android_automation.utils.finalConfirmationScreenPresent
import com.steve1316.uma_android_automation.utils.LEGACY_EXPECTED_ANCESTORS
import com.steve1316.uma_android_automation.utils.LegacyAncestorBlock
import com.steve1316.uma_android_automation.utils.BorrowCardFilterHelper
import com.steve1316.uma_android_automation.utils.BorrowFilterResult
import com.steve1316.uma_android_automation.utils.LegacyCardState
import com.steve1316.uma_android_automation.utils.LegacyGridCell
import com.steve1316.uma_android_automation.utils.LegacyLineageAccumulator
import com.steve1316.uma_android_automation.utils.LegacyParentPicker
import com.steve1316.uma_android_automation.utils.LegacyRatingCellResolution
import com.steve1316.uma_android_automation.utils.LegacySource
import com.steve1316.uma_android_automation.utils.LegacyTarget
import com.steve1316.uma_android_automation.utils.legacyNameOcrRegion
import com.steve1316.uma_android_automation.utils.readLegacySparkRows
import com.steve1316.uma_android_automation.bot.LineageAncestorObservation
import com.steve1316.uma_android_automation.bot.LineageFactorObservation
import com.steve1316.uma_android_automation.bot.assembleLineageEvent
import com.steve1316.uma_android_automation.bot.serializeLineageEvent
import com.steve1316.uma_android_automation.utils.TraineeGridScroll
import com.steve1316.uma_android_automation.utils.SparkRowCell
import com.steve1316.uma_android_automation.utils.TraineeNameMatcher
import com.steve1316.uma_android_automation.utils.TraineePositionStore
import com.steve1316.uma_android_automation.utils.keepDialogFrameIsCompleteSet
import com.steve1316.uma_android_automation.utils.parseSparkRowCells
import com.steve1316.uma_android_automation.utils.parseSparkRowCellsAligned
import com.steve1316.uma_android_automation.utils.parseSparkRowCellsWithEvidence
import com.steve1316.uma_android_automation.utils.sparkCellsLeadCorrectly
import com.steve1316.uma_android_automation.utils.sparkConfirmationStructurePresent
import com.steve1316.uma_android_automation.utils.sparkIntroStructurePresent
import com.steve1316.uma_android_automation.utils.sparkPagerActiveDotIndex
import com.steve1316.uma_android_automation.utils.sparkPagerStructurePresent
import com.steve1316.uma_android_automation.utils.sparkRerolledStructurePresent
import com.steve1316.uma_android_automation.utils.sparkWindowShowsListEnd
import com.steve1316.uma_android_automation.utils.DETAIL_TITLE_H
import com.steve1316.uma_android_automation.utils.DETAIL_TITLE_W
import com.steve1316.uma_android_automation.utils.DETAIL_TITLE_X
import com.steve1316.uma_android_automation.utils.DETAIL_TITLE_Y
import com.steve1316.uma_android_automation.utils.swipeCanonical
import com.steve1316.uma_scoring.scoreToRankLabel
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Visual medal classification stops at S+ (17,499); higher observed scores map deterministically via [scoreToRankLabel]. */
private const val VISUAL_RANK_UPPER_BOUND = 17_499

private val HIGH_RATING_VISUAL_REJECT_REASONS =
    setOf("visual_rating_mismatch", "visual_family_mismatch", "visual_family_unresolved")

internal data class OcrRegionPx(val x: Int, val y: Int, val w: Int, val h: Int)

internal fun scaleDetailsTitleBand(width: Int, height: Int): OcrRegionPx =
    OcrRegionPx(
        x = DETAIL_TITLE_X * width / 1080,
        y = DETAIL_TITLE_Y * height / 1920,
        w = DETAIL_TITLE_W * width / 1080,
        h = DETAIL_TITLE_H * height / 1920,
    )

internal fun isUmamusumeDetailsTitle(
    readFast: () -> String,
    readThresholdGrayscaleBand: () -> String,
    readMlKitBand: () -> String,
): Boolean {
    fun matches(read: () -> String): Boolean =
        try {
            read().uppercase().contains("DETAIL")
        } catch (e: InterruptedException) {
            throw e
        } catch (_: Exception) {
            false
        }
    return matches(readFast) || matches(readThresholdGrayscaleBand) || matches(readMlKitBand)
}

internal fun careerActualLogLine(actual: CareerEndActualScore, diagnostics: RosterEntryDiagnostics? = null): String {
    val base = "[CAREER_ACTUAL] seq=${actual.seq} actualScore=${actual.actualScore} actualRank=${actual.actualRank}"
    if (actual.actualScore != null && actual.actualRank != null) return base
    val rawRating =
        diagnostics?.rawRatingOcr
            ?.replace(Regex("""\s+"""), " ")
            ?.trim()
            ?.take(40)
            ?.let { "\"$it\"" }
            ?: "null"
    return "$base rawRatingOcr=$rawRating visualRank=${diagnostics?.visualRank} rankRejectReason=${diagnostics?.rankRejectReason}"
}

/** Null means no attempt. An attempted read, even a failed one, consumes this career's one Details observation. */
internal fun capturePostCareerActualScore(
    followsFinishedCareer: Boolean,
    seq: Long,
    previous: CareerEndActualScore?,
    isDetails: () -> Boolean,
    readHeader: () -> RosterEntryObservation,
): CareerEndActualScore? {
    if (!followsFinishedCareer || seq <= 0 || previous?.seq == seq || !isDetails()) return null
    val header = runCatching(readHeader).getOrElse {
        if (it is InterruptedException) throw it
        null
    }
    val rating = header?.rating
    if (rating == null || rating <= 0) {
        return CareerEndActualScore(seq, null, null)
    }
    val rejectReason = header.diagnostics?.rankRejectReason
    val resolvedRank =
        when {
            rating > VISUAL_RANK_UPPER_BOUND &&
                (rejectReason == null || rejectReason in HIGH_RATING_VISUAL_REJECT_REASONS) ->
                scoreToRankLabel(rating)
            rating <= VISUAL_RANK_UPPER_BOUND &&
                !header.rank.isNullOrBlank() &&
                rejectReason == null ->
                header.rank
            else -> null
        }
    if (resolvedRank.isNullOrBlank()) {
        return CareerEndActualScore(seq, null, null)
    }
    return CareerEndActualScore(seq, rating, resolvedRank)
}

internal fun careerActualJson(
    actual: CareerEndActualScore,
    ts: Long,
    launchTransactionId: String?,
    trainee: String?,
    scenario: String?,
): JSONObject =
    JSONObject()
        .put("type", "career_actual")
        .put("ts", ts)
        .put("seq", actual.seq)
        .put("launchTransactionId", launchTransactionId ?: JSONObject.NULL)
        .put("trainee", trainee ?: JSONObject.NULL)
        .put("scenario", scenario ?: JSONObject.NULL)
        .put("actualScore", actual.actualScore ?: JSONObject.NULL)
        .put("actualRank", actual.actualRank ?: JSONObject.NULL)

/**
 * The five stat-type counts from their "xN" badge reads, or null when no box read a digit: an absent badge reads empty
 * (zero of that type), but a deck always holds a card of some stat type, so five empty boxes mean the badges were not on
 * screen. tesseract_digits is non-deterministic on the leading "x" ("x1" reads "1" or "11"); the count is the trailing
 * glyph and single-digit (0-6 cards of one type), so the last digit is taken and larger misreads clamped.
 */
internal fun parseDeckTypeCounts(raws: List<String>, activeLegend: BooleanArray? = null): IntArray? {
    val digits = raws.map { raw -> raw.lastOrNull { it.isDigit() }?.digitToIntOrNull() }
    if (digits.all { it == null }) return null
    // A non-blank badge read without a digit (e.g. "x" or "X") means a badge was present but its
    // digit failed OCR; treat the row as unread rather than silently reporting 0 for that stat.
    if (raws.indices.any { digits[it] == null && raws[it].isNotBlank() }) return null
    val counts = IntArray(raws.size) { (digits[it] ?: 0).coerceIn(0, 6) }
    if (activeLegend != null && activeLegend.size >= counts.size) {
        if (counts.indices.any { (counts[it] > 0) != activeLegend[it] }) return null
    }
    return counts
}

/** Formats why [counts] is absent from the launch deck record, carrying the specific read failure reason when attempted. */
internal fun resolveDeckTypeCountsReason(
    counts: IntArray?,
    attempted: Boolean,
    failureReason: String?,
): String? =
    when {
        counts != null -> null
        attempted -> "read failed: ${failureReason ?: "no count badge read on the Support Formation screen"}"
        else -> "not read: this launch did not pass the Support Formation Start Career tap"
    }

/**
 * Whether a Borrow Card row's OCR text contains the user's preferred card/character name.
 * Both sides are lowercased and stripped to alphanumerics, so OCR line breaks, brackets, and
 * punctuation ("[Fire at My Heels]\nKitasan Black") cannot break a plain "kitasan black" match.
 * Pure so it is unit-testable without OpenCV.
 */
internal fun borrowRowMatchesPreference(rowText: String, preference: String): Boolean {
    val normRow = rowText.lowercase().filter { it.isLetterOrDigit() }
    val normPref = preference.lowercase().filter { it.isLetterOrDigit() }
    return normPref.isNotEmpty() && normRow.contains(normPref)
}

/**
 * After the bot finished a career, a career still in the game's slot means the game never took the
 * Finish (the daily reset bounced it). A career this navigation launched itself is not that one.
 * [careerInSlot] is read only when it can decide.
 */
internal fun careerStillInSlotAfterFinish(followsFinishedCareer: Boolean, newCareerLaunched: Boolean, careerInSlot: () -> Boolean): Boolean =
    followsFinishedCareer && !newCareerLaunched && careerInSlot()

/**
 * The word that confirms Home's CAREER button in an OCR read of its position: "CAREER", or the plain "Event" label below it. The
 * Missions screens keep the Home tab selected and show an "Event Missions" button in the same region, so a read naming Missions
 * is not the button.
 */
internal fun careerLabelWord(ocrText: String): String? {
    val upper = ocrText.uppercase()
    return when {
        upper.contains("CAREER") -> "CAREER"
        upper.contains("MISSION") -> null
        upper.contains("EVENT") -> "Event"
        else -> null
    }
}

/**
 * Whether an unrecognised screen gets a forced accessibility rebind (with the grant). The screen not moving says nothing about taps,
 * since the bot taps nothing there, so a rebind needs the own-input probe to not see the bot's tap arrive.
 */
internal fun unknownScreenNeedsRebind(probe: OwnInputProbeResult): Boolean = probe != OwnInputProbeResult.ARRIVED

/**
 * Whether an unrecognised screen gets the navigation's one Home-tab tap. Menu screens opened from another tab, such as Event Missions
 * or the Veteran Roster, show the Home tab unselected and so never read as Home. The tab must be on screen and the own-input probe must
 * see the bot's tap arrive; a lost or unread tap is left to the rebind.
 */
internal fun unknownScreenTapsHomeTab(homeTabRetried: Boolean, homeTabShows: () -> Boolean, probe: () -> OwnInputProbeResult): Boolean =
    !homeTabRetried && homeTabShows() && probe() == OwnInputProbeResult.ARRIVED

/** Back presses from Support Formation, the furthest setup screen past Trainee Select, to Trainee Select. */
internal const val TRAINEE_SELECT_MAX_BACKS = 2

/** A launch that still owes its trainee pick on a later setup screen (Start pressed there, or a missed Trainee Select) goes Back to pick her, within [TRAINEE_SELECT_MAX_BACKS]. */
internal fun backToTraineeSelect(traineeOwed: Boolean, backsPressed: Int): Boolean = traineeOwed && backsPressed < TRAINEE_SELECT_MAX_BACKS

/**
 * Whether a launch latch starts a new career: only after this navigation saw Home, since the game's own
 * intro after a relaunch latches it before Home too. A finalize never launches one.
 */
internal fun launchesNewCareer(finalizeToHome: Boolean, homeSeen: Boolean): Boolean = !finalizeToHome && homeSeen

/**
 * Whether a latched navigation exports [NavigationResult.careerLaunched]. Only true when this navigation saw a
 * real career-creation screen (Pre-Run Confirmation, or Cinematic Intro / Launch Quick Mode Prompt after
 * entering the launch flow from Home), never when a direct start or restart on an existing career latched on
 * a bare Skip-pill [LaunchScreenState.TAP_TO_CONTINUE] or an in-career [LaunchScreenState.CINEMATIC_INTRO].
 */
internal fun exportsCareerLaunched(careerLaunchInitiated: Boolean, launchScreenSeen: Boolean): Boolean =
    careerLaunchInitiated && launchScreenSeen

/**
 * True when a latched launch-zone screen proves a career is already past Start Career (e.g. a
 * prior between-run navigator tapped Start Career and the current pass sees the opening cinematic,
 * Quick Mode prompt, or an in-career tap-to-continue screen). PRE_RUN_CONFIRMATION alone does not
 * qualify because its mode and deck gates have not passed yet.
 */
internal fun isPostStartCareerScreen(state: CareerLaunchNavigator.LaunchScreenState): Boolean =
    state == CareerLaunchNavigator.LaunchScreenState.CINEMATIC_INTRO ||
        state == CareerLaunchNavigator.LaunchScreenState.QUICK_MODE_PROMPT ||
        state == CareerLaunchNavigator.LaunchScreenState.TAP_TO_CONTINUE

internal data class LaunchLatchUpdate(
    val careerLaunchInitiated: Boolean = false,
    val newCareerLaunched: Boolean = false,
    val careerLaunchScreenSeen: Boolean = false,
    val careerStartTapped: Boolean = false,
    val careerLaunchAccepted: Boolean = false,
)

/**
 * Whether [detectedState] proves a fresh career launch rather than resuming an existing career on
 * a bare Skip pill or an in-career cutscene.
 */
private fun isRealCareerLaunchScreen(
    detectedState: CareerLaunchNavigator.LaunchScreenState,
    finalizeToHomeMode: Boolean,
    launchFlowEntered: Boolean,
): Boolean =
    !finalizeToHomeMode &&
        (detectedState == CareerLaunchNavigator.LaunchScreenState.PRE_RUN_CONFIRMATION ||
            (launchFlowEntered && detectedState != CareerLaunchNavigator.LaunchScreenState.TAP_TO_CONTINUE))

/**
 * Updates the navigator's launch-progress latches for [detectedState] once [RosterLivenessPolicy]
 * allows latching and any previous career's post-run screens are behind us. Returning [current]
 * unchanged keeps pre-roster Skip pills, finished-career epilogue pills before Home, and non-launch
 * screens from poisoning the detector or faking a career start.
 */
internal fun preservePendingOnLaunchRestart(
    preservePendingLaunchTransaction: Boolean,
    priorLaunchAccepted: Boolean,
): Boolean = preservePendingLaunchTransaction || priorLaunchAccepted

internal fun applyLaunchStateLatch(
    detectedState: CareerLaunchNavigator.LaunchScreenState,
    rosterSelectionPending: Boolean,
    finalizeToHomeMode: Boolean,
    launchFlowEntered: Boolean,
    current: LaunchLatchUpdate,
    previousCareerScreensAhead: Boolean = false,
    loadingConfirmsTransition: Boolean = true,
): LaunchLatchUpdate {
    if (detectedState == CareerLaunchNavigator.LaunchScreenState.TP_RESTORE_DIALOG ||
        (detectedState == CareerLaunchNavigator.LaunchScreenState.RECOVER_TP_QUANTITY && launchFlowEntered)
    ) {
        // Reaching a TP-short prompt after clicking Start Career proves the game rejected that
        // Start Career tap instead of starting a career; clear careerStartTapped until Start Career
        // is clicked again after TP is restored.
        return current.copy(careerStartTapped = false, careerLaunchAccepted = false)
    }
    if (((detectedState == CareerLaunchNavigator.LaunchScreenState.GAME_LOADING && loadingConfirmsTransition) ||
            detectedState == CareerLaunchNavigator.LaunchScreenState.ACTIVE_TRAINING_MENU) &&
        current.careerStartTapped &&
        exportsCareerLaunched(current.careerLaunchInitiated, current.careerLaunchScreenSeen) &&
        !previousCareerScreensAhead &&
        !finalizeToHomeMode
    ) {
        return current.copy(careerLaunchAccepted = true)
    }
    val isLatchState =
        detectedState == CareerLaunchNavigator.LaunchScreenState.PRE_RUN_CONFIRMATION ||
            detectedState == CareerLaunchNavigator.LaunchScreenState.CINEMATIC_INTRO ||
            detectedState == CareerLaunchNavigator.LaunchScreenState.QUICK_MODE_PROMPT ||
            detectedState == CareerLaunchNavigator.LaunchScreenState.TAP_TO_CONTINUE
    if (!isLatchState || previousCareerScreensAhead || !RosterLivenessPolicy.mayLatchCareerLaunch(rosterSelectionPending)) return current
    val entered = launchFlowEntered || current.careerLaunchScreenSeen
    val postStart = entered && isPostStartCareerScreen(detectedState)
    val atConfirm = detectedState == CareerLaunchNavigator.LaunchScreenState.PRE_RUN_CONFIRMATION
    return LaunchLatchUpdate(
        careerLaunchInitiated = true,
        newCareerLaunched = current.newCareerLaunched || launchesNewCareer(finalizeToHomeMode, homeSeen = launchFlowEntered),
        careerLaunchScreenSeen = current.careerLaunchScreenSeen || isRealCareerLaunchScreen(detectedState, finalizeToHomeMode, launchFlowEntered),
        careerStartTapped = current.careerStartTapped || postStart,
        careerLaunchAccepted = if (atConfirm) false else current.careerLaunchAccepted || postStart,
    )
}

/**
 * Whether a launch proves its career's scenario: only one that advanced Scenario Select on the run's scenario and then latched. A launch
 * begun past Scenario Select never read the game's preselected scenario, and a resume's in-career Skip pill latches with no pick at all.
 */
internal fun launchPickedScenario(careerLaunchInitiated: Boolean, scenarioSelectAdvanced: Boolean): Boolean = careerLaunchInitiated && scenarioSelectAdvanced

/** The canonical scenario name picked by this launch, or empty when Scenario Select did not advance or the launch did not latch. */
internal fun launchPickedScenarioName(
    careerLaunchInitiated: Boolean,
    scenarioSelectAdvanced: Boolean,
    pickedScenario: String,
): String =
    if (launchPickedScenario(careerLaunchInitiated, scenarioSelectAdvanced) && pickedScenario.isNotBlank()) {
        GrandConcertScenario.normalizeScenarioKey(pickedScenario)
    } else {
        ""
    }

/** Maximum consecutive missed ButtonNext clicks on a confirmed Legacy Select screen before failing the launch. */
internal const val LEGACY_NEXT_MAX_RETRIES = 3

/** Outcome of the post-Auto-Select step on Legacy Select. */
internal enum class LegacyPostAutoSelectOutcome {
    /** Next clicked cleanly; wait and continue the launch loop. */
    ADVANCED,

    /** Legacy Select is no longer confirmed on screen (e.g. after Sparks capture); re-detect without clicking Next or halting. */
    REDETECT_SCREEN,

    /** Legacy Select is still on screen but Next did not click yet; wait and retry Next within the retry cap. */
    RETRY_NEXT,

    /** Next failed across the retry cap on a confirmed Legacy Select screen; halt safely. */
    FAILED,
}

/**
 * Decides whether to send the fixed-coordinate Sparks close tap (538, 1774).
 * That coordinate lands directly on the bottom nav bar's Home tab on Legacy Select, so a close tap
 * is allowed only when the Sparks view was proven open and Legacy Select is not already visible.
 */
internal fun shouldTapLegacySparksClose(
    sparksViewProvenOpen: Boolean,
    legacySelectVisible: Boolean,
): Boolean = sparksViewProvenOpen && !legacySelectVisible

internal fun runLegacySparksCloseLoop(
    sparksViewProvenOpen: Boolean,
    isLegacySelectVisible: () -> Boolean,
    isStillInSparks: () -> Boolean,
    clickCloseButton: () -> Boolean,
    tapFixedClose: () -> Unit,
    waitAfterTap: () -> Unit,
    maxAttempts: Int = 3,
): Boolean {
    if (!sparksViewProvenOpen) return false
    repeat(maxAttempts) {
        if (!shouldTapLegacySparksClose(sparksViewProvenOpen = true, legacySelectVisible = isLegacySelectVisible())) {
            return true
        }
        if (!isStillInSparks()) return false
        if (!clickCloseButton()) {
            tapFixedClose()
        }
        waitAfterTap()
        if (isLegacySelectVisible()) return true
    }
    return false
}

/**
 * Pure decision for `handleLegacySelectScreen()` once Auto-Select has already run:
 * 1. Runs optional passive lineage capture (fail-open; [InterruptedException] propagates).
 * 2. Re-verifies Legacy Select on a fresh capture before clicking Next, returning
 *    [LegacyPostAutoSelectOutcome.REDETECT_SCREEN] when Legacy Select is not confirmed so Next is
 *    never clicked on Home or another screen.
 * 3. Clicks Next; on a miss, re-verifies Legacy Select: if the screen already moved away, returns
 *    [LegacyPostAutoSelectOutcome.REDETECT_SCREEN]; if Legacy Select is still on screen, retries up to
 *    [maxNextRetries] times before returning [LegacyPostAutoSelectOutcome.FAILED].
 */
internal fun stepLegacySelectAfterAutoSelect(
    runLineageCapture: Boolean,
    captureLineage: () -> Unit,
    isLegacySelectVisible: () -> Boolean,
    clickNext: () -> Boolean,
    priorNextFailures: Int,
    maxNextRetries: Int = LEGACY_NEXT_MAX_RETRIES,
): LegacyPostAutoSelectOutcome {
    if (runLineageCapture) {
        try {
            captureLineage()
        } catch (e: InterruptedException) {
            throw e
        } catch (_: Exception) {
            // Passive lineage capture is observational and fail-open; re-detect Legacy Select below.
        }
    }
    if (!isLegacySelectVisible()) return LegacyPostAutoSelectOutcome.REDETECT_SCREEN
    if (clickNext()) return LegacyPostAutoSelectOutcome.ADVANCED
    if (!isLegacySelectVisible()) return LegacyPostAutoSelectOutcome.REDETECT_SCREEN
    return if (priorNextFailures + 1 < maxNextRetries) {
        LegacyPostAutoSelectOutcome.RETRY_NEXT
    } else {
        LegacyPostAutoSelectOutcome.FAILED
    }
}

/** Per-navigation retry counter for post-Auto-Select Legacy Select Next clicks. */
internal class LegacyPostAutoSelectState(
    val maxNextRetries: Int = LEGACY_NEXT_MAX_RETRIES,
) {
    var nextClickFailures: Int = 0
        private set

    fun reset() {
        nextClickFailures = 0
    }

    fun step(
        runLineageCapture: Boolean,
        captureLineage: () -> Unit,
        isLegacySelectVisible: () -> Boolean,
        clickNext: () -> Boolean,
    ): LegacyPostAutoSelectOutcome {
        val outcome =
            stepLegacySelectAfterAutoSelect(
                runLineageCapture = runLineageCapture,
                captureLineage = captureLineage,
                isLegacySelectVisible = isLegacySelectVisible,
                clickNext = clickNext,
                priorNextFailures = nextClickFailures,
                maxNextRetries = maxNextRetries,
            )
        nextClickFailures =
            when (outcome) {
                LegacyPostAutoSelectOutcome.RETRY_NEXT -> nextClickFailures + 1
                LegacyPostAutoSelectOutcome.ADVANCED,
                LegacyPostAutoSelectOutcome.REDETECT_SCREEN,
                LegacyPostAutoSelectOutcome.FAILED,
                -> 0
            }
        return outcome
    }
}

/**
 * True when a `ButtonNo` dialog's body OCR belongs to the career-launch "Restore TP?" prompt
 * rather than the career-end sparks-reroll prompt ("You need N more TP to reroll Sparks. Restore TP?").
 * Explicit career-start wording ("Career", "Start", "Playthrough") always classifies as a launch
 * prompt so it clears `careerStartTapped` and applies the player's launch TP setting, whereas an
 * ambiguous pre-Home "Restore TP?" during career finalization or direct resume stays out of the
 * launch path so it never raises `TP_EMPTY` or restores TP on an open career's sparks prompt.
 */
internal fun isLaunchTpRestorePrompt(
    ocrBody: String,
    launchFlowEntered: Boolean,
    finalizeToHomeMode: Boolean,
    previousCareerCompleteMode: Boolean,
    resumeInProgressCareerMode: Boolean,
    careerInFlightMode: Boolean = false,
): Boolean {
    val upper = ocrBody.uppercase()
    if (!Regex("\\bTP\\b").containsMatchIn(upper)) return false
    if (Regex("\\b(REROLL|SPARKS?)\\b").containsMatchIn(upper)) return false
    if (Regex("\\b(CAREER|START|PLAYTHROUGH)\\b").containsMatchIn(upper)) return true
    if ((finalizeToHomeMode || previousCareerCompleteMode || resumeInProgressCareerMode || careerInFlightMode) && !launchFlowEntered) {
        return false
    }
    return true
}

internal enum class TpRestorePromptKind {
    LAUNCH,
    SPARKS_REROLL,
    NONE,
}

/**
 * Classifies a `ButtonNo` dialog's body OCR into a career-launch TP prompt (which may restore
 * or fail closed with `TP_EMPTY`), a career-end sparks-reroll TP prompt (which is declined with
 * `No` so the original sparks can be kept and career finalization continues), or neither.
 */
internal fun classifyTpRestorePrompt(
    ocrBody: String,
    launchFlowEntered: Boolean,
    finalizeToHomeMode: Boolean,
    previousCareerCompleteMode: Boolean,
    resumeInProgressCareerMode: Boolean,
    careerInFlightMode: Boolean = false,
): TpRestorePromptKind {
    val upper = ocrBody.uppercase()
    if (!Regex("\\bTP\\b").containsMatchIn(upper)) return TpRestorePromptKind.NONE
    if (Regex("\\b(REROLL|SPARKS?)\\b").containsMatchIn(upper)) return TpRestorePromptKind.SPARKS_REROLL
    if (Regex("\\b(CAREER|START|PLAYTHROUGH)\\b").containsMatchIn(upper)) return TpRestorePromptKind.LAUNCH
    if ((finalizeToHomeMode || previousCareerCompleteMode || careerInFlightMode) && !launchFlowEntered) {
        return TpRestorePromptKind.SPARKS_REROLL
    }
    if (resumeInProgressCareerMode && !launchFlowEntered) {
        return TpRestorePromptKind.NONE
    }
    return TpRestorePromptKind.LAUNCH
}

/**
 * Dismisses an unavailable spark-reroll prompt inline: clicks `No` first (for the "Restore TP?"
 * dialog, which offers No / Restore rather than Cancel), falling back to `Cancel` only when a
 * spend-confirmation dialog is up instead.
 */
internal fun dismissUnavailableRerollPrompt(
    clickNo: () -> Boolean,
    clickCancel: () -> Boolean,
): Boolean = clickNo() || clickCancel()

internal data class SparksRerollTpDeclineResult(
    val clickedNo: Boolean,
    val markRerollAttempted: Boolean,
    val continuesNavigation: Boolean,
)

/**
 * Pure step for `SPARKS_REROLL_TP_PROMPT`: clicks `No` once, marks the reroll attempted only
 * when `No` actually landed so the returning Sparks screen keeps the original sparks (a missed
 * tap retries on the next tick until bounded stuck bail), and continues navigation without ever
 * raising `TP_EMPTY`.
 */
internal fun declineSparksRerollTpPrompt(clickNo: () -> Boolean): SparksRerollTpDeclineResult {
    val clicked = clickNo()
    return SparksRerollTpDeclineResult(
        clickedNo = clicked,
        markRerollAttempted = clicked,
        continuesNavigation = true,
    )
}

/**
 * Logo checks on Scenario Select for a carousel the bot has [knownCards] logos for: a full cycle with room for two cards a game update
 * added before their logos exist here, plus one re-check for a misread or a chevron tap that did not page.
 */
internal fun scenarioCarouselPageChecks(knownCards: Int): Int = knownCards + 3

internal enum class ScenarioCarouselStep { ADVANCE, PAGE, WAIT, REDETECT }

/**
 * One Scenario Select frame. Without the header the game has already moved on (a slow advance), so the screen is detected again before
 * any tap; a card with no known logo pages only on a settled second read, because a frame mid-transition shows no logo either.
 */
internal fun scenarioCarouselStep(headerShown: Boolean, targetShown: Boolean, knownCardShown: Boolean, settled: Boolean): ScenarioCarouselStep =
    when {
        !headerShown -> ScenarioCarouselStep.REDETECT
        targetShown -> ScenarioCarouselStep.ADVANCE
        knownCardShown || settled -> ScenarioCarouselStep.PAGE
        else -> ScenarioCarouselStep.WAIT
    }

/**
 * The scenario a rotation run's launch picks: the live slot's when the live setting names another, because the run re-applies its slot
 * before it builds its Game, and a career launched in the drifted scenario would then be played by the slot's campaign.
 */
internal fun scenarioForSlotLaunch(live: String, slotScenario: String): String =
    if (rotationSlotScenarioMismatch(slotScenario, GrandConcertScenario.normalizeScenarioKey(live))) slotScenario else live

/** How long after the first 2 s a Scenario Select Next waits for the screen to change (an advance took about 9 s on a busy host). */
internal const val SCENARIO_SELECT_LEAVE_WAIT_MS = 10_000L

/**
 * True when a post-Start-Career dialog is the game's non-spending Data Download prompt, which must
 * still route through [BetweenRunDialog.DATA_DOWNLOAD] (revalidated OK + loading wait) instead of
 * being cancelled as an unmatched OK+Cancel dialog.
 */
internal fun shouldHandlePostLatchDataDownload(title: String?): Boolean = BetweenRunDialog.forTitle(title) == BetweenRunDialog.DATA_DOWNLOAD

/**
 * Runs immediately after Start Career succeeds so prior-career credit and in-flight state are
 * cleared before publishing the new launch deck and before any post-tap wait or crash window.
 */
internal fun onStartCareerTapped(
    clearPriorCareerState: () -> Unit,
    publishLaunchDeck: () -> Unit,
) {
    clearPriorCareerState()
    publishLaunchDeck()
}

/**
 * Classifies post-career Skill Evolution screens ahead of generic button matching.
 * Neither screen runs once a new career launch has started.
 */
internal fun detectSkillEvolutionScreen(
    careerLaunchInitiated: Boolean,
    isDialog: () -> Boolean,
    isCutIn: () -> Boolean,
): CareerLaunchNavigator.LaunchScreenState? =
    when {
        careerLaunchInitiated -> null
        isDialog() -> CareerLaunchNavigator.LaunchScreenState.SKILL_EVOLUTION_DIALOG
        isCutIn() -> CareerLaunchNavigator.LaunchScreenState.SKILL_EVOLUTION_CUT_IN
        else -> null
    }

internal enum class PostEvolutionCutInStep { TAP, SKIP_ALREADY_GONE }

/**
 * Decides whether the Skill Evolution cut-in handler should tap to advance or skip because the
 * animation already transitioned before the handler's fresh capture.
 */
internal fun postEvolutionCutInStep(stillCutIn: Boolean): PostEvolutionCutInStep =
    if (stillCutIn) PostEvolutionCutInStep.TAP else PostEvolutionCutInStep.SKIP_ALREADY_GONE

/**
 * Matches OCR text from the game's close/quit confirmation dialog (Global 1.36.0 header
 * "Confirm Application Close" / body "Close application?", as well as quit/exit/close game/app
 * variants in either word order).
 */
internal fun isQuitGameDialogText(text: String?): Boolean {
    if (text.isNullOrBlank()) return false
    val clean = text.lowercase().replace(Regex("[^a-z\\s]"), " ").replace(Regex("\\s+"), " ").trim()
    if (clean.isEmpty()) return false
    if (Regex("\\b(quit|exit|close)\\s+(?:(?:the|this)\\s+)?(game|app|application)\\b").containsMatchIn(clean) ||
        Regex("\\bapplication\\s+close\\b").containsMatchIn(clean)
    ) {
        return true
    }
    val compactLines =
        text.split('\n', '\r')
            .map { line -> line.lowercase().replace(Regex("[^a-z]"), "") }
            .filter { it.isNotEmpty() }
    val compactAll = clean.replace(" ", "")
    val compactCandidates = compactLines + compactAll
    val anchoredCompactSuffixes =
        listOf(
            "quitthegame",
            "quitthisgame",
            "quitgame",
            "exitthegame",
            "exitthisgame",
            "exitgame",
            "closethisapplication",
            "closeapplication",
            "applicationclose",
        )
    return compactCandidates.any { candidate -> anchoredCompactSuffixes.any { candidate.endsWith(it) } }
}

internal enum class PostRunOkGuardOutcome {
    ALLOW_OK,
    QUIT_GAME,
    PURCHASE_ALARM_CLOCK,
    UNMATCHED_CONFIRM,
    RECLASSIFY_DIALOG,
}

/**
 * Single-button OK dialogs sit centered around x = 0.50w; two-button Cancel/OK dialogs place OK
 * on the right half (around x = 0.71w). Detecting a right-aligned OK catches a two-button prompt
 * (such as Purchase Alarm Clock) even when both title OCR and ButtonCancel template matching miss.
 */
internal fun isRightAlignedTwoButtonOk(okX: Double, screenWidth: Int): Boolean =
    screenWidth > 0 && okX > screenWidth * 0.58

internal fun isPurchaseAlarmClockDialogText(ocrText: String?): Boolean {
    if (ocrText.isNullOrBlank()) return false
    val lower = ocrText.lowercase()
    val compact = lower.filter { it.isLetterOrDigit() }
    val mentionsAlarmClock = lower.contains("alarm clock") || compact.contains("alarmclock")
    if (!mentionsAlarmClock) return false
    return lower.contains("purchase") ||
        lower.contains("carat") ||
        compact.contains("carat") ||
        lower.contains("buy") ||
        lower.contains("spend") ||
        Regex("\\buse\\b").containsMatchIn(lower)
}

internal fun isSpendPromptDialogText(ocrText: String?): Boolean {
    if (ocrText.isNullOrBlank()) return false
    val lower = ocrText.lowercase()
    val compact = lower.filter { it.isLetterOrDigit() }
    val mentionsCarat = lower.contains("carat") || compact.contains("carat")
    val mentionsSpendVerb =
        lower.contains("purchase") || lower.contains("spend") || lower.contains("buy") || Regex("\\buse\\b").containsMatchIn(lower)
    return (mentionsCarat && mentionsSpendVerb) ||
        lower.contains("purchase daily race") ||
        compact.contains("purchasedailyrace") ||
        lower.contains("age confirmation") ||
        compact.contains("ageconfirmation")
}

/**
 * Classifies the generic advance-button branch in [CareerLaunchNavigator.detectScreenState],
 * ensuring the game's "quit the game?" confirmation dialog is never classified as POST_RUN_RESULTS,
 * and that an unmatched OK+Cancel or right-aligned two-button confirmation dialog between runs
 * (unread title, banner template miss, missed Cancel, or unmapped title) never falls through to
 * generic OK where it could spend Carats. OCR ([readQuitDialogText]) is only evaluated when OK or
 * Cancel is visible.
 */
internal fun classifyPostRunOrQuitState(
    hasNext: Boolean,
    hasOk: Boolean,
    hasCancel: Boolean,
    hasOtherAdvanceButton: Boolean,
    careerLaunchInitiated: Boolean = false,
    okIsRightAligned: Boolean = false,
    readQuitDialogText: () -> String?,
): CareerLaunchNavigator.LaunchScreenState? {
    if (hasOk || hasCancel) {
        val ocr = readQuitDialogText()
        if (isQuitGameDialogText(ocr)) {
            return CareerLaunchNavigator.LaunchScreenState.QUIT_GAME_DIALOG
        }
        if (isPurchaseAlarmClockDialogText(ocr)) {
            return CareerLaunchNavigator.LaunchScreenState.PURCHASE_ALARM_CLOCK_DIALOG
        }
        if (isSpendPromptDialogText(ocr)) {
            return CareerLaunchNavigator.LaunchScreenState.UNMATCHED_CONFIRM_DIALOG
        }
    }
    if (hasOk && (hasCancel || okIsRightAligned)) {
        return CareerLaunchNavigator.LaunchScreenState.UNMATCHED_CONFIRM_DIALOG
    }
    return if (hasNext || hasOk || hasOtherAdvanceButton) {
        CareerLaunchNavigator.LaunchScreenState.POST_RUN_RESULTS
    } else {
        null
    }
}

/**
 * Fresh-frame guard run by [CareerLaunchNavigator.handlePostRunResults] right before clicking
 * generic `ButtonOk`, so a screen that swapped to Purchase Alarm Clock, Quit Game, or any other
 * mapped/two-button dialog between detection and handler capture never receives a generic OK tap.
 */
private val POST_LATCH_BETWEEN_RUN_DIALOGS =
    setOf(
        BetweenRunDialog.DATA_DOWNLOAD,
        BetweenRunDialog.DATA_UPDATE,
        BetweenRunDialog.APPLICATION_UPDATED,
        BetweenRunDialog.PURCHASE_CARATS,
        BetweenRunDialog.AGE_CONFIRMATION,
        BetweenRunDialog.PURCHASE_DAILY_RACE_TICKET,
        BetweenRunDialog.SESSION_ERROR,
        BetweenRunDialog.SESSION_VERIFICATION_ERROR,
    )

internal fun evaluatePostRunResultsOkGuard(
    hasDialogBanner: Boolean,
    readDialogTitle: () -> String?,
    hasCancel: Boolean,
    okIsRightAligned: Boolean,
    careerLaunchInitiated: Boolean,
    readDialogText: () -> String?,
): PostRunOkGuardOutcome {
    if (hasDialogBanner) {
        val dialog = BetweenRunDialog.forTitle(readDialogTitle())
        if (dialog == BetweenRunDialog.PURCHASE_ALARM_CLOCK) {
            return PostRunOkGuardOutcome.PURCHASE_ALARM_CLOCK
        }
        if (dialog != null && (!careerLaunchInitiated || dialog in POST_LATCH_BETWEEN_RUN_DIALOGS)) {
            return PostRunOkGuardOutcome.RECLASSIFY_DIALOG
        }
    }
    return when (
        classifyPostRunOrQuitState(
            hasNext = false,
            hasOk = true,
            hasCancel = hasCancel,
            hasOtherAdvanceButton = false,
            careerLaunchInitiated = careerLaunchInitiated,
            okIsRightAligned = okIsRightAligned,
            readQuitDialogText = readDialogText,
        )
    ) {
        CareerLaunchNavigator.LaunchScreenState.QUIT_GAME_DIALOG -> PostRunOkGuardOutcome.QUIT_GAME
        CareerLaunchNavigator.LaunchScreenState.PURCHASE_ALARM_CLOCK_DIALOG -> PostRunOkGuardOutcome.PURCHASE_ALARM_CLOCK
        CareerLaunchNavigator.LaunchScreenState.UNMATCHED_CONFIRM_DIALOG -> PostRunOkGuardOutcome.UNMATCHED_CONFIRM
        else -> PostRunOkGuardOutcome.ALLOW_OK
    }
}

/**
 * Result of a navigation attempt between runs.
 *
 * @property success Whether navigation completed successfully.
 * @property lastDetectedState The last screen state detected before success or failure.
 * @property failureReason A human-readable explanation of why navigation failed, if applicable.
 * @property failedTransition A string describing the transition that failed (e.g. "HOME_SCREEN -> CAREER_ENTRY").
 * @property isRecoverable Whether the failure might be resolved by user intervention.
 * @property recommendedAction A suggested manual action the user could take to recover.
 * @property screenshotPath Path to a screenshot saved at the time of failure, if available.
 */
data class NavigationResult(
    val success: Boolean,
    val lastDetectedState: String = "UNKNOWN",
    val failureReason: String = "",
    val failedTransition: String = "",
    val isRecoverable: Boolean = false,
    val recommendedAction: String = "",
    val screenshotPath: String = "",
    /** Player-safe cause for the queue report, set only where the player can act on it; "" otherwise. */
    val reasonKey: String = "",
    /** From the preset roster, never OCR. */
    val reasonTrainee: String = "",
    val reasonOutfit: String = "",
    /** False when the trainee is an applied preset's rather than the rotation's target. */
    val reasonRotation: Boolean = false,
    /** True when the navigation clicked Resume on Continue Career: a career occupies the game's slot. */
    val careerResumed: Boolean = false,
    /** True when the navigation tapped Start Career or reached a post-start launch screen, even if it later failed or was interrupted. */
    val careerStartTapped: Boolean = false,
    /** True when the navigation started a new career itself rather than resuming one. */
    val careerLaunched: Boolean = false,
    /** True when that career started after this navigation picked the run's scenario at Scenario Select, which proves its scenario. */
    val scenarioPicked: Boolean = false,
    /** Canonical scenario name picked at Scenario Select when [scenarioPicked] is true, or empty otherwise. */
    val pickedScenario: String = "",
)

/**
 * Finite-state navigator that handles all outer-menu automation between queued runs.
 *
 * After a career run completes, this class navigates from the post-run results screen
 * back through the game menus to start a new career run. It uses explicit screen state
 * detection via template matching and transitions via known button components.
 *
 * @property context The Android application context.
 */
class CareerLaunchNavigator(private val context: Context) : AutoCloseable {
    companion object {
        private val TAG = "[${MainActivity.loggerTag}]CareerLaunchNavigator"

        /** Maximum number of detection-and-transition iterations before timing out. */
        private const val MAX_DETECTION_ATTEMPTS = 100

        /** [navigate]'s failure text when the bot stopped under it. */
        const val STOPPED_DURING_NAVIGATION = "Queue was stopped during navigation."

        /** Maximum consecutive UNKNOWN detections before failing. */
        private const val MAX_CONSECUTIVE_UNKNOWNS = 5

        /** TP-restore flow: center-to-center tap offsets on 1080-wide captures. Restore sits
         * right of No on the confirm dialog; Use sits right of the Toughness 30 tile in the
         * picker; the plus button sits above OK on the quantity dialog. All anchors are template
         * matches, so the offsets ride dialog position. */
        private const val TP_RESTORE_FROM_NO_DX = 475.0
        private const val TP_USE_FROM_DRINK_DX = 719.0
        private const val TP_USE_FROM_DRINK_DY = -4.0
        private const val TP_PLUS_FROM_OK_DX = 7.0
        private const val TP_PLUS_FROM_OK_DY = -372.0

        /** Event Boost checkbox offset from the matched bar center (1080-wide capture). The
         * checkbox sits to the bar's left; anchoring off the template match keeps the tap
         * correct on both supported resolutions. */
        private const val EVENT_BOOST_CHECKBOX_DX = -245.0
        private const val EVENT_BOOST_CHECKBOX_DY = -4.0

        /** Spark-list complete-read bounds. Sets top out around a dozen rows (1 blue + 1 pink +
         * 1 unique + whites), each swipe advances ~4 rows, so 6 swipes covers well past any
         * observed set; the wall clock bounds a wedged capture, and hitting either bound is a
         * typed TIMED_OUT_PARTIAL that never authorizes a spend or a choice. */
        private const val SPARK_SCAN_MAX_SCROLLS = 6
        private const val SPARK_SCAN_BUDGET_MS = 45_000L

        /** Settle beat before the one same-position re-read of a frame whose stitch was refused.
         * Long enough for the bottom-bumper rubber-band to finish; the failing capture sits
         * 1.0s after a 900ms swipe, so the list is still moving when it is taken. */
        private const val SPARK_MERGE_RETRY_SETTLE_SECONDS = 1.2

        /** Settle beat before a page's single full rescan. */
        private const val SPARK_PAGE_RESCAN_SETTLE_SECONDS = 1.5

        /** Wait per look at a pager still closing after the final Confirm. With the 2.5 s after the Confirm, at most
         * six looks fit in the 20 s closing window, so the wait ends before STUCK_STATE_REBIND_AT. */
        private const val SPARK_PAGER_CLOSING_WAIT_SECONDS = 3.0

        /** Horizontal center of the spark lists, the swipe axis for the complete read. */
        private const val SPARK_LIST_SCROLL_X = 540f

        /** Event Boost checkbox state read by colour (template match can't tell OFF from ON - they
         * differ only in colour, which it normalises away). Sample a box of this half-size around
         * the checkbox center and count pixels where green dominates; the green (ticked) checkmark
         * yields hundreds, the grey (un-ticked) one ~zero (measured 565 vs 0). */
        private const val EVENT_BOOST_CHECKBOX_SAMPLE_HALF = 40
        private const val EVENT_BOOST_GREEN_DOMINANCE = 40
        private const val EVENT_BOOST_ON_GREEN_PIXELS = 50

        /** Floor for the session cap on item-based TP restores - bounds item spend even if
         * something loops. The effective cap scales with the configured queue length (see
         * [sessionRestoreCapFor]): one Max-fill funds ~3 normal careers, but an Event Boost
         * career costs 60 TP and the spark reroll draws on the same budget, so a fixed 10
         * starved legitimate long queues the UI allows (up to 20 runs). */
        private const val DEFAULT_MAX_TP_RESTORES = 10

        /** Maximum consecutive iterations stuck in the same non-goal state before failing. */
        private const val MAX_STUCK_ITERATIONS = 15

        /** TAP_TO_CONTINUE is exempt from MAX_STUCK_ITERATIONS (a scenario-event cutscene legitimately
         * spans many body-tap frames under one state label). It gets its own higher cap, with a
         * force-rebind partway since a no-op body tap is the dispatch-death signature. */
        private const val MAX_TAP_TO_CONTINUE_ITERATIONS = 30
        private const val TAP_TO_CONTINUE_REBIND_AT = 18

        /** The title while the game logs in is exempt the same way, up to the come-back limit, with one
         * force-rebind partway: a title whose taps never land is the same dispatch-death signature. */
        private const val TITLE_LOGIN_REBIND_AT = 20

        /** Force-rebind partway through a stuck-in-KNOWN-state episode too: identical detection
         * every tick while every click changes nothing is the same dead-gesture-dispatch signature
         * the unknown-state and TAP_TO_CONTINUE paths already self-heal (2026-07-11: the Recover TP
         * quantity popup wedged as POST_RUN_RESULTS for all 15 iterations and killed the queue). */
        private const val STUCK_STATE_REBIND_AT = 7

        /** Cold-start Trainee Select liveness: while a launch still owes a roster verification and a
         * POST_RUN_RESULTS is detected (the roster/scenario green Next misread as a generic dialog),
         * the handler settles and re-probes the roster this many times before failing closed instead
         * of tapping the sticky trainee through. Kept below MAX_STUCK_ITERATIONS so the roster-specific
         * diagnostic fires before the generic stuck bail. */
        private const val MAX_ROSTER_EXPECTATION_REPROBES = 10

        /** Settle wait before each roster-liveness re-probe capture, so a mid-transition frame that
         * fooled the OCR-based roster detector has time to render fully. */
        private const val ROSTER_EXPECT_SETTLE_SECONDS = 1.0

        /** Borrow Card list row pitch on 1080-wide captures, measured across the 2026-07-13
         * picker screenshots (row centers 440/700/965/1225/1490 -> ~262 px). */
        private const val BORROW_ROW_PITCH_PX = 262

        /** Half-height of the card-name OCR band inside a borrow row. The name renders as two
         * lines (outfit, then character) centered in the row, well inside +-70 px. */
        private const val BORROW_NAME_BAND_HALF_HEIGHT = 70

        /** Distance from a row's Last Login pill center up to the row's own center (the card-name
         * band), measured on the same captures. Rows are located by the pill via findAll, which
         * keeps the scan correct at any scroll position. */
        private const val BORROW_PILL_TO_ROW_CENTER_PX = 87

        /** One Borrow Card page advance: three row pitches, so consecutive pages overlap by two
         * rows and the text dedup absorbs any drag imprecision. */
        private const val BORROW_PAGE_SWIPE_PX = 3f * BORROW_ROW_PITCH_PX

        /** Page-advance swipes after the first page. Nine pages cover ~29 unique rows - live
         * followed pools proved deeper than the original five-page estimate and the scan stopped
         * one swipe short of the list end. It still stops early the moment a page adds nothing
         * new, so short lists pay no extra time. */
        private const val MAX_BORROW_SCAN_PAGES = 8

        /** Locate-only census bound (the locate-scan ceiling). The select/verify/legacy/census walkers stay on
         * MAX_BORROW_SCAN_PAGES above: they stop as soon as they find the row they are looking for, or
         * deliberately mirror the launch's own limits. The locate stage is different -- it is the one
         * place a full pool census is required, because an intent with an unknown expected limit break
         * needs the WHOLE pool read before a LOCATED verdict can be trusted not to flip to AMBIGUOUS. A
         * live BUILD_AWARE run (expectedLimitBreak unknown) proved a real pool deeper than the ~29-row
         * estimate behind MAX_BORROW_SCAN_PAGES: ~31 rows observed with MAX_PAGES hit before the natural
         * end. No documented game-side maximum Friends-list depth exists anywhere in this repository to
         * derive an exact bound from, and this is already the second time a point estimate here proved too
         * small (the original five-page estimate, then eight). Rather than guess a third point estimate,
         * the locate walker gets a materially larger, explicit hard safety ceiling instead: five times the
         * shared budget. This is a conservative ceiling, not a claimed exact game maximum. The walker
         * itself is already progress-based -- a page that contributes zero new rows ends the walk at the
         * natural END_OF_LIST well before this ceiling is ever reached -- so raising it only widens how
         * deep a genuinely long, healthy pool can be walked before the fallback cutoff. It never touches
         * the once-per-walk Accessibility/host stall-recovery ladder, which is a separate, unrelated budget. */
        private const val MAX_BORROW_LOCATE_SCAN_PAGES = MAX_BORROW_SCAN_PAGES * 5

        /** Repeats of a page-advance drag the picker swallowed (the screen came back identical).
         * Two is enough to absorb a dropped gesture; past that an unchanged screen means the list
         * has genuinely reached its end. Each retry spends page budget, so this cannot extend a
         * scan indefinitely. */
        private const val MAX_BORROW_SWALLOWED_SWIPE_RETRIES = 2

        /** After an accessibility rebind the framework binds a fresh service object asynchronously. Poll
         * (bounded) for that fresh instance before the post-rebind retry: exactly this many checks, with a
         * POST_REBIND_READINESS_INTERVAL sleep between them (so this many minus one sleeps). Reconnect is
         * detected by service-instance identity change, not by non-null (the 2.5.9 singleton is never
         * nulled). forceRebindAccessibilityService already waits internally, so a short window here is
         * usually enough; a timeout blocks the retry fail-closed. */
        private const val POST_REBIND_READINESS_POLLS = 6
        private const val POST_REBIND_READINESS_INTERVAL = 0.5

        /** The "! Duplicate Support" pill straddles a borrow row's top edge; its center sits
         * ~113 px above the row center on the measured captures. A pill inside this offset band
         * marks the row's character as already present in the deck. */
        private const val BORROW_DUPLICATE_PILL_MIN_OFFSET = 78
        private const val BORROW_DUPLICATE_PILL_MAX_OFFSET = 148

        /** Bounded replacements of a borrowed card the deck flags as a duplicate. Each retry
         * excludes the refused character, so this only exhausts when the player's own deck
         * clashes with this many distinct picks in a row. */
        private const val MAX_BORROW_DUPLICATE_REPLACEMENTS = 3

        /** Throttle for isOnHomeScreen()'s unknown-screen evidence capture: the daily-reset
         * re-entry path re-probes every unknown tick and each capture is a full-res PNG. */
        private const val HOME_PROBE_CAPTURE_THROTTLE_MS = 10L * 60L * 1000L

        /** Last wall-clock time the unknown-home-probe screenshot was taken. Lives on the
         * companion because callers construct a fresh navigator per probe - an instance field
         * would never throttle anything. */
        @Volatile
        private var lastHomeProbeCaptureAtMs = 0L

        /** Item-based TP restores performed this bot session. Lives on the companion because
         * each between-run handoff constructs a fresh navigator - an instance field would reset
         * every handoff, making the per-session cap really a per-handoff cap. Reset from
         * StartModule at session start. */
        @Volatile
        private var tpRestoresThisSession = 0

        /** Effective restore cap for this bot session, derived from the configured queue length
         * at session start. Companion-held for the same reason as the counter. */
        @Volatile
        private var maxTpRestoresThisSession = DEFAULT_MAX_TP_RESTORES

        /** Session restore budget for a queue of [totalRuns] careers: up to one career-launch
         * restore plus one reroll restore per career, plus startup slack. Never below the
         * [DEFAULT_MAX_TP_RESTORES] floor, and the input is clamped so a corrupt setting row
         * cannot make the spend bound effectively unbounded. */
        internal fun sessionRestoreCapFor(totalRuns: Int): Int = maxOf(DEFAULT_MAX_TP_RESTORES, 2 * totalRuns.coerceIn(0, 100) + 2)

        /** Reason string for the cap-reached career-start failure. A pure seam so the message the
         * queue persists stays pinned by a JVM test - its predecessor reused the generic out-of-TP
         * decline text, which told the user to enable a setting that was already enabled. */
        internal fun tpRestoreCapReachedReason(count: Int, max: Int): String =
            "TP restore session cap reached ($count/$max restores this bot session). Item restore is enabled but the session budget is spent, " +
                "so the restore prompt was declined. All completed runs are saved - pressing Start begins a fresh bot session and re-arms the restore budget."

        /** Failure reason when only Carats could restore TP and `runQueue.allowCaratsForTpRestore`
         * is off. Pinned by a JVM test so the persisted reason never falls back to the generic
         * out-of-TP text, which would send triage after the wrong setting. */
        internal const val TP_RESTORE_CARATS_NOT_ALLOWED_REASON =
            "TP restore stopped: no Toughness 30 or Star Fruit left, and Carats are not allowed. The restore prompt was declined."

        /** The Recover TP picker's rows, in ladder order. */
        internal enum class TpRestoreItem(val label: String) {
            TOUGHNESS_30("Toughness 30"),
            STAR_FRUIT("Star Fruit"),
            CARATS("Carats"),
        }

        /** The ladder's decision for the rows the picker shows. */
        internal sealed interface TpRestoreRowChoice {
            data class Use(val item: TpRestoreItem) : TpRestoreRowChoice

            /** Only Carats could still restore TP and the user has not allowed them. */
            data object CaratsNotAllowed : TpRestoreRowChoice

            data object NoRow : TpRestoreRowChoice
        }

        /** Item ladder: Toughness 30 (farmed) -> Star Fruit (event stock) -> Carats, and Carats only
         * while `runQueue.allowCaratsForTpRestore` is on (the default). Turned off, a picker with
         * only Carats left is declined instead. */
        internal fun chooseTpRestoreRow(hasToughness30: Boolean, hasStarFruit: Boolean, allowCarats: Boolean, hasCarats: Boolean): TpRestoreRowChoice =
            when {
                hasToughness30 -> TpRestoreRowChoice.Use(TpRestoreItem.TOUGHNESS_30)
                hasStarFruit -> TpRestoreRowChoice.Use(TpRestoreItem.STAR_FRUIT)
                !allowCarats -> TpRestoreRowChoice.CaratsNotAllowed
                hasCarats -> TpRestoreRowChoice.Use(TpRestoreItem.CARATS)
                else -> TpRestoreRowChoice.NoRow
            }

        /** Whether RECOVER_TP_QUANTITY may finish the restore on the popup it found. With Carats
         * allowed any Recover TP popup is finished. The popup does not say which item it is for, so
         * with Carats off only a ladder-opened item popup ([pendingTpRestoreItem]) is finished; an
         * unknown or Carats popup is cancelled, which spends nothing, and the next restore prompt
         * re-runs the ladder. */
        internal fun mayFinishRecoverTpQuantity(restoreWithItems: Boolean, capReached: Boolean, allowCarats: Boolean, pendingItem: TpRestoreItem?): Boolean =
            restoreWithItems && !capReached && (allowCarats || (pendingItem != null && pendingItem != TpRestoreItem.CARATS))

        /** The item whose quantity popup the ladder opened and has not finished. Companion-held
         * like the counter, so a fresh navigator's RECOVER_TP_QUANTITY handler still knows it. */
        @Volatile
        private var pendingTpRestoreItem: TpRestoreItem? = null

        /**
         * Positive career signals for the queue's cold-start probe. Only states that prove a career
         * is already open or finishing in the game's slot put run 1 into in-flight mode. Setup
         * screens (Scenario, Trainee, Legacy, Support Deck, Final Confirmation), lobby/title
         * screens, unknown screens, and a launch Quick Mode dialog all return false so run 1
         * launches in launch mode and keeps the run pending on pre-start failure.
         */
        internal fun isPositiveCareerSignalState(
            state: LaunchScreenState?,
            quickModeDialogVisible: Boolean = false,
        ): Boolean =
            when (state) {
                LaunchScreenState.ACTIVE_TRAINING_MENU,
                LaunchScreenState.TRAINING_SELECTION_SCREEN,
                LaunchScreenState.MID_CAREER_SKILL_SCREEN,
                LaunchScreenState.CAREER_SUMMARY,
                LaunchScreenState.CAREER_END_SKILL_SCREEN,
                LaunchScreenState.COMPLETE_CAREER_CONFIRMATION,
                LaunchScreenState.CAREER_COMPLETE_DIALOG,
                LaunchScreenState.CONTINUE_CAREER_DIALOG,
                LaunchScreenState.PURCHASE_ALARM_CLOCK_DIALOG,
                LaunchScreenState.SPARKS_SCREEN,
                LaunchScreenState.CONFIRM_REROLL_DIALOG,
                LaunchScreenState.SPARKS_REROLL_TP_PROMPT,
                LaunchScreenState.SPARKS_REROLLED_RESULT,
                LaunchScreenState.SPARK_SELECTION_INTRO,
                LaunchScreenState.SPARK_SELECTION_PAGER,
                LaunchScreenState.SPARK_SELECTION_CONFIRMATION,
                LaunchScreenState.SPARKS_KEEP_CONFIRMATION,
                LaunchScreenState.SKILL_EVOLUTION_DIALOG,
                LaunchScreenState.SKILL_EVOLUTION_CUT_IN,
                LaunchScreenState.TAP_TO_CONTINUE,
                -> true
                // A cold-start probe runs with launch flags false, so a bare in-career Skip pill
                // classifies as QUICK_MODE_PROMPT; only treat it as an open career when the Quick
                // Mode Settings dialog itself is NOT on screen.
                LaunchScreenState.QUICK_MODE_PROMPT -> !quickModeDialogVisible
                else -> false
            }

        /**
         * True when the cold-start probe landed on a pre-career setup screen that the game only
         * opens when no career is occupying the slot (so a saved `PHASE_CAREER` record from an
         * earlier pre-start interruption must not be treated as an open career in flight).
         */
        internal fun isPreCareerSetupState(state: LaunchScreenState?): Boolean =
            when (state) {
                LaunchScreenState.SCENARIO_SELECT,
                LaunchScreenState.TRAINEE_SELECT_SCREEN,
                LaunchScreenState.LEGACY_SELECT_SCREEN,
                LaunchScreenState.SUPPORT_DECK_SCREEN,
                LaunchScreenState.PRE_RUN_CONFIRMATION,
                LaunchScreenState.TP_RESTORE_DIALOG,
                LaunchScreenState.RECOVER_TP_QUANTITY,
                LaunchScreenState.VETERAN_UMAMUSUME_MAX,
                -> true
                else -> false
            }

        /**
         * True when the screen shows an in-career Unity Cup showdown control (Race/Final day,
         * See All / Watch Main Race matchup, or Opponent Selection confirmed by the Unity Cup
         * laurel so it cannot match Team Trials).
         */
        internal fun isUnityCupShowdownCareerScreen(
            unityCupRace: () -> Boolean,
            unityCupFinal: () -> Boolean,
            seeAllResults: () -> Boolean,
            watchMainRace: () -> Boolean,
            selectOpponent: () -> Boolean,
            opponentLaurel: () -> Boolean,
        ): Boolean =
            unityCupRace() ||
                unityCupFinal() ||
                seeAllResults() ||
                watchMainRace() ||
                (selectOpponent() && opponentLaurel())

        internal enum class QuickModeDialogOutcome {
            NOT_QUICK_MODE_DIALOG,
            SELECTED_AND_CONFIRMED,
            SELECT_NOT_CONFIRMED,
            CONFIRMED_ALREADY_SELECTED,
            HANDED_OFF,
        }

        /**
         * Shared select-verify-confirm flow for the Quick Mode Settings dialog. Used both from
         * [handleQuickModePrompt] and from [handleCinematicIntro] after a cinematic skip so a
         * Quick Mode dialog never gets a blind Confirm tap locking in the game's remembered row.
         */
        internal fun executeQuickModeDialogIfPresent(
            dialogPresent: Boolean,
            configuredOption: String,
            readSelectedIndex: () -> Int?,
            tapRadioRow: (Int) -> Unit,
            tapConfirm: () -> Unit,
            logInfo: (String) -> Unit = {},
            logWarn: (String) -> Unit = {},
        ): QuickModeDialogOutcome {
            if (!dialogPresent) return QuickModeDialogOutcome.NOT_QUICK_MODE_DIALOG
            return when (val action = QuickModePlanner.plan(configuredOption, readSelectedIndex())) {
                is QuickModeAction.Select -> {
                    val label = QuickModeOption.entries[action.rowIndex].label
                    logInfo("[NAV] Quick Mode: selecting \"$label\".")
                    tapRadioRow(action.rowIndex)
                    if (readSelectedIndex() == action.rowIndex) {
                        logInfo("[NAV] Quick Mode: confirming \"$label\".")
                        tapConfirm()
                        QuickModeDialogOutcome.SELECTED_AND_CONFIRMED
                    } else {
                        logWarn("[NAV] Quick Mode: the selection did not take; not confirming this tick.")
                        QuickModeDialogOutcome.SELECT_NOT_CONFIRMED
                    }
                }
                QuickModeAction.ConfirmOnly -> {
                    logInfo("[NAV] Quick Mode: configured option already selected; confirming.")
                    tapConfirm()
                    QuickModeDialogOutcome.CONFIRMED_ALREADY_SELECTED
                }
                is QuickModeAction.HandOff -> {
                    logWarn("[NAV] Quick Mode: ${action.handoff.playerMessage()}")
                    QuickModeDialogOutcome.HANDED_OFF
                }
            }
        }

        /**
         * A matched Home Career button only represents a usable Home screen when no modal dialog
         * banner (such as Date Changed or Notices after the daily reset), Uma Outing/login banner,
         * or Title Screen covers it. OpenCV template matching is brightness-invariant, so a dimmed
         * Career button behind a modal scrim can still match and keep tapping through the overlay.
         */
        internal fun isUsableHomeScreen(
            careerButtonMatched: Boolean,
            dialogBannerUp: Boolean,
            titleScreenShown: Boolean,
            umaOutingBannerShown: Boolean,
        ): Boolean = careerButtonMatched && !dialogBannerUp && !titleScreenShown && !umaOutingBannerShown

        /**
         * Returns true when a stuck between-run dialog state never landed a button tap on this
         * screen, so the halt reports a dialog that could not be closed rather than a generic stall.
         */
        internal fun isDialogStateMissingButtons(
            state: LaunchScreenState,
            dialogTappedOnThisScreen: Boolean,
        ): Boolean =
            (state == LaunchScreenState.DIALOG_HANDLED || state == LaunchScreenState.UNMATCHED_CONFIRM_DIALOG) &&
                !dialogTappedOnThisScreen

        /**
         * Returns the failure reasonKey when [state] must be refused in finalize-to-Home mode, or null
         * when finalize-to-Home may handle it. Finalize-to-Home never resumes an in-progress career,
         * never taps Start Career or enters setup/TP-restore flows, and when recovering a misc task
         * ([followsFinishedCareer] == false) never touches career-end screens belonging to the player.
         */
        internal fun finalizeToHomeRefusalReason(
            state: LaunchScreenState,
            followsFinishedCareer: Boolean,
        ): String? =
            when (state) {
                LaunchScreenState.ACTIVE_TRAINING_MENU,
                LaunchScreenState.CONTINUE_CAREER_DIALOG,
                LaunchScreenState.PURCHASE_ALARM_CLOCK_DIALOG,
                LaunchScreenState.TRAINING_SELECTION_SCREEN,
                LaunchScreenState.MID_CAREER_SKILL_SCREEN,
                -> if (followsFinishedCareer) "CAREER_NOT_FINISHED" else STUCK_ON_SCREEN
                LaunchScreenState.SCENARIO_SELECT,
                LaunchScreenState.TRAINEE_SELECT_SCREEN,
                LaunchScreenState.LEGACY_SELECT_SCREEN,
                LaunchScreenState.SUPPORT_DECK_SCREEN,
                LaunchScreenState.PRE_RUN_CONFIRMATION,
                LaunchScreenState.QUICK_MODE_PROMPT,
                LaunchScreenState.TP_RESTORE_DIALOG,
                LaunchScreenState.RECOVER_TP_QUANTITY,
                -> STUCK_ON_SCREEN
                LaunchScreenState.CAREER_SUMMARY,
                LaunchScreenState.CAREER_END_SKILL_SCREEN,
                LaunchScreenState.COMPLETE_CAREER_CONFIRMATION,
                LaunchScreenState.SPARKS_SCREEN,
                LaunchScreenState.CONFIRM_REROLL_DIALOG,
                LaunchScreenState.SPARKS_REROLL_TP_PROMPT,
                LaunchScreenState.SPARKS_REROLLED_RESULT,
                LaunchScreenState.SPARK_SELECTION_INTRO,
                LaunchScreenState.SPARK_SELECTION_PAGER,
                LaunchScreenState.SPARK_SELECTION_CONFIRMATION,
                LaunchScreenState.SPARKS_KEEP_CONFIRMATION,
                LaunchScreenState.SKILL_EVOLUTION_DIALOG,
                LaunchScreenState.SKILL_EVOLUTION_CUT_IN,
                LaunchScreenState.CAREER_COMPLETE_DIALOG,
                LaunchScreenState.VETERAN_UMAMUSUME_MAX,
                -> if (followsFinishedCareer) null else STUCK_ON_SCREEN
                LaunchScreenState.HOME_SCREEN,
                LaunchScreenState.POST_RUN_RESULTS,
                LaunchScreenState.QUIT_GAME_DIALOG,
                LaunchScreenState.UNMATCHED_CONFIRM_DIALOG,
                LaunchScreenState.DIALOG_HANDLED,
                LaunchScreenState.GAME_LOADING,
                LaunchScreenState.TITLE_SCREEN,
                LaunchScreenState.UMA_OUTING_POPUP,
                LaunchScreenState.CINEMATIC_INTRO,
                LaunchScreenState.TAP_TO_CONTINUE,
                LaunchScreenState.UNKNOWN,
                -> null
            }

        /**
         * Returns the failure reasonKey when [state] must be refused in resume-in-progress mode, or
         * null when mid-career lobby recovery may handle it. Mid-career recovery may only re-enter
         * the existing career (Home -> Continue Career -> in-career screen) and must never enter
         * fresh career setup, TP restore, or Start Career inside the old run.
         */
        internal fun resumeInProgressRefusalReason(state: LaunchScreenState): String? =
            when (state) {
                LaunchScreenState.SCENARIO_SELECT,
                LaunchScreenState.TRAINEE_SELECT_SCREEN,
                LaunchScreenState.LEGACY_SELECT_SCREEN,
                LaunchScreenState.SUPPORT_DECK_SCREEN,
                LaunchScreenState.PRE_RUN_CONFIRMATION,
                LaunchScreenState.QUICK_MODE_PROMPT,
                LaunchScreenState.TP_RESTORE_DIALOG,
                LaunchScreenState.RECOVER_TP_QUANTITY,
                LaunchScreenState.VETERAN_UMAMUSUME_MAX,
                -> "CAREER_SLOT_EMPTY_MID_RUN"
                else -> null
            }

        /**
         * True when a post-Resume screen should hand control back to the campaign. In
         * [resumeInProgressCareerMode] (live lobby recovery), landing on Home or any fresh-career
         * setup screen must NOT hand over as success; falling through to [handleState] refuses it
         * with `CAREER_SLOT_EMPTY_MID_RUN` instead of letting the campaign loop proceed unverified.
         */
        internal fun shouldHandOverResumedCareer(
            resumeHandoverPending: Boolean,
            detectedState: LaunchScreenState,
            resumeInProgressCareerMode: Boolean,
        ): Boolean {
            if (!resumeHandoverPending || detectedState == LaunchScreenState.CONTINUE_CAREER_DIALOG) return false
            if (resumeInProgressCareerMode &&
                (detectedState == LaunchScreenState.HOME_SCREEN || resumeInProgressRefusalReason(detectedState) != null)
            ) {
                return false
            }
            return true
        }

        /**
         * True when an open confirmation dialog with [dialogTitle] is the Legacy Select Auto-Select
         * confirmation that the navigator itself is waiting to confirm (for example when the player
         * tapped Auto-Select while the navigator was waiting on Legacy Select). Never confirms on
         * other screens, after Auto-Select is already done, during resume-in-progress recovery, or
         * during finalize-to-home.
         */
        internal fun shouldConfirmLegacyAutoSelectDialog(
            dialogTitle: String?,
            awaitingLegacyAutoSelect: Boolean,
            legacyAutoSelectAlreadyDone: Boolean,
            resumeInProgressCareerMode: Boolean,
            finalizeToHomeMode: Boolean,
        ): Boolean =
            awaitingLegacyAutoSelect &&
                !legacyAutoSelectAlreadyDone &&
                !resumeInProgressCareerMode &&
                !finalizeToHomeMode &&
                dialogTitle in
                setOf(
                    com.steve1316.uma_android_automation.components.DialogConfirmAutoSelect.title,
                    com.steve1316.uma_android_automation.components.DialogAutoSelect.title,
                )

        internal fun formatBorrowRollbackLogStatus(rolledBack: Boolean): String =
            if (rolledBack) "committed borrow rolled back (empty=true)" else "committed borrow rollback failed (empty=false)"

        /** True when `navigate()` should mint a fresh [LaunchTransactionGate] pending id. */
        internal fun shouldBeginLaunchTransaction(
            resumeInProgressCareer: Boolean,
            finalizeToHome: Boolean,
            preservePendingLaunchTransaction: Boolean,
        ): Boolean = !resumeInProgressCareer && !finalizeToHome && !preservePendingLaunchTransaction

        internal const val MAX_OSCILLATION_TRANSITIONS = 6

        internal fun shouldRefusePostRunSkillList(
            finalizeToHomeMode: Boolean,
            followsFinishedCareer: Boolean,
        ): Boolean = finalizeToHomeMode && !followsFinishedCareer

        /**
         * Decides what [handlePostRunResults] may do when a Skill List (`ButtonSkillListFullStats`)
         * lands inside the post-run handler (for example because the career-end SP label missed on
         * that capture). Only a lingering post-career Skill List after a finished career without
         * `ButtonLog` may run Reset/Back; an unfinished career-end Learn screen is refused with zero
         * taps so its skill plan is never skipped.
         */
        internal fun isVerifiedSkillListHandlerFrame(
            hasFullStats: Boolean,
            hasDialogBanner: Boolean,
            hasSkillPointsLabel: Boolean,
            requireSkillPointsLabel: Boolean,
        ): Boolean = hasFullStats && !hasDialogBanner && (!requireSkillPointsLabel || hasSkillPointsLabel)

        internal fun classifyPostRunSkillList(
            finalizeToHomeMode: Boolean,
            followsFinishedCareer: Boolean,
            hasLog: Boolean,
            newCareerLaunched: Boolean = false,
        ): PostRunSkillListAction {
            val effectiveFinishedCareer = followsFinishedCareer && !newCareerLaunched
            return when {
                shouldRefusePostRunSkillList(finalizeToHomeMode, effectiveFinishedCareer) -> PostRunSkillListAction.REFUSE_MISC_RECOVERY
                !effectiveFinishedCareer && hasLog -> PostRunSkillListAction.RECHECK_MID_CAREER_SKILL_LIST
                !effectiveFinishedCareer -> PostRunSkillListAction.REFUSE_UNFINISHED_CAREER_END_SKILL_LIST
                hasLog -> PostRunSkillListAction.CAREER_NOT_FINISHED
                else -> PostRunSkillListAction.EXIT_LINGERING_POST_RUN_SKILL_LIST
            }
        }

        /**
         * Returns true when a detected control proves an active career screen. Shared race
         * controls (`ButtonRaceExclamation`, `ButtonViewResults`) also appear in Daily Races and
         * Team Trials, so they are excluded during cold-start Home probes ([allowSharedRaceControls] = false).
         */
        internal fun shouldAllowSharedRaceControls(
            careerInFlight: Boolean,
            resumingInProgressCareer: Boolean,
            liveGameAttached: Boolean,
            careerResumed: Boolean,
            careerLaunchInitiated: Boolean,
            followsFinishedCareer: Boolean,
            newCareerLaunched: Boolean,
        ): Boolean =
            (!followsFinishedCareer || newCareerLaunched) &&
                (careerInFlight || resumingInProgressCareer || liveGameAttached || careerResumed || careerLaunchInitiated)

        internal fun isActiveCareerScreenControl(
            allowSharedRaceControls: Boolean,
            careerOnlyControl: () -> Boolean,
            sharedRaceControl: () -> Boolean,
        ): Boolean = careerOnlyControl() || (allowSharedRaceControls && sharedRaceControl())

        internal fun shouldAbortSkillListExitAfterReset(
            botRunning: Boolean,
            queueStopRequested: Boolean,
        ): Boolean = !botRunning || queueStopRequested

        internal data class DialogButtonAttempt(
            val buttonFound: Boolean,
            val tapped: Boolean,
        )

        internal enum class RevalidatedDialogAction {
            TAP_PLANNED,
            HANDLE_PURCHASE_ALARM_CLOCK,
            ABORT_CHANGED,
        }

        /**
         * Revalidates a planned between-run dialog on the fresh capture immediately before tapping
         * so a dialog swap (for example Date Changed replaced by Purchase Alarm Clock) can never
         * receive the old step's OK tap.
         */
        internal fun classifyRevalidatedBetweenRunDialog(
            expected: BetweenRunDialog,
            bannerUp: Boolean,
            currentTitle: String?,
        ): RevalidatedDialogAction {
            if (!bannerUp) return RevalidatedDialogAction.ABORT_CHANGED
            val current = BetweenRunDialog.forTitle(currentTitle)
            return when {
                current == BetweenRunDialog.PURCHASE_ALARM_CLOCK -> RevalidatedDialogAction.HANDLE_PURCHASE_ALARM_CLOCK
                current == expected -> RevalidatedDialogAction.TAP_PLANNED
                else -> RevalidatedDialogAction.ABORT_CHANGED
            }
        }

        /**
         * Distinguishes a found dialog button whose tap gesture was rejected by AccessibilityService
         * from a dialog showing none of its expected buttons, so stuck-screen diagnosis reports the
         * accessibility failure instead of misattributing it to DIALOG_NOT_CLOSED.
         */
        internal fun <B> attemptDialogButtons(
            buttons: List<B>,
            find: (B) -> Boolean,
            tap: (B) -> Boolean,
        ): DialogButtonAttempt {
            for (button in buttons) {
                if (find(button)) {
                    return DialogButtonAttempt(buttonFound = true, tapped = tap(button))
                }
            }
            return DialogButtonAttempt(buttonFound = false, tapped = false)
        }

        /**
         * Executes Reset -> Back -> validated exit-dialog confirmation on a verified Skill List,
         * checking [isStopped] before Reset, unconditionally before Back (even when Reset was absent
         * or failed), and before/during exit confirmation so a stop never produces a late tap.
         */
        internal fun executeSkillListExit(
            isStopped: () -> Boolean,
            clickReset: () -> Boolean,
            waitAfterReset: () -> Unit,
            clickBack: () -> Boolean,
            onBackSucceeded: () -> Unit = {},
            waitAfterBack: () -> Unit,
            confirmExitDialog: () -> SkillListExitConfirmResult,
            waitAfterConfirm: () -> Unit,
            onBackFailed: () -> Unit = {},
            foregroundGeneration: () -> Long = { OwnUiForeground.generation() },
        ): Boolean {
            if (isStopped()) return false
            val startGen = foregroundGeneration()
            if (clickReset()) {
                if (isStopped() || foregroundGeneration() != startGen) return false
                waitAfterReset()
            }
            if (isStopped() || foregroundGeneration() != startGen) return false
            if (clickBack()) {
                onBackSucceeded()
                waitAfterBack()
                if (isStopped()) return false
                return when (confirmExitDialog()) {
                    SkillListExitConfirmResult.NO_DIALOG -> !isStopped()
                    SkillListExitConfirmResult.CONFIRMED -> {
                        if (isStopped()) return false
                        waitAfterConfirm()
                        !isStopped()
                    }
                    SkillListExitConfirmResult.FAILED_OR_STOPPED -> false
                }
            }
            onBackFailed()
            if (!isStopped()) waitAfterBack()
            return false
        }

        /**
         * Guards MID_CAREER_SKILL_SCREEN against continuing an unfinished career during between-run
         * navigation, marks the career as resumed and in flight on legitimate resumes, and runs the
         * Skill List exit action.
         */
        internal fun isUnfinishedCareerStateForColdStartGuard(
            state: LaunchScreenState,
            quickModeDialogPresent: Boolean = false,
        ): Boolean =
            state == LaunchScreenState.ACTIVE_TRAINING_MENU ||
                state == LaunchScreenState.CONTINUE_CAREER_DIALOG ||
                state == LaunchScreenState.PURCHASE_ALARM_CLOCK_DIALOG ||
                state == LaunchScreenState.TRAINING_SELECTION_SCREEN ||
                state == LaunchScreenState.MID_CAREER_SKILL_SCREEN ||
                (state == LaunchScreenState.QUICK_MODE_PROMPT && !quickModeDialogPresent)

        internal fun stepMidCareerSkillScreen(
            followsFinishedCareer: Boolean,
            newCareerLaunched: Boolean,
            onCareerNotFinished: () -> TransitionResult,
            onCareerResumedInFlight: () -> Unit,
            exitSkillList: () -> TransitionResult,
            refuseUnfinishedCareerOnColdStart: Boolean = false,
            realCareerLaunched: Boolean = newCareerLaunched,
        ): TransitionResult {
            if (careerStillInSlotAfterFinish(followsFinishedCareer, newCareerLaunched) { true } ||
                (refuseUnfinishedCareerOnColdStart && !realCareerLaunched)
            ) {
                return onCareerNotFinished()
            }
            onCareerResumedInFlight()
            return exitSkillList()
        }

        internal fun formatDeckReadLogLine(
            raw: String,
            dotProbe: SupportDeckTypeProbe.DeckDotProbeResult,
            resolved: Int?,
        ): String {
            val rawDisplay = raw.replace("\n", " ").trim()
            val dotSummary =
                when (dotProbe) {
                    is SupportDeckTypeProbe.DeckDotProbeResult.Active -> "Active(${dotProbe.slot})"
                    SupportDeckTypeProbe.DeckDotProbeResult.NotSupportFormation -> "NotSupportFormation"
                    is SupportDeckTypeProbe.DeckDotProbeResult.Contradictory ->
                        "Contradictory(active=${dotProbe.activeSlots}, inactive=${dotProbe.inactiveSlots})"
                    is SupportDeckTypeProbe.DeckDotProbeResult.Unreadable ->
                        "Unreadable(active=${dotProbe.activeSlots}, inactive=${dotProbe.inactiveSlots})"
                }
            return "[SUPPORT_DECK] read raw='$rawDisplay' dots=$dotSummary resolved=$resolved"
        }

        /**
         * Reconciles the Support Formation deck identity from [ocrLabel] and the 10-dot page
         * indicator sampled from [sampler]. Extracted so JVM tests exercise the real reconciliation
         * path (including custom-renamed dot fallback and non-formation rejection) directly.
         */
        internal fun readDeckIdentityFromScreen(
            ocrLabel: () -> String,
            sampler: SparkPixelSampler,
            width: Int,
            height: Int,
            onRead: ((raw: String, dotProbe: SupportDeckTypeProbe.DeckDotProbeResult, resolved: Int?) -> Unit)? = null,
        ): Pair<String, Int?> {
            val raw =
                try {
                    ocrLabel()
                } catch (e: InterruptedException) {
                    throw e
                } catch (_: Exception) {
                    ""
                }
            val dotProbe =
                SupportDeckTypeProbe.probeActiveDeckDot(
                    sampler = sampler,
                    width = width,
                    height = height,
                )
            val resolved = SupportDeckSelector.resolveDeckIdentity(raw, dotProbe)
            onRead?.invoke(raw, dotProbe, resolved)
            return raw to resolved
        }

        internal fun formatDeckNumberDiagnosticLines(
            ocrLabel: () -> String,
            sampler: SparkPixelSampler,
            width: Int,
            height: Int,
            boxX: Int,
            boxY: Int,
            boxW: Int,
            boxH: Int,
        ): List<String> {
            val dotProbe = SupportDeckTypeProbe.probeActiveDeckDot(sampler = sampler, width = width, height = height)
            val dotDeck = (dotProbe as? SupportDeckTypeProbe.DeckDotProbeResult.Active)?.slot
            var ocrError: String? = null
            val raw =
                try {
                    ocrLabel()
                } catch (e: InterruptedException) {
                    throw e
                } catch (e: Exception) {
                    ocrError = e.message ?: "error"
                    ""
                }
            val ocrDeck = if (ocrError != null) null else SupportDeckSelector.parseDeckLabel(raw, dotDeck)
            val resolved = if (ocrError != null) dotDeck else SupportDeckSelector.resolveDeckIdentity(raw, dotProbe)
            val rawDisplay = if (ocrError != null) "<ocr failed: $ocrError>" else raw.replace("\n", " ").trim()
            val guidance =
                when {
                    resolved != null && ocrDeck == null ->
                        "Resolved Deck $resolved from Support Formation page dots (custom deck name or unreadable OCR label; no OCR box tuning needed)."
                    resolved != null ->
                        "Resolved Deck $resolved (production identity matches)."
                    ocrDeck != null && dotDeck != null && ocrDeck != dotDeck ->
                        "Blocked: OCR parsed Deck $ocrDeck while Support Formation page dots read Deck $dotDeck (contradiction fails closed in production)."
                    dotDeck == null && ocrDeck == null ->
                        "Unresolved: neither OCR nor Support Formation page dots identified a deck. Park on Support Formation or check deckNumberColFraction / deckNumberRowYFraction / deckNumberBox*."
                    else ->
                        "Blocked: OCR label '$rawDisplay' was rejected as malformed without matching page-dot confirmation."
                }
            return listOf(
                "[DECK-NUM-TEST] ===== Deck-number read-only diagnostic (${width}x${height}) =====",
                "[DECK-NUM-TEST] raw OCR='$rawDisplay' -> ocrDeck=$ocrDeck dotDeck=$dotDeck resolved=$resolved (box x=$boxX y=$boxY w=$boxW h=$boxH)",
                "[DECK-NUM-TEST] $guidance ===== end =====",
            )
        }

        internal fun shouldReverifyLegacyPostBorrowDeck(
            postBorrowVerified: Boolean,
            startCareerClickAttempts: Int,
        ): Boolean = !postBorrowVerified || startCareerClickAttempts > 0

        internal fun revokeCachedBuildAwareReadyIfDeckDrifted(
            existing: BuildAwareLaunchResult,
            currentDeck: Int?,
            requiredDeck: Int?,
        ): BuildAwareLaunchResult? {
            val expectedDeck = existing.deckNumberAtEnd
            val deckIntact =
                currentDeck != null &&
                    expectedDeck != null &&
                    currentDeck == expectedDeck &&
                    (requiredDeck == null || currentDeck == requiredDeck)
            if (deckIntact) return null
            val brokenPre = existing.preconditions.copy(ownedDeckIntact = false)
            return existing.copy(
                state = BuildAwareLaunchGate.evaluate(brokenPre),
                preconditions = brokenPre,
                furthestStage = BuildAwareLaunchGate.furthestStageReached(brokenPre),
                deckNumberAtEnd = currentDeck,
                reason = "active support deck changed or became unreadable before Start Career retry",
            )
        }

        internal fun assembleLaunchDeckObservation(
            launchTxId: String,
            requiredDeck: Int?,
            supportDeckPreBorrowVerified: Boolean,
            postBorrowVerified: Boolean,
            typeCounts: IntArray?,
            typeCountsAttempted: Boolean,
            typeCountsFailureReason: String?,
            launchBorrowTap: Pair<String, String>?,
            borrowPickerOpenedThisLaunch: Boolean,
            curatedBorrows: List<String>,
        ): LaunchDeckObservation {
            val slot = requiredDeck?.takeIf { supportDeckPreBorrowVerified && postBorrowVerified }
            val slotReason =
                when {
                    requiredDeck == null -> "not read: Required Support Deck is off"
                    slot == null -> "Deck $requiredDeck was not verified on both sides of the borrow"
                    else -> null
                }
            val typeCountsReason = resolveDeckTypeCountsReason(typeCounts, typeCountsAttempted, typeCountsFailureReason)
            val borrow = launchBorrowTap?.let { (identity, action) -> launchBorrowFromTap(identity, action, curatedBorrows) }
            val borrowReason =
                when {
                    borrow != null -> null
                    !borrowPickerOpenedThisLaunch -> "not tapped: the Friends slot was already filled"
                    else -> "not tapped: the picker opened but no row tap was recorded"
                }
            return LaunchDeckObservation(
                launchTransactionId = launchTxId,
                slot = slot,
                slotReason = slotReason,
                typeCounts = typeCounts?.toList(),
                typeCountsReason = typeCountsReason,
                borrow = borrow,
                borrowReason = borrowReason,
            )
        }

        internal fun buildReadyWrongDeckFailure(
            deckNumberAtEnd: Int,
            requiredDeck: Int,
            slotCommitted: Boolean,
            rollbackSucceeded: Boolean,
        ): TransitionResult.Failed {
            val rollbackReason =
                if (slotCommitted && !rollbackSucceeded) {
                    " Committed borrow rollback did not clear the Friends slot; check or clear the Friends slot on Support Formation before restarting."
                } else {
                    ""
                }
            val rollbackAction =
                if (slotCommitted && !rollbackSucceeded) {
                    " Re-select Deck $requiredDeck, check or clear the Friends slot on Support Formation, and restart the queue."
                } else {
                    " Re-select Deck $requiredDeck on the Support Formation screen and restart the queue."
                }
            return TransitionResult.Failed(
                reason =
                    "Build-aware launch reached READY but the active deck is $deckNumberAtEnd, not required $requiredDeck; " +
                        "Start Career refused so no TP is spent on the wrong deck.$rollbackReason",
                transition = "SUPPORT_DECK_SCREEN -> PRE_RUN_CONFIRMATION",
                recommendedAction = rollbackAction.trim(),
                reasonKey = "REQUIRED_DECK",
            )
        }

        internal fun buildBlockedBuildAwareFailure(
            launch: BuildAwareLaunchResult,
            requiredDeck: Int?,
            rollbackSucceeded: Boolean,
        ): TransitionResult.Failed {
            val deckIntegrityBlocked = launch.preconditions.borrowIdentityVerified && !launch.preconditions.ownedDeckIntact
            val rollbackNote =
                if (launch.slotCommitted && !rollbackSucceeded) {
                    " Committed borrow rollback did not clear the Friends slot; check or clear the Friends slot on Support Formation before restarting."
                } else {
                    ""
                }
            if (deckIntegrityBlocked) {
                val deckDetail =
                    when {
                        launch.deckNumberAtEnd == null ->
                            "active support deck identity was unreadable or disagreed with page dots after the borrow (started on Deck ${launch.deckNumberAtStart ?: "?"})"
                        else ->
                            "active support deck changed from Deck ${launch.deckNumberAtStart ?: "?"} to Deck ${launch.deckNumberAtEnd} during the borrow"
                    }
                val action =
                    if (requiredDeck != null) {
                        "Confirm Deck $requiredDeck is selected on the Support Formation screen and restart the queue.$rollbackNote"
                    } else {
                        "Confirm the intended support deck is selected on the Support Formation screen and restart the queue.$rollbackNote"
                    }
                return TransitionResult.Failed(
                    reason = "Build-aware launch blocked (${launch.state}): $deckDetail. Start Career refused; no legacy fallback.$rollbackNote",
                    transition = "SUPPORT_DECK_SCREEN -> PRE_RUN_CONFIRMATION",
                    recommendedAction = action,
                    reasonKey = "REQUIRED_DECK",
                )
            }
            return TransitionResult.Failed(
                reason = "Build-aware launch blocked: ${launch.state}${launch.reason?.let { " ($it)" } ?: ""}. Start Career refused; no legacy fallback.$rollbackNote",
                transition = "SUPPORT_DECK_SCREEN -> PRE_RUN_CONFIRMATION",
                recommendedAction = "Push a fresh BUILD_AWARE intent (outcomes/smart_borrow_intent.json) for this target, or disable Build-Aware Launch to use the legacy borrow.$rollbackNote",
            )
        }

        /** Resets the session-scoped TP restore counter and derives the session's cap from the
         * configured queue length. Called when a new bot session starts. */
        internal fun resetTpRestoresForSession(totalRuns: Int = 1) {
            tpRestoresThisSession = 0
            maxTpRestoresThisSession = sessionRestoreCapFor(totalRuns)
            pendingTpRestoreItem = null
        }
    }

    init {
        rememberScreenTopInset(context)
    }

    /**
     * Detects two-state A <-> B alternation (such as POST_RUN_RESULTS <-> UNMATCHED_CONFIRM_DIALOG)
     * that resets [stuckInStateCount] every tick. Distinguishes sub-keys (such as different
     * BetweenRunDialog kinds) so distinct Home popups never trip as a loop.
     */
    internal class StateOscillationTracker(
        private val maxTransitions: Int = MAX_OSCILLATION_TRANSITIONS,
    ) {
        private data class Entry(val state: LaunchScreenState, val subKey: String?)

        private var entryA: Entry? = null
        private var entryB: Entry? = null
        private var lastEntry: Entry? = null

        val stateA: LaunchScreenState?
            get() = entryA?.state
        val stateB: LaunchScreenState?
            get() = entryB?.state
        val lastState: LaunchScreenState?
            get() = lastEntry?.state
        var transitions: Int = 0
            private set

        fun reset() {
            entryA = null
            entryB = null
            lastEntry = null
            transitions = 0
        }

        fun record(state: LaunchScreenState, exempt: Boolean = false, subKey: String? = null): Boolean {
            if (exempt) {
                reset()
                return false
            }
            val current = Entry(state, subKey)
            val prev = lastEntry
            if (prev == null) {
                entryA = current
                lastEntry = current
                transitions = 0
                return false
            }
            if (current == prev) {
                return false
            }
            if (entryB == null) {
                entryB = current
                lastEntry = current
                transitions = 1
            } else if (current == entryA || current == entryB) {
                lastEntry = current
                transitions++
            } else {
                entryA = prev
                entryB = current
                lastEntry = current
                transitions = 1
            }
            return transitions >= maxTransitions
        }
    }

    internal enum class PostRunSkillListAction {
        REFUSE_MISC_RECOVERY,
        REFUSE_UNFINISHED_CAREER_END_SKILL_LIST,
        RECHECK_MID_CAREER_SKILL_LIST,
        CAREER_NOT_FINISHED,
        EXIT_LINGERING_POST_RUN_SKILL_LIST,
    }

    /** Screen states in the between-run navigation flow. */
    enum class LaunchScreenState {
        /** Career summary screen showing final stats, with "Complete Career" button. */
        CAREER_SUMMARY,

        /** Career-end "Learn" skill purchase screen - the skill list without the in-career Log button. */
        CAREER_END_SKILL_SCREEN,

        /** In-career "Learn" skill purchase screen - the skill list carrying both Full Stats and the in-career Log button. */
        MID_CAREER_SKILL_SCREEN,

        /** "Complete Career" confirmation dialog with "Cancel" and "Finish" buttons. */
        COMPLETE_CAREER_CONFIRMATION,

        /** Post-career result screens with Next/OK/Close/Confirm buttons. */
        POST_RUN_RESULTS,

        /** Post-career "Skill Evolution" dialog where Confirm stays disabled until every evolvable skill has a selection. */
        SKILL_EVOLUTION_DIALOG,

        /** Post-career "EVOLVED! <skill>" full-screen cut-in shown after confirming Skill Evolution. */
        SKILL_EVOLUTION_CUT_IN,

        /** The game's "quit the game?" confirmation dialog (Cancel / OK); dismissed with Cancel, never OK. */
        QUIT_GAME_DIALOG,

        /** An unmatched OK+Cancel confirmation dialog between runs (unread or unmapped title); dismissed with Cancel, never OK. */
        UNMATCHED_CONFIRM_DIALOG,

        /** Career-end SPARKS screen: the generated spark set with "Reroll Sparks" + Confirm. */
        SPARKS_SCREEN,

        /** "Confirm Reroll" spend dialog ("Spend 30 TP to reroll Sparks?"). Detected only while
         * this career's transaction holds an approved spend, as a recovery net for a missed
         * inline spend click; its green button is the spend and must never be pressed blind. */
        CONFIRM_REROLL_DIALOG,

        /** Career-end "You need N more TP to reroll Sparks. Restore TP?" prompt (No / Restore).
         * Declined with No so the original sparks can be kept and career finalization continues. */
        SPARKS_REROLL_TP_PROMPT,

        /** "Sparks Rerolled" result screen after a successful spend: the redrawn set + Next. */
        SPARKS_REROLLED_RESULT,

        /** "Spark Selection" intro dialog ("Select which Sparks to keep.") + Next. */
        SPARK_SELECTION_INTRO,

        /** The Spark Selection pager: page 1 "Rerolled Sparks", page 2 "Original Sparks", with
         * chevrons, page dots, and a Confirm that irreversibly commits the visible page. */
        SPARK_SELECTION_PAGER,

        /** The Spark Selection "Confirmation" dialog: a green header naming the chosen set, the
         * full list, and Cancel/Confirm ("You won't be able to change Sparks later."). */
        SPARK_SELECTION_CONFIRMATION,

        /** The ORDINARY keep confirmation raised by Confirm on the SPARKS screen: the same
         * dialog chrome but a plain "Sparks" pill instead of a chosen-side name, and no reroll
         * in play. Every no-reroll career ends on it. Distinct from the post-reroll selection
         * confirmation on purpose - it names no side, so the winner-header logic must never
         * run against it. */
        SPARKS_KEEP_CONFIRMATION,

        /** "Career Complete" dialog with "To Home" / "Edit Team" buttons. */
        CAREER_COMPLETE_DIALOG,

        /** "Continue Career" dialog with "Cancel" and "Resume" buttons. */
        CONTINUE_CAREER_DIALOG,

        /** "Purchase Alarm Clock" mid-career dialog: proves an active career is open; handed off without tapping OK. */
        PURCHASE_ALARM_CLOCK_DIALOG,

        /** "Veteran Umamusume Max" popup: the veteran roster is full and no career can start until one
         * is transferred/released. Terminal - the queue stops with a clear reason rather than looping. */
        VETERAN_UMAMUSUME_MAX,

        /** Game main menu with the bottom menu bar. */
        HOME_SCREEN,

        /** Scenario Select carousel. Paged to the run's target scenario before advancing. */
        SCENARIO_SELECT,

        /**
         * Trainee Select roster (the grid of owned units). The game shows it on every launch with a
         * green Next; the non-rotation path taps through it as POST_RUN_RESULTS (keeping the last
         * trainee). Under rotation it is detected via header OCR and handled by selecting the target
         * trainee and verifying her name (match-or-stop).
         */
        TRAINEE_SELECT_SCREEN,

        /** Legacy / Inheritance selection screen with Auto-Select button (and Carnival event banner during the Racing Carnival event). The Next button is disabled until Auto-Select fills both legacy slots. */
        LEGACY_SELECT_SCREEN,

        /** Support card deck with Auto-Select / Reset buttons. */
        SUPPORT_DECK_SCREEN,

        /** "Start Career!" button visible for final confirmation. */
        PRE_RUN_CONFIRMATION,

        /** Quick-mode / shorten-events prompt. Requires template (not yet provided). */
        QUICK_MODE_PROMPT,

        /** In-career "tap to continue" screen that shows a Skip pill (scenario-event cutscene, goal
         * intro, race intro). Distinct from QUICK_MODE_PROMPT: advances on a body tap (not the Skip
         * pill), does not run the skip-maxing handler, and is exempt from the per-state stuck-limit
         * because a cutscene legitimately spans many frames under one state label. */
        TAP_TO_CONTINUE,

        /** Opening cinematic / intro. Detected via Skip button or requires Pause template. */
        CINEMATIC_INTRO,

        /** Bot's normal start point - the in-career training menu. Navigation is complete. */
        ACTIVE_TRAINING_MENU,

        /** "Restore TP?" confirmation - the account lacks Training Points for another career. */
        TP_RESTORE_DIALOG,

        /** Recover TP quantity popup (Min/-/+/Max over Cancel/OK) opened from the Recover TP
         * picker. Gets its own state so its green OK can never fall through to the generic
         * POST_RUN_RESULTS clicker, and so a restore cut short mid-flow (or a queue started
         * cold on this screen) is finished instead of wedging. */
        RECOVER_TP_QUANTITY,

        /** A titled game dialog from [BetweenRunDialog] (Notices, a connection error, ...), handled
         * by title instead of counting as an unknown screen. */
        DIALOG_HANDLED,

        /** The game's own loading or "Connecting" screen (the in-career waitForLoading templates),
         * such as the reconnect after a Retry: waited out without a tap, never an unknown screen. */
        GAME_LOADING,

        /** The game's title screen ("TAP TO START") between runs, pixel-probed ([TitleScreenProbe]). */
        TITLE_SCREEN,

        /** An Uma Outing popup after the game-day reset (Login Bonus or Gauge MAX), by its banner ([dismissUmaOutingPopup]). */
        UMA_OUTING_POPUP,

        /** The in-career Training selection screen, pixel-probed ([TrainingSelectionProbe]): a
         * career left there by a stop or restart. Its Skip pill is never the launch prompt. */
        TRAINING_SELECTION_SCREEN,

        /** Screen could not be identified by any detector. */
        UNKNOWN,
    }

    // Create a temporary Game instance to access CustomImageUtils for template matching.
    // Lightweight - reads settings from SQLite and instantiates CV utils, but starts no automation.
    // The scenario has already been validated by the first successful run, so the Game
    // constructor should not throw. If it does, navigate() catches it and returns a failure.
    private var tempGame: Game? = null
    private var imageUtils: CustomImageUtils? = null
    private var ownsTempGame = false

    // Session-scoped flag: Auto-Fill has already been clicked in this navigation session.
    // Prevents infinite loops when the Auto-Fill button remains visible after clicking it.
    private var autoFillAlreadyDone: Boolean = false

    /** Finalize mode for the queue's final run: end navigation successfully at the home lobby
     * instead of launching another career (set per navigate() call). */
    private var finalizeToHomeMode: Boolean = false

    /**
     * True when the career that was on screen has already finished and been recorded, so no campaign
     * is coming back to drive its end screens. Set by the queue's between-run navigation. Distinct
     * from [finalizeToHomeMode], which also implies no campaign but stops at Home instead of
     * launching the next career.
     */
    private var previousCareerCompleteMode: Boolean = false

    /** True when this navigation follows a career the bot finished ([finalizeToHomeMode] or
     * [previousCareerCompleteMode]) in a career scenario. Set per navigate(). */
    private var followsFinishedCareer: Boolean = false

    /** True once a launch latched after Home in this navigation ([launchesNewCareer]). Reset per navigate(). */
    private var newCareerLaunched: Boolean = false

    /** Single-run trainee expectation (set per navigate() call by Game.kt's auto-navigation from
     * general.appliedPresetTrainee). When non-blank, the Trainee Select gate arms and the handler
     * verifies/hunts THIS name - never queueState.currentTrainee, whose stale leftover from an
     * interrupted queue is how a Rudolf single run nearly launched El Condor under his settings
     * (2026-07-09, twice). Blank on every queue-managed navigate() call, keeping those paths
     * byte-identical. */
    private var singleRunTraineeTarget: String = ""
    private var singleRunTraineeTargetExcludes: String = ""

    /** True once the Trainee Select handler ran for a single-run expectation this navigate() call.
     * Read by the Legacy Select backstop: expectation armed + roster never handled = a missed
     * detection tapped through the roster and the preselected trainee may be wrong. */
    private var singleRunTraineeSelectHandled: Boolean = false

    // Session-scoped flag: Auto-Select on the Legacy Select screen has already been clicked.
    // The Auto-Select button stays visible after a successful run - without this guard the
    // navigator would re-enter Legacy Select handling each iteration instead of clicking Next.
    private var legacyAutoSelectAlreadyDone: Boolean = false
    private var awaitingLegacyAutoSelect: Boolean = false
    private var pendingLegacyConfirmAutoSelectDialog: Boolean = false
    private val legacyPostAutoSelectState = LegacyPostAutoSelectState()

    /** The Home tab was tapped once this navigation: Home showed no CAREER button, or an unknown screen showed the tab unselected. */
    private var homeTabRetried: Boolean = false

    // Back presses this navigation spent returning to Trainee Select from a later setup screen.
    private var traineeSelectBacks = 0

    // Session-scoped flag: passive lineage capture has already run (or been attempted) on the
    // populated Legacy Select summary this launch. The post-Auto-Select branch re-enters each
    // iteration, so without this the capture would repeat; it must run at most once per launch.
    private var lineageCaptureAttempted: Boolean = false

    // Session-scoped flag: Skip toggle has already been maxed (Skip >>) in this session.
    private var skipToggleAlreadyDone: Boolean = false

    /** True when this call was made to resume a career that is already running (the in-career loop's
     * lobby re-entry), not to launch a new one. No launch Quick Mode prompt exists on that path, so
     * the skip-maxing handler stays unreachable there however the pill reads. Set per navigate(). */
    private var resumeInProgressCareerMode: Boolean = false

    /** True when the queue re-enters a career already in the game's slot (Game.start's
     * careerInFlight): a Skip pill is then never the launch Quick Mode prompt. Unlike
     * [resumeInProgressCareerMode] it changes nothing else. Set per navigate(). */
    private var careerInFlightMode: Boolean = false

    /** True once this navigation clicked Resume on Continue Career, which proves a career occupies the
     * game's slot. Kept across a launch started over from the title screen. */
    @Volatile
    var careerResumed: Boolean = false
        private set

    /** True once this navigation clicked "Start Career!" or reached a post-Start screen
     * (Cinematic Intro, Quick Mode prompt, or Tap to Continue), meaning a career may now occupy
     * the game's slot even if navigation later fails before reaching the training menu. Never set
     * merely by detecting Pre-Run Confirmation before its mode and deck gates pass. */
    @Volatile
    var careerStartTapped: Boolean = false
        private set

    /** True once the game accepted Start Career (reached a post-Start screen or post-tap loading) rather than stopping on a second confirmation or TP-short dialog. */
    @Volatile
    var careerLaunchAccepted: Boolean = false
        private set

    /** True when the most recent [gameLoading] match saw "Now Loading" (a scene transition) rather than bare "Connecting". */
    private var lastLoadingConfirmedTransition: Boolean = false

    // Set by a Resume tap in this pass; a launch started over from the title screen drives again.
    private var resumeHandoverPending = false

    // Session-scoped: the game's Back was pressed on the Training selection screen this navigation.
    private var trainingSelectionBackPressed = false

    private val skipStateLog = PersistentSkipStateLog(TAG, "launch")

    // Session-scoped latch: the launch has provably advanced PAST Start Career (we have reached
    // the final confirmation / cinematic / quick-mode prompt). Once set, Trainee Select is no longer
    // a legal screen, so the rotation detector is disarmed. The game shows an in-career "Umamusume
    // Details" card on turn 1 of every freshly started career, and its character portrait makes the
    // header-region OCR hallucinate "TRAINEE", which made isTraineeSelectScreen classify the card as
    // the roster and stop the queue on the wrong trainee every launch. The card is left to the
    // campaign's umamusume_details handler, which reads the real in-career name and runs
    // verifyRotationTrainee.
    private var careerLaunchInitiated: Boolean = false

    /** True when [careerLaunchInitiated] latched on a launch screen rather than a resume Skip pill ([exportsCareerLaunched]). */
    private var careerLaunchScreenSeen: Boolean = false

    /** True once Scenario Select advanced on the run's scenario in this navigation ([launchPickedScenario]). Reset per navigate(), a start over included. */
    private var scenarioSelectAdvanced: Boolean = false

    /** Canonical scenario name advanced at Scenario Select in this navigation ([launchPickedScenarioName]). Reset alongside [scenarioSelectAdvanced]. */
    private var scenarioSelectPickedName: String = ""

    // The dialog detectScreenState saw for DIALOG_HANDLED, and the outage it belongs to. A new
    // budget per navigate(); the start time bounds retries by StartModule's navigation deadline.
    private var pendingBetweenRunDialog: BetweenRunDialog? = null
    private var betweenRunConnectionBudget = ConnectionOutageBudget()
    private var navigationStartedAtMs: Long = 0L

    // Title Screen, the title tap and the one relaunch for this navigation. Kept, with the deadline and
    // the outage budget, when the launch starts over from the title screen ([restartingLaunch]).
    private var betweenRunRecovery = BetweenRunRecovery(coldStartOnHome = false, previousCareerComplete = false, finalizeToHome = false, campaignOwnsCareer = true)
    private var restartingLaunch = false
    private var liveGameAttached = false

    // The accessibility repairs this navigation asked for, which decide its stuck-failure reason
    // (navigatorStuckKey). Reset per navigate().
    private var navRepairRefused = false
    private var stuckScreenRebindIssued = false
    private var tapScreenRebindIssued = false
    private var titleScreenRebindIssued = false
    private var dialogTappedOnThisScreen = false

    // The branch handlePostRunResults took on its last two runs on this screen, for stuckCountAfter.
    private var postRunLabelBefore: String? = null
    private var lastPostRunLabel: String? = null

    // --- Cold-start Trainee Select liveness (2026-08-10) ---
    // True while THIS launch still owes a roster verification: rotation is on, or a single-run target
    // is armed, and a career is actually being launched (not a finalize-to-home pass). It gates the
    // careerLaunchInitiated latch (a launch that still owes a Trainee Select cannot have passed Start
    // Career - the landed Legacy/Deck/Pre-Run identity backstops make that impossible - so a
    // CINEMATIC_INTRO / TAP_TO_CONTINUE seen while this is true is a pre-career scenario/event intro
    // Skip button, a false positive that must not disable the roster detector) and it arms the
    // roster-liveness expectation in handlePostRunResults. Cleared at the verified-advance points in
    // handleTraineeSelectScreen; reset per navigate().
    private var rosterSelectionPending: Boolean = false
    // True once HOME_SCREEN has been seen this navigation - past any post-career-results screens and
    // into the career-creation flow. Scopes the roster-liveness expectation so it never suppresses the
    // legitimate between-run results Next that precedes Home.
    private var launchFlowEntered: Boolean = false
    // Bounded settle-and-reprobe counter for the roster-liveness expectation. Reset per navigate() and
    // whenever a fresh probe re-recognizes the roster or scenario screen.
    private var rosterExpectationReprobes: Int = 0

    // Session-scoped counters for the support deck screen. The borrowed friend card never
    // persists between careers, and the game silently ignores Start Career while that slot
    // is empty, so both paths need bounded retries instead of an open-ended click loop.
    private var friendSlotFillAttempts: Int = 0
    private var startCareerClickAttempts: Int = 0

    // Duplicate-borrow replacement state, reset per navigate(). A borrow of a character already
    // in the deck COMMITS in the picker but blocks Start Career; the deck screen then marks both
    // cards with a "! Duplicate Support" pill. Each replacement excludes the refused character so
    // the next pick moves down the priority list instead of repeating the clash.
    private var borrowDuplicateReplacements: Int = 0
    private val borrowExcludedCharacters = mutableSetOf<String>()
    private var lastBorrowPickEntry: String? = null

    // The last borrow row tap this launch sent (identity text, action name), for the career's deck record; a replacement overwrites it.
    private var launchBorrowTap: Pair<String, String>? = null
    private var borrowPickerOpenedThisLaunch: Boolean = false
    private var borrowPreTapValidationGate = BorrowPreTapValidationGate()
    private var borrowPostSelectionValidationGate = BorrowPostSelectionValidationGate()
    private var borrowPostSelectionAuthority = BorrowPostSelectionAuthority.PRODUCTION_LAUNCH
    private var borrowPostSelectionTpRawAtStart: String? = null
    private var lastBorrowPostSelectionValidationResult: BorrowPostSelectionResult? = null

    private val productionPostSelectionValidationActive: Boolean
        get() = borrowPostSelectionAuthority.allowsPostSelectionValidation(borrowPostSelectionValidationGate.armed)

    private var borrowAccessibilityScrollFaultInjector = BorrowAccessibilityScrollFaultInjector()

    // The capture the borrow list walker read its current screen from. The page-advance swipe
    // needs the capture's dimensions for its coordinates, and reusing the screen's own capture
    // keeps a walk at exactly one capture per page.
    private var lastBorrowListBitmap: Bitmap? = null

    // The launch's active trainee identity (bare name or "[Outfit] Name"), used to reject borrow
    // candidates of the trainee's own character - the game refuses such a deck with a red
    // "! Trainee" pill and a disabled Start Career, which once burned a whole queued run.
    private var borrowLaunchTraineeTarget: String = ""

    // Set when the trainee-conflict refusal was detected by the transient formation message
    // rather than a pill template, so the next handler pass routes into the borrow replacement
    // flow even though the pill checks missed.
    private var forceBorrowReplacement: Boolean = false

    // Explicit saved-support-formation selection (2026-08-13 wrong-deck incident). When a run
    // requires a specific saved deck (runQueue.supportDeckIndex; 1..10, 0 = off), the navigator
    // must select and positively verify that deck on the career-start Support Formation screen
    // before Auto-Fill, Smart Borrow, or Start Career, and re-verify it after the borrow. Null =
    // no explicit deck (legacy: leave whatever formation the screen shows). All reset per navigate().
    private var requestedSupportDeckIndex: Int? = null
    private var supportDeckPreBorrowVerified: Boolean = false
    private var supportDeckPostBorrowVerified: Boolean = false

    // The type count badges read on the Support Formation screen at its Start Career tap (the only screen that shows them);
    // null when the badges could not be read. Reset per navigate() and per borrow replacement.
    private var deckTypeCountsAtStart: IntArray? = null
    private var deckTypeCountsAttempted: Boolean = false
    private var deckTypeCountsFailureReason: String? = null
    private var supportDeckAutoFillSuppressedLogged: Boolean = false

    // Build-aware launch state (reset per navigate()). lastBuildAwareLaunchResult holds the transaction
    // outcome for THIS launch; its state, through [BuildAwareLaunchGate.canStartCareer], is the single
    // structural authority both Start Career taps consult -- so the final confirmation gate
    // ([handlePreRunConfirmation]) cannot confirm a borrow the build-aware transaction never brought to
    // READY this session (e.g. a resume that lands on the confirmation screen after a process restart).
    // buildAwareLaunchBlocked latches a blocked attempt so a re-entered pass stays failed rather than
    // re-running the whole transaction. Both are inert unless runQueue.enableBuildAwareLaunch is on.
    private var lastBuildAwareLaunchResult: BuildAwareLaunchResult? = null
    private var buildAwareLaunchBlocked: Boolean = false

    // The finalization-verdict token captured when this navigation began (null when none was
    // armed). Only a verdict matching it may govern this navigation's Complete Career / Finish
    // clicks - see CareerFinalizeGate for the lifecycle.
    private var expectedFinalizeToken: String? = null

    // Whether the finalization guard applies to this navigation (global Skill Spend Mode is
    // Adaptive). Manual navigations keep the pre-guard behavior bit-for-bit.
    private var finalizeGuardActive: Boolean = false

    private val gestureUtils: MyAccessibilityService get() = MyAccessibilityService.getInstance()

    /** Non-null accessor for imageUtils. Only call after ensureInitialised() returns true. */
    private val iu: CustomImageUtils get() = imageUtils!!

    /**
     * Initialises the temporary Game instance for image utilities.
     * Returns false if initialisation failed.
     */
    private fun ensureInitialised(): Boolean {
        if (imageUtils != null) return true
        return try {
            val game = Game(context)
            tempGame = game
            imageUtils = game.imageUtils
            ownsTempGame = true
            true
        } catch (e: InterruptedException) {
            // The queue-side navigation deadline interrupts this thread when a call below us
            // wedges (e.g. Game construction never returning after a mid-navigation
            // accessibility-service kill). Let it unwind instead of reporting a constructor error.
            throw e
        } catch (e: Exception) {
            MessageLog.e(TAG, "[NAV] Failed to create Game instance for image utils: ${e.message}")
            false
        }
    }

    /**
     * Point this navigator at an already-live [Game] instead of letting [ensureInitialised] build a
     * throwaway one. Used when the in-career loop drives the navigator mid-career (re-entering a
     * career after a daily-reset bounce to the Home lobby) so we reuse the running capture pipeline
     * rather than standing up a second Game beside it. Call before isOnHomeScreen()/navigate().
     */
    fun attachLiveGame(game: Game) {
        close()
        tempGame = game
        imageUtils = game.imageUtils
        liveGameAttached = true
    }

    /** Frees the Tesseract engines of the Game [ensureInitialised] built; an attached or injected Game stays untouched. */
    override fun close() {
        if (!ownsTempGame) return
        ownsTempGame = false
        val game = tempGame
        tempGame = null
        imageUtils = null
        game?.imageUtils?.releaseTesseract()
    }

    /** The Rewards and Club step on Home; null when no part is on or no Game could be built. */
    fun runDailyExtras(): List<String>? = if (ensureInitialised()) tempGame?.let { GameExtrasDevice.runFromSettings(it) } else null

    /** Presses the game's Back until Home shows; presses nothing on a screen without a Back. */
    fun backOutToHome(): Boolean {
        if (!ensureInitialised()) return false
        return backOutOfLaunch(::isOnHomeScreen, { ButtonBack.click(iu) }, { waitSafe(1.5) }, LAUNCH_BACK_OUT_MAX_PRESSES)
    }

    /**
     * One-shot probe: is the game parked on the main home screen?
     *
     * Used by the queue before run 1. The navigator otherwise only runs BETWEEN careers,
     * so a queue started while the game sits at home (e.g. a previous queue failed out
     * between runs) used to burn the first run on failed screen detection inside the
     * career loop. Returns false on any initialisation or detection problem - the queue
     * then behaves exactly as it did before this probe existed.
     */
    private fun allowSharedRaceControlsNow(): Boolean =
        shouldAllowSharedRaceControls(
            careerInFlight = careerInFlightMode,
            resumingInProgressCareer = resumeInProgressCareerMode,
            liveGameAttached = liveGameAttached,
            careerResumed = careerResumed,
            careerLaunchInitiated = careerLaunchInitiated,
            followsFinishedCareer = followsFinishedCareer,
            newCareerLaunched = newCareerLaunched,
        )

    /** Refuses Continue Career and Purchase Alarm Clock during cold-start Home launch after a credited PHASE_LAUNCHING run. */
    internal var refuseUnfinishedCareerOnColdStart: Boolean = false

    /** Last state observed by [isOnHomeScreen]; null when the probe could not initialise or threw. */
    @Volatile
    internal var lastHomeProbeState: LaunchScreenState? = null

    /** True when [lastHomeProbeState] was [LaunchScreenState.QUICK_MODE_PROMPT] with the Quick Mode dialog actually up. */
    @Volatile
    internal var lastHomeProbeQuickModeDialog: Boolean = false

    /** Measures the device's text-scale gate on the current frame (used before cold-start Home launches). */
    internal fun measureTextScale(): String = iu.measureTextScale()

    fun isOnHomeScreen(): Boolean {
        lastHomeProbeState = null
        lastHomeProbeQuickModeDialog = false
        if (!ensureInitialised()) return false
        return try {
            val state = detectScreenState(deepHomeProbe = true, allowSharedRaceControls = false)
            if (state == LaunchScreenState.QUICK_MODE_PROMPT) {
                val bmp = iu.getSourceBitmap()
                lastHomeProbeQuickModeDialog =
                    quickModeDialogPresent(SparkPixelSampler { x, y -> bmp.getPixel(x, y) }.onScreen(ScreenBand.DIALOG, bmp.width, bmp.height))
            }
            lastHomeProbeState = state
            if (state == LaunchScreenState.UNKNOWN) {
                // Every caller of this probe EXPECTS the lobby (cold start, daily-reset bounce,
                // post-restart recovery), so a screen no detector recognises is exactly what a
                // reskinned lobby looks like - photograph it as recapture material. Throttled via
                // the companion because the daily-reset path re-probes every unknown tick on a
                // fresh navigator instance.
                val now = System.currentTimeMillis()
                if (now - lastHomeProbeCaptureAtMs > HOME_PROBE_CAPTURE_THROTTLE_MS) {
                    lastHomeProbeCaptureAtMs = now
                    captureFailureScreenshot("home_probe_unknown")
                }
            }
            state == LaunchScreenState.HOME_SCREEN
        } catch (e: InterruptedException) {
            throw e
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Navigates from the post-run state to the active training menu for the next queued run.
     *
     * @param reuseLastLaunchSetup If true, attempt to reuse the previous trainee/deck setup.
     * @param finalizeToHome If true, stop successfully at the home lobby instead of launching
     *   another career - used after a queue's final run so the career-end flow (summary, results,
     *   the sparks screen and its reroll, veteran registration) still completes.
     * @param singleRunTrainee Applied-preset trainee for a SINGLE (non-queue) launch, in the
     *   roster-preview form. When non-blank, Trainee Select is verified against this name instead
     *   of being tapped through on the game's sticky preselection; queue callers leave it blank.
     * @param singleRunTraineeExcludes Sibling-outfit names to skip for [singleRunTrainee],
     *   newline-joined (same convention as queueState.currentTraineeExcludes).
     * @param resumeInProgressCareer If true, this call re-enters a career that is already running
     *   (the in-career loop's lobby re-entry) instead of launching a new one, so no launch Quick
     *   Mode prompt is coming and the skip-maxing handler must stay unreachable.
     * @param coldStartOnHome If true, the queue's cold Start found the game on Home and re-enters no
     *   interrupted career, so no career is in flight ([BetweenRunRecovery]).
     * @param careerInFlight If true, the queue re-enters a career already in the game's slot, so no
     *   launch Quick Mode prompt is coming ([careerInFlightMode]).
     * @return A [NavigationResult] indicating success or failure with diagnostics.
     */
    fun navigate(
        reuseLastLaunchSetup: Boolean,
        finalizeToHome: Boolean = false,
        singleRunTrainee: String = "",
        singleRunTraineeExcludes: String = "",
        previousCareerComplete: Boolean = false,
        resumeInProgressCareer: Boolean = false,
        coldStartOnHome: Boolean = false,
        preservePendingLaunchTransaction: Boolean = false,
        careerInFlight: Boolean = false,
    ): NavigationResult {
        val autoFillSupports = SettingsHelper.getBooleanSetting("runQueue", "autoFillSupports", true)
        MessageLog.i(
            TAG,
            "[NAV] Starting between-run navigation. reuseLastLaunchSetup=$reuseLastLaunchSetup, autoFillSupports=$autoFillSupports, finalizeToHome=$finalizeToHome" +
                if (singleRunTrainee.isNotBlank()) ", singleRunTrainee=$singleRunTrainee" else "",
        )

        // Reset session-scoped flags for this navigation run. A launch that starts over from the title
        // screen resets everything else below, as a fresh call would, so no latch from the abandoned
        // pass (Start Career, Auto-Select, the deck checks) can skip a check on the new one.
        if (!restartingLaunch) careerResumed = false
        resumeHandoverPending = false
        if (restartingLaunch) {
            restartingLaunch = false
        } else {
            navigationStartedAtMs = System.currentTimeMillis()
            betweenRunConnectionBudget = ConnectionOutageBudget()
            betweenRunRecovery = BetweenRunRecovery(coldStartOnHome, previousCareerComplete, finalizeToHome, campaignOwnsCareer = resumeInProgressCareer || liveGameAttached)
        }
        pendingBetweenRunDialog = null
        navRepairRefused = false
        stuckScreenRebindIssued = false
        tapScreenRebindIssued = false
        titleScreenRebindIssued = false
        dialogTappedOnThisScreen = false
        postRunLabelBefore = null
        lastPostRunLabel = null
        trainingSelectionBackPressed = false
        autoFillAlreadyDone = false
        skipToggleAlreadyDone = false
        legacyAutoSelectAlreadyDone = false
        awaitingLegacyAutoSelect = false
        pendingLegacyConfirmAutoSelectDialog = false
        legacyPostAutoSelectState.reset()
        homeTabRetried = false
        traineeSelectBacks = 0
        lineageCaptureAttempted = false
        careerLaunchInitiated = false
        newCareerLaunched = false
        scenarioSelectAdvanced = false
        scenarioSelectPickedName = ""
        careerLaunchScreenSeen = false
        careerStartTapped = false
        careerLaunchAccepted = false
        lastLoadingConfirmedTransition = false
        borrowDuplicateReplacements = 0
        borrowExcludedCharacters.clear()
        lastBorrowPickEntry = null
        launchBorrowTap = null
        borrowPickerOpenedThisLaunch = false
        borrowPreTapValidationGate =
            BorrowPreTapValidationGate(
                SettingsHelper.getBooleanSetting("debug", BORROW_PRETAP_VALIDATION_SETTING, false),
            )
        borrowPostSelectionValidationGate =
            BorrowPostSelectionValidationGate(
                SettingsHelper.getBooleanSetting("debug", BORROW_POST_SELECTION_VALIDATION_SETTING, false),
            )
        borrowPostSelectionAuthority = BorrowPostSelectionAuthority.PRODUCTION_LAUNCH
        borrowPostSelectionTpRawAtStart = null
        lastBorrowPostSelectionValidationResult = null
        borrowAccessibilityScrollFaultInjector =
            BorrowAccessibilityScrollFaultInjector(
                armed =
                    borrowAccessibilityScrollFaultEnabled(
                        SettingsHelper.getStringSetting("debug", BORROW_ACCESSIBILITY_SCROLL_FAULT_SETTING),
                    ),
                log = { MessageLog.i(TAG, "[NAV] [BORROW-FAULT] $it") },
            )
        forceBorrowReplacement = false
        // Mint the launch-transaction id for THIS launch pass. It correlates a lineage read taken on
        // Legacy Select (which happens here, before the new career attaches) to the career that
        // attaches later - and, by minting fresh, can never carry the previous run's id. Any un-adopted
        // pending from a launch that never attached is discarded. The career adopts it in Game.start.
        if (shouldBeginLaunchTransaction(resumeInProgressCareer, finalizeToHome, preservePendingLaunchTransaction)) {
            LaunchTransactionGate.beginLaunch(System.currentTimeMillis())
        }
        // Explicit saved-support-formation contract for THIS launch. 0 = off (null, legacy); a
        // non-zero value is carried through even if out of range, so the deck screen fails closed on
        // it rather than silently clamping. Verification latches reset so a prior run cannot vouch.
        val rotationLaunchActive =
            SettingsHelper.getBooleanSetting("runQueue", "enableRunQueue", true) &&
                SettingsHelper.getBooleanSetting("runQueue", "enableTraineeRotation", false)
        requestedSupportDeckIndex =
            SupportDeckSelector.resolveRequestedIndex(
                rotationActive = rotationLaunchActive,
                rotationDeckIndex = SettingsHelper.getIntSetting("general", "appliedRotationSupportDeckIndex", 0),
                queueDeckIndex = SettingsHelper.getIntSetting("runQueue", "supportDeckIndex", 0),
            )
        supportDeckPreBorrowVerified = false
        supportDeckPostBorrowVerified = false
        supportDeckAutoFillSuppressedLogged = false
        deckTypeCountsAtStart = null
        deckTypeCountsAttempted = false
        deckTypeCountsFailureReason = null
        lastBuildAwareLaunchResult = null
        buildAwareLaunchBlocked = false
        // Finalization-guard context for THIS navigation: the verdict present when the
        // navigation begins is the one career this navigation may finalize - a verdict armed
        // later (a different career) can never match the captured token. Guard activity follows
        // the global Skill Spend Mode: Adaptive navigations refuse to press Finish without a
        // usable verdict, Manual navigations behave exactly as they always did.
        expectedFinalizeToken = CareerFinalizeGate.verdict?.careerToken
        finalizeGuardActive = SettingsHelper.getStringSetting("skills", "skillSpendMode").trim().lowercase() == "adaptive"
        finalizeToHomeMode = finalizeToHome
        previousCareerCompleteMode = previousCareerComplete
        // Callers pass previousCareerComplete = true iff the run being finalized or followed
        // actually completed a career; never infer it from mutable general/scenario, which already
        // holds the next rotation slot on between-run transitions or may change mid-run.
        followsFinishedCareer = previousCareerComplete
        resumeInProgressCareerMode = resumeInProgressCareer
        careerInFlightMode = careerInFlight
        // Resolve the trainee THIS launch must roster-verify. The queue launch paths (StartModule's
        // cold-start and between-run navigate() calls) pass a blank singleRunTrainee, so a queued
        // rotation-off run would otherwise arm no target and tap through Trainee Select onto the
        // game's sticky preselection - launched under the applied preset's token (the 2026-08-10
        // Taiki-under-Symboli mislabel: token run1|... proves it was a queue launch). Derive the
        // applied preset here so every launch entry point verifies identity through one choke point;
        // rotation keeps ownership via queueState.currentTrainee, and a finalize-to-home pass starts
        // no career. Pure branch logic lives in SingleRunTraineeGate for JUnit coverage.
        val rotationEnabled = SettingsHelper.getBooleanSetting("runQueue", "enableTraineeRotation", false)
        singleRunTraineeTarget =
            SingleRunTraineeGate.resolveTarget(
                finalizeToHome,
                singleRunTrainee,
                rotationEnabled,
                SettingsHelper.getStringSetting("general", "appliedPresetTrainee"),
            )
        singleRunTraineeTargetExcludes =
            SingleRunTraineeGate.resolveExcludes(
                finalizeToHome,
                singleRunTrainee,
                singleRunTraineeExcludes,
                rotationEnabled,
                SettingsHelper.getStringSetting("general", "appliedPresetTraineeExcludes"),
            )
        singleRunTraineeSelectHandled = false
        // Roster-liveness expectation state (cold-start Trainee Select hardening). The launch owes a
        // Trainee Select when rotation is on OR a single-run target is armed, and it is launching a
        // career (finalize-to-home selects no trainee). Reset per navigate() so the expectation never
        // leaks across runs or navigator instances.
        rosterSelectionPending =
            RosterLivenessPolicy.rosterSelectionPending(finalizeToHome, rotationEnabled, singleRunTraineeTarget.isNotBlank())
        launchFlowEntered = false
        rosterExpectationReprobes = 0

        // Smart Borrow must never pick a support of the ACTIVE TRAINEE's character: the game
        // refuses such a deck (red "! Trainee" pill, Start Career disabled, "Includes a
        // character identical to the Trainee."). Seeding the exclusion set with the launch's
        // trainee makes every candidate path reject her cards up front - the curated scan, the
        // preferred-name pick, the validated default pick, and the replacement search all
        // consult this set. Blank when no trainee identity is known, which leaves behavior
        // unchanged.
        //
        // queueState.currentTrainee is a ROTATION artifact: only the rotation machinery writes
        // it, so on a reuse queue it can hold a trainee from an old rotation and aim this guard
        // at the wrong character (live 2026-07-26: "El Condor Pasa" excluded during a Copano
        // Rickey launch). The applied preset is the launch identity everywhere rotation is off.
        borrowLaunchTraineeTarget =
            when {
                singleRunTrainee.isNotBlank() -> singleRunTrainee
                SettingsHelper.getBooleanSetting("runQueue", "enableTraineeRotation", false) ->
                    SettingsHelper.getStringSetting("queueState", "currentTrainee")
                else -> SettingsHelper.getStringSetting("general", "appliedPresetTrainee")
            }
        borrowEntryCharacter(borrowLaunchTraineeTarget).takeIf { it.isNotEmpty() }?.let {
            borrowExcludedCharacters.add(it)
            MessageLog.i(TAG, "[NAV] [BORROW] Active trainee \"$it\" is excluded from borrow candidates for this launch.")
        }

        // Building the Game takes Tesseract and settings work; a stopped bot needs none of it.
        if (!BotService.isRunning || StartModule.queueStopRequested) {
            return NavigationResult(
                success = false,
                lastDetectedState = LaunchScreenState.POST_RUN_RESULTS.name,
                failureReason = STOPPED_DURING_NAVIGATION,
                isRecoverable = false,
                recommendedAction = "Restart the queue when ready.",
            )
        }

        if (!ensureInitialised()) {
            return NavigationResult(
                success = false,
                lastDetectedState = "INIT",
                failureReason = "Failed to initialise image utilities for navigation. Game constructor may have thrown.",
                failedTransition = "INIT -> POST_RUN_RESULTS",
                isRecoverable = true,
                recommendedAction = "Check that a valid scenario is selected and restart the queue.",
            )
        }

        // MuMu wipes the accessibility service at career-end transitions, which the between-run
        // navigator crosses. The in-career loop self-heals every tick but this navigator does not,
        // so a kill here would silently stop every tap from landing. Rebind once before we start
        // driving the FSM; cheap when the service is alive.
        checkAccessibility()

        var currentState = LaunchScreenState.POST_RUN_RESULTS
        var consecutiveUnknowns = 0
        var stuckInStateCount = 0
        // TAP_TO_CONTINUE's own counter (it is exempt from stuckInStateCount). Resets on any other state.
        var tapToContinueCount = 0
        // Looks at the title while the game logs in after the tap (exempt from stuckInStateCount).
        var titleLoginLooks = 0
        // Secondary bail-out: total iterations since the last time we made meaningful progress
        // (i.e. reached a state we hadn't seen yet OR actually advanced to a new state). The
        // per-state `stuckInStateCount` resets whenever the detected state changes, so a screen
        // that oscillates between two misdetected states (e.g. POST_RUN_RESULTS ↔ UNKNOWN, or
        // Confirm dialog flickering on/off) would reset it every cycle and never trigger.
        // This counter only resets when we actually enter a NEW state, so oscillation still
        // fails cleanly instead of wasting MAX_DETECTION_ATTEMPTS iterations.
        var iterationsWithoutProgress = 0
        val seenStates = mutableSetOf<LaunchScreenState>()
        val progressBailThreshold = MAX_STUCK_ITERATIONS * 2
        val oscillationTracker = StateOscillationTracker()
        // One-shot recovery for exceptions crossing the FSM boundary (see the catch blocks below).
        var exceptionRecoveryUsed = false

        // The game stopped responding: restarted in place of the navigation's one relaunch, only with no career in flight.
        fun restartUnresponsiveGame(key: String): NavigationResult? {
            if (key != GAME_NOT_RESPONDING || !betweenRunRecovery.mayRestartUnresponsiveGame(careerLaunchInitiated)) return null
            betweenRunRecovery.restartingUnresponsiveGame()
            val reopen = tempGame?.reopenGame(attempt = 2) ?: return null
            if (reopen == GameReopen.NOT_DISPATCHED) return null
            MessageLog.w(TAG, "[NAV] The game stopped responding (the bot's own taps still reach the screen): ${reopenOutcomeWords(reopen)}. Starting this launch over.")
            return startLaunchOver(
                reuseLastLaunchSetup = reuseLastLaunchSetup,
                finalizeToHome = finalizeToHome,
                singleRunTrainee = singleRunTrainee,
                singleRunTraineeExcludes = singleRunTraineeExcludes,
                previousCareerComplete = previousCareerComplete,
                resumeInProgressCareer = resumeInProgressCareer,
                coldStartOnHome = coldStartOnHome,
                preservePendingLaunchTransaction = preservePendingLaunchTransaction,
                careerInFlight = careerInFlight,
            )
        }

        for (attempt in 0 until MAX_DETECTION_ATTEMPTS) {
            if (!BotService.isRunning || StartModule.queueStopRequested) {
                return NavigationResult(
                    success = false,
                    lastDetectedState = currentState.name,
                    failureReason = STOPPED_DURING_NAVIGATION,
                    isRecoverable = false,
                    recommendedAction = "Restart the queue when ready.",
                )
            }
            betweenRunConnectionBudget.beginIteration()

            // Detect current screen state. The FSM previously caught only InterruptedException, so
            // capture death (getSourceBitmap throws IllegalStateException after failed captures) or
            // a BotService stop/teardown race escaped navigate() unstructured: no NavigationResult,
            // no queueFailed event, stale queueState. Rebind once and retry; recurrence fails
            // structured. InterruptedException must keep propagating - the nav deadline thread
            // relies on it to kill a wedged queue thread.
            val detectedState =
                try {
                    // From the second consecutive unknown on, arm the deep home tier: the primary
                    // lobby anchors may be what the current screen's skin broke, and the rebinds
                    // below have already had their chance to fix a dead capture/dispatch instead.
                    detectScreenState(deepHomeProbe = consecutiveUnknowns >= 2, allowSharedRaceControls = allowSharedRaceControlsNow())
                } catch (e: InterruptedException) {
                    throw e
                } catch (e: Exception) {
                    if (!BotService.isRunning || StartModule.queueStopRequested) {
                        // A stop/teardown race makes capture and service calls throw; report the stop
                        // itself, not an infrastructure failure (stop attribution feeds the queue ledger).
                        return NavigationResult(
                            success = false,
                            lastDetectedState = currentState.name,
                            failureReason = STOPPED_DURING_NAVIGATION,
                            isRecoverable = false,
                            recommendedAction = "Restart the queue when ready.",
                        )
                    }
                    if (!exceptionRecoveryUsed) {
                        exceptionRecoveryUsed = true
                        if (StartModule.secureSettingsGrant) {
                            MessageLog.w(TAG, "[NAV] ${e.javaClass.simpleName} during screen detection: ${e.message}. Force-rebinding the accessibility service and retrying once.")
                            rebindAccessibility()
                        } else {
                            MessageLog.w(TAG, "[NAV] ${e.javaClass.simpleName} during screen detection: ${e.message}. Retrying once.")
                        }
                        // The rebind may have fixed whatever wedged the FSM, so grant fresh attempts -
                        // carrying stale stuck/progress counters into recovery would fail it early.
                        stuckInStateCount = 0
                        tapToContinueCount = 0
                        iterationsWithoutProgress = 0
                        oscillationTracker.reset()
                        consecutiveUnknowns = 0
                        waitSafe(2.0)
                        continue
                    }
                    return NavigationResult(
                        success = false,
                        lastDetectedState = currentState.name,
                        failureReason = "Screen detection threw ${e.javaClass.simpleName}: ${e.message}",
                        isRecoverable = false,
                        recommendedAction = "Check that screen capture and the accessibility service are alive, then restart the queue. All completed runs are saved.",
                        reasonKey = "CAPTURE_OR_ACCESSIBILITY",
                        screenshotPath = captureFailureScreenshot("exception_detect"),
                    )
                }
            MessageLog.i(TAG, "[NAV] Attempt $attempt: Detected state = $detectedState (previous = $currentState)")
            if (detectedState != LaunchScreenState.DIALOG_HANDLED || pendingBetweenRunDialog != BetweenRunDialog.DATA_DOWNLOAD) betweenRunRecovery.dataDownloadPromptGone()
            // After a Resume the career belongs to the campaign: only the Continue Career dialog itself is
            // still tapped here, every other screen is handed over rather than driven by launch handlers
            // (except fresh setup or Home during live mid-career recovery, which fall through to refusal).
            if (shouldHandOverResumedCareer(resumeHandoverPending, detectedState, resumeInProgressCareerMode)) {
                MessageLog.i(TAG, "[NAV] The resumed career is on $detectedState; handing it to the campaign.")
                return NavigationResult(success = true, lastDetectedState = detectedState.name, careerResumed = true)
            }

            if (detectedState != LaunchScreenState.UNKNOWN) {
                // The title stays up while the game logs in after "TAP TO START" (or downloads data):
                // a wait, not a stuck screen. Its own count below bounds it.
                val titleLoggingIn = detectedState == LaunchScreenState.TITLE_SCREEN && betweenRunRecovery.gameComingBack
                // Track if we're stuck in the same state (e.g. POST_RUN_RESULTS clicking but not advancing).
                // This is different from normal progress where POST_RUN_RESULTS may repeat across many screens.
                if (detectedState == currentState &&
                    detectedState != LaunchScreenState.ACTIVE_TRAINING_MENU &&
                    detectedState != LaunchScreenState.TAP_TO_CONTINUE &&
                    !titleLoggingIn &&
                    !isConnectionRideOut(detectedState, pendingBetweenRunDialog)
                ) {
                    stuckInStateCount = stuckCountAfter(stuckInStateCount, postRunLabelBefore, lastPostRunLabel)
                    // Dead gesture dispatch wedges a KNOWN state exactly like this: the same
                    // detection every tick while every click silently no-ops (dispatchGesture
                    // still returns true). Rebind once mid-episode - a real transition resets
                    // the counter, so this only fires when clicks demonstrably do nothing.
                    if (stuckInStateCount == STUCK_STATE_REBIND_AT) {
                        if (StartModule.secureSettingsGrant) {
                            MessageLog.w(TAG, "[NAV] $detectedState repeated $STUCK_STATE_REBIND_AT times with no effect from clicks; force-rebinding the accessibility service.")
                            stuckScreenRebindIssued = rebindAccessibility()
                        } else {
                            tapsStoppedWithoutGrant(detectedState)?.let { return it }
                        }
                    }
                    if (stuckInStateCount >= MAX_STUCK_ITERATIONS) {
                        val dialogButtonsMissing = isDialogStateMissingButtons(detectedState, dialogTappedOnThisScreen)
                        val stuckKey = probedStuckKey(navigatorStuckKey(navRepairRefused, stuckScreenRebindIssued, dialogButtonsMissing))
                        restartUnresponsiveGame(stuckKey)?.let { return it }
                        val screenshotPath = captureFailureScreenshot("stuck_in_${detectedState.name}")
                        return NavigationResult(
                            success = false,
                            lastDetectedState = detectedState.name,
                            failureReason = "Stuck in $detectedState for $MAX_STUCK_ITERATIONS iterations without advancing. The click is not producing a screen transition.",
                            failedTransition = "${detectedState.name} -> next screen",
                            isRecoverable = true,
                            recommendedAction = "Manually advance past the current screen and restart the queue.",
                            reasonKey = stuckKey,
                            screenshotPath = screenshotPath,
                        )
                    }
                } else {
                    stuckInStateCount = 0
                    dialogTappedOnThisScreen = false
                    postRunLabelBefore = null
                    lastPostRunLabel = null
                }
                val oscillationExempt =
                    detectedState == LaunchScreenState.ACTIVE_TRAINING_MENU ||
                        (detectedState == LaunchScreenState.HOME_SCREEN && finalizeToHomeMode) ||
                        detectedState == LaunchScreenState.TAP_TO_CONTINUE ||
                        detectedState == LaunchScreenState.GAME_LOADING ||
                        titleLoggingIn ||
                        isConnectionRideOut(detectedState, pendingBetweenRunDialog)
                val oscillationSubKey =
                    if (detectedState == LaunchScreenState.DIALOG_HANDLED) pendingBetweenRunDialog?.name else null
                if (oscillationTracker.record(detectedState, exempt = oscillationExempt, subKey = oscillationSubKey)) {
                    val stateA = oscillationTracker.stateA ?: detectedState
                    val stateB = oscillationTracker.stateB ?: detectedState
                    val transitions = oscillationTracker.transitions
                    val oscillationKey = navigatorStuckKey(navRepairRefused, rebindIssuedOnThisScreen = false)
                    MessageLog.e(
                        TAG,
                        "[NAV] Alternating loop detected between $stateA and $stateB ($transitions transitions without progress); stopping navigation.",
                    )
                    val screenshotPath = captureFailureScreenshot("oscillation_${stateA.name}_${stateB.name}")
                    return NavigationResult(
                        success = false,
                        lastDetectedState = detectedState.name,
                        failureReason = "Alternating loop between $stateA and $stateB for $transitions transitions without advancing.",
                        failedTransition = "${stateA.name} <-> ${stateB.name}",
                        isRecoverable = true,
                        recommendedAction = "Manually advance past the looping screen and restart the queue.",
                        reasonKey = oscillationKey,
                        screenshotPath = screenshotPath,
                    )
                }
                // TAP_TO_CONTINUE legitimately repeats across many cutscene frames under one state
                // label, so it is exempt from stuckInStateCount above. Track it on its own higher cap
                // so a genuinely wedged screen still fails, with a force-rebind partway (a no-op body
                // tap is the dead-gesture-dispatch signature).
                if (detectedState == LaunchScreenState.TAP_TO_CONTINUE) {
                    tapToContinueCount++
                    if (tapToContinueCount == TAP_TO_CONTINUE_REBIND_AT) {
                        if (StartModule.secureSettingsGrant) {
                            MessageLog.w(TAG, "[NAV] TAP_TO_CONTINUE not advancing after $TAP_TO_CONTINUE_REBIND_AT taps; force-rebinding accessibility service.")
                            tapScreenRebindIssued = rebindAccessibility()
                        } else {
                            tapsStoppedWithoutGrant(detectedState)?.let { return it }
                        }
                    }
                    if (tapToContinueCount >= MAX_TAP_TO_CONTINUE_ITERATIONS) {
                        val stuckKey = probedStuckKey(navigatorStuckKey(navRepairRefused, tapScreenRebindIssued))
                        restartUnresponsiveGame(stuckKey)?.let { return it }
                        val screenshotPath = captureFailureScreenshot("stuck_in_TAP_TO_CONTINUE")
                        return NavigationResult(
                            success = false,
                            lastDetectedState = detectedState.name,
                            failureReason = "Stuck on a tap-to-continue screen for $MAX_TAP_TO_CONTINUE_ITERATIONS taps without advancing.",
                            failedTransition = "TAP_TO_CONTINUE -> next screen",
                            isRecoverable = true,
                            recommendedAction = "Manually advance past the current screen and restart the queue.",
                            reasonKey = stuckKey,
                            screenshotPath = screenshotPath,
                        )
                    }
                } else {
                    tapToContinueCount = 0
                }
                if (titleLoggingIn) {
                    titleLoginLooks++
                    if (titleLoginLooks == TITLE_LOGIN_REBIND_AT) {
                        if (StartModule.secureSettingsGrant) {
                            MessageLog.w(TAG, "[NAV] The title screen is still up after $TITLE_LOGIN_REBIND_AT looks; force-rebinding the accessibility service in case its taps stopped landing.")
                            titleScreenRebindIssued = rebindAccessibility()
                        } else {
                            tapsStoppedWithoutGrant(detectedState)?.let { return it }
                        }
                    }
                    if (titleLoginLooks >= BetweenRunRecovery.COMING_BACK_UNKNOWN_LIMIT) {
                        val stuckKey = probedStuckKey(navigatorStuckKey(navRepairRefused, titleScreenRebindIssued))
                        restartUnresponsiveGame(stuckKey)?.let { return it }
                        val screenshotPath = captureFailureScreenshot("stuck_on_TITLE_SCREEN")
                        return NavigationResult(
                            success = false,
                            lastDetectedState = detectedState.name,
                            failureReason = "The title screen stayed up for $titleLoginLooks looks after the tap.",
                            failedTransition = "TITLE_SCREEN -> next screen",
                            isRecoverable = true,
                            recommendedAction = "Open the game and check it, then restart the queue.",
                            reasonKey = stuckKey,
                            screenshotPath = screenshotPath,
                        )
                    }
                } else {
                    titleLoginLooks = 0
                }
                // Progress counter: resets only when we enter a state we haven't seen this
                // navigation session yet. Just oscillating between known states does NOT reset.
                if (seenStates.add(detectedState)) {
                    iterationsWithoutProgress = 0
                    ProgressTracker.noteProgress(ProgressEvent.NAV_NEW_STATE)
                } else if (detectedState != LaunchScreenState.ACTIVE_TRAINING_MENU &&
                    detectedState != LaunchScreenState.TAP_TO_CONTINUE &&
                    !titleLoggingIn &&
                    !isConnectionRideOut(detectedState, pendingBetweenRunDialog)
                ) {
                    iterationsWithoutProgress++
                    if (iterationsWithoutProgress >= progressBailThreshold) {
                        val screenshotPath = captureFailureScreenshot("no_progress_${detectedState.name}")
                        return NavigationResult(
                            success = false,
                            lastDetectedState = detectedState.name,
                            failureReason = "Navigation made no forward progress for $progressBailThreshold iterations (oscillating between ${seenStates.joinToString()}). Bailing before MAX_DETECTION_ATTEMPTS timeout.",
                            failedTransition = "${currentState.name} -> ${detectedState.name}",
                            isRecoverable = true,
                            recommendedAction = "Manually navigate past the current screen loop and restart the queue.",
                            reasonKey = navigatorStuckKey(navRepairRefused, rebindIssuedOnThisScreen = false),
                            screenshotPath = screenshotPath,
                        )
                    }
                }
                if (detectedState != currentState) ProgressTracker.noteProgress(ProgressEvent.SCREEN_CHANGE)
                currentState = detectedState
                consecutiveUnknowns = 0
                // Once Home is seen we are past any post-career-results screens and into the
                // career-creation flow; this arms the roster-liveness expectation (handlePostRunResults)
                // without ever suppressing the legitimate between-run results Next that precedes Home.
                if (detectedState == LaunchScreenState.HOME_SCREEN) {
                    launchFlowEntered = true
                }
                betweenRunRecovery.onScreen(detectedState)
                betweenRunRecovery.dataDownloadDone(detectedState, SystemClock.elapsedRealtime())?.let {
                    MessageLog.i(TAG, "[NAV] The game data download finished after ${it / 1000}s.")
                }
                // Latch once the launch has provably passed Start Career: PRE_RUN_CONFIRMATION and the
                // in-career states only occur after the Start Career click, and the "Umamusume Details"
                // card shown right after them must NOT be tested for Trainee Select. BUT a launch that
                // still owes a Trainee Select verification cannot have passed Start Career - the landed
                // Legacy/Deck/Pre-Run identity backstops make that impossible - so a CINEMATIC_INTRO or
                // TAP_TO_CONTINUE seen while rosterSelectionPending is a pre-career scenario/event intro
                // Skip button (a false positive) that would otherwise disable the roster + scenario
                // detectors for the rest of the launch (the 2026-08-10 cold-start liveness failure).
                // Gate the latch on the roster obligation being settled.
                val previousCareerScreensAhead = (previousCareerCompleteMode || finalizeToHomeMode) && !launchFlowEntered
                val updatedLatch =
                    applyLaunchStateLatch(
                        detectedState = detectedState,
                        rosterSelectionPending = rosterSelectionPending,
                        finalizeToHomeMode = finalizeToHomeMode,
                        launchFlowEntered = launchFlowEntered,
                        current =
                            LaunchLatchUpdate(
                                careerLaunchInitiated = careerLaunchInitiated,
                                newCareerLaunched = newCareerLaunched,
                                careerLaunchScreenSeen = careerLaunchScreenSeen,
                                careerStartTapped = careerStartTapped,
                                careerLaunchAccepted = careerLaunchAccepted,
                            ),
                        previousCareerScreensAhead = previousCareerScreensAhead,
                        loadingConfirmsTransition = lastLoadingConfirmedTransition,
                    )
                careerLaunchInitiated = updatedLatch.careerLaunchInitiated
                newCareerLaunched = updatedLatch.newCareerLaunched
                careerLaunchScreenSeen = updatedLatch.careerLaunchScreenSeen
                careerStartTapped = updatedLatch.careerStartTapped
                careerLaunchAccepted = updatedLatch.careerLaunchAccepted
            } else {
                if (betweenRunRecovery.downloadingData(SystemClock.elapsedRealtime())) {
                    waitOutDataDownload()
                    continue
                }
                consecutiveUnknowns++
                val unknownLimit = betweenRunRecovery.unknownScreenLimit(MAX_CONSECUTIVE_UNKNOWNS)
                if (consecutiveUnknowns >= unknownLimit) {
                    when (betweenRunRecovery.onUnknownScreenLimit(careerLaunchInitiated)) {
                        UnknownScreenLimitStep.RELAUNCH -> {
                            MessageLog.w(TAG, "[NAV] No screen recognised after $unknownLimit attempts, with no career in progress. Relaunching the game once and starting this launch over.")
                            if (tempGame?.restartGame() == true) {
                                return startLaunchOver(
                                    reuseLastLaunchSetup = reuseLastLaunchSetup,
                                    finalizeToHome = finalizeToHome,
                                    singleRunTrainee = singleRunTrainee,
                                    singleRunTraineeExcludes = singleRunTraineeExcludes,
                                    previousCareerComplete = previousCareerComplete,
                                    resumeInProgressCareer = resumeInProgressCareer,
                                    coldStartOnHome = coldStartOnHome,
                                    preservePendingLaunchTransaction = preservePendingLaunchTransaction,
                                    careerInFlight = careerInFlight,
                                )
                            }
                            return gameUnrecoverable(currentState, "The game could not be relaunched after $unknownLimit unrecognised screens.")
                        }
                        UnknownScreenLimitStep.GAME_UNRECOVERABLE ->
                            return gameUnrecoverable(currentState, "No screen recognised after $unknownLimit attempts, even after relaunching the game.")
                        UnknownScreenLimitStep.STOP -> Unit
                    }
                    val screenshotPath = captureFailureScreenshot("unknown_state")
                    return NavigationResult(
                        success = false,
                        lastDetectedState = LaunchScreenState.UNKNOWN.name,
                        failureReason = "Could not identify the current screen after $unknownLimit consecutive attempts. No known buttons or UI elements matched.",
                        failedTransition = "${currentState.name} -> UNKNOWN",
                        isRecoverable = true,
                        recommendedAction = "Manually navigate to the in-career training screen and restart the queue.",
                        reasonKey = navigatorStuckKey(navRepairRefused, rebindIssuedOnThisScreen = false),
                        screenshotPath = screenshotPath,
                    )
                }
                // Wait and retry detection - do NOT tap blindly.
                MessageLog.w(TAG, "[NAV] Unknown screen state ($consecutiveUnknowns/$unknownLimit). Waiting before retry...")
                // A dead accessibility service also leaves the bot on an unrecognised screen. The first
                // unknown does the cheap string check (catches the grant being wiped); from the second
                // on, MuMu's "enabled-but-dispatch-dead" mode, which the string check can't see, is
                // possible. The bot taps nothing on an unknown screen, so the screen holding still is no
                // sign of it: the own-input probe decides, each tick, and only a tap that did not arrive
                // gets the hard off->on rebind. Not while the game loads its way back through its title:
                // no tap is waiting to land then, and its splash screens are unknown by design.
                if (!StartModule.secureSettingsGrant && consecutiveUnknowns >= 2 && !betweenRunRecovery.gameComingBack) {
                    // Without the grant: one probe per unknown episode, not a rebind every tick.
                    if (consecutiveUnknowns == 2) tapsStoppedWithoutGrant(detectedState)?.let { return it }
                    checkAccessibility()
                } else if (consecutiveUnknowns >= 2 && !betweenRunRecovery.gameComingBack) {
                    if (unknownScreenNeedsRebind(ownInputProbe())) rebindAccessibility() else checkAccessibility()
                } else {
                    checkAccessibility()
                }
                // The check and the tap capture and tap outside detection's guard: anything but an interrupt is
                // left to the loop head (a stop) or the next guarded detection (a dead capture or service).
                try {
                    if (consecutiveUnknowns >= 2 &&
                        !betweenRunRecovery.gameComingBack &&
                        unknownScreenTapsHomeTab(homeTabRetried, { ButtonMenuBarHomeUnselected.check(iu, region = Region.bottomHalf) }, { ownInputProbe() })
                    ) {
                        homeTabRetried = true
                        if (ButtonMenuBarHomeUnselected.click(iu, region = Region.bottomHalf)) {
                            MessageLog.i(TAG, "[NAV] Unknown screen with the Home tab unselected; tapped the Home tab once.")
                        } else {
                            MessageLog.w(TAG, "[NAV] Unknown screen: the Home tab was gone at the tap; the one Home-tab retry is used.")
                        }
                    }
                } catch (e: InterruptedException) {
                    throw e
                } catch (e: Exception) {
                    MessageLog.w(TAG, "[NAV] ${e.javaClass.simpleName} at the unknown screen's Home-tab tap: ${e.message}. Leaving it to the next detection.")
                }
                waitSafe(2.0)
                continue
            }

            // Handle the detected state. Same exception boundary as detection above: handlers
            // drive taps and captures, so they share the same throwers.
            val transitionResult =
                try {
                    handleState(currentState, reuseLastLaunchSetup, autoFillSupports)
                } catch (e: InterruptedException) {
                    throw e
                } catch (e: Exception) {
                    if (!BotService.isRunning || StartModule.queueStopRequested) {
                        // Same stop/teardown mislabel guard as the detection catch above.
                        return NavigationResult(
                            success = false,
                            lastDetectedState = currentState.name,
                            failureReason = STOPPED_DURING_NAVIGATION,
                            isRecoverable = false,
                            recommendedAction = "Restart the queue when ready.",
                        )
                    }
                    if (!exceptionRecoveryUsed) {
                        exceptionRecoveryUsed = true
                        if (StartModule.secureSettingsGrant) {
                            MessageLog.w(TAG, "[NAV] ${e.javaClass.simpleName} while handling $currentState: ${e.message}. Force-rebinding the accessibility service and retrying once.")
                            rebindAccessibility()
                        } else {
                            MessageLog.w(TAG, "[NAV] ${e.javaClass.simpleName} while handling $currentState: ${e.message}. Retrying once.")
                        }
                        // Fresh attempts post-rebind, mirroring the detection catch.
                        stuckInStateCount = 0
                        tapToContinueCount = 0
                        iterationsWithoutProgress = 0
                        oscillationTracker.reset()
                        consecutiveUnknowns = 0
                        waitSafe(2.0)
                        continue
                    }
                    return NavigationResult(
                        success = false,
                        lastDetectedState = currentState.name,
                        failureReason = "Handling $currentState threw ${e.javaClass.simpleName}: ${e.message}",
                        failedTransition = "${currentState.name} -> next screen",
                        isRecoverable = false,
                        recommendedAction = "Check that screen capture and the accessibility service are alive, then restart the queue. All completed runs are saved.",
                        reasonKey = "CAPTURE_OR_ACCESSIBILITY",
                        screenshotPath = captureFailureScreenshot("exception_handle"),
                    )
                }
            // A recognised screen with no connection error ends the outage; the reconnect's loading
            // screen and unknown frames leave it running.
            if (currentState != LaunchScreenState.GAME_LOADING) betweenRunConnectionBudget.endIterationNormally()

            when (transitionResult) {
                is TransitionResult.Success -> {
                    return buildTransitionSuccessResult(currentState.name)
                }
                is TransitionResult.Continue -> {
                    waitSafe(1.5)
                }
                is TransitionResult.StartLaunchOver -> {
                    return startLaunchOver(
                        reuseLastLaunchSetup = reuseLastLaunchSetup,
                        finalizeToHome = finalizeToHome,
                        singleRunTrainee = singleRunTrainee,
                        singleRunTraineeExcludes = singleRunTraineeExcludes,
                        previousCareerComplete = previousCareerComplete,
                        resumeInProgressCareer = resumeInProgressCareer,
                        coldStartOnHome = coldStartOnHome,
                        preservePendingLaunchTransaction = preservePendingLaunchTransaction,
                        careerInFlight = careerInFlight,
                    )
                }
                is TransitionResult.Failed -> {
                    val screenshotPath = captureFailureScreenshot("failed_${currentState.name}")
                    return NavigationResult(
                        success = false,
                        lastDetectedState = currentState.name,
                        failureReason = transitionResult.reason,
                        failedTransition = transitionResult.transition,
                        isRecoverable = transitionResult.isRecoverable,
                        recommendedAction = transitionResult.recommendedAction,
                        screenshotPath = screenshotPath,
                        careerResumed = careerResumed,
                        reasonKey = transitionResult.reasonKey,
                        reasonTrainee = transitionResult.reasonTrainee,
                        reasonOutfit = transitionResult.reasonOutfit,
                        reasonRotation = transitionResult.reasonRotation,
                    )
                }
            }
        }

        val screenshotPath = captureFailureScreenshot("timeout")
        return NavigationResult(
            success = false,
            lastDetectedState = currentState.name,
            failureReason = "Navigation timed out after $MAX_DETECTION_ATTEMPTS attempts without reaching the training menu.",
            isRecoverable = true,
            recommendedAction = "Manually navigate to the in-career training screen and restart the queue.",
            careerResumed = careerResumed,
            reasonKey = navigatorStuckKey(navRepairRefused, rebindIssuedOnThisScreen = false),
            screenshotPath = screenshotPath,
        )
    }

    /**
     * Starts this launch over after the game went back to its title screen (Title Screen or a
     * relaunch): a fresh [navigate] with the same arguments that keeps this navigation's deadline,
     * outage budget and [betweenRunRecovery]. Each of those is spent once, so this nests at most twice.
     */
    private fun startLaunchOver(
        reuseLastLaunchSetup: Boolean,
        finalizeToHome: Boolean,
        singleRunTrainee: String,
        singleRunTraineeExcludes: String,
        previousCareerComplete: Boolean,
        resumeInProgressCareer: Boolean,
        coldStartOnHome: Boolean,
        preservePendingLaunchTransaction: Boolean,
        careerInFlight: Boolean,
    ): NavigationResult {
        restartingLaunch = true
        return navigate(
            reuseLastLaunchSetup = reuseLastLaunchSetup,
            finalizeToHome = finalizeToHome,
            singleRunTrainee = singleRunTrainee,
            singleRunTraineeExcludes = singleRunTraineeExcludes,
            previousCareerComplete = previousCareerComplete,
            resumeInProgressCareer = resumeInProgressCareer,
            coldStartOnHome = coldStartOnHome,
            preservePendingLaunchTransaction = preservePendingOnLaunchRestart(preservePendingLaunchTransaction, careerLaunchAccepted),
            careerInFlight = careerInFlight,
        )
    }

    /** Taps that still reach the screen mean the game stopped responding, not that the bot's input died. */
    private fun probedStuckKey(key: String): String = stuckKeyAfterProbe(key, StartModule.secureSettingsGrant) { ownInputProbe() }

    private fun ownInputProbe(): OwnInputProbeResult = tempGame?.ownInputReachesScreen() ?: OwnInputProbeResult.INCONCLUSIVE

    /** Without the grant no rebind is tried: the stuck episode's one probe ends the navigation only when Android dropped the bot's taps. */
    private fun tapsStoppedWithoutGrant(state: LaunchScreenState): NavigationResult? {
        if (rebindStep(StartModule.secureSettingsGrant) { ownInputProbe() } != RebindStep.HALT) return null
        return NavigationResult(
            success = false,
            lastDetectedState = state.name,
            failureReason = "Android stopped delivering the bot's taps on $state.",
            isRecoverable = true,
            recommendedAction = "Turn UMA Auto+ off and on again in Settings > Accessibility, then press Start.",
            reasonKey = A11Y_TAPS_STOPPED,
            screenshotPath = captureFailureScreenshot("taps_stopped_${state.name}"),
        )
    }

    /** The stop after the one relaunch did not bring back a screen the navigator knows. */
    private fun gameUnrecoverable(lastState: LaunchScreenState, reason: String): NavigationResult =
        NavigationResult(
            success = false,
            lastDetectedState = lastState.name,
            failureReason = reason,
            failedTransition = "${lastState.name} -> UNKNOWN",
            isRecoverable = false,
            recommendedAction = "Open the game and check it, then restart the queue.",
            reasonKey = "GAME_UNRECOVERABLE",
            screenshotPath = captureFailureScreenshot("game_unrecoverable"),
        )

    // ////////////////////////////////////////////////////////////////////////////
    // Screen Detection
    // ////////////////////////////////////////////////////////////////////////////

    /**
     * Detects the current screen state by checking for known UI elements via template matching.
     *
     * States are checked in priority order - the first match wins. Every detection here
     * uses real template matching against existing button/component assets.
     *
     * @param deepHomeProbe Also run the looser end-of-chain home-lobby detectors (CAREER text-crop
     *   template, then OCR at the button's fixed position) when nothing else matched. Event skins
     *   restyle the lobby chrome that the primary home anchors match on (the 2026-07-14 anniversary
     *   reskins the home screen outright), so the one-shot home probes (cold start, daily-reset
     *   re-entry, post-restart recovery) and an FSM loop that is already failing detection enable
     *   this; normal navigation stays byte-identical.
     */
    private fun detectScreenState(
        deepHomeProbe: Boolean = false,
        allowSharedRaceControls: Boolean = false,
    ): LaunchScreenState {
        lastLoadingConfirmedTransition = false
        val bitmap = iu.getSourceBitmap()

        // Detection order is performance-sensitive: each check on a non-matching screen still
        // costs one OpenCV TM_CCOEFF_NORMED scan. We frontload the goal state, then the most
        // common transition states (which dominate iteration count during between-run nav),
        // then the discriminating-but-unique buttons that could otherwise hide a generic
        // POST_RUN_RESULTS Next/Ok/Confirm/Close match underneath them.
        //
        // Hard ordering constraints:
        //   - ACTIVE_TRAINING_MENU first: it's the success/exit state.
        //   - LEGACY_SELECT_SCREEN must precede POST_RUN_RESULTS Next: Legacy Select shows a
        //     greyed Next that template-matches but is non-clickable; misclassifying as
        //     POST_RUN_RESULTS would trap the navigator in a stuck-iteration loop.
        //   - HOME_SCREEN (CareerHome) must precede POST_RUN_RESULTS: the home screen has no
        //     Next/Ok/Confirm/Close but other screens with those buttons should not be
        //     misclassified as HOME by the weaker MenuBarHomeSelected fallback at the bottom.

        // GOAL STATE: Active training menu - Training or Rest button visible.
        //
        // On a mandatory RACE DAY the in-career main screen collapses to Skills + Race! with a
        // "Race Day" ribbon and NO Training/Rest button, so those two checks miss it. When the
        // navigator resumes a career interrupted on a race day (a mid-career client kick lands here),
        // that screen must still count as reaching the career - the IconRaceDayRibbon is the same
        // signal Campaign.checkMandatoryRacePrepScreen uses, and handing off lets the campaign race
        // it. The ribbon appears only in-career, never on a between-run/launch screen, so treating
        // it as the success/exit state cannot misfire on the launch path.
        //
        // ButtonRace / ButtonRaceExclamation catch the race lineup (entrant roster + green "Race!"),
        // ButtonChangeRunningStyle / ButtonViewResults catch the race paddock (both unlocked and
        // skip-locked), ButtonTryAgain catches an already-open post-race Try Again dialog, and the
        // Unity Cup showdown controls catch showdown race day / opponent selection / Watch-only
        // matchups after a crash, restart, or queue retry so startup navigation hands off directly
        // to the campaign instead of failing UNKNOWN. All appear only in-career.
        if (isActiveCareerScreenControl(
                allowSharedRaceControls = allowSharedRaceControls,
                careerOnlyControl = {
                    ButtonTraining.check(iu, sourceBitmap = bitmap) ||
                        ButtonRest.check(iu, sourceBitmap = bitmap) ||
                        IconRaceDayRibbon.check(iu, sourceBitmap = bitmap) ||
                        ButtonRace.check(iu, sourceBitmap = bitmap) ||
                        ButtonChangeRunningStyle.check(iu, sourceBitmap = bitmap) ||
                        ButtonTryAgain.check(iu, sourceBitmap = bitmap) ||
                        isUnityCupShowdownCareerScreen(
                            unityCupRace = { ButtonUnityCupRace.check(iu, sourceBitmap = bitmap) },
                            unityCupFinal = { ButtonUnityCupRaceFinal.check(iu, sourceBitmap = bitmap) },
                            seeAllResults = { ButtonUnityCupSeeAllRaceResults.check(iu, sourceBitmap = bitmap) },
                            watchMainRace = { ButtonUnityCupWatchMainRace.check(iu, sourceBitmap = bitmap) },
                            selectOpponent = { ButtonSelectOpponent.check(iu, sourceBitmap = bitmap) },
                            opponentLaurel = { LabelUnityCupOpponentSelectionLaurel.check(iu, sourceBitmap = bitmap) },
                        )
                },
                sharedRaceControl = {
                    ButtonRaceExclamation.check(iu, sourceBitmap = bitmap) ||
                        ButtonViewResults.check(iu, sourceBitmap = bitmap)
                },
            )
        ) {
            return LaunchScreenState.ACTIVE_TRAINING_MENU
        }

        // Career Complete dialog - "To Home" button is uniquely present on this screen.
        // Common immediately after a career run completes.
        if (ButtonToHome.check(iu, sourceBitmap = bitmap)) {
            return LaunchScreenState.CAREER_COMPLETE_DIALOG
        }

        // Career-end SPARKS screen - the Reroll Sparks button is unique to it. Must precede the
        // generic POST_RUN_RESULTS match: this screen also shows a green Confirm, and the reroll
        // decision has to happen before anything clicks it.
        if (ButtonRerollSparks.check(iu, sourceBitmap = bitmap)) {
            return LaunchScreenState.SPARKS_SCREEN
        }

        // Home screen - CAREER button visible (the strongest home-screen signal).
        // We do NOT use ButtonMenuBarHomeSelected alone because that menu bar appears on
        // many intermediate screens (Scenario Select, Trainee Select, etc.) that are reached
        // from the home screen but still have the bottom nav visible.
        // Never treat a dimmed Career button behind a modal dialog (Date Changed, Notices after
        // daily reset), Uma Outing/login overlay, or Title Screen as a usable Home screen: fall
        // through so the dialog, title screen, or outing handler runs first.
        if (ButtonCareerHome.check(iu, sourceBitmap = bitmap) &&
            isUsableHomeScreen(
                careerButtonMatched = true,
                dialogBannerUp = hasDialogBannerForHomeGuard(bitmap),
                titleScreenShown = isTitleScreen(bitmap),
                umaOutingBannerShown = LabelUmaOutingBanner.check(iu, sourceBitmap = bitmap),
            )
        ) {
            return LaunchScreenState.HOME_SCREEN
        }

        // Trainee Select roster (rotation switch or a single run with an applied-preset trainee).
        // MUST precede the generic POST_RUN_RESULTS Next check below: this screen's green "Next"
        // template-matches but advancing it without first selecting + verifying the trainee would
        // start the WRONG career. Gated on rotation being enabled OR a single-run expectation being
        // set, so a launch with neither pays zero OCR cost and stays byte-for-byte unchanged.
        // Also gated on NOT having passed Start Career yet: the roster only appears pre-deck, so once
        // the launch has advanced past Start Career this fragile header-OCR check is skipped entirely,
        // which is what stops the in-career "Umamusume Details" card from being misread as the roster.
        if ((SettingsHelper.getBooleanSetting("runQueue", "enableTraineeRotation", false) || singleRunTraineeTarget.isNotBlank()) &&
            !careerLaunchInitiated &&
            isTraineeSelectScreen(bitmap)
        ) {
            return LaunchScreenState.TRAINEE_SELECT_SCREEN
        }

        // Legacy Select screen - Auto-Select button (green pill, optionally under a pink
        // Racing Carnival Underway banner). Checked BEFORE the generic POST_RUN_RESULTS Next
        // check because Next on Legacy Select is greyed out / non-clickable until Auto-Select
        // populates both legacy slots; clicking Next there is a no-op and would trap the
        // navigator in a 15-iteration stuck loop. The title banner is a second signal because the
        // July 2026 patch restyled Auto-Select below the match threshold: a lone Auto-Select miss
        // used to fall through here to the greyed Next and either wedge (stuck loop) or, when the
        // patch's pre-filled selection enables Next, silently skip legacy selection entirely.
        if (ButtonAutoSelect.check(iu, sourceBitmap = bitmap) || LabelLegacySelectTitle.check(iu, sourceBitmap = bitmap)) {
            return LaunchScreenState.LEGACY_SELECT_SCREEN
        }

        // Career-end "Learn" (skill purchase) screen. MUST be checked before the generic
        // POST_RUN_RESULTS chain and before CAREER_SUMMARY: this screen carries a Confirm
        // button (matching the POST_RUN_RESULTS chain, whose handler closes the skill list)
        // and the Complete Career button can also match here (CAREER_SUMMARY, whose handler
        // would end the career with the skill points unspent). Misordering it once completed a
        // career with ~1150 SP unspent.
        val skillLabelConfidence = 0.60
        if (ButtonSkillListFullStats.check(iu, sourceBitmap = bitmap)) {
            if (!DialogUtils.check(iu, sourceBitmap = bitmap)) {
                if (ButtonLog.check(iu, sourceBitmap = bitmap)) {
                    return LaunchScreenState.MID_CAREER_SKILL_SCREEN
                } else if (
                    LabelSkillListScreenSkillPoints.check(iu, sourceBitmap = bitmap, confidence = skillLabelConfidence) ||
                        LabelSkillListScreenSkillPointsV2.check(iu, sourceBitmap = bitmap, confidence = skillLabelConfidence)
                ) {
                    return LaunchScreenState.CAREER_END_SKILL_SCREEN
                }
            }
        }

        // Scenario Select carousel - its header banner is unique to this screen. MUST precede the
        // generic POST_RUN_RESULTS Next check: the screen shows a green Next that would otherwise
        // blind-confirm whatever scenario the game last played, which is exactly wrong for a
        // cross-scenario rotation that needs the carousel paged to the target scenario first.
        // Gated on the launch not having advanced past Start Career (mirrors TRAINEE_SELECT_SCREEN):
        // the header only exists pre-deck, so in-career screens never pay this scan.
        if (!careerLaunchInitiated && LabelScenarioSelectHeader.check(iu, sourceBitmap = bitmap)) {
            return LaunchScreenState.SCENARIO_SELECT
        }

        // "Veteran Umamusume Max" popup: the veteran roster is full (e.g. 260/260) and the game blocks
        // starting a career until one is transferred/released. MUST precede POST_RUN_RESULTS - the popup
        // carries a Close that the generic handler would tap, bouncing back to Scenario Select forever.
        if (LabelVeteranUmamusumeMax.check(iu, sourceBitmap = bitmap)) {
            return LaunchScreenState.VETERAN_UMAMUSUME_MAX
        }

        // Recover TP quantity popup - Max exists only on quantity popups, and the TP restore's is
        // the only quantity popup in the between-run flow. MUST precede the generic
        // POST_RUN_RESULTS check: the popup's green OK matched it on 2026-07-11 and the generic
        // handler clicked OK at quantity 0 for 15 straight iterations while the queue died.
        if (ButtonMax.check(iu, sourceBitmap = bitmap) && ButtonOk.check(iu, sourceBitmap = bitmap)) {
            return LaunchScreenState.RECOVER_TP_QUANTITY
        }

        // Post-spend Spark Selection screens. These MUST precede the generic POST_RUN_RESULTS
        // chain below: all four carry a green Next or Confirm that the generic handler would
        // click blind, and that is exactly how ten live reroll spends had their keep-original-
        // vs-rerolled choice resolved by button position instead of a comparison (zero
        // "rerolled" corpus records existed despite ten spends). The pager's Confirm and the
        // Confirmation dialog's Confirm are irreversible ("You won't be able to change Sparks
        // later."), so the generic handler must never own these screens.
        //
        // Cost control: the structural probes are raw pixel samples (no OpenCV scan), gated on
        // the capture being the supported 1080x1920 game surface; OCR runs only after a
        // structural match. The spend dialog check is template-based but gated on this
        // career's transaction holding an approved, unconfirmed spend, so every other
        // navigation pays nothing for it.
        val sparkTransaction = SparkRerollGate.transaction
        if (sparkTransaction?.state == SparkTxState.SPEND_APPROVED && ButtonRerollSparksConfirm.check(iu, sourceBitmap = bitmap)) {
            return LaunchScreenState.CONFIRM_REROLL_DIALOG
        }
        if (bitmap.width >= 1080 && bitmap.height >= 1840) {
            val sparkSampler = SparkPixelSampler { x, y -> bitmap.getPixel(x, y) }
            val sparkDrivable = sparkSelectionDrivable(sparkTransaction, System.currentTimeMillis())
            if (sparkConfirmationStructurePresent(sparkSampler, bitmap.width, bitmap.height)) {
                if (finalizeToHomeMode && !followsFinishedCareer) {
                    return LaunchScreenState.SPARK_SELECTION_CONFIRMATION
                }
                // Three live pill variants share this dialog chrome: "Original Sparks" and
                // "Rerolled Sparks" belong to the post-reroll selection, while a plain "Sparks"
                // pill is the ORDINARY keep confirmation every no-reroll career ends on. The
                // transaction is the stronger signal where it exists - a career that never
                // confirmed a 30 TP spend cannot be looking at a selection dialog - and the pill
                // decides when it does not.
                val pill = SparkTextNorm.confirmationPill(readSparkOcrRegion(bitmap, SPARK_CONFIRMATION_SET_NAME_OCR_REGION, ScreenBand.DIALOG, "spark_conf_pill"))
                val noSpendOnThisCareer = sparkTransaction != null && !sparkTransaction.spendEverConfirmed
                if (noSpendOnThisCareer || pill == SparkConfirmationPill.PLAIN) {
                    // Ordinary keep confirmation. Its handler cross-checks the pill against the
                    // transaction and blocks on a contradiction (a plain pill after a confirmed
                    // spend, or a side-named pill on a career that never spent).
                    return LaunchScreenState.SPARKS_KEEP_CONFIRMATION
                }
                if (sparkDrivable) {
                    return LaunchScreenState.SPARK_SELECTION_CONFIRMATION
                }
                // No live transaction (process restart mid-selection, or a hand-played reroll).
                // Only a header that PROVABLY names the Original set may fall through to the
                // generic keep-original flow, which cannot lose the career's own set. A
                // "Rerolled Sparks" header - or an UNREADABLE one, which could itself be
                // Rerolled - claims the state so the handler blocks: the generic Confirm must
                // never commit a rerolled set the bot never chose.
                if (pill != SparkConfirmationPill.ORIGINAL) {
                    return LaunchScreenState.SPARK_SELECTION_CONFIRMATION
                }
            }
            if (sparkIntroStructurePresent(sparkSampler, bitmap.width, bitmap.height)) {
                if (sparkDrivable) {
                    return LaunchScreenState.SPARK_SELECTION_INTRO
                }
                val title = readSparkOcrRegion(bitmap, SPARK_INTRO_TITLE_OCR_REGION, ScreenBand.DIALOG, "spark_intro_title")
                if (SparkTextNorm.isSparkSelectionTitle(title)) {
                    return LaunchScreenState.SPARK_SELECTION_INTRO
                }
            }
            if (sparkPagerStructurePresent(sparkSampler, bitmap.width, bitmap.height)) {
                // The pager's structure (both chevrons + exactly one lit page dot + a spark
                // list + the wide Confirm) exists nowhere else, so it claims the state even
                // without a transaction - the handler then blocks instead of letting the
                // generic chain confirm whatever page is showing.
                return LaunchScreenState.SPARK_SELECTION_PAGER
            }
            if (sparkRerolledStructurePresent(sparkSampler, bitmap.width, bitmap.height)) {
                if (sparkTransaction?.state == SparkTxState.SPEND_CONFIRMED) {
                    return LaunchScreenState.SPARKS_REROLLED_RESULT
                }
                val title = readSparkOcrRegion(bitmap, SPARK_REROLLED_TITLE_OCR_REGION, ScreenBand.MIDDLE, "spark_rerolled_title")
                if (SparkTextNorm.isSparksRerolledTitle(title)) {
                    return LaunchScreenState.SPARKS_REROLLED_RESULT
                }
            }
        }

        // Titled game dialogs between runs (BetweenRunDialog). MUST precede the generic chain below,
        // whose Close/OK would otherwise tap Notices or Date Changed blind, and the menu-bar Home
        // fallback. Any other title falls through unchanged. After Start Career the campaign's
        // DialogHandler owns dialogs (the hand-off below), so this stays off then.
        readBetweenRunDialog(careerLaunchInitiated, { DialogUtils.check(iu, sourceBitmap = bitmap) }, { DialogUtils.getTitle(iu, bitmap, logOnMiss = false) })?.let {
            if (it == BetweenRunDialog.PURCHASE_ALARM_CLOCK) {
                return LaunchScreenState.PURCHASE_ALARM_CLOCK_DIALOG
            }
            pendingBetweenRunDialog = it
            return LaunchScreenState.DIALOG_HANDLED
        }
        if (careerLaunchInitiated && DialogUtils.check(iu, sourceBitmap = bitmap)) {
            val postLatchTitle =
                try {
                    DialogUtils.getTitle(iu, bitmap, logOnMiss = false)
                } catch (e: InterruptedException) {
                    throw e
                } catch (_: Exception) {
                    null
                }
            if (BetweenRunDialog.forTitle(postLatchTitle) == BetweenRunDialog.PURCHASE_ALARM_CLOCK) {
                return LaunchScreenState.PURCHASE_ALARM_CLOCK_DIALOG
            }
            if (shouldHandlePostLatchDataDownload(postLatchTitle)) {
                pendingBetweenRunDialog = BetweenRunDialog.DATA_DOWNLOAD
                return LaunchScreenState.DIALOG_HANDLED
            }
            val postLatchDialog = BetweenRunDialog.forTitle(postLatchTitle)
            if (postLatchDialog != null && postLatchDialog in POST_LATCH_BETWEEN_RUN_DIALOGS) {
                pendingBetweenRunDialog = postLatchDialog
                return LaunchScreenState.DIALOG_HANDLED
            }
        }

        // The game's title screen between runs (after Title Screen, a relaunch, or the game going back
        // to it by itself). No template matches it, so it used to be an unknown screen. Never under a
        // dialog banner: the tap goes to the middle of the screen.
        if (!careerLaunchInitiated && !resumeInProgressCareerMode && !liveGameAttached && isTitleScreen(bitmap) && !DialogUtils.check(iu, sourceBitmap = bitmap)) {
            return LaunchScreenState.TITLE_SCREEN
        }

        // The Uma Outing popups have no dialog title and the Login Bonus one has no button, only a TAP bar.
        if (!careerLaunchInitiated && LabelUmaOutingBanner.check(iu, sourceBitmap = bitmap)) {
            return LaunchScreenState.UMA_OUTING_POPUP
        }

        // Post-career "Skill Evolution" dialog (game 1.36.0+) and the full-screen "EVOLVED!"
        // cut-in that follows Confirm: Confirm stays greyed until every evolvable skill has a
        // selection, and the cut-in has no generic advance button at all. Both are classified
        // ahead of POST_RUN_RESULTS, and the cut-in is recognised standalone on resume too.
        when (detectSkillEvolutionScreen(careerLaunchInitiated, { isSkillEvolutionDialog(bitmap) }, { isSkillEvolutionCutIn(bitmap) })) {
            LaunchScreenState.SKILL_EVOLUTION_DIALOG -> return LaunchScreenState.SKILL_EVOLUTION_DIALOG
            LaunchScreenState.SKILL_EVOLUTION_CUT_IN -> return LaunchScreenState.SKILL_EVOLUTION_CUT_IN
            else -> Unit
        }

        // If the navigator was waiting on Legacy Select for Auto-Select and the Confirm Auto-Select
        // dialog opened (for example via a manual tap), confirm it instead of cancelling it as an
        // unmatched OK+Cancel dialog.
        if (!careerLaunchInitiated &&
            awaitingLegacyAutoSelect &&
            !legacyAutoSelectAlreadyDone &&
            !resumeInProgressCareerMode &&
            !finalizeToHomeMode &&
            DialogUtils.check(iu, sourceBitmap = bitmap)
        ) {
            val title =
                try {
                    DialogUtils.getTitle(iu, bitmap, logOnMiss = false)
                } catch (e: InterruptedException) {
                    throw e
                } catch (_: Exception) {
                    null
                }
            if (shouldConfirmLegacyAutoSelectDialog(title, awaitingLegacyAutoSelect, legacyAutoSelectAlreadyDone, resumeInProgressCareerMode, finalizeToHomeMode)) {
                pendingLegacyConfirmAutoSelectDialog = true
                return LaunchScreenState.LEGACY_SELECT_SCREEN
            }
        }

        // The game's "quit the game?" confirmation dialog (Cancel / OK) and any unmatched
        // between-run OK+Cancel dialog (unread title, banner template miss, or unmapped title)
        // must never fall through to POST_RUN_RESULTS, whose handler clicks OK (closing the game
        // or spending Carats on Purchase Daily Race Ticket / Purchase Alarm Clock).
        val okPoint = ButtonOk.findImageWithBitmap(iu, sourceBitmap = bitmap)
        val hasOk = okPoint != null
        val hasCancel = ButtonCancel.check(iu, sourceBitmap = bitmap)
        val okIsRightAligned = okPoint != null && isRightAlignedTwoButtonOk(okPoint.x, bitmap.width)
        when (
            classifyPostRunOrQuitState(
                hasNext = false,
                hasOk = hasOk,
                hasCancel = hasCancel,
                hasOtherAdvanceButton = false,
                careerLaunchInitiated = careerLaunchInitiated,
                okIsRightAligned = okIsRightAligned,
            ) { readQuitDialogText(bitmap) }
        ) {
            LaunchScreenState.QUIT_GAME_DIALOG -> return LaunchScreenState.QUIT_GAME_DIALOG
            LaunchScreenState.PURCHASE_ALARM_CLOCK_DIALOG -> return LaunchScreenState.PURCHASE_ALARM_CLOCK_DIALOG
            LaunchScreenState.UNMATCHED_CONFIRM_DIALOG -> return LaunchScreenState.UNMATCHED_CONFIRM_DIALOG
            else -> Unit
        }

        // POST_RUN_RESULTS - generic post-run / between-screens dialog with Next, OK, Confirm,
        // or Close (wide or compact-pill style) as the primary advance button. This is the most
        // common state during between-run navigation (10-20 iterations per career), so we check it early.
        // Consolidated into a single short-circuit `||` chain so a Next match avoids running
        // the other three template scans. Order within the chain is most-common-first.
        if (ButtonNext.check(iu, sourceBitmap = bitmap) ||
            hasOk ||
            ButtonConfirm.check(iu, sourceBitmap = bitmap) ||
            ButtonClose.check(iu, sourceBitmap = bitmap) ||
            ButtonCloseDialog.check(iu, sourceBitmap = bitmap)
        ) {
            return LaunchScreenState.POST_RUN_RESULTS
        }

        // The "Rewards Collected" dialog matches none of those templates, so without this it reads
        // UNKNOWN and the unknown-screen counter runs out (2026-07-28: five straight UNKNOWNs from
        // POST_RUN_RESULTS, queue halted). Its handler owns the geometric close.
        if (isRewardsCollectedDialog(bitmap)) {
            return LaunchScreenState.POST_RUN_RESULTS
        }

        // The event-period "REWARDS" points summary (a running story event's tally, shown after a
        // career completes on the way back to Home) is a full-screen tap-to-advance overlay with no
        // Next/OK/Close/Confirm button and no dialog gradient, so it matches nothing above. Five
        // straight UNKNOWNs on it stopped the queue one step past a COMPLETE career (2026-08-19,
        // nav_failure_unknown_state_20260819_045953). Its two full-width lime section-header bars are
        // an OCR-free fingerprint (PostCareerScreenProbes); route to POST_RUN_RESULTS, whose handler
        // taps the body to advance. Event-agnostic: the same layout carries any story event's tally.
        if (isEventPointsRewardsScreen(bitmap)) {
            return LaunchScreenState.POST_RUN_RESULTS
        }

        // "Restore TP?" confirmation - the account lacks Training Points for another career
        // playthrough (back-to-back completed runs can drain TP). The dialog offers No / Restore
        // and matches none of the generic advance buttons. ButtonNo alone is ambiguous across
        // dialogs, so confirm via body OCR.
        if (ButtonNo.check(iu, sourceBitmap = bitmap)) {
            try {
                val body =
                    iu.performOCROnRegion(
                        bitmap,
                        (bitmap.width * 0.10).toInt(),
                        (bitmap.height * 0.35).toInt(),
                        (bitmap.width * 0.80).toInt(),
                        (bitmap.height * 0.25).toInt(),
                        useThreshold = false,
                        useGrayscale = true,
                        scale = 2.0,
                        debugName = "nav_tp_dialog_ocr",
                    )
                when (classifyTpRestorePrompt(body, launchFlowEntered, finalizeToHomeMode, previousCareerCompleteMode, resumeInProgressCareerMode, careerInFlightMode)) {
                    TpRestorePromptKind.LAUNCH -> {
                        MessageLog.i(TAG, "[NAV] Restore-TP confirmation detected: \"${body.replace("\n", " ").take(70)}\"")
                        return LaunchScreenState.TP_RESTORE_DIALOG
                    }
                    TpRestorePromptKind.SPARKS_REROLL -> {
                        MessageLog.i(TAG, "[NAV] Sparks-reroll Restore-TP prompt detected: \"${body.replace("\n", " ").take(70)}\"")
                        return LaunchScreenState.SPARKS_REROLL_TP_PROMPT
                    }
                    TpRestorePromptKind.NONE -> Unit
                }
            } catch (e: InterruptedException) {
                throw e
            } catch (_: Exception) {
            }
        }

        // "Continue Career" dialog - Resume button takes us straight back into an active career.
        // Rare but discriminating.
        if (ButtonResume.check(iu, sourceBitmap = bitmap)) {
            return LaunchScreenState.CONTINUE_CAREER_DIALOG
        }

        // Deck screen has the unique "Support Formation" purple banner at the top.
        // This is the most reliable deck-screen discriminator.
        if (LabelSupportFormation.check(iu, sourceBitmap = bitmap)) {
            MessageLog.i(TAG, "[NAV] LabelSupportFormation matched → SUPPORT_DECK_SCREEN")
            return LaunchScreenState.SUPPORT_DECK_SCREEN
        }

        // Pre-run confirmation - "Start Career!" button visible without the Support
        // Formation banner. This is the Final Confirmation popup.
        //
        // The Independent Training tab of the same popup shows "Start!" (no "Career" glyphs), so none
        // of the three templates match it and the screen fell to UNKNOWN before the mode gate could run
        // (a template-matching gap the mode-gate work exposed). The tab-independent colour probe (exactly
        // one of the two mode tabs is green-selected) recognizes BOTH tabs so handlePreRunConfirmation can refuse or correct the
        // wrong mode. It is additive: the templates still match Normal Career first and are unchanged.
        if (ButtonStartCareer.check(iu, sourceBitmap = bitmap) ||
            ButtonStartCareerOffset.check(iu, sourceBitmap = bitmap) ||
            ButtonStartCareerRight.check(iu, sourceBitmap = bitmap) ||
            finalConfirmationScreenPresent(SparkPixelSampler { x, y -> bitmap.getPixel(x, y) }.onScreen(ScreenBand.DIALOG, bitmap.width, bitmap.height))
        ) {
            return LaunchScreenState.PRE_RUN_CONFIRMATION
        }

        // Opening cinematic - the >> fast-forward / Skip button. Checked BEFORE the in-career Skip
        // pill below so the opening movie is fast-forwarded by its own dedicated button rather than
        // body-tapped as a tap-to-continue screen (its skip_cinematic/skip templates are distinct
        // from the skip_off/skip_on pill).
        if (ButtonSkipCinematic.check(iu, sourceBitmap = bitmap) || ButtonSkip.check(iu, sourceBitmap = bitmap)) {
            return LaunchScreenState.CINEMATIC_INTRO
        }

        // The Grand Concert concert-pending screen also shows the Skip pill and previously fell
        // through to TAP_TO_CONTINUE, body-tapping until the launch failed (observed 2026-07-24 on
        // the 4th Concert: 30 taps then TASK_RESULT_QUEUE_NAVIGATION_FAILED). It is a drivable
        // in-career state: navigation is complete there and the campaign's concert escort owns it.
        if (GrandConcert.supportsScreen(bitmap.width, bitmap.height) && grandConcertConcertPendingScreenPresent(SparkPixelSampler { x, y -> bitmap.getPixel(x, y) }, bitmap.width, bitmap.height)) {
            MessageLog.i(TAG, "[NAV] Grand Concert concert-pending screen -> ACTIVE_TRAINING_MENU (the campaign's concert escort owns it).")
            return LaunchScreenState.ACTIVE_TRAINING_MENU
        }

        // Bottom-left Skip pill (Skip Off / Skip > / Skip >>): template match, then an OCR fallback
        // for "SKIP" in the pill band. This pill is shared by the career-launch Quick Mode prompt AND
        // every in-career "tap to continue" screen (scenario cutscenes, goal/race intros). The launch
        // prompt is ALWAYS the FIRST skip-pill screen of a launch (it precedes any cutscene), so
        // skipToggleAlreadyDone separates them safely: not-yet-maxed -> the real prompt
        // (QUICK_MODE_PROMPT, which maxes skip + confirms); already-maxed -> an in-career screen
        // (TAP_TO_CONTINUE, body-tapped to advance). This avoids a fragile UI discriminator: the
        // prompt is not a registered titled dialog (no DialogUtils gradient) and reaches this block
        // precisely because POST_RUN_RESULTS above found no matchable Confirm on it.
        // That ordering argument only holds while this call is launching a career. A lobby re-entry
        // into a RUNNING career starts with the latch false, so its first in-career cutscene pill
        // read as the launch prompt and took the two blind pill taps, walking an already-maxed pill
        // back toward Off. No Quick Mode prompt follows such a call at all.
        //
        // The Training selection screen shows the same pill. A career left there is not launching, so
        // it is recognised first and backed out of, never taken for the prompt or body-tapped.
        if (isTrainingSelection(bitmap)) {
            return LaunchScreenState.TRAINING_SELECTION_SCREEN
        }
        val skipState = readSkipPill(bitmap)
        skipStateLog.record(skipState)
        if (skipState.pillVisible) {
            // A frozen loading frame can keep an event's pill on screen, and no body tap advances it.
            if (gameLoading(bitmap)) return LaunchScreenState.GAME_LOADING
            val previousCareerScreensAhead = (previousCareerCompleteMode || finalizeToHomeMode) && !launchFlowEntered
            if (isLaunchQuickModePrompt(resumeInProgressCareerMode || careerInFlightMode || careerResumed, skipToggleAlreadyDone, previousCareerScreensAhead)) {
                return LaunchScreenState.QUICK_MODE_PROMPT
            }
            val reason =
                when {
                    resumeInProgressCareerMode || careerInFlightMode || careerResumed -> "a career resume is in progress"
                    previousCareerScreensAhead -> "the previous career's screens come before Home"
                    else -> "this launch already handled its Quick Mode screen"
                }
            MessageLog.i(TAG, "[NAV] Skip pill -> TAP_TO_CONTINUE, not the launch Quick Mode screen: $reason.")
            return LaunchScreenState.TAP_TO_CONTINUE
        }

        // The Grand Concert Complete Career screen also shows a Complete Career button, but on a
        // run START it still holds unspent value (the Lessons drain) that the campaign must run
        // first, so it routes to the campaign instead of the summary flow (observed 2026-07-24:
        // classifying it as CAREER_SUMMARY ended the run before the drain hook ever got a tick).
        //
        // That routing is only correct while a campaign is actually coming back for this screen.
        // Both no-campaign passes must fall through to CAREER_SUMMARY instead, because
        // ACTIVE_TRAINING_MENU is a terminal success state and stopping here leaves the career
        // unfinished:
        //   - the finalize-to-home pass, where the campaign has already drained and approved
        //     Finish (the first finalize run declared "navigation complete" here);
        //   - the queue's BETWEEN-RUN pass, where the previous career is already complete and
        //     recorded. Missing that case cost a whole queued run on 2026-07-26: navigation
        //     returned success without launching anything, run 2 attached to the finished career
        //     instead, and wrote a phantom CAREER_END at turn=1 carrying run 1's exact stats.
        val campaignWillDriveThisScreen = !finalizeToHomeMode && !previousCareerCompleteMode
        if (campaignWillDriveThisScreen &&
            GrandConcert.supportsScreen(bitmap.width, bitmap.height) &&
            grandConcertCareerCompleteScreenPresent(SparkPixelSampler { x, y -> bitmap.getPixel(x, y) }, bitmap.width, bitmap.height)
        ) {
            if (!allowSharedRaceControls) return LaunchScreenState.CAREER_SUMMARY
            MessageLog.i(TAG, "[NAV] Grand Concert Complete Career screen -> ACTIVE_TRAINING_MENU (the campaign's Lessons drain owns it).")
            return LaunchScreenState.ACTIVE_TRAINING_MENU
        }

        // Career summary screen - "Complete Career" button visible (the button to initiate completion).
        if (ButtonCompleteCareer.check(iu, sourceBitmap = bitmap)) {
            return LaunchScreenState.CAREER_SUMMARY
        }

        // "Complete Career" confirmation dialog - Finish button is unique to this screen.
        if (ButtonFinish.check(iu, sourceBitmap = bitmap)) {
            return LaunchScreenState.COMPLETE_CAREER_CONFIRMATION
        }

        // Last-resort home screen detection - menu bar Home tab is selected but no other
        // specific buttons matched. This is a weaker signal because the menu bar appears
        // on many screens, but if nothing else matched we're likely on the home screen
        // with the CAREER button obscured by decorative banners.
        if (ButtonMenuBarHomeSelected.check(iu, sourceBitmap = bitmap) &&
            !hasDialogBannerForHomeGuard(bitmap) &&
            !isTitleScreen(bitmap)
        ) {
            return LaunchScreenState.HOME_SCREEN
        }

        // Career has started (we are past Start Career) and an unrecognised game DIALOG is up, after
        // every specific launch dialog (TP restore, etc.) has already been ruled out above. This is the
        // in-career "Umamusume Details" card the game shows on turn 1 - NOT a launch screen. Treat it as
        // the success/exit state and hand off: the campaign's process loop reads the card via its
        // umamusume_details handler (real in-career name + verifyRotationTrainee) and closes it. The
        // DialogUtils gradient-banner match is OCR-free, so it cannot repeat the header-OCR false read.
        if (hasAcceptedCareerLaunch() && DialogUtils.check(iu, sourceBitmap = bitmap)) {
            MessageLog.i(TAG, "[NAV] Post-Start-Career dialog detected (the career has started); handing off to the campaign to read and close it.")
            return LaunchScreenState.ACTIVE_TRAINING_MENU
        }

        // Reskin-resilient home fallback: every home anchor above is lobby chrome (ButtonCareerHome
        // at the top of the chain, the nav-bar last resort), and event skins restyle chrome - the
        // July 2026 patch already pushed Auto-Select below its match threshold, and the 2026-07-14
        // anniversary reskins the home screen outright. Deep probes only, so normal navigation is
        // byte-identical; these looser detectors (0.55-confidence text crop, then OCR) are safe here
        // precisely because every known screen was already ruled out above.
        if (gameLoading(bitmap)) {
            return LaunchScreenState.GAME_LOADING
        }

        if (deepHomeProbe) {
            if (!hasDialogBannerForHomeGuard(bitmap) && !isTitleScreen(bitmap)) {
                if (ButtonCareerHomeText.check(iu, sourceBitmap = bitmap)) {
                    MessageLog.i(TAG, "[NAV] Deep home probe: CAREER text-crop matched after every other screen check missed -> HOME_SCREEN.")
                    return LaunchScreenState.HOME_SCREEN
                }
                if (ocrCareerLabelAtHomePosition(bitmap) != null) {
                    MessageLog.i(TAG, "[NAV] Deep home probe: OCR found the CAREER/Event label at the button position after every other screen check missed -> HOME_SCREEN.")
                    return LaunchScreenState.HOME_SCREEN
                }
            }
        }

        return LaunchScreenState.UNKNOWN
    }

    /**
     * Checks for a modal dialog banner covering Home using a fixed confidence bar independent of
     * the player's `debug.templateMatchConfidence` slider (0.5-1.0), so lowered confidence never
     * lets legacy `dialog_title_gradient_1` (~0.74-0.77 on real Home frames) block Home launches.
     */
    private fun hasDialogBannerForHomeGuard(bitmap: Bitmap): Boolean =
        DialogUtils.check(iu, sourceBitmap = bitmap, customConfidence = DialogUtils.HOME_DIALOG_BANNER_CONFIDENCE)

    /** The persistent Skip pill's state on [bitmap]; Off is the template or the pill's colours ([skipOffPillByColour]). */
    private fun readSkipPill(bitmap: Bitmap): PersistentSkipState =
        classifyPersistentSkip(
            offPillMatched = {
                ButtonSkipOff.check(iu, sourceBitmap = bitmap) ||
                    skipOffPillByColour(SparkPixelSampler { x, y -> bitmap.getPixel(x, y) }, bitmap.width, bitmap.height)
            },
            onPillMatched = { ButtonSkipOn.check(iu, sourceBitmap = bitmap) },
            skipTextFound = { skipPillTextFound(bitmap) },
        )

    /** OCR fallback for the Skip pill: scans 22%-53% width, 94%-98% height, centered on the pill. */
    private fun skipPillTextFound(bitmap: Bitmap): Boolean {
        return try {
            val skipOcr =
                iu.performOCROnRegion(
                    bitmap,
                    (bitmap.width * 0.22).toInt(),
                    gameY(1920 * 0.94, ScreenBand.BOTTOM, bitmap.width, bitmap.height).toInt(),
                    (bitmap.width * 0.31).toInt(),
                    (bitmap.height * 0.04).toInt(),
                    useThreshold = false,
                    useGrayscale = false,
                    scale = 2.0,
                    debugName = "nav_skip_button_ocr",
                )
            skipOcr.uppercase().contains("SKIP")
        } catch (e: InterruptedException) {
            throw e
        } catch (_: Exception) {
            false
        }
    }

    // ////////////////////////////////////////////////////////////////////////////
    // State Transitions
    // ////////////////////////////////////////////////////////////////////////////

    /** True when this navigation latched on a real launch screen (not a resume Skip pill or TAP_TO_CONTINUE). */
    internal fun hasExportedCareerLaunch(): Boolean = exportsCareerLaunched(careerLaunchInitiated, careerLaunchScreenSeen)

    /** True when this navigation saw the game accept a real career launch past Start Career. */
    internal fun hasAcceptedCareerLaunch(): Boolean = careerLaunchAccepted && hasExportedCareerLaunch()

    internal fun buildTransitionSuccessResult(lastDetectedState: String): NavigationResult =
        NavigationResult(
            success = true,
            lastDetectedState = lastDetectedState,
            careerResumed = careerResumed,
            careerLaunched = hasAcceptedCareerLaunch(),
            scenarioPicked = launchPickedScenario(careerLaunchInitiated, scenarioSelectAdvanced),
            pickedScenario = launchPickedScenarioName(careerLaunchInitiated, scenarioSelectAdvanced, scenarioSelectPickedName),
            careerStartTapped = careerStartTapped,
        )

    internal sealed class TransitionResult {
        /** Navigation is complete - we reached the training menu, or resumed a career for the campaign. */
        object Success : TransitionResult()

        /** Transition was performed. Re-detect to find the next state. */
        object Continue : TransitionResult()

        /** The game went back to its title screen: start the launch over ([startLaunchOver]). */
        object StartLaunchOver : TransitionResult()

        /** Navigation failed and cannot continue. */
        data class Failed(
            val reason: String,
            val transition: String,
            val isRecoverable: Boolean = true,
            val recommendedAction: String = "Manually navigate to the in-career training screen and restart the queue.",
            val reasonKey: String = "",
            val reasonTrainee: String = "",
            val reasonOutfit: String = "",
            val reasonRotation: Boolean = false,
        ) : TransitionResult()
    }

    private fun hasRealCareerLaunch(): Boolean = hasExportedCareerLaunch()

    private fun refusesUnfinishedCareerNow(): Boolean =
        refuseUnfinishedCareerOnColdStart && !hasRealCareerLaunch()

    /**
     * Dispatches to the appropriate handler for the detected screen state.
     */
    private fun handleState(state: LaunchScreenState, reuseLastLaunchSetup: Boolean, autoFillSupports: Boolean = false): TransitionResult {
        if (finalizeToHomeMode &&
            state != LaunchScreenState.ACTIVE_TRAINING_MENU &&
            state != LaunchScreenState.CONTINUE_CAREER_DIALOG
        ) {
            finalizeToHomeRefusalReason(state, followsFinishedCareer)?.let { refusalKey ->
                return if (refusalKey == "CAREER_NOT_FINISHED") {
                    careerNotFinished("${state.name} -> (the career is still in progress)")
                } else {
                    TransitionResult.Failed(
                        reason = "Finalize-to-Home refused ${state.name} instead of Home.",
                        transition = "${state.name} -> HOME_SCREEN (refused in finalize-to-Home mode)",
                        isRecoverable = true,
                        recommendedAction = "Return to the Home screen and restart the bot.",
                        reasonKey = refusalKey,
                    )
                }
            }
        }
        if (resumeInProgressCareerMode) {
            resumeInProgressRefusalReason(state)?.let { refusalKey ->
                return TransitionResult.Failed(
                    reason = "Mid-career lobby recovery refused fresh-career screen ${state.name}.",
                    transition = "${state.name} -> ACTIVE_TRAINING_MENU (refused in resume-in-progress mode)",
                    isRecoverable = false,
                    recommendedAction = "Check the game: the in-progress career was no longer in the slot.",
                    reasonKey = refusalKey,
                )
            }
        }
        if (state != LaunchScreenState.LEGACY_SELECT_SCREEN && state != LaunchScreenState.UNKNOWN) {
            awaitingLegacyAutoSelect = false
            pendingLegacyConfirmAutoSelectDialog = false
        }
        if (refusesUnfinishedCareerNow()) {
            val quickModeDialog =
                if (state == LaunchScreenState.QUICK_MODE_PROMPT) {
                    val bmp = iu.getSourceBitmap()
                    quickModeDialogPresent(SparkPixelSampler { x, y -> bmp.getPixel(x, y) }.onScreen(ScreenBand.DIALOG, bmp.width, bmp.height))
                } else {
                    false
                }
            if (isUnfinishedCareerStateForColdStartGuard(state, quickModeDialogPresent = quickModeDialog)) {
                return careerNotFinished("${state.name} -> (the career is still in progress)")
            }
        }
        return when (state) {
            LaunchScreenState.ACTIVE_TRAINING_MENU ->
                if (careerStillInSlotAfterFinish(followsFinishedCareer, newCareerLaunched) { true }) {
                    careerNotFinished("ACTIVE_TRAINING_MENU -> (the career is still in progress)")
                } else if (finalizeToHomeMode) {
                    TransitionResult.Failed(
                        reason = "Finalize-to-Home saw an active career screen instead of Home.",
                        transition = "ACTIVE_TRAINING_MENU -> HOME_SCREEN (finalize-to-Home saw an active career)",
                        isRecoverable = true,
                        recommendedAction = "Return to the Home screen before running Daily Races or Team Trials.",
                        reasonKey = STUCK_ON_SCREEN,
                    )
                } else {
                    MessageLog.i(TAG, "[NAV] Reached active training menu. Navigation complete!")
                    TransitionResult.Success
                }

            LaunchScreenState.CONTINUE_CAREER_DIALOG -> handleContinueCareerDialog()
            LaunchScreenState.PURCHASE_ALARM_CLOCK_DIALOG -> handlePurchaseAlarmClockDialog()
            LaunchScreenState.CAREER_SUMMARY -> handleCareerSummary()
            LaunchScreenState.CAREER_END_SKILL_SCREEN -> handlePostRunOrCareerEndSkillList(sourceStateName = "CAREER_END_SKILL_SCREEN")
            LaunchScreenState.MID_CAREER_SKILL_SCREEN -> handleMidCareerSkillScreen()
            LaunchScreenState.COMPLETE_CAREER_CONFIRMATION -> handleCompleteCareerConfirmation()
            LaunchScreenState.SPARKS_SCREEN -> handleSparksScreen()
            LaunchScreenState.CONFIRM_REROLL_DIALOG -> handleConfirmRerollDialog()
            LaunchScreenState.SPARKS_REROLL_TP_PROMPT -> handleSparksRerollTpPrompt()
            LaunchScreenState.SPARKS_REROLLED_RESULT -> handleSparksRerolledResult()
            LaunchScreenState.SPARK_SELECTION_INTRO -> handleSparkSelectionIntro()
            LaunchScreenState.SPARK_SELECTION_PAGER -> handleSparkSelectionPager()
            LaunchScreenState.SPARK_SELECTION_CONFIRMATION -> handleSparkSelectionConfirmation()
            LaunchScreenState.SPARKS_KEEP_CONFIRMATION -> handleSparksKeepConfirmation()
            LaunchScreenState.SKILL_EVOLUTION_DIALOG -> handleSkillEvolutionDialog()
            LaunchScreenState.SKILL_EVOLUTION_CUT_IN -> handleSkillEvolutionCutIn()
            LaunchScreenState.QUIT_GAME_DIALOG -> handleQuitGameDialog()
            LaunchScreenState.UNMATCHED_CONFIRM_DIALOG -> handleUnmatchedConfirmDialog()
            LaunchScreenState.POST_RUN_RESULTS -> handlePostRunResults()
            LaunchScreenState.VETERAN_UMAMUSUME_MAX -> handleVeteranUmamusumeMax()
            LaunchScreenState.CAREER_COMPLETE_DIALOG -> handleCareerCompleteDialog()
            LaunchScreenState.TRAINEE_SELECT_SCREEN -> handleTraineeSelectScreen()
            LaunchScreenState.LEGACY_SELECT_SCREEN -> handleLegacySelectScreen()
            LaunchScreenState.PRE_RUN_CONFIRMATION -> handlePreRunConfirmation()
            LaunchScreenState.TP_RESTORE_DIALOG -> handleTpRestoreDialog()
            LaunchScreenState.RECOVER_TP_QUANTITY -> handleRecoverTpQuantity()
            LaunchScreenState.DIALOG_HANDLED -> handleBetweenRunDialog()
            LaunchScreenState.GAME_LOADING -> handleGameLoading()
            LaunchScreenState.TITLE_SCREEN -> handleTitleScreen()
            LaunchScreenState.UMA_OUTING_POPUP -> {
                if (!dismissUmaOutingPopup(iu, iu.getSourceBitmap())) MessageLog.w(TAG, "[NAV] The Uma Outing banner was gone before the tap.")
                waitSafe(1.5)
                TransitionResult.Continue
            }
            LaunchScreenState.TRAINING_SELECTION_SCREEN -> handleTrainingSelectionScreen()
            LaunchScreenState.SUPPORT_DECK_SCREEN -> handleSupportDeckScreen(reuseLastLaunchSetup, autoFillSupports)
            LaunchScreenState.CINEMATIC_INTRO -> handleCinematicIntro()
            LaunchScreenState.HOME_SCREEN ->
                if (careerStillInSlotAfterFinish(followsFinishedCareer, newCareerLaunched) { homeShowsCareerInProgress() }) {
                    careerNotFinished("HOME_SCREEN -> (the career is still in progress)")
                } else if (finalizeToHomeMode) {
                    // Final-run finalize: reaching the home lobby means the career-end flow
                    // (summary, results, sparks/reroll, dialogs) is done. Stop here instead of
                    // starting another career.
                    MessageLog.i(TAG, "[NAV] Home screen reached - career-end flow finished. Stopping here (finalize mode).")
                    TransitionResult.Success
                } else {
                    handleHomeScreen()
                }
            LaunchScreenState.QUICK_MODE_PROMPT -> handleQuickModePrompt()
            LaunchScreenState.TAP_TO_CONTINUE -> handleTapToContinue()

            LaunchScreenState.SCENARIO_SELECT -> handleScenarioSelect()

            LaunchScreenState.UNKNOWN -> {
                // Handled in the main loop - should not be dispatched here.
                TransitionResult.Continue
            }
        }
    }

    /**
     * DIALOG_HANDLED: acts on the [BetweenRunDialog] detection saw, as [planBetweenRunDialog]
     * decides, pressing only the step's own taps. A connection Retry waits out the budget's pause
     * first; a dialog without Retry (Title Screen only) is left up and keeps counting against it.
     */
    private fun handleBetweenRunDialog(): TransitionResult {
        val dialog = pendingBetweenRunDialog ?: return TransitionResult.Continue
        pendingBetweenRunDialog = null
        val msBeforeDeadline = StartModule.NAV_DEADLINE_MS - (System.currentTimeMillis() - navigationStartedAtMs)
        val step =
            planBetweenRunDialog(
                dialog,
                betweenRunConnectionBudget::onError,
                msBeforeDeadline,
                betweenRunRecovery.mayTapTitleScreen(careerLaunchInitiated),
                betweenRunRecovery.dataDownloadOkMisses,
            )
        if (step is BetweenRunDialogStep.Fail) {
            MessageLog.e(TAG, "[NAV] ${dialog.title} dialog between runs; stopping the queue (${step.reasonKey}). Nothing was tapped.")
            return TransitionResult.Failed(
                reason = "${dialog.title} dialog between runs.",
                transition = "DIALOG_HANDLED -> ${dialog.name}",
                recommendedAction = "Deal with the ${dialog.title} dialog in the game, then restart the queue.",
                reasonKey = step.reasonKey,
            )
        }
        if (step is BetweenRunDialogStep.Retry) {
            if (step.attempt == 1) SessionTally.connectionHolds.incrementAndGet()
            MessageLog.w(TAG, "[CONNECTION] ${dialog.title} between runs (attempt ${step.attempt}). Waiting ${step.waitMs / 1000}s before Retry.")
            waitSafe(step.waitMs / 1000.0)
            if (!BotService.isRunning || StartModule.queueStopRequested) return TransitionResult.Continue
        } else if (step is BetweenRunDialogStep.ReturnToTitle) {
            MessageLog.w(TAG, "[NAV] ${dialog.title} dialog between runs with no career in progress; tapping Title Screen and starting this launch over from the title screen.")
        } else if (step !is BetweenRunDialogStep.AcceptDataDownload) {
            MessageLog.i(TAG, "[NAV] ${dialog.title} dialog between runs; dismissing it.")
        }
        val captureGen = com.steve1316.uma_android_automation.bot.OwnUiForeground.generation()
        val bitmap = iu.getSourceBitmap()
        val bannerUp = DialogUtils.check(iu, sourceBitmap = bitmap)
        val currentTitle =
            if (bannerUp) {
                try {
                    DialogUtils.getTitle(iu, bitmap, logOnMiss = false)
                } catch (e: InterruptedException) {
                    throw e
                } catch (_: Exception) {
                    null
                }
            } else {
                null
            }
        when (classifyRevalidatedBetweenRunDialog(dialog, bannerUp, currentTitle)) {
            RevalidatedDialogAction.HANDLE_PURCHASE_ALARM_CLOCK -> {
                MessageLog.w(TAG, "[NAV] ${dialog.title} was replaced by Purchase Alarm Clock before tapping; handing off as career evidence with zero OK tap.")
                return handlePurchaseAlarmClockDialog()
            }
            RevalidatedDialogAction.ABORT_CHANGED -> {
                MessageLog.w(TAG, "[NAV] ${dialog.title} changed before tapping (banner=$bannerUp, title=${currentTitle ?: "<unreadable>"}); re-detecting without tapping.")
                return TransitionResult.Continue
            }
            RevalidatedDialogAction.TAP_PLANNED -> Unit
        }
        val attempt =
            attemptDialogButtons(
                step.taps,
                find = { it.check(iu, sourceBitmap = bitmap) },
                tap = { button ->
                    button.clickValidated(
                        imageUtils = iu,
                        sourceBitmap = bitmap,
                        isStopped = { !BotService.isRunning || StartModule.queueStopRequested || Thread.currentThread().isInterrupted },
                        expectedGeneration = captureGen,
                    )
                },
            )
        if (attempt.buttonFound) dialogTappedOnThisScreen = true
        val tapped = attempt.tapped
        if (!attempt.buttonFound) {
            if (step is BetweenRunDialogStep.AcceptDataDownload) betweenRunRecovery.missedDataDownloadOk()
            MessageLog.w(TAG, "[NAV] ${dialog.title} shows none of its buttons; re-detecting.")
        } else if (!tapped) {
            MessageLog.w(TAG, "[NAV] ${dialog.title} button matched, but the tap gesture was rejected; re-detecting.")
        } else if (step is BetweenRunDialogStep.ReturnToTitle) {
            betweenRunRecovery.tappedTitleScreen()
            waitSafe(3.0)
            return TransitionResult.StartLaunchOver
        } else if (step is BetweenRunDialogStep.AcceptDataDownload) {
            val limitMs = betweenRunLoadingLimitMs(msBeforeDeadline)
            betweenRunRecovery.acceptedDataDownload(SystemClock.elapsedRealtime(), limitMs)
            MessageLog.i(TAG, "[NAV] ${dialog.title} between runs: tapped OK. Waiting up to ${limitMs / 1000}s for the game data, tapping nothing.")
        }
        return TransitionResult.Continue
    }

    /** True when [bitmap] is the game's title screen ([TitleScreenProbe]). */
    private fun isTitleScreen(bitmap: Bitmap): Boolean = TitleScreenProbe.isTitleScreen(SparkPixelSampler { x, y -> bitmap.getPixel(x, y) }, bitmap.width, bitmap.height)

    /**
     * TITLE_SCREEN: taps "TAP TO START", then waits while the title stays up as the game logs in
     * ([BetweenRunRecovery.mayTapToStart]). The tap lands on the text, clear of the menu button.
     */
    private fun handleTitleScreen(): TransitionResult {
        val now = SystemClock.elapsedRealtime()
        if (!betweenRunRecovery.mayTapToStart(now)) {
            MessageLog.i(TAG, "[NAV] The title screen is still up after the tap; waiting for the game to log in.")
            waitSafe(2.0)
            return TransitionResult.Continue
        }
        MessageLog.i(TAG, "[NAV] Title screen between runs; tapping to start the game.")
        CoordinateTap.tap(
            gestureUtils,
            TitleScreenProbe.TAP_TO_START_X,
            gameY(TitleScreenProbe.TAP_TO_START_Y, ScreenBand.BOTTOM, CanonicalScreen.width, CanonicalScreen.height),
            "title_tap_to_start",
        )
        betweenRunRecovery.tappedToStart(now)
        waitSafe(3.0)
        return TransitionResult.Continue
    }

    /** True when [bitmap] shows the post-career "Skill Evolution" dialog. */
    private fun isSkillEvolutionDialog(bitmap: Bitmap): Boolean {
        if (!ButtonConfirm.check(iu, sourceBitmap = bitmap)) return false
        val dialogTitle = DialogUtils.getTitle(iu, bitmap, logOnMiss = false)
        if (isSkillEvolutionTitle(dialogTitle)) return true
        if (!ButtonCancel.check(iu, sourceBitmap = bitmap)) return false
        val top = gameY(100.0, ScreenBand.DIALOG, bitmap.width, bitmap.height).toInt().coerceIn(0, (bitmap.height - 1).coerceAtLeast(0))
        val bottom = gameY(260.0, ScreenBand.DIALOG, bitmap.width, bitmap.height).toInt().coerceIn(top + 1, bitmap.height)
        val left = (bitmap.width * 0.10).toInt()
        val width = (bitmap.width * 0.80).toInt().coerceAtLeast(1)
        val height = (bottom - top).coerceAtLeast(1)
        val headerText =
            iu.performOCROnRegion(
                bitmap,
                left,
                top,
                width,
                height,
                useThreshold = false,
                useGrayscale = true,
                scale = 1.5,
                ocrEngine = "mlkit",
                debugName = "skill_evolution_title",
            )
        return isSkillEvolutionTitle(headerText)
    }

    /**
     * SKILL_EVOLUTION_DIALOG: selects the first evolution option for every evolvable skill (scrolling
     * if needed) when Evolve Skills On Completion is enabled, or "Don't evolve" for every skill when
     * disabled, confirms once Confirm enables, and handles any follow-up confirmation dialog.
     * Falls back to "Don't evolve" if evolution options cannot be read.
     */
    private fun handleSkillEvolutionDialog(): TransitionResult {
        val evolveSkills = SettingsHelper.getBooleanSetting("runQueue", "evolveSkillsOnCompletion", true)
        val device =
            object : SkillEvolutionDevice {
                override fun captureFrame(): SkillEvolutionFrame {
                    val bitmap = iu.getSourceBitmap()
                    val sampler = SparkPixelSampler { x, y -> bitmap.getPixel(x, y) }
                    val isEvo = isSkillEvolutionDialog(bitmap)
                    val confirmPt = ButtonConfirm.findImageWithBitmap(iu, bitmap)
                    if (!isEvo) {
                        val confirmReady = confirmPt != null && isSkillEvolutionConfirmEnabled(sampler, bitmap.width, bitmap.height, confirmPt.x, confirmPt.y)
                        val hasDialog = DialogUtils.check(iu, sourceBitmap = bitmap)
                        val title = if (hasDialog) DialogUtils.getTitle(iu, bitmap, logOnMiss = false) else null
                        val followUp = hasDialog && isAllowedSkillEvolutionFollowUpTitle(title) && (confirmReady || ButtonOk.check(iu, sourceBitmap = bitmap))
                        return SkillEvolutionFrame(
                            isSkillEvolutionDialog = false,
                            isFollowUpConfirmDialog = followUp,
                            confirmEnabled = false,
                            blocks = emptyList(),
                            dontEvolveRows = emptyList(),
                        )
                    }
                    val confirmEnabled = confirmPt != null && isSkillEvolutionConfirmEnabled(sampler, bitmap.width, bitmap.height, confirmPt.x, confirmPt.y)
                    val listTopY = gameY(260.0, ScreenBand.DIALOG, bitmap.width, bitmap.height).toInt().coerceIn(0, (bitmap.height - 2).coerceAtLeast(0))
                    val listBottomY = gameY(1555.0, ScreenBand.DIALOG, bitmap.width, bitmap.height).toInt().coerceIn(listTopY + 1, bitmap.height)
                    val crop = iu.createSafeBitmap(bitmap, BoundingBox(0, listTopY, bitmap.width, (listBottomY - listTopY).coerceAtLeast(1)), "skill_evolution_list")
                    val ocrBlocks =
                        crop?.let {
                            iu.readAllTextBlocks(it, scale = 1.5, lineLevel = true).map { b ->
                                EvolutionOcrBlock(top = b.top + listTopY, bottom = b.bottom + listTopY, left = b.left, text = b.text)
                            }
                        } ?: emptyList()
                    val dontEvolvePoints = LabelSkillDontEvolve.findAll(iu, sourceBitmap = bitmap).map { it.x to it.y }
                    val analysis =
                        analyzeSkillEvolutionFrameDetailed(
                            sampler,
                            bitmap.width,
                            bitmap.height,
                            ocrBlocks,
                            listTopY,
                            listBottomY,
                            dontEvolveTemplatePoints = dontEvolvePoints,
                        )
                    val blocks = analysis.blocks
                    val dontEvolveRows = analysis.dontEvolveRows
                    val sig =
                        buildString {
                            append(confirmEnabled)
                            append('|')
                            append(blocks.joinToString(",") { "${it.tapY.toInt()}:${it.selected}:${it.skillName.orEmpty()}" })
                            append('|')
                            append(dontEvolveRows.joinToString(",") { "${it.tapY.toInt()}:${it.selected}" })
                            append('|')
                            append(ocrBlocks.take(4).joinToString(";") { "${it.top}:${it.text.trim()}" })
                        }
                    return SkillEvolutionFrame(
                        isSkillEvolutionDialog = true,
                        isFollowUpConfirmDialog = false,
                        confirmEnabled = confirmEnabled,
                        blocks = blocks,
                        dontEvolveRows = dontEvolveRows,
                        frameSignature = sig,
                        hasClippedBlock = analysis.hasClippedBlock,
                    )
                }

                override fun pressOption(x: Double, y: Double, label: String): Boolean {
                    OwnUiForeground.waitForGame()
                    CoordinateTap.tap(gestureUtils, x, y, label)
                    return true
                }

                override fun tapConfirm(): Boolean = ButtonConfirm.click(iu)

                override fun tapFollowUpConfirm(): Boolean = ButtonConfirm.click(iu) || ButtonOk.click(iu) || ButtonClose.click(iu)

                override fun scrollDown(): Boolean {
                    val x = CanonicalScreen.width * 0.5f
                    val startY = gameY(1220.0, ScreenBand.DIALOG, CanonicalScreen.width, CanonicalScreen.height).toFloat()
                    val endY = gameY(700.0, ScreenBand.DIALOG, CanonicalScreen.width, CanonicalScreen.height).toFloat()
                    OwnUiForeground.waitForGame()
                    gestureUtils.swipeCanonical(x, startY, x, endY, 700L)
                    return true
                }

                override fun scrollToTop(): Boolean {
                    val x = CanonicalScreen.width * 0.5f
                    val startY = gameY(480.0, ScreenBand.DIALOG, CanonicalScreen.width, CanonicalScreen.height).toFloat()
                    val endY = gameY(1320.0, ScreenBand.DIALOG, CanonicalScreen.width, CanonicalScreen.height).toFloat()
                    repeat(3) {
                        if (shouldStop()) return false
                        OwnUiForeground.waitForGame()
                        gestureUtils.swipeCanonical(x, startY, x, endY, 500L)
                        waitSafe(0.4)
                    }
                    return true
                }

                override fun waitSeconds(seconds: Double) {
                    waitSafe(seconds)
                }

                override fun shouldStop(): Boolean = !BotService.isRunning || StartModule.queueStopRequested
            }

        return when (val outcome = SkillEvolutionRunner.resolve(device, evolveSkills = evolveSkills) { MessageLog.i(TAG, it) }) {
            SkillEvolutionOutcome.Confirmed,
            SkillEvolutionOutcome.FallbackConfirmed,
            SkillEvolutionOutcome.LeftDialog,
            -> TransitionResult.Continue
            is SkillEvolutionOutcome.Failed ->
                TransitionResult.Failed(
                    reason = outcome.reason,
                    transition = "SKILL_EVOLUTION_DIALOG -> next screen",
                    isRecoverable = true,
                    recommendedAction = "Select skill evolutions in the game and confirm, then restart the queue.",
                    reasonKey = STUCK_ON_SCREEN,
                )
        }
    }

    /** True when [bitmap] shows the full-screen post-career "EVOLVED! <skill>" cut-in ([PostCareerScreenProbes]). */
    private fun isSkillEvolutionCutIn(bitmap: Bitmap): Boolean =
        PostCareerScreenProbes.isSkillEvolutionCutIn(
            SparkPixelSampler { x, y -> bitmap.getPixel(x, y) },
            bitmap.width,
            bitmap.height,
        )

    /**
     * SKILL_EVOLUTION_CUT_IN: full-screen "EVOLVED! <skill>" animation shown after confirming
     * Skill Evolution. Re-verifies the frame before tapping so an animation that already ended
     * cannot be blind-tapped.
     */
    private fun handleSkillEvolutionCutIn(): TransitionResult {
        val bitmap = iu.getSourceBitmap()
        if (postEvolutionCutInStep(isSkillEvolutionCutIn(bitmap)) == PostEvolutionCutInStep.SKIP_ALREADY_GONE) {
            MessageLog.i(TAG, "[NAV] Skill Evolution cut-in already dismissed; re-detecting.")
            return TransitionResult.Continue
        }
        MessageLog.i(TAG, "[NAV] Skill Evolution cut-in detected; tapping to advance.")
        CoordinateTap.tap(
            gestureUtils,
            (bitmap.width * 0.5).toDouble(),
            (bitmap.height * 0.677).toDouble(),
            "nav_skill_evolution_cutin_tap",
        )
        waitSafe(1.5)
        return TransitionResult.Continue
    }

    /** Reads the header and body region of a centered confirmation dialog for quit-game text. */
    private fun readQuitDialogText(bitmap: Bitmap): String? =
        try {
            iu.performOCROnRegion(
                bitmap,
                (bitmap.width * 0.10).toInt(),
                (bitmap.height * 0.25).toInt(),
                (bitmap.width * 0.80).toInt().coerceAtLeast(1),
                (bitmap.height * 0.37).toInt().coerceAtLeast(1),
                useThreshold = false,
                useGrayscale = true,
                scale = 1.5,
                ocrEngine = "mlkit",
                debugName = "nav_quit_dialog_ocr",
            )
        } catch (e: InterruptedException) {
            throw e
        } catch (_: Exception) {
            null
        }

    /**
     * QUIT_GAME_DIALOG: the game's "quit the game?" confirmation dialog (Cancel / OK).
     * Always dismisses with Cancel and never taps OK. If Cancel misses on one capture (e.g. a
     * transient flicker or the dialog already closed), re-detects through the bounded stuck-state
     * loop rather than failing on the first miss.
     */
    private fun handleQuitGameDialog(): TransitionResult {
        MessageLog.w(TAG, "[NAV] Quit Game dialog detected; dismissing with Cancel (never OK).")
        if (ButtonCancel.click(iu)) {
            waitSafe(1.5)
        } else {
            MessageLog.w(TAG, "[NAV] Quit Game dialog Cancel button missed; re-detecting (refusing to tap OK).")
            waitSafe(1.0)
        }
        return TransitionResult.Continue
    }

    /**
     * UNMATCHED_CONFIRM_DIALOG: an OK+Cancel confirmation dialog between runs whose title was
     * unreadable (empty OCR or missed dialog banner) or matched no mapped [BetweenRunDialog].
     * Always dismisses with Cancel and never taps generic OK so a misread purchase dialog
     * (Purchase Daily Race Ticket, Purchase Alarm Clock, etc.) cannot spend Carats.
     */
    private fun handleUnmatchedConfirmDialog(): TransitionResult {
        val captureGen = OwnUiForeground.generation()
        val bitmap = iu.getSourceBitmap()
        val bannerUp = DialogUtils.check(iu, sourceBitmap = bitmap)
        val title =
            if (bannerUp) {
                try {
                    DialogUtils.getTitle(iu, bitmap, logOnMiss = false)
                } catch (e: InterruptedException) {
                    throw e
                } catch (_: Exception) {
                    null
                }
            } else {
                null
            }
        if (BetweenRunDialog.forTitle(title) == BetweenRunDialog.PURCHASE_ALARM_CLOCK) {
            return handlePurchaseAlarmClockDialog()
        }
        if (shouldHandlePostLatchDataDownload(title)) {
            pendingBetweenRunDialog = BetweenRunDialog.DATA_DOWNLOAD
            return handleBetweenRunDialog()
        }
        MessageLog.w(
            TAG,
            "[NAV] Unmatched between-run OK+Cancel dialog (banner=$bannerUp, title=${title ?: "<unreadable>"}); dismissing with Cancel (never generic OK).",
        )
        val attempt =
            attemptDialogButtons(
                listOf(ButtonCancel),
                find = { ButtonCancel.check(iu, sourceBitmap = bitmap) },
                tap = {
                    ButtonCancel.clickValidated(
                        imageUtils = iu,
                        sourceBitmap = bitmap,
                        isStopped = { !BotService.isRunning || StartModule.queueStopRequested || Thread.currentThread().isInterrupted },
                        expectedGeneration = captureGen,
                    )
                },
            )
        if (attempt.buttonFound) dialogTappedOnThisScreen = true
        if (attempt.tapped) {
            waitSafe(1.5)
        } else {
            if (attempt.buttonFound) {
                MessageLog.w(TAG, "[NAV] Unmatched OK+Cancel dialog Cancel button matched, but its tap gesture was rejected; re-detecting (refusing to tap generic OK).")
            } else {
                MessageLog.w(TAG, "[NAV] Unmatched OK+Cancel dialog Cancel button missed; re-detecting (refusing to tap generic OK).")
            }
            waitSafe(1.0)
        }
        return TransitionResult.Continue
    }

    /** True when [bitmap] is the in-career Training selection screen ([TrainingSelectionProbe]). */
    private fun isTrainingSelection(bitmap: Bitmap): Boolean =
        TrainingSelectionProbe.isTrainingSelection(SparkPixelSampler { x, y -> bitmap.getPixel(x, y) }, bitmap.width, bitmap.height)

    /**
     * TRAINING_SELECTION_SCREEN: presses the game's Back once per navigation, which returns to the
     * training menu (seen live 2026-09-27). Never the Skip pill or a body tap. Still there after that
     * Back, the navigation stops.
     */
    private fun handleTrainingSelectionScreen(): TransitionResult {
        if (careerStillInSlotAfterFinish(followsFinishedCareer, newCareerLaunched) { true }) {
            return careerNotFinished("TRAINING_SELECTION_SCREEN -> (the career is still in progress)")
        }
        careerResumed = true
        rosterSelectionPending = false
        if (trainingSelectionBackPressed) {
            return TransitionResult.Failed(
                reason = "Still on the Training selection screen after pressing Back.",
                transition = "TRAINING_SELECTION_SCREEN -> ACTIVE_TRAINING_MENU",
                recommendedAction = "Press Back in the game to return to the training menu, then restart the queue.",
                reasonKey = navigatorStuckKey(navRepairRefused, rebindIssuedOnThisScreen = false),
            )
        }
        MessageLog.i(TAG, "[NAV] Training selection screen: a career is in progress. Pressing Back to return to the training menu.")
        if (ButtonBack.click(iu)) {
            trainingSelectionBackPressed = true
        } else {
            MessageLog.w(TAG, "[NAV] No Back button found on the Training selection screen; re-detecting.")
        }
        waitSafe(1.0)
        return TransitionResult.Continue
    }

    /** Re-checks the accessibility service, restoring it if the emulator wiped it; a refusal (no grant) is recorded. */
    private fun checkAccessibility() {
        if (tempGame?.ensureAccessibilityService() == false) navRepairRefused = true
    }

    /** Force-rebinds the accessibility service; returns whether the rebind was issued, recording a refusal. */
    private fun rebindAccessibility(): Boolean {
        val issued = tempGame?.forceRebindAccessibilityService() ?: return false
        if (!issued) navRepairRefused = true
        return issued
    }

    /**
     * The game's download screens after the Data Download OK are not recognised: waits in this one
     * attempt, tapping nothing, until a screen is recognised again, the download window
     * ([BetweenRunRecovery.downloadingData]) runs out, or the bot stops. A detection error is left
     * to the main loop's next look.
     */
    private fun waitOutDataDownload() {
        while (BotService.isRunning && !StartModule.queueStopRequested && betweenRunRecovery.downloadingData(SystemClock.elapsedRealtime())) {
            waitSafe(2.0)
            val state =
                try {
                    detectScreenState(deepHomeProbe = false, allowSharedRaceControls = allowSharedRaceControlsNow())
                } catch (e: InterruptedException) {
                    throw e
                } catch (_: Exception) {
                    return
                }
            if (state != LaunchScreenState.UNKNOWN) return
        }
    }

    /** Records whether a GAME_LOADING poll saw Now Loading rather than bare Connecting, latching acceptance mid-wait. */
    internal fun recordLoadingPoll(nowLoading: Boolean) {
        lastLoadingConfirmedTransition = nowLoading
        if (!nowLoading) return
        val updatedLatch =
            applyLaunchStateLatch(
                detectedState = LaunchScreenState.GAME_LOADING,
                rosterSelectionPending = rosterSelectionPending,
                finalizeToHomeMode = finalizeToHomeMode,
                launchFlowEntered = launchFlowEntered,
                current =
                    LaunchLatchUpdate(
                        careerLaunchInitiated = careerLaunchInitiated,
                        newCareerLaunched = newCareerLaunched,
                        careerLaunchScreenSeen = careerLaunchScreenSeen,
                        careerStartTapped = careerStartTapped,
                        careerLaunchAccepted = careerLaunchAccepted,
                    ),
                previousCareerScreensAhead = (previousCareerCompleteMode || finalizeToHomeMode) && !launchFlowEntered,
                loadingConfirmsTransition = true,
            )
        careerLaunchAccepted = updatedLatch.careerLaunchAccepted
    }

    /** The in-career loading templates, as `Game.checkLoading` reads them. */
    private fun gameLoading(bitmap: Bitmap): Boolean {
        val nowLoading = LabelNowLoading.check(iu, sourceBitmap = bitmap)
        recordLoadingPoll(nowLoading)
        return nowLoading || LabelConnecting.check(iu, sourceBitmap = bitmap)
    }

    /**
     * GAME_LOADING: waits out the game's loading screen in this one step, tapping nothing, until it
     * clears, a dialog banner comes up (handled on the next look) or the bot stops. Loading that
     * outlasts [betweenRunLoadingLimitMs] stops the queue: as a lost connection after an error dialog's
     * Retry, else as a loading timeout.
     */
    private fun handleGameLoading(): TransitionResult {
        MessageLog.i(TAG, "[NAV] The game is loading; waiting for it without tapping.")
        val msBeforeDeadline = StartModule.NAV_DEADLINE_MS - (System.currentTimeMillis() - navigationStartedAtMs)
        val fail =
            waitOutBetweenRunLoading(
                isLoading = {
                    BotService.isRunning &&
                        !StartModule.queueStopRequested &&
                        iu.getSourceBitmap().let { !DialogUtils.check(iu, sourceBitmap = it) && gameLoading(it) }
                },
                now = { SystemClock.elapsedRealtime() },
                pause = { waitSafe(1.0) },
                limitMs = betweenRunLoadingLimitMs(msBeforeDeadline),
                inOutage = betweenRunConnectionBudget.inOutage,
            ) ?: return TransitionResult.Continue
        MessageLog.e(TAG, "[CONNECTION] The game kept loading between runs; stopping the queue (${fail.reasonKey}). Nothing was tapped.")
        return TransitionResult.Failed(
            reason = "The game kept loading between runs.",
            transition = "GAME_LOADING -> next screen",
            recommendedAction = "Check the device's internet connection and the game, then restart the queue.",
            reasonKey = fail.reasonKey,
        )
    }

    // ////////////////////////////////////////////////////////////////////////////
    // State Handlers - implemented with real template matching
    // ////////////////////////////////////////////////////////////////////////////

    /**
     * CONTINUE_CAREER_DIALOG: The "Continue Career" dialog that appears when entering Career
     * mode while a previous career is still in progress. Clicking "Resume" re-enters that career
     * on whatever screen it was left on (training menu, GOAL COMPLETE, an event, a result).
     *
     * Detection: ButtonResume template match (unique to this dialog).
     * Transition: ButtonResume.click(), then the career is handed to the campaign, which owns the
     * in-career screens.
     */
    private fun handleContinueCareerDialog(): TransitionResult {
        if (careerStillInSlotAfterFinish(followsFinishedCareer, newCareerLaunched) { true }) {
            return careerNotFinished("CONTINUE_CAREER_DIALOG -> (the career is still in progress)")
        }
        if (refusesUnfinishedCareerNow()) {
            return careerNotFinished("CONTINUE_CAREER_DIALOG -> (the career is still in progress)")
        }
        if (finalizeToHomeMode) {
            return TransitionResult.Failed(
                reason = "Finalize-to-Home saw Continue Career dialog instead of Home; refusing to resume.",
                transition = "CONTINUE_CAREER_DIALOG -> HOME_SCREEN (refused in finalize-to-Home mode)",
                isRecoverable = true,
                recommendedAction = "Return to the Home screen before running Daily Races or Team Trials.",
                reasonKey = STUCK_ON_SCREEN,
            )
        }
        MessageLog.i(TAG, "[NAV] Continue Career dialog detected. Clicking 'Resume'...")

        return stepContinueCareerDialog(
            clickResume = { ButtonResume.click(iu) },
            waitAfterClick = { waitSafe(3.0) },
            isResumeStillVisible = { ButtonResume.check(iu) },
        )
    }

    internal fun stepContinueCareerDialog(
        clickResume: () -> Boolean,
        waitAfterClick: () -> Unit,
        isResumeStillVisible: () -> Boolean,
        foregroundGeneration: () -> Long = { com.steve1316.uma_android_automation.bot.OwnUiForeground.generation() },
        ownUiInFront: () -> Boolean = { com.steve1316.uma_android_automation.bot.OwnUiForeground.resumed },
        waitForGame: () -> Boolean = { com.steve1316.uma_android_automation.bot.OwnUiForeground.waitForGame() },
    ): TransitionResult {
        // Seeing Continue Career already proves an active career is occupying the slot, even if
        // the subsequent Resume tap gesture is rejected by AccessibilityService.
        careerResumed = true
        rosterSelectionPending = false
        val startGen = foregroundGeneration()
        if (clickResume()) {
            // A Resume starts no career and selects no trainee, so no Trainee Select is owed: the
            // resumed career's own Next screens (GOAL COMPLETE) would otherwise read as a misread
            // roster and fail the launch (2026-09-28).
            resumeHandoverPending = true
            waitAfterClick()
            if (!isResumeStillVisible()) {
                MessageLog.i(TAG, "[NAV] Resumed the career in progress; handing it to the campaign.")
                return TransitionResult.Success
            }
            return TransitionResult.Continue
        }
        if (ownUiInFront() || foregroundGeneration() != startGen) {
            if (ownUiInFront()) waitForGame()
            return TransitionResult.Continue
        }

        return TransitionResult.Failed(
            reason = "CONTINUE_CAREER_DIALOG detected (ButtonResume matched) but click failed.",
            transition = "CONTINUE_CAREER_DIALOG -> ACTIVE_TRAINING_MENU",
            recommendedAction = "Manually click 'Resume' to continue your career.",
        )
    }

    /**
     * PURCHASE_ALARM_CLOCK_DIALOG: only appears inside an active career's race retry flow. Treat it
     * as career evidence and hand off to post-resume settlement / campaign without ever pressing OK
     * inside launch navigation.
     */
    private fun handlePurchaseAlarmClockDialog(): TransitionResult =
        stepPurchaseAlarmClockDialog(
            followsFinishedCareer = followsFinishedCareer,
            newCareerLaunched = newCareerLaunched,
            finalizeToHomeMode = finalizeToHomeMode,
            refuseUnfinishedCareerOnColdStart = refuseUnfinishedCareerOnColdStart,
            realCareerLaunched = hasRealCareerLaunch(),
            onCareerNotFinished = { careerNotFinished("PURCHASE_ALARM_CLOCK_DIALOG -> (the career is still in progress)") },
            onCareerResumedInFlight = {
                careerResumed = true
                rosterSelectionPending = false
            },
        )

    internal fun stepPurchaseAlarmClockDialog(
        followsFinishedCareer: Boolean,
        newCareerLaunched: Boolean,
        finalizeToHomeMode: Boolean,
        onCareerNotFinished: () -> TransitionResult.Failed,
        onCareerResumedInFlight: () -> Unit,
        refuseUnfinishedCareerOnColdStart: Boolean = false,
        realCareerLaunched: Boolean = newCareerLaunched,
    ): TransitionResult {
        if (careerStillInSlotAfterFinish(followsFinishedCareer, newCareerLaunched) { true } ||
            (refuseUnfinishedCareerOnColdStart && !realCareerLaunched)
        ) {
            return onCareerNotFinished()
        }
        if (finalizeToHomeMode) {
            return TransitionResult.Failed(
                reason = "Finalize-to-Home saw Purchase Alarm Clock during misc recovery; refusing to touch an active career dialog.",
                transition = "PURCHASE_ALARM_CLOCK_DIALOG -> HOME_SCREEN (refused during misc recovery)",
                isRecoverable = true,
                recommendedAction = "Return to the Home screen before running Daily Races or Team Trials.",
                reasonKey = STUCK_ON_SCREEN,
            )
        }
        onCareerResumedInFlight()
        MessageLog.i(TAG, "[NAV] Purchase Alarm Clock dialog proves an active career is open; handing off to resume settlement without tapping OK.")
        return TransitionResult.Success
    }

    /** The CAREER button's in-progress wordmark, on either lobby skin, at its own bar on two captures a second apart. */
    private fun homeShowsCareerInProgress(): Boolean {
        fun wordmark(bitmap: Bitmap) = ButtonCareerHomeTextActive.check(iu, sourceBitmap = bitmap) || ButtonCareerHomeTextEvent.check(iu, sourceBitmap = bitmap)
        if (!wordmark(iu.getSourceBitmap())) return false
        waitSafe(1.0)
        return wordmark(iu.getSourceBitmap())
    }

    internal fun isHomeCareerInProgress(): Boolean =
        try {
            homeShowsCareerInProgress()
        } catch (e: InterruptedException) {
            throw e
        } catch (_: Exception) {
            false
        }

    /** The career the bot finished is still in the slot: stop without tapping, so Start finishes it under its own run. */
    private fun careerNotFinished(transition: String): TransitionResult.Failed {
        MessageLog.e(TAG, "[NAV] [FINALIZE] The finished career is still in progress in the game: its Finish did not go through. Stopping; nothing was tapped.")
        return TransitionResult.Failed(
            reason = "The career is still in progress after its Finish.",
            transition = transition,
            recommendedAction = "Press Start to finish the career under its own run.",
            reasonKey = "CAREER_NOT_FINISHED",
        )
    }

    /**
     * CAREER_SUMMARY: The career end summary screen showing final stats.
     * Has a "Complete Career" button that initiates the completion flow.
     *
     * Detection: ButtonCompleteCareer template match.
     * Transition: ButtonCompleteCareer.click() → leads to COMPLETE_CAREER_CONFIRMATION dialog.
     */
    private fun handleCareerSummary(): TransitionResult {
        // Finalization guard: a BLOCK verdict from the career task means the remaining
        // skill-point balance could not be explained (an affordable compatible skill remained,
        // or the evidence was incomplete) after the careerComplete plan and its one retry.
        // Completing the career would discard the points, so fail the transition here instead
        // of walking into the Finish dialog. The career stays exactly as it is for the operator.
        // A BLOCK the dialog balance may settle opens the dialog; its handler decides.
        finalizeBlockFailure("CAREER_SUMMARY -> COMPLETE_CAREER_CONFIRMATION", opensDialog = true)?.let { return it }

        MessageLog.i(TAG, "[NAV] Career summary screen detected. Clicking 'Complete Career'...")

        if (ButtonCompleteCareer.click(iu)) {
            waitSafe(2.0)
            return TransitionResult.Continue
        }

        return TransitionResult.Failed(
            reason = "CAREER_SUMMARY detected (ButtonCompleteCareer matched) but click failed.",
            transition = "CAREER_SUMMARY -> COMPLETE_CAREER_CONFIRMATION",
            recommendedAction = "Manually click 'Complete Career' and restart the queue.",
        )
    }

    /** The verdict allowed to govern this navigation's finalization, or null. Uses the token
     * captured at navigate() start plus the freshness bound, so a verdict from a previous
     * career, a previous queue run, or a later arming can never act here. */
    private fun usableFinalizeVerdict(): FinalizeVerdict? =
        CareerFinalizeGate.verdict?.takeIf { finalizeVerdictUsable(it, expectedFinalizeToken, System.currentTimeMillis()) }

    /**
     * The terminal transition failure that stops the completion flow, or null when advancing is
     * allowed. Shared by every handler that could otherwise advance toward Finish. Two ways to
     * fail: a usable BLOCK verdict (the career-side evidence says the balance is not
     * finishable), or - guard active with NO usable verdict - a missing/stale verification
     * (process restart, a verdict from a different career, an expired verdict). Never click
     * Complete Career or Finish on faith in Adaptive mode; Manual mode never fails here.
     */
    private fun finalizeBlockFailure(transition: String, opensDialog: Boolean = false): TransitionResult.Failed? {
        val verdict = usableFinalizeVerdict()
        if (verdict != null && verdict.approved) return null
        if (opensDialog && verdict != null && verdict.blockResolvableByDialog()) {
            MessageLog.i(TAG, "[NAV] [FINALIZE] Opening the Complete Career dialog to check the balance the BLOCK verdict depends on.")
            return null
        }
        if (verdict == null && !finalizeGuardActive) return null
        val reason =
            verdict?.reason
                ?: (
                    "UNSPENT_SKILL_POINTS: no usable finalization verification exists for this career " +
                        "(missing, stale, or from a different career). Not pressing Finish."
                )
        MessageLog.e(TAG, "[NAV] [FINALIZE] $reason")
        return TransitionResult.Failed(
            reason = reason,
            transition = transition,
            recommendedAction = "Open the career and spend the remaining skill points (or press Finish yourself if the balance is intentional), then restart the queue.",
            reasonKey = "UNSPENT_SKILL_POINTS",
        )
    }

    /**
     * COMPLETE_CAREER_CONFIRMATION: The "Complete Career" dialog with Cancel and Finish buttons.
     * This appears at the very end of a run before the post-run result screens.
     *
     * Detection: ButtonFinish template match (unique to this dialog).
     * Transition: ButtonFinish.click() (template-matched).
     */
    private fun handleCompleteCareerConfirmation(): TransitionResult {
        // Finalization guard, second gate: never press Finish on a BLOCK verdict the dialog balance
        // does not settle, or without a usable verdict in Adaptive mode, even when the flow arrived
        // here without passing the summary handler (a POST_RUN_RESULTS misclassification clicks
        // Complete Career too).
        val resolvable = usableFinalizeVerdict()?.takeIf { it.blockResolvableByDialog() }
        if (resolvable != null) {
            settleBlockWithDialogBalance(resolvable)?.let { return it }
        } else {
            finalizeBlockFailure("COMPLETE_CAREER_CONFIRMATION -> POST_RUN_RESULTS")?.let { return it }
        }

        // Approved verdict: cross-check the dialog's own "Remaining Skill Points" line against
        // the career-side verified balance. The popup is a consistency check, never the sole
        // source of truth: it blocks only when TWO readable fresh captures both contradict the
        // verified balance (the same two-read rule the skill-point trigger uses against OCR
        // ghosts). An unreadable line proceeds - the approved verdict already proves the
        // career-side evidence was complete, and this OCR region has not been through a live
        // career yet, so it corroborates but never overrules silently.
        //
        // The region is scenario-dependent. On Grand Concert it carries "Remaining Performance
        // Points" with the Da/Pa/Vo/Vi/Co balances and no skill-point value at all, so there is
        // nothing to cross-check against and the honest move is to say so and proceed on the
        // verified balance. Recognition keys on the "performance points" phrase, which the dialog
        // prints in both its banner and its loss warning, so a dialog whose banner OCRs badly is
        // still identified. Every branch here proceeds on the verified balance; none of them can
        // block Finish on a dialog that carries no skill-point value in the first place.
        usableFinalizeVerdict()?.takeIf { it.approved }?.let { verdict ->
            val balances = readCompleteCareerBalances()
            val firstRead =
                when (balances) {
                    is CompleteCareerBalances.PerformancePoints -> {
                        val shown =
                            if (balances.byType.isEmpty()) {
                                "individual balances unreadable"
                            } else {
                                balances.byType.entries.joinToString(" ") { "${it.key.uppercase()}=${it.value}" }
                            }
                        MessageLog.i(
                            TAG,
                            "[NAV] [FINALIZE] The Complete Career dialog shows Remaining Performance Points ($shown), not Skill Points, " +
                                "so it carries no skill-point balance to cross-check. Skipping the popup consistency check and proceeding on " +
                                "the verified balance of ${verdict.verifiedRemainingSp}.",
                        )
                        null
                    }
                    is CompleteCareerBalances.SkillPoints -> balances.value
                    CompleteCareerBalances.Unreadable -> null
                }
            if (balances is CompleteCareerBalances.Unreadable) {
                // Carry the text that failed. The 2026-07-29 live miss could not be diagnosed
                // afterwards because the OCR output was never recorded anywhere, so the next
                // occurrence has to arrive with its own evidence. Bounded and flattened to one
                // line; emitted only here, so a classified dialog logs nothing extra.
                MessageLog.w(
                    TAG,
                    "[NAV] [FINALIZE] Could not classify the Complete Career balance region (neither a Skill Points line nor a " +
                        "Performance Points dialog). Proceeding on the verified balance of ${verdict.verifiedRemainingSp}. " +
                        "OCR read: \"${sanitizeOcrExcerpt(lastCompleteCareerOcrText)}\"",
                )
            } else if (firstRead != null && firstRead != verdict.verifiedRemainingSp) {
                MessageLog.w(TAG, "[NAV] [FINALIZE] Dialog reports $firstRead remaining skill points but the verification says ${verdict.verifiedRemainingSp}. Re-reading once...")
                // Only a second SKILL-POINT read can corroborate a skill-point contradiction. A
                // re-read that lands on the performance table (or fails) stays null, which
                // popupContradictsVerifiedBalance treats as inconclusive, so Finish proceeds on
                // the verified balance rather than blocking on a category error.
                val secondRead = (readCompleteCareerBalances() as? CompleteCareerBalances.SkillPoints)?.value
                if (popupContradictsVerifiedBalance(verdict.verifiedRemainingSp, firstRead, secondRead)) {
                    val reason =
                        "UNSPENT_SKILL_POINTS: the Complete Career dialog reports $firstRead/$secondRead remaining skill points " +
                            "but the career-end verification recorded ${verdict.verifiedRemainingSp}. The verification is stale. Not pressing Finish."
                    MessageLog.e(TAG, "[NAV] [FINALIZE] $reason")
                    return TransitionResult.Failed(
                        reason = reason,
                        transition = "COMPLETE_CAREER_CONFIRMATION -> POST_RUN_RESULTS",
                        recommendedAction = "Open the career and spend the remaining skill points (or press Finish yourself if the balance is intentional), then restart the queue.",
                        reasonKey = "UNSPENT_SKILL_POINTS",
                    )
                }
            }
        }

        MessageLog.i(TAG, "[NAV] Complete Career confirmation dialog detected. Clicking 'Finish'...")

        if (ButtonFinish.click(iu)) {
            // The finalization verdict is spent the moment Finish is pressed - it must never
            // leak into the next career's completion flow.
            CareerFinalizeGate.clear()
            waitSafe(3.0)
            return TransitionResult.Continue
        }

        return TransitionResult.Failed(
            reason = "COMPLETE_CAREER_CONFIRMATION detected (ButtonFinish matched) but click failed.",
            transition = "COMPLETE_CAREER_CONFIRMATION -> POST_RUN_RESULTS",
            recommendedAction = "Manually click 'Finish' and restart the queue.",
        )
    }

    /**
     * Settles a resolvable BLOCK verdict with two fresh reads of this dialog's own balance: null lets Finish proceed, anything else
     * presses Cancel and fails exactly like any other BLOCK. The skill-screen balance it overrides was contradicted by a refused purchase.
     */
    private fun settleBlockWithDialogBalance(verdict: FinalizeVerdict): TransitionResult.Failed? {
        val first = readCompleteCareerBalances()
        waitSafe(0.5)
        val second = readCompleteCareerBalances()
        val firstSp = (first as? CompleteCareerBalances.SkillPoints)?.value
        val secondSp = (second as? CompleteCareerBalances.SkillPoints)?.value
        val settled = dialogBalanceResolvesBlock(verdict, first, second)
        val reason =
            if (settled) {
                "The Complete Career dialog reads $firstSp remaining skill points twice, below the cheapest candidate affordable at the " +
                    "skill-screen read (${verdict.dialogResolvableBelowSp} points); the skill-screen read of ${verdict.verifiedRemainingSp} was " +
                    "contradicted by a refused purchase. Finish is approved on the dialog balance."
            } else {
                "${verdict.reason} The Complete Career dialog reads ${firstSp ?: "unreadable"}/${secondSp ?: "unreadable"}, which does not settle it. " +
                    "Not pressing Finish; the career is left untouched."
            }
        runCatching {
            OutcomeCorpus.append(
                context,
                SkillSpendTelemetry.buildDialogBalanceFinalizeRecord(
                    timestamp = System.currentTimeMillis(),
                    decision = if (settled) FinalizeDecision.FINISH.name else FinalizeDecision.BLOCK.name,
                    reason = reason,
                    verdict = verdict,
                    firstRead = firstSp,
                    secondRead = secondSp,
                ),
            )
        }.onFailure { MessageLog.w(TAG, "[NAV] [FINALIZE] Failed to append the career_finalize_dialog record: $it") }
        if (settled) {
            MessageLog.i(TAG, "[NAV] [FINALIZE] $reason")
            return null
        }
        MessageLog.e(TAG, "[NAV] [FINALIZE] $reason")
        if (ButtonCancel.click(iu)) {
            waitSafe(1.5)
        } else {
            MessageLog.w(TAG, "[NAV] [FINALIZE] Could not press Cancel on the Complete Career dialog; it stays open and Finish is not pressed.")
        }
        return TransitionResult.Failed(
            reason = reason,
            transition = "COMPLETE_CAREER_CONFIRMATION -> POST_RUN_RESULTS",
            recommendedAction = "Open the career and spend the remaining skill points (or press Finish yourself if the balance is intentional), then restart the queue.",
            reasonKey = "UNSPENT_SKILL_POINTS",
        )
    }

    /**
     * OCR the balance region off the Complete Career confirmation dialog and classify what it
     * actually contains: a skill-point balance, the Grand Concert performance-point table, or
     * nothing readable. The band is anchored to the matched Finish button: the game renders the
     * dialog at fixed size on the 1080-wide game surface, with the balance block directly above
     * the button row.
     */
    private fun readCompleteCareerBalances(): CompleteCareerBalances {
        lastCompleteCareerOcrText = ""
        val (finishLocation, _) = ButtonFinish.find(iu)
        if (finishLocation == null) return CompleteCareerBalances.Unreadable
        val bitmap = iu.getSourceBitmap()
        val text =
            try {
                iu.performOCROnRegion(
                    bitmap,
                    (bitmap.width * 0.08).toInt(),
                    (finishLocation.y.toInt() - 330).coerceAtLeast(0),
                    (bitmap.width * 0.84).toInt(),
                    260,
                    useThreshold = false,
                    useGrayscale = true,
                    scale = 1.5,
                    debugName = "nav_complete_career_remaining_sp",
                )
            } catch (e: InterruptedException) {
                throw e
            } catch (_: Exception) {
                return CompleteCareerBalances.Unreadable
            }
        // The unreadable-case saveFixture that used to sit here existed only to find out what
        // this region was showing. The 2026-07-28 control career's own debug crop answered that
        // (a Grand Concert performance-point table), so the capture is redundant; the
        // performOCROnRegion debugName crop above still records the region every time.
        //
        // Held for the caller's unreadable-branch diagnostic only. Kept out of the return type so
        // the classification stays a pure function of its text.
        lastCompleteCareerOcrText = text
        return classifyCompleteCareerBalances(text)
    }

    /** Raw OCR text of the most recent Complete Career balance read, for the unreadable-branch
     * log line. Reset at the start of every read so a stale excerpt can never be reported against
     * a later dialog. */
    private var lastCompleteCareerOcrText: String = ""

    /**
     * POST_RUN_RESULTS: Clicks the first matching advancement button.
     *
     * Detection: template-matched (Next, OK, Confirm, Close, CompleteCareer).
     * Transition: template-matched button click.
     */

    /** One-shot flag: the reroll flow ran (spent or declined at the dialog) this handoff. The
     * second SPARKS_SCREEN entry must Confirm, never reroll again. */
    private var sparksRerollAttempted = false

    /** One-shot flag: the original spark set was already read and recorded this handoff, so a
     * missed Confirm click re-entering the screen cannot append a duplicate corpus record. */
    private var sparksSetRecorded = false

    /**
     * Handles the career-end SPARKS screen.
     *
     * Default (setting off): click Confirm and keep the generated set - the pre-reroll behavior.
     * With the opt-in `runQueue.enableSparkReroll`, the COMPLETE original set is read first
     * (scrolling when the list runs past the 9 visible rows - the old 6-row cap under-counted
     * 3-star whites and biased the gate toward spending), then the redraw is priced by
     * [SparkRerollPolicy] from the verified band odds: a 2/3-star blue is always kept; a 1-star
     * blue rerolls when the expected fresh blue (uniform stat pick over the five final stats)
     * beats the pink/unique/3-star-white holdings a redraw would forfeit. An incomplete read
     * never authorizes the spend. With TP < 30 the game swaps the spend dialog for a Restore-TP
     * prompt; when item restore is enabled the bot restores (same ladder and session cap as the
     * career-start restore) and retries the spend once, because a confirmed set can never be
     * rerolled.
     *
     * After a successful spend the game moves through Sparks Rerolled, the Spark Selection
     * intro, the two-page pager, and the Confirmation dialog - all dedicated states with their
     * own handlers driving [SparkRerollGate]'s transaction; this screen never reappears
     * post-spend (live-proven; an earlier "post-reroll re-entry" branch here was dead code).
     */
    private fun handleSparksScreen(): TransitionResult {
        val bitmap = iu.getSourceBitmap()
        val enableReroll = SettingsHelper.getBooleanSetting("runQueue", "enableSparkReroll", false)
        val transaction = SparkRerollGate.transaction

        if (sparksRerollAttempted) {
            // The spend was declined earlier (or its dialog never opened) - the original set is
            // still up; Confirm it.
            MessageLog.i(TAG, "[REROLL] The spend was declined earlier - the original set is still up. Confirming it.")
            return confirmSparks(bitmap)
        }

        // The SPARKS list is measured on 1080-wide surfaces only; anywhere else its read is junk, so it is neither recorded nor priced.
        if (!isMappedSurface(bitmap.width, bitmap.height)) {
            if (!sparksSetRecorded) {
                sparksSetRecorded = true
                MessageLog.w(TAG, "[SPARKS] Sparks are not read on a ${bitmap.width}x${bitmap.height} screen yet. Keeping the rolled set: no reroll, no TP spent.")
            }
            transaction?.declineSpend("spark list not readable on ${bitmap.width}x${bitmap.height}")
            return confirmSparks(bitmap)
        }

        // Read and record the career's rolled spark set exactly once, independent of the reroll
        // setting - this is ledger enrichment (which sparks each career produced), not reroll
        // logic. The read is the COMPLETE scrolled set whenever a career transaction exists,
        // whether or not the reroll is enabled: the spend decision and the chooser both need
        // every row, and the old visible-window read silently truncated longer sets in the
        // ledger too (a live 11-spark career recorded only its first 9). A set that fits the
        // window terminates on its own end marker and costs no extra swipe.
        var originalReading: SparkSetReading? = transaction?.originalRead
        if (!sparksSetRecorded) {
            sparksSetRecorded = true
            if (transaction != null) {
                originalReading = readCompleteSparkSet(SPARKS_SCREEN_GEOMETRY, "original")
                // Capture BEFORE recording: captureOriginal is what binds the career token, and
                // recordSparkRows stamps whatever token exists when it runs. Recording first left
                // every original-phase record tokenless (all 15 of the 2026-08-05/06 batch), so the
                // one read the reconciliation depends on could only be joined by trainee and time.
                val captured = transaction.captureOriginal(originalReading, StartModule.lastCareerEndTrainee, StartModule.lastCareerEndScenario)
                if (!captured.ok) {
                    MessageLog.w(TAG, "[SPARKS] ${captured.reason}")
                }
                recordSparkRows(originalReading.rows, "original", originalReading)
            } else {
                recordSparkSet(bitmap, "original")
            }
        }

        if (!enableReroll) {
            return confirmSparks(bitmap)
        }

        // Price the redraw with the verified band odds instead of the old ">= 1100 core stat"
        // rule, which predates the corrected spark model and could never pass on URA farm
        // careers. Star counts come from the row color samples, so no OCR is involved; the
        // final stats come from the ledger-time snapshot (the Campaign instance is gone by
        // the time the navigator runs).
        //
        // Every prerequisite is reported independently: an earlier live decline logged
        // "spark rows: unexpected layout, scan: missing" when in truth the transaction was
        // gone and neither the scan nor the layout had ever been looked at.
        val finalStats = StartModule.lastCareerEndStats
        val rows = originalReading?.rows ?: emptyList()
        val diagnostics =
            SparkSpendDiagnostics(
                transactionPresent = transaction != null,
                statsSnapshotSize = finalStats?.size,
                scanTermination = originalReading?.termination,
                readComplete = originalReading?.complete == true,
                rowCount = rows.size,
                leadsCorrectly = rows.size >= 3 && rows[0].kind == SparkRowKind.STAT && rows[1].kind == SparkRowKind.APTITUDE && rows[2].kind == SparkRowKind.UNIQUE,
            )
        if (!diagnostics.spendAllowed) {
            MessageLog.w(TAG, "[REROLL] Not pricing the redraw: ${diagnostics.format()}. Keeping the original sparks.")
            transaction?.declineSpend("not priced (${diagnostics.blocker.wire})")
            return confirmSparks(bitmap)
        }
        // spendAllowed proves both of these are present; the compiler cannot see through the
        // diagnostics data class, so they are re-bound explicitly rather than re-tested.
        val pricedStats = finalStats!!
        val liveTransaction = transaction!!
        val verdict =
            SparkRerollPolicy.decide(
                blueStars = rows[0].stars,
                pinkStars = rows[1].stars,
                uniqueStars = rows[2].stars,
                visibleWhiteThreeStars = rows.drop(3).count { it.kind == SparkRowKind.WHITE && it.stars >= 3 },
                finalStats = pricedStats.values,
                pinkIsTurf = isTurfAptitude(rows[1].name),
            )
        MessageLog.i(TAG, "[REROLL] EV gate: ${verdict.reason}")
        if (!verdict.reroll) {
            liveTransaction.declineSpend(verdict.reason)
            return confirmSparks(bitmap)
        }
        // A dropped swipe pair or a list still drawing can make a short read look complete, so a second read must
        // agree before 30 TP is spent.
        val firstRead = originalReading!!
        val recheck = readCompleteSparkSet(SPARKS_SCREEN_GEOMETRY, "original recheck")
        if (!sparkReadsAgree(firstRead, recheck)) {
            MessageLog.w(
                TAG,
                "[REROLL] The second read of the original set (${recheck.rows.size} rows, ${recheck.termination.name}) does not match the first " +
                    "(${firstRead.rows.size} rows, ${firstRead.termination.name}). Keeping the original set: no TP spent.",
            )
            liveTransaction.declineSpend("original set recheck disagreed")
            return confirmSparks(bitmap)
        }
        val approved = liveTransaction.approveSpend(verdict.reason)
        if (!approved.ok) {
            // A spend was already confirmed on this career (or the transaction is out of
            // order): never spend twice. Keep whatever is up.
            MessageLog.w(TAG, "[REROLL] ${approved.reason}. Keeping the original set.")
            return confirmSparks(bitmap)
        }

        try {
            if (!ButtonRerollSparks.click(iu, sourceBitmap = bitmap)) {
                MessageLog.w(TAG, "[REROLL] Failed to click Reroll Sparks. Keeping the original set.")
                liveTransaction.declineSpend("Reroll Sparks click failed")
                return confirmSparks(bitmap)
            }
            waitSafe(1.5)
            // The dialog's GREEN button is the SPEND action - the one career-end screen where green
            // is not a safe advance. This click is the deliberate 30 TP spend. tries=3 rides out a
            // slow dialog-open animation with fresh captures per attempt.
            if (!ButtonRerollSparksConfirm.click(iu, tries = 3)) {
                // Capture whatever is actually on screen: the spend button's template has never
                // matched a live TP-sufficient confirm dialog (three priced-positive rerolls lost
                // 2026-07-12), and these pixels are the recapture material for fixing that.
                runCatching {
                    iu.saveBitmap(filename = "reroll_confirm_fail_${SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())}", fullRes = true)
                }
                // With TP < 30 the game swaps the spend dialog for "You need N more TP to reroll
                // Sparks. Restore TP?" (seen live 2026-07-10). Restore and retry once when item
                // restore is enabled: the next career start draws on the same items anyway, and a
                // confirmed set can never be rerolled, so declining here saves nothing.
                if (tryRestoreTpForReroll() && retryRerollSpend()) {
                    MessageLog.i(TAG, "[REROLL] Spent 30 TP to reroll sparks after restoring TP (${verdict.reason}).")
                    liveTransaction.confirmSpend(System.currentTimeMillis(), restoreSource = "item_restore")
                    sparksRerollAttempted = true
                    waitSafe(4.0)
                    captureRerollChoiceScreen()
                    return TransitionResult.Continue
                }
                MessageLog.w(TAG, "[REROLL] The spend was not available (dialog never opened, or TP is short with item restore off/exhausted). Keeping the original set.")
                dismissUnavailableRerollPrompt(
                    clickNo = { ButtonNo.click(iu) },
                    clickCancel = { ButtonCancel.click(iu) },
                )
                liveTransaction.declineSpend("spend unavailable (no dialog, or TP short with restore off/exhausted)")
                sparksRerollAttempted = true
                waitSafe(1.0)
                return TransitionResult.Continue
            }
            MessageLog.i(TAG, "[REROLL] Spent 30 TP to reroll sparks (${verdict.reason}).")
            liveTransaction.confirmSpend(System.currentTimeMillis())
            sparksRerollAttempted = true
            waitSafe(4.0)
            captureRerollChoiceScreen()
            return TransitionResult.Continue
        } finally {
            if (liveTransaction.state == SparkTxState.SPEND_APPROVED) {
                liveTransaction.declineSpend("reroll spend aborted before confirmation")
            }
        }
    }

    /**
     * SPARKS_REROLL_TP_PROMPT: career-end "Restore TP?" prompt opened for a sparks reroll (e.g.
     * after a restart while the prompt was open). Declines with No and revokes any active
     * SPEND_APPROVED transaction so the returning Sparks screen keeps the original sparks and
     * career finalization continues without raising TP_EMPTY or spending 30 TP later.
     */
    private fun handleSparksRerollTpPrompt(): TransitionResult {
        SparkRerollGate.transaction
            ?.takeIf { it.state == SparkTxState.SPEND_APPROVED }
            ?.declineSpend("declined sparks-reroll Restore TP prompt")
        val step = declineSparksRerollTpPrompt(clickNo = { ButtonNo.click(iu) })
        MessageLog.i(TAG, "[REROLL] Declining sparks-reroll Restore TP prompt (No clicked=${step.clickedNo}); keeping the original sparks.")
        if (step.markRerollAttempted) sparksRerollAttempted = true
        waitSafe(1.0)
        return TransitionResult.Continue
    }

    /**
     * Photographs whatever the game shows right after a successful reroll spend, as forensic
     * material alongside the dedicated selection-screen handling.
     */
    private fun captureRerollChoiceScreen() {
        runCatching {
            iu.saveBitmap(filename = "reroll_choice_screen_${SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())}", fullRes = true)
            MessageLog.i(TAG, "[REROLL] Post-spend screen captured (reroll_choice_screen_*.png).")
        }
    }

    /**
     * CONFIRM_REROLL_DIALOG: the "Spend 30 TP to reroll Sparks?" dialog, reached through
     * detection only when this career's transaction holds an approved spend whose inline click
     * path did not resolve (the state is transaction-gated). Completes the approved spend; in
     * any other situation the dialog is cancelled - its green button is the spend and is never
     * pressed without an approved verdict.
     */
    private fun handleConfirmRerollDialog(): TransitionResult {
        val transaction = SparkRerollGate.transaction
        if (transaction?.state == SparkTxState.SPEND_APPROVED) {
            if (ButtonRerollSparksConfirm.click(iu, tries = 2)) {
                MessageLog.i(TAG, "[REROLL] Spent 30 TP to reroll sparks from the recovered spend dialog (${transaction.spendReason}).")
                transaction.confirmSpend(System.currentTimeMillis())
                sparksRerollAttempted = true
                waitSafe(4.0)
                captureRerollChoiceScreen()
            } else {
                MessageLog.w(TAG, "[REROLL] The spend dialog is up but the spend click failed. Cancelling and keeping the original set.")
                ButtonCancel.click(iu)
                transaction.declineSpend("spend dialog present but the spend click failed")
                sparksRerollAttempted = true
                waitSafe(1.0)
            }
            return TransitionResult.Continue
        }
        // No approved spend: never spend. Cancel out and let detection continue.
        MessageLog.w(TAG, "[REROLL] Spend dialog detected without an approved spend - cancelling it.")
        ButtonCancel.click(iu)
        waitSafe(1.0)
        return TransitionResult.Continue
    }

    /** OCR one fixed spark-screen text region ([x, y, w, h] on 1080x1920, moved with [band]); null on failure. */
    private fun readSparkOcrRegion(bitmap: Bitmap, region1920: IntArray, band: ScreenBand, debugName: String): String? {
        val region = region1920.onScreen(band, bitmap.width, bitmap.height)
        // Bounded so a wedged OCR (Tesseract runs behind a process-wide lock inside a JNI call, and
        // a native/monitor wait ignores interruption) cannot hang the caller. This helper feeds both
        // spark-screen detection and the keep handler; a timeout here degrades to an unreadable read
        // (null), which every caller already treats as a miss rather than confirming anything blind.
        return BoundedExecution.runWithDeadline(
            timeoutMs = SPARK_OCR_READ_DEADLINE_MS,
            onTimeout = {
                MessageLog.w(TAG, "[SPARKS] OCR read \"$debugName\" exceeded ${SPARK_OCR_READ_DEADLINE_MS / 1000}s; treating it as unreadable.")
                null
            },
        ) {
            try {
                iu.performOCROnRegion(
                    bitmap,
                    region[0],
                    region[1],
                    region[2],
                    region[3],
                    useThreshold = false,
                    useGrayscale = true,
                    ocrEngine = "mlkit",
                    debugName = debugName,
                ).trim().ifEmpty { null }
            } catch (e: InterruptedException) {
                throw e
            } catch (_: Exception) {
                null
            }
        }
    }

    /** The terminal failure for a selection screen that cannot be driven safely. The career is
     * left exactly as it is: the game's own fallback keeps the original set, so a blocked
     * selection loses nothing except the operator's attention. */
    private fun sparkSelectionBlocked(transition: String, transaction: SparkRerollTransaction?, why: String): TransitionResult.Failed {
        transaction?.block(why)
        MessageLog.e(TAG, "[SPARKS] [CHOOSER] $why")
        return TransitionResult.Failed(
            reason = "SPARK_SELECTION blocked: $why",
            transition = transition,
            recommendedAction = "Finish the Spark Selection by hand (keeping the original set is always safe), then restart the queue.",
            reasonKey = "SPARKS_NEED_HAND",
        )
    }

    /**
     * SPARKS_REROLLED_RESULT: the "Sparks Rerolled" screen after a successful spend. Reads and
     * records the COMPLETE rerolled set (the chooser's second input), then presses Next. An
     * incomplete read is captured as-is: the keep policy treats it as uncertainty and the
     * chooser then only accepts the verified keep-original path.
     */
    private fun handleSparksRerolledResult(): TransitionResult {
        val transaction = SparkRerollGate.transaction
        if (!sparkSelectionDrivable(transaction, System.currentTimeMillis())) {
            return sparkSelectionBlocked(
                "SPARKS_REROLLED_RESULT -> SPARK_SELECTION_INTRO",
                transaction,
                "the Sparks Rerolled screen is up without a live reroll transaction (process restart or stale career); not advancing a selection the bot cannot verify",
            )
        }
        transaction!!
        if (transaction.rerolledRead == null) {
            runCatching {
                iu.saveBitmap(filename = "reroll_result_${SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())}", fullRes = true)
            }
            val reading = readCompleteSparkSet(SPARKS_SCREEN_GEOMETRY, "rerolled")
            recordSparkRows(reading.rows, "rerolled", reading)
            val captured = transaction.captureRerolled(reading)
            if (!captured.ok) {
                MessageLog.w(TAG, "[SPARKS] ${captured.reason}")
            }
        }
        val bitmap = iu.getSourceBitmap()
        if (!ButtonNext.click(iu, sourceBitmap = bitmap)) {
            MessageLog.w(TAG, "[SPARKS] Next not clickable on the Sparks Rerolled screen. Re-detecting...")
        }
        waitSafe(2.0)
        return TransitionResult.Continue
    }

    /**
     * SPARK_SELECTION_INTRO: the "Select which Sparks to keep." dialog. Marks the transaction
     * and advances; the pager that follows owns every real decision.
     */
    private fun handleSparkSelectionIntro(): TransitionResult {
        val transaction = SparkRerollGate.transaction
        if (!sparkSelectionDrivable(transaction, System.currentTimeMillis())) {
            return sparkSelectionBlocked(
                "SPARK_SELECTION_INTRO -> SPARK_SELECTION_PAGER",
                transaction,
                "the Spark Selection intro is up without a live reroll transaction (process restart or stale career); leaving the selection for the operator",
            )
        }
        transaction!!.introPassed()
        val captureGen = OwnUiForeground.generation()
        val bitmap = iu.getSourceBitmap()
        val advanced =
            ButtonNext.click(iu, sourceBitmap = bitmap, expectedGeneration = captureGen) ||
                ButtonClose.click(iu, sourceBitmap = bitmap, expectedGeneration = captureGen) ||
                ButtonOk.click(iu, sourceBitmap = bitmap, expectedGeneration = captureGen)
        if (!advanced) {
            // The intro's single bottom button sits at a fixed position on the card.
            CoordinateTap.tapIfForegroundUnchanged(
                gestureUtils,
                SPARK_INTRO_BUTTON_X.toDouble(),
                gameY(SPARK_INTRO_BUTTON_Y.toDouble(), ScreenBand.DIALOG, bitmap.width, bitmap.height),
                "spark_intro_advance",
                captureGeneration = captureGen,
            )
        }
        waitSafe(2.0)
        return TransitionResult.Continue
    }

    /** The pager page currently on screen, from BOTH signals (heading OCR + lit page dot), with
     * one fresh-capture retry. Null means unreadable or contradictory after the retry. */
    private fun resolveCurrentPagerSide(): SparkSetSide? {
        repeat(2) { attempt ->
            val bitmap = iu.getSourceBitmap()
            val heading = SparkTextNorm.headingSide(readSparkOcrRegion(bitmap, SPARK_PAGER_HEADING_OCR_REGION, ScreenBand.MIDDLE, "spark_pager_heading"))
            val dot = sparkPagerActiveDotIndex(sparkSampler(bitmap), bitmap.width, bitmap.height)
            when (val resolution = resolvePagerSide(heading, dot)) {
                is SparkPagerResolution.Resolved -> return resolution.side
                SparkPagerResolution.Contradictory ->
                    MessageLog.w(TAG, "[SPARKS] [CHOOSER] Pager heading ($heading) and page dot ($dot) disagree (attempt ${attempt + 1}).")
                SparkPagerResolution.Unreadable ->
                    MessageLog.w(TAG, "[SPARKS] [CHOOSER] Pager page unreadable: heading=$heading dot=$dot (attempt ${attempt + 1}).")
            }
            waitSafe(1.5)
        }
        return null
    }

    /** Outcome of one pager navigation attempt. [Unchanged] is the only retryable failure:
     * the screen is still provably on the starting page, so one more swipe is safe. Anything
     * the bot cannot read blocks immediately instead of dispatching more gestures at a
     * screen it cannot prove. */
    private sealed class PagerNavOutcome {
        object Verified : PagerNavOutcome()

        object Unchanged : PagerNavOutcome()

        data class Unverifiable(val reason: String) : PagerNavOutcome()
    }

    /**
     * Drives the pager from [current] to [target] with a verified central swipe.
     *
     * Edge-chevron taps are deliberately not dispatched here: the 2026-07-20 supervised run
     * aimed two taps at the right chevron's own measured pixels (990, 228) and the page never
     * moved, while every mid-screen tap in the same minute landed. The thin outline is a poor
     * dispatch target and the floating overlay bubble rides the same screen edge; the
     * Scenario Select carousel already pages with a central drag for the same reason (see
     * selectScenario). Success requires a FRESH post-settle capture whose heading OCR and lit
     * page dot BOTH name the target page -- the settle wait is never proof by itself.
     */
    private fun navigateToPagerPage(current: SparkSetSide, target: SparkSetSide, attempt: Int): PagerNavOutcome {
        if (current == target) return PagerNavOutcome.Verified
        val bitmap = iu.getSourceBitmap()
        val plan = SparkPagerNav.plan(current, target, attempt, bitmap.width, bitmap.height)
        if (plan.action == SparkPagerAction.NONE) return PagerNavOutcome.Verified
        MessageLog.i(
            TAG,
            "[SPARKS] Pager navigation: current=${current.name} target=${target.name} attempt=$attempt " +
                "action=${plan.action.name.lowercase()} start=(${plan.startX.toInt()}, ${plan.startY.toInt()}) " +
                "end=(${plan.endX.toInt()}, ${plan.endY.toInt()})",
        )
        OwnUiForeground.waitForGame()
        gestureUtils.swipeCanonical(plan.startX, plan.startY, plan.endX, plan.endY, duration = plan.durationMs)
        waitSafe(1.5) // animation settle only; the fresh captures below are the proof
        var lastHeading = "unreadable"
        var lastDots = "unreadable"
        repeat(2) { read ->
            val shot = iu.getSourceBitmap()
            val heading = SparkTextNorm.headingSide(readSparkOcrRegion(shot, SPARK_PAGER_HEADING_OCR_REGION, ScreenBand.MIDDLE, "spark_pager_heading"))
            val dotIndex = sparkPagerActiveDotIndex(sparkSampler(shot), shot.width, shot.height)
            lastHeading = heading?.name ?: "unreadable"
            lastDots = sparkPagerDotSide(dotIndex)?.name ?: "unreadable"
            when (classifySparkPagerRepaint(heading, dotIndex, current, target)) {
                SparkPagerRepaint.VERIFIED -> {
                    MessageLog.i(TAG, "[SPARKS] Pager repaint verified: heading=$lastHeading dots=$lastDots")
                    return PagerNavOutcome.Verified
                }
                SparkPagerRepaint.UNCHANGED -> {
                    MessageLog.w(TAG, "[SPARKS] Pager navigation did not repaint after attempt $attempt: heading=$lastHeading dots=$lastDots")
                    return PagerNavOutcome.Unchanged
                }
                SparkPagerRepaint.HEADING_UNREADABLE,
                SparkPagerRepaint.DOTS_UNREADABLE,
                SparkPagerRepaint.CONTRADICTION,
                -> {
                    MessageLog.w(
                        TAG,
                        "[SPARKS] Pager page not provable after attempt $attempt (read ${read + 1}/2): heading=$lastHeading dots=$lastDots",
                    )
                    // One transient re-read: a capture taken mid-frame must not block alone.
                    if (read == 0) waitSafe(1.5)
                }
            }
        }
        return PagerNavOutcome.Unverifiable(
            "the pager page cannot be proven after the swipe (heading=$lastHeading, dots=$lastDots); never confirming an unverified page",
        )
    }

    /**
     * SPARK_SELECTION_PAGER: the two-page keep-original-vs-rerolled chooser.
     *
     * Never assumes the displayed page: every entry re-resolves the page from the heading OCR
     * AND the lit page dot, and a contradiction blocks. Reads BOTH pages in full on the pager
     * itself (the authoritative display), scores them with [SparkKeepPolicy], swipes to the
     * winner, and presses Confirm only on the verified winner page. The FSM loop drives the
     * multi-step flow: each entry does one step and continues, so a missed gesture re-resolves
     * instead of compounding.
     */
    private fun handleSparkSelectionPager(): TransitionResult {
        val transition = "SPARK_SELECTION_PAGER -> SPARK_SELECTION_CONFIRMATION"
        val transaction = SparkRerollGate.transaction
        val now = System.currentTimeMillis()
        val sinceFinalConfirm = transaction?.finalConfirmPressedAtMs?.let { now - it }
        if (sparkPagerClosing(transaction, now)) {
            MessageLog.i(TAG, "[SPARKS] [CHOOSER] The pager is still up ${sinceFinalConfirm?.div(1000)}s after the final Confirm; waiting for the game to move on.")
            waitSafe(SPARK_PAGER_CLOSING_WAIT_SECONDS)
            return TransitionResult.Continue
        }
        if (transaction?.state == SparkTxState.COMPLETE && sinceFinalConfirm != null) {
            return sparkSelectionBlocked(
                transition,
                transaction,
                "the Spark Selection pager is still on screen ${sinceFinalConfirm / 1000}s after the final Confirm; the game did not move on, so the chosen set may not be kept",
            )
        }
        if (!sparkSelectionDrivable(transaction, now)) {
            return sparkSelectionBlocked(
                transition,
                transaction,
                "the Spark Selection pager is on screen without a live reroll transaction (process restart or stale career); never confirming a page blind",
            )
        }
        transaction!!
        transaction.introPassed()

        val side =
            resolveCurrentPagerSide()
                ?: return sparkSelectionBlocked(transition, transaction, "the pager page cannot be resolved (heading and page dot unreadable or contradictory)")

        // Read the page on screen once, in full. A short read gets exactly one full re-read
        // from the top for this page (the scan restores the list top itself), which is the
        // cheapest way to convert a transient frame flake into a real comparison.
        if (transaction.pagerRead(side) == null) {
            var reading = readCompleteSparkSet(SPARK_PAGER_GEOMETRY, "pager ${side.wire}")
            if (!reading.complete && transaction.usePagerRescan(side)) {
                MessageLog.w(
                    TAG,
                    "[SPARKS] The ${side.wire} page read short (${reading.termination.name}, ${reading.rows.size} rows); re-reading it once.",
                )
                waitSafe(SPARK_PAGE_RESCAN_SETTLE_SECONDS)
                val rescan = readCompleteSparkSet(SPARK_PAGER_GEOMETRY, "pager ${side.wire} rescan")
                // Keep the better read: a complete one always wins, otherwise the longer one.
                if (rescan.complete || rescan.rows.size > reading.rows.size) reading = rescan
                MessageLog.i(
                    TAG,
                    "[SPARKS] The ${side.wire} rescan ended ${rescan.termination.name} with ${rescan.rows.size} rows; " +
                        "keeping the ${reading.termination.name} read.",
                )
            }
            transaction.recordPagerRead(side, reading)
            // Persist the pager read RAW, here rather than at decision time: a page that never
            // reaches a decision (a block, a stale transaction) is exactly the case whose pixels
            // are unrecoverable afterwards, and reconstructing the 2026-08-06 defect needed this
            // read and did not have it.
            recordSparkRows(reading.rows, "pager_${side.wire}", reading)
        }

        // Both pages must be read before any decision.
        val missing = SparkSetSide.entries.firstOrNull { transaction.pagerRead(it) == null }
        if (transaction.winner == null && missing != null) {
            val attempt = if (transaction.pagerNavRetryUsed) 2 else 1
            when (val nav = navigateToPagerPage(side, missing, attempt)) {
                PagerNavOutcome.Verified -> {
                    // Heading and dots both agreed we landed on this page. Remember it: the
                    // keep-original fallback below can only trust a partial read of a page whose
                    // identity was established independently of that read.
                    transaction.markPagerPageVerified(missing)
                    return TransitionResult.Continue
                }
                PagerNavOutcome.Unchanged -> {
                    if (transaction.usePagerNavRetry()) {
                        MessageLog.w(TAG, "[SPARKS] [CHOOSER] Retrying the pager swipe once.")
                        return TransitionResult.Continue
                    }
                    return sparkSelectionBlocked(
                        transition,
                        transaction,
                        "the pager swipe to the ${missing.wire} page did not repaint and no retry budget remains; never confirming an unverified page",
                    )
                }
                is PagerNavOutcome.Unverifiable -> return sparkSelectionBlocked(transition, transaction, nav.reason)
            }
        }

        if (transaction.winner == null) {
            transaction.setsVerified()
            val original = transaction.pagerRead(SparkSetSide.ORIGINAL)!!
            val rerolled = transaction.pagerRead(SparkSetSide.REROLLED)!!

            // CONTENT reconciliation, and content only. The pager's name OCR loses leading glyphs
            // (all ten pager reads of the 2026-08-05/06 batch disagreed with their clean earlier
            // captures), and one lost glyph is enough to demote a configured blue target to rank
            // -1 and discard the better set. Where the earlier capture of the SAME side in the
            // SAME transaction corroborates this read row for row - equal count and order,
            // identical kinds and stars - a damaged name may take the earlier capture's exact
            // spelling (white and unique names only through the spark-name catalog). Side
            // identity, navigation and the Confirm target below are untouched by this and stay
            // the pager's alone.
            val resolveName = sparkNameCatalog?.let { catalog -> { name: String, kind: SparkRowKind -> catalog.resolve(name, kind).canonicalName } }
            val originalAuthority =
                SparkReadReconcile.reconcile(SparkSetSide.ORIGINAL, transaction.careerNonce, transaction.earlierCapture(SparkSetSide.ORIGINAL), original, resolveName)
            val rerolledAuthority =
                SparkReadReconcile.reconcile(SparkSetSide.REROLLED, transaction.careerNonce, transaction.earlierCapture(SparkSetSide.REROLLED), rerolled, resolveName)
            transaction.recordReadAuthority(originalAuthority)
            transaction.recordReadAuthority(rerolledAuthority)
            reportReadAuthority(originalAuthority)
            reportReadAuthority(rerolledAuthority)

            var choice = SparkKeepPolicy.choose(originalAuthority.effective, rerolledAuthority.effective, buildSparkChooserProfile())

            // What the bot could not read is not a reason to stop. Keeping the Original set is
            // safe whatever the rows say: it is the set the career already earned and the 30 TP
            // is spent either way. What would be unsafe is committing a page whose IDENTITY is
            // unproven, so identity (and the Confirm control) is what gates this, not content.
            // The old gate demanded a content prefix match through the same exact-match predicate
            // that produced the short read, so a single transient misread ended the queue twice
            // (2026-07-22, 2026-08-04). That comparison is now evidence in the log only.
            val known = transaction.originalRead
            val prefix =
                if (!choice.certain && known != null && known.complete && original.rows.isNotEmpty()) {
                    SparkScrollMerge.describePrefix(known.rows, original.rows)
                } else {
                    null
                }
            // Only probed when it is about to matter: a degraded commit must never fall back to
            // the fixed Confirm coordinate, so the control has to be genuinely locatable.
            val controlAvailable =
                if (!choice.certain && side == SparkSetSide.ORIGINAL) {
                    ButtonConfirm.find(iu, tries = 1).first != null
                } else {
                    true
                }
            val decision =
                SparkSelectionPolicy.decide(
                    choice,
                    SparkSelectionInputs(
                        originalTermination = original.termination,
                        rerolledTermination = rerolled.termination,
                        currentPageSide = side,
                        originalPageVerifiedByNavigation = transaction.pagerPageVerified(SparkSetSide.ORIGINAL),
                        originalControlAvailable = controlAvailable,
                        currentPageRescanAvailable = !transaction.pagerRescanUsed(side),
                        prefix = prefix,
                    ),
                )

            when (decision.action) {
                SparkSelectionAction.HALT -> return sparkSelectionBlocked(transition, transaction, decision.reason)

                SparkSelectionAction.RESCAN_CURRENT_PAGE -> {
                    // Reachable only when this page was recorded without spending its rescan
                    // (an FSM re-entry). One more full read of the page already on screen; no
                    // navigation, so no identity risk.
                    if (transaction.usePagerRescan(side)) {
                        MessageLog.w(TAG, "[SPARKS] [CHOOSER] ${decision.reason}")
                        waitSafe(SPARK_PAGE_RESCAN_SETTLE_SECONDS)
                        val rescan = readCompleteSparkSet(SPARK_PAGER_GEOMETRY, "pager ${side.wire} rescan")
                        val existing = transaction.pagerRead(side)
                        if (rescan.complete || rescan.rows.size > (existing?.rows?.size ?: 0)) {
                            transaction.replacePagerRead(side, rescan)
                        }
                    }
                    return TransitionResult.Continue
                }

                SparkSelectionAction.CHOOSE_ORIGINAL, SparkSelectionAction.CHOOSE_REROLLED -> Unit
            }

            if (!decision.certain) {
                // One greppable line carrying everything needed to reconstruct the decision.
                MessageLog.w(
                    TAG,
                    "[SPARKS] [CHOOSER] Original chosen without reroll comparison. " +
                        "original=${original.termination.name} rerolled=${rerolled.termination.name} " +
                        "originalRetries=${original.sameFrameRetries}/${original.sameFrameRecoveries} " +
                        "rerolledRetries=${rerolled.sameFrameRetries}/${rerolled.sameFrameRecoveries} " +
                        "rescans=[original=${transaction.pagerRescanUsed(SparkSetSide.ORIGINAL)} " +
                        "rerolled=${transaction.pagerRescanUsed(SparkSetSide.REROLLED)}] " +
                        "identity=[currentPage=${side.wire} navVerified=${transaction.pagerPageVerified(SparkSetSide.ORIGINAL)}] " +
                        "${prefix?.summarize() ?: "prefixAgreed=unavailable"} " +
                        "decidedBy=${decision.decidedBy} certain=false",
                )
                // Carry the fallback's own reason into the recorded choice so the corpus keeps it.
                choice = choice.copy(reason = decision.reason)
            }

            val selected = transaction.selectWinner(choice)
            if (!selected.ok) {
                return sparkSelectionBlocked(transition, transaction, selected.reason)
            }
            MessageLog.i(TAG, "[SPARKS] [CHOOSER] ${choice.reason}")
            MessageLog.i(
                TAG,
                "[SPARKS] [CHOOSER] Original: ${summarizeBreakdown(choice.original)} | Rerolled: ${summarizeBreakdown(choice.rerolled)}",
            )
        }

        val winner = transaction.winner!!
        if (side != winner) {
            val attempt = if (transaction.pagerNavRetryUsed) 2 else 1
            when (val nav = navigateToPagerPage(side, winner, attempt)) {
                PagerNavOutcome.Verified -> return TransitionResult.Continue
                PagerNavOutcome.Unchanged -> {
                    if (transaction.usePagerNavRetry()) {
                        MessageLog.w(TAG, "[SPARKS] [CHOOSER] Retrying the pager swipe to the winner once.")
                        return TransitionResult.Continue
                    }
                    return sparkSelectionBlocked(
                        transition,
                        transaction,
                        "the pager swipe to the winning ${winner.wire} page did not repaint and no retry budget remains; never confirming the wrong page",
                    )
                }
                is PagerNavOutcome.Unverifiable -> return sparkSelectionBlocked(transition, transaction, nav.reason)
            }
        }

        // On the verified winner page, at the top: commit. The Confirmation dialog that opens
        // re-verifies the chosen side by name before the final Confirm.
        MessageLog.i(TAG, "[SPARKS] [CHOOSER] Confirming the ${winner.wire} page.")
        val bitmap = iu.getSourceBitmap()
        if (!ButtonConfirm.click(iu, sourceBitmap = bitmap)) {
            // A degraded decision never commits on the fixed coordinate: the bot could not read
            // this page, so the one thing it must not also guess is where to press. A certain
            // comparison keeps the long-standing anchor fallback unchanged.
            if (transaction.choice?.certain == false) {
                return sparkSelectionBlocked(
                    transition,
                    transaction,
                    "the Confirm control could not be located on the verified ${winner.wire} page and the evaluation was degraded; " +
                        "never committing a set the bot could not read on a guessed coordinate",
                )
            }
            CoordinateTap.tap(gestureUtils, SPARK_PAGER_CONFIRM_X.toDouble(), gameY(SPARK_PAGER_CONFIRM_Y.toDouble(), ScreenBand.BOTTOM, bitmap.width, bitmap.height), "spark_pager_confirm")
        }
        waitSafe(2.0)
        return TransitionResult.Continue
    }

    /**
     * Reports which read the chooser scored for one side. Replaces the old log-only cross-check,
     * which observed the same disagreement and then discarded the observation ("trusting the
     * pager"); the outcome is now decided by [SparkReadReconcile] and this line states it.
     *
     * Deliberately quiet in the two ordinary cases: fully agreeing reads say nothing, and a side
     * with no earlier capture at all (a fast transition past the result screen) is normal. Both
     * are still persisted in the choice record.
     */
    private fun reportReadAuthority(result: SparkReadAuthorityResult) {
        when (result.authority) {
            SparkReadAuthority.PAGER_WITH_STRUCTURAL_NAME_REPAIR, SparkReadAuthority.EARLIER_CAPTURE -> MessageLog.i(TAG, "[SPARKS] [CHOOSER] ${result.summarize()}")
            SparkReadAuthority.PAGER_ONLY ->
                if (result.refusal != SparkReconcileRefusal.NO_EARLIER_CAPTURE) {
                    MessageLog.w(TAG, "[SPARKS] [CHOOSER] ${result.summarize()}")
                }
            SparkReadAuthority.PAGER_UNCHANGED -> Unit
        }
    }

    private fun summarizeBreakdown(b: SparkSideBreakdown): String =
        "blue ${b.rawBlueStars}* (target rank ${b.blueTargetRank}), pink ${b.rawPinkStars}* (${b.matchedPinkStars} matched), " +
            "unique ${b.uniqueStars}*, relevant whites ${b.relevantWhiteStars}*, total ${b.totalStars}* over ${b.rowCount} rows" +
            if (b.complete) "" else " (INCOMPLETE)"

    /**
     * SPARK_SELECTION_CONFIRMATION: the final "Keep this set of Sparks?" dialog whose green
     * header names the side being kept. The header must agree with the chosen winner and the
     * listed rows must not contradict the winner's read; only then are the kept-set and choice
     * records written and the final Confirm pressed. A mismatch or unreadable header cancels
     * back to the pager once, then blocks - never confirms.
     */
    private fun handleSparkSelectionConfirmation(): TransitionResult {
        val transition = "SPARK_SELECTION_CONFIRMATION -> POST_RUN_RESULTS"
        val transaction = SparkRerollGate.transaction
        // COMPLETE is admitted alongside the drivable states: a missed final Confirm leaves a
        // completed transaction with the dialog still up, and the re-entry below re-verifies
        // the header and re-clicks without re-recording anything.
        if (!sparkSelectionDrivable(transaction, System.currentTimeMillis()) && transaction?.state != SparkTxState.COMPLETE) {
            return sparkSelectionBlocked(
                transition,
                transaction,
                "the Spark Selection confirmation names the rerolled set but no live reroll transaction exists (process restart or stale career); never confirming it blind",
            )
        }
        transaction!!
        val winner =
            transaction.winner
                ?: return sparkSelectionBlocked(transition, transaction, "the confirmation dialog appeared before a winner was chosen; not confirming")

        val bitmap = iu.getSourceBitmap()
        val pillSide = SparkTextNorm.headingSide(readSparkOcrRegion(bitmap, SPARK_CONFIRMATION_SET_NAME_OCR_REGION, ScreenBand.DIALOG, "spark_conf_set_name"))
        if (pillSide == null || pillSide != winner) {
            val problem =
                if (pillSide == null) {
                    "the confirmation header is unreadable"
                } else {
                    "the confirmation header names the ${pillSide.wire} set but the chooser selected the ${winner.wire} set"
                }
            if (transaction.useConfirmationRetry()) {
                MessageLog.w(TAG, "[SPARKS] [CHOOSER] $problem - cancelling back to the pager for one retry.")
                clickSparkConfirmationCancel(bitmap)
                waitSafe(2.0)
                return TransitionResult.Continue
            }
            clickSparkConfirmationCancel(bitmap)
            return sparkSelectionBlocked(transition, transaction, "$problem (retry already used)")
        }

        // The dialog lists the kept set; its visible rows must not contradict the winner's read
        // (kind or stars at any shared index). The dialog can clip a long set, so a shorter
        // dialog list is tolerated once the header matched.
        val winnerRead = transaction.pagerRead(winner) ?: if (winner == SparkSetSide.ORIGINAL) transaction.originalRead else transaction.rerolledRead
        val dialogRows = readSparkRows(bitmap, SPARKS_CONFIRM_GEOMETRY)
        val keptRead = SparkReadReconcile.winnerReading(winnerRead, transaction.recordedReadAuthorities[winner])
        val expectedRows = keptRead?.rows ?: emptyList()
        val comparable = minOf(dialogRows.size, expectedRows.size)
        val contradiction =
            (0 until comparable).firstOrNull { i ->
                dialogRows[i].kind != expectedRows[i].kind || dialogRows[i].stars != expectedRows[i].stars
            }
        if (contradiction != null) {
            clickSparkConfirmationCancel(bitmap)
            return sparkSelectionBlocked(
                transition,
                transaction,
                "confirmation row ${contradiction + 1} (${dialogRows[contradiction].kind.wire}/${dialogRows[contradiction].stars}*) contradicts the chosen ${winner.wire} set (${expectedRows[contradiction].kind.wire}/${expectedRows[contradiction].stars}*)",
            )
        }

        if (transaction.state != SparkTxState.COMPLETE) {
            transaction.verifyFinalConfirmation()
            if (!transaction.keptRecorded) {
                // The winner's complete read (the pager's, or the earlier capture it agreed with) is the kept set; the dialog may clip.
                val keptRows =
                    if (expectedRows.size >= dialogRows.size) {
                        SparkReadReconcile.keptRows(expectedRows, transaction.recordedReadAuthorities[winner])
                    } else {
                        dialogRows
                    }
                recordSparkRows(keptRows, "kept", keptRead)
                transaction.markKeptRecorded()
            }
            if (!transaction.choiceRecorded) {
                appendSparkChoiceRecord(transaction, pillSide)
                transaction.markChoiceRecorded()
            }
        }
        MessageLog.i(TAG, "[SPARKS] [CHOOSER] Confirmation header verified (${pillSide.wire}); pressing the final Confirm.")
        if (!ButtonConfirm.click(iu, sourceBitmap = bitmap)) {
            CoordinateTap.tap(gestureUtils, SPARK_CONFIRMATION_CONFIRM_X.toDouble(), gameY(SPARK_CONFIRMATION_CONFIRM_Y.toDouble(), ScreenBand.DIALOG, bitmap.width, bitmap.height), "spark_conf_confirm")
        }
        val completed = transaction.complete()
        transaction.markFinalConfirmPressed(System.currentTimeMillis())
        if (!completed.ok) {
            MessageLog.w(TAG, "[SPARKS] ${completed.reason}")
        }
        waitSafe(2.5)
        return TransitionResult.Continue
    }

    /**
     * SPARKS_KEEP_CONFIRMATION: the ORDINARY "Keep this set of Sparks?" dialog, raised by
     * Confirm on the SPARKS screen when no reroll was performed. Its green pill reads a plain
     * "Sparks" - it names no side - so none of the post-reroll winner-header logic applies.
     *
     * Confirming here is lossless by construction: there is no second set to lose, only the
     * set the career actually rolled. The handler therefore auto-confirms once it can prove
     * the situation is what it looks like: a live transaction that never confirmed a 30 TP
     * spend, plus a complete read of the dialog's own list (which is the authoritative full
     * set and becomes the kept record). A plain pill after a confirmed spend is contradictory
     * and blocks; a missing transaction blocks rather than guessing.
     *
     * This screen was previously owned by the generic POST_RUN_RESULTS Confirm, and then - for
     * one build - misclassified as the post-reroll selection confirmation, which blocked a
     * completed no-spend career with a message claiming the header named the rerolled set
     * (2026-07-19). It names nothing of the sort; it says "Sparks".
     *
     * The body runs under a wall-clock ceiling ([handleSparksKeepConfirmationInner]). A career-end
     * capture or OCR that wedged here once hung the queue silently past both the navigation deadline
     * and the stall watchdog (2026-08-19, Taiki Shuttle GC): the read never returned, so the thread
     * stopped logging and never tapped, and interrupt-based recovery cannot free a native/monitor
     * wait. On overrun the handler fails bounded WITHOUT tapping - the game keeps the rolled set on
     * its own, so a bounded failure spends no TP and loses nothing.
     */
    private fun handleSparksKeepConfirmation(): TransitionResult {
        val abandoned = java.util.concurrent.atomic.AtomicBoolean(false)
        return BoundedExecution.runWithDeadline(
            timeoutMs = SPARK_KEEP_CONFIRM_DEADLINE_MS,
            shouldAbort = { !BotService.isRunning || StartModule.queueStopRequested },
            onTimeout = {
                // Flip the gate so a late-unblocking worker cannot fire the Confirm tap behind us.
                abandoned.set(true)
                SparkRerollGate.transaction?.block(
                    "keep confirmation exceeded ${SPARK_KEEP_CONFIRM_DEADLINE_MS / 1000}s (capture or OCR wedged); not confirming",
                )
                MessageLog.e(
                    TAG,
                    "[SPARKS] keep_confirmation_deadline exceeded ${SPARK_KEEP_CONFIRM_DEADLINE_MS / 1000}s; failing bounded without confirming " +
                        "(no TP spent, the game keeps the rolled set).",
                )
                TransitionResult.Failed(
                    reason =
                        "Spark keep confirmation did not complete within ${SPARK_KEEP_CONFIRM_DEADLINE_MS / 1000}s (a capture or OCR call wedged " +
                            "below the log line). Failed bounded; no TP was spent and the game keeps the rolled set.",
                    transition = "SPARKS_KEEP_CONFIRMATION -> POST_RUN_RESULTS",
                    recommendedAction = "Confirm the Sparks by hand (keeping the rolled set is always safe), then restart the queue.",
                    reasonKey = "SPARKS_NEED_HAND",
                )
            },
        ) {
            handleSparksKeepConfirmationInner(abandoned)
        }
    }

    /** Null when the asset is missing: keep-dialog names then fall back to the fold-only comparison. */
    private val sparkNameCatalog by lazy { com.steve1316.uma_android_automation.utils.VeteranFactorDomain.loadFromAssets(context) }

    private fun handleSparksKeepConfirmationInner(abandoned: java.util.concurrent.atomic.AtomicBoolean): TransitionResult {
        val transition = "SPARKS_KEEP_CONFIRMATION -> POST_RUN_RESULTS"
        val transaction = SparkRerollGate.transaction
        val bitmap = iu.getSourceBitmap()
        val pill = SparkTextNorm.confirmationPill(readSparkOcrRegion(bitmap, SPARK_CONFIRMATION_SET_NAME_OCR_REGION, ScreenBand.DIALOG, "spark_keep_pill"))

        if (transaction == null) {
            return sparkSelectionBlocked(
                transition,
                null,
                "the keep confirmation (pill: ${pill.name.lowercase()}) is on screen with no live career transaction " +
                    "(process restart or a hand-played career); not confirming a set the bot cannot account for",
            )
        }
        if (transaction.spendEverConfirmed) {
            return sparkSelectionBlocked(
                transition,
                transaction,
                "this career confirmed a 30 TP reroll, so the selection dialog must name a side - but the pill reads " +
                    "\"${pill.name.lowercase()}\". Contradictory; not confirming",
            )
        }
        if (pill == SparkConfirmationPill.REROLLED) {
            return sparkSelectionBlocked(
                transition,
                transaction,
                "the pill names the rerolled set although this career never confirmed a spend. Contradictory; not confirming",
            )
        }

        // Read the dialog's own list in full: it is the complete kept set (the SPARKS screen
        // list can be longer than its visible window) and the record written from it.
        //
        // Verification is EVIDENCE-FUSED on this dialog and this dialog only: the plain pill
        // cannot switch sides and the original set was already read completely, so row names,
        // kinds, order, and count are the primary evidence and star counts corroborate. A
        // single frame's star read has a proven transient failure mode - the 2026-07-21 block
        // undercounted a filled third star sampled on its glyph edge - so star mismatches are
        // retried on fresh frames and only a reproduced, unambiguous contradiction blocks
        // ([keepDialogVerdict] carries the full rule; the selected-side confirmation keeps its
        // strict check).
        if (transaction.state != SparkTxState.COMPLETE && !transaction.keptRecorded) {
            val original = transaction.originalRead
            val maxStarRetries = 2
            var retries = 0
            var dialogReading: SparkSetReading
            while (true) {
                if (!BotService.isRunning || StartModule.queueStopRequested) {
                    return sparkSelectionBlocked(
                        transition,
                        transaction,
                        "a stop was requested during keep-dialog verification; not confirming",
                    )
                }
                val frame = iu.getSourceBitmap()
                val evidenceCells = parseSparkRowCellsWithEvidence(sparkListSampler(frame, SPARKS_CONFIRM_GEOMETRY), SPARKS_CONFIRM_GEOMETRY, frame.height)
                val named = nameSparkCells(frame, evidenceCells.map { it.toCell() }, SPARKS_CONFIRM_GEOMETRY)
                val endMarkerSeen = sparkWindowShowsListEnd(SPARKS_CONFIRM_GEOMETRY, evidenceCells.size, named.size)
                val windowEvidence = evidenceCells.take(named.size).map { SparkStarEvidence(it.filledCount, it.ambiguousCount) }
                MessageLog.i(
                    TAG,
                    "[SPARKS] keep_confirmation_scan rows=${named.size} endMarker=$endMarkerSeen " +
                        "ambiguousRows=${windowEvidence.count { it.ambiguousSlots > 0 }} retry=$retries/$maxStarRetries",
                )
                dialogReading =
                    if (endMarkerSeen && named.isNotEmpty()) {
                        SparkSetReading(named, SparkScanTermination.COMPLETE_END_MARKER, 0)
                    } else {
                        // 11+ rows or an unparseable frame: the scrolling reader proves the end.
                        readCompleteSparkSet(SPARKS_CONFIRM_GEOMETRY, "keep confirmation")
                    }
                // The scrolling reader carries no per-slot evidence; rows below the fold get none, so their star check stays strict.
                val evidence =
                    when {
                        endMarkerSeen -> windowEvidence
                        SparkScrollMerge.rowsAlign(named, dialogReading.rows.take(named.size)) ->
                            windowEvidence + dialogReading.rows.drop(named.size).map { SparkStarEvidence(it.stars, 0) }
                        else -> null
                    }
                if (!dialogReading.complete || dialogReading.rows.isEmpty()) {
                    return sparkSelectionBlocked(
                        transition,
                        transaction,
                        "the keep dialog's set could not be read completely (${dialogReading.termination.name}, ${dialogReading.rows.size} rows); " +
                            "not confirming a set that cannot be recorded",
                    )
                }
                // No complete original read exists (partial SPARKS scan): nothing to fuse
                // against. The dialog read alone is the record, as before.
                if (original == null || !original.complete) break
                val verdict =
                    keepDialogVerdict(
                        original.rows,
                        dialogReading.rows,
                        evidence,
                        retries,
                        maxStarRetries,
                        resolveName = { name, kind -> sparkNameCatalog?.resolve(name, kind)?.canonicalName },
                    )
                when (verdict) {
                    is SparkKeepVerdict.Confirm -> break
                    is SparkKeepVerdict.ConfirmCorroborative -> {
                        MessageLog.w(
                            TAG,
                            "[SPARKS] keep_confirmation_star_ambiguous rows=${verdict.rows} decision=corroborative_confirm " +
                                "(names, kinds, order, and count all match the complete SPARKS read; the star check stayed " +
                                "ambiguous after $retries retries and is corroborative on this dialog)",
                        )
                        break
                    }
                    is SparkKeepVerdict.Retry -> {
                        val mismatches =
                            original.rows.indices.filter { original.rows[it].stars != dialogReading.rows[it].stars }
                        val detail =
                            mismatches.joinToString(" ") { i ->
                                val slots =
                                    evidenceCells.getOrNull(i)?.slots?.joinToString(",") { s -> "${s.read.name.first()}(${s.r},${s.g},${s.b})" }
                                "row=${i + 1} expected=${original.rows[i].stars} observed=${dialogReading.rows[i].stars} slots=[$slots]"
                            }
                        MessageLog.w(TAG, "[SPARKS] keep_confirmation_retry $detail retry=${retries + 1}/$maxStarRetries")
                        retries++
                        waitSafe(0.8)
                        continue
                    }
                    is SparkKeepVerdict.Block -> {
                        MessageLog.e(TAG, "[SPARKS] keep_confirmation_blocked reason=\"${verdict.reason}\"")
                        return sparkSelectionBlocked(transition, transaction, verdict.reason)
                    }
                }
            }
            recordSparkRows(dialogReading.rows, "kept", dialogReading)
            transaction.markKeptRecorded()
            sparksFullSetRecorded = true
            MessageLog.i(
                TAG,
                "[SPARKS] keep_confirmation_verified pill=${pill.name.lowercase()} rows=${dialogReading.rows.size} retriesUsed=$retries",
            )
            MessageLog.i(TAG, "[SPARKS] Keep confirmation verified (pill: ${pill.name.lowercase()}, ${dialogReading.rows.size} rows); confirming the rolled set.")
        }

        // If the deadline wrapper already gave up on us (this worker overran and was abandoned), do
        // not tap or mutate the transaction behind the bounded failure it already reported.
        if (abandoned.get()) {
            return TransitionResult.Continue
        }
        if (!ButtonConfirm.click(iu, sourceBitmap = bitmap)) {
            CoordinateTap.tap(gestureUtils, SPARK_CONFIRMATION_CONFIRM_X.toDouble(), gameY(SPARK_CONFIRMATION_CONFIRM_Y.toDouble(), ScreenBand.DIALOG, bitmap.width, bitmap.height), "spark_keep_confirm")
        }
        // No reroll happened on this career: the transaction's work is done. declineSpend is
        // idempotent for an already-terminal transaction, so a re-entry cannot double-record.
        if (!transaction.terminal) {
            transaction.declineSpend("no reroll performed; kept the rolled set")
        }
        waitSafe(2.5)
        return TransitionResult.Continue
    }

    private fun clickSparkConfirmationCancel(bitmap: Bitmap) {
        if (!ButtonCancel.click(iu, sourceBitmap = bitmap)) {
            CoordinateTap.tap(gestureUtils, SPARK_CONFIRMATION_CANCEL_X.toDouble(), gameY(SPARK_CONFIRMATION_CANCEL_Y.toDouble(), ScreenBand.DIALOG, bitmap.width, bitmap.height), "spark_conf_cancel")
        }
    }

    /** The keep policy's profile, from the same settings the skill machinery reads: ordered
     * blue targets, the Style-preference axes, the adaptive objective, and the enabled skill
     * plans' names. Missing values degrade to null/empty and the policy stays conservative. */
    private fun buildSparkChooserProfile(): SparkChooserProfile {
        val blueTargets = runCatching { SettingsHelper.getStringArraySetting("training", "focusOnSparkStatTarget") }.getOrDefault(emptyList())
        val style =
            SettingsHelper.getStringSetting("skills", "preferredRunningStyle").trim().ifEmpty {
                SettingsHelper.getStringSetting("racing", "originalRaceStrategy").trim()
            }
        val plannedNames = mutableListOf<String>()
        runCatching {
            val plansString = SettingsHelper.getStringSetting("skills", "plans")
            if (plansString.isNotEmpty()) {
                val plans = JSONObject(plansString)
                plans.keys().forEach { planName ->
                    val plan = plans.optJSONObject(planName) ?: return@forEach
                    if (!plan.optBoolean("enabled", false)) return@forEach
                    plan.optString("plan", "").split(",").mapNotNull { it.trim().toIntOrNull() }.forEach { id ->
                        tempGame?.skillDatabase?.getSkillName(id)?.let { plannedNames.add(it) }
                    }
                }
            }
        }
        return SparkChooserProfile(
            traineeIdentity = StartModule.lastCareerEndTrainee,
            objective = SettingsHelper.getStringSetting("skills", "skillSpendObjective", "rank"),
            blueTargetsOrdered = blueTargets,
            preferredDistance = SettingsHelper.getStringSetting("skills", "preferredTrackDistance").trim().ifEmpty { null },
            preferredStyle = SparkTextNorm.canonicalStyleName(style),
            preferredSurface = SettingsHelper.getStringSetting("skills", "preferredTrackSurface").trim().ifEmpty { null },
            plannedSkillNames = plannedNames,
        )
    }

    /**
     * Appends the first-class type="spark_choice" record: exact career identity, transaction
     * id, both score breakdowns, the chosen side, the verified confirmation header, read
     * completeness, and the spend facts. The kept set itself is the adjacent type="sparks"
     * phase="kept" record - the choice record is the decision's audit trail.
     */
    private fun appendSparkChoiceRecord(transaction: SparkRerollTransaction, verifiedHeader: SparkSetSide) {
        runCatching {
            val choice = transaction.choice ?: return
            val record = JSONObject()
            record.put("type", "spark_choice")
            record.put("ts", System.currentTimeMillis())
            StartModule.lastCareerEndTrainee?.let { record.put("trainee", it) }
            StartModule.lastCareerEndScenario?.let { record.put("scenario", it) }
            StartModule.lastCareerEndFp?.let { record.put("fp", it) }
            transaction.careerToken?.let { record.put("career", it) }
            record.put("tx", transaction.careerNonce)
            transaction.queueRun?.let { record.put("run", it) }
            record.put("chosen", choice.side.wire)
            record.put("decided_by", choice.decidedBy)
            record.put("reason", choice.reason)
            record.put("certain", choice.certain)
            record.put("confirmed_header", verifiedHeader.wire)
            record.put("original", JSONObject(choice.original.toRecordMap()))
            record.put("rerolled", JSONObject(choice.rerolled.toRecordMap()))
            // Additive: which read each side was scored from, both raw reads, and any repairs.
            // Older readers ignore the key; newer ones can reconstruct the decision exactly.
            transaction.recordedReadAuthorities.takeIf { it.isNotEmpty() }?.let { authorities ->
                record.put(
                    "read_authority",
                    JSONObject().apply {
                        authorities.forEach { (side, result) -> put(side.wire, sparkReadAuthorityJson(result)) }
                    },
                )
            }
            record.put("tp_spent", 30)
            transaction.tpRestoreSource?.let { record.put("tp_restore_source", it) }
            transaction.spendConfirmedAtMs?.let { record.put("spend_ts", it) }
            OutcomeCorpus.append(context, record)
        }.onFailure {
            MessageLog.w(TAG, "[SPARKS] Failed to append the spark_choice record: $it")
        }
    }

    /** Rows in the corpus's row shape. Shared so a raw read and a repaired read can never drift
     * into different serializations. */
    private fun sparkRowsJson(rows: List<SparkRowFact>): JSONArray =
        JSONArray().apply {
            rows.forEach { row ->
                put(
                    JSONObject().apply {
                        put("name", row.name)
                        put("stars", row.stars)
                        put("kind", row.kind.wire)
                    },
                )
            }
        }

    /**
     * One side's read-authority audit trail. The pager read is always persisted verbatim, so a
     * repair can never silently replace what the pager actually saw. The effective rows are
     * written with repairs; an EARLIER_CAPTURE side scores `earlier_rows`.
     */
    private fun sparkReadAuthorityJson(result: SparkReadAuthorityResult): JSONObject =
        JSONObject().apply {
            put("authority", result.authority.name)
            put("structurally_agreed", result.structurallyAgreed)
            put("refusal", result.refusal.wire)
            put("pager_rows", sparkRowsJson(result.pager.rows))
            put("pager_scan", result.pager.termination.name)
            result.earlier?.let {
                put("earlier_rows", sparkRowsJson(it.rows))
                put("earlier_scan", it.termination.name)
            }
            if (result.repairs.isNotEmpty()) {
                put(
                    "repairs",
                    JSONArray().apply {
                        result.repairs.forEach { repair ->
                            put(
                                JSONObject().apply {
                                    put("row", repair.rowIndex)
                                    put("kind", repair.kind.wire)
                                    put("pager_name", repair.pagerName)
                                    put("repaired_name", repair.repairedName)
                                },
                            )
                        }
                    },
                )
                put("effective_rows", sparkRowsJson(result.effective.rows))
            }
        }

    /**
     * Handles the reroll's TP-short dialog by restoring TP with items. Runs only when the dialog
     * on screen really is the TP prompt (No button present and the body text mentions TP), item
     * restore is enabled, and the per-session restore cap has room. Returns true when TP was
     * restored and the sparks screen is ready for a second spend attempt.
     */
    private fun tryRestoreTpForReroll(): Boolean {
        if (!SettingsHelper.getBooleanSetting("runQueue", "enableTpRestoreWithItems", false)) {
            MessageLog.i(TAG, "[REROLL] The spend dialog is missing and item restore is disabled - not spending items without the opt-in.")
            return false
        }
        if (tpRestoresThisSession >= maxTpRestoresThisSession) {
            MessageLog.w(TAG, "[REROLL] TP restore session cap reached ($tpRestoresThisSession/$maxTpRestoresThisSession this session) - not restoring for the reroll.")
            return false
        }
        val bmp = iu.getSourceBitmap()
        val noLocation = ButtonNo.findImageWithBitmap(iu, bmp)
        if (noLocation == null) {
            // Neither the spend dialog nor the TP prompt matched - unknown screen, save it.
            runCatching {
                iu.saveBitmap(filename = "reroll_no_dialog_${SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())}", fullRes = true)
            }
            return false
        }
        val body =
            try {
                iu.performOCROnRegion(
                    bmp,
                    (bmp.width * 0.10).toInt(),
                    (bmp.height * 0.35).toInt(),
                    (bmp.width * 0.80).toInt(),
                    (bmp.height * 0.25).toInt(),
                    useThreshold = false,
                    useGrayscale = true,
                    scale = 2.0,
                    debugName = "reroll_tp_dialog_ocr",
                )
            } catch (e: InterruptedException) {
                throw e
            } catch (_: Exception) {
                return false
            }
        if (!Regex("\\bTP\\b").containsMatchIn(body.uppercase())) return false
        MessageLog.i(TAG, "[REROLL] Out of TP for the reroll: \"${body.replace("\n", " ").take(70)}\". Restoring with items...")
        val outcome = driveTpRestorePicker(noLocation.x, noLocation.y, purpose = "reroll")
        if (outcome == TpRestoreOutcome.CARATS_NOT_ALLOWED) {
            MessageLog.w(TAG, "[REROLL] Not restoring for the reroll: $TP_RESTORE_CARATS_NOT_ALLOWED_REASON If TP is still short at the next career start, the queue stops there.")
        }
        return outcome == TpRestoreOutcome.RESTORED
    }

    /** Re-clicks Reroll Sparks and the spend confirmation after a TP restore. One retry only. */
    private fun retryRerollSpend(): Boolean {
        waitSafe(1.5)
        if (!ButtonRerollSparks.click(iu)) {
            MessageLog.w(TAG, "[REROLL] Reroll Sparks not clickable after the TP restore.")
            return false
        }
        waitSafe(1.5)
        return ButtonRerollSparksConfirm.click(iu, tries = 3)
    }

    /** Wall-clock ceiling for one spark OCR read (pill / title / heading). The legitimate read
     * finishes in well under a second; the ceiling exists only so a wedged Tesseract call cannot
     * hang spark-screen detection or the keep handler. Well under the 180s stall watchdog so a
     * bounded miss always wins the race to recover. */
    private val SPARK_OCR_READ_DEADLINE_MS = 20_000L

    /** Wall-clock ceiling for the whole keep-confirmation handler. Its legitimate work (pill read
     * plus up to two star-retry frames) takes a few seconds; the ceiling turns a capture/OCR wedge
     * into a bounded, queue-stopping failure before the 180s stall watchdog would hard-kill the
     * process, and without ever tapping. */
    private val SPARK_KEEP_CONFIRM_DEADLINE_MS = 90_000L

    /** One-shot flag: the full spark set was read off the keep-set confirmation dialog. */
    private var sparksFullSetRecorded = false

    /** Clicks Confirm on the SPARKS screen; falls back to re-detection when the click misses. */
    private fun confirmSparks(bitmap: Bitmap): TransitionResult {
        if (!ButtonConfirm.click(iu, sourceBitmap = bitmap)) {
            MessageLog.w(TAG, "[NAV] Confirm not clickable on the SPARKS screen. Re-detecting...")
        }
        waitSafe(1.5)
        // The keep dialog this raises is owned by SPARKS_KEEP_CONFIRMATION, which reads the
        // complete set and writes the kept record. This legacy read stays only as a fallback
        // for a frame that state cannot claim (an unsupported capture size), and shares the
        // transaction's keptRecorded token so the two can never both append.
        val transaction = SparkRerollGate.transaction
        if (!sparksFullSetRecorded && transaction?.keptRecorded != true) {
            runCatching {
                val dialogBitmap = iu.getSourceBitmap()
                if (transaction == null && dialogBitmap.width >= 1000 && dialogBitmap.height >= 1000) {
                    val cells = parseSparkRowCells(sparkListSampler(dialogBitmap, SPARKS_CONFIRM_GEOMETRY), SPARKS_CONFIRM_GEOMETRY, dialogBitmap.height)
                    val rows = nameSparkCells(dialogBitmap, cells, SPARKS_CONFIRM_GEOMETRY)
                    // A list not leading stat/aptitude/unique means the dialog is not up; one whose end is off screen would record 11 rows as the whole set.
                    if (keepDialogFrameIsCompleteSet(cells, rows.size)) {
                        sparksFullSetRecorded = true
                        recordSparkRows(rows, "kept")
                    } else if (sparkCellsLeadCorrectly(cells)) {
                        MessageLog.w(TAG, "[SPARKS] Kept set not recorded: list end not on this screen; a full set cannot be proven from one frame (${rows.size} rows visible).")
                    }
                }
            }
        }
        return TransitionResult.Continue
    }

    /** Wraps the capture for the pure pixel probes (kind classification, star counting, screen
     * structure) shared with the fixture tests. */
    private fun sparkSampler(bitmap: Bitmap): SparkPixelSampler = SparkPixelSampler { x, y -> bitmap.getPixel(x, y) }

    /** A spark list's rows in 1080x1920 coordinates, wherever its band puts them on this screen. */
    private fun sparkListSampler(
        bitmap: Bitmap,
        geometry: SparkListGeometry,
    ): SparkPixelSampler = sparkSampler(bitmap).onScreen(geometry.band, bitmap.width, bitmap.height)

    private fun sparkListY(
        y: Float,
        geometry: SparkListGeometry,
    ): Float = gameY(y.toDouble(), geometry.band, CanonicalScreen.width, CanonicalScreen.height).toFloat()

    /**
     * Reads every visible spark row of a spark list: OCR'd name, gold-star count, and the row
     * kind from its bar color - blue = stat, pink = aptitude, green = unique, grey = white skill.
     * The pixel work (bar classification, star sampling, the pure-white end-of-grid break) lives
     * in the shared probe layer so the fixture tests pin it; the OCR name and the name-based
     * termination stay here. Best-effort: an unreadable name is recorded as such rather than
     * dropped, so the record stays honest about what was on screen.
     */
    private fun readSparkRows(bitmap: Bitmap, geometry: SparkListGeometry = SPARKS_SCREEN_GEOMETRY): List<SparkRowFact> {
        if (bitmap.width < 1000 || bitmap.height < 1000) return emptyList()
        return nameSparkCells(bitmap, parseSparkRowCells(sparkListSampler(bitmap, geometry), geometry, bitmap.height), geometry)
    }

    /** OCR names onto parsed cells, applying the phantom-tail break. */
    private fun nameSparkCells(bitmap: Bitmap, cells: List<SparkRowCell>, geometry: SparkListGeometry): List<SparkRowFact> {
        val rows = mutableListOf<SparkRowFact>()
        for (cell in cells) {
            val region = intArrayOf(110, cell.rowY - 42, 650, 84).onScreen(geometry.band, bitmap.width, bitmap.height)
            val name =
                iu.performOCROnRegion(
                    bitmap,
                    region[0],
                    region[1],
                    region[2],
                    region[3],
                    useThreshold = false,
                    useGrayscale = true,
                    ocrEngine = "mlkit",
                    debugName = "${geometry.debugPrefix}${cell.index}",
                ).trim()
            // Every real spark shows at least 1 gold star. A starless, textless slot is past the
            // end of the list: the keep-set dialog shrink-wraps to the set size and its body is
            // not the pure white the grid break expects, so the slots below the real set used to
            // be recorded as phantom "unreadable" 0-star skill rows (53 of 165 kept-phase rows in
            // the corpus, always contiguous at the tail).
            if (cell.stars == 0 && name.isEmpty()) break
            val resolvedName = name.ifEmpty { SPARK_UNREADABLE_NAME }
            rows.add(SparkRowFact(resolvedName, cell.stars, cell.kind, resolveSparkWhiteClass(cell.kind, resolvedName)))
        }
        return rows
    }

    /** Race-vs-skill class of a white row from the packaged spark-name catalog; a name it cannot
     * place, or an unreadable one, stays unknown (handled conservatively by the keep policy). */
    private fun resolveSparkWhiteClass(kind: SparkRowKind, name: String): SparkWhiteClass? {
        if (kind != SparkRowKind.WHITE) return null
        val catalog = sparkNameCatalog
        return sparkWhiteClass(name, catalog?.let { c -> { n: String -> c.resolve(n, SparkRowKind.WHITE).sourceFamily } })
    }

    /** One parsed frame of a scrolled spark list read. */
    private data class SparkFrame(val rows: List<SparkRowFact>, val endMarkerSeen: Boolean)

    private fun readSparkFrame(bitmap: Bitmap, geometry: SparkListGeometry): SparkFrame? {
        if (bitmap.width < 1000 || bitmap.height < 1000) return null
        // A swipe does not settle on pixel-exact row multiples, so scrolled frames re-anchor
        // the grid on the detected band offset before parsing; the unscrolled first frame
        // measures within 3 px of the fixed grid (fixture-pinned), so this is a no-op there.
        val cells = parseSparkRowCellsAligned(sparkListSampler(bitmap, geometry), geometry, bitmap.height) ?: return null
        val rows = nameSparkCells(bitmap, cells, geometry)
        return SparkFrame(rows, sparkWindowShowsListEnd(geometry, cells.size, rows.size))
    }

    /**
     * Reads a COMPLETE spark list, scrolling as needed and merging overlapping frames by
     * content ([SparkScrollMerge]). Completion requires positive proof: the end-of-list marker
     * inside a frame, or two consecutive swipes that each moved nothing (identical parses around
     * both; one swipe can be dropped). A scrollbar thumb alone is never proof. Anything else terminates as a
     * typed partial result that must not authorize a spend or an automatic choice. The list is
     * scrolled back to the top afterwards (the pager must only be paged from the top, and a
     * later Confirm must commit the page as the game presents it).
     */
    private fun readCompleteSparkSet(
        geometry: SparkListGeometry,
        label: String,
        maxScrolls: Int = SPARK_SCAN_MAX_SCROLLS,
        budgetMs: Long = SPARK_SCAN_BUDGET_MS,
    ): SparkSetReading {
        val startMs = System.currentTimeMillis()
        var merged = listOf<SparkRowFact>()
        var previousRows: List<SparkRowFact>? = null
        var scrolls = 0
        var sameFrameRetries = 0
        var sameFrameRecoveries = 0
        var unchangedRun = 0
        var confirmationSwipes = 0
        var result: SparkSetReading? = null

        fun swipeListForward() {
            scrolls++
            val startY = sparkListY(1100f, geometry)
            OwnUiForeground.waitForGame()
            gestureUtils.swipeCanonical(SPARK_LIST_SCROLL_X, startY, SPARK_LIST_SCROLL_X, startY - geometry.rowPitch * 4f, duration = 900L)
            waitSafe(1.0)
        }

        // The frame after a swipe matched the one before it: the list ended or the swipe was dropped.
        fun endOrConfirmUnchanged() {
            if (SparkScrollMerge.listEnded(unchangedRun)) {
                result = SparkSetReading(merged, SparkScanTermination.COMPLETE_NO_PROGRESS, scrolls, sameFrameRetries, sameFrameRecoveries)
            } else if (scrolls >= maxScrolls || System.currentTimeMillis() - startMs > budgetMs) {
                result = SparkSetReading(merged, SparkScanTermination.TIMED_OUT_PARTIAL, scrolls, sameFrameRetries, sameFrameRecoveries)
            } else {
                confirmationSwipes++
                swipeListForward()
            }
        }
        while (result == null) {
            // A user Stop or queue-stop mid-scan: bail as a partial read (never complete) so the
            // caller keeps the original set. A hard interrupt throws out of waitSafe below and is
            // handled by the FSM; this covers the soft-stop flags waitSafe only returns on.
            if (!BotService.isRunning || StartModule.queueStopRequested) {
                result = SparkSetReading(merged, if (merged.isEmpty()) SparkScanTermination.FAILED else SparkScanTermination.TIMED_OUT_PARTIAL, scrolls, sameFrameRetries, sameFrameRecoveries)
                break
            }
            var frame = readSparkFrame(iu.getSourceBitmap(), geometry)
            if ((frame == null || frame.rows.isEmpty()) && merged.isNotEmpty()) {
                // A mid-settle capture can miss the grid entirely; one extra settle beat before
                // declaring the scan partial.
                waitSafe(1.0)
                frame = readSparkFrame(iu.getSourceBitmap(), geometry)
            }
            if (frame == null || frame.rows.isEmpty()) {
                result =
                    if (merged.isEmpty()) {
                        SparkSetReading(emptyList(), SparkScanTermination.FAILED, scrolls, sameFrameRetries, sameFrameRecoveries)
                    } else {
                        SparkSetReading(merged, SparkScanTermination.TIMED_OUT_PARTIAL, scrolls, sameFrameRetries, sameFrameRecoveries)
                    }
                break
            }
            // No-progress is checked BEFORE the merge: post-swipe frames identical to the pre-swipe
            // frame after two swipes in a row prove the list cannot move (it is at its bottom),
            // regardless of whether the frame's rows are repetitive enough to make the content merge
            // ambiguous. Checking it here keeps a bottom-of-list of look-alike whites a COMPLETE read
            // rather than letting the hardened (ambiguity-refusing) merge downgrade it to ALIGNMENT_FAILED.
            val runBeforeSwipe = unchangedRun
            unchangedRun = SparkScrollMerge.unchangedSwipeRun(previousRows, frame.rows, unchangedRun)
            if (unchangedRun > 0) {
                endOrConfirmUnchanged()
                continue
            }
            var mergedNext = SparkScrollMerge.merge(merged, frame.rows)
            if (mergedNext == null) {
                // The post-swipe capture lands ~1s after a 900ms swipe that clamps against the
                // bottom bumper, so it can be taken mid-rubber-band-bounce: rows straddle the
                // crop grid and read as damaged-but-readable ("rs Climax Scenario", or one crop
                // spanning two text lines), which the exact-match stitch reports as no overlap.
                // Every known cause is a single-frame transient, so the frame gets ONE fresh
                // capture at this same scroll position before the scan is written off. The merge
                // rules themselves are untouched: only the evidence gets a second chance.
                sameFrameRetries++
                waitSafe(SPARK_MERGE_RETRY_SETTLE_SECONDS)
                if (!BotService.isRunning || StartModule.queueStopRequested) {
                    result = SparkSetReading(merged, SparkScanTermination.TIMED_OUT_PARTIAL, scrolls, sameFrameRetries, sameFrameRecoveries)
                    break
                }
                val retryFrame = readSparkFrame(iu.getSourceBitmap(), geometry)
                if (retryFrame != null && retryFrame.rows.isNotEmpty()) {
                    // The re-read replaces the transient capture as this swipe's evidence, so it
                    // extends the run the earlier swipes built instead of the one it just reset.
                    unchangedRun = SparkScrollMerge.unchangedSwipeRun(previousRows, retryFrame.rows, runBeforeSwipe)
                    if (unchangedRun > 0) {
                        // The settled frame shows the list did not move: a normal bottom-of-list
                        // completion once confirmed, not a failed stitch.
                        endOrConfirmUnchanged()
                        continue
                    }
                    val retryMerge = SparkScrollMerge.merge(merged, retryFrame.rows)
                    if (retryMerge != null) {
                        sameFrameRecoveries++
                        MessageLog.i(TAG, "[SPARKS] Same-position re-read recovered the stitch at scroll $scrolls ($label).")
                        mergedNext = retryMerge
                        frame = retryFrame
                    }
                }
                if (mergedNext == null) {
                    logSparkMergeRefusal(label, scrolls, merged, frame.rows)
                    result = SparkSetReading(merged, SparkScanTermination.ALIGNMENT_FAILED, scrolls, sameFrameRetries, sameFrameRecoveries)
                    break
                }
            }
            merged = mergedNext
            if (frame.endMarkerSeen) {
                result = SparkSetReading(merged, SparkScanTermination.COMPLETE_END_MARKER, scrolls, sameFrameRetries, sameFrameRecoveries)
                break
            }
            if (scrolls >= maxScrolls || System.currentTimeMillis() - startMs > budgetMs) {
                result = SparkSetReading(merged, SparkScanTermination.TIMED_OUT_PARTIAL, scrolls, sameFrameRetries, sameFrameRecoveries)
                break
            }
            previousRows = frame.rows
            swipeListForward()
        }
        if (scrolls > 0) {
            restoreSparkListTop(geometry, merged.firstOrNull(), scrolls)
        }
        MessageLog.i(
            TAG,
            "[SPARKS] Scan ($label): ${result!!.rows.size} rows, ${result.termination.name}, $scrolls scroll(s), " +
                "$confirmationSwipes confirmation swipe(s), ${result.unreadableRowCount} unreadable name(s), " +
                "$sameFrameRetries same-position retry(ies), $sameFrameRecoveries recovered.",
        )
        return result
    }

    /** Dumps the two row lists a refused stitch could not reconcile. Without this the failure
     * left nothing behind, so which field disagreed was unrecoverable after the fact (the
     * 2026-08-04 halt). Log-only. */
    private fun logSparkMergeRefusal(
        label: String,
        scrolls: Int,
        merged: List<SparkRowFact>,
        frameRows: List<SparkRowFact>,
    ) {
        fun render(rows: List<SparkRowFact>) = rows.joinToString(" | ") { "\"${it.name}\" ${it.stars}* ${it.kind}" }
        MessageLog.w(
            TAG,
            "[SPARKS] Stitch refused after the same-position re-read ($label, scroll $scrolls). " +
                "Merged so far (${merged.size}): ${render(merged)}",
        )
        MessageLog.w(TAG, "[SPARKS] Stitch refused: incoming frame (${frameRows.size}): ${render(frameRows)}")
    }

    /** Scrolls a spark list back to its top and verifies the first merged row is visible again.
     * Best-effort: a failed restore is logged, and the callers re-resolve the screen before
     * acting anyway. */
    private fun restoreSparkListTop(geometry: SparkListGeometry, expectedFirst: SparkRowFact?, scrollsUsed: Int) {
        repeat(scrollsUsed + 1) {
            val startY = sparkListY(700f, geometry)
            OwnUiForeground.waitForGame()
            gestureUtils.swipeCanonical(SPARK_LIST_SCROLL_X, startY, SPARK_LIST_SCROLL_X, startY + geometry.rowPitch * 4f, duration = 900L)
            waitSafe(0.8)
        }
        val frame = readSparkFrame(iu.getSourceBitmap(), geometry)
        val first = frame?.rows?.firstOrNull()
        if (expectedFirst == null || first == null || first.kind != expectedFirst.kind || first.stars != expectedFirst.stars) {
            MessageLog.w(TAG, "[SPARKS] List top not verified after restore (saw ${first?.kind}/${first?.stars} vs ${expectedFirst?.kind}/${expectedFirst?.stars}).")
        }
    }

    /**
     * Logs one greppable `[SPARKS]` line for a read spark set and appends a type="sparks"
     * record to the outcome corpus. The career's own outcome record precedes it in the same file
     * and the trainee snapshot makes the record self-contained. [phase] is "original" for the
     * set the career rolled, "rerolled" for the redraw after a 30 TP spend, "kept" for the set
     * that survives. The reroll transaction's identity fields ride along additively (older
     * records without them stay readable, and the base schema is untouched).
     */
    private fun recordSparkRows(rows: List<SparkRowFact>, phase: String, reading: SparkSetReading? = null) {
        if (rows.isEmpty()) {
            MessageLog.w(TAG, "[SPARKS] Could not read any spark rows ($phase set) - geometry drift or a mid-transition frame.")
            return
        }
        MessageLog.i(TAG, "[SPARKS] ${phase.replaceFirstChar { it.uppercase() }} set: " + rows.joinToString(" | ") { "${it.name} ${it.stars}-star (${it.kind.wire})" })
        if (phase == "kept") {
            val tx = SparkRerollGate.transaction
            StartModule.lastCareerEndSparks = CareerEndSparks(StartModule.lastCareerEndSeq, rows.map(::keptSpark), sparksNoteFor(tx?.rerolledRead != null, tx?.winner))
        }
        runCatching {
            val record = JSONObject()
            record.put("type", "sparks")
            record.put("ts", System.currentTimeMillis())
            StartModule.lastCareerEndTrainee?.let { record.put("trainee", it) }
            // Direct arm attribution (same snapshot as this career's outcome record). Omitted when the
            // snapshot is absent (first career of the session / debug-mode direct invocation) so the
            // analyzer falls back to the positional join rather than reading a wrong field.
            StartModule.lastCareerEndScenario?.let { record.put("scenario", it) }
            StartModule.lastCareerEndFp?.let { record.put("fp", it) }
            record.put("phase", phase)
            record.put("rows", sparkRowsJson(rows))
            reading?.let {
                record.put("scan", it.termination.name)
                record.put("scan_complete", it.complete)
            }
            SparkRerollGate.transaction?.let { tx ->
                tx.careerToken?.let { record.put("career", it) }
                record.put("tx", tx.careerNonce)
            }
            OutcomeCorpus.append(context, record)
        }.onFailure {
            MessageLog.w(TAG, "[SPARKS] Failed to append the sparks record: $it")
        }
    }

    /** Reads the rows off [bitmap] and records them; the pre-chooser call shape kept for the
     * visible-window paths (reroll off, keep-set dialog). */
    private fun recordSparkSet(bitmap: Bitmap, phase: String, geometry: SparkListGeometry = SPARKS_SCREEN_GEOMETRY) {
        recordSparkRows(readSparkRows(bitmap, geometry), phase)
    }

    /**
     * Handles the "Restore TP?" confirmation.
     *
     * Default: decline and end the queue gracefully - restoring spends resources, and that
     * decision belongs to the user. With the opt-in `runQueue.enableTpRestoreWithItems`
     * setting, the flow the user specified runs instead: Restore -> pick a row off the item
     * ladder (Toughness 30, then Star Fruit, then Carats while `runQueue.allowCaratsForTpRestore`
     * is on) -> quantity -> OK -> Close -> resume the career start. Every rung Max-fills to the
     * cap (an Event Boost career costs 60 TP, more than one use covers, and fewer restore
     * round-trips means fewer chances for the flow to break). Total Carat spend tracks TP
     * consumed either way; Max just batches it - per the maintainer's explicit request
     * 2026-07-03. With Carats turned off, a picker with only Carats left stops the queue with
     * [TP_RESTORE_CARATS_NOT_ALLOWED_REASON].
     */
    private fun handleTpRestoreDialog(): TransitionResult {
        careerStartTapped = false
        val restoreWithItems = SettingsHelper.getBooleanSetting("runQueue", "enableTpRestoreWithItems", false)
        val declineResult = {
            ButtonNo.click(iu)
            waitSafe(1.0)
            TransitionResult.Failed(
                reason = "Out of TP: the game needs more Training Points to start another career playthrough. The restore prompt was declined.",
                transition = "PRE_RUN_CONFIRMATION -> TP_RESTORE_DIALOG",
                isRecoverable = false,
                recommendedAction = "TP regenerates over time - restart the queue later, restore TP manually, or enable \"Restore TP with items\" in the Run Queue settings. All completed runs are saved.",
                reasonKey = "TP_EMPTY",
            )
        }

        if (!restoreWithItems) {
            MessageLog.w(TAG, "[NAV] Out of TP for another career playthrough. Declining the restore prompt and ending the queue (item restore is disabled).")
            return declineResult()
        }
        if (tpRestoresThisSession >= maxTpRestoresThisSession) {
            // Do NOT reuse declineResult() here: its reason recommends enabling item restore,
            // which on this branch is already enabled - the cap is the cause, and the persisted
            // failure has to say so or triage chases the wrong setting.
            MessageLog.w(TAG, "[NAV] TP restore session cap reached ($tpRestoresThisSession/$maxTpRestoresThisSession this session). Declining and ending the queue.")
            ButtonNo.click(iu)
            waitSafe(1.0)
            return TransitionResult.Failed(
                reason = tpRestoreCapReachedReason(tpRestoresThisSession, maxTpRestoresThisSession),
                transition = "PRE_RUN_CONFIRMATION -> TP_RESTORE_DIALOG",
                isRecoverable = false,
                recommendedAction =
                    "Press Start to begin a fresh bot session - the restore budget re-arms and the queue can be run again. " +
                        "If a legitimately configured queue hit this cap, report it: the budget scales with the configured run count and should not run out.",
                reasonKey = "TP_RESTORE_CAP",
            )
        }

        val noLocation = ButtonNo.find(iu).first
        if (noLocation == null) {
            // Dialog state shifted between detection and handling - re-detect next tick.
            return TransitionResult.Continue
        }

        MessageLog.i(TAG, "[NAV] Out of TP. Restoring with items per the enabled setting...")
        return when (driveTpRestorePicker(noLocation.x, noLocation.y, purpose = "launch")) {
            TpRestoreOutcome.RESTORED -> {
                MessageLog.i(TAG, "[NAV] Resuming the career start.")
                TransitionResult.Continue
            }
            TpRestoreOutcome.NO_ROW ->
                TransitionResult.Failed(
                    reason = "TP restore was enabled but no usable row (Toughness 30, Star Fruit, or Carats) was found in the Recover TP picker.",
                    transition = "TP_RESTORE_DIALOG -> RECOVER_TP_PICKER",
                    isRecoverable = false,
                    recommendedAction = "Restore TP manually, then restart the queue. All completed runs are saved.",
                    reasonKey = "TP_NO_RESTORE_ITEM",
                )
            TpRestoreOutcome.CARATS_NOT_ALLOWED ->
                TransitionResult.Failed(
                    reason = TP_RESTORE_CARATS_NOT_ALLOWED_REASON,
                    transition = "TP_RESTORE_DIALOG -> RECOVER_TP_PICKER",
                    isRecoverable = false,
                    recommendedAction =
                        "Restock Toughness 30 or Star Fruit, restore TP manually, or turn on \"Allow Carats for TP Restore\" in the Run Queue settings, then restart the queue. " +
                            "All completed runs are saved.",
                    reasonKey = "TP_CARATS_NOT_ALLOWED",
                )
            // Quantity popup never presented OK - leave the screen up and re-detect next tick.
            TpRestoreOutcome.NO_QUANTITY_OK -> TransitionResult.Continue
        }
    }

    /** Outcome of driving the Recover TP picker (see [driveTpRestorePicker]). */
    private enum class TpRestoreOutcome { RESTORED, NO_ROW, CARATS_NOT_ALLOWED, NO_QUANTITY_OK }

    /**
     * Drives the item-based TP restore from the "Restore TP?" dialog through the Recover TP
     * picker: Restore -> item ladder -> Use -> Max-fill quantity -> OK -> Close. Shared by the
     * career-start restore and the spark reroll's TP-short path - both spend the same items
     * against the same per-session cap. [anchorX]/[anchorY] locate the dialog's No button; the
     * Restore button sits at a fixed offset to its right. NO_ROW and CARATS_NOT_ALLOWED close the
     * picker before returning; NO_QUANTITY_OK leaves the screen as-is for the caller to re-detect.
     */
    private fun driveTpRestorePicker(anchorX: Double, anchorY: Double, purpose: String): TpRestoreOutcome {
        CoordinateTap.tap(gestureUtils, anchorX + TP_RESTORE_FROM_NO_DX, anchorY, "tp_restore_button")
        waitSafe(1.5)

        // Rows shift up as stocks empty - the game hides depleted item rows outright - so each
        // rung is anchored by its own template, never by row position. With Carats turned off the
        // Carats row is not even located, so it can never be tapped.
        val allowCarats = SettingsHelper.getBooleanSetting("runQueue", "allowCaratsForTpRestore", true)
        val drinkLocation = IconTpDrink.find(iu).first
        val starFruitLocation = if (drinkLocation == null) IconTpStarFruit.find(iu).first else null
        val caratsLocation = if (allowCarats && drinkLocation == null && starFruitLocation == null) IconTpCarats.find(iu).first else null
        val item =
            when (val choice = chooseTpRestoreRow(drinkLocation != null, starFruitLocation != null, allowCarats, caratsLocation != null)) {
                is TpRestoreRowChoice.Use -> choice.item
                TpRestoreRowChoice.CaratsNotAllowed -> {
                    MessageLog.w(TAG, "[NAV] No Toughness 30 or Star Fruit stock left and Carats are not allowed. Closing the Recover TP picker without spending.")
                    closeRecoverTpPicker()
                    return TpRestoreOutcome.CARATS_NOT_ALLOWED
                }
                TpRestoreRowChoice.NoRow -> {
                    MessageLog.w(TAG, "[NAV] No restore row found in the Recover TP picker (Toughness 30, Star Fruit, or Carats). Closing it.")
                    closeRecoverTpPicker()
                    return TpRestoreOutcome.NO_ROW
                }
            }
        val rowLocation = drinkLocation ?: starFruitLocation ?: caratsLocation ?: return TpRestoreOutcome.NO_ROW
        if (item == TpRestoreItem.CARATS) {
            MessageLog.w(TAG, "[NAV] No Toughness 30 or Star Fruit stock left. Max-filling TP with Carats (allowed by the Carats setting).")
        }

        pendingTpRestoreItem = item
        CoordinateTap.tap(gestureUtils, rowLocation.x + TP_USE_FROM_DRINK_DX, rowLocation.y + TP_USE_FROM_DRINK_DY, "tp_use_button")
        waitSafe(1.2)

        val quantityGen = OwnUiForeground.generation()
        val okLocation = ButtonOk.find(iu).first
        if (okLocation == null) {
            MessageLog.w(TAG, "[NAV] Quantity dialog OK button not found after Use. Re-detecting...")
            return TpRestoreOutcome.NO_QUANTITY_OK
        }
        // Fill TP to the cap with Max rather than a single +30. A normal career costs 30 TP,
        // but an Event Boost (TP Usage x2) career costs 60 - more than one use covers - and
        // Max-filling means fewer restore round-trips across a long unattended chain.
        // Max not found: fall back to a single +30 via the plus button above OK.
        if (!ButtonMax.click(iu, expectedGeneration = quantityGen)) {
            if (!CoordinateTap.shouldAllowCoordinateFallback(quantityGen)) {
                if (OwnUiForeground.resumed) OwnUiForeground.waitForGame()
                return TpRestoreOutcome.NO_QUANTITY_OK
            }
            MessageLog.w(TAG, "[NAV] Max button not found on the TP quantity popup; falling back to a single +30 use.")
            CoordinateTap.tapIfForegroundUnchanged(
                gestureUtils,
                okLocation.x + TP_PLUS_FROM_OK_DX,
                okLocation.y + TP_PLUS_FROM_OK_DY,
                "tp_plus_one",
                captureGeneration = quantityGen,
            ) ?: return TpRestoreOutcome.NO_QUANTITY_OK
        }
        waitSafe(0.6)
        ButtonOk.click(iu)
        waitSafe(1.2)
        // The Max/OK clicks above can silently no-op (dead gesture dispatch, or the Carats
        // rung's quantity popup rendering slower than the item rungs' - seen live 2026-07-11
        // and again 2026-07-12, both times on the Carats rung's first attempt). Max is unique
        // to the quantity popup: still visible means nothing was spent. Retry the pair once in
        // place - the 07-12 failure completed cleanly when the recovery state re-drove it two
        // minutes later, but by then the reroll window was gone, so the retry has to happen here.
        if (ButtonMax.find(iu).first != null) {
            MessageLog.w(TAG, "[NAV] Recover TP quantity popup still open after Max+OK (${item.label}) - retrying the pair once.")
            waitSafe(1.5)
            ButtonMax.click(iu)
            waitSafe(0.6)
            ButtonOk.click(iu)
            waitSafe(1.2)
            if (ButtonMax.find(iu).first != null) {
                MessageLog.w(TAG, "[NAV] Recover TP quantity popup still open after the retry (${item.label}) - the restore did not go through. Re-detecting...")
                return TpRestoreOutcome.NO_QUANTITY_OK
            }
        }
        if (!ButtonClose.click(iu)) ButtonCloseDialog.click(iu)
        waitSafe(1.0)

        pendingTpRestoreItem = null
        tpRestoresThisSession++
        SessionTally.recordTpRestore(item.label, purpose)
        MessageLog.i(TAG, "[NAV] Restored TP with ${item.label} (restore $tpRestoresThisSession/$maxTpRestoresThisSession this session).")
        return TpRestoreOutcome.RESTORED
    }

    /** Closes the Recover TP picker list. It uses the wide list-dialog Close - the standard
     * variants left it open on screen when the no-row branch fired live (2026-07-03). */
    private fun closeRecoverTpPicker() {
        if (!ButtonCloseWide.click(iu) && !ButtonClose.click(iu)) ButtonCloseDialog.click(iu)
        waitSafe(1.0)
    }

    /**
     * RECOVER_TP_QUANTITY: the Recover TP quantity popup is up on its own - a dispatch death cut
     * a restore short mid-flow, or the queue was started cold on this screen. Finish the restore:
     * Max-fill, OK, verify the popup actually closed, then close the picker list behind it.
     * Honors the same settings and session cap as the item ladder. With Carats turned off, only a
     * popup the ladder opened for an item is finished; an unknown one may be for Carats, so it and
     * a Carats popup are cancelled, which spends nothing, and the next TP prompt re-runs the ladder.
     */
    private fun handleRecoverTpQuantity(): TransitionResult {
        val restoreWithItems = SettingsHelper.getBooleanSetting("runQueue", "enableTpRestoreWithItems", false)
        val allowCarats = SettingsHelper.getBooleanSetting("runQueue", "allowCaratsForTpRestore", true)
        val capReached = tpRestoresThisSession >= maxTpRestoresThisSession
        val pendingItem = pendingTpRestoreItem
        if (!mayFinishRecoverTpQuantity(restoreWithItems, capReached, allowCarats, pendingItem)) {
            val why =
                when {
                    !restoreWithItems -> "item restore is disabled"
                    capReached -> "the session restore cap is reached"
                    pendingItem == null -> "Carats are not allowed and it was not opened by this session's restore, so it may be for Carats"
                    else -> "Carats are not allowed and it is a Carats popup"
                }
            MessageLog.w(TAG, "[NAV] Recover TP quantity popup is up but $why. Cancelling it.")
            ButtonCancel.click(iu)
            waitSafe(1.0)
            if (!ButtonCloseWide.click(iu) && !ButtonClose.click(iu)) ButtonCloseDialog.click(iu)
            waitSafe(1.0)
            pendingTpRestoreItem = null
            return TransitionResult.Continue
        }
        if (!ButtonMax.click(iu)) {
            // Max is this state's own detection cue - a miss means the popup closed under us.
            return TransitionResult.Continue
        }
        waitSafe(0.6)
        ButtonOk.click(iu)
        waitSafe(1.2)
        if (ButtonMax.find(iu).first != null) {
            // Clicks are not landing. Keep re-detecting: the stuck-state counter force-rebinds
            // gesture dispatch partway through and this handler runs again with live taps.
            MessageLog.w(TAG, "[NAV] Recover TP quantity popup still open after Max+OK. Re-detecting...")
            return TransitionResult.Continue
        }
        waitSafe(0.5)
        if (!ButtonCloseWide.click(iu) && !ButtonClose.click(iu)) ButtonCloseDialog.click(iu)
        waitSafe(1.0)
        pendingTpRestoreItem = null
        tpRestoresThisSession++
        // The popup can outlive the picker that opened it, so the purpose is not known here.
        SessionTally.recordTpRestore(pendingItem?.label ?: "unknown", "unknown")
        MessageLog.i(TAG, "[NAV] Restored TP from the quantity popup (restore $tpRestoresThisSession/$maxTpRestoresThisSession this session).")
        return TransitionResult.Continue
    }

    /**
     * True when the post-career "Umamusume Details" summary card is up. OCR the centered title bar
     * (detailsTitleRegion) for "DETAIL" - the reliable positive signal isTraineeSelectScreen already
     * relies on, precisely because this card's big Close button does NOT dependably template-match.
     */

    /**
     * "Veteran Umamusume Max" popup: the veteran roster is full, so the game refuses to start a
     * career. Nothing the queue can do without deleting the user's completed umamusume (never
     * automated) - stop with a clear, actionable reason instead of looping on the popup's Close.
     */
    private fun handleVeteranUmamusumeMax(): TransitionResult =
        TransitionResult.Failed(
            reason = "Veteran Umamusume roster is full - the game will not start a new career until one is transferred or released.",
            transition = "SCENARIO_SELECT -> VETERAN_UMAMUSUME_MAX",
            isRecoverable = false,
            recommendedAction = "Open the Veteran Umamusume list in-game and transfer or release some, then restart the queue. All completed runs are saved.",
            reasonKey = "VETERAN_ROSTER_FULL",
        )

    private fun isUmamusumeDetailsScreen(bitmap: Bitmap): Boolean {
        val band = scaleDetailsTitleBand(bitmap.width, bitmap.height)
        return isUmamusumeDetailsTitle(
            readFast = {
                iu.performOCROnRegion(
                    bitmap,
                    (bitmap.width * detailsTitleRegion[0]).toInt(),
                    gameY((1920 * detailsTitleRegion[1]).toDouble(), ScreenBand.MIDDLE, bitmap.width, bitmap.height).toInt(),
                    (bitmap.width * detailsTitleRegion[2]).toInt(),
                    (bitmap.height * detailsTitleRegion[3]).toInt(),
                    useThreshold = false,
                    useGrayscale = true,
                    scale = 2.0,
                    debugName = "nav_postrun_details_title",
                )
            },
            readThresholdGrayscaleBand = {
                iu.performOCROnRegion(
                    bitmap,
                    band.x,
                    band.y,
                    band.w,
                    band.h,
                    useThreshold = true,
                    useGrayscale = true,
                    debugName = "nav_postrun_details_title_band_thresh",
                )
            },
            readMlKitBand = {
                iu.performOCROnRegion(
                    bitmap,
                    band.x,
                    band.y,
                    band.w,
                    band.h,
                    useThreshold = false,
                    useGrayscale = false,
                    ocrEngine = "mlkit",
                    debugName = "nav_postrun_details_title_band_mlkit",
                )
            },
        )
    }

    /**
     * True when the post-career "Rewards Collected" dialog is up.
     *
     * Title OCR rather than a template, for the same reason [isUmamusumeDetailsScreen] uses it: the
     * dialog's own Close button is what the standard templates cannot match, so the button is no
     * use as the identifying feature.
     */
    private fun isRewardsCollectedDialog(bitmap: Bitmap): Boolean {
        val title =
            try {
                iu.performOCROnRegion(
                    bitmap,
                    (bitmap.width * rewardsTitleRegion[0]).toInt(),
                    (bitmap.height * rewardsTitleRegion[1]).toInt(),
                    (bitmap.width * rewardsTitleRegion[2]).toInt(),
                    (bitmap.height * rewardsTitleRegion[3]).toInt(),
                    useThreshold = false,
                    useGrayscale = true,
                    scale = 2.0,
                    debugName = "nav_rewards_collected_title",
                )
            } catch (e: InterruptedException) {
                throw e
            } catch (_: Exception) {
                ""
            }
        val upper = title.uppercase()
        return upper.contains("REWARD") && upper.contains("COLLECT")
    }

    /**
     * True when the current frame is the "Choose Career Mode" screen a story event inserts between
     * Scenario Select and Trainee Select (Normal Mode vs the event's own mode, with a Confirm). Read
     * from the top title band (the same band the Rewards Collected title uses, NOT the mid-screen
     * roster header) where the green "Choose Career Mode" header sits; that phrase the Trainee Select
     * ("Trainee Select") and Scenario Select headers never carry. First seen 2026-08-19 with the
     * Trainer Aptitude Test event, where it halted the queue one screen before Trainee Select.
     */
    private fun isChooseCareerModeScreen(bitmap: Bitmap): Boolean {
        val title =
            try {
                iu.performOCROnRegion(
                    bitmap,
                    (bitmap.width * rewardsTitleRegion[0]).toInt(),
                    (bitmap.height * rewardsTitleRegion[1]).toInt(),
                    (bitmap.width * rewardsTitleRegion[2]).toInt(),
                    (bitmap.height * rewardsTitleRegion[3]).toInt(),
                    useThreshold = false,
                    useGrayscale = true,
                    scale = 2.0,
                    debugName = "nav_choose_career_mode_title",
                )
            } catch (e: InterruptedException) {
                throw e
            } catch (_: Exception) {
                ""
            }
        val upper = title.uppercase()
        return upper.contains("CAREER") && upper.contains("MODE")
    }

    /**
     * True when the current frame is the event-period "REWARDS" points summary the game shows after
     * a career completes while a story event is running. A button-less tap-to-advance overlay
     * recognized OCR-free by its two full-width lime section-header bars (see [PostCareerScreenProbes]).
     */
    private fun isEventPointsRewardsScreen(bitmap: Bitmap): Boolean =
        PostCareerScreenProbes.isEventPointsRewardsSummary(
            SparkPixelSampler { x, y -> bitmap.getPixel(x, y) },
            bitmap.width,
            bitmap.height,
        )

    /**
     * Cold-start Trainee Select liveness expectation.
     *
     * The 2026-08-10 cold-start failure: from a popup-heavy Home a pre-career scenario/event intro
     * Skip button was misread as CINEMATIC_INTRO and latched careerLaunchInitiated (now gated), which
     * disabled the roster/scenario detectors; the real Scenario Select and Trainee Select frames then
     * fell through to POST_RUN_RESULTS, whose ButtonNext tap advanced the game's sticky trainee. The
     * landed identity backstops stopped the wrong launch at Legacy Select, but the launch failed
     * rather than selecting the intended trainee.
     *
     * This is the liveness net. While the launch still owes a roster verification
     * ([rosterSelectionPending]), has entered the career-creation flow ([launchFlowEntered], i.e. past
     * Home so the between-run results Next is never suppressed), and has not started the career, a
     * POST_RUN_RESULTS is treated as a churn-misread roster/scenario: settle, recapture a FRESH frame,
     * and re-probe the existing roster/scenario detectors. If either is now recognized, run its handler
     * directly on the settled frame (existing target verification still governs a Trainee Select). The
     * generic Next is never tapped during this window; on repeated failure to recognize the roster it
     * fails closed with a structured diagnostic rather than consume the selection boundary. The landed
     * Legacy/Support-Deck/Pre-Run identity backstops remain the ultimate net.
     *
     * @return a [TransitionResult] to short-circuit handlePostRunResults, or null when the expectation
     *   is not active (normal post-run handling proceeds unchanged).
     */
    private fun rosterLivenessExpectation(): TransitionResult? {
        if (!RosterLivenessPolicy.expectationActive(launchFlowEntered, rosterSelectionPending, careerLaunchInitiated)) return null

        waitSafe(ROSTER_EXPECT_SETTLE_SECONDS)
        val fresh = iu.getSourceBitmap()
        if (isTraineeSelectScreen(fresh)) {
            MessageLog.i(TAG, "[NAV] [EXPECT_TRAINEE] Re-probe recognized Trainee Select on a settled frame; handling the roster instead of tapping the generic Next.")
            rosterExpectationReprobes = 0
            return handleTraineeSelectScreen()
        }
        if (LabelScenarioSelectHeader.check(iu, sourceBitmap = fresh)) {
            MessageLog.i(TAG, "[NAV] [EXPECT_TRAINEE] Re-probe recognized Scenario Select on a settled frame; handling it instead of tapping the generic Next.")
            rosterExpectationReprobes = 0
            return handleScenarioSelect()
        }

        // Neither the roster nor Scenario Select is on the settled frame. This counts toward the
        // bounded timeout so nothing (benign-popup churn included) can avoid fail-closed forever.
        rosterExpectationReprobes++
        val label = if (singleRunTraineeTarget.isNotBlank()) "'$singleRunTraineeTarget'" else "the rotation trainee"
        if (RosterLivenessPolicy.expectationTimedOut(rosterExpectationReprobes, MAX_ROSTER_EXPECTATION_REPROBES)) {
            return TransitionResult.Failed(
                reason = "Expected Trainee Select after entering the launch flow (target $label) but the roster was not recognized within $MAX_ROSTER_EXPECTATION_REPROBES settled re-probes. Refusing to advance the game's sticky trainee via the generic Next.",
                transition = "POST_RUN_RESULTS -> TRAINEE_SELECT_SCREEN",
                recommendedAction = "Ensure the game opens Trainee Select for a new career (clear any blocking popup), or select the trainee manually and restart the queue.",
            )
        }
        // Source-proven benign-popup allowlist. A Home-level popup can appear after the first Home
        // classification and obscure the roster / Career button; if it reads as POST_RUN_RESULTS the
        // expectation would otherwise suppress ALL handling and fail closed. Close ONLY a popup with a
        // positive, roster-disjoint signature via its dedicated control - NEVER the generic
        // Next/OK/Confirm/Close cascade - so the next iteration re-probes the roster on a clean frame.
        //
        // Rewards Collected is the only source-proven case: its title OCR (REWARD + COLLECT, see
        // isRewardsCollectedDialog) is a signature the Trainee Select ("Trainee Select") and Scenario
        // Select headers never carry, and its geometry Close is a pure dismissal (the rewards are
        // already granted; it selects nothing, spends nothing, and cannot start a career or advance a
        // trainee/scenario). It runs on the FRESH settled frame captured above, is gated on that title
        // so the tap can never fire on the roster, keeps rosterSelectionPending true, and marks no
        // verification and no career-launched latch. It counts toward the timeout above, so a popup
        // that never clears still fails closed. SkillList / Umamusume Details / Complete Career are
        // career-end artifacts that precede Home and cannot occur in this window - they stay in the
        // legacy handler below the hook.
        // A running story event inserts a "Choose Career Mode" screen (Normal Mode vs the event's own
        // mode) between Scenario Select and Trainee Select. It carries a Confirm button so it reads as
        // POST_RUN_RESULTS, but the roster expectation suppresses the generic Confirm and would time out
        // here (2026-08-19, Trainer Aptitude Test event). Positively identified by its header, so its
        // Confirm is the mode-select confirm, not the trainee-advancing Next; confirm the default Normal
        // Mode to reach Trainee Select. This selects nothing about the trainee and keeps the roster
        // obligation pending, and it counts toward the timeout above so a screen that never clears still
        // fails closed.
        if (isChooseCareerModeScreen(fresh)) {
            MessageLog.i(TAG, "[NAV] [EXPECT_TRAINEE] \"Choose Career Mode\" event screen in the roster window; confirming the default (Normal Mode) to reach Trainee Select (attempt $rosterExpectationReprobes/$MAX_ROSTER_EXPECTATION_REPROBES).")
            CoordinateTap.tap(
                gestureUtils,
                (fresh.width * chooseCareerModeConfirmFraction[0]).toDouble(),
                (fresh.height * chooseCareerModeConfirmFraction[1]).toDouble(),
                "expect_trainee_choose_career_mode_confirm",
            )
            waitSafe(1.5)
            return TransitionResult.Continue
        }
        if (isRewardsCollectedDialog(fresh)) {
            MessageLog.i(TAG, "[NAV] [EXPECT_TRAINEE] Benign Rewards Collected popup in the roster window; closing by its dedicated geometry, roster obligation still pending (attempt $rosterExpectationReprobes/$MAX_ROSTER_EXPECTATION_REPROBES).")
            CoordinateTap.tap(
                gestureUtils,
                (fresh.width * rewardsCloseFraction[0]).toDouble(),
                (fresh.height * rewardsCloseFraction[1]).toDouble(),
                "expect_trainee_rewards_collected_close",
            )
            waitSafe(1.5)
            return TransitionResult.Continue
        }
        MessageLog.i(TAG, "[NAV] [EXPECT_TRAINEE] POST_RUN_RESULTS during the trainee-selection window; suppressing the generic Next and re-probing the roster (attempt $rosterExpectationReprobes/$MAX_ROSTER_EXPECTATION_REPROBES).")
        return TransitionResult.Continue
    }

    /**
     * MID_CAREER_SKILL_SCREEN: an active career's Skill List (Full Stats + Log). Marks this
     * navigation as resuming an in-flight career, resets any pending picks, backs out to the
     * training menu, and confirms the exit dialog if Back still raised it.
     */
    private fun handleMidCareerSkillScreen(): TransitionResult =
        stepMidCareerSkillScreen(
            followsFinishedCareer = followsFinishedCareer,
            newCareerLaunched = newCareerLaunched,
            refuseUnfinishedCareerOnColdStart = refuseUnfinishedCareerOnColdStart,
            realCareerLaunched = hasRealCareerLaunch(),
            onCareerNotFinished = { careerNotFinished("MID_CAREER_SKILL_SCREEN -> (the career is still in progress)") },
            onCareerResumedInFlight = {
                careerResumed = true
                rosterSelectionPending = false
            },
            exitSkillList = {
                val bitmap = iu.getSourceBitmap()
                val stillMidCareerSkillList =
                    isVerifiedSkillListHandlerFrame(
                        hasFullStats = ButtonSkillListFullStats.check(iu, sourceBitmap = bitmap),
                        hasDialogBanner = DialogUtils.check(iu, sourceBitmap = bitmap),
                        hasSkillPointsLabel = true,
                        requireSkillPointsLabel = false,
                    ) && ButtonLog.check(iu, sourceBitmap = bitmap)
                if (!stillMidCareerSkillList) {
                    MessageLog.w(TAG, "[NAV] Mid-career Skill List changed or became covered before exit; re-detecting without tapping Reset or Back.")
                    waitSafe(0.5)
                    TransitionResult.Continue
                } else {
                    MessageLog.i(TAG, "[NAV] Mid-career Skill List detected; resetting pending picks and backing out to the training menu.")
                    val exited =
                        executeSkillListExit(
                            isStopped = ::isGestureAborted,
                            clickReset = { ButtonReset.click(iu, sourceBitmap = bitmap) },
                            waitAfterReset = { waitSafe(0.5) },
                            clickBack = { ButtonBack.click(iu) },
                            waitAfterBack = { waitSafe(1.0) },
                            confirmExitDialog = { confirmSkillListExitDialogIfPresent() },
                            waitAfterConfirm = { waitSafe(0.5) },
                            onBackFailed = {
                                MessageLog.w(TAG, "[NAV] ButtonBack click failed on mid-career Skill List; re-detecting without pressing Confirm.")
                            },
                        )
                    if (!exited) {
                        MessageLog.w(TAG, "[NAV] Mid-career Skill List exit did not complete; re-detecting.")
                    }
                    TransitionResult.Continue
                }
            },
        )

    /**
     * Confirms the Skill List exit dialog ("Confirm", OK + Cancel) only immediately after this
     * navigator just pressed Back on a verified Skill List screen, so unconfirmed picks or unspent
     * SP never trap Back -> Confirm -> Cancel -> SkillList in an oscillation loop.
     */
    private fun confirmSkillListExitDialogIfPresent(): SkillListExitConfirmResult {
        var captureGen = 0L
        return confirmValidatedSkillListExitResult(
            isStopped = ::isGestureAborted,
            capture = {
                captureGen = com.steve1316.uma_android_automation.bot.OwnUiForeground.generation()
                iu.getSourceBitmap()
            },
            inspect = { postBackBitmap ->
                val bannerUp = DialogUtils.check(iu, sourceBitmap = postBackBitmap)
                val title =
                    if (bannerUp) {
                        try {
                            DialogUtils.getTitle(iu, postBackBitmap, logOnMiss = false)
                        } catch (e: InterruptedException) {
                            throw e
                        } catch (_: Exception) {
                            null
                        }
                    } else {
                        null
                    }
                SkillListExitDialogRead(
                    bannerVisible = bannerUp,
                    dialogTitle = title,
                    hasOk = bannerUp && ButtonOk.check(iu, sourceBitmap = postBackBitmap),
                    hasCancel = bannerUp && ButtonCancel.check(iu, sourceBitmap = postBackBitmap),
                )
            },
            clickOk = { validatedBitmap ->
                MessageLog.i(TAG, "[NAV] Skill List exit confirmation ('Confirm') appeared after Back; clicking OK to exit without buying skills.")
                ButtonOk.clickValidated(
                    imageUtils = iu,
                    sourceBitmap = validatedBitmap,
                    isStopped = ::isGestureAborted,
                    expectedGeneration = captureGen,
                )
            },
        )
    }

    private fun handlePostRunOrCareerEndSkillList(
        bitmap: Bitmap = iu.getSourceBitmap(),
        hasLog: Boolean = ButtonLog.check(iu, sourceBitmap = bitmap),
        sourceStateName: String,
    ): TransitionResult {
        val verifiedSkillList =
            isVerifiedSkillListHandlerFrame(
                hasFullStats = ButtonSkillListFullStats.check(iu, sourceBitmap = bitmap),
                hasDialogBanner = DialogUtils.check(iu, sourceBitmap = bitmap),
                hasSkillPointsLabel =
                    LabelSkillListScreenSkillPoints.check(iu, sourceBitmap = bitmap, confidence = 0.60) ||
                        LabelSkillListScreenSkillPointsV2.check(iu, sourceBitmap = bitmap, confidence = 0.60),
                requireSkillPointsLabel = sourceStateName == "CAREER_END_SKILL_SCREEN",
            )
        if (!verifiedSkillList) {
            MessageLog.w(TAG, "[NAV] SkillList frame changed or became covered before $sourceStateName handler ran; re-detecting without tapping Reset or Back.")
            waitSafe(0.5)
            return TransitionResult.Continue
        }
        when (classifyPostRunSkillList(finalizeToHomeMode, followsFinishedCareer, hasLog, newCareerLaunched = newCareerLaunched)) {
            PostRunSkillListAction.REFUSE_MISC_RECOVERY ->
                return TransitionResult.Failed(
                    reason = "Finalize-to-Home saw a Skill List screen during misc recovery; refusing to reset or exit a career skill list.",
                    transition = "$sourceStateName -> HOME_SCREEN (refused Skill List in misc recovery)",
                    isRecoverable = true,
                    recommendedAction = "Return to the Home screen before running Daily Races or Team Trials.",
                    reasonKey = STUCK_ON_SCREEN,
                )
            PostRunSkillListAction.REFUSE_UNFINISHED_CAREER_END_SKILL_LIST ->
                return TransitionResult.Failed(
                    reason = "Career-end skill purchase (Learn) screen detected: the careerComplete skill plan has not run for this career.",
                    transition = "$sourceStateName -> (refusing to reset or exit unfinished career-end Skill List)",
                    isRecoverable = true,
                    recommendedAction = "Start the bot while on this screen so the career-end skill plan can run before finishing the career.",
                    reasonKey = STUCK_ON_SCREEN,
                )
            PostRunSkillListAction.RECHECK_MID_CAREER_SKILL_LIST -> {
                MessageLog.w(TAG, "[NAV] Mid-career SkillList (Full Stats + Log) appeared during $sourceStateName; re-detecting without tapping Reset or Back.")
                waitSafe(0.5)
                return TransitionResult.Continue
            }
            PostRunSkillListAction.CAREER_NOT_FINISHED ->
                return careerNotFinished("$sourceStateName -> (mid-career Skill List after finished career)")
            PostRunSkillListAction.EXIT_LINGERING_POST_RUN_SKILL_LIST -> {
                finalizeBlockFailure("$sourceStateName -> SKILL_LIST_EXIT", opensDialog = false)?.let { return it }
            }
        }
        MessageLog.w(TAG, "[NAV] SkillList screen detected during $sourceStateName. Resetting pending picks and backing out via ButtonBack.")
        val exited =
            executeSkillListExit(
                isStopped = ::isGestureAborted,
                clickReset = { ButtonReset.click(iu, sourceBitmap = bitmap) },
                waitAfterReset = { waitSafe(0.5) },
                clickBack = { ButtonBack.click(iu) },
                onBackSucceeded = {
                    lastPostRunLabel = "skill_list_back"
                },
                waitAfterBack = { waitSafe(1.0) },
                confirmExitDialog = { confirmSkillListExitDialogIfPresent() },
                waitAfterConfirm = { waitSafe(0.5) },
                onBackFailed = {
                    MessageLog.w(TAG, "[NAV] ButtonBack click failed on SkillList screen; re-detecting without pressing Confirm on a stale capture.")
                },
            )
        if (!exited) {
            MessageLog.w(TAG, "[NAV] Post-run Skill List exit did not complete; re-detecting.")
        }
        return TransitionResult.Continue
    }

    private fun handlePostRunResults(): TransitionResult {
        // Cold-start Trainee Select liveness: during the trainee-selection window a POST_RUN_RESULTS
        // is almost always a churn-misread Scenario/Trainee Select whose green Next this handler would
        // tap - advancing the game's sticky trainee before it is verified. Re-probe the roster on a
        // settled frame first (see rosterLivenessExpectation); a null result means the expectation is
        // not active and normal post-run handling proceeds.
        postRunLabelBefore = lastPostRunLabel
        lastPostRunLabel = null
        rosterLivenessExpectation()?.let { return it }

        val captureGen = OwnUiForeground.generation()
        val bitmap = iu.getSourceBitmap()

        // "Rewards Collected": tap its Close by geometry, because the template cascade below
        // provably cannot see it. Gated on a positive title read so a blind tap can never land on
        // some other screen, and the tap is a dismissal only - it collects nothing and spends
        // nothing, the rewards are already granted by the time this dialog appears.
        if (isRewardsCollectedDialog(bitmap)) {
            lastPostRunLabel = "rewards_collected"
            MessageLog.i(TAG, "[NAV] Rewards Collected dialog detected; closing it by geometry (its Close does not template-match).")
            CoordinateTap.tapIfForegroundUnchanged(
                gestureUtils,
                (bitmap.width * rewardsCloseFraction[0]).toDouble(),
                (bitmap.height * rewardsCloseFraction[1]).toDouble(),
                "nav_rewards_collected_close",
                captureGeneration = captureGen,
            )
            waitSafe(1.5)
            return TransitionResult.Continue
        }

        // Event-period "REWARDS" points summary (detected by its lime section-header bars, see
        // detectScreenState). It advances via a "Next" button at the bottom, NOT a body tap: the
        // 2026-08-19 "Days Flying By" event summary showed a real Next button, and the old
        // centre-body tap never advanced it - the queue cycled here for 15 iterations and halted.
        // Click Next by template; fall back to its fixed bottom-centre position when the event
        // styling defeats the template. This collects and selects nothing (the event rewards are
        // already granted by the time this tally shows), and the fallback position stays a bottom
        // body tap that also advances any genuinely button-less variant. Gated on the same positive
        // structural read so it can never fire on another screen.
        if (isEventPointsRewardsScreen(bitmap)) {
            lastPostRunLabel = "event_rewards"
            if (ButtonNext.click(iu, sourceBitmap = bitmap, expectedGeneration = captureGen)) {
                MessageLog.i(TAG, "[NAV] Event rewards summary detected; clicked Next to advance.")
            } else if (CoordinateTap.shouldAllowCoordinateFallback(captureGen)) {
                MessageLog.i(TAG, "[NAV] Event rewards summary detected; Next template missed, tapping its fixed bottom position.")
                CoordinateTap.tapIfForegroundUnchanged(
                    gestureUtils,
                    (bitmap.width * eventRewardsNextFraction[0]).toDouble(),
                    (bitmap.height * eventRewardsNextFraction[1]).toDouble(),
                    "nav_event_rewards_summary_advance",
                    captureGeneration = captureGen,
                )
            } else {
                if (OwnUiForeground.resumed) OwnUiForeground.waitForGame()
            }
            waitSafe(1.5)
            return TransitionResult.Continue
        }

        // Defense: if the post-career SkillList screen lingered (e.g. SkillPlan failed to detect
        // the screen and bailed without exiting), the navigator would loop forever clicking the
        // green Confirm button (which does nothing when no skills are selected). Detect the
        // SkillList screen via its unique Full Stats button and back out instead.
        if (ButtonSkillListFullStats.check(iu, sourceBitmap = bitmap)) {
            return handlePostRunOrCareerEndSkillList(
                bitmap = bitmap,
                hasLog = ButtonLog.check(iu, sourceBitmap = bitmap),
                sourceStateName = "POST_RUN_RESULTS",
            )
        }

        // Finalization guard: the career summary screen sometimes lands here instead of
        // CAREER_SUMMARY, and the advancement cascade below would click Complete Career. That
        // click must not happen on a BLOCK verdict or, in Adaptive mode, without a usable one.
        if (ButtonCompleteCareer.check(iu, sourceBitmap = bitmap)) {
            if (finalizeToHomeMode && !followsFinishedCareer) {
                return TransitionResult.Failed(
                    reason = "Finalize-to-Home saw Complete Career during misc recovery; refusing to finish a career.",
                    transition = "POST_RUN_RESULTS -> HOME_SCREEN (refused Complete Career in misc recovery)",
                    isRecoverable = true,
                    recommendedAction = "Return to the Home screen before running Daily Races or Team Trials.",
                    reasonKey = STUCK_ON_SCREEN,
                )
            }
            finalizeBlockFailure("POST_RUN_RESULTS -> COMPLETE_CAREER_CONFIRMATION", opensDialog = true)?.let { return it }
        }

        // Defense in depth: re-check the fresh bitmap before generic OK so Quit Game, Purchase Alarm Clock,
        // another mapped between-run dialog, or any OK+Cancel / right-aligned two-button prompt never gets OK.
        val okPoint = ButtonOk.findImageWithBitmap(iu, sourceBitmap = bitmap)
        if (okPoint != null) {
            when (
                evaluatePostRunResultsOkGuard(
                    hasDialogBanner = DialogUtils.check(iu, sourceBitmap = bitmap),
                    readDialogTitle = {
                        try {
                            DialogUtils.getTitle(iu, bitmap, logOnMiss = false)
                        } catch (e: InterruptedException) {
                            throw e
                        } catch (_: Exception) {
                            null
                        }
                    },
                    hasCancel = ButtonCancel.check(iu, sourceBitmap = bitmap),
                    okIsRightAligned = isRightAlignedTwoButtonOk(okPoint.x, bitmap.width),
                    careerLaunchInitiated = careerLaunchInitiated,
                    readDialogText = { readQuitDialogText(bitmap) },
                )
            ) {
                PostRunOkGuardOutcome.QUIT_GAME -> return handleQuitGameDialog()
                PostRunOkGuardOutcome.PURCHASE_ALARM_CLOCK -> return handlePurchaseAlarmClockDialog()
                PostRunOkGuardOutcome.UNMATCHED_CONFIRM -> return handleUnmatchedConfirmDialog()
                PostRunOkGuardOutcome.RECLASSIFY_DIALOG -> return TransitionResult.Continue
                PostRunOkGuardOutcome.ALLOW_OK -> Unit
            }
        }

        // A normal Close can match this card too. Share its title check with the wide-Close fallback.
        val detailsCard by lazy(LazyThreadSafetyMode.NONE) {
            runCatching { isUmamusumeDetailsScreen(bitmap) }.getOrElse {
                if (it is InterruptedException) throw it
                false
            }
        }
        var observedDiagnostics: RosterEntryDiagnostics? = null
        capturePostCareerActualScore(
            followsFinishedCareer, StartModule.lastCareerEndSeq, StartModule.lastCareerEndActualScore, { detailsCard },
        ) {
            VeteranRosterReader(iu, VeteranIdentityCatalog.loadFromAssets(context))
                .readFinishedObservation(bitmap, includeCareerInfo = false)
                .also { observedDiagnostics = it.diagnostics }
        }?.let { actual ->
            StartModule.lastCareerEndActualScore = actual
            MessageLog.i(TAG, careerActualLogLine(actual, observedDiagnostics))
            runCatching {
                val row = careerActualJson(
                    actual, System.currentTimeMillis(), LaunchTransactionGate.active?.id,
                    StartModule.lastCareerEndTrainee, StartModule.lastCareerEndScenario,
                )
                OutcomeCorpus.append(context, row)
            }.onFailure {
                if (it is InterruptedException) throw it
                MessageLog.w(TAG, "[CAREER_ACTUAL] Could not append observation: $it")
            }
        }

        var clickedButton = ""
        val clicked =
            when {
                ButtonNext.check(iu, sourceBitmap = bitmap) -> {
                    clickedButton = "Next"
                    ButtonNext.click(iu, sourceBitmap = bitmap)
                }
                okPoint != null -> {
                    clickedButton = "OK"
                    ButtonOk.clickValidated(
                        imageUtils = iu,
                        sourceBitmap = bitmap,
                        isStopped = { !BotService.isRunning || StartModule.queueStopRequested || Thread.currentThread().isInterrupted },
                        expectedGeneration = captureGen,
                    )
                }
                ButtonConfirm.check(iu, sourceBitmap = bitmap) -> {
                    clickedButton = "Confirm"
                    ButtonConfirm.click(iu, sourceBitmap = bitmap)
                }
                ButtonClose.check(iu, sourceBitmap = bitmap) -> {
                    clickedButton = "Close"
                    ButtonClose.click(iu, sourceBitmap = bitmap)
                }
                ButtonCloseDialog.check(iu, sourceBitmap = bitmap) -> {
                    clickedButton = "Close (dialog pill)"
                    ButtonCloseDialog.click(iu, sourceBitmap = bitmap)
                }
                ButtonCompleteCareer.check(iu, sourceBitmap = bitmap) -> {
                    clickedButton = "Complete Career"
                    ButtonCompleteCareer.click(iu, sourceBitmap = bitmap)
                }
                else -> false
            }
        if (!clicked) {
            if (com.steve1316.uma_android_automation.bot.OwnUiForeground.resumed ||
                com.steve1316.uma_android_automation.bot.OwnUiForeground.generation() != captureGen
            ) {
                if (com.steve1316.uma_android_automation.bot.OwnUiForeground.resumed) {
                    com.steve1316.uma_android_automation.bot.OwnUiForeground.waitForGame()
                }
                return TransitionResult.Continue
            }
            // Last resort before failing: the post-career "Umamusume Details" summary card lands
            // here because its big Close button does not reliably template-match (the cascade above
            // already tried ButtonClose). Detect it by its OCR'd title and dismiss it - try the wide
            // Close template first (it sometimes matches), else tap the card's fixed bottom-center
            // Close position. Without this the queue dies one screen short of the next launch
            // (observed 2026-07-08 on a Palmer -> next-run hand-off).
            if (detailsCard) {
                lastPostRunLabel = "details_card"
                if (!ButtonCloseWide.click(iu, sourceBitmap = bitmap, expectedGeneration = captureGen)) {
                    CoordinateTap.tapIfForegroundUnchanged(
                        gestureUtils,
                        bitmap.width * 0.5,
                        bitmap.height * 0.86,
                        "umamusume_details_close",
                        captureGeneration = captureGen,
                    )
                }
                MessageLog.i(TAG, "[NAV] Dismissed the post-career \"Umamusume Details\" summary card to continue the between-run hand-off.")
                waitSafe(1.5)
                return TransitionResult.Continue
            }
            return TransitionResult.Failed(
                reason = "POST_RUN_RESULTS state detected but could not click any advancement button.",
                transition = "POST_RUN_RESULTS -> next screen",
                recommendedAction = "Check if the post-run screen has an unexpected button layout.",
            )
        }
        lastPostRunLabel = clickedButton
        MessageLog.i(TAG, "[NAV] Post-run results screen: clicked '$clickedButton' to advance.")
        return TransitionResult.Continue
    }

    /**
     * CAREER_COMPLETE_DIALOG: Clicks "To Home" button.
     *
     * Detection: ButtonToHome template match.
     * Transition: ButtonToHome.click() or ButtonClose.click() (both template-matched).
     */
    private fun handleCareerCompleteDialog(): TransitionResult {
        MessageLog.i(TAG, "[NAV] Career Complete dialog detected. Clicking 'To Home'...")
        if (ButtonToHome.click(iu)) {
            waitSafe(3.0)
            return TransitionResult.Continue
        }

        // ButtonClose is also a known template on this dialog.
        if (ButtonClose.click(iu)) {
            waitSafe(2.0)
            return TransitionResult.Continue
        }

        return TransitionResult.Failed(
            reason = "CAREER_COMPLETE_DIALOG detected (ButtonToHome matched) but click failed.",
            transition = "CAREER_COMPLETE_DIALOG -> HOME_SCREEN",
            recommendedAction = "Manually click 'To Home' and restart the queue.",
        )
    }

    /**
     * OCR probe for the home screen's CAREER button label at its fixed position. Shared by
     * handleHomeScreen()'s detector 3 and detectScreenState()'s deep home probe.
     *
     * The CAREER button sits at ~75% width / ~86% height on both supported resolutions. The
     * region is cropped to 55%-95% width so decorative "Event" banners on the LEFT side of the
     * screen (common during seasonal promos) cannot match; vertically 80%-92% gives OCR room
     * around the 85-88% label band. The "CAREER" text uses a decorative gold font Tesseract
     * often can't read, but the "Event" label directly below it is plain and reads reliably -
     * either word confirms the button, unless the read names Missions ([careerLabelWord]).
     *
     * @return The matched word ("CAREER" or "Event"), or null when neither was read or the read
     * names Missions.
     */
    private fun ocrCareerLabelAtHomePosition(bitmap: Bitmap): String? {
        return try {
            val ocrText =
                iu.performOCROnRegion(
                    bitmap,
                    (bitmap.width * 0.55).toInt(),
                    gameY(1920 * 0.80, ScreenBand.BOTTOM, bitmap.width, bitmap.height).toInt(),
                    (bitmap.width * 0.40).toInt(),
                    (bitmap.height * 0.12).toInt(),
                    useThreshold = false,
                    useGrayscale = false,
                    scale = 2.0,
                    debugName = "nav_career_ocr",
                )
            MessageLog.i(TAG, "[NAV] [HOME] OCR result: '$ocrText'")
            careerLabelWord(ocrText)
        } catch (e: InterruptedException) {
            throw e
        } catch (e: Exception) {
            MessageLog.w(TAG, "[NAV] [HOME] OCR detector failed: ${e.message}")
            null
        }
    }

    /**
     * HOME_SCREEN: Detected via ButtonMenuBarHomeSelected or ButtonCareerHome (plus the deep-probe
     * fallbacks in detectScreenState when armed).
     * Uses a multi-detector strategy to click the CAREER button:
     * 1. Primary: ButtonCareerHome (full button, lowered confidence 0.6)
     * 2. Secondary: ButtonCareerHomeText (text-only crop, confidence 0.55)
     * 3. Tertiary: ButtonCareerHomeTextActive (wordmark as it renders mid-career, confidence 0.6)
     * 4. Quaternary: OCR scan for the CAREER/Event label at the button position
     *
     * Transition: Multi-detector click.
     */
    private fun handleHomeScreen(): TransitionResult {
        // Reaching Home means any pending finalization is behind us (the Finish click consumed
        // its verdict) or was resolved outside the bot. A verdict still armed here is stale by
        // definition and must never leak into a later completion flow.
        CareerFinalizeGate.verdict?.let {
            MessageLog.w(TAG, "[NAV] [FINALIZE] Home reached with a leftover finalization verdict (token ${it.careerToken}); clearing it as stale.")
            CareerFinalizeGate.clear()
        }
        // The spark transaction is cleared here only when it has already committed 30 TP or
        // reached a terminal state - those are the survivors that could wrongly govern a later
        // career's selection screens. A pre-spend transaction deliberately survives: Home is
        // also crossed on the way INTO a career and by the daily-reset bounce back to the
        // lobby mid-career, and clearing it there is exactly what left a live career unable to
        // price its redraw (2026-07-19).
        SparkRerollGate.transaction?.let { tx ->
            val state = tx.state
            if (SparkRerollGate.clearOnHome()) {
                MessageLog.i(TAG, "[SPARKS] Home reached; clearing the finished reroll transaction (state $state).")
            }
        }
        MessageLog.i(TAG, "[NAV] On home screen. Attempting to click CAREER button (multi-detector)...")
        val bitmap = iu.getSourceBitmap()
        if (!isUsableHomeScreen(
                careerButtonMatched = true,
                dialogBannerUp = hasDialogBannerForHomeGuard(bitmap),
                titleScreenShown = isTitleScreen(bitmap),
                umaOutingBannerShown = LabelUmaOutingBanner.check(iu, sourceBitmap = bitmap),
            )
        ) {
            MessageLog.i(TAG, "[NAV] [HOME] Dialog, title screen, or outing overlay appeared over Home; re-detecting before tapping CAREER.")
            return TransitionResult.Continue
        }
        if (refusesUnfinishedCareerNow() && homeShowsCareerInProgress()) {
            return careerNotFinished("HOME_SCREEN -> (the career is still in progress)")
        }

        // Detector 1: Full career_home template (lowered confidence 0.6)
        MessageLog.i(TAG, "[NAV] [HOME] Trying detector 1: ButtonCareerHome (full template, confidence 0.6)...")
        if (ButtonCareerHome.check(iu, sourceBitmap = bitmap)) {
            MessageLog.i(TAG, "[NAV] [HOME] Detector 1 matched. Clicking...")
            if (ButtonCareerHome.click(iu, sourceBitmap = bitmap)) {
                MessageLog.i(TAG, "[NAV] [HOME] Detector 1 click succeeded.")
                waitSafe(3.0)
                return TransitionResult.Continue
            }
            MessageLog.w(TAG, "[NAV] [HOME] Detector 1 matched but click failed.")
        } else {
            MessageLog.i(TAG, "[NAV] [HOME] Detector 1 did not match.")
        }

        // Detector 2: Text-only crop template (confidence 0.55)
        MessageLog.i(TAG, "[NAV] [HOME] Trying detector 2: ButtonCareerHomeText (text crop, confidence 0.55)...")
        if (ButtonCareerHomeText.check(iu, sourceBitmap = bitmap)) {
            MessageLog.i(TAG, "[NAV] [HOME] Detector 2 matched. Clicking...")
            if (ButtonCareerHomeText.click(iu, sourceBitmap = bitmap)) {
                MessageLog.i(TAG, "[NAV] [HOME] Detector 2 click succeeded.")
                waitSafe(3.0)
                return TransitionResult.Continue
            }
            MessageLog.w(TAG, "[NAV] [HOME] Detector 2 matched but click failed.")
        } else {
            MessageLog.i(TAG, "[NAV] [HOME] Detector 2 did not match.")
        }

        // Detector 3: In-progress wordmark. Detectors 1 and 2 were both cut from the button as it
        // looks with NO career running; while one IS running the game swaps in the active trainee's
        // portrait and both miss (0.220 and 0.283 on a measured live frame). Since a mid-career
        // lobby bounce is exactly when re-entry needs this button, that gap is the whole failure.
        MessageLog.i(TAG, "[NAV] [HOME] Trying detector 3: ButtonCareerHomeTextActive (in-progress wordmark, confidence 0.6)...")
        if (ButtonCareerHomeTextActive.check(iu, sourceBitmap = bitmap)) {
            MessageLog.i(TAG, "[NAV] [HOME] Detector 3 matched. Clicking...")
            if (ButtonCareerHomeTextActive.click(iu, sourceBitmap = bitmap)) {
                MessageLog.i(TAG, "[NAV] [HOME] Detector 3 click succeeded.")
                waitSafe(3.0)
                return TransitionResult.Continue
            }
            MessageLog.w(TAG, "[NAV] [HOME] Detector 3 matched but click failed.")
        } else {
            MessageLog.i(TAG, "[NAV] [HOME] Detector 3 did not match.")
        }

        // Detector 3b: the same in-progress wordmark on the anniversary event-skinned lobby,
        // whose hanging-star backdrop dropped detector 3 to 0.52-0.56 against its 0.6 bar (the
        // 2026-07-27 17:00 reset bounce failed the whole chain on that frame).
        MessageLog.i(TAG, "[NAV] [HOME] Trying detector 3b: ButtonCareerHomeTextEvent (event-skin wordmark, confidence 0.6)...")
        if (ButtonCareerHomeTextEvent.check(iu, sourceBitmap = bitmap)) {
            MessageLog.i(TAG, "[NAV] [HOME] Detector 3b matched. Clicking...")
            if (ButtonCareerHomeTextEvent.click(iu, sourceBitmap = bitmap)) {
                MessageLog.i(TAG, "[NAV] [HOME] Detector 3b click succeeded.")
                waitSafe(3.0)
                return TransitionResult.Continue
            }
            MessageLog.w(TAG, "[NAV] [HOME] Detector 3b matched but click failed.")
        } else {
            MessageLog.i(TAG, "[NAV] [HOME] Detector 3b did not match.")
        }

        // Detector 4: OCR scan for the CAREER/Event label at the button's known position
        // (region bounds and word rules documented on ocrCareerLabelAtHomePosition, which the
        // deep home probe in detectScreenState shares).
        MessageLog.i(TAG, "[NAV] [HOME] Trying detector 4: OCR scan for 'CAREER' text...")
        val matchedWord = ocrCareerLabelAtHomePosition(bitmap)
        if (matchedWord != null) {
            MessageLog.i(TAG, "[NAV] [HOME] OCR found '$matchedWord'. Tapping CAREER button area...")
            // Tap at the center of the CAREER button. This is OCR-guided: we only reach here
            // after confirming the CAREER/Event text is on screen AND the state detection
            // already established HOME_SCREEN.
            val tapX = (bitmap.width * 0.75).toDouble()
            val tapY = gameY(1920 * 0.86, ScreenBand.BOTTOM, bitmap.width, bitmap.height)
            CoordinateTap.tap(gestureUtils, tapX, tapY, "career_ocr_tap")
            waitSafe(3.0)
            return TransitionResult.Continue
        }
        MessageLog.i(TAG, "[NAV] [HOME] OCR did not find 'CAREER' or 'Event'.")

        // Screens opened from Home, such as the Club, keep the Home tab selected and so read as Home here.
        if (!homeTabRetried) {
            homeTabRetried = true
            val club = if (LabelClubMenu.check(iu, sourceBitmap = bitmap)) " (Club Menu shows)" else ""
            MessageLog.i(TAG, "[NAV] [HOME] No CAREER button; tapping the Home tab once$club.")
            if (ButtonMenuBarHomeSelected.click(iu, sourceBitmap = bitmap)) {
                waitSafe(2.0)
                return TransitionResult.Continue
            }
            MessageLog.w(TAG, "[NAV] [HOME] Home tab not found.")
        }

        // All detectors failed
        val screenshotPath = captureFailureScreenshot("HOME_SCREEN_career_click")
        return TransitionResult.Failed(
            reason = "HOME_SCREEN detected but all CAREER button detectors failed (template x3, OCR x1). Screenshot: $screenshotPath",
            transition = "HOME_SCREEN -> CAREER_ENTRY",
            isRecoverable = true,
            recommendedAction = "The CAREER button template may not match your game version. Provide a fresh screenshot of the home screen CAREER button area.",
        )
    }

    /**
     * SUPPORT_DECK_SCREEN: Detected via ButtonAutoSelect/ButtonReset.
     * With reuseLastLaunchSetup, the previous deck should be pre-populated and
     * StartCareer should be visible somewhere on the screen.
     *
     * Detection: ButtonAutoSelect or ButtonReset template match.
     * Transition: ButtonStartCareer template match.
     */
    private fun handleSupportDeckScreen(reuseLastLaunchSetup: Boolean, autoFillSupports: Boolean = false): TransitionResult {
        MessageLog.i(TAG, "[NAV] On support deck screen. autoFillSupports=$autoFillSupports")

        // A Start on this screen comes before the trainee pick: Back reaches Legacy Select, which goes back once more.
        if (backToTraineeSelectIfOwed("Support Formation")) return TransitionResult.Continue
        if (rotationSwitchOwed()) {
            return TransitionResult.Failed(
                reason = "Trainee rotation required a switch this launch but Trainee Select was not handled before the Support Deck; the wrong trainee may be selected.",
                transition = "SUPPORT_DECK_SCREEN -> PRE_RUN_CONFIRMATION",
                recommendedAction = "Select the trainee manually in-game and restart the queue.",
            )
        }

        // Identity fail-closed: this screen carries the Start Career button, so a targeted single-run
        // launch that reached here without roster-verifying the trainee (a missed Trainee Select
        // detection tapped through onto the game's sticky preselection) must STOP before the deck is
        // completed and the career starts. Legacy Select carries the same backstop; this covers the
        // route where Legacy Select was also skipped or misread. reuse/deck behavior is unchanged for
        // rotation launches and for single runs that DID verify.
        if (SingleRunTraineeGate.mustFailClosed(singleRunTraineeTarget, singleRunTraineeSelectHandled)) {
            return TransitionResult.Failed(
                reason = "This launch expected trainee '$singleRunTraineeTarget' (applied preset) but Trainee Select was not verified before the Support Deck; the wrong trainee may be selected.",
                transition = "SUPPORT_DECK_SCREEN -> PRE_RUN_CONFIRMATION",
                recommendedAction = "Select the trainee manually in-game and start from the deck screen, or re-apply the intended preset and start again.",
            )
        }

        if (!reuseLastLaunchSetup) {
            return TransitionResult.Failed(
                reason = "SUPPORT_DECK_SCREEN reached but reuseLastLaunchSetup is disabled. Deck configuration requires manual input.",
                transition = "SUPPORT_DECK_SCREEN -> PRE_RUN_CONFIRMATION",
                recommendedAction = "Enable 'Reuse Last Launch Setup' or manually configure the deck.",
                reasonKey = "REUSE_OFF",
            )
        }

        // Explicit saved-support-formation gate (2026-08-13 wrong-deck incident). When a run requires
        // a specific saved deck, select and positively verify it on THIS screen BEFORE Auto-Fill,
        // Smart Borrow, or Start Career. Reaching here on the game's default deck (Deck 2) when Deck 5
        // was required is exactly the incident; a stale, unreadable, or wrong deck fails closed below
        // so no TP is ever spent on the wrong formation. The guard keys on the required deck, not the
        // reuse flag, so reuseLastLaunchSetup can never bypass it.
        val requiredDeck = requestedSupportDeckIndex
        if (requiredDeck != null && !supportDeckPreBorrowVerified) {
            when (
                val outcome =
                    SupportDeckSelector.run(
                        requested = requiredDeck,
                        readDeck = { readDeckNumber(iu.getSourceBitmap()) },
                        tapArrow = { direction -> tapDeckArrow(direction) },
                    )
            ) {
                is SupportDeckSelector.Outcome.Verified -> {
                    supportDeckPreBorrowVerified = true
                    MessageLog.i(TAG, "[SUPPORT_DECK] requested=$requiredDeck current=$requiredDeck verified before borrow.")
                    return TransitionResult.Continue
                }
                is SupportDeckSelector.Outcome.Blocked -> {
                    MessageLog.e(TAG, "[SUPPORT_DECK] expected Deck $requiredDeck but the deck identity could not be verified; refusing Start Career (${outcome.reason}).")
                    return TransitionResult.Failed(
                        reason =
                            "Required support Deck $requiredDeck could not be selected or verified on the Support Formation screen (${outcome.reason}). " +
                                "Start Career refused so no TP is spent on the wrong deck.",
                        transition = "SUPPORT_DECK_SCREEN -> PRE_RUN_CONFIRMATION",
                        recommendedAction = "Open the Support Formation screen, select Deck $requiredDeck by hand, and restart the queue; or set the required deck to 0 (off) in Run Queue settings.",
                        reasonKey = "REQUIRED_DECK",
                    )
                }
            }
        }

        // If autoFillSupports is enabled AND we haven't already clicked Auto-Fill in this
        // navigation session, click the Auto-Fill button to fill empty slots.
        // The flag prevents infinite loops since Auto-Fill stays visible after clicking.
        //
        // An explicit required deck OWNS the five owned slots, so Auto-Fill (which rebuilds them with
        // the game's own logic) must never run over it. Suppress it here rather than failing closed so
        // a preset that left Auto-Fill on still launches on the required deck; logged once, never silent.
        if (autoFillSupports && requiredDeck != null && !supportDeckAutoFillSuppressedLogged) {
            MessageLog.i(TAG, "[SUPPORT_DECK] Auto-Fill suppressed: an explicit Deck $requiredDeck is required, so the saved formation owns the five slots.")
            supportDeckAutoFillSuppressedLogged = true
        }
        if (autoFillSupports && requiredDeck == null && !autoFillAlreadyDone) {
            MessageLog.i(TAG, "[NAV] Auto-Fill enabled. Looking for Auto-Fill button...")
            val clicked =
                when {
                    ButtonAutoFill.check(iu) -> {
                        MessageLog.i(TAG, "[NAV] ButtonAutoFill matched. Clicking...")
                        ButtonAutoFill.click(iu)
                    }
                    ButtonAutoSelect.check(iu) -> {
                        MessageLog.i(TAG, "[NAV] ButtonAutoSelect matched (fallback). Clicking...")
                        ButtonAutoSelect.click(iu)
                    }
                    else -> {
                        MessageLog.w(TAG, "[NAV] Auto-Fill enabled but neither ButtonAutoFill nor ButtonAutoSelect matched.")
                        false
                    }
                }
            if (clicked) {
                autoFillAlreadyDone = true // Mark as done even if the subsequent flow fails.
                waitSafe(2.0)
                if (ButtonOk.check(iu)) {
                    MessageLog.i(TAG, "[NAV] Clicking OK on Auto-Fill confirmation dialog...")
                    ButtonOk.click(iu)
                    waitSafe(3.0)
                }
                MessageLog.i(TAG, "[NAV] Auto-Fill sequence complete. Letting loop re-detect next screen.")
                return TransitionResult.Continue
            }
        } else if (autoFillAlreadyDone) {
            MessageLog.i(TAG, "[NAV] Auto-Fill already done this session, skipping to Start Career.")
        }

        val bitmap = iu.getSourceBitmap()

        // An owned card of the trainee's own character keeps Start Career disabled, and no borrow can
        // fix it, so stop before the first tap (it once cost five blind taps and a rebind). A tag on
        // the Friends slot stays with the borrow replacement below.
        traineeInDeckFailure(bitmap, requiredDeck)?.let { return it }

        // When Build-Aware Launch mode is on, the borrow AND the Start Career gate are owned by the
        // build-aware launch transaction; the legacy priority-list borrow and inline Start Career block
        // below run ONLY when the mode is off, so the default hands-off launch is byte-for-byte unchanged.
        if (SettingsHelper.getBooleanSetting("runQueue", "enableBuildAwareLaunch", false)) {
            return handleBuildAwareLaunch(requiredDeck)
        }

        // Fill the empty friend slot, or replace a borrow the game flagged as a duplicate /
        // active-trainee conflict, through the shared runBorrowStep boundary; null means no borrow
        // action is needed this pass and the deck is ready for the Start Career gate below. The
        // Smart Borrow rehearsal diagnostic drives this SAME boundary in its own bounded loop, so
        // the borrow it rehearses is exactly the borrow production runs. runBorrowStep never presses
        // Start Career.
        runBorrowStep(bitmap)?.let { return it }

        if (productionPostSelectionValidationActive) {
            borrowPostSelectionValidationGate
                .failClosedWithoutCurrentTap(
                    slotCommitted = !IconFriendSlotEmpty.check(iu, sourceBitmap = bitmap),
                    returnedToSupportFormation = true,
                )
                ?.let { result ->
                    lastBorrowPostSelectionValidationResult = result
                    return borrowPostSelectionValidationStopped(result)
                }
        }

        // Deck is already complete OR autoFillSupports is off. Click Start Career. The right-crop
        // variant matches when the trainee chibi is idling over the button's left edge, which held
        // the full-button templates below threshold for 15 straight checks on a live run.
        if (ButtonStartCareer.check(iu, sourceBitmap = bitmap) ||
            ButtonStartCareerOffset.check(iu, sourceBitmap = bitmap) ||
            ButtonStartCareerRight.check(iu, sourceBitmap = bitmap)
        ) {
            // Post-borrow re-verification (explicit-deck gate). Opening/closing the Borrow Card picker
            // returns to this screen; re-read the deck number and refuse Start Career unless it is
            // still exactly the required deck, so a borrow that disturbed the active formation cannot
            // start the wrong deck. Belt-and-suspenders: both verifications must hold before the click.
            if (requiredDeck != null) {
                if (shouldReverifyLegacyPostBorrowDeck(supportDeckPostBorrowVerified, startCareerClickAttempts)) {
                    supportDeckPostBorrowVerified = false
                }
                if (!supportDeckPostBorrowVerified) {
                    val postBorrow = readDeckNumber(bitmap)
                    when {
                        postBorrow == null -> {
                            MessageLog.e(TAG, "[SUPPORT_DECK] expected Deck $requiredDeck but the deck identity was unreadable after borrow; refusing Start Career.")
                            return TransitionResult.Failed(
                                reason =
                                    "Required support Deck $requiredDeck was unreadable on the Support Formation screen after the borrow; " +
                                        "Start Career refused so no TP is spent on an unverified deck.",
                                transition = "SUPPORT_DECK_SCREEN -> PRE_RUN_CONFIRMATION",
                                recommendedAction =
                                    "Confirm Deck $requiredDeck is selected on the Support Formation screen and restart the queue; " +
                                        "or set the required deck to 0 (off) in Run Queue settings.",
                                reasonKey = "REQUIRED_DECK",
                            )
                        }
                        postBorrow != requiredDeck -> {
                            MessageLog.e(TAG, "[SUPPORT_DECK] deck is Deck $postBorrow after borrow, expected Deck $requiredDeck; refusing Start Career.")
                            return TransitionResult.Failed(
                                reason =
                                    "The active support deck became Deck $postBorrow after the borrow, but Deck $requiredDeck is required; " +
                                        "Start Career refused so no TP is spent on the wrong deck.",
                                transition = "SUPPORT_DECK_SCREEN -> PRE_RUN_CONFIRMATION",
                                recommendedAction = "Re-select Deck $requiredDeck on the Support Formation screen and restart the queue; or set the required deck to 0 (off) in Run Queue settings.",
                                reasonKey = "REQUIRED_DECK",
                            )
                        }
                        else -> {
                            supportDeckPostBorrowVerified = true
                            MessageLog.i(TAG, "[SUPPORT_DECK] requested=$requiredDeck current=$postBorrow verified after borrow.")
                        }
                    }
                }
                if (!supportDeckPreBorrowVerified || !supportDeckPostBorrowVerified) {
                    return TransitionResult.Failed(
                        reason = "Support Deck $requiredDeck verification is incomplete (pre-borrow=$supportDeckPreBorrowVerified post-borrow=$supportDeckPostBorrowVerified); Start Career refused.",
                        transition = "SUPPORT_DECK_SCREEN -> PRE_RUN_CONFIRMATION",
                        recommendedAction = "Restart the queue with Deck $requiredDeck selected on the Support Formation screen, or set the required deck to 0 (off) in Run Queue settings.",
                        reasonKey = "REQUIRED_DECK",
                    )
                }
            }
            if (startCareerClickAttempts >= 5) {
                return TransitionResult.Failed(
                    reason = "Start Career was clicked $startCareerClickAttempts times with no screen transition. An empty or invalid deck slot is the usual cause.",
                    transition = "SUPPORT_DECK_SCREEN -> PRE_RUN_CONFIRMATION",
                    recommendedAction = "Complete the support deck manually, then restart the queue.",
                    reasonKey = "DECK_INCOMPLETE",
                )
            }
            startCareerClickAttempts++
            readDeckTypeCountsOnce { bitmap }
            MessageLog.i(TAG, "[NAV] Deck complete or auto-fill off. Clicking Start Career! (attempt $startCareerClickAttempts)...")
            if (!ButtonStartCareer.click(iu, sourceBitmap = bitmap) && !ButtonStartCareerOffset.click(iu, sourceBitmap = bitmap)) {
                ButtonStartCareerRight.click(iu, sourceBitmap = bitmap)
            }
            if (startCareerClickAttempts >= 2) {
                // A second ineffective click means the button is rendered but the game is not
                // accepting it. The persistent pills are handled before this block on every
                // pass; this catches the refusal TOAST ("Includes a character identical to the
                // Trainee.") in case the pill templates miss, and routes the next pass into the
                // borrow replacement flow instead of hammering a disabled control (five blind
                // taps once misdiagnosed this as dead gesture dispatch and force-rebound the
                // accessibility service for nothing).
                waitSafe(0.6)
                val toast =
                    try {
                        val fresh = iu.getSourceBitmap()
                        iu.performOCROnRegion(
                            fresh,
                            (fresh.width * 0.08).toInt(),
                            (fresh.height * 0.38).toInt(),
                            (fresh.width * 0.84).toInt(),
                            (fresh.height * 0.16).toInt(),
                            useThreshold = false,
                            useGrayscale = true,
                            scale = 1.5,
                            debugName = "nav_start_career_refusal_ocr",
                        )
                    } catch (e: InterruptedException) {
                        throw e
                    } catch (_: Exception) {
                        ""
                    }
                if (isTraineeConflictMessage(toast)) {
                    val smart = SettingsHelper.getBooleanSetting("runQueue", "enableSmartBorrow", true)
                    if (smart && !BorrowCardFilterHelper.canReplaceBorrow(activePreferredBorrowName())) return pinnedBorrowConflict()
                    MessageLog.w(TAG, "[NAV] Support formation invalid; Start Career not pressed again (the game reported a trainee conflict). Routing to borrow replacement.")
                    forceBorrowReplacement = true
                    startCareerClickAttempts = 0
                    return TransitionResult.Continue
                }
            }
            waitSafe(3.0)
            return TransitionResult.Continue
        }

        MessageLog.i(TAG, "[NAV] Deck screen detected but 'Start Career!' not visible yet. Waiting...")
        waitSafe(2.0)
        return TransitionResult.Continue
    }

    /**
     * The production build-aware launch (runQueue.enableBuildAwareLaunch on). Drives the SAME
     * [prepareBuildAwareLaunchToReady] transaction the launch-gate dry-run proves -- fresh pool re-locate for
     * staleness, exact intent-bound borrow selection, committed-slot identity verification, owned-deck
     * integrity -- and presses Start Career ONLY when it reached READY_TO_START_CAREER, guarded
     * structurally by [BuildAwareLaunchGate.canStartCareer]. There is no legacy fallback (a deliberate,
     * locked policy): a blocked transaction rolls any committed borrow back via the proven Remove path and fails
     * closed, so no career ever starts on an unverified or substituted borrow. The stored
     * [lastBuildAwareLaunchResult] is what authorises the downstream final confirmation tap
     * ([handlePreRunConfirmation]); a launch that never reached READY here cannot confirm.
     */
    private fun handleBuildAwareLaunch(requiredDeck: Int?): TransitionResult {
        if (buildAwareLaunchBlocked) {
            return TransitionResult.Failed(
                reason = "Build-aware launch was blocked earlier this launch and there is no legacy fallback.",
                transition = "SUPPORT_DECK_SCREEN -> PRE_RUN_CONFIRMATION",
                recommendedAction = "Push a fresh BUILD_AWARE intent (outcomes/smart_borrow_intent.json) for this target, or disable Build-Aware Launch to use the legacy borrow.",
            )
        }

        // Run the transaction once per launch. A re-entered pass whose stored result is already READY
        // skips straight to the gated tap rather than re-borrowing.
        val existing = lastBuildAwareLaunchResult
        if (existing == null || !BuildAwareLaunchGate.canStartCareer(existing.state)) {
            val launch = prepareBuildAwareLaunchToReady(upstreamGatesHeld = true)
            lastBuildAwareLaunchResult = launch
            if (!BuildAwareLaunchGate.canStartCareer(launch.state)) {
                // Part 5 failure cleanup: reverse any committed borrow, drop the pending launch id, fail closed.
                val rolledBack =
                    if (launch.slotCommitted) {
                        val rolled = rollbackCommittedBorrow()
                        MessageLog.w(TAG, "[NAV] [LAUNCH] Build-aware launch blocked (${launch.state}); ${formatBorrowRollbackLogStatus(rolled)}. No career started.")
                        rolled
                    } else {
                        true
                    }
                // Launch-transaction telemetry (Part 4) needs no explicit cancel here: this launch never
                // adopted its pending id, and the next navigate()'s beginLaunch discards any un-adopted
                // pending before minting a fresh one, so a blocked attempt cannot poison the next career's
                // lineage correlation. The active id belongs to a career and is untouched by a pre-tap block.
                buildAwareLaunchBlocked = true
                return buildBlockedBuildAwareFailure(launch, requiredDeck, rolledBack)
            }
            // READY. Required-deck belt-and-suspenders on top of the module's deck-unchanged check: the
            // active deck must be exactly the required one before the tap (the 2026-08-13 wrong-deck rule).
            if (requiredDeck != null && launch.deckNumberAtEnd != null && launch.deckNumberAtEnd != requiredDeck) {
                val rolledBack =
                    if (launch.slotCommitted) {
                        val rolled = rollbackCommittedBorrow()
                        MessageLog.w(TAG, "[NAV] [LAUNCH] Build-aware READY active deck ${launch.deckNumberAtEnd} != required $requiredDeck; ${formatBorrowRollbackLogStatus(rolled)}.")
                        rolled
                    } else {
                        true
                    }
                buildAwareLaunchBlocked = true
                return buildReadyWrongDeckFailure(launch.deckNumberAtEnd, requiredDeck, launch.slotCommitted, rolledBack)
            }
            // The module verified deck integrity + the committed borrow identity, satisfying the same
            // pre/post deck latches the legacy path uses at the final confirmation gate.
            supportDeckPreBorrowVerified = true
            supportDeckPostBorrowVerified = true
            MessageLog.i(TAG, "[NAV] [LAUNCH] Build-aware launch READY_TO_START_CAREER: verified borrow ${launch.intent?.displayName} (deck ${launch.deckNumberAtEnd}).")
        } else {
            val currentDeck = readDeckNumber(iu.getSourceBitmap())
            val revoked = revokeCachedBuildAwareReadyIfDeckDrifted(existing, currentDeck, requiredDeck)
            if (revoked != null) {
                lastBuildAwareLaunchResult = revoked
                supportDeckPostBorrowVerified = false
                val rolledBack =
                    if (existing.slotCommitted) {
                        val rolled = rollbackCommittedBorrow()
                        MessageLog.w(TAG, "[NAV] [LAUNCH] Build-aware Start Career retry blocked (deck ${existing.deckNumberAtEnd}->$currentDeck); ${formatBorrowRollbackLogStatus(rolled)}.")
                        rolled
                    } else {
                        true
                    }
                buildAwareLaunchBlocked = true
                return buildBlockedBuildAwareFailure(revoked, requiredDeck, rolledBack)
            }
        }

        val readyLaunch = lastBuildAwareLaunchResult
        borrowPostSelectionValidationGate
            .evaluate(
                slotCommitted = readyLaunch?.slotCommitted == true,
                freshVerifier = readyLaunch?.verification != null,
                verification = readyLaunch?.verification,
                returnedToSupportFormation = readyLaunch?.preconditions?.onSupportFormation == true,
                tpRawAtEnd = readyLaunch?.tpRawAtEnd,
            )
            ?.let { result ->
                lastBorrowPostSelectionValidationResult = result
                return borrowPostSelectionValidationStopped(result)
            }

        // Structural Start Career gate: the tap is unreachable unless the stored transaction state is
        // READY_TO_START_CAREER. A future refactor that reaches this tap without a READY transaction trips
        // this check loudly instead of launching a career silently.
        val gateState = lastBuildAwareLaunchResult?.state ?: LaunchTransactionState.LAUNCH_BLOCKED
        check(BuildAwareLaunchGate.canStartCareer(gateState)) { "Start Career refused: build-aware launch state=$gateState is not READY_TO_START_CAREER." }

        if (startCareerClickAttempts >= 5) {
            return TransitionResult.Failed(
                reason = "Start Career was clicked $startCareerClickAttempts times with no screen transition after a READY build-aware launch.",
                transition = "SUPPORT_DECK_SCREEN -> PRE_RUN_CONFIRMATION",
                recommendedAction = "Complete the launch manually, then restart the queue.",
            )
        }
        startCareerClickAttempts++
        readDeckTypeCountsOnce { iu.getSourceBitmap() }
        if (!ButtonStartCareer.click(iu) && !ButtonStartCareerOffset.click(iu)) {
            ButtonStartCareerRight.click(iu)
        }
        waitSafe(3.0)
        return TransitionResult.Continue
    }

    /**
     * One pass of the Smart Borrow sub-flow on the Support Formation screen, shared by the normal
     * launch ([handleSupportDeckScreen]) and the Smart Borrow rehearsal diagnostic
     * ([rehearseSmartBorrowForRequiredDeck]). Performs at most one borrow action -- fill the empty
     * friend slot (open the Borrow Card picker and pick), or replace a borrow the game flagged as a
     * duplicate / active-trainee conflict -- and returns its [TransitionResult] (Continue after an
     * action, Failed when a bounded retry budget is exhausted), or null when no borrow action is
     * needed this pass so the deck is ready for the caller's next step. It NEVER presses
     * Start Career and never enters launch confirmation, so the diagnostic consumes the null signal
     * safely instead of falling through into a Start Career gate.
     */
    private fun runBorrowStep(bitmap: Bitmap): TransitionResult? {
        if (productionPostSelectionValidationActive && !borrowPostSelectionValidationGate.hasTappedRow) {
            borrowPostSelectionTpRawAtStart = readTpBandRaw(bitmap)
        }
        // A refusal may arrive before the slot settles. Only unpinned empty slots bypass the conflict check.
        val empty = IconFriendSlotEmpty.check(iu, sourceBitmap = bitmap)
        val smart = SettingsHelper.getBooleanSetting("runQueue", "enableSmartBorrow", true)
        val preferredName = if (smart) activePreferredBorrowName() else null
        val checkConflict = smart && (!empty || preferredName != null)
        val duplicateDeckPill = checkConflict && LabelDuplicateSupportDeck.check(iu, sourceBitmap = bitmap)
        val traineeDeckPill = checkConflict && !duplicateDeckPill && LabelTraineeConflictDeck.check(iu, sourceBitmap = bitmap)
        val step = BorrowCardFilterHelper.nextStep(smart, preferredName, empty, duplicateDeckPill, traineeDeckPill, forceBorrowReplacement)
        when (step) {
            BorrowCardFilterHelper.Step.PINNED_CONFLICT -> return pinnedBorrowConflict()
            BorrowCardFilterHelper.Step.FILL -> return finishBorrowPostSelectionValidation(fillEmptyFriendSlot(bitmap))
            BorrowCardFilterHelper.Step.READY -> return null
            BorrowCardFilterHelper.Step.REPLACE -> {
                val viaMessage = forceBorrowReplacement && !duplicateDeckPill && !traineeDeckPill
                forceBorrowReplacement = false
                return finishBorrowPostSelectionValidation(performBorrowReplacement(duplicateDeckPill, traineeDeckPill, viaMessage))
            }
        }
    }

    private fun pinnedBorrowConflict(): TransitionResult.Failed =
        TransitionResult.Failed(
            reason = "Preferred Borrow conflicts with the support deck or trainee; refusing a replacement.",
            transition = "SUPPORT_DECK_SCREEN -> PRE_RUN_CONFIRMATION",
            recommendedAction = "Resolve the conflict or clear Preferred Borrow before restarting the queue.",
            reasonKey = "BORROW_NEEDS_HAND",
        )

    /** The single production boundary between accepted Borrow evidence and a row tap. */
    private fun tapAcceptedBorrowRow(
        centerY: Double,
        identity: String,
        actionName: String,
    ): BorrowTapResult {
        val observedIdentity =
            if (productionPostSelectionValidationActive) {
                val freshBitmap = iu.getSourceBitmap()
                readBorrowPoolRichRows(freshBitmap, 0, false)
                    .minByOrNull { kotlin.math.abs(it.centerY - centerY) }
                    ?.observation
                    ?.toLocatable()
            } else {
                null
            }
        val acceptedRow = AcceptedBorrowRow(centerY, identity, observedIdentity)
        val result =
            borrowPreTapValidationGate.attempt(acceptedRow) { row ->
                CoordinateTap.tap(gestureUtils, 540.0, row.centerY, actionName)
            }
        if (productionPostSelectionValidationActive) {
            borrowPostSelectionValidationGate.recordTap(result, borrowPostSelectionTpRawAtStart)
        }
        when (result.status) {
            BorrowTapStatus.TAPPED -> {
                launchBorrowTap = identity to actionName
                MessageLog.i(TAG, "[NAV] [BORROW] TAPPED accepted row \"${borrowLogText(identity)}\" at (540, ${centerY.toInt()}).")
            }
            BorrowTapStatus.LOCATED_VALIDATED_TAP_SUPPRESSED ->
                MessageLog.i(
                    TAG,
                    "[NAV] [BORROW-VALIDATION] LOCATED_VALIDATED_TAP_SUPPRESSED: accepted \"${borrowLogText(identity)}\" at fresh coordinate (540, ${centerY.toInt()}); no Borrow row tap was sent.",
                )
            BorrowTapStatus.WAITING_FOR_ACCEPTED_ROW ->
                error("accepted Borrow row unexpectedly missing at the pre-tap boundary")
        }
        return result
    }

    private fun finishBorrowPostSelectionValidation(step: TransitionResult): TransitionResult {
        if (!productionPostSelectionValidationActive || !borrowPostSelectionValidationGate.hasTappedRow) return step

        val committedBitmap = iu.getSourceBitmap()
        val onFormation = LabelSupportFormation.check(iu, sourceBitmap = committedBitmap)
        val slotCommitted = onFormation && !IconFriendSlotEmpty.check(iu, sourceBitmap = committedBitmap)
        if (!slotCommitted) {
            val result =
                borrowPostSelectionValidationGate.evaluate(
                    slotCommitted = false,
                    freshVerifier = false,
                    verification = null,
                    returnedToSupportFormation = onFormation,
                    tpRawAtEnd = readTpBandRaw(committedBitmap),
                )!!
            lastBorrowPostSelectionValidationResult = result
            return borrowPostSelectionValidationStopped(result)
        }

        if (!reopenBorrowPicker(replaceMode = true)) {
            val result =
                borrowPostSelectionValidationGate.evaluate(
                    slotCommitted = true,
                    freshVerifier = false,
                    verification = null,
                    returnedToSupportFormation = true,
                    tpRawAtEnd = readTpBandRaw(committedBitmap),
                )!!
            lastBorrowPostSelectionValidationResult = result
            return borrowPostSelectionValidationStopped(result)
        }

        waitSafe(2.0)
        val acceptedRow = checkNotNull(borrowPostSelectionValidationGate.acceptedTappedRow)
        val verification = AcceptedBorrowSelectionVerifier.verify(acceptedRow, readSelectedSlotRows())
        ButtonClose.click(iu)
        waitSafe(1.5)

        val returnedBitmap = iu.getSourceBitmap()
        val returnedToSupportFormation =
            LabelSupportFormation.check(iu, sourceBitmap = returnedBitmap) &&
                !IconFriendSlotEmpty.check(iu, sourceBitmap = returnedBitmap)
        val result =
            borrowPostSelectionValidationGate.evaluate(
                slotCommitted = true,
                freshVerifier = true,
                verification = verification,
                returnedToSupportFormation = returnedToSupportFormation,
                tpRawAtEnd = readTpBandRaw(returnedBitmap),
            )!!
        lastBorrowPostSelectionValidationResult = result
        return borrowPostSelectionValidationStopped(result)
    }

    private fun borrowPostSelectionValidationStopped(result: BorrowPostSelectionResult): TransitionResult.Failed {
        val identity = result.acceptedRow?.identity ?: "unreadable accepted row"
        MessageLog.i(
            TAG,
            "[NAV] [BORROW-VALIDATION] ${result.status}: accepted=\"${borrowLogText(identity)}\" " +
                "slotCommitted=${result.slotCommitted} freshVerifier=${result.freshVerifier} " +
                "selected=${result.verification?.selectedRow?.character ?: "-"} " +
                "startCareerTapped=${result.startCareerTapped} tp=${result.tpRawAtStart ?: "-"}->${result.tpRawAtEnd ?: "-"} " +
                "tpStatus=${result.tpEvidenceStatus} " +
                "reason=\"${result.reason}\"",
        )
        return TransitionResult.Failed(
            reason = "${result.status}: ${result.reason}. Start Career was suppressed by the armed post-selection validation setting.",
            transition = "SUPPORT_DECK_SCREEN -> PRE_RUN_CONFIRMATION",
            recommendedAction = "Disable the post-selection Borrow validation setting before a normal launch.",
        )
    }

    private fun borrowTapValidationStopped(result: BorrowTapResult): TransitionResult.Failed {
        check(result.suppressed)
        return TransitionResult.Failed(
            reason =
                "LOCATED_VALIDATED_TAP_SUPPRESSED: a fresh Borrow row was accepted and its tap was suppressed by the armed validation setting. " +
                    "No card was selected and Start Career was not pressed.",
            transition = "BORROW_ROW_ACCEPTED -> BORROW_ROW_TAP",
            isRecoverable = true,
            recommendedAction = "Review the validation evidence, then disable Stop Before Borrow Tap before the next production launch.",
        )
    }

    /**
     * Fills the empty friend slot: opens the Borrow Card picker and selects a card (Smart Borrow on
     * the first attempt, else the validated default pick). Bounded by [friendSlotFillAttempts]. The
     * caller must have confirmed [IconFriendSlotEmpty] on [bitmap]. Behavior is the former inline
     * friend-slot block verbatim, so the launch and the rehearsal diagnostic run the exact same
     * borrow. Never presses Start Career.
     */
    private fun fillEmptyFriendSlot(bitmap: Bitmap): TransitionResult {
        if (friendSlotFillAttempts >= 2) {
            return TransitionResult.Failed(
                reason = "Friend slot is empty and the Borrow Card flow failed to fill it after $friendSlotFillAttempts attempts.",
                transition = "SUPPORT_DECK_SCREEN -> PRE_RUN_CONFIRMATION",
                recommendedAction = "Select a friend support card manually, then restart the queue.",
                reasonKey = "BORROW_NEEDS_HAND",
            )
        }
        friendSlotFillAttempts++
        borrowPickerOpenedThisLaunch = true
        supportDeckPostBorrowVerified = false
        MessageLog.i(TAG, "[NAV] Friend slot is empty. Opening the Borrow Card picker (attempt $friendSlotFillAttempts)...")
        IconFriendSlotEmpty.click(iu, sourceBitmap = bitmap)
        waitSafe(2.0)
        val (removeLocation, _) = ButtonBorrowCardRemove.find(iu)
        if (removeLocation != null) {
            // Strict bounded pinned borrow (ported from uma-it-bot/support_deck.rs):
            // When a preferred borrow card is configured, filter Borrow Card by SSR + the card's
            // specialty from the master catalog, enforce Desc sort (MLB first), scan and tap Refresh
            // up to BorrowCardFilterHelper.PINNED_BORROW_MAX_REFRESHES times, and FAIL CLOSED if
            // absent (never silently fall back to a different card).
            val pinnedBorrowName = activePreferredBorrowName()
            if (pinnedBorrowName != null && SettingsHelper.getBooleanSetting("runQueue", "enableSmartBorrow", true)) {
                return tryPinnedBorrowWithFilterAndRefresh(pinnedBorrowName)
            }

            // Smart Borrow (default ON): scroll down through the Borrow Card list, up to
            // MAX_BORROW_SCAN_PAGES, for the best card on the curated priority list and pick it
            // wherever it sits. The scan is bounded, so a card sitting past the last scanned
            // page is not seen - it takes the best card it reaches. First attempt only - if
            // the tap does not commit, the bounded retry must fall back to the default
            // pick instead of repeating the same one. (A pick whose character is already in
            // the deck DOES commit - the duplicate check below handles that.)
            if (SettingsHelper.getBooleanSetting("runQueue", "enableSmartBorrow", true) && friendSlotFillAttempts == 1) {
                when (val pick = trySmartBorrowPick()) {
                    SmartBorrowPickOutcome.Tapped -> {
                        waitSafe(2.0)
                        return TransitionResult.Continue
                    }
                    SmartBorrowPickOutcome.NoPick -> {}
                    is SmartBorrowPickOutcome.TapSuppressed -> return borrowTapValidationStopped(pick.result)
                }
                // The picker was closed on failure; the next iteration reopens it and
                // attempt 2 runs the default pick.
                MessageLog.i(TAG, "[NAV] [BORROW] Smart Borrow made no pick - the retry will use the default pick.")
                waitSafe(1.5)
                return TransitionResult.Continue
            }
            // Prefer the user's strong friend card when it is visible (template:
            // borrow_preferred_card.png). Blind first-row borrows produced measurably
            // weaker careers. Tap at the row's center X, not on the card art, which opens
            // card details.
            val (preferredLocation, _) = IconBorrowPreferredCard.find(iu)
            if (preferredLocation != null) {
                MessageLog.i(TAG, "[NAV] Borrow Card list open. Preferred card row accepted at (540, ${preferredLocation.y.toInt()}).")
                val tap = tapAcceptedBorrowRow(preferredLocation.y, "preferred template row", "borrow_preferred_row")
                if (tap.suppressed) return borrowTapValidationStopped(tap)
            } else {
                // Validated default pick: take the first row that is neither pill-tagged nor an
                // excluded character (the active trainee included). The old blind first-row tap
                // once borrowed the trainee's own card here - the game then disables Start
                // Career and the launch is unrecoverable by clicking.
                //
                // The search walks the bounded list instead of the one visible screen. When the
                // top of the pool is all "! Duplicate Support" rows nothing valid is in view,
                // and stopping there reported "no valid support available" with the rest of the
                // list never read.
                val selection =
                    selectFromBorrowList(borrowWalker()) { text ->
                        borrowTapApproved(text, null, borrowExcludedCharacters, borrowLaunchTraineeTarget)
                    }
                MessageLog.i(
                    TAG,
                    "[NAV] [BORROW] Default pick scan read ${selection.walk.screensInspected} screen(s) over ${selection.walk.pageGestures} page gesture(s); " +
                        "ended ${if (selection.walk.end == BorrowWalkEnd.PICKED) "ROW_ACCEPTED" else selection.walk.end}.",
                )
                val pick = selection.row
                if (pick == null) {
                    ButtonClose.click(iu)
                    return TransitionResult.Failed(
                        reason = "No valid borrowed support available: every Borrow Card row in the scanned list is the active trainee's own character, already refused this launch, or blocked by the game.",
                        transition = "SUPPORT_DECK_SCREEN -> PRE_RUN_CONFIRMATION",
                        recommendedAction = "Follow more trainers or borrow a card of a different character manually, then restart the queue.",
                        reasonKey = "BORROW_NEEDS_HAND",
                    )
                }
                MessageLog.i(
                    TAG,
                    "[NAV] Borrow Card list open. Preferred card not visible; first valid row \"${borrowLogText(pick.second)}\" accepted at (540, ${pick.first.toInt()}).",
                )
                val tap = tapAcceptedBorrowRow(pick.first, pick.second, "borrow_card_first_valid_row")
                if (tap.suppressed) return borrowTapValidationStopped(tap)
                lastBorrowPickEntry = pick.second
            }
            waitSafe(2.0)
        } else {
            MessageLog.w(TAG, "[NAV] Tapped the friend slot but the Borrow Card list did not appear. Re-detecting...")
        }
        return TransitionResult.Continue
    }

    /**
     * Replaces a committed borrow the game flagged as a duplicate ([duplicateDeckPill]) or an
     * active-trainee conflict ([traineeDeckPill], or [viaMessage] when the refusal came from the
     * transient toast rather than a pill): reopens the picker via the friend-slot banner, excludes
     * the refused character, and Smart-Borrows a replacement. Bounded by [borrowDuplicateReplacements].
     * Behavior is the former inline replacement block verbatim. Never presses Start Career.
     */
    private fun performBorrowReplacement(duplicateDeckPill: Boolean, traineeDeckPill: Boolean, viaMessage: Boolean): TransitionResult {
        if (borrowDuplicateReplacements >= MAX_BORROW_DUPLICATE_REPLACEMENTS) {
            return TransitionResult.Failed(
                reason =
                    if (traineeDeckPill || viaMessage) {
                        "INVALID_SUPPORT_FORMATION: the borrowed friend card is the active trainee's own character (the game disables Start Career), and $borrowDuplicateReplacements replacements did not resolve it. No valid borrowed support available."
                    } else {
                        "The borrowed friend card duplicates a character already in the support deck, and $borrowDuplicateReplacements replacements did not resolve it."
                    },
                transition = "SUPPORT_DECK_SCREEN -> PRE_RUN_CONFIRMATION",
                recommendedAction = "Borrow a card of a different character manually, then restart the queue.",
                reasonKey = "BORROW_NEEDS_HAND",
            )
        }
        borrowDuplicateReplacements++
        // The badge row and post-borrow deck verification from before the refused Start Career
        // belonged to the replaced borrow; clear both so the next pass re-verifies the deck slot.
        deckTypeCountsAttempted = false
        deckTypeCountsAtStart = null
        deckTypeCountsFailureReason = null
        supportDeckPostBorrowVerified = false
        val refused = lastBorrowPickEntry?.let { borrowEntryCharacter(it) }
        refused?.let { borrowExcludedCharacters.add(it) }
        lastBorrowPickEntry = null
        if (traineeDeckPill || viaMessage) {
            // Whatever the pick was, the game says it is the trainee's character - make sure
            // the trainee is in the exclusion set even when the pick's OCR text was noisy.
            borrowEntryCharacter(borrowLaunchTraineeTarget).takeIf { it.isNotEmpty() }?.let { borrowExcludedCharacters.add(it) }
            MessageLog.w(
                TAG,
                "[NAV] [BORROW] Smart Borrow rejected candidate: game reported trainee conflict (\"! Trainee\"" +
                    (refused?.let { ", \"$it\"" } ?: "") +
                    "). Candidate excluded for this launch; replacing it (attempt $borrowDuplicateReplacements/$MAX_BORROW_DUPLICATE_REPLACEMENTS)...",
            )
        } else {
            MessageLog.w(
                TAG,
                "[NAV] [BORROW] Smart Borrow rejected candidate: duplicate support" +
                    (refused?.let { " (\"$it\")" } ?: "") +
                    ". Candidate excluded for this launch; replacing it (attempt $borrowDuplicateReplacements/$MAX_BORROW_DUPLICATE_REPLACEMENTS)...",
            )
        }
        val (bannerLocation, _) = LabelFriendSlotBanner.find(iu)
        if (bannerLocation == null) {
            MessageLog.w(TAG, "[NAV] [BORROW] Friend slot banner not found - re-detecting before retrying the replacement.")
            waitSafe(2.0)
            return TransitionResult.Continue
        }
        // Tap the card body above the banner; the banner strip itself may not be tappable.
        CoordinateTap.tap(gestureUtils, bannerLocation.x, bannerLocation.y - 180, "borrow_slot_reopen")
        waitSafe(2.0)
        if (ButtonBorrowCardRemove.find(iu).first == null) {
            MessageLog.w(TAG, "[NAV] [BORROW] Tapped the friend slot but the Borrow Card list did not appear. Re-detecting...")
            return TransitionResult.Continue
        }
        when (val pick = trySmartBorrowPick(replaceMode = true)) {
            SmartBorrowPickOutcome.Tapped -> {
                MessageLog.i(TAG, "[NAV] [BORROW] Smart Borrow selected valid replacement.")
                waitSafe(2.0)
            }
            SmartBorrowPickOutcome.NoPick -> {
                MessageLog.w(TAG, "[NAV] [BORROW] No replacement candidate found - the next pass retries until the replacement budget runs out.")
                waitSafe(1.5)
            }
            is SmartBorrowPickOutcome.TapSuppressed -> return borrowTapValidationStopped(pick.result)
        }
        return TransitionResult.Continue
    }

    /**
     * PRE_RUN_CONFIRMATION: Clicks "Start Career!" button (and handles a potential second confirmation).
     *
     * Detection: ButtonStartCareer / ButtonStartCareerOffset template match.
     * Transition: ButtonStartCareer.click() (template-matched).
     */

    // ---- Trainee Select grid (rotation) ----
    // Tap targets are fractions of the captured bitmap so they hold across both supported configs.
    // Measured from 1080x1920 Trainee Select captures; tune live if a tap misses.
    // Only the top two rows are scanned per page (the third sits on the filter bar — a stray tap
    // there would open the sort dropdown); the swipe overlaps by ~half a row so nothing is skipped.
    private val traineeColFractions = floatArrayOf(0.13f, 0.315f, 0.50f, 0.685f, 0.87f)
    private val traineeRow0Fraction = 0.585f
    private val traineeRowStepFraction = 0.099f
    private val traineeGridRows = 2
    private val traineeMaxSwipes = RosterScanPolicy.MAX_PAGE_SWIPES
    private val traineeMatchThreshold = 0.86

    /**
     * Similarity above which a non-matching cell is close enough to be worth naming in a failure.
     * Sits below [traineeMatchThreshold] by design: the whole point is to surface the band where a
     * name is recognisably hers but did not match.
     */
    private val NEAR_NAME_SIMILARITY = 0.70

    // Preview name banner: white "[Outfit] Name" text on a saturated character-colored pill. x,y,w,h.
    private val traineePreviewRegion = floatArrayOf(0.02f, 0.295f, 0.74f, 0.05f)

    // Header band carrying the "Trainee Select" title (top-left). x,y,w,h fractions.
    private val traineeHeaderRegion = floatArrayOf(0.0f, 0.125f, 0.45f, 0.05f)

    // Centered title bar of the "Umamusume Details" dialog (top-center, above the portrait band that
    // fools traineeHeaderRegion into reading "Trainee"). Read for "DETAILS" to reject that dialog
    // reliably: the real roster header never carries "Details", so this rejects only the dialog. x,y,w,h.
    private val detailsTitleRegion = floatArrayOf(0.18f, 0.02f, 0.64f, 0.07f)

    // Green header band of the post-career "Rewards Collected" dialog. This is one of the
    // full-height list dialogs whose wide bottom-centre Close scores ~0.36 against the standard
    // close templates, so none of Next/OK/Confirm/Close/CloseDialog match it and the screen reads
    // UNKNOWN. On 2026-07-28 it stopped the between-run navigation dead and cost 6h21m of queue
    // time. Detected by its title the same way the Umamusume Details dialog is. x,y,w,h.
    private val rewardsTitleRegion = floatArrayOf(0.15f, 0.02f, 0.70f, 0.06f)

    /** Centre of that dialog's wide Close button, as a fraction of the frame. */
    private val rewardsCloseFraction = floatArrayOf(0.50f, 0.923f)

    /** Centre of the Confirm button on the story-event "Choose Career Mode" screen, as a fraction of
     * the frame (measured 2026-08-19). Its own position, tapped directly so the protected roster
     * window never reaches for the generic ButtonConfirm. */
    private val chooseCareerModeConfirmFraction = floatArrayOf(0.72f, 0.923f)

    /** Centre of the "Next" button at the bottom of the event-period REWARDS points summary, as a
     * fraction of the frame (measured 2026-08-19 on the "Days Flying By" event). The summary does
     * carry a Next button after all - a body tap never advanced it - so this is the coordinate
     * fallback when the Next template misses the event-styled button. */
    private val eventRewardsNextFraction = floatArrayOf(0.50f, 0.923f)

    // ---- Support-deck composition (the [DECK] concentration advisory) ----
    // The deck-selection screen (PRE_RUN_CONFIRMATION) shows a row of support-type icons
    // (Speed, Stamina, Power, Guts, Wit, Friend, Group) each with an "xN" count badge; an absent
    // badge means zero of that type. We read the first five (the stat types) to judge how
    // concentrated the deck is for the build. deckCountColFractions are the box-CENTRE x; the box top
    // is deckCountRowYFraction and extends downward by deckCountBoxH, so it lands on the "xN" text row
    // just under each icon (not the icon glyph). Calibrated against a 1080x1920 deck capture: the 5
    // boxes sit on Speed/Stamina/Power/Guts/Wit (centres ~251/349/447/545/643px, evenly 98px apart), with
    // Friend/Group correctly excluded. The badge row is a fixed legend — every type icon is always
    // drawn in the same slot and just muted when its count is 0, so these fractions are deck-agnostic.
    private val deckStatLabels = arrayOf("Speed", "Stamina", "Power", "Guts", "Wit")
    private val deckCountColFractions = floatArrayOf(0.232f, 0.323f, 0.414f, 0.505f, 0.596f)
    private val deckCountRowYFraction = 0.671f
    private val deckCountBoxW = 0.088f
    private val deckCountBoxH = 0.028f

    // Geometry of the "Deck N" selector label + its left/right arrows on the career-start Support
    // Formation screen (the explicit-deck gate reads/navigates these). Fractions of a 1080x1920
    // capture; the label box is centred on deckNumberColFraction. deckNumberRowYFraction is the box
    // TOP (the read crops downward by deckNumberBoxH). Calibrated 2026-08-13 against a real
    // Support Formation screenshot: the "Deck N" label sits at y ~345..400 (centre ~370). The first
    // estimate 0.20 (box top y=384) sat ~40px below the text and caught only its lower edge / the
    // gap / the top of the first card; 0.177 (box top y~340, box y[340..407]) contains the full
    // "Deck N" text. x/width/height were correct at first estimate and are unchanged.
    private val deckNumberColFraction = 0.18f
    private val deckNumberRowYFraction = 0.177f
    private val deckNumberBoxW = 0.20f
    private val deckNumberBoxH = 0.035f
    private val deckArrowLeftXFraction = 0.05f
    private val deckArrowRightXFraction = 0.955f
    private val deckArrowYFraction = 0.46f

    /**
     * Reads the "Deck N" selector label off the career-start Support Formation screen into an exact
     * 1..10 identity via [SupportDeckSelector.parseDeckLabel], or null when unreadable/ambiguous. The
     * explicit-deck gate treats null as failure (no fuzzy nearest-deck). Never throws except on interrupt.
     */
    /** The launch refusal for an owned deck card of the trainee's own character, or null when no owned slot has the "! Trainee" tag. */
    private fun traineeInDeckFailure(bitmap: Bitmap, requiredDeck: Int?): TransitionResult.Failed? {
        val slot =
            TraineeInDeckProbe.taggedSlots(SparkPixelSampler { x, y -> bitmap.getPixel(x, y) }, bitmap.width, bitmap.height)
                .firstOrNull { it != TraineeInDeckProbe.FRIEND_SLOT } ?: return null
        val deck = (requiredDeck ?: readDeckNumber(bitmap))?.let { "Deck $it" } ?: "The support deck"
        MessageLog.e(TAG, "[SUPPORT_DECK] $deck slot $slot holds a card of the trainee's own character; Start Career is disabled. Stopping before any tap.")
        return TransitionResult.Failed(
            reason = "$deck has a support card of the trainee's own character (slot $slot), so the game keeps Start Career disabled. Start Career was not pressed.",
            transition = "SUPPORT_DECK_SCREEN -> PRE_RUN_CONFIRMATION",
            recommendedAction = "Swap that card or choose another deck, or turn on Auto-Fill Support Deck with Required Support Deck off, then restart the queue.",
            reasonKey = "TRAINEE_IN_DECK",
        )
    }

    private fun readDeckNumber(bitmap: Bitmap): Int? = readDeckNumberWithRaw(bitmap).second

    /**
     * OCRs the "Deck N" selector label, returning the raw OCR text alongside the parsed 1..10 identity
     * ([SupportDeckSelector.parseDeckLabel], null when unreadable/ambiguous). [readDeckNumber] is the
     * parsed-only view the production gate uses; the rehearsal diagnostic uses the raw for its log.
     * Never throws except on interrupt.
     */
    private fun readDeckNumberWithRaw(bitmap: Bitmap): Pair<String, Int?> {
        val boxW = (bitmap.width * deckNumberBoxW).toInt()
        val boxH = (bitmap.height * deckNumberBoxH).toInt()
        val x = (bitmap.width * deckNumberColFraction).toInt() - boxW / 2
        val y = (bitmap.height * deckNumberRowYFraction).toInt()
        return readDeckIdentityFromScreen(
            ocrLabel = {
                iu.performOCROnRegion(
                    bitmap,
                    x,
                    y,
                    boxW,
                    boxH,
                    useThreshold = true,
                    useGrayscale = true,
                    scale = 2.0,
                    debugName = "support_deck_number",
                )
            },
            sampler = SparkPixelSampler { px, py -> bitmap.getPixel(px, py) },
            width = bitmap.width,
            height = bitmap.height,
            onRead = { raw, dotProbe, resolved ->
                MessageLog.i(TAG, formatDeckReadLogLine(raw, dotProbe, resolved))
            },
        )
    }

    /**
     * Taps the Support Formation deck-selector arrow for [direction] and lets the UI settle before the
     * next fresh read. Coordinates are fractions of the current capture (both supported configs render
     * game content at 1080px width).
     */
    private fun tapDeckArrow(direction: SupportDeckSelector.Direction) {
        val bitmap = iu.getSourceBitmap()
        val (x, y) = deckArrowPoint(direction, bitmap.width, bitmap.height)
        CoordinateTap.tap(gestureUtils, x, y, "support_deck_arrow_${direction.name.lowercase()}")
        waitSafe(1.0)
    }

    /** The exact pixel point [tapDeckArrow] taps for [direction] on a [width]x[height] capture. */
    private fun deckArrowPoint(direction: SupportDeckSelector.Direction, width: Int, height: Int): Pair<Double, Double> {
        val xFraction = if (direction == SupportDeckSelector.Direction.LEFT) deckArrowLeftXFraction else deckArrowRightXFraction
        return (width * xFraction).toDouble() to gameY((1920 * deckArrowYFraction).toDouble(), ScreenBand.MIDDLE, width, height)
    }

    /**
     * Read-only diagnostic for calibrating the "Deck N" selector read against a live device. Park the
     * game on the career-start Support Formation screen, enable `debugMode_startDeckNumberReadTest`,
     * and start the bot. Logs the raw OCR, the parsed deck number, and the OCR box so
     * [deckNumberColFraction] / [deckNumberRowYFraction] / deckNumberBox* can be tuned. Taps nothing.
     */
    fun debugDeckNumberRead(injectedUtils: CustomImageUtils) {
        imageUtils = injectedUtils
        val bitmap = iu.getSourceBitmap()
        val boxW = (bitmap.width * deckNumberBoxW).toInt()
        val boxH = (bitmap.height * deckNumberBoxH).toInt()
        val x = (bitmap.width * deckNumberColFraction).toInt() - boxW / 2
        val y = (bitmap.height * deckNumberRowYFraction).toInt()
        val lines =
            formatDeckNumberDiagnosticLines(
                ocrLabel = {
                    iu.performOCROnRegion(bitmap, x, y, boxW, boxH, useThreshold = true, useGrayscale = true, scale = 2.0, debugName = "support_deck_number")
                },
                sampler = SparkPixelSampler { px, py -> bitmap.getPixel(px, py) },
                width = bitmap.width,
                height = bitmap.height,
                boxX = x,
                boxY = y,
                boxW = boxW,
                boxH = boxH,
            )
        for (line in lines) {
            MessageLog.i(TAG, line)
        }
    }

    /**
     * Semantic movement evidence for the Borrow host-recovery swipe: the same ordered row-identity
     * signature [BorrowListWalker] already trusts, not a pixel digest. The Borrow list is known to
     * shift row positions by a few pixels between captures (see [borrowScreenSignature]), so a
     * positional/pixel fingerprint reports movement that never happened and the generic settle
     * verifier can never see two stable identical samples. Recognized requires at least two readable
     * row identities, matching the threshold [BorrowListWalker] itself uses to tell a real screen
     * from noise.
     */
    private fun borrowHostSwipeFingerprint(bitmap: Bitmap): ScreenFingerprint {
        val scan = borrowRowsOnScreen(bitmap)
        return ScreenFingerprint(
            recognized = borrowScreenKeys(scan).size >= 2,
            value = borrowScreenSignature(scan),
        )
    }

    /** Row count implied by a Borrow semantic signature, for a diagnostic log line that never
     * reveals row text, card names, or owner aliases. */
    private fun borrowSemanticRowCount(signature: String): Int = if (signature.isBlank()) 0 else signature.count { it == '|' } + 1

    private fun borrowHostSwipeRequest(bitmap: Bitmap): BoundedSwipe? {
        val startX = bitmap.width * 0.5f
        val startY = bitmap.height * 0.72f
        return BoundedSwipe.fromPixels(
            scope = HostInputScope.BORROW_LIST_SCROLL,
            startX = startX,
            startY = startY,
            endX = startX,
            endY = startY - BORROW_PAGE_SWIPE_PX,
            frameWidth = bitmap.width,
            frameHeight = bitmap.height,
            durationMs = 900,
        )
    }

    /**
     * Sends one host diagnostic swipe only after the Borrow Card picker is proven by its repeated
     * Last Login markers. Before/after movement is judged by the semantic Borrow-list fingerprint
     * (the ordered row-identity signature, see [borrowHostSwipeFingerprint]), which tolerates the
     * few-pixel row drift a positional digest cannot. The signature is never logged or persisted.
     * This path does not select a row, close the picker, or continue the launch.
     */
    internal fun rehearseHostBorrowSwipe(injectedUtils: CustomImageUtils): HostSwipeDiagnosticReport {
        imageUtils = injectedUtils
        val beforeBitmap = iu.getSourceBitmap()
        val before = borrowHostSwipeFingerprint(beforeBitmap)
        val request = borrowHostSwipeRequest(beforeBitmap)
        return runHostSwipeDiagnostic(HostInputScope.BORROW_LIST_SCROLL, before, request) {
            borrowHostSwipeFingerprint(iu.getSourceBitmap())
        }
    }

    /**
     * Sends one host diagnostic swipe only from an already-open Legacy Sparks list. A complete
     * stat/aptitude/unique factor pattern proves the screen before transport is contacted. This path
     * does not open or close the panel, choose a Legacy, or continue the launch.
     */
    internal fun rehearseHostLegacySwipe(injectedUtils: CustomImageUtils): HostSwipeDiagnosticReport {
        imageUtils = injectedUtils
        val beforeBitmap = iu.getSourceBitmap()
        val before = legacyHostSwipeFingerprint(beforeBitmap)
        val startX = beforeBitmap.width * 0.5f
        val startY = 1400f
        val request =
            BoundedSwipe.fromPixels(
                scope = HostInputScope.LEGACY_LIST_SCROLL,
                startX = startX,
                startY = startY,
                endX = startX,
                endY = startY - 124f * 6f,
                frameWidth = beforeBitmap.width,
                frameHeight = beforeBitmap.height,
                durationMs = 900,
            )
        return runHostSwipeDiagnostic(HostInputScope.LEGACY_LIST_SCROLL, before, request) {
            legacyHostSwipeFingerprint(iu.getSourceBitmap())
        }
    }

    private fun runHostSwipeDiagnostic(
        scope: HostInputScope,
        before: ScreenFingerprint,
        request: BoundedSwipe?,
        captureAfter: () -> ScreenFingerprint,
    ): HostSwipeDiagnosticReport {
        if (!before.recognized) return unavailableHostSwipeReport(scope, "SCREEN_NOT_RECOGNIZED")
        if (request == null) return unavailableHostSwipeReport(scope, "INVALID_GEOMETRY")
        val configuration =
            HostInputConfiguration.fromSettings(
                modeRaw = SettingsHelper.getStringSetting("debug", "hostInputMode"),
                pairingCodeRaw = SettingsHelper.getStringSetting("debug", "hostInputPairingCode"),
            ) ?: return unavailableHostSwipeReport(scope, "HOST_INPUT_DISABLED_OR_UNPAIRED")

        HostAdbInputTransport(configuration, BuildConfig.VERSION_NAME).use { transport ->
            val health = transport.health()
            if (health.status != InputExecutionStatus.EXECUTED || !health.foreground || InputCapability.SWIPE !in health.capabilities) {
                val execution = InputExecutionResult(health.status, health.foreground, "HEALTH_NOT_READY")
                return HostSwipeDiagnosticReport(scope, execution, SwipeMovement.UNCERTAIN, before.recognized, afterRecognized = false)
            }
            // Require consecutive fresh recognized samples so list momentum cannot masquerade as movement.
            val settled =
                executeHostSwipeWithSettleVerification(
                    before = before,
                    executeSwipe = { transport.swipe(request) },
                    shouldStop = { !BotService.isRunning || StartModule.queueStopRequested },
                    waitBeforeSample = { waitSafe(it) },
                    captureAfter = captureAfter,
                )
            return HostSwipeDiagnosticReport(scope, settled.execution, settled.movement, before.recognized, settled.stableAfter.recognized)
        }
    }

    private fun unavailableHostSwipeReport(scope: HostInputScope, detailCode: String): HostSwipeDiagnosticReport =
        HostSwipeDiagnosticReport(
            scope = scope,
            execution = InputExecutionResult(InputExecutionStatus.UNAVAILABLE, foreground = false, detailCode = detailCode),
            movement = SwipeMovement.UNCERTAIN,
            beforeRecognized = false,
            afterRecognized = false,
        )

    private fun legacyHostSwipeFingerprint(bitmap: Bitmap): ScreenFingerprint {
        val rows = readLegacySparkRows(SparkPixelSampler { x, y -> bitmap.getPixel(x, y) }, bitmap.height)
        val kinds = rows.map { it.kind }.toSet()
        val recognized =
            rows.size >= 3 &&
                kinds.containsAll(setOf(SparkRowKind.STAT, SparkRowKind.APTITUDE, SparkRowKind.UNIQUE))
        return ScreenFingerprint(recognized, hostDiagnosticPixelFingerprint(bitmap, 0.12f, 0.91f))
    }

    private fun hostDiagnosticPixelFingerprint(bitmap: Bitmap, topFraction: Float, bottomFraction: Float): String {
        if (bitmap.width < 2 || bitmap.height < 2) return ""
        val digest = java.security.MessageDigest.getInstance("SHA-256")
        val left = (bitmap.width * 0.16f).toInt().coerceIn(0, bitmap.width - 1)
        val right = (bitmap.width * 0.84f).toInt().coerceIn(left + 1, bitmap.width)
        val top = (bitmap.height * topFraction).toInt().coerceIn(0, bitmap.height - 1)
        val bottom = (bitmap.height * bottomFraction).toInt().coerceIn(top + 1, bitmap.height)
        val stepX = ((right - left) / 24).coerceAtLeast(1)
        val stepY = ((bottom - top) / 40).coerceAtLeast(1)
        var y = top
        while (y < bottom) {
            var x = left
            while (x < right) {
                val pixel = bitmap.getPixel(x, y)
                digest.update((pixel shr 16).toByte())
                digest.update((pixel shr 8).toByte())
                digest.update(pixel.toByte())
                x += stepX
            }
            y += stepY
        }
        return digest.digest().take(12).joinToString("") { "%02x".format(it.toInt() and 0xff) }
    }

    /**
     * Support-deck selector REHEARSAL diagnostic. Park the game on the career-start Support Formation
     * screen, set Required Support Deck (runQueue.supportDeckIndex) to 1..10, enable
     * `debugMode_startSupportDeckRehearsalTest`, and start the bot. This exercises the EXACT production
     * saved-deck path -- [SupportDeckSelector.run] driven by the production [readDeckNumber] OCR reader
     * and [tapDeckArrow] arrow taps -- to select and positively verify the requested deck, logging
     * every read/tap/decision under [DECK-REHEARSAL]. It then STOPS: it never borrows, never presses
     * Start Career, never enters normal launch navigation, and spends no TP. Smart Borrow is
     * intentionally not rehearsed here (it is entangled with the Start-Career-owning
     * handleSupportDeckScreen loop), so post-borrow verification is out of this diagnostic's scope.
     * Fails closed (logs + returns) on an off/invalid setting, the wrong screen, an unreadable deck, or
     * a selector block. Taps only the saved-deck arrows -- never Start Career.
     */
    internal fun rehearseRequiredSupportDeck(injectedUtils: CustomImageUtils): SupportDeckRehearsalResult {
        imageUtils = injectedUtils
        MessageLog.i(TAG, "[DECK-REHEARSAL] ===== Support-deck selector rehearsal (never presses Start Career) =====")

        val requested = SupportDeckSelector.requestedIndexOrNull(SettingsHelper.getIntSetting("runQueue", "supportDeckIndex", 0))
        if (requested == null) {
            MessageLog.e(TAG, "[DECK-REHEARSAL] Required Support Deck is 0/off; set it to 1..10 in Run Queue settings first. Stopping. ===== end =====")
            return SupportDeckRehearsalResult(SupportDeckRehearsalResult.Status.SETTING_OFF, failureReason = "supportDeckIndex is 0 (off)")
        }
        if (requested !in SupportDeckSelector.MIN_DECK..SupportDeckSelector.MAX_DECK) {
            MessageLog.e(TAG, "[DECK-REHEARSAL] Required Support Deck $requested is outside ${SupportDeckSelector.MIN_DECK}..${SupportDeckSelector.MAX_DECK}. Stopping. ===== end =====")
            return SupportDeckRehearsalResult(SupportDeckRehearsalResult.Status.INVALID_TARGET, requestedDeck = requested, failureReason = "supportDeckIndex $requested outside 1..10")
        }
        if (!LabelSupportFormation.check(iu, sourceBitmap = iu.getSourceBitmap())) {
            MessageLog.e(TAG, "[DECK-REHEARSAL] Not on the career-start Support Formation screen (LabelSupportFormation not matched). Park the game there first. Stopping. ===== end =====")
            return SupportDeckRehearsalResult(SupportDeckRehearsalResult.Status.NOT_ON_SUPPORT_FORMATION, requestedDeck = requested, failureReason = "not on Support Formation")
        }

        var reads = 0
        var taps = 0
        var lastParsed: Int? = null
        val (initialRaw, initialParsed) = readDeckNumberWithRaw(iu.getSourceBitmap())
        reads++
        lastParsed = initialParsed
        MessageLog.i(TAG, "[DECK-REHEARSAL] target=$requested initialRaw='${initialRaw.replace("\n", " ").trim()}' initial=$initialParsed")

        // Production selector, driven by the exact production reader + arrow taps. The lambdas add
        // logging only; the read -> decide -> step -> re-read loop and every fail-closed rule live in
        // SupportDeckSelector.run, and the tap coordinate comes from the same deckArrowPoint the
        // production gate taps. No selector logic is duplicated here.
        val outcome =
            SupportDeckSelector.run(
                requested = requested,
                readDeck = {
                    val (raw, parsed) = readDeckNumberWithRaw(iu.getSourceBitmap())
                    reads++
                    lastParsed = parsed
                    MessageLog.i(TAG, "[DECK-REHEARSAL] read #$reads raw='${raw.replace("\n", " ").trim()}' parsed=$parsed target=$requested")
                    parsed
                },
                tapArrow = { direction ->
                    val bmp = iu.getSourceBitmap()
                    val (ax, ay) = deckArrowPoint(direction, bmp.width, bmp.height)
                    taps++
                    MessageLog.i(TAG, "[DECK-REHEARSAL] tap #$taps action=$direction at (${ax.toInt()},${ay.toInt()}) from=$lastParsed target=$requested step=$taps/${SupportDeckSelector.MAX_STEPS}")
                    tapDeckArrow(direction)
                },
            )

        val result =
            when (outcome) {
                is SupportDeckSelector.Outcome.Verified -> {
                    MessageLog.i(TAG, "[DECK-REHEARSAL] target=$requested final=$lastParsed preBorrowVerified=true (production selector verified the exact deck; no borrow, no Start Career).")
                    SupportDeckRehearsalResult(
                        SupportDeckRehearsalResult.Status.PRE_BORROW_VERIFIED,
                        requestedDeck = requested,
                        initialDeck = initialParsed,
                        finalDeck = lastParsed,
                        selectorSteps = taps,
                        reads = reads,
                        taps = taps,
                        preBorrowVerified = true,
                    )
                }
                is SupportDeckSelector.Outcome.Blocked -> {
                    MessageLog.e(TAG, "[DECK-REHEARSAL] target=$requested final=$lastParsed BLOCKED: ${outcome.reason}. Start Career remains unreachable.")
                    SupportDeckRehearsalResult(
                        SupportDeckRehearsalResult.Status.SELECTOR_BLOCKED,
                        requestedDeck = requested,
                        initialDeck = initialParsed,
                        finalDeck = lastParsed,
                        selectorSteps = taps,
                        reads = reads,
                        taps = taps,
                        failureReason = outcome.reason,
                    )
                }
            }

        MessageLog.i(
            TAG,
            "[DECK-REHEARSAL] SMART_BORROW_REHEARSAL_NOT_INCLUDED: the production Smart Borrow path is " +
                "entangled with the Start-Career-owning handleSupportDeckScreen loop; it needs its own " +
                "contained extraction before it can be rehearsed safely.",
        )
        MessageLog.i(
            TAG,
            "[DECK-REHEARSAL] result: requested=${result.requestedDeck} initial=${result.initialDeck} " +
                "final=${result.finalDeck} steps=${result.selectorSteps} reads=${result.reads} taps=${result.taps} " +
                "preBorrowVerified=${result.preBorrowVerified} smartBorrowAttempted=${result.smartBorrowAttempted} " +
                "postBorrowVerified=${result.postBorrowVerified} status=${result.status}" +
                (result.failureReason?.let { " reason=$it" } ?: "") + " ===== end =====",
        )
        return result
    }

    /**
     * Smart Borrow REHEARSAL diagnostic. Park the game on the career-start Support Formation screen
     * with the visible deck already equal to Required Support Deck (runQueue.supportDeckIndex; select
     * it by hand or with the selector rehearsal first) and the Friends slot EMPTY, then enable
     * `debugMode_startSmartBorrowRehearsalTest` and start the bot. This exercises the EXACT production
     * Smart Borrow sub-flow -- the shared [runBorrowStep] boundary the launch uses (open the empty
     * friend slot and pick, and replace a duplicate / active-trainee conflict borrow) -- then takes a
     * fresh exact post-borrow "Deck N" read and requires it still equals the requested deck. It STOPS
     * there: it never presses Start Career, never enters launch navigation, and spends no TP. Every
     * load-bearing step is logged under [BORROW-REHEARSAL]. Fails closed (logs + returns) on an
     * off/invalid setting, the wrong screen, a pre-borrow deck mismatch, a populated friend slot, a
     * borrow failure, a failure to return to Support Formation, or an unreadable/mismatched post-borrow
     * deck. The saved-deck SELECTOR is intentionally NOT driven here (it has its own rehearsal); the
     * operator establishes the required deck before the rehearsal.
     */
    internal fun rehearseSmartBorrowForRequiredDeck(injectedUtils: CustomImageUtils): SmartBorrowRehearsalResult {
        borrowPostSelectionAuthority = BorrowPostSelectionAuthority.REHEARSAL
        imageUtils = injectedUtils
        MessageLog.i(TAG, "[BORROW-REHEARSAL] ===== Smart Borrow rehearsal (never presses Start Career) =====")

        val requested = SupportDeckSelector.requestedIndexOrNull(SettingsHelper.getIntSetting("runQueue", "supportDeckIndex", 0))
        if (requested == null) {
            MessageLog.e(TAG, "[BORROW-REHEARSAL] Required Support Deck is 0/off; set it to 1..10 in Run Queue settings first. Stopping. ===== end =====")
            return SmartBorrowRehearsalResult(SmartBorrowRehearsalResult.Status.SETTING_OFF, failureReason = "supportDeckIndex is 0 (off)")
        }
        if (requested !in SupportDeckSelector.MIN_DECK..SupportDeckSelector.MAX_DECK) {
            MessageLog.e(TAG, "[BORROW-REHEARSAL] Required Support Deck $requested is outside ${SupportDeckSelector.MIN_DECK}..${SupportDeckSelector.MAX_DECK}. Stopping. ===== end =====")
            return SmartBorrowRehearsalResult(SmartBorrowRehearsalResult.Status.INVALID_TARGET, requestedDeck = requested, failureReason = "supportDeckIndex $requested outside 1..10")
        }
        if (!LabelSupportFormation.check(iu, sourceBitmap = iu.getSourceBitmap())) {
            MessageLog.e(TAG, "[BORROW-REHEARSAL] Not on the career-start Support Formation screen (LabelSupportFormation not matched). Park the game there first. Stopping. ===== end =====")
            return SmartBorrowRehearsalResult(SmartBorrowRehearsalResult.Status.NOT_ON_SUPPORT_FORMATION, requestedDeck = requested, failureReason = "not on Support Formation")
        }

        // Seed the borrow bookkeeping the shared boundary reads/writes. navigate() does this per launch;
        // the diagnostic does not run navigate(), so it establishes the same clean state here. The
        // saved-deck selector is never invoked -- the operator parks the game on the required deck first.
        friendSlotFillAttempts = 0
        borrowDuplicateReplacements = 0
        forceBorrowReplacement = false
        borrowExcludedCharacters.clear()
        lastBorrowPickEntry = null
        requestedSupportDeckIndex = requested
        supportDeckPreBorrowVerified = false
        supportDeckPostBorrowVerified = false
        // Seed the active-trainee exclusion exactly as navigate() does (rotation vs applied preset) so
        // the borrow rejects the trainee's own character the same way the launch does.
        borrowLaunchTraineeTarget =
            if (SettingsHelper.getBooleanSetting("runQueue", "enableTraineeRotation", false)) {
                SettingsHelper.getStringSetting("queueState", "currentTrainee")
            } else {
                SettingsHelper.getStringSetting("general", "appliedPresetTrainee")
            }
        borrowEntryCharacter(borrowLaunchTraineeTarget).takeIf { it.isNotEmpty() }?.let {
            borrowExcludedCharacters.add(it)
            MessageLog.i(TAG, "[BORROW-REHEARSAL] Active trainee \"$it\" excluded from borrow candidates.")
        }
        val smartBorrowEnabled = SettingsHelper.getBooleanSetting("runQueue", "enableSmartBorrow", true)
        if (!smartBorrowEnabled) {
            MessageLog.w(TAG, "[BORROW-REHEARSAL] enableSmartBorrow is OFF; the shared boundary will use the validated default pick instead of the curated Smart Borrow scan.")
        }

        // Pre-borrow exact deck gate: require the visible deck already equals the requested deck. The
        // selector is NOT run here; a stale/unreadable/wrong deck fails closed with zero friend-slot
        // action so nothing is borrowed against the wrong formation.
        val (preRaw, preParsed) = readDeckNumberWithRaw(iu.getSourceBitmap())
        MessageLog.i(TAG, "[BORROW-REHEARSAL] targetDeck=$requested preBorrowRaw='${preRaw.replace("\n", " ").trim()}' preBorrowDeck=$preParsed")
        if (preParsed == null || preParsed != requested) {
            MessageLog.e(TAG, "[BORROW-REHEARSAL] pre-borrow deck ${preParsed ?: "unreadable"} != required $requested; no friend-slot action taken. Stopping. ===== end =====")
            return SmartBorrowRehearsalResult(
                SmartBorrowRehearsalResult.Status.PRE_BORROW_DECK_MISMATCH,
                requestedDeck = requested,
                preBorrowDeck = preParsed,
                failureReason = "pre-borrow deck ${preParsed ?: "unreadable"} != required $requested",
            )
        }
        supportDeckPreBorrowVerified = true

        // Friend-slot precondition: the live proof starts with Friends empty. Require the empty-slot
        // icon before touching anything; a populated slot fails closed rather than replacing an unknown
        // borrowed card.
        if (!IconFriendSlotEmpty.check(iu, sourceBitmap = iu.getSourceBitmap())) {
            MessageLog.e(TAG, "[BORROW-REHEARSAL] Friend slot is not empty; start the rehearsal with an empty Friends slot. Stopping. ===== end =====")
            return SmartBorrowRehearsalResult(
                SmartBorrowRehearsalResult.Status.FRIEND_SLOT_NOT_AVAILABLE,
                requestedDeck = requested,
                preBorrowDeck = preParsed,
                failureReason = "friend slot not empty at start",
            )
        }

        // Drive the SAME shared runBorrowStep boundary the launch uses, in a bounded loop, until it
        // reports no borrow action is needed (null) or fails closed. runBorrowStep never presses Start
        // Career, so this loop cannot start a career. The cap mirrors the outer FSM's per-state limit;
        // the fill/replace budgets inside the boundary (friendSlotFillAttempts, borrowDuplicateReplacements)
        // are the real bounds and fail closed first.
        var friendSlotOpened = false
        var smartBorrowAttempted = false
        var replacementPasses = 0
        var duplicateConflictObserved = false
        var traineeConflictObserved = false
        var borrowComplete = false
        for (pass in 1..MAX_STUCK_ITERATIONS) {
            if (!BotService.isRunning || StartModule.queueStopRequested) {
                MessageLog.w(TAG, "[BORROW-REHEARSAL] Stopped during the borrow loop. ===== end =====")
                return SmartBorrowRehearsalResult(
                    SmartBorrowRehearsalResult.Status.BORROW_PICK_FAILED,
                    requestedDeck = requested,
                    preBorrowDeck = preParsed,
                    friendSlotOpened = friendSlotOpened,
                    smartBorrowAttempted = smartBorrowAttempted,
                    replacementPasses = replacementPasses,
                    duplicateConflictObserved = duplicateConflictObserved,
                    traineeConflictObserved = traineeConflictObserved,
                    failureReason = "stopped during borrow",
                )
            }
            val bitmap = iu.getSourceBitmap()
            val slotEmpty = IconFriendSlotEmpty.check(iu, sourceBitmap = bitmap)
            val duplicatePill = LabelDuplicateSupportDeck.check(iu, sourceBitmap = bitmap)
            val traineePill = !duplicatePill && LabelTraineeConflictDeck.check(iu, sourceBitmap = bitmap)
            MessageLog.i(TAG, "[BORROW-REHEARSAL] pass=$pass slotEmpty=$slotEmpty duplicatePill=$duplicatePill traineePill=$traineePill")
            val step = runBorrowStep(bitmap)
            if (step == null) {
                borrowComplete = true
                break
            }
            // Classify what the shared boundary did this pass from the pre-observed screen state: an
            // empty slot means it filled/picked; a pill (and no empty slot) means it replaced.
            if (slotEmpty) {
                friendSlotOpened = true
                smartBorrowAttempted = true
                MessageLog.i(TAG, "[BORROW-REHEARSAL] friendSlotOpened=true smartBorrowAttempted=true")
            } else if (duplicatePill || traineePill) {
                if (duplicatePill) duplicateConflictObserved = true
                if (traineePill) traineeConflictObserved = true
                smartBorrowAttempted = true
                if (step is TransitionResult.Continue) {
                    replacementPasses++
                    MessageLog.i(TAG, "[BORROW-REHEARSAL] replacement pass $replacementPasses (duplicate=$duplicatePill trainee=$traineePill)")
                }
            }
            if (step is TransitionResult.Failed) {
                MessageLog.e(TAG, "[BORROW-REHEARSAL] borrow step failed: ${step.reason}. Start Career not reachable. Stopping. ===== end =====")
                return SmartBorrowRehearsalResult(
                    SmartBorrowRehearsalResult.Status.BORROW_PICK_FAILED,
                    requestedDeck = requested,
                    preBorrowDeck = preParsed,
                    friendSlotOpened = friendSlotOpened,
                    smartBorrowAttempted = smartBorrowAttempted,
                    replacementPasses = replacementPasses,
                    duplicateConflictObserved = duplicateConflictObserved,
                    traineeConflictObserved = traineeConflictObserved,
                    failureReason = step.reason,
                )
            }
        }

        if (!borrowComplete) {
            MessageLog.e(TAG, "[BORROW-REHEARSAL] borrow did not settle within $MAX_STUCK_ITERATIONS passes. Stopping. ===== end =====")
            return SmartBorrowRehearsalResult(
                SmartBorrowRehearsalResult.Status.RETURN_TO_SUPPORT_FORMATION_FAILED,
                requestedDeck = requested,
                preBorrowDeck = preParsed,
                friendSlotOpened = friendSlotOpened,
                smartBorrowAttempted = smartBorrowAttempted,
                replacementPasses = replacementPasses,
                duplicateConflictObserved = duplicateConflictObserved,
                traineeConflictObserved = traineeConflictObserved,
                failureReason = "borrow did not settle in $MAX_STUCK_ITERATIONS passes",
            )
        }

        // Return-to-Support-Formation gate on a fresh capture: the borrow is done only when the screen
        // is the Support Formation again AND the friend slot is filled.
        val doneBitmap = iu.getSourceBitmap()
        val onFormation = LabelSupportFormation.check(iu, sourceBitmap = doneBitmap)
        val slotStillEmpty = IconFriendSlotEmpty.check(iu, sourceBitmap = doneBitmap)
        val smartBorrowSelected = !slotStillEmpty
        MessageLog.i(TAG, "[BORROW-REHEARSAL] returnedToSupportFormation=$onFormation slotStillEmpty=$slotStillEmpty smartBorrowSelected=$smartBorrowSelected")
        if (!onFormation || slotStillEmpty) {
            MessageLog.e(TAG, "[BORROW-REHEARSAL] did not return to a filled Support Formation after the borrow. Stopping. ===== end =====")
            return SmartBorrowRehearsalResult(
                SmartBorrowRehearsalResult.Status.RETURN_TO_SUPPORT_FORMATION_FAILED,
                requestedDeck = requested,
                preBorrowDeck = preParsed,
                friendSlotOpened = friendSlotOpened,
                smartBorrowAttempted = smartBorrowAttempted,
                smartBorrowSelected = smartBorrowSelected,
                replacementPasses = replacementPasses,
                duplicateConflictObserved = duplicateConflictObserved,
                traineeConflictObserved = traineeConflictObserved,
                returnedToSupportFormation = onFormation,
                failureReason = "not on a filled Support Formation after borrow",
            )
        }

        // Post-borrow EXACT deck verification: fresh read via the exact production reader; require it
        // still equals the requested deck. This is the same read + comparison the launch's Start Career
        // gate performs (readDeckNumber delegates to readDeckNumberWithRaw; null or != required fails).
        val (postRaw, postParsed) = readDeckNumberWithRaw(doneBitmap)
        MessageLog.i(TAG, "[BORROW-REHEARSAL] postBorrowRaw='${postRaw.replace("\n", " ").trim()}' postBorrowDeck=$postParsed target=$requested")
        val result =
            when {
                postParsed == null ->
                    SmartBorrowRehearsalResult(
                        SmartBorrowRehearsalResult.Status.POST_BORROW_DECK_UNREADABLE,
                        requestedDeck = requested,
                        preBorrowDeck = preParsed,
                        friendSlotOpened = friendSlotOpened,
                        smartBorrowAttempted = smartBorrowAttempted,
                        smartBorrowSelected = smartBorrowSelected,
                        replacementPasses = replacementPasses,
                        duplicateConflictObserved = duplicateConflictObserved,
                        traineeConflictObserved = traineeConflictObserved,
                        returnedToSupportFormation = true,
                        postBorrowDeck = null,
                        failureReason = "post-borrow deck unreadable",
                    )
                postParsed != requested ->
                    SmartBorrowRehearsalResult(
                        SmartBorrowRehearsalResult.Status.POST_BORROW_DECK_MISMATCH,
                        requestedDeck = requested,
                        preBorrowDeck = preParsed,
                        friendSlotOpened = friendSlotOpened,
                        smartBorrowAttempted = smartBorrowAttempted,
                        smartBorrowSelected = smartBorrowSelected,
                        replacementPasses = replacementPasses,
                        duplicateConflictObserved = duplicateConflictObserved,
                        traineeConflictObserved = traineeConflictObserved,
                        returnedToSupportFormation = true,
                        postBorrowDeck = postParsed,
                        failureReason = "post-borrow deck $postParsed != required $requested",
                    )
                else -> {
                    supportDeckPostBorrowVerified = true
                    SmartBorrowRehearsalResult(
                        SmartBorrowRehearsalResult.Status.POST_BORROW_VERIFIED,
                        requestedDeck = requested,
                        preBorrowDeck = preParsed,
                        friendSlotOpened = friendSlotOpened,
                        smartBorrowAttempted = smartBorrowAttempted,
                        smartBorrowSelected = smartBorrowSelected,
                        replacementPasses = replacementPasses,
                        duplicateConflictObserved = duplicateConflictObserved,
                        traineeConflictObserved = traineeConflictObserved,
                        returnedToSupportFormation = true,
                        postBorrowDeck = postParsed,
                        postBorrowVerified = true,
                    )
                }
            }

        MessageLog.i(
            TAG,
            "[BORROW-REHEARSAL] result: requested=${result.requestedDeck} preBorrow=${result.preBorrowDeck} " +
                "friendSlotOpened=${result.friendSlotOpened} smartBorrowAttempted=${result.smartBorrowAttempted} " +
                "smartBorrowSelected=${result.smartBorrowSelected} replacementPasses=${result.replacementPasses} " +
                "duplicateConflict=${result.duplicateConflictObserved} traineeConflict=${result.traineeConflictObserved} " +
                "returnedToSupportFormation=${result.returnedToSupportFormation} postBorrow=${result.postBorrowDeck} " +
                "postBorrowVerified=${result.postBorrowVerified} status=${result.status}" +
                (result.failureReason?.let { " reason=$it" } ?: "") + " ===== end =====",
        )
        return result
    }

    /** Raw OCR of the header band (carries the "Trainee Select" title). */
    private fun readTraineeHeaderText(bitmap: Bitmap): String {
        return try {
            iu.performOCROnRegion(
                bitmap,
                (bitmap.width * traineeHeaderRegion[0]).toInt(),
                gameY((1920 * traineeHeaderRegion[1]).toDouble(), ScreenBand.TOP, bitmap.width, bitmap.height).toInt(),
                (bitmap.width * traineeHeaderRegion[2]).toInt(),
                (bitmap.height * traineeHeaderRegion[3]).toInt(),
                useThreshold = false,
                useGrayscale = true,
                scale = 2.0,
                debugName = "nav_trainee_select_header",
            )
        } catch (e: InterruptedException) {
            throw e
        } catch (_: Exception) {
            ""
        }
    }

    /**
     * Header OCR detector for the Trainee Select roster. The "Trainee Select" title sits top-left;
     * we only need the word "Trainee" to discriminate it from every other launch screen.
     */
    private fun isTraineeSelectScreen(bitmap: Bitmap): Boolean {
        val header = readTraineeHeaderText(bitmap).uppercase()
        if (!header.contains("TRAINEE")) return false
        // The in-career trainee EVENT banner ("Trainee Event / <event name>") sits in the same
        // header band and also reads "Trainee". A queue launch that starts while the game is
        // parked on an event dialog (an interrupted launch resumed onto one, 2026-07-27) then
        // ran a roster scan against the event screen, tapping grid cells into the event choices
        // until the launch failed. The roster header is "Trainee Select" and never "Event".
        if (header.contains("EVENT")) {
            MessageLog.i(TAG, "[NAV] Rejected Trainee Select detection: the header reads a trainee EVENT banner (\"${header.take(40)}\").")
            return false
        }
        // Primary, OCR-free discriminator: any open game dialog (incl. the "Umamusume Details" card)
        // renders the title-gradient banner that DialogUtils template-matches; the full-screen Trainee
        // Select roster never does. This rejects the dialog before the brittle title/Close OCR below
        // can false-positive. The latch in detectScreenState already prevents this method from being
        // called once the career has started, so this is belt-and-suspenders for the pre-deck window.
        if (DialogUtils.check(iu, sourceBitmap = bitmap)) {
            MessageLog.i(TAG, "[NAV] Rejected Trainee Select detection: a dialog title-gradient banner is present (not the full-screen roster).")
            return false
        }
        // Disambiguate the "Umamusume Details" dialog, which shares the [Outfit] Name + stats + Track/
        // Distance/Style layout and whose character PORTRAIT sits in the traineeHeaderRegion band — the
        // portrait makes Tesseract hallucinate "Trainee", false-detecting the dialog as the roster
        // screen. The Close-button template does NOT always match the dialog's big "Close" button, so
        // the Close reject below can sail past it and the scan reads the aptitude row "Track Turf Dirt"
        // as a name, killing the queue under match-or-stop. The reliable positive signal is the
        // dialog's own centered "Umamusume Details" title, which the real roster header never carries;
        // read it first, and keep the Close reject as a secondary net.
        val detailsTitle =
            try {
                iu.performOCROnRegion(
                    bitmap,
                    (bitmap.width * detailsTitleRegion[0]).toInt(),
                    (bitmap.height * detailsTitleRegion[1]).toInt(),
                    (bitmap.width * detailsTitleRegion[2]).toInt(),
                    (bitmap.height * detailsTitleRegion[3]).toInt(),
                    useThreshold = false,
                    useGrayscale = true,
                    scale = 2.0,
                    debugName = "nav_details_title",
                )
            } catch (e: InterruptedException) {
                throw e
            } catch (_: Exception) {
                ""
            }
        if (detailsTitle.uppercase().contains("DETAIL")) {
            MessageLog.i(TAG, "[NAV] Rejected Trainee Select detection: read the \"Umamusume Details\" dialog title (\"${detailsTitle.replace("\n", " ").trim()}\").")
            return false
        }
        if (ButtonClose.check(iu, sourceBitmap = bitmap) || ButtonCloseDialog.check(iu, sourceBitmap = bitmap)) return false
        return true
    }

    /**
     * Read-only diagnostic for calibrating the Trainee Select reads against a live device. Captures
     * the current screen and logs what the header detector and the name-banner color OCR read, the
     * match score against the recorded target (if any), and the computed grid tap targets — WITHOUT
     * tapping anything. Driven by the `debugMode_startTraineeSelectTest` debug toggle: park the game
     * on the Trainee Select screen, enable it, and start the bot.
     *
     * @param injectedUtils the running bot's image utils.
     */
    fun debugTraineeSelectRead(injectedUtils: CustomImageUtils) {
        imageUtils = injectedUtils
        val bitmap = iu.getSourceBitmap()
        MessageLog.i(TAG, "[ROTATION-TEST] ===== Trainee Select read-only diagnostic (${bitmap.width}x${bitmap.height}) =====")

        val headerRaw = readTraineeHeaderText(bitmap).replace("\n", " ").trim()
        MessageLog.i(TAG, "[ROTATION-TEST] Header OCR='$headerRaw' -> detectedTraineeSelect=${headerRaw.uppercase().contains("TRAINEE")}")

        val banner = readTraineePreviewName()
        MessageLog.i(TAG, "[ROTATION-TEST] Name banner OCR='$banner'")

        val target = SettingsHelper.getStringSetting("queueState", "currentTrainee")
        if (target.isNotBlank() && banner.isNotBlank()) {
            val score = TraineeNameMatcher.score(target, banner)
            MessageLog.i(TAG, "[ROTATION-TEST] target='$target' vs banner score=${"%.3f".format(score)} (accept >= $traineeMatchThreshold)")
        } else {
            MessageLog.i(TAG, "[ROTATION-TEST] No currentTrainee target set; check the raw banner read above by eye.")
        }

        val sb = StringBuilder("[ROTATION-TEST] Computed grid tap targets (NOT tapped): ")
        for (row in 0 until traineeGridRows) {
            for (col in traineeColFractions.indices) {
                val x = (bitmap.width * traineeColFractions[col]).toInt()
                val y = (bitmap.height * (traineeRow0Fraction + row * traineeRowStepFraction)).toInt()
                sb.append("[$col,$row]=($x,$y) ")
            }
        }
        MessageLog.i(TAG, sb.toString())
        MessageLog.i(TAG, "[ROTATION-TEST] ===== end =====")
    }

    /**
     * Reads the five stat-type counts off a verified 6-slot Support Formation screen.
     *
     * Prefers [SupportDeckTypeProbe.readDeck] (chrome gate + active legend + 6 card top-right type
     * badges), which requires no OCR whenever Power and Friend are not simultaneously active. When
     * both Power and Friend are active, falls back to exact digit-half OCR on the "xN" row and
     * accepts the result only if the full OCR row agrees with every resolved pixel stat and legend.
     */
    private fun readDeckTypeCounts(bitmap: Bitmap): IntArray? = readDeckTypeCountsWithReason(bitmap).first

    private fun readDeckTypeCountsWithReason(bitmap: Bitmap): Pair<IntArray?, String?> {
        val pixelAttempt =
            SupportDeckTypeProbe.readDeckWithReason(
                SparkPixelSampler { x, y -> bitmap.getPixel(x, y) },
                bitmap.width,
                bitmap.height,
            )
        val pixelRead = pixelAttempt.read ?: return null to pixelAttempt.failureReason
        if (pixelRead.exactCounts != null) return pixelRead.exactCounts to null

        val raws = ArrayList<String>(deckCountColFractions.size)
        val boxW = (bitmap.width * deckCountBoxW).toInt()
        val digitW = (boxW * 0.58).toInt().coerceAtLeast(1)
        val boxH = (bitmap.height * deckCountBoxH).toInt()
        val y = (bitmap.height * deckCountRowYFraction).toInt()
        for (i in deckCountColFractions.indices) {
            val boxLeft = (bitmap.width * deckCountColFractions[i]).toInt() - boxW / 2
            val digitLeft = boxLeft + (boxW - digitW)
            val raw =
                try {
                    iu.performOCROnRegion(
                        bitmap,
                        digitLeft,
                        y,
                        digitW,
                        boxH,
                        useThreshold = true,
                        useGrayscale = true,
                        scale = 3.0,
                        ocrEngine = "tesseract_digits",
                        debugName = "deck_count_${deckStatLabels[i]}",
                    )
                } catch (e: InterruptedException) {
                    throw e
                } catch (_: Exception) {
                    ""
                }
            raws.add(raw)
        }
        val ocrCounts = parseDeckTypeCounts(raws, activeLegend = pixelRead.activeLegend)
        val resolved = SupportDeckTypeProbe.resolveDeckTypeCounts(pixelRead, ocrCounts)
        if (resolved != null) return resolved to null
        val rawSummary = raws.joinToString(",") { it.trim().replace("\n", " ").ifEmpty { "-" } }
        return null to "Power and Friend both active; OCR count fallback failed (raw=[$rawSummary])"
    }

    /**
     * One read per launch, at the Start Career tap of the Support Formation screen, where the badges
     * are. Always captures deck types for the launch deck record on career scenarios; logs the
     * advisory concentration warning only when `enableDeckConcentrationCheck` is on.
     */
    private fun readDeckTypeCountsOnce(capture: () -> Bitmap) {
        if (deckTypeCountsAttempted) return
        val scenario = SettingsHelper.getStringSetting("general", "scenario")
        if (scenario == "Daily Races" || scenario == "Team Trials") return
        deckTypeCountsAttempted = true
        val (counts, failureReason) =
            try {
                readDeckTypeCountsWithReason(capture())
            } catch (e: InterruptedException) {
                throw e
            } catch (e: Exception) {
                null to "exception: ${e.message ?: e.javaClass.simpleName}"
            }
        deckTypeCountsAtStart = counts
        deckTypeCountsFailureReason = failureReason
        if (counts == null) {
            MessageLog.w(TAG, "[DECK] Support deck type counts could not be read (${failureReason ?: "no count badge read"}); the run continues normally.")
            return
        }
        if (SettingsHelper.getBooleanSetting("training", "enableDeckConcentrationCheck", false)) {
            checkDeckConcentration(counts, scenario)
        }
    }

    /**
     * Logs an advisory warning when the read support-deck composition looks too spread for the
     * build. A spread deck (few same-type cards on the build facility) cannot generate the
     * friendship/rainbow trainings a stacked deck does, so its careers under-perform. Advisory
     * only: every failure path is swallowed so the career launch is never blocked.
     *
     * Scenario-aware: Trackblazer decks are intentionally spread and run on Race Bonus, not rainbow
     * concentration, so the count is informational there (the Race-Bonus gate is a separate check).
     * Unity Cup gets extra non-rainbow growth from team mechanics, so its floor is one lower.
     */
    private fun checkDeckConcentration(counts: IntArray, scenario: String) {
        try {
            val breakdown = deckStatLabels.indices.joinToString(", ") { "${deckStatLabels[it]}=${counts[it]}" }

            if (scenario == "Trackblazer") {
                MessageLog.i(
                    TAG,
                    "[DECK] Support deck: $breakdown. Trackblazer is Race-Bonus-driven, not rainbow-concentration-driven, so the count is informational here (the Race Bonus check is separate).",
                )
                return
            }

            // Resolve the build's core stat from the preset (spark focus first, then top priority).
            val core =
                SettingsHelper.getStringArraySetting("training", "focusOnSparkStatTarget").firstOrNull()
                    ?: SettingsHelper.getStringArraySetting("training", "statPrioritization").firstOrNull()
            val coreIndex = core?.let { c -> deckStatLabels.indexOfFirst { it.equals(c, ignoreCase = true) } } ?: -1
            if (coreIndex < 0) {
                MessageLog.i(TAG, "[DECK] Support deck: $breakdown. Build core stat unresolved (no focusOnSparkStatTarget/statPrioritization); skipping the concentration warning.")
                return
            }

            val baseFloor = SettingsHelper.getIntSetting("training", "deckConcentrationCardFloor", 4)
            val floor = if (scenario == "Unity Cup") maxOf(1, baseFloor - 1) else baseFloor
            val coreCount = counts[coreIndex]
            val coreLabel = deckStatLabels[coreIndex]

            if (coreCount < floor) {
                MessageLog.w(
                    TAG,
                    "[DECK] Likely rainbow-starved deck for a $coreLabel build: only $coreCount $coreLabel support card(s), want >= $floor for $scenario. Full deck: $breakdown. " +
                        "A spread deck makes few $coreLabel rainbows, which the training scorer needs for big stat turns. Consider 4-5 $coreLabel cards. (Advisory only: the run continues.)",
                )
            } else {
                MessageLog.i(TAG, "[DECK] Deck concentration OK for a $coreLabel build: $coreCount $coreLabel card(s) (floor $floor for $scenario). Full deck: $breakdown.")
            }
        } catch (e: InterruptedException) {
            throw e
        } catch (e: Exception) {
            MessageLog.w(TAG, "[DECK] Concentration check skipped (read failed: ${e.message}). The run continues normally.")
        }
    }

    /**
     * What this launch read of its deck, for the career that adopts this launch id ([LaunchDeckObservation.forCareer]).
     * Nothing new is read: the deck slot is the required deck the formation gate verified before and after the borrow,
     * [typeCounts] is the Support Formation pixel/OCR type count read taken before tapping Start Career, and the borrow
     * is the last row tap sent.
     */
    private fun buildLaunchDeckObservation(typeCounts: IntArray?): LaunchDeckObservation? {
        val launchTxId = LaunchTransactionGate.pending?.id ?: return null
        val requiredDeck = requestedSupportDeckIndex
        val postBorrowVerified = supportDeckPostBorrowVerified || (requiredDeck != null && lastBuildAwareLaunchResult?.deckNumberAtEnd == requiredDeck)
        val pinnedName = activePreferredBorrowName()
        return assembleLaunchDeckObservation(
            launchTxId = launchTxId,
            requiredDeck = requiredDeck,
            supportDeckPreBorrowVerified = supportDeckPreBorrowVerified,
            postBorrowVerified = postBorrowVerified,
            typeCounts = typeCounts,
            typeCountsAttempted = deckTypeCountsAttempted,
            typeCountsFailureReason = deckTypeCountsFailureReason,
            launchBorrowTap = launchBorrowTap,
            borrowPickerOpenedThisLaunch = borrowPickerOpenedThisLaunch,
            curatedBorrows = listOfNotNull(pinnedName) + SmartBorrowList.priority,
        )
    }

    /**
     * Only after the Start Career click was sent: a launch that failed or was stopped before it leaves nothing, so a career the
     * player then starts by hand (which adopts the still pending launch id) records "not observed" rather than this deck.
     */
    private fun publishLaunchDeckObservation(observation: LaunchDeckObservation?) {
        LaunchDeckObservation.latest = observation
        if (observation == null) {
            runCatching {
                StartModule.setQueueStateValue(
                    context,
                    com.steve1316.uma_android_automation.bot.LAUNCH_DECK_OBSERVATION_SETTING,
                    "",
                )
            }
            return
        }
        val scenarioToken = SettingsHelper.getStringSetting("general", "scenario").trim()
        val traineeToken = borrowLaunchTraineeTarget.trim()
        if (traineeToken.isNotEmpty() && scenarioToken.isNotEmpty()) {
            runCatching {
                StartModule.setQueueStateValue(
                    context,
                    com.steve1316.uma_android_automation.bot.LAUNCH_DECK_OBSERVATION_SETTING,
                    com.steve1316.uma_android_automation.bot.persistedLaunchDeckValue(
                        observation = observation,
                        trainee = traineeToken,
                        scenario = scenarioToken,
                        atMs = System.currentTimeMillis(),
                    ),
                )
            }
        } else {
            runCatching {
                StartModule.setQueueStateValue(
                    context,
                    com.steve1316.uma_android_automation.bot.LAUNCH_DECK_OBSERVATION_SETTING,
                    "",
                )
            }
        }
        MessageLog.i(TAG, launchDeckLogLine(observation))
    }

    /**
     * Read-only diagnostic for calibrating the deck-composition count read against a live device.
     * Park the game on the deck-selection screen (the one with Start Career! / Perks), enable
     * `debugMode_startDeckStatReadTest`, and start the bot. Logs every stat count and its OCR box so
     * the [deckCountColFractions] / [deckCountRowYFraction] / box-size estimates can be tuned.
     */
    fun debugDeckStatRead(injectedUtils: CustomImageUtils) {
        imageUtils = injectedUtils
        val bitmap = iu.getSourceBitmap()
        MessageLog.i(TAG, "[DECK-TEST] ===== Deck composition read-only diagnostic (${bitmap.width}x${bitmap.height}) =====")
        val counts = readDeckTypeCounts(bitmap)
        val y = (bitmap.height * deckCountRowYFraction).toInt()
        deckStatLabels.forEachIndexed { i, label ->
            val cx = (bitmap.width * deckCountColFractions[i]).toInt()
            MessageLog.i(TAG, "[DECK-TEST] $label: count=${counts?.get(i) ?: "unread"} (box centre x=$cx, y=$y)")
        }
        val core =
            SettingsHelper.getStringArraySetting("training", "focusOnSparkStatTarget").firstOrNull()
                ?: SettingsHelper.getStringArraySetting("training", "statPrioritization").firstOrNull()
        MessageLog.i(TAG, "[DECK-TEST] Build core stat (from preset) = ${core ?: "unresolved"}")
        MessageLog.i(TAG, "[DECK-TEST] If any count is wrong, tune deckCountColFractions / deckCountRowYFraction / deckCountBox*. ===== end =====")
    }

    /**
     * Marks that THIS navigate attempt roster-verified the trainee at Trainee Select, so the
     * Start-Career gates (Legacy Select, Support Deck, Pre-Run Confirmation) may advance. Called only
     * from the three verified-advance points in [handleTraineeSelectScreen], each reached solely after
     * a confident name match. The single-run identity latch is set for a targeted single run only; the
     * roster-liveness expectation clears for BOTH single-run and rotation, since either way the launch
     * no longer owes a Trainee Select once the roster is verified and advanced.
     */
    private fun markSingleRunTraineeVerified() {
        if (singleRunTraineeTarget.isNotBlank()) {
            singleRunTraineeSelectHandled = true
        }
        rosterSelectionPending = false
    }

    /**
     * TRAINEE_SELECT_SCREEN (rotation only): pick the rotation trainee in-game and verify her name
     * before advancing. Taps each roster thumbnail, reads the preview name banner, and Jaro-Winkler
     * matches it against the target the queue recorded (queueState.currentTrainee). On a confident
     * match the tap has already selected her, so we click Next; if the whole grid scans out with no
     * match it STOPS rather than risk running the wrong trainee under this trainee's settings.
     */
    private fun handleTraineeSelectScreen(): TransitionResult {
        // A single-run launch (Game.kt auto-navigation with an applied-preset expectation) must NOT
        // read queueState: an interrupted queue leaves a stale currentTrainee behind, and hunting
        // that stale target is exactly how a Rudolf single run nearly launched El Condor under his
        // settings (2026-07-09, twice - the rotation flag stays on when only the queue toggle is off).
        val singleRunMode = singleRunTraineeTarget.isNotBlank()
        val target = if (singleRunMode) singleRunTraineeTarget else SettingsHelper.getStringSetting("queueState", "currentTrainee")
        // Sibling outfits to skip: a bare base-name target ("El Condor Pasa") is outfit-insensitive and
        // would otherwise match an owned outfit's banner ("[Kukulkan Warrior] El Condor Pasa"). The
        // frontend supplies the names; empty for outfit-specific or pre-existing entries (old behavior).
        val excludeOutfits =
            (if (singleRunMode) singleRunTraineeTargetExcludes else SettingsHelper.getStringSetting("queueState", "currentTraineeExcludes"))
                .split("\n").map { it.trim() }.filter { it.isNotEmpty() }
        if (target.isBlank()) {
            return TransitionResult.Failed(
                reason = "On Trainee Select but no target trainee recorded (queueState.currentTrainee empty); cannot choose safely.",
                transition = "TRAINEE_SELECT_SCREEN -> LEGACY_SELECT_SCREEN",
                recommendedAction = "Configure trainee rotation, or manually select the trainee and restart the queue.",
            )
        }
        MessageLog.i(TAG, "[ROTATION] Trainee Select: target '$target'${if (singleRunMode) " (applied preset, single run)" else ""}.")

        // Rotation disarms its queue-managed missed-detection backstop on handler entry (unchanged
        // behavior). The single-run mirror is deliberately NOT disarmed here: for a targeted single
        // run, singleRunTraineeSelectHandled must mean "the target was factually verified on this
        // attempt", not merely "the handler ran". It is set only at the verified-advance points
        // below, where a confirmed name match precedes the Next tap; a no-match returns Failed and
        // never sets it, so the Legacy Select / Support Deck / Pre-Run Confirmation backstops stay
        // armed even if this handler bailed mid-hunt.
        if (!singleRunMode) {
            StartModule.setRotationSwitchPending(context, false)
        }

        // Fast path: the game pre-highlights the last trainee, so within a trainee's block (no
        // switch) the target is already selected and the preview already reads her name. Confirm it
        // and advance without disturbing the grid - no scan, no risk of changing the selection.
        // The first skipped sibling-outfit banner of the target's character.
        var excludedOutfitSeen: String? = null
        var excludedBannerSeen = ""
        fun noteExcluded(banner: String) {
            if (excludedOutfitSeen != null) return
            excludedOutfitSeen = TraineeNameMatcher.excludedOutfitOf(target, banner, excludeOutfits, traineeMatchThreshold)
            if (excludedOutfitSeen != null) excludedBannerSeen = TraineeNameMatcher.bannerForLog(banner)
        }

        fun isTargetAnchorRead(banner: String): Boolean {
            if (excludeOutfits.any { TraineeNameMatcher.hasOutfit(banner, it) }) noteExcluded(banner)
            return TraineeNameMatcher.isTargetBanner(target, banner, excludeOutfits, traineeMatchThreshold)
        }

        val current = readTraineePreviewName()
        val currentExcluded = excludeOutfits.any { TraineeNameMatcher.hasOutfit(current, it) }
        if (currentExcluded) noteExcluded(current)
        if (!currentExcluded && current.isNotBlank() && TraineeNameMatcher.score(target, current) >= traineeMatchThreshold) {
            MessageLog.i(TAG, "[ROTATION] Target already selected ('$current'). Advancing.")
            if (ButtonNext.click(iu)) {
                markSingleRunTraineeVerified()
                waitSafe(2.0)
                return TransitionResult.Continue
            }
            return TransitionResult.Failed(
                reason = "Target trainee '$current' already selected but the Next click failed.",
                transition = "TRAINEE_SELECT_SCREEN -> LEGACY_SELECT_SCREEN",
                recommendedAction = "Manually press Next and restart the queue.",
            )
        }

        var bestScore = 0.0
        var bestLabel = ""
        var nearestSim = 0.0
        var nearestLabel = ""
        var nearestCell = ""
        val seen = HashSet<String>()

        anchorTraineeGridTop(::isTargetAnchorRead)?.let { return it }

        // Remembered-position jump: the roster order is stable between careers and the page swipe is a
        // fixed-distance drag, so the cell where this trainee was found last time is almost always
        // still hers. Swipe straight down to that page and tap only that cell; the same preview-OCR
        // threshold as the scan verifies the selection, so a miss (new pull, re-sort) costs nothing
        // but the jump and falls back to the full scan below. Measured: a full scan runs ~90s, this
        // path ~10s past the anchor.
        // Positions live in TraineePositionStore (a flat file), NOT in settings rows: the settings
        // variant provably saved and committed but was never readable by the next queue - see the
        // store's kdoc for the investigation summary.
        val posKey = target.lowercase().replace(Regex("[^a-z0-9]"), "")
        val remembered =
            TraineePositionStore.parseCell(
                TraineePositionStore.get(context, posKey),
                maxPage = traineeMaxSwipes,
                colCount = traineeColFractions.size,
                rowCount = traineeGridRows,
            )
        if (remembered != null) {
            val (rPage, rCol, rRow) = remembered
            MessageLog.i(TAG, "[ROTATION] Trying remembered position page=$rPage cell=($rCol,$rRow) for '$target'.")
            // Measured page swipes: an unverified drag the list physics ate used to land the jump
            // a page short, guaranteeing the preview mismatch and the 90-second fallback scan.
            // With each swipe verified to have moved, the page arithmetic actually holds.
            var jumpBitmap = iu.getSourceBitmap()
            for (i in 1..rPage) {
                val swipe = swipeTraineeGridMeasured(pageDown = true)
                jumpBitmap = swipe.after
                val moved = swipe.deltaPx == null || Math.abs(swipe.deltaPx) >= jumpBitmap.height * traineeRowStepFraction * 0.4f
                if (!moved) {
                    MessageLog.i(TAG, "[ROTATION] Roster stopped moving $i page(s) into the jump; the stored page is stale.")
                    break
                }
            }
            CoordinateTap.tap(
                gestureUtils,
                (jumpBitmap.width * traineeColFractions[rCol]).toDouble(),
                gameY((1920 * (traineeRow0Fraction + rRow * traineeRowStepFraction)).toDouble(), ScreenBand.MIDDLE, jumpBitmap.width, jumpBitmap.height),
                "trainee_remembered_c${rCol}_r$rRow",
            )
            waitSafe(1.0)
            val preview = readTraineePreviewName()
            val previewExcluded = excludeOutfits.any { TraineeNameMatcher.hasOutfit(preview, it) }
            if (previewExcluded) noteExcluded(preview)
            if (!previewExcluded && preview.isNotBlank() && TraineeNameMatcher.score(target, preview) >= traineeMatchThreshold) {
                MessageLog.i(TAG, "[ROTATION] Remembered position hit: '$preview'. Selecting and advancing.")
                if (ButtonNext.click(iu)) {
                    markSingleRunTraineeVerified()
                    waitSafe(2.0)
                    return TransitionResult.Continue
                }
                return TransitionResult.Failed(
                    reason = "Matched trainee '$preview' at the remembered position but the Next click failed.",
                    transition = "TRAINEE_SELECT_SCREEN -> LEGACY_SELECT_SCREEN",
                    recommendedAction = "Manually press Next and restart the queue.",
                )
            }
            MessageLog.i(TAG, "[ROTATION] Remembered position missed (read '$preview'); re-anchoring for the full scan.")
            anchorTraineeGridTop(::isTargetAnchorRead)?.let { return it }
        }

        // Single top-down pass from the anchored top. Each page swipe is MEASURED (see
        // swipeTraineeGridMeasured): the scan knows how many rows actually advanced, so it taps
        // only the genuinely new rows, re-swipes when the list did not move instead of re-reading
        // the same rows, and stops the moment the list stops moving (the bottom). The name dedup
        // and the no-new-trainee page heuristic stay as backstops for the unmeasurable case.
        // Every trainee read on the way is remembered in TraineePositionStore, so the NEXT
        // queue's different target jumps straight to its cell instead of scanning.
        val discoveredCells = HashMap<String, String>()
        var scanBitmap = iu.getSourceBitmap()
        // Cells that would not read at all. Non-zero means the census is incomplete, which both
        // earns a second pass and has to reach the failure message: "not owned" and "could not be
        // read" are different answers and the operator cannot act on the wrong one.
        var failedReads = 0
        var newCells = 0
        // Names read in the current pass. The no-new-page bottom check counts against this, not `seen`: a second pass
        // re-reads only names `seen` already holds, so counting against `seen` stopped it on page 1, short of the end.
        val passNames = HashSet<String>()

        // Reads and scores one roster cell; non-null when the handler is done (matched and advanced, or stopped).
        fun readAndScoreCell(bitmap: Bitmap, page: Int, col: Int, row: Int, y: Double? = null): TransitionResult? {
            if (!BotService.isRunning || StartModule.queueStopRequested) {
                return TransitionResult.Failed(
                    reason = "Queue stopped during trainee selection.",
                    transition = "TRAINEE_SELECT_SCREEN -> LEGACY_SELECT_SCREEN",
                    isRecoverable = false,
                )
            }
            val preview = readRosterCell(bitmap, page, col, row, y)
            val norm = preview.lowercase().replace(Regex("[^a-z0-9]"), "")
            if (norm.isEmpty()) {
                failedReads++
                return null
            }
            val excluded = excludeOutfits.any { TraineeNameMatcher.hasOutfit(preview, it) }
            if (passNames.add(norm) && !excluded) newCells++
            if (!seen.add(norm)) return null // already scored on an earlier (overlapping) page.
            // Remember every trainee read on the way, not just the target: the next
            // queue's different target then jumps directly instead of scanning.
            discoveredCells[norm] = "$page,$col,$row"
            // Skip a sibling-outfit banner: a bare base-name target is outfit-insensitive and
            // would otherwise match an owned outfit ("[Kukulkan Warrior] El Condor Pasa").
            if (excluded) {
                MessageLog.i(TAG, "[ROTATION] Cell ($col,$row): '$preview' is an excluded sibling outfit; skipping.")
                noteExcluded(preview)
                return null
            }
            val score = TraineeNameMatcher.score(target, preview)
            MessageLog.i(TAG, "[ROTATION] Cell ($col,$row): '$preview' score=${"%.3f".format(score)}")
            if (score > bestScore) {
                bestScore = score
                bestLabel = preview
            }
            // Nearest cell tracked separately: score() answers "is this her" and answers 0.0
            // when it is not, so it cannot name a near miss.
            val sim = TraineeNameMatcher.nearness(target, preview)
            if (sim > nearestSim) {
                nearestSim = sim
                nearestLabel = preview
                nearestCell = "page $page cell ($col,$row)"
            }
            if (score >= traineeMatchThreshold) {
                MessageLog.i(TAG, "[ROTATION] Match: '$preview' (${"%.3f".format(score)}). Selecting and advancing.")
                // Remember where she was found (plus everyone read on the way) so the
                // next switch jumps directly instead of re-scanning cell by cell.
                discoveredCells[posKey] = "$page,$col,$row"
                if (TraineePositionStore.putAll(context, discoveredCells)) {
                    MessageLog.i(
                        TAG,
                        "[ROTATION] Saved position page=$page cell=($col,$row) for '$target' " +
                            "(plus ${discoveredCells.size - 1} other trainee position(s) from the scan).",
                    )
                } else {
                    MessageLog.w(TAG, "[ROTATION] Could not save the grid position for '$target' (file write failed).")
                }
                waitSafe(0.5)
                if (ButtonNext.click(iu)) {
                    markSingleRunTraineeVerified()
                    waitSafe(2.0)
                    return TransitionResult.Continue
                }
                return TransitionResult.Failed(
                    reason = "Matched trainee '$preview' but the Next click failed.",
                    transition = "TRAINEE_SELECT_SCREEN -> LEGACY_SELECT_SCREEN",
                    recommendedAction = "Manually press Next and restart the queue.",
                )
            }
            return null
        }

        var scanEnd = RosterScanPolicy.PageEnd.CONTINUE
        var passMs = 0L
        var secondPassSkipped = false
        // The re-read after failed reads stopped short; the first pass had reached the bottom.
        var stoppedRereading = false
        for (pass in 0..1) {
            if (pass == 1) {
                if (scanEnd.stoppedEarly || !RosterScanPolicy.needsSecondPass(failedReads, passIndex = 0)) break
                val msLeft = StartModule.NAV_DEADLINE_MS - (System.currentTimeMillis() - navigationStartedAtMs)
                if (!RosterScanPolicy.fitsAnotherPass(msLeft, passMs)) {
                    MessageLog.w(TAG, "[ROTATION] $failedReads cell read(s) failed on the first pass and a second pass does not fit before the launch deadline.")
                    secondPassSkipped = true
                    break
                }
                MessageLog.w(
                    TAG,
                    "[ROTATION] $failedReads cell read(s) failed on the first pass; re-anchoring and re-scanning once " +
                        "before declaring '$target' absent from the roster.",
                )
                // Re-anchor rather than trusting wherever the first pass left the list: a scan that
                // ended on an unmeasurable swipe does not know its own scroll position.
                anchorTraineeGridTop(::isTargetAnchorRead)?.let { return it }
                scanBitmap = iu.getSourceBitmap()
                failedReads = 0
                passNames.clear()
            }
            val passStartMs = System.currentTimeMillis()
            var lastPage = 0
            var arrivedUnmeasured = false
            // Every page scans from row 0: the swipe moves about 1.2 rows (235px) while the tap rows are 190px apart, so a measured advance cannot prove a lower row was read. Name dedup absorbs the re-reads.
            val startRow = 0
            for (page in 0..traineeMaxSwipes) {
                lastPage = page
                val bitmap = scanBitmap
                val newBefore = newCells
                for (row in startRow until traineeGridRows) {
                    for (col in traineeColFractions.indices) {
                        readAndScoreCell(bitmap, page, col, row)?.let { return it }
                    }
                }
                val newThisPage = newCells - newBefore
                // Swiping after the last allowed page too tells a list that ends there from one cut short.
                val swipe = swipeTraineeGridMeasured(pageDown = true)
                scanBitmap = swipe.after
                val rowPx = scanBitmap.height * traineeRowStepFraction
                val delta = swipe.deltaPx
                val msLeft = StartModule.NAV_DEADLINE_MS - (System.currentTimeMillis() - navigationStartedAtMs)
                scanEnd = RosterScanPolicy.pageEnd(page, traineeMaxSwipes, newThisPage, arrivedUnmeasured, delta, rowPx * 0.4f, msLeft)
                if (scanEnd == RosterScanPolicy.PageEnd.BOTTOM) {
                    if (delta == null) {
                        MessageLog.i(TAG, "[ROTATION] No new trainees after unmeasurable swipes; treating this as the bottom after ${seen.size} unique trainee(s).")
                    } else {
                        MessageLog.i(TAG, "[ROTATION] Roster stopped moving (bottom reached after ${seen.size} unique trainee(s)).")
                    }
                    break
                }
                if (scanEnd.stoppedEarly) {
                    MessageLog.w(
                        TAG,
                        "[ROTATION] Roster scan stopped before the end of the list after ${seen.size} unique trainee(s) (page $page): " +
                            (if (scanEnd == RosterScanPolicy.PageEnd.OUT_OF_TIME) "out of time." else "page limit."),
                    )
                    stoppedRereading = pass == 1
                    break
                }
                arrivedUnmeasured = delta == null
                val advancedRows = if (delta == null) null else Math.round(delta / rowPx)
                if (advancedRows != null && advancedRows > traineeGridRows) {
                    MessageLog.w(
                        TAG,
                        "[ROTATION] Roster advanced $advancedRows rows in one swipe (more than the $traineeGridRows-row scan " +
                            "band); some rows were skipped and the scan may need a second pass to find the target.",
                    )
                }
            }
            passMs = System.currentTimeMillis() - passStartMs
            // A scan cut short is mid-list, where no parked last row exists.
            if (scanEnd.stoppedEarly) break
            // On screens taller than 1080x1920 the list parks its last row below both scan rows, where no page reaches it.
            val lowestScanRowY =
                gameY((1920 * (traineeRow0Fraction + (traineeGridRows - 1) * traineeRowStepFraction)).toDouble(), ScreenBand.MIDDLE, scanBitmap.width, scanBitmap.height)
            TraineeGridScroll.parkedLastRowTapY(scanBitmap.width, scanBitmap.height, lowestScanRowY)?.let { parkedY ->
                MessageLog.i(TAG, "[ROTATION] Reading the parked last roster row at y=${parkedY.toInt()}.")
                for (col in traineeColFractions.indices) {
                    readAndScoreCell(scanBitmap, lastPage, col, traineeGridRows, parkedY)?.let { return it }
                }
            }
        }

        // The target was not found, but the roster read is still worth keeping: remember every
        // trainee the scan saw so the next launch starts from jumps, not scans.
        TraineePositionStore.putAll(context, discoveredCells)

        // A plain preset skips outfits that have their own preset; owned only in one, she is not absent from the roster.
        val ownedOutfit = excludedOutfitSeen
        // A scan cut short never read the rows below, where her plain outfit may be.
        val stoppedEarly = scanEnd.stoppedEarly
        if (ownedOutfit != null && !stoppedEarly && RosterScanPolicy.onlyExcludedOutfitOwned(failedReads, ownedOutfit, nearestSim, NEAR_NAME_SIMILARITY)) {
            MessageLog.e(
                TAG,
                "[ROTATION] '$target' is on the roster only as '$excludedBannerSeen', an outfit with its own preset, which this " +
                    "preset skips. Apply the '$target ($ownedOutfit)' preset to run her.",
            )
            return TransitionResult.Failed(
                reason = "Trainee '$target' is on the roster only as '$excludedBannerSeen', which has its own preset; " +
                    "scanned ${seen.size} unique roster trainee(s). Stopping to avoid running the wrong trainee.",
                transition = "TRAINEE_SELECT_SCREEN -> LEGACY_SELECT_SCREEN",
                isRecoverable = true,
                recommendedAction = "Apply the '$target ($ownedOutfit)' preset (on Home, or for this trainee under Rotate Trainees), then press Start.",
                reasonKey = "TRAINEE_ONLY_OTHER_OUTFIT",
                reasonTrainee = target,
                reasonOutfit = ownedOutfit,
                reasonRotation = !singleRunMode,
            )
        }

        // Say which answer this is. A clean scan that missed the target means she is not on the
        // roster; a scan with failed reads means the census is incomplete and "not owned" would be
        // an unsupported claim. The 2026-07-28 halt asserted the former while the latter was true.
        // Distinguishable answers, because they call for different actions. The
        // 2026-07-28 12:39 halt printed the "genuinely does not contain her" line while her own
        // cell was on screen and correctly read, and sent the operator off to check ownership.
        val readQuality =
            when {
                stoppedEarly ->
                    (if (stoppedRereading) " WARNING: some cells did not read on the first pass, and the re-read" else " WARNING: the scan") +
                        " stopped before the end of the trainee list (" +
                        (if (scanEnd == RosterScanPolicy.PageEnd.OUT_OF_TIME) "out of time" else "page limit") +
                        "), so this roster read is INCOMPLETE and does not prove the trainee is unowned." +
                        (if (ownedOutfit != null) " Her '$excludedBannerSeen' outfit was read and skipped because it has its own preset." else "")
                failedReads > 0 ->
                    " WARNING: $failedReads cell(s) never read " +
                        (if (secondPassSkipped) "and no time was left for a second pass" else "even after a re-anchored second pass") +
                        ", so this roster read is " +
                        "INCOMPLETE and does not prove the trainee is unowned." +
                        (if (ownedOutfit != null) " Her '$excludedBannerSeen' outfit was read and skipped because it has its own preset." else "")
                nearestSim >= NEAR_NAME_SIMILARITY ->
                    " Every tapped cell read, and the closest was $nearestCell '$nearestLabel' at ${"%.3f".format(nearestSim)} similarity, " +
                        "below the $traineeMatchThreshold match threshold. That is a NAME-MATCHING miss, not proof she is unowned: " +
                        "check that cell's text against the rotation's inGameName before changing the roster." +
                        (if (ownedOutfit != null) " Her '$excludedBannerSeen' outfit was read and skipped because it has its own preset." else "")
                else ->
                    " Every tapped cell read and nothing on the roster resembles her" +
                        (if (nearestLabel.isNotEmpty()) " (closest was '$nearestLabel' at ${"%.3f".format(nearestSim)})" else "") +
                        ", so she is most likely not in the roster."
            }
        return TransitionResult.Failed(
            reason = "Trainee '$target' not found after scanning ${seen.size} unique roster trainee(s); best was '$bestLabel' @ ${"%.3f".format(
                bestScore,
            )}.$readQuality Stopping to avoid running the wrong trainee.",
            transition = "TRAINEE_SELECT_SCREEN -> LEGACY_SELECT_SCREEN",
            isRecoverable = true,
            recommendedAction =
                when {
                    stoppedEarly && !stoppedRereading ->
                        "The trainee list is too long to read in one launch. Sort or filter the list in the game so this trainee is near the top, or select the trainee manually and restart."
                    stoppedEarly || failedReads > 0 ->
                        "The roster scan could not read every cell, so this is not proof she is unowned. Retry the queue; if it repeats, select the trainee manually and restart."
                    nearestSim >= NEAR_NAME_SIMILARITY ->
                        "A near-identical name was read at $nearestCell. Compare it with the rotation's inGameName; select the trainee manually and restart to continue meanwhile."
                    else ->
                        "Check that the rotation trainee is one you own and that its inGameName matches the in-game name, or select the trainee manually and restart."
                },
            reasonKey = "TRAINEE_NOT_FOUND",
        )
    }

    /**
     * Taps one roster cell and reads its preview name, retrying a blank read.
     *
     * A blank read is a FAILED read, never proof the cell is empty. It used to `continue` silently:
     * five consecutive cells read blank on 2026-07-28, produced no log line at all, and the only
     * way to find them afterwards was a 12-second gap between timestamps. Every failure is logged
     * with its cell coordinate now, because that is not a diagnostic path anyone should need twice.
     *
     * @param y the tap Y; null taps scan row [row] on the middle band.
     * @return the preview name, or "" when it still would not read.
     */
    private fun readRosterCell(bitmap: Bitmap, page: Int, col: Int, row: Int, y: Double? = null): String {
        var attempt = 0
        while (true) {
            CoordinateTap.tap(
                gestureUtils,
                (bitmap.width * traineeColFractions[col]).toDouble(),
                y ?: gameY((1920 * (traineeRow0Fraction + row * traineeRowStepFraction)).toDouble(), ScreenBand.MIDDLE, bitmap.width, bitmap.height),
                "trainee_grid_c${col}_r$row",
            )
            waitSafe(1.0)
            val preview = readTraineePreviewName()
            if (preview.isNotBlank()) return preview
            if (!RosterScanPolicy.shouldRetryBlank(attempt)) {
                MessageLog.w(
                    TAG,
                    "[ROTATION] Cell ($col,$row) on page $page read blank after ${RosterScanPolicy.MAX_BLANK_RETRIES} retry/retries; " +
                        "this page's coverage is unproven.",
                )
                return ""
            }
            attempt++
            MessageLog.w(TAG, "[ROTATION] Cell ($col,$row) on page $page read blank; retry $attempt of ${RosterScanPolicy.MAX_BLANK_RETRIES}.")
            waitSafe(0.5)
        }
    }

    /**
     * Anchors the trainee roster to its TOP. The game opens the roster pre-scrolled to the
     * last-played trainee — a variable entry row — so a fixed top anchor is what lets a
     * single-direction scan (and the remembered-position page arithmetic) cover everyone
     * reproducibly. Scrolls UP until the top-left tile stops changing (the list hit its ceiling);
     * over-scrolling up is a harmless no-op. Capped so a flaky read can't loop forever. (Replaced a
     * bidirectional scan whose down-swing overshot and skipped a whole row of trainees between
     * pages — see swipeTraineeGrid.)
     *
     * @return [TransitionResult.Continue] after advancing on the target, [TransitionResult.Failed] on a stop or a failed Next click, else null once anchored.
     */
    private fun anchorTraineeGridTop(isTarget: (String) -> Boolean): TransitionResult? {
        var prevTop = ""
        for (i in 0..traineeMaxSwipes + 2) {
            if (!BotService.isRunning || StartModule.queueStopRequested) {
                return TransitionResult.Failed(
                    reason = "Queue stopped during trainee selection.",
                    transition = "TRAINEE_SELECT_SCREEN -> LEGACY_SELECT_SCREEN",
                    isRecoverable = false,
                )
            }
            val anchorBmp = iu.getSourceBitmap()
            CoordinateTap.tap(
                gestureUtils,
                (anchorBmp.width * traineeColFractions[0]).toDouble(),
                gameY((1920 * traineeRow0Fraction).toDouble(), ScreenBand.MIDDLE, anchorBmp.width, anchorBmp.height),
                "trainee_anchor_top",
            )
            waitSafe(0.8)
            val preview = readTraineePreviewName()
            if (isTarget(preview)) {
                MessageLog.i(TAG, "[ROTATION] Anchor landed on the target ('$preview'). Selecting and advancing.")
                if (ButtonNext.click(iu)) {
                    markSingleRunTraineeVerified()
                    waitSafe(2.0)
                    return TransitionResult.Continue
                }
                return TransitionResult.Failed(
                    reason = "Matched trainee '$preview' while anchoring the roster but the Next click failed.",
                    transition = "TRAINEE_SELECT_SCREEN -> LEGACY_SELECT_SCREEN",
                    recommendedAction = "Manually press Next and restart the queue.",
                )
            }
            val top = preview.lowercase().replace(Regex("[^a-z0-9]"), "")
            if (top.isNotEmpty() && top == prevTop) break // top-left unchanged after a swipe = ceiling.
            prevTop = top
            swipeTraineeGrid(anchorBmp, pageDown = false)
            waitSafe(1.2)
        }
        return null
    }

    /** Reads the "[Outfit] Name" preview banner (white text on a colored pill) via color OCR. */
    private fun readTraineePreviewName(): String {
        val bitmap = iu.getSourceBitmap()
        return try {
            iu
                .findTextByColor(
                    bitmap,
                    (bitmap.width * traineePreviewRegion[0]).toInt(),
                    gameY((1920 * traineePreviewRegion[1]).toDouble(), ScreenBand.MIDDLE, bitmap.width, bitmap.height).toInt(),
                    (bitmap.width * traineePreviewRegion[2]).toInt(),
                    (bitmap.height * traineePreviewRegion[3]).toInt(),
                    targetR = 255,
                    targetG = 255,
                    targetB = 255,
                    tolerance = 90,
                    scale = 2.0,
                    debugName = "trainee_preview_name",
                ).replace("\n", " ")
                // The "Career Info" / "Details" buttons sit to the right of the name at the same
                // height; their white backgrounds get caught by the white-text mask, so truncate at
                // the first button word (no trainee name contains "career" or "details").
                .split(Regex("(?i)career|details"))[0]
                .trim()
        } catch (e: InterruptedException) {
            throw e
        } catch (_: Exception) {
            ""
        }
    }

    /**
     * Slow, fling-free vertical drag over the roster grid for paging through trainees. A fast flick
     * triggers inertial scrolling that overshoots and skips rows; a long-duration drag moves the list
     * closer to 1:1 with the finger. The span is ~1.0 row — well under the 2-row scan band — so
     * consecutive pages overlap by ~a row rather than skip; the caller dedupes by name, so the re-scan
     * is free.
     *
     * Was 1.7 rows @ 650ms, which on 1080x1920 overshot to ~2.7 effective rows and skipped a whole row
     * of trainees between pages, stalling the queue. Device-calibrated: if a row is still skipped,
     * lower the 1.0f; if the list won't scroll at all, raise it.
     *
     * @param pageDown true pages DOWN the roster (finger up, later entries appear); false pages UP
     *                 toward the top (finger down, earlier entries appear).
     */
    private fun swipeTraineeGrid(bitmap: Bitmap, pageDown: Boolean) {
        val x = bitmap.width * 0.5f
        val half = bitmap.height * (traineeRowStepFraction * 1.0f) / 2f
        val mid = bitmap.height * 0.64f
        val top = mid - half
        val bottom = mid + half
        if (pageDown) {
            OwnUiForeground.waitForGame()
            gestureUtils.swipeCanonical(x, bottom, x, top, duration = 850L)
        } else {
            OwnUiForeground.waitForGame()
            gestureUtils.swipeCanonical(x, top, x, bottom, duration = 850L)
        }
    }

    /** One measured page swipe: the outcome the scan and the remembered-position jump act on. */
    private data class MeasuredSwipe(
        /** Content movement in pixels (positive = advanced down-roster), or null when the
         * cross-frame measurement was not confident. */
        val deltaPx: Int?,
        /** The frame captured after the last swipe attempt, so callers scan exactly what was
         * measured instead of re-capturing a possibly-different frame. */
        val after: Bitmap,
    )

    /**
     * Swipes the roster one page and measures how far the content ACTUALLY moved, retrying when
     * the list's touch physics ate the drag. The short page drag sits at the gesture-recognition
     * edge, so an unverified swipe sometimes moves nothing and the old scan re-tapped the exact
     * rows it had just read; with the measurement the caller knows the truth: moved (and by how
     * many rows), still at the same position after [attempts] tries (the bottom, or a wedged
     * list), or unmeasurable (fall back to scanning every visible row).
     */
    private fun swipeTraineeGridMeasured(pageDown: Boolean, attempts: Int = 3): MeasuredSwipe {
        var before = iu.getSourceBitmap()
        val minMovePx = before.height * traineeRowStepFraction * 0.4f
        var last = MeasuredSwipe(0, before)
        for (attempt in 1..attempts) {
            swipeTraineeGrid(before, pageDown)
            waitSafe(1.2)
            val after = iu.getSourceBitmap()
            val delta =
                TraineeGridScroll.measureDeltaPx(
                    SparkPixelSampler { x, y -> before.getPixel(x, y) },
                    SparkPixelSampler { x, y -> after.getPixel(x, y) },
                    after.width,
                    after.height,
                )
            last = MeasuredSwipe(delta, after)
            if (delta == null) {
                // Caller-neutral wording: the scan responds by reading every visible row, the
                // jump by assuming the swipe landed; both are their conservative paths.
                MessageLog.i(TAG, "[ROTATION] Roster swipe (attempt $attempt): movement unmeasurable; continuing on the conservative path.")
                return last
            }
            MessageLog.i(TAG, "[ROTATION] Roster swipe (attempt $attempt): content moved ${delta}px.")
            if (Math.abs(delta) >= minMovePx) return last
            // The drag was eaten (measured ~0): swipe again from the fresh frame.
            before = after
        }
        return last
    }

    /**
     * LEGACY_SELECT_SCREEN: Click Auto-Select to populate both legacy slots, then click OK. By
     * default the Confirm Auto-Select dialog's checkboxes are left UNticked, so Auto-Select uses
     * only OWNED umas (free). Opt-in (runQueue.enableLegacyIncludeGuests) first ticks all unchecked
     * options - Include Guests (borrowing a guest parent costs monies) plus the Racing Carnival
     * spark bonus when that event is live. After the legacies are populated the Next button becomes
     * active and the regular POST_RUN_RESULTS handler advances the flow on the next iteration.
     *
     * Detection: ButtonAutoSelect template match.
     * Transition: ButtonAutoSelect.click() -> [opt-in: Checkbox.click() x N] -> ButtonOk.click() -> ButtonNext (next iteration).
     */

    /**
     * Scans the open Borrow Card list page by page for the highest-priority Smart Borrow card
     * and taps it. Rows are located by their Last Login pill (findAll), which keeps the scan
     * correct at any scroll position; pages advance by a fixed slow swipe and rows are deduped
     * by normalized text. A non-empty runQueue.preferredBorrowName is treated as priority zero
     * ahead of the curated list. When the best find sits on an earlier page, the picker is
     * closed and reopened (which resets it to the top) and the target page is re-scrolled.
     *
     * @param replaceMode true when swapping out a committed borrow the deck flagged as a
     *   Duplicate Support: the picker reopens through the filled slot's Friends banner instead of
     *   the empty-slot icon, and when no curated card is available any untagged row of a
     *   character not yet refused is taken - an arbitrary legal borrow beats one the game will
     *   not start with.
     * @return A typed outcome that distinguishes a tap from an armed validation stop. [NoPick]
     *   means the picker has been closed so the caller's retry starts clean with the default pick.
     */
    private sealed class SmartBorrowPickOutcome {
        object Tapped : SmartBorrowPickOutcome()

        object NoPick : SmartBorrowPickOutcome()

        data class TapSuppressed(val result: BorrowTapResult) : SmartBorrowPickOutcome()
    }

    private fun activePreferredBorrowName(): String? {
        val rotationActive =
            SettingsHelper.getBooleanSetting("runQueue", "enableRunQueue", true) &&
                SettingsHelper.getBooleanSetting("runQueue", "enableTraineeRotation", false)
        return resolvePreferredBorrowName(
            rotationActive = rotationActive,
            rotationBorrowName = SettingsHelper.getStringSetting("general", "appliedRotationPreferredBorrowName"),
            queueBorrowName = SettingsHelper.getStringSetting("runQueue", "preferredBorrowName"),
        )
    }

    private fun trySmartBorrowPick(replaceMode: Boolean = false): SmartBorrowPickOutcome {
        val allPriorities = mutableListOf<String>()
        val pinnedName = activePreferredBorrowName()
        pinnedName?.let { allPriorities.add(it) }
        allPriorities.addAll(SmartBorrowList.priority)
        // A pin occupies entry 0 and shifts the curated list down, which changes which find counts
        // as "the best still-reachable card" and therefore whether the early tap can fire at all.
        // A pin that never appears in the player's list holds entry 0 open for the whole scan, so
        // every page is walked before anything is chosen. That is correct but not obvious, and its
        // absence from the log cost real time diagnosing a 2026-07-26 borrow failure.
        if (pinnedName != null) {
            MessageLog.i(TAG, "[NAV] [BORROW] Pinned preference \"$pinnedName\" takes priority 0; the curated list follows it.")
        }
        // Characters the deck already refused this launch are out, whatever the outfit.
        val priorities = filterBorrowPriorities(allPriorities, borrowExcludedCharacters)

        var bestEntry = Int.MAX_VALUE
        var bestPage = -1
        val seen = HashSet<String>()
        // Priority entries whose offered rows all carry the "! Duplicate Support" tag can never
        // be borrowed this launch. Treating them as unreachable lets the early tap settle for
        // the best card that is actually legal instead of scanning on for a blocked one.
        val unreachable = mutableSetOf<Int>()
        var pickOutcome: SmartBorrowPickOutcome? = null
        val discovery =
            borrowWalker().walk { screen, page ->
                val rows = screen.rows
                for (dupText in screen.duplicateTexts + screen.traineeConflictTexts) {
                    priorities.forEachIndexed { idx, entry ->
                        if (borrowRowMatchesPreference(dupText, entry) && unreachable.add(idx)) {
                            MessageLog.i(TAG, "[NAV] [BORROW] \"$entry\" is offered but blocked for this launch (duplicate or active-trainee conflict) - not a candidate.")
                        }
                    }
                }
                for (text in rows.map { it.second } + screen.duplicateTexts) {
                    val norm = borrowRowKey(text)
                    if (norm.isEmpty() || !seen.add(norm)) continue
                    MessageLog.i(TAG, "[NAV] [BORROW] Page $page: \"${borrowLogText(text)}\"")
                }
                val pageBest = smartBorrowBestMatch(rows.map { it.second }, priorities)
                if (pageBest != null && pageBest.first < bestEntry) {
                    bestEntry = pageBest.first
                    bestPage = page
                }
                val firstReachable = priorities.indices.firstOrNull { it !in unreachable }
                if (pageBest != null && firstReachable != null && pageBest.first == firstReachable) {
                    // The best card that can still legally be borrowed is on screen - take it now.
                    val (centerY, text) = rows[pageBest.second]
                    if (borrowTapApproved(text, priorities[pageBest.first], borrowExcludedCharacters, borrowLaunchTraineeTarget)) {
                        MessageLog.i(TAG, "[NAV] [BORROW] \"${priorities[pageBest.first]}\" found and accepted at (540, ${centerY.toInt()}).")
                        val tap = tapAcceptedBorrowRow(centerY, text, "borrow_smart_row")
                        pickOutcome = if (tap.suppressed) SmartBorrowPickOutcome.TapSuppressed(tap) else SmartBorrowPickOutcome.Tapped
                        if (tap.tapped) lastBorrowPickEntry = priorities[pageBest.first]
                        return@walk true
                    }
                    MessageLog.w(TAG, "[NAV] [BORROW] The row offered as \"${priorities[pageBest.first]}\" failed the pre-tap identity check - leaving it and scanning on.")
                }
                false
            }
        pickOutcome?.let { return it }
        if (discovery.end == BorrowWalkEnd.EMPTY_PICKER) {
            MessageLog.w(TAG, "[NAV] [BORROW] No borrow rows detected on the opened picker.")
        }
        MessageLog.i(TAG, "[NAV] [BORROW] Discovery scan read ${discovery.screensInspected} screen(s) over ${discovery.pageGestures} page gesture(s); ended ${discovery.end}.")

        if (bestPage < 0) {
            // No curated card anywhere in the bounded space. In replace mode any row the game did
            // not tag and the deck has not already refused still beats the committed clash, so
            // search the whole list for one instead of settling for whatever the last screen shows.
            if (replaceMode) {
                val anyValid = reopenAndSelect(replaceMode, "any borrowable card", "no curated card is on offer")
                if (!anyValid.reopened) return SmartBorrowPickOutcome.NoPick
                anyValid.tapResult?.takeIf { it.suppressed }?.let { return SmartBorrowPickOutcome.TapSuppressed(it) }
                anyValid.row?.let {
                    lastBorrowPickEntry = it.second
                    return SmartBorrowPickOutcome.Tapped
                }
            }
            ButtonClose.click(iu)
            return SmartBorrowPickOutcome.NoPick
        }

        // Reopen to reset the list to the top deterministically, then SEARCH for the card again
        // rather than trusting the page number it was seen on.
        //
        // Trusting the number lost a correctly chosen priority-1 card on 2026-07-26 and dropped
        // the queue onto "first valid card", which took a Group card. Two independent reasons a
        // remembered page can be wrong, both present in that run's log:
        //   - the picker is ordered by the friends' last login, so it genuinely reorders between
        //     the scan and the reopen;
        //   - the row text is OCR, and the bracket glyphs are unstable. The same card read as
        //     "(Fire at My Heels] Kitasan Black" on one page and "[Fire at My Heelsl Kitasan
        //     Black" on another, and only the first of those normalizes to a match. A re-read of
        //     the same page can therefore miss a card that is sitting right there.
        // Re-scanning from the top costs one extra pass and survives both.
        MessageLog.i(TAG, "[NAV] [BORROW] Best available card is \"${priorities[bestEntry]}\" (first seen on page $bestPage). Reopening the picker to revalidate it...")
        val target = priorities[bestEntry]
        // The re-scan also records what else the list is offering. If the chosen card has gone,
        // that record is what makes a sane second choice possible without another full pass.
        var bestSeenRank = Int.MAX_VALUE
        val targeted =
            reopenAndSelect(
                replaceMode,
                "\"$target\"",
                "the chosen card",
                observe = { text ->
                    val rank = smartBorrowBestMatch(listOf(text), priorities)?.first
                    if (rank != null && rank < bestSeenRank) bestSeenRank = rank
                },
                accept = { text -> borrowTapApproved(text, target, borrowExcludedCharacters, borrowLaunchTraineeTarget) },
            )
        if (!targeted.reopened) return SmartBorrowPickOutcome.NoPick
        targeted.tapResult?.takeIf { it.suppressed }?.let { return SmartBorrowPickOutcome.TapSuppressed(it) }
        if (targeted.row != null) {
            lastBorrowPickEntry = target
            return SmartBorrowPickOutcome.Tapped
        }

        // The chosen card is not reachable any more: the pool reorders between two opens seconds
        // apart, and a card that was on offer during discovery can be gone by the reopen. Do NOT
        // settle for whatever happens to be visible - the pass above just walked the same bounded
        // space and knows what else is there, so go and take the best of it under the same policy.
        if (bestSeenRank != Int.MAX_VALUE) {
            val alternative = priorities[bestSeenRank]
            MessageLog.w(
                TAG,
                "[NAV] [BORROW] \"$target\" was not found in the re-scan (the list reordered). The best card still on offer is \"$alternative\" - revalidating that instead.",
            )
            val retargeted =
                reopenAndSelect(replaceMode, "\"$alternative\"", "the chosen card disappeared after a reorder") { text ->
                    val rank = smartBorrowBestMatch(listOf(text), priorities)?.first
                    rank != null && rank <= bestSeenRank && borrowTapApproved(text, null, borrowExcludedCharacters, borrowLaunchTraineeTarget)
                }
            if (!retargeted.reopened) return SmartBorrowPickOutcome.NoPick
            retargeted.tapResult?.takeIf { it.suppressed }?.let { return SmartBorrowPickOutcome.TapSuppressed(it) }
            retargeted.row?.let {
                lastBorrowPickEntry = it.second
                return SmartBorrowPickOutcome.Tapped
            }
            MessageLog.w(TAG, "[NAV] [BORROW] \"$alternative\" was gone from the list as well.")
        }

        if (replaceMode) {
            val anyValid = reopenAndSelect(replaceMode, "any borrowable card", "no curated card survived the reorder")
            if (!anyValid.reopened) return SmartBorrowPickOutcome.NoPick
            anyValid.tapResult?.takeIf { it.suppressed }?.let { return SmartBorrowPickOutcome.TapSuppressed(it) }
            anyValid.row?.let {
                lastBorrowPickEntry = it.second
                return SmartBorrowPickOutcome.Tapped
            }
        }
        MessageLog.w(TAG, "[NAV] [BORROW] No curated card could be selected after re-scanning the whole list. Falling back to the default pick.")
        ButtonClose.click(iu)
        return SmartBorrowPickOutcome.NoPick
    }

    /** Outcome of one reopen-and-select pass: [row] is the freshly accepted row and [tapResult]
     * says whether it was tapped or suppressed. [reopened] is false when no scan occurred. */
    private data class BorrowReselect(
        val row: Pair<Double, String>?,
        val reopened: Boolean,
        val tapResult: BorrowTapResult? = null,
    )

    /**
     * Closes the picker, reopens it (which resets the list to the top), then walks the WHOLE
     * bounded list for the first row [accept] approves and taps it. [observe] sees every
     * borrowable row on the way, so a caller hunting one specific card still learns what else the
     * list holds.
     *
     * Every selection that has to survive a reorder goes through here, which is what keeps the
     * re-selection search covering the same space as discovery: both drive [borrowWalker].
     *
     * @param intent what is being looked for, for the log.
     * @param because why this pass is running, for the log.
     */
    private fun reopenAndSelect(
        replaceMode: Boolean,
        intent: String,
        because: String,
        observe: (String) -> Unit = {},
        accept: (String) -> Boolean = { text -> borrowTapApproved(text, null, borrowExcludedCharacters, borrowLaunchTraineeTarget) },
    ): BorrowReselect {
        ButtonClose.click(iu)
        waitSafe(1.5)
        if (!reopenBorrowPicker(replaceMode)) {
            MessageLog.w(TAG, "[NAV] [BORROW] Could not reopen the Borrow Card picker to select $intent.")
            return BorrowReselect(null, reopened = false)
        }
        waitSafe(2.0)
        val selection = selectFromBorrowList(borrowWalker(), observe, accept)
        val walk = selection.walk
        MessageLog.i(
            TAG,
            "[NAV] [BORROW] Re-selection scan for $intent ($because) read ${walk.screensInspected} screen(s) over ${walk.pageGestures} page gesture(s); " +
                "ended ${if (walk.end == BorrowWalkEnd.PICKED) "ROW_ACCEPTED" else walk.end}.",
        )
        val row = selection.row ?: return BorrowReselect(null, reopened = true)
        MessageLog.i(TAG, "[NAV] [BORROW] Accepted \"${borrowLogText(row.second)}\" at (540, ${row.first.toInt()}).")
        val tap = tapAcceptedBorrowRow(row.first, row.second, "borrow_smart_row")
        return BorrowReselect(row, reopened = true, tapResult = tap)
    }

    /** The bounded list walker wired to this navigator's capture, swipe, and stop checks. One
     * factory so discovery and every re-selection pass cannot drift apart on their limits. */
    private fun borrowWalker(): BorrowListWalker =
        BorrowListWalker(
            maxPageGestures = MAX_BORROW_SCAN_PAGES,
            maxSwallowedRetries = MAX_BORROW_SWALLOWED_SWIPE_RETRIES,
            readScreen = {
                val bitmap = iu.getSourceBitmap()
                lastBorrowListBitmap = bitmap
                borrowRowsOnScreen(bitmap)
            },
            advancePage = { attempt -> lastBorrowListBitmap?.let { advanceProductionBorrowList(it, attempt) } },
            recoverService = { recoverGestureDispatch() },
            recoverHost = {
                recoverBorrowScrollWithHost().also { report ->
                    MessageLog.i(
                        TAG,
                        "[NAV] [BORROW] Production host recovery rung completed after Accessibility exhaustion: " +
                            "${report.execution.status}/${report.movement}/${report.detailCode}.",
                    )
                }
            },
            abort = { !BotService.isRunning || StartModule.queueStopRequested },
            log = { MessageLog.i(TAG, "[NAV] [BORROW] $it") },
        )

    /**
     * Final Borrow-list recovery after the walker's full Accessibility budget is exhausted. The
     * production gate performs its own fresh screen read after HEALTH and permits one host swipe.
     * It never selects a row; MOVED only returns control to the walker for a new locator pass.
     */
    private fun recoverBorrowScrollWithHost(): HostScrollRecoveryReport =
        executeProductionHostScrollRecovery(
            scope = HostInputScope.BORROW_LIST_SCROLL,
            modeRaw = SettingsHelper.getStringSetting("debug", "hostInputMode"),
            pairingCodeRaw = SettingsHelper.getStringSetting("debug", "hostInputPairingCode"),
            openTransport = { configuration -> HostAdbInputTransport(configuration, BuildConfig.VERSION_NAME) },
            prepareSwipe = {
                val bitmap = iu.getSourceBitmap()
                val before = borrowHostSwipeFingerprint(bitmap)
                MessageLog.i(
                    TAG,
                    "[NAV] [BORROW] Host recovery before-swipe semantic read: rows=${borrowSemanticRowCount(before.value)} recognized=${before.recognized}.",
                )
                PreparedHostSwipe(
                    before = before,
                    request = borrowHostSwipeRequest(bitmap),
                )
            },
            shouldStop = { !BotService.isRunning || StartModule.queueStopRequested },
            waitBeforeSample = { waitSafe(it) },
            captureAfter = { borrowHostSwipeFingerprint(iu.getSourceBitmap()) },
        )

    /** Sanitized row text for the log: one line, bounded length. */
    private fun borrowLogText(text: String): String = text.replace("\n", " ").trim().take(60)

    /** Opens the Borrow Card picker from the deck screen: via the empty-slot icon normally, or
     * via the filled slot's Friends banner when replacing a committed borrow. */
    private fun reopenBorrowPicker(replaceMode: Boolean): Boolean {
        if (!replaceMode) return IconFriendSlotEmpty.click(iu)
        val (bannerLocation, _) = LabelFriendSlotBanner.find(iu)
        if (bannerLocation == null) return false
        CoordinateTap.tap(gestureUtils, bannerLocation.x, bannerLocation.y - 180, "borrow_slot_reopen")
        return true
    }

    /**
     * Reads the visible Borrow Card rows: each row is located by its Last Login pill and its
     * two-line card name is OCR'd from the fixed band above the pill. Rows whose name band would
     * clip the dialog header or the Filters/Close chrome are skipped. Rows the game tags
     * "! Duplicate Support" (picking one commits but the deck then blocks Start Career) or
     * "! Trainee" (the active trainee's own character - picking one commits but the game
     * DISABLES Start Career) are excluded from the borrowable rows and reported separately.
     * Rows whose OCR text reads as an excluded character (the active trainee included) are
     * also excluded, so an identity match protects the pick even when a pill template misses.
     */
    private fun borrowRowsOnScreen(bitmap: Bitmap): BorrowScan {
        val duplicatePills = LabelDuplicateSupport.findAll(iu, sourceBitmap = bitmap)
        val traineePills = LabelTraineeConflict.findAll(iu, sourceBitmap = bitmap)
        val duplicateTexts = mutableListOf<String>()
        val traineeConflictTexts = mutableListOf<String>()
        val rows =
            LabelBorrowLastLogin.findAll(iu, sourceBitmap = bitmap)
                .sortedBy { it.y }
                .mapNotNull { pill ->
                    val centerY = pill.y - BORROW_PILL_TO_ROW_CENTER_PX
                    if (centerY - BORROW_NAME_BAND_HALF_HEIGHT < 150 || centerY + BORROW_NAME_BAND_HALF_HEIGHT > bitmap.height - 300) return@mapNotNull null
                    val inPillWindow = { p: org.opencv.core.Point -> p.y >= centerY - BORROW_DUPLICATE_PILL_MAX_OFFSET && p.y <= centerY - BORROW_DUPLICATE_PILL_MIN_OFFSET }
                    val taggedDuplicate = duplicatePills.any(inPillWindow)
                    val taggedTrainee = !taggedDuplicate && traineePills.any(inPillWindow)
                    val text =
                        try {
                            iu.performOCROnRegion(
                                bitmap,
                                (bitmap.width * 0.21).toInt(),
                                (centerY - BORROW_NAME_BAND_HALF_HEIGHT).toInt(),
                                (bitmap.width * 0.52).toInt(),
                                BORROW_NAME_BAND_HALF_HEIGHT * 2,
                                useThreshold = false,
                                useGrayscale = true,
                                scale = 2.0,
                                debugName = "nav_borrow_row_ocr",
                            )
                        } catch (e: InterruptedException) {
                            throw e
                        } catch (_: Exception) {
                            ""
                        }
                    if (taggedDuplicate) {
                        MessageLog.i(TAG, "[NAV] [BORROW] Smart Borrow rejected candidate: duplicate support (\"${text.replace("\n", " ").trim().take(60)}\" is marked \"! Duplicate Support\").")
                        duplicateTexts.add(text)
                        return@mapNotNull null
                    }
                    if (taggedTrainee) {
                        MessageLog.i(TAG, "[NAV] [BORROW] Smart Borrow rejected candidate: same as active trainee (\"${text.replace("\n", " ").trim().take(60)}\" is marked \"! Trainee\").")
                        traineeConflictTexts.add(text)
                        return@mapNotNull null
                    }
                    if (borrowLaunchTraineeTarget.isNotBlank() && borrowCandidateConflictsWithTrainee(text, borrowLaunchTraineeTarget)) {
                        // Identity backstop for a missed pill: the row reads as the active trainee's
                        // own character, which the game will refuse at Start Career.
                        MessageLog.i(TAG, "[NAV] [BORROW] Smart Borrow rejected candidate: same as active trainee (\"${text.replace("\n", " ").trim().take(60)}\").")
                        traineeConflictTexts.add(text)
                        return@mapNotNull null
                    }
                    centerY to text
                }
        return BorrowScan(rows, duplicateTexts, traineeConflictTexts)
    }

    /**
     * One page-advance swipe on the Borrow Card list: slow so the drag lands without inertia. [attempt]
     * is the walker's recovery index for a swallowed drag: 0 is the calibrated gesture; higher attempts
     * escalate (start lower on the list body so the drag does not clip the dialog chrome, then drag
     * further over longer time) so a picker that ate a short drag gets a stronger one on retry rather than
     * the identical gesture that just failed. All variants stay within the frame.
     */
    private fun dispatchBorrowListSwipe(bitmap: Bitmap, attempt: Int) {
        val x = bitmap.width * 0.5f
        when (attempt) {
            0 -> {
                val from = bitmap.height * 0.72f
                OwnUiForeground.waitForGame()
                gestureUtils.swipeCanonical(x, from, x, from - BORROW_PAGE_SWIPE_PX, duration = 900L)
            }
            1 -> {
                // Start lower with the same delta: a higher start point can clip the dialog header and
                // swallow the drag; beginning near the bottom gives the whole gesture room on the list body.
                val from = bitmap.height * 0.82f
                OwnUiForeground.waitForGame()
                gestureUtils.swipeCanonical(x, from, x, from - BORROW_PAGE_SWIPE_PX, duration = 900L)
            }
            else -> {
                // Longer, larger, slower: a bigger delta over more time clears an inertial swallow the
                // short drags cannot. Bounded by the frame so it never drags off-screen.
                val from = bitmap.height * 0.85f
                val delta = (BORROW_PAGE_SWIPE_PX * 1.4f).coerceAtMost(bitmap.height * 0.55f)
                OwnUiForeground.waitForGame()
                gestureUtils.swipeCanonical(x, from, x, from - delta, duration = 1300L)
            }
        }
    }

    /** Production Borrow traversal keeps its normal settle delay even when validation swallows dispatch. */
    private fun advanceProductionBorrowList(bitmap: Bitmap, attempt: Int) {
        borrowAccessibilityScrollFaultInjector.dispatch(attempt) {
            dispatchBorrowListSwipe(bitmap, attempt)
        }
        waitSafe(1.3)
    }

    /** Non-production Borrow diagnostics use the real Accessibility swipe path unchanged. */
    private fun swipeBorrowList(bitmap: Bitmap, attempt: Int = 0) {
        dispatchBorrowListSwipe(bitmap, attempt)
        waitSafe(1.3)
    }

    /** Build-aware Smart Borrow LOCATE traversal keeps the normal Accessibility timing, but the
     * actual gesture dispatch is gated by [BuildAwareBorrowMidListStallInjector] so a deterministic
     * mid-list dead-dispatch can be validated without waiting for the natural swallow near the list tail. */
    private fun advanceBuildAwareLocateBorrowList(
        bitmap: Bitmap,
        attempt: Int,
        uniqueRows: Int,
        injector: BuildAwareBorrowMidListStallInjector,
    ) {
        injector.dispatch(uniqueRows, attempt) { dispatchBorrowListSwipe(bitmap, attempt) }
        waitSafe(1.3)
    }

    /**
     * One bounded accessibility gesture-dispatch recovery for the borrow-list walker. On MuMu the
     * gesture dispatcher can silently die mid-run, so a page gesture no-ops although the service still
     * reads "enabled" -- exactly the dispatch-death the FSM's stuck-state path already rebinds. This lets
     * the borrow walker do the same, ONCE, when its gesture recovery ladder is exhausted: rebind the
     * service, then the walker retries one fresh gesture. Returns true only when a rebind was actually
     * issued, so a pure diagnostic with no live game attached (tempGame null) or a missing
     * WRITE_SECURE_SETTINGS grant simply stalls fail-closed rather than looping.
     */
    private fun recoverGestureDispatch(): Boolean {
        val game = tempGame ?: return false
        if (!StartModule.secureSettingsGrant) {
            MessageLog.w(TAG, "[NAV] [BORROW] Borrow-list scroll stalled after the gesture ladder; without the self-repair permission no rebind is tried, so the scroll stays stalled.")
            return false
        }
        MessageLog.w(TAG, "[NAV] [BORROW] Borrow-list scroll stalled after the gesture ladder; rebinding the accessibility service to recover silently-dead gesture dispatch.")
        // Capture the pre-toggle service object. The 2.5.9 library never clears its static instance on
        // destroy and getInstance() never returns null (it throws IllegalStateException when uninitialised or
        // when the bot is stopping), so this is the (soon to be) STALE reference we detect the reconnect
        // against. A throw here means no usable baseline; treat it as null so any live instance later reads
        // as fresh.
        val stale: MyAccessibilityService? =
            try {
                MyAccessibilityService.getInstance()
            } catch (e: IllegalStateException) {
                null
            }
        val rebound = game.forceRebindAccessibilityService()
        if (!rebound) {
            MessageLog.w(TAG, "[NAV] [BORROW] Accessibility rebind could not be issued (WRITE_SECURE_SETTINGS missing); leaving the scroll stalled.")
            return false
        }
        // The toggle only issues the setting change; the framework rebinds a fresh service object
        // asynchronously. Wait (bounded, no busy loop) until a FRESH instance -- distinct from the stale one
        // above -- is observed. Identity change is the only in-process proof the new onServiceConnected ran;
        // "instance != null" is vacuous here because the destroyed singleton is never nulled. getInstance()
        // may throw mid-reconnect; freshInstanceObserved surfaces that as "not reconnected". A timeout blocks
        // the retry so no gesture fires without a proven reconnect. A fresh object proves reconnect, not that
        // MuMu will accept the first gesture -- the walker's movement check remains the dispatch authority.
        val reconnected =
            pollUntil(
                POST_REBIND_READINESS_POLLS,
                { freshInstanceObserved(stale) { MyAccessibilityService.getInstance() } },
                { waitSafe(POST_REBIND_READINESS_INTERVAL) },
            )
        if (!reconnected) {
            MessageLog.w(TAG, "[NAV] [BORROW] No fresh accessibility instance within $POST_REBIND_READINESS_POLLS reconnect checks; leaving the scroll stalled.")
            return false
        }
        // A fresh instance proves reconnect, not that MuMu accepts the first gesture; movement is the authority.
        MessageLog.i(TAG, "[NAV] [BORROW] Fresh accessibility instance observed after rebind (reconnect confirmed); a post-rebind gesture may be attempted.")
        return true
    }

    /** Outcome of a read-only borrow-pool census, for the diagnostic entry point. */
    internal data class BorrowPoolScanResult(
        val scanId: String,
        val termination: BorrowPoolTermination,
        val rowsObserved: Int,
        val distinctRows: Int,
        val trustedAsCompletePool: Boolean,
    )

    /** Short constructor for an absolute-pixel box, so the row reader can build sub-field regions inline. */
    private fun gb(x0: Int, y0: Int, x1: Int, y1: Int) = com.steve1316.uma_android_automation.utils.GlyphBox(x0, y0, x1, y1)

    /** OCR one field box, failing to an empty string rather than throwing, so one unreadable field
     * never aborts a whole row read. Interrupts still propagate (the bot is stopping). */
    private fun ocrBorrowBox(bitmap: Bitmap, box: com.steve1316.uma_android_automation.utils.GlyphBox, threshold: Boolean, name: String): String {
        val w = box.x1 - box.x0
        val h = box.y1 - box.y0
        if (w <= 0 || h <= 0 || box.x0 < 0 || box.y0 < 0 || box.x1 > bitmap.width || box.y1 > bitmap.height) return ""
        return try {
            iu.performOCROnRegion(bitmap, box.x0, box.y0, w, h, useThreshold = threshold, useGrayscale = true, scale = 2.0, debugName = name)
        } catch (e: InterruptedException) {
            throw e
        } catch (_: Exception) {
            ""
        }
    }

    /**
     * Reads every visible Borrow Card row richly off one captured frame, for the read-only pool
     * census. The card-name band reuses the launch's proven geometry (the same read Smart Borrow
     * matches on); the rarity, level, limit-break pip, support-type, provenance, and owner fields use
     * [BorrowRowGeometry] estimates that Stage A recalibrates. Every field fails CLOSED to null and is
     * named in `unresolvedFields`; the owner's raw name is kept only for the local record and is never
     * placed in the evidence string. This method reads only: it dispatches no tap.
     */
    private fun readBorrowPoolRichRows(bitmap: Bitmap, pageIndex: Int, captureEvidence: Boolean): List<RichBorrowReadRow> {
        val duplicatePills = LabelDuplicateSupport.findAll(iu, sourceBitmap = bitmap)
        val traineePills = LabelTraineeConflict.findAll(iu, sourceBitmap = bitmap)
        val sampler = SparkPixelSampler { x, y -> bitmap.getPixel(x, y) }
        return LabelBorrowLastLogin.findAll(iu, sourceBitmap = bitmap)
            .sortedBy { it.y }
            .mapNotNull { pill ->
                val pillY = pill.y.toInt()
                val centerY = pillY - BORROW_PILL_TO_ROW_CENTER_PX
                if (centerY - BORROW_NAME_BAND_HALF_HEIGHT < 150 || centerY + BORROW_NAME_BAND_HALF_HEIGHT > bitmap.height - 300) return@mapNotNull null

                val inPillWindow = { p: org.opencv.core.Point -> p.y >= centerY - BORROW_DUPLICATE_PILL_MAX_OFFSET && p.y <= centerY - BORROW_DUPLICATE_PILL_MIN_OFFSET }
                val blockedTag =
                    when {
                        duplicatePills.any(inPillWindow) -> BorrowBlockedTag.DUPLICATE
                        traineePills.any(inPillWindow) -> BorrowBlockedTag.TRAINEE
                        else -> null
                    }

                // Read the outfit (top) and character (bottom) lines of the name band as SEPARATE
                // regions. The launch's Smart Borrow reader OCRs the whole band at once, which is fine
                // for its fuzzy contains-match; here the two lines must stay apart, because a corrupted
                // closing bracket (the ']' reads as 'D1'/'l' on live captures) merges them into one
                // unsplittable string and loses the character name. Splitting the band keeps the
                // character clean regardless of the bracket glyph.
                // Line centers measured off the live picker relative to the Last Login pill (pillY):
                // owner ~pillY-148, outfit ~pillY-90, character ~pillY-49. The outfit and character
                // bands are cut just above and below the pillY-70 gap between them, and both sit BELOW
                // the owner line so the owner name can never leak into the outfit read.
                val nameX0 = (bitmap.width * 0.21).toInt()
                val nameX1 = (bitmap.width * 0.72).toInt()
                val outfitRaw = ocrBorrowBox(bitmap, gb(nameX0, pillY - 113, nameX1, pillY - 71), threshold = false, name = "borrow_pool_outfit")
                val charRaw = ocrBorrowBox(bitmap, gb(nameX0, pillY - 70, nameX1, pillY - 26), threshold = false, name = "borrow_pool_char")
                val nameRaw = "$outfitRaw | $charRaw"
                var character = charRaw.replace("\n", " ").trim().ifEmpty { null }
                var outfit = cleanBorrowOutfit(outfitRaw)
                // Fallback for a mis-placed split (a line that landed empty): re-parse the combined text
                // with the single-line parser so a readable row is not lost to the split geometry.
                if (character == null) {
                    val (c, o) = splitBorrowName("$outfitRaw\n$charRaw")
                    character = c
                    if (outfit == null) outfit = o
                }

                val rarityRaw = ocrBorrowBox(bitmap, BorrowRowGeometry.rarityBadge(pillY), threshold = true, name = "borrow_pool_rarity")
                val levelRaw = ocrBorrowBox(bitmap, BorrowRowGeometry.level(pillY), threshold = true, name = "borrow_pool_level")
                val provRaw = ocrBorrowBox(bitmap, BorrowRowGeometry.provenancePill(pillY), threshold = true, name = "borrow_pool_prov")
                val ownerNameRaw = ocrBorrowBox(bitmap, BorrowRowGeometry.ownerName(pillY), threshold = false, name = "borrow_pool_owner").replace("\n", " ").trim().ifEmpty { null }

                val rarity = parseBorrowRarity(rarityRaw)
                val level = parseBorrowLevel(levelRaw)
                val sourceType = parseBorrowSourceType(provRaw)
                val ownerAlias = redactOwnerAlias(ownerNameRaw)
                val pipBox = BorrowRowGeometry.limitBreakPips(pillY)
                val cyan = countLimitBreakCyan(sampler, pipBox)
                val limitBreakIndex = readLimitBreakPips(sampler, pipBox)
                val supportType = classifyBorrowSupportType(sampler, BorrowRowGeometry.typeIcon(pillY))

                val unresolved = mutableListOf<String>()
                if (character == null) unresolved.add("character")
                if (outfit == null) unresolved.add("outfit")
                if (rarity == null) unresolved.add("rarity")
                if (level == null) unresolved.add("level")
                if (limitBreakIndex == null) unresolved.add("limitBreakIndex")
                if (supportType == null) unresolved.add("supportType")
                if (sourceType == BorrowSourceType.UNKNOWN) unresolved.add("sourceType")
                if (ownerAlias == null) unresolved.add("ownerAlias")

                val confidence = if (character != null && limitBreakIndex != null) "high" else "low"
                val fingerprint = borrowPoolRowFingerprint(character, ownerAlias)
                // Evidence for the local log/audit only: card fields and raw reads, never the owner name.
                val evidence =
                    "name='${nameRaw.replace("\n", " ").trim().take(48)}' rarity='${rarityRaw.trim().take(8)}' " +
                        "level='${levelRaw.trim().take(8)}' lbCyan=$cyan prov='${provRaw.trim().take(16)}' page=$pageIndex tag=${blockedTag ?: "none"}"

                if (captureEvidence) {
                    MessageLog.i(
                        TAG,
                        "[BORROW-POOL] page=$pageIndex pillY=$pillY char='${character ?: "?"}' outfit='${outfit ?: "?"}' " +
                            "rarity=${rarity ?: "?"} lvl=${level ?: "?"} lb=${limitBreakIndex ?: "?"}(cyan=$cyan) type=${supportType ?: "?"} " +
                            "src=$sourceType owner=${ownerAlias ?: "none"} tag=${blockedTag ?: "none"} unresolved=$unresolved",
                    )
                }

                BorrowRowObservation(
                    pageIndex = pageIndex,
                    character = character,
                    outfit = outfit,
                    rarity = rarity,
                    supportType = supportType,
                    level = level,
                    limitBreakIndex = limitBreakIndex,
                    sourceType = sourceType,
                    ownerAlias = ownerAlias,
                    ownerNameRaw = ownerNameRaw,
                    blockedTag = blockedTag,
                    rowFingerprint = fingerprint,
                    confidence = confidence,
                    unresolvedFields = unresolved,
                    evidence = evidence,
                ).let { RichBorrowReadRow(centerY.toDouble(), it) }
            }
    }

    /** One reopened rich row paired with its live tap Y-center on the frame it was read from. The
     * center is per-frame, so a caller tapping it MUST use the value from the SAME capture (never a
     * remembered one); that is how the select stage revalidates a row's coordinate before tapping it. */
    private data class RichBorrowReadRow(val centerY: Double, val observation: BorrowRowObservation)

    /** Back-compat projection for callers that only need the observations (the pool census and the
     * read-only locate rehearsal): the rich rows without their per-frame tap centers. */
    private fun readBorrowPoolRowsRich(bitmap: Bitmap, pageIndex: Int, captureEvidence: Boolean): List<BorrowRowObservation> =
        readBorrowPoolRichRows(bitmap, pageIndex, captureEvidence).map { it.observation }

    /**
     * Read-only Borrow Card pool census (DeckLab Phase 2B). Park the game on the career-start Support
     * Formation screen with the Friends slot EMPTY, then start the bot: it opens the borrow picker,
     * reads every visible row richly, pages with the SAME bounded walker the launch uses, and closes
     * the picker. It NEVER taps a row, selects a borrow, presses Start Career, changes a formation, or
     * spends anything; the only gestures are open (empty-slot icon), page swipes, and Close.
     *
     * [entryLimit] caps distinct rows for the staged Stage A/B/C validation (0 = the whole visible
     * pool). [captureEvidence] turns on per-field raw-read logging for offline calibration. Rows are
     * de-duplicated across overlapping pages by their scroll-stable fingerprint, so the same card seen
     * on two pages is counted once.
     */
    internal fun scanBorrowPoolReadOnly(injectedUtils: CustomImageUtils, entryLimit: Int = 0, captureEvidence: Boolean = false): BorrowPoolScanResult {
        imageUtils = injectedUtils
        val startedAt = System.currentTimeMillis()
        val scanId = "bp-$startedAt-${java.util.UUID.randomUUID().toString().substring(0, 8)}"
        MessageLog.i(TAG, "[BORROW-POOL] ===== Read-only borrow pool census scanId=$scanId entryLimit=${if (entryLimit > 0) entryLimit else "none"} evidence=${if (captureEvidence) "on" else "off"} =====")

        val startBitmap = iu.getSourceBitmap()
        if (!LabelSupportFormation.check(iu, sourceBitmap = startBitmap)) {
            MessageLog.e(TAG, "[BORROW-POOL] Not on the career-start Support Formation screen. Park the game there first. No gesture dispatched. Stopping. ===== end =====")
            persistBorrowPoolScan(scanId, startedAt, startBitmap, 0, 0, emptyList(), BorrowPoolTermination.PRECONDITION_FAILED)
            return BorrowPoolScanResult(scanId, BorrowPoolTermination.PRECONDITION_FAILED, 0, 0, false)
        }
        if (!IconFriendSlotEmpty.check(iu, sourceBitmap = startBitmap)) {
            MessageLog.e(TAG, "[BORROW-POOL] Friend slot is not empty; start the census with an empty Friends slot so opening the picker is reversible. No gesture dispatched. Stopping. ===== end =====")
            persistBorrowPoolScan(scanId, startedAt, startBitmap, 0, 0, emptyList(), BorrowPoolTermination.PRECONDITION_FAILED)
            return BorrowPoolScanResult(scanId, BorrowPoolTermination.PRECONDITION_FAILED, 0, 0, false)
        }

        if (!reopenBorrowPicker(replaceMode = false)) {
            MessageLog.e(TAG, "[BORROW-POOL] Could not open the Borrow Card picker from the empty friend slot. Stopping. ===== end =====")
            persistBorrowPoolScan(scanId, startedAt, startBitmap, 0, 0, emptyList(), BorrowPoolTermination.PRECONDITION_FAILED)
            return BorrowPoolScanResult(scanId, BorrowPoolTermination.PRECONDITION_FAILED, 0, 0, false)
        }
        waitSafe(2.0)

        val observations = LinkedHashMap<String, BorrowRowObservation>()
        var latestRows: List<BorrowRowObservation> = emptyList()
        var entryLimitHit = false

        // A dedicated walker so the census does its rich read in the SAME pass the paging walks, with
        // no second OCR sweep and no "Smart Borrow rejected" launch logging. Bounds and end-of-list
        // rules are the launch's, so the census cannot page further or loop where a launch would not.
        val walker =
            BorrowListWalker(
                maxPageGestures = MAX_BORROW_SCAN_PAGES,
                maxSwallowedRetries = MAX_BORROW_SWALLOWED_SWIPE_RETRIES,
                readScreen = {
                    val bmp = iu.getSourceBitmap()
                    lastBorrowListBitmap = bmp
                    latestRows = readBorrowPoolRowsRich(bmp, observations.size, captureEvidence)
                    // Route names by tag exactly as the launch reader does, so a screen of nothing but
                    // blocked rows still counts as a real screen and is not mistaken for the list end.
                    val readable = latestRows.filter { it.blockedTag == null }.map { 0.0 to nameKeyOf(it) }
                    val blocked = latestRows.filter { it.blockedTag != null }.map { nameKeyOf(it) }
                    BorrowScan(readable, duplicateTexts = blocked)
                },
                advancePage = { attempt -> lastBorrowListBitmap?.let { swipeBorrowList(it, attempt) } },
                recoverService = { recoverGestureDispatch() },
                abort = { !BotService.isRunning || StartModule.queueStopRequested },
                log = { MessageLog.i(TAG, "[BORROW-POOL] $it") },
            )

        val walk =
            walker.walk { _, _ ->
                for (obs in latestRows) {
                    observations.putIfAbsent(obs.rowFingerprint, obs)
                    if (entryLimit > 0 && observations.size >= entryLimit) {
                        entryLimitHit = true
                        return@walk true
                    }
                }
                false
            }

        // Always leave the picker the way it was found: closed, friend slot still empty.
        ButtonClose.click(iu)
        waitSafe(1.5)

        val termination = borrowWalkEndToTermination(walk.end, entryLimitHit)
        val rows = observations.values.toList()
        persistBorrowPoolScan(scanId, startedAt, lastBorrowListBitmap ?: startBitmap, walk.screensInspected, walk.pageGestures, rows, termination)

        val doneBitmap = iu.getSourceBitmap()
        val onFormation = LabelSupportFormation.check(iu, sourceBitmap = doneBitmap)
        val slotEmpty = IconFriendSlotEmpty.check(iu, sourceBitmap = doneBitmap)
        MessageLog.i(TAG, "[BORROW-POOL] returnedToSupportFormation=$onFormation friendSlotStillEmpty=$slotEmpty (nothing was selected)")
        if (!onFormation || !slotEmpty) {
            MessageLog.w(TAG, "[BORROW-POOL] Did not return cleanly to an empty Support Formation. Close any open dialog by hand and confirm the friend slot is still empty.")
        }

        val unreadable = rows.count { it.character == null }
        val complete = (termination == BorrowPoolTermination.UI_END_REACHED || termination == BorrowPoolTermination.VISIBLE_WINDOW_COMPLETE)
        val trusted = complete && unreadable == 0 && rows.isNotEmpty()
        MessageLog.i(
            TAG,
            "[BORROW-POOL] scanId=$scanId rowsObserved=${rows.size} distinct=${observations.size} unreadable=$unreadable " +
                "screens=${walk.screensInspected} pageGestures=${walk.pageGestures} termination=$termination trustedAsCompletePool=$trusted " +
                "runtime=${(System.currentTimeMillis() - startedAt) / 1000}s ===== end =====",
        )
        return BorrowPoolScanResult(scanId, termination, rows.size, observations.size, trusted)
    }

    /** Name identity of a row for the walker's paging dedup: outfit + character, empty when neither read. */
    private fun nameKeyOf(obs: BorrowRowObservation): String = listOfNotNull(obs.outfit, obs.character).joinToString(" ").trim()

    /** Writes the observed rows then the scan header to the gitignored borrow-pool corpus. Rows first
     * so a truncated write leaves headerless rows (a partial) rather than a header promising rows that
     * are absent. The raw owner name rides only in these local records, never in the repo. */
    private fun persistBorrowPoolScan(
        scanId: String,
        startedAt: Long,
        frame: Bitmap,
        screensInspected: Int,
        pageGestures: Int,
        rows: List<BorrowRowObservation>,
        termination: BorrowPoolTermination,
    ) {
        for (obs in rows) OutcomeCorpus.append(context, serializeBorrowRow(scanId, obs), OutcomeCorpus.BORROW_POOL_PATH)
        val unreadable = rows.count { it.character == null }
        val complete = (termination == BorrowPoolTermination.UI_END_REACHED || termination == BorrowPoolTermination.VISIBLE_WINDOW_COMPLETE)
        val header =
            BorrowPoolScanHeader(
                scanId = scanId,
                startedAt = startedAt,
                completedAt = System.currentTimeMillis(),
                appVersion = BuildConfig.VERSION_NAME,
                screenWidth = frame.width,
                screenHeight = frame.height,
                screensInspected = screensInspected,
                pageGestures = pageGestures,
                rowsObserved = rows.size,
                distinctRows = rows.size,
                entryLimit = 0,
                termination = termination,
                trustedAsCompletePool = complete && unreadable == 0 && rows.isNotEmpty(),
                evidenceCropCount = 0,
            )
        OutcomeCorpus.append(context, serializeBorrowScanHeader(header), OutcomeCorpus.BORROW_POOL_PATH)
    }

    /** Reads the operator-pushed Smart Borrow intent JSON, or null when the file is absent/unreadable
     * (fail closed: the locate rehearsal cannot run without an intent). Never throws except on interrupt. */
    private fun readSmartBorrowIntentFile(): SmartBorrowIntent? {
        return try {
            val file = java.io.File(context.getExternalFilesDir(null), OutcomeCorpus.SMART_BORROW_INTENT_PATH)
            if (!file.isFile) {
                MessageLog.e(TAG, "[BORROW-LOCATE] No intent at ${OutcomeCorpus.SMART_BORROW_INTENT_PATH}; push one with deck-lab.mjs --emit-borrow-intent first.")
                return null
            }
            parseSmartBorrowIntent(file.readText())
        } catch (e: InterruptedException) {
            throw e
        } catch (e: Exception) {
            MessageLog.e(TAG, "[BORROW-LOCATE] Failed to read the intent file: $e")
            null
        }
    }

    /**
     * Read-only Smart Borrow LOCATE rehearsal (DeckLab Smart Borrow 2.0, Stage A). Reads the pushed
     * [SmartBorrowIntent], opens the Borrow Card picker on the career-start Support Formation screen,
     * reads every visible row with the census reader, and resolves which live row is the recommended
     * card via [SmartBorrowLocator] (canonical character + outfit + limit break). It reports the pre-tap
     * proof and STOPS: it taps no row, selects no borrow, never presses Start Career, and spends
     * nothing. Fails closed on a missing/invalid intent, the wrong screen, a non-empty Friends slot, or a
     * picker that will not open. Because the device has no catalogue, "resolved == intended" is asserted
     * as "the intent's canonical identity matched exactly one borrowable row"; that identity is what the
     * offline recommendation tied to the intent's supportCardId. Tagged [BORROW-LOCATE].
     */
    internal fun locateSmartBorrowIntentReadOnly(injectedUtils: CustomImageUtils): SmartBorrowLocateResult {
        imageUtils = injectedUtils
        val startedAt = System.currentTimeMillis()
        MessageLog.i(TAG, "[BORROW-LOCATE] ===== Read-only Smart Borrow locate rehearsal (taps no card, never presses Start Career) =====")

        val intent = readSmartBorrowIntentFile()
        if (intent == null) {
            MessageLog.e(TAG, "[BORROW-LOCATE] No usable intent. Stopping. ===== end =====")
            persistSmartBorrowLocate(startedAt, null, null, 0, 0, onFormation = false, slotEmpty = false)
            return SmartBorrowLocateResult(SmartBorrowLocateResult.Status.INTENT_MISSING, failureReason = "no usable intent file")
        }
        MessageLog.i(
            TAG,
            "[BORROW-LOCATE] intent target=${intent.targetProfile} card=${intent.displayName} (#${intent.supportCardId}) " +
                "expectedLB=${intent.expectedLimitBreak ?: "unknown"} scanId=${intent.sourceBorrowScanId ?: "-"} digest=${intent.recommendationEvidenceDigest ?: "-"}",
        )

        val startBitmap = iu.getSourceBitmap()
        if (!LabelSupportFormation.check(iu, sourceBitmap = startBitmap)) {
            MessageLog.e(TAG, "[BORROW-LOCATE] Not on the career-start Support Formation screen. Park the game there first. No gesture dispatched. Stopping. ===== end =====")
            persistSmartBorrowLocate(startedAt, intent, null, 0, 0, onFormation = false, slotEmpty = false)
            return SmartBorrowLocateResult(SmartBorrowLocateResult.Status.NOT_ON_SUPPORT_FORMATION, intent = intent, failureReason = "not on Support Formation")
        }
        if (!IconFriendSlotEmpty.check(iu, sourceBitmap = startBitmap)) {
            MessageLog.e(TAG, "[BORROW-LOCATE] Friend slot is not empty; start the locate with an empty Friends slot so opening the picker is reversible. No gesture dispatched. Stopping. ===== end =====")
            persistSmartBorrowLocate(startedAt, intent, null, 0, 0, onFormation = true, slotEmpty = false)
            return SmartBorrowLocateResult(SmartBorrowLocateResult.Status.FRIEND_SLOT_NOT_EMPTY, intent = intent, failureReason = "friend slot not empty at start")
        }

        // Seed the active-trainee identity exactly as the census/launch do, so a trainee-conflict row is
        // tagged blocked here too and never counts as the located card.
        borrowExcludedCharacters.clear()
        borrowLaunchTraineeTarget =
            if (SettingsHelper.getBooleanSetting("runQueue", "enableTraineeRotation", false)) {
                SettingsHelper.getStringSetting("queueState", "currentTrainee")
            } else {
                SettingsHelper.getStringSetting("general", "appliedPresetTrainee")
            }

        if (!reopenBorrowPicker(replaceMode = false)) {
            MessageLog.e(TAG, "[BORROW-LOCATE] Could not open the Borrow Card picker from the empty friend slot. Stopping. ===== end =====")
            persistSmartBorrowLocate(startedAt, intent, null, 0, 0, onFormation = true, slotEmpty = true)
            return SmartBorrowLocateResult(SmartBorrowLocateResult.Status.PICKER_OPEN_FAILED, intent = intent, failureReason = "picker did not open")
        }
        waitSafe(2.0)

        // Read the whole bounded pool read-only, exactly like the census: same reader, same walker, no
        // tap on any row.
        val observations = LinkedHashMap<String, BorrowRowObservation>()
        var latestRows: List<BorrowRowObservation> = emptyList()
        val midListStallInjector =
            BuildAwareBorrowMidListStallInjector(
                armed =
                    buildAwareBorrowMidListStallEnabled(
                        SettingsHelper.getStringSetting("debug", BUILD_AWARE_BORROW_MID_LIST_STALL_SETTING),
                    ),
                log = { MessageLog.i(TAG, "[BORROW-LOCATE] [BUILD-AWARE-HOST-FAULT] $it") },
            )
        val walker =
            BorrowListWalker(
                maxPageGestures = MAX_BORROW_LOCATE_SCAN_PAGES,
                maxSwallowedRetries = MAX_BORROW_SWALLOWED_SWIPE_RETRIES,
                readScreen = {
                    val bmp = iu.getSourceBitmap()
                    lastBorrowListBitmap = bmp
                    latestRows = readBorrowPoolRowsRich(bmp, observations.size, false)
                    val readable = latestRows.filter { it.blockedTag == null }.map { 0.0 to nameKeyOf(it) }
                    val blocked = latestRows.filter { it.blockedTag != null }.map { nameKeyOf(it) }
                    BorrowScan(readable, duplicateTexts = blocked)
                },
                advancePage = { attempt ->
                    lastBorrowListBitmap?.let { advanceBuildAwareLocateBorrowList(it, attempt, observations.size, midListStallInjector) }
                },
                recoverService = { recoverGestureDispatch() },
                recoverHost = {
                    midListStallInjector.release()
                    recoverBorrowScrollWithHost().also { report ->
                        MessageLog.i(
                            TAG,
                            "[BORROW-LOCATE] Host recovery rung completed after Accessibility exhaustion: " +
                                "${report.execution.status}/${report.movement}/${report.detailCode}.",
                        )
                    }
                },
                abort = { !BotService.isRunning || StartModule.queueStopRequested },
                log = { MessageLog.i(TAG, "[BORROW-LOCATE] $it") },
            )
        val walk =
            walker.walk { _, _ ->
                for (obs in latestRows) observations.putIfAbsent(obs.rowFingerprint, obs)
                false
            }
        if (walk.stalled) {
            MessageLog.w(TAG, "[BORROW-LOCATE] the borrow list stopped moving before a natural end (scroll stalled after the recovery ladder); the pool was not fully traversed.")
        } else if (walk.end == BorrowWalkEnd.MAX_PAGES) {
            MessageLog.w(TAG, "[BORROW-LOCATE] the healthy locate scan budget ($MAX_BORROW_LOCATE_SCAN_PAGES pages) was exhausted before a natural end; the pool was not fully traversed (a healthy cutoff, not a stall).")
        }

        // Always leave the picker the way it was found: closed, friend slot still empty. Never a tap.
        ButtonClose.click(iu)
        waitSafe(1.5)

        val rows = observations.values.toList()
        val match = SmartBorrowLocator.locate(intent, rows.map { it.toLocatable() })
        val selectionEvidenceComplete = computeSelectionEvidenceComplete(intent, match, walk.stalled)
        val located = match.row
        MessageLog.i(
            TAG,
            "[BORROW-LOCATE] verdict=${match.verdict} reason=\"${match.reason}\" rowsObserved=${rows.size} identityCandidates=${match.identityCandidates.size}" +
                (if (match.disambiguatedByAlias) " (via source alias)" else ""),
        )
        if (located != null) {
            // Pre-tap proof: the exact live row the intent resolves to, and the assertion that it is the
            // one card the offline recommendation stands for. NO tap follows in this stage.
            MessageLog.i(
                TAG,
                "[BORROW-LOCATE] LOCATED page=${located.pageIndex} character=\"${located.character ?: "-"}\" outfit=\"${located.outfit ?: "-"}\" " +
                    "level=${located.level ?: "-"} lb=${located.limitBreakIndex ?: "-"} owner=${located.ownerAlias ?: "-"} confidence=${located.confidence ?: "-"}",
            )
            MessageLog.i(TAG, "[BORROW-LOCATE] ASSERT resolved identity == intended card #${intent.supportCardId} (${intent.displayName}): OK. No tap dispatched (Stage A locate-only).")
        }

        val doneBitmap = iu.getSourceBitmap()
        val onFormation = LabelSupportFormation.check(iu, sourceBitmap = doneBitmap)
        val slotEmpty = IconFriendSlotEmpty.check(iu, sourceBitmap = doneBitmap)
        MessageLog.i(TAG, "[BORROW-LOCATE] returnedToSupportFormation=$onFormation friendSlotStillEmpty=$slotEmpty (nothing was selected)")
        if (!onFormation || !slotEmpty) {
            MessageLog.w(TAG, "[BORROW-LOCATE] Did not return cleanly to an empty Support Formation. Close any open dialog by hand and confirm the friend slot is still empty.")
        }
        persistSmartBorrowLocate(startedAt, intent, match, rows.size, match.identityCandidates.size, onFormation, slotEmpty)

        val status =
            when (match.verdict) {
                SmartBorrowLocateVerdict.LOCATED -> SmartBorrowLocateResult.Status.LOCATED
                SmartBorrowLocateVerdict.NOT_FOUND -> SmartBorrowLocateResult.Status.CARD_NOT_FOUND
                SmartBorrowLocateVerdict.LB_MISMATCH -> SmartBorrowLocateResult.Status.LB_MISMATCH
                SmartBorrowLocateVerdict.AMBIGUOUS -> SmartBorrowLocateResult.Status.AMBIGUOUS
            }
        MessageLog.i(
            TAG,
            "[BORROW-LOCATE] status=$status traversalComplete=${walk.fullyTraversed} selectionEvidenceComplete=$selectionEvidenceComplete " +
                "runtime=${(System.currentTimeMillis() - startedAt) / 1000}s ===== end =====",
        )
        return SmartBorrowLocateResult(
            status,
            intent = intent,
            rowsObserved = rows.size,
            match = match,
            returnedToSupportFormation = onFormation,
            friendSlotStillEmpty = slotEmpty,
            traversalComplete = walk.fullyTraversed,
            traversalStalled = walk.stalled,
            selectionEvidenceComplete = selectionEvidenceComplete,
        )
    }

    /** Appends one read-only locate record to the local corpus. Best-effort; a persist failure never
     * disturbs the diagnostic. Carries no raw owner name (the observation's owner alias only). */
    private fun persistSmartBorrowLocate(
        startedAt: Long,
        intent: SmartBorrowIntent?,
        match: SmartBorrowLocateMatch?,
        rowsObserved: Int,
        identityCandidates: Int,
        onFormation: Boolean,
        slotEmpty: Boolean,
    ) {
        val located = match?.row
        val record =
            JSONObject().apply {
                put("record", "smart_borrow_locate")
                put("started_at", startedAt)
                put("completed_at", System.currentTimeMillis())
                put("app_version", BuildConfig.VERSION_NAME)
                put("intent_digest", intent?.recommendationEvidenceDigest ?: JSONObject.NULL)
                put("target_profile", intent?.targetProfile ?: JSONObject.NULL)
                put("support_card_id", intent?.supportCardId ?: JSONObject.NULL)
                put("canonical_character", intent?.canonicalCharacter ?: JSONObject.NULL)
                put("canonical_title", intent?.canonicalTitle ?: JSONObject.NULL)
                put("expected_level", intent?.expectedLevel ?: JSONObject.NULL)
                put("expected_limit_break", intent?.expectedLimitBreak ?: JSONObject.NULL)
                put("source_scan_id", intent?.sourceBorrowScanId ?: JSONObject.NULL)
                put("verdict", match?.verdict?.name ?: "NO_INTENT")
                put("reason", match?.reason ?: JSONObject.NULL)
                put("rows_observed", rowsObserved)
                put("identity_candidate_count", identityCandidates)
                put("located", located != null)
                put("disambiguated_by_alias", match?.disambiguatedByAlias ?: false)
                put("located_page", located?.pageIndex ?: JSONObject.NULL)
                put("located_character", located?.character ?: JSONObject.NULL)
                put("located_outfit", located?.outfit ?: JSONObject.NULL)
                put("located_level", located?.level ?: JSONObject.NULL)
                put("located_limit_break", located?.limitBreakIndex ?: JSONObject.NULL)
                put("located_owner_alias", located?.ownerAlias ?: JSONObject.NULL)
                put("tapped", false)
                put("returned_to_support_formation", onFormation)
                put("friend_slot_still_empty", slotEmpty)
            }
        OutcomeCorpus.append(context, record, OutcomeCorpus.SMART_BORROW_LOCATE_PATH)
    }

    /**
     * Borrow "Remove" behaviour probe (DeckLab Smart Borrow 2.0 enabler). With a card ALREADY borrowed
     * (the operator places a throwaway one by hand), it opens the picker via the friend-slot banner,
     * taps the Remove control, and records whether the Friends slot returned to empty. This is the one
     * deliberate mutation among these diagnostics; it exists to prove the reversible rollback path the
     * future select+rollback stage needs. It spends nothing and never presses Start Career. Fails closed
     * on the wrong screen or an already-empty slot. Tagged [BORROW-REMOVE-PROBE].
     */
    internal fun probeBorrowRemoveBehavior(injectedUtils: CustomImageUtils): BorrowRemoveProbeResult {
        imageUtils = injectedUtils
        val startedAt = System.currentTimeMillis()
        MessageLog.i(TAG, "[BORROW-REMOVE-PROBE] ===== Borrow Remove behaviour probe (removes a throwaway borrow; never presses Start Career) =====")

        val startBitmap = iu.getSourceBitmap()
        if (!LabelSupportFormation.check(iu, sourceBitmap = startBitmap)) {
            MessageLog.e(TAG, "[BORROW-REMOVE-PROBE] Not on the career-start Support Formation screen. Park the game there first. No gesture dispatched. Stopping. ===== end =====")
            persistBorrowRemoveProbe(startedAt, BorrowRemoveProbeResult.Status.NOT_ON_SUPPORT_FORMATION, removeControlFound = false, slotEmptyAfter = false)
            return BorrowRemoveProbeResult(BorrowRemoveProbeResult.Status.NOT_ON_SUPPORT_FORMATION, failureReason = "not on Support Formation")
        }
        if (IconFriendSlotEmpty.check(iu, sourceBitmap = startBitmap)) {
            MessageLog.e(TAG, "[BORROW-REMOVE-PROBE] Friend slot is already empty; borrow ANY throwaway card by hand first so there is something to remove. No gesture dispatched. Stopping. ===== end =====")
            persistBorrowRemoveProbe(startedAt, BorrowRemoveProbeResult.Status.FRIEND_SLOT_ALREADY_EMPTY, removeControlFound = false, slotEmptyAfter = true)
            return BorrowRemoveProbeResult(BorrowRemoveProbeResult.Status.FRIEND_SLOT_ALREADY_EMPTY, failureReason = "friend slot already empty")
        }

        // Reopen the picker over the filled slot via its Friends banner (the same reopen the launch's
        // duplicate-replacement uses).
        if (!reopenBorrowPicker(replaceMode = true)) {
            MessageLog.e(TAG, "[BORROW-REMOVE-PROBE] Could not open the Borrow Card picker from the filled friend slot's banner. Stopping. ===== end =====")
            persistBorrowRemoveProbe(startedAt, BorrowRemoveProbeResult.Status.PICKER_OPEN_FAILED, removeControlFound = false, slotEmptyAfter = false)
            return BorrowRemoveProbeResult(BorrowRemoveProbeResult.Status.PICKER_OPEN_FAILED, failureReason = "picker did not open")
        }
        waitSafe(2.0)

        val (removeLocation, _) = ButtonBorrowCardRemove.find(iu)
        if (removeLocation == null) {
            MessageLog.w(TAG, "[BORROW-REMOVE-PROBE] No Remove control on the opened picker. Closing without a tap. ===== end =====")
            ButtonClose.click(iu)
            waitSafe(1.5)
            val after = iu.getSourceBitmap()
            val slotEmpty = IconFriendSlotEmpty.check(iu, sourceBitmap = after)
            persistBorrowRemoveProbe(startedAt, BorrowRemoveProbeResult.Status.REMOVE_CONTROL_ABSENT, removeControlFound = false, slotEmptyAfter = slotEmpty)
            return BorrowRemoveProbeResult(BorrowRemoveProbeResult.Status.REMOVE_CONTROL_ABSENT, removeControlFound = false, slotEmptyAfter = slotEmpty)
        }

        MessageLog.i(TAG, "[BORROW-REMOVE-PROBE] Remove control found at (${removeLocation.x.toInt()}, ${removeLocation.y.toInt()}). Tapping it to clear the throwaway borrow...")
        ButtonBorrowCardRemove.click(iu)
        waitSafe(2.0)

        // The Remove may close the picker or leave it open; make sure we end on the formation, then read
        // the slot. If a picker is still open, closing it is safe (no card was picked).
        val afterTapBitmap = iu.getSourceBitmap()
        if (!LabelSupportFormation.check(iu, sourceBitmap = afterTapBitmap)) {
            ButtonClose.click(iu)
            waitSafe(1.5)
        }
        val doneBitmap = iu.getSourceBitmap()
        val onFormation = LabelSupportFormation.check(iu, sourceBitmap = doneBitmap)
        val slotEmpty = IconFriendSlotEmpty.check(iu, sourceBitmap = doneBitmap)
        val status =
            if (onFormation && slotEmpty) BorrowRemoveProbeResult.Status.REMOVE_CLEARS_TO_EMPTY else BorrowRemoveProbeResult.Status.REMOVE_DID_NOT_CLEAR
        MessageLog.i(
            TAG,
            "[BORROW-REMOVE-PROBE] afterRemove onFormation=$onFormation friendSlotEmpty=$slotEmpty -> $status. " +
                (if (status == BorrowRemoveProbeResult.Status.REMOVE_CLEARS_TO_EMPTY) "Remove IS a reversible rollback path." else "Remove did NOT restore an empty slot; the rollback path is NOT proven.") +
                " ===== end =====",
        )
        persistBorrowRemoveProbe(startedAt, status, removeControlFound = true, slotEmptyAfter = slotEmpty)
        return BorrowRemoveProbeResult(status, removeControlFound = true, slotEmptyAfter = slotEmpty, returnedToSupportFormation = onFormation)
    }

    /** Appends one Remove-probe record to the local corpus. Best-effort. */
    private fun persistBorrowRemoveProbe(startedAt: Long, status: BorrowRemoveProbeResult.Status, removeControlFound: Boolean, slotEmptyAfter: Boolean) {
        val record =
            JSONObject().apply {
                put("record", "borrow_remove_probe")
                put("started_at", startedAt)
                put("completed_at", System.currentTimeMillis())
                put("app_version", BuildConfig.VERSION_NAME)
                put("status", status.name)
                put("remove_control_found", removeControlFound)
                put("friend_slot_empty_after", slotEmptyAfter)
            }
        OutcomeCorpus.append(context, record, OutcomeCorpus.BORROW_REMOVE_PROBE_PATH)
    }

    /** Whether one borrow row's name-band OCR text carries the intent's canonical character AND title.
     * The combined band ("[outfit]\ncharacter") contains both, so the same OCR-noise-tolerant contains
     * test the locator uses on the split fields resolves the row here too. */
    private fun intentTextMatch(intent: SmartBorrowIntent, text: String): Boolean =
        borrowRowMatchesPreference(text, intent.canonicalCharacter) &&
            (intent.canonicalTitle == null || borrowRowMatchesPreference(text, intent.canonicalTitle!!))

    /** Fresh check that the screen is the Support Formation with an empty Friends slot. */
    private fun onEmptySupportFormation(): Boolean {
        val bmp = iu.getSourceBitmap()
        return LabelSupportFormation.check(iu, sourceBitmap = bmp) && IconFriendSlotEmpty.check(iu, sourceBitmap = bmp)
    }

    /** Best-effort OCR of the TP counter band ("<current>/<max>") at the top of the career-start
     * screen. The borrow/remove flow spends no TP by construction, so this corroborates the record and
     * is never a gate: an unreadable stylized counter must not fail the rehearsal. Returns raw OCR. */
    private fun readTpBandRaw(bitmap: Bitmap): String {
        return try {
            iu.performOCROnRegion(
                bitmap,
                (bitmap.width * 0.35).toInt(),
                (bitmap.height * 0.028).toInt(),
                (bitmap.width * 0.17).toInt(),
                (bitmap.height * 0.026).toInt(),
                useThreshold = true,
                useGrayscale = true,
                scale = 3.0,
                debugName = "borrow_select_tp",
            )
        } catch (e: InterruptedException) {
            throw e
        } catch (_: Exception) {
            ""
        }
    }

    /** Current TP as read from a [readTpBandRaw] string ("100/100" -> 100), or null when unreadable. */
    private fun parseTpCurrent(raw: String): Int? {
        val m = Regex("(\\d{1,3})\\s*/\\s*(\\d{1,3})").find(raw.replace(" ", "")) ?: return null
        return m.groupValues[1].toIntOrNull()
    }

    /**
     * Reads the reopened picker (already open over the FILLED slot) to decide whether the committed
     * borrow is the intent's card. Walks the bounded pool, and for each page finds the "Selected" pill
     * ([LabelBorrowSelected]) and the rich rows, associating a pill with a row by the SAME top-of-row
     * window the duplicate/trainee pills use. Collects every row the game marks selected, stops as soon
     * as one is found (the game marks exactly one), and defers the verdict to [SmartBorrowSelectionVerifier].
     * Never taps a row.
     */
    private fun readSelectedSlotRows(): List<LocatableBorrowRow> {
        val selectedRows = mutableListOf<LocatableBorrowRow>()
        val walker =
            BorrowListWalker(
                maxPageGestures = MAX_BORROW_SCAN_PAGES,
                maxSwallowedRetries = MAX_BORROW_SWALLOWED_SWIPE_RETRIES,
                readScreen = {
                    val bmp = iu.getSourceBitmap()
                    lastBorrowListBitmap = bmp
                    val selectedPills = LabelBorrowSelected.findAll(iu, sourceBitmap = bmp)
                    val rich = readBorrowPoolRichRows(bmp, 0, false)
                    for (r in rich) {
                        val marked = selectedPills.any { p -> p.y >= r.centerY - BORROW_DUPLICATE_PILL_MAX_OFFSET && p.y <= r.centerY - BORROW_DUPLICATE_PILL_MIN_OFFSET }
                        if (marked) {
                            val obs = r.observation
                            if (selectedRows.none { it.character == obs.character && it.outfit == obs.outfit }) {
                                selectedRows.add(obs.toLocatable())
                                MessageLog.i(TAG, "[BORROW-SELECT] Selected marker on row \"${obs.character ?: "-"} [${obs.outfit ?: "-"}]\" lb=${obs.limitBreakIndex ?: "-"} owner=${obs.ownerAlias ?: "-"}.")
                            }
                        }
                    }
                    val readable = rich.filter { it.observation.blockedTag == null }.map { 0.0 to nameKeyOf(it.observation) }
                    BorrowScan(readable, duplicateTexts = rich.filter { it.observation.blockedTag != null }.map { nameKeyOf(it.observation) })
                },
                advancePage = { attempt -> lastBorrowListBitmap?.let { swipeBorrowList(it, attempt) } },
                recoverService = { recoverGestureDispatch() },
                recoverHost = {
                    recoverBorrowScrollWithHost().also { report ->
                        MessageLog.i(
                            TAG,
                            "[BORROW-SELECT] Host recovery rung completed after Accessibility exhaustion: " +
                                "${report.execution.status}/${report.movement}/${report.detailCode}.",
                        )
                    }
                },
                abort = { !BotService.isRunning || StartModule.queueStopRequested },
                log = { MessageLog.i(TAG, "[BORROW-SELECT] $it") },
            )
        walker.walk { _, _ -> selectedRows.isNotEmpty() }
        return selectedRows
    }

    private fun readSelectedSlotVerification(intent: SmartBorrowIntent): SelectedSlotVerification =
        SmartBorrowSelectionVerifier.verify(intent, readSelectedSlotRows())

    /**
     * Runs the full Smart Borrow SELECT-verify-rollback rehearsal (DeckLab Smart Borrow 2.0, Stage B
     * then Stage C). Push the offline borrow intent to outcomes/smart_borrow_intent.json, park the game
     * on the career-start Support Formation with the Friends slot EMPTY, then start the bot: it locates
     * the intent's row, taps exactly it, verifies the committed friend slot is that card via the
     * reopened picker's "Selected" marker, Removes it, and confirms the slot is empty again. Stage C
     * repeats the whole cycle once from the restored empty state. It NEVER presses Start Career and
     * spends nothing. Tagged [BORROW-SELECT].
     */
    internal fun rehearseSmartBorrowSelectAndRollback(injectedUtils: CustomImageUtils): SmartBorrowSelectRehearsalResult {
        borrowPostSelectionAuthority = BorrowPostSelectionAuthority.REHEARSAL
        imageUtils = injectedUtils
        MessageLog.i(TAG, "[BORROW-SELECT] ===== Smart Borrow select-verify-rollback rehearsal (taps one row, removes it, never presses Start Career) =====")

        val stageB = runSmartBorrowSelectCycle(1)
        if (!stageB.passed) {
            MessageLog.e(TAG, "[BORROW-SELECT] Stage B did not pass (status=${stageB.status}); Stage C is skipped. ===== end =====")
            return SmartBorrowSelectRehearsalResult(stageB, finalSlotEmpty = onEmptySupportFormation())
        }
        MessageLog.i(TAG, "[BORROW-SELECT] Stage B PASSED. Repeating once from the restored empty state (Stage C)...")
        val stageC = runSmartBorrowSelectCycle(2)

        val bRow = stageB.locateMatch?.row
        val cRow = stageC.locateMatch?.row
        val sameIdentity = bRow != null && cRow != null && bRow.character == cRow.character && bRow.outfit == cRow.outfit && bRow.limitBreakIndex == cRow.limitBreakIndex
        val repeatable =
            stageC.passed &&
                sameIdentity &&
                stageB.verification?.verdict == SelectedSlotVerdict.VERIFIED &&
                stageC.verification?.verdict == SelectedSlotVerdict.VERIFIED
        val finalSlotEmpty = onEmptySupportFormation()
        MessageLog.i(
            TAG,
            "[BORROW-SELECT] Stage C status=${stageC.status} sameLocatedIdentity=$sameIdentity repeatable=$repeatable finalSlotEmpty=$finalSlotEmpty ===== end =====",
        )
        return SmartBorrowSelectRehearsalResult(stageB, stageC, repeatable = repeatable, finalSlotEmpty = finalSlotEmpty)
    }

    /**
     * One Smart Borrow select-verify-rollback cycle: locate (read-only, reused from Stage A) -> assert a
     * single unambiguous identity -> tap exactly that row -> confirm the slot filled -> verify the
     * committed slot's identity via the reopened picker's Selected marker -> Remove -> confirm empty.
     * Every non-pass status fails closed; the cycle never presses Start Career and spends nothing.
     */
    private fun runSmartBorrowSelectCycle(iteration: Int): SmartBorrowSelectResult {
        val startedAt = System.currentTimeMillis()
        MessageLog.i(TAG, "[BORROW-SELECT] --- cycle $iteration: locate -> assert -> tap -> verify -> remove -> verify empty ---")

        // Stage A locate (read-only): opens/reads/closes the picker, proves the intent resolves to
        // exactly one borrowable row, and leaves the slot empty. Reused verbatim so the pre-tap proof is
        // the one Stage A already live-passed; it also seeds the active-trainee exclusion this cycle uses.
        val locate = locateSmartBorrowIntentReadOnly(iu)
        val intent = locate.intent
        fun finish(result: SmartBorrowSelectResult): SmartBorrowSelectResult {
            persistSmartBorrowSelect(startedAt, result)
            MessageLog.i(TAG, "[BORROW-SELECT] cycle $iteration status=${result.status}${result.failureReason?.let { " reason=$it" } ?: ""} runtime=${(System.currentTimeMillis() - startedAt) / 1000}s")
            return result
        }

        val locateStatus =
            when (locate.status) {
                SmartBorrowLocateResult.Status.LOCATED -> null
                SmartBorrowLocateResult.Status.INTENT_MISSING -> SmartBorrowSelectResult.Status.INTENT_MISSING
                SmartBorrowLocateResult.Status.NOT_ON_SUPPORT_FORMATION -> SmartBorrowSelectResult.Status.NOT_ON_SUPPORT_FORMATION
                SmartBorrowLocateResult.Status.FRIEND_SLOT_NOT_EMPTY -> SmartBorrowSelectResult.Status.FRIEND_SLOT_NOT_EMPTY
                SmartBorrowLocateResult.Status.PICKER_OPEN_FAILED -> SmartBorrowSelectResult.Status.PICKER_OPEN_FAILED
                SmartBorrowLocateResult.Status.CARD_NOT_FOUND -> SmartBorrowSelectResult.Status.CARD_NOT_FOUND
                SmartBorrowLocateResult.Status.LB_MISMATCH -> SmartBorrowSelectResult.Status.LB_MISMATCH
                SmartBorrowLocateResult.Status.AMBIGUOUS -> SmartBorrowSelectResult.Status.AMBIGUOUS
            }
        if (locateStatus != null) {
            return finish(SmartBorrowSelectResult(locateStatus, iteration = iteration, intent = intent, rowsObserved = locate.rowsObserved, locateMatch = locate.match, failureReason = "locate did not resolve: ${locate.status}"))
        }
        val match = locate.match!!
        // A name-band tap cannot single out one of several distinct copies of the same card, so more
        // than one identity candidate is fail-closed (no tap) even though the locate resolved one.
        if (match.identityCandidates.size != 1) {
            return finish(
                SmartBorrowSelectResult(
                    SmartBorrowSelectResult.Status.SELECT_AMBIGUOUS_IDENTITY,
                    iteration = iteration,
                    intent = intent,
                    rowsObserved = locate.rowsObserved,
                    locateMatch = match,
                    failureReason = "${match.identityCandidates.size} distinct identity candidates; a name-band tap cannot single out the exact copy",
                ),
            )
        }
        val located = match.row!!
        MessageLog.i(
            TAG,
            "[BORROW-SELECT] cycle $iteration LOCATED \"${located.character ?: "-"} [${located.outfit ?: "-"}]\" lb=${located.limitBreakIndex ?: "-"} - single identity candidate, safe to tap.",
        )

        // Pre-borrow integrity anchors: the deck showing (owned-slot proxy) and TP.
        val startBitmap = iu.getSourceBitmap()
        val deckAtStart = readDeckNumber(startBitmap)
        val tpRawStart = readTpBandRaw(startBitmap)
        if (productionPostSelectionValidationActive) {
            borrowPostSelectionTpRawAtStart = tpRawStart
        }
        val tpStart = parseTpCurrent(tpRawStart)

        // Reopen the picker over the empty slot and tap EXACTLY the located row via the proven production
        // selection primitive: it re-scans from the top and returns the row's LIVE center on the frame it
        // read, so a stale coordinate is never tapped (Part 4 revalidation).
        if (!reopenBorrowPicker(replaceMode = false)) {
            return finish(SmartBorrowSelectResult(SmartBorrowSelectResult.Status.PICKER_OPEN_FAILED, iteration = iteration, intent = intent, rowsObserved = locate.rowsObserved, locateMatch = match, failureReason = "picker did not reopen for selection"))
        }
        waitSafe(2.0)
        val selection = selectFromBorrowList(borrowWalker()) { text -> intentTextMatch(intent!!, text) }
        val row = selection.row
        if (row == null) {
            ButtonClose.click(iu)
            waitSafe(1.5)
            return finish(SmartBorrowSelectResult(SmartBorrowSelectResult.Status.SELECT_TAP_FAILED, iteration = iteration, intent = intent, rowsObserved = locate.rowsObserved, locateMatch = match, deckNumberAtStart = deckAtStart, tpRawAtStart = tpRawStart, failureReason = "located card not found in the selection re-scan"))
        }
        MessageLog.i(TAG, "[BORROW-SELECT] cycle $iteration tapping the located row \"${borrowLogText(row.second)}\" at (540, ${row.first.toInt()}).")
        CoordinateTap.tap(gestureUtils, 540.0, row.first, "borrow_select_row")
        waitSafe(2.0)

        // Confirm the tap committed: back on the Support Formation with a FILLED slot.
        val afterTap = iu.getSourceBitmap()
        val onFormationAfterTap = LabelSupportFormation.check(iu, sourceBitmap = afterTap)
        val slotFilled = onFormationAfterTap && !IconFriendSlotEmpty.check(iu, sourceBitmap = afterTap)
        if (!slotFilled) {
            if (!onFormationAfterTap) {
                ButtonClose.click(iu)
                waitSafe(1.5)
            }
            return finish(SmartBorrowSelectResult(SmartBorrowSelectResult.Status.SLOT_NOT_FILLED, iteration = iteration, intent = intent, rowsObserved = locate.rowsObserved, locateMatch = match, tapped = true, deckNumberAtStart = deckAtStart, tpRawAtStart = tpRawStart, returnedToSupportFormation = onFormationAfterTap, failureReason = "friend slot not filled after the tap"))
        }
        MessageLog.i(TAG, "[BORROW-SELECT] cycle $iteration slot filled after the tap. Reopening the picker to verify the committed slot's identity...")

        // Part 5 verify: reopen over the filled slot and read the "Selected" marker. Close it afterwards
        // (Close keeps the borrow committed), so the rollback reopens to a fresh top with the Remove
        // header in view regardless of how far the verify walk scrolled.
        if (!reopenBorrowPicker(replaceMode = true)) {
            return finish(SmartBorrowSelectResult(SmartBorrowSelectResult.Status.REMOVE_CONTROL_ABSENT, iteration = iteration, intent = intent, rowsObserved = locate.rowsObserved, locateMatch = match, tapped = true, slotFilledAfterTap = true, deckNumberAtStart = deckAtStart, tpRawAtStart = tpRawStart, returnedToSupportFormation = true, failureReason = "picker did not reopen to verify; slot left FILLED (rollback blocked)"))
        }
        waitSafe(2.0)
        val verification = readSelectedSlotVerification(intent!!)
        MessageLog.i(TAG, "[BORROW-SELECT] cycle $iteration selection verdict=${verification.verdict} reason=\"${verification.reason}\"")
        ButtonClose.click(iu)
        waitSafe(1.5)

        // Part 6 rollback: reopen over the filled slot and tap the active Remove header.
        if (!reopenBorrowPicker(replaceMode = true)) {
            return finish(SmartBorrowSelectResult(SmartBorrowSelectResult.Status.REMOVE_CONTROL_ABSENT, iteration = iteration, intent = intent, rowsObserved = locate.rowsObserved, locateMatch = match, tapped = true, slotFilledAfterTap = true, verification = verification, deckNumberAtStart = deckAtStart, tpRawAtStart = tpRawStart, returnedToSupportFormation = true, failureReason = "picker did not reopen to remove; slot left FILLED (rollback blocked)"))
        }
        waitSafe(2.0)
        val (removeLoc, _) = ButtonBorrowCardRemove.find(iu)
        if (removeLoc == null) {
            MessageLog.e(TAG, "[BORROW-SELECT] cycle $iteration no active Remove control on the reopened picker; the slot stays FILLED. Close and clear it by hand. BLOCKED.")
            ButtonClose.click(iu)
            waitSafe(1.5)
            return finish(SmartBorrowSelectResult(SmartBorrowSelectResult.Status.REMOVE_CONTROL_ABSENT, iteration = iteration, intent = intent, rowsObserved = locate.rowsObserved, locateMatch = match, tapped = true, slotFilledAfterTap = true, verification = verification, removeControlFound = false, deckNumberAtStart = deckAtStart, tpRawAtStart = tpRawStart, returnedToSupportFormation = true, failureReason = "no active Remove control; slot left FILLED (rollback blocked)"))
        }
        MessageLog.i(TAG, "[BORROW-SELECT] cycle $iteration tapping Remove at (${removeLoc.x.toInt()}, ${removeLoc.y.toInt()}) to roll back the selection...")
        ButtonBorrowCardRemove.click(iu)
        waitSafe(2.0)
        val afterRemove = iu.getSourceBitmap()
        if (!LabelSupportFormation.check(iu, sourceBitmap = afterRemove)) {
            ButtonClose.click(iu)
            waitSafe(1.5)
        }

        val doneBitmap = iu.getSourceBitmap()
        val onFormation = LabelSupportFormation.check(iu, sourceBitmap = doneBitmap)
        val slotEmpty = onFormation && IconFriendSlotEmpty.check(iu, sourceBitmap = doneBitmap)
        val deckAtEnd = readDeckNumber(doneBitmap)
        val tpRawEnd = readTpBandRaw(doneBitmap)
        val tpEnd = parseTpCurrent(tpRawEnd)
        val tpUnchanged = tpStart != null && tpEnd != null && tpStart == tpEnd
        val deckUnchanged = deckAtStart != null && deckAtEnd != null && deckAtStart == deckAtEnd
        if (!deckUnchanged) {
            MessageLog.w(TAG, "[BORROW-SELECT] cycle $iteration owned-deck proxy changed or unreadable (deck $deckAtStart -> $deckAtEnd); the borrow flow never edits the owned five, so this is a read artefact, not a mutation.")
        }
        if (!tpUnchanged) {
            MessageLog.w(TAG, "[BORROW-SELECT] cycle $iteration TP counter read unavailable or differed (tp '$tpRawStart' -> '$tpRawEnd'); borrow/remove spends no TP by construction (no spend control is ever invoked).")
        }

        // Rollback correctness comes first (a filled slot left behind is the worst outcome), then the
        // selection verdict; both must hold for a pass.
        val status =
            when {
                !slotEmpty -> SmartBorrowSelectResult.Status.ROLLBACK_FAILED
                verification.verdict != SelectedSlotVerdict.VERIFIED -> SmartBorrowSelectResult.Status.SELECTION_VERIFY_FAILED
                else -> SmartBorrowSelectResult.Status.REHEARSAL_PASSED
            }
        val failureReason =
            when (status) {
                SmartBorrowSelectResult.Status.ROLLBACK_FAILED -> "friend slot not empty after Remove"
                SmartBorrowSelectResult.Status.SELECTION_VERIFY_FAILED -> "selection identity did not verify: ${verification.reason}"
                else -> null
            }
        return finish(
            SmartBorrowSelectResult(
                status,
                iteration = iteration,
                intent = intent,
                rowsObserved = locate.rowsObserved,
                locateMatch = match,
                tapped = true,
                slotFilledAfterTap = true,
                verification = verification,
                removeControlFound = true,
                slotEmptyAfterRollback = slotEmpty,
                deckNumberAtStart = deckAtStart,
                deckNumberAtEnd = deckAtEnd,
                tpRawAtStart = tpRawStart,
                tpRawAtEnd = tpRawEnd,
                tpUnchanged = tpUnchanged,
                returnedToSupportFormation = onFormation,
                failureReason = failureReason,
            ),
        )
    }

    /** Appends one Stage B/C select-verify-rollback cycle record to the local corpus. Best-effort; a
     * persist failure never disturbs the diagnostic. Carries no raw owner name. */
    private fun persistSmartBorrowSelect(startedAt: Long, r: SmartBorrowSelectResult) {
        val located = r.locateMatch?.row
        val sel = r.verification?.selectedRow
        val record =
            JSONObject().apply {
                put("record", "smart_borrow_select")
                put("started_at", startedAt)
                put("completed_at", System.currentTimeMillis())
                put("app_version", BuildConfig.VERSION_NAME)
                put("iteration", r.iteration)
                put("status", r.status.name)
                put("intent_digest", r.intent?.recommendationEvidenceDigest ?: JSONObject.NULL)
                put("support_card_id", r.intent?.supportCardId ?: JSONObject.NULL)
                put("canonical_character", r.intent?.canonicalCharacter ?: JSONObject.NULL)
                put("canonical_title", r.intent?.canonicalTitle ?: JSONObject.NULL)
                put("expected_limit_break", r.intent?.expectedLimitBreak ?: JSONObject.NULL)
                put("rows_observed", r.rowsObserved)
                put("located_character", located?.character ?: JSONObject.NULL)
                put("located_outfit", located?.outfit ?: JSONObject.NULL)
                put("located_limit_break", located?.limitBreakIndex ?: JSONObject.NULL)
                put("tapped", r.tapped)
                put("slot_filled_after_tap", r.slotFilledAfterTap)
                put("verify_verdict", r.verification?.verdict?.name ?: JSONObject.NULL)
                put("verify_reason", r.verification?.reason ?: JSONObject.NULL)
                put("selected_character", sel?.character ?: JSONObject.NULL)
                put("selected_outfit", sel?.outfit ?: JSONObject.NULL)
                put("selected_limit_break", sel?.limitBreakIndex ?: JSONObject.NULL)
                put("remove_control_found", r.removeControlFound)
                put("slot_empty_after_rollback", r.slotEmptyAfterRollback)
                put("deck_number_at_start", r.deckNumberAtStart ?: JSONObject.NULL)
                put("deck_number_at_end", r.deckNumberAtEnd ?: JSONObject.NULL)
                put("tp_raw_at_start", r.tpRawAtStart ?: JSONObject.NULL)
                put("tp_raw_at_end", r.tpRawAtEnd ?: JSONObject.NULL)
                put("tp_unchanged", r.tpUnchanged)
                put("returned_to_support_formation", r.returnedToSupportFormation)
                put("started_career", false)
                r.failureReason?.let { put("failure_reason", it) }
            }
        OutcomeCorpus.append(context, record, OutcomeCorpus.SMART_BORROW_SELECT_PATH)
    }

    /** The launch-gate dry-run's own debug key, so the launch gate can tell "the diagnostic that legitimately
     * armed this run" apart from any OTHER diagnostic, which would contend with a real launch. */
    private val dryRunLaunchGateDebugKey = "debugMode_startBuildAwareLaunchGateTest"

    /** Outcome of the identity-and-limit-break-aware borrow selection with immediate pre-tap
     * revalidation. [rebound] is true when the confirming read had to re-bind to a different (equivalent)
     * owner because the walk's chosen owner was no longer at that position. */
    private data class RevalidatedBorrowSelection(
        val tapped: Boolean,
        val status: Status,
        val acceptedRow: BorrowRowObservation? = null,
        val rebound: Boolean = false,
    ) {
        enum class Status { TAPPED, LOCATED_VALIDATED_TAP_SUPPRESSED, CARD_NOT_FOUND, ROW_REVALIDATION_FAILED }
    }

    /**
     * Selects the intent's borrow by FULL identity (character + title + LIMIT BREAK) with an immediate
     * pre-tap revalidation, instead of the old character+title-only text match that could tap a
     * wrong-limit-break copy of the same card. It walks the picker with the rich reader (which reads the
     * limit-break pip), and on the first row whose identity AND limit break match the intent it hands off
     * to [revalidateAndTapBorrow], which re-reads the current screen and taps a FRESH coordinate. Never
     * taps a stale coordinate or a wrong-limit-break row.
     */
    private fun selectBorrowByIdentityRevalidated(intent: SmartBorrowIntent): RevalidatedBorrowSelection {
        var latestRich: List<RichBorrowReadRow> = emptyList()
        var outcome: RevalidatedBorrowSelection? = null
        val walker =
            BorrowListWalker(
                maxPageGestures = MAX_BORROW_SCAN_PAGES,
                maxSwallowedRetries = MAX_BORROW_SWALLOWED_SWIPE_RETRIES,
                readScreen = {
                    val bmp = iu.getSourceBitmap()
                    lastBorrowListBitmap = bmp
                    latestRich = readBorrowPoolRichRows(bmp, 0, false)
                    val readable = latestRich.filter { it.observation.blockedTag == null }.map { it.centerY to nameKeyOf(it.observation) }
                    BorrowScan(readable, duplicateTexts = latestRich.filter { it.observation.blockedTag != null }.map { nameKeyOf(it.observation) })
                },
                advancePage = { attempt -> lastBorrowListBitmap?.let { swipeBorrowList(it, attempt) } },
                recoverService = { recoverGestureDispatch() },
                recoverHost = {
                    recoverBorrowScrollWithHost().also { report ->
                        MessageLog.i(
                            TAG,
                            "[LAUNCH-GATE] Host recovery rung completed after Accessibility exhaustion: " +
                                "${report.execution.status}/${report.movement}/${report.detailCode}.",
                        )
                    }
                },
                abort = { !BotService.isRunning || StartModule.queueStopRequested },
                log = { MessageLog.i(TAG, "[LAUNCH-GATE] $it") },
            )
        walker.walk { _, _ ->
            val candidate =
                latestRich.firstOrNull { r ->
                    r.observation.blockedTag == null &&
                        rowMatchesIntentIdentity(intent, r.observation.character, r.observation.outfit, r.observation.limitBreakIndex)
                }
            if (candidate == null) return@walk false
            outcome = revalidateAndTapBorrow(intent, candidate.observation)
            true
        }
        return outcome ?: RevalidatedBorrowSelection(false, RevalidatedBorrowSelection.Status.CARD_NOT_FOUND)
    }

    /**
     * Immediate pre-tap revalidation: re-reads the CURRENT picker screen, re-locates the
     * intended row by identity + limit break (preferring the same owner, else a deterministic current
     * equivalent -- owner has no gameplay effect, so an equivalent is a safe re-bind), recomputes a fresh
     * tap coordinate, and taps THAT. Fails ROW_REVALIDATION_FAILED without tapping if the row is no longer
     * present at its expected identity/limit break, so a coordinate captured before a scroll or a layout
     * shift is never tapped and a wrong-limit-break row never selected.
     */
    private fun revalidateAndTapBorrow(intent: SmartBorrowIntent, target: BorrowRowObservation): RevalidatedBorrowSelection {
        waitSafe(0.6) // let any inertial scroll settle before the confirming read
        val fresh = readBorrowPoolRichRows(iu.getSourceBitmap(), 0, false)
        val stillHere =
            fresh.filter { r ->
                r.observation.blockedTag == null &&
                    rowMatchesIntentIdentity(intent, r.observation.character, r.observation.outfit, r.observation.limitBreakIndex)
            }
        val chosen = stillHere.firstOrNull { it.observation.ownerAlias == target.ownerAlias } ?: stillHere.minByOrNull { it.centerY }
        if (chosen == null) {
            MessageLog.e(TAG, "[LAUNCH-GATE] pre-tap revalidation FAILED: the intended row is no longer present at its identity/limit break on the current screen. NOT tapping (ROW_REVALIDATION_FAILED).")
            return RevalidatedBorrowSelection(false, RevalidatedBorrowSelection.Status.ROW_REVALIDATION_FAILED, target)
        }
        val rebound = chosen.observation.ownerAlias != target.ownerAlias
        MessageLog.i(
            TAG,
            "[LAUNCH-GATE] pre-tap revalidation OK (${if (rebound) "EQUIVALENT_SOURCE_REBOUND" else "EXACT_SOURCE_REVALIDATED"}): " +
                "\"${chosen.observation.character ?: "-"} [${chosen.observation.outfit ?: "-"}]\" lb=${chosen.observation.limitBreakIndex ?: "-"} owner=${chosen.observation.ownerAlias ?: "-"}. " +
                "Fresh coordinate (540, ${chosen.centerY.toInt()}) accepted for the production pre-tap boundary.",
        )
        val identity = "${chosen.observation.character ?: "-"} [${chosen.observation.outfit ?: "-"}] lb=${chosen.observation.limitBreakIndex ?: "-"}"
        val tap = tapAcceptedBorrowRow(chosen.centerY, identity, "a3r2_launch_borrow_select")
        return if (tap.suppressed) {
            RevalidatedBorrowSelection(false, RevalidatedBorrowSelection.Status.LOCATED_VALIDATED_TAP_SUPPRESSED, chosen.observation, rebound)
        } else {
            RevalidatedBorrowSelection(true, RevalidatedBorrowSelection.Status.TAPPED, chosen.observation, rebound)
        }
    }

    /**
     * Production build-aware launch transaction, driven to the final pre-Start-Career gate.
     *
     * This is the ONE path that both the launch-gate dry-run diagnostic and the production build-aware
     * launch invoke; it is not a parallel rehearsal. It composes the already-live-proven Smart Borrow
     * primitives -- the fresh read-only locate ([locateSmartBorrowIntentReadOnly]), the exact-row selection
     * tap ([selectFromBorrowList] + [intentTextMatch]), and the reopened-picker Selected-marker verification
     * ([readSelectedSlotVerification]) -- adds the freshness and build-aware provenance gates, reduces
     * every observed fact to [LaunchPreconditions], and asks [BuildAwareLaunchGate.evaluate] for the
     * terminal state. It NEVER presses Start Career: reaching [LaunchTransactionState.READY_TO_START_CAREER]
     * leaves the borrow committed for the caller to either roll back (the dry-run) or launch (the production
     * build-aware launch, gated on [BuildAwareLaunchGate.canStartCareer]). Fails closed with no legacy fallback: a missing or
     * non-BUILD_AWARE intent is [LaunchTransactionState.BORROW_NOT_AVAILABLE], a card gone/ambiguous in the
     * fresh pool is [LaunchTransactionState.BORROW_POOL_STALE].
     */
    internal fun prepareBuildAwareLaunchToReady(upstreamGatesHeld: Boolean = true): BuildAwareLaunchResult {
        // Fresh live re-locate (Part 4 freshness): opens/reads/closes the picker on THIS transaction and
        // resolves the pushed intent against the CURRENT pool, leaving the slot empty. A stale intent whose
        // card is gone/changed/ambiguous cannot resolve here, so nothing is selected against an old pool.
        val locate = locateSmartBorrowIntentReadOnly(iu)
        val intent = locate.intent
        val rows = locate.rowsObserved
        val match = locate.match

        // Screen/precondition failures the locate surfaces before any card resolution: cannot even attempt.
        when (locate.status) {
            SmartBorrowLocateResult.Status.NOT_ON_SUPPORT_FORMATION ->
                return BuildAwareLaunchResult(LaunchTransactionState.LAUNCH_BLOCKED, LaunchPreconditions(), LaunchTransactionState.PREPARING, intent, match, rows, reason = "not on Support Formation")
            SmartBorrowLocateResult.Status.FRIEND_SLOT_NOT_EMPTY ->
                return BuildAwareLaunchResult(LaunchTransactionState.LAUNCH_BLOCKED, LaunchPreconditions(), LaunchTransactionState.PREPARING, intent, match, rows, reason = "friend slot not empty at start")
            SmartBorrowLocateResult.Status.PICKER_OPEN_FAILED ->
                return BuildAwareLaunchResult(LaunchTransactionState.LAUNCH_BLOCKED, LaunchPreconditions(), LaunchTransactionState.PREPARING, intent, match, rows, reason = "borrow picker did not open")
            else -> {}
        }

        val intentPresent = intent != null && locate.status != SmartBorrowLocateResult.Status.INTENT_MISSING
        val intentBuildAware = intent?.recommendationSource == IntentRecommendationSource.BUILD_AWARE
        // Selection authority (the pre-tap revalidation, widened by the locate-scan-ceiling selection-evidence
        // shortcut): the locator resolves an equivalence class --
        // the same canonical card at the same limit break, offered by one or more interchangeable owners
        // -- to a single LOCATED pick. LOCATED alone does NOT authorise a tap: either the picker traversal
        // must have fully completed, or the scan must carry sufficient selection evidence despite running
        // out of budget first (a KNOWN expected limit break on a healthy, non-stalled scan -- an unseen
        // remainder can only ever be filtered OUT by a known limit break, never turn this LOCATED into
        // AMBIGUOUS). A stalled traversal's row coordinates and limit-break reads are never trustworthy
        // regardless of pool depth seen (a live proof once tapped a wrong-LB row off a stall), so a
        // stalled LOCATED blocks as BORROW_LOCATOR_STALLED before any tap. A non-equivalent match, a true
        // miss, or an incomplete-and-insufficient traversal all fail this gate.
        val tapAuthorised = canSelectLocatedBorrow(locate.status, locate.traversalComplete, locate.selectionEvidenceComplete)

        // Fail closed before touching a row: no intent / not build-aware, or the card is not uniquely on
        // offer in the fresh pool. No selection, no rollback owed.
        if (!intentPresent || !intentBuildAware) {
            val why = if (!intentPresent) "no usable intent" else "intent recommendation_source is ${intent?.recommendationSource} (build-aware launch requires BUILD_AWARE; no legacy fallback)"
            val pre = LaunchPreconditions(intentPresent = intentPresent, intentBuildAware = intentBuildAware)
            MessageLog.e(TAG, "[LAUNCH-GATE] $why -> BORROW_NOT_AVAILABLE (blocked).")
            return BuildAwareLaunchResult(BuildAwareLaunchGate.evaluate(pre), pre, BuildAwareLaunchGate.furthestStageReached(pre), intent, match, rows, reason = why)
        }
        if (!tapAuthorised) {
            // Truthful block reason (Part 4/6). A stalled traversal is a LOCATOR stall whether or not the
            // card was seen -- the picker state is untrustworthy, so no positional tap is authorised, even
            // for a LOCATED card. A genuinely-absent card in a FULLY-traversed pool is stale; conflicting
            // limit breaks are a non-equivalent ambiguity. All block; none ever falls back or launches.
            val pre = LaunchPreconditions(intentPresent = true, intentBuildAware = true, freshLocateUnique = false)
            val (state, why) =
                when {
                    !locate.traversalComplete ->
                        // Two distinct reasons reach here and must not be conflated in the log: a true
                        // stall (the picker genuinely stopped responding) versus a healthy scan whose
                        // bounded locate budget simply ran out before the natural end. Both block
                        // identically -- neither may authorise a tap -- but only the first is an actual
                        // scroll stall.
                        LaunchTransactionState.BORROW_LOCATOR_STALLED to
                            (if (locate.status == SmartBorrowLocateResult.Status.LOCATED) {
                                if (locate.traversalStalled) {
                                    "intent card was located but the borrow list stalled before a full traversal; a positional tap on an unstable picker is NOT authorised"
                                } else {
                                    "intent card was located with an unknown expected limit break but the healthy locate scan budget was exhausted before a full traversal; an unseen later row could still conflict, so no positional tap is authorised"
                                }
                            } else {
                                if (locate.traversalStalled) {
                                    "intent card not found and the borrow list stalled before a full traversal; cannot prove it absent (locate ${locate.status})"
                                } else {
                                    "intent card not found and the healthy locate scan budget was exhausted before a full traversal; cannot prove it absent (locate ${locate.status})"
                                }
                            })
                    locate.status == SmartBorrowLocateResult.Status.AMBIGUOUS ->
                        LaunchTransactionState.BORROW_POOL_STALE to "intent card offered at conflicting limit breaks in the fresh pool (not one equivalence class): ${match?.reason ?: "ambiguous"}"
                    else ->
                        LaunchTransactionState.BORROW_POOL_STALE to "intent card absent from the fully-traversed fresh pool (locate ${locate.status})"
                }
            MessageLog.e(TAG, "[LAUNCH-GATE] $why -> $state (blocked).")
            return BuildAwareLaunchResult(state, pre, BuildAwareLaunchGate.furthestStageReached(pre), intent, match, rows, reason = why)
        }
        val located = match!!.row!!
        val sourceKind =
            when {
                match.disambiguatedByAlias -> "intent's own source among ${match.equivalenceClassSize} equivalents"
                match.equivalentSource -> "an equivalent source (${match.equivalenceClassSize} interchangeable offerings)"
                else -> "the single available source"
            }
        MessageLog.i(
            TAG,
            "[LAUNCH-GATE] fresh locate RESOLVED ($sourceKind): \"${located.character ?: "-"} [${located.outfit ?: "-"}]\" lb=${located.limitBreakIndex ?: "-"} (intent #${intent!!.supportCardId}, ${intent.recommendationSource}, digest ${intent.recommendationEvidenceDigest ?: "-"}). Beginning exact row revalidation...",
        )

        // Owned-deck integrity anchor + TP evidence, read before the selection touches anything.
        val startBitmap = iu.getSourceBitmap()
        val deckAtStart = readDeckNumber(startBitmap)
        val tpRawStart = readTpBandRaw(startBitmap)

        // Select the intended row by FULL identity (character + title + LIMIT BREAK) with an immediate
        // pre-tap revalidation: the selection reads each row's limit-break pip and, on a match,
        // re-reads the current screen and taps a FRESH coordinate. This never taps a stale coordinate or a
        // wrong-limit-break copy of the same card, the failure mode of the old text-only match. Reached only when the locator already
        // proved a completed, non-stalled traversal above.
        if (!reopenBorrowPicker(replaceMode = false)) {
            val pre = LaunchPreconditions(intentPresent = true, intentBuildAware = true, freshLocateUnique = true, borrowSelected = false)
            return BuildAwareLaunchResult(BuildAwareLaunchGate.evaluate(pre), pre, BuildAwareLaunchGate.furthestStageReached(pre), intent, match, rows, deckNumberAtStart = deckAtStart, tpRawAtStart = tpRawStart, reason = "picker did not reopen for selection")
        }
        waitSafe(2.0)
        val selection = selectBorrowByIdentityRevalidated(intent!!)
        if (selection.status == RevalidatedBorrowSelection.Status.LOCATED_VALIDATED_TAP_SUPPRESSED) {
            val pre = LaunchPreconditions(intentPresent = true, intentBuildAware = true, freshLocateUnique = true, borrowSelected = false)
            return BuildAwareLaunchResult(
                state = LaunchTransactionState.BORROW_TAP_SUPPRESSED,
                preconditions = pre,
                furthestStage = LaunchTransactionState.BORROW_TAP_SUPPRESSED,
                intent = intent,
                locateMatch = match,
                rowsObserved = rows,
                slotCommitted = false,
                deckNumberAtStart = deckAtStart,
                tpRawAtStart = tpRawStart,
                reason = "LOCATED_VALIDATED_TAP_SUPPRESSED: the intended row passed fresh exact or equivalent revalidation, then the armed validation boundary suppressed its tap",
            )
        }
        if (!selection.tapped) {
            ButtonClose.click(iu)
            waitSafe(1.5)
            val pre = LaunchPreconditions(intentPresent = true, intentBuildAware = true, freshLocateUnique = true, borrowSelected = false)
            val why =
                if (selection.status == RevalidatedBorrowSelection.Status.ROW_REVALIDATION_FAILED) {
                    "the intended row failed immediate pre-tap revalidation (gone or its limit break changed on the confirming read); no tap"
                } else {
                    "the intended card was not found by the identity-and-limit-break selection re-scan; no tap"
                }
            MessageLog.e(TAG, "[LAUNCH-GATE] $why -> BORROW_POOL_STALE (blocked).")
            return BuildAwareLaunchResult(LaunchTransactionState.BORROW_POOL_STALE, pre, BuildAwareLaunchGate.furthestStageReached(pre), intent, match, rows, deckNumberAtStart = deckAtStart, tpRawAtStart = tpRawStart, reason = why)
        }
        waitSafe(2.0)

        val afterTap = iu.getSourceBitmap()
        val onFormationAfterTap = LabelSupportFormation.check(iu, sourceBitmap = afterTap)
        val slotFilled = onFormationAfterTap && !IconFriendSlotEmpty.check(iu, sourceBitmap = afterTap)
        if (!slotFilled) {
            if (!onFormationAfterTap) {
                ButtonClose.click(iu)
                waitSafe(1.5)
            }
            val pre = LaunchPreconditions(intentPresent = true, intentBuildAware = true, freshLocateUnique = true, borrowSelected = false)
            return BuildAwareLaunchResult(BuildAwareLaunchGate.evaluate(pre), pre, BuildAwareLaunchGate.furthestStageReached(pre), intent, match, rows, slotCommitted = false, deckNumberAtStart = deckAtStart, tpRawAtStart = tpRawStart, reason = "friend slot not filled after the tap")
        }

        // A card is now committed: from here every return leaves slotCommitted=true so the caller rolls it
        // back before returning; the mutation stays reversible until Start Career (Part 14).
        MessageLog.i(TAG, "[LAUNCH-GATE] slot filled. Reopening the picker to verify the committed slot's identity...")
        val verification =
            if (reopenBorrowPicker(replaceMode = true)) {
                waitSafe(2.0)
                val v = readSelectedSlotVerification(intent)
                ButtonClose.click(iu)
                waitSafe(1.5)
                v
            } else {
                null
            }
        MessageLog.i(TAG, "[LAUNCH-GATE] selection verdict=${verification?.verdict ?: "UNREAD"} reason=\"${verification?.reason ?: "picker did not reopen to verify"}\"")

        val doneBitmap = iu.getSourceBitmap()
        val onFormation = LabelSupportFormation.check(iu, sourceBitmap = doneBitmap)
        val startPresent = ButtonStartCareer.check(iu, sourceBitmap = doneBitmap) ||
            ButtonStartCareerOffset.check(iu, sourceBitmap = doneBitmap) ||
            ButtonStartCareerRight.check(iu, sourceBitmap = doneBitmap)
        val deckAtEnd = readDeckNumber(doneBitmap)
        val tpRawEnd = readTpBandRaw(doneBitmap)
        val ownedDeckIntact = deckAtStart != null && deckAtEnd != null && deckAtStart == deckAtEnd
        // No OTHER diagnostic armed: the only debug key allowed to be set is this dry-run's own.
        val otherArmed = DebugTestGate.requested { SettingsHelper.getBooleanSetting("debug", it) }.filter { it != dryRunLaunchGateDebugKey }
        val noDebugConflict = otherArmed.isEmpty()

        val pre =
            LaunchPreconditions(
                intentPresent = true,
                intentBuildAware = true,
                freshLocateUnique = true,
                borrowSelected = true,
                borrowIdentityVerified = verification?.verdict == SelectedSlotVerdict.VERIFIED,
                ownedDeckIntact = ownedDeckIntact,
                // Whether the upstream launch identity gates (scenario / trainee / lineage) hold. The
                // dry-run defaults this true (the operator established a valid career-start). The production
                // caller passes the real status: handleSupportDeckScreen only reaches the
                // build-aware transaction after SingleRunTraineeGate and the required-deck gate pass.
                upstreamLaunchGatesHeld = upstreamGatesHeld,
                onSupportFormation = onFormation,
                startCareerPresent = startPresent,
                noDebugConflict = noDebugConflict,
            )
        val state = BuildAwareLaunchGate.evaluate(pre)
        MessageLog.i(
            TAG,
            "[LAUNCH-GATE] preconditions: verified=${pre.borrowIdentityVerified} deckIntact=$ownedDeckIntact (deck $deckAtStart->$deckAtEnd) onFormation=$onFormation startPresent=$startPresent noDebugConflict=$noDebugConflict -> state=$state",
        )
        return BuildAwareLaunchResult(
            state = state,
            preconditions = pre,
            furthestStage = BuildAwareLaunchGate.furthestStageReached(pre),
            intent = intent,
            locateMatch = match,
            rowsObserved = rows,
            verification = verification,
            slotCommitted = true,
            deckNumberAtStart = deckAtStart,
            deckNumberAtEnd = deckAtEnd,
            tpRawAtStart = tpRawStart,
            tpRawAtEnd = tpRawEnd,
            reason = if (state == LaunchTransactionState.READY_TO_START_CAREER) null else "precondition unmet (furthest ${BuildAwareLaunchGate.furthestStageReached(pre)})",
        )
    }

    /**
     * The launch-gate dry-run diagnostic. Push a BUILD_AWARE intent to
     * outcomes/smart_borrow_intent.json, park the game on the career-start Support Formation with the
     * Friends slot EMPTY and the required deck showing, then start the bot: it runs the PRODUCTION launch
     * transaction ([prepareBuildAwareLaunchToReady]) through the final gate, proves it reaches
     * READY_TO_START_CAREER, and then DELIBERATELY DOES NOT press Start Career -- it rolls the borrow back
     * via Remove and confirms the empty slot. This is the same production function the production
     * build-aware launch calls; the dry-run only suppresses the tap. Fails closed (no legacy fallback) and
     * never spends. Tagged [LAUNCH-GATE].
     */
    internal fun dryRunBuildAwareLaunchGate(injectedUtils: CustomImageUtils): BuildAwareLaunchResult {
        imageUtils = injectedUtils
        val startedAt = System.currentTimeMillis()
        MessageLog.i(TAG, "[LAUNCH-GATE] ===== build-aware launch-gate dry-run (reaches READY, NEVER presses Start Career) =====")

        val prepared = prepareBuildAwareLaunchToReady()
        if (prepared.ready) {
            MessageLog.i(TAG, "[LAUNCH-GATE] READY_TO_START_CAREER reached. This is the dry-run: the Start Career tap is deliberately SUPPRESSED. Rolling the borrow back...")
        } else {
            MessageLog.w(TAG, "[LAUNCH-GATE] state=${prepared.state} (${prepared.reason ?: "-"}); not ready. ${if (prepared.slotCommitted) "Rolling back the committed borrow..." else "Nothing committed."}")
        }

        // Rollback (Part 14): any committed borrow is reversed before returning, so the terminal state is
        // an empty Support Formation with no career started, whatever the gate verdict.
        var rolledBackToEmpty = onEmptySupportFormation()
        if (prepared.slotCommitted) {
            rolledBackToEmpty = rollbackCommittedBorrow()
        }

        val result = prepared.copy(rolledBackToEmpty = rolledBackToEmpty, startCareerTapped = false)
        persistBuildAwareLaunchGate(startedAt, result)
        MessageLog.i(
            TAG,
            "[LAUNCH-GATE] result: state=${result.state} furthest=${result.furthestStage} verified=${result.verification?.verdict ?: "-"} " +
                "slotCommitted=${result.slotCommitted} rolledBackToEmpty=$rolledBackToEmpty startCareerTapped=false " +
                "runtime=${(System.currentTimeMillis() - startedAt) / 1000}s ===== end =====",
        )
        return result
    }

    /** Reopens the picker over a filled slot and taps the active Remove header to reverse a committed
     * borrow, returning whether the Friends slot is empty again. Shared rollback for the launch gate. */
    private fun rollbackCommittedBorrow(): Boolean {
        if (!reopenBorrowPicker(replaceMode = true)) {
            MessageLog.e(TAG, "[LAUNCH-GATE] picker did not reopen to roll back; the slot stays FILLED. Clear it by hand.")
            return false
        }
        waitSafe(2.0)
        val (removeLoc, _) = ButtonBorrowCardRemove.find(iu)
        if (removeLoc == null) {
            MessageLog.e(TAG, "[LAUNCH-GATE] no active Remove control; the slot stays FILLED. Clear it by hand.")
            ButtonClose.click(iu)
            waitSafe(1.5)
            return false
        }
        ButtonBorrowCardRemove.click(iu)
        waitSafe(2.0)
        if (!LabelSupportFormation.check(iu, sourceBitmap = iu.getSourceBitmap())) {
            ButtonClose.click(iu)
            waitSafe(1.5)
        }
        return onEmptySupportFormation()
    }

    /** Appends one launch-gate dry-run record to the local corpus. Best-effort; carries no owner name.
     * `started_career` is always false: this diagnostic never taps Start Career. */
    private fun persistBuildAwareLaunchGate(startedAt: Long, r: BuildAwareLaunchResult) {
        val located = r.locateMatch?.row
        val sel = r.verification?.selectedRow
        val record =
            JSONObject().apply {
                put("record", "build_aware_launch_gate")
                put("started_at", startedAt)
                put("completed_at", System.currentTimeMillis())
                put("app_version", BuildConfig.VERSION_NAME)
                put("state", r.state.name)
                put("furthest_stage", r.furthestStage.name)
                put("intent_digest", r.intent?.recommendationEvidenceDigest ?: JSONObject.NULL)
                put("recommendation_source", r.intent?.recommendationSource?.name ?: JSONObject.NULL)
                put("support_card_id", r.intent?.supportCardId ?: JSONObject.NULL)
                put("canonical_character", r.intent?.canonicalCharacter ?: JSONObject.NULL)
                put("canonical_title", r.intent?.canonicalTitle ?: JSONObject.NULL)
                put("expected_limit_break", r.intent?.expectedLimitBreak ?: JSONObject.NULL)
                put("source_scan_id", r.intent?.sourceBorrowScanId ?: JSONObject.NULL)
                put("rows_observed", r.rowsObserved)
                put("located_character", located?.character ?: JSONObject.NULL)
                put("located_outfit", located?.outfit ?: JSONObject.NULL)
                put("located_limit_break", located?.limitBreakIndex ?: JSONObject.NULL)
                put("verify_verdict", r.verification?.verdict?.name ?: JSONObject.NULL)
                put("selected_character", sel?.character ?: JSONObject.NULL)
                put("selected_outfit", sel?.outfit ?: JSONObject.NULL)
                put("borrow_identity_verified", r.preconditions.borrowIdentityVerified)
                put("owned_deck_intact", r.preconditions.ownedDeckIntact)
                put("deck_number_at_start", r.deckNumberAtStart ?: JSONObject.NULL)
                put("deck_number_at_end", r.deckNumberAtEnd ?: JSONObject.NULL)
                put("tp_raw_at_start", r.tpRawAtStart ?: JSONObject.NULL)
                put("tp_raw_at_end", r.tpRawAtEnd ?: JSONObject.NULL)
                put("no_debug_conflict", r.preconditions.noDebugConflict)
                put("ready_to_start_career", r.ready)
                put("slot_committed", r.slotCommitted)
                put("rolled_back_to_empty", r.rolledBackToEmpty)
                put("started_career", false)
                r.reason?.let { put("reason", it) }
            }
        OutcomeCorpus.append(context, record, OutcomeCorpus.BUILD_AWARE_LAUNCH_GATE_PATH)
    }

    @Volatile
    private var supportCardTypeCatalog: Map<String, String>? = null

    private fun resolveBorrowCardSpecialty(cardName: String): String? {
        val catalog =
            supportCardTypeCatalog ?: run {
                val loaded =
                    try {
                        context.assets.open("support_card_types.json").bufferedReader().use { it.readText() }
                            .let { BorrowCardFilterHelper.parseCatalogJson(it) }
                    } catch (e: Exception) {
                        MessageLog.w(TAG, "[NAV] [BORROW] Could not load support_card_types.json: ${e.message}")
                        emptyMap()
                    }
                supportCardTypeCatalog = loaded
                loaded
            }
        return BorrowCardFilterHelper.resolveSpecialty(cardName, catalog)
    }

    private fun ensureBorrowSortDesc(): Boolean =
        BorrowCardFilterHelper.confirmDescending(
            readDirection = {
                iu.performOCROnRegion(
                    iu.getSourceBitmap(),
                    825,
                    1588,
                    185,
                    66,
                    useThreshold = false,
                    useGrayscale = true,
                    scale = 1.5,
                    ocrEngine = "mlkit",
                    debugName = "borrow_sort_dir",
                )
            },
            flip = {
                CoordinateTap.tap(
                    gestureUtils,
                    BorrowCardFilterHelper.BORROW_SORT_DIR_X,
                    BorrowCardFilterHelper.BORROW_SORT_DIR_Y,
                    "borrow_sort_desc",
                )
                waitSafe(1.0)
            },
        )

    private fun applyBorrowCardFilter(specialty: String): BorrowFilterResult {
        // A late dialog or a failed OK can still be open when the bounded retry starts.
        if (!isDisplaySettingsDialogOpen(iu.getSourceBitmap())) {
            if (ButtonBorrowCardRemove.find(iu).first == null) return BorrowFilterResult.DIALOG_FAILED
            CoordinateTap.tap(
                gestureUtils,
                BorrowCardFilterHelper.BORROW_SORT_PILL_X,
                BorrowCardFilterHelper.BORROW_SORT_PILL_Y,
                "borrow_open_display_settings",
            )
            waitSafe(1.2)
            if (!isDisplaySettingsDialogOpen(iu.getSourceBitmap())) {
                MessageLog.w(TAG, "[NAV] [BORROW] Display Settings dialog did not open from Borrow Card sort pill.")
                return BorrowFilterResult.DIALOG_FAILED
            }
        }
        CoordinateTap.tap(
            gestureUtils,
            BorrowCardFilterHelper.FILTER_TAB_X,
            BorrowCardFilterHelper.FILTER_TAB_Y,
            "borrow_filter_tab",
        )
        waitSafe(0.9)
        CoordinateTap.tap(
            gestureUtils,
            BorrowCardFilterHelper.FILTER_RESET_X,
            BorrowCardFilterHelper.FILTER_RESET_Y,
            "borrow_filter_reset",
        )
        waitSafe(0.7)

        val filterBmp = iu.getSourceBitmap()
        val ocrLines =
            iu.readAllTextBlocks(filterBmp, scale = 1.0, lineLevel = true).map { blk ->
                Triple(blk.left, (blk.top + blk.bottom) / 2, blk.text)
            }

        fun tickCheckbox(label: String, isRarity: Boolean): Pair<Int, Int>? {
            val pos = BorrowCardFilterHelper.resolveFilterCheckbox(ocrLines, label, isRarity, filterBmp.height) ?: return null
            val (bx, by) = pos
            if (!isBitmapGreenLit(iu.getSourceBitmap(), bx, by)) {
                CoordinateTap.tap(gestureUtils, bx.toDouble(), by.toDouble(), "borrow_filter_$label")
                waitSafe(0.55)
                if (!isBitmapGreenLit(iu.getSourceBitmap(), bx, by)) {
                    CoordinateTap.tap(gestureUtils, bx.toDouble(), by.toDouble(), "borrow_filter_${label}_retry")
                    waitSafe(0.55)
                }
            }
            return pos
        }

        val ssr = tickCheckbox("SSR", isRarity = true)
        val type = tickCheckbox(specialty, isRarity = false)
        val afterTicks = iu.getSourceBitmap()
        val verified = ssr != null && type != null && isBitmapGreenLit(afterTicks, ssr.first, ssr.second) && isBitmapGreenLit(afterTicks, type.first, type.second)
        if (!verified || !isBitmapGreenLit(afterTicks, 650, BorrowCardFilterHelper.FILTER_FOOTER_Y.toInt())) {
            CoordinateTap.tap(
                gestureUtils,
                BorrowCardFilterHelper.FILTER_CANCEL_X,
                BorrowCardFilterHelper.FILTER_FOOTER_Y,
                "borrow_filter_cancel",
            )
            waitSafe(1.0)
            if (!verified || isDisplaySettingsDialogOpen(iu.getSourceBitmap()) || ButtonBorrowCardRemove.find(iu).first == null) return BorrowFilterResult.DIALOG_FAILED
            return BorrowFilterResult.EMPTY_POOL
        }

        CoordinateTap.tap(
            gestureUtils,
            BorrowCardFilterHelper.FILTER_OK_X,
            BorrowCardFilterHelper.FILTER_FOOTER_Y,
            "borrow_filter_ok",
        )
        waitSafe(1.2)
        if (isDisplaySettingsDialogOpen(iu.getSourceBitmap()) || ButtonBorrowCardRemove.find(iu).first == null) return BorrowFilterResult.DIALOG_FAILED
        return BorrowFilterResult.APPLIED
    }

    private fun tryPinnedBorrowWithFilterAndRefresh(pinnedName: String): TransitionResult {
        val maxRefreshes = BorrowCardFilterHelper.PINNED_BORROW_MAX_REFRESHES
        return BorrowCardFilterHelper.searchPinned(
            specialty = resolveBorrowCardSpecialty(pinnedName),
            applyFilter = ::applyBorrowCardFilter,
            ensureDesc = ::ensureBorrowSortDesc,
            scan = { attempt -> scanPinnedBorrowPool(pinnedName, attempt) },
            refresh = {
                CoordinateTap.tap(
                    gestureUtils,
                    BorrowCardFilterHelper.BORROW_REFRESH_X,
                    BorrowCardFilterHelper.BORROW_REFRESH_Y,
                    "borrow_pool_refresh",
                )
                waitSafe(2.2)
            },
            stop = { problem ->
                TransitionResult.Failed(
                    reason = "Preferred Borrow '$pinnedName': $problem. Refusing a substitute.",
                    transition = "SUPPORT_DECK_SCREEN -> PRE_RUN_CONFIRMATION",
                    recommendedAction = "Check the card, SSR specialty and Desc sort, or refresh manually (automatic limit: $maxRefreshes).",
                    reasonKey = "BORROW_NEEDS_HAND",
                )
            },
        )
    }

    private fun scanPinnedBorrowPool(pinnedName: String, refreshAttempt: Int): TransitionResult? {
        var tapOutcome: SmartBorrowPickOutcome? = null
        val walk =
            borrowWalker().walk { screen, page ->
                if (screen.rows.isNotEmpty()) {
                    MessageLog.i(
                        TAG,
                        "[NAV] [BORROW] Pinned scan refresh=$refreshAttempt page=$page visible=${screen.rows.map { borrowLogText(it.second) }}",
                    )
                }
                for ((centerY, text) in screen.rows) {
                    if (BorrowCardFilterHelper.matchesPinnedRow(text, pinnedName) &&
                        borrowTapApproved(text, pinnedName, borrowExcludedCharacters, borrowLaunchTraineeTarget)
                    ) {
                        MessageLog.i(
                            TAG,
                            "[NAV] [BORROW] Matched pinned card \"$pinnedName\" on refresh=$refreshAttempt page=$page at (540, ${centerY.toInt()}) -> tapping.",
                        )
                        val tap = tapAcceptedBorrowRow(centerY, text, "borrow_pinned_filtered")
                        tapOutcome = if (tap.suppressed) SmartBorrowPickOutcome.TapSuppressed(tap) else SmartBorrowPickOutcome.Tapped
                        if (tap.tapped) lastBorrowPickEntry = pinnedName
                        return@walk true
                    }
                }
                false
            }

        when (val res = tapOutcome) {
            SmartBorrowPickOutcome.Tapped -> {
                waitSafe(2.0)
                return TransitionResult.Continue
            }
            is SmartBorrowPickOutcome.TapSuppressed -> return borrowTapValidationStopped(res.result)
            else -> {}
        }

        MessageLog.i(
            TAG,
            "[NAV] [BORROW] Pinned card \"$pinnedName\" not found in filtered pool (refresh=$refreshAttempt, screens=${walk.screensInspected}, end=${walk.end}).",
        )
        return null
    }

    /** The rotation switch this launch owes has not reached Trainee Select. Queue-managed launches only: a single run must not be failed by a stale pending flag an interrupted queue left behind. */
    private fun rotationSwitchOwed(): Boolean =
        singleRunTraineeTarget.isBlank() &&
            SettingsHelper.getBooleanSetting("runQueue", "enableTraineeRotation", false) &&
            SettingsHelper.getStringSetting("queueState", "rotationSwitchPending") == "true"

    /** Presses the game's Back toward Trainee Select when this launch still owes its trainee pick. False when it owes none, may not, or Back is not found. */
    private fun backToTraineeSelectIfOwed(screen: String): Boolean {
        val owed = rotationSwitchOwed() || SingleRunTraineeGate.mustFailClosed(singleRunTraineeTarget, singleRunTraineeSelectHandled)
        if (!backToTraineeSelect(owed, traineeSelectBacks) || !ButtonBack.click(iu)) return false
        traineeSelectBacks++
        MessageLog.i(TAG, "[NAV] On $screen before this launch picked its trainee. Pressed Back to pick her on Trainee Select.")
        waitSafe(2.0)
        return true
    }

    private fun handleLegacySelectScreen(): TransitionResult {
        // A Start on this screen, or a missed Trainee Select detection that tapped through the roster,
        // reaches Legacy Select before the trainee pick: go back and pick her there.
        if (backToTraineeSelectIfOwed("Legacy Select")) return TransitionResult.Continue

        // Rotation backstop: a trainee switch was required this launch but Trainee Select was not
        // handled, and Back did not reach it. Stop before the career starts rather than run the
        // wrong trainee.
        if (rotationSwitchOwed()) {
            return TransitionResult.Failed(
                reason = "Trainee rotation required a switch this launch but Trainee Select was not handled before Legacy Select — the wrong trainee may be selected.",
                transition = "LEGACY_SELECT_SCREEN -> SUPPORT_DECK_SCREEN",
                recommendedAction = "Verify the rotation Trainee Select OCR (header + name banner), or select the trainee manually and restart the queue.",
            )
        }

        // Single-run mirror of the same backstop: an applied-preset expectation was armed but the
        // roster was never handled (a missed Trainee Select detection tapped through it), so the
        // game's sticky preselection may be the wrong trainee. Stop before the career starts.
        if (SingleRunTraineeGate.mustFailClosed(singleRunTraineeTarget, singleRunTraineeSelectHandled)) {
            return TransitionResult.Failed(
                reason = "This launch expected trainee '$singleRunTraineeTarget' (applied preset) but Trainee Select was not handled before Legacy Select — the wrong trainee may be selected.",
                transition = "LEGACY_SELECT_SCREEN -> SUPPORT_DECK_SCREEN",
                recommendedAction = "Select the trainee manually in-game and start the bot from the deck screen, or re-apply the intended preset and start again.",
            )
        }

        if (legacyAutoSelectAlreadyDone) {
            // Passive lineage capture: on the populated summary, before Next. Observational and
            // fail-open - any failure is swallowed here so the launch always proceeds to Next, it
            // runs at most once, and it is off unless enableLineageCapture is set.
            var captureEligible = false
            if (!lineageCaptureAttempted && SettingsHelper.getBooleanSetting("runQueue", "enableLineageCapture", false)) {
                lineageCaptureAttempted = true
                // The Sparks view it opens and closes by fixed points is measured on 1080x1920 only.
                if (SharedData.displayWidth != 1080 || SharedData.displayHeight != 1920) {
                    MessageLog.i(TAG, "[LINEAGE] Passive lineage capture is skipped on a ${SharedData.displayWidth}x${SharedData.displayHeight} screen.")
                } else {
                    captureEligible = true
                }
            }
            return when (
                legacyPostAutoSelectState.step(
                    runLineageCapture = captureEligible,
                    captureLineage = {
                        try {
                            captureLineageTelemetry()
                        } catch (e: InterruptedException) {
                            throw e
                        } catch (e: Exception) {
                            MessageLog.w(TAG, "[LINEAGE] Passive lineage capture failed; continuing the launch unchanged. $e")
                        }
                    },
                    isLegacySelectVisible = { isLegacySelectVisible() },
                    clickNext = {
                        MessageLog.i(TAG, "[NAV] Legacy Auto-Select already done this session. Clicking Next to advance...")
                        ButtonNext.click(iu)
                    },
                )
            ) {
                LegacyPostAutoSelectOutcome.ADVANCED -> {
                    waitSafe(2.0)
                    // Handle optional guest-borrow monies confirmation dialog (refuse if carats requested).
                    val postNextBitmap = iu.getSourceBitmap()
                    val dialogText =
                        iu
                            .performOCROnRegion(
                                postNextBitmap,
                                100,
                                560,
                                880,
                                720,
                                useThreshold = false,
                                useGrayscale = true,
                                scale = 1.0,
                                ocrEngine = "mlkit",
                                debugName = "legacy_borrow_confirm",
                            ).lowercase()
                    if (dialogText.contains("carat")) {
                        TransitionResult.Failed(
                            reason = "Guest legacy borrow confirmation requested Carats; refusing.",
                            transition = "LEGACY_SELECT_SCREEN -> SUPPORT_DECK_SCREEN",
                            recommendedAction = "Check remaining daily guest borrows before restarting.",
                        )
                    } else {
                        if ((dialogText.contains("monies") || dialogText.contains("borrow") || dialogText.contains("guest")) &&
                            ButtonOk.click(iu)
                        ) {
                            MessageLog.i(TAG, "[LEGACY] Confirmed guest legacy borrow dialog (Monies).")
                            waitSafe(2.0)
                        }
                        TransitionResult.Continue
                    }
                }
                LegacyPostAutoSelectOutcome.REDETECT_SCREEN -> {
                    MessageLog.w(TAG, "[NAV] Legacy Select is no longer confirmed on screen before Next; re-detecting screen.")
                    TransitionResult.Continue
                }
                LegacyPostAutoSelectOutcome.RETRY_NEXT -> {
                    MessageLog.w(
                        TAG,
                        "[NAV] Legacy Select still on screen after ButtonNext miss (${legacyPostAutoSelectState.nextClickFailures}/$LEGACY_NEXT_MAX_RETRIES). Waiting to retry Next...",
                    )
                    waitSafe(1.5)
                    TransitionResult.Continue
                }
                LegacyPostAutoSelectOutcome.FAILED -> {
                    TransitionResult.Failed(
                        reason = "LEGACY_SELECT_SCREEN detected after Auto-Select but ButtonNext click failed.",
                        transition = "LEGACY_SELECT_SCREEN -> SUPPORT_DECK_SCREEN",
                        recommendedAction = "Manually click Next on the Legacy Select screen and restart the queue.",
                        reasonKey = "STUCK_ON_SCREEN",
                    )
                }
            }
        }

        val customLegacy1 =
            LegacyParentPicker.parseLegacyTarget(
                SettingsHelper.getStringSetting("queueState", "currentLegacy1"),
                LegacySource.VETERAN,
            )
        val customLegacy2 =
            LegacyParentPicker.parseLegacyTarget(
                SettingsHelper.getStringSetting("queueState", "currentLegacy2"),
                LegacySource.GUEST,
            )
        if (customLegacy1 != null || customLegacy2 != null) {
            return handleCustomLegacySelection(customLegacy1, customLegacy2)
        }


        if (pendingLegacyConfirmAutoSelectDialog) {
            pendingLegacyConfirmAutoSelectDialog = false
            awaitingLegacyAutoSelect = false
            legacyAutoSelectAlreadyDone = true
            MessageLog.i(TAG, "[NAV] Confirm Auto-Select dialog is already open on Legacy Select. Confirming...")
            return confirmLegacyAutoSelectDialog()
        }

        awaitingLegacyAutoSelect = true
        MessageLog.i(TAG, "[NAV] On Legacy Select screen. Clicking Auto-Select...")
        if (!ButtonAutoSelect.click(iu)) {
            // Reached here via the title co-signal on a frame where Auto-Select has not rendered yet
            // (mid-transition). Wait and let the loop re-detect rather than failing the whole launch;
            // the stuck-iteration counter is the backstop if the button genuinely never appears.
            MessageLog.i(TAG, "[NAV] Legacy Select title matched but Auto-Select not clickable yet. Waiting...")
            waitSafe(2.0)
            return TransitionResult.Continue
        }
        // Mark as done even if subsequent steps fail - the button stays visible after click,
        // so without this guard the next iteration would re-enter this handler.
        awaitingLegacyAutoSelect = false
        legacyAutoSelectAlreadyDone = true
        waitSafe(2.0)
        return confirmLegacyAutoSelectDialog()
    }

    private fun confirmLegacyAutoSelectDialog(): TransitionResult {
        // The Confirm Auto-Select dialog has 1-2 checkboxes: "Include Guests" (always; borrowing a
        // guest parent costs monies) and, during the Racing Carnival event, a free spark-bonus tick.
        // Default OFF: leave them unticked so Auto-Select uses only owned umas (free) - which suits
        // farming your own spark parents. Opt-in restores the tick-all behavior for players who'd
        // rather inherit stronger borrowed guests. A single generic Checkbox match can't tell the two
        // boxes apart, so the opt-in also re-enables the Carnival tick.
        if (SettingsHelper.getBooleanSetting("runQueue", "enableLegacyIncludeGuests", false)) {
            // Tick all unchecked checkboxes on the dialog. Safety cap of 3 iterations.
            for (i in 0 until 3) {
                if (!Checkbox.click(iu, tries = 1)) break
                waitSafe(0.4)
            }
        }

        if (ButtonOk.click(iu)) {
            waitSafe(2.0)
            return TransitionResult.Continue
        }

        return TransitionResult.Failed(
            reason = "Confirm Auto-Select dialog OK click failed after ticking checkboxes.",
            transition = "LEGACY_SELECT_SCREEN -> next screen",
            recommendedAction = "Manually click OK on the Confirm Auto-Select dialog and restart the queue.",
        )
    }

    /**
     * Picks explicit per-rotation Legacy 1 / Legacy 2 targets without using Auto-Select.
     * Resets any pre-filled slots first so stale parents from the previous trainee can never
     * trigger `! Duplicate` locks in the picker. Fails closed if a configured target cannot be found.
     */
    private fun handleCustomLegacySelection(
        legacy1: LegacyTarget?,
        legacy2: LegacyTarget?,
    ): TransitionResult {
        MessageLog.i(
            TAG,
            "[LEGACY] Custom legacy selection active: slot1=[${legacy1?.describe() ?: "unset"}], slot2=[${legacy2?.describe() ?: "unset"}].",
        )
        // Clear both slots first via Reset so prior-trainee parents never create duplicate locks.
        val summaryBitmap = iu.getSourceBitmap()
        if (isBitmapGreenLit(summaryBitmap, 540, 1615) || !isSlotEmptyOnSummary(summaryBitmap, 1) || !isSlotEmptyOnSummary(summaryBitmap, 2)) {
            MessageLog.i(TAG, "[LEGACY] Resetting pre-filled legacy slots before custom picks...")
            CoordinateTap.tap(gestureUtils, LegacyParentPicker.SUMMARY_RESET_X, LegacyParentPicker.SUMMARY_RESET_Y, "legacy_reset")
            waitSafe(1.0)
        }

        if (legacy1 != null) {
            val err = pickLegacyForSlot(slotNumber = 1, target = legacy1)
            if (err != null) return err
        }
        if (legacy2 != null) {
            val err = pickLegacyForSlot(slotNumber = 2, target = legacy2)
            if (err != null) return err
        }

        legacyAutoSelectAlreadyDone = true
        waitSafe(1.0)
        return TransitionResult.Continue
    }

    private fun isSlotEmptyOnSummary(bitmap: android.graphics.Bitmap, slotNumber: Int): Boolean {
        val x = if (slotNumber == 1) 70 else 560
        val txt =
            iu
                .performOCROnRegion(
                    bitmap,
                    x,
                    1285,
                    440,
                    95,
                    useThreshold = false,
                    useGrayscale = true,
                    scale = 1.0,
                    ocrEngine = "mlkit",
                    debugName = "legacy_slot${slotNumber}_state",
                ).lowercase()
        return !txt.contains("change")
    }

    private fun missingGuestTrainer(slotNumber: Int): TransitionResult.Failed =
        TransitionResult.Failed(
            reason = "Guest legacy slot $slotNumber requires a trainer name; rating alone cannot identify a guest.",
            transition = "LEGACY_SELECT_SCREEN -> SUPPORT_DECK_SCREEN",
            recommendedAction = "Set the guest trainer name before restarting the queue.",
        )

    private fun pickLegacyForSlot(slotNumber: Int, target: LegacyTarget): TransitionResult? {
        if (!LegacyParentPicker.hasRequiredIdentity(target)) return missingGuestTrainer(slotNumber)
        val summary = iu.getSourceBitmap()
        val empty = isSlotEmptyOnSummary(summary, slotNumber)
        val openX =
            when {
                slotNumber == 1 && empty -> LegacyParentPicker.SUMMARY_SLOT1_EMPTY_X
                slotNumber == 1 -> LegacyParentPicker.SUMMARY_SLOT1_CHANGE_X
                empty -> LegacyParentPicker.SUMMARY_SLOT2_EMPTY_X
                else -> LegacyParentPicker.SUMMARY_SLOT2_CHANGE_X
            }
        val openY =
            when {
                slotNumber == 1 && empty -> LegacyParentPicker.SUMMARY_SLOT1_EMPTY_Y
                slotNumber == 1 -> LegacyParentPicker.SUMMARY_SLOT1_CHANGE_Y
                empty -> LegacyParentPicker.SUMMARY_SLOT2_EMPTY_Y
                else -> LegacyParentPicker.SUMMARY_SLOT2_CHANGE_Y
            }
        MessageLog.i(TAG, "[LEGACY] Opening slot $slotNumber picker (${if (empty) "empty" else "change"}) for [${target.describe()}]...")
        CoordinateTap.tap(gestureUtils, openX, openY, "legacy_open_slot$slotNumber")
        var pickerOpened = false
        for (waitIdx in 0 until 4) {
            waitSafe(0.85)
            if (isLegacyPickerOpen(iu.getSourceBitmap())) {
                pickerOpened = true
                break
            }
        }
        if (!pickerOpened) {
            // Retry once with the alternate slot coordinate only after waiting >3.4s for slow loads.
            val retryX = if (slotNumber == 1) LegacyParentPicker.SUMMARY_SLOT1_EMPTY_X else LegacyParentPicker.SUMMARY_SLOT2_EMPTY_X
            val retryY = if (slotNumber == 1) LegacyParentPicker.SUMMARY_SLOT1_EMPTY_Y else LegacyParentPicker.SUMMARY_SLOT2_EMPTY_Y
            MessageLog.w(TAG, "[LEGACY] Picker tab bar not visible yet; retrying slot $slotNumber tap at ($retryX, $retryY)...")
            CoordinateTap.tap(gestureUtils, retryX, retryY, "legacy_open_slot${slotNumber}_retry")
            for (waitIdx in 0 until 4) {
                waitSafe(0.85)
                if (isLegacyPickerOpen(iu.getSourceBitmap())) {
                    pickerOpened = true
                    break
                }
            }
            if (!pickerOpened) {
                return TransitionResult.Failed(
                    reason = "Legacy slot $slotNumber picker did not open after tapping slot button.",
                    transition = "LEGACY_SELECT_SCREEN -> SUPPORT_DECK_SCREEN",
                    recommendedAction = "Check Legacy Select screen and restart the queue.",
                )
            }
        }

        // Ensure correct tab (Veteran Umamusume vs Guests).
        var bitmap = iu.getSourceBitmap()
        if (target.source == LegacySource.GUEST) {
            val badgeText =
                iu
                    .performOCROnRegion(
                        bitmap,
                        810,
                        925,
                        260,
                        55,
                        useThreshold = false,
                        useGrayscale = true,
                        scale = 1.5,
                        ocrEngine = "mlkit",
                        debugName = "legacy_guest_borrows_left",
                    ).lowercase()
            if (badgeText.replace(" ", "").contains("0timesleft")) {
                return TransitionResult.Failed(
                    reason = "Legacy slot $slotNumber requested Guest [${target.describe()}] but 0 daily guest borrows remain.",
                    transition = "LEGACY_SELECT_SCREEN -> SUPPORT_DECK_SCREEN",
                    recommendedAction = "Wait for daily borrow reset or switch to owned veterans.",
                )
            }
            if (!isBitmapGreenLit(bitmap, LegacyParentPicker.TAB_GUESTS_X.toInt(), LegacyParentPicker.TAB_Y.toInt())) {
                CoordinateTap.tap(gestureUtils, LegacyParentPicker.TAB_GUESTS_X, LegacyParentPicker.TAB_Y, "legacy_tab_guests")
                waitSafe(1.4)
                bitmap = iu.getSourceBitmap()
            }
        } else {
            if (!isBitmapGreenLit(bitmap, LegacyParentPicker.TAB_VETERAN_X.toInt(), LegacyParentPicker.TAB_Y.toInt())) {
                CoordinateTap.tap(gestureUtils, LegacyParentPicker.TAB_VETERAN_X, LegacyParentPicker.TAB_Y, "legacy_tab_veteran")
                waitSafe(1.2)
                bitmap = iu.getSourceBitmap()
            }
        }

        // Clear Filters if ON so target parent is never hidden behind a stale filter.
        ensureLegacyFiltersOff()
        // Sort by Rating Desc so both rating-score and trainer-name scans have deterministic order.
        ensureLegacyRatingDescSort()

        val resolvedRating =
            when {
                target.ratingScore > 0 -> target.ratingScore
                target.source == LegacySource.GUEST && target.trainerName.isNotBlank() ->
                    LegacyParentPicker.cachedGuestRating(target.trainerName) ?: 0
                else -> 0
            }

        if (resolvedRating > 0) {
            val byRatingErr = selectLegacyByRatingScore(slotNumber, target, resolvedRating)
            if (byRatingErr == null) return null
            // If a cached guest rating changed or collided with another guest, invalidate the stale
            // cache entry and fall through to the full trainer-name scan.
            if (target.ratingScore > 0 || target.trainerName.isBlank()) return byRatingErr
            LegacyParentPicker.invalidateGuestRating(target.trainerName)
            MessageLog.w(TAG, "[LEGACY] Cached rating $resolvedRating for trainer '${target.trainerName}' missed; invalidated cache and scanning by trainer name.")
        }

        if (target.trainerName.isNotBlank()) {
            return selectGuestLegacyByTrainerName(slotNumber, target)
        }

        return TransitionResult.Failed(
            reason = "Legacy slot $slotNumber target [${target.describe()}] had neither ratingScore nor trainerName.",
            transition = "LEGACY_SELECT_SCREEN -> SUPPORT_DECK_SCREEN",
            recommendedAction = "Specify ratingScore or trainerName in traineeRotation legacy config.",
        )
    }

    private fun isLegacyPickerOpen(bitmap: android.graphics.Bitmap): Boolean {
        if (isBitmapGreenLit(bitmap, LegacyParentPicker.TAB_VETERAN_X.toInt(), LegacyParentPicker.TAB_Y.toInt()) ||
            isBitmapGreenLit(bitmap, LegacyParentPicker.TAB_GUESTS_X.toInt(), LegacyParentPicker.TAB_Y.toInt())
        ) {
            return true
        }
        val tabText =
            iu
                .performOCROnRegion(
                    bitmap,
                    30,
                    932,
                    1020,
                    90,
                    useThreshold = false,
                    useGrayscale = true,
                    scale = 1.0,
                    ocrEngine = "mlkit",
                    debugName = "legacy_picker_tabs",
                ).lowercase()
        return tabText.contains("veteran") || tabText.contains("guest")
    }

    private fun isDisplaySettingsDialogOpen(bitmap: android.graphics.Bitmap): Boolean {
        if (!isBitmapGreenLit(bitmap, 270, 95)) return false
        val titleText =
            iu
                .performOCROnRegion(
                    bitmap,
                    220,
                    50,
                    640,
                    90,
                    useThreshold = false,
                    useGrayscale = false,
                    scale = 1.0,
                    ocrEngine = "mlkit",
                    debugName = "legacy_display_settings_hdr",
                ).lowercase()
        return titleText.contains("display") || titleText.contains("settings")
    }

    private fun ensureLegacyFiltersOff() {
        val bitmap = iu.getSourceBitmap()
        val filterText =
            iu
                .performOCROnRegion(
                    bitmap,
                    395,
                    1455,
                    200,
                    66,
                    useThreshold = false,
                    useGrayscale = true,
                    scale = 1.5,
                    ocrEngine = "mlkit",
                    debugName = "legacy_filters_pill",
                ).lowercase()
        val filterOn =
            isBitmapGreenLit(bitmap, LegacyParentPicker.FILTERS_X.toInt(), LegacyParentPicker.FILTERS_Y.toInt() - 16) ||
                (filterText.contains("on") && !filterText.contains("off"))
        if (!filterOn) return
        MessageLog.i(TAG, "[LEGACY] Filters pill is ON ('$filterText') in Legacy Picker; resetting filters via Display Settings -> Filter tab...")
        CoordinateTap.tap(gestureUtils, LegacyParentPicker.SORT_FIELD_X, LegacyParentPicker.SORT_FIELD_Y, "legacy_open_display_settings_for_filter")
        waitSafe(1.2)
        if (!isDisplaySettingsDialogOpen(iu.getSourceBitmap())) {
            MessageLog.w(TAG, "[LEGACY] Display Settings dialog did not open for Filters; skipping OK tap.")
            return
        }
        CoordinateTap.tap(gestureUtils, LegacyParentPicker.SORT_DIALOG_FILTER_TAB_X, LegacyParentPicker.SORT_DIALOG_FILTER_TAB_Y, "legacy_filter_tab")
        waitSafe(0.8)
        CoordinateTap.tap(gestureUtils, LegacyParentPicker.FILTER_DIALOG_RESET_X, LegacyParentPicker.FILTER_DIALOG_RESET_Y, "legacy_filter_reset")
        waitSafe(0.6)
        CoordinateTap.tap(gestureUtils, LegacyParentPicker.SORT_DIALOG_OK_X, LegacyParentPicker.SORT_DIALOG_OK_Y, "legacy_filter_ok")
        waitSafe(1.2)
    }

    private fun ensureLegacyRatingDescSort() {
        var bitmap = iu.getSourceBitmap()
        val fieldText =
            iu
                .performOCROnRegion(
                    bitmap,
                    605,
                    1455,
                    275,
                    66,
                    useThreshold = false,
                    useGrayscale = true,
                    scale = 1.5,
                    ocrEngine = "mlkit",
                    debugName = "legacy_sort_field",
                ).lowercase()
        if (!fieldText.contains("rating")) {
            MessageLog.i(TAG, "[LEGACY] Sort field is '$fieldText'; switching to Rating...")
            CoordinateTap.tap(gestureUtils, LegacyParentPicker.SORT_FIELD_X, LegacyParentPicker.SORT_FIELD_Y, "legacy_open_sort")
            waitSafe(1.0)
            if (isDisplaySettingsDialogOpen(iu.getSourceBitmap())) {
                CoordinateTap.tap(gestureUtils, LegacyParentPicker.SORT_DIALOG_RATING_X, LegacyParentPicker.SORT_DIALOG_RATING_Y, "legacy_sort_rating")
                waitSafe(0.5)
                CoordinateTap.tap(gestureUtils, LegacyParentPicker.SORT_DIALOG_OK_X, LegacyParentPicker.SORT_DIALOG_OK_Y, "legacy_sort_ok")
                waitSafe(1.0)
            } else {
                MessageLog.w(TAG, "[LEGACY] Display Settings dialog did not open for Sort; skipping OK tap.")
            }
            bitmap = iu.getSourceBitmap()
        }
        val dirText =
            iu
                .performOCROnRegion(
                    bitmap,
                    890,
                    1455,
                    155,
                    66,
                    useThreshold = false,
                    useGrayscale = true,
                    scale = 1.5,
                    ocrEngine = "mlkit",
                    debugName = "legacy_sort_dir",
                ).lowercase()
        if (dirText.contains("asc")) {
            MessageLog.i(TAG, "[LEGACY] Sort direction is Asc; flipping to Desc...")
            CoordinateTap.tap(gestureUtils, LegacyParentPicker.SORT_DIR_X, LegacyParentPicker.SORT_DIR_Y, "legacy_sort_desc")
            waitSafe(0.8)
        }
    }

    private fun ensureLegacyViewSparks(wantOn: Boolean) {
        val bitmap = iu.getSourceBitmap()
        val isOn = isBitmapGreenLit(bitmap, LegacyParentPicker.VIEW_SPARKS_X.toInt(), LegacyParentPicker.VIEW_SPARKS_Y.toInt())
        if (isOn != wantOn) {
            MessageLog.i(TAG, "[LEGACY] Toggling View Sparks -> ${if (wantOn) "On" else "Off"}...")
            CoordinateTap.tap(gestureUtils, LegacyParentPicker.VIEW_SPARKS_X, LegacyParentPicker.VIEW_SPARKS_Y, "legacy_view_sparks")
            waitSafe(0.7)
        }
    }

    private fun readLegacyDetailsIdentity(detailsBmp: android.graphics.Bitmap): Pair<String, Int> {
        // Crop strictly to the "Trainer <Name>" band left of the circular "(i)" info button so
        // ML Kit never glues "i" / "i)" / ")" onto trainer names (e.g. "Trainer Moxannai").
        val bandX = 380
        val bandY = 382
        val maxBandW = 560.coerceAtMost(detailsBmp.width - bandX).coerceAtLeast(0)
        val bandH = 70.coerceAtMost(detailsBmp.height - bandY).coerceAtLeast(0)
        val clippedW =
            if (maxBandW >= 240 && bandH >= 40) {
                LegacyParentPicker.findTrainerInfoIconLeftX(
                    width = maxBandW,
                    height = bandH,
                    rgbAt = { x, y ->
                        val px = detailsBmp.getPixel(bandX + x, bandY + y)
                        Triple((px shr 16) and 0xFF, (px shr 8) and 0xFF, px and 0xFF)
                    },
                ) ?: maxBandW
            } else {
                maxBandW
            }
        var trainerOcr =
            iu.performOCROnRegion(
                detailsBmp,
                bandX,
                bandY,
                clippedW,
                bandH,
                useThreshold = false,
                useGrayscale = true,
                scale = 2.0,
                ocrEngine = "mlkit",
                debugName = "legacy_details_trainer",
            )
        if (LegacyParentPicker.extractTrainerName(trainerOcr).isEmpty()) {
            val colorFallback =
                iu.performOCROnRegion(
                    detailsBmp,
                    bandX,
                    bandY,
                    clippedW,
                    bandH,
                    useThreshold = false,
                    useGrayscale = false,
                    scale = 2.0,
                    ocrEngine = "mlkit",
                    debugName = "legacy_details_trainer_color",
                )
            if (LegacyParentPicker.extractTrainerName(colorFallback).isNotEmpty()) {
                trainerOcr = colorFallback
            } else if (clippedW < maxBandW) {
                val fullFallback =
                    iu.performOCROnRegion(
                        detailsBmp,
                        bandX,
                        bandY,
                        maxBandW,
                        bandH,
                        useThreshold = false,
                        useGrayscale = true,
                        scale = 2.0,
                        ocrEngine = "mlkit",
                        debugName = "legacy_details_trainer_full",
                    )
                if (LegacyParentPicker.extractTrainerName(fullFallback).isNotEmpty()) {
                    trainerOcr = fullFallback
                }
            }
        }
        val ratingOcr =
            iu.performOCROnRegion(
                detailsBmp,
                105,
                388,
                220,
                56,
                useThreshold = false,
                useGrayscale = false,
                scale = 2.0,
                ocrEngine = "mlkit",
                debugName = "legacy_details_rating_mlkit",
            )
        val detailsRating =
            LegacyParentPicker.parseRatingScore(ratingOcr)
                ?: LegacyParentPicker.parseRatingScore(
                    iu.performOCROnRegion(
                        detailsBmp,
                        105,
                        388,
                        220,
                        56,
                        useThreshold = true,
                        useGrayscale = true,
                        scale = 2.0,
                        ocrEngine = "tesseract_digits",
                        debugName = "legacy_details_rating",
                    ),
                )
                ?: 0

        return trainerOcr to detailsRating
    }

    private fun dismissSkillDetailsOverlayIfOpen(detailsBmp: android.graphics.Bitmap): android.graphics.Bitmap {
        val skillHdr =
            iu
                .performOCROnRegion(
                    detailsBmp,
                    300,
                    575,
                    480,
                    85,
                    useThreshold = false,
                    useGrayscale = true,
                    scale = 1.0,
                    ocrEngine = "mlkit",
                    debugName = "legacy_skill_details_hdr",
                ).lowercase()
        if (!skillHdr.contains("skill details")) return detailsBmp
        CoordinateTap.tap(
            gestureUtils,
            LegacyParentPicker.SKILL_DETAILS_CLOSE_X,
            LegacyParentPicker.SKILL_DETAILS_CLOSE_Y,
            "legacy_close_skill_details",
        )
        waitSafe(0.4)
        return iu.getSourceBitmap()
    }

    /** Polls for the Umamusume Details modal after a long-press so slower devices do not fail closed on one frame. */
    private fun awaitUmamusumeDetailsOpen(
        initialWaitSec: Double = 0.65,
        retryCount: Int = 3,
        retryWaitSec: Double = 0.45,
    ): android.graphics.Bitmap? {
        waitSafe(initialWaitSec)
        repeat(retryCount + 1) { attempt ->
            val bmp = iu.getSourceBitmap()
            if (isUmamusumeDetailsOpen(bmp)) return bmp
            if (attempt < retryCount) waitSafe(retryWaitSec)
        }
        return null
    }

    /** Inspect without selecting. The block resolver compares Details rating and trainer together. */
    private fun verifyGuestCellMatchesTarget(cell: LegacyGridCell): Pair<String, Int>? {
        val pressY = LegacyParentPicker.safeCardTouchY(cell).toFloat()
        OwnUiForeground.waitForGame()
        gestureUtils.swipeCanonical(cell.cx.toFloat(), pressY, cell.cx.toFloat(), pressY, 700L)
        val detailsBmp = awaitUmamusumeDetailsOpen()
        if (detailsBmp == null) {
            MessageLog.w(TAG, "[LEGACY] Could not open Umamusume Details on candidate at (${cell.cx}, ${pressY.toInt()}); failing closed.")
            return null
        }
        val identity = readLegacyDetailsIdentity(dismissSkillDetailsOverlayIfOpen(detailsBmp))
        val extracted = LegacyParentPicker.extractTrainerName(identity.first)
        MessageLog.i(
            TAG,
            "[LEGACY] Candidate check at (${cell.cx}, ${pressY.toInt()}) [pillCy=${cell.pillCy}, portraitCy=${cell.portraitCy}]: " +
                "detailsRating=${identity.second} (cellScore=${cell.score}) extracted='$extracted' rawTrainer='${identity.first.replace("\n", " | ")}'",
        )
        CoordinateTap.tap(gestureUtils, LegacyParentPicker.DETAILS_CLOSE_X, LegacyParentPicker.DETAILS_CLOSE_Y, "legacy_close_details_verify")
        waitSafe(0.8)
        return identity
    }

    private fun legacyRatingWindow(bitmap: Bitmap, cells: List<LegacyGridCell>): LegacyParentPicker.RatingWindow {
        val top = LegacyParentPicker.GRID_TOP_Y.toFloat() / bitmap.height
        val bottom = LegacyParentPicker.GRID_SAFE_BOTTOM_Y.toFloat() / bitmap.height
        return LegacyParentPicker.RatingWindow(cells, hostDiagnosticPixelFingerprint(bitmap, top, bottom))
    }

    private fun selectLegacyByRatingScore(
        slotNumber: Int,
        target: LegacyTarget,
        targetScore: Int,
    ): TransitionResult? {
        if (!LegacyParentPicker.hasRequiredIdentity(target)) return missingGuestTrainer(slotNumber)
        ensureLegacyViewSparks(wantOn = false)
        val verifyGuestIdentity = target.source == LegacySource.GUEST
        val progress = LegacyParentPicker.RatingProgress(targetScore)
        var lastDir = 0
        var turns = 0
        var topUncoverNudges = 0

        for (step in 0 until 40) {
            val bitmap = iu.getSourceBitmap()
            val cells = readVisibleLegacyRatingCells(bitmap)
            val scores = cells.map { it.score }
            MessageLog.i(TAG, "[LEGACY] Slot $slotNumber rating scan step=$step target=$targetScore visible=$scores")

            if (LegacyParentPicker.needsTopUncoverScroll(cells, targetScore) && topUncoverNudges < 2) {
                topUncoverNudges++
                MessageLog.i(
                    TAG,
                    "[LEGACY] Slot $slotNumber target $targetScore sits in a clipped top row; nudging up ($topUncoverNudges/2) to center portrait before verification/selection.",
                )
                scrollLegacyGrid(
                    scrollDownList = false,
                    dragPx = LegacyParentPicker.ROW_STEP_DRAG_PX,
                    durationMs = LegacyParentPicker.ROW_STEP_DURATION_MS,
                )
                waitSafe(0.75)
                continue
            }

            var hit: LegacyGridCell? = null
            if (verifyGuestIdentity) {
                if (targetScore in scores) {
                    hit =
                        LegacyParentPicker.selectVerifiedGuestCandidate(
                            cells,
                            targetScore,
                            target.trainerName,
                            moveRow = { down ->
                                scrollLegacyGrid(
                                    down,
                                    LegacyParentPicker.ROW_STEP_DRAG_PX,
                                    LegacyParentPicker.ROW_STEP_DURATION_MS,
                                )
                                waitSafe(0.75)
                                readVisibleLegacyRatingCells(iu.getSourceBitmap())
                            },
                            verifyCell = { verifyGuestCellMatchesTarget(it) },
                        ) ?: break
                    LegacyParentPicker.cacheGuestRating(target.trainerName, targetScore)
                }
            } else {
                val resolution =
                    LegacyParentPicker.resolveRatingCell(legacyRatingWindow(bitmap, cells), targetScore) { down ->
                        scrollLegacyGrid(
                            down,
                            LegacyParentPicker.ROW_STEP_DRAG_PX,
                            LegacyParentPicker.ROW_STEP_DURATION_MS,
                        )
                        waitSafe(0.75)
                        val next = iu.getSourceBitmap()
                        legacyRatingWindow(next, readVisibleLegacyRatingCells(next))
                    }
                when (resolution) {
                    is LegacyRatingCellResolution.Unique -> hit = resolution.cell
                    is LegacyRatingCellResolution.Ambiguous -> {
                        return TransitionResult.Failed(
                            reason = "Legacy slot $slotNumber found ${resolution.candidates.size} cards sharing exact rating $targetScore ([${target.describe()}]); refusing ambiguous pick.",
                            transition = "LEGACY_SELECT_SCREEN -> SUPPORT_DECK_SCREEN",
                            recommendedAction = "Disambiguate duplicate-rated parents (or specify trainerName for guest legacies) before restarting.",
                        )
                    }
                    LegacyRatingCellResolution.Unverified -> {
                        return TransitionResult.Failed(
                            reason = "Legacy slot $slotNumber could not prove a unique rating $targetScore or reacquire its card.",
                            transition = "LEGACY_SELECT_SCREEN -> SUPPORT_DECK_SCREEN",
                            recommendedAction = "Check the rating sort and visible cards before restarting.",
                        )
                    }
                    LegacyRatingCellResolution.NotFound -> Unit
                }
            }

            if (hit != null) {
                val tapY = LegacyParentPicker.safeCardTouchY(hit).toDouble()
                MessageLog.i(TAG, "[LEGACY] Matched exact rating $targetScore at (${hit.cx}, ${tapY.toInt()}) -> selecting & confirming.")
                if (hit.state != LegacyCardState.SELECTED) {
                    CoordinateTap.tap(gestureUtils, hit.cx.toDouble(), tapY, "legacy_pick_$targetScore")
                    waitSafe(0.8)
                }
                if (confirmLegacyPickerSelection(slotNumber)) {
                    return null
                }
                // Retry once if selection tap was clipped near top/bottom edge.
                CoordinateTap.tap(gestureUtils, hit.cx.toDouble(), tapY, "legacy_pick_retry_$targetScore")
                waitSafe(0.8)
                if (confirmLegacyPickerSelection(slotNumber)) {
                    return null
                }
                return TransitionResult.Failed(
                    reason = "Legacy slot $slotNumber matched rating $targetScore but Confirm did not activate.",
                    transition = "LEGACY_SELECT_SCREEN -> SUPPORT_DECK_SCREEN",
                    recommendedAction = "Check if rating $targetScore is blocked as Duplicate/Trainee.",
                )
            }

            if (!progress.advance(cells, emptyList())) break

            val dirText =
                iu
                    .performOCROnRegion(
                        bitmap,
                        890,
                        1455,
                        155,
                        66,
                        useThreshold = false,
                        useGrayscale = true,
                        scale = 1.5,
                        ocrEngine = "mlkit",
                        debugName = "legacy_sort_dir_step",
                    ).lowercase()
            val isAsc = dirText.contains("asc")
            val move = LegacyParentPicker.chooseRatingScrollStep(targetScore, scores, isAsc)
            val dirSign = if (move.scrollDownList) 1 else -1
            if (lastDir != 0 && dirSign != lastDir) {
                turns++
                if (turns >= 6) break
            }
            lastDir = dirSign
            scrollLegacyGrid(move.scrollDownList, move.dragPx, move.durationMs)
            waitSafe(0.75)
        }

        return TransitionResult.Failed(
            reason = "Legacy slot $slotNumber exact rating $targetScore ([${target.describe()}]) not found in picker; refusing random pick.",
            transition = "LEGACY_SELECT_SCREEN -> SUPPORT_DECK_SCREEN",
            recommendedAction = "Verify rating $targetScore exists in ${target.source.name.lowercase()} tab and is not filtered out.",
        )
    }

    private fun selectGuestLegacyByTrainerName(
        slotNumber: Int,
        target: LegacyTarget,
    ): TransitionResult? {
        ensureLegacyViewSparks(wantOn = false)
        // Scroll to top so Row 0 Col 1 is always the highest-rated guest.
        repeat(3) {
            scrollLegacyGrid(scrollDownList = false, dragPx = 500, durationMs = 350L)
            waitSafe(0.35)
        }

        // Open Umamusume Details on the first guest card (Row 0 Col 1, or Col 2 fallback)
        // and step across guests via the popup's right arrow ('>'). Cache only after grid verification.
        var detailsOpened = false
        for (startCol in intArrayOf(1, 2, 3)) {
            val cx = LegacyParentPicker.GRID_COL_X[startCol]
            val cy = LegacyParentPicker.CANONICAL_ROW0_PORTRAIT_Y
            OwnUiForeground.waitForGame()
            gestureUtils.swipeCanonical(cx.toFloat(), cy.toFloat(), cx.toFloat(), cy.toFloat(), 700L)
            if (awaitUmamusumeDetailsOpen() != null) {
                detailsOpened = true
                break
            }
        }
        if (!detailsOpened) {
            return TransitionResult.Failed(
                reason = "Could not open Umamusume Details in Guests tab for trainer '${target.trainerName}'.",
                transition = "LEGACY_SELECT_SCREEN -> SUPPORT_DECK_SCREEN",
                recommendedAction = "Verify Guests tab has followed trainers available.",
            )
        }

        val matchedRating =
            LegacyParentPicker.resolveGuestDetailsRating(target.trainerName) { step ->
                if (step > 0) {
                    CoordinateTap.tap(
                        gestureUtils,
                        LegacyParentPicker.DETAILS_NEXT_ARROW_X,
                        LegacyParentPicker.DETAILS_NEXT_ARROW_Y,
                        "legacy_details_next",
                    )
                    waitSafe(0.4)
                }
                val frame = iu.getSourceBitmap()
                val detailsBmp = if (step == 0) dismissSkillDetailsOverlayIfOpen(frame) else frame
                if (!isBitmapGreenLit(detailsBmp, 270, 95)) null else readLegacyDetailsIdentity(detailsBmp)
            }

        CoordinateTap.tap(gestureUtils, LegacyParentPicker.DETAILS_CLOSE_X, LegacyParentPicker.DETAILS_CLOSE_Y, "legacy_close_details")
        waitSafe(0.85)

        if (matchedRating != null) {
            MessageLog.i(TAG, "[LEGACY] Resolved guest '${target.trainerName}' -> rating=$matchedRating; verifying on the grid.")
            return selectLegacyByRatingScore(slotNumber, target, matchedRating)
        }

        return TransitionResult.Failed(
            reason = "Guest trainer '${target.trainerName}' ([${target.describe()}]) missing or ambiguous in Guests tab; refusing random borrow.",
            transition = "LEGACY_SELECT_SCREEN -> SUPPORT_DECK_SCREEN",
            recommendedAction = "Verify you are following '${target.trainerName}' and that their shared legacy matches.",
        )
    }

    private fun isUmamusumeDetailsOpen(bitmap: android.graphics.Bitmap): Boolean {
        if (!isBitmapGreenLit(bitmap, 270, 95)) return false
        val detailsTitle =
            iu
                .performOCROnRegion(
                    bitmap,
                    220,
                    50,
                    640,
                    90,
                    useThreshold = false,
                    useGrayscale = false,
                    scale = 1.0,
                    ocrEngine = "mlkit",
                    debugName = "legacy_details_title",
                ).lowercase()
        if (detailsTitle.contains("details") || detailsTitle.contains("umamusume")) return true
        val retryTitle =
            iu
                .performOCROnRegion(
                    bitmap,
                    220,
                    50,
                    640,
                    90,
                    useThreshold = false,
                    useGrayscale = true,
                    scale = 1.5,
                    ocrEngine = "mlkit",
                    debugName = "legacy_details_title_retry",
                ).lowercase()
        return retryTitle.contains("details") || retryTitle.contains("umamusume")
    }

    private fun confirmLegacyPickerSelection(slotNumber: Int): Boolean {
        val bmp = iu.getSourceBitmap()
        if (!isBitmapGreenLit(bmp, LegacyParentPicker.PICKER_CONFIRM_X.toInt(), LegacyParentPicker.PICKER_FOOTER_Y.toInt())) {
            MessageLog.w(TAG, "[LEGACY] Slot $slotNumber Confirm button is not lit green yet.")
            return false
        }
        CoordinateTap.tap(gestureUtils, LegacyParentPicker.PICKER_CONFIRM_X, LegacyParentPicker.PICKER_FOOTER_Y, "legacy_confirm_slot$slotNumber")
        waitSafe(1.8)

        // Guest picks pop a "Confirmation / Borrow this Legacy?" dialog right after Confirm.
        // Detect via the green Confirmation header (270, 610) + green OK button (650, 1252)
        // so OCR returning partial text like "5/5" never skips clicking OK.
        val postConfirm = iu.getSourceBitmap()
        val hasConfirmHeader = isBitmapGreenLit(postConfirm, 270, 610)
        val hasConfirmOk = isBitmapGreenLit(postConfirm, 650, 1252)
        if (hasConfirmHeader && hasConfirmOk) {
            val dlgText =
                iu
                    .performOCROnRegion(
                        postConfirm,
                        100,
                        660,
                        880,
                        480,
                        useThreshold = false,
                        useGrayscale = true,
                        scale = 1.0,
                        ocrEngine = "mlkit",
                        debugName = "legacy_guest_borrow_confirm",
                    ).lowercase()
            if (dlgText.contains("carat")) {
                MessageLog.e(TAG, "[LEGACY] Refusing guest borrow dialog mentioning Carats: '$dlgText'")
                return false
            }
            MessageLog.i(TAG, "[LEGACY] Confirming guest borrow dialog (OK) for slot $slotNumber (ocr='$dlgText')...")
            if (!ButtonOk.click(iu)) {
                CoordinateTap.tap(
                    gestureUtils,
                    LegacyParentPicker.GUEST_BORROW_OK_X,
                    LegacyParentPicker.GUEST_BORROW_OK_Y,
                    "legacy_guest_borrow_ok",
                )
            }
            waitSafe(1.8)
        }
        return true
    }

    private fun readVisibleLegacyRatingCells(bitmap: android.graphics.Bitmap): List<LegacyGridCell> {
        val lumaAt: (Int, Int) -> Int = { x, y ->
            val px = bitmap.getPixel(x, y)
            (((px shr 16) and 0xFF) * 77 + ((px shr 8) and 0xFF) * 150 + (px and 0xFF) * 29) shr 8
        }
        val pillYs =
            LegacyParentPicker.findRatingPillCenterYs(
                width = bitmap.width,
                height = bitmap.height,
                lumaAt = lumaAt,
            )
        val out = mutableListOf<LegacyGridCell>()
        for (pillY in pillYs) {
            // Skip rows whose rating pill sits behind the floating bottom sort bar.
            if (pillY > LegacyParentPicker.GRID_SAFE_BOTTOM_Y - 8) continue
            val portraitY = pillY - LegacyParentPicker.PILL_TO_PORTRAIT_DY
            for (cx in LegacyParentPicker.GRID_COL_X) {
                if (!LegacyParentPicker.hasRatingPillAt(bitmap.width, bitmap.height, lumaAt, cx, pillY)) continue
                val x0 = (cx - LegacyParentPicker.PILL_HALF_W).coerceAtLeast(0)
                val y0 = (pillY - LegacyParentPicker.PILL_HALF_H).coerceAtLeast(0)
                val w = (LegacyParentPicker.PILL_HALF_W * 2).coerceAtMost(bitmap.width - x0)
                val h = (LegacyParentPicker.PILL_HALF_H * 2).coerceAtMost(bitmap.height - y0)
                if (w < 20 || h < 12) continue
                val raw =
                    iu.performOCROnRegion(
                        bitmap,
                        x0,
                        y0,
                        w,
                        h,
                        useThreshold = true,
                        useGrayscale = true,
                        scale = 2.0,
                        ocrEngine = "tesseract_digits",
                        debugName = "legacy_pill_${cx}_$pillY",
                    )
                val score =
                    LegacyParentPicker.parseRatingScore(raw)
                        ?: LegacyParentPicker.parseRatingScore(
                            iu.performOCROnRegion(
                                bitmap,
                                x0,
                                y0,
                                w,
                                h,
                                useThreshold = false,
                                useGrayscale = false,
                                scale = 2.0,
                                ocrEngine = "mlkit",
                                debugName = "legacy_pill_mlkit_${cx}_$pillY",
                            ),
                        )
                        ?: continue
                val state =
                    if (hasRedBlockedBanner(bitmap, cx, portraitY)) {
                        LegacyCardState.BLOCKED
                    } else {
                        LegacyCardState.SELECTABLE
                    }
                out += LegacyGridCell(score = score, cx = cx, pillCy = pillY, portraitCy = portraitY, state = state)
            }
        }
        return out
    }

    private fun scrollLegacyGrid(scrollDownList: Boolean, dragPx: Int, durationMs: Long) {
        val clamped = dragPx.coerceIn(110, 560).toFloat()
        val x = 540f
        if (scrollDownList) {
            val startY = 1410f
            val endY = (startY - clamped).coerceAtLeast(850f)
            OwnUiForeground.waitForGame()
            gestureUtils.swipeCanonical(x, startY, x, endY, duration = durationMs)
        } else {
            val startY = 1090f
            val endY = (startY + clamped).coerceAtMost(1550f)
            OwnUiForeground.waitForGame()
            gestureUtils.swipeCanonical(x, startY, x, endY, duration = durationMs)
        }
    }

    private fun isBitmapGreenLit(bitmap: android.graphics.Bitmap, cx: Int, cy: Int): Boolean =
        LegacyParentPicker.isGreenLit(
            width = bitmap.width,
            height = bitmap.height,
            rgbAt = { x, y ->
                val px = bitmap.getPixel(x, y)
                Triple((px shr 16) and 0xFF, (px shr 8) and 0xFF, px and 0xFF)
            },
            cx = cx,
            cy = cy,
        )

    private fun hasRedBlockedBanner(bitmap: android.graphics.Bitmap, cx: Int, portraitCy: Int): Boolean =
        LegacyParentPicker.hasRedBlockedBanner(
            width = bitmap.width,
            height = bitmap.height,
            rgbAt = { x, y ->
                val px = bitmap.getPixel(x, y)
                Triple((px shr 16) and 0xFF, (px shr 8) and 0xFF, px and 0xFF)
            },
            cx = cx,
            portraitCy = portraitCy,
        )

    private fun isEmptyGridTile(bitmap: android.graphics.Bitmap, cx: Int, cy: Int): Boolean {
        val x0 = (cx - 45).coerceAtLeast(0)
        val x1 = (cx + 45).coerceAtMost(bitmap.width - 1)
        val y0 = (cy - 45).coerceAtLeast(0)
        val y1 = (cy + 45).coerceAtMost(bitmap.height - 1)
        var nonWhite = 0
        var total = 0
        for (y in y0..y1 step 6) {
            for (x in x0..x1 step 6) {
                val px = bitmap.getPixel(x, y)
                val r = (px shr 16) and 0xFF
                val g = (px shr 8) and 0xFF
                val b = px and 0xFF
                total++
                if (r < 238 || g < 238 || b < 238) nonWhite++
            }
        }
        return total > 0 && nonWhite * 100 < total * 12
    }

    // Populated-summary anchors for the passive lineage capture, calibrated on 1080x1920 (the
    // resolution the LegacySparkProbes geometry is measured for). Coordinate taps, like the spark
    // reroll flow's, because these controls have no template.
    private val lineageSparksButtonX = 935.0
    private val lineageSparksButtonY = 1615.0
    private val lineageCloseButtonX = 538.0
    private val lineageCloseButtonY = 1774.0

    /**
     * Passive lineage telemetry capture on the populated Legacy Select summary (Auto-Select done,
     * before Next). Opens the reversible "Sparks" view, reads the six ancestors (both parents and
     * all four grandparents) with their factor sets across a bounded scroll, returns to Legacy
     * Select, and appends one lineage_selected record correlated to the launch about to start.
     *
     * Strictly observational: it never touches the selected parents, never clicks Change, and never
     * gates the launch. The caller wraps this in a try that continues to Next on any failure; the
     * internal recovery here (return to Legacy Select) is best-effort on top of that. Bounded: at
     * most [maxScrolls] swipes, and the accumulator stops once six ancestors are captured or two
     * consecutive frames add nothing.
     */
    private fun captureLineageTelemetry() {
        val maxScrolls = 12
        val scrollX = 540f
        val scrollFromY = 1400f
        // Advance ~6 rows per swipe so consecutive frames overlap by half a screen: a block clipped
        // at one frame's bottom is read whole from the next, never skipped.
        val scrollToY = scrollFromY - 124f * 6

        val launchTxId = LaunchTransactionGate.pending?.id
        val scenario = SettingsHelper.getStringSetting("general", "scenario").ifBlank { "unknown" }
        val trainee = singleRunTraineeTarget.ifBlank { "unknown" }
        val guestsIncluded = SettingsHelper.getBooleanSetting("runQueue", "enableLegacyIncludeGuests", false)

        MessageLog.i(TAG, "[LINEAGE] Opening the Legacy Sparks view for passive capture (launchTx=${launchTxId ?: "none"}).")
        CoordinateTap.tap(gestureUtils, lineageSparksButtonX, lineageSparksButtonY, "legacy_sparks_open")
        waitSafe(1.5)

        var bitmap = iu.getSourceBitmap()
        var rows = readLegacySparkRows(SparkPixelSampler { x, y -> bitmap.getPixel(x, y) }, bitmap.height)
        if (rows.none { it.kind == SparkRowKind.STAT }) {
            MessageLog.w(TAG, "[LINEAGE] The Sparks view did not open (no factor rows found); skipping capture.")
            return
        }

        var interrupted = false
        try {
            val accumulator = LegacyLineageAccumulator()
            val observed = mutableListOf<LineageAncestorObservation>()
            var scrolls = 0
            while (true) {
                val alreadyHave = accumulator.ancestors.size
                accumulator.offerFrame(rows)
                val nowHave = accumulator.ancestors
                for (i in alreadyHave until nowHave.size) {
                    observed.add(ocrLineageAncestorBlock(bitmap, nowHave[i]))
                }
                if (accumulator.complete || accumulator.stalledRounds >= 2 || scrolls >= maxScrolls) break
                OwnUiForeground.waitForGame()
                gestureUtils.swipeCanonical(scrollX, scrollFromY, scrollX, scrollToY, duration = 900L)
                scrolls++
                waitSafe(0.9)
                bitmap = iu.getSourceBitmap()
                rows = readLegacySparkRows(SparkPixelSampler { x, y -> bitmap.getPixel(x, y) }, bitmap.height)
            }

            val event =
                assembleLineageEvent(
                    launchTransactionId = launchTxId,
                    ts = System.currentTimeMillis(),
                    scenario = scenario,
                    trainee = trainee,
                    overallAffinity = null,
                    guestsIncluded = guestsIncluded,
                    observedAncestors = observed,
                    factorDomain = com.steve1316.uma_android_automation.utils.VeteranFactorDomain.loadFromAssets(context),
                )
            MessageLog.i(
                TAG,
                "[LINEAGE] Captured ${event.ancestors.size}/$LEGACY_EXPECTED_ANCESTORS ancestors, status=${event.captureStatus} after $scrolls scroll(s).",
            )
            OutcomeCorpus.append(context, serializeLineageEvent(event), OutcomeCorpus.LINEAGE_PATH)
        } catch (e: InterruptedException) {
            interrupted = true
            throw e
        } finally {
            if (!interrupted) {
                try {
                    returnFromLegacySparksView(sparksViewProvenOpen = true)
                } catch (e: InterruptedException) {
                    throw e
                } catch (e: Exception) {
                    MessageLog.w(TAG, "[LINEAGE] Returning from Sparks view failed after capture; re-detecting screen. $e")
                }
            }
        }
    }

    /** OCR each factor-row name of one accepted ancestor block against [bitmap], pairing it with the
     * pixel-classified kind and stars. An unreadable name stays as empty evidence, never dropped. */
    internal fun ocrLineageAncestorBlock(
        block: LegacyAncestorBlock,
        readRegion: (IntArray) -> String,
    ): LineageAncestorObservation {
        val factors =
            block.rows.map { row ->
                val region = legacyNameOcrRegion(row.rowY)
                val name =
                    try {
                        readRegion(region).trim()
                    } catch (e: InterruptedException) {
                        throw e
                    } catch (_: Exception) {
                        ""
                    }
                LineageFactorObservation(row.kind, name, row.filledStars, row.ambiguousStars > 0, row.clipped)
            }
        return LineageAncestorObservation(portraitObserved = block.statRow?.portraitOnRail ?: false, factors = factors)
    }

    private fun ocrLineageAncestorBlock(bitmap: Bitmap, block: LegacyAncestorBlock): LineageAncestorObservation =
        ocrLineageAncestorBlock(block) { region ->
            iu.performOCROnRegion(bitmap, region[0], region[1], region[2], region[3], debugName = "legacy_factor")
        }

    private fun isLegacySelectVisible(bitmap: Bitmap = iu.getSourceBitmap()): Boolean =
        ButtonAutoSelect.check(iu, sourceBitmap = bitmap) || LabelLegacySelectTitle.check(iu, sourceBitmap = bitmap)

    /** Best-effort return from the Sparks view to Legacy Select. Only taps Close when the Sparks
     * view was proven open and Legacy Select is not already visible, because (538, 1774) lands on
     * the Home tab when Legacy Select is on screen. */
    private fun returnFromLegacySparksView(sparksViewProvenOpen: Boolean): Boolean {
        var beforeBitmap: Bitmap? = null
        val returned =
            runLegacySparksCloseLoop(
                sparksViewProvenOpen = sparksViewProvenOpen,
                isLegacySelectVisible = {
                    val bmp = iu.getSourceBitmap()
                    beforeBitmap = bmp
                    isLegacySelectVisible(bmp)
                },
                isStillInSparks = {
                    val bmp = beforeBitmap ?: iu.getSourceBitmap()
                    readLegacySparkRows(SparkPixelSampler { x, y -> bmp.getPixel(x, y) }, bmp.height).isNotEmpty()
                },
                clickCloseButton = {
                    val bmp = beforeBitmap ?: iu.getSourceBitmap()
                    ButtonClose.click(iu, sourceBitmap = bmp)
                },
                tapFixedClose = {
                    CoordinateTap.tap(gestureUtils, lineageCloseButtonX, lineageCloseButtonY, "legacy_sparks_close")
                },
                waitAfterTap = { waitSafe(1.2) },
            )
        if (!returned && sparksViewProvenOpen) {
            MessageLog.w(TAG, "[LINEAGE] Could not confirm return to Legacy Select after closing the Sparks view; the launch loop will re-detect the screen.")
        }
        return returned
    }

    private fun handlePreRunConfirmation(): TransitionResult {
        lastBorrowPostSelectionValidationResult?.let { return borrowPostSelectionValidationStopped(it) }

        if (GrandConcert.isGrandConcert(SettingsHelper.getStringSetting("general", "scenario")) &&
            !GrandConcert.supportsScreen(SharedData.displayWidth, SharedData.displayHeight)
        ) {
            MessageLog.e(TAG, "[NAV] [LAUNCH] ${GrandConcert.UNSUPPORTED_SCREEN_MESSAGE} Start Career not pressed.")
            return TransitionResult.Failed(
                reason = "${GrandConcert.UNSUPPORTED_SCREEN_MESSAGE} Start Career was not pressed, so nothing was spent.",
                transition = "PRE_RUN_CONFIRMATION -> CINEMATIC_INTRO",
                recommendedAction = "Pick another scenario's preset, or set the screen to 1080 pixels wide (FHD+ on a phone, 1080x1920 on an emulator).",
                reasonKey = "GRAND_CONCERT_SCREEN_UNSUPPORTED",
            )
        }

        // Positively verify Normal Career mode before the irreversible Start Career press. The
        // Final Confirmation screen has two tabs (Normal Career / Independent Training) and defaults to
        // the last-started mode, so "not Independent Training" is NOT "Normal Career". Read the selected
        // tab's green fill directly (asset-free; 100% separation on the Q1 fixtures). This dominates
        // every existing gate below and the Start tap: only NORMAL_CAREER_VERIFIED falls through.
        // Independent Training gets exactly one corrective tab tap, then a FRESH re-read; anything else
        // fails closed with a named reason.
        val modeResult = verifyNormalCareerMode()
        if (modeResult != null) return modeResult

        // Identity fail-closed: this is the final Start Career gate. A targeted single-run launch
        // that reached here without roster-verifying the trainee (both the roster screen and the
        // Legacy Select / Support Deck backstops skipped or misread) must STOP rather than press
        // Start Career on the game's sticky preselection. Verified single runs and rotation launches
        // are unaffected.
        if (SingleRunTraineeGate.mustFailClosed(singleRunTraineeTarget, singleRunTraineeSelectHandled)) {
            return TransitionResult.Failed(
                reason = "This launch expected trainee '$singleRunTraineeTarget' (applied preset) but Trainee Select was not verified before Start Career; the wrong trainee may be selected.",
                transition = "PRE_RUN_CONFIRMATION -> CINEMATIC_INTRO",
                recommendedAction = "Select the trainee manually in-game and start from the deck screen, or re-apply the intended preset and start again.",
            )
        }

        // Explicit-deck defense-in-depth (2026-08-13 wrong-deck incident). The required deck is
        // selected + verified on the Support Formation screen, which fails closed on a wrong/unknown
        // deck before this final Start Career. If the flow reached this screen without that
        // verification -- a skipped or misread deck screen, or a resume that landed here -- refuse
        // rather than start an unverified deck. Legacy launches (no required deck) are unaffected.
        val requiredDeck = requestedSupportDeckIndex
        if (requiredDeck != null && !(supportDeckPreBorrowVerified && supportDeckPostBorrowVerified)) {
            return TransitionResult.Failed(
                reason =
                    "Reached the final Start Career confirmation without a verified required " +
                        "Deck $requiredDeck (pre-borrow=$supportDeckPreBorrowVerified post-borrow=$supportDeckPostBorrowVerified); " +
                        "Start Career refused so no TP is spent on an unverified deck.",
                transition = "PRE_RUN_CONFIRMATION -> CINEMATIC_INTRO",
                recommendedAction = "Restart the queue from Home so the Support Formation screen selects and verifies Deck $requiredDeck; or set the required deck to 0 (off) in Run Queue settings.",
                reasonKey = "REQUIRED_DECK",
            )
        }

        // Structural gate on the FINAL Start Career tap (the actual career start / point of no return).
        // When Build-Aware Launch mode is on, this confirmation may only fire when the build-aware
        // transaction reached READY_TO_START_CAREER on the Support Formation this launch -- the same
        // canStartCareer predicate the first tap passed. A resume that lands here after a process restart
        // (lastBuildAwareLaunchResult null) or after a blocked transaction fails closed rather than
        // confirming a borrow the build-aware transaction never verified. Legacy launches (mode off) are
        // unaffected: the whole check is skipped.
        if (SettingsHelper.getBooleanSetting("runQueue", "enableBuildAwareLaunch", false)) {
            val gateState = lastBuildAwareLaunchResult?.state ?: LaunchTransactionState.LAUNCH_BLOCKED
            if (!BuildAwareLaunchGate.canStartCareer(gateState)) {
                return TransitionResult.Failed(
                    reason =
                        "Reached the final Start Career confirmation with Build-Aware Launch on but no authorized build-aware " +
                            "launch this session (state=$gateState); refusing to confirm a borrow the build-aware transaction did not verify.",
                    transition = "PRE_RUN_CONFIRMATION -> CINEMATIC_INTRO",
                    recommendedAction = "Restart the queue from the Support Formation so the build-aware transaction runs and verifies the borrow; or disable Build-Aware Launch.",
                )
            }
        }

        // Opt-in: tick "Event Boost (TP Usage x2)" before starting so careers earn double event
        // rewards (worth it during the Trackblazer event; the TP cost doubles, which the Max TP
        // restore covers). Runs before the Start Career tap so the boost is committed with the run.
        if (SettingsHelper.getBooleanSetting("runQueue", "enableEventBoost", false)) {
            tickEventBoostIfOff()
        }

        // The deck record for the career this tap starts, from what the Support Formation screen already gave.
        val launchDeck = buildLaunchDeckObservation(deckTypeCountsAtStart)

        MessageLog.i(TAG, "[NAV] Clicking 'Start Career!'...")
        if (isHardStopped()) return TransitionResult.Continue

        if (ButtonStartCareer.click(iu) || ButtonStartCareerOffset.click(iu) || ButtonStartCareerRight.click(iu)) {
            careerStartTapped = true
            onStartCareerTapped(
                clearPriorCareerState = { StartModule.clearPriorCareerInFlightState(context) },
                publishLaunchDeck = { publishLaunchDeckObservation(launchDeck) },
            )
            waitSafe(3.0)
            return handleSecondStartCareerConfirmation(
                checkSecondConfirmation = { ButtonStartCareer.check(iu) || ButtonStartCareerOffset.check(iu) || ButtonStartCareerRight.check(iu) },
                clickPrimary = { ButtonStartCareer.click(iu, isStopped = ::isHardStopped) },
                clickOffset = { ButtonStartCareerOffset.click(iu, isStopped = ::isHardStopped) },
                clickRight = { ButtonStartCareerRight.click(iu, isStopped = ::isHardStopped) },
                waitAfterSecondClick = { waitSafe(3.0) },
                isStopped = ::isHardStopped,
            )
        }

        return TransitionResult.Failed(
            reason = "PRE_RUN_CONFIRMATION detected (StartCareer matched) but click failed.",
            transition = "PRE_RUN_CONFIRMATION -> CINEMATIC_INTRO",
            recommendedAction = "Manually click 'Start Career!' and restart the queue.",
        )
    }

    /**
     * Handles an optional second "Start Career!" confirmation after the first tap.
     *
     * When all click templates miss (for example the first tap was already accepted and the
     * confirmation left the screen between check and click), leaves [careerStartTapped] intact
     * and [careerLaunchAccepted] false, returning [TransitionResult.Continue] so the next
     * detection tick observes whether the game entered loading/intro, showed TP Restore, or
     * stayed on confirmation.
     */
    internal fun handleSecondStartCareerConfirmation(
        checkSecondConfirmation: () -> Boolean,
        clickPrimary: () -> Boolean,
        clickOffset: () -> Boolean,
        clickRight: () -> Boolean,
        waitAfterSecondClick: () -> Unit,
        isStopped: () -> Boolean = ::isStopOrInterruptRequested,
        logInfo: (String) -> Unit = { MessageLog.i(TAG, it) },
        logWarn: (String) -> Unit = { MessageLog.w(TAG, it) },
    ): TransitionResult {
        if (isStopped()) return TransitionResult.Continue
        if (checkSecondConfirmation()) {
            if (isStopped()) return TransitionResult.Continue
            logInfo("[NAV] Second 'Start Career!' confirmation detected. Clicking...")
            // Short-circuit: if the primary template clicks the button successfully, do NOT
            // also fire the offset variant. Without this guard, the offset click lands on
            // whatever screen appeared after the first click (cinematic, dialog) and produces
            // an unintended early tap. Same rule down the chain: at most ONE click fires.
            val secondClicked = clickPrimary() || clickOffset() || clickRight()
            if (secondClicked) {
                waitAfterSecondClick()
            } else {
                logWarn("[NAV] Second 'Start Career!' confirmation click missed; continuing to re-detect screen state.")
            }
        }
        return TransitionResult.Continue
    }

    /**
     * Normal Career mode gate. Reads the Final Confirmation tab colour and returns null only when
     * the mode is NORMAL_CAREER_VERIFIED (the caller then proceeds through the existing gates to Start
     * Career). Independent Training gets exactly ONE corrective tap to the Normal Career tab followed
     * by a FRESH re-read -- the tap is never assumed to have worked. Every non-Normal outcome returns a
     * fail-closed [TransitionResult] and never reaches the Start Career press.
     */
    private fun verifyNormalCareerMode(): TransitionResult? {
        val initialMode = readFinalConfirmationMode()
        when (val decision = FinalConfirmationModeGate.decide(initialMode)) {
            is FinalConfirmationModeGate.Decision.Proceed -> {
                MessageLog.i(TAG, "[NAV] [LAUNCH] Final Confirmation mode = NORMAL_CAREER_VERIFIED.")
                return null
            }
            is FinalConfirmationModeGate.Decision.Refuse -> {
                MessageLog.w(TAG, "[NAV] [LAUNCH] Final Start Career refused: mode unverified ($initialMode).")
                return TransitionResult.Failed(
                    reason = decision.reason,
                    transition = "PRE_RUN_CONFIRMATION -> CINEMATIC_INTRO",
                    recommendedAction = "Open the Final Confirmation screen, select the Normal Career tab, and restart the queue.",
                    reasonKey = "FINAL_CONFIRMATION_MODE_UNVERIFIED",
                )
            }
            // Independent Training: fall through to the single corrective tab tap below.
            is FinalConfirmationModeGate.Decision.CorrectToNormalCareer -> Unit
        }

        MessageLog.w(TAG, "[NAV] [LAUNCH] Final Confirmation mode = INDEPENDENT_TRAINING_VERIFIED.")
        MessageLog.i(TAG, "[NAV] [LAUNCH] Final Confirmation mode switch requested (one corrective tap to the Normal Career tab).")
        CoordinateTap.tap(
            gestureUtils,
            FinalConfirmationTabGeometry.NORMAL_TAB_CLICK_X.toDouble(),
            gameY(FinalConfirmationTabGeometry.NORMAL_TAB_CLICK_Y.toDouble(), ScreenBand.DIALOG, CanonicalScreen.width, CanonicalScreen.height),
            "final_confirmation_normal_career_tab",
        )
        waitSafe(0.8)
        // Never trust the tap: re-read a FRESH capture and re-classify. decideAfterCorrection is
        // one-shot -- it never asks for another correction -- so there is no retry loop.
        val freshMode = readFinalConfirmationMode()
        return when (val decision = FinalConfirmationModeGate.decideAfterCorrection(freshMode)) {
            is FinalConfirmationModeGate.Decision.Proceed -> {
                MessageLog.i(TAG, "[NAV] [LAUNCH] Final Confirmation mode switch verified: NORMAL_CAREER_VERIFIED.")
                null
            }
            is FinalConfirmationModeGate.Decision.Refuse -> {
                MessageLog.w(TAG, "[NAV] [LAUNCH] Final Confirmation mode switch failed (fresh mode=$freshMode).")
                TransitionResult.Failed(
                    reason = decision.reason,
                    transition = "PRE_RUN_CONFIRMATION -> CINEMATIC_INTRO",
                    recommendedAction = "Open the Final Confirmation screen, select the Normal Career tab, and restart the queue.",
                    reasonKey = "FINAL_CONFIRMATION_MODE_UNVERIFIED",
                )
            }
            // Unreachable by construction (one-shot); fail closed rather than tap again.
            is FinalConfirmationModeGate.Decision.CorrectToNormalCareer ->
                TransitionResult.Failed(
                    reason = "Final Confirmation mode could not be corrected to Normal Career within one tap; Start Career refused.",
                    transition = "PRE_RUN_CONFIRMATION -> CINEMATIC_INTRO",
                    recommendedAction = "Open the Final Confirmation screen, select the Normal Career tab, and restart the queue.",
                    reasonKey = "FINAL_CONFIRMATION_MODE_UNVERIFIED",
                )
        }
    }

    /** Reads the current Final Confirmation mode from a FRESH screen capture. */
    private fun readFinalConfirmationMode(): FinalConfirmationMode {
        val bitmap = iu.getSourceBitmap()
        return classifyFinalConfirmationMode(SparkPixelSampler { x, y -> bitmap.getPixel(x, y) }.onScreen(ScreenBand.DIALOG, bitmap.width, bitmap.height))
    }

    /**
     * Ticks the "Event Boost (TP Usage x2)" checkbox on the Final Confirmation screen if it is OFF.
     * The dim OFF-state bar is the anchor; the checkbox sits a fixed offset to its left. A no-op when
     * the bar isn't matched (already ticked, or not offered): this cannot tell which.
     */
    private fun tickEventBoostIfOff() {
        val (barLocation, _) = LabelEventBoostOff.find(iu)
        if (barLocation == null) {
            MessageLog.i(TAG, "[NAV] Event Boost enabled but its bar was not matched on this screen, so the boost state was not checked and is left as it is.")
            return
        }
        // The bar template matches BOTH states - OFF (dim maroon) and ON (bright pink) differ only
        // in colour, which template matching normalises away. So read the checkbox colour to decide:
        // the ticked checkmark is green, the un-ticked one is grey.
        val cbX = (barLocation.x + EVENT_BOOST_CHECKBOX_DX).toInt()
        val cbY = (barLocation.y + EVENT_BOOST_CHECKBOX_DY).toInt()
        if (isCheckboxGreen(iu.getSourceBitmap(), cbX, cbY)) {
            MessageLog.i(TAG, "[NAV] Event Boost is already ticked. Leaving it on.")
            return
        }
        MessageLog.i(TAG, "[NAV] Event Boost is OFF. Ticking the checkbox to double event rewards (TP cost also doubles)...")
        CoordinateTap.tap(gestureUtils, barLocation.x + EVENT_BOOST_CHECKBOX_DX, barLocation.y + EVENT_BOOST_CHECKBOX_DY, "event_boost_checkbox")
        waitSafe(0.8)
        // Verify the tick landed by re-reading the checkbox colour (a fresh capture - the state changed).
        if (isCheckboxGreen(iu.getSourceBitmap(), cbX, cbY)) {
            MessageLog.i(TAG, "[NAV] Event Boost ticked.")
        } else {
            MessageLog.w(TAG, "[NAV] Tapped the Event Boost checkbox but it still reads grey; the tap may have missed.")
        }
    }

    /**
     * Reads the Event Boost checkbox to tell ticked (green checkmark) from un-ticked (grey). Counts
     * pixels in a small box around the checkbox center where green clearly dominates red and blue;
     * the green checkmark yields hundreds, the grey checkmark yields ~zero (measured 565 vs 0).
     */
    private fun isCheckboxGreen(bitmap: android.graphics.Bitmap, cx: Int, cy: Int): Boolean {
        val half = EVENT_BOOST_CHECKBOX_SAMPLE_HALF
        val x0 = (cx - half).coerceAtLeast(0)
        val y0 = (cy - half).coerceAtLeast(0)
        val x1 = (cx + half).coerceAtMost(bitmap.width - 1)
        val y1 = (cy + half).coerceAtMost(bitmap.height - 1)
        var greenDominant = 0
        var y = y0
        while (y <= y1) {
            var x = x0
            while (x <= x1) {
                val p = bitmap.getPixel(x, y)
                val r = android.graphics.Color.red(p)
                val g = android.graphics.Color.green(p)
                val b = android.graphics.Color.blue(p)
                if (g - maxOf(r, b) > EVENT_BOOST_GREEN_DOMINANCE) greenDominant++
                x++
            }
            y++
        }
        return greenDominant >= EVENT_BOOST_ON_GREEN_PIXELS
    }

    /**
     * CINEMATIC_INTRO: Detected via ButtonSkipCinematic (>> fast-forward) or ButtonSkip.
     * Clicking the >> button skips the cinematic directly.
     *
     * Detection: ButtonSkipCinematic or ButtonSkip template match.
     * Transition: ButtonSkipCinematic.click() or ButtonSkip.click(), plus optional confirmation dialog.
     */
    private fun handleCinematicIntro(): TransitionResult {
        // The skip's own confirmation leaves the dimmed skip button matching behind it, so it must be answered before any skip tap.
        if (pressSceneSkipConfirmation()) return TransitionResult.Continue
        MessageLog.i(TAG, "[NAV] Cinematic detected. Attempting to skip...")

        // Try the >> fast-forward button first (directly skips the cinematic).
        if (ButtonSkipCinematic.click(iu)) {
            MessageLog.i(TAG, "[NAV] Clicked cinematic skip (>>) button.")
            waitSafe(3.0)
            // Handle any confirmation dialog that may appear.
            if (pressSceneSkipConfirmation()) {
                return TransitionResult.Continue
            } else if (handleQuickModeDialogIfPresent()) {
                return TransitionResult.Continue
            } else if (ButtonConfirm.check(iu)) {
                // Re-check Quick Mode right before tapping Confirm in case the dialog finished
                // drawing between the initial post-skip probe and ButtonConfirm.check(iu).
                if (handleQuickModeDialogIfPresent()) {
                    return TransitionResult.Continue
                }
                ButtonConfirm.click(iu)
                waitSafe(2.0)
            }
            return TransitionResult.Continue
        }

        // Fall back to the text-based Skip button if the >> button wasn't found.
        if (ButtonSkip.click(iu)) {
            MessageLog.i(TAG, "[NAV] Clicked text Skip button.")
            waitSafe(2.0)
            if (pressSceneSkipConfirmation()) {
                return TransitionResult.Continue
            } else if (handleQuickModeDialogIfPresent()) {
                return TransitionResult.Continue
            } else if (ButtonConfirm.check(iu)) {
                if (handleQuickModeDialogIfPresent()) {
                    return TransitionResult.Continue
                }
                ButtonConfirm.click(iu)
                waitSafe(2.0)
            }
            return TransitionResult.Continue
        }

        // The cinematic can end between detection and this click's fresh capture; look again, the stuck limit still bounds it.
        MessageLog.i(TAG, "[NAV] Neither skip button is on screen any more; detecting the screen again.")
        return TransitionResult.Continue
    }

    /**
     * Answers "Would you like to skip this scene?" (the game asks by default on a fresh install). Its Skip has no template:
     * the dialog is found by its Cancel and "Do not show again" templates, Skip is Cancel's mirror across the centre, and
     * its label is read before the tap. "Do not show again" is left as the player set it.
     */
    private fun pressSceneSkipConfirmation(): Boolean {
        val bitmap = iu.getSourceBitmap()
        if (!CheckboxDoNotShowAgain.check(iu, sourceBitmap = bitmap)) return false
        val cancel = ButtonCancel.findImageWithBitmap(iu, bitmap, null, null) ?: return false
        val skipX = bitmap.width - cancel.x
        val label =
            iu.performOCROnRegion(
                bitmap,
                (skipX - 150).toInt().coerceAtLeast(0),
                (cancel.y - 35).toInt().coerceAtLeast(0),
                300,
                70,
                useThreshold = false,
                useGrayscale = false,
                scale = 2.0,
                debugName = "scene_skip_confirm_label",
            )
        if (!label.uppercase().contains("SKIP")) return false
        MessageLog.i(TAG, "[NAV] Skip-scene confirmation is up; pressing its Skip.")
        CoordinateTap.tap(gestureUtils, skipX, cancel.y, "scene_skip_confirm")
        waitSafe(2.0)
        return true
    }

    /**
     * TAP_TO_CONTINUE: an in-career screen that shows a Skip pill but is NOT the launch Quick Mode
     * prompt - a scenario-event cutscene, goal intro, or race intro ("Start!/TAP"). These advance on
     * a tap to the screen BODY, not the Skip pill (tapping the pill only toggles it).
     * Uses the proven (0.5, 0.677) = (540,1300 on 1080x1920) coordinate from Campaign's in-career
     * recovery. navigate() exempts this state from the per-state stuck-limit and gives it a bounded
     * counter + force-rebind, so a multi-line cutscene advances frame by frame without bailing.
     */
    private fun handleTapToContinue(): TransitionResult {
        val bitmap = iu.getSourceBitmap()
        // A resumed career can sit on an event whose choices are showing, and the body tap lands on
        // choice 2 (2026-09-29). The campaign's event handler picks the preset's choice instead.
        // The Quick Mode Settings dialog's rows carry the same glyph and are not an event.
        if (!finalizeToHomeMode && (resumeInProgressCareerMode || careerInFlightMode || careerResumed) && IconTrainingEventHorseshoe.check(iu, sourceBitmap = bitmap) &&
            !quickModeDialogPresent(SparkPixelSampler { x, y -> bitmap.getPixel(x, y) }.onScreen(ScreenBand.DIALOG, bitmap.width, bitmap.height))
        ) {
            MessageLog.i(TAG, "[NAV] Event choices are showing; handing the career to the campaign to pick one.")
            return TransitionResult.Success
        }
        MessageLog.i(TAG, "[NAV] TAP_TO_CONTINUE: body-tapping to advance the in-career screen.")
        CoordinateTap.tap(gestureUtils, (bitmap.width * 0.5).toDouble(), (bitmap.height * 0.677).toDouble(), "tap_to_continue_advance")
        waitSafe(0.8)
        return TransitionResult.Continue
    }

    /**
     * QUICK_MODE_PROMPT: The Quick Mode Settings dialog appears after starting a career.
     * Handles two things:
     * 1. Click Confirm on the Quick Mode Settings dialog (if visible).
     * 2. Click "Skip Off" button twice to enable "Skip >>" (fast-forward all events).
     *
     * Detection: a visible persistent Skip pill (skip_off / skip_on template, then the pill-band
     * OCR fallback) on a call that is launching a career.
     * Transition: two coordinate taps on the Skip pill, then the Quick Mode dialog's own selection
     * and Confirm taps.
     */
    private fun handleQuickModePrompt(): TransitionResult {
        MessageLog.i(TAG, "[NAV] Quick Mode / Skip toggle screen detected.")

        // Reached only on a launch call whose skip has NOT been maxed yet: detectScreenState routes a
        // skip pill here only while isLaunchQuickModePrompt holds (once maxed, and on every career
        // resume, skip pills become TAP_TO_CONTINUE). So max skip, then confirm.

        // Tap the Skip button position twice to cycle Skip Off → Skip > → Skip >>, but only from a
        // pill that reads Off: any other state is the player's own mode (see launchTapsSkipPill). The
        // game resets the pill to Off at every career start, so this normally taps; the re-read
        // confirms the pill left Off, and if it did not, the career's first main or event screen
        // tries once more (Campaign.setFastSkipIfOff).
        val bitmap = iu.getSourceBitmap()
        val pillState = readSkipPill(bitmap)
        val tapX = bitmap.width * SKIP_PILL_CENTRE_X_FRACTION
        val tapY = gameY(1920 * SKIP_PILL_CENTRE_Y_FRACTION, ScreenBand.BOTTOM, bitmap.width, bitmap.height)
        val outcome =
            InCareerSkipFix().attempt(
                pillState,
                tapPillTwice = {
                    MessageLog.i(TAG, "[NAV] Skip pill reads Off; tapping it twice at ($tapX, $tapY) to set it to fast.")
                    CoordinateTap.tap(gestureUtils, tapX, tapY, "skip_toggle_tap_1")
                    waitSafe(0.6)
                    CoordinateTap.tap(gestureUtils, tapX, tapY, "skip_toggle_tap_2")
                    waitSafe(0.6)
                },
                reRead = { readSkipPill(iu.getSourceBitmap()) },
            )
        when (outcome) {
            SkipFixOutcome.NOT_OFF -> MessageLog.i(TAG, "[NAV] Skip pill reads ${pillState.name}, not Off; leaving the player's Skip mode as it is.")
            SkipFixOutcome.LEFT_OFF -> MessageLog.i(TAG, "[NAV] Skip pill set to fast.")
            SkipFixOutcome.GIVING_UP -> MessageLog.w(TAG, "[NAV] Skip pill still reads Off after two taps; the career's first main or event screen tries once more.")
            SkipFixOutcome.GAVE_UP_EARLIER -> {}
        }

        skipToggleAlreadyDone = true

        // Apply the configured Quick Mode choice when the settings dialog reads as itself. The
        // old behavior was a blind Confirm, which silently locked in whatever row the game
        // remembered; the planner selects the configured row and verifies the radio moved before
        // confirming. The blind Confirm remains as the fallback for the non-dialog variants of
        // this screen.
        if (!handleQuickModeDialogIfPresent() && ButtonConfirm.check(iu)) {
            MessageLog.i(TAG, "[NAV] Clicking Confirm on Quick Mode Settings dialog...")
            ButtonConfirm.click(iu)
            waitSafe(2.0)
        }

        return TransitionResult.Continue
    }

    /**
     * If the Quick Mode Settings dialog is currently visible, selects the configured option,
     * verifies the radio moved, and confirms it. Returns true whenever the Quick Mode dialog was
     * detected (including on a verify miss or hand-off, so callers never fall through to a blind
     * Confirm tap), and false when a different dialog or screen is up.
     */
    private fun handleQuickModeDialogIfPresent(): Boolean {
        val dialogBitmap = iu.getSourceBitmap()
        val dialogSampler = SparkPixelSampler { x, y -> dialogBitmap.getPixel(x, y) }.onScreen(ScreenBand.DIALOG, dialogBitmap.width, dialogBitmap.height)
        val dialogWidth = dialogBitmap.width
        val dialogHeight = dialogBitmap.height
        val configured = SettingsHelper.getStringSetting("scenarioOverrides", "grandConcertQuickMode", "dont_use")
        var firstRead = true
        val outcome =
            executeQuickModeDialogIfPresent(
                dialogPresent = quickModeDialogPresent(dialogSampler),
                configuredOption = configured,
                readSelectedIndex = {
                    if (firstRead) {
                        firstRead = false
                        quickModeSelectedIndex(dialogSampler)
                    } else {
                        val verifyBitmap = iu.getSourceBitmap()
                        quickModeSelectedIndex(SparkPixelSampler { x, y -> verifyBitmap.getPixel(x, y) }.onScreen(ScreenBand.DIALOG, verifyBitmap.width, verifyBitmap.height))
                    }
                },
                tapRadioRow = { rowIndex ->
                    CoordinateTap.tap(
                        gestureUtils,
                        QuickModeGeometry.RADIO_X.toDouble(),
                        gameY(QuickModeGeometry.ROW_YS[rowIndex].toDouble(), ScreenBand.DIALOG, dialogWidth, dialogHeight),
                        "quickmode_select",
                    )
                    waitSafe(0.8)
                },
                tapConfirm = {
                    CoordinateTap.tap(
                        gestureUtils,
                        QuickModeGeometry.CONFIRM_X.toDouble(),
                        gameY(QuickModeGeometry.CONFIRM_Y.toDouble(), ScreenBand.DIALOG, dialogWidth, dialogHeight),
                        "quickmode_confirm",
                    )
                    waitSafe(2.0)
                },
                logInfo = { MessageLog.i(TAG, it) },
                logWarn = { MessageLog.w(TAG, it) },
            )
        return outcome != QuickModeDialogOutcome.NOT_QUICK_MODE_DIALOG
    }

    // ////////////////////////////////////////////////////////////////////////////
    // Diagnostics
    // ////////////////////////////////////////////////////////////////////////////

    /**
     * Captures a screenshot and saves it to the debug output directory.
     * Returns a descriptive filename string, or an empty string if capture failed.
     */
    private fun captureFailureScreenshot(tag: String): String {
        return try {
            val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val filename = "nav_failure_${tag}_$timestamp"
            iu.saveBitmap(filename = filename, fullRes = true)
            MessageLog.i(TAG, "[NAV] Failure screenshot saved: $filename.png")
            "$filename.png"
        } catch (e: Exception) {
            MessageLog.w(TAG, "[NAV] Failed to save failure screenshot: ${e.message}")
            ""
        }
    }

    /**
     * The scenario Scenario Select picks. In a rotation queue a live setting that drifted from the run's slot is the slot's scenario, re-applied
     * here so the rest of the launch reads the slot too. A failed re-apply still picks the slot's scenario: a cold-start or between-run launch
     * re-applies it again at run start; if that fails too, or in Game.start's own launch where run start already ran, the career-start slot
     * check stops on the mismatch.
     */
    private fun scenarioToLaunch(): String {
        val live = SettingsHelper.getStringSetting("general", "scenario")
        if (!SettingsHelper.getBooleanSetting("runQueue", "enableRunQueue", true) || !SettingsHelper.getBooleanSetting("runQueue", "enableTraineeRotation", false)) return live
        val slot = StartModule.liveRotationSlot()
        if (slot < 0) return live
        val slotScenario = SettingsHelper.getStringSetting("rot${slot}_general", "scenario", "")
        val target = scenarioForSlotLaunch(live, slotScenario)
        if (target == live) return live
        MessageLog.w(TAG, "[CONFIG_DRIFT] Scenario Select: the live scenario is \"$live\" but rotation slot #${slot + 1} plays $slotScenario. Re-applying the slot before picking.")
        if (!StartModule.applyRotationSnapshot(context, slot)) {
            MessageLog.e(TAG, "[ROTATION] Scenario Select: re-applying rotation slot #${slot + 1} failed; picking $slotScenario, the slot's scenario.")
        }
        return target
    }

    /**
     * SCENARIO_SELECT: pages the scenario carousel to the run's target scenario, then advances.
     *
     * The game opens this screen on whatever scenario was last played, so a same-scenario queue
     * passes with a single Next tap. A cross-scenario rotation pages the cyclic carousel
     * (URA Finale -> Unity Cup -> Trackblazer -> Grand Concert) with the right arrow until the
     * target scenario's logo shows. Bounded by [scenarioCarouselPageChecks], so a misread cannot loop.
     */
    private fun handleScenarioSelect(): TransitionResult {
        val target = scenarioToLaunch()
        // Every card the carousel can show, for naming the current page in the miss log.
        val carouselLogos =
            listOf(
                "URA Finale" to LabelScenarioSelectUra,
                "Unity Cup" to LabelScenarioSelectUnityCup,
                "Trackblazer" to LabelScenarioSelectTrackblazer,
                "Grand Concert" to LabelScenarioSelectGrandConcert,
                GrandmastersScenario.KEY to LabelScenarioSelectGrandmasters,
            )
        val targetLogo =
            when {
                target == "URA Finale" -> LabelScenarioSelectUra
                target == "Unity Cup" -> LabelScenarioSelectUnityCup
                target == "Trackblazer" -> LabelScenarioSelectTrackblazer
                // Matched through the scenario key rather than a literal, so the stored setting's
                // exact spelling cannot desync this from every other Grand Concert check.
                GrandConcertScenario.matches(target) -> LabelScenarioSelectGrandConcert
                GrandmastersScenario.matches(target) -> LabelScenarioSelectGrandmasters
                else ->
                    return TransitionResult.Failed(
                        reason = "Scenario Select reached with unsupported target scenario \"$target\".",
                        transition = "SCENARIO_SELECT -> TRAINEE_SETUP",
                        isRecoverable = false,
                        recommendedAction = "Select a career scenario (URA Finale, Unity Cup, Trackblazer, Grand Concert, or Grandmasters) in the app and restart the queue.",
                    )
            }

        val pageChecks = scenarioCarouselPageChecks(carouselLogos.size)
        repeat(pageChecks) { attempt ->
            if (!BotService.isRunning || StartModule.queueStopRequested) {
                return TransitionResult.Failed(
                    reason = "Bot stopped while paging the Scenario Select carousel.",
                    transition = "SCENARIO_SELECT -> TRAINEE_SETUP",
                )
            }
            // The card on screen by name, or null when no known logo matched.
            var showing: String? = null

            fun readStep(bitmap: Bitmap, settled: Boolean): ScenarioCarouselStep {
                val header = LabelScenarioSelectHeader.check(iu, sourceBitmap = bitmap)
                val onTarget = header && targetLogo.check(iu, sourceBitmap = bitmap)
                showing = if (header && !onTarget) carouselLogos.firstOrNull { (_, logo) -> logo.check(iu, sourceBitmap = bitmap) }?.first else null
                return scenarioCarouselStep(header, onTarget, showing != null, settled)
            }
            var bitmap = iu.getSourceBitmap()
            var step = readStep(bitmap, settled = false)
            if (step == ScenarioCarouselStep.WAIT) {
                waitSafe(1.5)
                bitmap = iu.getSourceBitmap()
                step = readStep(bitmap, settled = true)
            }
            if (step == ScenarioCarouselStep.REDETECT) {
                MessageLog.i(TAG, "[NAV] Scenario Select is no longer on screen; detecting the screen again before any carousel tap.")
                return TransitionResult.Continue
            }
            if (step == ScenarioCarouselStep.ADVANCE) {
                MessageLog.i(TAG, "[NAV] Scenario Select shows \"$target\". Advancing to trainee setup.")
                scenarioSelectAdvanced = true
                scenarioSelectPickedName = GrandConcertScenario.normalizeScenarioKey(target)
                if (ButtonNext.click(iu)) {
                    awaitScenarioSelectLeft()
                    return TransitionResult.Continue
                }
                // A running story event decorates this Next button with an "Event Underway" banner
                // across its top, which breaks the plain ButtonNext template match and halted the queue
                // here before any career could start (2026-08-19, Trainer Aptitude Test event). The
                // button's POSITION on this screen is fixed and we only reach this line with the target
                // scenario positively matched, so fall back to a coordinate tap on the button's green
                // centre - the same "tap what we cannot always detect" approach the carousel chevron
                // below already uses. y=0.85 is the clean green centre, clear of the top banner.
                MessageLog.w(TAG, "[NAV] Scenario Select Next template did not match (event banner over the button?). Tapping the fixed Next position.")
                CoordinateTap.tap(gestureUtils, bitmap.width * 0.5, gameY(1920 * 0.85, ScreenBand.BOTTOM, bitmap.width, bitmap.height), "scenario_select_next_fallback")
                awaitScenarioSelectLeft()
                return TransitionResult.Continue
            }
            // Name the card actually on screen, not just "not the target". A blind miss log hid a
            // swipe that paged two entries at a time for as long as the carousel had three cards;
            // with the page named, the alternation is obvious on the first two lines.
            MessageLog.i(
                TAG,
                "[NAV] Scenario Select shows \"${showing ?: "unrecognised"}\", wanted \"$target\" (page check ${attempt + 1}/$pageChecks). " +
                    "Swiping the carousel to the next scenario.",
            )
            // Tap the carousel's own right chevron rather than dragging the card. A drag has to land
            // between two thresholds that are not ours to control: wide and fast flings TWO cards,
            // narrow and slow falls under the paging threshold and springs back to the same card.
            // Both failure modes were observed live on 2026-07-26, in that order. The two-card fling
            // had been there all along and stayed invisible while the carousel held three scenarios,
            // because stepping by two around an odd cycle still visits every entry; Grand Concert made
            // it four and the queue alternated between URA Finale and Trackblazer forever.
            //
            // The chevron is the game's own paging control, so one tap is exactly one card with no
            // threshold to straddle. Its POSITION is fixed on this screen, which is all we need; the
            // earlier note about the chevron matching unreliably at ~0.55 was about DETECTING it as a
            // template, and we do not have to detect what we can simply tap.
            CoordinateTap.tap(gestureUtils, bitmap.width * 0.949, gameY(1920 * 0.458, ScreenBand.MIDDLE, bitmap.width, bitmap.height), "scenario_carousel_next")
            waitSafe(1.5)
        }
        return TransitionResult.Failed(
            reason = "Scenario Select never showed \"$target\" after paging the full carousel.",
            transition = "SCENARIO_SELECT -> TRAINEE_SETUP",
            recommendedAction = "Manually select the scenario in-game and restart the queue. If the scenario logos changed in a patch, recapture the scenario_select_* templates.",
            reasonKey = "SCENARIO_NOT_FOUND",
        )
    }

    /** After Next, waits for the Scenario Select header to go, so a slow advance gets no second Next on the screen that follows. */
    private fun awaitScenarioSelectLeft() {
        waitSafe(2.0)
        val deadline = SystemClock.elapsedRealtime() + SCENARIO_SELECT_LEAVE_WAIT_MS
        while (SystemClock.elapsedRealtime() < deadline && BotService.isRunning && !StartModule.queueStopRequested) {
            if (!LabelScenarioSelectHeader.check(iu, sourceBitmap = iu.getSourceBitmap())) return
            waitSafe(1.0)
        }
    }

    // ////////////////////////////////////////////////////////////////////////////
    // Utilities
    // ////////////////////////////////////////////////////////////////////////////

    /**
     * Waits for the specified number of seconds, checking if the bot is still running.
     * Ticks [Game.heartbeat] each iteration so the stall watchdog doesn't false-trigger
     * during navigator retry loops (which use their own sleep instead of [Game.wait]).
     */
    private fun waitSafe(seconds: Double) {
        val totalMs = (seconds * 1000).toLong()
        val checkInterval = 100L
        var remaining = totalMs
        while (remaining > 0) {
            if (!BotService.isRunning || StartModule.queueStopRequested) return
            Game.heartbeat()
            val sleep = minOf(checkInterval, remaining)
            Thread.sleep(sleep)
            remaining -= sleep
        }
    }
}
