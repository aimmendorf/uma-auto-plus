package com.steve1316.uma_android_automation.types

import com.steve1316.uma_android_automation.MainActivity
import com.steve1316.uma_android_automation.bot.Campaign
import com.steve1316.uma_android_automation.bot.Game
import com.steve1316.uma_android_automation.components.ButtonSkillUp
import com.steve1316.uma_android_automation.types.Aptitude
import com.steve1316.uma_android_automation.types.BoundingBox
import com.steve1316.uma_android_automation.types.RunningStyle
import com.steve1316.uma_android_automation.types.SkillData
import com.steve1316.uma_android_automation.types.SkillType
import com.steve1316.uma_android_automation.types.TrackDistance
import com.steve1316.uma_android_automation.types.TrackSurface
import org.opencv.core.Point
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.roundToInt

/** The evolve ribbon a gold skill shows in the Skills list. */
enum class SkillEvolveState {
    /** No ribbon: not a gold skill with an evolution, or its conditions are not met yet. */
    NONE,

    /** "Ready to evolve!": the conditions are met and the skill is not learned yet. */
    READY,

    /** "Evolvable": the skill is learned and can evolve at career end. */
    EVOLVABLE,
}

/**
 * Represents a single skill entry in a [SkillList].
 *
 * This class acts as a doubly linked list node, with references to both its direct upgrade and downgraded versions.
 *
 * @param game Reference to the bot's [Game] instance.
 * @param campaign Reference to the current [Campaign] instance.
 * @param skillData The [SkillData] instance containing static skill information.
 * @param bIsObtained Whether this entry has been purchased.
 * @param bIsVirtual Whether this is a virtual entry: an in-place upgrade that doesn't appear in the list until all previous versions are purchased.
 * @param prev A pointer to this skill's downgrade [SkillListEntry].
 * @param next A pointer to this skill's upgrade [SkillListEntry].
 */
class SkillListEntry private constructor(
    val skillData: SkillData,
    var bIsObtained: Boolean = false,
    var bIsVirtual: Boolean = false,
    // Pointers for linked-list style navigation.
    var prev: SkillListEntry? = null,
    var next: SkillListEntry? = null,
    private val game: Game? = null,
    private val campaign: Campaign? = null,
) {
    constructor(
        game: Game,
        campaign: Campaign,
        skillData: SkillData,
        bIsObtained: Boolean = false,
        bIsVirtual: Boolean = false,
        prev: SkillListEntry? = null,
        next: SkillListEntry? = null,
    ) : this(skillData, bIsObtained, bIsVirtual, prev, next, game, campaign)

    internal constructor(
        skillData: SkillData,
        bIsObtained: Boolean = false,
        bIsVirtual: Boolean = false,
        prev: SkillListEntry? = null,
        next: SkillListEntry? = null,
    ) : this(skillData, bIsObtained, bIsVirtual, prev, next, null, null)

    companion object {
        private val TAG: String = "[${MainActivity.loggerTag}]SkillListEntry"

        /** Maps Trainee aptitudes to multipliers for evaluation point calculations. */
        private val EVALUATION_POINT_APTITUDE_RATIO_MAP: Map<Aptitude, Double> =
            mapOf(
                Aptitude.S to 1.1,
                Aptitude.A to 1.1,
                Aptitude.B to 0.9,
                Aptitude.C to 0.9,
                Aptitude.D to 0.8,
                Aptitude.E to 0.8,
                Aptitude.F to 0.8,
                Aptitude.G to 0.7,
            )

        /** The set of valid discount percentages (0% to 40%) used in the game. */
        private val DISCOUNT_VALUES: List<Double> =
            listOf(
                0.0,
                0.1,
                0.2,
                0.3,
                0.35,
                0.4,
            )

        /**
         * The game scores only the highest owned version of a skill: unowned lower versions add nothing,
         * and an upgrade replaces the owned version it builds on (◎ over an owned ○ adds their difference).
         * [lowerVersions] is nearest first, as (own aptitude-adjusted points, obtained).
         */
        internal fun purchaseRatingGain(ownPoints: Int, lowerVersions: List<Pair<Int, Boolean>>): Int =
            ownPoints - (lowerVersions.firstOrNull { it.second }?.first ?: 0)
    }

    /** The skill name (from [skillData]). */
    val name: String = skillData.name

    /** The evolve ribbon read off this row in the last Skills list scan. */
    var evolveState: SkillEvolveState = SkillEvolveState.NONE

    /** The absolute lowest price this skill can reach in the game (at the maximum 40% discount). */
    private val minScreenPrice: Int = (skillData.cost * (1.0 - DISCOUNT_VALUES.last())).roundToInt()

    /** A separate row bundles every unpaid prerequisite. Links and ownership can change after construction. */
    private val maxScreenPrice: Int
        get() =
            when {
                skillData.bIsInPlace -> skillData.cost
                prev == null -> skillData.cost * 2
                else -> skillData.cost + getDowngrades().sumOf { if (it.bIsObtained || (it.bIsNegative && it.bIsVirtual && !it.bHiddenByUpgrade)) 0 else it.baseCost }
            }

    /**
     * The current price of the skill as it is shown in the game.
     *
     * NOTE: updateScreenPrice() must be called after the upgrade chain is fully linked.
     */
    var screenPrice: Int = maxScreenPrice

    /**
     * Snapshot of the OCR-detected screen price, used as a fixed baseline when computing price reductions
     * as related skills are purchased so errors don't compound.
     */
    private var originalScreenPrice: Int = screenPrice

    // A rescan after buying a lower tier already excludes it. Retain references, not prices:
    // its hint (and the cost of a virtual in-place upgrade) may be read after the Gold row.
    private var bundledAtScan: List<SkillListEntry> = emptyList()

    // Tracks in-place virtual transitions caused by simulated/real purchases so sell() can restore
    // the exact pre-purchase visibility without exposing skills that were never on screen.
    private var bHiddenByUpgrade: Boolean = false
    private var bRevealedByDowngrade: Boolean = false

    /** The actual price of just this skill, ignoring previous version prices. */
    val price: Int
        get() = calculatePrice()

    /** [price] but without any discounts applied. */
    val rawPrice: Int
        get() = ceil(price.toDouble() / (1.0 - discount)).toInt()

    /** The current discount percentage / 100. */
    val discount: Double
        get() = calculateDiscount()

    /** The amount of rank gained upon purchasing this skill. */
    val evaluationPoints: Int
        get() = calculateEvaluationPoints()

    /** The ratio of rank to [price]. */
    val evaluationPointRatio: Double
        get() = calculateEvaluationPointRatio()

    /** Whether this skill is available for purchase. */
    val bIsAvailable: Boolean
        get() = !bIsObtained && !bIsVirtual

    /** Whether this skill is a unique skill inherited from a legacy Uma Musume. */
    val bIsInheritedUnique: Boolean = skillData.bIsInheritedUnique

    /** Whether this is a negative (purple icon) skill. */
    val bIsNegative: Boolean = skillData.bIsNegative

    /** Whether this skill can be upgraded in-place. */
    val bIsInPlace: Boolean = skillData.bIsInPlace

    /**
     * The [RunningStyle] associated with this skill.
     *
     * If no [RunningStyle] applies, then this value will be null.
     */
    val runningStyle: RunningStyle? = skillData.runningStyle

    /**
     * The [TrackDistance] associated with this skill.
     *
     * If no [TrackDistance] applies, then this value will be null.
     */
    val trackDistance: TrackDistance? = skillData.trackDistance

    /**
     * The [TrackSurface] associated with this skill.
     *
     * If no [TrackSurface] applies, then this value will be null.
     */
    val trackSurface: TrackSurface? = skillData.trackSurface

    /**
     * The inferred [RunningStyle] types associated with this skill.
     *
     * Can be empty if none apply.
     */
    val inferredRunningStyles: List<RunningStyle> = skillData.inferredRunningStyles

    /** The community ranking of this skill where lower values are better. */
    val communityTier: Int? = skillData.communityTier

    /** The base price of this skill without any discounts applied from [SkillData]. */
    val baseCost: Int = skillData.cost

    init {
        // Update linked list pointers if they were passed in.
        val prev: SkillListEntry? = prev
        if (prev != null) {
            prev.next = this
        }

        val next: SkillListEntry? = next
        if (next != null) {
            next.prev = this
        }
    }

    // //////////////////////////////////////////////////////////////////////////////////////////////////
    // //////////////////////////////////////////////////////////////////////////////////////////////////

    /**
     * Rounds a discount value to the nearest predetermined valid value.
     *
     * Until hint level 3, discount value increases by 10%. After this point, value only increases by 5% up to a max of 40%.
     *
     * @return The rounded discount value.
     */
    private fun Double.roundDiscount(): Double {
        return DISCOUNT_VALUES.minBy { abs(it - this) }
    }

    /**
     * Calculates the discount amount based on the current price.
     *
     * @return The discount as a float between 0.0 and 1.0. The discount is rounded to one of the valid discount amounts. See: [Double.roundDiscount]
     */
    private fun calculateDiscount(): Double {
        if (screenPrice <= 0) {
            return 0.0
        }

        val res: Double = 1.0 - (price.toDouble() / skillData.cost.toDouble())
        return res.roundDiscount()
    }

    /** Count a virtual ◎, but not an absent × or unhinted separate row. An upgrade can hide a real row. */
    private val bundledPrice: Int
        get() = if (bIsVirtual && !bHiddenByUpgrade && (bIsNegative || !bIsInPlace)) 0 else price

    private fun calculatePrice(): Int {
        if (bIsInPlace || bundledAtScan.isEmpty()) return screenPrice
        return (originalScreenPrice - bundledAtScan.sumOf { it.bundledPrice }).coerceAtLeast(0)
    }

    private fun remainingScreenPrice(): Int {
        val paid = bundledAtScan.sumOf { if (it.bIsObtained) it.bundledPrice else 0 }
        return (originalScreenPrice - paid).coerceAtLeast(0)
    }

    /**
     * Gets the evaluation point modifier for any running style requirements.
     *
     * Activation conditions for skills often require the uma to be in a specific [RunningStyle].
     *
     * @return The evaluation point modifier for the required [RunningStyle], or null if the skill has no such condition.
     */
    private fun getRunningStyleAptitudeEvaluationModifier(): Double? {
        val runningStyle: RunningStyle = runningStyle ?: return null
        val aptitude: Aptitude = checkNotNull(campaign).trainee.checkRunningStyleAptitude(runningStyle)
        return EVALUATION_POINT_APTITUDE_RATIO_MAP[aptitude]
    }

    /**
     * Gets the evaluation point modifier for any track distance requirements.
     *
     * Activation conditions for skills often require the track to be of a specific [TrackDistance].
     *
     * @return The evaluation point modifier for the required [TrackDistance], or null if the skill has no such condition.
     */
    private fun getTrackDistanceAptitudeEvaluationModifier(): Double? {
        val trackDistance: TrackDistance = trackDistance ?: return null
        val aptitude: Aptitude = checkNotNull(campaign).trainee.checkTrackDistanceAptitude(trackDistance)
        return EVALUATION_POINT_APTITUDE_RATIO_MAP[aptitude]
    }

    /**
     * Gets the evaluation point modifier for any track surface requirements.
     *
     * Activation conditions for skills often require the track to be of a specific [TrackSurface].
     *
     * @return The evaluation point modifier for the required [TrackSurface], or null if the skill has no such condition.
     */
    private fun getTrackSurfaceAptitudeEvaluationModifier(): Double? {
        val trackSurface: TrackSurface = trackSurface ?: return null
        val aptitude: Aptitude = checkNotNull(campaign).trainee.checkTrackSurfaceAptitude(trackSurface)
        return EVALUATION_POINT_APTITUDE_RATIO_MAP[aptitude]
    }

    private val ownEvaluationPoints: Int
        get() {
            val modifier: Double = getRunningStyleAptitudeEvaluationModifier() ?: getTrackDistanceAptitudeEvaluationModifier() ?: getTrackSurfaceAptitudeEvaluationModifier() ?: 1.0
            return (skillData.evalPt * modifier).roundToInt()
        }

    private fun calculateEvaluationPoints(): Int {
        val lowerVersions = generateSequence(prev) { it.prev }.map { it.ownEvaluationPoints to it.bIsObtained }.toList()
        return purchaseRatingGain(ownEvaluationPoints, lowerVersions)
    }

    /**
     * Calculates the ratio of evaluation points to the price of this skill.
     *
     * @return The ratio of evaluation points to price.
     */
    private fun calculateEvaluationPointRatio(): Double {
        return evaluationPoints.toDouble() / screenPrice.toDouble()
    }

    /**
     * Clamps a value to a valid range for the screen price of this skill.
     *
     * The [screenPrice] of a skill can only ever be within a specific range of values based on the discounts and purchased downgrade versions.
     *
     * @param value The value to clamp.
     * @return The clamped value.
     */
    private fun clampValueForScreenPrice(value: Int): Int {
        val upper = maxScreenPrice
        if (value in minScreenPrice..upper) return value
        return if (prev == null) skillData.cost else upper
    }

    /**
     * Updates the displayed price and baseline reference for this skill.
     *
     * If this is an "in-place" skill (where purchasing version 1 reveals version 2), this method also synchronizes the price of the next version in the chain to ensure its discount stays consistent
     * with this one.
     *
     * @param value The new screen price detected or calculated.
     */
    fun updateScreenPrice(value: Int) {
        val clampedValue: Int = clampValueForScreenPrice(value)
        screenPrice = clampedValue
        originalScreenPrice = clampedValue
        if (!bIsInPlace) {
            bundledAtScan = getDowngrades().filterNot { it.bIsObtained }
        }
        bHiddenByUpgrade = false
        bRevealedByDowngrade = false

        // Synchronize the price of the next version if this is an in-place upgrade chain.
        if (bIsInPlace) {
            val next = next?.takeIf { it.bIsInPlace } ?: return
            val nextBaseCost: Int = next.baseCost
            next.updateScreenPrice(((1.0 - discount) * nextBaseCost.toDouble()).roundToInt())
        }
    }

    /** Records what a scan showed. A tier it finds owned was never part of the price of an upgrade row read before it. */
    fun setObtainedByScan(obtained: Boolean) {
        if (obtained && !bIsObtained) {
            getUpgrades().forEach { it.bundledAtScan -= this }
        }
        bIsObtained = obtained
    }

    /**
     * Handler for when a downgraded version of this skill has been purchased.
     *
     * In-place: the next level replaces the current version in the list, so [bIsVirtual] becomes false (it now physically exists) and the price is synced to the predecessor's discount.
     *
     * Not in-place: separately-listed upgrades have their [screenPrice] reduced by the purchased skill's price, since they now only cost the "top-up" amount.
     *
     * @param entry The downgraded [SkillListEntry] that was just bought.
     */
    fun onDowngradePurchased(entry: SkillListEntry) {
        if (bIsInPlace) {
            // In-place (like status boosts): buying the previous version makes this one physically appear.
            if (bIsVirtual) {
                bRevealedByDowngrade = true
                bIsVirtual = false
            }
            screenPrice = (baseCost * (1.0 - entry.discount)).roundToInt()
        }

        // Buying ○ reveals only ◎, but immediately reduces the separate Gold row as well.
        var tier: SkillListEntry? = this
        while (tier != null) {
            if (!tier.bIsInPlace) tier.screenPrice = tier.remainingScreenPrice()
            tier = tier.next
        }
    }

    /**
     * Handles the automatic purchase of lower versions when an upgrade is bought.
     *
     * @param entry The upgraded [SkillListEntry] that was purchased.
     */
    fun onUpgradePurchased(entry: SkillListEntry) {
        // Buying an upgrade automatically completes all lower versions in the chain.
        bIsObtained = true

        // In-place chains: the upgrade replaces this one, so it becomes virtual (no longer physically present).
        if (bIsInPlace && !bIsVirtual) {
            bHiddenByUpgrade = true
            bIsVirtual = true
        }

        // Propagate backward through the chain.
        val prev: SkillListEntry? = prev
        prev?.onUpgradePurchased(this)
    }

    /**
     * Propagates the effects of selling a predecessor (reverting state) through the chain.
     *
     * NOTE: This is for internal state management only, as skills cannot be sold back to the game.
     *
     * @param entry The downgraded [SkillListEntry] that was "sold".
     * @param preserve Skill names whose obtained state is confirmed and must not be rolled back.
     */
    fun onDowngradeSold(entry: SkillListEntry, preserve: Set<String> = emptySet()) {
        if (name in preserve) {
            return
        }

        bIsObtained = false

        // Non-in-place entries (e.g. gold upgrades) never change bIsVirtual on purchase, so preserve
        // their scanned virtual state; in-place entries undo only transitions caused by purchases.
        if (bIsInPlace) {
            if (bRevealedByDowngrade) {
                bIsVirtual = true
                bRevealedByDowngrade = false
                bHiddenByUpgrade = false
            } else if (bHiddenByUpgrade) {
                bIsVirtual = false
                bHiddenByUpgrade = false
            }
        }

        // A lower tier may still be owned during a partial rollback.
        screenPrice = remainingScreenPrice()

        // Propagate the state change forward through the chain.
        val next: SkillListEntry? = next
        next?.onDowngradeSold(this, preserve)
    }

    /**
     * Returns the lowest available "real" version of this skill.
     *
     * This is useful when the bot wants a specific upgrade (like ◎) but it isn't in the list yet. This method finds the most basic version currently available (like ×) so the bot can buy it and start
     * the upgrade chain.
     *
     * @return The first non-virtual [SkillListEntry] in the downgrade chain, or null if none.
     */
    fun getFirstAvailableDowngrade(): SkillListEntry? {
        var entry: SkillListEntry? = prev
        // Traverse backwards until we find a version that physically exists in the UI.
        while (entry != null) {
            if (entry.bIsAvailable) {
                return entry
            }
            entry = entry.prev
        }

        return null
    }

    /**
     * Returns an ordered list of all prerequisite versions for this skill.
     *
     * @return A list of [SkillListEntry] objects from the lowest version up to but excluding this one.
     */
    fun getDowngrades(): List<SkillListEntry> {
        val result: MutableList<SkillListEntry> = mutableListOf()
        var entry: SkillListEntry? = this
        while (entry != null) {
            // Exclude this specific instance from the results.
            if (entry != this) {
                result.add(entry)
            }
            entry = entry.prev
        }
        // Reverse the list so it flows from the lowest version to highest.
        return result.reversed().toList()
    }

    /**
     * Returns a list of all of this skill's downgraded entry names.
     *
     * @return The ordered list of this skill's downgraded version names.
     */
    fun getDowngradeNames(): List<String> {
        return getDowngrades().map { it.name }
    }

    /**
     * Returns a subset of downgrades starting from a specific version up to this one.
     *
     * This acts as a linked list "slicing" function.
     *
     * @param name The name of the [SkillListEntry] where the slice should begin.
     * @return A list of entries starting from the matched name up to this instance. Returns an empty list if no match is found.
     */
    fun getDowngradesUntil(name: String): List<SkillListEntry> {
        val result: MutableList<SkillListEntry> = mutableListOf(this)

        if (this.name == name) {
            return result.toList()
        }

        val downgrades: List<SkillListEntry> = getDowngrades()
        // Iterate backwards from the highest current downgrade back to the start.
        for (entry in downgrades.reversed()) {
            result.add(entry)
            if (entry.name == name) {
                return result.toList()
            }
        }

        return emptyList()
    }

    /**
     * Returns just the entry names from [getDowngradesUntil].
     *
     * This is effectively a custom linked list slicing function.
     *
     * @param name The stopping point for the list of downgrades.
     * @return The list of downgraded entry names from the stopping point to the current entry.
     */
    fun getDowngradeNamesUntil(name: String): List<String> {
        return getDowngradesUntil(name).map { it.name }
    }

    /**
     * Returns an ordered list of all higher-tier versions for this skill.
     *
     * @return A list of [SkillListEntry] objects from the immediate upgrade to the highest available version.
     */
    fun getUpgrades(): List<SkillListEntry> {
        val result: MutableList<SkillListEntry> = mutableListOf()
        var entry: SkillListEntry? = this
        while (entry != null) {
            // Exclude this specific instance from the results.
            if (entry != this) {
                result.add(entry)
            }
            entry = entry.next
        }
        return result.toList()
    }

    /**
     * Returns a list of all of this skill's upgraded entry names.
     *
     * @return The ordered list of this skill's upgraded version names.
     */
    fun getUpgradeNames(): List<String> {
        return getUpgrades().map { it.name }
    }

    /**
     * Returns a subset of upgrades from this version up to a specific higher version.
     *
     * This acts as a linked list "slicing" function.
     *
     * @param lastName The name of the [SkillListEntry] where the slice should end.
     * @return A list of entries from this instance up to the matched name. Returns an empty list if no match is found.
     */
    fun getUpgradesUntil(lastName: String): List<SkillListEntry> {
        val result: MutableList<SkillListEntry> = mutableListOf(this)

        if (name == lastName) {
            return result.toList()
        }

        val upgrades: List<SkillListEntry> = getUpgrades()
        // Traverse forward through upgrades until the target is reached.
        for (entry in upgrades) {
            result.add(entry)
            if (entry.name == lastName) {
                return result.toList()
            }
        }

        return emptyList()
    }

    /**
     * Returns just the entry names from [getUpgradesUntil].
     *
     * This is effectively a custom linked list slicing function.
     *
     * @param name The stopping point for the list of upgrades.
     * @return The list of upgraded entry names from the current entry to the stopping point.
     */
    fun getUpgradeNamesUntil(name: String): List<String> {
        return getUpgradesUntil(name).map { it.name }
    }

    /**
     * Returns an ordered list of every version in this skill's entire upgrade chain.
     *
     * @return A complete list ranging from the lowest base skill to the highest upgrade.
     */
    fun getVersions(): List<SkillListEntry> {
        return getDowngrades() + this + getUpgrades()
    }

    /**
     * Returns the ordered list of all entry names in this skill's upgrade chain.
     *
     * @return The ordered list of skill names.
     */
    fun getVersionNames(): List<String> {
        return getVersions().map { it.name }
    }

    /**
     * Returns a (slightly) user-friendly string of this class's key properties.
     *
     * @return A formatted string containing this instance's information.
     */
    override fun toString(): String {
        val evaluationPointRatioString: String = "%.2f".format(evaluationPointRatio)
        return "{" +
            "name: \"${name}\", " +
            "virtual: $bIsVirtual, " +
            "obtained: $bIsObtained, " +
            "price: $price ($screenPrice), " +
            "discount: ${(discount * 100).roundToInt()}%, " +
            "evalPt: $evaluationPoints ($evaluationPointRatioString / pt)" +
            "}"
    }

    // //////////////////////////////////////////////////////////////////////////////////////////////////
    // //////////////////////////////////////////////////////////////////////////////////////////////////

    /**
     * Selects this skill for purchase.
     *
     * Two modes:
     * - Simulation (skillUpLocation == null): [SkillPlan] planning/knapsack modelling. Commits in-memory via [markObtained] without touching the screen.
     * - Real (skillUpLocation != null): only taps the Skill Up (+) button. The caller ([SkillList.buySkill]) verifies the tap registered before committing via [markObtained]; never assume the tap landed.
     *
     * @param skillUpLocation The screen location ([Point]) of the Skill Up (+) button, or null to simulate.
     */
    fun buy(skillUpLocation: Point? = null) {
        if (skillUpLocation == null) {
            markObtained()
            return
        }

        // Selecting (+) on the Learn screen is a local UI toggle (server commit happens on Confirm),
        // and SkillList.buySkill() still waits BUY_TAP_LOOK_DELAY_S and verifies the live SP drop.
        checkNotNull(game).tap(
            skillUpLocation.x,
            skillUpLocation.y,
            ButtonSkillUp.template.path,
            ignoreWaiting = true,
        )
    }

    /**
     * Commits this skill as obtained and triggers updates for related versions.
     *
     * All other versions in the same upgrade chain are updated to reflect the new state:
     * - Downregulated versions are marked as [bIsObtained].
     * - In-place upgrades are swapped (current becomes virtual, next becomes available).
     * - Multi-entry upgrades have their [screenPrice] adjusted.
     */
    fun markObtained() {
        bIsObtained = true

        // Update all related versions in the upgrade chain.
        val prev: SkillListEntry? = prev
        prev?.onUpgradePurchased(this)

        val next: SkillListEntry? = next
        next?.onDowngradePurchased(this)
    }

    /**
     * Reverts the purchase state of this skill and propagates the change forward.
     *
     * NOTE: This method is used for internal simulations or resetting state; players cannot literally sell skills back in the game.
     *
     * @param preserve Skill names whose obtained state is confirmed and must not be rolled back.
     */
    fun sell(preserve: Set<String> = emptySet()) {
        if (!bIsObtained || name in preserve) {
            return
        }

        bIsObtained = false
        if (bHiddenByUpgrade) {
            bIsVirtual = false
            bHiddenByUpgrade = false
        }

        // Propagate the state change forward to update prices and virtual state of higher versions.
        val next: SkillListEntry? = next
        next?.onDowngradeSold(this, preserve)
    }
}
