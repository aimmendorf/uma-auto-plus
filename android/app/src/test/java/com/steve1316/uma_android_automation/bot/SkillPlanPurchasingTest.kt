package com.steve1316.uma_android_automation.bot

import com.steve1316.uma_android_automation.bot.SkillPlan.Companion.KnapsackChoice
import com.steve1316.uma_android_automation.bot.SkillPlan.Companion.SkillCandidate
import com.steve1316.uma_android_automation.bot.SkillPlan.Companion.buildKnapsackGroups
import com.steve1316.uma_android_automation.bot.SkillPlan.Companion.calculateCommonPurchases
import com.steve1316.uma_android_automation.bot.SkillPlan.Companion.calculateOptimizeKnapsackPurchases
import com.steve1316.uma_android_automation.bot.SkillPlan.Companion.calculateOptimizeRankPurchases
import com.steve1316.uma_android_automation.bot.SkillPlan.Companion.calculateSkillPurchases
import com.steve1316.uma_android_automation.bot.SkillPlan.Companion.RecoveryCandidate
import com.steve1316.uma_android_automation.bot.SkillPlan.Companion.isDoubleCircleUpgrade
import com.steve1316.uma_android_automation.bot.SkillPlan.Companion.isUsableRecovery
import com.steve1316.uma_android_automation.bot.SkillPlan.Companion.isRecoveryInjectionCandidate
import com.steve1316.uma_android_automation.bot.SkillPlan.Companion.matchesPreference
import com.steve1316.uma_android_automation.bot.SkillPlan.Companion.ownedUsableRecovery
import com.steve1316.uma_android_automation.bot.SkillPlan.Companion.pickRecoveryCandidate
import com.steve1316.uma_android_automation.bot.SkillPlan.Companion.plannedRecoveryNames
import com.steve1316.uma_android_automation.bot.SkillPlan.Companion.resolvePreferredTrackSurface
import com.steve1316.uma_android_automation.bot.SkillPlan.Companion.selectLongGoalRecovery
import com.steve1316.uma_android_automation.bot.SkillPlan.SkillPlanSettings
import com.steve1316.uma_android_automation.bot.SkillPlan.SpendingStrategy
import com.steve1316.uma_android_automation.types.Aptitude
import com.steve1316.uma_android_automation.types.RunningStyle
import com.steve1316.uma_android_automation.types.SkillData
import com.steve1316.uma_android_automation.types.SkillScanRowTracker
import com.steve1316.uma_android_automation.types.SkillScanUnnamedHistory
import com.steve1316.uma_android_automation.types.TrackDistance
import com.steve1316.uma_android_automation.types.TrackSurface
import com.steve1316.uma_android_automation.types.Trainee
import com.steve1316.uma_android_automation.types.UnnamedRowSignature
import com.steve1316.uma_android_automation.types.awaitSkillListReady
import com.steve1316.uma_android_automation.types.cancelAndExitSkillList
import com.steve1316.uma_android_automation.types.formatWaiverCandidateLog
import com.steve1316.uma_android_automation.types.isObtainedOnlySkillRow
import com.steve1316.uma_android_automation.types.isSkillScanComplete
import com.steve1316.uma_android_automation.utils.ScanTermination
import java.io.File
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import kotlin.random.Random

/**
 * Unit tests for the skill plan purchasing algorithms.
 *
 * Tests the pure companion functions on [SkillPlan] that determine which skills to buy:
 * - [SkillPlan.calculateOptimizeRankPurchases]: greedy rank-maximizing strategy.
 * - [SkillPlan.calculateCommonPurchases]: phased buying (negative, inherited unique, user-planned).
 * - [SkillPlan.calculateSkillPurchases]: full orchestrator combining common + strategy-specific logic.
 *
 * Includes randomized stress tests that generate dummy skill lists (10-100 skills) with
 * random prices, eval points, and flags, verifying budget and uniqueness invariants
 * across all three spending strategies (DEFAULT, OPTIMIZE_RANK, OPTIMIZE_SKILLS).
 */
@DisplayName("Skill Plan Purchasing Tests")
class SkillPlanPurchasingTest {
    // =========================================================================
    // SkillCandidate
    // =========================================================================

    @Nested
    @DisplayName("SkillCandidate")
    inner class SkillCandidateTests {
        @Test
        fun `evaluationPointRatio calculated correctly`() {
            val skill = SkillCandidate(name = "Test", price = 100, evaluationPoints = 50)
            assertEquals(0.5, skill.evaluationPointRatio, 0.001)
        }

        @Test
        fun `evaluationPointRatio is zero when price is zero`() {
            val skill = SkillCandidate(name = "Test", price = 0, evaluationPoints = 50)
            assertEquals(0.0, skill.evaluationPointRatio)
        }

        @Test
        fun `high eval points with low price gives high ratio`() {
            val skill = SkillCandidate(name = "Bargain", price = 50, evaluationPoints = 200)
            assertEquals(4.0, skill.evaluationPointRatio, 0.001)
        }
    }

    // =========================================================================
    // Knapsack chain costing
    // =========================================================================

    @Nested
    @DisplayName("Knapsack chain costing")
    inner class KnapsackChainCostingTests {
        // A chain member's screen price includes its unpurchased prerequisites, so the gold's
        // 360 already contains the base's 200 (160 top-up).
        private val base = SkillCandidate(name = "Corner Recovery", price = 200, evaluationPoints = 180)
        private val gold = SkillCandidate(name = "Swinging Maestro", price = 360, evaluationPoints = 450)
        private val chains =
            mapOf(
                "Corner Recovery" to listOf("Corner Recovery", "Swinging Maestro"),
                "Swinging Maestro" to listOf("Corner Recovery", "Swinging Maestro"),
            )

        @Test
        fun `chain combo cost equals the on-screen combined price`() {
            assertEquals(360, KnapsackChoice(listOf(base, gold)).cost)
        }

        @Test
        fun `singleton choice cost is its own price`() {
            assertEquals(200, KnapsackChoice(listOf(base)).cost)
        }

        @Test
        fun `DP affords a chain combo at its on-screen price and emits incremental prices`() {
            val groups = buildKnapsackGroups(listOf(base, gold), chains)
            val plan = calculateOptimizeKnapsackPurchases(groups, budget = 360)
            assertEquals(listOf("Corner Recovery" to 200, "Swinging Maestro" to 160), plan)
        }

        @Test
        fun `combo is skipped when budget only covers the base`() {
            val groups = buildKnapsackGroups(listOf(base, gold), chains)
            val plan = calculateOptimizeKnapsackPurchases(groups, budget = 250)
            assertEquals(listOf("Corner Recovery" to 200), plan)
        }
    }

    // =========================================================================
    // calculateOptimizeRankPurchases()
    // =========================================================================

    @Nested
    @DisplayName("calculateOptimizeRankPurchases()")
    inner class OptimizeRankTests {
        @Test
        fun `empty candidates returns empty`() {
            val result = calculateOptimizeRankPurchases(emptyList(), 1000)
            assertTrue(result.isEmpty())
        }

        @Test
        fun `buys skill with best ratio first`() {
            val candidates =
                listOf(
                    SkillCandidate("Low Ratio", price = 100, evaluationPoints = 50), // 0.5
                    SkillCandidate("High Ratio", price = 50, evaluationPoints = 100), // 2.0
                    SkillCandidate("Mid Ratio", price = 80, evaluationPoints = 80), // 1.0
                )
            val result = calculateOptimizeRankPurchases(candidates, 1000)
            assertEquals(3, result.size)
            assertEquals("High Ratio", result[0].first) // Best ratio first
            assertEquals("Mid Ratio", result[1].first)
            assertEquals("Low Ratio", result[2].first)
        }

        @Test
        fun `respects budget constraint`() {
            val candidates =
                listOf(
                    SkillCandidate("Expensive", price = 200, evaluationPoints = 400), // 2.0
                    SkillCandidate("Cheap", price = 50, evaluationPoints = 80), // 1.6
                )
            val result = calculateOptimizeRankPurchases(candidates, 100)
            assertEquals(1, result.size)
            assertEquals("Cheap", result[0].first)
        }

        @Test
        fun `skips already planned skills`() {
            val candidates =
                listOf(
                    SkillCandidate("Skill A", price = 50, evaluationPoints = 100),
                    SkillCandidate("Skill B", price = 50, evaluationPoints = 80),
                )
            val result = calculateOptimizeRankPurchases(candidates, 1000, alreadyPlanned = listOf("Skill A"))
            assertEquals(1, result.size)
            assertEquals("Skill B", result[0].first)
        }

        @Test
        fun `skips zero-price skills`() {
            val candidates =
                listOf(
                    SkillCandidate("Free", price = 0, evaluationPoints = 100),
                    SkillCandidate("Paid", price = 50, evaluationPoints = 50),
                )
            val result = calculateOptimizeRankPurchases(candidates, 1000)
            assertEquals(1, result.size)
            assertEquals("Paid", result[0].first)
        }

        @Test
        fun `total spent does not exceed budget`() {
            val candidates =
                (1..20).map {
                    SkillCandidate("Skill_$it", price = 30 + it * 5, evaluationPoints = 40 + it * 10)
                }
            val budget = 200
            val result = calculateOptimizeRankPurchases(candidates, budget)
            val totalSpent = result.sumOf { it.second }
            assertTrue(totalSpent <= budget, "Spent $totalSpent > budget $budget")
        }

        @Test
        fun `maximizes eval points within budget`() {
            // Given equal prices, should prefer higher eval points
            val candidates =
                listOf(
                    SkillCandidate("Low EP", price = 100, evaluationPoints = 50),
                    SkillCandidate("High EP", price = 100, evaluationPoints = 150),
                )
            val result = calculateOptimizeRankPurchases(candidates, 100)
            assertEquals(1, result.size)
            assertEquals("High EP", result[0].first) // Better ratio
        }
    }

    // =========================================================================
    // calculateCommonPurchases()
    // =========================================================================

    @Nested
    @DisplayName("calculateCommonPurchases()")
    inner class CommonPurchasesTests {
        private val defaultSettings =
            SkillPlanSettings(
                bIsEnabled = true,
                strategy = SpendingStrategy.DEFAULT,
                bEnableBuyInheritedUniqueSkills = true,
                bEnableBuyNegativeSkills = true,
                skillNames = listOf("User Skill A", "User Skill B"),
            )

        @Test
        fun `buys negative skills first`() {
            val candidates =
                listOf(
                    SkillCandidate("Negative A", price = 50, evaluationPoints = 30, isNegative = true),
                    SkillCandidate("Regular", price = 50, evaluationPoints = 100),
                )
            val result = calculateCommonPurchases(candidates, 100, defaultSettings)
            assertEquals(1, result.size)
            assertEquals("Negative A", result[0].first)
        }

        @Test
        fun `skips negative skills when disabled`() {
            val settings = defaultSettings.copy(bEnableBuyNegativeSkills = false)
            val candidates =
                listOf(
                    SkillCandidate("Negative A", price = 50, evaluationPoints = 30, isNegative = true),
                )
            val result = calculateCommonPurchases(candidates, 1000, settings)
            assertTrue(result.isEmpty())
        }

        @Test
        fun `buys inherited unique skills after negative`() {
            val candidates =
                listOf(
                    SkillCandidate("Negative", price = 30, evaluationPoints = 20, isNegative = true),
                    SkillCandidate("Inherited", price = 80, evaluationPoints = 120, isInheritedUnique = true),
                )
            val result = calculateCommonPurchases(candidates, 200, defaultSettings)
            assertEquals(2, result.size)
            assertEquals("Negative", result[0].first)
            assertEquals("Inherited", result[1].first)
        }

        @Test
        fun `skips inherited unique when disabled`() {
            val settings = defaultSettings.copy(bEnableBuyInheritedUniqueSkills = false)
            val candidates =
                listOf(
                    SkillCandidate("Inherited", price = 80, evaluationPoints = 120, isInheritedUnique = true),
                )
            val result = calculateCommonPurchases(candidates, 1000, settings)
            assertTrue(result.isEmpty())
        }

        @Test
        fun `buys user-planned skills after inherited unique`() {
            val candidates =
                listOf(
                    SkillCandidate("Negative", price = 30, evaluationPoints = 20, isNegative = true),
                    SkillCandidate("User Skill A", price = 100, evaluationPoints = 80, isUserPlanned = true),
                    SkillCandidate("User Skill B", price = 120, evaluationPoints = 90, isUserPlanned = true),
                )
            val result = calculateCommonPurchases(candidates, 500, defaultSettings)
            assertEquals(3, result.size)
            assertEquals("Negative", result[0].first)
            assertEquals("User Skill A", result[1].first)
            assertEquals("User Skill B", result[2].first)
        }

        @Test
        fun `respects budget across all phases`() {
            val candidates =
                listOf(
                    SkillCandidate("Negative", price = 80, evaluationPoints = 20, isNegative = true),
                    SkillCandidate("Inherited", price = 80, evaluationPoints = 120, isInheritedUnique = true),
                    SkillCandidate("User Skill A", price = 80, evaluationPoints = 80, isUserPlanned = true),
                )
            val result = calculateCommonPurchases(candidates, 150, defaultSettings)
            // Can afford Negative(80) + Inherited(80) = 160 > 150
            // So only Negative(80) then can't afford Inherited(80) at 70 remaining
            assertEquals(1, result.size)
            assertEquals("Negative", result[0].first)
        }

        @Test
        fun `does not buy duplicates`() {
            val candidates =
                listOf(
                    SkillCandidate("Dual Role", price = 50, evaluationPoints = 30, isNegative = true, isInheritedUnique = true),
                )
            val result = calculateCommonPurchases(candidates, 1000, defaultSettings)
            // Should only appear once even though it matches both negative and inherited
            assertEquals(1, result.size)
        }
    }

    // =========================================================================
    // calculateSkillPurchases() - full orchestration
    // =========================================================================

    @Nested
    @DisplayName("calculateSkillPurchases()")
    inner class FullPurchaseTests {
        @Test
        fun `disabled plan returns empty`() {
            val settings =
                SkillPlanSettings(
                    bIsEnabled = false,
                    strategy = SpendingStrategy.DEFAULT,
                    bEnableBuyInheritedUniqueSkills = true,
                    bEnableBuyNegativeSkills = true,
                    skillNames = emptyList(),
                )
            val result =
                calculateSkillPurchases(
                    listOf(SkillCandidate("Skill", price = 50, evaluationPoints = 100)),
                    1000,
                    settings,
                )
            assertTrue(result.isEmpty())
        }

        @Test
        fun `DEFAULT strategy buys common then rank-optimized`() {
            val settings =
                SkillPlanSettings(
                    bIsEnabled = true,
                    strategy = SpendingStrategy.DEFAULT,
                    bEnableBuyInheritedUniqueSkills = false,
                    bEnableBuyNegativeSkills = true,
                    skillNames = emptyList(),
                )
            val candidates =
                listOf(
                    SkillCandidate("Negative", price = 30, evaluationPoints = 20, isNegative = true),
                    SkillCandidate("Best Ratio", price = 50, evaluationPoints = 200),
                    SkillCandidate("Worst Ratio", price = 100, evaluationPoints = 50),
                )
            val result = calculateSkillPurchases(candidates, 200, settings)
            // Negative first (common), then Best Ratio (rank strategy), then Worst Ratio
            assertTrue(result.isNotEmpty())
            assertEquals("Negative", result[0].first)
            assertEquals("Best Ratio", result[1].first)
        }

        @Test
        fun `OPTIMIZE_RANK buys by highest ratio`() {
            val settings =
                SkillPlanSettings(
                    bIsEnabled = true,
                    strategy = SpendingStrategy.OPTIMIZE_RANK,
                    bEnableBuyInheritedUniqueSkills = false,
                    bEnableBuyNegativeSkills = false,
                    skillNames = emptyList(),
                )
            val candidates =
                listOf(
                    SkillCandidate("A", price = 100, evaluationPoints = 100), // 1.0
                    SkillCandidate("B", price = 50, evaluationPoints = 150), // 3.0
                    SkillCandidate("C", price = 80, evaluationPoints = 160), // 2.0
                )
            val result = calculateSkillPurchases(candidates, 300, settings)
            assertEquals("B", result[0].first) // 3.0 ratio
            assertEquals("C", result[1].first) // 2.0 ratio
            assertEquals("A", result[2].first) // 1.0 ratio
        }

        @Test
        fun `OPTIMIZE_SKILLS prefers tiered skills then falls back to rank`() {
            val settings =
                SkillPlanSettings(
                    bIsEnabled = true,
                    strategy = SpendingStrategy.OPTIMIZE_SKILLS,
                    bEnableBuyInheritedUniqueSkills = false,
                    bEnableBuyNegativeSkills = false,
                    skillNames = emptyList(),
                )
            val candidates =
                listOf(
                    SkillCandidate("Tier SS", price = 150, evaluationPoints = 100, communityTier = 0), // SS
                    SkillCandidate("Tier B", price = 50, evaluationPoints = 80, communityTier = 3), // B
                    SkillCandidate("No Tier High Ratio", price = 30, evaluationPoints = 120), // No tier
                )
            val result = calculateSkillPurchases(candidates, 500, settings)
            // Tiered skills first (sorted by tier then ratio): SS then B
            // Then untiered via rank fallback
            assertTrue(result.any { it.first == "Tier SS" })
            assertTrue(result.any { it.first == "Tier B" })
            assertTrue(result.any { it.first == "No Tier High Ratio" })
        }

        @Test
        fun `OPTIMIZE_SKILLS buys a worse-ratio tiered skill over a better-ratio untiered one when budget forces a choice`() {
            // A budget-constrained case where OPTIMIZE_RANK and OPTIMIZE_SKILLS must disagree if the
            // community tier signal is actually wired in: only one of these two skills fits the budget, one
            // has by far the better eval-point ratio but no tier, the other is tiered but worse ratio. If
            // OPTIMIZE_SKILLS silently degenerated into OPTIMIZE_RANK (the historical bug this guards
            // against, caused by every community_tier being null), it would buy the untiered skill instead.
            val candidates =
                listOf(
                    SkillCandidate("Tiered B", price = 90, evaluationPoints = 90, communityTier = 3), // ratio 1.0, B tier
                    SkillCandidate("Untiered Best Ratio", price = 90, evaluationPoints = 900), // ratio 10.0, no tier
                )

            val rankSettings =
                SkillPlanSettings(
                    bIsEnabled = true,
                    strategy = SpendingStrategy.OPTIMIZE_RANK,
                    bEnableBuyInheritedUniqueSkills = false,
                    bEnableBuyNegativeSkills = false,
                    skillNames = emptyList(),
                )
            val rankResult = calculateSkillPurchases(candidates, 100, rankSettings)
            assertEquals(listOf("Untiered Best Ratio"), rankResult.map { it.first })

            val skillsSettings = rankSettings.copy(strategy = SpendingStrategy.OPTIMIZE_SKILLS)
            val skillsResult = calculateSkillPurchases(candidates, 100, skillsSettings)
            assertEquals(listOf("Tiered B"), skillsResult.map { it.first })
        }

        // -----------------------------------------------------------------------
        // Random / stress tests with generated skill lists
        // -----------------------------------------------------------------------

        @Test
        fun `random skill list with OPTIMIZE_RANK respects budget invariant`() {
            val rng = Random(42)

            repeat(20) { iteration ->
                val budget = rng.nextInt(100, 2000)
                val numSkills = rng.nextInt(10, 50)

                val candidates =
                    (1..numSkills).map { i ->
                        SkillCandidate(
                            name = "Skill_$i",
                            price = rng.nextInt(20, 300),
                            evaluationPoints = rng.nextInt(10, 200),
                            isNegative = rng.nextDouble() < 0.1,
                            isInheritedUnique = rng.nextDouble() < 0.05,
                            isUserPlanned = rng.nextDouble() < 0.15,
                            communityTier = if (rng.nextBoolean()) rng.nextInt(0, 4) else null,
                        )
                    }

                val settings =
                    SkillPlanSettings(
                        bIsEnabled = true,
                        strategy = SpendingStrategy.OPTIMIZE_RANK,
                        bEnableBuyInheritedUniqueSkills = rng.nextBoolean(),
                        bEnableBuyNegativeSkills = rng.nextBoolean(),
                        skillNames = candidates.filter { it.isUserPlanned }.map { it.name },
                    )

                val result = calculateSkillPurchases(candidates, budget, settings)
                val totalSpent = result.sumOf { it.second }

                assertTrue(totalSpent <= budget, "Iteration $iteration: spent $totalSpent > budget $budget")

                // No duplicates
                val names = result.map { it.first }
                assertEquals(names.size, names.distinct().size, "Iteration $iteration: duplicates found")
            }
        }

        @Test
        fun `random skill list with OPTIMIZE_SKILLS respects budget invariant`() {
            val rng = Random(99)

            repeat(20) { iteration ->
                val budget = rng.nextInt(200, 1500)
                val numSkills = rng.nextInt(15, 40)

                val candidates =
                    (1..numSkills).map { i ->
                        SkillCandidate(
                            name = "Skill_$i",
                            price = rng.nextInt(30, 250),
                            evaluationPoints = rng.nextInt(20, 180),
                            isNegative = rng.nextDouble() < 0.08,
                            isInheritedUnique = rng.nextDouble() < 0.05,
                            isUserPlanned = rng.nextDouble() < 0.1,
                            communityTier = if (rng.nextDouble() < 0.6) rng.nextInt(0, 4) else null,
                        )
                    }

                val settings =
                    SkillPlanSettings(
                        bIsEnabled = true,
                        strategy = SpendingStrategy.OPTIMIZE_SKILLS,
                        bEnableBuyInheritedUniqueSkills = true,
                        bEnableBuyNegativeSkills = true,
                        skillNames = candidates.filter { it.isUserPlanned }.map { it.name },
                    )

                val result = calculateSkillPurchases(candidates, budget, settings)
                val totalSpent = result.sumOf { it.second }

                assertTrue(totalSpent <= budget, "Iteration $iteration: spent $totalSpent > budget $budget")

                val names = result.map { it.first }
                assertEquals(names.size, names.distinct().size, "Iteration $iteration: duplicates found")
            }
        }

        @Test
        fun `stress test with 100 skills and tight budget`() {
            val rng = Random(777)
            val candidates =
                (1..100).map { i ->
                    SkillCandidate(
                        name = "Skill_$i",
                        price = rng.nextInt(10, 500),
                        evaluationPoints = rng.nextInt(5, 300),
                        isNegative = i <= 5,
                        isInheritedUnique = i in 6..8,
                        isUserPlanned = i in 9..15,
                        communityTier = if (i <= 60) i % 4 else null,
                    )
                }

            val settings =
                SkillPlanSettings(
                    bIsEnabled = true,
                    strategy = SpendingStrategy.OPTIMIZE_SKILLS,
                    bEnableBuyInheritedUniqueSkills = true,
                    bEnableBuyNegativeSkills = true,
                    skillNames = candidates.filter { it.isUserPlanned }.map { it.name },
                )

            val result = calculateSkillPurchases(candidates, 500, settings)
            val totalSpent = result.sumOf { it.second }

            assertTrue(totalSpent <= 500)
            assertTrue(result.isNotEmpty(), "Should buy at least some skills with 500 SP")

            // Negative skills should come first if bought
            val negativeIndices =
                result.mapIndexedNotNull { idx, (name, _) ->
                    if (candidates.find { it.name == name }?.isNegative == true) idx else null
                }
            val nonNegativeIndices =
                result.mapIndexedNotNull { idx, (name, _) ->
                    if (candidates.find { it.name == name }?.isNegative != true) idx else null
                }
            if (negativeIndices.isNotEmpty() && nonNegativeIndices.isNotEmpty()) {
                assertTrue(
                    negativeIndices.max() < nonNegativeIndices.min(),
                    "Negative skills should be purchased before other skills",
                )
            }
        }
    }

    // //////////////////////////////////////////////////////////////////////////////////////////////////
    // //////////////////////////////////////////////////////////////////////////////////////////////////
    // matchesPreference()

    @Nested
    @DisplayName("matchesPreference()")
    inner class MatchesPreferenceTests {
        @Test
        fun `no preference set means everything matches`() {
            assertTrue(matchesPreference(TrackDistance.SPRINT, RunningStyle.LATE_SURGER, emptyList(), TrackSurface.DIRT, null, null, null))
        }

        @Test
        fun `matching distance is kept and off-distance is excluded`() {
            assertTrue(matchesPreference(TrackDistance.MEDIUM, null, emptyList(), null, TrackDistance.MEDIUM, null, null))
            assertFalse(matchesPreference(TrackDistance.SPRINT, null, emptyList(), null, TrackDistance.MEDIUM, null, null))
        }

        @Test
        fun `generic skill with null axis is always kept`() {
            assertTrue(matchesPreference(null, null, emptyList(), null, TrackDistance.MEDIUM, RunningStyle.FRONT_RUNNER, TrackSurface.TURF))
        }

        @Test
        fun `explicit running style match is kept`() {
            assertTrue(matchesPreference(null, RunningStyle.FRONT_RUNNER, emptyList(), null, null, RunningStyle.FRONT_RUNNER, null))
        }

        @Test
        fun `inferred running style match is kept`() {
            assertTrue(matchesPreference(null, null, listOf(RunningStyle.FRONT_RUNNER), null, null, RunningStyle.FRONT_RUNNER, null))
        }

        @Test
        fun `committed running style with no matching inferred is excluded`() {
            assertFalse(matchesPreference(null, RunningStyle.LATE_SURGER, listOf(RunningStyle.LATE_SURGER), null, null, RunningStyle.FRONT_RUNNER, null))
        }

        @Test
        fun `matching surface kept and off-surface excluded`() {
            assertTrue(matchesPreference(null, null, emptyList(), TrackSurface.TURF, null, null, TrackSurface.TURF))
            assertFalse(matchesPreference(null, null, emptyList(), TrackSurface.DIRT, null, null, TrackSurface.TURF))
        }

        @Test
        fun `one off-axis fails the whole match`() {
            // distance matches MEDIUM but surface DIRT != preferred TURF -> excluded
            assertFalse(matchesPreference(TrackDistance.MEDIUM, null, emptyList(), TrackSurface.DIRT, TrackDistance.MEDIUM, null, TrackSurface.TURF))
        }

        @Test
        fun `explicit style match passes despite non-matching inferred styles`() {
            assertTrue(matchesPreference(null, RunningStyle.FRONT_RUNNER, listOf(RunningStyle.LATE_SURGER), null, null, RunningStyle.FRONT_RUNNER, null))
        }

        @Test
        fun `explicit style mismatch is rejected even when inferred styles contain preferred style`() {
            assertFalse(
                matchesPreference(
                    null,
                    RunningStyle.PACE_CHASER,
                    listOf(RunningStyle.FRONT_RUNNER, RunningStyle.PACE_CHASER),
                    null,
                    null,
                    RunningStyle.FRONT_RUNNER,
                    null,
                ),
            )
            assertTrue(
                matchesPreference(
                    null,
                    RunningStyle.PACE_CHASER,
                    listOf(RunningStyle.FRONT_RUNNER, RunningStyle.PACE_CHASER),
                    null,
                    null,
                    RunningStyle.PACE_CHASER,
                    null,
                ),
            )
        }

        @Test
        fun `multi-axis skill matching distance but failing running style is excluded`() {
            assertFalse(
                matchesPreference(
                    TrackDistance.LONG,
                    RunningStyle.PACE_CHASER,
                    emptyList(),
                    null,
                    TrackDistance.LONG,
                    RunningStyle.FRONT_RUNNER,
                    null,
                ),
            )
        }

        @Test
        fun `no_preference track surface uses trainee dominant surface once aptitudes are read`() {
            // Turf trainee on default no_preference resolves to TURF so Dirt skills are never bought.
            assertEquals(
                TrackSurface.TURF,
                resolvePreferredTrackSurface("no_preference", aptitudesUpdated = true, turfAptitude = Aptitude.A, dirtAptitude = Aptitude.G, defaultSurface = TrackSurface.TURF),
            )
            // Dirt trainee on default no_preference resolves to DIRT so Turf-only skills are excluded.
            assertEquals(
                TrackSurface.DIRT,
                resolvePreferredTrackSurface("no_preference", aptitudesUpdated = true, turfAptitude = Aptitude.G, dirtAptitude = Aptitude.A, defaultSurface = TrackSurface.DIRT),
            )
            // Dual-surface tie (e.g. Turf A, Dirt A) or unread aptitudes leave surface unrestricted.
            assertNull(
                resolvePreferredTrackSurface("no_preference", aptitudesUpdated = true, turfAptitude = Aptitude.A, dirtAptitude = Aptitude.A, defaultSurface = TrackSurface.TURF),
            )
            assertNull(
                resolvePreferredTrackSurface("no_preference", aptitudesUpdated = false, turfAptitude = Aptitude.G, dirtAptitude = Aptitude.G, defaultSurface = TrackSurface.TURF),
            )
            // Explicit setting always overrides trainee aptitudes.
            assertEquals(
                TrackSurface.DIRT,
                resolvePreferredTrackSurface("dirt", aptitudesUpdated = true, turfAptitude = Aptitude.A, dirtAptitude = Aptitude.G, defaultSurface = TrackSurface.TURF),
            )
            assertEquals(
                TrackSurface.TURF,
                resolvePreferredTrackSurface("turf", aptitudesUpdated = false, turfAptitude = Aptitude.G, dirtAptitude = Aptitude.A, defaultSurface = TrackSurface.DIRT),
            )

            var dir: java.io.File? = java.io.File(System.getProperty("user.dir") ?: ".").absoluteFile
            val rel = "android/app/src/main/java/com/steve1316/uma_android_automation/bot/SkillPlan.kt"
            while (dir != null && !java.io.File(dir, rel).isFile) dir = dir.parentFile
            val src: String = java.io.File(dir ?: throw AssertionError("$rel not found"), rel).readText().replace("\r\n", "\n")
            val start: Int = src.indexOf("private fun resolvePreferredAxes(): PreferredAxes {")
            assertTrue(start >= 0)
            val body: String = src.substring(start, src.indexOf("\n    }", start))
            assertTrue(body.contains("resolvePreferredTrackSurface("))
            assertTrue(body.contains("aptitudesUpdated = campaign.trainee.bHasUpdatedAptitudes"))
        }

        @Test
        fun `partial surface read with Turf A and missing Dirt still excludes Dirt skills in normal pool and career-end tail`() {
            val trainee = Trainee()
            // Simulate a partial Details read where Turf matched A and Dirt missed (staying at default G).
            trainee.trackSurfaceAptitudes[TrackSurface.TURF] = Aptitude.A
            trainee.bHasUpdatedAptitudes = true

            val resolvedSurface =
                resolvePreferredTrackSurface(
                    setting = "no_preference",
                    aptitudesUpdated = trainee.bHasUpdatedAptitudes,
                    turfAptitude = trainee.checkTrackSurfaceAptitude(TrackSurface.TURF),
                    dirtAptitude = trainee.checkTrackSurfaceAptitude(TrackSurface.DIRT),
                    defaultSurface = trainee.trackSurface,
                )
            assertEquals(TrackSurface.TURF, resolvedSurface)
            // Normal pool excludes Dirt skills.
            assertFalse(
                SkillPlan.matchesPreference(
                    skillDistance = null,
                    skillStyle = null,
                    skillInferredStyles = emptyList(),
                    skillSurface = TrackSurface.DIRT,
                    prefDistance = TrackDistance.MEDIUM,
                    prefStyle = RunningStyle.LATE_SURGER,
                    prefSurface = resolvedSurface,
                ),
            )
            // Career-end RUNNING_STYLE tail also excludes Dirt skills.
            assertFalse(
                SkillPlan.knapsackTailAllows(
                    filter = CareerEndTailFilter.RUNNING_STYLE,
                    skillDistance = TrackDistance.MILE,
                    skillStyle = RunningStyle.LATE_SURGER,
                    skillInferredStyles = emptyList(),
                    skillSurface = TrackSurface.DIRT,
                    prefDistance = TrackDistance.MEDIUM,
                    prefStyle = RunningStyle.LATE_SURGER,
                    prefSurface = resolvedSurface,
                ),
            )

            // When no surface cell was read at all (both stay default G), the filter is dropped.
            val unreadSurfaceTrainee = Trainee().apply { bHasUpdatedAptitudes = true }
            assertNull(
                resolvePreferredTrackSurface(
                    setting = "no_preference",
                    aptitudesUpdated = unreadSurfaceTrainee.bHasUpdatedAptitudes,
                    turfAptitude = unreadSurfaceTrainee.checkTrackSurfaceAptitude(TrackSurface.TURF),
                    dirtAptitude = unreadSurfaceTrainee.checkTrackSurfaceAptitude(TrackSurface.DIRT),
                    defaultSurface = unreadSurfaceTrainee.trackSurface,
                ),
            )
        }

        @Test
        fun `undecodable skill rows invalidate scan completeness unless decoded on a later frame`() {
            val clean = SkillScanRowTracker()
            clean.record("Professor of Curvature", "Professor of Curvature")
            clean.record(null, "Swinging Maestro")
            clean.endFrame()
            assertEquals(0, clean.unresolvedCount)
            assertTrue(isSkillScanComplete(ScanTermination.COMPLETE, clean.unresolvedCount))
            assertFalse(isSkillScanComplete(ScanTermination.TIMED_OUT_PARTIAL, clean.unresolvedCount))
            assertFalse(isSkillScanComplete(ScanTermination.FAILED, clean.unresolvedCount))

            val unnamedFail = SkillScanRowTracker()
            unnamedFail.record("Professor of Curvature", "Professor of Curvature")
            unnamedFail.record(null, null)
            unnamedFail.endFrame()
            assertEquals(1, unnamedFail.unresolvedCount)
            assertFalse(isSkillScanComplete(ScanTermination.COMPLETE, unnamedFail.unresolvedCount))

            val namedFailUnresolved = SkillScanRowTracker()
            namedFailUnresolved.record("Professor of Curvature", null)
            namedFailUnresolved.record("Swinging Maestro", "Swinging Maestro")
            namedFailUnresolved.endFrame()
            assertEquals(1, namedFailUnresolved.unresolvedCount)
            assertFalse(isSkillScanComplete(ScanTermination.COMPLETE, namedFailUnresolved.unresolvedCount))

            val namedFailLaterDecoded = SkillScanRowTracker()
            namedFailLaterDecoded.record("Professor of Curvature", null, rawKey = "Professor of Curvature")
            namedFailLaterDecoded.endFrame()
            assertTrue(namedFailLaterDecoded.shouldRetryOverlap("Professor of Curvature", "Professor of Curvature"))
            namedFailLaterDecoded.record("Professor of Curvature", "Professor of Curvature", rawKey = "Professor of Curvature", isOverlapRetry = true)
            namedFailLaterDecoded.endFrame()
            assertEquals(0, namedFailLaterDecoded.unresolvedCount)
            assertFalse(namedFailLaterDecoded.shouldRetryOverlap("Professor of Curvature", "Professor of Curvature"))
            assertTrue(isSkillScanComplete(ScanTermination.COMPLETE, namedFailLaterDecoded.unresolvedCount))

            var dir: java.io.File? = java.io.File(System.getProperty("user.dir") ?: ".").absoluteFile
            val skillListRel = "android/app/src/main/java/com/steve1316/uma_android_automation/types/SkillList.kt"
            while (dir != null && !java.io.File(dir, skillListRel).isFile) dir = dir.parentFile
            val repoRoot = dir ?: throw AssertionError("$skillListRel not found")
            val skillListSrc: String = java.io.File(repoRoot, skillListRel).readText().replace("\r\n", "\n")
            val parseStart = skillListSrc.indexOf("fun parseSkillListEntries(")
            val parseEnd = skillListSrc.indexOf("fun checkSkillListScreen(", parseStart)
            val parseBody = skillListSrc.substring(parseStart, parseEnd)
            assertTrue(parseBody.contains("lastScanTermination = ScanTermination.FAILED"))
            assertTrue(parseBody.contains("lastScanSkippedRowCount = 0"))
            assertTrue(parseBody.contains("lastScanWaivedUnnamedRow = null"))
            assertTrue(parseBody.contains("shouldRetryOverlap ="))
            assertTrue(parseBody.contains("onFrameEnd = { rowTracker.endFrame() }"))
            assertTrue(parseBody.contains("val waiverCandidate = rowTracker.waiverCandidateUnnamedRow(lastScanTermination)"))
            assertTrue(parseBody.contains("if (scanHistory != null && waiverCandidate != null)"))
            assertTrue(parseBody.contains("formatWaiverCandidateLog(waiverCandidate, waived = waivedRow != null)"))
            assertTrue(parseBody.contains("rowTracker.persistentWaivedUnnamedRow(lastScanTermination, priorConsistent)"))
            assertTrue(parseBody.contains("rowTracker.effectiveUnresolvedCount(lastScanTermination, priorConsistent)"))
            assertTrue(parseBody.contains("is ScrollEntryOutcome.IgnoredObtained"))
            assertTrue(parseBody.contains("[SKILLS] Ignoring unreadable already-obtained skill row"))
            assertTrue(parseBody.contains("[SKILLS] Waiving persistent unreadable skill row"))
            assertTrue(parseBody.contains("skill points may stay unspent"))
            assertTrue(skillListSrc.contains("isSkillScanComplete(lastScanTermination, lastScanSkippedRowCount)"))

            val onEntryStart = skillListSrc.indexOf("private fun onScrollListEntry(")
            val onEntryEnd = skillListSrc.indexOf("internal fun parseSkillListEntries(", onEntryStart)
            val onEntryBody = skillListSrc.substring(onEntryStart, onEntryEnd)
            assertTrue(onEntryBody.contains("val bIsObtained: Boolean = isObtainedOnlySkillRow(hasSkillUp = skillUpLoc != null, hasObtainedPill = obtainedPillLoc != null)"))
            assertTrue(onEntryBody.contains("if (bIsObtained) ScrollEntryOutcome.IgnoredObtained("))
            assertTrue(isObtainedOnlySkillRow(hasSkillUp = false, hasObtainedPill = true))
            assertFalse(isObtainedOnlySkillRow(hasSkillUp = true, hasObtainedPill = true))
            assertFalse(isObtainedOnlySkillRow(hasSkillUp = true, hasObtainedPill = false))
            assertFalse(isObtainedOnlySkillRow(hasSkillUp = false, hasObtainedPill = false))

            val scrollListSrc: String =
                java.io.File(repoRoot, "android/app/src/main/java/com/steve1316/uma_android_automation/utils/ScrollList.kt")
                    .readText()
                    .replace("\r\n", "\n")
            val processStart = scrollListSrc.indexOf("fun process(")
            val processBody = scrollListSrc.substring(processStart)
            val keysIdx = processBody.indexOf("val currentFrameKeys: List<String> =")
            val overlapIdx = processBody.indexOf("runFrameOverlapRetries(")
            val newEntriesIdx = processBody.indexOf("for (i in skipCount until currentFrameEntries.size)")
            val frameEndIdx = processBody.indexOf("onFrameEnd?.invoke()")
            assertTrue(keysIdx >= 0 && overlapIdx > keysIdx && newEntriesIdx > overlapIdx && frameEndIdx > newEntriesIdx)
            assertTrue(processBody.contains("shouldRetryOverlap = shouldRetryOverlap"))
            assertTrue(processBody.contains("foundNewEntries = skipCount < currentFrameEntries.size"))

            val skillPlanSrc: String =
                java.io.File(repoRoot, "android/app/src/main/java/com/steve1316/uma_android_automation/bot/SkillPlan.kt")
                    .readText()
                    .replace("\r\n", "\n")
            assertTrue(skillPlanSrc.contains("private val planningScanHistory = SkillScanUnnamedHistory()"))
            assertTrue(skillPlanSrc.contains("skillList.parseSkillListEntries(bUseMockData = USE_MOCK_DATA, scanHistory = planningScanHistory)"))
            assertTrue(skillPlanSrc.contains("sessionWaivedUnnamedRow ="))
            assertTrue(skillPlanSrc.contains("waivedUnnamedRow = sessionWaivedUnnamedRow"))
        }

        @Test
        fun `persistent unnamed row-0 failure allows adaptive finish only when no affordable eligible skill remains`() {
            fun evidenceFor(
                scanComplete: Boolean,
                waivedRow: UnnamedRowSignature? = null,
                affordableCount: Int = 0,
                cheapestAffordableName: String? = null,
                cheapestAffordablePrice: Int? = null,
                cheapestEligiblePrice: Int = 120,
            ) =
                FinalizeEvidence(
                    sessionOutcome = SkillSpendOutcome.NOTHING_TO_BUY,
                    trigger = SkillCheckTrigger.CAREER_COMPLETE,
                    planKey = "careerComplete",
                    scanComplete = scanComplete,
                    plannerComplete = true,
                    confirmationComplete = true,
                    fallbackAttempted = true,
                    verifiedRemainingSp = 90,
                    eligibleCandidateCount = 2,
                    affordableEligibleCandidateCount = affordableCount,
                    cheapestAffordableEligibleName = cheapestAffordableName,
                    cheapestAffordableEligiblePrice = cheapestAffordablePrice,
                    cheapestEligiblePrice = cheapestEligiblePrice,
                    excludedByReason = emptyMap(),
                    timestampMs = 1_000L,
                    waivedUnnamedRow = waivedRow?.formatSummary(),
                )

            fun runLiveRow0Scan(history: SkillScanUnnamedHistory): Pair<Boolean, UnnamedRowSignature?> {
                val tracker = SkillScanRowTracker()
                // Frame 0: row (0) fails unnamed; every other row decodes.
                tracker.record(cachedTitle = null, decodedName = null)
                tracker.record("Professor of Curvature", "Professor of Curvature")
                tracker.record("Swinging Maestro", "Swinging Maestro")
                tracker.endFrame()
                // Frame 1: scrolled past row 0; remaining rows decode cleanly.
                tracker.recordOverlapAnchor("Swinging Maestro")
                tracker.record("Corner Adept ○", "Corner Adept ○")
                tracker.record("Straightaway Acceleration", "Straightaway Acceleration")
                tracker.endFrame()

                val prior = history.priorConsistentUnnamedRows
                val waived = tracker.persistentWaivedUnnamedRow(ScanTermination.COMPLETE, prior)
                val effectiveSkipped = tracker.effectiveUnresolvedCount(ScanTermination.COMPLETE, prior)
                val complete = isSkillScanComplete(ScanTermination.COMPLETE, effectiveSkipped)
                history.recordCompleteScan(tracker.decodedCount, tracker.unresolvedUnnamedRows)
                return complete to waived
            }

            val expectedSignature = UnnamedRowSignature(0, leftAnchor = null, rightAnchor = "Professor of Curvature")

            // Live shape without prior mid-career scan: Scan 1 triggers RETRY_SPEND, Scan 2 waives the
            // persistent row-0 signature and approves FINISH with the waiver noted in the finalize reason and telemetry.
            val careerHistory = SkillScanUnnamedHistory()
            val (scan1Complete, scan1Waived) = runLiveRow0Scan(careerHistory)
            assertFalse(scan1Complete)
            assertNull(scan1Waived)
            assertEquals(
                FinalizeDecision.RETRY_SPEND,
                evaluateCareerFinalization(SkillSpendMode.ADAPTIVE, detailsSp = 90, evidence = evidenceFor(scan1Complete), retryUsed = false).decision,
            )

            val (scan2Complete, scan2Waived) = runLiveRow0Scan(careerHistory)
            assertTrue(scan2Complete)
            assertEquals(expectedSignature, scan2Waived)
            assertTrue(careerHistory.shouldLogPersistentRow(expectedSignature))
            assertFalse(careerHistory.shouldLogPersistentRow(expectedSignature))
            val finishEvidence = evidenceFor(scan2Complete, waivedRow = scan2Waived)
            val finishEval = evaluateCareerFinalization(SkillSpendMode.ADAPTIVE, detailsSp = 90, evidence = finishEvidence, retryUsed = true)
            assertEquals(FinalizeDecision.FINISH, finishEval.decision)
            assertTrue(finishEval.reason.contains(expectedSignature.formatSummary()))
            assertTrue(finishEval.reason.contains("skill points may stay unspent"))
            val telemetryRecord =
                SkillSpendTelemetry.buildCareerFinalizeRecord(
                    timestamp = 1_000L,
                    decision = finishEval.decision.name,
                    reason = finishEval.reason,
                    careerToken = "tok-1",
                    trainee = "Oguri Cap",
                    scenario = "UraFinale",
                    objective = "careerComplete",
                    queueRun = 1,
                    verifiedRemainingSp = 90,
                    retryUsed = true,
                    evidence = finishEvidence,
                )
            assertEquals(expectedSignature.formatSummary(), telemetryRecord.getString("waivedUnnamedRow"))

            // Even with a waived persistent unnamed row, an affordable eligible candidate still prevents FINISH.
            val affordableEvidence =
                evidenceFor(
                    scanComplete = scan2Complete,
                    waivedRow = scan2Waived,
                    affordableCount = 1,
                    cheapestAffordableName = "Corner Adept ○",
                    cheapestAffordablePrice = 80,
                    cheapestEligiblePrice = 80,
                )
            assertEquals(
                FinalizeDecision.RETRY_SPEND,
                evaluateCareerFinalization(SkillSpendMode.ADAPTIVE, detailsSp = 90, evidence = affordableEvidence, retryUsed = false).decision,
            )
            assertEquals(
                FinalizeDecision.BLOCK,
                evaluateCareerFinalization(SkillSpendMode.ADAPTIVE, detailsSp = 90, evidence = affordableEvidence, retryUsed = true).decision,
            )

            // Zero-eligible FINISH reason also surfaces the waived unnamed row note.
            val zeroEligibleFinish =
                evaluateCareerFinalization(
                    SkillSpendMode.ADAPTIVE,
                    detailsSp = 90,
                    evidence =
                        FinalizeEvidence(
                            sessionOutcome = SkillSpendOutcome.NOTHING_TO_BUY,
                            trigger = SkillCheckTrigger.CAREER_COMPLETE,
                            planKey = "careerComplete",
                            scanComplete = scan2Complete,
                            plannerComplete = true,
                            confirmationComplete = true,
                            fallbackAttempted = true,
                            verifiedRemainingSp = 90,
                            eligibleCandidateCount = 0,
                            affordableEligibleCandidateCount = 0,
                            cheapestAffordableEligibleName = null,
                            cheapestAffordableEligiblePrice = null,
                            cheapestEligiblePrice = null,
                            excludedByReason = emptyMap(),
                            timestampMs = 1_000L,
                            waivedUnnamedRow = expectedSignature.formatSummary(),
                        ),
                    retryUsed = true,
                )
            assertEquals(FinalizeDecision.FINISH, zeroEligibleFinish.decision)
            assertTrue(zeroEligibleFinish.reason.contains(expectedSignature.formatSummary()))
            assertTrue(zeroEligibleFinish.reason.contains("skill points may stay unspent"))

            // With an earlier mid-career complete scan that hit the same unnamed row (0), career-end Scan 1 finishes immediately.
            val (scan3Complete, scan3Waived) = runLiveRow0Scan(careerHistory)
            assertTrue(scan3Complete)
            assertEquals(expectedSignature, scan3Waived)
            assertEquals(
                FinalizeDecision.FINISH,
                evaluateCareerFinalization(
                    SkillSpendMode.ADAPTIVE,
                    detailsSp = 90,
                    evidence = evidenceFor(scan3Complete, waivedRow = scan3Waived),
                    retryUsed = false,
                ).decision,
            )

            // Contrast: a named, buyable row staying unread across both scans keeps the scan incomplete and BLOCKs.
            val namedHistory = SkillScanUnnamedHistory()
            for (retryUsed in listOf(false, true)) {
                val tracker = SkillScanRowTracker()
                tracker.record(cachedTitle = "Professor of Curvature", decodedName = null, isObtained = false, rawKey = "Professor of Curvature")
                tracker.record("Swinging Maestro", "Swinging Maestro")
                tracker.endFrame()
                val skipped = tracker.effectiveUnresolvedCount(ScanTermination.COMPLETE, namedHistory.priorConsistentUnnamedRows)
                val complete = isSkillScanComplete(ScanTermination.COMPLETE, skipped)
                namedHistory.recordCompleteScan(tracker.decodedCount, tracker.unresolvedUnnamedRows)
                assertFalse(complete)
                val expected = if (retryUsed) FinalizeDecision.BLOCK else FinalizeDecision.RETRY_SPEND
                assertEquals(
                    expected,
                    evaluateCareerFinalization(SkillSpendMode.ADAPTIVE, detailsSp = 90, evidence = evidenceFor(complete), retryUsed = retryUsed).decision,
                )
            }
        }

        @Test
        fun `waiver requires exact neighbour identity, at most one row, and presence in every prior complete scan`() {
            // (a) Two persistent unnamed positions across both scans keep the scan incomplete (at most one row waived).
            val twoRowHistory = SkillScanUnnamedHistory()
            fun scanTwoPersistent(): Pair<UnnamedRowSignature?, Int> {
                val tracker = SkillScanRowTracker()
                tracker.record(null, null)
                tracker.record("Professor of Curvature", "Professor of Curvature")
                tracker.record(null, null)
                tracker.record("Swinging Maestro", "Swinging Maestro")
                tracker.endFrame()
                val prior = twoRowHistory.priorConsistentUnnamedRows
                val waived = tracker.persistentWaivedUnnamedRow(ScanTermination.COMPLETE, prior)
                val effective = tracker.effectiveUnresolvedCount(ScanTermination.COMPLETE, prior)
                twoRowHistory.recordCompleteScan(tracker.decodedCount, tracker.unresolvedUnnamedRows)
                return waived to effective
            }
            val (firstTwoWaived, firstTwoEff) = scanTwoPersistent()
            assertNull(firstTwoWaived)
            assertEquals(2, firstTwoEff)
            val (secondTwoWaived, secondTwoEff) = scanTwoPersistent()
            assertNull(secondTwoWaived)
            assertEquals(2, secondTwoEff)
            assertFalse(isSkillScanComplete(ScanTermination.COMPLETE, secondTwoEff))

            // Single unnamed failure on a complete scan yields a waiver candidate with position and both neighbours;
            // partial scans, multiple unnamed failures, named failures, or zero decoded rows yield null.
            val candidateTracker = SkillScanRowTracker()
            candidateTracker.record(null, null)
            candidateTracker.record("Professor of Curvature", "Professor of Curvature")
            candidateTracker.endFrame()
            val singleCandidate = candidateTracker.waiverCandidateUnnamedRow(ScanTermination.COMPLETE)
            assertEquals(UnnamedRowSignature(0, leftAnchor = null, rightAnchor = "Professor of Curvature"), singleCandidate)
            assertNull(candidateTracker.waiverCandidateUnnamedRow(ScanTermination.TIMED_OUT_PARTIAL))
            assertEquals(
                "[SKILLS] Skill scan waiver candidate: pos=0 (neighbours: left=top, right=Professor of Curvature, waived=false).",
                formatWaiverCandidateLog(singleCandidate!!, waived = false),
            )
            assertEquals(
                "[SKILLS] Skill scan waiver candidate: pos=0 (neighbours: left=top, right=Professor of Curvature, waived=true).",
                formatWaiverCandidateLog(singleCandidate, waived = true),
            )
            assertEquals(
                "[SKILLS] Skill scan waiver candidate: pos=2 (neighbours: left=Corner Adept ○, right=bottom, waived=false).",
                formatWaiverCandidateLog(UnnamedRowSignature(2, leftAnchor = "Corner Adept ○", rightAnchor = null), waived = false),
            )

            val twoCandidateTracker = SkillScanRowTracker()
            twoCandidateTracker.record(null, null)
            twoCandidateTracker.record("Professor of Curvature", "Professor of Curvature")
            twoCandidateTracker.record(null, null)
            twoCandidateTracker.endFrame()
            assertNull(twoCandidateTracker.waiverCandidateUnnamedRow(ScanTermination.COMPLETE))

            val namedPlusUnnamed = SkillScanRowTracker()
            namedPlusUnnamed.record("Corner Adept ○", null)
            namedPlusUnnamed.record(null, null)
            namedPlusUnnamed.record("Professor of Curvature", "Professor of Curvature")
            namedPlusUnnamed.endFrame()
            assertNull(namedPlusUnnamed.waiverCandidateUnnamedRow(ScanTermination.COMPLETE))

            // (b) A different right or left neighbour at the same list position across scans does not qualify for waiver.
            val neighborChangeHistory = SkillScanUnnamedHistory()
            val scanA = SkillScanRowTracker()
            scanA.record(null, null)
            scanA.record("Professor of Curvature", "Professor of Curvature")
            scanA.endFrame()
            neighborChangeHistory.recordCompleteScan(scanA.decodedCount, scanA.unresolvedUnnamedRows)

            val scanB = SkillScanRowTracker()
            scanB.record(null, null)
            scanB.record("Swinging Maestro", "Swinging Maestro")
            scanB.endFrame()
            assertNull(scanB.persistentWaivedUnnamedRow(ScanTermination.COMPLETE, neighborChangeHistory.priorConsistentUnnamedRows))
            assertEquals(1, scanB.effectiveUnresolvedCount(ScanTermination.COMPLETE, neighborChangeHistory.priorConsistentUnnamedRows))
            assertFalse(isSkillScanComplete(ScanTermination.COMPLETE, scanB.effectiveUnresolvedCount(ScanTermination.COMPLETE, neighborChangeHistory.priorConsistentUnnamedRows)))

            val leftChangeHistory = SkillScanUnnamedHistory()
            val leftScanA = SkillScanRowTracker()
            leftScanA.record("Corner Adept ○", "Corner Adept ○")
            leftScanA.record(null, null)
            leftScanA.record("Swinging Maestro", "Swinging Maestro")
            leftScanA.endFrame()
            leftChangeHistory.recordCompleteScan(leftScanA.decodedCount, leftScanA.unresolvedUnnamedRows)

            val leftScanB = SkillScanRowTracker()
            leftScanB.record("Professor of Curvature", "Professor of Curvature")
            leftScanB.record(null, null)
            leftScanB.record("Swinging Maestro", "Swinging Maestro")
            leftScanB.endFrame()
            assertNull(leftScanB.persistentWaivedUnnamedRow(ScanTermination.COMPLETE, leftChangeHistory.priorConsistentUnnamedRows))
            assertEquals(1, leftScanB.effectiveUnresolvedCount(ScanTermination.COMPLETE, leftChangeHistory.priorConsistentUnnamedRows))

            // (c) A prior complete scan where position 0 decoded cleanly prevents waiving a later unnamed failure at position 0.
            val cleanFirstHistory = SkillScanUnnamedHistory()
            val cleanScan = SkillScanRowTracker()
            cleanScan.record("Corner Adept ○", "Corner Adept ○")
            cleanScan.record("Professor of Curvature", "Professor of Curvature")
            cleanScan.endFrame()
            cleanFirstHistory.recordCompleteScan(cleanScan.decodedCount, cleanScan.unresolvedUnnamedRows)

            val laterFailScan = SkillScanRowTracker()
            laterFailScan.record(null, null)
            laterFailScan.record("Professor of Curvature", "Professor of Curvature")
            laterFailScan.endFrame()
            assertNull(laterFailScan.persistentWaivedUnnamedRow(ScanTermination.COMPLETE, cleanFirstHistory.priorConsistentUnnamedRows))
            assertEquals(1, laterFailScan.effectiveUnresolvedCount(ScanTermination.COMPLETE, cleanFirstHistory.priorConsistentUnnamedRows))
            assertFalse(isSkillScanComplete(ScanTermination.COMPLETE, laterFailScan.effectiveUnresolvedCount(ScanTermination.COMPLETE, cleanFirstHistory.priorConsistentUnnamedRows)))

            // Intersecting a later clean scan clears earlier persistent unnamed signatures as well.
            val intermittentHistory = SkillScanUnnamedHistory()
            val fail1 = SkillScanRowTracker()
            fail1.record(null, null)
            fail1.record("Professor of Curvature", "Professor of Curvature")
            fail1.endFrame()
            intermittentHistory.recordCompleteScan(fail1.decodedCount, fail1.unresolvedUnnamedRows)
            intermittentHistory.recordCompleteScan(decodedCount = 2, unnamedRows = emptySet())
            assertTrue(intermittentHistory.priorConsistentUnnamedRows.isEmpty())
            assertNull(laterFailScan.persistentWaivedUnnamedRow(ScanTermination.COMPLETE, intermittentHistory.priorConsistentUnnamedRows))
        }

        @Test
        fun `neighbour anchor resolution rejects skipped rows, requires both anchors to merge, and scopes rawKey clears`() {
            // Missed row between A and B: frame 1 [A, unreadable, B], frame 2 [A, B, C] must keep the row unresolved.
            val missedRow = SkillScanRowTracker()
            missedRow.record("A", "A")
            missedRow.record(null, null)
            missedRow.record("B", "B")
            missedRow.endFrame()
            assertEquals(setOf(UnnamedRowSignature(1, "A", "B")), missedRow.unresolvedUnnamedRows)
            missedRow.recordOverlapAnchor("A")
            missedRow.recordOverlapAnchor("B")
            missedRow.record("C", "C")
            missedRow.endFrame()
            assertEquals(setOf(UnnamedRowSignature(1, "A", "B")), missedRow.unresolvedUnnamedRows)
            assertEquals(1, missedRow.unresolvedCount)

            // Mirror check: right anchor bordered directly by left anchor ([X, A, B]) also keeps the row unresolved.
            val missedRowMirror = SkillScanRowTracker()
            missedRowMirror.record("A", "A")
            missedRowMirror.record(null, null)
            missedRowMirror.record("B", "B")
            missedRowMirror.endFrame()
            missedRowMirror.record("X", "X")
            missedRowMirror.recordOverlapAnchor("A")
            missedRowMirror.recordOverlapAnchor("B")
            missedRowMirror.endFrame()
            assertEquals(setOf(UnnamedRowSignature(1, "A", "B")), missedRowMirror.unresolvedUnnamedRows)
            assertEquals(1, missedRowMirror.unresolvedCount)

            // Control 1: unreadable row seen unreadable again between the same anchors deduplicates and stays unresolved.
            val repeatedUnreadable = SkillScanRowTracker()
            repeatedUnreadable.record("A", "A")
            repeatedUnreadable.record(null, null)
            repeatedUnreadable.record("B", "B")
            repeatedUnreadable.endFrame()
            repeatedUnreadable.recordOverlapAnchor("A")
            repeatedUnreadable.record(null, null)
            repeatedUnreadable.recordOverlapAnchor("B")
            repeatedUnreadable.endFrame()
            assertEquals(setOf(UnnamedRowSignature(1, "A", "B")), repeatedUnreadable.unresolvedUnnamedRows)
            assertEquals(1, repeatedUnreadable.unresolvedCount)

            // Control 2: decoding the missing row between A and B resolves it even when only one anchor stays visible.
            val decodedBetween = SkillScanRowTracker()
            decodedBetween.record("A", "A")
            decodedBetween.record(null, null)
            decodedBetween.record("B", "B")
            decodedBetween.endFrame()
            decodedBetween.recordOverlapAnchor("A")
            decodedBetween.record("X", "X")
            decodedBetween.recordOverlapAnchor("B")
            decodedBetween.endFrame()
            assertTrue(decodedBetween.unresolvedUnnamedRows.isEmpty())
            assertEquals(0, decodedBetween.unresolvedCount)

            val decodedLeftOnly = SkillScanRowTracker()
            decodedLeftOnly.record("A", "A")
            decodedLeftOnly.record(null, null)
            decodedLeftOnly.record("B", "B")
            decodedLeftOnly.endFrame()
            decodedLeftOnly.recordOverlapAnchor("A")
            decodedLeftOnly.record("X", "X")
            decodedLeftOnly.endFrame()
            assertEquals(0, decodedLeftOnly.unresolvedCount)

            val decodedRightOnly = SkillScanRowTracker()
            decodedRightOnly.record("A", "A")
            decodedRightOnly.record(null, null)
            decodedRightOnly.record("B", "B")
            decodedRightOnly.endFrame()
            decodedRightOnly.record("X", "X")
            decodedRightOnly.recordOverlapAnchor("B")
            decodedRightOnly.endFrame()
            assertEquals(0, decodedRightOnly.unresolvedCount)

            // Shared single anchor (left-only or right-only) does not merge two distinct unnamed failures.
            val partialRightAnchor = SkillScanRowTracker()
            partialRightAnchor.record("A", "A")
            partialRightAnchor.record(null, null)
            partialRightAnchor.record("B", "B")
            partialRightAnchor.endFrame()
            partialRightAnchor.recordOverlapAnchor("A")
            partialRightAnchor.record(null, null)
            partialRightAnchor.record("C", "C")
            partialRightAnchor.endFrame()
            assertEquals(
                setOf(
                    UnnamedRowSignature(1, "A", "B"),
                    UnnamedRowSignature(3, "A", "C"),
                ),
                partialRightAnchor.unresolvedUnnamedRows,
            )
            assertEquals(2, partialRightAnchor.unresolvedCount)

            val partialLeftAnchor = SkillScanRowTracker()
            partialLeftAnchor.record("A", "A")
            partialLeftAnchor.record(null, null)
            partialLeftAnchor.record("C", "C")
            partialLeftAnchor.endFrame()
            partialLeftAnchor.record("B", "B")
            partialLeftAnchor.record(null, null)
            partialLeftAnchor.recordOverlapAnchor("C")
            partialLeftAnchor.endFrame()
            assertEquals(
                setOf(
                    UnnamedRowSignature(1, "A", "C"),
                    UnnamedRowSignature(4, "B", "C"),
                ),
                partialLeftAnchor.unresolvedUnnamedRows,
            )
            assertEquals(2, partialLeftAnchor.unresolvedCount)

            // Shared raw OCR text clears only the unnamed failure matching both anchors, even on NamedFailed upgrades,
            // and still triggers overlap retries while another unnamed failure with that rawKey remains unresolved.
            val scopedRawKey = SkillScanRowTracker()
            scopedRawKey.record("A", "A")
            scopedRawKey.record(null, null, rawKey = "???")
            scopedRawKey.record("B", "B")
            scopedRawKey.endFrame()
            scopedRawKey.record("D", "D")
            scopedRawKey.record(null, null, rawKey = "???")
            scopedRawKey.record("E", "E")
            scopedRawKey.endFrame()
            assertEquals(2, scopedRawKey.unresolvedCount)

            // Same left anchor only (A, E) or same right anchor only (D, B) with NamedFailed must not clear (A, B).
            scopedRawKey.recordOverlapAnchor("A")
            scopedRawKey.record("Corner Adept ○", null, rawKey = "???", isOverlapRetry = true)
            scopedRawKey.recordOverlapAnchor("E")
            scopedRawKey.endFrame()
            scopedRawKey.recordOverlapAnchor("D")
            scopedRawKey.record("Corner Recovery ○", null, rawKey = "???", isOverlapRetry = true)
            scopedRawKey.recordOverlapAnchor("B")
            scopedRawKey.endFrame()
            assertEquals(
                setOf(UnnamedRowSignature(1, "A", "B"), UnnamedRowSignature(4, "D", "E")),
                scopedRawKey.unresolvedUnnamedRows,
            )

            // Exact matching anchors (D, E) on a NamedFailed upgrade clears only (D, E), leaving (A, B) unresolved.
            scopedRawKey.recordOverlapAnchor("D")
            scopedRawKey.record("Swinging Maestro", null, rawKey = "???", isOverlapRetry = true)
            scopedRawKey.recordOverlapAnchor("E")
            scopedRawKey.endFrame()
            assertEquals(setOf(UnnamedRowSignature(1, "A", "B")), scopedRawKey.unresolvedUnnamedRows)

            // Decoding Swinging Maestro with rawKey="???" still keeps shouldRetryOverlap true for the remaining (A, B) failure.
            scopedRawKey.recordOverlapAnchor("D")
            scopedRawKey.record("Swinging Maestro", "Swinging Maestro", rawKey = "???", isOverlapRetry = true)
            scopedRawKey.recordOverlapAnchor("E")
            scopedRawKey.endFrame()
            assertEquals(setOf(UnnamedRowSignature(1, "A", "B")), scopedRawKey.unresolvedUnnamedRows)
            assertTrue(scopedRawKey.shouldRetryOverlap("???", null))

            // Anchorless unnamed failure at pos 0 is not falsely cleared by a new scrolled frame row at index 0 with the same rawKey.
            val anchorlessNoFalseClear = SkillScanRowTracker()
            anchorlessNoFalseClear.record(null, null, rawKey = "???")
            anchorlessNoFalseClear.record(null, null, isObtained = true)
            anchorlessNoFalseClear.record("A", "A")
            anchorlessNoFalseClear.endFrame()
            anchorlessNoFalseClear.record("Swinging Maestro", "Swinging Maestro", rawKey = "???", isOverlapRetry = false)
            anchorlessNoFalseClear.record(null, null, isObtained = true)
            anchorlessNoFalseClear.endFrame()
            assertEquals(setOf(UnnamedRowSignature(0, null, null)), anchorlessNoFalseClear.unresolvedUnnamedRows)

            // Anchorless unnamed failure on a scrolled frame (pos 4) clears and deduplicates cleanly on overlap retry at frame index 0.
            val anchorlessScrolledOverlap = SkillScanRowTracker()
            anchorlessScrolledOverlap.record("A", "A")
            anchorlessScrolledOverlap.record("B", "B")
            anchorlessScrolledOverlap.record("C", "C")
            anchorlessScrolledOverlap.endFrame()
            anchorlessScrolledOverlap.record(null, null, isObtained = true)
            anchorlessScrolledOverlap.record(null, null, rawKey = "noisy")
            anchorlessScrolledOverlap.record(null, null, isObtained = true)
            anchorlessScrolledOverlap.endFrame()
            assertEquals(setOf(UnnamedRowSignature(4, null, null)), anchorlessScrolledOverlap.unresolvedUnnamedRows)
            // First overlap retry still fails unnamed: must merge into pos 4 without duplicating.
            anchorlessScrolledOverlap.record(null, null, rawKey = "noisy", isOverlapRetry = true)
            anchorlessScrolledOverlap.recordOverlapAnchor(null)
            anchorlessScrolledOverlap.record("D", "D")
            anchorlessScrolledOverlap.endFrame()
            assertEquals(setOf(UnnamedRowSignature(4, null, null)), anchorlessScrolledOverlap.unresolvedUnnamedRows)
            // Second overlap retry upgrades it to NamedFailed at frame index 0 (overlap of 2 of 3 previous slots): clears pos 4.
            anchorlessScrolledOverlap.record("Professor of Curvature", null, rawKey = "noisy", isOverlapRetry = true)
            anchorlessScrolledOverlap.recordOverlapAnchor(null)
            anchorlessScrolledOverlap.recordOverlapAnchor("D")
            anchorlessScrolledOverlap.endFrame()
            assertTrue(anchorlessScrolledOverlap.unresolvedUnnamedRows.isEmpty())
            assertEquals(setOf("Professor of Curvature"), anchorlessScrolledOverlap.unresolvedNamedTitles)

            // Resolving a prior-frame unnamed failure via a later slot in the current frame preserves positions of earlier unnamed slots.
            val sameFrameOrder = SkillScanRowTracker()
            sameFrameOrder.record(null, null)
            sameFrameOrder.record("B", "B")
            sameFrameOrder.endFrame()
            assertEquals(setOf(UnnamedRowSignature(0, null, "B")), sameFrameOrder.unresolvedUnnamedRows)
            // Frame 1 has a new unnamed failure first (pos 2), then decodes A before B to resolve pos 0.
            sameFrameOrder.record(null, null)
            sameFrameOrder.record("A", "A")
            sameFrameOrder.recordOverlapAnchor("B")
            sameFrameOrder.endFrame()
            assertEquals(setOf(UnnamedRowSignature(2, null, "A")), sameFrameOrder.unresolvedUnnamedRows)

            // Resolving two prior-frame unnamed failures in the same frame shifts a trailing new unnamed slot twice.
            val multiResolve = SkillScanRowTracker()
            multiResolve.record(null, null)
            multiResolve.record("B", "B")
            multiResolve.record(null, null)
            multiResolve.record("C", "C")
            multiResolve.endFrame()
            multiResolve.record("A", "A")
            multiResolve.recordOverlapAnchor("B")
            multiResolve.record("X", "X")
            multiResolve.recordOverlapAnchor("C")
            multiResolve.record(null, null)
            multiResolve.endFrame()
            assertEquals(setOf(UnnamedRowSignature(4, "C", null)), multiResolve.unresolvedUnnamedRows)

            // Scrolled bottom-of-frame unnamed failure decoded on the next frame's overlap retry clears even when
            // its old left anchor scrolled off and a new right neighbour appeared.
            val scrolledOverlapRetry = SkillScanRowTracker()
            scrolledOverlapRetry.record("A", "A")
            scrolledOverlapRetry.record(null, null, rawKey = "k")
            scrolledOverlapRetry.endFrame()
            scrolledOverlapRetry.record("K", "K", rawKey = "k", isOverlapRetry = true)
            scrolledOverlapRetry.record("B", "B")
            scrolledOverlapRetry.endFrame()
            assertEquals(0, scrolledOverlapRetry.unresolvedCount)
            assertTrue(scrolledOverlapRetry.unresolvedUnnamedRows.isEmpty())

            // Two distinct rows sharing the same junk raw OCR text across a frame boundary with no shared anchor
            // must leave the prior unread row unresolved (both when the new row decodes and when it also fails unnamed).
            val distinctJunkDecode = SkillScanRowTracker()
            distinctJunkDecode.record("A", "A")
            distinctJunkDecode.record(null, null, rawKey = "???")
            distinctJunkDecode.endFrame()
            distinctJunkDecode.record("Swinging Maestro", "Swinging Maestro", rawKey = "???", isOverlapRetry = true)
            distinctJunkDecode.record("B", "B")
            distinctJunkDecode.endFrame()
            assertEquals(1, distinctJunkDecode.unresolvedCount)
            assertEquals(setOf(UnnamedRowSignature(1, "A", null)), distinctJunkDecode.unresolvedUnnamedRows)

            val distinctJunkBothFail = SkillScanRowTracker()
            distinctJunkBothFail.record("A", "A")
            distinctJunkBothFail.record(null, null, rawKey = "???")
            distinctJunkBothFail.endFrame()
            distinctJunkBothFail.record(null, null, rawKey = "???", isOverlapRetry = true)
            distinctJunkBothFail.record("B", "B")
            distinctJunkBothFail.endFrame()
            assertEquals(2, distinctJunkBothFail.unresolvedCount)

            // Same junk raw key WITH a shared overlap anchor proves the same physical row and deduplicates cleanly.
            val sharedAnchorOverlapStillFailed = SkillScanRowTracker()
            sharedAnchorOverlapStillFailed.record("A", "A")
            sharedAnchorOverlapStillFailed.record(null, null, rawKey = "???")
            sharedAnchorOverlapStillFailed.record("C", "C")
            sharedAnchorOverlapStillFailed.endFrame()
            sharedAnchorOverlapStillFailed.record(null, null, rawKey = "???", isOverlapRetry = true)
            sharedAnchorOverlapStillFailed.recordOverlapAnchor("C")
            sharedAnchorOverlapStillFailed.record("D", "D")
            sharedAnchorOverlapStillFailed.endFrame()
            assertEquals(1, sharedAnchorOverlapStillFailed.unresolvedCount)

            // Middle-of-frame unnamed failure scrolled to top with its right anchor preserved also clears on overlap retry.
            val scrolledMidOverlap = SkillScanRowTracker()
            scrolledMidOverlap.record("A", "A")
            scrolledMidOverlap.record(null, null, rawKey = "k")
            scrolledMidOverlap.record("C", "C")
            scrolledMidOverlap.endFrame()
            scrolledMidOverlap.record("K", "K", rawKey = "k", isOverlapRetry = true)
            scrolledMidOverlap.recordOverlapAnchor("C")
            scrolledMidOverlap.record("D", "D")
            scrolledMidOverlap.endFrame()
            assertEquals(0, scrolledMidOverlap.unresolvedCount)

            // A single decoded row Y between A and B resolves at most one of two adjacent prior unnamed failures X and Y,
            // leaving the still-missing row X unresolved.
            val singleSlotOneResolution = SkillScanRowTracker()
            singleSlotOneResolution.record("A", "A")
            singleSlotOneResolution.record(null, null, rawKey = "x")
            singleSlotOneResolution.record(null, null, rawKey = "y")
            singleSlotOneResolution.record("B", "B")
            singleSlotOneResolution.endFrame()
            singleSlotOneResolution.record("A", "A")
            singleSlotOneResolution.record("Y", "Y", rawKey = "y")
            singleSlotOneResolution.record("B", "B")
            singleSlotOneResolution.endFrame()
            assertEquals(1, singleSlotOneResolution.unresolvedCount)
            assertEquals(setOf(UnnamedRowSignature(1, "A", null)), singleSlotOneResolution.unresolvedUnnamedRows)
            assertTrue(singleSlotOneResolution.shouldRetryOverlap("x", null))
            assertFalse(singleSlotOneResolution.shouldRetryOverlap("y", "Y"))

            // Control: decoding both X and Y on the second frame resolves both unnamed failures.
            val bothAdjacentDecoded = SkillScanRowTracker()
            bothAdjacentDecoded.record("A", "A")
            bothAdjacentDecoded.record(null, null, rawKey = "x")
            bothAdjacentDecoded.record(null, null, rawKey = "y")
            bothAdjacentDecoded.record("B", "B")
            bothAdjacentDecoded.endFrame()
            bothAdjacentDecoded.record("A", "A")
            bothAdjacentDecoded.record("X", "X", rawKey = "x")
            bothAdjacentDecoded.record("Y", "Y", rawKey = "y")
            bothAdjacentDecoded.record("B", "B")
            bothAdjacentDecoded.endFrame()
            assertEquals(0, bothAdjacentDecoded.unresolvedCount)

            // Right-anchor resolution must also skip a slot already consumed by left-anchor resolution (no raw keys).
            val rightAnchorConsumed = SkillScanRowTracker()
            rightAnchorConsumed.record("A", "A")
            rightAnchorConsumed.record(null, null)
            rightAnchorConsumed.record("C", "C")
            rightAnchorConsumed.endFrame()
            rightAnchorConsumed.record("D", "D")
            rightAnchorConsumed.record(null, null)
            rightAnchorConsumed.record("B", "B")
            rightAnchorConsumed.endFrame()
            rightAnchorConsumed.record("A", "A")
            rightAnchorConsumed.record("M", "M")
            rightAnchorConsumed.record("B", "B")
            rightAnchorConsumed.endFrame()
            assertEquals(1, rightAnchorConsumed.unresolvedCount)

            // Replaying [A, Y, B] on a dropped swipe must not let Y resolve a second unread row x across frames.
            val crossFrameReplay = SkillScanRowTracker()
            crossFrameReplay.record("A", "A")
            crossFrameReplay.record(null, null, rawKey = "x")
            crossFrameReplay.record(null, null, rawKey = "y")
            crossFrameReplay.record("B", "B")
            crossFrameReplay.endFrame()
            crossFrameReplay.record("A", "A")
            crossFrameReplay.record("Y", "Y", rawKey = "y")
            crossFrameReplay.record("B", "B")
            crossFrameReplay.endFrame()
            assertEquals(1, crossFrameReplay.unresolvedCount)
            crossFrameReplay.record("A", "A")
            crossFrameReplay.record("Y", "Y", rawKey = "y")
            crossFrameReplay.record("B", "B")
            crossFrameReplay.endFrame()
            assertEquals(1, crossFrameReplay.unresolvedCount)
            assertEquals(setOf(UnnamedRowSignature(1, "A", null)), crossFrameReplay.unresolvedUnnamedRows)
            // Control: decoding the actually missing row X on a later frame still clears x.
            crossFrameReplay.record("A", "A")
            crossFrameReplay.record("X", "X", rawKey = "x")
            crossFrameReplay.record("Y", "Y", rawKey = "y")
            crossFrameReplay.record("B", "B")
            crossFrameReplay.endFrame()
            assertEquals(0, crossFrameReplay.unresolvedCount)

            // A row already decoded on an earlier frame that flakes unnamed on a replayed frame
            // must still resolve that flake when it decodes cleanly again.
            val replayFlakeWithRawKey = SkillScanRowTracker()
            replayFlakeWithRawKey.record("A", "A")
            replayFlakeWithRawKey.record("X", "X", rawKey = "x")
            replayFlakeWithRawKey.record("B", "B")
            replayFlakeWithRawKey.endFrame()
            replayFlakeWithRawKey.record("A", "A")
            replayFlakeWithRawKey.record(null, null, rawKey = "x")
            replayFlakeWithRawKey.record("B", "B")
            replayFlakeWithRawKey.endFrame()
            assertEquals(1, replayFlakeWithRawKey.unresolvedCount)
            replayFlakeWithRawKey.record("A", "A")
            replayFlakeWithRawKey.record("X", "X", rawKey = "x")
            replayFlakeWithRawKey.record("B", "B")
            replayFlakeWithRawKey.endFrame()
            assertEquals(0, replayFlakeWithRawKey.unresolvedCount)
            assertTrue(replayFlakeWithRawKey.unresolvedUnnamedRows.isEmpty())

            val replayFlakeWithoutRawKey = SkillScanRowTracker()
            replayFlakeWithoutRawKey.record("A", "A")
            replayFlakeWithoutRawKey.record("X", "X")
            replayFlakeWithoutRawKey.record("B", "B")
            replayFlakeWithoutRawKey.endFrame()
            replayFlakeWithoutRawKey.record("A", "A")
            replayFlakeWithoutRawKey.record(null, null)
            replayFlakeWithoutRawKey.record("B", "B")
            replayFlakeWithoutRawKey.endFrame()
            assertEquals(1, replayFlakeWithoutRawKey.unresolvedCount)
            replayFlakeWithoutRawKey.record("A", "A")
            replayFlakeWithoutRawKey.record("X", "X")
            replayFlakeWithoutRawKey.record("B", "B")
            replayFlakeWithoutRawKey.endFrame()
            assertEquals(0, replayFlakeWithoutRawKey.unresolvedCount)
            assertTrue(replayFlakeWithoutRawKey.unresolvedUnnamedRows.isEmpty())

            // Resolving a named failure Y in record() consumes Y so it cannot also clear adjacent unread x.
            val namedFailureConsumesSlot = SkillScanRowTracker()
            namedFailureConsumesSlot.record("A", "A")
            namedFailureConsumesSlot.record(null, null)
            namedFailureConsumesSlot.record("Y", null)
            namedFailureConsumesSlot.record("B", "B")
            namedFailureConsumesSlot.endFrame()
            assertEquals(2, namedFailureConsumesSlot.unresolvedCount)
            namedFailureConsumesSlot.record("A", "A")
            namedFailureConsumesSlot.record("Y", "Y")
            namedFailureConsumesSlot.record("B", "B")
            namedFailureConsumesSlot.endFrame()
            assertTrue(namedFailureConsumesSlot.unresolvedNamedTitles.isEmpty())
            assertEquals(1, namedFailureConsumesSlot.unresolvedCount)
            assertEquals(setOf(UnnamedRowSignature(1, "A", null)), namedFailureConsumesSlot.unresolvedUnnamedRows)

            // Obtained rows (whether resolving a named failure or already obtained) are also consumed and cannot clear unread x.
            val obtainedNamedConsumesSlot = SkillScanRowTracker()
            obtainedNamedConsumesSlot.record("A", "A")
            obtainedNamedConsumesSlot.record(null, null)
            obtainedNamedConsumesSlot.record("Y", null)
            obtainedNamedConsumesSlot.record("B", "B")
            obtainedNamedConsumesSlot.endFrame()
            obtainedNamedConsumesSlot.record("A", "A")
            obtainedNamedConsumesSlot.record("Y", null, isObtained = true)
            obtainedNamedConsumesSlot.record("B", "B")
            obtainedNamedConsumesSlot.endFrame()
            assertTrue(obtainedNamedConsumesSlot.unresolvedNamedTitles.isEmpty())
            assertEquals(1, obtainedNamedConsumesSlot.unresolvedCount)

            val obtainedRowConsumesSlot = SkillScanRowTracker()
            obtainedRowConsumesSlot.record("A", "A")
            obtainedRowConsumesSlot.record(null, null)
            obtainedRowConsumesSlot.record(null, null, isObtained = true)
            obtainedRowConsumesSlot.record("B", "B")
            obtainedRowConsumesSlot.endFrame()
            obtainedRowConsumesSlot.record("A", "A")
            obtainedRowConsumesSlot.record(null, null, isObtained = true)
            obtainedRowConsumesSlot.record("B", "B")
            obtainedRowConsumesSlot.endFrame()
            assertEquals(1, obtainedRowConsumesSlot.unresolvedCount)

            // A titled Obtained row stays consumed across frames even if it decodes normally on a later frame
            // while an adjacent unread row is missed (both plain replay and overlap-anchor shapes).
            val obtainedThenDecoded = SkillScanRowTracker()
            obtainedThenDecoded.record("A", "A")
            obtainedThenDecoded.record(null, null)
            obtainedThenDecoded.record("N", null, isObtained = true)
            obtainedThenDecoded.endFrame()
            assertEquals(1, obtainedThenDecoded.unresolvedCount)
            obtainedThenDecoded.record("A", "A")
            obtainedThenDecoded.record("N", "N")
            obtainedThenDecoded.endFrame()
            assertEquals(1, obtainedThenDecoded.unresolvedCount)

            val obtainedThenDecodedOverlap = SkillScanRowTracker()
            obtainedThenDecodedOverlap.record("A", "A")
            obtainedThenDecodedOverlap.record(null, null)
            obtainedThenDecodedOverlap.record("N", null, isObtained = true)
            obtainedThenDecodedOverlap.endFrame()
            assertEquals(1, obtainedThenDecodedOverlap.unresolvedCount)
            obtainedThenDecodedOverlap.recordOverlapAnchor("A")
            obtainedThenDecodedOverlap.record("N", "N")
            obtainedThenDecodedOverlap.record("C", "C")
            obtainedThenDecodedOverlap.endFrame()
            assertEquals(1, obtainedThenDecodedOverlap.unresolvedCount)

            // An unread row that reappears as Obtained on its own overlap retry resolves its own positional prior.
            val unreadReappearsAsObtained = SkillScanRowTracker()
            unreadReappearsAsObtained.record("A", "A")
            unreadReappearsAsObtained.record(null, null, rawKey = "Obtained Skill")
            unreadReappearsAsObtained.endFrame()
            assertEquals(1, unreadReappearsAsObtained.unresolvedCount)
            unreadReappearsAsObtained.record("Obtained Skill", null, isObtained = true, rawKey = "Obtained Skill", isOverlapRetry = true)
            unreadReappearsAsObtained.record("B", "B")
            unreadReappearsAsObtained.endFrame()
            assertEquals(0, unreadReappearsAsObtained.unresolvedCount)
            assertTrue(unreadReappearsAsObtained.unresolvedUnnamedRows.isEmpty())

            // Two-frame variant: unread across frame 1 and frame 2 overlap retry, then Obtained on frame 3 overlap retry.
            val unreadReappearsAsObtainedTwoFrame = SkillScanRowTracker()
            unreadReappearsAsObtainedTwoFrame.record("A", "A")
            unreadReappearsAsObtainedTwoFrame.record(null, null, rawKey = "blur")
            unreadReappearsAsObtainedTwoFrame.endFrame()
            assertEquals(1, unreadReappearsAsObtainedTwoFrame.unresolvedCount)
            unreadReappearsAsObtainedTwoFrame.recordOverlapAnchor("A")
            unreadReappearsAsObtainedTwoFrame.record(null, null, rawKey = "blur", isOverlapRetry = true)
            unreadReappearsAsObtainedTwoFrame.record("B", "B")
            unreadReappearsAsObtainedTwoFrame.endFrame()
            assertEquals(1, unreadReappearsAsObtainedTwoFrame.unresolvedCount)
            unreadReappearsAsObtainedTwoFrame.recordOverlapAnchor("A")
            unreadReappearsAsObtainedTwoFrame.record("Obtained Skill", null, isObtained = true, rawKey = "blur", isOverlapRetry = true)
            unreadReappearsAsObtainedTwoFrame.recordOverlapAnchor("B")
            unreadReappearsAsObtainedTwoFrame.endFrame()
            assertEquals(0, unreadReappearsAsObtainedTwoFrame.unresolvedCount)
            assertTrue(unreadReappearsAsObtainedTwoFrame.unresolvedUnnamedRows.isEmpty())

            // Two different rows with the same unreadable key, each alone in its own frame, have no neighbour
            // anchors; an Obtained overlap retry must not clear the anchorless singleton buyable failure.
            val obtainedSingletonDifferentRow = SkillScanRowTracker()
            obtainedSingletonDifferentRow.record(null, null, rawKey = "garbled")
            obtainedSingletonDifferentRow.endFrame()
            assertEquals(1, obtainedSingletonDifferentRow.unresolvedCount)
            obtainedSingletonDifferentRow.record(null, null, isObtained = true, rawKey = "garbled", isOverlapRetry = true)
            obtainedSingletonDifferentRow.endFrame()
            assertEquals(1, obtainedSingletonDifferentRow.unresolvedCount)

            val obtainedSingletonTitled = SkillScanRowTracker()
            obtainedSingletonTitled.record(null, null, rawKey = "Garbled")
            obtainedSingletonTitled.endFrame()
            obtainedSingletonTitled.record("Garbled", null, isObtained = true, rawKey = "Garbled", isOverlapRetry = true)
            obtainedSingletonTitled.endFrame()
            assertEquals(1, obtainedSingletonTitled.unresolvedCount)

            // A failure first seen with the Skill Up button is buyable; an undecoded Obtained retry
            // (decodedName = null, isObtained = true) must not clear it, whether unnamed, merged, or named.
            val buyableUnnamedThenObtained = SkillScanRowTracker()
            buyableUnnamedThenObtained.record("A", "A")
            buyableUnnamedThenObtained.record(null, null, rawKey = "Obtained Skill", hasSkillUp = true)
            buyableUnnamedThenObtained.endFrame()
            assertEquals(1, buyableUnnamedThenObtained.unresolvedCount)
            buyableUnnamedThenObtained.record("Obtained Skill", null, isObtained = true, rawKey = "Obtained Skill", isOverlapRetry = true)
            buyableUnnamedThenObtained.record("B", "B")
            buyableUnnamedThenObtained.endFrame()
            assertEquals(1, buyableUnnamedThenObtained.unresolvedCount)

            val buyableTwoFrameThenObtained = SkillScanRowTracker()
            buyableTwoFrameThenObtained.record("A", "A")
            buyableTwoFrameThenObtained.record(null, null, rawKey = "blur", hasSkillUp = true)
            buyableTwoFrameThenObtained.endFrame()
            buyableTwoFrameThenObtained.recordOverlapAnchor("A")
            buyableTwoFrameThenObtained.record(null, null, rawKey = "blur", isOverlapRetry = true, hasSkillUp = false)
            buyableTwoFrameThenObtained.record("B", "B")
            buyableTwoFrameThenObtained.endFrame()
            buyableTwoFrameThenObtained.recordOverlapAnchor("A")
            buyableTwoFrameThenObtained.record("Obtained Skill", null, isObtained = true, rawKey = "blur", isOverlapRetry = true)
            buyableTwoFrameThenObtained.recordOverlapAnchor("B")
            buyableTwoFrameThenObtained.endFrame()
            assertEquals(1, buyableTwoFrameThenObtained.unresolvedCount)

            val buyableNamedThenObtained = SkillScanRowTracker()
            buyableNamedThenObtained.record("A", "A")
            buyableNamedThenObtained.record("Target Skill", null, rawKey = "Target Skill", hasSkillUp = true)
            buyableNamedThenObtained.endFrame()
            assertEquals(1, buyableNamedThenObtained.unresolvedCount)
            buyableNamedThenObtained.record("Target Skill", null, isObtained = true, rawKey = "Target Skill", isOverlapRetry = true)
            buyableNamedThenObtained.record("B", "B")
            buyableNamedThenObtained.endFrame()
            assertEquals(1, buyableNamedThenObtained.unresolvedCount)
            assertEquals(setOf("Target Skill"), buyableNamedThenObtained.unresolvedNamedTitles)

            // Merging an overlap retry into a prior unnamed failure keeps the newest non-null anchors
            // so an interior row reports its real neighbour instead of top/bottom.
            val mergedRightAnchor = SkillScanRowTracker()
            mergedRightAnchor.record("A", "A")
            mergedRightAnchor.record("B", "B")
            mergedRightAnchor.record(null, null, rawKey = "blur")
            mergedRightAnchor.endFrame()
            assertEquals(UnnamedRowSignature(2, "B", null), mergedRightAnchor.waiverCandidateUnnamedRow(ScanTermination.COMPLETE))
            mergedRightAnchor.recordOverlapAnchor("B")
            mergedRightAnchor.record(null, null, rawKey = "blur", isOverlapRetry = true)
            mergedRightAnchor.record("C", "C")
            mergedRightAnchor.endFrame()
            val interiorCandidate = mergedRightAnchor.waiverCandidateUnnamedRow(ScanTermination.COMPLETE)
            assertEquals(UnnamedRowSignature(2, "B", "C"), interiorCandidate)
            val rightAnchorLog = formatWaiverCandidateLog(interiorCandidate!!, waived = false)
            assertTrue(rightAnchorLog.contains("left=B, right=C"), "Expected left=B, right=C in log, got: $rightAnchorLog")
            assertFalse(rightAnchorLog.contains("right=bottom"), "Interior row must not log right=bottom: $rightAnchorLog")

            val mergedLeftAnchor = SkillScanRowTracker()
            mergedLeftAnchor.record(null, null, rawKey = "first")
            mergedLeftAnchor.record(null, null, rawKey = "blur")
            mergedLeftAnchor.record("B", "B")
            mergedLeftAnchor.endFrame()
            mergedLeftAnchor.record("First", "First", rawKey = "first", isOverlapRetry = true)
            mergedLeftAnchor.record(null, null, rawKey = "blur", isOverlapRetry = true)
            mergedLeftAnchor.recordOverlapAnchor("B")
            mergedLeftAnchor.endFrame()
            assertEquals(UnnamedRowSignature(1, "First", "B"), mergedLeftAnchor.waiverCandidateUnnamedRow(ScanTermination.COMPLETE))
        }

        @Test
        fun `obtained overlap retry already counted by key, title, or named failure cannot also clear an unnamed failure`() {
            val obtainedReusedRawKey = SkillScanRowTracker()
            obtainedReusedRawKey.record("X", "X", rawKey = "dup")
            obtainedReusedRawKey.endFrame()
            obtainedReusedRawKey.record("A", "A")
            obtainedReusedRawKey.record(null, null, rawKey = "dup")
            obtainedReusedRawKey.endFrame()
            obtainedReusedRawKey.recordOverlapAnchor("A")
            obtainedReusedRawKey.record(null, null, isObtained = true, rawKey = "dup", isOverlapRetry = true)
            obtainedReusedRawKey.endFrame()
            assertEquals(1, obtainedReusedRawKey.unresolvedCount)

            val obtainedReusedDecodedTitle = SkillScanRowTracker()
            obtainedReusedDecodedTitle.record("S", "S", rawKey = "S")
            obtainedReusedDecodedTitle.endFrame()
            obtainedReusedDecodedTitle.record("A", "A")
            obtainedReusedDecodedTitle.record(null, null, rawKey = "blur")
            obtainedReusedDecodedTitle.endFrame()
            obtainedReusedDecodedTitle.recordOverlapAnchor("A")
            obtainedReusedDecodedTitle.record("S", null, isObtained = true, rawKey = "blur", isOverlapRetry = true)
            obtainedReusedDecodedTitle.endFrame()
            assertEquals(1, obtainedReusedDecodedTitle.unresolvedCount)

            val obtainedResolvesNamedNotUnnamed = SkillScanRowTracker()
            obtainedResolvesNamedNotUnnamed.record("N", null, rawKey = "rawN")
            obtainedResolvesNamedNotUnnamed.record("A", "A")
            obtainedResolvesNamedNotUnnamed.record(null, null, rawKey = "rawN")
            obtainedResolvesNamedNotUnnamed.endFrame()
            assertEquals(2, obtainedResolvesNamedNotUnnamed.unresolvedCount)
            obtainedResolvesNamedNotUnnamed.recordOverlapAnchor("A")
            obtainedResolvesNamedNotUnnamed.record("N", null, isObtained = true, rawKey = "rawN", isOverlapRetry = true)
            obtainedResolvesNamedNotUnnamed.endFrame()
            assertTrue(obtainedResolvesNamedNotUnnamed.unresolvedNamedTitles.isEmpty())
            assertEquals(1, obtainedResolvesNamedNotUnnamed.unresolvedCount)
        }

        @Test
        fun `obtained overlap retry cannot fall back to general anchor matching outside its own overlap slot`() {
            val obtainedCannotUseAnchorFallback = SkillScanRowTracker()
            obtainedCannotUseAnchorFallback.record("A", "A")
            obtainedCannotUseAnchorFallback.record(null, null, rawKey = "k")
            obtainedCannotUseAnchorFallback.record("B", "B")
            obtainedCannotUseAnchorFallback.endFrame()
            obtainedCannotUseAnchorFallback.record("X", "X")
            obtainedCannotUseAnchorFallback.record("Y", "Y")
            obtainedCannotUseAnchorFallback.endFrame()
            obtainedCannotUseAnchorFallback.recordOverlapAnchor("A")
            obtainedCannotUseAnchorFallback.record(null, null, isObtained = true, rawKey = "k", isOverlapRetry = true)
            obtainedCannotUseAnchorFallback.record("B", "B")
            obtainedCannotUseAnchorFallback.endFrame()
            assertEquals(1, obtainedCannotUseAnchorFallback.unresolvedCount)

            val obtainedNonOverlapSlotCannotUseFallback = SkillScanRowTracker()
            obtainedNonOverlapSlotCannotUseFallback.record("A", "A")
            obtainedNonOverlapSlotCannotUseFallback.record(null, null, rawKey = "k")
            obtainedNonOverlapSlotCannotUseFallback.record("B", "B")
            obtainedNonOverlapSlotCannotUseFallback.endFrame()
            obtainedNonOverlapSlotCannotUseFallback.record("A", "A")
            obtainedNonOverlapSlotCannotUseFallback.record(null, null, isObtained = true, rawKey = "k", isOverlapRetry = true)
            obtainedNonOverlapSlotCannotUseFallback.record("B", "B")
            obtainedNonOverlapSlotCannotUseFallback.endFrame()
            assertEquals(1, obtainedNonOverlapSlotCannotUseFallback.unresolvedCount)
        }

        @Test
        fun `renamed Twin Turbo skill resolves under both old and new titles in skill lookup and overlap matching`() {
            val currentDbKeys = setOf("1000% Output!", "Turbo BLAST!", "Professor of Curvature")
            val neverFuzzy: (String, List<String>) -> String? = { _, _ -> null }

            // Exact and normalized lookup resolves both old and new titles to the loaded key.
            assertEquals("1000% Output!", resolveSkillNameInTable("1000% Output!", currentDbKeys, fuzzySearch = false, neverFuzzy))
            assertEquals("1000% Output!", resolveSkillNameInTable("10000000% OUTPUT!", currentDbKeys, fuzzySearch = false, neverFuzzy))
            assertEquals("1000% Output!", resolveSkillNameInTable("10000000% OUTPUT", currentDbKeys, fuzzySearch = false, neverFuzzy))

            // Fuzzy lookup includes the renamed alias as a candidate and maps a noisy match back to the loaded key.
            var seenChoices: List<String> = emptyList()
            val fuzzyHit =
                resolveSkillNameInTable("l0000000% 0UTPUT!", currentDbKeys, fuzzySearch = true) { _, choices ->
                    seenChoices = choices
                    choices.firstOrNull { it == "10000000% OUTPUT!" }
                }
            assertTrue("10000000% OUTPUT!" in seenChoices, "Fuzzy choices must include the renamed alias")
            assertEquals("1000% Output!", fuzzyHit)

            // Bidirectional: once future data loads the renamed title, both titles resolve to it.
            val futureDbKeys = setOf("10000000% OUTPUT!", "Turbo BLAST!")
            assertEquals("10000000% OUTPUT!", resolveSkillNameInTable("10000000% OUTPUT!", futureDbKeys, fuzzySearch = false, neverFuzzy))
            assertEquals("10000000% OUTPUT!", resolveSkillNameInTable("1000% Output!", futureDbKeys, fuzzySearch = false, neverFuzzy))

            // SkillScanRowTracker title-vs-rawKey overlap matching accepts the renamed OCR key against the loaded canonical title.
            val tracker = SkillScanRowTracker()
            tracker.record("A", "A")
            tracker.record(null, null, rawKey = "10000000% OUTPUT!")
            tracker.endFrame()
            assertEquals(1, tracker.unresolvedCount)
            tracker.record("1000% Output!", null, isObtained = true, rawKey = "10000000% OUTPUT!", isOverlapRetry = true)
            tracker.record("B", "B")
            tracker.endFrame()
            assertEquals(0, tracker.unresolvedCount)
        }

        @Test
        fun `obtained rows are ignored and first-frame or overlap failures clear on later frames`() {
            // (a) Obtained pill row failing to decode is ignored immediately and logged once.
            val history = SkillScanUnnamedHistory()
            val obtainedTracker = SkillScanRowTracker()
            obtainedTracker.record(cachedTitle = null, decodedName = null, isObtained = true)
            obtainedTracker.record("Professor of Curvature", "Professor of Curvature")
            obtainedTracker.endFrame()
            assertEquals(setOf(0), obtainedTracker.ignoredObtainedPositions)
            assertEquals(0, obtainedTracker.effectiveUnresolvedCount(ScanTermination.COMPLETE))
            assertTrue(isSkillScanComplete(ScanTermination.COMPLETE, obtainedTracker.effectiveUnresolvedCount(ScanTermination.COMPLETE)))
            assertTrue(history.shouldLogObtainedPosition(0))
            assertFalse(history.shouldLogObtainedPosition(0))

            // (b) First-frame clipped named failure with raw-vs-canonical glyph difference clears on Frame 1 overlap retry.
            val glyphRetry = SkillScanRowTracker()
            glyphRetry.record("Professor of Curvature", "Professor of Curvature")
            glyphRetry.record("Victoria por plancha ☆", null, rawKey = "Victoria por plancha")
            glyphRetry.endFrame()
            assertTrue(glyphRetry.shouldRetryOverlap(rawKey = "Victoria por plancha", canonicalName = "Victoria por plancha ☆"))
            glyphRetry.record("Victoria por plancha ☆", "Victoria por plancha ☆", rawKey = "Victoria por plancha", isOverlapRetry = true)
            glyphRetry.endFrame()
            assertEquals(0, glyphRetry.unresolvedCount)

            // (c) First-frame unnamed failure at viewport bottom clears when Frame 1 shows its left neighbor followed by a decoded row.
            val bottomClip = SkillScanRowTracker()
            bottomClip.record("A", "A")
            bottomClip.record("B", "B")
            bottomClip.record("C", "C")
            bottomClip.record(null, null)
            bottomClip.endFrame()
            assertEquals(1, bottomClip.unresolvedCount)
            bottomClip.recordOverlapAnchor("C")
            bottomClip.record("D", "D")
            bottomClip.record("E", "E")
            bottomClip.endFrame()
            assertEquals(0, bottomClip.unresolvedCount)
            assertTrue(isSkillScanComplete(ScanTermination.COMPLETE, bottomClip.effectiveUnresolvedCount(ScanTermination.COMPLETE)))

            // (d) First-frame unnamed failure at row 0 clears if a subsequent frame reads it cleanly before its right neighbor.
            val topRecover = SkillScanRowTracker()
            topRecover.record(null, null)
            topRecover.record("B", "B")
            topRecover.record("C", "C")
            topRecover.endFrame()
            assertEquals(1, topRecover.unresolvedCount)
            topRecover.record("A", "A")
            topRecover.record("B", "B")
            topRecover.record("C", "C")
            topRecover.endFrame()
            assertEquals(0, topRecover.unresolvedCount)

            // (e) Dropped swipe repeating unnamed row 0 deduplicates to a single failure at position 0.
            val droppedSwipe = SkillScanRowTracker()
            droppedSwipe.record(null, null)
            droppedSwipe.record("B", "B")
            droppedSwipe.record("C", "C")
            droppedSwipe.endFrame()
            droppedSwipe.record(null, null)
            droppedSwipe.record("B", "B")
            droppedSwipe.record("C", "C")
            droppedSwipe.endFrame()
            assertEquals(setOf(0), droppedSwipe.unresolvedUnnamedPositions)
            assertEquals(1, droppedSwipe.unresolvedCount)

            // (f) Negative guards: different unnamed position, extra unnamed failure, zero decoded rows, or partial scan stay incomplete.
            val shiftHistory = SkillScanUnnamedHistory()
            shiftHistory.recordCompleteScan(decodedCount = 3, unnamedRows = setOf(UnnamedRowSignature(0, leftAnchor = null, rightAnchor = "A")))
            val shifted = SkillScanRowTracker()
            shifted.record("A", "A")
            shifted.record(null, null)
            shifted.endFrame()
            assertEquals(setOf(1), shifted.unresolvedUnnamedPositions)
            assertEquals(1, shifted.effectiveUnresolvedCount(ScanTermination.COMPLETE, shiftHistory.priorConsistentUnnamedRows))

            val partialOnly = SkillScanRowTracker()
            partialOnly.record(null, null)
            partialOnly.record("A", "A")
            partialOnly.endFrame()
            assertEquals(1, partialOnly.effectiveUnresolvedCount(ScanTermination.TIMED_OUT_PARTIAL, shiftHistory.priorConsistentUnnamedRows))

            val zeroDecoded = SkillScanRowTracker()
            zeroDecoded.record(null, null)
            zeroDecoded.endFrame()
            assertEquals(1, zeroDecoded.effectiveUnresolvedCount(ScanTermination.COMPLETE, shiftHistory.priorConsistentUnnamedRows))

            // (g) In-place upgrade / negative-twin pre-upgrade canonical name clears prior failedNames and resolves overlap anchors.
            val upgradeRetry = SkillScanRowTracker()
            upgradeRetry.record("Corner Adept ○", null, rawKey = "Corner Adept O")
            upgradeRetry.endFrame()
            assertTrue(upgradeRetry.shouldRetryOverlap("Corner Adept O", "Corner Adept ○"))
            upgradeRetry.record("Corner Adept ○", "Corner Adept ◎", rawKey = "Corner Adept O", isOverlapRetry = true)
            upgradeRetry.record(null, null)
            upgradeRetry.endFrame()
            assertEquals(0, upgradeRetry.unresolvedNamedTitles.size)
            assertEquals(1, upgradeRetry.unresolvedCount)
            upgradeRetry.recordOverlapAnchor("Corner Adept ○", rawKey = "Corner Adept O")
            upgradeRetry.record("Swinging Maestro", "Swinging Maestro")
            upgradeRetry.endFrame()
            assertEquals(0, upgradeRetry.unresolvedCount)

            // (h) Repeated obtained row on a dropped swipe does not shift subsequent unnamed list positions.
            val obtainedRepeat = SkillScanRowTracker()
            obtainedRepeat.record("Right-Handed ○", null, isObtained = true, rawKey = "Right-Handed ○")
            obtainedRepeat.record("Professor of Curvature", "Professor of Curvature")
            obtainedRepeat.endFrame()
            obtainedRepeat.record("Right-Handed ○", null, isObtained = true, rawKey = "Right-Handed ○")
            obtainedRepeat.record("Professor of Curvature", "Professor of Curvature")
            obtainedRepeat.record(null, null)
            obtainedRepeat.endFrame()
            assertEquals(setOf(0), obtainedRepeat.ignoredObtainedPositions)
            assertEquals(setOf(2), obtainedRepeat.unresolvedUnnamedPositions)

            // (i) Right-anchor recovery of row 0 preserves the list position of an unrelated prior unnamed failure below it.
            val rightRecovery = SkillScanRowTracker()
            rightRecovery.record(null, null)
            rightRecovery.record("B", "B")
            rightRecovery.record("C", "C")
            rightRecovery.record(null, null)
            rightRecovery.endFrame()
            assertEquals(setOf(0, 3), rightRecovery.unresolvedUnnamedPositions)
            rightRecovery.record("A", "A")
            rightRecovery.record("B", "B")
            rightRecovery.record("C", "C")
            rightRecovery.record(null, null)
            rightRecovery.endFrame()
            assertEquals(setOf(3), rightRecovery.unresolvedUnnamedPositions)

            // (j) Overlap retry upgrading an unnamed failure with a noisy rawKey to a named failure clears the unnamed record.
            val unnamedToNamed = SkillScanRowTracker()
            unnamedToNamed.record(null, null, rawKey = "noisy_key")
            unnamedToNamed.endFrame()
            assertTrue(unnamedToNamed.shouldRetryOverlap("noisy_key", null))
            unnamedToNamed.record("Professor of Curvature", null, rawKey = "noisy_key", isOverlapRetry = true)
            unnamedToNamed.endFrame()
            assertTrue(unnamedToNamed.unresolvedUnnamedPositions.isEmpty())
            assertEquals(setOf("Professor of Curvature"), unnamedToNamed.unresolvedNamedTitles)
            unnamedToNamed.record("Professor of Curvature", "Professor of Curvature", rawKey = "Professor of Curvature", isOverlapRetry = true)
            unnamedToNamed.endFrame()
            assertEquals(0, unnamedToNamed.unresolvedCount)
        }

        @Test
        fun `live Optimize Skills strategy filters via matchesPreference and screenPrice`() {
            var dir: java.io.File? = java.io.File(System.getProperty("user.dir") ?: ".").absoluteFile
            val rel = "android/app/src/main/java/com/steve1316/uma_android_automation/bot/SkillPlan.kt"
            while (dir != null && !java.io.File(dir, rel).isFile) dir = dir.parentFile
            val src: String = java.io.File(dir ?: throw AssertionError("$rel not found"), rel).readText().replace("\r\n", "\n")
            val start: Int = src.indexOf("private fun getSkillsToBuyOptimizeSkillsStrategy(")
            assertTrue(start >= 0)
            val body: String = src.substring(start, src.indexOf("\n    }", start))
            assertTrue(body.contains("matchesPreference("))
            assertTrue(body.contains("entry.screenPrice <= remainingSkillPoints"))
            assertFalse(body.contains("getAptitudeIndependentSkills("))
        }

        @Test
        fun `common and greedy pickers exclude deadTapSkills`() {
            var dir: java.io.File? = java.io.File(System.getProperty("user.dir") ?: ".").absoluteFile
            val rel = "android/app/src/main/java/com/steve1316/uma_android_automation/bot/SkillPlan.kt"
            while (dir != null && !java.io.File(dir, rel).isFile) dir = dir.parentFile
            val src: String = java.io.File(dir ?: throw AssertionError("$rel not found"), rel).readText().replace("\r\n", "\n")

            fun bodyOf(signature: String): String {
                val start: Int = src.indexOf(signature)
                assertTrue(start >= 0, "missing $signature")
                return src.substring(start, src.indexOf("\n    }", start))
            }

            assertTrue(bodyOf("private fun getNegativeSkills(").contains("name !in skillList.deadTapSkills"))
            assertTrue(bodyOf("private fun getInheritedUniqueSkills(").contains("name !in skillList.deadTapSkills"))
            val userPlanned = bodyOf("private fun getUserPlannedSkills(")
            assertTrue(userPlanned.contains("name in skillList.deadTapSkills"))
            assertTrue(userPlanned.contains("availableEntry.name in skillList.deadTapSkills"))
            assertTrue(userPlanned.contains("unacquired.any { it.name in skillList.deadTapSkills }"))
            assertTrue(bodyOf("private fun getSkillsToBuyOptimizeSkillsStrategy(").contains("entry.name !in skillList.deadTapSkills"))
            assertTrue(bodyOf("private fun getSkillsToBuyOptimizeRankStrategy(").contains("it.name !in skillList.deadTapSkills"))
            val onDetected = bodyOf("private fun onSkillListEntryDetected(")
            assertTrue(onDetected.contains("for (name in namesBoughtOnInPlaceRow(entry, skillsToBuy, skillList.deadTapSkills)) {"))
            assertTrue(onDetected.contains("recordVerifiedBuy(skillList.buySkill(name, point) ?: break)"))
        }
    }

    // //////////////////////////////////////////////////////////////////////////////////////////////////
    // //////////////////////////////////////////////////////////////////////////////////////////////////
    // Skip ◎ upgrades toggle

    @Nested
    @DisplayName("skip double-circle upgrades")
    inner class SkipDoubleCircleTests {
        @Test
        fun `isDoubleCircleUpgrade detects the marker and ignores other forms`() {
            assertTrue(isDoubleCircleUpgrade("Hanshin Racecourse ◎"))
            assertTrue(isDoubleCircleUpgrade("Corner Recovery ◎ "))
            assertFalse(isDoubleCircleUpgrade("Hanshin Racecourse ○"))
            assertFalse(isDoubleCircleUpgrade("Swinging Maestro"))
        }

        @Test
        fun `OPTIMIZE_KNAPSACK with toggle on excludes the ◎ upgrade and keeps the ○ form`() {
            val settings =
                SkillPlanSettings(
                    bIsEnabled = true,
                    strategy = SpendingStrategy.OPTIMIZE_KNAPSACK,
                    bEnableBuyInheritedUniqueSkills = false,
                    bEnableBuyNegativeSkills = false,
                    skillNames = emptyList(),
                )
            // The ◎ has the better raw ratio, so without the toggle the DP would prefer it.
            val candidates =
                listOf(
                    SkillCandidate("Corner Recovery ○", price = 100, evaluationPoints = 120), // 1.2
                    SkillCandidate("Corner Recovery ◎", price = 150, evaluationPoints = 220), // 1.47
                    SkillCandidate("Straightaway Acceleration", price = 80, evaluationPoints = 90),
                )

            val withUpgrade = calculateSkillPurchases(candidates, 1000, settings, skipDoubleCircle = false)
            assertTrue(withUpgrade.any { it.first == "Corner Recovery ◎" }, "Without the toggle the DP should be free to buy the ◎.")

            val withoutUpgrade = calculateSkillPurchases(candidates, 1000, settings, skipDoubleCircle = true)
            assertTrue(withoutUpgrade.none { it.first == "Corner Recovery ◎" }, "Toggle on must drop the ◎ from the knapsack candidate set.")
            assertTrue(withoutUpgrade.any { it.first == "Corner Recovery ○" }, "The ○ form should still be bought.")
            assertTrue(withoutUpgrade.any { it.first == "Straightaway Acceleration" })
        }

        @Test
        fun `OPTIMIZE_RANK with toggle on excludes the ◎ upgrade`() {
            val settings =
                SkillPlanSettings(
                    bIsEnabled = true,
                    strategy = SpendingStrategy.OPTIMIZE_RANK,
                    bEnableBuyInheritedUniqueSkills = false,
                    bEnableBuyNegativeSkills = false,
                    skillNames = emptyList(),
                )
            val candidates =
                listOf(
                    SkillCandidate("Standard Distance ○", price = 60, evaluationPoints = 70),
                    SkillCandidate("Standard Distance ◎", price = 120, evaluationPoints = 160),
                )

            val result = calculateSkillPurchases(candidates, 1000, settings, skipDoubleCircle = true)
            assertTrue(result.none { it.first == "Standard Distance ◎" })
            assertTrue(result.any { it.first == "Standard Distance ○" })
        }
    }

    // =========================================================================
    // Planned-only shaping (2B-1): allowStrategyTail = false
    // =========================================================================

    @Nested
    @DisplayName("planned-only shaping (allowStrategyTail = false)")
    inner class PlannedOnlyTests {
        private fun plannedOnlySettings(
            strategy: SpendingStrategy = SpendingStrategy.OPTIMIZE_RANK,
            inherited: Boolean = false,
            negatives: Boolean = false,
            planned: List<String> = emptyList(),
        ) = SkillPlanSettings(
            bIsEnabled = true,
            strategy = strategy,
            bEnableBuyInheritedUniqueSkills = inherited,
            bEnableBuyNegativeSkills = negatives,
            skillNames = planned,
        )

        @Test
        fun `planned skills are bought and the tail candidate is excluded`() {
            val candidates =
                listOf(
                    SkillCandidate("Hydrate", price = 180, evaluationPoints = 120, isUserPlanned = true),
                    // A cheap, high-ratio filler the greedy tail would take first if it ran.
                    SkillCandidate("Triple 7s", price = 100, evaluationPoints = 300),
                )
            val result = calculateSkillPurchases(candidates, 1000, plannedOnlySettings(planned = listOf("Hydrate")), allowStrategyTail = false)
            assertEquals(listOf("Hydrate" to 180), result)
        }

        @Test
        fun `unplanned green and recovery flavored candidates stay unbought with budget to spare`() {
            val candidates =
                listOf(
                    SkillCandidate("Corner Recovery ○", price = 170, evaluationPoints = 100),
                    SkillCandidate("Right-Handed ○", price = 90, evaluationPoints = 80),
                    SkillCandidate("Professor of Curvature", price = 200, evaluationPoints = 160, isUserPlanned = true),
                )
            val result = calculateSkillPurchases(candidates, 2000, plannedOnlySettings(planned = listOf("Professor of Curvature")), allowStrategyTail = false)
            assertEquals(listOf("Professor of Curvature" to 200), result)
        }

        @Test
        fun `planned recovery is bought like any planned skill`() {
            val candidates = listOf(SkillCandidate("Swinging Maestro", price = 142, evaluationPoints = 130, isUserPlanned = true))
            val result = calculateSkillPurchases(candidates, 500, plannedOnlySettings(planned = listOf("Swinging Maestro")), allowStrategyTail = false)
            assertEquals(listOf("Swinging Maestro" to 142), result)
        }

        @Test
        fun `inherited uniques and negatives keep their existing toggles`() {
            val candidates =
                listOf(
                    SkillCandidate("Pure Heart", price = 200, evaluationPoints = 180, isInheritedUnique = true),
                    SkillCandidate("Corner Recovery ×", price = 100, evaluationPoints = 40, isNegative = true),
                )
            val on = calculateSkillPurchases(candidates, 1000, plannedOnlySettings(inherited = true, negatives = true), allowStrategyTail = false)
            assertEquals(setOf("Pure Heart", "Corner Recovery ×"), on.map { it.first }.toSet())
            val off = calculateSkillPurchases(candidates, 1000, plannedOnlySettings(), allowStrategyTail = false)
            assertTrue(off.isEmpty())
        }

        @Test
        fun `an empty plan with both toggles off buys nothing and leaves the whole budget unspent`() {
            val candidates =
                listOf(
                    SkillCandidate("Filler A", price = 100, evaluationPoints = 90),
                    SkillCandidate("Filler B", price = 120, evaluationPoints = 200),
                )
            val result = calculateSkillPurchases(candidates, 999, plannedOnlySettings(), allowStrategyTail = false)
            assertTrue(result.isEmpty())
        }

        @Test
        fun `the knapsack strategy tail is skipped too`() {
            val candidates =
                listOf(
                    SkillCandidate("Planned Pick", price = 150, evaluationPoints = 90, isUserPlanned = true),
                    SkillCandidate("DP Favorite", price = 100, evaluationPoints = 400),
                )
            val result =
                calculateSkillPurchases(
                    candidates,
                    1000,
                    plannedOnlySettings(strategy = SpendingStrategy.OPTIMIZE_KNAPSACK, planned = listOf("Planned Pick")),
                    allowStrategyTail = false,
                )
            assertEquals(listOf("Planned Pick" to 150), result)
        }

        @Test
        fun `no duplicate purchase when a planned skill would also tempt the tail`() {
            val candidates = listOf(SkillCandidate("Hydrate", price = 180, evaluationPoints = 500, isUserPlanned = true))
            val result = calculateSkillPurchases(candidates, 1000, plannedOnlySettings(planned = listOf("Hydrate")), allowStrategyTail = false)
            assertEquals(1, result.size)
        }

        @Test
        fun `the default keeps the tail exactly as before`() {
            val candidates =
                listOf(
                    SkillCandidate("Planned Pick", price = 150, evaluationPoints = 90, isUserPlanned = true),
                    SkillCandidate("Tail Pick", price = 100, evaluationPoints = 400),
                )
            val allowed = calculateSkillPurchases(candidates, 1000, plannedOnlySettings(planned = listOf("Planned Pick")))
            assertEquals(setOf("Planned Pick", "Tail Pick"), allowed.map { it.first }.toSet())
        }
    }

    // =========================================================================
    // Recovery injection (2B-2): candidate predicate + deterministic picker
    // =========================================================================

    @Nested
    @DisplayName("recovery injection candidates (2B-2)")
    inner class RecoveryInjectionTests {
        // Real bundled-data fixtures: ids, icons, and condition strings are verbatim from
        // skills.json, so the axes derive through the REAL Conditions parser.
        private fun data(id: Int, name: String, iconId: Int, condition: String, inherited: Boolean = false) =
            SkillData(
                id = id,
                name = name,
                description = "",
                iconId = iconId,
                cost = 160,
                evalPt = 100,
                condition = condition,
                precondition = "",
                bIsInheritedUnique = inherited,
                communityTier = null,
                upgrade = null,
                downgrade = null,
            )

        private val deepBreaths = data(200742, "Deep Breaths", 20021, "distance_type==4&phase_random==1")
        private val cooldown = data(200741, "Cooldown", 20022, "distance_type==4&phase_random==1")
        private val hydrate = data(201352, "Hydrate", 20021, "running_style==2&phase_random==1")
        private val beStill = data(201692, "Be Still", 20021, "running_style==3&phase_laterhalf_random==0&order_rate>=40")
        private val cornerRecovery = data(200352, "Corner Recovery ○", 20021, "corner_random==1@corner_random==2@corner_random==3@corner_random==4")
        private val swingingMaestro = data(200351, "Swinging Maestro", 20022, "corner_random==1@corner_random==2@corner_random==3@corner_random==4")
        private val straightawayRecovery = data(200382, "Straightaway Recovery", 20021, "phase==1&corner==0")
        private val breathOfFreshAir = data(200381, "Breath of Fresh Air", 20022, "phase==1&corner==0")
        private val triple7s = data(201571, "Triple 7s", 20021, "remain_distance<=778&remain_distance>=776")
        private val shakeItOut = data(201621, "Shake It Out", 20021, "activate_count_end_after>=3")
        private val clearHeart = data(10451, "Clear Heart", 20021, "phase_random==1&order>=2&order_rate<=40", inherited = true)
        private val cornerRecoveryX = data(200353, "Corner Recovery ×", 20024, "corner_random==1@corner_random==2")
        private val familiarGround = data(202002, "Familiar Ground", 20021, "ground_type==2&phase_random==1&order_rate>=50")
        private val paceChaserSavvy = data(201532, "Pace Chaser Savvy ○", 20011, "distance_rate>=50&order_rate<=60")

        // The validation career's axes: Long / Late Surger / Turf.
        private fun candidateUnderLongLate(skill: SkillData): Boolean =
            isRecoveryInjectionCandidate(skill, TrackDistance.LONG, RunningStyle.LATE_SURGER, TrackSurface.TURF)

        @Test
        fun `distance and style compatible recoveries are candidates`() {
            assertTrue(candidateUnderLongLate(deepBreaths), "white with a matching Long axis")
            assertTrue(candidateUnderLongLate(cooldown), "gold with a matching Long axis")
            assertTrue(candidateUnderLongLate(beStill), "white with the matching Late style axis")
        }

        @Test
        fun `all four allow-listed general recoveries are candidates`() {
            for (skill in listOf(cornerRecovery, swingingMaestro, straightawayRecovery, breathOfFreshAir)) {
                assertTrue(candidateUnderLongLate(skill), skill.name)
            }
        }

        @Test
        fun `axis-incompatible recoveries are excluded`() {
            assertFalse(candidateUnderLongLate(hydrate), "Pace-style recovery under a Late preference")
            assertFalse(candidateUnderLongLate(familiarGround), "Dirt recovery under a Turf preference")
        }

        @Test
        fun `axis-free condition traps are excluded`() {
            assertFalse(candidateUnderLongLate(triple7s))
            assertFalse(candidateUnderLongLate(shakeItOut))
        }

        @Test
        fun `inherited uniques, debuffs, and non-recoveries are never candidates`() {
            assertFalse(candidateUnderLongLate(clearHeart), "inherited unique recovery satisfies ownership but is never injected")
            assertFalse(candidateUnderLongLate(cornerRecoveryX), "20024 debuff family")
            assertFalse(candidateUnderLongLate(paceChaserSavvy), "non-recovery icon")
        }

        @Test
        fun `classification still counts inherited uniques for ownership`() {
            assertEquals(RecoveryClass.WHITE, recoveryClassOf(clearHeart.iconId))
        }

        @Test
        fun `picker prefers white over gold, then price, then id`() {
            val white170 = RecoveryCandidate("Corner Recovery ○", RecoveryClass.WHITE, 170, 200352)
            val white160 = RecoveryCandidate("Deep Breaths", RecoveryClass.WHITE, 160, 200742)
            val gold100 = RecoveryCandidate("Cooldown", RecoveryClass.GOLD, 100, 200741)
            assertEquals(white160, pickRecoveryCandidate(listOf(white170, gold100, white160)), "cheap gold never outranks white")
            assertEquals(gold100, pickRecoveryCandidate(listOf(gold100)), "gold injected when no white exists")
            val twin = RecoveryCandidate("Straightaway Recovery", RecoveryClass.WHITE, 160, 200382)
            assertEquals(twin, pickRecoveryCandidate(listOf(white160, twin)), "equal price ties break on the lower skill id (200382 < 200742)")
            assertNull(pickRecoveryCandidate(emptyList()))
        }
    }

    // =========================================================================
    // Career-end constrained fallback (sparks at CAREER_COMPLETE)
    // =========================================================================

    @Nested
    @DisplayName("Career-End Fallback Candidate Set")
    inner class CareerEndFallbackTests {
        @Test
        fun `wrong-distance candidates are excluded by the axes gate`() {
            // A Long trainee (the 716-point career ran preferred distance Long).
            assertFalse(
                matchesPreference(TrackDistance.SPRINT, null, emptyList(), null, TrackDistance.LONG, null, null),
                "a Sprint-committed skill never enters a Long career's fallback",
            )
            assertTrue(matchesPreference(TrackDistance.LONG, null, emptyList(), null, TrackDistance.LONG, null, null))
        }

        @Test
        fun `wrong-style candidates are excluded by the axes gate`() {
            assertFalse(
                matchesPreference(null, RunningStyle.END_CLOSER, emptyList(), null, null, RunningStyle.PACE_CHASER, null),
                "an End Closer skill never enters a Pace Chaser career's fallback",
            )
            assertFalse(
                matchesPreference(null, null, listOf(RunningStyle.END_CLOSER), null, null, RunningStyle.PACE_CHASER, null),
                "inferred-style commitment excludes too",
            )
            assertTrue(matchesPreference(null, RunningStyle.PACE_CHASER, emptyList(), null, null, RunningStyle.PACE_CHASER, null))
        }

        @Test
        fun `wrong-surface candidates are excluded by the axes gate`() {
            assertFalse(
                matchesPreference(null, null, emptyList(), TrackSurface.DIRT, null, null, TrackSurface.TURF),
                "a Dirt-committed skill never enters a Turf career's fallback",
            )
            assertTrue(matchesPreference(null, null, emptyList(), TrackSurface.TURF, null, null, TrackSurface.TURF))
        }

        @Test
        fun `generic axis-free skills remain compatible`() {
            assertTrue(
                matchesPreference(null, null, emptyList(), null, TrackDistance.LONG, RunningStyle.PACE_CHASER, TrackSurface.TURF),
                "a skill with no axis commitment is profile-compatible by definition",
            )
        }

        @Test
        fun `negative candidates never enter the fallback - the existing toggle owns them in the common phase`() {
            assertFalse(
                SkillPlan.Companion.careerEndFallbackCandidateAllowed(
                    isNegative = true,
                    isInheritedUnique = false,
                    isDoubleCircle = false,
                    skipDoubleCircleUpgrades = false,
                    matchesAxes = true,
                ),
            )
        }

        @Test
        fun `inherited unique candidates never enter the fallback - the existing setting owns them in the common phase`() {
            assertFalse(
                SkillPlan.Companion.careerEndFallbackCandidateAllowed(
                    isNegative = false,
                    isInheritedUnique = true,
                    isDoubleCircle = false,
                    skipDoubleCircleUpgrades = false,
                    matchesAxes = true,
                ),
            )
        }

        @Test
        fun `the double-circle skip toggle is honored`() {
            assertFalse(
                SkillPlan.Companion.careerEndFallbackCandidateAllowed(
                    isNegative = false,
                    isInheritedUnique = false,
                    isDoubleCircle = true,
                    skipDoubleCircleUpgrades = true,
                    matchesAxes = true,
                ),
                "skip enabled: the upgrade tier is dropped",
            )
            assertTrue(
                SkillPlan.Companion.careerEndFallbackCandidateAllowed(
                    isNegative = false,
                    isInheritedUnique = false,
                    isDoubleCircle = true,
                    skipDoubleCircleUpgrades = false,
                    matchesAxes = true,
                ),
                "skip disabled: the upgrade tier may be planned",
            )
        }

        @Test
        fun `a compatible axis-passing candidate enters the fallback`() {
            assertTrue(
                SkillPlan.Companion.careerEndFallbackCandidateAllowed(
                    isNegative = false,
                    isInheritedUnique = false,
                    isDoubleCircle = false,
                    skipDoubleCircleUpgrades = true,
                    matchesAxes = true,
                ),
            )
        }

        @Test
        fun `planned skills stay first - the common phase buys them before the fallback plans the remainder`() {
            // The 716-point shape: planned skills affordable at career end must be bought by the
            // common phase, and only the remaining budget reaches the fallback knapsack.
            val settings =
                SkillPlanSettings(
                    bIsEnabled = true,
                    strategy = SpendingStrategy.OPTIMIZE_SKILLS,
                    bEnableBuyInheritedUniqueSkills = false,
                    bEnableBuyNegativeSkills = false,
                    skillNames = listOf("Medium Corners ○", "Long Corners ○"),
                )
            val planned =
                listOf(
                    SkillCandidate("Medium Corners ○", price = 66, evaluationPoints = 239, isUserPlanned = true),
                    SkillCandidate("Long Corners ○", price = 99, evaluationPoints = 239, isUserPlanned = true),
                )
            val common = calculateCommonPurchases(planned, 881, settings)
            assertEquals(listOf("Medium Corners ○", "Long Corners ○"), common.map { it.first })
            val remainingBudget = 881 - common.sumOf { it.second }
            assertEquals(716, remainingBudget, "the incident's exact leftover reaches the fallback")

            // The fallback then spends that remainder on compatible candidates via the knapsack.
            val compatible =
                listOf(
                    SkillCandidate("Up-Tempo", price = 96, evaluationPoints = 239),
                    SkillCandidate("Soft Step", price = 96, evaluationPoints = 239),
                    SkillCandidate("Tactical Tweak", price = 108, evaluationPoints = 239),
                    SkillCandidate("Medium Straightaways ○", price = 80, evaluationPoints = 239),
                    SkillCandidate("Pace Chaser Savvy ○", price = 71, evaluationPoints = 191),
                )
            val plan = calculateOptimizeKnapsackPurchases(buildKnapsackGroups(compatible, emptyMap()), remainingBudget)
            assertTrue(plan.isNotEmpty(), "716 points must buy compatible skills instead of being discarded")
            assertEquals(compatible.size, plan.size, "every compatible candidate is affordable under 716")
            assertTrue(plan.sumOf { it.second } <= remainingBudget)
        }

        @Test
        fun `no compatible candidate yields an empty fallback plan - the safe terminal, never a crash`() {
            assertTrue(calculateOptimizeKnapsackPurchases(buildKnapsackGroups(emptyList(), emptyMap()), 716).isEmpty())
        }
    }

    @Nested
    @DisplayName("Rank fill never buys a negative skill")
    inner class RankFillNegativeTests {
        private val sympathy = SkillCandidate("Sympathy", price = 49, evaluationPoints = 129, communityTier = 3)
        private val firmConditionsX = SkillCandidate("Firm Conditions ×", price = 50, evaluationPoints = -129, isNegative = true)

        @Test
        fun `rank fill skips a negative skill that fits the leftover exactly`() {
            assertEquals(listOf("Sympathy" to 49), calculateOptimizeRankPurchases(listOf(sympathy, firmConditionsX), 99))
        }

        @Test
        fun `rank fill skips a negative skill even when its listed rating is positive`() {
            val negative = SkillCandidate("Corner Recovery ×", price = 40, evaluationPoints = 40, isNegative = true)
            assertTrue(calculateOptimizeRankPurchases(listOf(negative), 500).isEmpty())
        }

        @Test
        fun `rank fill skips a skill that adds no rating`() {
            val zero = SkillCandidate("Long Race Enthusiast", price = 60, evaluationPoints = 0)
            assertTrue(calculateOptimizeRankPurchases(listOf(zero), 500).isEmpty())
        }

        @Test
        fun `Optimize Skills tail with negatives off leaves the × row alone`() {
            // The tiered picks leave exactly 50 SP, which only the × fits.
            val settings =
                SkillPlanSettings(
                    bIsEnabled = true,
                    strategy = SpendingStrategy.OPTIMIZE_SKILLS,
                    bEnableBuyInheritedUniqueSkills = true,
                    bEnableBuyNegativeSkills = false,
                    skillNames = emptyList(),
                )
            val candidates =
                listOf(
                    SkillCandidate("Late Surger Savvy ○", price = 110, evaluationPoints = 191, communityTier = 0),
                    sympathy,
                    firmConditionsX,
                )
            val result = calculateSkillPurchases(candidates, 209, settings)
            assertEquals(listOf("Late Surger Savvy ○", "Sympathy"), result.map { it.first })
        }

        @Test
        fun `the negative-skill setting still buys negatives in the common phase`() {
            val settings =
                SkillPlanSettings(
                    bIsEnabled = true,
                    strategy = SpendingStrategy.OPTIMIZE_RANK,
                    bEnableBuyInheritedUniqueSkills = false,
                    bEnableBuyNegativeSkills = true,
                    skillNames = emptyList(),
                )
            assertTrue(calculateSkillPurchases(listOf(firmConditionsX), 100, settings).any { it.first == "Firm Conditions ×" })
        }

        @Test
        fun `the live rank greedy uses the same filter`() {
            // getSkillsToBuyOptimizeRankStrategy needs a live Game, so its filter is pinned by source.
            var dir: java.io.File? = java.io.File(System.getProperty("user.dir") ?: ".").absoluteFile
            val rel = "android/app/src/main/java/com/steve1316/uma_android_automation/bot/SkillPlan.kt"
            while (dir != null && !java.io.File(dir, rel).isFile) dir = dir.parentFile
            val src: String = java.io.File(dir ?: throw AssertionError("$rel not found"), rel).readText()
            val start: Int = src.indexOf("private fun getSkillsToBuyOptimizeRankStrategy(")
            assertTrue(start >= 0)
            val body: String = src.substring(start, src.indexOf("\n    }", start))
            assertTrue(body.contains("rankFillAllows(it.skillData.bIsNegative, it.evaluationPoints)"))
            assertFalse(body.contains("remainingSkills = skillList.getAvailableSkills()"))
            assertFalse(body.contains("remainingSkills: Map<String, SkillListEntry> = skillList.getAvailableSkills()"))
        }
    }

    @Nested
    @DisplayName("long-goal recovery selection")
    inner class LongGoalRecoveryTests {
        // Verbatim skills.json ids, icons and conditions, so styles derive through the real Conditions parser.
        private fun data(id: Int, name: String, iconId: Int, condition: String, inherited: Boolean = false) =
            SkillData(
                id = id,
                name = name,
                description = "",
                iconId = iconId,
                cost = 160,
                evalPt = 100,
                condition = condition,
                precondition = "",
                bIsInheritedUnique = inherited,
                communityTier = null,
                upgrade = null,
                downgrade = null,
            )

        private val deepBreaths = data(200742, "Deep Breaths", 20021, "distance_type==4&phase_random==1")
        private val mileRecovery = data(200991, "Mile Breath", 20021, "distance_type==2&phase_random==1")
        private val dirtRecovery = data(200992, "Sand Breath", 20021, "ground_type==2&phase_random==1")
        private val hydrate = data(201352, "Hydrate", 20021, "running_style==2&phase_random==1")
        private val beStill = data(201692, "Be Still", 20021, "running_style==3&phase_laterhalf_random==0&order_rate>=40")
        private val cornerRecovery = data(200352, "Corner Recovery ○", 20021, "corner_random==1@corner_random==2@corner_random==3@corner_random==4")
        private val clearHeart = data(10451, "Clear Heart", 20021, "phase_random==1&order>=2&order_rate<=40", inherited = true)
        private val cornerRecoveryX = data(200353, "Corner Recovery ×", 20024, "corner_random==1@corner_random==2")
        private val paceChaserSavvy = data(201532, "Pace Chaser Savvy ○", 20011, "distance_rate>=50&order_rate<=60")
        private val byName = listOf(deepBreaths, mileRecovery, dirtRecovery, hydrate, beStill, cornerRecovery, clearHeart, cornerRecoveryX, paceChaserSavvy).associateBy { it.name }
        private val dataOf: (String) -> SkillData? = { byName[it] }

        @Test
        fun `a recovery counts only when the running style, distance, and surface can activate it`() {
            assertFalse(isUsableRecovery(beStill, RunningStyle.PACE_CHASER), "a Late Surger recovery is useless to a Pace Chaser")
            assertTrue(isUsableRecovery(beStill, RunningStyle.LATE_SURGER))
            assertTrue(isUsableRecovery(beStill, null), "no resolved style keeps the old icon-only rule")
            assertTrue(isUsableRecovery(cornerRecovery, RunningStyle.PACE_CHASER))
            assertFalse(isUsableRecovery(cornerRecoveryX, null), "debuff family")
            assertFalse(isUsableRecovery(paceChaserSavvy, RunningStyle.PACE_CHASER), "non-recovery icon")
            assertTrue(isUsableRecovery(deepBreaths, RunningStyle.PACE_CHASER, TrackDistance.LONG, TrackSurface.TURF))
            assertFalse(isUsableRecovery(mileRecovery, RunningStyle.PACE_CHASER, TrackDistance.LONG, TrackSurface.TURF))
            assertFalse(isUsableRecovery(dirtRecovery, RunningStyle.PACE_CHASER, TrackDistance.LONG, TrackSurface.TURF))
            assertTrue(isUsableRecovery(cornerRecovery, RunningStyle.PACE_CHASER, TrackDistance.LONG, TrackSurface.TURF))
        }

        @Test
        fun `a style-, distance-, or surface-incompatible owned recovery does not satisfy, a compatible one does`() {
            assertNull(ownedUsableRecovery(listOf("Be Still", "Pace Chaser Savvy ○"), RunningStyle.PACE_CHASER, dataOf))
            assertNull(ownedUsableRecovery(listOf("Mile Breath", "Sand Breath"), RunningStyle.PACE_CHASER, dataOf, TrackDistance.LONG, TrackSurface.TURF))
            assertEquals("Deep Breaths", ownedUsableRecovery(listOf("Mile Breath", "Sand Breath", "Deep Breaths"), RunningStyle.PACE_CHASER, dataOf, TrackDistance.LONG, TrackSurface.TURF))
            assertEquals("Hydrate", ownedUsableRecovery(listOf("Be Still", "Hydrate"), RunningStyle.PACE_CHASER, dataOf))
            assertEquals("Clear Heart", ownedUsableRecovery(listOf("Clear Heart"), null, dataOf), "an owned inherited-unique recovery still counts")
            assertNull(ownedUsableRecovery(listOf("Unknown Skill"), null, dataOf))
        }

        @Test
        fun `planned recoveries keep plan order and never include uniques, debuffs, wrong-axis or other skills`() {
            val plan = listOf("Pace Chaser Savvy ○", "Clear Heart", "Be Still", "Mile Breath", "Sand Breath", "Hydrate", "Corner Recovery ×", "Corner Recovery ○", "Unknown Skill")
            assertEquals(listOf("Hydrate", "Corner Recovery ○"), plannedRecoveryNames(plan, RunningStyle.PACE_CHASER, dataOf, TrackDistance.LONG, TrackSurface.TURF))
            assertEquals(listOf("Be Still", "Mile Breath", "Sand Breath", "Hydrate", "Corner Recovery ○"), plannedRecoveryNames(plan, null, dataOf))
        }

        @Test
        fun `an owned recovery buys nothing and plans nothing`() {
            var asked = 0
            val picked =
                selectLongGoalRecovery(
                    ownedRecovery = "Hydrate",
                    plannedRecoveries = listOf("Corner Recovery ○"),
                    pickPlanned = {
                        asked++
                        mapOf(it to 170)
                    },
                    pickInjection = {
                        asked++
                        mapOf("Deep Breaths" to 160)
                    },
                )
            assertTrue(picked.isEmpty())
            assertEquals(0, asked, "neither the plan nor the injection is consulted")
        }

        @Test
        fun `the first planned recovery that fits wins and the injection is not consulted`() {
            var injected = false
            val picked =
                selectLongGoalRecovery(
                    ownedRecovery = null,
                    plannedRecoveries = listOf("Hydrate", "Corner Recovery ○"),
                    pickPlanned = { mapOf(it to 180) },
                    pickInjection = {
                        injected = true
                        mapOf("Deep Breaths" to 160)
                    },
                )
            assertEquals(mapOf("Hydrate" to 180), picked)
            assertFalse(injected)
        }

        @Test
        fun `an over-budget planned recovery is skipped for the next planned one`() {
            val prices = mapOf("Hydrate" to 400, "Corner Recovery ○" to 170)
            val budget = 300
            val picked = selectLongGoalRecovery(null, listOf("Hydrate", "Corner Recovery ○"), { n -> prices.getValue(n).let { if (it <= budget) mapOf(n to it) else emptyMap() } }, { emptyMap() })
            assertEquals(mapOf("Corner Recovery ○" to 170), picked)
        }

        @Test
        fun `the injection is the fallback when no planned recovery is buyable, and nothing fits means nothing is bought`() {
            assertEquals(mapOf("Deep Breaths" to 160), selectLongGoalRecovery(null, listOf("Hydrate"), { emptyMap() }, { mapOf("Deep Breaths" to 160) }))
            assertEquals(mapOf("Deep Breaths" to 160), selectLongGoalRecovery(null, emptyList(), { error("no planned recovery to try") }, { mapOf("Deep Breaths" to 160) }))
            assertTrue(selectLongGoalRecovery(null, listOf("Hydrate"), { emptyMap() }, { emptyMap() }).isEmpty())
        }

        @Test
        fun `the Long axis keeps Long-gated recoveries for a Medium-preferred trainee`() {
            assertTrue(isRecoveryInjectionCandidate(deepBreaths, TrackDistance.LONG, RunningStyle.PACE_CHASER, TrackSurface.TURF))
            assertFalse(isRecoveryInjectionCandidate(deepBreaths, TrackDistance.MEDIUM, RunningStyle.PACE_CHASER, TrackSurface.TURF), "why the session passes Long")
        }
    }

    @Nested
    @DisplayName("Skill list load wait, abort exit, and misc check guard")
    inner class SkillListLoadAndExitTests {
        @Test
        fun `awaitSkillListReady retries transient load misses before giving up`() {
            var calls = 0
            var waits = 0
            val immediate = awaitSkillListReady(maxAttempts = 5, create = { calls++; "ready" }, waitBetween = { waits++ })
            assertEquals("ready", immediate)
            assertEquals(1, calls)
            assertEquals(0, waits)

            calls = 0
            waits = 0
            val delayed =
                awaitSkillListReady(
                    maxAttempts = 5,
                    create = {
                        calls++
                        if (calls >= 3) "ready_on_3" else null
                    },
                    waitBetween = { waits++ },
                )
            assertEquals("ready_on_3", delayed)
            assertEquals(3, calls)
            assertEquals(2, waits)

            calls = 0
            waits = 0
            val exhausted = awaitSkillListReady(maxAttempts = 4, create = { calls++; null }, waitBetween = { waits++ })
            assertNull(exhausted)
            assertEquals(4, calls)
            assertEquals(3, waits)
        }

        @Test
        fun `cancelAndExitSkillList retries swallowed Back taps and verifies the screen stayed gone`() {
            // Attempt 1 Back is swallowed while the screen is still animating; attempt 2 exits cleanly.
            var backs = 0
            var checks = 0
            val retries = mutableListOf<Int>()
            val exitedOnRetry =
                cancelAndExitSkillList(
                    maxAttempts = 4,
                    clickReset = { true },
                    clickBack = { backs++; true },
                    drainDialogs = {},
                    waitAfterReset = {},
                    waitAfterBack = {},
                    waitSettle = {},
                    isStillOnSkillList = {
                        checks++
                        backs < 2
                    },
                    onRetry = { retries += it },
                )
            assertTrue(exitedOnRetry)
            assertEquals(2, backs)
            assertEquals(listOf(1), retries)
            assertEquals(3, checks, "attempt 1 sees still-on-screen once; attempt 2 checks twice across settle")

            // A transient gone-read on a transition frame followed by still-on-screen forces a retry.
            val checkScript = ArrayDeque(listOf(false, true, false, false))
            var scriptBacks = 0
            val exitedAfterTransient =
                cancelAndExitSkillList(
                    maxAttempts = 3,
                    clickReset = { false },
                    clickBack = { scriptBacks++; true },
                    drainDialogs = {},
                    waitAfterReset = {},
                    waitAfterBack = {},
                    waitSettle = {},
                    isStillOnSkillList = { checkScript.removeFirst() },
                )
            assertTrue(exitedAfterTransient)
            assertEquals(2, scriptBacks)

            // Never leaving returns false after exhausting maxAttempts.
            var stuckBacks = 0
            val stuck =
                cancelAndExitSkillList(
                    maxAttempts = 3,
                    clickReset = { true },
                    clickBack = { stuckBacks++; true },
                    drainDialogs = {},
                    waitAfterReset = {},
                    waitAfterBack = {},
                    waitSettle = {},
                    isStillOnSkillList = { true },
                )
            assertFalse(stuck)
            assertEquals(3, stuckBacks)
        }

        @Test
        fun `misc checks suppress Next matching on the Skill List screen and SkillPlan exits on every abort`() {
            assertFalse(shouldCheckMiscNextOnScreen(onSkillListScreen = true))
            assertTrue(shouldCheckMiscNextOnScreen(onSkillListScreen = false))

            fun source(relative: String): String {
                var dir: File? = File(System.getProperty("user.dir") ?: ".").absoluteFile
                repeat(8) {
                    val file = File(dir, "android/app/src/main/java/com/steve1316/uma_android_automation/$relative")
                    if (file.isFile) return file.readText().replace("\r\n", "\n")
                    dir = dir?.parentFile
                }
                throw AssertionError("$relative not found")
            }

            val skillListSrc = source("types/SkillList.kt")
            val parseFn = skillListSrc.substringAfter("internal fun parseSkillListEntries(").substringBefore("val skillTitleMap")
            assertTrue(parseFn.contains("awaitSkillListReady(") && parseFn.contains("ScrollList.create(game)"))
            val cancelFn = skillListSrc.substringAfter("fun cancelAndExit(): Boolean {").substringBefore("fun checkStats()")
            assertTrue(cancelFn.contains("cancelAndExitSkillList(") && cancelFn.contains("isSkillListScreenVisible()"))

            val skillPlanSrc = source("bot/SkillPlan.kt")
            val startBody = skillPlanSrc.substringAfter("// Determine which skill plan to execute").substringBefore("val committed: Boolean = skillList.confirmAndExit()")
            val abortReturns = Regex("return shouldReturnHandledOnAbort\\(").findAll(startBody).toList()
            assertEquals(5, abortReturns.size, "expected all 5 post-screen-check abort paths in start(), got ${abortReturns.size}")
            // Every post-screen-check abort path must call skillList.cancelAndExit() before returning.
            for (match in abortReturns) {
                val windowStart = (match.range.first - 400).coerceAtLeast(0)
                val beforeReturn = startBody.substring(windowStart, match.range.first)
                assertTrue(beforeReturn.contains("skillList.cancelAndExit()"), "abort return without cancelAndExit:\n$beforeReturn")
            }

            val campaignSrc = source("bot/Campaign.kt")
            val miscFn = campaignSrc.substringAfter("open fun performMiscChecks(): Boolean {").substringBefore("open fun handleMainScreen(): Boolean {")
            assertTrue(miscFn.contains("val onSkillListScreen = isSkillListScreenBitmap(sourceBitmap)"))
            assertTrue(miscFn.contains("shouldCheckMiscNextOnScreen(onSkillListScreen) && ButtonNext.click("))
            assertTrue(miscFn.contains("shouldCheckMiscNextOnScreen(onSkillListScreen) && ButtonNextRaceEnd.click("))
            assertTrue(miscFn.contains("shouldCheckMiscNextOnScreen(onSkillListScreen) && ButtonSkip.click("))
        }

        @Test
        fun `uncommitted skill purchases leave ownedSkillNames and onSkillBought untouched, report COMMIT_UNVERIFIED, and career-end skill screen retries Confirm instead of cancelling`() {
            val owned = mutableSetOf("Existing Skill")
            val boughtCallbacks = mutableListOf<String>()
            var committedSp = 600
            val staged = listOf(StagedSkillBuy("Swinging Maestro", 300, true))

            // 1. Uncommitted purchase: reports COMMIT_UNVERIFIED, spBefore, empty confirmed, and leaves owned/callbacks/SP untouched.
            val unverified =
                finalizeSkillPlanCommit(
                    committed = false,
                    spBefore = 600,
                    spAfterConfirm = 300,
                    stagedBuys = staged,
                    confirmedNamesWhenCommitted = { listOf("Swinging Maestro") },
                    onCommitOwnedSkill = { owned.add(it) },
                    onCommitSkillBought = { boughtCallbacks.add(it.name) },
                    onCommitSkillPoints = { committedSp = it },
                )
            assertEquals(SkillSpendOutcome.COMMIT_UNVERIFIED, unverified.outcome)
            assertEquals(600, unverified.spAfter)
            assertEquals(emptyList<String>(), unverified.confirmedNames)
            assertEquals(setOf("Existing Skill"), owned, "uncommitted purchase must not add to ownedSkillNames")
            assertTrue(boughtCallbacks.isEmpty(), "uncommitted purchase must not invoke onSkillBought")
            assertEquals(600, committedSp)

            // 2. Committed purchase: reports COMMITTED, spAfter, confirmed names, and applies owned + onSkillBought + SP.
            val verified =
                finalizeSkillPlanCommit(
                    committed = true,
                    spBefore = 600,
                    spAfterConfirm = 300,
                    stagedBuys = staged,
                    confirmedNamesWhenCommitted = { listOf("Swinging Maestro") },
                    onCommitOwnedSkill = { owned.add(it) },
                    onCommitSkillBought = { boughtCallbacks.add(it.name) },
                    onCommitSkillPoints = { committedSp = it },
                )
            assertEquals(SkillSpendOutcome.COMMITTED, verified.outcome)
            assertEquals(300, verified.spAfter)
            assertEquals(listOf("Swinging Maestro"), verified.confirmedNames)
            assertEquals(setOf("Existing Skill", "Swinging Maestro"), owned)
            assertEquals(listOf("Swinging Maestro"), boughtCallbacks)
            assertEquals(300, committedSp)

            // 3. Career-end skill screen after unverified Confirm retries Confirm instead of Reset+Back cancelAndExit.
            assertEquals(CareerEndSkillScreenAction.RUN_PLAN, planCareerEndSkillScreenAction(alreadyHandled = false, lastCommitUnverified = false))
            assertEquals(CareerEndSkillScreenAction.RETRY_CONFIRM, planCareerEndSkillScreenAction(alreadyHandled = true, lastCommitUnverified = true))
            assertEquals(CareerEndSkillScreenAction.CANCEL_AND_EXIT, planCareerEndSkillScreenAction(alreadyHandled = true, lastCommitUnverified = false))

            // Verify Campaign guards raw misc ButtonBack only on the career-end Skill List (no ButtonLog)
            // so mid-career Skill List keeps its Back exit, and delegates to planCareerEndSkillScreenAction.
            var dir: File? = File(System.getProperty("user.dir") ?: ".").absoluteFile
            var campaignFile: File? = null
            repeat(8) {
                val f = File(dir, "android/app/src/main/java/com/steve1316/uma_android_automation/bot/Campaign.kt")
                if (f.isFile) campaignFile = f
                dir = dir?.parentFile
            }
            val campaignSrc = campaignFile!!.readText().replace("\r\n", "\n")
            assertTrue(campaignSrc.contains("} else if (onSkillListScreen && (skillPlan.skillPlans[\"careerComplete\"]?.bIsEnabled == true) && careerEndScreenChecker.checkCareerCompleteSkillListScreen(sourceBitmap))"))
            assertTrue(campaignSrc.contains("planCareerEndSkillScreenAction(bCareerEndSkillsHandled, bCareerEndSkillsCommitUnverified)"))
            assertTrue(campaignSrc.contains("resolveCareerEndRetryConfirm("))
            assertTrue(campaignSrc.contains("committedOnServer = careerEndScreenChecker.lastConfirmCommittedOnServer"))
        }

        @Test
        fun `late skills_learned after Back counts as server commit and empty-dialog career-end retry falls back to Reset and Back`() {
            // 1. Late skills_learned drained after Back must record server commit and skip Confirm on retry.
            var lateDrainStep = 0
            var lateConfirmClicks = 0
            var lateBackClicks = 0
            var lateServerCommitted = false
            var lateExited = false
            val lateResult =
                com.steve1316.uma_android_automation.types.confirmAndExitSkillList(
                    maxAttempts = 3,
                    clickConfirm = {
                        lateConfirmClicks++
                        lateConfirmClicks == 1
                    },
                    waitAfterConfirm = {},
                    drainDialogs = {
                        lateDrainStep++
                        when (lateDrainStep) {
                            1 -> listOf("skill_list_confirmation")
                            2 -> listOf("skills_learned")
                            else -> emptyList()
                        }
                    },
                    clickBack = {
                        lateBackClicks++
                        if (lateBackClicks >= 2) lateExited = true
                        true
                    },
                    waitAfterBack = {},
                    waitSettle = {},
                    isStillOnSkillList = { !lateExited },
                    onServerCommitted = { lateServerCommitted = true },
                )
            assertTrue(lateResult, "late skills_learned drained after Back must allow retry to exit via Back")
            assertTrue(lateServerCommitted, "skills_learned in post-Back drain must invoke onServerCommitted")
            assertEquals(1, lateConfirmClicks, "Confirm must not be pressed again once post-Back drain saw skills_learned")

            // 2. Drain sequence [skill_list_confirmation], Back false, then [] on retries leaves commit unverified;
            // on the next RETRY_CONFIRM tick, Confirm opens no dialog (selection already empty), so Campaign
            // clears unverified and falls back to Reset + Back instead of looping until InterruptedException.
            var initialDrain = 0
            var initialCommitted = false
            val initialResult =
                com.steve1316.uma_android_automation.types.confirmAndExitSkillList(
                    maxAttempts = 3,
                    clickConfirm = { true },
                    waitAfterConfirm = {},
                    drainDialogs = {
                        initialDrain++
                        if (initialDrain == 1) listOf("skill_list_confirmation") else emptyList()
                    },
                    clickBack = { false },
                    waitAfterBack = {},
                    waitSettle = {},
                    isStillOnSkillList = { true },
                    onServerCommitted = { initialCommitted = true },
                )
            assertFalse(initialResult)
            assertFalse(initialCommitted)

            var commitUnverified = true
            assertEquals(
                CareerEndSkillScreenAction.RETRY_CONFIRM,
                planCareerEndSkillScreenAction(alreadyHandled = true, lastCommitUnverified = commitUnverified),
            )

            var retryCommitted = false
            var retryEmptyConfirmed = false
            val retryResult =
                com.steve1316.uma_android_automation.types.confirmAndExitSkillList(
                    maxAttempts = 3,
                    clickConfirm = { true },
                    waitAfterConfirm = {},
                    drainDialogs = { emptyList() },
                    clickBack = { true },
                    waitAfterBack = {},
                    waitSettle = {},
                    isStillOnSkillList = { true },
                    isNothingSelected = { true },
                    onServerCommitted = { retryCommitted = true },
                    onEmptySelectionConfirmed = { retryEmptyConfirmed = true },
                )
            assertFalse(retryResult)
            assertFalse(retryCommitted)
            assertTrue(retryEmptyConfirmed)

            var stagedCommitted = false
            var fallbackCancelCalls = 0
            val outcome =
                resolveCareerEndRetryConfirm(
                    confirmed = retryResult,
                    committedOnServer = retryCommitted,
                    emptySelectionConfirmed = retryEmptyConfirmed,
                    isStopped = false,
                    onCommitStaged = { stagedCommitted = true },
                    onClearUnverified = { commitUnverified = false },
                    onFallbackCancelAndExit = { fallbackCancelCalls++ },
                )
            assertEquals(CareerEndRetryConfirmOutcome.FELL_BACK_TO_CANCEL, outcome)
            assertFalse(stagedCommitted, "fallback Reset + Back must not fabricate a staged purchase commit")
            assertFalse(commitUnverified, "fallback must clear unverified flag so next ticks do not loop RETRY_CONFIRM")
            assertEquals(1, fallbackCancelCalls, "empty-dialog retry must fall back to cancelAndExit (Reset + Back)")
            assertEquals(
                CareerEndSkillScreenAction.CANCEL_AND_EXIT,
                planCareerEndSkillScreenAction(alreadyHandled = true, lastCommitUnverified = commitUnverified),
            )

            // 3. Control: without positive empty-selection evidence (or when bot stopped), do not fall back to cancel.
            var controlCancelCalls = 0
            var controlUnverified = true
            assertEquals(
                CareerEndRetryConfirmOutcome.RETRY_NEXT_TICK,
                resolveCareerEndRetryConfirm(
                    confirmed = false,
                    committedOnServer = false,
                    emptySelectionConfirmed = false,
                    isStopped = false,
                    onCommitStaged = {},
                    onClearUnverified = { controlUnverified = false },
                    onFallbackCancelAndExit = { controlCancelCalls++ },
                ),
            )
            assertTrue(controlUnverified)
            assertEquals(0, controlCancelCalls)

            assertEquals(
                CareerEndRetryConfirmOutcome.RETRY_NEXT_TICK,
                resolveCareerEndRetryConfirm(
                    confirmed = false,
                    committedOnServer = false,
                    emptySelectionConfirmed = true,
                    isStopped = true,
                    onCommitStaged = {},
                    onClearUnverified = { controlUnverified = false },
                    onFallbackCancelAndExit = { controlCancelCalls++ },
                ),
            )
            assertEquals(0, controlCancelCalls)
        }

        @Test
        fun `real Campaign and SkillList career-end retry keeps picks on missed Confirm, lost foreground, or rejected Learn tap and recovers on empty selection`() {
            val unsafeClass = Class.forName("sun.misc.Unsafe")
            val theUnsafe = unsafeClass.getDeclaredField("theUnsafe").apply { isAccessible = true }.get(null)
            val allocate = unsafeClass.getMethod("allocateInstance", Class::class.java)

            data class RetryHarness(
                val campaign: Campaign,
                val skillList: com.steve1316.uma_android_automation.types.SkillList,
                val skillPlan: SkillPlan,
                val trainee: com.steve1316.uma_android_automation.types.Trainee,
            )

            fun buildHarness(
                confirmSeam: com.steve1316.uma_android_automation.types.SkillList.ConfirmAndExitSeam,
                onCancel: () -> Boolean,
            ): RetryHarness {
                val trainee = com.steve1316.uma_android_automation.types.Trainee()
                val skillList = allocate.invoke(theUnsafe, com.steve1316.uma_android_automation.types.SkillList::class.java) as com.steve1316.uma_android_automation.types.SkillList
                skillList.testConfirmSeam = confirmSeam
                skillList.testCancelAndExit = onCancel

                val campaign = allocate.invoke(theUnsafe, com.steve1316.uma_android_automation.bot.campaigns.UraFinale::class.java) as Campaign
                Campaign::class.java.getDeclaredField("trainee").apply { isAccessible = true }.set(campaign, trainee)
                Campaign::class.java.getDeclaredField("bCareerEndSkillsHandled").apply { isAccessible = true }.setBoolean(campaign, true)
                Campaign::class.java.getDeclaredField("bCareerEndSkillsCommitUnverified").apply { isAccessible = true }.setBoolean(campaign, true)
                Campaign::class.java.getDeclaredField("careerEndExitAttempts").apply { isAccessible = true }.setInt(campaign, 0)
                Campaign::class.java.getDeclaredField("maxCareerEndExitAttempts").apply { isAccessible = true }.setInt(campaign, 5)
                Campaign::class.java.getDeclaredField("careerEndScreenChecker\$delegate").apply { isAccessible = true }.set(campaign, lazyOf(skillList))

                val skillPlan = allocate.invoke(theUnsafe, SkillPlan::class.java) as SkillPlan
                SkillPlan::class.java.getDeclaredField("campaign").apply { isAccessible = true }.set(skillPlan, campaign)
                SkillPlan::class.java.getDeclaredField("stagedSessionBuys").apply { isAccessible = true }.set(
                    skillPlan,
                    mutableListOf(StagedSkillBuy("Professor of Curvature", spSpent = 180, isGold = true)),
                )
                Campaign::class.java.getDeclaredField("skillPlan").apply { isAccessible = true }.set(campaign, skillPlan)
                return RetryHarness(campaign, skillList, skillPlan, trainee)
            }

            fun isUnverified(campaign: Campaign): Boolean =
                Campaign::class.java.getDeclaredField("bCareerEndSkillsCommitUnverified").apply { isAccessible = true }.getBoolean(campaign)

            val prevRunning = com.steve1316.automation_library.utils.BotService.isRunning
            val prevStop = com.steve1316.uma_android_automation.StartModule.queueStopRequested
            val prevSkip = com.steve1316.uma_android_automation.StartModule.queueSkipRequested
            try {
                com.steve1316.automation_library.utils.BotService.isRunning = true
                com.steve1316.uma_android_automation.StartModule.queueStopRequested = false
                com.steve1316.uma_android_automation.StartModule.queueSkipRequested = false

                // 1. Confirm never lands (template miss or rejected gesture): must keep picks, never Reset+Back, and stop at bound.
                var missedCancelCalls = 0
                val missedHarness =
                    buildHarness(
                        confirmSeam =
                            object : com.steve1316.uma_android_automation.types.SkillList.ConfirmAndExitSeam {
                                override fun foregroundGeneration(): Long = 1L
                                override fun ownUiInFront(): Boolean = false
                                override fun clickConfirm(): Boolean = false
                                override fun waitAfterConfirm() {}
                                override fun handleDialogStep(): DialogHandlerResult = DialogHandlerResult.NoDialogDetected
                                override fun isDialogVisible(): Boolean = false
                                override fun clickBack(): Boolean = true
                                override fun waitAfterBack() {}
                                override fun waitSettle() {}
                                override fun isStillOnSkillListOrDialog(): Boolean = true
                                override fun isCleanSkillListWithoutDialog(): Boolean = true
                                override fun isNothingSelected(): Boolean = true
                                override fun isStopped(): Boolean = false
                                override fun onConfirmFailed(maxAttempts: Int) {}
                            },
                        onCancel = {
                            missedCancelCalls++
                            true
                        },
                    )
                var missedStopped = false
                for (tick in 1..6) {
                    try {
                        missedHarness.campaign.handleCareerEndSkillListTick()
                    } catch (_: InterruptedException) {
                        missedStopped = true
                        break
                    }
                }
                assertEquals(0, missedCancelCalls, "Confirm template miss / rejected gesture must never fall back to Reset and Back")
                assertTrue(isUnverified(missedHarness.campaign), "missed Confirm must keep unverified picks pending")
                assertTrue(missedStopped, "repeated missed Confirm must stop the bot with InterruptedException at the retry bound")

                // 2. Lost foreground during Confirm wait: must keep picks, never Reset+Back, and stop at bound.
                var fgGen = 10L
                var fgCancelCalls = 0
                val fgHarness =
                    buildHarness(
                        confirmSeam =
                            object : com.steve1316.uma_android_automation.types.SkillList.ConfirmAndExitSeam {
                                override fun foregroundGeneration(): Long = fgGen
                                override fun ownUiInFront(): Boolean = false
                                override fun clickConfirm(): Boolean = true
                                override fun waitAfterConfirm() {
                                    fgGen++
                                }
                                override fun handleDialogStep(): DialogHandlerResult = DialogHandlerResult.NoDialogDetected
                                override fun isDialogVisible(): Boolean = false
                                override fun clickBack(): Boolean = true
                                override fun waitAfterBack() {}
                                override fun waitSettle() {}
                                override fun isStillOnSkillListOrDialog(): Boolean = true
                                override fun isCleanSkillListWithoutDialog(): Boolean = true
                                override fun isNothingSelected(): Boolean = true
                                override fun isStopped(): Boolean = false
                                override fun onConfirmFailed(maxAttempts: Int) {}
                            },
                        onCancel = {
                            fgCancelCalls++
                            true
                        },
                    )
                var fgStopped = false
                for (tick in 1..6) {
                    try {
                        fgHarness.campaign.handleCareerEndSkillListTick()
                    } catch (_: InterruptedException) {
                        fgStopped = true
                        break
                    }
                }
                assertEquals(0, fgCancelCalls, "lost foreground during Confirm wait must never fall back to Reset and Back")
                assertTrue(isUnverified(fgHarness.campaign))
                assertTrue(fgStopped)

                // 3. Rejected Learn tap (DialogHandlerResult.Unhandled on skill_list_confirmation): must keep picks, never Reset+Back.
                var unhandledCancelCalls = 0
                val unhandledHarness =
                    buildHarness(
                        confirmSeam =
                            object : com.steve1316.uma_android_automation.types.SkillList.ConfirmAndExitSeam {
                                override fun foregroundGeneration(): Long = 1L
                                override fun ownUiInFront(): Boolean = false
                                override fun clickConfirm(): Boolean = true
                                override fun waitAfterConfirm() {}
                                override fun handleDialogStep(): DialogHandlerResult =
                                    DialogHandlerResult.Unhandled(com.steve1316.uma_android_automation.components.DialogSkillListConfirmation)
                                override fun isDialogVisible(): Boolean = true
                                override fun clickBack(): Boolean = true
                                override fun waitAfterBack() {}
                                override fun waitSettle() {}
                                override fun isStillOnSkillListOrDialog(): Boolean = true
                                override fun isCleanSkillListWithoutDialog(): Boolean = true
                                override fun isNothingSelected(): Boolean = true
                                override fun isStopped(): Boolean = false
                                override fun onConfirmFailed(maxAttempts: Int) {}
                            },
                        onCancel = {
                            unhandledCancelCalls++
                            true
                        },
                    )
                var unhandledStopped = false
                for (tick in 1..6) {
                    try {
                        unhandledHarness.campaign.handleCareerEndSkillListTick()
                    } catch (_: InterruptedException) {
                        unhandledStopped = true
                        break
                    }
                }
                assertEquals(0, unhandledCancelCalls, "rejected Learn tap (DialogHandlerResult.Unhandled) must never fall back to Reset and Back")
                assertTrue(isUnverified(unhandledHarness.campaign))
                assertTrue(unhandledStopped)

                // 3b. Unrecognized still-open dialog (NoDialogDetected + isDialogVisible=true): must keep picks, never Reset+Back.
                var visibleDialogCancelCalls = 0
                val visibleDialogHarness =
                    buildHarness(
                        confirmSeam =
                            object : com.steve1316.uma_android_automation.types.SkillList.ConfirmAndExitSeam {
                                override fun foregroundGeneration(): Long = 1L
                                override fun ownUiInFront(): Boolean = false
                                override fun clickConfirm(): Boolean = true
                                override fun waitAfterConfirm() {}
                                override fun handleDialogStep(): DialogHandlerResult = DialogHandlerResult.NoDialogDetected
                                override fun isDialogVisible(): Boolean = true
                                override fun clickBack(): Boolean = true
                                override fun waitAfterBack() {}
                                override fun waitSettle() {}
                                override fun isStillOnSkillListOrDialog(): Boolean = true
                                override fun isCleanSkillListWithoutDialog(): Boolean = true
                                override fun isNothingSelected(): Boolean = true
                                override fun isStopped(): Boolean = false
                                override fun onConfirmFailed(maxAttempts: Int) {}
                            },
                        onCancel = {
                            visibleDialogCancelCalls++
                            true
                        },
                    )
                var visibleDialogStopped = false
                for (tick in 1..6) {
                    try {
                        visibleDialogHarness.campaign.handleCareerEndSkillListTick()
                    } catch (_: InterruptedException) {
                        visibleDialogStopped = true
                        break
                    }
                }
                assertEquals(0, visibleDialogCancelCalls, "still-open unrecognized dialog must never fall back to Reset and Back")
                assertTrue(isUnverified(visibleDialogHarness.campaign))
                assertTrue(visibleDialogStopped)

                // 4. Positive empty-selection case (Confirm lands cleanly with foreground unchanged, no dialog handled/unhandled/visible, still on Skill List):
                // falls back to Reset and Back and clears unverified without buying twice.
                var emptyCancelCalls = 0
                val emptyHarness =
                    buildHarness(
                        confirmSeam =
                            object : com.steve1316.uma_android_automation.types.SkillList.ConfirmAndExitSeam {
                                override fun foregroundGeneration(): Long = 1L
                                override fun ownUiInFront(): Boolean = false
                                override fun clickConfirm(): Boolean = true
                                override fun waitAfterConfirm() {}
                                override fun handleDialogStep(): DialogHandlerResult = DialogHandlerResult.NoDialogDetected
                                override fun isDialogVisible(): Boolean = false
                                override fun clickBack(): Boolean = true
                                override fun waitAfterBack() {}
                                override fun waitSettle() {}
                                override fun isStillOnSkillListOrDialog(): Boolean = true
                                override fun isCleanSkillListWithoutDialog(): Boolean = true
                                override fun isNothingSelected(): Boolean = true
                                override fun isStopped(): Boolean = false
                                override fun onConfirmFailed(maxAttempts: Int) {}
                            },
                        onCancel = {
                            emptyCancelCalls++
                            true
                        },
                    )
                emptyHarness.campaign.handleCareerEndSkillListTick()
                assertEquals(1, emptyCancelCalls, "confirmed empty selection must recover via Reset and Back")
                assertFalse(isUnverified(emptyHarness.campaign), "recovered empty selection must clear unverified flag")
                assertTrue(emptyHarness.trainee.ownedSkillNames.isEmpty(), "empty-selection fallback must not fabricate a second purchase commit")

                // 4b. Confirm taps are accepted but swallowed (dead input, frozen game) while the picks are still selected: no Reset, stop at bound.
                var swallowedCancelCalls = 0
                val swallowedHarness =
                    buildHarness(
                        confirmSeam =
                            object : com.steve1316.uma_android_automation.types.SkillList.ConfirmAndExitSeam {
                                override fun foregroundGeneration(): Long = 1L
                                override fun ownUiInFront(): Boolean = false
                                override fun clickConfirm(): Boolean = true
                                override fun waitAfterConfirm() {}
                                override fun handleDialogStep(): DialogHandlerResult = DialogHandlerResult.NoDialogDetected
                                override fun isDialogVisible(): Boolean = false
                                override fun clickBack(): Boolean = true
                                override fun waitAfterBack() {}
                                override fun waitSettle() {}
                                override fun isStillOnSkillListOrDialog(): Boolean = true
                                override fun isCleanSkillListWithoutDialog(): Boolean = true
                                override fun isStopped(): Boolean = false
                                override fun onConfirmFailed(maxAttempts: Int) {}
                            },
                        onCancel = {
                            swallowedCancelCalls++
                            true
                        },
                    )
                var swallowedStopped = false
                for (tick in 1..6) {
                    try {
                        swallowedHarness.campaign.handleCareerEndSkillListTick()
                    } catch (_: InterruptedException) {
                        swallowedStopped = true
                        break
                    }
                }
                assertEquals(0, swallowedCancelCalls, "accepted Confirm taps without a dialog must not Reset picks that are still selected")
                assertTrue(isUnverified(swallowedHarness.campaign), "swallowed Confirm taps must keep unverified picks pending")
                assertTrue(swallowedStopped, "swallowed Confirm taps must stop at the retry bound")
                assertTrue(swallowedHarness.trainee.ownedSkillNames.isEmpty())

                // 5. Late skills_learned after Back commits staged purchases once without double-confirming or calling cancelAndExit.
                var lateStep = 0
                var lateConfirmTaps = 0
                var lateCancelCalls = 0
                var lateExited = false
                val lateHarness =
                    buildHarness(
                        confirmSeam =
                            object : com.steve1316.uma_android_automation.types.SkillList.ConfirmAndExitSeam {
                                override fun foregroundGeneration(): Long = 1L
                                override fun ownUiInFront(): Boolean = false
                                override fun clickConfirm(): Boolean {
                                    lateConfirmTaps++
                                    return true
                                }
                                override fun waitAfterConfirm() {}
                                override fun handleDialogStep(): DialogHandlerResult {
                                    lateStep++
                                    return when (lateStep) {
                                        1 -> DialogHandlerResult.Handled(com.steve1316.uma_android_automation.components.DialogSkillListConfirmation)
                                        3 -> DialogHandlerResult.Handled(com.steve1316.uma_android_automation.components.DialogSkillsLearned)
                                        else -> DialogHandlerResult.NoDialogDetected
                                    }
                                }
                                override fun isDialogVisible(): Boolean = false
                                override fun clickBack(): Boolean {
                                    if (lateStep >= 3) lateExited = true
                                    return true
                                }
                                override fun waitAfterBack() {}
                                override fun waitSettle() {}
                                override fun isStillOnSkillListOrDialog(): Boolean = !lateExited
                                override fun isCleanSkillListWithoutDialog(): Boolean = !lateExited
                                override fun isStopped(): Boolean = false
                                override fun onConfirmFailed(maxAttempts: Int) {}
                            },
                        onCancel = {
                            lateCancelCalls++
                            true
                        },
                    )
                lateHarness.campaign.handleCareerEndSkillListTick()
                assertEquals(0, lateCancelCalls)
                assertEquals(1, lateConfirmTaps, "server-committed purchase must never tap Confirm a second time")
                assertFalse(isUnverified(lateHarness.campaign))
                assertTrue("Professor of Curvature" in lateHarness.trainee.ownedSkillNames)
            } finally {
                com.steve1316.automation_library.utils.BotService.isRunning = prevRunning
                com.steve1316.uma_android_automation.StartModule.queueStopRequested = prevStop
                com.steve1316.uma_android_automation.StartModule.queueSkipRequested = prevSkip
            }
        }

        /** [Campaign] allocated without its constructor, with [plan] in place of the real skill plan. */
        private inner class LearnScreenRun(game: Game) : Campaign(game) {
            var plan: () -> Boolean = { true }

            override fun handleSkillListScreen(skillPlanName: String?, trigger: SkillCheckTrigger?): Boolean = plan()
        }

        @Test
        fun `a run that finds picks an earlier attempt left on the Learn screen neither resets nor plans over them`() {
            val start = com.steve1316.uma_android_automation.StartModule
            val unsafeClass = Class.forName("sun.misc.Unsafe")
            val theUnsafe = unsafeClass.getDeclaredField("theUnsafe").apply { isAccessible = true }.get(null)
            val allocate = unsafeClass.getMethod("allocateInstance", Class::class.java)
            val context = object : android.content.ContextWrapper(null) {}
            val game = allocate.invoke(theUnsafe, Game::class.java) as Game
            Game::class.java.getDeclaredField("myContext").apply { isAccessible = true }.set(game, context)

            var selected = false
            var confirmLands = false
            var stopOnLook = false
            var looks: MutableList<Boolean>? = null
            var resets = 0
            var confirms = 0

            fun field(type: Class<*>, name: String) = type.getDeclaredField(name).apply { isAccessible = true }

            fun newRun(planRuns: MutableList<String>, stagesPicks: Boolean, entryAttempts: Int = 0): Campaign {
                val skillList = allocate.invoke(theUnsafe, com.steve1316.uma_android_automation.types.SkillList::class.java) as com.steve1316.uma_android_automation.types.SkillList
                skillList.testConfirmSeam =
                    object : com.steve1316.uma_android_automation.types.SkillList.ConfirmAndExitSeam {
                        override fun foregroundGeneration(): Long = 1L

                        override fun ownUiInFront(): Boolean = false

                        override fun clickConfirm(): Boolean {
                            confirms++
                            return true
                        }

                        override fun waitAfterConfirm() {}

                        override fun handleDialogStep(): DialogHandlerResult {
                            if (!confirmLands || !selected) return DialogHandlerResult.NoDialogDetected
                            selected = false
                            return DialogHandlerResult.Handled(com.steve1316.uma_android_automation.components.DialogSkillsLearned)
                        }

                        override fun isDialogVisible(): Boolean = false

                        override fun clickBack(): Boolean = true

                        override fun waitAfterBack() {}

                        override fun waitSettle() {}

                        override fun isStillOnSkillListOrDialog(): Boolean = !confirmLands

                        override fun isCleanSkillListWithoutDialog(): Boolean = true

                        override fun isNothingSelected(): Boolean {
                            if (stopOnLook) start.queueStopRequested = true
                            return looks?.removeFirstOrNull() ?: !selected
                        }

                        override fun isStopped(): Boolean = start.queueStopRequested

                        override fun onConfirmFailed(maxAttempts: Int) {}
                    }
                skillList.testCancelAndExit = {
                    resets++
                    selected = false
                    true
                }
                val skillPlan = allocate.invoke(theUnsafe, SkillPlan::class.java) as SkillPlan
                field(SkillPlan::class.java, "stagedSessionBuys").set(skillPlan, mutableListOf<StagedSkillBuy>())
                val campaign = allocate.invoke(theUnsafe, LearnScreenRun::class.java) as LearnScreenRun
                campaign.plan = {
                    planRuns += "plan"
                    if (stagesPicks) {
                        // What SkillPlan.start does from its first tap to a Confirm that never lands.
                        start.setSkillPicksPending(context, true)
                        selected = true
                    }
                    field(SkillPlan::class.java, "lastSpendOutcome").set(skillPlan, if (stagesPicks) SkillSpendOutcome.COMMIT_UNVERIFIED else SkillSpendOutcome.NOTHING_TO_BUY)
                    !stagesPicks
                }
                field(DialogHandler::class.java, "game").set(campaign, game)
                field(Campaign::class.java, "maxCareerEndExitAttempts").setInt(campaign, 5)
                field(Campaign::class.java, "careerEndEntryAttempts").setInt(campaign, entryAttempts)
                field(Campaign::class.java, "careerEndScreenChecker\$delegate").set(campaign, lazyOf(skillList))
                field(Campaign::class.java, "skillPlan").set(campaign, skillPlan)
                return campaign
            }

            /** Ticks until the run stops itself; null when it is still going after [ticks]. */
            fun play(run: Campaign, ticks: Int): String? {
                repeat(ticks) {
                    try {
                        run.handleCareerEndSkillListTick()
                    } catch (e: InterruptedException) {
                        return e.message
                    }
                }
                return null
            }

            val prevRunning = com.steve1316.automation_library.utils.BotService.isRunning
            val prevStop = start.queueStopRequested
            val prevSkip = start.queueSkipRequested
            val prevKey = start.queueStopKey
            val prevReason = start.queueStopReason

            fun clearStop() {
                start.queueStopRequested = false
                start.queueStopKey = null
                start.queueStopReason = null
            }
            try {
                com.steve1316.automation_library.utils.BotService.isRunning = true
                start.queueSkipRequested = false
                start.testQueueState = mutableMapOf()
                clearStop()

                // The first attempt stages picks and gives up after five dead Confirm ticks.
                val firstPlans = mutableListOf<String>()
                assertNotNull(play(newRun(firstPlans, stagesPicks = true), 7), "the first attempt must stop at its bound")
                assertEquals(listOf("plan"), firstPlans)
                assertNull(start.queueStopKey, "the bound itself is an ordinary run error the queue retries")
                assertTrue(selected)

                // The retry is a new run on the same screen.
                confirms = 0
                val retryPlans = mutableListOf<String>()
                val retryStop = play(newRun(retryPlans, stagesPicks = false), 7)
                assertEquals(emptyList<String>(), retryPlans, "the retry must not plan over picks it did not make")
                assertEquals(0, resets, "the retry must not Reset the kept picks")
                assertEquals(0, confirms, "the retry must not Confirm picks it cannot account for")
                assertEquals("CAREER_END_PICKS_KEPT", start.queueStopKey)
                assertEquals(start.queueStopReason, retryStop)
                assertTrue(start.queueStopRequested, "the queue must stop instead of retrying again")

                // Start pressed again with the picks still there, also after a kill (only the saved row and the screen are left): same answer.
                clearStop()
                assertNotNull(play(newRun(retryPlans, stagesPicks = false), 7))
                assertEquals("CAREER_END_PICKS_KEPT", start.queueStopKey)
                assertEquals(0, resets + retryPlans.size)

                // The player's Stop during the looks stays the player's stop, and the picks stay known.
                clearStop()
                stopOnLook = true
                assertNotNull(play(newRun(retryPlans, stagesPicks = false), 1))
                stopOnLook = false
                assertNull(start.queueStopKey, "not the bot's own stop")
                assertNull(start.queueStopReason)
                assertTrue(start.skillPicksPending(context))
                assertEquals(0, resets + retryPlans.size)

                // Two empty looks between looks that show a pick are no proof.
                clearStop()
                looks = mutableListOf(true, true, false, true, true, false)
                assertNotNull(play(newRun(retryPlans, stagesPicks = false), 1))
                assertEquals("CAREER_END_PICKS_KEPT", start.queueStopKey)

                // Once the screen itself shows no pick (bought or reset by hand), the plan runs as usual, also when the first look is a fading screen.
                clearStop()
                selected = false
                looks = mutableListOf(false, true, true, true)
                assertNull(play(newRun(retryPlans, stagesPicks = false), 1))
                assertEquals(listOf("plan"), retryPlans)
                assertNull(start.queueStopKey)
                assertFalse(start.skillPicksPending(context), "nothing is pending after a plan that left no pick")

                // A Learn screen this run opened from the End screen starts empty, whatever an older run left behind.
                start.setSkillPicksPending(context, true)
                selected = true
                looks = null
                assertNull(play(newRun(retryPlans, stagesPicks = false, entryAttempts = 1), 1))
                assertEquals(listOf("plan", "plan"), retryPlans)

                // Without pending picks of the bot's own, a direct start on the Learn screen is unchanged.
                assertFalse(start.skillPicksPending(context))
                assertNull(play(newRun(retryPlans, stagesPicks = false), 1))
                assertEquals(3, retryPlans.size)

                // A Confirm retry that lands ends the picks for later runs too.
                val stagingRun = newRun(mutableListOf(), stagesPicks = true)
                assertNull(play(stagingRun, 1))
                assertTrue(start.skillPicksPending(context))
                confirmLands = true
                assertNull(play(stagingRun, 1))
                assertFalse(start.skillPicksPending(context), "bought picks are not pending")
            } finally {
                start.testQueueState = null
                com.steve1316.automation_library.utils.BotService.isRunning = prevRunning
                start.queueStopRequested = prevStop
                start.queueSkipRequested = prevSkip
                start.queueStopKey = prevKey
                start.queueStopReason = prevReason
            }
        }

        @Test
        fun `the career-end plan marks its picks pending before the first buy tap`() {
            val source = File("src/main/java/com/steve1316/uma_android_automation/bot/SkillPlan.kt").readText().replace("\r\n", "\n")
            val body = source.substringAfter("    fun start(skillPlanName").substringBefore("\n    internal fun stageUnverifiedCommitSnapshot")
            val mark = body.indexOf("if (bIsCareerComplete) StartModule.setSkillPicksPending(game.myContext, true)")
            assertTrue(mark in 0 until body.indexOf("onSkillListEntryDetected("), "a kill between a tap and the mark would lose the picks")
        }

        @Test
        fun `commitStagedPurchasesOnRetry refreshes trainee skillPoints and lastSessionEvidence so Adaptive finalization approves Finish`() {
            val unsafeClass = Class.forName("sun.misc.Unsafe")
            val theUnsafe = unsafeClass.getDeclaredField("theUnsafe").apply { isAccessible = true }.get(null)
            val allocate = unsafeClass.getMethod("allocateInstance", Class::class.java)

            val trainee = com.steve1316.uma_android_automation.types.Trainee().apply { skillPoints = 400 }
            val skillList = allocate.invoke(theUnsafe, com.steve1316.uma_android_automation.types.SkillList::class.java) as com.steve1316.uma_android_automation.types.SkillList
            var drainStep = 0
            var exited = false
            skillList.testConfirmSeam =
                object : com.steve1316.uma_android_automation.types.SkillList.ConfirmAndExitSeam {
                    override fun foregroundGeneration(): Long = 1L
                    override fun ownUiInFront(): Boolean = false
                    override fun clickConfirm(): Boolean = true
                    override fun waitAfterConfirm() {}
                    override fun handleDialogStep(): DialogHandlerResult {
                        drainStep++
                        return when (drainStep) {
                            1 -> DialogHandlerResult.Handled(com.steve1316.uma_android_automation.components.DialogSkillListConfirmation)
                            2 -> DialogHandlerResult.Handled(com.steve1316.uma_android_automation.components.DialogSkillsLearned)
                            else -> DialogHandlerResult.NoDialogDetected
                        }
                    }
                    override fun isDialogVisible(): Boolean = false
                    override fun clickBack(): Boolean {
                        exited = true
                        return true
                    }
                    override fun waitAfterBack() {}
                    override fun waitSettle() {}
                    override fun isStillOnSkillListOrDialog(): Boolean = !exited
                    override fun isCleanSkillListWithoutDialog(): Boolean = !exited
                    override fun isStopped(): Boolean = false
                    override fun onConfirmFailed(maxAttempts: Int) {}
                }
            skillList.testCancelAndExit = { error("successful confirm retry must not call cancelAndExit") }

            val campaign = allocate.invoke(theUnsafe, com.steve1316.uma_android_automation.bot.campaigns.UraFinale::class.java) as Campaign
            Campaign::class.java.getDeclaredField("trainee").apply { isAccessible = true }.set(campaign, trainee)
            Campaign::class.java.getDeclaredField("bCareerEndSkillsHandled").apply { isAccessible = true }.setBoolean(campaign, true)
            Campaign::class.java.getDeclaredField("bCareerEndSkillsCommitUnverified").apply { isAccessible = true }.setBoolean(campaign, true)
            Campaign::class.java.getDeclaredField("careerEndExitAttempts").apply { isAccessible = true }.setInt(campaign, 0)
            Campaign::class.java.getDeclaredField("maxCareerEndExitAttempts").apply { isAccessible = true }.setInt(campaign, 5)
            Campaign::class.java.getDeclaredField("careerEndScreenChecker\$delegate").apply { isAccessible = true }.set(campaign, lazyOf(skillList))

            val skillPlan = allocate.invoke(theUnsafe, SkillPlan::class.java) as SkillPlan
            SkillPlan::class.java.getDeclaredField("campaign").apply { isAccessible = true }.set(skillPlan, campaign)
            SkillPlan::class.java.getDeclaredField("stagedSessionBuys").apply { isAccessible = true }.set(
                skillPlan,
                mutableListOf(StagedSkillBuy("Professor of Curvature", spSpent = 340, isGold = true)),
            )
            // Initial COMMIT_UNVERIFIED pass left stale pre-spend evidence at 400 SP.
            val staleUnverifiedEvidence =
                FinalizeEvidence(
                    sessionOutcome = SkillSpendOutcome.COMMIT_UNVERIFIED,
                    trigger = SkillCheckTrigger.CAREER_COMPLETE,
                    planKey = "careerComplete",
                    scanComplete = true,
                    plannerComplete = false,
                    confirmationComplete = false,
                    fallbackAttempted = true,
                    verifiedRemainingSp = 400,
                    eligibleCandidateCount = 1,
                    affordableEligibleCandidateCount = 1,
                    cheapestAffordableEligibleName = "Corner Adept",
                    cheapestAffordableEligiblePrice = 120,
                    cheapestEligiblePrice = 120,
                    excludedByReason = emptyMap(),
                    timestampMs = 1_000L,
                )
            SkillPlan::class.java.getDeclaredField("lastSessionEvidence").apply { isAccessible = true }.set(skillPlan, staleUnverifiedEvidence)
            skillPlan.stageUnverifiedCommitSnapshot(
                spAfterConfirm = 60,
                committedEvidence =
                    FinalizeEvidence(
                        sessionOutcome = SkillSpendOutcome.COMMITTED,
                        trigger = SkillCheckTrigger.CAREER_COMPLETE,
                        planKey = "careerComplete",
                        scanComplete = true,
                        plannerComplete = true,
                        confirmationComplete = true,
                        fallbackAttempted = true,
                        verifiedRemainingSp = 60,
                        eligibleCandidateCount = 1,
                        affordableEligibleCandidateCount = 0,
                        cheapestAffordableEligibleName = null,
                        cheapestAffordableEligiblePrice = null,
                        cheapestEligiblePrice = 120,
                        excludedByReason = emptyMap(),
                        timestampMs = 1_000L,
                    ),
            )
            Campaign::class.java.getDeclaredField("skillPlan").apply { isAccessible = true }.set(campaign, skillPlan)

            val prevRunning = com.steve1316.automation_library.utils.BotService.isRunning
            val prevStop = com.steve1316.uma_android_automation.StartModule.queueStopRequested
            val prevSkip = com.steve1316.uma_android_automation.StartModule.queueSkipRequested
            try {
                com.steve1316.automation_library.utils.BotService.isRunning = true
                com.steve1316.uma_android_automation.StartModule.queueStopRequested = false
                com.steve1316.uma_android_automation.StartModule.queueSkipRequested = false

                campaign.handleCareerEndSkillListTick()
            } finally {
                com.steve1316.automation_library.utils.BotService.isRunning = prevRunning
                com.steve1316.uma_android_automation.StartModule.queueStopRequested = prevStop
                com.steve1316.uma_android_automation.StartModule.queueSkipRequested = prevSkip
            }

            assertEquals(60, trainee.skillPoints, "retry commit must update trainee.skillPoints to spAfterConfirm")
            val evidence = skillPlan.lastSessionEvidence
            assertEquals(SkillSpendOutcome.COMMITTED, evidence?.sessionOutcome)
            assertEquals(true, evidence?.plannerComplete)
            assertEquals(true, evidence?.confirmationComplete)
            assertEquals(60, evidence?.verifiedRemainingSp)

            val evalFirst =
                evaluateCareerFinalization(
                    mode = SkillSpendMode.ADAPTIVE,
                    detailsSp = 60,
                    evidence = evidence,
                    retryUsed = false,
                )
            assertEquals(
                FinalizeDecision.FINISH,
                evalFirst.decision,
                "Adaptive finalization must approve Finish after a confirmed retry instead of forcing a second skill pass (${evalFirst.reason})",
            )
            val evalAfterRetry =
                evaluateCareerFinalization(
                    mode = SkillSpendMode.ADAPTIVE,
                    detailsSp = 60,
                    evidence = evidence,
                    retryUsed = true,
                )
            assertEquals(
                FinalizeDecision.FINISH,
                evalAfterRetry.decision,
                "Adaptive finalization with retryUsed=true must approve Finish instead of UNSPENT_SKILL_POINTS BLOCK (${evalAfterRetry.reason})",
            )
        }
    }

    @Nested
    @DisplayName("Ready to evolve")
    inner class ReadyToEvolve {
        private val settings =
            SkillPlanSettings(
                bIsEnabled = true,
                strategy = SpendingStrategy.DEFAULT,
                bEnableBuyInheritedUniqueSkills = true,
                bEnableBuyNegativeSkills = true,
                skillNames = listOf("Planned"),
                bBuyReadyToEvolve = true,
            )

        private fun candidates(readyPrice: Int): List<SkillCandidate> =
            listOf(
                SkillCandidate("Negative", price = 50, evaluationPoints = 20, isNegative = true),
                SkillCandidate("Unique", price = 90, evaluationPoints = 60, isInheritedUnique = true),
                SkillCandidate("Planned", price = 100, evaluationPoints = 80, isUserPlanned = true),
                SkillCandidate("Ready", price = readyPrice, evaluationPoints = 90, isReadyToEvolve = true),
            )

        @Test
        fun `buys ready-to-evolve skills before negatives, inherited uniques, and planned skills`() {
            val result = calculateCommonPurchases(candidates(220), 300, settings)
            assertEquals(listOf("Ready", "Negative"), result.map { it.first })
        }

        @Test
        fun `skips ready-to-evolve ranking when the setting is off`() {
            val result = calculateCommonPurchases(candidates(220), 300, settings.copy(bBuyReadyToEvolve = false))
            assertEquals(listOf("Negative", "Unique", "Planned"), result.map { it.first })
        }

        @Test
        fun `ready-to-evolve skills respect the budget`() {
            val result = calculateCommonPurchases(candidates(340), 300, settings)
            assertFalse(result.any { it.first == "Ready" })
        }
    }

    @Nested
    @DisplayName("Grandmasters mid-career velocity ramp and group progress parsing")
    inner class GrandmastersVelocityRampTests {
        private fun velSkill(id: Int, name: String, iconId: Int = 20011, cost: Int = 160): SkillData =
            SkillData(
                id = id,
                name = name,
                description = "Increase velocity.",
                iconId = iconId,
                cost = cost,
                evalPt = 217,
                condition = "",
                precondition = "",
                bIsInheritedUnique = false,
                communityTier = 1,
                upgrade = null,
                downgrade = null,
            )

        private val chains: Map<String, List<String>> =
            mapOf(
                "Medium Straightaways ○" to listOf("Medium Straightaways ○", "Medium Straightaways ◎"),
                "Medium Straightaways ◎" to listOf("Medium Straightaways ○", "Medium Straightaways ◎"),
                "Fast-Paced" to listOf("Fast-Paced", "Escape Artist"),
                "Escape Artist" to listOf("Fast-Paced", "Escape Artist"),
            )

        private val skillTable: Map<String, SkillData> =
            mapOf(
                "Medium Straightaways ○" to velSkill(201102, "Medium Straightaways ○", cost = 100),
                "Medium Straightaways ◎" to velSkill(201101, "Medium Straightaways ◎", cost = 110),
                "Fast-Paced" to velSkill(200542, "Fast-Paced", cost = 180),
                "Escape Artist" to velSkill(200541, "Escape Artist", iconId = 20012, cost = 180),
                "Straightaway Adept" to velSkill(200362, "Straightaway Adept", cost = 170),
                "Up-Tempo" to velSkill(200722, "Up-Tempo", cost = 160),
                "Playtime's Over!" to velSkill(201661, "Playtime's Over!", cost = 160),
                "Graceful Gait" to velSkill(202532, "Graceful Gait", cost = 180),
                "Corner Adept ○" to velSkill(200332, "Corner Adept ○", cost = 180),
                "Firm Conditions ○" to
                    SkillData(200152, "Firm Conditions ○", "Increase performance on firm ground.", 10031, 90, 129, "", "", false, 0, 200151, 200153),
            )

        @Test
        fun `same-chain circle, double-circle, and gold count as one velocity stack and never upgrade mid-career`() {
            // Owning ○ + ◎ + Gold of only 2 distinct chains yields 2, never 4.
            val owned = setOf("Medium Straightaways ○", "Medium Straightaways ◎", "Fast-Paced", "Escape Artist", "Firm Conditions ○")
            assertEquals(2, SkillPlan.countDistinctVelocityChains(owned, { skillTable[it] }, chains))

            // Attempting to pick upgrades of already-owned chains or two tiers of one chain is blocked.
            val candidates =
                listOf(
                    SkillPlan.VelocityRampCandidate("Medium Straightaways ◎", price = 66, discount = 0.4, evaluationPoints = 174, priorityIndex = 0, isVelocity = true),
                    SkillPlan.VelocityRampCandidate("Escape Artist", price = 108, discount = 0.4, evaluationPoints = 508, priorityIndex = 1, isVelocity = true),
                    SkillPlan.VelocityRampCandidate("Straightaway Adept", price = 102, discount = 0.4, evaluationPoints = 217, priorityIndex = 2, isVelocity = true),
                    SkillPlan.VelocityRampCandidate("Up-Tempo", price = 112, discount = 0.3, evaluationPoints = 217, priorityIndex = 3, isVelocity = true),
                    SkillPlan.VelocityRampCandidate("Playtime's Over!", price = 112, discount = 0.3, evaluationPoints = 217, priorityIndex = 4, isVelocity = true),
                    SkillPlan.VelocityRampCandidate("Graceful Gait", price = 108, discount = 0.4, evaluationPoints = 217, priorityIndex = 5, isVelocity = true),
                )
            val picks =
                SkillPlan.selectGrandmastersMidCareerVelocitySkills(
                    candidates = candidates,
                    ownedSkillNames = owned,
                    skillDataOf = { skillTable[it] },
                    upgradeChains = chains,
                    budget = 1000,
                    day = 28,
                )
            // 2 already owned -> buys at most 3 distinct new chains, prioritizing 40% discounted cheapest first, skipping ◎/Gold of owned chains.
            assertEquals(listOf("Straightaway Adept", "Graceful Gait", "Up-Tempo"), picks.map { it.first })
        }

        @Test
        fun `before day 36 only discounted velocity skills are bought and from day 36 unhinted fallback completes the 5-chain cap`() {
            val candidates =
                listOf(
                    SkillPlan.VelocityRampCandidate("Straightaway Adept", price = 102, discount = 0.4, evaluationPoints = 217, priorityIndex = 0, isVelocity = true),
                    SkillPlan.VelocityRampCandidate("Fast-Paced", price = 180, discount = 0.0, evaluationPoints = 217, priorityIndex = 1, isVelocity = true),
                    SkillPlan.VelocityRampCandidate("Escape Artist", price = 180, discount = 0.0, evaluationPoints = 508, priorityIndex = 2, isVelocity = true),
                    SkillPlan.VelocityRampCandidate("Up-Tempo", price = 112, discount = 0.3, evaluationPoints = 217, priorityIndex = 3, isVelocity = true),
                    SkillPlan.VelocityRampCandidate("Graceful Gait", price = 180, discount = 0.0, evaluationPoints = 217, priorityIndex = 4, isVelocity = true),
                )
            val earlyPicks =
                SkillPlan.selectGrandmastersMidCareerVelocitySkills(
                    candidates = candidates,
                    ownedSkillNames = emptySet(),
                    skillDataOf = { skillTable[it] },
                    upgradeChains = chains,
                    budget = 600,
                    day = 22,
                )
            assertEquals(listOf("Straightaway Adept", "Up-Tempo"), earlyPicks.map { it.first }, "early turn skips 0% unhinted skills")

            // On day 36 with 3 already owned, unhinted fallback buys only 2 distinct chains (never both Fast-Paced and Escape Artist from the same chain).
            val latePicks =
                SkillPlan.selectGrandmastersMidCareerVelocitySkills(
                    candidates = candidates,
                    ownedSkillNames = setOf("Straightaway Adept", "Up-Tempo", "Playtime's Over!"),
                    skillDataOf = { skillTable[it] },
                    upgradeChains = chains,
                    budget = 900,
                    day = 36,
                )
            assertEquals(listOf("Fast-Paced", "Graceful Gait"), latePicks.map { it.first })
        }

        @Test
        fun `unread date fails closed to discount-only and skips unhinted candidates`() {
            val candidates =
                listOf(
                    SkillPlan.VelocityRampCandidate("Straightaway Adept", price = 102, discount = 0.4, evaluationPoints = 217, priorityIndex = 0, isVelocity = true),
                    SkillPlan.VelocityRampCandidate("Fast-Paced", price = 180, discount = 0.0, evaluationPoints = 217, priorityIndex = 1, isVelocity = true),
                    SkillPlan.VelocityRampCandidate("Up-Tempo", price = 112, discount = 0.3, evaluationPoints = 217, priorityIndex = 2, isVelocity = true),
                    SkillPlan.VelocityRampCandidate("Graceful Gait", price = 180, discount = 0.0, evaluationPoints = 217, priorityIndex = 3, isVelocity = true),
                )
            for (unreadDay in listOf(0, -1)) {
                val picks =
                    SkillPlan.selectGrandmastersMidCareerVelocitySkills(
                        candidates = candidates,
                        ownedSkillNames = emptySet(),
                        skillDataOf = { skillTable[it] },
                        upgradeChains = chains,
                        budget = 1000,
                        day = unreadDay,
                    )
                assertEquals(
                    listOf("Straightaway Adept", "Up-Tempo"),
                    picks.map { it.first },
                    "day $unreadDay must skip 0% unhinted candidates",
                )
            }
        }

        @Test
        fun `evaluationPointRatio breaks ties regardless of input order when discount, price, and priorityIndex match`() {
            val lowEval =
                SkillPlan.VelocityRampCandidate(
                    name = "Graceful Gait",
                    price = 108,
                    discount = 0.4,
                    evaluationPoints = 217,
                    priorityIndex = Int.MAX_VALUE,
                    isVelocity = true,
                )
            val highEval =
                SkillPlan.VelocityRampCandidate(
                    name = "Up-Tempo",
                    price = 108,
                    discount = 0.4,
                    evaluationPoints = 508,
                    priorityIndex = Int.MAX_VALUE,
                    isVelocity = true,
                )
            val lowFirst =
                SkillPlan.selectGrandmastersMidCareerVelocitySkills(
                    candidates = listOf(lowEval, highEval),
                    ownedSkillNames = emptySet(),
                    skillDataOf = { skillTable[it] },
                    upgradeChains = chains,
                    budget = 1000,
                    day = 28,
                )
            val highFirst =
                SkillPlan.selectGrandmastersMidCareerVelocitySkills(
                    candidates = listOf(highEval, lowEval),
                    ownedSkillNames = emptySet(),
                    skillDataOf = { skillTable[it] },
                    upgradeChains = chains,
                    budget = 1000,
                    day = 28,
                )
            assertEquals(listOf("Up-Tempo", "Graceful Gait"), lowFirst.map { it.first })
            assertEquals(listOf("Up-Tempo", "Graceful Gait"), highFirst.map { it.first })
        }

        @Test
        fun `planned velocity candidate beats equal strategy-pool candidate while pool fills remaining slots up to 5`() {
            val poolNames =
                setOf(
                    "Corner Adept ○",
                    "Fast-Paced",
                    "Graceful Gait",
                    "Medium Straightaways ○",
                    "Playtime's Over!",
                )
            val candidates =
                listOf(
                    SkillPlan.VelocityRampCandidate("Corner Adept ○", price = 108, discount = 0.4, evaluationPoints = 217, priorityIndex = Int.MAX_VALUE, isVelocity = true),
                    SkillPlan.VelocityRampCandidate("Fast-Paced", price = 108, discount = 0.4, evaluationPoints = 217, priorityIndex = Int.MAX_VALUE, isVelocity = true),
                    SkillPlan.VelocityRampCandidate("Graceful Gait", price = 108, discount = 0.4, evaluationPoints = 217, priorityIndex = Int.MAX_VALUE, isVelocity = true),
                    SkillPlan.VelocityRampCandidate("Medium Straightaways ○", price = 108, discount = 0.4, evaluationPoints = 217, priorityIndex = Int.MAX_VALUE, isVelocity = true),
                    SkillPlan.VelocityRampCandidate("Playtime's Over!", price = 108, discount = 0.4, evaluationPoints = 217, priorityIndex = Int.MAX_VALUE, isVelocity = true),
                    SkillPlan.VelocityRampCandidate("Up-Tempo", price = 108, discount = 0.4, evaluationPoints = 217, priorityIndex = 0, isVelocity = true),
                )
            val picks =
                SkillPlan.selectGrandmastersMidCareerVelocitySkills(
                    candidates = candidates,
                    ownedSkillNames = emptySet(),
                    skillDataOf = { skillTable[it] },
                    upgradeChains = chains,
                    budget = 1000,
                    day = 28,
                )
            assertEquals(5, picks.size)
            assertEquals("Up-Tempo", picks.first().first)
            assertEquals(5, picks.map { it.first }.distinct().size)
            assertTrue(picks.drop(1).all { it.first in poolNames })
        }

        @Test
        fun `planned velocity candidate beats cheaper more-discounted pool candidate when slots are limited`() {
            val candidates =
                listOf(
                    SkillPlan.VelocityRampCandidate(
                        name = "Straightaway Adept",
                        price = 102,
                        discount = 0.4,
                        evaluationPoints = 217,
                        priorityIndex = Int.MAX_VALUE,
                        isVelocity = true,
                    ),
                    SkillPlan.VelocityRampCandidate(
                        name = "Fast-Paced",
                        price = 162,
                        discount = 0.1,
                        evaluationPoints = 217,
                        priorityIndex = 0,
                        isVelocity = true,
                    ),
                )
            val picks =
                SkillPlan.selectGrandmastersMidCareerVelocitySkills(
                    candidates = candidates,
                    ownedSkillNames = emptySet(),
                    skillDataOf = { skillTable[it] },
                    upgradeChains = chains,
                    budget = 1000,
                    day = 20,
                    targetDistinctChains = 1,
                )
            assertEquals(listOf("Fast-Paced" to 162), picks)
        }

        @Test
        fun `isPlannedSkillSatisfiedByOwned is tier-aware along upgrade chains`() {
            val firmChain = listOf("Firm Conditions ○", "Firm Conditions ◎", "Firm Course Menace")
            val firmChains = firmChain.associateWith { firmChain }

            assertFalse(
                SkillPlan.isPlannedSkillSatisfiedByOwned(
                    skillName = "Firm Conditions ◎",
                    ownedNames = setOf("Firm Conditions ○"),
                    upgradeChains = firmChains,
                ),
            )
            assertTrue(
                SkillPlan.isPlannedSkillSatisfiedByOwned(
                    skillName = "Firm Conditions ○",
                    ownedNames = setOf("Firm Conditions ◎"),
                    upgradeChains = firmChains,
                ),
            )
            assertTrue(
                SkillPlan.isPlannedSkillSatisfiedByOwned(
                    skillName = "Firm Conditions ◎",
                    ownedNames = setOf("Firm Conditions ◎"),
                    upgradeChains = firmChains,
                ),
            )
            assertFalse(
                SkillPlan.isPlannedSkillSatisfiedByOwned(
                    skillName = "Firm Course Menace",
                    ownedNames = setOf("Firm Conditions ◎"),
                    upgradeChains = firmChains,
                ),
            )
            assertTrue(
                SkillPlan.isPlannedSkillSatisfiedByOwned(
                    skillName = "Firm Conditions ○",
                    ownedNames = setOf("Firm Course Menace"),
                    upgradeChains = firmChains,
                ),
            )
            assertTrue(
                SkillPlan.isPlannedSkillSatisfiedByOwned(
                    skillName = "Firm Conditions ◎",
                    ownedNames = setOf("Firm Course Menace"),
                    upgradeChains = firmChains,
                ),
            )
        }

        @Test
        fun `isVelocitySkill rejects debuff inherited unique and accepts positive inherited unique`() {
            val debuffUnique =
                SkillData(
                    id = 90001,
                    name = "Debuff Unique",
                    description = "Decreases velocity of runners behind.",
                    iconId = 20011,
                    cost = 200,
                    evalPt = 180,
                    condition = "",
                    precondition = "",
                    bIsInheritedUnique = true,
                    communityTier = 0,
                    upgrade = null,
                    downgrade = null,
                )
            val positiveUnique =
                SkillData(
                    id = 90002,
                    name = "Positive Unique",
                    description = "Slightly increases velocity on the final corner.",
                    iconId = 20011,
                    cost = 200,
                    evalPt = 180,
                    condition = "",
                    precondition = "",
                    bIsInheritedUnique = true,
                    communityTier = 0,
                    upgrade = null,
                    downgrade = null,
                )
            assertFalse(debuffUnique.bIsNegative)
            assertFalse(positiveUnique.bIsNegative)
            assertFalse(SkillPlan.isVelocitySkill(debuffUnique))
            assertTrue(SkillPlan.isVelocitySkill(positiveUnique))
        }

        @Test
        fun `parseGroupEventProgress extracts valid X slash Y counters and rejects garbage`() {
            assertEquals(0 to 5, parseGroupEventProgress("0/5"))
            assertEquals(1 to 5, parseGroupEventProgress("1 / 5"))
            assertEquals(4 to 5, parseGroupEventProgress(") 4/5"))
            assertEquals(3 to 4, parseGroupEventProgress("Progress 3/4"))
            assertEquals(null, parseGroupEventProgress(")"))
            assertEquals(null, parseGroupEventProgress("6/5"))
            assertEquals(null, parseGroupEventProgress("0/0"))
            assertEquals(null, parseGroupEventProgress("1/11"))
            assertEquals(1 to 5, parseGroupEventProgress("4 1/5"))
            assertEquals(1 to 5, parseGroupEventProgress("1 5"))
        }
    }
}
