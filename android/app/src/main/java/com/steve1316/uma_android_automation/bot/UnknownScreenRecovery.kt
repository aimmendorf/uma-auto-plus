package com.steve1316.uma_android_automation.bot

import com.steve1316.automation_library.utils.BotService
import com.steve1316.automation_library.utils.MessageLog
import com.steve1316.uma_android_automation.MainActivity
import com.steve1316.uma_android_automation.StartModule
import java.util.concurrent.atomic.AtomicLong

/**
 * Pure decisions for the unknown-screen ladder's game-relaunch rung. A relaunch once killed a live game
 * (CLEAR_TASK from a background service, cold start dropped) and the queue ran on onto the dead game, so
 * relaunches are budgeted and a stop after one pauses the queue.
 */

/** Whether the game-relaunch rung fires on this tick; a bot parked at the pre-career lobby ([careerObserved] false) never relaunches. */
internal fun shouldRelaunchGame(
    count: Int,
    threshold: Int,
    attemptsUsed: Int,
    maxAttempts: Int,
    careerObserved: Boolean,
    earlyBlankTransition: Boolean = false,
): Boolean = (count == threshold || earlyBlankTransition) && careerObserved && attemptsUsed in 0 until maxAttempts

/** A stop after at least one relaunch that never brought a driveable screen back means the game is gone, so the queue pauses instead of continuing onto it. */
internal fun stopIsGameUnrecoverable(attemptsUsed: Int): Boolean = attemptsUsed > 0

/**
 * Where the last-resort nudge taps on [count]. Under a dialog banner only (350, 450): the game centres its dialogs, so their button row is
 * below the screen centre, and (540, 1300) once pressed the only button of the forced update prompt, which opened the store app.
 */
internal fun unknownScreenNudge(count: Int, dialogBannerUp: Boolean): Pair<Double, Double> = if (dialogBannerUp || count % 2 != 0) 350.0 to 450.0 else 540.0 to 1300.0

/**
 * Generic OK on an unrecognized screen is safe only when neither a dialog banner nor a Cancel
 * button is present (such as a bannerless single-button award or ceremony popup). Every legitimate
 * in-career OK+Cancel dialog is handled by name in DialogHandler/Campaign; an unidentified
 * OK+Cancel dialog (even if `DialogUtils.check` missed a dimmed or non-standard title banner) can
 * spend Carats (Purchase Alarm Clock, Purchase Daily Race Ticket) or close the game, so recovery
 * refuses generic OK whenever either signal is present.
 */
internal fun allowUnknownScreenGenericOk(
    dialogBannerUp: Boolean,
    cancelButtonPresent: Boolean = false,
): Boolean = !dialogBannerUp && !cancelButtonPresent

/**
 * Whether UMA Auto+'s own screen is in front, set from MainActivity onResume/onPause. The capture then shows our
 * app, so a blind tap lands in our UI and an unknown-screen streak would relaunch the game over the player.
 * Android pauses an activity before the next resumes and a new process starts false, so outside multi-window
 * it cannot stay true over the game.
 */
internal object OwnUiForeground {
    private val transitionCount = AtomicLong(0L)

    @Volatile
    var resumed: Boolean = false
        set(value) {
            if (field != value) {
                transitionCount.incrementAndGet()
            }
            field = value
        }

    /** Monotonic counter incremented on every foreground/background transition of our own UI. */
    fun generation(): Long = transitionCount.get()

    private val TAG: String = "[${MainActivity.loggerTag}]OwnUiForeground"

    // Covers the game window taking input focus back after our activity pauses.
    private const val GAME_REFOCUS_MS = 1_000L

    /** Called before every bot tap and swipe: holds it while our screen is in front so it lands on the game. True when it held. */
    fun waitForGame(): Boolean =
        waitForGameForeground(
            ownUiInFront = { resumed },
            stopRequested = { !BotService.isRunning || StartModule.queueStopRequested || StartModule.queueSkipRequested },
            step = {
                Game.heartbeat()
                Thread.sleep(100L)
            },
            refocusWait = { Thread.sleep(GAME_REFOCUS_MS) },
            onWaitStart = {
                MessageLog.i(TAG, "[MISC] UMA Auto+ is in front of the game; waiting for the game before tapping.")
            },
        )
}

/**
 * Waits while [ownUiInFront] and pauses via [refocusWait] for the game window to regain focus,
 * checking [stopRequested] both during the wait and immediately after [refocusWait] so a stop
 * raised during refocus never proceeds into a tap.
 */
internal fun waitForGameForeground(
    ownUiInFront: () -> Boolean,
    stopRequested: () -> Boolean,
    step: () -> Unit,
    refocusWait: () -> Unit,
    onWaitStart: () -> Unit = {},
): Boolean {
    if (!ownUiInFront()) return false
    onWaitStart()
    waitWhileOwnUi(ownUiInFront, stopRequested, step)
    refocusWait()
    if (stopRequested()) throw InterruptedException("Stopped while waiting for the game to refocus.")
    return true
}

/** Runs [step] while [ownUiInFront], throwing [InterruptedException] once [stopRequested]; true when it waited. */
internal fun waitWhileOwnUi(ownUiInFront: () -> Boolean, stopRequested: () -> Boolean, step: () -> Unit): Boolean {
    var waited = false
    while (ownUiInFront()) {
        if (stopRequested()) throw InterruptedException("Stopped while UMA Auto+ was in front of the game.")
        step()
        waited = true
    }
    return waited
}

/** Waits via [wait] instead of blind input while [ownUiInFront]; true when it waited, so the caller neither taps nor counts the tick. */
internal fun holdForOwnUi(ownUiInFront: Boolean, wait: () -> Unit): Boolean {
    if (!ownUiInFront) return false
    wait()
    return true
}

/**
 * The shade's close animation is waited out only when the system performed the dismissal ([dispatched]); MuMu reports false on nearly
 * every unknown-screen tick, where a fixed wait only added half a second.
 */
internal fun settleAfterShadeDismiss(dispatched: Boolean, waitForShadeClose: () -> Unit, waitForLoading: () -> Unit) {
    if (dispatched) waitForShadeClose() else waitForLoading()
}

/** The milliseconds [hold] spent holding for our own screen on [clock], or null when it did not hold, so a timed loop can keep them off its cap. */
internal fun heldMsForOwnUi(clock: () -> Long, hold: () -> Boolean): Long? {
    val from = clock()
    return if (hold()) clock() - from else null
}
