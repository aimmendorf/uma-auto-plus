package com.steve1316.uma_android_automation.bot.misc

import com.steve1316.uma_android_automation.bot.misc.TeamTrialsTask.Companion.ownDialog
import com.steve1316.uma_android_automation.bot.misc.TeamTrialsTask.Companion.splashTapAllowed
import com.steve1316.uma_android_automation.bot.misc.TeamTrialsTask.TeamTrialsScreenState
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.File

/** A Story Unlocked dialog over the results reads as UNKNOWN; the shared handler closes it and the next frame is handled as usual. */
class TeamTrialsStoryUnlockedTest {
    private fun repoFile(relative: String): File {
        var dir: File? = File(System.getProperty("user.dir") ?: ".").absoluteFile
        repeat(8) {
            if (File(dir, relative).isFile) return File(dir, relative)
            dir = dir?.parentFile
        }
        throw AssertionError("$relative not found from the test working directory")
    }

    private val own =
        setOf(
            TeamTrialsScreenState.ITEMS_SELECTED_POPUP,
            TeamTrialsScreenState.RESTORE_RP_PROMPT,
            TeamTrialsScreenState.DAILY_SALE_POPUP,
            TeamTrialsScreenState.HIGH_SCORE_BANNER,
            TeamTrialsScreenState.CLASS_RESULT,
        )

    @Test
    fun `an unknown frame, a dialog included, goes to the shared handler`() {
        assertFalse(ownDialog(TeamTrialsScreenState.UNKNOWN))
        for (state in TeamTrialsScreenState.entries - own) assertFalse(ownDialog(state), state.name)
    }

    @Test
    fun `the task's own popups are kept from the shared handler`() {
        for (state in own) assertTrue(ownDialog(state), state.name)
    }

    @Test
    fun `a handled popup ends the pass before any state handler, so the dialog is never tapped blindly`() {
        val src = repoFile("android/app/src/main/java/com/steve1316/uma_android_automation/bot/misc/TeamTrialsTask.kt").readText().replace("\r\n", "\n")
        val handled = src.indexOf("if (!ownDialog(currentState) && handleIncidentalPopups()) {\n            return null\n        }")
        assertTrue(handled >= 0, "the shared handler runs on every frame that is not an own popup")
        val dispatch = src.indexOf("return when (currentState) {")
        assertTrue(dispatch > handled, "the state dispatch follows the handler")
        assertTrue(src.indexOf("trackProgress(currentState.name", 0) < handled, "the frame is counted before the handler")
    }

    @Test
    fun `the dialog follows the results screen, where an unknown frame is never splash-tapped`() {
        for (unknowns in 1..6) assertFalse(splashTapAllowed(true, unknowns, TeamTrialsScreenState.POST_MATCH_RESULTS.name), "$unknowns")
    }

    @Test
    fun `post-match results never fall back to generic OK or Confirm taps`() {
        val probedOnlyOkConfirm = mutableListOf<com.steve1316.uma_android_automation.components.ComponentInterface>()
        val onlyOkConfirm =
            TeamTrialsTask.resolvePostMatchAction { btn ->
                probedOnlyOkConfirm += btn
                btn == com.steve1316.uma_android_automation.components.ButtonOk ||
                    btn == com.steve1316.uma_android_automation.components.ButtonConfirm
            }
        assertTrue(onlyOkConfirm == TeamTrialsTask.PostMatchAction.WAIT, "screen with only OK/Confirm must WAIT")
        assertFalse(com.steve1316.uma_android_automation.components.ButtonOk in probedOnlyOkConfirm, "ButtonOk must never be probed")
        assertFalse(com.steve1316.uma_android_automation.components.ButtonConfirm in probedOnlyOkConfirm, "ButtonConfirm must never be probed")

        val clickedWithNext = mutableListOf<com.steve1316.uma_android_automation.components.ComponentInterface>()
        val withNext =
            TeamTrialsTask.resolvePostMatchAction { btn ->
                val hit =
                    btn == com.steve1316.uma_android_automation.components.ButtonOk ||
                        btn == com.steve1316.uma_android_automation.components.ButtonConfirm ||
                        btn == com.steve1316.uma_android_automation.components.ButtonNext
                if (hit) clickedWithNext += btn
                hit
            }
        assertTrue(withNext == TeamTrialsTask.PostMatchAction.NEXT)
        assertTrue(clickedWithNext == listOf(com.steve1316.uma_android_automation.components.ButtonNext))

        assertTrue(TeamTrialsTask.resolvePostMatchAction { it == com.steve1316.uma_android_automation.components.ButtonCancel } == TeamTrialsTask.PostMatchAction.CANCEL)
        assertTrue(TeamTrialsTask.resolvePostMatchAction { it == com.steve1316.uma_android_automation.components.ButtonClose } == TeamTrialsTask.PostMatchAction.CLOSE)
        val nextWithImage = TeamTrialsTask.resolvePostMatchAction { it == com.steve1316.uma_android_automation.components.ButtonNextWithImage }
        assertTrue(nextWithImage == TeamTrialsTask.PostMatchAction.NEXT_WITH_IMAGE && nextWithImage.waitSeconds == 2.5)

        val src = repoFile("android/app/src/main/java/com/steve1316/uma_android_automation/bot/misc/TeamTrialsTask.kt").readText().replace("\r\n", "\n")
        val postMatch = src.substringAfter("private fun handlePostMatchResults() {").substringBefore("private fun handleHighScoreBanner(")
        assertTrue(postMatch.contains("resolvePostMatchAction {"), "handlePostMatchResults must delegate to resolvePostMatchAction")
        assertFalse(postMatch.contains("ButtonOk"), "handlePostMatchResults must not tap generic ButtonOk")
        assertFalse(postMatch.contains("ButtonConfirm"), "handlePostMatchResults must not tap generic ButtonConfirm")
    }

    @Test
    fun `Items Selected only taps Race when top dialog title is Items Selected and never blind-taps stacked or unreadable dialogs`() {
        var raceTaps = 0
        var dialogHandles = 0
        var commits = 0

        val stacked =
            TeamTrialsTask.runItemsSelectedStep(
                topDialogTitle = "Purchase Carats",
                tapRace = {
                    raceTaps++
                    true
                },
                handleOtherDialog = {
                    dialogHandles++
                    true
                },
                onCommitted = { commits++ },
            )
        assertTrue(stacked == TeamTrialsTask.ItemsSelectedAction.HANDLE_OTHER_DIALOG)
        assertTrue(raceTaps == 0 && commits == 0 && dialogHandles == 1, "stacked dialog over Items Selected must delegate to popup handler without tapping Race!")

        val unreadable =
            TeamTrialsTask.runItemsSelectedStep(
                topDialogTitle = null,
                tapRace = {
                    raceTaps++
                    true
                },
                handleOtherDialog = {
                    dialogHandles++
                    true
                },
                onCommitted = { commits++ },
            )
        assertTrue(unreadable == TeamTrialsTask.ItemsSelectedAction.WAIT)
        assertTrue(raceTaps == 0 && commits == 0 && dialogHandles == 1, "unreadable top dialog must wait without blind coordinate tap or match commit")

        val verified =
            TeamTrialsTask.runItemsSelectedStep(
                topDialogTitle = "Items Selected",
                tapRace = {
                    raceTaps++
                    true
                },
                handleOtherDialog = {
                    dialogHandles++
                    true
                },
                onCommitted = { commits++ },
            )
        assertTrue(verified == TeamTrialsTask.ItemsSelectedAction.TAP_RACE)
        assertTrue(raceTaps == 1 && commits == 1, "verified Items Selected popup taps Race! and commits the match")
    }
}
