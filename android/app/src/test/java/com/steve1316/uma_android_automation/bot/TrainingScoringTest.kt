package com.steve1316.uma_android_automation.bot

import com.steve1316.uma_android_automation.bot.Training.Companion.SKIP_HIGH_FAILURE_CHANCE
import com.steve1316.uma_android_automation.bot.Training.Companion.admitIrregularTraining
import com.steve1316.uma_android_automation.bot.Training.Companion.calculateMiscScore
import com.steve1316.uma_android_automation.bot.Training.Companion.calculateRawTrainingScore
import com.steve1316.uma_android_automation.bot.Training.Companion.calculateRelationshipScore
import com.steve1316.uma_android_automation.bot.Training.Companion.calculateStatEfficiencyScore
import com.steve1316.uma_android_automation.bot.Training.Companion.getFinaleStatBonus
import com.steve1316.uma_android_automation.bot.Training.Companion.getRemainingFinaleRaces
import com.steve1316.uma_android_automation.bot.Training.Companion.getScenarioStatCap
import com.steve1316.uma_android_automation.bot.Training.Companion.goalFloorOverride
import com.steve1316.uma_android_automation.bot.Training.Companion.goalFloorRest
import com.steve1316.uma_android_automation.bot.Training.Companion.hasUsableRecoveryForGoalFloor
import com.steve1316.uma_android_automation.bot.Training.Companion.scoreFriendshipTraining
import com.steve1316.uma_android_automation.bot.Training.Companion.scoreUnityCupTraining
import com.steve1316.uma_android_automation.bot.Training.Companion.selectBestTrainingWithHintPriority
import com.steve1316.uma_android_automation.bot.Training.Companion.softCapAdjustedGain
import com.steve1316.uma_android_automation.bot.Training.Companion.usesStatEfficiencyScoring
import com.steve1316.uma_android_automation.bot.Training.TrainingConfig
import com.steve1316.uma_android_automation.bot.Training.TrainingOption
import com.steve1316.uma_android_automation.types.DateMonth
import com.steve1316.uma_android_automation.types.DatePhase
import com.steve1316.uma_android_automation.types.DateYear
import com.steve1316.uma_android_automation.types.GameDate
import com.steve1316.uma_android_automation.types.RunningStyle
import com.steve1316.uma_android_automation.types.SkillData
import com.steve1316.uma_android_automation.types.StatName
import com.steve1316.uma_android_automation.utils.CustomImageUtils.BarFillResult
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.MethodSource
import java.util.stream.Stream

/**
 * Unit tests for the Training scoring functions.
 *
 * These tests verify the correctness of the scoring algorithms used to determine
 * the best training option based on various game state configurations.
 */
@DisplayName("Training Scoring Tests")
class TrainingScoringTest {
    /**
     * Returns the stat targets Map for the given distance.
     * Order: Speed, Stamina, Power, Guts, Wit
     *
     * @param distance The distance string: "Sprint", "Mile", "Medium", or "Long".
     *
     * @return Map<StatName, Int> of stat targets for that distance.
     */
    private fun getStatTargetsForDistance(distance: String): Map<StatName, Int> {
        val targets =
            when (distance) {
                "Sprint" -> intArrayOf(900, 300, 600, 300, 300)
                "Mile" -> intArrayOf(900, 300, 600, 300, 300)
                "Medium" -> intArrayOf(800, 450, 550, 300, 300)
                "Long" -> intArrayOf(700, 600, 450, 300, 300)
                else -> intArrayOf(600, 600, 600, 300, 300)
            }
        return mapOf(
            StatName.SPEED to targets[0],
            StatName.STAMINA to targets[1],
            StatName.POWER to targets[2],
            StatName.GUTS to targets[3],
            StatName.WIT to targets[4],
        )
    }

    /**
     * Converts an IntArray of stat gains (Speed, Stamina, Power, Guts, Wit) to a Map<StatName, Int>.
     *
     * @param gains The stat gains as an IntArray.
     *
     * @return Map<StatName, Int> of stat gains.
     */
    private fun statGainsToMap(gains: IntArray): Map<StatName, Int> {
        return mapOf(
            StatName.SPEED to gains[0],
            StatName.STAMINA to gains[1],
            StatName.POWER to gains[2],
            StatName.GUTS to gains[3],
            StatName.WIT to gains[4],
        )
    }

    /**
     * Converts a Map<String, Int> of stats to a Map<StatName, Int>.
     *
     * @param stats The stats as a Map<String, Int>.
     *
     * @return Map<StatName, Int> of stats.
     */
    private fun statsToMap(stats: Map<String, Int>): Map<StatName, Int> {
        return mapOf(
            StatName.SPEED to (stats["Speed"] ?: 0),
            StatName.STAMINA to (stats["Stamina"] ?: 0),
            StatName.POWER to (stats["Power"] ?: 0),
            StatName.GUTS to (stats["Guts"] ?: 0),
            StatName.WIT to (stats["Wit"] ?: 0),
        )
    }

    // Helper function to create a default TrainingOption for testing.
    private fun createDefaultTrainingOption(
        name: StatName = StatName.SPEED,
        statGains: Map<StatName, Int> = statGainsToMap(intArrayOf(15, 0, 5, 0, 0)),
        failureChance: Int = 5,
        relationshipBars: ArrayList<BarFillResult> = arrayListOf(),
        numRainbow: Int = 0,
        numSpiritGaugesCanFill: Int = 0,
        numSpiritGaugesReadyToBurst: Int = 0,
        numSkillHints: Int = 0,
    ): TrainingOption {
        return TrainingOption(
            name = name,
            statGains = statGains,
            failureChance = failureChance,
            relationshipBars = relationshipBars,
            numRainbow = numRainbow,
            numSpiritGaugesCanFill = numSpiritGaugesCanFill,
            numSpiritGaugesReadyToBurst = numSpiritGaugesReadyToBurst,
            numSkillHints = numSkillHints,
        )
    }

    // Helper function to create a default TrainingConfig for testing.
    private fun createDefaultConfig(
        trainingOptions: List<TrainingOption> = listOf(createDefaultTrainingOption()),
        currentStats: Map<StatName, Int> =
            mapOf(
                StatName.SPEED to 120,
                StatName.STAMINA to 120,
                StatName.POWER to 120,
                StatName.GUTS to 120,
                StatName.WIT to 120,
            ),
        statPrioritization: List<StatName> = listOf(StatName.SPEED, StatName.STAMINA, StatName.POWER, StatName.WIT, StatName.GUTS),
        preferredDistance: String = "Medium",
        currentDate: GameDate = GameDate(year = DateYear.JUNIOR, month = DateMonth.JANUARY, phase = DatePhase.EARLY),
        scenario: String = "URA Finale",
        enableRainbowTrainingBonus: Boolean = true,
        focusOnSparkStatTarget: List<StatName> = emptyList(),
        blacklist: List<StatName?> = emptyList(),
        disableTrainingOnMaxedStat: Boolean = false,
        skillHintsPerLocation: Map<StatName, Int> = StatName.entries.associateWith { 0 },
        statsTrainedOverBuffer: Set<StatName> = emptySet(),
        longGoalStaminaFloor: LongGoalStaminaFloor? = null,
    ): TrainingConfig {
        return TrainingConfig(
            currentStats = currentStats,
            statPrioritization = statPrioritization,
            statTargets = getStatTargetsForDistance(preferredDistance),
            currentDate = currentDate,
            scenario = scenario,
            enableRainbowTrainingBonus = enableRainbowTrainingBonus,
            focusOnSparkStatTarget = focusOnSparkStatTarget,
            blacklist = blacklist,
            disableTrainingOnMaxedStat = disableTrainingOnMaxedStat,
            trainingOptions = trainingOptions,
            skillHintsPerLocation = skillHintsPerLocation,
            statsTrainedOverBuffer = statsTrainedOverBuffer,
            longGoalStaminaFloor = longGoalStaminaFloor,
        )
    }

    // Helper: a relationship bar of a given color and fill level (statName/segments irrelevant to admission).
    private fun bar(color: String, fill: Double): BarFillResult = BarFillResult(StatName.SPEED, fill, 2, color)

    @Test
    @DisplayName("Anticipatory rainbow multiplier applies in Year 2+ with near-max bars and no real rainbow")
    fun testAnticipatoryRainbowMultiplier() {
        val classicDate = GameDate(year = DateYear.CLASSIC, month = DateMonth.JANUARY, phase = DatePhase.EARLY)
        val training = createDefaultTrainingOption(relationshipBars = arrayListOf(bar("green", 80.0), bar("blue", 50.0)))
        val configOn = createDefaultConfig(currentDate = classicDate)
        val configOff = configOn.copy(enablePrioritizeNearMaxFriendship = false)

        // contributions = 0.8 + 0.5 = 1.3 -> multiplier = 1.0 + min(0.6, 0.2 * 1.3) = 1.26.
        val scoreOn = calculateRawTrainingScore(configOn, training)
        val scoreOff = calculateRawTrainingScore(configOff, training)
        assertTrue(scoreOff > 0.0)
        assertEquals(scoreOff * 1.26, scoreOn, 0.01)

        // Junior year: never applies even when enabled.
        val juniorConfig = createDefaultConfig()
        assertEquals(
            calculateRawTrainingScore(juniorConfig.copy(enablePrioritizeNearMaxFriendship = false), training),
            calculateRawTrainingScore(juniorConfig, training),
            0.001,
        )

        // A real rainbow suppresses anticipation - the 2.0x real multiplier owns that case.
        val rainbowTraining = createDefaultTrainingOption(relationshipBars = arrayListOf(bar("green", 80.0)), numRainbow = 1)
        assertEquals(
            calculateRawTrainingScore(configOn.copy(enablePrioritizeNearMaxFriendship = false), rainbowTraining),
            calculateRawTrainingScore(configOn, rainbowTraining),
            0.001,
        )
    }

    @Test
    @DisplayName("Irregular C1: a strong main-stat gain is admitted on its own")
    fun testIrregularC1AdmitsStrongGain() {
        val r = admitIrregularTraining(StatName.SPEED, statGainsToMap(intArrayOf(21, 0, 9, 0, 0)), emptyList(), 0, 0, baseline = 20, year = DateYear.CLASSIC, day = 26, currentMainStat = 400)
        assertNotNull(r)
        assertTrue(r!!.startsWith("C1"))
    }

    @Test
    @DisplayName("Irregular: a weak gain with no secondary value is not admitted")
    fun testIrregularRejectsWeakGain() {
        assertNull(admitIrregularTraining(StatName.SPEED, statGainsToMap(intArrayOf(12, 0, 0, 0, 0)), emptyList(), 0, 0, baseline = 20, year = DateYear.CLASSIC, day = 26, currentMainStat = 400))
    }

    @Test
    @DisplayName("Irregular C2: a mid gain plus a rainbow is admitted")
    fun testIrregularC2AdmitsWithRainbow() {
        val r = admitIrregularTraining(StatName.SPEED, statGainsToMap(intArrayOf(14, 0, 0, 0, 0)), emptyList(), 1, 0, baseline = 20, year = DateYear.CLASSIC, day = 26, currentMainStat = 400)
        assertNotNull(r)
        assertTrue(r!!.startsWith("C2"))
    }

    @Test
    @DisplayName("Irregular C2: a mid gain with no secondary value is rejected")
    fun testIrregularC2RejectsNoSecondary() {
        assertNull(admitIrregularTraining(StatName.SPEED, statGainsToMap(intArrayOf(14, 0, 0, 0, 0)), emptyList(), 0, 0, baseline = 20, year = DateYear.CLASSIC, day = 26, currentMainStat = 400))
    }

    @Test
    @DisplayName("Irregular C2: a blue bond bar below 80% counts as secondary value")
    fun testIrregularC2AdmitsBuildableBond() {
        val r =
            admitIrregularTraining(StatName.SPEED, statGainsToMap(intArrayOf(13, 0, 0, 0, 0)), listOf(bar("blue", 50.0)), 0, 0, baseline = 20, year = DateYear.CLASSIC, day = 26, currentMainStat = 400)
        assertNotNull(r)
        assertTrue(r!!.startsWith("C2"))
    }

    @Test
    @DisplayName("Irregular: a bond bar at/above 80% does not count (near-rainbow, low build value)")
    fun testIrregularBondAtCapNotSecondary() {
        assertNull(
            admitIrregularTraining(
                StatName.SPEED,
                statGainsToMap(intArrayOf(13, 0, 0, 0, 0)),
                listOf(bar("blue", 85.0)),
                0,
                0,
                baseline = 20,
                year = DateYear.CLASSIC,
                day = 26,
                currentMainStat = 400,
            ),
        )
    }

    @Test
    @DisplayName("Irregular: an orange (rainbow-achieved) bar does not count as buildable")
    fun testIrregularOrangeBarNotBuildable() {
        assertNull(
            admitIrregularTraining(
                StatName.SPEED,
                statGainsToMap(intArrayOf(13, 0, 0, 0, 0)),
                listOf(bar("orange", 50.0)),
                0,
                0,
                baseline = 20,
                year = DateYear.CLASSIC,
                day = 26,
                currentMainStat = 400,
            ),
        )
    }

    @Test
    @DisplayName("Irregular C3: a below-floor Stamina is rescued by a real gain")
    fun testIrregularC3RescuesLowStamina() {
        val r = admitIrregularTraining(StatName.STAMINA, statGainsToMap(intArrayOf(0, 13, 0, 0, 0)), emptyList(), 0, 0, baseline = 20, year = DateYear.SENIOR, day = 70, currentMainStat = 500)
        assertNotNull(r)
        assertTrue(r!!.startsWith("C3"))
    }

    @Test
    @DisplayName("Irregular C3: a Stamina above the floor is not rescued")
    fun testIrregularC3NoRescueAboveFloor() {
        assertNull(admitIrregularTraining(StatName.STAMINA, statGainsToMap(intArrayOf(0, 13, 0, 0, 0)), emptyList(), 0, 0, baseline = 20, year = DateYear.SENIOR, day = 70, currentMainStat = 700))
    }

    @Test
    @DisplayName("Irregular phase curve: the same gain admits in early Classic but not late Senior")
    fun testIrregularPhaseCurve() {
        val gains = statGainsToMap(intArrayOf(22, 0, 0, 0, 0))
        // Early Classic T_base = 20-3 = 17, so 22 is admitted (C1).
        assertNotNull(admitIrregularTraining(StatName.SPEED, gains, emptyList(), 0, 0, baseline = 20, year = DateYear.CLASSIC, day = 26, currentMainStat = 400))
        // Late Senior T_base = 20+5 = 25, so 22 is rejected (no secondary, no rescue).
        assertNull(admitIrregularTraining(StatName.SPEED, gains, emptyList(), 0, 0, baseline = 20, year = DateYear.SENIOR, day = 70, currentMainStat = 400))
    }

    @Test
    @DisplayName("Speed rainbow training should be selected despite high current stat")
    fun testSpeedRainbowTrainingSelectedWithHighStats() {
        // Current stats with Speed already at 1100.
        val currentStats =
            mapOf(
                StatName.SPEED to 1100,
                StatName.STAMINA to 700,
                StatName.POWER to 800,
                StatName.GUTS to 400,
                StatName.WIT to 300,
            )

        val speedTraining =
            createDefaultTrainingOption(
                name = StatName.SPEED,
                statGains = statGainsToMap(intArrayOf(60, 0, 30, 0, 0)),
                numRainbow = 1,
            )
        val staminaTraining =
            createDefaultTrainingOption(
                name = StatName.STAMINA,
                statGains = statGainsToMap(intArrayOf(0, 15, 0, 7, 0)),
                numRainbow = 0,
            )
        val powerTraining =
            createDefaultTrainingOption(
                name = StatName.POWER,
                statGains = statGainsToMap(intArrayOf(0, 25, 45, 0, 0)),
                numRainbow = 1,
            )
        val gutsTraining =
            createDefaultTrainingOption(
                name = StatName.GUTS,
                statGains = statGainsToMap(intArrayOf(0, 5, 0, 10, 0)),
                numRainbow = 0,
            )
        val witTraining =
            createDefaultTrainingOption(
                name = StatName.WIT,
                statGains = statGainsToMap(intArrayOf(5, 0, 0, 0, 10)),
                numRainbow = 0,
            )

        val trainingOptions = listOf(speedTraining, staminaTraining, powerTraining, gutsTraining, witTraining)

        val config =
            createDefaultConfig(
                trainingOptions = trainingOptions,
                currentStats = currentStats,
                preferredDistance = "Medium",
                currentDate = GameDate(year = DateYear.CLASSIC, month = DateMonth.JUNE, phase = DatePhase.EARLY),
                enableRainbowTrainingBonus = true,
            )

        // Speed training should have the highest score due to rainbow bonus.
        val scores = trainingOptions.associateWith { calculateRawTrainingScore(config, it) }
        val bestTraining = scores.maxByOrNull { it.value }?.key
        assertEquals(StatName.SPEED, bestTraining?.name, "Speed rainbow training should be selected despite high current stat")
        assertTrue(scores[speedTraining]!! > 0, "Speed training score should be positive")
    }

    // ============================================================================
    // goalFloorOverride Tests (Stamina floor before a 3000m+ goal race)
    // ============================================================================

    private val kikukaFloor = LongGoalStaminaFloor("Kikuka Sho", 3000, 44, 300, 300)
    private val classicLateJuly = GameDate(year = DateYear.CLASSIC, month = DateMonth.JULY, phase = DatePhase.LATE)

    // A live Mejiro Ryan Grand Concert turn 38: Speed 41 (+12 Power) with two rainbows against Stamina 19 (+9 Guts) without one.
    private fun goalFloorSpeed(): TrainingOption = createDefaultTrainingOption(name = StatName.SPEED, statGains = statGainsToMap(intArrayOf(41, 0, 12, 0, 0)), numRainbow = 2)

    @Test
    fun gmT43SurvivalDependsOnRemainingOpportunitiesNotLaterEvents() {
        val wit = createDefaultTrainingOption(name = StatName.WIT, statGains = mapOf(StatName.WIT to 108))
        val sta = createDefaultTrainingOption(name = StatName.STAMINA, statGains = mapOf(StatName.STAMINA to 12))
        val date = GameDate(year = DateYear.CLASSIC, month = DateMonth.OCTOBER, phase = DatePhase.EARLY)
        val full = LongGoalStaminaFloor.fullFloorFor(3200)
        val floor = LongGoalStaminaFloor("Spring", 3200, 56, LongGoalStaminaFloor.rampedFloor(full, 56 - date.day), full)
        assertEquals(43, date.day)
        assertEquals(376, floor.floor)
        val cfg = goalFloorConfig(listOf(wit, sta), 339, floor, date, GrandmastersScenario.KEY)
            .copy(currentStats = mapOf(StatName.GUTS to 372, StatName.STAMINA to 339))
        val scores = mapOf(wit to 108.0, sta to 12.0)
        // Supplied lower bounds for actions AFTER T43, not an inference from the observed finish.
        fun pick(guaranteed: List<Int>?): TrainingOption {
            val f = guaranteed?.let { floor.copy(floor = full - it.sum()) } ?: floor
            return goalFloorOverride(cfg.copy(longGoalStaminaFloor = f), scores, wit) ?: wit
        }
        val path = List(8) { 24 } + 2
        assertSame(sta, pick(null))
        assertSame(wit, pick(path + 12))
        assertSame(sta, pick(path + 11))
        assertSame(sta, pick(path))
    }

    @Test
    fun gmProjectionUsesOnlyPassingOffersAndRespectsBoundary() {
        val speed = goalFloorSpeed()
        val stamina = goalFloorStamina()
        val power = createDefaultTrainingOption(name = StatName.POWER, statGains = mapOf(StatName.STAMINA to 13))
        val cfg = goalFloorConfig(listOf(speed, stamina, power), stamina = 287, scenario = GrandmastersScenario.KEY)
        val scores = mapOf(speed to 100.0, power to 80.0, stamina to 40.0)
        assertSame(power, goalFloorOverride(cfg, scores, speed))
        assertNull(goalFloorOverride(cfg, scores, power))
        assertFalse(goalFloorRest(cfg, restStamina(), power, 29))
        assertSame(stamina, goalFloorOverride(cfg, scores - power, speed))
        val guts = createDefaultTrainingOption(name = StatName.GUTS, statGains = mapOf(StatName.GUTS to 79))
        assertSame(guts, goalFloorOverride(cfg, scores + (guts to 90.0), speed))
        assertNull(goalFloorOverride(cfg, scores + (guts to 90.0), power))
        assertSame(stamina, goalFloorOverride(cfg, scores - power + (power.copy(failureChance = -1) to 90.0), speed))
        assertSame(stamina, goalFloorOverride(cfg.copy(blacklist = listOf(StatName.POWER)), scores, speed))
        assertSame(stamina, goalFloorOverride(cfg, scores + (power to Double.NEGATIVE_INFINITY), speed))
        assertSame(stamina, goalFloorOverride(cfg.copy(currentStats = mapOf(StatName.STAMINA to 0, StatName.GUTS to 999)), scores, speed))
        assertSame(stamina, goalFloorOverride(cfg.copy(currentStats = mapOf(StatName.STAMINA to 240)), scores, speed))
    }

    private fun goalFloorStamina(staminaGain: Int = 19): TrainingOption = createDefaultTrainingOption(name = StatName.STAMINA, statGains = statGainsToMap(intArrayOf(0, staminaGain, 0, 9, 0)))

    private fun goalFloorConfig(
        options: List<TrainingOption>,
        stamina: Int = 188,
        floor: LongGoalStaminaFloor? = kikukaFloor,
        date: GameDate = classicLateJuly,
        scenario: String = "URA Finale",
        blacklist: List<StatName?> = emptyList(),
    ): TrainingConfig =
        createDefaultConfig(
            trainingOptions = options,
            currentStats = mapOf(StatName.SPEED to 646, StatName.STAMINA to stamina, StatName.POWER to 388, StatName.GUTS to 323, StatName.WIT to 340),
            preferredDistance = "Medium",
            currentDate = date,
            scenario = scenario,
            focusOnSparkStatTarget = listOf(StatName.SPEED, StatName.STAMINA, StatName.POWER),
            blacklist = blacklist,
            longGoalStaminaFloor = floor,
        )

    private fun scoresOf(config: TrainingConfig): Map<TrainingOption, Double> = config.trainingOptions.associateWith { calculateRawTrainingScore(config, it) }

    @Test
    @DisplayName("Below the floor, the override takes STAMINA although a double-rainbow Speed wins the score")
    fun testGoalFloorPicksStaminaOverDoubleRainbowSpeed() {
        val speed = goalFloorSpeed()
        val stamina = goalFloorStamina()
        val config = goalFloorConfig(listOf(speed, stamina))
        val scores = scoresOf(config)
        val best = selectBestTrainingWithHintPriority(scores, false)
        assertEquals(StatName.SPEED, best?.name, "scoring alone must still prefer the rainbow Speed (the failure mode the floor exists for)")
        assertSame(stamina, goalFloorOverride(config, scores, best))
    }

    @Test
    @DisplayName("STAMINA that failed the failure-chance gate is not in the scored map and is never taken")
    fun testGoalFloorRespectsFailureGate() {
        val speed = goalFloorSpeed()
        val config = goalFloorConfig(listOf(speed, goalFloorStamina()))
        val gatePassing = mapOf(speed to calculateRawTrainingScore(config, speed))
        assertNull(goalFloorOverride(config, gatePassing, speed))
    }

    @Test
    @DisplayName("No floor (no 3000m+ goal within 20 turns) leaves the scored pick alone")
    fun testGoalFloorAbsentKeepsBest() {
        val speed = goalFloorSpeed()
        val config = goalFloorConfig(listOf(speed, goalFloorStamina()), floor = null)
        assertNull(goalFloorOverride(config, scoresOf(config), speed))
    }

    @Test
    @DisplayName("Stamina at or above the ramped floor keeps the scored pick; one point under takes STAMINA")
    fun testGoalFloorBoundary() {
        val speed = goalFloorSpeed()
        val stamina = goalFloorStamina()
        val atFloor = goalFloorConfig(listOf(speed, stamina), stamina = 300)
        assertNull(goalFloorOverride(atFloor, scoresOf(atFloor), speed))
        val underFloor = goalFloorConfig(listOf(speed, stamina), stamina = 299)
        assertSame(stamina, goalFloorOverride(underFloor, scoresOf(underFloor), speed))
    }

    @Test
    @DisplayName("A STAMINA gain under 10, a blacklisted STAMINA, or STAMINA already picked never triggers the override")
    fun testGoalFloorSmallGainBlacklistAndAlreadyStamina() {
        val speed = goalFloorSpeed()
        val weak = goalFloorStamina(staminaGain = 9)
        val weakConfig = goalFloorConfig(listOf(speed, weak))
        assertNull(goalFloorOverride(weakConfig, scoresOf(weakConfig), speed))
        val stamina = goalFloorStamina()
        val blacklisted = goalFloorConfig(listOf(speed, stamina), blacklist = listOf(StatName.STAMINA))
        assertNull(goalFloorOverride(blacklisted, scoresOf(blacklisted), speed))
        val config = goalFloorConfig(listOf(speed, stamina))
        assertNull(goalFloorOverride(config, scoresOf(config), stamina))
    }

    @Test
    @DisplayName("Junior friendship mode and the Unity Cup gauge mode are untouched; Senior Unity Cup and Classic URA are not")
    fun testGoalFloorOnlyInStatEfficiencyMode() {
        val speed = goalFloorSpeed()
        val stamina = goalFloorStamina()
        val junior = goalFloorConfig(listOf(speed, stamina), date = GameDate(year = DateYear.JUNIOR, month = DateMonth.OCTOBER, phase = DatePhase.EARLY))
        assertNull(goalFloorOverride(junior, scoresOf(junior), speed))
        val unityClassic = goalFloorConfig(listOf(speed, stamina), scenario = "Unity Cup")
        assertNull(goalFloorOverride(unityClassic, scoresOf(unityClassic), speed))
        val unitySenior = goalFloorConfig(listOf(speed, stamina), scenario = "Unity Cup", date = GameDate(year = DateYear.SENIOR, month = DateMonth.JANUARY, phase = DatePhase.EARLY))
        assertSame(stamina, goalFloorOverride(unitySenior, scoresOf(unitySenior), speed))
        assertFalse(usesStatEfficiencyScoring("URA Finale", GameDate(year = DateYear.JUNIOR, month = DateMonth.OCTOBER, phase = DatePhase.EARLY)))
        assertFalse(usesStatEfficiencyScoring("Unity Cup", classicLateJuly))
        assertTrue(usesStatEfficiencyScoring("URA Finale", classicLateJuly))
        assertTrue(usesStatEfficiencyScoring("Grand Concert", classicLateJuly))
    }

    // ============================================================================
    // goalFloorRest Tests (rest when the floor's STAMINA is over the failure chance limit)
    // ============================================================================

    // A live Eishin Flash URA turn 51 (goal Tenno Sho (Spring) 3200m at turn 56): Energy 29, every facility but Wit over the 15% limit.
    private val tennoSpringFloor = LongGoalStaminaFloor("Tenno Sho (Spring)", 3200, 56, 355, 450)
    private val seniorEarlyFebruary = GameDate(year = DateYear.SENIOR, month = DateMonth.FEBRUARY, phase = DatePhase.EARLY)

    private fun restWit(): TrainingOption = createDefaultTrainingOption(name = StatName.WIT, statGains = statGainsToMap(intArrayOf(5, 0, 0, 0, 19)), failureChance = 3)

    private fun restStamina(skipReason: String? = SKIP_HIGH_FAILURE_CHANCE, staminaGain: Int = 21): TrainingOption =
        createDefaultTrainingOption(name = StatName.STAMINA, statGains = statGainsToMap(intArrayOf(0, staminaGain, 0, 10, 0)), failureChance = 24).copy(skipReason = skipReason)

    private fun restConfig(
        stamina: Int = 228,
        floor: LongGoalStaminaFloor? = tennoSpringFloor,
        date: GameDate = seniorEarlyFebruary,
        scenario: String = "URA Finale",
        blacklist: List<StatName?> = emptyList(),
    ): TrainingConfig =
        createDefaultConfig(
            trainingOptions = listOf(restWit()),
            currentStats = mapOf(StatName.SPEED to 796, StatName.STAMINA to stamina, StatName.POWER to 394, StatName.GUTS to 320, StatName.WIT to 631),
            preferredDistance = "Medium",
            currentDate = date,
            scenario = scenario,
            blacklist = blacklist,
            longGoalStaminaFloor = floor,
        )

    @Test
    @DisplayName("Under the floor with STAMINA over the failure limit at low Energy, the turn rests instead of the Wit that passed")
    fun testGoalFloorRestFiresOnTheLiveWitLoopTurn() {
        assertEquals(51, seniorEarlyFebruary.day, "fixture turn must be 5 turns before the turn-56 goal")
        assertTrue(goalFloorRest(restConfig(), restStamina(), restWit(), energy = 29))
        assertTrue(goalFloorRest(restConfig(), restStamina(skipReason = "$SKIP_HIGH_FAILURE_CHANCE (risky)"), restWit(), energy = 29), "the risky-limit skip is the same failure gate")
    }

    @Test
    @DisplayName("One turn before the goal there is no turn left to train after a rest, so the pick stands; two turns out still rests")
    fun testGoalFloorRestNeedsTwoTurns() {
        val oneOut = restConfig(stamina = 246, floor = tennoSpringFloor.copy(floor = 450), date = GameDate(year = DateYear.SENIOR, month = DateMonth.APRIL, phase = DatePhase.EARLY))
        assertEquals(55, oneOut.currentDate.day)
        assertFalse(goalFloorRest(oneOut, restStamina(), restWit(), energy = 34))
        val twoOut = restConfig(stamina = 246, floor = tennoSpringFloor.copy(floor = 426), date = GameDate(year = DateYear.SENIOR, month = DateMonth.MARCH, phase = DatePhase.LATE))
        assertEquals(54, twoOut.currentDate.day)
        assertTrue(goalFloorRest(twoOut, restStamina(), restWit(), energy = 34))
    }

    @Test
    @DisplayName("Stamina at or above the floor, or no floor at all, never rests")
    fun testGoalFloorRestFloorBoundary() {
        assertFalse(goalFloorRest(restConfig(stamina = 355), restStamina(), restWit(), energy = 29))
        assertTrue(goalFloorRest(restConfig(stamina = 354), restStamina(), restWit(), energy = 29))
        assertFalse(goalFloorRest(restConfig(floor = null), restStamina(), restWit(), energy = 29))
    }

    @Test
    @DisplayName("STAMINA left out for any reason but the failure limit, blacklisted, missing or with a gain under 10 never rests")
    fun testGoalFloorRestOnlyForTheFailureGate() {
        assertFalse(goalFloorRest(restConfig(), restStamina(skipReason = Training.SKIP_UNREADABLE_FAILURE_CHANCE), restWit(), energy = 29), "an unread chance is not proof a rest helps")
        assertFalse(goalFloorRest(restConfig(), restStamina(skipReason = "low gain with charm"), restWit(), energy = 29))
        assertFalse(goalFloorRest(restConfig(), restStamina(skipReason = "irregular: not admitted"), restWit(), energy = 29))
        assertFalse(goalFloorRest(restConfig(), restStamina(skipReason = null), restWit(), energy = 29))
        assertFalse(goalFloorRest(restConfig(blacklist = listOf(StatName.STAMINA)), restStamina(), restWit(), energy = 29))
        assertFalse(goalFloorRest(restConfig(), null, restWit(), energy = 29), "a restricted STAMINA is in neither map")
        assertFalse(goalFloorRest(restConfig(), restStamina(staminaGain = 9), restWit(), energy = 29))
        assertFalse(goalFloorRest(restConfig(), restWit(), restWit(), energy = 29), "a non-STAMINA option passed as the skipped STAMINA is ignored")
    }

    @Test
    @DisplayName("Junior friendship mode and the Unity Cup gauge mode never rest for the floor")
    fun testGoalFloorRestOnlyInStatEfficiencyMode() {
        // Stamina 100 sits under both floors, so only the scoring-mode check can refuse these turns.
        val kikuka = LongGoalStaminaFloor("Kikuka Sho", 3000, 44, 120, 300)
        val junior = restConfig(stamina = 100, date = GameDate(year = DateYear.JUNIOR, month = DateMonth.NOVEMBER, phase = DatePhase.EARLY), floor = kikuka)
        assertFalse(goalFloorRest(junior, restStamina(), restWit(), energy = 29))
        val classic = restConfig(stamina = 100, date = GameDate(year = DateYear.CLASSIC, month = DateMonth.JANUARY, phase = DatePhase.EARLY), floor = kikuka)
        assertTrue(goalFloorRest(classic, restStamina(), restWit(), energy = 29), "the same inputs rest once the Classic year switches to ratio scoring")
        val unityClassic = restConfig(stamina = 100, date = classicLateJuly, scenario = "Unity Cup")
        assertFalse(goalFloorRest(unityClassic, restStamina(), restWit(), energy = 29))
        assertTrue(goalFloorRest(restConfig(stamina = 100, date = classicLateJuly), restStamina(), restWit(), energy = 29), "the same Classic turn rests in URA Finale")
        assertTrue(goalFloorRest(restConfig(stamina = 100, scenario = "Unity Cup"), restStamina(), restWit(), energy = 29), "Unity Cup rests from the Senior year")
    }

    @Test
    @DisplayName("At Energy where the curve gives 0% a rest cannot lower the chance (Practice Poor), so the pick stands")
    fun testGoalFloorRestNeedsEnergyARestCanFix() {
        assertFalse(goalFloorRest(restConfig(), restStamina(), restWit(), energy = 50))
        assertFalse(goalFloorRest(restConfig(), restStamina(), restWit(), energy = 100))
        assertTrue(goalFloorRest(restConfig(), restStamina(), restWit(), energy = 49))
    }

    @Test
    @DisplayName("No gate-passing pick (the bot already rests) or a STAMINA pick never adds a floor rest")
    fun testGoalFloorRestNeedsANonStaminaPick() {
        assertFalse(goalFloorRest(restConfig(), restStamina(), null, energy = 29))
        assertFalse(goalFloorRest(restConfig(), restStamina(), restStamina(skipReason = null), energy = 29))
    }

    @Test
    @DisplayName("Trackblazer disables character long-goal Stamina floor, override, and rest")
    fun testGoalFloorDisabledInTrackblazer() {
        val stayerFacts =
            GrandConcertFanFacts.parse(
                """{ "schemaVersion": 1, "universalCompletedRaceFanFloor": 7, "characters": {
                    "Eishin Flash": { "fanGoals": [], "mandatoryRaces": [
                        { "turn": 56, "isChoice": false, "options": [{ "raceName": "Tenno Sho (Spring)", "fansNeeded": 20000, "distanceMeters": 3200 }] }
                    ] } } }""",
            )!!
        assertNull(Training.resolveLongGoalStaminaFloor("Trackblazer", stayerFacts, "Eishin Flash", 50, hasUsableRecovery = false))
        assertEquals(
            LongGoalStaminaFloor("Tenno Sho (Spring)", 3200, 56, 477, 550),
            Training.resolveLongGoalStaminaFloor("URA Finale", stayerFacts, "Eishin Flash", 50, hasUsableRecovery = false),
        )
        val speed = goalFloorSpeed()
        val stamina = goalFloorStamina()
        val tbConfig = goalFloorConfig(listOf(speed, stamina), scenario = "Trackblazer", stamina = 200)
        assertNull(goalFloorOverride(tbConfig, scoresOf(tbConfig), speed))
        assertFalse(goalFloorRest(restConfig(scenario = "Trackblazer", stamina = 200), restStamina(), restWit(), energy = 29))
    }

    @Test
    @DisplayName("Turn before Kikuka Sho never rests even when a farther 3200m goal drives the active floor")
    fun testGoalFloorRestRespectsNearestImminentGoalBeforeKikuka() {
        val turnBeforeKikuka = GameDate(year = DateYear.CLASSIC, month = DateMonth.OCTOBER, phase = DatePhase.EARLY)
        assertEquals(43, turnBeforeKikuka.day)
        val floorWithImminentKikuka = LongGoalStaminaFloor("Tenno Sho (Spring)", 3200, 56, 376, 550, nearestGoalTurn = 44)
        val config = restConfig(stamina = 260, floor = floorWithImminentKikuka, date = turnBeforeKikuka)
        assertFalse(goalFloorRest(config, restStamina(), restWit(), energy = 29))
        // When STAMINA passes the failure gate on that same turn, goalFloorOverride still trains STAMINA.
        val speed = goalFloorSpeed()
        val stamina = goalFloorStamina()
        val trainConfig = goalFloorConfig(listOf(speed, stamina), stamina = 260, floor = floorWithImminentKikuka, date = turnBeforeKikuka)
        assertSame(stamina, goalFloorOverride(trainConfig, scoresOf(trainConfig), speed))
    }

    @Test
    @DisplayName("3200m goal floor recognizes axis-free and matching Long Turf recoveries and rejects wrong-distance, wrong-surface, wrong-style, or non-recovery skills")
    fun testHasUsableRecoveryForGoalFloor() {
        fun skill(name: String, iconId: Int, condition: String = "", description: String = "", inheritedUnique: Boolean = false) =
            SkillData(
                id = 1,
                name = name,
                description = description,
                iconId = iconId,
                cost = 180,
                evalPt = 217,
                condition = condition,
                precondition = "",
                bIsInheritedUnique = inheritedUnique,
                communityTier = null,
                upgrade = null,
                downgrade = null,
            )

        val db =
            mapOf(
                "Swinging Maestro" to skill("Swinging Maestro", iconId = 20022),
                "Corner Recovery" to skill("Corner Recovery", iconId = 20021),
                "Pace Recovery" to skill("Pace Recovery", iconId = 20021, condition = "running_style==2"),
                "Late Recovery" to skill("Late Recovery", iconId = 20021, condition = "running_style==3"),
                "Long Recovery" to skill("Long Recovery", iconId = 20021, condition = "distance_type==4"),
                "Mile Recovery" to skill("Mile Recovery", iconId = 20021, condition = "distance_type==2"),
                "Medium Recovery" to skill("Medium Recovery", iconId = 20021, condition = "distance_type==3"),
                "Sprint Recovery" to skill("Sprint Recovery", iconId = 20021, condition = "distance_type==1"),
                "Turf Recovery" to skill("Turf Recovery", iconId = 20021, condition = "ground_type==1"),
                "Dirt Recovery" to skill("Dirt Recovery", iconId = 20021, condition = "ground_type==2"),
                "Pure Heart" to skill("Pure Heart", iconId = 20021, description = "Recover endurance when well-positioned mid-race.", inheritedUnique = true),
                "Stamina Debuff" to skill("Stamina Debuff", iconId = 20024),
                "Speed Skill" to skill("Speed Skill", iconId = 20011),
            )

        assertFalse(hasUsableRecoveryForGoalFloor(emptyList(), "Auto", RunningStyle.LATE_SURGER, db::get))
        assertFalse(hasUsableRecoveryForGoalFloor(listOf("Speed Skill"), "Auto", RunningStyle.LATE_SURGER, db::get))
        assertFalse(hasUsableRecoveryForGoalFloor(listOf("Stamina Debuff"), "Auto", RunningStyle.LATE_SURGER, db::get))
        assertTrue(hasUsableRecoveryForGoalFloor(listOf("Swinging Maestro"), "Auto", RunningStyle.LATE_SURGER, db::get))
        assertTrue(hasUsableRecoveryForGoalFloor(listOf("Corner Recovery"), "Default", RunningStyle.LATE_SURGER, db::get))
        assertTrue(hasUsableRecoveryForGoalFloor(listOf("Late Recovery"), "Auto", RunningStyle.LATE_SURGER, db::get))
        assertFalse(hasUsableRecoveryForGoalFloor(listOf("Pace Recovery"), "Auto", RunningStyle.LATE_SURGER, db::get))
        // 3000m+ mandatory goals are all Long Turf: matching Long/Turf recoveries count, Mile/Medium/Sprint/Dirt do not.
        assertTrue(hasUsableRecoveryForGoalFloor(listOf("Long Recovery"), "Auto", RunningStyle.LATE_SURGER, db::get))
        assertTrue(hasUsableRecoveryForGoalFloor(listOf("Turf Recovery"), "Auto", RunningStyle.LATE_SURGER, db::get))
        assertFalse(hasUsableRecoveryForGoalFloor(listOf("Mile Recovery"), "Auto", RunningStyle.LATE_SURGER, db::get))
        assertFalse(hasUsableRecoveryForGoalFloor(listOf("Medium Recovery"), "Auto", RunningStyle.LATE_SURGER, db::get))
        assertFalse(hasUsableRecoveryForGoalFloor(listOf("Sprint Recovery"), "Auto", RunningStyle.LATE_SURGER, db::get))
        assertFalse(hasUsableRecoveryForGoalFloor(listOf("Dirt Recovery"), "Auto", RunningStyle.LATE_SURGER, db::get))
        // Inherited-unique and inferred-style recoveries count only when the trainee's style matches.
        assertTrue(hasUsableRecoveryForGoalFloor(listOf("Pure Heart"), "Auto", RunningStyle.LATE_SURGER, db::get))
        assertFalse(hasUsableRecoveryForGoalFloor(listOf("Pure Heart"), "Auto", RunningStyle.FRONT_RUNNER, db::get))
        // Explicit racing strategy setting overrides the trainee's default aptitude style.
        assertTrue(hasUsableRecoveryForGoalFloor(listOf("Pace Recovery"), "Pace", RunningStyle.LATE_SURGER, db::get))
        assertFalse(hasUsableRecoveryForGoalFloor(listOf("Late Recovery"), "Pace", RunningStyle.LATE_SURGER, db::get))
    }

    // ============================================================================
    // scoreFriendshipTraining Tests
    // ============================================================================

    @Test
    @DisplayName("Blue and green bars are prioritized with priority order blue > green > orange")
    fun testBarColorPriority() {
        // Blue bar should contribute most, green next, orange nothing.
        val blueBar = BarFillResult(statName = StatName.SPEED, fillPercent = 50.0, filledSegments = 2, dominantColor = "blue")
        val greenBar = BarFillResult(statName = StatName.SPEED, fillPercent = 50.0, filledSegments = 2, dominantColor = "green")
        val orangeBar = BarFillResult(statName = StatName.SPEED, fillPercent = 50.0, filledSegments = 2, dominantColor = "orange")

        val trainingWithBlue =
            createDefaultTrainingOption(
                relationshipBars = arrayListOf(blueBar),
            )
        val trainingWithGreen =
            createDefaultTrainingOption(
                relationshipBars = arrayListOf(greenBar),
            )
        val trainingWithOrange =
            createDefaultTrainingOption(
                relationshipBars = arrayListOf(orangeBar),
            )

        val blueScore = scoreFriendshipTraining(trainingWithBlue)
        val greenScore = scoreFriendshipTraining(trainingWithGreen)
        val orangeScore = scoreFriendshipTraining(trainingWithOrange)

        // Verify priority order: blue > green > orange.
        assertTrue(blueScore > greenScore, "Blue friendship bar should score higher than green")
        assertTrue(greenScore > orangeScore, "Green friendship bar should score higher than orange")
        assertTrue(blueScore > orangeScore, "Blue friendship bar should score higher than orange")
    }

    @Test
    @DisplayName("No bars returns negative infinity")
    fun testNoBarsReturnsNegativeInfinity() {
        val trainingWithNoBars =
            createDefaultTrainingOption(
                relationshipBars = arrayListOf(),
            )

        val score = scoreFriendshipTraining(trainingWithNoBars)

        assertEquals(Double.NEGATIVE_INFINITY, score, "Empty relationship bars should return negative infinity")
    }

    @Test
    @DisplayName("Only orange bars returns zero score")
    fun testOnlyOrangeBarsReturnsZero() {
        val orangeBar1 = BarFillResult(statName = StatName.SPEED, fillPercent = 85.0, filledSegments = 3, dominantColor = "orange")
        val orangeBar2 = BarFillResult(statName = StatName.SPEED, fillPercent = 95.0, filledSegments = 3, dominantColor = "orange")
        val orangeBar3 = BarFillResult(statName = StatName.SPEED, fillPercent = 100.0, filledSegments = 4, dominantColor = "orange")

        val trainingWithOnlyOrange =
            createDefaultTrainingOption(
                relationshipBars = arrayListOf(orangeBar1, orangeBar2, orangeBar3),
            )

        val score = scoreFriendshipTraining(trainingWithOnlyOrange)

        assertEquals(0.0, score, "A zero score should be given with only orange bars for the training")
    }

    @Test
    @DisplayName("On an equal bond score, Wit is preferred (free-energy tiebreak)")
    fun testWitPreferredOnBondTie() {
        val witScore = scoreFriendshipTraining(createDefaultTrainingOption(name = StatName.WIT, relationshipBars = arrayListOf(BarFillResult(StatName.SPEED, 50.0, 2, "blue"))))
        val speedScore = scoreFriendshipTraining(createDefaultTrainingOption(name = StatName.SPEED, relationshipBars = arrayListOf(BarFillResult(StatName.SPEED, 50.0, 2, "blue"))))
        assertTrue(witScore > speedScore, "Wit should edge out Speed on an equal bond score since it costs no energy")
    }

    @Test
    @DisplayName("On an equal bond score, Guts is avoided (costly-energy penalty)")
    fun testGutsAvoidedOnBondTie() {
        val gutsScore = scoreFriendshipTraining(createDefaultTrainingOption(name = StatName.GUTS, relationshipBars = arrayListOf(BarFillResult(StatName.SPEED, 50.0, 2, "blue"))))
        val speedScore = scoreFriendshipTraining(createDefaultTrainingOption(name = StatName.SPEED, relationshipBars = arrayListOf(BarFillResult(StatName.SPEED, 50.0, 2, "blue"))))
        assertTrue(speedScore > gutsScore, "Guts should fall below Speed on an equal bond score since it costs the most energy")
    }

    @Test
    @DisplayName("The energy tiebreak never overrides a genuine bond advantage")
    fun testEnergyTiebreakDoesNotOverrideBond() {
        // Speed carries an extra green bar (>= 0.5 more bond); Wit's small free-energy tiebreak must not flip it.
        val speedScore =
            scoreFriendshipTraining(
                createDefaultTrainingOption(name = StatName.SPEED, relationshipBars = arrayListOf(BarFillResult(StatName.SPEED, 50.0, 2, "blue"), BarFillResult(StatName.SPEED, 50.0, 2, "green"))),
            )
        val witScore = scoreFriendshipTraining(createDefaultTrainingOption(name = StatName.WIT, relationshipBars = arrayListOf(BarFillResult(StatName.SPEED, 50.0, 2, "blue"))))
        assertTrue(speedScore > witScore, "A genuinely better bond (extra green bar) must beat Wit's tiebreak")
    }

    // ============================================================================
    // calculateStatEfficiencyScore Tests
    // ============================================================================

    @Test
    @DisplayName("Stats furthest behind target get highest multiplier")
    fun testStatsBehindTargetGetHigherMultiplier() {
        val currentStats =
            mapOf(
                StatName.SPEED to 300,
                StatName.STAMINA to 600,
                StatName.POWER to 300,
                StatName.GUTS to 300,
                StatName.WIT to 300,
            )

        val speedTraining =
            createDefaultTrainingOption(
                name = StatName.SPEED,
                statGains = statGainsToMap(intArrayOf(30, 0, 15, 0, 0)),
            )
        val staminaTraining =
            createDefaultTrainingOption(
                name = StatName.STAMINA,
                statGains = statGainsToMap(intArrayOf(0, 45, 0, 20, 0)),
            )

        val config =
            createDefaultConfig(
                trainingOptions = listOf(speedTraining, staminaTraining),
                currentStats = currentStats,
                preferredDistance = "Medium",
            )

        val speedScore = calculateStatEfficiencyScore(config, speedTraining)
        val staminaScore = calculateStatEfficiencyScore(config, staminaTraining)

        assertTrue(speedScore > staminaScore, "Speed should score higher than Stamina due to being more behind target and is higher in the stat priority list")
    }

    @Test
    @DisplayName("High main stat gains get bonus multiplier")
    fun testHighMainStatGainsGetBonus() {
        val currentStats =
            mapOf(
                StatName.SPEED to 600,
                StatName.STAMINA to 600,
                StatName.POWER to 600,
                StatName.GUTS to 600,
                StatName.WIT to 600,
            )

        val highMainStatTraining =
            createDefaultTrainingOption(
                name = StatName.SPEED,
                statGains = statGainsToMap(intArrayOf(35, 0, 10, 0, 0)),
            )
        val lowMainStatTraining =
            createDefaultTrainingOption(
                name = StatName.SPEED,
                statGains = statGainsToMap(intArrayOf(20, 0, 10, 0, 0)),
            )

        val config =
            createDefaultConfig(
                trainingOptions = listOf(highMainStatTraining, lowMainStatTraining),
                currentStats = currentStats,
            )

        val highScore = calculateStatEfficiencyScore(config, highMainStatTraining)
        val lowScore = calculateStatEfficiencyScore(config, lowMainStatTraining)

        val expectedRatio = 35.0 / 20.0
        val actualRatio = highScore / lowScore
        assertTrue(actualRatio > expectedRatio, "High main stat gains (30+) should get bonus beyond just stat gain difference")
    }

    @Test
    @DisplayName("Spark bonus applies for stats below 600 when enabled")
    fun testSparkBonusAppliesForLowStats() {
        val currentStats =
            mapOf(
                StatName.SPEED to 400,
                StatName.STAMINA to 400,
                StatName.POWER to 400,
                StatName.GUTS to 400,
                StatName.WIT to 400,
            )

        val speedTraining =
            createDefaultTrainingOption(
                name = StatName.SPEED,
                statGains = statGainsToMap(intArrayOf(20, 0, 10, 0, 0)),
            )

        val configWithSpark =
            createDefaultConfig(
                trainingOptions = listOf(speedTraining),
                currentStats = currentStats,
                focusOnSparkStatTarget = listOf(StatName.SPEED),
            )
        val configWithoutSpark =
            createDefaultConfig(
                trainingOptions = listOf(speedTraining),
                currentStats = currentStats,
                focusOnSparkStatTarget = emptyList(),
            )

        val sparkScore = calculateStatEfficiencyScore(configWithSpark, speedTraining)
        val noSparkScore = calculateStatEfficiencyScore(configWithoutSpark, speedTraining)

        assertTrue(sparkScore > noSparkScore, "Spark bonus should increase score for stats below 600")
    }

    @Test
    @DisplayName("Zero stat gains return zero score")
    fun testZeroStatGainsReturnZero() {
        val training =
            createDefaultTrainingOption(
                name = StatName.SPEED,
                statGains = statGainsToMap(intArrayOf(0, 0, 0, 0, 0)),
            )

        val config = createDefaultConfig(trainingOptions = listOf(training))
        val score = calculateStatEfficiencyScore(config, training)

        assertEquals(0.0, score, "Training with no stat gains should return zero")
    }

    // ============================================================================
    // Soft-cap (July 2026 rebalance, >1200 half-value) Tests
    // ============================================================================

    @Test
    @DisplayName("Soft cap: gains landing below 1200 keep full value")
    fun testSoftCapBelowCapFullValue() {
        assertEquals(20.0, softCapAdjustedGain(1000, 20), 0.001)
        assertEquals(20.0, softCapAdjustedGain(1180, 20), 0.001)
    }

    @Test
    @DisplayName("Soft cap: a gain straddling 1200 keeps full value below the line and half above")
    fun testSoftCapStraddlingGain() {
        // 10 points to reach 1200 at full value + 10 points above at half = 15.
        assertEquals(15.0, softCapAdjustedGain(1190, 20), 0.001)
    }

    @Test
    @DisplayName("Soft cap: gains entirely above 1200 count at half value")
    fun testSoftCapAboveCapHalfValue() {
        assertEquals(10.0, softCapAdjustedGain(1200, 20), 0.001)
        assertEquals(10.0, softCapAdjustedGain(1500, 20), 0.001)
    }

    @Test
    @DisplayName("Soft cap: zero gain and an unknown current stat are safe")
    fun testSoftCapEdgeCases() {
        assertEquals(0.0, softCapAdjustedGain(1300, 0), 0.001)
        // An unknown current stat (absent key -> 0, or the -1 OCR-miss sentinel) must never discount.
        assertEquals(20.0, softCapAdjustedGain(0, 20), 0.001)
        assertEquals(20.0, softCapAdjustedGain(-1, 20), 0.001)
    }

    @Test
    @DisplayName("Soft cap applies to side-stat gains above 1200, pinned by an exact composite score")
    fun testSoftCapAppliesToSideStats() {
        // SPEED (main) below the cap at full value; WIT (side) above the cap at half value.
        val training =
            createDefaultTrainingOption(
                name = StatName.SPEED,
                statGains = statGainsToMap(intArrayOf(20, 0, 0, 0, 10)),
            )
        val config =
            createDefaultConfig(
                trainingOptions = listOf(training),
                currentStats = mapOf(StatName.SPEED to 600, StatName.STAMINA to 120, StatName.POWER to 120, StatName.GUTS to 120, StatName.WIT to 1260),
            ).copy(statTargets = mapOf(StatName.SPEED to 1000, StatName.STAMINA to 300, StatName.POWER to 300, StatName.GUTS to 300, StatName.WIT to 2100))

        // Both stats sit at 60% completion (ratio 3.0). SPEED: 20 x 3.0 x 1.5 priority = 90.
        // WIT: effective gain 5.0 (10 halved above the cap) x 3.0 x 1.2 priority = 18. Total 108.
        val score = calculateStatEfficiencyScore(config, training)
        assertEquals(108.0, score, 0.001, "Side-stat gains above 1200 must be discounted in the composite score")
    }

    @Test
    @DisplayName("Soft cap halves the stat-efficiency score above 1200 at equal completion")
    fun testSoftCapHalvesEfficiencyScoreAboveCap() {
        val training =
            createDefaultTrainingOption(
                name = StatName.SPEED,
                statGains = statGainsToMap(intArrayOf(20, 0, 0, 0, 0)),
            )
        // Same 60% completion on both sides of the cap so every other multiplier is identical.
        val belowCap =
            createDefaultConfig(
                trainingOptions = listOf(training),
                currentStats = mapOf(StatName.SPEED to 600, StatName.STAMINA to 120, StatName.POWER to 120, StatName.GUTS to 120, StatName.WIT to 120),
            ).copy(statTargets = mapOf(StatName.SPEED to 1000, StatName.STAMINA to 300, StatName.POWER to 300, StatName.GUTS to 300, StatName.WIT to 300))
        val aboveCap =
            createDefaultConfig(
                trainingOptions = listOf(training),
                currentStats = mapOf(StatName.SPEED to 1260, StatName.STAMINA to 120, StatName.POWER to 120, StatName.GUTS to 120, StatName.WIT to 120),
            ).copy(statTargets = mapOf(StatName.SPEED to 2100, StatName.STAMINA to 300, StatName.POWER to 300, StatName.GUTS to 300, StatName.WIT to 300))

        val belowScore = calculateStatEfficiencyScore(belowCap, training)
        val aboveScore = calculateStatEfficiencyScore(aboveCap, training)

        assertTrue(belowScore > 0.0, "The below-cap control score must be positive")
        assertEquals(belowScore / 2.0, aboveScore, 0.001, "A gain entirely above 1200 should score at exactly half weight")
    }

    // ============================================================================
    // calculateRelationshipScore Tests
    // ============================================================================

    @Test
    @DisplayName("Diminishing returns apply as bars fill up")
    fun testDiminishingReturnsForFilledBars() {
        val lowFillBar = BarFillResult(statName = StatName.SPEED, fillPercent = 20.0, filledSegments = 1, dominantColor = "blue")
        val highFillBar = BarFillResult(statName = StatName.SPEED, fillPercent = 70.0, filledSegments = 3, dominantColor = "green")

        val lowFillTraining =
            createDefaultTrainingOption(
                relationshipBars = arrayListOf(lowFillBar),
            )
        val highFillTraining =
            createDefaultTrainingOption(
                relationshipBars = arrayListOf(highFillBar),
            )

        val config = createDefaultConfig(trainingOptions = listOf(lowFillTraining, highFillTraining))

        val lowFillScore = calculateRelationshipScore(config, lowFillTraining)
        val highFillScore = calculateRelationshipScore(config, highFillTraining)

        assertTrue(lowFillScore > highFillScore, "Lower fill bars should score higher due to diminishing returns")
    }

    // ============================================================================
    // calculateMiscScore Tests
    // ============================================================================

    @Test
    @DisplayName("Trainings with skill hints score higher than those without")
    fun testSkillHintsAdd10PointsEach() {
        val speedTraining = createDefaultTrainingOption(name = StatName.SPEED)
        val staminaTraining = createDefaultTrainingOption(name = StatName.STAMINA)

        // Speed has 2 skill hints, Stamina has 0.
        val config =
            createDefaultConfig(
                trainingOptions = listOf(speedTraining, staminaTraining),
                skillHintsPerLocation =
                    mapOf(
                        StatName.SPEED to 2,
                        StatName.STAMINA to 0,
                        StatName.POWER to 0,
                        StatName.GUTS to 0,
                        StatName.WIT to 0,
                    ),
            )

        val speedScore = calculateMiscScore(config, speedTraining)
        val staminaScore = calculateMiscScore(config, staminaTraining)

        assertTrue(speedScore > staminaScore, "A training with skill hints should score higher than a training with no skill hints")
    }

    @Test
    @DisplayName("The skill-hint bonus stays inside the bounded 0-100 misc score")
    fun testSkillHintBonusStaysBounded() {
        // A hint must not inflate the Year 2+ score past its bounded misc band; the preference is decided in selectBestTrainingWithHintPriority.
        val training = createDefaultTrainingOption(name = StatName.SPEED)
        val oneHint = createDefaultConfig(trainingOptions = listOf(training),
                skillHintsPerLocation =
                    mapOf(
                        StatName.SPEED to 1,
                        StatName.STAMINA to 0,
                        StatName.POWER to 0,
                        StatName.GUTS to 0,
                        StatName.WIT to 0,
                    ),
            )
        val manyHints = createDefaultConfig(trainingOptions = listOf(training),
                skillHintsPerLocation =
                    mapOf(
                        StatName.SPEED to 9,
                        StatName.STAMINA to 0,
                        StatName.POWER to 0,
                        StatName.GUTS to 0,
                        StatName.WIT to 0,
                    ),
            )

        assertEquals(60.0, calculateMiscScore(oneHint, training), 1e-9)
        assertEquals(100.0, calculateMiscScore(manyHints, training), 1e-9)
    }

    @Test
    @DisplayName("A hinted training at 80% of the best score wins")
    fun testHintedTrainingWithinShareWins() {
        val hinted = createDefaultTrainingOption(name = StatName.SPEED, numSkillHints = 1)
        val plain = createDefaultTrainingOption(name = StatName.STAMINA, numSkillHints = 0)
        val scores = mapOf(hinted to 80.0, plain to 100.0)

        val best = selectBestTrainingWithHintPriority(scores, enablePrioritizeSkillHints = true)

        assertEquals(StatName.SPEED, best?.name, "A hinted training nearly as good as the best should be preferred")
    }

    @Test
    @DisplayName("A hinted training at 70% of the best score loses to the best")
    fun testHintedTrainingBelowShareLoses() {
        val hinted = createDefaultTrainingOption(name = StatName.SPEED, numSkillHints = 1)
        val plain = createDefaultTrainingOption(name = StatName.STAMINA, numSkillHints = 0)
        val scores = mapOf(hinted to 70.0, plain to 100.0)

        val best = selectBestTrainingWithHintPriority(scores, enablePrioritizeSkillHints = true)

        assertEquals(StatName.STAMINA, best?.name, "A hint must not buy a training that is clearly worse than the best")
    }

    @Test
    @DisplayName("A hinted training exactly at the share wins")
    fun testHintedTrainingAtShareWins() {
        val hinted = createDefaultTrainingOption(name = StatName.SPEED, numSkillHints = 1)
        val plain = createDefaultTrainingOption(name = StatName.STAMINA, numSkillHints = 0)
        val scores = mapOf(hinted to Training.HINT_PRIORITY_MIN_SCORE_SHARE * 200.0, plain to 200.0)

        val best = selectBestTrainingWithHintPriority(scores, enablePrioritizeSkillHints = true)

        assertEquals(StatName.SPEED, best?.name)
    }

    @Test
    @DisplayName("With a best score of 0 there is no meaningful share, so a hinted training below it still wins")
    fun testHintedTrainingWinsWhenBestScoreIsZero() {
        // Junior friendship scoring: an all-orange board scores 0.0, and Guts carries the -0.2 energy tiebreak.
        val hintedGuts = createDefaultTrainingOption(name = StatName.GUTS, numSkillHints = 1)
        val plainSpeed = createDefaultTrainingOption(name = StatName.SPEED, numSkillHints = 0)
        val scores = mapOf(hintedGuts to -0.2, plainSpeed to 0.0)

        val best = selectBestTrainingWithHintPriority(scores, enablePrioritizeSkillHints = true)

        assertEquals(StatName.GUTS, best?.name)
    }

    @Test
    @DisplayName("With every score at 0 a hinted training wins")
    fun testHintedTrainingWinsWhenAllScoresAreZero() {
        val plainSpeed = createDefaultTrainingOption(name = StatName.SPEED, numSkillHints = 0)
        val hintedPower = createDefaultTrainingOption(name = StatName.POWER, numSkillHints = 1)
        val plainWit = createDefaultTrainingOption(name = StatName.WIT, numSkillHints = 0)
        val scores = mapOf(plainSpeed to 0.0, hintedPower to 0.0, plainWit to 0.0)

        val best = selectBestTrainingWithHintPriority(scores, enablePrioritizeSkillHints = true)

        assertEquals(StatName.POWER, best?.name)
    }

    @Test
    @DisplayName("A blacklisted hinted training cannot win")
    fun testBlacklistedHintedTrainingCannotWin() {
        // The blacklist zeroes the Year 2+ score; a zero-scored hinted option must not beat a real one.
        val classicDate = GameDate(year = DateYear.CLASSIC, month = DateMonth.JANUARY, phase = DatePhase.EARLY)
        val hinted = createDefaultTrainingOption(name = StatName.GUTS, statGains = statGainsToMap(intArrayOf(0, 0, 8, 20, 0)), numSkillHints = 1)
        val plain = createDefaultTrainingOption(name = StatName.SPEED, statGains = statGainsToMap(intArrayOf(20, 0, 8, 0, 0)))
        val config =
            createDefaultConfig(
                trainingOptions = listOf(hinted, plain),
                currentDate = classicDate,
                blacklist = listOf(StatName.GUTS),
                skillHintsPerLocation = StatName.entries.associateWith { if (it == StatName.GUTS) 1 else 0 },
            )
        val scores = listOf(hinted, plain).associateWith { calculateRawTrainingScore(config, it) }

        val best = selectBestTrainingWithHintPriority(scores, enablePrioritizeSkillHints = true)

        assertEquals(0.0, scores[hinted])
        assertEquals(StatName.SPEED, best?.name, "A blacklisted stat is never trained even when it shows a hint")
    }

    @Test
    @DisplayName("Logged career: a weak hinted Guts turn no longer beats a double-rainbow Speed turn")
    fun testLoggedDoubleRainbowSpeedBeatsWeakHintedGuts() {
        // Unity Cup Vodka, Senior Early October: hinted GUTS 7/0/15/14/0 was trained over SPEED 55/0/24/0/0 with two rainbows (logged).
        val senior = GameDate(year = DateYear.SENIOR, month = DateMonth.OCTOBER, phase = DatePhase.EARLY)
        val speed = loggedOption(StatName.SPEED, intArrayOf(55, 0, 24, 0, 0), rainbows = 2, level = 5, bars = listOf("orange" to 100.0, "orange" to 100.0))
        val stamina = loggedOption(StatName.STAMINA, intArrayOf(0, 27, 0, 17, 0), level = 3, bars = listOf("orange" to 38.0, "orange" to 100.0, "orange" to 88.0))
        val power = loggedOption(StatName.POWER, intArrayOf(0, 6, 19, 0, 0), level = 4)
        val guts = loggedOption(StatName.GUTS, intArrayOf(7, 0, 15, 14, 0), level = 4, hints = 1, bars = listOf("orange" to 65.0))
        val wit = loggedOption(StatName.WIT, intArrayOf(6, 0, 0, 0, 12), level = 3, bars = listOf("blue" to 8.0, "orange" to 100.0))
        val options = listOf(speed, stamina, power, guts, wit)
        val config =
            loggedConfig(
                options,
                senior,
                "Unity Cup",
                stats = intArrayOf(1061, 328, 726, 371, 322),
                targets = intArrayOf(1200, 450, 900, 250, 600),
                priority = listOf(StatName.SPEED, StatName.POWER, StatName.WIT, StatName.STAMINA, StatName.GUTS),
                spark = listOf(StatName.SPEED, StatName.POWER),
            )
        val scores = options.associateWith { calculateRawTrainingScore(config, it) }

        val best = selectBestTrainingWithHintPriority(scores, enablePrioritizeSkillHints = true)

        assertEquals(StatName.SPEED, best?.name)
    }

    @Test
    @DisplayName("Logged career: a strong hinted Guts turn keeps its preference over a nearby Speed turn")
    fun testLoggedStrongHintedGutsKeepsPreference() {
        // URA Super Creek, Senior Early January: hinted GUTS 7/0/77/80/0 against SPEED 30/0/22/0/0 with two rainbows; the hinted option
        // lands between 75% and 85% of the best, so it keeps the preference.
        val senior = GameDate(year = DateYear.SENIOR, month = DateMonth.JANUARY, phase = DatePhase.EARLY)
        val speed = loggedOption(StatName.SPEED, intArrayOf(30, 0, 22, 0, 0), rainbows = 2, level = 4, bars = listOf("green" to 50.0, "orange" to 87.0, "orange" to 77.0, "orange" to 75.0))
        val stamina = loggedOption(StatName.STAMINA, intArrayOf(0, 17, 0, 7, 0), level = 1, bars = listOf("blue" to 33.0))
        val power = loggedOption(StatName.POWER, intArrayOf(0, 9, 19, 0, 0), level = 1, bars = listOf("orange" to 100.0))
        val guts = loggedOption(StatName.GUTS, intArrayOf(7, 0, 77, 80, 0), level = 1, hints = 1, bars = listOf("green" to 56.0))
        val wit = loggedOption(StatName.WIT, intArrayOf(2, 0, 0, 0, 4), level = 1)
        val options = listOf(speed, stamina, power, guts, wit)
        val config =
            loggedConfig(
                options,
                senior,
                "URA Finale",
                stats = intArrayOf(633, 402, 457, 237, 237),
                targets = intArrayOf(1200, 650, 1000, 250, 450),
                priority = listOf(StatName.SPEED, StatName.STAMINA, StatName.WIT, StatName.POWER, StatName.GUTS),
                spark = listOf(StatName.SPEED, StatName.STAMINA),
            )
        val scores = options.associateWith { calculateRawTrainingScore(config, it) }
        val share = scores.getValue(guts) / scores.getValue(speed)

        val best = selectBestTrainingWithHintPriority(scores, enablePrioritizeSkillHints = true)

        assertTrue(share in 0.75..0.85, "fixture should sit between the 75% and 85% shares, was $share")
        assertEquals(StatName.GUTS, best?.name)
    }

    private fun loggedOption(
        name: StatName,
        gains: IntArray,
        rainbows: Int = 0,
        level: Int,
        hints: Int = 0,
        bars: List<Pair<String, Double>> = emptyList(),
    ): TrainingOption =
        TrainingOption(
            name = name,
            statGains = statGainsToMap(gains),
            failureChance = 0,
            relationshipBars = ArrayList(bars.map { (color, fill) -> BarFillResult(name, fill, 0, color) }),
            numRainbow = rainbows,
            numSkillHints = hints,
            trainingLevel = level,
        )

    private fun loggedConfig(
        options: List<TrainingOption>,
        date: GameDate,
        scenario: String,
        stats: IntArray,
        targets: IntArray,
        priority: List<StatName>,
        spark: List<StatName>,
    ): TrainingConfig =
        TrainingConfig(
            currentStats = statGainsToMap(stats),
            statPrioritization = priority,
            statTargets = statGainsToMap(targets),
            currentDate = date,
            scenario = scenario,
            enableRainbowTrainingBonus = false,
            focusOnSparkStatTarget = spark,
            blacklist = emptyList(),
            disableTrainingOnMaxedStat = true,
            trainingOptions = options,
            skillHintsPerLocation = options.associate { it.name to it.numSkillHints },
            enableTrainingLevelWeighting = true,
        )

    @Test
    @DisplayName("Hint priority is ignored when prioritization is disabled")
    fun testHintPriorityIgnoredWhenDisabled() {
        val hinted = createDefaultTrainingOption(name = StatName.SPEED, numSkillHints = 1)
        val plain = createDefaultTrainingOption(name = StatName.STAMINA, numSkillHints = 0)
        val scores = mapOf(hinted to 10.0, plain to 99.0)

        val best = selectBestTrainingWithHintPriority(scores, enablePrioritizeSkillHints = false)

        assertEquals(StatName.STAMINA, best?.name, "With prioritization off, the highest-scored training should win regardless of hints")
    }

    @Test
    @DisplayName("Hint priority falls back to the top score when no training has a hint")
    fun testHintPriorityFallsBackWhenNoHints() {
        val a = createDefaultTrainingOption(name = StatName.SPEED, numSkillHints = 0)
        val b = createDefaultTrainingOption(name = StatName.POWER, numSkillHints = 0)
        val scores = mapOf(a to 30.0, b to 80.0)

        val best = selectBestTrainingWithHintPriority(scores, enablePrioritizeSkillHints = true)

        assertEquals(StatName.POWER, best?.name, "When no training carries a hint, the highest-scored training should win")
    }

    @Test
    @DisplayName("Hint priority picks the highest-scored training among the hinted ones")
    fun testHintPriorityPicksBestAmongHinted() {
        val lowHinted = createDefaultTrainingOption(name = StatName.SPEED, numSkillHints = 1)
        val highHinted = createDefaultTrainingOption(name = StatName.POWER, numSkillHints = 2)
        val plain = createDefaultTrainingOption(name = StatName.STAMINA, numSkillHints = 0)
        val scores = mapOf(lowHinted to 75.0, highHinted to 80.0, plain to 99.0)

        val best = selectBestTrainingWithHintPriority(scores, enablePrioritizeSkillHints = true)

        assertEquals(StatName.POWER, best?.name, "Among hinted trainings the highest-scored one should win")
    }

    // ============================================================================
    // calculateRawTrainingScore Tests
    // ============================================================================

    @Test
    @DisplayName("Blacklisted training returns zero score")
    fun testBlacklistedTrainingReturnsZero() {
        val training = createDefaultTrainingOption(name = StatName.SPEED)

        val config =
            createDefaultConfig(
                trainingOptions = listOf(training),
                blacklist = listOf(StatName.SPEED),
            )

        val score = calculateRawTrainingScore(config, training)

        assertEquals(0.0, score, "Blacklisted training should return zero score")
    }

    @Test
    @DisplayName("Training at stat cap returns zero score")
    fun testTrainingAtStatCapReturnsZero() {
        val currentStats =
            mapOf(
                StatName.SPEED to 1200,
                StatName.STAMINA to 400,
                StatName.POWER to 400,
                StatName.GUTS to 400,
                StatName.WIT to 400,
            )

        val training =
            createDefaultTrainingOption(
                name = StatName.SPEED,
                statGains = statGainsToMap(intArrayOf(60, 0, 30, 0, 0)),
            )

        val config =
            createDefaultConfig(
                trainingOptions = listOf(training),
                currentStats = currentStats,
                // Pinned like the finale tests: at scenario="Unknown" the cap stays 1200, so a
                // 1200 stat exercises the at-cap branch this test is named for.
                scenario = "Unknown",
            )

        val score = calculateRawTrainingScore(config, training)

        assertEquals(0.0, score, "Training that would exceed stat cap should return zero score")
    }

    @Test
    @DisplayName("Spark-raised band above the base cap still allows rainbow training")
    fun testSparkRaisedBandAllowsRainbowTraining() {
        // Inherited blue sparks raise the personal cap by up to SPARK_CAP_HEADROOM above the
        // base scenario cap, so a stat past the base cap is not necessarily maxed. The buffer
        // check still applies, so only the one-time rainbow allowance trains here - but it must
        // not be zeroed by the hard at-cap skip.
        val currentStats =
            mapOf(
                StatName.SPEED to 1250,
                StatName.STAMINA to 400,
                StatName.POWER to 400,
                StatName.GUTS to 400,
                StatName.WIT to 400,
            )

        val rainbowTraining =
            createDefaultTrainingOption(
                name = StatName.SPEED,
                statGains = statGainsToMap(intArrayOf(60, 0, 30, 0, 0)),
                numRainbow = 1,
            )

        val config =
            createDefaultConfig(
                trainingOptions = listOf(rainbowTraining),
                currentStats = currentStats,
                // scenario="Unknown" pins the base cap at 1200, so 1250 sits inside the spark band.
                scenario = "Unknown",
            )

        val score = calculateRawTrainingScore(config, rainbowTraining)

        assertTrue(score > 0.0, "A stat inside the spark-raised band (base cap..base cap + headroom) should still score for rainbow training")
    }

    @Test
    @DisplayName("Stat at the base cap plus spark headroom returns zero even for rainbow training")
    fun testStatAtSparkHeadroomCeilingReturnsZero() {
        val currentStats =
            mapOf(
                StatName.SPEED to 1200 + Training.SPARK_CAP_HEADROOM,
                StatName.STAMINA to 400,
                StatName.POWER to 400,
                StatName.GUTS to 400,
                StatName.WIT to 400,
            )

        val rainbowTraining =
            createDefaultTrainingOption(
                name = StatName.SPEED,
                statGains = statGainsToMap(intArrayOf(60, 0, 30, 0, 0)),
                numRainbow = 1,
            )

        val config =
            createDefaultConfig(
                trainingOptions = listOf(rainbowTraining),
                currentStats = currentStats,
                scenario = "Unknown",
            )

        val score = calculateRawTrainingScore(config, rainbowTraining)

        assertEquals(0.0, score, "No personal cap can exceed base cap + SPARK_CAP_HEADROOM, so this is a true max and must score zero")
    }

    @Test
    @DisplayName("Maxed stat with disableTrainingOnMaxedStat returns zero")
    fun testMaxedStatWithDisableSettingReturnsZero() {
        val currentStats =
            mapOf(
                StatName.SPEED to 1999,
                StatName.STAMINA to 400,
                StatName.POWER to 400,
                StatName.GUTS to 400,
                StatName.WIT to 400,
            )

        val training =
            createDefaultTrainingOption(
                name = StatName.SPEED,
                statGains = statGainsToMap(intArrayOf(60, 0, 30, 0, 0)),
            )

        val config =
            createDefaultConfig(
                trainingOptions = listOf(training),
                currentStats = currentStats,
                disableTrainingOnMaxedStat = true,
            )

        val score = calculateRawTrainingScore(config, training)

        assertEquals(0.0, score, "Training for would-be maxed stat should return zero when disableTrainingOnMaxedStat is true")
    }

    @Test
    @DisplayName("Rainbow training scores higher")
    fun testRainbowMultiplierInYear2Plus() {
        val rainbowTraining =
            createDefaultTrainingOption(
                name = StatName.SPEED,
                statGains = statGainsToMap(intArrayOf(30, 0, 15, 0, 0)),
                numRainbow = 1,
            )
        val normalTraining =
            createDefaultTrainingOption(
                name = StatName.SPEED,
                statGains = statGainsToMap(intArrayOf(30, 0, 15, 0, 0)),
                numRainbow = 0,
            )

        val config =
            createDefaultConfig(
                trainingOptions = listOf(rainbowTraining, normalTraining),
                currentDate = GameDate(year = DateYear.CLASSIC, month = DateMonth.DECEMBER, phase = DatePhase.LATE),
                enableRainbowTrainingBonus = true,
            )

        val rainbowScore = calculateRawTrainingScore(config, rainbowTraining)
        val normalScore = calculateRawTrainingScore(config, normalTraining)

        assertTrue(rainbowScore > normalScore, "Rainbow training should score higher")
    }

    @Test
    @DisplayName("Training with relationship bars uses different weights")
    fun testRelationshipBarsChangeWeightDistribution() {
        val bar = BarFillResult(statName = StatName.SPEED, fillPercent = 20.0, filledSegments = 2, dominantColor = "blue")
        val trainingWithBars =
            createDefaultTrainingOption(
                name = StatName.SPEED,
                statGains = statGainsToMap(intArrayOf(20, 0, 10, 0, 0)),
                relationshipBars = arrayListOf(bar),
            )
        val trainingWithoutBars =
            createDefaultTrainingOption(
                name = StatName.SPEED,
                statGains = statGainsToMap(intArrayOf(20, 0, 10, 0, 0)),
                relationshipBars = arrayListOf(),
            )

        val config =
            createDefaultConfig(
                trainingOptions = listOf(trainingWithBars, trainingWithoutBars),
            )

        val withBarsScore = calculateRawTrainingScore(config, trainingWithBars)
        val withoutBarsScore = calculateRawTrainingScore(config, trainingWithoutBars)

        // Both should have positive scores, and the relationship bar contribution should affect total.
        assertTrue(withBarsScore > 0, "Training with bars should have positive score")
        assertTrue(withoutBarsScore > 0, "Training without bars should have positive score")
        // The training with bars gets relationship contribution.
        assertNotEquals(withBarsScore, withoutBarsScore, "Scores should differ based on relationship bars presence")
    }

    @Test
    @DisplayName("Rainbow bonus is reduced when enableRainbowTrainingBonus is false")
    fun testReducedRainbowBonusWhenDisabled() {
        val rainbowTraining =
            createDefaultTrainingOption(
                name = StatName.SPEED,
                statGains = statGainsToMap(intArrayOf(30, 0, 15, 0, 0)),
                numRainbow = 1,
            )
        val normalTraining =
            createDefaultTrainingOption(
                name = StatName.SPEED,
                statGains = statGainsToMap(intArrayOf(30, 0, 15, 0, 0)),
                numRainbow = 0,
            )

        val config =
            createDefaultConfig(
                trainingOptions = listOf(rainbowTraining, normalTraining),
                currentDate = GameDate(year = DateYear.CLASSIC, month = DateMonth.DECEMBER, phase = DatePhase.LATE),
                enableRainbowTrainingBonus = false,
            )

        val rainbowScore = calculateRawTrainingScore(config, rainbowTraining)
        val normalScore = calculateRawTrainingScore(config, normalTraining)

        assertTrue(rainbowScore > normalScore, "Rainbow training should still score higher when bonus is disabled")
    }

    // ============================================================================
    // scoreUnityCupTraining Tests
    // ============================================================================

    @Test
    @DisplayName("Spirit gauges ready to burst get highest priority")
    fun testSpiritGaugesReadyToBurstHighestPriority() {
        val trainingWithBurst =
            createDefaultTrainingOption(
                name = StatName.SPEED,
                numSpiritGaugesReadyToBurst = 1,
                numSpiritGaugesCanFill = 0,
            )
        val trainingWithFill =
            createDefaultTrainingOption(
                name = StatName.STAMINA,
                numSpiritGaugesReadyToBurst = 0,
                numSpiritGaugesCanFill = 3,
            )
        val trainingWithNoGauges =
            createDefaultTrainingOption(
                name = StatName.POWER,
                numSpiritGaugesReadyToBurst = 0,
                numSpiritGaugesCanFill = 0,
            )

        val config =
            createDefaultConfig(
                trainingOptions = listOf(trainingWithBurst, trainingWithFill, trainingWithNoGauges),
                scenario = "Unity Cup",
            )

        val burstScore = scoreUnityCupTraining(config, trainingWithBurst)
        val fillScore = scoreUnityCupTraining(config, trainingWithFill)
        val noGaugeScore = scoreUnityCupTraining(config, trainingWithNoGauges)

        assertTrue(burstScore > fillScore, "Training with gauges ready to burst should score higher than training that can fill gauges")
        assertTrue(fillScore > noGaugeScore, "Training that can fill gauges should score higher than training with no gauges")
    }

    @Test
    @DisplayName("Speed and Wit get facility preference bonuses when spirit gauge bursting")
    fun testFacilityPreferenceBonusesForBursting() {
        // Zero out stat gains to isolate facility bonuses.
        val speedTraining =
            createDefaultTrainingOption(
                name = StatName.SPEED,
                statGains = statGainsToMap(intArrayOf(0, 0, 0, 0, 0)),
                numSpiritGaugesReadyToBurst = 1,
            )
        val witTraining =
            createDefaultTrainingOption(
                name = StatName.WIT,
                statGains = statGainsToMap(intArrayOf(0, 0, 0, 0, 0)),
                numSpiritGaugesReadyToBurst = 1,
            )
        val gutsTraining =
            createDefaultTrainingOption(
                name = StatName.GUTS,
                statGains = statGainsToMap(intArrayOf(0, 0, 0, 0, 0)),
                numSpiritGaugesReadyToBurst = 1,
                numSpiritGaugesCanFill = 0,
            )

        val config =
            createDefaultConfig(
                trainingOptions = listOf(speedTraining, witTraining, gutsTraining),
                scenario = "Unity Cup",
            )

        val speedScore = scoreUnityCupTraining(config, speedTraining)
        val witScore = scoreUnityCupTraining(config, witTraining)
        val gutsScore = scoreUnityCupTraining(config, gutsTraining)

        // Speed and Wit should have same bonuses (both get +500 facility bonus).
        assertEquals(speedScore, witScore, 0.01, "Speed and Wit should have equal facility bonuses")
        // Guts should score lower since it doesn't have the facility bonus.
        assertTrue(speedScore > gutsScore, "Speed should score higher than Guts for facility preference")
    }

    @Test
    @DisplayName("Early game provides spirit gauge filling bonus")
    fun testEarlyGameGaugeFillingBonus() {
        val training =
            createDefaultTrainingOption(
                name = StatName.SPEED,
                numSpiritGaugesCanFill = 2,
            )

        val earlyConfig =
            createDefaultConfig(
                trainingOptions = listOf(training),
                scenario = "Unity Cup",
                currentDate = GameDate(year = DateYear.JUNIOR, month = DateMonth.JANUARY, phase = DatePhase.EARLY),
            )
        val lateConfig =
            createDefaultConfig(
                trainingOptions = listOf(training),
                scenario = "Unity Cup",
                currentDate = GameDate(year = DateYear.CLASSIC, month = DateMonth.JUNE, phase = DatePhase.EARLY),
            )

        val earlyScore = scoreUnityCupTraining(earlyConfig, training)
        val lateScore = scoreUnityCupTraining(lateConfig, training)

        assertTrue(earlyScore > lateScore, "Early game should provide bonus for spirit gauge filling")
    }

    @Test
    @DisplayName("Rainbow training provides bonus when spirit gauge bursting")
    fun testRainbowBonusWhenBursting() {
        val rainbowBurstTraining =
            createDefaultTrainingOption(
                name = StatName.SPEED,
                numSpiritGaugesReadyToBurst = 1,
                numRainbow = 1,
            )
        val normalBurstTraining =
            createDefaultTrainingOption(
                name = StatName.SPEED,
                numSpiritGaugesReadyToBurst = 1,
                numRainbow = 0,
            )

        val config =
            createDefaultConfig(
                trainingOptions = listOf(rainbowBurstTraining, normalBurstTraining),
                scenario = "Unity Cup",
                currentDate = GameDate(year = DateYear.CLASSIC, month = DateMonth.JANUARY, phase = DatePhase.EARLY),
            )

        val rainbowScore = scoreUnityCupTraining(config, rainbowBurstTraining)
        val normalScore = scoreUnityCupTraining(config, normalBurstTraining)

        assertTrue(rainbowScore > normalScore, "Rainbow training should score higher when spirit gauge bursting")
    }

    // ============================================================================
    // Training Example Cases (Parameterized)
    // ============================================================================

    /**
     * Data class representing a training scenario test case.
     */
    data class TrainingTestCase(
        val description: String,
        val currentStats: Map<String, Int>,
        val trainings: List<TrainingDef>,
        val preferredDistance: String,
        val date: GameDate,
        val expectedTraining: StatName,
    ) {
        // Override toString() to only show the description in test names.
        override fun toString(): String = description
    }

    /**
     * Simplified training definition for test cases.
     */
    data class TrainingDef(
        val name: StatName,
        val statGains: IntArray,
        val relationshipBars: List<BarDef> = emptyList(),
        val numSpiritGaugesCanFill: Int = 0,
        val numSpiritGaugesReadyToBurst: Int = 0,
        val numRainbow: Int = 0,
    ) {
        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (javaClass != other?.javaClass) return false

            other as TrainingDef

            if (numSpiritGaugesCanFill != other.numSpiritGaugesCanFill) return false
            if (numSpiritGaugesReadyToBurst != other.numSpiritGaugesReadyToBurst) return false
            if (numRainbow != other.numRainbow) return false
            if (name != other.name) return false
            if (!statGains.contentEquals(other.statGains)) return false
            if (relationshipBars != other.relationshipBars) return false

            return true
        }

        override fun hashCode(): Int {
            var result = numSpiritGaugesCanFill
            result = 31 * result + numSpiritGaugesReadyToBurst
            result = 31 * result + numRainbow
            result = 31 * result + name.hashCode()
            result = 31 * result + statGains.contentHashCode()
            result = 31 * result + relationshipBars.hashCode()
            return result
        }
    }

    /**
     * Simplified bar definition for test cases.
     */
    data class BarDef(
        val fillPercent: Double = 50.0,
        val filledSegments: Int = 2,
        val color: String,
    )

    // Note: Stat prioritization follows the default of [Speed, Stamina, Power, Wit, Guts].
    companion object {
        /**
         * Provides Unity Cup test cases for parameterized testing.
         * Add new test cases here - each one will automatically be tested.
         */
        @JvmStatic
        fun unityCupTestCases(): Stream<TrainingTestCase> =
            Stream.of(
                TrainingTestCase(
                    description = "Junior Year Early Dec - Guts with the only burstable gauge",
                    currentStats = mapOf("Speed" to 358, "Stamina" to 217, "Power" to 258, "Guts" to 168, "Wit" to 168),
                    trainings =
                        listOf(
                            TrainingDef(StatName.SPEED, intArrayOf(15, 0, 6, 0, 0), listOf(BarDef(color = "green")), numSpiritGaugesCanFill = 1),
                            TrainingDef(StatName.STAMINA, intArrayOf(0, 8, 0, 4, 0)),
                            TrainingDef(StatName.POWER, intArrayOf(0, 4, 8, 0, 0)),
                            TrainingDef(
                                StatName.GUTS,
                                intArrayOf(11, 0, 10, 31, 0),
                                listOf(BarDef(color = "green"), BarDef(color = "green"), BarDef(color = "green")),
                                numSpiritGaugesCanFill = 1,
                                numSpiritGaugesReadyToBurst = 1,
                            ),
                            TrainingDef(StatName.WIT, intArrayOf(4, 0, 0, 0, 17), numSpiritGaugesReadyToBurst = 1),
                        ),
                    preferredDistance = "Medium",
                    date = GameDate(year = DateYear.JUNIOR, month = DateMonth.DECEMBER, phase = DatePhase.EARLY),
                    expectedTraining = StatName.GUTS,
                ),
                TrainingTestCase(
                    description = "Classic Year Early Aug - Power with rainbow bonus, fillable gauge and stat gains",
                    currentStats = mapOf("Speed" to 453, "Stamina" to 372, "Power" to 483, "Guts" to 244, "Wit" to 214),
                    trainings =
                        listOf(
                            TrainingDef(StatName.SPEED, intArrayOf(22, 0, 10, 0, 0), listOf(BarDef(color = "green")), numSpiritGaugesCanFill = 1),
                            TrainingDef(StatName.STAMINA, intArrayOf(0, 25, 0, 13, 0), listOf(BarDef(color = "orange"), BarDef(color = "green"), BarDef(color = "green")), numSpiritGaugesCanFill = 1),
                            TrainingDef(StatName.POWER, intArrayOf(0, 15, 23, 0, 0), listOf(BarDef(color = "orange")), numSpiritGaugesCanFill = 1, numRainbow = 1),
                            TrainingDef(StatName.GUTS, intArrayOf(5, 0, 5, 15, 0)),
                            TrainingDef(StatName.WIT, intArrayOf(5, 0, 0, 0, 12)),
                        ),
                    preferredDistance = "Medium",
                    date = GameDate(year = DateYear.CLASSIC, month = DateMonth.AUGUST, phase = DatePhase.EARLY),
                    expectedTraining = StatName.POWER,
                ),
                TrainingTestCase(
                    description = "Senior Year Early Jul - Speed with high main stat gain, rainbow bonus and fillable gauges",
                    currentStats = mapOf("Speed" to 834, "Stamina" to 588, "Power" to 724, "Guts" to 335, "Wit" to 283),
                    trainings =
                        listOf(
                            TrainingDef(StatName.SPEED, intArrayOf(33, 0, 13, 0, 0), listOf(BarDef(color = "orange")), numSpiritGaugesCanFill = 2, numRainbow = 1),
                            TrainingDef(StatName.STAMINA, intArrayOf(0, 47, 0, 22, 0), listOf(BarDef(color = "orange")), numSpiritGaugesReadyToBurst = 1),
                            TrainingDef(StatName.POWER, intArrayOf(0, 8, 14, 0, 0), numSpiritGaugesCanFill = 1),
                            TrainingDef(StatName.GUTS, intArrayOf(12, 0, 9, 35, 0), numSpiritGaugesReadyToBurst = 1),
                            TrainingDef(StatName.WIT, intArrayOf(6, 0, 0, 0, 13)),
                        ),
                    preferredDistance = "Medium",
                    date = GameDate(year = DateYear.SENIOR, month = DateMonth.JULY, phase = DatePhase.EARLY),
                    expectedTraining = StatName.SPEED,
                ),
            )

        /**
         * Provides URA Finale test cases for parameterized testing.
         * Add new test cases here - each one will automatically be tested.
         */
        @JvmStatic
        fun uraFinaleTestCases(): Stream<TrainingTestCase> =
            Stream.of(
                TrainingTestCase(
                    description = "URA Finale Qualifier - Speed with high main stat gain and rainbow bonus",
                    currentStats = mapOf("Speed" to 1042, "Stamina" to 615, "Power" to 841, "Guts" to 362, "Wit" to 315),
                    trainings =
                        listOf(
                            TrainingDef(StatName.SPEED, intArrayOf(31, 0, 15, 0, 0), numRainbow = 1),
                            TrainingDef(StatName.STAMINA, intArrayOf(0, 15, 0, 6, 0)),
                            TrainingDef(StatName.POWER, intArrayOf(0, 7, 15, 0, 0)),
                            TrainingDef(StatName.GUTS, intArrayOf(6, 0, 4, 16, 0)),
                            TrainingDef(StatName.WIT, intArrayOf(5, 0, 0, 0, 15)),
                        ),
                    preferredDistance = "Medium",
                    date = GameDate(day = 73),
                    expectedTraining = StatName.SPEED,
                ),
                TrainingTestCase(
                    description = "Classic Year Early Aug - Speed with high main stat gain and rainbow bonus",
                    currentStats = mapOf("Speed" to 537, "Stamina" to 386, "Power" to 388, "Guts" to 228, "Wit" to 255),
                    trainings =
                        listOf(
                            TrainingDef(StatName.SPEED, intArrayOf(29, 0, 12, 0, 0), listOf(BarDef(color = "orange")), numRainbow = 1),
                            TrainingDef(StatName.STAMINA, intArrayOf(0, 25, 0, 10, 0), listOf(BarDef(color = "orange"))),
                            TrainingDef(StatName.POWER, intArrayOf(0, 8, 12, 0, 0)),
                            TrainingDef(StatName.GUTS, intArrayOf(7, 0, 7, 15, 0), listOf(BarDef(color = "green"))),
                            TrainingDef(StatName.WIT, intArrayOf(6, 0, 0, 0, 14)),
                        ),
                    preferredDistance = "Medium",
                    date = GameDate(year = DateYear.CLASSIC, month = DateMonth.AUGUST, phase = DatePhase.EARLY),
                    expectedTraining = StatName.SPEED,
                ),
                TrainingTestCase(
                    description = "Junior Year Pre-Debut - Power with the most relationship bars",
                    currentStats = mapOf("Speed" to 136, "Stamina" to 189, "Power" to 160, "Guts" to 76, "Wit" to 135),
                    trainings =
                        listOf(
                            TrainingDef(StatName.SPEED, intArrayOf(10, 0, 4, 0, 0), listOf(BarDef(color = "blue"), BarDef(color = "blue"))),
                            TrainingDef(StatName.STAMINA, intArrayOf(0, 8, 0, 3, 0)),
                            TrainingDef(StatName.POWER, intArrayOf(0, 8, 12, 0, 0), listOf(BarDef(color = "blue"), BarDef(color = "blue"), BarDef(color = "blue"))),
                            TrainingDef(StatName.GUTS, intArrayOf(3, 0, 3, 6, 0)),
                            TrainingDef(StatName.WIT, intArrayOf(3, 0, 0, 0, 9)),
                        ),
                    preferredDistance = "Medium",
                    date = GameDate(day = 2),
                    expectedTraining = StatName.POWER,
                ),
            )
    }

    @ParameterizedTest(name = "{index}: {0}")
    @MethodSource("unityCupTestCases")
    @DisplayName("Unity Cup Training Selection")
    fun testUnityCupTrainingSelection(testCase: TrainingTestCase) {
        // Convert TrainingDef to TrainingOption.
        val trainingOptions =
            testCase.trainings.map { def ->
                createDefaultTrainingOption(
                    name = def.name,
                    statGains = statGainsToMap(def.statGains),
                    relationshipBars =
                        ArrayList(
                            def.relationshipBars.map { bar ->
                                BarFillResult(statName = StatName.SPEED, bar.fillPercent, bar.filledSegments, bar.color)
                            },
                        ),
                    numSpiritGaugesCanFill = def.numSpiritGaugesCanFill,
                    numSpiritGaugesReadyToBurst = def.numSpiritGaugesReadyToBurst,
                    numRainbow = def.numRainbow,
                )
            }

        val config =
            createDefaultConfig(
                trainingOptions = trainingOptions,
                currentStats = statsToMap(testCase.currentStats),
                preferredDistance = testCase.preferredDistance,
                currentDate = testCase.date,
                scenario = "Unity Cup",
            )

        // Score all trainings using Unity Cup scoring.
        val scores =
            if (testCase.date.year < DateYear.SENIOR) {
                trainingOptions.associateWith { scoreUnityCupTraining(config, it) }
            } else {
                trainingOptions.associateWith { calculateRawTrainingScore(config, it) }
            }
        val bestTraining = scores.maxByOrNull { it.value }?.key

        assertEquals(testCase.expectedTraining, bestTraining?.name, testCase.description)
    }

    @ParameterizedTest(name = "{index}: {0}")
    @MethodSource("uraFinaleTestCases")
    @DisplayName("URA Finale Training Selection")
    fun testURAFinaleTrainingSelection(testCase: TrainingTestCase) {
        // Convert TrainingDef to TrainingOption.
        val trainingOptions =
            testCase.trainings.map { def ->
                createDefaultTrainingOption(
                    name = def.name,
                    statGains = statGainsToMap(def.statGains),
                    relationshipBars =
                        ArrayList(
                            def.relationshipBars.map { bar ->
                                BarFillResult(statName = StatName.SPEED, bar.fillPercent, bar.filledSegments, bar.color)
                            },
                        ),
                    numRainbow = def.numRainbow,
                )
            }

        val config =
            createDefaultConfig(
                trainingOptions = trainingOptions,
                currentStats = statsToMap(testCase.currentStats),
                preferredDistance = testCase.preferredDistance,
                currentDate = testCase.date,
                scenario = "URA Finale",
            )

        // Use friendship training scoring for Junior Year, otherwise use standard scoring.
        val scores =
            if (testCase.date.year == DateYear.JUNIOR) {
                trainingOptions.associateWith { scoreFriendshipTraining(it) }
            } else {
                trainingOptions.associateWith { calculateRawTrainingScore(config, it) }
            }
        val bestTraining = scores.maxByOrNull { it.value }?.key

        assertEquals(testCase.expectedTraining, bestTraining?.name, testCase.description)
    }

    // ///////////////////////////////////////////////////////////////////////////////////////////
    // Finale Race Stat Bonus Tests
    // ///////////////////////////////////////////////////////////////////////////////////////////

    @Test
    @DisplayName("getRemainingFinaleRaces returns correct values for boundary turns")
    fun testGetRemainingFinaleRaces() {
        assertEquals(3, getRemainingFinaleRaces(1), "Turn 1: all 3 finale races remaining")
        assertEquals(3, getRemainingFinaleRaces(60), "Turn 60: all 3 finale races remaining")
        assertEquals(3, getRemainingFinaleRaces(72), "Turn 72: all 3 finale races remaining")
        assertEquals(2, getRemainingFinaleRaces(73), "Turn 73: 2 finale races remaining")
        assertEquals(1, getRemainingFinaleRaces(74), "Turn 74: 1 finale race remaining")
        assertEquals(0, getRemainingFinaleRaces(75), "Turn 75: no finale races remaining")
    }

    @Test
    @DisplayName("getFinaleStatBonus returns correct bonus values")
    fun testGetFinaleStatBonus() {
        assertEquals(45, getFinaleStatBonus(60), "Turn 60: 3 races * 15 = 45")
        assertEquals(30, getFinaleStatBonus(73), "Turn 73: 2 races * 15 = 30")
        assertEquals(15, getFinaleStatBonus(74), "Turn 74: 1 race * 15 = 15")
        assertEquals(0, getFinaleStatBonus(75), "Turn 75: 0 races * 15 = 0")
    }

    @Test
    @DisplayName("Stat near cap blocked by finale bonus adjustment (turn 60, 3 races remaining)")
    fun testFinaleAdjustmentBlocksTrainingNearCap() {
        // With 3 finale races remaining, effective cap = 1200 - 100 - 45 = 1055.
        // A stat at 1060 should be blocked.
        val currentStats =
            mapOf(
                StatName.SPEED to 1060,
                StatName.STAMINA to 400,
                StatName.POWER to 400,
                StatName.GUTS to 400,
                StatName.WIT to 400,
            )

        val training =
            createDefaultTrainingOption(
                name = StatName.SPEED,
                statGains = statGainsToMap(intArrayOf(60, 0, 30, 0, 0)),
            )

        val config =
            createDefaultConfig(
                trainingOptions = listOf(training),
                currentStats = currentStats,
                disableTrainingOnMaxedStat = true,
                currentDate = GameDate(day = 60),
                // Pinned to the flat-1200 fallback scenario so these tests isolate the finale
                // adjustment math from the per-scenario cap table (URA is 1400 now).
                scenario = "Unknown",
            )

        val score = calculateRawTrainingScore(config, training)

        assertEquals(0.0, score, "Stat at 1060 should be blocked when effective cap is 1055 (turn 60, 3 finale races)")
    }

    @Test
    @DisplayName("Same stat allowed when fewer finale races remain (turn 74, 1 race remaining)")
    fun testFinaleAdjustmentAllowsTrainingWithFewerRaces() {
        // With 1 finale race remaining, effective cap = 1200 - 100 - 15 = 1085.
        // A stat at 1060 should NOT be blocked.
        val currentStats =
            mapOf(
                StatName.SPEED to 1060,
                StatName.STAMINA to 400,
                StatName.POWER to 400,
                StatName.GUTS to 400,
                StatName.WIT to 400,
            )

        val training =
            createDefaultTrainingOption(
                name = StatName.SPEED,
                statGains = statGainsToMap(intArrayOf(20, 0, 10, 0, 0)),
            )

        val config =
            createDefaultConfig(
                trainingOptions = listOf(training),
                currentStats = currentStats,
                disableTrainingOnMaxedStat = true,
                currentDate = GameDate(day = 74),
                scenario = "Unknown",
            )

        val score = calculateRawTrainingScore(config, training)

        assertTrue(score > 0.0, "Stat at 1060 should be allowed when effective cap is 1085 (turn 74, 1 finale race)")
    }

    @Test
    @DisplayName("No finale adjustment on turn 75 (all races done)")
    fun testNoFinaleAdjustmentOnFinalTurn() {
        // With 0 finale races remaining, effective cap = 1200 - 100 = 1100 (unchanged).
        // A stat at 1060 with potential 1080 should NOT be blocked.
        val currentStats =
            mapOf(
                StatName.SPEED to 1060,
                StatName.STAMINA to 400,
                StatName.POWER to 400,
                StatName.GUTS to 400,
                StatName.WIT to 400,
            )

        val training =
            createDefaultTrainingOption(
                name = StatName.SPEED,
                statGains = statGainsToMap(intArrayOf(20, 0, 10, 0, 0)),
            )

        val config =
            createDefaultConfig(
                trainingOptions = listOf(training),
                currentStats = currentStats,
                disableTrainingOnMaxedStat = true,
                currentDate = GameDate(day = 75),
                scenario = "Unknown",
            )

        val score = calculateRawTrainingScore(config, training)

        assertTrue(score > 0.0, "Stat at 1060 should be allowed on turn 75 with no finale adjustment (effective cap = 1100)")
    }

    @Test
    @DisplayName("Per-scenario stat cap table matches the July 2026 rebalance values")
    fun testScenarioStatCapTable() {
        // URA Finale: 1400 across the board.
        for (stat in StatName.entries) {
            assertEquals(1400, getScenarioStatCap("URA Finale", stat), "URA cap for $stat")
        }
        // Unity Cup: 1300 with Wit 1800.
        assertEquals(1800, getScenarioStatCap("Unity Cup", StatName.WIT), "Unity Cup Wit cap")
        assertEquals(1300, getScenarioStatCap("Unity Cup", StatName.SPEED), "Unity Cup Speed cap")
        assertEquals(1300, getScenarioStatCap("Unity Cup", StatName.GUTS), "Unity Cup Guts cap")
        // Trackblazer: 1200 except Stamina 1900 and Wit 1500.
        assertEquals(1900, getScenarioStatCap("Trackblazer", StatName.STAMINA), "Trackblazer Stamina cap")
        assertEquals(1500, getScenarioStatCap("Trackblazer", StatName.WIT), "Trackblazer Wit cap")
        assertEquals(1200, getScenarioStatCap("Trackblazer", StatName.SPEED), "Trackblazer Speed cap")
        // Grandmasters: Speed 1500, Stamina 1400, Power 1500, Guts 1300, Wit 1300 (under canonical key and aliases).
        for (alias in listOf("Grandmasters", "Grand Masters", "Grandmasters: Legacies Immortal")) {
            assertEquals(1500, getScenarioStatCap(alias, StatName.SPEED), "$alias Speed cap")
            assertEquals(1400, getScenarioStatCap(alias, StatName.STAMINA), "$alias Stamina cap")
            assertEquals(1500, getScenarioStatCap(alias, StatName.POWER), "$alias Power cap")
            assertEquals(1300, getScenarioStatCap(alias, StatName.GUTS), "$alias Guts cap")
            assertEquals(1300, getScenarioStatCap(alias, StatName.WIT), "$alias Wit cap")
        }
        // Inherited blue-spark headroom stays above the base cap (e.g. 1509 Speed, 1418 Stamina, 1524 Power observed).
        assertTrue(getScenarioStatCap("Grandmasters", StatName.SPEED) + Training.SPARK_CAP_HEADROOM >= 1596)
        assertTrue(getScenarioStatCap("Grandmasters", StatName.STAMINA) + Training.SPARK_CAP_HEADROOM >= 1496)
        assertTrue(getScenarioStatCap("Grandmasters", StatName.POWER) + Training.SPARK_CAP_HEADROOM >= 1596)
        // Unknown scenarios keep the conservative flat 1200.
        for (stat in StatName.entries) {
            assertEquals(1200, getScenarioStatCap("Unknown", stat), "Fallback cap for $stat")
        }
    }

    // ---- Grand Concert point-income multiplier ----

    private fun gcContext(
        balances: Map<PerformancePointType, Int?> = PerformancePointType.entries.associateWith { 40 },
        caps: Map<PerformancePointType, Int> = PerformancePointType.entries.associateWith { 300 },
        deficit: Map<PerformancePointType, Int> = mapOf(PerformancePointType.VOCAL to 30),
        songsBoughtThisCycle: Int = 1,
        purchasedFloor: Int = 3,
        turnsUntilConcert: Int? = 7,
        songsBoughtThisCareer: Int = 0,
        expectedSongsByNow: Int = 0,
    ) = GrandConcertPointContext(
        balances,
        caps,
        deficit,
        songsBoughtThisCycle,
        purchasedFloor,
        turnsUntilConcert,
        songsBoughtThisCareer = songsBoughtThisCareer,
        expectedSongsByNow = expectedSongsByNow,
    )

    private fun gcTraining(gains: Map<PerformancePointType, Int?>) = createDefaultTrainingOption().copy(performanceGains = gains)

    @Test
    @DisplayName("GC point multiplier is 1.0 without a context, at the song floor, and for a no-gain option")
    fun testGrandConcertPointMultiplierDisarmed() {
        val training = gcTraining(mapOf(PerformancePointType.VOCAL to 20))
        // No context at all (every non-GC scenario).
        assertEquals(1.0, Training.calculateGrandConcertPointMultiplier(createDefaultConfig(), training))
        // Cycle already at its floor: nothing to chase.
        val atFloor = createDefaultConfig().copy(grandConcertPoints = gcContext(songsBoughtThisCycle = 3))
        assertEquals(1.0, Training.calculateGrandConcertPointMultiplier(atFloor, training))
        // No concert left (career tail): the deficit is moot.
        val noConcert = createDefaultConfig().copy(grandConcertPoints = gcContext(turnsUntilConcert = null))
        assertEquals(1.0, Training.calculateGrandConcertPointMultiplier(noConcert, training))
        // Armed context but a facility with no read gains.
        val armed = createDefaultConfig().copy(grandConcertPoints = gcContext())
        assertEquals(1.0, Training.calculateGrandConcertPointMultiplier(armed, gcTraining(emptyMap())))
    }

    @Test
    @DisplayName("GC point multiplier scales with the effective points fed into the deficit")
    fun testGrandConcertPointMultiplierScaling() {
        val config = createDefaultConfig().copy(grandConcertPoints = gcContext())
        // 10 points into a 30-point Vocal deficit: 1.0 + 0.04 x 10 = 1.4.
        assertEquals(1.4, Training.calculateGrandConcertPointMultiplier(config, gcTraining(mapOf(PerformancePointType.VOCAL to 10))), 1e-9)
        // A type the deficit does not mention contributes nothing (unknown need never biases).
        assertEquals(1.0, Training.calculateGrandConcertPointMultiplier(config, gcTraining(mapOf(PerformancePointType.DANCE to 25))))
        // An unreadable amount falls back to the conservative assumed gain (12): 1.0 + 0.48.
        assertEquals(1.48, Training.calculateGrandConcertPointMultiplier(config, gcTraining(mapOf(PerformancePointType.VOCAL to null))), 1e-9)
    }

    @Test
    @DisplayName("GC point multiplier clamps to the deficit, the cap headroom, and the global ceiling")
    fun testGrandConcertPointMultiplierClamps() {
        // Deficit clamp: 20 previewed but only 5 still needed -> 1.2.
        val smallNeed = createDefaultConfig().copy(grandConcertPoints = gcContext(deficit = mapOf(PerformancePointType.VOCAL to 5)))
        assertEquals(1.2, Training.calculateGrandConcertPointMultiplier(smallNeed, gcTraining(mapOf(PerformancePointType.VOCAL to 20))), 1e-9)
        // Headroom clamp: balance 295 of cap 300 means a +20 preview is worth 5 (overflow is lost).
        val nearCap =
            createDefaultConfig().copy(
                grandConcertPoints =
                    gcContext(
                        balances = PerformancePointType.entries.associateWith { if (it == PerformancePointType.VOCAL) 295 else 40 },
                    ),
            )
        assertEquals(1.2, Training.calculateGrandConcertPointMultiplier(nearCap, gcTraining(mapOf(PerformancePointType.VOCAL to 20))), 1e-9)
        // Ceiling: a rainbow feeding two large deficits caps at 1.0 + 0.6.
        val twoDeficits =
            createDefaultConfig().copy(
                grandConcertPoints = gcContext(deficit = mapOf(PerformancePointType.VOCAL to 40, PerformancePointType.DANCE to 40)),
            )
        val rainbowGains = gcTraining(mapOf(PerformancePointType.VOCAL to 20, PerformancePointType.DANCE to 20))
        assertEquals(1.6, Training.calculateGrandConcertPointMultiplier(twoDeficits, rainbowGains), 1e-9)
    }

    @Test
    @DisplayName("GC point multiplier composes into the raw training score")
    fun testGrandConcertPointMultiplierComposes() {
        val training = gcTraining(mapOf(PerformancePointType.VOCAL to 10))
        val without = calculateRawTrainingScore(createDefaultConfig(), training)
        val with = calculateRawTrainingScore(createDefaultConfig().copy(grandConcertPoints = gcContext()), training)
        assertTrue(without > 0.0)
        assertEquals(without * 1.4, with, 1e-6)
    }

    @Test
    @DisplayName("GC bias stays armed on the career total after the cycle floor is met, at the same 0.6 ceiling")
    fun testGrandConcertPointMultiplierTotalTargetArm() {
        val training = gcTraining(mapOf(PerformancePointType.VOCAL to 10))
        // Cycle floor met (3/3, so not behindPace) but the career total trails the cadence (5 of 8):
        // the total arm keeps the bias alive where the old floor-only bias disarmed to 1.0.
        val behindTotal =
            createDefaultConfig().copy(
                grandConcertPoints = gcContext(songsBoughtThisCycle = 3, songsBoughtThisCareer = 5, expectedSongsByNow = 8),
            )
        // 10 points -> 0.04 x 10 = 0.4 boost, under the 0.6 ceiling the total arm now shares with a
        // behind-floor cycle (previously capped weaker at 0.35 -> 1.35) -> 1.4.
        assertEquals(1.4, Training.calculateGrandConcertPointMultiplier(behindTotal, training), 1e-9)
        // A larger boost in the total arm clamps at the shared 0.6 ceiling, not the old 0.35: 40
        // effective points -> 1.6 raw boost -> clamped to 0.6 -> 1.6 (was 1.35 under the old cap).
        val behindTotalBig =
            createDefaultConfig().copy(
                grandConcertPoints =
                    gcContext(
                        songsBoughtThisCycle = 3,
                        songsBoughtThisCareer = 5,
                        expectedSongsByNow = 8,
                        deficit = mapOf(PerformancePointType.VOCAL to 40, PerformancePointType.DANCE to 40),
                    ),
            )
        val big = gcTraining(mapOf(PerformancePointType.VOCAL to 20, PerformancePointType.DANCE to 20))
        assertEquals(1.6, Training.calculateGrandConcertPointMultiplier(behindTotalBig, big), 1e-9)
        assertTrue(Training.calculateGrandConcertPointMultiplier(behindTotalBig, big) < 2.0, "the total arm stays strictly below a rainbow")
        // Caught up on the total (8 of 8) and at the cycle floor: nothing to chase, back to 1.0.
        val caughtUp =
            createDefaultConfig().copy(
                grandConcertPoints = gcContext(songsBoughtThisCycle = 3, songsBoughtThisCareer = 8, expectedSongsByNow = 8),
            )
        assertEquals(1.0, Training.calculateGrandConcertPointMultiplier(caughtUp, training))
    }

    @Test
    @DisplayName("GC bias amplifies as the concert nears and stays strictly below a rainbow")
    fun testGrandConcertPointMultiplierProximity() {
        val training = gcTraining(mapOf(PerformancePointType.VOCAL to 10))

        fun mult(turns: Int?) =
            Training.calculateGrandConcertPointMultiplier(
                createDefaultConfig().copy(grandConcertPoints = gcContext(turnsUntilConcert = turns)),
                training,
            )
        // Calm window (7 turns) is unchanged at 1.4; the near window (<=4) amplifies x1.25 -> 1.5;
        // the urgent window (<=2) amplifies x1.5 -> 1.6. Value rises monotonically as the deadline nears.
        assertEquals(1.4, mult(7), 1e-9)
        assertEquals(1.5, mult(3), 1e-9)
        assertEquals(1.6, mult(1), 1e-9)
        assertTrue(mult(7) < mult(3) && mult(3) < mult(1), "boost rises as the concert approaches")

        // A rainbow feeding two large deficits in the urgent window hits the raised ceiling 0.8
        // (1.8x) - still strictly below a real rainbow's 2.0x, so the bias never outranks a rainbow.
        val urgentBig =
            createDefaultConfig().copy(
                grandConcertPoints =
                    gcContext(
                        turnsUntilConcert = 1,
                        deficit = mapOf(PerformancePointType.VOCAL to 40, PerformancePointType.DANCE to 40),
                    ),
            )
        val big = Training.calculateGrandConcertPointMultiplier(urgentBig, gcTraining(mapOf(PerformancePointType.VOCAL to 20, PerformancePointType.DANCE to 20)))
        assertEquals(1.8, big, 1e-9)
        assertTrue(big < 2.0, "the point bias must stay strictly below a rainbow multiplier")
    }

    @Test
    @DisplayName("GC bias is deterministic for identical inputs")
    fun testGrandConcertPointMultiplierDeterministic() {
        val config = createDefaultConfig().copy(grandConcertPoints = gcContext(turnsUntilConcert = 2))
        val training = gcTraining(mapOf(PerformancePointType.VOCAL to 15))
        val first = Training.calculateGrandConcertPointMultiplier(config, training)
        val second = Training.calculateGrandConcertPointMultiplier(config, training)
        assertEquals(first, second, 0.0)
    }

    @Test
    @DisplayName("the GC point bias does not overturn a survival/stat-floor Stamina winner")
    fun testGrandConcertPointBiasDoesNotOverturnStaminaFloor() {
        // A Stamina far below its Long-distance target versus a Wit already well above target. The Wit
        // training feeds the GC point deficit (Composure) while the career trails the cadence, so it
        // takes the full GC multiplier; the Stamina training takes none. The bounded mission bias must
        // not overturn the survival/stat-floor winner - the precedence the completed career relied on.
        val stamina = createDefaultTrainingOption(name = StatName.STAMINA, statGains = mapOf(StatName.STAMINA to 30))
        val wit =
            createDefaultTrainingOption(name = StatName.WIT, statGains = mapOf(StatName.WIT to 15))
                .copy(performanceGains = mapOf(PerformancePointType.COMPOSURE to 20))
        val config =
            createDefaultConfig(
                currentStats =
                    mapOf(
                        StatName.SPEED to 9999,
                        StatName.STAMINA to 100,
                        StatName.POWER to 9999,
                        StatName.GUTS to 9999,
                        StatName.WIT to 9999,
                    ),
                preferredDistance = "Long",
                scenario = "Grand Concert",
            ).copy(
                grandConcertPoints =
                    gcContext(
                        deficit = mapOf(PerformancePointType.COMPOSURE to 40),
                        songsBoughtThisCycle = 3,
                        songsBoughtThisCareer = 5,
                        expectedSongsByNow = 8,
                    ),
            )
        // The GC bias really is boosting the Wit option (precedence, not a no-op).
        assertTrue(Training.calculateGrandConcertPointMultiplier(config, wit) > 1.0, "the GC bias must actually boost the Wit option")
        // ...yet the below-floor Stamina training still outranks it.
        val staminaScore = calculateRawTrainingScore(config, stamina)
        val witScore = calculateRawTrainingScore(config, wit)
        assertTrue(staminaScore > witScore, "survival/stat-floor Stamina ($staminaScore) must outrank the GC-biased Wit ($witScore)")
    }

    @Test
    @DisplayName("Grandmasters final training turn is 77, not 75")
    fun testGrandmastersFinalTrainingTurn() {
        assertEquals(77, Training.finalTrainingTurnForScenario(GrandmastersScenario.KEY))
        assertEquals(75, Training.finalTrainingTurnForScenario("URA Finale"))
        assertEquals(75, Training.finalTrainingTurnForScenario("Trackblazer"))
        assertEquals(75, Training.finalTrainingTurnForScenario("Grand Concert"))

        assertFalse(Training.shouldForceFinaleWitTraining(GrandmastersScenario.KEY, day = 75, trainWitDuringFinale = false))
        assertFalse(Training.shouldForceFinaleWitTraining(GrandmastersScenario.KEY, day = 76, trainWitDuringFinale = false))
        assertTrue(Training.shouldForceFinaleWitTraining(GrandmastersScenario.KEY, day = 77, trainWitDuringFinale = false))
        assertTrue(Training.shouldForceFinaleWitTraining(GrandmastersScenario.KEY, day = 75, trainWitDuringFinale = true))
        assertTrue(Training.shouldForceFinaleWitTraining("URA Finale", day = 75, trainWitDuringFinale = false))

        var dir: java.io.File? = java.io.File(System.getProperty("user.dir") ?: ".").absoluteFile
        var trainingFile: java.io.File? = null
        repeat(8) {
            val c = java.io.File(dir, "android/app/src/main/java/com/steve1316/uma_android_automation/bot/Training.kt")
            if (c.isFile && trainingFile == null) trainingFile = c
            dir = dir?.parentFile
        }
        val body = requireNotNull(trainingFile).readText().substringAfter("if (trainingMap.isEmpty() || goalFloorRestThisTurn)").substringBefore("ButtonTrainingWit.click")
        assertTrue(body.contains("shouldForceFinaleWitTraining(game.scenario, campaign.date.day, trainWitDuringFinale)"))
        assertFalse(body.contains("campaign.date.day == 75"), "handleTraining must not hardcode turn 75 as the final turn")
    }

    @Test
    @DisplayName("finale stat-cap buffer is scenario-aware for Grandmasters single turn-78 finale")
    fun testGrandmastersScenarioAwareFinaleStatBuffer() {
        // Non-GM scenarios retain the 3-race (turns 73, 74, 75) x 15 buffer.
        assertEquals(3, getRemainingFinaleRaces(72, "URA Finale"))
        assertEquals(2, getRemainingFinaleRaces(73, "URA Finale"))
        assertEquals(1, getRemainingFinaleRaces(74, "URA Finale"))
        assertEquals(0, getRemainingFinaleRaces(75, "URA Finale"))
        assertEquals(45, getFinaleStatBonus(72, "URA Finale"))
        assertEquals(0, getFinaleStatBonus(75, "URA Finale"))

        // Grandmasters has 1 finale race on turn 78 (+45 buffer for finale + scenario wrap-up): stays active through turn 77.
        for (day in listOf(1, 70, 72, 73, 75, 76, 77)) {
            assertEquals(1, getRemainingFinaleRaces(day, GrandmastersScenario.KEY), "GM day $day has 1 finale race left")
            assertEquals(45, getFinaleStatBonus(day, GrandmastersScenario.KEY), "GM day $day reserves +45 for the finale")
        }
        assertEquals(0, getRemainingFinaleRaces(78, GrandmastersScenario.KEY))
        assertEquals(0, getFinaleStatBonus(78, GrandmastersScenario.KEY))

        // effectiveStatCapFor: GM omits the legacy 100-point buffer and reserves only finaleBonus.
        val gmT77Bonus = getFinaleStatBonus(77, GrandmastersScenario.KEY)
        assertEquals(1455, Training.effectiveStatCapFor(getScenarioStatCap(GrandmastersScenario.KEY, StatName.SPEED), gmT77Bonus, GrandmastersScenario.KEY))
        assertEquals(1355, Training.effectiveStatCapFor(getScenarioStatCap(GrandmastersScenario.KEY, StatName.STAMINA), gmT77Bonus, GrandmastersScenario.KEY))
        assertEquals(1455, Training.effectiveStatCapFor(getScenarioStatCap(GrandmastersScenario.KEY, StatName.POWER), gmT77Bonus, GrandmastersScenario.KEY))
        assertEquals(1255, Training.effectiveStatCapFor(getScenarioStatCap(GrandmastersScenario.KEY, StatName.GUTS), gmT77Bonus, GrandmastersScenario.KEY))
        assertEquals(1255, Training.effectiveStatCapFor(getScenarioStatCap(GrandmastersScenario.KEY, StatName.WIT), gmT77Bonus, GrandmastersScenario.KEY))

        // On GM turn 78 (finaleBonus == 0), every stat gets its full base cap.
        val gmT78Bonus = getFinaleStatBonus(78, GrandmastersScenario.KEY)
        for (stat in StatName.entries) {
            val baseCap = getScenarioStatCap(GrandmastersScenario.KEY, stat)
            assertEquals(baseCap, Training.effectiveStatCapFor(baseCap, gmT78Bonus, GrandmastersScenario.KEY), "GM T78 $stat gets full cap")
        }

        // Non-GM scenarios retain statCap - 100 - finaleBonus unchanged.
        assertEquals(1255, Training.effectiveStatCapFor(1400, getFinaleStatBonus(72, "URA Finale"), "URA Finale"))
        assertEquals(1300, Training.effectiveStatCapFor(1400, getFinaleStatBonus(75, "URA Finale"), "URA Finale"))
        assertEquals(1055, Training.effectiveStatCapFor(1200, getFinaleStatBonus(60, "Unknown"), "Unknown"))

        val baseOtherStats = mapOf(StatName.STAMINA to 600, StatName.POWER to 600, StatName.GUTS to 500, StatName.WIT to 500)
        val speedPlus30 =
            TrainingOption(
                name = StatName.SPEED,
                statGains = mapOf(StatName.SPEED to 30),
                failureChance = 0,
                relationshipBars = arrayListOf(),
                numRainbow = 0,
            )
        val speedPlus25 = speedPlus30.copy(statGains = mapOf(StatName.SPEED to 25))
        val speedRainbow = speedPlus25.copy(numRainbow = 1)

        // GM Speed 1375 + 30 (potential 1405 < 1455) scores positive with disableTrainingOnMaxedStat = true.
        val gm1375 =
            createDefaultConfig(
                trainingOptions = listOf(speedPlus30),
                currentStats = baseOtherStats + (StatName.SPEED to 1375),
                currentDate = GameDate(76),
                scenario = GrandmastersScenario.KEY,
                disableTrainingOnMaxedStat = true,
            )
        assertTrue(calculateRawTrainingScore(gm1375, speedPlus30) > 0.0, "GM Speed 1375+30 is below 1455 effective cap and must score positive")

        // GM Speed 1460 (>= 1455) with disableTrainingOnMaxedStat = true is disabled unless using an unused rainbow allowance.
        val gm1460ToggleTrue =
            createDefaultConfig(
                trainingOptions = listOf(speedPlus25),
                currentStats = baseOtherStats + (StatName.SPEED to 1460),
                currentDate = GameDate(76),
                scenario = GrandmastersScenario.KEY,
                disableTrainingOnMaxedStat = true,
            )
        assertEquals(0.0, calculateRawTrainingScore(gm1460ToggleTrue, speedPlus25), "GM Speed 1460 non-rainbow is disabled with toggle true")
        assertTrue(
            calculateRawTrainingScore(gm1460ToggleTrue.copy(trainingOptions = listOf(speedRainbow)), speedRainbow) > 0.0,
            "GM Speed 1460 unused rainbow is allowed with toggle true",
        )
        assertEquals(
            0.0,
            calculateRawTrainingScore(
                gm1460ToggleTrue.copy(trainingOptions = listOf(speedRainbow), statsTrainedOverBuffer = setOf(StatName.SPEED)),
                speedRainbow,
            ),
            "GM Speed 1460 rainbow is disabled once allowance is used",
        )

        // GM with disableTrainingOnMaxedStat = false scores positive both crossing and above the 1455 threshold.
        val gmCrossingToggleFalse =
            createDefaultConfig(
                trainingOptions = listOf(speedPlus30),
                currentStats = baseOtherStats + (StatName.SPEED to 1440),
                currentDate = GameDate(76),
                scenario = GrandmastersScenario.KEY,
                disableTrainingOnMaxedStat = false,
            )
        assertTrue(
            calculateRawTrainingScore(gmCrossingToggleFalse, speedPlus30) > 0.0,
            "GM Speed 1440+30 crossing 1455 must score positive when disableTrainingOnMaxedStat is false",
        )
        val gmAboveToggleFalse = gmCrossingToggleFalse.copy(currentStats = baseOtherStats + (StatName.SPEED to 1460))
        assertTrue(
            calculateRawTrainingScore(gmAboveToggleFalse, speedPlus30) > 0.0,
            "GM Speed 1460+30 above 1455 must score positive when disableTrainingOnMaxedStat is false",
        )

        // Non-GM keeps potentialStat >= effectiveStatCap gated even when disableTrainingOnMaxedStat = false.
        val uraCrossingToggleFalse =
            createDefaultConfig(
                trainingOptions = listOf(speedPlus30),
                currentStats = baseOtherStats + (StatName.SPEED to 1240),
                currentDate = GameDate(72),
                scenario = "URA Finale",
                disableTrainingOnMaxedStat = false,
            )
        assertEquals(
            0.0,
            calculateRawTrainingScore(uraCrossingToggleFalse, speedPlus30),
            "Non-GM Speed 1240+30 crossing 1255 must remain blocked even when disableTrainingOnMaxedStat is false",
        )
    }

    @Test
    @DisplayName("goalFloor credits excess Guts above 350 (capped at 150) and protects Summer Camp rainbows from far-away goals")
    fun testGoalFloorGutsCreditAndSummerCampFarGoalGuard() {
        // Pure effectiveStaminaForGoalFloor math.
        assertEquals(0, Training.effectiveStaminaForGoalFloor(stamina = 0, guts = 900))
        assertEquals(-1, Training.effectiveStaminaForGoalFloor(stamina = -1, guts = 900))
        assertEquals(250, Training.effectiveStaminaForGoalFloor(stamina = 250, guts = 320))
        assertEquals(250, Training.effectiveStaminaForGoalFloor(stamina = 250, guts = 350))
        assertEquals(300, Training.effectiveStaminaForGoalFloor(stamina = 250, guts = 550))
        assertEquals(350, Training.effectiveStaminaForGoalFloor(stamina = 250, guts = 750))
        assertEquals(400, Training.effectiveStaminaForGoalFloor(stamina = 250, guts = 1200), "credit caps at +150")

        // Excess Guts satisfies Kikuka Sho floor (250 + 50 = 300 >= 300) without overriding Speed rainbow.
        val speed = goalFloorSpeed()
        val stamina = goalFloorStamina()
        val highGutsSatisfied =
            createDefaultConfig(
                trainingOptions = listOf(speed, stamina),
                currentStats = mapOf(StatName.SPEED to 646, StatName.STAMINA to 250, StatName.POWER to 388, StatName.GUTS to 550, StatName.WIT to 340),
                preferredDistance = "Medium",
                currentDate = classicLateJuly,
                scenario = GrandmastersScenario.KEY,
                longGoalStaminaFloor = kikukaFloor,
            )
        assertNull(goalFloorOverride(highGutsSatisfied, scoresOf(highGutsSatisfied), speed))

        // Even with capped +150 Guts credit, critically low Stamina (100 + 150 = 250 < 300) still triggers the floor.
        val highGutsStillShort = highGutsSatisfied.copy(currentStats = highGutsSatisfied.currentStats + (StatName.STAMINA to 100) + (StatName.GUTS to 1200))
        assertSame(stamina, goalFloorOverride(highGutsStillShort, scoresOf(highGutsStillShort), speed))

        // Classic Summer Camp (turn 37) with Tenno Sho Spring 19 turns away (turn 56):
        // empty 0-support Stamina must NOT hijack a rainbow Speed or force a GM Summer Camp Rest.
        val farTennoFloor = LongGoalStaminaFloor("Tenno Sho (Spring)", 3200, 56, 289, 550)
        val classicEarlyJuly = GameDate(year = DateYear.CLASSIC, month = DateMonth.JULY, phase = DatePhase.EARLY)
        val summerFarConfig =
            createDefaultConfig(
                trainingOptions = listOf(speed, stamina),
                currentStats = mapOf(StatName.SPEED to 762, StatName.STAMINA to 240, StatName.POWER to 348, StatName.GUTS to 340, StatName.WIT to 370),
                preferredDistance = "Medium",
                currentDate = classicEarlyJuly,
                scenario = GrandmastersScenario.KEY,
                longGoalStaminaFloor = farTennoFloor,
            )
        assertNull(goalFloorOverride(summerFarConfig, scoresOf(summerFarConfig), speed), "far-away Tenno Sho must not hijack Classic Summer Camp rainbow")
        assertFalse(goalFloorRest(summerFarConfig, restStamina(), restWit(), energy = 29), "far-away Tenno Sho must not force a GM Summer Camp rest")

        // The same Tenno Sho floor DOES still rest in Senior February (5 turns away) when Guts credit is insufficient.
        val nearTennoConfig = summerFarConfig.copy(currentDate = seniorEarlyFebruary, longGoalStaminaFloor = tennoSpringFloor)
        assertTrue(goalFloorRest(nearTennoConfig, restStamina(), restWit(), energy = 29))

        // Non-Grandmasters scenarios stay untouched: Guts credit does NOT waive the floor,
        // and the Summer Camp far-goal guard does NOT fire.
        for (scenario in listOf("URA Finale", "Unity Cup", "Grand Concert")) {
            // Unity Cup uses stat-efficiency scoring only in Senior year (seniorEarlyFebruary with tennoSpringFloor:
            // 320 Sta / 800 Gut -> eff 432 >= 355 would skip under GM, but raw 320 < 355 still triggers here).
            val nonGmDate = if (scenario == "Unity Cup") seniorEarlyFebruary else classicLateJuly
            val nonGmFloor = if (scenario == "Unity Cup") tennoSpringFloor else kikukaFloor
            val nonGmSta = if (scenario == "Unity Cup") 320 else 250
            val nonGmGut = if (scenario == "Unity Cup") 800 else 550
            val nonGmConfig =
                createDefaultConfig(
                    trainingOptions = listOf(speed, stamina),
                    currentStats = mapOf(StatName.SPEED to 646, StatName.STAMINA to nonGmSta, StatName.POWER to 388, StatName.GUTS to nonGmGut, StatName.WIT to 340),
                    preferredDistance = "Medium",
                    currentDate = nonGmDate,
                    scenario = scenario,
                    longGoalStaminaFloor = nonGmFloor,
                )
            assertSame(stamina, goalFloorOverride(nonGmConfig, scoresOf(nonGmConfig), speed), "$scenario must not apply Guts credit to goalFloorOverride")
            assertTrue(goalFloorRest(nonGmConfig, restStamina(), restWit(), energy = 29), "$scenario must not apply Guts credit to goalFloorRest")

            val nonGmSummerDate =
                if (scenario == "Unity Cup") {
                    GameDate(year = DateYear.SENIOR, month = DateMonth.JULY, phase = DatePhase.EARLY)
                } else {
                    classicEarlyJuly
                }
            val nonGmFarFloor =
                if (scenario == "Unity Cup") {
                    LongGoalStaminaFloor("Final Long Goal", 3200, 72, 355, 550)
                } else {
                    farTennoFloor
                }
            val nonGmSummerConfig =
                summerFarConfig.copy(
                    currentDate = nonGmSummerDate,
                    scenario = scenario,
                    longGoalStaminaFloor = nonGmFarFloor,
                )
            assertSame(stamina, goalFloorOverride(nonGmSummerConfig, scoresOf(nonGmSummerConfig), speed), "$scenario must not apply GM Summer Camp far-goal guard to goalFloorOverride")
            assertTrue(goalFloorRest(nonGmSummerConfig, restStamina(), restWit(), energy = 29), "$scenario must not apply GM Summer Camp far-goal guard to goalFloorRest")
        }
    }

    @Test
    @DisplayName("Grandmasters Year 2+ x2 fragment badge acts as a bounded tie-breaker when 2+ tree slots are free")
    fun testGrandmastersDoubleFragmentScoring() {
        val equalStats = StatName.entries.associateWith { 500 }
        val equalTargets = StatName.entries.associateWith { 1000 }
        // Equal-priority Speed and Power Year-2 options, where Power starts ~4.8% below Speed (20 vs 21 gain).
        val speedOpt =
            TrainingOption(
                name = StatName.SPEED,
                statGains = mapOf(StatName.SPEED to 21),
                failureChance = 0,
                relationshipBars = arrayListOf(),
                numRainbow = 0,
            )
        val powerCloseOpt =
            TrainingOption(
                name = StatName.POWER,
                statGains = mapOf(StatName.POWER to 20),
                failureChance = 0,
                relationshipBars = arrayListOf(),
                numRainbow = 0,
            )
        val powerFarBehindOpt =
            TrainingOption(
                name = StatName.POWER,
                statGains = mapOf(StatName.POWER to 16),
                failureChance = 0,
                relationshipBars = arrayListOf(),
                numRainbow = 0,
            )
        val baseConfig =
            createDefaultConfig(
                currentStats = equalStats,
                statPrioritization = emptyList(),
                currentDate = GameDate(30),
                scenario = GrandmastersScenario.KEY,
                trainingOptions = listOf(speedOpt, powerCloseOpt),
            ).copy(statTargets = equalTargets)
        val baseSpeed = calculateRawTrainingScore(baseConfig, speedOpt)
        val basePowerClose = calculateRawTrainingScore(baseConfig, powerCloseOpt)
        val basePowerFar = calculateRawTrainingScore(baseConfig, powerFarBehindOpt)
        assertTrue(baseSpeed > basePowerClose, "precondition: Speed starts ahead of close Power option")
        val gapClose = (baseSpeed - basePowerClose) / baseSpeed
        assertTrue(gapClose in 0.01..0.06, "precondition: close options must be within 5% (got $gapClose)")
        val gapFar = (baseSpeed - basePowerFar) / baseSpeed
        assertTrue(gapFar > 0.15, "precondition: far-behind option must trail by >15% (got $gapFar)")

        val x1Speed = com.steve1316.uma_android_automation.utils.FragmentRead(
            color = com.steve1316.uma_android_automation.utils.GoddessColor.RED,
            stat = com.steve1316.uma_android_automation.utils.FragmentStat.SPEED,
            isDouble = false,
        )
        val x2Power = com.steve1316.uma_android_automation.utils.FragmentRead(
            color = com.steve1316.uma_android_automation.utils.GoddessColor.BLUE,
            stat = com.steve1316.uma_android_automation.utils.FragmentStat.POWER,
            isDouble = true,
        )

        // 1. Two Year-2 GM options within 5%, lower has x2 and 4 free slots -> x2 wins.
        val fourFreeConfig =
            baseConfig.copy(
                grandmastersFragments =
                    GrandmastersFragmentContext(
                        badges = mapOf(StatName.SPEED to x1Speed, StatName.POWER to x2Power),
                        freeSlots = 4,
                    ),
            )
        val fourFreeSpeed = calculateRawTrainingScore(fourFreeConfig, speedOpt)
        val fourFreePower = calculateRawTrainingScore(fourFreeConfig, powerCloseOpt)
        assertEquals(baseSpeed, fourFreeSpeed, 1e-9, "x1 badge must not alter base score")
        assertTrue(fourFreePower > fourFreeSpeed, "lower option within 5% carrying x2 with 4 free slots must win")
        assertEquals(basePowerClose * 1.10, fourFreePower, 1e-6)

        // 2. Same with 7 held (1 free slot) -> extra = min(2, 1) - 1 = 0 -> original pick stays.
        val oneFreeConfig =
            baseConfig.copy(
                grandmastersFragments =
                    GrandmastersFragmentContext(
                        badges = mapOf(StatName.SPEED to x1Speed, StatName.POWER to x2Power),
                        freeSlots = 1,
                    ),
            )
        assertEquals(basePowerClose, calculateRawTrainingScore(oneFreeConfig, powerCloseOpt), 1e-9)
        assertTrue(calculateRawTrainingScore(oneFreeConfig, speedOpt) > calculateRawTrainingScore(oneFreeConfig, powerCloseOpt))

        // 3. x2 option >15% behind -> 1.10x tie-breaker must not override it.
        val farPowerScore = calculateRawTrainingScore(fourFreeConfig, powerFarBehindOpt)
        assertTrue(farPowerScore < fourFreeSpeed, "x2 tie-breaker must not override an option >15% behind")

        // 4. Unread badge (null) -> no change.
        val unreadConfig =
            baseConfig.copy(
                grandmastersFragments =
                    GrandmastersFragmentContext(
                        badges = mapOf(StatName.SPEED to x1Speed, StatName.POWER to null),
                        freeSlots = 4,
                    ),
            )
        assertEquals(basePowerClose, calculateRawTrainingScore(unreadConfig, powerCloseOpt), 1e-9)

        // 5. Null context leaves every score identical; Junior year ignores fragment context.
        assertEquals(basePowerClose, calculateRawTrainingScore(baseConfig.copy(grandmastersFragments = null), powerCloseOpt), 1e-9)
        val juniorConfig = fourFreeConfig.copy(currentDate = GameDate(10))
        assertEquals(
            calculateRawTrainingScore(juniorConfig.copy(grandmastersFragments = null), powerCloseOpt),
            calculateRawTrainingScore(juniorConfig, powerCloseOpt),
            1e-9,
            "Junior year scoring must ignore Grandmasters fragment multiplier",
        )

        // 6. Free-slot helper rejects partial gapped reads and counts contiguous held slots cleanly.
        assertEquals(8, com.steve1316.uma_android_automation.bot.campaigns.freeGrandmastersFragmentSlots(List(8) { null }))
        assertEquals(
            4,
            com.steve1316.uma_android_automation.bot.campaigns.freeGrandmastersFragmentSlots(
                listOf(
                    com.steve1316.uma_android_automation.utils.GoddessColor.RED,
                    com.steve1316.uma_android_automation.utils.GoddessColor.BLUE,
                    com.steve1316.uma_android_automation.utils.GoddessColor.YELLOW,
                    com.steve1316.uma_android_automation.utils.GoddessColor.RED,
                    null,
                    null,
                    null,
                    null,
                ),
            ),
        )
        assertEquals(
            1,
            com.steve1316.uma_android_automation.bot.campaigns.freeGrandmastersFragmentSlots(
                List(7) { com.steve1316.uma_android_automation.utils.GoddessColor.RED } + listOf(null),
            ),
        )
        assertEquals(
            0,
            com.steve1316.uma_android_automation.bot.campaigns.freeGrandmastersFragmentSlots(
                List(8) { com.steve1316.uma_android_automation.utils.GoddessColor.RED },
            ),
        )
        assertEquals(
            null,
            com.steve1316.uma_android_automation.bot.campaigns.freeGrandmastersFragmentSlots(
                listOf(
                    com.steve1316.uma_android_automation.utils.GoddessColor.RED,
                    null,
                    com.steve1316.uma_android_automation.utils.GoddessColor.BLUE,
                    null,
                    null,
                    null,
                    null,
                    null,
                ),
            ),
            "non-contiguous partial sidebar read must fail closed to null",
        )

        // 7. Log line format matches contract.
        assertEquals(
            "[GRANDMASTERS] [FRAGMENTS] SPEED=red/SPD/x1 STAMINA=- POWER=blue/POW/x2 GUTS=- WIT=- freeSlots=4",
            Training.formatGrandmastersFragmentsLog(
                GrandmastersFragmentContext(
                    badges = mapOf(StatName.SPEED to x1Speed, StatName.POWER to x2Power),
                    freeSlots = 4,
                ),
            ),
        )

        // 8. Second-frame backfill restores null raised tile and replaces stat-less raised read with canonical unselected read.
        val raisedPartial = x1Speed.copy(stat = null, isDouble = false)
        val unselectedFull = x1Speed.copy(isDouble = true)
        val mergedFromNull =
            com.steve1316.uma_android_automation.bot.campaigns.mergeGrandmastersTrainingFragments(
                existing = mapOf(StatName.SPEED to null, StatName.POWER to x2Power),
                fresh = mapOf(StatName.SPEED to unselectedFull, StatName.POWER to x1Speed),
            )
        assertEquals(unselectedFull, mergedFromNull[StatName.SPEED])
        assertEquals(x2Power, mergedFromNull[StatName.POWER])
        val mergedFromStatless =
            com.steve1316.uma_android_automation.bot.campaigns.mergeGrandmastersTrainingFragments(
                existing = mapOf(StatName.SPEED to raisedPartial, StatName.POWER to x2Power),
                fresh = mapOf(StatName.SPEED to unselectedFull, StatName.POWER to null),
            )
        assertEquals(unselectedFull, mergedFromStatless[StatName.SPEED])
        assertEquals(x2Power, mergedFromStatless[StatName.POWER])

        // 9. Second-frame backfill preserves a real x2 read from frame 1 even when frame 2 missed the x2 marker.
        val raisedX2 = x1Speed.copy(stat = null, isDouble = true)
        val unselectedMissedX2 = x1Speed.copy(isDouble = false)
        val mergedKeepX2 =
            com.steve1316.uma_android_automation.bot.campaigns.mergeGrandmastersTrainingFragments(
                existing = mapOf(StatName.SPEED to raisedX2, StatName.POWER to x2Power),
                fresh = mapOf(StatName.SPEED to unselectedMissedX2, StatName.POWER to x1Speed),
            )
        assertEquals(x1Speed.copy(isDouble = true), mergedKeepX2[StatName.SPEED], "frame 2 backfill must preserve frame 1 isDouble = true")
    }
}
