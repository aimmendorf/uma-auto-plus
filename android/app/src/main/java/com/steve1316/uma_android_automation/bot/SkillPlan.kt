package com.steve1316.uma_android_automation.bot

import android.graphics.Bitmap
import com.steve1316.automation_library.utils.MessageLog
import com.steve1316.automation_library.utils.SettingsHelper
import com.steve1316.uma_android_automation.MainActivity
import com.steve1316.uma_android_automation.StartModule
import com.steve1316.uma_android_automation.bot.Campaign
import com.steve1316.uma_android_automation.bot.campaigns.GrandConcert
import com.steve1316.uma_android_automation.types.Aptitude
import com.steve1316.uma_android_automation.types.RunningStyle
import com.steve1316.uma_android_automation.types.SkillCharge
import com.steve1316.uma_android_automation.types.SkillData
import com.steve1316.uma_android_automation.types.SkillEvolveState
import com.steve1316.uma_android_automation.types.SkillList
import com.steve1316.uma_android_automation.types.SkillListEntry
import com.steve1316.uma_android_automation.types.SkillScanUnnamedHistory
import com.steve1316.uma_android_automation.types.SkillType
import com.steve1316.uma_android_automation.types.TrackDistance
import com.steve1316.uma_android_automation.types.TrackSurface
import com.steve1316.uma_android_automation.utils.CAREER_END_SCAN_BUDGET_MS
import com.steve1316.uma_android_automation.utils.OutcomeCorpus
import org.json.JSONObject
import org.opencv.core.Point

private const val USE_MOCK_DATA: Boolean = false
private const val MOCK_SKILL_POINTS: Int = 1495

/**
 * Handle operations based on the user's Skill Plan Settings.
 *
 * @property game The [Game] instance used for bot interaction.
 * @property campaign The [Campaign] instance currently being automated.
 */
class SkillPlan(private val game: Game, private val campaign: Campaign) {
    /** The preferred running style from settings. */
    val skillSettingRunningStyleString = SettingsHelper.getStringSetting("skills", "preferredRunningStyle")

    /** The preferred track distance from settings. */
    val skillSettingTrackDistanceString = SettingsHelper.getStringSetting("skills", "preferredTrackDistance")

    /** The preferred track surface from settings. */
    val skillSettingTrackSurfaceString = SettingsHelper.getStringSetting("skills", "preferredTrackSurface")

    /** When true, skip the ◎ upgrade of a skill and buy only its ○ form, stretching the budget across more distinct skills. */
    private val skipDoubleCircleUpgrades = SettingsHelper.getBooleanSetting("skills", "skipDoubleCircleUpgrades", false)

    /** When true, the rank objective's career-end tail may buy any skill for rating, not only skills the trainee's running style and track surface can activate. */
    private val careerEndBuyAnySkill = SettingsHelper.getBooleanSetting("skills", "careerEndBuyAnySkill", false)

    /** When true, Grandmasters mid-career high-water checks ramp to 5 distinct velocity skill chains before Pre-Finals. */
    internal val grandmastersMidCareerVelocityRamp: Boolean = SettingsHelper.getBooleanSetting("scenarioOverrides", "grandmastersMidCareerVelocityRamp", true)

    /** The preferred track distance override for training. */
    private val trainingSettingTrackDistanceString = SettingsHelper.getStringSetting("training", "preferredDistanceOverride")

    /** Null until the planner resolves it, so early exits omit the telemetry field. */
    private var sessionStrategyTailAllowed: Boolean? = null

    /** The trigger [start] resolved; the career-end fallback fires only on CAREER_COMPLETE. */
    private var sessionEffectiveTrigger: SkillCheckTrigger? = null

    /** Live cost of the cheapest Grand Concert gold this session held SP for; null when nothing was held. Campaign re-arms high water on it. */
    var sessionHeldGoldCost: Int? = null
        private set

    /** Distinct velocity skill chains confirmed owned at the end of a Grandmasters HIGH_WATER session, or null otherwise. */
    var sessionGmVelocityChainsOwned: Int? = null
        private set

    /** True when the active Grandmasters HIGH_WATER plan still has explicit unowned non-velocity planned skills. */
    var sessionGmHasPendingNonVelocityPlan: Boolean = false
        private set

    /** Real (non-virtual) obtained skill names observed before planning/buys on this plan instance. */
    private val confirmedObservedSkills: MutableSet<String> = mutableSetOf()

    /** True only when the constrained career-end fallback ran; null otherwise so the telemetry field is omitted. */
    private var sessionCareerEndFallback: Boolean? = null

    /**
     * Null until the planning scan runs; the buy passes do not overwrite it (purchase coverage is policed by the
     * points-delta arbiter).
     */
    private var sessionPlanningScanComplete: Boolean? = null

    /** Summary of the single persistent unreadable unnamed row waived on the planning scan, or null. */
    private var sessionWaivedUnnamedRow: String? = null

    /** Career-scoped unnamed failure history across completed planning scans. */
    private val planningScanHistory = SkillScanUnnamedHistory()

    /** Set independent of the corpus append: a telemetry IO failure must never blind the Finish guard. */
    internal var lastSessionEvidence: FinalizeEvidence? = null
        private set

    /** Recovery-protection outcome for telemetry; all null when the gate never armed. */
    private var sessionRecoveryRuleActive: Boolean? = null
    private var sessionRecoveryRequired: Boolean? = null
    private var sessionRecoverySkill: String? = null
    private var sessionRecoveryObservedPrice: Int? = null

    /** Names whose purchase was VERIFIED (Skill Points moved); they survive each round's simulation reset. */
    private val sessionVerifiedBuys: MutableSet<String> = mutableSetOf()

    /** Staged buys awaiting Confirm commit; applied to ownedSkillNames and onSkillBought only after Confirm succeeds. */
    private val stagedSessionBuys: MutableList<StagedSkillBuy> = mutableListOf()

    /** Post-selection SP and finalize evidence captured when Confirm exits COMMIT_UNVERIFIED, applied if a retry commits. */
    private var stagedSpAfterConfirm: Int? = null
    private var stagedCommittedEvidence: FinalizeEvidence? = null

    /** Outcome recorded by the most recent [start] pass. */
    internal var lastSpendOutcome: SkillSpendOutcome? = null
        private set

    /** The original race strategy from settings. */
    private val racingSettingRunningStyleString = SettingsHelper.getStringSetting("racing", "originalRaceStrategy")

    /** Map of skill plan names to their corresponding settings. */
    val skillPlans: Map<String, SkillPlanSettings> =
        try {
            val plansString = SettingsHelper.getStringSetting("skills", "plans")
            if (plansString.isNotEmpty()) {
                val jsonObject = JSONObject(plansString)
                val plansMap = mutableMapOf<String, SkillPlanSettings>()
                jsonObject.keys().forEach { planName ->
                    try {
                        val planData = jsonObject.getJSONObject(planName)
                        val strategyString: String = planData.optString("strategy", "")
                        val skillIds: List<Int> =
                            planData
                                .optString("plan", "")
                                .split(",")
                                .map { it.trim() }
                                .mapNotNull { it.toIntOrNull() }
                        val skillNames: List<String> = skillIds.mapNotNull { game.skillDatabase.getSkillName(it) }
                        plansMap[planName] =
                            SkillPlanSettings(
                                bIsEnabled = planData.optBoolean("enabled", false),
                                strategy = SpendingStrategy.fromName(strategyString) ?: SpendingStrategy.DEFAULT,
                                bEnableBuyInheritedUniqueSkills = planData.optBoolean("enableBuyInheritedUniqueSkills", false),
                                bEnableBuyNegativeSkills = planData.optBoolean("enableBuyNegativeSkills", false),
                                skillNames = skillNames,
                                bBuyReadyToEvolve = planData.optBoolean("buyReadyToEvolve", true),
                            )
                    } catch (e: Exception) {
                        // Skip just this entry: one bad plan must not empty ALL plans.
                        MessageLog.w(TAG, "[WARN] skillPlans:: Skipping unparseable plan '$planName': ${e.message}")
                    }
                }
                plansMap
            } else {
                emptyMap()
            }
        } catch (e: Exception) {
            MessageLog.w(TAG, "[WARN] skillPlans:: Could not parse skill plan settings: ${e.message}")
            emptyMap()
        }

    /** Candidate entry for Grandmasters mid-career velocity ramp selection. */
    data class VelocityRampCandidate(
        val name: String,
        val price: Int,
        val discount: Double,
        val evaluationPoints: Int,
        val priorityIndex: Int,
        val isVelocity: Boolean,
    ) {
        val discountPercent: Int get() = Math.round(discount * 100.0).toInt()
        val evaluationPointRatio: Double get() = if (price > 0) evaluationPoints.toDouble() / price.toDouble() else 0.0
    }

    /** The strategy used for spending skill points. */
    enum class SpendingStrategy {
        /** Default spending strategy. Currently synonymous with OPTIMIZE_RANK. */
        DEFAULT,

        /** Prioritize skills that match the trainee's aptitudes and community-tier rankings. */
        OPTIMIZE_SKILLS,

        /** Prioritize skills that offer the best rank increase per point spent. */
        OPTIMIZE_RANK,

        /**
         * Unlike greedy [OPTIMIZE_RANK], respects base/upgrade mutual exclusion (owning both wastes the base cost).
         */
        OPTIMIZE_KNAPSACK,

        ;

        companion object {
            private val nameMap = entries.associateBy { it.name }
            private val ordinalMap = entries.associateBy { it.ordinal }

            /**
             * Tolerates whitespace and hyphen/underscore drift so a stray persisted format does not fall back to
             * greedy.
             */
            fun fromName(value: String): SpendingStrategy? = nameMap[value.trim().uppercase().replace('-', '_')]

            /** Retrieve the [SpendingStrategy] by its ordinal value. */
            fun fromOrdinal(ordinal: Int): SpendingStrategy? = ordinalMap[ordinal]
        }
    }

    /**
     * Encapsulates the configuration for a specific skill plan.
     *
     * @property bIsEnabled Whether the skill plan is active.
     * @property strategy The [SpendingStrategy] to follow.
     * @property bEnableBuyInheritedUniqueSkills Whether to purchase inherited unique skills.
     * @property bEnableBuyNegativeSkills Whether to purchase negative (blue) skills.
     * @property skillNames The list of specific skill names to purchase as part of this plan.
     * @property bBuyReadyToEvolve Whether to buy gold skills marked "Ready to evolve!" before other skills.
     */
    data class SkillPlanSettings(
        val bIsEnabled: Boolean,
        val strategy: SpendingStrategy,
        val bEnableBuyInheritedUniqueSkills: Boolean,
        val bEnableBuyNegativeSkills: Boolean,
        val skillNames: List<String>,
        val bBuyReadyToEvolve: Boolean = true,
    )

    companion object {
        private val TAG: String = "[${MainActivity.loggerTag}]SkillPlan"

        /**
         * Represents a skill available for purchase in a pure calculation context.
         *
         * @property name The skill name.
         * @property price The skill's price in skill points.
         * @property evaluationPoints The rank points gained upon purchase.
         * @property isNegative Whether this is a negative (purple) skill.
         * @property isInheritedUnique Whether this is an inherited unique skill.
         * @property isUserPlanned Whether this skill is in the user's plan.
         * @property communityTier The community tier ranking (lower is better, null = unranked).
         * @property isReadyToEvolve Whether the Skills list marks this gold skill "Ready to evolve!".
         */
        data class SkillCandidate(
            val name: String,
            val price: Int,
            val evaluationPoints: Int,
            val isNegative: Boolean = false,
            val isInheritedUnique: Boolean = false,
            val isUserPlanned: Boolean = false,
            val communityTier: Int? = null,
            val isReadyToEvolve: Boolean = false,
        ) {
            /** The ratio of rank gained to price. Higher is better. */
            val evaluationPointRatio: Double
                get() = if (price > 0) evaluationPoints.toDouble() / price.toDouble() else 0.0
        }

        /**
         * Upstream's approximation of the cheapest useful purchase (70 at the deepest observed 40% hint discount =
         * 42), NOT a proven floor; it only skips mid-career scans and is never consulted by the finalization guard.
         */
        internal const val SKILL_POINTS_EARLY_EXIT_FLOOR = 42

        /** Target distinct velocity skill chains for the Grandmasters mid-career velocity ramp. */
        internal const val GRANDMASTERS_MID_CAREER_VELOCITY_TARGET: Int = 5

        /** Early high-water check for an incomplete Grandmasters velocity ramp. */
        internal const val GRANDMASTERS_VELOCITY_RAMP_SP_THRESHOLD: Int = 500

        /** Before this turn in Grandmasters, mid-career velocity ramp buys only discounted (hinted) skills to preserve SP. */
        internal const val GRANDMASTERS_DISCOUNT_PREFERENCE_CUTOFF_DAY: Int = 36

        /** Minimum turns between incomplete Grandmasters velocity ramp re-checks when SP stays above threshold. */
        internal const val GRANDMASTERS_VELOCITY_RAMP_REARM_COOLDOWN_TURNS: Int = 6

        private val VELOCITY_ICON_FAMILIES: Set<Int> = setOf(2001, 2010, 2014, 2015, 2016, 2019)

        private val VELOCITY_DESC_REGEX: Regex =
            Regex("\\b(increas\\w+ (?:own |their )?velocity|surge ahead|steal velocity)\\b", RegexOption.IGNORE_CASE)

        private val VELOCITY_INHERITED_DESC_REGEX: Regex =
            Regex("\\b(velocity|surge ahead|kick forward|increasing vigor)\\b", RegexOption.IGNORE_CASE)

        private val VELOCITY_NEGATIVE_DESC_REGEX: Regex =
            Regex("\\b(decreas\\w+|reduc\\w+|lower\\w+)\\s+(?:\\w+\\s+){0,2}velocity\\b", RegexOption.IGNORE_CASE)

        /**
         * Whether [skill] is a positive speed/velocity skill for the Grandmasters mid-career
         * velocity ramp. Excludes passive greens, purple/red debuffs, pure recoveries, and pure
         * acceleration skills.
         */
        fun isVelocitySkill(skill: SkillData): Boolean {
            if (skill.type == SkillType.GREEN || skill.bIsNegative || skill.iconId % 10 == 5) return false
            val family = skill.iconId / 10
            if (family in VELOCITY_ICON_FAMILIES) {
                return if (skill.bIsInheritedUnique) {
                    VELOCITY_INHERITED_DESC_REGEX.containsMatchIn(skill.description) &&
                        !VELOCITY_NEGATIVE_DESC_REGEX.containsMatchIn(skill.description)
                } else {
                    true
                }
            }
            return VELOCITY_DESC_REGEX.containsMatchIn(skill.description)
        }

        /**
         * Canonical identifier for [skillName]'s upgrade chain so ○, ◎, and Gold tiers of the same
         * skill count as a single chain (upgrading an owned velocity skill does not add a new
         * distinct velocity chain).
         */
        fun canonicalSkillChainKey(skillName: String, upgradeChains: Map<String, List<String>>): String {
            val chain = upgradeChains[skillName]
            return if (!chain.isNullOrEmpty()) chain.min() else skillName
        }

        /**
         * True when [skillName] is already owned or superseded by a strictly higher tier in [upgradeChains]
         * (chains are ordered lowest-to-highest tier, so owning ◎/Gold satisfies ○, while owning ○ never satisfies ◎).
         */
        internal fun isPlannedSkillSatisfiedByOwned(
            skillName: String,
            ownedNames: Set<String>,
            upgradeChains: Map<String, List<String>>,
        ): Boolean {
            if (skillName in ownedNames) return true
            val chain = upgradeChains[skillName] ?: return false
            val idx = chain.indexOf(skillName)
            if (idx < 0) return false
            return (idx + 1 until chain.size).any { chain[it] in ownedNames }
        }

        /** Counts distinct velocity skill chains present in [skillNames]. */
        fun countDistinctVelocityChains(
            skillNames: Iterable<String>,
            skillDataOf: (String) -> SkillData?,
            upgradeChains: Map<String, List<String>>,
        ): Int =
            skillNames
                .asSequence()
                .filter { name -> skillDataOf(name)?.let { isVelocitySkill(it) } == true }
                .map { name -> canonicalSkillChainKey(name, upgradeChains) }
                .toSet()
                .size

        /**
         * Pure selector for Grandmasters mid-career HIGH_WATER velocity ramp purchases.
         */
        fun selectGrandmastersMidCareerVelocitySkills(
            candidates: List<VelocityRampCandidate>,
            ownedSkillNames: Set<String>,
            skillDataOf: (String) -> SkillData?,
            upgradeChains: Map<String, List<String>>,
            budget: Int,
            day: Int,
            targetDistinctChains: Int = GRANDMASTERS_MID_CAREER_VELOCITY_TARGET,
        ): List<Pair<String, Int>> {
            if (budget <= 0 || targetDistinctChains <= 0) return emptyList()

            val ownedChains: MutableSet<String> =
                ownedSkillNames
                    .asSequence()
                    .filter { name -> skillDataOf(name)?.let { isVelocitySkill(it) } == true }
                    .mapTo(mutableSetOf()) { name -> canonicalSkillChainKey(name, upgradeChains) }
            var remainingSlots = (targetDistinctChains - ownedChains.size).coerceAtLeast(0)
            if (remainingSlots == 0) return emptyList()

            val requireDiscount = day < GRANDMASTERS_DISCOUNT_PREFERENCE_CUTOFF_DAY
            val eligible =
                candidates
                    .filter { cand ->
                        cand.isVelocity &&
                            cand.price > 0 &&
                            !isDoubleCircleUpgrade(cand.name) &&
                            (!requireDiscount || cand.discountPercent > 0) &&
                            canonicalSkillChainKey(cand.name, upgradeChains) !in ownedChains
                    }
                    .sortedWith(
                        compareBy<VelocityRampCandidate> { it.priorityIndex == Int.MAX_VALUE }
                            .thenByDescending { it.discountPercent }
                            .thenBy { it.price }
                            .thenBy { it.priorityIndex }
                            .thenByDescending { it.evaluationPointRatio }
                            .thenBy { it.name },
                    )

            val picks = mutableListOf<Pair<String, Int>>()
            var remainingBudget = budget
            for (cand in eligible) {
                if (remainingSlots <= 0) break
                val chainKey = canonicalSkillChainKey(cand.name, upgradeChains)
                if (chainKey in ownedChains) continue
                if (cand.price > remainingBudget) continue
                picks.add(cand.name to cand.price)
                ownedChains.add(chainKey)
                remainingBudget -= cand.price
                remainingSlots--
            }
            return picks
        }

        /** The ◎ upgrade of an ○ skill, by the name suffix the OCR pass appends. */
        fun isDoubleCircleUpgrade(name: String): Boolean = name.trimEnd().endsWith("◎")

        /**
         * Whether a skill is compatible with the resolved Style preference on every axis. A skill passes when, for each axis with a
         * preference, it either has no commitment on that axis (generic / aptitude-independent) or its value matches. An explicit
         * running style is a hard in-game activation gate and takes precedence over positional inferred styles.
         *
         * @param skillDistance The skill's track distance, or null.
         * @param skillStyle The skill's explicit running style, or null.
         * @param skillInferredStyles The skill's inferred running styles (may be empty).
         * @param skillSurface The skill's track surface, or null.
         * @param prefDistance The preferred track distance, or null for no restriction.
         * @param prefStyle The preferred running style, or null for no restriction.
         * @param prefSurface The preferred track surface, or null for no restriction.
         * @return True if the skill is buyable under the preference.
         */
        fun matchesPreference(
            skillDistance: TrackDistance?,
            skillStyle: RunningStyle?,
            skillInferredStyles: List<RunningStyle>,
            skillSurface: TrackSurface?,
            prefDistance: TrackDistance?,
            prefStyle: RunningStyle?,
            prefSurface: TrackSurface?,
        ): Boolean {
            val distanceOk = prefDistance == null || skillDistance == null || skillDistance == prefDistance
            val surfaceOk = prefSurface == null || skillSurface == null || skillSurface == prefSurface
            val styleOk =
                prefStyle == null ||
                    if (skillStyle != null) {
                        skillStyle == prefStyle
                    } else {
                        skillInferredStyles.isEmpty() || prefStyle in skillInferredStyles
                    }
            return distanceOk && surfaceOk && styleOk
        }

        internal fun knapsackTailAllows(
            filter: CareerEndTailFilter,
            skillDistance: TrackDistance?,
            skillStyle: RunningStyle?,
            skillInferredStyles: List<RunningStyle>,
            skillSurface: TrackSurface?,
            prefDistance: TrackDistance?,
            prefStyle: RunningStyle?,
            prefSurface: TrackSurface?,
        ): Boolean =
            when (filter) {
                CareerEndTailFilter.ANY_SKILL -> true
                CareerEndTailFilter.RUNNING_STYLE -> matchesPreference(skillDistance, skillStyle, skillInferredStyles, skillSurface, null, prefStyle, prefSurface)
                CareerEndTailFilter.PROFILE -> matchesPreference(skillDistance, skillStyle, skillInferredStyles, skillSurface, prefDistance, prefStyle, prefSurface)
            }

        /**
         * Stricter than the knapsack set: negatives and inherited uniques are excluded (their toggles own them), plus
         * the double-circle skip and Style axes.
         */
        fun careerEndFallbackCandidateAllowed(
            isNegative: Boolean,
            isInheritedUnique: Boolean,
            isDoubleCircle: Boolean,
            skipDoubleCircleUpgrades: Boolean,
            matchesAxes: Boolean,
        ): Boolean = !isNegative && !isInheritedUnique && (!skipDoubleCircleUpgrades || !isDoubleCircle) && matchesAxes

        /**
         * Structural only: a purchasable white or gold recovery (never an inherited unique or a negative) that the
         * Style preference accepts and that commits to a distance/style/surface axis or is on the small verified
         * allow-list. Axis-free condition traps (Triple 7s, Shake It Out) fail; inferred styles do not count as
         * commitment.
         */
        internal fun isRecoveryInjectionCandidate(
            skillData: SkillData,
            prefDistance: TrackDistance?,
            prefStyle: RunningStyle?,
            prefSurface: TrackSurface?,
        ): Boolean {
            if (recoveryClassOf(skillData.iconId) == RecoveryClass.NONE) return false
            if (skillData.bIsInheritedUnique || skillData.bIsNegative) return false
            if (!matchesPreference(
                    skillData.trackDistance,
                    skillData.runningStyle,
                    skillData.inferredRunningStyles,
                    skillData.trackSurface,
                    prefDistance,
                    prefStyle,
                    prefSurface,
                )
            ) {
                return false
            }
            val committed = skillData.trackDistance != null || skillData.runningStyle != null || skillData.trackSurface != null
            return committed || skillData.id in GENERAL_RECOVERY_IDS
        }

        /** [price] is the live cumulative screen price. */
        internal data class RecoveryCandidate(
            val name: String,
            val recoveryClass: RecoveryClass,
            val price: Int,
            val skillId: Int,
        )

        /** WHITE before GOLD (cheapest reliable heal), then lowest live price, then skill ID. */
        internal fun pickRecoveryCandidate(candidates: List<RecoveryCandidate>): RecoveryCandidate? =
            candidates.minWithOrNull(
                compareBy({ it.recoveryClass != RecoveryClass.WHITE }, { it.price }, { it.skillId }),
            )

        /**
         * Resolves the track surface filter from [setting]. Under `no_preference`, falls back to the trainee's dominant
         * surface aptitude once aptitudes have been read (so a turf trainee never buys Dirt skills), while keeping no
         * restriction when aptitudes are unread or tied (dual-surface trainees).
         */
        internal fun resolvePreferredTrackSurface(
            setting: String,
            aptitudesUpdated: Boolean,
            turfAptitude: Aptitude,
            dirtAptitude: Aptitude,
            defaultSurface: TrackSurface,
        ): TrackSurface? =
            when (setting.lowercase()) {
                "no_preference" ->
                    when {
                        !aptitudesUpdated -> null
                        turfAptitude == dirtAptitude -> null
                        else -> defaultSurface
                    }
                else -> TrackSurface.fromName(setting)
            }

        /** A white or gold recovery that matches the target [distance], [style], and [surface]; a null axis imposes no restriction on that axis. */
        internal fun isUsableRecovery(
            skillData: SkillData,
            style: RunningStyle?,
            distance: TrackDistance? = null,
            surface: TrackSurface? = null,
        ): Boolean =
            recoveryClassOf(skillData.iconId) != RecoveryClass.NONE &&
                matchesPreference(
                    skillData.trackDistance,
                    skillData.runningStyle,
                    skillData.inferredRunningStyles,
                    skillData.trackSurface,
                    distance,
                    style,
                    surface,
                )

        /** The first of [names] that is a usable recovery, or null. Inherited-unique recoveries count, though no recovery path buys them. */
        internal fun ownedUsableRecovery(
            names: Iterable<String>,
            style: RunningStyle?,
            dataOf: (String) -> SkillData?,
            distance: TrackDistance? = null,
            surface: TrackSurface? = null,
        ): String? =
            names.firstOrNull { name -> dataOf(name)?.let { isUsableRecovery(it, style, distance, surface) } == true }

        /** The plan's usable recoveries in plan order, never inherited uniques. */
        internal fun plannedRecoveryNames(
            planNames: List<String>,
            style: RunningStyle?,
            dataOf: (String) -> SkillData?,
            distance: TrackDistance? = null,
            surface: TrackSurface? = null,
        ): List<String> =
            planNames.filter { name -> dataOf(name)?.let { !it.bIsInheritedUnique && isUsableRecovery(it, style, distance, surface) } == true }

        /**
         * The long-goal session's one recovery: nothing when [ownedRecovery] is set, else the first planned recovery [pickPlanned] can buy
         * within the budget, else the injection pick.
         */
        internal fun selectLongGoalRecovery(
            ownedRecovery: String?,
            plannedRecoveries: List<String>,
            pickPlanned: (String) -> Map<String, Int>,
            pickInjection: () -> Map<String, Int>,
        ): Map<String, Int> {
            if (ownedRecovery != null) return emptyMap()
            for (name in plannedRecoveries) {
                val picked = pickPlanned(name)
                if (picked.isNotEmpty()) return picked
            }
            return pickInjection()
        }

        /** The rank fill spends leftovers by ratio, so it skips negatives (their toggle owns them) and skills that add no rating. */
        fun rankFillAllows(isNegative: Boolean, evaluationPoints: Int): Boolean = !isNegative && evaluationPoints > 0

        /**
         * Critical-race and long-goal callers in Campaign have no per-turn attempt counter: returning false leaves
         * the race turn out of handledCriticalRaceTurns while performGlobalChecks still returns true, reopening Skills on the same
         * turn indefinitely. Returning true after recording the failed outcome caps those triggers at one session per
         * race; career-end, finals, and high-water callers have their own retry or finalization guards and keep false.
         */
        internal fun shouldReturnHandledOnAbort(trigger: SkillCheckTrigger?): Boolean =
            trigger == SkillCheckTrigger.CRITICAL_RACE || trigger == SkillCheckTrigger.LONG_GOAL_RECOVERY

        /**
         * Only a session that genuinely saw at least one real parsed row updates [PlannedSkillEvidenceStore];
         * [sessionPlanningScanComplete] is passed through so a partial scan merges newly seen rows and confirmed
         * purchases without clearing previously observed planned skills.
         */
        internal fun shouldRecordPlannedSkillEvidence(
            outcome: SkillSpendOutcome,
            hasRealParsedRows: Boolean,
        ): Boolean =
            hasRealParsedRows &&
                outcome in setOf(SkillSpendOutcome.COMMITTED, SkillSpendOutcome.COMMIT_UNVERIFIED, SkillSpendOutcome.NOTHING_TO_BUY)

        /** Grand Concert's event golds (508 to 633 rating). A rank plan that spends its whole budget on planned and fill skills never saves up for one. */
        internal val GRAND_CONCERT_RESERVED_GOLDS: List<String> = listOf("See Ya Later!", "I Wanna Win with You", "Come What May")

        /**
         * Rank objective in Grand Concert, high-water and pre-finals sessions only: offered golds that fit claim the budget before anything else
         * (highest rating first), and the live cost of each one that does not fit is held back from the rest of the session. That cost exceeds what
         * is left, so the session then plans nothing else and the SP carries. Returns the golds to plan first and the SP held back (none and 0 elsewhere).
         * On the last turn [turn] nothing is held: only the career-end spend follows, which never reserves, so a hold would only keep skills out of the Finals.
         */
        internal fun reserveForScenarioGolds(
            scenario: String,
            objective: SkillSpendObjective,
            trigger: SkillCheckTrigger?,
            available: List<SkillCandidate>,
            skillPoints: Int,
            turn: Int? = null,
        ): Pair<List<Pair<String, Int>>, Int> {
            val applies =
                objective == SkillSpendObjective.RANK &&
                    GrandConcertScenario.matches(scenario) &&
                    (trigger == SkillCheckTrigger.HIGH_WATER || trigger == SkillCheckTrigger.SCENARIO_FINALS)
            if (!applies) return emptyList<Pair<String, Int>>() to 0

            val holds = turn == null || turn < GrandConcert.CAREER_END_TURN
            val buyFirst = mutableListOf<Pair<String, Int>>()
            var remaining = skillPoints
            var reserved = 0
            val offered =
                available
                    .filter { it.name in GRAND_CONCERT_RESERVED_GOLDS && it.price > 0 }
                    .sortedWith(compareByDescending<SkillCandidate> { it.evaluationPoints }.thenBy { it.price }.thenBy { it.name })
            for (gold in offered) {
                if (gold.price <= remaining) {
                    buyFirst.add(gold.name to gold.price)
                    remaining -= gold.price
                } else if (holds) {
                    reserved += gold.price
                }
            }
            return buyFirst to reserved
        }

        /** Live cost of the cheapest offered gold [reserveForScenarioGolds] held back instead of planning; at that SP a session can buy one. */
        internal fun cheapestHeldGold(available: List<SkillCandidate>, plannedGolds: List<Pair<String, Int>>): Int? =
            available
                .filter { it.name in GRAND_CONCERT_RESERVED_GOLDS && it.price > 0 && plannedGolds.none { (name, _) -> name == it.name } }
                .minOfOrNull { it.price }

        /**
         * Pure calculation function that determines which skills to buy using the Optimize Rank strategy.
         *
         * Greedily selects skills with the highest evaluation-point-to-price ratio within
         * the available budget.
         *
         * @param candidates List of available skills for purchase.
         * @param budget Available skill points to spend.
         * @param alreadyPlanned Skills already planned for purchase (to avoid duplicates).
         * @param skipDoubleCircle When true, exclude ◎ upgrades so the budget spreads across more ○ skills.
         * @return Ordered list of (name, price) pairs representing skills to buy.
         */
        fun calculateOptimizeRankPurchases(
            candidates: List<SkillCandidate>,
            budget: Int,
            alreadyPlanned: List<String> = emptyList(),
            skipDoubleCircle: Boolean = false,
        ): List<Pair<String, Int>> {
            val result = mutableListOf<Pair<String, Int>>()
            var remaining = budget

            val sorted =
                candidates
                    .filter { it.name !in alreadyPlanned && it.price > 0 && rankFillAllows(it.isNegative, it.evaluationPoints) && (!skipDoubleCircle || !isDoubleCircleUpgrade(it.name)) }
                    .sortedByDescending { it.evaluationPointRatio }

            for (skill in sorted) {
                if (skill.price <= remaining) {
                    result.add(skill.name to skill.price)
                    remaining -= skill.price
                }
            }

            return result
        }

        /** For an upgrade chain only the upgraded form activates, so scores are not summed. */
        data class KnapsackChoice(
            val items: List<SkillCandidate>,
        ) {
            /**
             * SP cost: the LAST item's price, not the sum. A chain member's screen price already includes its
             * unpurchased prerequisites, so summing charged the base twice and made the DP under-buy gold/◎ upgrades.
             */
            val cost: Int = items.lastOrNull()?.price ?: 0

            /** Max across the items, not the sum: only the upgrade ◎ activates. */
            val score: Int = items.maxOfOrNull { it.evaluationPoints } ?: 0

            val isSkip: Boolean = items.isEmpty()

            val names: List<String> = items.map { it.name }
        }

        /** A required group (user-planned, negative, inherited unique) has no skip option. */
        data class KnapsackGroup(
            val choices: List<KnapsackChoice>,
            val isRequired: Boolean = false,
        )

        /**
         * Port of `optimizeGrouped` in `daftuyda/UmaTools` `js/optimizer.js`; empty if a required group is
         * unreachable under the budget.
         */
        fun calculateOptimizeKnapsackPurchases(
            groups: List<KnapsackGroup>,
            budget: Int,
        ): List<Pair<String, Int>> {
            if (groups.isEmpty() || budget <= 0) return emptyList()

            val numGroups = groups.size
            val sentinel = Int.MIN_VALUE / 4 // Avoids overflow when added to a positive score
            val budgetLimit = budget

            var dpPrev = IntArray(budgetLimit + 1) { 0 }
            var dpCurr = IntArray(budgetLimit + 1) { sentinel }

            val choice = Array(numGroups + 1) { IntArray(budgetLimit + 1) { -1 } }

            for (g in 1..numGroups) {
                val group = groups[g - 1]
                val opts = group.choices
                val skipAllowed = !group.isRequired || opts.any { it.isSkip }

                for (b in 0..budgetLimit) {
                    if (skipAllowed) {
                        dpCurr[b] = dpPrev[b]
                        choice[g][b] = -1
                    } else {
                        dpCurr[b] = sentinel
                        choice[g][b] = -1
                    }

                    for (k in opts.indices) {
                        val o = opts[k]
                        if (o.isSkip) continue
                        val w = o.cost.coerceAtLeast(0)
                        val v = o.score.coerceAtLeast(0)
                        if (w <= b && dpPrev[b - w] > sentinel / 2) {
                            val cand = dpPrev[b - w] + v
                            if (cand > dpCurr[b]) {
                                dpCurr[b] = cand
                                choice[g][b] = k
                            }
                        }
                    }
                }

                val tmp = dpPrev
                dpPrev = dpCurr
                dpCurr = tmp
                dpCurr.fill(sentinel)
            }

            if (dpPrev[budgetLimit] <= sentinel / 2) {
                return emptyList()
            }

            val result = mutableListOf<Pair<String, Int>>()
            var remaining = budgetLimit
            val pickedGroups = mutableListOf<KnapsackChoice>()
            for (g in numGroups downTo 1) {
                val k = choice[g][remaining]
                if (k < 0) continue // Skipped this group
                val picked = groups[g - 1].choices[k]
                if (picked.isSkip) continue
                pickedGroups.add(picked)
                remaining -= picked.cost
            }

            // Reverse into selection order (base before upgrade within each chain).
            for (choice in pickedGroups.asReversed()) {
                var previousChainPrice = 0
                for (item in choice.items) {
                    // Chain members carry cumulative screen prices, so emit each link's increment (what the screen
                    // charges once earlier links are owned); clamped because an OCR misread can break the
                    // invariant.
                    result.add(item.name to (item.price - previousChainPrice).coerceAtLeast(0))
                    previousChainPrice = item.price
                }
            }
            return result
        }

        /** Skills sharing an upgrade chain become one group; the rest become [skip, pick] singletons. */
        fun buildKnapsackGroups(
            candidates: List<SkillCandidate>,
            upgradeChains: Map<String, List<String>>,
            requiredNames: Set<String> = emptySet(),
        ): List<KnapsackGroup> {
            val byName: Map<String, SkillCandidate> = candidates.associateBy { it.name }
            val processedNames = mutableSetOf<String>()
            val groups = mutableListOf<KnapsackGroup>()

            for (candidate in candidates) {
                if (candidate.name in processedNames) continue

                // The map may key by any chain member; the value is the full ordered chain.
                val chain: List<String> = upgradeChains[candidate.name].orEmpty()
                val chainPresent: List<SkillCandidate> =
                    if (chain.isNotEmpty()) {
                        chain.mapNotNull { byName[it] }
                    } else {
                        listOf(candidate)
                    }

                if (chainPresent.size <= 1) {
                    val item = chainPresent.firstOrNull() ?: candidate
                    val isRequired = item.name in requiredNames
                    val choices =
                        buildList {
                            if (!isRequired) add(KnapsackChoice(emptyList()))
                            add(KnapsackChoice(listOf(item)))
                        }
                    groups.add(KnapsackGroup(choices, isRequired))
                    processedNames.add(item.name)
                    continue
                }

                val chainRequired = chainPresent.any { it.name in requiredNames }
                val choices =
                    buildList {
                        if (!chainRequired) add(KnapsackChoice(emptyList()))
                        for (i in chainPresent.indices) {
                            add(KnapsackChoice(chainPresent.subList(0, i + 1).toList()))
                        }
                    }
                groups.add(KnapsackGroup(choices, chainRequired))
                chainPresent.forEach { processedNames.add(it.name) }
            }

            return groups
        }

        /**
         * Pure calculation function that determines which skills to buy using the common strategy.
         *
         * Buys in order: ready-to-evolve gold skills, negative skills, inherited unique skills, then user-planned skills,
         * respecting the budget and enabled flags.
         *
         * @param candidates All available skill candidates.
         * @param budget Available skill points to spend.
         * @param settings Configuration for which skill types to buy.
         * @return Ordered list of (name, price) pairs representing skills to buy.
         */
        fun calculateCommonPurchases(
            candidates: List<SkillCandidate>,
            budget: Int,
            settings: SkillPlanSettings,
        ): List<Pair<String, Int>> {
            val result = mutableListOf<Pair<String, Int>>()
            var remaining = budget
            val bought = mutableSetOf<String>()

            // Phase 0: Gold skills marked Ready to evolve. Buying one unlocks its evolution at career end.
            if (settings.bBuyReadyToEvolve) {
                for (skill in candidates.filter { it.isReadyToEvolve }) {
                    if (skill.name in bought) continue
                    if (skill.price <= remaining) {
                        result.add(skill.name to skill.price)
                        remaining -= skill.price
                        bought.add(skill.name)
                    }
                }
            }

            // Phase 1: Negative skills
            if (settings.bEnableBuyNegativeSkills) {
                for (skill in candidates.filter { it.isNegative }) {
                    if (skill.name in bought) continue
                    if (skill.price <= remaining) {
                        result.add(skill.name to skill.price)
                        remaining -= skill.price
                        bought.add(skill.name)
                    }
                }
            }

            // Phase 2: Inherited unique skills
            if (settings.bEnableBuyInheritedUniqueSkills) {
                for (skill in candidates.filter { it.isInheritedUnique }) {
                    if (skill.name in bought) continue
                    if (skill.price <= remaining) {
                        result.add(skill.name to skill.price)
                        remaining -= skill.price
                        bought.add(skill.name)
                    }
                }
            }

            // Phase 3: User-planned skills (in the order specified by plan)
            for (skill in candidates.filter { it.isUserPlanned }) {
                if (skill.name in bought) continue
                if (skill.price <= remaining) {
                    result.add(skill.name to skill.price)
                    remaining -= skill.price
                    bought.add(skill.name)
                }
            }

            return result
        }

        /**
         * Pure calculation function that combines common and strategy-specific purchases.
         *
         * @param candidates All available skill candidates.
         * @param budget Available skill points to spend.
         * @param settings Configuration for the skill plan.
         * @param skipDoubleCircle When true, exclude ◎ upgrades from the strategy-specific phase so the
         *   budget spreads across more ○ skills. The common phase (negative/inherited/user-planned) is
         *   intentionally unaffected — those are explicit picks, not opportunistic ratio fill.
         * @param allowStrategyTail When false (2B-1 planned-only shaping, Adaptive + sparks), stop after
         *   the common phases: the strategy-specific tail never runs and the leftover budget stays
         *   unspent. The common phases are unaffected -- planned skills and the inherited/negative
         *   toggles behave exactly as always.
         * @return Ordered list of (name, price) pairs representing all skills to buy.
         */
        fun calculateSkillPurchases(
            candidates: List<SkillCandidate>,
            budget: Int,
            settings: SkillPlanSettings,
            skipDoubleCircle: Boolean = false,
            allowStrategyTail: Boolean = true,
        ): List<Pair<String, Int>> {
            if (!settings.bIsEnabled) return emptyList()

            val result = mutableListOf<Pair<String, Int>>()

            // Common purchases first
            val common = calculateCommonPurchases(candidates, budget, settings)
            result.addAll(common)
            val spent = common.sumOf { it.second }
            val alreadyBought = common.map { it.first }

            // Planned-only: the strategy tail is skipped and leftover budget accepted.
            if (!allowStrategyTail) return result

            // Drop ◎ upgrades up front when the toggle is on so every strategy below, including the knapsack DP's
            // ○ -> ◎ chain group, only sees the ○ form.
            val remainingCandidates =
                candidates.filter {
                    it.name !in alreadyBought && (!skipDoubleCircle || !isDoubleCircleUpgrade(it.name))
                }
            val strategyPurchases =
                when (settings.strategy) {
                    SpendingStrategy.DEFAULT, SpendingStrategy.OPTIMIZE_RANK -> {
                        calculateOptimizeRankPurchases(remainingCandidates, budget - spent, alreadyBought)
                    }
                    SpendingStrategy.OPTIMIZE_SKILLS -> {
                        // For OPTIMIZE_SKILLS, filter by community tier first, then fall back to rank
                        val tiered =
                            remainingCandidates
                                .filter { it.communityTier != null }
                                .sortedWith(compareBy<SkillCandidate> { it.communityTier }.thenByDescending { it.evaluationPointRatio })
                        val tieredResult = mutableListOf<Pair<String, Int>>()
                        var tieredRemaining = budget - spent
                        val tieredBought = alreadyBought.toMutableList()
                        for (skill in tiered) {
                            if (skill.name in tieredBought) continue
                            if (skill.price <= tieredRemaining) {
                                tieredResult.add(skill.name to skill.price)
                                tieredRemaining -= skill.price
                                tieredBought.add(skill.name)
                            }
                        }
                        // Fall back to optimize rank for remaining budget
                        val rankFallback =
                            calculateOptimizeRankPurchases(
                                remainingCandidates.filter { it.name !in tieredBought },
                                tieredRemaining,
                                tieredBought,
                            )
                        tieredResult + rankFallback
                    }
                    SpendingStrategy.OPTIMIZE_KNAPSACK -> {
                        // No chain map here (it lives in SkillDatabase): singleton groups only; use
                        // [buildKnapsackGroups] for the full benefit.
                        val singletonGroups =
                            remainingCandidates.map { c ->
                                KnapsackGroup(
                                    choices = listOf(KnapsackChoice(emptyList()), KnapsackChoice(listOf(c))),
                                    isRequired = false,
                                )
                            }
                        calculateOptimizeKnapsackPurchases(singletonGroups, budget - spent)
                    }
                }
            result.addAll(strategyPurchases)

            return result
        }
    }

    // //////////////////////////////////////////////////////////////////////////////////////////////////
    // //////////////////////////////////////////////////////////////////////////////////////////////////
    // Debug Tests

    /**
     * Perform a test run of the skill list OCR and purchasing logic using mock skill points.
     *
     * This method allows for testing the skill identification and selection logic without performing actual transactions in the game.
     */
    fun startSkillListBuyTest() {
        // Debug harness (debugMode_startSkillListBuyTest): runs the REAL purchase pass on the current skill list
        // screen instead of the simulation.
        MessageLog.i(TAG, "\n[TEST] Now beginning Skill List Buy test (REAL purchase pass). Waiting up to 30s for the Learn screen...")
        val testSkillList = SkillList(game, campaign)
        var bOnSkillScreen = false
        for (i in 1..30) {
            if (testSkillList.checkCareerCompleteSkillListScreen() || testSkillList.checkSkillListScreen()) {
                bOnSkillScreen = true
                break
            }
            game.wait(1.0, skipWaitingForLoading = true)
        }
        if (!bOnSkillScreen) {
            MessageLog.e(TAG, "[ERROR] startSkillListBuyTest:: Learn/skill-list screen not detected within 30s. Open it in the game and restart the bot.")
            return
        }
        val result: Boolean = start()
        MessageLog.i(TAG, "[TEST] Skill List Buy test complete (start() returned $result).")
    }

    // //////////////////////////////////////////////////////////////////////////////////////////////////
    // //////////////////////////////////////////////////////////////////////////////////////////////////

    /**
     * Retrieve available gold skills marked "Ready to evolve!" on the Skills list.
     * Buying one unlocks its evolution at the end of the career.
     */
    private fun getReadyToEvolveSkills(skillPlanSettings: SkillPlanSettings, skillList: SkillList, skillsToBuy: List<String>, availableSkillPoints: Int): Map<String, Int> {
        if (!skillPlanSettings.bBuyReadyToEvolve) {
            return emptyMap()
        }
        val result: MutableMap<String, Int> = mutableMapOf()
        var remainingSkillPoints = availableSkillPoints
        for ((name, entry) in skillList.getAvailableSkills()) {
            if (name in skillsToBuy || name in result || name in skillList.deadTapSkills) {
                continue
            }
            if (entry.bIsAvailable && entry.evolveState == SkillEvolveState.READY && entry.screenPrice <= remainingSkillPoints) {
                result[name] = entry.screenPrice
                remainingSkillPoints -= entry.screenPrice
                entry.buy()
            }
        }
        return result.toMap()
    }

    /**
     * Retrieve all available negative skills from the skill list.
     *
     * @param skillPlanSettings The [SkillPlanSettings] to follow.
     * @param skillList The [SkillList] to analyze.
     * @param skillsToBuy The list of skills already planned for purchase.
     * @param availableSkillPoints The current amount of available skill points.
     * @return A map of skill names to their prices for the identified negative skills.
     */
    private fun getNegativeSkills(skillPlanSettings: SkillPlanSettings, skillList: SkillList, skillsToBuy: List<String>, availableSkillPoints: Int): Map<String, Int> {
        if (!skillPlanSettings.bEnableBuyNegativeSkills) {
            return emptyMap()
        }

        val result: MutableMap<String, Int> = mutableMapOf()
        var remainingSkillPoints = availableSkillPoints

        val entries: Map<String, SkillListEntry> = skillList.getNegativeSkills()
        for ((name, entry) in entries) {
            // Don't add any duplicate entries.
            if (name in skillsToBuy) {
                continue
            }

            // Auto-obtained rows are skipped: tallying them spent budget on skills that were never purchasable.
            if (entry.bIsAvailable && name !in skillList.deadTapSkills && entry.screenPrice <= remainingSkillPoints) {
                result[name] = entry.screenPrice
                remainingSkillPoints -= entry.screenPrice
                entry.buy()
            }
        }

        return result.toMap()
    }

    /**
     * Retrieve all available inherited unique skills from the skill list.
     *
     * @param skillPlanSettings The [SkillPlanSettings] to follow.
     * @param skillList The [SkillList] to analyze.
     * @param skillsToBuy The list of skills already planned for purchase.
     * @param availableSkillPoints The current amount of available skill points.
     * @return A map of skill names to their prices for the identified inherited unique skills.
     */
    private fun getInheritedUniqueSkills(skillPlanSettings: SkillPlanSettings, skillList: SkillList, skillsToBuy: List<String>, availableSkillPoints: Int): Map<String, Int> {
        if (!skillPlanSettings.bEnableBuyInheritedUniqueSkills) {
            return emptyMap()
        }

        val result: MutableMap<String, Int> = mutableMapOf()
        var remainingSkillPoints = availableSkillPoints

        val entries: Map<String, SkillListEntry> = skillList.getInheritedUniqueSkills()
        for ((name, entry) in entries) {
            if (name in skillsToBuy || name in result) {
                continue
            }

            if (entry.bIsAvailable && name !in skillList.deadTapSkills && entry.screenPrice <= remainingSkillPoints) {
                result[name] = entry.screenPrice
                remainingSkillPoints -= entry.screenPrice
                entry.buy()
            }
        }

        return result.toMap()
    }

    /**
     * Retrieve all available skills from the user's skill plan that are present in the skill list.
     *
     * @param skillPlanSettings The [SkillPlanSettings] to follow.
     * @param skillList The [SkillList] to analyze.
     * @param skillsToBuy The list of skills already planned for purchase.
     * @param availableSkillPoints The current amount of available skill points.
     * @return A map of skill names to their prices for the identified user-planned skills.
     */
    private fun getUserPlannedSkills(skillPlanSettings: SkillPlanSettings, skillList: SkillList, skillsToBuy: List<String>, availableSkillPoints: Int): Map<String, Int> {
        if (skillPlanSettings.skillNames.isEmpty()) {
            return emptyMap()
        }

        val result: MutableMap<String, Int> = mutableMapOf()
        var remainingSkillPoints = availableSkillPoints

        // If two versions of the same skill are in the skill list and plan, prioritize the higher level version.
        // For example, if "Corner Recovery O" and "Swinging Maestro" are both in the plan and list,
        // prioritize "Swinging Maestro". If points are insufficient, attempt to buy "Corner Recovery O" instead.
        for (name in skillPlanSettings.skillNames) {
            // Don't add duplicate or dead-tapped entries.
            if (name in skillsToBuy || name in result || name in skillList.deadTapSkills) {
                continue
            }

            val entry: SkillListEntry? = skillList.getEntry(name)
            if (entry == null) {
                MessageLog.e(TAG, "[ERROR] getUserPlannedSkills:: Failed to find entry for \"$name\".")
                continue
            }

            // Handle exact matches.
            if (entry.bIsAvailable) {
                // Respect the wave budget in plan order: the buyer purchases in scroll order, so an over-budget
                // set stranded the expensive critical skills (careers reached 2500m+ gates without Swinging
                // Maestro).
                if (entry.screenPrice > remainingSkillPoints) {
                    MessageLog.v(
                        TAG,
                        "[SKILLS] getUserPlannedSkills:: Skipping \"$name\" (${entry.screenPrice}pt) - exceeds the remaining wave budget (${remainingSkillPoints}pt).",
                    )
                    continue
                }
                result[name] = entry.screenPrice
                remainingSkillPoints -= entry.screenPrice
                entry.buy()
                continue
            }

            // If no exact match exists, check for in-place upgrade chains.
            // Obtaining a skill hint for an in-place chain skill allows upgrading to any higher versions.
            // Higher versions of non-in-place chains require their own skill hints to unlock.

            // Skip the entry if no downgraded versions exist in the skill list.
            val availableEntry: SkillListEntry = entry.getFirstAvailableDowngrade() ?: continue
            if (availableEntry.name in skillList.deadTapSkills) {
                continue
            }

            // If a downgraded version exists, calculate the sequence of upgrades required to reach the planned skill.
            val upgrades: List<SkillListEntry> = availableEntry.getUpgradesUntil(name)

            // Handle in-place upgrade skill chains.
            if (upgrades.all { it.bIsInPlace }) {
                // Only add entries that haven't already been planned or purchased.
                val unacquired: List<SkillListEntry> =
                    upgrades
                        .filter { it.name !in skillsToBuy && it.name !in result }
                if (unacquired.any { it.name in skillList.deadTapSkills }) {
                    continue
                }

                val totalPrice: Int = unacquired.sumOf { it.price }
                if (totalPrice <= remainingSkillPoints) {
                    unacquired.forEach { it.buy() }
                    val toAdd: Map<String, Int> = unacquired.associate { it.name to it.price }
                    result.putAll(toAdd)
                    remainingSkillPoints -= totalPrice
                }
                continue
            }
        }

        return result.toMap()
    }

    /**
     * Retrieve all available ready-to-evolve, negative, inherited unique, and user-planned skills.
     *
     * These common skill checks are performed across all spending strategies.
     *
     * @param skillPlanSettings The [SkillPlanSettings] to follow.
     * @param skillList The [SkillList] to analyze.
     * @param skillsToBuy The list of skills already planned for purchase.
     * @param availableSkillPoints The current amount of available skill points.
     * @return A map of skill names to their prices for all identified common skills.
     */
    private fun getSkillsToBuyCommon(skillPlanSettings: SkillPlanSettings, skillList: SkillList, skillsToBuy: List<String>, availableSkillPoints: Int): Map<String, Int> {
        val result: MutableMap<String, Int> = mutableMapOf()

        result +=
            getReadyToEvolveSkills(
                skillPlanSettings = skillPlanSettings,
                skillList = skillList,
                skillsToBuy = skillsToBuy,
                availableSkillPoints = availableSkillPoints,
            )

        result +=
            getNegativeSkills(
                skillPlanSettings = skillPlanSettings,
                skillList = skillList,
                skillsToBuy = skillsToBuy + result.keys.toList(),
                availableSkillPoints = availableSkillPoints - result.values.sum(),
            )

        result +=
            getInheritedUniqueSkills(
                skillPlanSettings = skillPlanSettings,
                skillList = skillList,
                skillsToBuy = skillsToBuy + result.keys.toList(),
                availableSkillPoints = availableSkillPoints - result.values.sum(),
            )

        result +=
            getUserPlannedSkills(
                skillPlanSettings = skillPlanSettings,
                skillList = skillList,
                skillsToBuy = skillsToBuy + result.keys.toList(),
                availableSkillPoints = availableSkillPoints - result.values.sum(),
            )

        result +=
            getRecoveryInjectionSkills(
                skillList = skillList,
                skillsToBuy = skillsToBuy + result.keys.toList(),
                availableSkillPoints = availableSkillPoints - result.values.sum(),
            )

        return result.toMap()
    }

    /**
     * Recovery-deficit protection; runs only when the adaptive gate arms, never opens a session itself. Satisfied by
     * a compatible recovery already owned or selected this session (a planned-but-never-observed one does not count:
     * a Potential-gated Cooldown must never block the fallback); otherwise buys the cheapest compatible observed
     * candidate (WHITE before GOLD) from the wave budget.
     */
    private fun getRecoveryInjectionSkills(skillList: SkillList, skillsToBuy: List<String>, availableSkillPoints: Int, longGoalSession: Boolean = false): Map<String, Int> {
        val preferred = resolvePreferredAxes()
        // Every 3000m+ mandatory goal race is a Long Turf race, so the long-goal session targets both axes.
        val axes = if (longGoalSession) preferred.copy(trackDistance = TrackDistance.LONG, trackSurface = TrackSurface.TURF) else preferred
        if (!longGoalSession && !allowsRecoveryInjection(campaign.resolvedSkillThreshold.mode, campaign.skillSpendObjective, axes.trackDistance)) {
            return emptyMap()
        }
        sessionRecoveryRuleActive = true

        val satisfiedBy: String? =
            ownedUsableRecovery(
                names = skillList.getObtainedSkills().keys + campaign.trainee.ownedSkillNames + skillsToBuy,
                style = axes.runningStyle,
                dataOf = { game.skillDatabase.getSkillData(it) },
                distance = axes.trackDistance,
                surface = axes.trackSurface,
            )
        if (satisfiedBy != null) {
            sessionRecoveryRequired = false
            MessageLog.i(TAG, "[SKILLS] Recovery protection satisfied by '$satisfiedBy'.")
            return emptyMap()
        }
        sessionRecoveryRequired = true

        val candidates: List<RecoveryCandidate> =
            skillList.getAvailableSkills().values
                .filter { entry ->
                    entry.name !in skillsToBuy &&
                        entry.bIsAvailable &&
                        entry.screenPrice > 0 &&
                        // Same dead-tap exclusion as every other candidate source.
                        entry.name !in skillList.deadTapSkills &&
                        isRecoveryInjectionCandidate(entry.skillData, axes.trackDistance, axes.runningStyle, axes.trackSurface)
                }
                .map { RecoveryCandidate(it.name, recoveryClassOf(it.skillData.iconId), it.screenPrice, it.skillData.id) }
        val choice: RecoveryCandidate? = pickRecoveryCandidate(candidates)
        if (choice == null) {
            MessageLog.i(TAG, "[SKILLS] Recovery protection found no compatible observed candidate.")
            return emptyMap()
        }
        if (choice.price > availableSkillPoints) {
            MessageLog.i(
                TAG,
                "[SKILLS] Recovery protection candidate '${choice.name}' costs ${choice.price} SP and does not fit the remaining budget ($availableSkillPoints SP).",
            )
            return emptyMap()
        }
        val entry: SkillListEntry = skillList.getAvailableSkills()[choice.name] ?: return emptyMap()
        entry.buy()
        sessionRecoverySkill = choice.name
        sessionRecoveryObservedPrice = choice.price
        MessageLog.i(TAG, "[SKILLS] Recovery protection selected '${choice.name}' at ${choice.price} SP.")
        return mapOf(choice.name to choice.price)
    }

    /** Whether [names] hold a recovery usable on a 3000m+ Long Turf goal race; lets the long-goal trigger skip opening the screen. */
    internal fun ownsUsableRecovery(names: Collection<String>): Boolean =
        ownedUsableRecovery(
            names = names,
            style = resolvePreferredAxes().runningStyle,
            dataOf = { game.skillDatabase.getSkillData(it) },
            distance = TrackDistance.LONG,
            surface = TrackSurface.TURF,
        ) != null

    /** Recovery only for a 3000m+ goal race, so the threshold keeps governing every other purchase: no golds, uniques, negatives or strategy tail. */
    private fun getLongGoalRecoverySkills(skillPlanSettings: SkillPlanSettings, skillList: SkillList, availableSkillPoints: Int): Map<String, Int> {
        val style: RunningStyle? = resolvePreferredAxes().runningStyle
        val dataOf: (String) -> SkillData? = { game.skillDatabase.getSkillData(it) }
        val ownedRecovery: String? =
            ownedUsableRecovery(
                names = skillList.getObtainedSkills().keys + campaign.trainee.ownedSkillNames,
                style = style,
                dataOf = dataOf,
                distance = TrackDistance.LONG,
                surface = TrackSurface.TURF,
            )
        if (ownedRecovery != null) {
            MessageLog.i(TAG, "[SKILLS] Long-goal recovery already owned: '$ownedRecovery'. Buying nothing.")
        }
        val picked: Map<String, Int> =
            selectLongGoalRecovery(
                ownedRecovery = ownedRecovery,
                plannedRecoveries = plannedRecoveryNames(skillPlanSettings.skillNames, style, dataOf, distance = TrackDistance.LONG, surface = TrackSurface.TURF),
                pickPlanned = { name -> getUserPlannedSkills(skillPlanSettings.copy(skillNames = listOf(name)), skillList, emptyList(), availableSkillPoints) },
                pickInjection = { getRecoveryInjectionSkills(skillList, emptyList(), availableSkillPoints, longGoalSession = true) },
            )
        if (picked.isNotEmpty()) {
            MessageLog.i(TAG, "[SKILLS] Long-goal recovery selected: ${picked.entries.joinToString(", ") { "${it.key} (${it.value} SP)" }}.")
        } else if (ownedRecovery == null) {
            MessageLog.i(TAG, "[SKILLS] Long-goal recovery found nothing that fits $availableSkillPoints SP.")
        }
        return picked
    }

    /**
     * Retrieve all available skills following the default spending strategy.
     *
     * Currently, this strategy is synonymous with OPTIMIZE_RANK.
     *
     * @param skillPlanSettings The [SkillPlanSettings] to follow.
     * @param skillList The [SkillList] to analyze.
     * @param skillsToBuy The list of skills already planned for purchase.
     * @param availableSkillPoints The current amount of available skill points.
     * @return A map of skill names to their prices for the default strategy.
     */
    private fun getSkillsToBuyDefaultStrategy(skillPlanSettings: SkillPlanSettings, skillList: SkillList, skillsToBuy: List<String>, availableSkillPoints: Int): Map<String, Int> {
        // Currently does not implement additional logic beyond common skills.
        return emptyMap()
    }

    /** The resolved Style preference for each axis (null = no restriction). */
    private data class PreferredAxes(
        /** The resolved preferred running style, or null for no restriction. */
        val runningStyle: RunningStyle?,
        /** The resolved preferred track distance, or null for no restriction. */
        val trackDistance: TrackDistance?,
        /** The resolved preferred track surface, or null for no restriction. */
        val trackSurface: TrackSurface?,
    )

    /**
     * Resolve the global Style preference settings into concrete enum values, applying the no_preference / inherit rules.
     * Shared by Optimize Skills, Optimize Rank, and the knapsack candidate filter so the Style preference is applied
     * identically across every spending strategy.
     *
     * @return The resolved running style, track distance, and track surface (any of which may be null for no restriction).
     */
    private fun resolvePreferredAxes(): PreferredAxes {
        val runningStyle: RunningStyle? =
            when (skillSettingRunningStyleString.lowercase()) {
                "no_preference" -> null
                "inherit" -> RunningStyle.fromShortName(racingSettingRunningStyleString) ?: campaign.trainee.runningStyle
                else -> RunningStyle.fromName(skillSettingRunningStyleString)
            }
        val trackDistance: TrackDistance? =
            when (skillSettingTrackDistanceString.lowercase()) {
                "no_preference" -> null
                "inherit" -> TrackDistance.fromName(trainingSettingTrackDistanceString) ?: campaign.trainee.trackDistance
                else -> TrackDistance.fromName(skillSettingTrackDistanceString)
            }
        val trackSurface: TrackSurface? =
            resolvePreferredTrackSurface(
                setting = skillSettingTrackSurfaceString,
                aptitudesUpdated = campaign.trainee.bHasUpdatedAptitudes,
                turfAptitude = campaign.trainee.checkTrackSurfaceAptitude(TrackSurface.TURF),
                dirtAptitude = campaign.trainee.checkTrackSurfaceAptitude(TrackSurface.DIRT),
                defaultSurface = campaign.trainee.trackSurface,
            )
        return PreferredAxes(runningStyle, trackDistance, trackSurface)
    }

    /**
     * Retrieve all available skills following the OptimizeSkills strategy.
     *
     * This strategy calculates optimal skills based on a community tier list and evaluates them based on their rank-to-price ratio. It filters skills to match user-specified aptitudes for running
     * style, track distance, and track surface.
     *
     * @param skillPlanSettings The [SkillPlanSettings] to follow.
     * @param skillList The [SkillList] to analyze.
     * @param skillsToBuy The list of skills already planned for purchase.
     * @param availableSkillPoints The current amount of available skill points.
     * @return A map of skill names to their prices for the OptimizeSkills strategy.
     */
    private fun getSkillsToBuyOptimizeSkillsStrategy(skillPlanSettings: SkillPlanSettings, skillList: SkillList, skillsToBuy: List<String>, availableSkillPoints: Int): Map<String, Int> {
        val result: MutableMap<String, Int> = mutableMapOf()
        var remainingSkillPoints = availableSkillPoints

        val (preferredRunningStyle, preferredTrackDistance, preferredTrackSurface) = resolvePreferredAxes()

        MessageLog.d(TAG, "[DEBUG] getSkillsToBuyOptimizeSkillsStrategy:: Using preferred running style: $preferredRunningStyle")
        MessageLog.d(TAG, "[DEBUG] getSkillsToBuyOptimizeSkillsStrategy:: Using preferred track distance: $preferredTrackDistance")
        MessageLog.d(TAG, "[DEBUG] getSkillsToBuyOptimizeSkillsStrategy:: Using preferred track surface: $preferredTrackSurface")

        // Retrieve available skills matching every resolved preference axis.
        fun getFilteredSkills(remainingSkillPoints: Int): Map<String, SkillListEntry> =
            skillList.getAvailableSkills().filterValues { entry ->
                entry.name !in skillList.deadTapSkills &&
                    entry.screenPrice <= remainingSkillPoints &&
                    matchesPreference(
                        entry.trackDistance,
                        entry.runningStyle,
                        entry.inferredRunningStyles,
                        entry.trackSurface,
                        preferredTrackDistance,
                        preferredRunningStyle,
                        preferredTrackSurface,
                    )
            }

        // Iterate until no more affordable skills are found, as purchasing can unlock new options.
        val maxIterations = 10
        var i = 0
        var remainingSkills: Map<String, SkillListEntry> = getFilteredSkills(remainingSkillPoints)
        while (remainingSkills.any { it.value.screenPrice <= remainingSkillPoints }) {
            // Group entries by community tier, with higher tiers prioritized.
            val groupedByCommunityTier: Map<Int?, List<SkillListEntry>> =
                remainingSkills.values
                    .groupBy { it.communityTier }
                    .toSortedMap(compareBy { it })

            // Iterate from the highest tier to lowest, ignoring unranked (null) entries.
            for ((communityTier, group) in groupedByCommunityTier) {
                if (communityTier == null) {
                    continue
                }

                // Sort within the tier by evaluation point ratio.
                val sortedByPointRatio: List<SkillListEntry> = group.sortedByDescending { it.evaluationPointRatio }
                for (entry in sortedByPointRatio) {
                    // Don't add duplicate entries.
                    if (entry.name in result || entry.name in skillsToBuy) {
                        continue
                    }

                    if (skipDoubleCircleUpgrades && isDoubleCircleUpgrade(entry.name)) {
                        continue
                    }

                    if (!entry.bIsAvailable || entry.screenPrice > remainingSkillPoints) {
                        continue
                    }

                    result[entry.name] = entry.screenPrice
                    remainingSkillPoints -= entry.screenPrice
                    entry.buy()
                }
            }

            remainingSkills = getFilteredSkills(remainingSkillPoints)
            if (i++ > maxIterations) {
                break
            }
        }

        // Spend remaining skill points using the Optimize Rank strategy.
        result +=
            getSkillsToBuyOptimizeRankStrategy(
                skillPlanSettings = skillPlanSettings,
                skillList = skillList,
                skillsToBuy = skillsToBuy + result.keys.toList(),
                availableSkillPoints = remainingSkillPoints,
            )

        return result.toMap()
    }

    /**
     * Retrieve all available skills following the Optimize Rank strategy.
     *
     * This strategy maximizes total rank by purchasing skills with the highest rank-to-price ratio. User-specified skill aptitudes are ignored in this strategy.
     *
     * @param skillPlanSettings The [SkillPlanSettings] to follow.
     * @param skillList The [SkillList] to analyze.
     * @param skillsToBuy The list of skills already planned for purchase.
     * @param availableSkillPoints The current amount of available skill points.
     * @return A map of skill names to their prices for the Optimize Rank strategy.
     */
    private fun getSkillsToBuyOptimizeRankStrategy(skillPlanSettings: SkillPlanSettings, skillList: SkillList, skillsToBuy: List<String>, availableSkillPoints: Int): Map<String, Int> {
        val result: MutableMap<String, Int> = mutableMapOf()
        var remainingSkillPoints = availableSkillPoints
        val (preferredRunningStyle, preferredTrackDistance, preferredTrackSurface) = resolvePreferredAxes()

        // Iterate until no more affordable skills are found, as purchasing can unlock new options.
        val maxIterations = 10
        var i = 0

        fun rankFillSkills(): Map<String, SkillListEntry> =
            skillList.getAvailableSkills().filterValues {
                it.name !in skillList.deadTapSkills && rankFillAllows(it.skillData.bIsNegative, it.evaluationPoints)
            }
        var remainingSkills: Map<String, SkillListEntry> = rankFillSkills()
        while (remainingSkills.any { it.value.screenPrice <= remainingSkillPoints }) {
            val sortedByPointRatio: List<SkillListEntry> =
                remainingSkills.values
                    .sortedByDescending { it.evaluationPointRatio }

            for (entry in sortedByPointRatio) {
                // Don't add duplicate entries.
                if (entry.name in result || entry.name in skillsToBuy) {
                    continue
                }

                if (skipDoubleCircleUpgrades && isDoubleCircleUpgrade(entry.name)) {
                    continue
                }

                // Strictly respect the Style preference (no_preference resolves to null and never restricts);
                // otherwise OPTIMIZE_RANK bought purely by ratio and off-preference skills leaked in via the
                // leftover tail.
                if (!matchesPreference(
                        entry.trackDistance,
                        entry.runningStyle,
                        entry.inferredRunningStyles,
                        entry.trackSurface,
                        preferredTrackDistance,
                        preferredRunningStyle,
                        preferredTrackSurface,
                    )
                ) {
                    continue
                }

                if (entry.screenPrice > remainingSkillPoints) {
                    continue
                }

                result[entry.name] = entry.screenPrice
                remainingSkillPoints -= entry.screenPrice
                entry.buy()
            }

            remainingSkills = rankFillSkills()

            if (i++ > maxIterations) {
                break
            }
        }

        return result.toMap()
    }

    /**
     * Retrieve skills to purchase using the grouped 0/1 knapsack DP strategy.
     *
     * Builds [KnapsackGroup]s from the live skill list using [SkillDatabase.skillUpgradeChains] so
     * base ○ and its upgrade ◎ form one mutually-exclusive group. The DP picks the optimal combo per
     * group within budget, fixing the greedy-by-ratio bug where a base could be bought now and its
     * upgrade later, wasting the base's cost when only the upgrade activates.
     *
     * Single planning pass + single buy pass: we don't re-run the DP after each purchase like
     * [getSkillsToBuyOptimizeRankStrategy] does for greedy. The DP already considers the full
     * candidate list as a batch, so iterative re-scanning would mostly re-compute the same plan.
     * If any planned skill becomes unavailable mid-execution (e.g. scrolls off-screen), it's
     * picked up by the next skillPointCheck cycle.
     *
     * @param skillPlanSettings The [SkillPlanSettings] to follow.
     * @param skillList The [SkillList] to analyze.
     * @param skillsToBuy The list of skills already planned for purchase by the common phase.
     * @param availableSkillPoints The current amount of available skill points.
     * @return A map of skill names to their prices for the Knapsack strategy.
     */
    private fun getSkillsToBuyOptimizeKnapsackStrategy(
        skillPlanSettings: SkillPlanSettings,
        skillList: SkillList,
        skillsToBuy: List<String>,
        availableSkillPoints: Int,
    ): Map<String, Int> {
        val result: MutableMap<String, Int> = mutableMapOf()
        if (availableSkillPoints <= 0) return result.toMap()

        // Same Style-preference gate as Optimize Skills/Rank (upstream's gate omitted the knapsack).
        val (preferredRunningStyle, preferredTrackDistance, preferredTrackSurface) = resolvePreferredAxes()
        val tailFilter = careerEndTailFilter(campaign.skillSpendObjective, sessionEffectiveTrigger, careerEndBuyAnySkill, preferredRunningStyle != null)
        when (tailFilter) {
            CareerEndTailFilter.RUNNING_STYLE ->
                MessageLog.i(
                    TAG,
                    "[KNAPSACK] Career end with the rank objective: the tail may buy $preferredRunningStyle skills at any distance" +
                        (preferredTrackSurface?.let { " on $it" } ?: "") + ".",
                )
            CareerEndTailFilter.ANY_SKILL -> MessageLog.i(TAG, "[KNAPSACK] Career end with the rank objective: the tail may buy any skill by rating (setting on).")
            CareerEndTailFilter.PROFILE -> Unit
        }
        val available =
            skillList.getAvailableSkills().filterValues { entry ->
                entry.bIsAvailable &&
                    entry.name !in skillsToBuy &&
                    entry.screenPrice > 0 &&
                    // Never re-plan a skill whose taps the game refused this session: the scan can list an owned
                    // skill as buyable and planning it burns a real candidate's budget.
                    entry.name !in skillList.deadTapSkills &&
                    // Drop ◎ upgrades before buildKnapsackGroups, or the chain group still offers [○, ◎] and the
                    // toggle no-ops at careerComplete.
                    (!skipDoubleCircleUpgrades || !isDoubleCircleUpgrade(entry.name)) &&
                    knapsackTailAllows(
                        tailFilter,
                        entry.trackDistance,
                        entry.runningStyle,
                        entry.inferredRunningStyles,
                        entry.trackSurface,
                        preferredTrackDistance,
                        preferredRunningStyle,
                        preferredTrackSurface,
                    )
            }
        if (available.isEmpty()) {
            MessageLog.i(TAG, "[KNAPSACK] No available skills to plan against. Budget remaining: $availableSkillPoints.")
            return result.toMap()
        }

        val candidates: List<SkillCandidate> =
            available.values.map { entry ->
                SkillCandidate(
                    name = entry.name,
                    price = entry.screenPrice,
                    evaluationPoints = entry.evaluationPoints,
                    isNegative = entry.skillData.bIsNegative,
                    isInheritedUnique = entry.skillData.bIsInheritedUnique,
                    isUserPlanned = entry.name in skillPlanSettings.skillNames,
                    communityTier = entry.skillData.communityTier,
                )
            }

        val groups =
            buildKnapsackGroups(
                candidates = candidates,
                upgradeChains = game.skillDatabase.skillUpgradeChains,
                requiredNames = emptySet(), // Common phase already handled user-planned/negative/inherited.
            )

        MessageLog.d(
            TAG,
            "[KNAPSACK] Planning ${candidates.size} candidates across ${groups.size} groups under $availableSkillPoints SP.",
        )

        val plan: List<Pair<String, Int>> = calculateOptimizeKnapsackPurchases(groups, availableSkillPoints)
        if (plan.isEmpty()) {
            MessageLog.i(TAG, "[KNAPSACK] DP returned empty plan (no feasible purchases under budget).")
            return result.toMap()
        }

        val planTotal = plan.sumOf { it.second }
        MessageLog.i(
            TAG,
            "[KNAPSACK] DP plan: ${plan.size} skills for $planTotal SP. Skills: ${plan.joinToString { "${it.first}(${it.second})" }}",
        )

        // Iterate in DP order (base before upgrade within a chain): buying the upgrade requires the base to be owned.
        var remaining = availableSkillPoints
        for ((name, price) in plan) {
            if (price > remaining) {
                MessageLog.w(TAG, "[KNAPSACK] Skipping \"$name\" — DP plan price $price exceeds remaining budget $remaining (live re-scan may have changed prices).")
                continue
            }
            val entry = skillList.getAvailableSkills()[name]
            if (entry == null || !entry.bIsAvailable) {
                MessageLog.w(TAG, "[KNAPSACK] Planned skill \"$name\" no longer available on screen. Skipping.")
                continue
            }
            entry.buy()
            result[name] = entry.screenPrice
            remaining -= entry.screenPrice
        }

        return result.toMap()
    }

    /**
     * Constrained career-end fallback (sparks objective at CAREER_COMPLETE only): spends what the planned phase left
     * on profile-compatible skills, since the game discards unspent points at Finish.
     */
    private fun getSkillsToBuyCareerEndFallback(
        skillList: SkillList,
        skillsToBuy: List<String>,
        availableSkillPoints: Int,
    ): Map<String, Int> {
        val result: MutableMap<String, Int> = mutableMapOf()
        if (availableSkillPoints <= 0) return result.toMap()

        val (preferredRunningStyle, preferredTrackDistance, preferredTrackSurface) = resolvePreferredAxes()
        val available =
            skillList.getAvailableSkills().filterValues { entry ->
                entry.bIsAvailable &&
                    entry.name !in skillsToBuy &&
                    entry.screenPrice > 0 &&
                    // Same dead-tap exclusion as the knapsack strategy.
                    entry.name !in skillList.deadTapSkills &&
                    careerEndFallbackCandidateAllowed(
                        isNegative = entry.skillData.bIsNegative,
                        isInheritedUnique = entry.skillData.bIsInheritedUnique,
                        isDoubleCircle = isDoubleCircleUpgrade(entry.name),
                        skipDoubleCircleUpgrades = skipDoubleCircleUpgrades,
                        matchesAxes =
                            matchesPreference(
                                entry.trackDistance,
                                entry.runningStyle,
                                entry.inferredRunningStyles,
                                entry.trackSurface,
                                preferredTrackDistance,
                                preferredRunningStyle,
                                preferredTrackSurface,
                            ),
                    )
            }
        if (available.isEmpty()) {
            MessageLog.i(TAG, "[KNAPSACK] Career-end fallback found no compatible skills to plan against. Budget remaining: $availableSkillPoints.")
            return result.toMap()
        }

        val candidates: List<SkillCandidate> =
            available.values.map { entry ->
                SkillCandidate(
                    name = entry.name,
                    price = entry.screenPrice,
                    evaluationPoints = entry.evaluationPoints,
                    isNegative = entry.skillData.bIsNegative,
                    isInheritedUnique = entry.skillData.bIsInheritedUnique,
                    isUserPlanned = false,
                    communityTier = entry.skillData.communityTier,
                )
            }
        val groups =
            buildKnapsackGroups(
                candidates = candidates,
                upgradeChains = game.skillDatabase.skillUpgradeChains,
                requiredNames = emptySet(),
            )
        val plan: List<Pair<String, Int>> = calculateOptimizeKnapsackPurchases(groups, availableSkillPoints)
        if (plan.isEmpty()) {
            MessageLog.i(TAG, "[KNAPSACK] Career-end fallback DP returned empty plan (no feasible purchases under budget).")
            return result.toMap()
        }

        val planTotal = plan.sumOf { it.second }
        MessageLog.i(
            TAG,
            "[KNAPSACK] Career-end fallback plan: ${plan.size} compatible skills for $planTotal SP. Skills: ${plan.joinToString { "${it.first}(${it.second})" }}",
        )

        var remaining = availableSkillPoints
        for ((name, price) in plan) {
            if (price > remaining) {
                MessageLog.w(TAG, "[KNAPSACK] Skipping \"$name\" (career-end fallback): plan price $price exceeds remaining budget $remaining.")
                continue
            }
            val entry = skillList.getAvailableSkills()[name]
            if (entry == null || !entry.bIsAvailable) {
                MessageLog.w(TAG, "[KNAPSACK] Career-end fallback skill \"$name\" no longer available on screen. Skipping.")
                continue
            }
            entry.buy()
            result[name] = entry.screenPrice
            remaining -= entry.screenPrice
        }

        return result.toMap()
    }

    /**
     * Retrieve all available skills to purchase based on the specified spending strategy.
     *
     * @param skillPlanSettings The [SkillPlanSettings] to follow.
     * @param skillList The [SkillList] to analyze.
     * @param availableSkillPoints The current amount of available skill points.
     * @return A map of skill names to their prices for all skills to be purchased.
     */
    fun getSkillsToBuy(skillPlanSettings: SkillPlanSettings, skillList: SkillList, availableSkillPoints: Int): Map<String, Int> {
        MessageLog.i(TAG, "[SKILLS] Beginning process of calculating skills to purchase...")

        if (!skillPlanSettings.bIsEnabled) {
            MessageLog.i(TAG, "[SKILLS] Skill plan is disabled. No skills will be purchased.")
            return emptyMap()
        }

        if (sessionEffectiveTrigger == SkillCheckTrigger.LONG_GOAL_RECOVERY) {
            sessionStrategyTailAllowed = false
            return getLongGoalRecoverySkills(skillPlanSettings, skillList, availableSkillPoints)
        }

        val result: MutableMap<String, Int> = mutableMapOf()

        // Live row prices: a gold's row price already includes its unowned base skill.
        val goldCandidates: List<SkillCandidate> =
            skillList.getAvailableSkills().values
                .filter { it.name !in skillList.deadTapSkills }
                .map { SkillCandidate(name = it.name, price = it.screenPrice, evaluationPoints = it.evaluationPoints) }
        val (goldsFirst, reservedSkillPoints) =
            reserveForScenarioGolds(
                scenario = game.scenario,
                objective = campaign.skillSpendObjective,
                trigger = sessionEffectiveTrigger,
                available = goldCandidates,
                skillPoints = availableSkillPoints,
                turn = campaign.date.day,
            )
        sessionHeldGoldCost = if (reservedSkillPoints > 0) cheapestHeldGold(goldCandidates, goldsFirst) else null
        for ((name, price) in goldsFirst) {
            val entry: SkillListEntry = skillList.getAvailableSkills()[name] ?: continue
            entry.buy()
            result[name] = price
            MessageLog.i(TAG, "[SKILLS] Planning the Grand Concert gold \"$name\" ($price SP) before the rest of the plan.")
        }
        if (reservedSkillPoints > 0) {
            MessageLog.i(TAG, "[SKILLS] Holding $reservedSkillPoints SP for an offered Grand Concert gold that does not fit yet; nothing else is bought this session.")
        }
        val planSkillPoints: Int = availableSkillPoints - reservedSkillPoints

        // Execute common skill checks first.
        val isGmMidCareerHighWater =
            grandmastersMidCareerVelocityRamp &&
                GrandmastersScenario.matches(game.scenario) &&
                sessionEffectiveTrigger == SkillCheckTrigger.HIGH_WATER &&
                campaign.date.day in 1..PRE_FINALS_DAY
        val commonSettings: SkillPlanSettings =
            if (isGmMidCareerHighWater) {
                val nonVelocityPlan =
                    skillPlanSettings.skillNames.filter { name ->
                        game.skillDatabase.getSkillData(name)?.let { !isVelocitySkill(it) } ?: true
                    }
                skillPlanSettings.copy(skillNames = nonVelocityPlan)
            } else {
                skillPlanSettings
            }
        result +=
            getSkillsToBuyCommon(
                skillPlanSettings = commonSettings,
                skillList = skillList,
                skillsToBuy = result.keys.toList(),
                availableSkillPoints = planSkillPoints - result.values.sum(),
            )

        // Adaptive + sparks skips the strategy tail so leftover budget is not drained into spark-diluting filler;
        // Manual always allows it.
        val bAllowStrategyTail: Boolean = strategyTailAllowed(campaign.resolvedSkillThreshold.mode, campaign.skillSpendObjective)
        // At CAREER_COMPLETE the game DISCARDS unspent points, so a sparks session extends into the constrained
        // fallback (a live career handed 716 points to Finish under pure planned-only).
        val bCareerEndFallback: Boolean =
            !bAllowStrategyTail &&
                careerEndConstrainedFallbackAllowed(campaign.resolvedSkillThreshold.mode, campaign.skillSpendObjective, sessionEffectiveTrigger)
        sessionStrategyTailAllowed = bAllowStrategyTail
        sessionCareerEndFallback = if (bCareerEndFallback) true else null
        if (isGmMidCareerHighWater) {
            result +=
                getGrandmastersMidCareerVelocitySkills(
                    skillPlanSettings = skillPlanSettings,
                    skillList = skillList,
                    alreadySelected = result.keys,
                    availableSkillPoints = planSkillPoints - result.values.sum(),
                    allowStrategyPool = bAllowStrategyTail,
                )
        } else if (!bAllowStrategyTail) {
            if (bCareerEndFallback) {
                MessageLog.i(
                    TAG,
                    "[SKILLS] Career-end spending (${campaign.skillSpendObjective.token()} objective): planned skills first, then profile-compatible skills (unspent points are discarded by the game at Finish).",
                )
            } else {
                MessageLog.i(
                    TAG,
                    "[SKILLS] Planned-only spending (${campaign.skillSpendObjective.token()} objective): skipping the ${skillPlanSettings.strategy.name} strategy tail.",
                )
            }
        }

        // Execute strategy-specific checks (Grandmasters mid-career HIGH_WATER is capped by the velocity ramp above).
        if (!isGmMidCareerHighWater && bAllowStrategyTail) {
            result +=
                when (skillPlanSettings.strategy) {
                    SpendingStrategy.DEFAULT -> {
                        getSkillsToBuyDefaultStrategy(
                            skillPlanSettings = skillPlanSettings,
                            skillList = skillList,
                            skillsToBuy = result.keys.toList(),
                            availableSkillPoints = planSkillPoints - result.values.sum(),
                        )
                    }

                    SpendingStrategy.OPTIMIZE_SKILLS -> {
                        getSkillsToBuyOptimizeSkillsStrategy(
                            skillPlanSettings = skillPlanSettings,
                            skillList = skillList,
                            skillsToBuy = result.keys.toList(),
                            availableSkillPoints = planSkillPoints - result.values.sum(),
                        )
                    }

                    SpendingStrategy.OPTIMIZE_RANK -> {
                        getSkillsToBuyOptimizeRankStrategy(
                            skillPlanSettings = skillPlanSettings,
                            skillList = skillList,
                            skillsToBuy = result.keys.toList(),
                            availableSkillPoints = planSkillPoints - result.values.sum(),
                        )
                    }

                    SpendingStrategy.OPTIMIZE_KNAPSACK -> {
                        getSkillsToBuyOptimizeKnapsackStrategy(
                            skillPlanSettings = skillPlanSettings,
                            skillList = skillList,
                            skillsToBuy = result.keys.toList(),
                            availableSkillPoints = planSkillPoints - result.values.sum(),
                        )
                    }
                }
        } else if (!isGmMidCareerHighWater && bCareerEndFallback) {
            // Always the knapsack: the one path that enforces the Style-preference axes.
            result +=
                getSkillsToBuyCareerEndFallback(
                    skillList = skillList,
                    skillsToBuy = result.keys.toList(),
                    availableSkillPoints = planSkillPoints - result.values.sum(),
                )
        }

        MessageLog.v(TAG, "================ Skills To Buy =================")
        for ((name, price) in result) {
            MessageLog.v(TAG, "\t$name: $price")
        }
        MessageLog.v(
            TAG,
            "\n\tTOTAL: ${result.values.sum()} / ${if (USE_MOCK_DATA) MOCK_SKILL_POINTS else skillList.skillPoints} pts with ${if (USE_MOCK_DATA) MOCK_SKILL_POINTS else skillList.skillPoints - result.values.sum()} left over pts",
        )
        MessageLog.v(TAG, "================================================")

        return result.toMap()
    }

    /**
     * Grandmasters mid-career velocity ramp: buys at most [GRANDMASTERS_MID_CAREER_VELOCITY_TARGET]
     * distinct velocity skill chains (preferring deeply hinted / cheapest options first and respecting
     * preferred style/distance/surface axes when using the strategy pool) to reach 5 distinct
     * velocity skill chains quickly and cheaply starting in Junior Year through Pre-Finals without
     * draining end-of-career SP.
     */
    private fun getGrandmastersMidCareerVelocitySkills(
        skillPlanSettings: SkillPlanSettings,
        skillList: SkillList,
        alreadySelected: Set<String>,
        availableSkillPoints: Int,
        allowStrategyPool: Boolean,
    ): Map<String, Int> {
        if (availableSkillPoints <= 0) return emptyMap()
        val dataOf: (String) -> SkillData? = { game.skillDatabase.getSkillData(it) }
        val chains = game.skillDatabase.skillUpgradeChains
        val ownedNames: Set<String> =
            skillList.getObtainedSkills().keys + confirmedObservedSkills + campaign.trainee.ownedSkillNames + sessionVerifiedBuys + alreadySelected
        val available = skillList.getAvailableSkills()
        val planVelocityNames =
            skillPlanSettings.skillNames.filter { name ->
                dataOf(name)?.let { isVelocitySkill(it) } == true
            }
        val (preferredRunningStyle, preferredTrackDistance, preferredTrackSurface) = resolvePreferredAxes()

        val plannedCandidates: List<VelocityRampCandidate> =
            planVelocityNames.mapIndexedNotNull { index, name ->
                val entry = available[name] ?: return@mapIndexedNotNull null
                if (!entry.bIsAvailable || entry.name in alreadySelected || entry.name in skillList.deadTapSkills) {
                    return@mapIndexedNotNull null
                }
                VelocityRampCandidate(
                    name = entry.name,
                    price = entry.screenPrice,
                    discount = entry.discount,
                    evaluationPoints = entry.evaluationPoints,
                    priorityIndex = index,
                    isVelocity = isVelocitySkill(entry.skillData),
                )
            }
        val plannedCandidateNames: Set<String> = plannedCandidates.mapTo(mutableSetOf()) { it.name }
        val poolCandidates: List<VelocityRampCandidate> =
            if (allowStrategyPool) {
                available.values
                    .filter { entry ->
                        entry.bIsAvailable &&
                            entry.name !in alreadySelected &&
                            entry.name !in skillList.deadTapSkills &&
                            entry.name !in plannedCandidateNames &&
                            !entry.skillData.bIsNegative &&
                            !entry.skillData.bIsInheritedUnique &&
                            isVelocitySkill(entry.skillData) &&
                            matchesPreference(
                                entry.trackDistance,
                                entry.runningStyle,
                                entry.inferredRunningStyles,
                                entry.trackSurface,
                                preferredTrackDistance,
                                preferredRunningStyle,
                                preferredTrackSurface,
                            )
                    }
                    .map { entry ->
                        VelocityRampCandidate(
                            name = entry.name,
                            price = entry.screenPrice,
                            discount = entry.discount,
                            evaluationPoints = entry.evaluationPoints,
                            priorityIndex = Int.MAX_VALUE,
                            isVelocity = true,
                        )
                    }
            } else {
                emptyList()
            }
        val candidates: List<VelocityRampCandidate> = plannedCandidates + poolCandidates

        val picks =
            selectGrandmastersMidCareerVelocitySkills(
                candidates = candidates,
                ownedSkillNames = ownedNames,
                skillDataOf = dataOf,
                upgradeChains = chains,
                budget = availableSkillPoints,
                day = campaign.date.day,
            )
        val result: MutableMap<String, Int> = mutableMapOf()
        for ((name, _) in picks) {
            val entry = available[name] ?: continue
            if (!entry.bIsAvailable) continue
            entry.buy()
            result[name] = entry.screenPrice
        }
        val ownedAfter = countDistinctVelocityChains(ownedNames + result.keys, dataOf, chains)
        MessageLog.i(
            TAG,
            "[SKILLS] Grandmasters mid-career velocity ramp (day=${campaign.date.day}): picked=${result.size} chains=$ownedAfter/$GRANDMASTERS_MID_CAREER_VELOCITY_TARGET.",
        )
        return result.toMap()
    }

    /** Only independently read chains count. The mutable list also contains simulated buys and pending taps. */
    private fun updateGrandmastersVelocityRampState(skillPlanSettings: SkillPlanSettings, ownedNames: Set<String>, ownedAtParse: Set<String>) {
        if (!grandmastersMidCareerVelocityRamp ||
            !GrandmastersScenario.matches(game.scenario) ||
            sessionEffectiveTrigger != SkillCheckTrigger.HIGH_WATER ||
            campaign.date.day !in 1..PRE_FINALS_DAY
        ) {
            return
        }
        val dataOf: (String) -> SkillData? = { game.skillDatabase.getSkillData(it) }
        val chains = game.skillDatabase.skillUpgradeChains
        val planOwnedNames: Set<String> = ownedNames + ownedAtParse
        sessionGmVelocityChainsOwned = countDistinctVelocityChains(ownedNames, dataOf, chains)
        sessionGmHasPendingNonVelocityPlan =
            skillPlanSettings.skillNames.any { name ->
                val data = dataOf(name)
                data != null && !isVelocitySkill(data) && !isPlannedSkillSatisfiedByOwned(name, planOwnedNames, chains)
            }
    }

    /**
     * Log the details of a detected skill list entry and handle its purchase if planned.
     *
     * @param entry The detected [SkillListEntry].
     * @param point The screen location of the skill's purchase button.
     * @param skillsToBuy The list of skill names planned for purchase.
     * @param skillList The [SkillList] managing the current scan.
     * @return True if all planned skills have been purchased, triggering an early exit; false otherwise.
     */
    private fun onSkillListEntryDetected(entry: SkillListEntry, point: Point, skillsToBuy: List<String>, skillList: SkillList): Boolean {
        // Evaluate exits on every NON-candidate entry, not only after a buy (the post-buy check never re-runs once
        // the last buyable skill is bought, so one unbuyable leftover made every pass walk the full list); a
        // candidate entry gets its buy attempt first since its recorded price may be stale-high.
        val bIsBuyCandidate =
            !entry.bIsObtained && !entry.bIsVirtual && entry.name in skillsToBuy &&
                // A dead-tapped row already ran the full tap-retry budget this session.
                entry.name !in skillList.deadTapSkills
        if (!bIsBuyCandidate) {
            val outstandingSkills: List<String> = skillsToBuy.filter { it !in skillList.getObtainedSkills() }
            if (outstandingSkills.isEmpty()) {
                MessageLog.i(TAG, "[SKILLS] All skills purchased. Exiting loop early...")
                return true
            }
            val bAnyStillBuyable =
                outstandingSkills.any { name ->
                    // An unknown price means the row has not been seen this scan: keep scrolling. Dead-tapped
                    // names never justify more scrolling.
                    val livePrice: Int? = skillList.getAllSkills()[name]?.screenPrice
                    name !in skillList.deadTapSkills && (livePrice == null || livePrice <= skillList.skillPoints)
                }
            if (!bAnyStillBuyable) {
                MessageLog.i(TAG, "[SKILLS] No remaining planned skill fits the ${skillList.skillPoints} SP budget (outstanding: ${outstandingSkills.joinToString(", ")}). Exiting the pass early...")
                return true
            }
            return false
        }

        // Determine if there are other in-place versions of this skill that need to be purchased.
        if (entry.bIsInPlace) {
            for (name in namesBoughtOnInPlaceRow(entry, skillsToBuy, skillList.deadTapSkills)) {
                // Already bought together with the tier below it.
                if (skillList.getAllSkills()[name]?.bIsObtained == true) continue
                recordVerifiedBuy(skillList.buySkill(name, point) ?: break)
            }
        } else {
            skillList.buySkill(entry.name, point)?.let { recordVerifiedBuy(it) }
        }

        // Check if all planned skills have been purchased to allow for an early exit.
        val obtained: Map<String, SkillListEntry> = skillList.getObtainedSkills()
        if (skillsToBuy.all { it in obtained }) {
            MessageLog.i(TAG, "[SKILLS] All skills purchased. Exiting loop early...")
            return true
        }

        return false
    }

    private fun recordVerifiedBuy(charges: List<SkillCharge>) {
        for ((entry, points) in charges) {
            MessageLog.i(TAG, "[INFO] Buying \"${entry.name}\" for $points pts")
            sessionVerifiedBuys.add(entry.name)
            stagedSessionBuys.add(StagedSkillBuy(entry.name, points, entry.skillData.bIsGold))
        }
    }

    // //////////////////////////////////////////////////////////////////////////////////////////////////
    // //////////////////////////////////////////////////////////////////////////////////////////////////

    /**
     * Start the skill purchasing process.
     *
     * This method orchestrates the full flow: identifying affordable skills based on the user's settings and then interacting with the game UI to buy them.
     *
     * @param skillPlanName Optional name of the skill plan to execute. If null, defaults based on career status.
     * @return True if the process completed successfully, false otherwise.
     */
    fun start(skillPlanName: String? = null, trigger: SkillCheckTrigger? = null): Boolean {
        // Null on early-exit paths so those records omit the fields rather than carry stale ones.
        sessionStrategyTailAllowed = null
        sessionCareerEndFallback = null
        sessionEffectiveTrigger = null
        sessionHeldGoldCost = null
        sessionPlanningScanComplete = null
        sessionWaivedUnnamedRow = null
        sessionRecoveryRuleActive = null
        sessionRecoveryRequired = null
        sessionRecoverySkill = null
        sessionRecoveryObservedPrice = null
        sessionVerifiedBuys.clear()
        stagedSessionBuys.clear()
        stagedSpAfterConfirm = null
        stagedCommittedEvidence = null
        lastSpendOutcome = null
        sessionGmVelocityChainsOwned = null
        sessionGmHasPendingNonVelocityPlan = false

        val initialBitmap: Bitmap = game.imageUtils.getSourceBitmap()

        val skillList = SkillList(game, campaign)

        // Verify that the bot is currently at the skill list screen, retrying briefly if the screen is still fading in.
        var bIsCareerComplete: Boolean = skillList.checkCareerCompleteSkillListScreen(initialBitmap)
        var onSkillList: Boolean = bIsCareerComplete || skillList.checkSkillListScreen(initialBitmap)
        val bitmap: Bitmap =
            if (onSkillList) {
                initialBitmap
            } else {
                com.steve1316.uma_android_automation.types.awaitSkillListReady(
                    maxAttempts = 3,
                    create = {
                        val fresh = game.imageUtils.getSourceBitmap()
                        val careerEnd = skillList.checkCareerCompleteSkillListScreen(fresh)
                        if (careerEnd || skillList.checkSkillListScreen(fresh)) {
                            bIsCareerComplete = careerEnd
                            onSkillList = true
                            fresh
                        } else {
                            null
                        }
                    },
                    waitBetween = { game.wait(com.steve1316.uma_android_automation.types.SKILL_LIST_LOAD_RETRY_DELAY_S, skipWaitingForLoading = true) },
                ) ?: initialBitmap
            }
        // The career-end Learn list is too long for the ordinary list budget and the finalization guard approves
        // only a read proven to reach the end, so it gets the dedicated budget.
        if (bIsCareerComplete) skillList.scanBudgetMs = CAREER_END_SCAN_BUDGET_MS
        if (!onSkillList) {
            MessageLog.e(TAG, "[ERROR] start:: Not at skill list screen. Aborting...")
            recordSkillSpend(SkillSpendOutcome.FAILED, trigger, skillPlanName, null)
            return shouldReturnHandledOnAbort(trigger)
        }

        // Determine which skill plan to execute based on the current context.
        val skillPlanSettings: SkillPlanSettings =
            if (skillPlanName == null) {
                val resolvedPlanName = if (bIsCareerComplete) "careerComplete" else "preFinals"
                val resolvedPlan: SkillPlanSettings? = skillPlans[resolvedPlanName]
                if (resolvedPlan == null) {
                    // A degraded/empty plans map must abort gracefully, not crash.
                    MessageLog.e(TAG, "[ERROR] start:: No '$resolvedPlanName' skill plan found (plans map empty or missing the key). Aborting skill purchase.")
                    recordSkillSpend(SkillSpendOutcome.FAILED, trigger, resolvedPlanName, null)
                    skillList.cancelAndExit()
                    return shouldReturnHandledOnAbort(trigger)
                }
                resolvedPlan
            } else {
                val tmpPlan: SkillPlanSettings? = skillPlans[skillPlanName]
                if (tmpPlan == null) {
                    MessageLog.e(TAG, "[ERROR] start:: Invalid skill plan name: $skillPlanName")
                    recordSkillSpend(SkillSpendOutcome.FAILED, trigger, skillPlanName, null)
                    skillList.cancelAndExit()
                    return shouldReturnHandledOnAbort(trigger)
                }
                tmpPlan
            }

        // A null trigger (the debug harness): omit it rather than guess.
        val resolvedPlanKey: String = skillPlanName ?: if (bIsCareerComplete) PLAN_CAREER_COMPLETE else PLAN_PRE_FINALS
        val effectiveTrigger: SkillCheckTrigger? = trigger ?: if (bIsCareerComplete) SkillCheckTrigger.CAREER_COMPLETE else null
        sessionEffectiveTrigger = effectiveTrigger

        // If no purchasing options are enabled, exit early to avoid unnecessary scanning.
        if (
            skillPlanSettings.skillNames.isEmpty() &&
            skillPlanSettings.strategy == SpendingStrategy.DEFAULT &&
            !skillPlanSettings.bEnableBuyInheritedUniqueSkills &&
            !skillPlanSettings.bEnableBuyNegativeSkills &&
            !skillPlanSettings.bBuyReadyToEvolve
        ) {
            MessageLog.w(TAG, "[WARN] start:: Skill Plan is empty and no options to purchase any skills are enabled. Aborting...")
            recordSkillSpend(SkillSpendOutcome.EMPTY_PLAN, effectiveTrigger, resolvedPlanKey, skillPlanSettings)
            skillList.cancelAndExit()
            return true
        }

        // Ensure that the trainee's aptitudes are up-to-date before calculating purchases.
        if (!USE_MOCK_DATA && !campaign.trainee.bHasUpdatedAptitudes) {
            skillList.checkStats()
        }

        val skillPoints: Int =
            if (USE_MOCK_DATA) {
                MOCK_SKILL_POINTS
            } else {
                skillList.detectSkillPoints(bitmap) ?: run {
                    MessageLog.e(TAG, "[ERROR] start:: Failed to detect Skill Points. Aborting...")
                    recordSkillSpend(
                        SkillSpendOutcome.ABORTED_PARSE,
                        effectiveTrigger,
                        resolvedPlanKey,
                        skillPlanSettings,
                        spBefore = null,
                        spAfter = null,
                    )
                    skillList.cancelAndExit()
                    return shouldReturnHandledOnAbort(effectiveTrigger)
                }
            }

        // Mid-career cannot-afford early exit (42 is upstream's approximation, never consumed by the finalization
        // guard). Adaptive careerComplete sessions skip it: the guard needs a complete scan, not a price-floor
        // shortcut.
        if (skillPoints < SKILL_POINTS_EARLY_EXIT_FLOOR) {
            val guardNeedsEvidence =
                campaign.resolvedSkillThreshold.mode == SkillSpendMode.ADAPTIVE && effectiveTrigger == SkillCheckTrigger.CAREER_COMPLETE
            if (!guardNeedsEvidence) {
                MessageLog.i(TAG, "[SKILLS] Skill Points < $SKILL_POINTS_EARLY_EXIT_FLOOR. Cannot afford any skills. Aborting...")
                recordSkillSpend(SkillSpendOutcome.NOTHING_TO_BUY, effectiveTrigger, resolvedPlanKey, skillPlanSettings, spBefore = skillPoints, spAfter = skillPoints)
                skillList.cancelAndExit()
                return true
            }
            MessageLog.i(
                TAG,
                "[SKILLS] Skill Points $skillPoints are below the mid-career early-exit heuristic, but the career-end session still scans so the finalization guard gets complete candidate-exhaustion evidence.",
            )
        }

        // Gather and parse all skill entries from the screen.
        val parsedEntries: Map<String, SkillListEntry> =
            skillList.parseSkillListEntries(bUseMockData = USE_MOCK_DATA, scanHistory = planningScanHistory)
        sessionPlanningScanComplete = if (USE_MOCK_DATA) true else skillList.lastScanComplete
        sessionWaivedUnnamedRow = if (USE_MOCK_DATA) null else skillList.lastScanWaivedUnnamedRow?.formatSummary()
        if (parsedEntries.isEmpty() || skillList.getAllSkills().values.none { !it.bIsVirtual }) {
            MessageLog.e(TAG, "[ERROR] start:: Failed to detect skills.")
            recordSkillSpend(SkillSpendOutcome.ABORTED_PARSE, effectiveTrigger, resolvedPlanKey, skillPlanSettings, spBefore = skillPoints, spAfter = skillPoints)
            skillList.cancelAndExit()
            return shouldReturnHandledOnAbort(effectiveTrigger)
        }

        skillList.printSkillListEntries(verbose = true)

        // Screen-confirmed ownership: the post-planning reset must not clear it or upgrade-chain pricing and
        // ownership reads corrupt.
        val ownedAtParse = skillList.getObtainedSkills().keys.toSet()
        confirmedObservedSkills -= skillList.getAllSkills().filterValues { !it.bIsObtained && !it.bIsVirtual && it.screenPrice > 0 }.keys
        confirmedObservedSkills += skillList.getObtainedSkills().filterValues { !it.bIsVirtual }.keys
        skillList.getAllSkills().values.forEach {
            if (!it.bIsObtained && !it.bIsVirtual) campaign.onSkillOffered(it.name, it.screenPrice, Math.round(it.discount * 100).toInt(), sessionPlanningScanComplete == true)
        }

        // Calculate the list of skills to purchase based on settings and points.
        var skillsToPurchase: Map<String, Int> =
            getSkillsToBuy(
                skillPlanSettings = skillPlanSettings,
                skillList = skillList,
                availableSkillPoints = skillPoints,
            )

        // Exit if no skills were identified for purchase.
        if (skillsToPurchase.isEmpty()) {
            updateGrandmastersVelocityRampState(skillPlanSettings, confirmedObservedSkills.toSet(), ownedAtParse)
            recordSkillSpend(
                SkillSpendOutcome.NOTHING_TO_BUY,
                effectiveTrigger,
                resolvedPlanKey,
                skillPlanSettings,
                spBefore = skillPoints,
                spAfter = skillList.skillPoints,
                skillList = skillList,
            )
            skillList.cancelAndExit()
            campaign.trainee.skillPoints = skillList.skillPoints
            return true
        }

        // Planner output across rounds, deduplicated by name at the first planned price (the `proposed` telemetry
        // set).
        val proposedByName: LinkedHashMap<String, ProposedSkill> = LinkedHashMap()
        val allPlannedNames: MutableSet<String> = mutableSetOf()

        // The scan can list an owned skill as buyable, the DP burns budget on that phantom and its taps die,
        // leaving real candidates unbought (this stalled a queue). So each round re-plans over the live budget
        // with dead-tapped names excluded, and the pool shrinks until the loop converges.
        val maxPlanRounds = 3
        var totalEntriesSeen = 0
        // Saved before the first tap: a kill or an error from here on leaves the picks on screen for the next run to find.
        if (bIsCareerComplete) StartModule.setSkillPicksPending(game.myContext, true)
        for (planRound in 1..maxPlanRounds) {
            for (skill in skillsToPurchase) {
                proposedByName.putIfAbsent(skill.key, ProposedSkill(skill.key, skill.value))
            }
            allPlannedNames += skillsToPurchase.keys
            val verifiedBuysBeforeRound: Int = sessionVerifiedBuys.size
            val deadTapsBeforeRound: Int = skillList.deadTapSkills.size

            skillList.sellAllSkills(preserve = ownedAtParse + sessionVerifiedBuys)

            // Iterate through the list again and perform the confirmed purchases.
            //
            // A single scroll pass is not trusted to cover the whole list: the end-of-list heuristics
            // can conclude "done" early (dropped swipes, or purchases reflowing rows mid-pass), stranding
            // planned skills unbought. Re-run from the top while planned skills remain. Re-runs are safe:
            // obtained entries are skipped in the callback, and already-selected rows no longer present a
            // matchable Skill Up button.
            val maxBuyPasses = 3
            for (buyPass in 1..maxBuyPasses) {
                // Heal a wiped Accessibility grant: the emulator drops the service and every tap silently stops
                // registering.
                if (!game.ensureAccessibilityService()) {
                    MessageLog.e(TAG, "[SKILLS] The Accessibility Service is off and cannot be restored without WRITE_SECURE_SETTINGS; skill taps in this pass will not land.")
                }
                var entriesSeenThisPass = 0
                skillList.parseSkillListEntries { currentList: SkillList, entry: SkillListEntry, point: Point ->
                    entriesSeenThisPass++
                    onSkillListEntryDetected(
                        entry = entry,
                        point = point,
                        skillsToBuy = skillsToPurchase.keys.toList(),
                        skillList = currentList,
                    )
                }
                totalEntriesSeen += entriesSeenThisPass

                val unbought: List<String> = skillsToPurchase.keys.filter { it !in skillList.getObtainedSkills() }
                // Drop what the live budget can no longer cover (prices drift between parse and buy) and dead-
                // tapped names.
                val remaining: List<String> =
                    unbought.filter { name ->
                        val price: Int = skillList.getAllSkills()[name]?.screenPrice ?: skillsToPurchase[name] ?: Int.MAX_VALUE
                        price <= skillList.skillPoints && name !in skillList.deadTapSkills
                    }
                val droppedUnaffordable: List<String> = unbought - remaining.toSet()
                if (droppedUnaffordable.isNotEmpty()) {
                    MessageLog.w(TAG, "[WARN] Dropping ${droppedUnaffordable.size} planned skill(s) no longer buyable with ${skillList.skillPoints} SP: ${droppedUnaffordable.joinToString(", ")}.")
                }
                if (remaining.isEmpty()) {
                    if (buyPass > 1 || droppedUnaffordable.isNotEmpty()) {
                        MessageLog.i(TAG, "[SKILLS] Nothing further to buy after $buyPass buy pass(es). Proceeding.")
                    }
                    break
                }
                if (entriesSeenThisPass == 0) {
                    // The pass saw NOTHING (unreadable list or blocked input): try to clear a blocking dialog first.
                    MessageLog.e(TAG, "[ERROR] Buy pass $buyPass processed zero entries - screen unreadable or input blocked. Attempting dialog recovery before retry.")
                    campaign.handleDialogs()
                    game.wait(1.0, skipWaitingForLoading = true)
                }
                if (buyPass < maxBuyPasses) {
                    MessageLog.w(TAG, "[WARN] Buy pass $buyPass ended with ${remaining.size} planned skill(s) unbought: ${remaining.joinToString(", ")}. Re-running the buy pass...")
                } else {
                    MessageLog.w(TAG, "[WARN] ${remaining.size} planned skill(s) still unbought after $maxBuyPasses buy passes: ${remaining.joinToString(", ")}. Confirming what was bought.")
                }
            }

            if (planRound >= maxPlanRounds) break
            // Extra rounds are CAREER-END ONLY: points expire at Finish and the guard refuses to Finish over
            // spendable money; mid-career, leftover SP is deliberate reserve.
            if (!bIsCareerComplete) break
            val liveSp: Int = skillList.skillPoints
            val stillAffordable: Int =
                classifyRemainingCandidates(buildRemainingCandidates(skillList), liveSp, skipDoubleCircleUpgrades).affordableCount
            if (stillAffordable == 0) break
            val roundProgress: Boolean =
                sessionVerifiedBuys.size > verifiedBuysBeforeRound || skillList.deadTapSkills.size > deadTapsBeforeRound
            if (!roundProgress) {
                MessageLog.w(TAG, "[WARN] Plan round $planRound made no progress ($stillAffordable affordable candidate(s) remain with $liveSp SP); not re-planning against a stuck screen.")
                break
            }
            val nextPlan: Map<String, Int> =
                getSkillsToBuy(
                    skillPlanSettings = skillPlanSettings,
                    skillList = skillList,
                    availableSkillPoints = liveSp,
                )
            if (nextPlan.isEmpty()) {
                MessageLog.i(TAG, "[SKILLS] The classifier counts $stillAffordable affordable candidate(s) but the planner returned no plan under $liveSp SP (strategy filters differ); proceeding to confirm.")
                break
            }
            skillsToPurchase = nextPlan
            MessageLog.i(TAG, "[SKILLS] Plan round ${planRound + 1}: re-planning $stillAffordable remaining affordable candidate(s) under $liveSp SP.")
        }

        // Every pass blind and nothing bought: do not blind-confirm (a misplaced Confirm/Back sequence silently
        // loses selections).
        val boughtAny: Boolean = allPlannedNames.any { it in skillList.getObtainedSkills() && it !in ownedAtParse }
        if (!boughtAny && totalEntriesSeen == 0) {
            MessageLog.e(TAG, "[ERROR] start:: All buy passes processed zero entries and nothing was bought. Not confirming; aborting the skill plan.")
            recordSkillSpend(
                SkillSpendOutcome.ABORTED_PARSE,
                effectiveTrigger,
                resolvedPlanKey,
                skillPlanSettings,
                spBefore = skillPoints,
                spAfter = skillList.skillPoints,
                proposed = proposedByName.values.toList(),
                confirmed = emptyList(),
                skillList = skillList,
            )
            campaign.trainee.skillPoints = skillList.skillPoints
            skillList.cancelAndExit()
            return shouldReturnHandledOnAbort(effectiveTrigger)
        }

        if (!boughtAny && stagedSessionBuys.isEmpty()) {
            MessageLog.i(TAG, "[SKILLS] No planned skills were selected during buy passes ($totalEntriesSeen entries scanned). Exiting without confirming.")
            recordSkillSpend(
                SkillSpendOutcome.NOTHING_TO_BUY,
                effectiveTrigger,
                resolvedPlanKey,
                skillPlanSettings,
                spBefore = skillPoints,
                spAfter = skillList.skillPoints,
                proposed = proposedByName.values.toList(),
                confirmed = emptyList(),
                skillList = skillList,
            )
            campaign.trainee.skillPoints = skillList.skillPoints
            skillList.cancelAndExit()
            return true
        }

        if (!game.ensureAccessibilityService()) {
            MessageLog.e(TAG, "[SKILLS] The Accessibility Service is off and cannot be restored without WRITE_SECURE_SETTINGS; the purchase commit below cannot land.")
        }
        val committed: Boolean = skillList.confirmAndExit()
        val serverCommitted: Boolean = committed || skillList.lastConfirmCommittedOnServer
        if (!serverCommitted) {
            MessageLog.e(TAG, "[ERROR] start:: Purchase commit could not be verified - selections may still be pending on the Learn screen.")
        } else if (!committed) {
            MessageLog.w(TAG, "[WARN] start:: Purchases committed on server but leaving the Learn screen could not be verified; recording committed state.")
        }
        val commitSummary =
            finalizeSkillPlanCommit(
                committed = serverCommitted,
                spBefore = skillPoints,
                spAfterConfirm = skillList.skillPoints,
                stagedBuys = stagedSessionBuys,
                confirmedNamesWhenCommitted = { confirmedPurchases(skillList, allPlannedNames, ownedAtParse) },
                onCommitOwnedSkill = { campaign.trainee.ownedSkillNames.add(it) },
                onCommitSkillBought = { buy -> campaign.onSkillBought(buy.name, buy.spSpent, buy.isGold) },
                onCommitSkillPoints = { campaign.trainee.skillPoints = it },
            )
        if (serverCommitted) {
            confirmedObservedSkills += commitSummary.confirmedNames
            sessionVerifiedBuys.clear()
            stagedSessionBuys.clear()
            updateGrandmastersVelocityRampState(skillPlanSettings, commitSummary.confirmedNames.toSet(), ownedAtParse)
            stagedSpAfterConfirm = null
            stagedCommittedEvidence = null
        } else {
            val committedConfirmed = confirmedPurchases(skillList, allPlannedNames, ownedAtParse)
            val committedIncomplete =
                SkillSpendTelemetry.confirmationIsIncomplete(
                    proposedByName.values.toList(),
                    committedConfirmed.toSet(),
                    skillPoints,
                    skillList.skillPoints,
                )
            stageUnverifiedCommitSnapshot(
                spAfterConfirm = skillList.skillPoints,
                committedEvidence =
                    computeFinalizeEvidence(
                        outcome = SkillSpendOutcome.COMMITTED,
                        trigger = effectiveTrigger,
                        planKey = resolvedPlanKey,
                        skillList = skillList,
                        spAfter = skillList.skillPoints,
                        confirmedIncomplete = committedIncomplete,
                    ),
            )
        }
        recordSkillSpend(
            commitSummary.outcome,
            effectiveTrigger,
            resolvedPlanKey,
            skillPlanSettings,
            spBefore = skillPoints,
            spAfter = commitSummary.spAfter,
            proposed = proposedByName.values.toList(),
            confirmed = commitSummary.confirmedNames,
            skillList = skillList,
        )
        return committed || shouldReturnHandledOnAbort(effectiveTrigger)
    }

    internal fun stageUnverifiedCommitSnapshot(spAfterConfirm: Int, committedEvidence: FinalizeEvidence) {
        stagedSpAfterConfirm = spAfterConfirm
        stagedCommittedEvidence = committedEvidence
    }

    internal fun commitStagedPurchasesOnRetry(committed: Boolean) {
        if (!committed) return
        stagedSessionBuys.forEach { buy ->
            campaign.trainee.ownedSkillNames.add(buy.name)
            campaign.onSkillBought(buy.name, buy.spSpent, buy.isGold)
        }
        stagedSessionBuys.clear()
        stagedSpAfterConfirm?.let { campaign.trainee.skillPoints = it }
        stagedSpAfterConfirm = null
        stagedCommittedEvidence?.let {
            lastSessionEvidence = it.copy(timestampMs = System.currentTimeMillis())
        }
        stagedCommittedEvidence = null
        lastSpendOutcome = SkillSpendOutcome.COMMITTED
    }

    /**
     * On screen as obtained now and not owned at parse. Evidence, never intent: a silently missed tap must not count
     * as a purchase. A next tier bought along with a planned skill counts although nobody planned it.
     */
    private fun confirmedPurchases(skillList: SkillList, planned: Set<String>, ownedAtParse: Set<String>): List<String> {
        val obtained: Map<String, SkillListEntry> = skillList.getObtainedSkills()
        return (planned + sessionVerifiedBuys).filter { it in obtained && it !in ownedAtParse }
    }

    /** Best-effort: runCatching so a corpus failure cannot change what [start] returns. */
    @Suppress("LongParameterList")
    private fun recordSkillSpend(
        outcome: SkillSpendOutcome,
        trigger: SkillCheckTrigger?,
        planKey: String?,
        settings: SkillPlanSettings?,
        spBefore: Int? = null,
        spAfter: Int? = null,
        proposed: List<ProposedSkill> = emptyList(),
        confirmed: List<String> = emptyList(),
        skillList: SkillList? = null,
    ) {
        lastSpendOutcome = outcome
        // The points delta is the arbiter: if purchases happened that the obtained set never saw, every "skipped"
        // verdict below is unsound, so flag the gap and name nothing as unbought.
        val confirmedIncomplete: Boolean =
            SkillSpendTelemetry.confirmationIsIncomplete(proposed, confirmed.toSet(), spBefore, spAfter)
        // Assigned independent of the corpus append: a telemetry IO failure must never blind the Finish guard.
        lastSessionEvidence =
            computeFinalizeEvidence(
                outcome = outcome,
                trigger = trigger,
                planKey = planKey,
                skillList = skillList,
                spAfter = spAfter,
                confirmedIncomplete = confirmedIncomplete,
            )
        runCatching {
            val livePrices: Map<String, Int> =
                skillList?.getAllSkills()?.mapValues { it.value.screenPrice } ?: emptyMap()
            val skipped =
                if (proposed.isEmpty() || confirmedIncomplete) {
                    emptyList()
                } else {
                    SkillSpendTelemetry.deriveSkipped(proposed, confirmed.toSet(), livePrices, spAfter ?: 0)
                }
            val record =
                SkillSpendTelemetry.buildRecord(
                    timestamp = System.currentTimeMillis(),
                    outcome = outcome,
                    trigger = trigger,
                    planKey = planKey,
                    strategy = settings?.strategy?.name,
                    trainee = campaign.trainee.name.ifEmpty { null }?.replace(" ", "_"),
                    scenario = game.scenario.ifEmpty { null }?.replace(" ", "_"),
                    fp = campaign.currentConfigFingerprint(),
                    turn = campaign.date.day,
                    spBefore = spBefore,
                    spAfter = spAfter,
                    proposed = proposed,
                    confirmed = confirmed,
                    skipped = skipped,
                    confirmedIncomplete = confirmedIncomplete,
                    // The ACTING policy Campaign resolved at construction, so the record cannot disagree with the
                    // decision that governed the run.
                    threshold = campaign.resolvedSkillThreshold.value,
                    tier = campaign.resolvedSkillThreshold.tierToken(),
                    reason = campaign.resolvedSkillThreshold.reason,
                    objective = campaign.skillSpendObjective.token(),
                    criticalRace = campaign.activeTriggerContext?.takeIf { it.trigger == trigger }?.criticalRace,
                    criticalRaceSource = campaign.activeTriggerContext?.takeIf { it.trigger == trigger }?.criticalRaceSource,
                    turnsUntilRace = campaign.activeTriggerContext?.takeIf { it.trigger == trigger }?.turnsUntilRace,
                    plannedSkill = campaign.activeTriggerContext?.takeIf { it.trigger == trigger }?.plannedSkill,
                    plannedSkillObservedPrice = campaign.activeTriggerContext?.takeIf { it.trigger == trigger }?.plannedSkillObservedPrice,
                    strategyTailAllowed = sessionStrategyTailAllowed,
                    careerEndFallback = sessionCareerEndFallback,
                    recoveryRuleActive = sessionRecoveryRuleActive,
                    recoveryRequired = sessionRecoveryRequired,
                    recoverySkill = sessionRecoverySkill,
                    recoveryObservedPrice = sessionRecoveryObservedPrice,
                )
            OutcomeCorpus.append(game.myContext, record)
            MessageLog.i(
                TAG,
                "[SKILL_SPEND] ${outcome.token()} plan=$planKey trigger=${trigger?.name ?: "-"} sp=${spBefore ?: "-"}->${spAfter ?: "-"} " +
                    "proposed=${proposed.size} confirmed=${confirmed.size}${if (confirmedIncomplete) " (confirmation incomplete)" else ""}",
            )
        }.onFailure {
            MessageLog.w(TAG, "[SKILL_SPEND] Failed to append the skill-spend record: $it")
        }

        // Only a session that genuinely saw the skill screen updates the observed-availability store
        // (AVAILABLE rows only): a failed parse is not evidence of absence, and a partial scan preserves
        // prior observations while still recording confirmed purchases. Outside the telemetry runCatching
        // so a corpus failure cannot starve it.
        runCatching {
            if (skillList != null &&
                shouldRecordPlannedSkillEvidence(
                    outcome = outcome,
                    hasRealParsedRows = skillList.getAllSkills().values.any { !it.bIsVirtual },
                )
            ) {
                val availableWithPrices: Map<String, Int> =
                    skillList.getAllSkills().filterValues { it.bIsAvailable }.mapValues { it.value.screenPrice }
                campaign.plannedSkillEvidence.recordParse(
                    availableWithPrices = availableWithPrices,
                    parseTurn = campaign.date.day,
                    fromAffordableSession = trigger == SkillCheckTrigger.PLANNED_SKILL_AFFORDABLE,
                    confirmedPurchases = confirmed,
                    scanComplete = sessionPlanningScanComplete == true,
                )
            }
        }.onFailure {
            MessageLog.w(TAG, "[SKILL_SPEND] Failed to update planned-skill evidence: $it")
        }
    }

    /**
     * getAllSkills keeps obtained and virtual rows as explicit freshness facts for [classifyRemainingCandidates];
     * shared with the buy-round loop so both use the same rules, including dead-tap exclusion.
     */
    private fun buildRemainingCandidates(skillList: SkillList): List<RemainingCandidate> {
        val axes = resolvePreferredAxes()
        return skillList.getAllSkills().map { (name, entry) ->
            RemainingCandidate(
                name = name,
                price = entry.screenPrice,
                obtained = entry.bIsObtained,
                virtual = entry.bIsVirtual,
                isNegative = entry.skillData.bIsNegative,
                isInheritedUnique = entry.skillData.bIsInheritedUnique,
                isDoubleCircle = isDoubleCircleUpgrade(name),
                matchesAxes =
                    matchesPreference(
                        entry.trackDistance,
                        entry.runningStyle,
                        entry.inferredRunningStyles,
                        entry.trackSurface,
                        axes.trackDistance,
                        axes.runningStyle,
                        axes.trackSurface,
                    ),
                deadTapExhausted = name in skillList.deadTapSkills,
            )
        }
    }

    /**
     * No candidate row is skipped silently: each is ELIGIBLE or counted under its exclusion reason, so "exhausted" is
     * a proven statement backed by [SkillList.lastScanComplete].
     */
    private fun computeFinalizeEvidence(
        outcome: SkillSpendOutcome,
        trigger: SkillCheckTrigger?,
        planKey: String?,
        skillList: SkillList?,
        spAfter: Int?,
        confirmedIncomplete: Boolean,
    ): FinalizeEvidence {
        val exhaustion: CandidateExhaustion =
            if (skillList != null && spAfter != null) {
                classifyRemainingCandidates(buildRemainingCandidates(skillList), spAfter, skipDoubleCircleUpgrades)
            } else {
                CandidateExhaustion(0, 0, null, null, null, emptyMap())
            }
        return FinalizeEvidence(
            sessionOutcome = outcome,
            trigger = trigger,
            planKey = planKey,
            scanComplete = sessionPlanningScanComplete == true,
            plannerComplete = outcome == SkillSpendOutcome.COMMITTED || outcome == SkillSpendOutcome.NOTHING_TO_BUY,
            confirmationComplete = outcome != SkillSpendOutcome.COMMIT_UNVERIFIED && !confirmedIncomplete,
            fallbackAttempted = sessionCareerEndFallback == true,
            verifiedRemainingSp = spAfter,
            eligibleCandidateCount = exhaustion.eligibleCount,
            affordableEligibleCandidateCount = exhaustion.affordableCount,
            cheapestAffordableEligibleName = exhaustion.cheapestAffordableName,
            cheapestAffordableEligiblePrice = exhaustion.cheapestAffordablePrice,
            cheapestEligiblePrice = exhaustion.cheapestEligiblePrice,
            excludedByReason = exhaustion.excludedByReason,
            timestampMs = System.currentTimeMillis(),
            waivedUnnamedRow = sessionWaivedUnnamedRow,
        )
    }
}

/** The skills one in-place row can sell in turn. A gold past them has its own row, so a tap here would buy the ◎ in its name. */
internal fun namesBoughtOnInPlaceRow(entry: SkillListEntry, skillsToBuy: List<String>, deadTapSkills: Set<String>): List<String> =
    listOf(entry.name) + entry.getUpgrades().takeWhile { it.bIsInPlace }.map { it.name }.filter { it in skillsToBuy && it !in deadTapSkills }

internal data class StagedSkillBuy(
    val name: String,
    val spSpent: Int,
    val isGold: Boolean,
)

internal data class CommittedSkillBuySummary(
    val outcome: SkillSpendOutcome,
    val spAfter: Int,
    val confirmedNames: List<String>,
)

/**
 * Applies staged skill buys to [ownedSkillNames], `onSkillBought`, and remaining Skill Points only
 * when `confirmAndExit()` actually verified the commit. When uncommitted, reports `COMMIT_UNVERIFIED`,
 * preserves `spBefore`, reports empty confirmed purchases, and mutates none of the career state.
 */
internal fun finalizeSkillPlanCommit(
    committed: Boolean,
    spBefore: Int,
    spAfterConfirm: Int,
    stagedBuys: List<StagedSkillBuy>,
    confirmedNamesWhenCommitted: () -> List<String>,
    onCommitOwnedSkill: (String) -> Unit,
    onCommitSkillBought: (StagedSkillBuy) -> Unit,
    onCommitSkillPoints: (Int) -> Unit,
): CommittedSkillBuySummary {
    if (!committed) {
        return CommittedSkillBuySummary(
            outcome = SkillSpendOutcome.COMMIT_UNVERIFIED,
            spAfter = spBefore,
            confirmedNames = emptyList(),
        )
    }
    stagedBuys.forEach { buy ->
        onCommitOwnedSkill(buy.name)
        onCommitSkillBought(buy)
    }
    onCommitSkillPoints(spAfterConfirm)
    return CommittedSkillBuySummary(
        outcome = SkillSpendOutcome.COMMITTED,
        spAfter = spAfterConfirm,
        confirmedNames = confirmedNamesWhenCommitted(),
    )
}
