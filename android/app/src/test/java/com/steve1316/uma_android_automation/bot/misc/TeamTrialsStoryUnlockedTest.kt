package com.steve1316.uma_android_automation.bot.misc

import com.steve1316.uma_android_automation.bot.misc.TeamTrialsTask.Companion.ownDialog
import com.steve1316.uma_android_automation.bot.misc.TeamTrialsTask.Companion.splashTapAllowed
import com.steve1316.uma_android_automation.bot.misc.TeamTrialsTask.TeamTrialsScreenState
import org.junit.jupiter.api.Assertions.assertEquals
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
        assertTrue(postMatch.contains("resolvePostMatchAction("), "handlePostMatchResults must delegate to resolvePostMatchAction")
        assertFalse(postMatch.contains("ButtonOk"), "handlePostMatchResults must not tap generic ButtonOk")
        assertFalse(postMatch.contains("ButtonConfirm"), "handlePostMatchResults must not tap generic ButtonConfirm")
    }

    @Test
    fun `visible Cancel or Close whose click fails waits instead of advancing to Next`() {
        for (dismissBtn in listOf(
            com.steve1316.uma_android_automation.components.ButtonCancel,
            com.steve1316.uma_android_automation.components.ButtonClose,
        )) {
            val clicked = mutableListOf<com.steve1316.uma_android_automation.components.ComponentInterface>()
            val action =
                TeamTrialsTask.resolvePostMatchAction(
                    isVisible = { it == dismissBtn || it == com.steve1316.uma_android_automation.components.ButtonNext },
                    tryClick = { btn ->
                        clicked += btn
                        btn == com.steve1316.uma_android_automation.components.ButtonNext
                    },
                )
            assertTrue(action == TeamTrialsTask.PostMatchAction.WAIT, "failed click on visible ${dismissBtn::class.simpleName} must WAIT, not advance")
            assertTrue(clicked == listOf(dismissBtn), "must not probe Next or NextWithImage after visible ${dismissBtn::class.simpleName} click failed: $clicked")
        }
    }

    private fun allocateTask(): TeamTrialsTask {
        val unsafeClass = Class.forName("sun.misc.Unsafe")
        val theUnsafe = unsafeClass.getDeclaredField("theUnsafe").apply { isAccessible = true }.get(null)
        val task = unsafeClass.getMethod("allocateInstance", Class::class.java).invoke(theUnsafe, TeamTrialsTask::class.java) as TeamTrialsTask
        MiscTask::class.java.getDeclaredField("TAG").apply { isAccessible = true }.set(task, "[TEST]TeamTrialsTask")
        return task
    }

    private fun intField(task: TeamTrialsTask, name: String): Int =
        TeamTrialsTask::class.java.getDeclaredField(name).apply { isAccessible = true }.getInt(task)

    private fun boolField(task: TeamTrialsTask, name: String): Boolean =
        TeamTrialsTask::class.java.getDeclaredField(name).apply { isAccessible = true }.getBoolean(task)

    @Test
    fun `Items Selected only taps Race when top dialog title is Items Selected and never blind-taps stacked or unreadable dialogs`() {
        fun runScenario(title: String?, tapResult: Boolean = true): Triple<TeamTrialsTask, Map<String, Any?>, Any> {
            val task = allocateTask()
            val freshToken = Any()
            var readFrame: Any? = null
            var tappedFrame: Any? = null
            var raceTaps = 0
            var otherDialogCalls = 0
            val waits = mutableListOf<Double>()
            val device =
                object : TeamTrialsTask.TeamTrialsItemsDevice {
                    override fun captureFreshFrame(): Any = freshToken

                    override fun readTopDialogTitle(frame: Any?): String? {
                        readFrame = frame
                        return title
                    }

                    override fun tapRace(frame: Any?): Boolean {
                        tappedFrame = frame
                        raceTaps++
                        return tapResult
                    }

                    override fun handleOtherDialog(): Boolean {
                        otherDialogCalls++
                        return true
                    }

                    override fun waitSeconds(seconds: Double) {
                        waits += seconds
                    }
                }
            task.handleItemsSelected(device)
            return Triple(
                task,
                mapOf(
                    "readFrame" to readFrame,
                    "tappedFrame" to tappedFrame,
                    "raceTaps" to raceTaps,
                    "otherDialogCalls" to otherDialogCalls,
                    "waits" to waits,
                ),
                freshToken,
            )
        }

        // Race Details or any stacked dialog over Items Selected must delegate to popup handler without tapping Race!.
        for (otherTitle in listOf("Race Details", "Purchase Carats")) {
            val (task, log, freshToken) = runScenario(otherTitle)
            assertTrue(log["readFrame"] === freshToken, "$otherTitle: must read title from fresh frame")
            assertTrue(log["raceTaps"] == 0, "$otherTitle: must not tap Race!")
            assertTrue(log["otherDialogCalls"] == 1, "$otherTitle: must route to popup handler")
            assertTrue((log["waits"] as List<*>).isEmpty(), "$otherTitle: must not sleep after popup delegation")
            assertTrue(intField(task, "matchesCompleted") == 0 && !boolField(task, "matchInProgress"), "$otherTitle: must not commit match")
        }

        // Unreadable top dialog (null) must wait without tapping Race! or committing the match.
        val (unreadableTask, unreadableLog, unreadableToken) = runScenario(null)
        assertTrue(unreadableLog["readFrame"] === unreadableToken)
        assertTrue(unreadableLog["raceTaps"] == 0, "null title must not blind-tap Race!")
        assertTrue(unreadableLog["otherDialogCalls"] == 0, "null title must wait rather than invoking popup handler")
        assertTrue(unreadableLog["waits"] == listOf(1.5), "null title must wait 1.5s")
        assertTrue(intField(unreadableTask, "matchesCompleted") == 0 && !boolField(unreadableTask, "matchInProgress"))

        // Verified Items Selected popup taps Race! on the same fresh frame and commits the match.
        val (verifiedTask, verifiedLog, verifiedToken) = runScenario("Items Selected")
        assertTrue(verifiedLog["readFrame"] === verifiedToken)
        assertTrue(verifiedLog["tappedFrame"] === verifiedToken, "Race! tap must use the same verified fresh frame")
        assertTrue(verifiedLog["raceTaps"] == 1)
        assertTrue(verifiedLog["otherDialogCalls"] == 0)
        assertTrue(verifiedLog["waits"] == listOf(3.0))
        assertTrue(intField(verifiedTask, "matchesCompleted") == 1 && boolField(verifiedTask, "matchInProgress"))

        // Default production device reads DialogUtils.getTitle on the fresh frame.
        val src = repoFile("android/app/src/main/java/com/steve1316/uma_android_automation/bot/misc/TeamTrialsTask.kt").readText().replace("\r\n", "\n")
        val defaultDevice = src.substringAfter("private fun defaultItemsDevice(): TeamTrialsItemsDevice =").substringBefore("/** No item is picked.")
        assertTrue(
            defaultDevice.contains("DialogUtils.getTitle(game.imageUtils, frame as Bitmap, logOnMiss = false)") ||
                defaultDevice.contains("DialogUtils.getTitle(game.imageUtils, freshBitmap as Bitmap, logOnMiss = false)"),
            "defaultItemsDevice must read top dialog title via DialogUtils.getTitle on the fresh frame",
        )
    }

    @Test
    fun `rejected Items Selected Race! tap does not commit match and default device guards template fallback with foreground generation`() {
        val unsafeClass = Class.forName("sun.misc.Unsafe")
        val theUnsafe = unsafeClass.getDeclaredField("theUnsafe").apply { isAccessible = true }.get(null)
        val task = unsafeClass.getMethod("allocateInstance", Class::class.java).invoke(theUnsafe, TeamTrialsTask::class.java) as TeamTrialsTask
        MiscTask::class.java.getDeclaredField("TAG").apply { isAccessible = true }.set(task, "[TEST]TeamTrialsTask")

        val waits = mutableListOf<Double>()
        var raceTaps = 0
        val device =
            object : TeamTrialsTask.TeamTrialsItemsDevice {
                override fun captureFreshFrame(): Any = "items-frame"

                override fun readTopDialogTitle(frame: Any?): String = "Items Selected"

                override fun tapRace(frame: Any?): Boolean {
                    raceTaps++
                    return false
                }

                override fun handleOtherDialog(): Boolean = false

                override fun waitSeconds(seconds: Double) {
                    waits += seconds
                }
            }

        task.handleItemsSelected(device)
        val matches = TeamTrialsTask::class.java.getDeclaredField("matchesCompleted").apply { isAccessible = true }.getInt(task)
        val inProgress = TeamTrialsTask::class.java.getDeclaredField("matchInProgress").apply { isAccessible = true }.getBoolean(task)
        assertTrue(raceTaps == 1)
        assertTrue(matches == 0 && !inProgress, "rejected Race! tap must not count a Team Trials match or spend RP bookkeeping")
        assertTrue(waits == listOf(1.5), "rejected Race! tap should wait 1.5s to retry instead of 3.0s post-commit wait, got $waits")

        val src = repoFile("android/app/src/main/java/com/steve1316/uma_android_automation/bot/misc/TeamTrialsTask.kt").readText().replace("\r\n", "\n")
        val defaultDevice = src.substringAfter("private fun defaultItemsDevice(): TeamTrialsItemsDevice =").substringBefore("/** No item is picked.")
        assertTrue(defaultDevice.contains("OwnUiForeground.generation()"), "defaultItemsDevice must capture foreground generation with the fresh frame")
        assertTrue(defaultDevice.contains("CoordinateTap.tapTemplateOrCoordinateFallback("), "tapRace must dispatch through tapTemplateOrCoordinateFallback")
        assertTrue(defaultDevice.contains("expectedGeneration = captureGen"), "template Race! click must pass captured foreground generation")
        assertTrue(defaultDevice.contains("CoordinateTap.tapIfForegroundUnchanged("), "coordinate fallback must use tapIfForegroundUnchanged")
        assertTrue(defaultDevice.contains("isStopped = ::isGestureAborted"), "Team Trials Race! spend tap must honor Stop/Skip via isGestureAborted")
        assertFalse(defaultDevice.contains("CoordinateTap.tap("), "defaultItemsDevice must not call unguarded CoordinateTap.tap")
    }

    @Test
    fun `Team Trials Items Selected refuses stacked dialog banners so a dimmer covering modal never triggers Race!`() {
        // Dimmer covering modal stacked over Items Selected -> refused to null (WAIT, 0 taps).
        assertEquals(
            null,
            TeamTrialsTask.teamTrialsItemsDialogTitle(
                com.steve1316.uma_android_automation.components.DialogItemsSelected.title,
                stackedBanners = true,
            ),
        )
        // Brighter covering modal identified as Story Unlocked -> passed through for HANDLE_OTHER_DIALOG.
        assertEquals(
            "Story Unlocked",
            TeamTrialsTask.teamTrialsItemsDialogTitle("Story Unlocked", stackedBanners = true),
        )
        // Clean single Items Selected dialog -> allowed.
        assertEquals(
            com.steve1316.uma_android_automation.components.DialogItemsSelected.title,
            TeamTrialsTask.teamTrialsItemsDialogTitle(
                com.steve1316.uma_android_automation.components.DialogItemsSelected.title,
                stackedBanners = false,
            ),
        )

        var raceTaps = 0
        var handledOther = 0
        var committed = 0
        val stackedAction =
            TeamTrialsTask.runItemsSelectedStep(
                topDialogTitle =
                    TeamTrialsTask.teamTrialsItemsDialogTitle(
                        com.steve1316.uma_android_automation.components.DialogItemsSelected.title,
                        stackedBanners = true,
                    ),
                tapRace = {
                    raceTaps++
                    true
                },
                handleOtherDialog = {
                    handledOther++
                    true
                },
                onCommitted = { committed++ },
            )
        assertEquals(TeamTrialsTask.ItemsSelectedAction.WAIT, stackedAction)
        assertEquals(0, raceTaps)
        assertEquals(0, handledOther)
        assertEquals(0, committed)

        val src = repoFile("android/app/src/main/java/com/steve1316/uma_android_automation/bot/misc/TeamTrialsTask.kt").readText().replace("\r\n", "\n")
        val defaultDevice = src.substringAfter("private fun defaultItemsDevice(): TeamTrialsItemsDevice =").substringBefore("/** No item is picked.")
        assertTrue(
            defaultDevice.contains("DialogUtils.hasStackedDialogBanners(") && defaultDevice.contains("teamTrialsItemsDialogTitle("),
            "defaultItemsDevice.readTopDialogTitle must check DialogUtils.hasStackedDialogBanners via teamTrialsItemsDialogTitle",
        )
    }
}
