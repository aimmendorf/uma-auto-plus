package com.steve1316.uma_android_automation.bot

import com.steve1316.uma_android_automation.bot.SkillPlan.Companion.isRecoveryInjectionCandidate
import com.steve1316.uma_android_automation.bot.SkillPlan.Companion.knapsackTailAllows
import com.steve1316.uma_android_automation.bot.SkillPlan.Companion.matchesPreference
import com.steve1316.uma_android_automation.types.RunningStyle
import com.steve1316.uma_android_automation.types.SkillData
import com.steve1316.uma_android_automation.types.TrackDistance
import com.steve1316.uma_android_automation.types.TrackSurface
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test

@DisplayName("CourseConditionFilter")
class CourseConditionFilterTest {
    private fun skill(
        name: String,
        condition: String,
        precondition: String = "",
        id: Int = 200001,
        iconId: Int = 10011,
        bIsInheritedUnique: Boolean = false,
    ): SkillData =
        SkillData(
            id = id,
            name = name,
            description = "",
            iconId = iconId,
            cost = 100,
            evalPt = 174,
            condition = condition,
            precondition = precondition,
            bIsInheritedUnique = bIsInheritedUnique,
            communityTier = null,
            upgrade = null,
            downgrade = null,
        )

    private val kyotoSpringFirmRightStandard =
        CourseConditionFilter.fromSettings(
            rotation = "right",
            groundCondition = "firm",
            season = "spring",
            weather = "sunny",
            distanceStandard = "standard",
            trackId = 10008,
        )

    @Nested
    @DisplayName("fromSettings and defaults")
    inner class FromSettingsTests {
        @Test
        fun `all-any settings return singleton ANY that allows every skill`() {
            val filter = CourseConditionFilter.fromSettings()
            assertSame(CourseConditionFilter.ANY, filter)
            assertTrue(filter.allows("rotation==2&season==4&track_id==10006", "weather==3"))
        }

        @Test
        fun `unknown or non-positive values are ignored`() {
            val filter =
                CourseConditionFilter.fromSettings(
                    rotation = "bogus",
                    groundCondition = "any",
                    season = "",
                    weather = "windy",
                    distanceStandard = "custom",
                    trackId = -1,
                )
            assertSame(CourseConditionFilter.ANY, filter)
        }
    }

    @Nested
    @DisplayName("Axis matching and clauses")
    inner class AxisMatchingTests {
        @Test
        fun `rotation matches right=1 and left=2`() {
            assertTrue(kyotoSpringFirmRightStandard.allows("rotation==1"))
            assertFalse(kyotoSpringFirmRightStandard.allows("rotation==2"))
            val left = CourseConditionFilter.fromSettings(rotation = "left")
            assertTrue(left.allows("rotation==2"))
            assertFalse(left.allows("rotation==1"))
        }

        @Test
        fun `ground_condition handles single atoms and Wet Conditions multi-branch OR`() {
            val wetConditions = "ground_condition==2@ground_condition==3@ground_condition==4"
            assertTrue(kyotoSpringFirmRightStandard.allows("ground_condition==1"))
            assertFalse(kyotoSpringFirmRightStandard.allows(wetConditions))

            val soft = CourseConditionFilter.fromSettings(groundCondition = "soft")
            assertFalse(soft.allows("ground_condition==1"))
            assertTrue(soft.allows(wetConditions))
        }

        @Test
        fun `season handles Spring Runner dual-code OR and rejects other seasons`() {
            val springRunner = "season==1@season==5"
            assertTrue(kyotoSpringFirmRightStandard.allows(springRunner))
            assertFalse(kyotoSpringFirmRightStandard.allows("season==2"))
            assertFalse(kyotoSpringFirmRightStandard.allows("season==3"))
            assertFalse(kyotoSpringFirmRightStandard.allows("season==4"))

            val winter = CourseConditionFilter.fromSettings(season = "winter")
            assertFalse(winter.allows(springRunner))
            assertTrue(winter.allows("season==4"))
        }

        @Test
        fun `weather matches sunny=1 cloudy=2 rainy=3 snowy=4`() {
            assertTrue(kyotoSpringFirmRightStandard.allows("weather==1"))
            assertFalse(kyotoSpringFirmRightStandard.allows("weather==2"))
            assertFalse(kyotoSpringFirmRightStandard.allows("weather==3"))
            assertFalse(kyotoSpringFirmRightStandard.allows("weather==4"))
        }

        @Test
        fun `distanceStandard maps standard to 1 and non_standard to 0`() {
            assertTrue(kyotoSpringFirmRightStandard.allows("is_basis_distance==1"))
            assertFalse(kyotoSpringFirmRightStandard.allows("is_basis_distance==0"))

            val nonStandard = CourseConditionFilter.fromSettings(distanceStandard = "non_standard")
            assertTrue(nonStandard.allows("is_basis_distance==0"))
            assertFalse(nonStandard.allows("is_basis_distance==1"))
        }

        @Test
        fun `track_id handles Kyoto Racecourse, Sharp Turns OR list, and fallback branches`() {
            val sharpTurns = "track_id==10001@track_id==10002@track_id==10004@track_id==10010@track_id==10103@track_id==10104"
            assertTrue(kyotoSpringFirmRightStandard.allows("track_id==10008"))
            assertFalse(kyotoSpringFirmRightStandard.allows("track_id==10006"))
            assertFalse(kyotoSpringFirmRightStandard.allows(sharpTurns))

            val sapporo = CourseConditionFilter.fromSettings(trackId = 10001)
            assertTrue(sapporo.allows(sharpTurns))

            // Simple and Sturdy: branch 1 is Nakayama-only bonus, branch 2 works on any track.
            val simpleAndSturdy =
                "distance_type==4&running_style==3&is_lastspurt==1&order_rate>=40&track_id==10005" +
                    "@distance_type==4&running_style==3&is_lastspurt==1&order_rate>=40"
            assertTrue(kyotoSpringFirmRightStandard.allows(simpleAndSturdy, "", TrackSurface.TURF, TrackDistance.LONG))
        }

        @Test
        fun `precondition is enforced alongside condition`() {
            // Dreams Donned with Pride! requires track_id==10005 in precondition.
            val nakayamaPre = "track_id==10005"
            assertFalse(kyotoSpringFirmRightStandard.allows("phase>=2&corner!=0", nakayamaPre))
            val nakayama = CourseConditionFilter.fromSettings(trackId = 10005)
            assertTrue(nakayama.allows("phase>=2&corner!=0", nakayamaPre))

            // Into High Gear! has a non-Tokyo fallback branch in precondition.
            val intoHighGearPre = "phase>=1&slope==2&track_id==10006@phase>=1&slope==2"
            assertTrue(kyotoSpringFirmRightStandard.allows("slope==0@slope==1", intoHighGearPre))
        }

        @Test
        fun `supports inequality operators and leaves unknown runtime atoms permissive`() {
            assertTrue(kyotoSpringFirmRightStandard.allows("weather!=3&ground_condition<=2&season>=1&order_rate<=50"))
            assertFalse(kyotoSpringFirmRightStandard.allows("weather!=1"))
            assertFalse(kyotoSpringFirmRightStandard.allows("ground_condition>1"))
            assertFalse(kyotoSpringFirmRightStandard.allows("season<1"))
        }

        @Test
        fun `Muddy requires Dirt and Soft or Heavy on the same branch`() {
            val muddy = "ground_type==2&ground_condition==3@ground_type==2&ground_condition==4"
            val softFilter = CourseConditionFilter.fromSettings(groundCondition = "soft")
            assertFalse(softFilter.allows(muddy, "", TrackSurface.TURF, TrackDistance.MILE))
            assertTrue(softFilter.allows(muddy, "", TrackSurface.DIRT, TrackDistance.MILE))
        }
    }

    @Nested
    @DisplayName("SkillPlan integration")
    inner class SkillPlanIntegrationTests {
        @Test
        fun `matchesPreference rejects off-course green skills and allows matching ones`() {
            val springRunner = skill("Spring Runner ○", "season==1@season==5")
            val winterRunner = skill("Winter Runner ○", "season==4")
            val kyotoCourse = skill("Kyoto Racecourse ○", "track_id==10008")
            val tokyoCourse = skill("Tokyo Racecourse ○", "track_id==10006")

            assertTrue(matchesPreference(springRunner, TrackDistance.LONG, RunningStyle.PACE_CHASER, TrackSurface.TURF, kyotoSpringFirmRightStandard))
            assertFalse(matchesPreference(winterRunner, TrackDistance.LONG, RunningStyle.PACE_CHASER, TrackSurface.TURF, kyotoSpringFirmRightStandard))
            assertTrue(matchesPreference(kyotoCourse, TrackDistance.LONG, RunningStyle.PACE_CHASER, TrackSurface.TURF, kyotoSpringFirmRightStandard))
            assertFalse(matchesPreference(tokyoCourse, TrackDistance.LONG, RunningStyle.PACE_CHASER, TrackSurface.TURF, kyotoSpringFirmRightStandard))
        }

        @Test
        fun `matchesPreference accepts multi-branch distance skill when second branch matches`() {
            val mediumOrLong = skill("Dual Distance", "distance_type==3&season==1@distance_type==4&season==1")
            assertTrue(matchesPreference(mediumOrLong, TrackDistance.LONG, RunningStyle.PACE_CHASER, TrackSurface.TURF, kyotoSpringFirmRightStandard))
            assertFalse(matchesPreference(mediumOrLong, TrackDistance.MILE, RunningStyle.PACE_CHASER, TrackSurface.TURF, kyotoSpringFirmRightStandard))
        }

        @Test
        fun `knapsackTailAllows relaxes course only on ANY_SKILL and relaxes distance on RUNNING_STYLE`() {
            val winterLong = skill("Winter Long", "distance_type==4&season==4")
            val springMile = skill("Spring Mile", "distance_type==2&season==1")
            val winterMile = skill("Winter Mile", "distance_type==2&season==4")

            assertFalse(knapsackTailAllows(CareerEndTailFilter.PROFILE, winterLong, TrackDistance.LONG, RunningStyle.PACE_CHASER, TrackSurface.TURF, kyotoSpringFirmRightStandard))
            assertFalse(knapsackTailAllows(CareerEndTailFilter.PROFILE, springMile, TrackDistance.LONG, RunningStyle.PACE_CHASER, TrackSurface.TURF, kyotoSpringFirmRightStandard))

            // RUNNING_STYLE relaxes distance ("at any distance") while keeping surface, style, and course axes.
            assertTrue(knapsackTailAllows(CareerEndTailFilter.RUNNING_STYLE, springMile, TrackDistance.LONG, RunningStyle.PACE_CHASER, TrackSurface.TURF, kyotoSpringFirmRightStandard))
            assertFalse(knapsackTailAllows(CareerEndTailFilter.RUNNING_STYLE, winterLong, TrackDistance.LONG, RunningStyle.PACE_CHASER, TrackSurface.TURF, kyotoSpringFirmRightStandard))
            assertFalse(knapsackTailAllows(CareerEndTailFilter.RUNNING_STYLE, winterMile, TrackDistance.LONG, RunningStyle.PACE_CHASER, TrackSurface.TURF, kyotoSpringFirmRightStandard))

            // ANY_SKILL allows rating tail regardless of course filter.
            assertTrue(knapsackTailAllows(CareerEndTailFilter.ANY_SKILL, winterMile, TrackDistance.LONG, RunningStyle.PACE_CHASER, TrackSurface.TURF, kyotoSpringFirmRightStandard))
        }

        @Test
        fun `isRecoveryInjectionCandidate respects course filter`() {
            val matchingRecovery = skill("Spring Long Heal", "distance_type==4&season==1", id = 201231, iconId = 20021)
            val offSeasonRecovery = skill("Winter Long Heal", "distance_type==4&season==4", id = 201232, iconId = 20021)

            assertTrue(isRecoveryInjectionCandidate(matchingRecovery, TrackDistance.LONG, RunningStyle.PACE_CHASER, TrackSurface.TURF, kyotoSpringFirmRightStandard))
            assertFalse(isRecoveryInjectionCandidate(offSeasonRecovery, TrackDistance.LONG, RunningStyle.PACE_CHASER, TrackSurface.TURF, kyotoSpringFirmRightStandard))
            assertTrue(isRecoveryInjectionCandidate(offSeasonRecovery, TrackDistance.LONG, RunningStyle.PACE_CHASER, TrackSurface.TURF, CourseConditionFilter.ANY))
        }
    }
}
