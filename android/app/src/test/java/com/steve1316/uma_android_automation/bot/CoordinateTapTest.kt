package com.steve1316.uma_android_automation.bot

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import kotlin.random.Random

/**
 * Fixed-coordinate tap jitter parity.
 *
 * Intentional coordinate taps used to pass a descriptive label with no backing asset, so the
 * automation library logged a missing-asset error and fell back to a 25x25 jitter region on every
 * tap. [CoordinateTap] reproduces that jitter locally (then taps with imageName=null, no asset
 * lookup), so the ONLY acceptance risk is where a tap can physically land. These tests pin the
 * effective landing envelope to the decompiled library behavior.
 *
 * Decompiled library math (MyAccessibilityService.randomizeTapLocation, region 25): each axis is
 * `(coord - region / 2).toInt() + ((region * 0.25).toInt() .. (region * 0.75).toInt()).random()`
 * = `(coord - 12) + [6, 18]` = a uniform integer in `[coord - 6, coord + 6]`.
 */
@DisplayName("Fixed-coordinate tap jitter")
class CoordinateTapTest {
    private companion object {
        const val X = 175.0
        const val Y = 1585.0
        const val HALF_ENVELOPE = 6
    }

    @Nested
    @DisplayName("region default")
    inner class RegionDefault {
        @Test
        fun `default region is the library's 25x25 fallback`() {
            assertEquals(25, CoordinateTap.REGION)
        }
    }

    @Nested
    @DisplayName("bounds")
    inner class Bounds {
        @Test
        fun `every sample lands within the plus or minus 6 envelope on both axes`() {
            val rng = Random(42)
            repeat(5000) {
                val (jx, jy) = CoordinateTap.jitter(X, Y, rng = rng)
                assertTrue(jx in (X.toInt() - HALF_ENVELOPE)..(X.toInt() + HALF_ENVELOPE), "jx=$jx escaped x envelope")
                assertTrue(jy in (Y.toInt() - HALF_ENVELOPE)..(Y.toInt() + HALF_ENVELOPE), "jy=$jy escaped y envelope")
            }
        }

        @Test
        fun `the full envelope is reachable and jitter actually varies`() {
            val rng = Random(7)
            var minX = Int.MAX_VALUE
            var maxX = Int.MIN_VALUE
            var minY = Int.MAX_VALUE
            var maxY = Int.MIN_VALUE
            repeat(5000) {
                val (jx, jy) = CoordinateTap.jitter(X, Y, rng = rng)
                minX = minOf(minX, jx)
                maxX = maxOf(maxX, jx)
                minY = minOf(minY, jy)
                maxY = maxOf(maxY, jy)
            }
            // Parity with the library: extremes are exactly coord +/- 6, and both extremes occur (varies).
            assertEquals(X.toInt() - HALF_ENVELOPE, minX)
            assertEquals(X.toInt() + HALF_ENVELOPE, maxX)
            assertEquals(Y.toInt() - HALF_ENVELOPE, minY)
            assertEquals(Y.toInt() + HALF_ENVELOPE, maxY)
            assertTrue(maxX > minX, "x jitter did not vary")
            assertTrue(maxY > minY, "y jitter did not vary")
        }
    }

    @Nested
    @DisplayName("library formula parity")
    inner class Parity {
        // Independent re-implementation of the decompiled library formula for an exact per-draw match.
        private fun libraryAxis(coord: Double, region: Int, rng: Random): Int {
            val low = (region * 0.25).toInt()
            val high = (region * 0.75).toInt()
            return (coord - region / 2).toInt() + (low..high).random(rng)
        }

        @Test
        fun `jitter matches the library formula draw-for-draw under a shared seed`() {
            // Same seed + same call order => identical draw sequence; the helper must not diverge.
            val a = Random(12345)
            val b = Random(12345)
            repeat(1000) {
                val (jx, jy) = CoordinateTap.jitter(X, Y, rng = a)
                val expX = libraryAxis(X, CoordinateTap.REGION, b)
                val expY = libraryAxis(Y, CoordinateTap.REGION, b)
                assertEquals(expX, jx)
                assertEquals(expY, jy)
            }
        }

        @Test
        fun `parity holds across a spread of coordinates`() {
            for (cx in listOf(0.0, 1.0, 12.0, 13.0, 540.0, 175.4, 1584.9)) {
                val a = Random(99)
                val b = Random(99)
                val (jx, _) = CoordinateTap.jitter(cx, cx, rng = a)
                val exp = libraryAxis(cx, CoordinateTap.REGION, b)
                assertEquals(exp, jx, "mismatch at coord=$cx")
            }
        }
    }

    @Nested
    @DisplayName("foreground-guarded coordinate dispatch and template fallback")
    inner class ForegroundAndFallback {
        @Test
        fun `dispatchCoordinateTapIfForegroundUnchanged rejects flicker, hold, and failed gestures`() {
            var taps = 0
            var recorded = 0
            var waits = 0

            // Changed generation before dispatch aborts without tapping.
            assertFalse(
                CoordinateTap.dispatchCoordinateTapIfForegroundUnchanged(
                    captureGeneration = 10L,
                    dispatch = {
                        taps++
                        true
                    },
                    onDispatched = { recorded++ },
                    currentGeneration = { 11L },
                    ownUiInFront = { false },
                    waitForGame = {
                        waits++
                        false
                    },
                ),
            )
            assertEquals(0, taps)
            assertEquals(0, recorded)

            // Hold during waitForGame aborts instead of tapping stale coordinates after return.
            assertFalse(
                CoordinateTap.dispatchCoordinateTapIfForegroundUnchanged(
                    captureGeneration = 10L,
                    dispatch = {
                        taps++
                        true
                    },
                    onDispatched = { recorded++ },
                    currentGeneration = { 10L },
                    ownUiInFront = { false },
                    waitForGame = {
                        waits++
                        true
                    },
                ),
            )
            assertEquals(0, taps)
            assertEquals(0, recorded)
            assertEquals(1, waits)

            // Rejected accessibility gesture returns false and skips onDispatched.
            assertFalse(
                CoordinateTap.dispatchCoordinateTapIfForegroundUnchanged(
                    captureGeneration = 10L,
                    dispatch = {
                        taps++
                        false
                    },
                    onDispatched = { recorded++ },
                    currentGeneration = { 10L },
                    ownUiInFront = { false },
                    waitForGame = { false },
                ),
            )
            assertEquals(1, taps)
            assertEquals(0, recorded)

            // Clean foreground and accepted gesture returns true and runs onDispatched.
            assertTrue(
                CoordinateTap.dispatchCoordinateTapIfForegroundUnchanged(
                    captureGeneration = 10L,
                    dispatch = {
                        taps++
                        true
                    },
                    onDispatched = { recorded++ },
                    currentGeneration = { 10L },
                    ownUiInFront = { false },
                    waitForGame = { false },
                ),
            )
            assertEquals(2, taps)
            assertEquals(1, recorded)
        }

        @Test
        fun `tapTemplateOrCoordinateFallback never falls back to coordinates when a matched template click fails`() {
            var templateTaps = 0
            var fallbackTaps = 0

            // Matched template whose click returns false (rejected gesture or flicker) must NOT run coordinate fallback.
            assertFalse(
                CoordinateTap.tapTemplateOrCoordinateFallback(
                    captureGeneration = 5L,
                    findTemplatePoint = { "matched-point" },
                    tapTemplatePoint = {
                        templateTaps++
                        false
                    },
                    fallbackCoordinateTap = {
                        fallbackTaps++
                        true
                    },
                    currentGeneration = { 5L },
                    ownUiInFront = { false },
                    waitForGame = { false },
                ),
            )
            assertEquals(1, templateTaps)
            assertEquals(0, fallbackTaps, "failed click on a matched template must never fire coordinate fallback")

            // Generation change during lookup aborts without tapping template or fallback.
            var gen = 5L
            assertFalse(
                CoordinateTap.tapTemplateOrCoordinateFallback(
                    captureGeneration = 5L,
                    findTemplatePoint = {
                        gen = 6L
                        null
                    },
                    tapTemplatePoint = {
                        templateTaps++
                        true
                    },
                    fallbackCoordinateTap = {
                        fallbackTaps++
                        true
                    },
                    currentGeneration = { gen },
                    ownUiInFront = { false },
                    waitForGame = { false },
                ),
            )
            assertEquals(1, templateTaps)
            assertEquals(0, fallbackTaps, "changed foreground generation during lookup must block coordinate fallback")

            // Absent template with unchanged foreground delegates to coordinate fallback and propagates false or true.
            assertFalse(
                CoordinateTap.tapTemplateOrCoordinateFallback(
                    captureGeneration = 7L,
                    findTemplatePoint = { null },
                    tapTemplatePoint = { true },
                    fallbackCoordinateTap = {
                        fallbackTaps++
                        false
                    },
                    currentGeneration = { 7L },
                    ownUiInFront = { false },
                    waitForGame = { false },
                ),
            )
            assertEquals(1, fallbackTaps)

            assertTrue(
                CoordinateTap.tapTemplateOrCoordinateFallback(
                    captureGeneration = 7L,
                    findTemplatePoint = { null },
                    tapTemplatePoint = { true },
                    fallbackCoordinateTap = {
                        fallbackTaps++
                        true
                    },
                    currentGeneration = { 7L },
                    ownUiInFront = { false },
                    waitForGame = { false },
                ),
            )
            assertEquals(2, fallbackTaps)
        }

        @Test
        fun `dispatchCoordinateTapIfForegroundUnchanged and tapTemplateOrCoordinateFallback abort on Stop`() {
            val prevStop = com.steve1316.uma_android_automation.StartModule.queueStopRequested
            try {
                com.steve1316.uma_android_automation.StartModule.queueStopRequested = true
                var coordTaps = 0
                assertFalse(
                    CoordinateTap.dispatchCoordinateTapIfForegroundUnchanged(
                        captureGeneration = 10L,
                        dispatch = {
                            coordTaps++
                            true
                        },
                        currentGeneration = { 10L },
                        ownUiInFront = { false },
                        waitForGame = { false },
                    ),
                    "dispatchCoordinateTapIfForegroundUnchanged must abort when queueStopRequested is set",
                )
                assertEquals(0, coordTaps)

                var templateTaps = 0
                var fallbackTaps = 0
                assertFalse(
                    CoordinateTap.tapTemplateOrCoordinateFallback(
                        captureGeneration = 10L,
                        findTemplatePoint = { "matched-point" },
                        tapTemplatePoint = {
                            templateTaps++
                            true
                        },
                        fallbackCoordinateTap = {
                            fallbackTaps++
                            true
                        },
                        currentGeneration = { 10L },
                        ownUiInFront = { false },
                        waitForGame = { false },
                    ),
                    "tapTemplateOrCoordinateFallback must abort when queueStopRequested is set",
                )
                assertEquals(0, templateTaps)
                assertEquals(0, fallbackTaps)

                // Custom isStopped (e.g. ::isGestureAborted on queue skip) also aborts coordinate tap and fallback.
                com.steve1316.uma_android_automation.StartModule.queueStopRequested = false
                assertFalse(
                    CoordinateTap.dispatchCoordinateTapIfForegroundUnchanged(
                        captureGeneration = 10L,
                        dispatch = {
                            coordTaps++
                            true
                        },
                        currentGeneration = { 10L },
                        ownUiInFront = { false },
                        waitForGame = { false },
                        isStopped = { true },
                    ),
                )
                assertFalse(
                    CoordinateTap.tapTemplateOrCoordinateFallback(
                        captureGeneration = 10L,
                        findTemplatePoint = { null },
                        tapTemplatePoint = { true },
                        fallbackCoordinateTap = {
                            fallbackTaps++
                            true
                        },
                        currentGeneration = { 10L },
                        ownUiInFront = { false },
                        waitForGame = { false },
                        isStopped = { true },
                    ),
                )
                assertEquals(0, coordTaps)
                assertEquals(0, fallbackTaps)
            } finally {
                com.steve1316.uma_android_automation.StartModule.queueStopRequested = prevStop
            }
        }
    }
}
