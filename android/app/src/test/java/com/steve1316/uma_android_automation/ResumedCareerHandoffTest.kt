package com.steve1316.uma_android_automation

import org.json.JSONObject
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import java.io.File

/**
 * A Continue Career Resume re-enters a career that already occupies the game's slot: it owes no
 * Trainee Select, hands the career to the campaign, and every halt after it says a career is in
 * flight. A frozen game that UMA Auto+ could not close is reported as such, with the player's fix.
 */
@DisplayName("Resuming a career in progress, and a game that froze")
class ResumedCareerHandoffTest {
    private fun repoFile(relative: String): File {
        var dir: File? = File(System.getProperty("user.dir") ?: ".").absoluteFile
        repeat(8) {
            if (File(dir, relative).isFile) return File(dir, relative)
            dir = dir?.parentFile
        }
        throw AssertionError("$relative not found from the test working directory")
    }

    private val main = "android/app/src/main/java/com/steve1316/uma_android_automation"

    private fun source(relative: String) = repoFile("$main/$relative").readText().replace("\r\n", "\n")

    private val navigator by lazy { source("CareerLaunchNavigator.kt") }
    private val startModule by lazy { source("StartModule.kt") }

    private fun block(text: String, start: String, end: String): String {
        val from = text.indexOf(start)
        assertTrue(from >= 0, "missing: $start")
        val to = text.indexOf(end, from + start.length)
        assertTrue(to > from, "missing end: $end")
        return text.substring(from, to)
    }

    @Nested
    @DisplayName("the Resume")
    inner class Resume {
        private val handler by lazy { block(navigator, "private fun handleContinueCareerDialog(): TransitionResult {", "private fun handleCareerSummary()") }

        @Test
        fun `a GOAL COMPLETE Next after Resume is no longer suppressed as a misread roster`() {
            // The 2026-09-28 failure: rotation on, Home seen, Resume, then GOAL COMPLETE read as POST_RUN_RESULTS.
            val pendingAtLaunch = RosterLivenessPolicy.rosterSelectionPending(finalizeToHome = false, rotationEnabled = true, singleRunTargetArmed = false)
            assertTrue(RosterLivenessPolicy.expectationActive(launchFlowEntered = true, rosterSelectionPending = pendingAtLaunch, careerLaunchInitiated = false), "the trap this fixes")
            assertTrue(handler.contains("rosterSelectionPending = false"), "a Resume must end the Trainee Select obligation")
            assertFalse(RosterLivenessPolicy.expectationActive(launchFlowEntered = true, rosterSelectionPending = false, careerLaunchInitiated = false))
        }

        @Test
        fun `the obligation ends and the resume is recorded as soon as the Resume tap lands, before any wait`() {
            assertTrue(handler.contains("clickResume = { ButtonResume.click(iu) }"))
            assertTrue(handler.contains("waitAfterClick = { waitSafe(3.0) }"))
            val click = handler.indexOf("if (clickResume()) {")
            val wait = handler.indexOf("waitAfterClick()", click)
            assertTrue(click >= 0 && wait > click)
            val beforeWait = handler.substring(click, wait)
            assertTrue(beforeWait.contains("rosterSelectionPending = false"))
            assertTrue(beforeWait.contains("careerResumed = true"))
        }

        @Test
        fun `the career goes to the campaign only once the Continue Career dialog is gone`() {
            assertTrue(handler.contains("isResumeStillVisible = { ButtonResume.check(iu) }"))
            val success = handler.indexOf("return TransitionResult.Success")
            assertTrue(success >= 0, "a Resume hands the career over")
            val guard = handler.lastIndexOf("if (!isResumeStillVisible()) {", success)
            assertTrue(guard in 0 until success, "Success only after the dialog is verified gone")
            assertTrue(handler.substring(success).contains("return TransitionResult.Continue"), "a dialog still shown is re-detected, not handed over")
        }

        @Test
        fun `a started-over launch keeps the resume, a new navigation clears it`() {
            val navigate = block(navigator, "fun navigate(", "pendingBetweenRunDialog = null")
            assertTrue(navigate.contains("if (!restartingLaunch) careerResumed = false\n        resumeHandoverPending = false\n        if (restartingLaunch) {"))
            assertEquals(1, Regex("careerResumed = false").findAll(navigator).count())
            assertEquals(1, Regex("\n        resumeHandoverPending = false\n").findAll(navigator).count(), "the handover never outlives its own pass")
        }

        @Test
        fun `after a Resume any screen but the dialog is handed over before a launch handler can act on it`() {
            val loop = block(navigator, "val detectedState =\n", "handleState(currentState, reuseLastLaunchSetup, autoFillSupports)")
            val guard = "if (shouldHandOverResumedCareer(resumeHandoverPending, detectedState, resumeInProgressCareerMode)) {"
            val at = loop.indexOf(guard)
            assertTrue(at >= 0, "the handover is checked on every detected screen")
            assertTrue(at < loop.indexOf("if (detectedState != LaunchScreenState.UNKNOWN) {"), "before stuck counting, unknown handling and any relaunch")
            val handover = loop.substring(at, loop.indexOf("}", at))
            assertTrue(handover.contains("return NavigationResult(success = true, lastDetectedState = detectedState.name, careerResumed = true)"))
            assertTrue(handler.contains("resumeHandoverPending = true"), "only a Resume arms it")
            assertEquals(1, Regex("resumeHandoverPending = true").findAll(navigator).count())
        }

        @Test
        fun `every navigation result carries the resume and careerStartTapped latches, interrupted ones included`() {
            val wrapper = block(startModule, "private fun navigateWithDeadline(", "/** Logs a failed [NavigationResult]")
            assertEquals(1, Regex("""navigator\.navigate\(""").findAll(wrapper).count())
            assertEquals(
                2,
                Regex("""\.copy\(careerResumed = navigator\.careerResumed, careerStartTapped = navigator\.careerStartTapped\)""").findAll(wrapper).count(),
                "the normal return and the interrupted results must both carry careerResumed and careerStartTapped",
            )
            val interrupted = wrapper.substring(wrapper.indexOf("} catch (e: InterruptedException) {"), wrapper.indexOf("} finally {"))
            assertTrue(interrupted.contains("            val result = when {\n"), "every branch of the interrupt result is one value")
            assertTrue(
                interrupted.trimEnd().endsWith("\n            noteStopByPlayer(result).copy(careerResumed = navigator.careerResumed, careerStartTapped = navigator.careerStartTapped)"),
                "the returned interrupt result carries both careerResumed and careerStartTapped",
            )
            assertEquals(3, Regex("NavigationResult\\(|stoppedNavigation\\(\\)").findAll(interrupted).count())
        }
    }

    @Nested
    @DisplayName("the halt after a Resume")
    inner class Halt {
        private val coldStart by lazy { block(startModule, "val navResult = navigateWithDeadline(coldStartReuse, coldStartNavigator", "} else if (coldStartNavigator != null) {") }
        private val betweenRuns by lazy { block(startModule, "val navResult = navigateWithDeadline(nextReuse, previousCareerComplete = careerFinished", "break") }

        @Test
        fun `a failed cold start that was resuming a career says a career is in flight`() {
            val failure = coldStart.substring(0, coldStart.indexOf("} else {"))
            assertTrue(failure.contains("queueHaltCareerInFlight = navigationLeftCareer(resumeReEntersCareer || navResult.careerResumed, navResult)"))
            assertTrue(failure.indexOf("queueHaltCareerInFlight") > failure.indexOf("if (navResult.lastDetectedState != \"STOPPED\") {"))
        }

        @Test
        fun `a cold start that resumed a career runs it as a career in flight`() {
            val success = coldStart.substring(coldStart.indexOf("} else {"))
            assertTrue(success.contains("if (navResult.careerResumed) resumeReEntersCareer = true"))
            val mark =
                "val runReEntersCareer =\n" +
                    "                        runEnteredWithCareerInFlight(\n" +
                    "                            (i == startFromRun && resumeReEntersCareer) || previousRunLeftCareer,\n" +
                    "                            i,\n" +
                    "                            startFromRun,\n" +
                    "                            coldStartConfirmedCareer,\n" +
                    "                        )\n" +
                    "                    nextRunCareerInFlight = runReEntersCareer"
            assertTrue(startModule.contains(mark))
        }

        @Test
        fun `a between-run Resume counts as a career left in the slot`() {
            assertTrue(betweenRuns.contains("if (navResult.careerResumed) previousRunLeftCareer = true"))
            assertTrue(betweenRuns.contains("queueHaltCareerInFlight = navigationLeftCareer(careerInSlot || navResult.careerResumed, navResult)"))
        }
    }

    @Nested
    @DisplayName("a game that froze")
    inner class FrozenGame {
        private fun report(kind: String, key: String? = null) =
            JSONObject()
                .put("kind", kind)
                .put("queueEnabled", true)
                .put("totalRuns", 3)
                .put("runReached", 1)
                .put("resumable", true)
                .apply { if (key != null) put("reasonKey", key) }

        private val frozen by lazy {
            listOf(
                report("GAME_UNRECOVERABLE"),
                report("RUN_HALTED", "GAME_UNRECOVERABLE"),
                report("LAUNCH_FAILED_BEFORE_RUN", "GAME_UNRECOVERABLE"),
                report("NAVIGATION_FAILED_BETWEEN_RUNS", "GAME_UNRECOVERABLE"),
            ).map { queueReportText(it) }
        }

        @Test
        fun `the reason says the game stayed stuck after a reopen try and how to close it, since the banner shows only the reason`() {
            for (text in frozen) {
                assertTrue(text.reason.contains("stayed on a screen the bot does not know"), text.reason)
                assertTrue(text.reason.contains("even after UMA Auto+ tried to reopen it"), text.reason)
                assertFalse(text.reason.contains("could not close it"), "the reopen ladder does close and restart the game")
                assertTrue(text.reason.contains("Close the game fully (swipe it away in Recent apps) and open it again."), text.reason)
            }
        }

        @Test
        fun `nothing claims the game was restarted or asks only to check it`() {
            for (text in frozen) {
                val all = "${text.title} ${text.reason} ${text.nextAction}"
                assertFalse(all.contains("restart", ignoreCase = true), all)
                assertFalse(all.contains("check it"), all)
                assertTrue(text.nextAction!!.contains("press Start", ignoreCase = true), all)
            }
        }
    }

    @Nested
    @DisplayName("a resume onto an event with choices")
    inner class EventChoices {
        private val handler by lazy { block(navigator, "private fun handleTapToContinue(): TransitionResult {", "\n    }\n") }
        private val campaign by lazy { source("bot/Campaign.kt") }

        @Test
        fun `visible choices hand the career to the campaign before any body tap`() {
            // 2026-09-29: resumed onto Air Shakur's "Both High and Low"; the body tap at (543,1301) picked choice 2.
            val guard = handler.indexOf("IconTrainingEventHorseshoe.check(iu, sourceBitmap = bitmap)")
            val tap = handler.indexOf("CoordinateTap.tap(")
            assertTrue(guard >= 0, "the choices check reads the frame just captured")
            assertTrue(tap > guard, "the check runs before the body tap")
            assertTrue(handler.substring(guard, tap).contains("return TransitionResult.Success"), "choices end navigation instead of tapping")
        }

        @Test
        fun `the Quick Mode Settings dialog is not handed over as an event`() {
            // Its four option rows match the same horseshoe glyph at 0.97-0.98 (skip_launch captures).
            val guard = handler.indexOf("IconTrainingEventHorseshoe.check(iu, sourceBitmap = bitmap)")
            val handover = handler.indexOf("return TransitionResult.Success", guard)
            assertTrue(handler.substring(guard, handover).contains("&&\n            !quickModeDialogPresent(SparkPixelSampler { x, y -> bitmap.getPixel(x, y) }.onScreen(ScreenBand.DIALOG, bitmap.width, bitmap.height))"))
        }

        @Test
        fun `only a career already in flight is handed over`() {
            val guardLine = handler.lines().first { it.contains("IconTrainingEventHorseshoe.check(") }
            for (flag in listOf("resumeInProgressCareerMode", "careerInFlightMode", "careerResumed")) {
                assertTrue(guardLine.contains(flag), "both resume entry paths and a Resume tap: $flag")
            }
        }

        @Test
        fun `a screen without choices is still body-tapped to advance`() {
            val tap = handler.indexOf("CoordinateTap.tap(")
            val after = handler.substring(tap)
            assertTrue(after.contains("return TransitionResult.Continue"), "plain dialogue and results keep advancing")
        }

        @Test
        fun `the campaign reads the event screen before its own body-tap recovery`() {
            val loop = campaign.indexOf("if (checkTrainingEventScreen()) {")
            val recovery = campaign.indexOf("recoverFromUnknownScreen(consecutiveUnknownScreenCount)")
            assertTrue(loop in 0 until recovery, "the handed-over event is picked, not tapped")
        }

        @Test
        fun `mid-career lobby recovery refuses fresh-career launch screens and never accepts a new launch`() {
            val refusedStates =
                setOf(
                    CareerLaunchNavigator.LaunchScreenState.SCENARIO_SELECT,
                    CareerLaunchNavigator.LaunchScreenState.TRAINEE_SELECT_SCREEN,
                    CareerLaunchNavigator.LaunchScreenState.LEGACY_SELECT_SCREEN,
                    CareerLaunchNavigator.LaunchScreenState.SUPPORT_DECK_SCREEN,
                    CareerLaunchNavigator.LaunchScreenState.PRE_RUN_CONFIRMATION,
                    CareerLaunchNavigator.LaunchScreenState.QUICK_MODE_PROMPT,
                    CareerLaunchNavigator.LaunchScreenState.TP_RESTORE_DIALOG,
                    CareerLaunchNavigator.LaunchScreenState.RECOVER_TP_QUANTITY,
                    CareerLaunchNavigator.LaunchScreenState.VETERAN_UMAMUSUME_MAX,
                )
            for (state in CareerLaunchNavigator.LaunchScreenState.entries) {
                val reason = CareerLaunchNavigator.resumeInProgressRefusalReason(state)
                if (state in refusedStates) {
                    assertEquals("CAREER_SLOT_EMPTY_MID_RUN", reason, "$state must be refused in resume-in-progress mode with its own reason key")
                } else {
                    assertEquals(null, reason, "$state must stay allowed in resume-in-progress mode")
                }
            }
            val handleState =
                navigator.substring(
                    navigator.indexOf("private fun handleState("),
                    navigator.indexOf("return when (state)", navigator.indexOf("private fun handleState(")),
                )
            assertTrue(
                handleState.contains("if (resumeInProgressCareerMode)") && handleState.contains("resumeInProgressRefusalReason(state)"),
                "handleState must refuse fresh-career setup screens before dispatching when resumeInProgressCareerMode is true",
            )
            val handoverBlock =
                navigator.substring(
                    navigator.indexOf("After a Resume the career belongs to the campaign:"),
                    navigator.indexOf("if (detectedState != LaunchScreenState.UNKNOWN)"),
                )
            assertTrue(
                handoverBlock.contains("shouldHandOverResumedCareer("),
                "resumeHandoverPending must delegate to shouldHandOverResumedCareer so setup screens after Resume are refused instead of handed over",
            )
            // Pure behavior checks for shouldHandOverResumedCareer: live lobby recovery refuses setup screens and Home,
            // while handing over real in-career screens.
            for (state in refusedStates + CareerLaunchNavigator.LaunchScreenState.HOME_SCREEN) {
                assertFalse(
                    CareerLaunchNavigator.shouldHandOverResumedCareer(
                        resumeHandoverPending = true,
                        detectedState = state,
                        resumeInProgressCareerMode = true,
                    ),
                    "live lobby recovery must not hand over $state as a resumed career",
                )
            }
            assertTrue(
                CareerLaunchNavigator.shouldHandOverResumedCareer(
                    resumeHandoverPending = true,
                    detectedState = CareerLaunchNavigator.LaunchScreenState.ACTIVE_TRAINING_MENU,
                    resumeInProgressCareerMode = true,
                ),
            )
            assertFalse(
                CareerLaunchNavigator.shouldHandOverResumedCareer(
                    resumeHandoverPending = true,
                    detectedState = CareerLaunchNavigator.LaunchScreenState.CONTINUE_CAREER_DIALOG,
                    resumeInProgressCareerMode = true,
                ),
            )
            assertTrue(
                navigator.contains("if (shouldBeginLaunchTransaction(resumeInProgressCareer, finalizeToHome, preservePendingLaunchTransaction)) {\n            LaunchTransactionGate.beginLaunch("),
                "mid-career lobby recovery, finalize-only passes, and secondary post-launch navigation must gate LaunchTransactionGate.beginLaunch",
            )
            val lobby = campaign.substring(campaign.indexOf("val result = navigator.navigate(reuseLastLaunchSetup = true, resumeInProgressCareer = true)"))
            assertTrue(
                lobby.contains("if (result.success && !result.careerLaunched) {"),
                "mid-career lobby recovery must refuse a result that launched a new career",
            )
            assertTrue(
                lobby.contains("if (result.reasonKey == \"CAREER_SLOT_EMPTY_MID_RUN\")") &&
                    lobby.contains("StartModule.queueStopKey = \"CAREER_SLOT_EMPTY_MID_RUN\""),
                "mid-career lobby recovery must stop with CAREER_SLOT_EMPTY_MID_RUN when the game opened fresh career setup",
            )
            assertFalse(
                com.steve1316.uma_android_automation.bot.shouldRecordCareerEnd(
                    com.steve1316.uma_android_automation.bot.TaskResultCode.TASK_RESULT_MANUALLY_STOPPED,
                    "CAREER_SLOT_EMPTY_MID_RUN",
                ),
            )
            val report =
                queueReportText(
                    org.json.JSONObject()
                        .put("kind", SessionEnd.STOPPED_BY_BOT.name)
                        .put("queueEnabled", true)
                        .put("totalRuns", 3)
                        .put("completedRuns", 1)
                        .put("resumable", true)
                        .put("reasonKey", "CAREER_SLOT_EMPTY_MID_RUN"),
                )
            assertTrue(report.reason.contains("opened new-career setup instead of resuming the career") && report.reason.contains("without starting a new career or spending TP"))
            assertEquals("Check the game's Home screen, then press Start in UMA Auto+.", report.nextAction)
        }
    }
}
