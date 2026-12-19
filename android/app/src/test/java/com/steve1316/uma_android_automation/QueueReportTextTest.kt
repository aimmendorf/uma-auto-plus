package com.steve1316.uma_android_automation

import com.steve1316.uma_android_automation.bot.Game
import com.steve1316.uma_android_automation.bot.TaskResultCode
import com.steve1316.uma_android_automation.bot.finalsStopNotificationMessage
import com.steve1316.uma_android_automation.bot.seedStopInitialTurn
import com.steve1316.uma_android_automation.bot.shouldStopAtDate
import com.steve1316.uma_android_automation.bot.shouldStopBeforeFinals
import com.steve1316.uma_android_automation.bot.stopAtDateNotificationMessage
import com.steve1316.uma_android_automation.types.GameDate
import org.json.JSONArray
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
 * The player words for how a session ended, and the wiring that puts them on the end notification.
 * The text table is the shared fixture `src/lib/__fixtures__/queueReportText.json`; StartModule is
 * impractical to unit-test directly, so the notification wiring is pinned by source guards.
 */
@DisplayName("Queue report text")
class QueueReportTextTest {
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

    private val cases by lazy { JSONObject(repoFile("src/lib/__fixtures__/queueReportText.json").readText()).getJSONArray("cases") }

    private fun caseList() = (0 until cases.length()).map { cases.getJSONObject(it) }

    /** Every combination of the facts a report can carry, for each ending. */
    private fun sweep(errorPosted: Boolean? = null): Sequence<JSONObject> =
        sequence {
            val keys = REPORT_REASON_KEYS.keys + listOf("", "UNKNOWN_KEY")
            val codes = TaskResultCode.entries.map { it.name } + listOf("UNKNOWN_CODE", null)
            val postedValues = listOfNotNull(errorPosted).ifEmpty { listOf(false, true) }
            val counts = listOf(Triple(1, 1, 1), Triple(5, 2, 3), Triple(5, 5, 5), Triple(0, 0, 0))
            for (end in SessionEnd.entries) {
                for (key in keys) {
                    for (code in codes) {
                        for (posted in postedValues) {
                            for (resumable in listOf(false, true)) {
                                for ((total, done, reached) in counts) {
                                    val runs = JSONArray().also { if (code != null) it.put(JSONObject().put("run", reached).put("resultCode", code)) }
                                    yield(
                                        JSONObject()
                                            .put("kind", end.name)
                                            .put("queueEnabled", total > 1)
                                            .put("totalRuns", total)
                                            .put("startFromRun", 1)
                                            .put("completedRuns", done)
                                            .put("runReached", reached)
                                            .put("resumable", resumable)
                                            .put("reasonKey", key)
                                            .put("breakpointDetail", JSONObject.NULL)
                                            .put("errorPosted", posted)
                                            .put("runs", runs)
                                            .put("exitInfo", JSONObject.NULL),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

    @Nested
    @DisplayName("the shared fixture")
    inner class Fixture {
        @Test
        fun `every case reads exactly as the fixture says`() {
            for (case in caseList()) {
                val expected = case.getJSONObject("text")
                val actual = queueReportText(case.getJSONObject("report"))
                val name = case.getString("name")
                assertEquals(expected.getString("title"), actual.title, name)
                assertEquals(expected.getString("reason"), actual.reason, name)
                assertEquals(if (expected.isNull("nextAction")) null else expected.getString("nextAction"), actual.nextAction, name)
            }
        }

        @Test
        fun `the fixture covers every ending and every reason key`() {
            val reports = caseList().map { it.getJSONObject("report") }
            assertEquals(SessionEnd.entries.map { it.name }.toSet(), reports.map { it.optString("kind") }.filter { k -> SessionEnd.entries.any { it.name == k } }.toSet())
            val keyed = reports.filter { it.optString("kind") in setOf("NAVIGATION_FAILED_BETWEEN_RUNS", "LAUNCH_FAILED_BEFORE_RUN", "STOPPED_BY_BOT", "RUN_HALTED") }.map { it.optString("reasonKey") }.toSet()
            assertTrue(keyed.containsAll(REPORT_REASON_KEYS.keys), "missing: ${REPORT_REASON_KEYS.keys - keyed}")
            assertTrue(keyed.contains(""), "the empty key")
            assertTrue(keyed.any { it.isNotEmpty() && it !in REPORT_REASON_KEYS }, "an unknown key")
            assertTrue(reports.any { it.optString("kind").isNotEmpty() && SessionEnd.entries.none { e -> e.name == it.optString("kind") } }, "an unknown ending")
        }

        @Test
        fun `the queue log never doubles the period of a stop reason and dates a saved queue by its last save`() {
            val start = source("$main/StartModule.kt")
            assertEquals(2, Regex("queueStopReason\\?\\.trimEnd\\('\\.'\\)").findAll(start).count(), "both queue lines that end a stop reason with a period")
            assertEquals(1, Regex("Detected interrupted queue, last saved \\$\\{saved\\.ageMs / 60_000\\}m ago\\.").findAll(start).count(), "the resume line")
        }

        @Test
        fun `Trainee Select names the owned outfit before it falls back to not found, on both launch paths`() {
            val nav = source("$main/CareerLaunchNavigator.kt")
            assertEquals(3, Regex("noteExcluded\\((current|preview)\\)").findAll(nav).count(), "fast path, remembered position and the full scan")
            val outfit = nav.indexOf("reasonKey = \"TRAINEE_ONLY_OTHER_OUTFIT\"")
            val gate = nav.indexOf("RosterScanPolicy.onlyExcludedOutfitOwned(failedReads, ownedOutfit, nearestSim, NEAR_NAME_SIMILARITY)")
            val notFound = nav.indexOf("reasonKey = \"TRAINEE_NOT_FOUND\"")
            assertTrue(gate in 0 until outfit && outfit < notFound, "gate, then the outfit halt, then not found")
            assertTrue(nav.contains("reasonRotation = !singleRunMode,"), "the halt says whether its target came from the rotation")
            assertEquals(4, Regex("ledger\\.reasonRotation = navResult\\.reasonRotation").findAll(source("$main/StartModule.kt")).count(), "every navigation halt records it")
            assertTrue(source("$main/bot/Game.kt").contains("reasonKey = navResult.reasonKey,"), "a single run's navigation key reaches its result")
            assertTrue(source("$main/StartModule.kt").contains("if (!enableRunQueue && runError != null && runError.reasonKey.isNotEmpty())"), "and its report")
        }

        @Test
        fun `the mapped keys are exactly the keys the bot sets`() {
            val set = mutableSetOf<String>()
            set += Regex("reasonKey = \"(\\w+)\"").findAll(source("$main/CareerLaunchNavigator.kt")).map { it.groupValues[1] }
            set += Regex("reasonKey = \"(\\w+)\"").findAll(source("$main/BetweenRunDialogs.kt")).map { it.groupValues[1] }
            set += Regex("(?:const val \\w+ = |-> )\"([A-Z0-9_]+)\"").findAll(source("$main/bot/AccessibilityRepair.kt")).map { it.groupValues[1] }
            val startModule = source("$main/StartModule.kt")
            set += Regex("reasonKey = \"(\\w+)\"").findAll(startModule).map { it.groupValues[1] }
            set += Regex("queueStopKey = \"(\\w+)\"").findAll(startModule).map { it.groupValues[1] }
            set += Regex("queueStopKey = \"(\\w+)\"").findAll(source("$main/bot/Campaign.kt")).map { it.groupValues[1] }
            set += Regex("queueStopKey = \"(\\w+)\"").findAll(source("$main/bot/campaigns/Grandmasters.kt")).map { it.groupValues[1] }
            set += Regex("queueStopKey = \"(\\w+)\"").findAll(source("$main/bot/Game.kt")).map { it.groupValues[1] }
            assertEquals(set, REPORT_REASON_KEYS.keys)
        }
    }

    @Nested
    @DisplayName("every ending")
    inner class Endings {
        @Test
        fun `no report and an unknown ending read as a neutral stop`() {
            for (report in listOf(null, JSONObject(), JSONObject().put("kind", "SOMETHING_NEW"), JSONObject().put("kind", JSONObject.NULL))) {
                val text = queueReportText(report)
                assertEquals("Bot stopped", text.title)
                assertEquals("The bot session ended.", text.reason)
                assertNull(text.nextAction)
            }
        }

        @Test
        fun `a game frozen on loading names the cause and the fix in the reason the Home banner shows`() {
            val report = JSONObject().put("kind", "RUN_HALTED").put("queueEnabled", true).put("totalRuns", 5).put("runReached", 2).put("resumable", true).put("reasonKey", "GAME_LOADING_STALLED")
            val text = queueReportText(report)
            assertEquals("Queue paused", text.title)
            val parts =
                listOf(
                    "during run 2 of 5",
                    "loading or Connecting screen",
                    "${Game.LOADING_HARD_LIMIT_MS / 60_000} minutes",
                    "with no error",
                    "Close the game fully",
                    "restart the emulator or device",
                )
            for (part in parts) {
                assertTrue(text.reason.contains(part), "$part in ${text.reason}")
            }
            assertFalse(text.reason.contains("clear the error"), "there is no error to clear")
            assertEquals(pressStart(true).replaceFirstChar { it.uppercase() }, text.nextAction)
            assertNull(REPORT_REASON_KEYS.getValue("GAME_LOADING_STALLED").fix, "the banner shows only the reason, so the fix lives there")
        }

        @Test
        fun `a loading timeout while getting to the next career names no fixed time and no error to clear`() {
            val report =
                JSONObject()
                    .put("kind", "NAVIGATION_FAILED_BETWEEN_RUNS")
                    .put("queueEnabled", true)
                    .put("totalRuns", 5)
                    .put("runReached", 2)
                    .put("resumable", true)
                    .put("reasonKey", "GAME_LOADING_TIMEOUT")
            val text = queueReportText(report)
            for (part in listOf("after run 2 of 5", "loading or Connecting screen", "with no error", "Close the game fully", "restart the emulator or device")) {
                assertTrue(text.reason.contains(part), "$part in ${text.reason}")
            }
            assertFalse(text.reason.contains("minute"), "the navigation deadline can cut the limit short")
            assertFalse(text.reason.contains("lost its connection") || text.reason.contains("clear the error"), "no error dialog showed")
            assertNull(REPORT_REASON_KEYS.getValue("GAME_LOADING_TIMEOUT").fix, "the banner shows only the reason, so the fix lives there")
        }

        @Test
        fun `an error leaving a career in flight keeps the career and asks only to press Start`() {
            val report =
                JSONObject()
                    .put("kind", "RUN_HALTED")
                    .put("queueEnabled", true)
                    .put("totalRuns", 5)
                    .put("runReached", 2)
                    .put("resumable", true)
                    .put("reasonKey", "CAREER_RUN_ERROR")
                    .put("runs", JSONArray().put(JSONObject().put("run", 2).put("resultCode", "TASK_RESULT_TIMED_OUT")))
            val text = queueReportText(report)
            assertEquals("Queue paused", text.title)
            assertEquals(
                "The queue stopped during run 2 of 5: the run ended with an error while its career was still in progress. The career is kept, and Start continues it.",
                text.reason,
            )
            assertFalse(text.reason.contains("could not get past"), "must not fall back to the stuck-screen text")
            assertEquals(pressStart(true).replaceFirstChar { it.uppercase() }, text.nextAction)
            assertFalse(text.nextAction!!.contains("clear the screen"), "no manual screen-clear step is needed")
            assertNull(REPORT_REASON_KEYS.getValue("CAREER_RUN_ERROR").fix, "no separate fix step before pressing Start")
        }

        @Test
        fun `the words never carry codes, raw values or the library's success line`() {
            val code = Regex("[A-Z]{2,}_[A-Z]")
            for (report in sweep()) {
                val text = queueReportText(report)
                val all = "${text.title} ${text.body}"
                assertFalse(code.containsMatchIn(all), all)
                for (raw in listOf("null", "Exception", "Completed successfully", "TASK_RESULT", "{", "}")) assertFalse(all.contains(raw), "$raw in $all")
                assertTrue(text.title.isNotBlank() && text.reason.endsWith(".") && (text.nextAction?.endsWith(".") ?: true), all)
                assertEquals(if (text.nextAction == null) text.reason else "${text.reason} ${text.nextAction}", text.body)
            }
        }

        @Test
        fun `every count of done runs is followed by how many runs ended with an error`() {
            val errorCodes = setOf("TASK_RESULT_UNHANDLED_EXCEPTION", "TASK_RESULT_CONNECTION_ERROR", "TASK_RESULT_TIMED_OUT", "TASK_RESULT_QUEUE_NAVIGATION_FAILED")
            val count = Regex("\\bruns? (are |is )?done|The run is done")
            var counted = 0
            for (report in sweep()) {
                val reason = queueReportText(report).reason
                if (!count.containsMatchIn(reason)) continue
                counted++
                val runs = report.getJSONArray("runs")
                val errored = runs.length() == 1 && runs.getJSONObject(0).getString("resultCode") in errorCodes
                assertEquals(errored, reason.endsWith(" 1 run ended with an error."), "${report.getString("kind")}: $reason")
                assertFalse(reason.contains("(1 ended with an error)"), "errored runs are not part of the done count")
            }
            assertTrue(counted > 0)
        }

        @Test
        fun `after a game error the title never reads like a success`() {
            val success = Regex("finish|success|complete|done|nothing to resume|diagnostic", RegexOption.IGNORE_CASE)
            for (report in sweep(errorPosted = true)) {
                val title = queueReportText(report).title
                assertFalse(success.containsMatchIn(title), "${report.getString("kind")}: $title")
            }
        }

        @Test
        fun `a resumable ending says how long Start can still continue it`() {
            for (report in sweep(errorPosted = false).filter { it.getBoolean("resumable") }) {
                val kind = SessionEnd.valueOf(report.getString("kind"))
                val neverResumed = setOf(SessionEnd.SINGLE_RUN_ENDED, SessionEnd.ENDED_WITH_ERROR, SessionEnd.ROTATION_NOT_PREPARED, SessionEnd.DIAGNOSTIC_ENDED)
                if (kind.clearsQueueState || kind in neverResumed || kind.name.startsWith("REFUSED")) continue
                val text = queueReportText(report)
                assertEquals("Queue paused".takeIf { kind != SessionEnd.PROCESS_ENDED } ?: "App stopped unexpectedly", text.title)
                // Continuing would stop on the same career again (or launch into an empty slot), so its fix is to check the game first.
                if (kind == SessionEnd.STOPPED_BY_BOT && report.getString("reasonKey") in setOf("CAREER_SCENARIO_MISMATCH", "CAREER_SCENARIO_UNPROVEN", "CAREER_SLOT_EMPTY_MID_RUN")) continue
                assertTrue(text.nextAction!!.contains("within 24 hours, with Run Queue on and the same number of runs, to continue the queue"), "$kind: ${text.nextAction}")
            }
        }

        @Test
        fun `a retry is stated only when the run record says it happened`() {
            for (report in sweep()) {
                val text = queueReportText(report)
                assertFalse("${text.reason} ${text.nextAction}".contains("retry"), "no run in the sweep was retried: ${report.getString("kind")}")
            }
            val halt = { retried: Boolean ->
                JSONObject().put("kind", "STOP_ON_ERROR").put("runReached", 2).put("resumable", true).put("queueEnabled", true).put("totalRuns", 5)
                    .put("runs", JSONArray().put(JSONObject().put("run", 2).put("resultCode", "TASK_RESULT_TIMED_OUT").put("retried", retried)))
            }
            assertEquals("Run 2 timed out again after a retry, and Stop Queue on Error is on.", queueReportText(halt(true)).reason)
            assertEquals("Run 2 timed out, and Stop Queue on Error is on.", queueReportText(halt(false)).reason)
        }

        @Test
        fun `every refusal is a not-started that says nothing was spent and what to do`() {
            for (kind in listOf(SessionEnd.REFUSED_NO_APP_START, SessionEnd.REFUSED_LAUNCH_IDENTITY, SessionEnd.REFUSED_DATABASE_UNHEALTHY, SessionEnd.ROTATION_NOT_PREPARED)) {
                val text = queueReportText(JSONObject().put("kind", kind.name))
                assertEquals("Not started", text.title, kind.name)
                assertTrue(text.reason.startsWith("Not started, and nothing was spent: "), kind.name)
                assertTrue(!text.nextAction.isNullOrBlank(), kind.name)
            }
        }

        @Test
        fun `the refusal messages the app already shows are the same words`() {
            assertEquals(StartModule.SETTINGS_NOT_DELIVERED_MESSAGE, "$LAUNCH_IDENTITY_REASON $LAUNCH_IDENTITY_NEXT")
            assertEquals(StartModule.DATABASE_UNHEALTHY_MESSAGE, "$DATABASE_UNHEALTHY_REASON $DATABASE_UNHEALTHY_NEXT")
        }

        @Test
        fun `a single run with a bot stop reason shows that reason for stop-capable codes without hiding crashes, timeouts, connection errors, completions, or breakpoints`() {
            fun single(code: String?, key: String, outcome: String? = null, finalizeStopKey: String? = null, breakpointDetail: String? = null, errorPosted: Boolean = false) =
                JSONObject()
                    .put("kind", "SINGLE_RUN_ENDED")
                    .put("queueEnabled", false)
                    .put("totalRuns", 1)
                    .put("reasonKey", key)
                    .put("errorPosted", errorPosted)
                    .also { obj ->
                        if (finalizeStopKey != null) obj.put("finalizeStopKey", finalizeStopKey)
                        if (breakpointDetail != null) obj.put("breakpointDetail", breakpointDetail)
                    }
                    .put(
                        "runs",
                        JSONArray().also { arr ->
                            if (code != null) {
                                arr.put(JSONObject().put("run", 1).put("resultCode", code).also { r -> if (outcome != null) r.put("outcome", outcome) })
                            }
                        },
                    )

            for (code in listOf("TASK_RESULT_MANUALLY_STOPPED", "TASK_RESULT_UNHANDLED_EXCEPTION", "TASK_RESULT_QUEUE_NAVIGATION_FAILED", null)) {
                val text = queueReportText(single(code, "GAME_UPDATE_REQUIRED"))
                assertEquals("Run stopped", text.title, "code=$code")
                assertEquals("The bot stopped the run: ${REPORT_REASON_KEYS.getValue("GAME_UPDATE_REQUIRED").reason}", text.reason, "code=$code")
            }

            // A posted crash (errorPosted = true), timeout, or connection loss must never be hidden behind a stop message.
            val postedCrash = queueReportText(single("TASK_RESULT_UNHANDLED_EXCEPTION", "GAME_UPDATE_REQUIRED", errorPosted = true))
            assertEquals("Run ended with an error", postedCrash.title)
            assertEquals("The run ended with an unexpected error.", postedCrash.reason)
            val timedOut = queueReportText(single("TASK_RESULT_TIMED_OUT", "GAME_UPDATE_REQUIRED"))
            assertEquals("Run ended with an error", timedOut.title)
            assertEquals("The run timed out.", timedOut.reason)
            val connLost = queueReportText(single("TASK_RESULT_CONNECTION_ERROR", "GAME_UPDATE_REQUIRED"))
            assertEquals("Run ended with an error", connLost.title)
            assertEquals("The run lost its connection to the game server.", connLost.reason)

            // GAME_LOADING_STALLED is the one connection-error stop emitted by waitForLoading on a stuck loading screen.
            val loadingStalled = queueReportText(single("TASK_RESULT_CONNECTION_ERROR", "GAME_LOADING_STALLED"))
            assertEquals("Run stopped", loadingStalled.title)
            assertEquals("The bot stopped the run: ${REPORT_REASON_KEYS.getValue("GAME_LOADING_STALLED").reason}", loadingStalled.reason)

            // Accessibility halt keys on timeout or connection-error single runs still display their accessibility repair guidance.
            for ((code, key) in listOf(
                "TASK_RESULT_TIMED_OUT" to "A11Y_TAPS_STOPPED",
                "TASK_RESULT_CONNECTION_ERROR" to "A11Y_GRANT_MISSING",
            )) {
                val a11yText = queueReportText(single(code, key))
                assertEquals("Run stopped", a11yText.title, "code=$code key=$key")
                assertEquals("The bot stopped the run: ${REPORT_REASON_KEYS.getValue(key).reason}", a11yText.reason, "code=$code key=$key")
            }

            // Unrecoverable game, Stop Before Finals, and Stop at Date each report their own single-run stop reason.
            for ((code, key) in listOf(
                "TASK_RESULT_UNHANDLED_EXCEPTION" to "GAME_UNRECOVERABLE",
                "TASK_RESULT_MANUALLY_STOPPED" to "STOP_BEFORE_FINALS",
                "TASK_RESULT_MANUALLY_STOPPED" to "STOP_AT_DATE",
            )) {
                val stopped = queueReportText(single(code, key))
                assertEquals("Run stopped", stopped.title, "key=$key")
                assertEquals("The bot stopped the run: ${REPORT_REASON_KEYS.getValue(key).reason}", stopped.reason, "key=$key")
            }

            // Resuming on turn 72 or on a Stop-at-Date turn continues instead of immediately re-stopping,
            // an unread default day=1 never poisons initialTurn, and unread dates never trigger a stop.
            val unreadInitial = seedStopInitialTurn(initialTurn = -1, currentDay = 1, dayObserved = false)
            assertEquals(-1, unreadInitial)
            val resumedFinalsInitial = seedStopInitialTurn(initialTurn = unreadInitial, currentDay = 72, dayObserved = true)
            assertEquals(72, resumedFinalsInitial)
            assertFalse(shouldStopBeforeFinals(currentDay = 72, initialTurn = resumedFinalsInitial, dateReadFresh = true))
            assertFalse(shouldStopBeforeFinals(currentDay = 73, initialTurn = resumedFinalsInitial, dateReadFresh = true))
            assertFalse(shouldStopBeforeFinals(currentDay = 73, initialTurn = 73, dateReadFresh = true))
            assertTrue(shouldStopBeforeFinals(currentDay = 72, initialTurn = 71, dateReadFresh = true))
            assertFalse(shouldStopBeforeFinals(currentDay = 72, initialTurn = 72, dateReadFresh = true))
            assertFalse(shouldStopBeforeFinals(currentDay = 71, initialTurn = 70, dateReadFresh = true))
            // Unread race-day dates (stale day 71 or even stale day 72) never stop; once the next Main screen
            // reads turn 73 freshly, both Stop before Finals and Stop at Date recover and stop before the Qualifier.
            assertFalse(shouldStopBeforeFinals(currentDay = 71, initialTurn = 71, dateReadFresh = false))
            assertFalse(shouldStopBeforeFinals(currentDay = 72, initialTurn = 71, dateReadFresh = false))
            assertTrue(shouldStopBeforeFinals(currentDay = 73, initialTurn = 71, dateReadFresh = true))
            assertFalse(shouldStopBeforeFinals(currentDay = 73, initialTurn = 71, dateReadFresh = false))

            val resumedDateInitial = seedStopInitialTurn(initialTurn = unreadInitial, currentDay = 49, dayObserved = true)
            assertEquals(49, resumedDateInitial)
            assertFalse(shouldStopAtDate(currentDay = 49, targetDay = 49, initialTurn = resumedDateInitial, dateReadFresh = true))
            assertTrue(shouldStopAtDate(currentDay = 49, targetDay = 49, initialTurn = 48, dateReadFresh = true))
            assertTrue(shouldStopAtDate(currentDay = 50, targetDay = 49, initialTurn = 48, dateReadFresh = true))
            assertFalse(shouldStopAtDate(currentDay = 49, targetDay = 49, initialTurn = 48, dateReadFresh = false))
            assertFalse(shouldStopAtDate(currentDay = 72, targetDay = 72, initialTurn = 71, dateReadFresh = false))
            assertTrue(shouldStopAtDate(currentDay = 73, targetDay = 72, initialTurn = 71, dateReadFresh = true))
            assertFalse(shouldStopAtDate(currentDay = 49, targetDay = 49, initialTurn = 49, dateReadFresh = true))
            assertFalse(shouldStopAtDate(currentDay = 50, targetDay = 49, initialTurn = 50, dateReadFresh = true))

            // Finals and Stop-at-Date checks run off the main screen on mandatory race days (career screen, race list, and Unity Cup showdown/final),
            // requiring a fresh date read for the current turn and resetting bHasCheckedDateThisTurn so the next Main screen always re-reads.
            val campaignSrc = source("$main/bot/Campaign.kt")
            val stopHelperFn = campaignSrc.substringAfter("internal fun checkConfiguredTurnStops(").substringBefore("/** At most once per")
            assertTrue(stopHelperFn.contains("if (!dateReadFresh) return"))
            val finalsFn = campaignSrc.substringAfter("open fun checkFinalsStop(").substringBefore("open fun checkStopAtDate(")
            assertTrue(finalsFn.contains("else if (!date.dayObserved || !dateReadFresh)"))
            assertTrue(finalsFn.contains("if (date.day > 72 && stopBeforeFinalsInitialTurnNumber >= 72)"))
            val stopAtDateFn = campaignSrc.substringAfter("open fun checkStopAtDate(").substringBefore("private var turnsWithPersistentNegativeStatus")
            assertTrue(stopAtDateFn.contains("else if (!date.dayObserved || !dateReadFresh)"))

            val racePrepBranch = campaignSrc.substringAfter("} else if (checkMandatoryRacePrepScreen()) {").substringBefore("} else if (checkRacingScreen()) {")
            val stopCheckIdx = racePrepBranch.indexOf("checkConfiguredTurnStops(dateReadFresh = date.lastUpdateSucceeded)")
            val handleRaceIdx = racePrepBranch.indexOf("if (!handleRaceEvents()) {")
            assertTrue(stopCheckIdx in 0 until handleRaceIdx, "race-day turn stops must run before entering handleRaceEvents")
            assertTrue(racePrepBranch.substring(0, stopCheckIdx).contains("bHasCheckedDateThisTurn = false"))
            assertTrue(racePrepBranch.substring(0, stopCheckIdx).contains("updateDate(isOnMainScreen = false)"))
            val racingSrc = source("$main/bot/Racing.kt")
            val mandatoryFn = racingSrc.substringAfter("private fun handleMandatoryRace(): Boolean {").substringBefore("private fun handleExtraRace(")
            val dateUpdateIdx = mandatoryFn.indexOf("campaign.updateDate(isOnMainScreen = false)")
            val racingStopIdx = mandatoryFn.indexOf("campaign.checkConfiguredTurnStops(dateReadFresh = raceListDateRead)")
            val prepIdx = mandatoryFn.indexOf("campaign.onScheduledRacePrepScreen()")
            assertTrue(dateUpdateIdx in 0 until racingStopIdx && racingStopIdx < prepIdx, "race list stop check sits after date read and before race items/start")
            assertTrue(mandatoryFn.substring(0, racingStopIdx).contains("val raceListDateRead ="))
            assertTrue(mandatoryFn.substring(dateUpdateIdx, racingStopIdx).contains("campaign.date.lastUpdateSucceeded"))
            val unitySrc = source("$main/bot/campaigns/UnityCup.kt")
            val unityFn = unitySrc.substringAfter("private fun handleRaceEventsUnityCup(): Boolean {").substringBefore("while (true) {")
            assertTrue(unityFn.contains("bHasCheckedDateThisTurn = false"))
            assertTrue(unityFn.contains("updateDate(isOnMainScreen = false)") && unityFn.contains("checkConfiguredTurnStops(dateReadFresh = date.lastUpdateSucceeded)"))
            val gameDateSrc = source("$main/types/GameDate.kt")
            val updateFn = gameDateSrc.substringAfter("fun update(imageUtils: CustomImageUtils")
            assertTrue(updateFn.contains("if (!applyParsedDay(parsedDay, exact = exact))"))

            // A genuine crash without a reason key still reads as an unexpected error.
            val unkeyed = queueReportText(single("TASK_RESULT_UNHANDLED_EXCEPTION", ""))
            assertEquals("Run ended with an error", unkeyed.title)
            assertEquals("The run ended with an unexpected error.", unkeyed.reason)

            // A finished career (normal, force-ended, or with a finalize stop) or breakpoint keeps its own outcome even with a reason key (including ONLY_OTHER_OUTFIT).
            assertEquals("Career finished", queueReportText(single("TASK_RESULT_COMPLETE", "GAME_UPDATE_REQUIRED")).title)
            assertEquals("Career finished", queueReportText(single("TASK_RESULT_COMPLETE", "TRAINEE_ONLY_OTHER_OUTFIT")).title)
            assertEquals("Career ended early", queueReportText(single("TASK_RESULT_COMPLETE", "NAVIGATION_UNRESPONSIVE", outcome = "FORCE_END")).title)
            assertEquals("Career not finished", queueReportText(single("TASK_RESULT_COMPLETE", "NAVIGATION_UNRESPONSIVE", finalizeStopKey = "CAREER_NOT_FINISHED")).title)
            val paused = queueReportText(single("TASK_RESULT_BREAKPOINT_REACHED", "GAME_UPDATE_REQUIRED", breakpointDetail = "Paused at turn 30."))
            assertEquals("Run paused", paused.title)
            assertTrue(paused.reason.contains("Paused at turn 30."), paused.reason)
        }

        @Test
        fun `failed race-day date reads hold stops until the next fresh read`() {
            val date = GameDate(day = 1)
            var finalsInitial = -1
            var stopDateInitial = -1

            // Before any read, neither stop can seed initialTurn or fire.
            finalsInitial = seedStopInitialTurn(finalsInitial, date.day, date.dayObserved && date.lastUpdateSucceeded)
            stopDateInitial = seedStopInitialTurn(stopDateInitial, date.day, date.dayObserved && date.lastUpdateSucceeded)
            assertEquals(-1, finalsInitial)
            assertEquals(-1, stopDateInitial)
            assertFalse(shouldStopBeforeFinals(date.day, finalsInitial, date.dayObserved && date.lastUpdateSucceeded))
            assertFalse(shouldStopAtDate(date.day, targetDay = 72, initialTurn = stopDateInitial, dateReadFresh = date.dayObserved && date.lastUpdateSucceeded))

            // Turn 71 Main screen: fresh read seeds initialTurn = 71; stops do not fire yet.
            assertTrue(date.applyParsedDay(71))
            finalsInitial = seedStopInitialTurn(finalsInitial, date.day, date.dayObserved && date.lastUpdateSucceeded)
            stopDateInitial = seedStopInitialTurn(stopDateInitial, date.day, date.dayObserved && date.lastUpdateSucceeded)
            assertEquals(71, finalsInitial)
            assertEquals(71, stopDateInitial)
            assertFalse(shouldStopBeforeFinals(date.day, finalsInitial, date.lastUpdateSucceeded))
            assertFalse(shouldStopAtDate(date.day, targetDay = 72, initialTurn = stopDateInitial, dateReadFresh = date.lastUpdateSucceeded))

            // Turn 72 mandatory race day, Read 1 (Career race-prep screen): OCR misses date.
            // Stale day 71 stays in date.day, lastUpdateSucceeded becomes false, and neither stop fires.
            assertFalse(date.applyParsedDay(null))
            assertEquals(71, date.day)
            assertTrue(date.dayObserved)
            assertFalse(date.lastUpdateSucceeded)
            assertFalse(shouldStopBeforeFinals(date.day, finalsInitial, date.lastUpdateSucceeded))
            assertFalse(shouldStopAtDate(date.day, targetDay = 72, initialTurn = stopDateInitial, dateReadFresh = date.lastUpdateSucceeded))

            // Turn 72 mandatory race day, Read 2 (Race List screen): OCR misses again.
            // Neither stop fires on the unread date.
            assertFalse(date.applyParsedDay(null))
            assertEquals(71, date.day)
            assertFalse(date.lastUpdateSucceeded)
            assertFalse(shouldStopBeforeFinals(date.day, finalsInitial, date.lastUpdateSucceeded))
            assertFalse(shouldStopAtDate(date.day, targetDay = 72, initialTurn = stopDateInitial, dateReadFresh = date.lastUpdateSucceeded))

            // Even if day had previously reached 72, an unread turn still never triggers a stop.
            val staleAt72 = GameDate(day = 1)
            assertTrue(staleAt72.applyParsedDay(72))
            assertFalse(staleAt72.applyParsedDay(null))
            assertFalse(shouldStopBeforeFinals(staleAt72.day, initialTurn = 71, dateReadFresh = staleAt72.lastUpdateSucceeded))
            assertFalse(shouldStopAtDate(staleAt72.day, targetDay = 72, initialTurn = 71, dateReadFresh = staleAt72.lastUpdateSucceeded))

            // Turn 73 Main screen: fresh read succeeds and both stops now fire before the Qualifier.
            assertTrue(date.applyParsedDay(73))
            assertTrue(date.lastUpdateSucceeded)
            assertTrue(shouldStopBeforeFinals(date.day, finalsInitial, date.lastUpdateSucceeded))
            assertTrue(shouldStopAtDate(date.day, targetDay = 72, initialTurn = stopDateInitial, dateReadFresh = date.lastUpdateSucceeded))

            // Finals stop wording distinguishes stopping before the finals (turn 72-73), the turn 74-75 fallback,
            // and an unreadable finale round that must not report a guessed turn number.
            assertEquals("Stopping bot before the finals on turn 72.", finalsStopNotificationMessage(72))
            assertEquals("Stopping bot before the finals on turn 73.", finalsStopNotificationMessage(73))
            assertEquals("Stopping bot at the finals (turn 74); the turn 72 date was not read.", finalsStopNotificationMessage(74))
            assertEquals("Stopping bot at the finals (turn 75); the turn 72 date was not read.", finalsStopNotificationMessage(75))
            val unreadableFinalsMsg = finalsStopNotificationMessage(73, exactTurnKnown = false)
            assertEquals("Stopping bot at the finals; the exact finale turn could not be read.", unreadableFinalsMsg)
            assertFalse(unreadableFinalsMsg.contains("73"))
            val finalsFn = source("$main/bot/Campaign.kt").substringAfter("open fun checkFinalsStop(").substringBefore("open fun checkStopAtDate(")
            assertTrue(finalsFn.contains("finalsStopNotificationMessage(date.day, exactTurnKnown = date.lastUpdateDayExact)"))
        }

        @Test
        fun `STOP_BEFORE_FINALS queue and single-run reports name the actual stop turn`() {
            fun finalsReport(kind: String, turn: Int?) =
                JSONObject()
                    .put("kind", kind)
                    .put("queueEnabled", kind == "STOPPED_BY_BOT")
                    .put("totalRuns", if (kind == "STOPPED_BY_BOT") 3 else 1)
                    .put("completedRuns", 0)
                    .put("startFromRun", 1)
                    .put("runReached", 1)
                    .put("resumable", kind == "STOPPED_BY_BOT")
                    .put("reasonKey", "STOP_BEFORE_FINALS")
                    .also { obj -> if (turn != null) obj.put("reasonTurn", turn) }
                    .put("runs", JSONArray().put(JSONObject().put("run", 1).put("resultCode", "TASK_RESULT_MANUALLY_STOPPED")))

            // Absent reasonTurn (including an unreadable finale round) reports the finals stop without guessing a turn number.
            val unknownTurnReason = queueReportText(finalsReport("STOPPED_BY_BOT", null)).reason
            assertTrue(unknownTurnReason.endsWith("you enabled Stop before Finals, and the career reached the finals."), unknownTurnReason)
            assertFalse(unknownTurnReason.contains("72") || unknownTurnReason.contains("73"), unknownTurnReason)
            assertTrue(queueReportText(finalsReport("SINGLE_RUN_ENDED", 72)).reason.endsWith("you enabled Stop before Finals, and the career reached turn 72."))
            assertTrue(queueReportText(finalsReport("STOPPED_BY_BOT", 73)).reason.endsWith("you enabled Stop before Finals, and the career reached turn 73."))
            assertTrue(
                queueReportText(finalsReport("STOPPED_BY_BOT", 74)).reason.endsWith(
                    "you enabled Stop before Finals, and the bot stopped at the finals on turn 74 because the turn 72 date was not read.",
                ),
            )
            assertTrue(
                queueReportText(finalsReport("SINGLE_RUN_ENDED", 75)).reason.endsWith(
                    "you enabled Stop before Finals, and the bot stopped at the finals on turn 75 because the turn 72 date was not read.",
                ),
            )

            // SessionLedger persists reasonTurn into QueueReport JSON for bot stops and omits it when unset.
            val ledger = SessionLedger("sess-finals-74", 1_000L, "1.10.0", 123).apply {
                queueEnabled = true
                totalRuns = 2
                reasonKey = "STOP_BEFORE_FINALS"
                reasonTurn = 74
            }
            val verdict = SessionEndVerdict(SessionEnd.STOPPED_BY_BOT, resumable = true, careerInFlight = true)
            val json = ledger.report(verdict, 2_000L).toJson()
            assertEquals(74, json.getInt("reasonTurn"))
            assertTrue(queueReportText(json).reason.contains("turn 74"))

            val unsetLedger = SessionLedger("sess-other-stop", 1_000L, "1.10.0", 123).apply {
                queueEnabled = true
                totalRuns = 2
                reasonKey = "STOP_AT_DATE"
                reasonTurn = null
            }
            assertFalse(unsetLedger.report(verdict, 2_000L).toJson().has("reasonTurn"))

            val campaignStops = source("$main/bot/Campaign.kt").substringAfter("internal fun checkConfiguredTurnStops(").substringBefore("private fun produceGoalSnapshotIfDue(")
            assertTrue(campaignStops.contains("StartModule.queueStopTurn = date.day.takeIf { date.lastUpdateDayExact }"))
            val startSrc = source("$main/StartModule.kt")
            assertTrue(startSrc.contains("queueStopTurn = null"))
            val writer = startSrc.substringAfter("private fun writeSessionReport(ledger: SessionLedger): QueueReport? {").substringBefore("\n    }\n")
            assertTrue(writer.contains("\"STOP_BEFORE_FINALS\"") && writer.contains("\"STOP_AT_DATE\"") && writer.contains("ledger.reasonTurn = queueStopTurn"))
        }

        @Test
        fun `STOP_AT_DATE records and reports the actual stop turn`() {
            assertEquals(
                "Stopping bot at the specified date: SENIOR DECEMBER LATE (Turn 72).",
                stopAtDateNotificationMessage("SENIOR DECEMBER LATE", targetDay = 72, currentDay = 72),
            )
            assertEquals(
                "Stopping bot on turn 74 after passing the specified date: SENIOR DECEMBER LATE (Turn 72).",
                stopAtDateNotificationMessage("SENIOR DECEMBER LATE", targetDay = 72, currentDay = 74),
            )
            val unreadableMsg = stopAtDateNotificationMessage("SENIOR DECEMBER LATE", targetDay = 72, currentDay = 73, exactTurnKnown = false)
            assertEquals(
                "Stopping bot at the finals after passing the specified date: SENIOR DECEMBER LATE (Turn 72); the exact finale turn could not be read.",
                unreadableMsg,
            )
            assertFalse(unreadableMsg.contains("73"))

            fun dateReport(kind: String, turn: Int?) =
                JSONObject()
                    .put("kind", kind)
                    .put("queueEnabled", kind == "STOPPED_BY_BOT")
                    .put("totalRuns", if (kind == "STOPPED_BY_BOT") 3 else 1)
                    .put("completedRuns", 0)
                    .put("startFromRun", 1)
                    .put("runReached", 1)
                    .put("resumable", kind == "STOPPED_BY_BOT")
                    .put("reasonKey", "STOP_AT_DATE")
                    .also { obj -> if (turn != null) obj.put("reasonTurn", turn) }
                    .put("runs", JSONArray().put(JSONObject().put("run", 1).put("resultCode", "TASK_RESULT_MANUALLY_STOPPED")))

            assertTrue(
                queueReportText(dateReport("STOPPED_BY_BOT", null)).reason.endsWith(
                    "you enabled Stop at Date, and the career reached the configured stop date.",
                ),
            )
            assertTrue(
                queueReportText(dateReport("STOPPED_BY_BOT", 51)).reason.endsWith(
                    "you enabled Stop at Date, and the bot stopped on turn 51.",
                ),
            )
            assertTrue(
                queueReportText(dateReport("SINGLE_RUN_ENDED", 74)).reason.endsWith(
                    "you enabled Stop at Date, and the bot stopped on turn 74.",
                ),
            )

            val ledger = SessionLedger("sess-stop-date-74", 1_000L, "1.10.0", 123).apply {
                queueEnabled = true
                totalRuns = 2
                reasonKey = "STOP_AT_DATE"
                reasonTurn = 74
            }
            val verdict = SessionEndVerdict(SessionEnd.STOPPED_BY_BOT, resumable = true, careerInFlight = true)
            val json = ledger.report(verdict, 2_000L).toJson()
            assertEquals(74, json.getInt("reasonTurn"))
            assertTrue(queueReportText(json).reason.contains("turn 74"))

            val campaignSrc = source("$main/bot/Campaign.kt")
            val stopAtDateFn = campaignSrc.substringAfter("open fun checkStopAtDate(").substringBefore("private var turnsWithPersistentNegativeStatus")
            assertTrue(stopAtDateFn.contains("stopAtDateNotificationMessage(stopAtDate, targetDay, date.day, exactTurnKnown = date.lastUpdateDayExact)"))
            val campaignStops = campaignSrc.substringAfter("internal fun checkConfiguredTurnStops(").substringBefore("private fun produceGoalSnapshotIfDue(")
            val stopAtDateBranch = campaignStops.substringAfter("if (checkStopAtDate(dateReadFresh))")
            assertTrue(stopAtDateBranch.contains("StartModule.queueStopTurn = date.day.takeIf { date.lastUpdateDayExact }"))
        }

        @Test
        fun `between-run stuck-screen halts name the stuck screen instead of claiming the game stopped responding`() {
            val code = Regex("[A-Z]{2,}_[A-Z]")
            for (kind in listOf("NAVIGATION_FAILED_BETWEEN_RUNS", "LAUNCH_FAILED_BEFORE_RUN")) {
                for (key in listOf("GAME_NOT_RESPONDING", "STUCK_ON_SCREEN", "")) {
                    val report =
                        JSONObject()
                            .put("kind", kind)
                            .put("queueEnabled", true)
                            .put("totalRuns", 3)
                            .put("completedRuns", 1)
                            .put("startFromRun", 1)
                            .put("runReached", 1)
                            .put("resumable", true)
                            .put("reasonKey", key)
                            .put("reasonScreen", "POST_RUN_RESULTS")
                    val text = queueReportText(report)
                    assertTrue(text.reason.endsWith("it got stuck on a post-career results screen and could not move past it."), "$kind/$key: ${text.reason}")
                    assertTrue(text.nextAction!!.startsWith("Open the game and clear the screen it stopped on, then press Start"), "$kind/$key: ${text.nextAction}")
                    assertFalse(text.body.contains("stopped responding"), "$kind/$key: ${text.body}")
                    assertFalse(text.body.contains("Close the game fully"), "$kind/$key: ${text.body}")
                    assertFalse(code.containsMatchIn(text.body), "$kind/$key: ${text.body}")
                }
            }

            // Skill Evolution dialog stuck-screen wording.
            val evoReport =
                JSONObject()
                    .put("kind", "NAVIGATION_FAILED_BETWEEN_RUNS")
                    .put("queueEnabled", true)
                    .put("totalRuns", 2)
                    .put("runReached", 1)
                    .put("resumable", true)
                    .put("reasonKey", "STUCK_ON_SCREEN")
                    .put("reasonScreen", "SKILL_EVOLUTION_DIALOG")
            assertTrue(queueReportText(evoReport).reason.endsWith("it got stuck on the Skill Evolution dialog and could not move past it."))

            // Final-run finalize stop also names the stuck screen.
            val finalizeReport =
                JSONObject()
                    .put("kind", "COMPLETED")
                    .put("queueEnabled", true)
                    .put("totalRuns", 1)
                    .put("completedRuns", 1)
                    .put("finalizeStopKey", "GAME_NOT_RESPONDING")
                    .put("finalizeStopScreen", "POST_RUN_RESULTS")
            val finalizeText = queueReportText(finalizeReport)
            assertTrue(finalizeText.reason.contains("it got stuck on a post-career results screen and could not move past it."), finalizeText.reason)
            assertFalse(finalizeText.body.contains("stopped responding"), finalizeText.body)

            // Specific failure keys keep their own cause even when reasonScreen is present.
            val lostTaps =
                JSONObject()
                    .put("kind", "NAVIGATION_FAILED_BETWEEN_RUNS")
                    .put("queueEnabled", true)
                    .put("totalRuns", 3)
                    .put("runReached", 1)
                    .put("resumable", true)
                    .put("reasonKey", "A11Y_TAPS_STOPPED")
                    .put("reasonScreen", "POST_RUN_RESULTS")
            assertTrue(queueReportText(lostTaps).reason.contains("Android stopped delivering its taps."))

            // In-career frozen game without reasonScreen keeps GAME_NOT_RESPONDING wording.
            val inCareerFrozen =
                JSONObject()
                    .put("kind", "RUN_HALTED")
                    .put("queueEnabled", true)
                    .put("totalRuns", 3)
                    .put("runReached", 1)
                    .put("resumable", true)
                    .put("reasonKey", "GAME_NOT_RESPONDING")
            assertTrue(queueReportText(inCareerFrozen).reason.contains("the game stopped responding to taps"))

            // Every navigator LaunchScreenState except ACTIVE_TRAINING_MENU and UNKNOWN has a clean plain-English label.
            val expectedStates =
                CareerLaunchNavigator.LaunchScreenState.entries
                    .map { it.name }
                    .filter { it != "ACTIVE_TRAINING_MENU" && it != "UNKNOWN" }
                    .toSet()
            assertEquals(expectedStates, STUCK_SCREEN_LABELS.keys)
            for ((state, label) in STUCK_SCREEN_LABELS) {
                assertTrue(label.isNotBlank(), state)
                assertFalse(code.containsMatchIn(label), "$state -> $label")
            }

            // SessionLedger persists reasonScreen and finalizeStopScreen into JSON and StartModule wires all navigation halts.
            val ledger =
                SessionLedger("sess-stuck-screen", 1_000L, "1.10.0", 123).apply {
                    queueEnabled = true
                    totalRuns = 2
                    haltEnd = SessionEnd.NAVIGATION_FAILED_BETWEEN_RUNS
                    haltRun = 1
                    reasonKey = "GAME_NOT_RESPONDING"
                    reasonScreen = "POST_RUN_RESULTS"
                }
            val json = ledger.report(SessionEndVerdict(SessionEnd.NAVIGATION_FAILED_BETWEEN_RUNS, resumable = true, careerInFlight = false), 2_000L).toJson()
            assertEquals("POST_RUN_RESULTS", json.getString("reasonScreen"))
            assertTrue(queueReportText(json).reason.contains("post-career results screen"))

            val startSrc = source("$main/StartModule.kt")
            assertEquals(4, Regex("ledger\\.reasonScreen = reportableNavigationScreen\\(navResult\\.lastDetectedState\\)").findAll(startSrc).count())
            assertTrue(startSrc.contains("ledger.finalizeStopScreen = reportableNavigationScreen(finalizeResult.lastDetectedState).takeIf { it.isNotEmpty() }"))
            assertTrue(startSrc.contains("ledger.reasonScreen = runError.reasonScreen"))
            assertFalse(startSrc.contains("lastDetectedState.takeIf { it.isNotEmpty() && it != \"UNKNOWN\""))

            val gameSrc = source("$main/bot/Game.kt")
            assertTrue(gameSrc.contains("reasonScreen = reportableNavigationScreen(navResult.lastDetectedState)"))
            assertFalse(gameSrc.contains("lastDetectedState.takeIf { it.isNotEmpty() && it != \"UNKNOWN\""))

            // reportableNavigationScreen preserves UNKNOWN and drops STOPPED or empty.
            assertEquals("UNKNOWN", reportableNavigationScreen(CareerLaunchNavigator.LaunchScreenState.UNKNOWN.name))
            assertEquals("POST_RUN_RESULTS", reportableNavigationScreen("POST_RUN_RESULTS"))
            assertEquals("", reportableNavigationScreen("STOPPED"))
            assertEquals("", reportableNavigationScreen(""))

            // End-to-end: NavigationResult(UNKNOWN) -> SessionLedger -> report JSON -> queueReportText reports an unrecognised screen.
            val unknownNavResult =
                NavigationResult(
                    success = false,
                    lastDetectedState = CareerLaunchNavigator.LaunchScreenState.UNKNOWN.name,
                    reasonKey = "STUCK_ON_SCREEN",
                )
            val unknownLedger =
                SessionLedger("sess-unknown-screen", 1_000L, "1.10.0", 123).apply {
                    queueEnabled = true
                    totalRuns = 2
                    haltEnd = SessionEnd.NAVIGATION_FAILED_BETWEEN_RUNS
                    haltRun = 1
                    reasonKey = unknownNavResult.reasonKey
                    reasonScreen = reportableNavigationScreen(unknownNavResult.lastDetectedState)
                }
            val unknownReport =
                unknownLedger.report(SessionEndVerdict(SessionEnd.NAVIGATION_FAILED_BETWEEN_RUNS, resumable = true, careerInFlight = false), 2_000L).toJson()
            assertEquals("UNKNOWN", unknownReport.getString("reasonScreen"))
            val unknownText = queueReportText(unknownReport)
            assertTrue(unknownText.reason.endsWith("it stopped on a screen it did not recognise."), unknownText.reason)
            assertFalse(unknownText.body.contains("post-career results screen"), unknownText.body)
            assertFalse(unknownText.body.contains("stopped responding"), unknownText.body)

            val unknownFinalizeLedger =
                SessionLedger("sess-unknown-finalize", 1_000L, "1.10.0", 123).apply {
                    queueEnabled = true
                    totalRuns = 1
                    completedRuns = 1
                    finalizeStopKey = unknownNavResult.reasonKey
                    finalizeStopScreen = reportableNavigationScreen(unknownNavResult.lastDetectedState).takeIf { it.isNotEmpty() }
                }
            val unknownFinalizeReport =
                unknownFinalizeLedger.report(SessionEndVerdict(SessionEnd.COMPLETED, resumable = false, careerInFlight = false), 2_000L).toJson()
            assertEquals("UNKNOWN", unknownFinalizeReport.getString("finalizeStopScreen"))
            val unknownFinalizeText = queueReportText(unknownFinalizeReport)
            assertTrue(unknownFinalizeText.reason.contains("it stopped on a screen it did not recognise."), unknownFinalizeText.reason)
            assertFalse(unknownFinalizeText.body.contains("post-career results screen"), unknownFinalizeText.body)

            val navSrc = source("$main/CareerLaunchNavigator.kt")
            val unknownMarker = navSrc.indexOf("captureFailureScreenshot(\"unknown_state\")")
            assertTrue(unknownMarker >= 0, "Expected unknown_state screenshot marker in CareerLaunchNavigator.kt")
            val unknownReturnBlock = navSrc.substring(unknownMarker, (unknownMarker + 600).coerceAtMost(navSrc.length))
            assertTrue(
                unknownReturnBlock.contains("lastDetectedState = LaunchScreenState.UNKNOWN.name"),
                "Unknown-screen limit return must pass UNKNOWN instead of stale currentState.name:\n$unknownReturnBlock",
            )
            assertFalse(
                unknownReturnBlock.contains("lastDetectedState = currentState.name"),
                "Unknown-screen limit return must not reuse stale currentState.name:\n$unknownReturnBlock",
            )
        }

        @Test
        fun `a single-run report never gives rotation or saved-queue advice`() {
            for (report in sweep().filter { it.getString("kind") == SessionEnd.SINGLE_RUN_ENDED.name }) {
                val text = queueReportText(report)
                val all = "${text.title} ${text.body}"
                assertFalse(all.contains("rotation", ignoreCase = true), "${report.getString("reasonKey")}: $all")
                assertFalse(all.contains("Rotate Trainees", ignoreCase = true), "${report.getString("reasonKey")}: $all")
                assertFalse(all.contains("saved queue", ignoreCase = true), "${report.getString("reasonKey")}: $all")
                assertFalse(all.contains("extra career", ignoreCase = true), "${report.getString("reasonKey")}: $all")
            }
        }

        @Test
        fun `pre-career unsettled startup dialog omits career-kept wording and in-flight error preserves reasonRotation`() {
            // Pre-career unsettled dialog (stopLeftNoCareer = true) sets careerInFlight = false and omits "The career is kept".
            val preCareerLedger =
                SessionLedger("sess-pre-career-unsettled", 1_000L, "1.10.2", 1).apply {
                    queueEnabled = true
                    totalRuns = 3
                    reasonKey = "RESUME_DIALOG_UNSETTLED"
                    stopLeftNoCareer = true
                    addRun(RunRecord(1, 1_000L, 1_500L, "TASK_RESULT_MANUALLY_STOPPED", null, null, null, null))
                }
            val preCareerVerdict =
                classifySessionEnd(
                    preCareerLedger.facts(stopRequested = true, stopByBot = true, serviceRunning = true, queueStateActive = false),
                )
            assertFalse(preCareerVerdict.careerInFlight, "pre-career stop must report careerInFlight = false")
            val preCareerReport = preCareerLedger.report(preCareerVerdict, 2_000L).toJson()
            val preCareerText = queueReportText(preCareerReport)
            assertFalse(preCareerText.body.contains("The career is kept"), preCareerText.body)
            assertFalse(preCareerText.body.contains("resumed career"), preCareerText.body)
            assertTrue(preCareerText.body.contains("before starting"), preCareerText.body)

            // Contrast: genuine resumed-career unsettled dialog (stopLeftNoCareer = false) still says "The career is kept".
            val resumedLedger =
                SessionLedger("sess-resumed-unsettled", 1_000L, "1.10.2", 2).apply {
                    queueEnabled = true
                    totalRuns = 3
                    reasonKey = "RESUME_DIALOG_UNSETTLED"
                    addRun(RunRecord(1, 1_000L, 1_500L, "TASK_RESULT_MANUALLY_STOPPED", null, null, null, null))
                }
            val resumedVerdict =
                classifySessionEnd(
                    resumedLedger.facts(stopRequested = true, stopByBot = true, serviceRunning = true, queueStateActive = true),
                )
            assertTrue(resumedVerdict.careerInFlight)
            val resumedText = queueReportText(resumedLedger.report(resumedVerdict, 2_000L).toJson())
            assertTrue(resumedText.body.contains("The career is kept"), resumedText.body)

            // In-flight outfit error with rotation on preserves reasonRotation so the report names Rotate Trainees.
            val rotLedger =
                SessionLedger("sess-rot-outfit", 1_000L, "1.10.2", 3).apply {
                    queueEnabled = true
                    totalRuns = 3
                    haltEnd = SessionEnd.STOP_ON_ERROR
                    haltRun = 1
                    haltCareerInFlight = true
                    reasonKey = "TRAINEE_ONLY_OTHER_OUTFIT"
                }
            val outfitError =
                com.steve1316.uma_android_automation.bot.TaskResult.Error(
                    code = com.steve1316.uma_android_automation.bot.TaskResultCode.TASK_RESULT_QUEUE_NAVIGATION_FAILED,
                    message = "Outfit mismatch",
                    reasonKey = "TRAINEE_ONLY_OTHER_OUTFIT",
                    reasonTrainee = "Oguri Cap",
                    reasonOutfit = "Christmas",
                    reasonRotation = true,
                    careerStarted = true,
                )
            StartModule.applyInFlightRunErrorContext(rotLedger, outfitError)
            assertTrue(rotLedger.reasonRotation, "applyInFlightRunErrorContext must copy reasonRotation")
            val rotReport = rotLedger.report(SessionEndVerdict(SessionEnd.STOP_ON_ERROR, resumable = true, careerInFlight = true), 2_000L).toJson()
            val rotText = queueReportText(rotReport)
            val rotNext = rotText.nextAction.orEmpty()
            assertTrue(rotNext.contains("Rotate Trainees"), rotNext)
            assertFalse(rotNext.contains("on Home"), rotNext)
        }

        @Test
        fun `resumed markFinishLost updates earlier runs and GAME_NOT_RESPONDING is never masked on UNKNOWN or RUN_HALTED`() {
            // 1. Resumed session revoking finish on an earlier run updates earlier.runs finishLost.
            val earlier =
                JSONObject()
                    .put("sessionId", "sess-prev")
                    .put(
                        "runs",
                        JSONArray().put(
                            JSONObject()
                                .put("run", 1)
                                .put("resultCode", "TASK_RESULT_COMPLETE")
                                .put("finishLost", false),
                        ),
                    )
            val resumedLedger =
                SessionLedger("sess-cur", 2_000L, "1.10.2", 3).apply {
                    this.earlier = earlier
                    queueEnabled = true
                    totalRuns = 3
                }
            resumedLedger.markFinishLost(1)
            val openJson = resumedLedger.openJson()
            val earlierRun1 = openJson.getJSONObject("earlier").getJSONArray("runs").getJSONObject(0)
            assertTrue(earlierRun1.optBoolean("finishLost"), "markFinishLost must mark finishLost=true on matching earlier.runs entry")

            // 2. GAME_NOT_RESPONDING on UNKNOWN or RUN_HALTED must keep the frozen-game message, never "screen it did not recognise".
            val unknownFrozen =
                JSONObject()
                    .put("kind", "NAVIGATION_FAILED_BETWEEN_RUNS")
                    .put("queueEnabled", true)
                    .put("totalRuns", 3)
                    .put("completedRuns", 1)
                    .put("haltRun", 1)
                    .put("reasonKey", "GAME_NOT_RESPONDING")
                    .put("reasonScreen", "UNKNOWN")
                    .put("resumable", true)
            val unknownText = queueReportText(unknownFrozen)
            assertTrue(unknownText.body.contains("stopped responding to taps"), unknownText.body)
            assertFalse(unknownText.body.contains("did not recognise"), unknownText.body)

            val runHaltedFrozen =
                JSONObject()
                    .put("kind", "RUN_HALTED")
                    .put("queueEnabled", true)
                    .put("totalRuns", 3)
                    .put("completedRuns", 0)
                    .put("haltRun", 1)
                    .put("careerInFlight", true)
                    .put("reasonKey", "GAME_NOT_RESPONDING")
                    .put("reasonScreen", "POST_RUN_RESULTS")
                    .put("resumable", true)
            val runHaltedText = queueReportText(runHaltedFrozen)
            assertTrue(runHaltedText.body.contains("stopped responding to taps"), runHaltedText.body)
            assertFalse(runHaltedText.body.contains("got stuck on"), runHaltedText.body)
        }

        @Test
        fun `runWords passes careerInFlight false so pre-career RESUME_DIALOG_UNSETTLED matches session report wording`() {
            val preCareerRunWords =
                runWords(
                    RunRecord(
                        run = 1,
                        startedAt = 1_000L,
                        endedAt = 1_500L,
                        resultCode = "TASK_RESULT_QUEUE_NAVIGATION_FAILED",
                        trainee = null,
                        scenario = null,
                        outcome = null,
                        turn = null,
                        reasonKey = "RESUME_DIALOG_UNSETTLED",
                    ),
                )
            assertTrue(preCareerRunWords != null && preCareerRunWords.contains("before starting"), preCareerRunWords)
            assertFalse(preCareerRunWords!!.contains("resumed career"), preCareerRunWords)
            assertFalse(preCareerRunWords.contains("The career is kept"), preCareerRunWords)
        }
    }

    @Nested
    @DisplayName("the end notification wiring")
    inner class Wiring {
        private val startModule by lazy { source("$main/StartModule.kt") }

        private val session by lazy {
            val start = startModule.indexOf("fun onStartEvent(event: StartEvent)")
            val end = startModule.indexOf("\n    /**\n     * Tests the Discord connection", start)
            assertTrue(start in 0 until end)
            startModule.substring(start, end)
        }

        private val notifier by lazy {
            val start = startModule.indexOf("private fun notifySessionEnd(libraryThread: Thread, report: QueueReport?) {")
            assertTrue(start >= 0)
            startModule.substring(start, startModule.indexOf("\n    }\n", start))
        }

        private val sessionTry by lazy { session.indexOf("\n            try {\n") }
        private val sessionCatch by lazy { session.indexOf("\n            } catch (e: Throwable) {\n") }
        private val sessionFinally by lazy { session.indexOf("\n            } finally {\n") }

        @Test
        fun `the library's thread is captured on entry, before the session can end`() {
            val capture = session.indexOf("val libraryThread = Thread.currentThread()")
            assertTrue(capture > session.indexOf("if (!sessionActive.compareAndSet(false, true)) {"), "after the duplicate-session return")
            assertTrue(capture in 0 until sessionTry)
            assertTrue(sessionTry < sessionCatch && sessionCatch < sessionFinally)
        }

        @Test
        fun `the notification starts only from the finally, with the report the writer just stored`() {
            val finallyBlock = session.substring(sessionFinally)
            val call = "notifySessionEnd(libraryThread, writeSessionReport(ledger))"
            assertEquals(1, startModule.split("notifySessionEnd(").size - 2, "one call site besides the declaration")
            assertTrue(finallyBlock.indexOf(call) in finallyBlock.indexOf("ledgerHeartbeat?.interrupt()") until finallyBlock.indexOf("sessionActive.set(false)"))
            val writer = startModule.substring(startModule.indexOf("private fun writeSessionReport(ledger: SessionLedger): QueueReport? {")).substringBefore("\n    }\n")
            assertTrue(writer.contains("ledger.report(verdict, System.currentTimeMillis()).also { QueueLedger.finishSession(context, it) }"), "the returned report is the stored one")
        }

        @Test
        fun `every way out of the session after entry passes the finally`() {
            val capture = session.indexOf("val libraryThread = Thread.currentThread()")
            val returns = Regex("\\breturn\\b(?!@)").findAll(session).map { it.range.first }.filter { it > capture }.toList()
            assertTrue(returns.size >= 3, "the refusal, diagnostic and rotation returns")
            for (at in returns) assertTrue(at in sessionTry until sessionFinally, "a return at $at leaves outside the try and its catch")
            assertTrue(session.substring(sessionCatch, sessionFinally).contains("throw e"), "an unexpected error rethrows through the finally")
            assertTrue(session.indexOf("dispatchDiagnostic(") in sessionTry until sessionCatch, "the not-started refusal throws inside the try")
            assertTrue(session.indexOf("ledger.launchIdentityRefused = true\n                    return") in sessionTry until sessionCatch)
            assertTrue(session.indexOf("ledger.rotationNotPrepared = true\n                        return") in sessionTry until sessionCatch)
        }

        @Test
        fun `a refused settings file never starts the library, so its success line never appears`() {
            val start = startModule.substring(startModule.indexOf("    fun start(launchId: String) {")).substringBefore("\n    }\n")
            val refuse = start.indexOf("refuseStartForDatabase()")
            assertTrue(refuse in 0 until start.indexOf("return", refuse))
            assertTrue(start.indexOf("return", refuse) < start.indexOf("startProjection()"))
            val dialog = startModule.substring(startModule.indexOf("private fun refuseStartForDatabase() {")).substringBefore("\n    }\n")
            assertTrue(dialog.contains(".setTitle(\"${queueReportText(JSONObject().put("kind", "REFUSED_DATABASE_UNHEALTHY")).title}\")"))
        }

        @Test
        fun `the notifier waits for the library's thread before it writes`() {
            val join = notifier.indexOf("libraryThread.join()")
            val sleep = notifier.indexOf("Thread.sleep(END_NOTIFICATION_DELAY_MS)")
            val indent = "\n                        "
            val guard = notifier.indexOf("finishEndNotification(${indent}captureRunning = { MediaProjectionService.isRunning },${indent}sessionRunning = { BotService.isRunning },")
            val post = notifier.indexOf("NotificationUtils.updateNotification(context, MainActivity::class.java, false, text.body, title = text.title, displayBigText = true)")
            assertTrue(join in 0 until sleep && sleep < guard && guard < post, "join $join, sleep $sleep, guard $guard, post $post")
            assertTrue(notifier.contains("val text = queueReportText(report?.toJson())"))
        }

        @Test
        fun `the notifier runs off the bot thread, cannot throw and never uses the app log`() {
            assertTrue(notifier.contains("isDaemon = true"))
            assertTrue(notifier.contains("start()"))
            assertEquals(2, Regex("\\} catch \\(e: Throwable\\) \\{").findAll(notifier).count())
            assertFalse(notifier.contains("MessageLog"))
            assertFalse(notifier.contains("ExceptionEvent"))
            assertFalse(notifier.contains("EventBus"))
        }

        @Test
        fun `only the notifier touches notifications, and no exception is synthesized`() {
            val users =
                repoFile("$main/StartModule.kt")
                    .parentFile
                    .walkTopDown()
                    .filter { it.isFile && it.extension == "kt" && it.readText().contains("NotificationUtils") }
                    .map { it.name }
                    .toList()
            assertEquals(listOf("StartModule.kt"), users)
            // The end notifier posts through the library; the live progress line it stops first posts the same notification alert-once.
            assertEquals(1, Regex("NotificationUtils\\.").findAll(startModule).count())
            assertEquals(1, Regex("update = \\{ NotificationUtils\\.updateNotification\\(").findAll(startModule).count())
            val progressLine = Regex("ProgressNotification\\.begin\\(captureRunning = \\{ MediaProjectionService\\.isRunning \\}\\) \\{ text ->\\s+postProgressLine\\(text\\)\\s+\\}")
            assertEquals(1, progressLine.findAll(startModule).count())
            val header = "private fun postProgressLine(text: String) {"
            assertEquals(1, Regex(Regex.escape(header)).findAll(startModule).count())
            val post = startModule.substringAfter(header).substringBefore("\n    }\n")
            val parts =
                listOf(
                    "runCatching {",
                    ".Builder(context, DeadSessionNotice.CHANNEL_ID)",
                    "StopServiceReceiver::class.java",
                    ".setOngoing(true)",
                    ".setOnlyAlertOnce(true)",
                    "notify(LIBRARY_NOTIFICATION_ID, builder.build())",
                )
            for (part in parts) assertTrue(post.contains(part), part)
            assertFalse(post.contains("Log"), "the progress post never logs")
            assertEquals(1, Regex("\\bExceptionEvent\\(").findAll(startModule).count(), "only the game thread's own post")
        }
    }
}
