package com.steve1316.uma_android_automation

import com.steve1316.uma_android_automation.StartModule.Companion.PostCareerAction
import com.steve1316.uma_android_automation.StartModule.Companion.ResumePlan
import com.steve1316.uma_android_automation.bot.TaskResult
import com.steve1316.uma_android_automation.bot.TaskResultCode
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import java.io.File

/**
 * An errored run is played once more as the same run, a resume re-enters the career it left, and the
 * count of finished careers stays true across both. StartModule's run loop is impractical to run in a
 * JVM test, so the decisions are pure and the loop's wiring is pinned by source guards.
 */
@DisplayName("Run retry and resume")
class RunRetryAndResumeTest {
    private fun retry(
        code: TaskResultCode,
        enableRunQueue: Boolean = true,
        miscMode: Boolean = false,
        diagnostic: Boolean = false,
        queueStopRequested: Boolean = false,
        skipRequested: Boolean = false,
        botRunning: Boolean = true,
        gameRecoveryFailed: Boolean = false,
        accessibilityHalt: Boolean = false,
        loadingStalled: Boolean = false,
        retriesLeft: Int = StartModule.RUN_RETRY_BUDGET,
    ) = StartModule.decideRunRetry(code, enableRunQueue, miscMode, diagnostic, queueStopRequested, skipRequested, botRunning, gameRecoveryFailed, accessibilityHalt, loadingStalled, retriesLeft)

    @Nested
    @DisplayName("which runs are retried")
    inner class Retry {
        @Test
        fun `only an error inside the career is retried`() {
            val retried = TaskResultCode.entries.filter { retry(it) }.toSet()
            assertEquals(setOf(TaskResultCode.TASK_RESULT_UNHANDLED_EXCEPTION, TaskResultCode.TASK_RESULT_CONNECTION_ERROR, TaskResultCode.TASK_RESULT_TIMED_OUT), retried)
        }

        @Test
        fun `a finished career, a breakpoint, a stop, a skip or a failed launch is never retried`() {
            for (code in listOf(
                TaskResultCode.TASK_RESULT_COMPLETE,
                TaskResultCode.TASK_RESULT_BREAKPOINT_REACHED,
                TaskResultCode.TASK_RESULT_MANUALLY_STOPPED,
                TaskResultCode.TASK_RESULT_SKIPPED_BY_QUEUE,
                TaskResultCode.TASK_RESULT_QUEUE_NAVIGATION_FAILED,
            )) {
                assertFalse(retry(code), code.name)
            }
        }

        @Test
        fun `each condition alone rules a retry out`() {
            val error = TaskResultCode.TASK_RESULT_TIMED_OUT
            assertTrue(retry(error))
            assertFalse(retry(error, enableRunQueue = false), "a single run")
            assertFalse(retry(error, miscMode = true), "Daily Races and Team Trials have no career")
            assertFalse(retry(error, diagnostic = true), "a diagnostic is single-shot")
            assertFalse(retry(error, queueStopRequested = true), "a stop")
            assertFalse(retry(error, skipRequested = true), "a skip")
            assertFalse(retry(error, botRunning = false), "the service is gone")
            assertFalse(retry(error, gameRecoveryFailed = true), "the game could not be recovered")
            assertFalse(retry(error, accessibilityHalt = true), "an accessibility repair could not help")
            assertFalse(retry(error, loadingStalled = true), "the game is frozen on its loading screen")
            assertFalse(retry(error, retriesLeft = 0), "the budget is spent")
        }

        @Test
        fun `a game frozen on its loading screen is never replayed, while other in-career errors still are`() {
            assertFalse(retry(TaskResultCode.TASK_RESULT_CONNECTION_ERROR, loadingStalled = true), "the replay would wait on the same frozen screen")
            assertTrue(retry(TaskResultCode.TASK_RESULT_CONNECTION_ERROR), "a connection error dialog that outlasted its budget is still replayed")
            assertTrue(retry(TaskResultCode.TASK_RESULT_UNHANDLED_EXCEPTION))
            assertTrue(retry(TaskResultCode.TASK_RESULT_TIMED_OUT))
            assertFalse(TaskResultCode.entries.any { retry(it, loadingStalled = true) }, "no ending is replayed once the game froze on loading")
        }

        @Test
        fun `the budget allows two retries per Start, then errors move on`() {
            assertEquals(2, StartModule.RUN_RETRY_BUDGET)
            var left = StartModule.RUN_RETRY_BUDGET
            val decisions =
                (1..3).map {
                    retry(TaskResultCode.TASK_RESULT_CONNECTION_ERROR, retriesLeft = left).also { retried -> if (retried) left-- }
                }
            assertEquals(listOf(true, true, false), decisions)
        }

        @Test
        fun `retry after a pre-start failure does not assume a career is in flight`() {
            // Fresh run failed before any career started (e.g. crash or connection error during pre-start navigation).
            assertFalse(
                StartModule.retryCareerInFlight(runReEntersCareer = false, firstAttemptCareerStarted = false),
                "retry after a pre-start failure must keep careerInFlight=false",
            )
            // First attempt started a career before failing -> retry re-enters it.
            assertTrue(StartModule.retryCareerInFlight(runReEntersCareer = false, firstAttemptCareerStarted = true))
            // Resumed in-flight run -> retry still re-enters it.
            assertTrue(StartModule.retryCareerInFlight(runReEntersCareer = true, firstAttemptCareerStarted = false))
            assertTrue(StartModule.retryCareerInFlight(runReEntersCareer = true, firstAttemptCareerStarted = true))

            // resultForRunException propagates careerStarted so StartModule distinguishes pre-start vs in-career exceptions.
            val preStartErr = StartModule.resultForRunException(RuntimeException("boom"), botStopReason = null, careerStarted = false) as com.steve1316.uma_android_automation.bot.TaskResult.Error
            val inCareerErr = StartModule.resultForRunException(RuntimeException("boom"), botStopReason = null, careerStarted = true) as com.steve1316.uma_android_automation.bot.TaskResult.Error
            assertFalse(preStartErr.careerStarted)
            assertTrue(inCareerErr.careerStarted)

            // When a retry after a pre-start failure later hits NAVIGATION_FAILED before starting a career,
            // both navigationFailedBeforeCareer and stopEndedRunLaunch keep the run pending.
            val retryNavFail =
                com.steve1316.uma_android_automation.bot.TaskResult.Error(
                    TaskResultCode.TASK_RESULT_QUEUE_NAVIGATION_FAILED,
                    "stuck on home",
                    careerStarted = false,
                )
            val inFlightOnRetry = StartModule.retryCareerInFlight(runReEntersCareer = false, firstAttemptCareerStarted = preStartErr.careerStarted)
            assertTrue(StartModule.navigationFailedBeforeCareer(retryNavFail, inFlightOnRetry))
            assertTrue(StartModule.stopEndedRunLaunch(retryNavFail, inFlightOnRetry))
        }

        @Test
        fun `after a run the queue still launches the next one or finishes as before`() {
            for (code in TaskResultCode.entries) {
                assertEquals(PostCareerAction.LAUNCH_NEXT, StartModule.decidePostCareerAction(code, 2, 5, true, false, true), code.name)
            }
            assertEquals(PostCareerAction.FINALIZE_TO_HOME, StartModule.decidePostCareerAction(TaskResultCode.TASK_RESULT_COMPLETE, 5, 5, true, false, true))
            assertEquals(PostCareerAction.STOP, StartModule.decidePostCareerAction(TaskResultCode.TASK_RESULT_TIMED_OUT, 5, 5, true, false, true))
        }
    }

    @Nested
    @DisplayName("the run record")
    inner class Record {
        @Test
        fun `a retried run says so as a plain fact, and an ordinary run says it was not`() {
            val retried = runRecordJson(RunRecord(2, 10, 20, "TASK_RESULT_COMPLETE", null, null, null, null, retried = true))
            val plain = runRecordJson(RunRecord(3, 30, 40, "TASK_RESULT_COMPLETE", null, null, null, null))
            assertEquals(true, retried.get("retried"))
            assertEquals(false, plain.get("retried"))
        }
    }

    @Nested
    @DisplayName("where a resume starts")
    inner class Resume {
        @Test
        fun `a career in flight is re-entered, rotation or not`() {
            assertEquals(ResumePlan(4, 3), StartModule.resumePlanFor(StartModule.PHASE_CAREER, 4, null))
            assertEquals(ResumePlan(1, 0), StartModule.resumePlanFor(StartModule.PHASE_CAREER, 1, null))
        }

        @Test
        fun `a halt on the last run resumes that run instead of finding nothing to do`() {
            val plan = StartModule.resumePlanFor(StartModule.PHASE_CAREER, 6, 5)
            assertEquals(6, plan.startFromRun)
            assertTrue(plan.startFromRun <= 6, "run 6 is still played")
        }

        @Test
        fun `after a launch boundary the next run starts`() {
            assertEquals(ResumePlan(5, 4), StartModule.resumePlanFor(StartModule.PHASE_LAUNCHING, 4, null))
            assertEquals(7, StartModule.resumePlanFor(StartModule.PHASE_LAUNCHING, 6, 6).startFromRun, "past the end: nothing to resume")
        }

        @Test
        fun `a saved count is trusted up to what the saved position proves`() {
            assertEquals(1, StartModule.resumePlanFor(StartModule.PHASE_CAREER, 4, 1).priorCompletedRuns, "errored runs before it are not done")
            assertEquals(3, StartModule.resumePlanFor(StartModule.PHASE_CAREER, 4, 9).priorCompletedRuns, "never more than the runs before it")
            assertEquals(0, StartModule.resumePlanFor(StartModule.PHASE_CAREER, 4, -2).priorCompletedRuns)
            assertEquals(4, StartModule.resumePlanFor(StartModule.PHASE_LAUNCHING, 4, 4).priorCompletedRuns)
            assertEquals(3, StartModule.resumePlanFor(StartModule.PHASE_CAREER, 4, null).priorCompletedRuns, "an older saved state without a count")
        }
    }

    @Nested
    @DisplayName("the run loop's wiring")
    inner class Wiring {
        private val startModule by lazy { source("android/app/src/main/java/com/steve1316/uma_android_automation/StartModule.kt") }
        private val loop by lazy {
            val start = startModule.indexOf("for (i in startFromRun..totalRuns) {")
            assertTrue(start >= 0)
            startModule.substring(start, startModule.indexOf("ledger.completedRuns = completedRuns\n                ledger.haltRun = queueHaltRun", start))
        }

        @Test
        fun `launching is saved only after a finished career`() {
            // Only where no career of the saved run is in the slot.
            assertEquals(6, Regex("phase = PHASE_LAUNCHING").findAll(startModule).count(), "the launch boundary, a skipped run, a run that could not start, a pre-career navigation halt, a duplicate-resolver pending halt, and a stopped launch")
            val leave = startModule.substringAfter("private fun leaveSkippedRun(").substringBefore("\n    }\n")
            assertTrue(leave.contains("saveQueueState(context, active = true, currentRun = run, totalRuns = totalRuns, phase = PHASE_LAUNCHING, completedRuns = completedRuns)"))
            val notStarted = loop.substringAfter("if (unplayable == UnplayableRunStep.HALT && launchStop != null) {").substringBefore("// Evaluate the result.")
            assertTrue(notStarted.contains("saveQueueState(context, active = true, currentRun = i - 1, totalRuns = totalRuns, phase = PHASE_LAUNCHING, completedRuns = completedRuns)"))
            val gate = loop.indexOf("val runFinished = effectiveResult.code == TaskResultCode.TASK_RESULT_COMPLETE\n                        var careerFinished = completedCareerForScenario(effectiveResult.code, runScenario)\n                        var careerInSlot = runLeftCareerInFlight(effectiveResult, enteredWithCareerInFlight)\n                        if (runFinished || advancesQueuePhaseOnSkip(effectiveResult.code, careerInSlot)) {")
            val save = loop.indexOf("saveQueueState(context, active = true, currentRun = i, totalRuns = totalRuns, phase = PHASE_LAUNCHING, completedRuns = completedRuns)", gate)
            assertTrue(gate in 0 until save, "gate $gate, save $save")
            assertTrue(loop.substring(gate, save).contains("shouldPersistLaunchingPhase("), "career-end credit persistence must gate the PHASE_LAUNCHING save")
            assertTrue(loop.substring(gate, save).count { it == '\n' } <= 8, "the save stays directly inside the finished-run and credit gate")
        }

        @Test
        fun `no navigation claims an unfinished career is finished`() {
            assertFalse(startModule.contains("previousCareerComplete = true"))
            assertTrue(loop.contains("navigateWithDeadline(nextReuse, previousCareerComplete = careerFinished, careerInFlight = careerInSlot)"))
        }

        @Test
        fun `the retry plays the same run once, before the run is recorded`() {
            val decide = loop.indexOf("decideRunRetry(")
            val block = loop.indexOf("if (retried) {")
            val again = loop.indexOf("result = runSingleGame()", block)
            val effective = loop.indexOf("val effectiveResult =")
            val record = loop.indexOf("recordRun(ledger, i, runStartedAt, careerEndSeqBeforeRun, effectiveResult.code, retried)")
            assertTrue(decide in 0 until block && block < again && again < effective && effective < record, "decide $decide, block $block, again $again, effective $effective, record $record")
            assertEquals(2, Regex("runSingleGame\\(\\)").findAll(loop).count(), "one first attempt and one retry, no loop")
            val retryBlock = loop.substring(block, again)
            for (forbidden in listOf("saveQueueState(", "applyRotationForRun(", "navigateWithDeadline(", "completedRuns")) assertFalse(retryBlock.contains(forbidden), forbidden)
            assertTrue(retryBlock.contains("runRetriesLeft--"))
            assertTrue(retryBlock.contains("CareerFinalizeGate.beginCareer("), "the re-entered career gets its own finalize identity")
            assertTrue(retryBlock.contains("val seqBeforeRetry = lastCareerEndSeq") && retryBlock.contains("careerEndSeqBeforeRun = seqBeforeRetry"), "retry baseline advances past first-attempt career-end outcome during duplicate check")
            assertTrue(retryBlock.contains("currentRunCareerEndKey = null"), "retry clears first-attempt career-end key before rerunning")
            assertTrue(loop.contains("resolveRetryCareerEndState("), "retry restores attempt 1 stash and key when the retry writes none")
            val attempt1Key = com.steve1316.uma_android_automation.bot.CareerEndKey("Oguri Cap", "Grandmasters", 120_000, 1_000L)
            val attempt1Stash = CareerEndStash(seq = 5L, trainee = "Oguri_Cap", scenario = "Grandmasters", outcome = "COMPLETE", turn = 78, traineeName = "Oguri Cap", result = null)
            val (keptSeq, keptKey) =
                StartModule.resolveRetryCareerEndState(
                    seqBeforeAttempt1 = 4L,
                    seqBeforeRetry = 5L,
                    seqAfterRetry = 5L,
                    keyBeforeRetry = attempt1Key,
                    keyAfterRetry = null,
                )
            assertEquals(4L, keptSeq, "retry that wrote no new career end keeps attempt 1's baseline so attempt 1's outcome is not dropped")
            assertEquals(attempt1Key, keptKey, "retry that wrote no new career end keeps attempt 1's key for credit")
            assertEquals(attempt1Stash, careerEndForRun(seqBeforeRun = keptSeq, stash = attempt1Stash))

            val attempt2Key = com.steve1316.uma_android_automation.bot.CareerEndKey("Oguri Cap", "Grandmasters", 130_000, 2_000L)
            val (replacedSeq, replacedKey) =
                StartModule.resolveRetryCareerEndState(
                    seqBeforeAttempt1 = 4L,
                    seqBeforeRetry = 5L,
                    seqAfterRetry = 6L,
                    keyBeforeRetry = attempt1Key,
                    keyAfterRetry = attempt2Key,
                )
            assertEquals(5L, replacedSeq, "retry that writes its own career end advances baseline past attempt 1")
            assertEquals(attempt2Key, replacedKey)
            val attempt2Stash = attempt1Stash.copy(seq = 6L, outcome = "COMPLETE", turn = 78, result = null)
            assertEquals(attempt2Stash, careerEndForRun(seqBeforeRun = replacedSeq, stash = attempt2Stash), "retry that finishes its own career still records attempt 2's outcome")
        }

        @Test
        fun `the retry decision reads the live flags`() {
            val call = loop.substring(loop.indexOf("decideRunRetry("), loop.indexOf("if (retried) {"))
            for (arg in listOf(
                "resultCode = result.code",
                "enableRunQueue = enableRunQueue",
                "diagnostic = debugDiagnosticArmed",
                "queueStopRequested = queueStopRequested",
                "skipRequested = queueSkipRequested",
                "botRunning = BotService.isRunning",
                "gameRecoveryFailed = gameRecoveryFailed",
                "accessibilityHalt = effectiveAccessibilityHaltKey(accessibilityHaltKey, result) != null",
                "loadingStalled = gameLoadingStalled",
                "retriesLeft = runRetriesLeft",
            )) {
                assertTrue(call.contains(arg), arg)
            }
            assertTrue(startModule.contains("var runRetriesLeft = RUN_RETRY_BUDGET\n                for (i in startFromRun..totalRuns) {"))
        }

        @Test
        fun `only a finished career is counted`() {
            assertEquals(2, Regex("completedRuns\\+\\+").findAll(loop).count())
            assertTrue(loop.substringAfter("if (lastRunFinishedOnResume) {").substringBefore("break").contains("completedRuns++"), "a credited last run, once its career is back at Home")
            assertTrue(loop.contains("TaskResultCode.TASK_RESULT_COMPLETE -> {\n                            completedRuns++"))
        }

        @Test
        fun `every saved position carries the count, and a resume reads it back`() {
            assertTrue(loop.contains("saveQueueState(context, active = true, currentRun = i, totalRuns = totalRuns, phase = PHASE_CAREER, completedRuns = completedRuns)"))
            assertTrue(startModule.contains("QueueState(active, currentRun, totalRuns, ageMs, phase, raw[\"completedRuns\"]?.toIntOrNull(), raw[\"rotationOffset\"]?.toIntOrNull() ?: 0, identity)"))
            assertTrue(startModule.contains("val plan = resumePlanFor(saved.phase, saved.currentRun, saved.completedRuns)"))
            assertTrue(startModule.contains("val next = plan.startFromRun"))
            assertFalse(startModule.contains("rotation.enabled && saved.phase"), "the resume no longer depends on rotation")
        }

        @Test
        fun `a game frozen on loading pauses the queue at this run, before the next trainee or any navigation`() {
            val pause = loop.indexOf("if (gameLoadingStalled) {")
            assertTrue(pause >= 0)
            assertTrue(pause < loop.indexOf("if (stopOnError) {"), "ahead of stopOnError, so the queue pauses whatever it says")
            val branch = loop.substring(pause, loop.indexOf("if (stopOnError) {", pause))
            assertTrue(branch.trimEnd().endsWith("\n" + " ".repeat(32) + "break\n" + " ".repeat(28) + "}"), "the pause leaves the loop itself, whatever Stop Queue on Error says")
            for (fact in listOf("ledger.haltEnd = SessionEnd.RUN_HALTED", "ledger.reasonKey = \"GAME_LOADING_STALLED\"", "queueHaltRun = i")) assertTrue(branch.contains(fact), fact)
            for (forbidden in listOf("saveQueueState(", "clearQueueState(", "applyRotationForRun(", "runSingleGame(", "navigateWithDeadline(")) assertFalse(branch.contains(forbidden), forbidden)
            assertTrue(loop.indexOf("// Error, timeout, connection error, etc.") in 0 until pause, "inside the error branch")
            assertTrue(pause < loop.indexOf("decidePostCareerAction("), "before the post-career decision")
            assertTrue(pause < loop.indexOf("applyRotationForRun(rotation, i + 1, reuseLastLaunchSetup)"), "before run i + 1's rotation snapshot")
            val runStartSave = loop.indexOf("saveQueueState(context, active = true, currentRun = i, totalRuns = totalRuns, phase = PHASE_CAREER, completedRuns = completedRuns)")
            assertTrue(runStartSave in 0 until pause, "the record saved as run i started stays")
        }

        @Test
        fun `only the loading wait's own give-up marks a run frozen on loading, and each run starts clear`() {
            val run = startModule.substring(startModule.indexOf("private fun runSingleGame("), startModule.indexOf("botThread.start()"))
            assertTrue(run.indexOf("gameLoadingStalled = false") in 0 until run.indexOf("Thread {"))
            val main = "android/app/src/main/java/com/steve1316/uma_android_automation"
            val game = source("$main/bot/Game.kt")
            val wait = game.substring(game.indexOf("fun waitForLoading()"), game.indexOf("private fun handleLoadingErrorDialog("))
            assertTrue(wait.contains("onGiveUp = { reason ->\n                StartModule.gameLoadingStalled = true\n"), wait)
            var dir: File? = File(System.getProperty("user.dir") ?: ".").absoluteFile
            while (dir != null && !File(dir, main).isDirectory) dir = dir.parentFile
            val setters = File(dir, main).walk().filter { it.extension == "kt" }.sumOf { Regex("gameLoadingStalled = true").findAll(it.readText()).count() }
            assertEquals(1, setters, "the connection-dialog budget's give-up keeps today's replay")
            assertFalse(source("$main/bot/DialogHandler.kt").contains("gameLoadingStalled"))
        }

        @Test
        fun `a halt after an unfinished career says the career is still in the slot`() {
            assertEquals(1, Regex("queueHaltCareerInFlight = careerInSlot").findAll(loop).count(), "the missing-snapshot halt")
            assertTrue(loop.contains("queueHaltCareerInFlight = navigationLeftCareer(careerInSlot || navResult.careerResumed, navResult)"), "the navigation halt")
        }

        @Test
        fun `pre-start error halt and continue paths read careerStarted instead of assuming a career in flight`() {
            val preStartError = TaskResult.Error(TaskResultCode.TASK_RESULT_UNHANDLED_EXCEPTION, "pre-start crash", careerStarted = false)
            val midCareerError = TaskResult.Error(TaskResultCode.TASK_RESULT_UNHANDLED_EXCEPTION, "mid-career crash", careerStarted = true)
            val complete = TaskResult.Success(TaskResultCode.TASK_RESULT_COMPLETE, "done")
            val skipped = TaskResult.Success(TaskResultCode.TASK_RESULT_SKIPPED_BY_QUEUE, "skipped")

            assertFalse(StartModule.runLeftCareerInFlight(preStartError, enteredWithCareerInFlight = false), "fresh pre-start error leaves no career in flight")
            assertTrue(StartModule.runLeftCareerInFlight(preStartError, enteredWithCareerInFlight = true), "re-entered run error still has the earlier career in flight")
            assertTrue(StartModule.runLeftCareerInFlight(midCareerError, enteredWithCareerInFlight = false), "mid-career error leaves the started career in flight")
            assertFalse(StartModule.runLeftCareerInFlight(complete, enteredWithCareerInFlight = true), "completed career clears the slot")
            assertTrue(StartModule.runLeftCareerInFlight(skipped, enteredWithCareerInFlight = false), "mid-run skip keeps the career in flight")

            // A fresh queue started mid-career confirms a career on run 1 (coldStartConfirmedCareer);
            // if run 1 fails before career attachment, both halt and continue must treat it as in flight,
            // while later runs do not inherit run 1's cold-start flag.
            val run1ColdStartEntered =
                StartModule.runEnteredWithCareerInFlight(
                    runCareerInFlight = false,
                    runIndex = 1,
                    startFromRun = 1,
                    coldStartConfirmedCareer = true,
                )
            assertTrue(run1ColdStartEntered, "run 1 with coldStartConfirmedCareer entered with a career in flight")
            assertTrue(StartModule.runLeftCareerInFlight(preStartError, run1ColdStartEntered), "run 1 pre-start error still leaves the cold-start career in flight")
            val run2AfterColdStart =
                StartModule.runEnteredWithCareerInFlight(
                    runCareerInFlight = false,
                    runIndex = 2,
                    startFromRun = 1,
                    coldStartConfirmedCareer = true,
                )
            assertFalse(run2AfterColdStart, "run 2 must not inherit run 1's coldStartConfirmedCareer")
            assertFalse(StartModule.runLeftCareerInFlight(preStartError, run2AfterColdStart), "run 2 pre-start error leaves no career in flight")
            assertFalse(
                StartModule.runEnteredWithCareerInFlight(
                    runCareerInFlight = false,
                    runIndex = 1,
                    startFromRun = 1,
                    coldStartConfirmedCareer = false,
                ),
            )

            // Halt path (stopOnError and gameLoadingStalled): must use enteredWithCareerInFlight, never bare true.
            assertTrue(loop.contains("val enteredWithCareerInFlight = runEnteredWithCareerInFlight(runCareerInFlight, i, startFromRun, coldStartConfirmedCareer)"))
            val loadingBranch = loop.substringAfter("if (gameLoadingStalled) {").substringBefore("if (stopOnError) {")
            assertTrue(loadingBranch.contains("queueHaltCareerInFlight = runLeftCareerInFlight(effectiveResult, enteredWithCareerInFlight)"), "gameLoadingStalled must read enteredWithCareerInFlight")
            val stopOnErrorBranch = loop.substringAfter("if (stopOnError) {").substringBefore("} else {")
            assertTrue(stopOnErrorBranch.contains("queueHaltCareerInFlight = runLeftCareerInFlight(effectiveResult, enteredWithCareerInFlight)"), "stopOnError halt must read enteredWithCareerInFlight")
            assertFalse(stopOnErrorBranch.contains("queueHaltCareerInFlight = true"))

            // Continue path (stopOnError = false): a mid-career error leaving a career in the single slot
            // must pause the queue at PHASE_CAREER(i) rather than advance to i + 1, overwrite rotation
            // settings, or strand a misc daily inside the open career. Pre-start / misc errors and
            // single-run mode continue normally.
            val midCareerTimeout = TaskResult.Error(TaskResultCode.TASK_RESULT_TIMED_OUT, "timed out", careerStarted = true)
            val preStartOrMiscError = TaskResult.Error(TaskResultCode.TASK_RESULT_UNHANDLED_EXCEPTION, "misc failed", careerStarted = false)
            assertTrue(
                StartModule.haltsQueueForInFlightCareerError(enableRunQueue = true, result = midCareerTimeout, enteredWithCareerInFlight = false, scenario = "URA Finale"),
                "queued mid-career error must pause instead of advancing to i + 1 on the same open career",
            )
            assertTrue(
                StartModule.haltsQueueForInFlightCareerError(enableRunQueue = true, result = preStartOrMiscError, enteredWithCareerInFlight = true, scenario = "Grandmasters"),
                "queued error while a prior career remained in flight must pause instead of advancing",
            )
            assertFalse(
                StartModule.haltsQueueForInFlightCareerError(enableRunQueue = true, result = preStartOrMiscError, enteredWithCareerInFlight = false, scenario = "URA Finale"),
                "queued pre-start error with empty career slot still honors stopOnError = false",
            )
            for (miscScenario in listOf("Daily Races", "Team Trials")) {
                assertFalse(
                    StartModule.haltsQueueForInFlightCareerError(enableRunQueue = true, result = preStartOrMiscError, enteredWithCareerInFlight = true, scenario = miscScenario),
                    "resumed $miscScenario daily task must never pause as an unfinished career",
                )
                assertFalse(
                    StartModule.haltsQueueForInFlightCareerError(enableRunQueue = true, result = midCareerTimeout, enteredWithCareerInFlight = true, scenario = miscScenario),
                    "$miscScenario never owns the career slot even if a resumed PHASE_CAREER flag was set",
                )
            }
            assertFalse(
                StartModule.haltsQueueForInFlightCareerError(enableRunQueue = false, result = midCareerTimeout, enteredWithCareerInFlight = true, scenario = "URA Finale"),
                "single-run mode does not emit a queue halt",
            )
            val continueBranch = loop.substringAfter("if (stopOnError) {").substringAfter("} else {").substringBefore("if (unplayable == UnplayableRunStep.SKIP)")
            assertTrue(
                continueBranch.contains("if (haltsQueueForInFlightCareerError(enableRunQueue, effectiveResult, enteredWithCareerInFlight, runScenario))"),
                "stopOnError=false branch must pass runScenario to haltsQueueForInFlightCareerError",
            )
            assertTrue(continueBranch.contains("ledger.haltEnd = SessionEnd.RUN_HALTED"))

            // Resumed daily tasks and pre-career setup screens must clear resumeReEntersCareer so a
            // saved PHASE_CAREER record from a daily task or pre-start interruption does not mark
            // the slot occupied or block pre-career error handling.
            for (setup in listOf(
                CareerLaunchNavigator.LaunchScreenState.SCENARIO_SELECT,
                CareerLaunchNavigator.LaunchScreenState.TRAINEE_SELECT_SCREEN,
                CareerLaunchNavigator.LaunchScreenState.LEGACY_SELECT_SCREEN,
                CareerLaunchNavigator.LaunchScreenState.SUPPORT_DECK_SCREEN,
                CareerLaunchNavigator.LaunchScreenState.PRE_RUN_CONFIRMATION,
                CareerLaunchNavigator.LaunchScreenState.TP_RESTORE_DIALOG,
                CareerLaunchNavigator.LaunchScreenState.RECOVER_TP_QUANTITY,
            )) {
                assertTrue(CareerLaunchNavigator.isPreCareerSetupState(setup), "$setup proves no career is in the slot")
            }
            for (nonSetup in listOf(
                null,
                CareerLaunchNavigator.LaunchScreenState.HOME_SCREEN,
                CareerLaunchNavigator.LaunchScreenState.TITLE_SCREEN,
                CareerLaunchNavigator.LaunchScreenState.UNKNOWN,
                CareerLaunchNavigator.LaunchScreenState.GAME_LOADING,
                CareerLaunchNavigator.LaunchScreenState.ACTIVE_TRAINING_MENU,
            )) {
                assertFalse(CareerLaunchNavigator.isPreCareerSetupState(nonSetup), "$nonSetup must not clear resumeReEntersCareer")
            }
            assertTrue(
                startModule.contains("if (isMiscMode) resumeReEntersCareer = false"),
                "resumed daily tasks clear resumeReEntersCareer before entering the loop",
            )
            assertTrue(
                startModule.contains("if (CareerLaunchNavigator.isPreCareerSetupState(coldStartNavigator.lastHomeProbeState)) resumeReEntersCareer = false"),
                "resuming on a pre-career setup screen clears resumeReEntersCareer",
            )

            // Continue path (stopOnError = false -> LAUNCH_NEXT): previousRunLeftCareer and between-run nav use careerInSlot.
            val launchNext = loop.substringAfter("if (postCareerAction == PostCareerAction.LAUNCH_NEXT) {")
            assertTrue(launchNext.contains("var careerInSlot = runLeftCareerInFlight(effectiveResult, enteredWithCareerInFlight)"))
            assertTrue(launchNext.contains("previousRunLeftCareer = careerInSlot"))
            assertTrue(launchNext.contains("navigateWithDeadline(nextReuse, previousCareerComplete = careerFinished, careerInFlight = careerInSlot)"))
        }

        @Test
        fun `coldStartConfirmedCareer also feeds Game input, retry, navigationFailedBeforeCareer, and stopEndedRunLaunch`() {
            val navError = TaskResult.Error(TaskResultCode.TASK_RESULT_QUEUE_NAVIGATION_FAILED, "navigation failed", careerStarted = false)

            // Run 1 with coldStartConfirmedCareer enters with a career in flight:
            // Game gets careerInFlight=true, retry stays in-flight even after a pre-start error,
            // and neither navigationFailedBeforeCareer nor stopEndedRunLaunch treats it as pre-career.
            val run1InFlight =
                StartModule.runEnteredWithCareerInFlight(
                    runCareerInFlight = false,
                    runIndex = 1,
                    startFromRun = 1,
                    coldStartConfirmedCareer = true,
                )
            assertTrue(run1InFlight, "Game input nextRunCareerInFlight must be true on run 1 when coldStartConfirmedCareer is true")
            val run1RetryInFlight = StartModule.retryCareerInFlight(runReEntersCareer = run1InFlight, firstAttemptCareerStarted = false)
            assertTrue(run1RetryInFlight, "retry must stay in-flight on run 1 when coldStartConfirmedCareer is true")
            assertFalse(
                StartModule.navigationFailedBeforeCareer(navError, run1RetryInFlight),
                "navigationFailedBeforeCareer must not fire on run 1 when coldStartConfirmedCareer confirmed a career",
            )
            assertFalse(
                StartModule.stopEndedRunLaunch(navError, run1RetryInFlight),
                "stopEndedRunLaunch must keep the in-flight career on run 1 when coldStartConfirmedCareer confirmed a career",
            )

            // Run 2 does not inherit run 1's coldStartConfirmedCareer: a fresh pre-start nav error still halts/stops cleanly.
            val run2InFlight =
                StartModule.runEnteredWithCareerInFlight(
                    runCareerInFlight = false,
                    runIndex = 2,
                    startFromRun = 1,
                    coldStartConfirmedCareer = true,
                )
            assertFalse(run2InFlight, "run 2 must not inherit coldStartConfirmedCareer")
            val run2RetryInFlight = StartModule.retryCareerInFlight(runReEntersCareer = run2InFlight, firstAttemptCareerStarted = false)
            assertFalse(run2RetryInFlight)
            assertTrue(StartModule.navigationFailedBeforeCareer(navError, run2RetryInFlight))
            assertTrue(StartModule.stopEndedRunLaunch(navError, run2RetryInFlight))

            // Wiring: runReEntersCareer itself passes through runEnteredWithCareerInFlight before feeding
            // nextRunCareerInFlight (Game input), runCareerInFlight (retry), navigationFailedBeforeCareer, and stopEndedRunLaunch.
            val entryIdx = loop.indexOf("val runReEntersCareer =\n                        runEnteredWithCareerInFlight(")
            val gameInputIdx = loop.indexOf("nextRunCareerInFlight = runReEntersCareer")
            val retryIdx = loop.indexOf("runCareerInFlight = retryCareerInFlight(runCareerInFlight, firstAttemptCareerStarted)")
            val navFailIdx = loop.indexOf("navigationFailedBeforeCareer(effectiveResult, runCareerInFlight)")
            val stopLaunchIdx = loop.indexOf("stopEndedRunLaunch(result, runCareerInFlight)")
            assertTrue(entryIdx in 0 until gameInputIdx, "runReEntersCareer must include coldStartConfirmedCareer before Game input")
            assertTrue(gameInputIdx < retryIdx && retryIdx < navFailIdx && navFailIdx < stopLaunchIdx)
        }

        @Test
        fun `cold start only sets coldStartConfirmedCareer on a positive career signal, never on setup or unknown screens`() {
            // Setup, lobby, dialog, and unknown screens must NOT confirm an open career.
            val nonCareerStates =
                listOf(
                    null,
                    CareerLaunchNavigator.LaunchScreenState.HOME_SCREEN,
                    CareerLaunchNavigator.LaunchScreenState.TITLE_SCREEN,
                    CareerLaunchNavigator.LaunchScreenState.SCENARIO_SELECT,
                    CareerLaunchNavigator.LaunchScreenState.TRAINEE_SELECT_SCREEN,
                    CareerLaunchNavigator.LaunchScreenState.LEGACY_SELECT_SCREEN,
                    CareerLaunchNavigator.LaunchScreenState.SUPPORT_DECK_SCREEN,
                    CareerLaunchNavigator.LaunchScreenState.PRE_RUN_CONFIRMATION,
                    CareerLaunchNavigator.LaunchScreenState.CINEMATIC_INTRO,
                    CareerLaunchNavigator.LaunchScreenState.TP_RESTORE_DIALOG,
                    CareerLaunchNavigator.LaunchScreenState.RECOVER_TP_QUANTITY,
                    CareerLaunchNavigator.LaunchScreenState.VETERAN_UMAMUSUME_MAX,
                    CareerLaunchNavigator.LaunchScreenState.POST_RUN_RESULTS,
                    CareerLaunchNavigator.LaunchScreenState.DIALOG_HANDLED,
                    CareerLaunchNavigator.LaunchScreenState.UNKNOWN,
                )
            for (state in nonCareerStates) {
                assertFalse(
                    CareerLaunchNavigator.isPositiveCareerSignalState(state),
                    "$state is not a positive career signal",
                )
            }
            assertFalse(
                CareerLaunchNavigator.isPositiveCareerSignalState(
                    CareerLaunchNavigator.LaunchScreenState.QUICK_MODE_PROMPT,
                    quickModeDialogVisible = true,
                ),
                "Quick Mode Settings dialog during launch must stay in launch mode",
            )

            // Positive career signals: training menu, training selection, career-end screens, Continue Career, in-career pill.
            val positiveStates =
                listOf(
                    CareerLaunchNavigator.LaunchScreenState.ACTIVE_TRAINING_MENU,
                    CareerLaunchNavigator.LaunchScreenState.TRAINING_SELECTION_SCREEN,
                    CareerLaunchNavigator.LaunchScreenState.MID_CAREER_SKILL_SCREEN,
                    CareerLaunchNavigator.LaunchScreenState.CAREER_SUMMARY,
                    CareerLaunchNavigator.LaunchScreenState.CAREER_END_SKILL_SCREEN,
                    CareerLaunchNavigator.LaunchScreenState.COMPLETE_CAREER_CONFIRMATION,
                    CareerLaunchNavigator.LaunchScreenState.CAREER_COMPLETE_DIALOG,
                    CareerLaunchNavigator.LaunchScreenState.CONTINUE_CAREER_DIALOG,
                    CareerLaunchNavigator.LaunchScreenState.SPARKS_SCREEN,
                    CareerLaunchNavigator.LaunchScreenState.TAP_TO_CONTINUE,
                )
            for (state in positiveStates) {
                assertTrue(
                    CareerLaunchNavigator.isPositiveCareerSignalState(state),
                    "$state is a positive career signal",
                )
            }
            assertTrue(
                CareerLaunchNavigator.isPositiveCareerSignalState(
                    CareerLaunchNavigator.LaunchScreenState.QUICK_MODE_PROMPT,
                    quickModeDialogVisible = false,
                ),
                "bare in-career Skip pill without Quick Mode dialog is a positive career signal",
            )

            // Restarting on the Support Deck screen keeps run 1 in launch mode: Quick Mode prompt is NOT
            // misclassified as TAP_TO_CONTINUE, and a failure before Start Career halts with run 1 pending.
            val supportDeckConfirmed =
                CareerLaunchNavigator.isPositiveCareerSignalState(CareerLaunchNavigator.LaunchScreenState.SUPPORT_DECK_SCREEN)
            val run1InFlight =
                StartModule.runEnteredWithCareerInFlight(
                    runCareerInFlight = false,
                    runIndex = 1,
                    startFromRun = 1,
                    coldStartConfirmedCareer = supportDeckConfirmed,
                )
            assertFalse(run1InFlight, "restarting on Support Deck must launch run 1 in launch mode")
            assertTrue(
                com.steve1316.uma_android_automation.utils.isLaunchQuickModePrompt(
                    resumingInProgressCareer = run1InFlight,
                    skipToggleAlreadyDone = false,
                    previousCareerScreensAhead = false,
                ),
                "launch Quick Mode prompt stays reachable when restarting from Support Deck",
            )
            val preStartFailure = TaskResult.Error(TaskResultCode.TASK_RESULT_QUEUE_NAVIGATION_FAILED, "deck validation failed", careerStarted = false)
            assertTrue(
                StartModule.navigationFailedBeforeCareer(preStartFailure, run1InFlight),
                "failure before Start Career after Support Deck restart must halt with run 1 pending",
            )

            // Wiring: StartModule's non-Home cold-start branch assigns coldStartConfirmedCareer strictly
            // from isPositiveCareerSignalState(...) with no unconditional `true ||` bypass.
            val nonHomeBranch =
                startModule
                    .substringAfter("} else if (coldStartNavigator != null) {")
                    .substringBefore("}")
            val nonHomeCode =
                nonHomeBranch
                    .lines()
                    .map { it.substringBefore("//").trim() }
                    .filter { it.isNotEmpty() }
                    .joinToString(" ")
                    .replace(Regex("""\s+"""), " ")
                    .replace("( ", "(")
                    .replace(", )", ")")
                    .replace(" )", ")")
            assertEquals(
                "coldStartConfirmedCareer = CareerLaunchNavigator.isPositiveCareerSignalState(coldStartNavigator.lastHomeProbeState, coldStartNavigator.lastHomeProbeQuickModeDialog) if (CareerLaunchNavigator.isPreCareerSetupState(coldStartNavigator.lastHomeProbeState)) resumeReEntersCareer = false",
                nonHomeCode,
                "cold-start non-Home branch must assign coldStartConfirmedCareer strictly from isPositiveCareerSignalState and clear resumeReEntersCareer only on pre-career setup screens",
            )
            assertTrue(
                startModule.contains("coldStartConfirmedCareer = navResult.careerLaunched || navResult.careerResumed"),
                "cold-start Home launch confirms career only when a career launched or resumed",
            )
            val navSrc = source("android/app/src/main/java/com/steve1316/uma_android_automation/CareerLaunchNavigator.kt")
            val detectCall = "val state = detectScreenState(deepHomeProbe = true, allowSharedRaceControls = false)"
            val homeProbeAfterDetect =
                navSrc
                    .substringAfter("fun isOnHomeScreen(): Boolean {", missingDelimiterValue = "")
                    .substringBefore("fun navigate(", missingDelimiterValue = "")
                    .substringAfter(detectCall, missingDelimiterValue = "")
            assertTrue(
                homeProbeAfterDetect.isNotEmpty(),
                "isOnHomeScreen must call $detectCall",
            )
            val quickModeAssignIdx = homeProbeAfterDetect.indexOf("lastHomeProbeQuickModeDialog =")
            val statePublishIdx = homeProbeAfterDetect.indexOf("lastHomeProbeState = state")
            assertTrue(
                quickModeAssignIdx in 0 until statePublishIdx,
                "isOnHomeScreen must assign computed lastHomeProbeQuickModeDialog after $detectCall and before publishing lastHomeProbeState",
            )
        }

        @Test
        fun `runEnteredWithCareerInFlight matches its full truth table`() {
            for (runCareerInFlight in listOf(false, true)) {
                for (onStartRun in listOf(false, true)) {
                    for (coldStartConfirmed in listOf(false, true)) {
                        val startFromRun = 2
                        val runIndex = if (onStartRun) startFromRun else startFromRun + 1
                        val expected = runCareerInFlight || (onStartRun && coldStartConfirmed)
                        assertEquals(
                            expected,
                            StartModule.runEnteredWithCareerInFlight(
                                runCareerInFlight = runCareerInFlight,
                                runIndex = runIndex,
                                startFromRun = startFromRun,
                                coldStartConfirmedCareer = coldStartConfirmed,
                            ),
                            "runCareerInFlight=$runCareerInFlight onStartRun=$onStartRun coldStartConfirmed=$coldStartConfirmed",
                        )
                    }
                }
            }
        }

        @Test
        fun `a saved queue can be resumed for a day`() {
            assertTrue(startModule.contains("private const val QUEUE_STATE_STALE_MS: Long = 24 * 60 * 60 * 1000L"))
        }

        @Test
        fun `every mid-career error returned by Task propagates game careerStartedInRun`() {
            val taskSource = source("android/app/src/main/java/com/steve1316/uma_android_automation/bot/Task.kt")
            val errorCalls = Regex("TaskResult\\.Error\\([\\s\\S]*?\\)").findAll(taskSource).map { it.value }.toList()
            assertEquals(4, errorCalls.size, "Task.kt should have 4 TaskResult.Error sites (timeout, persistent dialog, connection lost, watchdog/safety-net)")
            errorCalls.forEach { call ->
                assertTrue(
                    call.contains("careerStarted = game.careerStartedInRun"),
                    "Task.kt error result must carry careerStarted = game.careerStartedInRun so retries keep careerInFlight accurate:\n$call",
                )
            }
        }

        @Test
        fun `careerStartedInRun latches on training selection, launch navigation close, career attachment, and runSingleGame exits`() {
            val gameSource = source("android/app/src/main/java/com/steve1316/uma_android_automation/bot/Game.kt")
            val gameStart = gameSource.substringAfter("fun start(): TaskResult {")
            assertTrue(
                gameSource.contains("var careerStartedInRun: Boolean = careerInFlight || careerLaunched"),
                "Game.careerStartedInRun must initialize from careerInFlight || careerLaunched",
            )
            assertTrue(
                gameStart.contains("if (onTrainingSelection) careerStartedInRun = true"),
                "Game.start must latch careerStartedInRun when starting on Training selection",
            )
            val navClose = gameStart.substringAfter("close = {").substringBefore("navigator.close()")
            assertTrue(
                navClose.contains("if (navigator.careerStartTapped || navigator.careerResumed) careerStartedInRun = true"),
                "Game.start launch close hook must latch careerStartedInRun when navigator tapped Start Career or Resume",
            )
            val attachment = gameStart.substringAfter("// CAREER ATTACHMENT:").substringBefore("val taskResult: TaskResult = task.start(")
            assertTrue(
                attachment.contains("careerStartedInRun = true"),
                "Game.start career attachment boundary must latch careerStartedInRun before task.start()",
            )

            val runSingleGame = startModule.substringAfter("private fun runSingleGame(").substringBefore("private fun interruptibleWait(")
            assertTrue(
                runSingleGame.contains("var runCareerStarted = careerInFlight || careerLaunched"),
                "runSingleGame must initialize runCareerStarted from careerInFlight || careerLaunched",
            )
            val finallyBlock = runSingleGame.substringAfter("} finally {").substringBefore("} catch (e: Exception) {")
            assertTrue(
                finallyBlock.contains("if (entryPoint.careerStartedInRun) runCareerStarted = true"),
                "runSingleGame finally block must latch runCareerStarted from entryPoint.careerStartedInRun",
            )
            val catchBlock = runSingleGame.substringAfter("} catch (e: Exception) {").substringBefore("botThread.start()")
            assertTrue(
                catchBlock.contains("if (entryPoint?.careerStartedInRun == true) runCareerStarted = true") &&
                    catchBlock.contains("taskResult = resultForRunException(e, queueStopReason, runCareerStarted)"),
                "runSingleGame catch block must read entryPoint?.careerStartedInRun and pass runCareerStarted to resultForRunException",
            )
            val fallbackReturn = runSingleGame.substringAfter("return taskResult ?: TaskResult.Error(")
            assertTrue(
                fallbackReturn.contains("careerStarted = runCareerStarted"),
                "runSingleGame null-result fallback must propagate careerStarted = runCareerStarted",
            )
        }
    }

    private fun source(relative: String): String {
        var dir: File? = File(System.getProperty("user.dir") ?: ".").absoluteFile
        repeat(8) {
            if (File(dir, relative).isFile) return File(dir, relative).readText().replace("\r\n", "\n")
            dir = dir?.parentFile
        }
        throw AssertionError("$relative not found from the test working directory")
    }
}
