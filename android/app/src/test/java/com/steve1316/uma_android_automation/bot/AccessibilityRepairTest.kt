package com.steve1316.uma_android_automation.bot

import com.steve1316.uma_android_automation.CareerLaunchNavigator
import com.steve1316.uma_android_automation.SessionEnd
import com.steve1316.uma_android_automation.SessionEndFacts
import com.steve1316.uma_android_automation.SessionTally
import com.steve1316.uma_android_automation.StartModule
import com.steve1316.uma_android_automation.classifySessionEnd
import com.steve1316.uma_android_automation.queueReportText
import com.steve1316.uma_android_automation.utils.OwnInputProbeResult
import org.json.JSONObject
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import java.io.File

/**
 * Accessibility repairs: the stop reason each stuck-input ladder gives, the ledger counters, the one
 * stronger toggle per run, and the watchdog's monotonic heartbeat. The decisions are pure; the call
 * sites in Campaign, the navigator and Game are pinned by source guards, since dead gesture dispatch
 * cannot be staged on the JVM.
 */
@DisplayName("Accessibility repair")
class AccessibilityRepairTest {
    private fun repoFile(relative: String): File {
        var dir: File? = File(System.getProperty("user.dir") ?: ".").absoluteFile
        repeat(8) {
            if (File(dir, relative).isFile) return File(dir, relative)
            dir = dir?.parentFile
        }
        throw AssertionError("$relative not found from the test working directory")
    }

    private val main = "android/app/src/main/java/com/steve1316/uma_android_automation"

    private fun source(relative: String) = repoFile(relative).readText().replace("\r\n", "\n")

    private fun body(src: String, signature: String): String {
        val start = src.indexOf(signature)
        assertTrue(start >= 0, "$signature not found")
        val end = Regex("\n    (/\\*\\*|// |(private |internal |override )?fun )").find(src, start + signature.length)?.range?.first ?: src.length
        return src.substring(start, end)
    }

    private val game by lazy { source("$main/bot/Game.kt") }
    private val campaign by lazy { source("$main/bot/Campaign.kt") }
    private val navigator by lazy { source("$main/CareerLaunchNavigator.kt") }

    @Nested
    @DisplayName("stop reasons")
    inner class Reasons {
        @Test
        fun `a refused repair means the grant is missing, issued ones that changed nothing mean dead input`() {
            assertEquals(A11Y_GRANT_MISSING, accessibilityStopKey(rebindsIssued = 0, rebindsRefused = 1))
            assertEquals(A11Y_GRANT_MISSING, accessibilityStopKey(rebindsIssued = 2, rebindsRefused = 1))
            assertEquals(A11Y_INPUT_DEAD, accessibilityStopKey(rebindsIssued = 2, rebindsRefused = 0))
            assertNull(accessibilityStopKey(rebindsIssued = 0, rebindsRefused = 0))
        }

        @Test
        fun `an accessibility halt records its key without stopping the queue, and the first key wins`() {
            val before = Triple(StartModule.accessibilityHaltKey, StartModule.queueStopKey, StartModule.queueStopRequested)
            try {
                StartModule.accessibilityHaltKey = null
                StartModule.queueStopRequested = false
                requestAccessibilityHalt(A11Y_INPUT_DEAD)
                requestAccessibilityHalt(A11Y_GRANT_MISSING)
                assertEquals(A11Y_INPUT_DEAD, StartModule.accessibilityHaltKey)
                assertFalse(StartModule.queueStopRequested, "a queue stop would clear the saved queue")
                assertEquals(before.second, StartModule.queueStopKey)
            } finally {
                StartModule.accessibilityHaltKey = before.first
                StartModule.queueStopKey = before.second
                StartModule.queueStopRequested = before.third
            }
        }

        @Test
        fun `a run that halts for accessibility is not replayed, and leaves a resumable halt that says to continue`() {
            val before = StartModule.accessibilityHaltKey
            try {
                StartModule.accessibilityHaltKey = null
                val result = accessibilityHaltResult(A11Y_GRANT_MISSING, "no grant")
                // The run loop's halt branch is reached only by an error; a manual stop ends the queue and clears it.
                assertEquals(TaskResultCode.TASK_RESULT_UNHANDLED_EXCEPTION, result.code)
                assertTrue(result is TaskResult.Error)
                assertEquals(A11Y_GRANT_MISSING, StartModule.accessibilityHaltKey)
                val retried =
                    StartModule.decideRunRetry(
                        resultCode = result.code,
                        enableRunQueue = true,
                        miscMode = false,
                        diagnostic = false,
                        queueStopRequested = false,
                        skipRequested = false,
                        botRunning = true,
                        gameRecoveryFailed = false,
                        accessibilityHalt = StartModule.accessibilityHaltKey != null,
                        loadingStalled = false,
                        retriesLeft = StartModule.RUN_RETRY_BUDGET,
                    )
                assertFalse(retried)
                val verdict = classifySessionEnd(SessionEndFacts(queueEnabled = true, haltEnd = SessionEnd.RUN_HALTED, haltCareerInFlight = true, queueStateActive = true))
                assertEquals(SessionEnd.RUN_HALTED, verdict.end)
                assertTrue(verdict.resumable)
                val report =
                    JSONObject().put("kind", "RUN_HALTED").put("queueEnabled", true).put("totalRuns", 5).put("runReached", 3)
                        .put("resumable", true).put("reasonKey", A11Y_GRANT_MISSING)
                val text = queueReportText(report)
                assertEquals("The queue stopped during run 3 of 5: its accessibility service needed a repair, and UMA Auto+ does not have the permission to repair it.", text.reason)
                assertTrue(text.nextAction!!.contains("within 24 hours"), text.nextAction)
            } finally {
                StartModule.accessibilityHaltKey = before
            }
        }

        @Test
        fun `the navigator claims dead input only for a known screen that a rebind did not move`() {
            assertEquals(A11Y_GRANT_MISSING, navigatorStuckKey(repairRefused = true, rebindIssuedOnThisScreen = true))
            assertEquals(A11Y_GRANT_MISSING, navigatorStuckKey(repairRefused = true, rebindIssuedOnThisScreen = false))
            assertEquals(A11Y_INPUT_DEAD, navigatorStuckKey(repairRefused = false, rebindIssuedOnThisScreen = true))
            assertEquals("STUCK_ON_SCREEN", navigatorStuckKey(repairRefused = false, rebindIssuedOnThisScreen = false))
        }

        private fun betweenRunsHalt(key: String) =
            queueReportText(
                JSONObject().put("kind", "NAVIGATION_FAILED_BETWEEN_RUNS").put("reasonKey", key).put("totalRuns", 10).put("runReached", 9).put("resumable", true),
            )

        @Test
        fun `a dialog that showed none of its buttons halts on that dialog even when the probe proves taps arrive`() {
            // Seen live: the Follow Trainer "maximum followers" variant has only Close; a rebind was issued at 7 repeats.
            for (refused in listOf(false, true)) {
                val dialogKey = navigatorStuckKey(repairRefused = refused, rebindIssuedOnThisScreen = true, dialogButtonsMissing = true)
                val key = stuckKeyAfterProbe(dialogKey) { error("no probe for a dialog nothing was tapped on") }
                assertEquals(DIALOG_NOT_CLOSED, key)
                val text = betweenRunsHalt(key)
                assertEquals("The queue stopped after run 9 of 10: it was stuck on a game dialog that showed none of the buttons it knows how to press.", text.reason)
                assertTrue(text.nextAction!!.startsWith("Close the dialog in the game, then press Start"), text.nextAction)
                assertFalse(text.body.contains("stopped responding") || text.body.contains("Close the game fully"), text.body)
            }
        }

        @Test
        fun `a screen whose taps reached it but changed nothing still halts as a game that stopped responding`() {
            val key = stuckKeyAfterProbe(navigatorStuckKey(repairRefused = false, rebindIssuedOnThisScreen = true, dialogButtonsMissing = false)) { OwnInputProbeResult.ARRIVED }
            assertEquals(GAME_NOT_RESPONDING, key)
            assertTrue(betweenRunsHalt(key).reason.contains("the game stopped responding to taps while the bot's own taps still reached the screen"))
            assertEquals(TAPS_HAD_NO_EFFECT, stuckKeyAfterProbe(A11Y_INPUT_DEAD) { OwnInputProbeResult.INCONCLUSIVE })
            assertEquals("STUCK_ON_SCREEN", stuckKeyAfterProbe("STUCK_ON_SCREEN") { error("no probe without a rebind") })
        }

        @Test
        fun `the navigator calls it a dialog only while no dialog tap landed on the stuck screen`() {
            assertTrue(
                CareerLaunchNavigator.isDialogStateMissingButtons(
                    CareerLaunchNavigator.LaunchScreenState.DIALOG_HANDLED,
                    dialogTappedOnThisScreen = false,
                ),
            )
            assertFalse(
                CareerLaunchNavigator.isDialogStateMissingButtons(
                    CareerLaunchNavigator.LaunchScreenState.DIALOG_HANDLED,
                    dialogTappedOnThisScreen = true,
                ),
            )
            assertTrue(
                CareerLaunchNavigator.isDialogStateMissingButtons(
                    CareerLaunchNavigator.LaunchScreenState.UNMATCHED_CONFIRM_DIALOG,
                    dialogTappedOnThisScreen = false,
                ),
                "stuck UNMATCHED_CONFIRM_DIALOG whose Cancel never landed must report dialogButtonsMissing",
            )
            assertFalse(
                CareerLaunchNavigator.isDialogStateMissingButtons(
                    CareerLaunchNavigator.LaunchScreenState.UNMATCHED_CONFIRM_DIALOG,
                    dialogTappedOnThisScreen = true,
                ),
                "once Cancel landed on UNMATCHED_CONFIRM_DIALOG, a stuck screen is a non-responsive screen, not missing buttons",
            )
            assertFalse(
                CareerLaunchNavigator.isDialogStateMissingButtons(
                    CareerLaunchNavigator.LaunchScreenState.HOME_SCREEN,
                    dialogTappedOnThisScreen = false,
                ),
            )

            val nav = navigator
            assertTrue(nav.contains("val dialogButtonsMissing = isDialogStateMissingButtons(detectedState, dialogTappedOnThisScreen)\n"))
            assertTrue(nav.contains("probedStuckKey(navigatorStuckKey(navRepairRefused, stuckScreenRebindIssued, dialogButtonsMissing))"))
            val betweenRunDialogHandler = nav.substringAfter("private fun handleBetweenRunDialog(").substringBefore("private fun handleHomeScreen(")
            assertTrue(
                betweenRunDialogHandler.contains("if (attempt.buttonFound) dialogTappedOnThisScreen = true\n"),
                "handleBetweenRunDialog must mark dialogTappedOnThisScreen whenever a dialog button is found on screen",
            )
            val unmatchedHandler = nav.substringAfter("private fun handleUnmatchedConfirmDialog(").substringBefore("private fun isTrainingSelection(")
            assertTrue(
                unmatchedHandler.contains("if (attempt.buttonFound) dialogTappedOnThisScreen = true\n"),
                "handleUnmatchedConfirmDialog must mark dialogTappedOnThisScreen whenever Cancel is found on screen so rejected gestures do not mask accessibility failures",
            )
            assertTrue(nav.contains("stuckInStateCount = 0\n                    dialogTappedOnThisScreen = false\n"), "a new screen starts untapped")
            assertTrue(nav.contains("private fun probedStuckKey(key: String): String = stuckKeyAfterProbe(key, StartModule.secureSettingsGrant) {"))
        }
    }

    @Nested
    @DisplayName("a stuck episode and the stronger toggle")
    inner class Episodes {
        @Test
        fun `a rebind the episode outlives is counted once as changing nothing`() {
            var noChange = 0
            val episode = RebindEpisode { noChange++ }
            episode.start()
            episode.record(true)
            assertEquals(0, episode.withoutChange)
            episode.record(true)
            assertEquals(1, episode.withoutChange)
            episode.closeLast()
            episode.closeLast()
            assertEquals(2, episode.withoutChange)
            assertEquals(2, noChange)
            assertEquals(2, episode.issued)
            assertEquals(A11Y_INPUT_DEAD, episode.stopKey())
        }

        @Test
        fun `a refused rebind changes nothing it could be blamed for and makes the grant the reason`() {
            var noChange = 0
            val episode = RebindEpisode { noChange++ }
            episode.record(false)
            episode.record(false)
            episode.closeLast()
            assertEquals(0, episode.withoutChange)
            assertEquals(0, noChange)
            assertEquals(2, episode.refused)
            assertEquals(A11Y_GRANT_MISSING, episode.stopKey())
        }

        @Test
        fun `a new episode forgets the last one`() {
            val episode = RebindEpisode()
            episode.record(false)
            episode.record(true)
            episode.record(true)
            assertEquals(1, episode.withoutChange)
            episode.start()
            episode.closeLast()
            assertEquals(listOf(0, 0, 0), listOf(episode.issued, episode.refused, episode.withoutChange))
            assertNull(episode.stopKey())
        }

        @Test
        fun `the stronger toggle waits for two rebinds that changed nothing, and comes once per run`() {
            val episode = RebindEpisode()
            episode.record(true)
            assertFalse(shouldTryStrongToggle(episode, usedThisRun = false))
            episode.record(true)
            assertFalse(shouldTryStrongToggle(episode, usedThisRun = false))
            episode.closeLast()
            assertTrue(shouldTryStrongToggle(episode, usedThisRun = false))
            assertFalse(shouldTryStrongToggle(episode, usedThisRun = true))
        }

        @Test
        fun `a dialog ladder that never recovers takes its rebinds, one stronger toggle, then stops as dead input`() {
            // The Campaign dialog ladder: rebinds at 13 and 19, the stop (or the toggle) at 25, the stop after the grace.
            val episode = RebindEpisode()
            var stopAt = 25
            var toggleUsed = false
            val events = mutableListOf<String>()
            for (tick in 1..60) {
                if (tick == 13 || tick == 19) {
                    if (tick == 13) episode.start()
                    episode.record(true)
                    events += "rebind@$tick"
                } else if (tick >= stopAt) {
                    episode.closeLast()
                    if (shouldTryStrongToggle(episode, toggleUsed)) {
                        toggleUsed = true
                        episode.record(true)
                        stopAt = tick + STRONG_TOGGLE_GRACE_TICKS
                        events += "strong@$tick"
                        continue
                    }
                    events += "stop@$tick:${episode.stopKey()}"
                    break
                }
            }
            assertEquals(listOf("rebind@13", "rebind@19", "strong@25", "stop@31:A11Y_INPUT_DEAD"), events)
            assertEquals(3, episode.withoutChange)
        }
    }

    @Nested
    @DisplayName("post-career pages and the stuck count")
    inner class PostRunPages {
        private val rebindAt = 7
        private val failAt = 15

        /**
         * The navigator's same-state count over consecutive detections of one state (UNKNOWN frames between
         * them count nothing): the first detection is a state change at 0, each repeat goes through
         * stuckCountAfter with the labels the handler left, then the handler records its own label.
         */
        private fun counts(labels: List<String?>): List<Int> {
            var count = 0
            var before: String? = null
            var last: String? = null
            return labels.mapIndexed { i, label ->
                count = if (i == 0) 0 else stuckCountAfter(count, before, last)
                before = last
                last = label
                count
            }
        }

        @Test
        fun `a live career end with the event tally pages stays under the rebind`() {
            // Close, three Next pages, the event tally, Next, then the page where the rebind used to fire.
            val live = listOf("Close", "Next", "Next", "Next", "event_rewards", "event_rewards", "Next", "event_rewards")
            assertEquals(listOf(0, 1, 1, 2, 3, 1, 2, 1), counts(live))
            assertTrue(counts(live).max() < rebindAt)
        }

        @Test
        fun `an event career with a Rewards Collected popup stays under the rebind`() {
            val live = listOf("Close", "Next", "Next", "Next", "event_rewards", "rewards_collected", "event_rewards", "Next", "event_rewards", "Close", "Close")
            assertTrue(counts(live).max() < rebindAt, "${counts(live)}")
        }

        @Test
        fun `one branch repeating on one screen still rebinds at 7 and fails at 15`() {
            for (label in listOf("Next", "OK", "event_rewards", "rewards_collected", null)) {
                val c = counts(List(failAt + 1) { label })
                assertEquals(rebindAt, c[rebindAt], "the 7th repeat rebinds: $label")
                assertEquals(failAt, c[failAt], "the 15th repeat fails: $label")
            }
        }

        @Test
        fun `a state without branch labels keeps plain same-state counting`() {
            assertEquals((0..20).toList(), counts(List(21) { null }))
            assertEquals(5, stuckCountAfter(4, null, null))
            assertEquals(5, stuckCountAfter(4, "Next", null))
            assertEquals(5, stuckCountAfter(4, null, "Next"))
            assertEquals(1, stuckCountAfter(4, "Next", "Close"))
        }

        @Test
        fun `the navigator feeds the post-run labels into its one stuck count`() {
            assertTrue(navigator.contains("stuckInStateCount = stuckCountAfter(stuckInStateCount, postRunLabelBefore, lastPostRunLabel)\n"))
            assertFalse(navigator.contains("stuckInStateCount++"))
            assertTrue(navigator.contains("private const val STUCK_STATE_REBIND_AT = 7\n"))
            assertTrue(navigator.contains("private const val MAX_STUCK_ITERATIONS = 15\n"))
            val newState = listOf("stuckInStateCount = 0", "dialogTappedOnThisScreen = false", "postRunLabelBefore = null", "lastPostRunLabel = null")
            assertTrue(navigator.contains(newState.joinToString("") { "$it\n                    " }.trimEnd(' ')), "a new state starts unlabelled")
            val handler = body(navigator, "    private fun handlePostRunResults(")
            val skillListHandler = body(navigator, "    private fun handlePostRunOrCareerEndSkillList(")
            assertTrue(handler.indexOf("postRunLabelBefore = lastPostRunLabel\n        lastPostRunLabel = null\n") in 0 until handler.indexOf("rosterLivenessExpectation()"), "every run shifts once")
            for (label in listOf("\"rewards_collected\"", "\"event_rewards\"", "\"details_card\"", "clickedButton")) {
                assertEquals(1, Regex(Regex.escape("lastPostRunLabel = $label\n")).findAll(handler).count(), label)
            }
            assertEquals(1, Regex(Regex.escape("lastPostRunLabel = \"skill_list_back\"\n")).findAll(skillListHandler).count(), "\"skill_list_back\"")
            assertEquals(3, Regex("lastPostRunLabel = null\n").findAll(navigator).count(), "navigate(), a state change and each handler run")
        }
    }

    @Nested
    @DisplayName("ledger counters")
    inner class Counters {
        @Test
        fun `the session ledger carries refused repairs, rebinds without change and stronger toggles, and a new session clears them`() {
            SessionTally.reset()
            SessionTally.accessibilityRepairsRefused.incrementAndGet()
            SessionTally.accessibilityRebindsWithoutChange.addAndGet(2)
            SessionTally.accessibilityStrongToggles.incrementAndGet()
            val json = SessionTally.recoveriesJson()
            assertEquals(1, json.getInt("accessibilityRepairsRefused"))
            assertEquals(2, json.getInt("accessibilityRebindsWithoutChange"))
            assertEquals(1, json.getInt("accessibilityStrongToggles"))
            SessionTally.reset()
            val cleared = SessionTally.recoveriesJson()
            assertEquals(listOf(0, 0, 0), listOf("accessibilityRepairsRefused", "accessibilityRebindsWithoutChange", "accessibilityStrongToggles").map { cleared.getInt(it) })
        }

        @Test
        fun `every refused repair and every stronger toggle is counted where it happens`() {
            for (name in listOf("fun ensureAccessibilityService(", "fun forceRebindAccessibilityService(", "fun strongToggleAccessibilityService(")) {
                val fn = body(game, name)
                val catch = fn.indexOf("catch (e: SecurityException) {")
                assertTrue(fn.indexOf("SessionTally.accessibilityRepairsRefused.incrementAndGet()") > catch && catch >= 0, name)
            }
            assertTrue(body(game, "fun strongToggleAccessibilityService(").contains("SessionTally.accessibilityStrongToggles.incrementAndGet()"))
            for (ladder in listOf("dialogRebinds", "cutsceneRebinds", "unknownScreenRebinds")) {
                assertTrue(campaign.contains("private val $ladder = RebindEpisode { SessionTally.accessibilityRebindsWithoutChange.incrementAndGet() }"), ladder)
            }
        }
    }

    @Nested
    @DisplayName("call sites")
    inner class CallSites {
        @Test
        fun `no rebind, restore or stronger toggle has its result ignored`() {
            val bare = Regex("^\\s*(?:[\\w?.]+\\.)?(forceRebindAccessibilityService|ensureAccessibilityService|strongToggleAccessibilityService)\\(.*\\)\\s*$", RegexOption.MULTILINE)
            val sources = repoFile("$main/bot/Game.kt").parentFile.parentFile.walkTopDown().filter { it.isFile && it.name.endsWith(".kt") }.toList()
            assertTrue(sources.size > 20)
            for (file in sources) {
                val hits = bare.findAll(file.readText().replace("\r\n", "\n")).map { it.value.trim() }.toList()
                assertEquals(emptyList<String>(), hits, file.name)
            }
        }

        @Test
        fun `a missing grant halts the queue with its own reason at the start of a run and mid-career`() {
            val start = body(game, "    fun start(): TaskResult {")
            val lost = start.substring(start.indexOf("if (!ensureAccessibilityService()) {"), start.indexOf("runDiagnostic()"))
            val lines = lost.lines().map { it.trim() }.filter { it.isNotEmpty() }
            assertEquals("return accessibilityHaltResult(", lines[1], "the run returns exactly the halt result")
            assertEquals(listOf("A11Y_GRANT_MISSING,", ")", "}"), listOf(lines[2], lines[4], lines[5]))
            assertEquals(6, lines.size, lost)
            val process = body(campaign, "    override fun process(): TaskResult? {")
            assertTrue(process.indexOf("requestAccessibilityHalt(A11Y_GRANT_MISSING)\n                throw InterruptedException(reason)") in 0 until process.indexOf("tryHandleAllDialogs()"))
            val repair = source("$main/bot/AccessibilityRepair.kt")
            assertFalse(repair.contains("queueStopRequested") || repair.contains("queueStopKey"), "an accessibility stop never ends the queue")
        }

        @Test
        fun `the run loop halts resumably after gameRecoveryFailed, before Stop Queue on Error`() {
            val error =
                TaskResult.Error(
                    TaskResultCode.TASK_RESULT_UNHANDLED_EXCEPTION,
                    "stuck",
                    reasonKey = A11Y_INPUT_DEAD,
                    careerStarted = false,
                )
            // GAME_UNRECOVERABLE wins over ACCESSIBILITY_HALT and uses confirmed-career expression (false on run 1 without confirmed career).
            val unrecoverablePlan =
                com.steve1316.uma_android_automation.StartModule.classifyRunErrorHalt(
                    result = error,
                    gameRecoveryFailed = true,
                    accessibilityHaltKey = A11Y_INPUT_DEAD,
                    gameLoadingStalled = true,
                    stopOnError = true,
                    enableRunQueue = true,
                    enteredWithCareerInFlight = false,
                    runScenario = "URA Finale",
                    runNumber = 1,
                    startFromRun = 1,
                    coldStartConfirmedCareer = false,
                )
            assertEquals(com.steve1316.uma_android_automation.StartModule.Companion.RunErrorHaltKind.GAME_UNRECOVERABLE, unrecoverablePlan.kind)
            assertFalse(unrecoverablePlan.careerInFlight, "GAME_UNRECOVERABLE must not assume careerInFlight on run 1 without confirmed career")

            // ACCESSIBILITY_HALT wins over GAME_LOADING_STALLED and STOP_ON_ERROR.
            val a11yPlan =
                com.steve1316.uma_android_automation.StartModule.classifyRunErrorHalt(
                    result = error,
                    gameRecoveryFailed = false,
                    accessibilityHaltKey = A11Y_INPUT_DEAD,
                    gameLoadingStalled = true,
                    stopOnError = true,
                    enableRunQueue = true,
                    enteredWithCareerInFlight = false,
                    runScenario = "URA Finale",
                    runNumber = 2,
                    startFromRun = 1,
                    coldStartConfirmedCareer = false,
                )
            assertEquals(com.steve1316.uma_android_automation.StartModule.Companion.RunErrorHaltKind.ACCESSIBILITY_HALT, a11yPlan.kind)
            assertEquals(A11Y_INPUT_DEAD, a11yPlan.reasonKey)
            assertTrue(a11yPlan.careerInFlight)

            val start = source("$main/StartModule.kt")
            val unrecoverable = start.indexOf("ledger.haltEnd = SessionEnd.GAME_UNRECOVERABLE")
            val halt = start.indexOf("ledger.haltEnd = SessionEnd.RUN_HALTED", start.indexOf("val accessibilityKey = effectiveAccessibilityHaltKey(accessibilityHaltKey, effectiveResult)"))
            val onError = start.indexOf("ledger.haltEnd = SessionEnd.STOP_ON_ERROR")
            assertTrue(unrecoverable in 0 until halt && halt < onError, "$unrecoverable $halt $onError")
            assertTrue(start.contains("gameRecoveryFailed = false\n                accessibilityHaltKey = null"), "reset with the other session flags")
        }

        @Test
        fun `the dialog and cutscene ladders stop with their episode's reason, after one stronger toggle at most`() {
            val process = body(campaign, "    override fun process(): TaskResult? {")
            assertTrue(process.contains("dialogRebinds.record(game.forceRebindAccessibilityService())"))
            assertTrue(process.contains("shouldTryStrongToggle(dialogRebinds, game.strongToggleUsed)"))
            assertTrue(process.contains("dialogStopAt = consecutiveDialogTicks + STRONG_TOGGLE_GRACE_TICKS"))
            assertTrue(process.contains("stopForStuckInput(dialogRebinds,"))
            assertTrue(process.contains("consecutiveDialogTicks = 0\n            dialogStopAt = dialogTicksBeforeStop"))
            val recover = body(campaign, "    private fun recoverFromUnknownScreen(")
            assertTrue(recover.contains("cutsceneRebinds.record(game.forceRebindAccessibilityService())"))
            assertTrue(recover.contains("shouldTryStrongToggle(cutsceneRebinds, game.strongToggleUsed)"))
            assertTrue(recover.contains("stopForStuckInput(\n                        cutsceneRebinds,"))
            assertTrue(recover.contains("unknownScreenRebinds.record(game.forceRebindAccessibilityService())"))
            val stop = body(campaign, "    private fun stopForStuckInput(")
            assertTrue(stop.contains("val key = stuckInputKey(episode.stopKey(), ownInput)"))
            assertTrue(stop.contains("key?.let { requestAccessibilityHalt(it) }"))
        }

        @Test
        fun `an unrecognized screen blames the grant only when a rebind was refused and the game itself was not lost`() {
            val recover = body(campaign, "    private fun recoverFromUnknownScreen(")
            assertTrue(recover.contains("if (unknownScreenRebinds.refused > 0 && !StartModule.gameRecoveryFailed) requestAccessibilityHalt(A11Y_GRANT_MISSING)"))
            assertFalse(recover.contains("A11Y_INPUT_DEAD"))
        }

        @Test
        fun `the stronger toggle marks the run first and always turns accessibility back on`() {
            val toggle = body(game, "fun strongToggleAccessibilityService(")
            assertTrue(toggle.indexOf("strongToggleUsed = true") in 0 until toggle.indexOf("\"0\")"))
            val finally = toggle.indexOf("} finally {")
            assertTrue(finally > toggle.indexOf("wait(3.0, skipWaitingForLoading = true)"))
            assertTrue(toggle.indexOf("Settings.Secure.ACCESSIBILITY_ENABLED, \"1\")") > finally)
        }

        @Test
        fun `the navigator gives its stuck failures the repair reason and keeps gestureUtils a getter`() {
            assertEquals(3, Regex("navigatorStuckKey\\(navRepairRefused, (stuck|tap|title)ScreenRebindIssued(, dialogButtonsMissing)?\\)").findAll(navigator).count())
            assertEquals(5, Regex("navigatorStuckKey\\(navRepairRefused, rebindIssuedOnThisScreen = false\\)").findAll(navigator).count())
            assertTrue(navigator.contains("stuckScreenRebindIssued = rebindAccessibility()"))
            assertTrue(navigator.contains("tapScreenRebindIssued = rebindAccessibility()"))
            assertTrue(navigator.contains("titleScreenRebindIssued = rebindAccessibility()"))
            val reset = body(navigator, "    fun navigate(")
            for (field in listOf("navRepairRefused = false", "stuckScreenRebindIssued = false", "tapScreenRebindIssued = false", "titleScreenRebindIssued = false")) {
                assertTrue(reset.indexOf(field) in 0 until reset.indexOf("for (attempt in 0 until MAX_DETECTION_ATTEMPTS)"), field)
            }
            assertTrue(game.contains("val gestureUtils: MyAccessibilityService get() = MyAccessibilityService.getInstance()"))
        }

        @Test
        fun `accessibility and unresponsive-game halts skip retry, outrank queue skip, and preserve reasonKey under both stopOnError settings`() {
            // Retryable TaskResultCode (TASK_RESULT_UNHANDLED_EXCEPTION): retries when accessibilityHalt=false,
            // skips retry when accessibilityHalt=true.
            assertTrue(
                com.steve1316.uma_android_automation.StartModule.decideRunRetry(
                    resultCode = TaskResultCode.TASK_RESULT_UNHANDLED_EXCEPTION,
                    enableRunQueue = true,
                    miscMode = false,
                    diagnostic = false,
                    queueStopRequested = false,
                    skipRequested = false,
                    botRunning = true,
                    gameRecoveryFailed = false,
                    accessibilityHalt = false,
                    loadingStalled = false,
                    retriesLeft = 1,
                ),
                "retryable exception should retry when no accessibility halt is active",
            )
            for (haltKey in listOf(A11Y_GRANT_MISSING, GAME_NOT_RESPONDING)) {
                val navError =
                    TaskResult.Error(
                        TaskResultCode.TASK_RESULT_QUEUE_NAVIGATION_FAILED,
                        "Alternating loop between POST_RUN_RESULTS and UNMATCHED_CONFIRM_DIALOG",
                        reasonKey = haltKey,
                        careerStarted = true,
                    )
                val retryableError =
                    TaskResult.Error(
                        TaskResultCode.TASK_RESULT_UNHANDLED_EXCEPTION,
                        "Unresponsive or dead gesture halt",
                        reasonKey = haltKey,
                        careerStarted = true,
                    )
                val resolvedKey = com.steve1316.uma_android_automation.StartModule.effectiveAccessibilityHaltKey(null, navError)
                assertEquals(haltKey, resolvedKey)
                assertFalse(
                    com.steve1316.uma_android_automation.StartModule.decideRunRetry(
                        resultCode = retryableError.code,
                        enableRunQueue = true,
                        miscMode = false,
                        diagnostic = false,
                        queueStopRequested = false,
                        skipRequested = false,
                        botRunning = true,
                        gameRecoveryFailed = false,
                        accessibilityHalt = resolvedKey != null,
                        loadingStalled = false,
                        retriesLeft = 1,
                    ),
                    "$haltKey must suppress retry even for retryable TASK_RESULT_UNHANDLED_EXCEPTION",
                )

                // Accessibility halt takes precedence over a simultaneous queueSkipRequested.
                val effective =
                    com.steve1316.uma_android_automation.StartModule.resolveEffectiveRunResult(
                        result = navError,
                        queueStopRequested = false,
                        queueStopReason = null,
                        queueSkipRequested = true,
                        accessibilityHaltKey = null,
                        unplayable = null,
                        runNumber = 1,
                    )
                assertEquals(navError, effective, "$haltKey must outrank queueSkipRequested")

                // Even if Task.interruptResult returned TASK_RESULT_SKIPPED_BY_QUEUE while session accessibilityHaltKey was armed,
                // resolveEffectiveRunResult must coerce it to a TaskResult.Error carrying the halt key.
                val coercedFromSkip =
                    com.steve1316.uma_android_automation.StartModule.resolveEffectiveRunResult(
                        result = TaskResult.Success(TaskResultCode.TASK_RESULT_SKIPPED_BY_QUEUE, "skipped"),
                        queueStopRequested = false,
                        queueStopReason = null,
                        queueSkipRequested = true,
                        accessibilityHaltKey = haltKey,
                        unplayable = null,
                        runNumber = 1,
                    )
                assertTrue(coercedFromSkip is TaskResult.Error && coercedFromSkip.reasonKey == haltKey)

                for (stopOnError in listOf(true, false)) {
                    val plan =
                        com.steve1316.uma_android_automation.StartModule.classifyRunErrorHalt(
                            result = effective,
                            gameRecoveryFailed = false,
                            accessibilityHaltKey = null,
                            gameLoadingStalled = false,
                            stopOnError = stopOnError,
                            enableRunQueue = true,
                            enteredWithCareerInFlight = false,
                            runScenario = "URA Finale",
                            runNumber = 1,
                            startFromRun = 1,
                            coldStartConfirmedCareer = false,
                        )
                    assertEquals(
                        com.steve1316.uma_android_automation.StartModule.Companion.RunErrorHaltKind.ACCESSIBILITY_HALT,
                        plan.kind,
                        "stopOnError=$stopOnError key=$haltKey: must route to ACCESSIBILITY_HALT",
                    )
                    assertEquals(haltKey, plan.reasonKey, "stopOnError=$stopOnError key=$haltKey")
                    assertTrue(plan.careerInFlight, "stopOnError=$stopOnError key=$haltKey: in-flight career preserved")
                }

                // Mid-career lobby re-entry failure carrying an accessibility/unresponsive key must propagate, not fall through.
                assertEquals(
                    haltKey,
                    midCareerLobbyReentryHaltKey(success = false, reasonKey = haltKey),
                    "mid-career lobby re-entry must propagate $haltKey",
                )
            }
            assertNull(
                com.steve1316.uma_android_automation.StartModule.effectiveAccessibilityHaltKey(
                    null,
                    TaskResult.Error(TaskResultCode.TASK_RESULT_QUEUE_NAVIGATION_FAILED, "stuck", reasonKey = STUCK_ON_SCREEN, careerStarted = true),
                ),
            )
            assertNull(
                midCareerLobbyReentryHaltKey(success = false, reasonKey = STUCK_ON_SCREEN),
            )
        }

        @Test
        fun `misc frozen recovery preserves reasonKey and screen, accessibilityHaltResult carries reasonKey, and accessibility halt beats queue skip on interrupt`() {
            val prevKey = com.steve1316.uma_android_automation.StartModule.accessibilityHaltKey
            try {
                com.steve1316.uma_android_automation.StartModule.accessibilityHaltKey = null
                val failedHome =
                    com.steve1316.uma_android_automation.NavigationResult(
                        success = false,
                        lastDetectedState = "TITLE_SCREEN",
                        failureReason = "Taps stopped on title screen",
                        reasonKey = A11Y_TAPS_STOPPED,
                    )
                val miscErr = com.steve1316.uma_android_automation.bot.misc.miscFrozenRecoveryFailureResult(failedHome)
                assertEquals(A11Y_TAPS_STOPPED, miscErr.reasonKey)
                assertEquals("TITLE_SCREEN", miscErr.reasonScreen)
                assertEquals(A11Y_TAPS_STOPPED, com.steve1316.uma_android_automation.StartModule.accessibilityHaltKey)

                com.steve1316.uma_android_automation.StartModule.accessibilityHaltKey = null
                val haltRes = accessibilityHaltResult(A11Y_INPUT_DEAD, "Input died") as TaskResult.Error
                assertEquals(A11Y_INPUT_DEAD, haltRes.reasonKey)
                assertEquals(A11Y_INPUT_DEAD, com.steve1316.uma_android_automation.StartModule.accessibilityHaltKey)

                // Accessibility halt takes precedence over a concurrent queueSkipRequested in interruptResultCode.
                assertEquals(
                    TaskResultCode.TASK_RESULT_UNHANDLED_EXCEPTION,
                    Task.interruptResultCode(
                        skipRequested = true,
                        stopRequested = false,
                        serviceRunning = true,
                        connectionLost = false,
                        accessibilityHaltKey = A11Y_INPUT_DEAD,
                    ),
                )
                assertEquals(
                    TaskResultCode.TASK_RESULT_SKIPPED_BY_QUEUE,
                    Task.interruptResultCode(
                        skipRequested = true,
                        stopRequested = false,
                        serviceRunning = true,
                        connectionLost = false,
                        accessibilityHaltKey = null,
                    ),
                )
            } finally {
                com.steve1316.uma_android_automation.StartModule.accessibilityHaltKey = prevKey
            }
        }

        @Test
        fun `misc frozen recovery failure sets gameRecoveryFailed so unrecoverable queue halts even when stopOnError is off`() {
            val prevKey = com.steve1316.uma_android_automation.StartModule.accessibilityHaltKey
            val prevFailed = com.steve1316.uma_android_automation.StartModule.gameRecoveryFailed
            try {
                com.steve1316.uma_android_automation.StartModule.accessibilityHaltKey = null
                com.steve1316.uma_android_automation.StartModule.gameRecoveryFailed = false
                val defaultUnrecoverable =
                    com.steve1316.uma_android_automation.NavigationResult(
                        success = false,
                        lastDetectedState = "UNKNOWN",
                        failureReason = "Could not reach Home",
                        reasonKey = "",
                    )
                val err = com.steve1316.uma_android_automation.bot.misc.miscFrozenRecoveryFailureResult(defaultUnrecoverable)
                assertEquals("GAME_UNRECOVERABLE", err.reasonKey)
                assertTrue(com.steve1316.uma_android_automation.StartModule.gameRecoveryFailed, "misc GAME_UNRECOVERABLE must raise StartModule.gameRecoveryFailed")
                assertEquals(null, com.steve1316.uma_android_automation.StartModule.accessibilityHaltKey)

                val plan =
                    com.steve1316.uma_android_automation.StartModule.classifyRunErrorHalt(
                        result = err,
                        gameRecoveryFailed = com.steve1316.uma_android_automation.StartModule.gameRecoveryFailed,
                        accessibilityHaltKey = com.steve1316.uma_android_automation.StartModule.accessibilityHaltKey,
                        gameLoadingStalled = false,
                        stopOnError = false,
                        enableRunQueue = true,
                        enteredWithCareerInFlight = false,
                        runScenario = "Daily Races",
                        runNumber = 1,
                        startFromRun = 1,
                        coldStartConfirmedCareer = false,
                    )
                assertEquals(com.steve1316.uma_android_automation.StartModule.Companion.RunErrorHaltKind.GAME_UNRECOVERABLE, plan.kind)

                // Normal finalize-to-Home failures after misc restart (STUCK_ON_SCREEN, GAME_LOADING_TIMEOUT)
                // must also raise gameRecoveryFailed so stopOnError=false halts instead of advancing onto a dead screen,
                // while preserving the navigation reasonKey on the TaskResult.Error.
                for (navKey in listOf("STUCK_ON_SCREEN", "GAME_LOADING_TIMEOUT")) {
                    com.steve1316.uma_android_automation.StartModule.gameRecoveryFailed = false
                    val navErr =
                        com.steve1316.uma_android_automation.bot.misc.miscFrozenRecoveryFailureResult(
                            defaultUnrecoverable.copy(reasonKey = navKey),
                        )
                    assertEquals(navKey, navErr.reasonKey)
                    assertTrue(
                        com.steve1316.uma_android_automation.StartModule.gameRecoveryFailed,
                        "$navKey after misc frozen restart must raise gameRecoveryFailed",
                    )
                }

                // User/bot STOPPED navigation exit (either lastDetectedState=="STOPPED" or navigate()'s STOPPED_DURING_NAVIGATION) must NOT set gameRecoveryFailed.
                com.steve1316.uma_android_automation.StartModule.gameRecoveryFailed = false
                com.steve1316.uma_android_automation.bot.misc.miscFrozenRecoveryFailureResult(
                    defaultUnrecoverable.copy(lastDetectedState = "STOPPED", reasonKey = "STUCK_ON_SCREEN"),
                )
                assertFalse(com.steve1316.uma_android_automation.StartModule.gameRecoveryFailed, "STOPPED navigation must not raise gameRecoveryFailed")
                com.steve1316.uma_android_automation.StartModule.gameRecoveryFailed = false
                com.steve1316.uma_android_automation.bot.misc.miscFrozenRecoveryFailureResult(
                    defaultUnrecoverable.copy(
                        lastDetectedState = "TITLE_SCREEN",
                        failureReason = com.steve1316.uma_android_automation.CareerLaunchNavigator.STOPPED_DURING_NAVIGATION,
                        reasonKey = "",
                    ),
                )
                assertFalse(
                    com.steve1316.uma_android_automation.StartModule.gameRecoveryFailed,
                    "CareerLaunchNavigator STOPPED_DURING_NAVIGATION must not raise gameRecoveryFailed",
                )

                // recoverFrozenGame must also fail closed when reopenGame returns NOT_DISPATCHED.
                com.steve1316.uma_android_automation.StartModule.gameRecoveryFailed = false
                val notDispatchedErr = com.steve1316.uma_android_automation.bot.misc.miscFrozenReopenNotDispatchedResult()
                assertEquals("GAME_UNRECOVERABLE", notDispatchedErr.reasonKey)
                assertTrue(com.steve1316.uma_android_automation.StartModule.gameRecoveryFailed)
                val miscSrc = source("$main/bot/misc/MiscTask.kt")
                val recoverFn = miscSrc.substringAfter("private fun recoverFrozenGame(): FrozenGameRecovery {").substringBefore("protected fun tapRaceTab()")
                assertTrue(
                    recoverFn.contains("if (reopen == GameReopen.NOT_DISPATCHED) return FrozenGameRecovery.Failed(miscFrozenReopenNotDispatchedResult())"),
                    "NOT_DISPATCHED reopen on a confirmed frozen game must halt unrecoverable instead of returning NotTriggered",
                )
            } finally {
                com.steve1316.uma_android_automation.StartModule.accessibilityHaltKey = prevKey
                com.steve1316.uma_android_automation.StartModule.gameRecoveryFailed = prevFailed
            }
        }

        @Test
        fun `misc recovery halt preserves actionable failure reason keys and leaves careerInFlight false on later misc queue runs`() {
            for (actionableKey in listOf("PURCHASE_PROMPT", "GAME_UPDATE_REQUIRED", "DATA_UPDATE")) {
                val err =
                    TaskResult.Error(
                        TaskResultCode.TASK_RESULT_UNHANDLED_EXCEPTION,
                        "The restarted game did not reach Home ($actionableKey)",
                        reasonKey = actionableKey,
                        careerStarted = false,
                    )
                val plan =
                    com.steve1316.uma_android_automation.StartModule.classifyRunErrorHalt(
                        result = err,
                        gameRecoveryFailed = true,
                        accessibilityHaltKey = null,
                        gameLoadingStalled = false,
                        stopOnError = false,
                        enableRunQueue = true,
                        enteredWithCareerInFlight = false,
                        runScenario = "Daily Races",
                        runNumber = 2,
                        startFromRun = 1,
                        coldStartConfirmedCareer = false,
                    )
                assertEquals(
                    actionableKey,
                    plan.reasonKey,
                    "classifyRunErrorHalt must preserve actionable recovery reasonKey $actionableKey instead of overwriting with GAME_UNRECOVERABLE",
                )
                assertFalse(
                    plan.careerInFlight,
                    "later misc queue run ($actionableKey) must not claim careerInFlight = true",
                )
            }

            // Generic unkeyed gameRecoveryFailed on a career run still defaults to GAME_UNRECOVERABLE and keeps careerInFlight.
            val unkeyedCareerErr =
                TaskResult.Error(
                    TaskResultCode.TASK_RESULT_UNHANDLED_EXCEPTION,
                    "Could not reach Home",
                    reasonKey = "",
                    careerStarted = false,
                )
            val careerPlan =
                com.steve1316.uma_android_automation.StartModule.classifyRunErrorHalt(
                    result = unkeyedCareerErr,
                    gameRecoveryFailed = true,
                    accessibilityHaltKey = null,
                    gameLoadingStalled = false,
                    stopOnError = false,
                    enableRunQueue = true,
                    enteredWithCareerInFlight = false,
                    runScenario = "URA Finale",
                    runNumber = 2,
                    startFromRun = 1,
                    coldStartConfirmedCareer = false,
                )
            assertEquals("GAME_UNRECOVERABLE", careerPlan.reasonKey)
            assertTrue(careerPlan.careerInFlight)

            val startSrc = source("$main/StartModule.kt")
            val recoveryBlock =
                startSrc
                    .substringAfter("if (gameRecoveryFailed) {")
                    .substringBefore("val accessibilityKey = effectiveAccessibilityHaltKey(")
            assertTrue(
                recoveryBlock.contains("val recoveryKey = errorHaltPlan.reasonKey") &&
                    recoveryBlock.contains("ledger.haltEnd = SessionEnd.RUN_HALTED") &&
                    recoveryBlock.contains("ledger.reasonKey = errorHaltPlan.reasonKey"),
                "gameRecoveryFailed halt block must preserve actionable reasonKeys instead of overwriting them with GAME_UNRECOVERABLE",
            )
        }

        @Test
        fun `unrecoverable game keeps careerInFlight for careers started on run 1 and resolveEffectiveRunResult preserves accessibilityHaltKey on unkeyed errors`() {
            // Part 1: Run 1 launched a career inside Game.start() (coldStartConfirmedCareer=false, careerStarted=true), then hit gameRecoveryFailed.
            val startedError =
                TaskResult.Error(
                    TaskResultCode.TASK_RESULT_UNHANDLED_EXCEPTION,
                    "unrecoverable screen",
                    reasonKey = "",
                    careerStarted = true,
                )
            val plan =
                com.steve1316.uma_android_automation.StartModule.classifyRunErrorHalt(
                    result = startedError,
                    gameRecoveryFailed = true,
                    accessibilityHaltKey = null,
                    gameLoadingStalled = false,
                    stopOnError = true,
                    enableRunQueue = true,
                    enteredWithCareerInFlight = false,
                    runScenario = "URA Finale",
                    runNumber = 1,
                    startFromRun = 1,
                    coldStartConfirmedCareer = false,
                )
            assertEquals(com.steve1316.uma_android_automation.StartModule.Companion.RunErrorHaltKind.GAME_UNRECOVERABLE, plan.kind)
            assertTrue(plan.careerInFlight, "GAME_UNRECOVERABLE must preserve careerInFlight when the first run launched a career")

            // Part 2: An Error carrying an empty reasonKey while accessibilityHaltKey is active must carry that key into effectiveResult for single-run reporting.
            val effective =
                com.steve1316.uma_android_automation.StartModule.resolveEffectiveRunResult(
                    result = startedError,
                    queueStopRequested = false,
                    queueStopReason = null,
                    queueSkipRequested = false,
                    accessibilityHaltKey = A11Y_TAPS_STOPPED,
                    unplayable = null,
                    runNumber = 1,
                ) as TaskResult.Error
            assertEquals(A11Y_TAPS_STOPPED, effective.reasonKey, "resolveEffectiveRunResult must attach active accessibilityHaltKey when result.reasonKey is empty")

            // A TaskResult.Error that already carries a specific non-empty reasonKey must keep that key instead of being overwritten by activeA11yKey.
            val keyedError =
                TaskResult.Error(
                    TaskResultCode.TASK_RESULT_QUEUE_NAVIGATION_FAILED,
                    "unspent skill points",
                    reasonKey = "UNSPENT_SKILL_POINTS",
                    careerStarted = true,
                )
            val preservedKeyed =
                com.steve1316.uma_android_automation.StartModule.resolveEffectiveRunResult(
                    result = keyedError,
                    queueStopRequested = false,
                    queueStopReason = null,
                    queueSkipRequested = false,
                    accessibilityHaltKey = A11Y_TAPS_STOPPED,
                    unplayable = null,
                    runNumber = 1,
                ) as TaskResult.Error
            assertEquals(
                "UNSPENT_SKILL_POINTS",
                preservedKeyed.reasonKey,
                "resolveEffectiveRunResult must preserve an existing non-empty specific reasonKey instead of overwriting it",
            )

            // Production wiring: gameRecoveryFailed branch in StartModule run loop reads errorHaltPlan.careerInFlight.
            val startSrc = source("$main/StartModule.kt")
            val recoveryBranch = startSrc.substringAfter("if (gameRecoveryFailed) {").substringBefore("val accessibilityKey =")
            assertTrue(
                recoveryBranch.contains("queueHaltCareerInFlight = errorHaltPlan.careerInFlight"),
                "gameRecoveryFailed halt branch must read errorHaltPlan.careerInFlight",
            )
        }

        @Test
        fun `accessibility halt classifier and ledger preserve a specific error reasonKey instead of overwriting it`() {
            val keyedError =
                TaskResult.Error(
                    TaskResultCode.TASK_RESULT_QUEUE_NAVIGATION_FAILED,
                    "unspent skill points",
                    reasonKey = "UNSPENT_SKILL_POINTS",
                    careerStarted = true,
                )
            val effective =
                com.steve1316.uma_android_automation.StartModule.resolveEffectiveRunResult(
                    result = keyedError,
                    queueStopRequested = false,
                    queueStopReason = null,
                    queueSkipRequested = false,
                    accessibilityHaltKey = A11Y_TAPS_STOPPED,
                    unplayable = null,
                    runNumber = 1,
                )
            val plan =
                com.steve1316.uma_android_automation.StartModule.classifyRunErrorHalt(
                    result = effective,
                    gameRecoveryFailed = false,
                    accessibilityHaltKey = A11Y_TAPS_STOPPED,
                    gameLoadingStalled = false,
                    stopOnError = true,
                    enableRunQueue = true,
                    enteredWithCareerInFlight = false,
                    runScenario = "URA Finale",
                    runNumber = 1,
                    startFromRun = 1,
                    coldStartConfirmedCareer = false,
                )
            assertEquals(com.steve1316.uma_android_automation.StartModule.Companion.RunErrorHaltKind.ACCESSIBILITY_HALT, plan.kind)
            assertEquals(
                "UNSPENT_SKILL_POINTS",
                plan.reasonKey,
                "classifyRunErrorHalt must keep a specific error reasonKey when an accessibility halt also fired",
            )

            // When the error has no specific key, the accessibility key still applies.
            val unkeyedPlan =
                com.steve1316.uma_android_automation.StartModule.classifyRunErrorHalt(
                    result = TaskResult.Error(TaskResultCode.TASK_RESULT_UNHANDLED_EXCEPTION, "boom", reasonKey = "", careerStarted = true),
                    gameRecoveryFailed = false,
                    accessibilityHaltKey = A11Y_TAPS_STOPPED,
                    gameLoadingStalled = false,
                    stopOnError = true,
                    enableRunQueue = true,
                    enteredWithCareerInFlight = false,
                    runScenario = "URA Finale",
                    runNumber = 1,
                    startFromRun = 1,
                    coldStartConfirmedCareer = false,
                )
            assertEquals(A11Y_TAPS_STOPPED, unkeyedPlan.reasonKey)
            val specificReason =
                com.steve1316.uma_android_automation.StartModule.accessibilityHaltReason(
                    runNumber = 1,
                    planReasonKey = plan.reasonKey,
                    accessibilityKey = A11Y_TAPS_STOPPED,
                )
            assertTrue(specificReason.contains("UNSPENT_SKILL_POINTS"), "expected preserved key in halt reason, got: $specificReason")
            val defaultReason =
                com.steve1316.uma_android_automation.StartModule.accessibilityHaltReason(
                    runNumber = 1,
                    planReasonKey = unkeyedPlan.reasonKey,
                    accessibilityKey = A11Y_TAPS_STOPPED,
                )
            assertEquals("run 1 stopped because its taps changed nothing and could not be repaired ($A11Y_TAPS_STOPPED)", defaultReason)

            val start = source("$main/StartModule.kt")
            val a11yBranch = start.substringAfter("val accessibilityKey = effectiveAccessibilityHaltKey(accessibilityHaltKey, effectiveResult)").substringBefore("if (gameLoadingStalled)")
            assertTrue(
                a11yBranch.contains("ledger.reasonKey = errorHaltPlan.reasonKey"),
                "StartModule accessibility halt branch must write errorHaltPlan.reasonKey to the ledger",
            )
            assertTrue(
                a11yBranch.contains("accessibilityHaltReason(i, errorHaltPlan.reasonKey, accessibilityKey)"),
                "StartModule accessibility halt log and queueHaltReason must surface preserved errorHaltPlan.reasonKey",
            )
        }

        @Test
        fun `queue skip does not override gameRecoveryFailed in Task interruptResult or StartModule effective result`() {
            val unsafeClass = Class.forName("sun.misc.Unsafe")
            val theUnsafe = unsafeClass.getDeclaredField("theUnsafe").apply { isAccessible = true }.get(null)
            val gameObj = unsafeClass.getMethod("allocateInstance", Class::class.java).invoke(theUnsafe, Game::class.java) as Game
            Game::class.java.getDeclaredField("connectionLostReason").apply {
                isAccessible = true
                set(gameObj, null)
            }
            Game::class.java.getDeclaredField("careerStartedInRun").apply {
                isAccessible = true
                setBoolean(gameObj, true)
            }
            val task =
                unsafeClass.getMethod("allocateInstance", Class::class.java)
                    .invoke(theUnsafe, com.steve1316.uma_android_automation.bot.campaigns.Grandmasters::class.java) as Task
            DialogHandler::class.java.getDeclaredField("game").apply {
                isAccessible = true
                set(task, gameObj)
            }
            val interruptMethod = Task::class.java.getDeclaredMethod("interruptResult", InterruptedException::class.java).apply { isAccessible = true }

            val prevRunning = com.steve1316.automation_library.utils.BotService.isRunning
            val prevStop = com.steve1316.uma_android_automation.StartModule.queueStopRequested
            val prevSkip = com.steve1316.uma_android_automation.StartModule.queueSkipRequested
            val prevRecoveryFailed = com.steve1316.uma_android_automation.StartModule.gameRecoveryFailed
            val prevA11yKey = com.steve1316.uma_android_automation.StartModule.accessibilityHaltKey
            try {
                com.steve1316.automation_library.utils.BotService.isRunning = true
                com.steve1316.uma_android_automation.StartModule.queueStopRequested = false
                com.steve1316.uma_android_automation.StartModule.queueSkipRequested = true
                com.steve1316.uma_android_automation.StartModule.gameRecoveryFailed = true
                com.steve1316.uma_android_automation.StartModule.accessibilityHaltKey = null

                val result = interruptMethod.invoke(task, InterruptedException("game recovery failed")) as TaskResult
                assertTrue(
                    result is TaskResult.Error && result.code == TaskResultCode.TASK_RESULT_UNHANDLED_EXCEPTION,
                    "Task.interruptResult must not coerce gameRecoveryFailed into TASK_RESULT_SKIPPED_BY_QUEUE, got $result",
                )
                assertEquals("GAME_UNRECOVERABLE", (result as TaskResult.Error).reasonKey)
                assertTrue(result.careerStarted)

                val effective =
                    com.steve1316.uma_android_automation.StartModule.resolveEffectiveRunResult(
                        result = TaskResult.Success(TaskResultCode.TASK_RESULT_SKIPPED_BY_QUEUE, "skipped"),
                        queueStopRequested = false,
                        queueStopReason = null,
                        queueSkipRequested = true,
                        accessibilityHaltKey = null,
                        unplayable = null,
                        runNumber = 1,
                        gameRecoveryFailed = true,
                    )
                assertTrue(effective is TaskResult.Error && effective.code == TaskResultCode.TASK_RESULT_UNHANDLED_EXCEPTION)
                assertEquals("GAME_UNRECOVERABLE", (effective as TaskResult.Error).reasonKey)

                val start = source("$main/StartModule.kt")
                val effectiveBlock = start.substringAfter("val effectiveResult =").substringBefore("if (finishesLastCareer(")
                assertTrue(
                    effectiveBlock.contains("gameRecoveryFailed || effectiveAccessibilityHaltKey(accessibilityHaltKey, result) != null") &&
                        effectiveBlock.contains("gameRecoveryFailed = gameRecoveryFailed"),
                    "StartModule effectiveResult must route gameRecoveryFailed ahead of queueSkipRequested",
                )
            } finally {
                com.steve1316.automation_library.utils.BotService.isRunning = prevRunning
                com.steve1316.uma_android_automation.StartModule.queueStopRequested = prevStop
                com.steve1316.uma_android_automation.StartModule.queueSkipRequested = prevSkip
                com.steve1316.uma_android_automation.StartModule.gameRecoveryFailed = prevRecoveryFailed
                com.steve1316.uma_android_automation.StartModule.accessibilityHaltKey = prevA11yKey
            }
        }
    }

    @Nested
    @DisplayName("the watchdog's clock")
    inner class Clock {
        @Test
        fun `a wall-clock jump does not move the watchdog's age, only the monotonic clock does`() {
            val real = Game.watchdogClock
            var monotonic = 1_000_000L
            try {
                Game.watchdogClock = { monotonic }
                Game.heartbeat()
                assertEquals(0L, Game.heartbeatAgeMs(), "the wall clock is far from the fake monotonic one, and must not be read")
                monotonic += 5_000L
                assertEquals(5_000L, Game.heartbeatAgeMs())
            } finally {
                Game.watchdogClock = real
                Game.heartbeat()
            }
        }

        @Test
        fun `the heartbeat and the watchdog read only the monotonic clock, and the ledger's file keeps the wall clock`() {
            for (name in listOf("fun heartbeat()", "internal fun heartbeatAgeMs()", "private fun startWatchdog(")) {
                assertFalse(body(game, name).contains("currentTimeMillis"), name)
            }
            assertTrue(game.contains("internal var watchdogClock: () -> Long = { SystemClock.elapsedRealtime() }"))
            assertTrue(game.contains("private var lastHeartbeatMs: Long = watchdogClock()"))
            assertTrue(body(game, "private fun startWatchdog(").contains("val age = heartbeatAgeMs()"))
            assertTrue(source("$main/QueueReport.kt").contains("writeHeartbeat(context.filesDir, sessionId, System.currentTimeMillis())"))
        }
    }
}
