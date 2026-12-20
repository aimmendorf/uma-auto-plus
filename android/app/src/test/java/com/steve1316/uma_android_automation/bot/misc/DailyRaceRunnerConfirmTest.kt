package com.steve1316.uma_android_automation.bot.misc

import com.steve1316.uma_android_automation.bot.misc.DailyRaceTask.Companion.runnerConfirmAllowed
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.File

class DailyRaceRunnerConfirmTest {
    private fun dailyRaceTaskSource(): String {
        var dir: File? = File(System.getProperty("user.dir") ?: ".").absoluteFile
        repeat(8) {
            val file = File(dir, "android/app/src/main/java/com/steve1316/uma_android_automation/bot/misc/DailyRaceTask.kt")
            if (file.isFile) return file.readText().replace("\r\n", "\n")
            dir = dir?.parentFile
        }
        throw AssertionError("DailyRaceTask.kt not found from test working directory")
    }

    @Test
    fun `Runner Selection is confirmed after this task's own verified Race with tickets held`() {
        assertTrue(runnerConfirmAllowed(multiRaceVerified = true, sessionOver = false, ticketsHeld = 6))
        assertTrue(runnerConfirmAllowed(multiRaceVerified = true, sessionOver = false, ticketsHeld = 1))
    }

    @Test
    fun `a Race the shared dialog handler tapped, or a run started on this screen, is never confirmed`() {
        assertFalse(runnerConfirmAllowed(multiRaceVerified = false, sessionOver = false, ticketsHeld = 6))
        assertFalse(runnerConfirmAllowed(multiRaceVerified = true, sessionOver = false, ticketsHeld = null))
        assertFalse(runnerConfirmAllowed(multiRaceVerified = true, sessionOver = false, ticketsHeld = 0))
    }

    @Test
    fun `after the multi-race or a finish the screen is left, not confirmed`() {
        assertFalse(runnerConfirmAllowed(multiRaceVerified = true, sessionOver = true, ticketsHeld = 6))
    }

    @Test
    fun `a modal dialog banner over Runner Selection blocks Confirm on the same frame`() {
        assertFalse(runnerConfirmAllowed(multiRaceVerified = true, sessionOver = false, ticketsHeld = 6, dialogBannerVisible = true))
        assertTrue(runnerConfirmAllowed(multiRaceVerified = true, sessionOver = false, ticketsHeld = 6, dialogBannerVisible = false))

        var clicks = 0
        var clickedFrame: String? = null
        val bannerOutcome =
            DailyRaceTask.confirmRunnerSelectionOnFreshFrame(
                multiRaceVerified = true,
                sessionOver = false,
                ticketsHeld = 6,
                captureFresh = { "fresh-banner" },
                hasRunnerSelectionHeader = { true },
                hasDialogBanner = { it == "fresh-banner" },
                clickConfirmOnFrame = {
                    clicks++
                    clickedFrame = it
                    true
                },
            )
        assertTrue(bannerOutcome == DailyRaceTask.RunnerConfirmOutcome.DIALOG_COVERED)
        assertTrue(clicks == 0, "a modal banner on the fresh frame must block Confirm")

        val changedOutcome =
            DailyRaceTask.confirmRunnerSelectionOnFreshFrame(
                multiRaceVerified = true,
                sessionOver = false,
                ticketsHeld = 6,
                captureFresh = { "fresh-other-screen" },
                hasRunnerSelectionHeader = { false },
                hasDialogBanner = { false },
                clickConfirmOnFrame = {
                    clicks++
                    true
                },
            )
        assertTrue(changedOutcome == DailyRaceTask.RunnerConfirmOutcome.SCREEN_CHANGED)
        assertTrue(clicks == 0, "a changed screen on the fresh frame must block Confirm")

        val okOutcome =
            DailyRaceTask.confirmRunnerSelectionOnFreshFrame(
                multiRaceVerified = true,
                sessionOver = false,
                ticketsHeld = 6,
                captureFresh = { "fresh-runner-selection" },
                hasRunnerSelectionHeader = { it == "fresh-runner-selection" },
                hasDialogBanner = { false },
                clickConfirmOnFrame = {
                    clicks++
                    clickedFrame = it
                    true
                },
            )
        assertTrue(okOutcome == DailyRaceTask.RunnerConfirmOutcome.CONFIRMED)
        assertTrue(clicks == 1 && clickedFrame == "fresh-runner-selection", "Confirm must click on the same verified fresh frame")

        val src = dailyRaceTaskSource()
        val handler = src.substringAfter("private fun handleRunnerSelection(").substringBefore("private fun handleMultiRacePopup(")
        assertFalse(src.contains("handleRunnerSelection(sourceBitmap)"), "handleRunnerSelection must capture a fresh post-popup frame instead of reusing pre-popup sourceBitmap")
        assertTrue(handler.contains("confirmRunnerSelectionOnFreshFrame("))
        assertTrue(handler.contains("game.imageUtils.getSourceBitmap()"))
        assertTrue(handler.contains("DialogUtils.check(game.imageUtils, sourceBitmap = it)") || handler.contains("DialogUtils.check(game.imageUtils, sourceBitmap = frame)"))
        assertTrue(
            handler.contains("ButtonConfirm.click(game.imageUtils, sourceBitmap = it, region = Region.bottomHalf)") ||
                handler.contains("ButtonConfirm.click(game.imageUtils, sourceBitmap = frame, region = Region.bottomHalf)"),
        )
    }

    @Test
    fun `handleRunnerSelectionWith enforces fresh-frame banner, header, and Multi-Race guards behaviourally`() {
        fun allocateTask(
            ticketsHeld: Int? = 6,
            multiRaceVerified: Boolean = true,
            committed: Boolean = false,
            finishReason: String? = null,
        ): DailyRaceTask {
            val unsafeClass = Class.forName("sun.misc.Unsafe")
            val theUnsafe = unsafeClass.getDeclaredField("theUnsafe").apply { isAccessible = true }.get(null)
            val task = unsafeClass.getMethod("allocateInstance", Class::class.java).invoke(theUnsafe, DailyRaceTask::class.java) as DailyRaceTask
            MiscTask::class.java.getDeclaredField("TAG").apply { isAccessible = true }.set(task, "[TEST]DailyRaceTask")
            DailyRaceTask::class.java.getDeclaredField("ticketsHeld").apply { isAccessible = true }.set(task, ticketsHeld)
            DailyRaceTask::class.java.getDeclaredField("multiRaceVerified").apply { isAccessible = true }.setBoolean(task, multiRaceVerified)
            DailyRaceTask::class.java.getDeclaredField("raceSequenceCommitted").apply { isAccessible = true }.setBoolean(task, committed)
            DailyRaceTask::class.java.getDeclaredField("finishReason").apply { isAccessible = true }.set(task, finishReason)
            return task
        }

        class FakeSeam(
            val freshToken: String = "fresh-frame",
            val headerVisible: Boolean = true,
            val bannerVisible: Boolean = false,
            val confirmResult: Boolean = true,
            val backResult: Boolean = true,
        ) : DailyRaceTask.DailyRaceCommitSeam<String> {
            var confirmCalls = 0
            var confirmFrame: String? = null
            var backCalls = 0
            var homeCalls = 0
            val waits = mutableListOf<Double>()

            override fun captureFreshFrame(): String = freshToken

            override fun hasRunnerSelectionHeader(frame: String): Boolean = headerVisible && frame == freshToken

            override fun hasDialogBanner(frame: String): Boolean = bannerVisible && frame == freshToken

            override fun clickRunnerConfirm(frame: String): Boolean {
                confirmCalls++
                confirmFrame = frame
                return confirmResult
            }

            override fun clickBack(): Boolean {
                backCalls++
                return backResult
            }

            override fun goHome() {
                homeCalls++
            }

            override fun readStackedDialogTitle(frame: String): String? = null

            override fun hasMultiRaceLabel(frame: String): Boolean = false

            override fun handleStackedDialogs(): Boolean = false

            override fun clickPopupCancel(): Boolean = false

            override fun dispatchMultiRaceConfirm(frame: String): Boolean = false

            override fun waitSeconds(seconds: Double) {
                waits += seconds
            }
        }

        // 1. Modal dialog banner over Runner Selection must wait without tapping Confirm.
        val bannerSeam = FakeSeam(bannerVisible = true)
        allocateTask().handleRunnerSelectionWith(bannerSeam)
        assertTrue(bannerSeam.confirmCalls == 0, "modal dialog banner on fresh frame must block Confirm")
        assertTrue(bannerSeam.waits == listOf(1.5))

        // 2. Screen changed (header vanished on fresh frame) must wait without tapping Confirm.
        val changedSeam = FakeSeam(headerVisible = false)
        allocateTask().handleRunnerSelectionWith(changedSeam)
        assertTrue(changedSeam.confirmCalls == 0, "vanished Runner Selection header must block Confirm")
        assertTrue(changedSeam.waits == listOf(1.5))

        // 3. Unverified Multi-Race refuses Confirm, records failure reason, and navigates Home.
        val unverifiedTask = allocateTask(multiRaceVerified = false)
        val unverifiedSeam = FakeSeam()
        unverifiedTask.handleRunnerSelectionWith(unverifiedSeam)
        assertTrue(unverifiedSeam.confirmCalls == 0)
        assertTrue(unverifiedSeam.homeCalls == 1)
        val reason = DailyRaceTask::class.java.getDeclaredField("finishReason").apply { isAccessible = true }.get(unverifiedTask) as? String
        assertTrue(reason != null && reason.contains("verified Multi-Race"))

        // 4. Clean verified Runner Selection confirms on the exact fresh frame.
        val cleanSeam = FakeSeam(freshToken = "verified-frame")
        allocateTask().handleRunnerSelectionWith(cleanSeam)
        assertTrue(cleanSeam.confirmCalls == 1 && cleanSeam.confirmFrame == "verified-frame")
        assertTrue(cleanSeam.waits == listOf(2.5))

        // 5. After multi-race commit, Runner Selection presses Back instead of confirming again.
        val committedSeam = FakeSeam()
        allocateTask(committed = true).handleRunnerSelectionWith(committedSeam)
        assertTrue(committedSeam.confirmCalls == 0 && committedSeam.backCalls == 1 && committedSeam.waits == listOf(2.0))
    }
}
