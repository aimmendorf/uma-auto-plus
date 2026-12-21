package com.steve1316.uma_android_automation.bot.campaigns

import android.graphics.Bitmap
import android.util.Log
import com.steve1316.automation_library.utils.MessageLog
import com.steve1316.uma_android_automation.bot.Campaign
import com.steve1316.uma_android_automation.bot.DialogHandlerResult
import com.steve1316.uma_android_automation.bot.EnteredRace
import com.steve1316.uma_android_automation.bot.EnteredRacePath
import com.steve1316.uma_android_automation.bot.EnteredRaceResolution
import com.steve1316.uma_android_automation.bot.Game
import com.steve1316.uma_android_automation.bot.OwnUiForeground
import com.steve1316.uma_android_automation.components.ButtonNext
import com.steve1316.uma_android_automation.components.ButtonNextRaceEnd
import com.steve1316.uma_android_automation.components.ButtonSelectOpponent
import com.steve1316.uma_android_automation.components.ButtonSkip
import com.steve1316.uma_android_automation.components.ButtonUnityCupRace
import com.steve1316.uma_android_automation.components.ButtonUnityCupRaceFinal
import com.steve1316.uma_android_automation.components.ButtonUnityCupSeeAllRaceResults
import com.steve1316.uma_android_automation.components.ButtonUnityCupWatchMainRace
import com.steve1316.uma_android_automation.components.DialogInterface
import com.steve1316.uma_android_automation.components.IconDoubleCircle
import com.steve1316.uma_android_automation.components.IconGoalRibbon
import com.steve1316.uma_android_automation.components.IconRaceDayRibbon
import com.steve1316.uma_android_automation.components.IconSingleCircle
import com.steve1316.uma_android_automation.components.IconTrainingEventHorseshoe
import com.steve1316.uma_android_automation.components.IconUnityCupRaceEndLogo
import com.steve1316.uma_android_automation.components.IconUnityCupTutorialHeader
import com.steve1316.uma_android_automation.components.LabelUnityCupOpponentSelectionLaurel
import com.steve1316.uma_android_automation.utils.tapCanonical
import org.opencv.core.Point
import kotlin.math.abs

/**
 * Handles the Unity Cup scenario with scenario-specific logic and handling.
 *
 * @property game The [Game] instance for interacting with the game state.
 */
class UnityCup(game: Game) : Campaign(game) {
    /** Flag indicating if the tutorial has been disabled. */
    private var tutorialDisabled = false

    /** Tracks opponent selection, prediction fallback, and finals mode for one showdown cycle. */
    private val opponentSelection = UnityCupOpponentSelectionState()

    /**
     * Bounds consecutive Unity Cup showdown aborts so a stuck showdown screen escalates through
     * [Campaign]'s unknown-screen recovery instead of re-entering with fresh 2m/10m clocks forever.
     */
    private val showdownAbortGuard = UnityCupShowdownAbortGuard()

    // //////////////////////////////////////////////////////////////////////////////////////////////////
    // //////////////////////////////////////////////////////////////////////////////////////////////////

    override fun handleDialogs(dialog: DialogInterface?, args: Map<String, Any>): DialogHandlerResult {
        val result: DialogHandlerResult = super.handleDialogs(dialog, args)
        if (result !is DialogHandlerResult.Unhandled) {
            return result
        }

        when (result.dialog.name) {
            "auto_fill" -> {
                result.dialog.close(game.imageUtils)
            }

            "unity_cup_confirmation" -> {
                opponentSelection.handleConfirmationDialog(
                    analyzePrediction = ::analyzeOpponentRacePrediction,
                    confirmDialog = { result.dialog.ok(game.imageUtils) },
                    closeDialog = { result.dialog.close(game.imageUtils) },
                    onFallbackToBest = { bestIndex, bestScore ->
                        // None cleared the confident-win bar: race the best-scoring opponent (ties already resolved
                        // toward the easier one).
                        MessageLog.w(
                            TAG,
                            "[WARN] handleDialogs:: No opponent cleared the confident-win bar. Falling back to opponent #${bestIndex + 1} (best prediction score: $bestScore).",
                        )
                    },
                )
                game.wait(0.5)
                return DialogHandlerResult.Handled(result.dialog)
            }

            else -> {
                Log.w(TAG, "[WARN] handleDialogs:: Unknown dialog \"${result.dialog.name}\" detected so it will not be handled.")
                return DialogHandlerResult.Unhandled(result.dialog)
            }
        }
        game.wait(0.5)
        return DialogHandlerResult.Handled(result.dialog)
    }

    override fun handleTrainingEvent() {
        if (!tutorialDisabled) {
            tutorialDisabled =
                if (IconUnityCupTutorialHeader.check(game.imageUtils)) {
                    // If the tutorial is detected, select the second option to close it.
                    MessageLog.i(TAG, "\n[UNITY_CUP] Detected tutorial for Unity Cup. Closing it now...")
                    val trainingOptionLocations: ArrayList<Point> = IconTrainingEventHorseshoe.findAll(game.imageUtils)
                    if (trainingOptionLocations.size >= 2) {
                        OwnUiForeground.waitForGame()
                        game.gestureUtils.tapCanonical(trainingOptionLocations[1].x, trainingOptionLocations[1].y, IconTrainingEventHorseshoe.template.path)
                        true
                    } else {
                        // A partial render can match fewer than 2 horseshoes (indexing [1] crashed the run); stay
                        // un-dismissed and retry.
                        MessageLog.w(TAG, "[WARN] handleTrainingEvent:: Tutorial header detected but only ${trainingOptionLocations.size} option(s) found. Retrying next tick.")
                        false
                    }
                } else {
                    MessageLog.i(TAG, "\n[UNITY_CUP] Tutorial must have already been dismissed.")
                    super.handleTrainingEvent()
                    true
                }
        } else {
            super.handleTrainingEvent()
        }
    }

    override fun onMainScreenEntry() {
        super.onMainScreenEntry()
        showdownAbortGuard.reset()
    }

    override fun checkMandatoryRacePrepScreen(): Boolean {
        showdownAbortGuard.syncRestartAttempts(gameRestartAttemptsThisEpisode)
        if (showdownAbortGuard.isExhausted()) {
            val sourceBitmap = game.imageUtils.getSourceBitmap()
            val showdownVisible =
                ButtonUnityCupRace.check(game.imageUtils, sourceBitmap = sourceBitmap) ||
                    ButtonUnityCupRaceFinal.check(game.imageUtils, sourceBitmap = sourceBitmap)
            if (showdownVisible) return false
            if (IconRaceDayRibbon.check(game.imageUtils, sourceBitmap = sourceBitmap) ||
                IconGoalRibbon.check(game.imageUtils, sourceBitmap = sourceBitmap)
            ) {
                showdownAbortGuard.reset()
                mandatoryRacePrepAbortGuard.reset()
            }
        }
        return super.checkMandatoryRacePrepScreen()
    }

    override fun handleRaceEvents(isScheduledRace: Boolean): Boolean {
        if (ButtonUnityCupRace.check(game.imageUtils) || ButtonUnityCupRaceFinal.check(game.imageUtils)) {
            showdownAbortGuard.syncRestartAttempts(gameRestartAttemptsThisEpisode)
            if (showdownAbortGuard.isExhausted()) {
                MessageLog.w(TAG, "[WARN] handleRaceEvents:: Skipping Unity Cup showdown re-entry after repeated aborts so unknown-screen recovery can escalate.")
                return false
            }
            // Handle the Unity Cup race.
            MessageLog.i(TAG, "[UNITY_CUP] Will start the process for Unity Cup race handling.")
            // Record a non-catalog entered-race fact and report completion only when the showdown
            // actually finished; abort/timeout propagates false so Campaign does not advance the turn.
            val completed = handleRaceEventsUnityCup()
            if (completed) {
                recordEnteredRace(EnteredRace(date.day, EnteredRaceResolution.NON_CATALOG, EnteredRacePath.UNITY_CUP_SHOWDOWN))
            }
            return completed
        }

        // Fall back to the regular race handling logic.
        return super.handleRaceEvents(isScheduledRace)
    }

    override fun checkCampaignSpecificConditions(): Boolean {
        showdownAbortGuard.syncRestartAttempts(gameRestartAttemptsThisEpisode)
        if (showdownAbortGuard.isExhausted()) return false
        return handleRaceEventsUnityCup()
    }

    /**
     * Scores the selected opponent's prediction row (double circle = 2, single = 1) and records it against the running
     * best for the exhaustion fallback. Returns true when it clears [confidentWinPredictionScore].
     */
    private fun analyzeOpponentRacePrediction(): Boolean {
        val sourceBitmap = game.imageUtils.getSourceBitmap()
        // 0.85, not 0.8: true glyphs self-match at 0.98+, the double template scores ~0.79 on a bold single ring and
        // ring ornaments reach ~0.83.
        val doubleCircles = IconDoubleCircle.findAll(game.imageUtils, sourceBitmap = sourceBitmap, region = game.imageUtils.regionMiddle, confidence = 0.85)
        // The single template is the double's outer ring, so it can co-match on a double; singles within ~20px of a
        // double are the same slot and are dropped (real slots sit ~197px apart).
        var singleCircles =
            IconSingleCircle.findAll(game.imageUtils, sourceBitmap = sourceBitmap, region = game.imageUtils.regionMiddle, confidence = 0.85)
                .count { single -> doubleCircles.none { double -> abs(double.x - single.x) < 20 && abs(double.y - single.y) < 20 } }
        // The row has exactly five slots; clamp so a false-firing template cannot lower the win bar.
        if (doubleCircles.size + singleCircles > 5) {
            MessageLog.w(
                TAG,
                "[WARN] analyzeOpponentRacePrediction:: Implausible prediction counts (${doubleCircles.size} double + $singleCircles single > 5 slots). Clamping singles; check the single_circle template for false matches.",
            )
            singleCircles = (5 - doubleCircles.size).coerceAtLeast(0)
        }
        val score = doubleCircles.size * 2 + singleCircles
        val opponentNumber = opponentSelection.selectedOpponentIndex + 1

        return if (opponentSelection.recordPredictionScore(score)) {
            MessageLog.i(
                TAG,
                "[UNITY_CUP] Opponent #$opponentNumber predictions: ${doubleCircles.size} double + $singleCircles single = score $score; a confident win. Selecting it now...",
            )
            true
        } else {
            MessageLog.i(
                TAG,
                "[UNITY_CUP] Opponent #$opponentNumber predictions: ${doubleCircles.size} double + $singleCircles single = score $score; below the confident-win bar. Checking the next opponent.",
            )
            false
        }
    }

    /**
     * Handles the scenario-specific process for Unity Cup races.
     *
     * @return True if the race sequence was completed, false otherwise.
     */
    private fun handleRaceEventsUnityCup(): Boolean {
        MessageLog.i(TAG, "[UNITY_CUP] Starting process for handling the Unity Cup racing process.")

        // If none of these exist then we aren't in any Unity Cup screens at the moment. Abort.
        // The race-end logo (post-race standings) is part of the gate too: if a showdown call ever
        // returns before its Next-exit, the career loop re-enters here on the standings screen, and
        // without this the gate would reject it (no race-start button present) and strand the screen
        // as "unknown" until the 25-cycle career abort - the exact death seen on 2026-07-08.
        val entryBitmap: Bitmap = game.imageUtils.getSourceBitmap()
        val hasUnityCupRace = ButtonUnityCupRace.check(game.imageUtils, sourceBitmap = entryBitmap)
        val hasUnityCupFinal = ButtonUnityCupRaceFinal.check(game.imageUtils, sourceBitmap = entryBitmap)
        if (!isUnityCupShowdownEntry(
                unityCupRace = hasUnityCupRace,
                unityCupFinal = hasUnityCupFinal,
                selectOpponent = { ButtonSelectOpponent.check(game.imageUtils, sourceBitmap = entryBitmap) },
                opponentLaurel = { LabelUnityCupOpponentSelectionLaurel.check(game.imageUtils, sourceBitmap = entryBitmap) },
                seeAllResults = { ButtonUnityCupSeeAllRaceResults.check(game.imageUtils, sourceBitmap = entryBitmap) },
                watchMainRace = { ButtonUnityCupWatchMainRace.check(game.imageUtils, sourceBitmap = entryBitmap) },
                raceEndLogo = { IconUnityCupRaceEndLogo.check(game.imageUtils, sourceBitmap = entryBitmap) },
            )
        ) {
            return false
        }

        // Resuming directly onto a showdown screen bypasses handleMainScreen and
        // checkMandatoryRacePrepScreen; arm lobby re-entry and game relaunch here.
        markCareerScreenObserved()
        bHasCheckedDateThisTurn = false
        if ((enableStopBeforeFinals || enableStopAtDate) && !date.bIsFinaleSeason && (hasUnityCupRace || hasUnityCupFinal)) {
            updateDate(isOnMainScreen = false)
            checkConfiguredTurnStops(dateReadFresh = date.lastUpdateSucceeded)
        }

        // Exit-loop guard: a full showdown runs ~30s on the See-All skip path and longer when watched; a 30s cap once
        // timed out 0.1s before the Next button finished sliding in. 120s leaves margin and the stall watchdog still
        // backstops a true hang.
        val executionTimeThresholdMs = 120000 // 2 minutes.
        val maxTotalExecutionTimeMs = 600000L // 10 minutes cumulative cap across the whole showdown.
        var startTime = System.currentTimeMillis()
        var totalStartTime = startTime
        var mainRaceWindowRefreshed = false

        while (true) {
            // Check both the 2-minute step cap and the cumulative showdown cap before dialog and
            // button branches so a lingering control or repeated Watch -> Next -> Watch cycle can
            // never pin this loop indefinitely.
            if (System.currentTimeMillis() - startTime > executionTimeThresholdMs ||
                System.currentTimeMillis() - totalStartTime > maxTotalExecutionTimeMs
            ) {
                MessageLog.w(TAG, "[WARN] handleRaceEventsUnityCup:: Race event took too long to complete. Aborting...")
                // Clear selection state: recovery taps can reach the selection screen without the Race-button
                // reset, and a leftover bOverrideOpponentSelection would insta-OK the next showdown's first
                // opponent.
                resetOpponentSelection()
                showdownAbortGuard.recordAbort()
                return false
            }

            val sourceBitmap: Bitmap = game.imageUtils.getSourceBitmap()
            when {
                consumeUnityCupShowdownDialog(handleDialogs(), ::resetOpponentSelection) -> {}

                // Go to opponent selection screen.
                ButtonUnityCupRace.click(game.imageUtils, sourceBitmap = sourceBitmap) -> {
                    racing.logPlainRace("the Unity Cup showdown", null, 0, "the Unity Cup scenario schedules this team showdown")
                    resetOpponentSelection()
                    game.waitForLoading()
                }

                ButtonUnityCupRaceFinal.click(game.imageUtils, sourceBitmap = sourceBitmap) -> {
                    MessageLog.i(TAG, "[UNITY_CUP] Final race detected with Team Zenith.")
                    racing.logPlainRace("the Unity Cup final against Team Zenith", null, 0, "the Unity Cup scenario schedules this final")
                    opponentSelection.beginFinals()
                    game.waitForLoading()
                }

                // Handle opponent selection.
                ButtonSelectOpponent.check(game.imageUtils, sourceBitmap = sourceBitmap) -> {
                    val opponents: ArrayList<Point> = LabelUnityCupOpponentSelectionLaurel.findAll(game.imageUtils, sourceBitmap = sourceBitmap)
                    if (opponents.size != 3) {
                        MessageLog.e(TAG, "[ERROR] handleRaceEventsUnityCup:: Failed to detect all three opponents on opponent selection screen.")
                        resetOpponentSelection()
                        showdownAbortGuard.recordAbort()
                        return false
                    }
                    // findAll order is not guaranteed; index semantics are top-to-bottom.
                    opponents.sortBy { it.y }

                    val selectedIndex = opponentSelection.clampSelectedOpponent(opponents.lastIndex)
                    val opponent = opponents[selectedIndex]
                    OwnUiForeground.waitForGame()
                    game.gestureUtils.tapCanonical(opponent.x, opponent.y, LabelUnityCupOpponentSelectionLaurel.template.path)
                    // Tiny delay to allow the opponent selection click to register fully.
                    game.wait(0.1, skipWaitingForLoading = true)
                    MessageLog.i(TAG, "[UNITY_CUP] Selecting opponent #${selectedIndex + 1} at $opponent.")
                    ButtonSelectOpponent.click(game.imageUtils, sourceBitmap = sourceBitmap)
                    // Clicking SelectOpponent requires connect to server. Don't skip waiting for loading otherwise we might miss handling a dialog.
                    game.wait(game.dialogWaitDelay)
                }

                // If See All is locked or absent while Watch Main Race is visible, run the race manually.
                ButtonUnityCupSeeAllRaceResults.check(game.imageUtils, sourceBitmap = sourceBitmap) ||
                    ButtonUnityCupWatchMainRace.check(game.imageUtils, sourceBitmap = sourceBitmap) -> {
                    val seeAllMatched = ButtonUnityCupSeeAllRaceResults.check(game.imageUtils, sourceBitmap = sourceBitmap)
                    val seeAllDisabled = if (seeAllMatched) ButtonUnityCupSeeAllRaceResults.checkDisabled(game.imageUtils, sourceBitmap) else null
                    when (decideUnityCupMatchupAction(seeAllMatched = seeAllMatched, seeAllDisabled = seeAllDisabled, watchMainRaceMatched = !seeAllMatched)) {
                        // Manually run the race.
                        UnityCupMatchupAction.WATCH_MAIN_RACE -> {
                            MessageLog.d(TAG, "[DEBUG] handleRaceEventsUnityCup:: See All Race Results is locked or absent (seeAllMatched=$seeAllMatched). Manually running race...")
                            if (ButtonUnityCupWatchMainRace.click(game.imageUtils, sourceBitmap = sourceBitmap)) {
                                MessageLog.i(TAG, "[INFO] Clicked Watch Main Race button.")
                                game.waitForLoading()
                                if (!racing.runRaceWithRetries()) {
                                    MessageLog.w(TAG, "[WARN] handleRaceEventsUnityCup:: Main race did not complete cleanly. Exiting Unity Cup race loop...")
                                    resetOpponentSelection()
                                    showdownAbortGuard.recordAbort()
                                    return false
                                }
                                if (!mainRaceWindowRefreshed) {
                                    // Main race ran under its own 210 s budget; give post-race results cleanup one fresh window.
                                    startTime = System.currentTimeMillis()
                                    mainRaceWindowRefreshed = true
                                }
                            } else {
                                MessageLog.w(TAG, "[WARN] handleRaceEventsUnityCup:: Failed to click the Watch Main Race button.")
                                game.wait(0.5, skipWaitingForLoading = true)
                            }
                        }

                        // Skip the race.
                        UnityCupMatchupAction.SEE_ALL_RESULTS -> {
                            if (ButtonUnityCupSeeAllRaceResults.click(game.imageUtils, sourceBitmap = sourceBitmap)) {
                                MessageLog.i(TAG, "[INFO] Clicked the See All Race Results button to skip the race.")
                                game.waitForLoading()
                            } else {
                                MessageLog.w(TAG, "[WARN] handleRaceEventsUnityCup:: Failed to click the See All Race Results button.")
                                game.wait(0.5, skipWaitingForLoading = true)
                            }
                        }

                        // Shouldn't ever fail this since we already detected See All once.
                        UnityCupMatchupAction.YIELD_UNREADABLE,
                        UnityCupMatchupAction.NONE,
                        -> {
                            MessageLog.e(TAG, "[ERROR] handleRaceEventsUnityCup:: Detected See All Race Results button, but then failed to check its disabled state.")
                            game.wait(0.5, skipWaitingForLoading = true)
                        }
                    }
                }

                // This is our only natural exit point from this function.
                IconUnityCupRaceEndLogo.check(game.imageUtils, sourceBitmap = sourceBitmap) && ButtonNext.click(game.imageUtils, sourceBitmap = sourceBitmap) -> {
                    MessageLog.i(TAG, "[INFO] Race event completed.")
                    runCatching { racing.clearActiveRaceAttempt() }
                    resetOpponentSelection()
                    showdownAbortGuard.reset()
                    resetRaceScreenAbortGuards()
                    return true
                }

                ButtonNext.click(game.imageUtils, sourceBitmap = sourceBitmap) -> {}

                ButtonSkip.click(game.imageUtils, sourceBitmap = sourceBitmap) -> {}

                ButtonNextRaceEnd.click(game.imageUtils, sourceBitmap = sourceBitmap) -> {
                    runCatching { racing.clearActiveRaceAttempt() }
                    // Clicking this button triggers connection to server.
                    game.waitForLoading()
                }

                // Tap on the screen to skip past any intermediate screens. Time held for our own screen stays off the cap.
                else -> {
                    val heldMs = game.heldMsForOwnUi()
                    if (heldMs != null) startTime += heldMs else game.tap(350.0, 750.0, taps = 3)
                    if (heldMs != null) totalStartTime += heldMs
                }
            }
        }
    }

    private fun resetOpponentSelection() {
        opponentSelection.reset()
    }
}

internal enum class UnityCupConfirmationDecision {
    CONFIRM,
    CHECK_NEXT_OPPONENT,
    FALLBACK_TO_BEST,
}

/**
 * Tracks one Unity Cup showdown's opponent-selection cycle: current opponent index, best weighted
 * prediction score seen across the three candidates, one-shot fallback override, and finals mode.
 * Minimum weighted score (double circle = 2, single = 1, five slots) for a confident win is 6,
 * which admits strong-singles rows (2 doubles + 2 singles, 1 double + 4 singles) while rejecting
 * three singles (score 3). Reset when a showdown starts, aborts, or completes so a later showdown
 * entered directly on opponent selection never inherits a prior cycle's fallback override or index.
 */
internal class UnityCupOpponentSelectionState(
    val confidentWinPredictionScore: Int = 6,
) {
    var isFinals: Boolean = false
        private set
    var selectedOpponentIndex: Int = 0
        private set
    var overrideOpponentSelection: Boolean = false
        private set
    var bestPredictionScore: Int = -1
        private set
    var bestPredictionIndex: Int = 0
        private set

    fun beginFinals() {
        reset()
        isFinals = true
    }

    fun clampSelectedOpponent(maxIndex: Int): Int {
        selectedOpponentIndex = selectedOpponentIndex.coerceIn(0, maxIndex)
        return selectedOpponentIndex
    }

    fun recordPredictionScore(score: Int): Boolean {
        // Ties go to the later (easier) opponent; opponents are checked hardest-to-easiest.
        if (score >= bestPredictionScore) {
            bestPredictionScore = score
            bestPredictionIndex = selectedOpponentIndex
        }
        return score >= confidentWinPredictionScore
    }

    fun handleConfirmationDialog(
        analyzePrediction: () -> Boolean,
        confirmDialog: () -> Boolean,
        closeDialog: () -> Boolean,
        onFallbackToBest: (bestIndex: Int, bestScore: Int) -> Unit = { _, _ -> },
    ): UnityCupConfirmationDecision {
        if (isFinals) {
            confirmDialog()
            return UnityCupConfirmationDecision.CONFIRM
        }
        if (overrideOpponentSelection) {
            if (confirmDialog()) {
                overrideOpponentSelection = false
            }
            return UnityCupConfirmationDecision.CONFIRM
        }
        if (analyzePrediction()) {
            confirmDialog()
            return UnityCupConfirmationDecision.CONFIRM
        }
        return if (selectedOpponentIndex >= 2) {
            if (closeDialog()) {
                selectedOpponentIndex = bestPredictionIndex
                overrideOpponentSelection = true
                onFallbackToBest(bestPredictionIndex, bestPredictionScore)
            }
            UnityCupConfirmationDecision.FALLBACK_TO_BEST
        } else {
            if (closeDialog()) {
                selectedOpponentIndex++
            }
            UnityCupConfirmationDecision.CHECK_NEXT_OPPONENT
        }
    }

    fun reset() {
        isFinals = false
        selectedOpponentIndex = 0
        overrideOpponentSelection = false
        bestPredictionScore = -1
        bestPredictionIndex = 0
    }
}

/**
 * Bounds consecutive Unity Cup showdown aborts before yielding to [Campaign]'s unknown-screen
 * recovery ladder. After a game restart increments `gameRestartAttemptsThisEpisode`, grants one
 * fresh post-restart attempt before yielding back to recovery / stop.
 */
internal class UnityCupShowdownAbortGuard(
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
                // Grant one bounded post-restart attempt while staying one abort away from escalation.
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

internal enum class UnityCupMatchupAction {
    WATCH_MAIN_RACE,
    SEE_ALL_RESULTS,
    YIELD_UNREADABLE,
    NONE,
}

/**
 * Decides the matchup-screen action in Unity Cup showdowns. Readable enabled See All takes strict
 * priority to skip the race; disabled See All or a Watch-only screen (when darkened See All misses
 * template match) runs Watch Main Race instead of falling through to blind taps.
 */
internal fun decideUnityCupMatchupAction(
    seeAllMatched: Boolean,
    seeAllDisabled: Boolean?,
    watchMainRaceMatched: Boolean,
): UnityCupMatchupAction =
    when {
        seeAllMatched ->
            when (seeAllDisabled) {
                true -> UnityCupMatchupAction.WATCH_MAIN_RACE
                false -> UnityCupMatchupAction.SEE_ALL_RESULTS
                null -> UnityCupMatchupAction.YIELD_UNREADABLE
            }
        watchMainRaceMatched -> UnityCupMatchupAction.WATCH_MAIN_RACE
        else -> UnityCupMatchupAction.NONE
    }

/**
 * Pure entry gate for [UnityCup.handleRaceEventsUnityCup]. Requires the Unity Cup opponent
 * selection laurel alongside [ButtonSelectOpponent] so Team Trials' shared opponent-selection
 * screen cannot pass the gate or mark a career observed, while admitting post-showdown standings.
 */
internal fun isUnityCupShowdownEntry(
    unityCupRace: Boolean,
    unityCupFinal: Boolean,
    selectOpponent: () -> Boolean,
    opponentLaurel: () -> Boolean,
    seeAllResults: () -> Boolean,
    watchMainRace: () -> Boolean,
    raceEndLogo: () -> Boolean,
): Boolean =
    unityCupRace ||
        unityCupFinal ||
        (selectOpponent() && opponentLaurel()) ||
        seeAllResults() ||
        watchMainRace() ||
        raceEndLogo()

/**
 * Consumes one [DialogHandlerResult] inside [UnityCup.handleRaceEventsUnityCup]. Handled dialogs
 * take the loop branch; recognized unhandled dialogs reset selection state and escalate with the
 * same [IllegalStateException] as [com.steve1316.uma_android_automation.bot.Task.tryHandleAllDialogs]
 * before the loop can fall through to blind taps; [DialogHandlerResult.NoDialogDetected] returns
 * false so button checks run.
 */
internal fun consumeUnityCupShowdownDialog(
    result: DialogHandlerResult,
    onUnhandled: () -> Unit,
): Boolean =
    when (result) {
        is DialogHandlerResult.Handled -> true
        is DialogHandlerResult.Unhandled -> {
            onUnhandled()
            throw IllegalStateException("Unhandled dialog: ${result.dialog.name}")
        }
        is DialogHandlerResult.Deferred,
        DialogHandlerResult.NoDialogDetected,
        -> false
    }
