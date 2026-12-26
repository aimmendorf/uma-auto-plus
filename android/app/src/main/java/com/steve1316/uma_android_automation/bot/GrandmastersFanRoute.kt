package com.steve1316.uma_android_automation.bot

import com.steve1316.uma_android_automation.bot.GrandConcertFanPressure.RaceRow
import com.steve1316.uma_android_automation.types.Aptitude

/** Minimum fans needed on entering tomorrow, with and without losing one future payout.
 * The bound for an optional race is the year's grade maximum, not its own payout.
 * Use fresh fans each turn. No credit for events, Growth Race or mandatory wins. */
internal object GrandmastersFanRoute {
    // Realistic conservative 1st-place win haircut for Grandmasters aces with B+ aptitude (keeps
    // observed fanBonus instead of capping at 0.40x face value, while `protected` still budgets for
    // losing an entire future race).
    private const val GM_PRIMARY_APTITUDE_SHARE = 0.85
    private const val GM_C_APTITUDE_SHARE = 0.25

    data class Route(val needed: Int, val protected: Int, val margin: Int, val usefulDouble: Boolean) {
        val defer get() = margin >= 0 && !usefulDouble
    }

    internal fun gmPayoutShare(worstAptitude: Aptitude, fanBonus: Double): Double =
        when {
            worstAptitude >= Aptitude.B -> GM_PRIMARY_APTITUDE_SHARE * fanBonus
            worstAptitude == Aptitude.C -> GM_C_APTITUDE_SHARE * fanBonus
            else -> 0.0
        }

    private fun turnExpectedPay(turn: Int, rows: List<RaceRow>, availableFans: Int, fanBonus: Double): Int {
        var best = 0
        for (row in rows) {
            if (availableFans < GrandConcertFanPressure.conservativeEntryFans(turn, row.grade)) continue
            best = maxOf(best, (row.fans * gmPayoutShare(row.worstAptitude, fanBonus)).toInt())
        }
        return best
    }

    fun afterTraining(ctx: GrandmastersPolicyContext, fans: Int, facts: GrandConcertCharacterFanFacts, calendar: Map<Int,List<RaceRow>>, debut: Int? = null): Route? {
        val bonus = GrandConcertFanPressure.fanBonus(debut?.takeIf { it in 1..fans })
        val day = ctx.turn
        if (day !in 13..71 || fans <= 0 || calendar.isEmpty()) return null
        val gates = facts.mandatoryGates
        val targets = (facts.fanGoals.map { it.deadlineTurn to it.targetFans } + gates.map { it.turn to it.maxFansNeeded })
            .filter { (t, _) -> t >= day }.groupBy({ it.first }, { it.second })
        val first = targets.keys.minOrNull() ?: return null
        if (first <= day || day in GrandmastersMechanics.SPECIAL_RACE_TURNS || day in GrandmastersMechanics.SUMMER_CAMP_TURNS) return null
        var need = 0
        var protected = 0
        var maxFutureSinglePay = 0
        for (t in targets.keys.max() downTo day + 1) {
            val threshold = targets[t]?.max() ?: 0
            if (t !in GrandmastersMechanics.SPECIAL_RACE_TURNS && t !in GrandmastersMechanics.SUMMER_CAMP_TURNS && gates.none { it.turn == t }) {
                // Take at most one race on this date. Check its entry even if a later race has huge upside.
                val next = need
                val nextProtected = protected
                for (row in calendar[t].orEmpty()) {
                    val entry = GrandConcertFanPressure.conservativeEntryFans(t, row.grade)
                    val pay = (row.fans * gmPayoutShare(row.worstAptitude, bonus)).toInt()
                    if (pay <= 0) continue
                    if (t < first && fans >= entry) {
                        maxFutureSinglePay = maxOf(maxFutureSinglePay, pay)
                    }
                    need = minOf(need, maxOf(entry, next - pay))
                    // A bad result today requires the normal tail; otherwise protect against a later loss.
                    protected = minOf(protected, maxOf(entry, next, nextProtected - pay))
                }
            }
            need = maxOf(need, threshold)
            protected = maxOf(protected, threshold)
        }
        val firstTarget = targets.getValue(first).max()
        val deficit = (firstTarget - fans).coerceAtLeast(0)
        val todayPay = turnExpectedPay(day, calendar[day].orEmpty(), fans, bonus)
        // Only take an opportunistic x2-fragment race early when today's race can clear the fan goal
        // in one shot (or no future single race could clear it in one shot either). Otherwise wait for
        // a single-shot G3/G2/G1 turn instead of burning two Junior/Classic turns.
        val clearsGoalOrTwoRacesUnavoidable = todayPay >= deficit || maxFutureSinglePay < deficit
        val useful =
            deficit > 0 &&
                todayPay > 0 &&
                clearsGoalOrTwoRacesUnavoidable &&
                GrandmastersPolicy.usefulRaceDouble(ctx)
        return Route(need, protected, fans - protected, useful)
    }
}
