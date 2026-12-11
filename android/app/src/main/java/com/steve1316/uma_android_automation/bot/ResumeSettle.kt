package com.steve1316.uma_android_automation.bot

/**
 * What a run start can leave behind when a stop or restart interrupted a career mid-decision. The campaign's dialog handler confirms
 * these dialogs because it opened them itself; at a run start that decision is gone, so they are cancelled or backed out of instead.
 *
 * @property grandConcertDialog A Grand Concert lesson confirmation (Learn or Schedule), seen by its technique or song pill.
 */
internal data class ResumeScreen(
    val dialogTitle: String? = null,
    val grandConcertDialog: Boolean = false,
    val grandConcertLessonList: Boolean = false,
    val raceList: Boolean = false,
    val cancel: Boolean = false,
    val back: Boolean = false,
    val learn: Boolean = false,
    val allowAlarmClockPurchase: Boolean = false,
)

/** The only presses a run start may make here: neither commits anything. */
internal enum class ResumeSettleAction(val button: String) {
    CANCEL("Cancel"),
    BACK("Back"),
}

internal data class ResumeSettleStep(val action: ResumeSettleAction, val screen: String)

/** Confirmations whose OK spends the turn, enters a race or uses items, plus partner selection above Recreation. */
internal val TURN_COMMIT_DIALOG_TITLES: Set<String> =
    setOf("Rest", "Rest & Recreation", "Recreation", "Choose Recreation Partner", "Infirmary", "Race Details", "Confirm Use")

internal fun resumeSettleStep(screen: ResumeScreen): ResumeSettleStep? =
    when {
        screen.dialogTitle in TURN_COMMIT_DIALOG_TITLES && screen.cancel -> ResumeSettleStep(ResumeSettleAction.CANCEL, "the ${screen.dialogTitle} confirmation")
        screen.dialogTitle == "Purchase Alarm Clock" && !screen.allowAlarmClockPurchase && screen.cancel ->
            ResumeSettleStep(ResumeSettleAction.CANCEL, "the Purchase Alarm Clock confirmation")
        // Four dialogs share this title; only the skill Learn one carries Learn (a Grand Concert lesson confirmation resolves to it too).
        screen.dialogTitle == "Confirmation" && screen.learn && screen.cancel -> ResumeSettleStep(ResumeSettleAction.CANCEL, "a Learn confirmation")
        // The game's Options dialog can show a green section header bar where the lesson pill sits.
        screen.grandConcertDialog && screen.cancel && screen.dialogTitle != "Options" -> ResumeSettleStep(ResumeSettleAction.CANCEL, "a Grand Concert lesson confirmation")
        screen.raceList && screen.back -> ResumeSettleStep(ResumeSettleAction.BACK, "the Race List")
        screen.grandConcertLessonList && screen.back -> ResumeSettleStep(ResumeSettleAction.BACK, "the Grand Concert lesson list")
        else -> null
    }

internal const val MAX_RESUME_SETTLE_ACTIONS = 3

/**
 * Pure gate for an unobstructed in-career training menu. A translucent modal dialog scrim over the
 * Main screen can leave Training and Rest visible underneath, so an open dialog banner must keep
 * [settleResumedCareer] from breaking early while a turn-committing dialog is still on screen.
 */
internal fun isUnobstructedTrainingMenu(
    dialogVisible: Boolean,
    trainingVisible: () -> Boolean,
    restVisible: () -> Boolean,
    raceDayRibbonVisible: () -> Boolean,
): Boolean = !dialogVisible && (trainingVisible() || restVisible() || raceDayRibbonVisible())

/**
 * True when a turn-committing confirmation or cancelable startup dialog is still visible after
 * [settleResumedCareer] returns (either because repeated Cancel presses failed to dismiss it or
 * because Cancel failed template detection). Handing such a frame to navigation or the campaign
 * loop would let [DialogHandler] press OK and spend the turn or enter the race.
 */
internal fun hasUnsettledResumeCommitDialog(screen: ResumeScreen): Boolean =
    resumeSettleStep(screen)?.action == ResumeSettleAction.CANCEL ||
        screen.dialogTitle in TURN_COMMIT_DIALOG_TITLES ||
        (screen.dialogTitle == "Purchase Alarm Clock" && !screen.allowAlarmClockPurchase) ||
        (screen.dialogTitle == "Confirmation" && screen.learn) ||
        (screen.grandConcertDialog && screen.dialogTitle != "Options")

internal fun settleResumedCareer(readScreen: () -> ResumeScreen, press: (ResumeSettleStep) -> Boolean, settle: () -> Unit, onTrainingMenu: () -> Boolean): Int {
    var presses = 0
    while (presses < MAX_RESUME_SETTLE_ACTIONS) {
        val step = resumeSettleStep(readScreen()) ?: break
        if (!press(step)) break
        presses++
        settle()
        if (onTrainingMenu()) break
    }
    return presses
}
