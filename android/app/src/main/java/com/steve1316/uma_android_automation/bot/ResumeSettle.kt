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
    val midCareerSkillList: Boolean = false,
    val cancel: Boolean = false,
    val back: Boolean = false,
    val ok: Boolean = false,
    val learn: Boolean = false,
    val allowAlarmClockPurchase: Boolean = false,
)

/** The only presses a run start may make here: none commits a spend or a turn. */
internal enum class ResumeSettleAction(val button: String) {
    CANCEL("Cancel"),
    BACK("Back"),
    RESET_AND_BACK("Reset then Back"),
    CONFIRM_DISCARD_EXIT("OK"),
}

internal data class ResumeSettleStep(val action: ResumeSettleAction, val screen: String)

/** Confirmations whose OK spends the turn, enters a race or uses items, plus partner selection above Recreation. */
internal val TURN_COMMIT_DIALOG_TITLES: Set<String> =
    setOf("Rest", "Rest & Recreation", "Recreation", "Choose Recreation Partner", "Infirmary", "Race Details", "Confirm Use")

/** Career-only turn-committing dialogs (excludes Race Details, which also appears in Daily Races and Special Events). */
private val CAREER_ONLY_TURN_COMMIT_DIALOG_TITLES: Set<String> =
    TURN_COMMIT_DIALOG_TITLES - "Race Details"

/** Titles a Grand Concert lesson confirmation can read as via [DialogUtils.getTitle] ("Schedule" resolves to "Schedule Race"). */
internal val GRAND_CONCERT_LESSON_DIALOG_TITLES: Set<String> =
    setOf("Confirmation", "Schedule", "Schedule Race")

/** Full-height green dialogs that fool the lesson-pill probe and must never be cancelled as a lesson confirmation. */
private val GRAND_CONCERT_NON_LESSON_TITLES: Set<String> =
    setOf("Options", "Umamusume Details", "Skill Evolution")

internal fun resumeSettleStep(screen: ResumeScreen, afterSkillListBack: Boolean = false): ResumeSettleStep? =
    when {
        screen.dialogTitle in TURN_COMMIT_DIALOG_TITLES && screen.cancel -> ResumeSettleStep(ResumeSettleAction.CANCEL, "the ${screen.dialogTitle} confirmation")
        screen.dialogTitle == "Purchase Alarm Clock" && !screen.allowAlarmClockPurchase && screen.cancel ->
            ResumeSettleStep(ResumeSettleAction.CANCEL, "the Purchase Alarm Clock confirmation")
        // Four dialogs share this title; only the skill Learn one carries Learn (a Grand Concert lesson confirmation resolves to it too).
        screen.dialogTitle == "Confirmation" && screen.learn && screen.cancel -> ResumeSettleStep(ResumeSettleAction.CANCEL, "a Learn confirmation")
        // Only after this settle pass just backed out of a verified mid-career Skill List: if Reset missed or left picks selected,
        // Back pops "Confirm" (DialogSkillListConfirmExit) whose OK discards unconfirmed picks and exits without spending anything.
        afterSkillListBack && screen.dialogTitle.equals("Confirm", ignoreCase = true) && screen.ok && screen.cancel ->
            ResumeSettleStep(ResumeSettleAction.CONFIRM_DISCARD_EXIT, "the Skill List exit confirmation")
        // Tall dialogs such as Options and Skill Evolution can show coloured regions where the lesson pill sits.
        screen.grandConcertDialog && screen.cancel && screen.dialogTitle !in GRAND_CONCERT_NON_LESSON_TITLES ->
            ResumeSettleStep(ResumeSettleAction.CANCEL, "a Grand Concert lesson confirmation")
        screen.raceList && screen.back -> ResumeSettleStep(ResumeSettleAction.BACK, "the Race List")
        screen.grandConcertLessonList && screen.back -> ResumeSettleStep(ResumeSettleAction.BACK, "the Grand Concert lesson list")
        screen.midCareerSkillList && screen.back -> ResumeSettleStep(ResumeSettleAction.RESET_AND_BACK, "the mid-career Skill List")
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
 *
 * The Grand Concert lesson probe matches any tall green dialog whose top-right area has chroma
 * >= 60 (such as the Close-only career-end Umamusume Details card), so without Cancel visible it
 * requires a lesson dialog title ("Confirmation", "Schedule", or "Schedule Race").
 */
internal fun hasUnsettledResumeCommitDialog(screen: ResumeScreen): Boolean =
    resumeSettleStep(screen)?.action == ResumeSettleAction.CANCEL ||
        screen.dialogTitle in TURN_COMMIT_DIALOG_TITLES ||
        (screen.dialogTitle == "Purchase Alarm Clock" && !screen.allowAlarmClockPurchase) ||
        (screen.dialogTitle == "Confirmation" && screen.learn) ||
        (screen.dialogTitle.equals("Confirm", ignoreCase = true) && screen.ok && screen.cancel) ||
        (screen.grandConcertDialog && screen.dialogTitle in GRAND_CONCERT_LESSON_DIALOG_TITLES)

/** True when [screen] proves an active in-progress career is already occupying the slot. */
internal fun isMidCareerResumeScreen(screen: ResumeScreen): Boolean =
    screen.midCareerSkillList ||
        screen.raceList ||
        screen.grandConcertLessonList ||
        (screen.grandConcertDialog && screen.dialogTitle in GRAND_CONCERT_LESSON_DIALOG_TITLES) ||
        screen.dialogTitle in CAREER_ONLY_TURN_COMMIT_DIALOG_TITLES ||
        screen.dialogTitle == "Purchase Alarm Clock" ||
        (screen.dialogTitle == "Confirmation" && screen.learn)

internal fun settleResumedCareer(
    readScreen: () -> ResumeScreen,
    press: (ResumeSettleStep) -> Boolean,
    settle: () -> Unit,
    onTrainingMenu: () -> Boolean,
    onMidCareerObserved: () -> Unit = {},
): Int {
    var presses = 0
    var afterSkillListBack = false
    while (presses < MAX_RESUME_SETTLE_ACTIONS) {
        val screen = readScreen()
        if (isMidCareerResumeScreen(screen)) onMidCareerObserved()
        val step = resumeSettleStep(screen, afterSkillListBack = afterSkillListBack) ?: break
        if (!press(step)) break
        afterSkillListBack = step.action == ResumeSettleAction.RESET_AND_BACK
        presses++
        settle()
        if (onTrainingMenu()) break
    }
    return presses
}

/**
 * Startup settle pass used by [Game.start]. Skips misc tasks completely so Daily Races and Team
 * Trials never read or tap career settle dialogs. Marks the career in flight via
 * [markCareerStarted] immediately when any in-career screen is observed, before any press or wait
 * can throw.
 */
internal fun runStartupResumeSettle(
    isMiscTask: Boolean,
    readScreen: () -> ResumeScreen,
    press: (ResumeSettleStep) -> Boolean,
    settle: () -> Unit,
    onTrainingMenu: () -> Boolean,
    markCareerStarted: () -> Unit,
): Boolean {
    if (isMiscTask) return false
    var observed = false
    settleResumedCareer(
        readScreen = readScreen,
        press = press,
        settle = settle,
        onTrainingMenu = onTrainingMenu,
        onMidCareerObserved = {
            observed = true
            markCareerStarted()
        },
    )
    return observed
}

/** Result of validating the Skill List exit dialog ("Confirm", OK + Cancel) on a single capture. */
internal data class SkillListExitDialogRead(
    val bannerVisible: Boolean,
    val dialogTitle: String?,
    val hasOk: Boolean,
    val hasCancel: Boolean,
) {
    val isConfirmedExitDialog: Boolean
        get() = bannerVisible && dialogTitle.equals("Confirm", ignoreCase = true) && hasOk && hasCancel
}

/** Outcome of validating and confirming the Skill List exit dialog ("Confirm", OK + Cancel). */
internal enum class SkillListExitConfirmResult {
    NO_DIALOG,
    CONFIRMED,
    FAILED_OR_STOPPED,
}

/**
 * Captures a fresh frame, validates that the exact frame is the Skill List exit confirmation
 * ("Confirm" with OK and Cancel), and passes that same frame to [clickOk]. Re-checks
 * [isStopped] and [ownUiInFront] before capture, after capture, and right before tapping so a stop
 * or foreground interruption (which can swap in Purchase Alarm Clock) can never receive a stale OK tap.
 */
internal fun <T> confirmValidatedSkillListExit(
    isStopped: () -> Boolean,
    capture: () -> T,
    inspect: (T) -> SkillListExitDialogRead,
    clickOk: (T) -> Boolean,
    ownUiInFront: () -> Boolean = { OwnUiForeground.resumed },
    waitForGame: () -> Boolean = { OwnUiForeground.waitForGame() },
    foregroundGeneration: () -> Long = { OwnUiForeground.generation() },
): Boolean =
    confirmValidatedSkillListExitResult(
        isStopped = isStopped,
        capture = capture,
        inspect = inspect,
        clickOk = clickOk,
        ownUiInFront = ownUiInFront,
        waitForGame = waitForGame,
        foregroundGeneration = foregroundGeneration,
    ) == SkillListExitConfirmResult.CONFIRMED

internal fun <T> confirmValidatedSkillListExitResult(
    isStopped: () -> Boolean,
    capture: () -> T,
    inspect: (T) -> SkillListExitDialogRead,
    clickOk: (T) -> Boolean,
    ownUiInFront: () -> Boolean = { OwnUiForeground.resumed },
    waitForGame: () -> Boolean = { OwnUiForeground.waitForGame() },
    foregroundGeneration: () -> Long = { OwnUiForeground.generation() },
): SkillListExitConfirmResult {
    if (isStopped()) return SkillListExitConfirmResult.FAILED_OR_STOPPED
    waitForGame()
    val startGen = foregroundGeneration()
    if (isStopped() || ownUiInFront() || foregroundGeneration() != startGen) return SkillListExitConfirmResult.FAILED_OR_STOPPED
    val frame = capture()
    if (isStopped() || ownUiInFront() || foregroundGeneration() != startGen) return SkillListExitConfirmResult.FAILED_OR_STOPPED
    val read = inspect(frame)
    if (isStopped() || ownUiInFront() || foregroundGeneration() != startGen) return SkillListExitConfirmResult.FAILED_OR_STOPPED
    if (!read.isConfirmedExitDialog) {
        return if (read.bannerVisible) SkillListExitConfirmResult.FAILED_OR_STOPPED else SkillListExitConfirmResult.NO_DIALOG
    }
    return if (clickOk(frame)) SkillListExitConfirmResult.CONFIRMED else SkillListExitConfirmResult.FAILED_OR_STOPPED
}

internal data class SkillListLearnDialogRead(
    val bannerVisible: Boolean,
    val dialogTitle: String?,
    val isGrandConcertLesson: Boolean,
    val hasLearn: Boolean,
    val hasCancel: Boolean,
) {
    val isConfirmedLearnDialog: Boolean
        get() =
            bannerVisible &&
                dialogTitle.equals("Confirmation", ignoreCase = true) &&
                !isGrandConcertLesson &&
                hasLearn &&
                hasCancel
}

/**
 * Validates the Skill List Learn confirmation dialog ("Confirmation", Learn + Cancel, not a Grand
 * Concert lesson prompt) on one fresh capture and dispatches Learn on that same frame only when
 * still running and in foreground.
 */
internal fun <T> confirmValidatedSkillListLearn(
    isStopped: () -> Boolean,
    capture: () -> T,
    inspect: (T) -> SkillListLearnDialogRead,
    clickLearn: (T) -> Boolean,
    ownUiInFront: () -> Boolean = { OwnUiForeground.resumed },
    waitForGame: () -> Boolean = { OwnUiForeground.waitForGame() },
    foregroundGeneration: () -> Long = { OwnUiForeground.generation() },
): Boolean {
    if (isStopped()) return false
    waitForGame()
    val startGen = foregroundGeneration()
    if (isStopped() || ownUiInFront() || foregroundGeneration() != startGen) return false
    val frame = capture()
    if (isStopped() || ownUiInFront() || foregroundGeneration() != startGen) return false
    val read = inspect(frame)
    if (isStopped() || ownUiInFront() || foregroundGeneration() != startGen) return false
    if (!read.isConfirmedLearnDialog) return false
    return clickLearn(frame)
}

/** Formats the settle press log truthfully, avoiding "Reset then Back" when Reset was not found. */
internal fun resumeSettleActionLabel(action: ResumeSettleAction, resetPressed: Boolean): String =
    when (action) {
        ResumeSettleAction.RESET_AND_BACK -> if (resetPressed) action.button else ResumeSettleAction.BACK.button
        else -> action.button
    }

/** Builds the truthful log message for a resume-settle step, including Reset when Back did not land. */
internal fun resumeSettlePressLog(step: ResumeSettleStep, resetPressed: Boolean, pressed: Boolean): String? =
    when {
        pressed -> {
            val actionLabel = resumeSettleActionLabel(step.action, resetPressed)
            "[INFO] Bot started on ${step.screen}. Pressed $actionLabel so the campaign decides again from the training menu."
        }
        resetPressed -> "[INFO] Bot started on ${step.screen}. Pressed Reset, but Back was not pressed."
        else -> null
    }

/**
 * Executes a single [ResumeSettleStep] press with stop checks before Cancel, before Reset,
 * unconditionally before Back (even when Reset was absent or failed), and after the post-Reset
 * wait, so a stop request never produces a late Reset, Back, or Cancel tap.
 */
internal fun executeResumeSettlePress(
    step: ResumeSettleStep,
    isStopped: () -> Boolean,
    clickCancel: () -> Boolean,
    clickReset: () -> Boolean,
    waitAfterReset: () -> Unit,
    clickBack: () -> Boolean,
    confirmDiscardExit: () -> Boolean,
    onLog: (String) -> Unit = {},
    resetTapStarted: () -> Boolean = { true },
    foregroundGeneration: () -> Long = { OwnUiForeground.generation() },
): Boolean {
    if (isStopped()) return false
    var resetPressed = false
    var resetInterrupted = false
    var logged = false
    try {
        val effectiveAction =
            if (step.action == ResumeSettleAction.RESET_AND_BACK) {
                val startGen = foregroundGeneration()
                resetPressed =
                    try {
                        clickReset()
                    } catch (e: InterruptedException) {
                        resetInterrupted = true
                        throw e
                    }
                if (isStopped() || foregroundGeneration() != startGen) {
                    logged = true
                    resumeSettlePressLog(step, resetPressed, pressed = false)?.let(onLog)
                    return false
                }
                if (resetPressed) {
                    waitAfterReset()
                    if (isStopped() || foregroundGeneration() != startGen) {
                        logged = true
                        resumeSettlePressLog(step, resetPressed, pressed = false)?.let(onLog)
                        return false
                    }
                }
                ResumeSettleAction.BACK
            } else {
                step.action
            }
        if (isStopped()) {
            logged = true
            resumeSettlePressLog(step, resetPressed, pressed = false)?.let(onLog)
            return false
        }
        val pressed =
            when (effectiveAction) {
                ResumeSettleAction.CANCEL -> clickCancel()
                ResumeSettleAction.BACK -> clickBack()
                ResumeSettleAction.CONFIRM_DISCARD_EXIT -> confirmDiscardExit()
                ResumeSettleAction.RESET_AND_BACK -> false
            }
        logged = true
        resumeSettlePressLog(step, resetPressed, pressed)?.let(onLog)
        return pressed
    } finally {
        val resetAttempted = resetPressed || (resetInterrupted && resetTapStarted())
        if (resetAttempted && !logged) {
            resumeSettlePressLog(step, resetPressed = true, pressed = false)?.let(onLog)
        }
    }
}

internal fun unsettledResumeErrorOnSkipInterrupt(
    e: InterruptedException,
    readScreen: () -> ResumeScreen,
    skipRequested: () -> Boolean,
    stopRequested: () -> Boolean,
    onUnsettledError: (String) -> Unit = {},
    careerEvidenceObserved: Boolean = true,
): TaskResult.Error {
    if (!skipRequested() || stopRequested()) throw e
    val postSkipScreen = readScreen()
    if (!hasUnsettledResumeCommitDialog(postSkipScreen)) throw e
    val unsettledLabel = resumeSettleStep(postSkipScreen)?.screen ?: "the ${postSkipScreen.dialogTitle ?: "open"} confirmation"
    onUnsettledError(unsettledLabel)
    return TaskResult.Error(
        TaskResultCode.TASK_RESULT_QUEUE_NAVIGATION_FAILED,
        "Could not dismiss $unsettledLabel on resume.",
        reasonKey = "RESUME_DIALOG_UNSETTLED",
        careerStarted = careerEvidenceObserved || isMidCareerResumeScreen(postSkipScreen),
    )
}

/**
 * Decides the startup-settle stop result when [hasUnsettledResumeCommitDialog] stays true after
 * [runStartupResumeSettle]. Only keeps a `PHASE_CAREER` resume record (via [onCareerConfirmedStop])
 * when career-only evidence was observed; standalone non-career dialogs such as Race Details or an
 * unread lesson-like frame return a pre-career navigation error (`careerStarted = false`) so no
 * bogus career-phase record is kept.
 */
internal fun unsettledStartupResumeResult(
    postSettleScreen: ResumeScreen,
    careerEvidenceObserved: Boolean,
    onCareerConfirmedStop: (String) -> TaskResult.Success,
): TaskResult? {
    if (!hasUnsettledResumeCommitDialog(postSettleScreen)) return null
    val unsettledLabel = resumeSettleStep(postSettleScreen)?.screen ?: "the ${postSettleScreen.dialogTitle ?: "open"} confirmation"
    val message = "Could not dismiss $unsettledLabel on resume."
    return if (careerEvidenceObserved || isMidCareerResumeScreen(postSettleScreen)) {
        onCareerConfirmedStop(message)
    } else {
        TaskResult.Error(
            TaskResultCode.TASK_RESULT_QUEUE_NAVIGATION_FAILED,
            message,
            reasonKey = "RESUME_DIALOG_UNSETTLED",
            careerStarted = false,
        )
    }
}

/**
 * Full post-Resume settle pass used after a Continue Career / Resume tap (in [Game.start] and
 * mid-career lobby recovery): cancels any restored turn-committing confirmation or backs out of
 * an in-career list, backs out of the Training selection screen if needed, and returns a fatal
 * [TaskResult.Error] if a turn-committing dialog remains unsettled so the campaign never confirms it.
 */
internal fun runPostResumeSettle(
    readScreen: () -> ResumeScreen,
    press: (ResumeSettleStep) -> Boolean,
    settle: () -> Unit,
    onTrainingMenu: () -> Boolean,
    onTrainingSelection: () -> Boolean,
    backOutFromTrainingSelection: () -> Boolean,
    onBackedOutOfTrainingSelection: () -> Unit = {},
    onUnsettledError: (String) -> Unit = {},
    skipRequested: () -> Boolean = { false },
    stopRequested: () -> Boolean = { false },
    careerEvidenceObserved: Boolean = true,
): TaskResult.Error? {
    try {
        settleResumedCareer(readScreen, press, settle, onTrainingMenu)
        if (onTrainingSelection() && backOutFromTrainingSelection()) {
            onBackedOutOfTrainingSelection()
        }
    } catch (e: InterruptedException) {
        return unsettledResumeErrorOnSkipInterrupt(e, readScreen, skipRequested, stopRequested, onUnsettledError, careerEvidenceObserved)
    }
    if (!onTrainingMenu()) {
        val postSettleScreen = readScreen()
        if (hasUnsettledResumeCommitDialog(postSettleScreen)) {
            val unsettledLabel = resumeSettleStep(postSettleScreen)?.screen ?: "the ${postSettleScreen.dialogTitle ?: "open"} confirmation"
            onUnsettledError(unsettledLabel)
            return TaskResult.Error(
                TaskResultCode.TASK_RESULT_QUEUE_NAVIGATION_FAILED,
                "Could not dismiss $unsettledLabel on resume.",
                reasonKey = "RESUME_DIALOG_UNSETTLED",
                careerStarted = careerEvidenceObserved || isMidCareerResumeScreen(postSettleScreen),
            )
        }
    }
    return null
}
