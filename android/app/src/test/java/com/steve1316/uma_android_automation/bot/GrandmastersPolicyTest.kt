package com.steve1316.uma_android_automation.bot

import com.steve1316.uma_android_automation.bot.campaigns.WisdomResolutionMode
import com.steve1316.uma_android_automation.bot.campaigns.resolveAndDecideGrandmastersWisdom
import com.steve1316.uma_android_automation.types.GameDate
import com.steve1316.uma_android_automation.types.Mood
import com.steve1316.uma_android_automation.types.StatName
import com.steve1316.uma_android_automation.utils.CustomImageUtils
import com.steve1316.uma_android_automation.utils.FragmentRead
import com.steve1316.uma_android_automation.utils.FragmentStat
import com.steve1316.uma_android_automation.utils.GoddessColor
import org.json.JSONObject
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.opencv.core.Point
import java.io.File

/**
 * Full Layer 2 acceptance matrix (`AB-01` through `AB-16`) and non-Grandmasters invariance guards
 * for [GrandmastersPolicy].
 */
@DisplayName("Grandmasters Layer 2 Policy A/B Matrix & Non-GM Invariance")
class GrandmastersPolicyTest {
    private val r = GoddessColor.RED
    private val b = GoddessColor.BLUE
    private val y = GoddessColor.YELLOW

    @Test
    fun `a career race must not spend red reserved for a scenario race`() {
        fun checkRace(day: Int, decision: GrandmastersAbsorbDecision, rule: String, finale: Boolean = false) {
            val verdict =
                GrandmastersPolicy.decideWisdomAbsorb(
                    GrandmastersWisdomDecisionInput(
                        readyColor = r,
                        slotsFilled = 8,
                        day = day,
                        energyPercent = 30,
                        isRaceDayMain = true,
                        isGmFinaleRaceDay = finale,
                    ),
                )
            assertEquals(decision, verdict.decision, "day $day")
            assertEquals(rule, verdict.rule, "day $day")
        }

        for (day in listOf(21, 22, 23, 45, 46, 47, 69, 70, 71)) {
            checkRace(day, GrandmastersAbsorbDecision.HOLD, "red_hold_for_scenario_race")
        }
        for (day in listOf(24, 48, 72)) {
            checkRace(day, GrandmastersAbsorbDecision.ABSORB, "red_absorb_on_scenario_race_turn")
        }
        checkRace(78, GrandmastersAbsorbDecision.ABSORB, "red_absorb_on_gm_finale", finale = true)
        checkRace(34, GrandmastersAbsorbDecision.ABSORB, "red_absorb_on_race_day")
        for (day in listOf(20, 44, 68)) {
            checkRace(day, GrandmastersAbsorbDecision.ABSORB, "red_absorb_on_race_day")
        }
    }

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
            StatName.SPEED to 450,
            StatName.STAMINA to 250,
            StatName.POWER to 400,
            StatName.GUTS to 180,
            StatName.WIT to 280,
        )

    private fun blueBar(stat: StatName): CustomImageUtils.BarFillResult =
        CustomImageUtils.BarFillResult(
            statName = stat,
            fillPercent = 60.0,
            filledSegments = 3,
            dominantColor = "blue",
            statBlock = CustomImageUtils.StatBlock(stat.name, Point(100.0, 100.0)),
        )

    private fun trainingOption(
        name: StatName,
        statGains: Map<StatName, Int> = mapOf(name to 15),
        failureChance: Int = 0,
        relationshipBars: List<CustomImageUtils.BarFillResult> = emptyList(),
        numRainbow: Int = 0,
        numSkillHints: Int = 0,
        gmFragment: FragmentRead? = null,
        hasGroupSupport: Boolean = false,
    ): Training.TrainingOption =
        Training.TrainingOption(
            name = name,
            statGains = statGains,
            failureChance = failureChance,
            relationshipBars = ArrayList(relationshipBars),
            numRainbow = numRainbow,
            numSkillHints = numSkillHints,
            gmFragment = gmFragment,
            hasGroupSupport = hasGroupSupport,
        )

    private fun trainingConfig(
        day: Int,
        scenario: String = GrandmastersScenario.KEY,
        currentStats: Map<StatName, Int> = classicStats,
        statTargets: Map<StatName, Int> = defaultStatTargets,
        statPrioritization: List<StatName> = defaultStatPrioritization,
        trainingOptions: List<Training.TrainingOption>,
        blacklist: List<StatName?> = emptyList(),
        enableRainbowTrainingBonus: Boolean = true,
        gmContext: GrandmastersPolicyContext? = null,
    ): Training.TrainingConfig =
        Training.TrainingConfig(
            currentStats = currentStats,
            statPrioritization = statPrioritization,
            statTargets = statTargets,
            currentDate = GameDate(day = day).apply { dayObserved = true },
            scenario = scenario,
            enableRainbowTrainingBonus = enableRainbowTrainingBonus,
            focusOnSparkStatTarget = emptyList(),
            blacklist = blacklist,
            disableTrainingOnMaxedStat = false,
            trainingOptions = trainingOptions,
            skillHintsPerLocation = trainingOptions.associate { it.name to it.numSkillHints },
            grandmastersContext = gmContext,
        )

    private fun policyContext(
        turn: Int,
        rawSlots: List<GoddessColor?> = emptyList(),
        slotsObserved: Boolean = true,
        wisdomReady: Boolean = false,
        activeWisdomColor: GoddessColor? = null,
        goddessLevels: Map<GoddessColor, Int>? = mapOf(r to 1, b to 1, y to 1),
        energy: Int = 65,
        maxEnergy: Int = 100,
        mood: Mood = Mood.GREAT,
        hasNegativeStatus: Boolean = false,
        pgDatesUnlocked: Boolean? = null,
        pgDatesCompleted: Int? = null,
        purePassionActive: Boolean? = null,
        enableDatingSchedule: Boolean = false,
        purePassionTurn: Int = -1,
        mandatoryRaceTurns: Set<Int> = emptySet(),
        nonTrainingFragments: Map<GrandmastersActivityKind, FragmentRead?>? = null,
        godolphinDateAvailable: Boolean? = null,
        consecutiveWisdomHoldTurns: Int = 0,
        tabletTargetStatBonus: Int = 0,
    ): GrandmastersPolicyContext =
        GrandmastersPolicyContext(
            turn = turn,
            rawSlots = rawSlots,
            slotsObserved = slotsObserved,
            wisdomReady = wisdomReady,
            activeWisdomColor = activeWisdomColor,
            goddessLevels = goddessLevels,
            energy = energy,
            maxEnergy = maxEnergy,
            mood = mood,
            hasNegativeStatus = hasNegativeStatus,
            pgDatesUnlocked = pgDatesUnlocked,
            pgDatesCompleted = pgDatesCompleted,
            purePassionActive = purePassionActive,
            enableDatingSchedule = enableDatingSchedule,
            purePassionTurn = purePassionTurn,
            mandatoryRaceTurns = mandatoryRaceTurns,
            nonTrainingFragments = nonTrainingFragments,
            godolphinDateAvailable = godolphinDateAvailable,
            consecutiveWisdomHoldTurns = consecutiveWisdomHoldTurns,
            tabletTargetStatBonus = tabletTargetStatBonus,
        )

    private fun findRepoFile(relativePath: String): File {
        var dir: File? = File(System.getProperty("user.dir") ?: ".").absoluteFile
        repeat(8) {
            val candidate = File(dir, relativePath)
            if (candidate.isFile) return candidate
            dir = dir?.parentFile
        }
        error("$relativePath not found from ${System.getProperty("user.dir")}")
    }

    @Nested
    @DisplayName("Training offer scoring & calibration (AB-01..AB-10)")
    inner class TrainingOfferScoring {
        @Test
        fun `AB-01 x2 tempo flips identical base score facilities in Classic`() {
            val ctx =
                policyContext(
                    turn = 30,
                    rawSlots = listOf(r, b),
                    goddessLevels = mapOf(r to 1, b to 2, y to 1),
                    energy = 65,
                )
            val speedOpt =
                trainingOption(
                    name = StatName.SPEED,
                    statGains = mapOf(StatName.SPEED to 20, StatName.POWER to 8),
                    gmFragment = FragmentRead(y, FragmentStat.SPEED, isDouble = false),
                )
            val powerOpt =
                trainingOption(
                    name = StatName.POWER,
                    statGains = mapOf(StatName.POWER to 20, StatName.SPEED to 8),
                    gmFragment = FragmentRead(y, FragmentStat.POWER, isDouble = true),
                )
            val cfg = trainingConfig(day = 30, trainingOptions = listOf(speedOpt, powerOpt), gmContext = ctx)
            assertEquals(2.40, GrandmastersPolicy.computeStatScoreUnit(cfg), 1e-9)

            val baseScores = mapOf(speedOpt to 138.75, powerOpt to 138.75)
            val (adjusted, breakdowns) =
                Training.applyGrandmastersScoreAdjustments(cfg, baseScores, isJuniorFriendshipMode = false)

            assertEquals(0.0, breakdowns.getValue(StatName.SPEED).baseTempoDelta, 1e-12)
            assertEquals(
                GrandmastersPolicy.fragmentTempoWeight(30),
                breakdowns.getValue(StatName.POWER).baseTempoDelta,
                1e-12,
            )
            assertTrue(adjusted.getValue(powerOpt) - adjusted.getValue(speedOpt) > 60.0)
            assertEquals(
                StatName.POWER,
                Training.selectBestTrainingWithHintPriority(adjusted, enablePrioritizeSkillHints = true)?.name,
            )
        }

        @Test
        fun `AB-02 Slot-5 same-anchor lock wins over opposing color on equal base gains`() {
            val ctx =
                policyContext(
                    turn = 30,
                    rawSlots = listOf(b, r, y, r),
                    goddessLevels = mapOf(r to 1, b to 1, y to 1),
                    energy = 65,
                )
            val speedOpt =
                trainingOption(
                    name = StatName.SPEED,
                    gmFragment = FragmentRead(b, FragmentStat.SPEED, isDouble = false),
                )
            val powerOpt =
                trainingOption(
                    name = StatName.POWER,
                    gmFragment = FragmentRead(y, FragmentStat.POWER, isDouble = false),
                )
            val cfg = trainingConfig(day = 30, trainingOptions = listOf(speedOpt, powerOpt), gmContext = ctx)
            val baseScores = mapOf(speedOpt to 138.75, powerOpt to 138.75)
            val (adjusted, breakdowns) =
                Training.applyGrandmastersScoreAdjustments(cfg, baseScores, isJuniorFriendshipMode = false)

            assertTrue(breakdowns.getValue(StatName.SPEED).baseGoddessTargetDelta > 0.0)
            assertTrue(breakdowns.getValue(StatName.POWER).baseGoddessTargetDelta < 0.0)
            assertTrue(adjusted.getValue(speedOpt) - adjusted.getValue(powerOpt) > 30.0)
            assertEquals(
                StatName.SPEED,
                Training.selectBestTrainingWithHintPriority(adjusted, enablePrioritizeSkillHints = true)?.name,
            )
        }

        @Test
        fun `AB-03 junior turn 7 breaks hint tie for x2 Early Blue while keeping neutral hint win`() {
            val ctx =
                policyContext(
                    turn = 7,
                    rawSlots = emptyList(),
                    goddessLevels = mapOf(r to 0, b to 0, y to 0),
                    energy = 76,
                )
            val speedBlueX2 =
                trainingOption(
                    name = StatName.SPEED,
                    relationshipBars = listOf(blueBar(StatName.SPEED), blueBar(StatName.SPEED)),
                    numSkillHints = 0,
                    gmFragment = FragmentRead(b, FragmentStat.SPEED, isDouble = true),
                )
            val staminaHintYellowX1 =
                trainingOption(
                    name = StatName.STAMINA,
                    relationshipBars = listOf(blueBar(StatName.STAMINA), blueBar(StatName.STAMINA)),
                    numSkillHints = 1,
                    gmFragment = FragmentRead(y, FragmentStat.STAMINA, isDouble = false),
                )
            val cfg = trainingConfig(day = 7, trainingOptions = listOf(speedBlueX2, staminaHintYellowX1), gmContext = ctx)

            val baseSpeed = Training.scoreFriendshipTraining(speedBlueX2, GrandmastersScenario.KEY)
            val baseStamina = Training.scoreFriendshipTraining(staminaHintYellowX1, GrandmastersScenario.KEY)
            assertEquals(5.0, baseSpeed, 1e-12)
            assertEquals(5.0, baseStamina, 1e-12)

            val (adjusted, _) =
                Training.applyGrandmastersScoreAdjustments(
                    cfg,
                    mapOf(speedBlueX2 to baseSpeed, staminaHintYellowX1 to baseStamina),
                    isJuniorFriendshipMode = true,
                )
            val share = adjusted.getValue(staminaHintYellowX1) / adjusted.getValue(speedBlueX2)
            assertTrue(share < Training.HINT_PRIORITY_MIN_SCORE_SHARE, "Expected share < 0.75, was $share")
            assertEquals(
                StatName.SPEED,
                Training.selectBestTrainingWithHintPriority(adjusted, enablePrioritizeSkillHints = true)?.name,
            )

            // Neutral control: equal YELLOW x1 fragments preserve hint preference.
            val speedNeutral = speedBlueX2.copy(gmFragment = FragmentRead(y, FragmentStat.SPEED, isDouble = false))
            val (neutralAdjusted, _) =
                Training.applyGrandmastersScoreAdjustments(
                    cfg.copy(trainingOptions = listOf(speedNeutral, staminaHintYellowX1)),
                    mapOf(speedNeutral to baseSpeed, staminaHintYellowX1 to baseStamina),
                    isJuniorFriendshipMode = true,
                )
            assertEquals(neutralAdjusted.getValue(speedNeutral), neutralAdjusted.getValue(staminaHintYellowX1), 1e-12)
            assertEquals(
                StatName.STAMINA,
                Training.selectBestTrainingWithHintPriority(neutralAdjusted, enablePrioritizeSkillHints = true)?.name,
            )

            // Hard-exclusion sentinel: 0-bar option (-Infinity) must never be resurrected.
            val zeroBarDecorated =
                trainingOption(
                    name = StatName.GUTS,
                    relationshipBars = emptyList(),
                    gmFragment = FragmentRead(b, FragmentStat.GUTS, isDouble = true),
                    hasGroupSupport = true,
                )
            val excludedBase = Training.scoreFriendshipTraining(zeroBarDecorated, GrandmastersScenario.KEY)
            assertEquals(Double.NEGATIVE_INFINITY, excludedBase)
            assertEquals(
                Double.NEGATIVE_INFINITY,
                GrandmastersPolicy.adjustTrainingScore(excludedBase, ctx, zeroBarDecorated, isJuniorFriendshipMode = true),
            )
        }

        @Test
        fun `AB-04 P&G plus Pure Passion 3-shard turn beats slightly higher base Speed gains`() {
            val ctx =
                policyContext(
                    turn = 33,
                    rawSlots = listOf(b, y, r),
                    goddessLevels = mapOf(r to 1, b to 2, y to 1),
                    energy = 65,
                    pgDatesUnlocked = true,
                    purePassionActive = true,
                )
            val speedOpt =
                trainingOption(
                    name = StatName.SPEED,
                    statGains = mapOf(StatName.SPEED to 28, StatName.POWER to 10),
                    gmFragment = FragmentRead(r, FragmentStat.SPEED, isDouble = false),
                    hasGroupSupport = false,
                )
            val powerPgOpt =
                trainingOption(
                    name = StatName.POWER,
                    statGains = mapOf(StatName.POWER to 22, StatName.STAMINA to 8),
                    gmFragment = FragmentRead(r, FragmentStat.POWER, isDouble = true),
                    hasGroupSupport = true,
                )
            val cfg = trainingConfig(day = 33, trainingOptions = listOf(speedOpt, powerPgOpt), gmContext = ctx)
            val baseSpeed = Training.calculateRawTrainingScore(cfg, speedOpt)
            val basePower = Training.calculateRawTrainingScore(cfg, powerPgOpt)
            assertTrue(baseSpeed > basePower, "Expected Speed raw score > Power raw score ($baseSpeed vs $basePower)")

            val (adjusted, breakdowns) =
                Training.applyGrandmastersScoreAdjustments(
                    cfg,
                    mapOf(speedOpt to baseSpeed, powerPgOpt to basePower),
                    isJuniorFriendshipMode = false,
                )
            assertEquals(0.0, breakdowns.getValue(StatName.SPEED).pgChaseDelta, 1e-12)
            assertTrue(breakdowns.getValue(StatName.POWER).pgChaseDelta > 15.0)
            assertTrue(
                adjusted.getValue(powerPgOpt) > adjusted.getValue(speedOpt),
                "Expected 3-shard P&G+PurePassion Power (${adjusted.getValue(powerPgOpt)}) to beat slightly higher Speed (${adjusted.getValue(speedOpt)})",
            )
            assertEquals(
                StatName.POWER,
                Training.selectBestTrainingWithHintPriority(adjusted, enablePrioritizeSkillHints = true)?.name,
            )
        }

        @Test
        fun `AB-05 Make Debut d=2 prefers completing 8-8 on T10 to capture 2 free race shards on T12`() {
            val ctx =
                policyContext(
                    turn = 10,
                    rawSlots = listOf(b, r, y, b, b, y),
                    goddessLevels = mapOf(r to 0, b to 0, y to 0),
                    energy = 70,
                )
            val speedX2 =
                trainingOption(
                    name = StatName.SPEED,
                    relationshipBars = listOf(blueBar(StatName.SPEED), blueBar(StatName.SPEED)),
                    gmFragment = FragmentRead(y, FragmentStat.SPEED, isDouble = true),
                )
            val powerX1 =
                trainingOption(
                    name = StatName.POWER,
                    relationshipBars = listOf(blueBar(StatName.POWER), blueBar(StatName.POWER)),
                    gmFragment = FragmentRead(y, FragmentStat.POWER, isDouble = false),
                )
            val cfg = trainingConfig(day = 10, trainingOptions = listOf(speedX2, powerX1), gmContext = ctx)
            val baseScores =
                mapOf(
                    speedX2 to Training.scoreFriendshipTraining(speedX2, GrandmastersScenario.KEY),
                    powerX1 to Training.scoreFriendshipTraining(powerX1, GrandmastersScenario.KEY),
                )
            val (adjusted, breakdowns) =
                Training.applyGrandmastersScoreAdjustments(cfg, baseScores, isJuniorFriendshipMode = true)

            val w = GrandmastersPolicy.fragmentTempoWeight(10)
            assertEquals(w, breakdowns.getValue(StatName.SPEED).baseTempoDelta, 1e-9)
            assertEquals(2.5 * w, breakdowns.getValue(StatName.SPEED).raceAlignDelta, 1e-9)
            assertEquals(0.0, breakdowns.getValue(StatName.POWER).baseTempoDelta, 1e-12)
            assertEquals(0.0, breakdowns.getValue(StatName.POWER).raceAlignDelta, 1e-12)
            assertEquals(0.0, breakdowns.getValue(StatName.POWER).totalGmPoints, 1e-12)
            assertTrue(adjusted.getValue(speedX2) > adjusted.getValue(powerX1))
        }

        @Test
        fun `AB-06 mandatory race d=1 at 5-8 conserves shards so wasted x2 does not beat stronger x1`() {
            val ctx =
                policyContext(
                    turn = 43,
                    rawSlots = listOf(y, b, r, b, y),
                    goddessLevels = mapOf(r to 2, b to 2, y to 2),
                    energy = 65,
                    mandatoryRaceTurns = setOf(44),
                )
            val speedX1 =
                trainingOption(
                    name = StatName.SPEED,
                    statGains = mapOf(StatName.SPEED to 26, StatName.POWER to 8),
                    gmFragment = FragmentRead(r, FragmentStat.SPEED, isDouble = false),
                )
            val powerX2 =
                trainingOption(
                    name = StatName.POWER,
                    statGains = mapOf(StatName.POWER to 22, StatName.STAMINA to 6),
                    gmFragment = FragmentRead(r, FragmentStat.POWER, isDouble = true),
                )
            val cfg = trainingConfig(day = 43, trainingOptions = listOf(speedX1, powerX2), gmContext = ctx)
            val baseScores =
                mapOf(
                    speedX1 to Training.calculateRawTrainingScore(cfg, speedX1),
                    powerX2 to Training.calculateRawTrainingScore(cfg, powerX2),
                )
            val (adjusted, breakdowns) =
                Training.applyGrandmastersScoreAdjustments(cfg, baseScores, isJuniorFriendshipMode = false)

            assertEquals(0.0, breakdowns.getValue(StatName.SPEED).totalGmPoints, 1e-12)
            assertEquals(0.0, breakdowns.getValue(StatName.POWER).totalGmPoints, 1e-12)
            assertEquals(
                -breakdowns.getValue(StatName.POWER).raceAlignDelta,
                breakdowns.getValue(StatName.POWER).baseTempoDelta,
                1e-12,
            )
            assertTrue(adjusted.getValue(speedX1) > adjusted.getValue(powerX2))
        }

        @Test
        fun `AB-07 Late-Dec prep window enforces exact Red greater than Yellow equals Blue and feasibility guard`() {
            val ctx =
                policyContext(
                    turn = 42,
                    rawSlots = emptyList(),
                    goddessLevels = mapOf(r to 2, b to 2, y to 2),
                    energy = 70,
                )
            val values = GrandmastersPolicy.computeGoddessValues(ctx)
            assertTrue(values.getValue(r) > values.getValue(y))
            assertEquals(values.getValue(y), values.getValue(b), 1e-12)

            val speedRed = trainingOption(StatName.SPEED, gmFragment = FragmentRead(r, FragmentStat.SPEED, false))
            val powerYellow = trainingOption(StatName.POWER, gmFragment = FragmentRead(y, FragmentStat.POWER, false))
            val staminaBlue = trainingOption(StatName.STAMINA, gmFragment = FragmentRead(b, FragmentStat.STAMINA, false))
            val cfg = trainingConfig(day = 42, trainingOptions = listOf(speedRed, powerYellow, staminaBlue), gmContext = ctx)
            val baseScores = mapOf(speedRed to 150.0, powerYellow to 150.0, staminaBlue to 150.0)
            val (adjusted, breakdowns) =
                Training.applyGrandmastersScoreAdjustments(cfg, baseScores, isJuniorFriendshipMode = false)

            assertTrue(breakdowns.getValue(StatName.SPEED).totalGmPoints > 0.0)
            assertEquals(
                breakdowns.getValue(StatName.POWER).totalGmPoints,
                breakdowns.getValue(StatName.STAMINA).totalGmPoints,
                1e-12,
            )
            // Under default statPrioritization (POWER #2 > STAMINA #4), economic weighting ranks Power slightly ahead of Stamina
            // even though Yellow and Blue goddess values are equal; with neutral priority, adjusted scores are bit-identical.
            assertTrue(adjusted.getValue(powerYellow) > adjusted.getValue(staminaBlue))
            val neutralCfg = cfg.copy(statPrioritization = emptyList())
            val (neutralAdjusted, _) =
                Training.applyGrandmastersScoreAdjustments(neutralCfg, baseScores, isJuniorFriendshipMode = false)
            assertEquals(neutralAdjusted.getValue(powerYellow), neutralAdjusted.getValue(staminaBlue), 1e-12)
            assertEquals(
                StatName.SPEED,
                Training.selectBestTrainingWithHintPriority(adjusted, enablePrioritizeSkillHints = true)?.name,
            )

            // Feasibility guard: T23 with 1/8 (remSlots=7 > 3*1) and T24 (turnsToSpec=0) must NOT apply lateRedBonus.
            val t23Unfinishable =
                policyContext(turn = 23, rawSlots = listOf(b), goddessLevels = mapOf(r to 1, b to 1, y to 1), energy = 70)
            val t23Finishable =
                policyContext(turn = 23, rawSlots = listOf(b, b, b, b, b), goddessLevels = mapOf(r to 1, b to 1, y to 1), energy = 70)
            assertTrue(
                GrandmastersPolicy.computeGoddessValues(t23Finishable).getValue(r) -
                    GrandmastersPolicy.computeGoddessValues(t23Unfinishable).getValue(r) > 0.9,
            )
            val t24 =
                policyContext(turn = 24, rawSlots = listOf(b, b, b, b, b), goddessLevels = mapOf(r to 1, b to 1, y to 1), energy = 70)
            assertTrue(GrandmastersPolicy.computeGoddessValues(t24).getValue(r) < GrandmastersPolicy.computeGoddessValues(t23Finishable).getValue(r))
        }

        @Test
        fun `AB-08 Red energy accounting values low energy, penalizes cap waste, and discounts T24-T25 New Year`() {
            val lowEnCtx =
                policyContext(
                    turn = 30,
                    rawSlots = listOf(r, b, y, r, b),
                    goddessLevels = mapOf(r to 2, b to 2, y to 2),
                    energy = 35,
                    mood = Mood.GREAT,
                )
            val lowEnValues = GrandmastersPolicy.computeGoddessValues(lowEnCtx)
            assertEquals(0.933, lowEnValues.getValue(r), 0.02)
            assertEquals(0.678, lowEnValues.getValue(y), 0.02)
            assertTrue(lowEnValues.getValue(r) > lowEnValues.getValue(y))

            val highEnValues = GrandmastersPolicy.computeGoddessValues(lowEnCtx.copy(energy = 90))
            assertEquals(0.438, highEnValues.getValue(r), 0.02)
            assertEquals(0.678, highEnValues.getValue(y), 0.02)
            assertTrue(highEnValues.getValue(y) > highEnValues.getValue(r))

            // T23 with 6/8 filled projects completion on T24, right before Classic New Year (+30 + +19 P&G = +49).
            assertEquals(
                1,
                GrandmastersMechanics.evaluateRedWisdomEnergy(50, 100, day = 24, pgDatesUnlocked = true).netEffectiveGain,
            )
            assertEquals(
                50,
                GrandmastersMechanics.evaluateRedWisdomEnergy(50, 100, day = 31, pgDatesUnlocked = true).netEffectiveGain,
            )

            val t23PgUnlocked =
                policyContext(
                    turn = 23,
                    rawSlots = listOf(r, b, y, r, b, y),
                    goddessLevels = mapOf(r to 1, b to 1, y to 1),
                    energy = 50,
                    pgDatesUnlocked = true,
                )
            val t23Auto = GrandmastersPolicy.computeGoddessValues(t23PgUnlocked).getValue(r)
            val t23ProjectedDay24 =
                GrandmastersPolicy.computeGoddessValues(t23PgUnlocked, projectedAbsorbDayOverride = 24).getValue(r)
            val t23ProjectedDay26 =
                GrandmastersPolicy.computeGoddessValues(t23PgUnlocked, projectedAbsorbDayOverride = 26).getValue(r)
            assertEquals(t23ProjectedDay24, t23Auto, 1e-12)
            assertTrue(t23ProjectedDay24 < t23ProjectedDay26)

            val t23PgLocked =
                GrandmastersPolicy.computeGoddessValues(t23PgUnlocked.copy(pgDatesUnlocked = false)).getValue(r)
            assertTrue(t23Auto < t23PgLocked)
        }

        @Test
        fun `AB-09 Lv 5 soft-cap spread plus Lv 4 gold and sum-12 thresholds steer away from capped Red`() {
            val pairACtx =
                policyContext(
                    turn = 55,
                    rawSlots = emptyList(),
                    goddessLevels = mapOf(r to 5, b to 2, y to 3),
                    energy = 65,
                )
            val pairA = GrandmastersPolicy.computeGoddessValues(pairACtx)
            assertEquals(0.05, pairA.getValue(r), 1e-12)
            assertEquals(0.894, pairA.getValue(y), 0.005)
            assertEquals(0.841, pairA.getValue(b), 0.005)
            assertTrue(pairA.getValue(y) > pairA.getValue(b))
            assertTrue(pairA.getValue(b) > pairA.getValue(r))

            val pairBCtx =
                policyContext(
                    turn = 63,
                    rawSlots = emptyList(),
                    goddessLevels = mapOf(r to 5, b to 3, y to 3),
                    energy = 65,
                )
            val pairB = GrandmastersPolicy.computeGoddessValues(pairBCtx)
            assertEquals(0.05, pairB.getValue(r), 1e-12)
            assertEquals(0.955, pairB.getValue(y), 0.005)
            assertEquals(0.755, pairB.getValue(b), 0.005)
            assertTrue(pairB.getValue(y) > pairB.getValue(b))
            assertTrue(pairB.getValue(b) > pairB.getValue(r))

            val speedYellow = trainingOption(StatName.SPEED, gmFragment = FragmentRead(y, FragmentStat.SPEED, false))
            val powerBlue = trainingOption(StatName.POWER, gmFragment = FragmentRead(b, FragmentStat.POWER, false))
            val staminaRed = trainingOption(StatName.STAMINA, gmFragment = FragmentRead(r, FragmentStat.STAMINA, false))
            val cfg = trainingConfig(day = 63, trainingOptions = listOf(speedYellow, powerBlue, staminaRed), gmContext = pairBCtx)
            val (adjusted, _) =
                Training.applyGrandmastersScoreAdjustments(
                    cfg,
                    mapOf(speedYellow to 100.0, powerBlue to 100.0, staminaRed to 100.0),
                    isJuniorFriendshipMode = false,
                )
            assertTrue(adjusted.getValue(speedYellow) > adjusted.getValue(powerBlue))
            assertTrue(adjusted.getValue(powerBlue) > adjusted.getValue(staminaRed))
        }

        @Test
        fun `AB-10 calibration guard protects mega double rainbow and preserves Year-2+ exclusion sentinels`() {
            val ctx =
                policyContext(
                    turn = 38,
                    rawSlots = listOf(b, r, y, r),
                    goddessLevels = mapOf(r to 1, b to 1, y to 1),
                    energy = 65,
                    pgDatesUnlocked = true,
                    purePassionActive = true,
                )
            val megaRainbowSpeed =
                trainingOption(
                    name = StatName.SPEED,
                    statGains = mapOf(StatName.SPEED to 65, StatName.POWER to 35),
                    numRainbow = 2,
                    gmFragment = FragmentRead(y, FragmentStat.SPEED, isDouble = false),
                    hasGroupSupport = false,
                )
            val witPgX2 =
                trainingOption(
                    name = StatName.WIT,
                    statGains = mapOf(StatName.WIT to 22, StatName.SPEED to 10),
                    numRainbow = 0,
                    gmFragment = FragmentRead(b, FragmentStat.WIT, isDouble = true),
                    hasGroupSupport = true,
                )
            val cfg = trainingConfig(day = 38, trainingOptions = listOf(megaRainbowSpeed, witPgX2), gmContext = ctx)
            val baseSpeed = Training.calculateRawTrainingScore(cfg, megaRainbowSpeed)
            val baseWit = Training.calculateRawTrainingScore(cfg, witPgX2)
            val (adjusted, _) =
                Training.applyGrandmastersScoreAdjustments(
                    cfg,
                    mapOf(megaRainbowSpeed to baseSpeed, witPgX2 to baseWit),
                    isJuniorFriendshipMode = false,
                )

            assertTrue(adjusted.getValue(megaRainbowSpeed) - adjusted.getValue(witPgX2) > 1000.0)
            assertEquals(
                StatName.SPEED,
                Training.selectBestTrainingWithHintPriority(adjusted, enablePrioritizeSkillHints = true)?.name,
            )

            // Year 2+ hard-exclusion sentinel: 0.0 (blacklisted/capped) must stay strictly 0.0.
            assertEquals(
                0.0,
                GrandmastersPolicy.adjustTrainingScore(
                    baseScore = 0.0,
                    ctx = ctx,
                    option = witPgX2,
                    isJuniorFriendshipMode = false,
                    statScoreUnit = 2.40,
                ),
                1e-12,
            )
            // Positive eligible option with large negative delta clamps to MIN_POSITIVE_STAT_SCORE (0.01), never 0.0.
            val negativeBreakdown =
                GrandmastersOfferBreakdown(
                    stat = StatName.GUTS,
                    baseTempoDelta = 0.0,
                    baseGoddessTargetDelta = -20.0,
                    pgChaseDelta = 0.0,
                    raceAlignDelta = 0.0,
                    witSustainDelta = 0.0,
                    failureRiskDelta = 0.0,
                    totalGmPoints = -20.0,
                    scaledScoreDelta = -100.0,
                    decisionReason = "test_clamp",
                )
            assertEquals(
                GrandmastersPolicy.MIN_POSITIVE_STAT_SCORE,
                GrandmastersPolicy.adjustTrainingScore(0.5, negativeBreakdown, isJuniorFriendshipMode = false),
                1e-12,
            )
        }
    }

    @Nested
    @DisplayName("Board-aware Wisdom absorb vs hold (AB-11..AB-12)")
    inner class BoardAwareWisdomDecisions {
        @Test
        fun `AB-11 classic turn 41 holds Yellow on goal-floor 1-card board and absorbs on strong board`() {
            val holdVerdict =
                GrandmastersPolicy.decideWisdomAbsorb(
                    GrandmastersWisdomDecisionInput(
                        readyColor = y,
                        slotsFilled = 8,
                        day = 41,
                        energyPercent = 47,
                        turnsUntilMandatoryRace = 3,
                        boardSummary =
                            GrandmastersBoardSummary(
                                eligibleCount = 4,
                                selectedTraining = StatName.STAMINA,
                                selectedSupportCount = 1,
                                goalFloorOverridden = true,
                                bestSingleStatGain = 22,
                                maxSupportCountOnNeededFacility = 2,
                                bestNonWitEligible = true,
                            ),
                    ),
                )
            assertEquals(GrandmastersAbsorbDecision.HOLD, holdVerdict.decision)
            assertEquals("yellow_hold_goal_floor_weak_board", holdVerdict.rule)

            val absorbVerdict =
                GrandmastersPolicy.decideWisdomAbsorb(
                    GrandmastersWisdomDecisionInput(
                        readyColor = y,
                        slotsFilled = 8,
                        day = 41,
                        energyPercent = 47,
                        turnsUntilMandatoryRace = 3,
                        boardSummary =
                            GrandmastersBoardSummary(
                                eligibleCount = 4,
                                selectedTraining = StatName.SPEED,
                                selectedSupportCount = 3,
                                goalFloorOverridden = false,
                                bestSingleStatGain = 35,
                                maxSupportCountOnNeededFacility = 3,
                                bestNonWitEligible = true,
                            ),
                    ),
                )
            assertEquals(GrandmastersAbsorbDecision.ABSORB, absorbVerdict.decision)
            assertEquals("yellow_absorb_strong_board", absorbVerdict.rule)

            // Also verify buildBoardSummary accuracy, 1-card weak board, and Wit-only 2-card Yellow hold.
            val weakBoard =
                GrandmastersPolicy.buildBoardSummary(
                    eligibleOptions = listOf(trainingOption(StatName.SPEED, mapOf(StatName.SPEED to 18), relationshipBars = listOf(blueBar(StatName.SPEED)))),
                    selected = trainingOption(StatName.SPEED, mapOf(StatName.SPEED to 18), relationshipBars = listOf(blueBar(StatName.SPEED))),
                    goalFloorOverridden = false,
                    currentStats = classicStats,
                    statTargets = defaultStatTargets,
                )
            assertEquals(1, weakBoard.eligibleCount)
            assertEquals(StatName.SPEED, weakBoard.selectedTraining)
            assertEquals(1, weakBoard.selectedSupportCount)
            assertEquals(18, weakBoard.bestSingleStatGain)
            assertEquals(1, weakBoard.maxSupportCountOnNeededFacility)
            assertTrue(weakBoard.bestNonWitEligible)

            val yellowWeak =
                GrandmastersPolicy.decideWisdomAbsorb(
                    GrandmastersWisdomDecisionInput(readyColor = y, slotsFilled = 8, day = 30, energyPercent = 70, boardSummary = weakBoard),
                )
            assertEquals(GrandmastersAbsorbDecision.HOLD, yellowWeak.decision)
            assertEquals("yellow_hold_weak_board", yellowWeak.rule)

            val yellowWitOnlyTwoCard =
                GrandmastersPolicy.decideWisdomAbsorb(
                    GrandmastersWisdomDecisionInput(
                        readyColor = y,
                        slotsFilled = 8,
                        day = 30,
                        energyPercent = 40,
                        consecutiveHoldTurns = 0,
                        boardSummary =
                            GrandmastersBoardSummary(
                                eligibleCount = 1,
                                selectedTraining = StatName.WIT,
                                selectedSupportCount = 2,
                                maxSupportCountOnNeededFacility = 2,
                                bestNonWitEligible = false,
                            ),
                    ),
                )
            assertEquals(GrandmastersAbsorbDecision.HOLD, yellowWitOnlyTwoCard.decision)
            assertEquals("yellow_hold_wit_only_two_card", yellowWitOnlyTwoCard.rule)

            val emptySummary =
                GrandmastersPolicy.buildBoardSummary(
                    eligibleOptions = emptyList(),
                    selected = null,
                    goalFloorOverridden = false,
                    currentStats = classicStats,
                    statTargets = defaultStatTargets,
                )
            assertEquals(0, emptySummary.eligibleCount)
            assertFalse(emptySummary.bestNonWitEligible)
        }

        @Test
        fun `AB-12 senior turn 71 low-energy Wit absorb, year-end gates, Red windows, and Senior tablet high-roll hold`() {
            // 12A (T71): Blue ready at 33% energy with 2-card Wit absorbs cleanly.
            val t71Strong =
                GrandmastersPolicy.decideWisdomAbsorb(
                    GrandmastersWisdomDecisionInput(
                        readyColor = b,
                        slotsFilled = 8,
                        day = 71,
                        energyPercent = 33,
                        goddessLevels = mapOf(r to 3, b to 3, y to 3),
                        boardSummary =
                            GrandmastersBoardSummary(
                                eligibleCount = 1,
                                selectedTraining = StatName.WIT,
                                selectedSupportCount = 2,
                                maxSupportCountOnNeededFacility = 2,
                                bestNonWitEligible = false,
                            ),
                    ),
                )
            assertEquals(GrandmastersAbsorbDecision.ABSORB, t71Strong.decision)
            assertEquals("blue_absorb_strong_board", t71Strong.rule)

            // 12B (T71 weak): 1-card Wit holds Blue.
            val t71Weak =
                GrandmastersPolicy.decideWisdomAbsorb(
                    GrandmastersWisdomDecisionInput(
                        readyColor = b,
                        slotsFilled = 8,
                        day = 71,
                        energyPercent = 33,
                        goddessLevels = mapOf(r to 3, b to 3, y to 3),
                        boardSummary =
                            GrandmastersBoardSummary(
                                eligibleCount = 1,
                                selectedTraining = StatName.WIT,
                                selectedSupportCount = 1,
                                maxSupportCountOnNeededFacility = 1,
                                bestNonWitEligible = false,
                            ),
                    ),
                )
            assertEquals(GrandmastersAbsorbDecision.HOLD, t71Weak.decision)
            assertEquals("blue_hold_weak_board", t71Weak.rule)

            val t71WeakWitTwoOnNeeded =
                GrandmastersPolicy.decideWisdomAbsorb(
                    GrandmastersWisdomDecisionInput(
                        readyColor = b,
                        slotsFilled = 8,
                        day = 71,
                        energyPercent = 33,
                        goddessLevels = mapOf(r to 3, b to 3, y to 3),
                        boardSummary =
                            GrandmastersBoardSummary(
                                eligibleCount = 1,
                                selectedTraining = StatName.WIT,
                                selectedSupportCount = 1,
                                maxSupportCountOnNeededFacility = 2,
                                bestNonWitEligible = false,
                            ),
                    ),
                )
            assertEquals(GrandmastersAbsorbDecision.HOLD, t71WeakWitTwoOnNeeded.decision)
            assertEquals("blue_hold_weak_wit_board", t71WeakWitTwoOnNeeded.rule)

            // 12C (T71 gate): Blue Lv 2 < req Lv 3 at 1 turn before T72 SWBC forces ABSORB even on weak board.
            val t71Gate =
                GrandmastersPolicy.decideWisdomAbsorb(
                    GrandmastersWisdomDecisionInput(
                        readyColor = b,
                        slotsFilled = 8,
                        day = 71,
                        energyPercent = 33,
                        goddessLevels = mapOf(r to 3, b to 2, y to 3),
                        boardSummary =
                            GrandmastersBoardSummary(
                                eligibleCount = 1,
                                selectedTraining = StatName.WIT,
                                selectedSupportCount = 1,
                                maxSupportCountOnNeededFacility = 1,
                                bestNonWitEligible = false,
                            ),
                    ),
                )
            assertEquals(GrandmastersAbsorbDecision.ABSORB, t71Gate.decision)
            assertEquals("blue_yellow_absorb_year_end_gate", t71Gate.rule)

            // 12D (Red hold/pop windows).
            val redT45 =
                GrandmastersPolicy.decideWisdomAbsorb(
                    GrandmastersWisdomDecisionInput(readyColor = r, slotsFilled = 8, day = 45, energyPercent = 65),
                )
            assertEquals(GrandmastersAbsorbDecision.HOLD, redT45.decision)
            assertEquals("red_hold_for_scenario_race", redT45.rule)

            val redT48 =
                GrandmastersPolicy.decideWisdomAbsorb(
                    GrandmastersWisdomDecisionInput(readyColor = r, slotsFilled = 8, day = 48, energyPercent = 65),
                )
            assertEquals(GrandmastersAbsorbDecision.ABSORB, redT48.decision)
            assertEquals("red_absorb_on_scenario_race_turn", redT48.rule)

            val redT74Preserve =
                GrandmastersPolicy.decideWisdomAbsorb(
                    GrandmastersWisdomDecisionInput(readyColor = r, slotsFilled = 8, day = 74, energyPercent = 50),
                )
            assertEquals(GrandmastersAbsorbDecision.HOLD, redT74Preserve.decision)
            assertEquals("red_hold_finale_preserve", redT74Preserve.rule)

            val redCapHold =
                GrandmastersPolicy.decideWisdomAbsorb(
                    GrandmastersWisdomDecisionInput(readyColor = r, slotsFilled = 8, day = 30, energyPercent = 85),
                )
            assertEquals(GrandmastersAbsorbDecision.HOLD, redCapHold.decision)
            assertEquals("red_hold_energy_near_cap", redCapHold.rule)

            // Raised maxEnergy (e.g. 112 from P&G) must still hold at 85% energy (netEffectiveGain=27 <= 28)
            // instead of wasting nearly half of Red Wisdom's +50 energy.
            val redRaisedMaxHold =
                GrandmastersPolicy.decideWisdomAbsorb(
                    GrandmastersWisdomDecisionInput(readyColor = r, slotsFilled = 8, day = 37, energyPercent = 85, maxEnergy = 112),
                )
            assertEquals(GrandmastersAbsorbDecision.HOLD, redRaisedMaxHold.decision)
            assertEquals("red_hold_energy_near_cap", redRaisedMaxHold.rule)

            // At >= 90% energy, allow a 3rd hold turn so Red is not burned at 100% energy on T55/T59.
            val redFullEnergyThirdHold =
                GrandmastersPolicy.decideWisdomAbsorb(
                    GrandmastersWisdomDecisionInput(readyColor = r, slotsFilled = 8, day = 59, energyPercent = 100, consecutiveHoldTurns = 2),
                )
            assertEquals(GrandmastersAbsorbDecision.HOLD, redFullEnergyThirdHold.decision)
            assertEquals("red_hold_energy_near_cap", redFullEnergyThirdHold.rule)

            val redCapRaceOverride =
                GrandmastersPolicy.decideWisdomAbsorb(
                    GrandmastersWisdomDecisionInput(
                        readyColor = r,
                        slotsFilled = 8,
                        day = 30,
                        energyPercent = 85,
                        turnsUntilMandatoryRace = 1,
                    ),
                )
            assertEquals(GrandmastersAbsorbDecision.ABSORB, redCapRaceOverride.decision)
            assertEquals("red_absorb_outside_hold_window", redCapRaceOverride.rule)

            // 12E (Senior 75+ tablet high-roll hold vs 78-stat absorb).
            val seniorLowRoll =
                GrandmastersPolicy.decideWisdomAbsorb(
                    GrandmastersWisdomDecisionInput(
                        readyColor = y,
                        slotsFilled = 8,
                        day = 58,
                        energyPercent = 70,
                        goddessLevels = mapOf(r to 3, b to 4, y to 4),
                        tabletTargetStatBonus = 14,
                        consecutiveHoldTurns = 0,
                        boardSummary =
                            GrandmastersBoardSummary(
                                eligibleCount = 4,
                                selectedTraining = StatName.SPEED,
                                selectedSupportCount = 2,
                                bestSingleStatGain = 42,
                                maxSupportCountOnNeededFacility = 2,
                                bestNonWitEligible = true,
                            ),
                    ),
                )
            assertEquals(GrandmastersAbsorbDecision.HOLD, seniorLowRoll.decision)
            assertEquals("senior_tablet_hold_fish_high_roll", seniorLowRoll.rule)

            val seniorHighRoll =
                GrandmastersPolicy.decideWisdomAbsorb(
                    GrandmastersWisdomDecisionInput(
                        readyColor = y,
                        slotsFilled = 8,
                        day = 58,
                        energyPercent = 70,
                        goddessLevels = mapOf(r to 3, b to 4, y to 4),
                        tabletTargetStatBonus = 14,
                        consecutiveHoldTurns = 0,
                        boardSummary =
                            GrandmastersBoardSummary(
                                eligibleCount = 4,
                                selectedTraining = StatName.SPEED,
                                selectedSupportCount = 2,
                                bestSingleStatGain = 78,
                                maxSupportCountOnNeededFacility = 2,
                                bestNonWitEligible = true,
                            ),
                    ),
                )
            assertEquals(GrandmastersAbsorbDecision.ABSORB, seniorHighRoll.decision)
            assertEquals("yellow_absorb_strong_board", seniorHighRoll.rule)

            // Tablet target stat bonus computation: 8 needed SPEED shards = 8*1 + 4*2 + 2*3 = 22.
            val allSpeedSlots = List(8) { r }
            val allSpeedStats = List(8) { FragmentStat.SPEED }
            assertEquals(
                22,
                GrandmastersPolicy.computeTabletTargetStatBonus(allSpeedSlots, allSpeedStats, classicStats, defaultStatTargets),
            )
            assertEquals(
                0,
                GrandmastersPolicy.computeTabletTargetStatBonus(allSpeedSlots, List(8) { null }, classicStats, defaultStatTargets),
            )
            assertEquals(
                0,
                GrandmastersPolicy.computeTabletTargetStatBonus(
                    allSpeedSlots,
                    List(8) { FragmentStat.SKILL_POINTS },
                    classicStats,
                    defaultStatTargets,
                ),
            )
            assertEquals(
                0,
                GrandmastersPolicy.computeTabletTargetStatBonus(
                    allSpeedSlots,
                    allSpeedStats,
                    classicStats + (StatName.SPEED to 1200),
                    defaultStatTargets,
                ),
            )

            // 12F (Priority caps, unreadable color, and COIN_FLIP_TIE peek integration).
            val weakSummary =
                GrandmastersBoardSummary(
                    eligibleCount = 3,
                    selectedTraining = StatName.SPEED,
                    selectedSupportCount = 1,
                    maxSupportCountOnNeededFacility = 1,
                )
            assertEquals(
                "blue_yellow_absorb_final_training_turn",
                GrandmastersPolicy.decideWisdomAbsorb(
                    GrandmastersWisdomDecisionInput(readyColor = y, slotsFilled = 8, day = 77, energyPercent = 60, boardSummary = weakSummary),
                ).rule,
            )
            assertEquals(
                "blue_yellow_absorb_clear_before_career_race",
                GrandmastersPolicy.decideWisdomAbsorb(
                    GrandmastersWisdomDecisionInput(
                        readyColor = y,
                        slotsFilled = 8,
                        day = 30,
                        energyPercent = 60,
                        turnsUntilMandatoryRace = 1,
                        boardSummary = weakSummary,
                    ),
                ).rule,
            )
            assertEquals(
                "blue_yellow_absorb_max_hold_reached",
                GrandmastersPolicy.decideWisdomAbsorb(
                    GrandmastersWisdomDecisionInput(
                        readyColor = b,
                        slotsFilled = 8,
                        day = 30,
                        energyPercent = 60,
                        consecutiveHoldTurns = 2,
                        boardSummary = weakSummary,
                    ),
                ).rule,
            )
            val unreadable =
                GrandmastersPolicy.decideWisdomAbsorb(
                    GrandmastersWisdomDecisionInput(readyColor = null, slotsFilled = 8, day = 30, energyPercent = 60),
                )
            assertEquals(GrandmastersAbsorbDecision.HOLD, unreadable.decision)
            assertEquals("unreadable_color", unreadable.rule)

            val tieSlots = listOf(y, b, y, r, r, y, b, r)
            var closed = 0
            val peekedRedHold =
                resolveAndDecideGrandmastersWisdom(
                    slots = tieSlots,
                    peekWhenUnreadable = false,
                    decide = { readyColor, slotsFilled ->
                        GrandmastersPolicy.decideWisdomAbsorb(
                            GrandmastersWisdomDecisionInput(readyColor = readyColor, slotsFilled = slotsFilled, day = 45, energyPercent = 65),
                        )
                    },
                    openInsightTree = {},
                    readOpenTreeColor = { r },
                    closeOpenTreeIfPresent = {
                        closed++
                        true
                    },
                )
            assertEquals(WisdomResolutionMode.PEEKED_COIN_FLIP_TIE, peekedRedHold.mode)
            assertEquals(GrandmastersAbsorbDecision.HOLD, peekedRedHold.verdict.decision)
            assertEquals(1, closed)
        }
    }

    @Nested
    @DisplayName("A Change of Pace with the Goddesses & shipped supports.json order (AB-13)")
    inner class AncestorsEventChoices {
        @Test
        fun `AB-13A Slot-5 lock picks RED via exact tree simulation`() {
            val ctx =
                policyContext(
                    turn = 42,
                    rawSlots = listOf(r, y, b),
                    slotsObserved = true,
                    goddessLevels = mapOf(r to 2, b to 2, y to 2),
                    energy = 70,
                )
            val result =
                GrandmastersPolicy.chooseAncestorsEventColor(
                    ctx = ctx,
                    pendingTrainingShards = listOf(b),
                    pendingTrainingShardsKnown = true,
                )
            assertEquals(r, result.chosenColor)
            assertEquals(0, result.optionIndex)
            assertTrue(result.usedExactSimulation)
            assertEquals("exact_tree_simulation", result.reason)
        }

        @Test
        fun `AB-13B junior turn 22 pre-GR picks RED over default Blue`() {
            val ctx =
                policyContext(
                    turn = 22,
                    rawSlots = emptyList(),
                    slotsObserved = true,
                    goddessLevels = mapOf(r to 0, b to 1, y to 1),
                    energy = 49,
                )
            val exact =
                GrandmastersPolicy.chooseAncestorsEventColor(
                    ctx = ctx,
                    pendingTrainingShards = emptyList(),
                    pendingTrainingShardsKnown = true,
                )
            assertEquals(r, exact.chosenColor)
            assertEquals(0, exact.optionIndex)
            assertTrue(exact.usedExactSimulation)

            val fallback =
                GrandmastersPolicy.chooseAncestorsEventColor(
                    ctx = ctx,
                    pendingTrainingShards = emptyList(),
                    pendingTrainingShardsKnown = false,
                )
            assertEquals(r, fallback.chosenColor)
            assertEquals(0, fallback.optionIndex)
            assertFalse(fallback.usedExactSimulation)
        }

        @Test
        fun `AB-13C unobserved resume fallback picks BLUE early at T10 and RED late at T44`() {
            val earlyResume =
                policyContext(
                    turn = 10,
                    rawSlots = emptyList(),
                    slotsObserved = false,
                    goddessLevels = null,
                    energy = 70,
                )
            val earlyChoice = GrandmastersPolicy.chooseAncestorsEventColor(earlyResume, pendingTrainingShardsKnown = false)
            assertEquals(b, earlyChoice.chosenColor)
            assertEquals(1, earlyChoice.optionIndex)
            assertFalse(earlyChoice.usedExactSimulation)
            assertEquals("fallback_value_only", earlyChoice.reason)

            val lateResume = earlyResume.copy(turn = 44)
            val lateChoice = GrandmastersPolicy.chooseAncestorsEventColor(lateResume, pendingTrainingShardsKnown = false)
            assertEquals(r, lateChoice.chosenColor)
            assertEquals(0, lateChoice.optionIndex)
            assertFalse(lateChoice.usedExactSimulation)
            assertEquals("fallback_value_only", lateChoice.reason)
        }

        @Test
        fun `AB-13D shipped supports json option order matches 0=RED, 1=BLUE, 2=YELLOW and title matcher`() {
            val supports = JSONObject(findRepoFile("src/data/supports.json").readText())
            var options: org.json.JSONArray? = null
            for (supportKey in supports.keys()) {
                val events = supports.optJSONObject(supportKey) ?: continue
                val eventKey = events.keys().asSequence().firstOrNull { it.startsWith("A Change of Pace with the Goddesses") }
                if (eventKey != null) {
                    options = events.getJSONArray(eventKey)
                    break
                }
            }
            val foundOptions = requireNotNull(options) { "A Change of Pace with the Goddesses not found in src/data/supports.json" }
            assertEquals(3, foundOptions.length())
            assertTrue(foundOptions.getString(GrandmastersPolicy.ancestorsEventOptionIndex(r)).lowercase().contains("red fragment"))
            assertTrue(foundOptions.getString(GrandmastersPolicy.ancestorsEventOptionIndex(b)).lowercase().contains("blue fragment"))
            assertTrue(foundOptions.getString(GrandmastersPolicy.ancestorsEventOptionIndex(y)).lowercase().contains("yellow fragment"))

            assertTrue(TrainingEvent.isGrandmastersAncestorsEventTitle("A Change of Pace with the Goddesses"))
            assertTrue(TrainingEvent.isGrandmastersAncestorsEventTitle("a change of pace with the goddesses"))
            assertFalse(TrainingEvent.isGrandmastersAncestorsEventTitle("Those Who Ran Before"))
            assertFalse(TrainingEvent.isGrandmastersAncestorsEventTitle("Extra Training"))
        }
    }

    @Nested
    @DisplayName("Non-training hierarchy, 5-date pacing, and Wit sustain (AB-14)")
    inner class NonTrainingAndWitSustain {
        private val fourActions =
            setOf(
                GrandmastersNonTrainingAction.PG_DATE,
                GrandmastersNonTrainingAction.REST,
                GrandmastersNonTrainingAction.OPTIONAL_RACE,
                GrandmastersNonTrainingAction.NON_DATE_REC,
            )

        @Test
        fun `AB-14A ranks PG_DATE above high-headroom Rest above mid Rest, optional Race, and plain Rec`() {
            // Turn 29 with 1 completed date is ON_PACE (soft target for Date 2 is T30).
            val lowEnCtx =
                policyContext(
                    turn = 29,
                    mood = Mood.GOOD,
                    pgDatesUnlocked = true,
                    pgDatesCompleted = 1,
                    energy = 35,
                )
            val lowRanked = GrandmastersPolicy.rankNonTrainingActions(lowEnCtx, fourActions, moodFloor = Mood.GOOD)
            assertEquals(
                listOf(
                    GrandmastersNonTrainingAction.PG_DATE,
                    GrandmastersNonTrainingAction.REST,
                    GrandmastersNonTrainingAction.OPTIONAL_RACE,
                    GrandmastersNonTrainingAction.NON_DATE_REC,
                ),
                lowRanked.map { it.action },
            )
            val lowByAction = lowRanked.associateBy { it.action }
            assertEquals(36.0, lowByAction.getValue(GrandmastersNonTrainingAction.PG_DATE).score, 1e-9)
            assertEquals(26.75, lowByAction.getValue(GrandmastersNonTrainingAction.REST).score, 1e-9)
            assertEquals(12.0, lowByAction.getValue(GrandmastersNonTrainingAction.OPTIONAL_RACE).score, 1e-9)
            assertEquals(12.0, lowByAction.getValue(GrandmastersNonTrainingAction.NON_DATE_REC).score, 1e-9)

            val midEnRanked = GrandmastersPolicy.rankNonTrainingActions(lowEnCtx.copy(energy = 60), fourActions, moodFloor = Mood.GOOD)
            val midByAction = midEnRanked.associateBy { it.action }
            assertEquals(36.0, midByAction.getValue(GrandmastersNonTrainingAction.PG_DATE).score, 1e-9)
            assertEquals(12.40, midByAction.getValue(GrandmastersNonTrainingAction.REST).score, 1e-9)
            assertEquals(12.0, midByAction.getValue(GrandmastersNonTrainingAction.OPTIONAL_RACE).score, 1e-9)
            assertEquals(12.0, midByAction.getValue(GrandmastersNonTrainingAction.NON_DATE_REC).score, 1e-9)

            // New Year predetermined energy applies -8.0 discount to Rest on turn 24.
            val t24Rest =
                GrandmastersPolicy.rankNonTrainingActions(
                    lowEnCtx.copy(turn = 24),
                    setOf(GrandmastersNonTrainingAction.REST),
                    moodFloor = Mood.GOOD,
                ).single()
            assertEquals(18.75, t24Rest.score, 1e-9)
        }

        @Test
        fun `AB-14B Godolphin cure beats Infirmary when available and safely falls back to Infirmary otherwise`() {
            val baseCtx =
                policyContext(
                    turn = 29,
                    mood = Mood.GOOD,
                    hasNegativeStatus = true,
                    pgDatesUnlocked = true,
                    pgDatesCompleted = 1,
                    energy = 65,
                    godolphinDateAvailable = true,
                )
            val cureActions = setOf(GrandmastersNonTrainingAction.PG_DATE, GrandmastersNonTrainingAction.INFIRMARY)
            val withGodolphin = GrandmastersPolicy.rankNonTrainingActions(baseCtx, cureActions).associateBy { it.action }
            assertEquals(64.0, withGodolphin.getValue(GrandmastersNonTrainingAction.PG_DATE).score, 1e-9)
            assertEquals(40.0, withGodolphin.getValue(GrandmastersNonTrainingAction.INFIRMARY).score, 1e-9)
            assertTrue(
                withGodolphin.getValue(GrandmastersNonTrainingAction.PG_DATE).score >
                    withGodolphin.getValue(GrandmastersNonTrainingAction.INFIRMARY).score,
            )

            for (unavailable in listOf(false, null)) {
                val fallback =
                    GrandmastersPolicy.rankNonTrainingActions(
                        baseCtx.copy(godolphinDateAvailable = unavailable),
                        cureActions,
                    ).associateBy { it.action }
                assertEquals(40.0, fallback.getValue(GrandmastersNonTrainingAction.INFIRMARY).score, 1e-9)
                assertEquals(36.0, fallback.getValue(GrandmastersNonTrainingAction.PG_DATE).score, 1e-9)
            }
        }

        @Test
        fun `AB-14C 5-date deadline pacing respects Pure Passion schedule and Summer Camp`() {
            for (turn in listOf(69, 70)) {
                assertEquals(
                    PgDatePacingStatus.BEHIND_PACE,
                    GrandmastersPolicy.evaluatePgDatePacing(turn = turn, pgDatesCompleted = 4, enableDatingSchedule = false),
                )
            }
            assertEquals(
                PgDatePacingStatus.HOLD_FOR_PURE_PASSION,
                GrandmastersPolicy.evaluatePgDatePacing(
                    turn = 55,
                    pgDatesCompleted = 4,
                    enableDatingSchedule = true,
                    purePassionTurn = 60,
                ),
            )
            assertEquals(PgDatePacingStatus.COMPLETE, GrandmastersPolicy.evaluatePgDatePacing(turn = 55, pgDatesCompleted = 5))
            assertEquals(PgDatePacingStatus.BEHIND_PACE, GrandmastersPolicy.evaluatePgDatePacing(turn = 25, pgDatesCompleted = 0))
            assertEquals(PgDatePacingStatus.ON_PACE, GrandmastersPolicy.evaluatePgDatePacing(turn = 15, pgDatesCompleted = 0))
            assertEquals(PgDatePacingStatus.URGENT_DEADLINE, GrandmastersPolicy.evaluatePgDatePacing(turn = 67, pgDatesCompleted = 2))

            // HOLD_FOR_PURE_PASSION and COMPLETE omit PG_DATE from ranked actions.
            val holdCtx =
                policyContext(
                    turn = 55,
                    pgDatesUnlocked = true,
                    pgDatesCompleted = 4,
                    enableDatingSchedule = true,
                    purePassionTurn = 60,
                )
            val holdActions = GrandmastersPolicy.rankNonTrainingActions(holdCtx, fourActions).map { it.action }
            assertFalse(GrandmastersNonTrainingAction.PG_DATE in holdActions)

            val completeActions =
                GrandmastersPolicy.rankNonTrainingActions(holdCtx.copy(pgDatesCompleted = 5), fourActions).map { it.action }
            assertFalse(GrandmastersNonTrainingAction.PG_DATE in completeActions)

            // Summer Camp omits both PG_DATE and REST.
            val summerActions =
                GrandmastersPolicy.rankNonTrainingActions(
                    policyContext(turn = 38, pgDatesUnlocked = true, pgDatesCompleted = 1),
                    fourActions,
                ).map { it.action }
            assertFalse(GrandmastersNonTrainingAction.PG_DATE in summerActions)
            assertFalse(GrandmastersNonTrainingAction.REST in summerActions)
        }

        @Test
        fun `AB-14D Wit sustain bonus and failure-risk penalty prefer safe Wit over risky mediocre click`() {
            val ctx =
                policyContext(
                    turn = 34,
                    rawSlots = listOf(r, b),
                    goddessLevels = mapOf(r to 1, b to 1, y to 1),
                    energy = 42,
                )
            val riskySpeed =
                trainingOption(
                    name = StatName.SPEED,
                    statGains = mapOf(StatName.SPEED to 22, StatName.POWER to 8),
                    failureChance = 12,
                    gmFragment = FragmentRead(y, FragmentStat.SPEED, false),
                )
            val safeWit =
                trainingOption(
                    name = StatName.WIT,
                    statGains = mapOf(StatName.WIT to 18, StatName.SPEED to 8),
                    failureChance = 0,
                    gmFragment = FragmentRead(y, FragmentStat.WIT, false),
                )
            val cfg = trainingConfig(day = 34, trainingOptions = listOf(riskySpeed, safeWit), gmContext = ctx)
            val baseScores =
                mapOf(
                    riskySpeed to Training.calculateRawTrainingScore(cfg, riskySpeed),
                    safeWit to Training.calculateRawTrainingScore(cfg, safeWit),
                )
            val (adjusted, breakdowns) =
                Training.applyGrandmastersScoreAdjustments(cfg, baseScores, isJuniorFriendshipMode = false)

            assertEquals(11.0, breakdowns.getValue(StatName.WIT).witSustainDelta, 1e-12)
            assertEquals(-9.6, breakdowns.getValue(StatName.SPEED).failureRiskDelta, 1e-12)
            assertTrue(adjusted.getValue(safeWit) > adjusted.getValue(riskySpeed))
            assertEquals(
                StatName.WIT,
                Training.selectBestTrainingWithHintPriority(adjusted, enablePrioritizeSkillHints = true)?.name,
            )

            // Guard conditions where witSustainDelta must stay 0.0.
            assertEquals(0.0, GrandmastersPolicy.scoreTrainingOffer(ctx.copy(turn = 38), safeWit).witSustainDelta, 1e-12)
            assertEquals(0.0, GrandmastersPolicy.scoreTrainingOffer(ctx.copy(turn = 77), safeWit).witSustainDelta, 1e-12)
            assertEquals(0.0, GrandmastersPolicy.scoreTrainingOffer(ctx.copy(turn = 24), safeWit).witSustainDelta, 1e-12)
            assertEquals(
                0.0,
                GrandmastersPolicy.scoreTrainingOffer(ctx.copy(activeWisdomColor = r), safeWit).witSustainDelta,
                1e-12,
            )
        }
    }

    @Nested
    @DisplayName("Null-sensor resume honesty (AB-15)")
    inner class NullSensorResumeHonesty {
        @Test
        fun `AB-15 resumed null-sensor state never crashes, never fabricates, and keeps unread badge neutral`() {
            val resumedCtx =
                policyContext(
                    turn = 35,
                    rawSlots = listOf(r, b),
                    slotsObserved = true,
                    goddessLevels = null,
                    energy = 65,
                    pgDatesUnlocked = null,
                    pgDatesCompleted = null,
                    purePassionActive = null,
                    nonTrainingFragments = null,
                    godolphinDateAvailable = null,
                )
            val values = GrandmastersPolicy.computeGoddessValues(resumedCtx)
            assertTrue(values.values.all { it.isFinite() })

            val speedUnread = trainingOption(StatName.SPEED, gmFragment = null)
            val powerNeutral = trainingOption(StatName.POWER, gmFragment = FragmentRead(y, FragmentStat.POWER, false))
            val cfg = trainingConfig(day = 35, trainingOptions = listOf(speedUnread, powerNeutral), gmContext = resumedCtx)
            val (adjusted, breakdowns) =
                Training.applyGrandmastersScoreAdjustments(
                    cfg,
                    mapOf(speedUnread to 138.75, powerNeutral to 138.75),
                    isJuniorFriendshipMode = false,
                )
            assertTrue(adjusted.values.all { it.isFinite() })
            val speedB = breakdowns.getValue(StatName.SPEED)
            assertEquals(0.0, speedB.baseTempoDelta, 1e-12)
            assertEquals(0.0, speedB.baseGoddessTargetDelta, 1e-12)
            assertEquals(0.0, speedB.raceAlignDelta, 1e-12)
            assertEquals(0.0, speedB.totalGmPoints, 1e-12)

            assertEquals(
                PgDatePacingStatus.UNKNOWN,
                GrandmastersPolicy.evaluatePgDatePacing(turn = 35, pgDatesCompleted = null),
            )

            // Senior high-roll tablet hold must stay disabled when goddessLevels == null.
            val seniorResumeWisdom =
                GrandmastersPolicy.decideWisdomAbsorb(
                    GrandmastersWisdomDecisionInput(
                        readyColor = y,
                        slotsFilled = 8,
                        day = 58,
                        energyPercent = 70,
                        goddessLevels = null,
                        tabletTargetStatBonus = 14,
                        boardSummary =
                            GrandmastersBoardSummary(
                                eligibleCount = 4,
                                selectedTraining = StatName.SPEED,
                                selectedSupportCount = 2,
                                bestSingleStatGain = 42,
                                maxSupportCountOnNeededFacility = 2,
                                bestNonWitEligible = true,
                            ),
                    ),
                )
            assertEquals(GrandmastersAbsorbDecision.ABSORB, seniorResumeWisdom.decision)
            assertEquals("yellow_absorb_strong_board", seniorResumeWisdom.rule)

            // Non-training ranking omits PG_DATE when pgDatesUnlocked == null and keeps remaining actions finite.
            val ranked =
                GrandmastersPolicy.rankNonTrainingActions(
                    resumedCtx,
                    setOf(
                        GrandmastersNonTrainingAction.PG_DATE,
                        GrandmastersNonTrainingAction.REST,
                        GrandmastersNonTrainingAction.OPTIONAL_RACE,
                        GrandmastersNonTrainingAction.NON_DATE_REC,
                    ),
                )
            assertFalse(ranked.any { it.action == GrandmastersNonTrainingAction.PG_DATE })
            assertTrue(ranked.all { it.score.isFinite() })

            // Unobserved turn stays finite with 0.0 calendar raceAlign and 0.0 unread target delta.
            val unobservedTurnCtx = resumedCtx.copy(turn = -1)
            val turnNegNeutral = GrandmastersPolicy.scoreTrainingOffer(unobservedTurnCtx, powerNeutral)
            assertTrue(turnNegNeutral.totalGmPoints.isFinite())
            assertEquals(0.0, turnNegNeutral.baseTempoDelta, 1e-12)
            assertEquals(0.0, turnNegNeutral.raceAlignDelta, 1e-12)
            assertEquals(PgDatePacingStatus.UNKNOWN, GrandmastersPolicy.evaluatePgDatePacing(-1, pgDatesCompleted = 1))
            assertTrue(GrandmastersPolicy.chooseAncestorsEventColor(unobservedTurnCtx).scoresByColor.values.all { it.isFinite() })

            // Unobserved slots and unreadable slot gaps stay finite and zero out all tree deltas.
            for (edgeCtx in listOf(
                resumedCtx.copy(slotsObserved = false),
                resumedCtx.copy(rawSlots = listOf(r, null, b)),
            )) {
                val edgeB = GrandmastersPolicy.scoreTrainingOffer(edgeCtx, powerNeutral)
                assertTrue(edgeB.totalGmPoints.isFinite())
                assertEquals(0.0, edgeB.baseTempoDelta, 1e-12)
                assertEquals(0.0, edgeB.baseGoddessTargetDelta, 1e-12)
                assertEquals(0.0, edgeB.raceAlignDelta, 1e-12)
                assertTrue(GrandmastersPolicy.chooseAncestorsEventColor(edgeCtx).scoresByColor.values.all { it.isFinite() })
            }
        }
    }

    @Nested
    @DisplayName("Non-Grandmasters invariance guards (AB-16)")
    inner class NonGmInvarianceGuards {
        private val nonGmScenarios = listOf("URA Finale", "Unity Cup", "Trackblazer", "Grand Concert")

        @Test
        fun `AB-16 non-GM scenarios remain bit-for-bit identical in Junior and Year 2+ even with GM metadata`() {
            assertTrue(GrandmastersScenario.matches(GrandmastersScenario.KEY))
            val gmCtx =
                policyContext(
                    turn = 35,
                    rawSlots = listOf(r, b, y),
                    goddessLevels = mapOf(r to 2, b to 2, y to 2),
                    purePassionActive = true,
                )
            val plain =
                trainingOption(
                    name = StatName.SPEED,
                    statGains = mapOf(StatName.SPEED to 25, StatName.POWER to 10),
                    relationshipBars = listOf(blueBar(StatName.SPEED)),
                    numRainbow = 1,
                )
            val gmDecorated =
                plain.copy(
                    gmFragment = FragmentRead(r, FragmentStat.SPEED, isDouble = true),
                    hasGroupSupport = true,
                )

            for (scenario in nonGmScenarios) {
                assertFalse(GrandmastersScenario.matches(scenario), "Expected non-GM scenario for $scenario")

                for (day in listOf(7, 35)) {
                    val isJunior = day == 7
                    val cfgPlain = trainingConfig(day = day, scenario = scenario, trainingOptions = listOf(plain))
                    val cfgDecorated = trainingConfig(day = day, scenario = scenario, trainingOptions = listOf(gmDecorated))
                    val cfgWithGmCtx = cfgDecorated.copy(grandmastersContext = gmCtx.copy(turn = day))

                    assertEquals(
                        Training.scoreFriendshipTraining(plain, scenario),
                        Training.scoreFriendshipTraining(gmDecorated, scenario),
                        1e-12,
                    )
                    assertEquals(
                        Training.calculateRawTrainingScore(cfgPlain, plain),
                        Training.calculateRawTrainingScore(cfgDecorated, gmDecorated),
                        1e-12,
                    )
                    assertEquals(
                        Training.scoreUnityCupTraining(cfgPlain, plain),
                        Training.scoreUnityCupTraining(cfgDecorated, gmDecorated),
                        1e-12,
                    )

                    val baseMap = mapOf(gmDecorated to 250.0)
                    val (adjusted, breakdowns) =
                        Training.applyGrandmastersScoreAdjustments(cfgWithGmCtx, baseMap, isJuniorFriendshipMode = isJunior)
                    assertEquals(250.0, adjusted.getValue(gmDecorated), 1e-12)
                    assertTrue(breakdowns.isEmpty())
                }
            }
        }

        @Test
        fun `AB-16 source-level pin verifies Campaign defaults and TrainingEvent GM gating`() {
            val campaignSrc = findRepoFile("android/app/src/main/java/com/steve1316/uma_android_automation/bot/Campaign.kt").readText()
            assertTrue(
                campaignSrc.contains("open fun grandmastersPolicyContext(") &&
                    campaignSrc.contains("): GrandmastersPolicyContext? = null"),
            )
            assertTrue(
                campaignSrc.contains("open fun maybeAbsorbDeferredGrandmastersWisdom(") &&
                    campaignSrc.contains("DeferredGrandmastersWisdomOutcome.NOT_APPLICABLE"),
            )
            assertTrue(
                campaignSrc.contains("open fun chooseGrandmastersAncestorsEventOption(): GrandmastersEventChoiceResult? = null"),
            )
            assertTrue(
                campaignSrc.contains("protected open fun shouldAttemptDateDuringEnergyRecovery(bitmap: Bitmap): Boolean = true"),
            )
            assertTrue(
                campaignSrc.contains("protected open fun shouldAttemptDateDuringMoodRecovery(bitmap: Bitmap, targetMood: Mood): Boolean = true"),
            )

            val eventSrc = findRepoFile("android/app/src/main/java/com/steve1316/uma_android_automation/bot/TrainingEvent.kt").readText()
            val eventHook = eventSrc.substringAfter("val gmAncestorsChoice =").substringBefore("if (characterOverride != null)")
            assertTrue(eventHook.contains("characterOverride == null"))
            assertTrue(eventHook.contains("supportOverride == null"))
            assertTrue(eventHook.contains("scenarioOverride == null"))
            assertTrue(eventHook.contains("GrandmastersScenario.matches(game.scenario)"))
            assertTrue(eventHook.contains("isGrandmastersAncestorsEventTitle(eventTitle)"))
        }
    }
}
