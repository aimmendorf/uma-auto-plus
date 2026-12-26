package com.steve1316.uma_android_automation.bot

import com.steve1316.uma_android_automation.types.Mood
import com.steve1316.uma_android_automation.types.StatName
import com.steve1316.uma_android_automation.utils.FragmentRead
import com.steve1316.uma_android_automation.utils.FragmentStat
import com.steve1316.uma_android_automation.utils.GoddessColor
import java.util.Locale
import kotlin.math.ceil

/**
 * Pure, Android-free Layer 2 strategy policy for the Grandmasters scenario
 * ("Grandmasters: Legacies Immortal").
 *
 * Layered strictly on top of Layer 1 ([GrandmastersKnowledgeTree] and [GrandmastersMechanics]):
 * all Knowledge Tree resolution, Slot-1/Slot-5 anchor leverage, exact analytical win probabilities,
 * career-race shard math, and Lv 0..5 passive/energy tables are delegated to Layer 1 without
 * re-approximation.
 *
 * All relative-value and tempo deltas are computed in canonical `gmPoints`, zero-centered around
 * the 1-fragment training baseline so unobserved badges (`gmFragment == null`) stay neutral and
 * score ratios are preserved on neutral turns.
 */

/** Immutable turn-level context consumed by [GrandmastersPolicy]. Unobserved sensors stay null. */
data class GrandmastersPolicyContext(
    /** 1-based career turn (`1..78`), or `<= 0` when date OCR was not observed. */
    val turn: Int,
    /** Raw 8-slot left-sidebar fragment colors; unread slots remain null. */
    val rawSlots: List<GoddessColor?> = List(GrandmastersKnowledgeTree.MAX_SHARD_SLOTS) { null },
    /** True when [rawSlots] comes from an actual sidebar read (false before first read or on mid-event attach). */
    val slotsObserved: Boolean = false,
    /** True when an 8/8 Divine Wisdom is currently ready (unabsorbed) and blocking new fragments. */
    val wisdomReady: Boolean = false,
    /** Currently active Divine Wisdom color for this turn, or null if none is active. */
    val activeWisdomColor: GoddessColor? = null,
    /** Tracked per-goddess Insight Levels (`0..5`; launch-initialized, null on resume). */
    val goddessLevels: Map<GoddessColor, Int>? = null,
    /** Current trainee energy percentage (`0..100+`). */
    val energy: Int = 70,
    /** Trainee max energy (`>= 100`). */
    val maxEnergy: Int = 100,
    /** Current trainee mood. */
    val mood: Mood = Mood.GREAT,
    /** True when a curable negative status (infirmary-eligible) is present. */
    val hasNegativeStatus: Boolean = false,
    /** True when *Progenitors and Guides* dating is unlocked, false when known locked, null if unobserved. */
    val pgDatesUnlocked: Boolean? = null,
    /** Completed P&G dates (`0..pgTotalOutings`), or null on resume prior to partner-dialog OCR sync. */
    val pgDatesCompleted: Int? = null,
    /** Total outings in the P&G date chain (default `5`). */
    val pgTotalOutings: Int = GrandmastersMechanics.PG_DATES.size,
    /** True when Pure Passion is confirmed active, false when known inactive, null when unprobed. */
    val purePassionActive: Boolean? = null,
    /** Whether the user's explicit dating schedule is enabled. */
    val enableDatingSchedule: Boolean = false,
    /** User-configured Pure Passion target turn (`-1` when unset). */
    val purePassionTurn: Int = -1,
    /** Mandatory trainee career race turns (Make Debut T12 is always included automatically by Layer 1). */
    val mandatoryRaceTurns: Set<Int> = emptySet(),
    /** Observed fragment badges on main-screen non-training buttons, or null when unprobed. */
    val nonTrainingFragments: Map<GrandmastersActivityKind, FragmentRead?>? = null,
    /** True only when Godolphin Barb's individual date row is known selectable in the partner picker; null/false falls back to Infirmary. */
    val godolphinDateAvailable: Boolean? = null,
    /** Consecutive turns a ready Divine Wisdom has already been held. */
    val consecutiveWisdomHoldTurns: Int = 0,
    /** Sum of unabsorbed shard/crystal bonus tiers (`1/2/3`) on stats currently `< 100%` of target; `0` when untracked/resumed. */
    val tabletTargetStatBonus: Int = 0,
    /** False when the deck's group/dating chain is confirmed incompatible with P&G (e.g. non-5-outing group card). */
    val pgChaseEnabled: Boolean = true,
) {
    val wisdomBlocking: Boolean get() = wisdomReady || activeWisdomColor != null
}

/** Auditable per-facility Layer 2 score breakdown in canonical `gmPoints` and mapped score units. */
data class GrandmastersOfferBreakdown(
    val stat: StatName,
    val baseTempoDelta: Double,
    val baseGoddessTargetDelta: Double,
    val pgChaseDelta: Double,
    val raceAlignDelta: Double,
    val witSustainDelta: Double,
    val failureRiskDelta: Double,
    val totalGmPoints: Double,
    val scaledScoreDelta: Double,
    val decisionReason: String,
)

/** Live 5-facility board summary built after `Training.analyzeTrainings()` for board-aware Blue/Yellow Wisdom decisions. */
data class GrandmastersBoardSummary(
    /** Number of gate-passing training options (`0` on a rest/all-skipped turn). */
    val eligibleCount: Int,
    /** Winning training facility before any deferred Wisdom absorption, or null when none. */
    val selectedTraining: StatName? = null,
    /** Number of support relationship bars on [selectedTraining]. */
    val selectedSupportCount: Int = 0,
    /** True when `Training.goalFloorOverride` forced Stamina over the top-scored training. */
    val goalFloorOverridden: Boolean = false,
    /** Largest single-stat gain visible across eligible facilities on a needed stat (or any stat if all at target). */
    val bestSingleStatGain: Int = 0,
    /** Highest support-bar count on any eligible facility whose primary stat is below target (or any eligible facility if all at target). */
    val maxSupportCountOnNeededFacility: Int = 0,
    /** True when at least one non-Wit facility passed the failure/energy gate. */
    val bestNonWitEligible: Boolean = true,
)

/** Full input for board-aware Divine Wisdom absorb vs. hold decisions. */
data class GrandmastersWisdomDecisionInput(
    val readyColor: GoddessColor?,
    val slotsFilled: Int,
    val day: Int,
    val energyPercent: Int,
    val maxEnergy: Int = 100,
    val isRaceDayMain: Boolean = false,
    val isRestingOrInfirmaryTurn: Boolean = false,
    val isGmFinaleRaceDay: Boolean = false,
    val goddessLevels: Map<GoddessColor, Int>? = null,
    val pgDatesUnlocked: Boolean = false,
    val turnsUntilMandatoryRace: Int? = null,
    val consecutiveHoldTurns: Int = 0,
    val tabletTargetStatBonus: Int = 0,
    val boardSummary: GrandmastersBoardSummary? = null,
)

/** Result of evaluating *A Change of Pace with the Goddesses* color choices. */
data class GrandmastersEventChoiceResult(
    val chosenColor: GoddessColor,
    /** 0-based event option index matching `supports.json`: `0=RED`, `1=BLUE`, `2=YELLOW`. */
    val optionIndex: Int,
    val usedExactSimulation: Boolean,
    val scoresByColor: Map<GoddessColor, Double>,
    val reason: String,
)

/** Discretionary non-training activities ranked by Hierarchy #5. */
enum class GrandmastersNonTrainingAction {
    PG_DATE,
    REST,
    OPTIONAL_RACE,
    NON_DATE_REC,
    INFIRMARY,
}

/** 5-date deadline pacing state for *Progenitors and Guides*. */
enum class PgDatePacingStatus {
    UNKNOWN,
    COMPLETE,
    HOLD_FOR_PURE_PASSION,
    ON_PACE,
    BEHIND_PACE,
    URGENT_DEADLINE,
}

/** Ranked evaluation for a single discretionary non-training action in canonical `gmPoints`. */
data class GrandmastersNonTrainingEvaluation(
    val action: GrandmastersNonTrainingAction,
    val score: Double,
    val available: Boolean,
    val reason: String,
)

/** Outcome of evaluating a deferred Blue/Yellow Divine Wisdom on the live Training screen. */
enum class DeferredGrandmastersWisdomOutcome {
    /** No deferred Wisdom was pending on this turn (always returned by non-GM scenarios). */
    NOT_APPLICABLE,

    /** Board-aware policy chose HOLD; caller stays on Training screen and executes immediately. */
    HELD_ON_TRAINING,

    /** Policy chose ABSORB, backed out to Main, and confirmed absorption; caller must re-enter and re-analyze Training. */
    ABSORBED_ON_MAIN,

    /** Policy backed out to Main to absorb, but absorption failed; caller must abort this Training pass cleanly. */
    BACKED_OUT_TO_MAIN_FAILED,
}

/** Result of evaluating whether Grandmasters should recover energy instead of taking a sole weak Wit offer. */
data class GrandmastersWeakWitRecoveryDecision(
    val shouldRecover: Boolean,
    val reason: String,
    val highFailurePhysicals: List<StatName> = emptyList(),
    val spdPlusWitGain: Int = 0,
    val supportCount: Int = 0,
    val numRainbow: Int = 0,
)

/** Pure, Android-free Layer 2 scoring, Wisdom absorb, event choice, and non-training policy for Grandmasters. */
object GrandmastersPolicy {
    private val ALL_COLORS: List<GoddessColor> = listOf(GoddessColor.RED, GoddessColor.BLUE, GoddessColor.YELLOW)

    // Calibrated Layer 2 weights.
    const val K_STAT: Double = 2.2
    const val K_JUNIOR: Double = 0.16
    const val W_TARGET: Double = 32.0
    const val PG_EVENT_UTILITY: Double = 5.0
    /** Reduced P&G after-training utility once all 5/5 P&G dates are complete (minor SP/stat/Pure Passion upside only). */
    const val PG_EVENT_UTILITY_POST_DATES: Double = 1.5
    /** Scaling factor on Year 2+ economic P&G chase bonus once all 5/5 P&G dates are complete. */
    const val PG_ECON_POST_DATES_WEIGHT: Double = 0.25
    const val MIN_POSITIVE_STAT_SCORE: Double = 0.01

    /** Red Wisdom hold window before GR (24), WBC (48), SWBC (72), and GM Finale (78). */
    const val RED_RACE_HOLD_WINDOW: Int = 3

    /** Post-Junior Wit sustain energy cutoffs calibrated against top UmaLadder UF3-UF9 GM runs (4.5:1 PHYS vs WIT above 75% energy). */
    const val ECON_WIT_SUSTAIN_ZERO_ENERGY: Int = 75
    const val ECON_WIT_SUSTAIN_FULL_ENERGY: Int = 55

    /** Upper bound on Year 2+ positive Grandmasters adjustment as a share of baseScore so GM policy never swamps normal stat scoring. */
    const val MAX_POSITIVE_YEAR2_BONUS_SHARE: Double = 0.65

    /** Grandmasters low-energy weak-Wit recovery gate thresholds. */
    const val WEAK_WIT_RECOVERY_MAX_DAY: Int = 76
    const val WEAK_WIT_RECOVERY_MAX_ENERGY: Int = 44
    const val WEAK_WIT_RECOVERY_NEXT_TURN_ENERGY_LIMIT: Int = 30
    const val WEAK_WIT_RECOVERY_JUNIOR_MIN_SUPPORTS: Int = 3
    const val WEAK_WIT_RECOVERY_JUNIOR_STRONG_RAINBOW_GAIN: Int = 30
    const val WEAK_WIT_RECOVERY_LATER_STRONG_RAINBOW_GAIN: Int = 38

    /**
     * Conservative expected energy per P&G date step (`[32, 32, 32, 42, 48]`):
     * - Steps 0..2 (unordered individual goddess dates): minimum 3LB/MLB scaled energy across individual dates (`32`),
     * - Steps 3..4 (ordered group dates): conservative 0LB scaled energy from [GrandmastersMechanics.PG_DATES] (`42`, `48`).
     */
    private val PG_EXPECTED_DATE_ENERGY: IntArray =
        run {
            val individualMin =
                GrandmastersMechanics.PG_DATES
                    .filter { !it.requiresAllThreeGoddessesFirst }
                    .minOf { it.scaledEnergy(limitBreak = 3) }
            val groupDates = GrandmastersMechanics.PG_DATES.filter { it.requiresAllThreeGoddessesFirst }
            intArrayOf(
                individualMin,
                individualMin,
                individualMin,
                groupDates[0].scaledEnergy(limitBreak = 0),
                groupDates[1].scaledEnergy(limitBreak = 0),
            )
        }
    // Empirically aligned to UmaLadder UF3-UF9 GM P&G date medians (T19, T28, T41, T55, T67).
    internal val PG_DATE_SOFT_TARGETS: IntArray = intArrayOf(20, 30, 42, 54, 65)
    internal val PG_DATE_HARD_DEADLINES: IntArray = intArrayOf(30, 42, 53, 64, 73)

    /** Maps a [GoddessColor] to its verified 0-based option index on *A Change of Pace with the Goddesses* (`supports.json`). */
    fun ancestorsEventOptionIndex(color: GoddessColor): Int = GrandmastersMechanics.ancestorsEventOptionIndex(color)

    /** Remaining career fraction `rho(turn) in [0.10, 1.00]`, or `0.50` when turn is unobserved. */
    fun remainingCareerFraction(turn: Int): Double =
        if (turn > 0) {
            ((GrandmastersMechanics.TOTAL_TURNS - turn) / 77.0).coerceIn(0.10, 1.00)
        } else {
            0.50
        }

    /** Per-fragment tempo weight `W_tempo(turn) in [11.5, 14.2]` gmPoints/fragment. */
    fun fragmentTempoWeight(turn: Int): Double = 11.2 + 3.0 * remainingCareerFraction(turn)

    /**
     * Phase-invariant Year 2+ score unit derived solely from [currentStats], [statTargets], and
     * [statPrioritization] (zero dependence on other facilities on the board).
     */
    fun computeStatScoreUnit(
        currentStats: Map<StatName, Int>,
        statTargets: Map<StatName, Int>,
        statPrioritization: List<StatName>,
    ): Double {
        val candidates = statPrioritization.ifEmpty { StatName.entries }
        val topValid = candidates.filter { (statTargets[it] ?: 0) > 0 }.take(3)
        if (topValid.isEmpty()) return 1.20
        val meanRatio =
            topValid.map { stat ->
                val cur = currentStats[stat] ?: 0
                val target = statTargets[stat] ?: 1
                val completionPct = (cur.toDouble() / target) * 100.0
                Training.ratioMultiplierForCompletion(completionPct)
            }.average().coerceIn(0.6, 5.0)
        return 0.6 * meanRatio
    }

    /** Overload accepting [Training.TrainingConfig] directly. */
    fun computeStatScoreUnit(config: Training.TrainingConfig): Double =
        computeStatScoreUnit(config.currentStats, config.statTargets, config.statPrioritization)

    /**
     * Computes the per-goddess target value `V(c)` for `{RED, BLUE, YELLOW}` combining diminishing
     * Lv 0..5 passives, Lv-5 soft-cap spread, year-end insight gates, Lv-4 / sum-12 thresholds,
     * early Blue ramp, late-year Red priority, situational Red energy accounting, and active baseline.
     */
    fun computeGoddessValues(
        ctx: GrandmastersPolicyContext,
        projectedAbsorbDayOverride: Int? = null,
    ): Map<GoddessColor, Double> {
        val turn = ctx.turn
        val rho = remainingCareerFraction(turn)
        val turnsToSpec = GrandmastersMechanics.turnsUntilNextSpecialRace(turn)
        val normalizedSlots = GrandmastersKnowledgeTree.normalizeSlots(ctx.rawSlots)
        val slotsValid = ctx.slotsObserved && !GrandmastersKnowledgeTree.hasUnreadableGap(normalizedSlots)
        val resolution = if (slotsValid) GrandmastersKnowledgeTree.resolve(normalizedSlots) else null
        val filledCount = resolution?.filledCount ?: 0
        val remSlots = resolution?.remainingSlots ?: GrandmastersKnowledgeTree.MAX_SHARD_SLOTS

        val inRedWindow =
            turnsToSpec != null &&
                turnsToSpec in 1..GrandmastersMechanics.LATE_DEC_RED_PREP_TURNS &&
                (!slotsValid || remSlots <= 3 * turnsToSpec)
        val lateRedBonus =
            if (inRedWindow) {
                if (turn > 24) {
                    // Classic WBC (T48), Senior SWBC (T72), and Finale (T78) deliver massive +35% race stats/SP.
                    0.85 + 0.06 * (GrandmastersMechanics.LATE_DEC_RED_PREP_TURNS - turnsToSpec)
                } else {
                    0.65 + 0.05 * (GrandmastersMechanics.LATE_DEC_RED_PREP_TURNS - turnsToSpec)
                }
            } else {
                0.0
            }

        val levels = ctx.goddessLevels
        val anyUncapped =
            levels != null && ALL_COLORS.any { (levels[it] ?: 0).coerceIn(0, GrandmastersMechanics.MAX_INSIGHT_LEVEL) < GrandmastersMechanics.MAX_INSIGHT_LEVEL }
        val totalLv =
            levels?.let { map ->
                ALL_COLORS.sumOf { (map[it] ?: 0).coerceIn(0, GrandmastersMechanics.MAX_INSIGHT_LEVEL) }
            }
        val reqLv = GrandmastersMechanics.yearEndRequiredInsightLevel(turn)

        val projectedAbsorbDay =
            projectedAbsorbDayOverride
                ?: when {
                    turn <= 0 -> -1
                    remSlots == 0 -> turn
                    else -> turn + maxOf(1, ceil(remSlots / 2.0).toInt())
                }
        val redEnergyAcct =
            GrandmastersMechanics.evaluateRedWisdomEnergy(
                currentEnergy = ctx.energy,
                maxEnergy = ctx.maxEnergy,
                day = projectedAbsorbDay,
                pgDatesUnlocked = ctx.pgDatesUnlocked == true,
            )
        val energyUtil = redEnergyAcct.netEffectiveGain / GrandmastersMechanics.RED_WISDOM_ENERGY_RESTORE.toDouble()
        val proximity = if (filledCount > 0) (filledCount / 6.0).coerceIn(0.25, 1.0) else 0.35

        return ALL_COLORS.associateWith { color ->
            val lv = levels?.get(color)?.coerceIn(0, GrandmastersMechanics.MAX_INSIGHT_LEVEL)

            // 1. Diminishing marginal passive & Lv 5 soft-cap spread.
            val vPassive =
                if (lv != null) {
                    val marginal = GrandmastersMechanics.marginalTrainingBonusPercent(lv)
                    val spreadPenalty = if (lv >= GrandmastersMechanics.MAX_INSIGHT_LEVEL && anyUncapped) 0.25 else 0.0
                    (marginal / 5.0) * (0.35 + 0.45 * rho) - spreadPenalty
                } else {
                    0.40
                }

            // 2. Year-end Insight Level gate (Lv 1/2/3 at T24/T48/T72).
            val vGate =
                if (lv != null && reqLv != null && turnsToSpec != null && lv < reqLv) {
                    val baseGate =
                        when {
                            turnsToSpec <= 8 -> 0.45
                            turnsToSpec <= 14 -> 0.28
                            else -> 0.15
                        }
                    val multiGapBonus = if (reqLv - lv >= 2 && turnsToSpec <= 14) 0.10 else 0.0
                    baseGate + multiGapBonus
                } else {
                    0.0
                }

            // 3. Lv 4 gold-skill & combined sum-12 gold-hint thresholds.
            val vThreshold =
                if (lv != null && totalLv != null && turn >= 35) {
                    val lv4Bonus =
                        if (lv == 3) {
                            when (color) {
                                GoddessColor.RED -> 0.28
                                GoddessColor.YELLOW -> 0.22
                                GoddessColor.BLUE -> 0.10
                            }
                        } else {
                            0.0
                        }
                    val sum12Bonus =
                        if (totalLv in 9..11 && lv < GrandmastersMechanics.MAX_INSIGHT_LEVEL && turn >= 50) {
                            if (totalLv == 11 && turn >= 62) 0.26 else 0.18
                        } else {
                            0.0
                        }
                    lv4Bonus + sum12Bonus
                } else {
                    0.0
                }

            // 4. Early Blue ramp (Lv 0 -> 1 -> 2).
            val vEarlyBlue =
                if (color == GoddessColor.BLUE && turn > 0) {
                    if (lv != null) {
                        when {
                            turn <= 24 && lv == 0 -> 0.55
                            turn <= 36 && lv == 1 -> 0.35
                            else -> 0.0
                        }
                    } else {
                        when {
                            turn <= 18 -> 0.35
                            turn in 19..30 -> 0.15
                            else -> 0.0
                        }
                    }
                } else {
                    0.0
                }

            // 5. Late-year Red priority (<= 8 turns before special race milestone).
            val vLateRed = if (color == GoddessColor.RED) lateRedBonus else 0.0

            // 6. Situational Red energy accounting.
            val vRedEnergy =
                if (color == GoddessColor.RED) {
                    val lowEnergyBonus = if (ctx.energy <= 65) 0.45 * energyUtil * proximity else 0.0
                    val wastePenalty =
                        if (redEnergyAcct.nextTurnScheduledEnergy > 0 || ctx.energy >= 80) {
                            0.15 * (1.0 - energyUtil)
                        } else {
                            0.0
                        }
                    lowEnergyBonus - wastePenalty
                } else {
                    0.0
                }

            // 7. Active-turn baseline (guarantees exact Red > Yellow = Blue inside inRedWindow when levels match).
            val vActive =
                if (inRedWindow) {
                    when (color) {
                        GoddessColor.RED -> 0.18
                        GoddessColor.BLUE, GoddessColor.YELLOW -> 0.25
                    }
                } else {
                    when (color) {
                        GoddessColor.YELLOW -> if (turn in 1..24) 0.15 else 0.30
                        GoddessColor.BLUE -> if (turn >= 49) 0.22 else 0.25
                        GoddessColor.RED -> 0.18 + if (ctx.mood < Mood.GREAT) 0.10 else 0.0
                    }
                }

            maxOf(0.05, vPassive + vGate + vThreshold + vEarlyBlue + vLateRed + vRedEnergy + vActive)
        }
    }

    /**
     * Scores a single training facility's Grandmasters Layer 2 contribution in canonical `gmPoints`
     * and converts to the active scoring mode's delta.
     */
    fun scoreTrainingOffer(
        ctx: GrandmastersPolicyContext,
        option: Training.TrainingOption,
        isJuniorFriendshipMode: Boolean = false,
        statScoreUnit: Double = 1.20,
    ): GrandmastersOfferBreakdown {
        val turn = ctx.turn
        val wTempo = fragmentTempoWeight(turn)
        val normalizedSlots = GrandmastersKnowledgeTree.normalizeSlots(ctx.rawSlots)
        val slotsValid = ctx.slotsObserved && !GrandmastersKnowledgeTree.hasUnreadableGap(normalizedSlots)
        val blueLv = ctx.goddessLevels?.get(GoddessColor.BLUE)?.coerceIn(0, GrandmastersMechanics.MAX_INSIGHT_LEVEL) ?: 0
        val offer = option.gmFragment
        val effectiveHasPg = option.hasGroupSupport && ctx.pgChaseEnabled

        var baseTempoDelta = 0.0
        var baseGoddessTargetDelta = 0.0
        var pgChaseDelta = 0.0
        var raceAlignDelta = 0.0

        val values = computeGoddessValues(ctx)

        if (!ctx.wisdomBlocking && slotsValid && offer != null) {
            val before = GrandmastersKnowledgeTree.resolve(normalizedSlots)
            val remBefore = before.remainingSlots
            val canStillComplete = (turn <= 72) || (remBefore <= 3 * (GrandmastersMechanics.TOTAL_TURNS - turn))
            val sim =
                GrandmastersKnowledgeTree.simulateOffer(
                    rawSlots = normalizedSlots,
                    offer = offer,
                    wisdomBlocking = false,
                    hasProgenitorsAndGuides = effectiveHasPg,
                    purePassionActive = ctx.purePassionActive == true,
                    blueInsightLevel = blueLv,
                )

            // Hierarchy #2a: Base fragment tempo (zero-centered around 1 fragment).
            baseTempoDelta =
                when {
                    !canStillComplete -> 0.0
                    turn == 77 -> if (sim.baseTransition.completesTree) sim.baseTransition.fragmentsAdded * wTempo else 0.0
                    else -> (sim.baseTransition.fragmentsAdded - 1.0) * wTempo
                }

            // Hierarchy #1: Goddess target value via exact Layer 1 winProbDelta (zero when the tree can no longer complete).
            val dvBase = if (canStillComplete) expectedValueDelta(values, sim.baseTransition.winProbDelta) else 0.0
            baseGoddessTargetDelta = W_TARGET * dvBase

            // Hierarchy #2b: Mandatory career-race alignment (d in 1..2).
            val forecast =
                if (turn > 0) {
                    GrandmastersKnowledgeTree.forecastNextCareerRace(
                        currentTurn = turn,
                        rawSlots = normalizedSlots,
                        mandatoryRaceTurns = ctx.mandatoryRaceTurns,
                        wisdomBlocking = false,
                    )
                } else {
                    null
                }
            val raceDist = forecast?.turnsUntilRace
            val pRedBefore = before.winProbabilities[GoddessColor.RED] ?: 0.0
            val cBase =
                if (raceDist != null && raceDist in 1..2) {
                    careerRaceOverflowCost((remBefore - 1).coerceAtLeast(0), pRedBefore, raceDist, wTempo)
                } else {
                    0.0
                }

            fun raceAlignFor(transition: GrandmastersTreeTransition): Double {
                if (raceDist == null || raceDist !in 1..2) return 0.0
                val r = transition.after.remainingSlots
                val pRed = transition.after.winProbabilities[GoddessColor.RED] ?: 0.0
                return cBase - careerRaceOverflowCost(r, pRed, raceDist, wTempo)
            }

            val raBase = raceAlignFor(sim.baseTransition)

            // Hierarchy #3: P&G presence marginal value (zero double-counting with base tempo/target/raceAlign).
            val pPg = sim.pgTriggerProbability
            val pgDatesComplete = ctx.pgDatesCompleted != null && ctx.pgDatesCompleted >= ctx.pgTotalOutings
            val effectivePgEventUtility =
                when {
                    !canStillComplete -> 0.0
                    pgDatesComplete -> PG_EVENT_UTILITY_POST_DATES
                    else -> PG_EVENT_UTILITY
                }
            if (pPg > 0.0 && sim.afterPgPick.isNotEmpty()) {
                var bestScore = Double.NEGATIVE_INFINITY
                var bestDvPg = dvBase
                var bestRaPg = raBase
                for (pick in ALL_COLORS) {
                    val tPg = sim.afterPgPick[pick] ?: continue
                    val dvPg = if (canStillComplete) expectedValueDelta(values, tPg.winProbDelta) else 0.0
                    val raPg = raceAlignFor(tPg)
                    val combined = W_TARGET * dvPg + raPg
                    if (combined > bestScore) {
                        bestScore = combined
                        bestDvPg = dvPg
                        bestRaPg = raPg
                    }
                }
                raceAlignDelta = (1.0 - pPg) * raBase + pPg * bestRaPg
                val extraFits = if (sim.baseTransition.after.remainingSlots > 0) 1.0 else 0.0
                val extraTempo =
                    when {
                        !canStillComplete -> 0.0
                        turn < 77 -> extraFits * wTempo
                        sim.baseTransition.after.remainingSlots == 1 -> (sim.baseTransition.fragmentsAdded + 1) * wTempo
                        else -> 0.0
                    }
                val targetDiff = if (canStillComplete) W_TARGET * (bestDvPg - dvBase) else 0.0
                pgChaseDelta += pPg * (extraTempo + targetDiff + effectivePgEventUtility)
            } else {
                raceAlignDelta = raBase
            }
        } else if (ctx.wisdomBlocking && effectiveHasPg && ctx.purePassionActive == true) {
            // Pure Passion active during a Wisdom-blocking turn still grants guaranteed event SP/stat/bond.
            pgChaseDelta += 2.0
        } else if (!ctx.wisdomBlocking && effectiveHasPg) {
            // Unread fragment badge or unobserved slots: preserve honest P&G event utility without fabricating shard transitions.
            val pPg = if (ctx.purePassionActive == true) 1.0 else GrandmastersMechanics.pgAfterTrainingChance(blueLv)
            pgChaseDelta += pPg * PG_EVENT_UTILITY
        }

        // Pre-unlock P&G dating chase bonus (unlocks Classic NY +19 EN / +36 SP event).
        if (effectiveHasPg && ctx.pgDatesUnlocked != true && turn > 0) {
            pgChaseDelta +=
                when {
                    turn <= 24 -> 5.5
                    turn in 25..36 -> 3.0
                    else -> 0.0
                }
        }

        // Hierarchy #5b: Wit-as-sustain calibration.
        val witSustainDelta =
            if (
                option.name == StatName.WIT &&
                option.failureChance == 0 &&
                turn > 0 &&
                turn < 77 &&
                turn !in GrandmastersMechanics.SUMMER_CAMP_TURNS &&
                GrandmastersMechanics.nextTurnPredeterminedEnergy(turn, ctx.pgDatesUnlocked == true) < 30 &&
                ctx.activeWisdomColor != GoddessColor.RED
            ) {
                when (ctx.energy) {
                    in 30..45 -> 11.0
                    in 46..58 -> 6.5
                    else -> 0.0
                }
            } else {
                0.0
            }

        // Hierarchy #5c: Failure-risk penalty for non-zero fail chances that passed the failure gate.
        val failureRiskDelta = if (option.failureChance > 0) -0.8 * option.failureChance else 0.0

        val totalGmPoints =
            baseTempoDelta + baseGoddessTargetDelta + pgChaseDelta + raceAlignDelta + witSustainDelta + failureRiskDelta
        val scaledScoreDelta =
            if (isJuniorFriendshipMode) {
                totalGmPoints * K_JUNIOR
            } else {
                totalGmPoints * K_STAT * statScoreUnit
            }

        val reason =
            String.format(
                Locale.US,
                "gm=%.2f(scaled=%+.2f)[tempo=%+.2f,target=%+.2f,pg=%+.2f,race=%+.2f,wit=%+.2f,fail=%+.2f]",
                totalGmPoints,
                scaledScoreDelta,
                baseTempoDelta,
                baseGoddessTargetDelta,
                pgChaseDelta,
                raceAlignDelta,
                witSustainDelta,
                failureRiskDelta,
            )

        return GrandmastersOfferBreakdown(
            stat = option.name,
            baseTempoDelta = baseTempoDelta,
            baseGoddessTargetDelta = baseGoddessTargetDelta,
            pgChaseDelta = pgChaseDelta,
            raceAlignDelta = raceAlignDelta,
            witSustainDelta = witSustainDelta,
            failureRiskDelta = failureRiskDelta,
            totalGmPoints = totalGmPoints,
            scaledScoreDelta = scaledScoreDelta,
            decisionReason = reason,
        )
    }

    /**
     * Target-need weight for a stat's economic calibration contribution in Year 2+.
     * Returns `1.0` when no target is configured or the stat is below 85% of target, smoothly
     * tapering down to `0.35` at 100% of target and `0.20` once over target so capped/over-target
     * stats (e.g. 1200+ Wit) stop stealing turns from lagging core stats (e.g. Stamina/Speed).
     */
    internal fun statNeedWeight(
        stat: StatName,
        currentStats: Map<StatName, Int>,
        statTargets: Map<StatName, Int>,
    ): Double {
        val target = statTargets[stat] ?: 0
        if (target <= 0) return 1.0
        val current = currentStats[stat] ?: 0
        val completion = current.toDouble() / target.toDouble()
        return when {
            completion < 0.85 -> 1.0
            completion < 1.0 -> 1.0 - ((completion - 0.85) / 0.15) * 0.65
            else -> 0.20
        }
    }

    /**
     * Priority weight derived from the player's [statPrioritization] order (`1.00` for #1 priority
     * down to `0.52` for #5 priority, `1.00` when prioritization is empty). Keeps low-priority
     * facilities (e.g. Guts) from receiving the same Grandmasters bonus as primary target stats.
     */
    internal fun statPriorityWeight(
        stat: StatName,
        statPrioritization: List<StatName>,
    ): Double {
        if (statPrioritization.isEmpty()) return 1.0
        val idx = statPrioritization.indexOf(stat)
        if (idx < 0) return 0.52
        return (1.0 - idx * 0.12).coerceIn(0.52, 1.0)
    }

    /** Combined Year 2+ target-need and stat-priority multiplier in `[0.104, 1.0]`. */
    internal fun statPriorityAndNeedWeight(
        stat: StatName,
        currentStats: Map<StatName, Int>,
        statTargets: Map<StatName, Int>,
        statPrioritization: List<StatName>,
    ): Double = statNeedWeight(stat, currentStats, statTargets) * statPriorityWeight(stat, statPrioritization)

    /**
     * Computes the pure Grandmasters economic training calibration delta directly in active score
     * units (Junior friendship or Year 2+ stat-efficiency units) from already-observed board and
     * context fields (displayed stat gains, non-trainer support bars, rainbows, P&G group support
     * probability, and Wit sustain eligibility).
     *
     * Year 2+ terms are weighted by both [statTargets] need and [statPrioritization] order, and
     * sized strictly as a subordinate complement to [Training.calculateRawTrainingScore] and
     * [scoreTrainingOffer] (without double-counting P&G / Wit sustain or swamping base scores).
     *
     * Returns `0.0` outside valid GM training turns (`1..77`), while Wisdom is blocking, when the
     * Knowledge Tree or facility fragment badge is unobserved/gapped, on unread/out-of-range
     * failure chance, or when displayed positive stat gains are zero.
     */
    fun scoreTrainingEconomicDelta(
        ctx: GrandmastersPolicyContext,
        option: Training.TrainingOption,
        isJuniorFriendshipMode: Boolean,
        currentStats: Map<StatName, Int> = emptyMap(),
        statTargets: Map<StatName, Int> = emptyMap(),
        statPrioritization: List<StatName> = emptyList(),
    ): Double {
        if (ctx.turn !in 1..77) return 0.0
        if (ctx.wisdomBlocking) return 0.0
        val normalizedSlots = GrandmastersKnowledgeTree.normalizeSlots(ctx.rawSlots)
        if (!ctx.slotsObserved || GrandmastersKnowledgeTree.hasUnreadableGap(normalizedSlots)) return 0.0
        if (option.gmFragment == null) return 0.0
        if (option.failureChance !in 0..100) return 0.0
        val survival = (1.0 - option.failureChance / 100.0).coerceIn(0.0, 1.0)

        val rawGainSum = option.statGains.values.sumOf { it.coerceIn(0, 120) }
        if (rawGainSum <= 0) return 0.0

        // Limit stat outliers while building bonds. In Year 2+, weight stat gains by both target need
        // and user stat priority so capped or low-priority stats cannot drown out lagging primary stats.
        val rawGain = minOf(if (isJuniorFriendshipMode) 60 else 120, rawGainSum).toDouble()
        val weightedGain =
            if (isJuniorFriendshipMode || (statTargets.isEmpty() && statPrioritization.isEmpty())) {
                rawGain
            } else {
                val sumWeighted =
                    option.statGains.entries.sumOf { (stat, delta) ->
                        delta.coerceIn(0, 120) * statPriorityAndNeedWeight(stat, currentStats, statTargets, statPrioritization)
                    }
                minOf(120.0, sumWeighted)
            }
        val n = option.relationshipBars.count { !it.isTrainerSupport }
        val numRainbow = option.numRainbow.coerceAtLeast(0)
        val skillOpportunity = minOf(32.0, 3.0 * n + 4.0 * numRainbow + 0.08 * rawGain)

        val blueLevel = ctx.goddessLevels?.get(GoddessColor.BLUE)?.coerceIn(0, GrandmastersMechanics.MAX_INSIGHT_LEVEL) ?: 0
        val before = GrandmastersKnowledgeTree.resolve(normalizedSlots)
        val canStillComplete = (ctx.turn <= 72) || (before.remainingSlots <= 3 * (GrandmastersMechanics.TOTAL_TURNS - ctx.turn))
        val pgDatesComplete = ctx.pgDatesCompleted != null && ctx.pgDatesCompleted >= ctx.pgTotalOutings
        val pgEconWeight =
            when {
                !canStillComplete -> 0.0
                pgDatesComplete -> PG_ECON_POST_DATES_WEIGHT
                else -> 1.0
            }
        val pgChance =
            if (option.hasGroupSupport && ctx.pgChaseEnabled) {
                if (ctx.purePassionActive == true) {
                    1.0
                } else {
                    GrandmastersMechanics.pgAfterTrainingChance(blueLevel)
                }
            } else {
                0.0
            }

        val witWindowOpen =
            option.name == StatName.WIT &&
                ctx.turn < 77 &&
                ctx.turn !in GrandmastersMechanics.SUMMER_CAMP_TURNS &&
                GrandmastersMechanics.nextTurnPredeterminedEnergy(ctx.turn, ctx.pgDatesUnlocked == true) < 30 &&
                ctx.activeWisdomColor != GoddessColor.RED
        val supportedWit = witWindowOpen && n > 0 && rawGainSum >= 15

        val rawDelta =
            if (isJuniorFriendshipMode) {
                val pgBonus = if (n >= 2) 7.0 * pgChance else 0.0
                val witBonus = if (supportedWit) 3.0 else 0.0
                0.15 * rawGain + 0.12 * skillOpportunity + pgBonus + witBonus
            } else {
                val late = if (ctx.turn > 72) 0.5 else 1.0
                val facilityWeight =
                    if (statTargets.isEmpty() && statPrioritization.isEmpty()) {
                        1.0
                    } else {
                        statPriorityAndNeedWeight(option.name, currentStats, statTargets, statPrioritization)
                    }
                val weightedSkillOpp = skillOpportunity * facilityWeight
                // UmaLadder UF3-UF9 runs train physicals 4.5:1 over Wit at >= 75% energy; taper Wit sustain
                // smoothly from full value at <= 55% down to 0.0 at >= 75%, damped by Wit priority and target need.
                val rawSustain =
                    if (supportedWit) {
                        ((ECON_WIT_SUSTAIN_ZERO_ENERGY - ctx.energy).toDouble() /
                            (ECON_WIT_SUSTAIN_ZERO_ENERGY - ECON_WIT_SUSTAIN_FULL_ENERGY).toDouble())
                            .coerceIn(0.0, 1.0)
                    } else {
                        0.0
                    }
                val witWeight =
                    if (statTargets.isEmpty() && statPrioritization.isEmpty()) {
                        1.0
                    } else {
                        statPriorityAndNeedWeight(StatName.WIT, currentStats, statTargets, statPrioritization)
                    }
                val sustain = rawSustain * witWeight
                val pgPriorityFactor = 0.5 + 0.5 * facilityWeight
                0.30 * weightedGain + 1.6 * weightedSkillOpp + late * (24.0 * pgChance * pgEconWeight * pgPriorityFactor + 22.0 * sustain)
            }
        return rawDelta * survival
    }

    /**
     * Combines an economic score-unit delta into a [GrandmastersOfferBreakdown], keeping
     * [GrandmastersOfferBreakdown.scaledScoreDelta] and [GrandmastersOfferBreakdown.decisionReason]
     * accurate without modifying canonical Layer 2 `gmPoints` fields. Optionally caps positive
     * combined deltas at [maxPositiveScaledDelta] so Year 2+ GM adjustments stay subordinate to
     * normal stat-efficiency scores.
     */
    fun withEconomicScoreDelta(
        breakdown: GrandmastersOfferBreakdown,
        economicScoreDelta: Double,
        alwaysAnnotate: Boolean = false,
        maxPositiveScaledDelta: Double = Double.POSITIVE_INFINITY,
    ): GrandmastersOfferBreakdown {
        if (!economicScoreDelta.isFinite()) return breakdown
        val rawCombined = breakdown.scaledScoreDelta + economicScoreDelta
        val combinedScaledDelta =
            if (maxPositiveScaledDelta.isFinite() && rawCombined > maxPositiveScaledDelta) {
                maxPositiveScaledDelta
            } else {
                rawCombined
            }
        val capped = combinedScaledDelta != rawCombined
        if (!alwaysAnnotate && economicScoreDelta == 0.0 && !capped) return breakdown
        val reason =
            if (alwaysAnnotate || economicScoreDelta != 0.0) {
                String.format(
                    Locale.US,
                    "gm=%.2f(scaled=%+.2f,econ=%+.2f)[tempo=%+.2f,target=%+.2f,pg=%+.2f,race=%+.2f,wit=%+.2f,fail=%+.2f]",
                    breakdown.totalGmPoints,
                    combinedScaledDelta,
                    economicScoreDelta,
                    breakdown.baseTempoDelta,
                    breakdown.baseGoddessTargetDelta,
                    breakdown.pgChaseDelta,
                    breakdown.raceAlignDelta,
                    breakdown.witSustainDelta,
                    breakdown.failureRiskDelta,
                )
            } else {
                String.format(
                    Locale.US,
                    "gm=%.2f(scaled=%+.2f)[tempo=%+.2f,target=%+.2f,pg=%+.2f,race=%+.2f,wit=%+.2f,fail=%+.2f]",
                    breakdown.totalGmPoints,
                    combinedScaledDelta,
                    breakdown.baseTempoDelta,
                    breakdown.baseGoddessTargetDelta,
                    breakdown.pgChaseDelta,
                    breakdown.raceAlignDelta,
                    breakdown.witSustainDelta,
                    breakdown.failureRiskDelta,
                )
            }
        return breakdown.copy(
            scaledScoreDelta = combinedScaledDelta,
            decisionReason = reason,
        )
    }

    /**
     * Maps a pre-computed [GrandmastersOfferBreakdown] onto [baseScore] while strictly preserving
     * hard-exclusion sentinels (`-Infinity` in Junior Friendship mode; `<= 0.0` in Year 2+ mode).
     */
    fun adjustTrainingScore(
        baseScore: Double,
        breakdown: GrandmastersOfferBreakdown,
        isJuniorFriendshipMode: Boolean,
    ): Double {
        if (!baseScore.isFinite()) return baseScore
        return if (isJuniorFriendshipMode) {
            baseScore + breakdown.scaledScoreDelta
        } else {
            if (baseScore <= 0.0) {
                0.0
            } else {
                maxOf(MIN_POSITIVE_STAT_SCORE, baseScore + breakdown.scaledScoreDelta)
            }
        }
    }

    /** Convenience overload that scores [option] and applies the adjustment in one call. */
    fun adjustTrainingScore(
        baseScore: Double,
        ctx: GrandmastersPolicyContext,
        option: Training.TrainingOption,
        isJuniorFriendshipMode: Boolean,
        statScoreUnit: Double = 1.20,
    ): Double {
        if (!baseScore.isFinite()) return baseScore
        if (!isJuniorFriendshipMode && baseScore <= 0.0) return 0.0
        val breakdown = scoreTrainingOffer(ctx, option, isJuniorFriendshipMode, statScoreUnit)
        return adjustTrainingScore(baseScore, breakdown, isJuniorFriendshipMode)
    }

    /**
     * Evaluates *A Change of Pace with the Goddesses* (`0=RED`, `1=BLUE`, `2=YELLOW`).
     *
     * Uses exact Layer 1 simulation when slots and pending training shards are confirmed known;
     * otherwise falls back safely to `argmax V(c)` without risking an off-by-1 Slot-5 guess.
     */
    fun chooseAncestorsEventColor(
        ctx: GrandmastersPolicyContext,
        pendingTrainingShards: List<GoddessColor> = emptyList(),
        pendingTrainingShardsKnown: Boolean = false,
    ): GrandmastersEventChoiceResult {
        val values = computeGoddessValues(ctx)
        val normalizedSlots = GrandmastersKnowledgeTree.normalizeSlots(ctx.rawSlots)
        val canSimulateExact =
            ctx.slotsObserved &&
                !GrandmastersKnowledgeTree.hasUnreadableGap(normalizedSlots) &&
                !ctx.wisdomBlocking &&
                pendingTrainingShardsKnown

        val scoresByColor: Map<GoddessColor, Double>
        val reason: String
        if (canSimulateExact) {
            val choices =
                GrandmastersKnowledgeTree.simulateAncestorsEventChoices(
                    rawSlots = normalizedSlots,
                    pendingTrainingShards = pendingTrainingShards,
                    wisdomBlocking = false,
                )
            scoresByColor =
                ALL_COLORS.associateWith { pick ->
                    val transition = choices.getValue(pick)
                    val dv = expectedValueDelta(values, transition.winProbDelta)
                    W_TARGET * dv + 0.05 * (values[pick] ?: 0.0) + ancestorsTieEpsilon(pick)
                }
            reason = "exact_tree_simulation"
        } else {
            scoresByColor =
                ALL_COLORS.associateWith { color ->
                    (values[color] ?: 0.0) + ancestorsTieEpsilon(color)
                }
            reason = "fallback_value_only"
        }

        val chosen = ALL_COLORS.maxByOrNull { scoresByColor.getValue(it) } ?: GoddessColor.BLUE
        return GrandmastersEventChoiceResult(
            chosenColor = chosen,
            optionIndex = ancestorsEventOptionIndex(chosen),
            usedExactSimulation = canSimulateExact,
            scoresByColor = scoresByColor,
            reason = reason,
        )
    }

    /**
     * Board-aware Divine Wisdom absorb vs. hold decision (Hierarchy #4, Priorities 0..22).
     *
     * When [GrandmastersWisdomDecisionInput.boardSummary] is null, preserves backward-compatible
     * pre-board semantics (`isRestingOrInfirmaryTurn` guard) for legacy callers.
     */
    fun decideWisdomAbsorb(input: GrandmastersWisdomDecisionInput): GrandmastersAbsorbVerdict {
        val (decision, rule) =
            when (val color = input.readyColor) {
                null -> GrandmastersAbsorbDecision.HOLD to "unreadable_color"

                GoddessColor.RED -> {
                    val turnsToSpec = GrandmastersMechanics.turnsUntilNextSpecialRace(input.day)
                    val redEnergy =
                        GrandmastersMechanics.evaluateRedWisdomEnergy(
                            currentEnergy = input.energyPercent,
                            maxEnergy = input.maxEnergy,
                            day = input.day,
                            pgDatesUnlocked = input.pgDatesUnlocked,
                        )
                    when {
                        input.isGmFinaleRaceDay ->
                            GrandmastersAbsorbDecision.ABSORB to "red_absorb_on_gm_finale"
                        turnsToSpec == 0 ->
                            GrandmastersAbsorbDecision.ABSORB to "red_absorb_on_scenario_race_turn"
                        turnsToSpec != null && turnsToSpec in 1..RED_RACE_HOLD_WINDOW ->
                            GrandmastersAbsorbDecision.HOLD to "red_hold_for_scenario_race"
                        input.isRaceDayMain ->
                            GrandmastersAbsorbDecision.ABSORB to "red_absorb_on_race_day"
                        input.day == 74 && input.energyPercent >= 45 ->
                            GrandmastersAbsorbDecision.HOLD to "red_hold_finale_preserve"
                        input.energyPercent >= 80 &&
                            redEnergy.netEffectiveGain <= 28 &&
                            input.turnsUntilMandatoryRace != 1 &&
                            input.consecutiveHoldTurns < (if (input.energyPercent >= 90) 3 else 2) ->
                            GrandmastersAbsorbDecision.HOLD to "red_hold_energy_near_cap"
                        else ->
                            GrandmastersAbsorbDecision.ABSORB to "red_absorb_outside_hold_window"
                    }
                }

                GoddessColor.BLUE, GoddessColor.YELLOW -> {
                    val board = input.boardSummary
                    val reqLv = GrandmastersMechanics.yearEndRequiredInsightLevel(input.day)
                    val turnsToSpec = GrandmastersMechanics.turnsUntilNextSpecialRace(input.day)
                    val curLv = input.goddessLevels?.get(color)?.coerceIn(0, GrandmastersMechanics.MAX_INSIGHT_LEVEL)
                    when {
                        input.isRaceDayMain || input.isGmFinaleRaceDay ->
                            GrandmastersAbsorbDecision.HOLD to "blue_yellow_hold_race_day"
                        input.day == 77 ->
                            GrandmastersAbsorbDecision.ABSORB to "blue_yellow_absorb_final_training_turn"
                        input.isRestingOrInfirmaryTurn || board?.eligibleCount == 0 ->
                            GrandmastersAbsorbDecision.HOLD to "blue_yellow_hold_rest_or_infirmary"
                        board == null ->
                            GrandmastersAbsorbDecision.ABSORB to "blue_yellow_absorb_ready"
                        input.turnsUntilMandatoryRace == 1 ->
                            GrandmastersAbsorbDecision.ABSORB to "blue_yellow_absorb_clear_before_career_race"
                        curLv != null && reqLv != null && curLv < reqLv && turnsToSpec != null && turnsToSpec <= 1 ->
                            GrandmastersAbsorbDecision.ABSORB to "blue_yellow_absorb_year_end_gate"
                        input.goddessLevels != null &&
                            input.day in 49..75 &&
                            input.tabletTargetStatBonus >= 10 &&
                            input.consecutiveHoldTurns < 3 &&
                            isTempoAhead(input.day, input.goddessLevels) &&
                            board.bestSingleStatGain < 75 &&
                            board.maxSupportCountOnNeededFacility < 3 ->
                            GrandmastersAbsorbDecision.HOLD to "senior_tablet_hold_fish_high_roll"
                        input.consecutiveHoldTurns >= 2 ->
                            GrandmastersAbsorbDecision.ABSORB to "blue_yellow_absorb_max_hold_reached"
                        color == GoddessColor.YELLOW ->
                            when {
                                board.goalFloorOverridden && board.selectedSupportCount <= 1 ->
                                    GrandmastersAbsorbDecision.HOLD to "yellow_hold_goal_floor_weak_board"
                                board.maxSupportCountOnNeededFacility <= 1 ->
                                    GrandmastersAbsorbDecision.HOLD to "yellow_hold_weak_board"
                                board.maxSupportCountOnNeededFacility == 2 &&
                                    !board.bestNonWitEligible &&
                                    input.day > 24 &&
                                    input.consecutiveHoldTurns == 0 ->
                                    GrandmastersAbsorbDecision.HOLD to "yellow_hold_wit_only_two_card"
                                else ->
                                    GrandmastersAbsorbDecision.ABSORB to "yellow_absorb_strong_board"
                            }
                        else -> // GoddessColor.BLUE
                            when {
                                board.goalFloorOverridden && board.selectedSupportCount <= 1 ->
                                    GrandmastersAbsorbDecision.HOLD to "blue_hold_goal_floor_weak_board"
                                board.maxSupportCountOnNeededFacility <= 1 ->
                                    GrandmastersAbsorbDecision.HOLD to "blue_hold_weak_board"
                                !board.bestNonWitEligible && board.selectedSupportCount <= 1 ->
                                    GrandmastersAbsorbDecision.HOLD to "blue_hold_weak_wit_board"
                                else ->
                                    GrandmastersAbsorbDecision.ABSORB to "blue_absorb_strong_board"
                            }
                    }
                }
            }

        val colorLabel = input.readyColor?.let { "${it.name}(${it.displayName})" } ?: "UNKNOWN"
        val boardSuffix =
            input.boardSummary?.let { b ->
                " board=[elig=${b.eligibleCount},sel=${b.selectedTraining}(${b.selectedSupportCount})," +
                    "maxSup=${b.maxSupportCountOnNeededFacility},maxGain=${b.bestSingleStatGain}," +
                    "nonWit=${b.bestNonWitEligible},gf=${b.goalFloorOverridden}]"
            } ?: ""
        val logLine =
            "[GRANDMASTERS] [ABSORB] decision=$decision color=$colorLabel slots=${input.slotsFilled}/8 " +
                "day=${input.day} energy=${input.energyPercent}% raceDay=${input.isRaceDayMain} " +
                "holds=${input.consecutiveHoldTurns} rule=$rule$boardSuffix"
        return GrandmastersAbsorbVerdict(decision = decision, rule = rule, logLine = logLine)
    }

    /** Below the floor, only bad moods justify spending a turn without a P&G date. */
    internal inline fun shouldRecoverMoodInGrandmasters(
        mood: Mood,
        moodFloor: Mood,
        firstTrainingCheck: Boolean,
        recreationAttemptFailedThisTurn: Boolean,
        recreationChainComplete: Boolean,
        recreationDateCompleted: Boolean,
        canUsePgDatingRules: Boolean,
        energy: Int,
        isSummerRestAndRec: () -> Boolean,
        hasRecreationDateIcon: () -> Boolean,
        shouldAttemptDate: () -> Boolean,
    ): Boolean {
        if (mood >= moodFloor) return false
        if (mood <= Mood.BAD) return true
        if (firstTrainingCheck && mood == Mood.NORMAL) return false
        if (recreationAttemptFailedThisTurn || recreationChainComplete || recreationDateCompleted) return false
        if (!canUsePgDatingRules || energy > 75 || isSummerRestAndRec()) return false

        // Ranking records the icon as seen, so it must not run on an unconfirmed frame.
        return hasRecreationDateIcon() && shouldAttemptDate()
    }

    /** Counts non-Summer, non-mandatory turns in [turn]..77 available for P&G dates. */
    fun countAvailablePgDateTurns(
        turn: Int,
        mandatoryRaceTurns: Set<Int> = emptySet(),
    ): Int {
        if (turn <= 0) return 0
        val allMandatory = mandatoryRaceTurns + GrandmastersMechanics.MAKE_DEBUT_TURN
        return (turn..77).count { it !in GrandmastersMechanics.SUMMER_CAMP_TURNS && it !in allMandatory }
    }

    /** Evaluates the 5-date deadline pacing curve for *Progenitors and Guides* (Section 6.2). */
    fun evaluatePgDatePacing(
        turn: Int,
        pgDatesCompleted: Int?,
        pgTotalOutings: Int = GrandmastersMechanics.PG_DATES.size,
        enableDatingSchedule: Boolean = false,
        purePassionTurn: Int = -1,
        mandatoryRaceTurns: Set<Int> = emptySet(),
    ): PgDatePacingStatus {
        if (pgDatesCompleted == null || turn <= 0 || pgTotalOutings != GrandmastersMechanics.PG_DATES.size) {
            return PgDatePacingStatus.UNKNOWN
        }
        val total = pgTotalOutings
        if (pgDatesCompleted >= total) return PgDatePacingStatus.COMPLETE
        if (pgDatesCompleted == total - 1 && enableDatingSchedule && purePassionTurn > 0 && turn < purePassionTurn) {
            return PgDatePacingStatus.HOLD_FOR_PURE_PASSION
        }

        val idx = pgDatesCompleted.coerceIn(0, PG_DATE_SOFT_TARGETS.lastIndex)
        val softTarget = PG_DATE_SOFT_TARGETS[idx]
        val hardDeadline = PG_DATE_HARD_DEADLINES[idx]

        val availableTurns = countAvailablePgDateTurns(turn, mandatoryRaceTurns)
        val remainingDates = total - pgDatesCompleted

        return when {
            availableTurns <= remainingDates + 1 || turn >= hardDeadline -> PgDatePacingStatus.URGENT_DEADLINE
            turn >= softTarget -> PgDatePacingStatus.BEHIND_PACE
            else -> PgDatePacingStatus.ON_PACE
        }
    }

    /**
     * On [PgDatePacingStatus.URGENT_DEADLINE], decides whether to force a P&G date before training
     * inspection (turn wall, low energy, or sub-GREAT mood) vs. deferring to training/recovery.
     */
    fun shouldForceUrgentPgDatePreTraining(
        pacing: PgDatePacingStatus,
        turn: Int,
        pgDatesCompleted: Int?,
        pgTotalOutings: Int = GrandmastersMechanics.PG_DATES.size,
        energy: Int,
        mood: Mood,
        mandatoryRaceTurns: Set<Int> = emptySet(),
    ): Boolean {
        if (pacing != PgDatePacingStatus.URGENT_DEADLINE) return false
        if (pgDatesCompleted == null || turn <= 0 || pgTotalOutings != GrandmastersMechanics.PG_DATES.size) {
            return false
        }
        val remainingDates = (pgTotalOutings - pgDatesCompleted).coerceAtLeast(0)
        if (remainingDates == 0) return false
        val availableTurns = countAvailablePgDateTurns(turn, mandatoryRaceTurns)
        return availableTurns <= remainingDates + 2 || energy <= 70 || mood < Mood.GREAT
    }

    /**
     * Ranks discretionary non-training actions in canonical `gmPoints`, returning only actions
     * whose availability gates pass, sorted descending by score.
     */
    fun rankNonTrainingActions(
        ctx: GrandmastersPolicyContext,
        available: Set<GrandmastersNonTrainingAction>,
        moodFloor: Mood = Mood.GOOD,
    ): List<GrandmastersNonTrainingEvaluation> {
        val headroom = (maxOf(100, ctx.maxEnergy) - ctx.energy).coerceAtLeast(0)
        val isSummer = ctx.turn in GrandmastersMechanics.SUMMER_CAMP_TURNS
        val nextSched = GrandmastersMechanics.nextTurnPredeterminedEnergy(ctx.turn, ctx.pgDatesUnlocked == true)
        val pacing =
            evaluatePgDatePacing(
                turn = ctx.turn,
                pgDatesCompleted = ctx.pgDatesCompleted,
                pgTotalOutings = ctx.pgTotalOutings,
                enableDatingSchedule = ctx.enableDatingSchedule,
                purePassionTurn = ctx.purePassionTurn,
                mandatoryRaceTurns = ctx.mandatoryRaceTurns,
            )

        val evaluations =
            available.map { action ->
                when (action) {
                    GrandmastersNonTrainingAction.PG_DATE -> {
                        val gateOk =
                            ctx.pgDatesUnlocked == true &&
                                !isSummer &&
                                pacing != PgDatePacingStatus.COMPLETE &&
                                pacing != PgDatePacingStatus.HOLD_FOR_PURE_PASSION
                        if (!gateOk) {
                            GrandmastersNonTrainingEvaluation(action, Double.NEGATIVE_INFINITY, available = false, reason = "pg_date_unavailable(pacing=$pacing,summer=$isSummer)")
                        } else {
                            val dateIdx = (ctx.pgDatesCompleted ?: 0).coerceIn(0, PG_EXPECTED_DATE_ENERGY.lastIndex)
                            val expectedDateEn = PG_EXPECTED_DATE_ENERGY[dateIdx]
                            val effEn = minOf(expectedDateEn, headroom)
                            val enScore = if (effEn >= 20) 16.0 + 0.25 * minOf(effEn, 50) else 4.0
                            val moodScore =
                                when {
                                    ctx.mood <= Mood.NORMAL -> 18.0
                                    ctx.mood == Mood.GOOD -> 12.0
                                    else -> 0.0
                                }
                            val cureScore = if (ctx.hasNegativeStatus && ctx.godolphinDateAvailable == true) 28.0 else 0.0
                            val pacingScore =
                                when (pacing) {
                                    PgDatePacingStatus.BEHIND_PACE -> 10.0
                                    PgDatePacingStatus.URGENT_DEADLINE -> 26.0
                                    else -> 0.0
                                }
                            val fragDelta = scoreNonTrainingFragmentDelta(ctx, GrandmastersActivityKind.RECREATION)
                            val total = enScore + moodScore + cureScore + pacingScore + fragDelta
                            GrandmastersNonTrainingEvaluation(
                                action = action,
                                score = total,
                                available = true,
                                reason =
                                    String.format(
                                        Locale.US,
                                        "pg_date=%.2f[en=%.2f,mood=%.1f,cure=%.1f,pace=%.1f(%s),frag=%+.2f]",
                                        total,
                                        enScore,
                                        moodScore,
                                        cureScore,
                                        pacingScore,
                                        pacing,
                                        fragDelta,
                                    ),
                            )
                        }
                    }

                    GrandmastersNonTrainingAction.REST -> {
                        if (isSummer) {
                            GrandmastersNonTrainingEvaluation(action, Double.NEGATIVE_INFINITY, available = false, reason = "rest_unavailable_summer")
                        } else {
                            val base =
                                when {
                                    headroom >= 60 -> 26.0 + 0.15 * minOf(40, headroom - 60)
                                    headroom in 20..59 -> 10.0 + 0.12 * (headroom - 20)
                                    else -> 2.0
                                }
                            val nyDiscount = if (nextSched >= 30) -8.0 else 0.0
                            val fragDelta = scoreNonTrainingFragmentDelta(ctx, GrandmastersActivityKind.REST)
                            val total = base + nyDiscount + fragDelta
                            GrandmastersNonTrainingEvaluation(
                                action = action,
                                score = total,
                                available = true,
                                reason = String.format(Locale.US, "rest=%.2f[headroom=%d,ny=%+.1f,frag=%+.2f]", total, headroom, nyDiscount, fragDelta),
                            )
                        }
                    }

                    GrandmastersNonTrainingAction.OPTIONAL_RACE -> {
                        val fragDelta = scoreNonTrainingFragmentDelta(ctx, GrandmastersActivityKind.RACE)
                        val total = 12.0 + fragDelta
                        GrandmastersNonTrainingEvaluation(
                            action = action,
                            score = total,
                            available = true,
                            reason = String.format(Locale.US, "opt_race=%.2f[frag=%+.2f]", total, fragDelta),
                        )
                    }

                    GrandmastersNonTrainingAction.NON_DATE_REC -> {
                        val base = if (ctx.mood < moodFloor) 18.0 else 12.0
                        val fragDelta = scoreNonTrainingFragmentDelta(ctx, GrandmastersActivityKind.RECREATION)
                        val total = base + fragDelta
                        GrandmastersNonTrainingEvaluation(
                            action = action,
                            score = total,
                            available = true,
                            reason = String.format(Locale.US, "non_date_rec=%.2f[mood=%s<%s,frag=%+.2f]", total, ctx.mood, moodFloor, fragDelta),
                        )
                    }

                    GrandmastersNonTrainingAction.INFIRMARY -> {
                        val gateOk = ctx.hasNegativeStatus && (ctx.turn <= 0 || ctx.turn < GrandmastersMechanics.TOTAL_TURNS)
                        val total = if (ctx.hasNegativeStatus) 40.0 else -10.0
                        GrandmastersNonTrainingEvaluation(
                            action = action,
                            score = total,
                            available = gateOk,
                            reason = if (gateOk) "infirmary=40.00[status_cure]" else "infirmary_unavailable",
                        )
                    }
                }
            }

        return evaluations
            .filter { it.available }
            .sortedWith(compareByDescending<GrandmastersNonTrainingEvaluation> { it.score }.thenBy { it.action.ordinal })
    }

    /** Builds a [GrandmastersBoardSummary] from live analyzed training options. */
    fun buildBoardSummary(
        eligibleOptions: Collection<Training.TrainingOption>,
        selected: Training.TrainingOption?,
        goalFloorOverridden: Boolean,
        currentStats: Map<StatName, Int>,
        statTargets: Map<StatName, Int>,
    ): GrandmastersBoardSummary {
        if (eligibleOptions.isEmpty()) {
            return GrandmastersBoardSummary(
                eligibleCount = 0,
                selectedTraining = null,
                selectedSupportCount = 0,
                goalFloorOverridden = false,
                bestSingleStatGain = 0,
                maxSupportCountOnNeededFacility = 0,
                bestNonWitEligible = false,
            )
        }

        val neededStats =
            StatName.entries.filterTo(mutableSetOf()) { stat ->
                val target = statTargets[stat] ?: 0
                target > 0 && (currentStats[stat] ?: 0) < target
            }

        val neededFacilities =
            if (neededStats.isNotEmpty()) {
                eligibleOptions.filter { it.name in neededStats }.ifEmpty { eligibleOptions.toList() }
            } else {
                eligibleOptions.toList()
            }

        val maxSupportOnNeeded = neededFacilities.maxOfOrNull { it.relationshipBars.size } ?: 0
        val bestSingleGain =
            eligibleOptions.maxOfOrNull { opt ->
                val neededGain =
                    if (neededStats.isNotEmpty()) {
                        opt.statGains.entries
                            .filter { (stat, _) -> stat in neededStats }
                            .maxOfOrNull { it.value }
                    } else {
                        null
                    }
                neededGain ?: (opt.statGains.values.maxOrNull() ?: 0)
            } ?: 0

        return GrandmastersBoardSummary(
            eligibleCount = eligibleOptions.size,
            selectedTraining = selected?.name,
            selectedSupportCount = selected?.relationshipBars?.size ?: 0,
            goalFloorOverridden = goalFloorOverridden,
            bestSingleStatGain = bestSingleGain,
            maxSupportCountOnNeededFacility = maxSupportOnNeeded,
            bestNonWitEligible = eligibleOptions.any { it.name != StatName.WIT },
        )
    }

    /**
     * Pure Grandmasters gate that decides whether to back out and recover energy instead of
     * taking a sole weak Wit offer when low energy has failure-gated physical training(s).
     */
    fun evaluateWeakWitRecovery(
        config: Training.TrainingConfig,
        eligibleOptions: Collection<Training.TrainingOption>,
        skippedOptions: Collection<Training.TrainingOption>,
        selected: Training.TrainingOption?,
        selectedScore: Double,
        energy: Int,
        restrictedStats: Set<StatName> = emptySet(),
        forceSelection: Boolean = false,
        recoveryFailedToday: Boolean = false,
    ): GrandmastersWeakWitRecoveryDecision {
        if (!GrandmastersScenario.matches(config.scenario)) {
            return GrandmastersWeakWitRecoveryDecision(shouldRecover = false, reason = "non_gm")
        }
        if (forceSelection) {
            return GrandmastersWeakWitRecoveryDecision(shouldRecover = false, reason = "forced_selection")
        }
        if (recoveryFailedToday) {
            return GrandmastersWeakWitRecoveryDecision(shouldRecover = false, reason = "failed_today")
        }
        val day = config.currentDate.day
        if (day !in 1..WEAK_WIT_RECOVERY_MAX_DAY) {
            return GrandmastersWeakWitRecoveryDecision(shouldRecover = false, reason = "day_out_of_range")
        }
        if (day in GrandmastersMechanics.SUMMER_CAMP_TURNS) {
            return GrandmastersWeakWitRecoveryDecision(shouldRecover = false, reason = "summer_camp")
        }
        val pgDatesUnlocked = config.grandmastersContext?.pgDatesUnlocked == true
        if (GrandmastersMechanics.nextTurnPredeterminedEnergy(day, pgDatesUnlocked) >= WEAK_WIT_RECOVERY_NEXT_TURN_ENERGY_LIMIT) {
            return GrandmastersWeakWitRecoveryDecision(shouldRecover = false, reason = "predetermined_energy")
        }
        if (energy !in 0..WEAK_WIT_RECOVERY_MAX_ENERGY) {
            return GrandmastersWeakWitRecoveryDecision(shouldRecover = false, reason = "energy_out_of_range")
        }
        val soleWit = eligibleOptions.singleOrNull()?.takeIf { it.name == StatName.WIT }
        if (soleWit == null || selected?.name != StatName.WIT) {
            return GrandmastersWeakWitRecoveryDecision(shouldRecover = false, reason = "not_sole_wit")
        }
        val highFailurePhysicals =
            skippedOptions
                .filter { opt ->
                    opt.name != StatName.WIT &&
                        opt.name !in restrictedStats &&
                        opt.name !in config.blacklist &&
                        opt.skipReason?.startsWith(Training.SKIP_HIGH_FAILURE_CHANCE) == true
                }
                .map { it.name }
                .distinct()
                .sortedBy { it.ordinal }
        if (highFailurePhysicals.isEmpty()) {
            return GrandmastersWeakWitRecoveryDecision(shouldRecover = false, reason = "no_high_failure_physical")
        }

        val witGain = soleWit.statGains[StatName.WIT] ?: 0
        val spdGain = soleWit.statGains[StatName.SPEED] ?: 0
        val spdPlusWitGain = spdGain + witGain
        val supportCount = soleWit.relationshipBars.size
        val numRainbow = soleWit.numRainbow

        fun decision(shouldRecover: Boolean, reason: String) =
            GrandmastersWeakWitRecoveryDecision(
                shouldRecover = shouldRecover,
                reason = reason,
                highFailurePhysicals = highFailurePhysicals,
                spdPlusWitGain = spdPlusWitGain,
                supportCount = supportCount,
                numRainbow = numRainbow,
            )

        if (!selectedScore.isFinite() || selectedScore <= 0.0) {
            return decision(shouldRecover = true, reason = "zero_score")
        }

        val witCap = Training.getCurrentStatCap(StatName.WIT, config)
        val currentWit = config.currentStats[StatName.WIT] ?: 0
        if (currentWit >= witCap + Training.SPARK_CAP_HEADROOM || (currentWit >= witCap && witGain <= 0)) {
            return decision(shouldRecover = true, reason = "wit_capped")
        }

        val isJunior = day <= 24
        val strongRainbowThreshold =
            if (isJunior) {
                WEAK_WIT_RECOVERY_JUNIOR_STRONG_RAINBOW_GAIN
            } else {
                WEAK_WIT_RECOVERY_LATER_STRONG_RAINBOW_GAIN
            }

        if (numRainbow > 0 && spdPlusWitGain >= strongRainbowThreshold) {
            return decision(shouldRecover = false, reason = "strong_rainbow")
        }

        if (supportCount == 0) {
            return decision(shouldRecover = true, reason = "zero_support")
        }

        if (isJunior && supportCount >= WEAK_WIT_RECOVERY_JUNIOR_MIN_SUPPORTS &&
            soleWit.relationshipBars.any { it.dominantColor == "blue" || it.dominantColor == "green" }
        ) {
            return decision(shouldRecover = false, reason = "junior_bonding")
        }

        return decision(
            shouldRecover = true,
            reason = if (numRainbow > 0) "weak_rainbow" else "weak_nonrainbow",
        )
    }

    /**
     * Computes `tabletTargetStatBonus` (sum of `bonusTier` `1/2/3` across unabsorbed base shards
     * and Row-1/Row-2 crystals whose tracked [FragmentStat] maps to a stat currently `< 100%` of
     * target). Returns `0` when [shardStats] is all-null (e.g., mid-career resume).
     */
    fun computeTabletTargetStatBonus(
        rawSlots: List<GoddessColor?>,
        shardStats: List<FragmentStat?>,
        currentStats: Map<StatName, Int>,
        statTargets: Map<StatName, Int>,
    ): Int {
        val slots = GrandmastersKnowledgeTree.normalizeSlots(rawSlots)
        if (GrandmastersKnowledgeTree.hasUnreadableGap(slots)) return 0

        fun isNeeded(fragStat: FragmentStat?): Boolean {
            val statName = fragStat?.toCoreStatName() ?: return false
            val target = statTargets[statName] ?: return false
            if (target <= 0) return false
            return (currentStats[statName] ?: 0) < target
        }

        var bonus = 0
        // Base row shards (slots 1..8, tier 1).
        for (i in 0 until GrandmastersKnowledgeTree.MAX_SHARD_SLOTS) {
            if (slots[i] != null && isNeeded(shardStats.getOrNull(i))) {
                bonus += GrandmastersKnowledgeTree.SHARD_BONUS_TIER
            }
        }
        // Row-1 crystals (pairs (0,1), (2,3), (4,5), (6,7); inherit left parent stat, tier 2).
        val row1LeftIndices = intArrayOf(0, 2, 4, 6)
        val row1Present = BooleanArray(4)
        for (k in row1LeftIndices.indices) {
            val leftIdx = row1LeftIndices[k]
            if (slots[leftIdx] != null && slots[leftIdx + 1] != null) {
                row1Present[k] = true
                if (isNeeded(shardStats.getOrNull(leftIdx))) {
                    bonus += GrandmastersKnowledgeTree.ROW1_CRYSTAL_BONUS_TIER
                }
            }
        }
        // Row-2 crystals (fuse Row-1 pairs (0,1)->left 0 and (2,3)->left 4, tier 3).
        if (row1Present[0] && row1Present[1] && isNeeded(shardStats.getOrNull(0))) {
            bonus += GrandmastersKnowledgeTree.ROW2_CRYSTAL_BONUS_TIER
        }
        if (row1Present[2] && row1Present[3] && isNeeded(shardStats.getOrNull(4))) {
            bonus += GrandmastersKnowledgeTree.ROW2_CRYSTAL_BONUS_TIER
        }
        return bonus
    }

    /** True when confirmed Senior-year goddess levels are comfortably ahead of pace for tablet high-roll fishing. */
    fun isTempoAhead(day: Int, levels: Map<GoddessColor, Int>): Boolean {
        val capped = ALL_COLORS.map { (levels[it] ?: 0).coerceIn(0, GrandmastersMechanics.MAX_INSIGHT_LEVEL) }
        val sumCapped = capped.sum()
        return (day <= 72 && capped.all { it >= 3 } && sumCapped >= 10) ||
            (day in 73..75 && sumCapped >= 12)
    }

    internal fun usefulRaceDouble(ctx: GrandmastersPolicyContext): Boolean {
        val kind = GrandmastersActivityKind.RACE
        val badge = ctx.nonTrainingFragments?.get(kind) ?: return false
        if (!badge.isDouble || ctx.wisdomBlocking || !ctx.slotsObserved ||
            GrandmastersKnowledgeTree.hasUnreadableGap(ctx.rawSlots) ||
            GrandmastersKnowledgeTree.resolve(ctx.rawSlots).remainingSlots != 2) return false
        val single = ctx.copy(nonTrainingFragments = mapOf(kind to badge.copy(isDouble = false)))
        return scoreNonTrainingFragmentDelta(ctx, kind) > maxOf(0.0, scoreNonTrainingFragmentDelta(single, kind))
    }

    private fun scoreNonTrainingFragmentDelta(
        ctx: GrandmastersPolicyContext,
        kind: GrandmastersActivityKind,
    ): Double {
        val offer = ctx.nonTrainingFragments?.get(kind) ?: return 0.0
        val normalizedSlots = GrandmastersKnowledgeTree.normalizeSlots(ctx.rawSlots)
        if (ctx.wisdomBlocking || !ctx.slotsObserved || GrandmastersKnowledgeTree.hasUnreadableGap(normalizedSlots)) {
            return 0.0
        }
        val before = GrandmastersKnowledgeTree.resolve(normalizedSlots)
        val remBefore = before.remainingSlots
        val turn = ctx.turn
        val wTempo = fragmentTempoWeight(turn)
        val canStillComplete = (turn <= 72) || (remBefore <= 3 * (GrandmastersMechanics.TOTAL_TURNS - turn))
        val sim =
            GrandmastersKnowledgeTree.simulateOffer(
                rawSlots = normalizedSlots,
                offer = offer,
                wisdomBlocking = false,
                hasProgenitorsAndGuides = false,
                purePassionActive = false,
                blueInsightLevel = 0,
            )
        val baseTempo =
            when {
                !canStillComplete -> 0.0
                turn == 77 -> if (sim.baseTransition.completesTree) sim.baseTransition.fragmentsAdded * wTempo else 0.0
                else -> (sim.baseTransition.fragmentsAdded - 1.0) * wTempo
            }
        val values = computeGoddessValues(ctx)
        val baseTarget = W_TARGET * expectedValueDelta(values, sim.baseTransition.winProbDelta)
        val raceAlign =
            if (turn > 0) {
                val forecast =
                    GrandmastersKnowledgeTree.forecastNextCareerRace(
                        currentTurn = turn,
                        rawSlots = normalizedSlots,
                        mandatoryRaceTurns = ctx.mandatoryRaceTurns,
                        wisdomBlocking = false,
                    )
                val d = forecast.turnsUntilRace
                if (d != null && d in 1..2) {
                    val cBase = careerRaceOverflowCost((remBefore - 1).coerceAtLeast(0), before.winProbabilities[GoddessColor.RED] ?: 0.0, d, wTempo)
                    cBase - careerRaceOverflowCost(sim.baseTransition.after.remainingSlots, sim.baseTransition.after.winProbabilities[GoddessColor.RED] ?: 0.0, d, wTempo)
                } else {
                    0.0
                }
            } else {
                0.0
            }
        return baseTempo + baseTarget + raceAlign
    }

    private fun careerRaceOverflowCost(
        remainingSlotsAfterToday: Int,
        pRedAfterToday: Double,
        turnsUntilRace: Int,
        wTempo: Double,
    ): Double =
        when (turnsUntilRace) {
            1 ->
                if (remainingSlotsAfterToday == 0) {
                    2.0 * (1.0 - 0.5 * pRedAfterToday) * wTempo - 5.0 * pRedAfterToday
                } else {
                    (2 - minOf(2, remainingSlotsAfterToday)) * wTempo
                }
            2 ->
                when (remainingSlotsAfterToday) {
                    0 -> -0.5 * wTempo
                    1 -> 2.0 * (1.0 - 0.4 * pRedAfterToday) * wTempo
                    2 -> 1.0 * wTempo
                    else -> 0.0
                }
            else -> 0.0
        }

    private fun expectedValueDelta(
        values: Map<GoddessColor, Double>,
        winProbDelta: Map<GoddessColor, Double>,
    ): Double = ALL_COLORS.sumOf { c -> (values[c] ?: 0.0) * (winProbDelta[c] ?: 0.0) }

    private fun ancestorsTieEpsilon(color: GoddessColor): Double =
        when (color) {
            GoddessColor.BLUE -> 0.002
            GoddessColor.RED -> 0.001
            GoddessColor.YELLOW -> 0.0
        }

    private fun FragmentStat.toCoreStatName(): StatName? =
        when (this) {
            FragmentStat.SPEED -> StatName.SPEED
            FragmentStat.STAMINA -> StatName.STAMINA
            FragmentStat.POWER -> StatName.POWER
            FragmentStat.GUTS -> StatName.GUTS
            FragmentStat.WIT -> StatName.WIT
            FragmentStat.SKILL_POINTS -> null
        }
}
