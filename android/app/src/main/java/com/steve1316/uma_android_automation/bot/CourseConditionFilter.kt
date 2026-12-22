package com.steve1316.uma_android_automation.bot

import com.steve1316.uma_android_automation.types.SkillData
import com.steve1316.uma_android_automation.types.TrackDistance
import com.steve1316.uma_android_automation.types.TrackSurface

/** Reject only when every branch of a required clause contradicts a known course axis. */
internal class CourseConditionFilter private constructor(private val axes: Map<String, Int>) {
    companion object {
        val ANY = CourseConditionFilter(emptyMap())
        private val comparison = Regex("""([a-z_]+)\s*(==|!=|>=|<=|>|<)\s*(-?\d+)""")

        fun fromSettings(
            rotation: String = "any",
            groundCondition: String = "any",
            season: String = "any",
            weather: String = "any",
            distanceStandard: String = "any",
            trackId: Int = 0,
        ): CourseConditionFilter {
            val axes = mutableMapOf<String, Int>()
            fun axis(key: String, value: String, vararg tokens: String) {
                val index = tokens.indexOf(value)
                if (index >= 0) axes[key] = index + 1
            }
            axis("rotation", rotation, "right", "left")
            axis("ground_condition", groundCondition, "firm", "good", "soft", "heavy")
            axis("season", season, "spring", "summer", "fall", "winter")
            axis("weather", weather, "sunny", "cloudy", "rainy", "snowy")
            when (distanceStandard) {
                "standard" -> axes["is_basis_distance"] = 1
                "non_standard" -> axes["is_basis_distance"] = 0
            }
            if (trackId > 0) axes["track_id"] = trackId
            return if (axes.isEmpty()) ANY else CourseConditionFilter(axes)
        }
    }

    fun allows(skill: SkillData, surface: TrackSurface?, distance: TrackDistance?): Boolean =
        allows(skill.condition, skill.precondition, surface, distance)

    fun allows(condition: String, precondition: String = "", surface: TrackSurface? = null, distance: TrackDistance? = null): Boolean {
        if (this === ANY) return true

        fun possible(atom: String): Boolean {
            val (key, op, value) = comparison.matchEntire(atom.trim())?.destructured ?: return true
            // The skill data uses one-based codes for these two enums.
            val actual = when (key) {
                "ground_type" -> surface?.ordinal?.plus(1)
                "distance_type" -> distance?.ordinal?.plus(1)
                else -> axes[key]
            } ?: return true
            val expected = value.toIntOrNull() ?: return true
            return when (op) {
                "==" -> actual == expected
                "!=" -> actual != expected
                ">=" -> actual >= expected
                "<=" -> actual <= expected
                ">" -> actual > expected
                "<" -> actual < expected
                else -> true
            }
        }

        fun satisfiable(clause: String) = clause.isBlank() || clause.split('@').any { branch -> branch.split('&').all(::possible) }
        return satisfiable(condition) && satisfiable(precondition)
    }
}
