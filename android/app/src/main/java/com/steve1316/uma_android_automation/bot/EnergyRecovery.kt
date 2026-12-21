package com.steve1316.uma_android_automation.bot

import com.steve1316.uma_android_automation.types.Mood

/**
 * Counts consecutive energy recoveries that did not prove the turn moved. A later date, a proven move or an executed training starts the count again,
 * because the date alone cannot: it reads the same across real turns where the game shows no date (Grand Concert pre-debut) or its read falls back.
 */
internal class UnmovedEnergyRecoveries {
    private var day = -1
    private var unmoved = 0
    private var unconfirmed = 0

    fun on(day: Int): Int = if (isLaterTurn(day)) 0 else unmoved + unconfirmed

    /** The same rule [confirmTurnMoved] uses, so a stationary screen whose read flips to a fallback date and back cannot reset the bound. */
    private fun isLaterTurn(day: Int): Boolean = day > this.day && day !in DATE_READ_FALLBACK_DAYS

    /** [provenUnmoved] is true when the main screen showed no change, false when the screen never settled. */
    fun record(
        day: Int,
        provenUnmoved: Boolean,
    ): Int {
        if (isLaterTurn(day)) {
            this.day = day
            clear()
        }
        if (provenUnmoved) unmoved++ else unconfirmed++
        return unmoved + unconfirmed
    }

    fun clear() {
        unmoved = 0
        unconfirmed = 0
    }

    fun limitReached(): Boolean = unmoved >= MAX_UNMOVED_ENERGY_RECOVERIES || unmoved + unconfirmed >= MAX_UNCONFIRMED_ENERGY_RECOVERIES
}

/** The second proven-unmoved recovery in a row already skipped the outing, so a third would only repeat the same Rest. */
internal const val MAX_UNMOVED_ENERGY_RECOVERIES = 2

/** A Rest dialog the OK tap missed costs one unconfirmed try before the dialog handler finishes the Rest and the date changes, so allow one more. */
internal const val MAX_UNCONFIRMED_ENERGY_RECOVERIES = 3

/**
 * One low-energy recovery: the support-card outing (only while no recovery in a row has failed), then Rest. Nothing else re-checks energy on an
 * unchanged turn, so training is picked again and a recovery that did not move the turn would repeat forever; the bound needs proof of a move.
 *
 * @param tryOuting True when an outing started.
 * @param rest True when a Rest button was tapped.
 * @param raceDay True when the screen shows a race day, whose missing Rest button is not a failed recovery: the race goes first.
 * @param turnMoved See [confirmTurnMoved].
 * @param reopenFrozenGame Asked once the bound is reached, before [stop]: true when the screen was a frozen game and it was reopened. A frozen game
 *   that still shows the Main screen drops every Rest the same way, so its bound is a freeze, not a Rest the player must make.
 * @return True only when the turn was confirmed to move. An unconfirmed recovery returns false so
 *   callers do not arm turn bookkeeping for a stuck confirmation dialog or dropped tap, while still counting toward the unconfirmed bound.
 */
internal fun recoverEnergyAndConfirmTurn(
    day: Int,
    unmoved: UnmovedEnergyRecoveries,
    tryOuting: () -> Boolean,
    rest: () -> Boolean,
    raceDay: () -> Boolean,
    turnMoved: () -> Boolean?,
    warn: (String) -> Unit,
    reopenFrozenGame: () -> Boolean,
    stop: (String) -> Nothing,
): Boolean {
    /** True when the bound was reached on a frozen game that was reopened; the turn did not move. */
    fun recordUnmoved(provenUnmoved: Boolean): Boolean {
        val tries = unmoved.record(day, provenUnmoved)
        if (!unmoved.limitReached()) return false
        if (reopenFrozenGame()) {
            unmoved.clear()
            return true
        }
        stop("Energy recovery did not move turn $day after $tries tries, so the run stopped instead of looping. Rest once in the game, then press Start.")
    }

    val outingAllowed = unmoved.on(day) == 0
    val tapped = (outingAllowed && tryOuting()) || rest()
    if (!tapped && raceDay()) {
        // Counted like an unconfirmed try, so a ribbon the turn-start read keeps missing cannot send the bot back here forever.
        if (recordUnmoved(provenUnmoved = false)) return false
        warn("No Rest button on race day $day. The race goes first.")
        return false
    }
    // Look even without a Rest tap: an outing that read as not started can still have started, and its event scene is what hid the Rest button.
    val moved = turnMoved()
    if (moved == true) {
        unmoved.clear()
        return true
    }

    if (recordUnmoved(provenUnmoved = moved == false)) return false
    val what = if (moved == false) "left turn $day unchanged" else "on turn $day could not be confirmed (a dialog, a transition or an unreadable screen)"
    warn("Energy recovery $what. The next try goes straight to Rest.")
    return false
}

/** Bounded retry cap per dialog layer when backing out of Choose Recreation Partner -> Recreation. */
internal const val MAX_PARTNER_DIALOG_CANCEL_ATTEMPTS = 3

/**
 * Dismisses the Choose Recreation Partner dialog and, if the outer Recreation popup stays open
 * underneath it (trainee row still visible), taps Cancel until that outer popup also closes (up to
 * [maxAttemptsPerLayer] per layer) so the caller returns to the Main screen instead of missing
 * Rest and letting DialogHandler run a trainee outing.
 *
 * @return Always false ("did not start an outing").
 */
internal fun dismissPartnerDialog(
    clickCancel: () -> Boolean,
    waitAfterCancel: () -> Unit,
    isOuterRecreationOpen: () -> Boolean,
    isPartnerPickerOpen: () -> Boolean = { false },
    maxAttemptsPerLayer: Int = MAX_PARTNER_DIALOG_CANCEL_ATTEMPTS,
): Boolean {
    cancelPartnerDialogConfirmed(
        clickCancel = clickCancel,
        waitAfterCancel = waitAfterCancel,
        isOuterRecreationOpen = isOuterRecreationOpen,
        isPartnerPickerOpen = isPartnerPickerOpen,
        maxAttemptsPerLayer = maxAttemptsPerLayer,
    )
    return false
}

/**
 * Dismisses the Choose Recreation Partner dialog and any outer Recreation popup underneath it,
 * returning true only when at least one Cancel click succeeded and neither layer remains open.
 */
internal fun cancelPartnerDialogConfirmed(
    clickCancel: () -> Boolean,
    waitAfterCancel: () -> Unit,
    isOuterRecreationOpen: () -> Boolean,
    isPartnerPickerOpen: () -> Boolean = { false },
    maxAttemptsPerLayer: Int = MAX_PARTNER_DIALOG_CANCEL_ATTEMPTS,
): Boolean {
    var anyCancelClicked = false
    var firstLayerAttempts = 0
    while (firstLayerAttempts < maxAttemptsPerLayer) {
        val clicked = clickCancel()
        if (clicked) anyCancelClicked = true
        waitAfterCancel()
        firstLayerAttempts++
        if (clicked && !isPartnerPickerOpen()) break
    }
    var outerLayerAttempts = 0
    while (outerLayerAttempts < maxAttemptsPerLayer && isOuterRecreationOpen()) {
        if (clickCancel()) anyCancelClicked = true
        waitAfterCancel()
        outerLayerAttempts++
    }
    return anyCancelClicked && !isPartnerPickerOpen() && !isOuterRecreationOpen()
}

/** True when the Group Support Card partner dialog reports all outings in the chain already completed (e.g. 5/5). */
internal fun isGroupDateChainComplete(
    completed: Int,
    total: Int,
): Boolean = total > 0 && completed >= total

/** Polls after tapping a Pal row's Event Progress pill so a modal still fading into the outing scene is not mistaken for an unselectable completed row. */
internal const val EVENT_PROGRESS_CLOSE_POLLS = 4

/**
 * Waits up to [maxPolls] checks for the Recreation modal to leave the screen after tapping an
 * Event Progress row. Returns true as soon as [isPopupStillOpen] reads false, and false only when
 * the modal stays visible across every check (a completed unselectable Pal row).
 */
internal fun awaitEventProgressPopupClosed(
    isPopupStillOpen: () -> Boolean,
    waitSettle: () -> Unit,
    maxPolls: Int = EVENT_PROGRESS_CLOSE_POLLS,
): Boolean {
    require(maxPolls >= 1) { "maxPolls must be >= 1" }
    repeat(maxPolls) { index ->
        if (index > 0) waitSettle()
        if (!isPopupStillOpen()) return true
    }
    return false
}

/**
 * Whether an outing really started, so energy must not judge the recovery: the handler said so, or, after a back-out, the main screen did not come
 * back (its event is on screen). A declined outing (already completed, the held final outing, a partner back-out, a budget gate) leaves the main
 * screen, and the Rest that follows keeps its energy proof.
 */
internal fun outingStarted(
    handlerStarted: Boolean,
    mainScreenBack: () -> Boolean,
): Boolean = handlerStarted || !mainScreenBack()

/**
 * One look at the screen after a recovery tap. [eventScene] is an event cutscene before its choices, [dialog] a dialog only the main loop can
 * answer. [day], [energy] and [mood] are null off the main screen or when they could not be read.
 */
internal data class TurnScreen(
    val mainScreen: Boolean,
    val trainingEvent: Boolean = false,
    val eventScene: Boolean = false,
    val dialog: Boolean = false,
    val day: Int? = null,
    val energy: Int? = null,
    val mood: Mood? = null,
)

/** A Rest's connection wait and result scene can outlast four reads, so the poll runs longer and stops as soon as the screen settles. */
internal const val TURN_CHECK_MAX_READS = 12

/** Unchanged main-screen reads that settle "unmoved" early, so a dropped tap does not wait out the whole poll. */
internal const val TURN_CHECK_UNCHANGED_READS = 3

/** A failed pre-debut turns-left read gives turn 12 and a failed finale read gives turn 73, so reaching either proves nothing. */
internal val DATE_READ_FALLBACK_DAYS = setOf(12, 73)

/** Rest and Summer Rest add at least 30 energy, so a smaller rise is read noise. */
internal const val ENERGY_RISE_PROOF = 10

/**
 * Whether a recovery tap moved the turn, polling up to [TURN_CHECK_MAX_READS] reads with a wait between them until the screen settles. True only on
 * positive evidence: a training event or event cutscene (only a spent turn opens one), a later date that is not a read fallback, a mood above
 * [moodBefore], or energy risen by [ENERGY_RISE_PROOF] over [energyBefore]. False when the main screen showed energy that had room to rise but did
 * not, at least twice, and nothing proved a move. Null otherwise: a dialog left open, a transition that outlasted the poll, or an energy bar that
 * could not be read or was too full to show a rise. An outing passes a null [energyBefore]: it raises mood, so energy never judges it.
 */
internal fun confirmTurnMoved(
    day: Int,
    energyBefore: Int?,
    moodBefore: Mood?,
    read: () -> TurnScreen,
    wait: () -> Unit,
): Boolean? {
    var unchangedReads = 0
    repeat(TURN_CHECK_MAX_READS) { i ->
        if (i > 0) wait()
        val screen = read()
        if (screen.trainingEvent || screen.eventScene) return true
        // Only the main loop answers a dialog, so a longer poll cannot settle it.
        if (screen.dialog) return null
        if (!screen.mainScreen) {
            // Unchanged reads only count in a row on a settled main screen; a transition between them means the screen was still moving.
            unchangedReads = 0
            return@repeat
        }
        if (screen.day != null && screen.day > day && screen.day !in DATE_READ_FALLBACK_DAYS) return true
        if (screen.mood != null && moodBefore != null && screen.mood > moodBefore) return true
        if (screen.energy != null && energyBefore != null) {
            if (screen.energy >= energyBefore + ENERGY_RISE_PROOF) return true
            // A bar too full to rise by the proof margin cannot show that a Rest landed.
            if (energyBefore + ENERGY_RISE_PROOF <= 100) unchangedReads++
        }
        if (unchangedReads >= TURN_CHECK_UNCHANGED_READS) return false
    }
    return null
}
