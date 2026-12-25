package com.steve1316.uma_android_automation.bot

import com.steve1316.uma_android_automation.bot.Racing.Companion.usesSmartRacing
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.opencv.core.Point
import java.io.File

/**
 * A mandatory planned race is entered by name (smart racing's by-name search) whatever the fan-farming setting says; the standard picker
 * never looks for it and once raced American JCC and Nakayama Kinen over a planned Tokai Stakes and February Stakes with fan farming off.
 */
@DisplayName("Planned race routing and standard-tail name read")
class PlannedRaceRoutingTest {
    private fun route(
        fanOrGoalPts: Boolean = false,
        trophy: Boolean = false,
        planned: Boolean = false,
        fanEmergency: Boolean = false,
        racingPlan: Boolean = true,
        farmingFans: Boolean = false,
        forceRacing: Boolean = false,
        junior: Boolean = false,
    ): Boolean = usesSmartRacing(fanOrGoalPts, trophy, planned, fanEmergency, racingPlan, farmingFans, forceRacing, junior)

    @Test
    fun `a planned race is searched by name with fan farming off`() {
        assertTrue(route(planned = true, farmingFans = false))
        // Control: the same settings without a planned race keep the standard picker.
        assertFalse(route(planned = false, farmingFans = false))
    }

    @Test
    fun `a planned race is searched by name with fan farming on`() {
        assertTrue(route(planned = true, farmingFans = true))
    }

    @Test
    fun `force racing keeps the standard picker ahead of a planned race`() {
        // Force racing overrides every other racing setting and must race every turn; the by-name search skips the turn when the planned race is missing.
        assertFalse(route(planned = true, farmingFans = true, forceRacing = true))
        assertFalse(route(planned = true, farmingFans = false, forceRacing = true))
        assertFalse(route(planned = true, forceRacing = true, junior = true))
        assertFalse(route(farmingFans = true, forceRacing = true))
    }

    @Test
    fun `a fan emergency keeps the old rule ahead of a planned race`() {
        // Fan farming off: the standard picker admits single-star rows and scrolls, so an unmet fan goal is not lost to a planned race the search misses.
        assertFalse(route(planned = true, fanEmergency = true, farmingFans = false))
        assertFalse(route(planned = true, fanEmergency = true, junior = true))
        // Fan farming on: the planned race was already searched by name during an emergency, and still is.
        assertTrue(route(planned = true, fanEmergency = true, farmingFans = true))
        // Control: the emergency alone does not change the no-plan rule.
        assertFalse(route(fanEmergency = true, farmingFans = false))
    }

    @Test
    fun `a planned Junior Year race is searched by name, plain smart racing still waits for Classic`() {
        assertTrue(route(planned = true, junior = true))
        assertTrue(route(planned = true, farmingFans = true, junior = true))
        assertFalse(route(farmingFans = true, junior = true))
    }

    @Test
    fun `fan and goal-points requirements keep the standard picker ahead of the plan`() {
        assertFalse(route(fanOrGoalPts = true, planned = true, farmingFans = true))
        assertFalse(route(fanOrGoalPts = true, planned = true, junior = true))
        assertFalse(route(fanOrGoalPts = true, trophy = true, planned = true))
    }

    @Test
    fun `a trophy requirement keeps its own year rule ahead of the plan`() {
        assertTrue(route(trophy = true, planned = true))
        assertFalse(route(trophy = true, planned = true, junior = true))
    }

    @Test
    fun `without a racing plan only a trophy requirement uses smart racing`() {
        assertFalse(route(racingPlan = false, farmingFans = true))
        assertTrue(route(racingPlan = false, trophy = true))
    }

    @Test
    fun `the plan is dropped while a goal requirement is active, so it never outranks one`() {
        val handle = racingSource().substringAfter("private fun handleExtraRace(").substringBefore("val aptitudesMatch")
        assertTrue(
            Regex(
                """if \(fanRequirementForcesRace \|\| hasTrophyRequirement \|\| hasInsufficientGoalRacePtsRequirement\) \{\s*Pair\(null, null\)\s*\} else \{\s*findMandatoryExtraRaceForCurrentTurn\(\)""",
            ).containsMatchIn(handle),
        )
    }

    // The standard multi-row tail runs on a device, so its name read is pinned in source. extractRaceName's crop (x -455, width 585) is calibrated for the
    // prediction anchor (x 881 at 1080 wide); from the selection bracket (x ~1019) it ends at 1149 and every attempt is rejected, so the pick read "".

    @Test
    fun `the standard tail reads the picked row's name from its prediction anchor`() {
        val tail = racingSource().substringAfter("private fun processStandardRacing(").substringBefore("private fun processGrandConcertForcedFanRace(")
        val reads = Regex("""extractRaceName\(([^)]*)\)""").findAll(tail).map { it.groupValues[1].trim() }.toList()
        assertTrue("filteredAnchors[index]" in reads, "tail reads: $reads")
        for (bracketPoint in listOf("filteredLocations", "extraRaceLocations", "selectedExtraRace", "target")) {
            assertFalse(reads.any { it.startsWith(bracketPoint) }, "extractRaceName fed a bracket point: $reads")
        }
        // The anchor list stays parallel to the bracket list and goes through the same goal-grade filter.
        assertTrue(Regex("""extraRaceLocations\.add\(selectedExtraRace\)\s*rowAnchors\.add\(anchor\.location\)""").containsMatchIn(tail))
        assertEquals(1, Regex("""filteredAnchors = goalIndices\.map \{ rowAnchors\[it] \}""").findAll(tail).count())
    }

    /** The race list as the bot saw it on a 1080-wide screen: rows 230 px apart from y 1196, about [swipePx] per swipe, and the last row at rest at y 1424. */
    private class RaceList(private val rows: List<String>, private val swipePx: Int = 180, private val lostSwipes: Set<Int> = emptySet(), private val failsAt: Int? = null) {
        private var offset = 0
        var swipes = 0

        fun page(): List<Pair<Int, String>> = rows.mapIndexed { i, name -> 1196 + 230 * i - offset to name }.filter { (y, _) -> y in 1100..1530 }

        fun swipe(): List<Pair<Int, String>>? {
            swipes++
            if (swipes == failsAt) return null
            if (swipes !in lostSwipes) offset = minOf(offset + swipePx, maxOf(1196 + 230 * (rows.size - 1) - 1424, 2))
            return page()
        }
    }

    /** Null when [target] was entered, else the number of pages read without finding it. */
    private fun pagesReadWithout(target: String, list: RaceList): Int? =
        Racing.pageThroughRaceList(list.page(), scrollDown = { list.swipe() }) { page, _ ->
            if (page.any { it.second == target }) return null
        }

    private val turn52 =
        listOf(
            "Nakayama Kinen",
            "February Stakes",
            "Kyoto Umamusume Stakes",
            "Diamond Stakes",
            "Kokura Daishoten",
            "Hankyu Hai",
            "Kitakyushu Tankyori Stakes",
            "Sobu Stakes",
        )

    @Test
    fun `a planned race is found on whichever page of the list it sits`() {
        for (race in turn52) assertNull(pagesReadWithout(race, RaceList(turn52)), race)
        // The fullest turns list 12 races; 160 px is below the shortest swipe seen in the logs.
        val fullTurn = (1..12).map { "race $it" }
        for (race in fullTurn) assertNull(pagesReadWithout(race, RaceList(fullTurn, swipePx = 160)), race)
    }

    @Test
    fun `an absent planned race ends the search at the end of the list`() {
        val long = RaceList(turn52)
        assertEquals(9, pagesReadWithout("Ocean Stakes", long))
        assertEquals(10, long.swipes, "8 swipes to the end and 2 that move nothing")

        val short = RaceList(turn52.take(2))
        assertEquals(2, pagesReadWithout("Ocean Stakes", short))
        assertEquals(3, short.swipes)
    }

    @Test
    fun `one lost swipe does not end the search`() {
        assertNull(pagesReadWithout("Hankyu Hai", RaceList(turn52, lostSwipes = setOf(1, 4))))
    }

    @Test
    fun `a failed scroll ends the search`() {
        val list = RaceList(turn52, failsAt = 4)
        assertEquals(4, pagesReadWithout("Hankyu Hai", list))
        assertEquals(4, list.swipes)
    }

    @Test
    fun `a list that never ends stops at the swipe limit`() {
        val list = RaceList((1..100).map { "race $it" })
        assertEquals(17, pagesReadWithout("Hankyu Hai", list))
        assertEquals(16, list.swipes)
    }

    @Test
    fun `the planned race search goes through the whole list and says when the race was not found`() {
        val search = racingSource().substringAfter("private fun processSmartRacing(").substringBefore("if (currentRaces.isEmpty()) {")
        assertTrue(search.contains("val pagesRead = pageThroughRaceList(predictionPoints, scrollDown = ::scrollToNextPage) {"), "no swipe limit of its own")
        assertTrue(search.contains("""Planned race \"${'$'}{mandatoryExtraRaceData.name}\" was not found in the race list (${'$'}pagesRead page(s) read)"""))
    }

    /**
     * The race list at 1080x1920 with its selection, as measured on captures: the list shows y 1027 to 1543, the Race button's center is at 1623, a name line starts
     * 105 px above the star, the bracket's center is 60 px below it, and the first row starts out selected. A tap outside the list or on [deadTaps] selects nothing.
     */
    internal class SelectableList(
        private val rows: List<String>,
        private var offset: Int = 0,
        private val swipePx: Int = 180,
        private val lostSwipes: Set<Int> = emptySet(),
        private val deadTaps: Set<Int> = emptySet(),
        private val unreadableProofs: Set<Int> = emptySet(),
        private val listTop: Int = 1027,
        private val firstRowY: Int = 1196,
        private val wrongRowTaps: Set<Int> = emptySet(),
        private val failedFinds: Set<Int> = emptySet(),
    ) {
        private val shown get() = listTop..1543
        private val lastOffset = maxOf(firstRowY + 230 * (rows.size - 1) - 1424, 0)
        var selected = 0
        var swipes = 0
        var taps = mutableListOf<Double>()
        var proofReads = 0
        var finds = 0
        var pauses = 0

        fun rowY(i: Int): Int = firstRowY + 230 * i - offset

        fun find(name: String): Point? =
            rows.indices.firstOrNull { rows[it] == name && rowY(it) - 105 in shown && rowY(it) in shown }?.let { Point(881.0, rowY(it).toDouble()) }

        /** Every row whose name and star are in the list, with its star anchor. */
        fun view(): List<Pair<Point, String>> = rows.indices.filter { rowY(it) - 105 in shown && rowY(it) in shown }.map { Point(881.0, rowY(it).toDouble()) to rows[it] }

        /** The selected row's bracket, or null when it is cut off. */
        fun bracket(): Point? = Point(1021.0, rowY(selected) + 60.0).takeIf { it.y - 24 >= listTop && it.y + 24 <= 1543 }

        fun selectedName(): String = rows[selected]

        fun scroll(down: Boolean): Boolean {
            swipes++
            if (swipes !in lostSwipes) offset = (offset + if (down) swipePx else -swipePx).coerceIn(0, lastOffset)
            return true
        }

        fun tap(at: Point) {
            taps += at.y
            // The tap library lands up to 23 px below the asked point.
            val y = at.y.toInt() + 23
            if (y !in shown || taps.size in deadTaps) return
            rows.indices.firstOrNull { y in rowY(it) - 130..rowY(it) + 80 }?.let { selected = if (taps.size in wrongRowTaps) it - 1 else it }
        }

        fun readSelection(planned: String): Pair<Point, String>? {
            proofReads++
            val bracket = bracket()
            if (proofReads in unreadableProofs || bracket == null) return null
            return if (rows[selected] == planned) Racing.selectedRowAnchor(bracket) to rows[selected] else null
        }

        fun select(planned: String): String? =
            Racing.selectPlannedRow(
                1623.0,
                findRow = { if (++finds in failedFinds) null else find(planned) },
                pause = { pauses++ },
                scroll = ::scroll,
                tap = ::tap,
                readSelection = { readSelection(planned) },
            )
    }

    @Test
    fun `a planned row cut off at the lower edge is brought into view before the tap`() {
        // Hankyu Hai's star read at y 1531 with its lower half outside the list: a tap there selected nothing and the preselected first row was raced.
        val offset = 1196 + 230 * 5 - 1531
        val control = SelectableList(turn52, offset)
        control.tap(requireNotNull(control.find("Hankyu Hai")))
        assertEquals("Nakayama Kinen", turn52[control.selected])

        val list = SelectableList(turn52, offset)
        assertEquals("Hankyu Hai", list.select("Hankyu Hai"))
        assertEquals("Hankyu Hai", turn52[list.selected])
        assertEquals(1, list.swipes)
        assertEquals(listOf(1351.0), list.taps)
    }

    @Test
    fun `every row is tapped only fully inside the list, wherever the search stopped`() {
        for (race in turn52) {
            for (offset in 0..1382 step 7) {
                val list = SelectableList(turn52, offset)
                if (list.find(race) == null) continue
                assertEquals(race, list.select(race), "$race at offset $offset")
                assertTrue(list.taps.single() in 1132.0..1453.0, "$race tapped at ${list.taps}")
                assertTrue(list.swipes <= 1, "$race at offset $offset took ${list.swipes} swipes")
            }
        }
    }

    @Test
    fun `the first and the last row need no swipe at the ends of the list`() {
        val top = SelectableList(turn52)
        assertEquals("Nakayama Kinen", top.select("Nakayama Kinen"))
        assertEquals(0, top.swipes)
        assertEquals(1, top.proofReads)

        val end = SelectableList(turn52, offset = 1382)
        assertEquals("Sobu Stakes", end.select("Sobu Stakes"))
        assertEquals(0, end.swipes)
        assertEquals(listOf(1424.0), end.taps)
    }

    @Test
    fun `a row cut off at the top edge is brought back down`() {
        // With the star at y 1131 the name line is just readable; at y 1100 it is cut and the row no longer reads.
        val readable = SelectableList(turn52, offset = 1196 + 230 * 3 - 1131, listTop = 1020)
        assertEquals("Diamond Stakes", readable.select("Diamond Stakes"))
        assertEquals(listOf(1311.0), readable.taps)

        val unreadable = SelectableList(turn52, offset = 1196 + 230 * 3 - 1100)
        assertNull(unreadable.find("Diamond Stakes"))
        assertEquals("Diamond Stakes", unreadable.select("Diamond Stakes"))
        assertEquals(listOf(1280.0), unreadable.taps)
    }

    @Test
    fun `the first row of a list that starts higher up is still selected`() {
        val list = SelectableList(turn52, listTop = 860, firstRowY = 1030)
        assertEquals("Nakayama Kinen", list.select("Nakayama Kinen"))
        assertEquals(listOf(1030.0), list.taps)
    }

    @Test
    fun `lost swipes never lead to a tap at the edge`() {
        val offset = 1196 + 230 * 5 - 1531
        val oneLost = SelectableList(turn52, offset, lostSwipes = setOf(1))
        assertEquals("Hankyu Hai", oneLost.select("Hankyu Hai"))
        assertEquals(listOf(1351.0), oneLost.taps)

        val allLost = SelectableList(turn52, offset, lostSwipes = (1..20).toSet())
        assertNull(allLost.select("Hankyu Hai"))
        assertEquals(emptyList<Double>(), allLost.taps)
        assertEquals(4, allLost.swipes)
    }

    @Test
    fun `a tap without effect is repeated once, then the race is refused`() {
        val second = SelectableList(turn52, deadTaps = setOf(1))
        assertEquals("February Stakes", second.select("February Stakes"))
        assertEquals(2, second.taps.size)

        val never = SelectableList(turn52, deadTaps = setOf(1, 2, 3, 4))
        assertNull(never.select("February Stakes"))
        assertEquals("Nakayama Kinen", turn52[never.selected])
        assertEquals(2, never.taps.size)
        assertEquals(8, never.proofReads)
    }

    @Test
    fun `a tap that selects another row is refused`() {
        assertNull(SelectableList(turn52, offset = 230, wrongRowTaps = setOf(1, 2)).select("Kyoto Umamusume Stakes"))
        assertEquals("Kyoto Umamusume Stakes", SelectableList(turn52, offset = 230, wrongRowTaps = setOf(1)).select("Kyoto Umamusume Stakes"))
    }

    @Test
    fun `a proof that reads late counts, one that never reads refuses the race`() {
        val late = SelectableList(turn52, unreadableProofs = setOf(1, 2, 3))
        assertEquals("February Stakes", late.select("February Stakes"))
        assertEquals(1, late.taps.size)

        assertNull(SelectableList(turn52, unreadableProofs = (1..20).toSet()).select("February Stakes"))
    }

    @Test
    fun `a name that reads as the planned race on another row than the tapped one is no proof`() {
        val far = { Point(881.0, 1427.0 - 230.0) to "February Stakes" }
        assertNull(Racing.selectPlannedRow(1623.0, { Point(881.0, 1427.0) }, {}, { true }, {}, far))
        val same = { Point(881.0, 1424.0) to "February Stakes" }
        assertEquals("February Stakes", Racing.selectPlannedRow(1623.0, { Point(881.0, 1427.0) }, {}, { true }, {}, same))
    }

    /** Hankyu Hai with its star at y 1396, as a swipe leaves a row that came into view from below; one swipe up pushes it out of the list. */
    private fun afterScroll(vararg failedFinds: Int) = SelectableList(turn52, offset = 1196 + 230 * 5 - 1396, failedFinds = failedFinds.toSet())

    @Test
    fun `a failed read is repeated before any swipe`() {
        for (failed in listOf(intArrayOf(1), intArrayOf(1, 2))) {
            val list = afterScroll(*failed)
            assertEquals("Hankyu Hai", list.select("Hankyu Hai"))
            assertEquals(listOf(1396.0), list.taps)
            assertEquals(0, list.swipes)
            assertEquals(failed.size, list.pauses)
        }
    }

    @Test
    fun `a read that fails after the row was brought into view is repeated too`() {
        val list = SelectableList(turn52, offset = 1196 + 230 * 5 - 1531, failedFinds = setOf(2))
        assertEquals("Hankyu Hai", list.select("Hankyu Hai"))
        assertEquals(listOf(1351.0), list.taps)
        assertEquals(1, list.swipes)
    }

    @Test
    fun `a row that never reads is given up after two repeats and the usual swipes`() {
        val list = afterScroll(*(1..40).toList().toIntArray())
        assertNull(list.select("Hankyu Hai"))
        assertEquals(emptyList<Double>(), list.taps)
        assertEquals(4, list.swipes)
        assertEquals(2, list.pauses)
        assertEquals(8, list.finds)
    }

    @Test
    fun `the selected row's anchor matches the captures`() {
        // Bracket center and star anchor of selected rows on captures of three different runs.
        for ((bracket, star) in listOf(Point(1019.0, 1255.0) to 1197.0, Point(1023.0, 1259.0) to 1197.0, Point(1019.0, 1220.0) to 1162.0, Point(1019.0, 1272.0) to 1214.0)) {
            val anchor = Racing.selectedRowAnchor(bracket)
            assertEquals(star, anchor.y, 3.0)
            assertEquals(881.0, anchor.x, 3.0)
        }
    }

    @Test
    fun `the proof reads bracket and name on one frame and is wired into the planned race selection`() {
        val search = racingSource().substringAfter("private fun processSmartRacing(").substringBefore("if (currentRaces.isEmpty()) {")
        assertTrue(search.contains("IconRaceListSelectionBracketBottomRight.findImageWithBitmap(game.imageUtils, frame, confidence = SELECTION_BRACKET_CONFIDENCE) ?: return null"))
        assertTrue(search.contains("val selectedName = game.imageUtils.extractRaceName(selectedRow, frame)"))
        assertTrue(search.contains("val tappedMatches = matchesOnLabelCourse(selectedName, lookup, tappedLookupTier, racesOnTurn())"))
        assertTrue(search.contains("if (tappedMatches.none { it.name == mandatoryExtraRaceData.name }) return null"))
        // The unselected corner that scores highest on the captures reads 0.82.
        assertTrue(Racing.SELECTION_BRACKET_CONFIDENCE in 0.85..0.95)
        assertEquals(1, Regex("""game\.tap\(""").findAll(search).count(), "one tap, inside selectPlannedRow")
    }

    private fun racingSource(): String = File(kotlinRoot(), "bot/Racing.kt").readText().replace("\r\n", "\n")

    private fun kotlinRoot(): File {
        var dir: File? = File(System.getProperty("user.dir") ?: ".")
        repeat(5) {
            val a = File(dir, "src/main/java/com/steve1316/uma_android_automation")
            if (a.isDirectory) return a
            val b = File(dir, "android/app/src/main/java/com/steve1316/uma_android_automation")
            if (b.isDirectory) return b
            dir = dir?.parentFile
        }
        error("Kotlin source root not found from ${System.getProperty("user.dir")}")
    }
}
