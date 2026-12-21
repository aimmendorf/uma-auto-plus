package com.steve1316.uma_android_automation.bot

import com.steve1316.uma_android_automation.bot.misc.DailyRaceTask
import com.steve1316.uma_android_automation.bot.misc.MiscTask
import com.steve1316.uma_android_automation.components.ButtonNext
import com.steve1316.uma_android_automation.utils.FixturePng
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import java.io.File
import kotlin.math.sqrt

/**
 * Verifies recognition and dismissal of the Agnes Tachyon "Research Gauge UP!" event popup:
 * ButtonNext template match and title crop on the live capture, OCR-tolerant title matching,
 * safety (only ButtonNext is ever tapped), shared wiring across Daily Races / Team Trials / Legend Race,
 * follow-up reward dialog closure, and Daily Races flow continuation instead of 5-UNKNOWN bailout.
 */
@DisplayName("Research Gauge UP! event popup")
class ResearchGaugeUpPopupFixtureTest {
    private val main = "android/app/src/main/java/com/steve1316/uma_android_automation"

    private fun repoFile(relative: String): File {
        var dir: File? = File(System.getProperty("user.dir") ?: ".").absoluteFile
        repeat(8) {
            if (File(dir, relative).isFile) return File(dir, relative)
            dir = dir?.parentFile
        }
        throw AssertionError("$relative not found from the test working directory")
    }

    private fun source(relative: String) = repoFile("$main/$relative").readText().replace("\r\n", "\n")

    private fun fixture(path: String): FixturePng =
        requireNotNull(javaClass.getResourceAsStream("/fixtures/$path.png")) { "missing fixture $path.png" }.use { FixturePng.read(it) }

    private class Gray(val width: Int, val height: Int, val v: DoubleArray)

    private fun gray(img: FixturePng, yStart: Int = 0, yEnd: Int = img.height): Gray {
        val h = yEnd - yStart
        return Gray(
            img.width,
            h,
            DoubleArray(img.width * h) {
                val x = it % img.width
                val y = yStart + it / img.width
                val argb = img.getRGB(x, y)
                0.114 * ((argb shr 16) and 0xFF) + 0.587 * ((argb shr 8) and 0xFF) + 0.299 * (argb and 0xFF)
            },
        )
    }

    private fun bestMatch(img: Gray, t: Gray, step: Int = 2): Double {
        val tMean = t.v.average()
        val tc = DoubleArray(t.v.size) { t.v[it] - tMean }
        val tNorm = sqrt(tc.sumOf { it * it })
        val n = t.v.size.toDouble()
        var best = -1.0
        var oy = 0
        while (oy <= img.height - t.height) {
            var ox = 0
            while (ox <= img.width - t.width) {
                var sum = 0.0
                var sq = 0.0
                var cross = 0.0
                for (ty in 0 until t.height) {
                    val row = (oy + ty) * img.width + ox
                    val trow = ty * t.width
                    for (tx in 0 until t.width) {
                        val p = img.v[row + tx]
                        sum += p
                        sq += p * p
                        cross += p * tc[trow + tx]
                    }
                }
                val variance = sq - sum * sum / n
                if (variance > 1e-9) {
                    val score = cross / (sqrt(variance) * tNorm)
                    if (score > best) best = score
                }
                ox += step
            }
            oy += step
        }
        return best
    }

    private val nextTemplate by lazy {
        gray(repoFile("android/app/src/main/assets/images/${ButtonNext.template.path}.png").inputStream().use { FixturePng.read(it) })
    }

    @Test
    fun `ButtonNext matches the live Research Gauge UP frame in the bottom half and the OCR crop covers the title band`() {
        val img = fixture("events/tachyon_research_gauge_up")
        assertEquals(1080, img.width)
        assertEquals(1920, img.height)

        // ButtonNext template matches in the bottom half (Region.bottomHalf).
        val score = bestMatch(gray(img, yStart = img.height / 2, yEnd = img.height), nextTemplate, step = 4)
        assertTrue(score >= 0.88, "ButtonNext must match tachyon_research_gauge_up.png in bottom half (got $score)")

        // Negative controls: Runner Selection and Team Trials Home do not show ButtonNext.
        for (neg in listOf("dailyraces/runner_selection", "teamtrials/home_rp0")) {
            val negImg = fixture(neg)
            val negScore = bestMatch(gray(negImg, yStart = negImg.height / 2, yEnd = negImg.height), nextTemplate, step = 4)
            assertTrue(negScore < 0.80, "$neg must not match ButtonNext (got $negScore)")
        }

        // The OCR crop (x=0.05..0.95, y=0.25..0.37) covers the glowing yellow-green "Research Gauge UP!" title text.
        val x0 = (img.width * RESEARCH_GAUGE_UP_X_START).toInt()
        val x1 = x0 + (img.width * RESEARCH_GAUGE_UP_X_WIDTH).toInt()
        val y0 = (img.height * RESEARCH_GAUGE_UP_Y_START).toInt()
        val y1 = y0 + (img.height * RESEARCH_GAUGE_UP_Y_HEIGHT).toInt()
        var titleYellowPixels = 0
        for (y in y0 until y1 step 2) {
            for (x in x0 until x1 step 2) {
                val argb = img.getRGB(x, y)
                val r = (argb shr 16) and 0xFF
                val g = (argb shr 8) and 0xFF
                val b = argb and 0xFF
                if (r > 220 && g > 220 && b < 160) titleYellowPixels++
            }
        }
        assertTrue(titleYellowPixels > 400, "title OCR crop must cover the 'Research Gauge UP!' yellow lettering (found $titleYellowPixels pixels)")
    }

    @Test
    fun `OCR-tolerant title matcher accepts Research Gauge UP variants and rejects unrelated or spend titles`() {
        for (good in listOf("Research Gauge UP!", "Research Gauge UP", "Research Gauge UPI", "Research Cauge UP!", "Sparks for Science\nResearch Gauge UP!")) {
            assertTrue(isResearchGaugeUpTitle(good), "must accept '$good'")
        }
        for (bad in listOf("", "Race Results", "Runner Selection", "Daily Sale", "Purchase Carats", "Age Confirmation", "Restore TP?", "Items Selected")) {
            assertFalse(isResearchGaugeUpTitle(bad), "must reject '$bad'")
        }
    }

    @Test
    fun `handler only ever taps Next and skips OCR when Next is absent`() {
        var ocrCalls = 0
        var nextTaps = 0
        assertFalse(
            dismissResearchGaugeUpPopup(
                hasNext = { false },
                readTitle = {
                    ocrCalls++
                    "Research Gauge UP!"
                },
                tapNext = {
                    nextTaps++
                    true
                },
            ),
        )
        assertEquals(0, ocrCalls, "must not run OCR when ButtonNext is not visible")
        assertEquals(0, nextTaps)

        // Wrong title with Next present (e.g. a non-event screen): must not tap Next.
        assertFalse(
            dismissResearchGaugeUpPopup(
                hasNext = { true },
                readTitle = { "Runner Selection" },
                tapNext = {
                    nextTaps++
                    true
                },
            ),
        )
        assertEquals(0, nextTaps)

        // Real popup: taps Next once and returns true.
        assertTrue(
            dismissResearchGaugeUpPopup(
                hasNext = { true },
                readTitle = { "Research Gauge UP!" },
                tapNext = {
                    nextTaps++
                    true
                },
            ),
        )
        assertEquals(1, nextTaps)

        // Safety: ResearchGaugeUpPopup.kt touches only ButtonNext, never a spend button or CoordinateTap.
        val helper = source("bot/ResearchGaugeUpPopup.kt")
        val components = Regex("\\b(Button|Label|Dialog)[A-Z]\\w*").findAll(helper).map { it.value }.toSet()
        assertEquals(setOf("ButtonNext"), components)
        assertFalse(helper.contains("CoordinateTap"))
    }

    @Test
    fun `Daily Races meeting Research Gauge UP taps Next once and continues to completion instead of 5-UNKNOWN bailout`() {
        val unsafeClass = Class.forName("sun.misc.Unsafe")
        val theUnsafe = unsafeClass.getDeclaredField("theUnsafe").apply { isAccessible = true }.get(null)
        val task = unsafeClass.getMethod("allocateInstance", Class::class.java).invoke(theUnsafe, DailyRaceTask::class.java) as DailyRaceTask
        MiscTask::class.java.getDeclaredField("TAG").apply { isAccessible = true }.set(task, "[TEST]DailyRaceTask")
        MiscTask::class.java.getDeclaredField("lastKnownStateName").apply { isAccessible = true }.set(task, "")
        MiscTask::class.java.getDeclaredField("frames").apply { isAccessible = true }.set(task, FrozenFrameTracker())

        val trackProgress =
            MiscTask::class.java.getDeclaredMethod("trackProgress", String::class.java, Boolean::class.javaPrimitiveType).apply {
                isAccessible = true
            }
        val unknownsField = MiscTask::class.java.getDeclaredField("consecutiveUnknowns").apply { isAccessible = true }

        // Simulate post-multi-race sequence: RACE_RESULTS -> Research Gauge UP! (UNKNOWN to base detector) -> DAILY_SALE_POPUP -> COMPLETE.
        var popupVisible = true
        var nextTaps = 0
        var completed = false

        // 1. Race Results seen.
        trackProgress.invoke(task, "RACE_RESULTS", false)

        // 2. Research Gauge UP! appears on the next frame; DailyRaceTask must dismiss it via the shared helper instead of accumulating 5 UNKNOWNs.
        for (tick in 1..6) {
            if (popupVisible) {
                trackProgress.invoke(task, "UNKNOWN", true)
                val dismissed =
                    task.tryDismissUnknownResearchGaugeUpPopup {
                        dismissResearchGaugeUpPopup(
                            hasNext = { popupVisible },
                            readTitle = { "Research Gauge UP!" },
                            tapNext = {
                                nextTaps++
                                popupVisible = false
                                true
                            },
                        )
                    }
                if (dismissed) continue
            } else {
                trackProgress.invoke(task, "DAILY_SALE_POPUP", false)
                trackProgress.invoke(task, "COMPLETE", false)
                completed = true
                break
            }
        }

        assertEquals(1, nextTaps, "Daily Races must tap Next exactly once to dismiss Research Gauge UP!")
        assertEquals(0, unknownsField.getInt(task), "dismissing Research Gauge UP! must reset consecutiveUnknowns")
        assertTrue(completed, "Daily Races must continue to completion instead of bailing out on 5 UNKNOWNs")

        // Verify shared wiring in MiscTask (covers Daily Races, Team Trials, and Legend Race), DailyRaceTask, and DialogHandler reward closure.
        val misc = source("bot/misc/MiscTask.kt")
        val incidental = misc.substring(misc.indexOf("protected open fun handleIncidentalPopups(): Boolean {"))
        assertTrue(
            incidental.indexOf("dismissResearchGaugeUpPopup(game.imageUtils, game.imageUtils.getSourceBitmap())") in 0 until incidental.indexOf("tryHandleAllDialogs("),
            "MiscTask.handleIncidentalPopups must call dismissResearchGaugeUpPopup before tryHandleAllDialogs",
        )
        val daily = source("bot/misc/DailyRaceTask.kt")
        assertTrue(
            daily.contains("tryDismissUnknownResearchGaugeUpPopup { dismissResearchGaugeUpPopup(game.imageUtils, sourceBitmap) }"),
            "DailyRaceTask.process must invoke tryDismissUnknownResearchGaugeUpPopup on UNKNOWN screens",
        )
        val handler = source("bot/DialogHandler.kt")
        assertTrue(handler.contains("\"rewards_collected\""), "DialogHandler must close Rewards Collected dialogs with Close")
        assertTrue(handler.contains("\"all_rewards_earned\""), "DialogHandler must close ALL REWARDS EARNED! dialogs with Close")
    }
}
