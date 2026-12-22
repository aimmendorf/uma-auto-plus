package com.steve1316.uma_android_automation

import com.steve1316.uma_android_automation.bot.CareerEndKey
import com.steve1316.uma_android_automation.bot.TaskResult
import com.steve1316.uma_android_automation.bot.TaskResultCode
import com.steve1316.uma_android_automation.bot.careerEndAlreadyRecorded
import com.steve1316.uma_android_automation.bot.careerEndKeyAlreadyCredited
import com.steve1316.uma_android_automation.bot.careerEndKeyValue
import com.steve1316.uma_android_automation.bot.clearCareerEndKeyCredit
import com.steve1316.uma_android_automation.bot.markCareerEndKeyCredited
import com.steve1316.uma_android_automation.bot.parseCareerEndKey
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.File

/** Runs the queue's real duplicate-credit check on a run that ended with Stop requested, so nothing is relaunched. */
internal fun resolveCareerEndCreditOfStoppedRun(
    resultCode: TaskResultCode = TaskResultCode.TASK_RESULT_COMPLETE,
    seqBeforeRun: Long = 10L,
    seqAfterRun: Long = 11L,
    alreadyRecorded: Boolean = true,
    priorCareerAlreadyCredited: Boolean = true,
    reentersCreditedEnd: Boolean = false,
): StartModule.Companion.DuplicateCareerEndResolution {
    val unsafeClass = Class.forName("sun.misc.Unsafe")
    val theUnsafe = unsafeClass.getDeclaredField("theUnsafe").apply { isAccessible = true }.get(null)
    val module = unsafeClass.getMethod("allocateInstance", Class::class.java).invoke(theUnsafe, StartModule::class.java)
    val resolver = StartModule::class.java.declaredMethods.single { it.name == "resolveDuplicateCareerEndCredit" }.apply { isAccessible = true }
    val prevSeq = StartModule.lastCareerEndSeq
    val prevRecorded = StartModule.lastCareerEndAlreadyRecorded
    try {
        StartModule.lastCareerEndSeq = seqAfterRun
        StartModule.lastCareerEndAlreadyRecorded = alreadyRecorded
        val result = if (resultCode == TaskResultCode.TASK_RESULT_COMPLETE) TaskResult.Success(resultCode, "done") else TaskResult.Error(resultCode, "failed")
        return resolver.invoke(
            module,
            2, // runIndex
            seqBeforeRun,
            result,
            true, // initialCareerInFlight
            priorCareerAlreadyCredited,
            reentersCreditedEnd,
            true, // stopRequested
            false, // skipRequested
            StartModule.Companion.RotationConfig(enabled = false, switchEvery = 1, inGameNames = emptyList()),
            true, // reuseLastLaunchSetup
            SessionLedger("session", startedAt = 0L, appVersion = "", pid = 1),
            0,
            0,
            0,
            null,
        ) as StartModule.Companion.DuplicateCareerEndResolution
    } finally {
        StartModule.lastCareerEndSeq = prevSeq
        StartModule.lastCareerEndAlreadyRecorded = prevRecorded
    }
}

/**
 * End-to-end composition tests for the duplicate career-end credit window.
 *
 * Composes the real pure decisions in the Start loop's order across every trigger:
 * - player Stop during duplicate finalize then Start
 * - process kill right after the loop top saves `PHASE_CAREER(i)` then Start
 * - `UNSPENT_SKILL_POINTS` or `CAREER_NOT_FINISHED` finalize failure at the resolver under both `stopOnError` values
 * - fresh non-resumed queue started on an already-credited end screen within 24 hours
 * - game restart during `PHASE_LAUNCHING` where cold-start taps Continue Career / Resume
 * - `CAREER_NOT_FINISHED` resume (credit revoked) still crediting the career once to its own run
 */
class DuplicateCareerEndWindowTest {
    private val now = 1_800_000_000_000L
    private val careerX = CareerEndKey("King_Halo", "Grandmasters", fans = 180_000, atMs = now - 5 * 60 * 1000L)
    private val creditedRun1 = markCareerEndKeyCredited(careerX, creditedRun = 1)!!

    private fun startModuleSrc(): String {
        var dir: File? = File(System.getProperty("user.dir") ?: ".")
        repeat(5) {
            val a = File(dir, "src/main/java/com/steve1316/uma_android_automation/StartModule.kt")
            if (a.isFile) return a.readText().replace("\r\n", "\n")
            val b = File(dir, "android/app/src/main/java/com/steve1316/uma_android_automation/StartModule.kt")
            if (b.isFile) return b.readText().replace("\r\n", "\n")
            dir = dir?.parentFile
        }
        error("StartModule.kt not found")
    }

    private fun gameSrc(): String {
        var dir: File? = File(System.getProperty("user.dir") ?: ".")
        repeat(5) {
            val a = File(dir, "src/main/java/com/steve1316/uma_android_automation/bot/Game.kt")
            if (a.isFile) return a.readText().replace("\r\n", "\n")
            val b = File(dir, "android/app/src/main/java/com/steve1316/uma_android_automation/bot/Game.kt")
            if (b.isFile) return b.readText().replace("\r\n", "\n")
            dir = dir?.parentFile
        }
        error("Game.kt not found")
    }

    @Test
    fun `stop during the duplicate finalize restores PHASE_LAUNCHING and the next Start does not double-credit X`() {
        // Start 2: resume PHASE_LAUNCHING(1) -> run 2; persisted CareerEndKey knows X was credited to run 1.
        val plan2 = StartModule.resumePlanFor(StartModule.PHASE_LAUNCHING, 1, 1)
        assertEquals(2, plan2.startFromRun)
        val credited2 = careerEndKeyAlreadyCredited(creditedRun1, currentRun = plan2.startFromRun, resumedQueue = true)
        assertTrue(StartModule.isDuplicateCareerEndCredit(TaskResultCode.TASK_RESULT_COMPLETE, 4L, 5L, alreadyRecorded = true, credited2))

        // Player Stop during the duplicate finalize navigation: resolver returns a non-started nav error
        // with careerInFlight = false so resultForStoppedRun reports MANUALLY_STOPPED while
        // stopEndedRunLaunch restores PHASE_LAUNCHING(1) instead of leaving PHASE_CAREER(2).
        val stopped = StartModule.duplicateCareerEndInterruptResult(stopRequested = true, skipRequested = false)!!
        val effective = StartModule.resultForStoppedRun(stopped, null)
        assertEquals(TaskResultCode.TASK_RESULT_MANUALLY_STOPPED, effective.code)
        val stopEndedLaunch = StartModule.stopEndedRunLaunch(stopped, careerInFlight = false)
        assertTrue(stopEndedLaunch, "Stop before replacement career launch restores PHASE_LAUNCHING(1)")
        assertTrue(
            StartModule.keepsResumeRecordAfterStop(
                queueStopRequested = true,
                botStopReason = null,
                lastCareerFinished = false,
                stopLeftCareer = false,
                launchStopped = true,
            ),
        )

        // Start 3: whether resuming PHASE_LAUNCHING(1) or even PHASE_CAREER(2), X is still known to be credited to run 1.
        val plan3FromLaunching = StartModule.resumePlanFor(StartModule.PHASE_LAUNCHING, 1, 1)
        assertEquals(2, plan3FromLaunching.startFromRun)
        val credited3 = careerEndKeyAlreadyCredited(creditedRun1, currentRun = plan3FromLaunching.startFromRun, resumedQueue = true)
        assertTrue(
            StartModule.isDuplicateCareerEndCredit(TaskResultCode.TASK_RESULT_COMPLETE, 5L, 6L, alreadyRecorded = true, credited3),
            "X must remain flagged as duplicate on the next Start after mid-finalize Stop",
        )
    }

    @Test
    fun `process kill after loop top saves PHASE_CAREER(2) still detects duplicate X on the next Start`() {
        // Loop top overwrote disk with PHASE_CAREER(2, completedRuns = 1) before process death.
        val plan3 = StartModule.resumePlanFor(StartModule.PHASE_CAREER, 2, 1)
        assertEquals(2, plan3.startFromRun)
        assertEquals(1, plan3.priorCompletedRuns)

        // Persisted CareerEndKey survived process death with credited = true, creditedRun = 1 < 2.
        val roundTripped = parseCareerEndKey(careerEndKeyValue(creditedRun1))
        val alreadyRecorded = careerEndAlreadyRecorded(roundTripped, "King_Halo", "Grandmasters", 180_000, careerLaunched = false, completed = true, nowMs = now)
        assertTrue(alreadyRecorded)
        val credited3 = careerEndKeyAlreadyCredited(roundTripped, currentRun = plan3.startFromRun, resumedQueue = true)
        assertTrue(
            StartModule.isDuplicateCareerEndCredit(TaskResultCode.TASK_RESULT_COMPLETE, 5L, 6L, alreadyRecorded, credited3),
            "process kill after loop-top PHASE_CAREER(2) must still detect X as already credited to run 1",
        )
    }

    @Test
    fun `failed duplicate finalize (UNSPENT_SKILL_POINTS or CAREER_NOT_FINISHED) keeps run 2 pending under both stopOnError values and reports slot occupied`() {
        for (reasonKey in listOf("UNSPENT_SKILL_POINTS", "CAREER_NOT_FINISHED")) {
            val nav = NavigationResult(success = false, lastDetectedState = "CAREER_SUMMARY", failureReason = "refused", reasonKey = reasonKey)
            val leftCareer = navigationLeftCareer(careerExpected = true, nav)
            assertTrue(leftCareer, "reportCareerInFlight must truthfully report career X still in the slot for $reasonKey")

            // Counting uses careerInFlight = false and careerStarted = false so the queue halts with run 2
            // pending at PHASE_LAUNCHING(1) regardless of whether stopOnError is true or false.
            val (_, countingInFlight) = StartModule.duplicateCareerEndBaselineAndInFlight(true, 4L, 5L, false, relaunchCareerInFlight = false)
            assertFalse(countingInFlight)
            val err = TaskResult.Error(TaskResultCode.TASK_RESULT_QUEUE_NAVIGATION_FAILED, "refused", reasonKey = reasonKey, careerStarted = false)
            assertTrue(StartModule.navigationFailedBeforeCareer(err, countingInFlight), "run 2 stays pending for $reasonKey")

            // Next Start resumes run 2 (and even if a later run 3 ever saw X): X is still credited to run 1.
            assertTrue(
                StartModule.isDuplicateCareerEndCredit(
                    TaskResultCode.TASK_RESULT_COMPLETE,
                    5L,
                    6L,
                    alreadyRecorded = true,
                    priorCareerAlreadyCredited = careerEndKeyAlreadyCredited(creditedRun1, currentRun = 2, resumedQueue = true),
                ),
            )
            assertTrue(
                StartModule.isDuplicateCareerEndCredit(
                    TaskResultCode.TASK_RESULT_COMPLETE,
                    5L,
                    6L,
                    alreadyRecorded = true,
                    priorCareerAlreadyCredited = careerEndKeyAlreadyCredited(creditedRun1, currentRun = 3, resumedQueue = true),
                ),
            )
        }
    }

    @Test
    fun `fresh non-resumed queue started on an already-credited end screen does not steal X as run 1`() {
        val alreadyRecorded = careerEndAlreadyRecorded(creditedRun1, "King_Halo", "Grandmasters", 180_000, careerLaunched = false, completed = true, nowMs = now)
        assertTrue(alreadyRecorded)
        val credited = careerEndKeyAlreadyCredited(creditedRun1, currentRun = 1, resumedQueue = false)
        assertTrue(credited)
        assertTrue(
            StartModule.isDuplicateCareerEndCredit(TaskResultCode.TASK_RESULT_COMPLETE, 0L, 1L, alreadyRecorded, credited),
            "fresh queue on a credited end screen must finalize X uncredited and launch run 1 fresh",
        )
    }

    @Test
    fun `game restart in PHASE_LAUNCHING with cold-start Continue Career still treats X as duplicate`() {
        val plan = StartModule.resumePlanFor(StartModule.PHASE_LAUNCHING, 1, 1)
        assertEquals(2, plan.startFromRun)
        // Cold-start Continue Career / Resume leaves resumeReEntersCareer = true in the run loop,
        // but persisted CareerEndKey still records creditedRun = 1 < 2.
        val credited = careerEndKeyAlreadyCredited(creditedRun1, currentRun = plan.startFromRun, resumedQueue = true)
        assertTrue(StartModule.isDuplicateCareerEndCredit(TaskResultCode.TASK_RESULT_COMPLETE, 4L, 5L, alreadyRecorded = true, credited))
    }

    @Test
    fun `CAREER_NOT_FINISHED resume clears persisted credit and credits X once to its own run`() {
        // haltCareerNotFinished(1) revokes completedRuns-- and clears credit on CareerEndKey.
        val afterHalt = clearCareerEndKeyCredit(creditedRun1)
        val plan = StartModule.resumePlanFor(StartModule.PHASE_CAREER, 1, 0)
        assertEquals(1, plan.startFromRun)
        assertEquals(0, plan.priorCompletedRuns)

        val alreadyRecorded = careerEndAlreadyRecorded(afterHalt, "King_Halo", "Grandmasters", 180_000, careerLaunched = false, completed = true, nowMs = now)
        assertTrue(alreadyRecorded)
        val credited = careerEndKeyAlreadyCredited(afterHalt, currentRun = plan.startFromRun, resumedQueue = true)
        assertFalse(credited, "revoked credit must not trigger the duplicate path")
        assertFalse(
            StartModule.isDuplicateCareerEndCredit(TaskResultCode.TASK_RESULT_COMPLETE, 4L, 5L, alreadyRecorded, credited),
            "CAREER_NOT_FINISHED resume must credit X once to run 1 without launching an extra career",
        )
    }

    @Test
    fun `StartModule wires persisted credit, haltCareerNotFinished clear, and pending-run resolver exits`() {
        val src = startModuleSrc()
        val haltBody = src.substringAfter("fun haltCareerNotFinished(run: Int) {").substringBefore("\n                }\n")
        assertTrue(haltBody.contains("revokeCareerEndCreditAndSaveQueueState("), "haltCareerNotFinished must clear persisted CareerEndKey credit and save PHASE_CAREER atomically for the current run")
        val loop = src.substringAfter("for (i in startFromRun..totalRuns) {").substringBefore("ledger.completedRuns = completedRuns")
        assertTrue(loop.contains("currentRunCareerEndKey = if (lastCareerEndSeq != careerEndSeqBeforeRun) lastCareerEndKey else null"))
        assertTrue(loop.contains("markPersistedCareerEndCredited(context, i, currentRunCareerEndKey)"))
        assertTrue(loop.contains("val priorCareerAlreadyCredited = careerEndKeyAlreadyCredited(savedCareerEndKey, i, resumedQueue)"))
        val finalizeHaltIdx = loop.indexOf("dupExitKind == DuplicateExitKind.FINALIZE_FAILED")
        val whenIdx = loop.indexOf("when (effectiveResult.code) {")
        assertTrue(finalizeHaltIdx in 0 until whenIdx, "resolver finalize failure must halt with run i pending BEFORE stopOnError branching")
        val finalizeHaltBody = loop.substring(finalizeHaltIdx, whenIdx)
        assertTrue(finalizeHaltBody.contains("queueHaltRun = i - 1"))
        assertTrue(finalizeHaltBody.contains("queueHaltCareerInFlight = dupReportCareerInFlight"))
        assertTrue(finalizeHaltBody.contains("restorePendingRun(i, dupReportCareerInFlight)"))
        assertTrue(finalizeHaltBody.contains("duplicateFinalizeHaltReason(i, navError.reasonKey, dupReportCareerInFlight, navError.message)"))
        assertTrue(loop.contains("phase = PHASE_LAUNCHING, completedRuns = completedRuns"))
    }

    @Test
    fun `post-finalize duplicate exit prefers Stop over Skip and manual stop keeps non-started run pending`() {
        // Simultaneous Stop + Skip before replacement launch: Stop wins over Skip.
        assertEquals(
            StartModule.Companion.DuplicateExitKind.STOPPED_BEFORE_RELAUNCH,
            StartModule.duplicatePostFinalizeExitKind(relaunchedCareerInFlight = false, stopRequested = true, skipRequested = true),
        )
        assertEquals(
            StartModule.Companion.DuplicateExitKind.STOPPED_BEFORE_RELAUNCH,
            StartModule.duplicatePostFinalizeExitKind(relaunchedCareerInFlight = false, stopRequested = true, skipRequested = false),
        )
        assertEquals(
            StartModule.Companion.DuplicateExitKind.SKIPPED_BEFORE_RELAUNCH,
            StartModule.duplicatePostFinalizeExitKind(relaunchedCareerInFlight = false, stopRequested = false, skipRequested = true),
        )
        assertEquals(
            StartModule.Companion.DuplicateExitKind.NONE,
            StartModule.duplicatePostFinalizeExitKind(relaunchedCareerInFlight = true, stopRequested = true, skipRequested = true),
        )
        // Manual-stop branch via duplicateCareerEndInterruptResult (both stop+skip and pure stop) returns
        // a non-started error whose effective result is TASK_RESULT_MANUALLY_STOPPED, while bot stop preserves its reason.
        val bothStopAndSkip = StartModule.duplicateCareerEndInterruptResult(stopRequested = true, skipRequested = true, botStopReason = null)!!
        assertTrue(bothStopAndSkip is TaskResult.Error && !bothStopAndSkip.careerStarted)
        assertEquals(TaskResultCode.TASK_RESULT_MANUALLY_STOPPED, StartModule.resultForStoppedRun(bothStopAndSkip, null).code)
        assertTrue(StartModule.stopEndedRunLaunch(bothStopAndSkip, careerInFlight = false))
        val botStopped = StartModule.duplicateCareerEndInterruptResult(stopRequested = true, skipRequested = true, botStopReason = "watchdog stop")!!
        assertEquals(TaskResultCode.TASK_RESULT_MANUALLY_STOPPED, botStopped.code)
        assertEquals("watchdog stop", botStopped.message)
        val pureSkip = StartModule.duplicateCareerEndInterruptResult(stopRequested = false, skipRequested = true, botStopReason = null)!!
        assertEquals(TaskResultCode.TASK_RESULT_SKIPPED_BY_QUEUE, pureSkip.code)
    }

    @Test
    fun `FINALIZE_FAILED halt text distinguishes failed finalize from failed relaunch after finalize`() {
        val finalizeFailed =
            StartModule.duplicateFinalizeHaltReason(
                runIndex = 2,
                reasonKey = "STUCK_ON_SCREEN",
                careerInFlight = true,
                detail = "stuck on sparks",
            )
        assertTrue(finalizeFailed.contains("could not finalize the prior credited career"))
        assertFalse(finalizeFailed.contains("could not launch after finalizing"))

        val relaunchFailed =
            StartModule.duplicateFinalizeHaltReason(
                runIndex = 2,
                reasonKey = "NO_TP",
                careerInFlight = false,
                detail = "out of TP",
            )
        assertTrue(relaunchFailed.contains("could not launch after finalizing the prior credited career"))
        assertFalse(relaunchFailed.contains("could not finalize the prior credited career"))

        val notFinished =
            StartModule.duplicateFinalizeHaltReason(
                runIndex = 2,
                reasonKey = "CAREER_NOT_FINISHED",
                careerInFlight = true,
                detail = "finish lost",
            )
        assertTrue(notFinished.contains("could not finish the prior credited career"))
    }

    @Test
    fun `buildDuplicateRelaunchFailureResolution propagates leftCareer into both careerInFlight and careerStarted`() {
        // Case 1: finalize failed before Home (for example UNSPENT_SKILL_POINTS on CAREER_SUMMARY -> leftCareer == true).
        val stuckFinalize =
            NavigationResult(
                success = false,
                lastDetectedState = "CAREER_SUMMARY",
                failureReason = "unspent skill points",
                reasonKey = "UNSPENT_SKILL_POINTS",
            )
        val resOccupied =
            StartModule.buildDuplicateRelaunchFailureResolution(
                runIndex = 2,
                navResult = stuckFinalize,
                careerEndSeqBeforeRun = 4L,
                seqAfterInitialDuplicate = 5L,
                initialCareerInFlight = false,
                stopRequested = false,
                botStopReason = null,
            )
        assertEquals(5L, resOccupied.careerEndSeqBaseline)
        assertTrue(resOccupied.careerInFlight, "leftCareer == true must set careerInFlight == true")
        assertTrue(resOccupied.reportCareerInFlight)
        assertEquals(StartModule.Companion.DuplicateExitKind.FINALIZE_FAILED, resOccupied.exitKind)
        val occupiedErr = resOccupied.result as TaskResult.Error
        assertTrue(occupiedErr.careerStarted, "leftCareer == true must set TaskResult.Error.careerStarted == true")
        assertEquals("UNSPENT_SKILL_POINTS", occupiedErr.reasonKey)
        assertTrue(occupiedErr.message.contains("Could not finish prior credited career before run 2"))

        // Case 2: finalize cleared the slot to Home, then relaunch failed before starting run 2 (for example TP_EMPTY -> leftCareer == false).
        val relaunchRefused =
            NavigationResult(
                success = false,
                lastDetectedState = "TP_RESTORE_DIALOG",
                failureReason = "not enough TP",
                reasonKey = "TP_EMPTY",
                careerStartTapped = false,
            )
        val resEmpty =
            StartModule.buildDuplicateRelaunchFailureResolution(
                runIndex = 2,
                navResult = relaunchRefused,
                careerEndSeqBeforeRun = 4L,
                seqAfterInitialDuplicate = 5L,
                initialCareerInFlight = true,
                stopRequested = false,
                botStopReason = null,
            )
        assertEquals(5L, resEmpty.careerEndSeqBaseline)
        assertFalse(resEmpty.careerInFlight, "leftCareer == false must set careerInFlight == false")
        assertFalse(resEmpty.reportCareerInFlight)
        assertEquals(StartModule.Companion.DuplicateExitKind.FINALIZE_FAILED, resEmpty.exitKind)
        val emptyErr = resEmpty.result as TaskResult.Error
        assertFalse(emptyErr.careerStarted, "leftCareer == false must set TaskResult.Error.careerStarted == false")
        assertEquals("TP_EMPTY", emptyErr.reasonKey)
        assertTrue(emptyErr.message.contains("Could not launch run 2 after finishing the prior credited career"))
    }

    @Test
    fun `cold start ignores shared Daily or Team Trials race controls and post-run skill list respects newCareerLaunched`() {
        // Shared race controls (ButtonViewResults / ButtonRaceExclamation) must NOT mark ACTIVE_TRAINING_MENU on cold start (deepHomeProbe=true).
        assertFalse(
            CareerLaunchNavigator.isActiveCareerScreenControl(
                allowSharedRaceControls = false,
                careerOnlyControl = { false },
                sharedRaceControl = { true },
            ),
            "cold-start Home probe must not treat shared race controls as an active career",
        )
        assertTrue(
            CareerLaunchNavigator.isActiveCareerScreenControl(
                allowSharedRaceControls = true,
                careerOnlyControl = { false },
                sharedRaceControl = { true },
            ),
            "in-career navigation must still recognize shared race controls",
        )
        assertTrue(
            CareerLaunchNavigator.isActiveCareerScreenControl(
                allowSharedRaceControls = false,
                careerOnlyControl = { true },
                sharedRaceControl = { false },
            ),
            "cold-start Home probe must still recognize career-only controls",
        )

        // Once a new career has been launched, a Skill List belongs to the new unfinished career, never the prior finished one.
        assertEquals(
            CareerLaunchNavigator.PostRunSkillListAction.REFUSE_UNFINISHED_CAREER_END_SKILL_LIST,
            CareerLaunchNavigator.classifyPostRunSkillList(
                finalizeToHomeMode = false,
                followsFinishedCareer = true,
                hasLog = false,
                newCareerLaunched = true,
            ),
        )
        assertEquals(
            CareerLaunchNavigator.PostRunSkillListAction.RECHECK_MID_CAREER_SKILL_LIST,
            CareerLaunchNavigator.classifyPostRunSkillList(
                finalizeToHomeMode = false,
                followsFinishedCareer = true,
                hasLog = true,
                newCareerLaunched = true,
            ),
        )
    }

    @Test
    fun `duplicate finalize CAREER_NOT_FINISHED revokes prior credit and PHASE_LAUNCHING resume on mid-career screen halts before settle`() {
        // Duplicate finalize failure with CAREER_NOT_FINISHED identifies the prior credited run from actual credit evidence.
        assertEquals(
            1,
            StartModule.priorRunForDuplicateCareerNotFinished(
                dupExitKind = StartModule.Companion.DuplicateExitKind.FINALIZE_FAILED,
                reasonKey = "CAREER_NOT_FINISHED",
                resumedFromLaunchingRun = 1,
                currentRun = 2,
                lastCreditedRun = 1,
            ),
        )
        assertEquals(
            2,
            StartModule.priorRunForDuplicateCareerNotFinished(
                dupExitKind = StartModule.Companion.DuplicateExitKind.FINALIZE_FAILED,
                reasonKey = "CAREER_NOT_FINISHED",
                resumedFromLaunchingRun = null,
                currentRun = 3,
                lastCreditedRun = 2,
            ),
        )
        assertEquals(
            null,
            StartModule.priorRunForDuplicateCareerNotFinished(
                dupExitKind = StartModule.Companion.DuplicateExitKind.FINALIZE_FAILED,
                reasonKey = "TP_EMPTY",
                resumedFromLaunchingRun = 1,
                currentRun = 2,
            ),
        )

        val creditedRun1 =
            com.steve1316.uma_android_automation.bot.CareerEndKey(
                trainee = "Oguri Cap",
                scenario = "URA Finale",
                fans = 120_000,
                atMs = 1_000L,
                credited = true,
                creditedRun = 1,
            )

        // An uncredited key (credited=false) with a stray creditedRun must NOT count as active credit.
        val uncreditedRun1 = creditedRun1.copy(credited = false)
        assertFalse(
            StartModule.isPriorLaunchingRunCredited(priorRun = 1, savedCareerEndKey = uncreditedRun1, lastCreditedRun = null),
            "credited=false must never be treated as active credit even if creditedRun is set",
        )
        assertFalse(
            StartModule.shouldHaltUnfinishedPriorCareerOnLaunchingResume(
                resumedFromLaunchingRun = 1,
                savedCareerEndKey = uncreditedRun1,
                probeState = CareerLaunchNavigator.LaunchScreenState.ACTIVE_TRAINING_MENU,
                probeQuickModeDialog = false,
            ),
        )
        assertEquals(
            null,
            StartModule.priorRunForDuplicateCareerNotFinished(
                dupExitKind = StartModule.Companion.DuplicateExitKind.FINALIZE_FAILED,
                reasonKey = "CAREER_NOT_FINISHED",
                resumedFromLaunchingRun = 1,
                currentRun = 2,
                savedCareerEndKey = uncreditedRun1,
            ),
            "duplicate CAREER_NOT_FINISHED must ignore an uncredited key",
        )
        // Resuming PHASE_LAUNCHING after run 1 while the game is still on an unfinished mid-career screen
        // (including bare in-career Skip pill where probeQuickModeDialog=false) must halt CAREER_NOT_FINISHED.
        assertTrue(
            StartModule.shouldHaltUnfinishedPriorCareerOnLaunchingResume(
                resumedFromLaunchingRun = 1,
                savedCareerEndKey = creditedRun1,
                probeState = CareerLaunchNavigator.LaunchScreenState.MID_CAREER_SKILL_SCREEN,
                probeQuickModeDialog = false,
            ),
        )
        assertTrue(
            StartModule.shouldHaltUnfinishedPriorCareerOnLaunchingResume(
                resumedFromLaunchingRun = 1,
                savedCareerEndKey = creditedRun1,
                probeState = CareerLaunchNavigator.LaunchScreenState.ACTIVE_TRAINING_MENU,
                probeQuickModeDialog = false,
            ),
        )
        assertTrue(
            StartModule.shouldHaltUnfinishedPriorCareerOnLaunchingResume(
                resumedFromLaunchingRun = 1,
                savedCareerEndKey = creditedRun1,
                probeState = CareerLaunchNavigator.LaunchScreenState.QUICK_MODE_PROMPT,
                probeQuickModeDialog = false,
            ),
            "bare in-career Skip pill (probeQuickModeDialog=false) must halt CAREER_NOT_FINISHED",
        )
        assertTrue(
            StartModule.shouldHaltUnfinishedPriorCareerOnLaunchingResume(
                resumedFromLaunchingRun = 1,
                savedCareerEndKey = creditedRun1,
                probeState = CareerLaunchNavigator.LaunchScreenState.CONTINUE_CAREER_DIALOG,
                probeQuickModeDialog = false,
            ),
        )
        // Quick Mode Settings launch dialog (probeQuickModeDialog=true), career-end screens, and Home do NOT trip the halt.
        assertFalse(
            StartModule.shouldHaltUnfinishedPriorCareerOnLaunchingResume(
                resumedFromLaunchingRun = 1,
                savedCareerEndKey = creditedRun1,
                probeState = CareerLaunchNavigator.LaunchScreenState.QUICK_MODE_PROMPT,
                probeQuickModeDialog = true,
            ),
            "Quick Mode Settings launch dialog (probeQuickModeDialog=true) must not falsely revoke prior run credit",
        )
        assertFalse(
            StartModule.shouldHaltUnfinishedPriorCareerOnLaunchingResume(
                resumedFromLaunchingRun = 1,
                savedCareerEndKey = creditedRun1,
                probeState = CareerLaunchNavigator.LaunchScreenState.CAREER_COMPLETE_DIALOG,
                probeQuickModeDialog = false,
            ),
        )
        assertFalse(
            StartModule.shouldHaltUnfinishedPriorCareerOnLaunchingResume(
                resumedFromLaunchingRun = 1,
                savedCareerEndKey = creditedRun1,
                probeState = CareerLaunchNavigator.LaunchScreenState.HOME_SCREEN,
                probeQuickModeDialog = false,
            ),
        )
    }

    @Test
    fun `launching resume guard catches Home navigation Continue Career, unreadable fan counts, and last-run PHASE_LAUNCHING`() {
        val creditedRun1 =
            com.steve1316.uma_android_automation.bot.CareerEndKey(
                trainee = "Oguri Cap",
                scenario = "URA Finale",
                fans = 120_000,
                atMs = 1_000L,
                credited = true,
                creditedRun = 1,
            )

        // Home probe saw HOME_SCREEN, then Home navigation hit Continue Career / CAREER_NOT_FINISHED under PHASE_LAUNCHING.
        assertTrue(
            StartModule.shouldHaltUnfinishedPriorCareerOnLaunchingResume(
                resumedFromLaunchingRun = 1,
                savedCareerEndKey = creditedRun1,
                probeState = CareerLaunchNavigator.LaunchScreenState.HOME_SCREEN,
                probeQuickModeDialog = false,
                coldStartUnfinishedCareerDetected = true,
            ),
            "Home navigation hitting Continue Career under PHASE_LAUNCHING must halt instead of playing under the next slot",
        )

        // Unreadable final fan count left savedCareerEndKey null, but lastCreditedRun recorded run 1.
        assertTrue(
            StartModule.shouldHaltUnfinishedPriorCareerOnLaunchingResume(
                resumedFromLaunchingRun = 1,
                savedCareerEndKey = null,
                probeState = CareerLaunchNavigator.LaunchScreenState.MID_CAREER_SKILL_SCREEN,
                probeQuickModeDialog = false,
                lastCreditedRun = 1,
            ),
            "unreadable fan count must still trigger launching-resume guard via lastCreditedRun",
        )
        assertFalse(
            StartModule.shouldHaltUnfinishedPriorCareerOnLaunchingResume(
                resumedFromLaunchingRun = 1,
                savedCareerEndKey = null,
                probeState = CareerLaunchNavigator.LaunchScreenState.MID_CAREER_SKILL_SCREEN,
                probeQuickModeDialog = false,
                lastCreditedRun = null,
            ),
            "non-credited skipped run with neither key nor lastCreditedRun must not trigger credit revocation",
        )

        // Older key from run 1 + run 2 credited via lastCreditedRun (unreadable fans): both predicates agree.
        assertTrue(
            StartModule.shouldHaltUnfinishedPriorCareerOnLaunchingResume(
                resumedFromLaunchingRun = 2,
                savedCareerEndKey = creditedRun1,
                probeState = CareerLaunchNavigator.LaunchScreenState.ACTIVE_TRAINING_MENU,
                probeQuickModeDialog = false,
                lastCreditedRun = 2,
            ),
            "lastCreditedRun for run 2 must still trigger guard even when an older key from run 1 remains persisted",
        )
        assertFalse(
            StartModule.isPriorLaunchingRunCredited(
                priorRun = 2,
                savedCareerEndKey = creditedRun1,
                lastCreditedRun = 1,
            ),
            "skipped run 2 after credited run 1 is not credited and must not swallow cold-start launch failures",
        )
    }

    @Test
    fun `duplicate CAREER_NOT_FINISHED revokes exact credited key owner and survives concurrent stop or skip`() {
        val keyRun2 =
            com.steve1316.uma_android_automation.bot.CareerEndKey(
                trainee = "Oguri Cap",
                scenario = "URA Finale",
                fans = 120_000,
                atMs = 1_000L,
                credited = true,
                creditedRun = 2,
            )
        // Stale resumedFromLaunchingRun=1 must NOT override the actual credited owner (run 2).
        assertEquals(
            2,
            StartModule.priorRunForDuplicateCareerNotFinished(
                dupExitKind = StartModule.Companion.DuplicateExitKind.FINALIZE_FAILED,
                reasonKey = "CAREER_NOT_FINISHED",
                resumedFromLaunchingRun = 1,
                currentRun = 3,
                savedCareerEndKey = keyRun2,
            ),
        )
        // After run 1 completed and run 2 was skipped, duplicate CAREER_NOT_FINISHED on run 3 revokes run 1, not skipped run 2.
        assertEquals(
            1,
            StartModule.priorRunForDuplicateCareerNotFinished(
                dupExitKind = StartModule.Companion.DuplicateExitKind.FINALIZE_FAILED,
                reasonKey = "CAREER_NOT_FINISHED",
                resumedFromLaunchingRun = null,
                currentRun = 3,
                savedCareerEndKey = keyRun2.copy(creditedRun = 1),
            ),
        )
        // Rebased prior-session key (creditedRun = 0) returns null so this session's completedRuns is not decremented.
        assertEquals(
            null,
            StartModule.priorRunForDuplicateCareerNotFinished(
                dupExitKind = StartModule.Companion.DuplicateExitKind.FINALIZE_FAILED,
                reasonKey = "CAREER_NOT_FINISHED",
                resumedFromLaunchingRun = null,
                currentRun = 2,
                savedCareerEndKey = keyRun2.copy(creditedRun = 0),
            ),
        )

        // Concurrent Stop or Skip must not overwrite duplicate FINALIZE_FAILED CAREER_NOT_FINISHED.
        val dupNotFinished =
            TaskResult.Error(
                TaskResultCode.TASK_RESULT_QUEUE_NAVIGATION_FAILED,
                "Could not finish prior credited career before run 2",
                reasonKey = "CAREER_NOT_FINISHED",
                careerStarted = false,
            )
        assertTrue(
            StartModule.preservesDuplicateCareerNotFinishedOverInterrupt(
                StartModule.Companion.DuplicateExitKind.FINALIZE_FAILED,
                dupNotFinished,
            ),
        )
        assertFalse(
            StartModule.preservesDuplicateCareerNotFinishedOverInterrupt(
                StartModule.Companion.DuplicateExitKind.FINALIZE_FAILED,
                dupNotFinished.copy(reasonKey = "STUCK_ON_SCREEN"),
            ),
        )
        assertFalse(
            StartModule.preservesDuplicateCareerNotFinishedOverInterrupt(
                StartModule.Companion.DuplicateExitKind.NONE,
                dupNotFinished,
            ),
        )
    }

    @Test
    fun `fresh queued cold start with rejected Resume confirms career in flight and persists PHASE_CAREER`() {
        val rejectedResume =
            NavigationResult(
                success = false,
                lastDetectedState = CareerLaunchNavigator.LaunchScreenState.CONTINUE_CAREER_DIALOG.name,
                failureReason = "CONTINUE_CAREER_DIALOG detected (ButtonResume matched) but click failed.",
                careerResumed = true,
            )
        assertTrue(
            StartModule.coldStartFailureConfirmedCareer(resumeReEntersCareer = false, navResult = rejectedResume),
            "rejected Resume on fresh queued start must confirm an in-flight career",
        )
        assertTrue(
            StartModule.runEnteredWithCareerInFlight(
                runCareerInFlight = true,
                runIndex = 1,
                startFromRun = 1,
                coldStartConfirmedCareer = true,
            ),
        )
        assertTrue(
            StartModule.loopTopStopKeepsResumeRecord(
                enableRunQueue = true,
                isMiscQueue = false,
                runIndex = 1,
                careerAlreadyInSlot = true,
                stopByPlayer = true,
            ),
        )
    }

    @Test
    fun `credited launching resume propagates refusal into Game and new career with careerResumed skips revocation`() {
        // 1. All unfinished mid-career states are caught by the cold-start guard without Resume/Back/Reset taps.
        for (state in listOf(
            CareerLaunchNavigator.LaunchScreenState.ACTIVE_TRAINING_MENU,
            CareerLaunchNavigator.LaunchScreenState.CONTINUE_CAREER_DIALOG,
            CareerLaunchNavigator.LaunchScreenState.PURCHASE_ALARM_CLOCK_DIALOG,
            CareerLaunchNavigator.LaunchScreenState.TRAINING_SELECTION_SCREEN,
            CareerLaunchNavigator.LaunchScreenState.MID_CAREER_SKILL_SCREEN,
        )) {
            assertTrue(
                CareerLaunchNavigator.isUnfinishedCareerStateForColdStartGuard(state),
                "$state must be refused on credited PHASE_LAUNCHING cold start before any tap",
            )
        }
        assertFalse(CareerLaunchNavigator.isUnfinishedCareerStateForColdStartGuard(CareerLaunchNavigator.LaunchScreenState.HOME_SCREEN))
        assertFalse(CareerLaunchNavigator.isUnfinishedCareerStateForColdStartGuard(CareerLaunchNavigator.LaunchScreenState.CAREER_SUMMARY))

        var midSkillExited = false
        var midSkillHalted = false
        val midSkillRefused =
            CareerLaunchNavigator.stepMidCareerSkillScreen(
                followsFinishedCareer = false,
                newCareerLaunched = false,
                refuseUnfinishedCareerOnColdStart = true,
                realCareerLaunched = false,
                onCareerNotFinished = {
                    midSkillHalted = true
                    CareerLaunchNavigator.TransitionResult.Failed(reason = "not finished", transition = "test", reasonKey = "CAREER_NOT_FINISHED")
                },
                onCareerResumedInFlight = { error("must not resume on cold-start launching guard") },
                exitSkillList = {
                    midSkillExited = true
                    CareerLaunchNavigator.TransitionResult.Continue
                },
            )
        assertTrue(midSkillHalted && midSkillRefused is CareerLaunchNavigator.TransitionResult.Failed && midSkillRefused.reasonKey == "CAREER_NOT_FINISHED")
        assertFalse(midSkillExited, "mid-career Skill List must not tap Reset or Back under cold-start launching guard")

        // 2. Game.start() pre-settle and post-navigation guards catch unfinished prior careers when starting on loading/unknown screens.
        assertTrue(
            com.steve1316.uma_android_automation.bot.Game.shouldRefuseUnfinishedCareerBeforeSettle(
                onTrainingMenu = true,
                onTrainingSelection = false,
                resumeScreen = com.steve1316.uma_android_automation.bot.ResumeScreen(),
            ),
        )
        assertTrue(
            com.steve1316.uma_android_automation.bot.Game.shouldRefuseUnfinishedCareerBeforeSettle(
                onTrainingMenu = false,
                onTrainingSelection = false,
                resumeScreen = com.steve1316.uma_android_automation.bot.ResumeScreen(midCareerSkillList = true, back = true),
            ),
        )
        assertFalse(
            com.steve1316.uma_android_automation.bot.Game.shouldRefuseUnfinishedCareerBeforeSettle(
                onTrainingMenu = false,
                onTrainingSelection = false,
                resumeScreen = com.steve1316.uma_android_automation.bot.ResumeScreen(),
            ),
        )
        assertTrue(
            com.steve1316.uma_android_automation.bot.Game.shouldRefuseUnfinishedPriorCareerNavResult(
                refuseUnfinishedPriorCareer = true,
                careerAlreadyLaunched = false,
                navResult = NavigationResult(success = true, careerResumed = true, careerLaunched = false, careerStartTapped = false),
            ),
        )

        // 3. A genuinely launched new career that also exported careerResumed=true (or careerStartTapped=true) must NOT trigger revocation.
        val launchedAndResumed =
            NavigationResult(
                success = true,
                lastDetectedState = "PURCHASE_ALARM_CLOCK_DIALOG",
                careerLaunched = true,
                careerResumed = true,
                careerStartTapped = true,
            )
        assertFalse(
            StartModule.isColdStartLaunchingUnfinishedPriorCareer(priorLaunchingRunCredited = true, navResult = launchedAndResumed),
            "genuinely launched new career must not revoke the prior run's credit even when careerResumed is true",
        )
        assertFalse(
            com.steve1316.uma_android_automation.bot.Game.shouldRefuseUnfinishedPriorCareerNavResult(
                refuseUnfinishedPriorCareer = true,
                careerAlreadyLaunched = false,
                navResult = launchedAndResumed,
            ),
        )
        // Conversely, a cold-start Home nav that returned careerResumed=true without launching DOES trigger revocation,
        // even when an in-career cutscene/Skip pill latched careerStartTapped=true without real career launch proof.
        assertTrue(
            StartModule.isColdStartLaunchingUnfinishedPriorCareer(
                priorLaunchingRunCredited = true,
                navResult = NavigationResult(success = true, careerLaunched = false, careerStartTapped = true, careerResumed = true),
            ),
        )
        assertTrue(
            com.steve1316.uma_android_automation.bot.Game.shouldRefuseUnfinishedPriorCareerNavResult(
                refuseUnfinishedPriorCareer = true,
                careerAlreadyLaunched = false,
                navResult = NavigationResult(success = true, careerLaunched = false, careerStartTapped = true, careerResumed = true),
            ),
        )
        // Bare QUICK_MODE_PROMPT (without Quick Mode dialog) is refused; CINEMATIC_INTRO and TAP_TO_CONTINUE match the launching-resume probe (not refused).
        assertFalse(CareerLaunchNavigator.isUnfinishedCareerStateForColdStartGuard(CareerLaunchNavigator.LaunchScreenState.CINEMATIC_INTRO))
        assertFalse(CareerLaunchNavigator.isUnfinishedCareerStateForColdStartGuard(CareerLaunchNavigator.LaunchScreenState.TAP_TO_CONTINUE))
        assertTrue(CareerLaunchNavigator.isUnfinishedCareerStateForColdStartGuard(CareerLaunchNavigator.LaunchScreenState.QUICK_MODE_PROMPT, quickModeDialogPresent = false))
        assertFalse(CareerLaunchNavigator.isUnfinishedCareerStateForColdStartGuard(CareerLaunchNavigator.LaunchScreenState.QUICK_MODE_PROMPT, quickModeDialogPresent = true))
        // Retry re-arms launching resume guard and duplicate replacement launch persists PHASE_CAREER.
        val startSrc = startModuleSrc()
        assertTrue(startSrc.contains("onReplacementCareerLaunched = persistPhaseCareerOnLaunch"))
        assertTrue(startSrc.contains("if (launchingPriorRunCreditedNow && !replacementCareerLaunched)"))
    }

    @Test
    fun `retry after a non-launch failure keeps unfinished-career refusal armed and persists PHASE_CAREER on career attach`() {
        val unsafeClass = Class.forName("sun.misc.Unsafe")
        val theUnsafe = unsafeClass.getDeclaredField("theUnsafe").apply { isAccessible = true }.get(null)
        val startModule =
            unsafeClass.getMethod("allocateInstance", Class::class.java)
                .invoke(theUnsafe, StartModule::class.java) as StartModule
        val refuseField = StartModule::class.java.getDeclaredField("nextRunRefuseUnfinishedPriorCareer").apply { isAccessible = true }
        val callbackField = StartModule::class.java.getDeclaredField("nextRunOnNewCareerLaunched").apply { isAccessible = true }

        var persistAttempts = 0
        var persisted = false
        val persistCallback: () -> Unit = {
            persistAttempts++
            persisted = true
        }

        // Attempt 1 entered with an unfinished prior career in flight but failed before launching run 2.
        refuseField.setBoolean(startModule, false)
        callbackField.set(startModule, null)
        startModule.rearmRetryLaunchHandoff(
            launchingPriorRunCreditedNow = true,
            replacementCareerLaunched = false,
            phaseCareerPersisted = false,
            persistPhaseCareerOnLaunch = persistCallback,
            retryCareerLaunched = false,
        )
        assertTrue(
            refuseField.getBoolean(startModule),
            "retry without a launched replacement career must keep nextRunRefuseUnfinishedPriorCareer armed even when a prior career was in flight",
        )
        assertEquals(0, persistAttempts, "non-launch retry must not persist PHASE_CAREER prematurely")
        assertTrue(callbackField.get(startModule) != null)

        // Attempt 1 launched run 2's career, but PHASE_CAREER persistence failed transiently before dying:
        // retry turns refusal off, retries persistence immediately, and keeps callback armed for attach.
        refuseField.setBoolean(startModule, false)
        callbackField.set(startModule, null)
        startModule.rearmRetryLaunchHandoff(
            launchingPriorRunCreditedNow = true,
            replacementCareerLaunched = true,
            phaseCareerPersisted = false,
            persistPhaseCareerOnLaunch = persistCallback,
            retryCareerLaunched = true,
        )
        assertFalse(refuseField.getBoolean(startModule), "launched replacement career must not refuse its own career on retry")
        assertEquals(1, persistAttempts, "launched replacement career retry must attempt PHASE_CAREER persistence immediately")
        assertTrue(persisted)
        assertTrue(callbackField.get(startModule) != null, "retry must keep onNewCareerLaunched armed if persistence fails again")

        // Career attach helper persists PHASE_CAREER on launched or allowed attach, never on a pre-existing career-end screen or armed refusal.
        assertTrue(
            com.steve1316.uma_android_automation.bot.Game.shouldPersistPhaseOnCareerAttach(
                careerLaunched = true,
                refuseUnfinishedPriorCareer = true,
                enteredOnCareerEndScreen = false,
            ),
        )
        assertTrue(
            com.steve1316.uma_android_automation.bot.Game.shouldPersistPhaseOnCareerAttach(
                careerLaunched = false,
                refuseUnfinishedPriorCareer = false,
                enteredOnCareerEndScreen = false,
            ),
        )
        assertFalse(
            com.steve1316.uma_android_automation.bot.Game.shouldPersistPhaseOnCareerAttach(
                careerLaunched = false,
                refuseUnfinishedPriorCareer = true,
                enteredOnCareerEndScreen = false,
            ),
        )
        assertFalse(
            com.steve1316.uma_android_automation.bot.Game.shouldPersistPhaseOnCareerAttach(
                careerLaunched = false,
                refuseUnfinishedPriorCareer = false,
                enteredOnCareerEndScreen = true,
            ),
            "starting on a pre-existing career-end screen must never persist PHASE_CAREER on attach",
        )
        assertFalse(
            com.steve1316.uma_android_automation.bot.Game.shouldPersistPhaseOnCareerAttach(
                careerLaunched = true,
                refuseUnfinishedPriorCareer = false,
                enteredOnCareerEndScreen = true,
            ),
        )

        // Career attach boundary in Game.kt invokes onNewCareerLaunched() through shouldPersistPhaseOnCareerAttach before SparkRerollGate.beginCareer.
        val gameAttach = gameSrc().substringAfter("// CAREER ATTACHMENT:").substringBefore("SparkRerollGate.beginCareer(")
        assertTrue(gameAttach.contains("shouldPersistPhaseOnCareerAttach(careerLaunched, refuseUnfinishedPriorCareer, enteredOnCareerEndScreen)"))
        assertTrue(gameAttach.contains("onNewCareerLaunched()"))
    }

    @Test
    fun `final-run FINALIZE_TO_HOME keeps PHASE_CAREER during finalization and clears queue state on completion or non-CAREER_NOT_FINISHED end`() {
        val creditedRun3 =
            com.steve1316.uma_android_automation.bot.CareerEndKey(
                trainee = "Oguri Cap",
                scenario = "URA Finale",
                fans = 120_000,
                atMs = 1_000L,
                credited = true,
                creditedRun = 3,
            )

        // 1. Keeping PHASE_CAREER(3, completed=2) during final-run finalization means a crash before Home resumes
        // run 3 under its own slot without double-crediting (creditedRun 3 < currentRun 3 is false) and without
        // invoking a last-run probe that could misclassify Grand Concert Complete Career or fabricate run 4 of 3.
        val plan = StartModule.resumePlanFor(StartModule.PHASE_CAREER, currentRun = 3, savedCompletedRuns = 2)
        assertEquals(3, plan.startFromRun)
        assertEquals(2, plan.priorCompletedRuns)
        assertFalse(
            careerEndKeyAlreadyCredited(saved = creditedRun3, currentRun = 3, resumedQueue = true),
            "re-entering the final run's own PHASE_CAREER record must not treat its own end screen as a duplicate",
        )
        // A completed queue whose non-CAREER_NOT_FINISHED final finalize did not reach Home clears state so SessionEnd.COMPLETED and resumable=false agree with SQLite.
        assertFalse(
            StartModule.keepsResumeRecordAfterStop(
                queueStopRequested = false,
                botStopReason = null,
                lastCareerFinished = true,
                stopLeftCareer = false,
                launchStopped = false,
            ),
        )

        // 2. Wiring in StartModule.kt: FINALIZE_TO_HOME does not persist PHASE_LAUNCHING before navigateWithDeadline,
        // next > totalRuns clears directly as nothingToResume, and post-loop cleanup runs if (!keepRecord) clearQueueState(context).
        val startModule = startModuleSrc()
        val nextGtTotal = startModule.substringAfter("if (next > totalRuns) {").substringBefore("val (resumeLog, resumeNote)")
        assertTrue(nextGtTotal.contains("clearQueueState(context)") && nextGtTotal.contains("ledger.nothingToResume = true"))
        assertFalse(nextGtTotal.contains("probeNav"), "next > totalRuns must not launch a last-run probe")
        val finalizeBranch = startModule.substringAfter("} else if (postCareerAction == PostCareerAction.FINALIZE_TO_HOME) {").substringBefore("if (postCareerAction == PostCareerAction.LAUNCH_NEXT)")
        assertFalse(finalizeBranch.contains("phase = PHASE_LAUNCHING"), "FINALIZE_TO_HOME must not persist PHASE_LAUNCHING before reaching Home")
        assertTrue(finalizeBranch.contains("shouldClearQueueStateAfterFinalFinalize("))
        assertTrue(startModule.contains("if (!keepRecord) clearQueueState(context)"))
    }

    @Test
    fun `resumed distinct career is never suppressed as a duplicate by prior credit and exact duplicate invalidates SparkRerollGate`() {
        val careerAKey =
            com.steve1316.uma_android_automation.bot.CareerEndKey(
                trainee = "Oguri Cap",
                scenario = "URA Finale",
                fans = 120_000,
                atMs = 1_000L,
                credited = true,
                creditedRun = 1,
            )
        // 1. Resumed career B (careerLaunched = false) with different trainee/scenario/fans is NOT a duplicate of career A.
        assertFalse(
            com.steve1316.uma_android_automation.bot.careerEndAlreadyRecorded(
                saved = careerAKey,
                trainee = "Silence Suzuka",
                scenario = "URA Finale",
                fans = 95_000,
                careerLaunched = false,
                completed = true,
                nowMs = 60_000L,
            ),
            "a distinct resumed career B must never be suppressed as a duplicate of prior career A",
        )
        // 2. Resumed career with unreadable fans or no prior key is NOT suppressed as a duplicate (restores 1.10.1 behaviour).
        assertFalse(
            com.steve1316.uma_android_automation.bot.careerEndAlreadyRecorded(
                saved = null,
                trainee = "Silence Suzuka",
                scenario = "URA Finale",
                fans = -1,
                careerLaunched = false,
                completed = true,
                nowMs = 60_000L,
            ),
        )
        assertFalse(
            careerEndKeyAlreadyCredited(
                saved = null,
                currentRun = 2,
                resumedQueue = true,
            ),
            "null saved key must not mark run 2 as an already-credited duplicate",
        )
        // 3. Exact same career A re-entered without launching IS still caught as a duplicate and invalidates SparkRerollGate.
        assertTrue(
            com.steve1316.uma_android_automation.bot.careerEndAlreadyRecorded(
                saved = careerAKey,
                trainee = "Oguri Cap",
                scenario = "URA Finale",
                fans = 120_000,
                careerLaunched = false,
                completed = true,
                nowMs = 60_000L,
            ),
        )
        assertTrue(
            careerEndKeyAlreadyCredited(
                saved = careerAKey,
                currentRun = 2,
                resumedQueue = true,
            ),
        )
        assertTrue(
            StartModule.isDuplicateCareerEndCredit(
                resultCode = TaskResultCode.TASK_RESULT_COMPLETE,
                careerEndSeqBeforeRun = 10L,
                careerEndSeqAfterRun = 11L,
                alreadyRecorded = true,
                priorCareerAlreadyCredited = true,
            ),
        )

        // 4. Production wiring: Campaign uses only identity-matched careerEndAlreadyRecorded (no unkeyed fallback),
        // StartModule uses keyed careerEndKeyAlreadyCredited, and resolveDuplicateCareerEndCredit invalidates SparkRerollGate.
        val startModule = startModuleSrc()
        val dupResolver = startModule.substringAfter("private fun resolveDuplicateCareerEndCredit(").substringBefore("\n    private fun rotationTraineeFor(")
        val invalidateAt = dupResolver.indexOf("SparkRerollGate.invalidate(")
        val navAt = dupResolver.indexOf("navigateWithDeadline(")
        assertTrue(invalidateAt in 0 until navAt, "resolveDuplicateCareerEndCredit must invalidate SparkRerollGate before finalizing")
        assertTrue(startModule.contains("careerEndKeyAlreadyCredited(savedCareerEndKey, i, resumedQueue)"))
        assertTrue(startModule.contains("careerEndKeyAlreadyCredited(savedKeyAfterRetry, i, resumedQueue)"))

        var dir: File? = File(System.getProperty("user.dir") ?: ".").absoluteFile
        var campaignSrc: String? = null
        repeat(8) {
            val f = File(dir, "android/app/src/main/java/com/steve1316/uma_android_automation/bot/Campaign.kt")
            if (f.isFile) campaignSrc = f.readText().replace("\r\n", "\n")
            dir = dir?.parentFile
        }
        assertFalse(campaignSrc!!.contains("isUnkeyedPriorCareerEndDuplicate"))
        assertTrue(campaignSrc!!.contains("if (careerEndAlreadyRecorded(recordedKey, resolvedName, scenarioToken, trainee.fans, game.careerLaunched, completed, nowMs))"))
    }

    @Test
    fun `duplicate sparks attach to exact credited owner run and revocation updates ledger currentRun`() {
        val creditedRun1 =
            com.steve1316.uma_android_automation.bot.CareerEndKey(
                trainee = "Oguri Cap",
                scenario = "URA Finale",
                fans = 120_000,
                atMs = 1_000L,
                credited = true,
                creditedRun = 1,
            )
        // Run 1 credited, Run 2 skipped, Run 3 hits Run 1's leftover end screen -> sparks belong to Run 1, never Run 2.
        assertEquals(
            1,
            StartModule.creditedOwnerRunForDuplicate(currentRun = 3, savedCareerEndKey = creditedRun1, lastCreditedRun = 1),
        )
        // Prior session's rebased key (creditedRun = 0) must never attach sparks to a current-session run.
        assertEquals(
            null,
            StartModule.creditedOwnerRunForDuplicate(currentRun = 2, savedCareerEndKey = creditedRun1.copy(creditedRun = 0), lastCreditedRun = null),
        )
        // Unkeyed prior credited run uses lastCreditedRun.
        assertEquals(
            1,
            StartModule.creditedOwnerRunForDuplicate(currentRun = 3, savedCareerEndKey = null, lastCreditedRun = 1),
        )

        // Revocation updates ledger.currentRun so a process death after revocation reports the revoked run, not the skipped/subsequent run.
        val ledger =
            SessionLedger("sess-revoke-cur", 1_000L, "1.10.3", 10).apply {
                queueEnabled = true
                totalRuns = 3
                currentRun = 3
                completedRuns = 1
                phase = StartModule.PHASE_LAUNCHING
            }
        ledger.currentRun = 1
        ledger.completedRuns = 0
        ledger.phase = StartModule.PHASE_CAREER
        assertEquals(1, ledger.openJson().getInt("currentRun"))

        val startSrc = startModuleSrc()
        val haltBody = startSrc.substringAfter("fun haltCareerNotFinished(run: Int) {").substringBefore("\n                }\n")
        assertTrue(haltBody.indexOf("targetRun = run") in 0 until haltBody.indexOf("QueueLedger.refreshOpenSession("))
        val dupRevoke = startSrc.substringAfter("if (priorRunToRevoke != null) {").substringBefore("} else {")
        assertTrue(dupRevoke.indexOf("targetRun = priorRunToRevoke") in 0 until dupRevoke.indexOf("QueueLedger.refreshOpenSession("))
        assertTrue(startSrc.contains("dupSparksOwnerRun?.let { owner -> attachCareerEndSparks(ledger, owner, seqAfterInitialDuplicate) }"))
    }

    @Test
    fun `Start Career tap clears prior active credit before publishing launch deck so a crash before navigate returns does not revoke credit`() {
        var persistedKey: com.steve1316.uma_android_automation.bot.CareerEndKey? =
            com.steve1316.uma_android_automation.bot.CareerEndKey(
                trainee = "Oguri Cap",
                scenario = "URA Finale",
                fans = 120_000,
                atMs = 1_000L,
                credited = true,
                creditedRun = 1,
            )
        var persistedLastCredited: Int? = 1
        val events = mutableListOf<String>()
        onStartCareerTapped(
            clearPriorCareerState = {
                events += "clear"
                persistedKey = null
                persistedLastCredited = null
            },
            publishLaunchDeck = {
                events += "publish"
            },
        )
        assertEquals(listOf("clear", "publish"), events, "prior credit must be cleared before publishing the new launch deck")
        // Simulating process death immediately after Start Career (before navigate() returns): PHASE_LAUNCHING stays saved
        // for run 2, but with prior credit cleared the next cold start must NOT revoke run 1's valid credit.
        assertFalse(
            StartModule.isPriorLaunchingRunCredited(
                priorRun = 1,
                savedCareerEndKey = persistedKey,
                lastCreditedRun = persistedLastCredited,
            ),
        )
        assertFalse(
            StartModule.shouldHaltUnfinishedPriorCareerOnLaunchingResume(
                resumedFromLaunchingRun = 1,
                savedCareerEndKey = persistedKey,
                probeState = CareerLaunchNavigator.LaunchScreenState.CINEMATIC_INTRO,
                probeQuickModeDialog = false,
                lastCreditedRun = persistedLastCredited,
            ),
        )

        var dir: File? = File(System.getProperty("user.dir") ?: ".").absoluteFile
        var navSrc: String? = null
        repeat(8) {
            val f = File(dir, "android/app/src/main/java/com/steve1316/uma_android_automation/CareerLaunchNavigator.kt")
            if (f.isFile) navSrc = f.readText().replace("\r\n", "\n")
            dir = dir?.parentFile
        }
        val preRun = navSrc!!.substringAfter("private fun handlePreRunConfirmation(): TransitionResult {").substringBefore("\n    /**")
        val tappedIdx = preRun.indexOf("careerStartTapped = true")
        val hookIdx = preRun.indexOf("onStartCareerTapped(")
        val clearIdx = preRun.indexOf("StartModule.clearPriorCareerInFlightState(context)")
        val waitIdx = preRun.indexOf("waitSafe(3.0)")
        assertTrue(tappedIdx in 0 until hookIdx && hookIdx < clearIdx && clearIdx < waitIdx, "handlePreRunConfirmation must clear prior credit right after careerStartTapped = true and before waitSafe")
    }

    @Test
    fun `stale uncredited key falls back to lastCreditedRun and failed post-tap nav persists PHASE_CAREER`() {
        // 1. Stale uncredited key (from an earlier revocation) + replayed unreadable-fans credit (lastCreditedRun = 1):
        // both duplicate spark owner and CAREER_NOT_FINISHED revocation resolve to run 1; with lastCreditedRun null, both stay null.
        val revokedKey =
            com.steve1316.uma_android_automation.bot.CareerEndKey(
                trainee = "Oguri Cap",
                scenario = "URA Finale",
                fans = 120_000,
                atMs = 1_000L,
                credited = false,
                creditedRun = null,
            )
        assertEquals(1, StartModule.creditedOwnerRunForDuplicate(currentRun = 2, savedCareerEndKey = revokedKey, lastCreditedRun = 1))
        assertEquals(null, StartModule.creditedOwnerRunForDuplicate(currentRun = 2, savedCareerEndKey = revokedKey, lastCreditedRun = null))
        assertEquals(
            1,
            StartModule.priorRunForDuplicateCareerNotFinished(
                dupExitKind = StartModule.Companion.DuplicateExitKind.FINALIZE_FAILED,
                reasonKey = "CAREER_NOT_FINISHED",
                resumedFromLaunchingRun = null,
                currentRun = 2,
                savedCareerEndKey = revokedKey,
                lastCreditedRun = 1,
            ),
        )
        assertEquals(
            null,
            StartModule.priorRunForDuplicateCareerNotFinished(
                dupExitKind = StartModule.Companion.DuplicateExitKind.FINALIZE_FAILED,
                reasonKey = "CAREER_NOT_FINISHED",
                resumedFromLaunchingRun = 1,
                currentRun = 2,
                savedCareerEndKey = revokedKey,
                lastCreditedRun = null,
            ),
        )

        // 3. Production wiring: Game.start close block persists PHASE_CAREER via onNewCareerLaunched when Start Career was tapped
        // even if navigation fails or is interrupted; resolveDuplicateCareerEndCredit does the same on failed-after-launch.
        var dir: File? = File(System.getProperty("user.dir") ?: ".").absoluteFile
        var gameSrc: String? = null
        repeat(8) {
            val f = File(dir, "android/app/src/main/java/com/steve1316/uma_android_automation/bot/Game.kt")
            if (f.isFile) gameSrc = f.readText().replace("\r\n", "\n")
            dir = dir?.parentFile
        }
        val closeBlock = gameSrc!!.substringAfter("readNavCareerStarted = { navigator.careerStartTapped || navigator.careerResumed },").substringBefore("if (interruptedError != null)")
        assertTrue(closeBlock.contains("if (navigator.careerStartTapped && navigator.hasExportedCareerLaunch()) {") && closeBlock.contains("onNewCareerLaunched()"))
        assertFalse(closeBlock.contains("careerLaunched = true"), "close block must not mutate careerLaunched before shouldRefuseUnfinishedPriorCareerNavResult")

        val startSrc = startModuleSrc()
        val dupFailBlock = startSrc.substringAfter("if (!navResult.success) {\n            logNavigationFailure(navResult)").substringBefore("val leftCareer =")
        assertTrue(dupFailBlock.contains("coldStartFailureLaunchedNewCareer(navResult)") && dupFailBlock.contains("onReplacementCareerLaunched?.invoke()"))
    }

    @Test
    fun `Grand Concert Complete Career home probe classifies as CAREER_SUMMARY without revoking credit and isHomeCareerInProgress catches capture errors`() {
        val creditedRun1 =
            com.steve1316.uma_android_automation.bot.CareerEndKey(
                trainee = "Oguri Cap",
                scenario = "Grand Concert",
                fans = 120_000,
                atMs = 1_000L,
                credited = true,
                creditedRun = 1,
            )
        // CAREER_SUMMARY keeps positive career signal for fresh cold starts while never triggering unfinished-career credit revocation.
        assertTrue(CareerLaunchNavigator.isPositiveCareerSignalState(CareerLaunchNavigator.LaunchScreenState.CAREER_SUMMARY))
        assertFalse(
            StartModule.shouldHaltUnfinishedPriorCareerOnLaunchingResume(
                resumedFromLaunchingRun = 1,
                savedCareerEndKey = creditedRun1,
                probeState = CareerLaunchNavigator.LaunchScreenState.CAREER_SUMMARY,
                probeQuickModeDialog = false,
                lastCreditedRun = 1,
            ),
            "Grand Concert Complete Career probe state CAREER_SUMMARY must never revoke prior run credit",
        )

        // Behavioral check: capture failure inside isHomeCareerInProgress() returns false instead of escaping to ENDED_WITH_ERROR.
        val unsafeClass = Class.forName("sun.misc.Unsafe")
        val theUnsafe = unsafeClass.getDeclaredField("theUnsafe").apply { isAccessible = true }.get(null)
        val nav = unsafeClass.getMethod("allocateInstance", Class::class.java).invoke(theUnsafe, CareerLaunchNavigator::class.java) as CareerLaunchNavigator
        assertFalse(nav.isHomeCareerInProgress(), "non-interrupt capture exception in isHomeCareerInProgress must return false")

        var dir: File? = File(System.getProperty("user.dir") ?: ".").absoluteFile
        var navSrc: String? = null
        repeat(8) {
            val f = File(dir, "android/app/src/main/java/com/steve1316/uma_android_automation/CareerLaunchNavigator.kt")
            if (f.isFile) navSrc = f.readText().replace("\r\n", "\n")
            dir = dir?.parentFile
        }
        val gcBlock = navSrc!!.substringAfter("private fun detectScreenState(").substringBefore("if (ButtonCompleteCareer.check(")
        assertTrue(gcBlock.contains("detectGrandConcertCompleteCareerIfPresent"), "Grand Concert Complete Career must route through detectGrandConcertCompleteCareerIfPresent")

        // Cold-start flag trace for a fresh non-resumed queue start when the Home probe did not confirm a career:
        // StartModule passes careerInFlight=false -> Game.start() passes careerInFlight=false -> shouldAllowSharedRaceControls is false.
        val runInFlight = StartModule.runEnteredWithCareerInFlight(false, runIndex = 1, startFromRun = 1, coldStartConfirmedCareer = false)
        assertFalse(runInFlight)
        val navInFlight =
            com.steve1316.uma_android_automation.bot.Game.navigatorCareerInFlight(
                careerInFlight = runInFlight,
                careerLaunched = false,
                onTrainingSelection = false,
                observedInCareerScreen = false,
            )
        assertFalse(navInFlight)
        val allowShared =
            CareerLaunchNavigator.shouldAllowSharedRaceControls(
                careerInFlight = navInFlight,
                resumingInProgressCareer = false,
                liveGameAttached = false,
                careerResumed = false,
                careerLaunchInitiated = false,
                followsFinishedCareer = false,
                newCareerLaunched = false,
            )
        assertFalse(allowShared, "cold-start without career evidence must keep shared Daily Race / Team Trials controls gated")
        // Career-only anchors (ButtonRace, ButtonChangeRunningStyle) still hand off even when allowShared is false.
        assertTrue(
            CareerLaunchNavigator.isActiveCareerScreenControl(
                allowSharedRaceControls = allowShared,
                careerOnlyControl = { true },
                sharedRaceControl = { false },
            ),
        )
        assertFalse(
            CareerLaunchNavigator.isActiveCareerScreenControl(
                allowSharedRaceControls = allowShared,
                careerOnlyControl = { false },
                sharedRaceControl = { true },
            ),
        )

        // Grand Concert Complete Career is career-only: Home probe returns CAREER_SUMMARY (never revoking credit),
        // while a normal navigate() loop hands off to ACTIVE_TRAINING_MENU for the Lessons drain even when allowShared is false.
        assertEquals(
            CareerLaunchNavigator.LaunchScreenState.CAREER_SUMMARY,
            CareerLaunchNavigator.grandConcertCompleteCareerState(
                campaignWillDriveThisScreen = true,
                isHomeProbe = true,
                allowSharedRaceControls = allowShared,
            ),
        )
        assertEquals(
            CareerLaunchNavigator.LaunchScreenState.ACTIVE_TRAINING_MENU,
            CareerLaunchNavigator.grandConcertCompleteCareerState(
                campaignWillDriveThisScreen = true,
                isHomeProbe = false,
                allowSharedRaceControls = allowShared,
            ),
            "fresh cold-start navigate() on Grand Concert Complete Career must hand off to ACTIVE_TRAINING_MENU for the Lessons drain",
        )
        assertEquals(
            CareerLaunchNavigator.LaunchScreenState.CAREER_SUMMARY,
            CareerLaunchNavigator.grandConcertCompleteCareerState(
                campaignWillDriveThisScreen = false,
                isHomeProbe = false,
                allowSharedRaceControls = true,
            ),
        )
    }

    @Test
    fun `Grand Concert Complete Career during cold-start refusal stays CAREER_SUMMARY without revoking credit while unfinished careers still refuse`() {
        val prevRunning = com.steve1316.automation_library.utils.BotService.isRunning
        val prevStop = StartModule.queueStopRequested
        val prevVerdict = com.steve1316.uma_android_automation.bot.CareerFinalizeGate.verdict
        try {
            com.steve1316.automation_library.utils.BotService.isRunning = true
            StartModule.queueStopRequested = false

            val ctx = object : android.content.ContextWrapper(null) {}

            // 1. Cold-start Home probe sets inHomeProbe=true and classifies Grand Concert Complete Career as CAREER_SUMMARY.
            val navRefuse = CareerLaunchNavigator(ctx)
            navRefuse.testScreenDetector = { _, _ ->
                navRefuse.detectGrandConcertCompleteCareerIfPresent { true }
                    ?: CareerLaunchNavigator.LaunchScreenState.UNKNOWN
            }
            assertFalse(navRefuse.isOnHomeScreen())
            assertEquals(
                CareerLaunchNavigator.LaunchScreenState.CAREER_SUMMARY,
                navRefuse.lastHomeProbeState,
                "isOnHomeScreen() must arm inHomeProbe so Grand Concert Complete Career reads as CAREER_SUMMARY",
            )

            // 2. Resumed PHASE_LAUNCHING navigate() with refuseUnfinishedCareerOnColdStart=true treats Grand Concert
            // Complete Career as CAREER_SUMMARY (never ACTIVE_TRAINING_MENU / CAREER_NOT_FINISHED that revokes credit).
            com.steve1316.uma_android_automation.bot.CareerFinalizeGate.arm(
                com.steve1316.uma_android_automation.bot.FinalizeVerdict(
                    careerToken = "test-gc-refuse",
                    queueRun = 1,
                    trainee = "Oguri Cap",
                    scenario = "Grand Concert",
                    objective = "rank",
                    approved = false,
                    verifiedRemainingSp = 300,
                    sessionTimestampMs = System.currentTimeMillis(),
                    reason = "UNSPENT_SKILL_POINTS: test guard",
                    armedAtMs = System.currentTimeMillis(),
                    dialogResolvableBelowSp = null,
                ),
            )
            navRefuse.refuseUnfinishedCareerOnColdStart = true
            val gcRefuseRes = navRefuse.navigate(reuseLastLaunchSetup = true)
            assertEquals(
                CareerLaunchNavigator.LaunchScreenState.CAREER_SUMMARY.name,
                gcRefuseRes.lastDetectedState,
                "cold-start refusal navigate() on Grand Concert Complete Career must classify as CAREER_SUMMARY (got ${gcRefuseRes.lastDetectedState}, reasonKey=${gcRefuseRes.reasonKey})",
            )
            assertFalse(
                gcRefuseRes.reasonKey == "CAREER_NOT_FINISHED",
                "Grand Concert Complete Career under refuseUnfinishedCareerOnColdStart must not return CAREER_NOT_FINISHED and revoke credit",
            )

            // 3. A genuinely unfinished career screen (ACTIVE_TRAINING_MENU) is still refused with CAREER_NOT_FINISHED.
            val navUnfinished = CareerLaunchNavigator(ctx)
            navUnfinished.refuseUnfinishedCareerOnColdStart = true
            navUnfinished.testScreenDetector = { _, _ -> CareerLaunchNavigator.LaunchScreenState.ACTIVE_TRAINING_MENU }
            val unfinishedRes = navUnfinished.navigate(reuseLastLaunchSetup = true)
            assertFalse(unfinishedRes.success)
            assertEquals("CAREER_NOT_FINISHED", unfinishedRes.reasonKey, "genuinely unfinished career must still refuse with CAREER_NOT_FINISHED")

            // 4. Fresh cold start (refuseUnfinishedCareerOnColdStart=false) after isOnHomeScreen() still hands off
            // Grand Concert Complete Career to ACTIVE_TRAINING_MENU for the Lessons drain even with allowSharedRaceControls=false.
            com.steve1316.uma_android_automation.bot.CareerFinalizeGate.clear()
            val navFresh = CareerLaunchNavigator(ctx)
            var capturedAllowShared: Boolean? = null
            navFresh.testScreenDetector = { _, allowShared ->
                capturedAllowShared = allowShared
                navFresh.detectGrandConcertCompleteCareerIfPresent { true }
                    ?: CareerLaunchNavigator.LaunchScreenState.UNKNOWN
            }
            assertFalse(navFresh.isOnHomeScreen())
            assertEquals(CareerLaunchNavigator.LaunchScreenState.CAREER_SUMMARY, navFresh.lastHomeProbeState)
            val freshRes = navFresh.navigate(reuseLastLaunchSetup = true, coldStartOnHome = false, careerInFlight = false)
            assertEquals(false, capturedAllowShared, "fresh cold start without career evidence keeps shared race controls disabled")
            assertTrue(freshRes.success, "fresh cold start on Grand Concert Complete Career must hand off to ACTIVE_TRAINING_MENU")
            assertEquals(CareerLaunchNavigator.LaunchScreenState.ACTIVE_TRAINING_MENU.name, freshRes.lastDetectedState)
        } finally {
            com.steve1316.automation_library.utils.BotService.isRunning = prevRunning
            StartModule.queueStopRequested = prevStop
            if (prevVerdict != null) {
                com.steve1316.uma_android_automation.bot.CareerFinalizeGate.arm(prevVerdict)
            } else {
                com.steve1316.uma_android_automation.bot.CareerFinalizeGate.clear()
            }
        }
    }

    @Test
    fun `cold-start refusal reads the finished career's own screens as previous until Home and still refuses an unfinished career`() {
        val pill = com.steve1316.uma_android_automation.utils.PersistentSkipState.OFF
        val prevRunning = com.steve1316.automation_library.utils.BotService.isRunning
        val prevStop = StartModule.queueStopRequested
        val ctx = object : android.content.ContextWrapper(null) {}

        /** Shows [screens] one per look and stops after the last. Reads a Skip pill and a colour-only Start Career at each look and at the end. */
        fun reads(refuse: Boolean, screens: List<CareerLaunchNavigator.LaunchScreenState>): List<Pair<CareerLaunchNavigator.LaunchScreenState?, Boolean>> {
            StartModule.queueStopRequested = false
            val nav = CareerLaunchNavigator(ctx)
            nav.refuseUnfinishedCareerOnColdStart = refuse
            val seen = mutableListOf<Pair<CareerLaunchNavigator.LaunchScreenState?, Boolean>>()
            val look = { seen += nav.classifySkipPillOnScreen(pill) { false } to nav.detectPreRunConfirmationOnScreen({ false }, { true }) }
            nav.testScreenDetector = { _, _ ->
                look()
                screens.getOrNull(seen.size - 1) ?: CareerLaunchNavigator.LaunchScreenState.UNKNOWN.also { StartModule.queueStopRequested = true }
            }
            nav.navigate(reuseLastLaunchSetup = true)
            look()
            return seen
        }
        try {
            com.steve1316.automation_library.utils.BotService.isRunning = true
            com.steve1316.uma_android_automation.bot.CareerFinalizeGate.clear()
            val launchReads = CareerLaunchNavigator.LaunchScreenState.QUICK_MODE_PROMPT to true
            val previousReads = CareerLaunchNavigator.LaunchScreenState.TAP_TO_CONTINUE to false
            for (end in listOf(CareerLaunchNavigator.LaunchScreenState.CAREER_SUMMARY, CareerLaunchNavigator.LaunchScreenState.COMPLETE_CAREER_CONFIRMATION)) {
                assertEquals(listOf(launchReads, previousReads), reads(refuse = true, screens = listOf(end)).take(2), "after $end")
                val untilHome = reads(refuse = true, screens = listOf(end, CareerLaunchNavigator.LaunchScreenState.HOME_SCREEN))
                assertEquals(listOf(launchReads, previousReads, launchReads), untilHome.take(3), "Home ends it, after $end")
                assertEquals(listOf(launchReads, launchReads), reads(refuse = false, screens = listOf(end)).take(2), "no credited prior run, after $end")
            }

            assertEquals(launchReads, reads(refuse = true, screens = listOf(CareerLaunchNavigator.LaunchScreenState.POST_RUN_RESULTS)).last(), "a results Next proves no finished career")

            // The whole pass: a Skip pill on the finished career's screens must not end it as unfinished.
            StartModule.queueStopRequested = false
            val finished = CareerLaunchNavigator(ctx)
            finished.refuseUnfinishedCareerOnColdStart = true
            var looks = 0
            finished.testScreenDetector = { _, _ ->
                looks++
                when (looks) {
                    1 -> CareerLaunchNavigator.LaunchScreenState.COMPLETE_CAREER_CONFIRMATION
                    2 -> finished.classifySkipPillOnScreen(pill) { false }!!
                    else -> CareerLaunchNavigator.LaunchScreenState.UNKNOWN.also { StartModule.queueStopRequested = true }
                }
            }
            finished.testScreenHandler = { CareerLaunchNavigator.TransitionResult.Continue }
            assertEquals(CareerLaunchNavigator.STOPPED_DURING_NAVIGATION, finished.navigate(reuseLastLaunchSetup = true).failureReason)

            // The next navigation of the same navigator starts without the finished career's screens.
            fun nextPill(screen: CareerLaunchNavigator.LaunchScreenState): CareerLaunchNavigator.LaunchScreenState? {
                StartModule.queueStopRequested = false
                val pills = mutableListOf<CareerLaunchNavigator.LaunchScreenState?>()
                finished.testScreenDetector = { _, _ ->
                    pills += finished.classifySkipPillOnScreen(pill) { false }
                    if (pills.size > 1) StartModule.queueStopRequested = true
                    screen
                }
                finished.navigate(reuseLastLaunchSetup = true)
                return pills.first()
            }
            nextPill(CareerLaunchNavigator.LaunchScreenState.CAREER_SUMMARY)
            assertEquals(CareerLaunchNavigator.LaunchScreenState.QUICK_MODE_PROMPT, nextPill(CareerLaunchNavigator.LaunchScreenState.UNKNOWN))

            // An unfinished career is refused, also when its end screen was read before.
            for (screens in listOf(
                listOf(CareerLaunchNavigator.LaunchScreenState.ACTIVE_TRAINING_MENU),
                listOf(CareerLaunchNavigator.LaunchScreenState.CAREER_SUMMARY, CareerLaunchNavigator.LaunchScreenState.ACTIVE_TRAINING_MENU),
                listOf(CareerLaunchNavigator.LaunchScreenState.CAREER_SUMMARY, CareerLaunchNavigator.LaunchScreenState.CONTINUE_CAREER_DIALOG),
            )) {
                StartModule.queueStopRequested = false
                val unfinished = CareerLaunchNavigator(ctx)
                unfinished.refuseUnfinishedCareerOnColdStart = true
                var look = 0
                unfinished.testScreenDetector = { _, _ -> screens[minOf(look++, screens.lastIndex)] }
                assertEquals("CAREER_NOT_FINISHED", unfinished.navigate(reuseLastLaunchSetup = true).reasonKey, "$screens")
            }
        } finally {
            com.steve1316.automation_library.utils.BotService.isRunning = prevRunning
            StartModule.queueStopRequested = prevStop
        }
    }

    /** Runs [block] on an in-memory queue state with a running bot. */
    private fun withQueueState(vararg rows: Pair<String, String>, block: (MutableMap<String, String>) -> Unit) {
        val prevRunning = com.steve1316.automation_library.utils.BotService.isRunning
        val prevStop = StartModule.queueStopRequested
        try {
            com.steve1316.automation_library.utils.BotService.isRunning = true
            com.steve1316.uma_android_automation.bot.CareerFinalizeGate.clear()
            StartModule.testQueueState = mutableMapOf(*rows)
            block(StartModule.testQueueState!!)
        } finally {
            StartModule.testQueueState = null
            com.steve1316.automation_library.utils.BotService.isRunning = prevRunning
            StartModule.queueStopRequested = prevStop
        }
    }

    @Test
    fun `a finished career keeps its credit when the next attempt begins on its results screens`() {
        val pill = com.steve1316.uma_android_automation.utils.PersistentSkipState.OFF
        val ctx = object : android.content.ContextWrapper(null) {}
        val summary = CareerLaunchNavigator.LaunchScreenState.CAREER_SUMMARY
        val finish = CareerLaunchNavigator.LaunchScreenState.COMPLETE_CAREER_CONFIRMATION
        val home = CareerLaunchNavigator.LaunchScreenState.HOME_SCREEN
        val training = CareerLaunchNavigator.LaunchScreenState.ACTIVE_TRAINING_MENU
        val prompt = CareerLaunchNavigator.LaunchScreenState.QUICK_MODE_PROMPT
        val body = CareerLaunchNavigator.LaunchScreenState.TAP_TO_CONTINUE

        /** Shows [screens] in turn (null = a Skip pill), then stops. Returns how the pills were read and how the pass ended: a refusal's key, STOPPED or LAUNCHED. */
        fun pass(
            screens: List<CareerLaunchNavigator.LaunchScreenState?>,
            refuse: Boolean = false,
            followsFinished: Boolean = false,
        ): Pair<List<CareerLaunchNavigator.LaunchScreenState?>, String> {
            StartModule.queueStopRequested = false
            val nav = CareerLaunchNavigator(ctx)
            nav.refuseUnfinishedCareerOnColdStart = refuse
            nav.testScreenHandler = { state -> CareerLaunchNavigator.TransitionResult.Continue.takeIf { state != training } }
            val pills = mutableListOf<CareerLaunchNavigator.LaunchScreenState?>()
            var look = 0
            nav.testScreenDetector = { _, _ ->
                if (look < screens.size) {
                    screens[look++] ?: nav.classifySkipPillOnScreen(pill) { false }!!.also { pills += it }
                } else {
                    StartModule.queueStopRequested = true
                    CareerLaunchNavigator.LaunchScreenState.UNKNOWN
                }
            }
            val result = nav.navigate(reuseLastLaunchSetup = true, previousCareerComplete = followsFinished)
            val end =
                when {
                    result.careerLaunched -> "LAUNCHED"
                    result.failureReason == CareerLaunchNavigator.STOPPED_DURING_NAVIGATION -> "STOPPED"
                    else -> result.reasonKey
                }
            return pills to end
        }

        /** The resume's own probe: the state it reads from a Skip pill, and whether the queue halts on it. */
        fun probeHalts(): Pair<CareerLaunchNavigator.LaunchScreenState, Boolean> {
            val nav = CareerLaunchNavigator(ctx)
            nav.restoreFinishedCareerEndSeen()
            val state = nav.classifySkipPillOnScreen(pill) { false }!!
            val halts =
                StartModule.shouldHaltUnfinishedPriorCareerOnLaunchingResume(
                    resumedFromLaunchingRun = 1,
                    savedCareerEndKey = null,
                    probeState = state,
                    probeQuickModeDialog = false,
                    lastCreditedRun = 1,
                )
            return state to halts
        }

        for (end in listOf(summary, finish)) {
            // Stopped or killed between Finish and Home, then started again or retried.
            for (followsFinished in listOf(true, false)) {
                withQueueState("lastCreditedRun" to "1") {
                    pass(listOf(end), refuse = !followsFinished, followsFinished = followsFinished)
                    assertEquals(body to false, probeHalts(), "$end, followsFinished=$followsFinished")
                    assertEquals(listOf(body, body) to "STOPPED", pass(listOf(null, null), refuse = true), "$end, followsFinished=$followsFinished")
                    // A further attempt still knows it.
                    assertEquals(listOf(body), pass(listOf(null), refuse = true).first)
                    assertEquals("1", it["lastCreditedRun"])
                    // Past Home the queue's next career launches, and the finished one keeps its credit.
                    val launch = listOf(null, home, CareerLaunchNavigator.LaunchScreenState.PRE_RUN_CONFIRMATION, null, training)
                    assertEquals(listOf(body, prompt) to "LAUNCHED", pass(launch, refuse = true), "$end, followsFinished=$followsFinished")
                    assertEquals("1", it["lastCreditedRun"])
                }
            }
            // An unfinished career is still refused.
            withQueueState("lastCreditedRun" to "1") {
                pass(listOf(end), followsFinished = true)
                assertEquals("CAREER_NOT_FINISHED", pass(listOf(training), refuse = true).second)
                assertEquals("CAREER_NOT_FINISHED", pass(listOf(null, training), refuse = true).second)
            }
        }

        // Home ends it: the next pill belongs to a new career.
        withQueueState("lastCreditedRun" to "1") {
            pass(listOf(summary, home), followsFinished = true)
            assertEquals(prompt to true, probeHalts())
            assertEquals(listOf(prompt), pass(listOf(null), refuse = true).first)
        }
        withQueueState("lastCreditedRun" to "1") {
            pass(listOf(summary), followsFinished = true)
            assertEquals(listOf(body), pass(listOf(null, home), refuse = true).first)
            assertEquals(prompt to true, probeHalts())
        }

        // A career the bot started, or a later credited run, has its own screens.
        withQueueState("lastCreditedRun" to "1") {
            pass(listOf(summary), followsFinished = true)
            it["lastCreditedRun"] = ""
            assertEquals(prompt, probeHalts().first)
            it["lastCreditedRun"] = "2"
            assertEquals(prompt, probeHalts().first)
        }
        withQueueState("lastCreditedRun" to "1") {
            pass(listOf(summary), followsFinished = true)
            StartModule.markPersistedCareerEndCredited(ctx, 1, null)
            assertEquals(prompt, probeHalts().first, "the same run number credited again is another career")
        }

        // Nothing saved, no credited run, or a pass that proves no finished career: as before.
        withQueueState("lastCreditedRun" to "1") {
            assertEquals(prompt to true, probeHalts())
            pass(listOf(summary))
            assertEquals(prompt to true, probeHalts())
            pass(listOf(CareerLaunchNavigator.LaunchScreenState.POST_RUN_RESULTS), refuse = true)
            assertEquals(prompt to true, probeHalts())
        }
        withQueueState {
            pass(listOf(summary), followsFinished = true)
            assertEquals(prompt, probeHalts().first)
        }

        // Only a pass that refuses an unfinished career takes the saved screen as its own.
        withQueueState("lastCreditedRun" to "1") {
            pass(listOf(summary), followsFinished = true)
            assertEquals(listOf(prompt), pass(listOf(null)).first)
        }
    }

    @Test
    fun `a new career's setup screen ends the finished career and a screen that only looks like one does not`() {
        val ctx = object : android.content.ContextWrapper(null) {}
        val summary = CareerLaunchNavigator.LaunchScreenState.CAREER_SUMMARY
        val deck = CareerLaunchNavigator.LaunchScreenState.SUPPORT_DECK_SCREEN
        val startCareer = CareerLaunchNavigator.LaunchScreenState.PRE_RUN_CONFIRMATION
        val cinematic = CareerLaunchNavigator.LaunchScreenState.CINEMATIC_INTRO
        val training = CareerLaunchNavigator.LaunchScreenState.ACTIVE_TRAINING_MENU
        val prompt = CareerLaunchNavigator.LaunchScreenState.QUICK_MODE_PROMPT
        val body = CareerLaunchNavigator.LaunchScreenState.TAP_TO_CONTINUE
        val ended = listOf("lastCreditedRun" to "1", "finishedCareerEndRun" to "1").toTypedArray()

        /** Shows [screens] in turn (null = an Off Skip pill), each handled without a tap, then stops. Returns the pill reads and the result. */
        fun pass(
            vararg screens: CareerLaunchNavigator.LaunchScreenState?,
            followsFinished: Boolean = false,
            onHandled: (CareerLaunchNavigator.LaunchScreenState) -> Unit = {},
        ): Pair<List<CareerLaunchNavigator.LaunchScreenState?>, NavigationResult> {
            StartModule.queueStopRequested = false
            val nav = CareerLaunchNavigator(ctx)
            nav.refuseUnfinishedCareerOnColdStart = !followsFinished
            nav.testScreenHandler = { state ->
                onHandled(state)
                CareerLaunchNavigator.TransitionResult.Continue.takeIf { state != training }
            }
            val pills = mutableListOf<CareerLaunchNavigator.LaunchScreenState?>()
            var look = 0
            nav.testScreenDetector = { _, _ ->
                if (look < screens.size) {
                    screens[look++] ?: nav.classifySkipPillOnScreen(com.steve1316.uma_android_automation.utils.PersistentSkipState.OFF) { false }!!.also { pills += it }
                } else {
                    StartModule.queueStopRequested = true
                    CareerLaunchNavigator.LaunchScreenState.UNKNOWN
                }
            }
            return pills to nav.navigate(reuseLastLaunchSetup = true, previousCareerComplete = followsFinished)
        }

        fun assertLaunched(outcome: Pair<List<CareerLaunchNavigator.LaunchScreenState?>, NavigationResult>, order: String) {
            assertEquals(listOf(prompt), outcome.first, order)
            assertEquals(true to true, outcome.second.success to outcome.second.careerLaunched, "$order: ${outcome.second.reasonKey} ${outcome.second.failureReason}")
        }

        val setups = listOf(CareerLaunchNavigator.LaunchScreenState.SCENARIO_SELECT, CareerLaunchNavigator.LaunchScreenState.LEGACY_SELECT_SCREEN, deck, startCareer)
        for (setup in setups) {
            // The player went on past Home to the next career's setup, then pressed Start.
            withQueueState(*ended) {
                assertLaunched(pass(setup, startCareer, cinematic, null, training), "$setup")
                assertEquals("", it["finishedCareerEndRun"], "$setup")
                assertEquals("1", it["lastCreditedRun"], "$setup takes no credit back")
            }
            // Stopped or killed on it, or its launch retried: the saved mark is gone too.
            withQueueState(*ended) {
                pass(setup)
                assertEquals("", it["finishedCareerEndRun"], "$setup")
                assertLaunched(pass(startCareer, cinematic, null, training), "$setup, second attempt")
            }
        }
        // The end screen seen by the same attempt, and by the pass that follows a finished run.
        withQueueState("lastCreditedRun" to "1") {
            assertLaunched(pass(summary, deck, startCareer, cinematic, null, training), "same attempt")
            pass(summary, deck, followsFinished = true)
            assertEquals("", it["finishedCareerEndRun"])
        }
        // Stopped after the bot's Start Career tap: the next attempt reads the new career's own prompt.
        withQueueState(*ended) {
            pass(startCareer, onHandled = { state -> if (state == startCareer) it["lastCreditedRun"] = "" })
            assertEquals(listOf(prompt), pass(cinematic, null).first)
        }
        // A setup screen launches nothing by itself, so a career in the slot is still refused.
        withQueueState(*ended) { assertEquals("CAREER_NOT_FINISHED", pass(deck, training).second.reasonKey) }

        // Read from text, or also shown between results: the finished career's screens go on.
        for (other in listOf(
            CareerLaunchNavigator.LaunchScreenState.POST_RUN_RESULTS,
            CareerLaunchNavigator.LaunchScreenState.TRAINEE_SELECT_SCREEN,
            CareerLaunchNavigator.LaunchScreenState.TP_RESTORE_DIALOG,
            CareerLaunchNavigator.LaunchScreenState.RECOVER_TP_QUANTITY,
            CareerLaunchNavigator.LaunchScreenState.VETERAN_UMAMUSUME_MAX,
        )) {
            withQueueState(*ended) {
                assertEquals(listOf(body), pass(other, null).first, "$other")
                assertEquals("1", it["finishedCareerEndRun"], "$other")
                assertEquals("CAREER_NOT_FINISHED", pass(other, training).second.reasonKey, "$other")
            }
        }
        // A results banner in the colours of the Start Career tabs is no setup screen while the mark stands.
        withQueueState(*ended) {
            val nav = CareerLaunchNavigator(ctx)
            nav.restoreFinishedCareerEndSeen()
            assertFalse(nav.detectPreRunConfirmationOnScreen({ false }, { true }))
            assertTrue(nav.detectPreRunConfirmationOnScreen({ true }, { false }))
        }
    }

    @Test
    fun `the resume probe asks for the finished career only after a credited run, and a new credit forgets it`() {
        val start = startModuleSrc()
        val restore = start.indexOf("if (priorLaunchingRunCredited) coldStartNavigator?.restoreFinishedCareerEndSeen()")
        assertTrue(restore > 0)
        assertTrue(restore < start.indexOf("coldStartNavigator.isOnHomeScreen()"), "before the probe reads the screen")
        assertTrue(
            start.contains(
                "writeQueueStateValueInDb(db, LAST_CREDITED_RUN_SETTING, creditedRun.toString())\n" +
                    "                        writeQueueStateValueInDb(db, FINISHED_CAREER_END_RUN_SETTING, \"\")",
            ),
        )
    }

    @Test
    fun `resume after a credited run with unreadable fans does not credit the same career end to the next run`() {
        fun key(fans: Int, creditedRun: Int?) =
            CareerEndKey("Oguri Cap", "URA Finale", fans, atMs = 1_000L, credited = creditedRun != null, creditedRun = creditedRun)

        fun reenters(
            priorRun: Int? = 1,
            lastCreditedRun: Int? = 1,
            before: CareerEndKey? = null,
            after: CareerEndKey? = null,
            launched: Boolean = false,
        ) = StartModule.reentersCreditedCareerEnd(priorRun, lastCreditedRun, before, after, launched)

        // Run 1 wrote no key; the end screen is read again with and without readable fans.
        assertTrue(reenters())
        assertTrue(reenters(after = key(120_000, creditedRun = null)))
        assertTrue(reenters(before = key(90_000, creditedRun = 0)), "an older career's key says nothing about run 1")
        assertTrue(reenters(before = key(120_000, creditedRun = 1)), "run 1 has a key, but this time the fans did not read")

        // A career this run launched, with the same trainee, is a new one; so is one whose launch cleared the credit.
        assertFalse(reenters(after = key(80_000, creditedRun = null), launched = true))
        for (evidence in listOf("none", "saved phase", "launch tap", "run flag")) {
            // Without a credited run before it the phase counts as saved from the start, so no tap is needed to reach it.
            val handoff =
                StartModule.Companion.LaunchingPhaseCareerHandoff(launchingPriorRunCreditedNow = evidence != "saved phase", saveQueueState = { false }, onPersisted = {})
            if (evidence == "launch tap") handoff.onNewCareerLaunched()
            assertEquals(evidence == "saved phase", handoff.phaseCareerPersisted, evidence)
            assertEquals(evidence == "launch tap", handoff.exportedLaunchTapAttempted, evidence)
            assertEquals(evidence != "none", handoff.replacementCareerLaunched(lastRunCareerLaunched = evidence == "run flag"), "$evidence alone proves the launch")
        }
        assertFalse(reenters(lastCreditedRun = null))
        assertFalse(reenters(lastCreditedRun = 2))
        assertFalse(reenters(priorRun = null))
        assertFalse(reenters(before = key(120_000, creditedRun = 1), after = key(80_000, creditedRun = null)), "two readable ends are compared by their keys")

        // The resolver itself: a finished run with no matching key is a duplicate only on that evidence.
        for (reentered in listOf(true, false)) {
            val resolution = resolveCareerEndCreditOfStoppedRun(alreadyRecorded = false, priorCareerAlreadyCredited = false, reentersCreditedEnd = reentered)
            assertEquals(reentered, resolution.duplicateDetected)
            assertEquals(!reentered, resolution.result.code == TaskResultCode.TASK_RESULT_COMPLETE, "credited only when it is a new career")
        }

        val src = startModuleSrc()
        assertEquals(3, src.split("reentersCreditedEnd = reentersCreditedEnd(),").size, "first attempt and retry")
        assertTrue(src.contains("careerEndKeyBeforeRun = savedKey"))
    }

    @Test
    fun `cold-start refusal matches launching-resume probe on CINEMATIC_INTRO and TAP_TO_CONTINUE and bare pill after Home does not disable refusal`() {
        val creditedRun1 =
            com.steve1316.uma_android_automation.bot.CareerEndKey(
                trainee = "Oguri Cap",
                scenario = "URA Finale",
                fans = 120_000,
                atMs = 1_000L,
                credited = true,
                creditedRun = 1,
            )
        // 1. Every LaunchScreenState agrees between navigator cold-start refusal and StartModule launching-resume probe.
        for (state in CareerLaunchNavigator.LaunchScreenState.entries) {
            for (quickModeDialog in listOf(false, true)) {
                val navRefuses = CareerLaunchNavigator.isUnfinishedCareerStateForColdStartGuard(state, quickModeDialogPresent = quickModeDialog)
                val probeHalts =
                    StartModule.shouldHaltUnfinishedPriorCareerOnLaunchingResume(
                        resumedFromLaunchingRun = 1,
                        savedCareerEndKey = creditedRun1,
                        probeState = state,
                        probeQuickModeDialog = quickModeDialog,
                        lastCreditedRun = 1,
                    )
                assertEquals(probeHalts, navRefuses, "cold-start refusal and launching-resume probe must agree on $state (quickModeDialog=$quickModeDialog)")
            }
        }
        // 2. A bare TAP_TO_CONTINUE pill after Home sets newCareerLaunched but NOT careerLaunchScreenSeen,
        // so hasRealCareerLaunch() / hasExportedCareerLaunch() must remain false (must not disable refusal).
        val latchAfterBarePill =
            applyLaunchStateLatch(
                detectedState = CareerLaunchNavigator.LaunchScreenState.TAP_TO_CONTINUE,
                rosterSelectionPending = false,
                finalizeToHomeMode = false,
                launchFlowEntered = true,
                current = LaunchLatchUpdate(),
            )
        assertFalse(
            exportsCareerLaunched(latchAfterBarePill.careerLaunchInitiated, latchAfterBarePill.careerLaunchScreenSeen),
            "bare TAP_TO_CONTINUE pill after Home must not export a real career launch",
        )
        // Invoke private hasRealCareerLaunch() on a navigator in that latched state via reflection.
        val unsafeClass = Class.forName("sun.misc.Unsafe")
        val theUnsafe = unsafeClass.getDeclaredField("theUnsafe").apply { isAccessible = true }.get(null)
        val nav = unsafeClass.getMethod("allocateInstance", Class::class.java).invoke(theUnsafe, CareerLaunchNavigator::class.java) as CareerLaunchNavigator
        CareerLaunchNavigator::class.java.getDeclaredField("newCareerLaunched").apply {
            isAccessible = true
            setBoolean(nav, latchAfterBarePill.newCareerLaunched)
        }
        CareerLaunchNavigator::class.java.getDeclaredField("careerLaunchInitiated").apply {
            isAccessible = true
            setBoolean(nav, latchAfterBarePill.careerLaunchInitiated)
        }
        CareerLaunchNavigator::class.java.getDeclaredField("careerLaunchScreenSeen").apply {
            isAccessible = true
            setBoolean(nav, latchAfterBarePill.careerLaunchScreenSeen)
        }
        val hasReal = CareerLaunchNavigator::class.java.getDeclaredMethod("hasRealCareerLaunch").apply { isAccessible = true }
        assertFalse(hasReal.invoke(nav) as Boolean, "hasRealCareerLaunch must not treat bare TAP_TO_CONTINUE newCareerLaunched as a real launch")
    }

    @Test
    fun `duplicate CAREER_NOT_FINISHED revokes the most recently credited run over an older key and never revokes without credit evidence`() {
        val keyedRun1 =
            com.steve1316.uma_android_automation.bot.CareerEndKey(
                trainee = "Oguri Cap",
                scenario = "URA Finale",
                fans = 120_000,
                atMs = 1_000L,
                credited = true,
                creditedRun = 1,
            )
        // Run 1 credited with a key, Run 2 credited without a key (lastCreditedRun = 2), duplicate in Run 3 -> revokes Run 2, leaving Run 1 untouched.
        assertEquals(
            2,
            StartModule.priorRunForDuplicateCareerNotFinished(
                dupExitKind = StartModule.Companion.DuplicateExitKind.FINALIZE_FAILED,
                reasonKey = "CAREER_NOT_FINISHED",
                resumedFromLaunchingRun = 2,
                currentRun = 3,
                savedCareerEndKey = keyedRun1,
                lastCreditedRun = 2,
            ),
            "newer unkeyed lastCreditedRun=2 must be revoked instead of older keyed run 1",
        )
        // Neither source holds active credit -> no revocation (never infer currentRun - 1 or resumedFromLaunchingRun).
        assertEquals(
            null,
            StartModule.priorRunForDuplicateCareerNotFinished(
                dupExitKind = StartModule.Companion.DuplicateExitKind.FINALIZE_FAILED,
                reasonKey = "CAREER_NOT_FINISHED",
                resumedFromLaunchingRun = 2,
                currentRun = 3,
                savedCareerEndKey = null,
                lastCreditedRun = null,
            ),
            "zero credit evidence must never infer a run to revoke",
        )
    }

    @Test
    fun `failed PHASE_CAREER save does not latch phaseCareerPersisted and ledger stays PHASE_LAUNCHING until save succeeds`() {
        var saveAttempts = 0
        var ledgerUpdates = 0
        var persisted = false
        // First attempt fails (e.g. SQLite error): persisted stays false and ledger is not flipped to PHASE_CAREER.
        persisted =
            StartModule.tryPersistPhaseCareerOnce(
                alreadyPersisted = persisted,
                saveQueueState = {
                    saveAttempts++
                    false
                },
                onPersisted = { ledgerUpdates++ },
            )
        assertFalse(persisted, "failed saveQueueState must not latch phaseCareerPersisted")
        assertEquals(1, saveAttempts)
        assertEquals(0, ledgerUpdates)

        // Retry succeeds: persisted latches true and ledger updates once.
        persisted =
            StartModule.tryPersistPhaseCareerOnce(
                alreadyPersisted = persisted,
                saveQueueState = {
                    saveAttempts++
                    true
                },
                onPersisted = { ledgerUpdates++ },
            )
        assertTrue(persisted)
        assertEquals(2, saveAttempts)
        assertEquals(1, ledgerUpdates)

        // Third call is a no-op once latched.
        persisted =
            StartModule.tryPersistPhaseCareerOnce(
                alreadyPersisted = persisted,
                saveQueueState = {
                    saveAttempts++
                    true
                },
                onPersisted = { ledgerUpdates++ },
            )
        assertTrue(persisted)
        assertEquals(2, saveAttempts)
        assertEquals(1, ledgerUpdates)

        val startSrc = startModuleSrc()
        assertTrue(startSrc.contains("fun saveQueueState(context: Context, active: Boolean, currentRun: Int = 0, totalRuns: Int = 0, phase: String = PHASE_CAREER, completedRuns: Int? = null): Boolean"))
        assertTrue(startSrc.contains("ledger.phase = if (launchingPriorRunCreditedNow) StartModule.PHASE_LAUNCHING else StartModule.PHASE_CAREER"))
        assertTrue(startSrc.contains("tryPersistPhaseCareerOnce("))
    }

    @Test
    fun `navigator handleState refuses unfinished career states under cold-start guard and StartModule hands off refuseUnfinishedPriorCareer`() {
        // Behavioral proof through private handleState() on an allocated navigator:
        // with refuseUnfinishedCareerOnColdStart=true and no real career launch, handleState() must immediately
        // return TransitionResult.Failed(reasonKey = "CAREER_NOT_FINISHED") without invoking any screen handler.
        val unsafeClass = Class.forName("sun.misc.Unsafe")
        val theUnsafe = unsafeClass.getDeclaredField("theUnsafe").apply { isAccessible = true }.get(null)
        val nav = unsafeClass.getMethod("allocateInstance", Class::class.java).invoke(theUnsafe, CareerLaunchNavigator::class.java) as CareerLaunchNavigator
        nav.refuseUnfinishedCareerOnColdStart = true
        val handleStateMethod =
            CareerLaunchNavigator::class.java.getDeclaredMethod(
                "handleState",
                CareerLaunchNavigator.LaunchScreenState::class.java,
                Boolean::class.javaPrimitiveType,
                Boolean::class.javaPrimitiveType,
            ).apply { isAccessible = true }
        for (state in listOf(
            CareerLaunchNavigator.LaunchScreenState.ACTIVE_TRAINING_MENU,
            CareerLaunchNavigator.LaunchScreenState.CONTINUE_CAREER_DIALOG,
            CareerLaunchNavigator.LaunchScreenState.PURCHASE_ALARM_CLOCK_DIALOG,
            CareerLaunchNavigator.LaunchScreenState.TRAINING_SELECTION_SCREEN,
            CareerLaunchNavigator.LaunchScreenState.MID_CAREER_SKILL_SCREEN,
        )) {
            val result = handleStateMethod.invoke(nav, state, false, false)
            assertEquals("Failed", result.javaClass.simpleName, "handleState($state) must refuse unfinished career under cold-start guard")
            val reasonKey = result.javaClass.getMethod("getReasonKey").invoke(result)
            assertEquals("CAREER_NOT_FINISHED", reasonKey, "handleState($state) must return CAREER_NOT_FINISHED")
        }

        // StartModule hands off nextRunRefuseUnfinishedPriorCareer from loop -> runSingleGame -> Game.
        val startSrc = startModuleSrc()
        val loop = startSrc.substringAfter("for (i in startFromRun..totalRuns) {")
        val handoffIdx = loop.indexOf("nextRunRefuseUnfinishedPriorCareer = launchingPriorRunCreditedNow")
        val runIdx = loop.indexOf("var result = runSingleGame()")
        assertTrue(handoffIdx in 0 until runIdx, "loop must pass launchingPriorRunCreditedNow into nextRunRefuseUnfinishedPriorCareer before runSingleGame()")
        val runSingle = startSrc.substringAfter("private fun runSingleGame(").substringBefore("private fun runQueue(")
        assertTrue(runSingle.contains("val refuseUnfinishedPriorCareer = nextRunRefuseUnfinishedPriorCareer.also { nextRunRefuseUnfinishedPriorCareer = false }"))
        assertTrue(runSingle.contains("Game(context, selection, careerInFlight, careerLaunched, scenarioPicked, refuseUnfinishedPriorCareer, onNewCareerLaunched)"))
    }

    @Test
    fun `retry after credited launching resume over prior career end re-arms phase career callback and persists PHASE_CAREER`() {
        val unsafeClass = Class.forName("sun.misc.Unsafe")
        val theUnsafe = unsafeClass.getDeclaredField("theUnsafe").apply { isAccessible = true }.get(null)
        val startModule = unsafeClass.getMethod("allocateInstance", Class::class.java).invoke(theUnsafe, StartModule::class.java) as StartModule
        val refuseField = StartModule::class.java.getDeclaredField("nextRunRefuseUnfinishedPriorCareer").apply { isAccessible = true }
        val callbackField = StartModule::class.java.getDeclaredField("nextRunOnNewCareerLaunched").apply { isAccessible = true }

        // Cold start resumed PHASE_LAUNCHING(1) with run 1 credited and probed CAREER_SUMMARY (prior career's own end screen).
        val coldStartConfirmedCareer =
            CareerLaunchNavigator.isPositiveCareerSignalState(CareerLaunchNavigator.LaunchScreenState.CAREER_SUMMARY)
        assertTrue(coldStartConfirmedCareer)
        val runReEntersCareer =
            StartModule.runEnteredWithCareerInFlight(
                runCareerInFlight = false,
                runIndex = 2,
                startFromRun = 2,
                coldStartConfirmedCareer = coldStartConfirmedCareer,
            )
        assertTrue(runReEntersCareer)

        var phaseCareerPersisted = false
        var savedPhase = StartModule.PHASE_LAUNCHING
        var savedRun = 1
        val ledger =
            SessionLedger("sess-retry-phase", 1_000L, "1.10.3", 10).apply {
                queueEnabled = true
                totalRuns = 3
                currentRun = 2
                completedRuns = 1
                phase = StartModule.PHASE_LAUNCHING
            }
        val persistPhaseCareerOnLaunch: () -> Unit = {
            phaseCareerPersisted =
                StartModule.tryPersistPhaseCareerOnce(
                    alreadyPersisted = phaseCareerPersisted,
                    saveQueueState = {
                        savedRun = 2
                        savedPhase = StartModule.PHASE_CAREER
                        true
                    },
                    onPersisted = {
                        ledger.phase = StartModule.PHASE_CAREER
                    },
                )
        }

        // First attempt consumed both handoff fields in runSingleGame() and failed with a retryable error before launching run 2.
        refuseField.setBoolean(startModule, false)
        callbackField.set(startModule, null)
        assertTrue(
            StartModule.decideRunRetry(
                resultCode = TaskResultCode.TASK_RESULT_CONNECTION_ERROR,
                enableRunQueue = true,
                miscMode = false,
                diagnostic = false,
                queueStopRequested = false,
                skipRequested = false,
                botRunning = true,
                gameRecoveryFailed = false,
                accessibilityHalt = false,
                loadingStalled = false,
                retriesLeft = 1,
            ),
        )
        val runCareerInFlight = StartModule.retryCareerInFlight(runReEntersCareer, firstAttemptCareerStarted = false)
        assertTrue(runCareerInFlight)

        startModule.rearmRetryLaunchHandoff(
            launchingPriorRunCreditedNow = true,
            replacementCareerLaunched = false,
            phaseCareerPersisted = phaseCareerPersisted,
            persistPhaseCareerOnLaunch = persistPhaseCareerOnLaunch,
        )

        // Without a launched replacement career, refusal stays ON even when runCareerInFlight is true, and the phase callback is re-armed.
        assertTrue(refuseField.getBoolean(startModule), "refusal stays armed when no replacement career launched even if runCareerInFlight is true")
        @Suppress("UNCHECKED_CAST")
        val retryCallback = callbackField.get(startModule) as? (() -> Unit)
        assertTrue(retryCallback != null, "retry must re-arm nextRunOnNewCareerLaunched even when runReEntersCareer is true")
        retryCallback!!.invoke()
        assertTrue(phaseCareerPersisted)
        assertEquals(2, savedRun)
        assertEquals(StartModule.PHASE_CAREER, savedPhase)
        assertEquals(StartModule.PHASE_CAREER, ledger.phase)

        // Once PHASE_CAREER has already been persisted and replacement launched, neither refusal nor callback is re-armed.
        refuseField.setBoolean(startModule, false)
        callbackField.set(startModule, null)
        startModule.rearmRetryLaunchHandoff(
            launchingPriorRunCreditedNow = true,
            replacementCareerLaunched = true,
            phaseCareerPersisted = true,
            persistPhaseCareerOnLaunch = persistPhaseCareerOnLaunch,
        )
        assertFalse(refuseField.getBoolean(startModule))
        assertEquals(null, callbackField.get(startModule))

        // When !replacementCareerLaunched and !phaseCareerPersisted, both refusal and phase callback are re-armed.
        refuseField.setBoolean(startModule, false)
        callbackField.set(startModule, null)
        startModule.rearmRetryLaunchHandoff(
            launchingPriorRunCreditedNow = true,
            replacementCareerLaunched = false,
            phaseCareerPersisted = false,
            persistPhaseCareerOnLaunch = persistPhaseCareerOnLaunch,
        )
        assertTrue(refuseField.getBoolean(startModule))
        assertTrue(callbackField.get(startModule) != null)

        // Production wiring: retry block delegates to rearmRetryLaunchHandoff right before runSingleGame().
        val retryBlock = startModuleSrc().substringAfter("if (retried) {").substringBefore("result = runSingleGame()")
        assertTrue(retryBlock.contains("rearmRetryLaunchHandoff("))
    }

    @Test
    fun `credit revocation and PHASE_CAREER queue save commit atomically in one transaction on both revocation branches`() {
        // Behavioral rollback proof: if writing queueState rows throws inside the revocation transaction,
        // setTransactionSuccessful is never called so credit stays intact alongside PHASE_LAUNCHING.
        var committed = false
        var ended = false
        val stagedDb = mutableMapOf("lastCreditedRun" to "1", "careerEndKey" to "credited", "phase" to StartModule.PHASE_LAUNCHING)
        val pendingWrites = mutableMapOf<String, String>()
        val failedRevoke =
            StartModule.executeAtomicCreditRevocation(
                beginTransaction = { pendingWrites.clear() },
                setTransactionSuccessful = {
                    committed = true
                    stagedDb.putAll(pendingWrites)
                },
                endTransaction = { ended = true },
                clearCredit = {
                    pendingWrites["lastCreditedRun"] = ""
                    pendingWrites["careerEndKey"] = "uncredited"
                },
                writeQueueState = {
                    throw RuntimeException("simulated SQLite write failure before PHASE_CAREER")
                },
            )
        assertFalse(failedRevoke, "failing queueState write must fail the atomic revocation transaction")
        assertFalse(committed, "transaction must not commit when queueState write throws")
        assertTrue(ended, "transaction must always end in finally")
        assertEquals("1", stagedDb["lastCreditedRun"], "rolled-back credit must remain intact when PHASE_CAREER fails")
        assertEquals("credited", stagedDb["careerEndKey"])
        assertEquals(StartModule.PHASE_LAUNCHING, stagedDb["phase"])

        // Success commits both credit clear and PHASE_CAREER together.
        val succeededRevoke =
            StartModule.executeAtomicCreditRevocation(
                beginTransaction = { pendingWrites.clear() },
                setTransactionSuccessful = {
                    committed = true
                    stagedDb.putAll(pendingWrites)
                },
                endTransaction = { ended = true },
                clearCredit = {
                    pendingWrites["lastCreditedRun"] = ""
                    pendingWrites["careerEndKey"] = "uncredited"
                },
                writeQueueState = {
                    pendingWrites["phase"] = StartModule.PHASE_CAREER
                },
            )
        assertTrue(succeededRevoke)
        assertTrue(committed)
        assertEquals("", stagedDb["lastCreditedRun"])
        assertEquals("uncredited", stagedDb["careerEndKey"])
        assertEquals(StartModule.PHASE_CAREER, stagedDb["phase"])

        val startSrc = startModuleSrc()
        val haltBody = startSrc.substringAfter("fun haltCareerNotFinished(run: Int) {").substringBefore("\n                }\n")
        assertTrue(
            haltBody.contains("revokeCareerEndCreditAndSaveQueueState("),
            "haltCareerNotFinished must clear credit and save PHASE_CAREER atomically in one SQLite transaction",
        )
        assertFalse(
            haltBody.contains("clearPersistedCareerEndCredit("),
            "haltCareerNotFinished must not clear persisted credit in a separate transaction before saveQueueState",
        )
        assertTrue(
            haltBody.indexOf("revokeCareerEndCreditAndSaveQueueState(") in 0 until haltBody.indexOf("QueueLedger.refreshOpenSession("),
            "haltCareerNotFinished must commit atomic SQLite revocation before refreshing open-session JSON",
        )

        val dupRevoke = startSrc.substringAfter("if (priorRunToRevoke != null) {").substringBefore("} else {")
        assertTrue(
            dupRevoke.contains("revokeCareerEndCreditAndSaveQueueState("),
            "duplicate CAREER_NOT_FINISHED revocation must clear credit and save PHASE_CAREER atomically in one SQLite transaction",
        )
        assertFalse(
            dupRevoke.contains("clearPersistedCareerEndCredit("),
            "duplicate CAREER_NOT_FINISHED revocation must not clear persisted credit in a separate transaction before saveQueueState",
        )
        assertTrue(
            dupRevoke.indexOf("revokeCareerEndCreditAndSaveQueueState(") in 0 until dupRevoke.indexOf("QueueLedger.refreshOpenSession("),
            "duplicate CAREER_NOT_FINISHED revocation must commit atomic SQLite revocation before refreshing open-session JSON",
        )
    }

    @Test
    fun `failed credit revocation leaves ledger intact and failed atomic credit mark falls back to lastCreditedRun`() {
        val ledger =
            SessionLedger("sess-revoke-fail", 1_000L, "1.10.3", 10).apply {
                queueEnabled = true
                totalRuns = 3
                currentRun = 1
                completedRuns = 1
                phase = StartModule.PHASE_LAUNCHING
                addRun(RunRecord(1, 1_100L, 2_000L, "TASK_RESULT_COMPLETE", "Special_Week", "URA_Finale", "WIN", 78))
            }
        var finishLostCallbacks = 0
        var refreshCallbacks = 0
        var failureCallbacks = 0

        val failed =
            StartModule.applyCreditRevocation(
                revokedCompletedRuns = 0,
                targetRun = 1,
                ledger = ledger,
                revokePersisted = { false },
                onFinishLost = { finishLostCallbacks++ },
                onRefreshOpenSession = { refreshCallbacks++ },
                onFailure = { failureCallbacks++ },
            )
        assertFalse(failed, "applyCreditRevocation must return false when SQLite revocation failed")
        assertEquals(1, ledger.completedRuns, "failed SQLite revocation must leave ledger.completedRuns unchanged")
        assertEquals(StartModule.PHASE_LAUNCHING, ledger.phase, "failed SQLite revocation must leave ledger.phase unchanged")
        assertFalse(
            ledger.openJson(now = 2_500L).getJSONArray("runs").getJSONObject(0).optBoolean("finishLost"),
            "failed SQLite revocation must not mark finishLost",
        )
        assertEquals(0, finishLostCallbacks)
        assertEquals(0, refreshCallbacks)
        assertEquals(1, failureCallbacks)

        val succeeded =
            StartModule.applyCreditRevocation(
                revokedCompletedRuns = 0,
                targetRun = 1,
                ledger = ledger,
                revokePersisted = { true },
                onFinishLost = { finishLostCallbacks++ },
                onRefreshOpenSession = { refreshCallbacks++ },
                onFailure = { failureCallbacks++ },
            )
        assertTrue(succeeded)
        assertEquals(0, ledger.completedRuns)
        assertEquals(StartModule.PHASE_CAREER, ledger.phase)
        assertTrue(ledger.openJson(now = 2_500L).getJSONArray("runs").getJSONObject(0).optBoolean("finishLost"))
        assertEquals(1, finishLostCallbacks)
        assertEquals(1, refreshCallbacks)

        var fallbackWrites = 0
        val recoveredFallback =
            StartModule.executeMarkCareerEndCredited(
                runAtomic = { false },
                writeLastCreditedFallback = {
                    fallbackWrites++
                    true
                },
            )
        assertTrue(recoveredFallback, "failed atomic career-end credit mark must fall back to writing lastCreditedRun")
        assertEquals(1, fallbackWrites)

        var unnecessaryFallback = 0
        assertTrue(
            StartModule.executeMarkCareerEndCredited(
                runAtomic = { true },
                writeLastCreditedFallback = {
                    unnecessaryFallback++
                    true
                },
            ),
        )
        assertEquals(0, unnecessaryFallback, "successful atomic credit mark must not invoke fallback writer")

        val startSrc = startModuleSrc()
        val haltBody = startSrc.substringAfter("fun haltCareerNotFinished(run: Int) {").substringBefore("\n                }\n")
        assertTrue(haltBody.contains("applyCreditRevocation("))
        val dupRevoke = startSrc.substringAfter("if (priorRunToRevoke != null) {").substringBefore("} else {")
        assertTrue(dupRevoke.contains("applyCreditRevocation("))
    }

    @Test
    fun `credit mark fallback persists credited career-end key and gates PHASE_LAUNCHING save when disk write fails`() {
        val uncredited =
            com.steve1316.uma_android_automation.bot.CareerEndKey(
                trainee = "Oguri Cap",
                scenario = "URA Finale",
                fans = 120_000,
                atMs = 1_000L,
                credited = false,
                creditedRun = null,
            )
        var persistedKey: com.steve1316.uma_android_automation.bot.CareerEndKey? = uncredited
        var persistedLastCredited: Int? = null
        val recovered =
            StartModule.executeMarkCareerEndCredited(
                runAtomic = { false },
                writeLastCreditedFallback = {
                    StartModule.executeMarkCareerEndCreditFallback(
                        expectedKey = uncredited,
                        creditedRun = 1,
                        writeLastCredited = {
                            persistedLastCredited = 1
                            true
                        },
                        readSavedKey = { persistedKey },
                        writeCreditedKey = { updated ->
                            persistedKey = updated
                            true
                        },
                    )
                },
            )
        assertTrue(recovered, "fallback must succeed when both lastCreditedRun and careerEndKey writes succeed")
        assertEquals(1, persistedLastCredited)
        assertTrue(persistedKey?.credited == true && persistedKey?.creditedRun == 1, "fallback must mark the career-end key credited to run 1")
        assertTrue(
            com.steve1316.uma_android_automation.bot.careerEndKeyAlreadyCredited(persistedKey, currentRun = 2, resumedQueue = true),
            "after fallback persistence, run 2 resuming on run 1's summary must detect duplicate credit",
        )

        val failedLastWrite =
            StartModule.executeMarkCareerEndCredited(
                runAtomic = { false },
                writeLastCreditedFallback = {
                    StartModule.executeMarkCareerEndCreditFallback(
                        expectedKey = uncredited,
                        creditedRun = 1,
                        writeLastCredited = { false },
                        readSavedKey = { uncredited },
                        writeCreditedKey = { true },
                    )
                },
            )
        assertFalse(failedLastWrite, "failed lastCreditedRun write must return false")

        val failedKeyWrite =
            StartModule.executeMarkCareerEndCredited(
                runAtomic = { false },
                writeLastCreditedFallback = {
                    StartModule.executeMarkCareerEndCreditFallback(
                        expectedKey = uncredited,
                        creditedRun = 1,
                        writeLastCredited = { true },
                        readSavedKey = { uncredited },
                        writeCreditedKey = { false },
                    )
                },
            )
        assertFalse(failedKeyWrite, "failed careerEndKey write must return false")

        var retries = 0
        assertFalse(
            StartModule.shouldPersistLaunchingPhase(
                runFinished = true,
                careerFinished = true,
                creditMarkedOnDisk = false,
                retryMarkCredit = {
                    retries++
                    false
                },
            ),
            "must refuse PHASE_LAUNCHING save while career-end credit could not be persisted",
        )
        assertEquals(1, retries)
        assertTrue(
            StartModule.shouldPersistLaunchingPhase(
                runFinished = true,
                careerFinished = true,
                creditMarkedOnDisk = false,
                retryMarkCredit = {
                    retries++
                    true
                },
            ),
            "recovering the credit write on retry allows PHASE_LAUNCHING save",
        )
        assertEquals(2, retries)
        assertTrue(
            StartModule.shouldPersistLaunchingPhase(
                runFinished = true,
                careerFinished = false,
                creditMarkedOnDisk = false,
                retryMarkCredit = {
                    retries++
                    false
                },
            ),
            "non-career runs (misc) do not wait for career-end credit",
        )
        assertEquals(2, retries)
    }

    @Test
    fun `duplicate-end relaunch re-arms nextRunOnNewCareerLaunched so attach-time persistence recovers a failed first write`() {
        val unsafeClass = Class.forName("sun.misc.Unsafe")
        val theUnsafe = unsafeClass.getDeclaredField("theUnsafe").apply { isAccessible = true }.get(null)
        val startModule = unsafeClass.getMethod("allocateInstance", Class::class.java).invoke(theUnsafe, StartModule::class.java) as StartModule
        val callbackField = StartModule::class.java.getDeclaredField("nextRunOnNewCareerLaunched").apply { isAccessible = true }
        val launchedField = StartModule::class.java.getDeclaredField("nextRunCareerLaunched").apply { isAccessible = true }

        // Initial runSingleGame consumed nextRunOnNewCareerLaunched (now null), and direct write in duplicate recovery failed transiently.
        callbackField.set(startModule, null)
        var phaseCareerPersisted = false
        var persistAttempts = 0
        val persistPhaseCareerOnLaunch: () -> Unit = {
            persistAttempts++
            if (persistAttempts >= 2) phaseCareerPersisted = true
        }
        // Attempt 1 (direct call inside resolveDuplicateCareerEndCredit) failed transiently:
        persistPhaseCareerOnLaunch()
        assertFalse(phaseCareerPersisted)

        // armDuplicateRelaunchHandoff must re-arm nextRunOnNewCareerLaunched when navResult.careerLaunched is true.
        startModule.armDuplicateRelaunchHandoff(
            NavigationResult(success = true, careerLaunched = true, scenarioPicked = true, pickedScenario = "URA Finale"),
            persistPhaseCareerOnLaunch,
        )
        assertTrue(launchedField.getBoolean(startModule))
        @Suppress("UNCHECKED_CAST")
        val rearmed = callbackField.get(startModule) as? (() -> Unit)
        assertTrue(rearmed != null, "duplicate-end relaunch must re-arm nextRunOnNewCareerLaunched for Game.start attach-time retry")
        assertTrue(
            com.steve1316.uma_android_automation.bot.Game.shouldPersistPhaseOnCareerAttach(
                careerLaunched = true,
                refuseUnfinishedPriorCareer = false,
                enteredOnCareerEndScreen = false,
            ),
        )
        rearmed!!.invoke()
        assertTrue(phaseCareerPersisted, "invoking the re-armed attach callback must persist PHASE_CAREER")

        // When navResult.careerLaunched is false (e.g. resumed career), callback must not be armed.
        callbackField.set(startModule, null)
        startModule.armDuplicateRelaunchHandoff(
            NavigationResult(success = true, careerLaunched = false, careerResumed = true),
            persistPhaseCareerOnLaunch,
        )
        assertTrue(callbackField.get(startModule) == null)

        val startSrc = startModuleSrc()
        val dupFn = startSrc.substringAfter("private fun resolveDuplicateCareerEndCredit(").substringBefore("private fun runSingleGame(")
        assertTrue(
            dupFn.contains("armDuplicateRelaunchHandoff(navResult, onReplacementCareerLaunched)"),
            "resolveDuplicateCareerEndCredit must hand off relaunch state via armDuplicateRelaunchHandoff",
        )
    }

    @Test
    fun `credit mark fallback returns false when readSavedKey returns null for a non-null expected key`() {
        val uncredited =
            com.steve1316.uma_android_automation.bot.CareerEndKey(
                trainee = "Oguri Cap",
                scenario = "URA Finale",
                fans = 88_000,
                atMs = 1_000L,
                credited = false,
                creditedRun = null,
            )
        var writes = 0
        val ok =
            StartModule.executeMarkCareerEndCredited(
                runAtomic = { false },
                writeLastCreditedFallback = {
                    StartModule.executeMarkCareerEndCreditFallback(
                        expectedKey = uncredited,
                        creditedRun = 1,
                        writeLastCredited = { true },
                        readSavedKey = { null },
                        writeCreditedKey = {
                            writes++
                            true
                        },
                    )
                },
            )
        assertFalse(ok, "transient null read of careerEndKey when expectedKey != null must not report credit marked on disk")
        assertEquals(0, writes)

        // When expectedKey is null (unreadable fan count), lastCreditedRun alone is sufficient.
        val okWithoutExpectedKey =
            StartModule.executeMarkCareerEndCreditFallback(
                expectedKey = null,
                creditedRun = 1,
                writeLastCredited = { true },
                readSavedKey = { null },
                writeCreditedKey = {
                    writes++
                    true
                },
            )
        assertTrue(okWithoutExpectedKey)
    }

    @Test
    fun `failed credit persistence or PHASE_LAUNCHING save halts the queue before Stop After Career, rotation, or next launch`() {
        assertFalse(StartModule.canAdvanceAfterLaunchingCheckpoint(requiresCheckpoint = true, creditReady = false, saveSucceeded = true))
        assertFalse(StartModule.canAdvanceAfterLaunchingCheckpoint(requiresCheckpoint = true, creditReady = true, saveSucceeded = false))
        assertTrue(StartModule.canAdvanceAfterLaunchingCheckpoint(requiresCheckpoint = true, creditReady = true, saveSucceeded = true))
        assertTrue(StartModule.canAdvanceAfterLaunchingCheckpoint(requiresCheckpoint = false, creditReady = false, saveSucceeded = false))

        val startSrc = startModuleSrc()
        val launchNext = startSrc.substringAfter("if (postCareerAction == PostCareerAction.LAUNCH_NEXT) {").substringBefore("if (runFinished && stopAfterCareerRequested) {")
        val saveIdx = launchNext.indexOf("val launchingSaved = creditReady && saveQueueState(context, active = true, currentRun = i, totalRuns = totalRuns, phase = PHASE_LAUNCHING, completedRuns = completedRuns)")
        val gateIdx = launchNext.indexOf("if (canAdvanceAfterLaunchingCheckpoint(requiresCheckpoint = true, creditReady = creditReady, saveSucceeded = launchingSaved))")
        val writeFailedIdx = launchNext.indexOf("ledger.reasonKey = \"QUEUE_STATE_WRITE_FAILED\"")
        assertTrue(
            saveIdx in 0 until gateIdx && gateIdx < writeFailedIdx,
            "LAUNCH_NEXT must check saveQueueState(PHASE_LAUNCHING), gate via canAdvanceAfterLaunchingCheckpoint, and then halt with QUEUE_STATE_WRITE_FAILED",
        )
        val writeFailedBlock =
            launchNext
                .substringAfter("ledger.reasonKey = \"QUEUE_STATE_WRITE_FAILED\"")
                .substringBefore("previousRunLeftCareer = careerInSlot")
        assertTrue(
            Regex("""(?m)^\s*break\s*$""").containsMatchIn(writeFailedBlock),
            "QUEUE_STATE_WRITE_FAILED halt block itself must break before Stop After Career, finalize, rotation, or next launch",
        )
        val report =
            org.json.JSONObject()
                .put("kind", "RUN_HALTED")
                .put("queueEnabled", true)
                .put("totalRuns", 3)
                .put("runReached", 1)
                .put("resumable", true)
                .put("reasonKey", "QUEUE_STATE_WRITE_FAILED")
        val text = queueReportText(report)
        assertTrue(text.reason.contains("save its queue state"), "QueueReportText must render player words for QUEUE_STATE_WRITE_FAILED, got: ${text.reason}")
    }

    @Test
    fun `credit mark fallback rejects mismatched, conflicting, or missing careerEndKey before writing lastCreditedRun`() {
        val current =
            com.steve1316.uma_android_automation.bot.CareerEndKey(
                trainee = "Oguri Cap",
                scenario = "URA Finale",
                fans = 95_000,
                atMs = 2_000L,
                credited = false,
                creditedRun = null,
            )
        val olderCareer =
            com.steve1316.uma_android_automation.bot.CareerEndKey(
                trainee = "King Halo",
                scenario = "URA Finale",
                fans = 80_000,
                atMs = 1_000L,
                credited = false,
                creditedRun = null,
            )
        val creditedToOtherRun = current.copy(credited = true, creditedRun = 1)

        var lastCreditedWrites = 0
        var keyWrites = 0
        assertFalse(
            StartModule.executeMarkCareerEndCreditFallback(
                expectedKey = current,
                creditedRun = 2,
                writeLastCredited = {
                    lastCreditedWrites++
                    true
                },
                readSavedKey = { olderCareer },
                writeCreditedKey = {
                    keyWrites++
                    true
                },
            ),
            "fallback must fail when persisted careerEndKey belongs to a different career",
        )
        assertEquals(0, lastCreditedWrites, "mismatched careerEndKey must not write lastCreditedRun")
        assertEquals(0, keyWrites)

        assertFalse(
            StartModule.executeMarkCareerEndCreditFallback(
                expectedKey = current,
                creditedRun = 2,
                writeLastCredited = {
                    lastCreditedWrites++
                    true
                },
                readSavedKey = { creditedToOtherRun },
                writeCreditedKey = {
                    keyWrites++
                    true
                },
            ),
            "fallback must fail when persisted careerEndKey is already credited to another run",
        )
        assertEquals(0, lastCreditedWrites, "conflicting credit owner must not write lastCreditedRun")
        assertEquals(0, keyWrites)

        assertFalse(
            StartModule.executeMarkCareerEndCreditFallback(
                expectedKey = current,
                creditedRun = 2,
                writeLastCredited = {
                    lastCreditedWrites++
                    true
                },
                readSavedKey = { null },
                writeCreditedKey = {
                    keyWrites++
                    true
                },
            ),
            "fallback must fail when careerEndKey cannot be read for a non-null expected key",
        )
        assertEquals(0, lastCreditedWrites, "missing/unreadable careerEndKey must not write lastCreditedRun")

        // Atomic resolver: recovers a blank row left by a transient Campaign write failure, and throws
        // (rolling back the SQLite transaction) on unparseable, mismatched, or conflicting saved rows.
        val recovered =
            StartModule.resolveCareerEndKeyWriteForCredit(
                rawSaved = "",
                expectedKey = current,
                creditedRun = 2,
                matchAndCredit = { saved -> com.steve1316.uma_android_automation.bot.markCareerEndKeyCreditedIfMatches(saved, current, 2) },
            )
        assertEquals(current.copy(credited = true, creditedRun = 2, legacyUnversioned = false), recovered)
        assertEquals(
            null,
            StartModule.resolveCareerEndKeyWriteForCredit(
                rawSaved = com.steve1316.uma_android_automation.bot.careerEndKeyValue(olderCareer),
                expectedKey = null,
                creditedRun = 2,
                matchAndCredit = { saved -> com.steve1316.uma_android_automation.bot.markCareerEndKeyCreditedIfMatches(saved, null, 2) },
            ),
            "null expectedKey must leave any unrelated persisted careerEndKey untouched",
        )
        for (badRow in listOf(
            "corrupt-row",
            com.steve1316.uma_android_automation.bot.careerEndKeyValue(olderCareer),
            com.steve1316.uma_android_automation.bot.careerEndKeyValue(creditedToOtherRun),
        )) {
            var threw = false
            try {
                StartModule.resolveCareerEndKeyWriteForCredit(
                    rawSaved = badRow,
                    expectedKey = current,
                    creditedRun = 2,
                    matchAndCredit = { saved -> com.steve1316.uma_android_automation.bot.markCareerEndKeyCreditedIfMatches(saved, current, 2) },
                )
            } catch (_: IllegalStateException) {
                threw = true
            }
            assertTrue(threw, "atomic credit mark must throw and roll back for bad persisted row: $badRow")
        }
    }
}
