package com.steve1316.uma_android_automation

import com.steve1316.uma_android_automation.bot.TaskResultCode
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import java.io.File

/**
 * The Rewards and Club step also runs after the bot's last career reached Home (the last or only run, and a stop after
 * the career), never between runs, and never a second time after Daily Races or Team Trials, which run it themselves.
 */
@DisplayName("Rewards and Club step after a career")
class DailyExtrasAfterCareerTest {
    private fun repoFile(relative: String): File {
        var dir: File? = File(System.getProperty("user.dir") ?: ".").absoluteFile
        repeat(8) {
            if (File(dir, relative).isFile) return File(dir, relative)
            dir = dir?.parentFile
        }
        throw AssertionError("$relative not found from the test working directory")
    }

    private val main = "android/app/src/main/java/com/steve1316/uma_android_automation"

    private val start by lazy { repoFile("$main/StartModule.kt").readText().replace("\r\n", "\n") }

    private val navigator by lazy { repoFile("$main/CareerLaunchNavigator.kt").readText().replace("\r\n", "\n") }

    private fun body(src: String, signature: String): String {
        val start = src.indexOf(signature)
        assertTrue(start >= 0, "$signature not found")
        val end = Regex("\n    (/\\*\\*|// |(private |internal )?fun )").find(src, start + signature.length)?.range?.first ?: src.length
        return src.substring(start, end)
    }

    /** The text from [from] up to the next line that closes the block at [indent] spaces. */
    private fun block(src: String, from: Int, indent: Int): String {
        val end = src.indexOf("\n" + " ".repeat(indent) + "}", from)
        assertTrue(end > from)
        return src.substring(from, end)
    }

    @Test
    fun `career scenarios run the step, Daily Races and Team Trials do not`() {
        for (scenario in listOf("URA Finale", "Unity Cup", "Trackblazer", "Grand Concert")) assertTrue(StartModule.runsDailyExtrasAfterFinalize(scenario), scenario)
        for (scenario in listOf("Daily Races", "Team Trials")) assertFalse(StartModule.runsDailyExtrasAfterFinalize(scenario), scenario)
    }

    @Test
    fun `it runs only where a career's end flow reached Home`() {
        assertEquals(3, Regex("runDailyExtrasAfterCareer\\(\\)\n").findAll(start).count(), "three calls: the last run, the stop after a career, and a last run finished on resume")
        assertEquals(4, Regex("runDailyExtrasAfterCareer\\(").findAll(start).count(), "three calls plus the helper")
    }

    @Test
    fun `the last run runs it after the parked-on-Home line only`() {
        val finalize = start.indexOf("} else if (postCareerAction == PostCareerAction.FINALIZE_TO_HOME) {")
        val branch = block(start, finalize, 20)
        assertTrue(branch.contains("navigateWithDeadline(reuseLastLaunchSetup, finalizeToHome = true, previousCareerComplete = finishedCareer)"))
        val success = branch.indexOf("if (finalFinalizeReachedHome(finalizeResult.success, finalizeResult.lastDetectedState)) {")
        val failure = branch.indexOf("} else if (enableRunQueue && finalizeResult.reasonKey == \"CAREER_NOT_FINISHED\")")
        val clearCall = branch.indexOf("checkpointFinalRunAtHome(")
        val call = branch.indexOf("runDailyExtrasAfterCareer()")
        assertTrue(branch.indexOf("the game is parked on the home screen") in success until call)
        assertTrue(clearCall in success until call, "final-run finalize success must clear queue state before runDailyExtrasAfterCareer() closes the kill window")
        assertTrue(branch.contains("shouldClearQueueStateAfterFinalFinalize(enableRunQueue, finalizeResult.success, finalizeResult.lastDetectedState)"))
        assertTrue(call < failure, "only on success")
        assertTrue(branch.lastIndexOf("runsDailyExtrasAfterFinalize(runScenario)", call) in success until call)
        assertFalse(branch.contains("SettingsHelper.getStringSetting(\"general\", \"scenario\")"), "final-run finalize must use the executed Game scenario, not reread mutable settings")
    }

    @Test
    fun `final-run finalize success clears saved queue state only when parked on HOME_SCREEN`() {
        assertTrue(StartModule.finalFinalizeReachedHome(finalizeSucceeded = true, lastDetectedState = "HOME_SCREEN"))
        assertFalse(StartModule.finalFinalizeReachedHome(finalizeSucceeded = true, lastDetectedState = "ACTIVE_TRAINING_MENU"))
        assertFalse(StartModule.finalFinalizeReachedHome(finalizeSucceeded = false, lastDetectedState = "HOME_SCREEN"))

        assertTrue(StartModule.shouldClearQueueStateAfterFinalFinalize(enableRunQueue = true, finalizeSucceeded = true, lastDetectedState = "HOME_SCREEN"))
        assertFalse(StartModule.shouldClearQueueStateAfterFinalFinalize(enableRunQueue = true, finalizeSucceeded = true, lastDetectedState = "ACTIVE_TRAINING_MENU"))
        assertFalse(StartModule.shouldClearQueueStateAfterFinalFinalize(enableRunQueue = true, finalizeSucceeded = false, lastDetectedState = "HOME_SCREEN"))
        assertFalse(StartModule.shouldClearQueueStateAfterFinalFinalize(enableRunQueue = false, finalizeSucceeded = true, lastDetectedState = "HOME_SCREEN"))
        assertFalse(StartModule.shouldClearQueueStateAfterFinalFinalize(enableRunQueue = false, finalizeSucceeded = false, lastDetectedState = "HOME_SCREEN"))

        // Without clearing on finalize success, PHASE_CAREER(totalRuns) left on disk during runDailyExtrasAfterCareer()
        // would resume run totalRuns again (startFromRun == totalRuns, priorCompletedRuns == totalRuns - 1).
        val stalePlan = StartModule.resumePlanFor(StartModule.PHASE_CAREER, currentRun = 3, savedCompletedRuns = 2)
        assertEquals(3, stalePlan.startFromRun, "stale PHASE_CAREER(3) on disk would otherwise re-enter finished run 3 after a kill")

        // Misc modes (Daily Races, Team Trials) skip career-end finalize and career-end credit marking
        // so a final misc run in a queue can never trigger CAREER_NOT_FINISHED or clear a prior career's credit.
        for (scenario in listOf("URA Finale", "Unity Cup", "Trackblazer", "Grand Concert", "Grandmasters")) {
            assertTrue(StartModule.runsCareerFinalizeForScenario(scenario), scenario)
        }
        for (scenario in listOf("Daily Races", "Team Trials")) {
            assertFalse(StartModule.runsCareerFinalizeForScenario(scenario), scenario)
        }
        val miscFinalizeIdx = start.indexOf("if (postCareerAction == PostCareerAction.FINALIZE_TO_HOME && !runsCareerFinalizeForScenario(runScenario)) {")
        val careerFinalizeIdx = start.indexOf("} else if (postCareerAction == PostCareerAction.FINALIZE_TO_HOME) {")
        assertTrue(
            miscFinalizeIdx in 0 until careerFinalizeIdx,
            "FINALIZE_TO_HOME must skip career-end navigation for misc modes and clear queue state instead",
        )
        val completeCase = start.substringAfter("TaskResultCode.TASK_RESULT_COMPLETE -> {").substringBefore("TaskResultCode.TASK_RESULT_SKIPPED_BY_QUEUE -> {")
        assertTrue(completeCase.contains("if (runsCareerFinalizeForScenario(runScenario))"), "misc modes must not overwrite persisted career-end credit")
    }

    @Test
    fun `final completion refreshes open-session completedRuns and post-career phase before Daily Extras so a process kill keeps all finished runs`() {
        // Reproduce a kill during Daily Extras on run 3 of 3 after career finalize reached Home and cleared resume state.
        val ledger =
            SessionLedger("s-daily-extras-kill", startedAt = 1_000L, appVersion = "1.10.0", pid = 1234).apply {
                queueEnabled = true
                totalRuns = 3
                startFromRun = 1
                completedRuns = 2
                currentRun = 3
                phase = StartModule.PHASE_CAREER
                addRun(RunRecord(run = 1, startedAt = 1_100L, endedAt = 2_000L, resultCode = "TASK_RESULT_COMPLETE", trainee = "Oguri_Cap", scenario = "Grandmasters", outcome = "COMPLETED", turn = 77))
                addRun(RunRecord(run = 2, startedAt = 2_100L, endedAt = 3_000L, resultCode = "TASK_RESULT_COMPLETE", trainee = "Oguri_Cap", scenario = "Grandmasters", outcome = "COMPLETED", turn = 77))
                addRun(RunRecord(run = 3, startedAt = 3_100L, endedAt = 4_000L, resultCode = "TASK_RESULT_COMPLETE", trainee = "Oguri_Cap", scenario = "Grandmasters", outcome = "COMPLETED", turn = 77))
            }
        // Without refreshing completedRuns and phase before clearQueueState / runDailyExtrasAfterCareer,
        // processEndedReport reconstructs 2 of 3 completed with careerInFlight = true and resumable = false.
        val staleReport = processEndedReport(ledger.openJson(now = 4_500L), exit = null, lastSeenAt = 5_000L, resumable = false)
        assertEquals(2, staleReport.completedRuns)
        assertTrue(staleReport.careerInFlight)

        // Step 1: TASK_RESULT_COMPLETE syncs completedRuns while leaving phase in PHASE_CAREER until Home is reached.
        StartModule.applyOpenLedgerRefresh(ledger, completedRuns = 3)
        assertEquals(3, ledger.completedRuns)
        assertEquals(StartModule.PHASE_CAREER, ledger.phase)
        val midFinalizeReport = processEndedReport(ledger.openJson(now = 4_550L), exit = null, lastSeenAt = 5_000L, resumable = false)
        assertEquals(3, midFinalizeReport.completedRuns)
        assertTrue(midFinalizeReport.careerInFlight)
        assertEquals(
            "UMA Auto+ stopped unexpectedly during run 3 of 3.",
            queueReportText(midFinalizeReport.toJson()).reason,
            "a kill mid-finalize with completedRuns == totalRuns and careerInFlight == true must still say 'during run 3 of 3'",
        )

        // Step 2: Home reach clears queueState BEFORE refreshing PHASE_LAUNCHING so a kill between the two writes
        // can never leave SQLite in PHASE_CAREER and replay run 3 of 3 on the next Start.
        val wouldReplayIfNotCleared =
            StartModule.resumePlanFor(StartModule.PHASE_CAREER, currentRun = 3, savedCompletedRuns = 2).startFromRun <= 3
        assertTrue(wouldReplayIfNotCleared, "a leftover PHASE_CAREER checkpoint at run 3 would replay the final career")
        StartModule.applyOpenLedgerRefresh(ledger, completedRuns = 3, phase = StartModule.PHASE_LAUNCHING)
        val freshReport = processEndedReport(ledger.openJson(now = 4_600L), exit = null, lastSeenAt = 5_000L, resumable = false)
        assertEquals(3, freshReport.completedRuns)
        assertFalse(freshReport.careerInFlight)
        assertEquals(
            "UMA Auto+ stopped unexpectedly after finishing run 3 of 3.",
            queueReportText(freshReport.toJson()).reason,
            "a process kill during Daily Extras after all runs finished must not say 'during run 3 of 3'",
        )
        assertEquals(
            "UMA Auto+ stopped unexpectedly during run 3 of 3.",
            queueReportText(staleReport.toJson()).reason,
            "a process kill while run 3 is still in flight keeps 'during run 3 of 3'",
        )

        // With an earlier skipped run, done < total even after run 3 of 3 finishes cleanly and reaches Home.
        val skippedEarlierLedger =
            SessionLedger("s-skipped-then-extras-kill", startedAt = 1_000L, appVersion = "1.10.0", pid = 1234).apply {
                queueEnabled = true
                totalRuns = 3
                startFromRun = 1
                completedRuns = 2
                currentRun = 3
                phase = StartModule.PHASE_LAUNCHING
                addRun(RunRecord(run = 1, startedAt = 1_100L, endedAt = 1_200L, resultCode = "TASK_RESULT_SKIPPED_BY_QUEUE", trainee = null, scenario = null, outcome = null, turn = null))
                addRun(RunRecord(run = 2, startedAt = 2_100L, endedAt = 3_000L, resultCode = "TASK_RESULT_COMPLETE", trainee = "Oguri_Cap", scenario = "Grandmasters", outcome = "COMPLETED", turn = 77))
                addRun(RunRecord(run = 3, startedAt = 3_100L, endedAt = 4_000L, resultCode = "TASK_RESULT_COMPLETE", trainee = "Oguri_Cap", scenario = "Grandmasters", outcome = "COMPLETED", turn = 77))
            }
        val skippedEarlierReport = processEndedReport(skippedEarlierLedger.openJson(now = 4_600L), exit = null, lastSeenAt = 5_000L, resumable = false)
        assertEquals(
            "UMA Auto+ stopped unexpectedly after finishing run 3 of 3.",
            queueReportText(skippedEarlierReport.toJson()).reason,
            "a kill during Daily Extras after run 3 of 3 finished with an earlier skipped run must say 'after finishing run 3 of 3'",
        )
        val singleFinished =
            SessionLedger("s-single-extras-kill", startedAt = 1_000L, appVersion = "1.10.0", pid = 1234).apply {
                queueEnabled = false
                totalRuns = 1
                startFromRun = 1
                completedRuns = 1
                currentRun = 1
                phase = StartModule.PHASE_LAUNCHING
                addRun(RunRecord(run = 1, startedAt = 1_100L, endedAt = 2_000L, resultCode = "TASK_RESULT_COMPLETE", trainee = "Oguri_Cap", scenario = "Grandmasters", outcome = "COMPLETED", turn = 77))
            }
        val singleReport = processEndedReport(singleFinished.openJson(now = 2_500L), exit = null, lastSeenAt = 3_000L, resumable = false)
        assertEquals(
            "UMA Auto+ stopped unexpectedly after finishing the run.",
            queueReportText(singleReport.toJson()).reason,
        )

        val refreshHelper = body(start, "private fun refreshOpenLedger(")
        assertTrue(
            refreshHelper.contains("applyOpenLedgerRefresh(ledger, completedRuns, phase)") &&
                refreshHelper.contains("QueueLedger.refreshOpenSession(context, ledger.sessionId, ledger.openJson())"),
            "refreshOpenLedger must delegate to applyOpenLedgerRefresh before refreshing the open-session snapshot",
        )

        val completeCase = start.substringAfter("TaskResultCode.TASK_RESULT_COMPLETE -> {").substringBefore("TaskResultCode.TASK_RESULT_SKIPPED_BY_QUEUE -> {")
        assertTrue(
            completeCase.contains("refreshOpenLedger(ledger, completedRuns)"),
            "TASK_RESULT_COMPLETE must sync ledger.completedRuns and refresh the open-session snapshot before FINALIZE_TO_HOME",
        )

        val miscFinalize =
            start.substringAfter("if (postCareerAction == PostCareerAction.FINALIZE_TO_HOME && !runsCareerFinalizeForScenario(runScenario)) {")
                .substringBefore("} else if (postCareerAction == PostCareerAction.FINALIZE_TO_HOME) {")
        assertTrue(
            miscFinalize.contains("checkpointFinalRunAtHome(") &&
                miscFinalize.contains("shouldClearQueueState = enableRunQueue") &&
                miscFinalize.contains("clearQueueState = { clearQueueState(context) }") &&
                miscFinalize.contains("refreshOpenSessionToLaunching = { refreshOpenLedger(ledger, completedRuns, StartModule.PHASE_LAUNCHING) }"),
            "misc final-run completion must route through checkpointFinalRunAtHome so queueState clears before open-session PHASE_LAUNCHING refresh",
        )

        val finalize = start.indexOf("} else if (postCareerAction == PostCareerAction.FINALIZE_TO_HOME) {")
        val branch = block(start, finalize, 20)
        val success = branch.indexOf("if (finalFinalizeReachedHome(finalizeResult.success, finalizeResult.lastDetectedState)) {")
        val checkpointIdx = branch.indexOf("checkpointFinalRunAtHome(", success)
        val extrasCall = branch.indexOf("runDailyExtrasAfterCareer()")
        assertTrue(
            checkpointIdx in success until extrasCall &&
                branch.contains("clearQueueState = { clearQueueState(context) }") &&
                branch.contains("refreshOpenSessionToLaunching = { refreshOpenLedger(ledger, completedRuns, StartModule.PHASE_LAUNCHING) }"),
            "final-run finalize success must checkpoint queue clear and PHASE_LAUNCHING refresh before running Daily Extras",
        )

        // End-to-end persisted queueState + open-session file test across every process-kill boundary:
        // drives StartModule.writeQueueStateInTransaction + StartModule.loadQueueState + StartModule.checkpointFinalRunAtHome
        // and reads resumable directly from the persisted queueState table rather than passing a hardcoded boolean.
        val tmpDir = java.nio.file.Files.createTempDirectory("final-run-checkpoint").toFile()
        try {
            val dbFile = File(tmpDir, "SQLite/settings.db")
            dbFile.parentFile.mkdirs()
            dbFile.writeText("stub")
            val queueRows = mutableMapOf<String, String>()
            val openSessionFile = File(tmpDir, "open_session.json")

            fun savePersistedQueue(active: Boolean, currentRun: Int = 0, totalRuns: Int = 0, phase: String = StartModule.PHASE_CAREER, completedRuns: Int? = null, nowMs: Long) {
                StartModule.writeQueueStateInTransaction({}, {}, {}) {
                    queueRows["active"] = active.toString()
                    queueRows["currentRun"] = currentRun.toString()
                    queueRows["totalRuns"] = totalRuns.toString()
                    queueRows["phase"] = phase
                    if (completedRuns != null) queueRows["completedRuns"] = completedRuns.toString()
                    if (active) {
                        queueRows["rotationOffset"] = "0"
                        queueRows["queueIdentity"] = "q-id"
                    }
                    queueRows["timestamp"] = nowMs.toString()
                }
            }

            fun isPersistedQueueResumable(nowMs: Long): Boolean =
                StartModule.loadQueueState(tmpDir, { queueRows.toMap() }, nowMs = nowMs, throwOnError = true) != null

            // Loop top of run 3 of 3 wrote active PHASE_CAREER(3, completedRuns = 2); TASK_RESULT_COMPLETE synced completedRuns = 3.
            savePersistedQueue(active = true, currentRun = 3, totalRuns = 3, phase = StartModule.PHASE_CAREER, completedRuns = 2, nowMs = 4_000L)
            val liveLedger =
                SessionLedger("s-persisted-checkpoint", startedAt = 1_000L, appVersion = "1.10.0", pid = 1234).apply {
                    queueEnabled = true
                    totalRuns = 3
                    startFromRun = 1
                    completedRuns = 2
                    currentRun = 3
                    phase = StartModule.PHASE_CAREER
                    addRun(RunRecord(run = 1, startedAt = 1_100L, endedAt = 2_000L, resultCode = "TASK_RESULT_COMPLETE", trainee = "Oguri_Cap", scenario = "Grandmasters", outcome = "COMPLETED", turn = 77))
                    addRun(RunRecord(run = 2, startedAt = 2_100L, endedAt = 3_000L, resultCode = "TASK_RESULT_COMPLETE", trainee = "Oguri_Cap", scenario = "Grandmasters", outcome = "COMPLETED", turn = 77))
                    addRun(RunRecord(run = 3, startedAt = 3_100L, endedAt = 4_000L, resultCode = "TASK_RESULT_COMPLETE", trainee = "Oguri_Cap", scenario = "Grandmasters", outcome = "COMPLETED", turn = 77))
                }
            StartModule.applyOpenLedgerRefresh(liveLedger, completedRuns = 3)
            openSessionFile.writeText(liveLedger.openJson(now = 4_100L).toString())

            // Crash point A: mid-finalize before Home -> queueState is still active (resumable = true, startFromRun = 3).
            val stateBeforeHome = StartModule.loadQueueState(tmpDir, { queueRows.toMap() }, nowMs = 4_200L, throwOnError = true)
            assertTrue(stateBeforeHome != null && stateBeforeHome.phase == StartModule.PHASE_CAREER)
            assertEquals(3, StartModule.resumePlanFor(stateBeforeHome!!.phase, stateBeforeHome.currentRun, stateBeforeHome.completedRuns).startFromRun)

            // Crash point B: SIGKILL right between clearQueueState and refreshOpenLedger inside checkpointFinalRunAtHome.
            org.junit.jupiter.api.Assertions.assertThrows(IllegalStateException::class.java) {
                StartModule.checkpointFinalRunAtHome(
                    shouldClearQueueState = StartModule.shouldClearQueueStateAfterFinalFinalize(enableRunQueue = true, finalizeSucceeded = true, lastDetectedState = "HOME_SCREEN"),
                    clearQueueState = { savePersistedQueue(active = false, nowMs = 4_300L) },
                    refreshOpenSessionToLaunching = { throw IllegalStateException("simulated kill between clear and open-session refresh") },
                )
            }
            assertFalse(
                isPersistedQueueResumable(nowMs = 4_350L),
                "a process kill right before open-session PHASE_LAUNCHING refresh must already see queueState cleared so run 3 cannot replay",
            )

            // Crash point C: full checkpoint completes, then process dies inside Daily Extras -> resumable = false, report says 'after finishing run 3 of 3'.
            savePersistedQueue(active = true, currentRun = 3, totalRuns = 3, phase = StartModule.PHASE_CAREER, completedRuns = 2, nowMs = 4_400L)
            StartModule.checkpointFinalRunAtHome(
                shouldClearQueueState = StartModule.shouldClearQueueStateAfterFinalFinalize(enableRunQueue = true, finalizeSucceeded = true, lastDetectedState = "HOME_SCREEN"),
                clearQueueState = { savePersistedQueue(active = false, nowMs = 4_500L) },
                refreshOpenSessionToLaunching = {
                    StartModule.applyOpenLedgerRefresh(liveLedger, completedRuns = 3, phase = StartModule.PHASE_LAUNCHING)
                    openSessionFile.writeText(liveLedger.openJson(now = 4_550L).toString())
                },
            )
            val resumableDuringExtras = isPersistedQueueResumable(nowMs = 4_600L)
            assertFalse(resumableDuringExtras)
            val diskOpenJson = org.json.JSONObject(openSessionFile.readText())
            val diskReport = processEndedReport(diskOpenJson, exit = null, lastSeenAt = 5_000L, resumable = resumableDuringExtras)
            assertEquals(3, diskReport.completedRuns)
            assertFalse(diskReport.careerInFlight)
            assertFalse(diskReport.resumable)
            assertEquals("UMA Auto+ stopped unexpectedly after finishing run 3 of 3.", queueReportText(diskReport.toJson()).reason)
        } finally {
            tmpDir.deleteRecursively()
        }

        val haltNotFinished = start.substringAfter("fun haltCareerNotFinished(run: Int) {").substringBefore("\n                }\n")
        assertTrue(
            haltNotFinished.contains("applyCreditRevocation(") &&
                haltNotFinished.contains("revokedCompletedRuns = revokedCompletedRuns") &&
                haltNotFinished.indexOf("applyCreditRevocation(") < haltNotFinished.indexOf("QueueLedger.refreshOpenSession("),
            "haltCareerNotFinished must sync decremented completedRuns into ledger via applyCreditRevocation before refreshing the open-session snapshot",
        )
    }

    @Test
    fun `a stop after the career runs it once its end flow succeeded, before the queue pauses`() {
        val stop = start.indexOf("if (runFinished && stopAfterCareerRequested) {")
        val branch = block(start, stop, 24)
        val gate = branch.indexOf("if (careerFinished) {")
        val failed = branch.indexOf("if (!finalFinalizeReachedHome(navResult.success, navResult.lastDetectedState)) {")
        val call = branch.indexOf("runDailyExtrasAfterCareer()")
        assertTrue(branch.contains("navigateWithDeadline(reuseLastLaunchSetup, finalizeToHome = true, previousCareerComplete = careerFinished)"))
        assertTrue(gate in 0 until failed && failed < call, "inside the executed-career gate, after the failure exit")
        assertTrue(branch.substring(failed, call).contains("break"), "a failed end flow leaves before the step")
        assertTrue(branch.lastIndexOf("runsDailyExtrasAfterFinalize(runScenario)", call) in failed until call)
        assertFalse(branch.contains("SettingsHelper.getStringSetting(\"general\", \"scenario\")"), "stop-after-career must use the executed Game scenario")
        assertTrue(call < branch.indexOf("stoppedAfterCareerRun = i"))
    }

    @Test
    fun `between-run routing splits career-to-misc, misc-to-career, and executed scenario cleanly`() {
        // Executed scenario decides whether run i actually finished a career.
        assertTrue(StartModule.completedCareerForScenario(TaskResultCode.TASK_RESULT_COMPLETE, "URA Finale"))
        assertTrue(StartModule.completedCareerForScenario(TaskResultCode.TASK_RESULT_COMPLETE, "Grandmasters"))
        assertFalse(StartModule.completedCareerForScenario(TaskResultCode.TASK_RESULT_COMPLETE, "Daily Races"))
        assertFalse(StartModule.completedCareerForScenario(TaskResultCode.TASK_RESULT_COMPLETE, "Team Trials"))
        assertFalse(StartModule.completedCareerForScenario(TaskResultCode.TASK_RESULT_TIMED_OUT, "URA Finale"))

        // Career -> Career launches next with previousCareerComplete = true;
        // Misc -> Career launches next with previousCareerComplete = false (never revoking misc run i);
        // Career -> Misc finalizes run i's career to Home before the misc run;
        // Misc -> Misc skips career navigation.
        assertEquals(
            StartModule.Companion.BetweenRunNavigationMode.LAUNCH_NEXT_CAREER,
            StartModule.betweenRunNavigationMode(previousCareerFinished = true, nextRunIsMisc = false),
        )
        assertEquals(
            StartModule.Companion.BetweenRunNavigationMode.LAUNCH_NEXT_CAREER,
            StartModule.betweenRunNavigationMode(previousCareerFinished = false, nextRunIsMisc = false),
        )
        assertEquals(
            StartModule.Companion.BetweenRunNavigationMode.FINALIZE_CAREER_BEFORE_MISC,
            StartModule.betweenRunNavigationMode(previousCareerFinished = true, nextRunIsMisc = true),
        )
        assertEquals(
            StartModule.Companion.BetweenRunNavigationMode.SKIP_CAREER_NAVIGATOR,
            StartModule.betweenRunNavigationMode(previousCareerFinished = false, nextRunIsMisc = true),
        )

        // Wiring: runSingleGame snapshots entryPoint.scenario into lastExecutedRunScenario, and
        // the loop feeds completedCareerForScenario(effectiveResult.code, runScenario) into LAUNCH_NEXT.
        val singleGame = body(start, "private fun runSingleGame(")
        assertTrue(singleGame.contains("lastExecutedRunScenario = entryPoint.scenario"))
        val launchNext = start.substringAfter("if (postCareerAction == PostCareerAction.LAUNCH_NEXT) {")
        assertTrue(launchNext.contains("var careerFinished = completedCareerForScenario(effectiveResult.code, runScenario)"))
        val preSwapFinalizeIdx = launchNext.indexOf("if (betweenRunNavigationMode(careerFinished, peekedNextIsMisc) == BetweenRunNavigationMode.FINALIZE_CAREER_BEFORE_MISC)")
        val rotationSwapIdx = launchNext.indexOf("val nextReuse = applyRotationForRun(rotation, i + 1, reuseLastLaunchSetup)")
        assertTrue(
            preSwapFinalizeIdx in 0 until rotationSwapIdx,
            "career-to-misc finalize must run under run i's own settings BEFORE applyRotationForRun swaps to run i+1's misc snapshot",
        )
        assertTrue(launchNext.contains("when (betweenRunNavigationMode(careerFinished, isMiscQueue))"))
        assertTrue(launchNext.contains("BetweenRunNavigationMode.FINALIZE_CAREER_BEFORE_MISC ->"))
    }

    @Test
    fun `the step never changes the run's result`() {
        val helper = body(start, "private fun runDailyExtrasAfterCareer(")
        assertTrue(helper.contains("CareerLaunchNavigator(context).use { it.runDailyExtras() }"))
        assertTrue(helper.contains("catch (e: InterruptedException)"))
        assertTrue(helper.contains("catch (e: Exception)"))
        for (word in listOf("ledger", "queueHalt", "return ", "throw ")) assertFalse(helper.contains(word), word)
    }

    @Test
    fun `it runs the dailies' step on a Game built like every navigation's`() {
        assertTrue(navigator.contains("fun runDailyExtras(): List<String>? = if (ensureInitialised()) tempGame?.let { GameExtrasDevice.runFromSettings(it) } else null"))
    }

    @Test
    fun `a single-run stop inside post-career Daily Extras surfaces under its own report key`() {
        assertTrue(start.contains("dailyExtrasStopKey = null"), "reset at session start")
        val helper = body(start, "private fun runDailyExtrasAfterCareer(")
        assertTrue(helper.contains("if (queueStopReason != null) dailyExtrasStopKey = queueStopKey?.takeIf { it.isNotEmpty() }"))
        val writer = body(start, "private fun writeSessionReport(ledger: SessionLedger): QueueReport? {")
        assertTrue(
            writer.contains("if (verdict.end == SessionEnd.SINGLE_RUN_ENDED && dailyExtrasStopKey != null) ledger.dailyExtrasStopKey = dailyExtrasStopKey"),
        )
        val ledger =
            SessionLedger("extras-stop", 1_000L, "9.9.9", 1).apply {
                queueEnabled = false
                totalRuns = 1
                completedRuns = 1
                addRun(RunRecord(1, 0L, 0L, "TASK_RESULT_COMPLETE", null, null, "COMPLETED", 75))
                reasonKey = "PURCHASE_PROMPT"
                dailyExtrasStopKey = "PURCHASE_PROMPT"
            }
        val verdict = classifySessionEnd(ledger.facts(stopRequested = true, stopByBot = true, serviceRunning = true, queueStateActive = false))
        val json = ledger.report(verdict, 2_000L).toJson()
        assertEquals("PURCHASE_PROMPT", json.optString("dailyExtrasStopKey"))
        assertFalse(json.has("finalizeStopKey"), "Home was already reached before Daily Extras ran")
        val text = queueReportText(json)
        assertEquals("Career finished", text.title)
        assertTrue(text.reason.contains("The Rewards and Club step then stopped:"), text.reason)
        assertTrue(text.reason.contains("Carat purchase or age check"), text.reason)
        assertFalse(text.reason.contains("before the game was back on its home screen"), text.reason)
        assertEquals("Close it in the game.", text.nextAction)

        val stoppedJson = ledger.report(SessionEndVerdict(SessionEnd.STOPPED_BY_USER, resumable = false, careerInFlight = false), 2_000L).toJson()
        assertFalse(stoppedJson.has("dailyExtrasStopKey"), "only a finished queue or run carries dailyExtrasStopKey")
    }
}
