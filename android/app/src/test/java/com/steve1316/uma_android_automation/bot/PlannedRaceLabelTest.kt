package com.steve1316.uma_android_automation.bot

import com.steve1316.uma_android_automation.bot.PlannedRaceRoutingTest.SelectableList
import com.steve1316.uma_android_automation.bot.Racing.LookupTier
import com.steve1316.uma_android_automation.utils.reconcileExtraRaceFans
import net.ricecode.similarity.JaroWinklerStrategy
import net.ricecode.similarity.StringSimilarityServiceImpl
import org.json.JSONObject
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.opencv.core.Point
import java.io.File

/** A misread race list label confirms a planned race only on the track, at the distance and on the surface it shows. */
@DisplayName("Planned race label course")
class PlannedRaceLabelTest {
    private fun repoFile(relative: String): File {
        var dir: File? = File(System.getProperty("user.dir") ?: ".").absoluteFile
        repeat(8) {
            val candidate = File(dir, relative)
            if (candidate.isFile) return candidate
            dir = dir?.parentFile
        }
        throw AssertionError("$relative not found from the test working directory")
    }

    private val races: List<Racing.RaceData> by lazy {
        val all = JSONObject(repoFile("src/data/races.json").readText())
        all.keys().asSequence().map { all.getJSONObject(it) }.map {
            Racing.RaceData(
                it.getString("name"),
                it.getString("grade"),
                it.getInt("fans"),
                it.getString("nameFormatted"),
                it.getString("terrain"),
                it.getString("distanceType"),
                it.getInt("turnNumber"),
            )
        }.toList()
    }

    /** The database lookup without its venue step: an exact label of the turn, else the turn's most similar labels from 0.7 on. */
    private fun lookup(
        turn: Int,
        label: String,
    ): Pair<List<Racing.RaceData>, LookupTier> {
        val name = Racing.canonicalizeRaceLabelForLookup(label)
        val ofTurn = races.filter { it.turnNumber == turn }
        val exact = ofTurn.filter { it.nameFormatted == name }
        if (exact.isNotEmpty()) return exact to LookupTier.EXACT
        val similarity = StringSimilarityServiceImpl(JaroWinklerStrategy())
        val scored = ofTurn.map { it to similarity.score(name, it.nameFormatted) }.filter { it.second >= 0.7 }
        val best = scored.maxOfOrNull { it.second } ?: return emptyList<Racing.RaceData>() to LookupTier.NONE
        return scored.filter { it.second == best }.map { it.first } to LookupTier.FUZZY
    }

    private fun plain(
        turn: Int,
        label: String,
    ): List<String> = lookup(turn, label).first.map { it.name }

    private fun confirmed(
        turn: Int,
        label: String,
    ): List<String> = lookup(turn, label).let { (matches, tier) -> Racing.matchesOnLabelCourse(label, matches, tier, races.filter { it.turnNumber == turn }).map { it.name } }

    @Test
    fun `a misread 1400m row does not confirm the 1600m race of its track`() {
        val label = "Kyoto Tuf 1400m (Sprint) Right / Outer"
        assertEquals(listOf("Daily Hai Junior Stakes"), plain(21, label), "the similarity alone picks the 1600m race")
        assertEquals(emptyList<String>(), confirmed(21, label))
        // The clean labels of both rows still name their own race.
        assertEquals(listOf("Fantasy Stakes"), confirmed(21, "Kyoto Turf 1400m (Sprint) Right / Outer"))
        assertEquals(listOf("Daily Hai Junior Stakes"), confirmed(21, "Kyoto Turf 1600m (Mile) Right / Outer"))
    }

    @Test
    fun `misreads at the right distance keep confirming their race`() {
        // Each misread with the label of the race it stands for.
        val reads =
            listOf(
                Triple(16, "Nigata Turf 1600m (Mile) Left / Outer", "Niigata Turf 1600m (Mile) Left / Outer"),
                Triple(39, "Nigata Turf 1600m (Mile) Left / Outer", "Niigata Turf 1600m (Mile) Left / Outer"),
                Triple(41, "Nigata Turf 2000m (Med) Left / Outer", "Niigata Turf 2000m (Med) Left / Outer"),
                Triple(57, "Nigata Turf 1600m (Mile) Left / Outer", "Niigata Turf 1600m (Mile) Left / Outer"),
                Triple(57, "Nigata Turf 2000m (Med) Left / Outer", "Niigata Turf 2000m (Med) Left / Outer"),
                Triple(65, "Nigata Turf 2000m (Med) Left / Outer", "Niigata Turf 2000m (Med) Left / Outer"),
                Triple(44, "Niigata Turf 1000m (Sprint) Stretch", "Niigata Turf 1000m (Sprint) Left"),
                Triple(44, "Nigata Turf 1000m (Sprint) Stretch", "Niigata Turf 1000m (Sprint) Left"),
                Triple(58, "Nigata Turf 1000m (Sprint) Stretch", "Niigata Turf 1000m (Sprint) Left"),
                Triple(63, "Nigata Turf 1600m (Mile) Left / Outer", "Niigata Turf 1600m (Mile) Left / Outer"),
                Triple(68, "Nigata Turf 1000m (Sprint) Stretch", "Niigata Turf 1000m (Sprint) Left"),
                Triple(17, "Kokura Turf 1200m (Sprint)' Right", "Kokura Turf 1200m (Sprint) Right"),
                Triple(22, "Tokyo Tuf 1800m (Mile) Left", "Tokyo Turf 1800m (Mile) Left"),
                Triple(22, "Kyoto Iurt 2000m Med) Right / Inner", "Kyoto Turf 2000m (Med) Right / Inner"),
                Triple(19, "Nyoto Iurt 1400m (print RIgt / UUter", "Kyoto Turf 1400m (Sprint) Right / Outer"),
                Triple(21, "Kyoto Turt 1600m (Mile) Right / Outer", "Kyoto Turf 1600m (Mile) Right / Outer"),
                Triple(21, "Kyoto Turt 160Om (Mile) Right / Outer", "Kyoto Turf 1600m (Mile) Right / Outer"),
                Triple(52, "Kyoto Tuf 1400m (Sprint) Right / Outer", "Kyoto Turf 1400m (Sprint) Right / Outer"),
                Triple(54, "Chukyo Turf 1200m (Sprin Left", "Chukyo Turf 1200m (Sprint) Left"),
                Triple(57, "Tokyo Tuf 1400m (Sprint) Left", "Tokyo Turf 1400m (Sprint) Left"),
            )
        for ((turn, read, label) in reads) {
            val expected = races.filter { it.turnNumber == turn && it.nameFormatted == label }.map { it.name }
            assertTrue(expected.isNotEmpty(), "$label is not a race of turn $turn")
            assertEquals(expected, confirmed(turn, read), "turn $turn: $read")
        }
    }

    @Test
    fun `misreads that landed on another distance no longer do`() {
        val reads =
            listOf(
                18 to "Nakayama Tuf 1200m (Sprint) Right / Outer",
                37 to "Chukyo Turt 1200m (Sprint) Left",
                16 to "Nigata Turf 1800m (Mile) Left / Outer",
                19 to "Tokyo Turf 2000m (Med) Left",
                18 to "Nakayama Turf 1800m (Mile) Right / Inner",
            )
        for ((turn, read) in reads) {
            assertTrue(plain(turn, read).isNotEmpty(), "turn $turn: $read should match something by similarity alone")
            assertEquals(emptyList<String>(), confirmed(turn, read), "turn $turn: $read")
        }
    }

    @Test
    fun `a similar label without a readable distance confirms nothing`() {
        for ((turn, read) in listOf(21 to "Kyoto Turt T600m (Mile) RIght / Outer", 56 to "Fukushima Turt 18B00m (Mile) Right")) {
            assertTrue(plain(turn, read).isNotEmpty(), "turn $turn: $read should match something by similarity alone")
            assertEquals(emptyList<String>(), confirmed(turn, read), "turn $turn: $read")
        }
    }

    @Test
    fun `a misread Turf row names the Turf race and never the Dirt race of its track and distance`() {
        val label = "Nakayama Turt 1200m (Sprint) Right / Outer"
        assertEquals(listOf("January Stakes"), plain(49, label), "the similarity alone picks the Dirt race")
        assertEquals(listOf("Carbuncle Stakes"), confirmed(49, label))
        assertEquals(listOf("January Stakes"), confirmed(49, "Nakayama Dir 1200m (Sprint) Right"))
    }

    @Test
    fun `a label of another track does not confirm a race with the same distance and surface`() {
        val label = "Kawasaki Dirt 1600m (Mile, Left"
        assertEquals(listOf("Musashino Stakes"), plain(45, label), "the similarity alone picks the race in Tokyo")
        assertEquals(emptyList<String>(), confirmed(45, label))
        assertEquals(listOf("Musashino Stakes"), confirmed(45, "Tokyo Dirt 1600m (Mile, Left"))
    }

    @Test
    fun `an unclear surface word names nothing only where the track runs both surfaces at that distance`() {
        val both = "Nakayama Iurt 1200m (Sprint) Right / Outer"
        assertEquals(listOf("January Stakes"), plain(49, both))
        assertEquals(emptyList<String>(), confirmed(49, both))
        assertEquals(plain(22, "Kyoto Iurt 2000m (Med) Right / Inner"), confirmed(22, "Kyoto Iurt 2000m (Med) Right / Inner"))
    }

    @Test
    fun `a clear surface the track does not run at that distance names nothing`() {
        val label = "Kyoto Dirt 2000m (Med) Right / Inner"
        assertTrue(plain(22, label).isNotEmpty())
        assertEquals(emptyList<String>(), confirmed(22, label))
    }

    @Test
    fun `exact and venue matches are never filtered`() {
        // A venue match keeps the tier EXACT although its label can show another distance than the race's usual course.
        val classic = races.filter { it.turnNumber == 45 && it.name == "JBC Classic" }
        assertEquals(1, classic.size)
        assertEquals(classic, Racing.matchesOnLabelCourse("Kawasaki Dirt 2100m (Med) Left", classic, LookupTier.EXACT, races))
        assertEquals(emptyList<Racing.RaceData>(), Racing.matchesOnLabelCourse("Kawasaki Dirt 2100m (Med Left", classic, LookupTier.FUZZY, races))
    }

    /** The two races of every turn that share a race list label. */
    private val sharedLabelPairs: List<List<Racing.RaceData>> by lazy { races.groupBy { it.turnNumber to it.nameFormatted }.values.filter { it.size > 1 } }

    /** Fans as the list read returns them: clean, with the plus sign read as a 4, with one stray digit, with both. */
    private val fansReads: List<(Racing.RaceData) -> String> = listOf({ "+${it.fans}" }, { "4${it.fans}" }, { "${it.fans}2" }, { "4${it.fans}3" })

    /** The turn's other races as filler around [first] and [second], which sit [apart] rows from each other. */
    private fun turnList(
        first: Racing.RaceData,
        second: Racing.RaceData,
        apart: Int,
    ): List<String> = List(2) { "filler $it" } + first.name + List(apart - 1) { "filler ${it + 2}" } + second.name + List(2) { "filler ${it + 9}" }

    /**
     * processSmartRacing's planned race search on a simulated list, without its extra swipe for races with equal fans. Returns the race that is then entered,
     * or null when the turn goes on without one. [fansText] is the fans text of the selected row on the n-th read.
     */
    private fun enter(
        planned: Racing.RaceData,
        list: SelectableList,
        fansText: (race: Racing.RaceData, read: Int) -> String = { race, _ -> "4${race.fans}2" },
    ): String? {
        val ofTurn = races.filter { it.turnNumber == planned.turnNumber }
        var otherRaceSelected = false
        var fansReads = 0

        fun matches(row: String) = ofTurn.find { it.name == row }?.let { lookup(planned.turnNumber, it.nameFormatted).first }.orEmpty()

        fun findPlannedRow(): Point? {
            val view = list.view()
            val rows = Racing.rowsBesides(list.bracket()?.takeIf { otherRaceSelected }?.let { Racing.selectedRowAnchor(it) }, view.map { it.first })
            return view.find { (at, row) -> at in rows && matches(row).any { it.name == planned.name } }?.first
        }

        fun readSelection(): Pair<Point, Racing.Companion.MandatoryTappedRaceResolution>? {
            val row = Racing.selectedRowAnchor(list.bracket() ?: return null)
            val tapped = matches(list.selectedName())
            if (tapped.none { it.name == planned.name }) return null
            val fans =
                if (tapped.size > 1) {
                    reconcileExtraRaceFans(fansText(ofTurn.first { it.name == list.selectedName() }, ++fansReads), tapped.mapTo(mutableSetOf()) { it.fans })
                } else {
                    null
                }
            if (!Racing.fansNameARace(tapped, fans)) return null
            return row to Racing.resolveMandatoryTappedRace(planned.turnNumber, tapped, LookupTier.EXACT, fans)
        }

        fun select(): Boolean? {
            val resolved = Racing.selectPlannedRow(1623.0, ::findPlannedRow, {}, list::scroll, list::tap, ::readSelection)
            val isOtherRace = resolved != null && resolved.matches.none { it.name == planned.name }
            if (isOtherRace && !otherRaceSelected) {
                otherRaceSelected = true
                return null
            }
            return !(resolved == null || isOtherRace)
        }

        Racing.pageThroughRaceList(list.view(), scrollDown = {
            list.scroll(true)
            list.view()
        }) { _, _ ->
            if (findPlannedRow() != null) {
                (select() ?: if (findPlannedRow() != null) select() else null)?.let { return if (it) list.selectedName() else null }
            }
        }
        return null
    }

    @Test
    fun `only one pair of races shares its label and its fans`() {
        assertEquals(13, sharedLabelPairs.size)
        assertTrue(sharedLabelPairs.all { it.size == 2 })
        assertEquals(listOf(listOf("Akamatsu Sho", "Begonia Sho")), sharedLabelPairs.filter { (a, b) -> a.fans == b.fans }.map { pair -> pair.map { it.name }.sorted() })
    }

    @Test
    fun `the planned one of two races on one course is entered, in either order, near or pages apart`() {
        var cases = 0
        for (pair in sharedLabelPairs.filter { (a, b) -> a.fans != b.fans }) {
            for ((planned, other) in listOf(pair, pair.reversed())) {
                for (apart in 1..5) {
                    for (read in fansReads) {
                        for (rows in listOf(turnList(planned, other, apart), turnList(other, planned, apart))) {
                            val list = SelectableList(rows)
                            assertEquals(planned.name, enter(planned, list, { race, _ -> read(race) }), "turn ${planned.turnNumber}, $rows")
                            assertTrue(list.taps.size <= 2, "$rows: ${list.taps}")
                            cases++
                        }
                    }
                }
            }
        }
        assertEquals(12 * 2 * 5 * 4 * 2, cases)
    }

    private fun race(
        turn: Int,
        name: String,
    ): Racing.RaceData = races.first { it.turnNumber == turn && it.name == name }

    private val derby by lazy { race(34, "Tokyo Yushun (Japanese Derby)") }
    private val oaks by lazy { race(34, "Japanese Oaks") }

    @Test
    fun `a planned Derby above or below the Oaks is never entered as the Oaks`() {
        val below = SelectableList(listOf(oaks.name, derby.name))
        assertEquals(derby.name, enter(derby, below))
        assertEquals(2, below.taps.size, "the Oaks row was tapped first and left")
        val above = SelectableList(listOf(derby.name, oaks.name))
        assertEquals(derby.name, enter(derby, above))
        assertEquals(1, above.taps.size)
        // Only the other race is listed.
        assertNull(enter(derby, SelectableList(listOf(oaks.name, "filler"))))
    }

    @Test
    fun `unreadable fans are read again and never confirm a race`() {
        val rows = listOf(oaks.name, derby.name)
        assertEquals(derby.name, enter(derby, SelectableList(rows), { race, read -> if (read in 1..3) "" else "4${race.fans}2" }))
        for (text in listOf("", "4", "12345")) {
            assertNull(enter(derby, SelectableList(rows), { _, _ -> text }), text)
            assertNull(enter(derby, SelectableList(rows.reversed()), { _, _ -> text }), text)
        }
    }

    @Test
    fun `two rows that both read as the other race end the search after two taps`() {
        val list = SelectableList(turnList(derby, oaks, 1))
        assertNull(enter(derby, list, { _, _ -> "${oaks.fans}" }))
        assertEquals(2, list.taps.size)
    }

    @Test
    fun `a dead tap on the second row does not confirm the first`() {
        assertEquals(derby.name, enter(derby, SelectableList(listOf(oaks.name, derby.name), deadTaps = setOf(2))))
        assertNull(enter(derby, SelectableList(listOf(oaks.name, derby.name), deadTaps = setOf(2, 3))))
    }

    @Test
    fun `races with the same label and fans keep the first row, read or not`() {
        val (first, second) = sharedLabelPairs.single { (a, b) -> a.fans == b.fans }
        for (planned in listOf(first, second)) {
            for (text in listOf("+1000", "")) {
                val list = SelectableList(listOf("filler", first.name, second.name))
                assertEquals(first.name, enter(planned, list, { _, _ -> text }))
                assertEquals(1, list.taps.size)
            }
        }
    }

    @Test
    fun `a race with a label of its own is confirmed without a fans read`() {
        val own = races.groupBy { it.turnNumber to it.nameFormatted }.values.mapNotNull { it.singleOrNull() }
        assertTrue(own.size > 200, "${own.size}")
        for (planned in own) {
            assertTrue(Racing.fansNameARace(listOf(planned), null))
            val list = SelectableList(listOf("filler 1", "filler 2", "filler 3", planned.name, "filler 4"))
            assertEquals(planned.name, enter(planned, list, { _, _ -> throw AssertionError("fans read for ${planned.name}") }))
            assertEquals(1, list.taps.size)
        }
    }

    @Test
    fun `the fans check is wired into the planned race search`() {
        val racing = repoFile("android/app/src/main/java/com/steve1316/uma_android_automation/bot/Racing.kt").readText().replace("\r\n", "\n")
        val search = racing.substringAfter("private fun processSmartRacing(").substringBefore("if (currentRaces.isEmpty()) {")
        val order =
            listOf(
                "if (otherRaceSelected) IconRaceListSelectionBracketBottomRight.findImageWithBitmap(game.imageUtils, frame, confidence = SELECTION_BRACKET_CONFIDENCE) else null",
                "rowsBesides(bracket?.let { selectedRowAnchor(it) }, rows)",
                "if (!fansNameARace(tappedMatches, observedFans)) return null\n                return selectedRow to resolveMandatoryTappedRace(",
                "val isOtherRace = resolved != null && resolved.matches.none { it.name == mandatoryExtraRaceData.name }",
                "if (isOtherRace && !otherRaceSelected) {\n                    otherRaceSelected = true",
                "return null",
                "if (resolved == null || isOtherRace) {",
                "return false",
                "val hasEqualFanVariants = raceVariants.size > 1 && raceVariants.distinctBy { it.fans }.size == 1",
                "if (otherRaceSelected) findPlannedRow() else findRaceLocationByName(",
                "if (hasEqualFanVariants && scrollAttempt == 0) {",
                "(selectMandatoryRace() ?: if (findPlannedRow() != null) selectMandatoryRace() else null)?.let { return it }",
            ).map { it to search.indexOf(it) }
        assertTrue(order.all { it.second >= 0 }, "${order.filter { it.second < 0 }}")
        assertFalse(search.contains("resolved.displayName, resolved.grade"), "the race line names the planned race only")
    }

    @Test
    fun `the search and the proof of a planned race both use the course rule`() {
        val racing = repoFile("android/app/src/main/java/com/steve1316/uma_android_automation/bot/Racing.kt").readText()
        val search = racing.substringAfter("private fun processSmartRacing(").substringBefore("if (currentRaces.isEmpty()) {")
        val planned = Regex("""findRaceLocationByName\((.*)\)""").findAll(search).map { it.groupValues[1] }.toList()
        assertEquals(3, planned.size)
        assertTrue(planned.all { it.endsWith("onLabelCourse = true") }, "$planned")
        assertEquals(1, Regex("""matchesOnLabelCourse\(selectedName, lookup, tappedLookupTier, racesOnTurn\(\)\)""").findAll(search).count())
        // The other searches keep their lookup as it is.
        assertEquals(3, Regex("""onLabelCourse = true""").findAll(racing).count())
    }
}
