package com.steve1316.uma_android_automation.bot

import com.steve1316.uma_android_automation.utils.FragmentRead
import com.steve1316.uma_android_automation.utils.GoddessColor

/**
 * Pure, Android-free game-state model and Knowledge Tree resolution simulator for the
 * Grandmasters scenario ("Grandmasters: Legacies Immortal").
 *
 * Strictly separates **deterministic game rules and exact combinatorial transitions** (this file)
 * from any relative-value / tempo scoring policy. Every function here takes immutable value inputs
 * and produces exact game-rule facts — no heuristic weights, no OCR, and no taps.
 *
 * Verified Knowledge Tree rules (Global):
 * - The base row has 8 fragment slots (indices `0..7`, 1-based slots `1..8`), filled left to right.
 * - Row-1 crystals (slots `9..12`) fuse pairs `(1,2)`, `(3,4)`, `(5,6)`, `(7,8)` and inherit the
 *   left parent's color (`1, 3, 5, 7`).
 * - Row-2 crystals (slots `13..14`) fuse `(9,10)` and `(11,12)` and inherit slots `1` and `5`.
 * - Only the colors in **Slot 1** (`index 0`) and **Slot 5** (`index 4`) compete for Divine Wisdom:
 *   - If `slot1 == slot5`, that goddess is guaranteed regardless of all other slots.
 *   - Otherwise, whichever of `{slot1, slot5}` has more fragments across all 8 slots wins.
 *   - Equal fragment counts resolve as an exact **50/50 coin flip** (crystal counts and goddess
 *     levels do not break ties).
 * - While a Divine Wisdom is ready (8/8 unabsorbed) or active, no new fragments are gained.
 * - Adding a double (`x2`) fragment at 7/8 clamps at slot 8 (1 added, 1 overflowed).
 */

/** Per-goddess competitive standing in the current 8-slot Knowledge Tree. */
enum class GrandmastersDuelKind {
    /** Slot 1 is still empty; the next fragment sets the first competing goddess. */
    OPEN,

    /** This goddess holds Slot 1 and Slot 5 is still empty; landing on Slot 5 guarantees her. */
    LEAD,

    /** Another goddess holds Slot 1 and Slot 5 is still empty; this goddess must take Slot 5. */
    NEEDS_SLOT_5,

    /** This goddess is mathematically guaranteed to win the tree. */
    SURE,

    /** This goddess is mathematically eliminated from winning the tree. */
    OUT,

    /** Active head-to-head race between Slot 1 and Slot 5 with outcome still undecided. */
    CONTEST,
}

/** Per-goddess standing breakdown on a Knowledge Tree snapshot. */
data class GrandmastersGoddessStanding(
    val color: GoddessColor,
    val kind: GrandmastersDuelKind,
    /** Lead over the opposing anchor (`> 0` ahead, `< 0` behind, `0` tied or open). */
    val margin: Int,
    /** Remaining empty base slots (`0..8`). */
    val slotsRemaining: Int,
    /** The opposing anchor color when in a duel or chasing Slot 5, else null. */
    val opponent: GoddessColor?,
)

/** Resolution classification of the 8-slot Knowledge Tree. */
enum class GrandmastersResolutionOutcome {
    /** Fewer than 8 valid shards (or an unreadable gap inside the filled prefix). */
    INCOMPLETE,

    /** Slot 1 and Slot 5 share the same color (guaranteed even before slot 8). */
    SAME_ANCHOR,

    /** Slot 1 and Slot 5 differ, and one has an unbeatable lead (or wins strictly at 8/8). */
    SHARD_MAJORITY,

    /** All 8 slots are filled, Slot 1 != Slot 5, and both anchors have equal counts (50/50 coin flip). */
    COIN_FLIP_TIE,
}

/** Derived crystal in Row 1 (slots 9..12) or Row 2 (slots 13..14). */
data class GrandmastersCrystal(
    /** 1-based tree slot (`9..12` for Row 1, `13..14` for Row 2). */
    val slot: Int,
    val color: GoddessColor,
    /** Flat stat bonus contributed while unabsorbed (`2` for Row 1, `3` for Row 2). */
    val bonusTier: Int,
)

/** Complete deterministic resolution summary of an 8-slot Knowledge Tree. */
data class GrandmastersTreeResolution(
    val outcome: GrandmastersResolutionOutcome,
    /** Guaranteed winner when resolved without a coin flip; null when incomplete or tied. */
    val guaranteedWinner: GoddessColor?,
    /** Both competing anchor colors when [outcome] is [GrandmastersResolutionOutcome.COIN_FLIP_TIE], else empty. */
    val tiedColors: Set<GoddessColor>,
    val slot1Color: GoddessColor?,
    val slot5Color: GoddessColor?,
    val filledCount: Int,
    val remainingSlots: Int,
    val counts: Map<GoddessColor, Int>,
    val standings: Map<GoddessColor, GrandmastersGoddessStanding>,
    /** Exact analytical probability of each goddess winning under uniform future shard draws. */
    val winProbabilities: Map<GoddessColor, Double>,
    /** Row-1 (`9..12`) and Row-2 (`13..14`) crystals formed by the current slots. */
    val crystals: List<GrandmastersCrystal>,
) {
    val isTie: Boolean get() = outcome == GrandmastersResolutionOutcome.COIN_FLIP_TIE

    val isComplete: Boolean get() = filledCount == GrandmastersKnowledgeTree.MAX_SHARD_SLOTS && remainingSlots == 0

    /** Compact structural signature of the two-anchor duel, matching `slot1+count|slot5+count`. */
    fun duelSignature(): String {
        val s1 = slot1Color
        val s5 = slot5Color
        val left = if (s1 != null) "${s1.name.first()}${counts[s1] ?: 0}" else ""
        val right =
            if (s5 != null && s5 != s1) {
                "${s5.name.first()}${counts[s5] ?: 0}"
            } else if (s5 != null) {
                s5.name.first().toString()
            } else {
                ""
            }
        return "$left|$right"
    }
}

/** Exact deterministic transition produced by appending one or more shards to a Knowledge Tree. */
data class GrandmastersTreeTransition(
    val before: GrandmastersTreeResolution,
    val after: GrandmastersTreeResolution,
    val slotsAfter: List<GoddessColor?>,
    /** Number of offered shards that actually fit into slots `1..8`. */
    val fragmentsAdded: Int,
    /** Number of offered shards lost because the tree was already full or Wisdom-blocked. */
    val fragmentsOverflowed: Int,
    /** True when this action transitions the tree from `< 8` shards to `8/8`. */
    val completesTree: Boolean,
    /** True when the anchor duel signature changes (new anchor, count shift, lock, or tie). */
    val duelChanged: Boolean,
    /** Exact change in each goddess's analytical win probability (`after - before`). */
    val winProbDelta: Map<GoddessColor, Double>,
)

/** Full factual simulation of taking an activity offering [offer] on the current Knowledge Tree. */
data class GrandmastersOfferSimulation(
    val offer: FragmentRead,
    val baseTransition: GrandmastersTreeTransition,
    /** Probability that *Progenitors and Guides* triggers an extra chosen-color shard after training. */
    val pgTriggerProbability: Double,
    /** Expected non-overflow shards gained this turn (`baseAdded + pgTriggerProb * fitsExtra`). */
    val expectedFragmentsAdded: Double,
    /**
     * Exact tree transition for each color choice on *A Change of Pace with the Goddesses*
     * appended after the base training's shards (`tree + pendingBaseShards + [pickColor]`).
     * Empty when [hasProgenitorsAndGuides] is false or Wisdom is blocking shards.
     */
    val afterPgPick: Map<GoddessColor, GrandmastersTreeTransition>,
)

/** Exact factual simulation of entering a mandatory trainee career race (+2 random shards unless blocked/clamped). */
data class GrandmastersCareerRaceSimulation(
    val before: GrandmastersTreeResolution,
    /** Shards actually gained by the race (`0`, `1`, or `2`). */
    val fragmentsGained: Int,
    /** Shards wasted due to arriving at 7/8 (`1`) or 8/8 / Wisdom-ready (`2`). */
    val fragmentsOverflowed: Int,
    /** Exact post-race expected win probabilities averaged uniformly over all `3^fragmentsGained` outcomes. */
    val expectedWinProbabilitiesAfter: Map<GoddessColor, Double>,
    /** Exact probability shift caused by the random career-race shards (`after - before`). */
    val expectedWinProbDelta: Map<GoddessColor, Double>,
)

/** Lookahead for how the current board aligns with the trainee's next mandatory career race. */
data class GrandmastersCareerRaceForecast(
    val nextMandatoryRaceTurn: Int?,
    val turnsUntilRace: Int?,
    /** Overflow (`0`, `1`, or `2`) if entering the next mandatory race immediately from the current board. */
    val immediateRaceOverflow: Int,
)

/** Non-training / training activity kind that can carry a Grandmasters shard offer. */
enum class GrandmastersActivityKind {
    TRAINING,
    RECREATION,
    RACE,
    REST,
}

/** Exact per-activity shard offer (mirrors the game's `next` table across trainings and non-training buttons). */
data class GrandmastersActivityOffer(
    val kind: GrandmastersActivityKind,
    val fragment: FragmentRead,
)

/** Pure, Android-free Knowledge Tree resolution and transition simulator. */
object GrandmastersKnowledgeTree {
    const val MAX_SHARD_SLOTS: Int = 8
    const val SHARD_BONUS_TIER: Int = 1
    const val ROW1_CRYSTAL_BONUS_TIER: Int = 2
    const val ROW2_CRYSTAL_BONUS_TIER: Int = 3

    private val ALL_COLORS: List<GoddessColor> = listOf(GoddessColor.RED, GoddessColor.BLUE, GoddessColor.YELLOW)
    private val UNIFORM_PROBS: Map<GoddessColor, Double> = ALL_COLORS.associateWith { 1.0 / 3.0 }

    /**
     * Normalizes a raw slot read into a fixed 8-element list. Truncates past 8 and pads short lists
     * with nulls so downstream math always indexes `0..7` safely.
     */
    fun normalizeSlots(rawSlots: List<GoddessColor?>): List<GoddessColor?> =
        List(MAX_SHARD_SLOTS) { idx -> rawSlots.getOrNull(idx) }

    /**
     * Extracts the contiguous filled prefix from [rawSlots]. If an unread `null` appears before a
     * later non-null color, [hasUnreadableGap] is true and resolution stays honestly incomplete.
     */
    fun hasUnreadableGap(rawSlots: List<GoddessColor?>): Boolean {
        val slots = normalizeSlots(rawSlots)
        var seenNull = false
        for (color in slots) {
            if (color == null) {
                seenNull = true
            } else if (seenNull) {
                return true
            }
        }
        return false
    }

    /** Computes the exact deterministic resolution, standings, crystals, and analytical win probabilities. */
    fun resolve(rawSlots: List<GoddessColor?>): GrandmastersTreeResolution {
        val slots = normalizeSlots(rawSlots)
        val gap = hasUnreadableGap(slots)
        val counts = ALL_COLORS.associateWith { c -> slots.count { it == c } }
        val filledCount = slots.count { it != null }
        val remaining = MAX_SHARD_SLOTS - filledCount
        val slot1 = slots[0]
        val slot5 = slots[4]
        val crystals = deriveCrystals(slots)

        if (gap) {
            val standings =
                ALL_COLORS.associateWith { c ->
                    GrandmastersGoddessStanding(c, GrandmastersDuelKind.OPEN, margin = 0, slotsRemaining = remaining, opponent = null)
                }
            return GrandmastersTreeResolution(
                outcome = GrandmastersResolutionOutcome.INCOMPLETE,
                guaranteedWinner = null,
                tiedColors = emptySet(),
                slot1Color = slot1,
                slot5Color = slot5,
                filledCount = filledCount,
                remainingSlots = remaining,
                counts = counts,
                standings = standings,
                winProbabilities = UNIFORM_PROBS,
                crystals = crystals,
            )
        }

        val standings = ALL_COLORS.associateWith { c -> computeStanding(c, slot1, slot5, counts, remaining) }
        val winProbs = computeExactWinProbabilities(slots)

        val outcome: GrandmastersResolutionOutcome
        val guaranteedWinner: GoddessColor?
        val tiedColors: Set<GoddessColor>

        when {
            slot1 == null || slot5 == null -> {
                outcome = GrandmastersResolutionOutcome.INCOMPLETE
                guaranteedWinner = null
                tiedColors = emptySet()
            }
            slot1 == slot5 -> {
                outcome = GrandmastersResolutionOutcome.SAME_ANCHOR
                guaranteedWinner = slot1
                tiedColors = emptySet()
            }
            else -> {
                val c1 = counts[slot1] ?: 0
                val c5 = counts[slot5] ?: 0
                val diff = c1 - c5
                when {
                    diff > remaining -> {
                        outcome = GrandmastersResolutionOutcome.SHARD_MAJORITY
                        guaranteedWinner = slot1
                        tiedColors = emptySet()
                    }
                    -diff > remaining -> {
                        outcome = GrandmastersResolutionOutcome.SHARD_MAJORITY
                        guaranteedWinner = slot5
                        tiedColors = emptySet()
                    }
                    remaining == 0 && diff == 0 -> {
                        outcome = GrandmastersResolutionOutcome.COIN_FLIP_TIE
                        guaranteedWinner = null
                        tiedColors = setOf(slot1, slot5)
                    }
                    else -> {
                        outcome = GrandmastersResolutionOutcome.INCOMPLETE
                        guaranteedWinner = null
                        tiedColors = emptySet()
                    }
                }
            }
        }

        return GrandmastersTreeResolution(
            outcome = outcome,
            guaranteedWinner = guaranteedWinner,
            tiedColors = tiedColors,
            slot1Color = slot1,
            slot5Color = slot5,
            filledCount = filledCount,
            remainingSlots = remaining,
            counts = counts,
            standings = standings,
            winProbabilities = winProbs,
            crystals = crystals,
        )
    }

    /**
     * Exact analytical win probability for each goddess assuming every remaining unfilled slot is
     * drawn independently and uniformly from `{RED, BLUE, YELLOW}` (`1/3` each).
     *
     * Fast-paths empty boards (`1/3` each), same-anchor locks (`1.0`), and unbeatable leads (`1.0`).
     * Remaining states enumerate exact outcomes (at most `3^7 = 2,187` states, `< 0.1 ms`).
     */
    fun computeExactWinProbabilities(rawSlots: List<GoddessColor?>): Map<GoddessColor, Double> {
        val slots = normalizeSlots(rawSlots)
        if (hasUnreadableGap(slots)) return UNIFORM_PROBS
        val filled = slots.count { it != null }
        val remaining = MAX_SHARD_SLOTS - filled
        if (filled == 0) return UNIFORM_PROBS

        val slot1 = slots[0]!!
        val slot5 = slots[4]

        // If both anchors are already placed, resolve via exact trinomial recursion over remaining slots.
        if (slot5 != null) {
            if (slot1 == slot5) {
                return ALL_COLORS.associateWith { if (it == slot1) 1.0 else 0.0 }
            }
            val c1 = slots.count { it == slot1 }
            val c5 = slots.count { it == slot5 }
            val diff = c1 - c5
            if (diff > remaining) return ALL_COLORS.associateWith { if (it == slot1) 1.0 else 0.0 }
            if (-diff > remaining) return ALL_COLORS.associateWith { if (it == slot5) 1.0 else 0.0 }
            if (remaining == 0) {
                return ALL_COLORS.associateWith {
                    when (it) {
                        slot1, slot5 -> 0.5
                        else -> 0.0
                    }
                }
            }
            val (p1, p5) = exactDuelProbs(diff = diff, remaining = remaining)
            return ALL_COLORS.associateWith {
                when (it) {
                    slot1 -> p1
                    slot5 -> p5
                    else -> 0.0
                }
            }
        }

        // Slot 5 is not filled yet (filled in 1..4). Enumerate slots [filled..4] (at most 3^4 = 81 branches)
        // and finish each branch in O(1) using exactDuelProbs for slots [5..7] (remaining = 3).
        val probs = DoubleArray(3)
        val counts = IntArray(3)
        for (i in 0 until filled) {
            counts[colorIdx(slots[i]!!)]++
        }
        val slot1Idx = colorIdx(slot1)
        val stepsToSlot5 = 5 - filled // 1..4 slots to place up through index 4 (inclusive)
        val branchWeight = powInv3(stepsToSlot5)

        fun enumerateToSlot5(pos: Int) {
            if (pos == 5) {
                // Slot 4 (1-based Slot 5) was just set; finish remaining 3 slots (indices 5..7) analytically.
                return
            }
            for (c in 0 until 3) {
                counts[c]++
                if (pos == 4) {
                    if (c == slot1Idx) {
                        probs[slot1Idx] += branchWeight
                    } else {
                        val (p1, p5) = exactDuelProbs(diff = counts[slot1Idx] - counts[c], remaining = 3)
                        probs[slot1Idx] += branchWeight * p1
                        probs[c] += branchWeight * p5
                    }
                } else {
                    enumerateToSlot5(pos + 1)
                }
                counts[c]--
            }
        }
        enumerateToSlot5(filled)
        return mapOf(
            GoddessColor.RED to probs[0],
            GoddessColor.BLUE to probs[1],
            GoddessColor.YELLOW to probs[2],
        )
    }

    /**
     * Simulates appending [addedColors] sequentially to the next empty slots of [rawSlots].
     * When [wisdomBlocking] is true (Wisdom ready or active), zero shards are added and all offered
     * shards count as overflow.
     */
    fun simulateAdding(
        rawSlots: List<GoddessColor?>,
        addedColors: List<GoddessColor>,
        wisdomBlocking: Boolean = false,
    ): GrandmastersTreeTransition {
        val slots = normalizeSlots(rawSlots)
        val before = resolve(slots)
        if (wisdomBlocking || addedColors.isEmpty() || hasUnreadableGap(slots)) {
            return GrandmastersTreeTransition(
                before = before,
                after = before,
                slotsAfter = slots,
                fragmentsAdded = 0,
                fragmentsOverflowed = if (wisdomBlocking) addedColors.size else 0,
                completesTree = false,
                duelChanged = false,
                winProbDelta = ALL_COLORS.associateWith { 0.0 },
            )
        }

        val nextSlots = slots.toMutableList()
        var cursor = before.filledCount
        var added = 0
        for (color in addedColors) {
            if (cursor >= MAX_SHARD_SLOTS) break
            nextSlots[cursor++] = color
            added++
        }
        val overflow = (addedColors.size - added).coerceAtLeast(0)
        val after = resolve(nextSlots)
        val delta = ALL_COLORS.associateWith { c -> (after.winProbabilities[c] ?: 0.0) - (before.winProbabilities[c] ?: 0.0) }
        return GrandmastersTreeTransition(
            before = before,
            after = after,
            slotsAfter = nextSlots,
            fragmentsAdded = added,
            fragmentsOverflowed = overflow,
            completesTree = !before.isComplete && after.isComplete,
            duelChanged = before.duelSignature() != after.duelSignature(),
            winProbDelta = delta,
        )
    }

    /**
     * Simulates an activity carrying [offer], optionally paired with *Progenitors and Guides*
     * presence on that training facility.
     *
     * Mirrors the exact post-training ordering when *A Change of Pace with the Goddesses* fires:
     * the training's own 1 or 2 (`x2`) shards land first, followed by the player's chosen color.
     */
    fun simulateOffer(
        rawSlots: List<GoddessColor?>,
        offer: FragmentRead,
        wisdomBlocking: Boolean = false,
        hasProgenitorsAndGuides: Boolean = false,
        purePassionActive: Boolean = false,
        blueInsightLevel: Int = 0,
    ): GrandmastersOfferSimulation {
        val baseShards = if (offer.isDouble) listOf(offer.color, offer.color) else listOf(offer.color)
        val baseTransition = simulateAdding(rawSlots, baseShards, wisdomBlocking = wisdomBlocking)

        val pgProb =
            when {
                wisdomBlocking || !hasProgenitorsAndGuides -> 0.0
                purePassionActive -> 1.0
                else -> GrandmastersMechanics.pgAfterTrainingChance(blueInsightLevel)
            }

        val afterPgPick =
            if (!wisdomBlocking && hasProgenitorsAndGuides) {
                ALL_COLORS.associateWith { pickColor ->
                    simulateAdding(rawSlots, baseShards + pickColor, wisdomBlocking = false)
                }
            } else {
                emptyMap()
            }

        val extraFits = if (baseTransition.after.remainingSlots > 0) 1.0 else 0.0
        val expectedFragments = baseTransition.fragmentsAdded + pgProb * extraFits

        return GrandmastersOfferSimulation(
            offer = offer,
            baseTransition = baseTransition,
            pgTriggerProbability = pgProb,
            expectedFragmentsAdded = expectedFragments,
            afterPgPick = afterPgPick,
        )
    }

    /**
     * Simulates *A Change of Pace with the Goddesses* color choices when [pendingTrainingShards]
     * from the just-clicked training have not yet been reflected in [rawSlots].
     */
    fun simulateAncestorsEventChoices(
        rawSlots: List<GoddessColor?>,
        pendingTrainingShards: List<GoddessColor> = emptyList(),
        wisdomBlocking: Boolean = false,
    ): Map<GoddessColor, GrandmastersTreeTransition> =
        ALL_COLORS.associateWith { pickColor ->
            simulateAdding(rawSlots, pendingTrainingShards + pickColor, wisdomBlocking = wisdomBlocking)
        }

    /**
     * Simulates entering a mandatory trainee career race, which awards 2 random fragments unless
     * clamped by slot 8 or blocked by a ready/active Wisdom (`2 > 1 > 0` tempo rule).
     */
    fun simulateCareerRace(
        rawSlots: List<GoddessColor?>,
        wisdomBlocking: Boolean = false,
    ): GrandmastersCareerRaceSimulation {
        val slots = normalizeSlots(rawSlots)
        val before = resolve(slots)
        val gained = if (wisdomBlocking || hasUnreadableGap(slots)) 0 else minOf(2, before.remainingSlots)
        val overflow = 2 - gained

        if (gained == 0) {
            return GrandmastersCareerRaceSimulation(
                before = before,
                fragmentsGained = 0,
                fragmentsOverflowed = overflow,
                expectedWinProbabilitiesAfter = before.winProbabilities,
                expectedWinProbDelta = ALL_COLORS.associateWith { 0.0 },
            )
        }

        val acc = DoubleArray(3)
        val sequences: List<List<GoddessColor>> =
            if (gained == 1) {
                ALL_COLORS.map { listOf(it) }
            } else {
                ALL_COLORS.flatMap { c1 -> ALL_COLORS.map { c2 -> listOf(c1, c2) } }
            }
        val weight = 1.0 / sequences.size
        for (seq in sequences) {
            val t = simulateAdding(slots, seq, wisdomBlocking = false)
            acc[0] += weight * (t.after.winProbabilities[GoddessColor.RED] ?: 0.0)
            acc[1] += weight * (t.after.winProbabilities[GoddessColor.BLUE] ?: 0.0)
            acc[2] += weight * (t.after.winProbabilities[GoddessColor.YELLOW] ?: 0.0)
        }
        val expectedAfter =
            mapOf(
                GoddessColor.RED to acc[0],
                GoddessColor.BLUE to acc[1],
                GoddessColor.YELLOW to acc[2],
            )
        val delta = ALL_COLORS.associateWith { c -> (expectedAfter[c] ?: 0.0) - (before.winProbabilities[c] ?: 0.0) }
        return GrandmastersCareerRaceSimulation(
            before = before,
            fragmentsGained = gained,
            fragmentsOverflowed = overflow,
            expectedWinProbabilitiesAfter = expectedAfter,
            expectedWinProbDelta = delta,
        )
    }

    /**
     * Finds the trainee's next mandatory career race at or after [currentTurn] (including Make
     * Debut at turn 12) and reports how many fragments would overflow if entering it from [rawSlots].
     */
    fun forecastNextCareerRace(
        currentTurn: Int,
        rawSlots: List<GoddessColor?>,
        mandatoryRaceTurns: Collection<Int>,
        wisdomBlocking: Boolean = false,
    ): GrandmastersCareerRaceForecast {
        val allMandatory = (mandatoryRaceTurns + GrandmastersMechanics.MAKE_DEBUT_TURN).toSortedSet()
        val nextTurn = allMandatory.firstOrNull { it >= currentTurn }
        val raceSim = simulateCareerRace(rawSlots, wisdomBlocking = wisdomBlocking)
        return GrandmastersCareerRaceForecast(
            nextMandatoryRaceTurn = nextTurn,
            turnsUntilRace = nextTurn?.let { it - currentTurn },
            immediateRaceOverflow = raceSim.fragmentsOverflowed,
        )
    }

    private fun deriveCrystals(slots: List<GoddessColor?>): List<GrandmastersCrystal> {
        val out = mutableListOf<GrandmastersCrystal>()
        val row1Pairs = listOf(0 to 9, 2 to 10, 4 to 11, 6 to 12)
        val row1Colors = HashMap<Int, GoddessColor>(4)
        for ((leftIdx, crystalSlot) in row1Pairs) {
            val left = slots[leftIdx]
            val right = slots[leftIdx + 1]
            if (left != null && right != null) {
                row1Colors[crystalSlot] = left
                out.add(GrandmastersCrystal(slot = crystalSlot, color = left, bonusTier = ROW1_CRYSTAL_BONUS_TIER))
            }
        }
        val row2Pairs = listOf(Triple(9, 10, 13), Triple(11, 12, 14))
        for ((leftSlot, rightSlot, crystalSlot) in row2Pairs) {
            val left = row1Colors[leftSlot]
            val right = row1Colors[rightSlot]
            if (left != null && right != null) {
                out.add(GrandmastersCrystal(slot = crystalSlot, color = left, bonusTier = ROW2_CRYSTAL_BONUS_TIER))
            }
        }
        return out
    }

    private fun computeStanding(
        target: GoddessColor,
        slot1: GoddessColor?,
        slot5: GoddessColor?,
        counts: Map<GoddessColor, Int>,
        remaining: Int,
    ): GrandmastersGoddessStanding {
        if (slot1 == null) {
            return GrandmastersGoddessStanding(target, GrandmastersDuelKind.OPEN, margin = 0, slotsRemaining = remaining, opponent = null)
        }
        val targetCount = counts[target] ?: 0
        if (slot5 == null) {
            return if (slot1 == target) {
                GrandmastersGoddessStanding(target, GrandmastersDuelKind.LEAD, margin = targetCount, slotsRemaining = remaining, opponent = null)
            } else {
                val oppCount = counts[slot1] ?: 0
                GrandmastersGoddessStanding(target, GrandmastersDuelKind.NEEDS_SLOT_5, margin = targetCount - oppCount, slotsRemaining = remaining, opponent = slot1)
            }
        }
        if (slot1 != target && slot5 != target) {
            return GrandmastersGoddessStanding(target, GrandmastersDuelKind.OUT, margin = -99, slotsRemaining = remaining, opponent = null)
        }
        if (slot1 == slot5) {
            return GrandmastersGoddessStanding(target, GrandmastersDuelKind.SURE, margin = 99, slotsRemaining = remaining, opponent = null)
        }
        val opp = if (slot1 == target) slot5 else slot1
        val margin = targetCount - (counts[opp] ?: 0)
        val kind =
            when {
                margin > remaining -> GrandmastersDuelKind.SURE
                -margin > remaining -> GrandmastersDuelKind.OUT
                else -> GrandmastersDuelKind.CONTEST
            }
        return GrandmastersGoddessStanding(target, kind, margin = margin, slotsRemaining = remaining, opponent = opp)
    }

    /**
     * Exact `(P(slot1 wins), P(slot5 wins))` when `slot1 != slot5` are already locked,
     * `diff = count(slot1) - count(slot5)`, and [remaining] slots remain (each step adds `+1`,
     * `-1`, or `0` to `diff` with probability `1/3` each; final `diff == 0` splits `0.5 / 0.5`).
     */
    private fun exactDuelProbs(diff: Int, remaining: Int): Pair<Double, Double> {
        if (diff > remaining) return 1.0 to 0.0
        if (-diff > remaining) return 0.0 to 1.0
        if (remaining == 0) {
            return when {
                diff > 0 -> 1.0 to 0.0
                diff < 0 -> 0.0 to 1.0
                else -> 0.5 to 0.5
            }
        }
        var dist = mapOf(diff to 1.0)
        repeat(remaining) {
            val next = HashMap<Int, Double>(dist.size * 2 + 2)
            for ((d, p) in dist) {
                val third = p / 3.0
                next[d + 1] = (next[d + 1] ?: 0.0) + third
                next[d - 1] = (next[d - 1] ?: 0.0) + third
                next[d] = (next[d] ?: 0.0) + third
            }
            dist = next
        }
        var p1 = 0.0
        var p5 = 0.0
        for ((d, p) in dist) {
            when {
                d > 0 -> p1 += p
                d < 0 -> p5 += p
                else -> {
                    p1 += p * 0.5
                    p5 += p * 0.5
                }
            }
        }
        return p1 to p5
    }

    private fun colorIdx(c: GoddessColor): Int =
        when (c) {
            GoddessColor.RED -> 0
            GoddessColor.BLUE -> 1
            GoddessColor.YELLOW -> 2
        }

    private fun powInv3(exp: Int): Double {
        var r = 1.0
        repeat(exp) { r /= 3.0 }
        return r
    }
}

/**
 * Verified Grandmasters scenario constants, Goddess Insight Level tables (`Lv 0..5`), calendar
 * milestones, predetermined energy events, and *Progenitors and Guides* (`30137`) date metadata.
 *
 * All values reflect confirmed Global in-game mechanics — no heuristic strategy weights live here.
 */
object GrandmastersMechanics {
    const val MAKE_DEBUT_TURN: Int = 12
    const val TOTAL_TURNS: Int = 78
    const val MAX_INSIGHT_LEVEL: Int = 5
    const val GOLD_SKILL_UNLOCK_LEVEL: Int = 4
    const val COMBINED_LEVEL_FOR_LV3_GOLD: Int = 12
    const val RED_WISDOM_ENERGY_RESTORE: Int = 50
    const val RED_WISDOM_RACE_BONUS_PERCENT: Int = 35
    const val LATE_DEC_RED_PREP_TURNS: Int = 8

    /** Year-end and Finale special race milestone turns: GR (24), WBC (48), SWBC (72), GM (78). */
    val SPECIAL_RACE_TURNS: List<Int> = listOf(24, 48, 72, 78)

    /** Classic (37..40) and Senior (61..64) Summer Camp turns. */
    val SUMMER_CAMP_TURNS: Set<Int> = (37..40).toSet() + (61..64).toSet()

    // Confirmed Lv 0..5 passive progression tables (levels cap hard at 5; 6+ adds 0 passive gain).
    private val TRAINING_BONUS_PCT = intArrayOf(0, 5, 8, 11, 13, 15)
    private val RED_ENERGY_DISCOUNT_PCT = intArrayOf(0, 10, 15, 18, 20, 23)
    private val BLUE_HINT_RATE_UP_PCT = intArrayOf(0, 20, 25, 30, 33, 35)
    private val BLUE_AFTER_TRAINING_UP = intArrayOf(0, 20, 25, 30, 33, 35)
    private val YELLOW_EVENT_EFFECT_UP_PCT = intArrayOf(0, 10, 15, 20, 23, 25)
    private val YELLOW_CHAIN_CHANCE_UP = intArrayOf(0, 20, 40, 60, 80, 90)

    /** Base trigger rate (~40%) of *A Change of Pace with the Goddesses* at Blue Lv 0, scaled by Blue's passive. */
    private const val PG_AFTER_TRAINING_BASE_CHANCE: Double = 0.40

    fun trainingBonusPercent(level: Int): Int = TRAINING_BONUS_PCT[level.coerceIn(0, MAX_INSIGHT_LEVEL)]

    /** Marginal training bonus gained by raising a goddess from [currentLevel] to `currentLevel + 1` (`0` at Lv 5+). */
    fun marginalTrainingBonusPercent(currentLevel: Int): Int {
        val cur = currentLevel.coerceIn(0, MAX_INSIGHT_LEVEL)
        return if (cur >= MAX_INSIGHT_LEVEL) 0 else TRAINING_BONUS_PCT[cur + 1] - TRAINING_BONUS_PCT[cur]
    }

    fun redEnergyDiscountPercent(level: Int): Int = RED_ENERGY_DISCOUNT_PCT[level.coerceIn(0, MAX_INSIGHT_LEVEL)]

    fun blueHintRateUpPercent(level: Int): Int = BLUE_HINT_RATE_UP_PCT[level.coerceIn(0, MAX_INSIGHT_LEVEL)]

    fun blueAfterTrainingEventUp(level: Int): Int = BLUE_AFTER_TRAINING_UP[level.coerceIn(0, MAX_INSIGHT_LEVEL)]

    fun yellowSupportEventEffectUpPercent(level: Int): Int = YELLOW_EVENT_EFFECT_UP_PCT[level.coerceIn(0, MAX_INSIGHT_LEVEL)]

    fun yellowChainEventChanceUp(level: Int): Int = YELLOW_CHAIN_CHANCE_UP[level.coerceIn(0, MAX_INSIGHT_LEVEL)]

    /**
     * Approximate non-Pure-Passion trigger probability of *A Change of Pace with the Goddesses*
     * after training with *Progenitors and Guides*, reflecting Blue's After-Training Event Up passive
     * (`~40%` at Lv 0 → `~54%` at Lv 5).
     */
    fun pgAfterTrainingChance(blueInsightLevel: Int): Double {
        val up = blueAfterTrainingEventUp(blueInsightLevel)
        return (PG_AFTER_TRAINING_BASE_CHANCE * (1.0 + up / 100.0)).coerceIn(0.0, 1.0)
    }

    /** Required per-goddess Insight Level to collect full year-end bonus at the upcoming special race (`1/2/3`), or null after turn 72. */
    fun yearEndRequiredInsightLevel(day: Int): Int? =
        when (day) {
            in 1..24 -> 1
            in 25..48 -> 2
            in 49..72 -> 3
            else -> null
        }

    /** Turns until the next special race milestone (`24/48/72/78`), or null if [day] is invalid or past 78. */
    fun turnsUntilNextSpecialRace(day: Int): Int? {
        if (day <= 0) return null
        val next = SPECIAL_RACE_TURNS.firstOrNull { it >= day } ?: return null
        return next - day
    }

    /** True when within [LATE_DEC_RED_PREP_TURNS] turns (inclusive) of the year-end special race (`24/48/72`) or in Finale (`73..78`). */
    fun isInRedPriorityWindow(day: Int): Boolean {
        val turns = turnsUntilNextSpecialRace(day) ?: return false
        return turns <= LATE_DEC_RED_PREP_TURNS
    }

    /**
     * Expected predetermined energy arriving at the start of `day + 1` from fixed calendar events
     * (Classic New Year on turn 25: up to +30 choice + +19 *The Goddesses' Day Off* when dating is
     * unlocked; Senior New Year on turn 49: up to +20 choice + Raffle ~90% chance of +20..30).
     */
    fun nextTurnPredeterminedEnergy(
        day: Int,
        pgDatesUnlocked: Boolean = false,
        includeNewYearEnergyChoice: Boolean = true,
    ): Int =
        when (day) {
            24 -> (if (includeNewYearEnergyChoice) 30 else 0) + (if (pgDatesUnlocked) 19 else 0)
            48 -> (if (includeNewYearEnergyChoice) 20 else 0) + 20
            else -> 0
        }

    /**
     * Effective energy value captured by absorbing Darley Arabian's Red Wisdom (`+50` base),
     * accounting for max-energy cap and any predetermined energy event on `day + 1` that would
     * otherwise overflow.
     */
    data class RedEnergyAccounting(
        val immediateGain: Int,
        val immediateWaste: Int,
        val nextTurnScheduledEnergy: Int,
        val netEffectiveGain: Int,
    )

    fun evaluateRedWisdomEnergy(
        currentEnergy: Int,
        maxEnergy: Int = 100,
        day: Int = -1,
        pgDatesUnlocked: Boolean = false,
        includeNewYearEnergyChoice: Boolean = true,
    ): RedEnergyAccounting {
        val clampedMax = maxEnergy.coerceAtLeast(100)
        val clampedCur = currentEnergy.coerceIn(0, clampedMax)
        val headroom = (clampedMax - clampedCur).coerceAtLeast(0)
        val immediateGain = minOf(RED_WISDOM_ENERGY_RESTORE, headroom)
        val immediateWaste = RED_WISDOM_ENERGY_RESTORE - immediateGain
        val nextScheduled =
            if (day > 0) {
                nextTurnPredeterminedEnergy(day, pgDatesUnlocked, includeNewYearEnergyChoice)
            } else {
                0
            }
        // Any portion of nextScheduled that exceeds headroom after Red's restore reduces Red's net marginal energy.
        val headroomAfterRed = (headroom - immediateGain).coerceAtLeast(0)
        val nextOverflowFromRed = (nextScheduled - headroomAfterRed).coerceIn(0, immediateGain)
        return RedEnergyAccounting(
            immediateGain = immediateGain,
            immediateWaste = immediateWaste,
            nextTurnScheduledEnergy = nextScheduled,
            netEffectiveGain = (immediateGain - nextOverflowFromRed).coerceAtLeast(0),
        )
    }

    /** Metadata for one *Progenitors and Guides* (`30137`) Recreation date step. */
    data class PgDateSpec(
        val name: String,
        val goddess: GoddessColor?,
        val baseEnergy: Int,
        val moodDelta: Int,
        val curesNegativeStatus: Boolean,
        val maxEnergyBonus: Int,
        val grantsPurePassion: Boolean,
        val requiresAllThreeGoddessesFirst: Boolean,
    ) {
        /** Exact scaled energy recovery for a given limit break (`0..4`; 0LB `+20%`, 3LB/MLB `+30%`). */
        fun scaledEnergy(limitBreak: Int): Int {
            val recoveryPct = pgEventRecoveryPercent(limitBreak)
            return ((baseEnergy * (100.0 + recoveryPct) / 100.0) + 1e-9).toInt()
        }
    }

    /** Exact Event Recovery % for *Progenitors and Guides* (`30137`) across LB `0..4`. */
    fun pgEventRecoveryPercent(limitBreak: Int): Double =
        when (limitBreak.coerceIn(0, 4)) {
            0 -> 20.0
            1 -> 20.0 + 10.0 / 3.0
            2 -> 20.0 + 20.0 / 3.0
            else -> 30.0
        }

    /** Maps a [GoddessColor] to its verified 0-based option index on *A Change of Pace with the Goddesses* (`supports.json`). */
    fun ancestorsEventOptionIndex(color: GoddessColor): Int =
        when (color) {
            GoddessColor.RED -> 0
            GoddessColor.BLUE -> 1
            GoddessColor.YELLOW -> 2
        }

    /** The 3 unordered individual goddess dates followed by the 2 locked group dates. */
    val PG_DATES: List<PgDateSpec> =
        listOf(
            PgDateSpec(
                name = "A Journey with Greatness",
                goddess = GoddessColor.RED,
                baseEnergy = 35,
                moodDelta = 1,
                curesNegativeStatus = false,
                maxEnergyBonus = 0,
                grantsPurePassion = false,
                requiresAllThreeGoddessesFirst = false,
            ),
            PgDateSpec(
                name = "Almost like Magic",
                goddess = GoddessColor.BLUE,
                baseEnergy = 25,
                moodDelta = 1,
                curesNegativeStatus = true,
                maxEnergyBonus = 0,
                grantsPurePassion = false,
                requiresAllThreeGoddessesFirst = false,
            ),
            PgDateSpec(
                name = "The Cyclone's Strength",
                goddess = GoddessColor.YELLOW,
                baseEnergy = 25,
                moodDelta = 1,
                curesNegativeStatus = false,
                maxEnergyBonus = 4,
                grantsPurePassion = false,
                requiresAllThreeGoddessesFirst = false,
            ),
            PgDateSpec(
                name = "From Goddesses to Students",
                goddess = null,
                baseEnergy = 35,
                moodDelta = 1,
                curesNegativeStatus = false,
                maxEnergyBonus = 0,
                grantsPurePassion = false,
                requiresAllThreeGoddessesFirst = true,
            ),
            PgDateSpec(
                name = "From Students to You",
                goddess = null,
                baseEnergy = 40,
                moodDelta = 1,
                curesNegativeStatus = false,
                maxEnergyBonus = 0,
                grantsPurePassion = true,
                requiresAllThreeGoddessesFirst = true,
            ),
        )
}
