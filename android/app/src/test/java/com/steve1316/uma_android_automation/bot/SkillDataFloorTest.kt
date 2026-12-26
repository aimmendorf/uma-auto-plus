package com.steve1316.uma_android_automation.bot

import com.steve1316.uma_android_automation.types.SkillData
import org.json.JSONObject
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import java.io.File

/**
 * Invariant tests over the shipped skill data (`src/data/skills.json`, the file the app seeds
 * its skill table from) pinning the price-floor facts the finalization guard's design rests
 * on. The guard performs NO scan-free price-floor acceptance, because the data cannot support
 * one: purchasable negative skills cost 40 before any discount (below the mid-career 42
 * early-exit heuristic), and hint discounts are observed off the screen, never bounded by
 * repository data. These tests fail loudly when future data moves either floor, forcing that
 * design decision to be revisited instead of silently rotting.
 */
@DisplayName("Shipped skill-data price floors")
class SkillDataFloorTest {
    private fun loadSkills(): List<JSONObject> {
        // Gradle runs JVM tests with the module directory as CWD; walk up until the repo's
        // data file is found so the test also works from the repo root.
        var dir: File? = File(System.getProperty("user.dir"))
        var file: File? = null
        repeat(5) {
            val candidate = File(dir, "src/data/skills.json")
            if (candidate.isFile) {
                file = candidate
                return@repeat
            }
            dir = dir?.parentFile
        }
        val data = requireNotNull(file) { "src/data/skills.json not found from ${System.getProperty("user.dir")}" }
        val root = JSONObject(data.readText())
        return root.keys().asSequence().map { root.getJSONObject(it) }.toList()
    }

    @Test
    fun `the data loads and covers the full roster of skills`() {
        val skills = loadSkills()
        assertTrue(skills.size > 600, "expected the full skill table, got ${skills.size}")
    }

    @Test
    fun `the cheapest purchasable skill is a 40-point negative - below the 42 heuristic, so no floor acceptance is sound`() {
        val priced = loadSkills().filter { it.optInt("cost", 0) > 0 }
        val minCost = priced.minOf { it.getInt("cost") }
        assertEquals(40, minCost, "the purchasable price floor moved - revisit the finalization guard's no-floor design note")
        assertTrue(
            minCost < SkillPlan.SKILL_POINTS_EARLY_EXIT_FLOOR,
            "a legal purchase below the mid-career early-exit heuristic exists, which is exactly why the guard never uses that heuristic for acceptance",
        )
    }

    @Test
    fun `every skill priced below 70 is negative-family - the cheapest normal skill costs 70`() {
        val priced = loadSkills().filter { it.optInt("cost", 0) > 0 }
        val below70 = priced.filter { it.getInt("cost") < 70 }
        assertTrue(below70.isNotEmpty())
        for (skill in below70) {
            assertEquals(
                4,
                skill.getInt("icon_id") % 10,
                "\"${skill.optString("name_en")}\" costs ${skill.getInt("cost")} but is not negative-family - the non-negative floor moved below 70",
            )
        }
        val minNonNegative = priced.filter { it.getInt("icon_id") % 10 != 4 }.minOf { it.getInt("cost") }
        assertEquals(70, minNonNegative, "the non-negative price floor moved - the 42 mid-career heuristic (70 at the deepest observed 40% discount) no longer derives")
    }

    @Test
    fun `no purple penalty has a downgrade and every gold over a circle and a double circle links above both`() {
        val skills = loadSkills()
        val byId = skills.associateBy { it.getInt("id") }
        val penalties = skills.filter { it.getString("name_en").endsWith("×") || it.getInt("icon_id") % 10 == 4 }
        assertTrue(penalties.isNotEmpty())
        for (penalty in penalties) {
            assertTrue(
                penalty.isNull("downgrade"),
                "\"${penalty.getString("name_en")}\" (${penalty.getInt("id")}) must never have a downgrade",
            )
        }
        // Lowest tier first, the game's group_rate order.
        val chains =
            listOf(
                listOf(200013, 200012, 200011, 200014),
                listOf(200063, 200062, 200061, 200064),
                listOf(200153, 200152, 200151, 200154),
                listOf(200173, 200172, 200171, 200174),
                listOf(200193, 200192, 200191, 200194),
                listOf(200962, 200961, 200963),
                listOf(201102, 201101, 201103),
                listOf(201112, 201111, 201113),
                listOf(201172, 201171, 201173),
                listOf(201252, 201251, 201253),
                listOf(201382, 201381, 201383),
                listOf(201392, 201391, 201393),
                listOf(201452, 201451, 201453),
            )
        for (chain in chains) {
            for ((index, id) in chain.withIndex()) {
                val row = requireNotNull(byId[id]) { "missing $id" }
                assertEquals(chain.getOrNull(index - 1), if (row.isNull("downgrade")) null else row.getInt("downgrade"), "downgrade of $id")
                assertEquals(chain.getOrNull(index + 1), if (row.isNull("upgrade")) null else row.getInt("upgrade"), "upgrade of $id")
            }
        }
    }

    @Test
    fun `isVelocitySkill distinguishes positive speed skills from greens, recoveries, pure acceleration, and debuffs`() {
        val byName =
            loadSkills().associate { obj ->
                val name = obj.getString("name_en")
                name to
                    SkillData(
                        id = obj.getInt("id"),
                        name = name,
                        description = obj.optString("desc_en", ""),
                        iconId = obj.getInt("icon_id"),
                        cost = obj.optInt("cost", 0),
                        evalPt = obj.optInt("eval_pt", 0),
                        condition = obj.optString("condition", ""),
                        precondition = obj.optString("precondition", ""),
                        bIsInheritedUnique = obj.optBoolean("inherited", false),
                        communityTier = if (obj.isNull("community_tier")) null else obj.getInt("community_tier"),
                        upgrade = if (obj.isNull("upgrade")) null else obj.getInt("upgrade"),
                        downgrade = if (obj.isNull("downgrade")) null else obj.getInt("downgrade"),
                    )
            }
        val expectedVelocity =
            listOf(
                "Fast-Paced",
                "Straightaway Adept",
                "Medium Straightaways ○",
                "Medium Corners ○",
                "High Speed",
                "Steady Gait",
                "Graceful Gait",
                "Rushing Gale!",
                "Adrenaline Rush",
                "Speed Eater",
                "Sun's Blessing",
                "Burning Spirit GUTS",
                "Radiant Star",
            )
        for (name in expectedVelocity) {
            val skill = requireNotNull(byName[name]) { "missing $name" }
            assertTrue(SkillPlan.isVelocitySkill(skill), "\"$name\" must classify as a velocity skill")
        }
        val expectedNonVelocity =
            listOf(
                "Firm Conditions ○",
                "Firm Course Menace",
                "Corner Recovery ○",
                "Swinging Maestro",
                "Nimble Navigator",
                "Groundwork",
                "Focus",
                "KEEP IT REAL.",
                "Corner Adept ×",
                "Blatant Fear",
            )
        for (name in expectedNonVelocity) {
            val skill = requireNotNull(byName[name]) { "missing $name" }
            assertFalse(SkillPlan.isVelocitySkill(skill), "\"$name\" must NOT classify as a velocity skill")
        }
    }
}
