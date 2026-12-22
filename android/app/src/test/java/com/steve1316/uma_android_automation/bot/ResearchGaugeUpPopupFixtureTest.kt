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

    private fun allocateDailyRaceTask(): DailyRaceTask {
        val unsafeClass = Class.forName("sun.misc.Unsafe")
        val theUnsafe = unsafeClass.getDeclaredField("theUnsafe").apply { isAccessible = true }.get(null)
        val task = unsafeClass.getMethod("allocateInstance", Class::class.java).invoke(theUnsafe, DailyRaceTask::class.java) as DailyRaceTask
        MiscTask::class.java.getDeclaredField("TAG").apply { isAccessible = true }.set(task, "[TEST]DailyRaceTask")
        MiscTask::class.java.getDeclaredField("lastKnownStateName").apply { isAccessible = true }.set(task, "")
        MiscTask::class.java.getDeclaredField("frames").apply { isAccessible = true }.set(task, FrozenFrameTracker())
        return task
    }

    @Test
    fun `Daily Races process meeting Research Gauge UP taps Next once and continues to completion instead of 5-UNKNOWN bailout`() {
        val task = allocateDailyRaceTask()
        val unknownsField = MiscTask::class.java.getDeclaredField("consecutiveUnknowns").apply { isAccessible = true }
        DailyRaceTask::class.java.getDeclaredField("raceSequenceCommitted").apply { isAccessible = true }.setBoolean(task, true)
        DailyRaceTask::class.java.getDeclaredField("resultsSeen").apply { isAccessible = true }.setBoolean(task, false)

        // Drive DailyRaceTask.processWith (the exact body of process()) through:
        // RACE_RESULTS -> Research Gauge UP! (UNKNOWN while sharedHandlerAllowed is false) -> DAILY_SALE_POPUP -> COMPLETE.
        var step = 0
        var popupVisible = true
        var nextTaps = 0
        var result: TaskResult? = null

        val seam =
            object : DailyRaceTask.DailyRaceProcessSeam<String> {
                override val allowFrozenRecovery: Boolean = false

                override fun captureSourceFrame(): String = "frame-$step"

                override fun detectScreenState(frame: String): DailyRaceTask.DailyRaceScreenState =
                    when {
                        step == 0 -> DailyRaceTask.DailyRaceScreenState.RACE_RESULTS
                        popupVisible -> DailyRaceTask.DailyRaceScreenState.UNKNOWN
                        step == 2 -> DailyRaceTask.DailyRaceScreenState.DAILY_SALE_POPUP
                        else -> DailyRaceTask.DailyRaceScreenState.COMPLETE
                    }

                override fun dismissResearchGaugeUpPopup(frame: String): Boolean =
                    dismissResearchGaugeUpPopup(
                        hasNext = { popupVisible },
                        readTitle = { "Research Gauge UP!" },
                        tapNext = {
                            nextTaps++
                            popupVisible = false
                            true
                        },
                    )

                override fun handleIncidentalPopups(): Boolean = false

                override fun handleState(
                    state: DailyRaceTask.DailyRaceScreenState,
                    frame: String,
                ): TaskResult? =
                    if (state == DailyRaceTask.DailyRaceScreenState.COMPLETE) {
                        TaskResult.Success(TaskResultCode.TASK_RESULT_COMPLETE, "done")
                    } else {
                        null
                    }

                override fun waitSeconds(seconds: Double) {}
            }

        while (result == null && step < 12) {
            result = task.processWith(seam)
            step++
        }

        assertEquals(1, nextTaps, "DailyRaceTask.process must tap Next once on UNKNOWN Research Gauge UP!")
        assertEquals(0, unknownsField.getInt(task), "dismissing Research Gauge UP! must reset consecutiveUnknowns")
        assertTrue(result is TaskResult.Success, "Daily Races must complete after dismissing Research Gauge UP! (got $result)")

        // Verify shared wiring in MiscTask (covers Daily Races, Team Trials, and Legend Race), DailyRaceTask, and DialogHandler reward closure.
        val misc = source("bot/misc/MiscTask.kt")
        val incidental = misc.substring(misc.indexOf("protected open fun handleIncidentalPopups(): Boolean {"))
        assertTrue(
            incidental.indexOf("dismissResearchGaugeUpPopup(game.imageUtils, game.imageUtils.getSourceBitmap())") in 0 until incidental.indexOf("tryHandleAllDialogs("),
            "MiscTask.handleIncidentalPopups must call dismissResearchGaugeUpPopup before tryHandleAllDialogs",
        )
        val daily = source("bot/misc/DailyRaceTask.kt")
        assertTrue(
            daily.contains("override fun process(): TaskResult? = processWith(defaultProcessSeam())"),
            "DailyRaceTask.process must delegate directly to processWith(defaultProcessSeam())",
        )
        assertTrue(
            daily.contains("tryDismissUnknownResearchGaugeUpPopup { seam.dismissResearchGaugeUpPopup(sourceBitmap) }"),
            "DailyRaceTask.processWith must invoke tryDismissUnknownResearchGaugeUpPopup on UNKNOWN screens",
        )
        val handler = source("bot/DialogHandler.kt")
        assertTrue(handler.contains("\"rewards_collected\""), "DialogHandler must close Rewards Collected dialogs with Close")
        assertTrue(handler.contains("\"all_rewards_earned\""), "DialogHandler must close ALL REWARDS EARNED! dialogs with Close")
    }

    @Test
    fun `Daily Races stuck Research Gauge UP popup caps consecutive dismissals and bails out before the 300-iteration ceiling`() {
        val task = allocateDailyRaceTask()
        val iterationsField = MiscTask::class.java.getDeclaredField("iterationsCompleted").apply { isAccessible = true }
        var nextTaps = 0
        var result: TaskResult? = null

        val stuckSeam =
            object : DailyRaceTask.DailyRaceProcessSeam<String> {
                override val allowFrozenRecovery: Boolean = false

                override fun captureSourceFrame(): String = "stuck-popup"

                override fun detectScreenState(frame: String): DailyRaceTask.DailyRaceScreenState =
                    DailyRaceTask.DailyRaceScreenState.UNKNOWN

                override fun dismissResearchGaugeUpPopup(frame: String): Boolean {
                    nextTaps++
                    return true
                }

                override fun handleIncidentalPopups(): Boolean = false

                override fun handleState(
                    state: DailyRaceTask.DailyRaceScreenState,
                    frame: String,
                ): TaskResult? = null

                override fun waitSeconds(seconds: Double) {}
            }

        var guard = 0
        while (result == null && guard < 350) {
            result = task.processWith(stuckSeam)
            guard++
        }

        val err = result as? TaskResult.Error
        assertTrue(err != null, "stuck popup must stop with an error")
        assertEquals(
            TaskResultCode.TASK_RESULT_UNHANDLED_EXCEPTION,
            err!!.code,
            "stuck popup must bail out on consecutive UNKNOWNs after the dismissal cap instead of hitting the 300-iteration timeout (got ${err.code}: ${err.message})",
        )
        assertEquals(DailyRaceTask.MAX_RESEARCH_GAUGE_DISMISSALS, nextTaps, "consecutive popup dismissals must stop at the cap")
        assertTrue(
            iterationsField.getInt(task) < 20,
            "stuck popup must stop well before MAX_ITERATIONS_SAFETY=300 (ran ${iterationsField.getInt(task)} iterations)",
        )
    }

    @Test
    fun `Research Gauge UP cap covers handleIncidentalPopups and survives transient missed reads on UNKNOWN`() {
        val iterationsField = MiscTask::class.java.getDeclaredField("iterationsCompleted").apply { isAccessible = true }

        // 1. Stuck popup when sharedHandlerAllowed is true and handleIncidentalPopups runs real MiscTask popup logic:
        // total Next taps must stop at MAX_RESEARCH_GAUGE_DISMISSALS (never 3 + 6 extra taps via handleIncidentalPopups).
        val incidentalTask = allocateDailyRaceTask()
        var incidentalTaps = 0
        var incidentalResult: TaskResult? = null
        val incidentalSeam =
            object : DailyRaceTask.DailyRaceProcessSeam<String> {
                override val allowFrozenRecovery: Boolean = false
                override fun captureSourceFrame(): String = "stuck-popup"
                override fun detectScreenState(frame: String): DailyRaceTask.DailyRaceScreenState = DailyRaceTask.DailyRaceScreenState.UNKNOWN
                override fun dismissResearchGaugeUpPopup(frame: String): Boolean {
                    incidentalTaps++
                    return true
                }
                override fun handleIncidentalPopups(): Boolean =
                    incidentalTask.handleIncidentalPopupsWith(
                        dismissUmaOuting = { false },
                        dismissResearchGauge = {
                            incidentalTaps++
                            true
                        },
                        waitAfterPopup = {},
                        handleDialogs = { false },
                    )
                override fun handleState(state: DailyRaceTask.DailyRaceScreenState, frame: String): TaskResult? = null
                override fun waitSeconds(seconds: Double) {}
            }
        var guard = 0
        while (incidentalResult == null && guard < 350) {
            incidentalResult = incidentalTask.processWith(incidentalSeam)
            guard++
        }
        val incErr = incidentalResult as? TaskResult.Error
        assertTrue(incErr != null && incErr.code == TaskResultCode.TASK_RESULT_UNHANDLED_EXCEPTION, "must bail out on UNKNOWN safety rail (got $incidentalResult)")
        assertEquals(
            DailyRaceTask.MAX_RESEARCH_GAUGE_DISMISSALS,
            incidentalTaps,
            "handleIncidentalPopups must respect the Research Gauge dismissal cap (no extra Next taps after cap)",
        )

        // 2. Flickering popup on UNKNOWN (2 hits, 1 transient miss, repeating): a missed read must not reset the cap.
        val flickerTask = allocateDailyRaceTask()
        var flickerLook = 0
        var flickerTaps = 0
        var flickerResult: TaskResult? = null
        val flickerSeam =
            object : DailyRaceTask.DailyRaceProcessSeam<String> {
                override val allowFrozenRecovery: Boolean = false
                override fun captureSourceFrame(): String = "flicker-$flickerLook"
                override fun detectScreenState(frame: String): DailyRaceTask.DailyRaceScreenState = DailyRaceTask.DailyRaceScreenState.UNKNOWN
                override fun dismissResearchGaugeUpPopup(frame: String): Boolean {
                    flickerLook++
                    if (flickerLook % 3 == 0) return false
                    flickerTaps++
                    return true
                }
                override fun handleIncidentalPopups(): Boolean =
                    flickerTask.handleIncidentalPopupsWith(
                        dismissUmaOuting = { false },
                        dismissResearchGauge = { false },
                        waitAfterPopup = {},
                        handleDialogs = { false },
                    )
                override fun handleState(state: DailyRaceTask.DailyRaceScreenState, frame: String): TaskResult? = null
                override fun waitSeconds(seconds: Double) {}
            }
        guard = 0
        while (flickerResult == null && guard < 350) {
            flickerResult = flickerTask.processWith(flickerSeam)
            guard++
        }
        val flkErr = flickerResult as? TaskResult.Error
        assertTrue(flkErr != null && flkErr.code == TaskResultCode.TASK_RESULT_UNHANDLED_EXCEPTION, "flickering stuck popup must bail out on UNKNOWN rail instead of 300-iteration timeout (got $flickerResult)")
        assertEquals(
            DailyRaceTask.MAX_RESEARCH_GAUGE_DISMISSALS,
            flickerTaps,
            "a transient missed read on UNKNOWN must not reset consecutiveResearchGaugeDismissals",
        )
        assertTrue(iterationsField.getInt(flickerTask) < 20, "flickering popup must stop well before 300 iterations (ran ${iterationsField.getInt(flickerTask)})")
    }
}
