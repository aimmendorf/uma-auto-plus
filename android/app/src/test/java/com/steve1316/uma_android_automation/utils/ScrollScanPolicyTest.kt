package com.steve1316.uma_android_automation.utils

import com.steve1316.uma_android_automation.types.BoundingBox
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test

/**
 * Unit tests for the scroll-scan timing and completeness policy - the decisions
 * [ScrollList.process] makes about when a pass is out of budget and what its ending means.
 *
 * Motivating case: a full career-end skill-list read costs about 61-62 seconds on the
 * reference device, just past the ordinary 60-second budget, so the pass was cut off one frame
 * before it could prove it had reached the end. A completely-read list then reported as
 * incomplete, and the career-finalization guard - which may only accept a proven-complete read
 * - refused to finish an otherwise clean career. The fix is a caller-specific budget plus a
 * single end-of-list verification when the deadline lands on the frame that reached the
 * bottom; it must NOT weaken what "complete" means.
 *
 * Every decision here is pure, so the tests use synthetic elapsed times instead of sleeping.
 */
@DisplayName("Scroll scan timing and completeness policy")
class ScrollScanPolicyTest {
    /** The observed cost of a full career-end skill-list read on the reference device. */
    private val observedCareerEndScanMs = 62_000L

    @Nested
    @DisplayName("caller-specific budgets")
    inner class Budgets {
        @Test
        fun `ordinary scans keep the existing default budget`() {
            assertEquals(60_000, MAX_PROCESS_TIME_DEFAULT_MS, "changing the default silently re-times every other list")
        }

        @Test
        fun `the career-end scan budget clears the observed cost with real headroom`() {
            assertTrue(
                CAREER_END_SCAN_BUDGET_MS >= observedCareerEndScanMs * 2,
                "the dedicated budget must tolerate a host running at half the reference speed",
            )
        }

        @Test
        fun `a 61 to 62 second pass fits the career-end budget but exceeds the ordinary one`() {
            for (elapsed in listOf(61_000L, 62_000L)) {
                assertFalse(scanDeadlineExceeded(elapsed, CAREER_END_SCAN_BUDGET_MS), "career-end budget must not cut a ${elapsed}ms pass")
                assertTrue(scanDeadlineExceeded(elapsed, MAX_PROCESS_TIME_DEFAULT_MS), "the ordinary budget still ends a ${elapsed}ms pass")
            }
        }

        @Test
        fun `the deadline test is inclusive at the budget and open below it`() {
            assertFalse(scanDeadlineExceeded(59_999L, MAX_PROCESS_TIME_DEFAULT_MS))
            assertTrue(scanDeadlineExceeded(60_000L, MAX_PROCESS_TIME_DEFAULT_MS))
            assertFalse(scanDeadlineExceeded(0L, MAX_PROCESS_TIME_DEFAULT_MS))
        }
    }

    @Nested
    @DisplayName("end-of-list proof")
    inner class EndOfListProof {
        @Test
        fun `bottom plus no new entries on a frame that saw rows is a complete read`() {
            assertTrue(endOfListProven(atTrackBottom = true, foundNewEntries = false, entriesDetected = true))
        }

        @Test
        fun `bottom without the no-new-entries proof is not complete`() {
            assertFalse(
                endOfListProven(atTrackBottom = true, foundNewEntries = true, entriesDetected = true),
                "the frame still revealed unread rows, so the list end was not observed",
            )
        }

        @Test
        fun `no-new-entries away from the bottom is not complete`() {
            assertFalse(endOfListProven(atTrackBottom = false, foundNewEntries = false, entriesDetected = true))
        }

        @Test
        fun `a frame that detected nothing can never prove the end`() {
            assertFalse(
                endOfListProven(atTrackBottom = true, foundNewEntries = false, entriesDetected = false),
                "an unreadable frame reveals no rows by definition - that is not evidence of the end",
            )
        }
    }

    @Nested
    @DisplayName("deadline exits")
    inner class DeadlineExits {
        @Test
        fun `a deadline at the track bottom is never reported as complete`() {
            assertEquals(ScanTermination.TIMED_OUT_AT_BOTTOM_UNCONFIRMED, classifyScanDeadlineExit(atTrackBottom = true))
            assertFalse(classifyScanDeadlineExit(atTrackBottom = true).isComplete())
        }

        @Test
        fun `a deadline mid-list is a partial read`() {
            assertEquals(ScanTermination.TIMED_OUT_PARTIAL, classifyScanDeadlineExit(atTrackBottom = false))
            assertFalse(classifyScanDeadlineExit(atTrackBottom = false).isComplete())
        }

        @Test
        fun `only COMPLETE counts as complete`() {
            assertTrue(ScanTermination.COMPLETE.isComplete())
            for (other in ScanTermination.entries.filter { it != ScanTermination.COMPLETE }) {
                assertFalse(other.isComplete(), "$other must never be treated as a full read")
            }
        }
    }

    @Nested
    @DisplayName("deadline grace")
    inner class DeadlineGrace {
        @Test
        fun `the deadline does not preempt a proof that is one frame away`() {
            assertTrue(
                allowDeadlineGrace(atTrackBottom = true, graceAlreadyUsed = false),
                "reaching the bottom in the same iteration the budget expired is exactly the case that must not fail",
            )
        }

        @Test
        fun `grace is granted at most once`() {
            assertFalse(allowDeadlineGrace(atTrackBottom = true, graceAlreadyUsed = true), "a deadline can never be extended twice")
        }

        @Test
        fun `grace is never granted mid-list`() {
            assertFalse(allowDeadlineGrace(atTrackBottom = false, graceAlreadyUsed = false))
            assertFalse(allowDeadlineGrace(atTrackBottom = false, graceAlreadyUsed = true))
        }

        @Test
        fun `a granted grace iteration can still only finish through the positive proof`() {
            // The grace lets one more iteration run; that iteration completes the pass only if
            // it produces the same bottom + no-new-entries evidence any other frame would need.
            assertTrue(allowDeadlineGrace(atTrackBottom = true, graceAlreadyUsed = false))
            assertTrue(endOfListProven(atTrackBottom = true, foundNewEntries = false, entriesDetected = true))
            assertFalse(endOfListProven(atTrackBottom = true, foundNewEntries = true, entriesDetected = true))
            // And when the grace iteration fails to prove it, the exit is still not complete.
            assertEquals(ScanTermination.TIMED_OUT_AT_BOTTOM_UNCONFIRMED, classifyScanDeadlineExit(atTrackBottom = true))
        }
    }

    @Nested
    @DisplayName("failure paths stay failures")
    inner class FailurePaths {
        @Test
        fun `parse abort, frozen list, and never-scanned states are not complete`() {
            // Unreadable frames and a list frozen mid-track both terminate FAILED in the loop;
            // a ScrollList that never ran a pass also reports FAILED rather than a clean state.
            assertFalse(ScanTermination.FAILED.isComplete())
        }

        @Test
        fun `a caller-stopped early exit is a partial read, not a completeness proof`() {
            // The onEntry callback can stop the pass as soon as it finds what it wanted; the
            // rows below were never read.
            assertFalse(ScanTermination.TIMED_OUT_PARTIAL.isComplete())
        }

        @Test
        fun `no-scrollbar pass with zero detected rows fails closed instead of reporting success`() {
            assertEquals(ScanTermination.FAILED to false, classifyNoScrollbarNoKeyExit(0))
            assertEquals(ScanTermination.TIMED_OUT_AT_BOTTOM_UNCONFIRMED to true, classifyNoScrollbarNoKeyExit(1))
            assertEquals(ScanTermination.TIMED_OUT_AT_BOTTOM_UNCONFIRMED to true, classifyNoScrollbarNoKeyExit(4))

            var dir: java.io.File? = java.io.File(System.getProperty("user.dir") ?: ".").absoluteFile
            var scrollListFile: java.io.File? = null
            repeat(8) {
                for (candidate in listOf(
                    java.io.File(dir, "src/main/java/com/steve1316/uma_android_automation/utils/ScrollList.kt"),
                    java.io.File(dir, "android/app/src/main/java/com/steve1316/uma_android_automation/utils/ScrollList.kt"),
                )) {
                    if (candidate.isFile) scrollListFile = candidate
                }
                dir = dir?.parentFile
            }
            val src = requireNotNull(scrollListFile) { "missing ScrollList.kt" }.readText().replace("\r\n", "\n")
            val noScrollbarBranch = src.substringAfter("keyExtractor != null ->").substringAfter("else -> {")
            assertTrue(noScrollbarBranch.contains("classifyNoScrollbarNoKeyExit(index)"))
            assertTrue(noScrollbarBranch.contains("return succeeded"))
        }

        @Test
        fun `isPlausibleListBoundingBox rejects narrow or short false-positive partner boxes while accepting real lists`() {
            // Logged false-positive anchor box on Choose Recreation Partner (1080x1920): w=272, h=220 trapped processWithFallback.
            val bogusPartnerBox = BoundingBox(x = 477, y = 641, w = 272, h = 220)
            assertFalse(ScrollList.isPlausibleListBoundingBox(bogusPartnerBox, screenWidth = 1080, screenHeight = 1920))

            // Even a wide box that is shorter than 12% of 1920 (230px) is rejected.
            val shortWideBox = BoundingBox(x = 60, y = 641, w = 960, h = 220)
            assertFalse(ScrollList.isPlausibleListBoundingBox(shortWideBox, screenWidth = 1080, screenHeight = 1920))

            // Real full-width dialog/skill/race lists pass.
            val realDialogList = BoundingBox(x = 60, y = 420, w = 960, h = 760)
            assertTrue(ScrollList.isPlausibleListBoundingBox(realDialogList, screenWidth = 1080, screenHeight = 1920))

            // Zero/degenerate height also fails.
            val flatBox = BoundingBox(x = 60, y = 420, w = 960, h = 80)
            assertFalse(ScrollList.isPlausibleListBoundingBox(flatBox, screenWidth = 1080, screenHeight = 1920))

            // Landscape/letterboxed frames (1920x1080 where a 9:16 portrait viewport is 607px wide):
            // a 400x700 box passes, while a tiny 200x700 box still fails.
            val letterboxedRealList = BoundingBox(x = 760, y = 190, w = 400, h = 700)
            assertTrue(ScrollList.isPlausibleListBoundingBox(letterboxedRealList, screenWidth = 1920, screenHeight = 1080))
            val letterboxedNarrowBox = BoundingBox(x = 760, y = 190, w = 200, h = 700)
            assertFalse(ScrollList.isPlausibleListBoundingBox(letterboxedNarrowBox, screenWidth = 1920, screenHeight = 1080))
        }

        @Test
        fun `classifyChevronProgress counts 0-5 through 5-5 and 7-outing chains while rejecting single-chevron rows`() {
            fun synthRow(filledFlags: List<Boolean>, width: Int = 40, gap: Int = 14): Pair<IntArray, IntArray> {
                val totalLen = 10 + filledFlags.size * (width + gap) + 10
                val totalSums = IntArray(totalLen)
                val blueSums = IntArray(totalLen)
                var x = 10
                for (filled in filledFlags) {
                    for (dx in 0 until width) {
                        totalSums[x + dx] = 30 * 255
                        if (filled) blueSums[x + dx] = 28 * 255
                    }
                    x += width + gap
                }
                return totalSums to blueSums
            }

            // 5-outing progression: 0/5 -> 1/5 -> 4/5 -> 5/5.
            val (t0, b0) = synthRow(listOf(false, false, false, false, false))
            assertEquals(0 to 5, classifyChevronProgress(t0, b0))

            val (t1, b1) = synthRow(listOf(true, false, false, false, false))
            assertEquals(1 to 5, classifyChevronProgress(t1, b1))

            val (t4, b4) = synthRow(listOf(true, true, true, true, false))
            assertEquals(4 to 5, classifyChevronProgress(t4, b4))

            val (t5, b5) = synthRow(listOf(true, true, true, true, true))
            assertEquals(5 to 5, classifyChevronProgress(t5, b5))

            // 7-outing chain.
            val (t7, b7) = synthRow(listOf(true, true, true, false, false, false, false), width = 32, gap = 12)
            assertEquals(3 to 7, classifyChevronProgress(t7, b7))

            // Single-chevron individual row must return null so it never overwrites a multi-outing chain.
            val (tSingle, bSingle) = synthRow(listOf(false))
            assertEquals(null, classifyChevronProgress(tSingle, bSingle))

            // Thin border noise (< minRunWidth) is ignored.
            val noiseTotal = IntArray(120).apply { for (i in 10..18) this[i] = 20 * 255 }
            assertEquals(null, classifyChevronProgress(noiseTotal, IntArray(120)))

            // Non-monotonic blue-after-gray runs are rejected.
            val (tNonMono, bNonMono) = synthRow(listOf(true, false, true, false, false))
            assertEquals(null, classifyChevronProgress(tNonMono, bNonMono))

            // More than 10 runs are rejected.
            val (tTooMany, bTooMany) = synthRow(List(11) { it < 3 }, width = 28, gap = 8)
            assertEquals(null, classifyChevronProgress(tTooMany, bTooMany))

            // Mismatched array lengths fail closed.
            assertEquals(null, classifyChevronProgress(IntArray(20), IntArray(10)))

            // Overly wide solid dark border run (width = 140 > default maxRunWidth = 100) is dropped,
            // leaving only 1 chevron so the row returns null.
            val wideBorderTotal = IntArray(240)
            val wideBorderBlue = IntArray(240)
            for (dx in 0 until 40) {
                wideBorderTotal[10 + dx] = 30 * 255
                wideBorderBlue[10 + dx] = 28 * 255
            }
            for (dx in 0 until 140) {
                wideBorderTotal[70 + dx] = 30 * 255
            }
            assertEquals(null, classifyChevronProgress(wideBorderTotal, wideBorderBlue))

            // Blue fraction boundary: just below 0.5 (14/30) classifies as gray, >= 0.5 (15/30) as blue.
            fun synthFractionPair(firstBluePerCol: Int): Pair<IntArray, IntArray> {
                val width = 40
                val gap = 14
                val totalLen = 10 + 2 * (width + gap) + 10
                val totalSums = IntArray(totalLen)
                val blueSums = IntArray(totalLen)
                var x = 10
                for (i in 0 until 2) {
                    for (dx in 0 until width) {
                        totalSums[x + dx] = 30 * 255
                        if (i == 0) blueSums[x + dx] = firstBluePerCol * 255
                    }
                    x += width + gap
                }
                return totalSums to blueSums
            }

            val (tBelowHalf, bBelowHalf) = synthFractionPair(14)
            assertEquals(0 to 2, classifyChevronProgress(tBelowHalf, bBelowHalf))
            val (tAtHalf, bAtHalf) = synthFractionPair(15)
            assertEquals(1 to 2, classifyChevronProgress(tAtHalf, bAtHalf))
        }

        @Test
        fun `the termination reason is distinguishable for every ending`() {
            assertEquals(4, ScanTermination.entries.size, "each ending must stay separately reportable in the durable logs")
            assertEquals(
                setOf(
                    ScanTermination.COMPLETE,
                    ScanTermination.TIMED_OUT_AT_BOTTOM_UNCONFIRMED,
                    ScanTermination.TIMED_OUT_PARTIAL,
                    ScanTermination.FAILED,
                ),
                ScanTermination.entries.toSet(),
            )
        }
    }
}
