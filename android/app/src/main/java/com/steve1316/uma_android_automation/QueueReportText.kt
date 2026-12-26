package com.steve1316.uma_android_automation

import com.steve1316.uma_android_automation.bot.Game
import org.json.JSONObject

/**
 * How a bot session ended, in player words: the outcome as a title, the reason with its counts, and
 * what to do next when something is needed.
 */
internal data class ReportText(val title: String, val reason: String, val nextAction: String?) {
    val body: String get() = if (nextAction == null) reason else "$reason $nextAction"
}

/**
 * The one mapping from a queue report to the words the end notification and the app show. It reads
 * the report's JSON (as stored, or [QueueReport.toJson]), so a report carries keys and counts,
 * never prose. An ending or key this version does not know falls back to a neutral line, never a
 * success.
 */
internal fun queueReportText(report: JSONObject?): ReportText {
    val kind = report?.optString("kind").orEmpty()
    val end = SessionEnd.entries.firstOrNull { it.name == kind } ?: return ReportText("Bot stopped", "The bot session ended.", null)
    val text = endingText(end, report!!)
    // A game exception has already replaced the notification with the library's error; nothing
    // that follows may read like a success.
    return if (report.optBoolean("errorPosted") && text.title in SUCCESS_TITLES) text.copy(title = "Ended with an error") else text
}

/**
 * What the app's bridge returns for the stored report: the report as stored, its words from
 * [queueReportText], and whether it ended a queue or run. The words are computed on every read and
 * never stored. A stored value that is not JSON comes back with a null report.
 */
internal fun lastReportPayload(raw: String?): String? {
    if (raw == null) return null
    val report = runCatching { JSONObject(raw) }.getOrNull()
    val text = queueReportText(report)
    val kind = SessionEnd.entries.firstOrNull { it.name == report?.optString("kind") }
    return JSONObject()
        .put("report", report ?: JSONObject.NULL)
        .put("text", JSONObject().put("title", text.title).put("reason", text.reason).put("nextAction", text.nextAction ?: JSONObject.NULL))
        .put("runEnding", kind != null && kind !in NOT_A_RUN_ENDINGS)
        .toString()
}

private val SUCCESS_TITLES = setOf("Queue finished", "Career finished", "Career ended early", "Diagnostic ended", "Nothing to resume")

private fun endingText(end: SessionEnd, r: JSONObject): ReportText {
    val total = r.optInt("totalRuns")
    val done = r.optInt("completedRuns")
    val reached = r.optInt("runReached")
    val resumable = r.optBoolean("resumable")
    val lastRun = r.optJSONArray("runs")?.let { runs -> runs.optJSONObject(runs.length() - 1) }
    val lastCode = lastRun?.optString("resultCode")
    val lastRetried = lastRun?.optBoolean("retried") == true
    val lastForceEnded = lastCode == "TASK_RESULT_COMPLETE" && lastRun?.optString("outcome") == "FORCE_END"
    val key = r.optString("reasonKey")
    return when (end) {
        SessionEnd.REFUSED_NO_APP_START ->
            ReportText(
                "Not started",
                "Not started, and nothing was spent: this start did not come from the Start button in UMA Auto+, or its launch choice changed after Start.",
                OPEN_APP_AND_START,
            )
        SessionEnd.REFUSED_LAUNCH_IDENTITY -> ReportText("Not started", LAUNCH_IDENTITY_REASON, LAUNCH_IDENTITY_NEXT)
        SessionEnd.REFUSED_DATABASE_UNHEALTHY -> ReportText("Not started", DATABASE_UNHEALTHY_REASON, DATABASE_UNHEALTHY_NEXT)
        SessionEnd.ROTATION_NOT_PREPARED ->
            ReportText(
                "Not started",
                "Not started, and nothing was spent: the rotation queue was not started from the Start button in UMA Auto+, so its trainee setups were not prepared.",
                OPEN_APP_AND_START,
            )
        SessionEnd.DIAGNOSTIC_ENDED -> ReportText("Diagnostic ended", "The diagnostic run ended.", null)
        SessionEnd.NOTHING_TO_RESUME -> ReportText("Nothing to resume", "The saved queue had already reached its last run, so there was nothing left to resume.", null)
        SessionEnd.COMPLETED -> {
            val summary = if (done >= total) (if (total == 1) "The run is done." else "All $total runs are done.") else "$done of ${runsPhrase(total)} ${if (total == 1) "is" else "are"} done."
            withFinalizeStop(ReportText(if (done >= total) "Queue finished" else "Queue ended", summary + runNotes(r), null), r)
        }
        SessionEnd.SINGLE_RUN_ENDED -> {
            // A posted crash (errorPosted = true) with TASK_RESULT_UNHANDLED_EXCEPTION must never be hidden behind a stop key;
            // genuine bot stops throw InterruptedException (isCrash == false) or return directly without posting an error.
            // GAME_LOADING_STALLED is the one connection-error stop thrown by Game.waitForLoading on a stuck loading screen.
            val canUseStopReason =
                !r.optBoolean("errorPosted") &&
                    (
                        lastCode in SINGLE_RUN_STOP_CODES ||
                            (lastCode == "TASK_RESULT_CONNECTION_ERROR" && key == "GAME_LOADING_STALLED") ||
                            (lastCode in RUN_ERROR_CODES && StartModule.isAccessibilityHaltReasonKey(key))
                    )
            when {
                key == ONLY_OTHER_OUTFIT && canUseStopReason -> singleRunOutfitText(r)
                key.isNotEmpty() && canUseStopReason ->
                    singleRunKeyText(key, r).let { ReportText("Run stopped", "The bot stopped the run: ${it.reason}", it.next(false)) }
                lastForceEnded -> withFinalizeStop(ReportText("Career ended early", "The game ended the career early: a goal was missed.", null), r)
                lastCode == "TASK_RESULT_BREAKPOINT_REACHED" && breakpointDetail(r) != null ->
                    withFinalizeStop(ReportText("Run paused", "The run stopped at a breakpoint: ${breakpointDetail(r)}", "Finish that screen in the game, then press Start in UMA Auto+."), r)
                else -> withFinalizeStop(singleRunText(lastCode), r)
            }
        }
        SessionEnd.STOPPED_BY_USER ->
            ReportText(
                haltTitle(resumable),
                "You stopped the queue with $done of ${runsPhrase(total)} done." + runNotes(r),
                if (resumable) pressStart(true).replaceFirstChar { it.uppercase() } + " To start over instead, tap Discard on Home." else null,
            )
        SessionEnd.STOPPED_BY_BOT -> {
            val why = keyText(key, r)
            // Continuing replays the same scenario check, so that stop's fix starts over instead.
            val continues = resumable && key != "CAREER_SCENARIO_MISMATCH" && key != "CAREER_SCENARIO_UNPROVEN" && key != "CAREER_SLOT_EMPTY_MID_RUN"
            ReportText(haltTitle(resumable), "The bot stopped the queue with $done of ${runsPhrase(total)} done: ${why.reason}" + runNotes(r), why.next(continues))
        }
        SessionEnd.SERVICE_ENDED ->
            if (r.optBoolean("errorPosted")) {
                ReportText(
                    "Stopped by an error",
                    "The bot stopped after an unexpected error at run $reached, with $done of ${runsPhrase(total)} done." + runNotes(r),
                    "Press Start in UMA Auto+ to run the queue again.",
                )
            } else {
                ReportText("Queue stopped", "The bot was stopped with $done of ${runsPhrase(total)} done." + runNotes(r), null)
            }
        SessionEnd.BREAKPOINT -> {
            val detail = breakpointDetail(r)
            ReportText(
                haltTitle(resumable),
                "Run $reached stopped at a breakpoint" + (detail?.let { ": $it" } ?: "."),
                "Finish that screen in the game, then ${pressStart(resumable)}",
            )
        }
        SessionEnd.GAME_UNRECOVERABLE ->
            ReportText(
                haltTitle(resumable),
                "The game stayed on a screen the bot does not know at run $reached, even after UMA Auto+ tried to reopen it. $CLOSE_FROZEN_GAME.",
                "Then ${pressStart(resumable)}",
            )
        SessionEnd.RUN_HALTED -> {
            val why = keyText(key, r)
            ReportText(haltTitle(resumable), "The queue stopped during run $reached of $total: ${why.reason}", why.next(resumable))
        }
        SessionEnd.STOPPED_AFTER_CAREER ->
            ReportText(
                haltTitle(resumable),
                "You paused the queue after run $reached of $total." + (if (resumable) " Start continues with run ${reached + 1}." else "") + runNotes(r),
                if (resumable) pressStart(true).replaceFirstChar { it.uppercase() } else null,
            )
        SessionEnd.STOP_ON_ERROR -> {
            val hasSpecificReason = !r.optBoolean("errorPosted") && (key.isNotEmpty() || r.optString("reasonScreen").trim().isNotEmpty())
            if (hasSpecificReason) {
                val why = keyText(key, r)
                val phrase = if (lastCode == "TASK_RESULT_QUEUE_NAVIGATION_FAILED") "stopped" else runErrorPhrase(lastCode)
                ReportText(
                    haltTitle(resumable),
                    "Run $reached $phrase${if (lastRetried) " again after a retry" else ""}, and Stop Queue on Error is on: ${why.reason}",
                    why.next(resumable),
                )
            } else {
                ReportText(
                    haltTitle(resumable),
                    "Run $reached ${runErrorPhrase(lastCode)}${if (lastRetried) " again after a retry" else ""}, and Stop Queue on Error is on.",
                    pressStart(resumable).replaceFirstChar { it.uppercase() },
                )
            }
        }
        SessionEnd.FIRST_SNAPSHOT_MISSING, SessionEnd.NEXT_SNAPSHOT_MISSING ->
            ReportText(
                haltTitle(resumable),
                "The queue stopped because the saved setup for the next trainee in the rotation was missing." + skipSentences(r),
                pressStart(resumable).replaceFirstChar { it.uppercase() } + " Start prepares the rotation's trainee setups before launching.",
            )
        SessionEnd.LAUNCH_FAILED_BEFORE_RUN -> {
            val why = keyText(key, r)
            ReportText(haltTitle(resumable), "The queue stopped before run ${reached + 1} of $total: ${why.reason}" + skipSentences(r), why.next(resumable))
        }
        SessionEnd.NAVIGATION_FAILED_BETWEEN_RUNS -> {
            val why = keyText(key, r)
            ReportText(haltTitle(resumable), "The queue stopped after run $reached of $total: ${why.reason}" + skipSentences(r), why.next(resumable))
        }
        SessionEnd.WAIT_INTERRUPTED ->
            ReportText(
                haltTitle(resumable),
                "The queue stopped while waiting after run $reached (often because the screen turned off).",
                "Leave the screen on while the bot runs (pressing the power button stops it), then ${pressStart(resumable)}",
            )
        SessionEnd.ENDED_WITH_ERROR ->
            ReportText(
                "Stopped by an error",
                "The bot stopped after an unexpected error.",
                "Press Start in UMA Auto+ to try again. If it keeps happening, please report it as a bug.",
            )
        SessionEnd.PROCESS_ENDED -> {
            val lastRunComplete =
                r.optJSONArray("runs")?.let { arr ->
                    (0 until arr.length()).any { idx ->
                        val run = arr.optJSONObject(idx)
                        run != null && run.optInt("run") == reached && run.optString("resultCode") == "TASK_RESULT_COMPLETE" && !run.optBoolean("finishLost")
                    }
                } ?: false
            val finishedAll =
                if (r.optBoolean("queueEnabled")) {
                    total > 0 && !r.optBoolean("careerInFlight") && (done >= total || (reached >= total && lastRunComplete))
                } else {
                    done >= 1 && !r.optBoolean("careerInFlight")
                }
            val at =
                if (reached > 0) {
                    when {
                        finishedAll && r.optBoolean("queueEnabled") -> " after finishing run $reached of $total"
                        finishedAll -> " after finishing the run"
                        r.optBoolean("queueEnabled") -> " during run $reached of $total"
                        else -> " during the run"
                    }
                } else {
                    ""
                }
            val exit = r.optJSONObject("exitInfo")
            val watchdog = exit?.optJSONObject("watchdog")
            val cause =
                if (watchdog != null) {
                    " The bot stopped itself after ${watchdog.optLong("stalledSeconds")} seconds without progress."
                } else {
                    exit?.optString("reason")?.let { EXIT_CAUSES[it] }?.let { " $it" }.orEmpty()
                }
            ReportText("App stopped unexpectedly", "UMA Auto+ stopped unexpectedly$at.$cause", if (resumable) pressStart(true).replaceFirstChar { it.uppercase() } else null)
        }
    }
}

private fun breakpointDetail(r: JSONObject): String? = r.optString("breakpointDetail").takeUnless { r.isNull("breakpointDetail") || it.isBlank() }

private fun singleRunText(code: String?): ReportText =
    when (code) {
        null -> ReportText("Run stopped", "The bot stopped before the run started.", null)
        "TASK_RESULT_COMPLETE" -> ReportText("Career finished", "The career finished.", null)
        "TASK_RESULT_MANUALLY_STOPPED" -> ReportText("Run stopped", "The run was stopped.", null)
        "TASK_RESULT_BREAKPOINT_REACHED" -> ReportText("Run paused", "The run stopped at a breakpoint.", "Finish that screen in the game, then press Start in UMA Auto+.")
        in RUN_ERROR_CODES -> ReportText("Run ended with an error", "The run ${runErrorPhrase(code)}.", "Open the game and check it, then press Start in UMA Auto+.")
        else -> ReportText("Run ended", "The run ended.", null)
    }

/** One finished run's reason in the same words, for a run that did not finish its career; null for a finished career. */
internal fun runWords(code: String?): String? = if (code == "TASK_RESULT_COMPLETE") null else singleRunText(code).reason

internal fun runWords(run: RunRecord): String? {
    if (run.finishLost) return singleRunKeyText(CAREER_NOT_FINISHED, JSONObject()).reason.replaceFirstChar { it.uppercase() }
    val key = run.reasonKey ?: return runWords(run.resultCode)
    val skipped = run.resultCode == "TASK_RESULT_SKIPPED_BY_QUEUE"
    val why = keyText(key, runRecordJson(run).put("reasonRotation", skipped).put("careerInFlight", false))
    return (if (skipped) "The run was skipped: " else "The run could not start: ") + why.reason
}

internal fun runEndedWithError(code: String?): Boolean = code in RUN_ERROR_CODES

private const val BETWEEN_RUNS = "Between runs"

private const val NOT_RUNNING = "The bot is not running"

/**
 * The one table from a status key to its words. The dashboard page's `statusPhase` holds the same
 * keys and labels (pinned by a test). An unknown key reads "Working", never a guess.
 */
internal val STATUS_LABELS: Map<String, String> =
    buildMap {
        put("armed", "Ready: tap the start button in the game")
        put("running", "Running")
        for (key in listOf("completed", "navigating", "waiting", "starting", "resuming", "retrying")) put(key, BETWEEN_RUNS)
        for (key in listOf("queueFailed", "queueHalted", "queueStopped", "queueComplete", "stoppedAfterCareer", "notRunning")) put(key, NOT_RUNNING)
    }

internal fun statusLabel(key: String?): String = STATUS_LABELS[key] ?: "Working"

/**
 * The notification's line while a session runs, e.g. "Run 2 of 4, Classic Year Late January". [date]
 * is the game date the bot last read, or null. [runRecorded] is whether [run] is already among the
 * session's finished runs: only then does a between-runs line say it ended (the queue also sends the
 * run about to start, e.g. its first run on a cold start). [pausePending] is whether "Stop after this
 * career" is requested: a running line then ends with [PAUSE_PENDING]. Built from the status key and
 * numbers only: never a queue event's message, a TP amount or a time estimate.
 */
internal fun progressLineText(status: String?, run: Int?, total: Int?, date: String?, runRecorded: Boolean = false, pausePending: Boolean = false): String {
    val label = statusLabel(status)
    val position = if (run != null && total != null && run > 0 && total > 0) "run $run of $total" else null
    val line =
        when {
            label == BETWEEN_RUNS && position != null -> if (runRecorded) "$label: $position ended" else "$label: starting $position"
            status == "running" -> listOfNotNull(position?.replaceFirstChar(Char::uppercase), date ?: label).joinToString(", ")
            position != null -> "${position.replaceFirstChar(Char::uppercase)}, $label"
            else -> label
        }
    return if (pausePending && status == "running") "$line. $PAUSE_PENDING" else line
}

/** Ends the running line while "Stop after this career" is requested; gone again once it is cancelled. */
internal const val PAUSE_PENDING = "Pausing after this career."

/** The line is posted only for a live or between-runs key, or an unknown one; never before the overlay tap or once the queue has ended. */
internal fun postsProgressLine(status: String?): Boolean = status != "armed" && statusLabel(status) != NOT_RUNNING

/** At most one post per [minIntervalMs], and never the text already showing. */
internal fun progressLineDue(text: String, lastText: String?, now: Long, lastPostAt: Long?, minIntervalMs: Long = 30_000L): Boolean =
    text != lastText && (lastPostAt == null || now - lastPostAt >= minIntervalMs)

internal fun runsPhrase(n: Int) = if (n == 1) "1 run" else "$n runs"

/**
 * Done counts only finished careers, so every count of done runs is followed by how many runs ended
 * with an error instead. The report's runs are this session's only; a resumed queue whose earlier
 * runs the report does not carry has to say so.
 */
private fun errorSentence(r: JSONObject): String {
    val earlier = r.optJSONObject("earlier")
    val played = listOfNotNull(earlier?.optJSONArray("runs"), r.optJSONArray("runs"))
    val errors = played.sumOf { runs -> (0 until runs.length()).count { runs.optJSONObject(it)?.optString("resultCode") in RUN_ERROR_CODES } }
    return when {
        errors == 0 -> ""
        r.optInt("startFromRun") > 1 && earlier == null -> " ${runsPhrase(errors)} since the queue resumed ended with an error."
        else -> " ${runsPhrase(errors)} ended with an error."
    }
}

private fun runNotes(r: JSONObject): String = resumedSentence(r) + errorSentence(r) + skipSentences(r)

/** The stops a resumed queue came back from ([earlierQueueFor]), by the run each was at when known. */
private fun resumedSentence(r: JSONObject): String {
    val stops = r.optJSONObject("earlier")?.optJSONArray("stops") ?: return ""
    val every = (0 until stops.length()).map { stops.optJSONObject(it)?.optInt("run") ?: 0 }
    val at = if (every.all { it > 0 }) every.distinct() else every
    return when {
        at.isEmpty() -> ""
        at.any { it <= 0 } -> if (at.size == 1) " It was resumed after it stopped once." else " It was resumed after it stopped ${at.size} times."
        at.size == 1 -> " It was resumed after it stopped at run ${at[0]}."
        else -> " It was resumed after it stopped at runs ${at.dropLast(1).joinToString(", ")} and ${at.last()}."
    }
}

/** The careers finished, but either the career-end steps stopped before Home or the post-career Rewards and Club step stopped after reaching Home. */
private fun withFinalizeStop(text: ReportText, r: JSONObject): ReportText {
    if (r.has("finalizeStopKey")) {
        val screenObj =
            JSONObject().apply {
                r.optString("finalizeStopScreen").trim().takeIf { it.isNotEmpty() && !r.isNull("finalizeStopScreen") }?.let { put("reasonScreen", it) }
            }
        val why =
            if (r.optBoolean("queueEnabled")) {
                keyText(r.optString("finalizeStopKey"), screenObj)
            } else {
                singleRunKeyText(r.optString("finalizeStopKey"), screenObj)
            }
        if (r.optString("finalizeStopKey") == CAREER_NOT_FINISHED) return ReportText("Career not finished", "The career was played to its end, but ${why.reason}", "Press Start in UMA Auto+.")
        return ReportText(text.title, "${text.reason} The bot then stopped before the game was back on its home screen: ${why.reason}", why.fix?.let { "$it." } ?: text.nextAction)
    }
    val extrasKey = r.optString("dailyExtrasStopKey").takeUnless { r.isNull("dailyExtrasStopKey") || it.isEmpty() } ?: return text
    val why = keyText(extrasKey, JSONObject())
    return ReportText(text.title, "${text.reason} The Rewards and Club step then stopped: ${why.reason}", why.fix?.let { "$it." } ?: text.nextAction)
}

/** Only a rotation skips, so the fix names the rotation. */
private fun skipSentences(r: JSONObject): String {
    val runs = r.optJSONArray("runs") ?: return ""
    return (0 until runs.length())
        .mapNotNull { runs.optJSONObject(it) }
        .filter { it.optString("resultCode") == "TASK_RESULT_SKIPPED_BY_QUEUE" && it.optString("reasonKey").isNotEmpty() }
        .joinToString("") { run ->
            val why = keyText(run.optString("reasonKey"), JSONObject(run.toString()).put("reasonRotation", true))
            val who = run.optString("traineeName").trim().takeIf { it.isNotEmpty() && !run.isNull("traineeName") }?.let { " ($it)" }.orEmpty()
            " Run ${run.optInt("run")}$who was skipped: ${why.reason}" + (why.fix?.let { " $it." }.orEmpty())
        }
}

private fun haltTitle(resumable: Boolean) = if (resumable) "Queue paused" else "Queue stopped"

/**
 * Resumable endings keep the resume record, which Start honors for 24 hours
 * (`QUEUE_STATE_STALE_MS`) while Run Queue is on with the same number of runs. The words carry
 * those conditions, so they agree with the Home banner when changed settings rule a resume out.
 */
internal fun pressStart(resumable: Boolean) =
    if (resumable) "press Start in UMA Auto+ within 24 hours, with Run Queue on and the same number of runs, to continue the queue." else "press Start in UMA Auto+."

private val RUN_ERROR_CODES = setOf("TASK_RESULT_UNHANDLED_EXCEPTION", "TASK_RESULT_CONNECTION_ERROR", "TASK_RESULT_TIMED_OUT", "TASK_RESULT_QUEUE_NAVIGATION_FAILED")

/** Result codes a single-run bot stop can arrive under; timeouts, connection errors, completions, and breakpoints keep their own report. */
private val SINGLE_RUN_STOP_CODES: Set<String?> =
    setOf(null, "TASK_RESULT_MANUALLY_STOPPED", "TASK_RESULT_UNHANDLED_EXCEPTION", "TASK_RESULT_QUEUE_NAVIGATION_FAILED")

private fun runErrorPhrase(code: String?) =
    when (code) {
        "TASK_RESULT_TIMED_OUT" -> "timed out"
        "TASK_RESULT_CONNECTION_ERROR" -> "lost its connection to the game server"
        else -> "ended with an unexpected error"
    }

private val EXIT_CAUSES =
    mapOf(
        "LOW_MEMORY" to "Android closed it to free memory.",
        "CRASH" to "It crashed.",
        "CRASH_NATIVE" to "It crashed.",
        "ANR" to "It stopped responding.",
        "USER_REQUESTED" to "It was force stopped.",
    )

/** Why a navigation or the bot stopped the queue, and the fix, which ends in pressing Start. */
internal class KeyText(val reason: String, val fix: String?) {
    fun next(resumable: Boolean): String = if (fix == null) pressStart(resumable).replaceFirstChar { it.uppercase() } else "$fix, then ${pressStart(resumable)}"
}

/** The reason keys the navigator and the bot's own stops set; any other key reads as a screen the bot could not pass. */
internal val REPORT_REASON_KEYS =
    mapOf(
        "TP_EMPTY" to KeyText("TP ran out.", "Wait for TP to refill, or turn on Restore TP with Items in Run Queue Settings"),
        "TP_RESTORE_CAP" to KeyText("it reached its limit of TP restores for one Start.", null),
        "TP_NO_RESTORE_ITEM" to KeyText("no TP restore item was found.", "Restore TP by hand"),
        "TP_CARATS_NOT_ALLOWED" to
            KeyText(
                "no Toughness 30 or Star Fruit was left, and Carats are not allowed for TP restores.",
                "Restock Toughness 30 or Star Fruit, restore TP by hand, or turn on Allow Carats for TP Restore in Run Queue Settings",
            ),
        "VETERAN_ROSTER_FULL" to KeyText("your Veteran list is full.", "Transfer or release Veterans in the game"),
        "UNSPENT_SKILL_POINTS" to KeyText("the career ended with skill points left, so the bot did not press Finish.", "Spend the points (or press Finish yourself)"),
        "SPARKS_NEED_HAND" to KeyText("the Spark selection needs you.", "Finish the Spark selection in the game (keeping the original set is always safe)"),
        "REUSE_OFF" to KeyText("Reuse Last Launch Setup is off, so the next career could not be set up.", "Turn on Reuse Last Launch Setup in Run Queue Settings, or set up the career by hand"),
        "REQUIRED_DECK" to DECK_TEXT,
        "DECK_INCOMPLETE" to DECK_TEXT,
        "BORROW_NEEDS_HAND" to DECK_TEXT,
        "TRAINEE_IN_DECK" to
            KeyText(
                "the support deck has a card of the trainee's own character, so the game would not start the career. Nothing was spent.",
                "Swap that card or choose another deck in the game, or turn on Auto-Fill Support Deck with Required Support Deck off",
            ),
        "FINAL_CONFIRMATION_MODE_UNVERIFIED" to
            KeyText(
                "the bot could not confirm that Normal Career was selected on the Final Confirmation screen, so it did not press Start Career. No career was started and no TP was spent.",
                "Check that Normal Career is selected on the Final Confirmation screen",
            ),
        "GRAND_CONCERT_SCREEN_UNSUPPORTED" to
            KeyText(
                "Grand Concert is not supported on this screen size yet (it needs a screen 1080 pixels wide and at least 1920 tall). The bot stopped without starting a new career; a career already in the game is kept.",
                "Pick another scenario's preset, or set the screen to 1080 pixels wide (FHD+ on a phone, 1080x1920 on an emulator)",
            ),
        "CAPTURE_OR_ACCESSIBILITY" to KeyText("the bot lost screen capture or its accessibility service.", "Check that both are on"),
        "STUCK_ON_SCREEN" to STUCK_TEXT,
        "DIALOG_NOT_CLOSED" to KeyText("it was stuck on a game dialog that showed none of the buttons it knows how to press.", "Close the dialog in the game"),
        "TRAINEE_NOT_FOUND" to KeyText("the next trainee in the rotation was not found on the trainee list.", "Check the rotation list, or pick the trainee by hand"),
        ONLY_OTHER_OUTFIT to
            KeyText(
                "the next trainee is on the trainee list only in an outfit that has its own preset.",
                "Apply that outfit's own preset on Home, or pick it for this trainee under Rotate Trainees in Run Queue Settings",
            ),
        "NAVIGATION_TIMEOUT" to KeyText("getting to the next career took too long.", "Check that the game is responding"),
        "NAVIGATION_UNRESPONSIVE" to KeyText("getting to the next career stopped responding.", "Check that the game is responding"),
        "TRAINEE_MISMATCH" to KeyText("the trainee in the career was not the one the rotation expected.", "Check the rotation list, return the game to its home screen"),
        "SCENARIO_MISMATCH" to
            KeyText(
                "the run had loaded settings for a different scenario than its rotation trainee. The career is kept, and Start continues it with that " +
                    "trainee's settings. If it stops again, check the trainee's scenario under Rotate Trainees in Run Queue Settings.",
                null,
            ),
        "CAREER_SCENARIO_MISMATCH" to
            KeyText(
                "the career in the game is from a different scenario than this run's settings. The career is kept.",
                "Select a preset for that career's scenario on Home, discarding any saved queue there, or finish the career in the game",
            ),
        "CAREER_SCENARIO_UNPROVEN" to
            KeyText(
                "the career's screen did not show the markers its scenario expects, so it may be a career from another scenario, or from " +
                    "a scenario the bot does not support yet. The career is kept.",
                "Check the career's scenario in the game: select a preset for it on Home, discarding any saved queue there, or finish the career in the game",
            ),
        "SCENARIO_NOT_FOUND" to
            KeyText(
                "the game's scenario list never showed the scenario this run needs. A game update may have changed the list.",
                "Check for an UMA Auto+ update",
            ),
        "SCENARIO_UNSUPPORTED" to KeyText("the selected scenario is not one this version of UMA Auto+ plays.", "Select another preset on Home, or check for an UMA Auto+ update"),
        CAREER_NOT_FINISHED to
            KeyText(
                "the game's daily reset or another interruption stopped the career's Finish. The career is kept, and Start finishes it. " +
                    "Finishing it by hand instead can make the queue play an extra career.",
                null,
            ),
        "CAREER_RUN_ERROR" to
            KeyText("the run ended with an error while its career was still in progress. The career is kept, and Start continues it.", null),
        "CONNECTION_LOST" to KeyText("the game lost its connection to its server and did not reconnect in time.", "Check the device's internet connection and clear the error in the game"),
        "DOWNLOAD_FAILED" to KeyText("the game could not finish downloading its data.", "Check the device's internet connection and let the game finish its download"),
        "DATA_DOWNLOAD_PROMPT" to
            KeyText(
                "the game asked to download additional data, and the bot could not find the prompt's OK button.",
                "Answer the game's data prompt (OK, or Title Screen for a data update) and let any download finish",
            ),
        "GAME_UPDATE_REQUIRED" to
            KeyText("the game asks to be updated from the store. The bot does not tap the prompt's store button.", "Update the game from the store and open it"),
        "DATA_UPDATE" to
            KeyText("the game has new data and needs to go back to its title screen to download it. The bot does not tap Title Screen.", "Tap Title Screen in the game and let the download finish"),
        "SESSION_EXPIRED" to KeyText("the game ended its session and needs to go back to its title screen.", "Tap Title Screen in the game and wait for its home screen"),
        "GAME_UNRECOVERABLE" to KeyText("the game stayed on a screen the bot does not know, even after UMA Auto+ tried to reopen it. $CLOSE_FROZEN_GAME.", null),
        "GAME_LOADING_STALLED" to
            KeyText(
                "the game kept showing its loading or Connecting screen for ${Game.LOADING_HARD_LIMIT_MS / 60_000} minutes with no error. " +
                    "$CLOSE_FROZEN_GAME; if it stays stuck, restart the emulator or device.",
                null,
            ),
        "GAME_LOADING_TIMEOUT" to
            KeyText(
                "the game kept showing its loading or Connecting screen, with no error, for longer than the bot waits for it. " +
                    "$CLOSE_FROZEN_GAME; if it stays stuck, restart the emulator or device.",
                null,
            ),
        "A11Y_GRANT_MISSING" to
            KeyText(
                "its accessibility service needed a repair, and UMA Auto+ does not have the permission to repair it.",
                "Turn UMA Auto+ off and on again in Settings > Accessibility",
            ),
        "A11Y_TAPS_STOPPED" to KeyText("Android stopped delivering its taps.", "Turn UMA Auto+ off and on again in Settings > Accessibility"),
        "A11Y_INPUT_DEAD" to KeyText("its taps stopped having any effect, even after it restarted its accessibility service.", "Restart MuMu or the device"),
        "TAPS_HAD_NO_EFFECT" to
            KeyText(
                "its taps stopped changing the screen, even after it restarted its accessibility service, and it could not tell whether its taps or the game had stopped responding.",
                "Close the game fully and open it again; if taps still do nothing, restart MuMu or the device",
            ),
        "GAME_NOT_RESPONDING" to
            KeyText("the game stopped responding to taps while the bot's own taps still reached the screen, and UMA Auto+ could not get it going again. $CLOSE_FROZEN_GAME.", null),
        "PURCHASE_PROMPT" to KeyText("the game opened a Carat purchase or age check, which the bot never touches.", "Close it in the game"),
        "STOP_BEFORE_FINALS" to KeyText("you enabled Stop before Finals, and the career reached the finals.", null),
        "STOP_AT_DATE" to KeyText("you enabled Stop at Date, and the career reached the configured stop date.", null),
        "GRANDMASTERS_SPECIAL_RACE_STUCK" to
            KeyText(
                "it could not enter the Grandmasters special race after several tries. The career is kept.",
                "Enter or finish the Grandmasters special race in the game",
            ),
        "CAREER_SCENARIO_HEADER_COVERED" to
            KeyText(
                "the top of the screen stayed covered, so Grand Concert could not be told from Grandmasters. The career is kept.",
                "Clear any notification or overlay at the top of the screen",
            ),
        "CAREER_SLOT_EMPTY_MID_RUN" to
            KeyText(
                "after returning to Home mid-career, the game opened new-career setup instead of resuming the career, so the bot stopped without starting a new career or spending TP.",
                "Check the game's Home screen",
            ),
        "RESUME_DIALOG_UNSETTLED" to
            KeyText(
                "it could not dismiss a confirmation dialog that was already open on resume, so it stopped without confirming it. The career is kept.",
                "Close that dialog in the game",
            ),
        "CAREER_END_PICKS_KEPT" to
            KeyText(
                "skills picked in an earlier attempt may still be selected on the career-end Learn screen, and they were never confirmed. The picks and the career are kept.",
                "On the Learn screen in the game, press Confirm to buy the picks or Reset to drop them, and go back to the career's result screen",
            ),
        "QUEUE_STATE_WRITE_FAILED" to
            KeyText(
                "the bot could not save its queue state to storage, so it stopped before starting the next run.",
                "Check free storage on the device and restart the app",
            ),
    )

private val DECK_TEXT get() = KeyText("the support deck for the next career could not be set up.", "Set up the deck in the game (or change Required Support Deck)")

// In the reason itself: the interrupted-queue banner shows only the reason.
private const val CLOSE_FROZEN_GAME = "Close the game fully (swipe it away in Recent apps) and open it again"

private val STUCK_TEXT get() = KeyText("it reached a screen it could not get past.", "Open the game and clear the screen it stopped on")

/** Single-run wording for keys whose queue copy refers to a rotation or saved queue. */
private val SINGLE_RUN_REASON_OVERRIDES: Map<String, KeyText> =
    mapOf(
        "TRAINEE_NOT_FOUND" to KeyText("the selected trainee was not found on the trainee list.", "Check the selected preset on Home, or pick the trainee by hand"),
        "TRAINEE_MISMATCH" to KeyText("the trainee in the career did not match the selected preset.", "Return the game to its home screen, or select the matching preset on Home"),
        "SCENARIO_MISMATCH" to
            KeyText(
                "the run had loaded settings for a different scenario than this trainee. The career is kept.",
                "Select a preset for that career's scenario on Home, or finish the career in the game",
            ),
        "CAREER_SCENARIO_MISMATCH" to
            KeyText(
                "the career in the game is from a different scenario than this run's settings. The career is kept.",
                "Select a preset for that career's scenario on Home, or finish the career in the game",
            ),
        "CAREER_SCENARIO_UNPROVEN" to
            KeyText(
                "the career's screen did not show the markers its scenario expects, so it may be a career from another scenario, or from " +
                    "a scenario the bot does not support yet. The career is kept.",
                "Check the career's scenario in the game: select a preset for it on Home, or finish the career in the game",
            ),
        CAREER_NOT_FINISHED to
            KeyText("the game's daily reset or another interruption stopped the career's Finish. The career is kept, and Start finishes it.", null),
    )

private fun singleRunKeyText(key: String, r: JSONObject): KeyText = SINGLE_RUN_REASON_OVERRIDES[key] ?: keyText(key, r)

private fun keyText(key: String, r: JSONObject): KeyText =
    if (key == "RESUME_DIALOG_UNSETTLED" && r.has("careerInFlight") && !r.optBoolean("careerInFlight")) {
        KeyText(
            "an open turn-committing dialog could not be dismissed before starting, so the bot stopped without confirming it.",
            "Close that dialog in the game",
        )
    } else {
        namedOutfit(key, r)?.let { (trainee, outfit) ->
            val fix =
                if (r.optBoolean("reasonRotation")) {
                    "Pick the $trainee ($outfit) preset for this trainee under Rotate Trainees in Run Queue Settings"
                } else {
                    "Apply the $trainee ($outfit) preset on Home"
                }
            KeyText("$trainee is on your roster only as $outfit, which has its own preset.", fix)
        } ?: turnStopText(key, r) ?: stuckScreenText(key, r) ?: REPORT_REASON_KEYS[key] ?: STUCK_TEXT
    }

/** Plain-English names for [CareerLaunchNavigator.LaunchScreenState] values when the between-run navigator halts stuck on a screen. */
internal val STUCK_SCREEN_LABELS: Map<String, String> =
    mapOf(
        "CAREER_SUMMARY" to "the career summary screen",
        "CAREER_END_SKILL_SCREEN" to "the career-end Learn skills screen",
        "MID_CAREER_SKILL_SCREEN" to "the mid-career Learn skills screen",
        "COMPLETE_CAREER_CONFIRMATION" to "the Complete Career confirmation dialog",
        "POST_RUN_RESULTS" to "a post-career results screen",
        "SKILL_EVOLUTION_DIALOG" to "the Skill Evolution dialog",
        "SKILL_EVOLUTION_CUT_IN" to "the Skill Evolution animation",
        "QUIT_GAME_DIALOG" to "the quit game dialog",
        "UNMATCHED_CONFIRM_DIALOG" to "an unrecognised confirmation dialog",
        "SPARKS_SCREEN" to "the Sparks screen",
        "CONFIRM_REROLL_DIALOG" to "the Confirm Reroll dialog",
        "SPARKS_REROLL_TP_PROMPT" to "the Sparks reroll Restore TP dialog",
        "SPARKS_REROLLED_RESULT" to "the Sparks Rerolled screen",
        "SPARK_SELECTION_INTRO" to "the Spark Selection intro dialog",
        "SPARK_SELECTION_PAGER" to "the Spark Selection screen",
        "SPARK_SELECTION_CONFIRMATION" to "the Spark Selection confirmation dialog",
        "SPARKS_KEEP_CONFIRMATION" to "the Sparks confirmation dialog",
        "CAREER_COMPLETE_DIALOG" to "the Career Complete dialog",
        "CONTINUE_CAREER_DIALOG" to "the Continue Career dialog",
        "PURCHASE_ALARM_CLOCK_DIALOG" to "the Purchase Alarm Clock dialog",
        "VETERAN_UMAMUSUME_MAX" to "the Veteran Umamusume Max popup",
        "HOME_SCREEN" to "the home screen",
        "SCENARIO_SELECT" to "Scenario Select",
        "TRAINEE_SELECT_SCREEN" to "Trainee Select",
        "LEGACY_SELECT_SCREEN" to "Legacy Select",
        "SUPPORT_DECK_SCREEN" to "Support Deck selection",
        "PRE_RUN_CONFIRMATION" to "the Start Career confirmation screen",
        "QUICK_MODE_PROMPT" to "the Quick Mode prompt",
        "TAP_TO_CONTINUE" to "a cutscene or tap-to-continue screen",
        "CINEMATIC_INTRO" to "the opening intro screen",
        "TP_RESTORE_DIALOG" to "the Restore TP dialog",
        "RECOVER_TP_QUANTITY" to "the Recover TP dialog",
        "DIALOG_HANDLED" to "a game dialog",
        "GAME_LOADING" to "the game's loading screen",
        "TITLE_SCREEN" to "the title screen",
        "UMA_OUTING_POPUP" to "the Uma Outing popup",
        "TRAINING_SELECTION_SCREEN" to "the Training selection screen",
    )

private val STUCK_SCREEN_KEYS = setOf("", "STUCK_ON_SCREEN", "GAME_NOT_RESPONDING")
private val BETWEEN_RUN_STUCK_KINDS = setOf("NAVIGATION_FAILED_BETWEEN_RUNS", "LAUNCH_FAILED_BEFORE_RUN", "COMPLETED")

/**
 * When the between-run navigator halts stuck on a known screen, name that screen instead of
 * claiming the game stopped responding to taps (a disabled button or unhandled dialog passes the
 * own-input probe even while the game is alive). Never overrides `GAME_NOT_RESPONDING` on `UNKNOWN`
 * or in-career `RUN_HALTED`.
 */
private fun stuckScreenText(key: String, r: JSONObject): KeyText? {
    if (key !in STUCK_SCREEN_KEYS) return null
    val screen = r.optString("reasonScreen").trim()
    if (key == "GAME_NOT_RESPONDING") {
        val kind = r.optString("kind").trim()
        if (kind.isNotEmpty() && kind !in BETWEEN_RUN_STUCK_KINDS) return null
        val label = STUCK_SCREEN_LABELS[screen] ?: return null
        return KeyText("it got stuck on $label and could not move past it.", "Open the game and clear the screen it stopped on")
    }
    if (screen == CareerLaunchNavigator.LaunchScreenState.UNKNOWN.name) {
        return KeyText("it stopped on a screen it did not recognise.", "Open the game and clear the screen it stopped on")
    }
    val label = STUCK_SCREEN_LABELS[screen] ?: return null
    return KeyText("it got stuck on $label and could not move past it.", "Open the game and clear the screen it stopped on")
}

private fun turnStopText(key: String, r: JSONObject): KeyText? {
    val turn = r.optInt("reasonTurn", 0)
    if (turn <= 0) return null
    return when (key) {
        "STOP_BEFORE_FINALS" -> {
            val reason =
                if (turn >= 74) {
                    "you enabled Stop before Finals, and the bot stopped at the finals on turn $turn because the turn 72 date was not read."
                } else {
                    "you enabled Stop before Finals, and the career reached turn $turn."
                }
            KeyText(reason, null)
        }
        "STOP_AT_DATE" -> KeyText("you enabled Stop at Date, and the bot stopped on turn $turn.", null)
        else -> null
    }
}

/** Trainee Select found the trainee only in an outfit her plain preset skips. */
private const val ONLY_OTHER_OUTFIT = "TRAINEE_ONLY_OTHER_OUTFIT"

/** The game was back on Home with the finished career still in progress. */
private const val CAREER_NOT_FINISHED = "CAREER_NOT_FINISHED"

private fun namedOutfit(key: String, r: JSONObject): Pair<String, String>? {
    if (key != ONLY_OTHER_OUTFIT) return null
    val trainee = r.optString("reasonTrainee").trim()
    val outfit = r.optString("reasonOutfit").trim()
    return if (trainee.isEmpty() || outfit.isEmpty()) null else trainee to outfit
}

/** The fix is on Home, not in a rotation. */
private fun singleRunOutfitText(r: JSONObject): ReportText {
    val named = namedOutfit(ONLY_OTHER_OUTFIT, r)
    val why =
        named?.let { (trainee, outfit) -> KeyText("$trainee is on your roster only as $outfit, which has its own preset.", "Apply the $trainee ($outfit) preset on Home") }
            ?: KeyText("the trainee is on the trainee list only in an outfit that has its own preset.", "Apply that outfit's own preset on Home")
    return ReportText("Run stopped", "The run stopped at Trainee Select: ${why.reason}", why.next(false))
}

private const val OPEN_APP_AND_START = "Open UMA Auto+, press Start, then tap the overlay button."

/** Together these are [StartModule.SETTINGS_NOT_DELIVERED_MESSAGE], the refusal's log line. */
internal const val LAUNCH_IDENTITY_REASON = "Not started, and nothing was spent: the settings UMA Auto+ checked when you pressed Start did not reach the bot."
internal const val LAUNCH_IDENTITY_NEXT =
    "Force stop UMA Auto+ (Android Settings, Apps, UMA Auto+, Force stop), reopen it, turn its accessibility service back on if it was switched off, then press Start again."

/** Together these are [StartModule.DATABASE_UNHEALTHY_MESSAGE], the refusal's dialog. */
internal const val DATABASE_UNHEALTHY_REASON = "Not started, and nothing was spent: UMA Auto+ could not safely use its saved settings file."
internal const val DATABASE_UNHEALTHY_NEXT =
    "If your device's storage is full, free some space first. Then force stop UMA Auto+ (Android Settings, Apps, UMA Auto+, Force stop), " +
        "reopen it, turn its accessibility service back on if it was switched off, and press Start again. " +
        "When it opens, it checks the file again and restores it from the last good backup if it is damaged. " +
        "If this message comes back, please report it as a bug."
