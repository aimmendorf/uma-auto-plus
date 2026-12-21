package com.steve1316.uma_android_automation.bot

import com.steve1316.uma_android_automation.DebugTestGate
import com.steve1316.uma_android_automation.launchPickedScenarioName
import com.steve1316.uma_android_automation.utils.FixturePng
import com.steve1316.uma_android_automation.utils.SparkPixelSampler
import com.steve1316.uma_android_automation.utils.quickModeDialogPresent
import com.steve1316.uma_android_automation.utils.quickModeSelectedIndex
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import java.io.File

@DisplayName("Grandmasters scenario model and integration")
class GrandmastersScenarioTest {
    private fun source(relative: String): String {
        var dir: File? = File(System.getProperty("user.dir") ?: ".").absoluteFile
        repeat(8) {
            val f = File(dir, relative)
            if (f.isFile) return f.readText().replace("\r\n", "\n")
            dir = dir?.parentFile
        }
        throw AssertionError("$relative not found from the test working directory")
    }

    private fun samplerFor(fixture: String): SparkPixelSampler {
        val stream =
            requireNotNull(javaClass.getResourceAsStream("/fixtures/grandmasters/$fixture")) {
                "missing fixture: fixtures/grandmasters/$fixture"
            }
        val image = stream.use { FixturePng.read(it) }
        return SparkPixelSampler { x, y -> image.getRGB(x, y) }
    }

    @Nested
    @DisplayName("scenario key and aliases")
    inner class Key {
        @Test
        fun `every accepted spelling normalizes to the canonical Grandmasters key`() {
            val spellings =
                listOf(
                    "Grandmasters",
                    "Grand Masters",
                    "Grandmasters Legacies Immortal",
                    "Grandmasters: Legacies Immortal",
                    "Grandmasters - Legacies Immortal",
                    "Grand Masters Legacies Immortal",
                    "Grand Masters: Legacies Immortal",
                    "Grand Masters - Legacies Immortal",
                    "Legacies Immortal",
                    "  grand masters  ",
                    "GRANDMASTERS: LEGACIES IMMORTAL",
                )
            for (s in spellings) {
                assertEquals(GrandmastersScenario.KEY, GrandmastersScenario.normalizeScenarioKey(s), s)
                assertEquals(GrandmastersScenario.KEY, GrandConcertScenario.normalizeScenarioKey(s), s)
                assertTrue(GrandmastersScenario.matches(s), s)
                assertFalse(GrandConcertScenario.matches(s), s)
            }
        }

        @Test
        fun `other scenarios pass through untouched and do not match Grandmasters`() {
            for (s in listOf("URA Finale", "Unity Cup", "Trackblazer", "Grand Concert", "Daily Races", "Team Trials")) {
                assertEquals(s, GrandmastersScenario.normalizeScenarioKey(s), s)
                assertFalse(GrandmastersScenario.matches(s), s)
            }
            assertFalse(GrandmastersScenario.matches("Grand Live"))
            assertFalse(GrandmastersScenario.matches(""))
            assertFalse(GrandmastersScenario.matches(null))
        }

        @Test
        fun `launch pick normalization accepts Grandmasters aliases`() {
            assertTrue(pickedScenarioMatchesRun("Grand Masters", GrandmastersScenario.KEY))
            assertEquals(
                GrandmastersScenario.KEY,
                launchPickedScenarioName(careerLaunchInitiated = true, scenarioSelectAdvanced = true, pickedScenario = "Grand Masters"),
            )
        }
    }

    @Nested
    @DisplayName("playable dispatch, carousel, and resume safety")
    inner class LaunchAndResume {
        @Test
        fun `Game dispatches Grandmasters to its Campaign subclass while unknown scenarios still fail closed`() {
            val game = source("android/app/src/main/java/com/steve1316/uma_android_automation/bot/Game.kt")
            val task = game.substring(game.indexOf("val task: Task ="), game.indexOf("val isMiscTask"))
            assertTrue(task.contains("GrandmastersScenario.KEY -> Grandmasters(this)"), task)
            assertTrue(task.contains("else -> stopForUnknownScenario(scenario)"), task)
        }

        @Test
        fun `Scenario Select carousel includes Grandmasters as the fifth card and keeps unknown targets unsupported`() {
            val nav = source("android/app/src/main/java/com/steve1316/uma_android_automation/CareerLaunchNavigator.kt")
            val handler = nav.substring(nav.indexOf("private fun handleScenarioSelect(): TransitionResult {"), nav.indexOf("private fun awaitScenarioSelectLeft()"))
            assertTrue(handler.contains("GrandmastersScenario.KEY to LabelScenarioSelectGrandmasters"), handler)
            assertTrue(handler.contains("GrandmastersScenario.matches(target) -> LabelScenarioSelectGrandmasters"), handler)
            assertTrue(handler.contains("Scenario Select reached with unsupported target scenario"), handler)
        }

        @Test
        fun `Continue Career handler resumes and never taps Delete Data`() {
            val nav = source("android/app/src/main/java/com/steve1316/uma_android_automation/CareerLaunchNavigator.kt")
            val handler = nav.substring(nav.indexOf("private fun handleContinueCareerDialog(): TransitionResult {"), nav.indexOf("private fun homeShowsCareerInProgress()"))
            assertTrue(handler.contains("ButtonResume.click(iu)"), handler)
            assertFalse(handler.contains("Delete", ignoreCase = true), handler)
            assertNotNull(javaClass.classLoader?.getResourceAsStream("fixtures/grandmasters/continue_career_gm.png"))
        }

        @Test
        fun `Grandmasters Tree button suppresses Grand Concert false positive on the shared 4-button Races layout`() {
            assertEquals(
                setOf(GrandmastersScenario.KEY),
                resolveDetectedCareerScenarios(
                    buttonMatches = setOf(GrandmastersScenario.KEY, GrandConcertScenario.KEY),
                    grandConcertMarkersMatched = false,
                    grandmastersHeaderMatched = false,
                ),
            )
            assertEquals(
                setOf(GrandConcertScenario.KEY),
                resolveDetectedCareerScenarios(
                    buttonMatches = setOf(GrandConcertScenario.KEY),
                    grandConcertMarkersMatched = false,
                    grandmastersHeaderMatched = false,
                ),
            )
        }

        @Test
        fun `DebugTestGate allows Grandmasters as a campaign scenario`() {
            val gate = source("android/app/src/main/java/com/steve1316/uma_android_automation/DebugTestGate.kt")
            assertTrue(gate.contains("GrandmastersScenario.KEY"), gate)
            assertNotNull(DebugTestGate.ALL_KEYS)
        }

        @Test
        fun `Quick Mode Settings fixture at Grandmasters career start is recognised cleanly`() {
            val sampler = samplerFor("quick_mode_settings_gm.png")
            assertTrue(quickModeDialogPresent(sampler), "Quick Mode dialog on GM career start must be detected")
            assertEquals(0, quickModeSelectedIndex(sampler), "first radio option is selected by default on the fixture")
        }

        @Test
        fun `Grandmasters Scenario Select and Tree template assets exist`() {
            var dir: File? = File(System.getProperty("user.dir") ?: ".").absoluteFile
            var assetsRoot: File? = null
            repeat(8) {
                val candidate = File(dir, "android/app/src/main/assets/images")
                if (candidate.isDirectory) assetsRoot = candidate
                dir = dir?.parentFile
            }
            val root = requireNotNull(assetsRoot) { "assets/images directory not found" }
            assertTrue(File(root, "components/label/scenario_select_grandmasters.png").isFile)
            assertTrue(File(root, "components/button/tree_grandmasters.png").isFile)
        }
    }
}
