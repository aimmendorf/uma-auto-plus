package com.steve1316.uma_android_automation.bot

import com.steve1316.uma_android_automation.bot.campaigns.GrandConcert
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import java.io.File

@DisplayName("GrandConcertCycle")
class GrandConcertCycleTest {
    @Test
    fun `songs bought on the first visit after a concert count for the new cycle`() {
        // El Condor Pasa, 2026-11-04 log: after the turn-24 concert a visit on the stale turn-24 date bought two songs that the
        // old counter credited to the ended cycle, so the turn-36 concert was entered as "2 new songs" with four bought.
        val cycle = GrandConcertCycle()
        repeat(2) { cycle.noteSongBought() }
        cycle.noteTurnAdvanced(24)
        cycle.noteConcertPerformed(24)
        cycle.syncToDate(24)
        repeat(2) { cycle.noteSongBought() }
        cycle.noteDateRead()
        cycle.noteTurnAdvanced(30)
        cycle.syncToDate(30)
        cycle.noteSongBought()
        cycle.noteDateRead()
        cycle.noteTurnAdvanced(34)
        cycle.syncToDate(34)
        cycle.noteSongBought()
        assertEquals(4, cycle.songsThisCycle, "the turn-36 concert is entered with all four")
    }

    @Test
    fun `the concert turn's visit counts down to zero`() {
        val cycle = GrandConcertCycle()
        cycle.noteDateRead()
        cycle.noteTurnAdvanced(35)
        val firstVisit = cycle.visitTurn(35)
        assertEquals(36, firstVisit, "the hook runs before turn 36's date read")
        assertEquals(0, GrandConcertCycle.turnsUntilConcert(firstVisit))
        cycle.noteDateRead()
        assertEquals(36, cycle.visitTurn(36))
        assertEquals(1, GrandConcertCycle.turnsUntilConcert(35))
        assertEquals(11, GrandConcertCycle.turnsUntilConcert(37))
        assertNull(GrandConcertCycle.turnsUntilConcert(73))
    }

    @Test
    fun `only a performed concert or a date past it ends the cycle`() {
        val cycle = GrandConcertCycle()
        cycle.syncToDate(30)
        cycle.noteSongBought()
        cycle.noteTurnAdvanced(35)
        assertEquals(36, cycle.visitTurn(35))
        assertNull(cycle.syncToDate(35), "an inferred turn never resets: only the date read or the escort does")
        assertEquals(1, cycle.songsThisCycle)

        assertEquals(36, cycle.noteConcertPerformed(35), "the pending screen still shows the turn before the concert")
        assertNull(cycle.noteConcertPerformed(36), "a second escort exit for the same concert keeps the new cycle's songs")
        assertNull(cycle.syncToDate(37))
        assertEquals(37, cycle.visitTurn(36), "a performed concert proves the turn after it")

        cycle.noteSongBought()
        assertEquals(48, cycle.syncToDate(49), "an escort that never saw the concert finish is caught by the date")
        assertEquals(0, cycle.songsThisCycle)
        assertEquals(60, cycle.noteConcertPerformed(null), "an unread date falls back to the next concert")
        assertEquals(1, cycle.visitTurn(1), "an unread date stays unread")
    }

    @Test
    fun `a race day on the prep screen moves the turn on from the cycle's own estimate`() {
        // Turn 34 trains; turn 35 is a race day handled on the prep screen, so no Main screen date read happens in between.
        val withRaceListRead = GrandConcertCycle()
        withRaceListRead.noteDateRead()
        withRaceListRead.trackStep(34, { it }) { true }
        withRaceListRead.trackStep(34, { it }) {
            withRaceListRead.noteDateRead() // the race list reads turn 35 before the race runs
            true
        }
        assertEquals(36, withRaceListRead.visitTurn(35))
        assertEquals(0, GrandConcertCycle.turnsUntilConcert(withRaceListRead.visitTurn(35)))

        val withoutRead = GrandConcertCycle()
        withoutRead.noteDateRead()
        withoutRead.trackStep(34, { it }) { true }
        withoutRead.trackStep(34, { it }) { true }
        assertEquals(36, withoutRead.visitTurn(34))
    }

    @Test
    fun `nested or failed steps never move the turn twice`() {
        val cycle = GrandConcertCycle()
        cycle.noteDateRead()
        cycle.trackStep(35, { it }) {
            cycle.trackStep(35, { it }) { true } // a rest inside a training step
            true
        }
        assertEquals(36, cycle.visitTurn(35))
        cycle.noteDateRead()
        assertEquals(false, cycle.trackStep(36, { it }) { false })
        assertEquals(36, cycle.visitTurn(36), "a step that reports no move leaves the turn")
    }

    @Test
    fun `without an advanced turn the visit stays on the date read`() {
        val cycle = GrandConcertCycle()
        cycle.noteDateRead()
        assertEquals(35, cycle.visitTurn(35), "an action that did not move the turn")
        cycle.noteTurnAdvanced(35)
        cycle.noteDateRead()
        assertEquals(35, cycle.visitTurn(35), "a date read after the action shows where the turn really is")
    }

    @Test
    fun `a date read pulls a no-buy mark set one turn ahead back to the read day`() {
        // A training step that returned true without moving the turn (the Training screen never opened) labels the repeat visit on
        // the same turn one ahead; its no-buy mark then blocked the real next turn's visit.
        val cycle = GrandConcertCycle()
        cycle.noteDateRead()
        cycle.trackStep(35, { it }) { true }
        val visit = cycle.visitTurn(35)
        assertEquals(36, visit)
        cycle.noteDateRead()
        val mark = cycle.noBuyMarkAfterDateRead(visit, 35)
        assertEquals(35, mark, "the date read shows the visit ran on turn 35")
        assertEquals(mark, cycle.visitTurn(35), "the same-turn repeat stays blocked")
        cycle.trackStep(35, { it }) { true }
        assertEquals(36, cycle.visitTurn(35))
        assertTrue(cycle.visitTurn(35) != mark, "the real turn-36 visit is open")

        val read = GrandConcertCycle()
        read.noteDateRead()
        assertEquals(36, read.noBuyMarkAfterDateRead(36, 36), "a mark on the read day stays")
        assertEquals(35, read.noBuyMarkAfterDateRead(35, 36), "a mark behind the read day stays")
        assertEquals(-1, read.noBuyMarkAfterDateRead(-1, 36), "no mark stays none")
    }

    @Test
    fun `a failed date read after a concert keeps the no-buy mark on the concert floor`() {
        // The first turn after a concert is visited on the pending screen's stale date and labelled by the floor (37); a failed or low
        // read leaves that date, and pulling the mark under the floor reopened the shop on the same turn.
        for (pendingDay in listOf(35, 36)) {
            val cycle = GrandConcertCycle()
            cycle.noteConcertPerformed(pendingDay)
            val visit = cycle.visitTurn(pendingDay)
            assertEquals(37, visit)
            cycle.noteDateRead()
            val mark = cycle.noBuyMarkAfterDateRead(visit, pendingDay)
            assertEquals(37, mark, "pending day $pendingDay")
            assertEquals(mark, cycle.visitTurn(pendingDay), "pending day $pendingDay: the same-turn repeat stays blocked")
        }
    }

    @Test
    fun `the campaign drives the cycle from the escort, the turn-advancing steps and the date read`() {
        val campaign = source("android/app/src/main/java/com/steve1316/uma_android_automation/bot/campaigns/GrandConcert.kt")
        val escort = campaign.indexOf("if (runConcertEscort()) {")
        assertTrue(escort > 0)
        assertTrue(campaign.substring(escort, campaign.indexOf("return true", escort)).contains("cycle.noteConcertPerformed("))
        // Every step whose result says the turn moved marks it, also outside executeAction (infirmary, race day, mood recovery).
        for (step in listOf("checkInjury(", "handleRaceEvents(", "handleRaceEventFallback(", "recoverEnergy(", "recoverMood(", "handleRecreationDate(", "executeAction(")) {
            val body = declaration(campaign, "override fun $step")
            assertTrue(body.contains("cycle.trackStep(date.day, "), "$step does not mark the turn from the cycle's estimate")
        }
        // Infirmary and training only mark an advance when the action actually consumed the turn.
        assertTrue(declaration(campaign, "override fun checkInjury(").contains("it && bInfirmaryVisitUsedTurn"))
        assertTrue(declaration(campaign, "override fun executeAction(").contains("action == MainScreenAction.TRAIN && bLastTrainingTurnAdvanced"))
        assertTrue(declaration(campaign, "override fun handleRaceEventFallback(").contains("it.turnAdvanced"))
        assertTrue(method(campaign, "override fun updateDate(").contains("cycle.noteDateRead()"))
        val updateDate = method(campaign, "override fun updateDate(")
        val correction = updateDate.indexOf("lastNoBuyVisitDay = cycle.noBuyMarkAfterDateRead(lastNoBuyVisitDay, date.day)")
        assertTrue(correction > updateDate.indexOf("super.updateDate(isOnMainScreen)"), "the mark is corrected from the date just read")
        assertTrue(campaign.contains("Entering the concert with \${cycle.songsThisCycle} new song(s) this cycle "), "log parsers match this line")
    }

    @Test
    fun `the spend loop protects the stage songs, not a remembered song`() {
        val campaign = source("android/app/src/main/java/com/steve1316/uma_android_automation/bot/campaigns/GrandConcert.kt")
        val spend = method(campaign, "private fun spendVisit(")
        assertTrue(spend.contains("GrandConcertPolicy.nextSongCosts(list, stage, purchasedSongTitles)"))
        assertTrue(spend.contains("nextSongCosts = nextSongCosts"))
        assertFalse(spend.contains("lastSongTargetCost"), "a song from an earlier trio is gone once a technique trio shows")
        assertFalse(spend.contains("cheapestUnpurchasedInStage"), "the reserve and the preference read the same demand")
    }

    @Test
    fun `mid-visit song purchase updates cycle progress and arms the concert-turn hold`() {
        val beforeBuy =
            LessonScoreContext(
                songsLearnedThisCycle = 2,
                cycleSongTarget = 3,
                turnsUntilConcert = 0,
            )
        assertFalse(GrandConcert.shouldHoldPreConcert(beforeBuy), "2/3 songs must still buy the 3rd song on the concert turn")

        val afterBuy = GrandConcert.contextAfterSongBought(beforeBuy, songsThisCycle = 3)
        assertEquals(3, afterBuy.songsLearnedThisCycle)
        assertTrue(GrandConcert.shouldHoldPreConcert(afterBuy), "securing the 3rd song mid-visit must trigger the pre-concert hold")

        val nonConcertAfterBuy = GrandConcert.contextAfterSongBought(beforeBuy.copy(turnsUntilConcert = 4), songsThisCycle = 3)
        assertEquals(3, nonConcertAfterBuy.songsLearnedThisCycle)
        assertFalse(GrandConcert.shouldHoldPreConcert(nonConcertAfterBuy))

        val completeDrain = LessonScoreContext(careerComplete = true)
        assertEquals(completeDrain, GrandConcert.contextAfterSongBought(completeDrain, songsThisCycle = 4))
        assertFalse(GrandConcert.shouldHoldPreConcert(completeDrain))

        val campaign = source("android/app/src/main/java/com/steve1316/uma_android_automation/bot/campaigns/GrandConcert.kt")
        val spend = method(campaign, "private fun spendVisit(")
        val loopStart = spend.indexOf("while (purchases < maxPurchases)")
        val holdCheck = spend.indexOf("if (shouldHoldPreConcert(context))")
        val refresh = spend.indexOf("context = contextAfterSongBought(context, cycle.songsThisCycle)")
        assertTrue(loopStart > 0 && holdCheck > loopStart, "pre-concert hold must be re-checked on every spendVisit iteration")
        assertTrue(refresh > loopStart, "spendVisit must refresh context after cycle.noteSongBought()")
    }

    @Test
    fun `lesson shop requires a fresh exact date before opening, blocks same-turn no-buy repeats, and preserves dateChanged`() {
        val date =
            com.steve1316.uma_android_automation.types.GameDate(
                com.steve1316.uma_android_automation.types.DateYear.JUNIOR,
                com.steve1316.uma_android_automation.types.DateMonth.JANUARY,
                com.steve1316.uma_android_automation.types.DatePhase.EARLY,
            )
        val cycle = GrandConcertCycle()

        // Unobserved date on resume never opens Lessons.
        assertFalse(
            GrandConcert.shouldOpenLessonShopForDate(
                dayObserved = date.dayObserved,
                dayExact = date.lastUpdateDayExact,
                dateReadFresh = date.lastUpdateSucceeded,
                visitDay = cycle.visitTurn(date.day),
                lastNoBuyVisitDay = -1,
                visitsThisRun = 0,
            ),
        )

        // Resumed Grand Concert pre-debut countdown (remainingTurns = -1) maps to inferred Turn 12 with
        // dayObserved = true and lastUpdateDayExact = false: must NOT open and score Lessons as Turn 12.
        val preDebutDay = com.steve1316.uma_android_automation.types.GameDate.parsePreDebutDate(-1).day
        assertEquals(12, preDebutDay)
        date.applyParsedDay(preDebutDay, exact = false)
        assertTrue(date.dayObserved)
        assertFalse(date.lastUpdateDayExact)
        assertFalse(
            GrandConcert.shouldOpenLessonShopForDate(
                dayObserved = date.dayObserved,
                dayExact = date.lastUpdateDayExact,
                dateReadFresh = date.lastUpdateSucceeded,
                visitDay = cycle.visitTurn(date.day),
                lastNoBuyVisitDay = -1,
                visitsThisRun = 0,
            ),
            "inferred GC pre-debut Turn 12 (lastUpdateDayExact=false) must not open Lessons",
        )

        // Exact resumed Turn 16 date read: pre-hook date change is preserved even when bHasUpdatedStats is already true
        // (e.g. after handling an already-open Details dialog before handleMainScreen).
        val resumedDate =
            com.steve1316.uma_android_automation.types.GameDate(
                com.steve1316.uma_android_automation.types.DateYear.JUNIOR,
                com.steve1316.uma_android_automation.types.DateMonth.JANUARY,
                com.steve1316.uma_android_automation.types.DatePhase.EARLY,
            )
        val dayBeforeHook = resumedDate.day
        val observedBeforeHook = resumedDate.dayObserved
        resumedDate.applyParsedDay(16, exact = true)
        assertTrue(
            preHookObservedDateChange(dayBeforeHook, observedBeforeHook, resumedDate.day, resumedDate.dayObserved),
            "early updateDate inside onBeforeMainScreenUpdate must preserve dateChanged for handleMainScreen",
        )
        assertTrue(
            GrandConcert.shouldOpenLessonShopForDate(
                dayObserved = resumedDate.dayObserved,
                dayExact = resumedDate.lastUpdateDayExact,
                dateReadFresh = resumedDate.lastUpdateSucceeded,
                visitDay = cycle.visitTurn(resumedDate.day),
                lastNoBuyVisitDay = -1,
                visitsThisRun = 0,
            ),
            "once exact turn 16 is read, the first visit on turn 16 opens normally",
        )
        assertFalse(
            GrandConcert.shouldOpenLessonShopForDate(
                dayObserved = resumedDate.dayObserved,
                dayExact = resumedDate.lastUpdateDayExact,
                dateReadFresh = resumedDate.lastUpdateSucceeded,
                visitDay = cycle.visitTurn(resumedDate.day),
                lastNoBuyVisitDay = 16,
                visitsThisRun = 1,
            ),
            "a second tick on turn 16 after a no-buy visit must not reopen the shop",
        )
        // A real purchase resets lastNoBuyVisitDay = -1 so the restock can be inspected on the same turn.
        assertTrue(
            GrandConcert.shouldOpenLessonShopForDate(
                dayObserved = resumedDate.dayObserved,
                dayExact = resumedDate.lastUpdateDayExact,
                dateReadFresh = resumedDate.lastUpdateSucceeded,
                visitDay = cycle.visitTurn(resumedDate.day),
                lastNoBuyVisitDay = -1,
                visitsThisRun = 1,
            ),
        )

        // Exact date whose freshness flag was cleared (for example continue_career or lobby re-entry
        // before OCR succeeds) must NOT open Lessons even though dayObserved and dayExact remain true.
        assertFalse(
            GrandConcert.shouldOpenLessonShopForDate(
                dayObserved = true,
                dayExact = true,
                dateReadFresh = false,
                visitDay = 16,
                lastNoBuyVisitDay = -1,
                visitsThisRun = 1,
            ),
            "dayObserved=true and dayExact=true with dateReadFresh=false must stay closed",
        )

        // Failed OCR read or in-process continue_career invalidates freshness (lastUpdateSucceeded = false):
        // must force a fresh read and refuse to open on a stale date if that read fails.
        resumedDate.applyParsedDay(null)
        assertTrue(resumedDate.dayObserved)
        assertFalse(resumedDate.lastUpdateSucceeded)
        assertFalse(
            GrandConcert.shouldOpenLessonShopForDate(
                dayObserved = resumedDate.dayObserved,
                dayExact = resumedDate.lastUpdateDayExact,
                dateReadFresh = resumedDate.lastUpdateSucceeded,
                visitDay = cycle.visitTurn(resumedDate.day),
                lastNoBuyVisitDay = -1,
                visitsThisRun = 1,
            ),
            "stale date after OCR failure or continue_career recovery must not open Lessons",
        )
        assertFalse(
            GrandConcert.shouldOpenLessonShopForDate(
                dayObserved = true,
                dayExact = true,
                dateReadFresh = true,
                visitDay = 17,
                lastNoBuyVisitDay = 16,
                visitsThisRun = 120,
                maxVisits = 120,
            ),
            "per-run visit cap stays enforced",
        )

        val gcSrc = source("android/app/src/main/java/com/steve1316/uma_android_automation/bot/campaigns/GrandConcert.kt")
        val hook = method(gcSrc, "override fun onBeforeMainScreenUpdate()")
        val readDateIdx = hook.indexOf("if (!bHasCheckedDateThisTurn || !date.dayObserved || !date.lastUpdateSucceeded || cycle.hasPendingAdvance()) {\n            if (updateDate(isOnMainScreen = true)) {\n                pendingPreUpdateDateChange = true\n            }")
        val gateIdx = hook.indexOf("!shouldOpenLessonShopForDate(")
        val openIdx = hook.indexOf("lessonVisitsThisRun++")
        assertTrue(readDateIdx in 0 until gateIdx && gateIdx < openIdx, "onBeforeMainScreenUpdate must refresh on every new turn (!bHasCheckedDateThisTurn) or stale/unobserved date before opening")
        assertTrue(
            method(gcSrc, "override fun onCareerReenteredFromLobby()").contains("lastNoBuyVisitDay = -1"),
            "GrandConcert must clear lastNoBuyVisitDay on lobby re-entry or game reopen",
        )

        val campaignSrc = source("android/app/src/main/java/com/steve1316/uma_android_automation/bot/Campaign.kt")
        val continueBlock = campaignSrc.substringAfter("\"continue_career\" -> {").substringBefore("else -> {")
        assertTrue(
            continueBlock.contains("bHasCheckedDateThisTurn = false") &&
                continueBlock.contains("date.lastUpdateSucceeded = false") &&
                continueBlock.contains("onCareerReenteredFromLobby()"),
        )
        val lobbyReentryBlock =
            campaignSrc
                .substringAfter("val result = navigator.navigate(reuseLastLaunchSetup = true, resumeInProgressCareer = true)")
                .substringBefore("if (result.reasonKey == \"CAREER_SLOT_EMPTY_MID_RUN\")")
        assertTrue(
            lobbyReentryBlock.contains("bHasCheckedDateThisTurn = false") &&
                lobbyReentryBlock.contains("date.lastUpdateSucceeded = false") &&
                lobbyReentryBlock.contains("onCareerReenteredFromLobby()"),
            "navigator lobby re-entry must invalidate date flags and clear same-turn scenario marks",
        )
        val mainScreen = campaignSrc.substringAfter("open fun handleMainScreen(): Boolean {").substringBefore("val newTurn =")
        assertTrue(mainScreen.contains("preHookObservedDateChange(") && mainScreen.contains("val effectiveDateChanged = dateChanged || preHookChanged"))
    }

    @Test
    fun `grand concert pre-debut tracker advances turns 1 to 12 across inferred reads and hands off cleanly to exact turn 13`() {
        val tracker = GrandConcertPreDebutTracker()
        val cycle = GrandConcertCycle(onStepMoved = { tracker.noteStepAdvanced() })
        val date =
            com.steve1316.uma_android_automation.types.GameDate(
                com.steve1316.uma_android_automation.types.DateYear.JUNIOR,
                com.steve1316.uma_android_automation.types.DateMonth.JANUARY,
                com.steve1316.uma_android_automation.types.DatePhase.EARLY,
            )

        fun simulatePreDebutFallbackRead(): Boolean {
            val prevDay = date.day
            val prevObserved = date.dayObserved
            val fallbackDay = com.steve1316.uma_android_automation.types.GameDate.parsePreDebutDate(-1).day
            val resolvedDay = tracker.resolveParsedDay(fallbackDay, exact = false)
            date.applyParsedDay(resolvedDay, exact = false)
            val superChanged = date.day != prevDay
            return tracker.onDateRead(date, prevDay, prevObserved, superChanged)
        }

        // Turn 1: initial read inside onBeforeMainScreenUpdate, then second read inside handleMainScreen without advancing.
        assertTrue(simulatePreDebutFallbackRead(), "first pre-debut read must signal dateChanged")
        assertEquals(1, date.day)
        assertTrue(date.bIsPreDebut)
        assertTrue(date.dayObserved)
        assertFalse(date.lastUpdateDayExact)
        assertTrue(tracker.active)

        assertFalse(simulatePreDebutFallbackRead(), "same-turn re-read without a step must not advance or bounce to day 12")
        assertEquals(1, date.day)
        assertFalse(
            GrandConcert.shouldOpenLessonShopForDate(
                dayObserved = date.dayObserved,
                dayExact = date.lastUpdateDayExact,
                dateReadFresh = date.lastUpdateSucceeded,
                visitDay = cycle.visitTurn(date.day),
                lastNoBuyVisitDay = -1,
                visitsThisRun = 0,
            ),
            "tracked pre-debut turns keep lastUpdateDayExact = false so Lessons stays closed",
        )

        // Failed-OK infirmary or failed-open training step does NOT advance the internal turn.
        cycle.trackStep(date.day, { it && false }) { true }
        assertFalse(simulatePreDebutFallbackRead(), "failed-OK infirmary / failed-open training must not advance turn")
        assertEquals(1, date.day)

        // Nested turn-moving step on turn 1 advances only once; a failed OCR read followed by another
        // advancing step keeps both pending advances so turn 1 jumps directly to turn 3 on the next good read.
        cycle.trackStep(date.day, { it }) {
            cycle.trackStep(date.day, { it }) { true }
            true
        }
        val beforeFailedDay = date.day
        val beforeFailedObserved = date.dayObserved
        date.applyParsedDay(null)
        assertFalse(tracker.onDateRead(date, beforeFailedDay, beforeFailedObserved, superChanged = false))
        assertEquals(1, date.day)

        cycle.trackStep(date.day, { it }) { true }
        assertTrue(simulatePreDebutFallbackRead(), "next successful pre-debut read after two advances across a failed OCR must advance to turn 3")
        assertEquals(3, date.day)
        assertTrue(date.bIsPreDebut)

        // Advance through turns 4..12 while HUD still reports inexact Pre-Debut: bIsPreDebut stays true until an exact date read.
        for (expectedTurn in 4..12) {
            cycle.trackStep(date.day, { it }) { true }
            assertTrue(simulatePreDebutFallbackRead(), "expected dateChanged on turn $expectedTurn")
            assertEquals(expectedTurn, date.day)
            assertTrue(date.bIsPreDebut, "inexact pre-debut read must stay in pre-debut until an exact date read")
            assertFalse(date.lastUpdateDayExact)
        }

        // Exact Turn 13 (Junior Year Early Jul) deactivates the pre-debut tracker cleanly.
        val prevDay12 = date.day
        val prevObs12 = date.dayObserved
        val resolved13 = tracker.resolveParsedDay(13, exact = true)
        date.applyParsedDay(resolved13, exact = true)
        assertTrue(tracker.onDateRead(date, prevDay12, prevObs12, superChanged = true))
        assertFalse(tracker.active)
        assertEquals(13, date.day)
        assertTrue(date.lastUpdateDayExact)
        assertFalse(date.bIsPreDebut)

        // Resumed pre-debut career (freshCareer = false): never fabricates turn 1..N in GameDate,
        // keeps fallback day 12 with lastUpdateDayExact = false, and still signals dateChanged once per step.
        val resumedTracker = GrandConcertPreDebutTracker(freshCareer = false)
        val resumedCycle = GrandConcertCycle(onStepMoved = { resumedTracker.noteStepAdvanced() })
        val resumedDate =
            com.steve1316.uma_android_automation.types.GameDate(
                com.steve1316.uma_android_automation.types.DateYear.JUNIOR,
                com.steve1316.uma_android_automation.types.DateMonth.JANUARY,
                com.steve1316.uma_android_automation.types.DatePhase.EARLY,
            )
        fun readResumedPreDebut(): Boolean {
            val prevDay = resumedDate.day
            val prevObserved = resumedDate.dayObserved
            val resolved = resumedTracker.resolveParsedDay(12, exact = false)
            resumedDate.applyParsedDay(resolved, exact = false)
            return resumedTracker.onDateRead(resumedDate, prevDay, prevObserved, resumedDate.day != prevDay)
        }
        assertTrue(readResumedPreDebut(), "first resumed pre-debut read signals dateChanged")
        assertEquals(12, resumedDate.day, "resumed pre-debut must not fabricate turn 1")
        assertFalse(resumedDate.lastUpdateDayExact)
        assertFalse(readResumedPreDebut(), "same-turn re-read on resumed pre-debut stays unchanged")
        resumedCycle.trackStep(resumedDate.day, { it }) { true }
        // Simulate the real two-read sequence on Turn 2 of a resumed pre-debut career:
        // onBeforeMainScreenUpdate() reads first (consuming pendingAdvances and setting pendingPreUpdateDateChange),
        // then handleMainScreen() reads a second time on the same turn where date.day stayed 12.
        val hookChanged = readResumedPreDebut()
        assertTrue(hookChanged, "pre-hook read on resumed pre-debut turn 2 must return true")
        val preHookByDay =
            com.steve1316.uma_android_automation.bot.preHookObservedDateChange(
                dayBefore = 12,
                observedBefore = true,
                dayAfter = resumedDate.day,
                observedAfter = resumedDate.dayObserved,
            )
        assertFalse(preHookByDay, "date.day stays 12 on resumed pre-debut, so day comparison alone misses the advance")
        val pendingPreHookChange = hookChanged || preHookByDay
        val mainScreenChanged = readResumedPreDebut()
        assertFalse(mainScreenChanged, "second read inside handleMainScreen sees pendingAdvances already consumed")
        assertTrue(mainScreenChanged || pendingPreHookChange, "combining hook return keeps newTurn=true for stat refresh")
        assertEquals(12, resumedDate.day, "resumed pre-debut keeps honest fallback day 12")
        assertFalse(readResumedPreDebut(), "following re-read without step does not double-refresh")

        val gcSrc = source("android/app/src/main/java/com/steve1316/uma_android_automation/bot/campaigns/GrandConcert.kt")
        assertTrue(gcSrc.contains("GrandConcertPreDebutTracker(isFreshCareer = { game.careerLaunched })"))
        assertTrue(gcSrc.contains("override fun resolveParsedDateDay(parsedDay: Int, exact: Boolean): Int = preDebutTracker.resolveParsedDay(parsedDay, exact)"))
        assertTrue(method(gcSrc, "override fun updateDate(").contains("preDebutTracker.onDateRead(date, prevDay, prevObserved, superChanged)"))
        assertTrue(gcSrc.contains("GrandConcertCycle(onStepMoved = { preDebutTracker.noteStepAdvanced(); invalidateDateAfterTurnAdvance() })"))
        assertTrue(method(gcSrc, "override fun grandConcertPointContext(").contains("if (!date.dayObserved) return null"))
        val campaignSrc = source("android/app/src/main/java/com/steve1316/uma_android_automation/bot/Campaign.kt")
        val stopAtDateFn = campaignSrc.substringAfter("open fun checkStopAtDate(").substringBefore("private var turnsWithPersistentNegativeStatus")
        assertTrue(
            stopAtDateFn.contains("shouldDeferStopAtDateForInexactPreDebut(date.day, date.lastUpdateDayExact, isInexactPreDebutTurnReliableForStop())"),
            "checkStopAtDate must defer inexact pre-debut reads only when the scenario does not track fresh pre-debut turns",
        )
        assertTrue(
            gcSrc.contains("override fun isInexactPreDebutTurnReliableForStop(): Boolean = preDebutTracker.isFreshTrackedTurn()"),
            "GrandConcert must report fresh tracked pre-debut turns as reliable for Stop at Date",
        )
        val strategyBranch = campaignSrc.substringAfter("\"strategy\" -> {").substringBefore("\"insufficient_fans\" ->")
        assertFalse(strategyBranch.contains("date.day == 1"), "strategy dialog must check !date.dayObserved instead of date.day == 1")
    }

    @Test
    fun `races and concerts invalidate stale exact date flags so lessons read the new turn first`() {
        val date =
            com.steve1316.uma_android_automation.types.GameDate(
                com.steve1316.uma_android_automation.types.DateYear.JUNIOR,
                com.steve1316.uma_android_automation.types.DateMonth.JUNE,
                com.steve1316.uma_android_automation.types.DatePhase.LATE,
            )
        // Debut race day read exact Turn 12 on the mandatory race prep screen.
        assertTrue(date.applyParsedDay(12, exact = true))
        assertTrue(date.dayObserved && date.lastUpdateSucceeded && date.lastUpdateDayExact)

        // After the debut race finishes, stale Turn 12 flags must be cleared before the next main-screen Lessons check.
        date.lastUpdateSucceeded = false
        date.lastUpdateDayExact = false
        assertFalse(
            GrandConcert.shouldOpenLessonShopForDate(
                dayObserved = date.dayObserved,
                dayExact = date.lastUpdateDayExact,
                dateReadFresh = date.lastUpdateSucceeded,
                visitDay = date.day,
                lastNoBuyVisitDay = -1,
                visitsThisRun = 0,
            ),
            "post-race stale Turn 12 flags must never let Lessons open before a fresh Turn 13 read",
        )
        // Once the main screen reads exact Turn 13, Lessons may open on Turn 13 (not Turn 12).
        assertTrue(date.applyParsedDay(13, exact = true))
        assertTrue(
            GrandConcert.shouldOpenLessonShopForDate(
                dayObserved = date.dayObserved,
                dayExact = date.lastUpdateDayExact,
                dateReadFresh = date.lastUpdateSucceeded,
                visitDay = date.day,
                lastNoBuyVisitDay = -1,
                visitsThisRun = 0,
            ),
        )

        val campaignSrc = source("android/app/src/main/java/com/steve1316/uma_android_automation/bot/Campaign.kt")
        val invalidateHelper = method(campaignSrc, "protected fun invalidateDateAfterTurnAdvance(")
        assertTrue(invalidateHelper.contains("bHasCheckedDateThisTurn = false"))
        assertTrue(invalidateHelper.contains("date.lastUpdateSucceeded = false"))
        assertTrue(invalidateHelper.contains("date.lastUpdateDayExact = false"))
        val mandatoryRaceBranch = campaignSrc.substringAfter("else if (checkMandatoryRacePrepScreen()) {").substringBefore("else if (checkRacingScreen()) {")
        assertTrue(
            mandatoryRaceBranch.contains("invalidateDateAfterTurnAdvance()"),
            "mandatory/debut race prep must invalidate stale race-day date flags after the race runs",
        )
        val standaloneRaceBranch = campaignSrc.substringAfter("else if (checkRacingScreen()) {").substringBefore("else if (checkEndScreen()) {")
        assertTrue(
            standaloneRaceBranch.contains("invalidateDateAfterTurnAdvance()"),
            "standalone race screen must invalidate stale date flags after the race runs",
        )
        val gcSrc = source("android/app/src/main/java/com/steve1316/uma_android_automation/bot/campaigns/GrandConcert.kt")
        val concertEscortBranch = gcSrc.substringAfter("if (runConcertEscort()) {").substringBefore("if (concertEscortAttempts < MAX_CONCERT_ESCORT_ATTEMPTS)")
        assertTrue(
            concertEscortBranch.contains("invalidateDateAfterTurnAdvance()"),
            "finishing a Grand Concert escort must invalidate stale date flags before the next Lessons gate",
        )
    }

    @Test
    fun `lesson visit count and same-turn no-buy guard survive stop-start resume and clear on fresh careers`() {
        val now = 1_700_000_000_000L
        val encoded = GrandConcert.encodeLessonVisitState(visits = 5, lastNoBuyVisitDay = 16, savedAtMs = now, trainee = "Oguri Cap")

        // Resuming on turn 16 restores visits=5 and lastNoBuyVisitDay=16, blocking a duplicate turn-16 visit.
        val restoredTurn16 =
            GrandConcert.restoreLessonVisitStateForResume(
                raw = encoded,
                freshCareer = false,
                currentTrainee = "Oguri Cap",
                observedDay = 16,
                nowMs = now + 180_000L,
            )
        assertEquals(5, restoredTurn16?.visits)
        assertEquals(16, restoredTurn16?.lastNoBuyVisitDay)
        assertFalse(
            GrandConcert.shouldOpenLessonShopForDate(
                dayObserved = true,
                dayExact = true,
                dateReadFresh = true,
                visitDay = 16,
                lastNoBuyVisitDay = restoredTurn16!!.lastNoBuyVisitDay,
                visitsThisRun = restoredTurn16.visits,
            ),
            "turn 16 must not open Lessons a second time after Stop/Start",
        )
        // Advancing to turn 17 opens visit 6/120 rather than restarting at 1/120.
        assertTrue(
            GrandConcert.shouldOpenLessonShopForDate(
                dayObserved = true,
                dayExact = true,
                dateReadFresh = true,
                visitDay = 17,
                lastNoBuyVisitDay = restoredTurn16.lastNoBuyVisitDay,
                visitsThisRun = restoredTurn16.visits,
            ),
        )

        // Fresh launched career, different trainee, backward manual career turn, or expired state must not restore.
        assertEquals(
            null,
            GrandConcert.restoreLessonVisitStateForResume(encoded, freshCareer = true, currentTrainee = "Oguri Cap", observedDay = 16, nowMs = now + 10_000L),
        )
        assertEquals(
            null,
            GrandConcert.restoreLessonVisitStateForResume(encoded, freshCareer = false, currentTrainee = "Gold Ship", observedDay = 16, nowMs = now + 10_000L),
        )
        assertEquals(
            null,
            GrandConcert.restoreLessonVisitStateForResume(encoded, freshCareer = false, currentTrainee = "Oguri Cap", observedDay = 13, nowMs = now + 10_000L),
        )
        assertEquals(
            null,
            GrandConcert.restoreLessonVisitStateForResume(
                encoded,
                freshCareer = false,
                currentTrainee = "Oguri Cap",
                observedDay = 16,
                nowMs = now + GrandConcert.LESSON_VISIT_STATE_MAX_AGE_MS + 1L,
            ),
        )
        // Backward-turn clearing still fires after a lesson purchase cleared lastNoBuyVisitDay to -1.
        val afterPurchaseTurn50 =
            GrandConcert.encodeLessonVisitState(
                visits = 12,
                lastNoBuyVisitDay = -1,
                savedAtMs = now,
                trainee = "Oguri Cap",
                lastVisitDay = 50,
            )
        assertEquals(
            null,
            GrandConcert.restoreLessonVisitStateForResume(
                raw = afterPurchaseTurn50,
                freshCareer = false,
                currentTrainee = "Oguri Cap",
                observedDay = 13,
                nowMs = now + 10_000L,
            ),
            "backward turn after a purchase must drop persisted state instead of inheriting visit count",
        )
        // Pre-restore lobby re-entry clears only lastNoBuyVisitDay while keeping visits, lastVisitDay, and trainee.
        val lobbyUpdated = GrandConcert.clearNoBuyDayInPersistedLessonVisitState(encoded, nowMs = now + 5_000L)
        val parsedLobby = GrandConcert.parseLessonVisitState(lobbyUpdated, nowMs = now + 5_000L)
        assertEquals(5, parsedLobby?.visits)
        assertEquals(-1, parsedLobby?.lastNoBuyVisitDay)
        assertEquals(16, parsedLobby?.lastVisitDay)
        assertEquals("Oguri Cap", parsedLobby?.trainee)
        // Deferred trainee mismatch re-validation fires once trainee.name is populated later in the turn.
        assertTrue(GrandConcert.shouldClearRestoredLessonVisitForTrainee("Oguri Cap", "Gold Ship"))
        assertFalse(GrandConcert.shouldClearRestoredLessonVisitForTrainee("Oguri Cap", "oguri cap"))
        assertFalse(GrandConcert.shouldClearRestoredLessonVisitForTrainee("Oguri Cap", ""))

        val gcSrc = source("android/app/src/main/java/com/steve1316/uma_android_automation/bot/campaigns/GrandConcert.kt")
        val hookBody = method(gcSrc, "override fun onBeforeMainScreenUpdate(")
        assertTrue(hookBody.contains("restoreLessonVisitStateIfNeeded()"))
        assertTrue(hookBody.indexOf("restoreLessonVisitStateIfNeeded()") < hookBody.indexOf("shouldOpenLessonShopForDate("))
        assertTrue(hookBody.contains("persistLessonVisitState()"))
        assertTrue(method(gcSrc, "override fun onAfterTurnStartUpdates(").contains("validateRestoredLessonVisitTrainee()"))
        assertTrue(method(gcSrc, "override fun onCareerReenteredFromLobby(").contains("clearNoBuyDayInPersistedLessonVisitState("))
        val startModuleSrc = source("android/app/src/main/java/com/steve1316/uma_android_automation/StartModule.kt")
        assertTrue(method(startModuleSrc, "internal fun clearPriorCareerInFlightState(").contains("GrandConcert.clearPersistedLessonVisitState(context)"))
        val gameSrc = source("android/app/src/main/java/com/steve1316/uma_android_automation/bot/Game.kt")
        assertTrue(gameSrc.contains("(task as? GrandConcert)?.resetLessonVisitStateForFreshCareer()"))
        val campaignSrc = source("android/app/src/main/java/com/steve1316/uma_android_automation/bot/Campaign.kt")
        assertTrue(campaignSrc.contains("GrandConcert.clearPersistedLessonVisitState(game.myContext)"))
    }

    @Test
    fun `failed second date read after fresh grand concert pre-hook read still fires stop at date and stop before finals`() {
        val date =
            com.steve1316.uma_android_automation.types.GameDate(
                com.steve1316.uma_android_automation.types.DateYear.SENIOR,
                com.steve1316.uma_android_automation.types.DateMonth.DECEMBER,
                com.steve1316.uma_android_automation.types.DatePhase.LATE,
            )
        // Pre-hook read succeeds on turn 72 (exact).
        assertTrue(date.applyParsedDay(72, exact = true))
        val preHookFresh = date.lastUpdateSucceeded
        val preHookExact = date.lastUpdateDayExact
        assertTrue(preHookFresh && preHookExact)

        // Follow-up read inside handleMainScreen() fails OCR: without preserveFreshPreHookDateRead, both stops would skip.
        assertFalse(date.applyParsedDay(null, exact = false))
        assertFalse(date.lastUpdateSucceeded)
        assertFalse(com.steve1316.uma_android_automation.bot.shouldStopBeforeFinals(date.day, initialTurn = 1, dateReadFresh = date.lastUpdateSucceeded))
        assertFalse(com.steve1316.uma_android_automation.bot.shouldStopAtDate(date.day, targetDay = 72, initialTurn = 1, dateReadFresh = date.lastUpdateSucceeded))

        // Preserving the same-turn pre-hook freshness restores both flags so configured stops still fire.
        com.steve1316.uma_android_automation.bot.preserveFreshPreHookDateRead(date, preHookFresh, preHookExact)
        assertTrue(date.lastUpdateSucceeded)
        assertTrue(date.lastUpdateDayExact)
        assertTrue(com.steve1316.uma_android_automation.bot.shouldStopBeforeFinals(date.day, initialTurn = 1, dateReadFresh = date.lastUpdateSucceeded))
        assertTrue(com.steve1316.uma_android_automation.bot.shouldStopAtDate(date.day, targetDay = 72, initialTurn = 1, dateReadFresh = date.lastUpdateSucceeded))

        // Without a fresh pre-hook read, a failed main-screen read stays stale and does not trigger stops.
        assertFalse(date.applyParsedDay(null, exact = false))
        com.steve1316.uma_android_automation.bot.preserveFreshPreHookDateRead(date, preHookFresh = false, preHookDayExact = true)
        assertFalse(date.lastUpdateSucceeded)
        assertFalse(date.lastUpdateDayExact)

        val campaignSrc = source("android/app/src/main/java/com/steve1316/uma_android_automation/bot/Campaign.kt")
        val handleMain = method(campaignSrc, "open fun handleMainScreen(")
        assertTrue(handleMain.contains("bPreHookDateReadFresh = false"))
        assertTrue(handleMain.contains("preserveFreshPreHookDateRead(date, preHookFresh, preHookDayExact, preHookDay)"))
        val gcSrc = source("android/app/src/main/java/com/steve1316/uma_android_automation/bot/campaigns/GrandConcert.kt")
        assertTrue(method(gcSrc, "override fun onBeforeMainScreenUpdate(").contains("bPreHookDateReadFresh = true"))
    }

    @Test
    fun `exact pre-hook date read skips redundant follow-up updateDate and preserves pre-hook date before watchSameTurn`() {
        assertTrue(com.steve1316.uma_android_automation.bot.shouldSkipFollowUpDateRead(preHookFresh = true, preHookDayExact = true, dayObserved = true))
        assertFalse(com.steve1316.uma_android_automation.bot.shouldSkipFollowUpDateRead(preHookFresh = true, preHookDayExact = false, dayObserved = true))
        assertFalse(com.steve1316.uma_android_automation.bot.shouldSkipFollowUpDateRead(preHookFresh = false, preHookDayExact = true, dayObserved = true))
        assertFalse(com.steve1316.uma_android_automation.bot.shouldSkipFollowUpDateRead(preHookFresh = true, preHookDayExact = true, dayObserved = false))

        // Turn 74 pre-hook exact read followed by a Lessons visit keeps lastLessonVisitDay = 74 when the
        // redundant follow-up read is skipped instead of letting a flaky inexact 73 clear the guard.
        val cycle = GrandConcertCycle()
        val date =
            com.steve1316.uma_android_automation.types.GameDate(
                com.steve1316.uma_android_automation.types.DateYear.SENIOR,
                com.steve1316.uma_android_automation.types.DateMonth.DECEMBER,
                com.steve1316.uma_android_automation.types.DatePhase.LATE,
            )
        assertTrue(date.applyParsedDay(74, exact = true))
        cycle.noteDateRead()
        val visitedDay = 74
        assertEquals(74, cycle.noBuyMarkAfterDateRead(visitedDay, date.day))
        assertEquals(73, cycle.noBuyMarkAfterDateRead(visitedDay, 73), "a flaky inexact 73 read would have clamped Turn 74's visit guard down to 73")
        assertTrue(com.steve1316.uma_android_automation.bot.shouldSkipFollowUpDateRead(true, date.lastUpdateDayExact, date.dayObserved))

        val campaignSrc = source("android/app/src/main/java/com/steve1316/uma_android_automation/bot/Campaign.kt")
        val handleMain = method(campaignSrc, "open fun handleMainScreen(")
        val preserveIdx = handleMain.indexOf("preserveFreshPreHookDateRead(date, preHookFresh, preHookDayExact, preHookDay)")
        val watchIdx = handleMain.indexOf("if (watchSameTurn(sourceBitmap)) return true")
        assertTrue(preserveIdx in 1 until watchIdx, "pre-hook date freshness must be restored before watchSameTurn can return early")
        assertTrue(handleMain.contains("shouldSkipFollowUpDateRead(preHookFresh, preHookDayExact, date.dayObserved)"))
    }

    @Test
    fun `lessons waits for the turn date read and opens at most once per game turn even after a buy or same-turn date read`() {
        val gcSrc = source("android/app/src/main/java/com/steve1316/uma_android_automation/bot/campaigns/GrandConcert.kt")
        val hook = method(gcSrc, "override fun onBeforeMainScreenUpdate()")
        val spendIdx = hook.indexOf("spendVisit(")
        assertTrue(spendIdx > 0)
        val afterSpend = hook.substring(spendIdx)
        assertFalse(
            afterSpend.contains("outcome.purchases > outcome.gateAdvances"),
            "a completed shop visit must close the turn even after a real purchase instead of reopening on the same turn",
        )
        assertTrue(
            afterSpend.contains("lastNoBuyVisitDay = visitDay") && afterSpend.contains("lastLessonVisitDay = visitDay"),
            "every completed visit must record both same-turn guards before persisting",
        )
        assertTrue(
            gcSrc.contains("GrandConcertCycle(onStepMoved = { preDebutTracker.noteStepAdvanced(); invalidateDateAfterTurnAdvance() })"),
            "every turn-advancing step in GrandConcert must invalidate stale date flags immediately",
        )
        assertTrue(
            hook.contains("cycle.hasPendingAdvance()"),
            "onBeforeMainScreenUpdate must refresh the date and gate opening whenever a turn advance is pending",
        )

        val date =
            com.steve1316.uma_android_automation.types.GameDate(
                com.steve1316.uma_android_automation.types.DateYear.JUNIOR,
                com.steve1316.uma_android_automation.types.DateMonth.DECEMBER,
                com.steve1316.uma_android_automation.types.DatePhase.LATE,
            )
        var dateInvalidated = false
        val cycle = GrandConcertCycle(onStepMoved = { dateInvalidated = true })

        // Turn 24 finishes its concert; before Turn 25's date read lands, date.day is still 24 while cycle.visitTurn(24) is 25.
        assertTrue(date.applyParsedDay(24, exact = true))
        cycle.noteDateRead()
        cycle.noteConcertPerformed(24)
        assertEquals(25, cycle.visitTurn(date.day))
        assertFalse(
            GrandConcert.shouldOpenLessonShopForDate(
                dayObserved = date.dayObserved,
                dayExact = date.lastUpdateDayExact,
                dateReadFresh = date.lastUpdateSucceeded,
                visitDay = cycle.visitTurn(date.day),
                lastNoBuyVisitDay = -1,
                visitsThisRun = 9,
                lastVisitedDay = -1,
                observedDay = date.day,
                pendingTurnAdvance = cycle.hasPendingAdvance(),
            ),
            "Lessons must wait for Turn 25's date read instead of opening on stale Turn 24 labelled as Turn 25",
        )

        // Exact Turn 25 date read lands: Visit 10 opens on Turn 25.
        assertTrue(date.applyParsedDay(25, exact = true))
        cycle.noteDateRead()
        val firstVisitDay = cycle.visitTurn(date.day)
        assertEquals(25, firstVisitDay)
        assertTrue(
            GrandConcert.shouldOpenLessonShopForDate(
                dayObserved = date.dayObserved,
                dayExact = date.lastUpdateDayExact,
                dateReadFresh = date.lastUpdateSucceeded,
                visitDay = firstVisitDay,
                lastNoBuyVisitDay = -1,
                visitsThisRun = 9,
                lastVisitedDay = -1,
                observedDay = date.day,
                pendingTurnAdvance = cycle.hasPendingAdvance(),
            ),
            "once Turn 25's exact date read lands, Visit 10 opens on Turn 25",
        )

        // Visit 10 completes (even after buying a lesson) -> records Turn 25 as visited.
        // Then handleMainScreen reads Turn 25 again and a mid-turn dialog (Fans/Aptitudes) re-enters the hook on Turn 25:
        // Visit 11 MUST NOT open on Turn 25.
        var lastNoBuy = firstVisitDay
        var lastVisited = firstVisitDay
        assertTrue(date.applyParsedDay(25, exact = true))
        cycle.noteDateRead()
        lastNoBuy = cycle.noBuyMarkAfterDateRead(lastNoBuy, date.day)
        lastVisited = cycle.noBuyMarkAfterDateRead(lastVisited, date.day)
        assertFalse(
            GrandConcert.shouldOpenLessonShopForDate(
                dayObserved = date.dayObserved,
                dayExact = date.lastUpdateDayExact,
                dateReadFresh = date.lastUpdateSucceeded,
                visitDay = cycle.visitTurn(date.day),
                lastNoBuyVisitDay = lastNoBuy,
                visitsThisRun = 10,
                lastVisitedDay = lastVisited,
                observedDay = date.day,
                pendingTurnAdvance = cycle.hasPendingAdvance(),
            ),
            "after Visit 10 and the follow-up Turn 25 date read, no second visit may open on Turn 25",
        )

        // Even if lastNoBuy was cleared by lobby re-entry on Turn 25, lastVisitedDay still blocks a duplicate Turn 25 visit.
        assertFalse(
            GrandConcert.shouldOpenLessonShopForDate(
                dayObserved = date.dayObserved,
                dayExact = date.lastUpdateDayExact,
                dateReadFresh = date.lastUpdateSucceeded,
                visitDay = cycle.visitTurn(date.day),
                lastNoBuyVisitDay = -1,
                visitsThisRun = 10,
                lastVisitedDay = lastVisited,
                observedDay = date.day,
                pendingTurnAdvance = cycle.hasPendingAdvance(),
            ),
            "lastVisitedDay must block a second visit on Turn 25 even if lastNoBuyVisitDay is -1",
        )

        // Turn 74 step reports an advance, so cycle.visitTurn(74) would guess 75 while date.day is 74:
        // pendingTurnAdvance blocks opening before the fresh read, and once OCR reads Turn 74, visitDay stays 74 (never 75).
        assertTrue(date.applyParsedDay(74, exact = true))
        cycle.noteDateRead()
        cycle.trackStep(date.day, { it }) { true }
        assertTrue(dateInvalidated)
        assertTrue(cycle.hasPendingAdvance())
        assertEquals(75, cycle.visitTurn(date.day))
        assertFalse(
            GrandConcert.shouldOpenLessonShopForDate(
                dayObserved = date.dayObserved,
                dayExact = date.lastUpdateDayExact,
                dateReadFresh = date.lastUpdateSucceeded,
                visitDay = cycle.visitTurn(date.day),
                lastNoBuyVisitDay = -1,
                visitsThisRun = 40,
                lastVisitedDay = 73,
                observedDay = date.day,
                pendingTurnAdvance = cycle.hasPendingAdvance(),
            ),
            "a pending turn advance must never open Lessons labelled Turn 75 while date.day is still 74",
        )
        assertTrue(date.applyParsedDay(74, exact = true))
        cycle.noteDateRead()
        assertFalse(cycle.hasPendingAdvance())
        assertEquals(74, cycle.visitTurn(date.day), "after Turn 74 is re-read, visitDay matches Turn 74 rather than 75")
        assertTrue(
            GrandConcert.shouldOpenLessonShopForDate(
                dayObserved = date.dayObserved,
                dayExact = date.lastUpdateDayExact,
                dateReadFresh = date.lastUpdateSucceeded,
                visitDay = cycle.visitTurn(date.day),
                lastNoBuyVisitDay = 73,
                visitsThisRun = 40,
                lastVisitedDay = 73,
                observedDay = date.day,
                pendingTurnAdvance = cycle.hasPendingAdvance(),
            ),
            "a genuinely new observed turn opens normally once its fresh exact date read completes",
        )
    }

    @Test
    fun `grand concert stop at date in pre-debut fires on fresh careers and stays deferred on resumed pre-debut`() {
        // Fresh Grand Concert career: tracker starts at Turn 1 with activeFreshCareer=true.
        val freshTracker = GrandConcertPreDebutTracker(freshCareer = true)
        val freshDate =
            com.steve1316.uma_android_automation.types.GameDate(
                com.steve1316.uma_android_automation.types.DateYear.JUNIOR,
                com.steve1316.uma_android_automation.types.DateMonth.JANUARY,
                com.steve1316.uma_android_automation.types.DatePhase.EARLY,
            )
        var freshInitialTurn = -1
        fun readFreshPreDebut() {
            val resolved = freshTracker.resolveParsedDay(12, exact = false)
            freshDate.applyParsedDay(resolved, exact = false)
        }
        // Turn 1: inexact pre-debut read on fresh career is reliable, so Stop at Date seeds initialTurn = 1.
        readFreshPreDebut()
        assertTrue(freshTracker.isFreshTrackedTurn())
        assertFalse(
            com.steve1316.uma_android_automation.bot.shouldDeferStopAtDateForInexactPreDebut(
                day = freshDate.day,
                dayExact = freshDate.lastUpdateDayExact,
                preDebutTurnReliable = freshTracker.isFreshTrackedTurn(),
            ),
            "fresh Grand Concert pre-debut must not defer Stop at Date seeding",
        )
        freshInitialTurn =
            com.steve1316.uma_android_automation.bot.seedStopInitialTurn(
                freshInitialTurn,
                freshDate.day,
                freshDate.dayObserved && freshDate.lastUpdateSucceeded,
            )
        assertEquals(1, freshInitialTurn)
        assertFalse(
            com.steve1316.uma_android_automation.bot.shouldStopAtDate(
                currentDay = freshDate.day,
                targetDay = 4,
                initialTurn = freshInitialTurn,
                dateReadFresh = freshDate.lastUpdateSucceeded,
            ),
        )
        // Advance three turns to Junior Late Feb (Turn 4): Stop at Date fires on the fresh internal turn.
        repeat(3) {
            freshTracker.noteStepAdvanced()
            readFreshPreDebut()
        }
        assertEquals(4, freshDate.day)
        assertTrue(freshTracker.isFreshTrackedTurn())
        assertFalse(
            com.steve1316.uma_android_automation.bot.shouldDeferStopAtDateForInexactPreDebut(
                day = freshDate.day,
                dayExact = freshDate.lastUpdateDayExact,
                preDebutTurnReliable = freshTracker.isFreshTrackedTurn(),
            ),
        )
        assertTrue(
            com.steve1316.uma_android_automation.bot.shouldStopAtDate(
                currentDay = freshDate.day,
                targetDay = 4,
                initialTurn = freshInitialTurn,
                dateReadFresh = freshDate.lastUpdateSucceeded,
            ),
            "fresh Grand Concert Stop at Date target inside pre-debut (Turn 4) must fire",
        )

        // Resumed Grand Concert career in pre-debut: tracker stays unanchored (isFreshTrackedTurn=false, day=12),
        // so Stop at Date stays deferred and never fires early on fallback day 12.
        val resumedTracker = GrandConcertPreDebutTracker(freshCareer = false)
        val resumedDate =
            com.steve1316.uma_android_automation.types.GameDate(
                com.steve1316.uma_android_automation.types.DateYear.JUNIOR,
                com.steve1316.uma_android_automation.types.DateMonth.JANUARY,
                com.steve1316.uma_android_automation.types.DatePhase.EARLY,
            )
        val resumedResolved = resumedTracker.resolveParsedDay(12, exact = false)
        resumedDate.applyParsedDay(resumedResolved, exact = false)
        assertEquals(12, resumedDate.day)
        assertFalse(resumedTracker.isFreshTrackedTurn())
        assertTrue(
            com.steve1316.uma_android_automation.bot.shouldDeferStopAtDateForInexactPreDebut(
                day = resumedDate.day,
                dayExact = resumedDate.lastUpdateDayExact,
                preDebutTurnReliable = resumedTracker.isFreshTrackedTurn(),
            ),
            "resumed Grand Concert pre-debut fallback day 12 must defer Stop at Date until an exact read",
        )
        // Non-Grand-Concert fallback (preDebutTurnReliable=false) also stays deferred on inexact day <= 12.
        assertTrue(
            com.steve1316.uma_android_automation.bot.shouldDeferStopAtDateForInexactPreDebut(
                day = 12,
                dayExact = false,
                preDebutTurnReliable = false,
            ),
        )
        // Once exact Turn 13 is read, deferral ends immediately.
        assertFalse(
            com.steve1316.uma_android_automation.bot.shouldDeferStopAtDateForInexactPreDebut(
                day = 13,
                dayExact = true,
                preDebutTurnReliable = false,
            ),
        )
    }

    @Test
    fun `resumed pre-debut backtracks Stop at Date across inexact turns and stays pre-debut until an exact read`() {
        // Case 1: Resumed before target (Turn 3/4, 8 distinct pre-debut turns), target Junior May Early (Turn 9),
        // first exact read at Debut Day (Turn 12): never fires on inexact reads, fires at Turn 12, and stays bIsPreDebut=true on every pre-debut turn.
        val tracker = GrandConcertPreDebutTracker(freshCareer = false)
        val date =
            com.steve1316.uma_android_automation.types.GameDate(
                com.steve1316.uma_android_automation.types.DateYear.JUNIOR,
                com.steve1316.uma_android_automation.types.DateMonth.JANUARY,
                com.steve1316.uma_android_automation.types.DatePhase.EARLY,
            )
        val backtracker = com.steve1316.uma_android_automation.bot.InexactPreDebutStopBacktracker()
        val latch = com.steve1316.uma_android_automation.bot.CareerStateTurnLatch { backtracker.noteTurnAdvanced() }
        var initialTurn = -1

        repeat(8) { idx ->
            val resolved = tracker.resolveParsedDay(12, exact = false)
            assertTrue(date.applyParsedDay(resolved, exact = false))
            assertEquals(12, date.day)
            assertFalse(date.lastUpdateDayExact)
            assertTrue(date.bIsPreDebut, "resumed pre-debut turn ${idx + 1} must stay bIsPreDebut=true (no maiden-race branch)")
            assertTrue(
                com.steve1316.uma_android_automation.bot.shouldDeferStopAtDateForInexactPreDebut(
                    day = date.day,
                    dayExact = date.lastUpdateDayExact,
                    preDebutTurnReliable = tracker.isFreshTrackedTurn(),
                ),
            )
            backtracker.noteInexactPreDebutObserved()
            // Repeated check on the same turn (dialog/fans/lobby re-entry) must not inflate observedTurns.
            backtracker.noteInexactPreDebutObserved()
            tracker.noteStepAdvanced()
            latch.armForNewTurn()
        }
        assertEquals(8, backtracker.priorObservedTurns())

        // Even if Debut Day Main first reads inexact on Turn 12 before Race List reads exact Turn 12 on the same turn,
        // priorObservedTurns() excludes the current turn so Turn 12 is not double-counted.
        backtracker.noteInexactPreDebutObserved()
        assertEquals(8, backtracker.priorObservedTurns())

        // First exact read arrives at Debut Day (Turn 12): bIsPreDebut flips to false, initialTurn backtracks to 4 (< 9), Stop at Date fires.
        val resolvedDebut = tracker.resolveParsedDay(12, exact = true)
        assertTrue(date.applyParsedDay(resolvedDebut, exact = true))
        assertFalse(date.bIsPreDebut, "exact Debut Day read exits pre-debut")
        assertFalse(
            com.steve1316.uma_android_automation.bot.shouldDeferStopAtDateForInexactPreDebut(
                day = date.day,
                dayExact = date.lastUpdateDayExact,
                preDebutTurnReliable = tracker.isFreshTrackedTurn(),
            ),
        )
        initialTurn =
            com.steve1316.uma_android_automation.bot.seedStopInitialTurn(
                initialTurn = initialTurn,
                currentDay = date.day,
                dayObserved = date.dayObserved && date.lastUpdateSucceeded,
                inexactPreDebutTurnsObserved = backtracker.priorObservedTurns(),
            )
        assertEquals(4, initialTurn)
        assertTrue(
            com.steve1316.uma_android_automation.bot.shouldStopAtDate(
                currentDay = date.day,
                targetDay = 9,
                initialTurn = initialTurn,
                dateReadFresh = date.lastUpdateSucceeded,
            ),
            "resumed before Turn 9 with first exact read at Turn 12 must fire Stop at Date",
        )

        // Case 2: First exact read equals the target (resumed on Turn 11 -> 1 prior inexact turn -> exact Debut Day 12, target 12).
        val turn11Initial = com.steve1316.uma_android_automation.bot.seedStopInitialTurn(-1, currentDay = 12, dayObserved = true, inexactPreDebutTurnsObserved = 1)
        assertEquals(11, turn11Initial)
        assertTrue(
            com.steve1316.uma_android_automation.bot.shouldStopAtDate(currentDay = 12, targetDay = 12, initialTurn = turn11Initial, dateReadFresh = true),
            "first exact read equal to target (Turn 12) after resumed pre-debut must fire Stop at Date",
        )
        // If Debut Day Race List also read inexact (Turn 11 + Turn 12 = 2 prior turns) and Turn 13 is the first exact read,
        // initialTurn backtracks to 13 - 2 = 11 (< 12) and still fires for target Turn 12.
        val turn13AfterTwoInexact = com.steve1316.uma_android_automation.bot.seedStopInitialTurn(-1, currentDay = 13, dayObserved = true, inexactPreDebutTurnsObserved = 2)
        assertEquals(11, turn13AfterTwoInexact)
        assertTrue(
            com.steve1316.uma_android_automation.bot.shouldStopAtDate(currentDay = 13, targetDay = 12, initialTurn = turn13AfterTwoInexact, dateReadFresh = true),
        )
        // Conversely, 1 prior inexact turn before Turn 13 could have been Debut Day (Turn 12) itself -> conservative bound 12, no false stop for target 12.
        val turn13AfterDebutOnly = com.steve1316.uma_android_automation.bot.seedStopInitialTurn(-1, currentDay = 13, dayObserved = true, inexactPreDebutTurnsObserved = 1)
        assertEquals(12, turn13AfterDebutOnly)
        assertFalse(
            com.steve1316.uma_android_automation.bot.shouldStopAtDate(currentDay = 13, targetDay = 12, initialTurn = turn13AfterDebutOnly, dateReadFresh = true),
            "resuming on Debut Day Turn 12 (1 inexact turn before exact Turn 13) must not falsely stop for target Turn 12",
        )

        // Case 3: Same-turn inexact -> exact recovery on Turn 9 (target 9), Turn 12 (target 12), and non-GC Turn 6 (target 6) never double-counts.
        val gcTurn9Backtracker = com.steve1316.uma_android_automation.bot.InexactPreDebutStopBacktracker()
        repeat(3) {
            gcTurn9Backtracker.noteInexactPreDebutObserved()
            gcTurn9Backtracker.noteTurnAdvanced()
        }
        // Turn 12 Main reads inexact, then Turn 12 Race List reads exact on the same turn.
        gcTurn9Backtracker.noteInexactPreDebutObserved()
        assertEquals(3, gcTurn9Backtracker.priorObservedTurns())
        val gcTurn9Seeded = com.steve1316.uma_android_automation.bot.seedStopInitialTurn(-1, 12, true, gcTurn9Backtracker.priorObservedTurns())
        assertEquals(9, gcTurn9Seeded)
        assertFalse(
            com.steve1316.uma_android_automation.bot.shouldStopAtDate(currentDay = 12, targetDay = 9, initialTurn = gcTurn9Seeded, dateReadFresh = true),
            "resumed on Turn 9 with Turn 12 Main inexact -> Race List exact must not falsely stop for target Turn 9",
        )
        // If Race List was skipped and Turn 12 advanced to exact Turn 13 (4 prior turns: 9, 10, 11, 12): 13 - 4 = 9 -> still no false stop.
        gcTurn9Backtracker.noteTurnAdvanced()
        assertEquals(4, gcTurn9Backtracker.priorObservedTurns())
        val gcTurn9At13 = com.steve1316.uma_android_automation.bot.seedStopInitialTurn(-1, 13, true, gcTurn9Backtracker.priorObservedTurns())
        assertEquals(9, gcTurn9At13)
        assertFalse(
            com.steve1316.uma_android_automation.bot.shouldStopAtDate(currentDay = 13, targetDay = 9, initialTurn = gcTurn9At13, dateReadFresh = true),
            "resumed on Turn 9 with first exact read at Turn 13 must not falsely stop for target Turn 9",
        )

        val sameTurnBacktracker = com.steve1316.uma_android_automation.bot.InexactPreDebutStopBacktracker()
        sameTurnBacktracker.noteInexactPreDebutObserved()
        assertEquals(0, sameTurnBacktracker.priorObservedTurns(), "same-turn exact read after inexact read has 0 prior turns")
        assertEquals(6, com.steve1316.uma_android_automation.bot.seedStopInitialTurn(-1, 6, true, sameTurnBacktracker.priorObservedTurns()))
        assertEquals(12, com.steve1316.uma_android_automation.bot.seedStopInitialTurn(-1, 12, true, sameTurnBacktracker.priorObservedTurns()))

        // Case 4: Non-Grand-Concert scenario with an unreadable pre-debut turn counter on Turn 6 (1 prior inexact turn) followed by exact Turn 7.
        val nonGcInitial = com.steve1316.uma_android_automation.bot.seedStopInitialTurn(-1, currentDay = 7, dayObserved = true, inexactPreDebutTurnsObserved = 1)
        assertEquals(6, nonGcInitial)
        assertTrue(
            com.steve1316.uma_android_automation.bot.shouldStopAtDate(currentDay = 7, targetDay = 7, initialTurn = nonGcInitial, dateReadFresh = true),
            "non-GC exact Turn 7 after 1 inexact pre-debut turn must fire for target Turn 7",
        )
        assertFalse(
            com.steve1316.uma_android_automation.bot.shouldStopAtDate(currentDay = 7, targetDay = 6, initialTurn = nonGcInitial, dateReadFresh = true),
            "non-GC resumed on Turn 6 (inexact) must not fire for target Turn 6 at Turn 7",
        )

        // Case 5: Resumed ON or PAST target (target 9): Turn 9 (3 before 12, 4 before 13), Turn 10 (2 before 12), exact Turn 12 (0), exact Turn 13 (0) all continue cleanly.
        for ((observed, exactDay) in listOf(3 to 12, 4 to 13, 2 to 12, 0 to 12, 0 to 13)) {
            val seeded = com.steve1316.uma_android_automation.bot.seedStopInitialTurn(-1, currentDay = exactDay, dayObserved = true, inexactPreDebutTurnsObserved = observed)
            assertFalse(
                com.steve1316.uma_android_automation.bot.shouldStopAtDate(currentDay = exactDay, targetDay = 9, initialTurn = seeded, dateReadFresh = true),
                "resumed on/past Turn 9 (observed=$observed, exactDay=$exactDay -> seeded=$seeded) must not stop",
            )
        }

        // Case 6: Unreadable date between two advances does not lose a turn.
        // Resume on Turn 8 (target 9): Turn 8 inexact -> advance; Turn 9 OCR fails -> advance; Turn 10 inexact -> advance; Turn 11 inexact -> advance; Turn 12 exact.
        val missedTurnBacktracker = com.steve1316.uma_android_automation.bot.InexactPreDebutStopBacktracker()
        missedTurnBacktracker.noteInexactPreDebutObserved() // Turn 8
        missedTurnBacktracker.noteTurnAdvanced() // 8 -> 9
        // Turn 9 date OCR fails completely (no noteInexactPreDebutObserved call), action still advances 9 -> 10.
        missedTurnBacktracker.noteTurnAdvanced() // 9 -> 10
        missedTurnBacktracker.noteInexactPreDebutObserved() // Turn 10
        missedTurnBacktracker.noteTurnAdvanced() // 10 -> 11
        missedTurnBacktracker.noteInexactPreDebutObserved() // Turn 11
        missedTurnBacktracker.noteTurnAdvanced() // 11 -> 12
        assertEquals(4, missedTurnBacktracker.priorObservedTurns(), "unreadable Turn 9 between advances must not be lost")
        val missedTurnInitial = com.steve1316.uma_android_automation.bot.seedStopInitialTurn(-1, currentDay = 12, dayObserved = true, inexactPreDebutTurnsObserved = missedTurnBacktracker.priorObservedTurns())
        assertEquals(8, missedTurnInitial)
        assertTrue(
            com.steve1316.uma_android_automation.bot.shouldStopAtDate(currentDay = 12, targetDay = 9, initialTurn = missedTurnInitial, dateReadFresh = true),
            "resumed on Turn 8 with unreadable Turn 9 must still fire Stop at Date for target Turn 9 on Turn 12",
        )

        // Case 7: Post-debut resume on Turn 40 whose first read misses OCR or misreads Pre-Debut seeds Turn 40 (not 41 and not 12):
        // target 40 does not stop late on Turn 41, while target 41 still fires on Turn 41.
        val postDebutBacktracker = com.steve1316.uma_android_automation.bot.InexactPreDebutStopBacktracker()
        postDebutBacktracker.noteTurnAdvanced() // Turn 40 advances with failed OCR before any inexact Pre-Debut read
        val postDebutInitial = com.steve1316.uma_android_automation.bot.seedStopInitialTurn(-1, currentDay = 41, dayObserved = true, inexactPreDebutTurnsObserved = postDebutBacktracker.priorObservedTurns())
        assertEquals(40, postDebutInitial, "post-debut exact Turn 41 after 1 prior turn must seed Turn 40")
        assertFalse(
            com.steve1316.uma_android_automation.bot.shouldStopAtDate(currentDay = 41, targetDay = 40, initialTurn = postDebutInitial, dateReadFresh = true),
            "post-debut resume on Turn 40 must not stop late for target Turn 40 on Turn 41",
        )
        assertTrue(
            com.steve1316.uma_android_automation.bot.shouldStopAtDate(currentDay = 41, targetDay = 41, initialTurn = postDebutInitial, dateReadFresh = true),
            "post-debut resume on Turn 40 whose OCR failed on Turn 40 must still stop for target Turn 41 on Turn 41",
        )
        // Same holds when Turn 40 misread as Pre-Debut before advancing to exact Turn 41.
        val postDebutMisreadInitial = com.steve1316.uma_android_automation.bot.seedStopInitialTurn(-1, currentDay = 41, dayObserved = true, inexactPreDebutTurnsObserved = 1)
        assertEquals(40, postDebutMisreadInitial)
        assertFalse(com.steve1316.uma_android_automation.bot.shouldStopAtDate(currentDay = 41, targetDay = 40, initialTurn = postDebutMisreadInitial, dateReadFresh = true))
        assertTrue(com.steve1316.uma_android_automation.bot.shouldStopAtDate(currentDay = 41, targetDay = 41, initialTurn = postDebutMisreadInitial, dateReadFresh = true))
        // Turn 8 resume where both Turn 12 and Turn 13 missed OCR and Turn 14 is first exact read (6 prior turns): 14 - 6 = 8 still fires target 9.
        assertEquals(8, com.steve1316.uma_android_automation.bot.seedStopInitialTurn(-1, currentDay = 14, dayObserved = true, inexactPreDebutTurnsObserved = 6))

        // Case 7b: Unreadable Turn 8 before the first inexact Pre-Debut read on Turn 9 is not lost when Turn 9 calls noteInexactPreDebutObserved.
        val leadingUnreadableBacktracker = com.steve1316.uma_android_automation.bot.InexactPreDebutStopBacktracker()
        leadingUnreadableBacktracker.noteTurnAdvanced() // Turn 8 OCR failed completely -> 8 -> 9
        leadingUnreadableBacktracker.noteInexactPreDebutObserved() // Turn 9 inexact Pre-Debut
        leadingUnreadableBacktracker.noteTurnAdvanced() // 9 -> 10
        leadingUnreadableBacktracker.noteInexactPreDebutObserved() // Turn 10
        leadingUnreadableBacktracker.noteTurnAdvanced() // 10 -> 11
        leadingUnreadableBacktracker.noteInexactPreDebutObserved() // Turn 11
        leadingUnreadableBacktracker.noteTurnAdvanced() // 11 -> 12
        assertEquals(4, leadingUnreadableBacktracker.priorObservedTurns(), "turn advance before first inexact read must be preserved")
        val leadingUnreadableInitial = com.steve1316.uma_android_automation.bot.seedStopInitialTurn(-1, currentDay = 12, dayObserved = true, inexactPreDebutTurnsObserved = leadingUnreadableBacktracker.priorObservedTurns())
        assertEquals(8, leadingUnreadableInitial)
        assertTrue(
            com.steve1316.uma_android_automation.bot.shouldStopAtDate(currentDay = 12, targetDay = 9, initialTurn = leadingUnreadableInitial, dateReadFresh = true),
            "resumed on unreadable Turn 8 before inexact Turn 9 must still fire Stop at Date for target Turn 9 on Turn 12",
        )

        // Case 8: Failed action (training button miss, failed mood click, untapped unconfirmed energy recovery)
        // does not arm CareerStateTurnLatch or inflate priorObservedTurns on Turn 9 (target 9).
        val failedActionBacktracker = com.steve1316.uma_android_automation.bot.InexactPreDebutStopBacktracker()
        val failedActionLatch = com.steve1316.uma_android_automation.bot.CareerStateTurnLatch { failedActionBacktracker.noteTurnAdvanced() }
        failedActionBacktracker.noteInexactPreDebutObserved() // Turn 9
        failedActionLatch.armForNewTurnIf(false) // Failed training tap must not arm!
        failedActionBacktracker.noteInexactPreDebutObserved() // Same Turn 9 re-read
        // Now Turn 9, 10, 11 each genuinely advance once.
        failedActionLatch.armForNewTurnIf(true) // 9 -> 10
        failedActionBacktracker.noteInexactPreDebutObserved() // Turn 10
        failedActionLatch.armForNewTurnIf(true) // 10 -> 11
        failedActionBacktracker.noteInexactPreDebutObserved() // Turn 11
        failedActionLatch.armForNewTurnIf(true) // 11 -> 12
        assertEquals(3, failedActionBacktracker.priorObservedTurns(), "failed action on Turn 9 must not inflate priorObservedTurns")
        val turn9AfterFailedTap = com.steve1316.uma_android_automation.bot.seedStopInitialTurn(-1, 12, true, failedActionBacktracker.priorObservedTurns())
        assertEquals(9, turn9AfterFailedTap)
        assertFalse(
            com.steve1316.uma_android_automation.bot.shouldStopAtDate(currentDay = 12, targetDay = 9, initialTurn = turn9AfterFailedTap, dateReadFresh = true),
            "failed action on Turn 9 must not cause a false-positive Stop at Date for target Turn 9",
        )

        // Behavioural check: a training whose template matches but whose tap gesture is rejected
        // returns false from dispatchComponentClick and executeTrainingClick, skips dialog handling
        // and unmoved-energy reset, and never arms CareerStateTurnLatch or the pre-debut backtracker.
        var handleDialogsCalled = false
        var unmovedEnergyCleared = false
        var firstTrainingCheck = true
        val rejectedTapBacktracker = com.steve1316.uma_android_automation.bot.InexactPreDebutStopBacktracker()
        val rejectedTapLatch = com.steve1316.uma_android_automation.bot.CareerStateTurnLatch { rejectedTapBacktracker.noteTurnAdvanced() }
        rejectedTapBacktracker.noteInexactPreDebutObserved()
        val turnAdvancedOnRejectedTap =
            com.steve1316.uma_android_automation.bot.Training.executeTrainingClick(
                clickButton = {
                    com.steve1316.uma_android_automation.components.dispatchComponentClick(
                        point = "matched_training_button",
                        performTap = { false },
                        afterTap = { handleDialogsCalled = true },
                    )
                },
                onClicked = {
                    firstTrainingCheck = false
                    unmovedEnergyCleared = true
                },
            )
        rejectedTapLatch.armForNewTurnIf(turnAdvancedOnRejectedTap)
        assertFalse(turnAdvancedOnRejectedTap, "rejected tap gesture must return turnAdvanced = false")
        assertFalse(handleDialogsCalled, "ButtonInterface.click must skip handleDialogs when tap fails")
        assertTrue(firstTrainingCheck, "failed training tap must leave firstTrainingCheck intact")
        assertFalse(unmovedEnergyCleared, "failed training tap must not clear unmoved energy recoveries")
        assertEquals(0, rejectedTapBacktracker.priorObservedTurns(), "rejected training tap must not arm pre-debut turn tracking")

        // When the tap gesture succeeds, both click and training execution advance and arm the latch.
        val turnAdvancedOnAcceptedTap =
            com.steve1316.uma_android_automation.bot.Training.executeTrainingClick(
                clickButton = {
                    com.steve1316.uma_android_automation.components.dispatchComponentClick(
                        point = "matched_training_button",
                        performTap = { true },
                        afterTap = { handleDialogsCalled = true },
                    )
                },
                onClicked = {
                    firstTrainingCheck = false
                    unmovedEnergyCleared = true
                },
            )
        rejectedTapLatch.armForNewTurnIf(turnAdvancedOnAcceptedTap)
        assertTrue(turnAdvancedOnAcceptedTap)
        assertTrue(handleDialogsCalled)
        assertFalse(firstTrainingCheck)
        assertTrue(unmovedEnergyCleared)
        assertEquals(1, rejectedTapBacktracker.priorObservedTurns())

        val campaignSrc = source("android/app/src/main/java/com/steve1316/uma_android_automation/bot/Campaign.kt")
        val recoverMoodBody = method(campaignSrc, "open fun recoverMood(")
        assertTrue(recoverMoodBody.contains("var recovered = false") && recoverMoodBody.contains("if (!clicked) {"))
        val trackblazerSrc = source("android/app/src/main/java/com/steve1316/uma_android_automation/bot/campaigns/Trackblazer.kt")
        assertTrue(trackblazerSrc.contains("if (training.executeTraining(trainingSelected)) {"))
        assertTrue(trackblazerSrc.contains("if (recoverMood()) return \"RECOVER_MOOD\""))

        // Source wiring guard: Campaign.checkStopAtDate records deferred inexact pre-debut turns and passes priorObservedTurns() into seedStopInitialTurn.
        val checkBody = method(campaignSrc, "open fun checkStopAtDate(")
        assertTrue(checkBody.contains("inexactPreDebutStopBacktracker.noteInexactPreDebutObserved()"))
        assertTrue(checkBody.contains("inexactPreDebutStopBacktracker.priorObservedTurns()"))
        assertTrue(checkBody.contains("inexactPreDebutStopBacktracker.reset()"))
        assertTrue(campaignSrc.contains("CareerStateTurnLatch { inexactPreDebutStopBacktracker.noteTurnAdvanced() }"))
    }

    @Test
    fun `stop at date backtracker counts unreadable turns before first exact read both pre-debut and post-debut`() {
        // Post-debut resume on Turn 40 whose first date read fails completely (no inexact Pre-Debut read):
        // after Turn 40 advances to Turn 41, Turn 41 seeds initialTurn = 40 so target 41 fires while target 40 does not.
        val postDebut = com.steve1316.uma_android_automation.bot.InexactPreDebutStopBacktracker()
        postDebut.noteTurnAdvanced()
        assertFalse(postDebut.sawInexactPreDebut)
        assertEquals(1, postDebut.priorObservedTurns())
        val seededPostDebut =
            com.steve1316.uma_android_automation.bot.seedStopInitialTurn(
                initialTurn = -1,
                currentDay = 41,
                dayObserved = true,
                inexactPreDebutTurnsObserved = postDebut.priorObservedTurns(),
            )
        assertEquals(40, seededPostDebut)
        assertTrue(com.steve1316.uma_android_automation.bot.shouldStopAtDate(41, targetDay = 41, initialTurn = seededPostDebut, dateReadFresh = true))
        assertFalse(com.steve1316.uma_android_automation.bot.shouldStopAtDate(41, targetDay = 40, initialTurn = seededPostDebut, dateReadFresh = true))

        // Post-debut resume on Turn 40 misread once as Pre-Debut still seeds Turn 40 and stops on Turn 41 for target 41.
        val postDebutMisread = com.steve1316.uma_android_automation.bot.InexactPreDebutStopBacktracker()
        postDebutMisread.noteInexactPreDebutObserved()
        postDebutMisread.noteTurnAdvanced()
        assertTrue(postDebutMisread.sawInexactPreDebut)
        val seededMisread =
            com.steve1316.uma_android_automation.bot.seedStopInitialTurn(
                initialTurn = -1,
                currentDay = 41,
                dayObserved = true,
                inexactPreDebutTurnsObserved = postDebutMisread.priorObservedTurns(),
            )
        assertEquals(40, seededMisread)
        assertTrue(com.steve1316.uma_android_automation.bot.shouldStopAtDate(41, targetDay = 41, initialTurn = seededMisread, dateReadFresh = true))
        assertFalse(com.steve1316.uma_android_automation.bot.shouldStopAtDate(41, targetDay = 40, initialTurn = seededMisread, dateReadFresh = true))

        // Pre-debut resume on Turn 8 where Turn 8 fails OCR before Turn 9 reads inexact Pre-Debut:
        // noteInexactPreDebutObserved on Turn 9 must keep Turn 8's advance so Turn 12 seeds Turn 8 and fires target 9.
        val leadingUnreadable = com.steve1316.uma_android_automation.bot.InexactPreDebutStopBacktracker()
        leadingUnreadable.noteTurnAdvanced() // 8 -> 9 (OCR failed on Turn 8)
        leadingUnreadable.noteInexactPreDebutObserved() // Turn 9 inexact
        leadingUnreadable.noteTurnAdvanced() // 9 -> 10
        leadingUnreadable.noteTurnAdvanced() // 10 -> 11
        leadingUnreadable.noteTurnAdvanced() // 11 -> 12
        assertEquals(4, leadingUnreadable.priorObservedTurns())
        val seededPreDebut =
            com.steve1316.uma_android_automation.bot.seedStopInitialTurn(
                initialTurn = -1,
                currentDay = 12,
                dayObserved = true,
                inexactPreDebutTurnsObserved = leadingUnreadable.priorObservedTurns(),
            )
        assertEquals(8, seededPreDebut)
        assertTrue(com.steve1316.uma_android_automation.bot.shouldStopAtDate(12, targetDay = 9, initialTurn = seededPreDebut, dateReadFresh = true))
    }

    @Test
    fun `stop at date triggers the earliest crossed target regardless of list order and reports passed targets truthfully`() {
        val unsorted = listOf("JUNIOR JUNE LATE", "JUNIOR APRIL EARLY", "JUNIOR MAY EARLY")
        val earliest =
            com.steve1316.uma_android_automation.bot.findEarliestTriggeredStopAtDate(
                stopAtDates = unsorted,
                currentDay = 12,
                initialTurn = 6,
                dateReadFresh = true,
            )
        assertEquals("JUNIOR APRIL EARLY", earliest?.raw)
        assertEquals(7, earliest?.targetDay)

        val message =
            com.steve1316.uma_android_automation.bot.stopAtDateNotificationMessage(
                stopAtDate = earliest!!.raw,
                targetDay = earliest.targetDay,
                currentDay = 12,
                exactTurnKnown = true,
            )
        assertTrue(
            message.contains("after passing the specified date") && message.contains("JUNIOR APRIL EARLY"),
            "retrospective stop at Turn 12 for a passed pre-debut target must report passing the date truthfully: $message",
        )

        val continuedPast = mutableListOf<String>()
        val noneTriggered =
            com.steve1316.uma_android_automation.bot.findEarliestTriggeredStopAtDate(
                stopAtDates = listOf("JUNIOR APRIL EARLY"),
                currentDay = 12,
                initialTurn = 7,
                dateReadFresh = true,
                inferredFromPreDebut = true,
                onContinuedPastInferred = { continuedPast.add(it.raw) },
            )
        assertEquals(null, noneTriggered, "target equal to inferred initial turn is not provably after resume")
        assertEquals(listOf("JUNIOR APRIL EARLY"), continuedPast)

        val campaignSrc = source("android/app/src/main/java/com/steve1316/uma_android_automation/bot/Campaign.kt")
        val checkBody = method(campaignSrc, "open fun checkStopAtDate(")
        assertTrue(checkBody.contains("findEarliestTriggeredStopAtDate("), "Campaign.checkStopAtDate must delegate target evaluation to findEarliestTriggeredStopAtDate")
    }

    @Test
    fun `failed mood recreation picker or confirmation returns false without arming turn tracking`() {
        val backtracker = com.steve1316.uma_android_automation.bot.InexactPreDebutStopBacktracker()
        val latch = com.steve1316.uma_android_automation.bot.CareerStateTurnLatch { backtracker.noteTurnAdvanced() }
        backtracker.noteInexactPreDebutObserved()

        // 1. Recreation opens trainee picker, trainee click and OK confirm both fail, picker remains open.
        val pickerFailed =
            com.steve1316.uma_android_automation.bot.completeMoodRecreationStep(
                clickTraineeRow = { false },
                clickConfirmOk = { false },
                waitForLoading = {},
                traineeRowStillOpen = { true },
                dialogStillOpen = { true },
                stillOnMainScreen = { false },
            )
        latch.armForNewTurnIf(pickerFailed)
        assertFalse(pickerFailed, "open trainee picker with failed selection and confirm must return false")
        assertEquals(0, backtracker.priorObservedTurns(), "failed mood recreation must not arm turn tracking")

        // 2. Confirmation dialog opens, OK tap fails, dialog remains open.
        val confirmFailed =
            com.steve1316.uma_android_automation.bot.completeMoodRecreationStep(
                clickTraineeRow = { false },
                clickConfirmOk = { false },
                waitForLoading = {},
                traineeRowStillOpen = { false },
                dialogStillOpen = { true },
                stillOnMainScreen = { false },
            )
        latch.armForNewTurnIf(confirmFailed)
        assertFalse(confirmFailed, "open confirmation dialog after failed OK must return false")
        assertEquals(0, backtracker.priorObservedTurns())

        // 3. Completed-date fallback where trainee tap fails cancels the popup and returns false.
        var fallbackCancelled = false
        val fallbackFailed =
            com.steve1316.uma_android_automation.bot.completeFallbackTraineeRecreation(
                clickTraineeRow = { false },
                waitForLoading = {},
                traineeRowStillOpen = { true },
                clickCancel = {
                    fallbackCancelled = true
                    true
                },
            )
        latch.armForNewTurnIf(fallbackFailed)
        assertFalse(fallbackFailed, "completed-date fallback must return false when trainee tap fails")
        assertTrue(fallbackCancelled, "completed-date fallback must cancel the popup after a failed trainee tap")
        assertEquals(0, backtracker.priorObservedTurns())

        // 4. In-game skip confirmation ON: neither trainee row nor OK appears and Main is left immediately.
        val skipConfirmSucceeded =
            com.steve1316.uma_android_automation.bot.completeMoodRecreationStep(
                clickTraineeRow = { false },
                clickConfirmOk = { false },
                waitForLoading = {},
                traineeRowStillOpen = { false },
                dialogStillOpen = { false },
                stillOnMainScreen = { false },
            )
        latch.armForNewTurnIf(skipConfirmSucceeded)
        assertTrue(skipConfirmSucceeded, "skip-confirmation recreation that left Main screen must still succeed")
        assertEquals(1, backtracker.priorObservedTurns())

        // 5. Completed-date fallback where trainee tap lands and closes popup succeeds without cancelling.
        var cancelCalledOnSuccess = false
        val fallbackSucceeded =
            com.steve1316.uma_android_automation.bot.completeFallbackTraineeRecreation(
                clickTraineeRow = { true },
                waitForLoading = {},
                traineeRowStillOpen = { false },
                clickCancel = {
                    cancelCalledOnSuccess = true
                    true
                },
            )
        assertTrue(fallbackSucceeded)
        assertFalse(cancelCalledOnSuccess)
    }

    @Test
    fun `resume restore wiring assigns persisted lesson state and opening lessons persists before tapping`() {
        val now = 1_700_000_000_000L
        // End-to-end Stop/Start on a visited turn (Turn 16): before tapping Lessons, Turn 16 is persisted with visits=5
        // and lastVisitDay=16 (even if Stop interrupts inside the shop before spendVisit finishes).
        val persistedBeforeTap =
            GrandConcert.encodeLessonVisitState(
                visits = 5,
                lastNoBuyVisitDay = -1,
                savedAtMs = now,
                trainee = "Oguri Cap",
                lastVisitDay = 16,
            )
        val restored =
            GrandConcert.restoreLessonVisitStateForResume(
                raw = persistedBeforeTap,
                freshCareer = false,
                currentTrainee = "Oguri Cap",
                observedDay = 16,
                nowMs = now + 60_000L,
            )
        assertEquals(5, restored?.visits)
        assertEquals(16, restored?.lastVisitDay)
        assertFalse(
            GrandConcert.shouldOpenLessonShopForDate(
                dayObserved = true,
                dayExact = true,
                dateReadFresh = true,
                visitDay = 16,
                lastNoBuyVisitDay = restored!!.lastNoBuyVisitDay,
                visitsThisRun = restored.visits,
                lastVisitedDay = restored.lastVisitDay,
                observedDay = 16,
                pendingTurnAdvance = false,
            ),
            "persisting lastVisitDay before tapping must block a second visit on Turn 16 even if Stop landed mid-shop",
        )

        val gcSrc = source("android/app/src/main/java/com/steve1316/uma_android_automation/bot/campaigns/GrandConcert.kt")
        val restoreBody = method(gcSrc, "private fun restoreLessonVisitStateIfNeeded()")
        assertTrue(restoreBody.contains("if (lessonVisitStateRestored) return"))
        assertTrue(restoreBody.contains("if (!date.dayObserved || !date.lastUpdateDayExact) return"))
        assertTrue(restoreBody.contains("lessonVisitStateRestored = true"))
        assertTrue(restoreBody.contains("StartModule.queueStateValue(game.myContext, LESSON_VISIT_STATE_KEY)"))
        assertTrue(restoreBody.contains("restoreLessonVisitStateForResume("))
        assertTrue(restoreBody.contains("freshCareer = game.careerLaunched"))
        assertTrue(restoreBody.contains("lessonVisitsThisRun = restored.visits"))
        assertTrue(restoreBody.contains("lastNoBuyVisitDay = restored.lastNoBuyVisitDay"))
        assertTrue(restoreBody.contains("lastLessonVisitDay = restored.lastVisitDay"))
        assertTrue(restoreBody.contains("restoredLessonVisitTrainee = restored.trainee"))
        assertTrue(restoreBody.contains("validateRestoredLessonVisitTrainee()"))
        assertTrue(restoreBody.contains("clearPersistedLessonVisitState(game.myContext)"))

        val hookBody = method(gcSrc, "override fun onBeforeMainScreenUpdate()")
        val restoreCallIdx = hookBody.indexOf("restoreLessonVisitStateIfNeeded()")
        val gateIdx = hookBody.indexOf("shouldOpenLessonShopForDate(")
        val incIdx = hookBody.indexOf("lessonVisitsThisRun++")
        val setDayIdx = hookBody.indexOf("lastLessonVisitDay = visitDay", incIdx)
        val persistBeforeTapIdx = hookBody.indexOf("persistLessonVisitState()", incIdx)
        val openTapIdx = hookBody.indexOf("\"gc_open_lessons\"")
        val spendIdx = hookBody.indexOf("spendVisit(")
        val persistAfterSpendIdx = hookBody.indexOf("persistLessonVisitState()", spendIdx)
        assertTrue(restoreCallIdx in 0 until gateIdx, "restoreLessonVisitStateIfNeeded must run before the Lessons gate")
        assertTrue(incIdx in (gateIdx + 1) until setDayIdx && setDayIdx < persistBeforeTapIdx && persistBeforeTapIdx < openTapIdx, "visit count and day must be persisted strictly before tapping gc_open_lessons")
        assertTrue(persistAfterSpendIdx > spendIdx, "completed spend must also persist state after spendVisit")
    }

    @Test
    fun `nested outing inside authoritative recoverEnergy does not advance cycle or pre-debut when outer confirmation fails or throws`() {
        var stepMoves = 0
        val preDebut = GrandConcertPreDebutTracker(freshCareer = true)
        val cycle =
            GrandConcertCycle(
                onStepMoved = {
                    stepMoves++
                    preDebut.noteStepAdvanced()
                },
            )

        // Outer executeAction(REST) -> authoritative recoverEnergy -> nested handleRecreationDate returning true,
        // followed by recoverEnergy returning false (turnMoved returned false/null).
        val unconfirmedResult =
            cycle.trackStep(dateDay = 20, moved = { false }) {
                cycle.trackStep(dateDay = 20, moved = { it }, authoritative = true) {
                    val outingReturnedTrue = cycle.trackStep(dateDay = 20, moved = { it }) { true }
                    assertTrue(outingReturnedTrue)
                    false
                }
            }
        assertFalse(unconfirmedResult)
        assertEquals(0, stepMoves, "unconfirmed outer recoverEnergy must not fire onStepMoved from nested handleRecreationDate")
        assertFalse(cycle.hasPendingAdvance(), "unconfirmed outer recoverEnergy must not mutate advancedFromTurn")
        assertEquals(20, cycle.visitTurn(20))

        // Outer recoverEnergy throws after nested handleRecreationDate returned true: suppression must still release cleanly.
        var threw = false
        try {
            cycle.trackStep(dateDay = 20, moved = { false }) {
                cycle.trackStep(dateDay = 20, moved = { it }, authoritative = true) {
                    cycle.trackStep(dateDay = 20, moved = { it }) { true }
                    throw IllegalStateException("unmoved energy recovery breakpoint")
                }
            }
        } catch (_: IllegalStateException) {
            threw = true
        }
        assertTrue(threw)
        assertEquals(0, stepMoves, "thrown outer recoverEnergy must not fire onStepMoved")
        assertFalse(cycle.hasPendingAdvance(), "thrown outer recoverEnergy must not mutate advancedFromTurn")
        assertEquals(0, cycle.suppressNestedAdvances, "suppression depth must unwind in finally")

        // When outer recoverEnergy confirms the turn moved (returns true), onStepMoved fires exactly once.
        val confirmedResult =
            cycle.trackStep(dateDay = 20, moved = { false }) {
                cycle.trackStep(dateDay = 20, moved = { it }, authoritative = true) {
                    cycle.trackStep(dateDay = 20, moved = { it }) { true }
                    true
                }
            }
        assertTrue(confirmedResult)
        assertEquals(1, stepMoves, "confirmed outer recoverEnergy must fire onStepMoved exactly once")
        assertTrue(cycle.hasPendingAdvance())
        assertEquals(21, cycle.visitTurn(20))

        // Direct handleRecreationDate inside non-authoritative executeAction(DATE) still advances once.
        cycle.noteDateRead()
        val directOuting =
            cycle.trackStep(dateDay = 21, moved = { false }) {
                cycle.trackStep(dateDay = 21, moved = { it }) { true }
            }
        assertTrue(directOuting)
        assertEquals(2, stepMoves, "direct scheduled outing must still advance once")
        assertEquals(22, cycle.visitTurn(21))

        val gcSrc = source("android/app/src/main/java/com/steve1316/uma_android_automation/bot/campaigns/GrandConcert.kt")
        assertTrue(declaration(gcSrc, "override fun recoverEnergy(").contains("authoritative = true"))
        assertTrue(declaration(gcSrc, "override fun recoverMood(").contains("authoritative = true"))
        assertFalse(declaration(gcSrc, "override fun executeAction(").contains("authoritative = true"))
    }

    @Test
    fun `mood recreation and partner date taps reject open dialogs, unchanged Main screen, or rejected tap dispatch`() {
        // 1. Trainee row clicked, row vanished, but confirmation dialog remained open -> false.
        assertFalse(
            com.steve1316.uma_android_automation.bot.completeMoodRecreationStep(
                clickTraineeRow = { true },
                clickConfirmOk = { false },
                waitForLoading = {},
                traineeRowStillOpen = { false },
                dialogStillOpen = { true },
                stillOnMainScreen = { false },
            ),
            "trainee row tap leaving a dialog open must return false",
        )

        // 2. OK clicked, dialog vanished, but Main screen stayed open -> false.
        assertFalse(
            com.steve1316.uma_android_automation.bot.completeMoodRecreationStep(
                clickTraineeRow = { false },
                clickConfirmOk = { true },
                waitForLoading = {},
                traineeRowStillOpen = { false },
                dialogStillOpen = { false },
                stillOnMainScreen = { true },
            ),
            "OK tap leaving Main screen open must return false",
        )

        // 3. Fallback trainee recreation returns false and cancels when dialog stays open or Main stays visible.
        var cancelledOnDialog = false
        assertFalse(
            com.steve1316.uma_android_automation.bot.completeFallbackTraineeRecreation(
                clickTraineeRow = { true },
                waitForLoading = {},
                traineeRowStillOpen = { false },
                clickCancel = {
                    cancelledOnDialog = true
                    true
                },
                dialogStillOpen = { true },
                stillOnMainScreen = { false },
            ),
            "fallback trainee tap leaving a dialog open must cancel and return false",
        )
        assertTrue(cancelledOnDialog)

        var cancelledOnMain = false
        assertFalse(
            com.steve1316.uma_android_automation.bot.completeFallbackTraineeRecreation(
                clickTraineeRow = { true },
                waitForLoading = {},
                traineeRowStillOpen = { false },
                clickCancel = {
                    cancelledOnMain = true
                    true
                },
                dialogStillOpen = { false },
                stillOnMainScreen = { true },
            ),
            "fallback trainee tap staying on Main screen must cancel and return false",
        )
        assertTrue(cancelledOnMain)

        // 4. Partner date tap returns false when tryTap is rejected, when dialog stays open, or when Main stays visible.
        assertFalse(
            com.steve1316.uma_android_automation.bot.completePartnerDateTap(
                tapRow = { false },
                waitForLoading = {},
                partnerDialogStillOpen = { false },
                stillOnMainScreen = { false },
            ),
            "rejected partner tap must return false",
        )
        assertFalse(
            com.steve1316.uma_android_automation.bot.completePartnerDateTap(
                tapRow = { true },
                waitForLoading = {},
                partnerDialogStillOpen = { true },
                stillOnMainScreen = { false },
            ),
            "partner tap leaving dialog open must return false",
        )
        assertFalse(
            com.steve1316.uma_android_automation.bot.completePartnerDateTap(
                tapRow = { true },
                waitForLoading = {},
                partnerDialogStillOpen = { false },
                stillOnMainScreen = { true },
            ),
            "partner tap staying on Main screen must return false",
        )
        assertTrue(
            com.steve1316.uma_android_automation.bot.completePartnerDateTap(
                tapRow = { true },
                waitForLoading = {},
                partnerDialogStillOpen = { false },
                stillOnMainScreen = { false },
            ),
            "accepted partner tap that closes dialog and leaves Main screen must return true",
        )
    }

    @Test
    fun `partner date scroll stops after first row tap and Event Progress verifies dialog closure and Main screen exit`() {
        // Partner tap with another dialog open (even when partner name OCR missed) must return false.
        assertFalse(
            com.steve1316.uma_android_automation.bot.completePartnerDateTap(
                tapRow = { true },
                waitForLoading = {},
                partnerDialogStillOpen = { false },
                stillOnMainScreen = { false },
                dialogStillOpen = { true },
            ),
            "partner tap leaving another dialog banner open must return false",
        )

        // Event Progress outing requires both dialog banner closed and Main screen left.
        assertFalse(
            com.steve1316.uma_android_automation.bot.shouldCountEventProgressDateOuting(
                dialogStillOpen = { true },
                stillOnMainScreen = { false },
            ),
        )
        assertFalse(
            com.steve1316.uma_android_automation.bot.shouldCountEventProgressDateOuting(
                dialogStillOpen = { false },
                stillOnMainScreen = { true },
            ),
        )
        assertTrue(
            com.steve1316.uma_android_automation.bot.shouldCountEventProgressDateOuting(
                dialogStillOpen = { false },
                stillOnMainScreen = { false },
            ),
        )

        val campaignSrc = source("android/app/src/main/java/com/steve1316/uma_android_automation/bot/Campaign.kt")
        val dateBody = method(campaignSrc, "    open fun handleRecreationDate(")
        assertTrue(dateBody.contains("dialogStillOpen = { DialogUtils.check(game.imageUtils) }"))
        val onEntryEnd = dateBody.substringAfter("val startedPartnerDate =").substringBefore("if (bResult && dateRowTapped)")
        assertFalse(onEntryEnd.contains("\n                                        startedPartnerDate\n"), "onEntry must stop ScrollList after one row tap attempt")
        assertTrue(onEntryEnd.contains("\n                                        true\n"), "onEntry must return true after the first row tap attempt")
        assertTrue(dateBody.contains("completeEventProgressDateOuting("))
    }

    @Test
    fun `Event Progress outing failure closes open dialog before fallback recovery can run`() {
        var dialogOpen = true
        var closeCalls = 0
        var restSawOpenDialog = false
        val unmoved = UnmovedEnergyRecoveries()

        val recovered =
            recoverEnergyAndConfirmTurn(
                day = 15,
                unmoved = unmoved,
                tryOuting = {
                    com.steve1316.uma_android_automation.bot.completeEventProgressDateOuting(
                        dialogStillOpen = { dialogOpen },
                        stillOnMainScreen = { false },
                        closeOpenDialog = {
                            closeCalls++
                            dialogOpen = false
                            true
                        },
                    )
                },
                rest = {
                    restSawOpenDialog = dialogOpen
                    !dialogOpen
                },
                raceDay = { false },
                turnMoved = { true },
                warn = {},
                reopenFrozenGame = { false },
                stop = { throw AssertionError("unexpected stop: $it") },
            )

        assertTrue(recovered)
        assertEquals(1, closeCalls, "open dialog after failed Event Progress tap must be closed")
        assertFalse(restSawOpenDialog, "fallback Rest must never execute while the dialog is still open")

        // When no dialog is open but the screen stayed on Main, return false without clicking Close/Cancel.
        var unexpectedClose = 0
        assertFalse(
            com.steve1316.uma_android_automation.bot.completeEventProgressDateOuting(
                dialogStillOpen = { false },
                stillOnMainScreen = { true },
                closeOpenDialog = {
                    unexpectedClose++
                    true
                },
            ),
        )
        assertEquals(0, unexpectedClose)

        // When both dialog closed and Main screen left, return true without closing.
        assertTrue(
            com.steve1316.uma_android_automation.bot.completeEventProgressDateOuting(
                dialogStillOpen = { false },
                stillOnMainScreen = { false },
                closeOpenDialog = {
                    unexpectedClose++
                    true
                },
            ),
        )
        assertEquals(0, unexpectedClose)
    }

    @Test
    fun `exact pre-debut read followed by inexact read preserves turn instead of resetting to turn 1 and pre-hook exact read survives same-turn inexact read`() {
        // 1. Fresh career: exact Turn 6 then same-turn inexact read stays on Turn 6 with no bogus date-change re-init.
        val tracker = GrandConcertPreDebutTracker(freshCareer = true)
        val date = com.steve1316.uma_android_automation.types.GameDate(day = 1)
        assertTrue(date.applyParsedDay(tracker.resolveParsedDay(6, exact = true), exact = true))
        assertEquals(6, date.day)
        val sameTurnResolved = tracker.resolveParsedDay(12, exact = false)
        assertEquals(6, sameTurnResolved, "same-turn inexact read after exact Turn 6 must stay at Turn 6, not reset to Turn 1")
        val sameTurnSuperChanged = date.applyParsedDay(sameTurnResolved, exact = false)
        assertFalse(tracker.onDateRead(date, prevDay = 6, prevObserved = true, superChanged = sameTurnSuperChanged))

        // 2. Exact Turn 6 -> step advance -> inexact read advances to Turn 7 (never Turn 1).
        val tracker2 = GrandConcertPreDebutTracker(freshCareer = true)
        val date2 = com.steve1316.uma_android_automation.types.GameDate(day = 1)
        assertTrue(date2.applyParsedDay(tracker2.resolveParsedDay(6, exact = true), exact = true))
        tracker2.noteStepAdvanced()
        val nextResolved = tracker2.resolveParsedDay(12, exact = false)
        assertEquals(7, nextResolved, "inexact read after exact Turn 6 + 1 step must advance to Turn 7")
        val nextSuperChanged = date2.applyParsedDay(nextResolved, exact = false)
        assertTrue(tracker2.onDateRead(date2, prevDay = 6, prevObserved = true, superChanged = nextSuperChanged))
        assertTrue(tracker2.isFreshTrackedTurn())

        // 3. Exact post-debut Turn 13 followed by transient inexact Pre-Debut read must not reset to Turn 1 or claim fresh tracked pre-debut.
        val tracker3 = GrandConcertPreDebutTracker(freshCareer = true)
        assertEquals(13, tracker3.resolveParsedDay(13, exact = true))
        val glitchResolved = tracker3.resolveParsedDay(12, exact = false)
        assertEquals(12, glitchResolved)
        assertFalse(tracker3.isFreshTrackedTurn(), "post-debut inexact Pre-Debut glitch must not re-arm fresh pre-debut Turn 1 tracking")

        // 4. Same-turn preserveFreshPreHookDateRead restores exact Turn 12 (bIsPreDebut=false) when follow-up read is inexact.
        val preHookDate = com.steve1316.uma_android_automation.types.GameDate(day = 1)
        assertTrue(preHookDate.applyParsedDay(12, exact = true))
        assertFalse(preHookDate.bIsPreDebut)
        preHookDate.applyParsedDay(12, exact = false)
        assertFalse(preHookDate.lastUpdateDayExact)
        assertTrue(preHookDate.bIsPreDebut)
        com.steve1316.uma_android_automation.bot.preserveFreshPreHookDateRead(preHookDate, preHookFresh = true, preHookDayExact = true)
        assertTrue(preHookDate.lastUpdateSucceeded)
        assertTrue(preHookDate.lastUpdateDayExact, "preserveFreshPreHookDateRead must keep pre-hook exact flag over a same-turn inexact read")
        assertFalse(preHookDate.bIsPreDebut, "preserveFreshPreHookDateRead must restore exact Debut Day state")

        // 5. Same-turn preserveFreshPreHookDateRead restores exact Finale Turn 74 when follow-up read falls back to inexact 73.
        val finaleDate = com.steve1316.uma_android_automation.types.GameDate(day = 1)
        assertTrue(finaleDate.applyParsedDay(74, exact = true))
        val preHookFinaleDay = finaleDate.day
        finaleDate.applyParsedDay(73, exact = false)
        assertEquals(73, finaleDate.day)
        assertFalse(finaleDate.lastUpdateDayExact)
        com.steve1316.uma_android_automation.bot.preserveFreshPreHookDateRead(finaleDate, preHookFresh = true, preHookDayExact = true, preHookDay = preHookFinaleDay)
        assertEquals(74, finaleDate.day)
        assertTrue(finaleDate.lastUpdateDayExact)
    }

    @Test
    fun `Grand Concert checks configured turn stops before opening Lessons shop so a stop turn spends zero Performance Points`() {
        // Behavioral check 1: Turn 72 with Stop Before Finals raises stop before openShop runs.
        var shopOpened = 0
        var stoppedBeforeFinals = false
        try {
            com.steve1316.uma_android_automation.bot.campaigns.GrandConcert.gateLessonShopWithTurnStops(
                dateReadFresh = true,
                checkTurnStops = { fresh ->
                    if (com.steve1316.uma_android_automation.bot.shouldStopBeforeFinals(72, initialTurn = 1, dateReadFresh = fresh)) {
                        throw InterruptedException("stop before finals")
                    }
                },
                openShop = { shopOpened++ },
            )
        } catch (_: InterruptedException) {
            stoppedBeforeFinals = true
        }
        assertTrue(stoppedBeforeFinals, "Turn 72 Stop Before Finals must stop before opening Lessons")
        assertEquals(0, shopOpened, "Lessons must not open on a Stop Before Finals turn")

        // Behavioral check 2: Turn 25 with Stop at Date raises stop before openShop runs.
        var stoppedAtDate = false
        try {
            com.steve1316.uma_android_automation.bot.campaigns.GrandConcert.gateLessonShopWithTurnStops(
                dateReadFresh = true,
                checkTurnStops = { fresh ->
                    if (com.steve1316.uma_android_automation.bot.shouldStopAtDate(25, targetDay = 25, initialTurn = 1, dateReadFresh = fresh)) {
                        throw InterruptedException("stop at date")
                    }
                },
                openShop = { shopOpened++ },
            )
        } catch (_: InterruptedException) {
            stoppedAtDate = true
        }
        assertTrue(stoppedAtDate, "Turn 25 Stop at Date must stop before opening Lessons")
        assertEquals(0, shopOpened, "Lessons must not open on a Stop at Date turn")

        // Behavioral check 3: Resumed career starting ON Turn 25 (initialTurn = 25) does not stop and opens Lessons normally.
        com.steve1316.uma_android_automation.bot.campaigns.GrandConcert.gateLessonShopWithTurnStops(
            dateReadFresh = true,
            checkTurnStops = { fresh ->
                if (com.steve1316.uma_android_automation.bot.shouldStopAtDate(25, targetDay = 25, initialTurn = 25, dateReadFresh = fresh)) {
                    throw InterruptedException("unexpected stop on resumed turn")
                }
            },
            openShop = { shopOpened++ },
        )
        assertEquals(1, shopOpened, "resumed turn matching Stop at Date target must still open Lessons")

        val gcSrc = source("android/app/src/main/java/com/steve1316/uma_android_automation/bot/campaigns/GrandConcert.kt")
        val hook = method(gcSrc, "override fun onBeforeMainScreenUpdate()")
        val gateIdx = hook.indexOf("shouldOpenLessonShopForDate(")
        val stopIdx = hook.indexOf("checkConfiguredTurnStops(dateReadFresh = date.lastUpdateSucceeded)")
        val incIdx = hook.indexOf("lessonVisitsThisRun++")
        val tapIdx = hook.indexOf("\"gc_open_lessons\"")
        assertTrue(
            gateIdx in 0 until stopIdx && stopIdx < incIdx && incIdx < tapIdx,
            "onBeforeMainScreenUpdate must run checkConfiguredTurnStops after shouldOpenLessonShopForDate and before incrementing visits or opening Lessons",
        )
    }

    @Test
    fun `unopened Grand Concert lesson shop rolls back visit count and day without tapping Back on Main screen`() {
        assertEquals(
            com.steve1316.uma_android_automation.bot.campaigns.GrandConcert.LessonShopVisitOutcome.ROLLBACK_NOT_OPENED,
            com.steve1316.uma_android_automation.bot.campaigns.GrandConcert.classifyLessonShopOpenResult(
                tapDispatched = false,
                listOpened = false,
                stillOnMainScreen = true,
            ),
            "rejected tap must roll back visit count and day without tapping exitLessonShop",
        )
        assertEquals(
            com.steve1316.uma_android_automation.bot.campaigns.GrandConcert.LessonShopVisitOutcome.ROLLBACK_NOT_OPENED,
            com.steve1316.uma_android_automation.bot.campaigns.GrandConcert.classifyLessonShopOpenResult(
                tapDispatched = true,
                listOpened = false,
                stillOnMainScreen = true,
            ),
            "swallowed tap still on Main screen must roll back so the turn stays eligible",
        )
        assertEquals(
            com.steve1316.uma_android_automation.bot.campaigns.GrandConcert.LessonShopVisitOutcome.EXIT_UNREADABLE,
            com.steve1316.uma_android_automation.bot.campaigns.GrandConcert.classifyLessonShopOpenResult(
                tapDispatched = true,
                listOpened = false,
                stillOnMainScreen = false,
            ),
            "unreadable open shop away from Main screen must keep the visit marked and exit",
        )
        assertEquals(
            com.steve1316.uma_android_automation.bot.campaigns.GrandConcert.LessonShopVisitOutcome.SPEND_AND_EXIT,
            com.steve1316.uma_android_automation.bot.campaigns.GrandConcert.classifyLessonShopOpenResult(
                tapDispatched = true,
                listOpened = true,
                stillOnMainScreen = false,
            ),
            "opened lesson list must run spend and exit",
        )

        val gameSrc = source("android/app/src/main/java/com/steve1316/uma_android_automation/bot/Game.kt")
        assertTrue(
            gameSrc.contains("fun tapCoordinate(x: Double, y: Double, label: String, taps: Int = 1, ignoreWaiting: Boolean = false): Boolean"),
            "Game.tapCoordinate must return Boolean so callers can roll back on rejected tap dispatch",
        )
        val gcSrc = source("android/app/src/main/java/com/steve1316/uma_android_automation/bot/campaigns/GrandConcert.kt")
        val hook = method(gcSrc, "override fun onBeforeMainScreenUpdate()")
        assertTrue(hook.contains("val tapped =") && hook.contains("gc_open_lessons"), "onBeforeMainScreenUpdate must inspect the gc_open_lessons tap result")
        assertTrue(hook.contains("classifyLessonShopOpenResult("), "onBeforeMainScreenUpdate must classify tap/list/Main-screen state before counting the visit")
        assertTrue(hook.contains("lessonVisitsThisRun = prevVisits") && hook.contains("lastLessonVisitDay = prevLessonVisitDay"), "unopened shop must roll back visit count and lastLessonVisitDay")
    }

    @Test
    fun `pre-dispatch interrupt rolls back Grand Concert lesson visit and late-opening shop exits instead of rolling back`() {
        // 1. Pre-dispatch interrupt (dispatchTap throws before returning): rolls back persisted visit state and rethrows.
        var rollbacks = 0
        var afterCalls = 0
        var caughtPre = false
        try {
            com.steve1316.uma_android_automation.bot.campaigns.GrandConcert.runLessonShopTapWithPreDispatchRollback(
                dispatchTap = { throw InterruptedException("stopped before dispatch") },
                afterDispatch = { afterCalls++ },
                rollback = { rollbacks++ },
            )
        } catch (_: InterruptedException) {
            caughtPre = true
        }
        assertTrue(caughtPre)
        assertEquals(1, rollbacks, "pre-dispatch interrupt must roll back the pre-persisted visit")
        assertEquals(0, afterCalls)

        // 2. Post-dispatch interrupt (afterDispatch throws after tap returned true): keeps persisted visit intact.
        var caughtPost = false
        try {
            com.steve1316.uma_android_automation.bot.campaigns.GrandConcert.runLessonShopTapWithPreDispatchRollback(
                dispatchTap = { true },
                afterDispatch = {
                    afterCalls++
                    throw InterruptedException("stopped during post-tap wait")
                },
                rollback = { rollbacks++ },
            )
        } catch (_: InterruptedException) {
            caughtPost = true
        }
        assertTrue(caughtPost)
        assertEquals(1, rollbacks, "post-dispatch interrupt must not roll back a tap that already landed")
        assertEquals(1, afterCalls)

        // 3. Dispatch returned false: does not run afterDispatch and returns false for caller rollback.
        assertFalse(
            com.steve1316.uma_android_automation.bot.campaigns.GrandConcert.runLessonShopTapWithPreDispatchRollback(
                dispatchTap = { false },
                afterDispatch = { afterCalls++ },
                rollback = { rollbacks++ },
            ),
        )
        assertEquals(1, afterCalls)
        assertEquals(1, rollbacks)

        // 3. Late-opening shop recheck: Main gone after brief wait -> true (exit instead of rolling back); still Main -> false.
        var waits = 0
        assertTrue(
            com.steve1316.uma_android_automation.bot.campaigns.GrandConcert.confirmLateLessonShopOpen(
                waitBeforeRecheck = { waits++ },
                isMainScreen = { false },
            ),
        )
        assertEquals(1, waits)
        assertFalse(
            com.steve1316.uma_android_automation.bot.campaigns.GrandConcert.confirmLateLessonShopOpen(
                waitBeforeRecheck = { waits++ },
                isMainScreen = { true },
            ),
        )
        assertEquals(2, waits)

        val gcSrc = source("android/app/src/main/java/com/steve1316/uma_android_automation/bot/campaigns/GrandConcert.kt")
        val hook = method(gcSrc, "override fun onBeforeMainScreenUpdate()")
        assertTrue(
            hook.contains("runLessonShopTapWithPreDispatchRollback("),
            "onBeforeMainScreenUpdate must roll back pre-persisted visit state if interrupted before tap dispatch",
        )
        assertTrue(
            hook.contains("confirmLateLessonShopOpen("),
            "ROLLBACK_NOT_OPENED after a dispatched tap must recheck once so a late-opening shop is closed instead of left open",
        )
    }

    @Test
    fun `late-opening lesson shop recheck requires Lesson list presence instead of treating any non-Main frame as open`() {
        var waits = 0
        assertFalse(
            com.steve1316.uma_android_automation.bot.campaigns.GrandConcert.confirmLateLessonShopOpen(
                waitBeforeRecheck = { waits++ },
                isMainScreen = { false },
                isLessonListPresent = { false },
            ),
            "transient dialog or template miss with no Lesson list must roll back instead of tapping Lesson Back",
        )
        assertEquals(1, waits)
        assertTrue(
            com.steve1316.uma_android_automation.bot.campaigns.GrandConcert.confirmLateLessonShopOpen(
                waitBeforeRecheck = { waits++ },
                isMainScreen = { false },
                isLessonListPresent = { true },
            ),
            "Main gone with Lesson list positively present proves the shop opened late",
        )
        assertEquals(2, waits)

        val gcSrc = source("android/app/src/main/java/com/steve1316/uma_android_automation/bot/campaigns/GrandConcert.kt")
        val hook = method(gcSrc, "override fun onBeforeMainScreenUpdate()")
        assertTrue(
            hook.contains("isLessonListPresent = { isGrandConcertLessonListPresent() }"),
            "onBeforeMainScreenUpdate must verify Lesson list presence before treating a late open as successful",
        )
    }

    @Test
    fun `inexact Finale date read after a Turn 74 lesson visit does not clamp visit marks down to 73 or reopen Lessons on Turn 74`() {
        val cycle = GrandConcertCycle()
        var lastNoBuy = 74
        var lastVisited = 74

        // Inexact Finale read (day=73, exact=false) after a failed training/race on Turn 74 must NOT clamp marks down to 73.
        assertFalse(
            com.steve1316.uma_android_automation.bot.campaigns.GrandConcert.shouldClampLessonVisitMarks(
                dateReadFresh = true,
                dateDayExact = false,
            ),
            "inexact Finale read must not clamp a recorded Turn 74 visit down to 73",
        )
        assertFalse(
            com.steve1316.uma_android_automation.bot.campaigns.GrandConcert.shouldClampLessonVisitMarks(
                dateReadFresh = false,
                dateDayExact = true,
            ),
            "failed date read must not clamp recorded visit marks",
        )
        if (com.steve1316.uma_android_automation.bot.campaigns.GrandConcert.shouldClampLessonVisitMarks(true, false)) {
            lastNoBuy = cycle.noBuyMarkAfterDateRead(lastNoBuy, 73)
            lastVisited = cycle.noBuyMarkAfterDateRead(lastVisited, 73)
        }
        assertEquals(74, lastNoBuy)
        assertEquals(74, lastVisited)

        // Subsequent exact Turn 74 read sees visit already recorded and refuses a second visit on Turn 74.
        assertFalse(
            com.steve1316.uma_android_automation.bot.campaigns.GrandConcert.shouldOpenLessonShopForDate(
                dayObserved = true,
                dayExact = true,
                dateReadFresh = true,
                visitDay = 74,
                lastNoBuyVisitDay = lastNoBuy,
                visitsThisRun = 1,
                lastVisitedDay = lastVisited,
            ),
            "second exact Turn 74 read must not reopen the Lessons shop",
        )

        // A genuine exact earlier turn read still clamps normally.
        assertTrue(
            com.steve1316.uma_android_automation.bot.campaigns.GrandConcert.shouldClampLessonVisitMarks(
                dateReadFresh = true,
                dateDayExact = true,
            ),
        )
        assertEquals(35, cycle.noBuyMarkAfterDateRead(36, 35))

        val gcSrc = source("android/app/src/main/java/com/steve1316/uma_android_automation/bot/campaigns/GrandConcert.kt")
        val updateDate = method(gcSrc, "override fun updateDate(")
        assertTrue(
            updateDate.contains("if (shouldClampLessonVisitMarks(date.lastUpdateSucceeded, date.lastUpdateDayExact)) {"),
            "updateDate must gate noBuyMarkAfterDateRead clamps on shouldClampLessonVisitMarks",
        )
    }

    @Test
    fun `Stop Before Finals backtracks across earlier unreadable turns when first fresh read lands on turn 72 or later`() {
        // Behavioral check: started on Turn 71 (date unreadable, 1 turn advance observed), first fresh read on Turn 72 -> seeds 71 < 72 and stops.
        val backtracker = com.steve1316.uma_android_automation.bot.InexactPreDebutStopBacktracker()
        backtracker.noteTurnAdvanced()
        val seededFrom71 =
            com.steve1316.uma_android_automation.bot.seedStopInitialTurn(
                initialTurn = -1,
                currentDay = 72,
                dayObserved = true,
                inexactPreDebutTurnsObserved = backtracker.priorObservedTurns(),
            )
        assertEquals(71, seededFrom71)
        assertTrue(com.steve1316.uma_android_automation.bot.shouldStopBeforeFinals(72, seededFrom71, dateReadFresh = true))

        // Started on Turn 72 (0 prior advances) -> seeds 72 and does not stop.
        val seededFrom72 =
            com.steve1316.uma_android_automation.bot.seedStopInitialTurn(
                initialTurn = -1,
                currentDay = 72,
                dayObserved = true,
                inexactPreDebutTurnsObserved = 0,
            )
        assertEquals(72, seededFrom72)
        assertFalse(com.steve1316.uma_android_automation.bot.shouldStopBeforeFinals(72, seededFrom72, dateReadFresh = true))

        // Started on Turn 72 with 1 unread turn advance, first fresh read on Turn 73 -> seeds 72 >= 72 and does not stop.
        val seededFrom72At73 =
            com.steve1316.uma_android_automation.bot.seedStopInitialTurn(
                initialTurn = -1,
                currentDay = 73,
                dayObserved = true,
                inexactPreDebutTurnsObserved = 1,
            )
        assertEquals(72, seededFrom72At73)
        assertFalse(com.steve1316.uma_android_automation.bot.shouldStopBeforeFinals(73, seededFrom72At73, dateReadFresh = true))

        // Production wiring: checkFinalsStop passes inexactPreDebutStopBacktracker.priorObservedTurns() without resetting it ahead of checkStopAtDate.
        val campaignSrc = source("android/app/src/main/java/com/steve1316/uma_android_automation/bot/Campaign.kt")
        val finalsFn = method(campaignSrc, "open fun checkFinalsStop(")
        assertTrue(
            finalsFn.contains("inexactPreDebutStopBacktracker.priorObservedTurns()"),
            "checkFinalsStop must seed initial turn using priorObservedTurns() from inexactPreDebutStopBacktracker",
        )
        assertFalse(
            finalsFn.contains("inexactPreDebutStopBacktracker.reset()"),
            "checkFinalsStop runs before checkStopAtDate and must leave reset() to checkStopAtDate",
        )
    }

    @Test
    fun `Stop Before Finals does not trigger falsely when backtracking across an inexact Finale fallback after a Turn 72 resume`() {
        // Resumed on Turn 72 with 2 failed reads, then inexact Finale fallback (day=73, exact=false) on a 75-turn scenario:
        // upper bound 75 - 2 = 73 >= 72, so seeding defers (-1) and Stop Before Finals does NOT trigger falsely.
        val deferred =
            com.steve1316.uma_android_automation.bot.seedStopInitialTurn(
                initialTurn = -1,
                currentDay = 73,
                dayObserved = true,
                inexactPreDebutTurnsObserved = 2,
                dayExact = false,
                maxInexactFinaleDay = 75,
            )
        assertEquals(-1, deferred, "inexact Finale read with 2 prior turns must not claim a start before Turn 72")
        assertFalse(com.steve1316.uma_android_automation.bot.shouldStopBeforeFinals(73, deferred, dateReadFresh = true))

        // 4 prior turns before an inexact Finale read on a 75-turn scenario proves start <= 71 < 72, so Stop Before Finals still fires.
        val provenPreFinals =
            com.steve1316.uma_android_automation.bot.seedStopInitialTurn(
                initialTurn = -1,
                currentDay = 73,
                dayObserved = true,
                inexactPreDebutTurnsObserved = 4,
                dayExact = false,
                maxInexactFinaleDay = 75,
            )
        assertEquals(71, provenPreFinals)
        assertTrue(com.steve1316.uma_android_automation.bot.shouldStopBeforeFinals(73, provenPreFinals, dateReadFresh = true))

        // Grandmasters Finale (78 turns): 5 prior turns still allows Turn 72+ resume (78 - 5 = 73 >= 72), while 7 proves <= 71.
        assertEquals(
            -1,
            com.steve1316.uma_android_automation.bot.seedStopInitialTurn(
                initialTurn = -1,
                currentDay = 73,
                dayObserved = true,
                inexactPreDebutTurnsObserved = 5,
                dayExact = false,
                maxInexactFinaleDay = 78,
            ),
        )
        assertEquals(
            71,
            com.steve1316.uma_android_automation.bot.seedStopInitialTurn(
                initialTurn = -1,
                currentDay = 73,
                dayObserved = true,
                inexactPreDebutTurnsObserved = 7,
                dayExact = false,
                maxInexactFinaleDay = 78,
            ),
        )

        // Exact Turn 73 read after 2 prior turns still proves Turn 71 and triggers Stop Before Finals.
        assertEquals(
            71,
            com.steve1316.uma_android_automation.bot.seedStopInitialTurn(
                initialTurn = -1,
                currentDay = 73,
                dayObserved = true,
                inexactPreDebutTurnsObserved = 2,
                dayExact = true,
                maxInexactFinaleDay = 75,
            ),
        )

        val campaignSrc = source("android/app/src/main/java/com/steve1316/uma_android_automation/bot/Campaign.kt")
        val finalsFn = method(campaignSrc, "open fun checkFinalsStop(")
        assertTrue(
            finalsFn.contains("dayExact = date.lastUpdateDayExact"),
            "checkFinalsStop must pass date.lastUpdateDayExact into seedStopInitialTurn so inexact Finale reads use the Finale upper bound",
        )
    }

    /** One declaration: up to the blank line that follows it. */
    private fun declaration(source: String, signature: String): String {
        val start = source.indexOf(signature)
        assertTrue(start > 0, "missing $signature")
        return source.substring(start, source.indexOf("\n\n", start))
    }

    private fun method(source: String, signature: String): String {
        val start = source.indexOf(signature)
        assertTrue(start > 0, "missing $signature")
        return source.substring(start, source.indexOf("\n    }\n", start))
    }

    private fun source(relative: String): String {
        var dir: File? = File(System.getProperty("user.dir") ?: ".").absoluteFile
        while (dir != null) {
            val file = File(dir, relative)
            if (file.isFile) return file.readText().replace("\r\n", "\n")
            dir = dir.parentFile
        }
        error("source file not found: $relative")
    }
}
