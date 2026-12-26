package com.steve1316.uma_android_automation

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import java.io.File

/**
 * A Stop inside a run's own launch leaves the game on a setup screen. The next Start must still pick
 * the run's trainee on Trainee Select, and a halt there must not claim a career occupies the slot.
 */
@DisplayName("Start after a stop in the middle of a launch")
class StartAfterMidLaunchStopTest {
    private fun repoFile(relative: String): File {
        var dir: File? = File(System.getProperty("user.dir") ?: ".").absoluteFile
        repeat(8) {
            if (File(dir, relative).isFile) return File(dir, relative)
            dir = dir?.parentFile
        }
        throw AssertionError("$relative not found from the test working directory")
    }

    private val main = "android/app/src/main/java/com/steve1316/uma_android_automation"

    private fun source(relative: String) = repoFile("$main/$relative").readText().replace("\r\n", "\n")

    private val navigator by lazy { source("CareerLaunchNavigator.kt") }
    private val startModule by lazy { source("StartModule.kt") }

    private fun block(text: String, start: String, end: String): String {
        val from = text.indexOf(start)
        assertTrue(from >= 0, "missing: $start")
        val to = text.indexOf(end, from + start.length)
        assertTrue(to > from, "missing end: $end")
        return text.substring(from, to)
    }

    private enum class Screen { HOME, SCENARIO, TRAINEE, LEGACY, DECK, CONFIRM, CAREER }

    /**
     * Plays a launch from [start] on a game that preselects [preselected], with the navigator's
     * Legacy Select and Support Formation rule: Back while the trainee pick is owed, else stop. Final Confirmation only stops.
     * Returns the trainee whose career started, or null when the launch stopped.
     */
    private fun launch(start: Screen, preselected: String, target: String, backFound: Boolean = true, rosterMisses: Int = 0): String? {
        var screen = start
        var selected = preselected
        var owed = true
        var backs = 0
        var misses = rosterMisses
        repeat(40) {
            when (screen) {
                Screen.HOME -> screen = Screen.SCENARIO
                Screen.SCENARIO -> screen = Screen.TRAINEE
                Screen.TRAINEE -> {
                    if (misses > 0) {
                        misses--
                    } else {
                        selected = target
                        owed = false
                    }
                    screen = Screen.LEGACY
                }
                Screen.LEGACY, Screen.DECK -> {
                    if (owed) {
                        if (!(backToTraineeSelect(true, backs) && backFound)) return null
                        backs++
                        screen = if (screen == Screen.DECK) Screen.LEGACY else Screen.TRAINEE
                    } else {
                        screen = if (screen == Screen.LEGACY) Screen.DECK else Screen.CONFIRM
                    }
                }
                Screen.CONFIRM -> if (owed) return null else screen = Screen.CAREER
                Screen.CAREER -> return selected
            }
        }
        throw AssertionError("the launch never ended")
    }

    @Nested
    @DisplayName("the launch")
    inner class Launch {
        @Test
        fun `a Start on any setup screen launches the run's trainee`() {
            for (start in listOf(Screen.HOME, Screen.SCENARIO, Screen.TRAINEE, Screen.LEGACY, Screen.DECK)) {
                assertEquals("Copano Rickey", launch(start, preselected = "Zenno Rob Roy", target = "Copano Rickey"), start.name)
            }
        }

        @Test
        fun `a Start on Final Confirmation stops while the pick is owed`() {
            assertNull(launch(Screen.CONFIRM, preselected = "Zenno Rob Roy", target = "Copano Rickey"))
        }

        @Test
        fun `a missed Trainee Select gets one more look, and never starts the wrong trainee`() {
            assertEquals("Copano Rickey", launch(Screen.HOME, "Zenno Rob Roy", "Copano Rickey", rosterMisses = 1))
            assertNull(launch(Screen.HOME, "Zenno Rob Roy", "Copano Rickey", rosterMisses = 3))
            assertNull(launch(Screen.DECK, "Zenno Rob Roy", "Copano Rickey", rosterMisses = 1))
        }

        @Test
        fun `without a Back the launch stops instead of starting the wrong trainee`() {
            assertNull(launch(Screen.LEGACY, "Zenno Rob Roy", "Copano Rickey", backFound = false))
            assertNull(launch(Screen.DECK, "Zenno Rob Roy", "Copano Rickey", backFound = false))
        }

        @Test
        fun `the Back budget covers Support Formation to Trainee Select and no more`() {
            assertEquals(2, TRAINEE_SELECT_MAX_BACKS)
            assertTrue(backToTraineeSelect(traineeOwed = true, backsPressed = 0))
            assertTrue(backToTraineeSelect(traineeOwed = true, backsPressed = 1))
            assertFalse(backToTraineeSelect(traineeOwed = true, backsPressed = 2))
            assertFalse(backToTraineeSelect(traineeOwed = false, backsPressed = 0))
        }
    }

    @Nested
    @DisplayName("the navigator wiring")
    inner class Wiring {
        private val legacy by lazy { block(navigator, "private fun handleLegacySelectScreen(): TransitionResult {", "if (legacyAutoSelectAlreadyDone) {") }
        private val deck by lazy { block(navigator, "private fun handleSupportDeckScreen(", "if (!reuseLastLaunchSetup) {") }
        private val backOut by lazy { block(navigator, "private fun backToTraineeSelectIfOwed(screen: String): Boolean {", "private fun handleLegacySelectScreen()") }

        @Test
        fun `Legacy Select goes back to Trainee Select before its backstops stop the launch`() {
            val back = legacy.indexOf("if (backToTraineeSelectIfOwed(\"Legacy Select\")) return TransitionResult.Continue")
            assertTrue(back >= 0)
            assertTrue(back < legacy.indexOf("TransitionResult.Failed("))
            assertTrue(legacy.contains("if (rotationSwitchOwed()) {"), "the rotation backstop stays for a launch that cannot go back")
            assertTrue(legacy.contains("if (SingleRunTraineeGate.mustFailClosed(singleRunTraineeTarget, singleRunTraineeSelectHandled)) {"))
        }

        @Test
        fun `Support Formation goes back before any deck work, and a rotation switch still owed stops it`() {
            val back = deck.indexOf("if (backToTraineeSelectIfOwed(\"Support Formation\")) return TransitionResult.Continue")
            assertTrue(back >= 0)
            assertTrue(back < deck.indexOf("TransitionResult.Failed("))
            val rotation = deck.indexOf("if (rotationSwitchOwed()) {")
            assertTrue(rotation > back)
            assertTrue(deck.indexOf("TransitionResult.Failed(", rotation) > rotation)
        }

        @Test
        fun `Final Confirmation refuses Start Career while a rotation switch is owed`() {
            val confirm = block(navigator, "private fun handlePreRunConfirmation(): TransitionResult {", "\n    /**")
            val owed = confirm.indexOf("if (rotationSwitchOwed()) {\n            return TransitionResult.Failed(")
            assertTrue(owed >= 0)
            assertTrue(owed < confirm.indexOf("tickEventBoostIfOff()"), "before the TP doubling tick")
            assertTrue(owed < confirm.indexOf("ButtonStartCareer.click("))
            // Picking the trainee by hand and pressing Start on this screen would only be refused again.
            assertTrue(confirm.substring(owed).substringBefore("\n        }\n").contains("Go back to Trainee Select or Home in the game, then press Start."))
        }

        @Test
        fun `a rotation launch that reaches Trainee Select clears the switch before it can leave that screen`() {
            val trainee = block(navigator, "private fun handleTraineeSelectScreen(): TransitionResult {", "\n    }\n")
            val cleared = trainee.indexOf("if (!singleRunMode) {\n            StartModule.setRotationSwitchPending(context, false)\n        }")
            assertTrue(cleared >= 0)
            assertTrue(cleared < trainee.indexOf("ButtonNext.click("), "cleared before the first Next")
            // The same split as the check, so the launch that clears is the launch that asks.
            assertTrue(trainee.contains("val singleRunMode = singleRunTraineeTarget.isNotBlank()"))
            val owed = block(navigator, "private fun rotationSwitchOwed(): Boolean =", "\n\n")
            assertTrue(owed.contains("singleRunTraineeTarget.isBlank() &&"))
            assertTrue(owed.trimEnd().endsWith("SettingsHelper.getStringSetting(\"queueState\", \"rotationSwitchPending\") == \"true\""))
        }

        @Test
        fun `the pick is owed for a rotation switch or an unverified single-run trainee, and only a found Back counts`() {
            assertTrue(backOut.contains("val owed = rotationSwitchOwed() || SingleRunTraineeGate.mustFailClosed(singleRunTraineeTarget, singleRunTraineeSelectHandled)"))
            val press = backOut.indexOf("if (!backToTraineeSelect(owed, traineeSelectBacks) || !ButtonBack.click(iu)) return false")
            assertTrue(press >= 0)
            assertTrue(backOut.indexOf("traineeSelectBacks++") > press)
        }

        @Test
        fun `each navigation starts with the full Back budget`() {
            val reset = block(navigator, "        legacyAutoSelectAlreadyDone = false\n", "careerLaunchInitiated = false")
            assertTrue(reset.contains("traineeSelectBacks = 0"))
        }
    }

    @Nested
    @DisplayName("the halt")
    inner class Halt {
        private fun failedOn(state: String, key: String = "") = NavigationResult(success = false, lastDetectedState = state, reasonKey = key)

        @Test
        fun `a navigation that stopped on a setup screen leaves no career in the slot`() {
            val navigatorSetupStates =
                CareerLaunchNavigator.LaunchScreenState.entries
                    .filter { CareerLaunchNavigator.isPreCareerSetupState(it) }
                    .map { it.name }
                    .toSet()
            assertEquals(navigatorSetupStates, CAREER_SETUP_SCREENS, "QueueSkip.CAREER_SETUP_SCREENS must match CareerLaunchNavigator.isPreCareerSetupState")
            for (state in CAREER_SETUP_SCREENS) {
                assertFalse(navigationLeftCareer(careerExpected = true, nav = failedOn(state)), state)
            }
        }

        @Test
        fun `TP restore prompts clear careerStartTapped after a rejected Start Career tap and pre-career refusals claim no career`() {
            val tappedBeforeTpPrompt =
                LaunchLatchUpdate(
                    careerLaunchInitiated = true,
                    newCareerLaunched = true,
                    careerLaunchScreenSeen = true,
                    careerStartTapped = true,
                )
            val onTpDialog =
                applyLaunchStateLatch(
                    detectedState = CareerLaunchNavigator.LaunchScreenState.TP_RESTORE_DIALOG,
                    rosterSelectionPending = false,
                    finalizeToHomeMode = false,
                    launchFlowEntered = true,
                    current = tappedBeforeTpPrompt,
                )
            assertFalse(onTpDialog.careerStartTapped, "TP_RESTORE_DIALOG proves Start Career was bounced for low TP")
            val onTpQuantity =
                applyLaunchStateLatch(
                    detectedState = CareerLaunchNavigator.LaunchScreenState.RECOVER_TP_QUANTITY,
                    rosterSelectionPending = false,
                    finalizeToHomeMode = false,
                    launchFlowEntered = true,
                    current = tappedBeforeTpPrompt,
                )
            assertFalse(onTpQuantity.careerStartTapped, "RECOVER_TP_QUANTITY during launch proves Start Career has not started a career yet")

            for (key in PRE_CAREER_LAUNCH_REFUSAL_KEYS) {
                for (tapped in listOf(false, true)) {
                    assertFalse(
                        navigationLeftCareer(
                            careerExpected = true,
                            nav = NavigationResult(success = false, lastDetectedState = "TP_RESTORE_DIALOG", reasonKey = key, careerStartTapped = tapped),
                        ),
                        "$key (careerStartTapped=$tapped) must never claim a career in flight",
                    )
                }
            }
        }

        @Test
        fun `a navigation that stopped anywhere else keeps what the queue knew`() {
            for (state in listOf("HOME_SCREEN", "UNKNOWN", "TAP_TO_CONTINUE", "QUICK_MODE_PROMPT", "CAREER_SUMMARY", "STOPPED")) {
                assertTrue(navigationLeftCareer(careerExpected = true, nav = failedOn(state)), state)
                assertFalse(navigationLeftCareer(careerExpected = false, nav = failedOn(state)), state)
            }
        }

        @Test
        fun `a failed outer navigation after Start Career was tapped reports a career left in the slot`() {
            for (state in listOf(
                "SCENARIO_SELECT",
                "TRAINEE_SELECT_SCREEN",
                "LEGACY_SELECT_SCREEN",
                "SUPPORT_DECK_SCREEN",
                "PRE_RUN_CONFIRMATION",
                "UNKNOWN",
                "TAP_TO_CONTINUE",
                "QUICK_MODE_PROMPT",
                "WEDGED",
                "INTERRUPTED",
            )) {
                val tapped = NavigationResult(success = false, lastDetectedState = state, careerStartTapped = true)
                val untapped = NavigationResult(success = false, lastDetectedState = state, careerStartTapped = false)
                assertTrue(navigationLeftCareer(careerExpected = false, nav = tapped), "$state after Start Career tap leaves a career in flight")
                assertFalse(navigationLeftCareer(careerExpected = false, nav = untapped), "$state before Start Career tap leaves no career in flight")
            }
            // A Final Confirmation refusal never reports a career in flight even if careerExpected or careerStartTapped was true.
            for (key in FINAL_CONFIRMATION_REFUSAL_KEYS) {
                for (tapped in listOf(false, true)) {
                    assertFalse(
                        navigationLeftCareer(
                            careerExpected = true,
                            nav = NavigationResult(success = false, lastDetectedState = "PRE_RUN_CONFIRMATION", reasonKey = key, careerStartTapped = tapped),
                        ),
                        "$key (careerStartTapped=$tapped)",
                    )
                }
            }
        }

        @Test
        fun `career-end sparks-reroll Restore TP prompt is excluded from launch TP_RESTORE_DIALOG so an unfinalized career stays in flight`() {
            val rerollPrompt = "You need 30 more TP to reroll Sparks. Restore TP?"
            assertFalse(
                isLaunchTpRestorePrompt(
                    ocrBody = rerollPrompt,
                    launchFlowEntered = false,
                    finalizeToHomeMode = false,
                    previousCareerCompleteMode = false,
                    resumeInProgressCareerMode = false,
                ),
                "cold restart on the sparks-reroll Restore TP prompt must never classify as launch TP_RESTORE_DIALOG",
            )
            assertFalse(
                isLaunchTpRestorePrompt(
                    ocrBody = rerollPrompt,
                    launchFlowEntered = false,
                    finalizeToHomeMode = false,
                    previousCareerCompleteMode = false,
                    resumeInProgressCareerMode = true,
                ),
            )
            assertFalse(
                isLaunchTpRestorePrompt(
                    ocrBody = rerollPrompt,
                    launchFlowEntered = true,
                    finalizeToHomeMode = false,
                    previousCareerCompleteMode = false,
                    resumeInProgressCareerMode = false,
                ),
            )
            // Garbled OCR without "reroll Sparks" before Home during finalize, between-run, or resumed-career
            // navigation also stays excluded from launch TP_RESTORE_DIALOG.
            assertFalse(
                isLaunchTpRestorePrompt(
                    ocrBody = "Restore TP?",
                    launchFlowEntered = false,
                    finalizeToHomeMode = true,
                    previousCareerCompleteMode = false,
                    resumeInProgressCareerMode = false,
                ),
            )
            assertFalse(
                isLaunchTpRestorePrompt(
                    ocrBody = "Restore TP?",
                    launchFlowEntered = false,
                    finalizeToHomeMode = false,
                    previousCareerCompleteMode = true,
                    resumeInProgressCareerMode = false,
                ),
            )
            assertFalse(
                isLaunchTpRestorePrompt(
                    ocrBody = "Restore TP?",
                    launchFlowEntered = false,
                    finalizeToHomeMode = false,
                    previousCareerCompleteMode = false,
                    resumeInProgressCareerMode = true,
                ),
            )

            // Launch-flow Restore TP prompts remain classified as TP_RESTORE_DIALOG and keep their pre-career refusal.
            val launchPrompt = "You need 30 more TP to start a Career. Restore TP?"
            assertTrue(
                isLaunchTpRestorePrompt(
                    ocrBody = launchPrompt,
                    launchFlowEntered = true,
                    finalizeToHomeMode = false,
                    previousCareerCompleteMode = false,
                    resumeInProgressCareerMode = false,
                ),
            )
            assertTrue(
                isLaunchTpRestorePrompt(
                    ocrBody = launchPrompt,
                    launchFlowEntered = false,
                    finalizeToHomeMode = false,
                    previousCareerCompleteMode = false,
                    resumeInProgressCareerMode = true,
                ),
            )
            assertTrue(
                isLaunchTpRestorePrompt(
                    ocrBody = "Restore TP?",
                    launchFlowEntered = true,
                    finalizeToHomeMode = false,
                    previousCareerCompleteMode = true,
                    resumeInProgressCareerMode = false,
                ),
            )
            assertFalse(
                isLaunchTpRestorePrompt(
                    ocrBody = "Delete this saved career?",
                    launchFlowEntered = true,
                    finalizeToHomeMode = false,
                    previousCareerCompleteMode = false,
                    resumeInProgressCareerMode = false,
                ),
            )

            val tpDetect =
                navigator
                    .substringAfter("if (ButtonNo.check(iu, sourceBitmap = bitmap)) {")
                    .substringBefore("if (ButtonResume.check(iu, sourceBitmap = bitmap)) {")
            assertTrue(
                tpDetect.contains("classifyTpRestorePrompt("),
                "TP_RESTORE_DIALOG detection must delegate to classifyTpRestorePrompt instead of matching any body containing TP",
            )
            assertTrue(
                navigationLeftCareer(
                    careerExpected = true,
                    nav = NavigationResult(success = false, lastDetectedState = "SPARKS_REROLL_TP_PROMPT", reasonKey = "STUCK_ON_SCREEN"),
                ),
                "routing the sparks-reroll prompt to SPARKS_REROLL_TP_PROMPT keeps an unfinalized career reported as in flight",
            )
        }

        @Test
        fun `sparks-reroll Restore TP prompt is declined with No both inline and on restart without TP_EMPTY`() {
            val rerollPrompt = "You need 30 more TP to reroll Sparks. Restore TP?"
            // Path B: restart on an open sparks-reroll prompt classifies as SPARKS_REROLL in every mode,
            // never LAUNCH (TP_EMPTY), and keeps the career recognized as an open career-end screen.
            for (launchFlow in listOf(false, true)) {
                for (finalize in listOf(false, true)) {
                    for (prevComplete in listOf(false, true)) {
                        for (resume in listOf(false, true)) {
                            assertEquals(
                                TpRestorePromptKind.SPARKS_REROLL,
                                classifyTpRestorePrompt(rerollPrompt, launchFlow, finalize, prevComplete, resume),
                                "reroll prompt must classify as SPARKS_REROLL (launch=$launchFlow, finalize=$finalize, prev=$prevComplete, resume=$resume)",
                            )
                        }
                    }
                }
            }
            // Garbled pre-Home career-end or direct-resume "Restore TP?" also classifies as SPARKS_REROLL.
            assertEquals(
                TpRestorePromptKind.SPARKS_REROLL,
                classifyTpRestorePrompt("Restore TP?", launchFlowEntered = false, finalizeToHomeMode = true, previousCareerCompleteMode = false, resumeInProgressCareerMode = false),
            )
            assertEquals(
                TpRestorePromptKind.SPARKS_REROLL,
                classifyTpRestorePrompt("Restore TP?", launchFlowEntered = false, finalizeToHomeMode = false, previousCareerCompleteMode = true, resumeInProgressCareerMode = false),
            )
            assertEquals(
                TpRestorePromptKind.SPARKS_REROLL,
                classifyTpRestorePrompt("Restore TP?", launchFlowEntered = false, finalizeToHomeMode = false, previousCareerCompleteMode = false, resumeInProgressCareerMode = false, careerInFlightMode = true),
            )
            assertFalse(
                isLaunchTpRestorePrompt("Restore TP?", launchFlowEntered = false, finalizeToHomeMode = false, previousCareerCompleteMode = false, resumeInProgressCareerMode = false, careerInFlightMode = true),
            )
            // Launch-flow Restore TP prompts remain LAUNCH (unchanged TP_EMPTY refusal), and explicit
            // launch wording never misclassifies as SPARKS_REROLL in any mode combination.
            val realLaunchPrompt = "You need 6 more TP to start a Career playthrough. Restore TP?"
            for (launchFlow in listOf(false, true)) {
                for (finalize in listOf(false, true)) {
                    for (prevComplete in listOf(false, true)) {
                        for (resume in listOf(false, true)) {
                            for (inFlight in listOf(false, true)) {
                                assertEquals(
                                    TpRestorePromptKind.LAUNCH,
                                    classifyTpRestorePrompt(realLaunchPrompt, launchFlow, finalize, prevComplete, resume, inFlight),
                                    "launch prompt must classify as LAUNCH, never SPARKS_REROLL (launch=$launchFlow, finalize=$finalize, prev=$prevComplete, resume=$resume, inFlight=$inFlight)",
                                )
                            }
                        }
                    }
                }
            }
            // Receiving TP_RESTORE_DIALOG clears careerStartTapped so a following stuck bail does not claim a career in flight.
            val afterTpDialog =
                applyLaunchStateLatch(
                    detectedState = CareerLaunchNavigator.LaunchScreenState.TP_RESTORE_DIALOG,
                    rosterSelectionPending = false,
                    finalizeToHomeMode = false,
                    launchFlowEntered = false,
                    current = LaunchLatchUpdate(careerLaunchInitiated = true, newCareerLaunched = true, careerLaunchScreenSeen = true, careerStartTapped = true),
                )
            assertFalse(afterTpDialog.careerStartTapped, "TP_RESTORE_DIALOG must clear careerStartTapped")
            assertFalse(
                navigationLeftCareer(
                    careerExpected = false,
                    nav = NavigationResult(success = false, lastDetectedState = "TP_RESTORE_DIALOG", reasonKey = "STUCK_ON_SCREEN", careerLaunched = afterTpDialog.careerStartTapped),
                ),
                "a stuck bail after TP_RESTORE_DIALOG with no expected career must not claim a career in flight",
            )
            assertEquals(
                TpRestorePromptKind.LAUNCH,
                classifyTpRestorePrompt("You need 30 more TP to start a Career. Restore TP?", launchFlowEntered = true, finalizeToHomeMode = false, previousCareerCompleteMode = false, resumeInProgressCareerMode = false),
            )
            assertEquals(
                TpRestorePromptKind.LAUNCH,
                classifyTpRestorePrompt("Restore TP?", launchFlowEntered = true, finalizeToHomeMode = false, previousCareerCompleteMode = true, resumeInProgressCareerMode = false),
            )
            assertEquals(
                TpRestorePromptKind.NONE,
                classifyTpRestorePrompt("Delete this saved career?", launchFlowEntered = true, finalizeToHomeMode = false, previousCareerCompleteMode = false, resumeInProgressCareerMode = false),
            )

            // Restart decline step clicks No once, sets sparksRerollAttempted only when No actually landed,
            // and continues navigation without TP_EMPTY.
            var restartNoClicks = 0
            val decline = declineSparksRerollTpPrompt(clickNo = { restartNoClicks++; true })
            assertEquals(1, restartNoClicks)
            assertTrue(decline.clickedNo)
            assertTrue(decline.markRerollAttempted)
            assertTrue(decline.continuesNavigation)
            val failedDecline = declineSparksRerollTpPrompt(clickNo = { false })
            assertFalse(failedDecline.clickedNo)
            assertFalse(failedDecline.markRerollAttempted, "a missed No click must not mark the reroll handled")
            assertTrue(failedDecline.continuesNavigation)
            assertTrue(CareerLaunchNavigator.isPositiveCareerSignalState(CareerLaunchNavigator.LaunchScreenState.SPARKS_REROLL_TP_PROMPT))
            assertTrue(CareerLaunchNavigator.LaunchScreenState.SPARKS_REROLL_TP_PROMPT in BetweenRunRecovery.CAREER_END_STATES)

            // Path A: inline reroll unavailable dismiss clicks No first (and skips Cancel when No hits),
            // falling back to Cancel only when No is absent (spend-confirmation dialog).
            var noClicks = 0
            var cancelClicks = 0
            assertTrue(
                dismissUnavailableRerollPrompt(
                    clickNo = { noClicks++; true },
                    clickCancel = { cancelClicks++; true },
                ),
            )
            assertEquals(1, noClicks)
            assertEquals(0, cancelClicks)
            assertTrue(
                dismissUnavailableRerollPrompt(
                    clickNo = { noClicks++; false },
                    clickCancel = { cancelClicks++; true },
                ),
            )
            assertEquals(2, noClicks)
            assertEquals(1, cancelClicks)

            // Wiring checks: detection routes to SPARKS_REROLL_TP_PROMPT, handleState dispatches it,
            // handler never returns TP_EMPTY, and inline fallback uses dismissUnavailableRerollPrompt.
            val tpDetect =
                navigator
                    .substringAfter("if (ButtonNo.check(iu, sourceBitmap = bitmap)) {")
                    .substringBefore("if (ButtonResume.check(iu, sourceBitmap = bitmap)) {")
            assertTrue(
                tpDetect.contains("classifyTpRestorePrompt(body, launchFlowEntered, finalizeToHomeMode, previousCareerCompleteMode, resumeInProgressCareerMode, careerInFlightMode)") &&
                    tpDetect.contains("return LaunchScreenState.SPARKS_REROLL_TP_PROMPT"),
                "detectScreenState must pass careerInFlightMode into classifyTpRestorePrompt and route sparks-reroll Restore TP prompts to SPARKS_REROLL_TP_PROMPT",
            )
            val inlineFallback =
                navigator
                    .substringAfter("The spend was not available (dialog never opened, or TP is short with item restore off/exhausted).")
                    .substringBefore("return TransitionResult.Continue")
            assertTrue(
                inlineFallback.contains("dismissUnavailableRerollPrompt(") && inlineFallback.contains("ButtonNo.click(iu)"),
                "inline reroll fallback must decline a No/Restore prompt with ButtonNo instead of only clicking ButtonCancel",
            )
            assertTrue(
                navigator.contains("LaunchScreenState.SPARKS_REROLL_TP_PROMPT -> handleSparksRerollTpPrompt()"),
                "handleState must dispatch SPARKS_REROLL_TP_PROMPT to handleSparksRerollTpPrompt()",
            )
            val handler =
                navigator
                    .substringAfter("private fun handleSparksRerollTpPrompt(): TransitionResult {")
                    .substringBefore("\n    }\n")
            assertTrue(handler.contains("declineSparksRerollTpPrompt(clickNo = { ButtonNo.click(iu) })"))
            assertTrue(handler.contains("SparkTxState.SPEND_APPROVED") && handler.contains(".declineSpend("))
            assertTrue(handler.contains("if (step.markRerollAttempted) sparksRerollAttempted = true"))
            assertTrue(handler.contains("return TransitionResult.Continue"))
            assertFalse(handler.contains("TP_EMPTY"), "sparks-reroll TP prompt must never return TP_EMPTY")
            val sparksScreen =
                navigator
                    .substringAfter("val approved = liveTransaction.approveSpend(verdict.reason)")
                    .substringBefore("private fun handleSparksRerollTpPrompt()")
            assertTrue(
                sparksScreen.contains("finally {\n            if (liveTransaction.state == SparkTxState.SPEND_APPROVED) {\n                liveTransaction.declineSpend("),
                "handleSparksScreen must decline an unconfirmed SPEND_APPROVED transaction if an exception aborts mid-spend",
            )
        }

        @Test
        fun `both launch-failure halts read the failed screen before claiming a career`() {
            assertTrue(startModule.contains("queueHaltCareerInFlight = navigationLeftCareer(resumeReEntersCareer || navResult.careerResumed, navResult)"), "cold start")
            assertTrue(startModule.contains("queueHaltCareerInFlight = navigationLeftCareer(careerInSlot || navResult.careerResumed, navResult)"), "between runs")
            assertFalse(startModule.contains("queueHaltCareerInFlight = resumeReEntersCareer || navResult.careerResumed\n"))
        }
    }
}
