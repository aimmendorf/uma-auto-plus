package com.steve1316.uma_android_automation.bot

import com.steve1316.uma_android_automation.CareerLaunchNavigator
import com.steve1316.uma_android_automation.bot.campaigns.UnityCupConfirmationDecision
import com.steve1316.uma_android_automation.bot.campaigns.UnityCupMatchupAction
import com.steve1316.uma_android_automation.bot.campaigns.UnityCupOpponentSelectionState
import com.steve1316.uma_android_automation.bot.campaigns.UnityCupShowdownAbortGuard
import com.steve1316.uma_android_automation.bot.campaigns.consumeUnityCupShowdownDialog
import com.steve1316.uma_android_automation.bot.campaigns.decideUnityCupMatchupAction
import com.steve1316.uma_android_automation.bot.campaigns.isUnityCupShowdownEntry
import com.steve1316.uma_android_automation.components.DialogPurchaseDailyRaceTicket
import com.steve1316.uma_android_automation.components.DialogUnityCupConfirmation
import com.steve1316.uma_android_automation.components.LabelUnityCupOpponentSelectionLaurel
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import java.io.File

@DisplayName("Unity Cup race event loop termination")
class UnityCupRaceLoopTest {
    private val unityCup by lazy { sourceFile("bot/campaigns/UnityCup.kt").readText().replace("\r\n", "\n") }
    private val campaign by lazy { sourceFile("bot/Campaign.kt").readText().replace("\r\n", "\n") }

    @Test
    fun `timeout check runs before dialog and button branches so a lingering control cannot pin the loop`() {
        val loop = unityCup.substringAfter("while (true) {").substringBefore("\n    }\n")
        val timeoutIdx = loop.indexOf("if (System.currentTimeMillis() - startTime > executionTimeThresholdMs ||")
        val bitmapIdx = loop.indexOf("val sourceBitmap: Bitmap = game.imageUtils.getSourceBitmap()")
        val dialogsIdx = loop.indexOf("consumeUnityCupShowdownDialog(handleDialogs(),")
        val seeAllIdx = loop.indexOf("ButtonUnityCupSeeAllRaceResults.check(")
        assertTrue(timeoutIdx >= 0, "Unity Cup race loop must check executionTimeThresholdMs and cumulative cap at the top of while (true)")
        assertTrue(
            timeoutIdx < bitmapIdx && bitmapIdx < dialogsIdx && dialogsIdx < seeAllIdx,
            "timeout check must precede bitmap capture, dialogs, and See All Race Results so lingering controls cannot starve it",
        )
        val timeoutBlock = loop.substring(timeoutIdx, bitmapIdx)
        assertTrue(timeoutBlock.contains("System.currentTimeMillis() - totalStartTime > maxTotalExecutionTimeMs"), "timeout guard must enforce cumulative showdown cap")
        assertTrue(timeoutBlock.contains("resetOpponentSelection()"), "timeout abort must reset opponent selection state")
        assertTrue(timeoutBlock.contains("return false"), "timeout abort must return false to Campaign.process()")
        assertTrue(loop.contains("if (heldMs != null) totalStartTime += heldMs"), "own-UI hold must also pause cumulative showdown cap")
    }

    @Test
    fun `main race restart or budget failure exits Unity Cup loop immediately and propagates false from handleRaceEvents`() {
        val handleRace = unityCup.substringAfter("override fun handleRaceEvents(").substringBefore("override fun checkCampaignSpecificConditions(")
        assertTrue(handleRace.contains("val completed = handleRaceEventsUnityCup()"))
        assertTrue(handleRace.contains("return completed"), "handleRaceEvents must propagate false from handleRaceEventsUnityCup instead of returning true")
        assertTrue(!handleRace.contains("return true"), "handleRaceEvents must not hardcode true after an aborted Unity Cup showdown")

        val loop = unityCup.substringAfter("while (true) {").substringBefore("\n    }\n")
        val seeAllBranch = loop.substringAfter("ButtonUnityCupSeeAllRaceResults.check(").substringBefore("IconUnityCupRaceEndLogo.check(")
        val runRaceCheck = seeAllBranch.indexOf("if (!racing.runRaceWithRetries()) {")
        assertTrue(runRaceCheck >= 0, "Unity Cup must check the boolean return of racing.runRaceWithRetries()")
        val failBlock = seeAllBranch.substring(runRaceCheck, seeAllBranch.indexOf("}", runRaceCheck))
        assertTrue(failBlock.contains("resetOpponentSelection()"), "failed main race must reset opponent selection state")
        assertTrue(failBlock.contains("return false"), "failed main race must return false immediately so Campaign can recover")
        val refreshIdx = seeAllBranch.indexOf("if (!mainRaceWindowRefreshed) {", runRaceCheck)
        assertTrue(
            refreshIdx > runRaceCheck &&
                seeAllBranch.indexOf("startTime = System.currentTimeMillis()", refreshIdx) > refreshIdx &&
                seeAllBranch.indexOf("mainRaceWindowRefreshed = true", refreshIdx) > refreshIdx,
            "a completed main race may refresh startTime at most once so Watch -> Next -> Watch cycles stay bounded",
        )
        val waitCount = Regex(Regex.escape("game.wait(0.5, skipWaitingForLoading = true)")).findAll(seeAllBranch).count()
        assertTrue(waitCount == 3, "all three failed Watch/SeeAll/checkDisabled paths must yield cleanly (found $waitCount)")

        // Behavioral matchup-screen dispatch: enabled See All skips, disabled See All watches,
        // unreadable See All yields safely, and Watch-only (when darkened See All misses template
        // match) still clicks Watch Main Race instead of blind-tapping until timeout.
        assertEquals(
            UnityCupMatchupAction.SEE_ALL_RESULTS,
            decideUnityCupMatchupAction(seeAllMatched = true, seeAllDisabled = false, watchMainRaceMatched = true),
        )
        assertEquals(
            UnityCupMatchupAction.WATCH_MAIN_RACE,
            decideUnityCupMatchupAction(seeAllMatched = true, seeAllDisabled = true, watchMainRaceMatched = true),
        )
        assertEquals(
            UnityCupMatchupAction.YIELD_UNREADABLE,
            decideUnityCupMatchupAction(seeAllMatched = true, seeAllDisabled = null, watchMainRaceMatched = true),
        )
        assertEquals(
            UnityCupMatchupAction.WATCH_MAIN_RACE,
            decideUnityCupMatchupAction(seeAllMatched = false, seeAllDisabled = null, watchMainRaceMatched = true),
            "Watch-only screen admitted by the re-entry gate must invoke Watch Main Race",
        )
        assertEquals(
            UnityCupMatchupAction.NONE,
            decideUnityCupMatchupAction(seeAllMatched = false, seeAllDisabled = null, watchMainRaceMatched = false),
        )
        assertTrue(
            loop.contains("ButtonUnityCupSeeAllRaceResults.check(game.imageUtils, sourceBitmap = sourceBitmap) ||\n                    ButtonUnityCupWatchMainRace.check(game.imageUtils, sourceBitmap = sourceBitmap) -> {"),
            "matchup branch must handle a Watch-only screen even when See All does not match",
        )
        assertTrue(seeAllBranch.contains("decideUnityCupMatchupAction("))
    }

    @Test
    fun `repeated Unity Cup showdown aborts yield to unknown-screen recovery instead of looping with fresh clocks`() {
        val guard = UnityCupShowdownAbortGuard(maxConsecutiveAborts = 2)
        assertFalse(guard.isExhausted())
        assertFalse(guard.recordAbort(), "first showdown abort still allows one retry")
        assertTrue(guard.recordAbort(), "second consecutive abort must exhaust guard so Campaign recovery escalates")
        assertTrue(guard.isExhausted())

        // After recoverFromUnknownScreen restarts the game once, guard grants one bounded post-restart retry.
        guard.syncRestartAttempts(1)
        assertFalse(guard.isExhausted(), "post-restart sync must grant one fresh showdown attempt")
        assertTrue(guard.recordAbort(), "a failure after restart immediately returns to recovery escalation")
        assertTrue(guard.isExhausted())

        // Even if performMiscChecks taps Back/Next and resets gameRestartAttemptsThisEpisode back to 0,
        // a later restart must NOT grant unlimited fresh showdown retries until an explicit reset().
        guard.syncRestartAttempts(0)
        guard.syncRestartAttempts(1)
        assertTrue(guard.isExhausted(), "zeroing restartAttempts between aborts must not reopen fresh showdown retries")
        guard.syncRestartAttempts(2)
        assertTrue(guard.isExhausted(), "post-restart showdown retry allowance is bounded to one per episode")

        // Unrelated prior restarts while consecutiveAborts == 0 must NOT inflate consecutiveAborts or
        // burn the post-restart showdown retry allowance before any showdown has ever aborted,
        // including when performMiscChecks zeroes gameRestartAttemptsThisEpisode (1 -> 0 -> 1).
        val priorRestartGuard = UnityCupShowdownAbortGuard(maxConsecutiveAborts = 2)
        priorRestartGuard.syncRestartAttempts(1)
        assertEquals(0, priorRestartGuard.consecutiveAborts, "unrelated earlier restart must not inflate consecutiveAborts from 0")
        assertFalse(priorRestartGuard.isExhausted())
        priorRestartGuard.syncRestartAttempts(0)
        assertFalse(priorRestartGuard.recordAbort(), "first showdown abort after an unrelated restart still allows one retry")
        assertTrue(priorRestartGuard.recordAbort(), "second consecutive abort exhausts the guard")
        priorRestartGuard.syncRestartAttempts(1)
        assertFalse(priorRestartGuard.isExhausted(), "post-restart retry allowance must survive an earlier unrelated restart and 1 -> 0 -> 1 reset")
        assertTrue(priorRestartGuard.recordAbort(), "failing again after the granted post-restart retry re-exhausts the guard")
        priorRestartGuard.syncRestartAttempts(0)
        priorRestartGuard.syncRestartAttempts(1)
        assertTrue(priorRestartGuard.isExhausted(), "at most one post-restart retry is granted per episode even after restart counter resets")

        // Reaching main screen, completing a showdown, or entering a non-showdown mandatory race resets the guard.
        guard.reset()
        assertEquals(0, guard.consecutiveAborts)
        assertFalse(guard.isExhausted())

        // Wiring: UnityCup guards checkMandatoryRacePrepScreen (only suppressing when a showdown button is
        // visible and resetting when a non-showdown mandatory race day is detected), dispatches both
        // ButtonUnityCupRace and ButtonUnityCupRaceFinal in handleRaceEvents, admits opponent-selection
        // and See All Race Results in the showdown re-entry gate, guards checkCampaignSpecificConditions,
        // records aborts on all three failure exits (including short opponent list), resets opponent
        // selection on short opponent list, and Campaign does not reset consecutiveUnknownScreenCount
        // when handleRaceEvents returns false.
        val prepCheck = unityCup.substringAfter("override fun checkMandatoryRacePrepScreen(): Boolean {").substringBefore("override fun handleRaceEvents(")
        assertTrue(prepCheck.contains("showdownAbortGuard.isExhausted()"))
        assertTrue(prepCheck.contains("ButtonUnityCupRace.check(") && prepCheck.contains("ButtonUnityCupRaceFinal.check("))
        assertTrue(prepCheck.contains("IconRaceDayRibbon.check(") && prepCheck.contains("showdownAbortGuard.reset()"))
        val handleRace = unityCup.substringAfter("override fun handleRaceEvents(").substringBefore("override fun checkCampaignSpecificConditions(")
        assertTrue(
            handleRace.contains("ButtonUnityCupRace.check(game.imageUtils) || ButtonUnityCupRaceFinal.check(game.imageUtils)"),
            "handleRaceEvents must dispatch ButtonUnityCupRaceFinal to handleRaceEventsUnityCup, not ordinary racing",
        )
        val entryGate = unityCup.substringAfter("private fun handleRaceEventsUnityCup(): Boolean {").substringBefore("bHasCheckedDateThisTurn = false")
        assertTrue(entryGate.contains("ButtonSelectOpponent.check(game.imageUtils, sourceBitmap = entryBitmap)"), "re-entry gate must admit opponent selection")
        assertTrue(entryGate.contains("ButtonUnityCupSeeAllRaceResults.check(game.imageUtils, sourceBitmap = entryBitmap)"), "re-entry gate must admit See All Race Results")
        val specificCheck = unityCup.substringAfter("override fun checkCampaignSpecificConditions(): Boolean {").substringBefore("private fun analyzeOpponentRacePrediction(")
        assertTrue(specificCheck.contains("showdownAbortGuard.isExhausted()"))

        val shortListBlock = unityCup.substringAfter("if (opponents.size != 3) {").substringBefore("// findAll order is not guaranteed")
        assertTrue(shortListBlock.contains("resetOpponentSelection()"), "short opponent list must clear bOverrideOpponentSelection")
        assertTrue(shortListBlock.contains("showdownAbortGuard.recordAbort()"))

        val mandatoryBranch = campaign.substringAfter("} else if (checkMandatoryRacePrepScreen()) {").substringBefore("} else if (checkRacingScreen()) {")
        assertTrue(mandatoryBranch.contains("if (!handleRaceEvents()) {"), "mandatory prep branch must check handleRaceEvents() return value")
        assertTrue(mandatoryBranch.contains("detectedKnownScreen = false"), "failed handleRaceEvents() must not reset consecutiveUnknownScreenCount")
    }

    @Test
    fun `startup navigation hands off Unity Cup showdown and Watch-only screens without matching Team Trials`() {
        assertTrue(
            CareerLaunchNavigator.isUnityCupShowdownCareerScreen(
                unityCupRace = { false },
                unityCupFinal = { false },
                seeAllResults = { false },
                watchMainRace = { true },
                selectOpponent = { false },
                opponentLaurel = { false },
            ),
            "Watch-only matchup screen must classify as ACTIVE_TRAINING_MENU on startup",
        )
        assertTrue(
            CareerLaunchNavigator.isUnityCupShowdownCareerScreen(
                unityCupRace = { false },
                unityCupFinal = { false },
                seeAllResults = { true },
                watchMainRace = { false },
                selectOpponent = { false },
                opponentLaurel = { false },
            ),
            "See All matchup screen must classify as ACTIVE_TRAINING_MENU on startup",
        )
        assertTrue(
            CareerLaunchNavigator.isUnityCupShowdownCareerScreen(
                unityCupRace = { true },
                unityCupFinal = { false },
                seeAllResults = { false },
                watchMainRace = { false },
                selectOpponent = { false },
                opponentLaurel = { false },
            ),
        )
        assertTrue(
            CareerLaunchNavigator.isUnityCupShowdownCareerScreen(
                unityCupRace = { false },
                unityCupFinal = { true },
                seeAllResults = { false },
                watchMainRace = { false },
                selectOpponent = { false },
                opponentLaurel = { false },
            ),
        )
        assertTrue(
            CareerLaunchNavigator.isUnityCupShowdownCareerScreen(
                unityCupRace = { false },
                unityCupFinal = { false },
                seeAllResults = { false },
                watchMainRace = { false },
                selectOpponent = { true },
                opponentLaurel = { true },
            ),
            "Unity Cup opponent selection with laurel must hand off",
        )
        assertFalse(
            CareerLaunchNavigator.isUnityCupShowdownCareerScreen(
                unityCupRace = { false },
                unityCupFinal = { false },
                seeAllResults = { false },
                watchMainRace = { false },
                selectOpponent = { true },
                opponentLaurel = { false },
            ),
            "bare ButtonSelectOpponent without the Unity Cup laurel must stay negative so Team Trials never matches",
        )
        var laurelChecked = false
        assertFalse(
            CareerLaunchNavigator.isUnityCupShowdownCareerScreen(
                unityCupRace = { false },
                unityCupFinal = { false },
                seeAllResults = { false },
                watchMainRace = { false },
                selectOpponent = { false },
                opponentLaurel = {
                    laurelChecked = true
                    true
                },
            ),
        )
        assertFalse(laurelChecked, "laurel check short-circuits when ButtonSelectOpponent is absent")

        val nav = sourceFile("CareerLaunchNavigator.kt").readText().replace("\r\n", "\n")
        val activeDetect =
            nav.substringAfter("if (ButtonTraining.check(iu, sourceBitmap = bitmap) ||")
                .substringBefore("return LaunchScreenState.ACTIVE_TRAINING_MENU")
        assertTrue(activeDetect.contains("isUnityCupShowdownCareerScreen("))
        assertTrue(activeDetect.contains("ButtonUnityCupRace.check(iu, sourceBitmap = bitmap)"))
        assertTrue(activeDetect.contains("ButtonUnityCupRaceFinal.check(iu, sourceBitmap = bitmap)"))
        assertTrue(activeDetect.contains("ButtonUnityCupSeeAllRaceResults.check(iu, sourceBitmap = bitmap)"))
        assertTrue(activeDetect.contains("ButtonUnityCupWatchMainRace.check(iu, sourceBitmap = bitmap)"))
        assertTrue(activeDetect.contains("ButtonSelectOpponent.check(iu, sourceBitmap = bitmap)"))
        assertTrue(activeDetect.contains("LabelUnityCupOpponentSelectionLaurel.check(iu, sourceBitmap = bitmap)"))
    }

    @Test
    fun `entering Unity Cup showdown marks career observed for lobby re-entry and relaunch`() {
        assertFalse(
            shouldRelaunchGame(count = 22, threshold = 22, attemptsUsed = 0, maxAttempts = 3, careerObserved = false),
            "relaunch stays blocked before any career screen is observed",
        )
        assertTrue(
            shouldRelaunchGame(count = 22, threshold = 22, attemptsUsed = 0, maxAttempts = 3, careerObserved = true),
            "relaunch arms once a career screen is observed",
        )
        assertFalse(
            reopensUnresponsiveGame(GAME_NOT_RESPONDING, careerObserved = false, reopensThisRun = 0),
            "unresponsive reopen stays blocked before any career screen is observed",
        )
        assertTrue(
            reopensUnresponsiveGame(GAME_NOT_RESPONDING, careerObserved = true, reopensThisRun = 0),
            "unresponsive reopen arms once a career screen is observed",
        )

        val helper = campaign.substringAfter("protected fun markCareerScreenObserved() {").substringBefore("\n    }\n")
        assertTrue(
            helper.contains("careerScreenObservedThisTask = true"),
            "Campaign.markCareerScreenObserved must set careerScreenObservedThisTask",
        )

        val handler = unityCup.substringAfter("private fun handleRaceEventsUnityCup(): Boolean {").substringBefore("while (true) {")
        val gateReturnIdx = handler.indexOf("return false")
        val markIdx = handler.indexOf("markCareerScreenObserved()")
        assertTrue(gateReturnIdx >= 0, "handleRaceEventsUnityCup must keep its screen gate before entering the loop")
        assertTrue(
            markIdx > gateReturnIdx,
            "handleRaceEventsUnityCup must call markCareerScreenObserved() after passing its screen gate and before while (true)",
        )
    }

    @Test
    fun `showdown entry gate rejects bare Select Opponent without Unity Cup laurel before marking career observed`() {
        assertFalse(
            isUnityCupShowdownEntry(
                unityCupRace = false,
                unityCupFinal = false,
                selectOpponent = { true },
                opponentLaurel = { false },
                seeAllResults = { false },
                watchMainRace = { false },
                raceEndLogo = { false },
            ),
            "bare ButtonSelectOpponent without the Unity Cup laurel must not pass the showdown entry gate",
        )
        assertTrue(
            isUnityCupShowdownEntry(
                unityCupRace = false,
                unityCupFinal = false,
                selectOpponent = { true },
                opponentLaurel = { true },
                seeAllResults = { false },
                watchMainRace = { false },
                raceEndLogo = { false },
            ),
            "ButtonSelectOpponent paired with the Unity Cup laurel passes the showdown entry gate",
        )
        var laurelChecked = false
        assertFalse(
            isUnityCupShowdownEntry(
                unityCupRace = false,
                unityCupFinal = false,
                selectOpponent = { false },
                opponentLaurel = {
                    laurelChecked = true
                    true
                },
                seeAllResults = { false },
                watchMainRace = { false },
                raceEndLogo = { false },
            ),
        )
        assertFalse(laurelChecked, "opponent laurel check short-circuits when Select Opponent is absent")
        assertFalse(
            isUnityCupShowdownEntry(
                unityCupRace = false,
                unityCupFinal = false,
                selectOpponent = { false },
                opponentLaurel = { false },
                seeAllResults = { false },
                watchMainRace = { false },
                raceEndLogo = { false },
            ),
            "empty screen must fail the showdown entry gate",
        )
        assertTrue(
            isUnityCupShowdownEntry(
                unityCupRace = true,
                unityCupFinal = false,
                selectOpponent = { false },
                opponentLaurel = { false },
                seeAllResults = { false },
                watchMainRace = { false },
                raceEndLogo = { false },
            ),
            "Unity Cup Race button alone passes the showdown entry gate",
        )
        assertTrue(
            isUnityCupShowdownEntry(
                unityCupRace = false,
                unityCupFinal = true,
                selectOpponent = { false },
                opponentLaurel = { false },
                seeAllResults = { false },
                watchMainRace = { false },
                raceEndLogo = { false },
            ),
            "Unity Cup Final button alone passes the showdown entry gate",
        )
        assertTrue(
            isUnityCupShowdownEntry(
                unityCupRace = false,
                unityCupFinal = false,
                selectOpponent = { false },
                opponentLaurel = { false },
                seeAllResults = true.let { { it } },
                watchMainRace = { false },
                raceEndLogo = { false },
            ),
            "See All Race Results alone passes the showdown entry gate",
        )
        assertTrue(
            isUnityCupShowdownEntry(
                unityCupRace = false,
                unityCupFinal = false,
                selectOpponent = { false },
                opponentLaurel = { false },
                seeAllResults = { false },
                watchMainRace = { true },
                raceEndLogo = { false },
            ),
            "Watch Main Race alone passes the showdown entry gate",
        )
        assertTrue(
            isUnityCupShowdownEntry(
                unityCupRace = false,
                unityCupFinal = false,
                selectOpponent = { false },
                opponentLaurel = { false },
                seeAllResults = { false },
                watchMainRace = { false },
                raceEndLogo = { true },
            ),
            "post-showdown standings still pass the showdown entry gate",
        )

        assertEquals(
            0.8,
            LabelUnityCupOpponentSelectionLaurel.template.confidence,
            "laurel check must fix confidence at 0.8 to match findAll even when debug templateMatchConfidence is higher",
        )

        val entryGate = unityCup.substringAfter("private fun handleRaceEventsUnityCup(): Boolean {").substringBefore("return false")
        assertTrue(entryGate.contains("val entryBitmap: Bitmap = game.imageUtils.getSourceBitmap()"), "entry gate must capture one shared entryBitmap")
        assertTrue(entryGate.contains("isUnityCupShowdownEntry("), "handleRaceEventsUnityCup must delegate its entry gate to isUnityCupShowdownEntry")
        for (control in listOf(
            "ButtonUnityCupRace.check(game.imageUtils, sourceBitmap = entryBitmap)",
            "ButtonUnityCupRaceFinal.check(game.imageUtils, sourceBitmap = entryBitmap)",
            "ButtonSelectOpponent.check(game.imageUtils, sourceBitmap = entryBitmap)",
            "LabelUnityCupOpponentSelectionLaurel.check(game.imageUtils, sourceBitmap = entryBitmap)",
            "ButtonUnityCupSeeAllRaceResults.check(game.imageUtils, sourceBitmap = entryBitmap)",
            "ButtonUnityCupWatchMainRace.check(game.imageUtils, sourceBitmap = entryBitmap)",
            "IconUnityCupRaceEndLogo.check(game.imageUtils, sourceBitmap = entryBitmap)",
        )) {
            assertTrue(entryGate.contains(control), "entry gate must evaluate $control on the shared entryBitmap")
        }
        assertFalse(
            entryGate.contains(".check(game.imageUtils)"),
            "entry gate must not perform separate per-control screen captures across transition frames",
        )
    }

    @Test
    fun `unhandled dialog inside Unity Cup showdown loop escalates immediately without falling through to blind taps`() {
        var resetCount = 0
        assertTrue(
            consumeUnityCupShowdownDialog(DialogHandlerResult.Handled(DialogUnityCupConfirmation)) { resetCount++ },
            "handled dialog consumes the showdown tick",
        )
        assertEquals(0, resetCount)

        assertFalse(
            consumeUnityCupShowdownDialog(DialogHandlerResult.NoDialogDetected) { resetCount++ },
            "no dialog detected continues to button checks",
        )
        assertFalse(
            consumeUnityCupShowdownDialog(DialogHandlerResult.Deferred(DialogUnityCupConfirmation)) { resetCount++ },
            "deferred dialog returns false without throwing, matching Task.tryHandleAllDialogs",
        )
        assertEquals(0, resetCount)

        val err =
            assertThrows(IllegalStateException::class.java) {
                consumeUnityCupShowdownDialog(DialogHandlerResult.Unhandled(DialogPurchaseDailyRaceTicket)) { resetCount++ }
            }
        assertEquals("Unhandled dialog: ${DialogPurchaseDailyRaceTicket.name}", err.message)
        assertEquals(1, resetCount, "unhandled dialog escalation must clear opponent selection state first")

        val loop = unityCup.substringAfter("while (true) {").substringBefore("\n    }\n")
        assertTrue(
            loop.contains("consumeUnityCupShowdownDialog(handleDialogs(), ::resetOpponentSelection) -> {}"),
            "showdown loop must route handleDialogs() through consumeUnityCupShowdownDialog so Unhandled never falls through to game.tap",
        )
        assertFalse(
            loop.contains("handleDialogs() is DialogHandlerResult.Handled"),
            "showdown loop must not ignore DialogHandlerResult.Unhandled",
        )
    }

    @Test
    fun `completing a showdown resets opponent selection state so a later direct opponent-selection entry never reuses fallback override`() {
        val state = UnityCupOpponentSelectionState()

        // Showdown 1: none of the three opponents clears 6 (scores 2, 4, 3); fallback picks opponent #2 (index 1).
        assertEquals(
            UnityCupConfirmationDecision.CHECK_NEXT_OPPONENT,
            state.handleConfirmationDialog(
                analyzePrediction = { state.recordPredictionScore(2) },
                confirmDialog = { true },
                closeDialog = { true },
            ),
        )
        assertEquals(1, state.selectedOpponentIndex)
        assertEquals(
            UnityCupConfirmationDecision.CHECK_NEXT_OPPONENT,
            state.handleConfirmationDialog(
                analyzePrediction = { state.recordPredictionScore(4) },
                confirmDialog = { true },
                closeDialog = { true },
            ),
        )
        assertEquals(2, state.selectedOpponentIndex)
        assertEquals(
            UnityCupConfirmationDecision.FALLBACK_TO_BEST,
            state.handleConfirmationDialog(
                analyzePrediction = { state.recordPredictionScore(3) },
                confirmDialog = { true },
                closeDialog = { true },
            ),
        )
        assertEquals(1, state.selectedOpponentIndex)
        assertEquals(4, state.bestPredictionScore)
        assertEquals(1, state.bestPredictionIndex)
        assertTrue(state.overrideOpponentSelection, "fallback arms one-shot override for the best opponent")

        // Confirming the fallback opponent consumes overrideOpponentSelection immediately.
        var analyzedOnOverride = false
        assertEquals(
            UnityCupConfirmationDecision.CONFIRM,
            state.handleConfirmationDialog(
                analyzePrediction = {
                    analyzedOnOverride = true
                    false
                },
                confirmDialog = { true },
                closeDialog = { true },
            ),
        )
        assertFalse(analyzedOnOverride, "fallback confirmation skips re-analyzing the chosen opponent")
        assertFalse(state.overrideOpponentSelection, "fallback override is consumed on confirmation")

        // Showdown 1 finishes at IconUnityCupRaceEndLogo && ButtonNext -> resetOpponentSelection().
        state.reset()
        assertEquals(0, state.selectedOpponentIndex)
        assertEquals(-1, state.bestPredictionScore)
        assertEquals(0, state.bestPredictionIndex)
        assertFalse(state.overrideOpponentSelection)
        assertFalse(state.isFinals)

        // Showdown 2 entered directly on ButtonSelectOpponent (bypassing ButtonUnityCupRace.click)
        // must evaluate opponent #1 freshly instead of auto-confirming or starting at index 1.
        var analyzedSecondShowdown = false
        assertEquals(
            UnityCupConfirmationDecision.CHECK_NEXT_OPPONENT,
            state.handleConfirmationDialog(
                analyzePrediction = {
                    analyzedSecondShowdown = true
                    state.recordPredictionScore(3)
                },
                confirmDialog = { true },
                closeDialog = { true },
            ),
        )
        assertTrue(analyzedSecondShowdown, "second showdown entered on opponent selection must analyze opponent #1")
        assertEquals(1, state.selectedOpponentIndex)

        // Finals mode also resets on completion.
        state.beginFinals()
        assertTrue(state.isFinals)
        assertEquals(0, state.selectedOpponentIndex)
        state.reset()
        assertFalse(state.isFinals)

        val completionBranch =
            unityCup
                .substringAfter("IconUnityCupRaceEndLogo.check(game.imageUtils, sourceBitmap = sourceBitmap) && ButtonNext.click(")
                .substringBefore("return true")
        assertTrue(
            completionBranch.contains("resetOpponentSelection()"),
            "natural showdown completion branch must call resetOpponentSelection() so stale selection state cannot leak",
        )
    }

    @Test
    fun `failed close on rejected opponent keeps selection state unchanged instead of confirming the rejected dialog on retry`() {
        val state = UnityCupOpponentSelectionState()
        var confirmCalls = 0
        var fallbackCalls = 0

        // Opponents #1 and #2 fail the bar and close cleanly; best is #2 (index 1, score 4).
        assertEquals(
            UnityCupConfirmationDecision.CHECK_NEXT_OPPONENT,
            state.handleConfirmationDialog(
                analyzePrediction = { state.recordPredictionScore(2) },
                confirmDialog = {
                    confirmCalls++
                    true
                },
                closeDialog = { true },
            ),
        )
        assertEquals(1, state.selectedOpponentIndex)

        // Failed close on opponent #2 must not advance to opponent #3.
        assertEquals(
            UnityCupConfirmationDecision.CHECK_NEXT_OPPONENT,
            state.handleConfirmationDialog(
                analyzePrediction = { state.recordPredictionScore(4) },
                confirmDialog = {
                    confirmCalls++
                    true
                },
                closeDialog = { false },
            ),
        )
        assertEquals(1, state.selectedOpponentIndex, "failed close must not advance selectedOpponentIndex")
        assertFalse(state.overrideOpponentSelection)

        // Retry close on opponent #2 succeeds and advances to opponent #3.
        assertEquals(
            UnityCupConfirmationDecision.CHECK_NEXT_OPPONENT,
            state.handleConfirmationDialog(
                analyzePrediction = { state.recordPredictionScore(4) },
                confirmDialog = {
                    confirmCalls++
                    true
                },
                closeDialog = { true },
            ),
        )
        assertEquals(2, state.selectedOpponentIndex)

        // Opponent #3 (score 3) fails the bar, and closeDialog() misses: the rejected dialog stays
        // open, so fallback override MUST NOT arm yet and the next tick must retry close instead of
        // tapping OK on opponent #3.
        assertEquals(
            UnityCupConfirmationDecision.FALLBACK_TO_BEST,
            state.handleConfirmationDialog(
                analyzePrediction = { state.recordPredictionScore(3) },
                confirmDialog = {
                    confirmCalls++
                    true
                },
                closeDialog = { false },
                onFallbackToBest = { _, _ -> fallbackCalls++ },
            ),
        )
        assertEquals(2, state.selectedOpponentIndex, "failed close on opponent #3 must keep index 2")
        assertFalse(state.overrideOpponentSelection, "failed close on opponent #3 must not arm fallback override")
        assertEquals(0, fallbackCalls)
        assertEquals(0, confirmCalls)

        // Next tick sees the same still-open opponent #3 dialog and closes it cleanly.
        assertEquals(
            UnityCupConfirmationDecision.FALLBACK_TO_BEST,
            state.handleConfirmationDialog(
                analyzePrediction = { state.recordPredictionScore(3) },
                confirmDialog = {
                    confirmCalls++
                    true
                },
                closeDialog = { true },
                onFallbackToBest = { _, _ -> fallbackCalls++ },
            ),
        )
        assertEquals(1, state.selectedOpponentIndex, "successful close switches selection to best opponent #2")
        assertTrue(state.overrideOpponentSelection, "successful close arms fallback override")
        assertEquals(1, fallbackCalls)
        assertEquals(0, confirmCalls, "rejected opponent #3 must never be confirmed")

        // Failed OK tap on the chosen fallback opponent keeps override armed until OK succeeds.
        assertEquals(
            UnityCupConfirmationDecision.CONFIRM,
            state.handleConfirmationDialog(
                analyzePrediction = { error("fallback confirmation must not re-analyze") },
                confirmDialog = {
                    confirmCalls++
                    false
                },
                closeDialog = { true },
            ),
        )
        assertTrue(state.overrideOpponentSelection, "failed OK must keep fallback override armed for retry")
        assertEquals(1, confirmCalls)

        assertEquals(
            UnityCupConfirmationDecision.CONFIRM,
            state.handleConfirmationDialog(
                analyzePrediction = { error("fallback confirmation must not re-analyze") },
                confirmDialog = {
                    confirmCalls++
                    true
                },
                closeDialog = { true },
            ),
        )
        assertFalse(state.overrideOpponentSelection, "successful OK clears fallback override")
        assertEquals(2, confirmCalls)

        val confirmBranch =
            unityCup
                .substringAfter("\"unity_cup_confirmation\" -> {")
                .substringBefore("else -> {")
        assertTrue(confirmBranch.contains("opponentSelection.handleConfirmationDialog("))
        assertTrue(confirmBranch.contains("confirmDialog = { result.dialog.ok(game.imageUtils) }"))
        assertTrue(confirmBranch.contains("closeDialog = { result.dialog.close(game.imageUtils) }"))
    }

    private fun sourceFile(relative: String): File {
        var dir: File? = File(System.getProperty("user.dir") ?: ".").absoluteFile
        repeat(8) {
            for (candidate in listOf(File(dir, "src/main/java/com/steve1316/uma_android_automation/$relative"), File(dir, "android/app/src/main/java/com/steve1316/uma_android_automation/$relative"))) {
                if (candidate.isFile) return candidate
            }
            dir = dir?.parentFile
        }
        throw AssertionError("missing $relative")
    }
}
