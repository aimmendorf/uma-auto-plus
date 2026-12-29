package com.steve1316.uma_android_automation.types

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
