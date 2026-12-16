package com.steve1316.uma_android_automation

import android.content.ContextWrapper
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import java.io.File

/**
 * Verifies that a fast Continue Career resume (where ButtonResume disappears within the 3 s settle
 * wait and [CareerLaunchNavigator.stepContinueCareerDialog] returns [CareerLaunchNavigator.TransitionResult.Success]
 * directly) carries `careerResumed = true` into the returned [NavigationResult], so callers such as
 * `Game.start` run the post-Resume dialog settle pass instead of skipping it.
 */
@DisplayName("Fast Continue Career resume exports careerResumed on NavigationResult")
class FastResumeNavigationResultTest {
    @Test
    fun `fast Resume returning TransitionResult Success exports careerResumed true on NavigationResult`() {
        val navigator = CareerLaunchNavigator(ContextWrapper(null))
        assertFalse(navigator.careerResumed)

        val transition =
            navigator.stepContinueCareerDialog(
                clickResume = { true },
                waitAfterClick = {},
                isResumeStillVisible = { false },
            )
        assertEquals(CareerLaunchNavigator.TransitionResult.Success, transition)
        assertTrue(navigator.careerResumed)

        val result =
            navigator.buildTransitionSuccessResult(
                CareerLaunchNavigator.LaunchScreenState.CONTINUE_CAREER_DIALOG.name,
            )
        assertTrue(result.success)
        assertEquals("CONTINUE_CAREER_DIALOG", result.lastDetectedState)
        assertTrue(result.careerResumed, "fast Resume Success result must carry careerResumed = true")
        assertFalse(result.careerLaunched)
    }

    @Test
    fun `slow Resume returning Continue still latches careerResumed while a fresh menu arrival leaves it false`() {
        val slowResumeNavigator = CareerLaunchNavigator(ContextWrapper(null))
        val slowStep =
            slowResumeNavigator.stepContinueCareerDialog(
                clickResume = { true },
                waitAfterClick = {},
                isResumeStillVisible = { true },
            )
        assertEquals(CareerLaunchNavigator.TransitionResult.Continue, slowStep)
        assertTrue(slowResumeNavigator.careerResumed)

        val failedClickNavigator = CareerLaunchNavigator(ContextWrapper(null))
        val failedStep =
            failedClickNavigator.stepContinueCareerDialog(
                clickResume = { false },
                waitAfterClick = {},
                isResumeStillVisible = { true },
            )
        assertTrue(failedStep is CareerLaunchNavigator.TransitionResult.Failed)
        assertTrue(failedClickNavigator.careerResumed, "seeing Continue Career proves an unfinished career is in the slot even when Resume tap fails")

        val freshNavigator = CareerLaunchNavigator(ContextWrapper(null))
        val freshResult =
            freshNavigator.buildTransitionSuccessResult(
                CareerLaunchNavigator.LaunchScreenState.ACTIVE_TRAINING_MENU.name,
            )
        assertTrue(freshResult.success)
        assertFalse(freshResult.careerResumed)
    }

    @Test
    fun `navigate delegates TransitionResult Success directly to buildTransitionSuccessResult`() {
        val src = loadNavigatorSource()
        val successBranch =
            src.substringAfter("when (transitionResult) {")
                .substringBefore("is TransitionResult.Continue ->")
        assertTrue(
            successBranch.contains("return buildTransitionSuccessResult(currentState.name)"),
            "navigate() must build its TransitionResult.Success NavigationResult through buildTransitionSuccessResult",
        )
    }

    private fun loadNavigatorSource(): String {
        var dir: File? = File(System.getProperty("user.dir") ?: ".").absoluteFile
        repeat(8) {
            val candidate = File(dir, "android/app/src/main/java/com/steve1316/uma_android_automation/CareerLaunchNavigator.kt")
            if (candidate.isFile) return candidate.readText().replace("\r\n", "\n")
            dir = dir?.parentFile
        }
        throw AssertionError("CareerLaunchNavigator.kt not found")
    }
}
