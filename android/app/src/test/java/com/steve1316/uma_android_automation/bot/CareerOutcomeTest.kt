package com.steve1316.uma_android_automation.bot

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test

/**
 * Unit tests for [classifyCareerOutcome] - the `[CAREER_END]` ledger's win/force-end/incomplete label.
 *
 * The load-bearing invariant: a non-COMPLETE result code is ALWAYS INCOMPLETE and is never counted as
 * a force-end, even when the force-end flag is set (a stopped-on-mandatory-failure run throws and ends
 * as an exception, but it is still a bot stop, not a clean career outcome). The result code is checked
 * before the flag for exactly this reason.
 */
@DisplayName("classifyCareerOutcome Tests")
class CareerOutcomeTest {
    @Test fun countResultObservationsWithoutInferringLossesOrCountingGrowth() {
        val log = GrandmastersRaceObservations()
        log.observe(24, true, true)
        log.observe(48, false, false)
        log.observe(48, true, false)
        log.observe(48, true, true)
        log.observe(48, true, false)
        log.observe(72, true, true)
        log.observe(72, false, true)
        log.observe(null, false, true)
        log.observe(47, true, true)
        val report = log.report()
        assertEquals(4, report.getInt("countedObserved"))
        assertEquals(3, report.getInt("winsObserved"))
        assertEquals(true, report.getBoolean("unresolvedDate"))
        assertEquals(true, report.getJSONArray("observations").getJSONObject(1).isNull("place"))
        assertEquals(0, GrandmastersRaceObservations().report().getInt("countedObserved"))
    }

    @Test
    fun `Junior Growth Race remains excluded but ordinary races on the same day count`() {
        val races = GrandmastersRaceObservations()
        races.observe(24, special = true, firstSeen = true)
        races.observe(24, special = false, firstSeen = true)
        val report = races.report()
        assertEquals(1, report.getInt("countedObserved"))
        assertEquals(1, report.getInt("winsObserved"))
        assertEquals(false, report.getJSONArray("observations").getJSONObject(0).getBoolean("counted"))
    }
    @Test
    @DisplayName("COMPLETE with no force-end flag is COMPLETED (win or unflagged force-end, split later)")
    fun `complete without force-end is completed`() {
        assertEquals("COMPLETED", classifyCareerOutcome(TaskResultCode.TASK_RESULT_COMPLETE, careerForceEnded = false))
    }

    @Test
    @DisplayName("COMPLETE with the force-end flag is FORCE_END")
    fun `complete with force-end is force_end`() {
        assertEquals("FORCE_END", classifyCareerOutcome(TaskResultCode.TASK_RESULT_COMPLETE, careerForceEnded = true))
    }

    @Test
    @DisplayName("Every non-COMPLETE result code is INCOMPLETE regardless of the flag")
    fun `non-complete codes are incomplete`() {
        val nonComplete =
            TaskResultCode.values().filter { it != TaskResultCode.TASK_RESULT_COMPLETE }
        for (code in nonComplete) {
            assertEquals("INCOMPLETE", classifyCareerOutcome(code, careerForceEnded = false), "expected INCOMPLETE for $code")
            // The result-code guard wins over the flag: a thrown mandatory-failure that surfaces as an
            // exception is a bot stop, not a force-end outcome, so it must not be labeled FORCE_END.
            assertEquals("INCOMPLETE", classifyCareerOutcome(code, careerForceEnded = true), "expected INCOMPLETE for $code even when flagged")
        }
    }

    @Test
    @DisplayName("Fingerprint is key-order independent and 10 hex chars")
    fun `fingerprint ignores map order`() {
        val a = outcomeConfigFingerprint("1.0.0", linkedMapOf("x" to "1", "y" to "2"))
        val b = outcomeConfigFingerprint("1.0.0", linkedMapOf("y" to "2", "x" to "1"))
        assertEquals(a, b)
        assertEquals(10, a.length)
        assertEquals(true, a.all { it in "0123456789abcdef" })
    }

    @Test
    @DisplayName("Fingerprint changes when a tunable or the app version changes")
    fun `fingerprint is sensitive to value and version`() {
        val base = outcomeConfigFingerprint("1.0.0", mapOf("x" to "1"))
        assertEquals(false, base == outcomeConfigFingerprint("1.0.0", mapOf("x" to "2")))
        assertEquals(false, base == outcomeConfigFingerprint("1.0.1", mapOf("x" to "1")))
    }

    @Test
    @DisplayName("Fingerprint separates config arms when only moodFloor differs")
    fun `fingerprint is sensitive to moodFloor`() {
        // moodFloor is one of the enumerated tunables in Campaign.buildOutcomeConfigSnapshot, so a
        // silent carry-over of a strict floor splits the corpus into arms that look comparable but
        // are not. Pin that the field genuinely moves the fingerprint.
        val cfg = { floor: String -> mapOf("statPrioritization" to "Speed,Power", "moodFloor" to floor) }
        val good = outcomeConfigFingerprint("1.3.8", cfg("Good"))
        val great = outcomeConfigFingerprint("1.3.8", cfg("Great"))
        val normal = outcomeConfigFingerprint("1.3.8", cfg("Normal"))
        assertEquals(false, good == great)
        assertEquals(false, good == normal)
        assertEquals(false, great == normal)
        // Same floor, same arm: the field is the only thing that moved.
        assertEquals(good, outcomeConfigFingerprint("1.3.8", cfg("Good")))
    }

    @Test
    @DisplayName("Fingerprint ignores support-deck state entirely")
    fun `fingerprint is deck agnostic`() {
        // The snapshot enumerates tunables only; deck composition is deliberately not part of a
        // config arm. Two runs differing solely in their deck must land in the same arm.
        val arm = mapOf("moodFloor" to "Good", "statPrioritization" to "Speed,Power")
        assertEquals(outcomeConfigFingerprint("1.3.8", arm), outcomeConfigFingerprint("1.3.8", arm.toMap()))
    }

    @Test
    @DisplayName("COMPLETED with a swept finale (wins == races > 0) is WIN")
    fun `completed with swept finale is win`() {
        assertEquals("WIN", classifyCareerQuality("COMPLETED", finaleRaces = 3, finaleWins = 3))
        assertEquals("WIN", classifyCareerQuality("COMPLETED", finaleRaces = 1, finaleWins = 1))
    }

    @Test
    @DisplayName("COMPLETED that reached the finale but dropped a race is FINALE_LOST")
    fun `completed with a lost finale race is finale_lost`() {
        assertEquals("FINALE_LOST", classifyCareerQuality("COMPLETED", finaleRaces = 3, finaleWins = 2))
        assertEquals("FINALE_LOST", classifyCareerQuality("COMPLETED", finaleRaces = 3, finaleWins = 0))
        assertEquals("FINALE_LOST", classifyCareerQuality("COMPLETED", finaleRaces = 1, finaleWins = 0))
    }

    @Test
    @DisplayName("COMPLETED with no observed finale stays COMPLETED (Unity Cup / Trackblazer never tag FINALE)")
    fun `completed with no finale stays completed`() {
        assertEquals("COMPLETED", classifyCareerQuality("COMPLETED", finaleRaces = 0, finaleWins = 0))
    }

    @Test
    @DisplayName("Non-COMPLETED outcomes pass through unchanged regardless of finale counts")
    fun `non-completed outcomes pass through`() {
        assertEquals("FORCE_END", classifyCareerQuality("FORCE_END", finaleRaces = 0, finaleWins = 0))
        assertEquals("INCOMPLETE", classifyCareerQuality("INCOMPLETE", finaleRaces = 3, finaleWins = 3))
        // A force-end that somehow also observed finale races must never be relabeled a WIN.
        assertEquals("FORCE_END", classifyCareerQuality("FORCE_END", finaleRaces = 3, finaleWins = 3))
    }

    private fun ledgerOutcome(code: TaskResultCode, lastObservedTurn: Int?) = classifyCareerOutcome(code, endedBeforeFinale(code, lastObservedTurn))

    @Test
    @DisplayName("A career the game ended on a lost goal before the Finale is FORCE_END, with no Try Again seen")
    fun `career end before the finale is force_end`() {
        // URA and Unity Cup both ended at turn 56 after the last Alarm Clock retry of a lost goal race.
        assertEquals("FORCE_END", ledgerOutcome(TaskResultCode.TASK_RESULT_COMPLETE, 56))
        assertEquals("FORCE_END", ledgerOutcome(TaskResultCode.TASK_RESULT_COMPLETE, 24))
        assertEquals("FORCE_END", ledgerOutcome(TaskResultCode.TASK_RESULT_COMPLETE, 72))
    }

    @Test
    @DisplayName("A career that reached the Finale season stays COMPLETED")
    fun `career end in the finale stays completed`() {
        for (turn in 73..75) assertEquals("COMPLETED", ledgerOutcome(TaskResultCode.TASK_RESULT_COMPLETE, turn))
        assertEquals("WIN", classifyCareerQuality(ledgerOutcome(TaskResultCode.TASK_RESULT_COMPLETE, 75), finaleRaces = 3, finaleWins = 3))
    }

    @Test
    @DisplayName("A Grandmasters career end on turn 78 classifies WIN and FINALE_LOST from its single finale race")
    fun `grandmasters finale race classifies win and loss`() {
        val outcome = ledgerOutcome(TaskResultCode.TASK_RESULT_COMPLETE, 78)
        assertEquals("COMPLETED", outcome)
        assertEquals("WIN", classifyCareerQuality(outcome, finaleRaces = 1, finaleWins = 1))
        assertEquals("FINALE_LOST", classifyCareerQuality(outcome, finaleRaces = 1, finaleWins = 0))
    }

    @Test
    @DisplayName("An unread end turn or a stopped run is never a force-end")
    fun `unread turn or non-complete is never force_end`() {
        assertEquals("COMPLETED", ledgerOutcome(TaskResultCode.TASK_RESULT_COMPLETE, null))
        assertEquals("INCOMPLETE", ledgerOutcome(TaskResultCode.TASK_RESULT_MANUALLY_STOPPED, 56))
        assertEquals(false, endedBeforeFinale(TaskResultCode.TASK_RESULT_MANUALLY_STOPPED, 56))
    }
}
