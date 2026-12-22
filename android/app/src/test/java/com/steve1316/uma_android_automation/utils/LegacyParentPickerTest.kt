package com.steve1316.uma_android_automation.utils

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.File

class LegacyParentPickerTest {
    @Test
    fun trainerFieldIsRequiredForEveryGuestEvenWithAnExactRating() {
        val target = LegacyParentPicker.parseLegacyTarget("""{"source":"guest","ratingScore":17500}""", LegacySource.VETERAN)!!
        assertFalse(LegacyParentPicker.hasRequiredIdentity(target))
        assertFalse(LegacyParentPicker.hasRequiredIdentity(target.copy(trainerName = "  ")))
        assertTrue(LegacyParentPicker.hasRequiredIdentity(target.copy(trainerName = "Alice")))
        assertTrue(LegacyParentPicker.hasRequiredIdentity(target.copy(source = LegacySource.VETERAN)))
        assertEquals("SampleA", LegacyParentPicker.extractTrainerName("Header\nTrainer SampleA (i)\nRank"))
        assertEquals("SampleA", LegacyParentPicker.extractTrainerName("Trainer SampleA(i"))
        assertEquals("SampleA", LegacyParentPicker.extractTrainerName("Trainer SampleA(1"))
        assertEquals("SampleA", LegacyParentPicker.extractTrainerName("Trainer SampleA ⓘ"))
        assertEquals("SampleA", LegacyParentPicker.extractTrainerName("Trainer SampleA ℹ"))
        assertEquals("SampleA", LegacyParentPicker.extractTrainerName("Trainer SampleA i)"))
        assertEquals("SampleA", LegacyParentPicker.extractTrainerName("Trainer SampleAi)"))
        assertEquals("SampleHachi", LegacyParentPicker.extractTrainerName("Trainer SampleHachii)"))
        assertEquals("SampleA", LegacyParentPicker.extractTrainerName("Trainer SampleA (|)"))
        assertEquals("Miki", LegacyParentPicker.extractTrainerName("trainer Miki"))
        assertEquals("", LegacyParentPicker.extractTrainerName("Trainer\nAlice"))
        assertFalse(LegacyParentPicker.matchesTrainerDetails("Trainer SampleA2", "SampleA"))
        assertFalse(LegacyParentPicker.matchesTrainerDetails("Trainer Miki", "Mik"))
        assertFalse(LegacyParentPicker.matchesTrainerDetails("Trainer Bob 1", "Bob"))
        assertEquals(TrainerMatchStrength.EXACT, LegacyParentPicker.classifyTrainerDetailsMatch("Trainer SampleA(i", "SampleA"))
        assertEquals(TrainerMatchStrength.EXACT, LegacyParentPicker.classifyTrainerDetailsMatch("Trainer SampleA i)", "SampleA"))
        assertEquals(TrainerMatchStrength.EXACT, LegacyParentPicker.classifyTrainerDetailsMatch("Trainer SampleHachii)", "SampleHachi"))
        assertEquals(TrainerMatchStrength.CONFUSABLE, LegacyParentPicker.classifyTrainerDetailsMatch("Trainer Miki)", "Miki"))
        assertEquals(TrainerMatchStrength.CONFUSABLE, LegacyParentPicker.classifyTrainerDetailsMatch("Trainer SampleA i", "SampleA"))
        assertEquals(TrainerMatchStrength.NONE, LegacyParentPicker.classifyTrainerDetailsMatch("Trainer SampleA", "SampleA i"))
    }

    private val edgeHit = LegacyGridCell(17500, 936, 1390, 1289, LegacyCardState.SELECTABLE)
    private val higher = edgeHit.copy(cx = 735, score = 18000)
    private val lower = edgeHit.copy(cx = 126, score = 17000)

    @Test
    fun clippedVeteranDuplicateOverridesLocalUniqueEvenAcrossBlockedRows() {
        val start = listOf(higher, edgeHit)
        assertEquals(LegacyRatingCellResolution.Unique(edgeHit), LegacyParentPicker.resolveRatingCell(start, edgeHit.score))
        val blocked = edgeHit.copy(state = LegacyCardState.BLOCKED)
        for (second in listOf(edgeHit.copy(cx = 126), edgeHit)) {
            val windows = listOf(listOf(blocked), listOf(second, lower)).iterator()
            val resolution =
                LegacyParentPicker.resolveRatingCell(LegacyParentPicker.RatingWindow(start), edgeHit.score) { down ->
                    assertTrue(down)
                    LegacyParentPicker.RatingWindow(windows.next())
                }
            assertTrue(resolution is LegacyRatingCellResolution.Ambiguous)
        }
    }

    @Test
    fun closedVeteranBoundaryReturnsToFreshHitAndCountsAnOverlappingCardOnlyOnce() {
        val start = LegacyParentPicker.RatingWindow(listOf(higher, edgeHit))
        val fresh = edgeHit.copy(pillCy = 1266, portraitCy = 1165)
        val freshRow = listOf(higher.copy(pillCy = fresh.pillCy, portraitCy = fresh.portraitCy), fresh)
        val directions = mutableListOf<Boolean>()
        val resolution =
            LegacyParentPicker.resolveRatingCell(start, edgeHit.score) { down ->
                directions.add(down)
                LegacyParentPicker.RatingWindow(if (down) listOf(lower) else freshRow)
            }
        assertEquals(listOf(true, false), directions)
        assertEquals(LegacyRatingCellResolution.Unique(fresh), resolution)
        val overlapping =
            LegacyParentPicker.resolveRatingCell(start, edgeHit.score) { down ->
                assertTrue(down)
                LegacyParentPicker.RatingWindow(freshRow + lower)
            }
        assertEquals(LegacyRatingCellResolution.Unique(fresh), overlapping)
    }

    @Test
    fun veteranBoundariesRequireEvidenceNotJustRepeatedScores() {
        val start = LegacyParentPicker.RatingWindow(listOf(higher, edgeHit), "original")
        var peeks = 0
        val bottom =
            LegacyParentPicker.resolveRatingCell(start, edgeHit.score) { down ->
                assertTrue(down)
                peeks++
                start
            }
        assertEquals(3, peeks)
        assertEquals(LegacyRatingCellResolution.Unique(edgeHit), bottom)
        val changed = LegacyParentPicker.resolveRatingCell(start, edgeHit.score) { start.copy(viewport = "different") }
        assertTrue(changed is LegacyRatingCellResolution.Ambiguous)
        val missing = LegacyParentPicker.resolveRatingCell(start, edgeHit.score) { LegacyParentPicker.RatingWindow(emptyList()) }
        assertEquals(LegacyRatingCellResolution.Unverified, missing)
        val upper =
            LegacyParentPicker.resolveRatingCell(LegacyParentPicker.RatingWindow(listOf(edgeHit, lower)), edgeHit.score) { down ->
                assertFalse(down)
                LegacyParentPicker.RatingWindow(listOf(higher, edgeHit.copy(cx = 735)))
            }
        assertTrue(upper is LegacyRatingCellResolution.Ambiguous)
    }

    @Test
    fun blockedOnlyWindowStillAdvancesThroughContiguousRatingBlock() {
        val progress = LegacyParentPicker.RatingProgress(edgeHit.score)
        assertTrue(progress.advance(listOf(edgeHit), listOf("First")))
        assertTrue(progress.advance(listOf(edgeHit.copy(state = LegacyCardState.BLOCKED)), emptyList()))
        assertTrue(progress.inBlock)
        assertTrue(progress.advance(listOf(edgeHit), listOf("Second")))
        assertFalse(progress.advance(listOf(lower), emptyList()))
    }

    @Test
    fun guestStallsRequireThreeRepeatedScoresAndInspectedIdentities() {
        val progress = LegacyParentPicker.RatingProgress(edgeHit.score)
        val cells = listOf(edgeHit)
        for (i in 1..5) {
            assertTrue(progress.advance(cells, listOf("Guest$i")))
            assertEquals(0, progress.stalls)
        }
        repeat(2) { assertTrue(progress.advance(cells, listOf("Guest5"))) }
        assertFalse(progress.advance(cells, listOf("Guest5")))
        assertEquals(3, progress.stalls)
    }

    @Test
    fun aDifferentRowInTheSameColumnMustNotCountAsOverlap() {
        val start = LegacyParentPicker.RatingWindow(listOf(higher, edgeHit))
        val moved = edgeHit.copy(pillCy = 1266, portraitCy = 1165)
        val blocked = moved.copy(cx = higher.cx, state = LegacyCardState.BLOCKED)
        val resolution =
            LegacyParentPicker.resolveRatingCell(start, edgeHit.score) { down ->
                assertTrue(down)
                LegacyParentPicker.RatingWindow(listOf(blocked, moved, lower))
            }
        assertTrue(resolution is LegacyRatingCellResolution.Ambiguous)
    }

    @Test
    fun checkingLowerBoundaryDoesNotLoseAnUpperDuplicate() {
        val first = edgeHit.copy(cx = 126)
        val blocked = edgeHit.copy(cx = 333, state = LegacyCardState.BLOCKED)
        val initial = listOf(first, blocked)
        val upper = listOf(higher.copy(cx = 126), blocked.copy(state = LegacyCardState.SELECTABLE))
        val windows = listOf(listOf(blocked), listOf(lower), listOf(blocked), initial, upper).iterator()
        val moves = mutableListOf<Boolean>()
        val resolution =
            LegacyParentPicker.resolveRatingCell(LegacyParentPicker.RatingWindow(initial), first.score) { down ->
                moves.add(down)
                LegacyParentPicker.RatingWindow(windows.next())
            }
        assertEquals(listOf(true, true, false, false, false), moves)
        assertTrue(resolution is LegacyRatingCellResolution.Ambiguous)
    }

    @Test
    fun aClosedUpperBoundaryReturnsToTheOnlyVeteran() {
        val first = edgeHit.copy(cx = 126)
        val blocked = edgeHit.copy(cx = 333, state = LegacyCardState.BLOCKED)
        val initial = listOf(first, blocked)
        val windows = listOf(listOf(blocked), listOf(lower), listOf(blocked), initial, listOf(higher), initial).iterator()
        val moves = mutableListOf<Boolean>()
        val resolution =
            LegacyParentPicker.resolveRatingCell(LegacyParentPicker.RatingWindow(initial), first.score) { down ->
                moves.add(down)
                LegacyParentPicker.RatingWindow(windows.next())
            }
        assertEquals(listOf(true, true, false, false, false, true), moves)
        assertEquals(LegacyRatingCellResolution.Unique(first), resolution)
    }

    private fun navigatorSource(): String {
        var dir: File? = File(System.getProperty("user.dir") ?: ".")
        repeat(5) {
            val direct = File(dir, "src/main/java/com/steve1316/uma_android_automation/CareerLaunchNavigator.kt")
            if (direct.isFile) return direct.readText().replace("\r\n", "\n")
            val fromRoot = File(dir, "android/app/src/main/java/com/steve1316/uma_android_automation/CareerLaunchNavigator.kt")
            if (fromRoot.isFile) return fromRoot.readText().replace("\r\n", "\n")
            dir = dir?.parentFile
        }
        error("Could not locate CareerLaunchNavigator.kt")
    }

    @Test
    fun trainerIdentityDoesNotMatchSubstringsOrOtherLines() {
        assertFalse(LegacyParentPicker.matchesTrainerDetails("Trainer Alice2", "Alice"))
        assertFalse(LegacyParentPicker.matchesTrainerDetails("Trainer AlphaBeta", "Alpha"))
        assertFalse(LegacyParentPicker.matchesTrainerDetails("Trainer AlphaBeta", "Alice"))
        assertFalse(LegacyParentPicker.matchesTrainerDetails("Alice\nTrainer Bob", "Alice"))
        assertFalse(LegacyParentPicker.matchesTrainerDetails("Trainer Alice\nTrainer Bob", "Alice"))
        assertFalse(LegacyParentPicker.matchesTrainerDetails("Trainer OtherSampleA", "SampleA"))
        assertTrue(LegacyParentPicker.matchesTrainerDetails("Trainer SampleA (i)", "SampleA"))
        assertTrue(LegacyParentPicker.matchesTrainerDetails("Trainer examplea11234", "exampleal1234"))
    }

    @Test
    fun parseLegacyTargetParsesVeteranAndGuestJson() {
        val vet = LegacyParentPicker.parseLegacyTarget("""{"source":"veteran","ratingScore":20456}""", LegacySource.VETERAN)
        assertNotNull(vet)
        assertEquals(LegacySource.VETERAN, vet!!.source)
        assertEquals(20456, vet.ratingScore)

        val guest =
            LegacyParentPicker.parseLegacyTarget(
                """{"source":"guest","trainerName":"SampleA","umaName":"Sky One","blueSpark":"SPD"}""",
                LegacySource.GUEST,
            )
        assertNotNull(guest)
        assertEquals(LegacySource.GUEST, guest!!.source)
        assertEquals("SampleA", guest.trainerName)
        assertEquals("Sky One", guest.umaName)
        assertEquals("SPD", guest.blueSpark)

        assertNull(LegacyParentPicker.parseLegacyTarget("", LegacySource.VETERAN))
        assertNull(LegacyParentPicker.parseLegacyTarget("{}", LegacySource.GUEST))
    }

    @Test
    fun parseRatingScoreHandlesCommasAndRejectsNoise() {
        assertEquals(20456, LegacyParentPicker.parseRatingScore("20,456"))
        assertEquals(9890, LegacyParentPicker.parseRatingScore("9,890"))
        assertEquals(17456, LegacyParentPicker.parseRatingScore(" 17456 "))
        assertNull(LegacyParentPicker.parseRatingScore("Remove"))
        assertNull(LegacyParentPicker.parseRatingScore("99"))
        assertNull(LegacyParentPicker.parseRatingScore("999999"))
    }

    @Test
    fun chooseRatingScrollStepSteersDirectionallyUnderRatingDesc() {
        // Visible 19k..20k, target 17,456 -> must scroll DOWN the list (drag finger UP).
        val down = LegacyParentPicker.chooseRatingScrollStep(17456, listOf(20456, 19800, 19200), isAsc = false)
        assertTrue(down.scrollDownList)

        // Visible 15k..17k, target 20,456 -> must scroll UP the list (drag finger DOWN).
        val up = LegacyParentPicker.chooseRatingScrollStep(20456, listOf(17456, 16500, 15900), isAsc = false)
        assertFalse(up.scrollDownList)

        // Target bracketed inside visible min..max -> gentle step to reveal Row 1.
        val mid = LegacyParentPicker.chooseRatingScrollStep(18300, listOf(19200, 18800, 17200), isAsc = false)
        assertTrue(mid.scrollDownList)
        assertTrue(mid.dragPx <= 180)
    }

    @Test
    fun matchesTrainerDetailsHandlesConfusablesAndUmaFilter() {
        assertTrue(
            LegacyParentPicker.matchesTrainerDetails(
                detailsOcr = "[Costume One]\nSky One\nTrainer SampleA",
                wantedTrainer = "SampleA",
                wantedUma = "Sky One",
            ),
        )
        // OCR 'l' -> '1' typo in long trainer name still matches.
        assertTrue(
            LegacyParentPicker.matchesTrainerDetails(
                detailsOcr = "[Costume Two]\nHill Two\nTrainer examplea11234",
                wantedTrainer = "exampleal1234",
                wantedUma = "Hill Two",
            ),
        )
        assertFalse(
            LegacyParentPicker.matchesTrainerDetails(
                detailsOcr = "[Costume One]\nSky One\nTrainer SomeoneElse",
                wantedTrainer = "MockBee",
                wantedUma = "Sky One",
            ),
        )
        // Right trainer but wrong Uma fails when umaName is specified.
        assertFalse(
            LegacyParentPicker.matchesTrainerDetails(
                detailsOcr = "[Costume Two]\nHill Two\nTrainer MockBee",
                wantedTrainer = "MockBee",
                wantedUma = "Sky One",
            ),
        )
    }

    @Test
    fun matchesSparkPreFilterAcceptsMatchingBlueSparkAndRejectsMismatches() {
        assertTrue(LegacyParentPicker.matchesSparkPreFilter("SPD MED UNIQ", "SPD", ""))
        assertFalse(LegacyParentPicker.matchesSparkPreFilter("WIT MILE UNIQ", "SPD", ""))
        assertTrue(LegacyParentPicker.matchesSparkPreFilter("PWR TURF UNIQ", "PWR", ""))
        assertTrue(LegacyParentPicker.matchesSparkPreFilter("STA MED UNIQ", "STA", ""))
        // Empty OCR does not hard-reject so noisy captures still get inspected rather than dropped.
        assertTrue(LegacyParentPicker.matchesSparkPreFilter("", "SPD", ""))
    }

    @Test
    fun sessionGuestRatingCacheRoundTripsNormalizedNames() {
        LegacyParentPicker.clearSessionCache()
        LegacyParentPicker.cacheGuestRating("MockBee", 19001)
        assertEquals(19001, LegacyParentPicker.cachedGuestRating("mockbee"))
        assertNull(LegacyParentPicker.cachedGuestRating("UnknownTrainer"))
        LegacyParentPicker.invalidateGuestRating("MOCKBEE")
        assertNull(LegacyParentPicker.cachedGuestRating("MockBee"))
    }

    @Test
    fun resolveRatingCellRejectsDuplicateNonBlockedRatingsAndIgnoresBlockedDuplicates() {
        val first = LegacyGridCell(score = 17500, cx = 126, pillCy = 1266, portraitCy = 1165, state = LegacyCardState.SELECTABLE)
        val second = LegacyGridCell(score = 17500, cx = 333, pillCy = 1266, portraitCy = 1165, state = LegacyCardState.SELECTABLE)
        val blocked = LegacyGridCell(score = 17500, cx = 534, pillCy = 1266, portraitCy = 1165, state = LegacyCardState.BLOCKED)

        val ambiguous = LegacyParentPicker.resolveRatingCell(listOf(first, second), targetScore = 17500)
        assertTrue(ambiguous is LegacyRatingCellResolution.Ambiguous, "Two selectable equal-rated cards must resolve as Ambiguous")
        assertEquals(listOf(first, second), (ambiguous as LegacyRatingCellResolution.Ambiguous).candidates)

        val unique = LegacyParentPicker.resolveRatingCell(listOf(blocked, second), targetScore = 17500)
        assertEquals(LegacyRatingCellResolution.Unique(second), unique, "Blocked equal-rated card does not make a single selectable card ambiguous")

        assertEquals(LegacyRatingCellResolution.NotFound, LegacyParentPicker.resolveRatingCell(listOf(blocked), targetScore = 17500))
    }

    private fun pickExampleGuest(vararg trainers: String): LegacyGridCell? {
        val cells = trainers.indices.map { edgeHit.copy(cx = LegacyParentPicker.GRID_COL_X[it]) }
        return LegacyParentPicker.selectVerifiedGuestCandidate(listOf(higher) + cells + lower, edgeHit.score, "exampleal1234", { error("closed block") }) { cell ->
            "Trainer ${trainers[cells.indexOf(cell)]}" to cell.score
        }
    }

    @Test
    fun trainerStrengthRequiresOneLabelAndPreservesOptionalUmaFilter() {
        assertEquals(TrainerMatchStrength.EXACT, LegacyParentPicker.classifyTrainerDetailsMatch("Trainer ExampleAL1234 (i)", "exampleal1234"))
        assertEquals(TrainerMatchStrength.CONFUSABLE, LegacyParentPicker.classifyTrainerDetailsMatch("Trainer exampleaI1234", "exampleal1234"))
        assertEquals(TrainerMatchStrength.CONFUSABLE, LegacyParentPicker.classifyTrainerDetailsMatch("Trainer B0b", "Bob"))
        assertEquals(TrainerMatchStrength.NONE, LegacyParentPicker.classifyTrainerDetailsMatch("Trainer Bob", "Bob", "Missing"))
        assertEquals(TrainerMatchStrength.NONE, LegacyParentPicker.classifyTrainerDetailsMatch("Trainer Bob2", "Bob"))
        assertEquals(TrainerMatchStrength.NONE, LegacyParentPicker.classifyTrainerDetailsMatch("Bob", "Bob"))
        assertEquals(TrainerMatchStrength.NONE, LegacyParentPicker.classifyTrainerDetailsMatch("", ""))
    }

    @Test
    fun exactGuestBeyondTwoConfusablesAndBlockedWindowWinsImmediately() {
        val first = edgeHit.copy(cx = 126)
        val second = edgeHit.copy(cx = 333)
        val blocked = edgeHit.copy(state = LegacyCardState.BLOCKED)
        val windows = ArrayDeque(listOf(listOf(blocked), listOf(edgeHit, edgeHit.copy(cx = 735))))
        val names = mapOf(first to "examplea11234", second to "exampleaI1234", edgeHit to "exampleal1234")
        val picked =
            LegacyParentPicker.selectVerifiedGuestCandidate(listOf(higher, first, second), edgeHit.score, "exampleal1234", { down ->
                assertTrue(down)
                windows.removeFirst()
            }) { cell -> "Trainer ${names.getValue(cell)}" to cell.score }
        assertEquals(edgeHit, picked)
        assertTrue(windows.isEmpty())
    }

    @Test
    fun guestSearchChecksTheOpenUpperEdgeAndRequiresTheDetailsRating() {
        val other = edgeHit.copy(cx = 126)

        fun pick(upper: String, rating: Int): LegacyGridCell? =
            LegacyParentPicker.selectVerifiedGuestCandidate(listOf(edgeHit, lower), edgeHit.score, "Alice", { down ->
                if (down) listOf(edgeHit, lower) else listOf(higher, other)
            }) { cell -> if (cell == other) "Trainer $upper" to rating else "Trainer A1ice" to cell.score }
        assertEquals(other, pick("Alice", edgeHit.score))
        assertNull(pick("Aiice", edgeHit.score))
        assertEquals(edgeHit, pick("Alice", edgeHit.score - 1))
    }

    @Test
    fun guestOverlapDoesNotDoubleCountAndFallbackReacquiresFreshCoordinates() {
        val shifted = edgeHit.copy(pillCy = 1266, portraitCy = 1165)
        val moves = mutableListOf<Boolean>()
        val windows = ArrayDeque(listOf(listOf(shifted), listOf(lower), listOf(shifted, lower)))
        val picked =
            LegacyParentPicker.selectVerifiedGuestCandidate(listOf(higher, edgeHit), edgeHit.score, "Alice", { down ->
                moves += down
                windows.removeFirst()
            }) { cell -> "Trainer A1ice" to cell.score }
        assertEquals(shifted, picked)
        assertEquals(listOf(true, true, false), moves)
    }

    @Test
    fun freshDetailsSweepRanksAcrossRatingsAndDoesNotCountWrapAsAnotherGuest() {
        val first = "Trainer examplea11234" to 17500
        val second = "Trainer exampleaI1234" to 17400
        val exact = "Trainer exampleal1234" to 17300

        fun sweep(vararg pages: Pair<String, Int>) = LegacyParentPicker.resolveGuestDetailsRating("exampleal1234") { pages[it] }
        assertEquals(17300, sweep(first, second, exact))
        assertEquals(17300, sweep(exact))
        assertEquals(17300, sweep(first.first to 0, exact))
        assertNull(sweep(first.first to 0, first.first to 0))
        assertEquals(17500, sweep(first, first))
        assertNull(sweep(first, second, first))
        assertNull(sweep(first, "Trainer exampleal1234" to 0))
        assertNull(LegacyParentPicker.resolveGuestDetailsRating("exampleal1234") { if (it == 0) first else null })
        val nav = navigatorSource().substringAfter("private fun selectGuestLegacyByTrainerName(").substringBefore("private fun isUmamusumeDetailsOpen(")
        assertTrue(nav.contains("LegacyParentPicker.resolveGuestDetailsRating("))
        assertTrue(nav.contains("selectLegacyByRatingScore(slotNumber, target, matchedRating)"))
    }

    @Test
    fun distinctCellsWithTheSameConfusableOcrAreAmbiguous() {
        assertNull(pickExampleGuest("examplea11234", "examplea11234"))
    }

    @Test
    fun guestSearchChecksBothOpenEdgesBeforeAcceptingFallback() {
        val upper = edgeHit.copy(cx = 333)
        val bottom = edgeHit.copy(cx = 126)
        val names = mapOf(edgeHit to "A1ice", upper to "Aiice", bottom to "Alice")
        val moves = mutableListOf<Boolean>()
        val picked =
            LegacyParentPicker.selectVerifiedGuestCandidate(listOf(edgeHit), edgeHit.score, "Alice", { down ->
                moves += down
                if (down) listOf(bottom, lower) else listOf(higher, upper)
            }) { cell -> "Trainer ${names.getValue(cell)}" to cell.score }
        assertEquals(bottom, picked)
        assertEquals(listOf(false, true), moves)
    }

    @Test
    fun exactTrainerBeatsEarlierConfusableGuest() {
        assertEquals(333, pickExampleGuest("examplea11234", "exampleal1234")?.cx)
    }

    @Test
    fun uniqueConfusableGuestIsStillAccepted() {
        assertEquals(126, pickExampleGuest("examplea11234")?.cx)
    }

    @Test
    fun multipleConfusableGuestsWithoutAnExactHitFailClosed() {
        assertNull(pickExampleGuest("examplea11234", "exampleaI1234"))
    }

    @Test
    fun selectVerifiedGuestCandidatePicksRequestedTrainerWhenPlacedSecondAmongEqualRatedGuests() {
        val wrongFirst = LegacyGridCell(score = 17500, cx = 126, pillCy = 1266, portraitCy = 1165, state = LegacyCardState.SELECTABLE)
        val wantedSecond = LegacyGridCell(score = 17500, cx = 333, pillCy = 1266, portraitCy = 1165, state = LegacyCardState.SELECTABLE)
        val otherThird = LegacyGridCell(score = 17500, cx = 534, pillCy = 1266, portraitCy = 1165, state = LegacyCardState.SELECTABLE)
        val detailsByCx =
            mapOf(
                126 to ("Trainer OtherTrainer" to 17500),
                333 to ("Trainer WantedGuest" to 17500),
                534 to ("Trainer ThirdTrainer" to 17500),
            )
        val inspected = mutableListOf<Int>()

        val picked =
            LegacyParentPicker.selectVerifiedGuestCandidate(listOf(wrongFirst, wantedSecond, otherThird), 17500, "WantedGuest", { error("unexpected scroll") }) { cell ->
                inspected += cell.cx
                detailsByCx.getValue(cell.cx)
            }

        assertEquals(wantedSecond, picked, "Must skip first equal-rated guest and select requested trainer placed second")
        assertEquals(listOf(126, 333), inspected, "Must verify candidates in order and stop once verified match is found")

        // Cached-rating collision where only another trainer holds the cached score -> returns null (never picks wrong card).
        val staleCollision =
            LegacyParentPicker.selectVerifiedGuestCandidate(listOf(higher, wrongFirst, lower), 17500, "WantedGuest", { error("unexpected scroll") }) { cell ->
                detailsByCx.getValue(cell.cx)
            }
        assertNull(staleCollision, "Colliding cached guest rating must reject mismatching trainer and return null")
    }

    @Test
    fun navigatorRatingSelectionNeverBlindlyUsesFirstOrNullAndVerifiesGuestIdentity() {
        val nav = navigatorSource()
        val selectByRating =
            nav.substringAfter("private fun selectLegacyByRatingScore(").substringBefore("private fun selectGuestLegacyByTrainerName(")
        assertFalse(selectByRating.contains("cells.firstOrNull"), "selectLegacyByRatingScore must never blindly pick cells.firstOrNull on duplicate ratings")
        assertTrue(selectByRating.contains("LegacyParentPicker.selectVerifiedGuestCandidate("), "Guest rating hits must verify trainer identity via selectVerifiedGuestCandidate")
        assertTrue(selectByRating.contains("verifyGuestCellMatchesTarget("), "Guest rating hits must open Details to verify trainer identity")
        assertTrue(selectByRating.contains("LegacyParentPicker.resolveRatingCell("), "Non-guest rating hits must reject Ambiguous duplicates via resolveRatingCell")

        val pickSlot = nav.substringAfter("private fun pickLegacyForSlot(").substringBefore("private fun isLegacyPickerOpen(")
        assertTrue(pickSlot.contains("LegacyParentPicker.invalidateGuestRating("), "Missed cached guest rating must invalidate stale cache entry before falling back")
        assertTrue(selectByRating.contains("LegacyParentPicker.needsTopUncoverScroll("), "Clipped top-row targets must nudge up into full view before verification/selection")
        assertTrue(selectByRating.contains("LegacyParentPicker.ROW_STEP_DURATION_MS"), "One-row boundary steps must use controlled zero-fling swipe timing")
        val verifyGuest = nav.substringAfter("private fun verifyGuestCellMatchesTarget(").substringBefore("private fun legacyRatingWindow(")
        assertTrue(verifyGuest.contains("awaitUmamusumeDetailsOpen("), "Guest Details verification must poll for modal open instead of single-frame fail-closed")
        assertTrue(verifyGuest.contains("LegacyParentPicker.safeCardTouchY("), "Guest Details long-press must use safeCardTouchY")
    }

    @Test
    fun topClippedRowTriggersUncoverAndSafeTouchStaysAboveNextRow() {
        val clippedTop = LegacyGridCell(score = 17500, cx = 126, pillCy = 1057, portraitCy = 956, state = LegacyCardState.SELECTABLE)
        val clippedMid = LegacyGridCell(score = 17500, cx = 126, pillCy = 1093, portraitCy = 992, state = LegacyCardState.SELECTABLE)
        val centeredRow = LegacyGridCell(score = 17500, cx = 126, pillCy = 1328, portraitCy = 1227, state = LegacyCardState.SELECTABLE)
        val blockedClipped = clippedTop.copy(state = LegacyCardState.BLOCKED)

        assertTrue(LegacyParentPicker.needsTopUncoverScroll(listOf(clippedTop, centeredRow.copy(score = 17200)), 17500))
        assertTrue(LegacyParentPicker.needsTopUncoverScroll(listOf(clippedMid), 17500))
        assertFalse(LegacyParentPicker.needsTopUncoverScroll(listOf(centeredRow), 17500))
        assertFalse(LegacyParentPicker.needsTopUncoverScroll(listOf(blockedClipped), 17500))

        val extremeY = LegacyParentPicker.safeCardTouchY(clippedTop)
        assertTrue(extremeY in (LegacyParentPicker.GRID_TOP_Y + 8)..clippedTop.pillCy, "Extreme clipped top row touchY=$extremeY must stay inside Row 0 pill (<= ${clippedTop.pillCy})")
        val midY = LegacyParentPicker.safeCardTouchY(clippedMid)
        assertTrue(midY in (LegacyParentPicker.GRID_TOP_Y + 8) until clippedMid.pillCy, "Clipped top row touchY=$midY must stay above Row 0 pill bottom")
        assertEquals(1227, LegacyParentPicker.safeCardTouchY(centeredRow))

        // Close-range directional steps use slow controlled duration to prevent 2-row fling overshoot.
        val nearDown = LegacyParentPicker.chooseRatingScrollStep(17500, listOf(18200, 17800, 17600), isAsc = false)
        assertTrue(nearDown.scrollDownList)
        assertTrue(nearDown.durationMs >= 750L, "Close-range scroll duration (${nearDown.durationMs}ms) must suppress fling overshoot")
        assertTrue(nearDown.dragPx <= 200)
    }

    @Test
    fun findRatingPillCenterYsRejectsSingleColumnRemovePhantomAndHasRatingPillAtSkipsRemoveWhileKeepingBlocked() {
        val realCols = setOf(333, 534, 735, 936)
        val luma: (Int, Int) -> Int = { x, y ->
            when {
                // Remove tile noisy text-banner edge at y=1183 inside col 0 (cx=126 +/- 46):
                x in 80..172 && y == 1183 -> if (x % 2 == 0) 189 else 211
                x in 80..172 && y in 1181..1182 -> 250
                x in 80..172 && y in 1166..1179 -> if (x % 5 == 0) 76 else 255
                // Real Row 0 pills (cols 1..4) with bottom border at y=1281:
                realCols.any { x in (it - 46) until (it + 46) } && y == 1281 -> 210
                realCols.any { x in (it - 46) until (it + 46) } && y in 1279..1280 -> 254
                realCols.any { x in (it - 46) until (it + 46) } && y in 1263..1278 -> if (x % 4 == 0) 83 else 255
                // Dimmed '! Duplicate' pill at cx=735 with bottom border at y=1456:
                x in (735 - 46) until (735 + 46) && y == 1456 -> 132
                x in (735 - 46) until (735 + 46) && y in 1454..1455 -> 173
                x in (735 - 46) until (735 + 46) && y in 1438..1453 -> if (x % 4 == 0) 32 else 173
                else -> 248
            }
        }

        val centers = LegacyParentPicker.findRatingPillCenterYs(1080, 1920, luma)
        assertEquals(listOf(1266), centers, "Must reject single-column Remove phantom row at y=1168 and keep real Row 0 pillCy=1266")
        assertFalse(LegacyParentPicker.hasRatingPillAt(1080, 1920, luma, 126, 1266), "Remove tile at Col 0 must not report a rating pill")
        for (cx in realCols) {
            assertTrue(LegacyParentPicker.hasRatingPillAt(1080, 1920, luma, cx, 1266), "Real card at cx=$cx must report a rating pill")
        }
        assertTrue(
            LegacyParentPicker.hasRatingPillAt(1080, 1920, luma, 735, 1441),
            "Dimmed '! Duplicate' card must still report a rating pill so blocked cards remain ordered",
        )
        assertFalse(LegacyParentPicker.hasRatingPillAt(1080, 1920, luma, 126, 1168), "Phantom Remove banner must fail hasRatingPillAt")
        val readCells = navigatorSource().substringAfter("private fun readVisibleLegacyRatingCells(").substringBefore("private fun scrollLegacyGrid(")
        assertTrue(readCells.contains("LegacyParentPicker.hasRatingPillAt("), "readVisibleLegacyRatingCells must gate OCR per cell with hasRatingPillAt")
    }

    @Test
    fun findTrainerInfoIconLeftXLocatesSlateRingAndIgnoresWarmBrownTrainerText() {
        // Synthetic 560x70 Trainer banner: warm-brown name text at x=180..280, circular slate (i) ring at x=290..340.
        val rgb: (Int, Int) -> Triple<Int, Int, Int> = { x, y ->
            val dx = x - 315.0
            val dy = y - 35.0
            val dist = kotlin.math.hypot(dx, dy)
            when {
                // Dark slate-purple ring (radius 22..26): cool tone (b > r, luma < 120).
                dist in 21.5..26.5 -> Triple(88, 86, 114)
                // Warm-brown trainer name glyphs at x=180..280 (r >> b): must NEVER trigger cool-ring detection.
                x in 180..280 && y in 18..52 -> Triple(121, 64, 22)
                // Warm-brown 'i' inside ring:
                x in 312..318 && y in 20..50 -> Triple(121, 64, 22)
                else -> Triple(240, 238, 232)
            }
        }
        val cutX = LegacyParentPicker.findTrainerInfoIconLeftX(560, 70, rgb)
        assertNotNull(cutX, "Must locate the circular slate (i) ring left edge")
        assertTrue(cutX!! in 285..292, "Cut X=$cutX must land strictly between trainer text (<=280) and (i) ring (>=290)")

        // Without any (i) ring, returns null so caller keeps full crop width.
        val noRing =
            LegacyParentPicker.findTrainerInfoIconLeftX(
                width = 560,
                height = 70,
                rgbAt = { x, y -> if (x in 180..280 && y in 18..52) Triple(121, 64, 22) else Triple(240, 238, 232) },
            )
        assertNull(noRing)

        val readDetails = navigatorSource().substringAfter("private fun readLegacyDetailsIdentity(").substringBefore("private fun dismissSkillDetailsOverlayIfOpen(")
        assertTrue(readDetails.contains("LegacyParentPicker.findTrainerInfoIconLeftX("), "readLegacyDetailsIdentity must clip OCR left of the (i) info icon")
    }
}
