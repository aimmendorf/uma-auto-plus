package com.steve1316.uma_android_automation.types

import com.steve1316.uma_android_automation.utils.FixturePng
import com.steve1316.uma_android_automation.utils.SparkPixelSampler
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import java.io.File

/** Live crops of the Learn screen's Confirm and Reset row (src/test/resources/fixtures/skilllist, see PROVENANCE.md). */
@DisplayName("Skill List empty selection")
class SkillListSelectionEmptyTest {
    private val bandTop = 1540

    private fun buttons(name: String): SparkPixelSampler {
        val file = listOf(File("src/test/resources/fixtures/skilllist/$name"), File("app/src/test/resources/fixtures/skilllist/$name")).first { it.exists() }
        val png = file.inputStream().use { FixturePng.read(it) }
        return SparkPixelSampler { x, y -> png.getRGB(x, y - bandTop) }
    }

    private fun SparkPixelSampler.isEmpty(width: Int = 1080, height: Int = 1700, confirm: Pair<Int, Int> = 540 to 1621, reset: Pair<Int, Int> = 930 to 1620): Boolean =
        isSkillListSelectionEmpty(this, width, height, confirm.first, confirm.second, reset.first, reset.second)

    private fun SparkPixelSampler.dimmed(): SparkPixelSampler =
        SparkPixelSampler { x, y ->
            val p = argb(x, y)
            (0xFF shl 24) or ((((p shr 16) and 0xFF) * 6 / 10) shl 16) or ((((p shr 8) and 0xFF) * 6 / 10) shl 8) or ((p and 0xFF) * 6 / 10)
        }

    @Test
    fun `only the darkened Confirm beside a white Reset proves that nothing is selected`() {
        val nothing = buttons("learn_buttons_nothing_selected.png")
        val one = buttons("learn_buttons_one_selected.png")
        assertTrue(nothing.isEmpty())
        assertFalse(one.isEmpty(), "a pick is still selected")
        assertFalse(one.dimmed().isEmpty(), "a dimmed screen darkens Confirm as well, but Reset too")
        assertFalse(nothing.isEmpty(reset = 540 to 1621), "Reset must be seen")
        assertFalse(nothing.isEmpty(confirm = 950 to 1621), "samples outside the frame are no proof")
    }

    @Test
    fun `a Confirm that is darkened but not green is some other button`() {
        val nothing = buttons("learn_buttons_nothing_selected.png")
        val grey =
            SparkPixelSampler { x, y ->
                val p = nothing.argb(x, y)
                if (x < 740) (p and 0xFF.inv()) or (((p shr 8) and 0xFF) - 5) else p
            }
        assertFalse(grey.isEmpty())
    }

    @Test
    fun `one look that still shows a pick forbids the empty verdict`() {
        fun emptyConfirmed(nothingSelected: List<Boolean>): Boolean {
            val looks = nothingSelected.iterator()
            var confirmed = false
            confirmAndExitSkillList(
                maxAttempts = nothingSelected.size,
                clickConfirm = { true },
                waitAfterConfirm = {},
                drainDialogs = { emptyList() },
                clickBack = { true },
                waitAfterBack = {},
                waitSettle = {},
                isStillOnSkillList = { true },
                isNothingSelected = { looks.next() },
                onEmptySelectionConfirmed = { confirmed = true },
            )
            return confirmed
        }
        assertTrue(emptyConfirmed(listOf(true, true, true)))
        for (picked in 0..2) assertFalse(emptyConfirmed(List(3) { it != picked }), "look $picked")
    }

    @Test
    fun `the check follows the screen width`() {
        val half = buttons("learn_buttons_nothing_selected.png").let { full -> SparkPixelSampler { x, y -> full.argb(x * 2, y * 2) } }
        assertTrue(half.isEmpty(width = 540, height = 850, confirm = 270 to 810, reset = 465 to 810))
        val halfPicked = buttons("learn_buttons_one_selected.png").let { full -> SparkPixelSampler { x, y -> full.argb(x * 2, y * 2) } }
        assertFalse(halfPicked.isEmpty(width = 540, height = 850, confirm = 270 to 810, reset = 465 to 810))
    }

    @Test
    fun `the live exit path asks the screen before it calls the selection empty`() {
        val path = "src/main/java/com/steve1316/uma_android_automation/types/SkillList.kt"
        val source = listOf(File(path), File("app/$path")).first { it.exists() }.readText().replace("\r\n", "\n")
        assertTrue(source.contains("isNothingSelected = { seam.isNothingSelected() },"))
        val live = source.substringAfter("private fun defaultConfirmSeam()").substringBefore("internal fun confirmAndExitWith")
        assertTrue(live.contains("override fun isNothingSelected(): Boolean {"))
        assertTrue(live.contains("return isSkillListSelectionEmpty("))
    }
}
