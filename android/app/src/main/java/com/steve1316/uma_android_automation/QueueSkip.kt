package com.steve1316.uma_android_automation

/** Launch stops that belong to one trainee: another trainee's career can start. Any other stop (TP, deck setup, Veterans, connection) would stop the next trainee the same way. */
internal val TRAINEE_SKIP_REASON_KEYS: Set<String> = setOf("TRAINEE_IN_DECK", "TRAINEE_ONLY_OTHER_OUTFIT", "TRAINEE_NOT_FOUND")

/** Launch stops refused on the Final Confirmation screen before Start Career: no career is in the slot. */
internal val FINAL_CONFIRMATION_REFUSAL_KEYS: Set<String> = setOf("FINAL_CONFIRMATION_MODE_UNVERIFIED", "GRAND_CONCERT_SCREEN_UNSUPPORTED")

/** Launch refusals before any career enters the game's slot (Final Confirmation refusals, pre-launch TP refusals, and full Veteran roster). */
internal val PRE_CAREER_LAUNCH_REFUSAL_KEYS: Set<String> =
    FINAL_CONFIRMATION_REFUSAL_KEYS +
        setOf("TP_EMPTY", "TP_RESTORE_CAP", "TP_NO_RESTORE_ITEM", "TP_CARATS_NOT_ALLOWED", "VETERAN_ROSTER_FULL")

/** Career setup screens: the game opens them only while its career slot is empty (a career in the slot shows Continue Career instead). */
internal val CAREER_SETUP_SCREENS: Set<String> =
    setOf(
        "SCENARIO_SELECT",
        "TRAINEE_SELECT_SCREEN",
        "LEGACY_SELECT_SCREEN",
        "SUPPORT_DECK_SCREEN",
        "PRE_RUN_CONFIRMATION",
        "TP_RESTORE_DIALOG",
        "RECOVER_TP_QUANTITY",
        "VETERAN_UMAMUSUME_MAX",
    )

/**
 * A failed launch navigation that stopped on a career setup screen before Start Career started a
 * career leaves no career in the slot, whatever the queue expected. Once Start Career was tapped
 * (unless a pre-career launch refusal or insufficient-TP prompt blocked it), a failure while still
 * on PRE_RUN_CONFIRMATION may already have started the career and keeps it reported as in flight.
 */
internal fun navigationLeftCareer(careerExpected: Boolean, nav: NavigationResult): Boolean =
    nav.reasonKey !in PRE_CAREER_LAUNCH_REFUSAL_KEYS &&
        (nav.careerStartTapped || (careerExpected && nav.lastDetectedState !in CAREER_SETUP_SCREENS))

internal enum class UnplayableRunStep {
    SKIP,

    /** Without a rotation every run is the same trainee and would stop the same way. */
    HALT,
}

internal fun unplayableRunStep(reasonKey: String, rotationEnabled: Boolean): UnplayableRunStep? =
    when {
        reasonKey !in TRAINEE_SKIP_REASON_KEYS -> null
        rotationEnabled -> UnplayableRunStep.SKIP
        else -> UnplayableRunStep.HALT
    }

/** Stops at the first Back not found; waits out transient loading frames without pressing Back. */
internal fun backOutOfLaunch(
    isHome: () -> Boolean,
    pressBack: () -> Boolean,
    settle: () -> Unit,
    maxBacks: Int,
    isLoading: () -> Boolean = { false },
    waitLoading: () -> Unit = settle,
    maxLoadingWaits: Int = LAUNCH_BACK_OUT_LOADING_MAX_WAITS,
): Boolean {
    fun probeHomeAfterLoading(): Boolean {
        if (isHome()) return true
        var waits = 0
        while (isLoading() && waits < maxLoadingWaits) {
            waitLoading()
            waits++
            if (isHome()) return true
        }
        return false
    }
    repeat(maxBacks) {
        if (probeHomeAfterLoading()) return true
        if (!pressBack()) return false
        settle()
    }
    return probeHomeAfterLoading()
}

/** Back presses from the furthest launch screen a trainee stop leaves (Final Confirmation) to Home, with one to spare. */
internal const val LAUNCH_BACK_OUT_MAX_PRESSES = 6

/** Bounded polls while waiting for a loading transition to settle during [backOutOfLaunch]. */
internal const val LAUNCH_BACK_OUT_LOADING_MAX_WAITS = 5
