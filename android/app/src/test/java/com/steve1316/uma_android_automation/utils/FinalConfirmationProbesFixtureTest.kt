package com.steve1316.uma_android_automation.utils

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test

/**
 * Final Confirmation mode-tab pixel probes on the promoted Final Confirmation crops (see
 * src/test/resources/fixtures/finalconfirmation/PROVENANCE.md) and, as cross-screen negatives, on the
 * existing Grand Concert full-screen fixtures. Pins that Normal Career and Independent Training are each
 * positively classified, that the two-tab recognizer accepts both modes, and that the probe REFUSES
 * screens it has no two-tab evidence for.
 */
@DisplayName("Final Confirmation mode-tab pixel probes")
class FinalConfirmationProbesFixtureTest {
    private val cache = mutableMapOf<String, FixturePng>()

    private fun image(path: String): FixturePng =
        cache.getOrPut(path) {
            val stream = requireNotNull(javaClass.getResourceAsStream(path)) { "missing fixture $path" }
            stream.use { FixturePng.read(it) }
        }

    private fun modeSampler(name: String): SparkPixelSampler {
        val img = image("/fixtures/finalconfirmation/$name.png")
        return SparkPixelSampler { x, y -> img.getRGB(x, y) }
    }

    private fun grandConcertSampler(name: String): SparkPixelSampler {
        val img = image("/fixtures/grandconcert/$name.png")
        return SparkPixelSampler { x, y -> img.getRGB(x, y) }
    }

    // Synthetic samplers for the malformed / ambiguous cases that cannot be photographed cleanly.
    private val greenArgb = (0xFF shl 24) or (137 shl 16) or (210 shl 8) or 8
    private val whiteArgb = (0xFF shl 24) or (246 shl 16) or (245 shl 8) or 249

    private fun uniform(argb: Int) = SparkPixelSampler { _, _ -> argb }

    private fun tabs(left: Int, right: Int) =
        SparkPixelSampler { x, _ ->
            if (x < FinalConfirmationTabGeometry.INDEPENDENT_TAB_SAMPLE_X - FinalConfirmationTabGeometry.SAMPLE_HALF) left else right
        }

    @Test
    fun `the promoted crops are the expected 1080x360 top strip`() {
        for (name in listOf("normal_career", "independent_training")) {
            val img = image("/fixtures/finalconfirmation/$name.png")
            assertEquals(1080, img.width, name)
            assertEquals(360, img.height, name)
        }
    }

    // --- test 1: Normal Career fixture -> NORMAL_CAREER_VERIFIED -------------------------------------
    @Test
    fun `normal career fixture classifies as NORMAL_CAREER_VERIFIED`() {
        assertEquals(FinalConfirmationMode.NORMAL_CAREER_VERIFIED, classifyFinalConfirmationMode(modeSampler("normal_career")))
    }

    // --- test 2: Independent Training fixture -> INDEPENDENT_TRAINING_VERIFIED -----------------------
    @Test
    fun `independent training fixture classifies as INDEPENDENT_TRAINING_VERIFIED`() {
        assertEquals(
            FinalConfirmationMode.INDEPENDENT_TRAINING_VERIFIED,
            classifyFinalConfirmationMode(modeSampler("independent_training")),
        )
    }

    // --- test 16 (evidence list): the discriminator green fractions are pinned ----------------------
    @Test
    fun `the tab green fractions are fully separated on both fixtures`() {
        val normal = modeSampler("normal_career")
        val indep = modeSampler("independent_training")
        // Normal Career: left green, right white.
        assertEquals(
            1.0,
            finalConfirmationTabGreenFraction(normal, FinalConfirmationTabGeometry.NORMAL_TAB_SAMPLE_X, FinalConfirmationTabGeometry.NORMAL_TAB_SAMPLE_Y),
            1e-9,
        )
        assertEquals(
            0.0,
            finalConfirmationTabGreenFraction(normal, FinalConfirmationTabGeometry.INDEPENDENT_TAB_SAMPLE_X, FinalConfirmationTabGeometry.INDEPENDENT_TAB_SAMPLE_Y),
            1e-9,
        )
        // Independent Training: mirror image.
        assertEquals(
            0.0,
            finalConfirmationTabGreenFraction(indep, FinalConfirmationTabGeometry.NORMAL_TAB_SAMPLE_X, FinalConfirmationTabGeometry.NORMAL_TAB_SAMPLE_Y),
            1e-9,
        )
        assertEquals(
            1.0,
            finalConfirmationTabGreenFraction(indep, FinalConfirmationTabGeometry.INDEPENDENT_TAB_SAMPLE_X, FinalConfirmationTabGeometry.INDEPENDENT_TAB_SAMPLE_Y),
            1e-9,
        )
    }

    // --- test 4: both tabs green -> MODE_UNRECOGNIZED ------------------------------------------------
    @Test
    fun `both tabs green is MODE_UNRECOGNIZED`() {
        assertEquals(FinalConfirmationMode.MODE_UNRECOGNIZED, classifyFinalConfirmationMode(uniform(greenArgb)))
        assertEquals(FinalConfirmationMode.MODE_UNRECOGNIZED, classifyFinalConfirmationMode(tabs(greenArgb, greenArgb)))
    }

    // --- test 5: neither tab green -> MODE_UNRECOGNIZED ----------------------------------------------
    @Test
    fun `neither tab green is MODE_UNRECOGNIZED`() {
        assertEquals(FinalConfirmationMode.MODE_UNRECOGNIZED, classifyFinalConfirmationMode(uniform(whiteArgb)))
        assertEquals(FinalConfirmationMode.MODE_UNRECOGNIZED, classifyFinalConfirmationMode(tabs(whiteArgb, whiteArgb)))
    }

    // --- test 3: ambiguous / malformed colours -> MODE_UNRECOGNIZED ----------------------------------
    @Test
    fun `ambiguous mid colours are MODE_UNRECOGNIZED`() {
        // A dim grey-green that never clears the dominance margin on either tab.
        val murky = (0xFF shl 24) or (90 shl 16) or (110 shl 8) or 95
        assertEquals(FinalConfirmationMode.MODE_UNRECOGNIZED, classifyFinalConfirmationMode(uniform(murky)))
        assertEquals(FinalConfirmationMode.MODE_UNRECOGNIZED, classifyFinalConfirmationMode(tabs(murky, whiteArgb)))
    }

    // --- test 7 + Normal recognition: the two-tab recognizer accepts BOTH real modes ----------------
    @Test
    fun `finalConfirmationScreenPresent is true on both real modes`() {
        assertTrue(finalConfirmationScreenPresent(modeSampler("normal_career")))
        assertTrue(finalConfirmationScreenPresent(modeSampler("independent_training")))
    }

    @Test
    fun `finalConfirmationScreenPresent is false when no single tab is selected`() {
        assertFalse(finalConfirmationScreenPresent(uniform(whiteArgb)))
        assertFalse(finalConfirmationScreenPresent(uniform(greenArgb)))
    }

    // --- cross-screen negatives: the probe refuses in-career screens that are not this control ------
    // These include screens that ARE green-dominant at a tab sample point (the concert result banner,
    // the training screens) but are not the two-tab pill strip -- the green+white signature rejects them.
    @Test
    fun `non-confirmation grand concert screens are not misclassified as a career mode`() {
        for (name in listOf(
            "career_main_turn1",
            "concert_pending",
            "career_complete",
            "concert_success_banner",
            "training_guts_before",
            "training_panel_hidden",
        )) {
            val sampler = grandConcertSampler(name)
            assertEquals(
                FinalConfirmationMode.MODE_UNRECOGNIZED,
                classifyFinalConfirmationMode(sampler),
                "grandconcert/$name should not read as a career-mode tab",
            )
            assertFalse(finalConfirmationScreenPresent(sampler), "grandconcert/$name should not be a mode screen")
        }
    }

    // A Grand Concert career launch is a Normal Career: its Final Confirmation carries the same tab
    // strip with Normal Career selected, so the probe correctly reads it as NORMAL_CAREER_VERIFIED.
    @Test
    fun `a grand concert final confirmation reads as NORMAL_CAREER_VERIFIED`() {
        assertEquals(
            FinalConfirmationMode.NORMAL_CAREER_VERIFIED,
            classifyFinalConfirmationMode(grandConcertSampler("final_confirmation")),
        )
    }

    @Test
    fun `preRunConfirmationDetected blocks colour-only CAREER RANK false match while previous career screens are ahead`() {
        val careerRank = image("/fixtures/finalconfirmation/career_rank_transient.png")
        assertEquals(1080, careerRank.width)
        assertEquals(360, careerRank.height)

        // Shifting the CAREER RANK top strip down 224 px reproduces the live sliding-band frame
        // where the raw colour probe reads left-green, right-white as a Final Confirmation tab bar.
        val shiftedCareerRank =
            SparkPixelSampler { x, y ->
                if (y >= 224) careerRank.getRGB(x, y - 224) else whiteArgb
            }
        assertTrue(
            finalConfirmationScreenPresent(shiftedCareerRank),
            "shifted CAREER RANK fixture must satisfy the raw colour probe to reproduce the live false match",
        )

        var probeCalls = 0
        assertFalse(
            com.steve1316.uma_android_automation.CareerLaunchNavigator.preRunConfirmationDetected(
                templateMatched = false,
                colourProbe = {
                    probeCalls++
                    finalConfirmationScreenPresent(shiftedCareerRank)
                },
                previousCareerScreensAhead = true,
            ),
            "colour-only probe must not trigger PRE_RUN_CONFIRMATION while previous career screens are ahead",
        )
        assertEquals(0, probeCalls, "colour probe lambda must stay unevaluated when previous career screens are ahead")

        // Real Final Confirmation frames still pass when no previous career screens are ahead.
        assertTrue(
            com.steve1316.uma_android_automation.CareerLaunchNavigator.preRunConfirmationDetected(
                templateMatched = false,
                colourProbe = { finalConfirmationScreenPresent(modeSampler("normal_career")) },
                previousCareerScreensAhead = false,
            ),
        )
        assertTrue(
            com.steve1316.uma_android_automation.CareerLaunchNavigator.preRunConfirmationDetected(
                templateMatched = false,
                colourProbe = { finalConfirmationScreenPresent(modeSampler("independent_training")) },
                previousCareerScreensAhead = false,
            ),
        )

        // A real Start Career template match still passes even if previousCareerScreensAhead is true,
        // without evaluating the colour probe lambda.
        var probeCallsOnTemplate = 0
        assertTrue(
            com.steve1316.uma_android_automation.CareerLaunchNavigator.preRunConfirmationDetected(
                templateMatched = true,
                colourProbe = {
                    probeCallsOnTemplate++
                    false
                },
                previousCareerScreensAhead = true,
            ),
        )
        assertEquals(0, probeCallsOnTemplate, "colour probe lambda must stay unevaluated when a Start Career template matched")

        // Behavioural check through CareerLaunchNavigator.detectPreRunConfirmationOnScreen and navigate():
        // before HOME_SCREEN sets launchFlowEntered, previousCareerCompleteMode blocks the colour-only CAREER RANK
        // false match; once HOME_SCREEN advances launchFlowEntered, the real Final Confirmation fixture matches.
        val prevRunning = com.steve1316.automation_library.utils.BotService.isRunning
        val prevStop = com.steve1316.uma_android_automation.StartModule.queueStopRequested
        try {
            com.steve1316.automation_library.utils.BotService.isRunning = true
            com.steve1316.uma_android_automation.StartModule.queueStopRequested = false
            val ctx = object : android.content.ContextWrapper(null) {}
            val nav = com.steve1316.uma_android_automation.CareerLaunchNavigator(ctx)
            var step = 0
            var colourBeforeHomeResult: Boolean? = null
            var colourAfterHomeResult: Boolean? = null
            var probeEvaluatedBeforeHome = false
            nav.testScreenDetector = { _, _ ->
                step++
                if (step == 1) {
                    colourBeforeHomeResult =
                        nav.detectPreRunConfirmationOnScreen(
                            templateMatched = { false },
                            colourProbe = {
                                probeEvaluatedBeforeHome = true
                                finalConfirmationScreenPresent(shiftedCareerRank)
                            },
                        )
                    com.steve1316.uma_android_automation.CareerLaunchNavigator.LaunchScreenState.HOME_SCREEN
                } else {
                    colourAfterHomeResult =
                        nav.detectPreRunConfirmationOnScreen(
                            templateMatched = { false },
                            colourProbe = { finalConfirmationScreenPresent(modeSampler("normal_career")) },
                        )
                    com.steve1316.uma_android_automation.StartModule.queueStopRequested = true
                    com.steve1316.uma_android_automation.CareerLaunchNavigator.LaunchScreenState.UNKNOWN
                }
            }
            nav.navigate(reuseLastLaunchSetup = true, previousCareerComplete = true)
            assertEquals(false, colourBeforeHomeResult, "before Home, CAREER RANK colour probe must not detect PRE_RUN_CONFIRMATION")
            assertFalse(probeEvaluatedBeforeHome, "colour probe must not run while previousCareerComplete screens are ahead")
            assertEquals(true, colourAfterHomeResult, "after HOME_SCREEN sets launchFlowEntered, real Final Confirmation colour probe must match")
            assertTrue(
                nav.detectPreRunConfirmationOnScreen(
                    templateMatched = { false },
                    colourProbe = { finalConfirmationScreenPresent(modeSampler("independent_training")) },
                ),
            )
        } finally {
            com.steve1316.automation_library.utils.BotService.isRunning = prevRunning
            com.steve1316.uma_android_automation.StartModule.queueStopRequested = prevStop
        }

        // Production call site in detectScreenState delegates to detectPreRunConfirmationOnScreen.
        var dir: java.io.File? = java.io.File(System.getProperty("user.dir") ?: ".").absoluteFile
        var navFile: java.io.File? = null
        repeat(8) {
            val f = java.io.File(dir, "android/app/src/main/java/com/steve1316/uma_android_automation/CareerLaunchNavigator.kt")
            if (f.isFile) navFile = f
            dir = dir?.parentFile
        }
        val detect = navFile!!.readText().replace("\r\n", "\n").substringAfter("private fun detectScreenState(").substringBefore("private fun hasDialogBannerForHomeGuard(")
        val preRunBlock = detect.substringAfter("detectPreRunConfirmationOnScreen(").substringBefore("return LaunchScreenState.PRE_RUN_CONFIRMATION")
        assertTrue(preRunBlock.contains("ButtonStartCareer.check("))
        assertTrue(preRunBlock.contains("ButtonStartCareerOffset.check("))
        assertTrue(preRunBlock.contains("ButtonStartCareerRight.check("))
        assertTrue(preRunBlock.contains("finalConfirmationScreenPresent("))
    }
}
