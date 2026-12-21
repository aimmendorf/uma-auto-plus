package com.steve1316.uma_android_automation

import com.steve1316.uma_android_automation.StartModule.Companion.PHASE_CAREER
import com.steve1316.uma_android_automation.StartModule.Companion.PHASE_LAUNCHING
import com.steve1316.uma_android_automation.StartModule.Companion.RotationConfig
import com.steve1316.uma_android_automation.bot.Game
import com.steve1316.uma_android_automation.bot.TaskResult
import com.steve1316.uma_android_automation.bot.TaskResultCode
import org.json.JSONArray
import org.json.JSONObject
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.fail
import java.io.File

/** A stopped or resumed queue plays the right slot and the right career, and every stop says why and what to do next. */
@DisplayName("Queue stop and resume")
class QueueStopResumeTest {
    private fun source(relative: String): String {
        var dir: File? = File(System.getProperty("user.dir") ?: ".").absoluteFile
        repeat(8) {
            if (File(dir, relative).isFile) return File(dir, relative).readText().replace("\r\n", "\n")
            dir = dir?.parentFile
        }
        throw AssertionError("$relative not found from the test working directory")
    }

    private val main = "android/app/src/main/java/com/steve1316/uma_android_automation"
    private val start by lazy { source("$main/StartModule.kt") }
    private val game by lazy { source("$main/bot/Game.kt") }
    private val navigator by lazy { source("$main/CareerLaunchNavigator.kt") }
    private val campaign by lazy { source("$main/bot/Campaign.kt") }

    private fun body(text: String, signature: String): String {
        val begin = text.indexOf(signature)
        assertTrue(begin >= 0, signature)
        val open = text.indexOf('{', text.indexOf(")", begin))
        var depth = 0
        for (i in open until text.length) {
            when (text[i]) {
                '{' -> depth++
                '}' -> if (--depth == 0) return text.substring(begin, i + 1)
            }
        }
        throw AssertionError("unbalanced: $signature")
    }

    private fun ledger(queueEnabled: Boolean, total: Int) =
        SessionLedger("stop", 1_000L, "9.9.9", 1).apply {
            this.queueEnabled = queueEnabled
            totalRuns = total
        }

    @Nested
    @DisplayName("a single run the bot stopped says why")
    inner class SingleRunBotStop {
        @Test
        fun `the writer gives a single run the bot's stop key when the run carried none`() {
            val writer = body(start, "private fun writeSessionReport(ledger: SessionLedger): QueueReport? {")
            assertTrue(writer.contains("if (verdict.end == SessionEnd.SINGLE_RUN_ENDED && facts.stopByBot && ledger.reasonKey.isEmpty()) ledger.reasonKey = queueStopKey.orEmpty()"))
        }

        @Test
        fun `a career from another scenario reads as that stop, with its fix`() {
            val l = ledger(queueEnabled = false, total = 1).apply { addRun(RunRecord(1, 0L, 0L, "TASK_RESULT_MANUALLY_STOPPED", null, null, null, null)) }
            val verdict = classifySessionEnd(l.facts(stopRequested = true, stopByBot = true, serviceRunning = true, queueStateActive = false))
            assertEquals(SessionEnd.SINGLE_RUN_ENDED, verdict.end)
            l.reasonKey = "CAREER_SCENARIO_MISMATCH"
            val text = queueReportText(l.report(verdict, 2_000L).toJson())
            assertEquals("Run stopped", text.title)
            assertEquals("The bot stopped the run: the career in the game is from a different scenario than this run's settings. The career is kept.", text.reason)
            assertTrue(text.nextAction!!.startsWith("Select a preset for that career's scenario on Home"))
        }

        @Test
        fun `the player's own stop of a single run keeps its plain words`() {
            val report = JSONObject().put("kind", "SINGLE_RUN_ENDED").put("totalRuns", 1).put("runs", JSONArray().put(JSONObject().put("run", 1).put("resultCode", "TASK_RESULT_MANUALLY_STOPPED")))
            assertEquals("The run was stopped.", queueReportText(report).reason)
        }
    }

    @Nested
    @DisplayName("a bot stop that kept the queue reports it as kept")
    inner class BotStopKeepsQueue {
        private val botStop = SessionEndFacts(queueEnabled = true, stopRequested = true, stopByBot = true)

        @Test
        fun `it is resumable exactly when the record survived`() {
            assertTrue(classifySessionEnd(botStop.copy(queueStateActive = true)).resumable)
            assertFalse(classifySessionEnd(botStop.copy(queueStateActive = false)).resumable, "the record went with the last career")
        }

        @Test
        fun `the continued queue's card keeps the runs before the stop`() {
            val l =
                ledger(queueEnabled = true, total = 5).apply {
                    completedRuns = 2
                    reasonKey = "TRAINEE_MISMATCH"
                    (1..2).forEach { addRun(RunRecord(it, 0L, 0L, "TASK_RESULT_COMPLETE", null, null, "COMPLETED", 75)) }
                    addRun(RunRecord(3, 0L, 0L, "TASK_RESULT_MANUALLY_STOPPED", null, null, null, null))
                }
            val report = l.report(classifySessionEnd(l.facts(stopRequested = true, stopByBot = true, serviceRunning = true, queueStateActive = true)), 2_000L).toJson()
            val earlier = earlierQueueFor(report, totalRuns = 5, startFromRun = 3) ?: fail("dropped as if the queue had been cleared")
            assertEquals(listOf(1, 2), (0 until earlier.getJSONArray("runs").length()).map { earlier.getJSONArray("runs").getJSONObject(it).getInt("run") })
            assertEquals("TRAINEE_MISMATCH", earlier.getJSONArray("stops").getJSONObject(0).getString("reasonKey"))
        }

        @Test
        fun `a kept queue reads as paused, and a stop whose fix starts over never says to continue it`() {
            val kept = JSONObject().put("kind", "STOPPED_BY_BOT").put("queueEnabled", true).put("totalRuns", 5).put("completedRuns", 2).put("runReached", 3).put("resumable", true)
            val data = queueReportText(JSONObject(kept.toString()).put("reasonKey", "DATA_DOWNLOAD_PROMPT"))
            assertEquals("Queue paused", data.title)
            assertTrue(data.nextAction!!.endsWith("within 24 hours, with Run Queue on and the same number of runs, to continue the queue."))
            val scenario = queueReportText(JSONObject(kept.toString()).put("reasonKey", "CAREER_SCENARIO_MISMATCH"))
            assertFalse(scenario.nextAction!!.contains("continue the queue"))
            val unproven = queueReportText(JSONObject(kept.toString()).put("reasonKey", "CAREER_SCENARIO_UNPROVEN"))
            assertTrue(unproven.reason.contains("did not show the markers its scenario expects"))
            assertFalse(unproven.nextAction!!.contains("continue the queue"))
            assertTrue(unproven.nextAction!!.contains("select a preset for it on Home, discarding any saved queue there,"), "the kept resume record is a saved queue on Home")
        }
    }

    @Nested
    @DisplayName("a resumed rotation keeps its resync")
    inner class ResyncOffset {
        private val now = 10_000_000L

        private fun record(vararg extra: Pair<String, String>) =
            mapOf("active" to "true", "currentRun" to "3", "totalRuns" to "6", "phase" to PHASE_CAREER, "timestamp" to (now - 60_000L).toString()) + extra

        @Test
        fun `the saved offset is read back, and a record saved before it reads as none`() {
            assertEquals(1, StartModule.queueStateFrom(record("rotationOffset" to "1"), now)!!.rotationOffset)
            assertEquals(0, StartModule.queueStateFrom(record(), now)!!.rotationOffset)
            assertEquals(0, StartModule.queueStateFrom(record("rotationOffset" to "x"), now)!!.rotationOffset)
        }

        @Test
        fun `with the saved offset the resumed run reloads the slot it was resynced onto`() {
            // A URA slot and a Grand Concert slot: the resync refuses a slot of another scenario, so a lost offset is never repaired.
            val rotation = RotationConfig(enabled = true, switchEvery = 1, inGameNames = listOf("Ura Trainee", "Concert Trainee"))
            val offset = rotation.resyncOffsetFor(run = 3, targetIndex = 1)
            val saved = StartModule.queueStateFrom(record("rotationOffset" to offset.toString()), now)!!
            assertEquals(1, rotation.indexForRun(saved.currentRun, saved.rotationOffset))
            assertEquals(0, rotation.indexForRun(saved.currentRun, 0), "the slot a lost offset reloads")
        }

        @Test
        fun `the offset is saved with every live record and at the resync, and restored before the first slot loads`() {
            assertTrue(body(start, "fun saveQueueState(").contains("writeQueueStateRows(db, active, currentRun, totalRuns, phase, completedRuns)"))
            assertTrue(body(start, "private fun writeQueueStateRows(").contains("writeQueueStateValueInDb(db, \"rotationOffset\", rotationCursorOffset.toString())"))
            val resync = body(start, "fun resyncRotationOntoCareer(context: Context, index: Int): Boolean {")
            assertTrue(resync.indexOf("setQueueStateValue(context, \"rotationOffset\", rotationCursorOffset.toString())") > resync.indexOf("rotationCursorOffset = rotation.resyncOffsetFor("))
            val reset = start.indexOf("                rotationCursorOffset = 0\n")
            val read = start.indexOf("resumedRotationOffset = saved.rotationOffset")
            val restore = start.indexOf("rotationCursorOffset = resumedRotationOffset")
            val firstSlot = start.indexOf("val r = applyRotationForRun(rotation, startFromRun, reuseLastLaunchSetup)")
            assertTrue(reset in 0 until read && read < restore && restore < firstSlot)
        }
    }

    @Nested
    @DisplayName("a stop inside a run's own launch")
    inner class OwnLaunchStop {
        private val launchError = TaskResult.Error(TaskResultCode.TASK_RESULT_QUEUE_NAVIGATION_FAILED, "Auto-navigation to training menu failed: stopped.")

        @Test
        fun `only a launch that had not re-entered a career counts`() {
            assertTrue(StartModule.stopEndedRunLaunch(launchError, careerInFlight = false))
            assertFalse(StartModule.stopEndedRunLaunch(launchError, careerInFlight = true), "a resumed career is in the slot")
            assertFalse(
                StartModule.stopEndedRunLaunch(launchError.copy(careerStarted = true), careerInFlight = false),
                "a player Stop after Start Career leaves that career in the slot",
            )
            assertFalse(StartModule.stopEndedRunLaunch(TaskResult.Success(TaskResultCode.TASK_RESULT_MANUALLY_STOPPED, "stopped"), careerInFlight = false), "a stop inside the career")
            assertFalse(StartModule.stopEndedRunLaunch(TaskResult.Error(TaskResultCode.TASK_RESULT_UNHANDLED_EXCEPTION, "boom"), careerInFlight = false))
        }

        @Test
        fun `the record points Start at that run's launch, never at a career in flight`() {
            val stop = start.substring(start.indexOf("TaskResultCode.TASK_RESULT_MANUALLY_STOPPED -> {"), start.indexOf("TaskResultCode.TASK_RESULT_COMPLETE -> {"))
            val own = stop.indexOf("if (enableRunQueue && stopEndedRunLaunch(result, runCareerInFlight)) {")
            assertTrue(own >= 0)
            val ownBranch = stop.substring(own, stop.indexOf("stopLeftCareer = runScenario", own))
            val save = ownBranch.indexOf("saveQueueState(context, active = true, currentRun = i - 1, totalRuns = totalRuns, phase = PHASE_LAUNCHING, completedRuns = completedRuns)")
            assertTrue(ownBranch.indexOf("runLaunchStopped = i > 1") in 0 until ownBranch.indexOf("if (runLaunchStopped) {"))
            assertTrue(save in ownBranch.indexOf("if (runLaunchStopped) {") until ownBranch.indexOf("clearQueueState(context)"), "run 1 has no launch boundary to save")
            assertFalse(ownBranch.contains("stopLeftCareer = "))
            assertTrue(
                start.contains(
                    "val runReEntersCareer =\n" +
                        "                        runEnteredWithCareerInFlight(\n" +
                        "                            (i == startFromRun && resumeReEntersCareer) || previousRunLeftCareer,\n" +
                        "                            i,\n" +
                        "                            startFromRun,\n" +
                        "                            coldStartConfirmedCareer,\n" +
                        "                        )\n" +
                        "                    nextRunCareerInFlight = runReEntersCareer",
                ),
            )
            // The saved launch boundary resumes the same run as a new launch.
            val plan = StartModule.resumePlanFor(PHASE_LAUNCHING, currentRun = 3, savedCompletedRuns = 3)
            assertEquals(4, plan.startFromRun)
            assertTrue(StartModule.keepsResumeRecordAfterStop(queueStopRequested = true, botStopReason = null, lastCareerFinished = false, stopLeftCareer = false, launchStopped = true))
        }
    }

    @Nested
    @DisplayName("a stop during the wait between runs")
    inner class WaitStop {
        @Test
        fun `keeps the saved run, which says where Start picks up`() {
            val abort = start.substring(start.indexOf("if (!interruptibleWait(delayBetweenRuns)) {"), start.indexOf("MessageLog.i(TAG, \"[QUEUE] Between-run wait aborted. Exiting queue.\")"))
            val keep = abort.indexOf("} else if (!isMiscQueue && navigationStoppedByPlayer(queueStopRequested, BotService.isRunning, queueStopReason, lastRunPostedException)) {")
            assertTrue(keep > abort.indexOf("ledger.haltEnd = SessionEnd.WAIT_INTERRUPTED"))
            assertTrue(abort.indexOf("stopLeftCareer = true") > keep)
            assertTrue(abort.indexOf("queueStopRequested = true") > keep, "an overlay Stop reads as the player's stop, as after a run")
            assertTrue(StartModule.keepsResumeRecordAfterStop(queueStopRequested = true, botStopReason = null, lastCareerFinished = false, stopLeftCareer = true))
            assertEquals(4, StartModule.resumePlanFor(PHASE_LAUNCHING, currentRun = 3, savedCompletedRuns = 3).startFromRun, "after a finished career: the next run plays the waiting one")
            assertEquals(3, StartModule.resumePlanFor(PHASE_CAREER, currentRun = 3, savedCompletedRuns = 2).startFromRun, "after an unfinished one: the same run carries it on")
        }
    }

    @Nested
    @DisplayName("the rotation's trainee check")
    inner class RotationCheckGate {
        @Test
        fun `runs only for a queue, which is the only session that applies a rotation slot`() {
            val verify = body(campaign, "private fun verifyRotationTrainee() {")
            val gate = "if (!SettingsHelper.getBooleanSetting(\"runQueue\", \"enableRunQueue\", true) || !SettingsHelper.getBooleanSetting(\"runQueue\", \"enableTraineeRotation\", false)) return"
            assertTrue(verify.indexOf(gate) in 0 until verify.indexOf("queueState\", \"currentTrainee\""))
            assertTrue(start.contains("if (enableRunQueue && rotation.enabled && startFromRun <= totalRuns && BotService.isRunning && !queueStopRequested) {"))
        }
    }

    @Nested
    @DisplayName("queue halt log and Discord text match the saved report")
    inner class QueueHaltReportBodyWords {
        private fun newLedger(
            haltEnd: SessionEnd,
            haltRun: Int,
            totalRuns: Int = 3,
            completedRuns: Int = 1,
            reasonKey: String = "",
            haltCareerInFlight: Boolean = true,
            breakpointDetail: String? = null,
        ): SessionLedger =
            SessionLedger("s-halt", 1_700_000_000_000L, "1.10.0", 42).apply {
                queueEnabled = true
                this.totalRuns = totalRuns
                startFromRun = 1
                this.completedRuns = completedRuns
                this.haltEnd = haltEnd
                this.haltRun = haltRun
                this.reasonKey = reasonKey
                this.haltCareerInFlight = haltCareerInFlight
                this.breakpointDetail = breakpointDetail
            }

        private fun assertMatchesSavedReport(
            ledger: SessionLedger,
            queueStateActive: Boolean = true,
            expectedSubstrings: List<String>,
            forbiddenSubstrings: List<String> = emptyList(),
        ) {
            val now = 1_700_000_005_000L
            val savedFacts = ledger.facts(stopRequested = false, stopByBot = false, serviceRunning = true, queueStateActive = queueStateActive)
            val savedBody = queueReportText(ledger.report(classifySessionEnd(savedFacts), now).toJson()).body
            val haltBody =
                StartModule.queueHaltReportBody(
                    ledger = ledger,
                    stopRequested = false,
                    stopByBot = false,
                    serviceRunning = true,
                    queueStateActive = queueStateActive,
                    now = now,
                )
            assertEquals(savedBody, haltBody, "halt body must equal the saved report body")

            val logLine = StartModule.formatQueueHaltLogLine(haltBody)
            assertEquals("[QUEUE] $savedBody", logLine, "log line must print the saved report body")

            val counts = StartModule.queueHaltCounts(ledger.haltRun, ledger.completedRuns, ledger.totalRuns)
            val discord = StartModule.formatQueueHaltDiscordAlert("12:00:00", counts.doneRuns, ledger.totalRuns, counts.unrun, "raw reason", haltBody)
            assertTrue(discord.contains("\n- $savedBody\n```"), "Discord alert must print the saved report body, got: $discord")

            for (needle in expectedSubstrings) {
                assertTrue(savedBody.contains(needle), "expected '$needle' in '$savedBody'")
            }
            for (needle in forbiddenSubstrings) {
                assertFalse(savedBody.contains(needle), "did not expect '$needle' in '$savedBody'")
            }
        }

        @Test
        fun `BREAKPOINT halt prints the saved report body with in-game finish instructions`() {
            assertMatchesSavedReport(
                newLedger(
                    haltEnd = SessionEnd.BREAKPOINT,
                    haltRun = 1,
                    completedRuns = 0,
                    breakpointDetail = "Mandatory race detected. Stopping bot...",
                ),
                expectedSubstrings = listOf("Mandatory race detected. Stopping bot...", "Finish that screen in the game"),
                forbiddenSubstrings = listOf("The career is kept"),
            )
        }

        @Test
        fun `GAME_UNRECOVERABLE halt prints the saved report body with close-game guidance`() {
            assertMatchesSavedReport(
                newLedger(
                    haltEnd = SessionEnd.GAME_UNRECOVERABLE,
                    haltRun = 2,
                    reasonKey = "GAME_UNRECOVERABLE",
                ),
                expectedSubstrings = listOf("Close the game fully", "press Start in UMA Auto+"),
                forbiddenSubstrings = listOf("The career is kept"),
            )
        }

        @Test
        fun `RUN_HALTED with CAREER_RUN_ERROR prints the saved report body without in-game abandon wording`() {
            assertMatchesSavedReport(
                newLedger(
                    haltEnd = SessionEnd.RUN_HALTED,
                    haltRun = 2,
                    reasonKey = "CAREER_RUN_ERROR",
                ),
                expectedSubstrings = listOf("The career is kept, and Start continues it.", "Press Start in UMA Auto+"),
                forbiddenSubstrings = listOf("in-game", "abandon"),
            )
        }

        @Test
        fun `RUN_HALTED with an accessibility key prints the saved report body with repair steps`() {
            assertMatchesSavedReport(
                newLedger(
                    haltEnd = SessionEnd.RUN_HALTED,
                    haltRun = 2,
                    reasonKey = "A11Y_INPUT_DEAD",
                ),
                expectedSubstrings = listOf("Restart MuMu or the device", "press Start in UMA Auto+"),
                forbiddenSubstrings = listOf("The career is kept"),
            )
            assertMatchesSavedReport(
                newLedger(
                    haltEnd = SessionEnd.RUN_HALTED,
                    haltRun = 2,
                    reasonKey = "A11Y_GRANT_MISSING",
                ),
                expectedSubstrings = listOf("Settings > Accessibility", "press Start in UMA Auto+"),
                forbiddenSubstrings = listOf("The career is kept"),
            )
        }

        @Test
        fun `NAVIGATION_FAILED_BETWEEN_RUNS with UNSPENT_SKILL_POINTS prints the saved report body`() {
            assertMatchesSavedReport(
                newLedger(
                    haltEnd = SessionEnd.NAVIGATION_FAILED_BETWEEN_RUNS,
                    haltRun = 1,
                    reasonKey = "UNSPENT_SKILL_POINTS",
                ),
                expectedSubstrings = listOf("Spend the points (or press Finish yourself)", "press Start in UMA Auto+"),
                forbiddenSubstrings = listOf("The career is kept"),
            )
        }

        @Test
        fun `NEXT_SNAPSHOT_MISSING prints the saved report body even when careerInFlight was flagged`() {
            assertMatchesSavedReport(
                newLedger(
                    haltEnd = SessionEnd.NEXT_SNAPSHOT_MISSING,
                    haltRun = 0,
                    completedRuns = 0,
                    haltCareerInFlight = true,
                ),
                queueStateActive = false,
                expectedSubstrings = listOf("saved setup for the next trainee in the rotation was missing", "Start prepares the rotation's trainee setups before launching."),
                forbiddenSubstrings = listOf("The career is kept"),
            )
            assertMatchesSavedReport(
                newLedger(
                    haltEnd = SessionEnd.NEXT_SNAPSHOT_MISSING,
                    haltRun = 1,
                    completedRuns = 1,
                    haltCareerInFlight = true,
                ),
                queueStateActive = true,
                expectedSubstrings = listOf("saved setup for the next trainee in the rotation was missing", "Start prepares the rotation's trainee setups before launching."),
                forbiddenSubstrings = listOf("The career is kept"),
            )
        }

        @Test
        fun `RUN_HALTED with CAREER_NOT_FINISHED and WAIT_INTERRUPTED print their saved report bodies`() {
            assertMatchesSavedReport(
                newLedger(
                    haltEnd = SessionEnd.RUN_HALTED,
                    haltRun = 1,
                    completedRuns = 0,
                    reasonKey = "CAREER_NOT_FINISHED",
                ),
                expectedSubstrings = listOf("The career is kept, and Start finishes it."),
                forbiddenSubstrings = listOf("in-game"),
            )
            assertMatchesSavedReport(
                newLedger(
                    haltEnd = SessionEnd.WAIT_INTERRUPTED,
                    haltRun = 1,
                    completedRuns = 1,
                    haltCareerInFlight = true,
                ),
                expectedSubstrings = listOf("Leave the screen on while the bot runs"),
                forbiddenSubstrings = listOf("The career is kept"),
            )
        }

        @Test
        fun `StartModule wires both the halt log and Discord alert to queueHaltReportBody`() {
            val notify = body(start, "private fun notifyQueueHalted(")
            assertTrue(notify.contains("formatQueueHaltDiscordAlert("), "Discord alert must format the shared report body")
            assertFalse(notify.contains("careerInFlight") || notify.contains("finishLost"), "Discord alert must not branch on finishLost or careerInFlight")

            val haltBlock = start.substringAfter("if (halt != null) {").substringBefore("} else if (pausedAfterRun != null) {")
            assertTrue(haltBlock.contains("val haltBody ="), "halt block must build haltBody once from the session ledger")
            assertTrue(haltBlock.contains("queueHaltReportBody("), "halt block must derive haltBody through queueHaltReportBody")
            assertTrue(haltBlock.contains("MessageLog.e(TAG, formatQueueHaltLogLine(haltBody))"), "halt log must print haltBody")
            assertTrue(haltBlock.contains("notifyQueueHalted(doneRuns, totalRuns, unrun, halt, haltBody)"), "Discord alert must receive the same haltBody")
            assertFalse(haltBlock.contains("if (queueHaltFinishLost) {"), "halt log must not carry a separate three-way text branch")
            assertFalse(haltBlock.contains("abandoned in-game") || haltBlock.contains("handled in-game"))
        }

        @Test
        fun `Discord halt alert stays within the 2000-character message limit on a 20-run queue with 19 skipped rotation runs`() {
            val ledger =
                newLedger(
                    haltEnd = SessionEnd.NAVIGATION_FAILED_BETWEEN_RUNS,
                    haltRun = 19,
                    totalRuns = 20,
                    completedRuns = 0,
                    reasonKey = "GRAND_CONCERT_SCREEN_UNSUPPORTED",
                    haltCareerInFlight = false,
                )
            for (r in 1..19) {
                ledger.addRun(
                    RunRecord(
                        run = r,
                        startedAt = 1_700_000_000_000L + r * 1_000L,
                        endedAt = 1_700_000_000_500L + r * 1_000L,
                        resultCode = "TASK_RESULT_SKIPPED_BY_QUEUE",
                        trainee = "Matikanetannhauser",
                        scenario = "Grand Concert",
                        outcome = null,
                        turn = null,
                        traineeName = "[Clippety-Tippety-Clop] Matikanetannhauser",
                        reasonKey = "TRAINEE_IN_DECK",
                    ),
                )
            }
            val fullBody =
                StartModule.queueHaltReportBody(
                    ledger = ledger,
                    stopRequested = false,
                    stopByBot = false,
                    serviceRunning = true,
                    queueStateActive = true,
                    now = 1_700_000_050_000L,
                )
            assertTrue(fullBody.length > 5000, "19 skipped runs produce an uncapped report body > 5000 chars, got ${fullBody.length}")
            assertEquals("[QUEUE] $fullBody", StartModule.formatQueueHaltLogLine(fullBody), "local log line keeps the full report body")

            val longReason = "Auto-navigation failed with ```triple-backtick``` detail: " + "x".repeat(450)
            val alert = StartModule.formatQueueHaltDiscordAlert("12:34:56", 0, 20, 1, longReason, fullBody)
            assertTrue(alert.length <= StartModule.DISCORD_MESSAGE_LIMIT, "Discord alert must be <= 2000 chars, got ${alert.length}")
            assertTrue(alert.startsWith("```diff\n- 12:34:56 QUEUE HALTED after 0 of 20 runs (1 not started)."))
            assertTrue(alert.endsWith("\n```"), "Discord alert must close its diff code fence cleanly")
            assertEquals(2, Regex("```").findAll(alert).count(), "embedded triple backticks must be sanitized so fences stay balanced")
            assertTrue(alert.contains("The queue stopped after run 19 of 20:"), "leading halt summary must be preserved")
            assertTrue(alert.contains("continue the queue."), "trailing nextAction resume guidance must be preserved")
        }

        @Test
        fun `controlled bot queue stops log the saved report body with stop turn and send a Discord halt alert`() {
            val now = 1_700_000_005_000L
            for ((key, turn, resumable, expectedText) in listOf(
                listOf("STOP_BEFORE_FINALS", 73, true, "you enabled Stop before Finals, and the career reached turn 73."),
                listOf("STOP_AT_DATE", 49, true, "you enabled Stop at Date, and the bot stopped on turn 49."),
                listOf("CAREER_SCENARIO_UNPROVEN", null, true, "select a preset for it on Home, discarding any saved queue there"),
                listOf("PURCHASE_PROMPT", null, false, "the game opened a Carat purchase or age check"),
            )) {
                val reasonKey = key as String
                val reasonTurn = turn as Int?
                val queueStateActive = resumable as Boolean
                val needle = expectedText as String
                val ledger =
                    SessionLedger("s-bot-stop-$reasonKey", 1_700_000_000_000L, "1.10.0", 42).apply {
                        queueEnabled = true
                        totalRuns = 3
                        startFromRun = 1
                        completedRuns = 1
                        this.reasonKey = reasonKey
                        this.reasonTurn = reasonTurn
                        addRun(RunRecord(1, 0L, 1L, "TASK_RESULT_COMPLETE", "Oguri_Cap", "URA Finale", "COMPLETED", 75))
                        addRun(RunRecord(2, 2L, 3L, "TASK_RESULT_MANUALLY_STOPPED", null, null, null, reasonTurn))
                    }
                val savedFacts = ledger.facts(stopRequested = true, stopByBot = true, serviceRunning = true, queueStateActive = queueStateActive)
                val savedVerdict = classifySessionEnd(savedFacts)
                assertEquals(SessionEnd.STOPPED_BY_BOT, savedVerdict.end)
                val savedBody = queueReportText(ledger.report(savedVerdict, now).toJson()).body
                val stopBody =
                    StartModule.queueHaltReportBody(
                        ledger = ledger,
                        stopRequested = true,
                        stopByBot = true,
                        serviceRunning = true,
                        queueStateActive = queueStateActive,
                        now = now,
                    )
                assertEquals(savedBody, stopBody, "controlled bot stop ($reasonKey) must build the exact saved report body")
                assertTrue(stopBody.contains(needle), "expected '$needle' in '$stopBody'")
                assertEquals("[QUEUE] $savedBody", StartModule.formatQueueHaltLogLine(stopBody))
                val discord = StartModule.formatQueueHaltDiscordAlert("12:00:00", 1, 3, 1, "Stopping bot.", stopBody)
                assertTrue(discord.contains("\n- $savedBody\n```"), "Discord alert for $reasonKey must include saved report body")
            }

            val botStopArm =
                start
                    .substringAfter("queueStopRequested && stopReason != null -> {")
                    .substringBefore("queueStopRequested -> {")
            assertTrue(botStopArm.contains("ledger.reasonKey = queueStopKey.orEmpty()"), "bot-stop arm must populate ledger.reasonKey before building stopBody")
            assertTrue(botStopArm.contains("ledger.reasonTurn = queueStopTurn"), "bot-stop arm must populate ledger.reasonTurn for turn stops before building stopBody")
            assertTrue(
                botStopArm.contains("val stopBody =") &&
                    botStopArm.contains("safeQueueHaltReportBody {") &&
                    botStopArm.contains("queueHaltReportBody("),
                "bot-stop arm must build stopBody via safeQueueHaltReportBody + queueHaltReportBody",
            )
            assertTrue(botStopArm.contains("MessageLog.w(TAG, formatQueueHaltLogLine(stopBody))"), "bot-stop arm must log stopBody")
            assertTrue(botStopArm.contains("notifyQueueHalted(completedRuns, totalRuns, unrun, stopReason, stopBody)"), "bot-stop arm must send a Discord halt alert")
        }

        @Test
        fun `queueHaltCounts reports completedRuns as doneRuns on breakpoints and in-run halts instead of reachedRuns`() {
            // Breakpoint on run 1 of 3: run 1 was reached (2 not started), 0 runs completed.
            val breakpointRun1 = StartModule.queueHaltCounts(queueHaltRun = 1, completedRuns = 0, totalRuns = 3)
            assertEquals(StartModule.QueueHaltCounts(reachedRuns = 1, doneRuns = 0, unrun = 2), breakpointRun1)
            val alert =
                StartModule.formatQueueHaltDiscordAlert(
                    "12:00:00",
                    breakpointRun1.doneRuns,
                    3,
                    breakpointRun1.unrun,
                    "run 1 hit a breakpoint",
                    "Run 1 stopped at a breakpoint.",
                )
            assertTrue(alert.contains("QUEUE HALTED after 0 of 3 runs (2 not started)."), alert)

            // Resumed queue at run 3 of 5 (priorCompletedRuns = 2): run 3 halts mid-career -> 2 done, 2 not started.
            assertEquals(
                StartModule.QueueHaltCounts(reachedRuns = 3, doneRuns = 2, unrun = 2),
                StartModule.queueHaltCounts(queueHaltRun = 3, completedRuns = 2, totalRuns = 5),
            )
            // Pre-loop halt on a fresh queue: 0 reached, 0 done, all 3 not started.
            assertEquals(
                StartModule.QueueHaltCounts(reachedRuns = 0, doneRuns = 0, unrun = 3),
                StartModule.queueHaltCounts(queueHaltRun = 0, completedRuns = 0, totalRuns = 3),
            )

            val haltBlock = start.substringAfter("if (halt != null) {").substringBefore("} else if (pausedAfterRun != null) {")
            assertTrue(
                haltBlock.contains("val (reachedRuns, doneRuns, unrun) = queueHaltCounts(queueHaltRun, completedRuns, totalRuns)"),
                "halt block must derive reachedRuns, doneRuns, and unrun through queueHaltCounts",
            )
            assertFalse(start.contains("queueHaltFinishLost"), "obsolete queueHaltFinishLost approximation must be gone")
        }

        @Test
        fun `halt alert and saved report share one queue-state snapshot and guard halt body formatting against throws`() {
            val ledger =
                newLedger(
                    haltEnd = SessionEnd.NAVIGATION_FAILED_BETWEEN_RUNS,
                    haltRun = 1,
                    completedRuns = 1,
                    reasonKey = "TP_EMPTY",
                    haltCareerInFlight = false,
                )
            var reads = 0
            // First read sees the saved queue state; a second read simulating a transient SQLite failure must never run.
            val firstActive =
                StartModule.resolveQueueStateActive(ledger) {
                    reads++
                    true
                }
            val secondActive =
                StartModule.resolveQueueStateActive(ledger) {
                    reads++
                    false
                }
            assertTrue(firstActive)
            assertTrue(secondActive, "writeSessionReport must reuse the queue-state snapshot already observed by the halt branch")
            assertEquals(1, reads, "loadQueueState must be evaluated once and shared through ledger.observedQueueStateActive")

            val now = 1_700_000_005_000L
            val haltBody = StartModule.queueHaltReportBody(ledger, false, false, true, firstActive, now)
            val savedBody = queueReportText(ledger.report(classifySessionEnd(ledger.facts(false, false, true, secondActive)), now).toJson()).body
            assertEquals(savedBody, haltBody)
            assertTrue(savedBody.contains("within 24 hours"))

            // Throw inside readQueueStateActive or build falls back cleanly instead of escaping to unexpectedError.
            val errorLedger = newLedger(haltEnd = SessionEnd.RUN_HALTED, haltRun = 1)
            assertFalse(StartModule.resolveQueueStateActive(errorLedger) { throw AssertionError("simulated read error") })
            assertEquals(
                "The queue stopped.",
                StartModule.safeQueueHaltReportBody { throw AssertionError("simulated body failure") },
            )

            val haltBlock = start.substringAfter("if (halt != null) {").substringBefore("} else if (pausedAfterRun != null) {")
            assertTrue(haltBlock.contains("resolveQueueStateActive(ledger) { loadQueueState(context, throwOnError = true) != null }"))
            assertFalse(start.contains("resolveQueueStateActive(ledger) { loadQueueState(context) != null }"))
            assertTrue(haltBlock.contains("safeQueueHaltReportBody {"))
        }
    }

    @Nested
    @DisplayName("the resumed-career scenario check's documentation")
    inner class ScenarioCheckDocs {
        @Test
        fun `names the scenarios the screen can prove and says a URA Finale career is not caught`() {
            val buttons = campaign.substringAfter("private val scenarioButtons: Map<String, ButtonInterface> =").substringBefore("\n\n")
            assertFalse(buttons.contains("URA"))
            val paragraph = source("TROUBLESHOOTING.md").lines().first { it.startsWith("Before a career it did not start itself plays its first turn") }
            for (scenario in listOf("Unity Cup", "Trackblazer", "Grand Concert", "Grandmasters")) assertTrue(paragraph.contains(scenario), scenario)
            assertTrue(paragraph.contains("A URA Finale career has nothing on that screen to recognise it by"))
        }
    }

    @Nested
    @DisplayName("navigation failure before a career starts")
    inner class PreCareerNavigationHalt {
        private val preCareerNavError =
            TaskResult.Error(
                code = TaskResultCode.TASK_RESULT_QUEUE_NAVIGATION_FAILED,
                message = "Auto-navigation to training menu failed: unknown screen.",
                reasonScreen = "UNKNOWN",
                careerStarted = false,
            )

        @Test
        fun `only a navigation failure before any career starts keeps the run pending`() {
            assertTrue(StartModule.navigationFailedBeforeCareer(preCareerNavError, careerInFlight = false))
            assertFalse(StartModule.navigationFailedBeforeCareer(preCareerNavError, careerInFlight = true), "a resumed or retried career is already in flight")
            assertFalse(
                StartModule.navigationFailedBeforeCareer(preCareerNavError.copy(careerStarted = true), careerInFlight = false),
                "a career launched or resumed during navigation keeps the errored-and-continue path",
            )
            for (code in listOf(
                TaskResultCode.TASK_RESULT_UNHANDLED_EXCEPTION,
                TaskResultCode.TASK_RESULT_CONNECTION_ERROR,
                TaskResultCode.TASK_RESULT_TIMED_OUT,
            )) {
                assertFalse(
                    StartModule.navigationFailedBeforeCareer(TaskResult.Error(code, "mid-career failure", careerStarted = false), careerInFlight = false),
                    "mid-career error $code must keep the errored-and-continue path",
                )
            }
            assertFalse(StartModule.navigationFailedBeforeCareer(TaskResult.Success(TaskResultCode.TASK_RESULT_COMPLETE, "done"), careerInFlight = false))
            assertFalse(StartModule.navigationFailedBeforeCareer(TaskResult.Success(TaskResultCode.TASK_RESULT_SKIPPED_BY_QUEUE, "skipped"), careerInFlight = false))
            assertFalse(StartModule.navigationFailedBeforeCareer(TaskResult.Success(TaskResultCode.TASK_RESULT_MANUALLY_STOPPED, "stopped"), careerInFlight = false))
        }

        @Test
        fun `StartModule halts before stopOnError and saves PHASE_LAUNCHING so the next Start resumes the pending run`() {
            assertTrue(
                game.contains("navCareerStarted = navigator.careerStartTapped || navigator.careerResumed"),
                "Game.start must capture whether the navigator actually started or resumed a career before closing it",
            )
            assertTrue(
                game.contains(
                    "careerStarted =\n" +
                        "                            careerStartedBeforeNavFailure(\n" +
                        "                                careerInFlight = careerInFlight,\n" +
                        "                                careerLaunched = careerLaunched,\n" +
                        "                                onTrainingSelection = onTrainingSelection,\n" +
                        "                                navResultCareerLaunched = navResult.careerLaunched,\n" +
                        "                                navResultCareerResumed = navResult.careerResumed,\n" +
                        "                                navCareerStarted = navCareerStarted,\n" +
                        "                                observedInCareerScreen = observedInCareerScreen,\n" +
                        "                            ),",
                ),
                "Game.start must record whether a career had already started or launched before navigation failed",
            )
            val preRun = body(navigator, "private fun handlePreRunConfirmation(): TransitionResult {")
            assertTrue(
                preRun.indexOf("careerStartTapped = true") > preRun.indexOf("if (ButtonStartCareer.click(iu)"),
                "careerStartTapped must latch only after Start Career is clicked, not merely on detecting Pre-Run Confirmation",
            )
            val loop = start.substringAfter("for (i in startFromRun..totalRuns) {").substringBefore("ledger.completedRuns = completedRuns")
            val recordIdx = loop.indexOf("val runCareerEndSeq = recordRun(ledger, i, runStartedAt, careerEndSeqBeforeRun, effectiveResult.code, retried)")
            val guardIdx = loop.indexOf("if (enableRunQueue && unplayable == null && navigationFailedBeforeCareer(effectiveResult, runCareerInFlight)) {")
            val evalIdx = loop.indexOf("when (effectiveResult.code) {")
            assertTrue(recordIdx in 0 until guardIdx && guardIdx < evalIdx, "pre-career navigation halt must sit after recordRun/gate cleanup and before error evaluation")

            val haltBlock = loop.substring(guardIdx, evalIdx)
            assertTrue(haltBlock.contains("ledger.haltEnd = SessionEnd.LAUNCH_FAILED_BEFORE_RUN"))
            assertTrue(haltBlock.contains("queueHaltRun = i - 1"))
            assertTrue(haltBlock.contains("queueHaltCareerInFlight = false"))
            assertTrue(haltBlock.contains("if (i > 1) saveQueueState(context, active = true, currentRun = i - 1, totalRuns = totalRuns, phase = PHASE_LAUNCHING, completedRuns = completedRuns) else clearQueueState(context)"))
            assertTrue(haltBlock.contains("break"))

            // Runs that DID start a career bypass this halt and still reach the stopOnError=false continue branch.
            val afterEval = loop.substring(evalIdx)
            assertTrue(afterEval.contains("Continuing queue (stopOnError=false); the run is recorded as errored."))

            // Resuming the saved launch boundary after run 1 of 2 starts run 2 again (not finished).
            val resumed = StartModule.resumePlanFor(PHASE_LAUNCHING, currentRun = 1, savedCompletedRuns = 1)
            assertEquals(2, resumed.startFromRun)
            assertEquals(1, resumed.priorCompletedRuns)

            // The halt report tells the player run 2 did not start and can be resumed, and earlierQueueFor drops the unstarted run 2.
            val l =
                ledger(queueEnabled = true, total = 2).apply {
                    completedRuns = 1
                    haltEnd = SessionEnd.LAUNCH_FAILED_BEFORE_RUN
                    haltRun = 1
                    haltCareerInFlight = false
                    reasonKey = "STUCK_ON_SCREEN"
                    reasonScreen = "UNKNOWN"
                    addRun(RunRecord(1, 0L, 0L, "TASK_RESULT_COMPLETE", null, null, "COMPLETED", 75))
                    addRun(RunRecord(2, 0L, 0L, "TASK_RESULT_QUEUE_NAVIGATION_FAILED", null, null, null, null))
                }
            val verdict = classifySessionEnd(l.facts(stopRequested = false, stopByBot = false, serviceRunning = true, queueStateActive = true))
            assertEquals(SessionEnd.LAUNCH_FAILED_BEFORE_RUN, verdict.end)
            assertTrue(verdict.resumable)
            assertFalse(verdict.careerInFlight)
            val report = l.report(verdict, 2_000L).toJson()
            val text = queueReportText(report)
            assertEquals("Queue paused", text.title)
            assertTrue(text.reason.contains("before run 2 of 2"), text.reason)
            assertTrue(text.nextAction!!.contains("continue the queue"), text.nextAction)
            val earlier = earlierQueueFor(report, totalRuns = 2, startFromRun = 2) ?: fail("saved queue must carry earlier runs")
            assertEquals(listOf(1), (0 until earlier.getJSONArray("runs").length()).map { earlier.getJSONArray("runs").getJSONObject(it).getInt("run") })

            // When run 1 fails before starting, haltRun=0 must keep runReached=0 so the report says "before run 1 of 2".
            val run1Ledger =
                ledger(queueEnabled = true, total = 2).apply {
                    completedRuns = 0
                    haltEnd = SessionEnd.LAUNCH_FAILED_BEFORE_RUN
                    haltRun = 0
                    haltCareerInFlight = false
                    reasonKey = "STUCK_ON_SCREEN"
                    reasonScreen = "UNKNOWN"
                    addRun(RunRecord(1, 0L, 0L, "TASK_RESULT_QUEUE_NAVIGATION_FAILED", null, null, null, null))
                }
            val run1Verdict = classifySessionEnd(run1Ledger.facts(stopRequested = false, stopByBot = false, serviceRunning = true, queueStateActive = false))
            val run1Report = run1Ledger.report(run1Verdict, 2_000L).toJson()
            assertEquals(0, run1Report.getInt("runReached"))
            assertTrue(queueReportText(run1Report).reason.contains("before run 1 of 2"), queueReportText(run1Report).reason)
        }

        @Test
        fun `post-start screens latch careerStartTapped so a later failure keeps the errored-and-continue path`() {
            // Pin that CareerLaunchNavigator.navigate routes the launch latch through applyLaunchStateLatch.
            val navLoop = navigator.substringAfter("fun navigate(").substringBefore("private fun detectScreenState(")
            assertTrue(
                navLoop.contains("applyLaunchStateLatch("),
                "CareerLaunchNavigator.navigate must apply launch-state latches via applyLaunchStateLatch",
            )

            // When Start Career happened outside this navigate() call (no handlePreRunConfirmation tap),
            // seeing CINEMATIC_INTRO, QUICK_MODE_PROMPT, or TAP_TO_CONTINUE with the roster obligation
            // settled marks careerStartTapped so a subsequent failure keeps the errored-and-continue path.
            for (state in listOf(
                CareerLaunchNavigator.LaunchScreenState.CINEMATIC_INTRO,
                CareerLaunchNavigator.LaunchScreenState.QUICK_MODE_PROMPT,
                CareerLaunchNavigator.LaunchScreenState.TAP_TO_CONTINUE,
            )) {
                val latched =
                    applyLaunchStateLatch(
                        detectedState = state,
                        rosterSelectionPending = false,
                        finalizeToHomeMode = false,
                        launchFlowEntered = true,
                        current = LaunchLatchUpdate(),
                    )
                assertTrue(latched.careerLaunchInitiated, "$state must latch careerLaunchInitiated")
                assertTrue(latched.careerStartTapped, "$state must latch careerStartTapped")
                val failure = preCareerNavError.copy(careerStarted = latched.careerStartTapped)
                assertFalse(
                    StartModule.navigationFailedBeforeCareer(failure, careerInFlight = false),
                    "failure after $state must keep the errored-and-continue path and not halt with the run pending",
                )
            }

            // A pre-Home / resumed in-career Skip pill (launchFlowEntered=false, careerLaunchScreenSeen=false)
            // must NOT latch careerStartTapped, or a later cold-start failure would wipe persisted state.
            val resumedSkipPill =
                applyLaunchStateLatch(
                    detectedState = CareerLaunchNavigator.LaunchScreenState.TAP_TO_CONTINUE,
                    rosterSelectionPending = false,
                    finalizeToHomeMode = false,
                    launchFlowEntered = false,
                    current = LaunchLatchUpdate(),
                )
            assertFalse(
                resumedSkipPill.careerStartTapped,
                "a pre-Home or resumed TAP_TO_CONTINUE Skip pill must not latch careerStartTapped",
            )
            // Once PRE_RUN_CONFIRMATION was seen (careerLaunchScreenSeen=true), post-start screens still latch even without Home.
            val afterPreRun =
                applyLaunchStateLatch(
                    detectedState = CareerLaunchNavigator.LaunchScreenState.TAP_TO_CONTINUE,
                    rosterSelectionPending = false,
                    finalizeToHomeMode = false,
                    launchFlowEntered = false,
                    current = LaunchLatchUpdate(careerLaunchInitiated = true, careerLaunchScreenSeen = true),
                )
            assertTrue(afterPreRun.careerStartTapped, "post-start TAP_TO_CONTINUE after PRE_RUN_CONFIRMATION still latches careerStartTapped")

            // PRE_RUN_CONFIRMATION latches careerLaunchInitiated/careerLaunchScreenSeen, NOT careerStartTapped.
            val preRunLatched =
                applyLaunchStateLatch(
                    detectedState = CareerLaunchNavigator.LaunchScreenState.PRE_RUN_CONFIRMATION,
                    rosterSelectionPending = false,
                    finalizeToHomeMode = false,
                    launchFlowEntered = true,
                    current = LaunchLatchUpdate(),
                )
            assertTrue(preRunLatched.careerLaunchInitiated)
            assertTrue(preRunLatched.careerLaunchScreenSeen)
            assertFalse(preRunLatched.careerStartTapped, "PRE_RUN_CONFIRMATION alone must not latch careerStartTapped")
            assertTrue(StartModule.navigationFailedBeforeCareer(preCareerNavError.copy(careerStarted = preRunLatched.careerStartTapped), careerInFlight = false))

            // Pre-launch screens do not latch anything.
            for (state in listOf(
                CareerLaunchNavigator.LaunchScreenState.HOME_SCREEN,
                CareerLaunchNavigator.LaunchScreenState.POST_RUN_RESULTS,
                CareerLaunchNavigator.LaunchScreenState.UNKNOWN,
            )) {
                val latched =
                    applyLaunchStateLatch(
                        detectedState = state,
                        rosterSelectionPending = false,
                        finalizeToHomeMode = false,
                        launchFlowEntered = true,
                        current = LaunchLatchUpdate(),
                    )
                assertFalse(latched.careerLaunchInitiated, "$state must not latch careerLaunchInitiated")
                assertFalse(latched.careerStartTapped, "$state must not latch careerStartTapped")
            }

            // Post-start states while roster selection is pending must not latch anything.
            for (state in listOf(
                CareerLaunchNavigator.LaunchScreenState.PRE_RUN_CONFIRMATION,
                CareerLaunchNavigator.LaunchScreenState.CINEMATIC_INTRO,
                CareerLaunchNavigator.LaunchScreenState.QUICK_MODE_PROMPT,
                CareerLaunchNavigator.LaunchScreenState.TAP_TO_CONTINUE,
            )) {
                val latched =
                    applyLaunchStateLatch(
                        detectedState = state,
                        rosterSelectionPending = true,
                        finalizeToHomeMode = false,
                        launchFlowEntered = true,
                        current = LaunchLatchUpdate(),
                    )
                assertFalse(latched.careerLaunchInitiated, "pre-roster $state must not latch careerLaunchInitiated")
                assertFalse(latched.careerStartTapped, "pre-roster $state must not latch careerStartTapped")
            }
        }

        @Test
        fun `post-run screens of a finished career before Home do not latch careerStartTapped`() {
            val navLoop = navigator.substringAfter("fun navigate(").substringBefore("private fun detectScreenState(")
            assertTrue(
                navLoop.contains("val previousCareerScreensAhead = (previousCareerCompleteMode || finalizeToHomeMode) && !launchFlowEntered"),
                "navigate loop must compute previousCareerScreensAhead before updating launch latches",
            )
            assertTrue(
                navLoop.contains("previousCareerScreensAhead = previousCareerScreensAhead,"),
                "navigate loop must pass previousCareerScreensAhead into applyLaunchStateLatch",
            )

            // Between runs with no rotation or single-run target (rosterSelectionPending = false),
            // a Skip pill on the previous career's post-run screens before Home must not latch.
            for (state in listOf(
                CareerLaunchNavigator.LaunchScreenState.TAP_TO_CONTINUE,
                CareerLaunchNavigator.LaunchScreenState.CINEMATIC_INTRO,
                CareerLaunchNavigator.LaunchScreenState.QUICK_MODE_PROMPT,
                CareerLaunchNavigator.LaunchScreenState.PRE_RUN_CONFIRMATION,
            )) {
                val unlatched =
                    applyLaunchStateLatch(
                        detectedState = state,
                        rosterSelectionPending = false,
                        finalizeToHomeMode = false,
                        launchFlowEntered = false,
                        current = LaunchLatchUpdate(),
                        previousCareerScreensAhead = true,
                    )
                assertFalse(unlatched.careerLaunchInitiated, "post-run $state before Home must not latch careerLaunchInitiated")
                assertFalse(unlatched.careerStartTapped, "post-run $state before Home must not latch careerStartTapped")
                assertFalse(unlatched.newCareerLaunched, "post-run $state before Home must not latch newCareerLaunched")
                assertFalse(unlatched.careerLaunchScreenSeen, "post-run $state before Home must not latch careerLaunchScreenSeen")

                val failure = preCareerNavError.copy(careerStarted = unlatched.careerStartTapped)
                assertTrue(
                    StartModule.navigationFailedBeforeCareer(failure, careerInFlight = false),
                    "failure on previous career's $state before Home must keep the run pending with no career in flight",
                )
            }

            // Once Home has been reached (previousCareerScreensAhead = false), TAP_TO_CONTINUE latches as before.
            val afterHome =
                applyLaunchStateLatch(
                    detectedState = CareerLaunchNavigator.LaunchScreenState.TAP_TO_CONTINUE,
                    rosterSelectionPending = false,
                    finalizeToHomeMode = false,
                    launchFlowEntered = true,
                    current = LaunchLatchUpdate(),
                    previousCareerScreensAhead = false,
                )
            assertTrue(afterHome.careerLaunchInitiated)
            assertTrue(afterHome.careerStartTapped)
        }

        @Test
        fun `Game careerLaunched from an earlier cold-start or between-run launch counts as careerStarted on nav failure`() {
            val started =
                Game.careerStartedBeforeNavFailure(
                    careerInFlight = false,
                    careerLaunched = true,
                    onTrainingSelection = false,
                    navResultCareerLaunched = false,
                    navResultCareerResumed = false,
                    navCareerStarted = false,
                )
            assertTrue(started, "Game.careerLaunched=true means this run's career is already in the slot")
            assertFalse(
                StartModule.navigationFailedBeforeCareer(preCareerNavError.copy(careerStarted = started), careerInFlight = false),
                "a failure after an earlier cold-start or between-run launch must not halt as unstarted",
            )
            assertFalse(
                Game.careerStartedBeforeNavFailure(
                    careerInFlight = false,
                    careerLaunched = false,
                    onTrainingSelection = false,
                    navResultCareerLaunched = false,
                    navResultCareerResumed = false,
                    navCareerStarted = false,
                ),
                "no start evidence anywhere keeps the run pending",
            )
        }

        @Test
        fun `overlay Stop interrupt inside Game start navigation before Start Career rewinds like graceful Stop`() {
            var closed = false
            val (navBefore, interruptedBefore) =
                Game.runGuardedLaunchNavigation(
                    careerInFlight = false,
                    careerLaunched = false,
                    onTrainingSelection = false,
                    isPlayerStop = { Game.isPlayerStopInterrupt(botRunning = false, queueStopRequested = false, queueStopReason = null) },
                    navigate = { throw InterruptedException("overlay stop before Start Career") },
                    readNavCareerStarted = { false },
                    close = { closed = true },
                )
            assertNull(navBefore)
            assertTrue(closed, "navigator must always close on interrupt")
            val beforeError = requireNotNull(interruptedBefore)
            assertEquals(TaskResultCode.TASK_RESULT_QUEUE_NAVIGATION_FAILED, beforeError.code)
            assertFalse(beforeError.careerStarted)
            assertTrue(
                StartModule.stopEndedRunLaunch(beforeError, careerInFlight = false),
                "overlay Stop before Start Career must rewind the queue instead of leaving PHASE_CAREER",
            )

            // If Start Career was already tapped before a player Stop, stopEndedRunLaunch keeps PHASE_CAREER.
            val (_, interruptedAfter) =
                Game.runGuardedLaunchNavigation(
                    careerInFlight = false,
                    careerLaunched = false,
                    onTrainingSelection = false,
                    isPlayerStop = { Game.isPlayerStopInterrupt(botRunning = true, queueStopRequested = true, queueStopReason = null) },
                    navigate = { throw InterruptedException("app stop after Start Career") },
                    readNavCareerStarted = { true },
                    close = {},
                )
            val afterError = requireNotNull(interruptedAfter)
            assertTrue(afterError.careerStarted)
            assertFalse(
                StartModule.stopEndedRunLaunch(afterError, careerInFlight = false),
                "player Stop after Start Career must keep PHASE_CAREER so the next Start resumes it",
            )

            // A stall-watchdog interrupt while BotService is still running and no Stop was requested must be
            // rethrown (after closing the navigator) so StartModule turns it into UNHANDLED_EXCEPTION and
            // retries the same run with its career in flight.
            var watchdogClosed = false
            val watchdogInterrupt =
                assertThrows(InterruptedException::class.java) {
                    Game.runGuardedLaunchNavigation(
                        careerInFlight = true,
                        careerLaunched = true,
                        onTrainingSelection = false,
                        isPlayerStop = { Game.isPlayerStopInterrupt(botRunning = true, queueStopRequested = false, queueStopReason = null) },
                        navigate = { throw InterruptedException("watchdog interrupt during wedged launch") },
                        readNavCareerStarted = { true },
                        close = { watchdogClosed = true },
                    )
                }
            assertTrue(watchdogClosed, "navigator must still close when rethrowing a watchdog interrupt")
            val runResult = StartModule.resultForRunException(watchdogInterrupt, botStopReason = null)
            assertEquals(TaskResultCode.TASK_RESULT_UNHANDLED_EXCEPTION, runResult.code)
            assertTrue(
                StartModule.decideRunRetry(
                    resultCode = runResult.code,
                    enableRunQueue = true,
                    miscMode = false,
                    diagnostic = false,
                    queueStopRequested = false,
                    skipRequested = false,
                    botRunning = true,
                    gameRecoveryFailed = false,
                    accessibilityHalt = false,
                    loadingStalled = false,
                    retriesLeft = 2,
                ),
                "watchdog interrupt with a career in flight must be retried as the same run",
            )

            // Overlay Stop interrupts the bot thread before BotService tears down on another thread:
            // once awaitStopEvidence settles and botRunning drops to false, the interrupt is classified
            // as a player Stop rather than rethrown as an unhandled watchdog error.
            var delayedBotRunning = true
            var settleCalls = 0
            val (_, delayedOverlayError) =
                Game.runGuardedLaunchNavigation(
                    careerInFlight = false,
                    careerLaunched = false,
                    onTrainingSelection = false,
                    isPlayerStop = { Game.isPlayerStopInterrupt(botRunning = delayedBotRunning, queueStopRequested = false, queueStopReason = null) },
                    awaitStopEvidence = {
                        settleCalls++
                        delayedBotRunning = false
                    },
                    navigate = { throw InterruptedException("overlay stop before BotService teardown") },
                    readNavCareerStarted = { false },
                    close = {},
                )
            assertEquals(1, settleCalls, "must settle stop evidence when initial check sees BotService still running")
            val delayedError = requireNotNull(delayedOverlayError)
            assertEquals(TaskResultCode.TASK_RESULT_QUEUE_NAVIGATION_FAILED, delayedError.code)
            assertFalse(delayedError.careerStarted)
            assertTrue(StartModule.stopEndedRunLaunch(delayedError, careerInFlight = false))

            // A bot-initiated stop carrying its own queueStopReason is also rethrown so resultForRunException preserves its reason.
            assertFalse(Game.isPlayerStopInterrupt(botRunning = true, queueStopRequested = true, queueStopReason = "Scenario mismatch"))

            // Pin that Game.start routes navigator.navigate through runGuardedLaunchNavigation with isPlayerStopInterrupt and awaitLaunchStopEvidence.
            val startBody = body(game, "fun start(): TaskResult {")
            assertTrue(
                startBody.contains("runGuardedLaunchNavigation(") &&
                    startBody.contains("isPlayerStopInterrupt(BotService.isRunning, StartModule.queueStopRequested, StartModule.queueStopReason)") &&
                    startBody.contains("awaitStopEvidence = { awaitLaunchStopEvidence() }"),
                "Game.start must gate interrupted launch navigation on isPlayerStopInterrupt with stop-evidence settle",
            )

            // Verify the 1.5 s bound in awaitLaunchStopEvidence: stops immediately when flags already settled,
            // stops early when flags flip mid-wait, and caps polling at LAUNCH_STOP_SETTLE_MS (1500 ms).
            assertEquals(1_500L, Game.LAUNCH_STOP_SETTLE_MS)
            var clock = 0L
            var sleeps = 0
            Game.awaitLaunchStopEvidence(
                nowMs = { clock },
                sleep = { ms ->
                    sleeps++
                    clock += ms
                },
                shouldKeepWaiting = { false },
            )
            assertEquals(0, sleeps, "must not sleep when stop evidence or bot-stop reason is already present")

            clock = 0L
            sleeps = 0
            Game.awaitLaunchStopEvidence(
                nowMs = { clock },
                sleep = { ms ->
                    sleeps++
                    clock += ms
                },
                shouldKeepWaiting = { clock < 150L },
            )
            assertEquals(3, sleeps, "must stop polling as soon as BotService teardown flips shouldKeepWaiting to false")
            assertEquals(150L, clock)

            clock = 0L
            sleeps = 0
            Game.awaitLaunchStopEvidence(
                nowMs = { clock },
                sleep = { ms ->
                    sleeps++
                    clock += ms
                },
                shouldKeepWaiting = { true },
            )
            assertEquals(30, sleeps, "watchdog interrupt that never flips stop flags must stop at 1.5 s (30 x 50 ms)")
            assertEquals(Game.LAUNCH_STOP_SETTLE_MS, clock)
        }

        @Test
        fun `Stop at loop top after successful navigation with delay 0 keeps the resume record`() {
            // delayBetweenRunsSeconds = 0 skips the between-run wait; Stop caught at the loop top of run 2
            // must preserve the saved resume record instead of letting keepsResumeRecordAfterStop clear it.
            assertTrue(
                StartModule.loopTopStopKeepsResumeRecord(
                    enableRunQueue = true,
                    isMiscQueue = false,
                    runIndex = 2,
                    careerAlreadyInSlot = true,
                    stopByPlayer = true,
                ),
            )
            assertTrue(
                StartModule.loopTopStopKeepsResumeRecord(
                    enableRunQueue = true,
                    isMiscQueue = false,
                    runIndex = 2,
                    careerAlreadyInSlot = false,
                    stopByPlayer = true,
                ),
            )
            // Cold-start navigation just launched run 1 into the slot before Stop hit loop top.
            assertTrue(
                StartModule.loopTopStopKeepsResumeRecord(
                    enableRunQueue = true,
                    isMiscQueue = false,
                    runIndex = 1,
                    careerAlreadyInSlot = true,
                    stopByPlayer = true,
                ),
            )
            // Run 1 with no career started yet (or misc queue / non-queue) has no resume record to preserve.
            assertFalse(
                StartModule.loopTopStopKeepsResumeRecord(
                    enableRunQueue = true,
                    isMiscQueue = false,
                    runIndex = 1,
                    careerAlreadyInSlot = false,
                    stopByPlayer = true,
                ),
            )
            assertFalse(
                StartModule.loopTopStopKeepsResumeRecord(
                    enableRunQueue = true,
                    isMiscQueue = true,
                    runIndex = 2,
                    careerAlreadyInSlot = true,
                    stopByPlayer = true,
                ),
            )

            // Verify keepsResumeRecordAfterStop keeps the record once loop top marks stopLeftCareer or launchStoppedByPlayer.
            assertTrue(StartModule.keepsResumeRecordAfterStop(queueStopRequested = true, botStopReason = null, lastCareerFinished = false, stopLeftCareer = true, launchStopped = false))
            assertTrue(StartModule.keepsResumeRecordAfterStop(queueStopRequested = true, botStopReason = null, lastCareerFinished = false, stopLeftCareer = false, launchStopped = true))

            // Pin that the loop-top break in StartModule calls loopTopStopKeepsResumeRecord and sets runLaunchStopped = true.
            val loopTop = start.substringAfter("for (i in startFromRun..totalRuns) {").substringBefore("queueSkipRequested = false")
            val keepBlock = loopTop.substringAfter("if (loopTopStopKeepsResumeRecord(").substringBefore("MessageLog.i(TAG, \"[QUEUE] Queue stop requested before run")
            assertTrue(
                loopTop.contains("loopTopStopKeepsResumeRecord("),
                "loop-top stop break must preserve the resume record after successful navigation",
            )
            assertTrue(
                keepBlock.contains("queueStopRequested = true") && keepBlock.contains("runLaunchStopped = true"),
                "loop-top keep block must set queueStopRequested = true and runLaunchStopped = true so keepsResumeRecordAfterStop preserves the resume record",
            )
        }

        @Test
        fun `loopTopStopSavesCareerPhase preserves PHASE_LAUNCHING when next career has not launched yet`() {
            // Unlaunched PHASE_LAUNCHING resume after a credited prior run must NOT overwrite PHASE_LAUNCHING with PHASE_CAREER.
            assertFalse(
                StartModule.loopTopStopSavesCareerPhase(
                    careerAlreadyInSlot = true,
                    runIndex = 2,
                    startFromRun = 2,
                    resumedFromLaunchingRun = 1,
                    nextRunCareerLaunched = false,
                ),
            )
            // Once the next run's career has actually launched, saving PHASE_CAREER is safe and required.
            assertTrue(
                StartModule.loopTopStopSavesCareerPhase(
                    careerAlreadyInSlot = true,
                    runIndex = 2,
                    startFromRun = 2,
                    resumedFromLaunchingRun = 1,
                    nextRunCareerLaunched = true,
                ),
            )
            // Plain PHASE_CAREER resume (resumedFromLaunchingRun == null) owns the career in the slot and saves PHASE_CAREER.
            assertTrue(
                StartModule.loopTopStopSavesCareerPhase(
                    careerAlreadyInSlot = true,
                    runIndex = 2,
                    startFromRun = 2,
                    resumedFromLaunchingRun = null,
                    nextRunCareerLaunched = false,
                ),
            )
            // Cold-start run 1 after Start Career tap owns the slot and saves PHASE_CAREER.
            assertTrue(
                StartModule.loopTopStopSavesCareerPhase(
                    careerAlreadyInSlot = true,
                    runIndex = 1,
                    startFromRun = 1,
                    resumedFromLaunchingRun = null,
                    nextRunCareerLaunched = true,
                ),
            )
            // Later loop iterations or empty slots never trigger the startFromRun save.
            assertFalse(
                StartModule.loopTopStopSavesCareerPhase(
                    careerAlreadyInSlot = true,
                    runIndex = 3,
                    startFromRun = 2,
                    resumedFromLaunchingRun = null,
                    nextRunCareerLaunched = true,
                ),
            )
            assertFalse(
                StartModule.loopTopStopSavesCareerPhase(
                    careerAlreadyInSlot = false,
                    runIndex = 2,
                    startFromRun = 2,
                    resumedFromLaunchingRun = null,
                    nextRunCareerLaunched = true,
                ),
            )
        }

        @Test
        fun `Game start passes careerLaunched into its second navigator so in-career Skip pills are not misread`() {
            assertTrue(Game.navigatorCareerInFlight(careerInFlight = false, careerLaunched = true, onTrainingSelection = false))
            assertTrue(Game.navigatorCareerInFlight(careerInFlight = true, careerLaunched = false, onTrainingSelection = false))
            assertTrue(Game.navigatorCareerInFlight(careerInFlight = false, careerLaunched = false, onTrainingSelection = true))
            assertTrue(Game.navigatorCareerInFlight(careerInFlight = false, careerLaunched = false, onTrainingSelection = false, observedInCareerScreen = true))
            assertFalse(Game.navigatorCareerInFlight(careerInFlight = false, careerLaunched = false, onTrainingSelection = false))

            val startBody = body(game, "fun start(): TaskResult {")
            assertTrue(
                startBody.contains("careerInFlight = navigatorCareerInFlight(careerInFlight, careerLaunched, onTrainingSelection, observedInCareerScreen)"),
                "Game.start must pass careerLaunched and observedInCareerScreen into CareerLaunchNavigator.navigate",
            )
        }

        @Test
        fun `first cold launch stopped or failed after Start Career tap confirms the open career so loop top saves run 1 PHASE_CAREER`() {
            // Player Stop after Start Career was tapped on the first cold launch:
            val stoppedAfterTap = NavigationResult(success = false, lastDetectedState = "STOPPED", careerStartTapped = true)
            assertTrue(StartModule.coldStartFailureConfirmedCareer(resumeReEntersCareer = false, navResult = stoppedAfterTap))
            assertTrue(StartModule.coldStartFailureLaunchedNewCareer(stoppedAfterTap))
            val inFlightOnStop =
                StartModule.runEnteredWithCareerInFlight(
                    runCareerInFlight = false,
                    runIndex = 1,
                    startFromRun = 1,
                    coldStartConfirmedCareer = StartModule.coldStartFailureConfirmedCareer(false, stoppedAfterTap),
                )
            assertTrue(inFlightOnStop)
            assertTrue(
                StartModule.loopTopStopKeepsResumeRecord(
                    enableRunQueue = true,
                    isMiscQueue = false,
                    runIndex = 1,
                    careerAlreadyInSlot = inFlightOnStop,
                    stopByPlayer = true,
                ),
                "player Stop after cold-start Start Career tap must preserve run 1 PHASE_CAREER at loop top",
            )

            // Player Stop before Start Career was tapped (or after a TP-restore refusal): no career confirmed.
            val stoppedBeforeTap = NavigationResult(success = false, lastDetectedState = "STOPPED", careerStartTapped = false)
            assertFalse(StartModule.coldStartFailureConfirmedCareer(resumeReEntersCareer = false, navResult = stoppedBeforeTap))
            assertFalse(StartModule.coldStartFailureLaunchedNewCareer(stoppedBeforeTap))
            val tpRefused = NavigationResult(success = false, lastDetectedState = "TP_RESTORE_DIALOG", reasonKey = "TP_EMPTY", careerStartTapped = true)
            assertFalse(StartModule.coldStartFailureConfirmedCareer(resumeReEntersCareer = false, navResult = tpRefused))
            assertFalse(StartModule.coldStartFailureLaunchedNewCareer(tpRefused))

            val coldStartFail =
                start
                    .substringAfter("val navResult = navigateWithDeadline(coldStartReuse, coldStartNavigator")
                    .substringAfter("} else if (!navResult.success) {")
                    .substringBefore("} else {")
            assertTrue(
                coldStartFail.contains("coldStartConfirmedCareer = coldStartFailureConfirmedCareer(resumeReEntersCareer, navResult)"),
                "cold-start failure/stop branch must propagate careerStartTapped/careerResumed into coldStartConfirmedCareer",
            )
            assertTrue(
                coldStartFail.contains("if (coldStartFailureLaunchedNewCareer(navResult)) clearPriorCareerInFlightState(context)"),
                "cold-start post-tap failure must clear all stale persisted prior-career state",
            )
            val loopTop = start.substringAfter("for (i in startFromRun..totalRuns) {").substringBefore("queueSkipRequested = false")
            assertTrue(
                loopTop.contains("loopTopStopSavesCareerPhase(careerAlreadyInSlot, i, startFromRun, resumedFromLaunchingRun, nextRunCareerLaunched)") &&
                    loopTop.contains("} else if (enableRunQueue && !loopIsMiscQueue && savesCareerPhase) {"),
                "loop-top stop branches must gate startFromRun PHASE_CAREER persistence through loopTopStopSavesCareerPhase",
            )
            // Transient SQLite failure in resolveQueueStateActive returns false for that call WITHOUT poisoning
            // ledger.observedQueueStateActive so a subsequent healthy read recovers true.
            val transientLedger = ledger(queueEnabled = true, total = 3)
            var calls = 0
            assertFalse(
                StartModule.resolveQueueStateActive(transientLedger) {
                    calls++
                    throw IllegalStateException("transient db lock")
                },
            )
            assertEquals(null, transientLedger.observedQueueStateActive, "a thrown read must not cache false in ledger")
            assertTrue(
                StartModule.resolveQueueStateActive(transientLedger) {
                    calls++
                    true
                },
            )
            assertEquals(true, transientLedger.observedQueueStateActive)
            assertEquals(2, calls)

            // End-to-end through loadQueueState(..., throwOnError = true): a transient SQLite failure is
            // distinguishable from "no queue" (missing db or active=false) and never poisons the ledger cache.
            val tmpDir = java.nio.file.Files.createTempDirectory("queue-state-load").toFile()
            try {
                val stubContext =
                    object : android.content.ContextWrapper(null) {
                        override fun getFilesDir(): File = tmpDir
                        override fun getApplicationContext(): android.content.Context = this
                    }
                val noDbLedger = ledger(queueEnabled = true, total = 3)
                assertFalse(
                    StartModule.resolveQueueStateActive(noDbLedger) {
                        StartModule.loadQueueState(stubContext, throwOnError = true) != null
                    },
                )
                assertEquals(false, noDbLedger.observedQueueStateActive, "absent settings.db is a clean 'no queue' result and caches false")

                val dbFile = File(tmpDir, "SQLite/settings.db")
                dbFile.parentFile.mkdirs()
                dbFile.writeText("stub")

                assertEquals(
                    null,
                    StartModule.loadQueueState(stubContext, throwOnError = false),
                    "default loadQueueState(context) still returns null on failure for non-caching callers",
                )
                val ctxFailureLedger = ledger(queueEnabled = true, total = 3)
                assertFalse(
                    StartModule.resolveQueueStateActive(ctxFailureLedger) {
                        StartModule.loadQueueState(stubContext, throwOnError = true) != null
                    },
                )
                assertEquals(
                    null,
                    ctxFailureLedger.observedQueueStateActive,
                    "loadQueueState(context, throwOnError = true) must propagate read failure so false is not cached",
                )

                val dbFailureLedger = ledger(queueEnabled = true, total = 3)
                var failQuery = true
                val activeRows =
                    mapOf(
                        "active" to "true",
                        "currentRun" to "2",
                        "totalRuns" to "3",
                        "timestamp" to "1000",
                        "phase" to StartModule.PHASE_CAREER,
                    )
                assertEquals(
                    null,
                    StartModule.loadQueueState(tmpDir, { throw IllegalStateException("sqlite busy") }, nowMs = 1_500L, throwOnError = false),
                    "default loadQueueState still returns null on failure for non-caching callers",
                )
                assertFalse(
                    StartModule.resolveQueueStateActive(dbFailureLedger) {
                        StartModule.loadQueueState(
                            filesDir = tmpDir,
                            queryRows = {
                                if (failQuery) throw IllegalStateException("sqlite busy")
                                activeRows
                            },
                            nowMs = 1_500L,
                            throwOnError = true,
                        ) != null
                    },
                )
                assertEquals(null, dbFailureLedger.observedQueueStateActive, "transient loadQueueState failure must not cache false")
                failQuery = false
                assertTrue(
                    StartModule.resolveQueueStateActive(dbFailureLedger) {
                        StartModule.loadQueueState(tmpDir, { activeRows }, nowMs = 1_500L, throwOnError = true) != null
                    },
                )
                assertEquals(true, dbFailureLedger.observedQueueStateActive)
            } finally {
                tmpDir.deleteRecursively()
            }
        }

        @Test
        fun `rejected Resume tap on Continue Career preserves careerResumed and keeps queue state intact`() {
            val unsafeClass = Class.forName("sun.misc.Unsafe")
            val theUnsafe = unsafeClass.getDeclaredField("theUnsafe").apply { isAccessible = true }.get(null)
            val navigator = unsafeClass.getMethod("allocateInstance", Class::class.java).invoke(theUnsafe, CareerLaunchNavigator::class.java) as CareerLaunchNavigator
            CareerLaunchNavigator::class.java.getDeclaredField("rosterSelectionPending").apply { isAccessible = true }.setBoolean(navigator, true)

            val stepResult =
                navigator.stepContinueCareerDialog(
                    clickResume = { false },
                    waitAfterClick = {},
                    isResumeStillVisible = { true },
                )
            assertTrue(stepResult is CareerLaunchNavigator.TransitionResult.Failed)
            assertTrue(navigator.careerResumed, "seeing Continue Career must mark careerResumed even when Resume tap is rejected")
            val rosterPending = CareerLaunchNavigator::class.java.getDeclaredField("rosterSelectionPending").apply { isAccessible = true }.getBoolean(navigator)
            assertFalse(rosterPending, "rosterSelectionPending must be cleared once Continue Career is seen")

            val navResult =
                NavigationResult(
                    success = false,
                    lastDetectedState = CareerLaunchNavigator.LaunchScreenState.CONTINUE_CAREER_DIALOG.name,
                    failureReason = (stepResult as CareerLaunchNavigator.TransitionResult.Failed).reason,
                    careerResumed = navigator.careerResumed,
                )
            val careerStarted =
                com.steve1316.uma_android_automation.bot.Game.careerStartedBeforeNavFailure(
                    careerInFlight = false,
                    careerLaunched = false,
                    onTrainingSelection = false,
                    navResultCareerLaunched = navResult.careerLaunched,
                    navResultCareerResumed = navResult.careerResumed,
                    navCareerStarted = navigator.careerStartTapped || navigator.careerResumed,
                    observedInCareerScreen = false,
                )
            assertTrue(careerStarted, "failed Resume tap must report careerStarted = true")
            val taskError =
                TaskResult.Error(
                    code = TaskResultCode.TASK_RESULT_QUEUE_NAVIGATION_FAILED,
                    message = navResult.failureReason,
                    careerStarted = careerStarted,
                )
            assertFalse(
                StartModule.navigationFailedBeforeCareer(taskError, careerInFlight = false),
                "rejected Resume tap on Continue Career must not clear or rewind queue state as pre-career",
            )
            assertTrue(
                navigationLeftCareer(careerExpected = false || navResult.careerResumed, navResult),
                "cold-start Continue Career with rejected Resume tap must report career in flight",
            )
            val navSrc = source("$main/CareerLaunchNavigator.kt")
            val failedBlock = navSrc.substringAfter("is TransitionResult.Failed -> {").substringBefore("val screenshotPath = captureFailureScreenshot(\"timeout\")")
            assertTrue(failedBlock.contains("careerResumed = careerResumed,"), "navigate() Failed result must carry careerResumed")
        }
    }
}
