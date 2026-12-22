package com.steve1316.uma_android_automation

import com.steve1316.automation_library.utils.BotService
import com.steve1316.uma_android_automation.CareerLaunchNavigator.LaunchScreenState
import com.steve1316.uma_android_automation.bot.CareerFinalizeGate
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import java.io.File

/**
 * A process killed between the last run's Finish and Home leaves `CAREER(N)` saved with run N credited.
 * Start must finish that career to Home and end the queue; it used to launch one more career.
 */
@DisplayName("A credited last run is finished on resume, never played again")
class FinishedLastRunResumeTest {
    private val start by lazy {
        generateSequence(File(System.getProperty("user.dir")!!).absoluteFile) { it.parentFile }
            .map { File(it, "android/app/src/main/java/com/steve1316/uma_android_automation/StartModule.kt") }
            .first { it.exists() }
            .readText()
            .replace("\r\n", "\n")
    }

    private fun between(from: String, to: String, src: String = start): String {
        val begin = src.indexOf(from)
        assertTrue(begin >= 0, "missing: $from")
        val end = src.indexOf(to, begin)
        assertTrue(end > begin, "missing after it: $to")
        return src.substring(begin, end)
    }

    @Nested
    @DisplayName("the queue's wiring")
    inner class Wiring {
        private val launchProbe = "if (!coldStartLaunchingCareerNotFinished && coldStartNavigator != null && coldStartNavigator.isOnHomeScreen()) {"
        private val coldStart by lazy { between("val coldStartNavigator = if (isMiscMode) null", "for (i in startFromRun..totalRuns) {") }
        private val settle by lazy { between("resumesFinishedLastRun(", launchProbe, coldStart) }

        @Test
        fun `the career is finished before the cold start can launch one`() {
            assertTrue(settle.contains("navigateWithDeadline(coldStartReuse, coldStartNavigator, finalizeToHome = true, previousCareerComplete = lastRunCredited)"), settle)
            val guard = between("\n                        if (lastRunCredited) {\n", "navigateWithDeadline(", settle)
            assertEquals(1, guard.split("if (").size - 1, "the finalize depends on the decision alone")
            assertTrue(coldStart.contains("if (lastRunSettled) {"), "a settled last run skips the launch branch")
            assertTrue(coldStart.indexOf("if (lastRunSettled) {") < coldStart.indexOf(launchProbe))
        }

        @Test
        fun `the decision reads the saved credit, the last session and the screen`() {
            val inputs = settle.substringBefore("if (lastRunCredited) {")
            assertTrue(inputs.contains("reEntersCareer = resumeReEntersCareer,") && inputs.contains("isMiscMode = isMiscMode,"), inputs)
            assertTrue(inputs.contains("lastCreditedRun = queueStateValue(context, LAST_CREDITED_RUN_SETTING)?.toIntOrNull(),"), inputs)
            assertTrue(inputs.contains("creditedBySingleRun = lastSessionWasSingleRun(QueueLedger.lastReport(context)),"), inputs)
            assertTrue(inputs.contains("coldStartNavigator.isOnHomeScreen()\n                                    coldStartNavigator.lastHomeProbeState\n"), inputs)
        }

        @Test
        fun `parked at Home the run counts and the saved queue is cleared before the extras`() {
            val reached = between("if (finalFinalizeReachedHome(finalizeResult.success, finalizeResult.lastDetectedState)) {", "} else if (", settle)
            assertTrue(reached.contains("lastRunSettled = true") && reached.contains("lastRunFinishedOnResume = true"), reached)
            assertEquals(1, start.split("lastRunFinishedOnResume = true").size - 1, "only at Home")
            val home = between("if (lastRunFinishedOnResume) {", "\n                    }\n")
            val order = listOf("completedRuns++", "lastCareerFinished = true", "checkpointFinalRunAtHome(", "runDailyExtrasAfterCareer()", "break").map { home.indexOf(it) }
            assertTrue(order.all { it >= 0 } && order == order.sorted(), "$order in $home")
            assertTrue(home.contains("clearQueueState = { clearQueueState(context) }") && home.contains("shouldClearQueueState = true"), home)
        }

        @Test
        fun `a career still open changes nothing and goes on to today's launch path`() {
            val open = between("} else if (finalizeResult.reasonKey == \"CAREER_NOT_FINISHED\") {", "} else {", settle)
            for (state in listOf("lastRunSettled", "queueStopRequested", "queueHaltReason", "clearQueueState", "completedRuns", "Credit")) assertFalse(open.contains(state), "$state in $open")
        }

        @Test
        fun `a stop or a stuck finalize keeps the saved run and launches nothing`() {
            val failed = settle.substringAfter("} else if (finalizeResult.reasonKey == \"CAREER_NOT_FINISHED\") {").substringAfter("} else {")
            assertTrue(failed.contains("lastRunSettled = true") && failed.contains("queueStopRequested = true"), failed)
            val halt = between("if (finalizeResult.lastDetectedState != \"STOPPED\") {", "queueStopRequested = true", failed)
            assertTrue(halt.contains("queueHaltReason = ") && halt.contains("queueHaltRun = totalRuns"), halt)
            assertTrue(halt.contains("ledger.haltEnd = SessionEnd.NAVIGATION_FAILED_BETWEEN_RUNS") && halt.contains("ledger.reasonKey = finalizeResult.reasonKey"), halt)
            assertFalse(failed.contains("clearQueueState") || failed.contains("lastCareerFinished"), failed)
        }

        @Test
        fun `the loop leaves before its stop check can save the finished run again`() {
            val loopTop = between("for (i in startFromRun..totalRuns) {", "Exiting queue.")
            val leaves = loopTop.indexOf("if (lastRunFinishedOnResume) {")
            assertTrue(leaves in 0 until loopTop.indexOf("if (queueStopRequested || !BotService.isRunning) {"), loopTop)
        }

        @Test
        fun `the last run retries a failed credit write once before its finalize`() {
            val branch = between("} else if (postCareerAction == PostCareerAction.FINALIZE_TO_HOME) {", "navigateWithDeadline(")
            assertEquals(1, branch.split("markPersistedCareerEndCredited(context, i, currentRunCareerEndKey)").size - 1, branch)
            assertTrue(branch.contains("if (finishedCareer && !creditMarkedOnDisk) "), branch)
        }
    }

    @Nested
    @DisplayName("which saved runs are only finished")
    inner class Decision {
        private val home = LaunchScreenState.HOME_SCREEN

        private fun resumes(
            reEnters: Boolean = true,
            from: Int = 3,
            total: Int = 3,
            credited: Int? = 3,
            single: Boolean = false,
            misc: Boolean = false,
            screen: LaunchScreenState? = home,
        ): Boolean = StartModule.resumesFinishedLastRun(reEnters, from, total, credited, single, misc) { screen }

        @Test
        fun `a credited last run is, on Home and on every screen between Finish and Home`() {
            val screens = listOf(home, LaunchScreenState.POST_RUN_RESULTS, LaunchScreenState.SPARKS_SCREEN, LaunchScreenState.TAP_TO_CONTINUE, LaunchScreenState.UNKNOWN, null)
            for (screen in screens) assertTrue(resumes(screen = screen), "$screen")
            assertTrue(resumes(from = 1, total = 1, credited = 1), "a queue of one")
        }

        @Test
        fun `a run still owed is not`() {
            assertFalse(resumes(credited = 2), "run 3 was never finished")
            assertFalse(resumes(credited = null), "no credit saved")
            assertFalse(resumes(from = 2, credited = 2), "another run follows")
            assertFalse(resumes(from = 2, credited = 3))
            assertFalse(resumes(reEnters = false), "a launch point or a fresh queue")
            assertFalse(resumes(misc = true), "Daily Races and Team Trials")
            assertFalse(resumes(from = 1, total = 1, credited = 1, single = true), "a queue-off run took the credit")
        }

        @Test
        fun `a queue-off session hides the credit of a queue of one only`() {
            // A queue-off session plays run 1 of 1, so a credit of 2 or more is the queue's own.
            for (last in listOf(2, 3, 20)) assertTrue(resumes(from = last, total = last, credited = last, single = true), "$last runs")
            assertFalse(resumes(from = 1, total = 1, credited = 1, single = true), "a queue of one")
            assertFalse(resumes(credited = 1, single = true), "run 3 is still owed")
            assertTrue(start.contains("""val totalRuns = if (enableRunQueue) SettingsHelper.getIntSetting("runQueue", "totalRuns", 5) else 1"""), "queue off is one run")
        }

        @Test
        fun `the summary and the skill screen stay with the campaign`() {
            assertFalse(resumes(screen = LaunchScreenState.CAREER_SUMMARY))
            assertFalse(resumes(screen = LaunchScreenState.CAREER_END_SKILL_SCREEN))
        }

        @Test
        fun `the screen is read only for a run that could be finished`() {
            var reads = 0
            val probe = {
                reads++
                home
            }
            assertFalse(StartModule.resumesFinishedLastRun(true, 3, 3, 2, false, false, probe))
            assertFalse(StartModule.resumesFinishedLastRun(true, 2, 3, 2, false, false, probe))
            assertEquals(0, reads, "every other resume keeps its own single probe")
            assertTrue(StartModule.resumesFinishedLastRun(true, 3, 3, 3, false, false, probe))
            assertEquals(1, reads)
        }

        @Test
        fun `only a report of a queue-off run says the credit is not the queue's`() {
            fun report(queueEnabled: Boolean) =
                SessionLedger("s", startedAt = 1L, appVersion = "1", pid = 1).let {
                    it.queueEnabled = queueEnabled
                    it.totalRuns = 1
                    it.report(classifySessionEnd(it.facts(stopRequested = false, stopByBot = false, serviceRunning = true, queueStateActive = true)), 2L).lastReportValue()
                }
            assertTrue(StartModule.lastSessionWasSingleRun(report(queueEnabled = false)))
            assertFalse(StartModule.lastSessionWasSingleRun(report(queueEnabled = true)))
            for (unknown in listOf(null, "", "not json", "{}")) assertFalse(StartModule.lastSessionWasSingleRun(unknown), "$unknown")
        }
    }

    /** The saved rows, the real plan, decision, navigator and Home checkpoint, in the cold start's order. */
    @Nested
    @DisplayName("Start on the saved rows")
    inner class Resume {
        private val context = object : android.content.ContextWrapper(null) {}

        private fun rows(run: Int = 3, total: Int = 3, credited: Int? = run) =
            mutableMapOf(
                "active" to "true",
                "currentRun" to "$run",
                "totalRuns" to "$total",
                "phase" to StartModule.PHASE_CAREER,
                "completedRuns" to "${run - 1}",
                "timestamp" to "1000",
            ).apply { if (credited != null) put(StartModule.LAST_CREDITED_RUN_SETTING, "$credited") }

        /** What Start does: FINISHED, REENTERS (today's launch path), HALTED or STOPPED, and the finished runs it counts. */
        private fun start(
            rows: MutableMap<String, String>,
            screens: List<LaunchScreenState>,
            clearWorks: Boolean = true,
            onScreen: (LaunchScreenState) -> Unit = {},
        ): Pair<String, Int> {
            val saved = StartModule.queueStateFrom(rows, nowMs = 2_000L)!!
            val plan = StartModule.resumePlanFor(saved.phase, saved.currentRun, saved.completedRuns)
            val navigator = CareerLaunchNavigator(context)
            var look = 0
            navigator.testScreenDetector = { _, _ -> screens[minOf(look++, screens.lastIndex)].also(onScreen) }
            // Home's own handler reads the CAREER button from the screen (CareerNotFinishedTest); here the slot is empty.
            navigator.testScreenHandler = { state ->
                when (state) {
                    LaunchScreenState.HOME_SCREEN -> CareerLaunchNavigator.TransitionResult.Success
                    LaunchScreenState.ACTIVE_TRAINING_MENU, LaunchScreenState.CONTINUE_CAREER_DIALOG -> null
                    else -> CareerLaunchNavigator.TransitionResult.Continue
                }
            }
            val credited = rows[StartModule.LAST_CREDITED_RUN_SETTING]?.toIntOrNull()
            if (!StartModule.resumesFinishedLastRun(saved.phase == StartModule.PHASE_CAREER, plan.startFromRun, saved.totalRuns, credited, false, false) { screens.first() }) {
                return "REENTERS" to plan.priorCompletedRuns
            }
            val result = navigator.navigate(reuseLastLaunchSetup = true, finalizeToHome = true, previousCareerComplete = true)
            assertFalse(result.careerLaunched || navigator.careerStartTapped, "a finalize never launches")
            return when {
                StartModule.finalFinalizeReachedHome(result.success, result.lastDetectedState) -> {
                    StartModule.checkpointFinalRunAtHome(true, { if (clearWorks) rows["active"] = "false" }, {})
                    "FINISHED" to plan.priorCompletedRuns + 1
                }
                result.reasonKey == "CAREER_NOT_FINISHED" -> "REENTERS" to plan.priorCompletedRuns
                result.failureReason == CareerLaunchNavigator.STOPPED_DURING_NAVIGATION -> "STOPPED" to plan.priorCompletedRuns
                else -> "HALTED" to plan.priorCompletedRuns
            }
        }

        private fun running(block: () -> Unit) {
            val wasRunning = BotService.isRunning
            val wasStopped = StartModule.queueStopRequested
            try {
                BotService.isRunning = true
                StartModule.queueStopRequested = false
                StartModule.testQueueState = mutableMapOf()
                CareerFinalizeGate.clear()
                block()
            } finally {
                StartModule.testQueueState = null
                BotService.isRunning = wasRunning
                StartModule.queueStopRequested = wasStopped
            }
        }

        @Test
        fun `on Home with an empty slot, or on the way there, the queue ends without a launch`() =
            running {
                for (screens in listOf(listOf(LaunchScreenState.HOME_SCREEN), listOf(LaunchScreenState.SPARKS_SCREEN, LaunchScreenState.POST_RUN_RESULTS, LaunchScreenState.HOME_SCREEN))) {
                    val saved = rows()
                    assertEquals("FINISHED" to 3, start(saved, screens), "$screens")
                    assertNull(StartModule.queueStateFrom(saved, 2_000L), "nothing left to resume")
                }
                assertEquals("FINISHED" to 1, start(rows(run = 1, total = 1), listOf(LaunchScreenState.HOME_SCREEN)))
            }

        @Test
        fun `a clear that failed still launches nothing on the next Start`() =
            running {
                val saved = rows()
                repeat(2) { assertEquals("FINISHED" to 3, start(saved, listOf(LaunchScreenState.HOME_SCREEN), clearWorks = false)) }
                assertEquals("FINISHED" to 3, start(saved, listOf(LaunchScreenState.HOME_SCREEN)))
                assertNull(StartModule.queueStateFrom(saved, 2_000L))
            }

        @Test
        fun `a career still open is re-entered with nothing saved changed`() =
            running {
                for (screen in listOf(LaunchScreenState.ACTIVE_TRAINING_MENU, LaunchScreenState.CONTINUE_CAREER_DIALOG)) {
                    val saved = rows()
                    val before = saved.toMap()
                    assertEquals("REENTERS" to 2, start(saved, listOf(screen)), "$screen")
                    assertEquals(before, saved, "$screen")
                }
            }

        @Test
        fun `the same navigator starts clean after an unfinished career`() =
            running {
                val navigator = CareerLaunchNavigator(context)
                navigator.testScreenDetector = { _, _ -> LaunchScreenState.ACTIVE_TRAINING_MENU }
                assertEquals("CAREER_NOT_FINISHED", navigator.navigate(reuseLastLaunchSetup = true, finalizeToHome = true, previousCareerComplete = true).reasonKey)
                val second = navigator.navigate(reuseLastLaunchSetup = true, careerInFlight = true)
                assertTrue(second.success && !second.careerLaunched, "$second")
                val fresh = CareerLaunchNavigator(context).also { it.testScreenDetector = navigator.testScreenDetector }
                assertEquals(fresh.navigate(reuseLastLaunchSetup = true, careerInFlight = true), second, "as a new navigator would")
            }

        @Test
        fun `a player's stop on the way keeps the saved run`() =
            running {
                val saved = rows()
                val before = saved.toMap()
                assertEquals("STOPPED" to 2, start(saved, listOf(LaunchScreenState.SPARKS_SCREEN), onScreen = { StartModule.queueStopRequested = true }))
                assertEquals(before, saved)
                assertTrue(StartModule.keepsResumeRecordAfterStop(queueStopRequested = true, botStopReason = null, lastCareerFinished = false, stopLeftCareer = false, launchStopped = true))
            }

        @Test
        fun `runs that are still owed keep today's path`() =
            running {
                assertEquals("REENTERS" to 2, start(rows(credited = 2), listOf(LaunchScreenState.HOME_SCREEN)))
                assertEquals("REENTERS" to 1, start(rows(run = 2, total = 3), listOf(LaunchScreenState.HOME_SCREEN)))
                assertEquals("REENTERS" to 2, start(rows(), listOf(LaunchScreenState.CAREER_SUMMARY)))
            }

        @Test
        fun `a stop during the extras leaves the finished queue cleared`() {
            assertFalse(StartModule.keepsResumeRecordAfterStop(queueStopRequested = true, botStopReason = null, lastCareerFinished = true, stopLeftCareer = false))
            assertFalse(StartModule.keepsResumeRecordAfterStop(queueStopRequested = true, botStopReason = "x", lastCareerFinished = true, stopLeftCareer = false))
        }

        @Test
        fun `a stuck finalize reads as stopped after the last run and stays resumable`() {
            val ledger =
                SessionLedger("s", startedAt = 1L, appVersion = "1", pid = 1).apply {
                    queueEnabled = true
                    totalRuns = 3
                    startFromRun = 3
                    completedRuns = 2
                    haltEnd = SessionEnd.NAVIGATION_FAILED_BETWEEN_RUNS
                    haltRun = 3
                    haltCareerInFlight = true
                    reasonKey = "STUCK_ON_SCREEN"
                }
            val report = ledger.report(classifySessionEnd(ledger.facts(stopRequested = true, stopByBot = false, serviceRunning = true, queueStateActive = true)), 2L).toJson()
            assertTrue(report.getBoolean("resumable"))
            assertTrue(queueReportText(report).reason.startsWith("The queue stopped after run 3 of 3: "), queueReportText(report).reason)
        }

        @Test
        fun `a queue finished on resume reports every run done`() {
            val ledger =
                SessionLedger("s", startedAt = 1L, appVersion = "1", pid = 1).apply {
                    queueEnabled = true
                    totalRuns = 3
                    startFromRun = 3
                    completedRuns = 3
                }
            val report = ledger.report(classifySessionEnd(ledger.facts(stopRequested = false, stopByBot = false, serviceRunning = true, queueStateActive = false)), 2L).toJson()
            assertEquals("COMPLETED", report.getString("kind"))
            assertFalse(report.getBoolean("resumable") || report.getBoolean("careerInFlight"))
            assertEquals("Queue finished", queueReportText(report).title)
        }
    }
}
