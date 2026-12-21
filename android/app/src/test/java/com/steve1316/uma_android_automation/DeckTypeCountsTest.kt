package com.steve1316.uma_android_automation

import com.steve1316.uma_android_automation.utils.FixturePng
import com.steve1316.uma_android_automation.utils.SparkPixelSampler
import com.steve1316.uma_android_automation.utils.SupportDeckTypeProbe
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import java.io.File

/**
 * The support type count badges: five empty reads (what every launch produced while the read ran on the Final Confirmation
 * screen, which has no badges) are null, never five zeros; a read off the Support Formation screen gives the counts.
 */
@DisplayName("Support deck type counts")
class DeckTypeCountsTest {
    @Test
    @DisplayName("five empty reads are null, not five zeros")
    fun allEmptyIsNull() {
        assertNull(parseDeckTypeCounts(listOf("", "", "", "", "")))
        assertNull(parseDeckTypeCounts(listOf("x", " ", "", "xx", "")))
    }

    @Test
    @DisplayName("a read with absent badges keeps those types at 0 beside the read counts")
    fun absentBadgesAreZero() {
        // Deck 7 on the Support Formation fixture: Speed x4, Power x1, Wit x1, no Stamina or Guts badge.
        assertArrayEquals(intArrayOf(4, 0, 1, 0, 1), parseDeckTypeCounts(listOf("x4", "", "x1", "", "x1")))
        assertArrayEquals(intArrayOf(1, 0, 0, 0, 5), parseDeckTypeCounts(listOf("11", "", "", "", "x5")))
        assertArrayEquals(intArrayOf(6, 0, 0, 0, 0), parseDeckTypeCounts(listOf("x7", "", "", "", "")))
        assertArrayEquals(intArrayOf(2, 0, 1, 0, 2), parseDeckTypeCounts(listOf("x2", " ", "x1", "", "x2")))
    }

    @Test
    @DisplayName("a non-blank badge read without a digit (such as X or x) is unread (null), never 0")
    fun digitlessBadgeTextIsUnreadNotZero() {
        assertNull(parseDeckTypeCounts(listOf("X", "", "X", "", "x2")))
        assertNull(parseDeckTypeCounts(listOf("x2", "x", "", "", "x2")))
        assertNull(parseDeckTypeCounts(listOf("x3", "", "xx", "", "x1")))
    }

    @Test
    @DisplayName("the read happens at the Support Formation Start Career taps only, and the record takes that read")
    fun wiring() {
        val src = source("android/app/src/main/java/com/steve1316/uma_android_automation/CareerLaunchNavigator.kt")
        val formation = src.substringAfter("private fun handleSupportDeckScreen(").substringBefore("private fun handleBuildAwareLaunch(")
        val legacyTap = formation.indexOf("readDeckTypeCountsOnce { bitmap }")
        assertTrue(legacyTap > 0 && legacyTap < formation.indexOf("ButtonStartCareer.click(iu, sourceBitmap = bitmap)", legacyTap), "read before the legacy Start Career tap")
        val buildAware = src.substringAfter("private fun handleBuildAwareLaunch(").substringBefore("private fun runBorrowStep(")
        val buildTap = buildAware.indexOf("readDeckTypeCountsOnce { iu.getSourceBitmap() }")
        assertTrue(buildTap > 0 && buildTap < buildAware.indexOf("ButtonStartCareer.click(iu)", buildTap), "read before the build-aware Start Career tap")
        val preRun = src.substringAfter("private fun handlePreRunConfirmation(): TransitionResult {").substringBefore("private fun verifyNormalCareerMode(")
        assertFalse(preRun.contains("checkDeckConcentration(") || preRun.contains("readDeckTypeCounts"), "the Final Confirmation screen has no badges to read")
        assertTrue(preRun.contains("buildLaunchDeckObservation(deckTypeCountsAtStart)"))
        assertEquals(2, Regex("readDeckTypeCountsOnce \\{").findAll(src).count())
        val once = src.substringAfter("private fun readDeckTypeCountsOnce(").substringBefore("private fun checkDeckConcentration(")
        assertFalse(
            once.contains("if (deckTypeCountsAttempted || !SettingsHelper.getBooleanSetting(\"training\", \"enableDeckConcentrationCheck\", false)) return"),
            "deck type counts must always be read for the launch deck record even when concentration warnings are off",
        )
        assertTrue(once.contains("if (deckTypeCountsAttempted) return"), "still runs at most once per launch")
        assertTrue(once.contains("readDeckTypeCountsWithReason(capture())"), "captures exact counts and failure reason")
        assertTrue(
            once.contains("if (SettingsHelper.getBooleanSetting(\"training\", \"enableDeckConcentrationCheck\", false))"),
            "concentration check warning remains gated behind enableDeckConcentrationCheck",
        )
        assertTrue(src.contains("resolveDeckTypeCountsReason("), "deckTypeCountsReason must surface the specific failure reason")
        assertEquals(2, Regex("deckTypeCountsAttempted = false").findAll(src).count(), "reset per navigate() and per borrow replacement, nowhere else")
        val reset = src.indexOf("deckTypeCountsAttempted = false")
        // The per-launch latches are reset in navigate(), beside the deck verification latches.
        assertTrue(reset > src.indexOf("fun navigate(") && reset < src.indexOf("lastBuildAwareLaunchResult = null"), "reset per navigate()")
    }

    @Test
    @DisplayName("Grand Concert Friend deck resolves exact types without OCR and failure paths carry specific reasons")
    fun friendDeckReadsExactAndFailuresExplainWhy() {
        // Grand Concert style deck: 3 Speed, 2 Wit, 1 Friend (no Power) -> exact counts [3, 0, 0, 0, 2], zero OCR needed.
        val friendDeck =
            syntheticSixSlotSampler(
                slotRgb =
                    listOf(
                        rgb(34, 170, 255), // Speed
                        rgb(34, 170, 255), // Speed
                        rgb(34, 170, 255), // Speed
                        rgb(4, 194, 131), // Wit
                        rgb(4, 194, 131), // Wit
                        rgb(245, 175, 30), // Friend
                    ),
                legendActive = booleanArrayOf(true, false, false, false, true, true, false),
                includeFriendsFooter = true,
            )
        val ok = SupportDeckTypeProbe.readDeckWithReason(friendDeck, 1080, 1920)
        assertNull(ok.failureReason)
        assertNotNull(ok.read)
        assertArrayEquals(intArrayOf(3, 0, 0, 0, 2), ok.read!!.exactCounts)
        assertNull(resolveDeckTypeCountsReason(ok.read!!.exactCounts, attempted = true, failureReason = null))

        // Non-formation chrome failure explains why.
        val nonFormation =
            syntheticSixSlotSampler(
                slotRgb = List(6) { rgb(34, 170, 255) },
                legendActive = booleanArrayOf(true, false, false, false, false, false, false),
                includeFriendsFooter = false,
            )
        val chromeFail = SupportDeckTypeProbe.readDeckWithReason(nonFormation, 1080, 1920)
        assertNull(chromeFail.read)
        assertTrue(chromeFail.failureReason.orEmpty().contains("chrome gate failed"), "got: ${chromeFail.failureReason}")
        assertEquals(
            "read failed: ${chromeFail.failureReason}",
            resolveDeckTypeCountsReason(null, attempted = true, failureReason = chromeFail.failureReason),
        )

        // Slot-vs-legend disagreement explains which counts disagreed with the legend.
        val mismatch =
            syntheticSixSlotSampler(
                slotRgb =
                    listOf(
                        rgb(34, 170, 255),
                        rgb(34, 170, 255),
                        rgb(34, 170, 255),
                        rgb(4, 194, 131),
                        rgb(4, 194, 131),
                        rgb(245, 245, 245), // unreadable slot 5
                    ),
                legendActive = booleanArrayOf(true, false, false, false, true, false, true),
                includeFriendsFooter = true,
            )
        val mismatchFail = SupportDeckTypeProbe.readDeckWithReason(mismatch, 1080, 1920)
        assertNull(mismatchFail.read)
        assertTrue(mismatchFail.failureReason.orEmpty().contains("slot badges disagreed with legend"), "got: ${mismatchFail.failureReason}")

        // Unattempted launch keeps the unreached Start Career tap reason.
        assertEquals(
            "not read: this launch did not pass the Support Formation Start Career tap",
            resolveDeckTypeCountsReason(null, attempted = false, failureReason = null),
        )

        // End-to-end record assembly: failureReason flows directly into LaunchDeckObservation.typeCountsReason and JSON typesReason.
        val failedObs =
            CareerLaunchNavigator.assembleLaunchDeckObservation(
                launchTxId = "tx-gc-1",
                requiredDeck = 2,
                supportDeckPreBorrowVerified = true,
                postBorrowVerified = true,
                typeCounts = null,
                typeCountsAttempted = true,
                typeCountsFailureReason = chromeFail.failureReason,
                launchBorrowTap = null,
                borrowPickerOpenedThisLaunch = false,
                curatedBorrows = emptyList(),
            )
        assertNull(failedObs.typeCounts)
        assertEquals("read failed: ${chromeFail.failureReason}", failedObs.typeCountsReason)
        val okObs =
            CareerLaunchNavigator.assembleLaunchDeckObservation(
                launchTxId = "tx-gc-2",
                requiredDeck = 2,
                supportDeckPreBorrowVerified = true,
                postBorrowVerified = true,
                typeCounts = ok.read!!.exactCounts,
                typeCountsAttempted = true,
                typeCountsFailureReason = null,
                launchBorrowTap = null,
                borrowPickerOpenedThisLaunch = false,
                curatedBorrows = emptyList(),
            )
        assertEquals(listOf(3, 0, 0, 0, 2), okObs.typeCounts)
        assertNull(okObs.typeCountsReason)
    }

    @Test
    @DisplayName("a borrow replacement after a refused Start Career drops the read of the replaced deck, so the next tap reads again")
    fun replacementRereads() {
        val src = source("android/app/src/main/java/com/steve1316/uma_android_automation/CareerLaunchNavigator.kt")
        val replacement = src.substringAfter("private fun performBorrowReplacement(").substringBefore("private fun ")
        val invalidate = replacement.indexOf("deckTypeCountsAttempted = false")
        assertTrue(invalidate > 0 && replacement.indexOf("deckTypeCountsAtStart = null", invalidate) in invalidate until invalidate + 120, "both latches drop together")
        // Dropped on every replacement, before any picker reopen, after the bounded-attempts return.
        assertTrue(invalidate < replacement.indexOf("trySmartBorrowPick("), "before the replacement pick")
        assertTrue(replacement.lastIndexOf("return TransitionResult.Failed(", invalidate) in 0 until invalidate, "after the replacement budget check")
        // The toast-detected trainee conflict routes into the same replacement, so it is covered too.
        val toast = src.substringAfter("if (isTraineeConflictMessage(toast)) {").substringBefore("}")
        assertTrue(toast.contains("forceBorrowReplacement = true"))
        assertTrue(src.substringAfter("private fun runBorrowStep(").substringBefore("private fun ").contains("performBorrowReplacement(duplicateDeckPill, traineeDeckPill, viaMessage)"))
    }

    @Test
    @DisplayName("masked Deck 2 fixture reads exact Speed 4 Stamina 2 with top HUD blacked out")
    fun maskedDeck2FixtureReadsExact() {
        val img = loadFixture("traineeindeck/deck2_speed4_stamina2.png")
        assertEquals(1080, img.width)
        assertEquals(1920, img.height)
        // Confirm top HUD band (y = 0..225: Team Rank badge, account number, TP/RP, money, Carats) is solid black.
        for (y in listOf(0, 60, 120, 180, 225)) {
            for (x in 0 until img.width step 40) {
                assertEquals(0xFF000000.toInt(), img.getRGB(x, y), "expected masked black pixel at ($x,$y)")
            }
        }
        val sampler = SparkPixelSampler { x, y -> img.getRGB(x, y) }
        assertTrue(SupportDeckTypeProbe.isSixSlotSupportFormation(sampler, img.width, img.height))
        val read = SupportDeckTypeProbe.readDeck(sampler, img.width, img.height)
        assertNotNull(read)
        assertArrayEquals(intArrayOf(4, 2, 0, 0, 0), read!!.exactCounts)
    }

    @Test
    @DisplayName("all existing 6-slot Support Formation fixtures read their exact stat counts")
    fun existingSupportFormationFixturesReadExact() {
        val expected =
            mapOf(
                "traineeindeck/deck1_renamed_masked.png" to intArrayOf(3, 0, 2, 0, 0),
                "traineeindeck/support_formation_valid.png" to intArrayOf(4, 0, 1, 0, 1),
                "traineeindeck/trainee_in_deck_slot2.png" to intArrayOf(4, 0, 1, 0, 1),
                "traineeindeck/trainee_in_deck_slot4.png" to intArrayOf(5, 0, 1, 0, 0),
                "traineeindeck/trainee_in_deck_before_borrow.png" to intArrayOf(4, 0, 1, 0, 0),
                "traineeindeck/deck7_tall_20x9_masked.png" to intArrayOf(4, 0, 1, 0, 0),
                "traineeindeck/deck9_scenario_link_glow_masked.png" to intArrayOf(1, 1, 0, 0, 2),
            )
        for ((path, want) in expected) {
            val img = loadFixture(path)
            val sampler = SparkPixelSampler { x, y -> img.getRGB(x, y) }
            val read = SupportDeckTypeProbe.readDeck(sampler, img.width, img.height)
            assertNotNull(read, "expected 6-slot Support Formation read on $path")
            assertArrayEquals(want, read!!.exactCounts, "wrong deck counts on $path")
        }
    }

    @Test
    @DisplayName("deck of 2 Speed, 1 Guts, 2 Wit, and 1 Group reads exact [2, 0, 0, 1, 2]")
    fun deckWithTwoSpeedOneGutsTwoWitOneGroupReadsExact() {
        val sampler =
            syntheticSixSlotSampler(
                slotRgb =
                    listOf(
                        rgb(34, 170, 255), // slot 0: Speed
                        rgb(34, 170, 255), // slot 1: Speed
                        rgb(255, 88, 156), // slot 2: Guts
                        rgb(4, 194, 131), // slot 3: Wit
                        rgb(4, 194, 131), // slot 4: Wit
                        rgb(90, 210, 4), // slot 5: Group
                    ),
                legendActive = booleanArrayOf(true, false, false, true, true, false, true),
                includeFriendsFooter = true,
            )
        assertTrue(SupportDeckTypeProbe.isSixSlotSupportFormation(sampler, 1080, 1920))
        val read = SupportDeckTypeProbe.readDeck(sampler, 1080, 1920)
        assertNotNull(read)
        assertArrayEquals(intArrayOf(2, 0, 0, 1, 2), read!!.exactCounts)

        // If the Group card badge is missing while Group legend is active, fail closed (null).
        val brokenGroup =
            syntheticSixSlotSampler(
                slotRgb =
                    listOf(
                        rgb(34, 170, 255),
                        rgb(34, 170, 255),
                        rgb(255, 88, 156),
                        rgb(4, 194, 131),
                        rgb(4, 194, 131),
                        rgb(245, 245, 245), // missing Group badge
                    ),
                legendActive = booleanArrayOf(true, false, false, true, true, false, true),
                includeFriendsFooter = true,
            )
        assertNull(SupportDeckTypeProbe.readDeck(brokenGroup, 1080, 1920), "active Group legend with 0 Group badges must fail closed")
    }

    @Test
    @DisplayName("5-card deck editor without Friends slot footer and every non-formation fixture return null")
    fun rejectsFiveCardEditorAndNonFormationScreens() {
        // Same cards and legend as a valid deck, but missing the pink Friends footer on slot 6 (5-card deck editor).
        val fiveCardEditor =
            syntheticSixSlotSampler(
                slotRgb =
                    listOf(
                        rgb(34, 170, 255),
                        rgb(34, 170, 255),
                        rgb(255, 88, 156),
                        rgb(4, 194, 131),
                        rgb(4, 194, 131),
                        rgb(245, 245, 245),
                    ),
                legendActive = booleanArrayOf(true, false, false, true, true, false, false),
                includeFriendsFooter = false,
            )
        assertFalse(SupportDeckTypeProbe.isSixSlotSupportFormation(fiveCardEditor, 1080, 1920))
        assertNull(SupportDeckTypeProbe.readDeck(fiveCardEditor, 1080, 1920))

        // Sweep every non-formation 1080x1920 fixture in the repo (Veteran details, race details, inspiration lists, etc.).
        val fixturesRoot = repoFile("android/app/src/test/resources/fixtures")
        val formationNames =
            setOf(
                "deck1_renamed_masked.png",
                "deck2_speed4_stamina2.png",
                "deck9_scenario_link_glow_masked.png",
                "support_formation_valid.png",
                "trainee_in_deck_before_borrow.png",
                "trainee_in_deck_slot2.png",
                "trainee_in_deck_slot4.png",
            )
        var nonFormationChecked = 0
        fixturesRoot.walkTopDown().filter { it.isFile && it.extension == "png" && it.name !in formationNames }.forEach { file ->
            val img = file.inputStream().use { FixturePng.read(it) }
            if (img.width == 1080 && img.height == 1920) {
                nonFormationChecked++
                val sampler = SparkPixelSampler { x, y -> img.getRGB(x, y) }
                assertNull(
                    SupportDeckTypeProbe.readDeck(sampler, img.width, img.height),
                    "non-formation fixture ${file.relativeTo(fixturesRoot)} must not read as a Support Formation deck",
                )
            }
        }
        assertTrue(nonFormationChecked >= 80, "expected >= 80 non-formation 1080x1920 fixtures, checked $nonFormationChecked")
    }

    @Test
    @DisplayName("partial pixel counts (Power + Friend ambiguity) are never trusted unless an exact OCR read agrees")
    fun partialCountRequiresExactOcrAgreement() {
        val powerAndFriend =
            syntheticSixSlotSampler(
                slotRgb =
                    listOf(
                        rgb(34, 170, 255), // Speed
                        rgb(34, 170, 255), // Speed
                        rgb(34, 170, 255), // Speed
                        rgb(255, 179, 16), // Power
                        rgb(4, 194, 131), // Wit
                        rgb(255, 188, 24), // Friend
                    ),
                legendActive = booleanArrayOf(true, false, true, false, true, true, false),
                includeFriendsFooter = true,
            )
        val read = SupportDeckTypeProbe.readDeck(powerAndFriend, 1080, 1920)
        assertNotNull(read)
        assertNull(read!!.exactCounts, "Power + Friend ambiguity must not emit exact pixel counts")
        assertEquals(2, read.powerOrFriendCount)

        // No OCR or disagreeing OCR must fail closed to null.
        assertNull(SupportDeckTypeProbe.resolveDeckTypeCounts(read, null))
        assertNull(SupportDeckTypeProbe.resolveDeckTypeCounts(read, intArrayOf(2, 0, 1, 0, 1)), "Speed disagrees with pixel read (3 vs 2)")
        assertNull(SupportDeckTypeProbe.resolveDeckTypeCounts(read, intArrayOf(3, 0, 2, 0, 1)), "Power=2 leaves 0 Friend cards when Friend legend is active")
        assertNull(SupportDeckTypeProbe.resolveDeckTypeCounts(read, intArrayOf(3, 1, 1, 0, 1)), "Stamina=1 disagrees with muted Stamina legend")

        // Exact agreeing OCR resolves cleanly.
        assertArrayEquals(
            intArrayOf(3, 0, 1, 0, 1),
            SupportDeckTypeProbe.resolveDeckTypeCounts(read, intArrayOf(3, 0, 1, 0, 1)),
        )

        // parseDeckTypeCounts rejects OCR missing an active legend stat (e.g. Speed=0 when Speed legend is active).
        assertNull(
            parseDeckTypeCounts(
                listOf("", "x2", "", "", ""),
                activeLegend = booleanArrayOf(true, true, false, false, false, false, false),
            ),
        )
    }

    private fun rgb(r: Int, g: Int, b: Int): Int = (0xFF shl 24) or (r shl 16) or (g shl 8) or b

    private fun syntheticSixSlotSampler(
        slotRgb: List<Int>,
        legendActive: BooleanArray,
        includeFriendsFooter: Boolean,
    ): SparkPixelSampler {
        val activeColors =
            intArrayOf(
                rgb(34, 170, 255), // Speed
                rgb(254, 122, 104), // Stamina
                rgb(255, 179, 16), // Power
                rgb(255, 88, 156), // Guts
                rgb(4, 194, 131), // Wit
                rgb(255, 188, 24), // Friend
                rgb(90, 210, 4), // Group
            )
        val mutedColor = rgb(95, 95, 95)
        val white = rgb(248, 248, 248)
        return SparkPixelSampler { x, y ->
            when {
                x in 300..400 && y in 350..380 -> rgb(73, 201, 73) // Deck header
                includeFriendsFooter && x in 720..990 && y in 1185..1215 -> rgb(255, 102, 162) // Pink Friends bar
                x in 120..180 && y in 1360..1390 -> rgb(239, 237, 243) // Reset button
                x in 590..650 && y in 1360..1390 -> rgb(126, 204, 10) // Auto-Fill button
                y in 1215..1230 || y in 1325..1340 -> white // Legend white flanks
                y in 1238..1286 -> {
                    val idx = (0 until 7).firstOrNull { kotlin.math.abs(x - (251 + it * 96)) <= 22 }
                    if (idx != null) {
                        if (legendActive[idx]) activeColors[idx] else mutedColor
                    } else {
                        white
                    }
                }
                else -> {
                    var color = white
                    for (slot in 0 until 6) {
                        val cx = 335 + 318 * (slot % 3)
                        val cy = 450 + 410 * (slot / 3)
                        if (kotlin.math.abs(x - cx) <= 20 && kotlin.math.abs(y - cy) <= 20) {
                            color = slotRgb[slot]
                            break
                        }
                    }
                    color
                }
            }
        }
    }

    private fun loadFixture(relativeUnderFixtures: String): FixturePng =
        repoFile("android/app/src/test/resources/fixtures/$relativeUnderFixtures").inputStream().use { FixturePng.read(it) }

    private fun repoFile(relative: String): File {
        var dir: File? = File(System.getProperty("user.dir") ?: ".").absoluteFile
        while (dir != null) {
            val file = File(dir, relative)
            if (file.exists()) return file
            dir = dir.parentFile
        }
        error("path not found: $relative")
    }

    private fun source(relative: String): String = repoFile(relative).readText().replace("\r\n", "\n")
}
