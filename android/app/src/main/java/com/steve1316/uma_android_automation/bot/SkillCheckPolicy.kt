package com.steve1316.uma_android_automation.bot

import com.steve1316.uma_android_automation.bot.campaigns.GrandConcert

enum class SkillCheckTrigger {
    HIGH_WATER,

    SCENARIO_FINALS,

    CAREER_COMPLETE,

    MANUAL,

    /** Adaptive-only: a critical race is 1-2 turns away; spend before it instead of waiting for the threshold. */
    CRITICAL_RACE,

    /** Adaptive-only: a user-planned skill seen on the skill screen is now affordable at its observed price. */
    PLANNED_SKILL_AFFORDABLE,

    /** A 3000m+ goal race is 1-2 turns away and no usable recovery skill is owned: buy one recovery, nothing else. Manual and Adaptive. */
    LONG_GOAL_RECOVERY,
}

enum class SkillCheckAction {
    NONE,

    RUN_PLAN,

    /** Threshold reached with its plan disabled: stops the bot (the "notify me" behavior). */
    BREAKPOINT_STOP,
}

/** [trigger] and [planKey] are null when [action] is NONE; [planKey] is also null for BREAKPOINT_STOP. */
data class SkillCheckDecision(
    val action: SkillCheckAction,
    val trigger: SkillCheckTrigger? = null,
    val planKey: String? = null,
) {
    companion object {
        val none = SkillCheckDecision(SkillCheckAction.NONE)
    }
}

/** Lower the high-water bar for an unfinished ramp, never for a user's plan-disabled breakpoint. */
internal fun effectiveHighWaterThreshold(
    globalThreshold: Int,
    scenario: String,
    day: Int,
    velocityRampEnabled: Boolean,
    highWaterPlanEnabled: Boolean,
    midCareerVelocityRampComplete: Boolean,
    rampThreshold: Int = SkillPlan.GRANDMASTERS_VELOCITY_RAMP_SP_THRESHOLD,
): Int =
    if (GrandmastersScenario.matches(scenario) && day in 1..PRE_FINALS_DAY &&
        velocityRampEnabled && highWaterPlanEnabled && !midCareerVelocityRampComplete
    ) {
        minOf(globalThreshold, rampThreshold)
    } else {
        globalThreshold
    }

/**
 * Pure decision behind the mid-career skill checks in `Campaign.performGlobalChecks`: whether to open the
 * skill screen and which plan to run, never which skills to buy. Pre-Finals is due once from day 72 on, because a
 * goal race on day 72 skips the Main screen that turn, and wins over high-water when both are due. Reaching
 * the threshold with the `skillPointCheck` plan disabled returns BREAKPOINT_STOP, not NONE, so a deliberate
 * stop is not silently ignored.
 */
fun decideSkillCheck(
    skillPoints: Int,
    highWaterThreshold: Int,
    enableSkillPointCheck: Boolean,
    highWaterPlanEnabled: Boolean,
    alreadyHandledHighWater: Boolean,
    day: Int,
    preFinalsPlanEnabled: Boolean,
    alreadyHandledPreFinals: Boolean,
    criticalRaceDue: Boolean = false,
    affordableSkillDue: Boolean = false,
    longGoalRecoveryDue: Boolean = false,
    suppressHighWaterPlan: Boolean = false,
): SkillCheckDecision {
    if (!alreadyHandledPreFinals && day >= PRE_FINALS_DAY && preFinalsPlanEnabled) {
        return SkillCheckDecision(SkillCheckAction.RUN_PLAN, SkillCheckTrigger.SCENARIO_FINALS, PLAN_PRE_FINALS)
    }

    // The long-goal, critical-race and affordable-skill triggers run the skillPointCheck plan, so they are disabled
    // with it and never breakpoint-stop; that stays exclusive to the high-water plan-disabled branch below.
    if (longGoalRecoveryDue && highWaterPlanEnabled) {
        return SkillCheckDecision(SkillCheckAction.RUN_PLAN, SkillCheckTrigger.LONG_GOAL_RECOVERY, PLAN_SKILL_POINT_CHECK)
    }
    if (criticalRaceDue && highWaterPlanEnabled) {
        return SkillCheckDecision(SkillCheckAction.RUN_PLAN, SkillCheckTrigger.CRITICAL_RACE, PLAN_SKILL_POINT_CHECK)
    }
    if (affordableSkillDue && highWaterPlanEnabled) {
        return SkillCheckDecision(SkillCheckAction.RUN_PLAN, SkillCheckTrigger.PLANNED_SKILL_AFFORDABLE, PLAN_SKILL_POINT_CHECK)
    }

    if (!alreadyHandledHighWater && enableSkillPointCheck && skillPoints >= highWaterThreshold) {
        return if (highWaterPlanEnabled) {
            if (suppressHighWaterPlan) {
                SkillCheckDecision.none
            } else {
                SkillCheckDecision(SkillCheckAction.RUN_PLAN, SkillCheckTrigger.HIGH_WATER, PLAN_SKILL_POINT_CHECK)
            }
        } else {
            SkillCheckDecision(SkillCheckAction.BREAKPOINT_STOP, SkillCheckTrigger.HIGH_WATER)
        }
    }

    return SkillCheckDecision.none
}

/**
 * Suppresses mid-career HIGH_WATER runs in Grandmasters once either:
 * 1. The career has entered the 5-turn GM Finale week (days 73..77) with a careerComplete plan enabled,
 *    preserving SP for final Turn 78 hints/discounts and end-of-career optimization; or
 * 2. During mid-career (Junior through Senior Year, days 1..72) while the velocity ramp setting is enabled,
 *    the mid-career velocity ramp target is already met with no non-velocity planned skills pending.
 */
fun shouldSuppressGrandmastersHighWater(
    scenario: String,
    day: Int,
    careerCompletePlanEnabled: Boolean,
    midCareerVelocityRampComplete: Boolean,
    velocityRampEnabled: Boolean = true,
): Boolean {
    if (!GrandmastersScenario.matches(scenario)) return false
    if (day in 73..77 && careerCompletePlanEnabled) return true
    return velocityRampEnabled && day in 1..PRE_FINALS_DAY && midCareerVelocityRampComplete
}

/**
 * Re-arms an incomplete Grandmasters mid-career velocity ramp after a bounded cooldown (or upon reaching
 * the discount-preference cutoff day) so a session that waited for hints or spent only partial SP can
 * complete the 5-chain ramp without opening the Skills screen every turn.
 */
fun shouldRearmGrandmastersVelocityRamp(
    alreadyHandledHighWater: Boolean,
    scenario: String,
    day: Int,
    lastRampCheckDay: Int?,
    rampComplete: Boolean,
    skillPoints: Int,
    highWaterThreshold: Int,
    velocityRampEnabled: Boolean = true,
): Boolean {
    if (!velocityRampEnabled || !alreadyHandledHighWater || !GrandmastersScenario.matches(scenario) || rampComplete) return false
    if (day !in 1..PRE_FINALS_DAY || skillPoints < highWaterThreshold) return false
    val lastDay = lastRampCheckDay ?: return false
    val reachedCutoff =
        lastDay < SkillPlan.GRANDMASTERS_DISCOUNT_PREFERENCE_CUTOFF_DAY &&
            day >= SkillPlan.GRANDMASTERS_DISCOUNT_PREFERENCE_CUTOFF_DAY
    return reachedCutoff || (day - lastDay) >= SkillPlan.GRANDMASTERS_VELOCITY_RAMP_REARM_COOLDOWN_TURNS
}

/**
 * A session that held SP for a scenario gold spends nothing, so SP never falls below the threshold that normally re-arms high water.
 * Re-arm once SP covers the held gold's live cost. Requiring growth since the hold bounds re-opens when the Main-screen and Learn-screen
 * reads disagree.
 */
fun shouldRearmHighWater(
    alreadyHandledHighWater: Boolean,
    heldGoldCost: Int?,
    heldAtSkillPoints: Int,
    skillPoints: Int,
): Boolean = alreadyHandledHighWater && heldGoldCost != null && skillPoints >= heldGoldCost && skillPoints > heldAtSkillPoints

/**
 * A Grand Concert gold still held when the last turn arrives re-opens the check once, affordable or not, so the session that holds nothing
 * runs before the Finals instead of leaving the skills to the career-end spend. Clearing [heldGoldCost] on the re-arm keeps it to once.
 */
fun shouldRearmAtCareerEnd(
    alreadyHandledHighWater: Boolean,
    heldGoldCost: Int?,
    grandConcert: Boolean,
    day: Int,
): Boolean = alreadyHandledHighWater && heldGoldCost != null && grandConcert && day == GrandConcert.CAREER_END_TURN

/**
 * True when a Grandmasters trainee's Guts-adjusted Stamina already clears a mandatory 3000m+
 * goal race's unassisted floor, so [SkillCheckTrigger.LONG_GOAL_RECOVERY] does not spend mid-career
 * SP on an off-spec recovery skill. Fails closed (`false`) when Stamina is unread (`<= 0`) or
 * outside Grandmasters so URA/Unity/Grand Concert behavior is unchanged.
 */
internal fun shouldSkipLongGoalRecoveryForStamina(
    scenario: String,
    distanceMeters: Int,
    stamina: Int,
    guts: Int,
): Boolean {
    if (!GrandmastersScenario.matches(scenario) || stamina <= 0) return false
    val required = LongGoalStaminaFloor.fullFloorFor(distanceMeters, hasUsableRecovery = false)
    return Training.effectiveStaminaForGoalFloor(stamina, guts) >= required
}

const val PRE_FINALS_DAY: Int = 72

const val PLAN_SKILL_POINT_CHECK: String = "skillPointCheck"

const val PLAN_PRE_FINALS: String = "preFinals"

const val PLAN_CAREER_COMPLETE: String = "careerComplete"
