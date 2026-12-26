package com.steve1316.uma_android_automation.bot.campaigns

import com.steve1316.uma_android_automation.types.Mood
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.File

/**
 * A turn no training is good enough for must still be spent: mood recovery refuses at Normal mood until a training was completed, and the bot then
 * read the same turn until it stopped. Runs the real recovery order on a small career; the parts that need a live Game are pinned in the source.
 */
class TrackblazerRecoveryFallbackTest {
    /** Mood recovery refuses as `Campaign.recoverMood` does, and every recovery that lands ends the turn. */
    private class Career(var turn: Int, var mood: Mood, var energy: Int, var firstTrainingCheck: Boolean) {
        val actions = mutableListOf<String>()

        fun pass(): String? {
            val turnBefore = turn
            val used =
                recoverTurnWithoutTraining(
                    mood = mood,
                    energy = energy,
                    recoverMood = {
                        if (firstTrainingCheck && mood == Mood.NORMAL) {
                            false
                        } else {
                            actions += "mood on turn $turn"
                            mood = mood.increment()
                            turn++
                            true
                        }
                    },
                    turnUnspent = { turn == turnBefore },
                    recoverEnergy = {
                        actions += "rest on turn $turn"
                        energy = (energy + 50).coerceAtMost(100)
                        turn++
                        true
                    },
                )
            if (used != null) firstTrainingCheck = false
            return used
        }
    }

    @Test
    fun `turn 9 at energy 20 and Normal mood before the first training rests instead of staying on the turn`() {
        val career = Career(turn = 9, mood = Mood.NORMAL, energy = 20, firstTrainingCheck = true)
        assertEquals("RECOVER_ENERGY", career.pass())
        assertEquals(10, career.turn)
        assertEquals(listOf("rest on turn 9"), career.actions)
    }

    @Test
    fun `a restart in the middle of a career rests once and may recover mood again afterwards`() {
        val career = Career(turn = 41, mood = Mood.NORMAL, energy = 35, firstTrainingCheck = true)
        assertEquals("RECOVER_ENERGY", career.pass())
        assertFalse(career.firstTrainingCheck)
        assertEquals("RECOVER_MOOD", career.pass())
        assertEquals(listOf("rest on turn 41", "mood on turn 42"), career.actions)
    }

    @Test
    fun `energy recovery follows a failed mood recovery only while the turn is unspent`() {
        for (unspent in listOf(true, false)) {
            val calls = mutableListOf<String>()
            val used =
                recoverTurnWithoutTraining(
                    mood = Mood.BAD,
                    energy = 45,
                    recoverMood = { calls.add("mood") && false },
                    turnUnspent = { calls.add("check") && unspent },
                    recoverEnergy = { calls.add("energy") },
                )
            if (unspent) {
                assertEquals("RECOVER_ENERGY", used)
                assertEquals(listOf("mood", "check", "energy"), calls)
            } else {
                assertNull(used)
                assertEquals(listOf("mood", "check"), calls)
            }
        }
    }

    @Test
    fun `the first recovery is chosen as before and a landed one is the only action`() {
        fun first(mood: Mood, energy: Int): List<String> {
            val calls = mutableListOf<String>()
            recoverTurnWithoutTraining(mood, energy, { calls.add("mood") }, { error("asked after a landed recovery") }, { calls.add("energy") })
            return calls
        }
        assertEquals(listOf("mood"), first(Mood.NORMAL, 20))
        assertEquals(listOf("mood"), first(Mood.BAD, 60))
        assertEquals(listOf("mood"), first(Mood.AWFUL, 0))
        assertEquals(listOf("energy"), first(Mood.NORMAL, 19))
        assertEquals(listOf("energy"), first(Mood.GOOD, 40))
    }

    @Test
    fun `no recovery landing leaves the turn open for the next read`() {
        assertNull(recoverTurnWithoutTraining(Mood.NORMAL, 20, { false }, { true }, { false }))
    }

    @Test
    fun `every completed Trackblazer training clears the first training check`() {
        val blocks = Regex("""if \(training\.executeTraining\(\w+\)\) \{([^}]*)\}""").findAll(trackblazer).map { it.groupValues[1] }.toList()
        assertEquals(3, blocks.size)
        assertEquals(3, Regex("""training\.executeTraining\(""").findAll(trackblazer).count(), "a training outside these blocks would keep the flag")
        for (block in blocks) assertTrue(block.contains("training.firstTrainingCheck = false"), block)
    }

    @Test
    fun `both training backouts share the recovery, which proves the Main screen before each action`() {
        assertEquals(2, Regex("""advanced = recoverInsteadOfTraining\(""").findAll(trackblazer).count())
        val body = trackblazer.substringAfter("private fun recoverInsteadOfTraining(").substringBefore("\n    }\n")
        assertTrue(body.indexOf("if (!checkMainScreen()) return false") in 0 until body.indexOf("recoverTurnWithoutTraining("))
        assertTrue(body.contains("if (ProgressTracker.taps() == tapsBefore) checkMainScreen() else turnMovedSince(date.day, trainee.energy, trainee.mood) == false"))
        assertTrue(body.indexOf("training.firstTrainingCheck = false") > body.indexOf("?: return false"), "only a recovery that landed clears the flag")
    }

    @Test
    fun `the real mood recovery refuses before the first training by answering false`() {
        val body = source("Campaign.kt").substringAfter("open fun recoverMood(", "").substringBefore("\n    }\n")
        val refusal = body.substringAfter("return if (training.firstTrainingCheck && trainee.mood == Mood.NORMAL && ", "").substringBefore("\n        } else if (", "")
        assertEquals("false", refusal.trim().lines().last().trim(), "the career above refuses the same way")
    }

    private val trackblazer by lazy { source("campaigns/Trackblazer.kt") }

    private fun source(file: String): String {
        var dir: File? = File(System.getProperty("user.dir") ?: ".")
        val relative = "src/main/java/com/steve1316/uma_android_automation/bot/$file"
        while (dir != null && !File(dir, relative).isFile && !File(dir, "app/$relative").isFile) dir = dir.parentFile
        val root = requireNotNull(dir) { "missing $relative" }
        return File(root, relative).takeIf { it.isFile }.let { it ?: File(root, "app/$relative") }.readText().replace("\r\n", "\n")
    }
}
