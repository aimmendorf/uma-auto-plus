package com.steve1316.uma_android_automation.bot

import com.steve1316.uma_android_automation.bot.Racing.LookupTier
import net.ricecode.similarity.JaroWinklerStrategy
import net.ricecode.similarity.StringSimilarityServiceImpl
import org.json.JSONObject
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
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
