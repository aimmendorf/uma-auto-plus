package com.steve1316.uma_android_automation.bot.misc

import android.graphics.Bitmap
import com.steve1316.automation_library.utils.MessageLog
import com.steve1316.uma_android_automation.CareerLaunchNavigator
import com.steve1316.uma_android_automation.MainActivity
import com.steve1316.uma_android_automation.NavigationResult
import com.steve1316.uma_android_automation.StartModule
import com.steve1316.uma_android_automation.bot.FrozenFrameTracker
import com.steve1316.uma_android_automation.bot.Game
import com.steve1316.uma_android_automation.bot.GameReopen
import com.steve1316.uma_android_automation.bot.Task
import com.steve1316.uma_android_automation.bot.TaskResult
import com.steve1316.uma_android_automation.bot.TaskResultCode
import com.steve1316.uma_android_automation.bot.dismissResearchGaugeUpPopup
import com.steve1316.uma_android_automation.bot.dismissUmaOutingPopup
import com.steve1316.uma_android_automation.bot.miscFrozenGameReopens
import com.steve1316.uma_android_automation.bot.reopenOutcomeWords
import com.steve1316.uma_android_automation.bot.requestAccessibilityHalt
import com.steve1316.uma_android_automation.reportableNavigationScreen
import com.steve1316.uma_android_automation.components.ButtonCancel
import com.steve1316.uma_android_automation.components.ButtonMenuBarHomeUnselected
import com.steve1316.uma_android_automation.components.ButtonMenuBarRaceUnselected
import com.steve1316.uma_android_automation.components.DialogUtils
import com.steve1316.uma_android_automation.components.Region

/**
 * Base for non-career ("misc") tasks that automate standalone game modes from the Home Screen, each a
 * state machine shaped like CareerLaunchNavigator. The first [process] call bails if not on Home: these
 * machines are too narrow to recover, and a wrong start is a scheduling bug upstream. The safety-rail
 * limits match the career navigator's.
 */
abstract class MiscTask(game: Game) : Task(game) {
    companion object {
        const val MAX_ITERATIONS_SAFETY: Int = 300

        /** Only a normally completed misc task runs Home follow-ups (Legend Race, daily extras); manual stops and queue skips return immediately. */
        internal fun shouldRunFollowUps(result: TaskResult): Boolean =
            result is TaskResult.Success && result.code == TaskResultCode.TASK_RESULT_COMPLETE

        /** A stop the bot requested in a follow-up ([botStopReason], a purchase prompt included) ends the run as that stop, as in the mode's own loop; a user Stop leaves the mode's result. */
        internal fun followUpStopResult(botStopReason: String?): TaskResult? =
            botStopReason?.let { TaskResult.Success(TaskResultCode.TASK_RESULT_MANUALLY_STOPPED, it) }

        const val MAX_CONSECUTIVE_UNKNOWNS: Int = 5

        const val MAX_STUCK_ITERATIONS: Int = 15
    }

    protected val TAG: String = "[${MainActivity.loggerTag}]${this::class.simpleName}"

    protected var iterationsCompleted: Int = 0

    protected var consecutiveUnknowns: Int = 0

    protected var iterationsWithoutProgress: Int = 0

    protected var lastKnownStateName: String = ""

    /** A frozen game shows a known screen that never changes, so these modes stuck-bail on it instead of reaching a restart. */
    private val frames = FrozenFrameTracker()

    private var frozenGameReopens: Int = 0

    private var actedIterations: Long = 0

    private var lastIterationWaited: Boolean = false

    /** Marks a WAIT iteration as no-tap so the next capture does not credit it toward frozen-game detection. */
    protected fun recordNoTapWait() {
        lastIterationWaited = true
    }

    /** After a mode finished on Home: the Daily Legend Race, then Missions, Presents and the Club item request, each when turned on. */
    override fun start(maxRuntimeMinutes: Int): TaskResult {
        val result = super.start(maxRuntimeMinutes)
        if (result !is TaskResult.Success) return result
        if (!shouldRunFollowUps(result)) return result
        val stop =
            runFollowUp("[LEGEND_RACE]") { GameLegendDevice.runFromSettings(game, ::handleLegendRacePopup) }
                ?: runFollowUp("[DAILY_EXTRAS]") { GameExtrasDevice.runFromSettings(game)?.let { "${it.joinToString("; ")}." } }
        return stop?.let { followUpStopResult(StartModule.queueStopReason) } ?: result
    }

    /** Runs one Home follow-up and logs its note; a plain failure leaves the mode's own result. Returns the interrupt that stopped it, if any. */
    private fun runFollowUp(tag: String, body: () -> String?): InterruptedException? {
        try {
            body()?.let { MessageLog.i(TAG, "$tag $it") }
        } catch (e: InterruptedException) {
            MessageLog.w(TAG, "$tag Stopped: ${e.message}")
            return e
        } catch (e: Exception) {
            MessageLog.w(TAG, "$tag Failed: ${e.message}")
        }
        return null
    }

    @Volatile
    internal var lastLegendPopupUnhandled: Boolean = false

    /** Popup callback for the post-run Daily Legend Race follow-up: keeps its Close/Cancel/Back cleanup running when an unhandled dialog throws. */
    internal fun handleLegendRacePopup(): Boolean {
        lastLegendPopupUnhandled = false
        return try {
            handleIncidentalPopups()
        } catch (e: IllegalStateException) {
            lastLegendPopupUnhandled = true
            MessageLog.w(TAG, "[LEGEND_RACE] Unhandled popup during follow-up: ${e.message}")
            false
        }
    }

    protected open fun allowIncidentalResearchGaugeDismissal(): Boolean = true

    protected open fun onIncidentalResearchGaugeDismissed() {}

    /** Dismisses incidental popups (login bonus, gift, announcement) that can interrupt any misc flow; subclasses may override. */
    protected open fun handleIncidentalPopups(): Boolean {
        if (dismissIncidentalOverlaysWith(
                dismissUmaOuting = { dismissUmaOutingPopup(game.imageUtils, game.imageUtils.getSourceBitmap()) },
                dismissResearchGauge = { dismissResearchGaugeUpPopup(game.imageUtils, game.imageUtils.getSourceBitmap()) },
                waitAfterPopup = { game.wait(1.5) },
            )
        ) {
            return true
        }
        // Let unhandled dialogs propagate to Task.start() from in-loop callers; the post-run Legend Race follow-up catches them in handleLegendRacePopup().
        return tryHandleAllDialogs(timeoutMs = 5000)
    }

    internal fun handleIncidentalPopupsWith(
        dismissUmaOuting: () -> Boolean,
        dismissResearchGauge: () -> Boolean,
        waitAfterPopup: () -> Unit,
        handleDialogs: () -> Boolean,
    ): Boolean {
        if (dismissIncidentalOverlaysWith(dismissUmaOuting, dismissResearchGauge, waitAfterPopup)) {
            return true
        }
        return handleDialogs()
    }

    private fun dismissIncidentalOverlaysWith(
        dismissUmaOuting: () -> Boolean,
        dismissResearchGauge: () -> Boolean,
        waitAfterPopup: () -> Unit,
    ): Boolean {
        if (dismissUmaOuting()) {
            waitAfterPopup()
            return true
        }
        if (allowIncidentalResearchGaugeDismissal() && dismissResearchGauge()) {
            onIncidentalResearchGaugeDismissed()
            waitAfterPopup()
            return true
        }
        return false
    }

    protected fun trackProgress(stateName: String, isUnknown: Boolean) {
        if (isUnknown) {
            consecutiveUnknowns += 1
        } else {
            consecutiveUnknowns = 0
        }

        if (stateName == lastKnownStateName && !isUnknown) {
            iterationsWithoutProgress += 1
        } else {
            iterationsWithoutProgress = 0
            if (!isUnknown) {
                lastKnownStateName = stateName
            }
        }
    }

    protected fun checkSafetyRails(): TaskResult? = checkSafetyRails(allowFrozenRecovery = true)

    protected fun checkSafetyRails(allowFrozenRecovery: Boolean): TaskResult? {
        iterationsCompleted += 1

        if (iterationsCompleted > MAX_ITERATIONS_SAFETY) {
            val msg = "Safety bailout: exceeded $MAX_ITERATIONS_SAFETY iterations."
            MessageLog.w(TAG, "[WARN] $msg")
            return TaskResult.Error(TaskResultCode.TASK_RESULT_TIMED_OUT, msg)
        }

        if (consecutiveUnknowns > MAX_CONSECUTIVE_UNKNOWNS) {
            if (allowFrozenRecovery) {
                when (val recovery = recoverFrozenGame()) {
                    is FrozenGameRecovery.Recovered -> return null
                    is FrozenGameRecovery.Failed -> return recovery.error
                    FrozenGameRecovery.NotTriggered -> Unit
                }
            }
            val msg =
                "Safety bailout: $MAX_CONSECUTIVE_UNKNOWNS consecutive UNKNOWN screen detections. " +
                    "Game UI may have changed or the bot is on an unexpected screen."
            MessageLog.w(TAG, "[WARN] $msg")
            return TaskResult.Error(TaskResultCode.TASK_RESULT_UNHANDLED_EXCEPTION, msg)
        }

        if (iterationsWithoutProgress > MAX_STUCK_ITERATIONS) {
            if (allowFrozenRecovery) {
                when (val recovery = recoverFrozenGame()) {
                    is FrozenGameRecovery.Recovered -> return null
                    is FrozenGameRecovery.Failed -> return recovery.error
                    FrozenGameRecovery.NotTriggered -> Unit
                }
            }
            val msg =
                "Safety bailout: stuck in state $lastKnownStateName for $MAX_STUCK_ITERATIONS " +
                    "consecutive iterations without progress."
            MessageLog.w(TAG, "[WARN] $msg")
            return TaskResult.Error(TaskResultCode.TASK_RESULT_TIMED_OUT, msg)
        }

        return null
    }

    private sealed interface FrozenGameRecovery {
        data object NotTriggered : FrozenGameRecovery

        data object Recovered : FrozenGameRecovery

        data class Failed(val error: TaskResult.Error) : FrozenGameRecovery
    }

    /**
     * One restart per run for a game that stopped drawing, then Home through the between-run navigator, which knows the
     * title screen and the login popups; these modes then start over from Home. Preserves post-restart navigation
     * failure attribution (reasonKey, reasonScreen, and accessibility halt keys) instead of falling through to a generic bailout.
     */
    private fun recoverFrozenGame(): FrozenGameRecovery {
        // A restart only brings the forced update prompt back.
        if (DialogUtils.gameUpdatePromptShown(game.imageUtils)) DialogUtils.stopForGameUpdate()
        // The rails run before this iteration's capture; one fresh frame shows whether the last tap moved the screen.
        frames.record(game.frozenFrameGridOf(game.imageUtils.getSourceBitmap()), actedIterations, System.currentTimeMillis())
        val frozen = frames.frozen(System.currentTimeMillis())
        if (!miscFrozenGameReopens(frozen, { game.otherAppInFront() }, { game.ownInputReachesScreen() }, frozenGameReopens)) {
            return FrozenGameRecovery.NotTriggered
        }
        frozenGameReopens++
        val reopen = game.reopenGame(attempt = 2)
        MessageLog.w(TAG, "[RECOVERY] The game stopped responding on a screen the bot knows (its own taps still reach the screen): ${reopenOutcomeWords(reopen)}.")
        if (reopen == GameReopen.NOT_DISPATCHED) return FrozenGameRecovery.Failed(miscFrozenReopenNotDispatchedResult())
        val home = CareerLaunchNavigator(game.myContext).use { it.navigate(reuseLastLaunchSetup = true, finalizeToHome = true, previousCareerComplete = false) }
        if (!StartModule.finalFinalizeReachedHome(home.success, home.lastDetectedState)) {
            MessageLog.w(TAG, "[RECOVERY] The restarted game did not reach Home (state=${home.lastDetectedState}, ${home.failureReason}); stopping this run.")
            return FrozenGameRecovery.Failed(miscFrozenRecoveryFailureResult(home))
        }
        MessageLog.i(TAG, "[RECOVERY] Back on Home after the restart; starting this mode over from Home.")
        consecutiveUnknowns = 0
        iterationsWithoutProgress = 0
        lastKnownStateName = ""
        frames.reset()
        lastIterationWaited = false
        return FrozenGameRecovery.Recovered
    }

    /** Home to the Race tab through the bottom nav. */
    protected fun tapRaceTab() {
        MessageLog.v(TAG, "[STATE] handleHomeScreen:: clicking Race tab in bottom nav.")
        if (ButtonMenuBarRaceUnselected.click(game.imageUtils, region = Region.bottomHalf)) {
            game.wait(2.0)
        } else {
            MessageLog.w(TAG, "[WARN] handleHomeScreen:: Race tab (unselected) button not found.")
            game.wait(1.0)
        }
    }

    protected fun goHome() {
        if (ButtonMenuBarHomeUnselected.click(game.imageUtils, region = Region.bottomHalf)) {
            game.wait(2.0)
        } else {
            MessageLog.w(TAG, "[WARN] goHome:: Home tab not found.")
            game.wait(1.0)
        }
    }

    /** Cancels the Daily Sale, so the mode spends nothing extra; the offer stays in Home's Shop, where the Daily Sales extras part buys it. [tag] is the mode's log tag. */
    protected fun handleDailySalePopup(tag: String) {
        MessageLog.i(TAG, "$tag Daily Sale shown; dismissing via Cancel.")
        if (ButtonCancel.click(game.imageUtils, region = Region.bottomHalf)) {
            game.wait(2.0)
        } else {
            MessageLog.w(TAG, "[WARN] handleDailySalePopup:: Cancel button not found; retrying.")
            game.wait(1.5)
        }
    }

    internal fun recordActedForCapture(): Long {
        // A recognised state's handler taps; an UNKNOWN or no-tap WAIT iteration does not.
        if (lastKnownStateName.isNotEmpty() && consecutiveUnknowns == 0 && !lastIterationWaited) actedIterations++
        lastIterationWaited = false
        return actedIterations
    }

    /** One bitmap shared across the template checks of an iteration, as Campaign.checkMainScreen does. */
    protected fun captureSourceBitmap(): Bitmap =
        game.imageUtils.getSourceBitmap().also {
            recordActedForCapture()
            frames.record(game.frozenFrameGridOf(it), actedIterations, System.currentTimeMillis())
        }
}

internal fun miscFrozenReopenNotDispatchedResult(): TaskResult.Error {
    StartModule.gameRecoveryFailed = true
    return TaskResult.Error(
        code = TaskResultCode.TASK_RESULT_UNHANDLED_EXCEPTION,
        message = "The frozen game could not be reopened.",
        reasonKey = "GAME_UNRECOVERABLE",
    )
}

internal fun miscFrozenRecoveryFailureResult(home: NavigationResult): TaskResult.Error {
    val key = home.reasonKey.ifEmpty { "GAME_UNRECOVERABLE" }
    if (StartModule.isAccessibilityHaltReasonKey(key)) {
        requestAccessibilityHalt(key)
    } else if (home.lastDetectedState != "STOPPED" && home.failureReason != CareerLaunchNavigator.STOPPED_DURING_NAVIGATION) {
        StartModule.gameRecoveryFailed = true
    }
    return TaskResult.Error(
        code = TaskResultCode.TASK_RESULT_UNHANDLED_EXCEPTION,
        message = "The restarted game did not reach Home (state=${home.lastDetectedState}): ${home.failureReason}",
        reasonKey = key,
        reasonScreen = reportableNavigationScreen(home.lastDetectedState),
    )
}
