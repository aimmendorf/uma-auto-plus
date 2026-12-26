package com.steve1316.uma_android_automation.bot

import com.steve1316.uma_android_automation.RunRecord
import com.steve1316.uma_android_automation.types.GameDate
import com.steve1316.uma_android_automation.types.RaceGrade
import com.steve1316.uma_android_automation.utils.StatusBoard
import org.json.JSONObject
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import java.io.File

/** Goal race identity, retry text and the failed-goal outcome, from a Bourbon URA career whose goal race was looked up at the previous turn's date. */
@DisplayName("Goal race identity and outcome")
class GoalRaceIdentityTest {
    private fun repoFile(relative: String): File {
        var dir: File? = File(System.getProperty("user.dir") ?: ".").absoluteFile
        repeat(8) {
            val candidate = File(dir, relative)
            if (candidate.isFile) return candidate
            dir = dir?.parentFile
        }
        throw AssertionError("$relative not found from the test working directory")
    }

    private fun source(relative: String): String = repoFile(relative).readText().replace("\r\n", "\n")

    private fun body(
        text: String,
        start: String,
        end: String,
    ): String {
        val from = text.indexOf(start)
        assertTrue(from >= 0, "missing: $start")
        val to = text.indexOf(end, from + start.length)
        assertTrue(to > from, "missing: $end")
        return text.substring(from, to)
    }

    private val botDir = "android/app/src/main/java/com/steve1316/uma_android_automation/bot"

    @Nested
    @DisplayName("the goal race is looked up on its own turn")
    inner class Identity {
        private fun racesOnTurn(turn: Int): List<JSONObject> {
            val races = JSONObject(repoFile("src/data/compiled/races.json").readText()).getJSONArray("races")
            return (0 until races.length()).map { races.getJSONObject(it) }.filter { it.getInt("turnNumber") == turn }
        }

        private fun isReadCourse(race: JSONObject): Boolean =
            race.getString("raceTrack") == "Kyoto" &&
                race.getString("terrain") == "Turf" &&
                race.getInt("distanceMeters") == 3200 &&
                race.getString("direction") == "Right" &&
                race.getString("course") == "Outer"

        @Test
        fun `the course the race list showed is turn 56's Tenno Sho (Spring), a G1, and no turn 55 race`() {
            val turn56 = racesOnTurn(56).filter(::isReadCourse)
            assertEquals(listOf("Tenno Sho (Spring)"), turn56.map { it.getString("name") })
            assertEquals("G1", turn56.single().getString("grade"))
            assertTrue(racesOnTurn(55).none(::isReadCourse))
            assertTrue(racesOnTurn(55).any { it.getString("name") == "Lord Derby Challenge Trophy" && it.getString("grade") == "G3" })
        }

        @Test
        fun `Biwa's turn 44 course is Kikuka Sho, a G1, not turn 43's Kyoto Daishoten G2`() {
            val course = { race: JSONObject ->
                race.getString("raceTrack") == "Kyoto" && race.getString("terrain") == "Turf" && race.getInt("distanceMeters") == 3000 &&
                    race.getString("direction") == "Right" && race.getString("course") == "Outer"
            }
            val turn44 = racesOnTurn(44).filter(course)
            assertEquals(listOf("Kikuka Sho"), turn44.map { it.getString("name") })
            assertEquals("G1", turn44.single().getString("grade"))
            assertTrue(racesOnTurn(43).none(course))
            assertTrue(racesOnTurn(43).any { it.getString("name") == "Kyoto Daishoten" && it.getString("grade") == "G2" })
            assertTrue(Racing.alarmClockPurchaseAllowed("G1Only", RaceGrade.G1, lostGoalRace = false))
            assertFalse(Racing.alarmClockPurchaseAllowed("G1Only", RaceGrade.G2, lostGoalRace = false))
        }

        @Test
        fun `the mandatory race reads the date from the race list before the lookup and the finale check`() {
            val mandatory = body(source("$botDir/Racing.kt"), "private fun handleMandatoryRace(): Boolean {", "private fun selectMaidenRace(")
            val listOpened = mandatory.indexOf("tapRaceDayButton()")
            val dateRead = mandatory.indexOf("campaign.updateDate(isOnMainScreen = false)")
            val finaleCheck = mandatory.indexOf("if (campaign.date.bIsFinaleSeason")
            val lookup = mandatory.indexOf("lookupRaceInDatabase(campaign.date.day, raceName)")
            assertTrue(listOpened in 0 until dateRead, "the date is read after the race list opens")
            assertTrue(dateRead < finaleCheck && dateRead < lookup, "the date is read before the finale check and the lookup")
        }

        @Test
        fun `finale days keep the Main screen date, and a failed race list read says which turn is used`() {
            // A finale day reaches the Main screen first; the race list does not name the round, and a read there defaults to turn 73.
            assertTrue(GameDate(74).apply { updateDay(74) }.bIsFinaleSeason)
            assertFalse(GameDate(56).apply { updateDay(56) }.bIsFinaleSeason)
            val mandatory = body(source("$botDir/Racing.kt"), "private fun handleMandatoryRace(): Boolean {", "private fun selectMaidenRace(")
            val skip = mandatory.indexOf("isFinaleSeason = campaign.date.bIsFinaleSeason,")
            assertTrue(skip >= 0, "the race list read runs only outside the finale season")
            assertEquals(1, Regex("campaign\\.date\\.update\\(|campaign\\.updateDate\\(").findAll(mandatory).count(), "no other date read in the mandatory race")
            assertTrue(mandatory.contains("MessageLog.w(TAG, \"[RACE] The race list date was not read. Using turn \$lastMainScreenTurn from the last Main screen.\")"))
            assertTrue(source("$botDir/Campaign.kt").contains("MessageLog.v(TAG, \"[DATE] New date: \$date\")"), "a changed date logs the line the dashboard reads")
        }

        @Test
        fun `the Alarm Clock rule decides on the goal race's grade`() {
            assertTrue(Racing.alarmClockPurchaseAllowed("G1Only", RaceGrade.G1, lostGoalRace = false))
            assertFalse(Racing.alarmClockPurchaseAllowed("G1Only", RaceGrade.G3, lostGoalRace = false))
            assertFalse(Racing.alarmClockPurchaseAllowed("Never", RaceGrade.G1, lostGoalRace = false))
            assertTrue(Racing.alarmClockPurchaseAllowed("G1AndFinale", RaceGrade.FINALE, lostGoalRace = false))
            assertFalse(Racing.alarmClockPurchaseAllowed("G1AndFinale", RaceGrade.G2, lostGoalRace = false))
            assertTrue(Racing.alarmClockPurchaseAllowed("Always", null, lostGoalRace = false))
            assertFalse(Racing.alarmClockPurchaseAllowed("G1Only", null, lostGoalRace = false))
            assertFalse(Racing.alarmClockPurchaseAllowed("unknown", RaceGrade.G1, lostGoalRace = false))
            for (policy in listOf("Always", "GoalRaces", "G1Only", "G1AndFinale", "Never")) {
                assertFalse(
                    Racing.alarmClockPurchaseAllowed(policy, RaceGrade.G1, lostGoalRace = true, disableRaceRetries = true),
                    "disableRaceRetries must refuse Carat Alarm Clock purchase under policy $policy",
                )
            }
            val dialogHandler = source("$botDir/DialogHandler.kt")
            assertTrue(dialogHandler.contains("val disableRaceRetries = SettingsHelper.getBooleanSetting(\"racing\", \"disableRaceRetries\", false)"))
            assertTrue(dialogHandler.contains("val shouldSpend = Racing.alarmClockPurchaseAllowed(policy, grade, lostGoalRace, disableRaceRetries)"))
        }
    }

    @Nested
    @DisplayName("retry text")
    inner class RetryText {
        @Test
        fun `a retry names what it spends and what is left`() {
            assertEquals(
                "[RACE] Retrying the failed race with an Alarm Clock (if none is held, alarmClockPolicy=Never buys none): retry 1 of 1 for this race, 1 left in this career's retry budget.",
                Racing.raceRetryText(freeRetryShown = false, retryNumber = 1, raceLimit = 1, budgetLeft = 1, policy = "Never", grade = RaceGrade.G1, lostGoalRace = false),
            )
            assertEquals(
                "[RACE] Retrying the failed race with an Alarm Clock (if none is held, alarmClockPolicy=G1Only buys one): retry 1 of 1 for this race, 1 left in this career's retry budget.",
                Racing.raceRetryText(freeRetryShown = false, retryNumber = 1, raceLimit = 1, budgetLeft = 1, policy = "G1Only", grade = RaceGrade.G1, lostGoalRace = false),
            )
            assertEquals(
                "[RACE] Retrying the failed race with the daily free retry: retry 1 of 1 for this race, 2 left in this career's retry budget.",
                Racing.raceRetryText(freeRetryShown = true, retryNumber = 1, raceLimit = 1, budgetLeft = 2, policy = "Never", grade = RaceGrade.G1, lostGoalRace = false),
            )
        }

        @Test
        fun `a closed Try Again dialog names the rule that stopped the retry`() {
            val perRace = Racing.raceRetryDeclinedText(alarmClockDeclined = false, retriesThisRace = 1, raceLimit = 1, budgetLeft = 1, policy = "Never")
            assertEquals("[RACE] Not retrying the failed race: this race already used its 1 retry. Closing the Try Again dialog.", perRace)
            assertEquals(
                "[RACE] Not retrying the failed race: no Alarm Clock is held and alarmClockPolicy=Never buys none for this race. Closing the Try Again dialog.",
                Racing.raceRetryDeclinedText(alarmClockDeclined = true, retriesThisRace = 0, raceLimit = 1, budgetLeft = 3, policy = "Never"),
            )
            assertTrue(Racing.raceRetryDeclinedText(false, 0, 1, 0, "Never").contains("this career's retry budget is used up"))
            assertTrue(Racing.raceRetryDeclinedText(false, 0, 2, 4, "Never").contains("the scenario's retry rules do not cover this race"))
            assertTrue(Racing.raceRetryDeclinedText(false, 2, 2, 4, "Never").contains("already used its 2 retries"))
        }

        @Test
        fun `the dialog path logs through the helpers`() {
            val campaign = source("$botDir/Campaign.kt")
            assertTrue(campaign.contains("MessageLog.i(TAG, Racing.raceRetryText(freeRetryShown, racing.retriesThisRace + 1, raceLimit, racing.raceRetries - 1, policy, racing.lastRaceGrade, lostGoalRace))"))
            assertTrue(campaign.contains("?: Racing.raceRetryDeclinedText(racing.bAlarmClockPolicySkippedThisRace, racing.retriesThisRace, raceLimit, racing.raceRetries, policy),"))
            assertFalse(campaign.contains("Retries remaining: \${racing.raceRetries}"))
            assertFalse(campaign.contains("No retries remaining but Try Again dialog detected"))
        }
    }

    @Nested
    @DisplayName("a failed goal is recorded as such")
    inner class FailedGoal {
        @Test
        fun `a closed Try Again dialog on a goal race fails the goal, outside the finale`() {
            assertTrue(Racing.declinedRetryFailsGoal(runningGoalRace = true, finaleSeason = false))
            assertFalse(Racing.declinedRetryFailsGoal(runningGoalRace = false, finaleSeason = false))
            assertFalse(Racing.declinedRetryFailsGoal(runningGoalRace = true, finaleSeason = true))
        }

        @Test
        fun `a goal met below 1st does not force-end when the bot closes the Try Again dialog it opened itself`() {
            val standard = body(source("$botDir/Campaign.kt"), "private fun handleStandardTryAgainDialog(", "open fun onAfterTurnStartUpdates()")
            val own = standard.indexOf("val runningGoalRace = racing.bRunningGoalRace && !ownDialog")
            assertTrue(own >= 0 && standard.contains("val ownDialog = racing.openedTryAgainItself"))
            assertEquals(1, Regex("racing\\.bRunningGoalRace").findAll(standard).count(), "every branch uses the flag without the bot's own dialog")
            assertFalse(Racing.declinedRetryFailsGoal(runningGoalRace = false, finaleSeason = false))
        }

        @Test
        fun `the fixture career ledgers FORCE_END, not COMPLETED, and keeps its result`() {
            val forceEnded = Racing.declinedRetryFailsGoal(runningGoalRace = true, finaleSeason = false)
            val outcome = classifyCareerOutcome(TaskResultCode.TASK_RESULT_COMPLETE, forceEnded)
            assertEquals("FORCE_END", outcome)
            assertEquals("FORCE_END", classifyCareerQuality(outcome, finaleRaces = 0, finaleWins = 0))
            val result = com.steve1316.uma_android_automation.careerResultAtEnd(outcome, "B", 6921, 97599, 0, 0, listOf(906, 446, 564, 360, 338))
            assertEquals(listOf(906, 446, 564, 360, 338), result?.finalStats)
        }

        @Test
        fun `the goal race window marks the force-end and closes after the results`() {
            val mandatory = body(source("$botDir/Racing.kt"), "private fun handleMandatoryRace(): Boolean {", "private fun selectMaidenRace(")
            val set = mandatory.indexOf("bRunningGoalRace = true")
            val race = mandatory.indexOf("val completed = runRaceWithRetries()")
            val finalize = mandatory.indexOf("if (completed) finalizeRaceResults() else false")
            val cleared = mandatory.indexOf("} finally {\n                bRunningGoalRace = false")
            assertTrue(set in 0 until race && race < finalize && finalize < cleared, "the flag spans the race and its results")
            val tryAgain = body(source("$botDir/Campaign.kt"), "private fun handleTryAgainDialog(", "open fun onAfterTurnStartUpdates()")
            assertTrue(tryAgain.contains("if (Racing.declinedRetryFailsGoal(runningGoalRace, date.bIsFinaleSeason || racing.bRunningFinaleRace)) markCareerForceEnded(\"MANDATORY_RACE_LOST\")"))
        }

        @Test
        fun `resumed active race attempt preserves per-race retries and identity while uncovered Try Again fails closed`() {
            val t0 = 5_000_000L

            // 1. Uncovered Try Again (fresh Racing on a handed-off Try Again with no active race context
            //    and not inside a mandatory goal race) must fail closed with Cancel and zero spend.
            assertTrue(Racing.shouldFailClosedOnUncoveredTryAgain(hasActiveRaceContext = false, runningGoalRace = false))
            assertFalse(Racing.shouldFailClosedOnUncoveredTryAgain(hasActiveRaceContext = true, runningGoalRace = false))
            assertFalse(Racing.shouldFailClosedOnUncoveredTryAgain(hasActiveRaceContext = false, runningGoalRace = true))

            // 2. Persisted ordinary race with 1 retry already used round-trips cleanly and blocks a 2nd retry
            //    across restart (both on Try Again and on paddock resume via preserveRetriesOnNextStandaloneRun).
            val ordinaryRec =
                Racing.Companion.ActiveRaceAttemptRecord(
                    scenario = "URA Finale",
                    trainee = Racing.raceAttemptTraineeToken(appliedPresetTrainee = "[Starlight Beat] Oguri Cap"),
                    turn = 36,
                    retriesThisRace = 1,
                    alarmClockSkipped = false,
                    runningGoalRace = false,
                    finaleSeason = false,
                    raceGrade = RaceGrade.G2,
                    atMs = t0,
                )
            val encodedOrdinary = Racing.encodeActiveRaceAttemptRecord(ordinaryRec)
            val restoredOrdinary =
                Racing.matchingActiveRaceAttemptRecord(
                    inMemory = null,
                    persistedRaw = encodedOrdinary,
                    scenario = "URA Finale",
                    currentTrainee = "Oguri Cap",
                    nowMs = t0 + 60_000L,
                )
            assertEquals(1, restoredOrdinary?.retriesThisRace)
            assertEquals(RaceGrade.G2, restoredOrdinary?.raceGrade)
            assertFalse(restoredOrdinary?.runningGoalRace ?: true)
            assertFalse(
                Racing.retryAllowed(
                    lostGoalRace = restoredOrdinary!!.runningGoalRace,
                    retriesThisRace = restoredOrdinary.retriesThisRace,
                    budgetLeft = 3,
                    maxRetriesPerRace = 1,
                ),
                "restored ordinary race that already used its 1 retry must not allow another retry or spend",
            )

            // 3. Persisted alarmClockSkipped survives restart and merges conservatively with in-memory state.
            val skippedRec = ordinaryRec.copy(retriesThisRace = 0, alarmClockSkipped = true)
            val merged =
                Racing.matchingActiveRaceAttemptRecord(
                    inMemory = ordinaryRec,
                    persistedRaw = Racing.encodeActiveRaceAttemptRecord(skippedRec),
                    scenario = "URA Finale",
                    currentTrainee = "Oguri Cap",
                    nowMs = t0 + 120_000L,
                )
            assertEquals(1, merged?.retriesThisRace)
            assertTrue(merged?.alarmClockSkipped == true)

            // 4. Persisted lost goal race preserves goal identity, G1 grade, and retryingLostGoalRace
            //    so GoalRaces purchase checks still succeed on a resumed Purchase Alarm Clock dialog.
            val goalRec =
                Racing.Companion.ActiveRaceAttemptRecord(
                    scenario = "Grand Concert",
                    trainee = "rice shower",
                    turn = 55,
                    retriesThisRace = 0,
                    alarmClockSkipped = false,
                    runningGoalRace = true,
                    finaleSeason = false,
                    raceGrade = RaceGrade.G1,
                    atMs = t0,
                    retryingLostGoalRace = true,
                )
            val restoredGoal =
                Racing.matchingActiveRaceAttemptRecord(
                    inMemory = null,
                    persistedRaw = Racing.encodeActiveRaceAttemptRecord(goalRec),
                    scenario = "Grand Concert",
                    currentTrainee = "[Vampire Makeover!] Rice Shower",
                    nowMs = t0 + 30_000L,
                )
            assertTrue(restoredGoal?.runningGoalRace == true)
            assertTrue(restoredGoal?.retryingLostGoalRace == true)
            assertEquals(RaceGrade.G1, restoredGoal?.raceGrade)
            val resumedGoalState = Racing.RaceAttemptState()
            Racing.applyRestoredActiveRaceAttemptToState(resumedGoalState, restoredGoal!!)
            assertTrue(resumedGoalState.bRetryingLostGoalRace, "restored lost-goal retry must populate bRetryingLostGoalRace")
            assertEquals(RaceGrade.G1, Racing.activeRaceGradeForAlarmClock(resumedGoalState))
            assertTrue(
                Racing.alarmClockPurchaseAllowed(
                    "GoalRaces",
                    Racing.activeRaceGradeForAlarmClock(resumedGoalState),
                    lostGoalRace = resumedGoalState.bRetryingLostGoalRace,
                ),
            )

            // Truncated/partial JSON records must fail closed to null instead of defaulting missing flags.
            assertNull(
                Racing.parseActiveRaceAttemptRecord("""{"scenario":"URA Finale","atMs":$t0}""", nowMs = t0 + 5_000L),
                "partial JSON missing retry/goal fields must be rejected",
            )
            assertNull(
                Racing.parseActiveRaceAttemptRecord(
                    """{"scenario":"URA Finale","atMs":$t0,"retriesThisRace":-1,"alarmClockSkipped":false,"runningGoalRace":false,"finaleSeason":false}""",
                    nowMs = t0 + 5_000L,
                ),
                "negative retriesThisRace must be rejected",
            )
            // Differing non-null turns between memory and disk must pick the fresher record instead of mixing fields.
            val newerTurnRec = ordinaryRec.copy(turn = 40, retriesThisRace = 0, runningGoalRace = false, raceGrade = RaceGrade.G3, atMs = t0 + 120_000L)
            val olderTurnGoalDisk = ordinaryRec.copy(turn = 36, retriesThisRace = 1, runningGoalRace = true, raceGrade = RaceGrade.G1, atMs = t0)
            val pickedTurn =
                Racing.matchingActiveRaceAttemptRecord(
                    inMemory = newerTurnRec,
                    persistedRaw = Racing.encodeActiveRaceAttemptRecord(olderTurnGoalDisk),
                    scenario = "URA Finale",
                    currentTrainee = "Oguri Cap",
                    nowMs = t0 + 150_000L,
                )
            assertEquals(40, pickedTurn?.turn)
            assertFalse(pickedTurn?.runningGoalRace ?: true, "older turn's goal flag must not bleed into a newer turn's record")
            assertEquals(RaceGrade.G3, pickedTurn?.raceGrade)

            // 5. Scenario mismatch, trainee mismatch, and >24h staleness (both disk and in-memory) all reject to null.
            assertNull(
                Racing.matchingActiveRaceAttemptRecord(
                    inMemory = null,
                    persistedRaw = encodedOrdinary,
                    scenario = "Trackblazer",
                    currentTrainee = "Oguri Cap",
                    nowMs = t0 + 10_000L,
                ),
            )
            assertNull(
                Racing.matchingActiveRaceAttemptRecord(
                    inMemory = null,
                    persistedRaw = encodedOrdinary,
                    scenario = "URA Finale",
                    currentTrainee = "Vodka",
                    nowMs = t0 + 10_000L,
                ),
            )
            assertNull(
                Racing.matchingActiveRaceAttemptRecord(
                    inMemory = ordinaryRec,
                    persistedRaw = encodedOrdinary,
                    scenario = "URA Finale",
                    currentTrainee = "Oguri Cap",
                    nowMs = t0 + Racing.ACTIVE_RACE_ATTEMPT_MAX_AGE_MS + 1L,
                ),
            )

            // 6. Wiring pins across Campaign, Racing, StartModule, and Game:
            //    - handleTryAgainDialog routes through dispatchTryAgainDialog BEFORE any scenario hook or standard handler.
            //    - shouldRetryRace persists BEFORE tapping Try Again, declines on failed write, and rolls back on missed tap.
            //    - Game.start restores active race attempts before task.start() on resumed careers and resets on fresh launches.
            //    - Main screen, career completion, and finalizeRaceResults clear the active race record.
            val campaignSrc = source("$botDir/Campaign.kt")
            val tryAgainBody = body(campaignSrc, "private fun handleTryAgainDialog(", "private fun handleStandardTryAgainDialog(")
            val dispatchCallIdx = tryAgainBody.indexOf("dispatchTryAgainDialog(")
            val uncoveredArgIdx = tryAgainBody.indexOf("hasActiveRaceContext = racing.hasActiveRaceContext,")
            val goalArgIdx = tryAgainBody.indexOf("runningGoalRace = racing.bRunningGoalRace,")
            val onUncoveredIdx = tryAgainBody.indexOf("onUncovered = {")
            val onCoveredIdx = tryAgainBody.indexOf("onCovered = {")
            val hookIdx = tryAgainBody.indexOf("dispatchTryAgainWithScenarioHook(handleScenarioTryAgain(dialog, args))")
            assertTrue(
                dispatchCallIdx in 0 until uncoveredArgIdx &&
                    uncoveredArgIdx < goalArgIdx &&
                    goalArgIdx < onUncoveredIdx &&
                    onUncoveredIdx < onCoveredIdx &&
                    onCoveredIdx < hookIdx,
                "handleTryAgainDialog must route through dispatchTryAgainDialog with live racing flags before the scenario hook",
            )
            assertTrue(tryAgainBody.substring(onUncoveredIdx, onCoveredIdx).contains("dialog.close(game.imageUtils)"))
            assertFalse(
                tryAgainBody.substring(0, onCoveredIdx).contains("handleScenarioTryAgain("),
                "scenario Try Again hook must not run outside dispatchTryAgainDialog's onCovered block",
            )
            assertFalse(
                tryAgainBody.substring(0, onCoveredIdx).contains("handleStandardTryAgainDialog("),
                "standard Try Again handler must not run outside dispatchTryAgainDialog's onCovered block",
            )

            // Behavioral dispatch test: uncovered dialogs take onUncovered (never onCovered); covered dialogs take onCovered.
            var dispatchBranch = ""
            dispatchTryAgainDialog(
                hasActiveRaceContext = false,
                runningGoalRace = false,
                onUncovered = { dispatchBranch = "uncovered" },
                onCovered = { dispatchBranch = "covered" },
            )
            assertEquals("uncovered", dispatchBranch, "uncovered Try Again must fail closed before scenario hook or standard retries")
            dispatchTryAgainDialog(
                hasActiveRaceContext = true,
                runningGoalRace = false,
                onUncovered = { dispatchBranch = "uncovered" },
                onCovered = { dispatchBranch = "covered" },
            )
            assertEquals("covered", dispatchBranch)
            dispatchTryAgainDialog(
                hasActiveRaceContext = false,
                runningGoalRace = true,
                onUncovered = { dispatchBranch = "uncovered" },
                onCovered = { dispatchBranch = "covered" },
            )
            assertEquals("covered", dispatchBranch)

            // Uncovered Try Again respects disableRaceRetries + !enableCompleteCareerOnFailure by stopping
            // with the dialog left open; every other uncovered combination keeps the fail-closed Cancel.
            assertEquals(
                UncoveredTryAgainAction.STOP_KEEPING_DIALOG_OPEN,
                decideUncoveredTryAgainAction(disableRaceRetries = true, enableCompleteCareerOnFailure = false),
                "disableRaceRetries on with enableCompleteCareerOnFailure off must stop with dialog left open",
            )
            assertEquals(
                UncoveredTryAgainAction.CANCEL_DIALOG,
                decideUncoveredTryAgainAction(disableRaceRetries = true, enableCompleteCareerOnFailure = true),
            )
            assertEquals(
                UncoveredTryAgainAction.CANCEL_DIALOG,
                decideUncoveredTryAgainAction(disableRaceRetries = false, enableCompleteCareerOnFailure = false),
            )
            assertEquals(
                UncoveredTryAgainAction.CANCEL_DIALOG,
                decideUncoveredTryAgainAction(disableRaceRetries = false, enableCompleteCareerOnFailure = true),
            )
            val uncoveredBlock = tryAgainBody.substring(onUncoveredIdx, onCoveredIdx)
            assertTrue(uncoveredBlock.contains("decideUncoveredTryAgainAction(racing.disableRaceRetries, racing.enableCompleteCareerOnFailure)"))
            assertTrue(uncoveredBlock.contains("throw CampaignBreakpointException(reason)"))
            assertFalse(uncoveredBlock.contains("markCareerForceEnded("), "uncovered Try Again must never mark a career force-ended")

            // Covered Try Again with disableRaceRetries on:
            // (a) uses free retry when enabled and shown;
            // (b) cancels an ordinary non-goal race cleanly without force-ending or stopping;
            // (c) completes career on a lost goal race when enableCompleteCareerOnFailure is on;
            // (d) stops via CampaignBreakpointException (never IllegalStateException, which Task.start catches and retries 5x).
            assertEquals(
                DisabledRetriesTryAgainAction.USE_FREE_RETRY,
                decideDisabledRetriesTryAgainAction(
                    enableFreeRaceRetry = true,
                    freeRetryShown = true,
                    runningGoalRace = false,
                    enableCompleteCareerOnFailure = false,
                    alarmClockPolicySkipped = false,
                    raceRetriesRemaining = 3,
                ),
            )
            assertEquals(
                DisabledRetriesTryAgainAction.CANCEL_ORDINARY_RACE,
                decideDisabledRetriesTryAgainAction(
                    enableFreeRaceRetry = true,
                    freeRetryShown = true,
                    runningGoalRace = false,
                    enableCompleteCareerOnFailure = false,
                    alarmClockPolicySkipped = true,
                    raceRetriesRemaining = 3,
                ),
            )
            assertEquals(
                DisabledRetriesTryAgainAction.CANCEL_ORDINARY_RACE,
                decideDisabledRetriesTryAgainAction(
                    enableFreeRaceRetry = true,
                    freeRetryShown = true,
                    runningGoalRace = false,
                    enableCompleteCareerOnFailure = false,
                    alarmClockPolicySkipped = false,
                    raceRetriesRemaining = 0,
                ),
            )
            assertEquals(
                DisabledRetriesTryAgainAction.CANCEL_ORDINARY_RACE,
                decideDisabledRetriesTryAgainAction(enableFreeRaceRetry = false, freeRetryShown = false, runningGoalRace = false, enableCompleteCareerOnFailure = false),
            )
            assertEquals(
                DisabledRetriesTryAgainAction.COMPLETE_CAREER_ON_FAILURE,
                decideDisabledRetriesTryAgainAction(enableFreeRaceRetry = false, freeRetryShown = false, runningGoalRace = true, enableCompleteCareerOnFailure = true),
            )
            assertEquals(
                DisabledRetriesTryAgainAction.STOP_AT_DIALOG,
                decideDisabledRetriesTryAgainAction(enableFreeRaceRetry = false, freeRetryShown = false, runningGoalRace = true, enableCompleteCareerOnFailure = false),
            )
            val standardTryAgainBody = body(campaignSrc, "private fun handleStandardTryAgainDialog(", "open fun onAfterTurnStartUpdates()")
            val disabledBlock = standardTryAgainBody.substringAfter("if (racing.disableRaceRetries) {").substringBefore("// The game offers Try Again")
            assertFalse(disabledBlock.contains("throw IllegalStateException"), "mandatory stop must throw CampaignBreakpointException, not IllegalStateException")
            assertTrue(disabledBlock.contains("throw CampaignBreakpointException(reason)"))
            assertTrue(disabledBlock.contains("executeDisabledFreeRetry("), "free retry arm must verify dialog closure before counting a retry")
            assertTrue(disabledBlock.contains("alarmClockPolicySkipped = racing.bAlarmClockPolicySkippedThisRace"))
            assertTrue(disabledBlock.contains("raceRetriesRemaining = if (ordinaryRefusal != null) 0 else racing.raceRetries"))
            val stopArm = disabledBlock.substringAfter("DisabledRetriesTryAgainAction.STOP_AT_DIALOG -> {")
            assertFalse(stopArm.contains("markCareerForceEnded("), "stopping with dialog open must not mark the still-live career force-ended")
            assertFalse(stopArm.contains("dialog.close("), "stopping with dialog open must not tap Cancel")

            // Behavioral disabled free-retry test:
            // (a) stuck dialog after tap does not increment retriesThisRace or persist, so the 210s race budget stays bounded;
            // (b) missed tap does not increment retriesThisRace;
            // (c) closed dialog counts once and persists.
            var freeRaceRetries = 3
            var freeRetriesThisRace = 0
            var freePersistCalls = 0
            repeat(5) {
                assertFalse(
                    executeDisabledFreeRetry(
                        getRaceRetries = { freeRaceRetries },
                        setRaceRetries = { freeRaceRetries = it },
                        getRetriesThisRace = { freeRetriesThisRace },
                        setRetriesThisRace = { freeRetriesThisRace = it },
                        tapFreeRetryOk = { true },
                        waitAfterTap = {},
                        isTryAgainStillOpen = { true },
                        persistProgress = {
                            freePersistCalls++
                            true
                        },
                    ),
                )
            }
            assertEquals(3, freeRaceRetries, "stuck free-retry dialog must not burn raceRetries")
            assertEquals(0, freeRetriesThisRace, "stuck free-retry dialog must not grow retriesThisRace or extend the race budget")
            assertEquals(0, freePersistCalls)

            assertFalse(
                executeDisabledFreeRetry(
                    getRaceRetries = { freeRaceRetries },
                    setRaceRetries = { freeRaceRetries = it },
                    getRetriesThisRace = { freeRetriesThisRace },
                    setRetriesThisRace = { freeRetriesThisRace = it },
                    tapFreeRetryOk = { false },
                    waitAfterTap = {},
                    isTryAgainStillOpen = { false },
                    persistProgress = {
                        freePersistCalls++
                        true
                    },
                ),
            )
            assertEquals(3, freeRaceRetries)
            assertEquals(0, freeRetriesThisRace)
            assertEquals(0, freePersistCalls)

            assertTrue(
                executeDisabledFreeRetry(
                    getRaceRetries = { freeRaceRetries },
                    setRaceRetries = { freeRaceRetries = it },
                    getRetriesThisRace = { freeRetriesThisRace },
                    setRetriesThisRace = { freeRetriesThisRace = it },
                    tapFreeRetryOk = { true },
                    waitAfterTap = {},
                    isTryAgainStillOpen = { false },
                    persistProgress = {
                        freePersistCalls++
                        true
                    },
                ),
            )
            assertEquals(2, freeRaceRetries)
            assertEquals(1, freeRetriesThisRace)
            assertEquals(1, freePersistCalls)

            // Behavioral standard retry persistence test:
            // (a) healthy write persists strictly before tapping Try Again;
            // (b) failed write declines the retry tap and rolls back all counters;
            // (c) missed click rolls back, re-persists, and returns true to leave the dialog open.
            val stdEvents = mutableListOf<String>()
            var stdRetryingGoal = false
            var stdRaceRetries = 3
            var stdRetriesThisRace = 0
            assertTrue(
                executeStandardTryAgainRetry(
                    applyRetryingFlag = { stdRetryingGoal = true },
                    restoreRetryingFlag = { stdRetryingGoal = false },
                    getRaceRetries = { stdRaceRetries },
                    setRaceRetries = { stdRaceRetries = it },
                    getRetriesThisRace = { stdRetriesThisRace },
                    setRetriesThisRace = { stdRetriesThisRace = it },
                    persistProgress = {
                        stdEvents += "persist:$stdRetriesThisRace"
                        true
                    },
                    onPersistFailed = { stdEvents += "persist_failed" },
                    waitBeforeTap = { stdEvents += "wait" },
                    tapTryAgain = {
                        stdEvents += "tap"
                        true
                    },
                    onTapMissed = { stdEvents += "tap_missed" },
                ),
            )
            assertEquals(listOf("persist:1", "wait", "tap"), stdEvents)
            assertEquals(2, stdRaceRetries)
            assertEquals(1, stdRetriesThisRace)
            assertTrue(stdRetryingGoal)

            stdEvents.clear()
            stdRetryingGoal = false
            stdRaceRetries = 3
            stdRetriesThisRace = 0
            assertFalse(
                executeStandardTryAgainRetry(
                    applyRetryingFlag = { stdRetryingGoal = true },
                    restoreRetryingFlag = { stdRetryingGoal = false },
                    getRaceRetries = { stdRaceRetries },
                    setRaceRetries = { stdRaceRetries = it },
                    getRetriesThisRace = { stdRetriesThisRace },
                    setRetriesThisRace = { stdRetriesThisRace = it },
                    persistProgress = {
                        stdEvents += "persist:$stdRetriesThisRace"
                        false
                    },
                    onPersistFailed = { stdEvents += "persist_failed" },
                    waitBeforeTap = { stdEvents += "wait" },
                    tapTryAgain = {
                        stdEvents += "tap"
                        true
                    },
                    onTapMissed = { stdEvents += "tap_missed" },
                ),
                "failed SQLite write must decline Try Again retry",
            )
            assertEquals(listOf("persist:1", "persist_failed"), stdEvents)
            assertEquals(3, stdRaceRetries)
            assertEquals(0, stdRetriesThisRace)
            assertFalse(stdRetryingGoal)

            stdEvents.clear()
            stdRetryingGoal = false
            stdRaceRetries = 3
            stdRetriesThisRace = 0
            assertTrue(
                executeStandardTryAgainRetry(
                    applyRetryingFlag = { stdRetryingGoal = true },
                    restoreRetryingFlag = { stdRetryingGoal = false },
                    getRaceRetries = { stdRaceRetries },
                    setRaceRetries = { stdRaceRetries = it },
                    getRetriesThisRace = { stdRetriesThisRace },
                    setRetriesThisRace = { stdRetriesThisRace = it },
                    persistProgress = {
                        stdEvents += "persist:$stdRetriesThisRace"
                        true
                    },
                    onPersistFailed = { stdEvents += "persist_failed" },
                    waitBeforeTap = { stdEvents += "wait" },
                    tapTryAgain = {
                        stdEvents += "tap_miss"
                        false
                    },
                    onTapMissed = { stdEvents += "tap_missed" },
                ),
                "missed Try Again click must keep dialog open for next tick while rolling back counters",
            )
            assertEquals(listOf("persist:1", "wait", "tap_miss", "persist:0", "tap_missed"), stdEvents)
            assertEquals(3, stdRaceRetries)
            assertEquals(0, stdRetriesThisRace)
            assertFalse(stdRetryingGoal)

            val retryBody = body(campaignSrc, "open fun shouldRetryRace(", "private fun handleConsecutiveRaceWarning(")
            val persistIdx = retryBody.indexOf("racing.persistActiveRaceAttemptProgress()")
            val tapIdx = retryBody.indexOf("ButtonTryAgain.click(game.imageUtils)")
            assertTrue(persistIdx in 0 until tapIdx, "shouldRetryRace must persist retry progress before tapping Try Again")
            assertTrue(retryBody.contains("executeStandardTryAgainRetry("))

            val startSrc = source("android/app/src/main/java/com/steve1316/uma_android_automation/StartModule.kt")
            assertTrue(startSrc.contains("fun setQueueStateValue(context: Context, key: String, value: String): Boolean {"))

            val skippedBody = body(campaignSrc, "fun markAlarmClockPolicySkipped()", "open fun updateDate(")
            assertTrue(skippedBody.contains("if (racing.hasActiveRaceContext)"))
            assertTrue(skippedBody.contains("racing.persistActiveRaceAttemptProgress()"))

            val gameSrc = source("$botDir/Game.kt")
            val preTaskStart = gameSrc.substringAfter("RunConfigSnapshot.armFromSettings(").substringBefore("val taskResult: TaskResult = task.start(")
            assertTrue(preTaskStart.contains("(task as? Campaign)?.restoreActiveRaceAttemptForResumedCareer()"))
            val launchReset = gameSrc.substringAfter("if (navResult.careerLaunched) {").substringBefore("if (navResult.scenarioPicked")
            assertTrue(launchReset.contains("StartModule.clearPriorCareerInFlightState(myContext)"))
            assertTrue(launchReset.contains("(task as? Campaign)?.resetActiveRaceAttemptForFreshCareer()"))

            val racingSrc = source("$botDir/Racing.kt")
            val finalizeBody = body(racingSrc, "fun finalizeRaceResults(", "private fun lookupRaceInDatabase(")
            assertTrue(finalizeBody.contains("clearActiveRaceAttempt()"))
            assertTrue(campaignSrc.contains("runCatching { racing.clearActiveRaceAttempt() }"))

            // 7. Restored goal-race flags never leak after clearActiveRaceAttemptState (main screen or race finish),
            //    and same-process reopen restores active race state in handleStandaloneRace and handleTryAgainDialog.
            val restoredState = Racing.RaceAttemptState()
            Racing.applyRestoredActiveRaceAttemptToState(restoredState, goalRec.copy(retriesThisRace = 1, alarmClockSkipped = true, finaleSeason = true))
            assertTrue(restoredState.hasActiveRaceContext)
            assertTrue(restoredState.bRunningGoalRace)
            assertTrue(restoredState.bRunningFinaleRace)
            assertTrue(restoredState.bAlarmClockPolicySkippedThisRace)
            assertEquals(1, restoredState.retriesThisRace)
            assertEquals(RaceGrade.G1, restoredState.lastRaceGrade)

            Racing.clearActiveRaceAttemptState(restoredState)
            assertFalse(restoredState.hasActiveRaceContext, "clearActiveRaceAttemptState must clear active race context")
            assertFalse(restoredState.bRunningGoalRace, "clearActiveRaceAttemptState must clear bRunningGoalRace so later extra races cannot inherit goal status")
            assertFalse(restoredState.bRunningFinaleRace, "clearActiveRaceAttemptState must clear bRunningFinaleRace")
            assertFalse(restoredState.bRetryingLostGoalRace, "clearActiveRaceAttemptState must clear bRetryingLostGoalRace")
            assertFalse(restoredState.bAlarmClockPolicySkippedThisRace, "clearActiveRaceAttemptState must clear bAlarmClockPolicySkippedThisRace")
            assertEquals(0, restoredState.retriesThisRace, "clearActiveRaceAttemptState must reset retriesThisRace")
            assertEquals(RaceGrade.G1, restoredState.lastRaceGrade, "lastRaceGrade stays intact for finalizeRaceResults completion logging")
            assertNull(
                Racing.activeRaceGradeForAlarmClock(restoredState),
                "stale lastRaceGrade after clearActiveRaceAttemptState must not authorize G1Only/G1AndFinale Alarm Clock purchases",
            )
            assertFalse(
                Racing.alarmClockPurchaseAllowed("G1Only", Racing.activeRaceGradeForAlarmClock(restoredState), lostGoalRace = restoredState.bRetryingLostGoalRace),
            )
            assertTrue(
                source("$botDir/DialogHandler.kt").contains("val grade = (game.task as? Campaign)?.getActiveRaceGradeForAlarmClock()"),
                "DialogHandler must gate Alarm Clock purchase grade on active race context",
            )
            assertTrue(
                Racing.shouldFailClosedOnUncoveredTryAgain(restoredState.hasActiveRaceContext, restoredState.bRunningGoalRace),
                "after clearing a restored goal race, an uncovered Try Again must fail closed again",
            )

            val clearBody = body(racingSrc, "internal fun clearActiveRaceAttempt()", "private var goalFanTargetRead:")
            assertTrue(clearBody.contains("clearActiveRaceAttemptState(attemptState)"))
            assertTrue(clearBody.contains("preserveRetriesOnNextStandaloneRun = false"))
            val beginBody = body(racingSrc, "internal fun beginActiveRaceAttempt(", "internal fun persistActiveRaceAttemptProgress()")
            assertTrue(beginBody.contains("attemptState.bRunningGoalRace = runningGoalRace"))
            val standaloneBody = body(racingSrc, "fun handleStandaloneRace(): Boolean {", "private fun handleSelectedRace(): Boolean {")
            assertTrue(standaloneBody.contains("restoreActiveRaceAttemptIfPresent(preserveOnNextStandalone = true)"))
            assertTrue(tryAgainBody.contains("racing.restoreActiveRaceAttemptIfPresent(preserveOnNextStandalone = false)"))

            // 8. Un-staged Race List entry clears any retained lastRaceGrade from an earlier G1/Finale so
            //    handleSelectedRace cannot authorize a G1Only/G1AndFinale Carat spend for an unidentified race;
            //    staged Trackblazer picks preserve their grade once, and a missed Race button click aborts.
            val staleG1State = Racing.RaceAttemptState(lastRaceGrade = RaceGrade.G1, lastRaceFans = 30_000, hasActiveRaceContext = false)
            Racing.resetAttemptStateForHandleRaceEvents(staleG1State, preservePreselected = false)
            assertNull(staleG1State.lastRaceGrade, "un-staged Race List entry must clear stale G1 grade")
            assertEquals(0, staleG1State.lastRaceFans)
            assertFalse(staleG1State.hasActiveRaceContext)

            val stagedG1State = Racing.RaceAttemptState(lastRaceGrade = RaceGrade.G1, lastRaceFans = 30_000, retriesThisRace = 1, bRunningGoalRace = true)
            Racing.resetAttemptStateForHandleRaceEvents(stagedG1State, preservePreselected = true)
            assertEquals(RaceGrade.G1, stagedG1State.lastRaceGrade, "staged Trackblazer pre-selection keeps its grade")
            assertEquals(30_000, stagedG1State.lastRaceFans)
            assertEquals(0, stagedG1State.retriesThisRace, "per-race retry flags still clear even when grade is preserved")
            assertFalse(stagedG1State.bRunningGoalRace)

            val handleRaceEventsBody = body(racingSrc, "fun handleRaceEvents(isScheduledRace: Boolean = false): Boolean {", "fun handleStandaloneRace(): Boolean {")
            assertTrue(handleRaceEventsBody.contains("val preservePreselected = atRaceList && preselectedRaceStaged"))
            assertTrue(handleRaceEventsBody.contains("preselectedRaceStaged = false"))
            assertTrue(handleRaceEventsBody.contains("resetAttemptStateForHandleRaceEvents(attemptState, preservePreselected = preservePreselected)"))
            val selectedBody = body(racingSrc, "private fun handleSelectedRace(): Boolean {", "private fun tapRaceDayButton(")
            assertTrue(selectedBody.contains("if (!ButtonRace.click(game.imageUtils, tries = 30)) {"), "handleSelectedRace must abort when the Race button click fails")
            assertTrue(selectedBody.indexOf("if (!ButtonRace.click(game.imageUtils, tries = 30))") < selectedBody.indexOf("beginActiveRaceAttempt("))
            val stageBody = body(racingSrc, "fun stageTrackblazerRaceLine(", "fun logPlainRace(")
            assertTrue(stageBody.contains("preselectedRaceStaged = true"))
            assertTrue(clearBody.contains("preselectedRaceStaged = false"))

            // 9. Leftover race-end cleanup paths (Campaign.performMiscChecks, Campaign.recoverFromUnknownScreen,
            //    and UnityCup race-end exits) must clear the active race attempt so a subsequent un-initialized
            //    Unity Cup Watch Main Race Try Again cannot inherit an earlier G1 grade or lost-goal flag.
            val miscRaceEnd =
                campaignSrc
                    .substringAfter("shouldCheckMiscNextOnScreen(onSkillListScreen) && ButtonNextRaceEnd.click(")
                    .substringBefore("return true")
            assertTrue(
                miscRaceEnd.contains("racing.clearActiveRaceAttempt()"),
                "Campaign.performMiscChecks ButtonNextRaceEnd branch must clear active race attempt",
            )
            val recoveryRaceEnd =
                campaignSrc
                    .substringAfter("private fun recoverFromUnknownScreen(count: Int) {")
                    .substringAfter("if (ButtonNextRaceEnd.click(game.imageUtils)) {")
                    .substringBefore("return")
            assertTrue(
                campaignSrc.contains("private fun recoverFromUnknownScreen(count: Int) {"),
                "delimiter must match the exact recoverFromUnknownScreen(count: Int) signature",
            )
            assertTrue(
                recoveryRaceEnd.contains("racing.clearActiveRaceAttempt()"),
                "Campaign.recoverFromUnknownScreen ButtonNextRaceEnd branch must clear active race attempt",
            )
            val racingNextRaceEnd =
                racingSrc
                    .substringAfter("ButtonNextRaceEnd.click(game.imageUtils, sourceBitmap = bitmap, taps = 5) -> {")
                    .substringBefore("return true")
            val clearBeforeWait = racingNextRaceEnd.indexOf("clearActiveRaceAttempt()")
            val waitIdx = racingNextRaceEnd.indexOf("game.waitForLoading()")
            assertTrue(
                clearBeforeWait in 0 until waitIdx,
                "Racing.kt ButtonNextRaceEnd branch must clearActiveRaceAttempt() BEFORE game.waitForLoading()",
            )
            assertTrue(
                clearBody.contains("campaign.onActiveRaceAttemptCleared()"),
                "Racing.clearActiveRaceAttempt() must notify campaign.onActiveRaceAttemptCleared() so Grandmasters clears pending special-race state",
            )
            val gmSrc = source("$botDir/campaigns/Grandmasters.kt")
            val gmHook = gmSrc.substringAfter("override fun onActiveRaceAttemptCleared() {").substringBefore("\n    }\n")
            assertTrue(
                gmHook.contains("inSpecialRace = false") && gmHook.contains("setPendingSpecialRace(false)"),
                "Grandmasters.onActiveRaceAttemptCleared() must clear inSpecialRace and persisted special-race marker",
            )
            val unityCupSrc = source("$botDir/campaigns/UnityCup.kt")
            val unityLogoEnd =
                unityCupSrc
                    .substringAfter("IconUnityCupRaceEndLogo.check(game.imageUtils, sourceBitmap = sourceBitmap) && ButtonNext.click(")
                    .substringBefore("return true")
            assertTrue(
                unityLogoEnd.contains("racing.clearActiveRaceAttempt()"),
                "UnityCup natural completion branch must clear active race attempt",
            )
            val unityNextRaceEnd =
                unityCupSrc
                    .substringAfter("ButtonNextRaceEnd.click(game.imageUtils, sourceBitmap = sourceBitmap) -> {")
                    .substringBefore("game.waitForLoading()")
            assertTrue(
                unityNextRaceEnd.contains("racing.clearActiveRaceAttempt()"),
                "UnityCup ButtonNextRaceEnd branch must clear active race attempt",
            )
        }

        @Test
        fun `the dashboard run carries the outcome and names a missed goal`() {
            StatusBoard.reset(0L)
            try {
                StatusBoard.runRecorded(RunRecord(1, 0L, 1L, "TASK_RESULT_COMPLETE", "Mihono_Bourbon", "URA Finale", "FORCE_END", 56))
                StatusBoard.runRecorded(RunRecord(2, 2L, 3L, "TASK_RESULT_COMPLETE", "Vodka", "URA Finale", null, 75))
                val tally = StatusBoard.Tally(0, 0, 0, 0, 0, 0, 0)
                val runs = StatusBoard.statusJson(StatusBoard.snapshot(), 4L, sessionActive = false, armed = false, lastProgressAt = null, tally = tally).getJSONArray("runs")
                assertEquals("FORCE_END", runs.getJSONObject(0).getString("outcome"))
                assertTrue(runs.getJSONObject(1).isNull("outcome"))
            } finally {
                StatusBoard.reset()
            }
            val app = source("android/app/src/main/assets/dashboard/app.js")
            assertTrue(app.contains("run.outcome === 'FORCE_END' ? 'Ended early: a goal was missed' : 'Career finished'"))
        }

        @Test
        fun `mandatory race list date read routes through campaign updateDate so scenario date resolvers and cycles reconcile`() {
            // Behavioral check: exact Debut Day read reconciles Grand Concert pre-debut tracker & cycle,
            // same-day repeat read still reports fresh=true, failed OCR calls onReadFailed, and Finale skips OCR.
            val tracker = GrandConcertPreDebutTracker(freshCareer = true)
            val cycle = GrandConcertCycle()
            val date = GameDate(1)
            date.applyParsedDay(tracker.resolveParsedDay(12, exact = false), exact = false)
            tracker.noteStepAdvanced()
            cycle.noteTurnAdvanced(11)
            assertTrue(tracker.active)
            assertTrue(cycle.hasPendingAdvance())

            var failedLogs = 0
            val debutFresh =
                Racing.refreshMandatoryRaceListDate(
                    isFinaleSeason = false,
                    updateDate = {
                        val resolved = tracker.resolveParsedDay(12, exact = true)
                        date.applyParsedDay(resolved, exact = true)
                        cycle.noteDateRead()
                    },
                    readUpdateSucceeded = { date.lastUpdateSucceeded },
                    onReadFailed = { failedLogs++ },
                )
            assertTrue(debutFresh)
            assertEquals(0, failedLogs)
            assertFalse(tracker.active, "exact Debut Day race-list read must deactivate pre-debut tracker")
            assertFalse(cycle.hasPendingAdvance(), "race-list date read must reconcile cycle pending advance")
            assertEquals(12, date.day)
            assertTrue(date.lastUpdateDayExact)

            // Same-day repeat read (day unchanged, lastUpdateSucceeded = true) still counts as fresh.
            val repeatFresh =
                Racing.refreshMandatoryRaceListDate(
                    isFinaleSeason = false,
                    updateDate = { date.applyParsedDay(12, exact = true) },
                    readUpdateSucceeded = { date.lastUpdateSucceeded },
                    onReadFailed = { failedLogs++ },
                )
            assertTrue(repeatFresh, "same-day valid race-list date read must stay fresh")
            assertEquals(0, failedLogs)

            // Failed OCR returns false and emits warning.
            val failedFresh =
                Racing.refreshMandatoryRaceListDate(
                    isFinaleSeason = false,
                    updateDate = { date.applyParsedDay(null, exact = false) },
                    readUpdateSucceeded = { date.lastUpdateSucceeded },
                    onReadFailed = { failedLogs++ },
                )
            assertFalse(failedFresh)
            assertEquals(1, failedLogs)

            // Finale season skips OCR altogether.
            var finaleUpdateCalls = 0
            assertFalse(
                Racing.refreshMandatoryRaceListDate(
                    isFinaleSeason = true,
                    updateDate = { finaleUpdateCalls++ },
                    readUpdateSucceeded = { true },
                    onReadFailed = { failedLogs++ },
                ),
            )
            assertEquals(0, finaleUpdateCalls)

            val racingSrc = source("$botDir/Racing.kt")
            assertFalse(
                racingSrc.contains("campaign.date.update("),
                "Racing.kt must route date reads through campaign.updateDate so Grand Concert pre-debut tracker and cycle hooks run",
            )
            val mandatory = body(racingSrc, "private fun handleMandatoryRace(): Boolean {", "private fun selectMaidenRace(")
            assertTrue(
                mandatory.contains("campaign.updateDate(isOnMainScreen = false)"),
                "handleMandatoryRace must call campaign.updateDate(isOnMainScreen = false)",
            )
        }
    }
}
