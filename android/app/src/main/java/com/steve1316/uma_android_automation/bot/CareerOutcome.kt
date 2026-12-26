package com.steve1316.uma_android_automation.bot

import com.steve1316.uma_android_automation.types.StatName
import org.json.JSONObject

/** Only observations, never a claimed complete career. Mandatory and special races can share a date. */
internal class GrandmastersRaceObservations {
    private val seen = linkedMapOf<Pair<Int, Boolean>, Boolean>()
    private var missedDate = false

    fun observe(day: Int?, special: Boolean, firstSeen: Boolean) {
        if (day == null || day <= 0 || (special && day !in setOf(24, 48, 72))) {
            missedDate = true
            return
        }
        val key = day to special
        seen[key] = firstSeen || seen[key] == true
    }

    fun report(): JSONObject {
        val rows = org.json.JSONArray()
        var counted = 0
        var wins = 0
        for ((key, first) in seen) {
            val (day, special) = key
            val growth = special && day == 24
            if (!growth) {
                counted++
                if (first) wins++
            }
            rows.put(JSONObject().put("day", day).put("special", special).put("counted", !growth)
                .put("place", if (first) 1 else JSONObject.NULL))
        }
        return JSONObject().put("observations", rows).put("unresolvedDate", missedDate)
            .put("countedObserved", counted).put("winsObserved", wins)
    }
}

/**
 * The career the last `[CAREER_END]` record was written for, stored so a restarted process can tell
 * its end screen was already recorded and whether a queue run already credited it.
 */
internal data class CareerEndKey(
    val trainee: String,
    val scenario: String,
    val fans: Int,
    val atMs: Long,
    val credited: Boolean = false,
    val creditedRun: Int? = null,
    val legacyUnversioned: Boolean = false,
)

/** Stop keys for a resumed career halted before playing a turn or an empty-slot mid-run refusal, where no career end should be recorded. */
internal val RESUME_HALT_STOP_KEYS =
    setOf(
        "CAREER_SCENARIO_UNPROVEN",
        "CAREER_SCENARIO_HEADER_COVERED",
        "CAREER_SLOT_EMPTY_MID_RUN",
        "CAREER_SCENARIO_MISMATCH",
        "SCENARIO_MISMATCH",
        "TRAINEE_MISMATCH",
        "GRAND_CONCERT_SCREEN_UNSUPPORTED",
        "RESUME_DIALOG_UNSETTLED",
        "CAREER_END_PICKS_KEPT",
    )

/**
 * True when a task exit should write `[CAREER_END]` records and stash career-end facts. A halted
 * resume or empty-slot refusal ([RESUME_HALT_STOP_KEYS]) leaves no completed career end to record.
 */
internal fun shouldRecordCareerEnd(resultCode: TaskResultCode, queueStopKey: String?): Boolean =
    !(
        (resultCode == TaskResultCode.TASK_RESULT_MANUALLY_STOPPED || resultCode == TaskResultCode.TASK_RESULT_SKIPPED_BY_QUEUE) &&
            queueStopKey in RESUME_HALT_STOP_KEYS
    )

/** The queueState row holding the [CareerEndKey]. */
internal const val CAREER_END_KEY_SETTING = "careerEndKey"

/** The queueState row holding in-flight finale counters across a mid-career process restart. */
internal const val CAREER_PROGRESS_SETTING = "careerProgressSnapshot"

/** Per-career finale counters saved before a process restart so a resumed career keeps them. */
internal data class CareerProgressSnapshot(
    val trainee: String,
    val scenario: String,
    val finaleRaces: Int,
    val finaleWins: Int,
    val atMs: Long,
)

/** A day, the same window in which an interrupted queue is still resumed. */
internal const val CAREER_END_KEY_MAX_AGE_MS: Long = 24 * 60 * 60 * 1000L

internal fun careerProgressSnapshotValue(snapshot: CareerProgressSnapshot): String =
    JSONObject()
        .put("trainee", snapshot.trainee)
        .put("scenario", snapshot.scenario)
        .put("finaleRaces", snapshot.finaleRaces)
        .put("finaleWins", snapshot.finaleWins)
        .put("atMs", snapshot.atMs)
        .toString()

/** Null for a missing, cleared, or damaged progress snapshot row. */
internal fun parseCareerProgressSnapshot(raw: String?): CareerProgressSnapshot? {
    if (raw.isNullOrBlank()) return null
    return try {
        val json = JSONObject(raw)
        CareerProgressSnapshot(
            trainee = json.getString("trainee"),
            scenario = json.getString("scenario"),
            finaleRaces = json.getInt("finaleRaces"),
            finaleWins = json.getInt("finaleWins"),
            atMs = json.getLong("atMs"),
        )
    } catch (_: Exception) {
        null
    }
}

/**
 * Restores prior-process finale counters only for a resumed career (`!careerLaunched`) with the same
 * known trainee and scenario inside [CAREER_END_KEY_MAX_AGE_MS].
 */
internal fun restoreCareerProgress(
    saved: CareerProgressSnapshot?,
    trainee: String,
    scenario: String,
    careerLaunched: Boolean,
    nowMs: Long,
): CareerProgressSnapshot? {
    if (careerLaunched || saved == null) return null
    if (trainee.isBlank() || trainee == "unknown" || scenario.isBlank() || scenario == "unknown") return null
    if (saved.finaleRaces <= 0 || saved.finaleWins < 0 || saved.finaleWins > saved.finaleRaces) return null
    if (saved.trainee != trainee || saved.scenario != scenario) return null
    if (nowMs - saved.atMs !in 0..CAREER_END_KEY_MAX_AGE_MS) return null
    return saved
}

/**
 * Finale counts to report on `[CAREER_END]`. A resumed career that neither observed a finale race in this
 * process nor restored prior-process counters reports null (`unknown` on the ledger line, JSON null in
 * `careers.jsonl`) instead of zeros that look like a fresh observation.
 */
internal fun reportedFinaleCounts(
    finaleRaces: Int,
    finaleWins: Int,
    careerResumed: Boolean,
    restoredFromPriorProcess: Boolean,
): Pair<Int?, Int?> =
    if (careerResumed && finaleRaces == 0 && !restoredFromPriorProcess) {
        null to null
    } else {
        finaleRaces to finaleWins
    }

/**
 * True when this completed career end, which this run did not launch, is the career last recorded: a restart or a lost Finish
 * re-enters the same end screen. Same trainee, scenario and readable final fans within [CAREER_END_KEY_MAX_AGE_MS].
 */
internal fun careerEndAlreadyRecorded(
    saved: CareerEndKey?,
    trainee: String,
    scenario: String,
    fans: Int,
    careerLaunched: Boolean,
    completed: Boolean,
    nowMs: Long,
): Boolean {
    if (careerLaunched || !completed || fans <= 0 || saved == null) return false
    return saved.trainee == trainee && saved.scenario == scenario && saved.fans == fans && nowMs - saved.atMs in 0..CAREER_END_KEY_MAX_AGE_MS
}

internal fun careerEndKeyValue(key: CareerEndKey): String =
    JSONObject()
        .put("trainee", key.trainee)
        .put("scenario", key.scenario)
        .put("fans", key.fans)
        .put("atMs", key.atMs)
        .put("credited", key.credited)
        .apply {
            key.creditedRun?.let { put("creditedRun", it) }
        }.toString()

/** True when [a] and [b] identify the same recorded career-end row. */
internal fun careerEndKeysMatchIdentity(a: CareerEndKey, b: CareerEndKey): Boolean =
    a.trainee == b.trainee && a.scenario == b.scenario && a.fans == b.fans && a.atMs == b.atMs

/** Marks a recorded [CareerEndKey] as credited to [creditedRun] when `completedRuns` increments. */
internal fun markCareerEndKeyCredited(saved: CareerEndKey?, creditedRun: Int): CareerEndKey? =
    saved?.copy(credited = true, creditedRun = creditedRun, legacyUnversioned = false)

/**
 * Marks [saved] as credited to [creditedRun] only when [expected] is non-null, identifies the
 * same recorded career-end row, and is not already credited to a different run. Returns null when
 * this run wrote no key (for example when final fan OCR failed) or recorded a different career, so
 * an earlier career's key is never relabeled.
 */
internal fun markCareerEndKeyCreditedIfMatches(
    saved: CareerEndKey?,
    expected: CareerEndKey?,
    creditedRun: Int,
): CareerEndKey? {
    if (saved == null || expected == null || !careerEndKeysMatchIdentity(saved, expected)) return null
    if (saved.credited && saved.creditedRun != creditedRun) return null
    return markCareerEndKeyCredited(saved, creditedRun)
}

/** Clears the credited flag on [saved] when `haltCareerNotFinished` / `markFinishLost` revokes credit. */
internal fun clearCareerEndKeyCredit(saved: CareerEndKey?): CareerEndKey? =
    saved?.copy(credited = false, creditedRun = null, legacyUnversioned = false)

/**
 * Clears the credited flag on [saved] only when [expected] is non-null, identifies the same
 * recorded career-end row, and (when [expectedCreditedRun] is given) belongs to that run. Returns
 * null when this run wrote no key, recorded a different career, or [saved] is already credited
 * without proving [expectedCreditedRun] owned that credit, so revocation never clears an earlier
 * or unowned career's credit.
 */
internal fun clearCareerEndKeyCreditIfMatches(
    saved: CareerEndKey?,
    expected: CareerEndKey?,
    expectedCreditedRun: Int? = null,
): CareerEndKey? {
    if (saved == null || expected == null || !careerEndKeysMatchIdentity(saved, expected)) return null
    if (expectedCreditedRun != null && (saved.credited || saved.creditedRun != null) && saved.creditedRun != expectedCreditedRun) return null
    return clearCareerEndKeyCredit(saved)
}

/**
 * Upgrade bridge: a legacy 4-field [CareerEndKey] (written before `credited` was persisted) paired
 * with a saved `PHASE_LAUNCHING` resume record represents a career whose run was already counted on
 * the prior build (`savedCurrentRun`). Promotes it to credited so installing over a saved
 * `PHASE_LAUNCHING` record never double-credits a leftover end screen, while modern keys whose
 * credit was explicitly cleared (`credited=false`, `legacyUnversioned=false`) stay uncredited.
 */
internal fun migrateLegacyCareerEndKeyForLaunchingResume(
    saved: CareerEndKey?,
    savedPhaseWasLaunching: Boolean,
    savedCurrentRun: Int,
): CareerEndKey? {
    if (!savedPhaseWasLaunching || saved == null || !saved.legacyUnversioned || saved.credited) return saved
    return saved.copy(credited = true, creditedRun = savedCurrentRun.coerceAtLeast(0), legacyUnversioned = false)
}

/**
 * Re-scopes an already-credited [CareerEndKey] from an earlier queue session to `creditedRun = 0`
 * when a fresh, non-resumed queue begins. A later kill or bot stop inside run 1's duplicate
 * resolver then resumes with `0 < 1` instead of comparing the prior session's run number against
 * this session's run 1, while same-session keys keep their own `creditedRun = i`.
 */
internal fun rebaseCreditedKeyForFreshSession(saved: CareerEndKey?, resumedQueue: Boolean): CareerEndKey? {
    if (resumedQueue || saved == null || !saved.credited || saved.creditedRun == 0) return saved
    return saved.copy(creditedRun = 0)
}

/**
 * True when [saved] was already credited to an earlier run (or a prior session when starting a
 * fresh, non-resumed queue). Persisted directly on `queueState.careerEndKey` instead of inferred
 * from the saved queue phase so loop-top `PHASE_CAREER(i)` writes, mid-resolver Stops, process
 * deaths, finalize failures, and fresh queues on a leftover end screen all detect the duplicate,
 * while a `CAREER_NOT_FINISHED` resume (credit cleared) or a kill before `PHASE_LAUNCHING(i)` save
 * (`creditedRun == currentRun`) still credits the career once to its own run.
 */
internal fun careerEndKeyAlreadyCredited(
    saved: CareerEndKey?,
    currentRun: Int,
    resumedQueue: Boolean,
): Boolean {
    if (saved == null || !saved.credited) return false
    if (!resumedQueue) return true
    val creditedRun = saved.creditedRun ?: return true
    return creditedRun < currentRun
}

/** -1 (unknown) until a turn-start read succeeded: before that the trainee still holds its starting 120 or a copied skill-list value. */
internal fun reportedSkillPoints(skillPoints: Int, skillPointsReads: Int): Int = if (skillPointsReads > 0) skillPoints else -1

/** Null for a missing or damaged row, which reads as nothing recorded. */
internal fun parseCareerEndKey(raw: String?): CareerEndKey? {
    if (raw.isNullOrBlank()) return null
    return try {
        val json = JSONObject(raw)
        val hasCreditedField = json.has("credited")
        val credited = json.optBoolean("credited", false)
        val creditedRun = if (json.has("creditedRun") && !json.isNull("creditedRun")) json.optInt("creditedRun") else null
        CareerEndKey(
            trainee = json.getString("trainee"),
            scenario = json.getString("scenario"),
            fans = json.getInt("fans"),
            atMs = json.getLong("atMs"),
            credited = credited,
            creditedRun = creditedRun,
            legacyUnversioned = !hasCreditedField,
        )
    } catch (_: Exception) {
        null
    }
}

/**
 * Career-outcome label for the `[CAREER_END]` ledger, from the task result code and whether the bot confirmed a force-end.
 * - `INCOMPLETE`: a user stop or bot failure; never a force-end, so branch on the result code first.
 * - `FORCE_END`: observed at its source: a lost mandatory race the game will not let us retry past, or the career-end
 *   screen reached before the Finale season ([endedBeforeFinale]).
 * - `COMPLETED`: reached the career-end screen with no confirmed force-end; a true win, or a career whose last turn
 *   was never read.
 */
internal fun classifyCareerOutcome(resultCode: TaskResultCode, careerForceEnded: Boolean): String =
    when {
        resultCode != TaskResultCode.TASK_RESULT_COMPLETE -> "INCOMPLETE"
        careerForceEnded -> "FORCE_END"
        else -> "COMPLETED"
    }

/**
 * Every scenario's full arc runs through the Finale season (turns 73-75); the game ends a career before it only on a
 * missed goal. The turn must be one read off the screen: an unread turn proves nothing.
 */
internal fun endedBeforeFinale(resultCode: TaskResultCode, lastObservedTurn: Int?): Boolean =
    resultCode == TaskResultCode.TASK_RESULT_COMPLETE && lastObservedTurn != null && lastObservedTurn <= 72

/**
 * Splits the `COMPLETED` ambiguity: `finaleWins >= finaleRaces > 0` is `WIN`, `finaleWins < finaleRaces` is
 * `FINALE_LOST`, and no observed finale stays `COMPLETED`, because only URA-style finales tag `RaceGrade.FINALE` and a
 * Unity Cup / Trackblazer completion must never be mislabeled. Other outcomes pass through.
 */
internal fun classifyCareerQuality(outcome: String, finaleRaces: Int, finaleWins: Int): String =
    when {
        outcome != "COMPLETED" -> outcome
        finaleRaces == 0 -> outcome
        finaleWins >= finaleRaces -> "WIN"
        else -> "FINALE_LOST"
    }

/**
 * Stable short fingerprint of the config arm a career ran under: any change to an enumerated tunable or the app version
 * starts a new arm. Sorted by key so map iteration order never splits an arm.
 */
internal fun outcomeConfigFingerprint(appVersion: String, cfg: Map<String, String>): String {
    val canonical = cfg.entries.sortedBy { it.key }.joinToString(";") { "${it.key}=${it.value}" } + ";app=$appVersion"
    return shortSha1(canonical)
}

/** First 10 hex chars of the SHA-1 of [text]; also used to digest racing-plan content. */
internal fun shortSha1(text: String): String {
    val digest = java.security.MessageDigest.getInstance("SHA-1").digest(text.toByteArray(Charsets.UTF_8))
    return digest.joinToString("") { "%02x".format(it) }.take(10)
}

/** [reopen] opens the Details dialog once more only when [read] left stats unaccepted; stats still unaccepted are reported last-known, not fresh. */
internal fun readCareerEndStats(read: () -> Set<StatName>, reopen: (Set<StatName>) -> Boolean): Set<StatName> {
    val first = read()
    if (first.isEmpty() || !reopen(first)) return first
    return read()
}

internal val CAREER_END_STAT_KEYS: Map<StatName, String> =
    mapOf(StatName.SPEED to "spd", StatName.STAMINA to "sta", StatName.POWER to "pwr", StatName.GUTS to "grt", StatName.WIT to "wit")

/** A stat reported as unread (-1) is not last-known. */
internal fun lastKnownLedgerKeys(notAccepted: Set<StatName>, reportedUnread: Set<StatName>): List<String> =
    StatName.entries.filter { it in notAccepted && it !in reportedUnread }.map { CAREER_END_STAT_KEYS.getValue(it) }

/** GC careers ended at 1.62x to 2.34x their last in-career count, while one inserted digit gives at least 5.5x. */
private const val CAREER_END_FAN_FALLBACK_MAX_RATIO = 5L

/** Lookalikes inside a group: ML Kit has read 0 as O and 1 as ]; o is O's lowercase form. */
private val CAREER_END_FAN_LOOKALIKES = mapOf('O' to '0', 'o' to '0', ']' to '1')
private const val FAN_DIGIT = """[\dOo\]]"""
private val CAREER_END_FANS_GROUPED = Regex("""\d{1,3}(?:(?:\s*[,.]\s*$FAN_DIGIT ?$FAN_DIGIT ?$FAN_DIGIT)+(?:\s*[,.-])?)?""")

/**
 * The result screen groups the fan total in threes ("225,250"), so a read that broke the grouping lost or misread a character ("225,25" would
 * strip to 22525). After a separator each group still pins its three digits, so a lookalike there is that digit, one space is a split glyph
 * ("265,17 1"), and one mark after the last group is a stray mark ("295,418,"; petals fall across this screen). A total below the in-career
 * count [heldFans] cannot be the final one. A space-grouped or plain digit run lost its separator, and a lost separator can hide an inserted
 * digit ("2251250"), so it counts only between a real [heldFans] (not the default 1 or unknown) and [CAREER_END_FAN_FALLBACK_MAX_RATIO]
 * times it. Anything else gives null. toIntOrNull: an overlong read must not throw, which would end the run.
 */
internal fun parseCareerEndFans(raw: String, heldFans: Int): Int? {
    val text = raw.trim().removePrefix("+").trim()
    if (CAREER_END_FANS_GROUPED.matches(text)) {
        return text.map { CAREER_END_FAN_LOOKALIKES[it] ?: it }.filter { it.isDigit() }.joinToString("").toIntOrNull()?.takeIf { it >= heldFans }
    }
    val value = text.filter { it.isDigit() }.toIntOrNull() ?: return null
    if (!Regex("""\d+|\d{1,3}(\s+\d{3})+""").matches(text)) return null
    return value.takeIf { heldFans > 1 && it >= heldFans && it.toLong() < CAREER_END_FAN_FALLBACK_MAX_RATIO * heldFans }
}
