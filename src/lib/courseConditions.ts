export interface CourseSelectOption {
    value: string
    label: string
}

export const COURSE_ROTATION_OPTIONS: readonly CourseSelectOption[] = [
    { value: "any", label: "Any" },
    { value: "right", label: "Right-Handed" },
    { value: "left", label: "Left-Handed" },
]

export const COURSE_SEASON_OPTIONS: readonly CourseSelectOption[] = [
    { value: "any", label: "Any" },
    { value: "spring", label: "Spring" },
    { value: "summer", label: "Summer" },
    { value: "fall", label: "Fall" },
    { value: "winter", label: "Winter" },
]

export const COURSE_GROUND_CONDITION_OPTIONS: readonly CourseSelectOption[] = [
    { value: "any", label: "Any" },
    { value: "firm", label: "Firm" },
    { value: "good", label: "Good" },
    { value: "soft", label: "Soft" },
    { value: "heavy", label: "Heavy" },
]

export const COURSE_WEATHER_OPTIONS: readonly CourseSelectOption[] = [
    { value: "any", label: "Any" },
    { value: "sunny", label: "Sunny" },
    { value: "cloudy", label: "Cloudy" },
    { value: "rainy", label: "Rainy" },
    { value: "snowy", label: "Snowy" },
]

export const COURSE_DISTANCE_STANDARD_OPTIONS: readonly CourseSelectOption[] = [
    { value: "any", label: "Any" },
    { value: "standard", label: "Standard (400m multiples)" },
    { value: "non_standard", label: "Non-Standard" },
]

/** Racecourse IDs matching `track_id` clauses in `src/data/skills.json` (0 = unrestricted). */
export const COURSE_TRACK_OPTIONS: readonly CourseSelectOption[] = [
    { value: "0", label: "Any" },
    { value: "10001", label: "Sapporo Racecourse" },
    { value: "10002", label: "Hakodate Racecourse" },
    { value: "10003", label: "Niigata Racecourse" },
    { value: "10004", label: "Fukushima Racecourse" },
    { value: "10005", label: "Nakayama Racecourse" },
    { value: "10006", label: "Tokyo Racecourse" },
    { value: "10007", label: "Chukyo Racecourse" },
    { value: "10008", label: "Kyoto Racecourse" },
    { value: "10009", label: "Hanshin Racecourse" },
    { value: "10010", label: "Kokura Racecourse" },
    { value: "10101", label: "Oi Racecourse" },
    { value: "10103", label: "Kawasaki Racecourse" },
    { value: "10104", label: "Funabashi Racecourse" },
    { value: "10105", label: "Morioka Racecourse" },
]

/** Valid non-zero racecourse IDs offered by `COURSE_TRACK_OPTIONS`. */
export const VALID_COURSE_TRACK_IDS: ReadonlySet<number> = new Set(
    COURSE_TRACK_OPTIONS.map((o) => Number(o.value)).filter((id) => Number.isInteger(id) && id > 0)
)

const labelFor = (options: readonly CourseSelectOption[], value: string): string | undefined => options.find((o) => o.value === value)?.label

/** Always read the incoming preset, not merged settings: omitted conditions must clear the previous course. */
export function presetCourseOf(settings: unknown) {
    const skills = (settings as { skills?: Record<string, unknown> } | null)?.skills
    const pick = (value: unknown, choices: string[]) => (typeof value === "string" && choices.includes(value) ? value : "any")
    const track = skills?.preferredTrackId
    return {
        preferredCourseRotation: pick(skills?.preferredCourseRotation, ["right", "left"]),
        preferredGroundCondition: pick(skills?.preferredGroundCondition, ["firm", "good", "soft", "heavy"]),
        preferredSeason: pick(skills?.preferredSeason, ["spring", "summer", "fall", "winter"]),
        preferredWeather: pick(skills?.preferredWeather, ["sunny", "cloudy", "rainy", "snowy"]),
        preferredDistanceStandard: pick(skills?.preferredDistanceStandard, ["standard", "non_standard"]),
        preferredTrackId: typeof track === "number" && Number.isInteger(track) && VALID_COURSE_TRACK_IDS.has(track) ? track : 0,
    }
}

export const COURSE_KEYS = Object.keys(presetCourseOf(null)) as (keyof ReturnType<typeof presetCourseOf>)[]

/** Formats active target course conditions for the startup settings log, or null when all conditions are Any. */
export function formatCourseConditionFiltersForLog(skills: unknown): string | null {
    const course = presetCourseOf({ skills })
    const parts: string[] = []
    if (course.preferredCourseRotation !== "any") {
        parts.push(`Turn Direction: ${labelFor(COURSE_ROTATION_OPTIONS, course.preferredCourseRotation) ?? course.preferredCourseRotation}`)
    }
    if (course.preferredSeason !== "any") {
        parts.push(`Season: ${labelFor(COURSE_SEASON_OPTIONS, course.preferredSeason) ?? course.preferredSeason}`)
    }
    if (course.preferredGroundCondition !== "any") {
        parts.push(`Track Condition: ${labelFor(COURSE_GROUND_CONDITION_OPTIONS, course.preferredGroundCondition) ?? course.preferredGroundCondition}`)
    }
    if (course.preferredWeather !== "any") {
        parts.push(`Weather: ${labelFor(COURSE_WEATHER_OPTIONS, course.preferredWeather) ?? course.preferredWeather}`)
    }
    if (course.preferredDistanceStandard !== "any") {
        parts.push(`Standard Distance: ${labelFor(COURSE_DISTANCE_STANDARD_OPTIONS, course.preferredDistanceStandard) ?? course.preferredDistanceStandard}`)
    }
    if (course.preferredTrackId > 0) {
        parts.push(`Racecourse: ${labelFor(COURSE_TRACK_OPTIONS, String(course.preferredTrackId)) ?? course.preferredTrackId}`)
    }
    return parts.length > 0 ? parts.join(", ") : null
}
