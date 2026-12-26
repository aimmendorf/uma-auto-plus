package com.steve1316.uma_android_automation.bot

import com.steve1316.uma_android_automation.types.TrackDistance
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test

/**
 * Unit tests for [decideSkillCheck] - the per-turn "should the skill screen open, and why" decision.
 *
 * This seam was extracted from inline conditions that already shipped, so the tests exist to pin the
 * CURRENT behavior, not to describe a new policy. The two that carry the most weight:
 *
 *  - Reaching the threshold with the plan DISABLED is a deliberate bot stop (CampaignBreakpointException),
 *    not a no-op. A refactor that collapsed it into NONE would silently convert "notify me at 1000 SP"
 *    into "ignore 1000 SP", and the user would only find out by finding the bot still running.
 *  - Pre-Finals outranks the high-water check from day 72 on, matching the original evaluation order.
 */
@DisplayName("decideSkillCheck Tests")
class SkillCheckPolicyTest {
    /** Defaults describe a healthy mid-career turn with nothing due; each test varies one axis. */
    private fun decide(
        skillPoints: Int = 0,
        highWaterThreshold: Int = 350,
        enableSkillPointCheck: Boolean = true,
        highWaterPlanEnabled: Boolean = true,
        alreadyHandledHighWater: Boolean = false,
        day: Int = 30,
        preFinalsPlanEnabled: Boolean = true,
        alreadyHandledPreFinals: Boolean = false,
    ) = decideSkillCheck(
        skillPoints = skillPoints,
        highWaterThreshold = highWaterThreshold,
        enableSkillPointCheck = enableSkillPointCheck,
        highWaterPlanEnabled = highWaterPlanEnabled,
        alreadyHandledHighWater = alreadyHandledHighWater,
        day = day,
        preFinalsPlanEnabled = preFinalsPlanEnabled,
        alreadyHandledPreFinals = alreadyHandledPreFinals,
    )

    @Nested
    @DisplayName("high-water threshold")
    inner class HighWaterTests {
        @Test
        fun `the global check being off means no action at any point total`() {
            val d = decide(skillPoints = 9999, enableSkillPointCheck = false)
            assertEquals(SkillCheckAction.NONE, d.action)
            assertNull(d.trigger)
            assertNull(d.planKey)
        }

        @Test
        fun `below the threshold does nothing`() {
            assertEquals(SkillCheckAction.NONE, decide(skillPoints = 349, highWaterThreshold = 350).action)
        }

        @Test
        fun `reaching the threshold with the plan enabled runs it`() {
            val d = decide(skillPoints = 350, highWaterThreshold = 350, highWaterPlanEnabled = true)
            assertEquals(SkillCheckAction.RUN_PLAN, d.action)
            assertEquals(SkillCheckTrigger.HIGH_WATER, d.trigger)
            assertEquals(PLAN_SKILL_POINT_CHECK, d.planKey)
        }

        @Test
        fun `exceeding the threshold with the plan enabled runs it`() {
            assertEquals(SkillCheckAction.RUN_PLAN, decide(skillPoints = 1200, highWaterThreshold = 1000).action)
        }

        @Test
        fun `reaching the threshold with the plan DISABLED stops the bot instead of doing nothing`() {
            // The legacy "stop at the threshold so I can buy by hand" behavior. Collapsing this into
            // NONE would silently ignore the threshold the user set.
            val d = decide(skillPoints = 1000, highWaterThreshold = 1000, highWaterPlanEnabled = false)
            assertEquals(SkillCheckAction.BREAKPOINT_STOP, d.action)
            assertEquals(SkillCheckTrigger.HIGH_WATER, d.trigger)
            assertNull(d.planKey, "a breakpoint stop runs no plan")
        }

        @Test
        fun `already handled does nothing until the caller re-arms`() {
            assertEquals(SkillCheckAction.NONE, decide(skillPoints = 1000, highWaterThreshold = 350, alreadyHandledHighWater = true).action)
        }

        @Test
        fun `a re-armed caller triggers again on the same points`() {
            // The caller clears its flag once points fall back under the bar; this is the state it
            // passes afterwards.
            val d = decide(skillPoints = 1000, highWaterThreshold = 350, alreadyHandledHighWater = false)
            assertEquals(SkillCheckAction.RUN_PLAN, d.action)
            assertEquals(SkillCheckTrigger.HIGH_WATER, d.trigger)
        }

        @Test
        fun `the disabled global check outranks a disabled plan (no breakpoint when switched off)`() {
            assertEquals(SkillCheckAction.NONE, decide(skillPoints = 9999, enableSkillPointCheck = false, highWaterPlanEnabled = false).action)
        }
    }

    @Nested
    @DisplayName("pre-finals (day 72 on)")
    inner class PreFinalsTests {
        @Test
        fun `day 72 with the plan enabled runs pre-finals`() {
            val d = decide(day = PRE_FINALS_DAY)
            assertEquals(SkillCheckAction.RUN_PLAN, d.action)
            assertEquals(SkillCheckTrigger.SCENARIO_FINALS, d.trigger)
            assertEquals(PLAN_PRE_FINALS, d.planKey)
        }

        @Test
        fun `no day before 72 triggers pre-finals`() {
            for (day in listOf(1, 71)) {
                val d = decide(day = day)
                assertEquals(SkillCheckAction.NONE, d.action, "day $day must not trigger pre-finals")
            }
        }

        @Test
        fun `a day 72 goal race leaves pre-finals due on the finale turns, once`() {
            // 73-75 is the usual finale, 76-78 only Grandmasters.
            for (day in 73..78) {
                // High-water off is the "Career end" setting, which still promises the Pre-Finals buy.
                for (highWaterOn in listOf(true, false)) {
                    val due = decide(skillPoints = 673, enableSkillPointCheck = highWaterOn, day = day)
                    assertEquals(SkillCheckAction.RUN_PLAN, due.action, "day $day")
                    assertEquals(SkillCheckTrigger.SCENARIO_FINALS, due.trigger, "day $day")
                    assertEquals(PLAN_PRE_FINALS, due.planKey, "day $day")
                }
                val handled = decide(skillPoints = 673, enableSkillPointCheck = false, day = day, alreadyHandledPreFinals = true)
                assertEquals(SkillCheckAction.NONE, handled.action, "day $day already handled")
            }
        }

        @Test
        fun `pre-finals runs once per career`() {
            assertEquals(SkillCheckAction.NONE, decide(day = PRE_FINALS_DAY, alreadyHandledPreFinals = true).action)
        }

        @Test
        fun `a disabled pre-finals plan does nothing`() {
            assertEquals(SkillCheckAction.NONE, decide(day = PRE_FINALS_DAY, preFinalsPlanEnabled = false).action)
        }
    }

    @Nested
    @DisplayName("precedence")
    inner class PrecedenceTests {
        @Test
        fun `pre-finals wins over the high-water check when both are due`() {
            val d = decide(skillPoints = 9999, highWaterThreshold = 350, day = PRE_FINALS_DAY)
            assertEquals(SkillCheckTrigger.SCENARIO_FINALS, d.trigger)
            assertEquals(PLAN_PRE_FINALS, d.planKey)
        }

        @Test
        fun `pre-finals wins even when the high-water plan is disabled (no breakpoint on day 72)`() {
            // Order matters: the original checked pre-finals first, so a day-72 threshold hit with a
            // disabled plan buys pre-finals rather than stopping the bot.
            val d = decide(skillPoints = 9999, day = PRE_FINALS_DAY, highWaterPlanEnabled = false)
            assertEquals(SkillCheckAction.RUN_PLAN, d.action)
            assertEquals(SkillCheckTrigger.SCENARIO_FINALS, d.trigger)
        }

        @Test
        fun `once pre-finals is handled, day 72 falls through to the high-water check`() {
            val d = decide(skillPoints = 9999, highWaterThreshold = 350, day = PRE_FINALS_DAY, alreadyHandledPreFinals = true)
            assertEquals(SkillCheckAction.RUN_PLAN, d.action)
            assertEquals(SkillCheckTrigger.HIGH_WATER, d.trigger)
        }
    }

    @Nested
    @DisplayName("decision shape")
    inner class ShapeTests {
        @Test
        fun `NONE never names a trigger or a plan`() {
            val d = decide(skillPoints = 0)
            assertEquals(SkillCheckAction.NONE, d.action)
            assertNull(d.trigger)
            assertNull(d.planKey)
        }

        @Test
        fun `RUN_PLAN always names both a trigger and a plan`() {
            for (d in listOf(decide(skillPoints = 9999), decide(day = PRE_FINALS_DAY))) {
                assertEquals(SkillCheckAction.RUN_PLAN, d.action)
                assertEquals(true, d.trigger != null, "RUN_PLAN must name a trigger")
                assertEquals(true, d.planKey != null, "RUN_PLAN must name a plan")
            }
        }

        @Test
        fun `the plan key always matches its trigger`() {
            assertEquals(PLAN_SKILL_POINT_CHECK, decide(skillPoints = 9999).planKey)
            assertEquals(PLAN_PRE_FINALS, decide(day = PRE_FINALS_DAY).planKey)
        }
    }

    @Nested
    @DisplayName("long-goal recovery trigger")
    inner class LongGoalRecoveryTests {
        private fun decideAll(
            longGoalRecoveryDue: Boolean = true,
            criticalRaceDue: Boolean = false,
            affordableSkillDue: Boolean = false,
            skillPoints: Int = 200,
            highWaterThreshold: Int = 1000,
            highWaterPlanEnabled: Boolean = true,
            alreadyHandledHighWater: Boolean = false,
            day: Int = 54,
        ) = decideSkillCheck(
            skillPoints = skillPoints,
            highWaterThreshold = highWaterThreshold,
            enableSkillPointCheck = true,
            highWaterPlanEnabled = highWaterPlanEnabled,
            alreadyHandledHighWater = alreadyHandledHighWater,
            day = day,
            preFinalsPlanEnabled = true,
            alreadyHandledPreFinals = false,
            criticalRaceDue = criticalRaceDue,
            affordableSkillDue = affordableSkillDue,
            longGoalRecoveryDue = longGoalRecoveryDue,
        )

        @Test
        fun `a due long goal runs the skillPointCheck plan below the user's threshold`() {
            val d = decideAll(skillPoints = 200, highWaterThreshold = 1000)
            assertEquals(SkillCheckAction.RUN_PLAN, d.action)
            assertEquals(SkillCheckTrigger.LONG_GOAL_RECOVERY, d.trigger)
            assertEquals(PLAN_SKILL_POINT_CHECK, d.planKey)
        }

        @Test
        fun `pre-finals still wins, the long goal beats critical, affordable and high water`() {
            assertEquals(SkillCheckTrigger.SCENARIO_FINALS, decideAll(day = PRE_FINALS_DAY).trigger)
            assertEquals(SkillCheckTrigger.LONG_GOAL_RECOVERY, decideAll(criticalRaceDue = true, affordableSkillDue = true, skillPoints = 5000).trigger)
            assertEquals(SkillCheckTrigger.CRITICAL_RACE, decideAll(longGoalRecoveryDue = false, criticalRaceDue = true).trigger)
        }

        @Test
        fun `a disabled plan disables it and never turns it into a breakpoint stop`() {
            assertEquals(SkillCheckAction.NONE, decideAll(highWaterPlanEnabled = false, skillPoints = 200).action)
            val atThreshold = decideAll(highWaterPlanEnabled = false, skillPoints = 1000)
            assertEquals(SkillCheckAction.BREAKPOINT_STOP, atThreshold.action)
            assertEquals(SkillCheckTrigger.HIGH_WATER, atThreshold.trigger, "the stop stays the high-water behavior")
        }

        @Test
        fun `manual high-water decisions are unchanged when no long goal is due`() {
            for (sp in listOf(0, 349, 350, 999, 1000, 4000)) {
                for (handled in listOf(false, true)) {
                    for (planEnabled in listOf(false, true)) {
                        for (day in listOf(30, 54, PRE_FINALS_DAY)) {
                            val legacy =
                                decideSkillCheck(
                                    skillPoints = sp,
                                    highWaterThreshold = 1000,
                                    enableSkillPointCheck = true,
                                    highWaterPlanEnabled = planEnabled,
                                    alreadyHandledHighWater = handled,
                                    day = day,
                                    preFinalsPlanEnabled = true,
                                    alreadyHandledPreFinals = false,
                                )
                            val now = decideAll(longGoalRecoveryDue = false, skillPoints = sp, highWaterPlanEnabled = planEnabled, alreadyHandledHighWater = handled, day = day)
                            assertEquals(legacy, now, "sp=$sp handled=$handled plan=$planEnabled day=$day")
                        }
                    }
                }
            }
        }

        @Test
        fun `the trigger does not arm recovery injection for other manual sessions`() {
            for (objective in SkillSpendObjective.entries) {
                assertFalse(allowsRecoveryInjection(SkillSpendMode.MANUAL, objective, TrackDistance.LONG), objective.name)
            }
        }
    }

    @Nested
    @DisplayName("Grandmasters high-water hold and velocity ramp re-arm")
    inner class GrandmastersHighWaterTests {
        private fun threshold(
            global: Int = 950,
            day: Int = 20,
            scenario: String = GrandmastersScenario.KEY,
            ramp: Boolean = true,
            plan: Boolean = true,
            complete: Boolean = false,
        ) = effectiveHighWaterThreshold(
            globalThreshold = global,
            scenario = scenario,
            day = day,
            velocityRampEnabled = ramp,
            highWaterPlanEnabled = plan,
            midCareerVelocityRampComplete = complete,
        )

        @Test
        fun `an incomplete ramp opens and confirms early for manual and adaptive but never raises a lower threshold`() {
            for ((global, expected) in listOf(950 to 500, 1000 to 500, 350 to 350)) {
                val bar = threshold(global)
                assertEquals(expected, bar)
                assertEquals(SkillCheckAction.NONE, decide(expected - 1, bar).action)
                assertEquals(SkillPointConfirmation.REJECTED, confirmHighWater(expected - 1, bar))
                assertEquals(SkillPointConfirmation.UNREADABLE, confirmHighWater(SKILL_POINTS_UNREADABLE, bar))
                for (sp in listOf(expected, 520, 949, global)) {
                    val decision = decide(sp, bar)
                    assertEquals(SkillCheckAction.RUN_PLAN, decision.action)
                    assertEquals(SkillCheckTrigger.HIGH_WATER, decision.trigger)
                    assertEquals(SkillPointConfirmation.CONFIRMED, confirmHighWater(sp, bar))
                }
                assertEquals(SkillCheckAction.NONE, decide(expected, bar, enableSkillPointCheck = false).action)
            }
        }

        @Test
        fun `disabled plan keeps both the breakpoint and its fresh confirmation at the global threshold`() {
            for (global in listOf(950, 1000)) {
                val bar = threshold(global, plan = false)
                assertEquals(global, bar)
                for (sp in listOf(500, 949, global - 1)) {
                    assertEquals(SkillCheckAction.NONE, decide(sp, bar, highWaterPlanEnabled = false).action)
                    assertEquals(SkillPointConfirmation.REJECTED, confirmHighWater(sp, bar))
                }
                assertEquals(SkillCheckAction.BREAKPOINT_STOP, decide(global, bar, highWaterPlanEnabled = false).action)
                assertEquals(SkillPointConfirmation.CONFIRMED, confirmHighWater(global, bar))
            }
        }

        @Test
        fun `only an active GM ramp on an observed mid-career day changes the resolved threshold`() {
            for (global in listOf(350, 950, 1000)) {
                for (scenario in listOf("URA Finale", "Unity Cup", "Trackblazer", "Grand Concert")) {
                    assertEquals(global, threshold(global, scenario = scenario))
                }
                for (day in listOf(-1, 0, 73, 74, 75, 76, 77, 78)) assertEquals(global, threshold(global, day))
                assertEquals(global, threshold(global, ramp = false))
                assertEquals(global, threshold(global, complete = true))
            }
            assertEquals(500, threshold(day = 1))
            assertEquals(500, threshold(day = 72))
            assertEquals(SkillCheckTrigger.SCENARIO_FINALS, decide(500, threshold(day = 72), day = 72).trigger)
            assertEquals(SkillCheckTrigger.HIGH_WATER, decide(500, threshold(day = 72), day = 72, alreadyHandledPreFinals = true).trigger)
            assertEquals(425, effectiveHighWaterThreshold(950, GrandmastersScenario.KEY, 20, true, true, false, rampThreshold = 425))
        }

        @Test
        fun `zero and partial buys staying above the ramp bar wait six turns or cross the discount cutoff once`() {
            fun atCutoff(last: Int, today: Int) =
                shouldRearmGrandmastersVelocityRamp(true, GrandmastersScenario.KEY, today, last, false, 505, threshold(day = today))
            assertEquals(true, atCutoff(35, 36))
            assertEquals(false, atCutoff(36, 37))
            for (sp in listOf(520, 505)) {
                var lastCheck = 20
                val reopened = mutableListOf<Int>()
                for (day in 21..42) {
                    val bar = threshold(day = day)
                    val rearm =
                        shouldRearmGrandmastersVelocityRamp(
                            alreadyHandledHighWater = true,
                            scenario = GrandmastersScenario.KEY,
                            day = day,
                            lastRampCheckDay = lastCheck,
                            rampComplete = false,
                            skillPoints = sp,
                            highWaterThreshold = bar,
                        )
                    val decision = decide(sp, bar, alreadyHandledHighWater = !rearm, day = day)
                    if (decision.action == SkillCheckAction.RUN_PLAN) {
                        reopened += day
                        lastCheck = day
                    }
                }
                assertEquals(listOf(26, 32, 36, 42), reopened, "remaining SP: $sp")
            }
        }

        @Test
        fun `suppressHighWaterPlan holds HIGH_WATER RUN_PLAN while preserving BREAKPOINT_STOP and other triggers`() {
            val held =
                decideSkillCheck(
                    skillPoints = 1500,
                    highWaterThreshold = 500,
                    enableSkillPointCheck = true,
                    highWaterPlanEnabled = true,
                    alreadyHandledHighWater = false,
                    day = 73,
                    preFinalsPlanEnabled = false,
                    alreadyHandledPreFinals = false,
                    suppressHighWaterPlan = true,
                )
            assertEquals(SkillCheckAction.NONE, held.action)

            val breakpoint =
                decideSkillCheck(
                    skillPoints = 1500,
                    highWaterThreshold = 500,
                    enableSkillPointCheck = true,
                    highWaterPlanEnabled = false,
                    alreadyHandledHighWater = false,
                    day = 73,
                    preFinalsPlanEnabled = false,
                    alreadyHandledPreFinals = false,
                    suppressHighWaterPlan = true,
                )
            assertEquals(SkillCheckAction.BREAKPOINT_STOP, breakpoint.action)

            val longGoal =
                decideSkillCheck(
                    skillPoints = 1500,
                    highWaterThreshold = 500,
                    enableSkillPointCheck = true,
                    highWaterPlanEnabled = true,
                    alreadyHandledHighWater = false,
                    day = 54,
                    preFinalsPlanEnabled = false,
                    alreadyHandledPreFinals = false,
                    longGoalRecoveryDue = true,
                    suppressHighWaterPlan = true,
                )
            assertEquals(SkillCheckTrigger.LONG_GOAL_RECOVERY, longGoal.trigger)
        }

        @Test
        fun `GM Finale turns 73 to 77 hold HIGH_WATER only when careerComplete is enabled and scenario is Grandmasters`() {
            for (day in 73..77) {
                assertEquals(true, shouldSuppressGrandmastersHighWater(GrandmastersScenario.KEY, day, careerCompletePlanEnabled = true, midCareerVelocityRampComplete = false), "GM day $day")
                assertEquals(false, shouldSuppressGrandmastersHighWater(GrandmastersScenario.KEY, day, careerCompletePlanEnabled = false, midCareerVelocityRampComplete = false), "GM day $day without careerComplete")
                assertEquals(false, shouldSuppressGrandmastersHighWater(GrandmastersScenario.KEY, day, careerCompletePlanEnabled = false, midCareerVelocityRampComplete = true), "GM day $day without careerComplete when ramp is complete")
                assertEquals(false, shouldSuppressGrandmastersHighWater("URA Finale", day, careerCompletePlanEnabled = true, midCareerVelocityRampComplete = true), "non-GM day $day")
            }
            assertEquals(false, shouldSuppressGrandmastersHighWater(GrandmastersScenario.KEY, 72, careerCompletePlanEnabled = true, midCareerVelocityRampComplete = false))
            assertEquals(true, shouldSuppressGrandmastersHighWater(GrandmastersScenario.KEY, 40, careerCompletePlanEnabled = true, midCareerVelocityRampComplete = true))
            assertEquals(false, shouldSuppressGrandmastersHighWater(GrandmastersScenario.KEY, 40, careerCompletePlanEnabled = true, midCareerVelocityRampComplete = true, velocityRampEnabled = false))
        }

        @Test
        fun `GM Finale hold follows careerCompletePlanEnabled even when velocityRampEnabled is false`() {
            assertEquals(
                true,
                shouldSuppressGrandmastersHighWater(
                    scenario = GrandmastersScenario.KEY,
                    day = 75,
                    careerCompletePlanEnabled = true,
                    midCareerVelocityRampComplete = false,
                    velocityRampEnabled = false,
                ),
            )
        }

        @Test
        fun `incomplete GM velocity ramp re-arms after cooldown or cutoff day without spamming every turn`() {
            assertEquals(
                false,
                shouldRearmGrandmastersVelocityRamp(
                    alreadyHandledHighWater = true,
                    scenario = GrandmastersScenario.KEY,
                    day = 23,
                    lastRampCheckDay = 20,
                    rampComplete = false,
                    skillPoints = 600,
                    highWaterThreshold = 500,
                ),
            )
            assertEquals(
                true,
                shouldRearmGrandmastersVelocityRamp(
                    alreadyHandledHighWater = true,
                    scenario = GrandmastersScenario.KEY,
                    day = 26,
                    lastRampCheckDay = 20,
                    rampComplete = false,
                    skillPoints = 600,
                    highWaterThreshold = 500,
                ),
            )
            assertEquals(
                true,
                shouldRearmGrandmastersVelocityRamp(
                    alreadyHandledHighWater = true,
                    scenario = GrandmastersScenario.KEY,
                    day = 36,
                    lastRampCheckDay = 33,
                    rampComplete = false,
                    skillPoints = 600,
                    highWaterThreshold = 500,
                ),
                "crossing the discount cutoff day re-arms immediately",
            )
            assertEquals(
                false,
                shouldRearmGrandmastersVelocityRamp(
                    alreadyHandledHighWater = true,
                    scenario = GrandmastersScenario.KEY,
                    day = 45,
                    lastRampCheckDay = 30,
                    rampComplete = true,
                    skillPoints = 1200,
                    highWaterThreshold = 500,
                ),
            )
            assertEquals(
                false,
                shouldRearmGrandmastersVelocityRamp(
                    alreadyHandledHighWater = true,
                    scenario = GrandmastersScenario.KEY,
                    day = 73,
                    lastRampCheckDay = 30,
                    rampComplete = false,
                    skillPoints = 1200,
                    highWaterThreshold = 500,
                ),
            )
            assertEquals(
                false,
                shouldRearmGrandmastersVelocityRamp(
                    alreadyHandledHighWater = true,
                    scenario = GrandmastersScenario.KEY,
                    day = 36,
                    lastRampCheckDay = 33,
                    rampComplete = false,
                    skillPoints = 600,
                    highWaterThreshold = 500,
                    velocityRampEnabled = false,
                ),
                "disabled velocity ramp never re-arms on the discount cutoff day",
            )
        }

        @Test
        fun `GM long-goal recovery skips Deep Breaths when Guts-adjusted Stamina already clears the race floor`() {
            // Kikuka Sho (3000m, unassisted floor 300): 344 Sta / 614 Gut -> eff 410 skips recovery.
            assertEquals(true, shouldSkipLongGoalRecoveryForStamina(GrandmastersScenario.KEY, 3000, stamina = 344, guts = 614))
            // Raw Stamina below 300 cleared by Guts credit (250 Sta / 600 Gut -> eff 250 + 62 = 312 >= 300).
            assertEquals(true, shouldSkipLongGoalRecoveryForStamina(GrandmastersScenario.KEY, 3000, stamina = 250, guts = 600))
            // Under-stamina build (220 Sta / 300 Gut -> eff 220 < 300) keeps recovery safety net.
            assertEquals(false, shouldSkipLongGoalRecoveryForStamina(GrandmastersScenario.KEY, 3000, stamina = 220, guts = 300))
            // Unread stamina (0 or -1) fails closed and keeps recovery.
            assertEquals(false, shouldSkipLongGoalRecoveryForStamina(GrandmastersScenario.KEY, 3000, stamina = 0, guts = 900))
            assertEquals(false, shouldSkipLongGoalRecoveryForStamina(GrandmastersScenario.KEY, 3000, stamina = -1, guts = 900))

            // Tenno Sho Spring (3200m, unassisted floor 550): 538 Sta / 991 Gut -> eff 688 skips; 380 Sta / 600 Gut -> eff 442 keeps.
            assertEquals(true, shouldSkipLongGoalRecoveryForStamina(GrandmastersScenario.KEY, 3200, stamina = 538, guts = 991))
            assertEquals(false, shouldSkipLongGoalRecoveryForStamina(GrandmastersScenario.KEY, 3200, stamina = 380, guts = 600))

            // Non-Grandmasters scenarios stay untouched.
            assertEquals(false, shouldSkipLongGoalRecoveryForStamina("URA Finale", 3000, stamina = 700, guts = 900))
            assertEquals(false, shouldSkipLongGoalRecoveryForStamina("Grand Concert", 3200, stamina = 700, guts = 900))
        }
    }
}
