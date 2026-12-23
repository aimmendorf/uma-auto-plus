package com.steve1316.uma_android_automation.bot

import com.steve1316.uma_android_automation.utils.OwnInputProbeResult
import kotlin.math.abs

/** A cell left out of the comparison: the bot's own floating button and the status bar. */
internal const val FROZEN_GRID_MASKED = -1

/** A status bar, when one shows, ends above this y; the game's top bar starts below it. */
internal const val FROZEN_GRID_STATUS_BAR_PX = 48

/** Around the floating button's window, for its shadow. */
internal const val FROZEN_GRID_BUTTON_MARGIN = 16

/** A frozen game: this many captures, this long, with no other cell changed, while the bot sent this many screen-changing taps. */
internal const val FROZEN_MIN_CAPTURES = 3
internal const val FROZEN_MIN_STILL_MS = 8_000L
internal const val FROZEN_MIN_TAPS = 3

/** Unchanged blank or striped transition screen: consecutive ticks and duration before reopening the game early. */
internal const val BLANK_TRANSITION_MIN_CAPTURES = 6
internal const val BLANK_TRANSITION_MIN_STILL_MS = 15_000L

/** A misc mode restarts a frozen game once per run; a second freeze ends the run as before. */
internal const val MAX_MISC_FROZEN_GAME_REOPENS = 1

/**
 * [homeLumaGrid] without the cells the bot draws on itself. Four MuMu freezes changed 0 of the other cells between frames
 * seconds apart (only the floating button's cell moved); an idle Training screen changed 148 of 576.
 *
 * @param button The floating button's window as (x, y, size); null when there is none.
 */
internal fun frozenFrameGrid(
    width: Int,
    height: Int,
    button: Triple<Int, Int, Int>?,
    topInset: Int,
    pixel: (Int, Int) -> Int,
): IntArray {
    val grid = homeLumaGrid(width, height, pixel)
    val topMasked = maxOf(FROZEN_GRID_STATUS_BAR_PX, topInset)
    for (i in grid.indices) {
        val x = ((2 * (i % HOME_GRID_W) + 1) * width) / (2 * HOME_GRID_W)
        val y = ((2 * (i / HOME_GRID_W) + 1) * height) / (2 * HOME_GRID_H)
        val onButton =
            button != null &&
                x >= button.first - FROZEN_GRID_BUTTON_MARGIN &&
                x < button.first + button.third + FROZEN_GRID_BUTTON_MARGIN &&
                y >= button.second - FROZEN_GRID_BUTTON_MARGIN &&
                y < button.second + button.third + FROZEN_GRID_BUTTON_MARGIN
        if (onButton || y < topMasked) grid[i] = FROZEN_GRID_MASKED
    }
    return grid
}

internal fun framesStill(
    a: IntArray,
    b: IntArray,
): Boolean =
    a.size == b.size &&
        a.indices.all { a[it] == FROZEN_GRID_MASKED || b[it] == FROZEN_GRID_MASKED || abs(a[it] - b[it]) <= HOME_CELL_DELTA }

/**
 * Like [framesStill], but tolerates up to [maxChangedCells] unmasked cells exceeding [HOME_CELL_DELTA].
 * Used only after the 210 s race budget expires to recognise a static venue-camera hang (1-2 cells
 * shimmering around y = 1333 while the grandstand and track stay static) without matching an
 * actively playing or panning race.
 */
internal fun framesMostlyStatic(
    a: IntArray,
    b: IntArray,
    maxChangedCells: Int,
): Boolean {
    if (a.size != b.size || maxChangedCells < 0) return false
    var changed = 0
    for (i in a.indices) {
        if (a[i] == FROZEN_GRID_MASKED || b[i] == FROZEN_GRID_MASKED) continue
        if (abs(a[i] - b[i]) > HOME_CELL_DELTA) {
            changed++
            if (changed > maxChangedCells) return false
        }
    }
    return true
}

/**
 * True when [grid] (a 24x24 [frozenFrameGrid]) looks like a blank white/black screen or a uniform
 * two-tone striped loading/transition wipe with no game UI detail.
 */
internal fun isBlankOrStripedTransitionFrame(grid: IntArray): Boolean {
    if (grid.size != HOME_GRID_W * HOME_GRID_H) return false
    val unmasked = ArrayList<Int>(grid.size)
    for (v in grid) {
        if (v != FROZEN_GRID_MASKED) unmasked.add(v)
    }
    if (unmasked.size < 100) return false
    unmasked.sort()
    val n = unmasked.size
    val p5 = unmasked[n / 20]
    val p10 = unmasked[n / 10]
    val p90 = unmasked[(n * 9) / 10]
    val p95 = unmasked[(n * 19) / 20]

    var edges = 0
    var pairs = 0
    for (gy in 0 until HOME_GRID_H) {
        val row = gy * HOME_GRID_W
        for (gx in 0 until HOME_GRID_W) {
            val v = grid[row + gx]
            if (v == FROZEN_GRID_MASKED) continue
            if (gx + 1 < HOME_GRID_W && grid[row + gx + 1] != FROZEN_GRID_MASKED) {
                pairs++
                if (abs(v - grid[row + gx + 1]) > 24) edges++
            }
            if (gy + 1 < HOME_GRID_H && grid[row + HOME_GRID_W + gx] != FROZEN_GRID_MASKED) {
                pairs++
                if (abs(v - grid[row + HOME_GRID_W + gx]) > 24) edges++
            }
        }
    }
    // Bright blank or pale-striped transition wipe (white/cream loading screens); near-black screens
    // are excluded so dark in-game menus and tallying screens still follow the normal rebind ladder.
    if (p5 >= 180 && p95 - p5 <= 36 && pairs > 0 && edges * 25 <= pairs) return true

    // High-contrast two-tone striped transition wipe: almost every cell sits in two narrow luminance bands
    // with negligible mid-tone detail, uniform mean luminance across top/middle/bottom thirds (rejecting
    // centered dialogs over dimmed backdrops), and repeating high-contrast stripe edges.
    if (pairs == 0 || edges * 100 < pairs * 25) return false
    var nearBands = 0
    var midTones = 0
    val midLo = p10 + 14
    val midHi = p90 - 14
    for (v in unmasked) {
        if (abs(v - p10) <= 12 || abs(v - p90) <= 12) nearBands++
        if (midLo <= midHi && v in midLo..midHi) midTones++
    }
    if (nearBands * 100 < n * 92 || midTones * 100 >= n * 5) return false

    val thirdSums = IntArray(3)
    val thirdCounts = IntArray(3)
    for (gy in 0 until HOME_GRID_H) {
        val band = (gy * 3) / HOME_GRID_H
        val row = gy * HOME_GRID_W
        for (gx in 0 until HOME_GRID_W) {
            val v = grid[row + gx]
            if (v != FROZEN_GRID_MASKED) {
                thirdSums[band] += v
                thirdCounts[band]++
            }
        }
    }
    if (thirdCounts.any { it == 0 }) return false
    val m0 = thirdSums[0] / thirdCounts[0]
    val m1 = thirdSums[1] / thirdCounts[1]
    val m2 = thirdSums[2] / thirdCounts[2]
    return abs(m0 - m1) <= 18 && abs(m1 - m2) <= 18 && abs(m0 - m2) <= 18
}

/**
 * Tracks consecutive unchanged blank or striped transition frames on the unknown-screen ladder so
 * a stalled loading wipe reopens the game early without wasting two Accessibility Service rebinds.
 */
internal class BlankTransitionWatch {
    private var reference: IntArray? = null
    private var stillSinceMs = 0L
    private var captures = 0

    fun record(
        grid: IntArray,
        nowMs: Long,
    ): Boolean {
        if (!isBlankOrStripedTransitionFrame(grid)) {
            reset()
            return false
        }
        val still = reference?.let { framesStill(it, grid) } ?: false
        if (!still) {
            reference = grid
            stillSinceMs = nowMs
            captures = 1
            return false
        }
        captures++
        return captures >= BLANK_TRANSITION_MIN_CAPTURES && nowMs - stillSinceMs >= BLANK_TRANSITION_MIN_STILL_MS
    }

    fun reset() {
        reference = null
        stillSinceMs = 0L
        captures = 0
    }
}

/**
 * Whether the game stopped drawing. A live screen can hold still (an event's choice screen did for 4 s), so stillness counts
 * only while the bot kept sending taps that would change a live screen.
 */
internal class FrozenFrameTracker {
    private var reference: IntArray? = null
    private var stillSinceMs = 0L
    private var captures = 0
    private var actionsAtStart = 0L
    private var actionsNow = 0L

    /** [actions] is the caller's running count of screen-changing taps at the capture. */
    fun record(
        grid: IntArray,
        actions: Long,
        nowMs: Long,
    ) {
        actionsNow = actions
        val still = reference?.let { framesStill(it, grid) } ?: false
        if (!still) {
            reference = grid
            stillSinceMs = nowMs
            captures = 1
            actionsAtStart = actions
            return
        }
        captures++
    }

    fun frozen(nowMs: Long): Boolean =
        captures >= FROZEN_MIN_CAPTURES && nowMs - stillSinceMs >= FROZEN_MIN_STILL_MS && actionsNow - actionsAtStart >= FROZEN_MIN_TAPS

    fun reset() {
        reference = null
        captures = 0
    }
}

/**
 * The frames of one Back streak. A tick that pressed no Back (a dialog, the main screen, any other handler) ends the
 * streak, so a static screen revisited between progress ticks never adds up to a freeze. The probe runs once per streak.
 */
internal class BackStreakWatch {
    private val frames = FrozenFrameTracker()
    private var pressedSinceTickStart = false
    private var probed = false

    /** At the start of every tick, before any handler. */
    fun startTick() {
        if (!pressedSinceTickStart) reset()
        pressedSinceTickStart = false
    }

    /** Also after a reopen: a game that is still frozen presses Back on every tick, so no tick would end the streak. */
    fun reset() {
        frames.reset()
        probed = false
    }

    /** [grid] is the frame from before this press; [presses] the streak's presses so far, one per tick. */
    fun backPressed(
        grid: IntArray,
        presses: Long,
        nowMs: Long,
    ) {
        pressedSinceTickStart = true
        frames.record(grid, presses, nowMs)
    }

    /** True once per streak, when the frame reads frozen with the game in front; the caller then probes. */
    fun probeNow(
        nowMs: Long,
        otherAppInFront: () -> Boolean,
    ): Boolean {
        if (probed || !frames.frozen(nowMs) || otherAppInFront()) return false
        probed = true
        return true
    }
}

/**
 * Main screen date reads of one turn before the run stops as a loop. Grand Concert pre-debut reads every real turn as 12: up to 14 reads in a row
 * measured, so a date-only count must stay well above that.
 */
internal const val SAME_TURN_STOP_READS = 30

/** Reads of one turn before the bot rests once, whatever it keeps choosing instead. Above the 14 that real turns can reach. */
internal const val SAME_TURN_REST_READS = 20

/**
 * The Main screen frames of one turn, one per date read. A frozen game that still shows the Main screen never moves the turn; a live one changes
 * stats, energy or the turn box between reads, which starts the frames over. The probe runs once per turn.
 */
internal class SameTurnWatch {
    private val frames = FrozenFrameTracker()
    private var day: Int? = null
    private var last: IntArray? = null
    private var probed = false

    /** Kept through [reset]: a turn that is read on after a reopen gets no second Rest. */
    private var restedDay: Int? = null

    var reads = 0
        private set

    /** Cells that changed since the previous frame of this turn; null on its first. */
    var changedCells: Int? = null
        private set

    /** After each Main screen date read. [day] is the date after the read, so a failed read counts as the same day. */
    fun dateRead(
        day: Int,
        grid: IntArray,
        taps: Long,
        nowMs: Long,
    ): Int {
        if (day != this.day) {
            reset()
            this.day = day
        }
        reads++
        frame(grid, taps, nowMs)
        return reads
    }

    /** A frame of the same turn that is no date read (the energy stop's), so a freeze can show before a third read. */
    fun frame(
        grid: IntArray,
        taps: Long,
        nowMs: Long,
    ) {
        changedCells =
            last?.let { prev ->
                prev.indices.count { prev[it] != FROZEN_GRID_MASKED && grid[it] != FROZEN_GRID_MASKED && abs(prev[it] - grid[it]) > HOME_CELL_DELTA }
            }
        last = grid
        frames.record(grid, taps, nowMs)
    }

    /** True once per turn, when the frame reads frozen with the game in front; the caller then probes. */
    fun probeNow(
        nowMs: Long,
        otherAppInFront: () -> Boolean,
    ): Boolean {
        if (probed || !frames.frozen(nowMs) || otherAppInFront()) return false
        probed = true
        return true
    }

    /** True once per turn, from [SAME_TURN_REST_READS] reads on; the caller then rests. A frame that reads frozen is left to the probe. */
    fun restNow(
        nowMs: Long,
        canRest: () -> Boolean,
    ): Boolean {
        if (reads < SAME_TURN_REST_READS || restedDay == day || frames.frozen(nowMs) || !canRest()) return false
        restedDay = day
        return true
    }

    /** After a reopen. */
    fun reset() {
        frames.reset()
        day = null
        last = null
        probed = false
        reads = 0
        changedCells = null
    }
}

internal enum class BackStreakStep {
    CONTINUE,

    /** The probe showed the bot's taps arriving on a frame that never changed: the game stopped responding. */
    REOPEN_FROZEN_GAME,

    STOP,
}

/**
 * Only an ARRIVED probe goes to the restart. LOST, INCONCLUSIVE or no probe leave the streak as it was before this check:
 * it runs on to [maxPresses], where it stops with the old reason. The same-turn watch steps the same way, with its reads as presses.
 */
internal fun backStreakStep(
    presses: Int,
    maxPresses: Int,
    probe: OwnInputProbeResult?,
): BackStreakStep =
    when {
        probe == OwnInputProbeResult.ARRIVED -> BackStreakStep.REOPEN_FROZEN_GAME
        presses >= maxPresses -> BackStreakStep.STOP
        else -> BackStreakStep.CONTINUE
    }

/** Only a still frame with the game in front, and the bot's own taps proven to reach the screen (ARRIVED), is a frozen game. */
internal fun miscFrozenGameReopens(
    frozen: Boolean,
    otherAppInFront: () -> Boolean,
    probe: () -> OwnInputProbeResult,
    reopensUsed: Int,
): Boolean = frozen && reopensUsed < MAX_MISC_FROZEN_GAME_REOPENS && !otherAppInFront() && probe() == OwnInputProbeResult.ARRIVED
