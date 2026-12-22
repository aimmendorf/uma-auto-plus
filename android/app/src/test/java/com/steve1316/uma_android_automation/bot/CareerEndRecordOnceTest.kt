package com.steve1316.uma_android_automation.bot

import com.steve1316.uma_android_automation.resolveCareerEndCreditOfStoppedRun
import com.steve1316.uma_android_automation.types.Trainee
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import java.io.File

/**
 * A career end re-entered after a process restart or a lost Finish plays the same career's end screen again. Its record was
 * already written, so the second pass must not add another one, while a career this run launched is always recorded.
 */
class CareerEndRecordOnceTest {
    private val now = 1_800_000_000_000L
    private val recorded = CareerEndKey("Tamamo_Cross", "Unity_Cup", 280692, now - 13 * 60 * 1000L)

    private fun matches(
        saved: CareerEndKey? = recorded,
        trainee: String = "Tamamo_Cross",
        scenario: String = "Unity_Cup",
        fans: Int = 280692,
        careerLaunched: Boolean = false,
        completed: Boolean = true,
        nowMs: Long = now,
    ) = careerEndAlreadyRecorded(saved, trainee, scenario, fans, careerLaunched, completed, nowMs)

    @Nested
    inner class Match {
        @Test
        fun `the same career resumed at its end screen is already recorded`() {
            assertTrue(matches())
        }

        @Test
        fun `a career this run launched is always recorded`() {
            assertFalse(matches(careerLaunched = true))
        }

        @Test
        fun `an unreadable final fan count never matches`() {
            assertFalse(matches(fans = -1))
            assertFalse(matches(saved = recorded.copy(fans = -1), fans = -1))
        }

        @Test
        fun `a different fan count is another career`() {
            assertFalse(matches(fans = 280693))
        }

        @Test
        fun `another trainee or scenario is another career`() {
            assertFalse(matches(trainee = "King_Halo"))
            assertFalse(matches(scenario = "URA_Finale"))
        }

        @Test
        fun `a record older than a day no longer matches`() {
            assertTrue(matches(nowMs = recorded.atMs + CAREER_END_KEY_MAX_AGE_MS))
            assertFalse(matches(nowMs = recorded.atMs + CAREER_END_KEY_MAX_AGE_MS + 1))
            assertFalse(matches(nowMs = recorded.atMs - 1), "a record dated in the future proves nothing")
        }

        @Test
        fun `nothing recorded or a stopped run writes`() {
            assertFalse(matches(saved = null))
            assertFalse(matches(completed = false))
        }
    }

    @Nested
    inner class Stored {
        @Test
        fun `the stored key reads back as written`() {
            assertEquals(recorded, parseCareerEndKey(careerEndKeyValue(recorded)))
        }

        @Test
        fun `a missing or damaged value reads as nothing recorded`() {
            assertNull(parseCareerEndKey(null))
            assertNull(parseCareerEndKey(""))
            assertNull(parseCareerEndKey("{not json"))
            assertNull(parseCareerEndKey("""{"trainee":"Tamamo_Cross","scenario":"Unity_Cup"}"""))
        }
    }

    @Nested
    inner class SkillPoints {
        @Test
        fun `skill points never read are reported unknown, not as the starting 120`() {
            val trainee = Trainee()
            assertEquals(-1, reportedSkillPoints(trainee.skillPoints, trainee.skillPointsReads))
            assertEquals(-1, reportedSkillPoints(350, 0))
        }

        @Test
        fun `a read value is reported, zero included`() {
            assertEquals(2, reportedSkillPoints(2, 1))
            assertEquals(0, reportedSkillPoints(0, 3))
        }
    }

    @Nested
    inner class ResumedCareerCounters {
        private val snapshot = CareerProgressSnapshot("Grass_Wonder", "URA_Finale", finaleRaces = 2, finaleWins = 2, atMs = now - 60_000L)

        @Test
        fun `progress snapshot round-trips and rejects malformed rows`() {
            assertEquals(snapshot, parseCareerProgressSnapshot(careerProgressSnapshotValue(snapshot)))
            assertNull(parseCareerProgressSnapshot(null))
            assertNull(parseCareerProgressSnapshot(""))
            assertNull(parseCareerProgressSnapshot("{broken"))
            assertNull(parseCareerProgressSnapshot("""{"trainee":"Grass_Wonder"}"""))
        }

        @Test
        fun `resumed career restores matching finale counters and rejects stale or freshly launched snapshots`() {
            assertEquals(snapshot, restoreCareerProgress(snapshot, "Grass_Wonder", "URA_Finale", careerLaunched = false, nowMs = now))
            assertNull(restoreCareerProgress(snapshot, "Grass_Wonder", "URA_Finale", careerLaunched = true, nowMs = now))
            assertNull(restoreCareerProgress(snapshot, "Nice_Nature", "URA_Finale", careerLaunched = false, nowMs = now))
            assertNull(restoreCareerProgress(snapshot, "Grass_Wonder", "Grand_Concert", careerLaunched = false, nowMs = now))
            assertNull(restoreCareerProgress(snapshot, "unknown", "URA_Finale", careerLaunched = false, nowMs = now))
            assertNull(restoreCareerProgress(snapshot, "Grass_Wonder", "URA_Finale", careerLaunched = false, nowMs = snapshot.atMs + CAREER_END_KEY_MAX_AGE_MS + 1))
            assertNull(restoreCareerProgress(snapshot, "Grass_Wonder", "URA_Finale", careerLaunched = false, nowMs = snapshot.atMs - 1))
            assertNull(restoreCareerProgress(snapshot.copy(finaleRaces = 0, finaleWins = 0), "Grass_Wonder", "URA_Finale", careerLaunched = false, nowMs = now))
            assertNull(restoreCareerProgress(snapshot.copy(finaleWins = 3), "Grass_Wonder", "URA_Finale", careerLaunched = false, nowMs = now))
        }

        @Test
        fun `resumed career reports unknown instead of fake zeros when no finale counts were restored or observed`() {
            assertEquals(null to null, reportedFinaleCounts(0, 0, careerResumed = true, restoredFromPriorProcess = false))
            assertEquals(2 to 2, reportedFinaleCounts(2, 2, careerResumed = true, restoredFromPriorProcess = true))
            assertEquals(1 to 1, reportedFinaleCounts(1, 1, careerResumed = true, restoredFromPriorProcess = false))
            assertEquals(0 to 0, reportedFinaleCounts(0, 0, careerResumed = false, restoredFromPriorProcess = false))
        }
    }

    @Nested
    inner class Wiring {
        private val campaign = source("bot/Campaign.kt")
        private val ledgerLine = campaign.substringAfter("override fun careerEndLedgerLine(result: TaskResult): String {").substringBefore("\n    }\n")

        @Test
        fun `the check runs before both corpus appends and the ledger line`() {
            val check = ledgerLine.indexOf("if (careerEndAlreadyRecorded(")
            assertTrue(check > 0)
            assertTrue(check < ledgerLine.indexOf("OutcomeCorpus.append(game.myContext, record)"))
            assertTrue(check < ledgerLine.indexOf("scenarioCareerEndRecord(careerEndFp"))
            assertTrue(check < ledgerLine.indexOf("append(\"[CAREER_END] result=\")"))
            assertTrue(ledgerLine.contains("careerEndAlreadyRecorded(recordedKey, resolvedName, scenarioToken, trainee.fans, game.careerLaunched, completed, nowMs)"))
        }

        @Test
        fun `the re-entered pass keeps the hand-off and the sequence`() {
            val check = ledgerLine.indexOf("if (careerEndAlreadyRecorded(")
            for (kept in listOf("StartModule.lastCareerEndStats =", "StartModule.lastCareerEndResult =", "StartModule.lastCareerEndSeq++")) {
                val at = ledgerLine.indexOf(kept)
                assertTrue(at in 0 until check, "$kept must still run on a re-entered pass")
            }
        }

        @Test
        fun `the already recorded line carries the re-read values`() {
            val skipped = ledgerLine.substringAfter("if (careerEndAlreadyRecorded(").substringBefore("\n        }\n")
            assertTrue(skipped.contains("return \"[CAREER_END] Already recorded for this career"))
            for (field in listOf("fans=\${trainee.fans}", "spd=\${st.speed}", "sta=\${st.stamina}", "pwr=\${st.power}", "grt=\${st.guts}", "wit=\${st.wit}", "skillPts=\$skillPts")) {
                assertTrue(skipped.contains(field), "missing $field")
            }
            assertFalse(skipped.contains("result="), "the skipped line must not read as a second outcome line")
        }

        @Test
        fun `only a completed career with a readable fan count is stored, after its record`() {
            val store = ledgerLine.indexOf("StartModule.setQueueStateValue(game.myContext, CAREER_END_KEY_SETTING,")
            assertTrue(store > ledgerLine.indexOf("OutcomeCorpus.append(game.myContext, record)"))
            assertTrue(ledgerLine.contains("if (completed && trainee.fans > 0) StartModule.setQueueStateValue("))
        }

        @Test
        fun `restarting on an already-credited career-end screen does not double-credit run i+1`() {
            // Career-end credit is persisted directly on CareerEndKey (marked when completedRuns
            // increments, cleared in haltCareerNotFinished / markFinishLost) rather than inferred
            // from the saved queue phase.
            val uncredited = CareerEndKey("King Halo", "Grandmasters", fans = 120_000, atMs = 10_000L)
            assertTrue(
                careerEndAlreadyRecorded(uncredited, "King Halo", "Grandmasters", fans = 120_000, careerLaunched = false, completed = true, nowMs = 70_000L),
            )
            val creditedRun1 = markCareerEndKeyCredited(uncredited, creditedRun = 1)!!
            assertEquals(creditedRun1, parseCareerEndKey(careerEndKeyValue(creditedRun1)))
            assertTrue(creditedRun1.credited)
            assertEquals(1, creditedRun1.creditedRun)

            // Resumed run 2 on career credited to run 1: duplicate fires regardless of saved phase
            // or cold-start Continue Career / Resume (covers PHASE_LAUNCHING, stale-phase resume,
            // loop-top kill, mid-resolver Stop, and UNSPENT_SKILL_POINTS).
            val creditedForRun2 = careerEndKeyAlreadyCredited(creditedRun1, currentRun = 2, resumedQueue = true)
            assertTrue(creditedForRun2, "career credited to run 1 must be flagged as already credited for run 2")
            assertTrue(
                com.steve1316.uma_android_automation.StartModule.isDuplicateCareerEndCredit(
                    resultCode = com.steve1316.uma_android_automation.bot.TaskResultCode.TASK_RESULT_COMPLETE,
                    careerEndSeqBeforeRun = 4L,
                    careerEndSeqAfterRun = 5L,
                    alreadyRecorded = true,
                    priorCareerAlreadyCredited = creditedForRun2,
                ),
                "re-entered COMPLETE career already recorded and credited to prior run must be flagged as duplicate credit",
            )

            // CAREER_NOT_FINISHED halt clears credit -> run 1 re-entry credits X once and launches nothing.
            val revoked = clearCareerEndKeyCredit(creditedRun1)!!
            assertEquals(revoked, parseCareerEndKey(careerEndKeyValue(revoked)))
            assertFalse(revoked.credited)
            assertNull(revoked.creditedRun)
            assertFalse(careerEndKeyAlreadyCredited(revoked, currentRun = 1, resumedQueue = true))
            assertFalse(
                com.steve1316.uma_android_automation.StartModule.isDuplicateCareerEndCredit(
                    resultCode = com.steve1316.uma_android_automation.bot.TaskResultCode.TASK_RESULT_COMPLETE,
                    careerEndSeqBeforeRun = 4L,
                    careerEndSeqAfterRun = 5L,
                    alreadyRecorded = true,
                    priorCareerAlreadyCredited = false,
                ),
                "CAREER_NOT_FINISHED resume must credit X to run i once instead of replaying an extra career",
            )

            // Kill before PHASE_LAUNCHING(1) save: resumed run 1 has creditedRun == currentRun (1 < 1 is false),
            // so run 1 credits X once instead of skipping it.
            assertFalse(careerEndKeyAlreadyCredited(creditedRun1, currentRun = 1, resumedQueue = true))

            // Fresh non-resumed queue started on an already-credited end screen within 24h:
            // duplicate fires so X is finalized uncredited instead of counting as run 1.
            assertTrue(careerEndKeyAlreadyCredited(creditedRun1, currentRun = 1, resumedQueue = false))
            // Fresh queue on an uncredited key (kill before completedRuns++) does NOT treat it as duplicate.
            assertFalse(careerEndKeyAlreadyCredited(uncredited, currentRun = 1, resumedQueue = false))

            assertFalse(
                com.steve1316.uma_android_automation.StartModule.isDuplicateCareerEndCredit(
                    resultCode = com.steve1316.uma_android_automation.bot.TaskResultCode.TASK_RESULT_COMPLETE,
                    careerEndSeqBeforeRun = 4L,
                    careerEndSeqAfterRun = 5L,
                    alreadyRecorded = false,
                    priorCareerAlreadyCredited = true,
                ),
                "freshly completed career must be credited normally",
            )
            assertFalse(
                com.steve1316.uma_android_automation.StartModule.isDuplicateCareerEndCredit(
                    resultCode = com.steve1316.uma_android_automation.bot.TaskResultCode.TASK_RESULT_COMPLETE,
                    careerEndSeqBeforeRun = 5L,
                    careerEndSeqAfterRun = 5L,
                    alreadyRecorded = true,
                    priorCareerAlreadyCredited = true,
                ),
                "stale alreadyRecorded from an earlier run (no seq bump) must not block a fresh run",
            )
            assertFalse(
                com.steve1316.uma_android_automation.StartModule.isDuplicateCareerEndCredit(
                    resultCode = com.steve1316.uma_android_automation.bot.TaskResultCode.TASK_RESULT_UNHANDLED_EXCEPTION,
                    careerEndSeqBeforeRun = 4L,
                    careerEndSeqAfterRun = 5L,
                    alreadyRecorded = true,
                    priorCareerAlreadyCredited = true,
                ),
                "non-COMPLETE result is not a duplicate COMPLETE credit",
            )

            // Player Stop in the duplicate window returns a non-started navigation error so resultForStoppedRun
            // reports MANUALLY_STOPPED while stopEndedRunLaunch restores PHASE_LAUNCHING(i - 1).
            val stopInDupWindow = com.steve1316.uma_android_automation.StartModule.duplicateCareerEndInterruptResult(stopRequested = true, skipRequested = false)
            assertTrue(stopInDupWindow is TaskResult.Error && !stopInDupWindow.careerStarted)
            assertEquals(
                TaskResultCode.TASK_RESULT_MANUALLY_STOPPED,
                com.steve1316.uma_android_automation.StartModule.resultForStoppedRun(stopInDupWindow!!, null).code,
            )
            assertTrue(com.steve1316.uma_android_automation.StartModule.stopEndedRunLaunch(stopInDupWindow, careerInFlight = false))
            val skipInDupWindow = com.steve1316.uma_android_automation.StartModule.duplicateCareerEndInterruptResult(stopRequested = false, skipRequested = true)
            assertEquals(TaskResultCode.TASK_RESULT_SKIPPED_BY_QUEUE, skipInDupWindow?.code)
            assertNull(com.steve1316.uma_android_automation.StartModule.duplicateCareerEndInterruptResult(stopRequested = false, skipRequested = false))

            // Wiring: Campaign sets StartModule.lastCareerEndAlreadyRecorded and lastCareerEndKey;
            // StartModule marks/clears persisted credit scoped to currentRunCareerEndKey, resolves duplicates BEFORE
            // decideRunRetry and recordRun, and keeps run i pending on every unfinished resolver exit.
            assertTrue(ledgerLine.contains("StartModule.lastCareerEndAlreadyRecorded = false"))
            assertTrue(ledgerLine.contains("StartModule.lastCareerEndAlreadyRecorded = true"))
            assertTrue(ledgerLine.contains("StartModule.lastCareerEndKey = null"))
            assertTrue(ledgerLine.contains("StartModule.lastCareerEndKey = recordedKey"))
            assertTrue(ledgerLine.contains("StartModule.lastCareerEndKey = writtenKey"))
            val startSrc = source("StartModule.kt")
            assertTrue(startSrc.contains("markPersistedCareerEndCredited(context, i, currentRunCareerEndKey)"))
            assertTrue(startSrc.contains("revokeCareerEndCreditAndSaveQueueState("))

            // Fresh career launch clears the prior career's dedup key at every launch boundary so a
            // newly launched career that later retries mid-career (careerLaunched = false) with the
            // same trainee, scenario, and fans within 24 h cannot collide with the previous run's key.
            val campaignSrc = source("bot/Campaign.kt")
            val gameSrc = source("bot/Game.kt")
            assertTrue(
                campaignSrc.substringAfter("if (game.careerLaunched) {").substringBefore("}")
                    .contains("StartModule.clearPersistedCareerEndKey(game.myContext)"),
                "Campaign.init must clear careerEndKey on a freshly launched career",
            )
            assertTrue(
                gameSrc.substringAfter("if (navResult.careerLaunched) {").substringBefore("}")
                    .contains("StartModule.clearPriorCareerInFlightState(myContext)"),
                "Game.start must clear all persisted prior-career state when startup nav launches a fresh career",
            )
            assertTrue(
                startSrc.contains("nextRunCareerLaunched = navResult.success && navResult.careerLaunched\n                                if (nextRunCareerLaunched || coldStartFailureLaunchedNewCareer(navResult)) clearPriorCareerInFlightState(context)"),
                "between-run launch must clear all persisted prior-career state when a new career starts",
            )
            val clearHelper = startSrc.substringAfter("internal fun clearPriorCareerInFlightState(context: Context) {").substringBefore("\n        }")
            assertTrue(
                clearHelper.contains("clearPersistedCareerEndKey(context)") &&
                    clearHelper.contains("CAREER_PROGRESS_SETTING") &&
                    clearHelper.contains("Racing.resetStallRestartBudget(context)") &&
                    clearHelper.contains("Racing.resetActiveRaceAttempt(context)") &&
                    clearHelper.contains("Racing.resetCareerRetryBudget(context)") &&
                    clearHelper.contains("Grandmasters.clearPendingSpecialRace(context)"),
                "clearPriorCareerInFlightState must clear every persisted per-career row",
            )
            val duplicateReturnBlock = ledgerLine.substringAfter("if (careerEndAlreadyRecorded(").substringBefore("return \"[CAREER_END] Already recorded")
            assertTrue(
                duplicateReturnBlock.contains("CAREER_PROGRESS_SETTING") &&
                    duplicateReturnBlock.contains("Racing.resetStallRestartBudget(game.myContext)") &&
                    duplicateReturnBlock.contains("Racing.resetActiveRaceAttempt(game.myContext)") &&
                    duplicateReturnBlock.contains("Racing.resetCareerRetryBudget(game.myContext)"),
                "duplicate career-end return must still clear per-career progress, stall budget, and active race attempt",
            )

            // Identity-scoped credit helpers never relabel or revoke a previous career's key
            // when the current run wrote no key (unreadable fans), wrote a different row, or
            // collided with a row already owned by another run.
            val prevSame = markCareerEndKeyCredited(CareerEndKey("King Halo", "Grandmasters", fans = 120_000, atMs = 10_000L), 1)!!
            val newerSame = CareerEndKey("King Halo", "Grandmasters", fans = 120_000, atMs = 90_000L)
            assertNull(markCareerEndKeyCreditedIfMatches(prevSame, expected = null, creditedRun = 2))
            assertNull(clearCareerEndKeyCreditIfMatches(prevSame, expected = null))
            assertNull(markCareerEndKeyCreditedIfMatches(prevSame, expected = newerSame, creditedRun = 2))
            assertNull(clearCareerEndKeyCreditIfMatches(prevSame, expected = newerSame))
            assertNull(
                markCareerEndKeyCreditedIfMatches(prevSame, expected = prevSame, creditedRun = 2),
                "already-credited row owned by run 1 must never be relabeled to run 2 even on key match",
            )
            assertNull(
                clearCareerEndKeyCreditIfMatches(prevSame, expected = prevSame, expectedCreditedRun = 2),
                "run 2 revocation must never clear a credit row owned by run 1",
            )
            val clearedByOwner = clearCareerEndKeyCreditIfMatches(prevSame, expected = prevSame, expectedCreditedRun = 1)
            assertNotNull(clearedByOwner)
            assertFalse(clearedByOwner!!.credited)
            assertNull(clearedByOwner.creditedRun)
            val matchedReentry = markCareerEndKeyCreditedIfMatches(revoked, expected = revoked, creditedRun = 1)
            assertNotNull(matchedReentry)
            assertTrue(matchedReentry!!.credited && matchedReentry.creditedRun == 1)
            val revokedAgain = clearCareerEndKeyCreditIfMatches(matchedReentry, expected = revoked, expectedCreditedRun = 1)
            assertNotNull(revokedAgain)
            assertFalse(revokedAgain!!.credited)
            assertNull(revokedAgain.creditedRun)

            // End-to-end collision scenario: run 1 finishes (creditedRun = 1); run 2 launches cleanly
            // (clearing persisted careerEndKey to null); run 2 retries mid-career (careerLaunched = false)
            // and finishes within 24 h with identical (trainee, scenario, fans). Must NOT be flagged duplicate.
            val clearedAfterLaunch = parseCareerEndKey("")
            assertFalse(
                careerEndAlreadyRecorded(clearedAfterLaunch, "King Halo", "Grandmasters", fans = 120_000, careerLaunched = false, completed = true, nowMs = 90_000L),
                "a newly launched career that retried mid-run must not collide with run 1's cleared careerEndKey",
            )
            assertTrue(startSrc.contains("careerEndKeyAlreadyCredited(savedCareerEndKey, i, resumedQueue)"))
            // Each of the five inputs reaches the queue's check: with any one of them off, the run keeps its own result.
            assertTrue(resolveCareerEndCreditOfStoppedRun().duplicateDetected)
            val notDuplicate =
                mapOf(
                    "result" to resolveCareerEndCreditOfStoppedRun(resultCode = TaskResultCode.TASK_RESULT_UNHANDLED_EXCEPTION),
                    "end before the run" to resolveCareerEndCreditOfStoppedRun(seqBeforeRun = 11L),
                    "end after the run" to resolveCareerEndCreditOfStoppedRun(seqAfterRun = 10L),
                    "recorded" to resolveCareerEndCreditOfStoppedRun(alreadyRecorded = false),
                    "credited" to resolveCareerEndCreditOfStoppedRun(priorCareerAlreadyCredited = false),
                )
            for ((input, resolution) in notDuplicate) assertFalse(resolution.duplicateDetected, input)
            val loopSrc = startSrc.substringAfter("for (i in startFromRun..totalRuns) {").substringBefore("ledger.completedRuns = completedRuns")
            val dupIdx = loopSrc.indexOf("val dupResolution =")
            val retryIdx = loopSrc.indexOf("decideRunRetry(")
            val recordIdx = loopSrc.indexOf("val runCareerEndSeq = recordRun(ledger, i, runStartedAt, careerEndSeqBeforeRun, effectiveResult.code, retried)")
            assertTrue(dupIdx in 0 until retryIdx && retryIdx < recordIdx, "duplicate guard must run before decideRunRetry and recordRun")

            val resolverBody = startSrc.substringAfter("private fun resolveDuplicateCareerEndCredit(").substringBefore("\n    private fun rotationTraineeFor(")
            assertTrue(resolverBody.contains("duplicateCareerEndInterruptResult(stopRequested, skipRequested, queueStopReason)"), "Stop/Skip in duplicate window must be handled inside resolver")
            assertTrue(resolverBody.contains("applyRotationForRun(rotation, runIndex, reuseLastLaunchSetup)"), "rotation slot must be reapplied before launching replacement career")
            assertTrue(resolverBody.contains("reapplyLiveRotationSlot(runIndex)"), "live rotation slot must be reapplied before replacement runSingleGame")
            assertTrue(resolverBody.contains("attachCareerEndSparks(ledger, owner, seqAfterInitialDuplicate)"), "sparks must attach to credited owner after duplicate finalize navigation")
            assertTrue(resolverBody.contains("val leftCareer = navigationLeftCareer(careerExpected = true, navResult)"), "failed duplicate finalize must report in-flight truth via navigationLeftCareer")
            assertTrue(resolverBody.contains("reasonScreen = \"CAREER_COMPLETE_DIALOG\""), "second-duplicate error must report reasonScreen")
            assertTrue(loopSrc.contains("dupExitKind == DuplicateExitKind.MISSING_SNAPSHOT"), "missing snapshot in resolver halts as NEXT_SNAPSHOT_MISSING")
            assertTrue(loopSrc.contains("dupExitKind == DuplicateExitKind.FINALIZE_FAILED"), "failed finalize in resolver keeps run i pending while reporting slot truth")

            // Advancing the baseline past the duplicate stash prevents careerEndForRun from attributing
            // the prior credited career's COMPLETED snapshot to run i if finalization or relaunch errors.
            val priorDuplicateStash =
                com.steve1316.uma_android_automation.CareerEndStash(
                    seq = 5L,
                    trainee = "King Halo",
                    scenario = "Grandmasters",
                    outcome = "COMPLETED",
                    turn = 78,
                )
            // Failed duplicate finalize leaves run i pending (careerStarted = false, careerInFlight = false for
            // counting) while reportCareerInFlight carries navigationLeftCareer(true, navResult) for the halt report.
            val (emptySlotBaseline, emptySlotInFlight) =
                com.steve1316.uma_android_automation.StartModule.duplicateCareerEndBaselineAndInFlight(
                    duplicateDetected = true,
                    seqBeforeRun = 4L,
                    seqAfterDuplicate = 5L,
                    initialCareerInFlight = true,
                    relaunchCareerInFlight = false,
                )
            assertNull(
                com.steve1316.uma_android_automation.careerEndForRun(emptySlotBaseline, priorDuplicateStash),
                "prior duplicate stash must not attach to run i when finalization fails",
            )
            assertFalse(emptySlotInFlight)
            assertTrue(
                com.steve1316.uma_android_automation.StartModule.navigationFailedBeforeCareer(
                    TaskResult.Error(TaskResultCode.TASK_RESULT_QUEUE_NAVIGATION_FAILED, "failed before relaunch", careerStarted = false),
                    emptySlotInFlight,
                ),
            )

            // When finalization succeeds and launches a fresh career, runCareerInFlight reflects the new career
            // while still excluding the prior duplicate stash (seq 5) from recordRun until a fresh seq (6) arrives.
            val (relaunchedBaseline, relaunchedInFlight) =
                com.steve1316.uma_android_automation.StartModule.duplicateCareerEndBaselineAndInFlight(
                    duplicateDetected = true,
                    seqBeforeRun = 4L,
                    seqAfterDuplicate = 5L,
                    initialCareerInFlight = false,
                    relaunchCareerInFlight = true,
                )
            assertTrue(relaunchedInFlight, "successful fresh launch after duplicate finalization sets runCareerInFlight = true")
            assertNull(com.steve1316.uma_android_automation.careerEndForRun(relaunchedBaseline, priorDuplicateStash))
            val freshStash = priorDuplicateStash.copy(seq = 6L, trainee = "Daiwa Scarlet")
            assertEquals(freshStash, com.steve1316.uma_android_automation.careerEndForRun(relaunchedBaseline, freshStash))
            assertFalse(
                com.steve1316.uma_android_automation.StartModule.stopEndedRunLaunch(
                    TaskResult.Error(TaskResultCode.TASK_RESULT_QUEUE_NAVIGATION_FAILED, "stopped", careerStarted = false),
                    relaunchedInFlight,
                ),
            )
        }

        @Test
        fun `the record and the line report skill points only when they were read`() {
            assertTrue(ledgerLine.contains("val skillPts = reportedSkillPoints(trainee.skillPoints, trainee.skillPointsReads)"))
            assertTrue(ledgerLine.contains("put(\"skillPts\", skillPts)"))
            assertTrue(ledgerLine.contains("append(\" skillPts=\").append(skillPts)"))
            assertFalse(ledgerLine.contains("trainee.skillPoints)"), "no path may print the raw starting value")
        }

        @Test
        fun `resumed career persists finale counters, marks resumed rows, and never emits fake zeros`() {
            val initBlock = campaign.substringAfter("init {").substringBefore("\n    }\n")
            assertTrue(initBlock.contains("if (game.careerLaunched)"), "init must clear progress snapshot only on freshly launched careers")
            assertTrue(initBlock.contains("CAREER_PROGRESS_SETTING"))
            val noteMethod = campaign.substringAfter("fun noteFinaleRaceResult(won: Boolean) {").substringBefore("\n    }\n")
            assertTrue(noteMethod.contains("ensurePriorCareerProgressLoaded("))
            assertTrue(noteMethod.contains("CAREER_PROGRESS_SETTING"))
            assertTrue(ledgerLine.contains("ensurePriorCareerProgressLoaded(resolvedName, scenarioToken, nowMs)"))
            assertTrue(ledgerLine.contains("val careerResumed = !game.careerLaunched"))
            assertTrue(ledgerLine.contains("reportedFinaleCounts(totalFinaleRaces, totalFinaleWins, careerResumed, careerProgressRestored)"))
            assertTrue(ledgerLine.contains("if (careerResumed) put(\"resumed\", true)"))
            assertTrue(ledgerLine.contains("put(\"finaleRaces\", reportedFinaleRaces ?: JSONObject.NULL)"))
            assertTrue(ledgerLine.contains("put(\"finaleWins\", reportedFinaleWins ?: JSONObject.NULL)"))
            assertTrue(ledgerLine.contains("if (careerResumed) append(\" resumed=true\")"))
            assertTrue(ledgerLine.contains("append(\" finaleRaces=\").append(reportedFinaleRaces?.toString() ?: \"unknown\")"))
            assertTrue(ledgerLine.contains("append(\" finaleWins=\").append(reportedFinaleWins?.toString() ?: \"unknown\")"))
            val completedCleanup = ledgerLine.substringAfterLast("if (completed) {").substringBefore("\n        }\n")
            assertTrue(completedCleanup.contains("StartModule.setQueueStateValue(game.myContext, CAREER_PROGRESS_SETTING, \"\")"))
            assertTrue(completedCleanup.contains("Racing.resetStallRestartBudget(game.myContext)"))

            // When Game.start launches a career itself (single run from Home or fresh queue launch),
            // Campaign.init ran earlier with careerLaunched == false. Game.start must clear the stale
            // finale progress snapshot and stall-restart budget right where careerLaunched = true is set.
            val gameSrc = source("bot/Game.kt")
            val launchBranch = gameSrc.substringAfter("if (navResult.careerLaunched) {").substringBefore("\n                }\n")
            assertTrue(launchBranch.contains("careerLaunched = true"))
            assertTrue(launchBranch.contains("StartModule.clearPriorCareerInFlightState(myContext)"))

            // Simulated restart after an incomplete same-trainee career followed by a Game.start launch:
            // clearing CAREER_PROGRESS_SETTING on launch prevents stale counts from restoring after a restart.
            val staleSnapshot =
                careerProgressSnapshotValue(
                    CareerProgressSnapshot(trainee = "Grass_Wonder", scenario = "Unity_Cup", finaleRaces = 2, finaleWins = 1, atMs = 1_000_000L),
                )
            assertNotNull(parseCareerProgressSnapshot(staleSnapshot))
            val clearedOnLaunch = ""
            assertNull(
                restoreCareerProgress(
                    parseCareerProgressSnapshot(clearedOnLaunch),
                    trainee = "Grass_Wonder",
                    scenario = "Unity_Cup",
                    careerLaunched = false,
                    nowMs = 1_060_000L,
                ),
                "stale snapshot cleared at Game.start launch must never restore after a subsequent restart",
            )

            // ensurePriorCareerProgressLoaded must read queueStateValue before latching priorFinaleSnapshotLoaded = true.
            val loadFn = campaign.substringAfter("private fun ensurePriorCareerProgressLoaded(").substringBefore("fun noteFinaleRaceResult(")
            val readIdx = loadFn.indexOf("StartModule.queueStateValue(game.myContext, CAREER_PROGRESS_SETTING)")
            val latchIdx = loadFn.indexOf("priorFinaleSnapshotLoaded = true")
            assertTrue(readIdx in 0 until latchIdx, "priorFinaleSnapshotLoaded must latch only after a successful read")
        }

        private fun source(relative: String): String = File(kotlinRoot(), relative).readText().replace("\r\n", "\n")

        private fun kotlinRoot(): File {
            var dir: File? = File(System.getProperty("user.dir") ?: ".")
            repeat(5) {
                val a = File(dir, "src/main/java/com/steve1316/uma_android_automation")
                if (a.isDirectory) return a
                val b = File(dir, "android/app/src/main/java/com/steve1316/uma_android_automation")
                if (b.isDirectory) return b
                dir = dir?.parentFile
            }
            error("Kotlin source root not found")
        }
    }
}
