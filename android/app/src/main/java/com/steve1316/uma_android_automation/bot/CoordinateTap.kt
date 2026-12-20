package com.steve1316.uma_android_automation.bot

import com.steve1316.automation_library.utils.MessageLog
import com.steve1316.automation_library.utils.MyAccessibilityService
import com.steve1316.uma_android_automation.MainActivity
import com.steve1316.uma_android_automation.components.isStopOrInterruptRequested
import com.steve1316.uma_android_automation.utils.ProgressTracker
import com.steve1316.uma_android_automation.utils.tapCanonical
import kotlin.random.Random

/**
 * Coordinate taps without the library's missing-asset error noise. The library's `tap(x, y, imageName)` uses
 * `imageName` only to size the jitter; an unbacked label logs a FileNotFoundException and falls back to 25x25.
 * This reproduces that jitter and taps with `imageName = null`. Template-driven clicks must keep their template path.
 */
object CoordinateTap {
    // Matches the library's missing-asset fallback region (MyAccessibilityService.randomizeTapLocation).
    const val REGION: Int = 25

    private val TAG: String = "[${MainActivity.loggerTag}]CoordinateTap"

    /** Mirrors the library's 25x25 fallback jitter: a uniform integer in [coord - 6, coord + 6] per axis. */
    fun jitter(x: Double, y: Double, region: Int = REGION, rng: Random = Random.Default): Pair<Int, Int> {
        val low = (region * 0.25).toInt()
        val high = (region * 0.75).toInt()
        val jx = (x - region / 2).toInt() + (low..high).random(rng)
        val jy = (y - region / 2).toInt() + (low..high).random(rng)
        return Pair(jx, jy)
    }

    /** Jitters (x, y) like the library fallback and emits one `[COORD_TAP]` trace. Returns the point tapped. */
    fun resolve(x: Double, y: Double, label: String, region: Int = REGION): Pair<Int, Int> {
        val (jx, jy) = jitter(x, y, region)
        MessageLog.i(TAG, "[COORD_TAP] label=$label x=${x.toInt()} y=${y.toInt()} jitter=${region}x$region tapped=($jx, $jy)")
        return Pair(jx, jy)
    }

    /**
     * Returns true only when own UI is not in front and the foreground generation still matches
     * [captureGeneration], preventing a coordinate fallback from tapping stale coordinates after
     * a foreground switch caused an earlier template click to abort.
     */
    internal fun shouldAllowCoordinateFallback(
        captureGeneration: Long,
        currentGeneration: () -> Long = { OwnUiForeground.generation() },
        ownUiInFront: () -> Boolean = { OwnUiForeground.resumed },
    ): Boolean = !ownUiInFront() && currentGeneration() == captureGeneration

    /**
     * Dispatches a coordinate tap only if foreground [captureGeneration] is unchanged and no hold
     * intervened. Returns false without calling [onDispatched] when foreground changed or the
     * accessibility gesture was rejected.
     */
    internal fun dispatchCoordinateTapIfForegroundUnchanged(
        captureGeneration: Long,
        dispatch: () -> Boolean,
        onDispatched: () -> Unit = {},
        currentGeneration: () -> Long = { OwnUiForeground.generation() },
        ownUiInFront: () -> Boolean = { OwnUiForeground.resumed },
        waitForGame: () -> Boolean = { OwnUiForeground.waitForGame() },
        isStopped: () -> Boolean = ::isStopOrInterruptRequested,
    ): Boolean {
        if (isStopped()) return false
        if (!shouldAllowCoordinateFallback(captureGeneration, currentGeneration, ownUiInFront)) {
            if (ownUiInFront()) waitForGame()
            return false
        }
        if (waitForGame() || isStopped() || !shouldAllowCoordinateFallback(captureGeneration, currentGeneration, ownUiInFront)) {
            return false
        }
        if (!dispatch()) return false
        onDispatched()
        return true
    }

    /**
     * Attempts a template click on a pre-captured frame and falls back to [fallbackCoordinateTap]
     * only when the template itself was absent and foreground [captureGeneration] is unchanged.
     * When the template matched but [tapTemplatePoint] returned false (foreground flicker or
     * rejected gesture), returns false without running the coordinate fallback.
     */
    internal fun <P> tapTemplateOrCoordinateFallback(
        captureGeneration: Long,
        findTemplatePoint: () -> P?,
        tapTemplatePoint: (P) -> Boolean,
        fallbackCoordinateTap: () -> Boolean,
        currentGeneration: () -> Long = { OwnUiForeground.generation() },
        ownUiInFront: () -> Boolean = { OwnUiForeground.resumed },
        waitForGame: () -> Boolean = { OwnUiForeground.waitForGame() },
        isStopped: () -> Boolean = ::isStopOrInterruptRequested,
    ): Boolean {
        if (isStopped()) return false
        if (!shouldAllowCoordinateFallback(captureGeneration, currentGeneration, ownUiInFront)) {
            if (ownUiInFront()) waitForGame()
            return false
        }
        val point = findTemplatePoint()
        if (isStopped()) return false
        if (!shouldAllowCoordinateFallback(captureGeneration, currentGeneration, ownUiInFront)) {
            if (ownUiInFront()) waitForGame()
            return false
        }
        if (point != null) {
            return tapTemplatePoint(point)
        }
        return fallbackCoordinateTap()
    }

    /**
     * Dispatches a coordinate tap only when [shouldAllowCoordinateFallback] still holds for
     * [captureGeneration]. Returns null when own UI entered or flickered since capture, when
     * [isStopped] becomes true, or when the accessibility gesture was rejected.
     */
    fun tapIfForegroundUnchanged(
        service: MyAccessibilityService,
        x: Double,
        y: Double,
        label: String,
        captureGeneration: Long,
        taps: Int = 1,
        isStopped: () -> Boolean = ::isStopOrInterruptRequested,
    ): Pair<Int, Int>? {
        var tappedPoint: Pair<Int, Int>? = null
        val dispatched =
            dispatchCoordinateTapIfForegroundUnchanged(
                captureGeneration = captureGeneration,
                dispatch = {
                    val (jx, jy) = resolve(x, y, label)
                    tappedPoint = Pair(jx, jy)
                    dispatchResolvedTap(service, jx, jy, taps)
                },
                isStopped = isStopped,
            )
        return if (dispatched) tappedPoint else null
    }

    internal fun dispatchCoordinateTap(
        isStopped: () -> Boolean = ::isStopOrInterruptRequested,
        waitForGame: () -> Boolean = { OwnUiForeground.waitForGame() },
        dispatch: (held: Boolean) -> Boolean,
    ): Boolean {
        if (isStopped()) return false
        val held = waitForGame()
        if (isStopped()) return false
        return dispatch(held)
    }

    /** Raw coordinate tap without the post-tap loading wait; use [Game.tapCoordinate] when that wait is needed. */
    fun tap(
        service: MyAccessibilityService,
        x: Double,
        y: Double,
        label: String,
        taps: Int = 1,
        isStopped: () -> Boolean = ::isStopOrInterruptRequested,
    ): Pair<Int, Int>? {
        var tappedPoint: Pair<Int, Int>? = null
        val dispatched =
            dispatchCoordinateTap(
                isStopped = isStopped,
                dispatch = { held ->
                    // A hold can outlast an accessibility rebind, which would leave the passed service dead.
                    val live = if (held) MyAccessibilityService.getInstance() else service
                    val (jx, jy) = resolve(x, y, label)
                    tappedPoint = Pair(jx, jy)
                    dispatchResolvedTap(live, jx, jy, taps)
                },
            )
        return if (dispatched) tappedPoint else null
    }

    private fun dispatchResolvedTap(
        live: MyAccessibilityService,
        jx: Int,
        jy: Int,
        taps: Int,
    ): Boolean =
        com.steve1316.uma_android_automation.components.dispatchTapAndRecord(
            dispatch = { live.tapCanonical(jx.toDouble(), jy.toDouble(), null, taps = taps) },
            onDispatched = {
                ProgressTracker.noteAction()
            },
        )
}
