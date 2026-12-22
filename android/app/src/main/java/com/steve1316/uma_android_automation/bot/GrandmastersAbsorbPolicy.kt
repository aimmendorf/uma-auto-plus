package com.steve1316.uma_android_automation.bot

import com.steve1316.uma_android_automation.utils.GoddessColor

enum class GrandmastersAbsorbDecision {
    ABSORB,
    HOLD,
}

data class GrandmastersAbsorbInput(
    val readyColor: GoddessColor?,
    val slotsFilled: Int,
    val day: Int,
    val energyPercent: Int,
    val isRaceDayMain: Boolean = false,
    val isRestingOrInfirmaryTurn: Boolean = false,
    val isGmFinaleRaceDay: Boolean = false,
)

data class GrandmastersAbsorbVerdict(
    val decision: GrandmastersAbsorbDecision,
    val rule: String,
    val logLine: String,
)

/**
 * Entry point for Grandmasters Divine Wisdom absorb vs. hold decisions.
 *
 * Delegates to Layer 2 [GrandmastersPolicy.decideWisdomAbsorb] while preserving the legacy
 * [GrandmastersAbsorbInput] signature (`boardSummary == null`) for pre-board callers and tests.
 */
object GrandmastersAbsorbPolicy {
    fun turnsUntilNextSpecialRace(day: Int): Int? = GrandmastersMechanics.turnsUntilNextSpecialRace(day)

    fun decide(input: GrandmastersAbsorbInput): GrandmastersAbsorbVerdict =
        GrandmastersPolicy.decideWisdomAbsorb(
            GrandmastersWisdomDecisionInput(
                readyColor = input.readyColor,
                slotsFilled = input.slotsFilled,
                day = input.day,
                energyPercent = input.energyPercent,
                isRaceDayMain = input.isRaceDayMain,
                isRestingOrInfirmaryTurn = input.isRestingOrInfirmaryTurn,
                isGmFinaleRaceDay = input.isGmFinaleRaceDay,
            ),
        )
}
