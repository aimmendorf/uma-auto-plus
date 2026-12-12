package com.steve1316.uma_android_automation

import com.steve1316.uma_android_automation.bot.SparkRowKind
import com.steve1316.uma_android_automation.utils.FixturePng
import com.steve1316.uma_android_automation.utils.SparkPixelSampler
import com.steve1316.uma_android_automation.utils.readLegacySparkRows
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import java.io.File

/**
 * Guards the post-Auto-Select Legacy Select path:
 * 1. The fixed Sparks-close tap (538, 1774) lands directly on the Home tab on Legacy Select, so
 *    closing must never fire unless the Sparks view was proven open and Legacy Select is not already
 *    visible.
 * 2. After passive lineage capture finishes (or throws), Legacy Select must be re-verified on a
 *    fresh capture before clicking Next; if the screen already moved away, return Continue so the
 *    launch loop re-detects instead of clicking Next on Home and halting the queue.
 * 3. If Legacy Select is confirmed on screen and ButtonNext misses transiently, retry Next up to
 *    the retry cap before failing the launch.
 */
@DisplayName("Legacy Select post-Auto-Select navigation and Sparks close safety")
class LegacySelectNavigationTest {
    private val navigator by lazy { source("CareerLaunchNavigator.kt") }

    @Nested
    @DisplayName("real frame geometry")
    inner class FrameGeometry {
        @Test
        fun `Sparks close coordinate hits Close on the Sparks modal and lands on the Home tab on Legacy Select`() {
            val sparksFrame = loadFixturePng("fixtures/legacy/legacy_sparks_first.png")
            val legacyBottom = loadFixturePng("fixtures/legacy/legacy_select_bottom_controls.png")
            val closeButton = loadAssetPng("components/button/close.png")
            val autoSelectButton = loadAssetPng("components/button/auto_select.png")
            val nextButton = loadAssetPng("components/button/next.png")
            val homeTab = loadAssetPng("components/button/menu_bar_home_selected.png")

            // Sparks view proves itself open via STAT factor rows and shows ButtonClose at (538, 1774).
            val sparksRows = readLegacySparkRows(SparkPixelSampler { x, y -> sparksFrame.getRGB(x, y) }, sparksFrame.height)
            assertTrue(sparksRows.any { it.kind == SparkRowKind.STAT }, "Sparks modal must have STAT factor rows")
            val closeOnSparks = bestGrayNcc(sparksFrame, closeButton, minY = 1400)
            assertTrue(closeOnSparks.score >= 0.90, "ButtonClose matches Sparks modal (${closeOnSparks.score})")
            assertTrue(
                kotlin.math.abs(closeOnSparks.centerX - 538) <= 25 && kotlin.math.abs(closeOnSparks.centerY - 1774) <= 25,
                "Sparks Close sits at (538, 1774), got (${closeOnSparks.centerX}, ${closeOnSparks.centerY})",
            )

            // Legacy Select has Auto-Select and Next, NO Close button, and its Home tab covers (538, 1774).
            // legacy_select_bottom_controls.png is cropped at y = 1400..1920, so full-screen y = cropY + 1400.
            val closeOnLegacy = bestGrayNcc(legacyBottom, closeButton)
            assertTrue(closeOnLegacy.score < 0.80, "Legacy Select must not match ButtonClose (${closeOnLegacy.score})")
            val autoOnLegacy = bestGrayNcc(legacyBottom, autoSelectButton)
            val nextOnLegacy = bestGrayNcc(legacyBottom, nextButton)
            assertTrue(autoOnLegacy.score >= 0.90, "Legacy Select shows ButtonAutoSelect (${autoOnLegacy.score})")
            assertTrue(nextOnLegacy.score >= 0.90, "Legacy Select shows ButtonNext (${nextOnLegacy.score})")

            val homeOnLegacy = bestGrayNcc(legacyBottom, homeTab)
            assertTrue(homeOnLegacy.score >= 0.70, "Legacy Select bottom bar shows the Home tab label (${homeOnLegacy.score})")
            // menu_bar_home_selected.png matches the "Home" label strip at the base of the tab; the
            // clickable Home tab building artwork rises ~155px directly above it, covering (538, 1774).
            val homeLeft = homeOnLegacy.centerX - (homeTab.width / 2)
            val homeRight = homeOnLegacy.centerX + (homeTab.width / 2)
            val homeLabelTop = homeOnLegacy.centerY + 1400 - (homeTab.height / 2)
            val homeLabelBottom = homeOnLegacy.centerY + 1400 + (homeTab.height / 2)
            assertTrue(
                538 in homeLeft..homeRight && 1774 in (homeLabelTop - 160)..homeLabelBottom,
                "blind legacy_sparks_close (538, 1774) lands on Legacy Select's Home tab [$homeLeft..$homeRight, ${homeLabelTop - 160}..$homeLabelBottom]",
            )
            val closeSpotRgb = legacyBottom.getRGB(538, 1774 - 1400)
            val closeR = (closeSpotRgb ushr 16) and 0xFF
            val closeG = (closeSpotRgb ushr 8) and 0xFF
            val closeB = closeSpotRgb and 0xFF
            assertTrue(
                closeR - closeB >= 80 && closeG in 110..190,
                "pixel at (538, 1774) on Legacy Select is the warm tan Home building icon, not a white Close button (RGB=$closeR,$closeG,$closeB)",
            )
        }
    }

    @Nested
    @DisplayName("decision logic")
    inner class Decisions {
        @Test
        fun `Sparks close tap is allowed only when Sparks was proven open and Legacy Select is not already visible`() {
            assertFalse(shouldTapLegacySparksClose(sparksViewProvenOpen = false, legacySelectVisible = false))
            assertFalse(shouldTapLegacySparksClose(sparksViewProvenOpen = false, legacySelectVisible = true))
            assertFalse(shouldTapLegacySparksClose(sparksViewProvenOpen = true, legacySelectVisible = true))
            assertTrue(shouldTapLegacySparksClose(sparksViewProvenOpen = true, legacySelectVisible = false))
        }

        @Test
        fun `missing Legacy Select after lineage capture re-detects instead of clicking Next on another screen`() {
            var nextClicked = false
            val outcome =
                stepLegacySelectAfterAutoSelect(
                    runLineageCapture = true,
                    captureLineage = {},
                    isLegacySelectVisible = { false },
                    clickNext = {
                        nextClicked = true
                        true
                    },
                    priorNextFailures = 0,
                )
            assertEquals(LegacyPostAutoSelectOutcome.REDETECT_SCREEN, outcome)
            assertFalse(nextClicked, "Next must never be clicked when Legacy Select is not confirmed after capture")

            var nextAfterThrow = false
            val throwOutcome =
                stepLegacySelectAfterAutoSelect(
                    runLineageCapture = true,
                    captureLineage = { throw RuntimeException("capture error") },
                    isLegacySelectVisible = { false },
                    clickNext = {
                        nextAfterThrow = true
                        true
                    },
                    priorNextFailures = 0,
                )
            assertEquals(LegacyPostAutoSelectOutcome.REDETECT_SCREEN, throwOutcome)
            assertFalse(nextAfterThrow)
        }

        @Test
        fun `confirmed Legacy Select after lineage capture advances when Next succeeds`() {
            val events = mutableListOf<String>()
            val outcome =
                stepLegacySelectAfterAutoSelect(
                    runLineageCapture = true,
                    captureLineage = { events += "capture" },
                    isLegacySelectVisible = {
                        events += "visible"
                        true
                    },
                    clickNext = {
                        events += "next"
                        true
                    },
                    priorNextFailures = 0,
                )
            assertEquals(LegacyPostAutoSelectOutcome.ADVANCED, outcome)
            assertEquals(listOf("capture", "visible", "next"), events)

            val skipEvents = mutableListOf<String>()
            val skippedCapture =
                stepLegacySelectAfterAutoSelect(
                    runLineageCapture = false,
                    captureLineage = { skipEvents += "capture" },
                    isLegacySelectVisible = {
                        skipEvents += "visible"
                        true
                    },
                    clickNext = {
                        skipEvents += "next"
                        true
                    },
                    priorNextFailures = 0,
                )
            assertEquals(LegacyPostAutoSelectOutcome.ADVANCED, skippedCapture)
            assertEquals(listOf("next"), skipEvents)
        }

        @Test
        fun `missed ButtonNext retries while Legacy Select stays on screen, re-detects if the screen moved, and fails after the retry cap`() {
            // Transient miss while Legacy Select is still on screen -> retry Next up to the cap.
            assertEquals(
                LegacyPostAutoSelectOutcome.RETRY_NEXT,
                stepLegacySelectAfterAutoSelect(
                    runLineageCapture = false,
                    captureLineage = {},
                    isLegacySelectVisible = { true },
                    clickNext = { false },
                    priorNextFailures = 0,
                ),
            )
            assertEquals(
                LegacyPostAutoSelectOutcome.RETRY_NEXT,
                stepLegacySelectAfterAutoSelect(
                    runLineageCapture = false,
                    captureLineage = {},
                    isLegacySelectVisible = { true },
                    clickNext = { false },
                    priorNextFailures = LEGACY_NEXT_MAX_RETRIES - 2,
                ),
            )
            // Retry cap reached on confirmed Legacy Select -> safe bounded halt.
            assertEquals(
                LegacyPostAutoSelectOutcome.FAILED,
                stepLegacySelectAfterAutoSelect(
                    runLineageCapture = false,
                    captureLineage = {},
                    isLegacySelectVisible = { true },
                    clickNext = { false },
                    priorNextFailures = LEGACY_NEXT_MAX_RETRIES - 1,
                ),
            )
            // Screen moved away before Next clicked -> re-detect without halting.
            assertEquals(
                LegacyPostAutoSelectOutcome.REDETECT_SCREEN,
                stepLegacySelectAfterAutoSelect(
                    runLineageCapture = false,
                    captureLineage = {},
                    isLegacySelectVisible = { false },
                    clickNext = { false },
                    priorNextFailures = LEGACY_NEXT_MAX_RETRIES - 1,
                ),
            )
        }
    }

    @Nested
    @DisplayName("navigator wiring")
    inner class Wiring {
        @Test
        fun `captureLineageTelemetry never calls returnFromLegacySparksView when the Sparks view did not open`() {
            val capture =
                navigator
                    .substringAfter("private fun captureLineageTelemetry()")
                    .substringBefore("private fun ocrLineageAncestorBlock(")
            val notOpenBranch =
                capture
                    .substringAfter("if (rows.none { it.kind == SparkRowKind.STAT }) {")
                    .substringBefore("\n        }")
            assertFalse(
                notOpenBranch.contains("returnFromLegacySparksView("),
                "must never fire legacy_sparks_close taps when no factor rows proved the Sparks view opened",
            )
            assertTrue(
                capture.contains("returnFromLegacySparksView(sparksViewProvenOpen = true)"),
                "closing Sparks runs only after factor rows proved the Sparks view opened",
            )
        }

        @Test
        fun `returnFromLegacySparksView checks Legacy Select and Sparks presence before sending a close tap`() {
            val closeHelper =
                navigator
                    .substringAfter("private fun returnFromLegacySparksView(")
                    .substringBefore("private fun handlePreRunConfirmation()")
            assertTrue(closeHelper.contains("shouldTapLegacySparksClose("), "close loop must gate on shouldTapLegacySparksClose")
            assertTrue(closeHelper.contains("ButtonClose.click("), "prefer ButtonClose template before fixed-coordinate fallback")
            assertTrue(
                closeHelper.contains("readLegacySparkRows("),
                "fixed-coordinate fallback must verify Sparks rows are still on screen so (538, 1774) never hits Home",
            )
        }

        @Test
        fun `handleLegacySelectScreen re-verifies Legacy Select after capture and retries ButtonNext on confirmed Legacy Select`() {
            val handle =
                navigator
                    .substringAfter("private fun handleLegacySelectScreen(): TransitionResult {")
                    .substringBefore("private fun captureLineageTelemetry()")
            assertTrue(handle.contains("stepLegacySelectAfterAutoSelect("), "post-Auto-Select branch must route through stepLegacySelectAfterAutoSelect")
            assertTrue(handle.contains("isLegacySelectVisible = { isLegacySelectVisible() }"), "must re-verify Legacy Select on a fresh capture before clicking Next")
            assertTrue(handle.contains("LegacyPostAutoSelectOutcome.REDETECT_SCREEN ->"), "must return Continue to re-detect when Legacy Select is no longer on screen")
            assertTrue(handle.contains("LegacyPostAutoSelectOutcome.RETRY_NEXT ->"), "must retry Next when confirmed Legacy Select misses ButtonNext transiently")
            assertTrue(handle.contains("legacyNextClickFailures"), "must track consecutive ButtonNext misses up to the retry cap")
            assertTrue(
                handle.contains("LegacyPostAutoSelectOutcome.ADVANCED -> {\n                    legacyNextClickFailures = 0") &&
                    handle.contains("LegacyPostAutoSelectOutcome.REDETECT_SCREEN -> {\n                    legacyNextClickFailures = 0") &&
                    handle.contains("LegacyPostAutoSelectOutcome.RETRY_NEXT -> {\n                    legacyNextClickFailures++") &&
                    handle.contains("LegacyPostAutoSelectOutcome.FAILED -> {\n                    legacyNextClickFailures = 0"),
                "every Legacy Select post-Auto-Select outcome must update or clear legacyNextClickFailures",
            )
        }

        @Test
        fun `every navigation resets legacyNextClickFailures before entering the loop, including startLaunchOver`() {
            val navStart = navigator.indexOf("fun navigate(")
            val restartBranch = navigator.indexOf("if (restartingLaunch) {\n            restartingLaunch = false\n        } else {", navStart)
            val reset = navigator.indexOf("        legacyNextClickFailures = 0\n", restartBranch)
            val loop = navigator.indexOf("for (attempt in 0 until MAX_DETECTION_ATTEMPTS) {", restartBranch)
            assertTrue(restartBranch in navStart until loop, "restartingLaunch branch precedes the loop")
            assertTrue(reset in restartBranch until loop, "navigate() must reset legacyNextClickFailures = 0 after restartingLaunch so a second navigation never inherits an old miss count")
        }
    }

    private data class NccMatch(
        val score: Double,
        val centerX: Int,
        val centerY: Int,
    )

    private fun loadFixturePng(resourcePath: String): FixturePng {
        val stream = requireNotNull(javaClass.classLoader?.getResourceAsStream(resourcePath)) { "missing fixture $resourcePath" }
        return stream.use { FixturePng.read(it) }
    }

    private fun loadAssetPng(relativePath: String): FixturePng {
        var dir: File? = File(System.getProperty("user.dir") ?: ".").absoluteFile
        repeat(8) {
            for (candidate in listOf(File(dir, "android/app/src/main/assets/images/$relativePath"), File(dir, "src/main/assets/images/$relativePath"))) {
                if (candidate.isFile) return candidate.inputStream().use { FixturePng.read(it) }
            }
            dir = dir?.parentFile
        }
        throw AssertionError("missing asset $relativePath")
    }

    private fun bestGrayNcc(
        haystack: FixturePng,
        needle: FixturePng,
        minY: Int = 0,
        step: Int = 2,
    ): NccMatch {
        fun luma(argb: Int): Double {
            val r = (argb ushr 16) and 0xFF
            val g = (argb ushr 8) and 0xFF
            val b = argb and 0xFF
            return 0.299 * r + 0.587 * g + 0.114 * b
        }
        val hw = haystack.width
        val hh = haystack.height
        val hayLuma = DoubleArray(hw * hh)
        for (y in minY until hh) {
            val row = y * hw
            for (x in 0 until hw) {
                hayLuma[row + x] = luma(haystack.getRGB(x, y))
            }
        }
        val nw = needle.width
        val nh = needle.height
        val n = nw * nh
        val tmpl = DoubleArray(n)
        var tMean = 0.0
        for (y in 0 until nh) {
            for (x in 0 until nw) {
                val v = luma(needle.getRGB(x, y))
                tmpl[y * nw + x] = v
                tMean += v
            }
        }
        tMean /= n
        var tVar = 0.0
        for (i in 0 until n) {
            val d = tmpl[i] - tMean
            tmpl[i] = d
            tVar += d * d
        }
        var bestScore = -1.0
        var bestOx = 0
        var bestOy = minY
        for (oy in minY..(hh - nh) step step) {
            for (ox in 0..(hw - nw) step step) {
                var sMean = 0.0
                for (y in 0 until nh) {
                    val hRow = (oy + y) * hw + ox
                    for (x in 0 until nw) {
                        sMean += hayLuma[hRow + x]
                    }
                }
                sMean /= n
                var num = 0.0
                var sVar = 0.0
                for (y in 0 until nh) {
                    val hRow = (oy + y) * hw + ox
                    val tRow = y * nw
                    for (x in 0 until nw) {
                        val sd = hayLuma[hRow + x] - sMean
                        num += sd * tmpl[tRow + x]
                        sVar += sd * sd
                    }
                }
                val denom = kotlin.math.sqrt(sVar * tVar)
                if (denom > 1e-6) {
                    val score = num / denom
                    if (score > bestScore) {
                        bestScore = score
                        bestOx = ox
                        bestOy = oy
                    }
                }
            }
        }
        return NccMatch(bestScore, bestOx + nw / 2, bestOy + nh / 2)
    }

    private fun source(relative: String): String {
        var dir: File? = File(System.getProperty("user.dir") ?: ".").absoluteFile
        repeat(8) {
            val candidate = File(dir, "android/app/src/main/java/com/steve1316/uma_android_automation/$relative")
            if (candidate.isFile) return candidate.readText().replace("\r\n", "\n")
            dir = dir?.parentFile
        }
        throw AssertionError("$relative not found")
    }
}
