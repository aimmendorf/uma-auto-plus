package com.steve1316.uma_android_automation.bot

import com.steve1316.uma_android_automation.utils.FragmentRead
import com.steve1316.uma_android_automation.utils.FragmentStat
import com.steve1316.uma_android_automation.utils.GoddessColor
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test

@DisplayName("Grandmasters Knowledge Tree simulator and verified mechanics")
class GrandmastersKnowledgeTreeTest {
    private val r = GoddessColor.RED
    private val b = GoddessColor.BLUE
    private val y = GoddessColor.YELLOW

    /**
     * Independent brute-force oracle enumerating all 3^k completions of [slots] using only the
     * raw game rule (Slot 1 vs Slot 5; more shards wins; equal counts split 0.5/0.5).
     */
    private fun bruteForceWinProbs(slots: List<GoddessColor?>): Map<GoddessColor, Double> {
        val norm = GrandmastersKnowledgeTree.normalizeSlots(slots)
        val emptyIndices = norm.indices.filter { norm[it] == null }
        val colors = listOf(r, b, y)
        val totals = mutableMapOf(r to 0.0, b to 0.0, y to 0.0)
        val working = norm.toMutableList()
        var branches = 0

        fun dfs(depth: Int) {
            if (depth == emptyIndices.size) {
                branches++
                val s1 = working[0]!!
                val s5 = working[4]!!
                if (s1 == s5) {
                    totals[s1] = totals[s1]!! + 1.0
                } else {
                    val c1 = working.count { it == s1 }
                    val c5 = working.count { it == s5 }
                    when {
                        c1 > c5 -> totals[s1] = totals[s1]!! + 1.0
                        c5 > c1 -> totals[s5] = totals[s5]!! + 1.0
                        else -> {
                            totals[s1] = totals[s1]!! + 0.5
                            totals[s5] = totals[s5]!! + 0.5
                        }
                    }
                }
                return
            }
            val pos = emptyIndices[depth]
            for (c in colors) {
                working[pos] = c
                dfs(depth + 1)
            }
            working[pos] = null
        }

        dfs(0)
        return totals.mapValues { it.value / branches }
    }

    @Nested
    @DisplayName("15-slot topology, duel states, and coin-flip tie honesty")
    inner class TreeResolution {
        @Test
        fun `empty board is OPEN for all three goddesses with exact 1-3 probabilities`() {
            val res = GrandmastersKnowledgeTree.resolve(emptyList())
            assertEquals(GrandmastersResolutionOutcome.INCOMPLETE, res.outcome)
            assertNull(res.guaranteedWinner)
            assertFalse(res.isTie)
            assertEquals(0, res.filledCount)
            assertEquals(8, res.remainingSlots)
            assertTrue(res.crystals.isEmpty())
            for (c in listOf(r, b, y)) {
                assertEquals(GrandmastersDuelKind.OPEN, res.standings[c]?.kind)
                assertEquals(1.0 / 3.0, res.winProbabilities[c]!!, 1e-12)
            }
        }

        @Test
        fun `matching Slot 1 and Slot 5 guarantees that goddess even with 3 slots left`() {
            // Replay-style partial board: Slot 1 = RED, Slots 2-4 = BLUE/YELLOW/BLUE, Slot 5 = RED
            val res = GrandmastersKnowledgeTree.resolve(listOf(r, b, y, b, r))
            assertEquals(GrandmastersResolutionOutcome.SAME_ANCHOR, res.outcome)
            assertEquals(r, res.guaranteedWinner)
            assertFalse(res.isTie)
            assertEquals(GrandmastersDuelKind.SURE, res.standings[r]?.kind)
            assertEquals(GrandmastersDuelKind.OUT, res.standings[b]?.kind)
            assertEquals(GrandmastersDuelKind.OUT, res.standings[y]?.kind)
            assertEquals(1.0, res.winProbabilities[r]!!, 1e-12)
            assertEquals(0.0, res.winProbabilities[b]!!, 1e-12)
            assertEquals(0.0, res.winProbabilities[y]!!, 1e-12)
        }

        @Test
        fun `all 8 slots tied between Slot 1 and Slot 5 resolves as exact 50-50 COIN_FLIP_TIE`() {
            // 3v3 tie (R/B/Y/R/B/Y/R/B), 4v4 tie, and 2v2 tie (4 of the eliminated 3rd color)
            val ties =
                listOf(
                    listOf(r, b, y, r, b, y, r, b) to setOf(r, b),
                    listOf(y, y, y, y, r, r, r, r) to setOf(y, r),
                    listOf(b, y, y, y, r, y, b, r) to setOf(b, r),
                )
            for ((slots, expectedPair) in ties) {
                val res = GrandmastersKnowledgeTree.resolve(slots)
                assertEquals(GrandmastersResolutionOutcome.COIN_FLIP_TIE, res.outcome, "slots=$slots")
                assertTrue(res.isTie)
                assertNull(res.guaranteedWinner, "Tie must never fabricate a deterministic left-anchor winner")
                assertEquals(expectedPair, res.tiedColors)
                for (c in listOf(r, b, y)) {
                    val expectedP = if (c in expectedPair) 0.5 else 0.0
                    assertEquals(expectedP, res.winProbabilities[c]!!, 1e-12)
                }
            }
        }

        @Test
        fun `unbeatable lead before slot 8 resolves as SHARD_MAJORITY and eliminates opponent`() {
            // Slot 1 = YELLOW (4 shards), Slot 5 = RED (1 shard), 2 slots remaining -> diff=3 > 2 -> YELLOW SURE
            val res = GrandmastersKnowledgeTree.resolve(listOf(y, y, y, y, r, b))
            assertEquals(GrandmastersResolutionOutcome.SHARD_MAJORITY, res.outcome)
            assertEquals(y, res.guaranteedWinner)
            assertEquals(GrandmastersDuelKind.SURE, res.standings[y]?.kind)
            assertEquals(GrandmastersDuelKind.OUT, res.standings[r]?.kind)
            assertEquals(GrandmastersDuelKind.OUT, res.standings[b]?.kind)
            assertEquals(1.0, res.winProbabilities[y]!!, 1e-12)
            assertEquals(0.0, res.winProbabilities[r]!!, 1e-12)
        }

        @Test
        fun `derives Row-1 and Row-2 crystals from left parents with tiers 2 and 3`() {
            // 6 slots filled: pairs (1,2)->9(R), (3,4)->10(B), (5,6)->11(Y); Row-2 (9,10)->13(R)
            val res = GrandmastersKnowledgeTree.resolve(listOf(r, y, b, r, y, b))
            assertEquals(
                listOf(
                    GrandmastersCrystal(slot = 9, color = r, bonusTier = 2),
                    GrandmastersCrystal(slot = 10, color = b, bonusTier = 2),
                    GrandmastersCrystal(slot = 11, color = y, bonusTier = 2),
                    GrandmastersCrystal(slot = 13, color = r, bonusTier = 3),
                ),
                res.crystals,
            )
        }

        @Test
        fun `an unreadable null gap stays honestly INCOMPLETE without inventing a winner`() {
            val res = GrandmastersKnowledgeTree.resolve(listOf(r, null, r, r, r, r, r, r))
            assertTrue(GrandmastersKnowledgeTree.hasUnreadableGap(listOf(r, null, r, r, r, r, r, r)))
            assertEquals(GrandmastersResolutionOutcome.INCOMPLETE, res.outcome)
            assertNull(res.guaranteedWinner)
        }
    }

    @Nested
    @DisplayName("exact analytical win probability vs independent brute-force oracle")
    inner class ExactProbabilities {
        @Test
        fun `matches brute-force enumeration to 1e-12 across pre-Slot-5 and post-Slot-5 boards`() {
            val boards =
                listOf(
                    listOf(r),
                    listOf(r, b),
                    listOf(r, b, b),
                    listOf(r, b, y, b),
                    listOf(r, b, y, b, y),
                    listOf(r, b, y, b, b),
                    listOf(r, b, y, r, b, y),
                    listOf(r, b, y, r, b, y, r),
                    listOf(y, b, r, y, b, r, y),
                    listOf(b, b, b, y, r, r),
                )
            for (board in boards) {
                val analytical = GrandmastersKnowledgeTree.computeExactWinProbabilities(board)
                val oracle = bruteForceWinProbs(board)
                val sum = analytical.values.sum()
                assertEquals(1.0, sum, 1e-12, "Probabilities must sum to 1 on $board")
                for (c in listOf(r, b, y)) {
                    assertEquals(oracle[c]!!, analytical[c]!!, 1e-12, "Mismatch for $c on $board")
                }
            }
        }

        @Test
        fun `7-of-8 board with 1-shard lead gives exact 5-6 vs 1-6 win odds`() {
            // R=3, B=2, Y=2 (Slot 1=R, Slot 5=B): R wins on R or Y (2/3), coin-flips on B (1/3 * 0.5) => 5/6
            val res = GrandmastersKnowledgeTree.resolve(listOf(r, b, y, r, b, y, r))
            assertEquals(5.0 / 6.0, res.winProbabilities[r]!!, 1e-12)
            assertEquals(1.0 / 6.0, res.winProbabilities[b]!!, 1e-12)
            assertEquals(0.0, res.winProbabilities[y]!!, 1e-12)
        }
    }

    @Nested
    @DisplayName("transitions, x2 truncation, P&G pending shards, and career-race tempo overflow")
    inner class TransitionsAndTempo {
        @Test
        fun `x2 at 7-of-8 adds 1 shard, overflows 1, and completes the tree`() {
            val board = listOf(r, b, y, r, b, y, r)
            val transition = GrandmastersKnowledgeTree.simulateAdding(board, listOf(b, b))
            assertEquals(1, transition.fragmentsAdded)
            assertEquals(1, transition.fragmentsOverflowed)
            assertTrue(transition.completesTree)
            assertEquals(GrandmastersResolutionOutcome.COIN_FLIP_TIE, transition.after.outcome)
            assertEquals(0.5 - 1.0 / 6.0, transition.winProbDelta[b]!!, 1e-12)
        }

        @Test
        fun `wisdom-ready state blocks all shards and records full overflow`() {
            val fullBoard = listOf(r, r, b, y, r, b, y, r)
            val transition = GrandmastersKnowledgeTree.simulateAdding(fullBoard, listOf(b, b), wisdomBlocking = true)
            assertEquals(0, transition.fragmentsAdded)
            assertEquals(2, transition.fragmentsOverflowed)
            assertFalse(transition.completesTree)
            assertFalse(transition.duelChanged)
        }

        @Test
        fun `Pure Passion P&G training yields 3 expected shards when x2 offered at 5-of-8 or less`() {
            val board = listOf(b, y, r) // 3/8 filled: x2 RED fills slots 4 & 5, P&G pick fills slot 6
            val offer = FragmentRead(color = r, stat = FragmentStat.SPEED, isDouble = true)
            val sim =
                GrandmastersKnowledgeTree.simulateOffer(
                    rawSlots = board,
                    offer = offer,
                    hasProgenitorsAndGuides = true,
                    purePassionActive = true,
                    blueInsightLevel = 2,
                )
            assertEquals(1.0, sim.pgTriggerProbability, 1e-12)
            assertEquals(3.0, sim.expectedFragmentsAdded, 1e-12)
            assertEquals(2, sim.baseTransition.fragmentsAdded)
            // After x2 RED lands in slots 4 & 5, Slot 1 = BLUE vs Slot 5 = RED (B=1 vs R=3, 3 left).
            // Picking RED via P&G pushes R=4 vs B=1 with 2 left -> RED mathematically SURE!
            val pickRed = sim.afterPgPick[r]!!
            assertEquals(3, pickRed.fragmentsAdded)
            assertEquals(GrandmastersResolutionOutcome.SHARD_MAJORITY, pickRed.after.outcome)
            assertEquals(r, pickRed.after.guaranteedWinner)
        }

        @Test
        fun `A Change of Pace with pending training shard places event pick on Slot 5 accurately`() {
            // Board has 3 shards (Slot 1 = RED). Training adds 1 BLUE shard to slot 4 (pending).
            // The event choice then lands directly on Slot 5!
            val preTrainingBoard = listOf(r, y, b)
            val choices =
                GrandmastersKnowledgeTree.simulateAncestorsEventChoices(
                    rawSlots = preTrainingBoard,
                    pendingTrainingShards = listOf(b),
                )
            // Choosing RED locks Slot 5 = RED -> matches Slot 1 = RED -> guaranteed RED immediately!
            assertEquals(GrandmastersResolutionOutcome.SAME_ANCHOR, choices[r]!!.after.outcome)
            assertEquals(r, choices[r]!!.after.guaranteedWinner)
            assertEquals(1.0, choices[r]!!.after.winProbabilities[r]!!, 1e-12)

            // Choosing BLUE puts BLUE in Slot 5 with counts R=1 vs B=3 (3 slots left).
            assertEquals(b, choices[b]!!.after.slot5Color)
            assertEquals(3, choices[b]!!.after.counts[b])
            assertEquals(1, choices[b]!!.after.counts[r])
        }

        @Test
        fun `mandatory career race models exact 2 vs 1 vs 0 fragment tempo overflow`() {
            val atSix = GrandmastersKnowledgeTree.simulateCareerRace(listOf(r, b, y, r, b, y))
            assertEquals(2, atSix.fragmentsGained)
            assertEquals(0, atSix.fragmentsOverflowed)
            assertEquals(1.0, atSix.expectedWinProbabilitiesAfter.values.sum(), 1e-12)

            val atSeven = GrandmastersKnowledgeTree.simulateCareerRace(listOf(r, b, y, r, b, y, r))
            assertEquals(1, atSeven.fragmentsGained)
            assertEquals(1, atSeven.fragmentsOverflowed)
            // Starting at 7/8 with R=3, B=2, Y=2, averaging over the 1 random shard matches exact 5/6 vs 1/6!
            assertEquals(5.0 / 6.0, atSeven.expectedWinProbabilitiesAfter[r]!!, 1e-12)
            assertEquals(1.0 / 6.0, atSeven.expectedWinProbabilitiesAfter[b]!!, 1e-12)

            val atEight = GrandmastersKnowledgeTree.simulateCareerRace(listOf(r, b, y, r, b, y, r, b), wisdomBlocking = true)
            assertEquals(0, atEight.fragmentsGained)
            assertEquals(2, atEight.fragmentsOverflowed)

            val forecast =
                GrandmastersKnowledgeTree.forecastNextCareerRace(
                    currentTurn = 10,
                    rawSlots = listOf(r, b, y, r, b, y, r),
                    mandatoryRaceTurns = listOf(24, 31, 44),
                )
            assertEquals(12, forecast.nextMandatoryRaceTurn)
            assertEquals(2, forecast.turnsUntilRace)
            assertEquals(1, forecast.immediateRaceOverflow)
        }
    }

    @Nested
    @DisplayName("verified Goddess level tables, predetermined energy events, and P&G date scaling")
    inner class MechanicsTables {
        @Test
        fun `Goddess Insight Level passives follow diminishing Lv 1 to 5 curve and hard cap at Lv 5`() {
            val expectedTraining = listOf(0, 5, 8, 11, 13, 15)
            val expectedMarginal = listOf(5, 3, 3, 2, 2, 0)
            for (lv in 0..5) {
                assertEquals(expectedTraining[lv], GrandmastersMechanics.trainingBonusPercent(lv))
                assertEquals(expectedMarginal[lv], GrandmastersMechanics.marginalTrainingBonusPercent(lv))
            }
            assertEquals(15, GrandmastersMechanics.trainingBonusPercent(6))
            assertEquals(0, GrandmastersMechanics.marginalTrainingBonusPercent(6))

            assertEquals(23, GrandmastersMechanics.redEnergyDiscountPercent(5))
            assertEquals(35, GrandmastersMechanics.blueHintRateUpPercent(5))
            assertEquals(25, GrandmastersMechanics.yellowSupportEventEffectUpPercent(5))
            assertEquals(90, GrandmastersMechanics.yellowChainEventChanceUp(5))
            assertTrue(GrandmastersMechanics.pgAfterTrainingChance(2) > GrandmastersMechanics.pgAfterTrainingChance(0))
        }

        @Test
        fun `Red Wisdom energy accounting captures cap waste and next-turn predetermined energy overflow`() {
            // Normal turn at 40/100 energy: captures full +50 energy with zero waste.
            val fullValue = GrandmastersMechanics.evaluateRedWisdomEnergy(currentEnergy = 40, maxEnergy = 100, day = 30)
            assertEquals(50, fullValue.immediateGain)
            assertEquals(0, fullValue.immediateWaste)
            assertEquals(0, fullValue.nextTurnScheduledEnergy)
            assertEquals(50, fullValue.netEffectiveGain)

            // Turn 24 (before Classic New Year +30 & P&G Day Off +19 = +49) at 50/100: Red restores +50 to cap,
            // leaving 0 headroom for turn 25's +49 scheduled energy -> net marginal energy value drops to 1.
            val preNewYear =
                GrandmastersMechanics.evaluateRedWisdomEnergy(
                    currentEnergy = 50,
                    maxEnergy = 100,
                    day = 24,
                    pgDatesUnlocked = true,
                )
            assertEquals(50, preNewYear.immediateGain)
            assertEquals(49, preNewYear.nextTurnScheduledEnergy)
            assertEquals(1, preNewYear.netEffectiveGain)
        }

        @Test
        fun `Progenitors and Guides 5-date energy scaling matches 0LB and MLB values exactly`() {
            assertEquals(5, GrandmastersMechanics.PG_DATES.size)
            assertEquals(listOf(42, 30, 30, 42, 48), GrandmastersMechanics.PG_DATES.map { it.scaledEnergy(limitBreak = 0) })
            assertEquals(listOf(45, 32, 32, 45, 52), GrandmastersMechanics.PG_DATES.map { it.scaledEnergy(limitBreak = 4) })
            assertTrue(GrandmastersMechanics.PG_DATES[1].curesNegativeStatus)
            assertEquals(4, GrandmastersMechanics.PG_DATES[2].maxEnergyBonus)
            assertTrue(GrandmastersMechanics.PG_DATES[4].grantsPurePassion)
        }
    }
}
