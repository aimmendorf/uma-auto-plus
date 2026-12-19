package com.steve1316.uma_android_automation.bot

import com.steve1316.uma_android_automation.types.GameDate

/**
 * Songs bought per concert cycle and the turn a Lessons visit is on. The visit hook runs before the turn's date read, so after a step
 * that moved the turn the date still shows the previous one; a performed concert ends its cycle whatever the date shows.
 */
internal class GrandConcertCycle(
    private val onStepMoved: (() -> Unit)? = null,
) {
    /** A floor on the cycle's new songs (blind to free or pre-attach songs). */
    var songsThisCycle = 0
        private set

    /** The last concert performed, or proven past by a date read. */
    var lastConcertTurn = 0
        private set

    /** The turn a turn-moving step started on, until the next date read shows where the turn is. */
    private var advancedFromTurn: Int? = null

    /** Nesting depth of [trackStep] so nested advancing steps fire [onStepMoved] at most once per turn. */
    @PublishedApi
    internal var trackStepDepth: Int = 0

    @PublishedApi
    internal var stepMovedInOutermostCall: Boolean = false

    /** Depth of authoritative outer [trackStep] calls whose return value supersedes nested inner steps. */
    @PublishedApi
    internal var suppressNestedAdvances: Int = 0

    /** A step that started on an unread date is ignored for cycle estimation, while still notifying [onStepMoved]. */
    fun noteTurnAdvanced(fromTurn: Int) {
        if (suppressNestedAdvances > 0) return
        if (fromTurn > 1) advancedFromTurn = maxOf(advancedFromTurn ?: 0, fromTurn)
        if (trackStepDepth > 0) {
            stepMovedInOutermostCall = true
        } else {
            onStepMoved?.invoke()
        }
    }

    @PublishedApi
    internal fun enterTrackStep(authoritative: Boolean = false) {
        if (trackStepDepth == 0) stepMovedInOutermostCall = false
        trackStepDepth++
        if (authoritative) suppressNestedAdvances++
    }

    @PublishedApi
    internal fun releaseAuthoritativeSuppression() {
        suppressNestedAdvances = (suppressNestedAdvances - 1).coerceAtLeast(0)
    }

    @PublishedApi
    internal fun exitTrackStep(releaseSuppression: Boolean = false) {
        if (releaseSuppression) suppressNestedAdvances = (suppressNestedAdvances - 1).coerceAtLeast(0)
        trackStepDepth = (trackStepDepth - 1).coerceAtLeast(0)
        if (trackStepDepth == 0 && stepMovedInOutermostCall) {
            stepMovedInOutermostCall = false
            onStepMoved?.invoke()
        }
    }

    /**
     * Runs [step] and marks the turn when [moved] reads its result as a move. The start is this cycle's estimate, not the raw date: a race
     * day on the prep screen runs with no date read since the previous move.
     * When [authoritative] is true, nested [trackStep] calls inside [step] do not mark an advance on their own: only the outer [moved]
     * result decides whether the turn moved (so an unconfirmed outing inside recoverEnergy cannot advance pre-debut or cycle state).
     */
    inline fun <T> trackStep(
        dateDay: Int,
        moved: (T) -> Boolean,
        authoritative: Boolean = false,
        step: () -> T,
    ): T {
        val fromTurn = visitTurn(dateDay)
        enterTrackStep(authoritative)
        var releasedSuppression = false
        try {
            val result = step()
            if (authoritative) {
                releaseAuthoritativeSuppression()
                releasedSuppression = true
            }
            if (moved(result)) noteTurnAdvanced(fromTurn)
            return result
        } finally {
            exitTrackStep(authoritative && !releasedSuppression)
        }
    }

    fun noteDateRead() {
        advancedFromTurn = null
    }

    /** True when a turn-moving step ran since the last successful date read. */
    fun hasPendingAdvance(): Boolean = advancedFromTurn != null

    /**
     * Called after [noteDateRead]. A no-buy mark past the turn the next hook computes came from a visit labelled one turn ahead (a step
     * reported a move it did not make); left there it would skip the real next turn's visit. Compared with [visitTurn], not the raw date:
     * a failed read on the first turn after a concert leaves the pending day, and the mark must stay on the concert floor.
     */
    fun noBuyMarkAfterDateRead(mark: Int, dateDay: Int): Int = minOf(mark, visitTurn(dateDay))

    fun noteSongBought() {
        songsThisCycle++
    }

    /** [dateDay] at or below 1 is an unread date and stays unread. */
    fun visitTurn(dateDay: Int): Int = if (dateDay <= 1) dateDay else maxOf(dateDay, (advancedFromTurn ?: 0) + 1, lastConcertTurn + 1)

    /**
     * Starts the next cycle once the escort has finished a concert. The pending screen still shows the concert turn or the one
     * before it; an unread [dateDay] means the next concert after the last one. Returns the concert turn when the counter reset.
     */
    fun noteConcertPerformed(dateDay: Int?): Int? {
        val turn =
            (if (dateDay != null && dateDay > 1) CONCERT_TURNS.firstOrNull { it >= dateDay } else null)
                ?: CONCERT_TURNS.firstOrNull { it > lastConcertTurn }
                ?: return null
        return startCycleAfter(turn)
    }

    /** A date read past a concert proves it was performed, for an escort that did not see it finish. Never fed an inferred turn. */
    fun syncToDate(dateDay: Int): Int? {
        if (dateDay <= 1) return null
        // Strictly before: the concert turn still belongs to the ending cycle; with <= the counter reset early.
        return startCycleAfter(CONCERT_TURNS.lastOrNull { it < dateDay } ?: return null)
    }

    private fun startCycleAfter(concertTurn: Int): Int? {
        if (concertTurn <= lastConcertTurn) return null
        lastConcertTurn = concertTurn
        songsThisCycle = 0
        return concertTurn
    }

    companion object {
        private val CONCERT_TURNS = GrandConcertScenario.CONCERT_TURNS.value

        /** The concert turn's visit runs before its concert, so it counts as 0. */
        fun turnsUntilConcert(turn: Int): Int? = CONCERT_TURNS.firstOrNull { it >= turn }?.let { it - turn }
    }
}

/**
 * Tracks pre-debut turns in Grand Concert, where the HUD shows "Pre-Debut" with no remaining-turn counter so OCR falls back
 * to inferred day 12 (`lastUpdateDayExact = false`).
 *
 * On a freshly launched career ([freshCareer] = true), advances an internal turn (1..12) by the exact count of advancing
 * steps since the last successful read, remapping before [GameDate.applyParsedDay] writes [GameDate.day] so `DATE_CHANGE`
 * never bounces through fallback day 12. On a resumed career ([freshCareer] = false), keeps [GameDate.day] at fallback 12
 * so unanchored turns never fabricate day-1..N telemetry or trip Stop at Date, while still returning `changed = true` once
 * per advancing step so turn-start stat refreshes run every turn. In both modes `lastUpdateDayExact` stays `false` until an
 * exact date is read (Debut race day or Turn 13).
 */
internal class GrandConcertPreDebutTracker(
    private val isFreshCareer: () -> Boolean = { true },
) {
    constructor(freshCareer: Boolean) : this({ freshCareer })

    var active: Boolean = false
        private set

    var internalTurn: Int = 1
        private set

    private var pendingAdvances: Int = 0
    private var lastReadWasPreDebut: Boolean = false
    private var lastReadConsumedAdvance: Boolean = false
    private var activeFreshCareer: Boolean = false
    private var anchoredTurn: Int? = null
    private var leftPreDebut: Boolean = false

    fun noteStepAdvanced() {
        pendingAdvances++
    }

    /** True while tracking a freshly launched pre-debut career from Turn 1, where internal turns are reliable for Stop at Date. */
    fun isFreshTrackedTurn(): Boolean = active && activeFreshCareer

    /**
     * Resolves an OCR-parsed day before [GameDate.applyParsedDay] mutates `date.day` or notes `DATE_CHANGE`.
     * Only invoked on successful OCR parses; failed reads leave [active] and [pendingAdvances] intact.
     */
    fun resolveParsedDay(parsedDay: Int, exact: Boolean): Int {
        lastReadWasPreDebut = false
        lastReadConsumedAdvance = false
        if (exact || parsedDay != PRE_DEBUT_FALLBACK_DAY) {
            active = false
            pendingAdvances = 0
            if (exact && parsedDay in 1..PRE_DEBUT_FALLBACK_DAY) {
                internalTurn = parsedDay
                anchoredTurn = parsedDay
                leftPreDebut = false
            } else if (parsedDay > PRE_DEBUT_FALLBACK_DAY) {
                anchoredTurn = null
                leftPreDebut = true
            }
            return parsedDay
        }
        lastReadWasPreDebut = true
        if (!active) {
            active = true
            val anchor = anchoredTurn
            if (anchor != null) {
                activeFreshCareer = true
                internalTurn = (anchor + pendingAdvances).coerceAtMost(PRE_DEBUT_FALLBACK_DAY)
                anchoredTurn = internalTurn
                lastReadConsumedAdvance = pendingAdvances > 0
                pendingAdvances = 0
            } else {
                activeFreshCareer = !leftPreDebut && isFreshCareer()
                internalTurn = if (activeFreshCareer) (1 + pendingAdvances).coerceAtMost(PRE_DEBUT_FALLBACK_DAY) else PRE_DEBUT_FALLBACK_DAY
                pendingAdvances = 0
                lastReadConsumedAdvance = true
            }
        } else if (pendingAdvances > 0) {
            internalTurn = (internalTurn + pendingAdvances).coerceAtMost(PRE_DEBUT_FALLBACK_DAY)
            if (anchoredTurn != null) anchoredTurn = internalTurn
            pendingAdvances = 0
            lastReadConsumedAdvance = true
        }
        return if (activeFreshCareer) internalTurn else PRE_DEBUT_FALLBACK_DAY
    }

    /**
     * Reconciles the date-changed signal after `super.updateDate` (which already called [resolveParsedDay] on success).
     * Failed reads preserve both [active] and [pendingAdvances] so subsequent turns do not lose advances.
     */
    fun onDateRead(
        date: GameDate,
        prevDay: Int,
        prevObserved: Boolean,
        superChanged: Boolean,
    ): Boolean {
        if (!date.lastUpdateSucceeded) return false
        if (!lastReadWasPreDebut) return superChanged
        return if (activeFreshCareer) {
            !prevObserved || date.day != prevDay || lastReadConsumedAdvance
        } else {
            !prevObserved || lastReadConsumedAdvance
        }
    }

    companion object {
        private const val PRE_DEBUT_FALLBACK_DAY = 12
    }
}
