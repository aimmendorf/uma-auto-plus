package com.steve1316.uma_android_automation.bot

import com.steve1316.uma_android_automation.bot.GrandConcertFanPressure.RaceRow

/** Minimum fans needed on entering tomorrow, with and without losing one future payout.
 * The bound for an optional race is the year's grade maximum, not its own payout.
 * Use fresh fans each turn. No credit for events, Growth Race or mandatory wins. */
internal object GrandmastersFanRoute {
    data class Route(val needed: Int, val protected: Int, val margin: Int, val usefulDouble: Boolean) {
        val defer get() = margin >= 0 && !usefulDouble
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
        for (t in targets.keys.max() downTo day + 1) {
            val threshold = targets[t]?.max() ?: 0
            if (t !in GrandmastersMechanics.SPECIAL_RACE_TURNS && t !in GrandmastersMechanics.SUMMER_CAMP_TURNS && gates.none { it.turn == t }) {
                // Take at most one race on this date. Check its entry even if a later race has huge upside.
                val next = need
                val nextProtected = protected
                for (row in calendar[t].orEmpty()) {
                    val entry = GrandConcertFanPressure.conservativeEntryFans(t,row.grade)
                    val pay = (row.fans * GrandConcertFanPressure.placeShare(row.worstAptitude,bonus)).toInt()
                    if (pay <= 0) continue
                    need = minOf(need, maxOf(entry, next - pay))
                    // A bad result today requires the normal tail; otherwise protect against a later loss.
                    protected = minOf(protected, maxOf(entry, next, nextProtected - pay))
                }
            }
            need = maxOf(need, threshold)
            protected = maxOf(protected, threshold)
        }
        val useful = fans < targets.getValue(first).max() &&
            GrandConcertFanPressure.turnCapacity(day,calendar[day].orEmpty(),fans.toDouble(),bonus) > 0 &&
            GrandmastersPolicy.usefulRaceDouble(ctx)
        return Route(need, protected, fans - protected, useful)
    }
}
