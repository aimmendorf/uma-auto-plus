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
        val src = dailyRaceTaskSource()
        val handler = src.substringAfter("private fun handleRunnerSelection(").substringBefore("private fun handleMultiRacePopup(")
        assertTrue(handler.contains("DialogUtils.check(game.imageUtils, sourceBitmap = sourceBitmap)"), "handleRunnerSelection must reject frames covered by a dialog banner")
        assertTrue(handler.contains("ButtonConfirm.click(game.imageUtils, sourceBitmap = sourceBitmap, region = Region.bottomHalf)"), "handleRunnerSelection must confirm on the same checked bitmap")
    }
}
