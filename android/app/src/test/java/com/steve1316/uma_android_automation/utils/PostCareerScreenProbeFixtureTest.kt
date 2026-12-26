package com.steve1316.uma_android_automation.utils

import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test

/**
 * Pins [PostCareerScreenProbes] against the live 2026-08-19 capture of the event-period "REWARDS"
 * points summary (src/test/resources/fixtures/postcareer, see PROVENANCE.md) plus a spread of the
 * spark-flow fixtures as negatives. No emulator, no OpenCV, no OCR: the PNG is decoded by
 * [FixturePng] and read through the same [SparkPixelSampler] the runtime wraps a Bitmap in, so the
 * probe that passes here is the probe that runs live.
 */
@DisplayName("Post-career event-rewards summary pixel probe")
class PostCareerScreenProbeFixtureTest {
    private fun image(dir: String, name: String): FixturePng {
        val stream = requireNotNull(javaClass.getResourceAsStream("/fixtures/$dir/$name.png")) { "missing fixture $dir/$name.png" }
        return stream.use { FixturePng.read(it) }
    }

    private fun matches(dir: String, name: String): Boolean {
        val img = image(dir, name)
        return PostCareerScreenProbes.isEventPointsRewardsSummary(
            SparkPixelSampler { x, y -> img.getRGB(x, y) },
            img.width,
            img.height,
        )
    }

    private fun matchesCutIn(dir: String, name: String): Boolean {
        val img = image(dir, name)
        return PostCareerScreenProbes.isSkillEvolutionCutIn(
            SparkPixelSampler { x, y -> img.getRGB(x, y) },
            img.width,
            img.height,
        )
    }

    @Test
    @DisplayName("recognizes the live event-points REWARDS summary")
    fun recognizesEventRewardsSummary() {
        assertTrue(matches("postcareer", "event_points_rewards_summary")) {
            "The event-period REWARDS summary must be recognized so the navigator can tap it through instead of failing UNKNOWN."
        }
    }

    @Test
    @DisplayName("recognizes the live Skill Evolution cut-ins (TAP visible or not, skill name still sliding in, second of two)")
    fun recognizesSkillEvolutionCutIn() {
        for (name in listOf("skill_evolution_cutin_now", "skill_evolution_cutin_tap", "skill_evolution_cutin_sliding", "skill_evolution_cutin_second")) {
            assertTrue(matchesCutIn("postcareer", name)) {
                "$name must be recognized as the Skill Evolution cut-in so the navigator taps through it."
            }
            assertFalse(matches("postcareer", name)) {
                "$name must not be misread as the event-rewards summary."
            }
        }
    }

    @Test
    @DisplayName("does not fire on the career-end spark screens")
    fun ignoresSparkScreens() {
        // Every other screen in the between-run flow that has a real capture must read false: a
        // false positive here would blind-tap the body of some other screen.
        for (name in listOf("sparks_screen", "confirmation_original", "keep_confirmation_plain", "umamusume_details", "rating_record", "spark_selection_intro")) {
            assertFalse(matches("sparks", name)) { "$name must not be misread as the event-rewards summary." }
            assertFalse(matchesCutIn("sparks", name)) { "$name must not be misread as the Skill Evolution cut-in." }
        }
        for (name in listOf("skill_evolution_follow_up", "career_rank", "rewards_support_cards")) {
            assertFalse(matches("postcareer", name)) { "$name must not be misread as the event-rewards summary." }
            assertFalse(matchesCutIn("postcareer", name)) { "$name must not be misread as the Skill Evolution cut-in." }
        }
        assertFalse(matchesCutIn("postcareer", "event_points_rewards_summary")) {
            "event_points_rewards_summary must not be misread as the Skill Evolution cut-in."
        }
        assertFalse(matches("postcareer", "quit_game_dialog")) {
            "quit_game_dialog must not be misread as the event-rewards summary."
        }
        assertFalse(matchesCutIn("postcareer", "quit_game_dialog")) {
            "quit_game_dialog must not be misread as the Skill Evolution cut-in."
        }
    }

    @Test
    @DisplayName("rejects a blank or single-color surface")
    fun ignoresBlankSurface() {
        val white = SparkPixelSampler { _, _ -> 0xFFFFFFFF.toInt() }
        assertFalse(PostCareerScreenProbes.isEventPointsRewardsSummary(white, 1080, 1920))
        assertFalse(PostCareerScreenProbes.isSkillEvolutionCutIn(white, 1080, 1920))
        val black = SparkPixelSampler { _, _ -> 0xFF000000.toInt() }
        assertFalse(PostCareerScreenProbes.isEventPointsRewardsSummary(black, 1080, 1920))
        assertFalse(PostCareerScreenProbes.isSkillEvolutionCutIn(black, 1080, 1920))
        val solidPink = SparkPixelSampler { _, _ -> (0xFF shl 24) or (250 shl 16) or (155 shl 8) or 195 }
        assertFalse(PostCareerScreenProbes.isSkillEvolutionCutIn(solidPink, 1080, 1920))
        val solidYellow = SparkPixelSampler { _, _ -> (0xFF shl 24) or (255 shl 16) or (235 shl 8) or 40 }
        assertFalse(PostCareerScreenProbes.isSkillEvolutionCutIn(solidYellow, 1080, 1920))
    }

    @Test
    @DisplayName("rejects an unsupported resolution")
    fun ignoresUnsupportedResolution() {
        val green = SparkPixelSampler { _, _ -> (0xFF shl 24) or (117 shl 16) or (201 shl 8) or 12 }
        // Even a wall of the exact header green must not match below the supported surface size.
        assertFalse(PostCareerScreenProbes.isEventPointsRewardsSummary(green, 720, 1280))
        val cutIn = image("postcareer", "skill_evolution_cutin_now")
        val sampler = SparkPixelSampler { x, y -> cutIn.getRGB(x.coerceIn(0, cutIn.width - 1), y.coerceIn(0, cutIn.height - 1)) }
        assertFalse(PostCareerScreenProbes.isSkillEvolutionCutIn(sampler, 720, 1280))
    }
}
