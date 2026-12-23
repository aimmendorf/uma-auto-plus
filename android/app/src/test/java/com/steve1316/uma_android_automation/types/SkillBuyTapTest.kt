package com.steve1316.uma_android_automation.types

import com.steve1316.uma_android_automation.bot.BuyTapLook
import com.steve1316.uma_android_automation.bot.BuyTapResult
import com.steve1316.uma_android_automation.bot.nextTierAlsoCharged
import com.steve1316.uma_android_automation.bot.tapUntilBought
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import java.io.File

@DisplayName("Skill buy taps")
class SkillBuyTapTest {
    /**
     * A Skill List row that sells Left-Handed ○ for 81, then ◎ for 99, like the game: a tap that lands shows after [lateLooks] captures, points and row
     * together, and the next tap at the same place buys the next tier.
     */
    private class SkillListRow(
        var points: Int,
        val tiers: List<Pair<String, Int>> = listOf("Left-Handed ○" to 81, "Left-Handed ◎" to 99),
        val lateLooks: Int = 0,
        val lostTaps: Set<Int> = emptySet(),
        val unreadableLooks: Set<Int> = emptySet(),
        val unreadableRow: Boolean = false,
    ) {
        val planned = tiers.first()
        var taps = 0
        var looks = 0
        var rowReads = 0
        var bought = 0
        private val landing = mutableListOf<Int>()

        fun buy(): BuyTapResult =
            tapUntilBought(points, planned.second, tap = {
                taps++
                if (taps !in lostTaps) landing += looks + lateLooks + 1
            }) {
                looks++
                while (landing.isNotEmpty() && landing.first() <= looks) {
                    landing.removeAt(0)
                    points -= tiers[bought++].second
                }
                val shown = tiers.getOrNull(bought)
                BuyTapLook(
                    points = points.takeIf { looks !in unreadableLooks && it > 0 },
                    skillUpVisible = { points > 0 },
                    rowStillPlanned = {
                        rowReads++
                        shown != null && !unreadableRow && rowOffersPlannedTier(planned.first, planned.second, shown.first, shown.first, shown.second)
                    },
                )
            }
    }

    @Nested
    @DisplayName("tapUntilBought()")
    inner class TapTests {
        @Test
        fun `a buy that shows at once takes one look and no row read`() {
            val row = SkillListRow(747)
            assertEquals(BuyTapResult.Bought(666, 666), row.buy())
            assertEquals(listOf(1, 1, 0), listOf(row.taps, row.looks, row.rowReads))
        }

        @Test
        fun `points that change late are waited for and the next tier is not bought`() {
            for (late in 1..2) {
                val row = SkillListRow(747, lateLooks = late)
                assertEquals(BuyTapResult.Bought(666, 666), row.buy(), "late by $late")
                assertEquals(1, row.taps, "late by $late")
                assertEquals(1, row.bought, "late by $late")
            }
        }

        @Test
        fun `an unreadable balance is read again, never answered with a tap`() {
            for (unreadable in listOf(setOf(1), setOf(1, 2, 3, 4, 5))) {
                val row = SkillListRow(747, unreadableLooks = unreadable)
                assertEquals(BuyTapResult.Bought(666, 666), row.buy(), "$unreadable")
                assertEquals(1, row.taps, "$unreadable")
            }
        }

        @Test
        fun `a balance that never becomes readable ends without a second tap`() {
            for (lost in listOf(emptySet(), setOf(1))) {
                val row = SkillListRow(747, lostTaps = lost, unreadableLooks = (1..50).toSet())
                assertEquals(BuyTapResult.Unclear(null), row.buy(), "lost taps $lost")
                assertEquals(1, row.taps, "lost taps $lost")
            }
        }

        @Test
        fun `one unreadable look restarts the proof of a miss`() {
            val row = SkillListRow(747, lostTaps = setOf(1), unreadableLooks = setOf(3))
            assertEquals(BuyTapResult.Bought(666, 666), row.buy())
            assertEquals(2, row.taps)
            assertEquals(7, row.looks, "three unchanged looks after the unreadable one, then the buy")
        }

        @Test
        fun `a tap that missed is repeated and lands`() {
            val row = SkillListRow(747, lostTaps = setOf(1))
            assertEquals(BuyTapResult.Bought(666, 666), row.buy())
            assertEquals(2, row.taps)
            assertEquals(1, row.bought)
        }

        @Test
        fun `three taps that missed end as a dead tap`() {
            val row = SkillListRow(747, lostTaps = setOf(1, 2, 3))
            assertEquals(BuyTapResult.Missed(747), row.buy())
            assertEquals(3, row.taps)
            assertEquals(0, row.bought)
        }

        @Test
        fun `a last tap that shows late still counts as bought`() {
            val row = SkillListRow(747, lateLooks = 2, lostTaps = setOf(1, 2))
            assertEquals(BuyTapResult.Bought(666, 666), row.buy())
            assertEquals(3, row.taps)
        }

        @Test
        fun `a buy that lands on exactly 0 counts, also when it shows late`() {
            for (late in 0..2) {
                val row = SkillListRow(81, lateLooks = late)
                assertEquals(BuyTapResult.Bought(0, null), row.buy(), "late by $late")
                assertEquals(1, row.taps, "late by $late")
            }
        }

        @Test
        fun `a row that already turned into the next tier is never tapped, even while the points read old`() {
            var taps = 0
            val result =
                tapUntilBought(747, 81, tap = { taps++ }) {
                    BuyTapLook(points = 747, skillUpVisible = { true }, rowStillPlanned = { rowOffersPlannedTier("Left-Handed ○", 81, "Left-Handed ◎", "Left-Handed ◎", 99) })
                }
            assertEquals(BuyTapResult.Unclear(747), result)
            assertEquals(1, taps)
        }

        @Test
        fun `a row that cannot be read is not tapped again`() {
            val row = SkillListRow(747, lostTaps = setOf(1), unreadableRow = true)
            assertEquals(BuyTapResult.Unclear(747), row.buy())
            assertEquals(1, row.taps)
        }

        @Test
        fun `a balance above the known one proves nothing`() {
            var taps = 0
            val result = tapUntilBought(666, 81, tap = { taps++ }) { BuyTapLook(747, { true }, { true }) }
            assertEquals(BuyTapResult.Unclear(747), result)
            assertEquals(1, taps)
        }
    }

    @Nested
    @DisplayName("rowOffersPlannedTier()")
    inner class RowTests {
        private fun offers(title: String, skill: String?, price: Int, planned: String = "Left-Handed ○", plannedPrice: Int = 81) = rowOffersPlannedTier(planned, plannedPrice, title, skill, price)

        @Test
        fun `the planned row is recognised with and without its glyph`() {
            assertTrue(offers("Left-Handed ○", "Left-Handed ○", 81))
            assertTrue(offers("Left-Handed", "Left-Handed ×", 81), "a dropped glyph matches the × twin")
            assertTrue(offers("Left-Handed", "Left-Handed ○", 30, planned = "Left-Handed ×", plannedPrice = 30))
            assertTrue(offers("Lie in Wait", "Lie in Wait", 360, planned = "Lie in Wait", plannedPrice = 360))
        }

        @Test
        fun `the next tier is refused by its price or its glyph alone`() {
            assertFalse(offers("Left-Handed ○", "Left-Handed ○", 99), "◎ read as ○")
            assertFalse(offers("Left-Handed ◎", "Left-Handed ◎", 81), "price misread")
            assertFalse(offers("Mile Straightaways", "Mile Straightaways ○", 66, planned = "Mile Straightaways ○", plannedPrice = 60), "the closest pair of prices")
        }

        @Test
        fun `another row at the same price is refused`() {
            assertFalse(offers("Nakayama Racecourse ○", "Nakayama Racecourse ○", 81))
            assertFalse(offers("???", null, 81))
        }

        @Test
        fun `a planned next tier may be one point off, because its price is computed`() {
            assertTrue(offers("Left-Handed ◎", "Left-Handed ◎", 98, planned = "Left-Handed ◎", plannedPrice = 99))
            assertFalse(offers("Left-Handed ◎", "Left-Handed ◎", 97, planned = "Left-Handed ◎", plannedPrice = 99))
        }
    }

    @Nested
    @DisplayName("Next tier bought along")
    inner class NextTierTests {
        @Test
        fun `a charge for two tiers is recognised, any other difference is not`() {
            assertTrue(nextTierAlsoCharged(spent = 180, plannedPrice = 81, nextTierPrice = 99))
            assertTrue(nextTierAlsoCharged(spent = 126, plannedPrice = 60, nextTierPrice = 66))
            assertTrue(nextTierAlsoCharged(spent = 168, plannedPrice = 84, nextTierPrice = 85))
            assertFalse(nextTierAlsoCharged(spent = 81, plannedPrice = 81, nextTierPrice = 99))
            assertFalse(nextTierAlsoCharged(spent = 99, plannedPrice = 81, nextTierPrice = 99))
            assertFalse(nextTierAlsoCharged(spent = 178, plannedPrice = 81, nextTierPrice = 99))
        }

        @Test
        fun `the session records every charge and does not buy an owned tier again`() {
            val record = body("bot/SkillPlan.kt", "private fun recordVerifiedBuy(")
            assertTrue(record.contains("for ((entry, points) in charges)"))
            assertTrue(record.contains("sessionVerifiedBuys.add(entry.name)"))
            assertTrue(record.contains("stagedSessionBuys.add(StagedSkillBuy(entry.name, points, entry.skillData.bIsGold))"))
            val detected = body("bot/SkillPlan.kt", "private fun onSkillListEntryDetected(")
            assertTrue(detected.indexOf("?.bIsObtained == true) continue") in 0 until detected.indexOf("skillList.buySkill(name, point)"))
            assertTrue(body("bot/SkillPlan.kt", "private fun confirmedPurchases(").contains("(planned + sessionVerifiedBuys).filter"))
        }
    }

    @Test
    fun `buySkill reads points and row from one capture and taps only through tapUntilBought`() {
        val buy = body("types/SkillList.kt", "fun buySkill(")
        assertEquals(1, Regex("""entry\.buy\(""").findAll(buy).count())
        assertTrue(buy.contains("tapUntilBought(spBefore, entry.screenPrice, tap = { entry.buy(tapTarget) })"))
        val look = buy.substringAfter("tap = { entry.buy(tapTarget) })").substringBefore("if (result !is")
        assertEquals(1, Regex("""getSourceBitmap\(\)""").findAll(look).count())
        assertTrue(look.indexOf("game.wait(BUY_TAP_LOOK_DELAY_S") in 0 until look.indexOf("getSourceBitmap()"), "every look is a new capture after a wait")
        assertTrue(look.contains("points = detectSkillPoints(frame)"))
        assertTrue(look.contains("rowStillPlanned = { isRowStillPlanned(entry, tapTarget, frame) }"))
        assertTrue(look.contains("isSkillUpButtonAt(tapTarget, frame)"))
        val row = body("types/SkillList.kt", "private fun isRowStillPlanned(")
        assertEquals(3, Regex("""\?: return false""").findAll(row).count(), "an unreadable row is no proof")
        assertTrue(row.lines()[1].trim().startsWith("val row: Bitmap = game.imageUtils.createSafeBitmap(frame, skillRowBox(skillUp)"), "nothing answers before the row is read")
    }

    private fun body(file: String, signature: String): String {
        var dir: File? = File(System.getProperty("user.dir") ?: ".").absoluteFile
        val rel = "android/app/src/main/java/com/steve1316/uma_android_automation/$file"
        while (dir != null && !File(dir, rel).isFile) dir = dir.parentFile
        val src = File(dir ?: throw AssertionError("$rel not found"), rel).readText().replace("\r\n", "\n")
        val start = src.indexOf(signature)
        assertTrue(start >= 0, signature)
        return src.substring(start, src.indexOf("\n    }\n", start))
    }
}
