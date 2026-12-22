package com.steve1316.uma_android_automation.bot

import com.steve1316.uma_android_automation.types.Mood
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.File

class GrandmastersTurnEconomyTest {
    private fun recover(
        mood: Mood = Mood.NORMAL,
        floor: Mood = Mood.GOOD,
        first: Boolean = false,
        summer: Boolean = false,
        failed: Boolean = false,
        chainComplete: Boolean = false,
        dateCompleted: Boolean = false,
        pg: Boolean = true,
        energy: Int = 60,
        icon: Boolean = true,
        wins: Boolean = true,
        calls: MutableList<String> = mutableListOf(),
    ): Boolean =
        GrandmastersPolicy.shouldRecoverMoodInGrandmasters(
            mood = mood,
            moodFloor = floor,
            firstTrainingCheck = first,
            recreationAttemptFailedThisTurn = failed,
            recreationChainComplete = chainComplete,
            recreationDateCompleted = dateCompleted,
            canUsePgDatingRules = pg,
            energy = energy,
            isSummerRestAndRec = { summer },
            hasRecreationDateIcon = {
                calls.add("icon")
                icon
            },
            shouldAttemptDate = {
                calls.add("rank")
                wins
            },
        )

    @Test
    fun `first training guard and turn two without a date defer normal mood`() {
        val calls = mutableListOf<String>()
        assertFalse(recover(first = true, calls = calls))
        assertFalse(recover(pg = false, calls = calls))
        assertFalse(recover(mood = Mood.GOOD, calls = calls))
        assertFalse(recover(mood = Mood.GREAT, calls = calls))
        assertFalse(recover(mood = Mood.BAD, floor = Mood.BAD, calls = calls))
        assertTrue(calls.isEmpty())
        assertFalse(recover(icon = false, calls = calls))
        assertEquals(listOf("icon"), calls)
    }

    @Test
    fun `bad and awful below floor always recover even during summer or a failed date`() {
        val calls = mutableListOf<String>()
        for (mood in listOf(Mood.BAD, Mood.AWFUL)) {
            for (summer in listOf(false, true)) {
                assertTrue(recover(mood, summer = summer, calls = calls))
                assertTrue(recover(mood, first = true, summer = summer, failed = true, pg = false, energy = 100, icon = false, calls = calls))
            }
        }
        assertTrue(calls.isEmpty())
    }

    @Test
    fun `only a visible and preferred date can recover normal or good below floor`() {
        for ((mood, floor) in listOf(Mood.NORMAL to Mood.GOOD, Mood.GOOD to Mood.GREAT)) {
            val calls = mutableListOf<String>()
            assertFalse(recover(mood, floor, summer = true, calls = calls))
            assertFalse(recover(mood, floor, failed = true, calls = calls))
            assertFalse(recover(mood, floor, chainComplete = true, calls = calls))
            assertFalse(recover(mood, floor, dateCompleted = true, calls = calls))
            assertFalse(recover(mood, floor, pg = false, calls = calls))
            assertFalse(recover(mood, floor, energy = 76, calls = calls))
            assertTrue(calls.isEmpty())
            assertFalse(recover(mood, floor, icon = false, calls = calls))
            assertEquals(listOf("icon"), calls)
            calls.clear()
            assertFalse(recover(mood, floor, wins = false, calls = calls))
            assertEquals(listOf("icon", "rank"), calls)
            for (energy in listOf(60, 75)) {
                calls.clear()
                assertTrue(recover(mood, floor, energy = energy, calls = calls))
                assertEquals(listOf("icon", "rank"), calls)
            }
        }
    }

    @Test
    fun `first three date windows retain both boundaries`() {
        for ((completed, soft, hard) in listOf(Triple(0, 24, 34), Triple(1, 36, 46), Triple(2, 48, 56))) {
            fun pacing(turn: Int) = GrandmastersPolicy.evaluatePgDatePacing(turn, completed)
            assertEquals(PgDatePacingStatus.ON_PACE, pacing(soft - 1))
            assertEquals(PgDatePacingStatus.BEHIND_PACE, pacing(soft))
            assertEquals(PgDatePacingStatus.BEHIND_PACE, pacing(hard - 1))
            assertEquals(PgDatePacingStatus.URGENT_DEADLINE, pacing(hard))
        }
    }

    @Test
    fun `date four and five use distinct targets and deadlines through finale`() {
        fun pacing(turn: Int, completed: Int) =
            GrandmastersPolicy.evaluatePgDatePacing(turn, completed, enableDatingSchedule = false, mandatoryRaceTurns = setOf(72))

        assertEquals(PgDatePacingStatus.ON_PACE, pacing(57, 3))
        assertEquals(PgDatePacingStatus.BEHIND_PACE, pacing(58, 3))
        assertEquals(PgDatePacingStatus.BEHIND_PACE, pacing(66, 3))
        assertEquals(PgDatePacingStatus.URGENT_DEADLINE, pacing(67, 3))
        assertEquals(PgDatePacingStatus.ON_PACE, pacing(67, 4))
        for (turn in 68..77) {
            assertEquals(PgDatePacingStatus.URGENT_DEADLINE, pacing(turn, 3), "fourth date T$turn")
            val fifth = if (turn < 75) PgDatePacingStatus.BEHIND_PACE else PgDatePacingStatus.URGENT_DEADLINE
            assertEquals(fifth, pacing(turn, 4), "fifth date T$turn")
        }
    }

    @Test
    fun `mandatory Arima removes a playable slot and T78 cannot replace it`() {
        // Leave T70, T71 and T72 open, then mark T72 mandatory: three slots become two.
        val blocked = (73..77).toSet()
        fun pacing(mandatory: Set<Int>) = GrandmastersPolicy.evaluatePgDatePacing(70, 4, mandatoryRaceTurns = mandatory)
        assertEquals(PgDatePacingStatus.BEHIND_PACE, pacing(blocked))
        assertEquals(PgDatePacingStatus.URGENT_DEADLINE, pacing(blocked + 72))
        // T77 is usable: leave only T70, T71 and T77.
        assertEquals(PgDatePacingStatus.BEHIND_PACE, pacing((72..76).toSet()))
    }

    @Test
    fun `summer turns cannot supply missing date slots`() {
        // Only T60 and T77 are free outside Senior summer camp.
        val mandatory = (65..76).toSet()
        assertEquals(PgDatePacingStatus.URGENT_DEADLINE, GrandmastersPolicy.evaluatePgDatePacing(60, 4, mandatoryRaceTurns = mandatory))
        assertEquals(PgDatePacingStatus.ON_PACE, GrandmastersPolicy.evaluatePgDatePacing(60, 4, mandatoryRaceTurns = mandatory - 76))
    }

    @Test
    fun `schedule hold still wins over urgency until Pure Passion and completed or unknown never pace`() {
        fun scheduled(turn: Int, completed: Int?) = GrandmastersPolicy.evaluatePgDatePacing(turn, completed, enableDatingSchedule = true, purePassionTurn = 77)
        assertEquals(PgDatePacingStatus.HOLD_FOR_PURE_PASSION, scheduled(76, 4))
        assertEquals(PgDatePacingStatus.URGENT_DEADLINE, scheduled(77, 4))
        assertEquals(PgDatePacingStatus.URGENT_DEADLINE, scheduled(76, 3))
        assertEquals(PgDatePacingStatus.COMPLETE, scheduled(76, 5))
        assertEquals(PgDatePacingStatus.COMPLETE, scheduled(76, 6))
        assertEquals(PgDatePacingStatus.URGENT_DEADLINE, GrandmastersPolicy.evaluatePgDatePacing(76, 4, enableDatingSchedule = true, purePassionTurn = 0))
        assertEquals(PgDatePacingStatus.URGENT_DEADLINE, GrandmastersPolicy.evaluatePgDatePacing(76, 4, enableDatingSchedule = false, purePassionTurn = 77))
        assertEquals(PgDatePacingStatus.HOLD_FOR_PURE_PASSION, GrandmastersPolicy.evaluatePgDatePacing(77, 4, enableDatingSchedule = true, purePassionTurn = 78))
        assertEquals(PgDatePacingStatus.UNKNOWN, scheduled(76, null))
        assertEquals(PgDatePacingStatus.UNKNOWN, scheduled(0, 4))
        assertEquals(PgDatePacingStatus.UNKNOWN, GrandmastersPolicy.evaluatePgDatePacing(76, 4, pgTotalOutings = 7))
    }

    @Test
    fun `only GM opts out of the classic and senior late June prep block on T36 and T60`() {
        // Campaign construction requires Android. Check the dispatch point, not just the override.
        val bot = generateSequence(File(System.getProperty("user.dir") ?: ".").absoluteFile) { it.parentFile }
            .map { it.resolve("android/app/src/main/java/com/steve1316/uma_android_automation/bot") }
            .first { it.resolve("Campaign.kt").isFile }
        val base = bot.resolve("Campaign.kt").readText()
        val gm = bot.resolve("campaigns/Grandmasters.kt").readText()
        assertTrue(base.contains("protected open fun shouldForcePreSummerPrep(): Boolean = mustRestBeforeSummer"))
        val lateJune = "(date.year == DateYear.CLASSIC || date.year == DateYear.SENIOR) && date.month == DateMonth.JUNE && date.phase == DatePhase.LATE"
        assertTrue(base.contains("if (shouldForcePreSummerPrep() && $lateJune)"))
        assertTrue(gm.contains("override fun shouldForcePreSummerPrep(): Boolean = false"))
    }
}
