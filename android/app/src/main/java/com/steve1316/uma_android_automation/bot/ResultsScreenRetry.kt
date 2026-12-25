package com.steve1316.uma_android_automation.bot

import com.steve1316.uma_android_automation.types.RaceGrade
import org.json.JSONObject

/** How far the one Try Again press on a race's results screen got. Ordered: merging two records keeps the later stage. */
internal enum class ResultsRetry {
    NONE,

    /** Pressed. The Try Again dialog that follows is ours, so closing it fails no goal. */
    PRESSED,

    /** The race restarted. Any later Try Again dialog is the game's own, shown for a failed goal. */
    REPLAYING,
}

internal enum class ResultsScreenStep { LOOK_AGAIN, PRESS_TRY_AGAIN, LEAVE }

private val RETRIED_GRADES = setOf(RaceGrade.G1, RaceGrade.G2, RaceGrade.G3)

internal fun careerRetryBudget(scenario: String): Int = if (scenario == "Trackblazer") 5 else 3

/** Retries kept back for goal races and the finale. */
internal fun ordinaryRetryReserve(scenario: String): Int = if (scenario == "Trackblazer") 2 else 1

/**
 * Whether a scheduled race is a career goal, or null when that cannot be told: the race label covers agenda and goal races alike.
 * [goalRaces] are the trainee's goal races of this turn, null when the trainee or the exact turn is not known.
 */
internal fun scheduledRaceIsGoal(
    scenario: String,
    goalRaces: Set<String>?,
    raceNames: Collection<String>,
): Boolean? =
    when {
        // Trackblazer replaces the character goal races with point goals.
        scenario == "Trackblazer" || goalRaces?.isEmpty() == true -> false
        goalRaces != null && raceNames.isNotEmpty() && goalRaces.containsAll(raceNames) -> true
        else -> null
    }

/** Why a race finished below 1st is not retried as an ordinary race, or null when it may be. */
internal fun ordinaryRetryRefusal(
    goalRace: Boolean?,
    grade: RaceGrade?,
    retriesThisRace: Int,
    maxRetriesPerRace: Int,
    budgetUnconfirmed: Boolean,
    budgetKnown: Boolean,
    budgetLeft: Int,
    reserve: Int,
    alarmClockDeclined: Boolean,
    disableRaceRetries: Boolean,
    enableFreeRaceRetry: Boolean,
): String? =
    when {
        disableRaceRetries && !enableFreeRaceRetry -> "race retries are disabled in the settings"
        goalRace == true -> "it is a career goal or finale race, which is retried only when the game counts it as failed"
        grade !in RETRIED_GRADES -> "only lost G1, G2 and G3 races are retried and this one's grade is ${grade ?: "unknown"}"
        goalRace == null -> "the bot cannot tell whether it is a career goal race"
        budgetUnconfirmed -> "no main screen has confirmed this career's saved retry count yet"
        !budgetKnown -> "the bot does not know how many retries this career has used"
        alarmClockDeclined -> "no Alarm Clock is held and the Alarm Clock policy buys none for this race"
        retriesThisRace >= maxRetriesPerRace -> "this race already used its $maxRetriesPerRace ${if (maxRetriesPerRace == 1) "retry" else "retries"}"
        budgetLeft <= reserve -> "${budgetLeft.coerceAtLeast(0)} of this career's retries are left and $reserve stay for goal races and the finale"
        else -> null
    }

/**
 * One look at the results screen. The game lights Try Again after a loss and greys it after a win. The first look is never acted on:
 * the game's own dialog for a lost goal race may still be opening, and a fade darkens a lit button.
 */
internal fun resultsScreenStep(
    refusal: String?,
    lookedOnce: Boolean,
    tryAgainLit: Boolean,
    wonRace: Boolean,
): ResultsScreenStep =
    when {
        refusal != null || wonRace -> ResultsScreenStep.LEAVE
        !lookedOnce -> ResultsScreenStep.LOOK_AGAIN
        tryAgainLit -> ResultsScreenStep.PRESS_TRY_AGAIN
        else -> ResultsScreenStep.LEAVE
    }

/**
 * Presses Try Again and waits for its dialog, which decides, counts and spends. The stage is saved first, so a stop or kill after the
 * press can neither press again nor take the open dialog for a failed goal.
 *
 * @return True when the results screen gave way; false leaves the race as it is.
 */
internal fun pressResultsTryAgain(
    setStage: (ResultsRetry) -> Unit,
    saveProgress: () -> Boolean,
    press: () -> Boolean,
    waitForDialog: () -> Boolean,
): Boolean {
    setStage(ResultsRetry.PRESSED)
    if (!saveProgress()) {
        setStage(ResultsRetry.NONE)
        return false
    }
    return press() && waitForDialog()
}

/**
 * Whether a counted retry may be tapped. Without the race record none is. An unsaved career budget only stops the bot's own ordinary
 * retry: declining the game's own dialog can end the career.
 */
internal fun saveRetryProgress(
    ownRetry: Boolean,
    raceSaved: Boolean,
    saveBudget: () -> Boolean,
): Boolean = raceSaved && (saveBudget() || !ownRetry)

internal data class CareerRetryBudgetRecord(
    val scenario: String,
    val trainee: String,
    val turn: Int?,
    val left: Int,
    val atMs: Long,
)

internal fun encodeCareerRetryBudget(record: CareerRetryBudgetRecord): String =
    JSONObject()
        .put("scenario", record.scenario)
        .put("trainee", record.trainee)
        .put("turn", record.turn ?: JSONObject.NULL)
        .put("left", record.left)
        .put("atMs", record.atMs)
        .toString()

/** The saved budget when it belongs to this scenario and trainee and is at most [maxAgeMs] old; null when damaged or another career's. */
internal fun matchingCareerRetryBudget(
    raw: String?,
    scenario: String,
    trainee: String,
    nowMs: Long,
    maxAgeMs: Long,
): CareerRetryBudgetRecord? {
    if (raw.isNullOrBlank()) return null
    return try {
        val json = JSONObject(raw)
        val record =
            CareerRetryBudgetRecord(
                scenario = json.getString("scenario"),
                trainee = json.optString("trainee", ""),
                turn = if (json.isNull("turn")) null else json.getInt("turn"),
                left = json.getInt("left"),
                atMs = json.getLong("atMs"),
            )
        record.takeIf {
            it.scenario == scenario &&
                it.left in 0..careerRetryBudget(scenario) &&
                (it.trainee.isEmpty() || trainee.isEmpty() || it.trainee == trainee) &&
                nowMs - it.atMs in 0..maxAgeMs
        }
    } catch (_: Exception) {
        null
    }
}

/** The career's race retries, saved so that a restart keeps what goal races are owed. Every save belongs to one career. */
internal class CareerRetryBudget(
    private val scenario: String,
    private val trainee: () -> String,
    private val load: () -> String?,
    private val store: (String) -> Boolean,
    private val maxAgeMs: Long,
    private val nowMs: () -> Long = System::currentTimeMillis,
) {
    var left: Int = careerRetryBudget(scenario)

    /** False while nothing proves how many retries this career has used: goal races then start at the full count, ordinary races get none. */
    var known: Boolean = false
        private set

    private var turn: Int? = null
    private var savedTrainee: String = ""

    /**
     * The saved budget from a restore until the first main screen proves or refutes that it is this career's. Meanwhile [left] counts
     * down from the full budget, so that another career's count never costs a goal race its retry.
     */
    private var restored: CareerRetryBudgetRecord? = null
    val unconfirmed: Boolean get() = restored != null

    /** A new career has all its retries, whatever is saved. */
    fun start() {
        left = careerRetryBudget(scenario)
        known = true
        restored = null
        turn = null
        savedTrainee = ""
        save()
    }

    /** Finds the saved budget of a resumed career, which counts from the next main screen on; false when none can be this career's. */
    fun restore(): Boolean {
        left = careerRetryBudget(scenario)
        known = false
        restored = matchingCareerRetryBudget(load(), scenario, trainee(), nowMs(), maxAgeMs)
        if (!unconfirmed) store("")
        return unconfirmed
    }

    /** Called on every main screen whose turn was read exactly. Before the debut no race can have used a retry. */
    fun onTurn(exactTurn: Int) {
        val name = trainee()
        val saved = restored
        restored = null
        when {
            exactTurn < DEBUT_TURN && !known -> start()
            saved == null || left < 0 -> Unit
            exactTurn < (saved.turn ?: 0) || (name.isNotEmpty() && saved.trainee.isNotEmpty() && name != saved.trainee) -> {
                left = left.coerceAtMost(careerRetryBudget(scenario))
                store("")
            }
            else -> {
                left = leftOf(saved)
                savedTrainee = saved.trainee
                known = true
            }
        }
        turn = exactTurn
        save()
    }

    /** False when the budget could not be saved. A negative count only stops this process's retries, so it leaves nothing saved. */
    fun save(): Boolean {
        val saved = restored
        if (!known && saved == null) return true
        if (left < 0) return store("")
        if (saved != null) return store(encodeCareerRetryBudget(saved.copy(left = leftOf(saved))))
        savedTrainee = trainee().ifEmpty { savedTrainee }
        return store(encodeCareerRetryBudget(CareerRetryBudgetRecord(scenario, savedTrainee, turn, left, nowMs())))
    }

    /** The saved count less what was spent since the restore. */
    private fun leftOf(saved: CareerRetryBudgetRecord): Int = (saved.left + left - careerRetryBudget(scenario)).coerceIn(0, careerRetryBudget(scenario))

    private companion object {
        const val DEBUT_TURN = 12
    }
}
