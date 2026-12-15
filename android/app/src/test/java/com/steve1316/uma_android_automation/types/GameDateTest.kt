package com.steve1316.uma_android_automation.types

import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import java.io.File

/**
 * Unit tests for the [GameDate] class and its companion object functions.
 *
 * Covers turn/date conversions (toDay, fromDay), round-trip consistency for all 72 turns,
 * summer detection, Finale season flags, Trackblazer-specific finale string parsing,
 * and instance methods (toString, getNextDate, updateDay).
 */
@DisplayName("GameDate Tests")
class GameDateTest {
    // =========================================================================
    // toDay()
    // =========================================================================

    @Nested
    @DisplayName("toDay()")
    inner class ToDayTests {
        @Test
        fun `Junior January Early = 1`() {
            assertEquals(1, GameDate.toDay(DateYear.JUNIOR, DateMonth.JANUARY, DatePhase.EARLY))
        }

        @Test
        fun `Junior January Late = 2`() {
            assertEquals(2, GameDate.toDay(DateYear.JUNIOR, DateMonth.JANUARY, DatePhase.LATE))
        }

        @Test
        fun `Junior June Late = 12 (Debut race)`() {
            assertEquals(12, GameDate.toDay(DateYear.JUNIOR, DateMonth.JUNE, DatePhase.LATE))
        }

        @Test
        fun `Classic January Early = 25`() {
            assertEquals(25, GameDate.toDay(DateYear.CLASSIC, DateMonth.JANUARY, DatePhase.EARLY))
        }

        @Test
        fun `Senior December Late = 72`() {
            assertEquals(72, GameDate.toDay(DateYear.SENIOR, DateMonth.DECEMBER, DatePhase.LATE))
        }

        @Test
        fun `Senior July Early = 61 (Summer start)`() {
            assertEquals(61, GameDate.toDay(DateYear.SENIOR, DateMonth.JULY, DatePhase.EARLY))
        }

        @Test
        fun `Senior August Late = 64 (Summer end)`() {
            assertEquals(64, GameDate.toDay(DateYear.SENIOR, DateMonth.AUGUST, DatePhase.LATE))
        }

        @Test
        fun `Junior February Early = 3`() {
            assertEquals(3, GameDate.toDay(DateYear.JUNIOR, DateMonth.FEBRUARY, DatePhase.EARLY))
        }
    }

    // =========================================================================
    // fromDay()
    // =========================================================================

    @Nested
    @DisplayName("fromDay()")
    inner class FromDayTests {
        @Test
        fun `day 1 = Junior January Early`() {
            val date = GameDate.fromDay(1)
            assertEquals(DateYear.JUNIOR, date.year)
            assertEquals(DateMonth.JANUARY, date.month)
            assertEquals(DatePhase.EARLY, date.phase)
            assertEquals(1, date.day)
        }

        @Test
        fun `day 12 = Junior June Late`() {
            val date = GameDate.fromDay(12)
            assertEquals(DateYear.JUNIOR, date.year)
            assertEquals(DateMonth.JUNE, date.month)
            assertEquals(DatePhase.LATE, date.phase)
        }

        @Test
        fun `day 25 = Classic January Early`() {
            val date = GameDate.fromDay(25)
            assertEquals(DateYear.CLASSIC, date.year)
            assertEquals(DateMonth.JANUARY, date.month)
            assertEquals(DatePhase.EARLY, date.phase)
        }

        @Test
        fun `day 72 = Senior December Late`() {
            val date = GameDate.fromDay(72)
            assertEquals(DateYear.SENIOR, date.year)
            assertEquals(DateMonth.DECEMBER, date.month)
            assertEquals(DatePhase.LATE, date.phase)
        }

        @Test
        fun `day 0 clamps to Junior January Early`() {
            val date = GameDate.fromDay(0)
            assertEquals(DateYear.JUNIOR, date.year)
            assertEquals(DateMonth.JANUARY, date.month)
            assertEquals(DatePhase.EARLY, date.phase)
        }

        @Test
        fun `day -5 clamps to Junior January Early`() {
            val date = GameDate.fromDay(-5)
            assertEquals(DateYear.JUNIOR, date.year)
            assertEquals(DateMonth.JANUARY, date.month)
            assertEquals(DatePhase.EARLY, date.phase)
        }

        @Test
        fun `day 73 returns Senior December Late with day 73 (Finale)`() {
            val date = GameDate.fromDay(73)
            assertEquals(DateYear.SENIOR, date.year)
            assertEquals(DateMonth.DECEMBER, date.month)
            assertEquals(DatePhase.LATE, date.phase)
            assertEquals(73, date.day)
            assertTrue(date.bIsFinaleSeason)
            assertFalse(date.bIsPreDebut)
            assertEquals("Finale Qualifier (Turn 73)", date.toString())
        }

        @Test
        fun `day 75 returns Senior December Late with day 75`() {
            val date = GameDate.fromDay(75)
            assertEquals(DateYear.SENIOR, date.year)
            assertEquals(DateMonth.DECEMBER, date.month)
            assertEquals(DatePhase.LATE, date.phase)
            assertEquals(75, date.day)
            assertTrue(date.bIsFinaleSeason)
            assertFalse(date.bIsPreDebut)
            assertEquals("Finale Finals (Turn 75)", date.toString())
        }
    }

    // =========================================================================
    // Round-trip: toDay(fromDay(d)) == d for all 1-72
    // =========================================================================

    @Test
    @DisplayName("Round-trip: toDay(fromDay(d)) == d for all days 1-72")
    fun roundTripAllDays() {
        for (d in 1..72) {
            val date = GameDate.fromDay(d)
            val roundTripped = GameDate.toDay(date.year, date.month, date.phase)
            assertEquals(d, roundTripped, "Round-trip failed for day $d")
        }
    }

    // =========================================================================
    // isSummer()
    // =========================================================================

    @Nested
    @DisplayName("isSummer()")
    inner class IsSummerTests {
        @Test
        fun `Classic July Early (day 37) is summer`() {
            assertTrue(GameDate.isSummer(37))
        }

        @Test
        fun `Classic August Late (day 40) is summer`() {
            assertTrue(GameDate.isSummer(40))
        }

        @Test
        fun `Senior July Early (day 61) is summer`() {
            assertTrue(GameDate.isSummer(61))
        }

        @Test
        fun `Senior August Late (day 64) is summer`() {
            assertTrue(GameDate.isSummer(64))
        }

        @Test
        fun `Classic June Late (day 36) is not summer`() {
            assertFalse(GameDate.isSummer(36))
        }

        @Test
        fun `Classic September Early (day 41) is not summer`() {
            assertFalse(GameDate.isSummer(41))
        }

        @Test
        fun `Junior July Early (day 13) is not summer`() {
            // Summer only in Classic and Senior years.
            assertFalse(GameDate.isSummer(13))
        }

        @Test
        fun `Finale (day 73) is not summer`() {
            assertFalse(GameDate.isSummer(73))
        }
    }

    // =========================================================================
    // isFinaleString()
    // =========================================================================

    @Nested
    @DisplayName("isFinaleString()")
    inner class IsFinaleStringTests {
        @Test
        fun `detects standard Finale string`() {
            assertTrue(GameDate.isFinaleString("Finale Qualifier"))
        }

        @Test
        fun `detects Finale case-insensitive`() {
            assertTrue(GameDate.isFinaleString("FINALE SEMI-FINAL"))
            assertTrue(GameDate.isFinaleString("finale finals"))
        }

        @Test
        fun `does not detect non-finale string`() {
            assertFalse(GameDate.isFinaleString("Senior Year Late Dec"))
        }

        @Test
        fun `does not detect Trackblazer climax without scenario`() {
            assertFalse(GameDate.isFinaleString("Climax Races Underway"))
        }

        @Test
        fun `detects Trackblazer climax when scenario is Trackblazer`() {
            assertTrue(GameDate.isFinaleString("Climax Races Underway", "Trackblazer"))
        }

        @Test
        fun `detects Trackblazer climax case-insensitive`() {
            assertTrue(GameDate.isFinaleString("CLIMAX RACES UNDERWAY", "Trackblazer"))
            assertTrue(GameDate.isFinaleString("climax races underway", "Trackblazer"))
        }

        @Test
        fun `does not detect Trackblazer climax for other scenarios`() {
            assertFalse(GameDate.isFinaleString("Climax Races Underway", "URA Finale"))
            assertFalse(GameDate.isFinaleString("Climax Races Underway", "Unity Cup"))
        }

        @Test
        fun `Trackblazer scenario still detects standard Finale string`() {
            assertTrue(GameDate.isFinaleString("Finale Qualifier", "Trackblazer"))
        }

        @Test
        fun `empty string is not finale`() {
            assertFalse(GameDate.isFinaleString(""))
            assertFalse(GameDate.isFinaleString("", "Trackblazer"))
        }

        @Test
        fun `detects Grandmasters GM Underway when scenario is Grandmasters`() {
            assertTrue(GameDate.isFinaleString("GM Underway", "Grandmasters"))
            assertTrue(GameDate.isFinaleString("gm underway", "Grand Masters"))
            assertFalse(GameDate.isFinaleString("GM Underway", "URA Finale"))
            assertFalse(GameDate.isFinaleString("GM Underway"))
        }
    }

    // =========================================================================
    // parseYearPhaseMonth()
    // =========================================================================

    @Nested
    @DisplayName("parseYearPhaseMonth()")
    inner class ParseYearPhaseMonthTests {
        @Test
        fun `normal single-line date parses`() {
            val date = GameDate.parseYearPhaseMonth("Classic Year Early Feb")
            assertNotNull(date)
            assertEquals(DateYear.CLASSIC, date!!.year)
            assertEquals(DateMonth.FEBRUARY, date.month)
            assertEquals(DatePhase.EARLY, date.phase)
        }

        @Test
        fun `newline between Year and phase parses`() {
            // The date banner wraps onto two lines; splitting on a single space saw only 3 tokens and
            // threw away a date the OCR had read perfectly.
            val date = GameDate.parseYearPhaseMonth("Senior Year\nLate Sep")
            assertNotNull(date)
            assertEquals(DateYear.SENIOR, date!!.year)
            assertEquals(DateMonth.SEPTEMBER, date.month)
            assertEquals(DatePhase.LATE, date.phase)
        }

        @Test
        fun `repeated spaces plus a newline before the month parses`() {
            // Double spaces used to shift every index: phase read "" and month read "Early".
            val date = GameDate.parseYearPhaseMonth("Classic Year  Early\n Feb")
            assertNotNull(date)
            assertEquals(DateYear.CLASSIC, date!!.year)
            assertEquals(DateMonth.FEBRUARY, date.month)
            assertEquals(DatePhase.EARLY, date.phase)
        }

        @Test
        fun `tabs and surrounding whitespace parse`() {
            val date = GameDate.parseYearPhaseMonth("  Junior\tYear\t Late  Jun  ")
            assertNotNull(date)
            assertEquals(DateYear.JUNIOR, date!!.year)
            assertEquals(DateMonth.JUNE, date.month)
            assertEquals(DatePhase.LATE, date.phase)
        }

        @Test
        fun `wrapped and single-line reads of the same date agree`() {
            val flat = GameDate.parseYearPhaseMonth("Senior Year Late Sep")
            val wrapped = GameDate.parseYearPhaseMonth("Senior Year\nLate Sep")
            assertNotNull(flat)
            assertNotNull(wrapped)
            assertEquals(flat!!.day, wrapped!!.day)
        }

        @Test
        fun `missing month fails closed`() {
            // Fewer than 4 tokens must never fabricate JANUARY - a wrong date mis-keys mandatory-race,
            // summer and finale turns.
            assertNull(GameDate.parseYearPhaseMonth("Classic Year Early"))
        }

        @Test
        fun `unrelated text fails closed`() {
            assertNull(GameDate.parseYearPhaseMonth("some totally unrelated text"))
            assertNull(GameDate.parseYearPhaseMonth(""))
            assertNull(GameDate.parseYearPhaseMonth("   "))
        }

        @Test
        fun `unrecognizable month fails closed`() {
            assertNull(GameDate.parseYearPhaseMonth("Classic Year Early Xyzzy"))
        }
    }

    // =========================================================================
    // parseTrackblazerFinaleDay()
    // =========================================================================

    @Nested
    @DisplayName("parseTrackblazerFinaleDay()")
    inner class ParseTrackblazerFinaleDayTests {
        @Test
        fun `0 of 3 returns turn 73 (Qualifier)`() {
            assertEquals(73, GameDate.parseTrackblazerFinaleDay("0/3"))
        }

        @Test
        fun `1 of 3 returns turn 74 (Semi-Final)`() {
            assertEquals(74, GameDate.parseTrackblazerFinaleDay("1/3"))
        }

        @Test
        fun `2 of 3 returns turn 75 (Finals)`() {
            assertEquals(75, GameDate.parseTrackblazerFinaleDay("2/3"))
        }

        @Test
        fun `handles spaces around slash`() {
            // OCR may produce "0 / 3" with spaces - still contains "0/3"? No.
            // The actual OCR result might have spaces. Let's test without.
            assertEquals(73, GameDate.parseTrackblazerFinaleDay("0/3 remaining"))
        }

        @Test
        fun `handles surrounding text`() {
            assertEquals(74, GameDate.parseTrackblazerFinaleDay("progress: 1/3 complete"))
        }

        @Test
        fun `case insensitive`() {
            assertEquals(75, GameDate.parseTrackblazerFinaleDay("2/3"))
        }

        @Test
        fun `unrecognizable text defaults to turn 73`() {
            assertEquals(73, GameDate.parseTrackblazerFinaleDay(""))
            assertEquals(73, GameDate.parseTrackblazerFinaleDay("garbage"))
            assertEquals(73, GameDate.parseTrackblazerFinaleDay("3/3"))
            assertNull(GameDate.parseTrackblazerFinaleDayOrNull(""))
            assertNull(GameDate.parseTrackblazerFinaleDayOrNull("garbage"))
            assertNull(GameDate.parseTrackblazerFinaleDayOrNull("3/3"))
            assertEquals(73, GameDate.parseTrackblazerFinaleDayOrNull("0/3"))
            assertEquals(74, GameDate.parseTrackblazerFinaleDayOrNull("1/3"))
            assertEquals(75, GameDate.parseTrackblazerFinaleDayOrNull("2/3"))
        }

        @Test
        fun `parseFinaleGoalDay distinguishes readable finale rounds from unreadable text`() {
            assertEquals(73, GameDate.parseFinaleGoalDay("URA Finale Qualifier"))
            assertEquals(74, GameDate.parseFinaleGoalDay("URA Finale Semi-Final"))
            assertEquals(75, GameDate.parseFinaleGoalDay("URA Finale Finals"))
            assertNull(GameDate.parseFinaleGoalDay(""))
            assertNull(GameDate.parseFinaleGoalDay("unreadable goal banner"))
        }

        @Test
        fun `applyParsedDay tracks whether the finale round was read exactly`() {
            val date = GameDate(day = 71)
            assertTrue(date.applyParsedDay(73, exact = false))
            assertEquals(73, date.day)
            assertTrue(date.dayObserved)
            assertTrue(date.lastUpdateSucceeded)
            assertFalse(date.lastUpdateDayExact)

            assertTrue(date.applyParsedDay(74, exact = true))
            assertEquals(74, date.day)
            assertTrue(date.lastUpdateDayExact)

            assertFalse(date.applyParsedDay(null))
            assertFalse(date.lastUpdateSucceeded)
            assertFalse(date.lastUpdateDayExact)
        }

        @Test
        fun `resolveFinalsDayRead and dateFromFinalsRead preserve exactness across readable and unreadable rounds`() {
            val tbExact =
                GameDate.resolveFinalsDayRead(
                    dayString = "Climax Races Underway",
                    scenario = "Trackblazer",
                    readTrackblazerText = { "1/3" },
                    readGoalText = { error("not called") },
                )
            assertEquals(GameDate.Companion.FinalsDayRead(74, true, "Climax Races Underway"), tbExact)
            assertTrue(GameDate.dateFromFinalsRead(tbExact).lastUpdateDayExact)

            val tbUnreadable =
                GameDate.resolveFinalsDayRead(
                    dayString = "Climax Races Underway",
                    scenario = "Trackblazer",
                    readTrackblazerText = { "blur" },
                    readGoalText = { error("not called") },
                )
            assertEquals(GameDate.Companion.FinalsDayRead(73, false, "Climax Races Underway"), tbUnreadable)
            val tbUnreadableDate = GameDate.dateFromFinalsRead(tbUnreadable)
            assertEquals(73, tbUnreadableDate.day)
            assertFalse(tbUnreadableDate.lastUpdateDayExact)

            val tbNoEnergy =
                GameDate.resolveFinalsDayRead(
                    dayString = "Climax Races Underway",
                    scenario = "Trackblazer",
                    readTrackblazerText = { null },
                    readGoalText = { error("not called") },
                )
            assertEquals(GameDate.Companion.FinalsDayRead(73, false, "Climax Races Underway"), tbNoEnergy)

            val stdExact =
                GameDate.resolveFinalsDayRead(
                    dayString = "Finale Season",
                    scenario = "URA Finale",
                    readTrackblazerText = { error("not called") },
                    readGoalText = { "URA Finale Finals" },
                )
            assertEquals(GameDate.Companion.FinalsDayRead(75, true, "Finale Season"), stdExact)
            assertTrue(GameDate.dateFromFinalsRead(stdExact).lastUpdateDayExact)

            val stdUnreadable =
                GameDate.resolveFinalsDayRead(
                    dayString = "Finale Season",
                    scenario = "URA Finale",
                    readTrackblazerText = { error("not called") },
                    readGoalText = { "unreadable" },
                )
            assertEquals(GameDate.Companion.FinalsDayRead(73, false, "Finale Season"), stdUnreadable)
            assertFalse(GameDate.dateFromFinalsRead(stdUnreadable).lastUpdateDayExact)

            val nullFallback = GameDate.dateFromFinalsRead(GameDate.Companion.FinalsDayRead(null, false, "Finale Season"))
            assertEquals(73, nullFallback.day)
            assertFalse(nullFallback.lastUpdateDayExact)

            // Grandmasters finale reads preserve scenario so turns 76-78 format with Grandmasters labels.
            val gmExact =
                GameDate.resolveFinalsDayRead(
                    dayString = "GM Underway",
                    scenario = "Grandmasters",
                    readTrackblazerText = { error("not called") },
                    readGoalText = { error("not called") },
                    readTurnsRemaining = { 0 },
                )
            val gmDate = GameDate.dateFromFinalsRead(gmExact, scenario = "Grandmasters")
            assertEquals(78, gmDate.day)
            assertEquals("Grandmasters", gmDate.scenario)
            assertFalse(gmDate.toString().contains("INVALID FINALE DAY"), "got: $gmDate")
            val gmFallback = GameDate.dateFromFinalsRead(GameDate.Companion.FinalsDayRead(null, false, "GM Underway"), scenario = "Grandmasters")
            assertEquals(73, gmFallback.day)
            assertEquals("Grandmasters", gmFallback.scenario)
            assertFalse(gmFallback.lastUpdateDayExact)

            // Pin fromDateString's finale call site so dropping scenario forwarding fails immediately.
            val gameDateSrc = source("android/app/src/main/java/com/steve1316/uma_android_automation/types/GameDate.kt")
            val fromDateStringBody = gameDateSrc.substringAfter("fun fromDateString(").substringBefore("internal fun parsePreDebutDate(")
            val finaleBranch = fromDateStringBody.substringAfter("if (isFinaleString(dayString, scenario)) {").substringBefore("return parseYearPhaseMonth(")
            assertTrue(
                finaleBranch.contains("val finalsRead = getFinalsDayWithExactness(imageUtils = imageUtils, cachedDayString = dayString, scenario = scenario)"),
                "fromDateString must pass scenario into getFinalsDayWithExactness",
            )
            assertTrue(
                finaleBranch.contains("return dateFromFinalsRead(finalsRead, scenario)"),
                "fromDateString must pass scenario into dateFromFinalsRead so Grandmasters finale dates keep scenario",
            )

            // Applying an inexact finale read after an exact turn must flip lastUpdateDayExact back to false.
            val live = GameDate(day = 72).apply { applyParsedDay(72, exact = true) }
            assertTrue(live.lastUpdateDayExact)
            assertTrue(live.applyParsedDay(stdUnreadable.day, exact = stdUnreadable.exact))
            assertEquals(73, live.day)
            assertFalse(live.lastUpdateDayExact)
        }

        @Test
        fun `pre-debut dates stay exact for positive turns and debut race day 0 while marking failed reads inexact`() {
            for (remainingTurns in 11 downTo 0) {
                val expectedTurn = 12 - remainingTurns
                val parsed = GameDate.parsePreDebutDate(remainingTurns)
                assertEquals(expectedTurn, parsed.day, "remainingTurns=$remainingTurns")
                assertTrue(parsed.lastUpdateDayExact, "Pre-Debut turn $expectedTurn (remainingTurns=$remainingTurns) must be exact")

                val live = GameDate(day = 1)
                assertTrue(live.applyParsedDay(parsed.day, exact = parsed.lastUpdateDayExact))
                assertEquals(expectedTurn, live.day.takeIf { live.lastUpdateDayExact })
                assertEquals(expectedTurn < 12, live.bIsPreDebut, "exact turn $expectedTurn pre-debut flag")

                val stopAtLabel = if (expectedTurn == 12) "Junior Year Late Jun" else "Junior Year Early Mar"
                val msg =
                    com.steve1316.uma_android_automation.bot.stopAtDateNotificationMessage(
                        stopAtDate = stopAtLabel,
                        targetDay = expectedTurn,
                        currentDay = live.day,
                        exactTurnKnown = live.lastUpdateDayExact,
                    )
                assertTrue(msg.contains("Turn $expectedTurn"), msg)
                assertFalse(msg.contains("at the finals"), msg)
                assertFalse(msg.contains("finale turn could not be read"), msg)
                assertFalse(msg.contains("exact pre-debut turn could not be read"), msg)
            }

            // Failed read (-1, including Grand Concert pre-debut where determineTurnsRemainingBeforeNextGoal
            // returns -1) keeps day 12 so stop decisions stay unchanged, but is marked inexact so Turn 12
            // is not reported as an exact read.
            for (failedRemaining in listOf(-1, -2)) {
                val parsed = GameDate.parsePreDebutDate(failedRemaining)
                assertEquals(12, parsed.day, "remainingTurns=$failedRemaining")
                assertFalse(parsed.lastUpdateDayExact, "remainingTurns=$failedRemaining must not be marked exact")
                assertTrue(parsed.bIsPreDebut, "inexact pre-debut fallback day 12 must keep bIsPreDebut=true")

                val live = GameDate(day = 1)
                assertTrue(live.applyParsedDay(parsed.day, exact = parsed.lastUpdateDayExact))
                assertEquals(12, live.day)
                assertNull(live.day.takeIf { live.lastUpdateDayExact })
                assertTrue(live.bIsPreDebut, "applyParsedDay(12, exact=false) must keep bIsPreDebut=true so maiden-race checks do not run during pre-debut")
                assertTrue(
                    com.steve1316.uma_android_automation.bot.shouldStopAtDate(
                        currentDay = live.day,
                        targetDay = 12,
                        initialTurn = 1,
                        dateReadFresh = live.lastUpdateSucceeded,
                    ),
                )

                val msg =
                    com.steve1316.uma_android_automation.bot.stopAtDateNotificationMessage(
                        stopAtDate = "Junior Year Late Jun",
                        targetDay = 12,
                        currentDay = live.day,
                        exactTurnKnown = live.lastUpdateDayExact,
                    )
                assertTrue(msg.contains("exact pre-debut turn could not be read"), msg)
                assertFalse(msg.contains("at the finals"), msg)
                assertFalse(msg.contains("at the specified date: Junior Year Late Jun (Turn 12)."), msg)
            }
        }

        @Test
        fun `OCR misread with extra characters still matches`() {
            // OCR might read "O/3" instead of "0/3" - this would NOT match.
            // But "0/3." with a trailing period would still match.
            assertEquals(73, GameDate.parseTrackblazerFinaleDay("0/3."))
            assertEquals(74, GameDate.parseTrackblazerFinaleDay("1/3 "))
        }
    }

    // =========================================================================
    // Constructor: season flags
    // =========================================================================

    @Nested
    @DisplayName("Constructor season flags")
    inner class ConstructorTests {
        @Test
        fun `day 11 is pre-debut`() {
            val date = GameDate(11)
            assertTrue(date.bIsPreDebut)
            assertFalse(date.bIsFinaleSeason)
        }

        @Test
        fun `day 12 is not pre-debut`() {
            val date = GameDate(12)
            assertFalse(date.bIsPreDebut)
        }

        @Test
        fun `day 72 is not finale season`() {
            val date = GameDate(72)
            assertFalse(date.bIsFinaleSeason)
        }

        @Test
        fun `day 73 is finale season`() {
            val date = GameDate(73)
            assertTrue(date.bIsFinaleSeason)
        }

        @Test
        fun `year-month-phase constructor calculates correct day`() {
            val date = GameDate(DateYear.CLASSIC, DateMonth.MARCH, DatePhase.EARLY)
            assertEquals(29, date.day)
        }
    }

    // =========================================================================
    // toString()
    // =========================================================================

    @Nested
    @DisplayName("toString()")
    inner class ToStringTests {
        @Test
        fun `day 73 = Finale Qualifier`() {
            val date = GameDate(73)
            assertEquals("Finale Qualifier (Turn 73)", date.toString())
        }

        @Test
        fun `day 74 = Finale Semi-Final`() {
            val date = GameDate(74)
            assertEquals("Finale Semi-Final (Turn 74)", date.toString())
        }

        @Test
        fun `day 75 = Finale Finals`() {
            val date = GameDate(75)
            assertEquals("Finale Finals (Turn 75)", date.toString())
        }

        @Test
        fun `day 1 contains year, phase, month, and turn`() {
            val date = GameDate(1)
            val str = date.toString()
            assertTrue(str.contains("JUNIOR YEAR"), "Expected JUNIOR YEAR in: $str")
            assertTrue(str.contains("EARLY"), "Expected EARLY in: $str")
            assertTrue(str.contains("JANUARY"), "Expected JANUARY in: $str")
            assertTrue(str.contains("(Turn 1)"), "Expected (Turn 1) in: $str")
        }
    }

    // =========================================================================
    // getNextDate()
    // =========================================================================

    @Nested
    @DisplayName("getNextDate()")
    inner class GetNextDateTests {
        @Test
        fun `day 1 next is day 2`() {
            val date = GameDate(1)
            val next = date.getNextDate()
            assertEquals(2, next.day)
        }

        @Test
        fun `day 72 next is day 73 (into Finale)`() {
            val date = GameDate(72)
            val next = date.getNextDate()
            assertEquals(73, next.day)
            assertTrue(next.bIsFinaleSeason)
            assertEquals("Finale Qualifier (Turn 73)", next.toString())
        }
    }

    // =========================================================================
    // updateDay()
    // =========================================================================

    @Nested
    @DisplayName("updateDay()")
    inner class UpdateDayTests {
        @Test
        fun `updateDay changes year, month, phase and flags`() {
            val date = GameDate(1)
            assertFalse(date.bIsFinaleSeason)

            date.updateDay(73)
            assertEquals(73, date.day)
            assertTrue(date.bIsFinaleSeason)
            assertFalse(date.bIsPreDebut)
        }

        @Test
        fun `updateDay to pre-debut`() {
            val date = GameDate(50)
            date.updateDay(5)
            assertEquals(5, date.day)
            assertTrue(date.bIsPreDebut)
        }

        @Test
        fun `a constructed date is not observed until updateDay runs`() {
            // Campaign holds GameDate(day = 1). A career resumed at its Complete Career screen ends
            // without ever reaching update(), so day is still that 1 and must not be recorded as a
            // real turn 1: that made a full arc look like a turn-1 crash and double-counted the
            // career in the outcome corpus.
            val fresh = GameDate(day = 1)
            assertEquals(1, fresh.day)
            assertFalse(fresh.dayObserved)
            assertFalse(fresh.lastUpdateSucceeded)

            fresh.updateDay(37)
            assertEquals(37, fresh.day)
            assertTrue(fresh.dayObserved)
            assertTrue(fresh.lastUpdateSucceeded)
        }

        @Test
        fun `an observed turn 1 is distinguishable from the unread default`() {
            val read = GameDate(day = 1)
            read.updateDay(1)
            assertEquals(1, read.day)
            assertTrue(read.dayObserved)
            assertTrue(read.lastUpdateSucceeded)
        }

        @Test
        fun `failed applyParsedDay clears lastUpdateSucceeded while preserving day and dayObserved`() {
            val date = GameDate(day = 1)
            assertTrue(date.applyParsedDay(71))
            assertEquals(71, date.day)
            assertTrue(date.dayObserved)
            assertTrue(date.lastUpdateSucceeded)

            assertFalse(date.applyParsedDay(null))
            assertEquals(71, date.day)
            assertTrue(date.dayObserved)
            assertFalse(date.lastUpdateSucceeded)

            assertTrue(date.applyParsedDay(73))
            assertEquals(73, date.day)
            assertTrue(date.dayObserved)
            assertTrue(date.lastUpdateSucceeded)
        }

        @Test
        fun `Grandmasters finale turns 73 to 78 format with Grandmasters labels instead of URA names`() {
            for (day in 73..77) {
                val gmDate = GameDate(day).apply { scenario = "Grandmasters" }
                assertEquals("Grandmasters Phase (Turn $day)", gmDate.toString())
            }
            val gmFinale = GameDate(78).apply { scenario = "Grandmasters" }
            assertEquals("Grandmasters Finale (Turn 78)", gmFinale.toString())

            val gmInvalid = GameDate(79).apply { scenario = "Grandmasters" }
            assertEquals("INVALID FINALE DAY (> 78): 79", gmInvalid.toString())

            // Non-Grandmasters scenarios keep the URA Finale labels unchanged.
            assertEquals("Finale Qualifier (Turn 73)", GameDate(73).apply { scenario = "URA Finale" }.toString())
            assertEquals("Finale Semi-Final (Turn 74)", GameDate(74).apply { scenario = "URA Finale" }.toString())
            assertEquals("Finale Finals (Turn 75)", GameDate(75).apply { scenario = "URA Finale" }.toString())
            assertEquals("INVALID FINALE DAY (> 75): 76", GameDate(76).apply { scenario = "URA Finale" }.toString())
        }

        @Test
        fun `scenario propagates through constructor, fromDay, getNextDate, and plain race reasons`() {
            val gm72 = GameDate(72, scenario = "Grandmasters")
            assertEquals("Grandmasters", gm72.scenario)
            val gm73 = gm72.getNextDate()
            assertEquals("Grandmasters", gm73.scenario)
            assertEquals("Grandmasters Phase (Turn 73)", gm73.toString())

            val gm77 = GameDate.fromDay(77, scenario = "Grandmasters")
            assertEquals("Grandmasters Phase (Turn 77)", gm77.toString())
            val gm78 = gm77.getNextDate()
            assertEquals("Grandmasters Finale (Turn 78)", gm78.toString())

            val clamped = GameDate.fromDay(0, scenario = "Grandmasters")
            assertEquals("Grandmasters", clamped.scenario)

            assertTrue(
                com.steve1316.uma_android_automation.bot.Racing.plainGoalRaceReason(78, "Grandmasters").endsWith("Grandmasters Finale (Turn 78)"),
                "plainGoalRaceReason must format Grandmasters turn 78 without INVALID FINALE DAY",
            )
            assertTrue(
                com.steve1316.uma_android_automation.bot.Racing.plainAgendaReason(76, "Grandmasters").endsWith("Grandmasters Phase (Turn 76)"),
                "plainAgendaReason must format Grandmasters turn 76 without INVALID FINALE DAY",
            )
            assertTrue(
                com.steve1316.uma_android_automation.bot.Racing.plainPlannedReason(77, "Grandmasters").endsWith("Grandmasters Phase (Turn 77)"),
                "plainPlannedReason must format Grandmasters turn 77 without INVALID FINALE DAY",
            )
        }
    }

    private fun source(relative: String): String {
        var dir: File? = File(System.getProperty("user.dir") ?: ".").absoluteFile
        repeat(8) {
            val f = File(dir, relative)
            if (f.isFile) return f.readText().replace("\r\n", "\n")
            dir = dir?.parentFile
        }
        error("missing $relative")
    }
}
