package com.steve1316.uma_android_automation.bot

import com.steve1316.uma_android_automation.DebugTestGate
import com.steve1316.uma_android_automation.components.ButtonCancel
import com.steve1316.uma_android_automation.components.ButtonOk
import com.steve1316.uma_android_automation.components.DialogAgeConfirmation
import com.steve1316.uma_android_automation.components.DialogExternalLink
import com.steve1316.uma_android_automation.components.DialogPurchaseAlarmClock
import com.steve1316.uma_android_automation.components.DialogPurchaseDailyRaceTicket
import com.steve1316.uma_android_automation.utils.FixturePng
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import java.io.File
import kotlin.math.sqrt

/**
 * The unknown-screen recovery ladder's game-relaunch decisions, plus source guards that pin the
 * 2026-07-21 incident fix in place: the in-app relaunch must not tear down a live game task
 * (CLEAR_TASK killed a live foreground game), and a stop after a failed relaunch must pause the
 * queue rather than march the next run onto a dead or foreign screen.
 */
@DisplayName("Unknown-screen recovery")
class UnknownScreenRecoveryTest {
    private val threshold = 22
    private val maxAttempts = 3

    @Nested
    @DisplayName("shouldRelaunchGame")
    inner class ShouldRelaunch {
        @Test
        fun `fires exactly at the threshold with budget left and a career observed`() {
            assertTrue(shouldRelaunchGame(threshold, threshold, attemptsUsed = 0, maxAttempts, careerObserved = true))
        }

        @Test
        fun `does not fire off the threshold count`() {
            assertFalse(shouldRelaunchGame(threshold - 1, threshold, 0, maxAttempts, true))
            assertFalse(shouldRelaunchGame(threshold + 1, threshold, 0, maxAttempts, true))
        }

        @Test
        fun `never fires before a career was observed (a parked pre-career lobby is not relaunched)`() {
            assertFalse(shouldRelaunchGame(threshold, threshold, 0, maxAttempts, careerObserved = false))
        }

        @Test
        fun `retries across the episode up to the budget, then stops relaunching`() {
            assertTrue(shouldRelaunchGame(threshold, threshold, attemptsUsed = 0, maxAttempts, true))
            assertTrue(shouldRelaunchGame(threshold, threshold, attemptsUsed = 1, maxAttempts, true))
            assertTrue(shouldRelaunchGame(threshold, threshold, attemptsUsed = 2, maxAttempts, true))
            // Budget spent: the 4th climb to the threshold no longer relaunches (falls through to stop).
            assertFalse(shouldRelaunchGame(threshold, threshold, attemptsUsed = 3, maxAttempts, true))
        }

        @Test
        fun `early blank-transition reopen fires before threshold while respecting career observation and restart budget`() {
            assertTrue(shouldRelaunchGame(count = 6, threshold = threshold, attemptsUsed = 0, maxAttempts = maxAttempts, careerObserved = true, earlyBlankTransition = true))
            assertFalse(shouldRelaunchGame(count = 6, threshold = threshold, attemptsUsed = 0, maxAttempts = maxAttempts, careerObserved = false, earlyBlankTransition = true))
            assertFalse(shouldRelaunchGame(count = 6, threshold = threshold, attemptsUsed = maxAttempts, maxAttempts = maxAttempts, careerObserved = true, earlyBlankTransition = true))
        }
    }

    @Nested
    @DisplayName("Blank or striped transition screen early reopen")
    inner class BlankTransitionDetection {
        @Test
        fun `detects bright blank and uniform striped transition frames while rejecting near-black screens and every real full-height game fixture`() {
            val solidWhite = IntArray(HOME_GRID_W * HOME_GRID_H) { 250 }
            val solidBlack = IntArray(HOME_GRID_W * HOME_GRID_H) { 4 }
            val paleStripedWipe =
                IntArray(HOME_GRID_W * HOME_GRID_H) { idx ->
                    val gx = idx % HOME_GRID_W
                    val gy = idx / HOME_GRID_W
                    if (((gx + gy) / 2) % 2 == 0) 244 else 222
                }
            val darkStripedWipe =
                IntArray(HOME_GRID_W * HOME_GRID_H) { idx ->
                    val gy = idx / HOME_GRID_W
                    if (gy % 2 == 0) 15 else 240
                }
            // Non-uniform third-band two-tone grids (high edge density, 0 mid-tones, 100% near-bands)
            // must fail the third-band luminance uniformity check.
            val splitGradientTwoTone =
                IntArray(HOME_GRID_W * HOME_GRID_H) { idx ->
                    val gx = idx % HOME_GRID_W
                    val gy = idx / HOME_GRID_W
                    when {
                        gy < HOME_GRID_H / 3 -> 15
                        gy < (HOME_GRID_H * 2) / 3 -> if ((gx + gy) % 2 == 0) 15 else 240
                        else -> 240
                    }
                }
            val centeredTwoToneCard =
                IntArray(HOME_GRID_W * HOME_GRID_H) { idx ->
                    val gx = idx % HOME_GRID_W
                    val gy = idx / HOME_GRID_W
                    if (gy in (HOME_GRID_H / 3) until ((HOME_GRID_H * 2) / 3)) {
                        if ((gx + gy) % 2 == 0) 15 else 240
                    } else {
                        15
                    }
                }
            assertTrue(isBlankOrStripedTransitionFrame(solidWhite))
            assertFalse(isBlankOrStripedTransitionFrame(solidBlack), "near-black screens must not trigger early reopen")
            assertTrue(isBlankOrStripedTransitionFrame(paleStripedWipe))
            assertTrue(isBlankOrStripedTransitionFrame(darkStripedWipe))
            assertFalse(isBlankOrStripedTransitionFrame(splitGradientTwoTone), "non-uniform top/mid/bottom thirds must fail")
            assertFalse(isBlankOrStripedTransitionFrame(centeredTwoToneCard), "centered two-tone card with matching top/bottom thirds must fail")

            // Real bright loading capture matches positively; near-black in-game menus, tallying screens,
            // and every other full-height PNG fixture under resources/fixtures stay negative.
            val positiveTransitionFixtures = setOf("titlescreen/now_loading.png")
            val mustNotReopenFixtures =
                listOf(
                    "grandconcert/concert_playback_menu.png",
                    "tallying/team_race_tallying.png",
                    "dailyraces/mumu_counter_0of6.png",
                    "racestall/gm_turn78_dark_cutscene_now.png",
                )
            val fixturesRoot = requireNotNull(repoFile("android/app/src/test/resources/fixtures/frozengame/live_training_1.png").parentFile?.parentFile)
            for (rel in positiveTransitionFixtures) {
                val img = File(fixturesRoot, rel).inputStream().use { FixturePng.read(it) }
                val grid = frozenFrameGrid(img.width, img.height, button = null, topInset = 0) { x, y -> img.getRGB(x, y) }
                assertTrue(isBlankOrStripedTransitionFrame(grid), "expected real bright loading capture to match: $rel")
            }
            for (rel in mustNotReopenFixtures) {
                val img = File(fixturesRoot, rel).inputStream().use { FixturePng.read(it) }
                val grid = frozenFrameGrid(img.width, img.height, button = null, topInset = 0) { x, y -> img.getRGB(x, y) }
                assertFalse(isBlankOrStripedTransitionFrame(grid), "near-black in-game screen must not trigger early reopen: $rel")
            }
            var checkedFixtures = 0
            fixturesRoot.walkTopDown().filter { it.isFile && it.extension == "png" }.forEach { pngFile ->
                val rel = pngFile.relativeTo(fixturesRoot).path.replace('\\', '/')
                if (rel in positiveTransitionFixtures || rel.startsWith("racestall/")) return@forEach
                val img = pngFile.inputStream().use { FixturePng.read(it) }
                if (img.height < 1000) return@forEach
                val grid = frozenFrameGrid(img.width, img.height, button = null, topInset = 0) { x, y -> img.getRGB(x, y) }
                checkedFixtures++
                assertFalse(
                    isBlankOrStripedTransitionFrame(grid),
                    "real screen fixture must not match blank/striped transition detector: $rel",
                )
            }
            assertTrue(checkedFixtures >= 45, "expected >= 45 full-height fixtures checked, got $checkedFixtures")
        }

        @Test
        fun `BlankTransitionWatch triggers only after sustained unchanged blank frames and resets on change or real UI`() {
            val blank = IntArray(HOME_GRID_W * HOME_GRID_H) { 246 }
            val differentBlank = IntArray(HOME_GRID_W * HOME_GRID_H) { 205 }
            val realUi = IntArray(HOME_GRID_W * HOME_GRID_H) { idx -> ((idx * 37) % 220) + 15 }
            val watch = BlankTransitionWatch()

            // 5 captures or < 15 s stay false; 6th capture at >= 15 s triggers.
            for (tick in 0 until BLANK_TRANSITION_MIN_CAPTURES - 1) {
                assertFalse(watch.record(blank, tick * 3_000L), "tick $tick must not trigger early")
            }
            assertFalse(watch.record(blank, BLANK_TRANSITION_MIN_STILL_MS - 1L), "under 15 s must stay false")
            assertTrue(watch.record(blank, BLANK_TRANSITION_MIN_STILL_MS), "6+ unchanged blank frames over 15 s must trigger")

            // A single live UI frame resets the streak completely.
            assertFalse(watch.record(realUi, BLANK_TRANSITION_MIN_STILL_MS + 1_000L))
            assertFalse(watch.record(blank, BLANK_TRANSITION_MIN_STILL_MS + 20_000L))

            // Changing from one blank shade to another restarts the window.
            val watch2 = BlankTransitionWatch()
            for (tick in 0 until 4) assertFalse(watch2.record(blank, tick * 4_000L))
            assertFalse(watch2.record(differentBlank, 16_000L))
            assertFalse(watch2.record(differentBlank, 20_000L))

            // Campaign.recoverFromUnknownScreen wires BlankTransitionWatch ahead of gestureRebindThresholds without touching GameRestart.
            val recover =
                sourceFile("bot/Campaign.kt")
                    .readText()
                    .replace("\r\n", "\n")
                    .substringAfter("private fun recoverFromUnknownScreen(count: Int) {")
            val detectIdx = recover.indexOf("val blankTransitionStuck =")
            val rebindIdx = recover.indexOf("if (count in gestureRebindThresholds) {\n            if (!blankTransitionStuck) {")
            val relaunchIdx = recover.indexOf("earlyBlankTransition = blankTransitionStuck")
            assertTrue(detectIdx in 0 until rebindIdx && rebindIdx < relaunchIdx)
        }
    }

    @Nested
    @DisplayName("stopIsGameUnrecoverable")
    inner class StopUnrecoverable {
        @Test
        fun `a stop after at least one relaunch attempt pauses the queue`() {
            assertTrue(stopIsGameUnrecoverable(1))
            assertTrue(stopIsGameUnrecoverable(maxAttempts))
        }

        @Test
        fun `a stop with no relaunch attempted stays a generic error`() {
            assertFalse(stopIsGameUnrecoverable(0))
        }
    }

    @Nested
    @DisplayName("source guard")
    inner class SourceGuard {
        @Test
        fun `restartGame re-fronts the game and never tears down a live task with CLEAR_TASK`() {
            val game = sourceFile("bot/Game.kt").readText().replace("\r\n", "\n")
            assertTrue(
                game.contains("fun restartGame(waitAfterLaunch: Double = 20.0): Boolean = reopenGame(attempt = 1, waitAfterLaunch = waitAfterLaunch)"),
                "the navigator's single relaunch stays the first-attempt re-front",
            )
            // CLEAR_TASK against a live game killed it: it exists only behind launchGame's clearTask flag, and only the restart sequence passes true,
            // after its kill window or after Close app on Android's "isn't responding" dialog.
            assertEquals(1, Regex("FLAG_ACTIVITY_CLEAR_TASK").findAll(game).count())
            assertTrue(game.contains("if (clearTask) Intent.FLAG_ACTIVITY_CLEAR_TASK else Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED"))
            assertFalse(game.contains("launchGame(clearTask = true)") || game.contains("launchGame(true)"))
            assertTrue(game.contains("launch = { clearTask -> launchGame(clearTask).also { lastLaunchFresh = clearTask } },"))
            val restart = sourceFile("bot/GameRestart.kt").readText().replace("\r\n", "\n").substringAfter("internal fun restartFrozenGame(")
            val lastKill = restart.indexOf("        killGame()\n    }\n    sleep(GAME_LAUNCH_SECONDS_AFTER_HOME - elapsed)")
            assertTrue(lastKill > restart.indexOf("pressHome()"), "the kill calls come after Home")
            assertTrue(restart.indexOf("launch(true)") > lastKill, "the fresh-task launch comes after the whole kill window")
            assertEquals(1, Regex("""launch\(true\)""").findAll(restart).count())
        }

        @Test
        fun `the fresh-task launch after Android's not-responding dialog follows only a performed Close app`() {
            val restart = sourceFile("bot/GameRestart.kt").readText().replace("\r\n", "\n")
            val relaunch = restart.substringAfter("internal fun relaunchClosedGame(").substringBefore("\n}\n")
            assertTrue(relaunch.indexOf("sleep(ANR_CLOSE_SETTLE_SECONDS)") in 0 until relaunch.indexOf("launch(true)"))
            val frozen = restart.substringAfter("internal fun restartFrozenGame(")
            assertEquals(1, Regex(Regex.escape("relaunchClosedGame(")).findAll(frozen).count())
            assertTrue(frozen.contains("TitleWait.ANR_CLOSED -> {\n                anrClosed = true\n                relaunchClosedGame(launch, titleShowing, sleep)"))
            val campaign = sourceFile("bot/Campaign.kt").readText().replace("\r\n", "\n")
            assertEquals(1, Regex(Regex.escape("relaunchAfterAnrClose()")).findAll(campaign).count())
            assertTrue(campaign.contains("&& game.closeAnrDialog()) {\n            unresponsiveGameReopens++\n            val reopen = game.relaunchAfterAnrClose()"))
        }

        @Test
        fun `the kill route is only taken where Android lets an app close another app, and only after Home`() {
            val game = sourceFile("bot/Game.kt").readText().replace("\r\n", "\n")
            val reopen = game.substringAfter("internal fun reopenGame(").substringBefore("\n    }\n")
            assertTrue(reopen.contains("if (!reopenClosesGame(attempt, Build.VERSION.SDK_INT)) {"))
            // A Home press that was not dispatched must stop the kill route: the lambda returns the real result.
            assertTrue(reopen.contains("(dispatched=\$pressed).\")\n                    pressed\n                },"))
            assertEquals(1, Regex("""\.killBackgroundProcesses\(""").findAll(game).count(), "one kill site")
            assertTrue(game.substringAfter("private fun killGameProcess()").substringBefore("\n    }\n").contains("killBackgroundProcesses(GAME_PACKAGE)"))
            val manifest = File(kotlinRoot(), "../../../../AndroidManifest.xml").readText()
            assertTrue(manifest.contains("<uses-permission android:name=\"android.permission.KILL_BACKGROUND_PROCESSES\" />"))
        }

        @Test
        fun `the reopen acts before it logs through MessageLog, and counts only what it dispatched`() {
            val game = sourceFile("bot/Game.kt").readText().replace("\r\n", "\n")
            val reopen = game.substringAfter("internal fun reopenGame(").substringBefore("\n    }\n")
            val steps = reopen.substringAfter("restartFrozenGame(").substringBefore("return when (result)")
            assertFalse(steps.contains("MessageLog"), "the steps log with android.util.Log only")
            for (helper in listOf("private fun launchGame(", "private fun killGameProcess(")) {
                assertFalse(game.substringAfter(helper).substringBefore("\n    }\n").contains("MessageLog"), helper)
            }
            // Re-front, restarted, not restarted, and the re-front after an unchanged screen; never when nothing was dispatched.
            assertEquals(4, Regex("""SessionTally\.gameRelaunches\.incrementAndGet\(\)""").findAll(reopen).count())
            assertFalse(reopen.substringAfter("FrozenGameRestart.NOT_DISPATCHED ->").contains("SessionTally"))

            val campaign = sourceFile("bot/Campaign.kt").readText().replace("\r\n", "\n")
            val rung = campaign.substringAfter("if (shouldRelaunchGame(").substringBefore("if (DialogUtils.check(game.imageUtils))")
            val act = rung.indexOf("val reopen = game.reopenGame(gameRestartAttemptsThisEpisode)")
            assertTrue(act >= 0 && act < rung.indexOf("MessageLog"), "the ladder reopens before it logs")
            assertTrue(rung.contains("if (reopen != GameReopen.NOT_DISPATCHED) {"))
            assertFalse(campaign.contains("relaunching the game"), "the ladder no longer claims a relaunch before one happened")
        }

        @Test
        fun `the recovery log says the game is reopened, since a running game keeps its process`() {
            // The intent re-fronts a live game and the pid stays the same, so "relaunching" misled readers into thinking it was restarted.
            val game = sourceFile("bot/Game.kt").readText()
            val body = game.substring(game.indexOf("fun restartGame("), game.indexOf("fun start()"))
            assertFalse("Relaunching the game" in body)
            assertTrue("[RECOVERY] Reopening the game" in body && "not restarted" in body)
            val campaign = sourceFile("bot/Campaign.kt").readText()
            assertFalse("did not help - relaunching the game" in campaign)
            assertFalse("\$gameRestartAttemptsThisEpisode relaunch " in campaign)
            assertTrue("did not help - reopening the game" in campaign)
        }

        @Test
        fun `the reopen's words claim only what the app can see`() {
            val game = sourceFile("bot/Game.kt").readText().replace("\r\n", "\n")
            val reopen = game.substringAfter("internal fun reopenGame(").substringBefore("\n    }\n")
            val restarted = reopen.substringAfter("FrozenGameRestart.RESTARTED, FrozenGameRestart.RESTARTED_ON_PLAIN_LAUNCH ->").substringBefore("GameReopen.RESTARTED")
            assertTrue(restarted.contains("asked to close") && !restarted.contains(", closed and"), "a kill is asked for, never proven")
            val notRestarted = reopen.substringAfter("FrozenGameRestart.NOT_RESTARTED ->").substringBefore("GameReopen.NOT_RESTARTED")
            assertFalse(notRestarted.contains("twice") || notRestarted.contains("either time"), "one of the two launches may not have been dispatched")
            val unchanged = reopen.substringAfter("FrozenGameRestart.SCREEN_UNCHANGED_AFTER_HOME ->").substringBefore("GameReopen.REFRONTED")
            assertTrue(unchanged.contains("Home did not clearly leave the game") && !unchanged.contains("is stuck"), "the cause is not known")
        }

        @Test
        fun `the restart test is an explicit diagnostic that makes the ladder's second-attempt call and taps nothing`() {
            val campaign = sourceFile("bot/Campaign.kt").readText().replace("\r\n", "\n")
            assertTrue("debugMode_startGameRestartTest" in DebugTestGate.ALL_KEYS)
            assertTrue(campaign.contains("\"debugMode_startGameRestartTest\" to ::startGameRestartTest,"))
            val body = campaign.substringAfter("open fun startGameRestartTest() {").substringBefore("\n    }\n")
            assertTrue(body.contains("game.reopenGame(attempt = 2)"))
            for (forbidden in listOf("tap(", "tapCoordinate(", "swipe(", ".click(", "restartGame(")) assertFalse(body.contains(forbidden), forbidden)
            val rung = campaign.substringAfter("if (shouldRelaunchGame(").substringBefore("if (DialogUtils.check(game.imageUtils))")
            assertTrue(rung.contains("game.reopenGame(gameRestartAttemptsThisEpisode)"), "the diagnostic makes the rung's own call")
        }

        @Test
        fun `the relaunch rung is bounded by the retry helper, not a one-shot boolean`() {
            val campaign = sourceFile("bot/Campaign.kt").readText()
            assertTrue("shouldRelaunchGame(" in campaign, "the ladder gates the relaunch through the bounded helper")
            assertTrue("gameRestartAttemptsThisEpisode++" in campaign, "each attempt is counted against the budget")
            assertFalse("gameRestartAttemptedThisEpisode" in campaign, "the old one-shot boolean is gone")
        }

        @Test
        fun `an unrecoverable stop flags the queue-pause before throwing`() {
            val campaign = sourceFile("bot/Campaign.kt").readText()
            val cap = campaign.indexOf("count >= maxUnknownScreenBeforeStop")
            val flag = campaign.indexOf("StartModule.gameRecoveryFailed = true", cap)
            val guard = campaign.indexOf("stopIsGameUnrecoverable(", cap)
            val throwAt = campaign.indexOf("throw InterruptedException(", cap)
            assertTrue(guard in cap until throwAt, "the pause flag is gated on stopIsGameUnrecoverable")
            assertTrue(flag in cap until throwAt, "the queue-pause flag is set before the stop throw")
        }

        @Test
        fun `the queue pauses on game-recovery failure regardless of stopOnError`() {
            val start = sourceFile("StartModule.kt").readText()
            // Inside the queue result evaluation's else-branch, the gameRecoveryFailed check must come
            // before the stopOnError branch so it wins regardless of the user's stopOnError setting.
            val elseBranch = start.indexOf("// Error, timeout, connection error, etc.")
            val recoveryCheck = start.indexOf("if (gameRecoveryFailed)", elseBranch)
            val stopOnErrorCheck = start.indexOf("if (stopOnError)", elseBranch)
            assertTrue(recoveryCheck in elseBranch until stopOnErrorCheck, "the recovery-failure pause is checked before stopOnError")
            assertTrue(start.indexOf("break", recoveryCheck) < stopOnErrorCheck, "a recovery failure breaks the queue loop")
        }

        @Test
        fun `the queue-pause flag is reset at the start of every session`() {
            val start = sourceFile("StartModule.kt").readText().replace("\r\n", "\n")
            val reset = start.indexOf("Reset queue control flags at the start of every new session.")
            assertTrue(reset > 0)
            assertTrue(start.indexOf("gameRecoveryFailed = false", reset) in reset until (reset + 400), "the flag is reset alongside the other queue flags")
        }
    }

    @Nested
    @DisplayName("own screen in front")
    inner class OwnUiInFront {
        private val main by lazy { sourceFile("MainActivity.kt").readText().replace("\r\n", "\n") }
        private val campaign by lazy { sourceFile("bot/Campaign.kt").readText().replace("\r\n", "\n") }
        private val racing by lazy { sourceFile("bot/Racing.kt").readText().replace("\r\n", "\n") }
        private val unityCup by lazy { sourceFile("bot/campaigns/UnityCup.kt").readText().replace("\r\n", "\n") }
        private val game by lazy { sourceFile("bot/Game.kt").readText().replace("\r\n", "\n") }

        @Test
        fun `waits instead of tapping while our screen is in front`() {
            var waits = 0
            assertTrue(holdForOwnUi(ownUiInFront = true) { waits++ })
            assertEquals(1, waits)
        }

        @Test
        fun `taps as before while the game is in front`() {
            var waits = 0
            assertFalse(holdForOwnUi(ownUiInFront = false) { waits++ })
            assertEquals(0, waits)
        }

        @Test
        fun `the flag follows the activity lifecycle and a new process starts with the game assumed in front`() {
            val onResume = main.substringAfter("override fun onResume()").substringBefore("}")
            val onPause = main.substringAfter("override fun onPause()").substringBefore("}")
            assertTrue("OwnUiForeground.resumed = true" in onResume)
            assertTrue("OwnUiForeground.resumed = false" in onPause)
            assertTrue(onPause.indexOf("OwnUiForeground.resumed = false") < onPause.indexOf("super.onPause()"), "cleared before the pause completes")
            assertTrue("OwnUiForeground.resumed = true" !in main.substringAfter("override fun onPause()"), "nothing sets it after onPause")
            val flag = sourceFile("bot/UnknownScreenRecovery.kt").readText().replace("\r\n", "\n").substringAfter("internal object OwnUiForeground {")
            assertTrue(flag.substringBefore("}").contains("var resumed: Boolean = false"), "a new process never holds input")
            val writers = Regex("""OwnUiForeground\.resumed = """)
            assertEquals(2, writers.findAll(main).count())
            assertEquals(0, writers.findAll(game + campaign + racing + unityCup).count(), "only the activity lifecycle writes it")
        }

        @Test
        fun `the game helper reads the lifecycle flag`() {
            val helper = game.substringAfter("fun holdBlindInputForOwnUi(): Boolean {").substringBefore("\n    }\n")
            assertTrue("holdForOwnUi(OwnUiForeground.resumed)" in helper)
            assertTrue("wait(" in helper, "the hold waits, keeping the stall watchdog's heartbeat")
        }

        @Test
        fun `an unknown tick with our screen in front neither counts nor recovers`() {
            val hold = campaign.indexOf("} else if (game.holdBlindInputForOwnUi()) {")
            val increment = campaign.indexOf("consecutiveUnknownScreenCount++")
            assertTrue(hold in 0 until increment, "held before the streak advances")
            val branch = campaign.substring(hold, campaign.indexOf("} else", hold + 1))
            assertTrue("detectedKnownScreen = false" in branch, "the streak is neither reset nor advanced")
            assertTrue("recoverFromUnknownScreen" !in branch && "tap(" !in branch)
            assertEquals(1, Regex("""recoverFromUnknownScreen\(consecutiveUnknownScreenCount\)""").findAll(campaign).count())
            assertTrue(campaign.indexOf("recoverFromUnknownScreen(consecutiveUnknownScreenCount)") > increment, "recovery runs only on a counted tick")
        }

        @Test
        fun `race-loop blind taps are held too`() {
            assertTrue(racing.contains("if (!game.holdBlindInputForOwnUi()) {\n                        Log.d(TAG, \"[DEBUG] runRaceWithRetries:: No components detected."))
            val timedFallback = "val heldMs = game.heldMsForOwnUi()\n                    if (heldMs != null) startTime += heldMs else game.tap(350.0, 750.0, taps = 3)"
            assertTrue(racing.contains(timedFallback))
            assertTrue(unityCup.contains(timedFallback))
            val literalTaps = Regex("""game\.tap\(\d""")
            assertEquals(2, literalTaps.findAll(racing).count())
            assertEquals(1, literalTaps.findAll(unityCup).count())
        }

        @Test
        fun `waitForGameForeground re-checks stop after refocus sleep so no tap fires after stop`() {
            var ownUi = true
            var stop = false
            var refocusRan = false
            org.junit.jupiter.api.Assertions.assertThrows(InterruptedException::class.java) {
                waitForGameForeground(
                    ownUiInFront = { ownUi },
                    stopRequested = { stop },
                    step = { ownUi = false },
                    refocusWait = {
                        refocusRan = true
                        stop = true
                    },
                )
            }
            assertTrue(refocusRan, "stop arrived during the post-pause refocus sleep")

            // When no stop arrives during refocus, waitForGameForeground returns true (it held).
            ownUi = true
            stop = false
            assertTrue(
                waitForGameForeground(
                    ownUiInFront = { ownUi },
                    stopRequested = { stop },
                    step = { ownUi = false },
                    refocusWait = {},
                ),
            )
            // When the game is already in front, it returns false without sleeping.
            var slept = false
            assertFalse(
                waitForGameForeground(
                    ownUiInFront = { false },
                    stopRequested = { false },
                    step = { slept = true },
                    refocusWait = { slept = true },
                ),
            )
            assertFalse(slept)
        }
    }

    @Nested
    @DisplayName("time held for our own screen stays off the race caps")
    inner class HeldTimeOffRaceCaps {
        private val racing by lazy { sourceFile("bot/Racing.kt").readText().replace("\r\n", "\n") }
        private val unityCup by lazy { sourceFile("bot/campaigns/UnityCup.kt").readText().replace("\r\n", "\n") }

        /** One pass of a capped loop's fallback: [heldForMs] of our own screen in front, the loop's start moved by what was held. */
        private fun elapsedAfterFallback(heldForMs: Long?): Long {
            var now = 1_000L
            var startTime = now
            val heldMs = heldMsForOwnUi({ now }) {
                if (heldForMs == null) return@heldMsForOwnUi false
                now += heldForMs
                true
            }
            if (heldMs != null) startTime += heldMs else now += 50
            return now - startTime
        }

        @Test
        fun `a hold longer than the 30 s finalize cap does not end the race`() {
            val maxTimeMs = 30_000L
            assertTrue(elapsedAfterFallback(heldForMs = 5 * 60_000L) < maxTimeMs)
            val loop = racing.substringAfter("fun finalizeRaceResults(").substringBefore("return false\n    }")
            assertTrue(loop.contains("var startTime: Long = System.currentTimeMillis()"))
            assertTrue(loop.contains("while (System.currentTimeMillis() - startTime < maxTimeMs)"))
            assertTrue(loop.contains("if (heldMs != null) startTime += heldMs else game.tap(350.0, 750.0, taps = 3)"))
        }

        @Test
        fun `a hold longer than the 120 s Unity Cup cap does not abort the race event`() {
            val executionTimeThresholdMs = 120_000L
            assertTrue(elapsedAfterFallback(heldForMs = 10 * 60_000L) <= executionTimeThresholdMs)
            val loop = unityCup.substringAfter("val executionTimeThresholdMs = 120000").substringBefore("\n    }\n")
            assertTrue(loop.contains("var startTime = System.currentTimeMillis()"))
            assertTrue(loop.contains("System.currentTimeMillis() - startTime > executionTimeThresholdMs"))
            assertTrue(loop.contains("if (heldMs != null) startTime += heldMs else game.tap(350.0, 750.0, taps = 3)"))
        }

        @Test
        fun `with the game in front the fallback taps and its time still counts`() {
            assertEquals(null, heldMsForOwnUi({ 0L }) { false })
            assertEquals(50L, elapsedAfterFallback(heldForMs = null))
        }

        @Test
        fun `the held time is measured across the hold on the loops' own clock`() {
            var now = 10L
            assertEquals(2_000L, heldMsForOwnUi({ now }) { now += 2_000L; true })
            val game = sourceFile("bot/Game.kt").readText().replace("\r\n", "\n")
            assertTrue(game.contains("fun heldMsForOwnUi(): Long? = heldMsForOwnUi(System::currentTimeMillis) { holdBlindInputForOwnUi() }"), "the caps run on System.currentTimeMillis")
        }
    }

    @Nested
    @DisplayName("settleAfterShadeDismiss")
    inner class ShadeDismissSettle {
        private fun settle(dispatched: Boolean): List<String> {
            val calls = mutableListOf<String>()
            settleAfterShadeDismiss(dispatched, waitForShadeClose = { calls += "shade" }, waitForLoading = { calls += "loading" })
            return calls
        }

        @Test
        fun `a dismissal the system did not perform skips the shade wait but still waits out loading`() {
            assertEquals(listOf("loading"), settle(dispatched = false))
        }

        @Test
        fun `a performed dismissal keeps the shade wait`() {
            assertEquals(listOf("shade"), settle(dispatched = true))
        }

        @Test
        fun `the shade dismissal settles through it, with the half-second wait only for a performed dismissal`() {
            val body = sourceFile("bot/Campaign.kt").readText().replace("\r\n", "\n")
                .substringAfter("protected fun dismissNotificationShade(reason: String) {").substringBefore("\n    }\n")
            assertTrue(body.contains("settleAfterShadeDismiss(dispatched, waitForShadeClose = { game.wait(0.5) }, waitForLoading = { game.waitForLoading() })"))
            assertEquals(1, Regex("""game\.wait\(0\.5\)""").findAll(body).count(), "no unconditional wait besides the performed-dismissal one")
        }

        @Test
        fun `generic OK on an unrecognized screen refuses both dialog banners and OK+Cancel dialogs while accepting bannerless single-OK screens`() {
            // Accept side: bannerless single-button award/ceremony screens (no banner, no Cancel).
            assertTrue(allowUnknownScreenGenericOk(dialogBannerUp = false, cancelButtonPresent = false))
            // Refuse side: dialog banner up OR Cancel button present (even when DialogUtils.check missed the banner).
            assertFalse(allowUnknownScreenGenericOk(dialogBannerUp = true, cancelButtonPresent = false))
            assertFalse(allowUnknownScreenGenericOk(dialogBannerUp = false, cancelButtonPresent = true))
            assertFalse(allowUnknownScreenGenericOk(dialogBannerUp = true, cancelButtonPresent = true))

            // Every Carat-spend / app-exit dialog with OK also carries ButtonCancel, so gating on !cancelButtonPresent
            // refuses them even if title banner OCR/template matching false-negatives during fade-in or scaling.
            for (dialog in listOf(DialogPurchaseAlarmClock, DialogPurchaseDailyRaceTicket, DialogExternalLink, DialogAgeConfirmation)) {
                assertTrue(
                    ButtonCancel in dialog.buttons,
                    "${dialog.name} must carry ButtonCancel so OK+Cancel refusal protects it",
                )
            }
            for (dialog in listOf(DialogPurchaseAlarmClock, DialogPurchaseDailyRaceTicket, DialogExternalLink)) {
                assertTrue(ButtonOk in dialog.buttons, "${dialog.name} carries ButtonOk alongside ButtonCancel")
            }

            // Real fixture proof: two-button Cancel dialogs (Confirm Application Close, Consecutive Race Warning, Try Again)
            // match ButtonCancel strongly (refuse side), while a single-button/no-Cancel screen (Bonuses Updated) stays well below threshold (accept side).
            val cancelTemplate = gray(repoFile("android/app/src/main/assets/images/${ButtonCancel.template.path}.png").inputStream().use { FixturePng.read(it) })
            for (twoButtonFixture in listOf("postcareer/quit_game_dialog.png", "concertbonuses/warning_live.png", "grandmasters/try_again_gm_dialog.png")) {
                val img = repoFile("android/app/src/test/resources/fixtures/$twoButtonFixture").inputStream().use { FixturePng.read(it) }
                val score = bestBottomHalfMatch(img, cancelTemplate)
                assertTrue(score >= 0.85, "expected ButtonCancel match on $twoButtonFixture, got $score")
                assertFalse(
                    allowUnknownScreenGenericOk(dialogBannerUp = false, cancelButtonPresent = score >= 0.8),
                    "generic OK must refuse two-button fixture $twoButtonFixture even if dialogBannerUp is false",
                )
            }
            val singleActionImg = repoFile("android/app/src/test/resources/fixtures/concertbonuses/bonuses_updated_live.png").inputStream().use { FixturePng.read(it) }
            val noCancelScore = bestBottomHalfMatch(singleActionImg, cancelTemplate)
            assertTrue(noCancelScore < 0.7, "expected no ButtonCancel on single-button bonuses_updated_live.png, got $noCancelScore")
            assertTrue(
                allowUnknownScreenGenericOk(dialogBannerUp = false, cancelButtonPresent = noCancelScore >= 0.8),
                "generic OK must remain allowed on a bannerless screen without ButtonCancel",
            )

            val recover =
                sourceFile("bot/Campaign.kt")
                    .readText()
                    .replace("\r\n", "\n")
                    .substringAfter("private fun recoverFromUnknownScreen(count: Int) {")
            assertTrue(
                recover.contains("val cancelButtonPresent = ButtonCancel.check(game.imageUtils, sourceBitmap = recoveryBitmap)"),
                "recoverFromUnknownScreen must probe ButtonCancel on the same recoveryBitmap",
            )
            assertTrue(
                recover.contains("if (allowUnknownScreenGenericOk(dialogBannerUp, cancelButtonPresent) && ButtonOk.click(game.imageUtils, sourceBitmap = recoveryBitmap))"),
                "recoverFromUnknownScreen must gate generic ButtonOk.click behind allowUnknownScreenGenericOk(dialogBannerUp, cancelButtonPresent)",
            )
            assertFalse(
                recover.contains("if (ButtonOk.click(game.imageUtils"),
                "recoverFromUnknownScreen must not contain an unguarded generic ButtonOk.click",
            )
        }
    }

    private class Gray(val width: Int, val height: Int, val v: DoubleArray)

    private fun gray(img: FixturePng, yStart: Int = 0, yEnd: Int = img.height): Gray {
        val h = yEnd - yStart
        val arr = DoubleArray(img.width * h)
        for (y in 0 until h) {
            for (x in 0 until img.width) {
                val argb = img.getRGB(x, yStart + y)
                arr[y * img.width + x] = 0.114 * ((argb shr 16) and 0xFF) + 0.587 * ((argb shr 8) and 0xFF) + 0.299 * (argb and 0xFF)
            }
        }
        return Gray(img.width, h, arr)
    }

    private fun bestBottomHalfMatch(img: FixturePng, t: Gray): Double {
        val crop = gray(img, yStart = img.height / 2, yEnd = img.height)
        val tMean = t.v.average()
        val tc = DoubleArray(t.v.size) { t.v[it] - tMean }
        val tNorm = sqrt(tc.sumOf { it * it })
        val iw = crop.width + 1
        val sum = DoubleArray(iw * (crop.height + 1))
        val sq = DoubleArray(iw * (crop.height + 1))
        for (y in 0 until crop.height) {
            for (x in 0 until crop.width) {
                val p = crop.v[y * crop.width + x]
                val i = (y + 1) * iw + x + 1
                sum[i] = p + sum[i - 1] + sum[i - iw] - sum[i - iw - 1]
                sq[i] = p * p + sq[i - 1] + sq[i - iw] - sq[i - iw - 1]
            }
        }
        val n = t.v.size.toDouble()
        var best = -1.0
        for (oy in 0..(crop.height - t.height) step 2) {
            for (ox in 0..(crop.width - t.width) step 2) {
                val a = oy * iw + ox
                val b = (oy + t.height) * iw + ox
                val s = sum[b + t.width] - sum[b] - sum[a + t.width] + sum[a]
                val s2 = sq[b + t.width] - sq[b] - sq[a + t.width] + sq[a]
                val variance = s2 - s * s / n
                if (variance <= 1e-9) continue
                var cross = 0.0
                for (ty in 0 until t.height) {
                    val row = (oy + ty) * crop.width + ox
                    val trow = ty * t.width
                    for (tx in 0 until t.width) cross += crop.v[row + tx] * tc[trow + tx]
                }
                val score = cross / (sqrt(variance) * tNorm)
                if (score > best) best = score
            }
        }
        return best
    }

    private fun repoFile(relative: String): File {
        var dir: File? = File(System.getProperty("user.dir") ?: ".").absoluteFile
        repeat(8) {
            val f = File(dir, relative)
            if (f.isFile) return f
            dir = dir?.parentFile
        }
        error("missing $relative")
    }

    private fun sourceFile(relative: String): File = File(kotlinRoot(), relative).also { require(it.isFile) { "missing ${it.path}" } }

    private fun kotlinRoot(): File {
        var dir: File? = File(System.getProperty("user.dir") ?: ".")
        repeat(5) {
            val a = File(dir, "src/main/java/com/steve1316/uma_android_automation")
            if (a.isDirectory) return a
            val b = File(dir, "android/app/src/main/java/com/steve1316/uma_android_automation")
            if (b.isDirectory) return b
            dir = dir?.parentFile
        }
        throw IllegalStateException("could not locate the Kotlin source root from ${System.getProperty("user.dir")}")
    }
}
