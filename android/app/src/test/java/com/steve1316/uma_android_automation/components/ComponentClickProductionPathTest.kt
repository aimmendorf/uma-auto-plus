package com.steve1316.uma_android_automation.components

import android.graphics.Bitmap
import com.steve1316.uma_android_automation.CareerLaunchNavigator
import com.steve1316.uma_android_automation.CareerLaunchNavigator.LaunchScreenState
import com.steve1316.uma_android_automation.CareerLaunchNavigator.PostRunSkillListAction
import com.steve1316.uma_android_automation.CareerLaunchNavigator.TransitionResult
import com.steve1316.uma_android_automation.bot.DialogHandlerResult
import com.steve1316.uma_android_automation.bot.OwnUiForeground
import com.steve1316.uma_android_automation.bot.ResumeScreen
import com.steve1316.uma_android_automation.bot.ResumeSettleAction
import com.steve1316.uma_android_automation.bot.ResumeSettleStep
import com.steve1316.uma_android_automation.bot.STUCK_ON_SCREEN
import com.steve1316.uma_android_automation.bot.SkillListExitConfirmResult
import com.steve1316.uma_android_automation.bot.Training
import com.steve1316.uma_android_automation.bot.completeFallbackTraineeRecreation
import com.steve1316.uma_android_automation.bot.completeMoodRecreationStep
import com.steve1316.uma_android_automation.bot.executeResumeSettlePress
import com.steve1316.uma_android_automation.bot.isMidCareerResumeScreen
import com.steve1316.uma_android_automation.bot.runStartupResumeSettle
import com.steve1316.uma_android_automation.types.StatName
import com.steve1316.uma_android_automation.types.cancelAndExitSkillList
import com.steve1316.uma_android_automation.utils.CustomImageUtils
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.opencv.core.Point
import java.io.File

class ComponentClickProductionPathTest {
    private val unsafeType = Class.forName("sun.misc.Unsafe")
    private val unsafe = unsafeType.getDeclaredField("theUnsafe").apply { isAccessible = true }.get(null)

    private fun <T> allocate(type: Class<T>): T =
        type.cast(unsafeType.getMethod("allocateInstance", Class::class.java).invoke(unsafe, type))!!

    private fun mainSource(relativePath: String): String {
        val candidates =
            listOf(
                File("src/main/java/com/steve1316/uma_android_automation/$relativePath"),
                File("android/app/src/main/java/com/steve1316/uma_android_automation/$relativePath"),
            )
        val file = candidates.firstOrNull { it.exists() } ?: error("Source file not found: $relativePath")
        return file.readText().replace("\r\n", "\n")
    }

    private fun methodBody(source: String, signature: String): String {
        val start = source.indexOf(signature)
        assertTrue(start >= 0, "Expected signature not found: $signature")
        val next = source.indexOf("\n    private fun ", start + signature.length)
            .let { a ->
                val b = source.indexOf("\n    fun ", start + signature.length)
                val c = source.indexOf("\n    open fun ", start + signature.length)
                listOf(a, b, c).filter { it > start }.minOrNull() ?: source.length
            }
        return source.substring(start, next)
    }

    @Test
    fun `ComponentInterface click returns false when tap is rejected and true when tap succeeds`() {
        val imageUtils = allocate(CustomImageUtils::class.java)
        val bitmap = allocate(Bitmap::class.java)
        var tapResult = false
        var tapCalls = 0
        var lookupPoint: Point? = Point(120.0, 240.0)

        val component =
            object : ComponentInterface {
                override val template: Template = Template("components/test")

                override fun find(imageUtils: CustomImageUtils, region: IntArray?, tries: Int, confidence: Double?): Pair<Point?, Bitmap> =
                    Pair(lookupPoint, bitmap)

                override fun findImageWithBitmap(imageUtils: CustomImageUtils, sourceBitmap: Bitmap, region: IntArray?, confidence: Double?): Point? =
                    lookupPoint

                override fun tap(x: Double, y: Double, imageName: String?, taps: Int): Boolean {
                    tapCalls++
                    return tapResult
                }
            }

        assertFalse(component.click(imageUtils), "rejected tap on live find must return false")
        assertFalse(component.click(imageUtils, sourceBitmap = bitmap), "rejected tap on bitmap find must return false")
        assertEquals(2, tapCalls)

        tapResult = true
        assertTrue(component.click(imageUtils), "accepted tap on live find must return true")
        assertTrue(component.click(imageUtils, sourceBitmap = bitmap), "accepted tap on bitmap find must return true")
        assertEquals(4, tapCalls)

        lookupPoint = null
        assertFalse(component.click(imageUtils), "missed lookup must return false without tapping")
        assertEquals(4, tapCalls)
    }

    @Test
    fun `ButtonInterface click returns false and skips handleDialogs when tap is rejected`() {
        val imageUtils = allocate(CustomImageUtils::class.java)
        val bitmap = allocate(Bitmap::class.java)
        var tapResult = false
        var tapCalls = 0
        var handleDialogsCalls = 0
        var lastArgs: Map<String, Any>? = null

        val button =
            object : ButtonInterface {
                override val template: Template = Template("components/test_button")

                override fun find(imageUtils: CustomImageUtils, region: IntArray?, tries: Int, confidence: Double?): Pair<Point?, Bitmap> =
                    Pair(Point(300.0, 400.0), bitmap)

                override fun findImageWithBitmap(imageUtils: CustomImageUtils, sourceBitmap: Bitmap, region: IntArray?, confidence: Double?): Point? =
                    Point(300.0, 400.0)

                override fun tap(x: Double, y: Double, imageName: String?, taps: Int): Boolean {
                    tapCalls++
                    return tapResult
                }
            }

        val dialogCallback: (DialogInterface?, Map<String, Any>) -> DialogHandlerResult = { _, args ->
            handleDialogsCalls++
            lastArgs = args
            DialogHandlerResult.NoDialogDetected
        }

        assertFalse(
            button.click(imageUtils, handleDialogs = dialogCallback, bTriggersLoading = true),
            "rejected button tap must return false",
        )
        assertFalse(
            button.click(imageUtils, sourceBitmap = bitmap, handleDialogs = dialogCallback, bTriggersLoading = true),
            "rejected bitmap button tap must return false",
        )
        assertEquals(2, tapCalls)
        assertEquals(0, handleDialogsCalls, "handleDialogs must not run when the button tap was rejected")

        tapResult = true
        assertTrue(
            button.click(imageUtils, handleDialogs = dialogCallback, bTriggersLoading = true),
            "accepted button tap must return true",
        )
        assertEquals(3, tapCalls)
        assertEquals(1, handleDialogsCalls)
        assertEquals(true, lastArgs?.get("bShouldWait"))
        assertEquals(true, lastArgs?.get("bShouldWaitForLoading"))
    }

    @Test
    fun `ComponentInterface clickValidated taps only on validated frame and aborts on stop or own UI`() {
        val imageUtils = allocate(CustomImageUtils::class.java)
        val validatedBitmap = allocate(Bitmap::class.java)
        var capturedBitmap: Bitmap? = null
        var lookupCount = 0
        var dispatchedTapCount = 0
        var dispatchedTapResult = true
        var stopped = false
        var onLookupHook: () -> Unit = {}

        val component =
            object : ComponentInterface {
                override val template: Template = Template("components/ok")

                override fun find(imageUtils: CustomImageUtils, region: IntArray?, tries: Int, confidence: Double?): Pair<Point?, Bitmap> =
                    throw AssertionError("clickValidated must never recapture via find()")

                override fun findImageWithBitmap(imageUtils: CustomImageUtils, sourceBitmap: Bitmap, region: IntArray?, confidence: Double?): Point? {
                    lookupCount++
                    capturedBitmap = sourceBitmap
                    onLookupHook()
                    return Point(540.0, 1200.0)
                }

                override fun tap(x: Double, y: Double, imageName: String?, taps: Int): Boolean =
                    throw AssertionError("clickValidated must dispatch via non-waiting tapDispatched()")

                override fun tapDispatched(x: Double, y: Double, imageName: String?, taps: Int): Boolean {
                    dispatchedTapCount++
                    return dispatchedTapResult
                }
            }

        val previousOwnUi = OwnUiForeground.resumed
        try {
            OwnUiForeground.resumed = false
            assertTrue(component.clickValidated(imageUtils, sourceBitmap = validatedBitmap, isStopped = { stopped }))
            assertSame(validatedBitmap, capturedBitmap, "lookup must use the exact validated bitmap")
            assertEquals(1, lookupCount)
            assertEquals(1, dispatchedTapCount)

            dispatchedTapResult = false
            assertFalse(component.clickValidated(imageUtils, sourceBitmap = validatedBitmap, isStopped = { stopped }))
            assertEquals(2, dispatchedTapCount)

            dispatchedTapResult = true
            stopped = true
            assertFalse(component.clickValidated(imageUtils, sourceBitmap = validatedBitmap, isStopped = { stopped }))
            assertEquals(2, lookupCount, "stop before lookup must skip template lookup")
            assertEquals(2, dispatchedTapCount, "stop before lookup must not tap")

            stopped = false
            onLookupHook = { stopped = true }
            assertFalse(component.clickValidated(imageUtils, sourceBitmap = validatedBitmap, isStopped = { stopped }))
            assertEquals(3, lookupCount)
            assertEquals(2, dispatchedTapCount, "stop raised during lookup must abort with zero tap")

            stopped = false
            onLookupHook = { OwnUiForeground.resumed = true }
            assertFalse(component.clickValidated(imageUtils, sourceBitmap = validatedBitmap, isStopped = { stopped }))
            assertEquals(4, lookupCount)
            assertEquals(2, dispatchedTapCount, "own UI appearing during lookup must abort with zero tap")

            // Own UI entering AND leaving during template lookup (resumed returns to false) must still abort via generation mismatch.
            OwnUiForeground.resumed = false
            onLookupHook = {
                OwnUiForeground.resumed = true
                OwnUiForeground.resumed = false
            }
            assertFalse(component.clickValidated(imageUtils, sourceBitmap = validatedBitmap, isStopped = { stopped }))
            assertEquals(5, lookupCount)
            assertEquals(2, dispatchedTapCount, "own UI entering and leaving during lookup must abort with zero tap")

            // Generation mismatch between frame capture and clickValidated entry must abort before lookup.
            val staleGen = OwnUiForeground.generation()
            OwnUiForeground.resumed = true
            OwnUiForeground.resumed = false
            onLookupHook = {}
            assertFalse(
                component.clickValidated(
                    imageUtils,
                    sourceBitmap = validatedBitmap,
                    isStopped = { stopped },
                    expectedGeneration = staleGen,
                ),
            )
            assertEquals(5, lookupCount, "stale capture generation must abort before lookup")
            assertEquals(2, dispatchedTapCount, "stale capture generation must not tap")

            onLookupHook = {}
            OwnUiForeground.resumed = true
            assertFalse(component.clickValidated(imageUtils, sourceBitmap = validatedBitmap, isStopped = { stopped }))
            assertEquals(5, lookupCount, "own UI already in front must skip lookup")
            assertEquals(2, dispatchedTapCount, "own UI already in front must not tap")
        } finally {
            OwnUiForeground.resumed = previousOwnUi
        }
    }

    @Test
    fun `plain component click aborts on foreground generation change and Skip aborts Learn confirmation`() {
        val imageUtils = allocate(CustomImageUtils::class.java)
        val bitmap = allocate(Bitmap::class.java)
        var tapCount = 0
        var onLookup: () -> Unit = {}

        val plain =
            object : ComponentInterface {
                override val template: Template = Template("components/cancel")

                override fun find(imageUtils: CustomImageUtils, region: IntArray?, tries: Int, confidence: Double?): Pair<Point?, Bitmap> =
                    Pair(Point(310.0, 1200.0), bitmap)

                override fun findImageWithBitmap(imageUtils: CustomImageUtils, sourceBitmap: Bitmap, region: IntArray?, confidence: Double?): Point? {
                    onLookup()
                    return Point(310.0, 1200.0)
                }

                override fun tapDispatched(x: Double, y: Double, imageName: String?, taps: Int): Boolean {
                    tapCount++
                    return true
                }
            }

        val prevOwnUi = OwnUiForeground.resumed
        val prevRunning = com.steve1316.automation_library.utils.BotService.isRunning
        val prevStop = com.steve1316.uma_android_automation.StartModule.queueStopRequested
        val prevSkip = com.steve1316.uma_android_automation.StartModule.queueSkipRequested
        try {
            // 1. Plain ComponentInterface.click aborts with zero tap when own UI flickers during lookup.
            OwnUiForeground.resumed = false
            onLookup = {
                OwnUiForeground.resumed = true
                OwnUiForeground.resumed = false
            }
            assertFalse(plain.click(imageUtils, sourceBitmap = bitmap), "plain click must abort when foreground generation changed during lookup")
            assertEquals(0, tapCount)

            // Normal click with unchanged generation succeeds.
            onLookup = {}
            assertTrue(plain.click(imageUtils, sourceBitmap = bitmap))
            assertEquals(1, tapCount)

            // 2. Generation mismatch in dispatchComponentClick aborts without tapping; when own UI is still in front, waitForGame holds before returning false.
            var waitedForGame = false
            assertFalse(
                dispatchComponentClick(
                    point = Point(310.0, 1200.0),
                    performTap = {
                        tapCount++
                        true
                    },
                    startGeneration = 10L,
                    currentGeneration = { 10L },
                    ownUiInFront = { true },
                    waitForGame = {
                        waitedForGame = true
                        true
                    },
                ),
            )
            assertTrue(waitedForGame, "own UI in front must hold via waitForGame before returning false")
            assertEquals(1, tapCount)

            assertFalse(
                dispatchComponentClick(
                    point = Point(310.0, 1200.0),
                    performTap = {
                        tapCount++
                        true
                    },
                    startGeneration = 10L,
                    currentGeneration = { 11L },
                    ownUiInFront = { false },
                ),
            )
            assertEquals(1, tapCount)

            // Foreground change during Continue Career click returns Continue (re-detect) instead of hard Failed.
            val nav = allocate(CareerLaunchNavigator::class.java)
            var navGen = 20L
            val continueRes =
                nav.stepContinueCareerDialog(
                    clickResume = {
                        navGen = 21L
                        false
                    },
                    waitAfterClick = {},
                    isResumeStillVisible = { true },
                    foregroundGeneration = { navGen },
                    ownUiInFront = { false },
                    waitForGame = { false },
                )
            assertEquals(TransitionResult.Continue, continueRes, "foreground switch during Resume click must re-detect instead of failing the queue")

            // 3. queueSkipRequested raised during Skill List Learn inspection aborts Learn via isGestureAborted.
            com.steve1316.automation_library.utils.BotService.isRunning = true
            com.steve1316.uma_android_automation.StartModule.queueStopRequested = false
            com.steve1316.uma_android_automation.StartModule.queueSkipRequested = false
            OwnUiForeground.resumed = false
            var learnTaps = 0
            val learnConfirmed =
                com.steve1316.uma_android_automation.bot.confirmValidatedSkillListLearn(
                    isStopped = ::isGestureAborted,
                    capture = { bitmap },
                    inspect = {
                        com.steve1316.uma_android_automation.StartModule.queueSkipRequested = true
                        com.steve1316.uma_android_automation.bot.SkillListLearnDialogRead(
                            bannerVisible = true,
                            dialogTitle = "Confirmation",
                            isGrandConcertLesson = false,
                            hasLearn = true,
                            hasCancel = true,
                        )
                    },
                    clickLearn = {
                        learnTaps++
                        true
                    },
                )
            assertFalse(learnConfirmed, "Skip raised during Learn inspection must abort Learn")
            assertEquals(0, learnTaps)
        } finally {
            OwnUiForeground.resumed = prevOwnUi
            com.steve1316.automation_library.utils.BotService.isRunning = prevRunning
            com.steve1316.uma_android_automation.StartModule.queueStopRequested = prevStop
            com.steve1316.uma_android_automation.StartModule.queueSkipRequested = prevSkip
        }
    }

    @Test
    fun `post-skip between-run navigation clears queueSkipRequested and dispatches validated dialog taps`() {
        val prevRunning = com.steve1316.automation_library.utils.BotService.isRunning
        val prevStop = com.steve1316.uma_android_automation.StartModule.queueStopRequested
        val prevSkip = com.steve1316.uma_android_automation.StartModule.queueSkipRequested
        val prevOwnUi = OwnUiForeground.resumed
        try {
            com.steve1316.automation_library.utils.BotService.isRunning = true
            com.steve1316.uma_android_automation.StartModule.queueStopRequested = false
            com.steve1316.uma_android_automation.StartModule.queueSkipRequested = true
            OwnUiForeground.resumed = false

            // Between-run navigation stop predicate does NOT abort on queueSkipRequested, so validated dialog taps still dispatch.
            var tapped = 0
            val dispatched =
                dispatchValidatedComponentClick(
                    isStopped = {
                        !com.steve1316.automation_library.utils.BotService.isRunning ||
                            com.steve1316.uma_android_automation.StartModule.queueStopRequested ||
                            Thread.currentThread().isInterrupted
                    },
                    ownUiInFront = { false },
                    waitForGame = { false },
                    findPoint = { Point(540.0, 1200.0) },
                    performTap = {
                        tapped++
                        true
                    },
                )
            assertTrue(dispatched, "between-run validated dialog tap must dispatch even if queueSkipRequested was set")
            assertEquals(1, tapped)

            // Production wiring: StartModule resets queueSkipRequested in TASK_RESULT_SKIPPED_BY_QUEUE before LAUNCH_NEXT,
            // and CareerLaunchNavigator's between-run dialog/unmatched/results handlers do not pass ::isGestureAborted.
            val startSrc = mainSource("StartModule.kt")
            val skippedBranch = startSrc.substringAfter("TaskResultCode.TASK_RESULT_SKIPPED_BY_QUEUE -> {").substringBefore("TaskResultCode.TASK_RESULT_BREAKPOINT_REACHED")
            assertTrue(skippedBranch.contains("queueSkipRequested = false"), "TASK_RESULT_SKIPPED_BY_QUEUE must clear queueSkipRequested before post-skip navigation")

            val navSrc = mainSource("CareerLaunchNavigator.kt")
            for (sig in listOf(
                "    private fun handleBetweenRunDialog(): TransitionResult {",
                "    private fun handleUnmatchedConfirmDialog(): TransitionResult {",
                "    private fun handlePostRunResults(): TransitionResult {",
            )) {
                val body = methodBody(navSrc, sig)
                assertFalse(body.contains("isStopped = ::isGestureAborted"), "$sig must not abort validated taps on queueSkipRequested")
                assertTrue(body.contains("StartModule.queueStopRequested"), "$sig must still honor queueStopRequested")
            }
        } finally {
            OwnUiForeground.resumed = prevOwnUi
            com.steve1316.automation_library.utils.BotService.isRunning = prevRunning
            com.steve1316.uma_android_automation.StartModule.queueStopRequested = prevStop
            com.steve1316.uma_android_automation.StartModule.queueSkipRequested = prevSkip
        }
    }

    @Test
    fun `navigator, startup settle, and dialog handler wire Skill List exit OK through clickValidated on the validated frame`() {
        val navigator = mainSource("CareerLaunchNavigator.kt")
        val confirmNav = methodBody(navigator, "    private fun confirmSkillListExitDialogIfPresent(): SkillListExitConfirmResult {")
        assertTrue(confirmNav.contains("confirmValidatedSkillListExitResult("))
        assertTrue(confirmNav.contains("ButtonOk.clickValidated("))
        assertTrue(confirmNav.contains("sourceBitmap = validatedBitmap"))
        assertFalse(confirmNav.contains("ButtonOk.click("))

        val game = mainSource("bot/Game.kt")
        val settlePress = methodBody(game, "    private fun pressResumeSettle(step: ResumeSettleStep): Boolean {")
        assertTrue(settlePress.contains("confirmValidatedSkillListExit("))
        assertTrue(settlePress.contains("ButtonOk.clickValidated("))
        assertTrue(settlePress.contains("sourceBitmap = validatedBitmap"))
        assertFalse(settlePress.contains("ButtonOk.click("))

        val dialogHandler = mainSource("bot/DialogHandler.kt")
        val exitStart = dialogHandler.indexOf("\"skill_list_confirm_exit\" -> {")
        assertTrue(exitStart >= 0)
        val exitEnd = dialogHandler.indexOf("\"skills_learned\" -> {", exitStart)
        val exitBranch = dialogHandler.substring(exitStart, exitEnd)
        assertTrue(exitBranch.contains("confirmValidatedSkillListExit("))
        assertTrue(exitBranch.contains("ButtonOk.clickValidated("))
        assertTrue(exitBranch.contains("sourceBitmap = validatedBitmap"))
        assertFalse(exitBranch.contains("dialog.ok("))
    }

    @Test
    fun `Training executeTraining and forced Finale Wit wire click failure into turnAdvanced false`() {
        var committed = 0
        var failedCalls = 0
        val failedExecution =
            Training.executeTrainingWithWarningDismissal(
                clickButton = { false },
                waitForWarningDialog = { throw AssertionError("should not wait when click failed") },
                checkStopBeforeWarning = {},
                warningOkVisible = { false },
                clickWarningOk = { false },
                waitForLoading = {},
                onCommitted = { committed++ },
                onFailed = { failedCalls++ },
            )
        assertFalse(failedExecution)
        assertEquals(0, committed)
        assertEquals(1, failedCalls)

        var finalizeSideEffect = 0
        val outcome =
            Training.finalizeTrainingExecution(
                trainingSelected = StatName.SPEED,
                execute = { failedExecution },
                onExecuted = { finalizeSideEffect++ },
            )
        assertFalse(outcome.turnAdvanced)
        assertEquals(null, outcome.selectedTraining)
        assertEquals(0, finalizeSideEffect)

        var forcedWitAdvanced = false
        val forcedClicked =
            Training.executeTrainingClick(
                clickButton = { false },
                onClicked = { forcedWitAdvanced = true },
            )
        assertFalse(forcedClicked)
        assertFalse(forcedWitAdvanced)
        assertSame(ButtonTrainingWit, Training.forcedFinaleWitButton("URA Finale"))
        assertSame(ButtonTrainingWitGrandConcert, Training.forcedFinaleWitButton("Grand Concert"))

        val trainingSource = mainSource("bot/Training.kt")
        val executeBody = methodBody(trainingSource, "    fun executeTraining(trainingSelected: StatName?): Boolean {")
        assertTrue(executeBody.contains("executeTrainingWithWarningDismissal("))
        assertTrue(executeBody.contains("clickButton = { trainingButton.click(game.imageUtils, taps = 3) }"))

        val handleBody = methodBody(trainingSource, "    fun handleTrainingWithOutcome(forceStat: StatName? = null): TrainingActionOutcome {")
        assertTrue(handleBody.contains("finalizeTrainingExecution("))
        assertTrue(handleBody.contains("execute = { executeTraining(trainingSelected) }"))
        assertTrue(handleBody.contains("if (executionOutcome.turnAdvanced)"))
        assertTrue(handleBody.contains("executeTrainingWithWarningDismissal("))
        assertTrue(handleBody.contains("clickButton = { forcedFinaleWitButton(game.scenario).click(game.imageUtils, taps = 3) }"))
    }

    @Test
    fun `Campaign recoverMood wires picker, dialog, and Main screen checks into completeMoodRecreationStep`() {
        assertFalse(
            completeMoodRecreationStep(
                clickTraineeRow = { true },
                clickConfirmOk = { true },
                waitForLoading = {},
                traineeRowStillOpen = { true },
                dialogStillOpen = { false },
                stillOnMainScreen = { false },
            ),
            "picker remaining open after trainee-row tap must return false",
        )
        assertFalse(
            completeMoodRecreationStep(
                clickTraineeRow = { false },
                clickConfirmOk = { true },
                waitForLoading = {},
                traineeRowStillOpen = { false },
                dialogStillOpen = { true },
                stillOnMainScreen = { false },
            ),
            "confirmation dialog remaining open after OK tap must return false",
        )
        assertFalse(
            completeMoodRecreationStep(
                clickTraineeRow = { true },
                clickConfirmOk = { false },
                waitForLoading = {},
                traineeRowStillOpen = { false },
                dialogStillOpen = { false },
                stillOnMainScreen = { true },
            ),
            "remaining on Main screen after trainee-row tap must return false",
        )
        assertTrue(
            completeMoodRecreationStep(
                clickTraineeRow = { true },
                clickConfirmOk = { false },
                waitForLoading = {},
                traineeRowStillOpen = { false },
                dialogStillOpen = { false },
                stillOnMainScreen = { false },
            ),
        )
        assertFalse(
            completeFallbackTraineeRecreation(
                clickTraineeRow = { true },
                waitForLoading = {},
                traineeRowStillOpen = { false },
                clickCancel = { true },
                dialogStillOpen = { true },
                stillOnMainScreen = { false },
            ),
            "fallback trainee recreation with dialog still open must return false",
        )

        val campaignSource = mainSource("bot/Campaign.kt")
        val recoverMoodBody = methodBody(campaignSource, "    open fun recoverMood(sourceBitmap: Bitmap? = null, targetMood: Mood = Mood.GOOD): Boolean {")
        assertTrue(recoverMoodBody.contains("completeMoodRecreationStep("))
        assertTrue(recoverMoodBody.contains("traineeRowStillOpen = { LabelRecreationUmamusume.check(game.imageUtils) }"))
        assertTrue(recoverMoodBody.contains("dialogStillOpen = { DialogUtils.check(game.imageUtils) }"))
        assertTrue(recoverMoodBody.contains("stillOnMainScreen = { checkMainScreen() }"))

        val dateBody = methodBody(campaignSource, "    open fun handleRecreationDate(")
        assertTrue(dateBody.contains("completeFallbackTraineeRecreation("))
        assertTrue(dateBody.contains("dialogStillOpen = { DialogUtils.check(game.imageUtils) }"))
        assertTrue(dateBody.contains("stillOnMainScreen = { checkMainScreen() }"))
    }

    @Test
    fun `mid-career Skill List exit paths check live stop before Reset, Back, and Confirm OK`() {
        val navEvents = mutableListOf<String>()
        var stopped = true
        assertFalse(
            CareerLaunchNavigator.executeSkillListExit(
                isStopped = { stopped },
                clickReset = { navEvents += "reset"; true },
                waitAfterReset = { navEvents += "waitReset" },
                clickBack = { navEvents += "back"; true },
                waitAfterBack = { navEvents += "waitBack" },
                confirmExitDialog = { navEvents += "confirm"; SkillListExitConfirmResult.CONFIRMED },
                waitAfterConfirm = { navEvents += "waitConfirm" },
            ),
        )
        assertEquals(emptyList<String>(), navEvents, "navigator exit must not tap Reset or Back when already stopped")

        stopped = false
        val settleEvents = mutableListOf<String>()
        assertFalse(
            executeResumeSettlePress(
                step = ResumeSettleStep(ResumeSettleAction.RESET_AND_BACK, "the mid-career Skill List"),
                isStopped = { stopped },
                clickCancel = { settleEvents += "cancel"; true },
                clickReset = { settleEvents += "reset"; stopped = true; false },
                waitAfterReset = { settleEvents += "waitReset" },
                clickBack = { settleEvents += "back"; true },
                confirmDiscardExit = { settleEvents += "confirm"; true },
            ),
        )
        assertEquals(listOf("reset"), settleEvents, "resume settle must stop before Back even when Reset returned false")

        stopped = false
        val cancelEvents = mutableListOf<String>()
        assertFalse(
            cancelAndExitSkillList(
                clickReset = { cancelEvents += "reset"; stopped = true; true },
                clickBack = { cancelEvents += "back"; true },
                drainDialogs = { cancelEvents += "drain" },
                waitAfterReset = { cancelEvents += "waitReset" },
                waitAfterBack = { cancelEvents += "waitBack" },
                waitSettle = { cancelEvents += "waitSettle" },
                isStillOnSkillList = { true },
                isStopped = { stopped },
            ),
        )
        assertEquals(listOf("reset"), cancelEvents, "SkillList cancelAndExit must stop before Back when stopped after Reset")

        val navigator = mainSource("CareerLaunchNavigator.kt")
        val midCareerBody = methodBody(navigator, "    private fun handleMidCareerSkillScreen(): TransitionResult =")
        assertTrue(midCareerBody.contains("executeSkillListExit("))
        assertTrue(midCareerBody.contains("isStopped = ::isGestureAborted"))

        val postRunSkillBody = methodBody(navigator, "    private fun handlePostRunOrCareerEndSkillList(")
        assertTrue(postRunSkillBody.contains("executeSkillListExit("))
        assertTrue(postRunSkillBody.contains("isStopped = ::isGestureAborted"))
        val postRunBody = methodBody(navigator, "    private fun handlePostRunResults(): TransitionResult {")
        assertTrue(postRunBody.contains("handlePostRunOrCareerEndSkillList("))

        val game = mainSource("bot/Game.kt")
        val pressBody = methodBody(game, "    private fun pressResumeSettle(step: ResumeSettleStep): Boolean {")
        assertTrue(pressBody.contains("executeResumeSettlePress("))
        assertTrue(pressBody.contains("isStopped = ::isGestureAborted"))

        val skillList = mainSource("types/SkillList.kt")
        val cancelBody = methodBody(skillList, "    fun cancelAndExit(): Boolean {")
        assertTrue(cancelBody.contains("cancelAndExitSkillList("))
        assertTrue(cancelBody.contains("isStopped = ::isGestureAborted"))
    }

    @Test
    fun `startup settle marks career started before press can throw and gates mid-career resume evidence`() {
        var careerMarked = false
        assertThrows(InterruptedException::class.java) {
            runStartupResumeSettle(
                isMiscTask = false,
                readScreen = { ResumeScreen(midCareerSkillList = true, back = true) },
                press = {
                    assertTrue(careerMarked, "careerStartedInRun must be marked before press can throw")
                    throw InterruptedException("stop during settle")
                },
                settle = {},
                onTrainingMenu = { false },
                markCareerStarted = { careerMarked = true },
            )
        }
        assertTrue(careerMarked)

        assertTrue(isMidCareerResumeScreen(ResumeScreen(dialogTitle = "Purchase Alarm Clock", cancel = true)))
        assertTrue(isMidCareerResumeScreen(ResumeScreen(dialogTitle = "Race Details", raceList = true, cancel = true)))
        assertFalse(isMidCareerResumeScreen(ResumeScreen(dialogTitle = "Race Details", raceList = false, cancel = true)))
        assertFalse(isMidCareerResumeScreen(ResumeScreen(dialogTitle = "Options", cancel = true)))
        assertFalse(isMidCareerResumeScreen(ResumeScreen(back = true, cancel = true)))

        val game = mainSource("bot/Game.kt")
        val readBody = methodBody(game, "    private fun readResumeScreen(): ResumeScreen {")
        assertTrue(readBody.contains("ButtonSkillListFullStats.check(imageUtils, sourceBitmap = bitmap) &&"))
        assertTrue(readBody.contains("ButtonLog.check(imageUtils, sourceBitmap = bitmap)"))

        val startBody = methodBody(game, "    fun start(")
        assertTrue(startBody.contains("runStartupResumeSettle("))
        assertTrue(startBody.contains("markCareerStarted = { careerStartedInRun = true }"))
    }

    @Test
    fun `between-run navigation halts CAREER_NOT_FINISHED on mid-career Skill List without tapping Reset or Back`() {
        assertEquals(
            "CAREER_NOT_FINISHED",
            CareerLaunchNavigator.finalizeToHomeRefusalReason(LaunchScreenState.MID_CAREER_SKILL_SCREEN, followsFinishedCareer = true),
        )
        assertEquals(
            STUCK_ON_SCREEN,
            CareerLaunchNavigator.finalizeToHomeRefusalReason(LaunchScreenState.MID_CAREER_SKILL_SCREEN, followsFinishedCareer = false),
        )

        var halted = false
        var exited = false
        val expectedHalt =
            TransitionResult.Failed(
                reason = "career still in progress",
                transition = "MID_CAREER_SKILL_SCREEN -> halt",
                reasonKey = "CAREER_NOT_FINISHED",
            )
        val stepResult =
            CareerLaunchNavigator.stepMidCareerSkillScreen(
                followsFinishedCareer = true,
                newCareerLaunched = false,
                onCareerNotFinished = {
                    halted = true
                    expectedHalt
                },
                onCareerResumedInFlight = { throw AssertionError("must not resume unfinished career") },
                exitSkillList = {
                    exited = true
                    TransitionResult.Continue
                },
            )
        assertEquals(expectedHalt, stepResult)
        assertTrue(halted)
        assertFalse(exited)

        assertEquals(
            PostRunSkillListAction.CAREER_NOT_FINISHED,
            CareerLaunchNavigator.classifyPostRunSkillList(
                finalizeToHomeMode = false,
                followsFinishedCareer = true,
                hasLog = true,
            ),
        )

        val navigator = mainSource("CareerLaunchNavigator.kt")
        val handleStateBody = methodBody(navigator, "    private fun handleState(")
        assertTrue(handleStateBody.contains("finalizeToHomeRefusalReason(state, followsFinishedCareer)"))
        assertTrue(handleStateBody.contains("careerNotFinished("))

        val midCareerBody = methodBody(navigator, "    private fun handleMidCareerSkillScreen(): TransitionResult =")
        assertTrue(midCareerBody.contains("stepMidCareerSkillScreen("))
        assertTrue(midCareerBody.contains("onCareerNotFinished = { careerNotFinished("))

        val postRunSkillBody = methodBody(navigator, "    private fun handlePostRunOrCareerEndSkillList(")
        assertTrue(postRunSkillBody.contains("PostRunSkillListAction.CAREER_NOT_FINISHED ->"))
        assertTrue(postRunSkillBody.contains("return careerNotFinished("))
        val postRunBody = methodBody(navigator, "    private fun handlePostRunResults(): TransitionResult {")
        assertTrue(postRunBody.contains("handlePostRunOrCareerEndSkillList("))
    }

    @Test
    fun `shared race controls stay off on cold starts and stop or skip raised during lookup aborts component gestures`() {
        // 1. Cold start on Daily Race / Team Trials through Game.start() or single-run must not allow shared race controls.
        assertFalse(
            CareerLaunchNavigator.shouldAllowSharedRaceControls(
                careerInFlight = false,
                resumingInProgressCareer = false,
                liveGameAttached = false,
                careerResumed = false,
                careerLaunchInitiated = false,
                followsFinishedCareer = false,
                newCareerLaunched = false,
            ),
            "fresh cold-start navigator must not classify shared Daily Race / Team Trials controls as active career",
        )
        // Resumed or in-flight career allows shared race controls so paddock/lineup handoff still works.
        assertTrue(
            CareerLaunchNavigator.shouldAllowSharedRaceControls(
                careerInFlight = true,
                resumingInProgressCareer = false,
                liveGameAttached = false,
                careerResumed = false,
                careerLaunchInitiated = false,
                followsFinishedCareer = false,
                newCareerLaunched = false,
            ),
        )
        // After a finished career (before newCareerLaunched), shared race controls stay off.
        assertFalse(
            CareerLaunchNavigator.shouldAllowSharedRaceControls(
                careerInFlight = true,
                resumingInProgressCareer = false,
                liveGameAttached = false,
                careerResumed = false,
                careerLaunchInitiated = true,
                followsFinishedCareer = true,
                newCareerLaunched = false,
            ),
        )

        // 2. Stop or Skip raised during template lookup produces zero gesture in dispatchStopCheckedComponentClick.
        var stopped = false
        var tapped = false
        val abortedDuringLookup =
            dispatchStopCheckedComponentClick(
                isStopped = { stopped },
                findPoint = {
                    stopped = true
                    Point(540.0, 960.0)
                },
                performTap = {
                    tapped = true
                    true
                },
            )
        assertFalse(abortedDuringLookup)
        assertFalse(tapped, "stop or skip raised during lookup must never dispatch a gesture")

        // 3. backOutOfTrainingSelection aborts without tapping Back when stopped before or during detection.
        var backTapped = false
        var trainingStopped = false
        val backedOut =
            com.steve1316.uma_android_automation.bot.Game.backOutOfTrainingSelection(
                onTrainingSelection = {
                    trainingStopped = true
                    true
                },
                pressBack = {
                    backTapped = true
                    true
                },
                settle = {},
                onTrainingMenu = { true },
                isStopped = { trainingStopped },
            )
        assertFalse(backedOut)
        assertFalse(backTapped, "stop raised during training-selection check must suppress Back tap")

        // 4. Verify production wiring in CareerLaunchNavigator and Game.
        val navSrc = mainSource("CareerLaunchNavigator.kt")
        assertTrue(navSrc.contains("allowSharedRaceControls: Boolean = false"))
        assertTrue(navSrc.contains("allowSharedRaceControls = allowSharedRaceControlsNow()"))
        val gameSrc = mainSource("bot/Game.kt")
        assertTrue(gameSrc.contains("ButtonCancel.clickIfNotStopped(imageUtils, isStopped = ::isGestureAborted)"))
        assertTrue(gameSrc.contains("ButtonReset.clickIfNotStopped(imageUtils, isStopped = ::isGestureAborted, onTapStarted = { resetTapStarted = true })"))
        assertTrue(gameSrc.contains("ButtonBack.clickIfNotStopped(imageUtils, isStopped = ::isGestureAborted)"))
    }

    @Test
    fun `foreground generation change after capture rejects both plain click and coordinate fallback tap`() {
        val imageUtils = allocate(CustomImageUtils::class.java)
        val bitmap = allocate(Bitmap::class.java)
        var tapCount = 0
        val button =
            object : ComponentInterface {
                override val template: Template = Template("components/next")

                override fun find(imageUtils: CustomImageUtils, region: IntArray?, tries: Int, confidence: Double?): Pair<Point?, Bitmap> =
                    Pair(Point(540.0, 1720.0), bitmap)

                override fun findImageWithBitmap(imageUtils: CustomImageUtils, sourceBitmap: Bitmap, region: IntArray?, confidence: Double?): Point? =
                    Point(540.0, 1720.0)

                override fun tapDispatched(x: Double, y: Double, imageName: String?, taps: Int): Boolean {
                    tapCount++
                    return true
                }
            }

        val prevOwnUi = OwnUiForeground.resumed
        try {
            OwnUiForeground.resumed = false
            val captureGen = OwnUiForeground.generation()
            // Foreground flickers between capture and click/fallback.
            OwnUiForeground.resumed = true
            OwnUiForeground.resumed = false
            assertFalse(
                button.click(imageUtils, sourceBitmap = bitmap, expectedGeneration = captureGen),
                "plain click with expectedGeneration must abort when foreground flickered after capture",
            )
            assertEquals(0, tapCount)
            assertFalse(
                com.steve1316.uma_android_automation.bot.CoordinateTap.shouldAllowCoordinateFallback(captureGen),
                "coordinate fallback must be refused when foreground generation changed since capture",
            )
            val freshGen = OwnUiForeground.generation()
            assertTrue(
                com.steve1316.uma_android_automation.bot.CoordinateTap.shouldAllowCoordinateFallback(freshGen),
                "coordinate fallback stays allowed when foreground is unchanged",
            )
            assertTrue(button.click(imageUtils, sourceBitmap = bitmap, expectedGeneration = freshGen))
            assertEquals(1, tapCount)

            val navSrc = mainSource("CareerLaunchNavigator.kt")
            assertTrue(navSrc.contains("ButtonNext.click(iu, sourceBitmap = bitmap, expectedGeneration = captureGen)"))
            assertTrue(navSrc.contains("CoordinateTap.tapIfForegroundUnchanged("))
            assertTrue(navSrc.contains("\"nav_event_rewards_summary_advance\",\n                    captureGeneration = captureGen"))
            assertTrue(navSrc.contains("\"umamusume_details_close\",\n                        captureGeneration = captureGen"))
            assertTrue(navSrc.contains("\"tp_plus_one\",\n                captureGeneration = quantityGen"))
        } finally {
            OwnUiForeground.resumed = prevOwnUi
        }
    }

    @Test
    fun `BaseComponentInterface tap returns false without dispatching after an OwnUiForeground hold`() {
        var dispatched = 0
        val component =
            object : ComponentInterface {
                override val template: Template = Template("components/next")

                override fun tapDispatched(x: Double, y: Double, imageName: String?, taps: Int): Boolean {
                    dispatched++
                    return true
                }
            }
        val prevOwnUi = OwnUiForeground.resumed
        val prevRunning = com.steve1316.automation_library.utils.BotService.isRunning
        val prevStop = com.steve1316.uma_android_automation.StartModule.queueStopRequested
        try {
            com.steve1316.automation_library.utils.BotService.isRunning = true
            com.steve1316.uma_android_automation.StartModule.queueStopRequested = false
            OwnUiForeground.resumed = true
            val releaser =
                Thread {
                    Thread.sleep(60)
                    OwnUiForeground.resumed = false
                }
            releaser.start()
            val result = component.tap(540.0, 960.0)
            releaser.join(2000)
            assertFalse(result, "tap() must return false when OwnUiForeground.waitForGame() held for our own UI")
            assertEquals(0, dispatched, "tap() must never dispatch a gesture after an own-UI foreground hold")

            val normalResult = component.tap(540.0, 960.0)
            assertTrue(normalResult, "tap() dispatches normally when game is in front")
            assertEquals(1, dispatched)
        } finally {
            OwnUiForeground.resumed = prevOwnUi
            com.steve1316.automation_library.utils.BotService.isRunning = prevRunning
            com.steve1316.uma_android_automation.StartModule.queueStopRequested = prevStop
        }
    }

    @Test
    fun `dispatchComponentClick aborts tap when Stop or interrupt is active`() {
        val prevStop = com.steve1316.uma_android_automation.StartModule.queueStopRequested
        try {
            com.steve1316.uma_android_automation.StartModule.queueStopRequested = true
            var tapped = 0
            var afterCalled = 0
            val result =
                dispatchComponentClick(
                    point = Point(540.0, 960.0),
                    performTap = {
                        tapped++
                        true
                    },
                    afterTap = { afterCalled++ },
                    startGeneration = 1L,
                    currentGeneration = { 1L },
                    ownUiInFront = { false },
                    waitForGame = { false },
                )
            assertFalse(result, "dispatchComponentClick must abort when queueStopRequested is set")
            assertEquals(0, tapped, "stopped click must never invoke performTap")
            assertEquals(0, afterCalled)

            // Custom isStopped predicate (e.g. isGestureAborted with queueSkipRequested) also aborts before performTap.
            com.steve1316.uma_android_automation.StartModule.queueStopRequested = false
            assertFalse(
                dispatchComponentClick(
                    point = Point(540.0, 960.0),
                    performTap = {
                        tapped++
                        true
                    },
                    afterTap = { afterCalled++ },
                    startGeneration = 1L,
                    currentGeneration = { 1L },
                    ownUiInFront = { false },
                    waitForGame = { false },
                    isStopped = { true },
                ),
            )
            assertEquals(0, tapped)
        } finally {
            com.steve1316.uma_android_automation.StartModule.queueStopRequested = prevStop
        }
    }

    @Test
    fun `CoordinateTap tap and TP restore picker refuse dispatch on Stop, service stop, or launch skip`() {
        val prevStop = com.steve1316.uma_android_automation.StartModule.queueStopRequested
        val prevSkip = com.steve1316.uma_android_automation.StartModule.queueSkipRequested
        val prevRunning = com.steve1316.automation_library.utils.BotService.isRunning
        val prevOwnUi = OwnUiForeground.resumed
        try {
            OwnUiForeground.resumed = false
            com.steve1316.automation_library.utils.BotService.isRunning = true
            com.steve1316.uma_android_automation.StartModule.queueStopRequested = true
            com.steve1316.uma_android_automation.StartModule.queueSkipRequested = false
            val deadService = allocate(com.steve1316.automation_library.utils.MyAccessibilityService::class.java)

            // 1. CoordinateTap.tap refuses dispatch and returns null when queueStopRequested is set.
            val stoppedResult =
                com.steve1316.uma_android_automation.bot.CoordinateTap.tap(
                    deadService,
                    540.0,
                    960.0,
                    "tp_use_button",
                )
            assertEquals(null, stoppedResult, "CoordinateTap.tap must refuse dispatch and return null when queueStopRequested is set")

            // 2. Custom isStopped (overlay Stop with BotService.isRunning = false) also aborts before and after waitForGame.
            com.steve1316.uma_android_automation.StartModule.queueStopRequested = false
            com.steve1316.automation_library.utils.BotService.isRunning = false
            val serviceDownResult =
                com.steve1316.uma_android_automation.bot.CoordinateTap.tap(
                    deadService,
                    540.0,
                    960.0,
                    "tp_use_button",
                    isStopped = ::isHardStopped,
                )
            assertEquals(null, serviceDownResult, "CoordinateTap.tap with isHardStopped must refuse dispatch when BotService.isRunning is false")

            var dispatchCalls = 0
            var stopAfterWait = false
            assertFalse(
                com.steve1316.uma_android_automation.bot.CoordinateTap.dispatchCoordinateTap(
                    isStopped = { stopAfterWait },
                    waitForGame = {
                        stopAfterWait = true
                        true
                    },
                    dispatch = {
                        dispatchCalls++
                        true
                    },
                ),
                "dispatchCoordinateTap must re-check isStopped after waitForGame",
            )
            assertEquals(0, dispatchCalls)

            // 3. CareerLaunchNavigator.isLaunchSpendAborted honors service down, Stop, and launch-mode Skip (but not finalize-mode Skip).
            val nav = allocate(com.steve1316.uma_android_automation.CareerLaunchNavigator::class.java)
            val finalizeField =
                com.steve1316.uma_android_automation.CareerLaunchNavigator::class.java
                    .getDeclaredField("finalizeToHomeMode")
                    .apply { isAccessible = true }
            finalizeField.setBoolean(nav, false)
            assertTrue(nav.isLaunchSpendAborted(), "service down must abort TP restore spend")

            com.steve1316.automation_library.utils.BotService.isRunning = true
            assertFalse(nav.isLaunchSpendAborted())
            com.steve1316.uma_android_automation.StartModule.queueSkipRequested = true
            assertTrue(nav.isLaunchSpendAborted(), "launch-mode Skip must abort TP restore spend")
            finalizeField.setBoolean(nav, true)
            assertFalse(nav.isLaunchSpendAborted(), "finalize-mode Skip must not block post-career finalize")
            com.steve1316.uma_android_automation.StartModule.queueStopRequested = true
            assertTrue(nav.isLaunchSpendAborted(), "Stop must abort even in finalize mode")

            val navSrc = mainSource("CareerLaunchNavigator.kt")
            val picker = methodBody(navSrc, "    private fun driveTpRestorePicker(anchorX: Double, anchorY: Double, purpose: String): TpRestoreOutcome {")
            assertTrue(picker.contains("\"tp_restore_button\", isStopped = ::isLaunchSpendAborted"))
            assertTrue(picker.contains("\"tp_use_button\",\n            isStopped = ::isLaunchSpendAborted"))
            assertTrue(picker.contains("ButtonMax.click(iu, expectedGeneration = quantityGen, isStopped = ::isLaunchSpendAborted)"))
            assertTrue(picker.contains("ButtonOk.click(iu, isStopped = ::isLaunchSpendAborted)"))
            val qty = methodBody(navSrc, "    private fun handleRecoverTpQuantity(): TransitionResult {")
            assertTrue(qty.contains("ButtonMax.click(iu, isStopped = ::isLaunchSpendAborted)"))
            assertTrue(qty.contains("ButtonOk.click(iu, isStopped = ::isLaunchSpendAborted)"))
            val sparkConf = methodBody(navSrc, "    private fun handleSparkSelectionConfirmation(): TransitionResult {")
            assertTrue(sparkConf.contains("if (!confirmDispatched)"), "handleSparkSelectionConfirmation must not complete transaction when both template and coordinate confirm were aborted")
        } finally {
            OwnUiForeground.resumed = prevOwnUi
            com.steve1316.automation_library.utils.BotService.isRunning = prevRunning
            com.steve1316.uma_android_automation.StartModule.queueStopRequested = prevStop
            com.steve1316.uma_android_automation.StartModule.queueSkipRequested = prevSkip
        }
    }
}
