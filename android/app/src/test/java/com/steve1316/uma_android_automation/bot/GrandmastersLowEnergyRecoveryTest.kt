package com.steve1316.uma_android_automation.bot

import com.steve1316.uma_android_automation.types.DateMonth
import com.steve1316.uma_android_automation.types.DatePhase
import com.steve1316.uma_android_automation.types.DateYear
import com.steve1316.uma_android_automation.types.GameDate
import com.steve1316.uma_android_automation.types.Mood
import com.steve1316.uma_android_automation.types.StatName
import com.steve1316.uma_android_automation.utils.CustomImageUtils
import com.steve1316.uma_android_automation.utils.FragmentRead
import com.steve1316.uma_android_automation.utils.GoddessColor
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.opencv.core.Point

/**
 * Deterministic behavioral tests for the Grandmasters low-energy weak-Wit recovery gate
 * ([GrandmastersPolicy.evaluateWeakWitRecovery]), deferred Blue/Yellow Wisdom hold wiring
 * ([Training.buildDeferredGrandmastersBoardSummary]), and non-GM / goal-floor / fan controls.
 */
@DisplayName("Grandmasters Low-Energy Weak-Wit Recovery Gate & Controls")
class GrandmastersLowEnergyRecoveryTest {
    private val defaultStatTargets =
        mapOf(
            StatName.SPEED to 1200,
            StatName.STAMINA to 600,
            StatName.POWER to 1100,
            StatName.GUTS to 400,
            StatName.WIT to 700,
        )

    private val defaultStatPrioritization =
        listOf(
            StatName.SPEED,
            StatName.POWER,
            StatName.WIT,
            StatName.STAMINA,
            StatName.GUTS,
        )

    private val classicStats =
        mapOf(
            StatName.SPEED to 520,
            StatName.STAMINA to 360,
            StatName.POWER to 440,
            StatName.GUTS to 240,
            StatName.WIT to 340,
        )

    private fun bar(
        stat: StatName = StatName.WIT,
        color: String = "blue",
        fill: Double = 60.0,
    ): CustomImageUtils.BarFillResult =
        CustomImageUtils.BarFillResult(
            statName = stat,
            fillPercent = fill,
            filledSegments = 3,
            dominantColor = color,
            statBlock = CustomImageUtils.StatBlock(stat.name, Point(100.0, 100.0)),
        )

    private fun option(
        name: StatName,
        statGains: Map<StatName, Int> = mapOf(name to 15),
        failureChance: Int = 0,
        relationshipBars: List<CustomImageUtils.BarFillResult> = emptyList(),
        numRainbow: Int = 0,
        skipReason: String? = null,
    ): Training.TrainingOption =
        Training.TrainingOption(
            name = name,
            statGains = statGains,
            failureChance = failureChance,
            relationshipBars = ArrayList(relationshipBars),
            numRainbow = numRainbow,
            skipReason = skipReason,
        )

    private fun skippedPhysical(
        name: StatName = StatName.SPEED,
        skipReason: String? = Training.SKIP_HIGH_FAILURE_CHANCE,
        failureChance: Int = 35,
        mainGain: Int = 22,
    ): Training.TrainingOption =
        option(
            name = name,
            statGains = mapOf(name to mainGain),
            failureChance = failureChance,
            skipReason = skipReason,
        )

    private fun gmContext(
        turn: Int,
        energy: Int = 30,
        pgDatesUnlocked: Boolean? = false,
        rawSlots: List<GoddessColor?> = listOf(GoddessColor.RED, GoddessColor.BLUE),
    ): GrandmastersPolicyContext =
        GrandmastersPolicyContext(
            turn = turn,
            rawSlots = rawSlots,
            slotsObserved = true,
            goddessLevels = mapOf(GoddessColor.RED to 1, GoddessColor.BLUE to 1, GoddessColor.YELLOW to 1),
            energy = energy,
            mood = Mood.GREAT,
            pgDatesUnlocked = pgDatesUnlocked,
        )

    private fun config(
        day: Int,
        scenario: String = GrandmastersScenario.KEY,
        currentStats: Map<StatName, Int> = classicStats,
        statTargets: Map<StatName, Int> = defaultStatTargets,
        trainingOptions: List<Training.TrainingOption>,
        blacklist: List<StatName?> = emptyList(),
        disableTrainingOnMaxedStat: Boolean = false,
        longGoalStaminaFloor: LongGoalStaminaFloor? = null,
        gmCtx: GrandmastersPolicyContext? = if (GrandmastersScenario.matches(scenario)) gmContext(day) else null,
    ): Training.TrainingConfig =
        Training.TrainingConfig(
            currentStats = currentStats,
            statPrioritization = defaultStatPrioritization,
            statTargets = statTargets,
            currentDate = GameDate(day = day).apply { dayObserved = true },
            scenario = scenario,
            enableRainbowTrainingBonus = true,
            focusOnSparkStatTarget = emptyList(),
            blacklist = blacklist,
            disableTrainingOnMaxedStat = disableTrainingOnMaxedStat,
            trainingOptions = trainingOptions,
            longGoalStaminaFloor = longGoalStaminaFloor,
            grandmastersContext = gmCtx,
        )

    private fun scoreOption(cfg: Training.TrainingConfig, opt: Training.TrainingOption): Double =
        if (cfg.currentDate.bIsPreDebut || cfg.currentDate.year == DateYear.JUNIOR) {
            Training.scoreFriendshipTraining(opt, cfg.scenario)
        } else {
            Training.calculateRawTrainingScore(cfg, opt)
        }

    @Nested
    @DisplayName("Weak Wit recovery vs valuable Wit preservation")
    inner class WeakWitClassification {
        @Test
        fun `positive rainbow evidence survives missing bars and orange bars alone are not Junior bonding`() {
            fun recover(day: Int, wit: Training.TrainingOption) = GrandmastersPolicy.evaluateWeakWitRecovery(
                config(day = day, trainingOptions = listOf(wit)), listOf(wit), listOf(skippedPhysical()), wit, 1.0, 30,
            ).shouldRecover
            assertFalse(recover(42, option(StatName.WIT, mapOf(StatName.WIT to 42), numRainbow = 1)))
            assertTrue(recover(20, option(StatName.WIT, relationshipBars = List(3) { bar(color = "orange") })))
        }

        @Test
        fun `low energy +18 zero-support Wit recovers instead of taking weak Wit`() {
            val wit = option(name = StatName.WIT, statGains = mapOf(StatName.SPEED to 5, StatName.WIT to 18), failureChance = 4)
            val cfg = config(day = 35, trainingOptions = listOf(wit))
            val score = scoreOption(cfg, wit)
            assertTrue(score > 0.0, "Year 2+ +18 zero-support Wit has a positive raw score")

            val decision =
                GrandmastersPolicy.evaluateWeakWitRecovery(
                    config = cfg,
                    eligibleOptions = listOf(wit),
                    skippedOptions = listOf(skippedPhysical(StatName.SPEED)),
                    selected = wit,
                    selectedScore = score,
                    energy = 30,
                )

            assertTrue(decision.shouldRecover)
            assertEquals("zero_support", decision.reason)
            assertEquals(listOf(StatName.SPEED), decision.highFailurePhysicals)
            assertEquals(23, decision.spdPlusWitGain)
            assertEquals(0, decision.supportCount)
        }

        @Test
        fun `weak non-rainbow Wit with supports in Classic recovers`() {
            val wit =
                option(
                    name = StatName.WIT,
                    statGains = mapOf(StatName.SPEED to 6, StatName.WIT to 20),
                    relationshipBars = listOf(bar(), bar(), bar()),
                    numRainbow = 0,
                )
            val cfg = config(day = 42, trainingOptions = listOf(wit))
            val decision =
                GrandmastersPolicy.evaluateWeakWitRecovery(
                    config = cfg,
                    eligibleOptions = listOf(wit),
                    skippedOptions = listOf(skippedPhysical(StatName.POWER)),
                    selected = wit,
                    selectedScore = scoreOption(cfg, wit),
                    energy = 44,
                )

            assertTrue(decision.shouldRecover)
            assertEquals("weak_nonrainbow", decision.reason)
        }

        @Test
        fun `zero-score Wit recovers even with strong gains or rainbow`() {
            val wit =
                option(
                    name = StatName.WIT,
                    statGains = mapOf(StatName.SPEED to 14, StatName.WIT to 36),
                    relationshipBars = listOf(bar(), bar()),
                    numRainbow = 1,
                )
            val cfg = config(day = 42, trainingOptions = listOf(wit), blacklist = listOf(StatName.WIT))
            val score = scoreOption(cfg, wit)
            assertEquals(0.0, score, 1e-9)

            val decision =
                GrandmastersPolicy.evaluateWeakWitRecovery(
                    config = cfg,
                    eligibleOptions = listOf(wit),
                    skippedOptions = listOf(skippedPhysical(StatName.SPEED)),
                    selected = wit,
                    selectedScore = score,
                    energy = 28,
                )

            assertTrue(decision.shouldRecover)
            assertEquals("zero_score", decision.reason)
        }

        @Test
        fun `hard-capped Wit recovers while above-soft-target strong rainbow is preserved`() {
            val witCap = Training.getCurrentStatCap(StatName.WIT, config(day = 66, trainingOptions = emptyList()))

            // Hard-capped (at cap with +0 WIT gain) recovers even if rainbow with Speed side gain.
            val cappedWit =
                option(
                    name = StatName.WIT,
                    statGains = mapOf(StatName.SPEED to 14, StatName.WIT to 0),
                    relationshipBars = listOf(bar(), bar()),
                    numRainbow = 1,
                )
            val cappedCfg =
                config(
                    day = 66,
                    currentStats = classicStats + (StatName.WIT to witCap),
                    trainingOptions = listOf(cappedWit),
                )
            val cappedDecision =
                GrandmastersPolicy.evaluateWeakWitRecovery(
                    config = cappedCfg,
                    eligibleOptions = listOf(cappedWit),
                    skippedOptions = listOf(skippedPhysical(StatName.SPEED)),
                    selected = cappedWit,
                    selectedScore = 10.0,
                    energy = 25,
                )
            assertTrue(cappedDecision.shouldRecover)
            assertEquals("wit_capped", cappedDecision.reason)

            // Above soft target (700) but well below hard cap: must NOT be mistaken for capped.
            val aboveSoftTargetWit =
                option(
                    name = StatName.WIT,
                    statGains = mapOf(StatName.SPEED to 14, StatName.WIT to 34),
                    relationshipBars = listOf(bar(), bar()),
                    numRainbow = 1,
                )
            val softTargetCfg =
                config(
                    day = 66,
                    currentStats = classicStats + (StatName.WIT to 850),
                    statTargets = defaultStatTargets + (StatName.WIT to 700),
                    trainingOptions = listOf(aboveSoftTargetWit),
                )
            val softTargetScore = scoreOption(softTargetCfg, aboveSoftTargetWit)
            assertTrue(softTargetScore > 0.0)
            val softTargetDecision =
                GrandmastersPolicy.evaluateWeakWitRecovery(
                    config = softTargetCfg,
                    eligibleOptions = listOf(aboveSoftTargetWit),
                    skippedOptions = listOf(skippedPhysical(StatName.SPEED)),
                    selected = aboveSoftTargetWit,
                    selectedScore = softTargetScore,
                    energy = 25,
                )
            assertFalse(softTargetDecision.shouldRecover)
            assertEquals("strong_rainbow", softTargetDecision.reason)
        }

        @Test
        fun `strong rainbow threshold is 30 in Junior and 38 in Classic-Senior`() {
            val juniorWeakRainbow =
                option(
                    name = StatName.WIT,
                    statGains = mapOf(StatName.SPEED to 7, StatName.WIT to 22),
                    relationshipBars = listOf(bar()),
                    numRainbow = 1,
                )
            val juniorStrongRainbow =
                juniorWeakRainbow.copy(statGains = mapOf(StatName.SPEED to 8, StatName.WIT to 22))
            val juniorCfg = config(day = 18, trainingOptions = listOf(juniorWeakRainbow))

            val jrWeak =
                GrandmastersPolicy.evaluateWeakWitRecovery(
                    config = juniorCfg,
                    eligibleOptions = listOf(juniorWeakRainbow),
                    skippedOptions = listOf(skippedPhysical(StatName.SPEED)),
                    selected = juniorWeakRainbow,
                    selectedScore = scoreOption(juniorCfg, juniorWeakRainbow),
                    energy = 32,
                )
            assertTrue(jrWeak.shouldRecover)
            assertEquals("weak_rainbow", jrWeak.reason)

            val jrStrong =
                GrandmastersPolicy.evaluateWeakWitRecovery(
                    config = juniorCfg.copy(trainingOptions = listOf(juniorStrongRainbow)),
                    eligibleOptions = listOf(juniorStrongRainbow),
                    skippedOptions = listOf(skippedPhysical(StatName.SPEED)),
                    selected = juniorStrongRainbow,
                    selectedScore = scoreOption(juniorCfg, juniorStrongRainbow),
                    energy = 32,
                )
            assertFalse(jrStrong.shouldRecover)
            assertEquals("strong_rainbow", jrStrong.reason)

            val classicWeakRainbow =
                option(
                    name = StatName.WIT,
                    statGains = mapOf(StatName.SPEED to 9, StatName.WIT to 28),
                    relationshipBars = listOf(bar()),
                    numRainbow = 1,
                )
            val classicStrongRainbow =
                classicWeakRainbow.copy(statGains = mapOf(StatName.SPEED to 10, StatName.WIT to 28))
            val classicCfg = config(day = 35, trainingOptions = listOf(classicWeakRainbow))

            val clWeak =
                GrandmastersPolicy.evaluateWeakWitRecovery(
                    config = classicCfg,
                    eligibleOptions = listOf(classicWeakRainbow),
                    skippedOptions = listOf(skippedPhysical(StatName.SPEED)),
                    selected = classicWeakRainbow,
                    selectedScore = scoreOption(classicCfg, classicWeakRainbow),
                    energy = 32,
                )
            assertTrue(clWeak.shouldRecover)
            assertEquals("weak_rainbow", clWeak.reason)

            val clStrong =
                GrandmastersPolicy.evaluateWeakWitRecovery(
                    config = classicCfg.copy(trainingOptions = listOf(classicStrongRainbow)),
                    eligibleOptions = listOf(classicStrongRainbow),
                    skippedOptions = listOf(skippedPhysical(StatName.SPEED)),
                    selected = classicStrongRainbow,
                    selectedScore = scoreOption(classicCfg, classicStrongRainbow),
                    energy = 32,
                )
            assertFalse(clStrong.shouldRecover)
            assertEquals("strong_rainbow", clStrong.reason)
        }

        @Test
        fun `Junior 3-support Wit bonding is preserved while 2-support non-rainbow recovers`() {
            val wit3Sup =
                option(
                    name = StatName.WIT,
                    statGains = mapOf(StatName.SPEED to 4, StatName.WIT to 14),
                    relationshipBars = listOf(bar(), bar(), bar()),
                    numRainbow = 0,
                )
            val wit2Sup = wit3Sup.copy(relationshipBars = ArrayList(listOf(bar(), bar())))
            val cfg = config(day = 10, trainingOptions = listOf(wit3Sup))

            val preserved =
                GrandmastersPolicy.evaluateWeakWitRecovery(
                    config = cfg,
                    eligibleOptions = listOf(wit3Sup),
                    skippedOptions = listOf(skippedPhysical(StatName.SPEED)),
                    selected = wit3Sup,
                    selectedScore = scoreOption(cfg, wit3Sup),
                    energy = 28,
                )
            assertFalse(preserved.shouldRecover)
            assertEquals("junior_bonding", preserved.reason)

            val recovered =
                GrandmastersPolicy.evaluateWeakWitRecovery(
                    config = cfg.copy(trainingOptions = listOf(wit2Sup)),
                    eligibleOptions = listOf(wit2Sup),
                    skippedOptions = listOf(skippedPhysical(StatName.SPEED)),
                    selected = wit2Sup,
                    selectedScore = scoreOption(cfg, wit2Sup),
                    energy = 28,
                )
            assertTrue(recovered.shouldRecover)
            assertEquals("weak_nonrainbow", recovered.reason)
        }
    }

    @Nested
    @DisplayName("Mixed rejection & physical skip strictness")
    inner class MixedRejection {
        @Test
        fun `recovers when any non-restricted non-blacklisted physical is skipped for high failure chance`() {
            val wit = option(name = StatName.WIT, statGains = mapOf(StatName.SPEED to 4, StatName.WIT to 16))
            val cfg = config(day = 35, trainingOptions = listOf(wit), blacklist = listOf(StatName.POWER))
            val skipped =
                listOf(
                    skippedPhysical(StatName.SPEED, skipReason = Training.SKIP_UNREADABLE_FAILURE_CHANCE, failureChance = -1),
                    skippedPhysical(StatName.STAMINA, skipReason = Training.SKIP_HIGH_FAILURE_CHANCE),
                    skippedPhysical(StatName.POWER, skipReason = Training.SKIP_HIGH_FAILURE_CHANCE),
                    skippedPhysical(StatName.GUTS, skipReason = "${Training.SKIP_HIGH_FAILURE_CHANCE} (risky)"),
                )

            val decision =
                GrandmastersPolicy.evaluateWeakWitRecovery(
                    config = cfg,
                    eligibleOptions = listOf(wit),
                    skippedOptions = skipped,
                    selected = wit,
                    selectedScore = scoreOption(cfg, wit),
                    energy = 30,
                    restrictedStats = setOf(StatName.STAMINA),
                )

            assertTrue(decision.shouldRecover)
            assertEquals(listOf(StatName.GUTS), decision.highFailurePhysicals)
        }

        @Test
        fun `does not recover when no physical was skipped strictly for high failure chance`() {
            val wit = option(name = StatName.WIT, statGains = mapOf(StatName.SPEED to 4, StatName.WIT to 16))
            val cfg = config(day = 35, trainingOptions = listOf(wit), blacklist = listOf(StatName.POWER))
            val skipped =
                listOf(
                    skippedPhysical(StatName.SPEED, skipReason = Training.SKIP_UNREADABLE_FAILURE_CHANCE, failureChance = -1),
                    skippedPhysical(StatName.STAMINA, skipReason = Training.SKIP_HIGH_FAILURE_CHANCE),
                    skippedPhysical(StatName.POWER, skipReason = Training.SKIP_HIGH_FAILURE_CHANCE),
                    skippedPhysical(StatName.GUTS, skipReason = "irregular: not admitted"),
                )

            val decision =
                GrandmastersPolicy.evaluateWeakWitRecovery(
                    config = cfg,
                    eligibleOptions = listOf(wit),
                    skippedOptions = skipped,
                    selected = wit,
                    selectedScore = scoreOption(cfg, wit),
                    energy = 30,
                    restrictedStats = setOf(StatName.STAMINA),
                )

            assertFalse(decision.shouldRecover)
            assertEquals("no_high_failure_physical", decision.reason)
        }

        @Test
        fun `does not recover when a physical option is also eligible`() {
            val wit = option(name = StatName.WIT, statGains = mapOf(StatName.SPEED to 4, StatName.WIT to 16))
            val guts = option(name = StatName.GUTS, statGains = mapOf(StatName.GUTS to 12))
            val cfg = config(day = 35, trainingOptions = listOf(wit, guts))

            val decision =
                GrandmastersPolicy.evaluateWeakWitRecovery(
                    config = cfg,
                    eligibleOptions = listOf(wit, guts),
                    skippedOptions = listOf(skippedPhysical(StatName.SPEED)),
                    selected = wit,
                    selectedScore = scoreOption(cfg, wit),
                    energy = 30,
                )

            assertFalse(decision.shouldRecover)
            assertEquals("not_sole_wit", decision.reason)
        }
    }

    @Nested
    @DisplayName("Calendar, energy, forced selection, and failed-day retry guards")
    inner class TurnAndRetryGuards {
        @Test
        fun `summer camp, day 77, pre-New Year, energy boundaries, forced, and failed-today never recover`() {
            val wit = option(name = StatName.WIT, statGains = mapOf(StatName.SPEED to 5, StatName.WIT to 18))

            fun evalAt(
                day: Int,
                energy: Int = 30,
                forceSelection: Boolean = false,
                recoveryFailedToday: Boolean = false,
                pgDatesUnlocked: Boolean = false,
            ): GrandmastersWeakWitRecoveryDecision {
                val cfg =
                    config(
                        day = day,
                        trainingOptions = listOf(wit),
                        gmCtx = gmContext(turn = day, energy = energy, pgDatesUnlocked = pgDatesUnlocked),
                    )
                return GrandmastersPolicy.evaluateWeakWitRecovery(
                    config = cfg,
                    eligibleOptions = listOf(wit),
                    skippedOptions = listOf(skippedPhysical(StatName.SPEED)),
                    selected = wit,
                    selectedScore = scoreOption(cfg, wit),
                    energy = energy,
                    forceSelection = forceSelection,
                    recoveryFailedToday = recoveryFailedToday,
                )
            }

            // Summer camp turns (Classic 37..40, Senior 61..64).
            for (summerDay in GrandmastersMechanics.SUMMER_CAMP_TURNS) {
                val d = evalAt(day = summerDay)
                assertFalse(d.shouldRecover, "summer day $summerDay must not recover")
                assertEquals("summer_camp", d.reason, "summer day $summerDay")
            }

            // Day 76 is allowed; day 77, 78, and 0 are blocked.
            assertTrue(evalAt(day = 76).shouldRecover)
            assertEquals("day_out_of_range", evalAt(day = 77).reason)
            assertFalse(evalAt(day = 77).shouldRecover)
            assertEquals("day_out_of_range", evalAt(day = 0).reason)

            // Pre-New Year (predetermined energy >= 30) does not recover.
            assertTrue(
                GrandmastersMechanics.nextTurnPredeterminedEnergy(24, pgDatesUnlocked = false) >= 30,
                "T24 precedes Classic New Year energy",
            )
            val preNy = evalAt(day = 24)
            assertFalse(preNy.shouldRecover)
            assertEquals("predetermined_energy", preNy.reason)

            // Energy range 0..44 inclusive; -1 and 45+ are rejected.
            assertTrue(evalAt(day = 35, energy = 0).shouldRecover)
            assertTrue(evalAt(day = 35, energy = 44).shouldRecover)
            assertFalse(evalAt(day = 35, energy = 45).shouldRecover)
            assertEquals("energy_out_of_range", evalAt(day = 35, energy = 45).reason)
            assertFalse(evalAt(day = 35, energy = -1).shouldRecover)
            assertEquals("energy_out_of_range", evalAt(day = 35, energy = -1).reason)

            // Forced selection and same-day failed retry latch.
            val forced = evalAt(day = 35, forceSelection = true)
            assertFalse(forced.shouldRecover)
            assertEquals("forced_selection", forced.reason)

            val failedRetry = evalAt(day = 35, recoveryFailedToday = true)
            assertFalse(failedRetry.shouldRecover)
            assertEquals("failed_today", failedRetry.reason)
        }
    }

    @Nested
    @DisplayName("Deferred Blue & Yellow Wisdom holds and controls")
    inner class WisdomControls {
        @Test
        fun `weak-Wit recovery passes eligibleCount=0 so deferred Blue and Yellow Wisdom hold before spending`() {
            val weakWit = option(name = StatName.WIT, statGains = mapOf(StatName.SPEED to 5, StatName.WIT to 18))
            val recoverySummary =
                Training.buildDeferredGrandmastersBoardSummary(
                    forceStat = null,
                    trainingMap = mapOf(StatName.WIT to weakWit),
                    skippedTrainingMap = mapOf(StatName.SPEED to skippedPhysical(StatName.SPEED)),
                    trainingSelected = null,
                    goalFloorRestThisTurn = false,
                    gmWeakWitRecoveryThisTurn = true,
                    lastGoalFloorOverridden = false,
                    currentStats = classicStats,
                    statTargets = defaultStatTargets,
                )
            assertEquals(0, recoverySummary.eligibleCount)

            for (color in listOf(GoddessColor.BLUE, GoddessColor.YELLOW)) {
                val verdict =
                    GrandmastersPolicy.decideWisdomAbsorb(
                        GrandmastersWisdomDecisionInput(
                            readyColor = color,
                            slotsFilled = 8,
                            day = 35,
                            energyPercent = 30,
                            consecutiveHoldTurns = 2,
                            turnsUntilMandatoryRace = 1,
                            boardSummary = recoverySummary,
                        ),
                    )
                assertEquals(GrandmastersAbsorbDecision.HOLD, verdict.decision, "$color must hold on weak-Wit recovery")
                assertEquals("blue_yellow_hold_rest_or_infirmary", verdict.rule, "$color rule")
            }

            // Control: when recovery does NOT fire (strong rainbow Wit with 3 supports), board stays eligible and absorbs.
            val strongWit =
                option(
                    name = StatName.WIT,
                    statGains = mapOf(StatName.SPEED to 14, StatName.WIT to 36),
                    relationshipBars = listOf(bar(), bar(), bar()),
                    numRainbow = 1,
                )
            val strongSummary =
                Training.buildDeferredGrandmastersBoardSummary(
                    forceStat = null,
                    trainingMap = mapOf(StatName.WIT to strongWit),
                    skippedTrainingMap = mapOf(StatName.SPEED to skippedPhysical(StatName.SPEED)),
                    trainingSelected = StatName.WIT,
                    goalFloorRestThisTurn = false,
                    gmWeakWitRecoveryThisTurn = false,
                    lastGoalFloorOverridden = false,
                    currentStats = classicStats,
                    statTargets = defaultStatTargets,
                )
            assertEquals(1, strongSummary.eligibleCount)
            for (color in listOf(GoddessColor.BLUE, GoddessColor.YELLOW)) {
                val verdict =
                    GrandmastersPolicy.decideWisdomAbsorb(
                        GrandmastersWisdomDecisionInput(
                            readyColor = color,
                            slotsFilled = 8,
                            day = 35,
                            energyPercent = 30,
                            boardSummary = strongSummary,
                        ),
                    )
                assertEquals(GrandmastersAbsorbDecision.ABSORB, verdict.decision, "$color absorbs on preserved strong Wit")
            }
        }
    }

    @Nested
    @DisplayName("Non-GM, goal-floor survival/slack, and fan controls")
    inner class RegressionControls {
        @Test
        fun `non-GM scenarios never trigger GM weak-Wit recovery`() {
            val wit = option(name = StatName.WIT, statGains = mapOf(StatName.SPEED to 5, StatName.WIT to 18))
            for (scenario in listOf("URA Finale", "Unity Cup", "Trackblazer", "Make a New Track", "Grand Concert")) {
                val cfg = config(day = 35, scenario = scenario, trainingOptions = listOf(wit))
                val decision =
                    GrandmastersPolicy.evaluateWeakWitRecovery(
                        config = cfg,
                        eligibleOptions = listOf(wit),
                        skippedOptions = listOf(skippedPhysical(StatName.SPEED)),
                        selected = wit,
                        selectedScore = scoreOption(cfg, wit),
                        energy = 25,
                    )
                assertFalse(decision.shouldRecover, "$scenario must never trigger GM weak-Wit recovery")
                assertEquals("non_gm", decision.reason, "$scenario")
            }
        }

        @Test
        fun `goal-floor survival retains priority and slack allows GM weak-Wit recovery`() {
            val tennoSpringFloor = LongGoalStaminaFloor("Tenno Sho (Spring)", 3200, 56, 355, 450)
            val seniorEarlyFeb = GameDate(year = DateYear.SENIOR, month = DateMonth.FEBRUARY, phase = DatePhase.EARLY)
            val wit = option(name = StatName.WIT, statGains = mapOf(StatName.SPEED to 5, StatName.WIT to 18), failureChance = 3)
            val skippedStamina =
                option(
                    name = StatName.STAMINA,
                    statGains = mapOf(StatName.STAMINA to 21, StatName.GUTS to 10),
                    failureChance = 26,
                    skipReason = Training.SKIP_HIGH_FAILURE_CHANCE,
                )

            // Under floor (survival): goalFloorRest fires first; if it fails same day, recoveryFailedToday blocks a competing GM retry.
            val underFloorCfg =
                config(
                    day = seniorEarlyFeb.day,
                    currentStats = classicStats + (StatName.STAMINA to 230),
                    trainingOptions = listOf(wit),
                    longGoalStaminaFloor = tennoSpringFloor,
                )
            assertTrue(Training.goalFloorRest(underFloorCfg, skippedStamina, wit, energy = 29))
            val competingRetry =
                GrandmastersPolicy.evaluateWeakWitRecovery(
                    config = underFloorCfg,
                    eligibleOptions = listOf(wit),
                    skippedOptions = listOf(skippedStamina),
                    selected = wit,
                    selectedScore = scoreOption(underFloorCfg, wit),
                    energy = 29,
                    recoveryFailedToday = true,
                )
            assertFalse(competingRetry.shouldRecover)
            assertEquals("failed_today", competingRetry.reason)

            // Above floor (slack): goalFloorRest does not fire, while GM weak-Wit recovery recovers energy.
            val aboveFloorCfg =
                config(
                    day = seniorEarlyFeb.day,
                    currentStats = classicStats + (StatName.STAMINA to 400),
                    trainingOptions = listOf(wit),
                    longGoalStaminaFloor = tennoSpringFloor,
                )
            assertFalse(Training.goalFloorRest(aboveFloorCfg, skippedStamina, wit, energy = 29))
            val slackRecovery =
                GrandmastersPolicy.evaluateWeakWitRecovery(
                    config = aboveFloorCfg,
                    eligibleOptions = listOf(wit),
                    skippedOptions = listOf(skippedStamina),
                    selected = wit,
                    selectedScore = scoreOption(aboveFloorCfg, wit),
                    energy = 29,
                )
            assertTrue(slackRecovery.shouldRecover)
            assertEquals("zero_support", slackRecovery.reason)
        }

        @Test
        fun `fan route helper usefulRaceDouble remains unaffected`() {
            val slotsSix =
                listOf(
                    GoddessColor.RED,
                    GoddessColor.RED,
                    GoddessColor.BLUE,
                    GoddessColor.BLUE,
                    GoddessColor.YELLOW,
                    GoddessColor.YELLOW,
                    null,
                    null,
                )
            val raceDoubleCtx =
                gmContext(turn = 30, energy = 30, rawSlots = slotsSix).copy(
                    nonTrainingFragments =
                        mapOf(
                            GrandmastersActivityKind.RACE to
                                FragmentRead(color = GoddessColor.RED, stat = null, isDouble = true),
                        ),
                )
            val singleRaceCtx =
                raceDoubleCtx.copy(
                    nonTrainingFragments =
                        mapOf(
                            GrandmastersActivityKind.RACE to
                                FragmentRead(color = GoddessColor.RED, stat = null, isDouble = false),
                        ),
                )
            assertNotNull(raceDoubleCtx.nonTrainingFragments)
            assertTrue(GrandmastersPolicy.usefulRaceDouble(raceDoubleCtx))
            assertFalse(GrandmastersPolicy.usefulRaceDouble(singleRaceCtx))
        }
    }
}
