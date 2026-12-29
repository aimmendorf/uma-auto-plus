package com.steve1316.uma_android_automation.types

import com.steve1316.uma_android_automation.utils.FixturePng
import org.json.JSONObject
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.File

class SkillEvolveRibbonNoiseTest {
    private val skills by lazy {
        val file = generateSequence(File(System.getProperty("user.dir")).absoluteFile) { it.parentFile }
            .map { File(it, "src/data/skills.json") }.first { it.isFile }
        val data = JSONObject(file.readText())
        data.keys().asSequence().map { data.getJSONObject(it) }.toList()
    }

    @Test
    fun `Rising Dragon title crop includes the outlined evolve text above the gold card`() {
        val path = "/fixtures/skilllist/evolve_ready_rising_dragon.png"
        val png = requireNotNull(javaClass.getResourceAsStream(path)) { "Missing $path" }.use { FixturePng.read(it) }
        assertEquals(1080, png.width)
        assertEquals(296, png.height)

        // The contour includes the ribbon. Mirror getSkillListEntryTitle in fixture coordinates.
        val cardTop = 25
        val row = BoundingBox(x = 47, y = 8, w = 1027 - 47 + 1, h = 273 - 8 + 1)
        val title = BoundingBox(
            x = row.x + (row.w * 0.142).toInt(),
            y = row.y,
            w = (row.w * 0.57).toInt(),
            h = (row.h * 0.338).toInt(),
        )
        assertEquals(559, title.w)
        assertEquals(89, title.h)

        // Only count ink above the card so its gold background cannot pass as yellow lettering.
        var outline = 0
        var fill = 0
        for (y in title.y until minOf(title.y + 34, cardTop)) {
            for (x in title.x until title.x + 100) {
                val pixel = png.getRGB(x, y)
                val r = (pixel shr 16) and 0xff
                val g = (pixel shr 8) and 0xff
                val b = pixel and 0xff
                if (r < 170 && g in 40..99 && b < 50 && r > g + 40) outline++
                if (r >= 245 && g >= 225 && b < 160) fill++
            }
        }
        assertTrue(outline >= 100, "Expected dark brown evolve! outline, found $outline pixels")
        assertTrue(fill >= 10, "Expected bright yellow evolve! fill, found $fill pixels")
    }

    @Test
    fun `all shipped names survive unchanged`() {
        assertEquals(895, skills.size)
        for (skill in skills) {
            val name = skill.getString("name_en")
            assertEquals(name, stripEvolveRibbonNoise(name))
        }
    }

    @Test
    fun `gold names survive inline multiline and misread ribbons`() {
        val gold = skills.filter { it.getInt("icon_id") % 10 == 2 }.map { it.getString("name_en") }
        assertTrue(gold.containsAll(listOf("Refraction Arc", "Race Planner")))
        val prefixes = listOf(
            "evolve! ", "Ready to evolve! ", "Ready to evolve!\n", "Evolvable ", "Evolvable\n",
            "ev0lve! ", "Reedy to evolve! ", "to evolve! ", "Ready to ev0lve!\n", "Ready to\nevolve!\n", "volve!\n",
        )
        for (name in gold) {
            for (prefix in prefixes) assertEquals(name, stripEvolveRibbonNoise(prefix + name), prefix + name)
        }
    }

    @Test
    fun `inline suffix is stripped`() {
        assertEquals("Hot Pursuit", stripEvolveRibbonNoise("Hot Pursuit evolve!"))
        assertEquals("Race Planner", stripEvolveRibbonNoise("Race Planner Ready to evolve!"))
    }

    @Test
    fun `ribbon alone keeps the original text instead of an empty title`() {
        assertEquals("Ready to evolve!", stripEvolveRibbonNoise(" Ready to evolve! "))
        assertEquals("Evolvable", stripEvolveRibbonNoise("Evolvable"))
    }
}
