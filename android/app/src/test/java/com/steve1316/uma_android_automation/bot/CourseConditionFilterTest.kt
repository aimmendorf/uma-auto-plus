package com.steve1316.uma_android_automation.bot

import com.steve1316.uma_android_automation.bot.SkillPlan.Companion.isRecoveryInjectionCandidate
import com.steve1316.uma_android_automation.bot.SkillPlan.Companion.knapsackTailAllows
import com.steve1316.uma_android_automation.bot.SkillPlan.Companion.matchesPreference
import com.steve1316.uma_android_automation.bot.campaigns.UraFinale
import com.steve1316.uma_android_automation.types.RunningStyle
import com.steve1316.uma_android_automation.types.SkillData
import com.steve1316.uma_android_automation.types.SkillList
import com.steve1316.uma_android_automation.types.SkillListEntry
import com.steve1316.uma_android_automation.types.TrackDistance
import com.steve1316.uma_android_automation.types.TrackSurface
import com.steve1316.uma_android_automation.types.Trainee
import java.io.File
import org.json.JSONObject
import org.junit.jupiter.api.Assertions.assertEquals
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

    @Nested
    inner class SkillPlanPurchaseTests {
        private val unsafe = Class.forName("sun.misc.Unsafe").getDeclaredField("theUnsafe").apply { isAccessible = true }.get(null)
        private val skills = JSONObject(source("src/data/skills.json"))

        private fun <T> allocate(type: Class<T>): T = type.cast(unsafe.javaClass.getMethod("allocateInstance", Class::class.java).invoke(unsafe, type))

        private fun put(target: Any, field: String, value: Any, owner: Class<*> = target.javaClass) =
            owner.getDeclaredField(field).apply { isAccessible = true }.set(target, value)

        private fun scan(name: String, id: Int): SkillListEntry {
            val row = skills.getJSONObject(name)
            assertEquals(id, row.getInt("id"))
            val data =
                SkillData(
                    id = row.getInt("id"),
                    name = row.getString("name_en"),
                    description = row.getString("desc_en"),
                    iconId = row.getInt("icon_id"),
                    cost = row.getInt("cost"),
                    evalPt = row.getInt("eval_pt"),
                    condition = row.getString("condition"),
                    precondition = row.getString("precondition"),
                    bIsInheritedUnique = row.getBoolean("inherited"),
                    communityTier = row.getInt("community_tier"),
                    upgrade = row.getInt("upgrade"),
                    downgrade = row.getInt("downgrade"),
                )
            return SkillListEntry(data, bIsVirtual = false).apply {
                setObtainedByScan(false)
                updateScreenPrice(90)
            }
        }

        // Purchases mutate entries, so give each strategy and rotation a fresh two-row shop.
        private fun purchases(method: String, strategy: SkillPlan.SpendingStrategy, course: CourseConditionFilter): Set<*> {
            val campaign = allocate(UraFinale::class.java)
            put(campaign, "trainee", Trainee(), Campaign::class.java)
            put(campaign, "skillSpendObjective", SkillSpendObjective.RANK, Campaign::class.java)
            val database = allocate(SkillDatabase::class.java)
            put(database, "skillUpgradeChains", emptyMap<String, List<String>>())
            val game = allocate(Game::class.java)
            put(game, "skillDatabase", database)
            val list = allocate(SkillList::class.java)
            put(list, "campaign", campaign)
            put(list, "entries", listOf(scan("Left-Handed ○", 200022), scan("Right-Handed ○", 200012)).associateBy { it.name })
            for (field in listOf("deadTapSkills", "ownedThisSession", "upgradeRowsLogged")) put(list, field, mutableSetOf<String>())
            val plan = allocate(SkillPlan::class.java)
            put(plan, "game", game)
            put(plan, "campaign", campaign)
            put(plan, "course", course)
            for (axis in listOf("RunningStyle", "TrackDistance", "TrackSurface")) put(plan, "skillSetting${axis}String", "no_preference")
            val settings = SkillPlan.SkillPlanSettings(true, strategy, false, false, emptyList())
            val pick = SkillPlan::class.java.getDeclaredMethod(method, SkillPlan.SkillPlanSettings::class.java, SkillList::class.java, List::class.java, Int::class.java)
            return (pick.apply { isAccessible = true }.invoke(plan, settings, list, emptyList<String>(), 500) as Map<*, *>).keys
        }

        private fun checkRotations(method: String, strategy: SkillPlan.SpendingStrategy) {
            assertEquals(setOf("Right-Handed ○"), purchases(method, strategy, CourseConditionFilter.fromSettings(rotation = "right")))
            assertEquals(setOf("Left-Handed ○"), purchases(method, strategy, CourseConditionFilter.fromSettings(rotation = "left")))
            assertEquals(setOf("Right-Handed ○", "Left-Handed ○"), purchases(method, strategy, CourseConditionFilter.ANY))
        }

        @Test
        fun `optimize skills buys only matching rotations`() = checkRotations("getSkillsToBuyOptimizeSkillsStrategy", SkillPlan.SpendingStrategy.OPTIMIZE_SKILLS)

        @Test
        fun `optimize rank buys only matching rotations`() = checkRotations("getSkillsToBuyOptimizeRankStrategy", SkillPlan.SpendingStrategy.OPTIMIZE_RANK)

        @Test
        fun `optimize knapsack buys only matching rotations`() = checkRotations("getSkillsToBuyOptimizeKnapsackStrategy", SkillPlan.SpendingStrategy.OPTIMIZE_KNAPSACK)
    }

    @Nested
    @DisplayName("SkillPlan wiring")
    inner class SkillPlanWiringTests {
        private val planSrc: String by lazy {
            source("android/app/src/main/java/com/steve1316/uma_android_automation/bot/SkillPlan.kt")
        }

        private fun methodBody(signature: String): String {
            val start = planSrc.indexOf(signature)
            assertTrue(start >= 0, "Missing $signature in SkillPlan.kt")
            val end = planSrc.indexOf("\n    }\n", start)
            assertTrue(end > start, "Missing closing brace for $signature in SkillPlan.kt")
            return planSrc.substring(start, end)
        }

        @Test
        fun `SkillPlan loads all six course settings into its live course filter`() {
            val fieldStart = planSrc.indexOf("private val course = CourseConditionFilter.fromSettings(")
            assertTrue(fieldStart >= 0, "SkillPlan must construct course from CourseConditionFilter.fromSettings")
            val fieldEnd = planSrc.indexOf("\n    )", fieldStart)
            assertTrue(fieldEnd > fieldStart)
            val init = planSrc.substring(fieldStart, fieldEnd)
            assertTrue(init.contains("""SettingsHelper.getStringSetting("skills", "preferredCourseRotation", "any")"""))
            assertTrue(init.contains("""SettingsHelper.getStringSetting("skills", "preferredGroundCondition", "any")"""))
            assertTrue(init.contains("""SettingsHelper.getStringSetting("skills", "preferredSeason", "any")"""))
            assertTrue(init.contains("""SettingsHelper.getStringSetting("skills", "preferredWeather", "any")"""))
            assertTrue(init.contains("""SettingsHelper.getStringSetting("skills", "preferredDistanceStandard", "any")"""))
            assertTrue(init.contains("""SettingsHelper.getIntSetting("skills", "preferredTrackId", 0)"""))
        }

        @Test
        fun `every live SkillPlan purchase and exhaustion path forwards the live course field`() {
            val inherited = methodBody("private fun getInheritedUniqueSkills(")
            assertTrue(inherited.contains("val axes = if (course === CourseConditionFilter.ANY) null else resolvePreferredAxes()"))
            assertTrue(inherited.contains("!course.allows(entry.skillData, axes.trackSurface, axes.trackDistance)"))
            assertTrue(inherited.contains("name !in skillPlanSettings.skillNames"))

            val recovery = methodBody("private fun getRecoveryInjectionSkills(")
            assertTrue(recovery.contains("isRecoveryInjectionCandidate(entry.skillData, axes.trackDistance, axes.runningStyle, axes.trackSurface, course)"))
            assertFalse(recovery.contains("CourseConditionFilter.ANY"))

            val optimizeSkills = methodBody("private fun getSkillsToBuyOptimizeSkillsStrategy(")
            assertTrue(optimizeSkills.contains("matchesPreference(entry.skillData, preferredTrackDistance, preferredRunningStyle, preferredTrackSurface, course)"))
            assertFalse(optimizeSkills.contains("CourseConditionFilter.ANY"))

            val optimizeRank = methodBody("private fun getSkillsToBuyOptimizeRankStrategy(")
            assertTrue(optimizeRank.contains("matchesPreference(entry.skillData, preferredTrackDistance, preferredRunningStyle, preferredTrackSurface, course)"))
            assertFalse(optimizeRank.contains("CourseConditionFilter.ANY"))

            val knapsack = methodBody("private fun getSkillsToBuyOptimizeKnapsackStrategy(")
            val tailRecord = knapsack.indexOf("if (course !== CourseConditionFilter.ANY) sessionCourseTail = tailFilter")
            val zeroBudgetReturn = knapsack.indexOf("if (availableSkillPoints <= 0) return result.toMap()")
            assertTrue(tailRecord in 0 until zeroBudgetReturn, "sessionCourseTail must be recorded before zero-budget early return")
            assertTrue(
                knapsack.contains("knapsackTailAllows(") &&
                    knapsack.substringAfter("knapsackTailAllows(").substringBefore(")").trimEnd().endsWith("course,"),
                "knapsack strategy must pass live course field into knapsackTailAllows",
            )

            val fallback = methodBody("private fun getSkillsToBuyCareerEndFallback(")
            assertTrue(fallback.contains("matchesPreference(entry.skillData, preferredTrackDistance, preferredRunningStyle, preferredTrackSurface, course)"))
            assertFalse(fallback.contains("CourseConditionFilter.ANY"))

            val remaining = methodBody("private fun buildRemainingCandidates(")
            assertTrue(remaining.contains("knapsackTailAllows(sessionCourseTail, entry.skillData, axes.trackDistance, axes.runningStyle, axes.trackSurface, course)"))
            assertFalse(remaining.contains("CourseConditionFilter.ANY"))

            val startBody = methodBody("fun start(skillPlanName: String")
            assertTrue(startBody.contains("sessionCourseTail = CareerEndTailFilter.PROFILE"))
        }
    }

    private fun source(relative: String): String {
        var dir: File? = File(System.getProperty("user.dir") ?: ".").absoluteFile
        repeat(8) {
            if (File(dir, relative).isFile) return File(dir, relative).readText().replace("\r\n", "\n")
            dir = dir?.parentFile
        }
        throw AssertionError("$relative not found from the test working directory")
    }
}
