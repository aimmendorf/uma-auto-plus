package com.steve1316.uma_android_automation.bot

import com.steve1316.uma_android_automation.bot.campaigns.UraFinale
import com.steve1316.uma_android_automation.types.SkillCharge
import com.steve1316.uma_android_automation.types.SkillData
import com.steve1316.uma_android_automation.types.SkillList
import com.steve1316.uma_android_automation.types.SkillListEntry
import com.steve1316.uma_android_automation.types.Trainee
import com.steve1316.uma_android_automation.types.ownedAfterScan
import org.json.JSONObject
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import java.io.File

/** Golds that sit above a ○ and a ◎, planned and bought from the shipped skill links through the real [SkillList] and [SkillPlan]. */
@DisplayName("Golds over a circle and a double circle")
class GoldSkillRowTest {
    private val skills: Map<Int, SkillData> =
        run {
            var dir: File? = File(System.getProperty("user.dir") ?: ".").absoluteFile
            while (dir != null && !File(dir, "src/data/skills.json").isFile) dir = dir.parentFile
            val root = JSONObject(File(dir ?: throw AssertionError("skills.json not found"), "src/data/skills.json").readText())
            root.keys().asSequence().map { root.getJSONObject(it) }.associate { row ->
                row.getInt("id") to
                    SkillData(
                        id = row.getInt("id"),
                        name = row.getString("name_en"),
                        description = "",
                        iconId = row.getInt("icon_id"),
                        cost = row.optInt("cost", 0),
                        evalPt = row.optInt("eval_pt", 0),
                        condition = "",
                        precondition = "",
                        bIsInheritedUnique = false,
                        communityTier = null,
                        upgrade = if (row.isNull("upgrade")) null else row.getInt("upgrade"),
                        downgrade = if (row.isNull("downgrade")) null else row.getInt("downgrade"),
                    )
            }
        }

    /** Gold ids whose chain holds a ○ and a ◎. */
    private val golds: List<Int> =
        skills.values.filter { it.bIsGold && skills[it.downgrade]?.name?.endsWith(" ◎") == true }.map { it.id }

    private val theUnsafe = Class.forName("sun.misc.Unsafe").getDeclaredField("theUnsafe").apply { isAccessible = true }.get(null)

    private fun <T> allocate(type: Class<T>): T = type.cast(theUnsafe.javaClass.getMethod("allocateInstance", Class::class.java).invoke(theUnsafe, type))

    private fun put(target: Any, owner: Class<*>, field: String, value: Any) = owner.getDeclaredField(field).apply { isAccessible = true }.set(target, value)

    /** One chain in a [SkillList] built without its constructor: everything virtual until [scan] reads its row. */
    private inner class Shop(goldId: Int, owned: Set<String> = emptySet()) {
        private val chain: List<SkillListEntry> =
            generateSequence(skills.getValue(goldId)) { skills[it.downgrade] }.toList().reversed().fold(emptyList()) { built, data ->
                built + SkillListEntry(data, bIsVirtual = true, prev = built.lastOrNull())
            }
        val gold: SkillListEntry = chain.last()
        val double: SkillListEntry = chain[chain.size - 2]
        val circle: SkillListEntry = chain[chain.size - 3]
        val list: SkillList = allocate(SkillList::class.java)
        private val plan: SkillPlan = allocate(SkillPlan::class.java)

        init {
            val trainee = Trainee()
            trainee.ownedSkillNames += owned
            val campaign = allocate(UraFinale::class.java)
            put(campaign, Campaign::class.java, "trainee", trainee)
            put(list, SkillList::class.java, "campaign", campaign)
            put(list, SkillList::class.java, "entries", chain.associateBy { it.name })
            for (set in listOf("deadTapSkills", "ownedThisSession", "upgradeRowsLogged")) put(list, SkillList::class.java, set, mutableSetOf<String>())
        }

        /** What a scan does with one row once its title and price are read. */
        fun scan(title: String, price: Int, obtained: Boolean = false) {
            val resolve = SkillList::class.java.getDeclaredMethod("resolveInPlaceUpgradeRow", String::class.java, Int::class.java, Boolean::class.java)
            val row = requireNotNull(list.getEntry(resolve.apply { isAccessible = true }.invoke(list, title, price, obtained) as String))
            row.setObtainedByScan(ownedAfterScan(obtained, row.name, emptySet()))
            row.bIsVirtual = false
            row.updateScreenPrice(price)
        }

        fun planned(names: List<String>, skillPoints: Int): Map<String, Int> {
            val settings =
                SkillPlan.SkillPlanSettings(
                    bIsEnabled = true,
                    strategy = SkillPlan.SpendingStrategy.DEFAULT,
                    bEnableBuyInheritedUniqueSkills = false,
                    bEnableBuyNegativeSkills = false,
                    skillNames = names,
                )
            val pick =
                SkillPlan::class.java.getDeclaredMethod("getUserPlannedSkills", SkillPlan.SkillPlanSettings::class.java, SkillList::class.java, List::class.java, Int::class.java)
            @Suppress("UNCHECKED_CAST")
            return pick.apply { isAccessible = true }.invoke(plan, settings, list, emptyList<String>(), skillPoints) as Map<String, Int>
        }
    }

    @Test
    fun `the shipped data has fourteen such golds, each with its own row above two in-place whites`() {
        assertEquals(14, golds.size)
        for (id in golds) {
            val shop = Shop(id)
            assertTrue(shop.circle.name.endsWith(" ○") && shop.circle.bIsInPlace && shop.double.bIsInPlace, shop.gold.name)
            assertFalse(shop.gold.bIsInPlace, shop.gold.name)
        }
    }

    @Test
    fun `a circle row handled first with the gold row missed never sells the gold`() {
        for (id in golds) {
            val shop = Shop(id)
            val (circle, double, gold) = listOf(shop.circle.name, shop.double.name, shop.gold.name)
            assertEquals(listOf(circle), namesBoughtOnInPlaceRow(shop.circle, listOf(circle, gold), emptySet()), gold)
            assertEquals(listOf(circle, double), namesBoughtOnInPlaceRow(shop.circle, listOf(circle, double, gold), emptySet()), gold)
            assertEquals(listOf(circle), namesBoughtOnInPlaceRow(shop.circle, listOf(circle, double, gold), setOf(double)), gold)
            assertEquals(listOf(double), namesBoughtOnInPlaceRow(shop.double, listOf(double, gold), emptySet()), gold)
        }
    }

    @Test
    fun `a planned gold whose row is not on screen buys nothing`() {
        for (id in golds) {
            val shop = Shop(id)
            shop.scan(shop.circle.name, shop.circle.baseCost)
            assertEquals(emptyMap<String, Int>(), shop.planned(listOf(shop.gold.name), 2000), shop.gold.name)
            assertFalse(shop.circle.bIsObtained || shop.double.bIsObtained || shop.gold.bIsObtained, shop.gold.name)
        }
    }

    @Test
    fun `a planned gold with nothing owned is planned at the price of its whole chain in both reading orders`() {
        for (id in golds) {
            for (goldFirst in listOf(true, false)) {
                val shop = Shop(id)
                val row = shop.circle.baseCost + shop.double.baseCost + shop.gold.baseCost
                val reads = listOf({ shop.scan(shop.gold.name, row) }, { shop.scan(shop.circle.name, shop.circle.baseCost) })
                (if (goldFirst) reads else reads.reversed()).forEach { it() }
                assertEquals(mapOf(shop.gold.name to row), shop.planned(listOf(shop.gold.name), 2000), "${shop.gold.name} goldFirst=$goldFirst")
                assertTrue(shop.circle.bIsObtained && shop.double.bIsObtained)
            }
        }
    }

    @Test
    fun `a circle owned from an earlier visit is not subtracted from a gold row read before it showed`() {
        for (id in golds) {
            val name = skills.getValue(id).name
            val circleName = Shop(id).circle.name
            // The row that proves the ○: read as ◎, or still titled ○ with the ○ known to be owned.
            for ((title, owned) in listOf(Shop(id).double.name to emptySet(), circleName to setOf(circleName))) {
                val shop = Shop(id, owned)
                val goldPrice = shop.gold.baseCost * 9 / 10
                shop.scan(name, shop.double.baseCost + goldPrice)
                shop.scan(title, shop.double.baseCost)
                assertEquals(goldPrice, shop.gold.price, "$name after $title")
                assertEquals(
                    mapOf(shop.double.name to shop.double.baseCost, name to goldPrice),
                    shop.planned(listOf(shop.double.name, name), 2000),
                    "$name after $title",
                )
            }
        }
    }

    @Test
    fun `a buy that was charged for two tiers owns both and keeps the balance on screen`() {
        for (id in golds) {
            val shop = Shop(id)
            shop.scan(shop.gold.name, shop.circle.baseCost + shop.double.baseCost + shop.gold.baseCost)
            shop.scan(shop.circle.name, shop.circle.baseCost)
            val spent = shop.circle.baseCost + shop.double.baseCost
            val charges = shop.list.commitVerifiedBuy(shop.circle, 747, BuyTapResult.Bought(747 - shop.circle.baseCost, 747 - spent))
            assertEquals(listOf(SkillCharge(shop.circle, shop.circle.baseCost), SkillCharge(shop.double, shop.double.baseCost)), charges, shop.gold.name)
            assertEquals(747 - spent, shop.list.skillPoints, shop.gold.name)
            assertTrue(shop.circle.bIsObtained && shop.double.bIsObtained && !shop.gold.bIsObtained, shop.gold.name)
            assertEquals(shop.gold.baseCost, shop.gold.screenPrice, "the gold row now costs only itself: ${shop.gold.name}")
            shop.list.sellAllSkills()
            assertTrue(shop.circle.bIsObtained && shop.double.bIsObtained, "owned for the session: ${shop.gold.name}")
        }
    }

    @Test
    fun `an ordinary buy owns one tier, whatever small difference was charged`() {
        for (id in golds) {
            for (extra in listOf(0, 9)) {
                val shop = Shop(id)
                shop.scan(shop.circle.name, shop.circle.baseCost)
                val left = 747 - shop.circle.baseCost - extra
                assertEquals(listOf(SkillCharge(shop.circle, shop.circle.baseCost + extra)), shop.list.commitVerifiedBuy(shop.circle, 747, BuyTapResult.Bought(left, left)))
                assertEquals(left, shop.list.skillPoints)
                assertTrue(shop.circle.bIsObtained && !shop.double.bIsObtained, shop.gold.name)
            }
        }
    }

    @Test
    fun `the buy line prints the points charged, which a bought gold's own price no longer shows`() {
        for (id in golds) {
            val shop = Shop(id)
            val row = shop.circle.baseCost + shop.double.baseCost + shop.gold.baseCost
            shop.scan(shop.gold.name, row)
            assertEquals(row, shop.gold.screenPrice, shop.gold.name)
            shop.gold.markObtained()
            assertEquals(shop.gold.baseCost, shop.gold.price, shop.gold.name)
        }

        val path = "src/main/java/com/steve1316/uma_android_automation/bot/SkillPlan.kt"
        val source = listOf(File(path), File("android/app/$path")).first { it.isFile }.readText().replace("\r\n", "\n")
        val start = source.indexOf("private fun recordVerifiedBuy(")
        assertTrue(start >= 0)
        val buyLines = source.substring(start, source.indexOf("\n    }\n", start)).lines().filter { "Buying " in it }.map { it.trim() }
        assertEquals(listOf("""MessageLog.i(TAG, "[INFO] Buying \"${'$'}{entry.name}\" for ${'$'}points pts")"""), buyLines)
    }
}
