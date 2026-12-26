package com.steve1316.uma_android_automation.bot

/** -1 means no trustworthy reading: callers keep the last known good value. */
const val SKILL_POINTS_UNREADABLE: Int = -1

/**
 * The Skill Point field holds exactly ONE number, so a crop offering two is ambiguous and refused (a stray digit
 * after `71` used to read as 710-719 and falsely cleared the high-water bar). No maximum is imposed.
 */
fun parseSkillPointsText(raw: String): Int {
    val runs: List<String> = Regex("\\d+").findAll(raw).map { it.value }.toList()
    if (runs.size != 1) return SKILL_POINTS_UNREADABLE
    return runs[0].toIntOrNull() ?: SKILL_POINTS_UNREADABLE
}

/** Skill List balance, or null when the crop holds no digit: a lone "0" reads as nothing or as the letter O. */
fun parseSkillListPointsText(raw: String): Int? = raw.replace(Regex("[^0-9]"), "").toIntOrNull()

/**
 * Balance after one Skill Up tap, or null when the tap did not register. A drop larger than twice the price keeps the
 * committed value (discount tiers make the parsed price drift from the charge). A buy that spends the whole balance
 * leaves an unreadable read, so it counts only when the row's (+) is also gone.
 */
fun verifiedBalanceAfterBuyTap(spBefore: Int, screenPrice: Int, spAfterRead: Int?, skillUpStillVisible: Boolean): Int? =
    when {
        spAfterRead != null && spAfterRead < spBefore -> if (spBefore - spAfterRead <= screenPrice * 2) spAfterRead else spBefore - screenPrice
        spAfterRead == null && screenPrice > 0 && screenPrice == spBefore && !skillUpStillVisible -> 0
        else -> null
    }

/** What one capture shows after a Skill Up tap. The points and the row must come from the same capture: the game redraws them together. */
internal class BuyTapLook(val points: Int?, val skillUpVisible: () -> Boolean, val rowStillPlanned: () -> Boolean)

internal sealed interface BuyTapResult {
    val pointsRead: Int?

    data class Bought(val balance: Int, override val pointsRead: Int?) : BuyTapResult

    /** Every tap was proven to have done nothing. */
    data class Missed(override val pointsRead: Int?) : BuyTapResult

    /** Neither a buy nor a miss could be proven, so there was no further tap. */
    data class Unclear(override val pointsRead: Int?) : BuyTapResult
}

private const val BUY_TAP_ATTEMPTS = 3

/** Consecutive looks with unchanged points before a tap counts as missed: a bought row can keep its old points and price past the first look. */
private const val BUY_TAP_UNCHANGED_LOOKS = 3
private const val BUY_TAP_MAX_LOOKS = 6

/**
 * Taps Skill Up until the buy shows. After a bought ○ the same (+) sells the ◎, so a tap is repeated only when the points are readable and
 * unchanged and the row still offers the planned tier. The first look skips the row: a buy that shows at once needs no extra reading.
 */
internal fun tapUntilBought(spBefore: Int, screenPrice: Int, tap: () -> Unit, look: () -> BuyTapLook): BuyTapResult {
    var points: Int? = null
    repeat(BUY_TAP_ATTEMPTS) {
        tap()
        var unchanged = 0
        for (n in 1..BUY_TAP_MAX_LOOKS) {
            val seen: BuyTapLook = look()
            points = seen.points
            val balance: Int? = verifiedBalanceAfterBuyTap(spBefore, screenPrice, points, skillUpStillVisible = points != null || seen.skillUpVisible())
            if (balance != null) return BuyTapResult.Bought(balance, points)
            unchanged = if (points == spBefore && (n == 1 || seen.rowStillPlanned())) unchanged + 1 else 0
            if (unchanged == BUY_TAP_UNCHANGED_LOOKS) break
        }
        if (unchanged < BUY_TAP_UNCHANGED_LOOKS) return BuyTapResult.Unclear(points)
    }
    return BuyTapResult.Missed(points)
}

/** True when the points that left cover the planned tier and the next one. The next tier's price is computed from the discount, so it may be off by one. */
internal fun nextTierAlsoCharged(spent: Int, plannedPrice: Int, nextTierPrice: Int): Boolean = kotlin.math.abs(spent - plannedPrice - nextTierPrice) <= 1

enum class SkillPointConfirmation {
    CONFIRMED,

    REJECTED,

    UNREADABLE,
}

/**
 * Re-read check for a candidate high-water crossing. [SkillPointConfirmation.REJECTED] must not mark the threshold
 * handled: the trainee may cross it later in the career and consuming the flag would forfeit that purchase.
 */
fun confirmHighWater(fresh: Int, threshold: Int): SkillPointConfirmation =
    when {
        fresh == SKILL_POINTS_UNREADABLE || fresh < 0 -> SkillPointConfirmation.UNREADABLE
        fresh >= threshold -> SkillPointConfirmation.CONFIRMED
        else -> SkillPointConfirmation.REJECTED
    }
