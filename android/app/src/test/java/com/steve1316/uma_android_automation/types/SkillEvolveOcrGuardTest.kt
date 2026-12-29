package com.steve1316.uma_android_automation.types

import com.steve1316.automation_library.utils.TextUtils
import com.steve1316.uma_android_automation.bot.Game
import com.steve1316.uma_android_automation.bot.SkillDatabase
import com.steve1316.uma_android_automation.bot.resolveSkillNameInTable
import com.steve1316.uma_android_automation.utils.FixturePng
import com.steve1316.uma_android_automation.utils.argMaxAboveFloor
import org.json.JSONObject
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import java.io.File
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.sqrt

@DisplayName("Universal Ready-to-evolve title OCR and price-coherence guards")
class SkillEvolveOcrGuardTest {
    private class Gray(val width: Int, val height: Int, val v: DoubleArray)

    private fun repoFile(relative: String): File {
        var dir: File? = File(System.getProperty("user.dir") ?: ".").absoluteFile
        repeat(8) {
            val f = File(dir, relative)
            if (f.isFile) return f
            dir = dir?.parentFile
        }
        throw AssertionError("$relative not found")
    }

    private data class ShippedSkill(val name: String, val iconId: Int, val cost: Int) {
        val isGold: Boolean get() = iconId % 10 == 2
    }

    private val shippedSkills: List<ShippedSkill> by lazy {
        val json = JSONObject(repoFile("src/data/skills.json").readText())
        json.keys().asSequence().map { key ->
            val obj = json.getJSONObject(key)
            ShippedSkill(
                name = obj.optString("name_en", key),
                iconId = obj.getInt("icon_id"),
                cost = obj.getInt("cost"),
            )
        }.toList()
    }

    private val allSkillNames: Set<String> by lazy { shippedSkills.mapTo(HashSet()) { it.name } }
    private val goldSkillNames: Set<String> by lazy { shippedSkills.filter { it.isGold }.mapTo(HashSet()) { it.name } }

    private fun fuzzyMatch(raw: String, table: Set<String>): String? =
        resolveSkillNameInTable(raw, table, fuzzySearch = true) { q, choices ->
            TextUtils.matchStringInList(q, choices, 0.7)
        }

    @Nested
    @DisplayName("Gold-only title matching")
    inner class GoldMatching {
        @Test
        fun `gold-only subset matching rescues left-clipped titles and blocks white-skill hijacks`() {
            // Unstripped ribbon text hijacks the full-table fuzzy matcher across unrelated evolved skills.
            assertFalse(fuzzyMatch("Ready to evolve! Hot Pursuit", allSkillNames) == "Hot Pursuit")
            assertFalse(fuzzyMatch("Ready to evolve! Race Planner", allSkillNames) == "Race Planner")
            assertFalse(fuzzyMatch("Ready to evolve! Refraction Arc", allSkillNames) == "Refraction Arc")

            // Constraining recovery to goldSkillNames excludes white skills ("Acceleration",
            // "Ready, Go!", "Rational") and rescues left-clipped titles cleanly.
            assertFalse("Acceleration" in goldSkillNames)
            assertFalse("Ready, Go!" in goldSkillNames)
            assertTrue("Refraction Arc" in goldSkillNames)
            assertEquals("Refraction Arc", fuzzyMatch("raction Arc", goldSkillNames))
            assertEquals("Refraction Arc", fuzzyMatch("action Arc", goldSkillNames))
            assertEquals("Hot Pursuit", fuzzyMatch("t Pursuit", goldSkillNames))
            assertEquals("Race Planner", fuzzyMatch("ce Planner", goldSkillNames))
        }
    }

    @Nested
    @DisplayName("Price coherence and anchored re-OCR gating")
    inner class PriceAndReocrGating {
        private val whiteAcceleration =
            SkillData(
                id = 201062,
                name = "Acceleration",
                description = "Slightly increase acceleration.",
                iconId = 20041,
                cost = 160,
                evalPt = 217,
                condition = "distance_type==2",
                precondition = "",
                bIsInheritedUnique = false,
                communityTier = 3,
                upgrade = 201061,
                downgrade = null,
            )

        private val goldRefractionArc =
            SkillData(
                id = 201113,
                name = "Refraction Arc",
                description = "Increase velocity on corners.",
                iconId = 20012,
                cost = 150,
                evalPt = 508,
                condition = "distance_type==3",
                precondition = "",
                bIsInheritedUnique = false,
                communityTier = 0,
                upgrade = null,
                downgrade = 201111,
            )

        @Test
        fun `exact Acceleration at 260 SP skips anchored re-OCR without a ribbon`() {
            assertFalse(shouldReocrSkillRowTitle("Acceleration", "Acceleration", false, SkillEvolveState.NONE, false, 260, 160))
        }

        @Test
        fun `exact Acceleration at 260 SP beats price-feasible Concentration during resolution`() {
            // Skip Android setup but run the real title resolver and database matcher.
            val unsafe = Class.forName("sun.misc.Unsafe").getDeclaredField("theUnsafe").apply { isAccessible = true }.get(null)
            fun <T> allocate(type: Class<T>): T = type.cast(unsafe.javaClass.getMethod("allocateInstance", Class::class.java).invoke(unsafe, type))
            fun Any.setField(name: String, value: Any) = javaClass.getDeclaredField(name).apply { isAccessible = true }.set(this, value)
            val database = allocate(SkillDatabase::class.java)
            val game = allocate(Game::class.java)
            val list = allocate(SkillList::class.java)
            val concentration = goldRefractionArc.copy(id = 200431, name = "Concentration", iconId = 20062, cost = 140, downgrade = null)
            val skills = listOf(whiteAcceleration, concentration).associateBy { it.name }
            database.setField("skillData", skills)
            game.setField("skillDatabase", database)
            list.setField("game", game)
            list.setField("entries", skills.mapValues { SkillListEntry(it.value, bIsVirtual = false, prev = null) })
            assertEquals("Concentration", database.checkSkillNameInSubset("Acceleration", setOf("Concentration")))
            val resolve = SkillList::class.java.getDeclaredMethod(
                "resolveTitleWithConstraints", String::class.java, SkillEvolveState::class.java, Boolean::class.javaPrimitiveType, Int::class.javaObjectType,
            ).apply { isAccessible = true }
            assertEquals("Acceleration", resolve.invoke(list, "Acceleration", SkillEvolveState.NONE, false, 260))
        }

        @Test
        fun `standalone white skill rejects bundled gold prices while gold skill accepts bundled prerequisite cost`() {
            val whiteMax = maxPlausibleScreenPriceForRow(whiteAcceleration, downgradeCosts = emptyList())
            val goldMax = maxPlausibleScreenPriceForRow(goldRefractionArc, downgradeCosts = listOf(210))
            assertEquals(160, whiteMax)
            assertEquals(360, goldMax)

            // An implausible price still forces re-OCR for a fuzzy title.
            for (price in listOf(276, 286, 360)) {
                assertTrue(
                    shouldReocrSkillRowTitle(
                        cachedCanonical = "Acceleration",
                        cachedRawTitle = "Acceleratlon",
                        cachedIsGold = false,
                        evolveState = SkillEvolveState.NONE,
                        bIsObtained = false,
                        parsedPrice = price,
                        maxPlausiblePrice = whiteMax,
                    ),
                    "expected re-OCR for Acceleration at $price SP",
                )
            }
            // Normal Acceleration at <= 160 SP stays on the fast path.
            assertFalse(
                shouldReocrSkillRowTitle(
                    cachedCanonical = "Acceleration",
                    cachedRawTitle = "Acceleration",
                    cachedIsGold = false,
                    evolveState = SkillEvolveState.NONE,
                    bIsObtained = false,
                    parsedPrice = 144,
                    maxPlausiblePrice = whiteMax,
                ),
            )
            // Bundled gold skill at 286 or 360 SP stays valid.
            assertFalse(
                shouldReocrSkillRowTitle(
                    cachedCanonical = "Refraction Arc",
                    cachedRawTitle = "Refraction Arc",
                    cachedIsGold = true,
                    evolveState = SkillEvolveState.READY,
                    bIsObtained = false,
                    parsedPrice = 286,
                    maxPlausiblePrice = goldMax,
                ),
            )
        }

        @Test
        fun `evolve ribbon forces anchored re-OCR even when discounted price fits white skill cost`() {
            // Even when prerequisite is already owned so the gold skill costs 120 SP (<= 160 SP),
            // detecting READY or EVOLVABLE on a row cached as white or fuzzy-matched forces re-OCR.
            for (state in listOf(SkillEvolveState.READY, SkillEvolveState.EVOLVABLE)) {
                assertTrue(
                    shouldReocrSkillRowTitle(
                        cachedCanonical = "Acceleration",
                        cachedRawTitle = "Acceleration",
                        cachedIsGold = false,
                        evolveState = state,
                        bIsObtained = false,
                        parsedPrice = 120,
                        maxPlausiblePrice = 160,
                    ),
                )
                assertTrue(
                    shouldReocrSkillRowTitle(
                        cachedCanonical = "Refraction Arc",
                        cachedRawTitle = "evolve! Refraction Arc",
                        cachedIsGold = true,
                        evolveState = state,
                        bIsObtained = false,
                        parsedPrice = 120,
                        maxPlausiblePrice = 360,
                    ),
                )
            }
        }
    }

    @Nested
    @DisplayName("skillTitleCropBox() geometry on real 1080x1920 fixtures")
    inner class CropBoxFixtureVerification {
        private fun croppedGray(png: FixturePng, yStart: Int, yEnd: Int): Gray {
            val h = yEnd - yStart
            val v = DoubleArray(png.width * h)
            for (y in 0 until h) {
                for (x in 0 until png.width) {
                    val p = png.getRGB(x, yStart + y)
                    v[y * png.width + x] = 0.114 * ((p shr 16) and 0xFF) + 0.587 * ((p shr 8) and 0xFF) + 0.299 * (p and 0xFF)
                }
            }
            return Gray(png.width, h, v)
        }

        private fun scaled(src: Gray, width: Int, height: Int): Gray {
            val sx = src.width.toDouble() / width
            val sy = src.height.toDouble() / height
            val v = DoubleArray(width * height)
            for (y in 0 until height) {
                val fy = ((y + 0.5) * sy - 0.5).coerceIn(0.0, src.height - 1.0)
                val y0 = floor(fy).toInt()
                val y1 = min(y0 + 1, src.height - 1)
                val wy = fy - y0
                for (x in 0 until width) {
                    val fx = ((x + 0.5) * sx - 0.5).coerceIn(0.0, src.width - 1.0)
                    val x0 = floor(fx).toInt()
                    val x1 = min(x0 + 1, src.width - 1)
                    val wx = fx - x0
                    val top = src.v[y0 * src.width + x0] * (1 - wx) + src.v[y0 * src.width + x1] * wx
                    val bottom = src.v[y1 * src.width + x0] * (1 - wx) + src.v[y1 * src.width + x1] * wx
                    v[y * width + x] = top * (1 - wy) + bottom * wy
                }
            }
            return Gray(width, height, v)
        }

        private fun bestCorrelation(cell: Gray, template: Gray): Double {
            val n = template.width * template.height
            val tMean = template.v.average()
            val tDev = DoubleArray(n) { template.v[it] - tMean }
            val tNorm = sqrt(tDev.sumOf { it * it })
            var best = -1.0
            for (oy in 0..cell.height - template.height) {
                for (ox in 0..cell.width - template.width) {
                    var sum = 0.0
                    for (ty in 0 until template.height) for (tx in 0 until template.width) sum += cell.v[(oy + ty) * cell.width + ox + tx]
                    val mean = sum / n
                    var cross = 0.0
                    var norm = 0.0
                    for (ty in 0 until template.height) {
                        for (tx in 0 until template.width) {
                            val d = cell.v[(oy + ty) * cell.width + ox + tx] - mean
                            cross += d * tDev[ty * template.width + tx]
                            norm += d * d
                        }
                    }
                    if (norm > 0) best = maxOf(best, cross / (sqrt(norm) * tNorm))
                }
            }
            return best
        }

        @Test
        fun `trimmed vertical band clears ribbon overhang and description bleed while preserving 100pct of glyph fixtures`() {
            // On a 250px card (which produced the 561x85 fixtures from y=0..85), skillTitleCropBox
            // slices y=11..78 (h=67), trimming both top ribbon overhang and y=81..84 description bleed.
            val cardCrop = skillTitleCropBox(984, 250)
            assertEquals(11, cardCrop.y)
            assertEquals(67, cardCrop.h)
            assertTrue(cardCrop.y + cardCrop.h <= 80, "must exclude description-line bleed at y>=81")

            // On a 230px (+)-anchored skillRowBox (starts ~12px below card top), y=10 clears the
            // 6px ribbon overhang while staying above title ascenders at y>=13.
            val anchoredCrop = skillTitleCropBox(982, 230)
            assertEquals(10, anchoredCrop.y)
            assertEquals(62, anchoredCrop.h)

            val templates =
                mapOf("◎" to "double_circle", "○" to "circle", "×" to "x").mapValues { (_, name) ->
                    val png = repoFile("android/app/src/main/assets/images/components/icon/skill_title_$name.png").inputStream().use { FixturePng.read(it) }
                    croppedGray(png, 0, png.height)
                }
            val expected =
                mapOf(
                    "double_maverick" to "◎",
                    "double_outer_post_proficiency" to "◎",
                    "double_mile_straightaways_obtained" to "◎",
                    "double_firm_conditions_obtained" to "◎",
                    "circle_corner_adept" to "○",
                    "circle_corner_adept_obtained" to "○",
                    "circle_corner_recovery" to "○",
                    "circle_tokyo_racecourse" to "○",
                    "circle_nakayama_racecourse" to "○",
                    "none_productive_plan" to null,
                    "none_up_tempo" to null,
                    "none_on_the_attack_obtained" to null,
                    "none_professor_of_curvature_gold" to null,
                    "none_professor_of_curvature_gold_obtained" to null,
                    "none_unstoppable_gold" to null,
                )
            for ((name, glyph) in expected) {
                val png = requireNotNull(javaClass.getResourceAsStream("/fixtures/skilllist/$name.png")) { "missing $name" }.use { FixturePng.read(it) }
                val trimmed = croppedGray(png, cardCrop.y, cardCrop.y + cardCrop.h)
                val cell = scaled(trimmed, (trimmed.width * SKILL_LIST_GLYPH_UPSCALE).toInt(), (trimmed.height * SKILL_LIST_GLYPH_UPSCALE).toInt())
                val scores = templates.mapValues { (_, t) -> bestCorrelation(cell, t) }
                assertEquals(glyph, argMaxAboveFloor(scores, SKILL_LIST_GLYPH_MIN_CONFIDENCE), "$name scores=$scores")
                assertTrue(scores.filterKeys { it != glyph }.values.all { it < SKILL_LIST_GLYPH_MIN_CONFIDENCE }, "$name scores=$scores")
            }
        }
    }

    @Test
    fun `SkillList wires evolve-ribbon pre-read, anchored re-OCR, price guard, and Pass 2 gold protection`() {
        val src = repoFile("android/app/src/main/java/com/steve1316/uma_android_automation/types/SkillList.kt").readText().replace("\r\n", "\n")
        assertTrue(src.contains("val bbox = skillTitleCropBox(srcBitmap.width, srcBitmap.height)"))
        assertTrue(src.contains("ScrollListEntryDetectionConfig(maxScrollStepRows = 2.65)"))
        assertTrue(src.contains("preReadEvolveState ?: if (readEvolveRibbon) readEvolveState(entry) else SkillEvolveState.NONE"))
        assertTrue(src.contains("val ribbon = if (targetHasGoldSkill) readEvolveState(entry) else SkillEvolveState.NONE"))
        assertTrue(src.contains("checkSkillNameInSubset("))
        assertTrue(src.contains("entryComponent = ButtonSkillUp,"))
    }
}
