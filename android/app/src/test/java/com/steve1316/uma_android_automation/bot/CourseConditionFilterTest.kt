package com.steve1316.uma_android_automation.bot

import com.steve1316.uma_android_automation.types.SkillData
import com.steve1316.uma_android_automation.types.TrackDistance
import com.steve1316.uma_android_automation.types.TrackSurface
import java.io.File
import org.json.JSONObject
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class CourseConditionFilterTest {
    private val target = CourseConditionFilter.fromSettings("right", "heavy", "spring", "rainy", "non_standard", 10008)

    @Test
    fun `all shipped skills are inert by default and only compatible branches survive the chosen course`() {
        val file = generateSequence(File(System.getProperty("user.dir"))) { it.parentFile }
            .map { File(it, "src/data/skills.json") }.first { it.isFile }
        val json = JSONObject(file.readText())
        val skills = json.keys().asSequence().associateWith { name ->
            val row = json.getJSONObject(name)
            SkillData(
                id = row.getInt("id"), name = name, description = row.getString("desc_en"), iconId = row.getInt("icon_id"),
                cost = row.getInt("cost"), evalPt = row.getInt("eval_pt"), condition = row.getString("condition"),
                precondition = row.getString("precondition"), bIsInheritedUnique = row.getBoolean("inherited"),
                communityTier = null, upgrade = null, downgrade = null,
            )
        }
        assertTrue(skills.size >= 895, "expected shipped skills catalog to contain at least 895 entries, got ${skills.size}")
        val inert = skills.values.count { CourseConditionFilter.ANY.allows(it, TrackSurface.TURF, TrackDistance.LONG) }
        val kept = skills.filterValues { target.allows(it, TrackSurface.TURF, TrackDistance.LONG) }.keys
        val rejected = skills.keys - kept
        println("skills.json: total=${skills.size} ANY=$inert target_kept=${kept.size} target_rejected=${rejected.size}")
        assertEquals(skills.size, inert)
        assertTrue(kept.size in 600 until skills.size, "expected course filter to keep a proper subset, got ${kept.size}/${skills.size}")
        val incompatible = listOf(
            "Left-Handed ○",
            "Summer Runner ○",
            "Fall Runner ○",
            "Winter Runner ○",
            "Sunny Days ○",
            "Cloudy Days ○",
            "Snowy Days ○",
            "Firm Conditions ○",
            "Maestro of the Mud",
            "Muddy ○",
            "Standard Distance ○",
            "Tokyo Racecourse ○",
            "Nakayama Racecourse ○",
            "Hanshin Racecourse ○",
            "Dreams Donned with Pride!",
        )
        val compatible = listOf(
            "Right-Handed ○",
            "Spring Runner ○",
            "Rainy Days ○",
            "Wet Conditions ○",
            "Non-Standard Distance ○",
            "Kyoto Racecourse ○",
            "Into High Gear!",
            "Professor of Curvature",
            "Straightaway Acceleration",
            "Swinging Maestro",
            "Beautiful Form",
            "A Warm Cup for You",
            "Ding Dong, Boo!",
        )
        assertEquals(emptySet<String>(), incompatible.toSet() - rejected)
        assertEquals(emptySet<String>(), compatible.toSet() - kept)
    }

    @Test
    fun `each clause needs its own possible branch and unknown atoms do not mask a contradiction`() {
        assertFalse(target.allows("phase>=2@hp_per<=70", "track_id==10005"))
        assertFalse(target.allows("rotation==2&unknown@season==3&always==1", "weather==3"))
        assertTrue(target.allows("rotation==2&season==3@phase>=1&weather==3", "track_id==10005@corner==1"))
        assertTrue(target.allows("", ""))
        assertTrue(target.allows("rotation=2&season==spring&track_id==999999999999&weather==1oops&future==42"))
        assertFalse(target.allows("rotation=2&season==3"))
        assertTrue(CourseConditionFilter.fromSettings(season = "spring").allows("track_id==7&ground_type==2&weather==4&distance_type==1"))
    }

    @Test
    fun `comparators handle equality boundaries and non-standard zero is not unset`() {
        for (op in listOf("==", ">=", "<=")) assertTrue(target.allows("is_basis_distance${op}0"), op)
        for (op in listOf("!=", ">", "<")) assertFalse(target.allows("is_basis_distance${op}0"), op)
        assertTrue(target.allows("weather>2&weather<4&weather!=1&ground_condition>=3&season<=2"))
        assertFalse(target.allows("weather>=4@season<=0@rotation!=1"))
        assertTrue(target.allows("ground_type==2&ground_condition==4", surface = TrackSurface.DIRT))
        assertFalse(target.allows("ground_type==2&ground_condition==4", surface = TrackSurface.TURF))
    }

    @Test
    fun `settings map game codes and invalid or missing fields leave the filter off`() {
        assertSame(CourseConditionFilter.ANY, CourseConditionFilter.fromSettings())
        assertSame(CourseConditionFilter.ANY, CourseConditionFilter.fromSettings("x", "x", "x", "x", "x", -1))
        fun checkAxis(key: String, values: List<String>, configure: (String) -> CourseConditionFilter) {
            values.forEachIndexed { index, token ->
                val code = index + 1
                assertTrue(configure(token).allows("$key==$code"), token)
                assertFalse(configure(token).allows("$key!=$code"), token)
            }
        }
        checkAxis("rotation", listOf("right", "left")) { CourseConditionFilter.fromSettings(rotation = it) }
        checkAxis("ground_condition", listOf("firm", "good", "soft", "heavy")) { CourseConditionFilter.fromSettings(groundCondition = it) }
        checkAxis("season", listOf("spring", "summer", "fall", "winter")) { CourseConditionFilter.fromSettings(season = it) }
        checkAxis("weather", listOf("sunny", "cloudy", "rainy", "snowy")) { CourseConditionFilter.fromSettings(weather = it) }
        assertFalse(CourseConditionFilter.fromSettings(distanceStandard = "standard").allows("is_basis_distance==0"))
        assertFalse(CourseConditionFilter.fromSettings(trackId = 17).allows("track_id!=17"))
    }
}
