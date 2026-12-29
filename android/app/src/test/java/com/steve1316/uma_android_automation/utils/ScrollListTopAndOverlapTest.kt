package com.steve1316.uma_android_automation.utils

import com.steve1316.uma_android_automation.types.BoundingBox
import com.steve1316.uma_android_automation.types.TrackblazerShopList
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.opencv.core.Point

/** Scrollbar geometry is the Trackblazer shop's on 1080x1920: a 690 px track and a 168 px thumb, 1 px below the track top when just opened. */
@DisplayName("ScrollList top proof and frame overlap")
class ScrollListTopAndOverlapTest {
    @Test
    fun `early stop or timeout after delivery never replays rows through fallback`() {
        val result = ScrollList.finishWithFallback(processed = false, deliveredAny = true, source = "before", capture = { error("unexpected capture") }) {
            error("unexpected fallback")
        }
        assertFalse(result)
    }

    @Test
    fun `zero delivered rows use a fresh frame after list processing`() {
        val frames = mutableListOf<String>()
        for (processed in listOf(false, true)) {
            assertTrue(ScrollList.finishWithFallback(processed, false, "before", { "after" }) { frames.add(it) })
        }
        assertEquals(listOf("after", "after"), frames)
    }

    @Test
    fun `missing list reuses the original frame`() {
        assertTrue(ScrollList.finishWithFallback(false, false, "before", null) { it == "before" })
    }

    private val track = BoundingBox(x = 8, y = 8, w = 10, h = 690)

    @Nested
    @DisplayName("listProvenAtTop")
    inner class ListProvenAtTop {
        @Test
        fun `a thumb resting at the track top proves the list is at its top`() {
            assertTrue(listProvenAtTop(track, BoundingBox(x = 8, y = 9, w = 10, h = 168)))
        }

        @Test
        fun `a thumb further down the track does not`() {
            assertFalse(listProvenAtTop(track, BoundingBox(x = 8, y = 131, w = 10, h = 168)))
        }

        @Test
        fun `a track collapsed to the thumb's height proves nothing`() {
            val thumb = BoundingBox(x = 8, y = 300, w = 10, h = 168)
            assertFalse(listProvenAtTop(BoundingBox(x = 8, y = 300, w = 10, h = 170), thumb))
        }

        @Test
        fun `a missing scrollbar or thumb proves nothing`() {
            assertFalse(listProvenAtTop(null, BoundingBox(x = 8, y = 9, w = 10, h = 168)))
            assertFalse(listProvenAtTop(track, null))
        }
    }

    @Nested
    @DisplayName("frameOverlapCount")
    inner class FrameOverlapCount {
        @Test
        fun `a scrolled frame skips only the rows it shares with the previous one`() {
            assertEquals(1, frameOverlapCount(listOf("Reset Whistle", "Grilled Carrots"), listOf("Grilled Carrots", "Stamina Manual")))
            assertEquals(0, frameOverlapCount(listOf("Reset Whistle"), listOf("Stamina Manual")))
        }

        @Test
        fun `an unmoved frame of unreadable shop rows proves the end of the list`() {
            val ys = listOf(38, 243, 448, 653)
            val keys = ys.map { TrackblazerShopList.shopRowKey(null, it) }
            val overlap = frameOverlapCount(keys, ys.map { TrackblazerShopList.shopRowKey(null, it) })
            assertEquals(keys.size, overlap)
            assertTrue(endOfListProven(atTrackBottom = true, foundNewEntries = overlap < keys.size, entriesDetected = true))
        }

        @Test
        fun `index-based fallback keys for the same rows never overlap, so the proof never came`() {
            val lastFrame = (0..3).map { "UNKNOWN_$it" }
            val sameRowsNextFrame = (4..7).map { "UNKNOWN_$it" }
            val overlap = frameOverlapCount(lastFrame, sameRowsNextFrame)
            assertEquals(0, overlap)
            assertFalse(endOfListProven(atTrackBottom = true, foundNewEntries = overlap < sameRowsNextFrame.size, entriesDetected = true))
        }
    }

    @Nested
    @DisplayName("runFrameOverlapRetries")
    inner class FrameOverlapRetries {
        @Test
        fun `retries only overlapping rows accepted by shouldRetryOverlap and ignores new rows`() {
            val entries = listOf("row0", "row1", "row2", "row3")
            val keys = listOf("Professor of Curvature", "Victoria por plancha", "Swinging Maestro", "Corner Adept")
            val inspected = mutableListOf<Pair<String, String>>()
            val retried = mutableListOf<String>()

            val earlyExit =
                runFrameOverlapRetries(
                    entries = entries,
                    keys = keys,
                    skipCount = 2,
                    shouldRetryOverlap = { entry, key ->
                        inspected.add(entry to key)
                        key == "Victoria por plancha"
                    },
                    onEntry = { entry ->
                        retried.add(entry)
                        false
                    },
                )

            assertFalse(earlyExit)
            assertEquals(listOf("row0" to "Professor of Curvature", "row1" to "Victoria por plancha"), inspected)
            assertEquals(listOf("row1"), retried)
        }

        @Test
        fun `returns true and stops immediately when onEntry requests early exit`() {
            val entries = listOf("row0", "row1", "row2")
            val keys = listOf("A", "B", "C")
            val retried = mutableListOf<String>()

            val earlyExit =
                runFrameOverlapRetries(
                    entries = entries,
                    keys = keys,
                    skipCount = 3,
                    shouldRetryOverlap = { _, _ -> true },
                    onEntry = { entry ->
                        retried.add(entry)
                        entry == "row0"
                    },
                )

            assertTrue(earlyExit)
            assertEquals(listOf("row0"), retried)
        }

        @Test
        fun `does nothing when callback is null or skipCount is zero and process wires helper`() {
            val retried = mutableListOf<String>()
            assertFalse(runFrameOverlapRetries(listOf("row0"), listOf("A"), skipCount = 1, shouldRetryOverlap = null) { retried.add(it); false })
            assertFalse(runFrameOverlapRetries(listOf("row0"), listOf("A"), skipCount = 0, shouldRetryOverlap = { _, _ -> true }) { retried.add(it); false })
            assertTrue(retried.isEmpty())

            var dir: java.io.File? = java.io.File(System.getProperty("user.dir") ?: ".").absoluteFile
            val rel = "android/app/src/main/java/com/steve1316/uma_android_automation/utils/ScrollList.kt"
            while (dir != null && !java.io.File(dir, rel).isFile) dir = dir.parentFile
            val src = java.io.File(dir ?: throw AssertionError("$rel not found"), rel).readText().replace("\r\n", "\n")
            val processBody = src.substringAfter("fun process(")
            val helperIdx = processBody.indexOf("runFrameOverlapRetries(")
            val newEntriesIdx = processBody.indexOf("for (i in skipCount until currentFrameEntries.size)")
            assertTrue(helperIdx in 0 until newEntriesIdx)
            val helperCall = processBody.substring(helperIdx, newEntriesIdx)
            assertTrue(helperCall.contains("shouldRetryOverlap = shouldRetryOverlap"))
            assertTrue(helperCall.contains("skipCount = skipCount"))
            assertTrue(helperCall.contains("lastTermination = ScanTermination.TIMED_OUT_PARTIAL"))
            assertTrue(helperCall.contains("if (overlapExitedEarly) return true"))
        }
    }

    @Nested
    @DisplayName("rescueMissingAnchorBoxes")
    inner class RescueMissingAnchorBoxes {
        private val listBbox = BoundingBox(x = 23, y = 600, w = 997, h = 950)

        @Test
        fun `rescues buyable skill row dropped by rectangle detection without duplicating covered rows`() {
            val detectedRects =
                listOf(
                    BoundingBox(x = 35, y = 840, w = 970, h = 210),
                    BoundingBox(x = 35, y = 1065, w = 970, h = 210),
                )
            val anchors =
                listOf(
                    // Missed "Ready to evolve!" top card whose ribbon touched y<=0 or broke approxPolyDP.
                    Point(950.0, 720.0),
                    // Already covered by rect 0.
                    Point(950.0, 945.0),
                    // Missed middle card.
                    Point(950.0, 1380.0),
                    // Partially clipped at bottom edge (<45px margin): wait for next scroll frame.
                    Point(950.0, 1525.0),
                )
            val rescued =
                ScrollList.rescueMissingAnchorBoxes(
                    detectedRects = detectedRects,
                    anchorPoints = anchors,
                    bboxNoScrollbar = listBbox,
                    frameHeight = 1920,
                    anchorOffsetFromTop = 114,
                    rescuedHeight = 236,
                    edgeMarginY = 45,
                )
            assertEquals(2, rescued.size)
            assertEquals(BoundingBox(x = 23, y = 606, w = 997, h = 236), rescued[0])
            assertEquals(BoundingBox(x = 23, y = 1266, w = 997, h = 236), rescued[1])
        }

        @Test
        fun `deduplicates nearby anchor hits on the same row`() {
            val rescued =
                ScrollList.rescueMissingAnchorBoxes(
                    detectedRects = emptyList(),
                    anchorPoints = listOf(Point(948.0, 720.0), Point(952.0, 726.0)),
                    bboxNoScrollbar = listBbox,
                    frameHeight = 1920,
                    anchorOffsetFromTop = 114,
                    rescuedHeight = 236,
                    edgeMarginY = 45,
                )
            assertEquals(1, rescued.size)
            assertEquals(606, rescued[0].y)
        }

        @Test
        fun `asymmetric interior margins reject top-clipped and bottom-clipped edge rows while rescuing interior cards`() {
            val rescued =
                ScrollList.rescueMissingAnchorBoxes(
                    detectedRects = listOf(BoundingBox(x = 23, y = 930, w = 997, h = 230)),
                    anchorPoints =
                        listOf(
                            // Top-clipped row (Alt log: point.y=680 on list.y=600 -> entryY=566 above header): reject.
                            Point(950.0, 680.0),
                            // Full top interior row (point.y=720 -> entryY=606 inside list): rescue.
                            Point(950.0, 720.0),
                            // Already covered by rect.
                            Point(950.0, 1045.0),
                            // Bottom-clipped row (Main log: point.y=1490 on list bottom 1550 -> entryY=1376): reject.
                            Point(950.0, 1490.0),
                        ),
                    bboxNoScrollbar = listBbox,
                    frameHeight = 1920,
                    anchorOffsetFromTop = 114,
                    rescuedHeight = 236,
                    edgeMarginY = 45,
                    topEdgeMarginY = 100,
                    bottomEdgeMarginY = 108,
                )
            assertEquals(1, rescued.size)
            assertEquals(BoundingBox(x = 23, y = 606, w = 997, h = 236), rescued[0])
        }

        @Test
        fun `computeScrollStartY ignores bottom-clipped overflow entries and clamps to viewport`() {
            val entries =
                listOf(
                    BoundingBox(x = 23, y = 700, w = 997, h = 230),
                    BoundingBox(x = 23, y = 1150, w = 997, h = 230),
                    // Overflowing bottom-clipped card extending to y=1616 past listBottom=1550.
                    BoundingBox(x = 23, y = 1380, w = 997, h = 236),
                )
            assertEquals(1150.0, ScrollList.computeScrollStartY(entries, listBbox, avgEntryHeight = 232))
            // Even when only an overflowing entry exists, start Y is clamped to listBottom - avgEntryHeight.
            assertEquals(1318.0, ScrollList.computeScrollStartY(listOf(entries.last()), listBbox, avgEntryHeight = 232))
        }

        @Test
        fun `computeScrollEndY caps 3-row top-frame swipe travel while preserving full 2-card interior cadence`() {
            // Exact Zenno/Brian Career-End skill list geometry: list=(11,701,1036x841), entryHeight=250 (278px pitch).
            // Frame 1 fits 3 full rows (732..984, 1011..1261, 1289..1539), startY=1289.
            // Uncapped rawEndY=451 produced an 838px swipe that jumped Row 3 ("Refraction Arc") past y=701;
            // the 2.65x cap (662px swipe -> ~555px actual scroll after ~100px drag slop) lands Card 3 centered at y~1012.
            val skillListBbox = BoundingBox(x = 11, y = 701, w = 1036, h = 841)
            assertEquals(null, ScrollListEntryDetectionConfig().maxScrollStepRows)
            assertEquals(451, ScrollList.computeScrollEndY(1289.0, skillListBbox, entryHeight = 250))
            assertEquals(1917, ScrollList.computeScrollEndY(800.0, skillListBbox, entryHeight = 250, bScrollBottomToTop = true))
            val frame1EndY = ScrollList.computeScrollEndY(1289.0, skillListBbox, entryHeight = 250, maxStepRows = 2.65)
            assertEquals(627, frame1EndY)
            assertEquals(662, 1289 - frame1EndY)

            // Interior 2-row frames stay at exact 2.00 cards/swipe (~621-662px) instead of crawling at 1.57 cards/swipe.
            val frame2Low = ScrollList.computeScrollEndY(1072.0, skillListBbox, entryHeight = 250, maxStepRows = 2.65)
            assertEquals(451, frame2Low)
            val frame2High = ScrollList.computeScrollEndY(1120.0, skillListBbox, entryHeight = 250, maxStepRows = 2.65)
            assertEquals(458, frame2High)

            // Unknown entryHeight preserves legacy behavior.
            assertEquals(701, ScrollList.computeScrollEndY(1120.0, skillListBbox, entryHeight = 0, bScrollBottomToTop = false))

            // Bottom-to-top scroll caps travel symmetrically.
            val upEndY = ScrollList.computeScrollEndY(800.0, skillListBbox, entryHeight = 250, bScrollBottomToTop = true, maxStepRows = 2.65)
            assertEquals(1462, upEndY)
        }

        @Test
        fun `process reuses post-scroll capture and scrollbar across iterations and avoids redundant double settle`() {
            assertEquals(0.1, POST_SCROLL_SETTLE_DELAY_S, 1e-9)
            var dir: java.io.File? = java.io.File(System.getProperty("user.dir") ?: ".").absoluteFile
            val rel = "android/app/src/main/java/com/steve1316/uma_android_automation/utils/ScrollList.kt"
            while (dir != null && !java.io.File(dir, rel).isFile) dir = dir.parentFile
            val src = java.io.File(dir ?: throw AssertionError("$rel not found"), rel).readText().replace("\r\n", "\n")
            val processBody = src.substringAfter("fun process(")
            assertTrue(processBody.contains("game.wait(POST_SCROLL_SETTLE_DELAY_S, skipWaitingForLoading = true)"))
            assertTrue(processBody.contains("val postScrollBitmap: Bitmap = game.imageUtils.getSourceBitmap()"))
            assertTrue(processBody.contains("getListScrollBarBoundingRegion(postScrollBitmap)"))
            assertTrue(processBody.contains("hasPrecomputedScrollBar = usePreCaptured && hasInitialScrollBar"))
            assertTrue(processBody.contains("if (!escalatedThisIteration)"))
        }
    }
}
