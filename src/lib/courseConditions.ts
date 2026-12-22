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
