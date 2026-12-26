package com.steve1316.uma_android_automation.bot

import android.graphics.Bitmap
import android.util.Log
import com.steve1316.automation_library.utils.BotService
import com.steve1316.automation_library.utils.MessageLog
import com.steve1316.automation_library.utils.SettingsHelper
import com.steve1316.uma_android_automation.MainActivity
import com.steve1316.uma_android_automation.StartModule
import com.steve1316.uma_android_automation.bot.Campaign
import com.steve1316.uma_android_automation.components.ButtonBack
import com.steve1316.uma_android_automation.components.ButtonOk
import com.steve1316.uma_android_automation.components.ButtonTraining
import com.steve1316.uma_android_automation.components.ButtonTrainingWit
import com.steve1316.uma_android_automation.components.ComponentInterface
import com.steve1316.uma_android_automation.components.DialogUtils
import com.steve1316.uma_android_automation.components.IconStatSkillHint
import com.steve1316.uma_android_automation.components.IconTrainingHeaderGuts
import com.steve1316.uma_android_automation.components.IconTrainingHeaderPower
import com.steve1316.uma_android_automation.components.IconTrainingHeaderSpeed
import com.steve1316.uma_android_automation.components.IconTrainingHeaderStamina
import com.steve1316.uma_android_automation.components.IconTrainingHeaderWit
import com.steve1316.uma_android_automation.components.LabelEnergy
import com.steve1316.uma_android_automation.components.LabelStatTableHeaderSkillPoints
import com.steve1316.uma_android_automation.components.LabelTrainingCannotPerform
import com.steve1316.uma_android_automation.components.LabelTrainingFailureChance
import com.steve1316.uma_android_automation.types.DateYear
import com.steve1316.uma_android_automation.types.GameDate
import com.steve1316.uma_android_automation.types.RunningStyle
import com.steve1316.uma_android_automation.types.SkillData
import com.steve1316.uma_android_automation.types.StatName
import com.steve1316.uma_android_automation.types.TrackDistance
import com.steve1316.uma_android_automation.types.TrackSurface
import com.steve1316.uma_android_automation.utils.CanonicalScreen
import com.steve1316.uma_android_automation.utils.CustomImageUtils
import com.steve1316.uma_android_automation.utils.FragmentRead
import com.steve1316.uma_android_automation.utils.FragmentStat
import com.steve1316.uma_android_automation.utils.GrandmastersTrainingFragmentAccumulator
import com.steve1316.uma_android_automation.utils.SparkPixelSampler
import com.steve1316.uma_android_automation.utils.StatusBoard
import com.steve1316.uma_android_automation.utils.readGrandmastersTrainingFragments
import org.opencv.core.Point
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Per-turn Grandmasters fragment context consumed by Year 2+ training scoring: the badge read over
 * each training button and how many empty slots remain in the 8-slot fragment tree.
 */
data class GrandmastersFragmentContext(
    val badges: Map<StatName, FragmentRead?>,
    val freeSlots: Int,
)

/**
 * Identifies which branch of `recommendTraining` produced the most recent selection so that
 * callers (and the logs) can distinguish an analysis-driven pick from a fallback pick.
 */
enum class SelectionSource {
    /** Returned the highest-scoring training from `trainingScores` (normal happy path). */
    ANALYSIS,

    /** Analysis rejected everything; `forceSelection=true` picked the highest-scored skipped training. */
    FORCED_FROM_SKIPPED,

    /** Analysis rejected everything and no skipped scores existed; `forceSelection=true` defaulted to first non-blacklisted. */
    FORCED_DEFAULT,

    /** Analysis returned no winner and `forceSelection=false`; first non-blacklisted returned for the caller to handle. */
    UNFORCED_DEFAULT,
}

/**
 * [selectedTraining] is the executed facility (null for a recovery or backout); [turnAdvanced] is true whenever a
 * turn-advancing action ran (training, forced Wit, an energy recovery that moved the turn). They are independent: a
 * recovery advances the turn with a null [selectedTraining].
 */
data class TrainingActionOutcome(
    val selectedTraining: StatName?,
    val turnAdvanced: Boolean,
)

/**
 * Handle the training process, including analysis of options, scoring recommendations, and execution.
 *
 * @property game The [Game] instance for interacting with the game state.
 * @property campaign The [Campaign] instance for accessing campaign-specific data.
 */
class Training(private val game: Game, private val campaign: Campaign) {
    /** Map to store detected training options. */
    internal var trainingMap: MutableMap<StatName, TrainingOption> = mutableMapOf()

    /** Map to store training options that were skipped. */
    internal var skippedTrainingMap: MutableMap<StatName, TrainingOption> = mutableMapOf()

    /** Records which branch of `recommendTraining` produced the most recent selection (analysis vs. fallback). */
    var lastSelectionSource: SelectionSource? = null
        private set

    /** List of training names that are restricted or unavailable. */
    internal var restrictedTrainingNames: MutableSet<StatName> = mutableSetOf()

    /** Set by [recommendTraining] when [goalFloorRest] fires, so [handleTrainingWithOutcome] rests although trainings passed the gate. */
    private var goalFloorRestPending: Boolean = false

    /** True when the most recent [recommendTraining] call overrode the top-scored pick via [goalFloorOverride]. */
    private var lastGoalFloorOverridden: Boolean = false

    /** The day a goal-floor rest did not advance the turn; that day trains the gate-passing pick as before. */
    private var goalFloorRestFailedDay: Int? = null

    /** Set by [recommendTraining] when Grandmasters weak-Wit recovery fires, so [handleTrainingWithOutcome] holds deferred Wisdom and recovers energy. */
    private var gmWeakWitRecoveryPending: Boolean = false

    /** The day a Grandmasters weak-Wit recovery did not advance the turn; that day trains the gate-passing Wit pick instead. */
    private var gmWeakWitRecoveryFailedDay: Int? = null

    /**
     * List of analysis results cached for reuse during the current turn. [processAnalysisResults] filters them per call without
     * changing them, so the Trackblazer irregular pre-screen's read also serves the turn's regular analysis.
     */
    var cachedAnalysisResults: List<TrainingAnalysisResult>? = null
        private set

    /** `ignoreFailureChance` when [cachedAnalysisResults] was written; a cache hit must match it or failure-chance filtering replays inconsistent inputs. */
    private var cachedIgnoreFailureChance: Boolean = false

    /** Whether Speed's first read was over every limit when cached, so a hit replays the same rest decision. */
    private var cachedSpeedOverLimit: Boolean = false

    /** The turn the cached analysis was written on; a hit must match it, or an analysis-then-no-training turn (race day, forced rest)
     * leaks its results across the boundary (turns 74 and 75 once replayed turn 73's). */
    private var cachedAnalysisTurn: Int? = null

    /** The current training scenario name. */
    private val scenario = game.scenario

    /** The current stat prioritization settings. */
    private val statPrioritizationRaw: List<StatName> = SettingsHelper.getStringArraySetting("training", "statPrioritization").mapNotNull { StatName.fromName(it) }

    /** The final stat prioritization list. */
    internal val statPrioritization: List<StatName> = statPrioritizationRaw.ifEmpty { StatName.entries }

    /** The maximum allowed failure chance for training. */
    private val maximumFailureChance: Int = SettingsHelper.getIntSetting("training", "maximumFailureChance")

    /** Whether to skip training for stats at their cap. */
    private val disableTrainingOnMaxedStat: Boolean = SettingsHelper.getBooleanSetting("training", "disableTrainingOnMaxedStat")

    /** List of stats to prioritize for spark events. */
    private val focusOnSparkStatTarget: List<StatName> = SettingsHelper.getStringArraySetting("training", "focusOnSparkStatTarget").mapNotNull { StatName.fromName(it) }

    /** Whether the rainbow training bonus is active. */
    private val enableRainbowTrainingBonus: Boolean = SettingsHelper.getBooleanSetting("training", "enableRainbowTrainingBonus")

    /** Whether to apply an anticipatory rainbow multiplier in Year 2+ when a training has multiple near-max (green/blue) friendship bars. */
    private val enablePrioritizeNearMaxFriendship: Boolean = SettingsHelper.getBooleanSetting("training", "enablePrioritizeNearMaxFriendship", true)

    /** Whether to enable risky training logic. */
    private val enableRiskyTraining: Boolean = SettingsHelper.getBooleanSetting("training", "enableRiskyTraining")

    /** The minimum stat gain required for risky training. */
    private val riskyTrainingMinStatGain: Int = SettingsHelper.getIntSetting("training", "riskyTrainingMinStatGain")

    /** The maximum failure chance allowed for risky training. */
    private val riskyTrainingMaxFailureChance: Int = SettingsHelper.getIntSetting("training", "riskyTrainingMaxFailureChance")

    /** Whether to force Wit training during the Finale. */
    private val trainWitDuringFinale: Boolean = SettingsHelper.getBooleanSetting("training", "trainWitDuringFinale")

    /** Whether to prioritize skill hints. */
    private val enablePrioritizeSkillHints: Boolean = SettingsHelper.getBooleanSetting("training", "enablePrioritizeSkillHints")

    /** Whether to weight training scores by the OCR-detected training level (1-5) of the priority-list stats. */
    internal val enableTrainingLevelWeighting: Boolean = SettingsHelper.getBooleanSetting("training", "enableTrainingLevelWeighting", true)

    /** Cached screen location of the Energy label, used as the anchor for training level OCR. Resolved lazily on first use, reused for the rest of the bot session. */
    private var cachedEnergyLocation: Point? = null

    /** Whether to enable validation of training analysis. */
    private val enableTrainingAnalysisValidation: Boolean = SettingsHelper.getBooleanSetting("training", "enableTrainingAnalysisValidation")

    /** The minimum stat gain required for using a Good-Luck Charm. */
    private val minStatGainForCharm = SettingsHelper.getIntSetting("scenarioOverrides", "trackblazerMinStatGainForCharm", 25)

    /** Map of current stat targets. */
    private var statTargets: Map<StatName, Int> = emptyMap()

    /** Whether to ignore the stat cap when training. */
    private var ignoreStatCap: Boolean = false

    /** Set of stats that have already exceeded their cap buffer. */
    private val statsTrainedOverBuffer: MutableSet<StatName> = mutableSetOf()

    /** List of stat trainings to ignore. */
    internal val blacklist: List<StatName?> = SettingsHelper.getStringArraySetting("training", "trainingBlacklist").map { StatName.fromName(it) }

    /** Configured race strategy for resolving whether an owned recovery skill fits the trainee's running style. */
    private val racingStrategySetting: String = SettingsHelper.getStringSetting("racing", "originalRaceStrategy")

    /** Whether the last analysis left the turn to energy recovery: energy at 0, or Speed over every limit and no facility within its own. */
    var needsEnergyRecovery: Boolean = false

    /** Whether the last [analyzeTrainings] call read, or replayed from the cache, every facility it set out to; false after any early return. */
    var analysisCompleted: Boolean = false
        private set

    /** Whether this is the first training check of the turn. */
    internal var firstTrainingCheck = true

    /**
     * Retrieve the current stat cap for a given stat.
     *
     * @param statName The stat name.
     * @return The current maximum value for the specified stat.
     */
    private fun getCurrentStatCap(statName: StatName): Int {
        return getScenarioStatCap(game.scenario, statName)
    }

    /**
     * Store analysis results for a training during parallel processing.
     *
     * @property name The [StatName] associated with this training.
     * @property latch The [CountDownLatch] used for thread synchronization.
     * @property startTime The system time when the analysis started.
     */
    /** Grand Concert only: reads the Performance Points panel off each facility's analysis frame.
     * Lazy so every other scenario never constructs it. */
    private val gcTrainingReader by lazy { GrandConcertTrainingReader(game) }

    /** Grand Concert only: panel balances read during this turn's analysis; they survive the per-turn cache because a replay is same-turn. */
    private var gcTurnBalances: Map<PerformancePointType, Int?>? = null

    data class TrainingAnalysisResult(val name: StatName, val latch: CountDownLatch, val startTime: Long) {
        /** Map of stat names to their detected gain values. */
        var statGains: Map<StatName, Int> = mapOf()

        /** Map of stat names to their raw row values from OCR. */
        var statGainRowValues: Map<StatName, List<Int>> = emptyMap()

        /** List of stats that required manual correction during analysis. */
        var correctedStats: List<StatName> = emptyList()

        /** Stats whose gains were drawn in gold, so the training takes them past 1200. */
        var goldStatGains: Set<StatName> = emptySet()

        /** The detected failure chance percentage. */
        var failureChance: Int = -1

        /** List of detected relationship bar fill levels. */
        var relationshipBars: ArrayList<CustomImageUtils.BarFillResult> = arrayListOf()

        /** Total number of rainbow trainings detected. */
        var numRainbow: Int = 0

        /** Total number of Spirit Gauges that can currently be filled. */
        var numSpiritGaugesCanFill: Int = 0

        /** Total number of Spirit Gauges that are ready for a Spirit Explosion. */
        var numSpiritGaugesReadyToBurst: Int = 0

        /** Total number of detected skill hints. */
        var numSkillHints: Int = 0

        /** The OCR-detected training level (1-5) for this stat, or null if the feature is disabled or OCR failed. */
        var trainingLevel: Int? = null

        /** Grand Concert only: performance-point type(s) this facility grants, read from its analysis frame's panel annotation; null amount = glyph seen, number unread. */
        var performanceGains: Map<PerformancePointType, Int?> = emptyMap()

        /** Grandmasters only: merged training fragment badge read across tab switches; null when unread or non-GM. */
        var gmFragment: FragmentRead? = null

        /** Grandmasters only: true when a group support card ([IconStatBlockGroup]) is present on this facility. */
        var hasGroupSupport: Boolean = false

        fun toSkippedOption(skipReason: String): TrainingOption =
            TrainingOption(
                name = name,
                statGains = statGains,
                correctedStats = correctedStats,
                failureChance = failureChance,
                relationshipBars = relationshipBars,
                numRainbow = numRainbow,
                numSpiritGaugesCanFill = numSpiritGaugesCanFill,
                numSpiritGaugesReadyToBurst = numSpiritGaugesReadyToBurst,
                numSkillHints = numSkillHints,
                trainingLevel = trainingLevel,
                skipReason = skipReason,
                gmFragment = gmFragment,
                hasGroupSupport = hasGroupSupport,
            )
    }

    /**
     * Store a completed training option with all its analyzed properties.
     *
     * @property name The [StatName] associated with this training.
     * @property statGains Map of stat names to their detected gain values.
     * @property correctedStats List of stats that required manual correction.
     * @property failureChance The detected failure chance percentage.
     * @property relationshipBars List of detected relationship bar fill levels.
     * @property numRainbow Total number of rainbow trainings detected.
     * @property numSpiritGaugesCanFill Total number of fillable Spirit Gauges.
     * @property numSpiritGaugesReadyToBurst Total number of Spirit Gauges ready to burst.
     * @property numSkillHints Total number of detected skill hints.
     * @property skipReason Optional reason if this training was skipped during recommendation.
     */
    data class TrainingOption(
        val name: StatName,
        val statGains: Map<StatName, Int>,
        val correctedStats: List<StatName> = emptyList(),
        val failureChance: Int,
        val relationshipBars: ArrayList<CustomImageUtils.BarFillResult>,
        val numRainbow: Int,
        val numSpiritGaugesCanFill: Int = 0,
        val numSpiritGaugesReadyToBurst: Int = 0,
        val numSkillHints: Int = 0,
        val trainingLevel: Int? = null,
        val skipReason: String? = null,
        val performanceGains: Map<PerformancePointType, Int?> = emptyMap(),
        val gmFragment: FragmentRead? = null,
        val hasGroupSupport: Boolean = false,
    ) {
        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (javaClass != other?.javaClass) return false

            other as TrainingOption

            if (failureChance != other.failureChance) return false
            if (name != other.name) return false
            if (statGains != other.statGains) return false
            if (correctedStats != other.correctedStats) return false
            if (relationshipBars != other.relationshipBars) return false
            if (numRainbow != other.numRainbow) return false
            if (numSpiritGaugesCanFill != other.numSpiritGaugesCanFill) return false
            if (numSpiritGaugesReadyToBurst != other.numSpiritGaugesReadyToBurst) return false
            if (numSkillHints != other.numSkillHints) return false
            if (trainingLevel != other.trainingLevel) return false
            if (skipReason != other.skipReason) return false
            if (performanceGains != other.performanceGains) return false
            if (gmFragment != other.gmFragment) return false
            if (hasGroupSupport != other.hasGroupSupport) return false

            return true
        }

        override fun hashCode(): Int {
            var result = failureChance
            result = 31 * result + name.hashCode()
            result = 31 * result + statGains.entries.hashCode()
            result = 31 * result + correctedStats.hashCode()
            result = 31 * result + relationshipBars.hashCode()
            result = 31 * result + numRainbow
            result = 31 * result + numSpiritGaugesCanFill
            result = 31 * result + numSpiritGaugesReadyToBurst
            result = 31 * result + numSkillHints
            result = 31 * result + (trainingLevel ?: 0)
            result = 31 * result + (skipReason?.hashCode() ?: 0)
            result = 31 * result + performanceGains.entries.hashCode()
            result = 31 * result + (gmFragment?.hashCode() ?: 0)
            result = 31 * result + hasGroupSupport.hashCode()
            return result
        }
    }

    /**
     * Store configuration for training scoring calculations.
     *
     * @property currentStats Map of current character stats.
     * @property statPrioritization Ordered list of stat priorities.
     * @property statTargets Map of target values for each stat.
     * @property currentDate The current in-game date.
     * @property scenario The current training scenario name.
     * @property enableRainbowTrainingBonus Whether the rainbow training bonus is active.
     * @property focusOnSparkStatTarget List of stats to prioritize for spark events.
     * @property blacklist List of stat trainings to ignore.
     * @property disableTrainingOnMaxedStat Whether to skip training for stats at their cap.
     * @property trainingOptions List of all analyzed training options.
     * @property skillHintsPerLocation Map of detected skill hints for each training.
     * @property enablePrioritizeNearMaxFriendship Whether to apply an anticipatory rainbow multiplier in Year 2+ when a training has multiple near-max (green/blue) friendship bars.
     * @property statsTrainedOverBuffer Set of stats that have already exceeded their cap buffer.
     */
    data class TrainingConfig(
        // Global configuration.
        val currentStats: Map<StatName, Int>,
        val statPrioritization: List<StatName>,
        val statTargets: Map<StatName, Int>,
        val currentDate: GameDate,
        val scenario: String,
        val enableRainbowTrainingBonus: Boolean,
        val focusOnSparkStatTarget: List<StatName>,
        val blacklist: List<StatName?> = emptyList(),
        val disableTrainingOnMaxedStat: Boolean = false,
        val trainingOptions: List<TrainingOption>,
        val skillHintsPerLocation: Map<StatName, Int> = StatName.entries.associateWith { 0 },
        val enableTrainingLevelWeighting: Boolean = false,
        val enablePrioritizeNearMaxFriendship: Boolean = true,
        val statsTrainedOverBuffer: Set<StatName> = emptySet(),
        val grandConcertPoints: GrandConcertPointContext? = null,
        val longGoalStaminaFloor: LongGoalStaminaFloor? = null,
        val grandmastersFragments: GrandmastersFragmentContext? = null,
        val grandmastersContext: GrandmastersPolicyContext? = null,
    ) {
        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (javaClass != other?.javaClass) return false

            other as TrainingConfig

            if (currentStats != other.currentStats) return false
            if (statPrioritization != other.statPrioritization) return false
            if (statTargets != other.statTargets) return false
            if (currentDate != other.currentDate) return false
            if (scenario != other.scenario) return false
            if (enableRainbowTrainingBonus != other.enableRainbowTrainingBonus) return false
            if (focusOnSparkStatTarget != other.focusOnSparkStatTarget) return false
            if (blacklist != other.blacklist) return false
            if (disableTrainingOnMaxedStat != other.disableTrainingOnMaxedStat) return false
            if (trainingOptions != other.trainingOptions) return false
            if (skillHintsPerLocation != other.skillHintsPerLocation) return false
            if (enableTrainingLevelWeighting != other.enableTrainingLevelWeighting) return false
            if (enablePrioritizeNearMaxFriendship != other.enablePrioritizeNearMaxFriendship) return false
            if (statsTrainedOverBuffer != other.statsTrainedOverBuffer) return false
            if (grandConcertPoints != other.grandConcertPoints) return false
            if (longGoalStaminaFloor != other.longGoalStaminaFloor) return false
            if (grandmastersFragments != other.grandmastersFragments) return false
            if (grandmastersContext != other.grandmastersContext) return false

            return true
        }

        override fun hashCode(): Int {
            var result = currentStats.hashCode()
            result = 31 * result + statPrioritization.hashCode()
            result = 31 * result + statTargets.hashCode()
            result = 31 * result + currentDate.hashCode()
            result = 31 * result + scenario.hashCode()
            result = 31 * result + enableRainbowTrainingBonus.hashCode()
            result = 31 * result + focusOnSparkStatTarget.hashCode()
            result = 31 * result + blacklist.hashCode()
            result = 31 * result + disableTrainingOnMaxedStat.hashCode()
            result = 31 * result + trainingOptions.hashCode()
            result = 31 * result + skillHintsPerLocation.hashCode()
            result = 31 * result + enableTrainingLevelWeighting.hashCode()
            result = 31 * result + enablePrioritizeNearMaxFriendship.hashCode()
            result = 31 * result + statsTrainedOverBuffer.hashCode()
            result = 31 * result + (grandConcertPoints?.hashCode() ?: 0)
            result = 31 * result + (longGoalStaminaFloor?.hashCode() ?: 0)
            result = 31 * result + (grandmastersFragments?.hashCode() ?: 0)
            result = 31 * result + (grandmastersContext?.hashCode() ?: 0)
            return result
        }
    }

    companion object {
        /** The logging tag for this class. */
        private val TAG: String = "[${MainActivity.loggerTag}]Training"

        /** Skip reason for a training whose failure chance could not be read. */
        const val SKIP_UNREADABLE_FAILURE_CHANCE = "unreadable failure chance"

        /** Skip reason for a training over its failure chance limit; the risky-training limit appends " (risky)". */
        const val SKIP_HIGH_FAILURE_CHANCE = "high failure chance"

        /**
         * Estimated failure chance at the given energy: non-Wit facilities follow ~2% per energy point below 50 and 0% at
         * or above it; Wit has a flatter curve. A read deviating by more than the caller's tolerance is in practice an
         * OCR misread.
         */
        fun estimateFailureChanceFromEnergy(currentEnergy: Int, statName: StatName? = null): Int {
            val energy = currentEnergy.coerceIn(0, 100)
            val estimated =
                if (statName == StatName.WIT) {
                    (161.4 * 0.9793.pow(energy.toDouble()) - 81.4).toInt()
                } else {
                    if (energy >= 50) 0 else (50 - energy) * 2
                }
            return estimated.coerceIn(0, 100)
        }

        /**
         * Cross-validates failure chances and returns corrected values. Failure chances are
         * monotonically non-decreasing in facility order - Speed <= Stamina <= Power <= Guts, with Wit
         * apart since it naturally reads lower.
         *
         * First, any facility (including Wit) whose read sits far ABOVE the energy-based estimate is
         * clamped down to the estimate - that catches a gross misread such as 99% at full energy, which
         * otherwise strands the bot in energy recovery on a full-energy turn. Then any facility reading
         * suspiciously below its successor is checked against the energy curve and corrected if it
         * deviates heavily; a modest dip within tolerance is a genuine support-card effect and is kept.
         * The tolerance also absorbs ordinary negative-status effects, so a genuinely raised chance from
         * a condition is not clobbered.
         *
         * @param failureChances List of ([StatName], failureChance) pairs with valid (>= 0) values.
         * @param currentEnergy The trainee's current energy level.
         * @param suspiciousJumpThreshold Minimum difference to the successor to consider suspicious.
         * @param outlierTolerance Maximum deviation from the energy estimate before a correction applies.
         * @return Map of [StatName] to corrected failure chance.
         */
        fun crossValidateFailureChances(
            failureChances: List<Pair<StatName, Int>>,
            currentEnergy: Int,
            suspiciousJumpThreshold: Int = 20,
            outlierTolerance: Int = 30,
        ): Map<StatName, Int> {
            val clamped =
                failureChances.map { (name, chance) ->
                    val estimate = estimateFailureChanceFromEnergy(currentEnergy, name)
                    name to if (chance - estimate > outlierTolerance) estimate else chance
                }

            // Wit is excluded from the monotonicity walk as it naturally has a lower failure chance.
            val witEntry = clamped.filter { it.first == StatName.WIT }
            val withoutWit = clamped.filter { it.first != StatName.WIT }

            if (withoutWit.size < 2) return clamped.toMap()

            val sorted = withoutWit.sortedBy { it.first.ordinal }.toMutableList()

            for (i in sorted.size - 2 downTo 0) {
                val (currentName, currentChance) = sorted[i]
                val (_, nextChance) = sorted[i + 1]

                if (nextChance - currentChance > suspiciousJumpThreshold) {
                    val expectedChance = estimateFailureChanceFromEnergy(currentEnergy, currentName)
                    if (kotlin.math.abs(currentChance - expectedChance) > outlierTolerance) {
                        sorted[i] = currentName to expectedChance
                    }
                }
            }

            return (sorted + witEntry).toMap()
        }

        /**
         * Whether a training is admissible as a Trackblazer irregular-training hijack (skip a voluntary race to train).
         * Pure for unit tests. Paths:
         *  - C1: main-stat gain >= the phase-curved baseline threshold.
         *  - C2: main-stat gain >= baseline-5 AND strong secondary value (rainbow, skill hint, bond bar building toward a
         *    rainbow, Akikawa bond, or a large side-stat carry).
         *  - C3: critical-stat rescue: a below-floor Stamina/Power the training meaningfully raises.
         * Returns a short admission reason, or null.
         */
        fun admitIrregularTraining(
            name: StatName,
            statGains: Map<StatName, Int>,
            relationshipBars: List<CustomImageUtils.BarFillResult>,
            numRainbow: Int,
            numSkillHints: Int,
            baseline: Int,
            year: DateYear,
            day: Int,
            currentMainStat: Int,
        ): String? {
            val mainGain = statGains[name] ?: 0
            // Phase-curved threshold: lower early-Classic (favour bond building), higher into Senior (favour racing).
            // Offsets are applied here so they can dip below the slider's min-20 clamp.
            val tBase =
                when {
                    year == DateYear.CLASSIC && day < 43 -> baseline - 3
                    year == DateYear.CLASSIC -> baseline
                    year == DateYear.SENIOR && day < 67 -> baseline + 3
                    year == DateYear.SENIOR -> baseline + 5
                    else -> baseline
                }

            val sideGains = statGains.filterKeys { it != name }.values
            val sideSum = sideGains.sum()
            val sideMax = sideGains.maxOrNull() ?: 0
            // Bar colors (see calculateRelationshipScore): blue = furthest from rainbow, green = nearly there, orange = rainbow.
            // A bond worth building is a blue/green bar with headroom (<80%).
            val buildableBond = relationshipBars.any { (it.dominantColor == "blue" || it.dominantColor == "green") && it.fillPercent < 80.0 }
            val akikawaBond = relationshipBars.any { it.isTrainerSupport && it.trainerName == "Yayoi Akikawa" }
            val strongSecondary = numRainbow >= 1 || numSkillHints >= 1 || buildableBond || akikawaBond || sideSum >= 25 || sideMax >= 15

            val criticalFloor =
                when (name) {
                    StatName.STAMINA, StatName.POWER -> 600
                    else -> 0
                }
            val criticalRescue = criticalFloor > 0 && currentMainStat < criticalFloor && mainGain >= 12

            return when {
                mainGain >= tBase -> "C1 strong gain ($mainGain >= $tBase)"
                mainGain >= tBase - 5 && strongSecondary -> "C2 gain + secondary value ($mainGain >= ${tBase - 5}, secondary)"
                criticalRescue -> "C3 critical-stat rescue ($name=$currentMainStat < $criticalFloor, gain=$mainGain)"
                else -> null
            }
        }

        /**
         * Retrieve the scenario-specific cap for a given stat.
         *
         * Base caps per the July 2026 rebalance (URA 1400 across the board; Unity Cup 1300 with Wit
         * 1800; Trackblazer keeps 1200 except Stamina 1900 and Wit 1500). These are the BASE caps:
         * inherited blue-spark bonuses raise the in-game cap a further +4/+9/+16 per star, so OCR
         * plausibility checks need headroom above these values.
         *
         * @param scenario The current training scenario.
         * @param statName The stat name.
         * @return The maximum base value for the specified stat.
         */
        fun getScenarioStatCap(scenario: String, statName: StatName): Int {
            return when {
                scenario.startsWith("URA") -> 1400
                scenario == "Unity Cup" -> if (statName == StatName.WIT) 1800 else 1300
                scenario == "Trackblazer" ->
                    when (statName) {
                        StatName.STAMINA -> 1900
                        StatName.WIT -> 1500
                        else -> 1200
                    }
                // BASE caps from the Trainee Select and career-screen denominators; blue inheritance sparks raise them per career
                // (1641 Speed seen), so the OCR rejection guard must not treat higher values as a misread.
                GrandConcertScenario.matches(scenario) ->
                    when (statName) {
                        StatName.SPEED -> 1600
                        StatName.GUTS -> 1500
                        else -> 1300
                    }
                GrandmastersScenario.matches(scenario) -> GrandmastersScenario.baseStatCap(statName)
                else -> 1200
            }
        }

        /**
         * Retrieve the current stat cap based on the provided configuration.
         *
         * @param statName The stat name.
         * @param config The current [TrainingConfig].
         * @return The current maximum value for the specified stat.
         */
        fun getCurrentStatCap(statName: StatName, config: TrainingConfig): Int {
            return getScenarioStatCap(config.scenario, statName)
        }

        /**
         * Max cap raise from inherited blue sparks: +4/+9/+16 per 1/2/3-star spark, up to six sparks (96 at the extreme).
         * A trainee's personal cap is underivable (borrowed parents are invisible), so cap consumers allow this headroom
         * above the base cap.
         */
        const val SPARK_CAP_HEADROOM = 96

        /** Grand Concert point bias: multiplier added per effective point a previewed gain contributes toward the target song's
         * deficit. 0.04 x a typical 15 points = +60% at the [GC_POINT_BOOST_MAX] ceiling, below a real rainbow's 2.0x so point
         * steering re-ranks near-peers without overruling big signals. */
        const val GC_POINT_BOOST_PER_POINT = 0.04

        const val GC_POINT_BOOST_MAX = 0.6

        /** Assumed contribution for a gain whose glyph was detected but whose number failed OCR (mid-band of the observed ~8-25). */
        const val GC_ASSUMED_GAIN_WHEN_UNREAD = 12

        /** Raised boost ceiling for a cycle behind its floor and within [GC_CONCERT_NEAR_TURNS] of the concert; 0.8 keeps the multiplier at 1.8x, below a real rainbow's 2.0x. */
        const val GC_POINT_BOOST_MAX_URGENT = 0.8

        /** Concert-proximity windows: the boost is amplified within [GC_CONCERT_NEAR_TURNS] and more so within [GC_CONCERT_URGENT_TURNS]; both are below the default test proximity (7 turns). */
        const val GC_CONCERT_NEAR_TURNS = 4
        const val GC_CONCERT_URGENT_TURNS = 2

        /** Boost amplifiers for the near and urgent windows, applied before the ceiling clamp so they never uncap it. */
        const val GC_PROXIMITY_MULTIPLIER_NEAR = 1.25
        const val GC_PROXIMITY_MULTIPLIER_URGENT = 1.5

        /** Grandmasters extra-fragment tie-breaker weight per extra fragment (x2 badge with 2+ free slots -> 1.10x). */
        const val GM_EXTRA_FRAGMENT_WEIGHT = 0.10

        /** Race calculations value stat points past 1200 at half weight. */
        private const val SOFT_CAP_STAT_VALUE = 1200

        /** Value of a stat gain under the 1200 soft cap: the part above 1200 counts at half weight in race calculations. An unknown current stat (absent or the -1 OCR-miss sentinel) never triggers the discount. */
        fun softCapAdjustedGain(currentStat: Int, statGain: Int): Double {
            if (statGain <= 0) return 0.0
            val fullPortion = (SOFT_CAP_STAT_VALUE - currentStat).coerceIn(0, statGain)
            return fullPortion + (statGain - fullPortion) * 0.5
        }

        /** Corrects gains a misread would explain, updating [result]'s gains and corrected stats in place. [statCap] gives a stat's current cap. */
        fun applyContextualStatGainBoost(
            result: TrainingAnalysisResult,
            scenario: String,
            allStats: Map<StatName, Int>,
            statCap: (StatName) -> Int,
        ) {
            val currentStat = allStats[result.name] ?: 0
            val effectiveStatCap = statCap(result.name) - 20

            // Helper: a stat gain is "at cap" if currentValue + gain >= the stat's cap,
            // meaning the low OCR value is expected (not an OCR error).
            fun isAtCap(statName: StatName, gain: Int): Boolean {
                val current = allStats[statName] ?: 0
                val cap = statCap(statName)
                return current + gain >= cap
            }

            val newStatGains = result.statGains.toMutableMap()
            val sideEffectStats = newStatGains.keys.filter { it != result.name }
            val maxSideEffectGain = sideEffectStats.maxOfOrNull { newStatGains[it] ?: 0 } ?: 0
            val mainStatGain = newStatGains[result.name] ?: 0

            var boosted = false

            // Expected side effects mapping.
            val affectedStatsMap =
                mapOf(
                    StatName.SPEED to listOf(StatName.POWER),
                    StatName.STAMINA to listOf(StatName.GUTS),
                    StatName.POWER to listOf(StatName.STAMINA),
                    StatName.GUTS to listOf(StatName.SPEED, StatName.POWER),
                    StatName.WIT to listOf(StatName.SPEED),
                )
            val expectedSideEffects = affectedStatsMap[result.name] ?: emptyList()

            // A main gain of 0 beside side gains was not read. It is estimated from the largest expected side gain by the scenario's lowest ratio,
            // so it stays at or below the game's base gain.
            val largestExpectedSide = expectedSideEffects.maxOfOrNull { newStatGains[it] ?: 0 }?.takeIf { it > 0 } ?: maxSideEffectGain
            val estimatedMainGain = maxOf((largestExpectedSide * lowestGainRatio(scenario, result.name)).roundToInt(), maxSideEffectGain + 1)

            // If the expected side effect stat gains were zeroes, boost them to half of the main stat gain.
            // Skip if the side effect stat is at cap since a zero gain is expected.
            val boostedMainStatGain = newStatGains[result.name] ?: 0
            for (statName in expectedSideEffects) {
                if ((newStatGains[statName] ?: 0) == 0 && boostedMainStatGain > 0 && !isAtCap(statName, 0)) {
                    newStatGains[statName] = boostedMainStatGain / 2

                    val newCorrectedStats = result.correctedStats.toMutableList()
                    if (!newCorrectedStats.contains(statName)) {
                        newCorrectedStats.add(statName)
                        result.correctedStats = newCorrectedStats
                    }

                    MessageLog.d(
                        TAG,
                        "[DEBUG] applyContextualStatGainBoost:: Artificially increased $statName side-effect stat gain to ${newStatGains[statName]} because it was 0 due to possible OCR failure. Based on half of boosted ${result.name} = $boostedMainStatGain.",
                    )
                    boosted = true
                }
            }

            // Below the stat's cap a training always raises its own stat, so a main gain of 0 with side effects showing means the digits were not
            // read. Say so: the estimate is a guess, not a reading.
            if (mainStatGain == 0 && maxSideEffectGain > 0 && currentStat < effectiveStatCap) {
                val newMainGain = estimatedMainGain
                newStatGains[result.name] = newMainGain

                val newCorrectedStats = result.correctedStats.toMutableList()
                if (!newCorrectedStats.contains(result.name)) {
                    newCorrectedStats.add(result.name)
                    result.correctedStats = newCorrectedStats
                }

                val unreadReason = if (result.name in result.goldStatGains) "its gold gain digits could not be read" else "its gain digits could not be read"
                MessageLog.w(
                    TAG,
                    "[TRAINING] ${result.name} training: $unreadReason, so its ${result.name} gain is estimated at $newMainGain (side effects up to $maxSideEffectGain, current stat $currentStat).",
                )
                boosted = true
            }

            if (boosted) {
                result.statGains = newStatGains
            }
        }

        /**
         * Lowest main gain over largest expected side gain at any training level (master.mdb single_mode_training_effect): the level 1 main
         * over the level 5 (summer) side. Levels 2 to 4 are not stored; gains do not fall as a level rises.
         */
        private fun lowestGainRatio(scenario: String, training: StatName): Double {
            val (main, side) =
                when (scenario) {
                    "Unity Cup" ->
                        when (training) {
                            StatName.SPEED -> 8 to 6
                            StatName.STAMINA -> 8 to 8
                            StatName.POWER -> 9 to 6
                            StatName.GUTS -> 6 to 4
                            StatName.WIT -> 6 to 4
                        }
                    GrandConcertScenario.KEY ->
                        when (training) {
                            StatName.SPEED -> 8 to 6
                            StatName.STAMINA -> 8 to 8
                            StatName.POWER -> 9 to 6
                            StatName.GUTS -> 7 to 3
                            StatName.WIT -> 6 to 4
                        }
                    "Trackblazer" ->
                        when (training) {
                            StatName.SPEED -> 8 to 6
                            StatName.STAMINA -> 7 to 5
                            StatName.POWER -> 6 to 6
                            StatName.GUTS -> 6 to 4
                            StatName.WIT -> 6 to 4
                        }
                    else ->
                        when (training) {
                            StatName.SPEED -> 11 to 8
                            StatName.STAMINA -> 10 to 8
                            StatName.POWER -> 9 to 8
                            StatName.GUTS -> 8 to 6
                            StatName.WIT -> 10 to 4
                        }
                }
            return main.toDouble() / side
        }

        /** Stats gained per finale race win, per stat. Slightly above the actual +10 to account for misc event/card gains. */
        private const val FINALE_RACE_STAT_BONUS = 15

        /**
         * Stats gained per stat from the single Grandmasters finale race on turn 78 plus scenario wrap-up
         * events. Measured T77 -> final gains on uncapped stats are +57..+80, so reserving 45 prevents
         * T73-T77 training clicks from wasting turns into the 1300 Wit / 1500 Speed caps.
         */
        private const val GRANDMASTERS_FINALE_RACE_STAT_BONUS = 45

        /** Bonding-phase tiebreaker: Wit costs no energy and Guts the most, so on an equal bond score prefer Wit. Held below 0.5, the smallest gap between distinct bar sums, so it can only break a tie. */
        private const val BONDING_ENERGY_TIEBREAK = 0.2

        /**
         * Calculate the number of remaining finale races based on the current turn and scenario.
         *
         * Standard finale races occur on turns 73, 74, and 75 (3 races before turn 73).
         * Grandmasters has 5 training turns (73-77) followed by a single finale race on turn 78.
         *
         * @param currentDay The current turn number.
         * @param scenario The active scenario name (defaults to standard 3-race finale).
         * @return The number of remaining finale races.
         */
        fun getRemainingFinaleRaces(currentDay: Int, scenario: String = ""): Int {
            if (GrandmastersScenario.matches(scenario)) {
                return if (currentDay <= 77) 1 else 0
            }
            return (75 - maxOf(currentDay, 72)).coerceAtLeast(0)
        }

        /**
         * Calculate the expected total stat bonus from remaining finale race wins.
         *
         * @param currentDay The current turn number.
         * @param scenario The active scenario name (defaults to standard 3-race finale).
         * @return The expected stat gain per stat from remaining finale races.
         */
        fun getFinaleStatBonus(currentDay: Int, scenario: String = ""): Int {
            val perRaceBonus =
                if (GrandmastersScenario.matches(scenario)) {
                    GRANDMASTERS_FINALE_RACE_STAT_BONUS
                } else {
                    FINALE_RACE_STAT_BONUS
                }
            return getRemainingFinaleRaces(currentDay, scenario) * perRaceBonus
        }

        /**
         * Effective stat cap before over-buffer gating. Grandmasters already accounts for its single
         * turn-78 finale and wrap-up gains via [GRANDMASTERS_FINALE_RACE_STAT_BONUS] (+45), so it
         * omits the legacy 100-point buffer; all other scenarios keep `statCap - 100 - finaleBonus`.
         */
        internal fun effectiveStatCapFor(statCap: Int, finaleBonus: Int, scenario: String): Int =
            if (GrandmastersScenario.matches(scenario)) {
                statCap - finaleBonus
            } else {
                statCap - 100 - finaleBonus
            }

        /**
         * Last training turn of the scenario: turn 77 in Grandmasters (turns 73-77 are the 5-turn
         * GM phase before turn 78's GM finale race), turn 75 in all other scenarios.
         */
        internal fun finalTrainingTurnForScenario(scenario: String): Int =
            if (GrandmastersScenario.matches(scenario)) 77 else 75

        /** Whether empty-map training should force Wit instead of recovering energy during the finale. */
        internal fun shouldForceFinaleWitTraining(
            scenario: String,
            day: Int,
            trainWitDuringFinale: Boolean,
        ): Boolean = (trainWitDuringFinale && day > 72) || day == finalTrainingTurnForScenario(scenario)

        /**
         * Executes a training click (regular or forced Finale Wit), running [onClicked] and returning
         * true only when [clickButton] actually dispatched the tap gesture.
         */
        internal fun executeTrainingClick(
            clickButton: () -> Boolean,
            onClicked: () -> Unit,
            onFailed: () -> Unit = {},
        ): Boolean {
            if (!clickButton()) {
                onFailed()
                return false
            }
            onClicked()
            return true
        }

        /**
         * Interrupts and joins any spawned training-analysis worker threads during teardown/abort,
         * preserving the calling thread's interrupted status so workers never outlive a stopped scan.
         */
        internal fun joinAnalysisWorkers(
            workers: List<Thread>,
            interruptWorkers: Boolean = false,
            timeoutPerWorkerMs: Long = 2_000L,
        ) {
            if (workers.isEmpty()) return
            if (interruptWorkers) {
                workers.forEach { if (it.isAlive) it.interrupt() }
            }
            var interrupted = Thread.interrupted()
            try {
                for (worker in workers) {
                    if (!worker.isAlive) continue
                    val deadline = System.currentTimeMillis() + timeoutPerWorkerMs
                    while (worker.isAlive) {
                        val remaining = deadline - System.currentTimeMillis()
                        if (remaining <= 0L) break
                        try {
                            worker.join(remaining)
                        } catch (_: InterruptedException) {
                            interrupted = true
                        }
                    }
                }
            } finally {
                if (interrupted) Thread.currentThread().interrupt()
            }
        }

        /**
         * Returns false for purchase/age-check dialogs or an unreadable visible dialog banner so the
         * training warning OK path can never confirm an unrelated Carat/purchase prompt.
         */
        internal fun isSafeTrainingWarningDialogTitle(title: String?, bannerVisible: Boolean = true): Boolean {
            if (bannerVisible && title == null) return false
            return title == null || (!title.contains("Purchase", ignoreCase = true) && !title.contains("Age", ignoreCase = true))
        }

        /**
         * Looks up the analyzed training for rainbow over-buffer allowance tracking, checking the
         * live [trainingMap], [skippedTrainingMap], and [lastSnapshot] preserved across a post-item
         * [clearAnalysisCache].
         */
        internal fun lookupTrainingForAllowance(
            selected: StatName,
            trainingMap: Map<StatName, TrainingOption>,
            skippedTrainingMap: Map<StatName, TrainingOption>,
            lastSnapshot: Map<StatName, TrainingOption>,
        ): TrainingOption? = trainingMap[selected] ?: skippedTrainingMap[selected] ?: lastSnapshot[selected]

        /**
         * Executes a training click and dismisses any scheduled-race warning OK popup before
         * committing turn-consumption side effects. If a warning OK is visible and its click is
         * rejected or the warning remains open, invokes [onFailed] and returns false without committing.
         */
        internal fun executeTrainingWithWarningDismissal(
            clickButton: () -> Boolean,
            waitForWarningDialog: () -> Unit,
            checkStopBeforeWarning: () -> Unit,
            warningOkVisible: () -> Boolean,
            clickWarningOk: () -> Boolean,
            waitForLoading: () -> Unit,
            onCommitted: () -> Unit,
            onFailed: (warningOkFailed: Boolean) -> Unit = {},
            waitAfterWarningOk: () -> Unit = {},
            isWarningStillOpen: () -> Boolean = { false },
            isSafeWarningDialog: () -> Boolean = { true },
        ): Boolean {
            if (!clickButton()) {
                onFailed(false)
                return false
            }
            waitForWarningDialog()
            checkStopBeforeWarning()
            if (warningOkVisible()) {
                if (!isSafeWarningDialog() || !clickWarningOk()) {
                    onFailed(true)
                    return false
                }
                waitAfterWarningOk()
                checkStopBeforeWarning()
                if (isWarningStillOpen()) {
                    onFailed(true)
                    return false
                }
            }
            waitForLoading()
            onCommitted()
            return true
        }

        internal fun forcedFinaleWitButton(scenario: String): ComponentInterface =
            trainingButtonsFor(GrandConcertScenario.matches(scenario))[StatName.WIT]!!

        /**
         * Consumes the one-time rainbow over-buffer stat allowance for [trainingSelected] only once the
         * training click has succeeded.
         */
        internal fun commitOverBufferRainbowAllowance(
            trainingSelected: StatName,
            numRainbow: Int,
            currentStat: Int,
            statGain: Int,
            effectiveStatCap: Int,
            statsTrainedOverBuffer: MutableSet<StatName>,
        ): Boolean {
            if (numRainbow <= 0) return false
            val potentialStat = currentStat + statGain
            if ((currentStat >= effectiveStatCap || potentialStat >= effectiveStatCap) && trainingSelected !in statsTrainedOverBuffer) {
                statsTrainedOverBuffer.add(trainingSelected)
                return true
            }
            return false
        }

        /**
         * Commits [trainingSelected] and runs [onExecuted] only when [execute] succeeds, so a failed
         * facility click never reports a selected training or emits post-selection telemetry.
         */
        internal fun finalizeTrainingExecution(
            trainingSelected: StatName?,
            execute: () -> Boolean,
            onExecuted: (StatName) -> Unit,
        ): TrainingActionOutcome {
            val executed = execute()
            if (executed && trainingSelected != null) {
                onExecuted(trainingSelected)
                return TrainingActionOutcome(selectedTraining = trainingSelected, turnAdvanced = true)
            }
            return TrainingActionOutcome(selectedTraining = null, turnAdvanced = false)
        }

        /**
         * Score the training option based on friendship bar progress.
         *
         * This method prefers training options with the least relationship progress, specifically focusing on blue bars.
         *
         * @param training The [TrainingOption] to score.
         * @return A score representing the relationship-building value.
         */
        fun scoreFriendshipTraining(training: TrainingOption, scenario: String = ""): Double {
            // Ignore the blacklist in favor of making sure we build up the relationship bars as fast as possible.
            MessageLog.v(TAG, "\n[TRAINING] Starting process to score ${training.name} Training with a focus on building relationship bars.")

            val barResults = training.relationshipBars
            if (barResults.isEmpty()) return Double.NEGATIVE_INFINITY

            var score = 0.0
            for (bar in barResults) {
                val contribution =
                    when (bar.dominantColor) {
                        "orange" -> 0.0
                        "green" -> 1.0
                        "blue" -> 2.5
                        else -> 0.0
                    }
                // Mirror calculateRelationshipScore's trainer-support weighting; without it the Akikawa 1.25x / trainer 1.15x bonuses were inert during the Junior bonding phase.
                val trainerSupportBonus = if (bar.isTrainerSupport) 1.15 else 1.0
                val akikawaBondingBonus =
                    if (scenario == "Trackblazer" && bar.isTrainerSupport && bar.trainerName == "Yayoi Akikawa") 1.25 else 1.0
                score += contribution * trainerSupportBonus * akikawaBondingBonus
            }

            score +=
                when (training.name) {
                    StatName.WIT -> BONDING_ENERGY_TIEBREAK
                    StatName.GUTS -> -BONDING_ENERGY_TIEBREAK
                    else -> 0.0
                }

            val scoreString: String = String.format("%.2f", score)
            MessageLog.i(TAG, "[TRAINING] ${training.name} Training has a score of $scoreString with a focus on building ${barResults.size} relationship bars.")
            return score
        }

        /**
         * Score training options for the Unity Cup scenario based on a redirected priority system.
         *
         * The priority order is as follows:
         * 1. Stat Efficiency: Raw stat gains toward targets.
         * 2. Spirit Explosion: Trainings with gauges ready to burst.
         * 3. Gauge Filling: Trainings that can fill Spirit Explosion gauges.
         * 4. Relationship: Relationship building.
         *
         * @param config The [TrainingConfig] containing global scoring inputs.
         * @param training The [TrainingOption] to score.
         * @return A score representing the Unity Cup training value.
         */
        fun scoreUnityCupTraining(config: TrainingConfig, training: TrainingOption): Double {
            MessageLog.v(TAG, "\n[TRAINING] Starting process to score ${training.name} Training for Unity Cup with redirected priority: Stats > Burst > Filling.")

            // 1. Primary Priority: Stat Efficiency.
            var score = calculateStatEfficiencyScore(config, training)
            MessageLog.i(TAG, "[TRAINING] [${training.name}] Base stat efficiency score: ${String.format("%.2f", score)}")

            // 2. Second Priority: Trainings with Spirit Explosion Gauges ready to burst.
            if (training.numSpiritGaugesReadyToBurst > 0) {
                // We give a significant bonus for bursting, but not so much that it always overrides huge stat gains elsewhere.
                val burstBonus = 800.0 + (training.numSpiritGaugesReadyToBurst * 400.0)
                score += burstBonus
                MessageLog.i(TAG, "[TRAINING] [${training.name}] Adding burst bonus for ${training.numSpiritGaugesReadyToBurst} gauge(s): $burstBonus")

                // Facility preference bonuses for bursting.
                when (training.name) {
                    StatName.SPEED -> {
                        score += 200.0
                    }

                    // Best for increased speed stat gains.
                    StatName.WIT -> {
                        score += 200.0
                    }

                    // Best for energy recovery and slightly increased speed stat gain.
                    StatName.STAMINA, StatName.POWER -> {
                        val currentStat = config.currentStats[training.name] ?: 0
                        val targetStat = config.statTargets[training.name] ?: 600
                        // Can be exploded if lacking stats.
                        if (currentStat < targetStat * 0.8) {
                            score += 150.0
                        }
                    }

                    StatName.GUTS -> {
                        // Guts is not ideal, but can be worth it if building up gauges to max them out for bursting.
                        if (training.numSpiritGaugesCanFill >= 2) {
                            score += 100.0 // Building up multiple gauges to allow for bursting.
                        } else {
                            score -= 50.0 // Not ideal without building up multiple gauges.
                        }
                    }
                }
            }

            // 3. Third Priority: Trainings that can fill Spirit Explosion Gauges (not at 100% yet).
            if (training.numSpiritGaugesCanFill > 0) {
                // Score increases with number of gauges that can be filled.
                // Each gauge fills by 25% per training execution.
                val fillBonus = 300.0 + (training.numSpiritGaugesCanFill * 100.0)
                score += fillBonus
                MessageLog.i(TAG, "[TRAINING] [${training.name}] Training can fill ${training.numSpiritGaugesCanFill} Spirit Explosion Gauge(s). Adding fill bonus: $fillBonus")

                // Early game: If gauges can be filled for deprioritized stat trainings, ignore stat prioritization.
                if (config.currentDate.year == DateYear.JUNIOR) {
                    score += 200.0
                    MessageLog.i(TAG, "[TRAINING] [${training.name}] Early game bonus for gauge filling.")
                }
            }

            // 4. Fourth Priority: Relationship bars.
            if (training.relationshipBars.isNotEmpty()) {
                val relationshipScore = calculateRelationshipScore(config, training)
                val scaledRelationshipScore = relationshipScore * 1.5 // Scaled to be a significant bonus but below bursting.
                score += scaledRelationshipScore
                MessageLog.i(TAG, "[TRAINING] [${training.name}] Adding relationship bonus: ${String.format("%.2f", scaledRelationshipScore)}.")
            }

            // Rainbow Training Bonus synergy.
            if (training.numRainbow > 0 && config.currentDate.year > DateYear.JUNIOR) {
                var rainbowBonusScore = 0.0
                for (i in 1 until training.numRainbow + 1) {
                    rainbowBonusScore += 200 * (0.5).pow(i)
                }
                if (rainbowBonusScore > 0) {
                    MessageLog.i(TAG, "[TRAINING] [${training.name}] Adding bonus score for ${training.numRainbow} rainbow trainings: $rainbowBonusScore")
                    score += rainbowBonusScore
                }
            }

            val scoreString: String = String.format("%.2f", score)
            MessageLog.v(TAG, "[TRAINING] [${training.name}] Training has a Unity Cup score of $scoreString.")
            return score
        }

        /**
         * Effective stat gain used to judge whether a Grandmasters training qualifies for
         * risky-training failure tolerance: discounts gains past [SOFT_CAP_STAT_VALUE] so
         * soft-capped single clicks don't gamble at high failure rates, while crediting
         * multi-stat mega-rainbows whose combined soft-cap-adjusted gain reaches
         * `riskyTrainingMinStatGain + 20` (with at least 20 effective main gain).
         */
        internal fun effectiveRiskyStatGain(
            statName: StatName,
            statGains: Map<StatName, Int>,
            currentStats: Map<StatName, Int>,
            riskyTrainingMinStatGain: Int,
        ): Int {
            val rawMain = statGains[statName] ?: 0
            val mainCur = currentStats[statName] ?: 0
            val effMain = softCapAdjustedGain(mainCur, rawMain).toInt()
            if (effMain >= riskyTrainingMinStatGain) return effMain
            if (effMain < 20) return effMain
            val effTotal =
                statGains.entries.sumOf { (stat, gain) ->
                    if (gain > 0) softCapAdjustedGain(currentStats[stat] ?: 0, gain) else 0.0
                }.toInt()
            return if (effTotal >= riskyTrainingMinStatGain + 20) riskyTrainingMinStatGain else effMain
        }

        /** Effective failure-chance ceiling for a training with [mainStatGain], applying risky-training settings when enabled. */
        internal fun effectiveFailureChanceLimit(
            mainStatGain: Int,
            maximumFailureChance: Int,
            enableRiskyTraining: Boolean,
            riskyTrainingMinStatGain: Int,
            riskyTrainingMaxFailureChance: Int,
        ): Int =
            if (enableRiskyTraining && mainStatGain >= riskyTrainingMinStatGain) {
                riskyTrainingMaxFailureChance
            } else {
                maximumFailureChance
            }

        /** True when [failureChance] is unreadable (< 0) or strictly exceeds [effectiveFailureChanceLimit]. */
        internal fun exceedsFailureThreshold(
            failureChance: Int,
            mainStatGain: Int,
            maximumFailureChance: Int,
            enableRiskyTraining: Boolean,
            riskyTrainingMinStatGain: Int,
            riskyTrainingMaxFailureChance: Int,
        ): Boolean {
            if (failureChance < 0) return true
            val limit =
                effectiveFailureChanceLimit(
                    mainStatGain = mainStatGain,
                    maximumFailureChance = maximumFailureChance,
                    enableRiskyTraining = enableRiskyTraining,
                    riskyTrainingMinStatGain = riskyTrainingMinStatGain,
                    riskyTrainingMaxFailureChance = riskyTrainingMaxFailureChance,
                )
            return failureChance > limit
        }

        /** Whether [ownedSkillNames] holds a recovery skill that matches the 3000m+ goal race's distance, surface, and running style. */
        internal fun hasUsableRecoveryForGoalFloor(
            ownedSkillNames: Iterable<String>,
            racingStrategySetting: String,
            traineeRunningStyle: RunningStyle,
            skillDataOf: (String) -> SkillData?,
            distance: TrackDistance = TrackDistance.LONG,
            surface: TrackSurface = TrackSurface.TURF,
        ): Boolean {
            val style = RunningStyle.fromShortName(racingStrategySetting.trim()) ?: traineeRunningStyle
            return SkillPlan.ownedUsableRecovery(ownedSkillNames, style, skillDataOf, distance = distance, surface = surface) != null
        }

        /**
         * Resolves the active 3000m+ mandatory-goal Stamina floor for [scenario] and [traineeName] on [currentTurn].
         * Trackblazer replaces character goal races with point thresholds, so it never applies a character goal floor.
         */
        internal fun resolveLongGoalStaminaFloor(
            scenario: String,
            goalChainFacts: GrandConcertFanFacts?,
            traineeName: String,
            currentTurn: Int,
            hasUsableRecovery: Boolean,
        ): LongGoalStaminaFloor? {
            if (scenario == "Trackblazer") return null
            val match = goalChainFacts?.match(traineeName) as? GrandConcertFanFacts.Match.Matched ?: return null
            return match.facts.longGoalStaminaFloor(currentTurn, hasUsableRecovery = hasUsableRecovery)
        }

        /** Smallest STAMINA main gain the goal floor will take; below it a Rest or another stat serves the goal better. */
        const val GOAL_FLOOR_MIN_GAIN: Int = 10

        /** Excess Guts threshold above which Guts offsets Long-goal Stamina requirements. */
        const val GOAL_FLOOR_GUTS_BASELINE: Int = 350

        /** Cap on effective Stamina credited from excess Guts so high Guts never removes Stamina safety completely. */
        const val GOAL_FLOOR_GUTS_MAX_CREDIT: Int = 150

        /** Minimum turns before a 3000m+ goal at which Summer Camp's Lv5 board outweighs an empty Stamina override. */
        const val GOAL_FLOOR_SUMMER_CAMP_FAR_TURNS: Int = 10

        /**
         * Effective Stamina against a 3000m+ goal floor, crediting 25% of Guts above [GOAL_FLOOR_GUTS_BASELINE]
         * (capped at [GOAL_FLOOR_GUTS_MAX_CREDIT]). Low-Guts builds (`guts <= 350`) receive zero credit, and
         * unread/non-positive Stamina (`stamina <= 0`) fails closed and returns [stamina] with zero Guts credit.
         */
        fun effectiveStaminaForGoalFloor(stamina: Int, guts: Int): Int {
            if (stamina <= 0) return stamina
            val excessGuts = (guts - GOAL_FLOOR_GUTS_BASELINE).coerceAtLeast(0)
            val credit = (excessGuts / 4).coerceAtMost(GOAL_FLOOR_GUTS_MAX_CREDIT)
            return stamina + credit
        }

        /** Mirrors the scoring-mode branch in [analyzeTrainings]: Year 2+ ratio scoring, not the Junior friendship or the Unity Cup gauge mode. */
        fun usesStatEfficiencyScoring(scenario: String, date: GameDate): Boolean =
            !(scenario == "Unity Cup" && date.year < DateYear.SENIOR) && !(date.bIsPreDebut || date.year == DateYear.JUNIOR)

        /**
         * For GM, retain a safe winner or choose the highest scoring admitted offer reaching the ramped
         * floor on displayed gains. With no safe alternative (or outside GM), keep the prior minimum-gain
         * Stamina rescue. A null result leaves the original pick intact.
         */
        fun goalFloorOverride(config: TrainingConfig, trainingScores: Map<TrainingOption, Double>, best: TrainingOption?): TrainingOption? {
            if (config.scenario == "Trackblazer") return null
            val floor = config.longGoalStaminaFloor ?: return null
            if (!usesStatEfficiencyScoring(config.scenario, config.currentDate)) return null
            val rawStamina = config.currentStats[StatName.STAMINA] ?: 0
            val effectiveStamina =
                if (GrandmastersScenario.matches(config.scenario)) {
                    effectiveStaminaForGoalFloor(
                        stamina = rawStamina,
                        guts = config.currentStats[StatName.GUTS] ?: 0,
                    )
                } else {
                    rawStamina
                }
            if (effectiveStamina >= floor.floor) return null
            // Scores contain only offers admitted by the existing risk gate. Keep hint priority if already safe.
            if (GrandmastersScenario.matches(config.scenario) && best != null && rawStamina > 0) {
                val protectCamp = config.currentDate.isSummer() &&
                    floor.nearestGoalTurn - config.currentDate.day >= GOAL_FLOOR_SUMMER_CAMP_FAR_TURNS &&
                    (best.numRainbow > 0 || best.relationshipBars.size >= 2)
                val safe = trainingScores.filter { (offer, score) ->
                    score.isFinite() && projectsToFloor(config, offer, floor.floor) &&
                        !(protectCamp && offer.name == StatName.STAMINA && offer.relationshipBars.isEmpty() && offer != best)
                }
                if (best in safe) return null
                safe.maxByOrNull { it.value }?.let { return it.key }
            }
            if (best?.name == StatName.STAMINA) return null
            if (StatName.STAMINA in config.blacklist) return null
            val stamina = trainingScores.keys.firstOrNull { it.name == StatName.STAMINA } ?: return null
            if ((stamina.statGains[StatName.STAMINA] ?: 0) < GOAL_FLOOR_MIN_GAIN) return null
            // Do not hijack a Summer Camp rainbow or multi-support Lv5 facility with an empty 0-support Stamina
            // click when the long goal is still 10+ turns away (e.g. Senior Tenno Sho Spring during Classic Summer).
            val turnsUntilGoal = floor.nearestGoalTurn - config.currentDate.day
            if (
                GrandmastersScenario.matches(config.scenario) &&
                config.currentDate.isSummer() &&
                turnsUntilGoal >= GOAL_FLOOR_SUMMER_CAMP_FAR_TURNS &&
                stamina.relationshipBars.isEmpty() &&
                best != null &&
                (best.numRainbow > 0 || best.relationshipBars.size >= 2)
            ) {
                return null
            }
            return if (!GrandmastersScenario.matches(config.scenario)) stamina else stamina.takeIf { trainingScores[it]?.isFinite() == true && it.failureChance >= 0 && it.skipReason == null }
        }

        private fun projectsToFloor(config: TrainingConfig, offer: TrainingOption, floor: Int): Boolean {
            if (offer.name in config.blacklist || offer.failureChance < 0 || offer.skipReason != null) return false
            val stamina = config.currentStats[StatName.STAMINA] ?: return false
            if (stamina <= 0) return false
            val guts = config.currentStats[StatName.GUTS] ?: 0
            return effectiveStaminaForGoalFloor(
                stamina + (offer.statGains[StatName.STAMINA] ?: 0),
                if (guts > 0) guts + (offer.statGains[StatName.GUTS] ?: 0) else 0,
            ) >= floor
        }

        /** Fewest turns before the goal at which the floor still rests: a rest the turn before leaves no turn to train the Stamina. */
        const val GOAL_FLOOR_REST_MIN_TURNS: Int = 2

        /**
         * True when the turn should rest instead of [best]: a long-goal floor the trainee is under, Year-2+ scoring, the nearest
         * long goal at least [GOAL_FLOOR_REST_MIN_TURNS] turns away, and [skippedStamina] left out only by the failure-chance
         * limit with a main gain of at least [GOAL_FLOOR_MIN_GAIN] while [energy] is low enough for a rest to lower that chance.
         * Without it the low-failure Wit (about +5 Energy) passes the gate turn after turn and Energy never climbs back to where
         * Stamina trains.
         */
        fun goalFloorRest(config: TrainingConfig, skippedStamina: TrainingOption?, best: TrainingOption?, energy: Int): Boolean {
            if (config.scenario == "Trackblazer") return false
            val floor = config.longGoalStaminaFloor ?: return false
            if (best == null || best.name == StatName.STAMINA) return false
            if (GrandmastersScenario.matches(config.scenario) && projectsToFloor(config, best, floor.floor)) return false
            if (!usesStatEfficiencyScoring(config.scenario, config.currentDate)) return false
            val turnsUntilGoal = floor.nearestGoalTurn - config.currentDate.day
            if (turnsUntilGoal < GOAL_FLOOR_REST_MIN_TURNS) return false
            if (GrandmastersScenario.matches(config.scenario) && config.currentDate.isSummer() && turnsUntilGoal >= GOAL_FLOOR_SUMMER_CAMP_FAR_TURNS) {
                return false
            }
            val rawStamina = config.currentStats[StatName.STAMINA] ?: 0
            val effectiveStamina =
                if (GrandmastersScenario.matches(config.scenario)) {
                    effectiveStaminaForGoalFloor(
                        stamina = rawStamina,
                        guts = config.currentStats[StatName.GUTS] ?: 0,
                    )
                } else {
                    rawStamina
                }
            if (effectiveStamina >= floor.floor) return false
            if (StatName.STAMINA in config.blacklist) return false
            val stamina = skippedStamina?.takeIf { it.name == StatName.STAMINA } ?: return false
            if (stamina.skipReason?.startsWith(SKIP_HIGH_FAILURE_CHANCE) != true) return false
            if ((stamina.statGains[StatName.STAMINA] ?: 0) < GOAL_FLOOR_MIN_GAIN) return false
            // At or above the Energy where the curve reaches 0%, a high chance comes from something a rest does not cure (Practice Poor).
            return estimateFailureChanceFromEnergy(energy, StatName.STAMINA) > 0
        }

        /** Level-based amplifier for a stat's priority weight: 1.0 when disabled, for rank 4-5, or at level 1; at Lvl 5 rank 1 = 1.75x, rank 2 = 1.25x, rank 3 = 1.10x. */
        fun levelBoostMultiplier(priorityRank: Int, trainingLevel: Int?): Double {
            val level = trainingLevel ?: 1
            if (level <= 1) return 1.0
            val priorityFactor =
                when (priorityRank) {
                    1 -> 0.75
                    2 -> 0.25
                    3 -> 0.10
                    else -> 0.0
                }
            val levelFactor = (level - 1) / 4.0
            return 1.0 + priorityFactor * levelFactor
        }

        /**
         * Ratio-based stat completion multiplier shared by Year 2+ stat-efficiency scoring and
         * Grandmasters Layer 2 score-unit calibration.
         */
        internal fun ratioMultiplierForCompletion(completionPercent: Double): Double =
            when {
                completionPercent < 30.0 -> 5.0 // Severely behind.
                completionPercent < 50.0 -> 4.0 // Significantly behind.
                completionPercent < 70.0 -> 3.0 // Moderately behind.
                completionPercent < 90.0 -> 2.0 // Slightly behind.
                completionPercent < 110.0 -> 1.0 // At target.
                completionPercent < 130.0 -> 0.5 // Slightly over.
                else -> 0.3 // Well over.
            }

        /**
         * Smooth completion-ratio multiplier for Grandmasters Year 2+ stat-efficiency scoring.
         * Removes discontinuous step cliffs (e.g. 49.9% -> 4.0x vs 70.1% -> 2.0x) that allowed
         * single rainbows on a lagging stat to outscore +100 double rainbows on an ahead stat,
         * while preserving the 5.0x..2.0x scale of [ratioMultiplierForCompletion] so Layer 2
         * economic and goddess-policy deltas stay calibrated in exact proportion.
         */
        internal fun gmRatioMultiplierForCompletion(completionPercent: Double): Double =
            when {
                completionPercent < 100.0 -> (5.0 - 3.0 * (completionPercent.coerceAtLeast(0.0) / 100.0)).coerceAtLeast(2.0)
                completionPercent < 110.0 -> 1.0
                completionPercent < 130.0 -> 0.5
                else -> 0.3
            }

        /**
         * Calculate the stat efficiency score based on the ratio completion toward targets.
         *
         * This method treats stat targets as desired ratios and scores training based on how well it balances the overall stat distribution.
         *
         * @param config The [TrainingConfig] containing global scoring inputs.
         * @param training The [TrainingOption] to score.
         * @return The raw score representing stat efficiency.
         */
        fun calculateStatEfficiencyScore(config: TrainingConfig, training: TrainingOption): Double {
            var score = 0.0

            val isGrandmasters = GrandmastersScenario.matches(config.scenario)
            val gmMinCoreCompletion: Double? =
                if (isGrandmasters) {
                    val coreStats =
                        config.statPrioritization
                            .take(minOf(4, config.statPrioritization.size))
                            .filter { (config.statTargets[it] ?: 0) > 0 }
                    coreStats.minOfOrNull { stat ->
                        val cur = config.currentStats[stat] ?: 0
                        val tgt = config.statTargets[stat] ?: 1
                        (cur.toDouble() / tgt) * 100.0
                    }
                } else {
                    null
                }

            for (statName in StatName.entries) {
                val currentStat = config.currentStats[statName] ?: 0
                val targetStat = config.statTargets[statName] ?: 0
                val statGain = training.statGains[statName] ?: 0

                if (statGain > 0 && targetStat > 0) {
                    val priorityIndex = config.statPrioritization.indexOf(statName)

                    // Calculate completion percentage (how far along this stat is toward its target).
                    val completionPercent = (currentStat.toDouble() / targetStat) * 100.0

                    // Ratio-based multiplier: Stats furthest behind get the highest priority.
                    val ratioMultiplier =
                        if (isGrandmasters) {
                            gmRatioMultiplierForCompletion(completionPercent)
                        } else {
                            ratioMultiplierForCompletion(completionPercent)
                        }

                    // Priority-based tiebreaker (only applies when completion is similar).
                    // In Grandmasters, anchor the tiebreaker to the lagging core-stat frontier so
                    // an already-ahead #1 stat (e.g. 3-Speed deck Speed at 65% vs Stamina at 41%)
                    // never keeps an unconditional 1.5x while penalizing lagging stats down to 1.0x.
                    val priorityMultiplier =
                        if (isGrandmasters && gmMinCoreCompletion != null) {
                            if (priorityIndex != -1 && completionPercent <= gmMinCoreCompletion + 10.0) {
                                1.0 + (0.08 * (config.statPrioritization.size - priorityIndex))
                            } else {
                                1.0
                            }
                        } else {
                            val highestPriorityStat: StatName? = config.statPrioritization.firstOrNull()
                            val highestPriorityCompletion =
                                if (highestPriorityStat != null) {
                                    val hpCurrent = config.currentStats[highestPriorityStat] ?: 0
                                    val hpTarget = config.statTargets[highestPriorityStat] ?: 1
                                    (hpCurrent.toDouble() / hpTarget) * 100.0
                                } else {
                                    completionPercent
                                }
                            if (priorityIndex != -1 && kotlin.math.abs(completionPercent - highestPriorityCompletion) <= 10.0) {
                                1.0 + (0.1 * (config.statPrioritization.size - priorityIndex))
                            } else {
                                1.0
                            }
                        }

                    // Level-based amplifier on the primary stat's contribution; see [levelBoostMultiplier].
                    // In Grandmasters, taper the level boost smoothly to 1.0 as the stat pulls ahead of
                    // the lagging core frontier (0..10% lead) or approaches soft cap (>= 1200 / >= 80%),
                    // preventing a Lv5 Speed facility from starving Lv1-2 Stamina.
                    val rawLevelMultiplier =
                        if (config.enableTrainingLevelWeighting && statName == training.name && priorityIndex != -1) {
                            levelBoostMultiplier(priorityIndex + 1, training.trainingLevel)
                        } else {
                            1.0
                        }
                    val levelMultiplier =
                        if (isGrandmasters && gmMinCoreCompletion != null && rawLevelMultiplier > 1.0) {
                            val levelNeedFactor =
                                if (currentStat >= SOFT_CAP_STAT_VALUE || completionPercent >= 80.0) {
                                    0.0
                                } else {
                                    (1.0 - (completionPercent - gmMinCoreCompletion).coerceAtLeast(0.0) / 10.0).coerceIn(0.0, 1.0)
                                }
                            1.0 + (rawLevelMultiplier - 1.0) * levelNeedFactor
                        } else {
                            rawLevelMultiplier
                        }

                    // Main stat gain bonus: If training improves its MAIN stat by a large amount, it is most likely an undetected rainbow.
                    val isMainStat = training.name == statName
                    val mainStatBonus =
                        if (isMainStat && statGain >= 30) {
                            2.0
                        } else {
                            1.0
                        }

                    // Spark bonus: Prioritize training sessions for 3* sparks for selected stats below 600 if the setting is enabled.
                    val isSparkStat = statName in config.focusOnSparkStatTarget
                    val canTriggerSpark = currentStat < 600
                    val sparkBonus =
                        if (isSparkStat && canTriggerSpark) {
                            MessageLog.i(TAG, "[TRAINING] $statName is at $currentStat (< 600). Prioritizing this training for potential spark event to get above 600.")
                            2.5
                        } else {
                            1.0
                        }

                    // Points above 1200 deliver half race value, so a gain crossing the line is worth less than its raw size.
                    val effectiveGain = softCapAdjustedGain(currentStat, statGain)

                    val bonusNote = if (isMainStat && statGain >= 30) " [HIGH MAIN STAT]" else ""
                    val sparkNote = if (isSparkStat && canTriggerSpark) " [SPARK PRIORITY]" else ""
                    val levelNote = if (levelMultiplier > 1.0) " [LVL ${training.trainingLevel} BOOST ${String.format("%.2f", levelMultiplier)}x]" else ""
                    val softCapNote = if (effectiveGain < statGain) " [SOFT CAP ${String.format("%.1f", effectiveGain)}]" else ""
                    val completionString: String = String.format("%.2f", completionPercent)
                    val ratioMultiplierString: String = String.format("%.2f", ratioMultiplier)
                    val priorityMultiplierString: String = String.format("%.2f", priorityMultiplier)
                    Log.d(
                        TAG,
                        "$statName: gain=$statGain, completion=$completionString%, " +
                            "ratioMultiplierString=$ratioMultiplierString, priorityMultiplierString=${priorityMultiplierString}$bonusNote$sparkNote$levelNote$softCapNote",
                    )

                    // Calculate final score for this stat.
                    var statScore = effectiveGain
                    statScore *= ratioMultiplier
                    statScore *= priorityMultiplier
                    statScore *= levelMultiplier
                    statScore *= mainStatBonus
                    statScore *= sparkBonus

                    score += statScore
                }
            }

            return score
        }

        /**
         * Calculate the relationship building score with diminishing returns.
         *
         * This method evaluates relationship bars based on their color and fill level, applying diminishing returns as bars fill up and early game bonuses.
         *
         * @param config The [TrainingConfig] containing global scoring inputs.
         * @param training The [TrainingOption] to score.
         * @return A normalized score (0-100) representing the relationship building value.
         */
        fun calculateRelationshipScore(config: TrainingConfig, training: TrainingOption): Double {
            if (training.relationshipBars.isEmpty()) return 0.0

            var score = 0.0
            var maxScore = 0.0

            for (bar in training.relationshipBars) {
                val baseValue =
                    when (bar.dominantColor) {
                        "orange" -> 0.0
                        "green" -> 1.0
                        "blue" -> 2.5
                        else -> 0.0
                    }

                if (baseValue > 0) {
                    // Apply diminishing returns for relationship building.
                    val fillLevel = bar.fillPercent / 100.0
                    // Less valuable as bars fill up.
                    val diminishingFactor = 1.0 - (fillLevel * 0.5)

                    // Early game bonus for relationship building.
                    val earlyGameBonus = if (config.currentDate.year == DateYear.JUNIOR || config.currentDate.bIsPreDebut) 1.3 else 1.0

                    // Trainer support bonus to prioritize them slightly above regular supports.
                    val trainerSupportBonus = if (bar.isTrainerSupport) 1.15 else 1.0

                    // Yayoi Akikawa is Trackblazer's MotY trainer support and her bond drives MotY point gains, so trainings showing her get an extra
                    // multiplier. No OCR template exists for the MotY ranking UI; bond is the proxy.
                    val akikawaBondingBonus =
                        if (
                            config.scenario == "Trackblazer" &&
                            bar.isTrainerSupport &&
                            bar.trainerName == "Yayoi Akikawa"
                        ) {
                            1.25
                        } else {
                            1.0
                        }

                    val contribution = baseValue * diminishingFactor * earlyGameBonus * trainerSupportBonus * akikawaBondingBonus
                    score += contribution
                    maxScore += 2.5 * 1.3
                }
            }

            return if (maxScore > 0) (score / maxScore * 100.0) else 0.0
        }

        /**
         * Calculate miscellaneous bonuses and penalties based on training properties.
         *
         * This method applies bonuses for skill hints that provide additional value to training sessions.
         *
         * @param config The [TrainingConfig] containing global scoring inputs.
         * @param training The [TrainingOption] to score.
         * @return A misc score between 0 and 100 representing situational bonuses.
         */
        fun calculateMiscScore(config: TrainingConfig, training: TrainingOption): Double {
            // Start with neutral score.
            var score = 50.0

            val numSkillHints: Int = config.skillHintsPerLocation[training.name] ?: 0
            score += 10.0 * numSkillHints

            // Hint priority is decided in selectBestTrainingWithHintPriority, not by inflating this score.
            return score.coerceIn(0.0, 100.0)
        }

        /**
         * Share of the best option's score a hinted training must reach to be preferred. Measured on logged careers: an unconditional hint
         * preference gave up double-rainbow Speed turns for low-value hinted Guts or Stamina turns.
         */
        const val HINT_PRIORITY_MIN_SCORE_SHARE = 0.75

        /**
         * Applies skill-hint priority to scored options: with [enablePrioritizeSkillHints], the best hinted option wins if its score reaches
         * [HINT_PRIORITY_MIN_SCORE_SHARE] of the best overall (or the best score is not positive). This is the one mode-agnostic place the rule
         * applies (issue #372). Callers pass only gate-passing trainings, so a hint never bypasses the failure-rate, energy or blacklist gates.
         */
        fun selectBestTrainingWithHintPriority(trainingScores: Map<TrainingOption, Double>, enablePrioritizeSkillHints: Boolean): TrainingOption? {
            val best = trainingScores.maxByOrNull { it.value } ?: return null
            if (enablePrioritizeSkillHints) {
                val bestHinted = trainingScores.filterKeys { it.numSkillHints > 0 }.maxByOrNull { it.value }
                if (bestHinted != null && (best.value <= 0.0 || bestHinted.value >= HINT_PRIORITY_MIN_SCORE_SHARE * best.value)) {
                    return bestHinted.key
                }
            }
            return best.key
        }

        /**
         * Share of a rainbow winner's score that a non-rainbow hinted option must reach in post-Junior
         * Grandmasters to override it. Prevents random 0-rainbow `!` hints from stealing Stamina/Speed
         * rainbows while leaving non-rainbow vs non-rainbow (and rainbow vs rainbow) at 0.75.
         */
        const val GM_NON_RAINBOW_HINT_OVER_RAINBOW_MIN_SHARE = 0.88

        /**
         * Selects the best scored training from [trainingScores], delegating to
         * [selectBestTrainingWithHintPriority] while disabling skill-hint override strictly on
         * Grandmasters Junior Year turns (`currentDate.day in 1..24`). Post-Junior Grandmasters
         * (`day >= 25`) retains [HINT_PRIORITY_MIN_SCORE_SHARE] (0.75) except that a 0-rainbow hinted
         * facility must reach [GM_NON_RAINBOW_HINT_OVER_RAINBOW_MIN_SHARE] (0.88) to override a
         * rainbow winner. All non-GM scenarios retain legacy behavior unchanged.
         */
        fun selectScoredTraining(
            config: TrainingConfig,
            trainingScores: Map<TrainingOption, Double>,
            enablePrioritizeSkillHints: Boolean,
        ): TrainingOption? {
            val isGm = GrandmastersScenario.matches(config.scenario)
            val effectivePrioritizeHints =
                enablePrioritizeSkillHints &&
                    !(isGm && config.currentDate.day in 1..24)
            if (!effectivePrioritizeHints || !isGm) {
                return selectBestTrainingWithHintPriority(trainingScores, effectivePrioritizeHints)
            }
            val best = trainingScores.maxByOrNull { it.value } ?: return null
            val bestHinted = trainingScores.filterKeys { it.numSkillHints > 0 }.maxByOrNull { it.value }
            if (bestHinted != null) {
                val minShare =
                    if (best.key.numRainbow > 0 && bestHinted.key.numRainbow == 0) {
                        GM_NON_RAINBOW_HINT_OVER_RAINBOW_MIN_SHARE
                    } else {
                        HINT_PRIORITY_MIN_SCORE_SHARE
                    }
                if (best.value <= 0.0 || bestHinted.value >= minShare * best.value) {
                    return bestHinted.key
                }
            }
            return best.key
        }

        /**
         * Per-stat runner-up list for a turn's DecisionTracer contest: scored entries first, then gate-filtered ones; [picked] is
         * omitted (null keeps all, for default-fallback branches with no contest winner). A non-finite score is the scorer's
         * hard-exclusion sentinel, so such entries are marked rejected ("excluded (hard penalty)") with no numeric score.
         */
        fun buildTracerRunnerUps(
            trainingScores: Map<TrainingOption, Double>,
            skippedScores: Map<TrainingOption, Double>,
            picked: StatName?,
        ): List<DecisionTracer.TrainingRunnerUp> =
            (trainingScores.entries.map { it.key to false } + skippedScores.entries.map { it.key to true })
                .mapNotNull { (option, wasSkipped) ->
                    if (option.name == picked) return@mapNotNull null
                    val scoreMap = if (wasSkipped) skippedScores else trainingScores
                    val rawScore = scoreMap[option]
                    val excluded = rawScore != null && !rawScore.isFinite()
                    DecisionTracer.TrainingRunnerUp(
                        stat = option.name,
                        rejected = wasSkipped || excluded,
                        reason =
                            option.skipReason?.takeIf { it.isNotBlank() }
                                ?: when {
                                    excluded -> "excluded (hard penalty)"
                                    wasSkipped -> "filtered out"
                                    else -> "outscored"
                                },
                        score = rawScore?.takeIf { it.isFinite() },
                        failureChance = option.failureChance.takeIf { it >= 0 },
                        statGains = option.statGains,
                        evidence = trainingCandidateEvidence(option),
                    )
                }

        /** Same-turn evidence for a forced or fallback pick: the picked facility's stat gains and failure chance (null when OCR did not measure it, i.e. a negative raw value). */
        internal data class SelectedTrainingEvidence(
            val pickedFailureChance: Int?,
            val pickedStatGains: Map<StatName, Int>?,
            val pickedEvidence: DecisionTracer.TrainingCandidateEvidence? = null,
        )

        /**
         * Reshapes a [TrainingOption]'s computed scorer inputs into trace-neutral [DecisionTracer.TrainingCandidateEvidence];
         * pure copy, no OCR/tap/scoring. Relationship bars keep only the fields the scorer reads, performance gains are keyed
         * by canonical type name in enum order with unreadable values dropped (not zero), and spirit-gauge counts stay raw
         * (serialized only under Unity Cup).
         */
        fun trainingCandidateEvidence(option: TrainingOption): DecisionTracer.TrainingCandidateEvidence =
            DecisionTracer.TrainingCandidateEvidence(
                numRainbow = option.numRainbow,
                numSkillHints = option.numSkillHints,
                trainingLevel = option.trainingLevel,
                numSpiritGaugesCanFill = option.numSpiritGaugesCanFill,
                numSpiritGaugesReadyToBurst = option.numSpiritGaugesReadyToBurst,
                relationshipBars =
                    option.relationshipBars.map { bar ->
                        DecisionTracer.RelationshipBarEvidence(
                            fillPercent = bar.fillPercent,
                            filledSegments = bar.filledSegments,
                            dominantColor = bar.dominantColor,
                            isSupport = bar.isTrainerSupport,
                            trainerName = bar.trainerName,
                        )
                    },
                performanceGains =
                    LinkedHashMap<String, Int>().apply {
                        PerformancePointType.entries.forEach { type ->
                            option.performanceGains[type]?.let { put(type.displayName, it) }
                        }
                    },
                gmFragment = option.gmFragment,
                hasGroupSupport = option.hasGroupSupport,
            )

        /** True when [relationshipBars] includes a group support block (`IconStatBlockGroup`). */
        internal fun hasGroupSupportBar(relationshipBars: List<CustomImageUtils.BarFillResult>): Boolean =
            relationshipBars.any { it.isGroupSupport }

        /** Compact single-facility Grandmasters offer token (e.g., `RED(SP)x2+GRP`, `BLUE(?)`, `-`). */
        internal fun formatGrandmastersOfferToken(fragment: FragmentRead?, hasGroupSupport: Boolean): String {
            val fragText =
                if (fragment == null) {
                    "-"
                } else {
                    val statLabel =
                        when (fragment.stat) {
                            FragmentStat.SPEED -> "SPD"
                            FragmentStat.STAMINA -> "STA"
                            FragmentStat.POWER -> "PWR"
                            FragmentStat.GUTS -> "GUTS"
                            FragmentStat.WIT -> "WIT"
                            FragmentStat.SKILL_POINTS -> "SP"
                            null -> "?"
                        }
                    val doubleSuffix = if (fragment.isDouble) "x2" else ""
                    "${fragment.color.name}($statLabel)$doubleSuffix"
                }
            return if (hasGroupSupport) "$fragText+GRP" else fragText
        }

        /** Compact per-facility Grandmasters offer summary in canonical `StatName` order for logs. */
        internal fun formatGrandmastersOffersSummary(optionsByStat: Map<StatName, TrainingOption>): String =
            StatName.entries
                .mapNotNull { stat ->
                    val option = optionsByStat[stat] ?: return@mapNotNull null
                    "$stat=${formatGrandmastersOfferToken(option.gmFragment, option.hasGroupSupport)}"
                }
                .joinToString(" ")

        /**
         * Applies Grandmasters Layer 2 policy adjustments to [baseScores] strictly when [config] is
         * Grandmasters and carries a non-null [TrainingConfig.grandmastersContext]. Returns
         * [baseScores] unmodified for all non-Grandmasters scenarios or when no GM context is set.
         */
        internal fun applyGrandmastersScoreAdjustments(
            config: TrainingConfig,
            baseScores: Map<TrainingOption, Double>,
            isJuniorFriendshipMode: Boolean,
        ): Pair<Map<TrainingOption, Double>, Map<StatName, GrandmastersOfferBreakdown>> {
            val gmCtx = config.grandmastersContext
            if (!GrandmastersScenario.matches(config.scenario) || gmCtx == null) {
                return baseScores to emptyMap()
            }
            val statScoreUnit = GrandmastersPolicy.computeStatScoreUnit(config)
            val adjusted = LinkedHashMap<TrainingOption, Double>(baseScores.size)
            val breakdowns = LinkedHashMap<StatName, GrandmastersOfferBreakdown>(baseScores.size)
            // A single unread badge or unreadable failure chance must not put competitors on different
            // scales; readable non-zero failure chances stay comparable via survival-weighted econ.
            val comparable = baseScores.all { (offer, score) ->
                !score.isFinite() || (!isJuniorFriendshipMode && score <= 0.0) ||
                    (offer.gmFragment != null && offer.failureChance in 0..100)
            }
            val rawEconomicDeltas = LinkedHashMap<TrainingOption, Double>(baseScores.size)
            for ((option, baseScore) in baseScores) {
                val excluded = !baseScore.isFinite() || (!isJuniorFriendshipMode && baseScore <= 0.0)
                if (comparable && !excluded) {
                    rawEconomicDeltas[option] =
                        GrandmastersPolicy.scoreTrainingEconomicDelta(
                            ctx = gmCtx,
                            option = option,
                            isJuniorFriendshipMode = isJuniorFriendshipMode,
                            currentStats = config.currentStats,
                            statTargets = config.statTargets,
                            statPrioritization = config.statPrioritization,
                        )
                }
            }
            // Zero-center Year 2+ economic calibration across competing options so it preserves
            // exact pairwise differences without adding a flat floor that distorts hint-share ratios
            // or inflating single-option boards.
            val econBaseline =
                if (!isJuniorFriendshipMode && rawEconomicDeltas.size >= 2) {
                    rawEconomicDeltas.values.minOrNull() ?: 0.0
                } else {
                    0.0
                }
            for ((option, baseScore) in baseScores) {
                val baseBreakdown =
                    GrandmastersPolicy.scoreTrainingOffer(
                        ctx = gmCtx,
                        option = option,
                        isJuniorFriendshipMode = isJuniorFriendshipMode,
                        statScoreUnit = statScoreUnit,
                    )
                val rawEcon = rawEconomicDeltas[option]
                val economicDelta =
                    when {
                        rawEcon == null -> 0.0
                        !isJuniorFriendshipMode && rawEconomicDeltas.size < 2 -> 0.0
                        else -> (rawEcon - econBaseline).coerceAtLeast(0.0)
                    }
                val maxPositiveDelta =
                    if (!isJuniorFriendshipMode && baseScore.isFinite() && baseScore > 0.0) {
                        baseScore * GrandmastersPolicy.MAX_POSITIVE_YEAR2_BONUS_SHARE
                    } else {
                        Double.POSITIVE_INFINITY
                    }
                val breakdown =
                    GrandmastersPolicy.withEconomicScoreDelta(
                        breakdown = baseBreakdown,
                        economicScoreDelta = economicDelta,
                        alwaysAnnotate = rawEcon != null && rawEcon > 0.0,
                        maxPositiveScaledDelta = maxPositiveDelta,
                    )
                adjusted[option] =
                    GrandmastersPolicy.adjustTrainingScore(
                        baseScore = baseScore,
                        breakdown = breakdown,
                        isJuniorFriendshipMode = isJuniorFriendshipMode,
                    )
                breakdowns[option.name] = breakdown
            }
            return adjusted to breakdowns
        }

        /**
         * Builds the live [GrandmastersBoardSummary] for deferred Blue/Yellow Divine Wisdom evaluation.
         * Returns `eligibleCount = 0` when the turn is backing out to recover energy (empty map,
         * goal-floor rest, or GM weak-Wit recovery) so deferred Blue/Yellow Wisdom is held before spending.
         */
        internal fun buildDeferredGrandmastersBoardSummary(
            forceStat: StatName?,
            trainingMap: Map<StatName, TrainingOption>,
            skippedTrainingMap: Map<StatName, TrainingOption>,
            trainingSelected: StatName?,
            goalFloorRestThisTurn: Boolean,
            gmWeakWitRecoveryThisTurn: Boolean,
            lastGoalFloorOverridden: Boolean,
            currentStats: Map<StatName, Int>,
            statTargets: Map<StatName, Int>,
        ): GrandmastersBoardSummary =
            if (forceStat == StatName.WIT) {
                val witOption = trainingMap[StatName.WIT] ?: skippedTrainingMap[StatName.WIT]
                if (witOption != null) {
                    GrandmastersPolicy.buildBoardSummary(
                        eligibleOptions = listOf(witOption),
                        selected = witOption,
                        goalFloorOverridden = false,
                        currentStats = currentStats,
                        statTargets = statTargets,
                    )
                } else {
                    GrandmastersBoardSummary(eligibleCount = 0)
                }
            } else if (trainingMap.isEmpty() || goalFloorRestThisTurn || gmWeakWitRecoveryThisTurn) {
                GrandmastersBoardSummary(eligibleCount = 0)
            } else {
                GrandmastersPolicy.buildBoardSummary(
                    eligibleOptions = trainingMap.values,
                    selected = trainingSelected?.let { trainingMap[it] },
                    goalFloorOverridden = lastGoalFloorOverridden,
                    currentStats = currentStats,
                    statTargets = statTargets,
                )
            }

        /**
         * The skipped training a forced selection may execute: the top-scored one whose failure chance was read. An unread one is
         * never forced, since the guards on a forced pick compare its failure chance and -1 passes them all.
         */
        internal fun topForcedSkipped(skippedScores: Map<TrainingOption, Double>): Map.Entry<TrainingOption, Double>? =
            skippedScores.entries.filter { it.key.failureChance >= 0 }.maxByOrNull { it.value }

        /** Resolves decision-time evidence for a forced/fallback [stat] pick from this turn's [trainingMap], then the failure-gated
         * [skippedTrainingMap], else nulls. Pure; the maps are rebuilt each turn so it never reads prior-turn state. A negative
         * raw failure chance maps to null. */
        internal fun selectedTrainingEvidence(
            trainingMap: Map<StatName, TrainingOption>,
            skippedTrainingMap: Map<StatName, TrainingOption>,
            stat: StatName?,
        ): SelectedTrainingEvidence {
            val option = stat?.let { trainingMap[it] ?: skippedTrainingMap[it] } ?: return SelectedTrainingEvidence(null, null)
            return SelectedTrainingEvidence(option.failureChance.takeIf { it >= 0 }, option.statGains, trainingCandidateEvidence(option))
        }

        /**
         * Calculate the raw training score without normalization.
         *
         * This method calculates raw high-level scores that will later be normalized based on the actual maximum score in the current training session.
         *
         * @param config The [TrainingConfig] containing global scoring inputs.
         * @param training The [TrainingOption] to score.
         * @return The raw score representing overall training value.
         */
        fun calculateRawTrainingScore(config: TrainingConfig, training: TrainingOption): Double {
            if (training.name in config.blacklist) {
                return 0.0
            }

            val currentStat: Int = config.currentStats.getOrDefault(training.name, 0)
            val potentialStat: Int = currentStat + training.statGains.getOrElse(training.name) { 0 }
            val statCap = getCurrentStatCap(training.name, config)
            val finaleBonus = getFinaleStatBonus(config.currentDate.day, config.scenario)
            val effectiveStatCap = effectiveStatCapFor(statCap, finaleBonus, config.scenario)

            // Skip stats at the absolute cap, allowing SPARK_CAP_HEADROOM above the base cap: a truly capped stat shows +0 gains
            // and scores itself out, while a spark-raised stat keeps training.
            if (currentStat >= statCap + SPARK_CAP_HEADROOM) {
                return 0.0
            }

            // Don't score for stats that are already above the buffer, unless it's a rainbow training
            // and this stat haven't used its one-time allowance yet.
            if (config.disableTrainingOnMaxedStat && currentStat >= effectiveStatCap) {
                val canUseAllowance = training.numRainbow > 0 && training.name !in config.statsTrainedOverBuffer
                if (!canUseAllowance) {
                    return 0.0
                } else {
                    MessageLog.i(TAG, "[TRAINING] [${training.name}] Current stat ($currentStat) is at or over buffer ($effectiveStatCap), but allowing one-time rainbow training.")
                }
            }

            if ((!GrandmastersScenario.matches(config.scenario) || config.disableTrainingOnMaxedStat) && potentialStat >= effectiveStatCap) {
                val canUseAllowance = training.numRainbow > 0 && training.name !in config.statsTrainedOverBuffer
                if (!canUseAllowance) {
                    return 0.0
                } else {
                    MessageLog.i(TAG, "[TRAINING] [${training.name}] Potential stat ($potentialStat) would be over buffer ($effectiveStatCap), but allowing one-time rainbow training.")
                }
            }

            var totalScore = 0.0

            // 1. Stat Efficiency scoring
            val statScore = calculateStatEfficiencyScore(config, training)

            // 2. Friendship scoring
            val relationshipScore = calculateRelationshipScore(config, training)

            // 3. Misc-aware scoring
            val miscScore = calculateMiscScore(config, training)

            // Define scoring weights based on relationship bars presence.
            val statWeight = if (training.relationshipBars.isNotEmpty()) 0.6 else 0.7
            val relationshipWeight = if (training.relationshipBars.isNotEmpty()) 0.1 else 0.0
            val miscWeight = 0.3

            // Calculate weighted total score.
            totalScore += statScore * statWeight
            totalScore += relationshipScore * relationshipWeight
            totalScore += miscScore * miscWeight

            // 4. Rainbow training multiplier (Year 2+ only).
            // Rainbow is heavily favored because it improves overall ratio balance.
            val rainbowMultiplier =
                if (training.numRainbow > 0 && config.currentDate.year > DateYear.JUNIOR) {
                    if (config.enableRainbowTrainingBonus) {
                        MessageLog.i(TAG, "[TRAINING] [${training.name}] ${training.numRainbow} rainbows detected. Adding multiplier to score.")
                        2.0
                    } else {
                        MessageLog.i(TAG, "[TRAINING] [${training.name}] ${training.numRainbow} rainbows detected, but rainbow training bonus is not enabled.")
                        1.5
                    }
                } else {
                    1.0
                }

            // Apply rainbow multiplier to total score.
            totalScore *= rainbowMultiplier

            // 5. Anticipatory rainbow multiplier (Year 2+, no real rainbows): 0.2 * the sum of near-max (green/blue) bar fills is
            // added to 1.0, capped at 1.6x, below a real rainbow's 2.0x. Ported from upstream; green/blue lumping is loose given
            // our bar semantics (blue = furthest from rainbow), but the cap keeps it mild.
            if (
                config.enablePrioritizeNearMaxFriendship &&
                config.currentDate.year > DateYear.JUNIOR &&
                training.numRainbow == 0 &&
                training.relationshipBars.isNotEmpty()
            ) {
                var contributions = 0.0
                var qualifyingBars = 0
                for (bar in training.relationshipBars) {
                    if ((bar.dominantColor == "green" || bar.dominantColor == "blue") && bar.fillPercent > 10.0) {
                        contributions += bar.fillPercent / 100.0
                        qualifyingBars += 1
                    }
                }
                if (qualifyingBars > 0) {
                    val anticipatoryMultiplier = 1.0 + minOf(0.6, 0.2 * contributions)
                    MessageLog.i(
                        TAG,
                        "[TRAINING] [${training.name}] $qualifyingBars near-max friendship bar(s) detected (contributions=${String.format(
                            "%.2f",
                            contributions,
                        )}). Applying anticipatory multiplier ${String.format("%.2fx", anticipatoryMultiplier)}.",
                    )
                    totalScore *= anticipatoryMultiplier
                }
            }

            // 6. Grand Concert point-income multiplier: a facility whose performance type feeds the target song's deficit is worth
            // extra, bounded so it never resurrects a zero-score facility or outranks a rainbow.
            totalScore *= calculateGrandConcertPointMultiplier(config, training)

            // 7. Grandmasters Year 2+ extra-fragment tie-breaker: an x2 badge with 2+ free tree slots nudges near-ties.
            totalScore *= calculateGrandmastersFragmentMultiplier(config, training)

            return totalScore.coerceAtLeast(0.0)
        }

        /**
         * The Grand Concert point-income multiplier for [training]; 1.0 outside the scenario or when disarmed. Armed while the
         * cycle is behind its purchased-song floor (context.behindPace) OR the career total trails the 18-song cadence
         * (context.behindTotalTarget); the second arm keeps steering alive in a Senior cycle that met its floor but trails
         * the total.
         *
         * Each previewed point toward the target song's per-type deficit adds [GC_POINT_BOOST_PER_POINT], clamped to the
         * remaining deficit and cap headroom because overflow above a type's cap is lost. A gain with a detected glyph but an
         * unreadable amount counts as [GC_ASSUMED_GAIN_WHEN_UNREAD] (the type is pixel-read, the number is the fragile OCR half).
         * An approaching concert amplifies the boost and a behind-floor cycle at a near concert raises the ceiling to
         * [GC_POINT_BOOST_MAX_URGENT]; every ceiling stays below a real rainbow's 2.0x.
         */
        fun calculateGrandConcertPointMultiplier(config: TrainingConfig, training: TrainingOption): Double {
            val ctx = config.grandConcertPoints ?: return 1.0
            if (!ctx.biasArmed || training.performanceGains.isEmpty()) return 1.0
            var effectivePoints = 0
            for ((type, amount) in training.performanceGains) {
                val need = ctx.deficit[type] ?: continue
                if (need <= 0) continue
                var contribution = amount ?: GC_ASSUMED_GAIN_WHEN_UNREAD
                ctx.headroom(type)?.let { contribution = minOf(contribution, it) }
                effectivePoints += minOf(contribution, need)
            }
            if (effectivePoints <= 0) return 1.0
            var boost = GC_POINT_BOOST_PER_POINT * effectivePoints
            val turns = ctx.turnsUntilConcert
            boost *=
                when {
                    turns == null -> 1.0
                    turns <= GC_CONCERT_URGENT_TURNS -> GC_PROXIMITY_MULTIPLIER_URGENT
                    turns <= GC_CONCERT_NEAR_TURNS -> GC_PROXIMITY_MULTIPLIER_NEAR
                    else -> 1.0
                }
            val ceiling =
                when {
                    ctx.behindPace && turns != null && turns <= GC_CONCERT_NEAR_TURNS -> GC_POINT_BOOST_MAX_URGENT
                    // Behind the cycle floor or behind the whole-career cadence share the 0.6 ceiling: the total-song deficit (18 countable songs) is mission-critical.
                    else -> GC_POINT_BOOST_MAX
                }
            return 1.0 + minOf(ceiling, boost)
        }

        /**
         * Grandmasters Year 2+ extra-fragment multiplier for [training]: `1 + GM_EXTRA_FRAGMENT_WEIGHT * extra`
         * where `extra = min(copies, freeSlots) - 1`. Returns 1.0 in Junior Year, outside Grandmasters, when the
         * badge is unread, or when fewer than 2 tree slots remain free.
         */
        fun calculateGrandmastersFragmentMultiplier(config: TrainingConfig, training: TrainingOption): Double {
            if (config.grandmastersContext != null) return 1.0
            if (config.currentDate.year <= DateYear.JUNIOR) return 1.0
            val ctx = config.grandmastersFragments ?: return 1.0
            val badge = ctx.badges[training.name] ?: return 1.0
            val copies = if (badge.isDouble) 2 else 1
            val extra = (minOf(copies, ctx.freeSlots.coerceAtLeast(0)) - 1).coerceAtLeast(0)
            if (extra <= 0) return 1.0
            return 1.0 + GM_EXTRA_FRAGMENT_WEIGHT * extra
        }

        internal fun formatGrandmastersFragmentsLog(ctx: GrandmastersFragmentContext): String {
            val entries =
                StatName.entries.joinToString(" ") { stat ->
                    val badge = ctx.badges[stat]
                    val token =
                        if (badge == null) {
                            "-"
                        } else {
                            val colour = badge.color.name.lowercase(Locale.ROOT)
                            val statType =
                                when (badge.stat) {
                                    FragmentStat.SPEED -> "SPD"
                                    FragmentStat.STAMINA -> "STA"
                                    FragmentStat.POWER -> "POW"
                                    FragmentStat.GUTS -> "GUT"
                                    FragmentStat.WIT -> "WIT"
                                    FragmentStat.SKILL_POINTS -> "SP"
                                    null -> "?"
                                }
                            val count = if (badge.isDouble) "x2" else "x1"
                            "$colour/$statType/$count"
                        }
                    "$stat=$token"
                }
            return "[GRANDMASTERS] [FRAGMENTS] $entries freeSlots=${ctx.freeSlots}"
        }
    }

    // //////////////////////////////////////////////////////////////////////////////////////////////////
    // //////////////////////////////////////////////////////////////////////////////////////////////////
    // Debug Tests

    /**
     * Start a single training OCR test for debugging.
     *
     * This method performs OCR on a single training screen and prints the results to the log.
     */
    fun startSingleTrainingOCRTest() {
        MessageLog.v(TAG, "[TEST] Starting Single Training OCR Test.")

        // Detect which training is currently selected on screen.
        val trainingName =
            when {
                IconTrainingHeaderSpeed.check(game.imageUtils) -> {
                    StatName.SPEED
                }

                IconTrainingHeaderStamina.check(game.imageUtils) -> {
                    StatName.STAMINA
                }

                IconTrainingHeaderPower.check(game.imageUtils) -> {
                    StatName.POWER
                }

                IconTrainingHeaderGuts.check(game.imageUtils) -> {
                    StatName.GUTS
                }

                IconTrainingHeaderWit.check(game.imageUtils) -> {
                    StatName.WIT
                }

                else -> {
                    MessageLog.e(TAG, "[ERROR] startSingleTrainingOCRTest:: Could not detect which training is currently selected on screen. Aborting test.")
                    return
                }
            }

        analyzeTrainings(mapOf("singleTraining" to true))
        val result = trainingMap[trainingName]
        if (result != null) {
            MessageLog.v(TAG, "[TEST] OCR Results for $trainingName: $result")
        } else {
            MessageLog.e(TAG, "[ERROR] startSingleTrainingOCRTest:: OCR failed for $trainingName.")
        }
    }

    /**
     * Start a comprehensive training OCR test for debugging.
     *
     * This method performs OCR on all available training screens and prints the results to the log.
     */
    fun startComprehensiveTrainingOCRTest() {
        MessageLog.v(TAG, "[TEST] Starting Comprehensive Training OCR Test.")

        analyzeTrainings()
        val result = trainingMap
        MessageLog.v(TAG, "[TEST] Comprehensive OCR Results: $result")
    }

    // //////////////////////////////////////////////////////////////////////////////////////////////////
    // //////////////////////////////////////////////////////////////////////////////////////////////////

    /**
     * Analyze all available training options to determine their stat gains, relationship progress, and other details.
     *
     * @param args A map containing optional parameters:
     *             - "test" (Boolean): Whether to force high failure chance trainings through for testing purposes.
     *             - "singleTraining" (Boolean): Whether to analyze only the currently displayed training on the screen.
     *             - "ignoreFailureChance" (Boolean): Whether to bypass the failure chance threshold check.
     *             - "isIrregularEvaluation" (Boolean): Whether this analysis is for an irregular training evaluation.
     */
    fun analyzeTrainings(args: Map<String, Any?> = emptyMap()) {
        needsEnergyRecovery = false
        analysisCompleted = false
        val test = args["test"] as? Boolean ?: false
        val singleTraining = args["singleTraining"] as? Boolean ?: false
        val ignoreFailureChance = args["ignoreFailureChance"] as? Boolean ?: false
        val isIrregularEvaluation = args["isIrregularEvaluation"] as? Boolean ?: false

        // Skip training analysis entirely when energy is depleted and no charm is available to offset the failure chance.
        if (!test && !ignoreFailureChance && !campaign.checkFinals() && campaign.trainee.energy <= 0) {
            MessageLog.i(TAG, "[TRAINING] Skipping training analysis as energy is ${campaign.trainee.energy}% with no Good-Luck Charm to offset failure chance.")
            needsEnergyRecovery = true
            trainingMap.clear()
            skippedTrainingMap.clear()
            return
        }

        if (test) {
            MessageLog.v(TAG, "\n[TRAINING] Now starting process to analyze all 5 Trainings for Testing.")
        } else if (singleTraining) {
            MessageLog.v(TAG, "\n[TRAINING] Now starting process to analyze the training on screen.")
        } else if (cachedAnalysisResults != null &&
            cachedAnalysisTurn == campaign.date.day &&
            cachedIgnoreFailureChance == ignoreFailureChance
        ) {
            MessageLog.i(TAG, "[TRAINING] Using cached training analysis results for this turn.")
            processAnalysisResults(cachedAnalysisResults!!, ignoreFailureChance, isIrregularEvaluation, test)
            markRestIfNoTrainingSurvived(cachedSpeedOverLimit)
            return
        } else if (cachedAnalysisResults != null) {
            // Not reusable: written on another turn or under different flags. The cached results are mutable (boosted/patched in place)
            // and old failure chances no longer hold after energy changed, so re-run fresh.
            MessageLog.d(
                TAG,
                "[DEBUG] analyzeTrainings:: Cached results not reusable (cached turn=$cachedAnalysisTurn now=${campaign.date.day}; cached ignore=$cachedIgnoreFailureChance, requested ignore=$ignoreFailureChance). Re-analyzing from scratch.",
            )
        } else {
            MessageLog.v(TAG, "\n[TRAINING] Now starting process to analyze all 5 Trainings.")
        }

        // A fresh full analysis starts a new turn's panel read; a singleTraining re-analysis is same-turn and keeps the balances already read.
        if (!singleTraining) {
            gcTurnBalances = null
        }

        val trainingButtons: Map<StatName, ComponentInterface> = trainingButtonsForScenario()

        val iconTrainingHeaders: Map<StatName, ComponentInterface> =
            mapOf(
                StatName.SPEED to IconTrainingHeaderSpeed,
                StatName.STAMINA to IconTrainingHeaderStamina,
                StatName.POWER to IconTrainingHeaderPower,
                StatName.GUTS to IconTrainingHeaderGuts,
                StatName.WIT to IconTrainingHeaderWit,
            )

        /** The training whose header [bitmap] shows; null when none matches. */
        fun activeStatIn(bitmap: Bitmap): StatName? {
            // Using threads here is slower only if the active tab is Speed.
            // Stamina was about even, then each stat after that using threads gained an additional 100ms improvement.
            val waitLatch = CountDownLatch(5)
            val matchFound = AtomicBoolean(false)
            val matchMap = ConcurrentHashMap<StatName, Boolean>()
            for ((statName, header) in iconTrainingHeaders) {
                Thread {
                    try {
                        if (!BotService.isRunning) {
                            return@Thread
                        }

                        // Exit thread early if we already found a match.
                        if (matchFound.get()) {
                            return@Thread
                        }
                        // Return immediately if we get a match.
                        val bIsFound = header.check(game.imageUtils, sourceBitmap = bitmap)
                        matchMap[statName] = bIsFound
                        if (bIsFound) {
                            matchFound.set(true)
                            return@Thread
                        }
                    } catch (e: Exception) {
                        Log.e(TAG, "[ERROR] getActiveStat:: Error detecting stat header $statName: ${e.stackTraceToString()}")
                        matchMap[statName] = false
                    } finally {
                        waitLatch.countDown()
                    }
                }.apply { isDaemon = true }.start()
            }

            // An interrupt (a Stop or a watchdog) propagates; a partial map must not decide a tap.
            waitLatch.await(5, TimeUnit.SECONDS)

            return matchMap.entries.firstOrNull { it.value }?.key
        }

        /**
         * Detects the current active (selected) stat in the training screen.
         *
         * @param timeoutMs The max time (in milliseconds) for the operation to run before it times out.
         * @return On success, the [StatName] of the active stat. On error or timeout, null is returned.
         */
        fun trainingStopRequested(): Boolean =
            isTrainingStopRequested(
                botRunning = BotService.isRunning,
                queueStopRequested = StartModule.queueStopRequested,
                queueSkipRequested = StartModule.queueSkipRequested,
                threadInterrupted = Thread.currentThread().isInterrupted,
            )

        fun throwIfStopped() = checkTrainingNotStopped(::trainingStopRequested)

        fun getActiveStat(timeoutMs: Int = 5000): StatName? {
            val startTime = System.currentTimeMillis()
            while (System.currentTimeMillis() - startTime < timeoutMs) {
                throwIfStopped()
                activeStatIn(game.imageUtils.getSourceBitmap())?.let { return it }
            }

            MessageLog.w(TAG, "[WARN] getActiveStat:: Timed out while trying to detect the active stat.")
            return null
        }

        /**
         * Navigates to the specified training stat page in the training screen.
         *
         * @param statName The stat to switch to.
         * @param timeoutMs The max time (in milliseconds) for the operation to run before it times out.
         * @return Whether we successfully navigated to the specified training page.
         */
        fun goToStat(statName: StatName, timeoutMs: Int = 5000): Boolean {
            throwIfStopped()
            val startTime = System.currentTimeMillis()

            // KeyError indicates programmer error.
            val header: ComponentInterface = iconTrainingHeaders[statName]!!
            val button: ComponentInterface = trainingButtons[statName]!!

            // Fast early check if we're already at the stat.
            // Helps to do this before calling getActiveStat so we can save time.
            if (header.check(game.imageUtils)) {
                return true
            }

            // If this option isn't enabled, then we just do a fast lazy validation.
            // A tap on the selected training executes it: re-tapping after a 0.2 s header check trained the wrong stat.
            if (!enableTrainingAnalysisValidation) {
                val switched =
                    switchTrainingTab(
                        target = statName,
                        activeTab = { activeStatIn(game.imageUtils.getSourceBitmap()) },
                        targetHeaderShown = { header.check(game.imageUtils) },
                        tap = { button.click(game.imageUtils) },
                        nowMs = { System.currentTimeMillis() },
                        pause = { game.wait(0.1, skipWaitingForLoading = true) },
                        warn = { MessageLog.w(TAG, "[WARN] goToStat:: $it") },
                        isStopped = ::trainingStopRequested,
                    )
                if (!switched) MessageLog.w(TAG, "[WARN] goToStat:: Failed to go to $statName on training screen.")
                return switched
            }

            // Perform full validation.

            val activeStat: StatName? = getActiveStat(timeoutMs)
            if (activeStat == null) {
                MessageLog.w(TAG, "[WARN] goToStat:: getActiveStat returned null.")
                return false
            }

            // If we're already at the stat, return early.
            // Otherwise, we may accidentally click the button to train the stat.
            if (activeStat == statName) {
                return true
            }

            // Now click on the desired stat button.
            throwIfStopped()
            button.click(game.imageUtils)

            // Now wait for the header to be detected.
            // In case the previous operations took too long, we still want to do
            // at least one check for the header before we time out since it doesn't
            // take hardly any time to check just once.
            do {
                throwIfStopped()
                if (header.check(game.imageUtils)) {
                    return true
                }
            } while (System.currentTimeMillis() - startTime < timeoutMs)

            MessageLog.w(TAG, "[WARN] goToStat:: Timed out while waiting for $statName training header.")
            return false
        }

        /**
         * Recover from a failed first failure-chance detection by backing out to the Main
         * screen and re-entering the Training screen, then retry once. Surfaced as a top-level
         * helper so the recovery path is grep-able when triaging logs.
         *
         * @return The retried failure chance, or -1 if recovery or retry failed.
         */
        fun recoverAndRetryFailureChance(): Int {
            throwIfStopped()
            // Back out to the Main screen.
            ButtonBack.click(game.imageUtils)
            game.wait(1.0)

            // Clear any dialog from the back-out before checking Main: `checkMainScreen()` returns false while any DialogUtils dialog
            // is up, so a transient popup (e.g. Trackblazer's Insufficient Goal Race Result Pts) would block recovery. The wrapper keeps
            // an unrecognized dialog from killing the bot here.
            try {
                campaign.tryHandleAllDialogs(timeoutMs = 5000)
            } catch (e: IllegalStateException) {
                MessageLog.w(
                    TAG,
                    "[WARN] recoverAndRetryFailureChance:: Unhandled dialog seen during back-out: ${e.message}. Continuing to main-screen check.",
                )
            }

            throwIfStopped()
            if (!campaign.checkMainScreen()) {
                // Save the failure-state screen to identify where the bot was stuck; the filename mirrors CareerLaunchNavigator's nav_failure_*.png.
                val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
                val screenshotName = "ocr_retry_abort_$timestamp"
                try {
                    game.imageUtils.saveBitmap(filename = screenshotName, fullRes = true)
                    MessageLog.w(
                        TAG,
                        "[WARN] recoverAndRetryFailureChance:: Could not confirm Main screen after backing out. Aborting recovery. Screenshot saved: $screenshotName.png",
                    )
                } catch (saveErr: Exception) {
                    MessageLog.w(
                        TAG,
                        "[WARN] recoverAndRetryFailureChance:: Could not confirm Main screen after backing out. Aborting recovery. (Failed to save screenshot: ${saveErr.message}.)",
                    )
                }
                return -1
            }

            // Re-enter the Training screen.
            throwIfStopped()
            if (!ButtonTraining.click(game.imageUtils)) {
                MessageLog.w(TAG, "[WARN] recoverAndRetryFailureChance:: Could not click Training button to re-enter Training screen.")
                return -1
            }
            game.wait(0.5)

            // Re-establish SPEED as the active stat.
            throwIfStopped()
            if (!goToStat(StatName.SPEED)) {
                MessageLog.w(TAG, "[WARN] recoverAndRetryFailureChance:: goToStat(SPEED) failed after re-entering Training screen.")
                return -1
            }

            throwIfStopped()
            val retried = game.imageUtils.findTrainingFailureChance(tries = 3, region = failureBubbleColumn(StatName.SPEED, CanonicalScreen.width, CanonicalScreen.height))
            if (retried == -1) {
                MessageLog.w(TAG, "[WARN] recoverAndRetryFailureChance:: Retry of findTrainingFailureChance still returned -1.")
            } else {
                MessageLog.i(TAG, "[TRAINING] Recovery succeeded. Failure chance detected on retry: $retried%.")
            }
            return retried
        }

        throwIfStopped()
        // If not doing single training and speed training isn't active, make it active.
        if (!singleTraining && !goToStat(StatName.SPEED)) {
            MessageLog.w(TAG, "[WARN] analyzeTrainings:: Skipping training due to not being able to confirm whether the bot is at the training screen.")
            return
        }

        // List to store all training analysis results for parallel processing.
        val analysisResults = mutableListOf<TrainingAnalysisResult>()
        val isGrandmasters = GrandmastersScenario.matches(game.scenario)
        val gmFragmentAccumulator = GrandmastersTrainingFragmentAccumulator()

        // Speed is read first: a value still unreadable after the recovery below means the bot is not on the Training screen.
        // A single-training read does not know the selected facility yet and switched no tab, so it keeps the whole bottom half.
        val gateRegion = if (singleTraining) null else failureBubbleColumn(StatName.SPEED, CanonicalScreen.width, CanonicalScreen.height)
        var failureChance: Int = game.imageUtils.findTrainingFailureChance(tries = 3, region = gateRegion)
        if (failureChance == -1 && !singleTraining) {
            MessageLog.w(
                TAG,
                "[WARN] analyzeTrainings:: First failure chance detection failed all attempts. Attempting recovery by backing out to the Main screen and re-entering the Training screen.",
            )
            failureChance = recoverAndRetryFailureChance()
        }
        if (failureChance == -1) {
            MessageLog.w(TAG, "[WARN] analyzeTrainings:: Skipping training due to not being able to confirm whether or not the bot is at the Training screen.")
            return
        }
        val isWithinRegularThreshold = failureChance <= maximumFailureChance
        val isWithinRiskyThreshold = enableRiskyTraining && failureChance <= riskyTrainingMaxFailureChance
        val isFinals = campaign.checkFinals()
        // Speed's value only feeds the rest decision at the end; every facility is read, so a low-failure one (usually Wit) can still train.
        val speedOverLimit = !(test || isWithinRegularThreshold || isWithinRiskyThreshold || isFinals || ignoreFailureChance)
        if (!test) {
            if (isWithinRegularThreshold) {
                MessageLog.i(TAG, "[TRAINING] $failureChance% within acceptable range of $maximumFailureChance%. Proceeding to acquire all other percentages and total stat increases...")
            } else if (isWithinRiskyThreshold) {
                MessageLog.i(
                    TAG,
                    "[TRAINING] $failureChance% exceeds regular threshold ($maximumFailureChance%) but is within risky training threshold ($riskyTrainingMaxFailureChance%). Proceeding to acquire all other percentages and total stat increases...",
                )
            } else if (ignoreFailureChance) {
                MessageLog.i(TAG, "[TRAINING] Flag set to ignore failure chance. Proceeding to acquire all other percentages and total stat increases...")
            } else if (isFinals) {
                MessageLog.i(TAG, "[TRAINING] $failureChance% exceeds thresholds but it is the Finals. Ignoring and proceeding to acquire all other percentages and total stat increases...")
            } else {
                MessageLog.i(TAG, "[TRAINING] $failureChance% exceeds every failure chance limit. Reading every training before deciding whether to rest...")
            }
        }

        // No early tap-and-return for hints: it bypassed the failure-rate, energy and blacklist gates every other training respects.
        // Hints are detected per stat below, processAnalysisResults() drops trainings over the failure threshold, and
        // selectBestTrainingWithHintPriority() then prefers a surviving hinted one.

        // Now analyze each stat. Track all spawned analysis/wait workers so aborted or interrupted scans join them cleanly.
        var scanAborted = false
        val spawnedWorkers = mutableListOf<Thread>()
        var scanCompletedNormally = false
        try {
            runTrainingFacilityScan(StatName.entries, ::trainingStopRequested) { statName ->
            if (!test && statName in blacklist) {
                MessageLog.i(TAG, "[TRAINING] Skipping $statName training due to being blacklisted.")
                return@runTrainingFacilityScan true
            }

            // Keep iterating until the current training is found.
            if (singleTraining) {
                val iconTrainingHeader = iconTrainingHeaders[statName]!!
                if (!iconTrainingHeader.check(game.imageUtils)) {
                    return@runTrainingFacilityScan true
                }
                MessageLog.i(TAG, "[TRAINING] The $statName training is currently selected on the screen.")
            }

            // Only go to a different stat if we aren't doing single training.
            if (!singleTraining && !goToStat(statName)) {
                MessageLog.e(TAG, "[ERROR] analyzeTrainings:: Failed to click training button for $statName. Aborting training...")
                scanAborted = true
                return@runTrainingFacilityScan false
            }

            // Check if the currently selected training is restricted.
            if (LabelTrainingCannotPerform.check(game.imageUtils)) {
                MessageLog.i(TAG, "[TRAINING] The currently selected $statName training is restricted and cannot be performed.")
                restrictedTrainingNames.add(statName)
                return@runTrainingFacilityScan true
            }

            // Get bitmaps and locations before starting threads to make them safe for parallel processing.
            // The failure bubble is still tweening in when the tab header shows, and the threads below must not recapture (the next
            // tab is tapped while they run), so the frame is recaptured here until the bubble's label is found on the frame itself.
            val settleStart = System.currentTimeMillis()
            var captures = 0
            val (sourceBitmap, failureChanceLocation) =
                captureSettledFailureChanceFrame(
                    capture = {
                        captures++
                        game.imageUtils.getSourceBitmap()
                    },
                    locate = { LabelTrainingFailureChance.findImageWithBitmap(game.imageUtils, it, failureBubbleColumn(statName, CanonicalScreen.width, CanonicalScreen.height)) },
                    nowMs = { System.currentTimeMillis() },
                    pause = { game.wait(0.1, skipWaitingForLoading = true) },
                    settle = { game.wait(FAILURE_BUBBLE_SETTLE_S, skipWaitingForLoading = true) },
                    isStopped = ::trainingStopRequested,
                )
            val settleMs = System.currentTimeMillis() - settleStart
            // [GC_TELEMETRY] Dev-only, debug-gated: persist this facility's analysis frame so the "+N" gain reads can be measured offline.
            // Taps nothing, does not touch scoring, and reuses the frame captured above.
            GrandConcertTelemetry.captureTrainingFacility(game, statName, sourceBitmap)
            val skillPointsLocation = LabelStatTableHeaderSkillPoints.find(game.imageUtils).first

            // Record start time for elapsed time measurement.
            val startTime = System.currentTimeMillis()

            // Unified approach: always use result object and start threads the same way.
            // Use CountDownLatch to run the operations in parallel to cut down on processing time.
            // Note: For parallel processing, Spirit Explosion Gauge is handled synchronously for Unity Cup, so latch count is 4.
            // For singleTraining, Spirit Explosion Gauge runs in a thread for Unity Cup, so latch count is 5.
            val latch = CountDownLatch(if (singleTraining && game.scenario == "Unity Cup") 5 else 4)

            // Create result object to store analysis state.
            val result =
                TrainingAnalysisResult(
                    name = statName,
                    latch = latch,
                    startTime = startTime,
                )

            if (GrandConcertScenario.matches(game.scenario)) {
                // The selected facility's "+N" preview is on screen now, so each visit contributes its own (type, amount) and the loop
                // assembles the turn's income matrix without extra navigation.
                val panel = gcTrainingReader.readFacilityPanel(sourceBitmap)
                if (panel != null) {
                    result.performanceGains = panel.gains
                    if (gcTurnBalances == null && panel.balances.values.any { it != null }) {
                        gcTurnBalances = panel.balances
                    }
                }
            }
            if (GrandmastersScenario.matches(game.scenario)) {
                campaign.onTrainingFacilityAnalyzed(statName, StatName.entries.indexOf(statName), sourceBitmap)
            }

            if (isGrandmasters) {
                // Read all five facility fragment badges off the already-captured settled frame and merge across
                // tab switches so the initially-selected tab recovers its stat icon once another tab is tapped.
                val frameSampler = SparkPixelSampler { x, y -> sourceBitmap.getPixel(x, y) }
                val frameFragments =
                    readGrandmastersTrainingFragments(
                        sampler = frameSampler,
                        width = sourceBitmap.width,
                        height = sourceBitmap.height,
                        selectedIndex = statName.ordinal,
                    )
                gmFragmentAccumulator.addFrame(frameFragments, selectedStat = statName)
            }

            // For Unity Cup in parallel mode, run Spirit Explosion Gauge analysis synchronously before moving to next training.
            // This ensures if retry is needed, it can take a new screenshot while still on the correct training.
            // For singleTraining mode, handle it in a thread like the other analyses.
            if (game.scenario == "Unity Cup" && BotService.isRunning && !singleTraining) {
                val startTimeSpiritGauge = System.currentTimeMillis()
                val gaugeResult = game.imageUtils.analyzeSpiritExplosionGauges(sourceBitmap)
                if (gaugeResult != null) {
                    result.numSpiritGaugesCanFill = gaugeResult.numGaugesCanFill
                    result.numSpiritGaugesReadyToBurst = gaugeResult.numGaugesReadyToBurst
                } else {
                    result.numSpiritGaugesCanFill = 0
                    result.numSpiritGaugesReadyToBurst = 0
                }
                Log.d(TAG, "[DEBUG] analyzeTrainings:: Total time to analyze Spirit Explosion Gauge for $statName: ${System.currentTimeMillis() - startTimeSpiritGauge}ms")
            }

            // Check if bot is still running before starting parallel threads.
            throwIfStopped()

            // Thread 1: Determine stat gains.
            Thread {
                val startTimeStatGains = System.currentTimeMillis()
                try {
                    if (skillPointsLocation != null) {
                        val statGainResult = game.imageUtils.determineStatGainFromTraining(statName, sourceBitmap, skillPointsLocation)
                        result.statGains = statGainResult.statGains
                        result.statGainRowValues = statGainResult.rowValuesMap
                        result.correctedStats = statGainResult.correctedStats
                        result.goldStatGains = statGainResult.goldStats
                    } else {
                        MessageLog.w(TAG, "[WARN] analyzeTrainings:: Skill points location was not found during OCR. Skipping stat gain detection for $statName.")
                        result.statGains = StatName.entries.associateWith { 0 }.toMap()
                        result.statGainRowValues = emptyMap()
                        result.correctedStats = emptyList()
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "[ERROR] analyzeTrainings:: Error in determineStatGainFromTraining: ${e.stackTraceToString()}")
                    result.statGains = StatName.entries.associateWith { 0 }.toMap()
                    result.statGainRowValues = emptyMap()
                    result.correctedStats = emptyList()
                } finally {
                    latch.countDown()
                    val elapsedTime = System.currentTimeMillis() - startTimeStatGains
                    Log.d(TAG, "[DEBUG] analyzeTrainings:: Total time to determine stat gains for $statName: ${elapsedTime}ms")
                }
            }.also { spawnedWorkers.add(it); it.start() }

            // Thread 2: Find failure chance.
            Thread {
                val startTimeFailureChance = System.currentTimeMillis()
                try {
                    if (failureChanceLocation != null) {
                        result.failureChance = game.imageUtils.findTrainingFailureChance(sourceBitmap, failureChanceLocation)
                    } else {
                        MessageLog.w(TAG, "[WARN] analyzeTrainings:: Failure chance location was not found during OCR. Skipping failure chance detection for $statName.")
                        result.failureChance = -1
                    }
                } catch (e: Exception) {
                    MessageLog.e(TAG, "[ERROR] analyzeTrainings:: Error in findTrainingFailureChance: ${e.stackTraceToString()}")
                    result.failureChance = -1
                } finally {
                    latch.countDown()
                    val elapsedTime = System.currentTimeMillis() - startTimeFailureChance
                    Log.d(TAG, "[DEBUG] analyzeTrainings:: Total time to determine failure chance for $statName: ${elapsedTime}ms (frame settled in ${settleMs}ms over $captures capture(s))")
                }
            }.also { spawnedWorkers.add(it); it.start() }

            // Thread 3: Analyze relationship bars.
            Thread {
                val startTimeRelationshipBars = System.currentTimeMillis()
                try {
                    result.relationshipBars = game.imageUtils.analyzeRelationshipBars(sourceBitmap, statName, game.scenario)
                    // Count rainbow trainings directly from the glowing support face circles rather than inferring from an orange relationship bar, which also fired on maxed
                    // supports that were not actually glowing.
                    result.numRainbow = game.imageUtils.countRainbowTrainings(sourceBitmap)
                } catch (e: Exception) {
                    Log.e(TAG, "[ERROR] analyzeTrainings:: Error in analyzeRelationshipBars: ${e.stackTraceToString()}")
                    result.relationshipBars = arrayListOf()
                } finally {
                    latch.countDown()
                    val elapsedTime = System.currentTimeMillis() - startTimeRelationshipBars
                    Log.d(TAG, "[DEBUG] analyzeTrainings:: Total time to analyze relationship bars for $statName: ${elapsedTime}ms")
                }
            }.also { spawnedWorkers.add(it); it.start() }

            // Thread 4: Detect skill hints.
            Thread {
                val startTimeSkillHints = System.currentTimeMillis()
                try {
                    val skillHintLocations: ArrayList<Point> =
                        IconStatSkillHint.findAll(
                            game.imageUtils,
                            sourceBitmap = sourceBitmap,
                            region = game.imageUtils.regionTopHalf,
                        )
                    result.numSkillHints = skillHintLocations.size
                } catch (e: Exception) {
                    Log.e(TAG, "[ERROR] analyzeTrainings:: Error in skill hint detection: ${e.stackTraceToString()}")
                    result.numSkillHints = 0
                } finally {
                    latch.countDown()
                    val elapsedTime = System.currentTimeMillis() - startTimeSkillHints
                    Log.d(TAG, "[DEBUG] analyzeTrainings:: Total time to detect skill hints for $statName: ${elapsedTime}ms")
                }
            }.also { spawnedWorkers.add(it); it.start() }

            // Thread 5: Analyze Spirit Explosion Gauges (Unity Cup only, singleTraining mode only).
            if (game.scenario == "Unity Cup" && singleTraining) {
                Thread {
                    val startTimeSpiritGauge = System.currentTimeMillis()
                    try {
                        val gaugeResult = game.imageUtils.analyzeSpiritExplosionGauges(sourceBitmap)
                        if (gaugeResult != null) {
                            result.numSpiritGaugesCanFill = gaugeResult.numGaugesCanFill
                            result.numSpiritGaugesReadyToBurst = gaugeResult.numGaugesReadyToBurst
                        }
                    } catch (e: Exception) {
                        Log.e(TAG, "[ERROR] analyzeTrainings:: Error in Spirit Explosion Gauge analysis: ${e.stackTraceToString()}")
                        result.numSpiritGaugesCanFill = 0
                        result.numSpiritGaugesReadyToBurst = 0
                    } finally {
                        latch.countDown()
                        Log.d(TAG, "[DEBUG] analyzeTrainings:: Total time to analyze Spirit Explosion Gauge for $statName: ${System.currentTimeMillis() - startTimeSpiritGauge}ms")
                    }
                }.also { spawnedWorkers.add(it); it.start() }
            }

            // OCR the displayed training level (1-5) for this stat while its panel is on screen.
            // Skipped during Pre-Debut, Junior, and Summer since the level boost only fires in
            // Year 2+ Stat Efficiency scoring, and Summer forces every training to Lvl 5 (the
            // boost would equalize across stats anyway). Runs inline since a single ~200ms OCR
            // call doesn't justify a fifth analysis thread.
            if (enableTrainingLevelWeighting && !campaign.date.bIsPreDebut && campaign.date.year != DateYear.JUNIOR && !campaign.date.isSummer()) {
                val energyAnchor =
                    cachedEnergyLocation ?: run {
                        val located = LabelEnergy.find(game.imageUtils).first
                        if (located != null) {
                            cachedEnergyLocation = located
                        }
                        located
                    }
                if (energyAnchor != null) {
                    val detectedLevel = game.imageUtils.extractTrainingLevel(sourceBitmap, energyAnchor)
                    result.trainingLevel = detectedLevel
                    if (detectedLevel == null) {
                        MessageLog.w(TAG, "[WARN] analyzeTrainings:: Training level OCR failed for $statName. Falling back to no level boost.")
                    } else {
                        MessageLog.i(TAG, "[TRAINING] $statName training level detected as Lvl $detectedLevel.")
                    }
                } else {
                    MessageLog.w(TAG, "[WARN] analyzeTrainings:: Failed to locate Energy label anchor for training level OCR. Falling back to no level boost.")
                }
            }

            // Branch on singleTraining vs parallel processing.
            if (singleTraining) {
                // For singleTraining, wait here and process immediately.
                try {
                    latch.await(3, TimeUnit.SECONDS)
                } catch (e: InterruptedException) {
                    throw e
                } finally {
                    val elapsedTime = System.currentTimeMillis() - startTime
                    Log.d(TAG, "[DEBUG] analyzeTrainings:: Total time for $statName training analysis: ${elapsedTime}ms")
                    MessageLog.i(TAG, "[TRAINING] All 5 stat regions processed for $statName training. Results: ${result.statGains.toSortedMap(compareBy { it.ordinal })}")
                }
                throwIfStopped()

                applyContextualStatGainBoost(result)
                MessageLog.i(TAG, "[TRAINING] Contextually boosted results: ${result.statGains.toSortedMap(compareBy { it.ordinal })}")
                if (isGrandmasters) {
                    result.gmFragment = gmFragmentAccumulator.resolve()[result.name]
                    result.hasGroupSupport = hasGroupSupportBar(result.relationshipBars)
                    if (result.hasGroupSupport) campaign.onGroupSupportObserved()
                }

                // Determine which failure chance threshold to use.
                val effectiveFailureChance =
                    if (enableRiskyTraining) {
                        riskyTrainingMaxFailureChance
                    } else {
                        maximumFailureChance
                    }

                // Another facility's value says nothing about this one, so an unread failure chance leaves the training out.
                if (result.failureChance == -1) {
                    MessageLog.w(TAG, "[TRAINING] Skipping $statName training: unreadable failure chance.")
                    skippedTrainingMap[statName] = result.toSkippedOption(SKIP_UNREADABLE_FAILURE_CHANCE)
                    return@runTrainingFacilityScan true
                }

                // For Risky Training, filter out trainings that exceed the effective failure chance threshold or do not meet the minimum main stat gain threshold.
                val mainStatGain = result.statGains[result.name] ?: 0
                if (!test && !ignoreFailureChance && result.failureChance > effectiveFailureChance) {
                    MessageLog.i(
                        TAG,
                        "[TRAINING] Skipping $statName training due to failure chance (${result.failureChance}%) exceeding the effective failure chance threshold ($effectiveFailureChance%).",
                    )
                    return@runTrainingFacilityScan true
                }

                if (!test && ignoreFailureChance && result.failureChance > effectiveFailureChance && mainStatGain < 30) {
                    MessageLog.i(
                        TAG,
                        "[TRAINING] Skipping $statName training with Good-Luck Charm because main stat gain ($mainStatGain) is less than 30 and failure chance (${result.failureChance}%) is risky.",
                    )
                    return@runTrainingFacilityScan true
                }
                if (!test && enableRiskyTraining && mainStatGain < riskyTrainingMinStatGain) {
                    MessageLog.i(TAG, "[TRAINING] Skipping $statName training due to main stat gain ($mainStatGain) not meeting minimum threshold ($riskyTrainingMinStatGain).")
                    return@runTrainingFacilityScan true
                }

                val newTraining =
                    TrainingOption(
                        name = result.name,
                        statGains = result.statGains,
                        correctedStats = result.correctedStats,
                        failureChance = result.failureChance,
                        relationshipBars = result.relationshipBars,
                        numRainbow = result.numRainbow,
                        numSpiritGaugesCanFill = result.numSpiritGaugesCanFill,
                        numSpiritGaugesReadyToBurst = result.numSpiritGaugesReadyToBurst,
                        numSkillHints = result.numSkillHints,
                        trainingLevel = result.trainingLevel,
                        performanceGains = result.performanceGains,
                        gmFragment = result.gmFragment,
                        hasGroupSupport = result.hasGroupSupport,
                    )
                trainingMap[result.name] = newTraining
                if (isGrandmasters) {
                    MessageLog.i(TAG, "[TRAINING] [GM_OFFERS] ${formatGrandmastersOffersSummary(mapOf(newTraining.name to newTraining))}")
                }
                return@runTrainingFacilityScan false
            } else {
                // For parallel processing, store result for later processing.
                analysisResults.add(result)
                return@runTrainingFacilityScan true
            }
        }
        if (scanAborted) return

        // For parallel processing, wait for all analyses and process results.
        if (!singleTraining && analysisResults.isNotEmpty()) {
            // Wait for all analysis threads to complete in parallel with 10s timeout.
            val waitThreads =
                analysisResults.map { result ->
                    Thread {
                        try {
                            // Check if bot is still running before waiting.
                            if (trainingStopRequested()) {
                                return@Thread
                            }
                            result.latch.await(10, TimeUnit.SECONDS)
                        } catch (e: InterruptedException) {
                            Log.e(TAG, "[ERROR] analyzeTrainings:: Parallel training analysis timed out for ${result.name}")
                            Thread.currentThread().interrupt()
                        } finally {
                            val elapsedTime = System.currentTimeMillis() - result.startTime
                            Log.d(TAG, "[DEBUG] analyzeTrainings:: Total time for ${result.name} training analysis: ${elapsedTime}ms")
                        }
                    }
                }

            // Start all wait threads concurrently.
            waitThreads.forEach {
                spawnedWorkers.add(it)
                it.start()
            }
            // Join all wait threads to ensure completion.
            throwIfStopped()
            waitThreads.forEach { it.join() }
            throwIfStopped()

            // Apply secondary stat gain boosts based on context for all results before caching.
            val mergedGmFragments = if (isGrandmasters) gmFragmentAccumulator.resolve() else emptyMap()
            for (result in analysisResults) {
                applyContextualStatGainBoost(result)
                if (isGrandmasters) {
                    result.gmFragment = mergedGmFragments[result.name]
                    result.hasGroupSupport = hasGroupSupportBar(result.relationshipBars)
                    if (result.hasGroupSupport) campaign.onGroupSupportObserved()
                }
            }

            normalizeFailureChances(analysisResults)

            // Process results and populate training maps.
            processAnalysisResults(analysisResults, ignoreFailureChance, isIrregularEvaluation, test)

            // Store analysis results in cache for reuse during the same turn.
            // Also store the flags under which this cache was produced so any subsequent call that
            // requests different flags will treat it as a cache miss (see analyzeTrainings entry).
            if (!test && !singleTraining) {
                cachedAnalysisResults = analysisResults.toList()
                cachedIgnoreFailureChance = ignoreFailureChance
                cachedSpeedOverLimit = speedOverLimit
                cachedAnalysisTurn = campaign.date.day
            }
        }
        scanCompletedNormally = true
        } finally {
            joinAnalysisWorkers(spawnedWorkers, interruptWorkers = !scanCompletedNormally)
        }

        markRestIfNoTrainingSurvived(speedOverLimit)

        if (singleTraining) {
            MessageLog.v(TAG, "[TRAINING] Process to analyze the singular Training complete.")
        } else {
            MessageLog.v(TAG, "[TRAINING] Process to analyze all 5 Trainings complete.")
        }
    }

    /**
     * Processes a list of training analysis results and populates the training maps based on thresholds and settings.
     *
     * @param results The list of [TrainingAnalysisResult] to process.
     * @param ignoreFailureChance Whether to ignore the failure chance check.
     * @param isIrregularEvaluation Whether this analysis is for an irregular training evaluation.
     * @param test Whether the analysis is being performed for testing.
     */
    private fun processAnalysisResults(results: List<TrainingAnalysisResult>, ignoreFailureChance: Boolean, isIrregularEvaluation: Boolean, test: Boolean) {
        // Clear maps to ensure fresh results if reusing cached analysis.
        trainingMap.clear()
        skippedTrainingMap.clear()

        // Process results and output logs in training order.
        val isGrandmasters = isGrandmastersScenario(game)
        val currentStatsSnapshot = if (isGrandmasters) currentStatsOrEmpty(campaign) else emptyMap()
        for (result in results) {
            // Check if risky training logic should apply based on effective gain (GM) or main stat gain.
            val mainStatGain: Int =
                if (isGrandmasters) {
                    effectiveRiskyStatGain(result.name, result.statGains, currentStatsSnapshot, riskyTrainingMinStatGain)
                } else {
                    result.statGains[result.name] ?: 0
                }
            val effectiveFailureChance =
                effectiveFailureChanceLimit(
                    mainStatGain = mainStatGain,
                    maximumFailureChance = maximumFailureChance,
                    enableRiskyTraining = enableRiskyTraining,
                    riskyTrainingMinStatGain = riskyTrainingMinStatGain,
                    riskyTrainingMaxFailureChance = riskyTrainingMaxFailureChance,
                )

            // A training whose failure chance could not be read is left out, also when a Good-Luck Charm would be used: the charm
            // check reads the failure chance, and another facility's value can let a 32% facility train as 1%.
            if (!test && result.failureChance < 0) {
                MessageLog.w(TAG, "[TRAINING] Skipping ${result.name} training: unreadable failure chance.")
                skippedTrainingMap[result.name] = result.toSkippedOption(SKIP_UNREADABLE_FAILURE_CHANCE)
                continue
            }

            // Filter out trainings that exceed the effective failure chance threshold.
            if (!test && !ignoreFailureChance && result.failureChance > effectiveFailureChance) {
                val skipReason =
                    if (enableRiskyTraining && mainStatGain >= riskyTrainingMinStatGain) {
                        MessageLog.i(
                            TAG,
                            "[TRAINING] Skipping ${result.name} training due to failure chance (${result.failureChance}%) exceeding risky threshold ($riskyTrainingMaxFailureChance%) despite high main stat gain of $mainStatGain.",
                        )
                        "$SKIP_HIGH_FAILURE_CHANCE (risky)"
                    } else {
                        MessageLog.i(TAG, "[TRAINING] Skipping ${result.name} training due to failure chance (${result.failureChance}%) exceeding threshold ($maximumFailureChance%).")
                        SKIP_HIGH_FAILURE_CHANCE
                    }

                // Store the skipped training for logging purposes.
                val skippedTraining =
                    TrainingOption(
                        name = result.name,
                        statGains = result.statGains,
                        correctedStats = result.correctedStats,
                        failureChance = result.failureChance,
                        relationshipBars = result.relationshipBars,
                        numRainbow = result.numRainbow,
                        numSpiritGaugesCanFill = result.numSpiritGaugesCanFill,
                        numSpiritGaugesReadyToBurst = result.numSpiritGaugesReadyToBurst,
                        numSkillHints = result.numSkillHints,
                        trainingLevel = result.trainingLevel,
                        skipReason = skipReason,
                        gmFragment = result.gmFragment,
                        hasGroupSupport = result.hasGroupSupport,
                    )
                skippedTrainingMap[result.name] = skippedTraining
                continue
            }

            if (!test && ignoreFailureChance && result.failureChance > effectiveFailureChance && mainStatGain < minStatGainForCharm) {
                MessageLog.i(
                    TAG,
                    "[TRAINING] Skipping ${result.name} training with Good-Luck Charm because main stat gain ($mainStatGain) is less than $minStatGainForCharm and failure chance (${result.failureChance}%) is risky.",
                )

                // Store the skipped training for logging purposes.
                val skippedTraining =
                    TrainingOption(
                        name = result.name,
                        statGains = result.statGains,
                        correctedStats = result.correctedStats,
                        failureChance = result.failureChance,
                        relationshipBars = result.relationshipBars,
                        numRainbow = result.numRainbow,
                        numSpiritGaugesCanFill = result.numSpiritGaugesCanFill,
                        numSpiritGaugesReadyToBurst = result.numSpiritGaugesReadyToBurst,
                        numSkillHints = result.numSkillHints,
                        trainingLevel = result.trainingLevel,
                        skipReason = "low gain with charm",
                        gmFragment = result.gmFragment,
                        hasGroupSupport = result.hasGroupSupport,
                    )
                skippedTrainingMap[result.name] = skippedTraining
                continue
            }

            if (!test && isIrregularEvaluation) {
                // Irregular-training admission: on a free Classic/Senior turn, skip a voluntary race only for a training worth more than the race (decided by admitIrregularTraining).
                val baseline = SettingsHelper.getIntSetting("scenarioOverrides", "trackblazerIrregularTrainingMinStatGain", 30)
                val admitReason =
                    admitIrregularTraining(
                        name = result.name,
                        statGains = result.statGains,
                        relationshipBars = result.relationshipBars,
                        numRainbow = result.numRainbow,
                        numSkillHints = result.numSkillHints,
                        baseline = baseline,
                        year = campaign.date.year,
                        day = campaign.date.day,
                        currentMainStat = campaign.trainee.stats.asMap()[result.name] ?: 0,
                    )

                if (admitReason == null) {
                    MessageLog.i(TAG, "[TRAINING] Skipping ${result.name} for irregular training: not admitted (gain=$mainStatGain, baseline=$baseline).")

                    // Store the skipped training for logging purposes.
                    val skippedTraining =
                        TrainingOption(
                            name = result.name,
                            statGains = result.statGains,
                            correctedStats = result.correctedStats,
                            failureChance = result.failureChance,
                            relationshipBars = result.relationshipBars,
                            numRainbow = result.numRainbow,
                            numSpiritGaugesCanFill = result.numSpiritGaugesCanFill,
                            numSpiritGaugesReadyToBurst = result.numSpiritGaugesReadyToBurst,
                            numSkillHints = result.numSkillHints,
                            trainingLevel = result.trainingLevel,
                            skipReason = "irregular: not admitted",
                            gmFragment = result.gmFragment,
                            hasGroupSupport = result.hasGroupSupport,
                        )
                    skippedTrainingMap[result.name] = skippedTraining
                    continue
                }
                MessageLog.i(TAG, "[TRAINING] ${result.name} admitted for irregular training: $admitReason.")
            }

            val newTraining =
                TrainingOption(
                    name = result.name,
                    statGains = result.statGains,
                    correctedStats = result.correctedStats,
                    failureChance = result.failureChance,
                    relationshipBars = result.relationshipBars,
                    numRainbow = result.numRainbow,
                    numSpiritGaugesCanFill = result.numSpiritGaugesCanFill,
                    numSpiritGaugesReadyToBurst = result.numSpiritGaugesReadyToBurst,
                    numSkillHints = result.numSkillHints,
                    trainingLevel = result.trainingLevel,
                    performanceGains = result.performanceGains,
                    gmFragment = result.gmFragment,
                    hasGroupSupport = result.hasGroupSupport,
                )
            trainingMap[result.name] = newTraining
        }

        if (isGrandmastersScenario(game) && results.isNotEmpty()) {
            val allOptions = LinkedHashMap<StatName, TrainingOption>(StatName.entries.size)
            for (stat in StatName.entries) {
                (trainingMap[stat] ?: skippedTrainingMap[stat])?.let { allOptions[stat] = it }
            }
            if (allOptions.isNotEmpty()) {
                MessageLog.i(TAG, "[TRAINING] [GM_OFFERS] ${formatGrandmastersOffersSummary(allOptions)}")
            }
        }
    }

    /** Null-safe scenario check for `processAnalysisResults` and `exceedsFailureThreshold`, which reflection-based tests invoke on Unsafe-allocated instances. */
    private fun isGrandmastersScenario(activeGame: Game?): Boolean =
        activeGame != null && GrandmastersScenario.matches(activeGame.scenario)

    /** Null-safe stats snapshot for Unsafe-allocated test instances whose `campaign` or `trainee` may be uninitialized. */
    private fun currentStatsOrEmpty(activeCampaign: Campaign?): Map<StatName, Int> =
        activeCampaign?.trainee?.stats?.asMap().orEmpty()

    /**
     * Runs where a read completes: marks it [analysisCompleted], sets [needsEnergyRecovery] when Speed's first read was over every
     * limit and no facility survived [processAnalysisResults], and then logs each facility's failure chance once so these rests can be counted.
     */
    private fun markRestIfNoTrainingSurvived(speedOverLimit: Boolean) {
        analysisCompleted = true
        needsEnergyRecovery = speedOverLimit && trainingMap.isEmpty()
        if (!needsEnergyRecovery) return
        val read =
            skippedTrainingMap.values.sortedBy { it.name.ordinal }.joinToString(", ") {
                val failureChance = if (it.failureChance >= 0) "${it.failureChance}%" else "unread"
                "${it.name} $failureChance (${it.skipReason ?: "skipped"})"
            }
        MessageLog.i(TAG, "[TRAINING] No training is within its failure chance limit: ${read.ifEmpty { "none read" }}. Recovering instead of training.")
    }

    private fun normalizeFailureChances(results: List<TrainingAnalysisResult>) {
        val validResults = results.filter { it.failureChance >= 0 }
        if (validResults.size < 2) return

        val corrected = crossValidateFailureChances(validResults.map { it.name to it.failureChance }, campaign.trainee.energy)
        for (result in validResults) {
            val newValue = corrected[result.name] ?: continue
            if (newValue != result.failureChance) {
                MessageLog.w(
                    TAG,
                    "[WARN] normalizeFailureChances:: ${result.name} failure chance corrected from ${result.failureChance}% to $newValue% (cross-validated against the other facilities and the energy curve).",
                )
                result.failureChance = newValue
            }
        }
    }

    /**
     * Clears the current training analysis results from the cache.
     */
    /** Last non-empty analyzed trainings preserved across a post-item [clearAnalysisCache] so allowance commit still finds them. */
    private var lastAnalyzedTrainingSnapshot: Map<StatName, TrainingOption> = emptyMap()

    fun clearAnalysisCache() {
        Log.d(TAG, "[DEBUG] clearAnalysisCache:: Clearing the training analysis cache.")
        if (trainingMap.isNotEmpty() || skippedTrainingMap.isNotEmpty()) lastAnalyzedTrainingSnapshot = skippedTrainingMap.toMap() + trainingMap.toMap()
        cachedAnalysisResults = null
        cachedIgnoreFailureChance = false
        cachedSpeedOverLimit = false
        cachedAnalysisTurn = null
        trainingMap.clear()
        skippedTrainingMap.clear()
        restrictedTrainingNames.clear()
    }

    /**
     * Apply secondary stat gain boosts based on the current scenario and context.
     *
     * This method adjusts detected stat gains for specific scenarios like Trackblazer, where certain events or conditions provide predictable bonuses.
     *
     * @param result The [TrainingAnalysisResult] to update.
     */
    private fun applyContextualStatGainBoost(result: TrainingAnalysisResult) =
        applyContextualStatGainBoost(result, game.scenario, campaign.trainee.stats.asMap(), { getCurrentStatCap(it) })

    /** Failure chance for [statName] across accepted and skipped trainings (covering whistle forced picks from the rejected pool). */
    internal fun failureChanceFor(statName: StatName?): Int? =
        statName?.let { (trainingMap[it] ?: skippedTrainingMap[it])?.failureChance }

    /** True when [statName] in [trainingMap] or [skippedTrainingMap] has a failure chance above the active limit. */
    internal fun exceedsFailureThreshold(statName: StatName): Boolean {
        val option = trainingMap[statName] ?: skippedTrainingMap[statName] ?: return false
        val mainStatGain =
            if (isGrandmastersScenario(game)) {
                effectiveRiskyStatGain(statName, option.statGains, currentStatsOrEmpty(campaign), riskyTrainingMinStatGain)
            } else {
                option.statGains[statName] ?: 0
            }
        return exceedsFailureThreshold(
            failureChance = option.failureChance,
            mainStatGain = mainStatGain,
            maximumFailureChance = maximumFailureChance,
            enableRiskyTraining = enableRiskyTraining,
            riskyTrainingMinStatGain = riskyTrainingMinStatGain,
            riskyTrainingMaxFailureChance = riskyTrainingMaxFailureChance,
        )
    }

    private fun resolveLongGoalStaminaFloor(): LongGoalStaminaFloor? {
        if (game.scenario == "Trackblazer") return null
        val hasRecovery =
            hasUsableRecoveryForGoalFloor(
                ownedSkillNames = campaign.trainee.ownedSkillNames,
                racingStrategySetting = racingStrategySetting,
                traineeRunningStyle = campaign.trainee.runningStyle,
                skillDataOf = { game.skillDatabase.getSkillData(it) },
            )
        return resolveLongGoalStaminaFloor(
            scenario = game.scenario,
            goalChainFacts = campaign.goalChainFacts,
            traineeName = campaign.trainee.name,
            currentTurn = campaign.date.day,
            hasUsableRecovery = hasRecovery,
        )
    }

    /**
     * Recommend the best training option based on the current scoring mode and game state.
     *
     * This method implements a multi-stage recommendation system:
     * 1. **Unity Cup Rule**: Prioritizes Spirit Explosion gauges for the Unity Cup scenario.
     * 2. **Early Game Rule**: Focuses on relationship building during the Pre-Debut and Junior Year.
     * 3. **Mid/Late Game Rule**: Uses ratio-based stat efficiency scoring for Year 2 and beyond.
     *
     * @param forceSelection If true, the best training option will be selected even if it exceeds the failure chance threshold.
     * @param allowGoalFloorRest If true, [goalFloorRest] may return null and leave [goalFloorRestPending] set; only [handleTrainingWithOutcome] acts on it.
     * @return The name of the recommended training option, or null if no suitable option is found.
     */
    fun recommendTraining(
        forceSelection: Boolean = false,
        isIrregularEvaluation: Boolean = false,
        allowGoalFloorRest: Boolean = false,
        allowGmWeakWitRecovery: Boolean = false,
    ): StatName? {
        goalFloorRestPending = false
        gmWeakWitRecoveryPending = false
        lastGoalFloorOverridden = false

        // Build skillHintsPerLocation from the training map.
        val skillHintsPerLocation: Map<StatName, Int> = StatName.entries.associateWith { trainingMap[it]?.numSkillHints ?: 0 }

        // Grand Concert: assemble the point context and log the turn's income matrix so the bias is auditable.
        val grandConcertPoints = campaign.grandConcertPointContext(gcTurnBalances)
        if (grandConcertPoints != null) {
            val gainsLine =
                StatName.entries.joinToString(" ") { stat ->
                    val gains = trainingMap[stat]?.performanceGains
                    val text =
                        if (gains.isNullOrEmpty()) {
                            "-"
                        } else {
                            gains.entries.joinToString(",") { "${it.key.displayName.take(2)}+${it.value ?: "?"}" }
                        }
                    "$stat=$text"
                }
            val balancesLine =
                PerformancePointType.entries.joinToString(" ") {
                    "${it.displayName.take(2)}=${grandConcertPoints.balances[it] ?: "?"}/${grandConcertPoints.caps[it]}"
                }

            fun demandStr(m: Map<PerformancePointType, Int>): String =
                m.entries.joinToString(",") { "${it.key.displayName.take(2)}:${it.value}" }.ifEmpty { "none" }
            MessageLog.i(
                TAG,
                "[TRAINING] [GC_POINTS] $balancesLine | $gainsLine | songs=${grandConcertPoints.songsBoughtThisCycle}/" +
                    "${grandConcertPoints.purchasedFloor} concertIn=${grandConcertPoints.turnsUntilConcert} " +
                    "demand=[song:${demandStr(grandConcertPoints.currentSongDemand)} " +
                    "gate:${demandStr(grandConcertPoints.gateTechniqueDemand)} " +
                    "next-song:${demandStr(grandConcertPoints.nextSongDemand)}] " +
                    "deficit=${demandStr(grandConcertPoints.deficit)} " +
                    "biasArmed=${grandConcertPoints.biasArmed} pace=${grandConcertPoints.behindPace} " +
                    "total=${grandConcertPoints.behindTotalTarget} " +
                    "careerSongs=${grandConcertPoints.songsBoughtThisCareer}/${grandConcertPoints.expectedSongsByNow}",
            )
        }

        val currentStatsMap = campaign.trainee.stats.asMap()
        val statTargetsMap = campaign.trainee.getStatTargetsByDistance()
        val gmPolicyContext =
            if (GrandmastersScenario.matches(game.scenario)) {
                campaign.grandmastersPolicyContext(currentStats = currentStatsMap, statTargets = statTargetsMap)
            } else {
                null
            }
        val grandmastersFragments =
            if (gmPolicyContext == null) {
                campaign.grandmastersFragmentContext()?.also {
                    MessageLog.i(TAG, formatGrandmastersFragmentsLog(it))
                }
            } else {
                null
            }

        // Build a TrainingConfig using the current game state for use with companion object scoring functions.
        val trainingConfig =
            TrainingConfig(
                currentStats = currentStatsMap,
                statPrioritization = statPrioritization,
                statTargets = statTargetsMap,
                currentDate = campaign.date,
                scenario = game.scenario,
                enableRainbowTrainingBonus = enableRainbowTrainingBonus,
                focusOnSparkStatTarget = focusOnSparkStatTarget,
                blacklist = blacklist,
                disableTrainingOnMaxedStat = disableTrainingOnMaxedStat,
                trainingOptions = trainingMap.values.toList(),
                skillHintsPerLocation = skillHintsPerLocation,
                enableTrainingLevelWeighting = enableTrainingLevelWeighting,
                enablePrioritizeNearMaxFriendship = enablePrioritizeNearMaxFriendship,
                statsTrainedOverBuffer = statsTrainedOverBuffer,
                grandConcertPoints = grandConcertPoints,
                longGoalStaminaFloor = resolveLongGoalStaminaFloor(),
                grandmastersFragments = grandmastersFragments,
                grandmastersContext = gmPolicyContext,
            )

        // Compute scores and determine the best training option.
        val scoringMode: String
        val baseTrainingScores: Map<TrainingOption, Double>
        val baseSkippedScores: Map<TrainingOption, Double>
        val isJuniorFriendshipMode: Boolean
        if (game.scenario == "Unity Cup" && campaign.date.year < DateYear.SENIOR) {
            // Unity Cup (Year < 3): Use Spirit Explosion Gauge priority system.
            scoringMode = "Unity Cup (Spirit Gauge)"
            isJuniorFriendshipMode = false
            baseTrainingScores = trainingMap.values.associateWith { scoreUnityCupTraining(trainingConfig, it) }
            baseSkippedScores = skippedTrainingMap.values.associateWith { scoreUnityCupTraining(trainingConfig, it) }
        } else if (campaign.date.bIsPreDebut || campaign.date.year == DateYear.JUNIOR) {
            // Junior Year: Focus on building relationship bars.
            scoringMode = "Friendship (Pre-Debut/Junior)"
            isJuniorFriendshipMode = true
            baseTrainingScores = trainingMap.values.associateWith { scoreFriendshipTraining(it, trainingConfig.scenario) }
            baseSkippedScores = skippedTrainingMap.values.associateWith { scoreFriendshipTraining(it, trainingConfig.scenario) }
        } else {
            // For Year 2+ as a fallback, use ratio-based stat efficiency scoring.
            scoringMode = "Stat Efficiency (Year 2+)"
            isJuniorFriendshipMode = false
            baseTrainingScores = trainingMap.values.associateWith { calculateRawTrainingScore(trainingConfig, it) }
            baseSkippedScores = skippedTrainingMap.values.associateWith { calculateRawTrainingScore(trainingConfig, it) }
        }

        val (trainingScores, gmTrainingBreakdowns) =
            applyGrandmastersScoreAdjustments(trainingConfig, baseTrainingScores, isJuniorFriendshipMode)
        val (skippedScores, _) =
            applyGrandmastersScoreAdjustments(trainingConfig, baseSkippedScores, isJuniorFriendshipMode)
        if (gmTrainingBreakdowns.isNotEmpty()) {
            val summary =
                StatName.entries.mapNotNull { stat ->
                    val b = gmTrainingBreakdowns[stat] ?: return@mapNotNull null
                    val opt = trainingMap[stat] ?: return@mapNotNull null
                    val base = baseTrainingScores[opt]
                    val adj = trainingScores[opt]
                    val scoreShift =
                        if (base != null && adj != null && base.isFinite() && adj.isFinite()) {
                            String.format(Locale.US, "%.2f->%.2f", base, adj)
                        } else {
                            "excl"
                        }
                    "$stat($scoreShift,${b.decisionReason})"
                }.joinToString(" | ")
            if (summary.isNotEmpty()) {
                MessageLog.i(TAG, "[TRAINING] [GM_POLICY] $summary")
            }
        }

        // Apply hint priority after scoring, except in GM Junior. Only gate-passing offers compete (#372).
        val scored: TrainingOption? = selectScoredTraining(trainingConfig, trainingScores, enablePrioritizeSkillHints)
        val goalFloorPick: TrainingOption? = goalFloorOverride(trainingConfig, trainingScores, scored)
        lastGoalFloorOverridden = goalFloorPick != null
        val gatePassingBest: TrainingOption? = goalFloorPick ?: scored
        goalFloorRestPending =
            allowGoalFloorRest && goalFloorRestFailedDay != campaign.date.day &&
            goalFloorRest(trainingConfig, skippedTrainingMap[StatName.STAMINA], gatePassingBest, campaign.trainee.energy)
        val gmWeakWitRecoveryDecision =
            if (allowGmWeakWitRecovery && !goalFloorRestPending && gatePassingBest != null) {
                GrandmastersPolicy.evaluateWeakWitRecovery(
                    config = trainingConfig,
                    eligibleOptions = trainingMap.values,
                    skippedOptions = skippedTrainingMap.values,
                    selected = gatePassingBest,
                    selectedScore = trainingScores[gatePassingBest] ?: 0.0,
                    energy = campaign.trainee.energy,
                    restrictedStats = restrictedTrainingNames,
                    forceSelection = forceSelection,
                    recoveryFailedToday = gmWeakWitRecoveryFailedDay == campaign.date.day || goalFloorRestFailedDay == campaign.date.day,
                )
            } else {
                null
            }
        gmWeakWitRecoveryPending = gmWeakWitRecoveryDecision?.shouldRecover == true
        val best: TrainingOption? = if (goalFloorRestPending || gmWeakWitRecoveryPending) null else gatePassingBest
        if (gmWeakWitRecoveryPending && gmWeakWitRecoveryDecision != null) {
            val blocked = gmWeakWitRecoveryDecision.highFailurePhysicals.joinToString(",")
            MessageLog.i(
                TAG,
                "[TRAINING] [GM_RECOVERY] day=${campaign.date.day} energy=${campaign.trainee.energy} " +
                    "reason=${gmWeakWitRecoveryDecision.reason} witGain=${gmWeakWitRecoveryDecision.spdPlusWitGain} " +
                    "sup=${gmWeakWitRecoveryDecision.supportCount} rainbow=${gmWeakWitRecoveryDecision.numRainbow} " +
                    "blocked=[$blocked] -> recoverEnergy",
            )
        }
        if (goalFloorRestPending) {
            trainingConfig.longGoalStaminaFloor?.let { floor ->
                val skippedStamina = skippedTrainingMap[StatName.STAMINA]
                MessageLog.i(
                    TAG,
                    "[TRAINING] [GOAL_FLOOR] ${floor.raceName} ${floor.distanceMeters}m at turn ${floor.goalTurn}: Stamina " +
                        "${trainingConfig.currentStats[StatName.STAMINA] ?: 0} is below the floor ${floor.floor} (full ${floor.fullFloor}) and STAMINA " +
                        "(+${skippedStamina?.statGains?.get(StatName.STAMINA) ?: 0}) is over the failure chance limit at ${skippedStamina?.failureChance}% " +
                        "(Energy ${campaign.trainee.energy}), resting instead of ${gatePassingBest?.name}.",
                )
            }
        }
        if (goalFloorPick != null) {
            trainingConfig.longGoalStaminaFloor?.let { floor ->
                MessageLog.i(
                    TAG,
                    "[TRAINING] [GOAL_FLOOR] ${floor.raceName} ${floor.distanceMeters}m at turn ${floor.goalTurn}: Stamina " +
                        "${trainingConfig.currentStats[StatName.STAMINA] ?: 0} is below the floor ${floor.floor} (full ${floor.fullFloor}), " +
                        "taking ${goalFloorPick.name} (+${goalFloorPick.statGains[StatName.STAMINA] ?: 0} STA, +${goalFloorPick.statGains[StatName.GUTS] ?: 0} GUTS) over ${scored?.name} " +
                        "(+${scored?.let { it.statGains[it.name] } ?: 0}).",
                )
            }
        }

        // Build and log training analysis results and selection reasoning.
        val finalScoringMode = if (isIrregularEvaluation) "Trackblazer (Irregular Training)" else scoringMode
        logSelectionReasoning(trainingConfig, finalScoringMode, trainingScores, skippedScores, best)

        // DecisionTracer: build the runner-up list only when a tracer is attached (it can exist in normal release play when factual
        // recording is enabled); the null-safe call skips the allocation otherwise.
        val tracer = campaign.decisionTracer

        if (goalFloorRestPending || gmWeakWitRecoveryPending) {
            lastSelectionSource = SelectionSource.ANALYSIS
            tracer?.recordTrainingSelection(
                selected = null,
                source = SelectionSource.ANALYSIS,
                reason = if (goalFloorRestPending) {
                    "goal floor: Stamina under ${trainingConfig.longGoalStaminaFloor?.floor} for ${trainingConfig.longGoalStaminaFloor?.raceName} " +
                        "and over the failure chance limit, resting instead of ${gatePassingBest?.name}"
                } else {
                    "gm weak-Wit recovery (${gmWeakWitRecoveryDecision?.reason}): energy=${campaign.trainee.energy}"
                },
                runnerUps = buildTracerRunnerUps(trainingScores, skippedScores, picked = null),
            )
            return null
        }

        if (best != null) {
            lastSelectionSource = SelectionSource.ANALYSIS
            tracer?.recordTrainingSelection(
                selected = best.name,
                source = SelectionSource.ANALYSIS,
                reason =
                    if (goalFloorPick != null) {
                        "goal floor: Stamina under ${trainingConfig.longGoalStaminaFloor?.floor} for ${trainingConfig.longGoalStaminaFloor?.raceName}, replaced ${scored?.name}"
                    } else {
                        "won analysis ($finalScoringMode) with score ${trainingScores[best]?.let { String.format("%.2f", it) } ?: "?"}"
                    },
                runnerUps = buildTracerRunnerUps(trainingScores, skippedScores, picked = best.name),
                pickedFailureChance = best.failureChance.takeIf { it >= 0 },
                pickedStatGains = best.statGains,
                pickedEvidence = trainingCandidateEvidence(best),
            )
            return best.name
        }

        // Analysis produced no winning training. Pick a fallback and log which branch fired so that
        // a downstream `Selected Training: X` is never preceded by an unexplained "no training selected".
        if (forceSelection) {
            val topSkipped = topForcedSkipped(skippedScores)
            if (topSkipped != null) {
                val pick = topSkipped.key
                val mainGain = pick.statGains[pick.name] ?: 0
                MessageLog.i(
                    TAG,
                    "[TRAINING] Analysis rejected all trainings. forceSelection=true → picking highest-scored REJECTED training: " +
                        "${pick.name} (score=${String.format("%.2f", topSkipped.value)}, fail=${pick.failureChance}%, mainGain=$mainGain). " +
                        "This selection will execute despite analysis rejection.",
                )
                lastSelectionSource = SelectionSource.FORCED_FROM_SKIPPED
                tracer?.recordTrainingSelection(
                    selected = pick.name,
                    source = SelectionSource.FORCED_FROM_SKIPPED,
                    reason = "analysis rejected all trainings; forced highest-scored skipped training (score=${String.format("%.2f", topSkipped.value)})",
                    runnerUps = buildTracerRunnerUps(trainingScores, skippedScores, picked = pick.name),
                    pickedFailureChance = pick.failureChance.takeIf { it >= 0 },
                    pickedStatGains = pick.statGains,
                    pickedEvidence = trainingCandidateEvidence(pick),
                )
                return pick.name
            }
            val defaulted = trainingMap.keys.firstOrNull { it !in blacklist }
            MessageLog.i(
                TAG,
                "[TRAINING] Analysis produced no scored entries. forceSelection=true → defaulting to first non-blacklisted training: ${defaulted ?: "none available"}.",
            )
            lastSelectionSource = SelectionSource.FORCED_DEFAULT
            val defaultEvidence = selectedTrainingEvidence(trainingMap, skippedTrainingMap, defaulted)
            tracer?.recordTrainingSelection(
                selected = defaulted,
                source = SelectionSource.FORCED_DEFAULT,
                reason = "analysis produced no scored entries; forced first non-blacklisted training",
                runnerUps = buildTracerRunnerUps(trainingScores, skippedScores, picked = null),
                pickedFailureChance = defaultEvidence.pickedFailureChance,
                pickedStatGains = defaultEvidence.pickedStatGains,
                pickedEvidence = defaultEvidence.pickedEvidence,
            )
            return defaulted
        }

        val unforced = trainingMap.keys.firstOrNull { it !in blacklist }
        MessageLog.i(
            TAG,
            "[TRAINING] Analysis returned no winning training. forceSelection=false → returning first non-blacklisted training: ${unforced ?: "none available"}. Caller decides whether to execute.",
        )
        lastSelectionSource = SelectionSource.UNFORCED_DEFAULT
        val unforcedEvidence = selectedTrainingEvidence(trainingMap, skippedTrainingMap, unforced)
        tracer?.recordTrainingSelection(
            selected = unforced,
            source = SelectionSource.UNFORCED_DEFAULT,
            reason = "analysis returned no winner; returning first non-blacklisted training for caller to handle",
            runnerUps = buildTracerRunnerUps(trainingScores, skippedScores, picked = null),
            pickedFailureChance = unforcedEvidence.pickedFailureChance,
            pickedStatGains = unforcedEvidence.pickedStatGains,
            pickedEvidence = unforcedEvidence.pickedEvidence,
        )
        return unforced
    }

    /**
     * Log detailed selection reasoning and training analysis results for debugging.
     *
     * This method combines scoring context, training details, and selection explanation into a single output.
     *
     * @param config The current [TrainingConfig] used for scoring.
     * @param scoringMode The name of the scoring algorithm that was used.
     * @param scores Map of training options to their calculated scores.
     * @param skippedScores Map of skipped training options to their calculated scores.
     * @param selected The training option that was selected, or null if none.
     */
    private fun logSelectionReasoning(config: TrainingConfig, scoringMode: String, scores: Map<TrainingOption, Double>, skippedScores: Map<TrainingOption, Double>, selected: TrainingOption?) {
        val sb = StringBuilder()
        sb.appendLine("\n========== Training Analysis Results ==========")

        // Show scoring context.
        sb.appendLine("Scoring Mode: $scoringMode")
        sb.appendLine("Current Date: ${campaign.date}")

        // Show current stats.
        val currentStats = config.currentStats
        sb.appendLine(
            "Current Stats: Speed=${currentStats[StatName.SPEED]}, Stam=${currentStats[StatName.STAMINA]}, Pow=${currentStats[StatName.POWER]}, Guts=${currentStats[StatName.GUTS]}, Wit=${currentStats[StatName.WIT]}",
        )

        // Show stat targets for context.
        val targets = config.statTargets
        val preferredDistance = campaign.trainee.trackDistance
        sb.appendLine(
            "Stat Targets ($preferredDistance): Speed=${targets[StatName.SPEED]}, Stam=${targets[StatName.STAMINA]}, Pow=${targets[StatName.POWER]}, Guts=${targets[StatName.GUTS]}, Wit=${targets[StatName.WIT]}",
        )

        // Compute completion percentages for each stat.
        val completionPercentages =
            StatName.entries.associateWith { statName ->
                val current = currentStats[statName] ?: 0
                val target = targets[statName] ?: 600
                val pct = if (target > 0) (current.toDouble() / target * 100.0) else 100.0
                String.format("%.0f%%", pct)
            }
        sb.appendLine("Completion: ${completionPercentages.entries.joinToString(", ") { "${it.key}=${it.value}" }}")
        sb.appendLine("")

        // Print individual training details.
        appendTrainingDetails(sb, config.blacklist, selected)

        // Combine regular and skipped scores for the selection explanation.
        val allScores = scores.map { Triple(it.key, it.value, false) } + skippedScores.map { Triple(it.key, it.value, true) }
        val sortedScores = allScores.sortedBy { it.first.name.ordinal }

        // Add selection explanation if a training was selected.
        if (selected != null) {
            sb.appendLine("")
            sb.appendLine("--- Selection Explanation ---")

            // Sort scores to find the selected training and its relative performance.
            val scoreRanked = allScores.filter { !it.third }.sortedByDescending { it.second }
            val selectedScore = scoreRanked.firstOrNull { it.first == selected }?.second ?: 0.0
            val secondBest = scoreRanked.getOrNull(1)

            // Provide specific reasoning based on mode and training properties.
            val keyFactors = mutableListOf<String>()

            // Mode-specific key factors.
            when (scoringMode) {
                "Unity Cup (Spirit Gauge)" -> {
                    if (selected.numSpiritGaugesReadyToBurst > 0) {
                        keyFactors.add("Has ${selected.numSpiritGaugesReadyToBurst} Spirit Gauge(s) ready to burst (highest priority).")
                    } else if (selected.numSpiritGaugesCanFill > 0) {
                        keyFactors.add("Can fill ${selected.numSpiritGaugesCanFill} Spirit Gauge(s).")
                    }
                }

                "Friendship (Junior Year)" -> {
                    val blueCount = selected.relationshipBars.count { it.dominantColor == "blue" }
                    val greenCount = selected.relationshipBars.count { it.dominantColor == "green" }
                    if (blueCount > 0 || greenCount > 0) {
                        keyFactors.add("Has $blueCount blue and $greenCount green relationship bar(s) to build.")
                    }
                }

                "Trackblazer (Irregular Training)" -> {
                    val mainGain = selected.statGains[selected.name] ?: 0
                    val minIrregularGain = SettingsHelper.getIntSetting("scenarioOverrides", "trackblazerIrregularTrainingMinStatGain", 30)
                    if (mainGain >= minIrregularGain) {
                        keyFactors.add("Met irregular training main stat gain threshold ($mainGain >= $minIrregularGain).")
                    }
                    if (selected.numRainbow > 0) {
                        keyFactors.add("Rainbow training detected (multiplier applied).")
                    }
                }

                else -> {
                    // Stat Efficiency mode.
                    if (selected.numRainbow > 0) {
                        keyFactors.add("Rainbow training detected (multiplier applied).")
                    }
                    if (config.enablePrioritizeNearMaxFriendship && selected.numRainbow == 0) {
                        val nearMaxFriendshipCount = selected.relationshipBars.count { (it.dominantColor == "green" || it.dominantColor == "blue") && it.fillPercent > 10.0 }
                        if (nearMaxFriendshipCount > 0) {
                            keyFactors.add("$nearMaxFriendshipCount near-max friendship bar(s) (anticipatory rainbow multiplier applied).")
                        }
                    }
                    val mainGain = selected.statGains[selected.name] ?: 0
                    val currentVal = config.currentStats[selected.name] ?: 0
                    val targetVal = config.statTargets[selected.name] ?: 600
                    val completion = if (targetVal > 0) (currentVal.toDouble() / targetVal * 100.0) else 100.0
                    if (completion < 70.0) {
                        keyFactors.add("${selected.name} stat is at ${String.format("%.0f", completion)}% of target (behind, higher priority).")
                    }
                    if (mainGain >= 30 && selected.numRainbow == 0) {
                        keyFactors.add("High main stat gain of $mainGain (potential undetected rainbow bonus).")
                    }

                    // High secondary stat gains.
                    for ((statName, gain) in selected.statGains) {
                        if (statName != selected.name && gain >= 20) {
                            keyFactors.add("High secondary $statName gain of $gain.")
                        }
                    }
                }
            }

            // Global key factors.
            if (selected.numSkillHints > 0) {
                keyFactors.add("Provides ${selected.numSkillHints} skill hint(s).")
            }

            selected.relationshipBars.forEach { bar ->
                if (bar.isTrainerSupport && bar.trainerName != null) {
                    keyFactors.add("${bar.trainerName} is present (special trainer bonus).")
                }
            }

            if (selected.relationshipBars.size >= 3) {
                keyFactors.add("Multiple relationship bars present (${selected.relationshipBars.size}).")
            }

            val isSparkStat = selected.name in config.focusOnSparkStatTarget
            val currentVal = config.currentStats[selected.name] ?: 0
            if (isSparkStat && currentVal < 600) {
                keyFactors.add("${selected.name} is prioritized for potential 3* spark (under 600).")
            }

            if (selected.failureChance > maximumFailureChance) {
                keyFactors.add("Selected despite ${selected.failureChance}% failure chance (Risky Training enabled or Finals).")
            }

            // Output beat reasoning if second best exists.
            if (secondBest != null) {
                val scoreDiff = selectedScore - secondBest.second
                val pctDiff = if (secondBest.second > 0) (scoreDiff / secondBest.second * 100.0) else 0.0
                sb.appendLine("${selected.name} beat ${secondBest.first.name} by ${String.format("%.2f", scoreDiff)} points (${String.format("%.1f", pctDiff)}% higher)")
            } else {
                // Only one training available - clarify reasons.
                val numSkipped = skippedScores.size
                val numBlacklisted = config.blacklist.filterNotNull().size
                val reasons = mutableListOf<String>()
                if (numSkipped > 0) reasons.add("$numSkipped skipped due to high failure chance")
                if (numBlacklisted > 0) reasons.add("$numBlacklisted blacklisted")
                if (reasons.isNotEmpty()) {
                    sb.appendLine("${selected.name} was the only available training (${reasons.joinToString(", ")}).")
                } else {
                    sb.appendLine("${selected.name} was the only available training.")
                }
            }

            // Output all collected key factors.
            keyFactors.forEach { factor ->
                sb.appendLine("Key factor: $factor")
            }
        } else if (scores.isNotEmpty() || skippedScores.isNotEmpty()) {
            sb.appendLine("")
            sb.appendLine("--- Selection Explanation ---")
            val numSkipped = skippedScores.size
            val numBlacklisted = config.blacklist.filterNotNull().size
            val reasons = mutableListOf<String>()
            if (numSkipped > 0) {
                val skipReasons = skippedTrainingMap.values.mapNotNull { it.skipReason }.distinct()
                if (skipReasons.isNotEmpty()) {
                    reasons.add("$numSkipped skipped due to: ${skipReasons.joinToString(", ")}")
                } else {
                    reasons.add("$numSkipped skipped due to high failure chance")
                }
            }
            if (numBlacklisted > 0) reasons.add("$numBlacklisted blacklisted")
            if (restrictedTrainingNames.isNotEmpty()) reasons.add("${restrictedTrainingNames.size} restricted")

            if (reasons.isNotEmpty()) {
                sb.appendLine("No training was selected (${reasons.joinToString(", ")}).")
            } else {
                sb.appendLine("No training was selected.")
            }
        }

        // Only show the manual stat correction notice if there were actually any corrections.
        val anyCorrections = scores.keys.any { it.correctedStats.isNotEmpty() } || skippedScores.keys.any { it.correctedStats.isNotEmpty() }
        if (anyCorrections) {
            sb.appendLine("* means manual stat correction")
        }

        sb.appendLine("================================================")
        MessageLog.v(TAG, sb.toString())
    }

    /**
     * Append training details for all analyzed trainings to the provided [StringBuilder].
     *
     * @param sb The [StringBuilder] to append details to.
     * @param blacklist List of stat trainings that were ignored.
     * @param selected The training option that was selected, or null if none.
     */
    private fun appendTrainingDetails(sb: StringBuilder, blacklist: List<StatName?> = emptyList(), selected: TrainingOption? = null) {
        if (trainingMap.isEmpty() && skippedTrainingMap.isEmpty()) {
            if (!needsEnergyRecovery) {
                sb.appendLine("Could not confirm bot is on the Training screen. No analysis performed.")
            } else if (trainWitDuringFinale && campaign.date.day > 72) {
                sb.appendLine("Energy recovery needed. No analysis performed. Bot will force Wit training during Finale.")
            } else {
                sb.appendLine("Energy recovery needed. No analysis performed.")
            }
            return
        }

        sb.appendLine("--- Training Details ---")

        val allStats = StatName.entries
        for (statName in allStats) {
            val training = trainingMap[statName]
            val skipped = skippedTrainingMap[statName]
            val isBlacklisted = statName in blacklist

            when {
                training != null -> {
                    val isSelected = training == selected
                    appendSingleTrainingDetails(sb, training, isSelected, false)
                }

                skipped != null -> {
                    appendSingleTrainingDetails(sb, skipped, isSelected = false, isSkipped = true)
                }

                isBlacklisted -> {
                    sb.appendLine("[$statName] BLACKLISTED")
                }

                else -> {
                    sb.appendLine("[$statName] NOT ANALYZED (Insufficient energy or other skip)")
                }
            }
        }
    }

    /**
     * Append details for a single training option to the provided [StringBuilder].
     *
     * @param sb The [StringBuilder] to append details to.
     * @param training The [TrainingOption] to detail.
     * @param isSelected Whether this training was the selected one.
     * @param isSkipped Whether this training was skipped due to thresholds.
     */
    private fun appendSingleTrainingDetails(sb: StringBuilder, training: TrainingOption, isSelected: Boolean, isSkipped: Boolean) {
        // Build the basic training info line with optional selected indicator.
        val selectedIndicator = if (isSelected) " <---- SELECTED" else ""
        val skippedIndicator = if (isSkipped) " (SKIPPED)" else ""

        // Create a formatted string for stat gains, appending an asterisk to any corrected stats.
        val formattedStatGains =
            training.statGains.toSortedMap(compareBy { it.ordinal }).map { (stat, gain) ->
                if (stat in training.correctedStats) {
                    "$stat=$gain*"
                } else {
                    "$stat=$gain"
                }
            }.joinToString(", ", "{", "}")

        val levelInfo = training.trainingLevel?.let { ", level=Lvl $it" } ?: ""
        val basicInfo = "${training.name} Training: stats=$formattedStatGains, fail=${training.failureChance}%, rainbows=${training.numRainbow}$levelInfo$skippedIndicator$selectedIndicator"
        sb.appendLine(basicInfo)

        // Print relationship bars if any.
        if (training.relationshipBars.isNotEmpty()) {
            val barsSummary =
                training.relationshipBars.mapIndexed { index, bar ->
                    val trainerLabel = if (bar.isTrainerSupport && bar.trainerName != null) "[${bar.trainerName}]" else ""
                    "#${index + 1}:${bar.dominantColor}(${String.format("%.0f", bar.fillPercent)}%)$trainerLabel"
                }.joinToString(", ")
            sb.appendLine("  -> Relationship bars: $barsSummary")
        }

        // Print Spirit Gauge info if any gauges are present.
        if (training.numSpiritGaugesCanFill > 0 || training.numSpiritGaugesReadyToBurst > 0) {
            sb.appendLine("  -> Spirit Gauges: fillable=${training.numSpiritGaugesCanFill}, ready to burst=${training.numSpiritGaugesReadyToBurst}")
        }

        // Print skill hints if any.
        if (training.numSkillHints > 0) {
            sb.appendLine("  -> Skill hints: ${training.numSkillHints}")
        }

        // Print Grandmasters fragment / group support observations when present.
        if (training.gmFragment != null || training.hasGroupSupport) {
            sb.appendLine("  -> Grandmasters offer: ${formatGrandmastersOfferToken(training.gmFragment, training.hasGroupSupport)}")
        }
    }

    /**
     * Print the current training map details for debugging.
     *
     * This method logs the stat gains, relationship bars, and other properties for all analyzed trainings.
     */
    fun printTrainingMap() {
        MessageLog.v(TAG, "================ Training Map Details ================")
        if (trainingMap.isEmpty()) {
            MessageLog.v(TAG, "Training map is currently empty.")
            return
        }

        for ((statName, training) in trainingMap) {
            val sb = StringBuilder()
            sb.append("[$statName] Gains: ")
            val gains = training.statGains.entries.filter { it.value > 0 }.joinToString(", ") { "${it.key}=${it.value}" }
            sb.append(gains.ifEmpty { "None" })
            sb.append(" | Fail: ${training.failureChance}%")
            sb.append(" | Rainbow: ${training.numRainbow}")
            if (game.scenario == "Unity Cup") {
                sb.append(" | Gauges: CanFill=${training.numSpiritGaugesCanFill}, Ready=${training.numSpiritGaugesReadyToBurst}")
            }
            if (training.relationshipBars.isNotEmpty()) {
                sb.append(" | Bars: ${training.relationshipBars.size}")
            }
            MessageLog.v(TAG, sb.toString())
        }
        MessageLog.v(TAG, "======================================================")
    }

    // //////////////////////////////////////////////////////////////////////////////////////////////////
    // //////////////////////////////////////////////////////////////////////////////////////////////////

    /**
     * Handle the training process for the current turn.
     *
     * This method orchestrates the identifying, analyzing, recommending, and executing of training.
     *
     * @param forceStat Optional stat name to force the bot to perform regardless of analysis.
     * @return The name of the training that was executed, or null if none.
     */
    fun handleTraining(forceStat: StatName? = null): StatName? = handleTrainingWithOutcome(forceStat).selectedTraining

    /**
     * Handle the training process and report whether the game turn advanced.
     *
     * [TrainingActionOutcome.turnAdvanced] is true when a facility training executed, forced Wit ran, or
     * an energy recovery moved the turn, and false on a non-advancing exit (could not open the Training screen,
     * could not return to the Main screen to recover, or the recovery did not move the turn). The RACE
     * fallback needs this because [TrainingActionOutcome.selectedTraining] is null on recovery paths that
     * still advance the turn.
     *
     * @param forceStat Optional stat name to force the bot to perform regardless of analysis.
     * @return The selected training (null if none executed) and whether the turn advanced.
     */
    fun handleTrainingWithOutcome(forceStat: StatName? = null): TrainingActionOutcome {
        MessageLog.v(TAG, "\n********************")
        MessageLog.v(TAG, "[TRAINING] Starting Training process on ${campaign.date}.")
        val startTime = System.currentTimeMillis()
        var trainingSelected: StatName? = null
        var executedTraining: StatName? = null
        // Shadow-only: true once a turn-advancing action (facility training, forced Wit, or recovery) runs.
        var advanced = false

        // Enter the Training screen.
        checkTrainingNotStopped { isTrainingStopRequested(BotService.isRunning, StartModule.queueStopRequested, StartModule.queueSkipRequested, Thread.currentThread().isInterrupted) }
        if (ButtonTraining.click(game.imageUtils)) {
            // Upon going to the training screen, there is a short animation
            // on the training header icon. We need to make sure this is finished
            // before we can properly begin analyzing the screen.
            game.wait(0.5)
            // Acquire the percentages and stat gains for each training.
            analyzeTrainings()
            checkTrainingNotStopped { isTrainingStopRequested(BotService.isRunning, StartModule.queueStopRequested, StartModule.queueSkipRequested, Thread.currentThread().isInterrupted) }
            trainingSelected =
                if (forceStat != null) {
                    MessageLog.i(TAG, "[TRAINING] forceStat override active: selecting $forceStat without running recommendTraining.")
                    forceStat
                } else {
                    recommendTraining(allowGoalFloorRest = true, allowGmWeakWitRecovery = true)
                }
            var goalFloorRestThisTurn = forceStat == null && goalFloorRestPending
            var gmWeakWitRecoveryThisTurn = forceStat == null && gmWeakWitRecoveryPending
            goalFloorRestPending = false
            gmWeakWitRecoveryPending = false

            // Grandmasters: evaluate any deferred Blue/Yellow Divine Wisdom using the live 5-facility board
            // (including pre-summer forced Wit turns where forceStat == StatName.WIT).
            // If absorbed on Main, clear the cache, re-enter Training, and re-analyze so buffed gains are scored.
            if (GrandmastersScenario.matches(game.scenario) && (forceStat == null || forceStat == StatName.WIT)) {
                val boardSummary =
                    buildDeferredGrandmastersBoardSummary(
                        forceStat = forceStat,
                        trainingMap = trainingMap,
                        skippedTrainingMap = skippedTrainingMap,
                        trainingSelected = trainingSelected,
                        goalFloorRestThisTurn = goalFloorRestThisTurn,
                        gmWeakWitRecoveryThisTurn = gmWeakWitRecoveryThisTurn,
                        lastGoalFloorOverridden = lastGoalFloorOverridden,
                        currentStats = campaign.trainee.stats.asMap(),
                        statTargets = campaign.trainee.getStatTargetsByDistance(),
                    )
                when (campaign.maybeAbsorbDeferredGrandmastersWisdom(boardSummary)) {
                    DeferredGrandmastersWisdomOutcome.ABSORBED_ON_MAIN -> {
                        clearAnalysisCache()
                        if (ButtonTraining.click(game.imageUtils)) {
                            game.wait(0.5)
                            analyzeTrainings()
                            trainingSelected = if (forceStat != null) forceStat else recommendTraining(allowGoalFloorRest = true, allowGmWeakWitRecovery = true)
                            goalFloorRestThisTurn = forceStat == null && goalFloorRestPending
                            gmWeakWitRecoveryThisTurn = forceStat == null && gmWeakWitRecoveryPending
                            goalFloorRestPending = false
                            gmWeakWitRecoveryPending = false
                        } else {
                            MessageLog.w(TAG, "[WARN] handleTraining:: Could not re-enter Training after absorbing deferred Grandmasters Wisdom.")
                            MessageLog.v(TAG, "********************")
                            return TrainingActionOutcome(selectedTraining = null, turnAdvanced = false)
                        }
                    }

                    DeferredGrandmastersWisdomOutcome.BACKED_OUT_TO_MAIN_FAILED -> {
                        clearAnalysisCache()
                        MessageLog.w(TAG, "[WARN] handleTraining:: Backed out to Main for deferred Grandmasters Wisdom but absorption did not complete; re-evaluating from Main.")
                        MessageLog.v(TAG, "********************")
                        return TrainingActionOutcome(selectedTraining = null, turnAdvanced = false)
                    }

                    DeferredGrandmastersWisdomOutcome.NOT_APPLICABLE,
                    DeferredGrandmastersWisdomOutcome.HELD_ON_TRAINING,
                    -> Unit
                }
            }

            fun backOutAndRecover() {
                MessageLog.v(TAG, "[TRAINING] Backing out of Training and returning on the Main screen.")
                checkTrainingNotStopped { isTrainingStopRequested(BotService.isRunning, StartModule.queueStopRequested, StartModule.queueSkipRequested, Thread.currentThread().isInterrupted) }
                val attemptedDay = campaign.date.day
                ButtonBack.click(game.imageUtils)
                game.wait(1.0)
                if (campaign.checkMainScreen()) {
                    if (goalFloorRestThisTurn) {
                        MessageLog.v(TAG, "[TRAINING] [GOAL_FLOOR] Will recover energy so STAMINA can pass the failure chance limit before the goal race.")
                    } else if (gmWeakWitRecoveryThisTurn) {
                        MessageLog.v(TAG, "[TRAINING] [GM_RECOVERY] Will recover energy instead of taking a weak sole Wit training.")
                    } else if (restrictedTrainingNames.size == StatName.entries.size || (restrictedTrainingNames.size + blacklist.size) >= StatName.entries.size) {
                        MessageLog.v(TAG, "[TRAINING] Will recover energy due to all available trainings being restricted or blacklisted.")
                    } else {
                        MessageLog.v(TAG, "[TRAINING] Will recover energy due to either failure chance was high enough to do so or no failure chances were detected via OCR.")
                    }
                    val reason = when {
                        goalFloorRestThisTurn -> "Stamina under the goal floor and over the failure chance limit."
                        gmWeakWitRecoveryThisTurn -> "Grandmasters low-energy sole weak Wit recovery."
                        else -> "No training worth taking this turn."
                    }
                    advanced = campaign.recoverEnergy()
                    if (advanced) campaign.decisionTracer?.recordRecoveryExecuted("RECOVER_ENERGY", reason)
                } else {
                    MessageLog.w(TAG, "[WARN] handleTraining:: Could not head back to the Main screen in order to recover energy.")
                    advanced = false
                }
                if (!advanced && goalFloorRestThisTurn) goalFloorRestFailedDay = campaign.date.day
                if (!advanced && gmWeakWitRecoveryThisTurn) gmWeakWitRecoveryFailedDay = attemptedDay
            }

            // Deliberate recovery on a nonempty board must not force Wit during T73–76.
            if (gmWeakWitRecoveryThisTurn) {
                backOutAndRecover()
            } else if (trainingMap.isEmpty() || goalFloorRestThisTurn) {
                // Check if we should force Wit training during the Finale instead of recovering energy.
                // Always force Wit on the scenario's final training turn (77 in Grandmasters, 75 elsewhere)
                // since recovering energy on the very last training turn provides zero benefit.
                val finalTrainingTurn = finalTrainingTurnForScenario(game.scenario)
                if (shouldForceFinaleWitTraining(game.scenario, campaign.date.day, trainWitDuringFinale)) {
                    if (campaign.date.day == finalTrainingTurn) {
                        MessageLog.v(TAG, "[TRAINING] It is the final turn. Forcing Wit training instead of recovering energy since resting provides zero benefit now.")
                    } else {
                        MessageLog.v(TAG, "[TRAINING] There is not enough energy for training to be done but the setting to train Wit during the Finale is enabled. Forcing Wit training...")
                    }
                    // Directly attempt to tap Wit training, handling any scheduled-race warning dialog.
                    checkTrainingNotStopped { isTrainingStopRequested(BotService.isRunning, StartModule.queueStopRequested, StartModule.queueSkipRequested, Thread.currentThread().isInterrupted) }
                    var forcedWitWarningFailed = false
                    val forcedWitClicked =
                        executeTrainingWithWarningDismissal(
                            clickButton = { forcedFinaleWitButton(game.scenario).click(game.imageUtils, taps = 3) },
                            waitForWarningDialog = { game.wait(game.dialogWaitDelay) },
                            checkStopBeforeWarning = {
                                checkTrainingNotStopped { isTrainingStopRequested(BotService.isRunning, StartModule.queueStopRequested, StartModule.queueSkipRequested, Thread.currentThread().isInterrupted) }
                            },
                            warningOkVisible = { ButtonOk.check(game.imageUtils, region = game.imageUtils.regionMiddle) },
                            isSafeWarningDialog = {
                                val b = game.imageUtils.getSourceBitmap()
                                val bannerVisible = DialogUtils.check(game.imageUtils, sourceBitmap = b)
                                val title = if (bannerVisible) DialogUtils.getTitle(game.imageUtils, b, logOnMiss = false) else null
                                isSafeTrainingWarningDialogTitle(title, bannerVisible = bannerVisible)
                            },
                            clickWarningOk = { ButtonOk.click(game.imageUtils, region = game.imageUtils.regionMiddle) },
                            waitAfterWarningOk = { game.wait(game.dialogWaitDelay) },
                            isWarningStillOpen = { ButtonOk.check(game.imageUtils, region = game.imageUtils.regionMiddle) },
                            waitForLoading = { game.waitForLoading() },
                            onCommitted = {
                                MessageLog.v(TAG, "[TRAINING] Successfully forced Wit training during the Finale instead of recovering energy.")
                                firstTrainingCheck = false
                                executedTraining = StatName.WIT
                                advanced = true
                                campaign.clearUnmovedEnergyRecoveries()
                                campaign.onTrainingExecuted(StatName.WIT, trainingMap[StatName.WIT] ?: skippedTrainingMap[StatName.WIT])
                                campaign.decisionTracer?.let { tracer ->
                                    // recommendTraining() already recorded selected=null for this empty-map turn; record the authoritative WIT selection now that
                                    // the forced tap succeeded, so lastOrNull() makes it the pick. Never runs on the failed-tap recovery branch, so a rest is never
                                    // mislabeled as a Wit training.
                                    val evidence = selectedTrainingEvidence(trainingMap, skippedTrainingMap, StatName.WIT)
                                    tracer.recordTrainingSelection(
                                        selected = StatName.WIT,
                                        source = SelectionSource.FORCED_DEFAULT,
                                        reason = "forced Wit training during Finale",
                                        pickedFailureChance = evidence.pickedFailureChance,
                                        pickedStatGains = evidence.pickedStatGains,
                                        pickedEvidence = evidence.pickedEvidence,
                                    )
                                }
                            },
                            onFailed = { warnFailed -> forcedWitWarningFailed = warnFailed },
                        )
                    if (!forcedWitClicked && forcedWitWarningFailed) {
                        MessageLog.w(TAG, "[WARN] handleTraining:: Could not dismiss scheduled-race warning OK for forced Finale Wit; leaving dialog open without resting.")
                    } else if (!forcedWitClicked) {
                        MessageLog.w(TAG, "[WARN] handleTraining:: Could not find Wit training button. Falling back to recovering energy...")
                        checkTrainingNotStopped { isTrainingStopRequested(BotService.isRunning, StartModule.queueStopRequested, StartModule.queueSkipRequested, Thread.currentThread().isInterrupted) }
                        ButtonBack.click(game.imageUtils)
                        game.wait(1.0)
                        if (campaign.checkMainScreen()) {
                            advanced = campaign.recoverEnergy()
                            if (advanced) campaign.decisionTracer?.recordRecoveryExecuted("RECOVER_ENERGY", "Wit training button not found.")
                        } else {
                            MessageLog.w(TAG, "[WARN] handleTraining:: Could not head back to the Main screen in order to recover energy.")
                        }
                    }
                } else {
                    backOutAndRecover()
                }
            } else {
                // Now select the training option with the highest weight.
                // Snapshot pre-execution evidence and point-income text before executeTraining clears the analysis cache,
                // then commit both only if the facility click succeeds.
                val forcedEvidence = if (forceStat != null) selectedTrainingEvidence(trainingMap, skippedTrainingMap, forceStat) else null

                // Record the facility's own on-screen "+N" preview as the turn's per-color point income; it needs no before/after
                // differencing. See GrandConcertPointIncome for why there is no truthful ppAfter here. The context call is idempotent and
                // returns null off Grand Concert.
                val gcPoints = campaign.grandConcertPointContext(gcTurnBalances)
                var gcIncomeLine: String? = null
                if (gcPoints != null && trainingSelected != null) {
                    val trained = trainingMap[trainingSelected]
                    gcIncomeLine =
                        GrandConcertPointIncome.format(
                            turn = campaign.date.day,
                            // The committed-action seq keeps distinct Pre-Debut trainings that share one canonical turn identifiable and joined to
                            // decision_trace/career_state; null (omitted) in a non-debug build.
                            seq = campaign.currentDecisionSeq(),
                            selected = trainingSelected,
                            gains = trained?.performanceGains ?: emptyMap(),
                            ppBefore = gcTurnBalances,
                            concertIn = gcPoints.turnsUntilConcert,
                            songsBoughtThisCycle = gcPoints.songsBoughtThisCycle,
                            purchasedFloor = gcPoints.purchasedFloor,
                            songsBoughtThisCareer = gcPoints.songsBoughtThisCareer,
                            expectedSongsByNow = gcPoints.expectedSongsByNow,
                            currentSongDemand = gcPoints.currentSongDemand,
                            nextSongDemand = gcPoints.nextSongDemand,
                            numRainbow = trained?.numRainbow ?: 0,
                            numSkillHints = trained?.numSkillHints ?: 0,
                        )
                }

                val executionOutcome =
                    finalizeTrainingExecution(
                        trainingSelected = trainingSelected,
                        execute = { executeTraining(trainingSelected) },
                        onExecuted = {
                            campaign.decisionTracer?.let { tracer ->
                                // Record a forced override only after the facility click succeeds; a failed click or empty-map
                                // fallback never emits a committed training pick.
                                if (forceStat != null && forcedEvidence != null) {
                                    tracer.recordTrainingSelection(
                                        selected = forceStat,
                                        source = SelectionSource.FORCED_DEFAULT,
                                        reason = "forced training override: $forceStat",
                                        pickedFailureChance = forcedEvidence.pickedFailureChance,
                                        pickedStatGains = forcedEvidence.pickedStatGains,
                                        pickedEvidence = forcedEvidence.pickedEvidence,
                                    )
                                }
                            }
                            gcIncomeLine?.let { MessageLog.i(TAG, it) }
                            firstTrainingCheck = false
                        },
                    )
                if (executionOutcome.turnAdvanced) {
                    executedTraining = executionOutcome.selectedTraining
                    advanced = true
                }
            }

            MessageLog.v(TAG, "[TRAINING] Training process completed. Total time: ${System.currentTimeMillis() - startTime}ms")
        } else {
            MessageLog.e(TAG, "[ERROR] handleTraining:: Cannot start the Training process. Moving on...")
        }
        MessageLog.v(TAG, "********************")
        return TrainingActionOutcome(selectedTraining = executedTraining, turnAdvanced = advanced)
    }

    /**
     * Execute the selected training by clicking the corresponding button and handling popups.
     *
     * @param trainingSelected The name of the training to execute.
     */
    /**
     * The five facility-button components for the current scenario.
     *
     * Grand Concert restyles the facility buttons (smaller circles, a "Lvl N" sublabel, an animated
     * performance-type badge), so the URA templates score ~0.62-0.75 there: below the match bar,
     * meaning [goToStat] and [executeTraining] clicks silently found nothing, every facility switch
     * timed out, and the bot rested every turn. The Grand Concert variants are cut from live
     * captures and verified at 1.00 on every facility in both button states. The header icons are
     * unchanged in Grand Concert (they match at 0.99+), so only the buttons swap.
     */
    private fun trainingButtonsForScenario(): Map<StatName, ComponentInterface> = trainingButtonsFor(GrandConcertScenario.matches(game.scenario))

    fun executeTraining(trainingSelected: StatName?): Boolean {
        StatusBoard.action("training", trainingSelected?.name)
        MessageLog.v(TAG, "[TRAINING] Now starting process to execute $trainingSelected training...")

        var executed = false
        if (trainingSelected != null) {
            MessageLog.v(TAG, "[TRAINING] Executing the $trainingSelected Training.\n")

            // Snapshot the analyzed training before clicking; consume any one-time over-buffer rainbow allowance only if the tap succeeds.
            val training = lookupTrainingForAllowance(trainingSelected, trainingMap, skippedTrainingMap, lastAnalyzedTrainingSnapshot)
            val trainingButtons: Map<StatName, ComponentInterface> = trainingButtonsForScenario()

            // These values are hardcoded and exhaustive. A KeyError would be a programmer error.
            val trainingButton: ComponentInterface = trainingButtons[trainingSelected]!!
            checkTrainingNotStopped { isTrainingStopRequested(BotService.isRunning, StartModule.queueStopRequested, StartModule.queueSkipRequested, Thread.currentThread().isInterrupted) }
            executed =
                executeTrainingWithWarningDismissal(
                    clickButton = { trainingButton.click(game.imageUtils, taps = 3) },
                    waitForWarningDialog = { game.wait(game.dialogWaitDelay) },
                    checkStopBeforeWarning = {
                        checkTrainingNotStopped { isTrainingStopRequested(BotService.isRunning, StartModule.queueStopRequested, StartModule.queueSkipRequested, Thread.currentThread().isInterrupted) }
                    },
                    warningOkVisible = { ButtonOk.check(game.imageUtils, region = game.imageUtils.regionMiddle) },
                    isSafeWarningDialog = {
                        val b = game.imageUtils.getSourceBitmap()
                        val bannerVisible = DialogUtils.check(game.imageUtils, sourceBitmap = b)
                        val title = if (bannerVisible) DialogUtils.getTitle(game.imageUtils, b, logOnMiss = false) else null
                        isSafeTrainingWarningDialogTitle(title, bannerVisible = bannerVisible)
                    },
                    clickWarningOk = { ButtonOk.click(game.imageUtils, region = game.imageUtils.regionMiddle) },
                    waitAfterWarningOk = { game.wait(game.dialogWaitDelay) },
                    isWarningStillOpen = { ButtonOk.check(game.imageUtils, region = game.imageUtils.regionMiddle) },
                    waitForLoading = { game.waitForLoading() },
                    onCommitted = {
                        if (training != null) {
                            val currentStat = campaign.trainee.stats.asMap()[trainingSelected] ?: 0
                            val statGain = training.statGains[trainingSelected] ?: 0
                            val statCap = getCurrentStatCap(trainingSelected)
                            val finaleBonus = getFinaleStatBonus(campaign.date.day, game.scenario)
                            val effectiveStatCap = effectiveStatCapFor(statCap, finaleBonus, game.scenario)
                            if (commitOverBufferRainbowAllowance(trainingSelected, training.numRainbow, currentStat, statGain, effectiveStatCap, statsTrainedOverBuffer)) {
                                MessageLog.v(TAG, "[TRAINING] [$trainingSelected] One-time stat cap buffer allowance used for this stat.")
                            }
                        }

                        MessageLog.v(TAG, "[TRAINING] Process to execute training completed.")
                        campaign.clearUnmovedEnergyRecoveries()
                        campaign.onTrainingExecuted(trainingSelected, training)
                    },
                    onFailed = { warningOkFailed ->
                        campaign.decisionTracer?.markTrainingExecutionFailed(trainingSelected)
                        if (warningOkFailed) {
                            MessageLog.w(TAG, "[TRAINING] Could not dismiss scheduled-race warning OK for $trainingSelected training; turn did not advance.")
                        } else {
                            MessageLog.w(TAG, "[TRAINING] Could not click $trainingSelected training button; turn did not advance.")
                        }
                    },
                )
        } else {
            MessageLog.v(TAG, "[TRAINING] Conditions have not been met so training will not be done.")
        }

        // Now reset the Training maps and analysis cache.
        clearAnalysisCache()
        lastAnalyzedTrainingSnapshot = emptyMap()
        return executed
    }
}
