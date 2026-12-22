package com.steve1316.uma_android_automation.bot

import com.steve1316.uma_android_automation.bot.Training.Companion.applyGrandmastersScoreAdjustments
import com.steve1316.uma_android_automation.bot.Training.Companion.calculateRawTrainingScore
import com.steve1316.uma_android_automation.bot.Training.Companion.goalFloorOverride
import com.steve1316.uma_android_automation.bot.Training.Companion.scoreFriendshipTraining
import com.steve1316.uma_android_automation.bot.Training.Companion.selectScoredTraining
import com.steve1316.uma_android_automation.bot.Training.TrainingConfig
import com.steve1316.uma_android_automation.bot.Training.TrainingOption
import com.steve1316.uma_android_automation.types.DateMonth
import com.steve1316.uma_android_automation.types.DatePhase
import com.steve1316.uma_android_automation.types.DateYear
import com.steve1316.uma_android_automation.types.GameDate
import com.steve1316.uma_android_automation.types.Mood
import com.steve1316.uma_android_automation.types.StatName
import com.steve1316.uma_android_automation.utils.CustomImageUtils.BarFillResult
import com.steve1316.uma_android_automation.utils.CustomImageUtils.StatBlock
import org.opencv.core.Point
import com.steve1316.uma_android_automation.utils.FragmentRead
import com.steve1316.uma_android_automation.utils.FragmentStat
import com.steve1316.uma_android_automation.utils.GoddessColor
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test

@DisplayName("Grandmasters Scoring Calibration Tests")
class GrandmastersScoringCalibrationTest {
    private val defaultStats =
        mapOf(
            StatName.SPEED to 300,
            StatName.STAMINA to 250,
            StatName.POWER to 250,
            StatName.GUTS to 200,
            StatName.WIT to 250,
        )

    private val defaultTargets =
        mapOf(
            StatName.SPEED to 1200,
            StatName.STAMINA to 600,
            StatName.POWER to 900,
            StatName.GUTS to 400,
            StatName.WIT to 800,
        )

    private fun bar(
        fillPercent: Double,
        stat: StatName = StatName.SPEED,
        isTrainerSupport: Boolean = false,
    ): BarFillResult {
        val color =
            when {
                fillPercent >= 80.0 -> "orange"
                fillPercent >= 60.0 -> "green"
                else -> "blue"
            }
        val segments =
            when {
                fillPercent >= 100.0 -> 4
                fillPercent >= 60.0 -> 3
                fillPercent >= 40.0 -> 2
                else -> 1
            }
        return BarFillResult(
            statName = stat,
            fillPercent = fillPercent,
            filledSegments = segments,
            dominantColor = color,
            statBlock = if (isTrainerSupport) StatBlock("trainer_support", Point()) else null,
        )
    }

    private fun slotsOf(vararg colors: GoddessColor?): List<GoddessColor?> =
        List(GrandmastersKnowledgeTree.MAX_SHARD_SLOTS) { idx -> colors.getOrNull(idx) }

    private fun option(
        name: StatName,
        statGains: Map<StatName, Int>,
        fragment: FragmentRead? = FragmentRead(color = GoddessColor.BLUE, stat = FragmentStat.SPEED, isDouble = false),
        bars: List<BarFillResult> = emptyList(),
        numRainbow: Int = 0,
        hasGroupSupport: Boolean = false,
        failureChance: Int = 0,
        numSkillHints: Int = 0,
    ): TrainingOption =
        TrainingOption(
            name = name,
            statGains = statGains,
            failureChance = failureChance,
            relationshipBars = ArrayList(bars),
            numRainbow = numRainbow,
            numSkillHints = numSkillHints,
            gmFragment = fragment,
            hasGroupSupport = hasGroupSupport,
        )

    private fun gmContext(
        turn: Int,
        rawSlots: List<GoddessColor?> = slotsOf(),
        slotsObserved: Boolean = true,
        goddessLevels: Map<GoddessColor, Int>? =
            mapOf(GoddessColor.RED to 1, GoddessColor.BLUE to 1, GoddessColor.YELLOW to 1),
        energy: Int = 70,
        pgDatesUnlocked: Boolean? = true,
        pgDatesCompleted: Int? = 1,
        purePassionActive: Boolean? = null,
        wisdomReady: Boolean = false,
        activeWisdomColor: GoddessColor? = null,
        pgChaseEnabled: Boolean = true,
    ): GrandmastersPolicyContext =
        GrandmastersPolicyContext(
            turn = turn,
            rawSlots = rawSlots,
            slotsObserved = slotsObserved,
            wisdomReady = wisdomReady,
            activeWisdomColor = activeWisdomColor,
            goddessLevels = goddessLevels,
            energy = energy,
            mood = Mood.GREAT,
            pgDatesUnlocked = pgDatesUnlocked,
            pgDatesCompleted = pgDatesCompleted,
            purePassionActive = purePassionActive,
            pgChaseEnabled = pgChaseEnabled,
        )

    private fun configFor(
        options: List<TrainingOption>,
        date: GameDate,
        scenario: String = GrandmastersScenario.KEY,
        gmCtx: GrandmastersPolicyContext? = null,
        currentStats: Map<StatName, Int> = defaultStats,
        statTargets: Map<StatName, Int> = defaultTargets,
        blacklist: List<StatName?> = emptyList(),
        disableTrainingOnMaxedStat: Boolean = false,
        longGoalStaminaFloor: LongGoalStaminaFloor? = null,
    ): TrainingConfig =
        TrainingConfig(
            currentStats = currentStats,
            statPrioritization = listOf(StatName.SPEED, StatName.STAMINA, StatName.POWER, StatName.WIT, StatName.GUTS),
            statTargets = statTargets,
            currentDate = date,
            scenario = scenario,
            enableRainbowTrainingBonus = true,
            focusOnSparkStatTarget = emptyList(),
            blacklist = blacklist,
            disableTrainingOnMaxedStat = disableTrainingOnMaxedStat,
            trainingOptions = options,
            skillHintsPerLocation = StatName.entries.associateWith { stat -> options.firstOrNull { it.name == stat }?.numSkillHints ?: 0 },
            longGoalStaminaFloor = longGoalStaminaFloor,
            grandmastersContext = gmCtx,
        )

    @Test
    fun mixedObservationOrRiskKeepsTheEntireContestOnTheLegacyScale() {
        val speed = option(StatName.SPEED, mapOf(StatName.SPEED to 40), bars = listOf(bar(100.0)), numRainbow = 1)
        val wit = option(StatName.WIT, mapOf(StatName.WIT to 17), bars = listOf(bar(60.0)))
        val ctx = gmContext(turn = 50, energy = 59)
        for (uncertain in listOf(speed.copy(gmFragment = null), speed.copy(failureChance = 1))) {
            val config = configFor(listOf(uncertain, wit), GameDate(50), gmCtx = ctx)
            val base = mapOf(uncertain to 300.0, wit to 100.0)
            val (scores, details) = applyGrandmastersScoreAdjustments(config, base, false)
            assertSame(uncertain, selectScoredTraining(config, scores, true))
            assertTrue(details.values.none { "econ=" in it.decisionReason })
        }
        val complete = configFor(listOf(speed, wit), GameDate(50), gmCtx = ctx)
        val (_, details) = applyGrandmastersScoreAdjustments(complete, mapOf(speed to 300.0, wit to 100.0), false)
        assertTrue(details.values.all { "econ=" in it.decisionReason })
    }

    @Test
    fun failureGateRejectsEvenValuableOffersBeforeTheContest() {
        val speed = option(StatName.SPEED, mapOf(StatName.SPEED to 70), numRainbow = 2, hasGroupSupport = true)
        val safe = option(StatName.POWER, mapOf(StatName.POWER to 25), bars = listOf(bar(75.0)))
        for (risk in listOf(-1, 5, 6)) {
            val offers = listOf(speed.copy(failureChance = risk), safe).filterNot {
                Training.exceedsFailureThreshold(it.failureChance, it.statGains.getValue(it.name), 5, false, 50, 15)
            }
            val cfg = configFor(offers, GameDate(50), gmCtx = gmContext(50, purePassionActive = true))
            val (scores, _) = applyGrandmastersScoreAdjustments(cfg, offers.associateWith { calculateRawTrainingScore(cfg, it) }, false)
            assertEquals(risk == 5, scores.keys.any { it.name == StatName.SPEED })
            if (risk != 5) assertSame(safe, selectScoredTraining(cfg, scores, true))
        }
    }

    @Test
    fun juniorStatOutlierDoesNotEraseThreeDevelopingBonds() {
        val speed = option(StatName.SPEED, mapOf(StatName.SPEED to 80), bars = listOf(bar(100.0)))
        val power = option(StatName.POWER, mapOf(StatName.POWER to 20), bars = List(3) { bar(30.0) })
        val cfg = configFor(listOf(speed, power), GameDate(10), gmCtx = gmContext(10, energy = 100))
        val base = cfg.trainingOptions.associateWith { scoreFriendshipTraining(it, cfg.scenario) }
        val (scores, _) = applyGrandmastersScoreAdjustments(cfg, base, true)
        assertSame(power, selectScoredTraining(cfg, scores, true))
    }

    @Test
    @DisplayName("Junior economic delta applies exact g/n/q/p/Wit terms, bounds, and trainer-bar exclusion")
    fun testJuniorEconomicFormulaAndBounds() {
        val ctx =
            gmContext(
                turn = 10,
                goddessLevels = mapOf(GoddessColor.RED to 1, GoddessColor.BLUE to 2, GoddessColor.YELLOW to 1),
                purePassionActive = null,
            )

        // Blue Lv2 -> pgAfterTrainingChance(2) = 0.40 * 1.25 = 0.50.
        // Junior gain capped at 60, n = 3 (excluding trainer bar), q = 9 + 8 + 4.8 = 21.8.
        // Expected: 0.15*60 + 0.12*21.8 + 7*0.50 = 15.116.
        val speedCappedG =
            option(
                name = StatName.SPEED,
                statGains = mapOf(StatName.SPEED to 90, StatName.POWER to 50),
                bars = listOf(bar(40.0), bar(65.0), bar(100.0), bar(25.0, isTrainerSupport = true)),
                numRainbow = 2,
                hasGroupSupport = true,
            )
        assertEquals(15.116, GrandmastersPolicy.scoreTrainingEconomicDelta(ctx, speedCappedG, isJuniorFriendshipMode = true), 1e-9)

        // q capped at 32: 3*5 + 4*4 + 0.08*60 = 35.8 -> 32.0.
        val speedCappedQ =
            option(
                name = StatName.SPEED,
                statGains = mapOf(StatName.SPEED to 120),
                bars = List(5) { bar(100.0) },
                numRainbow = 4,
                hasGroupSupport = false,
            )
        assertEquals(0.15 * 60.0 + 0.12 * 32.0, GrandmastersPolicy.scoreTrainingEconomicDelta(ctx, speedCappedQ, isJuniorFriendshipMode = true), 1e-9)

        // Junior PG bonus requires n >= 2 (1 support gets 0 PG bonus, 2 supports gets +7*p).
        val activePassionCtx = ctx.copy(purePassionActive = true)
        val pgOneBar = option(StatName.STAMINA, mapOf(StatName.STAMINA to 20), bars = listOf(bar(75.0)), hasGroupSupport = true)
        val pgTwoBars = option(StatName.STAMINA, mapOf(StatName.STAMINA to 20), bars = listOf(bar(75.0), bar(75.0)), hasGroupSupport = true)
        assertEquals(0.15 * 20 + 0.12 * (3 + 1.6), GrandmastersPolicy.scoreTrainingEconomicDelta(activePassionCtx, pgOneBar, isJuniorFriendshipMode = true), 1e-9)
        assertEquals(0.15 * 20 + 0.12 * (6 + 1.6) + 7.0, GrandmastersPolicy.scoreTrainingEconomicDelta(activePassionCtx, pgTwoBars, isJuniorFriendshipMode = true), 1e-9)

        // Junior supported Wit (+3) requires non-trainer support (n > 0) and g >= 15.
        val supportedWit = option(StatName.WIT, mapOf(StatName.SPEED to 4, StatName.WIT to 11), bars = listOf(bar(50.0)))
        val trainerOnlyWit = option(StatName.WIT, mapOf(StatName.SPEED to 4, StatName.WIT to 11), bars = listOf(bar(50.0, isTrainerSupport = true)))
        val lowGainWit = option(StatName.WIT, mapOf(StatName.SPEED to 4, StatName.WIT to 10), bars = listOf(bar(50.0)))
        assertEquals(0.15 * 15 + 0.12 * (3 + 1.2) + 3.0, GrandmastersPolicy.scoreTrainingEconomicDelta(ctx, supportedWit, isJuniorFriendshipMode = true), 1e-9)
        assertEquals(0.15 * 15 + 0.12 * 1.2, GrandmastersPolicy.scoreTrainingEconomicDelta(ctx, trainerOnlyWit, isJuniorFriendshipMode = true), 1e-9)
        assertEquals(0.15 * 14 + 0.12 * (3 + 1.12), GrandmastersPolicy.scoreTrainingEconomicDelta(ctx, lowGainWit, isJuniorFriendshipMode = true), 1e-9)
    }

    @Test
    @DisplayName("Post economic delta applies late scaling after T72, Wit energy curve through 58/59, and Wit skip windows")
    fun testPostEconomicFormulaLateAndWitWindows() {
        val witWithPg =
            option(
                name = StatName.WIT,
                statGains = mapOf(StatName.WIT to 15, StatName.SPEED to 5),
                bars = listOf(bar(100.0), bar(100.0)),
                numRainbow = 1,
                hasGroupSupport = true,
            )
        // g=20, n=2, numRainbow=1 -> q=11.6; Blue Lv1 -> p=0.48; energy=80 -> w=1.0.
        // Base 4*20 + 20*11.6 = 312.0; PG+Wit = 200*0.48 + 220*1.0 = 316.0.
        val t72 = gmContext(turn = 72, energy = 80, purePassionActive = null)
        val t73 = gmContext(turn = 73, energy = 80, purePassionActive = null)
        val t77 = gmContext(turn = 77, energy = 80, purePassionActive = null)
        assertEquals(312.0 + 316.0, GrandmastersPolicy.scoreTrainingEconomicDelta(t72, witWithPg, isJuniorFriendshipMode = false), 1e-9)
        assertEquals(312.0 + 0.5 * 316.0, GrandmastersPolicy.scoreTrainingEconomicDelta(t73, witWithPg, isJuniorFriendshipMode = false), 1e-9)
        // T77 skips Wit bonus (w=0) while keeping late=0.5 on PG.
        assertEquals(312.0 + 0.5 * 96.0, GrandmastersPolicy.scoreTrainingEconomicDelta(t77, witWithPg, isJuniorFriendshipMode = false), 1e-9)

        // Energy curve boundaries for supported Wit without PG: g=20, n=1 -> q=4.6 -> base 4*20 + 20*4.6 = 172.0.
        val plainWit = option(StatName.WIT, mapOf(StatName.WIT to 15, StatName.SPEED to 5), bars = listOf(bar(80.0)))
        assertEquals(172.0 + 220.0, GrandmastersPolicy.scoreTrainingEconomicDelta(gmContext(turn = 45, energy = 58), plainWit, isJuniorFriendshipMode = false), 1e-9)
        assertEquals(172.0 + 220.0, GrandmastersPolicy.scoreTrainingEconomicDelta(gmContext(turn = 45, energy = 59), plainWit, isJuniorFriendshipMode = false), 1e-9)
        assertEquals(172.0 + 220.0 * 0.5, GrandmastersPolicy.scoreTrainingEconomicDelta(gmContext(turn = 45, energy = 90), plainWit, isJuniorFriendshipMode = false), 1e-9)
        assertEquals(172.0, GrandmastersPolicy.scoreTrainingEconomicDelta(gmContext(turn = 45, energy = 100), plainWit, isJuniorFriendshipMode = false), 1e-9)

        // Wit bonuses skip Summer Camp (T37..40, T61..64), predetermined energy >= 30 (T24, T48), T77, and active Red.
        assertEquals(172.0, GrandmastersPolicy.scoreTrainingEconomicDelta(gmContext(turn = 37, energy = 70), plainWit, isJuniorFriendshipMode = false), 1e-9)
        assertEquals(172.0, GrandmastersPolicy.scoreTrainingEconomicDelta(gmContext(turn = 61, energy = 70), plainWit, isJuniorFriendshipMode = false), 1e-9)
        assertEquals(172.0, GrandmastersPolicy.scoreTrainingEconomicDelta(gmContext(turn = 48, energy = 70), plainWit, isJuniorFriendshipMode = false), 1e-9)
        assertEquals(0.0, GrandmastersPolicy.scoreTrainingEconomicDelta(gmContext(turn = 45, energy = 70, activeWisdomColor = GoddessColor.RED), plainWit, isJuniorFriendshipMode = false), 1e-9)

        // Junior Wit also skips T24 (predetermined New Year energy >= 30).
        val juniorT23Wit = GrandmastersPolicy.scoreTrainingEconomicDelta(gmContext(turn = 23, energy = 70), plainWit, isJuniorFriendshipMode = true)
        val juniorT24Wit = GrandmastersPolicy.scoreTrainingEconomicDelta(gmContext(turn = 24, energy = 70), plainWit, isJuniorFriendshipMode = true)
        assertEquals(3.0, juniorT23Wit - juniorT24Wit, 1e-9)
    }

    @Test
    @DisplayName("Real Junior T23 board: double-shard rainbow PG Speed beats 3-bar Power and 2-bar Wit for both active and unknown passion")
    fun testRealJuniorT23BoardActiveAndUnknownPassion() {
        val speed =
            option(
                name = StatName.SPEED,
                statGains = mapOf(StatName.SPEED to 37, StatName.POWER to 16),
                fragment = FragmentRead(color = GoddessColor.YELLOW, stat = FragmentStat.SPEED, isDouble = true),
                bars = listOf(bar(100.0, StatName.SPEED), bar(100.0, StatName.SPEED)),
                numRainbow = 1,
                hasGroupSupport = true,
            )
        val power =
            option(
                name = StatName.POWER,
                statGains = mapOf(StatName.POWER to 23, StatName.STAMINA to 6),
                fragment = FragmentRead(color = GoddessColor.YELLOW, stat = FragmentStat.POWER, isDouble = false),
                bars = listOf(bar(66.0, StatName.POWER), bar(69.0, StatName.POWER), bar(25.0, StatName.POWER, isTrainerSupport = true)),
                numRainbow = 0,
                hasGroupSupport = false,
            )
        val wit =
            option(
                name = StatName.WIT,
                statGains = mapOf(StatName.SPEED to 4, StatName.WIT to 19),
                fragment = FragmentRead(color = GoddessColor.BLUE, stat = FragmentStat.SPEED, isDouble = false),
                bars = listOf(bar(42.0, StatName.WIT), bar(100.0, StatName.WIT)),
                numRainbow = 0,
                hasGroupSupport = false,
            )
        val options = listOf(speed, power, wit)
        val baseScores = options.associateWith { scoreFriendshipTraining(it, GrandmastersScenario.KEY) }
        val date = GameDate(day = 23)

        fun evaluate(purePassionActive: Boolean?): Pair<Map<TrainingOption, Double>, Map<StatName, GrandmastersOfferBreakdown>> {
            val ctx =
                gmContext(
                    turn = 23,
                    rawSlots = slotsOf(GoddessColor.BLUE, GoddessColor.RED),
                    goddessLevels = mapOf(GoddessColor.RED to 1, GoddessColor.BLUE to 1, GoddessColor.YELLOW to 1),
                    energy = 67,
                    pgDatesUnlocked = true,
                    pgDatesCompleted = 1,
                    purePassionActive = purePassionActive,
                )
            val cfg = configFor(options = options, date = date, gmCtx = ctx)
            return applyGrandmastersScoreAdjustments(cfg, baseScores, isJuniorFriendshipMode = true)
        }

        val (activeScores, activeBreakdowns) = evaluate(purePassionActive = true)
        val (unknownScores, unknownBreakdowns) = evaluate(purePassionActive = null)

        for ((label, scores, breakdowns) in listOf(
            Triple("known active passion", activeScores, activeBreakdowns),
            Triple("unknown passion", unknownScores, unknownBreakdowns),
        )) {
            val picked = selectScoredTraining(configFor(options, date), scores, enablePrioritizeSkillHints = true)
            assertEquals(StatName.SPEED, picked?.name, "T23 ($label): SPEED must beat POWER and WIT")
            assertTrue(scores.getValue(speed) > scores.getValue(power), "T23 ($label): SPEED > POWER")
            assertTrue(scores.getValue(speed) > scores.getValue(wit), "T23 ($label): SPEED > WIT")

            assertNotNull(breakdowns[StatName.SPEED])
            val speedBreakdown = breakdowns.getValue(StatName.SPEED)
            assertEquals(
                scores.getValue(speed) - baseScores.getValue(speed),
                speedBreakdown.scaledScoreDelta,
                1e-9,
                "T23 ($label): breakdown.scaledScoreDelta must match actual score shift",
            )
            assertTrue(speedBreakdown.decisionReason.contains("econ=+"), "T23 ($label): reason must report economic delta")
            assertTrue(
                speedBreakdown.decisionReason.contains(
                    String.format(java.util.Locale.US, "scaled=%+.2f", speedBreakdown.scaledScoreDelta),
                ),
                "T23 ($label): reason scaled delta must match breakdown.scaledScoreDelta",
            )
        }

        // Unknown passion must NOT be treated as guaranteed active passion.
        assertTrue(
            activeScores.getValue(speed) > unknownScores.getValue(speed),
            "Known active Pure Passion must score strictly higher than unknown passion on PG facility",
        )
    }

    @Test
    @DisplayName("Real Junior T15 PG counterexample: 2-bar Wit beats 1-bar rainbow PG Stamina for both active and unknown passion")
    fun testRealJuniorT15PgCounterexampleActiveAndUnknownPassion() {
        val wit =
            option(
                name = StatName.WIT,
                statGains = mapOf(StatName.SPEED to 4, StatName.WIT to 17),
                fragment = FragmentRead(color = GoddessColor.YELLOW, stat = FragmentStat.SKILL_POINTS, isDouble = false),
                bars = listOf(bar(34.0, StatName.WIT), bar(55.0, StatName.WIT)),
                numRainbow = 0,
                hasGroupSupport = false,
            )
        val stamina =
            option(
                name = StatName.STAMINA,
                statGains = mapOf(StatName.STAMINA to 15, StatName.GUTS to 12),
                fragment = FragmentRead(color = GoddessColor.BLUE, stat = FragmentStat.STAMINA, isDouble = true),
                bars = listOf(bar(75.0, StatName.STAMINA)),
                numRainbow = 1,
                hasGroupSupport = true,
            )
        val options = listOf(wit, stamina)
        val baseScores = options.associateWith { scoreFriendshipTraining(it, GrandmastersScenario.KEY) }
        val date = GameDate(day = 15)

        for (passion in listOf(true, null)) {
            for (unlocked in listOf(false, true)) {
                val ctx =
                    gmContext(
                        turn = 15,
                        rawSlots = slotsOf(),
                        goddessLevels = mapOf(GoddessColor.RED to 1, GoddessColor.BLUE to 1, GoddessColor.YELLOW to 0),
                        energy = 100,
                        pgDatesUnlocked = unlocked,
                        pgDatesCompleted = if (unlocked) 1 else null,
                        purePassionActive = passion,
                    )
                val cfg = configFor(options = options, date = date, gmCtx = ctx)
                val (scores, _) = applyGrandmastersScoreAdjustments(cfg, baseScores, isJuniorFriendshipMode = true)
                val picked = selectScoredTraining(cfg, scores, enablePrioritizeSkillHints = true)
                assertEquals(
                    StatName.WIT,
                    picked?.name,
                    "T15 (passion=$passion, unlocked=$unlocked): 2-bar WIT must beat 1-bar rainbow PG STAMINA",
                )
            }
        }
    }

    @Test
    @DisplayName("selectScoredTraining disables hint priority only on GM turns 1..24 and preserves 0.75 share elsewhere")
    fun testHintPriorityBoundaryJuniorGmVsPostGmAndNonGm() {
        val hinted = option(StatName.POWER, mapOf(StatName.POWER to 20), numSkillHints = 1)
        val plain = option(StatName.SPEED, mapOf(StatName.SPEED to 25), numSkillHints = 0)
        val scores80vs100 = mapOf(hinted to 80.0, plain to 100.0)
        val scores74vs100 = mapOf(hinted to 74.0, plain to 100.0)

        // GM Junior (turns 1 and 24): hint priority disabled -> plain 100 wins over hinted 80.
        for (day in listOf(1, 24)) {
            val gmJunior = configFor(listOf(hinted, plain), date = GameDate(day = day), scenario = GrandmastersScenario.KEY)
            assertSame(plain, selectScoredTraining(gmJunior, scores80vs100, enablePrioritizeSkillHints = true), "GM day $day must disable Junior hint override")
        }

        // GM Classic (T25) and Senior (T49): legacy 0.75 share active -> hinted 80 wins, hinted 74 loses.
        for (day in listOf(25, 49)) {
            val gmPost = configFor(listOf(hinted, plain), date = GameDate(day = day), scenario = GrandmastersScenario.KEY)
            assertSame(hinted, selectScoredTraining(gmPost, scores80vs100, enablePrioritizeSkillHints = true), "GM day $day must retain 0.75 hint override")
            assertSame(plain, selectScoredTraining(gmPost, scores74vs100, enablePrioritizeSkillHints = true), "GM day $day must reject hint below 0.75 share")
            assertSame(plain, selectScoredTraining(gmPost, scores80vs100, enablePrioritizeSkillHints = false), "GM day $day must respect disabled hint setting")
        }

        // Non-GM scenarios keep hint priority even in Junior turns 1..24.
        for (scenario in listOf("URA Finale", "Unity Cup", "Trackblazer", "Grand Concert")) {
            for (day in listOf(1, 24, 25, 49)) {
                val cfg = configFor(listOf(hinted, plain), date = GameDate(day = day), scenario = scenario)
                assertSame(hinted, selectScoredTraining(cfg, scores80vs100, enablePrioritizeSkillHints = true), "$scenario day $day must keep hint priority")
            }
        }
    }

    @Test
    @DisplayName("Unknown passion, unobserved badges, unobserved/gapped tree, wisdom blocking, and disabled PG chase fail closed")
    fun testUnknownPassionAndUnobservedSensorsFailClosed() {
        val pgOption =
            option(
                name = StatName.SPEED,
                statGains = mapOf(StatName.SPEED to 30, StatName.POWER to 15),
                bars = listOf(bar(80.0), bar(80.0)),
                numRainbow = 1,
                hasGroupSupport = true,
            )
        val baseCtx = gmContext(turn = 30, goddessLevels = mapOf(GoddessColor.RED to 1, GoddessColor.BLUE to 3, GoddessColor.YELLOW to 1))

        // Unknown passion (null) equals explicit false and stays strictly below true (no guarantee on null).
        val deltaNull = GrandmastersPolicy.scoreTrainingEconomicDelta(baseCtx.copy(purePassionActive = null), pgOption, isJuniorFriendshipMode = false)
        val deltaFalse = GrandmastersPolicy.scoreTrainingEconomicDelta(baseCtx.copy(purePassionActive = false), pgOption, isJuniorFriendshipMode = false)
        val deltaTrue = GrandmastersPolicy.scoreTrainingEconomicDelta(baseCtx.copy(purePassionActive = true), pgOption, isJuniorFriendshipMode = false)
        assertEquals(deltaFalse, deltaNull, 1e-9)
        assertTrue(deltaTrue > deltaNull)

        // pgChaseEnabled = false suppresses PG term even if purePassionActive == true.
        val deltaNoChase = GrandmastersPolicy.scoreTrainingEconomicDelta(baseCtx.copy(purePassionActive = true, pgChaseEnabled = false), pgOption, isJuniorFriendshipMode = false)
        assertEquals(deltaTrue - 200.0, deltaNoChase, 1e-9)

        // Unobserved badge, unobserved tree, gapped tree, wisdom ready/active, invalid turns, non-zero/unread failure, zero gains -> 0.0.
        assertEquals(0.0, GrandmastersPolicy.scoreTrainingEconomicDelta(baseCtx, pgOption.copy(gmFragment = null), isJuniorFriendshipMode = false))
        assertEquals(0.0, GrandmastersPolicy.scoreTrainingEconomicDelta(baseCtx.copy(slotsObserved = false), pgOption, isJuniorFriendshipMode = false))
        assertEquals(0.0, GrandmastersPolicy.scoreTrainingEconomicDelta(baseCtx.copy(rawSlots = slotsOf(GoddessColor.RED, null, GoddessColor.BLUE)), pgOption, isJuniorFriendshipMode = false))
        assertEquals(0.0, GrandmastersPolicy.scoreTrainingEconomicDelta(baseCtx.copy(wisdomReady = true), pgOption, isJuniorFriendshipMode = false))
        assertEquals(0.0, GrandmastersPolicy.scoreTrainingEconomicDelta(baseCtx.copy(activeWisdomColor = GoddessColor.BLUE), pgOption, isJuniorFriendshipMode = false))
        assertEquals(0.0, GrandmastersPolicy.scoreTrainingEconomicDelta(baseCtx.copy(turn = 0), pgOption, isJuniorFriendshipMode = false))
        assertEquals(0.0, GrandmastersPolicy.scoreTrainingEconomicDelta(baseCtx.copy(turn = 78), pgOption, isJuniorFriendshipMode = false))
        assertEquals(0.0, GrandmastersPolicy.scoreTrainingEconomicDelta(baseCtx, pgOption.copy(failureChance = 1), isJuniorFriendshipMode = false))
        assertEquals(0.0, GrandmastersPolicy.scoreTrainingEconomicDelta(baseCtx, pgOption.copy(failureChance = -1), isJuniorFriendshipMode = false))
        assertEquals(0.0, GrandmastersPolicy.scoreTrainingEconomicDelta(baseCtx, pgOption.copy(statGains = mapOf(StatName.SPEED to 0)), isJuniorFriendshipMode = false))
    }

    @Test
    @DisplayName("Exclusions, blacklist, failure chance, goalFloorOverride, non-training policy, and non-GM invariance are preserved")
    fun testSafetyInvariantsGoalFloorAndNonGmIdentity() {
        // 1. Junior exclusion (-Infinity) and Post exclusion (<= 0.0 from blacklist) stay unchanged.
        val emptyJunior = option(StatName.SPEED, mapOf(StatName.SPEED to 30), bars = emptyList())
        val juniorCfg = configFor(listOf(emptyJunior), GameDate(day = 10), gmCtx = gmContext(turn = 10))
        val juniorBase = mapOf(emptyJunior to scoreFriendshipTraining(emptyJunior, GrandmastersScenario.KEY))
        val (juniorAdj, juniorBreakdowns) = applyGrandmastersScoreAdjustments(juniorCfg, juniorBase, isJuniorFriendshipMode = true)
        assertEquals(Double.NEGATIVE_INFINITY, juniorAdj[emptyJunior])
        assertFalse(juniorBreakdowns.getValue(StatName.SPEED).decisionReason.contains("econ="))

        val blacklistedPost = option(StatName.GUTS, mapOf(StatName.GUTS to 50), bars = listOf(bar(100.0)), numRainbow = 2)
        val postDate = GameDate(year = DateYear.CLASSIC, month = DateMonth.JULY, phase = DatePhase.LATE)
        val postCtx = gmContext(turn = postDate.day, energy = 80)
        val postBlacklistCfg = configFor(listOf(blacklistedPost), postDate, gmCtx = postCtx, blacklist = listOf(StatName.GUTS))
        val postBlacklistBase = mapOf(blacklistedPost to calculateRawTrainingScore(postBlacklistCfg, blacklistedPost))
        assertEquals(0.0, postBlacklistBase[blacklistedPost])
        val (postBlacklistAdj, postBlacklistBreakdowns) = applyGrandmastersScoreAdjustments(postBlacklistCfg, postBlacklistBase, isJuniorFriendshipMode = false)
        assertEquals(0.0, postBlacklistAdj[blacklistedPost])
        assertFalse(postBlacklistBreakdowns.getValue(StatName.GUTS).decisionReason.contains("econ="))

        // 2. goalFloorOverride still rescues below-floor Stamina even after GM economic delta boosts Speed.
        val floorDate = GameDate(year = DateYear.CLASSIC, month = DateMonth.OCTOBER, phase = DatePhase.EARLY) // day 43
        val floor = LongGoalStaminaFloor("Kikuka Sho", 3000, 44, 300, 300)
        val bigSpeed =
            option(
                name = StatName.SPEED,
                statGains = mapOf(StatName.SPEED to 50, StatName.POWER to 25),
                bars = listOf(bar(100.0), bar(100.0)),
                numRainbow = 2,
                hasGroupSupport = true,
            )
        val rescueStamina =
            option(
                name = StatName.STAMINA,
                statGains = mapOf(StatName.STAMINA to 20, StatName.GUTS to 8),
                bars = listOf(bar(80.0)),
            )
        val floorCfg =
            configFor(
                options = listOf(bigSpeed, rescueStamina),
                date = floorDate,
                gmCtx = gmContext(turn = floorDate.day, energy = 80, purePassionActive = true),
                currentStats = mapOf(StatName.SPEED to 650, StatName.STAMINA to 240, StatName.POWER to 400, StatName.GUTS to 300, StatName.WIT to 350),
                longGoalStaminaFloor = floor,
            )
        val floorBase = floorCfg.trainingOptions.associateWith { calculateRawTrainingScore(floorCfg, it) }
        val (floorAdj, _) = applyGrandmastersScoreAdjustments(floorCfg, floorBase, isJuniorFriendshipMode = false)
        val scoredBest = selectScoredTraining(floorCfg, floorAdj, enablePrioritizeSkillHints = true)
        assertSame(bigSpeed, scoredBest)
        assertSame(rescueStamina, goalFloorOverride(floorCfg, floorAdj, scoredBest))

        // 3. Non-zero failure chance gets no economic bonus (keeps existing GM failure risk penalty only) and is deterministic.
        val riskyPost = option(StatName.SPEED, mapOf(StatName.SPEED to 40, StatName.POWER to 15), bars = listOf(bar(100.0)), failureChance = 10)
        val riskyCfg = configFor(listOf(riskyPost), postDate, gmCtx = postCtx)
        val riskyBase = mapOf(riskyPost to calculateRawTrainingScore(riskyCfg, riskyPost))
        val (riskyAdj1, riskyBreakdowns1) = applyGrandmastersScoreAdjustments(riskyCfg, riskyBase, isJuniorFriendshipMode = false)
        val (riskyAdj2, riskyBreakdowns2) = applyGrandmastersScoreAdjustments(riskyCfg, riskyBase, isJuniorFriendshipMode = false)
        assertEquals(riskyAdj1, riskyAdj2)
        assertEquals(riskyBreakdowns1, riskyBreakdowns2)
        assertFalse(riskyBreakdowns1.getValue(StatName.SPEED).decisionReason.contains("econ="))
        assertTrue(riskyBreakdowns1.getValue(StatName.SPEED).failureRiskDelta < 0.0)

        // 4. Non-training policy remains strictly unaffected and deterministic.
        val nonTrainingCtx = gmContext(turn = 30, energy = 40, pgDatesUnlocked = true, pgDatesCompleted = 1)
        val ranked1 = GrandmastersPolicy.rankNonTrainingActions(nonTrainingCtx, setOf(GrandmastersNonTrainingAction.PG_DATE, GrandmastersNonTrainingAction.REST))
        val ranked2 = GrandmastersPolicy.rankNonTrainingActions(nonTrainingCtx, setOf(GrandmastersNonTrainingAction.PG_DATE, GrandmastersNonTrainingAction.REST))
        assertEquals(ranked1, ranked2)

        // 5. Non-GM scenarios are bit-for-bit invariant even when a GM context is attached.
        val sample = option(StatName.SPEED, mapOf(StatName.SPEED to 35, StatName.POWER to 15), bars = listOf(bar(50.0), bar(80.0)), numRainbow = 1, hasGroupSupport = true)
        for (scenario in listOf("URA Finale", "Unity Cup", "Trackblazer", "Grand Concert")) {
            val nonGmCfg = configFor(listOf(sample), date = postDate, scenario = scenario, gmCtx = postCtx)
            val raw = mapOf(sample to calculateRawTrainingScore(nonGmCfg, sample))
            val (adj, breakdowns) = applyGrandmastersScoreAdjustments(nonGmCfg, raw, isJuniorFriendshipMode = false)
            assertEquals(raw, adj, "$scenario scores must remain invariant")
            assertTrue(breakdowns.isEmpty(), "$scenario must emit no GM breakdowns")
        }
    }
}
