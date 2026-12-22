package com.steve1316.uma_android_automation.bot

import com.steve1316.uma_android_automation.bot.campaigns.executeGrandmastersTryAgain
import com.steve1316.uma_android_automation.types.RaceGrade
import com.steve1316.uma_android_automation.utils.FixturePng
import com.steve1316.uma_android_automation.utils.GrandmastersTryAgainAction
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import java.io.File

/** One retry of an ordinary lost G1 to G3 race from the results screen, whose lit Try Again the bot used to leave for Next. */
@DisplayName("Results screen retry")
class ResultsScreenRetryTest {
    private fun repoFile(relative: String): File {
        var dir: File? = File(System.getProperty("user.dir") ?: ".").absoluteFile
        repeat(8) {
            val candidate = File(dir, relative)
            if (candidate.isFile) return candidate
            dir = dir?.parentFile
        }
        throw AssertionError("$relative not found from the test working directory")
    }

    private val botDir = "android/app/src/main/java/com/steve1316/uma_android_automation/bot"

    private fun source(relative: String): String = repoFile(relative).readText().replace("\r\n", "\n")

    /** A real [Racing] that holds only this race's state: its constructor needs a running game. */
    private fun racingWith(state: Racing.RaceAttemptState): Racing {
        val unsafeClass = Class.forName("sun.misc.Unsafe")
        val unsafe = unsafeClass.getDeclaredField("theUnsafe").apply { isAccessible = true }.get(null)
        val racing = unsafeClass.getMethod("allocateInstance", Class::class.java).invoke(unsafe, Racing::class.java) as Racing
        Racing::class.java.getDeclaredField("attemptState").apply { isAccessible = true }.set(racing, state)
        return racing
    }

    /** The results screen and its dialog, driven by the production rule, step, press, count and record functions. */
    private inner class FakeRace(
        var budget: Int,
        val scenario: String = "URA Finale",
        val grade: RaceGrade? = RaceGrade.G1,
        val goalRace: Boolean = false,
        val extraRaceIsGoal: Boolean? = false,
        val budgetUnconfirmed: Boolean = false,
        val budgetKnown: Boolean = true,
        val losses: Int = 99,
        val clocks: Int = 9,
        val freeRetry: Boolean = false,
        val policy: String = "Never",
        val disabled: Boolean = false,
        val enableFree: Boolean = false,
        val pressLands: Boolean = true,
        val saveWorks: Boolean = true,
        val budgetSaveWorks: Boolean = true,
        val firstLookFaded: Boolean = false,
    ) {
        var state = Racing.RaceAttemptState(lastRaceGrade = grade, bRunningGoalRace = goalRace, hasActiveRaceContext = true, extraRaceIsGoal = extraRaceIsGoal.takeUnless { goalRace })
        var disk: String? = null
        var presses = 0
        var replays = 0
        var spentClocks = 0
        var spentCarats = 0
        var forceEnded = false
        var dialogOpen = false
        var lastRefusal: String? = null
        private var lostSoFar = 0

        private fun lost() = lostSoFar < losses

        private fun openedByBot() = racingWith(state).openedTryAgainItself

        fun save(): Boolean {
            if (!saveWorks) return false
            disk =
                Racing.encodeActiveRaceAttemptRecord(
                    Racing.Companion.ActiveRaceAttemptRecord(
                        scenario,
                        "x",
                        20,
                        state.retriesThisRace,
                        state.bAlarmClockPolicySkippedThisRace,
                        goalRace,
                        false,
                        grade,
                        1_000L,
                        resultsRetry = state.resultsRetry,
                        extraRaceIsGoal = state.extraRaceIsGoal,
                    ),
                )
            return saveRetryProgress(ownRetry = openedByBot(), raceSaved = true) { budgetSaveWorks }
        }

        fun refusal(): String? =
            ordinaryRetryRefusal(
                state.isGoalRace(),
                Racing.activeRaceGradeForAlarmClock(state),
                state.retriesThisRace,
                1,
                budgetUnconfirmed,
                budgetKnown,
                budget,
                ordinaryRetryReserve(scenario),
                state.bAlarmClockPolicySkippedThisRace,
                disabled,
                enableFree,
            )

        /** One pass over the results screen; true when Next is due. */
        fun lookAtResults(lookedOnce: Boolean): ResultsScreenStep {
            lastRefusal = refusal() ?: "pressed".takeIf { state.resultsRetry != ResultsRetry.NONE }
            val lit = lost() && !(firstLookFaded && !lookedOnce)
            return resultsScreenStep(lastRefusal, lookedOnce, lit, wonRace = !lost())
        }

        fun press(): Boolean =
            pressResultsTryAgain(
                setStage = { state.resultsRetry = it },
                saveProgress = ::save,
                press = {
                    presses++
                    pressLands
                },
                waitForDialog = {
                    dialogOpen = true
                    true
                },
            )

        private fun countRetry(): Boolean =
            executeStandardTryAgainRetry(
                applyRetryingFlag = {},
                restoreRetryingFlag = {},
                getRaceRetries = { budget },
                setRaceRetries = { budget = it },
                getRetriesThisRace = { state.retriesThisRace },
                setRetriesThisRace = { state.retriesThisRace = it },
                persistProgress = ::save,
                onPersistFailed = {},
                waitBeforeTap = {},
                tapTryAgain = { true },
                onTapMissed = {},
            )

        /** The dialog as [Campaign] judges it, opened by the bot or by the game. */
        fun answerDialog() {
            dialogOpen = false
            val own = openedByBot()
            val lostGoal = goalRace && !own
            val ownRefusal = if (own) refusal() else null
            val allowed =
                if (disabled) {
                    decideDisabledRetriesTryAgainAction(enableFree, freeRetry, lostGoal, false, state.bAlarmClockPolicySkippedThisRace, if (ownRefusal != null) 0 else budget) ==
                        DisabledRetriesTryAgainAction.USE_FREE_RETRY
                } else {
                    !state.bAlarmClockPolicySkippedThisRace && ownRefusal == null && Racing.retryAllowed(lostGoal, state.retriesThisRace, budget, 1)
                }
            if (!allowed || !countRetry()) {
                if (Racing.declinedRetryFailsGoal(lostGoal, false)) forceEnded = true
                return
            }
            when {
                freeRetry -> Unit
                spentClocks < clocks -> spentClocks++
                Racing.alarmClockPurchaseAllowed(policy, grade, lostGoal, disabled) -> spentCarats += 10
                else -> {
                    if (own) budget++
                    state.bAlarmClockPolicySkippedThisRace = true
                    save()
                    return answerDialog()
                }
            }
            replays++
            lostSoFar++
            state.resultsRetry = maxOf(state.resultsRetry, if (own) ResultsRetry.REPLAYING else ResultsRetry.NONE)
        }

        fun run(): FakeRace {
            var looked = false
            repeat(20) {
                when (lookAtResults(looked)) {
                    ResultsScreenStep.LOOK_AGAIN -> looked = true
                    ResultsScreenStep.PRESS_TRY_AGAIN -> if (press()) answerDialog() else return this
                    ResultsScreenStep.LEAVE -> return this
                }
            }
            throw AssertionError("the results screen loops")
        }

        fun restart(): FakeRace {
            val record = Racing.parseActiveRaceAttemptRecord(disk, 2_000L)
            state = Racing.RaceAttemptState()
            if (record != null) Racing.applyRestoredActiveRaceAttemptToState(state, record)
            return this
        }
    }

    @Nested
    @DisplayName("which races are retried")
    inner class Rule {
        @Test
        fun `a lost G1, G2 or G3 is retried once with a held clock, and lost again goes to Next`() {
            for (grade in listOf(RaceGrade.G1, RaceGrade.G2, RaceGrade.G3)) {
                val race = FakeRace(budget = 3, grade = grade).run()
                assertEquals(listOf(1, 1, 1, 2), listOf(race.presses, race.replays, race.spentClocks, race.budget), "$grade")
                assertEquals("this race already used its 1 retry", race.lastRefusal)
                assertEquals(0, race.spentCarats)
            }
        }

        @Test
        fun `a won race and a race won on the retry are left alone`() {
            assertEquals(0, FakeRace(budget = 3, losses = 0).run().presses)
            val wonOnRetry = FakeRace(budget = 3, losses = 1).run()
            assertEquals(1 to 1, wonOnRetry.presses to wonOnRetry.replays)
            assertEquals(ResultsScreenStep.LEAVE, resultsScreenStep(null, lookedOnce = true, tryAgainLit = false, wonRace = false), "a grey button is never pressed")
            assertEquals(ResultsScreenStep.LEAVE, resultsScreenStep(null, lookedOnce = true, tryAgainLit = true, wonRace = true), "a 1st place is never retried")
        }

        @Test
        fun `other grades and an unknown grade are not retried, and say why`() {
            for (grade in listOf(null, RaceGrade.OP, RaceGrade.PRE_OP, RaceGrade.MAIDEN, RaceGrade.DEBUT, RaceGrade.EX, RaceGrade.FINALE)) {
                val race = FakeRace(budget = 3, grade = grade).run()
                assertEquals(0, race.presses, "$grade")
                assertTrue(race.lastRefusal!!.endsWith("this one's grade is ${grade ?: "unknown"}"), race.lastRefusal)
            }
            val noRecord = FakeRace(budget = 3).apply { state.hasActiveRaceContext = false }.run()
            assertEquals(0, noRecord.presses, "a stale grade without a race record does not count")
        }

        @Test
        fun `a goal race passed below 1st is left alone and the career goes on`() {
            val passed = FakeRace(budget = 3, goalRace = true, freeRetry = true).run()
            assertEquals(listOf(0, 0, 3), listOf(passed.presses, passed.replays, passed.budget))
            assertFalse(passed.forceEnded)
            assertEquals("it is a career goal or finale race, which is retried only when the game counts it as failed", passed.lastRefusal)
            assertEquals(0, FakeRace(budget = 3, extraRaceIsGoal = true).run().presses, "a goal entered as a scheduled race")
            assertEquals(true, Racing.RaceAttemptState(bRunningFinaleRace = true, extraRaceIsGoal = false).isGoalRace(), "the finale")
        }

        @Test
        fun `a race that may be a goal is left alone with its own reason`() {
            val unknown = FakeRace(budget = 3, extraRaceIsGoal = null).run()
            assertEquals(0 to "the bot cannot tell whether it is a career goal race", unknown.presses to unknown.lastRefusal)
        }

        @Test
        fun `a scheduled race is ordinary only when the trainee has no goal race that turn`() {
            val goals = setOf("Satsuki Sho")
            assertEquals(false, scheduledRaceIsGoal("URA Finale", emptySet(), listOf("Yayoi Sho")))
            assertEquals(false, scheduledRaceIsGoal("URA Finale", emptySet(), emptyList()))
            assertEquals(true, scheduledRaceIsGoal("URA Finale", goals, listOf("Satsuki Sho")))
            assertNull(scheduledRaceIsGoal("URA Finale", goals, listOf("Yayoi Sho")), "on a goal turn another name is more likely a misread")
            assertNull(scheduledRaceIsGoal("URA Finale", goals, listOf("Satsuki Sho", "Yayoi Sho")))
            assertNull(scheduledRaceIsGoal("URA Finale", goals, emptyList()))
            assertNull(scheduledRaceIsGoal("URA Finale", null, listOf("Yayoi Sho")), "unknown trainee or turn")
            assertEquals(false, scheduledRaceIsGoal("Trackblazer", null, emptyList()), "its goals are points, not races")
        }

        @Test
        fun `without a known budget only failed goal races are retried`() {
            val race = FakeRace(budget = 3, budgetKnown = false).run()
            assertEquals(0 to "the bot does not know how many retries this career has used", race.presses to race.lastRefusal)
            val unconfirmed = FakeRace(budget = 3, budgetUnconfirmed = true, budgetKnown = false).run()
            assertEquals(0 to "no main screen has confirmed this career's saved retry count yet", unconfirmed.presses to unconfirmed.lastRefusal)
            val lostGoal = FakeRace(budget = 3, budgetKnown = false, goalRace = true)
            repeat(4) { lostGoal.answerDialog() }
            assertEquals(3 to 0, lostGoal.replays to lostGoal.budget)
            assertTrue(lostGoal.forceEnded)
        }

        @Test
        fun `the reserve stays for goal races, two in Trackblazer and one elsewhere`() {
            for ((scenario, reserve) in mapOf("Trackblazer" to 2, "URA Finale" to 1, "Unity Cup" to 1, "Grand Concert" to 1, "Grandmasters" to 1)) {
                val stopped = FakeRace(budget = reserve, scenario = scenario).run()
                assertEquals(0 to reserve, stopped.presses to stopped.budget, scenario)
                assertTrue(stopped.lastRefusal!!.contains("$reserve stay for goal races"), stopped.lastRefusal)
                assertEquals(1 to reserve, FakeRace(budget = reserve + 1, scenario = scenario).run().let { it.presses to it.budget }, scenario)
                assertTrue(Racing.retryAllowed(lostGoalRace = true, retriesThisRace = 0, budgetLeft = reserve, maxRetriesPerRace = 1), "a lost goal race still uses it")
            }
            assertEquals(5 to 3, careerRetryBudget("Trackblazer") to careerRetryBudget("URA Finale"))
        }
    }

    @Nested
    @DisplayName("what a retry spends")
    inner class Spending {
        @Test
        fun `policy Never without a held clock spends nothing and gives the counted retry back`() {
            val race = FakeRace(budget = 3, clocks = 0).run()
            assertEquals(listOf(1, 0, 0, 0, 3), listOf(race.presses, race.replays, race.spentClocks, race.spentCarats, race.budget))
        }

        @Test
        fun `Carats follow the player's policy for this race`() {
            assertEquals(10, FakeRace(budget = 3, clocks = 0, policy = "G1Only").run().spentCarats)
            assertEquals(0, FakeRace(budget = 3, clocks = 0, policy = "G1Only", grade = RaceGrade.G2).run().spentCarats)
            assertEquals(0, FakeRace(budget = 3, clocks = 0, policy = "GoalRaces").run().spentCarats)
        }

        @Test
        fun `disabled retries press nothing, except for the free retry when it is allowed`() {
            val off = FakeRace(budget = 3, disabled = true).run()
            assertEquals(0 to "race retries are disabled in the settings", off.presses to off.lastRefusal)
            assertEquals(1 to 0, FakeRace(budget = 3, disabled = true, enableFree = true, freeRetry = true).run().let { it.replays to it.spentClocks })
            val noFreeLeft = FakeRace(budget = 3, disabled = true, enableFree = true).run()
            assertEquals(listOf(1, 0, 0), listOf(noFreeLeft.presses, noFreeLeft.replays, noFreeLeft.spentClocks))
            assertFalse(noFreeLeft.forceEnded)
            assertEquals(0, FakeRace(budget = 3, disabled = true, enableFree = true, freeRetry = true, grade = RaceGrade.OP).run().presses)
        }
    }

    @Nested
    @DisplayName("one press per race, across failures and restarts")
    inner class OnePress {
        @Test
        fun `the first look never presses, and a faded first look does not lose the retry`() {
            assertEquals(ResultsScreenStep.LOOK_AGAIN, resultsScreenStep(null, lookedOnce = false, tryAgainLit = true, wonRace = false))
            assertEquals(1, FakeRace(budget = 3, firstLookFaded = true).run().replays)
        }

        @Test
        fun `a missed press is not repeated and counts nothing`() {
            val race = FakeRace(budget = 3, pressLands = false).run()
            assertEquals(1 to 3, race.presses to race.budget)
            race.run()
            race.restart().run()
            assertEquals(1 to 3, race.presses to race.budget)
        }

        @Test
        fun `a stage that cannot be saved presses nothing`() {
            val race = FakeRace(budget = 3, saveWorks = false).run()
            assertEquals(0 to ResultsRetry.NONE, race.presses to race.state.resultsRetry)
        }

        @Test
        fun `a lost goal race keeps its retry when only the budget row cannot be saved`() {
            val race = FakeRace(budget = 3, goalRace = true, losses = 1, budgetSaveWorks = false)
            race.answerDialog()
            assertEquals(Triple(1, 2, false), Triple(race.replays, race.budget, race.forceEnded))

            val noRecord = FakeRace(budget = 3, goalRace = true, saveWorks = false)
            noRecord.answerDialog()
            assertEquals(Triple(0, 3, true), Triple(noRecord.replays, noRecord.budget, noRecord.forceEnded), "without the race record nothing is spent")
        }

        @Test
        fun `a Grandmasters special race keeps its retry when only the budget row cannot be saved`() {
            fun taps(raceSaved: Boolean): List<String> {
                val taps = mutableListOf<String>()
                executeGrandmastersTryAgain(
                    action = GrandmastersTryAgainAction.USE_ALARM_CLOCK,
                    getRaceRetries = { 3 },
                    setRaceRetries = {},
                    getRetriesThisRace = { 0 },
                    setRetriesThisRace = {},
                    tapFreeRetryOk = { false },
                    tapAlarmClockTryAgain = { taps.add("try again") },
                    tapCancel = { taps.add("cancel") },
                    waitAfterTap = {},
                    isTryAgainStillOpen = { false },
                    persistRetryCount = { saveRetryProgress(ownRetry = false, raceSaved = raceSaved) { false } },
                )
                return taps
            }
            assertEquals(listOf("try again"), taps(raceSaved = true))
            assertEquals(listOf("cancel"), taps(raceSaved = false))
        }

        @Test
        fun `an ordinary race whose budget row cannot be saved is not retried and spends nothing`() {
            val results = FakeRace(budget = 3, budgetSaveWorks = false).run()
            assertEquals(listOf(0, 0, 0, 3), listOf(results.presses, results.replays, results.spentClocks, results.budget))

            val ownDialog = FakeRace(budget = 3, budgetSaveWorks = false).apply { state.resultsRetry = ResultsRetry.PRESSED }
            ownDialog.answerDialog()
            assertEquals(listOf(0, 0, 3), listOf(ownDialog.replays, ownDialog.spentClocks, ownDialog.budget))
            assertFalse(ownDialog.forceEnded)
        }

        @Test
        fun `a restart between press and dialog keeps the dialog the bot's own`() {
            val atReserve =
                FakeRace(budget = 1).apply {
                    state.resultsRetry = ResultsRetry.PRESSED
                    save()
                }.restart()
            atReserve.answerDialog()
            assertEquals(0 to false, atReserve.replays to atReserve.forceEnded, "declined at the reserve, and the career goes on")

            val ordinary =
                FakeRace(budget = 3).apply {
                    state.resultsRetry = ResultsRetry.PRESSED
                    save()
                }.restart()
            ordinary.answerDialog()
            assertEquals(1 to 2, ordinary.replays to ordinary.budget)
            assertEquals(0, ordinary.run().presses, "no second press after the restart")
        }

        @Test
        fun `an ordinary race's old record never makes a lost goal race's dialog the bot's own`() {
            val old =
                FakeRace(budget = 3).run {
                    state.resultsRetry = ResultsRetry.PRESSED
                    save()
                    Racing.parseActiveRaceAttemptRecord(disk, 2_000L)!!
                }

            fun goalRace(budget: Int, clocks: Int = 9, budgetSaveWorks: Boolean = true) =
                FakeRace(budget, goalRace = true, clocks = clocks, budgetSaveWorks = budgetSaveWorks).apply {
                    Racing.applyRestoredActiveRaceAttemptToState(state, old)
                    assertEquals(ResultsRetry.PRESSED, state.resultsRetry)
                    answerDialog()
                }

            val spent = goalRace(budget = 0)
            assertEquals(0 to true, spent.replays to spent.forceEnded, "the career ended with the lost goal")
            val retried = goalRace(budget = 1, budgetSaveWorks = false)
            assertEquals(1 to 0, retried.replays to retried.budget, "no reserve and no saved budget row is asked of a goal race")
            val noClock = goalRace(budget = 2, clocks = 0)
            assertEquals(1 to true, noClock.budget to noClock.forceEnded, "a declined purchase does not give a goal race's retry back")

            fun own(goal: Boolean?, finale: Boolean = false) =
                racingWith(Racing.RaceAttemptState(bRunningFinaleRace = finale, resultsRetry = ResultsRetry.PRESSED, extraRaceIsGoal = goal)).openedTryAgainItself
            assertEquals(listOf(false, false, true, true), listOf(own(true), own(false, finale = true), own(false), own(null)))
        }

        @Test
        fun `once the race restarted, the game's own dialog is a lost goal race again`() {
            val race =
                FakeRace(budget = 2, goalRace = true).apply {
                    state.resultsRetry = ResultsRetry.REPLAYING
                    state.retriesThisRace = 1
                    save()
                }.restart()
            race.answerDialog()
            race.answerDialog()
            assertEquals(2 to 0, race.replays to race.budget, "a goal lost on the retry may use the whole remaining budget")
            race.answerDialog()
            assertTrue(race.forceEnded)
        }

        @Test
        fun `merging the saved and live record keeps the later stage, and a new race starts clean`() {
            fun record(stage: ResultsRetry) = Racing.Companion.ActiveRaceAttemptRecord("URA Finale", "x", 20, 0, false, true, false, RaceGrade.G1, 1_000L, resultsRetry = stage)
            val disk = Racing.encodeActiveRaceAttemptRecord(record(ResultsRetry.PRESSED))
            assertEquals(ResultsRetry.REPLAYING, Racing.matchingActiveRaceAttemptRecord(record(ResultsRetry.REPLAYING), disk, "URA Finale", "x", 2_000L)?.resultsRetry)
            assertEquals(ResultsRetry.PRESSED, Racing.matchingActiveRaceAttemptRecord(record(ResultsRetry.NONE), disk, "URA Finale", "x", 2_000L)?.resultsRetry)
            val ordinary = Racing.encodeActiveRaceAttemptRecord(record(ResultsRetry.NONE).copy(runningGoalRace = false, extraRaceIsGoal = false))
            val restored = Racing.RaceAttemptState().also { Racing.applyRestoredActiveRaceAttemptToState(it, Racing.parseActiveRaceAttemptRecord(ordinary, 2_000L)!!) }
            assertEquals(false, restored.isGoalRace())
            val before = ordinary.replace(Regex(",?\"extraRaceIsGoal\":false"), "")
            assertFalse(before.contains("extraRaceIsGoal"))
            assertNull(Racing.parseActiveRaceAttemptRecord(before, 2_000L)!!.extraRaceIsGoal, "a race entered by an older version may be a goal")
            val older = disk.replace(",\"resultsRetry\":\"PRESSED\"", "").replace("\"resultsRetry\":\"PRESSED\",", "")
            assertFalse(older.contains("resultsRetry"))
            assertEquals(ResultsRetry.NONE, Racing.parseActiveRaceAttemptRecord(older, 2_000L)?.resultsRetry, "a record of an older version")
            val state = Racing.RaceAttemptState(resultsRetry = ResultsRetry.REPLAYING, extraRaceIsGoal = false)
            Racing.resetAttemptStateForHandleRaceEvents(state, preservePreselected = true)
            assertEquals(ResultsRetry.NONE to null, state.resultsRetry to state.extraRaceIsGoal)
            state.resultsRetry = ResultsRetry.PRESSED
            state.extraRaceIsGoal = false
            Racing.resetStateForSpecialRace(state, preserveRetries = true)
            assertEquals(ResultsRetry.NONE to null, state.resultsRetry to state.extraRaceIsGoal)
        }
    }

    @Nested
    @DisplayName("the saved career budget")
    inner class SavedBudget {
        private val saved = encodeCareerRetryBudget(CareerRetryBudgetRecord("Trackblazer", "special week", 40, 2, 1_000L))

        private fun match(raw: String? = saved, scenario: String = "Trackblazer", trainee: String = "special week", nowMs: Long = 2_000L) =
            matchingCareerRetryBudget(raw, scenario, trainee, nowMs, maxAgeMs = 10_000L)

        @Test
        fun `it comes back for the same career only`() {
            assertEquals(2 to 40, match()?.let { it.left to it.turn })
            assertNotNull(match(trainee = ""), "an unread name does not lose the reserve")
            assertNull(match(scenario = "URA Finale"))
            assertNull(match(trainee = "mejiro ryan"))
            assertNull(match(nowMs = 11_001L))
            assertNull(match(raw = ""))
            assertNull(match(raw = "{"))
            assertNull(match(raw = saved.replace("\"left\":2", "\"left\":6")), "more than a career has")
        }

        private var disk: String? = null
        private var trainee = "special week"
        private var storeWorks = true

        /** A process: what [CareerRetryBudget] holds is lost with it, [disk] stays. */
        private fun process(scenario: String = "Trackblazer") =
            CareerRetryBudget(scenario, { trainee }, { disk }, { value -> storeWorks.also { if (it) disk = value } }, maxAgeMs = 10_000L, nowMs = { 2_000L })

        private fun careerOnTurn(turn: Int, used: Int) =
            process().apply {
                start()
                onTurn(turn)
                left -= used
                save()
            }

        @Test
        fun `a restart in the middle of a career keeps the used retries`() {
            careerOnTurn(30, used = 3)
            val restarted = process()
            assertTrue(restarted.restore())
            restarted.onTurn(30)
            assertEquals(2 to true, restarted.left to restarted.known)
            restarted.onTurn(31)
            assertEquals(2 to true, restarted.left to restarted.known)
            assertEquals(2, resumed(31).left, "and the next restart does too")
        }

        private fun resumed(turn: Int, spentBefore: Int = 0) =
            process().apply {
                restore()
                repeat(spentBefore) {
                    left--
                    assertTrue(save())
                }
                onTurn(turn)
            }

        @Test
        fun `until a main screen has checked the restored count, goal races have the full one and ordinary races none`() {
            careerOnTurn(70, used = 5)
            val onRaceScreen = process().apply { restore() }
            assertEquals(Triple(5, false, true), Triple(onRaceScreen.left, onRaceScreen.known, onRaceScreen.unconfirmed))
            onRaceScreen.onTurn(70)
            assertEquals(Triple(0, true, false), Triple(onRaceScreen.left, onRaceScreen.known, onRaceScreen.unconfirmed), "the same career")
        }

        @Test
        fun `a retry spent before the main screen confirms the career comes off the saved count`() {
            careerOnTurn(30, used = 2)
            val spent = process().apply { restore() }
            assertEquals(5, spent.left)
            spent.left--
            assertTrue(spent.save())
            spent.onTurn(30)
            assertEquals(2 to true, spent.left to spent.known)
            assertEquals(2, resumed(31).left, "and it is saved")
            assertEquals(0, resumed(31, spentBefore = 4).left, "never below 0")
        }

        @Test
        fun `a retry spent before the main screen survives a second restart`() {
            careerOnTurn(30, used = 1)
            repeat(2) {
                process().apply {
                    restore()
                    assertEquals(5, left)
                    left--
                    assertTrue(save())
                }
            }
            assertEquals(2 to true, resumed(30).let { it.left to it.known })
        }

        @Test
        fun `a retry given back before the main screen returns to the saved count`() {
            careerOnTurn(30, used = 2)
            val budget =
                process().apply {
                    restore()
                    left++
                    assertTrue(save())
                    onTurn(30)
                }
            assertEquals(4 to true, budget.left to budget.known)
        }

        @Test
        fun `another career seen after a restore drops the old count but not the retry just spent`() {
            careerOnTurn(70, used = 5)
            assertEquals(4 to false, resumed(40, spentBefore = 1).let { it.left to it.known })
            assertEquals("", disk)
            careerOnTurn(70, used = 5)
            val givenBack =
                process().apply {
                    restore()
                    left++
                    onTurn(40)
                }
            assertEquals(5, givenBack.left, "never above a career's full count")

            careerOnTurn(30, used = 5)
            trainee = ""
            val unread =
                process().apply {
                    restore()
                    left--
                    save()
                }
            trainee = "mejiro ryan"
            unread.onTurn(35)
            assertEquals(4 to false, unread.left to unread.known)
            assertEquals("", disk)
        }

        @Test
        fun `a stop marker set before the main screen stays for this process and saves nothing`() {
            careerOnTurn(30, used = 1)
            val stopped =
                process().apply {
                    restore()
                    left = -1
                    assertTrue(save())
                    onTurn(30)
                }
            assertEquals(-1 to "", stopped.left to disk)
        }

        /** Nothing saved tells such a career from the old one, which must have ended outside the bot within a day. */
        @Test
        fun `a career started by hand with the same trainee takes over the count from the saved turn on`() {
            careerOnTurn(20, used = 5)
            assertEquals(0 to true, resumed(24).let { it.left to it.known })
        }

        @Test
        fun `a new career starts at the full count after a used-up one`() {
            careerOnTurn(70, used = 5)
            assertEquals(5 to true, process().apply { start() }.let { it.left to it.known })

            careerOnTurn(70, used = 5)
            val byHandFromTheStart =
                process().apply {
                    restore()
                    onTurn(1)
                }
            assertEquals(5 to true, byHandFromTheStart.left to byHandFromTheStart.known)

            careerOnTurn(70, used = 5)
            val byHandLater =
                process().apply {
                    restore()
                    onTurn(40)
                }
            assertEquals(5 to false, byHandLater.left to byHandLater.known, "an earlier turn is another career, whose use is unknown")
            assertFalse(process().restore(), "and its number is gone")
        }

        @Test
        fun `another trainee's career never lowers the count`() {
            careerOnTurn(30, used = 5)
            trainee = "mejiro ryan"
            assertEquals(5 to false, process().apply { restore() }.let { it.left to it.known })

            trainee = "special week"
            careerOnTurn(30, used = 5)
            trainee = ""
            val unread = process().apply { restore() }
            trainee = "mejiro ryan"
            unread.onTurn(35)
            assertEquals(5 to false, unread.left to unread.known, "the name was read later")
        }

        @Test
        fun `an update in the middle of a career leaves goal races at the full count and ordinary ones without a retry`() {
            val updated = process("URA Finale")
            assertFalse(updated.restore())
            updated.onTurn(40)
            assertEquals(3 to false, updated.left to updated.known)
            updated.left--
            assertTrue(updated.save(), "a goal retry is not blocked")
            assertFalse(process("URA Finale").restore(), "and nothing is saved that would pass for a full count")
        }

        @Test
        fun `the stop marker is never saved`() {
            careerOnTurn(30, used = 1).apply {
                left = -1
                assertTrue(save())
            }
            assertEquals("", disk)
            val restarted =
                process().apply {
                    restore()
                    onTurn(30)
                }
            assertEquals(5 to false, restarted.left to restarted.known, "no new block for goal races and no new ordinary retry")
        }

        @Test
        fun `a budget that cannot be saved is reported`() {
            val budget = careerOnTurn(30, used = 0)
            storeWorks = false
            assertFalse(budget.save())
        }

        @Test
        fun `it is attached before the first screen, checked on each turn and cleared with the career`() {
            assertTrue(source("$botDir/Racing.kt").contains("return saveRetryProgress(ownRetry = openedTryAgainItself, raceSaved = persisted, saveBudget = retryBudget::save)"))
            assertTrue(source("$botDir/Racing.kt").contains("budgetUnconfirmed = retryBudget.unconfirmed,"))
            assertTrue(source("$botDir/Racing.kt").contains("if (game.careerLaunched) return retryBudget.start()"))
            val game = source("$botDir/Game.kt")
            assertTrue(game.indexOf("?.attachCareerRetryBudget()") in 1 until game.indexOf("task.start(maxRuntimeMinutes"))
            val campaign = source("$botDir/Campaign.kt")
            assertTrue(campaign.contains("racing.retryBudget.onTurn(exactTurn)"))
            assertTrue(campaign.contains("racing.raceRetries = -1\n                    racing.retryBudget.save()"))
            assertEquals(3, Regex("Racing\\.resetCareerRetryBudget\\(game\\.myContext\\)").findAll(campaign).count(), "launch, recorded end and repeated end")
        }

        @Test
        fun `every way into a race says whether it is a goal`() {
            val racing = source("$botDir/Racing.kt")
            assertEquals(1, Regex("finaleSeason = campaign\\.date\\.bIsFinaleSeason, extraRaceIsGoal = false\\)").findAll(racing).count())
            assertTrue(racing.contains("extraRaceIsGoal = scheduledRaceIsGoal(game.scenario, exactTurn?.let { knownGoalRaceNamesForTurn(it) }, raceNames)"))
            assertTrue(racing.contains("finaleSeason = campaign.date.bIsFinaleSeason, extraRaceIsGoal = extraRaceIsGoal)"))
        }
    }

    @Nested
    @DisplayName("the wiring")
    inner class Wiring {
        private val loop = source("$botDir/Racing.kt").substringAfter("fun runRaceWithRetries(): Boolean {").substringBefore("fun finalizeRaceResults(")

        @Test
        fun `the results branch asks the rule before it leaves for Next`() {
            val branch = loop.substringAfter("ButtonNext.check(game.imageUtils, sourceBitmap = bitmap) -> {").substringBefore("return true")
            assertTrue(branch.contains("ButtonTryAgainAlt.checkDisabled(game.imageUtils, sourceBitmap = bitmap) == false"), "lit is a brightness check on the same frame")
            assertTrue(branch.contains("LabelFirstPlace.check(game.imageUtils, sourceBitmap = bitmap)"))
            assertTrue(branch.contains("ordinaryRetryRefusal() ?: \"Try Again was already pressed for this race\".takeIf { pressedBefore }"))
            assertTrue(branch.contains("MessageLog.i(TAG, \"[RACE] Not retrying this race: \$refusal. Pressing Next.\")"))
            assertTrue(loop.indexOf("campaign.tryHandleAllDialogs(") < loop.indexOf("openTryAgainFromResults(bitmap)"), "an open dialog is answered first")
            assertEquals(1, Regex("ButtonTryAgainAlt\\.click\\(").findAll(source("$botDir/Racing.kt")).count())
        }

        @Test
        fun `every race control proves the restart`() {
            for (control in listOf("Handling race prep screen...", "Clicked skip button.")) {
                assertTrue(loop.contains("$control\")\n                    noteRaceReplaying()"), control)
            }
            assertEquals(2, Regex("Dismissed the list of participants\\.\"\\)\n +noteRaceReplaying\\(\\)").findAll(loop).count())
        }

        @Test
        fun `a replay the dialog already counted is not counted again`() {
            val replaying = source("$botDir/Racing.kt").substringAfter("private fun noteRaceReplaying() {").substringBefore("\n    }\n")
            assertTrue(replaying.contains("if (retriesThisRace == 0) {\n            retriesThisRace = 1\n            raceRetries = (raceRetries - 1).coerceAtLeast(0)\n        }"))
            assertEquals(1, Regex("raceRetries = ").findAll(replaying).count())
        }

        @Test
        fun `the press saves the race record first`() {
            val press = source("$botDir/Racing.kt").substringAfter("private fun openTryAgainFromResults(").substringBefore("\n    }\n")
            assertTrue(press.contains("saveProgress = { persistActiveRaceAttemptProgress() },"))
        }

        @Test
        fun `entering a race stores whether it is a goal before its record is built`() {
            val begin = source("$botDir/Racing.kt").substringAfter("internal fun beginActiveRaceAttempt(").substringBefore("\n    }\n")
            val stored = begin.indexOf("attemptState.extraRaceIsGoal = extraRaceIsGoal\n")
            assertTrue(stored in 0 until begin.indexOf("ActiveRaceAttemptRecord("))
        }

        @Test
        fun `the bot's own dialog is judged by the ordinary rule again`() {
            val campaign = source("$botDir/Campaign.kt")
            assertTrue(campaign.contains("if (racing.openedTryAgainItself && racing.ordinaryRetryRefusal() != null) return false"))
            assertTrue(campaign.contains("raceRetriesRemaining = if (ordinaryRefusal != null) 0 else racing.raceRetries,"))
            assertTrue(campaign.substringAfter("fun markAlarmClockPolicySkipped() {").substringBefore("\n    }").contains("racing.markAlarmClockDeclined()"))
            assertTrue(source("$botDir/Racing.kt").contains("if (openedTryAgainItself && !bAlarmClockPolicySkippedThisRace && retriesThisRace > 0) raceRetries++"))
        }

        @Test
        fun `the button image tells a lit button from a grey one`() {
            fun brightness(path: String): Double {
                val image = repoFile(path).inputStream().use { FixturePng.read(it) }
                var sum = 0.0
                for (y in 0 until image.height) {
                    for (x in 0 until image.width) {
                        val rgb = image.getRGB(x, y)
                        sum += 0.299 * (rgb shr 16 and 255) + 0.587 * (rgb shr 8 and 255) + 0.114 * (rgb and 255)
                    }
                }
                return sum / (image.width * image.height) / 255
            }
            val template = brightness("android/app/src/main/assets/images/components/button/try_again_alt.png")
            val fixtures = "android/app/src/test/resources/fixtures/race_results"
            assertEquals(template, brightness("$fixtures/try_again_lit.png"), 0.02)
            assertTrue(template - brightness("$fixtures/try_again_grey.png") > 0.25, "far beyond the 0.05 tolerance of the disabled check")
        }
    }
}
