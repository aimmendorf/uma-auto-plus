package com.steve1316.uma_android_automation.bot.campaigns

import android.graphics.Bitmap
import com.steve1316.uma_android_automation.bot.Campaign
import com.steve1316.uma_android_automation.bot.Training
import com.steve1316.uma_android_automation.types.Mood
import com.steve1316.uma_android_automation.types.Trainee
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * Recovery targets the Mood Floor, so asking for it at the floor does nothing and the bot reads the same turn until it stops. Runs the real
 * `shouldRecoverMood` with Trackblazer's item decision, on a Trackblazer built without its constructor (it needs a live Game).
 */
class TrackblazerMoodFloorTest {
    private val unsafeType = Class.forName("sun.misc.Unsafe")
    private val unsafe = unsafeType.getDeclaredField("theUnsafe").apply { isAccessible = true }.get(null)

    private fun <T> allocate(type: Class<T>): T = type.cast(unsafeType.getMethod("allocateInstance", Class::class.java).invoke(unsafe, type))!!

    private fun Any.set(owner: Class<*>, name: String, value: Any?) = owner.getDeclaredField(name).apply { isAccessible = true }.set(this, value)

    /** A training was already completed, so the first training check is off. */
    private fun recovers(floor: Mood, mood: Mood, energy: Int, cupcakes: Int): Boolean {
        val campaign = allocate(Trackblazer::class.java)
        campaign.set(Campaign::class.java, "training", allocate(Training::class.java))
        campaign.set(Campaign::class.java, "moodFloor", floor)
        campaign.set(
            Campaign::class.java,
            "trainee",
            Trainee().apply {
                this.mood = mood
                this.energy = energy
            },
        )
        campaign.set(Trackblazer::class.java, "currentInventory", mapOf("Plain Cupcake" to cupcakes))
        return campaign.shouldRecoverMood(allocate(Bitmap::class.java))
    }

    @Test
    fun `floor Normal at Normal mood leaves the turn to another action`() {
        assertFalse(recovers(Mood.NORMAL, Mood.NORMAL, energy = 70, cupcakes = 1))
        assertFalse(recovers(Mood.NORMAL, Mood.NORMAL, energy = 100, cupcakes = 0))
        assertFalse(recovers(Mood.NORMAL, Mood.NORMAL, energy = 69, cupcakes = 0))
        assertFalse(recovers(Mood.NORMAL, Mood.NORMAL, energy = 69, cupcakes = 1))
    }

    @Test
    fun `floor Normal below Normal mood still follows the item decision`() {
        for (mood in listOf(Mood.BAD, Mood.AWFUL)) {
            assertTrue(recovers(Mood.NORMAL, mood, energy = 70, cupcakes = 1), "$mood: high energy saves the cupcake")
            assertTrue(recovers(Mood.NORMAL, mood, energy = 40, cupcakes = 0), "$mood: nothing else can raise the mood")
            assertFalse(recovers(Mood.NORMAL, mood, energy = 40, cupcakes = 1), "$mood: the cupcake raises the mood")
        }
    }

    @Test
    fun `floors Good and Great decide as before`() {
        for (floor in listOf(Mood.GOOD, Mood.GREAT)) {
            for (mood in listOf(Mood.AWFUL, Mood.BAD, Mood.NORMAL)) {
                assertTrue(recovers(floor, mood, energy = 70, cupcakes = 1), "$floor $mood")
                assertTrue(recovers(floor, mood, energy = 40, cupcakes = 0), "$floor $mood")
                assertFalse(recovers(floor, mood, energy = 40, cupcakes = 1), "$floor $mood")
            }
            assertEquals(floor == Mood.GREAT, recovers(floor, Mood.GOOD, energy = 40, cupcakes = 1), "above Normal only the floor decides")
            assertFalse(recovers(floor, Mood.GREAT, energy = 70, cupcakes = 0))
        }
    }
}
