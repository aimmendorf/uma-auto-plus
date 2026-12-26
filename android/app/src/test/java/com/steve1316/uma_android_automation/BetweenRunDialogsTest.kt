package com.steve1316.uma_android_automation

import com.steve1316.automation_library.utils.TextUtils
import com.steve1316.uma_android_automation.bot.ConnectionOutageBudget
import com.steve1316.uma_android_automation.bot.Game
import com.steve1316.uma_android_automation.components.ButtonCancel
import com.steve1316.uma_android_automation.components.ButtonClose
import com.steve1316.uma_android_automation.components.ButtonCloseWide
import com.steve1316.uma_android_automation.components.ButtonFollow
import com.steve1316.uma_android_automation.components.ButtonInterface
import com.steve1316.uma_android_automation.components.ButtonOk
import com.steve1316.uma_android_automation.components.ButtonRetry
import com.steve1316.uma_android_automation.components.ButtonTitleScreen
import com.steve1316.uma_android_automation.components.DialogAgeConfirmation
import com.steve1316.uma_android_automation.components.DialogApplicationUpdated
import com.steve1316.uma_android_automation.components.ButtonShop
import com.steve1316.uma_android_automation.components.DialogConnectionError
import com.steve1316.uma_android_automation.components.DialogDailySale
import com.steve1316.uma_android_automation.components.DialogDataDownload
import com.steve1316.uma_android_automation.components.DialogDataUpdate
import com.steve1316.uma_android_automation.components.DialogDateChanged
import com.steve1316.uma_android_automation.components.DialogDownloadError
import com.steve1316.uma_android_automation.components.DialogEventHome
import com.steve1316.uma_android_automation.components.DialogFollowTrainer
import com.steve1316.uma_android_automation.components.DialogNewScenario
import com.steve1316.uma_android_automation.components.DialogNotices
import com.steve1316.uma_android_automation.components.DialogObjects
import com.steve1316.uma_android_automation.components.DialogPurchaseAlarmClock
import com.steve1316.uma_android_automation.components.DialogPurchaseCarats
import com.steve1316.uma_android_automation.components.DialogPurchaseDailyRaceTicket
import com.steve1316.uma_android_automation.components.DialogSessionError
import com.steve1316.uma_android_automation.components.DialogSessionVerificationError
import com.steve1316.uma_android_automation.components.DialogUtils
import com.steve1316.uma_android_automation.components.LabelUmaOutingBanner
import com.steve1316.uma_android_automation.utils.FixturePng
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import java.io.File

/**
 * The game dialogs the career-launch navigator handles between runs. Detection and the decision are
 * pure (a fake title source and a fake clock drive them); the navigator's use of them is pinned by
 * source guards, since the navigator needs a live screen.
 */
@DisplayName("Dialogs between runs")
class BetweenRunDialogsTest {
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

    private val navigator by lazy { source("$main/CareerLaunchNavigator.kt") }

    private fun body(src: String, signature: String): String {
        val start = src.indexOf(signature)
        assertTrue(start >= 0, "$signature not found")
        val end = Regex("\n    (/\\*\\*|// |(private |internal )?fun )").find(src, start + signature.length)?.range?.first ?: src.length
        return src.substring(start, end)
    }

    private val nothing: () -> ConnectionOutageBudget.Decision = { throw AssertionError("the connection budget must not be consulted") }

    private fun plan(dialog: BetweenRunDialog) = planBetweenRunDialog(dialog, nothing, StartModule.NAV_DEADLINE_MS)

    private val closing =
        listOf(
            BetweenRunDialog.NOTICES,
            BetweenRunDialog.DATE_CHANGED,
            BetweenRunDialog.FOLLOW_TRAINER,
            BetweenRunDialog.NEW_SCENARIO,
            BetweenRunDialog.EVENT_HOME,
            BetweenRunDialog.DAILY_SALE,
            BetweenRunDialog.PURCHASE_ALARM_CLOCK,
            BetweenRunDialog.PURCHASE_DAILY_RACE_TICKET,
        )
    private val failing = listOf(BetweenRunDialog.SESSION_ERROR, BetweenRunDialog.SESSION_VERIFICATION_ERROR, BetweenRunDialog.PURCHASE_CARATS, BetweenRunDialog.AGE_CONFIRMATION)

    @Nested
    @DisplayName("reading the dialog")
    inner class Reading {
        @Test
        fun `every listed title is handled, by the title of the game's own dialog object`() {
            val objects =
                mapOf(
                    BetweenRunDialog.NOTICES to DialogNotices.title,
                    BetweenRunDialog.DATE_CHANGED to DialogDateChanged.title,
                    BetweenRunDialog.FOLLOW_TRAINER to DialogFollowTrainer.title,
                    BetweenRunDialog.CONNECTION_ERROR to DialogConnectionError.title,
                    BetweenRunDialog.DOWNLOAD_ERROR to DialogDownloadError.title,
                    BetweenRunDialog.DATA_DOWNLOAD to DialogDataDownload.title,
                    BetweenRunDialog.DATA_UPDATE to DialogDataUpdate.title,
                    BetweenRunDialog.SESSION_ERROR to DialogSessionError.title,
                    BetweenRunDialog.SESSION_VERIFICATION_ERROR to DialogSessionVerificationError.title,
                    BetweenRunDialog.PURCHASE_CARATS to DialogPurchaseCarats.title,
                    BetweenRunDialog.AGE_CONFIRMATION to DialogAgeConfirmation.title,
                    BetweenRunDialog.NEW_SCENARIO to DialogNewScenario.title,
                    BetweenRunDialog.EVENT_HOME to DialogEventHome.title,
                    BetweenRunDialog.APPLICATION_UPDATED to DialogApplicationUpdated.title,
                    BetweenRunDialog.DAILY_SALE to DialogDailySale.title,
                    BetweenRunDialog.PURCHASE_ALARM_CLOCK to DialogPurchaseAlarmClock.title,
                    BetweenRunDialog.PURCHASE_DAILY_RACE_TICKET to DialogPurchaseDailyRaceTicket.title,
                )
            assertEquals(BetweenRunDialog.entries.toSet(), objects.keys)
            for ((dialog, title) in objects) {
                assertEquals(title, dialog.title)
                assertEquals(dialog, readBetweenRunDialog(false, { true }, { title }))
            }
        }

        @Test
        fun `any other title, no title or a failed read is left to the rest of detection`() {
            for (title in listOf("Restore TP", "Complete Career", "Umamusume Details", "notices", "", null)) {
                assertNull(readBetweenRunDialog(false, { true }, { title }), "$title")
            }
            assertNull(readBetweenRunDialog(false, { true }, { throw IllegalStateException("capture died") }))
        }

        @Test
        fun `the New Scenario title reads as its own dialog, and no other dialog title reads as it`() {
            val titles = DialogObjects.items.map { it.title }
            // "New Scenario" is what ML Kit read from the popup's banner on a live run.
            for (read in listOf("New Scenario", "New Scenaro", "NewScenario", "New Scenario.")) {
                assertEquals(DialogNewScenario.title, TextUtils.matchStringInList(read, titles), read)
            }
            for (title in titles - DialogNewScenario.title) {
                assertTrue(TextUtils.matchStringInList(title, titles) != DialogNewScenario.title, title)
            }
            assertEquals(DialogNewScenario, DialogObjects.map["new_scenario"])
        }

        @Test
        fun `an interrupt from the title read still reaches the navigation deadline`() {
            assertThrows(InterruptedException::class.java) { readBetweenRunDialog(false, { true }, { throw InterruptedException() }) }
        }

        @Test
        fun `the title is read only under a banner, and nothing is read once the career has started`() {
            var titleReads = 0
            var bannerChecks = 0

            fun title(text: String): String {
                titleReads++
                return text
            }
            assertNull(readBetweenRunDialog(false, { bannerChecks++ < 0 }, { title("Notices") }))
            assertEquals(1, bannerChecks)
            assertEquals(0, titleReads)
            assertNull(readBetweenRunDialog(true, { bannerChecks++ >= 0 }, { title("Connection Error") }))
            assertEquals(1, bannerChecks)
            assertEquals(0, titleReads)
            assertEquals(BetweenRunDialog.NOTICES, readBetweenRunDialog(false, { bannerChecks++ >= 0 }, { title("Notices") }))
            assertEquals(2, bannerChecks)
            assertEquals(1, titleReads)
        }
    }

    @Nested
    @DisplayName("what each dialog does")
    inner class Steps {
        @Test
        fun `Notices, Date Changed, Follow Trainer and New Scenario are dismissed with their own button`() {
            assertEquals(BetweenRunDialogStep.CloseNotices, plan(BetweenRunDialog.NOTICES))
            assertEquals(listOf(ButtonCloseWide, ButtonClose), BetweenRunDialogStep.CloseNotices.taps)
            assertEquals(BetweenRunDialogStep.ConfirmDateChanged, plan(BetweenRunDialog.DATE_CHANGED))
            assertEquals(listOf(ButtonOk), BetweenRunDialogStep.ConfirmDateChanged.taps)
            assertEquals(BetweenRunDialogStep.DismissFollowTrainer, plan(BetweenRunDialog.FOLLOW_TRAINER))
            assertEquals(listOf(ButtonCancel, ButtonClose), BetweenRunDialogStep.DismissFollowTrainer.taps)
            assertEquals(BetweenRunDialogStep.CloseNewScenario, plan(BetweenRunDialog.NEW_SCENARIO))
            assertEquals(listOf(ButtonClose), BetweenRunDialogStep.CloseNewScenario.taps)
        }

        @Test
        fun `Follow Trainer taps Cancel when offered, Close on the maximum-followers variant, and never Follow`() {
            // The handler taps the first of the step's buttons that is on screen (step.taps.none { it.click(iu) }).
            fun tapped(onScreen: Set<ButtonInterface>) = plan(BetweenRunDialog.FOLLOW_TRAINER).taps.firstOrNull { it in onScreen }
            assertEquals(ButtonCancel, tapped(setOf(ButtonCancel, ButtonFollow)))
            assertEquals(ButtonClose, tapped(setOf(ButtonClose)))
            assertNull(tapped(setOf(ButtonFollow)))
            assertNull(tapped(emptySet()))
            for (dialog in closing + failing + BetweenRunDialog.DATA_DOWNLOAD) assertFalse(ButtonFollow in plan(dialog).taps, "$dialog")
        }

        @Test
        fun `Session Error and the purchase screens stop with their own key and tap nothing`() {
            assertEquals(BetweenRunDialogStep.Fail("SESSION_EXPIRED"), plan(BetweenRunDialog.SESSION_ERROR))
            assertEquals(BetweenRunDialogStep.Fail("PURCHASE_PROMPT"), plan(BetweenRunDialog.PURCHASE_CARATS))
            assertEquals(BetweenRunDialogStep.Fail("PURCHASE_PROMPT"), plan(BetweenRunDialog.AGE_CONFIRMATION))
            for (dialog in failing) assertTrue(plan(dialog).taps.isEmpty(), "$dialog")
        }

        @Test
        fun `a Session Error taps Title Screen only when the navigation allows it, and nothing else ever does`() {
            val allowed = planBetweenRunDialog(BetweenRunDialog.SESSION_ERROR, nothing, StartModule.NAV_DEADLINE_MS, mayReturnToTitle = true)
            assertEquals(BetweenRunDialogStep.ReturnToTitle, allowed)
            assertEquals(listOf(ButtonTitleScreen), allowed.taps)
            val retry = { ConnectionOutageBudget.Decision.Retry(30_000L, 1, 5_000L) }
            for (dialog in BetweenRunDialog.entries - BetweenRunDialog.SESSION_ERROR - BetweenRunDialog.SESSION_VERIFICATION_ERROR) {
                for (mayReturnToTitle in listOf(true, false)) {
                    val step = planBetweenRunDialog(dialog, retry, StartModule.NAV_DEADLINE_MS, mayReturnToTitle)
                    assertFalse(ButtonTitleScreen in step.taps, "$dialog")
                }
            }
        }

        @Test
        fun `the Daily Sale offer between runs taps only Cancel, never Shop`() {
            assertEquals(BetweenRunDialog.DAILY_SALE, BetweenRunDialog.forTitle("Daily Sale"))
            val step = plan(BetweenRunDialog.DAILY_SALE)
            assertEquals(BetweenRunDialogStep.CancelDailySale, step)
            assertEquals(listOf(ButtonCancel), step.taps)
            assertEquals(ButtonCancel, step.taps.firstOrNull { it in setOf(ButtonCancel, ButtonShop) })
            assertNull(step.taps.firstOrNull { it in setOf<ButtonInterface>(ButtonShop) })
            val retry = { ConnectionOutageBudget.Decision.Retry(30_000L, 1, 5_000L) }
            for (dialog in BetweenRunDialog.entries) assertFalse(ButtonShop in planBetweenRunDialog(dialog, retry, StartModule.NAV_DEADLINE_MS).taps, "$dialog")
        }

        @Test
        fun `Purchase Alarm Clock inside navigation is career evidence and never taps OK to buy`() {
            assertEquals(BetweenRunDialog.PURCHASE_ALARM_CLOCK, BetweenRunDialog.forTitle("Purchase Alarm Clock"))
            val step =
                planBetweenRunDialog(
                    BetweenRunDialog.PURCHASE_ALARM_CLOCK,
                    nothing,
                    StartModule.NAV_DEADLINE_MS,
                )
            assertEquals(BetweenRunDialogStep.CancelPurchaseAlarmClock, step, "Purchase Alarm Clock must never produce an OK purchase tap in between-run navigation")
            assertEquals(listOf(ButtonCancel), step.taps)

            assertTrue(
                CareerLaunchNavigator.isPositiveCareerSignalState(CareerLaunchNavigator.LaunchScreenState.PURCHASE_ALARM_CLOCK_DIALOG),
                "cold-start probe must treat Purchase Alarm Clock as a career in flight",
            )
            assertEquals(
                "CAREER_NOT_FINISHED",
                CareerLaunchNavigator.finalizeToHomeRefusalReason(
                    CareerLaunchNavigator.LaunchScreenState.PURCHASE_ALARM_CLOCK_DIALOG,
                    followsFinishedCareer = true,
                ),
            )
            assertEquals(
                "STUCK_ON_SCREEN",
                CareerLaunchNavigator.finalizeToHomeRefusalReason(
                    CareerLaunchNavigator.LaunchScreenState.PURCHASE_ALARM_CLOCK_DIALOG,
                    followsFinishedCareer = false,
                ),
            )

            val recovery = BetweenRunRecovery(coldStartOnHome = true, previousCareerComplete = false, finalizeToHome = false, campaignOwnsCareer = false)
            assertTrue(recovery.noCareerInFlight(careerLaunchInitiated = false))
            recovery.onScreen(CareerLaunchNavigator.LaunchScreenState.PURCHASE_ALARM_CLOCK_DIALOG)
            assertFalse(recovery.noCareerInFlight(careerLaunchInitiated = false), "seeing Purchase Alarm Clock must mark a career in flight in BetweenRunRecovery")

            // Production handler step: sets careerResumed / clears roster expectation and returns Success with zero purchase taps.
            val nav = allocateNavigator()
            var resumedCalled = false
            val normalResult =
                nav.stepPurchaseAlarmClockDialog(
                    followsFinishedCareer = false,
                    newCareerLaunched = false,
                    finalizeToHomeMode = false,
                    onCareerNotFinished = { error("unexpected") },
                    onCareerResumedInFlight = { resumedCalled = true },
                )
            assertEquals(CareerLaunchNavigator.TransitionResult.Success, normalResult)
            assertTrue(resumedCalled, "Purchase Alarm Clock must mark careerResumed and clear rosterSelectionPending")

            // After a finished career with no new launch, it must halt with CAREER_NOT_FINISHED and tap nothing.
            var notFinishedCalled = false
            val afterFinishResult =
                nav.stepPurchaseAlarmClockDialog(
                    followsFinishedCareer = true,
                    newCareerLaunched = false,
                    finalizeToHomeMode = true,
                    onCareerNotFinished = {
                        notFinishedCalled = true
                        CareerLaunchNavigator.TransitionResult.Failed(reason = "not finished", transition = "test", reasonKey = "CAREER_NOT_FINISHED")
                    },
                    onCareerResumedInFlight = { error("must not resume after finished career") },
                )
            assertTrue(notFinishedCalled)
            assertTrue(afterFinishResult is CareerLaunchNavigator.TransitionResult.Failed && afterFinishResult.reasonKey == "CAREER_NOT_FINISHED")

            val detect = body(navigator, "private fun detectScreenState(")
            assertTrue(
                detect.contains("if (it == BetweenRunDialog.PURCHASE_ALARM_CLOCK) {") &&
                    detect.contains("return LaunchScreenState.PURCHASE_ALARM_CLOCK_DIALOG"),
                "detectScreenState must route Purchase Alarm Clock to PURCHASE_ALARM_CLOCK_DIALOG instead of DIALOG_HANDLED",
            )
            assertTrue(navigator.contains("LaunchScreenState.PURCHASE_ALARM_CLOCK_DIALOG -> handlePurchaseAlarmClockDialog()"))
        }

        private fun allocateNavigator(): CareerLaunchNavigator {
            val unsafeClass = Class.forName("sun.misc.Unsafe")
            val theUnsafe = unsafeClass.getDeclaredField("theUnsafe").apply { isAccessible = true }.get(null)
            return unsafeClass.getMethod("allocateInstance", Class::class.java).invoke(theUnsafe, CareerLaunchNavigator::class.java) as CareerLaunchNavigator
        }

        @Test
        fun `Purchase Daily Race Ticket between runs taps only Cancel and never reaches generic OK`() {
            assertEquals(BetweenRunDialog.PURCHASE_DAILY_RACE_TICKET, BetweenRunDialog.forTitle(DialogPurchaseDailyRaceTicket.title))
            assertEquals(
                BetweenRunDialog.PURCHASE_DAILY_RACE_TICKET,
                readBetweenRunDialog(careerLaunchInitiated = false, bannerUp = { true }, title = { DialogPurchaseDailyRaceTicket.title }),
            )
            val step =
                planBetweenRunDialog(
                    BetweenRunDialog.PURCHASE_DAILY_RACE_TICKET,
                    nothing,
                    StartModule.NAV_DEADLINE_MS,
                )
            assertEquals(BetweenRunDialogStep.CancelPurchaseDailyRaceTicket, step)
            assertEquals(listOf(ButtonCancel), step.taps)
            assertFalse(ButtonOk in step.taps, "Purchase Daily Race Ticket must never tap OK")
            val detect = body(navigator, "private fun detectScreenState(")
            val dialogIdx = detect.indexOf("readBetweenRunDialog(")
            val okIdx = detect.indexOf("val okPoint = ButtonOk.findImageWithBitmap(")
            assertTrue(dialogIdx in 0 until okIdx, "readBetweenRunDialog must intercept Purchase Daily Race Ticket before generic OK detection")
        }

        @Test
        fun `a Session Verification Error is planned exactly like a Session Error`() {
            assertEquals(BetweenRunDialog.SESSION_VERIFICATION_ERROR, BetweenRunDialog.forTitle("Session Verification Error"))
            val dialog = BetweenRunDialog.SESSION_VERIFICATION_ERROR
            assertEquals(BetweenRunDialogStep.Fail("SESSION_EXPIRED"), planBetweenRunDialog(dialog, nothing, StartModule.NAV_DEADLINE_MS, mayReturnToTitle = false))
            assertEquals(BetweenRunDialogStep.ReturnToTitle, planBetweenRunDialog(dialog, nothing, StartModule.NAV_DEADLINE_MS, mayReturnToTitle = true))
            for (mayReturnToTitle in listOf(true, false)) {
                assertEquals(
                    planBetweenRunDialog(BetweenRunDialog.SESSION_ERROR, nothing, StartModule.NAV_DEADLINE_MS, mayReturnToTitle),
                    planBetweenRunDialog(BetweenRunDialog.SESSION_VERIFICATION_ERROR, nothing, StartModule.NAV_DEADLINE_MS, mayReturnToTitle),
                )
            }
        }

        @Test
        fun `its title reads as its own dialog, so getDialog no longer throws on it, and Session Error still reads as itself`() {
            // "Session Verification Error" is the title ML Kit read on the live run (15:00 event rotation, 2026-11-13).
            assertEquals(DialogSessionVerificationError.title, DialogUtils.matchDialogTitle("Session Verification Error"))
            assertEquals(DialogSessionError.title, DialogUtils.matchDialogTitle("Session Error"))
            assertEquals(listOf(DialogSessionVerificationError), DialogObjects.items.filter { it.title == DialogSessionVerificationError.title })
            assertEquals(DialogSessionVerificationError, DialogObjects.map["session_verification_error"])
            assertEquals(listOf(ButtonTitleScreen), DialogSessionVerificationError.buttons)
        }

        @Test
        fun `in a run it stops like a Session Error, also under a loading screen`() {
            val handler = source("$main/bot/DialogHandler.kt")
            assertTrue(handler.contains("\"session_error\", \"session_verification_error\" -> {\n                stopForSessionError(dialog)\n"))
            assertBotStop(handler, "private fun stopForSessionError(", "SESSION_EXPIRED")
            assertTrue("session_verification_error" in Game.LOADING_ERROR_DIALOGS)
        }

        @Test
        fun `in a run a purchase prompt stops as the bot's own stop with its between-run key`() {
            val dialog = source("$main/components/Dialog.kt")
            assertTrue(dialog.contains("if (dialog in dangerousDialogs) stopForPurchasePrompt(dialog)\n"))
            assertBotStop(dialog, "fun stopForPurchasePrompt(", "PURCHASE_PROMPT")
        }

        /** The stop sets the bot's own stop with [key], which has its own report words, and taps nothing. */
        private fun assertBotStop(
            src: String,
            marker: String,
            key: String,
        ) {
            val start = src.indexOf(marker)
            assertTrue(start >= 0, marker)
            val stop = src.substring(start, src.indexOf("\n    }\n", start))
            for (line in listOf("StartModule.queueStopKey = \"$key\"", "StartModule.queueStopReason = reason", "StartModule.queueStopRequested = true", "throw InterruptedException(reason)")) {
                assertTrue(stop.contains(line), line)
            }
            for (never in listOf(".click(", "tap(", ".ok(", ".close(")) assertFalse(stop.contains(never), never)
            assertTrue(key in REPORT_REASON_KEYS, "the stop has its own words")
        }

        @Test
        fun `a connection or download error retries, and Retry is its only tap`() {
            for (dialog in listOf(BetweenRunDialog.CONNECTION_ERROR, BetweenRunDialog.DOWNLOAD_ERROR)) {
                val step = planBetweenRunDialog(dialog, { ConnectionOutageBudget.Decision.Retry(30_000L, 2, 5_000L) }, StartModule.NAV_DEADLINE_MS)
                assertEquals(BetweenRunDialogStep.Retry(30_000L, 2), step)
                assertEquals(listOf(ButtonRetry), step.taps)
            }
        }

        @Test
        fun `no step can press anything but Close, OK on Date Changed or Data Download, Cancel or Retry`() {
            val taps = closing.flatMap { plan(it).taps } + failing.flatMap { plan(it).taps } + BetweenRunDialogStep.Retry(0L, 1).taps
            assertEquals(setOf(ButtonCloseWide, ButtonClose, ButtonOk, ButtonCancel, ButtonRetry), taps.toSet())
            val connection = listOf(BetweenRunDialog.CONNECTION_ERROR, BetweenRunDialog.DOWNLOAD_ERROR)
            assertEquals(listOf(BetweenRunDialog.DATE_CHANGED, BetweenRunDialog.DATA_DOWNLOAD), (BetweenRunDialog.entries - connection.toSet()).filter { ButtonOk in plan(it).taps })
        }
    }

    @Nested
    @DisplayName("a lost connection between runs")
    inner class Connection {
        private var nowMs = 0L
        private val budget = ConnectionOutageBudget { nowMs }

        /** Plays one navigation that meets [dialog] on every look, [spinnerMs] after each Retry. */
        private fun rideOut(dialog: BetweenRunDialog, deadlineMs: Long, spinnerMs: Long = 5_000L): Pair<List<BetweenRunDialogStep.Retry>, BetweenRunDialogStep> {
            val retries = mutableListOf<BetweenRunDialogStep.Retry>()
            repeat(1_000) {
                budget.beginIteration()
                val step = planBetweenRunDialog(dialog, budget::onError, deadlineMs - nowMs)
                budget.endIterationNormally()
                if (step !is BetweenRunDialogStep.Retry) return retries to step
                retries += step
                nowMs += step.waitMs + spinnerMs
            }
            throw AssertionError("never stopped")
        }

        @Test
        fun `it is ridden out on the budget's backoff, then stops with its own key before the navigation deadline`() {
            val (retries, end) = rideOut(BetweenRunDialog.CONNECTION_ERROR, StartModule.NAV_DEADLINE_MS)
            assertEquals(BetweenRunDialogStep.Fail("CONNECTION_LOST"), end)
            assertEquals(listOf(0L, 30_000L, 60_000L, 120_000L), retries.take(4).map { it.waitMs })
            assertEquals((1..retries.size).toList(), retries.map { it.attempt })
            assertTrue(nowMs < StartModule.NAV_DEADLINE_MS - CONNECTION_DEADLINE_MARGIN_MS + 5_000L, "stopped at $nowMs")
        }

        @Test
        fun `a download error does the same with its own key`() {
            assertEquals(BetweenRunDialogStep.Fail("DOWNLOAD_FAILED"), rideOut(BetweenRunDialog.DOWNLOAD_ERROR, StartModule.NAV_DEADLINE_MS).second)
        }

        @Test
        fun `with time left the whole outage budget is ridden out first`() {
            val (retries, end) = rideOut(BetweenRunDialog.CONNECTION_ERROR, Long.MAX_VALUE / 2)
            assertEquals(BetweenRunDialogStep.Fail("CONNECTION_LOST"), end)
            assertTrue(nowMs >= ConnectionOutageBudget.OUTAGE_BUDGET_MS, "gave up at $nowMs")
            assertTrue(retries.size > 4)
        }

        @Test
        fun `a wait that would run into the deadline margin stops instead`() {
            val wait = 30_000L
            val retry = { ConnectionOutageBudget.Decision.Retry(wait, 2, 1_000L) }
            assertEquals(BetweenRunDialogStep.Retry(wait, 2), planBetweenRunDialog(BetweenRunDialog.CONNECTION_ERROR, retry, wait + CONNECTION_DEADLINE_MARGIN_MS))
            assertEquals(BetweenRunDialogStep.Fail("CONNECTION_LOST"), planBetweenRunDialog(BetweenRunDialog.CONNECTION_ERROR, retry, wait + CONNECTION_DEADLINE_MARGIN_MS - 1))
        }

        @Test
        fun `a recognised screen in between ends the outage, so the next one starts over`() {
            budget.beginIteration()
            planBetweenRunDialog(BetweenRunDialog.CONNECTION_ERROR, budget::onError, StartModule.NAV_DEADLINE_MS)
            budget.endIterationNormally()
            nowMs += 40_000L
            budget.beginIteration()
            assertEquals(BetweenRunDialogStep.Retry(30_000L, 2), planBetweenRunDialog(BetweenRunDialog.CONNECTION_ERROR, budget::onError, StartModule.NAV_DEADLINE_MS))
            budget.endIterationNormally()
            budget.beginIteration()
            budget.endIterationNormally()
            budget.beginIteration()
            assertEquals(BetweenRunDialogStep.Retry(0L, 1), planBetweenRunDialog(BetweenRunDialog.CONNECTION_ERROR, budget::onError, StartModule.NAV_DEADLINE_MS))
        }
    }

    @Nested
    @DisplayName("the reconnect's loading screen")
    inner class Loading {
        private var nowMs = 0L
        private val budget = ConnectionOutageBudget { nowMs }
        private val loadingState = CareerLaunchNavigator.LaunchScreenState.GAME_LOADING
        private val dialogState = CareerLaunchNavigator.LaunchScreenState.DIALOG_HANDLED

        private fun limit() = betweenRunLoadingLimitMs(StartModule.NAV_DEADLINE_MS - nowMs)

        /** Waits out [spinnerMs] of loading on the fake clock, 1 s per look, as the navigator does. */
        private fun spinner(spinnerMs: Long): BetweenRunDialogStep.Fail? {
            val end = nowMs + spinnerMs
            return waitOutBetweenRunLoading({ nowMs < end }, { nowMs }, { nowMs += 1_000L }, limit(), budget.inOutage)
        }

        /**
         * One navigation that meets Connection Error, then [spinnerMs] of loading after every Retry,
         * until the connection is back after [backAfterMs]. Returns the outcome and every state seen,
         * each with the stuck and no-progress rule the navigator applies to it.
         */
        private fun reconnect(spinnerMs: Long, backAfterMs: Long): Pair<String, List<Boolean>> {
            val strikes = mutableListOf<Boolean>()
            repeat(1_000) {
                if (nowMs >= backAfterMs) return "SUCCESS" to strikes
                budget.beginIteration()
                strikes += !isConnectionRideOut(dialogState, BetweenRunDialog.CONNECTION_ERROR)
                val step = planBetweenRunDialog(BetweenRunDialog.CONNECTION_ERROR, budget::onError, StartModule.NAV_DEADLINE_MS - nowMs)
                budget.endIterationNormally()
                if (step is BetweenRunDialogStep.Fail) return step.reasonKey to strikes
                nowMs += (step as BetweenRunDialogStep.Retry).waitMs
                budget.beginIteration()
                strikes += !isConnectionRideOut(loadingState, null)
                spinner(spinnerMs)?.let { return it.reasonKey to strikes }
            }
            throw AssertionError("never stopped")
        }

        @Test
        fun `only a connection ride-out is spared the stuck and no-progress limits`() {
            for (state in CareerLaunchNavigator.LaunchScreenState.entries) {
                for (dialog in BetweenRunDialog.entries + listOf(null)) {
                    val rideOut = state == loadingState || (state == dialogState && dialog in listOf(BetweenRunDialog.CONNECTION_ERROR, BetweenRunDialog.DOWNLOAD_ERROR))
                    assertEquals(rideOut, isConnectionRideOut(state, dialog), "$state $dialog")
                }
            }
        }

        @Test
        fun `a loading wait is capped by the in-career hard limit and ends before the navigation deadline`() {
            assertEquals(StartModule.NAV_DEADLINE_MS - CONNECTION_DEADLINE_MARGIN_MS, betweenRunLoadingLimitMs(StartModule.NAV_DEADLINE_MS))
            assertEquals(Game.LOADING_HARD_LIMIT_MS, betweenRunLoadingLimitMs(Long.MAX_VALUE / 2))
            assertEquals(0L, betweenRunLoadingLimitMs(CONNECTION_DEADLINE_MARGIN_MS - 1))
        }

        @Test
        fun `a spinner that clears is waited out without a failure`() {
            assertNull(spinner(45_000L))
            assertEquals(45_000L, nowMs)
        }

        @Test
        fun `a spinner that never ends stops at the limit with the loading-timeout key`() {
            val fail = waitOutBetweenRunLoading({ true }, { nowMs }, { nowMs += 1_000L }, limit(), budget.inOutage)
            assertEquals(BetweenRunDialogStep.Fail("GAME_LOADING_TIMEOUT"), fail)
            assertEquals(StartModule.NAV_DEADLINE_MS - CONNECTION_DEADLINE_MARGIN_MS, nowMs)
        }

        @Test
        fun `a stall with no outage open ends as a loading timeout, the error dialog's budget as a lost connection`() {
            assertFalse(budget.inOutage)
            val fullLimit = waitOutBetweenRunLoading({ true }, { nowMs }, { nowMs += 1_000L }, Game.LOADING_HARD_LIMIT_MS, budget.inOutage)
            assertEquals(BetweenRunDialogStep.Fail("GAME_LOADING_TIMEOUT"), fullLimit)
            val giveUp = { ConnectionOutageBudget.Decision.GiveUp(ConnectionOutageBudget.OUTAGE_BUDGET_MS, 6) }
            assertEquals(BetweenRunDialogStep.Fail("CONNECTION_LOST"), planBetweenRunDialog(BetweenRunDialog.CONNECTION_ERROR, giveUp, StartModule.NAV_DEADLINE_MS))
        }

        @Test
        fun `a stall after the reconnect's Retry is the lost connection, one after the outage ended is a loading timeout`() {
            budget.beginIteration()
            planBetweenRunDialog(BetweenRunDialog.CONNECTION_ERROR, budget::onError, StartModule.NAV_DEADLINE_MS)
            budget.endIterationNormally()
            assertTrue(budget.inOutage)
            budget.beginIteration()
            assertEquals(BetweenRunDialogStep.Fail("CONNECTION_LOST"), waitOutBetweenRunLoading({ true }, { nowMs }, { nowMs += 1_000L }, 60_000L, budget.inOutage))
            budget.endIterationNormally()
            budget.beginIteration()
            budget.endIterationNormally()
            assertFalse(budget.inOutage, "a clean iteration ends the outage")
            assertEquals(BetweenRunDialogStep.Fail("GAME_LOADING_TIMEOUT"), waitOutBetweenRunLoading({ true }, { nowMs }, { nowMs += 1_000L }, 60_000L, budget.inOutage))
        }

        @Test
        fun `a stop or the deadline's interrupt during the wait still reaches the navigator`() {
            assertThrows(InterruptedException::class.java) { waitOutBetweenRunLoading({ true }, { nowMs }, { throw InterruptedException() }, limit(), budget.inOutage) }
        }

        @Test
        fun `a long spinner after each Retry rides the outage out, and the navigation then succeeds`() {
            val (end, strikes) = reconnect(spinnerMs = 45_000L, backAfterMs = 300_000L)
            assertEquals("SUCCESS", end)
            assertEquals(8, strikes.size, "four Retries, each followed by a spinner")
            assertTrue(strikes.none { it }, "no look counts as stuck or as no progress")
        }

        @Test
        fun `a connection that never comes back ends with its own key, never as a stuck screen`() {
            val (end, strikes) = reconnect(spinnerMs = 45_000L, backAfterMs = Long.MAX_VALUE)
            assertEquals("CONNECTION_LOST", end)
            assertTrue(strikes.none { it })
            assertTrue(nowMs <= StartModule.NAV_DEADLINE_MS - CONNECTION_DEADLINE_MARGIN_MS, "stopped at $nowMs")
        }
    }

    @Nested
    @DisplayName("navigator wiring")
    inner class Wiring {
        private val detect by lazy { body(navigator, "private fun detectScreenState(") }

        @Test
        fun `the dialog is read before the generic advance buttons and the menu-bar Home fallback`() {
            val read = detect.indexOf("readBetweenRunDialog(careerLaunchInitiated, { DialogUtils.check(iu, sourceBitmap = bitmap) }, { DialogUtils.getTitle(iu, bitmap, logOnMiss = false) })")
            assertTrue(read >= 0)
            assertTrue(read < detect.indexOf("if (ButtonNext.check(iu, sourceBitmap = bitmap) ||"))
            assertTrue(read < detect.indexOf("ButtonMenuBarHomeSelected.check(iu, sourceBitmap = bitmap)"))
            assertTrue(read < detect.indexOf("return LaunchScreenState.TP_RESTORE_DIALOG"))
        }

        @Test
        fun `the screens that spend or launch are still recognised before it`() {
            val read = detect.indexOf("readBetweenRunDialog(")
            val spendOrLaunch =
                listOf(
                    "SPARKS_SCREEN",
                    "VETERAN_UMAMUSUME_MAX",
                    "RECOVER_TP_QUANTITY",
                    "CONFIRM_REROLL_DIALOG",
                    "SPARK_SELECTION_PAGER",
                    "SPARK_SELECTION_CONFIRMATION",
                    "TRAINEE_SELECT_SCREEN",
                    "SCENARIO_SELECT",
                    "LEGACY_SELECT_SCREEN",
                )
            for (state in spendOrLaunch) {
                val at = detect.indexOf("return LaunchScreenState.$state")
                assertTrue(at in 0 until read, state)
            }
        }

        @Test
        fun `a handled dialog is its own state, never an unknown screen`() {
            assertTrue(detect.contains("pendingBetweenRunDialog = it\n            return LaunchScreenState.DIALOG_HANDLED"))
            assertFalse(detect.contains("DialogFollowTrainer"))
            assertTrue(navigator.contains("LaunchScreenState.DIALOG_HANDLED -> handleBetweenRunDialog()"))
        }

        @Test
        fun `usable Home screen rejects frames covered by a dialog banner, title screen, or outing popup`() {
            assertTrue(
                CareerLaunchNavigator.isUsableHomeScreen(
                    careerButtonMatched = true,
                    dialogBannerUp = false,
                    titleScreenShown = false,
                    umaOutingBannerShown = false,
                ),
            )
            assertFalse(
                CareerLaunchNavigator.isUsableHomeScreen(
                    careerButtonMatched = true,
                    dialogBannerUp = true,
                    titleScreenShown = false,
                    umaOutingBannerShown = false,
                ),
                "a Date Changed or Notices modal over dimmed Home must not classify as usable HOME_SCREEN",
            )
            assertFalse(
                CareerLaunchNavigator.isUsableHomeScreen(
                    careerButtonMatched = true,
                    dialogBannerUp = false,
                    titleScreenShown = true,
                    umaOutingBannerShown = false,
                ),
                "a title screen must not classify as usable HOME_SCREEN",
            )
            assertFalse(
                CareerLaunchNavigator.isUsableHomeScreen(
                    careerButtonMatched = true,
                    dialogBannerUp = false,
                    titleScreenShown = false,
                    umaOutingBannerShown = true,
                ),
                "an Uma Outing or login popup over Home must not classify as usable HOME_SCREEN",
            )
            assertFalse(
                CareerLaunchNavigator.isUsableHomeScreen(
                    careerButtonMatched = false,
                    dialogBannerUp = false,
                    titleScreenShown = false,
                    umaOutingBannerShown = false,
                ),
            )

            // Home dialog guard uses a fixed confidence bar (0.8) independent of the player's
            // templateMatchConfidence slider (0.5-1.0), so legacy dialog_title_gradient_1 (~0.74-0.77
            // on real Home frames) never blocks Home even at slider 0.5.
            assertEquals(0.8, DialogUtils.HOME_DIALOG_BANNER_CONFIDENCE)
            assertTrue(0.77 < DialogUtils.HOME_DIALOG_BANNER_CONFIDENCE, "Home frame scoring 0.77 must stay below Home dialog guard bar")
            assertTrue(0.85 >= DialogUtils.HOME_DIALOG_BANNER_CONFIDENCE, "real dialog banner scoring 0.85 must still exceed Home dialog guard bar")
            assertEquals(0.8, LabelUmaOutingBanner.template.confidence, "LabelUmaOutingBanner must keep a fixed confidence independent of the player slider")
            val customImageUtilsSrc = source("$main/utils/CustomImageUtils.kt")
            assertTrue(
                customImageUtilsSrc.contains("if (customConfidence == 0.0) confidence else customConfidence"),
                "CustomImageUtils.match must honor a positive customConfidence override regardless of the player slider",
            )
            val isOnHomeFn = body(navigator, "fun isOnHomeScreen(")
            assertTrue(
                isOnHomeFn.contains("val state = detectScreenState(deepHomeProbe = true, allowSharedRaceControls = false)"),
                "isOnHomeScreen must delegate to detectScreenState(deepHomeProbe = true) so Home guards stay slider-independent",
            )
            val dialogSrc = source("$main/components/Dialog.kt")
            val checkFn = dialogSrc.substringAfter("fun check(").substringBefore("fun titleFromPixels(")
            assertTrue(checkFn.contains("customConfidence = customConfidence"), "DialogUtils.check must forward customConfidence to findImageWithBitmap")
            assertTrue(checkFn.contains("confidence = customConfidence"), "DialogUtils.check must forward customConfidence to findImage")
            assertTrue(
                navigator.contains("private fun hasDialogBannerForHomeGuard(bitmap: Bitmap): Boolean =\n        DialogUtils.check(iu, sourceBitmap = bitmap, customConfidence = DialogUtils.HOME_DIALOG_BANNER_CONFIDENCE)"),
                "hasDialogBannerForHomeGuard must pass DialogUtils.HOME_DIALOG_BANNER_CONFIDENCE",
            )

            // Wiring: primary ButtonCareerHome, last-resort ButtonMenuBarHomeSelected, deepHomeProbe,
            // and handleHomeScreen all yield to dialog banners and title screens before tapping Home,
            // and pass the live dialog-banner check (never a hardcoded false) into isUsableHomeScreen.
            val detectHomeGuard =
                detect
                    .substringAfter("if (ButtonCareerHome.check(iu, sourceBitmap = bitmap))")
                    .substringBefore("?.let { return it }")
            assertTrue(detectHomeGuard.contains("classifyHomeCandidateScreen("))
            assertTrue(
                detectHomeGuard.contains("dialogBannerUp = hasDialogBannerForHomeGuard(bitmap)"),
                "detectScreenState ButtonCareerHome must pass live hasDialogBannerForHomeGuard(bitmap) as dialogBannerUp",
            )
            assertTrue(
                detectHomeGuard.contains("titleScreenShown = isTitleScreen(bitmap)"),
                "detectScreenState ButtonCareerHome must pass live isTitleScreen(bitmap)",
            )
            assertTrue(
                detectHomeGuard.contains("umaOutingBannerShown = LabelUmaOutingBanner.check(iu, sourceBitmap = bitmap)"),
                "detectScreenState ButtonCareerHome must pass live LabelUmaOutingBanner check",
            )
            assertTrue(detect.contains("ButtonMenuBarHomeSelected.check(iu, sourceBitmap = bitmap) &&\n            !hasDialogBannerForHomeGuard(bitmap) &&\n            !isTitleScreen(bitmap)"))
            val deepProbe = detect.substringAfter("if (deepHomeProbe) {")
            assertTrue(
                deepProbe.indexOf("if (!hasDialogBannerForHomeGuard(bitmap) && !isTitleScreen(bitmap))") in 0 until deepProbe.indexOf("ButtonCareerHomeText.check("),
                "deepHomeProbe must guard against dialog banners and title screens before matching Home",
            )
            val homeHandler = body(navigator, "private fun handleHomeScreen(")
            val clickIdx = homeHandler.indexOf("ButtonCareerHome.click(")
            val guardIdx = homeHandler.indexOf("evaluateHomeScreenOverlayOrLoading(")
            assertTrue(
                guardIdx in 0 until clickIdx,
                "handleHomeScreen must re-check overlay/title guards before clicking CAREER",
            )
            val handleHomeGuard = homeHandler.substring(guardIdx, clickIdx)
            assertTrue(
                handleHomeGuard.contains("dialogBannerUp = hasDialogBannerForHomeGuard(bitmap)"),
                "handleHomeScreen must pass live hasDialogBannerForHomeGuard(bitmap) as dialogBannerUp",
            )
            assertTrue(
                handleHomeGuard.contains("titleScreenShown = isTitleScreen(bitmap)"),
                "handleHomeScreen must pass live isTitleScreen(bitmap)",
            )
            assertTrue(
                handleHomeGuard.contains("umaOutingBannerShown = LabelUmaOutingBanner.check(iu, sourceBitmap = bitmap)"),
                "handleHomeScreen must pass live LabelUmaOutingBanner check",
            )
        }

        @Test
        fun `loading screen during Home detection or lookup is never accepted as usable Home and waits instead of halting`() {
            // 1. Live Now Loading frame captured after tapping Home tab from an event page matches LabelNowLoading in bottomHalf.
            val loadingImg =
                requireNotNull(javaClass.getResourceAsStream("/fixtures/titlescreen/queue_start_now_loading_bottom.png")) {
                    "missing fixture titlescreen/queue_start_now_loading_bottom.png"
                }.use { FixturePng.read(it) }
            assertEquals(1080, loadingImg.width)
            assertEquals(960, loadingImg.height)
            val nowLoadingTmpl =
                repoFile("android/app/src/main/assets/images/components/label/now_loading.png").inputStream().use {
                    FixturePng.read(it)
                }
            fun toGray(img: FixturePng): DoubleArray =
                DoubleArray(img.width * img.height) { idx ->
                    val argb = img.getRGB(idx % img.width, idx / img.width)
                    0.114 * ((argb shr 16) and 0xFF) + 0.587 * ((argb shr 8) and 0xFF) + 0.299 * (argb and 0xFF)
                }
            val lg = toGray(loadingImg)
            val tg = toGray(nowLoadingTmpl)
            val tMean = tg.average()
            val tc = DoubleArray(tg.size) { tg[it] - tMean }
            val tNorm = kotlin.math.sqrt(tc.sumOf { it * it })
            val n = tg.size.toDouble()
            // Measure template match around the bottom-right Now Loading label (x=620..680, y=850..900).
            var best = -1.0
            for (oy in 850..900) {
                for (ox in 620..680) {
                    var sum = 0.0
                    var sq = 0.0
                    var cross = 0.0
                    for (ty in 0 until nowLoadingTmpl.height) {
                        val row = (oy + ty) * loadingImg.width + ox
                        val trow = ty * nowLoadingTmpl.width
                        for (tx in 0 until nowLoadingTmpl.width) {
                            val p = lg[row + tx]
                            sum += p
                            sq += p * p
                            cross += p * tc[trow + tx]
                        }
                    }
                    val variance = sq - sum * sum / n
                    if (variance > 1e-9) {
                        val score = cross / (kotlin.math.sqrt(variance) * tNorm)
                        if (score > best) best = score
                    }
                }
            }
            assertTrue(best >= 0.90, "LabelNowLoading must match queue_start_now_loading_bottom.png (got $best)")

            // 2. isUsableHomeScreen must reject any frame where a loading screen is showing.
            assertFalse(
                CareerLaunchNavigator.isUsableHomeScreen(
                    careerButtonMatched = true,
                    dialogBannerUp = false,
                    titleScreenShown = false,
                    umaOutingBannerShown = false,
                    loadingScreenShown = true,
                ),
                "a Now Loading / Connecting screen must not classify as usable HOME_SCREEN",
            )

            // 3. Behavioural check on CareerLaunchNavigator.evaluateHomeScreenOverlayOrLoading:
            // loading waits and returns Continue (never reaching CAREER detectors); overlays return Continue without
            // the loading wait; clean Home returns null to proceed to CAREER detectors.
            val nav = CareerLaunchNavigator(object : android.content.ContextWrapper(null) {})
            var loadingWaits = 0
            assertEquals(
                CareerLaunchNavigator.TransitionResult.Continue,
                nav.evaluateHomeScreenOverlayOrLoading(
                    dialogBannerUp = false,
                    titleScreenShown = false,
                    umaOutingBannerShown = false,
                    loading = true,
                    onWaitLoading = { loadingWaits++ },
                ),
            )
            assertEquals(1, loadingWaits, "loading frame in handleHomeScreen must wait before retrying")
            assertEquals(
                CareerLaunchNavigator.TransitionResult.Continue,
                nav.evaluateHomeScreenOverlayOrLoading(
                    dialogBannerUp = true,
                    titleScreenShown = false,
                    umaOutingBannerShown = false,
                    loading = false,
                    onWaitLoading = { loadingWaits++ },
                ),
            )
            assertEquals(1, loadingWaits, "non-loading overlay must return Continue without the loading wait")
            assertNull(
                nav.evaluateHomeScreenOverlayOrLoading(
                    dialogBannerUp = false,
                    titleScreenShown = false,
                    umaOutingBannerShown = false,
                    loading = false,
                    onWaitLoading = { loadingWaits++ },
                ),
            )

            // 4. Production wiring: both Home detections in detectScreenState and the fresh-frame guard in handleHomeScreen
            // reject loading frames and return Continue instead of running CAREER detectors and halting.
            val detectHomeGuard =
                detect
                    .substringAfter("if (ButtonCareerHome.check(iu, sourceBitmap = bitmap))")
                    .substringBefore("?.let { return it }")
            assertTrue(
                detectHomeGuard.contains("loadingScreenShown = gameLoading(bitmap)"),
                "detectScreenState ButtonCareerHome must pass gameLoading(bitmap) to classifyHomeCandidateScreen",
            )
            assertTrue(
                detect.contains(
                    "ButtonMenuBarHomeSelected.check(iu, sourceBitmap = bitmap) &&\n" +
                        "            !hasDialogBannerForHomeGuard(bitmap) &&\n" +
                        "            !isTitleScreen(bitmap) &&\n" +
                        "            !gameLoading(bitmap)",
                ),
                "detectScreenState ButtonMenuBarHomeSelected must reject frames where gameLoading(bitmap) is true",
            )
            val homeHandler = body(navigator, "private fun handleHomeScreen(")
            val guardIdx = homeHandler.indexOf("evaluateHomeScreenOverlayOrLoading(")
            val clickIdx = homeHandler.indexOf("ButtonCareerHome.click(")
            val handleHomeGuard = homeHandler.substring(guardIdx, clickIdx)
            assertTrue(
                handleHomeGuard.contains("loading = loading"),
                "handleHomeScreen must pass live loading state to evaluateHomeScreenOverlayOrLoading before trying CAREER detectors",
            )
            assertTrue(
                homeHandler.substring(0, guardIdx).contains("val loading = gameLoading(bitmap)"),
                "handleHomeScreen must evaluate gameLoading(bitmap) before evaluateHomeScreenOverlayOrLoading",
            )
        }

        @Test
        fun `loading frame rejected as Home returns GAME_LOADING immediately instead of falling through to POST_RUN_RESULTS`() {
            // Simulate detectScreenState order: Home candidate runs first; if it returns null, a visible Next/Close
            // under the loading overlay would classify as POST_RUN_RESULTS before reaching the fallback loading check.
            fun classifyWithUnderlyingNext(
                dialogBannerUp: Boolean,
                titleScreenShown: Boolean,
                umaOutingBannerShown: Boolean,
                loadingScreenShown: Boolean,
                underlyingNextVisible: Boolean,
            ): CareerLaunchNavigator.LaunchScreenState {
                CareerLaunchNavigator.classifyHomeCandidateScreen(
                    careerButtonMatched = true,
                    dialogBannerUp = dialogBannerUp,
                    titleScreenShown = titleScreenShown,
                    umaOutingBannerShown = umaOutingBannerShown,
                    loadingScreenShown = loadingScreenShown,
                )?.let { return it }
                if (dialogBannerUp) return CareerLaunchNavigator.LaunchScreenState.DIALOG_HANDLED
                if (titleScreenShown) return CareerLaunchNavigator.LaunchScreenState.TITLE_SCREEN
                if (umaOutingBannerShown) return CareerLaunchNavigator.LaunchScreenState.UMA_OUTING_POPUP
                if (underlyingNextVisible) return CareerLaunchNavigator.LaunchScreenState.POST_RUN_RESULTS
                if (loadingScreenShown) return CareerLaunchNavigator.LaunchScreenState.GAME_LOADING
                return CareerLaunchNavigator.LaunchScreenState.UNKNOWN
            }

            // 1. Loading over Home with no dialog/title/outing must return GAME_LOADING, never POST_RUN_RESULTS.
            assertEquals(
                CareerLaunchNavigator.LaunchScreenState.GAME_LOADING,
                classifyWithUnderlyingNext(
                    dialogBannerUp = false,
                    titleScreenShown = false,
                    umaOutingBannerShown = false,
                    loadingScreenShown = true,
                    underlyingNextVisible = true,
                ),
                "a loading frame rejected as Home must return GAME_LOADING immediately instead of falling through to POST_RUN_RESULTS",
            )

            // 2. A dialog banner (e.g. Connection Error) over Connecting/Home still falls through to dialog handling.
            assertEquals(
                CareerLaunchNavigator.LaunchScreenState.DIALOG_HANDLED,
                classifyWithUnderlyingNext(
                    dialogBannerUp = true,
                    titleScreenShown = false,
                    umaOutingBannerShown = false,
                    loadingScreenShown = true,
                    underlyingNextVisible = true,
                ),
                "dialog banners over Home + loading must still fall through to dialog handling",
            )

            // 3. Title screen and Uma Outing still fall through to their dedicated handlers.
            assertEquals(
                CareerLaunchNavigator.LaunchScreenState.TITLE_SCREEN,
                classifyWithUnderlyingNext(
                    dialogBannerUp = false,
                    titleScreenShown = true,
                    umaOutingBannerShown = false,
                    loadingScreenShown = true,
                    underlyingNextVisible = true,
                ),
            )
            assertEquals(
                CareerLaunchNavigator.LaunchScreenState.UMA_OUTING_POPUP,
                classifyWithUnderlyingNext(
                    dialogBannerUp = false,
                    titleScreenShown = false,
                    umaOutingBannerShown = true,
                    loadingScreenShown = true,
                    underlyingNextVisible = true,
                ),
            )

            // 4. Clean Home still returns HOME_SCREEN.
            assertEquals(
                CareerLaunchNavigator.LaunchScreenState.HOME_SCREEN,
                classifyWithUnderlyingNext(
                    dialogBannerUp = false,
                    titleScreenShown = false,
                    umaOutingBannerShown = false,
                    loadingScreenShown = false,
                    underlyingNextVisible = true,
                ),
            )

            // 5. handlePostRunResults waits instead of tapping or failing when a loading overlay appears without a dialog banner.
            assertTrue(
                CareerLaunchNavigator.shouldWaitLoadingInPostRunResults(dialogBannerUp = false, loadingScreenShown = true),
                "handlePostRunResults must wait on a dialog-free loading frame",
            )
            assertFalse(
                CareerLaunchNavigator.shouldWaitLoadingInPostRunResults(dialogBannerUp = true, loadingScreenShown = true),
                "handlePostRunResults must not skip dialog handling when a dialog banner is visible",
            )
            assertFalse(
                CareerLaunchNavigator.shouldWaitLoadingInPostRunResults(dialogBannerUp = false, loadingScreenShown = false),
            )
            val postRunHandler = body(navigator, "private fun handlePostRunResults(")
            val loadingGuardIdx = postRunHandler.indexOf("shouldWaitLoadingInPostRunResults(")
            val firstClickIdx = postRunHandler.indexOf("ButtonNext.click(")
            assertTrue(loadingGuardIdx in 0 until firstClickIdx, "handlePostRunResults must guard loading frames before clicking advancement buttons")
        }

        @Test
        fun `the handler presses only the step's taps and stops on a failure`() {
            val handler = body(navigator, "private fun handleBetweenRunDialog(")
            assertEquals(emptyList<String>(), Regex("[\\w.]+\\.click\\([^)]*\\)").findAll(handler).map { it.value }.toList())
            assertTrue(handler.contains("attemptDialogButtons(\n                step.taps,"))
            assertTrue(handler.contains("button.clickValidated("))
            assertTrue(handler.contains("if (attempt.buttonFound) dialogTappedOnThisScreen = true"))
            assertTrue(handler.contains("reasonKey = step.reasonKey"))
            val taps = handler.indexOf("step.taps")
            assertTrue(handler.indexOf("if (step is BetweenRunDialogStep.Fail)") in 0 until taps)
            assertTrue(handler.contains("StartModule.NAV_DEADLINE_MS - (System.currentTimeMillis() - navigationStartedAtMs)"))
            assertTrue(handler.indexOf("waitSafe(step.waitMs / 1000.0)") in 0 until taps, "the budget's pause comes before Retry")
            // Title Screen is planned only through the no-career check, and the launch starts over only once it landed.
            val planned = listOf("dialog,", "betweenRunConnectionBudget::onError,", "msBeforeDeadline,", "betweenRunRecovery.mayTapTitleScreen(careerLaunchInitiated),")
            assertTrue(handler.contains("planBetweenRunDialog(\n" + planned.joinToString("") { "                $it\n" }))
            val landed =
                "} else if (step is BetweenRunDialogStep.ReturnToTitle) {\n            betweenRunRecovery.tappedTitleScreen()\n" +
                    "            waitSafe(3.0)\n            return TransitionResult.StartLaunchOver\n        }"
            assertTrue(handler.indexOf(landed) > handler.indexOf("if (!tapped) {"))
            assertEquals(1, Regex("TransitionResult\\.StartLaunchOver").findAll(handler).count())
            assertEquals(1, Regex("tappedTitleScreen\\(").findAll(navigator).count())
        }

        @Test
        fun `rejected dialog button gesture keeps accessibility halt reason instead of DIALOG_NOT_CLOSED`() {
            val rejected =
                CareerLaunchNavigator.attemptDialogButtons(
                    buttons = listOf(ButtonCloseWide, ButtonClose),
                    find = { it == ButtonClose },
                    tap = { false },
                )
            assertTrue(rejected.buttonFound, "found button with rejected tap must still set buttonFound")
            assertFalse(rejected.tapped)
            val missingOnRejected =
                CareerLaunchNavigator.isDialogStateMissingButtons(
                    CareerLaunchNavigator.LaunchScreenState.DIALOG_HANDLED,
                    dialogTappedOnThisScreen = rejected.buttonFound,
                )
            assertFalse(missingOnRejected, "rejected tap on a found button must not classify as missing buttons")
            assertEquals(
                com.steve1316.uma_android_automation.bot.A11Y_GRANT_MISSING,
                com.steve1316.uma_android_automation.bot.navigatorStuckKey(
                    repairRefused = true,
                    rebindIssuedOnThisScreen = false,
                    dialogButtonsMissing = missingOnRejected,
                ),
            )
            assertEquals(
                com.steve1316.uma_android_automation.bot.A11Y_INPUT_DEAD,
                com.steve1316.uma_android_automation.bot.navigatorStuckKey(
                    repairRefused = false,
                    rebindIssuedOnThisScreen = true,
                    dialogButtonsMissing = missingOnRejected,
                ),
            )

            // Genuinely missing button still produces DIALOG_NOT_CLOSED.
            val absent =
                CareerLaunchNavigator.attemptDialogButtons(
                    buttons = listOf(ButtonCloseWide, ButtonClose),
                    find = { false },
                    tap = { error("must not tap absent button") },
                )
            assertFalse(absent.buttonFound)
            assertFalse(absent.tapped)
            val missingOnAbsent =
                CareerLaunchNavigator.isDialogStateMissingButtons(
                    CareerLaunchNavigator.LaunchScreenState.DIALOG_HANDLED,
                    dialogTappedOnThisScreen = absent.buttonFound,
                )
            assertTrue(missingOnAbsent)
            assertEquals(
                com.steve1316.uma_android_automation.bot.DIALOG_NOT_CLOSED,
                com.steve1316.uma_android_automation.bot.navigatorStuckKey(
                    repairRefused = true,
                    rebindIssuedOnThisScreen = false,
                    dialogButtonsMissing = missingOnAbsent,
                ),
            )

            // Unmatched OK+Cancel handler also separates Cancel buttonFound from tap rejection.
            val unmatched = body(navigator, "private fun handleUnmatchedConfirmDialog(")
            assertTrue(unmatched.contains("attemptDialogButtons("))
            assertTrue(unmatched.contains("if (attempt.buttonFound) dialogTappedOnThisScreen = true"))
        }

        @Test
        fun `the navigator never uses the in-career dialog handler, the connection dialog's ok or Title Screen outside the planned step`() {
            for (banned in listOf("DialogConnectionError.ok", "handleDialogs(", "ButtonTitleScreen", "DialogDownloadError.ok")) {
                assertFalse(navigator.contains(banned), banned)
            }
        }

        @Test
        fun `the allowlist names no spend or launch control`() {
            val allowlist = source("$main/BetweenRunDialogs.kt")
            val controls = Regex("\\b(Button|Label|Dialog)[A-Z]\\w*").findAll(allowlist).map { it.value }.toSet() - setOf("ButtonInterface", "DialogHandler", "DialogUtils")
            assertEquals(setOf("ButtonCancel", "ButtonClose", "ButtonCloseWide", "ButtonOk", "ButtonRetry", "ButtonTitleScreen", "DialogNotices", "DialogFollowTrainer"), controls)
            val titleScreen = allowlist.lines().filter { it.contains("ButtonTitleScreen") }
            assertEquals(
                listOf("import com.steve1316.uma_android_automation.components.ButtonTitleScreen", "    data object ReturnToTitle : BetweenRunDialogStep(listOf(ButtonTitleScreen))"),
                titleScreen,
            )
            val sessionBranch =
                "BetweenRunDialog.SESSION_ERROR, BetweenRunDialog.SESSION_VERIFICATION_ERROR ->\n" +
                    "            if (mayReturnToTitle) BetweenRunDialogStep.ReturnToTitle else BetweenRunDialogStep.Fail(reasonKey = \"SESSION_EXPIRED\")"
            assertTrue(allowlist.contains(sessionBranch))
            assertEquals(1, Regex("BetweenRunDialogStep\\.ReturnToTitle").findAll(allowlist).count())
        }

        @Test
        fun `each navigation starts a fresh outage and deadline, and every recognised screen closes the iteration`() {
            val navigate = body(navigator, "fun navigate(")
            assertTrue(navigate.indexOf("navigationStartedAtMs = System.currentTimeMillis()") in 0 until navigate.indexOf("for (attempt in 0 until MAX_DETECTION_ATTEMPTS)"))
            assertTrue(navigate.indexOf("betweenRunConnectionBudget = ConnectionOutageBudget()") in 0 until navigate.indexOf("for (attempt in 0 until MAX_DETECTION_ATTEMPTS)"))
            val loop = navigate.substring(navigate.indexOf("for (attempt in 0 until MAX_DETECTION_ATTEMPTS)"))
            assertTrue(loop.indexOf("betweenRunConnectionBudget.beginIteration()") in 0 until loop.indexOf("detectScreenState(deepHomeProbe"))
            val end = loop.indexOf("betweenRunConnectionBudget.endIterationNormally()")
            assertTrue(end > loop.indexOf("handleState(currentState, reuseLastLaunchSetup, autoFillSupports)"))
            assertTrue(end < loop.indexOf("when (transitionResult)"))
            assertTrue(loop.indexOf("consecutiveUnknowns++") in 0 until loop.indexOf("handleState(currentState"), "unknown frames continue before the iteration closes")
            assertTrue(loop.contains("if (currentState != LaunchScreenState.GAME_LOADING) betweenRunConnectionBudget.endIterationNormally()"))
        }

        @Test
        fun `the loading screen is recognised where it would have been unknown, after every dialog`() {
            val loading = detect.indexOf("if (gameLoading(bitmap)) {\n            return LaunchScreenState.GAME_LOADING\n        }")
            assertTrue(loading > detect.indexOf("readBetweenRunDialog("))
            assertTrue(loading > detect.indexOf("if (careerLaunchInitiated && DialogUtils.check(iu, sourceBitmap = bitmap))"))
            assertTrue(loading > detect.indexOf("ButtonMenuBarHomeSelected.check(iu, sourceBitmap = bitmap)"))
            assertTrue(loading in 0 until detect.indexOf("if (deepHomeProbe) {"))
            assertTrue(loading < detect.lastIndexOf("return LaunchScreenState.UNKNOWN"))
            assertTrue(navigator.contains("LaunchScreenState.GAME_LOADING -> handleGameLoading()"))
        }

        @Test
        fun `a loading frame that still shows a Skip pill is loading, never tap-to-continue, and a pill alone is unchanged`() {
            // Behavioural check through CareerLaunchNavigator.classifySkipPillOnScreen:
            val ctx = object : android.content.ContextWrapper(null) {}
            val navFresh = CareerLaunchNavigator(ctx)
            assertNull(
                navFresh.classifySkipPillOnScreen(com.steve1316.uma_android_automation.utils.PersistentSkipState.NOT_VISIBLE) {
                    error("loading must not be probed when no skip pill is visible")
                },
                "no skip pill must return null without probing loading",
            )
            assertEquals(
                CareerLaunchNavigator.LaunchScreenState.GAME_LOADING,
                navFresh.classifySkipPillOnScreen(com.steve1316.uma_android_automation.utils.PersistentSkipState.OFF) { true },
                "skip pill with loading label must classify as GAME_LOADING",
            )
            assertEquals(
                CareerLaunchNavigator.LaunchScreenState.QUICK_MODE_PROMPT,
                navFresh.classifySkipPillOnScreen(com.steve1316.uma_android_automation.utils.PersistentSkipState.OFF) { false },
                "fresh launch skip pill without loading must remain QUICK_MODE_PROMPT",
            )
            // During a resume or before Home after a finished career, a non-loading pill is TAP_TO_CONTINUE,
            // while loading still wins as GAME_LOADING.
            val prevRunning = com.steve1316.automation_library.utils.BotService.isRunning
            val prevStop = StartModule.queueStopRequested
            try {
                com.steve1316.automation_library.utils.BotService.isRunning = true
                StartModule.queueStopRequested = false
                val navPostCareer = CareerLaunchNavigator(ctx)
                var pillStep = 0
                var pillNoLoad: CareerLaunchNavigator.LaunchScreenState? = null
                var pillLoad: CareerLaunchNavigator.LaunchScreenState? = null
                navPostCareer.testScreenDetector = { _, _ ->
                    pillStep++
                    if (pillStep == 1) {
                        pillLoad = navPostCareer.classifySkipPillOnScreen(com.steve1316.uma_android_automation.utils.PersistentSkipState.OFF) { true }
                        pillNoLoad = navPostCareer.classifySkipPillOnScreen(com.steve1316.uma_android_automation.utils.PersistentSkipState.OFF) { false }
                        StartModule.queueStopRequested = true
                    }
                    CareerLaunchNavigator.LaunchScreenState.UNKNOWN
                }
                navPostCareer.navigate(reuseLastLaunchSetup = true, previousCareerComplete = true, finalizeToHome = true)
                assertEquals(CareerLaunchNavigator.LaunchScreenState.GAME_LOADING, pillLoad)
                assertEquals(CareerLaunchNavigator.LaunchScreenState.TAP_TO_CONTINUE, pillNoLoad)
            } finally {
                com.steve1316.automation_library.utils.BotService.isRunning = prevRunning
                StartModule.queueStopRequested = prevStop
            }

            // Call-site ordering in detectScreenState: Training selection precedes the pill check,
            // and gameLoading(bitmap) stays confined to the 4 intended sites.
            val pillCall = detect.indexOf("classifySkipPillOnScreen(skipState) { gameLoading(bitmap) }?.let { return it }")
            assertTrue(pillCall >= 0, "detectScreenState must classify skip pill through classifySkipPillOnScreen")
            assertEquals(4, Regex("gameLoading\\(bitmap\\)").findAll(detect).count(), "the pill block, the two Home checks, and the unknown-frame fallback, nowhere else")
            assertTrue(detect.indexOf("isTrainingSelection(bitmap)") < pillCall, "the Training selection screen is still recognised first")
        }

        @Test
        fun `it reads the same templates as the in-career loading wait`() {
            val checkLoading = body(source("$main/bot/Game.kt"), "fun checkLoading(")
            val gameLoading = body(navigator, "private fun gameLoading(")
            for (label in listOf("LabelConnecting.check(", "LabelNowLoading.check(")) {
                assertTrue(checkLoading.contains(label), label)
                assertTrue(gameLoading.contains(label), label)
            }
        }

        @Test
        fun `the loading wait never taps, stops for a dialog and keeps the deadline`() {
            val handler = body(navigator, "private fun handleGameLoading(")
            assertFalse(Regex("\\.click\\(|\\btap\\(|findAndTapImage|\\.close\\(|\\.ok\\(").containsMatchIn(handler))
            assertTrue(handler.contains("!DialogUtils.check(iu, sourceBitmap = it) && gameLoading(it)"))
            assertTrue(handler.contains("BotService.isRunning &&\n                        !StartModule.queueStopRequested &&"))
            assertTrue(handler.contains("limitMs = betweenRunLoadingLimitMs(msBeforeDeadline)"))
            assertTrue(handler.contains("inOutage = betweenRunConnectionBudget.inOutage"), "a stall after an error dialog's Retry stays the lost connection")
            assertTrue(handler.contains("StartModule.NAV_DEADLINE_MS - (System.currentTimeMillis() - navigationStartedAtMs)"))
            assertTrue(handler.contains("reasonKey = fail.reasonKey"))
        }

        @Test
        fun `a ride-out counts toward neither the stuck-screen rebind nor the no-progress limit`() {
            val loop = body(navigator, "fun navigate(")
            val indent = "\n                    "
            val rideOut = "!isConnectionRideOut(detectedState, pendingBetweenRunDialog)\n                ) {"
            val exemption = "${indent}detectedState != LaunchScreenState.TAP_TO_CONTINUE &&$indent!titleLoggingIn &&$indent$rideOut"
            val stuck = "if (detectedState == currentState &&${indent}detectedState != LaunchScreenState.ACTIVE_TRAINING_MENU &&$exemption"
            val progress = "} else if (detectedState != LaunchScreenState.ACTIVE_TRAINING_MENU &&$exemption"
            assertTrue(loop.contains(stuck))
            assertTrue(loop.contains(progress))
            assertTrue(loop.indexOf(stuck) < loop.indexOf("stuckInStateCount = stuckCountAfter("))
            assertTrue(loop.indexOf(progress) < loop.indexOf("iterationsWithoutProgress++"))
        }
    }

    @Nested
    @DisplayName("the game's quit confirmation dialog")
    inner class QuitGameDialog {
        @Test
        fun `recognizes quit-game wording and rejects real post-run results text`() {
            for (quitText in listOf(
                "Confirm Application Close\nClose application?",
                "Close application?",
                "Confirm Application Close",
                "Closeapplication?",
                "Quit the game?",
                "Confirmation\nDo you want to quit the game?",
                "Are you sure you want to quit the game?",
                "Quit Game\nAre you sure?",
                "Exit the game?",
                "Exit this game?",
                "Exitthisgame?",
                "Close the game?",
                "Close this application?",
                "Closethisapplication?",
                "Quit this game?",
                "Close this app?",
                "Quit the app?",
                "Quit\nthe game?",
            )) {
                assertTrue(isQuitGameDialogText(quitText), "expected quit dialog match for: $quitText")
            }
            for (dialog in DialogObjects.items) {
                assertFalse(isQuitGameDialogText(dialog.title), "must not collide with registered dialog title: ${dialog.title}")
            }
            for (otherText in listOf(
                "Results",
                "Rewards Collected",
                "Career Complete",
                "Goal Complete",
                "Bond Level Up",
                "Mission Complete",
                "Close this notice",
                "Close this appearance",
                "Close this approach",
                "Exit this gameplay",
                "Close Approach",
                "close apparel",
                "Close appearance",
                "close approximately",
                "Game Settings Close",
                "Game Over Close",
                "the game will close",
                "",
                null,
            )) {
                assertFalse(isQuitGameDialogText(otherText), "must not match non-quit text: $otherText")
            }
        }

        @Test
        fun `quit dialog never classifies as POST_RUN_RESULTS while real post-run results still do`() {
            val quitText = "Confirmation\nDo you want to quit the game?"
            // Standard Cancel + OK quit dialog.
            assertEquals(
                CareerLaunchNavigator.LaunchScreenState.QUIT_GAME_DIALOG,
                classifyPostRunOrQuitState(hasNext = false, hasOk = true, hasCancel = true, hasOtherAdvanceButton = false) { quitText },
            )
            // Even if Cancel flickers or dimmed Next matches behind the modal, OK + quit text is QUIT_GAME_DIALOG.
            assertEquals(
                CareerLaunchNavigator.LaunchScreenState.QUIT_GAME_DIALOG,
                classifyPostRunOrQuitState(hasNext = false, hasOk = true, hasCancel = false, hasOtherAdvanceButton = false) { quitText },
            )
            assertEquals(
                CareerLaunchNavigator.LaunchScreenState.QUIT_GAME_DIALOG,
                classifyPostRunOrQuitState(hasNext = true, hasOk = true, hasCancel = true, hasOtherAdvanceButton = false) { quitText },
            )
            assertEquals(
                CareerLaunchNavigator.LaunchScreenState.QUIT_GAME_DIALOG,
                classifyPostRunOrQuitState(hasNext = false, hasOk = false, hasCancel = true, hasOtherAdvanceButton = false) { quitText },
            )

            // Real post-run results screens still classify as POST_RUN_RESULTS.
            var ocrCalls = 0
            assertEquals(
                CareerLaunchNavigator.LaunchScreenState.POST_RUN_RESULTS,
                classifyPostRunOrQuitState(hasNext = true, hasOk = false, hasCancel = false, hasOtherAdvanceButton = false) {
                    ocrCalls++
                    "Results"
                },
            )
            assertEquals(
                CareerLaunchNavigator.LaunchScreenState.POST_RUN_RESULTS,
                classifyPostRunOrQuitState(hasNext = false, hasOk = false, hasCancel = false, hasOtherAdvanceButton = true) {
                    ocrCalls++
                    "Confirm"
                },
            )
            assertEquals(0, ocrCalls, "Next/Confirm/Close screens without OK or Cancel must skip quit-dialog OCR")

            assertEquals(
                CareerLaunchNavigator.LaunchScreenState.POST_RUN_RESULTS,
                classifyPostRunOrQuitState(hasNext = false, hasOk = true, hasCancel = false, hasOtherAdvanceButton = false) { "Bond Level Up" },
            )
            // Between runs, an unmatched OK+Cancel dialog (empty title, banner miss, or unmapped title)
            // must NEVER classify as POST_RUN_RESULTS so generic OK cannot spend Carats.
            assertEquals(
                CareerLaunchNavigator.LaunchScreenState.UNMATCHED_CONFIRM_DIALOG,
                classifyPostRunOrQuitState(hasNext = false, hasOk = true, hasCancel = true, hasOtherAdvanceButton = false, careerLaunchInitiated = false) { "" },
                "empty title on OK+Cancel between runs must route to UNMATCHED_CONFIRM_DIALOG",
            )
            assertEquals(
                CareerLaunchNavigator.LaunchScreenState.UNMATCHED_CONFIRM_DIALOG,
                classifyPostRunOrQuitState(hasNext = false, hasOk = true, hasCancel = true, hasOtherAdvanceButton = false, careerLaunchInitiated = false) { null },
                "null/unreadable title on OK+Cancel between runs must route to UNMATCHED_CONFIRM_DIALOG",
            )
            assertEquals(
                CareerLaunchNavigator.LaunchScreenState.UNMATCHED_CONFIRM_DIALOG,
                classifyPostRunOrQuitState(hasNext = false, hasOk = true, hasCancel = true, hasOtherAdvanceButton = false, careerLaunchInitiated = false) { "Unmapped Purchase Prompt" },
                "unmatched title on OK+Cancel between runs must route to UNMATCHED_CONFIRM_DIALOG",
            )
            assertEquals(
                CareerLaunchNavigator.LaunchScreenState.UNMATCHED_CONFIRM_DIALOG,
                classifyPostRunOrQuitState(hasNext = true, hasOk = true, hasCancel = true, hasOtherAdvanceButton = false, careerLaunchInitiated = false) { "Unmapped Prompt" },
                "OK+Cancel modal over a dimmed Next between runs must still route to UNMATCHED_CONFIRM_DIALOG",
            )
            // Even after careerLaunchInitiated, an OK+Cancel Alarm Clock dialog must never fall through to generic OK.
            assertEquals(
                CareerLaunchNavigator.LaunchScreenState.PURCHASE_ALARM_CLOCK_DIALOG,
                classifyPostRunOrQuitState(hasNext = false, hasOk = true, hasCancel = true, hasOtherAdvanceButton = false, careerLaunchInitiated = true) { "Purchase Alarm Clock" },
            )
            // Single-button OK without Cancel still advances via POST_RUN_RESULTS after launch latch.
            assertEquals(
                CareerLaunchNavigator.LaunchScreenState.POST_RUN_RESULTS,
                classifyPostRunOrQuitState(hasNext = false, hasOk = true, hasCancel = false, hasOtherAdvanceButton = false, careerLaunchInitiated = true) { "Mission Complete" },
            )
            // A non-quit dialog showing only Cancel (no Next/OK/Confirm/Close) falls through to later detectors.
            assertNull(
                classifyPostRunOrQuitState(hasNext = false, hasOk = false, hasCancel = true, hasOtherAdvanceButton = false) { "Restore TP?" },
            )
        }

        @Test
        fun `unmatched between-run OK+Cancel dialogs never reach generic OK while legitimate dialogs keep working`() {
            // Unread or unmatched between-run dialog returns null from readBetweenRunDialog and is caught as UNMATCHED_CONFIRM_DIALOG.
            assertNull(readBetweenRunDialog(careerLaunchInitiated = false, bannerUp = { true }, title = { "" }))
            assertNull(readBetweenRunDialog(careerLaunchInitiated = false, bannerUp = { true }, title = { null }))
            assertNull(readBetweenRunDialog(careerLaunchInitiated = false, bannerUp = { false }, title = { "Purchase Daily Race Ticket" }))
            assertNull(readBetweenRunDialog(careerLaunchInitiated = false, bannerUp = { true }, title = { "Garbled Title" }))

            // Legitimate single-button OK between-run screens (no Cancel) still advance via POST_RUN_RESULTS.
            for (label in listOf("Date Changed", "Special Missions", "Confirmation", "Bond Level Up", "")) {
                assertEquals(
                    CareerLaunchNavigator.LaunchScreenState.POST_RUN_RESULTS,
                    classifyPostRunOrQuitState(hasNext = false, hasOk = true, hasCancel = false, hasOtherAdvanceButton = false, careerLaunchInitiated = false) { label },
                    "single-button OK dialog '$label' must still classify as POST_RUN_RESULTS",
                )
            }

            // Legitimate Next/Confirm/Close screens (no OK) still advance via POST_RUN_RESULTS.
            assertEquals(
                CareerLaunchNavigator.LaunchScreenState.POST_RUN_RESULTS,
                classifyPostRunOrQuitState(hasNext = true, hasOk = false, hasCancel = false, hasOtherAdvanceButton = false, careerLaunchInitiated = false) { "" },
            )
            assertEquals(
                CareerLaunchNavigator.LaunchScreenState.POST_RUN_RESULTS,
                classifyPostRunOrQuitState(hasNext = false, hasOk = false, hasCancel = false, hasOtherAdvanceButton = true, careerLaunchInitiated = false) { "" },
            )

            // Wiring: RECOVER_TP_QUANTITY and mapped BetweenRunDialog (e.g. Data Download) precede UNMATCHED_CONFIRM_DIALOG,
            // and UNMATCHED_CONFIRM_DIALOG precedes POST_RUN_RESULTS and never touches ButtonOk.
            val detect = body(navigator, "private fun detectScreenState(")
            val tpQtyIdx = detect.indexOf("return LaunchScreenState.RECOVER_TP_QUANTITY")
            val dialogIdx = detect.indexOf("return LaunchScreenState.DIALOG_HANDLED")
            val quitIdx = detect.indexOf("return LaunchScreenState.QUIT_GAME_DIALOG")
            val unmatchedIdx = detect.indexOf("return LaunchScreenState.UNMATCHED_CONFIRM_DIALOG")
            val postRunIdx = detect.indexOf("return LaunchScreenState.POST_RUN_RESULTS")
            assertTrue(tpQtyIdx in 0 until dialogIdx, "RECOVER_TP_QUANTITY must precede BetweenRunDialog")
            assertTrue(dialogIdx in 0 until quitIdx, "BetweenRunDialog must precede QUIT_GAME_DIALOG")
            assertTrue(quitIdx in 0 until unmatchedIdx, "QUIT_GAME_DIALOG must precede UNMATCHED_CONFIRM_DIALOG")
            assertTrue(unmatchedIdx in 0 until postRunIdx, "UNMATCHED_CONFIRM_DIALOG must precede POST_RUN_RESULTS")
            assertTrue(navigator.contains("LaunchScreenState.UNMATCHED_CONFIRM_DIALOG -> handleUnmatchedConfirmDialog()"))

            val unmatchedHandler = body(navigator, "private fun handleUnmatchedConfirmDialog(")
            assertTrue(unmatchedHandler.contains("ButtonCancel.clickValidated("), "UNMATCHED_CONFIRM_DIALOG must dismiss with validated Cancel")
            assertFalse(unmatchedHandler.contains("ButtonOk"), "UNMATCHED_CONFIRM_DIALOG must never touch ButtonOk")

            val postRunHandler = body(navigator, "private fun handlePostRunResults(")
            val unmatchedGuardIdx = postRunHandler.indexOf("return handleUnmatchedConfirmDialog()")
            val okClickIdx = postRunHandler.indexOf("ButtonOk.clickValidated(")
            assertTrue(unmatchedGuardIdx in 0 until okClickIdx, "handlePostRunResults must guard against unmatched OK+Cancel dialogs before clicking OK")
        }

        @Test
        fun `navigator dismisses QUIT_GAME_DIALOG with Cancel, never OK, and guards handlePostRunResults`() {
            val detect = body(navigator, "private fun detectScreenState(")
            assertTrue(detect.contains("classifyPostRunOrQuitState("), "detectScreenState must classify via classifyPostRunOrQuitState")
            val quitIdx = detect.indexOf("return LaunchScreenState.QUIT_GAME_DIALOG")
            val postRunIdx = detect.indexOf("return LaunchScreenState.POST_RUN_RESULTS")
            assertTrue(quitIdx in 0 until postRunIdx, "QUIT_GAME_DIALOG must be detected before POST_RUN_RESULTS")
            assertTrue(navigator.contains("LaunchScreenState.QUIT_GAME_DIALOG -> handleQuitGameDialog()"))

            val quitHandler = body(navigator, "private fun handleQuitGameDialog(")
            assertTrue(quitHandler.contains("ButtonCancel.click(iu)"), "QUIT_GAME_DIALOG must dismiss with Cancel")
            assertFalse(quitHandler.contains("ButtonOk"), "QUIT_GAME_DIALOG must never touch ButtonOk")

            val postRunHandler = body(navigator, "private fun handlePostRunResults(")
            val guardIdx = postRunHandler.indexOf("evaluatePostRunResultsOkGuard(")
            val okClickIdx = postRunHandler.indexOf("ButtonOk.clickValidated(")
            assertTrue(guardIdx in 0 until okClickIdx, "handlePostRunResults must guard against quit dialog before clicking OK")
        }

        @Test
        fun `real quit dialog fixture text sits inside the OCR band and classifies as QUIT_GAME_DIALOG`() {
            val stream =
                requireNotNull(javaClass.getResourceAsStream("/fixtures/postcareer/quit_game_dialog.png")) {
                    "missing fixture postcareer/quit_game_dialog.png"
                }
            val img = stream.use { FixturePng.read(it) }
            assertEquals(1080, img.width)
            assertEquals(1920, img.height)

            // Verify readQuitDialogText's OCR band (x: 10%-90%, y: 25%-62%) covers both the green
            // "Confirm Application Close" header bar and the brown "Close application?" body text,
            // while staying cleanly above the Cancel/OK buttons.
            val readFn = body(navigator, "private fun readQuitDialogText(")
            assertTrue(readFn.contains("(bitmap.width * 0.10).toInt()"))
            assertTrue(readFn.contains("(bitmap.height * 0.25).toInt()"))
            assertTrue(readFn.contains("(bitmap.width * 0.80).toInt()"))
            assertTrue(readFn.contains("(bitmap.height * 0.37).toInt()"))

            val bandX0 = (img.width * 0.10).toInt()
            val bandX1 = bandX0 + (img.width * 0.80).toInt()
            val bandY0 = (img.height * 0.25).toInt()
            val bandY1 = bandY0 + (img.height * 0.37).toInt()

            // Scan a wider region than the OCR band so containment assertions are genuinely falsifiable.
            var headerMinY = img.height
            var headerMaxY = 0
            for (y in 400..750) {
                var greenPx = 0
                for (x in 50 until 1030 step 10) {
                    val rgb = img.getRGB(x, y)
                    val r = (rgb shr 16) and 0xFF
                    val g = (rgb shr 8) and 0xFF
                    val b = rgb and 0xFF
                    if (g > 160 && g > r + 30 && g > b + 80) greenPx++
                }
                if (greenPx > 40) {
                    if (y < headerMinY) headerMinY = y
                    if (y > headerMaxY) headerMaxY = y
                }
            }
            assertTrue(headerMaxY - headerMinY >= 50, "green dialog header must be detected ($headerMinY..$headerMaxY)")
            assertTrue(headerMinY >= bandY0 && headerMaxY < bandY1, "green dialog header ($headerMinY..$headerMaxY) must sit inside OCR band ($bandY0..$bandY1)")

            var bodyMinX = img.width
            var bodyMaxX = 0
            var bodyMinY = img.height
            var bodyMaxY = 0
            for (y in 680 until 1185) {
                for (x in 40 until 1040) {
                    val rgb = img.getRGB(x, y)
                    val r = (rgb shr 16) and 0xFF
                    val g = (rgb shr 8) and 0xFF
                    val b = rgb and 0xFF
                    if (r in 80..160 && g in 40..100 && b < 50) {
                        if (x < bodyMinX) bodyMinX = x
                        if (x > bodyMaxX) bodyMaxX = x
                        if (y < bodyMinY) bodyMinY = y
                        if (y > bodyMaxY) bodyMaxY = y
                    }
                }
            }
            assertTrue(bodyMinX in bandX0 until bodyMaxX && bodyMaxX < bandX1, "body text X ($bodyMinX..$bodyMaxX) must sit inside OCR band ($bandX0..$bandX1)")
            assertTrue(bodyMinY in bandY0 until bodyMaxY && bodyMaxY < bandY1, "body text Y ($bodyMinY..$bodyMaxY) must sit inside OCR band ($bandY0..$bandY1)")

            // Real Cancel/OK dialog wording (full OCR, body alone, and header alone) must always
            // classify as QUIT_GAME_DIALOG and never POST_RUN_RESULTS.
            for (ocr in listOf("Confirm Application Close\nClose application?", "Close application?", "Confirm Application Close")) {
                assertEquals(
                    CareerLaunchNavigator.LaunchScreenState.QUIT_GAME_DIALOG,
                    classifyPostRunOrQuitState(hasNext = false, hasOk = true, hasCancel = true, hasOtherAdvanceButton = false) { ocr },
                    "real quit dialog OCR '$ocr' must classify as QUIT_GAME_DIALOG",
                )
            }
        }

        @Test
        fun `Alarm Clock after launch latch and dialog swap before OK tap never tap generic OK and preserve career evidence`() {
            // Post-launch OK+Cancel Alarm Clock must route to PURCHASE_ALARM_CLOCK_DIALOG, never POST_RUN_RESULTS generic OK.
            assertEquals(
                CareerLaunchNavigator.LaunchScreenState.PURCHASE_ALARM_CLOCK_DIALOG,
                classifyPostRunOrQuitState(
                    hasNext = false,
                    hasOk = true,
                    hasCancel = true,
                    hasOtherAdvanceButton = false,
                    careerLaunchInitiated = true,
                ) { "Purchase Alarm Clock" },
            )

            // Revalidating a planned Date Changed or Data Download dialog rejects swaps and routes Purchase Alarm Clock to career evidence.
            assertEquals(
                CareerLaunchNavigator.Companion.RevalidatedDialogAction.HANDLE_PURCHASE_ALARM_CLOCK,
                CareerLaunchNavigator.classifyRevalidatedBetweenRunDialog(
                    expected = BetweenRunDialog.DATE_CHANGED,
                    bannerUp = true,
                    currentTitle = "Purchase Alarm Clock",
                ),
            )
            assertEquals(
                CareerLaunchNavigator.Companion.RevalidatedDialogAction.HANDLE_PURCHASE_ALARM_CLOCK,
                CareerLaunchNavigator.classifyRevalidatedBetweenRunDialog(
                    expected = BetweenRunDialog.DATA_DOWNLOAD,
                    bannerUp = true,
                    currentTitle = "Purchase Alarm Clock",
                ),
            )
            assertEquals(
                CareerLaunchNavigator.Companion.RevalidatedDialogAction.ABORT_CHANGED,
                CareerLaunchNavigator.classifyRevalidatedBetweenRunDialog(
                    expected = BetweenRunDialog.DATE_CHANGED,
                    bannerUp = true,
                    currentTitle = "Purchase Daily Race Ticket",
                ),
            )
            assertEquals(
                CareerLaunchNavigator.Companion.RevalidatedDialogAction.ABORT_CHANGED,
                CareerLaunchNavigator.classifyRevalidatedBetweenRunDialog(
                    expected = BetweenRunDialog.DATE_CHANGED,
                    bannerUp = false,
                    currentTitle = "Date Changed",
                ),
            )
            assertEquals(
                CareerLaunchNavigator.Companion.RevalidatedDialogAction.TAP_PLANNED,
                CareerLaunchNavigator.classifyRevalidatedBetweenRunDialog(
                    expected = BetweenRunDialog.DATE_CHANGED,
                    bannerUp = true,
                    currentTitle = "Date Changed",
                ),
            )

            // Production wiring: detectScreenState intercepts Purchase Alarm Clock even after careerLaunchInitiated,
            // handleBetweenRunDialog revalidates on one frame and uses clickValidated for ButtonOk,
            // handleUnmatchedConfirmDialog hands Purchase Alarm Clock to handlePurchaseAlarmClockDialog,
            // and handlePostRunResults guards OK+Cancel unconditionally.
            val detect = body(navigator, "private fun detectScreenState(")
            assertTrue(
                detect.contains("if (careerLaunchInitiated && DialogUtils.check(iu, sourceBitmap = bitmap))") &&
                    detect.contains("BetweenRunDialog.forTitle(postLatchTitle) == BetweenRunDialog.PURCHASE_ALARM_CLOCK"),
                "detectScreenState must detect Purchase Alarm Clock even after careerLaunchInitiated",
            )
            val betweenRun = body(navigator, "private fun handleBetweenRunDialog(")
            assertTrue(betweenRun.contains("classifyRevalidatedBetweenRunDialog(dialog, bannerUp, currentTitle)"))
            assertTrue(betweenRun.contains("return handlePurchaseAlarmClockDialog()"))
            assertTrue(betweenRun.contains("button.clickValidated("))
            val unmatched = body(navigator, "private fun handleUnmatchedConfirmDialog(")
            assertTrue(
                unmatched.indexOf("BetweenRunDialog.forTitle(title) == BetweenRunDialog.PURCHASE_ALARM_CLOCK") in
                    0 until unmatched.indexOf("ButtonCancel.clickValidated("),
                "handleUnmatchedConfirmDialog must hand recognized Purchase Alarm Clock to handlePurchaseAlarmClockDialog before Cancel",
            )
            val postRun = body(navigator, "private fun handlePostRunResults(")
            assertTrue(
                postRun.contains("evaluatePostRunResultsOkGuard(") &&
                    postRun.contains("PostRunOkGuardOutcome.PURCHASE_ALARM_CLOCK -> return handlePurchaseAlarmClockDialog()") &&
                    postRun.contains("PostRunOkGuardOutcome.UNMATCHED_CONFIRM -> return handleUnmatchedConfirmDialog()"),
                "handlePostRunResults OK guard must remain active after careerLaunchInitiated",
            )
        }

        @Test
        fun `Alarm Clock with unmatched title and Cancel and cinematic skip fallback never tap generic OK`() {
            // 1. Purchase Alarm Clock where both title and Cancel miss while right-aligned OK matches (empty OCR):
            // must classify as UNMATCHED_CONFIRM_DIALOG, never POST_RUN_RESULTS.
            assertTrue(isRightAlignedTwoButtonOk(okX = 770.0, screenWidth = 1080))
            assertFalse(isRightAlignedTwoButtonOk(okX = 540.0, screenWidth = 1080))
            assertEquals(
                CareerLaunchNavigator.LaunchScreenState.UNMATCHED_CONFIRM_DIALOG,
                classifyPostRunOrQuitState(
                    hasNext = false,
                    hasOk = true,
                    hasCancel = false,
                    hasOtherAdvanceButton = false,
                    careerLaunchInitiated = true,
                    okIsRightAligned = true,
                ) { "" },
                "right-aligned OK with missed title and missed Cancel must not fall through to POST_RUN_RESULTS",
            )

            // 2. Body OCR mentioning Alarm Clock or Carat purchase with missed Cancel routes away from generic OK.
            assertEquals(
                CareerLaunchNavigator.LaunchScreenState.PURCHASE_ALARM_CLOCK_DIALOG,
                classifyPostRunOrQuitState(
                    hasNext = false,
                    hasOk = true,
                    hasCancel = false,
                    hasOtherAdvanceButton = false,
                    careerLaunchInitiated = true,
                    okIsRightAligned = false,
                ) { "Use 10 Carats to buy an Alarm Clock?" },
            )
            assertEquals(
                CareerLaunchNavigator.LaunchScreenState.UNMATCHED_CONFIRM_DIALOG,
                classifyPostRunOrQuitState(
                    hasNext = false,
                    hasOk = true,
                    hasCancel = false,
                    hasOtherAdvanceButton = false,
                    careerLaunchInitiated = false,
                    okIsRightAligned = false,
                ) { "Purchase 10 Carats?" },
            )

            // 3. handlePostRunResults fresh-frame guard blocks generic OK when the screen swaps to Purchase Alarm Clock
            // (with title matched, with body OCR matched, or with both missed and right-aligned OK).
            assertEquals(
                PostRunOkGuardOutcome.PURCHASE_ALARM_CLOCK,
                evaluatePostRunResultsOkGuard(
                    hasDialogBanner = true,
                    readDialogTitle = { "Purchase Alarm Clock" },
                    hasCancel = false,
                    okIsRightAligned = true,
                    careerLaunchInitiated = true,
                    readDialogText = { "" },
                ),
            )
            assertEquals(
                PostRunOkGuardOutcome.UNMATCHED_CONFIRM,
                evaluatePostRunResultsOkGuard(
                    hasDialogBanner = false,
                    readDialogTitle = { null },
                    hasCancel = false,
                    okIsRightAligned = true,
                    careerLaunchInitiated = true,
                    readDialogText = { "" },
                ),
            )
            assertEquals(
                PostRunOkGuardOutcome.RECLASSIFY_DIALOG,
                evaluatePostRunResultsOkGuard(
                    hasDialogBanner = true,
                    readDialogTitle = { "Purchase Daily Race Ticket" },
                    hasCancel = false,
                    okIsRightAligned = false,
                    careerLaunchInitiated = false,
                    readDialogText = { "" },
                ),
            )
            assertEquals(
                PostRunOkGuardOutcome.ALLOW_OK,
                evaluatePostRunResultsOkGuard(
                    hasDialogBanner = false,
                    readDialogTitle = { null },
                    hasCancel = false,
                    okIsRightAligned = false,
                    careerLaunchInitiated = false,
                    readDialogText = { "Mission Complete" },
                ),
            )
            // Post-latch Date Changed (single-button OK) is allowed through validated OK instead of looping RECLASSIFY_DIALOG.
            assertEquals(
                PostRunOkGuardOutcome.ALLOW_OK,
                evaluatePostRunResultsOkGuard(
                    hasDialogBanner = true,
                    readDialogTitle = { "Date Changed" },
                    hasCancel = false,
                    okIsRightAligned = false,
                    careerLaunchInitiated = true,
                    readDialogText = { "The date has changed." },
                ),
            )
            // Pre-latch Date Changed still reclassifies to BetweenRunDialog.DATE_CHANGED, and a two-button Date Changed still blocks OK.
            assertEquals(
                PostRunOkGuardOutcome.RECLASSIFY_DIALOG,
                evaluatePostRunResultsOkGuard(
                    hasDialogBanner = true,
                    readDialogTitle = { "Date Changed" },
                    hasCancel = false,
                    okIsRightAligned = false,
                    careerLaunchInitiated = false,
                    readDialogText = { "The date has changed." },
                ),
            )
            assertEquals(
                PostRunOkGuardOutcome.UNMATCHED_CONFIRM,
                evaluatePostRunResultsOkGuard(
                    hasDialogBanner = true,
                    readDialogTitle = { "Date Changed" },
                    hasCancel = true,
                    okIsRightAligned = true,
                    careerLaunchInitiated = true,
                    readDialogText = { "" },
                ),
            )

            // 4. Cinematic-skip fallback never taps ButtonOk unconditionally.
            val cinematic = body(navigator, "private fun handleCinematicIntro(")
            assertFalse(cinematic.contains("ButtonOk"), "handleCinematicIntro must never click ButtonOk unconditionally")
        }

        @Test
        fun `post-launch Data Download routes through DIALOG_HANDLED while other OK+Cancel dialogs stay cancelled and launch prompts stay unaffected`() {
            // Post-Start-Career Data Download routes through BetweenRunDialog.DATA_DOWNLOAD (revalidated OK), never Cancel.
            assertTrue(shouldHandlePostLatchDataDownload("Data Download"))
            val dataStep =
                planBetweenRunDialog(
                    BetweenRunDialog.DATA_DOWNLOAD,
                    onConnectionError = { throw AssertionError("no outage budget for Data Download") },
                    msBeforeDeadline = StartModule.NAV_DEADLINE_MS,
                )
            assertEquals(BetweenRunDialogStep.AcceptDataDownload, dataStep)
            assertEquals(listOf(ButtonOk), dataStep.taps)

            // Non-Data-Download titles after launch latch do not bypass UNMATCHED_CONFIRM_DIALOG Cancel.
            for (title in listOf(
                "Purchase Alarm Clock",
                "Purchase Daily Race Ticket",
                "Purchase Carats",
                "Rest",
                "Recreation",
                "Infirmary",
                "Confirm",
                "Confirmation",
                null,
                "",
                "Garbled",
            )) {
                assertFalse(shouldHandlePostLatchDataDownload(title), "unexpected post-latch Data Download match for $title")
            }

            // Expected post-launch dialogs without OK+Cancel (Quick Mode Settings, Final Confirmation, Restore TP?, Scene Skip)
            // never hit UNMATCHED_CONFIRM_DIALOG after careerLaunchInitiated.
            assertNull(classifyPostRunOrQuitState(hasNext = false, hasOk = false, hasCancel = false, hasOtherAdvanceButton = false, careerLaunchInitiated = true) { "Quick Mode Settings" })
            assertNull(classifyPostRunOrQuitState(hasNext = false, hasOk = false, hasCancel = true, hasOtherAdvanceButton = false, careerLaunchInitiated = true) { "Final Confirmation" })
            assertNull(classifyPostRunOrQuitState(hasNext = false, hasOk = false, hasCancel = false, hasOtherAdvanceButton = false, careerLaunchInitiated = true) { "Restore TP?" })
            assertNull(classifyPostRunOrQuitState(hasNext = false, hasOk = false, hasCancel = true, hasOtherAdvanceButton = false, careerLaunchInitiated = true) { "Would you like to skip this scene?" })

            // Production wiring: detectScreenState and handleUnmatchedConfirmDialog both route Data Download before Cancel.
            val detect = body(navigator, "private fun detectScreenState(")
            val postLatchDataIdx = detect.indexOf("if (shouldHandlePostLatchDataDownload(postLatchTitle))")
            val unmatchedIdx = detect.indexOf("return LaunchScreenState.UNMATCHED_CONFIRM_DIALOG")
            assertTrue(postLatchDataIdx in 0 until unmatchedIdx, "detectScreenState must route post-latch Data Download before UNMATCHED_CONFIRM_DIALOG")
            val unmatched = body(navigator, "private fun handleUnmatchedConfirmDialog(")
            val unmatchedDataIdx = unmatched.indexOf("if (shouldHandlePostLatchDataDownload(title))")
            val cancelIdx = unmatched.indexOf("ButtonCancel.clickValidated(")
            assertTrue(unmatchedDataIdx in 0 until cancelIdx, "handleUnmatchedConfirmDialog must route Data Download before Cancel")
        }

        @Test
        fun `post-latch mapped dialogs never loop in reclassification and info text mentioning alarm clock is not Purchase Alarm Clock`() {
            // 1. Reward/info text mentioning "Alarm Clock" without purchase/spend context must NOT classify as PURCHASE_ALARM_CLOCK_DIALOG
            // (prevents false CAREER_NOT_FINISHED credit revocation on reward popups).
            for (benign in listOf(
                "Alarm Clock x1",
                "You received an Alarm Clock!",
                "Mission reward: Alarm Clock",
                "Alarm Clock added to Presents",
            )) {
                assertFalse(isPurchaseAlarmClockDialogText(benign), "benign text '$benign' must not match Purchase Alarm Clock")
                assertEquals(
                    CareerLaunchNavigator.LaunchScreenState.POST_RUN_RESULTS,
                    classifyPostRunOrQuitState(
                        hasNext = false,
                        hasOk = true,
                        hasCancel = false,
                        hasOtherAdvanceButton = false,
                        careerLaunchInitiated = false,
                        okIsRightAligned = false,
                    ) { benign },
                    "single-OK info dialog '$benign' must not be misclassified as Purchase Alarm Clock",
                )
            }
            // Genuine Purchase Alarm Clock prompts still match, and a two-button/right-aligned frame with dropped OCR words still blocks generic OK.
            for (spend in listOf(
                "Purchase Alarm Clock",
                "Use 10 Carats to buy an Alarm Clock?",
                "Spend 10 Carats for an Alarm Clock",
            )) {
                assertTrue(isPurchaseAlarmClockDialogText(spend), "spend prompt '$spend' must match Purchase Alarm Clock")
            }

            // 2. Post-latch single-OK Data Download / system dialogs are routed in detectScreenState -> DIALOG_HANDLED
            // so evaluatePostRunResultsOkGuard's RECLASSIFY_DIALOG hands to a real owner (no loop), while non-routed
            // single-OK dialogs (e.g. Date Changed) pass through ALLOW_OK.
            assertEquals(
                PostRunOkGuardOutcome.RECLASSIFY_DIALOG,
                evaluatePostRunResultsOkGuard(
                    hasDialogBanner = true,
                    readDialogTitle = { "Data Download" },
                    hasCancel = false,
                    okIsRightAligned = false,
                    careerLaunchInitiated = true,
                    readDialogText = { "Download additional game data?" },
                ),
            )
            assertEquals(
                PostRunOkGuardOutcome.RECLASSIFY_DIALOG,
                evaluatePostRunResultsOkGuard(
                    hasDialogBanner = true,
                    readDialogTitle = { "Purchase Carats" },
                    hasCancel = false,
                    okIsRightAligned = false,
                    careerLaunchInitiated = true,
                    readDialogText = { "" },
                ),
            )
            assertEquals(
                PostRunOkGuardOutcome.ALLOW_OK,
                evaluatePostRunResultsOkGuard(
                    hasDialogBanner = true,
                    readDialogTitle = { "Date Changed" },
                    hasCancel = false,
                    okIsRightAligned = false,
                    careerLaunchInitiated = true,
                    readDialogText = { "The date has changed." },
                ),
            )

            // Production wiring: detectScreenState routes POST_LATCH_BETWEEN_RUN_DIALOGS to DIALOG_HANDLED after launch latch.
            val detect = body(navigator, "private fun detectScreenState(")
            assertTrue(
                detect.contains("postLatchDialog in POST_LATCH_BETWEEN_RUN_DIALOGS") &&
                    detect.contains("pendingBetweenRunDialog = postLatchDialog"),
                "detectScreenState must route post-latch mapped dialogs to DIALOG_HANDLED so RECLASSIFY_DIALOG never loops",
            )
        }
    }
}
