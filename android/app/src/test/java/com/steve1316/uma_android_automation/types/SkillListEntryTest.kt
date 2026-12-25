package com.steve1316.uma_android_automation.types

import com.steve1316.uma_android_automation.bot.SkillPlan.Companion.SkillCandidate
import com.steve1316.uma_android_automation.bot.SkillPlan.Companion.buildKnapsackGroups
import com.steve1316.uma_android_automation.bot.SkillPlan.Companion.calculateOptimizeKnapsackPurchases
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class SkillListEntryTest {
    private fun entry(name: String, cost: Int, icon: Int, prev: SkillListEntry? = null, virtual: Boolean = false) =
        SkillListEntry(
            SkillData(
                id = (prev?.skillData?.id ?: 0) + 1,
                name = name, description = "", iconId = icon, cost = cost, evalPt = 100,
                condition = "", precondition = "", bIsInheritedUnique = false, communityTier = 1,
                upgrade = null, downgrade = prev?.skillData?.id,
            ),
            bIsVirtual = virtual,
            prev = prev,
        )

    @Test
    fun `combined Gold OCR survives in-place refresh and every purchase order restores the scan`() {
        for (goldFirst in listOf(true, false)) {
            val single = entry("Test ○", 90, 10011)
            val double = entry("Test ◎", 110, 10011, single, virtual = true)
            val gold = entry("Upgrade", 130, 20012, double)
            assertTrue(single.bIsInPlace && double.bIsInPlace && !gold.bIsInPlace)
            gold.updateScreenPrice(331)
            assertEquals(330, gold.screenPrice)
            gold.updateScreenPrice(317)
            assertEquals(317, gold.screenPrice)
            single.updateScreenPrice(90)
            assertEquals(317, gold.screenPrice)
            assertEquals(117, gold.price)
            assertEquals(0.1, gold.discount, 1e-9)
            if (!goldFirst) {
                single.buy()
                assertTrue(double.bIsAvailable)
                assertEquals(227, gold.screenPrice)
                assertEquals(117, gold.price)
                double.buy()
                assertEquals(117, gold.screenPrice)
                double.sell()
                assertEquals(227, gold.screenPrice)
                double.buy()
            }
            gold.buy()
            assertTrue(single.bIsObtained && double.bIsObtained && gold.bIsObtained)
            val order = if (goldFirst) listOf(single, double, gold) else listOf(gold, double, single)
            order.forEach { it.sell() }
            assertTrue(single.bIsAvailable && double.bIsVirtual && gold.bIsAvailable)
            assertEquals(317, gold.screenPrice)
            assertEquals(117, gold.price)
        }
    }

    @Test
    fun `discounted prerequisites count once including a previously bought tier on rescan`() {
        val single = entry("Test ○", 90, 10011)
        val double = entry("Test ◎", 110, 10011, single, virtual = true)
        val gold = entry("Upgrade", 130, 20012, double)
        single.updateScreenPrice(72)
        assertEquals(88, double.price)
        gold.updateScreenPrice(277)
        assertEquals(117, gold.price)
        single.buy()
        assertEquals(205, gold.screenPrice)
        gold.updateScreenPrice(205)
        double.buy()
        assertEquals(117, gold.screenPrice)
        double.sell(setOf(single.name))
        assertEquals(205, gold.screenPrice)
        assertEquals(117, gold.price)
    }

    @Test
    fun `separate Gold uses the combined screen cost in the knapsack and only the outstanding top-up after buying`() {
        val single = entry("Test ○", 90, 10011)
        val double = entry("Test ◎", 110, 10011, single, virtual = true)
        val gold = entry("Upgrade", 130, 20012, double)
        gold.updateScreenPrice(317)
        single.updateScreenPrice(90)
        val chain = listOf(single.name, double.name, gold.name)
        val visible = listOf(SkillCandidate(single.name, single.screenPrice, 100), SkillCandidate(gold.name, gold.screenPrice, 300))
        val groups = buildKnapsackGroups(visible, chain.associateWith { chain })
        assertEquals(listOf(single.name to 90), calculateOptimizeKnapsackPurchases(groups, budget = 316))
        val plan = calculateOptimizeKnapsackPurchases(groups, budget = 317)
        single.buy()
        assertEquals(listOf(single.name to 90, gold.name to gold.screenPrice), plan)
    }

    @Test
    fun `absent negative row is not charged and an unhinted white row stays unpriced after auto purchase`() {
        val negative = entry("Test ×", 90, 10014, virtual = true)
        val single = entry("Test ○", 90, 10011, negative)
        val double = entry("Test ◎", 110, 10011, single, virtual = true)
        val gold = entry("Upgrade", 130, 20012, double)
        single.updateScreenPrice(90)
        gold.updateScreenPrice(317)
        assertEquals(117, gold.price)
        single.buy()
        assertEquals(227, gold.screenPrice)
        double.buy()
        assertEquals(117, gold.screenPrice)
        val hidden = entry("Unhinted", 170, 20021, virtual = true)
        val offered = entry("Offered", 170, 20022, hidden)
        offered.updateScreenPrice(170)
        assertEquals(170, offered.price)
        offered.buy()
        assertEquals(170, offered.price)
        hidden.sell()
        assertEquals(170, offered.screenPrice)
        assertTrue(hidden.bIsVirtual)
    }

    @Test
    fun `unlinked bounds stay conservative and obtained tiers are not billed again`() {
        val row = entry("Single", 130, 20012)
        row.updateScreenPrice(251)
        assertEquals(251, row.price)
        row.updateScreenPrice(261)
        assertEquals(130, row.price)
        val single = entry("Test ○", 90, 10011)
        val double = entry("Test ◎", 110, 10011, single, virtual = true)
        val gold = entry("Upgrade", 130, 20012, double)
        single.buy()
        gold.updateScreenPrice(317)
        assertEquals(240, gold.screenPrice)
        double.buy()
        gold.updateScreenPrice(317)
        assertEquals(130, gold.screenPrice)
    }

    @Test
    fun `two tier separate and in-place entries keep distinct pricing and visibility`() {
        val white = entry("Base", 170, 20021)
        val gold = entry("Upgrade", 170, 20022, white)
        white.updateScreenPrice(153)
        gold.updateScreenPrice(289)
        assertEquals(136, gold.price)
        white.buy()
        assertEquals(136, gold.screenPrice)
        white.sell()
        assertEquals(289, gold.screenPrice)
        val single = entry("Test ○", 100, 10011)
        val double = entry("Test ◎", 110, 10011, single, virtual = true)
        single.updateScreenPrice(80)
        assertEquals(88, double.screenPrice)
        assertFalse(double.bIsAvailable)
        single.buy()
        assertTrue(double.bIsAvailable)
        single.sell()
        assertTrue(double.bIsVirtual)
        assertEquals(88, double.price)
    }

    private fun firmConditionsChain(negativeVirtual: Boolean = true): List<SkillListEntry> {
        val negData =
            SkillData(
                id = 100, name = "Firm Conditions ×", description = "", iconId = 10034, cost = 50, evalPt = 0,
                condition = "", precondition = "", bIsInheritedUnique = false, communityTier = null,
                upgrade = 101, downgrade = null,
            )
        val singleData =
            SkillData(
                id = 101, name = "Firm Conditions ○", description = "", iconId = 10031, cost = 90, evalPt = 100,
                condition = "", precondition = "", bIsInheritedUnique = false, communityTier = 1,
                upgrade = 102, downgrade = 100,
            )
        val doubleData =
            SkillData(
                id = 102, name = "Firm Conditions ◎", description = "", iconId = 10031, cost = 110, evalPt = 150,
                condition = "", precondition = "", bIsInheritedUnique = false, communityTier = 1,
                upgrade = 103, downgrade = 101,
            )
        val goldData =
            SkillData(
                id = 103, name = "Firm Course Menace", description = "", iconId = 10032, cost = 130, evalPt = 300,
                condition = "", precondition = "", bIsInheritedUnique = false, communityTier = 1,
                upgrade = null, downgrade = 102,
            )
        val neg = SkillListEntry(negData, bIsVirtual = negativeVirtual)
        val single = SkillListEntry(singleData, bIsVirtual = !negativeVirtual, prev = neg)
        val double = SkillListEntry(doubleData, bIsVirtual = true, prev = single)
        val gold = SkillListEntry(goldData, bIsVirtual = false, prev = double)
        return listOf(neg, single, double, gold)
    }

    @Test
    fun `Firm Course Menace Gold Green is not in-place and both scan orders preserve price through buy and reverse sell`() {
        for (goldFirst in listOf(true, false)) {
            val (neg, single, double, gold) = firmConditionsChain(negativeVirtual = true)
            assertEquals(SkillType.GREEN, gold.skillData.type)
            assertTrue(gold.skillData.bIsGold)
            assertTrue(neg.bIsInPlace && single.bIsInPlace && double.bIsInPlace)
            assertFalse(gold.bIsInPlace)

            if (goldFirst) {
                gold.updateScreenPrice(317)
                single.updateScreenPrice(90)
            } else {
                single.updateScreenPrice(90)
                gold.updateScreenPrice(317)
            }

            assertEquals(317, gold.screenPrice, "goldFirst=$goldFirst")
            assertEquals(117, gold.price, "goldFirst=$goldFirst")
            assertEquals(0.1, gold.discount, 1e-9, "goldFirst=$goldFirst")

            single.buy()
            assertTrue(double.bIsAvailable, "goldFirst=$goldFirst")
            assertEquals(227, gold.screenPrice, "goldFirst=$goldFirst")
            assertEquals(117, gold.price, "goldFirst=$goldFirst")

            double.buy()
            assertEquals(117, gold.screenPrice, "goldFirst=$goldFirst")
            assertEquals(117, gold.price, "goldFirst=$goldFirst")

            double.sell()
            assertEquals(227, gold.screenPrice, "goldFirst=$goldFirst")
            single.sell()
            assertEquals(317, gold.screenPrice, "goldFirst=$goldFirst")
            assertEquals(117, gold.price, "goldFirst=$goldFirst")
            assertTrue(single.bIsAvailable && double.bIsVirtual && neg.bIsVirtual, "goldFirst=$goldFirst")
        }
    }

    @Test
    fun `Firm Course Menace respects prerequisite and Gold discounts in both scan orders`() {
        for (goldFirst in listOf(true, false)) {
            val (_, single, double, gold) = firmConditionsChain(negativeVirtual = true)
            // ○ 20% off (72) -> ◎ syncs to 88; Gold 10% off (117) -> bundled screen price 277.
            if (goldFirst) {
                gold.updateScreenPrice(277)
                single.updateScreenPrice(72)
            } else {
                single.updateScreenPrice(72)
                gold.updateScreenPrice(277)
            }

            assertEquals(88, double.screenPrice, "goldFirst=$goldFirst")
            assertEquals(277, gold.screenPrice, "goldFirst=$goldFirst")
            assertEquals(117, gold.price, "goldFirst=$goldFirst")
            assertEquals(0.1, gold.discount, 1e-9, "goldFirst=$goldFirst")

            single.buy()
            assertEquals(205, gold.screenPrice, "goldFirst=$goldFirst")
            assertEquals(117, gold.price, "goldFirst=$goldFirst")

            double.buy()
            assertEquals(117, gold.screenPrice, "goldFirst=$goldFirst")

            double.sell()
            assertEquals(205, gold.screenPrice, "goldFirst=$goldFirst")
            single.sell()
            assertEquals(277, gold.screenPrice, "goldFirst=$goldFirst")
            assertEquals(117, gold.price, "goldFirst=$goldFirst")
        }
    }

    @Test
    fun `virtual Firm Conditions negative is not unpaid in maxScreenPrice while visible negative is bundled`() {
        val (absentNeg, singleA, _, goldA) = firmConditionsChain(negativeVirtual = true)
        assertTrue(absentNeg.bIsVirtual)
        singleA.updateScreenPrice(90)
        // Virtual × (50) is not unpaid, so maxScreenPrice is 90 + 110 + 130 = 330, not 380.
        goldA.updateScreenPrice(331)
        assertEquals(330, goldA.screenPrice)
        goldA.updateScreenPrice(317)
        assertEquals(117, goldA.price)

        val (presentNeg, singleB, doubleB, goldB) = firmConditionsChain(negativeVirtual = false)
        assertFalse(presentNeg.bIsVirtual)
        presentNeg.updateScreenPrice(50)
        // Visible × (50) is unpaid, so maxScreenPrice is 50 + 90 + 110 + 130 = 380.
        goldB.updateScreenPrice(381)
        assertEquals(380, goldB.screenPrice)
        goldB.updateScreenPrice(367)
        assertEquals(367, goldB.screenPrice)
        assertEquals(117, goldB.price)
        presentNeg.buy()
        assertEquals(317, goldB.screenPrice)
        singleB.buy()
        assertEquals(227, goldB.screenPrice)
        doubleB.buy()
        assertEquals(117, goldB.screenPrice)
        doubleB.sell()
        singleB.sell()
        presentNeg.sell()
        assertEquals(367, goldB.screenPrice)
        assertEquals(117, goldB.price)
    }

    @Test
    fun `Firm Conditions double circle never remaps in-place to Gold Green Firm Course Menace`() {
        val (_, _, double, gold) = firmConditionsChain(negativeVirtual = true)
        assertEquals(
            "Firm Conditions ◎",
            inPlaceUpgradeRowName(double.skillData, gold.skillData, price = 130, rowObtained = false, owned = setOf(double.name)),
        )
        assertEquals(
            "Firm Conditions ◎",
            inPlaceUpgradeRowName(double.skillData, gold.skillData, price = 130, rowObtained = false, owned = emptySet()),
        )
    }

    /** ○, ◎ and gold of a yellow chain; the ◎ shows only once the ○ is owned. */
    private fun yellowChain(circleCost: Int, doubleCost: Int, goldCost: Int): Triple<SkillListEntry, SkillListEntry, SkillListEntry> {
        val single = entry("Medium Corners ○", circleCost, 20011)
        val double = entry("Medium Corners ◎", doubleCost, 20011, single, virtual = true)
        return Triple(single, double, entry("Refraction Arc", goldCost, 20012, double))
    }

    @Test
    fun `a yellow gold with nothing owned costs its whole chain in both reading orders`() {
        for (goldFirst in listOf(true, false)) {
            val (single, double, gold) = yellowChain(100, 110, 150)
            val reads = listOf({ gold.updateScreenPrice(360) }, { single.updateScreenPrice(100) })
            (if (goldFirst) reads else reads.reversed()).forEach { it() }
            assertEquals(360, gold.screenPrice, "goldFirst=$goldFirst")
            assertEquals(150, gold.price, "goldFirst=$goldFirst")
            single.buy()
            assertEquals(260, gold.screenPrice, "goldFirst=$goldFirst")
            double.buy()
            assertEquals(150, gold.screenPrice, "goldFirst=$goldFirst")
        }
    }

    @Test
    fun `a yellow gold with the circle owned costs its own price plus the double circle in both reading orders`() {
        // Charged in careers: 234 = 135 + 99 and 223 = 135 + 88.
        for ((row, doublePrice) in listOf(234 to 99, 223 to 88)) {
            for (goldFirst in listOf(true, false)) {
                val (single, double, gold) = yellowChain(100, 110, 150)
                val reads =
                    listOf(
                        { gold.updateScreenPrice(row) },
                        {
                            single.setObtainedByScan(true)
                            double.bIsVirtual = false
                            double.updateScreenPrice(doublePrice)
                        },
                    )
                (if (goldFirst) reads else reads.reversed()).forEach { it() }
                val case = "row=$row goldFirst=$goldFirst"
                assertEquals(row, gold.screenPrice, case)
                assertEquals(135, gold.price, case)
                assertEquals(0.1, gold.discount, 1e-9, case)
                double.buy()
                assertEquals(135, gold.screenPrice, case)
                double.sell(setOf(single.name))
                assertEquals(row, gold.screenPrice, case)
            }
        }
    }

    @Test
    fun `a yellow gold drops to its own price once the double circle is owned`() {
        val (single, double, gold) = yellowChain(100, 110, 150)
        single.setObtainedByScan(true)
        gold.updateScreenPrice(260)
        assertEquals(260, gold.screenPrice)
        assertEquals(150, gold.price)
        double.setObtainedByScan(true)
        gold.updateScreenPrice(150)
        assertEquals(150, gold.screenPrice)
        assertEquals(150, gold.price)
    }

    @Test
    fun `Firm Course Menace costs only its own price once Firm Conditions double circle is owned`() {
        for (goldFirst in listOf(true, false)) {
            val (_, single, double, gold) = firmConditionsChain()
            val reads =
                listOf(
                    { gold.updateScreenPrice(117) },
                    {
                        single.setObtainedByScan(true)
                        double.setObtainedByScan(true)
                    },
                )
            (if (goldFirst) reads else reads.reversed()).forEach { it() }
            assertEquals(117, gold.screenPrice, "goldFirst=$goldFirst")
            assertEquals(117, gold.price, "goldFirst=$goldFirst")
        }
    }

    @Test
    fun `a separate white row found owned after its gold was read is not subtracted from the gold`() {
        val white = entry("Base", 170, 20021)
        val gold = entry("Upgrade", 170, 20022, white)
        gold.updateScreenPrice(153)
        white.setObtainedByScan(true)
        assertEquals(153, gold.price)
        assertEquals(0.1, gold.discount, 1e-9)
    }

    @Test
    fun `a circle bought before its row is read again stays paid for`() {
        val (single, _, gold) = yellowChain(100, 110, 150)
        gold.updateScreenPrice(360)
        single.updateScreenPrice(100)
        single.buy()
        single.setObtainedByScan(true)
        assertEquals(260, gold.screenPrice)
        assertEquals(150, gold.price)
    }
}
