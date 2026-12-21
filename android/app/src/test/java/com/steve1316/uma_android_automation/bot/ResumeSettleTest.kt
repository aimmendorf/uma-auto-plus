package com.steve1316.uma_android_automation.bot

import com.steve1316.uma_android_automation.CareerLaunchNavigator
import com.steve1316.uma_android_automation.StartModule
import com.steve1316.uma_android_automation.utils.FixturePng
import com.steve1316.uma_android_automation.utils.SparkPixelSampler
import com.steve1316.uma_android_automation.utils.grandConcertLessonConfirmationPresent
import com.steve1316.uma_android_automation.utils.grandConcertLessonListPresent
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import java.io.File

/** A run start that finds a career on a turn-committing confirmation or an in-career list cancels or backs out of it, never confirms. */
@DisplayName("Settling a career found on a sub-screen at run start")
class ResumeSettleTest {
    private fun step(screen: ResumeScreen) = resumeSettleStep(screen)?.action

    @Nested
    @DisplayName("the decision")
    inner class Decision {
        @Test
        fun `every turn-committing confirmation with a Cancel is cancelled`() {
            for (title in listOf("Rest", "Rest & Recreation", "Recreation", "Choose Recreation Partner", "Infirmary", "Race Details", "Confirm Use")) {
                assertEquals(ResumeSettleAction.CANCEL, step(ResumeScreen(dialogTitle = title, cancel = true)), title)
            }
        }

        @Test
        fun `resumed Purchase Alarm Clock dialog cancels unless Alarm Clock settings allow the buy`() {
            assertEquals(
                ResumeSettleAction.CANCEL,
                step(ResumeScreen(dialogTitle = "Purchase Alarm Clock", cancel = true, allowAlarmClockPurchase = false)),
                "Purchase Alarm Clock must cancel on restart when policy does not allow unconditional buying",
            )
            assertNull(
                step(ResumeScreen(dialogTitle = "Purchase Alarm Clock", cancel = true, allowAlarmClockPurchase = true)),
                "Purchase Alarm Clock is left alone when Alarm Clock settings allow the buy",
            )
            assertNull(step(ResumeScreen(dialogTitle = "Purchase Alarm Clock", cancel = false, allowAlarmClockPurchase = false)))
        }

        @Test
        fun `a confirmation whose Cancel is not seen is left alone`() {
            assertNull(step(ResumeScreen(dialogTitle = "Rest")))
            assertNull(step(ResumeScreen(dialogTitle = "Confirmation", learn = true)))
            assertNull(step(ResumeScreen(grandConcertDialog = true)))
        }

        @Test
        fun `a Learn confirmation is cancelled, the other Confirmation dialogs are left to the campaign`() {
            assertEquals(ResumeSettleAction.CANCEL, step(ResumeScreen(dialogTitle = "Confirmation", learn = true, cancel = true)))
            // Borrow card, concert skip and the Unity Cup Begin Showdown share the title without Learn.
            assertNull(step(ResumeScreen(dialogTitle = "Confirmation", cancel = true)))
        }

        @Test
        fun `a Grand Concert lesson confirmation is cancelled`() {
            assertEquals(ResumeSettleAction.CANCEL, step(ResumeScreen(grandConcertDialog = true, cancel = true)))
        }

        @Test
        fun `the Race List, lesson list, and mid-career Skill List are settled only with their Back seen`() {
            assertEquals(ResumeSettleAction.BACK, step(ResumeScreen(raceList = true, back = true)))
            assertEquals(ResumeSettleAction.BACK, step(ResumeScreen(grandConcertLessonList = true, back = true)))
            assertEquals(ResumeSettleAction.RESET_AND_BACK, step(ResumeScreen(midCareerSkillList = true, back = true)))
            assertNull(step(ResumeScreen(raceList = true)))
            assertNull(step(ResumeScreen(grandConcertLessonList = true)))
            assertNull(step(ResumeScreen(midCareerSkillList = true)))
        }

        @Test
        fun `a Back or Cancel on any other screen is not pressed`() {
            // The Training selection screen (its own back-out owns it), the career-end skill list, and Home all carry Back;
            // other dialogs carry Cancel.
            assertNull(step(ResumeScreen(back = true, cancel = true, learn = true)))
            for (title in listOf("Unity Cup", "Notices", "Skills Learned", "Race Result", "Shop", "Training Items")) {
                assertNull(step(ResumeScreen(dialogTitle = title, cancel = true, back = true)), title)
            }
        }

        @Test
        fun `a commit dialog wins over a list behind it`() {
            assertEquals(ResumeSettleAction.CANCEL, step(ResumeScreen(dialogTitle = "Race Details", raceList = true, cancel = true, back = true)))
            assertEquals(ResumeSettleAction.CANCEL, step(ResumeScreen(grandConcertDialog = true, grandConcertLessonList = true, cancel = true, back = true)))
        }

        @Test
        fun `only non-committing Cancel, Back, Reset then Back, and gated Skill List discard-exit OK actions exist`() {
            assertEquals(listOf("Cancel", "Back", "Reset then Back", "OK"), ResumeSettleAction.entries.map { it.button })
            assertNull(
                resumeSettleStep(ResumeScreen(dialogTitle = "Confirm", ok = true, cancel = true), afterSkillListBack = false),
                "standalone Confirm dialog without a preceding Skill List Back must never be confirmed",
            )
            assertEquals(
                ResumeSettleAction.CONFIRM_DISCARD_EXIT,
                resumeSettleStep(ResumeScreen(dialogTitle = "Confirm", ok = true, cancel = true), afterSkillListBack = true)?.action,
                "Confirm exit dialog immediately after Skill List Back is confirmed to exit without buying",
            )
            assertEquals(
                ResumeSettleAction.CANCEL,
                resumeSettleStep(ResumeScreen(dialogTitle = "Purchase Alarm Clock", ok = true, cancel = true), afterSkillListBack = true)?.action,
                "Purchase Alarm Clock still cancels rather than matching CONFIRM_DISCARD_EXIT",
            )
            assertNull(
                resumeSettleStep(ResumeScreen(dialogTitle = "Confirmation", ok = true, cancel = true), afterSkillListBack = true),
                "non-Confirm dialogs never match CONFIRM_DISCARD_EXIT even after Skill List Back",
            )
            assertEquals("Reset then Back", resumeSettleActionLabel(ResumeSettleAction.RESET_AND_BACK, resetPressed = true))
            assertEquals("Back", resumeSettleActionLabel(ResumeSettleAction.RESET_AND_BACK, resetPressed = false))
            assertEquals("OK", resumeSettleActionLabel(ResumeSettleAction.CONFIRM_DISCARD_EXIT, resetPressed = false))
        }
    }

    private fun settle(screens: MutableList<ResumeScreen?>, pressLands: Boolean = true): Pair<Int, List<ResumeSettleAction>> {
        val pressed = mutableListOf<ResumeSettleAction>()
        val presses =
            settleResumedCareer(
                readScreen = { screens.first() ?: ResumeScreen() },
                press = {
                    pressed += it.action
                    if (pressLands) screens.removeAt(0)
                    pressLands
                },
                settle = {},
                onTrainingMenu = { screens.first() == null },
            )
        return presses to pressed
    }

    private val rest = ResumeScreen(dialogTitle = "Rest", cancel = true)
    private val raceList = ResumeScreen(raceList = true, back = true)
    private val raceDetails = ResumeScreen(dialogTitle = "Race Details", raceList = true, cancel = true, back = true)

    @Nested
    @DisplayName("the loop")
    inner class Loop {
        @Test
        fun `one press that returns the training menu ends it`() {
            assertEquals(1 to listOf(ResumeSettleAction.CANCEL), settle(mutableListOf(rest, null)))
        }

        @Test
        fun `resuming on Choose Recreation Partner cancels both partner picker and outer Recreation`() {
            val partnerPicker = ResumeScreen(dialogTitle = "Choose Recreation Partner", cancel = true)
            val outerRecreation = ResumeScreen(dialogTitle = "Recreation", cancel = true)
            assertEquals(
                2 to listOf(ResumeSettleAction.CANCEL, ResumeSettleAction.CANCEL),
                settle(mutableListOf(partnerPicker, outerRecreation, null)),
            )
        }

        @Test
        fun `Training and Rest visible behind a modal dialog do not end resume settle early`() {
            val screens =
                mutableListOf<ResumeScreen?>(
                    ResumeScreen(dialogTitle = "Choose Recreation Partner", cancel = true),
                    ResumeScreen(dialogTitle = "Recreation", cancel = true),
                    null,
                )
            val pressed = mutableListOf<ResumeSettleAction>()
            val presses =
                settleResumedCareer(
                    readScreen = { screens.first() ?: ResumeScreen() },
                    press = {
                        pressed += it.action
                        screens.removeAt(0)
                        true
                    },
                    settle = {},
                    onTrainingMenu = {
                        // Even when Training and Rest match through the modal scrim on Simple
                        // graphics, an open dialog banner must keep settling until both layers close.
                        isUnobstructedTrainingMenu(
                            dialogVisible = screens.first()?.dialogTitle != null,
                            trainingVisible = { true },
                            restVisible = { true },
                            raceDayRibbonVisible = { false },
                        )
                    },
                )
            assertEquals(2, presses, "settle must cancel both Choose Recreation Partner and outer Recreation")
            assertEquals(listOf(ResumeSettleAction.CANCEL, ResumeSettleAction.CANCEL), pressed)
            assertNull(screens.first(), "both modal layers closed before returning to the Main screen")

            var checkedBehindModal = false
            assertEquals(
                false,
                isUnobstructedTrainingMenu(
                    dialogVisible = true,
                    trainingVisible = {
                        checkedBehindModal = true
                        true
                    },
                    restVisible = { true },
                    raceDayRibbonVisible = { true },
                ),
            )
            assertEquals(false, checkedBehindModal, "dialog banner short-circuits backdrop button checks")
            assertTrue(
                isUnobstructedTrainingMenu(
                    dialogVisible = false,
                    trainingVisible = { false },
                    restVisible = { true },
                    raceDayRibbonVisible = { false },
                ),
            )
        }

        @Test
        fun `a dialog over a list is cancelled, then the list is backed out of`() {
            assertEquals(2 to listOf(ResumeSettleAction.CANCEL, ResumeSettleAction.BACK), settle(mutableListOf(raceDetails, raceList, null)))
        }

        @Test
        fun `resuming on a mid-career Learn confirmation cancels it, then resets pending picks and backs out to the training menu`() {
            val learnConfirmOverSkillList =
                ResumeScreen(
                    dialogTitle = "Confirmation",
                    midCareerSkillList = true,
                    cancel = true,
                    back = true,
                    learn = true,
                )
            val midCareerSkillList = ResumeScreen(midCareerSkillList = true, back = true)
            assertEquals(
                2 to listOf(ResumeSettleAction.CANCEL, ResumeSettleAction.RESET_AND_BACK),
                settle(mutableListOf(learnConfirmOverSkillList, midCareerSkillList, null)),
            )
            // If Back opens the Skill List exit confirmation ("Confirm", OK + Cancel), settle confirms exit and reaches the training menu.
            val exitConfirm = ResumeScreen(dialogTitle = "Confirm", ok = true, cancel = true)
            assertEquals(
                3 to listOf(ResumeSettleAction.CANCEL, ResumeSettleAction.RESET_AND_BACK, ResumeSettleAction.CONFIRM_DISCARD_EXIT),
                settle(mutableListOf(learnConfirmOverSkillList, midCareerSkillList, exitConfirm, null)),
            )
            // A standalone "Confirm" dialog at startup (no prior Skill List Back) is never clicked with OK.
            assertEquals(0 to emptyList<ResumeSettleAction>(), settle(mutableListOf(exitConfirm, null)))
            // Career-end Skill List has no Log button (midCareerSkillList = false), so it is left alone for career-end skill buying.
            assertEquals(0 to emptyList<ResumeSettleAction>(), settle(mutableListOf(ResumeScreen(midCareerSkillList = false, back = true), null)))
        }

        @Test
        fun `nothing is pressed on a screen with nothing to settle`() {
            assertEquals(0 to emptyList<ResumeSettleAction>(), settle(mutableListOf(ResumeScreen(back = true), null)))
            assertEquals(0 to emptyList<ResumeSettleAction>(), settle(mutableListOf(null)))
        }

        @Test
        fun `it stops after three presses`() {
            assertEquals(MAX_RESUME_SETTLE_ACTIONS, settle(mutableListOf(rest, rest, rest, rest, rest, null)).first)
            assertEquals(3, MAX_RESUME_SETTLE_ACTIONS)
        }

        @Test
        fun `it stops once the training menu is back, even if the capture still reads something to settle`() {
            var presses = 0
            val total =
                settleResumedCareer(
                    readScreen = { rest },
                    press = {
                        presses++
                        true
                    },
                    settle = {},
                    onTrainingMenu = { presses >= 1 },
                )
            assertEquals(1, total)
            assertEquals(1, presses)
        }

        @Test
        fun `a press that is not found ends it without a retry`() {
            assertEquals(0 to listOf(ResumeSettleAction.CANCEL), settle(mutableListOf(rest, null), pressLands = false))
        }

        @Test
        fun `a press that lands on another screen with nothing to settle ends it`() {
            assertEquals(1 to listOf(ResumeSettleAction.BACK), settle(mutableListOf(raceList, ResumeScreen(dialogTitle = "Notices", cancel = true))))
        }

        @Test
        fun `replaced exit dialog such as Purchase Alarm Clock receives no OK tap during resume settle`() {
            val screens =
                mutableListOf(
                    ResumeScreen(midCareerSkillList = true, back = true),
                    ResumeScreen(dialogTitle = "Confirm", ok = true, cancel = true),
                )
            var okClicks = 0
            val presses =
                settleResumedCareer(
                    readScreen = { screens.firstOrNull() ?: ResumeScreen() },
                    press = { step ->
                        if (step.action == ResumeSettleAction.CONFIRM_DISCARD_EXIT) {
                            confirmValidatedSkillListExit(
                                isStopped = { false },
                                capture = { "alarm_clock_frame" },
                                inspect = {
                                    SkillListExitDialogRead(
                                        bannerVisible = true,
                                        dialogTitle = "Purchase Alarm Clock",
                                        hasOk = true,
                                        hasCancel = true,
                                    )
                                },
                                clickOk = {
                                    okClicks++
                                    true
                                },
                            )
                        } else {
                            screens.removeAt(0)
                            true
                        }
                    },
                    settle = {},
                    onTrainingMenu = { false },
                )
            assertEquals(1, presses, "only RESET_AND_BACK succeeds; replaced OK dialog must abort the press")
            assertEquals(0, okClicks, "Purchase Alarm Clock replacing Confirm must never receive an OK tap")
        }

        @Test
        fun `validated Skill List exit dialog passes the exact checked frame to OK and rejects missing banner or Cancel`() {
            val validatedFrame = Any()
            var clickedFrame: Any? = null
            val clicked =
                confirmValidatedSkillListExit(
                    isStopped = { false },
                    capture = { validatedFrame },
                    inspect = {
                        SkillListExitDialogRead(
                            bannerVisible = true,
                            dialogTitle = "Confirm",
                            hasOk = true,
                            hasCancel = true,
                        )
                    },
                    clickOk = { frame ->
                        clickedFrame = frame
                        true
                    },
                )
            assertTrue(clicked)
            assertTrue(clickedFrame === validatedFrame, "clickOk must receive the exact capture that was validated")

            for (invalid in listOf(
                SkillListExitDialogRead(bannerVisible = false, dialogTitle = "Confirm", hasOk = true, hasCancel = true),
                SkillListExitDialogRead(bannerVisible = true, dialogTitle = "Confirm", hasOk = true, hasCancel = false),
                SkillListExitDialogRead(bannerVisible = true, dialogTitle = null, hasOk = true, hasCancel = true),
            )) {
                var invalidClicks = 0
                assertFalse(
                    confirmValidatedSkillListExit(
                        isStopped = { false },
                        capture = { Any() },
                        inspect = { invalid },
                        clickOk = {
                            invalidClicks++
                            true
                        },
                    ),
                )
                assertEquals(0, invalidClicks)
            }
        }

        @Test
        fun `resume settle press log still records Reset when Back fails`() {
            val step = ResumeSettleStep(ResumeSettleAction.RESET_AND_BACK, "the mid-career Skill List")
            val resetOnlyLog = resumeSettlePressLog(step, resetPressed = true, pressed = false)
            assertTrue(resetOnlyLog != null && resetOnlyLog.contains("Pressed Reset") && resetOnlyLog.contains("Back was not pressed"))
            assertTrue(resumeSettlePressLog(step, resetPressed = true, pressed = true)!!.contains("Pressed Reset then Back"))
            assertTrue(resumeSettlePressLog(step, resetPressed = false, pressed = true)!!.contains("Pressed Back"))
            assertNull(resumeSettlePressLog(step, resetPressed = false, pressed = false))
        }

        @Test
        fun `startup settle marks career started immediately before a press or wait throws so queue state stays intact`() {
            var careerStartedOnPressThrow = false
            assertThrows(IllegalStateException::class.java) {
                runStartupResumeSettle(
                    isMiscTask = false,
                    readScreen = { ResumeScreen(midCareerSkillList = true, back = true) },
                    press = { throw IllegalStateException("press failed mid-settle") },
                    settle = {},
                    onTrainingMenu = { false },
                    markCareerStarted = { careerStartedOnPressThrow = true },
                )
            }
            assertTrue(careerStartedOnPressThrow, "careerStarted must be set before press throws")

            val retryInFlight =
                com.steve1316.uma_android_automation.StartModule.retryCareerInFlight(
                    runReEntersCareer = false,
                    firstAttemptCareerStarted = careerStartedOnPressThrow,
                )
            assertTrue(retryInFlight, "retry after mid-settle throw must stay in career-in-flight mode")
            val failedRetryNav =
                TaskResult.Error(
                    TaskResultCode.TASK_RESULT_QUEUE_NAVIGATION_FAILED,
                    "retry nav failed",
                    reasonKey = "STUCK_ON_SCREEN",
                    careerStarted = false,
                )
            assertFalse(
                com.steve1316.uma_android_automation.StartModule.navigationFailedBeforeCareer(failedRetryNav, careerInFlight = retryInFlight),
                "queue state must be kept rather than cleared or rewound after career evidence before throw",
            )

            var careerStartedOnSettleThrow = false
            assertThrows(RuntimeException::class.java) {
                runStartupResumeSettle(
                    isMiscTask = false,
                    readScreen = { ResumeScreen(dialogTitle = "Rest", cancel = true) },
                    press = { true },
                    settle = { throw RuntimeException("connection lost during settle wait") },
                    onTrainingMenu = { false },
                    markCareerStarted = { careerStartedOnSettleThrow = true },
                )
            }
            assertTrue(careerStartedOnSettleThrow, "careerStarted must be set before settle wait throws")
        }

        @Test
        fun `startup settle skips screen reads and presses completely for misc tasks`() {
            var reads = 0
            var presses = 0
            var marked = false
            val observed =
                runStartupResumeSettle(
                    isMiscTask = true,
                    readScreen = {
                        reads++
                        ResumeScreen(midCareerSkillList = true, back = true)
                    },
                    press = {
                        presses++
                        true
                    },
                    settle = {},
                    onTrainingMenu = { false },
                    markCareerStarted = { marked = true },
                )
            assertFalse(observed)
            assertEquals(0, reads, "misc tasks must never read resume settle screens")
            assertEquals(0, presses, "misc tasks must never press resume settle buttons")
            assertFalse(marked, "misc tasks must never mark a career started")
        }

        @Test
        fun `skill list exit aborts before Reset, Back, and Confirm OK whenever stop is raised at any step`() {
            fun runExitScenario(
                initialStopped: Boolean = false,
                resetReturns: Boolean = true,
                backReturns: Boolean = true,
                stopDuringReset: Boolean = false,
                stopDuringResetWait: Boolean = false,
                stopDuringBackWait: Boolean = false,
                stopDuringDialogCapture: Boolean = false,
                stopDuringDialogOcr: Boolean = false,
                dialogPresent: Boolean = true,
                okReturns: Boolean = true,
            ): Pair<Boolean, List<String>> {
                var stopped = initialStopped
                val actions = mutableListOf<String>()
                val validatedFrame = Any()
                val ok =
                    com.steve1316.uma_android_automation.CareerLaunchNavigator.executeSkillListExit(
                        isStopped = { stopped },
                        clickReset = {
                            if (stopDuringReset) stopped = true
                            if (resetReturns) actions += "reset"
                            resetReturns
                        },
                        waitAfterReset = { if (stopDuringResetWait) stopped = true },
                        clickBack = {
                            if (backReturns) actions += "back"
                            backReturns
                        },
                        waitAfterBack = { if (stopDuringBackWait) stopped = true },
                        confirmExitDialog = {
                            confirmValidatedSkillListExitResult(
                                isStopped = { stopped },
                                capture = {
                                    if (stopDuringDialogCapture) stopped = true
                                    validatedFrame
                                },
                                inspect = {
                                    if (stopDuringDialogOcr) stopped = true
                                    SkillListExitDialogRead(
                                        bannerVisible = dialogPresent,
                                        dialogTitle = if (dialogPresent) "Confirm" else null,
                                        hasOk = dialogPresent,
                                        hasCancel = dialogPresent,
                                    )
                                },
                                clickOk = { frame ->
                                    assertTrue(frame === validatedFrame)
                                    actions += "ok"
                                    okReturns
                                },
                            )
                        },
                        waitAfterConfirm = { actions += "waitAfterConfirm" },
                    )
                return ok to actions
            }

            // 1. Stop raised during detection before entry -> zero taps.
            assertEquals(false to emptyList<String>(), runExitScenario(initialStopped = true))
            // 2. Stop raised during post-Reset wait -> Reset only, no Back or OK.
            assertEquals(false to listOf("reset"), runExitScenario(stopDuringResetWait = true))
            // 3. Reset absent/false and stop raised -> zero taps (no unchecked Back).
            assertEquals(false to emptyList<String>(), runExitScenario(resetReturns = false, stopDuringReset = true))
            // 4. Stop raised during post-Back wait -> Reset + Back, no dialog capture or OK.
            assertEquals(false to listOf("reset", "back"), runExitScenario(stopDuringBackWait = true))
            // 5. Stop raised during dialog capture -> returns false, no OCR, OK, or confirm wait.
            assertEquals(false to listOf("reset", "back"), runExitScenario(stopDuringDialogCapture = true))
            // 6. Stop raised during dialog OCR/matching -> returns false, no OK tap or confirm wait.
            assertEquals(false to listOf("reset", "back"), runExitScenario(stopDuringDialogOcr = true))
            // 7. Exit dialog present but OK rejected -> returns false and skips confirm wait.
            assertEquals(false to listOf("reset", "back", "ok"), runExitScenario(okReturns = false))
            // 8. Normal Reset+Back exit with no popup -> returns true without OK or confirm wait.
            assertEquals(true to listOf("reset", "back"), runExitScenario(dialogPresent = false))
            // 9. Failed Back -> no dialog confirm tap.
            assertEquals(false to listOf("reset"), runExitScenario(backReturns = false))
            // 10. Happy path -> Reset, Back, validated OK on exact frame, and confirm wait.
            assertEquals(true to listOf("reset", "back", "ok", "waitAfterConfirm"), runExitScenario())
        }

        @Test
        fun `executeResumeSettlePress honours stop before Reset, Back, and Cancel even when Reset fails`() {
            val step = ResumeSettleStep(ResumeSettleAction.RESET_AND_BACK, "the mid-career Skill List")

            // 1. Stop raised before entry -> zero Reset and zero Back taps.
            var resetCalls = 0
            var backCalls = 0
            assertFalse(
                executeResumeSettlePress(
                    step = step,
                    isStopped = { true },
                    clickCancel = { true },
                    clickReset = {
                        resetCalls++
                        true
                    },
                    waitAfterReset = {},
                    clickBack = {
                        backCalls++
                        true
                    },
                    confirmDiscardExit = { true },
                ),
            )
            assertEquals(0, resetCalls)
            assertEquals(0, backCalls)

            // 2. Reset fails (returns false) while stop arrives -> skips post-Reset wait AND skips Back.
            var stopped = false
            assertFalse(
                executeResumeSettlePress(
                    step = step,
                    isStopped = { stopped },
                    clickCancel = { true },
                    clickReset = {
                        resetCalls++
                        stopped = true
                        false
                    },
                    waitAfterReset = {},
                    clickBack = {
                        backCalls++
                        true
                    },
                    confirmDiscardExit = { true },
                ),
            )
            assertEquals(1, resetCalls)
            assertEquals(0, backCalls, "Back must not run when stop arrived during a failed Reset")

            // 3. Reset succeeds, stop arrives during post-Reset wait -> skips Back and logs Reset only.
            stopped = false
            val logs = mutableListOf<String>()
            assertFalse(
                executeResumeSettlePress(
                    step = step,
                    isStopped = { stopped },
                    clickCancel = { true },
                    clickReset = { true },
                    waitAfterReset = { stopped = true },
                    clickBack = {
                        backCalls++
                        true
                    },
                    confirmDiscardExit = { true },
                    onLog = { logs += it },
                ),
            )
            assertEquals(0, backCalls)
            assertEquals(1, logs.size)
            assertTrue(logs.single().contains("Pressed Reset, but Back was not pressed."))
        }

        @Test
        fun `executeResumeSettlePress logs Reset without Back when Stop interrupts during Reset tap dispatch`() {
            val step = ResumeSettleStep(ResumeSettleAction.RESET_AND_BACK, "the mid-career Skill List")

            // 1. Stop interrupts inside Reset tap dispatch (after onTapStarted fired) -> Back does not run and Reset-without-Back is logged.
            var backCalls = 0
            val interruptedLogs = mutableListOf<String>()
            var tapStarted = false
            org.junit.jupiter.api.Assertions.assertThrows(InterruptedException::class.java) {
                executeResumeSettlePress(
                    step = step,
                    isStopped = { false },
                    clickCancel = { true },
                    clickReset = {
                        tapStarted = true
                        throw InterruptedException("stop during Reset tap")
                    },
                    resetTapStarted = { tapStarted },
                    waitAfterReset = {},
                    clickBack = {
                        backCalls++
                        true
                    },
                    confirmDiscardExit = { true },
                    onLog = { interruptedLogs += it },
                )
            }
            assertEquals(0, backCalls)
            assertEquals(1, interruptedLogs.size)
            assertTrue(interruptedLogs.single().contains("Pressed Reset, but Back was not pressed."))

            // 2. Stop interrupts BEFORE Reset tap dispatch (e.g. during lookup or foreground wait) -> no false Reset log.
            val preTapLogs = mutableListOf<String>()
            tapStarted = false
            org.junit.jupiter.api.Assertions.assertThrows(InterruptedException::class.java) {
                executeResumeSettlePress(
                    step = step,
                    isStopped = { false },
                    clickCancel = { true },
                    clickReset = { throw InterruptedException("stop before Reset tap") },
                    resetTapStarted = { tapStarted },
                    waitAfterReset = {},
                    clickBack = {
                        backCalls++
                        true
                    },
                    confirmDiscardExit = { true },
                    onLog = { preTapLogs += it },
                )
            }
            assertEquals(0, backCalls)
            assertTrue(preTapLogs.isEmpty(), "interrupted before Reset tap dispatch must not claim Reset was pressed")
        }
    }

    @Nested
    @DisplayName("the Grand Concert captures")
    inner class GrandConcertCaptures {
        private fun sampler(resource: String): SparkPixelSampler {
            val png = requireNotNull(javaClass.getResourceAsStream(resource)) { "missing fixture $resource" }.use { FixturePng.read(it) }
            return SparkPixelSampler { x, y -> png.getRGB(x, y) }
        }

        private fun facts(resource: String, cancel: Boolean, back: Boolean = false, title: String? = null, learn: Boolean = false): ResumeScreen {
            val s = sampler(resource)
            return ResumeScreen(
                dialogTitle = title,
                grandConcertDialog = grandConcertLessonConfirmationPresent(s),
                grandConcertLessonList = grandConcertLessonListPresent(s),
                cancel = cancel,
                back = back,
                learn = learn,
            )
        }

        private fun gc(name: String) = "/fixtures/grandconcert/$name.png"

        // Titles as the captures show them ("Schedule" matches the known title "Schedule Race").
        @Test
        fun `the Learn and Schedule confirmations are cancelled`() {
            assertEquals(ResumeSettleAction.CANCEL, step(facts(gc("learn_confirm_technique"), cancel = true, title = "Confirmation", learn = true)))
            for (name in listOf("schedule_confirm_technique", "schedule_confirm_song")) {
                assertEquals(ResumeSettleAction.CANCEL, step(facts(gc(name), cancel = true, title = "Schedule Race")), name)
            }
        }

        @Test
        fun `the lesson lists are backed out of`() {
            for (name in listOf("song_list", "technique_list", "song_list_scheduled")) {
                assertEquals(ResumeSettleAction.BACK, step(facts(gc(name), cancel = false, back = true)), name)
            }
        }

        @Test
        fun `the career, concert and career-end screens are left to the campaign`() {
            for (name in listOf("career_main_turn1", "career_after_training", "career_scheduled", "concert_pending", "career_complete", "bonuses_updated", "concert_info", "scheduling_complete", "concert_playback", "concert_overview")) {
                assertNull(step(facts(gc(name), cancel = false)), name)
            }
            assertNull(step(facts(gc("concert_on_stage"), cancel = false, back = true)), "the stage's Back is not a lesson list")
            assertNull(step(facts(gc("training_guts_before"), cancel = false, back = true)), "Training selection belongs to the Training selection back-out")
        }

        @Test
        fun `a full-height green dialog with Cancel that is not a lesson confirmation is left alone`() {
            assertNull(step(facts(gc("final_confirmation"), cancel = true, title = "Final Confirmation")), "the launch Final Confirmation")
            for (name in listOf("concert_confirm", "grand_confirm_checked", "grand_confirm_unchecked")) {
                assertNull(step(facts(gc(name), cancel = true)), name)
            }
            for (name in listOf("confirm_reroll_dialog", "confirmation_original", "keep_confirmation_guts2", "keep_confirmation_medium3", "keep_confirmation_plain")) {
                assertNull(step(facts("/fixtures/sparks/$name.png", cancel = true, title = "Confirmation")), "spark $name")
            }
        }

        @Test
        fun `the skill list's Learn confirmation is not a lesson confirmation`() {
            val skill = facts("/fixtures/skilllist/skill_list_confirmation_top.png", cancel = true, title = "Confirmation")
            assertTrue(!skill.grandConcertDialog)
            assertNull(step(skill), "the lesson rule does not fire")
            assertEquals(ResumeSettleAction.CANCEL, step(skill.copy(learn = true)))
        }

        @Test
        fun `the Options dialog is never cancelled as a lesson confirmation, though a section header bar fools the pill`() {
            for (name in listOf("options_skip_settings_top", "options_career_scenario_top", "options_career_scenario_on_top")) {
                val options = facts("/fixtures/resumesettle/$name.png", cancel = true, title = "Options")
                assertTrue(options.grandConcertDialog, "$name: the green section header bar reads as a lesson pill")
                assertNull(step(options), name)
                assertEquals(ResumeSettleAction.CANCEL, step(options.copy(dialogTitle = null)), "$name: only the title keeps it out")
            }
        }

        @Test
        fun `career-end Umamusume Details card and Skill Evolution dialog never abort resume as unsettled lesson confirmations`() {
            // Real Grand Concert career-end "Umamusume Details" card: green header + sky blue at the pill sample, Close-only (no Cancel).
            val detailsSampler = sampler("/fixtures/resumesettle/umamusume_details_top.png")
            assertTrue(grandConcertLessonConfirmationPresent(detailsSampler), "probe matches the green header + sky-blue backdrop on Umamusume Details")
            val detailsTitled = ResumeScreen(dialogTitle = "Umamusume Details", grandConcertDialog = true, cancel = false)
            val detailsUnread = ResumeScreen(dialogTitle = null, grandConcertDialog = true, cancel = false)
            assertNull(step(detailsTitled))
            assertNull(step(detailsUnread))
            assertEquals(false, hasUnsettledResumeCommitDialog(detailsTitled), "Close-only Umamusume Details card must be handed to navigation, not aborted")
            assertEquals(false, hasUnsettledResumeCommitDialog(detailsUnread), "Umamusume Details with unread title and no Cancel must not abort")

            // Two-skill Skill Evolution dialog also fools the lesson pill probe; its own title keeps it out of lesson cancel/abort.
            for (name in listOf("skill_evolution_two_top", "skill_evolution_two_scrolled")) {
                val evoSampler = sampler("/fixtures/postcareer/$name.png")
                assertTrue(grandConcertLessonConfirmationPresent(evoSampler), "$name matches the lesson pill probe")
                val evoWithCancel = ResumeScreen(dialogTitle = "Skill Evolution", grandConcertDialog = true, cancel = true)
                val evoNoCancel = ResumeScreen(dialogTitle = "Skill Evolution", grandConcertDialog = true, cancel = false)
                assertNull(step(evoWithCancel), "$name with Skill Evolution title must not be cancelled as a lesson confirmation")
                assertEquals(false, hasUnsettledResumeCommitDialog(evoWithCancel), "$name with Skill Evolution title must not abort")
                assertEquals(false, hasUnsettledResumeCommitDialog(evoNoCancel), "$name without Cancel must not abort")
            }

            // Real Grand Concert lesson confirmations keep aborting even when Cancel misses template detection, as long as their title is read.
            for ((fixture, title) in listOf(
                "learn_confirm_technique" to "Confirmation",
                "schedule_confirm_technique" to "Schedule Race",
                "schedule_confirm_song" to "Schedule Race",
            )) {
                val withTitleNoCancel = facts(gc(fixture), cancel = false, title = title)
                assertTrue(withTitleNoCancel.grandConcertDialog, fixture)
                assertTrue(
                    hasUnsettledResumeCommitDialog(withTitleNoCancel),
                    "$fixture ($title) with missed Cancel must still abort before navigation can confirm it",
                )
                val unreadTitleWithCancel = facts(gc(fixture), cancel = true, title = null)
                assertTrue(
                    hasUnsettledResumeCommitDialog(unreadTitleWithCancel),
                    "$fixture with unread title and visible Cancel must still abort if Cancel fails to dismiss it",
                )
            }
        }

        @Test
        fun `mid-career evidence rejects unread Options and standalone Race Details while accepting Purchase Alarm Clock and lesson confirmations`() {
            for (name in listOf("options_skip_settings_top", "options_career_scenario_top", "options_career_scenario_on_top")) {
                val unreadOptions = facts("/fixtures/resumesettle/$name.png", cancel = true, title = null)
                assertTrue(unreadOptions.grandConcertDialog, "$name: precondition that Options triggers the lesson pill")
                assertFalse(isMidCareerResumeScreen(unreadOptions), "$name with unreadable title must not count as in-career evidence")
            }
            assertFalse(
                isMidCareerResumeScreen(ResumeScreen(dialogTitle = "Race Details", cancel = true, raceList = false)),
                "standalone Race Details (Daily Races / Special Events) must not count as in-career evidence",
            )
            assertTrue(
                isMidCareerResumeScreen(ResumeScreen(dialogTitle = "Race Details", cancel = true, raceList = true)),
                "Career Race Details over the Career Race List still counts via raceList",
            )
            assertTrue(
                isMidCareerResumeScreen(ResumeScreen(dialogTitle = "Purchase Alarm Clock", cancel = true, allowAlarmClockPurchase = false)),
                "Purchase Alarm Clock is career-only and must count as in-career evidence",
            )
            assertTrue(
                isMidCareerResumeScreen(ResumeScreen(dialogTitle = "Purchase Alarm Clock", cancel = true, allowAlarmClockPurchase = true)),
                "Purchase Alarm Clock counts as in-career evidence regardless of retry policy",
            )
            assertTrue(
                isMidCareerResumeScreen(facts(gc("learn_confirm_technique"), cancel = true, title = "Confirmation")),
                "Grand Concert Learn lesson confirmation must count as in-career evidence",
            )
            assertTrue(
                isMidCareerResumeScreen(facts(gc("schedule_confirm_technique"), cancel = true, title = "Schedule Race")),
                "Grand Concert Schedule lesson confirmation must count as in-career evidence",
            )
        }
    }

    @Nested
    @DisplayName("wiring")
    inner class Wiring {
        private val game by lazy { source("bot/Game.kt") }
        private val settleSource by lazy { source("bot/ResumeSettle.kt") }

        @Test
        fun `Game start settles before the Training selection back-out and the navigator, never for a misc task`() {
            val start = game.substring(game.indexOf("fun start(): TaskResult"))
            val settle = start.indexOf("runStartupResumeSettle(")
            assertTrue(settle > start.indexOf("runDiagnostic()?.let { return it }"))
            assertTrue(settle < start.indexOf("val onTrainingSelection = !isMiscTask && isOnTrainingSelection()"))
            assertTrue(settle < start.indexOf("navigator.navigate("))
            assertTrue(start.contains("isMiscTask = isMiscTask,"))
            assertTrue(start.contains("markCareerStarted = { careerStartedInRun = true },"))
            assertEquals(3, Regex(Regex.escape("settleResumedCareer(")).findAll(game + settleSource).count(), "its definition, startup settle, and post-Resume settle")
        }

        @Test
        fun `the settle presses only Cancel, Back, Reset, or gated Skill List exit OK`() {
            val press = game.substringAfter("private fun pressResumeSettle(step: ResumeSettleStep): Boolean").substringBefore("\n    /**")
            assertTrue(press.contains("executeResumeSettlePress("), "pressResumeSettle must delegate to executeResumeSettlePress with stop checks")
            assertTrue(press.contains("isStopped = ::isGestureAborted"))
            assertEquals(3, Regex("""\.clickIfNotStopped\(""").findAll(press).count())
            assertEquals(1, Regex("""\.clickValidated\(""").findAll(press).count())
            assertTrue(press.contains("clickCancel = { ButtonCancel.clickIfNotStopped(imageUtils, isStopped = ::isGestureAborted) }"))
            assertTrue(press.contains("clickReset = { ButtonReset.clickIfNotStopped(imageUtils, isStopped = ::isGestureAborted, onTapStarted = { resetTapStarted = true }) }"))
            assertTrue(press.contains("resetTapStarted = { resetTapStarted }"))
            assertTrue(press.contains("clickBack = { ButtonBack.clickIfNotStopped(imageUtils, isStopped = ::isGestureAborted) }"))
            assertTrue(press.contains("confirmValidatedSkillListExit(") && press.contains("ButtonOk.clickValidated("))
            assertFalse(press.contains("ButtonOk.click(imageUtils)"))
            assertFalse(press.contains("ButtonConfirm.click(") || press.contains("ButtonLearn.click("))
            assertTrue(!settleSource.contains(".click(") && !settleSource.contains("tap("), "the decision file never touches the screen")
        }

        @Test
        fun `the lesson probes read only Grand Concert full-size frames`() {
            val read = game.substringAfter("private fun readResumeScreen(): ResumeScreen {").substringBefore("\n    }\n")
            assertTrue(read.contains("val grandConcertFrame = GrandConcert.isGrandConcert(scenario) && isMappedSurface(bitmap.width, bitmap.height)"))
            assertTrue(read.contains("grandConcertDialog = grandConcertFrame && grandConcertLessonConfirmationPresent(sampler, bitmap.width, bitmap.height)"))
            assertTrue(read.contains("grandConcertLessonList = grandConcertFrame && grandConcertLessonListPresent(sampler, bitmap.width, bitmap.height)"))
        }

        @Test
        fun `readResumeScreen cancels resumed Purchase Alarm Clock whenever disableRaceRetries is enabled`() {
            // Behavioral check: even under policy "Always", disableRaceRetries = true forbids the buy
            // so resumeSettleStep returns CANCEL on Purchase Alarm Clock.
            val retriesDisabledAllow = Game.allowsResumedAlarmClockPurchase(disableRaceRetries = true, alarmClockPolicy = "Always")
            assertEquals(false, retriesDisabledAllow)
            assertEquals(
                ResumeSettleAction.CANCEL,
                step(ResumeScreen(dialogTitle = "Purchase Alarm Clock", cancel = true, allowAlarmClockPurchase = retriesDisabledAllow)),
            )

            // With retries enabled and policy "Always", resumeSettleStep leaves the dialog alone.
            val alwaysAllowed = Game.allowsResumedAlarmClockPurchase(disableRaceRetries = false, alarmClockPolicy = "Always")
            assertTrue(alwaysAllowed)
            assertNull(step(ResumeScreen(dialogTitle = "Purchase Alarm Clock", cancel = true, allowAlarmClockPurchase = alwaysAllowed)))

            // Non-Always policies cancel even when retries are enabled.
            for (policy in listOf("Never", "G1Only", "GoalRaces", "G1AndFinale")) {
                val allowed = Game.allowsResumedAlarmClockPurchase(disableRaceRetries = false, alarmClockPolicy = policy)
                assertEquals(false, allowed, policy)
                assertEquals(
                    ResumeSettleAction.CANCEL,
                    step(ResumeScreen(dialogTitle = "Purchase Alarm Clock", cancel = true, allowAlarmClockPurchase = allowed)),
                    policy,
                )
            }

            // Wiring pin: Game.readResumeScreen must read disableRaceRetries and pass it through allowsResumedAlarmClockPurchase.
            val read = game.substringAfter("private fun readResumeScreen(): ResumeScreen {").substringBefore("\n    }\n")
            assertTrue(
                read.contains("allowsResumedAlarmClockPurchase(") &&
                    read.contains("disableRaceRetries = SettingsHelper.getBooleanSetting(\"racing\", \"disableRaceRetries\", false)") &&
                    read.contains("alarmClockPolicy = SettingsHelper.getStringSetting(\"racing\", \"alarmClockPolicy\", \"Never\")") &&
                    read.contains("allowAlarmClockPurchase = allowAlarmClockPurchase"),
                "readResumeScreen must guard allowAlarmClockPurchase with disableRaceRetries via allowsResumedAlarmClockPurchase",
            )
        }

        @Test
        fun `isOnTrainingMenu rejects frames covered by a modal dialog banner`() {
            val body = game.substringAfter("private fun isOnTrainingMenu(): Boolean {").substringBefore("\n    }\n")
            assertTrue(body.contains("isUnobstructedTrainingMenu("), "isOnTrainingMenu must delegate to isUnobstructedTrainingMenu")
            assertTrue(
                body.contains("DialogUtils.check(imageUtils, sourceBitmap = bitmap, customConfidence = DialogUtils.HOME_DIALOG_BANNER_CONFIDENCE)"),
                "isOnTrainingMenu must reject frames with a dialog banner over the training menu",
            )
        }

        @Test
        fun `unsettled turn-committing dialog aborts Game start before navigation can hand it to DialogHandler`() {
            for (title in TURN_COMMIT_DIALOG_TITLES) {
                assertTrue(
                    hasUnsettledResumeCommitDialog(ResumeScreen(dialogTitle = title, cancel = true)),
                    "$title still showing with Cancel after settle must abort before navigation",
                )
                assertTrue(
                    hasUnsettledResumeCommitDialog(ResumeScreen(dialogTitle = title, cancel = false)),
                    "$title still showing when Cancel missed template detection must also abort before navigation",
                )
            }
            assertTrue(hasUnsettledResumeCommitDialog(ResumeScreen(dialogTitle = "Purchase Alarm Clock", cancel = true, allowAlarmClockPurchase = false)))
            assertEquals(false, hasUnsettledResumeCommitDialog(ResumeScreen(dialogTitle = "Purchase Alarm Clock", cancel = true, allowAlarmClockPurchase = true)))
            assertTrue(hasUnsettledResumeCommitDialog(ResumeScreen(dialogTitle = "Confirmation", learn = true, cancel = false)))
            assertEquals(false, hasUnsettledResumeCommitDialog(ResumeScreen(dialogTitle = "Confirmation", learn = false, cancel = true)))
            assertTrue(hasUnsettledResumeCommitDialog(ResumeScreen(dialogTitle = "Confirmation", grandConcertDialog = true, cancel = false)))
            assertTrue(hasUnsettledResumeCommitDialog(ResumeScreen(dialogTitle = "Schedule", grandConcertDialog = true, cancel = false)))
            assertTrue(hasUnsettledResumeCommitDialog(ResumeScreen(dialogTitle = "Schedule Race", grandConcertDialog = true, cancel = false)))
            assertTrue(hasUnsettledResumeCommitDialog(ResumeScreen(grandConcertDialog = true, cancel = true)))
            assertEquals(false, hasUnsettledResumeCommitDialog(ResumeScreen(grandConcertDialog = true, cancel = false)))
            assertEquals(false, hasUnsettledResumeCommitDialog(ResumeScreen(dialogTitle = "Options", grandConcertDialog = true, cancel = true)))
            assertEquals(null, resumeSettleStep(ResumeScreen(dialogTitle = "Umamusume Details", grandConcertDialog = true, cancel = true)))
            assertEquals(false, hasUnsettledResumeCommitDialog(ResumeScreen(dialogTitle = "Umamusume Details", grandConcertDialog = true, cancel = true)))
            assertEquals(false, hasUnsettledResumeCommitDialog(ResumeScreen(dialogTitle = "Continue Career", cancel = true)))
            assertEquals(false, hasUnsettledResumeCommitDialog(ResumeScreen(raceList = true, back = true)))

            val read = game.substringAfter("private fun readResumeScreen(): ResumeScreen {").substringBefore("\n    }\n")
            assertTrue(
                read.contains("DialogUtils.check(imageUtils, sourceBitmap = bitmap, customConfidence = DialogUtils.HOME_DIALOG_BANNER_CONFIDENCE)"),
                "readResumeScreen must use HOME_DIALOG_BANNER_CONFIDENCE (0.8) to match isOnTrainingMenu",
            )
            val start = game.substring(game.indexOf("fun start(): TaskResult"))
            val settle = start.indexOf("runStartupResumeSettle(")
            val unsettledGuard = start.indexOf("if (hasUnsettledResumeCommitDialog(postSettleScreen)) {")
            val nav = start.indexOf("navigator.navigate(")
            assertTrue(unsettledGuard in (settle + 1) until nav, "unsettled commit-dialog guard must run after settleResumedCareer and before navigator.navigate")
            val guardBlock = start.substring(unsettledGuard, start.indexOf("} else if (isOnCareerEndScreen()) {", unsettledGuard))
            assertTrue(guardBlock.contains("return unsettledStartupResumeResult(") && guardBlock.contains("onCareerConfirmedStop = ::stopForUnsettledResumeDialog"))
            val stopHelper = game.substringAfter("private fun stopForUnsettledResumeDialog(message: String): TaskResult.Success {").substringBefore("\n    }\n")
            assertTrue(stopHelper.contains("StartModule.queueStopKey = \"RESUME_DIALOG_UNSETTLED\""))
            assertTrue(stopHelper.contains("StartModule.queueStopReason = message"))
            assertTrue(stopHelper.contains("StartModule.queueStopRequested = true"))
            assertTrue(stopHelper.contains("return TaskResult.Success(TaskResultCode.TASK_RESULT_MANUALLY_STOPPED, message)"))

            // After navigator Resume or live lobby recovery returns careerResumed, or after a direct
            // in-career Continue Career dialog clicks Resume, a settle+unsettled check must run before
            // campaign dialog handling can confirm a restored Rest/Infirmary/Race/Recreation/Learn prompt.
            val afterNav = start.substring(start.indexOf("if (navResult.careerLaunched)"))
            val taskStartIdx = afterNav.indexOf("val taskResult: TaskResult = task.start(")
            assertTrue(
                afterNav.substring(0, taskStartIdx).contains("if (navResult.careerResumed)") &&
                    afterNav.substring(0, taskStartIdx).contains("settleResumedCareerAndCheckUnsettled()?.let { return stopForUnsettledResumeDialog(it.message) }"),
                "Game.start must stop cleanly with RESUME_DIALOG_UNSETTLED if post-Resume settle leaves a dialog open",
            )
            val campaignSrc = source("bot/Campaign.kt")
            val continueCareerBranch =
                campaignSrc
                    .substringAfter("\"continue_career\" -> {")
                    .substringBefore("else -> {")
            assertTrue(
                continueCareerBranch.contains("settleResumedCareerOrHalt()"),
                "direct in-career Continue Career handling must settle restored dialogs before DialogHandler can confirm them",
            )
            val lobbySuccess =
                campaignSrc
                    .substringAfter("val result = navigator.navigate(reuseLastLaunchSetup = true, resumeInProgressCareer = true)")
                    .substringBefore("if (result.reasonKey == \"CAREER_SLOT_EMPTY_MID_RUN\")")
            assertTrue(
                lobbySuccess.contains("settleResumedCareerOrHalt()"),
                "live lobby recovery must run settleResumedCareerOrHalt() after Resume succeeds",
            )
            val settleOrHalt = campaignSrc.substringAfter("private fun settleResumedCareerOrHalt() {").substringBefore("\n    }\n")
            assertTrue(settleOrHalt.contains("game.settleResumedCareerAndCheckUnsettled()"))
            assertTrue(settleOrHalt.contains("StartModule.queueStopKey = \"RESUME_DIALOG_UNSETTLED\""))
            assertTrue(settleOrHalt.contains("StartModule.queueStopRequested = true"))
            assertFalse(
                shouldRecordCareerEnd(TaskResultCode.TASK_RESULT_MANUALLY_STOPPED, "RESUME_DIALOG_UNSETTLED"),
                "halting on an unsettled resume dialog must not record a [CAREER_END] or INCOMPLETE outcome",
            )
            assertFalse(
                shouldRecordCareerEnd(TaskResultCode.TASK_RESULT_SKIPPED_BY_QUEUE, "RESUME_DIALOG_UNSETTLED"),
            )
            assertTrue(
                shouldRecordCareerEnd(TaskResultCode.TASK_RESULT_COMPLETE, "RESUME_DIALOG_UNSETTLED"),
            )

            // Behavioral coverage of runPostResumeSettle (the post-Resume confirmation settle + unsettled guard):
            // 1) A restored confirmation (Race Details over Race List) after Resume cancels and backs out cleanly to the training menu.
            val postResumeScreens =
                mutableListOf<ResumeScreen?>(
                    ResumeScreen(dialogTitle = "Race Details", raceList = true, cancel = true, back = true),
                    ResumeScreen(raceList = true, back = true),
                    null,
                )
            val postResumeActions = mutableListOf<ResumeSettleAction>()
            val settledErr =
                runPostResumeSettle(
                    readScreen = { postResumeScreens.first() ?: ResumeScreen() },
                    press = { step ->
                        postResumeActions += step.action
                        postResumeScreens.removeAt(0)
                        true
                    },
                    settle = {},
                    onTrainingMenu = { postResumeScreens.first() == null },
                    onTrainingSelection = { false },
                    backOutFromTrainingSelection = { false },
                )
            assertNull(settledErr)
            assertEquals(listOf(ResumeSettleAction.CANCEL, ResumeSettleAction.BACK), postResumeActions)

            // 2) Landing on Training selection after Resume backs out to the training menu.
            var onSelection = true
            var backedOutLogged = false
            val selectionErr =
                runPostResumeSettle(
                    readScreen = { ResumeScreen(back = true) },
                    press = { true },
                    settle = {},
                    onTrainingMenu = { !onSelection },
                    onTrainingSelection = { onSelection },
                    backOutFromTrainingSelection = {
                        Game.backOutOfTrainingSelection(
                            onTrainingSelection = { onSelection },
                            pressBack = {
                                onSelection = false
                                true
                            },
                            settle = {},
                            onTrainingMenu = { !onSelection },
                        )
                    },
                    onBackedOutOfTrainingSelection = { backedOutLogged = true },
                )
            assertNull(selectionErr)
            assertTrue(backedOutLogged)

            // 3) An unsettled Rest confirmation after Resume returns a fatal RESUME_DIALOG_UNSETTLED error with careerStarted = true.
            val stuckPostResume =
                runPostResumeSettle(
                    readScreen = { ResumeScreen(dialogTitle = "Rest", cancel = true) },
                    press = { false },
                    settle = {},
                    onTrainingMenu = { false },
                    onTrainingSelection = { false },
                    backOutFromTrainingSelection = { false },
                )
            assertEquals(TaskResultCode.TASK_RESULT_QUEUE_NAVIGATION_FAILED, stuckPostResume?.code)
            assertEquals("RESUME_DIALOG_UNSETTLED", stuckPostResume?.reasonKey)
            assertEquals(true, stuckPostResume?.careerStarted)
            assertFalse(
                com.steve1316.uma_android_automation.StartModule.stopEndedRunLaunch(
                    TaskResult.Success(TaskResultCode.TASK_RESULT_MANUALLY_STOPPED, stuckPostResume!!.message),
                    careerInFlight = false,
                ),
                "controlled bot stop for RESUME_DIALOG_UNSETTLED must preserve the in-flight career on run 1",
            )
            assertTrue(
                com.steve1316.uma_android_automation.StartModule.keepsResumeRecordAfterStop(
                    queueStopRequested = true,
                    botStopReason = stuckPostResume.message,
                    lastCareerFinished = false,
                    stopLeftCareer = true,
                    launchStopped = false,
                ),
                "controlled bot stop for RESUME_DIALOG_UNSETTLED must keep the saved queue state",
            )

            // 4) A pending queue Skip during settle never replaces an unsettled turn-committing confirmation
            // with SKIPPED_BY_QUEUE; it returns RESUME_DIALOG_UNSETTLED so the queue halts with the career intact.
            val skipDuringSettle =
                runPostResumeSettle(
                    readScreen = { ResumeScreen(dialogTitle = "Rest", cancel = true) },
                    press = { true },
                    settle = { throw InterruptedException("skip requested during settle wait") },
                    onTrainingMenu = { false },
                    onTrainingSelection = { false },
                    backOutFromTrainingSelection = { false },
                    skipRequested = { true },
                    stopRequested = { false },
                )
            assertEquals("RESUME_DIALOG_UNSETTLED", skipDuringSettle?.reasonKey)
            assertEquals(true, skipDuringSettle?.careerStarted)
            assertTrue(
                com.steve1316.uma_android_automation.StartModule.isResumeHaltResult(skipDuringSettle!!, stopKey = null),
                "a fatal RESUME_DIALOG_UNSETTLED error must be recognized as a resume halt even before queueStopRequested is set",
            )
            assertEquals(
                TaskResultCode.TASK_RESULT_MANUALLY_STOPPED,
                com.steve1316.uma_android_automation.StartModule.resultForStoppedRun(skipDuringSettle, skipDuringSettle.message).code,
                "promoting a resume-halt error to a queue stop must produce MANUALLY_STOPPED, not SKIPPED_BY_QUEUE",
            )

            // A genuine Stop during settle still propagates InterruptedException instead of pretending it was a skip.
            var stopPropagated = false
            try {
                runPostResumeSettle(
                    readScreen = { ResumeScreen(dialogTitle = "Rest", cancel = true) },
                    press = { true },
                    settle = { throw InterruptedException("user stop") },
                    onTrainingMenu = { false },
                    onTrainingSelection = { false },
                    backOutFromTrainingSelection = { false },
                    skipRequested = { true },
                    stopRequested = { true },
                )
            } catch (_: InterruptedException) {
                stopPropagated = true
            }
            assertTrue(stopPropagated, "a real Stop during settle must still unwind via InterruptedException")

            val startModuleSrc = source("StartModule.kt")
            assertTrue(
                startModuleSrc.contains("if (isResumeHaltResult(result, queueStopKey) && !queueStopRequested)"),
                "StartModule queue loop must promote fatal resume-halt results above pending queueSkipRequested",
            )
            assertTrue(
                source("bot/Game.kt").contains("skipRequested = { StartModule.queueSkipRequested }"),
                "Game.settleResumedCareerAndCheckUnsettled must wire skipRequested so Skip cannot bypass an open commit dialog",
            )
            val gameStart = source("bot/Game.kt").substringAfter("fun start(): TaskResult")
            val preNavBlock = gameStart.substringBefore("if (!isMiscTask && !isOnTrainingMenu()) {")
            assertTrue(
                preNavBlock.contains("unsettledResumeErrorOnSkipInterrupt("),
                "direct startup settle in Game.start() must also guard Skip interrupts when a commit dialog stays open",
            )
        }

        @Test
        fun `resuming on a mid-career SkillList resets pending picks and backs out cleanly while navigator caps alternating loops`() {
            val read = game.substringAfter("private fun readResumeScreen(): ResumeScreen {").substringBefore("\n    }\n")
            assertTrue(
                read.contains("ButtonSkillListFullStats.check(imageUtils, sourceBitmap = bitmap)") &&
                    read.contains("ButtonLog.check(imageUtils, sourceBitmap = bitmap)") &&
                    read.contains("midCareerSkillList = "),
                "readResumeScreen must detect mid-career SkillList via Full Stats + Log (excluding career-end Learn)",
            )
            val nav = source("CareerLaunchNavigator.kt")
            val postRun = nav.substringAfter("private fun handlePostRunResults(): TransitionResult {").substringBefore("private fun handleCareerSummary(")
            val skillListIdx = postRun.indexOf("if (ButtonSkillListFullStats.check(iu, sourceBitmap = bitmap)) {")
            assertTrue(
                skillListIdx > 0 && postRun.indexOf("handlePostRunOrCareerEndSkillList(", skillListIdx) > skillListIdx,
                "handlePostRunResults must delegate Full Stats SkillList handling to handlePostRunOrCareerEndSkillList",
            )
            val skillHelper = nav.substringAfter("private fun handlePostRunOrCareerEndSkillList(").substringBefore("private fun handlePostRunResults(): TransitionResult {")
            val resetIdx = skillHelper.indexOf("ButtonReset.click(")
            val backIdx = skillHelper.indexOf("ButtonBack.click(")
            assertTrue(
                resetIdx in 0 until backIdx,
                "handlePostRunOrCareerEndSkillList must click ButtonReset before ButtonBack on SkillList so pending picks do not open a Confirm discard loop",
            )
            assertTrue(
                skillHelper.indexOf("confirmSkillListExitDialogIfPresent()", backIdx) > backIdx,
                "handlePostRunOrCareerEndSkillList must confirm the Skill List exit dialog immediately after Back if it appears",
            )
            // Misc-task recovery (finalizeToHomeMode && !followsFinishedCareer) refuses any Full Stats Skill List
            // without clicking Reset; a stop during the post-Reset wait aborts before Back; a failed Back returns
            // TransitionResult.Continue instead of falling through onto the stale bitmap to click ButtonConfirm.
            assertTrue(
                com.steve1316.uma_android_automation.CareerLaunchNavigator.shouldRefusePostRunSkillList(
                    finalizeToHomeMode = true,
                    followsFinishedCareer = false,
                ),
            )
            assertFalse(
                com.steve1316.uma_android_automation.CareerLaunchNavigator.shouldRefusePostRunSkillList(
                    finalizeToHomeMode = true,
                    followsFinishedCareer = true,
                ),
            )
            // Career-end Learn screen whose SP label missed during non-post-career launch/resume must be refused
            // without tapping Reset or Back; only a lingering post-career Skill List without Log may run Reset/Back.
            assertEquals(
                com.steve1316.uma_android_automation.CareerLaunchNavigator.PostRunSkillListAction.REFUSE_MISC_RECOVERY,
                com.steve1316.uma_android_automation.CareerLaunchNavigator.classifyPostRunSkillList(
                    finalizeToHomeMode = true,
                    followsFinishedCareer = false,
                    hasLog = false,
                ),
            )
            assertEquals(
                com.steve1316.uma_android_automation.CareerLaunchNavigator.PostRunSkillListAction.REFUSE_UNFINISHED_CAREER_END_SKILL_LIST,
                com.steve1316.uma_android_automation.CareerLaunchNavigator.classifyPostRunSkillList(
                    finalizeToHomeMode = false,
                    followsFinishedCareer = false,
                    hasLog = false,
                ),
            )
            assertEquals(
                com.steve1316.uma_android_automation.CareerLaunchNavigator.PostRunSkillListAction.RECHECK_MID_CAREER_SKILL_LIST,
                com.steve1316.uma_android_automation.CareerLaunchNavigator.classifyPostRunSkillList(
                    finalizeToHomeMode = false,
                    followsFinishedCareer = false,
                    hasLog = true,
                ),
            )
            assertEquals(
                com.steve1316.uma_android_automation.CareerLaunchNavigator.PostRunSkillListAction.CAREER_NOT_FINISHED,
                com.steve1316.uma_android_automation.CareerLaunchNavigator.classifyPostRunSkillList(
                    finalizeToHomeMode = true,
                    followsFinishedCareer = true,
                    hasLog = true,
                ),
            )
            assertEquals(
                com.steve1316.uma_android_automation.CareerLaunchNavigator.PostRunSkillListAction.EXIT_LINGERING_POST_RUN_SKILL_LIST,
                com.steve1316.uma_android_automation.CareerLaunchNavigator.classifyPostRunSkillList(
                    finalizeToHomeMode = true,
                    followsFinishedCareer = true,
                    hasLog = false,
                ),
            )
            assertTrue(
                com.steve1316.uma_android_automation.CareerLaunchNavigator.shouldAbortSkillListExitAfterReset(
                    botRunning = true,
                    queueStopRequested = true,
                ),
            )
            assertTrue(
                com.steve1316.uma_android_automation.CareerLaunchNavigator.shouldAbortSkillListExitAfterReset(
                    botRunning = false,
                    queueStopRequested = false,
                ),
            )
            assertFalse(
                com.steve1316.uma_android_automation.CareerLaunchNavigator.shouldAbortSkillListExitAfterReset(
                    botRunning = true,
                    queueStopRequested = false,
                ),
            )
            val refuseIdx = skillHelper.indexOf("PostRunSkillListAction.REFUSE_MISC_RECOVERY ->")
            val stopInBlock = skillHelper.indexOf("isStopped = ::isGestureAborted")
            val resetInBlock = skillHelper.indexOf("ButtonReset.click(")
            val backInBlock = skillHelper.indexOf("ButtonBack.click(")
            assertTrue(refuseIdx in 0 until resetInBlock, "misc-task refusal must precede ButtonReset.click")
            assertTrue(stopInBlock in refuseIdx until backInBlock, "stop predicate must guard executeSkillListExit before Reset and Back")
            assertTrue(
                skillHelper.contains("re-detecting without pressing Confirm on a stale capture") &&
                    skillHelper.substringAfter("re-detecting without pressing Confirm on a stale capture").contains("return TransitionResult.Continue"),
                "failed Back after Reset must return Continue rather than falling through to ButtonConfirm on a stale bitmap",
            )
            assertTrue(
                SkillListExitDialogRead(
                    bannerVisible = true,
                    dialogTitle = "Confirm",
                    hasOk = true,
                    hasCancel = true,
                ).isConfirmedExitDialog,
            )
            assertFalse(
                SkillListExitDialogRead(
                    bannerVisible = true,
                    dialogTitle = "Purchase Daily Race Ticket",
                    hasOk = true,
                    hasCancel = true,
                ).isConfirmedExitDialog,
            )
            assertFalse(
                SkillListExitDialogRead(
                    bannerVisible = false,
                    dialogTitle = "Confirm",
                    hasOk = true,
                    hasCancel = true,
                ).isConfirmedExitDialog,
            )
            assertTrue(
                nav.contains("oscillationTracker.record(detectedState"),
                "CareerLaunchNavigator main loop must cap alternating two-state oscillation",
            )

            // Behavioral test of StateOscillationTracker on the exact live alternating sequence:
            // POST_RUN_RESULTS <-> UNMATCHED_CONFIRM_DIALOG stops at 6 transitions instead of 21 silent attempts.
            val tracker = com.steve1316.uma_android_automation.CareerLaunchNavigator.StateOscillationTracker()
            val seq =
                listOf(
                    com.steve1316.uma_android_automation.CareerLaunchNavigator.LaunchScreenState.POST_RUN_RESULTS,
                    com.steve1316.uma_android_automation.CareerLaunchNavigator.LaunchScreenState.UNMATCHED_CONFIRM_DIALOG,
                    com.steve1316.uma_android_automation.CareerLaunchNavigator.LaunchScreenState.POST_RUN_RESULTS,
                    com.steve1316.uma_android_automation.CareerLaunchNavigator.LaunchScreenState.UNMATCHED_CONFIRM_DIALOG,
                    com.steve1316.uma_android_automation.CareerLaunchNavigator.LaunchScreenState.POST_RUN_RESULTS,
                    com.steve1316.uma_android_automation.CareerLaunchNavigator.LaunchScreenState.UNMATCHED_CONFIRM_DIALOG,
                    com.steve1316.uma_android_automation.CareerLaunchNavigator.LaunchScreenState.POST_RUN_RESULTS,
                )
            var trippedAt = -1
            for ((idx, state) in seq.withIndex()) {
                if (tracker.record(state)) {
                    trippedAt = idx
                    break
                }
            }
            assertEquals(6, trippedAt, "alternating POST_RUN_RESULTS <-> UNMATCHED_CONFIRM_DIALOG must trip on transition 6")
            assertEquals(com.steve1316.uma_android_automation.CareerLaunchNavigator.LaunchScreenState.POST_RUN_RESULTS, tracker.stateA)
            assertEquals(com.steve1316.uma_android_automation.CareerLaunchNavigator.LaunchScreenState.UNMATCHED_CONFIRM_DIALOG, tracker.stateB)

            // Repeated frames inside an alternating loop still trip cleanly.
            tracker.reset()
            var trippedRepeated = false
            for (state in listOf(
                com.steve1316.uma_android_automation.CareerLaunchNavigator.LaunchScreenState.POST_RUN_RESULTS,
                com.steve1316.uma_android_automation.CareerLaunchNavigator.LaunchScreenState.POST_RUN_RESULTS,
                com.steve1316.uma_android_automation.CareerLaunchNavigator.LaunchScreenState.UNMATCHED_CONFIRM_DIALOG,
                com.steve1316.uma_android_automation.CareerLaunchNavigator.LaunchScreenState.POST_RUN_RESULTS,
                com.steve1316.uma_android_automation.CareerLaunchNavigator.LaunchScreenState.UNMATCHED_CONFIRM_DIALOG,
                com.steve1316.uma_android_automation.CareerLaunchNavigator.LaunchScreenState.POST_RUN_RESULTS,
                com.steve1316.uma_android_automation.CareerLaunchNavigator.LaunchScreenState.UNMATCHED_CONFIRM_DIALOG,
                com.steve1316.uma_android_automation.CareerLaunchNavigator.LaunchScreenState.POST_RUN_RESULTS,
            )) {
                if (tracker.record(state)) trippedRepeated = true
            }
            assertTrue(trippedRepeated, "an alternating loop with a duplicate frame must still trip")

            // Normal monotonic launch flow and exempt transient screens never trip.
            tracker.reset()
            for (state in listOf(
                com.steve1316.uma_android_automation.CareerLaunchNavigator.LaunchScreenState.HOME_SCREEN,
                com.steve1316.uma_android_automation.CareerLaunchNavigator.LaunchScreenState.SCENARIO_SELECT,
                com.steve1316.uma_android_automation.CareerLaunchNavigator.LaunchScreenState.TRAINEE_SELECT_SCREEN,
                com.steve1316.uma_android_automation.CareerLaunchNavigator.LaunchScreenState.LEGACY_SELECT_SCREEN,
                com.steve1316.uma_android_automation.CareerLaunchNavigator.LaunchScreenState.SUPPORT_DECK_SCREEN,
                com.steve1316.uma_android_automation.CareerLaunchNavigator.LaunchScreenState.PRE_RUN_CONFIRMATION,
            )) {
                assertFalse(tracker.record(state), "normal launch transition $state must never trip oscillation")
            }
            assertFalse(tracker.record(com.steve1316.uma_android_automation.CareerLaunchNavigator.LaunchScreenState.GAME_LOADING, exempt = true))
            assertEquals(0, tracker.transitions)

            // Three distinct handled Home popups in a row (Notices, Daily Sale, New Scenario) must NOT trip oscillation.
            tracker.reset()
            for ((state, subKey) in listOf(
                com.steve1316.uma_android_automation.CareerLaunchNavigator.LaunchScreenState.HOME_SCREEN to null,
                com.steve1316.uma_android_automation.CareerLaunchNavigator.LaunchScreenState.DIALOG_HANDLED to "NOTICES",
                com.steve1316.uma_android_automation.CareerLaunchNavigator.LaunchScreenState.HOME_SCREEN to null,
                com.steve1316.uma_android_automation.CareerLaunchNavigator.LaunchScreenState.DIALOG_HANDLED to "DAILY_SALE",
                com.steve1316.uma_android_automation.CareerLaunchNavigator.LaunchScreenState.HOME_SCREEN to null,
                com.steve1316.uma_android_automation.CareerLaunchNavigator.LaunchScreenState.DIALOG_HANDLED to "NEW_SCENARIO",
                com.steve1316.uma_android_automation.CareerLaunchNavigator.LaunchScreenState.HOME_SCREEN to null,
            )) {
                assertFalse(tracker.record(state, subKey = subKey), "distinct Home popup $state/$subKey must not trip oscillation")
            }

            // Repeating the exact same dialog on Home 6 transitions still trips oscillation.
            tracker.reset()
            var sameDialogTripped = false
            for ((state, subKey) in listOf(
                com.steve1316.uma_android_automation.CareerLaunchNavigator.LaunchScreenState.HOME_SCREEN to null,
                com.steve1316.uma_android_automation.CareerLaunchNavigator.LaunchScreenState.DIALOG_HANDLED to "NOTICES",
                com.steve1316.uma_android_automation.CareerLaunchNavigator.LaunchScreenState.HOME_SCREEN to null,
                com.steve1316.uma_android_automation.CareerLaunchNavigator.LaunchScreenState.DIALOG_HANDLED to "NOTICES",
                com.steve1316.uma_android_automation.CareerLaunchNavigator.LaunchScreenState.HOME_SCREEN to null,
                com.steve1316.uma_android_automation.CareerLaunchNavigator.LaunchScreenState.DIALOG_HANDLED to "NOTICES",
                com.steve1316.uma_android_automation.CareerLaunchNavigator.LaunchScreenState.HOME_SCREEN to null,
            )) {
                if (tracker.record(state, subKey = subKey)) sameDialogTripped = true
            }
            assertTrue(sameDialogTripped, "repeating the same dialog on Home must still trip oscillation")

            // Consecutive POST_RUN_RESULTS ticks (Next -> Close -> Next -> Close...) share subKey = null
            // so normal multi-screen post-run chains never self-oscillate as POST_RUN_RESULTS <-> POST_RUN_RESULTS.
            tracker.reset()
            repeat(7) {
                assertFalse(
                    tracker.record(com.steve1316.uma_android_automation.CareerLaunchNavigator.LaunchScreenState.POST_RUN_RESULTS, subKey = null),
                    "consecutive POST_RUN_RESULTS ticks must never trip oscillation",
                )
            }
            assertFalse(
                nav.contains("LaunchScreenState.POST_RUN_RESULTS -> lastPostRunLabel"),
                "oscillationSubKey must not vary POST_RUN_RESULTS by lastPostRunLabel",
            )

            // Oscillation exit preserves A11Y_GRANT_MISSING when accessibility repair was refused earlier,
            // and exempts HOME_SCREEN in finalizeToHomeMode.
            assertEquals("A11Y_GRANT_MISSING", navigatorStuckKey(repairRefused = true, rebindIssuedOnThisScreen = false))
            assertTrue(nav.contains("(detectedState == LaunchScreenState.HOME_SCREEN && finalizeToHomeMode)"))
            assertTrue(nav.contains("val oscillationKey = navigatorStuckKey(navRepairRefused, rebindIssuedOnThisScreen = false)"))
            assertTrue(nav.contains("reasonKey = oscillationKey,"))

            // Cold queue start on a mid-career Skill List marks the career as in flight so a subsequent
            // navigation failure keeps the saved queue state instead of taking LAUNCH_FAILED_BEFORE_RUN.
            var midCareerObserved = false
            settleResumedCareer(
                readScreen = { ResumeScreen(midCareerSkillList = true, back = true) },
                press = { false },
                settle = {},
                onTrainingMenu = { false },
                onMidCareerObserved = { midCareerObserved = true },
            )
            assertTrue(midCareerObserved, "observing midCareerSkillList during startup settle must mark the career as in flight")
            assertFalse(isMidCareerResumeScreen(ResumeScreen(back = true)), "unrelated screen with Back is not mid-career evidence")
            assertFalse(
                isMidCareerResumeScreen(ResumeScreen(dialogTitle = "Options", grandConcertDialog = true, cancel = true)),
                "full-height non-lesson dialogs that fool the lesson-pill probe must not mark an in-flight career",
            )
            assertFalse(
                isMidCareerResumeScreen(ResumeScreen(dialogTitle = "Umamusume Details", grandConcertDialog = true, cancel = false)),
                "close-only Umamusume Details card must not mark an in-flight career",
            )
            assertTrue(
                isMidCareerResumeScreen(ResumeScreen(dialogTitle = "Confirmation", grandConcertDialog = true, cancel = true)),
                "a genuine Grand Concert lesson confirmation must mark an in-flight career",
            )
            val detectSkillBlock =
                nav.substringAfter("val skillLabelConfidence = 0.60")
                    .substringBefore("LabelScenarioSelectHeader.check(")
            assertTrue(
                detectSkillBlock.contains("if (ButtonLog.check(iu, sourceBitmap = bitmap)) {") &&
                    detectSkillBlock.contains("if (!DialogUtils.check(iu, sourceBitmap = bitmap)) {") &&
                    detectSkillBlock.contains("} else if ("),
                "detectScreenState must keep a modal dialog over a mid-career Skill List out of both MID_CAREER_SKILL_SCREEN and CAREER_END_SKILL_SCREEN",
            )
            val started =
                Game.careerStartedBeforeNavFailure(
                    careerInFlight = false,
                    careerLaunched = false,
                    onTrainingSelection = false,
                    navResultCareerLaunched = false,
                    navResultCareerResumed = false,
                    navCareerStarted = false,
                    observedInCareerScreen = midCareerObserved,
                )
            assertTrue(started)
            val failedNav =
                TaskResult.Error(
                    TaskResultCode.TASK_RESULT_QUEUE_NAVIGATION_FAILED,
                    "oscillation",
                    reasonKey = "STUCK_ON_SCREEN",
                    careerStarted = started,
                )
            assertFalse(
                com.steve1316.uma_android_automation.StartModule.navigationFailedBeforeCareer(failedNav, careerInFlight = false),
                "a failed navigation after observing a mid-career Skill List must never clear or rewind queue state as pre-career",
            )
            assertTrue(
                com.steve1316.uma_android_automation.CareerLaunchNavigator.isPositiveCareerSignalState(
                    com.steve1316.uma_android_automation.CareerLaunchNavigator.LaunchScreenState.MID_CAREER_SKILL_SCREEN,
                ),
                "cold-start probe on MID_CAREER_SKILL_SCREEN must confirm an in-flight career",
            )
            assertFalse(
                com.steve1316.uma_android_automation.CareerLaunchNavigator.isPositiveCareerSignalState(
                    com.steve1316.uma_android_automation.CareerLaunchNavigator.LaunchScreenState.POST_RUN_RESULTS,
                ),
                "generic POST_RUN_RESULTS must remain a non-career signal",
            )
            assertEquals(
                "STUCK_ON_SCREEN",
                com.steve1316.uma_android_automation.CareerLaunchNavigator.finalizeToHomeRefusalReason(
                    com.steve1316.uma_android_automation.CareerLaunchNavigator.LaunchScreenState.MID_CAREER_SKILL_SCREEN,
                    followsFinishedCareer = false,
                ),
                "misc-task recovery must refuse MID_CAREER_SKILL_SCREEN without touching pending skill picks",
            )
        }

        @Test
        fun `post-run skill list refuses unfinished career-end Learn screens without tapping Reset or Back`() {
            val actionUnfinished =
                com.steve1316.uma_android_automation.CareerLaunchNavigator.classifyPostRunSkillList(
                    finalizeToHomeMode = false,
                    followsFinishedCareer = false,
                    hasLog = false,
                )
            assertEquals(
                com.steve1316.uma_android_automation.CareerLaunchNavigator.PostRunSkillListAction.REFUSE_UNFINISHED_CAREER_END_SKILL_LIST,
                actionUnfinished,
                "a career-end Learn screen whose SP label missed during non-post-career launch must be refused instead of resetting/backing out",
            )

            val actionMidCareerLaunch =
                com.steve1316.uma_android_automation.CareerLaunchNavigator.classifyPostRunSkillList(
                    finalizeToHomeMode = false,
                    followsFinishedCareer = false,
                    hasLog = true,
                )
            assertEquals(
                com.steve1316.uma_android_automation.CareerLaunchNavigator.PostRunSkillListAction.RECHECK_MID_CAREER_SKILL_LIST,
                actionMidCareerLaunch,
            )

            val actionMidCareerAfterFinish =
                com.steve1316.uma_android_automation.CareerLaunchNavigator.classifyPostRunSkillList(
                    finalizeToHomeMode = true,
                    followsFinishedCareer = true,
                    hasLog = true,
                )
            assertEquals(
                com.steve1316.uma_android_automation.CareerLaunchNavigator.PostRunSkillListAction.CAREER_NOT_FINISHED,
                actionMidCareerAfterFinish,
            )

            val actionLingeringPostCareer =
                com.steve1316.uma_android_automation.CareerLaunchNavigator.classifyPostRunSkillList(
                    finalizeToHomeMode = true,
                    followsFinishedCareer = true,
                    hasLog = false,
                )
            assertEquals(
                com.steve1316.uma_android_automation.CareerLaunchNavigator.PostRunSkillListAction.EXIT_LINGERING_POST_RUN_SKILL_LIST,
                actionLingeringPostCareer,
            )

            val nav = source("CareerLaunchNavigator.kt")
            val block = nav.substringAfter("private fun handlePostRunOrCareerEndSkillList(").substringBefore("private fun handlePostRunResults(): TransitionResult")
            val classifyIdx = block.indexOf("classifyPostRunSkillList(finalizeToHomeMode, followsFinishedCareer, hasLog, newCareerLaunched = newCareerLaunched)")
            val blockFailureIdx = block.indexOf("finalizeBlockFailure(\"\$sourceStateName -> SKILL_LIST_EXIT\"")
            val exitIdx = block.indexOf("executeSkillListExit(")
            assertTrue(classifyIdx in 0 until exitIdx, "classifyPostRunSkillList must gate executeSkillListExit")
            assertTrue(blockFailureIdx in classifyIdx until exitIdx, "lingering post-career Skill List exit must honour finalizeBlockFailure before tapping Reset/Back")
        }

        @Test
        fun `validated OK click aborts with zero gesture when stop or foreground hold occurs during template lookup`() {
            // 1. Stop arrives during OK template lookup -> dispatchValidatedComponentClick aborts without tapping.
            var stopDuringLookup = false
            var tappedOnStop = false
            val resStop =
                com.steve1316.uma_android_automation.components.dispatchValidatedComponentClick(
                    isStopped = { stopDuringLookup },
                    ownUiInFront = { false },
                    waitForGame = { false },
                    findPoint = {
                        stopDuringLookup = true
                        "ok_point"
                    },
                    performTap = {
                        tappedOnStop = true
                        true
                    },
                )
            assertFalse(resStop)
            assertFalse(tappedOnStop, "stop arriving during template lookup must prevent any gesture")

            // 2. Foreground hold occurs during/after template lookup (dialog could have swapped to Purchase Alarm Clock) -> abort without tapping stale coordinates.
            var tappedOnSwap = false
            val resSwap =
                com.steve1316.uma_android_automation.components.dispatchValidatedComponentClick(
                    isStopped = { false },
                    ownUiInFront = { false },
                    waitForGame = { true },
                    findPoint = { "ok_point" },
                    performTap = {
                        tappedOnSwap = true
                        true
                    },
                )
            assertFalse(resSwap)
            assertFalse(tappedOnSwap, "foreground wait after validated capture must invalidate stale OK coordinates")

            // 3. confirmValidatedSkillListExit also aborts if OwnUiForeground flips true during dialog inspection.
            var ownUi = false
            var okClicked = false
            val exitRes =
                confirmValidatedSkillListExitResult(
                    isStopped = { false },
                    capture = { "frame" },
                    inspect = {
                        ownUi = true
                        SkillListExitDialogRead(bannerVisible = true, dialogTitle = "Confirm", hasOk = true, hasCancel = true)
                    },
                    clickOk = {
                        okClicked = true
                        true
                    },
                    ownUiInFront = { ownUi },
                    waitForGame = { false },
                )
            assertEquals(SkillListExitConfirmResult.FAILED_OR_STOPPED, exitRes)
            assertFalse(okClicked, "foreground interruption during dialog inspect must abort before OK")

            val nav = source("CareerLaunchNavigator.kt")
            assertTrue(
                nav.substringAfter("private fun confirmSkillListExitDialogIfPresent()").substringBefore("private fun handlePostRunResults()").contains("ButtonOk.clickValidated("),
                "navigator Skill List exit OK must use clickValidated",
            )
        }

        @Test
        fun `DialogHandler returns Unhandled on failed skill list exit confirmation and visible unreadable banner is not NO_DIALOG`() {
            // Visible banner with unreadable title or mismatched controls must return FAILED_OR_STOPPED, never NO_DIALOG.
            var okClicks = 0
            val unreadableBanner =
                confirmValidatedSkillListExitResult(
                    isStopped = { false },
                    capture = { "frame" },
                    inspect = { SkillListExitDialogRead(bannerVisible = true, dialogTitle = null, hasOk = true, hasCancel = true) },
                    clickOk = {
                        okClicks++
                        true
                    },
                    ownUiInFront = { false },
                    waitForGame = { false },
                )
            assertEquals(SkillListExitConfirmResult.FAILED_OR_STOPPED, unreadableBanner)
            assertEquals(0, okClicks)

            val swappedDialog =
                confirmValidatedSkillListExitResult(
                    isStopped = { false },
                    capture = { "frame" },
                    inspect = { SkillListExitDialogRead(bannerVisible = true, dialogTitle = "Purchase Alarm Clock", hasOk = true, hasCancel = true) },
                    clickOk = {
                        okClicks++
                        true
                    },
                    ownUiInFront = { false },
                    waitForGame = { false },
                )
            assertEquals(SkillListExitConfirmResult.FAILED_OR_STOPPED, swappedDialog)
            assertEquals(0, okClicks)

            // Only when no banner is visible at all does confirmValidatedSkillListExitResult report NO_DIALOG.
            val noBanner =
                confirmValidatedSkillListExitResult(
                    isStopped = { false },
                    capture = { "frame" },
                    inspect = { SkillListExitDialogRead(bannerVisible = false, dialogTitle = null, hasOk = false, hasCancel = false) },
                    clickOk = {
                        okClicks++
                        true
                    },
                    ownUiInFront = { false },
                    waitForGame = { false },
                )
            assertEquals(SkillListExitConfirmResult.NO_DIALOG, noBanner)

            // Verify DialogHandler checks the confirmValidatedSkillListExit Boolean and returns Unhandled on failure.
            val dialogHandler = source("bot/DialogHandler.kt")
            val exitBranch = dialogHandler.substringAfter("\"skill_list_confirm_exit\" -> {").substringBefore("\"skills_learned\" -> {")
            assertTrue(exitBranch.contains("val confirmed ="), "DialogHandler must capture confirmValidatedSkillListExit result")
            assertTrue(exitBranch.contains("if (!confirmed) {\n                    return DialogHandlerResult.Unhandled(dialog)\n                }"))
        }

        @Test
        fun `cancelAndExitSkillList respects stop and Back failure, DialogHandler validates Confirm exit, and ResumeSettle flags failed Confirm exit`() {
            // 1. cancelAndExitSkillList skips drainDialogs when Back click fails.
            var drainCalls = 0
            val exitedOnFailedBack =
                com.steve1316.uma_android_automation.types.cancelAndExitSkillList(
                    maxAttempts = 2,
                    clickReset = { true },
                    clickBack = { false },
                    drainDialogs = { drainCalls++ },
                    waitAfterReset = {},
                    waitAfterBack = {},
                    waitSettle = {},
                    isStillOnSkillList = { true },
                )
            assertFalse(exitedOnFailedBack)
            assertEquals(0, drainCalls, "failed Back must not drain dialogs blindly")

            // 2. cancelAndExitSkillList stops before Reset/Back when stop is requested.
            var resetCalls = 0
            var backCalls = 0
            var stopped = true
            val exitedOnStop =
                com.steve1316.uma_android_automation.types.cancelAndExitSkillList(
                    maxAttempts = 2,
                    clickReset = {
                        resetCalls++
                        true
                    },
                    clickBack = {
                        backCalls++
                        true
                    },
                    drainDialogs = { drainCalls++ },
                    waitAfterReset = {},
                    waitAfterBack = {},
                    waitSettle = {},
                    isStillOnSkillList = { true },
                    isStopped = { stopped },
                )
            assertFalse(exitedOnStop)
            assertEquals(0, resetCalls, "stop before Reset must not click Reset")
            assertEquals(0, backCalls, "stop before Reset must not click Back")

            // 3. DialogHandler "skill_list_confirm_exit" validates on a single frame via confirmValidatedSkillListExit + clickValidated (never bare dialog.ok).
            val dialogHandler = source("bot/DialogHandler.kt")
            val exitBranch = dialogHandler.substringAfter("\"skill_list_confirm_exit\" ->").substringBefore("\"skills_learned\" ->")
            assertTrue(exitBranch.contains("confirmValidatedSkillListExit("), "DialogHandler must validate Confirm exit on a single capture")
            assertTrue(exitBranch.contains("ButtonOk.clickValidated("), "DialogHandler must use clickValidated for skill_list_confirm_exit")
            assertFalse(exitBranch.contains("dialog.ok("), "DialogHandler must never use unvalidated dialog.ok on skill_list_confirm_exit")

            // 4. Failed CONFIRM_DISCARD_EXIT inside runPostResumeSettle returns RESUME_DIALOG_UNSETTLED instead of falling through to DialogHandler.
            val screens =
                ArrayDeque(
                    listOf(
                        ResumeScreen(midCareerSkillList = true, back = true),
                        ResumeScreen(dialogTitle = "Confirm", ok = true, cancel = true),
                        ResumeScreen(dialogTitle = "Confirm", ok = true, cancel = true),
                    ),
                )
            val err =
                runPostResumeSettle(
                    readScreen = { if (screens.size > 1) screens.removeFirst() else screens.first() },
                    press = { step -> step.action != ResumeSettleAction.CONFIRM_DISCARD_EXIT },
                    settle = {},
                    onTrainingMenu = { false },
                    onTrainingSelection = { false },
                    backOutFromTrainingSelection = { false },
                )
            assertEquals("RESUME_DIALOG_UNSETTLED", err?.reasonKey, "rejected Confirm exit OK must stop with RESUME_DIALOG_UNSETTLED instead of falling through")
        }

        @Test
        fun `standalone Race Details or unread lesson-like dialog with failed Cancel keeps no career-phase resume record`() {
            for (nonCareerScreen in listOf(
                ResumeScreen(dialogTitle = "Race Details", cancel = true),
                ResumeScreen(dialogTitle = "Race Details", cancel = false),
                ResumeScreen(grandConcertDialog = true, dialogTitle = null, cancel = true),
            )) {
                var careerStopCalled = false
                val result =
                    unsettledStartupResumeResult(
                        postSettleScreen = nonCareerScreen,
                        careerEvidenceObserved = false,
                        onCareerConfirmedStop = { msg ->
                            careerStopCalled = true
                            TaskResult.Success(TaskResultCode.TASK_RESULT_MANUALLY_STOPPED, msg)
                        },
                    )
                assertFalse(careerStopCalled, "$nonCareerScreen must not invoke stopForUnsettledResumeDialog without career-only evidence")
                val err = result as? TaskResult.Error ?: error("expected pre-career TaskResult.Error for $nonCareerScreen, got $result")
                assertEquals(TaskResultCode.TASK_RESULT_QUEUE_NAVIGATION_FAILED, err.code)
                assertEquals("RESUME_DIALOG_UNSETTLED", err.reasonKey)
                assertFalse(err.careerStarted, "$nonCareerScreen must report careerStarted = false")
                assertTrue(
                    com.steve1316.uma_android_automation.StartModule.navigationFailedBeforeCareer(err, careerInFlight = false),
                    "$nonCareerScreen must be treated as a pre-career failure so no PHASE_CAREER record is kept",
                )
            }

            // Contrast: career-only Rest dialog still invokes stopForUnsettledResumeDialog so PHASE_CAREER is kept.
            var restCareerStopCalled = false
            val restResult =
                unsettledStartupResumeResult(
                    postSettleScreen = ResumeScreen(dialogTitle = "Rest", cancel = false),
                    careerEvidenceObserved = false,
                    onCareerConfirmedStop = { msg ->
                        restCareerStopCalled = true
                        TaskResult.Success(TaskResultCode.TASK_RESULT_MANUALLY_STOPPED, msg)
                    },
                )
            assertTrue(restCareerStopCalled)
            assertTrue(restResult is TaskResult.Success && restResult.code == TaskResultCode.TASK_RESULT_MANUALLY_STOPPED)
            assertTrue(game.contains("unsettledStartupResumeResult("), "Game.start must route startup unsettled dialogs through unsettledStartupResumeResult")
        }

        @Test
        fun `stop interrupting post-Reset wait logs Pressed Reset but Back was not pressed before rethrowing`() {
            val midCareerSkillList = ResumeScreen(midCareerSkillList = true, back = true)
            val logs = mutableListOf<String>()
            var backCalls = 0
            var stopped = false

            // Production path: runPostResumeSettle -> executeResumeSettlePress, interrupted inside waitAfterReset (game.wait(0.5)).
            var caught: InterruptedException? = null
            try {
                runPostResumeSettle(
                    readScreen = { midCareerSkillList },
                    press = { step ->
                        executeResumeSettlePress(
                            step = step,
                            isStopped = { stopped },
                            clickCancel = { false },
                            clickReset = { true },
                            waitAfterReset = {
                                stopped = true
                                throw InterruptedException("user stop during post-Reset wait")
                            },
                            clickBack = {
                                backCalls++
                                true
                            },
                            confirmDiscardExit = { false },
                            onLog = { logs.add(it) },
                        )
                    },
                    settle = {},
                    onTrainingMenu = { false },
                    onTrainingSelection = { false },
                    backOutFromTrainingSelection = { false },
                    skipRequested = { false },
                    stopRequested = { stopped },
                )
            } catch (e: InterruptedException) {
                caught = e
            }
            assertTrue(caught != null, "InterruptedException from waitAfterReset must still propagate")
            assertEquals(0, backCalls, "Back must not be tapped after stop interrupts waitAfterReset")
            assertEquals(
                listOf("[INFO] Bot started on the mid-career Skill List. Pressed Reset, but Back was not pressed."),
                logs,
                "interrupting after Reset must still record that Reset was pressed without Back",
            )

            // Negative case: Reset did NOT land before interrupt inside Back -> must not emit false Reset log.
            val noResetLogs = mutableListOf<String>()
            var caughtNoReset: InterruptedException? = null
            try {
                executeResumeSettlePress(
                    step = resumeSettleStep(midCareerSkillList)!!,
                    isStopped = { false },
                    clickCancel = { false },
                    clickReset = { false },
                    waitAfterReset = {},
                    clickBack = { throw InterruptedException("user stop during Back") },
                    confirmDiscardExit = { false },
                    onLog = { noResetLogs.add(it) },
                )
            } catch (e: InterruptedException) {
                caughtNoReset = e
            }
            assertTrue(caughtNoReset != null)
            assertTrue(noResetLogs.isEmpty(), "must not log Pressed Reset when Reset did not succeed")

            // Normal completion: Reset and Back both succeed -> single success log, no duplicate Reset-only line.
            val normalLogs = mutableListOf<String>()
            val pressed =
                executeResumeSettlePress(
                    step = resumeSettleStep(midCareerSkillList)!!,
                    isStopped = { false },
                    clickCancel = { false },
                    clickReset = { true },
                    waitAfterReset = {},
                    clickBack = { true },
                    confirmDiscardExit = { false },
                    onLog = { normalLogs.add(it) },
                )
            assertTrue(pressed)
            assertEquals(
                listOf("[INFO] Bot started on the mid-career Skill List. Pressed Reset then Back so the campaign decides again from the training menu."),
                normalLogs,
            )
        }

        @Test
        fun `skill list learn confirmation validates a fresh frame and rejects failed or swapped Learn taps`() {
            var learnTaps = 0
            // Rejected Learn tap must return false.
            assertFalse(
                confirmValidatedSkillListLearn(
                    isStopped = { false },
                    capture = { "frame-1" },
                    inspect = {
                        SkillListLearnDialogRead(
                            bannerVisible = true,
                            dialogTitle = "Confirmation",
                            isGrandConcertLesson = false,
                            hasLearn = true,
                            hasCancel = true,
                        )
                    },
                    clickLearn = {
                        learnTaps++
                        false
                    },
                    ownUiInFront = { false },
                    waitForGame = { false },
                ),
            )
            assertEquals(1, learnTaps)

            // Grand Concert lesson prompt or swapped dialog must never tap Learn.
            for (badRead in listOf(
                SkillListLearnDialogRead(true, "Confirmation", isGrandConcertLesson = true, hasLearn = true, hasCancel = true),
                SkillListLearnDialogRead(true, "Purchase Alarm Clock", isGrandConcertLesson = false, hasLearn = false, hasCancel = true),
                SkillListLearnDialogRead(false, "Confirmation", isGrandConcertLesson = false, hasLearn = true, hasCancel = true),
            )) {
                assertFalse(
                    confirmValidatedSkillListLearn(
                        isStopped = { false },
                        capture = { "frame-bad" },
                        inspect = { badRead },
                        clickLearn = {
                            learnTaps++
                            true
                        },
                        ownUiInFront = { false },
                        waitForGame = { false },
                    ),
                )
            }
            assertEquals(1, learnTaps)

            // Stop raised during inspect aborts with zero Learn tap.
            var stopped = false
            assertFalse(
                confirmValidatedSkillListLearn(
                    isStopped = { stopped },
                    capture = { "frame-stop" },
                    inspect = {
                        stopped = true
                        SkillListLearnDialogRead(true, "Confirmation", isGrandConcertLesson = false, hasLearn = true, hasCancel = true)
                    },
                    clickLearn = {
                        learnTaps++
                        true
                    },
                    ownUiInFront = { false },
                    waitForGame = { false },
                ),
            )
            assertEquals(1, learnTaps)

            // Production DialogHandler wires skill_list_confirmation through confirmValidatedSkillListLearn + ButtonLearn.clickValidated and returns Unhandled on false.
            val dialogHandlerSrc = source("bot/DialogHandler.kt")
            val learnBranch =
                dialogHandlerSrc
                    .substringAfter("\"skill_list_confirmation\" -> {")
                    .substringBefore("\"skill_list_confirm_exit\" -> {")
            assertTrue(learnBranch.contains("confirmValidatedSkillListLearn("))
            assertTrue(learnBranch.contains("ButtonLearn.clickValidated("))
            assertTrue(learnBranch.contains("if (!learned)"))
            assertTrue(learnBranch.contains("return DialogHandlerResult.Unhandled(dialog)"))
            assertFalse(learnBranch.contains("dialog.ok("))
        }

        @Test
        fun `CAREER_END_SKILL_SCREEN and POST_RUN_RESULTS route through shared classifier using newCareerLaunched latch`() {
            // Lingering post-run Learn screen after a finished career exits only when newCareerLaunched is false.
            assertEquals(
                com.steve1316.uma_android_automation.CareerLaunchNavigator.PostRunSkillListAction.EXIT_LINGERING_POST_RUN_SKILL_LIST,
                com.steve1316.uma_android_automation.CareerLaunchNavigator.classifyPostRunSkillList(
                    finalizeToHomeMode = false,
                    followsFinishedCareer = true,
                    hasLog = false,
                    newCareerLaunched = false,
                ),
            )
            // Unfinished career-end Learn screen (followsFinishedCareer=false) is still refused with zero taps.
            assertEquals(
                com.steve1316.uma_android_automation.CareerLaunchNavigator.PostRunSkillListAction.REFUSE_UNFINISHED_CAREER_END_SKILL_LIST,
                com.steve1316.uma_android_automation.CareerLaunchNavigator.classifyPostRunSkillList(
                    finalizeToHomeMode = false,
                    followsFinishedCareer = false,
                    hasLog = false,
                    newCareerLaunched = false,
                ),
            )

            val navSrc = source("CareerLaunchNavigator.kt")
            assertTrue(
                navSrc.contains("LaunchScreenState.CAREER_END_SKILL_SCREEN -> handlePostRunOrCareerEndSkillList("),
                "CAREER_END_SKILL_SCREEN must delegate to handlePostRunOrCareerEndSkillList",
            )
            val helper =
                navSrc
                    .substringAfter("private fun handlePostRunOrCareerEndSkillList(")
                    .substringBefore("private fun handlePostRunResults(): TransitionResult {")
            assertTrue(
                helper.contains("classifyPostRunSkillList(finalizeToHomeMode, followsFinishedCareer, hasLog, newCareerLaunched = newCareerLaunched)"),
                "shared skill-list handler must pass newCareerLaunched, never careerLaunchInitiated",
            )
            assertFalse(helper.contains("careerLaunchInitiated"))
        }

        @Test
        fun `career-end skill list handler refuses replaced or covered frames before tapping Reset or Back`() {
            assertFalse(
                CareerLaunchNavigator.isVerifiedSkillListHandlerFrame(
                    hasFullStats = false,
                    hasDialogBanner = false,
                    hasSkillPointsLabel = true,
                    requireSkillPointsLabel = true,
                ),
                "replacement frame without Full Stats must not exit",
            )
            assertFalse(
                CareerLaunchNavigator.isVerifiedSkillListHandlerFrame(
                    hasFullStats = true,
                    hasDialogBanner = true,
                    hasSkillPointsLabel = true,
                    requireSkillPointsLabel = true,
                ),
                "covered frame with a dialog banner must not tap Reset or Back",
            )
            assertFalse(
                CareerLaunchNavigator.isVerifiedSkillListHandlerFrame(
                    hasFullStats = true,
                    hasDialogBanner = false,
                    hasSkillPointsLabel = false,
                    requireSkillPointsLabel = true,
                ),
                "CAREER_END_SKILL_SCREEN without Skill Points label must not tap Reset or Back",
            )
            assertTrue(
                CareerLaunchNavigator.isVerifiedSkillListHandlerFrame(
                    hasFullStats = true,
                    hasDialogBanner = false,
                    hasSkillPointsLabel = true,
                    requireSkillPointsLabel = true,
                ),
            )
            assertTrue(
                CareerLaunchNavigator.isVerifiedSkillListHandlerFrame(
                    hasFullStats = true,
                    hasDialogBanner = false,
                    hasSkillPointsLabel = false,
                    requireSkillPointsLabel = false,
                ),
            )

            val navSrc = source("CareerLaunchNavigator.kt")
            val postRunSkill =
                navSrc
                    .substringAfter("private fun handlePostRunOrCareerEndSkillList(")
                    .substringBefore("private fun handlePostRunResults(): TransitionResult {")
            val verifyIdx = postRunSkill.indexOf("isVerifiedSkillListHandlerFrame(")
            val exitIdx = postRunSkill.indexOf("executeSkillListExit(")
            assertTrue(verifyIdx in 0 until exitIdx, "handlePostRunOrCareerEndSkillList must verify the recaptured frame before executeSkillListExit")
            val midCareerSkill =
                navSrc
                    .substringAfter("private fun handleMidCareerSkillScreen(): TransitionResult =")
                    .substringBefore("private fun confirmSkillListExitDialogIfPresent()")
            assertTrue(
                midCareerSkill.indexOf("isVerifiedSkillListHandlerFrame(") in 0 until midCareerSkill.indexOf("executeSkillListExit("),
                "handleMidCareerSkillScreen must verify the recaptured frame before executeSkillListExit",
            )
        }

        @Test
        fun `misc tasks never spend Carats on Purchase Alarm Clock or confirm Skill List Learn`() {
            // Behavioral test through real DialogHandler.handleDialogs() with a non-Campaign (misc) task:
            // Purchase Alarm Clock must close with zero OK taps, and Skill List Learn must return Unhandled with zero Learn taps.
            assertTrue(Racing.alarmClockPurchaseAllowed("Always", null, false, false), "precondition: Racing.alarmClockPurchaseAllowed allows Always with null grade")
            val unsafeClass = Class.forName("sun.misc.Unsafe")
            val theUnsafe = unsafeClass.getDeclaredField("theUnsafe").apply { isAccessible = true }.get(null)
            val game = unsafeClass.getMethod("allocateInstance", Class::class.java).invoke(theUnsafe, Game::class.java) as Game
            val handler = DialogHandler(game)
            val dummyImageUtils =
                unsafeClass.getMethod("allocateInstance", Class::class.java)
                    .invoke(theUnsafe, com.steve1316.uma_android_automation.utils.CustomImageUtils::class.java)
                    as com.steve1316.uma_android_automation.utils.CustomImageUtils
            Game::class.java.getDeclaredField("imageUtils").apply {
                isAccessible = true
                set(game, dummyImageUtils)
            }
            var alarmOkCalls = 0
            var alarmCloseCalls = 0
            val fakeAlarmDialog =
                object : com.steve1316.uma_android_automation.components.DialogInterface {
                    override val name: String = "purchase_alarm_clock"
                    override val title: String = "Purchase Alarm Clock"
                    override val buttons: List<com.steve1316.uma_android_automation.components.BaseComponentInterface> = emptyList()
                    override val closeButton: com.steve1316.uma_android_automation.components.BaseComponentInterface? = null
                    override val okButton: com.steve1316.uma_android_automation.components.BaseComponentInterface? = null

                    override fun ok(imageUtils: com.steve1316.uma_android_automation.utils.CustomImageUtils, tries: Int): Boolean {
                        alarmOkCalls++
                        return true
                    }

                    override fun close(imageUtils: com.steve1316.uma_android_automation.utils.CustomImageUtils, tries: Int): Boolean {
                        alarmCloseCalls++
                        return true
                    }
                }
            val alarmResult = handler.handleDialogs(dialog = fakeAlarmDialog)
            assertTrue(alarmResult is DialogHandlerResult.Handled, "non-Campaign Purchase Alarm Clock must close and return Handled")
            assertEquals(0, alarmOkCalls, "non-Campaign task must never press OK on Purchase Alarm Clock")
            assertEquals(1, alarmCloseCalls, "non-Campaign task must close Purchase Alarm Clock")

            val learnResult = handler.handleDialogs(dialog = com.steve1316.uma_android_automation.components.DialogSkillListConfirmation)
            assertTrue(learnResult is DialogHandlerResult.Unhandled, "non-Campaign task must return Unhandled on skill_list_confirmation")
        }

        @Test
        fun `career-to-misc failure after Finish resumes at misc run i plus 1 without launching a new career for run i`() {
            // Session 1: 2-run queue where run 1 is a career ("URA Finale") and run 2 is misc ("Daily Races").
            val careerScenario = "URA Finale"
            val miscScenario = "Daily Races"
            val totalRuns = 2
            val runIndex = 1

            assertTrue(StartModule.completedCareerForScenario(TaskResultCode.TASK_RESULT_COMPLETE, careerScenario))
            assertEquals(
                StartModule.Companion.PostCareerAction.LAUNCH_NEXT,
                StartModule.decidePostCareerAction(
                    resultCode = TaskResultCode.TASK_RESULT_COMPLETE,
                    runIndex = runIndex,
                    totalRuns = totalRuns,
                    enableRunQueue = true,
                    queueStopRequested = false,
                    botRunning = true,
                ),
            )
            assertFalse(StartModule.runsCareerFinalizeForScenario(miscScenario))
            assertEquals(
                StartModule.Companion.BetweenRunNavigationMode.FINALIZE_CAREER_BEFORE_MISC,
                StartModule.betweenRunNavigationMode(previousCareerFinished = true, nextRunIsMisc = true),
            )

            // Check whether StartModule persists PHASE_LAUNCHING(1, completedRuns=1) BEFORE
            // finalizeCareerBeforeMisc() runs, or defers it until after finalization reaches Home.
            val startSrc = source("StartModule.kt")
            val launchNext = startSrc.substringAfter("if (postCareerAction == PostCareerAction.LAUNCH_NEXT) {")
            val preFinalizeBlock =
                launchNext
                    .substringAfter("val runFinished = effectiveResult.code == TaskResultCode.TASK_RESULT_COMPLETE")
                    .substringBefore("if (betweenRunNavigationMode(careerFinished, peekedNextIsMisc) == BetweenRunNavigationMode.FINALIZE_CAREER_BEFORE_MISC)")
            val savesLaunchingBeforeFinalize =
                preFinalizeBlock.contains("saveQueueState(context, active = true, currentRun = i, totalRuns = totalRuns, phase = PHASE_LAUNCHING, completedRuns = completedRuns)") &&
                    !preFinalizeBlock.contains("deferLaunchingBeforeMisc")

            // Finalize taps Finish, then fails on the post-Finish tail (e.g. stuck on Sparks screen,
            // not CAREER_NOT_FINISHED), so the queue halts and keeps whatever queueState was last persisted.
            assertFalse(StartModule.finalFinalizeReachedHome(finalizeSucceeded = false, lastDetectedState = "SPARKS_SCREEN"))
            val persistedPhase = if (savesLaunchingBeforeFinalize) StartModule.PHASE_LAUNCHING else StartModule.PHASE_CAREER
            val persistedCompleted = if (savesLaunchingBeforeFinalize) 1 else 0

            // Session 2 (next Start, game now on Home): resolve the resume plan and next scenario.
            val resumePlan = StartModule.resumePlanFor(persistedPhase, currentRun = runIndex, savedCompletedRuns = persistedCompleted)
            assertEquals(2, resumePlan.startFromRun, "post-Finish failure before misc must resume at misc run 2, not re-enter career run 1")
            assertEquals(1, resumePlan.priorCompletedRuns, "completed career run 1 must remain counted")

            val resumedScenario = if (resumePlan.startFromRun == 1) careerScenario else miscScenario
            val resumedIsMisc = !StartModule.runsCareerFinalizeForScenario(resumedScenario)
            assertTrue(resumedIsMisc, "resumed run 2 is misc so no new career is launched for run 1")
            assertTrue(
                startSrc.contains("val coldStartNavigator = if (isMiscMode) null else CareerLaunchNavigator(context)"),
                "misc resume must skip CareerLaunchNavigator cold-start career launch",
            )
            assertFalse(launchNext.contains("deferLaunchingBeforeMisc"), "career-to-misc must not defer PHASE_LAUNCHING save")
            assertFalse(launchNext.contains("persistLaunchingPhase()"), "deferred persistLaunchingPhase helper must be reverted")
        }

        @Test
        fun `misc task started on an unfinalized career blocks Purchase Alarm Clock and Skill List confirm OK`() {
            // Death before Finish after saving PHASE_LAUNCHING(1, completedRuns=1): next Start resumes
            // at misc run 2 while the unfinalized career's screens are still open in the game.
            val resumePlan = StartModule.resumePlanFor(StartModule.PHASE_LAUNCHING, currentRun = 1, savedCompletedRuns = 1)
            assertEquals(2, resumePlan.startFromRun)
            assertEquals(1, resumePlan.priorCompletedRuns)
            assertFalse(StartModule.runsCareerFinalizeForScenario("Daily Races"))
            assertFalse(StartModule.runsCareerFinalizeForScenario("Team Trials"))
            assertTrue(Racing.alarmClockPurchaseAllowed("Always", null, false, false), "precondition: Always policy would spend inside a Campaign")

            val unsafeClass = Class.forName("sun.misc.Unsafe")
            val theUnsafe = unsafeClass.getDeclaredField("theUnsafe").apply { isAccessible = true }.get(null)
            val allocate = unsafeClass.getMethod("allocateInstance", Class::class.java)
            val dummyImageUtils =
                allocate.invoke(theUnsafe, com.steve1316.uma_android_automation.utils.CustomImageUtils::class.java)
                    as com.steve1316.uma_android_automation.utils.CustomImageUtils

            val miscTaskClasses =
                listOf(
                    com.steve1316.uma_android_automation.bot.misc.DailyRaceTask::class.java,
                    com.steve1316.uma_android_automation.bot.misc.TeamTrialsTask::class.java,
                )
            for (taskClass in miscTaskClasses) {
                val game = allocate.invoke(theUnsafe, Game::class.java) as Game
                val miscTask = allocate.invoke(theUnsafe, taskClass) as com.steve1316.uma_android_automation.bot.misc.MiscTask
                Game::class.java.getDeclaredField("imageUtils").apply {
                    isAccessible = true
                    set(game, dummyImageUtils)
                }
                Game::class.java.getDeclaredField("task").apply {
                    isAccessible = true
                    set(game, miscTask)
                }
                assertFalse(game.task is Campaign, "${taskClass.simpleName} must not be a Campaign")
                val handler = DialogHandler(game)

                var alarmOkCalls = 0
                var alarmCloseCalls = 0
                val fakeAlarmDialog =
                    object : com.steve1316.uma_android_automation.components.DialogInterface {
                        override val name: String = "purchase_alarm_clock"
                        override val title: String = "Purchase Alarm Clock"
                        override val buttons: List<com.steve1316.uma_android_automation.components.BaseComponentInterface> = emptyList()
                        override val closeButton: com.steve1316.uma_android_automation.components.BaseComponentInterface? = null
                        override val okButton: com.steve1316.uma_android_automation.components.BaseComponentInterface? = null

                        override fun ok(imageUtils: com.steve1316.uma_android_automation.utils.CustomImageUtils, tries: Int): Boolean {
                            alarmOkCalls++
                            return true
                        }

                        override fun close(imageUtils: com.steve1316.uma_android_automation.utils.CustomImageUtils, tries: Int): Boolean {
                            alarmCloseCalls++
                            return true
                        }
                    }
                val alarmResult = handler.handleDialogs(dialog = fakeAlarmDialog)
                assertTrue(alarmResult is DialogHandlerResult.Handled, "${taskClass.simpleName}: Purchase Alarm Clock must close and return Handled")
                assertEquals(0, alarmOkCalls, "${taskClass.simpleName}: Purchase Alarm Clock must never press OK")
                assertEquals(1, alarmCloseCalls, "${taskClass.simpleName}: Purchase Alarm Clock must close without spending Carats")

                var skillOkCalls = 0
                var skillCloseCalls = 0
                val fakeSkillConfirmDialog =
                    object : com.steve1316.uma_android_automation.components.DialogInterface {
                        override val name: String = "skill_list_confirmation"
                        override val title: String = "Confirmation"
                        override val buttons: List<com.steve1316.uma_android_automation.components.BaseComponentInterface> = emptyList()
                        override val closeButton: com.steve1316.uma_android_automation.components.BaseComponentInterface? = null
                        override val okButton: com.steve1316.uma_android_automation.components.BaseComponentInterface? = null

                        override fun ok(imageUtils: com.steve1316.uma_android_automation.utils.CustomImageUtils, tries: Int): Boolean {
                            skillOkCalls++
                            return true
                        }

                        override fun close(imageUtils: com.steve1316.uma_android_automation.utils.CustomImageUtils, tries: Int): Boolean {
                            skillCloseCalls++
                            return true
                        }
                    }
                val skillResult = handler.handleDialogs(dialog = fakeSkillConfirmDialog)
                assertTrue(skillResult is DialogHandlerResult.Unhandled, "${taskClass.simpleName}: skill_list_confirmation must return Unhandled")
                assertEquals(0, skillOkCalls, "${taskClass.simpleName}: skill_list_confirmation must never press OK/Learn")
                assertEquals(0, skillCloseCalls, "${taskClass.simpleName}: skill_list_confirmation must not be acted on by DialogHandler")
            }
        }

        @Test
        fun `purchase_daily_race_ticket closes without spending and misc tasks refuse campaign dialogs and propagate unhandled popups`() {
            val unsafeClass = Class.forName("sun.misc.Unsafe")
            val theUnsafe = unsafeClass.getDeclaredField("theUnsafe").apply { isAccessible = true }.get(null)
            val allocate = unsafeClass.getMethod("allocateInstance", Class::class.java)
            val dummyImageUtils =
                allocate.invoke(theUnsafe, com.steve1316.uma_android_automation.utils.CustomImageUtils::class.java)
                    as com.steve1316.uma_android_automation.utils.CustomImageUtils

            val game = allocate.invoke(theUnsafe, Game::class.java) as Game
            val miscTask = allocate.invoke(theUnsafe, com.steve1316.uma_android_automation.bot.misc.TeamTrialsTask::class.java) as com.steve1316.uma_android_automation.bot.misc.MiscTask
            Game::class.java.getDeclaredField("imageUtils").apply {
                isAccessible = true
                set(game, dummyImageUtils)
            }
            Game::class.java.getDeclaredField("task").apply {
                isAccessible = true
                set(game, miscTask)
            }
            val handler = DialogHandler(game)

            // 1. purchase_daily_race_ticket closes via Cancel and never presses OK.
            var ticketOkCalls = 0
            var ticketCloseCalls = 0
            val fakeTicketDialog =
                object : com.steve1316.uma_android_automation.components.DialogInterface {
                    override val name: String = "purchase_daily_race_ticket"
                    override val title: String = "Purchase Daily Race Ticket"
                    override val buttons: List<com.steve1316.uma_android_automation.components.BaseComponentInterface> = emptyList()
                    override val closeButton: com.steve1316.uma_android_automation.components.BaseComponentInterface? = null
                    override val okButton: com.steve1316.uma_android_automation.components.BaseComponentInterface? = null

                    override fun ok(imageUtils: com.steve1316.uma_android_automation.utils.CustomImageUtils, tries: Int): Boolean {
                        ticketOkCalls++
                        return true
                    }

                    override fun close(imageUtils: com.steve1316.uma_android_automation.utils.CustomImageUtils, tries: Int): Boolean {
                        ticketCloseCalls++
                        return true
                    }
                }
            val ticketResult = handler.handleDialogs(dialog = fakeTicketDialog)
            assertTrue(ticketResult is DialogHandlerResult.Handled, "purchase_daily_race_ticket must close and return Handled")
            assertEquals(0, ticketOkCalls, "purchase_daily_race_ticket must never tap OK")
            assertEquals(1, ticketCloseCalls, "purchase_daily_race_ticket must close via Cancel")

            // 2. race_details under a misc task refuses to click Race! and returns Unhandled.
            var raceDetailsOkCalls = 0
            val fakeRaceDetails =
                object : com.steve1316.uma_android_automation.components.DialogInterface {
                    override val name: String = "race_details"
                    override val title: String = "Race Details"
                    override val buttons: List<com.steve1316.uma_android_automation.components.BaseComponentInterface> = emptyList()
                    override val closeButton: com.steve1316.uma_android_automation.components.BaseComponentInterface? = null
                    override val okButton: com.steve1316.uma_android_automation.components.BaseComponentInterface? = null

                    override fun ok(imageUtils: com.steve1316.uma_android_automation.utils.CustomImageUtils, tries: Int): Boolean {
                        raceDetailsOkCalls++
                        return true
                    }
                }
            val raceDetailsResult = handler.handleDialogs(dialog = fakeRaceDetails)
            assertTrue(raceDetailsResult is DialogHandlerResult.Unhandled, "non-Campaign race_details must return Unhandled")
            assertEquals(0, raceDetailsOkCalls, "non-Campaign race_details must never click Race!")

            // 3. skill_list_confirm_exit under a misc task refuses to enter confirmValidatedSkillListExit and returns Unhandled.
            val exitResult =
                try {
                    handler.handleDialogs(dialog = com.steve1316.uma_android_automation.components.DialogSkillListConfirmExit)
                } catch (_: Throwable) {
                    null
                }
            assertTrue(exitResult is DialogHandlerResult.Unhandled, "non-Campaign skill_list_confirm_exit must return Unhandled without capturing or tapping OK")

            // 4. Unhandled dialog inside runHandleAllDialogsLoop raises IllegalStateException, and MiscTask.handleIncidentalPopups does not swallow it.
            var caughtUnhandled = false
            try {
                runHandleAllDialogsLoop(
                    timeoutMs = 5000,
                    handleOne = { handler.handleDialogs(dialog = fakeRaceDetails) },
                    consumeConfirmedRecoveryDialogName = { null },
                    consumeCancelledRecoveryDialogName = { null },
                    isDialogBannerVisible = { true },
                    pendingState = PendingRecoveryDialog(),
                    onHandled = null,
                    onBannerStillVisible = {},
                    onRecoveryDialogCompletedTurn = {},
                )
            } catch (_: IllegalStateException) {
                caughtUnhandled = true
            }
            assertTrue(caughtUnhandled, "runHandleAllDialogsLoop must throw IllegalStateException on Unhandled dialog")

            val miscSrc = source("bot/misc/MiscTask.kt")
            val incidental = miscSrc.substringAfter("protected open fun handleIncidentalPopups(): Boolean {").substringBefore("\n    protected fun trackProgress(")
            assertFalse(
                incidental.contains("catch (e: IllegalStateException)"),
                "MiscTask.handleIncidentalPopups must propagate IllegalStateException to Task.start instead of returning false and falling through",
            )
            assertTrue(incidental.contains("return tryHandleAllDialogs(timeoutMs = 5000)"))
        }

        @Test
        fun `career-end skill list under a dialog banner is kept out of CAREER_END_SKILL_SCREEN so the dialog handler runs`() {
            assertFalse(
                CareerLaunchNavigator.isVerifiedSkillListHandlerFrame(
                    hasFullStats = true,
                    hasDialogBanner = true,
                    hasSkillPointsLabel = true,
                    requireSkillPointsLabel = true,
                ),
                "a covered career-end skill list frame is rejected by handlePostRunOrCareerEndSkillList",
            )
            val navSrc = source("CareerLaunchNavigator.kt")
            val detectSkillBlock =
                navSrc
                    .substringAfter("val skillLabelConfidence = 0.60")
                    .substringBefore("LabelScenarioSelectHeader.check(")
            val dialogCheckIdx = detectSkillBlock.indexOf("if (!DialogUtils.check(iu, sourceBitmap = bitmap)) {")
            val logCheckIdx = detectSkillBlock.indexOf("if (ButtonLog.check(iu, sourceBitmap = bitmap)) {")
            val careerEndIdx = detectSkillBlock.indexOf("return LaunchScreenState.CAREER_END_SKILL_SCREEN")
            assertTrue(
                dialogCheckIdx in 0 until logCheckIdx && logCheckIdx < careerEndIdx,
                "DialogUtils.check must gate both MID_CAREER_SKILL_SCREEN and CAREER_END_SKILL_SCREEN so a covering dialog falls through instead of looping Continue",
            )
        }

        @Test
        fun `foreground change during Reset aborts skill-list exit and resume settle before pressing Back`() {
            var gen = 5L
            var navBackCalls = 0
            val navExited =
                CareerLaunchNavigator.executeSkillListExit(
                    isStopped = { false },
                    clickReset = {
                        gen++
                        false
                    },
                    waitAfterReset = {},
                    clickBack = {
                        navBackCalls++
                        true
                    },
                    waitAfterBack = {},
                    confirmExitDialog = { SkillListExitConfirmResult.NO_DIALOG },
                    waitAfterConfirm = {},
                    foregroundGeneration = { gen },
                )
            assertFalse(navExited, "executeSkillListExit must abort when foreground changed during Reset")
            assertEquals(0, navBackCalls, "Back must never be tapped after a foreground-aborted Reset")

            var settleGen = 9L
            var settleBackCalls = 0
            val settleStep = ResumeSettleStep(ResumeSettleAction.RESET_AND_BACK, "Skill List")
            val settlePressed =
                executeResumeSettlePress(
                    step = settleStep,
                    isStopped = { false },
                    clickCancel = { false },
                    clickReset = {
                        settleGen++
                        false
                    },
                    waitAfterReset = {},
                    clickBack = {
                        settleBackCalls++
                        true
                    },
                    confirmDiscardExit = { false },
                    foregroundGeneration = { settleGen },
                )
            assertFalse(settlePressed, "executeResumeSettlePress must abort when foreground changed during Reset")
            assertEquals(0, settleBackCalls, "Back must never be tapped in resume settle after a foreground-aborted Reset")
        }

        @Test
        fun `handleMidCareerSkillScreen verifies Full Stats, no dialog banner, and ButtonLog before exiting`() {
            val navSrc = source("CareerLaunchNavigator.kt")
            val midCareer =
                navSrc
                    .substringAfter("private fun handleMidCareerSkillScreen(): TransitionResult =")
                    .substringBefore("private fun confirmSkillListExitDialogIfPresent()")
            val verifyIdx = midCareer.indexOf("isVerifiedSkillListHandlerFrame(")
            val logCheckIdx = midCareer.indexOf("&& ButtonLog.check(iu, sourceBitmap = bitmap)")
            val bailIdx = midCareer.indexOf("if (!stillMidCareerSkillList) {")
            val continueIdx = midCareer.indexOf("TransitionResult.Continue", bailIdx)
            val exitIdx = midCareer.indexOf("executeSkillListExit(")
            assertTrue(
                verifyIdx in 0 until logCheckIdx &&
                    logCheckIdx < bailIdx &&
                    bailIdx < continueIdx &&
                    continueIdx < exitIdx,
                "handleMidCareerSkillScreen must verify Full Stats, no dialog banner, and ButtonLog and return Continue before executeSkillListExit",
            )
            assertTrue(midCareer.contains("hasFullStats = ButtonSkillListFullStats.check(iu, sourceBitmap = bitmap)"))
            assertTrue(midCareer.contains("hasDialogBanner = DialogUtils.check(iu, sourceBitmap = bitmap)"))
        }

        @Test
        fun `misc tasks refuse every campaign-only accepting dialog without tapping OK or Close`() {
            val unsafeClass = Class.forName("sun.misc.Unsafe")
            val theUnsafe = unsafeClass.getDeclaredField("theUnsafe").apply { isAccessible = true }.get(null)
            val alloc = unsafeClass.getMethod("allocateInstance", Class::class.java)
            val taskField = Game::class.java.getDeclaredField("task").apply { isAccessible = true }
            val imageUtilsField = Game::class.java.getDeclaredField("imageUtils").apply { isAccessible = true }

            val campaignOnlyDialogs =
                listOf(
                    "concert_skip_confirmation",
                    "infirmary",
                    "no_retries",
                    "overwrite",
                    "quick_mode_settings",
                    "race_details",
                    "race_playback",
                    "race_recommendations",
                    "recreation",
                    "rest",
                    "rest_and_recreation",
                    "skill_list_confirmation",
                    "skill_list_confirm_exit",
                )

            val dummyImageUtils =
                alloc.invoke(
                    theUnsafe,
                    com.steve1316.uma_android_automation.utils.CustomImageUtils::class.java,
                ) as com.steve1316.uma_android_automation.utils.CustomImageUtils

            for (taskClass in listOf(
                com.steve1316.uma_android_automation.bot.misc.TeamTrialsTask::class.java,
                com.steve1316.uma_android_automation.bot.misc.DailyRaceTask::class.java,
            )) {
                val game = alloc.invoke(theUnsafe, Game::class.java) as Game
                val miscTask = alloc.invoke(theUnsafe, taskClass) as Task
                taskField.set(game, miscTask)
                imageUtilsField.set(game, dummyImageUtils)
                val handler = DialogHandler(game)

                for (dialogName in campaignOnlyDialogs) {
                    var okCalls = 0
                    var closeCalls = 0
                    val fakeDialog =
                        object : com.steve1316.uma_android_automation.components.DialogInterface {
                            override val name: String = dialogName
                            override val title: String = dialogName
                            override val buttons: List<com.steve1316.uma_android_automation.components.BaseComponentInterface> = emptyList()
                            override val closeButton: com.steve1316.uma_android_automation.components.BaseComponentInterface? = null
                            override val okButton: com.steve1316.uma_android_automation.components.BaseComponentInterface? = null

                            override fun ok(imageUtils: com.steve1316.uma_android_automation.utils.CustomImageUtils, tries: Int): Boolean {
                                okCalls++
                                return true
                            }

                            override fun close(imageUtils: com.steve1316.uma_android_automation.utils.CustomImageUtils, tries: Int): Boolean {
                                closeCalls++
                                return true
                            }
                        }

                    val result = handler.handleDialogs(dialog = fakeDialog)
                    assertTrue(
                        result is DialogHandlerResult.Unhandled,
                        "${taskClass.simpleName}: $dialogName must return Unhandled instead of $result",
                    )
                    assertEquals(0, okCalls, "${taskClass.simpleName}: $dialogName must never press OK")
                    assertEquals(0, closeCalls, "${taskClass.simpleName}: $dialogName must never press Close")

                    val deferred = handler.handleDialogs(dialog = fakeDialog, args = mapOf("bShouldDefer" to true))
                    assertTrue(
                        deferred is DialogHandlerResult.Deferred,
                        "${taskClass.simpleName}: bShouldDefer must still take precedence for $dialogName",
                    )
                }
            }
        }

        @Test
        fun `failed ticket or non-campaign alarm clock close returns Unhandled so dialog loop bails instead of spinning`() {
            val unsafeClass = Class.forName("sun.misc.Unsafe")
            val theUnsafe = unsafeClass.getDeclaredField("theUnsafe").apply { isAccessible = true }.get(null)
            val alloc = unsafeClass.getMethod("allocateInstance", Class::class.java)
            val taskField = Game::class.java.getDeclaredField("task").apply { isAccessible = true }
            val imageUtilsField = Game::class.java.getDeclaredField("imageUtils").apply { isAccessible = true }

            val game = alloc.invoke(theUnsafe, Game::class.java) as Game
            val miscTask = alloc.invoke(theUnsafe, com.steve1316.uma_android_automation.bot.misc.TeamTrialsTask::class.java) as Task
            val dummyImageUtils =
                alloc.invoke(
                    theUnsafe,
                    com.steve1316.uma_android_automation.utils.CustomImageUtils::class.java,
                ) as com.steve1316.uma_android_automation.utils.CustomImageUtils
            taskField.set(game, miscTask)
            imageUtilsField.set(game, dummyImageUtils)
            val handler = DialogHandler(game)

            for (dialogName in listOf("purchase_daily_race_ticket", "purchase_alarm_clock")) {
                var okCalls = 0
                var closeCalls = 0
                val stuckDialog =
                    object : com.steve1316.uma_android_automation.components.DialogInterface {
                        override val name: String = dialogName
                        override val title: String = dialogName
                        override val buttons: List<com.steve1316.uma_android_automation.components.BaseComponentInterface> = emptyList()
                        override val closeButton: com.steve1316.uma_android_automation.components.BaseComponentInterface? = null
                        override val okButton: com.steve1316.uma_android_automation.components.BaseComponentInterface? = null

                        override fun ok(imageUtils: com.steve1316.uma_android_automation.utils.CustomImageUtils, tries: Int): Boolean {
                            okCalls++
                            return true
                        }

                        override fun close(imageUtils: com.steve1316.uma_android_automation.utils.CustomImageUtils, tries: Int): Boolean {
                            closeCalls++
                            return false
                        }
                    }

                val single = handler.handleDialogs(dialog = stuckDialog)
                assertTrue(single is DialogHandlerResult.Unhandled, "$dialogName must return Unhandled when close() returns false")
                assertEquals(0, okCalls, "$dialogName must never tap OK")
                assertEquals(1, closeCalls)

                closeCalls = 0
                var loopThrows = false
                try {
                    runHandleAllDialogsLoop(
                        timeoutMs = 5000,
                        handleOne = { handler.handleDialogs(dialog = stuckDialog) },
                        consumeConfirmedRecoveryDialogName = { null },
                        consumeCancelledRecoveryDialogName = { null },
                        isDialogBannerVisible = { true },
                        pendingState = PendingRecoveryDialog(),
                        onHandled = null,
                        onBannerStillVisible = {},
                        onRecoveryDialogCompletedTurn = {},
                    )
                } catch (_: IllegalStateException) {
                    loopThrows = true
                }
                assertTrue(loopThrows, "$dialogName with failing close() must bail out via IllegalStateException instead of spinning")
                assertEquals(1, closeCalls, "$dialogName loop must stop on the first failed close instead of spinning until timeout")
            }
        }

        @Test
        fun `failed Career Alarm Clock decline returns Unhandled without marking retry policy skipped`() {
            val fakeAlarmDialog =
                object : com.steve1316.uma_android_automation.components.DialogInterface {
                    override val name: String = "purchase_alarm_clock"
                    override val title: String = "Purchase Alarm Clock"
                    override val buttons: List<com.steve1316.uma_android_automation.components.BaseComponentInterface> = emptyList()
                    override val closeButton: com.steve1316.uma_android_automation.components.BaseComponentInterface? = null
                    override val okButton: com.steve1316.uma_android_automation.components.BaseComponentInterface? = null
                }
            var markedSkipped = 0
            var closeCalls = 0
            var loopThrows = false
            try {
                runHandleAllDialogsLoop(
                    timeoutMs = 5000,
                    handleOne = {
                        DialogHandler.declineCampaignAlarmClock(
                            dialog = fakeAlarmDialog,
                            closeDialog = {
                                closeCalls++
                                false
                            },
                            markSkipped = { markedSkipped++ },
                        )
                    },
                    consumeConfirmedRecoveryDialogName = { null },
                    consumeCancelledRecoveryDialogName = { null },
                    isDialogBannerVisible = { true },
                    pendingState = PendingRecoveryDialog(),
                    onHandled = null,
                    onBannerStillVisible = {},
                    onRecoveryDialogCompletedTurn = {},
                )
            } catch (_: IllegalStateException) {
                loopThrows = true
            }
            assertTrue(loopThrows, "failed Career Alarm Clock close must bail out of dialog loop via IllegalStateException")
            assertEquals(1, closeCalls, "must stop after the first failed close")
            assertEquals(0, markedSkipped, "failed Career Alarm Clock close must not mark alarmClockPolicySkipped")

            val okResult =
                DialogHandler.declineCampaignAlarmClock(
                    dialog = fakeAlarmDialog,
                    closeDialog = {
                        closeCalls++
                        true
                    },
                    markSkipped = { markedSkipped++ },
                )
            assertTrue(okResult is DialogHandlerResult.Handled)
            assertEquals(2, closeCalls)
            assertEquals(1, markedSkipped, "successful Career Alarm Clock close must mark alarmClockPolicySkipped")

            val dhSrc = source("bot/DialogHandler.kt")
            val alarmBranch = dhSrc.substringAfter("\"purchase_alarm_clock\" -> {").substringBefore("\"purchase_daily_race_ticket\" -> {")
            assertTrue(alarmBranch.contains("declineCampaignAlarmClock("), "Career Alarm Clock decline must route through declineCampaignAlarmClock")
        }

        private fun source(relative: String): String = File(kotlinRoot(), relative).readText().replace("\r\n", "\n")

        private fun kotlinRoot(): File {
            var dir: File? = File(System.getProperty("user.dir") ?: ".")
            repeat(5) {
                val a = File(dir, "src/main/java/com/steve1316/uma_android_automation")
                if (a.isDirectory) return a
                val b = File(dir, "android/app/src/main/java/com/steve1316/uma_android_automation")
                if (b.isDirectory) return b
                dir = dir?.parentFile
            }
            throw IllegalStateException("could not locate the Kotlin source root from ${System.getProperty("user.dir")}")
        }
    }
}
