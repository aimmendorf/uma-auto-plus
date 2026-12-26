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

/** Always read the incoming preset, not merged settings: omitted axes must clear the previous course. */
export function presetCourseOf(settings: unknown) {
    const skills = (settings as { skills?: Record<string, unknown> } | null)?.skills
    const axis = (value: unknown, choices: string[]) => (typeof value === "string" && choices.includes(value) ? value : "any")
    const track = skills?.preferredTrackId
    return {
        preferredCourseRotation: axis(skills?.preferredCourseRotation, ["right", "left"]),
        preferredGroundCondition: axis(skills?.preferredGroundCondition, ["firm", "good", "soft", "heavy"]),
        preferredSeason: axis(skills?.preferredSeason, ["spring", "summer", "fall", "winter"]),
        preferredWeather: axis(skills?.preferredWeather, ["sunny", "cloudy", "rainy", "snowy"]),
        preferredDistanceStandard: axis(skills?.preferredDistanceStandard, ["standard", "non_standard"]),
        preferredTrackId: typeof track === "number" && Number.isInteger(track) && track > 0 && track <= 2_147_483_647 ? track : 0,
    }
}

export const COURSE_KEYS = Object.keys(presetCourseOf(null)) as (keyof ReturnType<typeof presetCourseOf>)[]
