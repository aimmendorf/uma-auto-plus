package com.steve1316.uma_android_automation

import com.steve1316.uma_android_automation.bot.CareerEndKey
import com.steve1316.uma_android_automation.bot.clearCareerEndKeyCreditIfMatches
import com.steve1316.uma_android_automation.bot.markCareerEndKeyCredited
import com.steve1316.uma_android_automation.bot.markCareerEndKeyCreditedIfMatches
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.json.JSONObject
import java.io.File

/**
 * A Finish the game never took (the daily reset bounced it) leaves the finished career in the slot. The finalize and the launch after a
 * finished career stop on that proof, keep the career, and point Start back at the run that played it.
 */
@DisplayName("Career still in progress after its Finish")
class CareerNotFinishedTest {
    private val unread: () -> Boolean = { throw AssertionError("the slot was read when it could not decide") }

    @Nested
    @DisplayName("decision")
    inner class Decision {
        @Test
        fun `the in-progress wordmark on Home after a finished career means the Finish did not land`() {
            assertTrue(careerStillInSlotAfterFinish(followsFinishedCareer = true, newCareerLaunched = false) { true })
        }

        @Test
        fun `a plain Home after a finished career is a finished career`() {
            assertFalse(careerStillInSlotAfterFinish(followsFinishedCareer = true, newCareerLaunched = false) { false })
        }

        @Test
        fun `a launch that follows no finished career resumes the slot as before, without reading it`() {
            assertFalse(careerStillInSlotAfterFinish(followsFinishedCareer = false, newCareerLaunched = false, careerInSlot = unread))
        }

        @Test
        fun `a career this navigation launched itself is never mistaken for the finished one`() {
            assertFalse(careerStillInSlotAfterFinish(followsFinishedCareer = true, newCareerLaunched = true, careerInSlot = unread))
        }
    }

    @Nested
    @DisplayName("the launch latch")
    inner class LaunchLatch {
        /** The navigator's flag after a launch latch fires at each step of [homeSeenAtLatch]. */
        private fun launched(finalizeToHome: Boolean, vararg homeSeenAtLatch: Boolean) = homeSeenAtLatch.any { launchesNewCareer(finalizeToHome, homeSeen = it) }

        @Test
        fun `a finalize still halts on the wordmark after the relaunched game's intro latched before Home, as at a daily reset bounce`() {
            val latched = launched(finalizeToHome = true, false, false)
            assertTrue(careerStillInSlotAfterFinish(followsFinishedCareer = true, newCareerLaunched = latched) { true })
        }

        @Test
        fun `a finalize never launches a career, even with a latch after Home`() {
            assertFalse(launchesNewCareer(finalizeToHome = true, homeSeen = true))
        }

        @Test
        fun `the launch after a finished career with rotation off still halts when the intro latched before Home`() {
            val latched = launched(finalizeToHome = false, false)
            assertTrue(careerStillInSlotAfterFinish(followsFinishedCareer = true, newCareerLaunched = latched) { true })
        }

        @Test
        fun `a career the launch started after Home is never mistaken for the finished one`() {
            val latched = launched(finalizeToHome = false, false, true)
            assertFalse(careerStillInSlotAfterFinish(followsFinishedCareer = true, newCareerLaunched = latched, careerInSlot = unread))
        }

        @Test
        fun `the checks read this flag, set only at the launch latch and reset per navigation`() {
            val navigator = source("$main/CareerLaunchNavigator.kt")
            assertFalse(navigator.contains("careerStillInSlotAfterFinish(followsFinishedCareer, careerLaunchInitiated)"), "the latch alone fires on the relaunch intro")
            assertEquals(6, Regex(Regex.escape("careerStillInSlotAfterFinish(followsFinishedCareer, newCareerLaunched)")).findAll(navigator).count())
            val latchHelper = navigator.indexOf("internal fun applyLaunchStateLatch(")
            assertTrue(latchHelper >= 0, "applyLaunchStateLatch helper exists")
            assertTrue(
                navigator.substring(latchHelper).contains("newCareerLaunched = current.newCareerLaunched || launchesNewCareer(finalizeToHomeMode, homeSeen = launchFlowEntered),"),
                "newCareerLaunched is gated by launchesNewCareer inside applyLaunchStateLatch",
            )
            assertEquals(1, Regex(Regex.escape("newCareerLaunched = updatedLatch.newCareerLaunched")).findAll(navigator).count(), "assigned only from applyLaunchStateLatch")
            assertEquals(0, Regex(Regex.escape("newCareerLaunched = true")).findAll(navigator).count(), "never assigned true directly")
            assertTrue(navigator.contains("careerLaunchInitiated = false\n        newCareerLaunched = false\n"), "reset with the latch")
        }
    }

    @Nested
    @DisplayName("navigator wiring")
    inner class NavigatorWiring {
        private val navigator by lazy { source("$main/CareerLaunchNavigator.kt") }

        @Test
        fun `the finalize Home branch reads both wordmarks before it reports success`() {
            val branch = navigator.substring(navigator.indexOf("LaunchScreenState.HOME_SCREEN ->"), navigator.indexOf("LaunchScreenState.QUICK_MODE_PROMPT -> handleQuickModePrompt()"))
            val check = branch.indexOf("if (careerStillInSlotAfterFinish(followsFinishedCareer, newCareerLaunched) { homeShowsCareerInProgress() }) {")
            assertTrue(check >= 0, "Home consults the slot")
            assertTrue(check < branch.indexOf("careerNotFinished(") && branch.indexOf("careerNotFinished(") < branch.indexOf("} else if (finalizeToHomeMode) {"), "the stop comes before the finalize success")
            assertTrue(branch.indexOf("} else if (finalizeToHomeMode) {") < branch.indexOf("TransitionResult.Success"), "a plain Home still ends the finalize")
            assertTrue(branch.contains("handleHomeScreen()"), "and still launches the next career")
            val read = body(navigator, "private fun homeShowsCareerInProgress(): Boolean {")
            assertTrue(read.contains("ButtonCareerHomeTextActive.check(iu, sourceBitmap = bitmap) || ButtonCareerHomeTextEvent.check(iu, sourceBitmap = bitmap)"))
            val first = read.indexOf("if (!wordmark(iu.getSourceBitmap())) return false")
            assertTrue(first in 0 until read.indexOf("waitSafe(1.0)") && read.indexOf("waitSafe(1.0)") < read.indexOf("return wordmark(iu.getSourceBitmap())"), "two fresh captures")
        }

        @Test
        fun `Continue Career after a finished career stops before Resume, in both modes`() {
            val handler = body(navigator, "private fun handleContinueCareerDialog(): TransitionResult {")
            val stop = handler.indexOf("if (careerStillInSlotAfterFinish(followsFinishedCareer, newCareerLaunched) { true }) {")
            assertTrue(stop >= 0 && stop < handler.indexOf("ButtonResume.click(iu)"), "no Resume into the next slot")
            assertTrue(handler.substring(stop).startsWith("if (careerStillInSlotAfterFinish(followsFinishedCareer, newCareerLaunched) { true }) {\n            return careerNotFinished("))
            assertTrue(
                navigator.contains("followsFinishedCareer = previousCareerComplete"),
                "followsFinishedCareer must come from the caller's previousCareerComplete flag, not mutable general/scenario",
            )
            assertFalse(
                navigator.contains("followsFinishedCareer = (finalizeToHome || previousCareerComplete)"),
                "misc finalizeToHome must never infer followsFinishedCareer from finalizeToHome or mutable scenario",
            )
        }

        @Test
        fun `ACTIVE_TRAINING_MENU stops with CAREER_NOT_FINISHED after a career and refuses misc finalizeToHome without CAREER_NOT_FINISHED`() {
            val branch = navigator.substring(navigator.indexOf("LaunchScreenState.ACTIVE_TRAINING_MENU ->"), navigator.indexOf("LaunchScreenState.CONTINUE_CAREER_DIALOG -> handleContinueCareerDialog()"))
            val check = branch.indexOf("if (careerStillInSlotAfterFinish(followsFinishedCareer, newCareerLaunched) { true }) {")
            val finalizeGuard = branch.indexOf("} else if (finalizeToHomeMode) {")
            val success = branch.indexOf("TransitionResult.Success")
            assertTrue(check in 0 until finalizeGuard, "ACTIVE_TRAINING_MENU must check careerStillInSlotAfterFinish before finalizeToHomeMode")
            assertTrue(finalizeGuard in 0 until success, "ACTIVE_TRAINING_MENU must refuse finalizeToHomeMode before TransitionResult.Success")
            assertEquals(1, Regex("careerNotFinished\\(").findAll(branch.substring(check, finalizeGuard)).count(), "finished career path must stop with CAREER_NOT_FINISHED")
            val miscGuard = branch.substring(finalizeGuard, success)
            assertFalse(miscGuard.contains("careerNotFinished("), "misc finalizeToHome must not report CAREER_NOT_FINISHED")
            assertTrue(miscGuard.contains("reasonKey = STUCK_ON_SCREEN"), "misc finalizeToHome on an active career must fail as STUCK_ON_SCREEN")
        }

        @Test
        fun `finalizeToHome refuses career launch, Resume, TP restore, and misc career-end screens without tapping them`() {
            val alwaysRefusedWithStuck =
                setOf(
                    CareerLaunchNavigator.LaunchScreenState.SCENARIO_SELECT,
                    CareerLaunchNavigator.LaunchScreenState.TRAINEE_SELECT_SCREEN,
                    CareerLaunchNavigator.LaunchScreenState.LEGACY_SELECT_SCREEN,
                    CareerLaunchNavigator.LaunchScreenState.SUPPORT_DECK_SCREEN,
                    CareerLaunchNavigator.LaunchScreenState.PRE_RUN_CONFIRMATION,
                    CareerLaunchNavigator.LaunchScreenState.QUICK_MODE_PROMPT,
                    CareerLaunchNavigator.LaunchScreenState.TP_RESTORE_DIALOG,
                    CareerLaunchNavigator.LaunchScreenState.RECOVER_TP_QUANTITY,
                )
            val inCareerStates =
                setOf(
                    CareerLaunchNavigator.LaunchScreenState.ACTIVE_TRAINING_MENU,
                    CareerLaunchNavigator.LaunchScreenState.CONTINUE_CAREER_DIALOG,
                    CareerLaunchNavigator.LaunchScreenState.TRAINING_SELECTION_SCREEN,
                    CareerLaunchNavigator.LaunchScreenState.MID_CAREER_SKILL_SCREEN,
                    CareerLaunchNavigator.LaunchScreenState.PURCHASE_ALARM_CLOCK_DIALOG,
                )
            val careerEndStates =
                setOf(
                    CareerLaunchNavigator.LaunchScreenState.CAREER_SUMMARY,
                    CareerLaunchNavigator.LaunchScreenState.CAREER_END_SKILL_SCREEN,
                    CareerLaunchNavigator.LaunchScreenState.COMPLETE_CAREER_CONFIRMATION,
                    CareerLaunchNavigator.LaunchScreenState.SPARKS_SCREEN,
                    CareerLaunchNavigator.LaunchScreenState.CONFIRM_REROLL_DIALOG,
                    CareerLaunchNavigator.LaunchScreenState.SPARKS_REROLL_TP_PROMPT,
                    CareerLaunchNavigator.LaunchScreenState.SPARKS_REROLLED_RESULT,
                    CareerLaunchNavigator.LaunchScreenState.SPARK_SELECTION_INTRO,
                    CareerLaunchNavigator.LaunchScreenState.SPARK_SELECTION_PAGER,
                    CareerLaunchNavigator.LaunchScreenState.SPARK_SELECTION_CONFIRMATION,
                    CareerLaunchNavigator.LaunchScreenState.SPARKS_KEEP_CONFIRMATION,
                    CareerLaunchNavigator.LaunchScreenState.SKILL_EVOLUTION_DIALOG,
                    CareerLaunchNavigator.LaunchScreenState.SKILL_EVOLUTION_CUT_IN,
                    CareerLaunchNavigator.LaunchScreenState.CAREER_COMPLETE_DIALOG,
                    CareerLaunchNavigator.LaunchScreenState.VETERAN_UMAMUSUME_MAX,
                )
            for (state in CareerLaunchNavigator.LaunchScreenState.entries) {
                val afterCareer = CareerLaunchNavigator.finalizeToHomeRefusalReason(state, followsFinishedCareer = true)
                val miscRecovery = CareerLaunchNavigator.finalizeToHomeRefusalReason(state, followsFinishedCareer = false)
                when (state) {
                    in inCareerStates -> {
                        assertEquals("CAREER_NOT_FINISHED", afterCareer, "career finalize must halt with CAREER_NOT_FINISHED on $state")
                        assertEquals("STUCK_ON_SCREEN", miscRecovery, "misc finalizeToHome must refuse $state as STUCK_ON_SCREEN")
                    }
                    in alwaysRefusedWithStuck -> {
                        assertEquals("STUCK_ON_SCREEN", afterCareer, "career finalize must refuse launch/spend screen $state")
                        assertEquals("STUCK_ON_SCREEN", miscRecovery, "misc finalizeToHome must refuse launch/spend screen $state")
                    }
                    in careerEndStates -> {
                        assertNull(afterCareer, "career finalize must allow career-end state $state")
                        assertEquals("STUCK_ON_SCREEN", miscRecovery, "misc finalizeToHome must refuse player career-end state $state")
                    }
                    else -> {
                        assertNull(afterCareer, "career finalize should allow $state")
                        assertNull(miscRecovery, "misc finalizeToHome should allow $state")
                    }
                }
            }

            // Wiring checks: handleState calls finalizeToHomeRefusalReason before dispatching,
            // handleContinueCareerDialog refuses finalizeToHomeMode before ButtonResume.click,
            // handlePostRunResults refuses Complete Career in misc finalizeToHome,
            // handleTapToContinue never returns Success in finalizeToHomeMode,
            // and MiscTask gates recovery on finalFinalizeReachedHome.
            val handleState = body(navigator, "private fun handleState(state: LaunchScreenState, reuseLastLaunchSetup: Boolean, autoFillSupports: Boolean = false): TransitionResult {")
            assertTrue(handleState.indexOf("finalizeToHomeRefusalReason(state, followsFinishedCareer)") in 0 until handleState.indexOf("return when (state)"))

            val continueHandler = body(navigator, "private fun handleContinueCareerDialog(): TransitionResult {")
            assertTrue(continueHandler.indexOf("if (finalizeToHomeMode) {") in 0 until continueHandler.indexOf("ButtonResume.click(iu)"))

            val postRunHandler = body(navigator, "private fun handlePostRunResults(): TransitionResult {")
            val completeCheck = postRunHandler.indexOf("if (ButtonCompleteCareer.check(iu, sourceBitmap = bitmap)) {")
            assertTrue(completeCheck in 0 until postRunHandler.indexOf("if (finalizeToHomeMode && !followsFinishedCareer) {", completeCheck))

            val tapContinueHandler = body(navigator, "private fun handleTapToContinue(): TransitionResult {")
            assertTrue(tapContinueHandler.contains("if (!finalizeToHomeMode &&"))

            val betweenDialogHandler = body(navigator, "private fun handleBetweenRunDialog(): TransitionResult {")
            assertFalse(
                betweenDialogHandler.contains("allowAlarmClockPurchase"),
                "Purchase Alarm Clock must never be handled as a between-run dialog with an OK tap",
            )
            val alarmClockHandler = navigator.substringAfter("private fun handlePurchaseAlarmClockDialog(): TransitionResult =").substringBefore("\n\n")
            assertTrue(
                alarmClockHandler.contains("stepPurchaseAlarmClockDialog("),
                "Purchase Alarm Clock in navigation must route through stepPurchaseAlarmClockDialog without tapping OK",
            )

            val sparkConfirmBlock =
                navigator.substringAfter("if (sparkConfirmationStructurePresent(sparkSampler, bitmap.width, bitmap.height)) {")
                    .substringBefore("val pill = SparkTextNorm.confirmationPill(")
            assertTrue(
                sparkConfirmBlock.contains("if (finalizeToHomeMode && !followsFinishedCareer)") &&
                    sparkConfirmBlock.contains("return LaunchScreenState.SPARK_SELECTION_CONFIRMATION"),
                "misc finalizeToHome must route every Spark confirmation dialog (including Original Sparks) to refusal instead of falling through to POST_RUN_RESULTS",
            )

            val miscTask = source("$main/bot/misc/MiscTask.kt")
            assertTrue(miscTask.contains("it.navigate(reuseLastLaunchSetup = true, finalizeToHome = true, previousCareerComplete = false)"))
            assertTrue(miscTask.contains("if (!StartModule.finalFinalizeReachedHome(home.success, home.lastDetectedState))"))
        }

        @Test
        fun `the stop taps nothing and carries its own key`() {
            val stop = body(navigator, "private fun careerNotFinished(transition: String): TransitionResult.Failed {")
            assertTrue(stop.contains("reasonKey = \"CAREER_NOT_FINISHED\""))
            assertFalse(Regex("\\.tap|click\\(", RegexOption.IGNORE_CASE).containsMatchIn(stop), "no tap or click")
            assertTrue("CAREER_NOT_FINISHED" in REPORT_REASON_KEYS, "the stop has its own words for the player")
        }
    }

    @Nested
    @DisplayName("queue")
    inner class Queue {
        private val start by lazy { source("$main/StartModule.kt") }

        @Test
        fun `the halt saves CAREER for the run that played the career, not LAUNCHING`() {
            val halt = body(start, "fun haltCareerNotFinished(run: Int) {")
            assertTrue(
                halt.contains("applyCreditRevocation(") &&
                    halt.contains("revokeCareerEndCreditAndSaveQueueState(") &&
                    halt.contains("currentRun = run") &&
                    halt.contains("phase = PHASE_CAREER") &&
                    halt.contains("completedRuns = revokedCompletedRuns"),
            )
            assertFalse(halt.contains("PHASE_LAUNCHING"))
            assertTrue(halt.contains("ledger.haltEnd = SessionEnd.RUN_HALTED"))
            assertTrue(halt.contains("queueHaltRun = run\n"))
            assertTrue(halt.contains("queueHaltCareerInFlight = true"))
            assertTrue(halt.contains("lastCareerFinished = false"), "the queue does not report itself finished")
            assertTrue(
                halt.indexOf("val revokedCompletedRuns = (completedRuns - 1).coerceAtLeast(0)") in 0 until halt.indexOf("revokeCareerEndCreditAndSaveQueueState("),
                "the career is not counted as finished",
            )
        }

        @Test
        fun `a resume from that record re-enters the same run`() {
            val plan = StartModule.resumePlanFor(StartModule.PHASE_CAREER, currentRun = 2, savedCompletedRuns = 1)
            assertEquals(2, plan.startFromRun)
            assertEquals(1, plan.priorCompletedRuns)
        }

        @Test
        fun `the finalize, the stop after a career, career-to-misc finalize, and the launch of the next run all halt on it`() {
            val finalize = start.substring(start.indexOf("val finalizeResult = navigateWithDeadline(reuseLastLaunchSetup, finalizeToHome = true, previousCareerComplete = finishedCareer)"))
            val finalizeHalt = finalize.indexOf("} else if (enableRunQueue && finalizeResult.reasonKey == \"CAREER_NOT_FINISHED\") {")
            assertTrue(finalizeHalt in 0 until finalize.indexOf("ledger.finalizeStopKey = finalizeResult.reasonKey"), "a queue halts instead of reporting itself finished")
            assertTrue(finalize.substring(finalizeHalt).contains("haltCareerNotFinished(i)"))

            val stopAfterCareerSite = start.substringAfter("if (runFinished && stopAfterCareerRequested) {").substringBefore("fun finalizeCareerBeforeMisc(): Boolean {")
            val careerToMiscSite = start.substringAfter("fun finalizeCareerBeforeMisc(): Boolean {").substringBefore("val peekedNextScenario = peekNextRunScenario(")
            val nextCareerSite = start.substringAfter("BetweenRunNavigationMode.LAUNCH_NEXT_CAREER -> {")

            assertTrue(stopAfterCareerSite.contains("navigateWithDeadline(reuseLastLaunchSetup, finalizeToHome = true, previousCareerComplete = careerFinished)"))
            assertTrue(careerToMiscSite.contains("navigateWithDeadline(reuseLastLaunchSetup, finalizeToHome = true, previousCareerComplete = careerFinished)"))
            assertTrue(nextCareerSite.contains("navigateWithDeadline(nextReuse, previousCareerComplete = careerFinished, careerInFlight = careerInSlot)"))

            for ((label, site) in listOf(
                "stopAfterCareer" to stopAfterCareerSite,
                "careerToMisc" to careerToMiscSite,
                "launchNextCareer" to nextCareerSite,
            )) {
                val halt = site.indexOf("if (navResult.reasonKey == \"CAREER_NOT_FINISHED\") {\n")
                assertTrue(halt in 0 until site.indexOf("ledger.haltEnd = SessionEnd.NAVIGATION_FAILED_BETWEEN_RUNS"), label)
                assertTrue(site.substring(halt).lineSequence().drop(1).first().trim() == "haltCareerNotFinished(i)", label)
            }
        }

        @Test
        fun `the player reads why, that Start finishes it, and that finishing a queued career by hand can run an extra career`() {
            val halted = JSONObject().put("kind", "RUN_HALTED").put("queueEnabled", true).put("totalRuns", 2).put("runReached", 2).put("resumable", true).put("reasonKey", "CAREER_NOT_FINISHED")
            val text = queueReportText(halted)
            assertTrue(text.reason.startsWith("The queue stopped during run 2 of 2: the game's daily reset"))
            assertTrue(text.reason.contains("The career is kept, and Start finishes it."))
            assertTrue(text.reason.endsWith("Finishing it by hand instead can make the queue play an extra career."))
            val single = JSONObject().put("kind", "SINGLE_RUN_ENDED").put("queueEnabled", false).put("totalRuns", 1).put("finalizeStopKey", "CAREER_NOT_FINISHED")
            val singleText = queueReportText(single)
            assertEquals("Career not finished", singleText.title)
            assertTrue(singleText.reason.endsWith("The career is kept, and Start finishes it."))
        }

        @Test
        fun `single-run CAREER_NOT_FINISHED revokes completed count and credit and reports finishLost with careerInFlight`() {
            val ledger =
                SessionLedger("single-cnf", 1_000L, "9.9.9", 1).apply {
                    queueEnabled = false
                    totalRuns = 1
                    completedRuns = 0
                    addRun(RunRecord(1, 0L, 0L, "TASK_RESULT_COMPLETE", "Oguri_Cap", "URA Finale", "COMPLETED", 75))
                    markFinishLost(1)
                    finalizeStopKey = "CAREER_NOT_FINISHED"
                }
            val facts = ledger.facts(stopRequested = false, stopByBot = false, serviceRunning = true, queueStateActive = false)
            assertTrue(facts.lastRunIncomplete, "a finishLost single run must set lastRunIncomplete so careerInFlight is true")
            val verdict = classifySessionEnd(facts)
            assertEquals(SessionEnd.SINGLE_RUN_ENDED, verdict.end)
            assertTrue(verdict.careerInFlight, "single-run CAREER_NOT_FINISHED must report careerInFlight=true")
            val reportJson = ledger.report(verdict, 2_000L).toJson()
            assertEquals(0, reportJson.getInt("completedRuns"))
            assertTrue(reportJson.getJSONArray("runs").getJSONObject(0).getBoolean("finishLost"))
            assertEquals("Career not finished", queueReportText(reportJson).title)

            val finalize = start.substring(start.indexOf("val finalizeResult = navigateWithDeadline(reuseLastLaunchSetup, finalizeToHome = true, previousCareerComplete = finishedCareer)"))
            val singleBranch = finalize.substringAfter("} else if (enableRunQueue && finalizeResult.reasonKey == \"CAREER_NOT_FINISHED\") {").substringAfter("} else {")
            assertTrue(singleBranch.contains("if (finalizeResult.reasonKey == \"CAREER_NOT_FINISHED\") {"))
            assertTrue(singleBranch.contains("completedRuns = (completedRuns - 1).coerceAtLeast(0)"))
            assertTrue(singleBranch.contains("clearPersistedCareerEndCredit(context, currentRunCareerEndKey, i)"))
            assertTrue(singleBranch.contains("ledger.markFinishLost(i)"))

            // Scoped SQLite credit marking and revocation: if the current run wrote no CareerEndKey
            // (for example final fan OCR failed), neither marking nor revoking may touch an earlier
            // career's key, even for the same trainee and scenario.
            val prevDifferentTrainee = markCareerEndKeyCredited(CareerEndKey("King_Halo", "Grandmasters", 180_000, 1_000L), 1)!!
            assertNull(markCareerEndKeyCreditedIfMatches(prevDifferentTrainee, expected = null, creditedRun = 1))
            assertNull(clearCareerEndKeyCreditIfMatches(prevDifferentTrainee, expected = null))

            val prevSameTrainee = markCareerEndKeyCredited(CareerEndKey("Oguri_Cap", "URA_Finale", 210_000, 1_000L), 2)!!
            assertNull(markCareerEndKeyCreditedIfMatches(prevSameTrainee, expected = null, creditedRun = 1))
            assertNull(clearCareerEndKeyCreditIfMatches(prevSameTrainee, expected = null))

            val currentKey = CareerEndKey("Oguri_Cap", "URA_Finale", 240_000, 5_000L)
            assertNull(markCareerEndKeyCreditedIfMatches(prevSameTrainee, expected = currentKey, creditedRun = 1))
            assertNull(clearCareerEndKeyCreditIfMatches(prevSameTrainee, expected = currentKey))

            val markedCurrent = markCareerEndKeyCreditedIfMatches(currentKey, expected = currentKey, creditedRun = 1)
            assertNotNull(markedCurrent)
            assertTrue(markedCurrent!!.credited)
            assertEquals(1, markedCurrent.creditedRun)
            val clearedCurrent = clearCareerEndKeyCreditIfMatches(markedCurrent, expected = currentKey)
            assertNotNull(clearedCurrent)
            assertFalse(clearedCurrent!!.credited)
            assertNull(clearedCurrent.creditedRun)

            val markHelper = body(start, "internal fun markPersistedCareerEndCredited(")
            val clearDbHelper = body(start, "private fun clearCareerEndCreditInDb(")
            assertTrue(markHelper.contains("markCareerEndKeyCreditedIfMatches(saved, expectedKey, creditedRun)"))
            assertTrue(clearDbHelper.contains("clearCareerEndKeyCreditIfMatches(saved, expectedKey, expectedCreditedRun)"))
        }

        @Test
        fun `single-run CAREER_NOT_FINISHED revocation keeps ledger intact when SQLite clear fails`() {
            val ledger =
                SessionLedger("single-revoke", 1_000L, "1.10.3", 10).apply {
                    queueEnabled = false
                    totalRuns = 1
                    addRun(RunRecord(1, 1_000L, 2_000L, "TASK_RESULT_COMPLETE", null, null, "COMPLETED", 75))
                    completedRuns = 1
                }
            var completedRuns = 1
            var failureCalls = 0
            val failedRevoke =
                StartModule.applySingleRunCreditRevocation(
                    revokePersisted = { false },
                    onRevoked = {
                        completedRuns = (completedRuns - 1).coerceAtLeast(0)
                        ledger.completedRuns = completedRuns
                        ledger.markFinishLost(1)
                    },
                    onFailure = { failureCalls++ },
                )
            assertFalse(failedRevoke, "failed SQLite clear must abort single-run credit revocation")
            assertEquals(1, completedRuns, "completedRuns must stay aligned with SQLite on failed clear")
            assertEquals(1, ledger.completedRuns, "ledger.completedRuns must not decrement on failed clear")
            assertFalse(ledger.openJson(now = 2_500L).getJSONArray("runs").getJSONObject(0).optBoolean("finishLost"))
            assertEquals(1, failureCalls)

            val okRevoke =
                StartModule.applySingleRunCreditRevocation(
                    revokePersisted = { true },
                    onRevoked = {
                        completedRuns = (completedRuns - 1).coerceAtLeast(0)
                        ledger.completedRuns = completedRuns
                        ledger.markFinishLost(1)
                    },
                    onFailure = { failureCalls++ },
                )
            assertTrue(okRevoke)
            assertEquals(0, completedRuns)
            assertEquals(0, ledger.completedRuns)
            assertTrue(ledger.openJson(now = 2_500L).getJSONArray("runs").getJSONObject(0).optBoolean("finishLost"))
            assertEquals(1, failureCalls)

            val clearHelper = body(start, "internal fun clearPersistedCareerEndCredit(")
            assertTrue(clearHelper.contains("): Boolean"), "clearPersistedCareerEndCredit must return Boolean from runQueueStateTransaction")
            val singleBranch =
                start
                    .substring(start.indexOf("val finalizeResult = navigateWithDeadline(reuseLastLaunchSetup, finalizeToHome = true, previousCareerComplete = finishedCareer)"))
                    .substringAfter("} else if (enableRunQueue && finalizeResult.reasonKey == \"CAREER_NOT_FINISHED\") {")
                    .substringAfter("} else {")
            assertTrue(singleBranch.contains("applySingleRunCreditRevocation("))
        }

        @Test
        fun `single-run CAREER_NOT_FINISHED still marks lastRunIncomplete and careerInFlight when SQLite credit clear fails`() {
            val ledger =
                SessionLedger("single-revoke-failed-report", 1_000L, "1.10.3", 10).apply {
                    queueEnabled = false
                    totalRuns = 1
                    addRun(RunRecord(1, 1_000L, 2_000L, "TASK_RESULT_COMPLETE", "Oguri_Cap", "Oguri Cap", "COMPLETED", 75))
                    completedRuns = 1
                    finalizeStopKey = "CAREER_NOT_FINISHED"
                }
            val facts = ledger.facts(stopRequested = false, stopByBot = false, serviceRunning = true, queueStateActive = false)
            assertTrue(facts.lastRunIncomplete, "finalizeStopKey=CAREER_NOT_FINISHED must mark lastRunIncomplete even when markFinishLost was skipped")
            val verdict = classifySessionEnd(facts)
            assertEquals(SessionEnd.SINGLE_RUN_ENDED, verdict.end)
            assertTrue(verdict.careerInFlight, "single-run CAREER_NOT_FINISHED must report careerInFlight=true even when SQLite credit clear failed")
            val reportJson = ledger.report(verdict, 2_500L).toJson()
            assertEquals("Career not finished", queueReportText(reportJson).title)
        }

        @Test
        fun `between-run navigation on a mid-career skill list halts with CAREER_NOT_FINISHED without tapping Reset or Back`() {
            var resumedCalled = false
            var exitCalled = false
            val betweenRun =
                CareerLaunchNavigator.stepMidCareerSkillScreen(
                    followsFinishedCareer = true,
                    newCareerLaunched = false,
                    onCareerNotFinished = {
                        CareerLaunchNavigator.TransitionResult.Failed(
                            reason = "career still in progress",
                            transition = "MID_CAREER_SKILL_SCREEN -> (the career is still in progress)",
                            reasonKey = "CAREER_NOT_FINISHED",
                        )
                    },
                    onCareerResumedInFlight = { resumedCalled = true },
                    exitSkillList = {
                        exitCalled = true
                        CareerLaunchNavigator.TransitionResult.Continue
                    },
                )
            val failed = betweenRun as CareerLaunchNavigator.TransitionResult.Failed
            assertEquals("CAREER_NOT_FINISHED", failed.reasonKey)
            assertFalse(resumedCalled, "between-run unfinished career must not mark careerResumed")
            assertFalse(exitCalled, "between-run unfinished career must never tap Reset, Back, or OK")

            // Once a new career was launched in this navigation, exiting a mid-career skill list is allowed.
            val afterNewLaunch =
                CareerLaunchNavigator.stepMidCareerSkillScreen(
                    followsFinishedCareer = true,
                    newCareerLaunched = true,
                    onCareerNotFinished = { throw AssertionError("should not halt after newCareerLaunched=true") },
                    onCareerResumedInFlight = { resumedCalled = true },
                    exitSkillList = {
                        exitCalled = true
                        CareerLaunchNavigator.TransitionResult.Continue
                    },
                )
            assertEquals(CareerLaunchNavigator.TransitionResult.Continue, afterNewLaunch)
            assertTrue(resumedCalled)
            assertTrue(exitCalled)
        }

        @Test
        fun `discovering an in-flight career on a mid-career skill list suppresses launch Quick Mode and between-run relaunch`() {
            var careerResumed = false
            var rosterSelectionPending = true
            val result =
                CareerLaunchNavigator.stepMidCareerSkillScreen(
                    followsFinishedCareer = false,
                    newCareerLaunched = false,
                    onCareerNotFinished = { throw AssertionError("unexpected halt on resume") },
                    onCareerResumedInFlight = {
                        careerResumed = true
                        rosterSelectionPending = false
                    },
                    exitSkillList = { CareerLaunchNavigator.TransitionResult.Continue },
                )
            assertEquals(CareerLaunchNavigator.TransitionResult.Continue, result)
            assertTrue(careerResumed)
            assertFalse(rosterSelectionPending)
            assertFalse(
                com.steve1316.uma_android_automation.utils.isLaunchQuickModePrompt(
                    resumingInProgressCareer = careerResumed,
                    skipToggleAlreadyDone = false,
                    previousCareerScreensAhead = false,
                ),
                "Skip pill after discovering a mid-career Skill List must not be treated as launch Quick Mode",
            )

            val recovery = BetweenRunRecovery(coldStartOnHome = true, previousCareerComplete = false, finalizeToHome = false, campaignOwnsCareer = false)
            assertTrue(recovery.noCareerInFlight(careerLaunchInitiated = false))
            recovery.onScreen(CareerLaunchNavigator.LaunchScreenState.MID_CAREER_SKILL_SCREEN)
            assertFalse(recovery.noCareerInFlight(careerLaunchInitiated = false), "MID_CAREER_SKILL_SCREEN proves an occupied slot")
            assertFalse(recovery.mayTapTitleScreen(careerLaunchInitiated = false))
            assertFalse(recovery.mayRestartUnresponsiveGame(careerLaunchInitiated = false))
        }
    }

    private val main = "android/app/src/main/java/com/steve1316/uma_android_automation"

    private fun body(text: String, signature: String): String {
        val start = text.indexOf(signature)
        assertTrue(start >= 0, signature)
        var depth = 0
        for (i in start until text.length) {
            when (text[i]) {
                '{' -> depth++
                '}' -> if (--depth == 0) return text.substring(start, i + 1)
            }
        }
        throw AssertionError("unbalanced: $signature")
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
