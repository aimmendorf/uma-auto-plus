package com.steve1316.uma_android_automation.bot.misc

import com.steve1316.automation_library.utils.TextUtils
import com.steve1316.uma_android_automation.bot.misc.DailyRaceTask.Companion.RESULTS_WAIT_FRAMES
import com.steve1316.uma_android_automation.bot.misc.DailyRaceTask.Companion.difficultyListStep
import com.steve1316.uma_android_automation.bot.misc.DailyRaceTask.Companion.multiRaceFailure
import com.steve1316.uma_android_automation.bot.misc.DailyRaceTask.Companion.sharedHandlerAllowed
import com.steve1316.uma_android_automation.bot.misc.DailyRaceTask.DifficultyListStep
import com.steve1316.uma_android_automation.components.DialogObjects
import com.steve1316.uma_android_automation.components.DialogRaceDetails
import com.steve1316.uma_android_automation.components.DialogUtils
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.File

class DailyRaceSessionTest {
    @Test
    fun `a difficulty list is raced only after this task tapped the configured race`() {
        assertEquals(DifficultyListStep.TAP, difficultyListStep(racePicked = true, startedOver = false))
        assertEquals(DifficultyListStep.TAP, difficultyListStep(racePicked = true, startedOver = true))
    }

    @Test
    fun `another race's difficulty list starts over from Home once, then stops`() {
        assertEquals(DifficultyListStep.START_OVER, difficultyListStep(racePicked = false, startedOver = false))
        assertEquals(DifficultyListStep.STOP, difficultyListStep(racePicked = false, startedOver = true))
    }

    @Test
    fun `a committed multi-race with no results seen and no counter read back is not reported done`() {
        assertNotNull(multiRaceFailure(committed = true, resultsSeen = false, ticketsLeft = null))
        assertNotNull(multiRaceFailure(committed = true, resultsSeen = false, ticketsLeft = 3))
    }

    @Test
    fun `the counter read back at 0 after the commit proves the races ran without a results frame`() {
        assertNull(multiRaceFailure(committed = true, resultsSeen = false, ticketsLeft = 0))
    }

    @Test
    fun `tickets still held after the results contradict a done multi-race`() {
        assertNotNull(multiRaceFailure(committed = true, resultsSeen = true, ticketsLeft = 2))
    }

    @Test
    fun `results seen and no tickets left, or no read back, is done`() {
        assertNull(multiRaceFailure(committed = true, resultsSeen = true, ticketsLeft = 0))
        assertNull(multiRaceFailure(committed = true, resultsSeen = true, ticketsLeft = null))
        assertNull(multiRaceFailure(committed = false, resultsSeen = false, ticketsLeft = null))
    }

    private fun repoFile(relative: String): File {
        var dir: File? = File(System.getProperty("user.dir") ?: ".")
        repeat(8) {
            val candidate = File(dir, relative)
            if (candidate.isFile) return candidate
            dir = dir?.parentFile
        }
        throw IllegalStateException("could not locate $relative from ${System.getProperty("user.dir")}")
    }

    @Test
    fun `Multi-Race counts as verified only once this task's Race tap went through`() {
        val lines = repoFile("android/app/src/main/java/com/steve1316/uma_android_automation/bot/misc/DailyRaceTask.kt").readLines()
        val writes = lines.withIndex().filter { it.value.trim() == "multiRaceVerified = true" }
        assertEquals(1, writes.size, "one writer of multiRaceVerified")
        assertTrue(lines[writes.single().index - 1].trim().startsWith("if (ButtonRaceConfirm.click("), "the flag is set inside the successful Race! click")
    }

    @Test
    fun `Target Race text says a race out of rotation ends the run as an error`() {
        val settings = repoFile("src/pages/Settings/index.tsx").readText()
        val description = Regex("label=\"Target Race\"\\s+description=\"([^\"]*)\"").find(settings)?.groupValues?.get(1)
        assertNotNull(description)
        assertTrue(!description!!.contains("stops cleanly"), description)
        assertTrue(description.contains("reports the run as an error"), description)
    }

    @Test
    fun `before the commit and after results the shared dialog handler looks as before`() {
        assertTrue(sharedHandlerAllowed(committed = false, resultsSeen = false, framesAwaitingResults = 0))
        assertTrue(sharedHandlerAllowed(committed = true, resultsSeen = true, framesAwaitingResults = 3))
    }

    @Test
    fun `MuMu 0's run, three frames outside the task's dialogs then the animating results, never reaches the shared handler in the window`() {
        // 19:12:28, :30, :33 read UNKNOWN; the shared handler then closed the results it read as Race Details.
        val allowed = (1..RESULTS_WAIT_FRAMES).map { sharedHandlerAllowed(committed = true, resultsSeen = false, framesAwaitingResults = it) }
        assertEquals(List(RESULTS_WAIT_FRAMES) { false }, allowed)
        assertTrue(RESULTS_WAIT_FRAMES >= 3, "both instances needed three frames before the results matched")
        assertTrue(sharedHandlerAllowed(committed = true, resultsSeen = false, framesAwaitingResults = RESULTS_WAIT_FRAMES + 1), "a real popup still gets handled after the window")
    }

    @Test
    fun `the Race Results title the shared handler read live is no longer Race Details`() {
        val titles = DialogObjects.items.map { it.title }
        assertEquals(DialogRaceDetails.title, TextUtils.matchStringInList("Race Results", titles), "the plain fuzzy match picks Race Details")
        assertNull(DialogUtils.matchDialogTitle("Race Results"))
        for (read in listOf("Race Details", "Race Detail", "Race Detais", "RaceDetails", "Race Details.", "Race Detalls")) {
            assertEquals(DialogRaceDetails.title, DialogUtils.matchDialogTitle(read), read)
        }
    }

    @Test
    fun `only frames outside the task's own dialogs wait, only after the commit, and no new Race tap exists`() {
        val task = repoFile("android/app/src/main/java/com/steve1316/uma_android_automation/bot/misc/DailyRaceTask.kt").readText().replace("\r\n", "\n")
        val process = task.substring(task.indexOf("internal fun <F> processWith("), task.indexOf("return seam.handleState("))
        assertTrue(process.contains("if (!ownDialog) {"))
        assertTrue(process.contains("if (raceSequenceCommitted && !resultsSeen && ++framesAwaitingResults =="))
        assertTrue(process.contains("if (sharedHandlerAllowed(raceSequenceCommitted, resultsSeen, framesAwaitingResults) && seam.handleIncidentalPopups()) return null"))
        assertEquals(1, Regex("this@DailyRaceTask\\.handleIncidentalPopups\\(\\)").findAll(task).count())
        assertEquals(1, Regex("raceSequenceCommitted = true").findAll(task).count(), "one commit, at the popup's Race! tap")
        assertEquals(1, Regex("\"multi_race_popup_race_confirm\"").findAll(task).count())
    }

    @Test
    fun `the wait window stays below the consecutive-UNKNOWN safety rail`() {
        assertTrue(RESULTS_WAIT_FRAMES < MiscTask.MAX_CONSECUTIVE_UNKNOWNS, "the rail would end the task before the shared handler may look")
    }

    @Test
    fun `all-UNKNOWN frames after the commit reach the shared handler before the safety rail fires`() {
        // Replays process() per frame in its own order: checkSafetyRails, capture, trackProgress, then the window gate.
        var consecutiveUnknowns = 0 // the commit happened on an own-dialog frame, which resets the count
        var framesAwaitingResults = 0
        var reachedAt: Int? = null
        for (frame in 1..MiscTask.MAX_CONSECUTIVE_UNKNOWNS + 2) {
            if (consecutiveUnknowns > MiscTask.MAX_CONSECUTIVE_UNKNOWNS) break
            consecutiveUnknowns++
            framesAwaitingResults++
            if (sharedHandlerAllowed(committed = true, resultsSeen = false, framesAwaitingResults = framesAwaitingResults)) {
                reachedAt = frame
                break
            }
        }
        assertEquals(RESULTS_WAIT_FRAMES + 1, reachedAt, "the shared handler must get a frame before the rail ends the task")
        assertTrue(RESULTS_WAIT_FRAMES >= 3, "both instances needed three frames before Race Results matched")
    }

    @Test
    fun `process keeps the order the replay assumes, and the rail counts as the replay does`() {
        val misc = repoFile("android/app/src/main/java/com/steve1316/uma_android_automation/bot/misc/MiscTask.kt").readText().replace("\r\n", "\n")
        assertTrue(misc.contains("if (consecutiveUnknowns > MAX_CONSECUTIVE_UNKNOWNS) {"))
        val track = misc.substring(misc.indexOf("protected fun trackProgress("))
        assertTrue(track.indexOf("consecutiveUnknowns += 1") in 0 until track.indexOf("consecutiveUnknowns = 0"))
        val task = repoFile("android/app/src/main/java/com/steve1316/uma_android_automation/bot/misc/DailyRaceTask.kt").readText().replace("\r\n", "\n")
        val process = task.substring(task.indexOf("internal fun <F> processWith("), task.indexOf("return seam.handleState("))
        val rails = process.indexOf("checkSafetyRails(allowFrozenRecovery = seam.allowFrozenRecovery)?.let { return it }")
        val tracked = process.indexOf("trackProgress(currentState.name, currentState == DailyRaceScreenState.UNKNOWN)")
        val counted = process.indexOf("++framesAwaitingResults")
        val gated = process.indexOf("sharedHandlerAllowed(raceSequenceCommitted, resultsSeen, framesAwaitingResults)")
        assertTrue(rails in 0 until tracked && tracked < counted && counted < gated, "rails, then tracking, then the window count, then the gate")
    }

    @Test
    fun `Multi-Race popup refuses Race! when a stacked dialog shows, the popup vanished, or the multi-race was already committed`() {
        assertEquals(
            DailyRaceTask.MultiRacePopupAction.HANDLE_STACKED_DIALOG,
            DailyRaceTask.multiRacePopupAction(
                finishReason = null,
                ticketsHeld = 3,
                multiRaceVerified = true,
                raceSequenceCommitted = false,
                stackedDialogDetected = true,
                popupStillVisible = true,
            ),
            "a stacked modal dialog over Multi-Race must be routed to DialogHandler instead of coordinate-tapping Race!",
        )
        assertEquals(
            DailyRaceTask.MultiRacePopupAction.WAIT,
            DailyRaceTask.multiRacePopupAction(
                finishReason = null,
                ticketsHeld = 3,
                multiRaceVerified = true,
                raceSequenceCommitted = true,
                stackedDialogDetected = false,
                popupStillVisible = true,
            ),
            "an already committed multi-race must wait instead of repeating the blind coordinate Race! tap",
        )
        assertEquals(
            DailyRaceTask.MultiRacePopupAction.WAIT,
            DailyRaceTask.multiRacePopupAction(
                finishReason = null,
                ticketsHeld = 3,
                multiRaceVerified = true,
                raceSequenceCommitted = false,
                stackedDialogDetected = false,
                popupStillVisible = false,
            ),
            "a vanished Multi-Race popup on the fresh frame must wait instead of tapping empty coordinates",
        )
        assertEquals(
            DailyRaceTask.MultiRacePopupAction.CANCEL,
            DailyRaceTask.multiRacePopupAction(
                finishReason = null,
                ticketsHeld = 3,
                multiRaceVerified = false,
                raceSequenceCommitted = false,
                stackedDialogDetected = false,
                popupStillVisible = true,
            ),
        )
        assertEquals(
            DailyRaceTask.MultiRacePopupAction.TAP_RACE,
            DailyRaceTask.multiRacePopupAction(
                finishReason = null,
                ticketsHeld = 3,
                multiRaceVerified = true,
                raceSequenceCommitted = false,
                stackedDialogDetected = false,
                popupStillVisible = true,
            ),
        )
        val task = repoFile("android/app/src/main/java/com/steve1316/uma_android_automation/bot/misc/DailyRaceTask.kt").readText().replace("\r\n", "\n")
        val defaultSeam = task.substringAfter("private fun defaultCommitSeam():").substringBefore("/** The stepper defaults")
        val popup = task.substringAfter("private fun handleMultiRacePopup(").substringBefore("private fun handleRaceResults(")
        assertTrue(defaultSeam.contains("DialogUtils.getTitle(game.imageUtils, frame.first, logOnMiss = false)"), "defaultCommitSeam must probe stacked dialogs quietly on a fresh frame")
        assertTrue(defaultSeam.contains("tryHandleAllDialogs("), "defaultCommitSeam must route stacked dialogs through tryHandleAllDialogs so Unhandled propagates")
        org.junit.jupiter.api.Assertions.assertFalse(defaultSeam.contains("handleDialogs(dialog =") || popup.contains("handleDialogs(dialog ="), "handleMultiRacePopup must not discard DialogHandlerResult.Unhandled by calling handleDialogs directly")
        assertTrue(popup.contains("multiRacePopupAction("), "handleMultiRacePopup must dispatch through multiRacePopupAction")
    }

    @Test
    fun `handleMultiRacePopupWith routes stacked dialogs, blocks vanished or already-committed popups, and commits clean popups once`() {
        fun allocateTask(
            ticketsHeld: Int? = 3,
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

        fun isCommitted(task: DailyRaceTask): Boolean =
            DailyRaceTask::class.java.getDeclaredField("raceSequenceCommitted").apply { isAccessible = true }.getBoolean(task)

        class FakeSeam(
            val freshToken: String = "popup-frame",
            val stackedTitle: String? = null,
            val labelVisible: Boolean = true,
            val confirmResult: Boolean = true,
        ) : DailyRaceTask.DailyRaceCommitSeam<String> {
            var stackedHandles = 0
            var cancelCalls = 0
            var raceConfirmCalls = 0
            var confirmedFrame: String? = null
            val waits = mutableListOf<Double>()

            override fun captureFreshFrame(): String = freshToken

            override fun hasRunnerSelectionHeader(frame: String): Boolean = false

            override fun hasDialogBanner(frame: String): Boolean = false

            override fun clickRunnerConfirm(frame: String): Boolean = false

            override fun clickBack(): Boolean = false

            override fun goHome() {}

            override fun readStackedDialogTitle(frame: String): String? = stackedTitle

            override fun hasMultiRaceLabel(frame: String): Boolean = labelVisible && frame == freshToken

            override fun handleStackedDialogs(): Boolean {
                stackedHandles++
                return true
            }

            override fun clickPopupCancel(): Boolean {
                cancelCalls++
                return true
            }

            override fun dispatchMultiRaceConfirm(frame: String): Boolean {
                raceConfirmCalls++
                confirmedFrame = frame
                return confirmResult
            }

            override fun waitSeconds(seconds: Double) {
                waits += seconds
            }
        }

        // 1. Stacked dialog over Multi-Race routes to handleStackedDialogs without tapping Race!.
        val stackedTask = allocateTask()
        val stackedSeam = FakeSeam(stackedTitle = "Purchase Carats", labelVisible = true)
        stackedTask.handleMultiRacePopupWith(stackedSeam)
        assertEquals(0, stackedSeam.raceConfirmCalls, "stacked dialog must block Multi-Race confirm tap")
        assertEquals(1, stackedSeam.stackedHandles)
        org.junit.jupiter.api.Assertions.assertFalse(isCommitted(stackedTask))

        // 2. Vanished popup label waits without tapping Race!.
        val vanishedTask = allocateTask()
        val vanishedSeam = FakeSeam(labelVisible = false)
        vanishedTask.handleMultiRacePopupWith(vanishedSeam)
        assertEquals(0, vanishedSeam.raceConfirmCalls)
        assertEquals(listOf(1.5), vanishedSeam.waits)
        org.junit.jupiter.api.Assertions.assertFalse(isCommitted(vanishedTask))

        // 3. Unverified Multi-Race cancels and refuses Race!.
        val unverifiedTask = allocateTask(multiRaceVerified = false)
        val unverifiedSeam = FakeSeam()
        unverifiedTask.handleMultiRacePopupWith(unverifiedSeam)
        assertEquals(0, unverifiedSeam.raceConfirmCalls)
        assertEquals(1, unverifiedSeam.cancelCalls)

        // 4. Clean popup dispatches Race! on the fresh frame, commits once, and a second tick waits without re-tapping.
        val cleanTask = allocateTask()
        val cleanSeam = FakeSeam(freshToken = "clean-popup")
        cleanTask.handleMultiRacePopupWith(cleanSeam)
        assertEquals(1, cleanSeam.raceConfirmCalls)
        assertEquals("clean-popup", cleanSeam.confirmedFrame)
        assertTrue(isCommitted(cleanTask))

        cleanTask.handleMultiRacePopupWith(cleanSeam)
        assertEquals(1, cleanSeam.raceConfirmCalls, "post-commit tick must wait instead of repeating Race!")
        assertEquals(listOf(3.0, 1.5), cleanSeam.waits)
    }

    @Test
    fun `handleMultiRacePopupWith refuses Race! when the topmost dialog banner is unreadable or unlisted`() {
        fun allocateTask(): DailyRaceTask {
            val unsafeClass = Class.forName("sun.misc.Unsafe")
            val theUnsafe = unsafeClass.getDeclaredField("theUnsafe").apply { isAccessible = true }.get(null)
            val task = unsafeClass.getMethod("allocateInstance", Class::class.java).invoke(theUnsafe, DailyRaceTask::class.java) as DailyRaceTask
            MiscTask::class.java.getDeclaredField("TAG").apply { isAccessible = true }.set(task, "[TEST]DailyRaceTask")
            DailyRaceTask::class.java.getDeclaredField("ticketsHeld").apply { isAccessible = true }.set(task, 3)
            DailyRaceTask::class.java.getDeclaredField("multiRaceVerified").apply { isAccessible = true }.setBoolean(task, true)
            DailyRaceTask::class.java.getDeclaredField("raceSequenceCommitted").apply { isAccessible = true }.setBoolean(task, false)
            return task
        }

        class BannerSeam(val bannerTexts: List<String>) : DailyRaceTask.DailyRaceCommitSeam<String> {
            var raceConfirmCalls = 0
            val waits = mutableListOf<Double>()

            override fun captureFreshFrame(): String = "frame"
            override fun hasRunnerSelectionHeader(frame: String): Boolean = false
            override fun hasDialogBanner(frame: String): Boolean = false
            override fun clickRunnerConfirm(frame: String): Boolean = false
            override fun clickBack(): Boolean = false
            override fun goHome() {}
            override fun readStackedDialogTitle(frame: String): String? = null
            override fun readBannerTexts(frame: String): List<String> = bannerTexts
            override fun hasMultiRaceLabel(frame: String): Boolean = true
            override fun handleStackedDialogs(): Boolean = false
            override fun clickPopupCancel(): Boolean = false
            override fun dispatchMultiRaceConfirm(frame: String): Boolean {
                raceConfirmCalls++
                return true
            }
            override fun waitSeconds(seconds: Double) {
                waits += seconds
            }
        }

        for (badBanner in listOf(emptyList(), listOf("A R"), listOf("Confirm Reroll"), listOf("Multi-Race Error"), listOf("Multi-Race", "Purchase Carats"), listOf("Confirm Reroll", "Multi-Race"))) {
            val task = allocateTask()
            val seam = BannerSeam(badBanner)
            task.handleMultiRacePopupWith(seam)
            assertEquals(0, seam.raceConfirmCalls, "banner $badBanner must block Race! tap")
            assertEquals(listOf(1.5), seam.waits, "banner $badBanner must wait instead of committing")
        }

        for (goodBanner in listOf(listOf("Multi-Race"), listOf("A R", "Multi Race"), listOf("M u l t i", "Multi-Race"), listOf("Multi-Races"))) {
            val task = allocateTask()
            val seam = BannerSeam(goodBanner)
            task.handleMultiRacePopupWith(seam)
            assertEquals(1, seam.raceConfirmCalls, "valid banner $goodBanner must allow Race! tap")
        }

        val taskSrc = repoFile("android/app/src/main/java/com/steve1316/uma_android_automation/bot/misc/DailyRaceTask.kt").readText().replace("\r\n", "\n")
        val defaultSeam = taskSrc.substringAfter("private fun defaultCommitSeam():").substringBefore("/** The stepper defaults")
        assertTrue(defaultSeam.contains("DialogUtils.readDialogBannerTexts("), "defaultCommitSeam must read raw banner OCR text on the fresh frame")

        // DialogUtils vertical clustering: repeated horizontal hits along one banner stay a single cluster,
        // while two stacked dialogs at distinct Y rows pick the brighter foreground banner for getTitle()
        // and refuse stacked banners in readDialogBannerTexts().
        val sameBanner =
            listOf(
                com.steve1316.uma_android_automation.components.DialogUtils.DialogBannerMatch(org.opencv.core.Point(120.0, 560.0), 40, 92),
                com.steve1316.uma_android_automation.components.DialogUtils.DialogBannerMatch(org.opencv.core.Point(480.0, 566.0), 40, 92),
                com.steve1316.uma_android_automation.components.DialogUtils.DialogBannerMatch(org.opencv.core.Point(920.0, 558.0), 40, 92),
            )
        val singleClusters = com.steve1316.uma_android_automation.components.DialogUtils.clusterBannerRows(sameBanner)
        assertEquals(1, singleClusters.size, "horizontal repeats on one dialog banner must form a single cluster")
        assertEquals(
            120.0,
            com.steve1316.uma_android_automation.components.DialogUtils.resolveBannerClustersForTitleRead(singleClusters, rejectStacked = true) { 180.0 }?.location?.x,
            "single banner cluster must pick the outermost edge hit for full banner width",
        )

        val backgroundHit = com.steve1316.uma_android_automation.components.DialogUtils.DialogBannerMatch(org.opencv.core.Point(110.0, 420.0), 40, 92)
        val foregroundHit = com.steve1316.uma_android_automation.components.DialogUtils.DialogBannerMatch(org.opencv.core.Point(110.0, 680.0), 40, 92)
        val stackedClusters = com.steve1316.uma_android_automation.components.DialogUtils.clusterBannerRows(listOf(backgroundHit, foregroundHit))
        assertEquals(2, stackedClusters.size, "two stacked modals at distinct Y coordinates must form two clusters")
        assertEquals(
            null,
            com.steve1316.uma_android_automation.components.DialogUtils.resolveBannerClustersForTitleRead(stackedClusters, rejectStacked = true) {
                if (it.location.y > 600.0) 210.0 else 95.0
            },
            "readDialogBannerTexts must refuse stacked dialog banners so Multi-Race cannot tap through a foreground modal",
        )
        assertEquals(
            foregroundHit,
            com.steve1316.uma_android_automation.components.DialogUtils.resolveBannerClustersForTitleRead(stackedClusters, rejectStacked = false) {
                if (it.location.y > 600.0) 210.0 else 95.0
            },
            "readTitle must select the brighter undimmed foreground banner over a dimmed background banner",
        )

        val dialogSrc = repoFile("android/app/src/main/java/com/steve1316/uma_android_automation/components/Dialog.kt").readText().replace("\r\n", "\n")
        val collectFn = dialogSrc.substringAfter("private fun collectGradientBannerClusters(").substringBefore("/** True when two or more")
        assertTrue(collectFn.contains("region = Region.topHalf"), "collectGradientBannerClusters must restrict gradient hits to Region.topHalf so bottom-half green buttons never fake stacked dialogs")
        assertTrue(collectFn.contains("templateBitmap.recycle()"), "collectGradientBannerClusters must recycle decoded template bitmaps")
        val readBannerFn = dialogSrc.substringAfter("internal fun readDialogBannerTexts(").substringBefore("/** The known dialog title")
        assertTrue(
            readBannerFn.contains("resolveBannerClustersForTitleRead(clusters, rejectStacked = true"),
            "readDialogBannerTexts must pass rejectStacked = true so stacked modals never return underlying banner text",
        )
    }

    @Test
    fun `rejected Multi-Race Race! gesture does not set raceSequenceCommitted and retries cleanly`() {
        val unsafeClass = Class.forName("sun.misc.Unsafe")
        val theUnsafe = unsafeClass.getDeclaredField("theUnsafe").apply { isAccessible = true }.get(null)
        val task = unsafeClass.getMethod("allocateInstance", Class::class.java).invoke(theUnsafe, DailyRaceTask::class.java) as DailyRaceTask
        MiscTask::class.java.getDeclaredField("TAG").apply { isAccessible = true }.set(task, "[TEST]DailyRaceTask")
        DailyRaceTask::class.java.getDeclaredField("ticketsHeld").apply { isAccessible = true }.set(task, 3)
        DailyRaceTask::class.java.getDeclaredField("multiRaceVerified").apply { isAccessible = true }.setBoolean(task, true)
        DailyRaceTask::class.java.getDeclaredField("raceSequenceCommitted").apply { isAccessible = true }.setBoolean(task, false)

        val committedField = DailyRaceTask::class.java.getDeclaredField("raceSequenceCommitted").apply { isAccessible = true }
        var confirmResult = false
        var confirmCalls = 0
        val waits = mutableListOf<Double>()

        val seam =
            object : DailyRaceTask.DailyRaceCommitSeam<String> {
                override fun captureFreshFrame(): String = "popup-frame"
                override fun hasRunnerSelectionHeader(frame: String): Boolean = false
                override fun hasDialogBanner(frame: String): Boolean = false
                override fun clickRunnerConfirm(frame: String): Boolean = false
                override fun clickBack(): Boolean = false
                override fun goHome() {}
                override fun readStackedDialogTitle(frame: String): String? = null
                override fun hasMultiRaceLabel(frame: String): Boolean = true
                override fun handleStackedDialogs(): Boolean = false
                override fun clickPopupCancel(): Boolean = false
                override fun dispatchMultiRaceConfirm(frame: String): Boolean {
                    confirmCalls++
                    return confirmResult
                }
                override fun waitSeconds(seconds: Double) {
                    waits += seconds
                }
            }

        // Tick 1: gesture rejected (or foreground changed before dispatch). Must NOT commit.
        task.handleMultiRacePopupWith(seam)
        assertEquals(1, confirmCalls)
        org.junit.jupiter.api.Assertions.assertFalse(
            committedField.getBoolean(task),
            "rejected Multi-Race Race! gesture must not mark raceSequenceCommitted",
        )
        assertEquals(listOf(1.5), waits, "rejected Multi-Race Race! gesture should wait briefly for retry")

        // Tick 2: gesture succeeds. Must retry and commit now.
        confirmResult = true
        task.handleMultiRacePopupWith(seam)
        assertEquals(2, confirmCalls, "next tick must retry Race! after a rejected gesture")
        assertTrue(committedField.getBoolean(task), "accepted Race! gesture must mark raceSequenceCommitted")
        assertEquals(listOf(1.5, 3.0), waits)

        val taskSrc = repoFile("android/app/src/main/java/com/steve1316/uma_android_automation/bot/misc/DailyRaceTask.kt").readText().replace("\r\n", "\n")
        val defaultSeam = taskSrc.substringAfter("private fun defaultCommitSeam():").substringBefore("/** The stepper defaults")
        assertTrue(defaultSeam.contains("OwnUiForeground.generation()"), "defaultCommitSeam must capture foreground generation with the fresh frame")
        val runnerConfirmFn = defaultSeam.substringAfter("override fun clickRunnerConfirm(").substringBefore("override fun clickBack(")
        assertTrue(runnerConfirmFn.contains("expectedGeneration ="), "clickRunnerConfirm must pass captured foreground generation")
        assertTrue(runnerConfirmFn.contains("isStopped = ::isGestureAborted"), "clickRunnerConfirm must honor Stop/Skip via isGestureAborted")
        val multiRaceConfirmFn = defaultSeam.substringAfter("override fun dispatchMultiRaceConfirm(").substringBefore("override fun waitSeconds(")
        assertTrue(multiRaceConfirmFn.contains("CoordinateTap.tapIfForegroundUnchanged("), "dispatchMultiRaceConfirm must use CoordinateTap.tapIfForegroundUnchanged")
        assertTrue(multiRaceConfirmFn.contains("isStopped = ::isGestureAborted"), "dispatchMultiRaceConfirm coordinate tap must honor Stop/Skip via isGestureAborted")

        // Behavioural Stop-vs-Skip proof: queueSkipRequested aborts isGestureAborted coordinate taps (unlike default isStopOrInterruptRequested).
        val prevRunning = com.steve1316.automation_library.utils.BotService.isRunning
        val prevStop = com.steve1316.uma_android_automation.StartModule.queueStopRequested
        val prevSkip = com.steve1316.uma_android_automation.StartModule.queueSkipRequested
        try {
            com.steve1316.automation_library.utils.BotService.isRunning = true
            com.steve1316.uma_android_automation.StartModule.queueStopRequested = false
            com.steve1316.uma_android_automation.StartModule.queueSkipRequested = true
            var skipDispatches = 0
            val skipped =
                com.steve1316.uma_android_automation.bot.CoordinateTap.dispatchCoordinateTapIfForegroundUnchanged(
                    captureGeneration = 1L,
                    currentGeneration = { 1L },
                    ownUiInFront = { false },
                    isStopped = { com.steve1316.uma_android_automation.components.isGestureAborted() },
                    dispatch = {
                        skipDispatches++
                        true
                    },
                )
            org.junit.jupiter.api.Assertions.assertFalse(skipped, "isGestureAborted must refuse Multi-Race coordinate tap when queueSkipRequested is set")
            assertEquals(0, skipDispatches)
        } finally {
            com.steve1316.automation_library.utils.BotService.isRunning = prevRunning
            com.steve1316.uma_android_automation.StartModule.queueStopRequested = prevStop
            com.steve1316.uma_android_automation.StartModule.queueSkipRequested = prevSkip
        }
    }

    @Test
    fun `sixteen WAIT iterations on a static popup do not report frozen while tapped unchanged iterations still do`() {
        fun <T : MiscTask> allocateMisc(clazz: Class<T>): T {
            val unsafeClass = Class.forName("sun.misc.Unsafe")
            val theUnsafe = unsafeClass.getDeclaredField("theUnsafe").apply { isAccessible = true }.get(null)
            @Suppress("UNCHECKED_CAST")
            val task = unsafeClass.getMethod("allocateInstance", Class::class.java).invoke(theUnsafe, clazz) as T
            MiscTask::class.java.getDeclaredField("TAG").apply { isAccessible = true }.set(task, "[TEST]${clazz.simpleName}")
            MiscTask::class.java.getDeclaredField("lastKnownStateName").apply { isAccessible = true }.set(task, "")
            MiscTask::class.java.getDeclaredField("frames").apply { isAccessible = true }.set(task, com.steve1316.uma_android_automation.bot.FrozenFrameTracker())
            return task
        }

        fun trackState(task: MiscTask, stateName: String) {
            MiscTask::class.java.getDeclaredMethod("trackProgress", String::class.java, Boolean::class.javaPrimitiveType).apply {
                isAccessible = true
            }.invoke(task, stateName, false)
        }

        fun trackerOf(task: MiscTask): com.steve1316.uma_android_automation.bot.FrozenFrameTracker =
            MiscTask::class.java.getDeclaredField("frames").apply { isAccessible = true }.get(task) as com.steve1316.uma_android_automation.bot.FrozenFrameTracker

        val prevGrid = IntArray(com.steve1316.uma_android_automation.bot.HOME_GRID_W * com.steve1316.uma_android_automation.bot.HOME_GRID_H) { 50 }
        val staticPopupGrid = IntArray(com.steve1316.uma_android_automation.bot.HOME_GRID_W * com.steve1316.uma_android_automation.bot.HOME_GRID_H) { 120 }

        // 1. DailyRaceTask: entering Multi-Race popup from a tapping state, then 17 consecutive WAIT iterations on one unchanged frame.
        val drTask = allocateMisc(DailyRaceTask::class.java)
        DailyRaceTask::class.java.getDeclaredField("ticketsHeld").apply { isAccessible = true }.set(drTask, 3)
        DailyRaceTask::class.java.getDeclaredField("multiRaceVerified").apply { isAccessible = true }.setBoolean(drTask, true)
        val drWaitSeam =
            object : DailyRaceTask.DailyRaceCommitSeam<String> {
                override fun captureFreshFrame(): String = "static-popup"
                override fun hasRunnerSelectionHeader(frame: String): Boolean = false
                override fun hasDialogBanner(frame: String): Boolean = false
                override fun clickRunnerConfirm(frame: String): Boolean = false
                override fun clickBack(): Boolean = false
                override fun goHome() {}
                override fun readStackedDialogTitle(frame: String): String? = null
                override fun readBannerTexts(frame: String): List<String> = emptyList()
                override fun hasMultiRaceLabel(frame: String): Boolean = true
                override fun handleStackedDialogs(): Boolean = false
                override fun clickPopupCancel(): Boolean = false
                override fun dispatchMultiRaceConfirm(frame: String): Boolean = false
                override fun waitSeconds(seconds: Double) {}
            }
        val drFrames = trackerOf(drTask)
        var t = 1_000L
        drFrames.record(prevGrid, drTask.recordActedForCapture(), t)
        trackState(drTask, "RACE_DETAILS")
        repeat(17) {
            t += 3_000L
            drFrames.record(staticPopupGrid, drTask.recordActedForCapture(), t)
            trackState(drTask, "MULTI_RACE_POPUP")
            drTask.handleMultiRacePopupWith(drWaitSeam)
        }
        t += 3_000L
        drFrames.record(staticPopupGrid, drTask.recordActedForCapture(), t)
        org.junit.jupiter.api.Assertions.assertFalse(
            drFrames.frozen(t),
            "17 DailyRace Multi-Race WAIT iterations on one static frame must never report frozen",
        )
        org.junit.jupiter.api.Assertions.assertFalse(
            com.steve1316.uma_android_automation.bot.miscFrozenGameReopens(
                drFrames.frozen(t),
                { false },
                { com.steve1316.uma_android_automation.utils.OwnInputProbeResult.ARRIVED },
                reopensUsed = 0,
            ),
        )

        // 2. TeamTrialsTask: entering Items Selected popup from a tapping state, then 17 consecutive WAIT iterations on one unchanged frame.
        val ttTask = allocateMisc(TeamTrialsTask::class.java)
        val ttWaitDevice =
            object : TeamTrialsTask.TeamTrialsItemsDevice {
                override fun captureFreshFrame(): Any = "static-items"
                override fun readTopDialogTitle(frame: Any?): String? = null
                override fun tapRace(frame: Any?): Boolean = false
                override fun handleOtherDialog(): Boolean = false
                override fun waitSeconds(seconds: Double) {}
            }
        val ttFrames = trackerOf(ttTask)
        t = 1_000L
        ttFrames.record(prevGrid, ttTask.recordActedForCapture(), t)
        trackState(ttTask, "TEAM_PREVIEW")
        repeat(17) {
            t += 3_000L
            ttFrames.record(staticPopupGrid, ttTask.recordActedForCapture(), t)
            trackState(ttTask, "ITEMS_SELECTED_POPUP")
            ttTask.handleItemsSelected(ttWaitDevice)
        }
        t += 3_000L
        ttFrames.record(staticPopupGrid, ttTask.recordActedForCapture(), t)
        org.junit.jupiter.api.Assertions.assertFalse(
            ttFrames.frozen(t),
            "17 TeamTrials Items Selected WAIT iterations on one static frame must never report frozen",
        )

        // 3. Control: a real tapped-and-unchanged sequence still reports frozen and allows reopen.
        val tappedTask = allocateMisc(TeamTrialsTask::class.java)
        val ttTapDevice =
            object : TeamTrialsTask.TeamTrialsItemsDevice {
                override fun captureFreshFrame(): Any = "frozen-items"
                override fun readTopDialogTitle(frame: Any?): String? = "Items Selected"
                override fun tapRace(frame: Any?): Boolean = true
                override fun handleOtherDialog(): Boolean = false
                override fun waitSeconds(seconds: Double) {}
            }
        val tappedFrames = trackerOf(tappedTask)
        t = 1_000L
        tappedFrames.record(prevGrid, tappedTask.recordActedForCapture(), t)
        trackState(tappedTask, "TEAM_PREVIEW")
        repeat(17) {
            t += 3_000L
            tappedFrames.record(staticPopupGrid, tappedTask.recordActedForCapture(), t)
            trackState(tappedTask, "ITEMS_SELECTED_POPUP")
            tappedTask.handleItemsSelected(ttTapDevice)
        }
        t += 3_000L
        tappedFrames.record(staticPopupGrid, tappedTask.recordActedForCapture(), t)
        assertTrue(tappedFrames.frozen(t), "real tapped-and-unchanged iterations must still report frozen")
        assertTrue(
            com.steve1316.uma_android_automation.bot.miscFrozenGameReopens(
                tappedFrames.frozen(t),
                { false },
                { com.steve1316.uma_android_automation.utils.OwnInputProbeResult.ARRIVED },
                reopensUsed = 0,
            ),
        )
    }

    @Test
    fun `refused TAP_RACE dispatches on Daily Races Multi-Race and Team Trials Items Selected record no tap for frozen-game detection`() {
        val unsafeClass = Class.forName("sun.misc.Unsafe")
        val theUnsafe = unsafeClass.getDeclaredField("theUnsafe").apply { isAccessible = true }.get(null)
        val allocate = unsafeClass.getMethod("allocateInstance", Class::class.java)

        fun <T : MiscTask> allocateMisc(clazz: Class<T>): T {
            @Suppress("UNCHECKED_CAST")
            val task = allocate.invoke(theUnsafe, clazz) as T
            MiscTask::class.java.getDeclaredField("TAG").apply { isAccessible = true }.set(task, "[TEST]")
            MiscTask::class.java.getDeclaredField("lastKnownStateName").apply { isAccessible = true }.set(task, "")
            MiscTask::class.java.getDeclaredField("frames").apply { isAccessible = true }.set(task, com.steve1316.uma_android_automation.bot.FrozenFrameTracker())
            return task
        }

        val trackProgress =
            MiscTask::class.java.getDeclaredMethod("trackProgress", String::class.java, Boolean::class.javaPrimitiveType).apply {
                isAccessible = true
            }

        fun trackerOf(task: MiscTask): com.steve1316.uma_android_automation.bot.FrozenFrameTracker =
            MiscTask::class.java.getDeclaredField("frames").apply { isAccessible = true }.get(task) as com.steve1316.uma_android_automation.bot.FrozenFrameTracker

        val prevGrid = IntArray(com.steve1316.uma_android_automation.bot.HOME_GRID_W * com.steve1316.uma_android_automation.bot.HOME_GRID_H) { 40 }
        val staticPopupGrid = IntArray(com.steve1316.uma_android_automation.bot.HOME_GRID_W * com.steve1316.uma_android_automation.bot.HOME_GRID_H) { 140 }

        // 1. DailyRaceTask: TAP_RACE chosen, but dispatchMultiRaceConfirm returns false (CoordinateTap refused).
        val drTask = allocateMisc(DailyRaceTask::class.java)
        DailyRaceTask::class.java.getDeclaredField("ticketsHeld").apply { isAccessible = true }.set(drTask, 3)
        DailyRaceTask::class.java.getDeclaredField("multiRaceVerified").apply { isAccessible = true }.setBoolean(drTask, true)
        val drRefusedSeam =
            object : DailyRaceTask.DailyRaceCommitSeam<String> {
                override fun captureFreshFrame(): String = "popup"

                override fun hasRunnerSelectionHeader(frame: String): Boolean = false

                override fun hasDialogBanner(frame: String): Boolean = false

                override fun clickRunnerConfirm(frame: String): Boolean = false

                override fun clickBack(): Boolean = false

                override fun goHome() {}

                override fun readStackedDialogTitle(frame: String): String? = null

                override fun readBannerTexts(frame: String): List<String> = listOf("Multi-Race")

                override fun hasMultiRaceLabel(frame: String): Boolean = true

                override fun handleStackedDialogs(): Boolean = false

                override fun clickPopupCancel(): Boolean = false

                override fun dispatchMultiRaceConfirm(frame: String): Boolean = false

                override fun waitSeconds(seconds: Double) {}
            }
        val drFrames = trackerOf(drTask)
        var t = 1_000L
        drFrames.record(prevGrid, drTask.recordActedForCapture(), t)
        trackProgress.invoke(drTask, "RACE_DETAILS", false)
        repeat(17) {
            t += 3_000L
            drFrames.record(staticPopupGrid, drTask.recordActedForCapture(), t)
            trackProgress.invoke(drTask, "MULTI_RACE_POPUP", false)
            drTask.handleMultiRacePopupWith(drRefusedSeam)
        }
        t += 3_000L
        drFrames.record(staticPopupGrid, drTask.recordActedForCapture(), t)
        org.junit.jupiter.api.Assertions.assertFalse(
            drFrames.frozen(t),
            "refused DailyRace Multi-Race TAP_RACE dispatches must not credit taps for frozen-game detection",
        )

        // 2. TeamTrialsTask: TAP_RACE chosen, but tapRace returns false (CoordinateTap refused).
        val ttTask = allocateMisc(TeamTrialsTask::class.java)
        val ttRefusedDevice =
            object : TeamTrialsTask.TeamTrialsItemsDevice {
                override fun captureFreshFrame(): Any = "items-selected"

                override fun readTopDialogTitle(frame: Any?): String? = "Items Selected"

                override fun tapRace(frame: Any?): Boolean = false

                override fun handleOtherDialog(): Boolean = false

                override fun waitSeconds(seconds: Double) {}
            }
        val ttFrames = trackerOf(ttTask)
        t = 1_000L
        ttFrames.record(prevGrid, ttTask.recordActedForCapture(), t)
        trackProgress.invoke(ttTask, "TEAM_PREVIEW", false)
        repeat(17) {
            t += 3_000L
            ttFrames.record(staticPopupGrid, ttTask.recordActedForCapture(), t)
            trackProgress.invoke(ttTask, "ITEMS_SELECTED_POPUP", false)
            ttTask.handleItemsSelected(ttRefusedDevice)
        }
        t += 3_000L
        ttFrames.record(staticPopupGrid, ttTask.recordActedForCapture(), t)
        org.junit.jupiter.api.Assertions.assertFalse(
            ttFrames.frozen(t),
            "refused TeamTrials Items Selected TAP_RACE dispatches must not credit taps for frozen-game detection",
        )
    }
}
