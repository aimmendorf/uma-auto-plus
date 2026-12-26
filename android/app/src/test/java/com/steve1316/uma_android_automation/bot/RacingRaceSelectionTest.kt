package com.steve1316.uma_android_automation.bot

import com.steve1316.uma_android_automation.bot.Racing.Companion.FAN_EMERGENCY_TURN_WINDOW
import com.steve1316.uma_android_automation.bot.Racing.Companion.admitsSingleStarRowsForGradedGoal
import com.steve1316.uma_android_automation.bot.Racing.Companion.canonicalizeRaceLabelForLookup
import com.steve1316.uma_android_automation.bot.Racing.Companion.countsForGoalGrade
import com.steve1316.uma_android_automation.bot.Racing.Companion.enterablePredictionAnchors
import com.steve1316.uma_android_automation.bot.Racing.Companion.goalGradeDbLabels
import com.steve1316.uma_android_automation.bot.Racing.Companion.goalGradeLabel
import com.steve1316.uma_android_automation.bot.Racing.Companion.indexOfBestByTierThenFans
import com.steve1316.uma_android_automation.bot.Racing.Companion.isFanEmergency
import com.steve1316.uma_android_automation.bot.Racing.Companion.isG1TrophyTurnEligible
import com.steve1316.uma_android_automation.bot.Racing.Companion.isSmartRaceDay
import com.steve1316.uma_android_automation.bot.Racing.Companion.matchesPreferredSurface
import com.steve1316.uma_android_automation.bot.Racing.Companion.mergePredictionAnchors
import com.steve1316.uma_android_automation.bot.Racing.Companion.minimumGoalGrade
import com.steve1316.uma_android_automation.bot.Racing.Companion.normalizePreferredDistances
import com.steve1316.uma_android_automation.bot.Racing.Companion.normalizePreferredGrades
import com.steve1316.uma_android_automation.bot.Racing.Companion.parsePreferenceList
import com.steve1316.uma_android_automation.bot.Racing.Companion.requirementForcesExtraRace
import com.steve1316.uma_android_automation.bot.Racing.Companion.restrictsToG1Only
import com.steve1316.uma_android_automation.types.PredictionTier
import com.steve1316.uma_android_automation.types.RaceGrade
import com.steve1316.uma_android_automation.types.TrackDistance
import com.steve1316.uma_android_automation.types.TrackSurface
import com.steve1316.uma_android_automation.utils.CustomImageUtils.RaceDetails
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.opencv.core.Point
import java.io.File

/**
 * Unit tests for the race-list prediction anchor merging, the tier-aware extra-race
 * selection, and the fan-emergency policy predicate.
 */
@DisplayName("Racing Race Selection Tests")
class RacingRaceSelectionTest {
    // ////////////////////////////////////////////////////////////////////////////////////////////
    // isFanEmergency

    @Test
    @DisplayName("Fan emergency requires an unmet fan goal")
    fun fanEmergencyRequiresFanRequirement() {
        assertFalse(isFanEmergency(hasFanRequirement = false, turnsRemaining = 2))
    }

    @Test
    @DisplayName("Fan emergency activates inside the turn window")
    fun fanEmergencyInsideWindow() {
        assertTrue(isFanEmergency(hasFanRequirement = true, turnsRemaining = 0))
        assertTrue(isFanEmergency(hasFanRequirement = true, turnsRemaining = FAN_EMERGENCY_TURN_WINDOW))
    }

    @Test
    @DisplayName("Fan emergency stays off outside the turn window")
    fun fanEmergencyOutsideWindow() {
        assertFalse(isFanEmergency(hasFanRequirement = true, turnsRemaining = FAN_EMERGENCY_TURN_WINDOW + 1))
    }

    @Test
    @DisplayName("Fan emergency stays off when the turns-remaining OCR failed")
    fun fanEmergencyOcrFailure() {
        assertFalse(isFanEmergency(hasFanRequirement = true, turnsRemaining = -1))
    }

    // ////////////////////////////////////////////////////////////////////////////////////////////
    // requirementForcesExtraRace - the extra-race eligibility gate (integration boundary for the
    // Grand Concert fan-deferral: a deferred fan requirement must not re-force a race here).

    @Test
    @DisplayName("Case A: a deferred fan requirement alone does not force an extra race")
    fun deferredFanRequirementAloneDoesNotForceRace() {
        // Fan requirement active, deferred this turn, nothing else: the eligibility gate must not
        // force a race. Before the fan arm was excluded here, this same flag re-forced the race the
        // campaign had just deferred - the leak this test locks shut.
        assertFalse(
            requirementForcesExtraRace(
                enableForceRacing = false,
                hasFanRequirement = true,
                hasTrophyRequirement = false,
                hasInsufficientGoalRacePtsRequirement = false,
                ignoreFanRequirement = true,
            ),
        )
    }

    @Test
    @DisplayName("Case B: an independent race reason still forces a race under a deferred fan requirement")
    fun independentReasonStillForcesRaceWhileFanDeferred() {
        // Trophy, goal-points, and force-racing each still force the race even while the fan arm is
        // deferred; only the fan arm is suppressed.
        assertTrue(
            requirementForcesExtraRace(false, hasFanRequirement = true, hasTrophyRequirement = true, hasInsufficientGoalRacePtsRequirement = false, ignoreFanRequirement = true),
        )
        assertTrue(
            requirementForcesExtraRace(false, hasFanRequirement = true, hasTrophyRequirement = false, hasInsufficientGoalRacePtsRequirement = true, ignoreFanRequirement = true),
        )
        assertTrue(
            requirementForcesExtraRace(enableForceRacing = true, hasFanRequirement = true, hasTrophyRequirement = false, hasInsufficientGoalRacePtsRequirement = false, ignoreFanRequirement = true),
        )
    }

    @Test
    @DisplayName("Case C: a non-deferred fan requirement forces a race exactly as before")
    fun nonDeferredFanRequirementStillForcesRace() {
        assertTrue(
            requirementForcesExtraRace(false, hasFanRequirement = true, hasTrophyRequirement = false, hasInsufficientGoalRacePtsRequirement = false, ignoreFanRequirement = false),
        )
    }

    @Test
    @DisplayName("Case D: the default (non-GC) caller is unchanged; no requirement means no forced race")
    fun defaultCallerUnchanged() {
        // ignoreFanRequirement = false is the default for every existing caller, so a fan requirement
        // still forces a race and an empty requirement set still does not.
        assertTrue(
            requirementForcesExtraRace(false, hasFanRequirement = true, hasTrophyRequirement = false, hasInsufficientGoalRacePtsRequirement = false, ignoreFanRequirement = false),
        )
        assertFalse(
            requirementForcesExtraRace(false, hasFanRequirement = false, hasTrophyRequirement = false, hasInsufficientGoalRacePtsRequirement = false, ignoreFanRequirement = false),
        )
        // The ignore flag only affects the fan arm: with no fan requirement it changes nothing.
        assertFalse(
            requirementForcesExtraRace(false, hasFanRequirement = false, hasTrophyRequirement = false, hasInsufficientGoalRacePtsRequirement = false, ignoreFanRequirement = true),
        )
    }

    // ////////////////////////////////////////////////////////////////////////////////////////////
    // mergePredictionAnchors

    @Test
    @DisplayName("Doubles alone merge to double-tier anchors sorted by y")
    fun mergeDoublesOnly() {
        val merged = mergePredictionAnchors(listOf(Point(900.0, 800.0), Point(900.0, 400.0)), emptyList())
        assertEquals(2, merged.size)
        assertEquals(400.0, merged[0].location.y)
        assertEquals(800.0, merged[1].location.y)
        assertTrue(merged.all { it.tier == PredictionTier.DOUBLE })
    }

    @Test
    @DisplayName("Singles alone merge to single-tier anchors")
    fun mergeSinglesOnly() {
        val merged = mergePredictionAnchors(emptyList(), listOf(Point(900.0, 400.0), Point(900.0, 600.0)))
        assertEquals(2, merged.size)
        assertTrue(merged.all { it.tier == PredictionTier.SINGLE })
    }

    @Test
    @DisplayName("A single match on the same row as a double is dropped")
    fun mergeDropsSingleOnSameRowAsDouble() {
        // A single-star template can weakly match inside a taller star stack ~30px off-center.
        val merged =
            mergePredictionAnchors(
                listOf(Point(900.0, 400.0)),
                listOf(Point(905.0, 430.0), Point(900.0, 650.0)),
            )
        assertEquals(2, merged.size)
        assertEquals(PredictionTier.DOUBLE, merged[0].tier)
        assertEquals(400.0, merged[0].location.y)
        assertEquals(PredictionTier.SINGLE, merged[1].tier)
        assertEquals(650.0, merged[1].location.y)
    }

    @Test
    @DisplayName("Duplicate single matches within one badge are deduplicated")
    fun mergeDropsDuplicateSingles() {
        val merged = mergePredictionAnchors(emptyList(), listOf(Point(900.0, 400.0), Point(902.0, 425.0)))
        assertEquals(1, merged.size)
        assertEquals(400.0, merged[0].location.y)
    }

    @Test
    @DisplayName("Starless points become none-tier anchors sorted with the rest")
    fun mergeStarlessOnly() {
        val merged = mergePredictionAnchors(emptyList(), emptyList(), listOf(Point(881.0, 600.0), Point(881.0, 400.0)))
        assertEquals(2, merged.size)
        assertEquals(400.0, merged[0].location.y)
        assertTrue(merged.all { it.tier == PredictionTier.NONE })
    }

    @Test
    @DisplayName("A starless point on the same row as a star anchor is dropped")
    fun mergeDropsStarlessOnStarRow() {
        // The fans icon exists on every row, so rows with a real prediction icon produce both a
        // star match and a projected starless point. The real tier must win.
        val merged =
            mergePredictionAnchors(
                listOf(Point(900.0, 400.0)),
                listOf(Point(900.0, 650.0)),
                listOf(Point(902.0, 402.0), Point(898.0, 648.0), Point(900.0, 880.0)),
            )
        assertEquals(3, merged.size)
        assertEquals(PredictionTier.DOUBLE, merged[0].tier)
        assertEquals(PredictionTier.SINGLE, merged[1].tier)
        assertEquals(PredictionTier.NONE, merged[2].tier)
        assertEquals(880.0, merged[2].location.y)
    }

    @Test
    @DisplayName("Rows a full entry apart are kept separate")
    fun mergeKeepsSeparateRows() {
        // Race list rows are ~200px apart; nothing at that distance may be merged.
        val merged =
            mergePredictionAnchors(
                listOf(Point(900.0, 400.0)),
                listOf(Point(900.0, 600.0)),
            )
        assertEquals(2, merged.size)
    }

    @Test
    @DisplayName("A fans row re-anchors a coincident single star onto the fans glyph, keeping tier")
    fun mergeReanchorsSingleOntoFansRow() {
        // Grand Concert regression (live turn-14 fixture): a row's distance-aptitude star cross-fires
        // the single-star template ~47px below the row's name line, while the row's fans glyph projects
        // onto the name line. The row must survive at the fans-glyph position (correct name OCR), not at
        // the aptitude star's y, and keep the star-derived tier.
        val fansRow1 = Point(881.0, 1194.5) // Hakodate row fans glyph, no nearby star
        val fansRow2 = Point(881.0, 1424.5) // Chukyo row fans glyph, on the name line
        val aptitudeStar = Point(881.0, 1471.0) // Chukyo aptitude star, below the name line
        val merged = mergePredictionAnchors(emptyList(), listOf(aptitudeStar), listOf(fansRow1, fansRow2))
        assertEquals(2, merged.size)
        assertEquals(PredictionTier.NONE, merged[0].tier)
        assertEquals(1194.5, merged[0].location.y)
        // Re-anchored from the aptitude star (1471) onto the fans glyph (1424.5); tier kept.
        assertEquals(PredictionTier.SINGLE, merged[1].tier)
        assertEquals(1424.5, merged[1].location.y)
    }

    @Test
    @DisplayName("A double star coincident with a fans glyph re-anchors onto the fans point")
    fun mergeReanchorsDoubleOntoFansRow() {
        val merged = mergePredictionAnchors(listOf(Point(900.0, 400.0)), emptyList(), listOf(Point(900.0, 405.0)))
        assertEquals(1, merged.size)
        assertEquals(PredictionTier.DOUBLE, merged[0].tier)
        assertEquals(405.0, merged[0].location.y)
    }

    @Test
    @DisplayName("With no starless points, star anchors keep their own positions (production path)")
    fun mergeWithoutStarlessKeepsStarPositions() {
        // findPredictionAnchors(includeStarless = false) passes no starless points, so the re-anchor
        // branch never runs and every anchor stays at its star match. This is the production Standard
        // Racing initial-detection path and must be unchanged by the fans re-anchor fix.
        val merged = mergePredictionAnchors(listOf(Point(900.0, 400.0)), listOf(Point(900.0, 650.0)))
        assertEquals(2, merged.size)
        assertEquals(400.0, merged[0].location.y)
        assertEquals(650.0, merged[1].location.y)
    }

    // ////////////////////////////////////////////////////////////////////////////////////////////
    // indexOfBestByTierThenFans

    @Test
    @DisplayName("Among equal tiers the highest fan count wins")
    fun selectionPicksMaxFansWithinTier() {
        val races =
            listOf(
                RaceDetails(2000, true),
                RaceDetails(7000, true),
                RaceDetails(3300, true),
            )
        assertEquals(1, indexOfBestByTierThenFans(races))
    }

    @Test
    @DisplayName("A double-star race beats a bigger single-star race")
    fun selectionPrefersTierOverFans() {
        val races =
            listOf(
                RaceDetails(15000, false, predictionTier = PredictionTier.SINGLE),
                RaceDetails(1200, true),
            )
        assertEquals(1, indexOfBestByTierThenFans(races))
    }

    @Test
    @DisplayName("With singles only, the highest fan count wins")
    fun selectionFallsBackToBestSingle() {
        val races =
            listOf(
                RaceDetails(1500, false, predictionTier = PredictionTier.SINGLE),
                RaceDetails(3300, false, predictionTier = PredictionTier.SINGLE),
                RaceDetails(-1, false),
            )
        assertEquals(1, indexOfBestByTierThenFans(races))
    }

    @Test
    @DisplayName("A single-star race beats a row with no prediction icon")
    fun selectionPrefersSingleOverNone() {
        val races =
            listOf(
                RaceDetails(5000, false),
                RaceDetails(800, false, predictionTier = PredictionTier.SINGLE),
            )
        assertEquals(1, indexOfBestByTierThenFans(races))
    }

    @Test
    @DisplayName("An empty list returns -1")
    fun selectionEmptyList() {
        assertEquals(-1, indexOfBestByTierThenFans(emptyList()))
    }

    // ////////////////////////////////////////////////////////////////////////////////////////////
    // RaceDetails tier default

    @Test
    @DisplayName("RaceDetails derives its tier from hasDoublePredictions when not specified")
    fun raceDetailsTierDefault() {
        assertEquals(PredictionTier.DOUBLE, RaceDetails(1000, true).predictionTier)
        assertEquals(PredictionTier.NONE, RaceDetails(1000, false).predictionTier)
    }

    // ////////////////////////////////////////////////////////////////////////////////////////////
    // canonicalizeRaceLabelForLookup (O/0 distance-token fix)

    @Test
    @DisplayName("an uppercase O inside a distance token is fixed to 0")
    fun canonFixesDistanceToken() {
        assertEquals("Chukyo Turf 1600m (Mile) Left", canonicalizeRaceLabelForLookup("Chukyo Turf 160Om (Mile) Left"))
        assertEquals("1600m", canonicalizeRaceLabelForLookup("160Om"))
    }

    @Test
    @DisplayName("multiple O in one distance token are all fixed")
    fun canonFixesMultipleO() {
        assertEquals("Kyoto Turf 1600m (Mile) Right", canonicalizeRaceLabelForLookup("Kyoto Turf 16OOm (Mile) Right"))
    }

    @Test
    @DisplayName("a stray O after four digits is deleted instead of becoming a five-digit distance")
    fun canonDeletesExtraO() {
        assertEquals("Nakayama Turf 2000m (Med) Right / Inner", canonicalizeRaceLabelForLookup("Nakayama Turf 2000Om (Med) Right / Inner"))
        assertEquals("Nakayama Turf 2500m (Long) Right / Outer", canonicalizeRaceLabelForLookup("Nakayama Turf 2500Om (Long) Right / Outer"))
        assertEquals("Morioka Dirt 1600m (Mile) Left", canonicalizeRaceLabelForLookup("Morioka Dirt 1600Om (Mile) Left"))
        assertEquals("Fukushima Turf 1800m (Mile) Right", canonicalizeRaceLabelForLookup("Fukushima Turf 1800Om (Mile) Right"))
        assertEquals("2200m", canonicalizeRaceLabelForLookup("2200Om"))
    }

    @Test
    @DisplayName("a distance token with no usable four-digit reading keeps the plain O-to-0 result")
    fun canonKeepsPlainResultWithoutFourDigits() {
        assertEquals("Nakayama Turf 20000m (Med) Right", canonicalizeRaceLabelForLookup("Nakayama Turf 20000m (Med) Right")) // no O: unchanged
        assertEquals("40000m", canonicalizeRaceLabelForLookup("4000Om")) // deleted form 4000m is not a race distance
        assertEquals("200000m", canonicalizeRaceLabelForLookup("200OOOm")) // neither variant has four digits
    }

    @Test
    @DisplayName("a valid distance token is left unchanged")
    fun canonLeavesValidDistance() {
        assertEquals("Chukyo Turf 1600m (Mile) Left", canonicalizeRaceLabelForLookup("Chukyo Turf 1600m (Mile) Left"))
    }

    @Test
    @DisplayName("venue words, grade badges, and unrelated O characters are never rewritten")
    fun canonLeavesNonDistanceO() {
        assertEquals("Tokyo Turf 2400m (Long) Left", canonicalizeRaceLabelForLookup("Tokyo Turf 2400m (Long) Left")) // Tokyo O untouched
        assertEquals("Ooi Dirt 2000m (Long) Left", canonicalizeRaceLabelForLookup("Ooi Dirt 2000m (Long) Left")) // Ooi venue untouched
        assertEquals("OP", canonicalizeRaceLabelForLookup("OP")) // grade badge untouched
        assertEquals("O", canonicalizeRaceLabelForLookup("O")) // a lone O is not a distance token
        assertEquals("Om", canonicalizeRaceLabelForLookup("Om")) // no digit -> not a distance token
    }

    // ---- routing reachability for a facts-derived Grand Concert fan requirement ----
    // These pin, without touching routing code, that once checkRacingRequirements sets
    // hasFanRequirement=true from committed Grand Concert facts, the existing consumers force the
    // race and reach the dedicated forced-fan selector branch.

    @Test
    @DisplayName("a facts-derived fan requirement forces extra-race eligibility, and a reviewed defer suppresses only the fan arm")
    fun factsFanRequirementForcesEligibility() {
        // hasFanRequirement=true (from facts) forces eligibility even with force racing and farming off.
        assertTrue(
            requirementForcesExtraRace(false, hasFanRequirement = true, hasTrophyRequirement = false, hasInsufficientGoalRacePtsRequirement = false, ignoreFanRequirement = false),
        )
        // A future reviewed deferral (ignoreFanRequirement=true) suppresses ONLY the fan arm.
        assertFalse(
            requirementForcesExtraRace(false, hasFanRequirement = true, hasTrophyRequirement = false, hasInsufficientGoalRacePtsRequirement = false, ignoreFanRequirement = true),
        )
        // Trophy and goal-points remain independent reasons to race even while the fan arm is suppressed.
        assertTrue(
            requirementForcesExtraRace(false, hasFanRequirement = true, hasTrophyRequirement = true, hasInsufficientGoalRacePtsRequirement = false, ignoreFanRequirement = true),
        )
        assertTrue(
            requirementForcesExtraRace(false, hasFanRequirement = true, hasTrophyRequirement = false, hasInsufficientGoalRacePtsRequirement = true, ignoreFanRequirement = true),
        )
    }

    @Test
    @DisplayName("a facts-derived fan requirement reaches the GC forced-fan branch (trophy/goal-points absent, GC only)")
    fun factsFanRequirementReachesGcBranch() {
        // processStandardRacing computes fanPressureActive = bFanEmergencyActive || hasFanRequirement.
        // With hasFanRequirement=true from facts (bFanEmergencyActive stays false in GC), the branch applies.
        assertTrue(
            GrandConcertFanRaceSelector.appliesToForcedRace(scenarioIsGrandConcert = true, fanPressureActive = true, hasTrophyRequirement = false, hasInsufficientGoalRacePtsRequirement = false),
        )
        // A trophy or goal-points requirement keeps the generic path; the GC fan branch does not apply.
        assertFalse(
            GrandConcertFanRaceSelector.appliesToForcedRace(scenarioIsGrandConcert = true, fanPressureActive = true, hasTrophyRequirement = true, hasInsufficientGoalRacePtsRequirement = false),
        )
        assertFalse(
            GrandConcertFanRaceSelector.appliesToForcedRace(scenarioIsGrandConcert = true, fanPressureActive = true, hasTrophyRequirement = false, hasInsufficientGoalRacePtsRequirement = true),
        )
        // A non-Grand-Concert scenario never takes the GC fan branch even under fan pressure.
        assertFalse(
            GrandConcertFanRaceSelector.appliesToForcedRace(scenarioIsGrandConcert = false, fanPressureActive = true, hasTrophyRequirement = false, hasInsufficientGoalRacePtsRequirement = false),
        )
    }

    // ////////////////////////////////////////////////////////////////////////////////////////////
    // restrictsToG1Only - the positive goal-criteria decision that gates race-list filtering.
    //
    // These pin the correctness core of the goal-tier reader: race selection restricts to G1 only
    // when the criteria line was positively read as "In G1,", and never from a mere failure to read
    // Pre-OP or G3. An unread tier (null) must stay permissive, or a criteria line the game shrank
    // to fit its slot filters the list to zero on a G1-less turn and cancels required racing until
    // the career goal expires. The scale-sweep template match and readGoalCriteriaTier() themselves
    // need OpenCV and a real Bitmap, so they are validated on-device, not here - the same boundary
    // upstream draws by unit-testing only the pure decision.

    @Test
    @DisplayName("A positively read Pre-OP-or-above goal never restricts to G1")
    fun preOpDoesNotRestrictToG1() {
        assertFalse(restrictsToG1Only(GoalCriteriaTier.PRE_OP_OR_ABOVE))
    }

    @Test
    @DisplayName("A positively read G3-or-above goal never restricts to G1")
    fun g3DoesNotRestrictToG1() {
        assertFalse(restrictsToG1Only(GoalCriteriaTier.G3_OR_ABOVE))
    }

    @Test
    @DisplayName("A positively read G1-only goal restricts to G1")
    fun g1OnlyRestrictsToG1() {
        assertTrue(restrictsToG1Only(GoalCriteriaTier.G1_ONLY))
    }

    @Test
    @DisplayName("An unreadable criteria tier (null) stays permissive and does not restrict to G1")
    fun unknownTierStaysPermissive() {
        // The career-loss regression guard: an unread goal must race any grade rather than be treated
        // as G1-only, which on a turn with no G1 in the pool would cancel racing and expire the goal.
        assertFalse(restrictsToG1Only(null))
    }

    @Test
    @DisplayName("G1_ONLY is the only tier that restricts race selection to G1")
    fun onlyG1OnlyRestricts() {
        // Enumerate every tier plus the unread case so a future tier added to the enum cannot silently
        // start restricting to G1 without a deliberate decision here.
        val restricting = (GoalCriteriaTier.entries + listOf<GoalCriteriaTier?>(null)).filter { restrictsToG1Only(it) }
        assertEquals(listOf(GoalCriteriaTier.G1_ONLY), restricting)
    }

    // ////////////////////////////////////////////////////////////////////////////////////////////
    // admitsSingleStarRowsForGradedGoal / enterablePredictionAnchors

    private fun near(turnsRemaining: Int) = turnsRemaining in 0..FAN_EMERGENCY_TURN_WINDOW

    @Test
    @DisplayName("A G1-only goal admits single-star rows inside the deadline window")
    fun g1GoalAdmitsSinglesNearDeadline() {
        for (turnsRemaining in 0..FAN_EMERGENCY_TURN_WINDOW) {
            assertTrue(admitsSingleStarRowsForGradedGoal(true, near(turnsRemaining), turnsRemaining, countdownReadable = true), "turnsRemaining=$turnsRemaining")
        }
    }

    @Test
    @DisplayName("A G1-only goal far from its deadline keeps single-star rows out")
    fun g1GoalFarFromDeadlineKeepsSinglesOut() {
        val turnsRemaining = FAN_EMERGENCY_TURN_WINDOW + 1
        assertFalse(admitsSingleStarRowsForGradedGoal(true, near(turnsRemaining), turnsRemaining, countdownReadable = true))
        assertFalse(admitsSingleStarRowsForGradedGoal(true, near(11), 11, countdownReadable = true))
    }

    @Test
    @DisplayName("An unread G1-goal deadline errs toward admitting single-star rows")
    fun g1GoalUnreadDeadlineAdmitsSingles() {
        assertTrue(admitsSingleStarRowsForGradedGoal(true, false, Int.MAX_VALUE, countdownReadable = true))
    }

    @Test
    @DisplayName("A scenario that never reads the countdown (Grand Concert) does not admit on an unread deadline")
    fun unreadableCountdownDoesNotAdmitSingles() {
        assertFalse(admitsSingleStarRowsForGradedGoal(true, false, Int.MAX_VALUE, countdownReadable = false))
        assertTrue(admitsSingleStarRowsForGradedGoal(true, true, 0, countdownReadable = false))
    }

    @Test
    @DisplayName("Without a G1-only goal the deadline never admits single-star rows")
    fun noG1GoalNeverAdmitsSingles() {
        assertFalse(admitsSingleStarRowsForGradedGoal(false, true, 0, countdownReadable = true))
        assertFalse(admitsSingleStarRowsForGradedGoal(false, false, Int.MAX_VALUE, countdownReadable = true))
    }

    @Test
    @DisplayName("Junior G1 replay: the T23 and T24 single-star G1 rows become enterable near the deadline")
    fun juniorG1ReplayAdmitsSingleStarRows() {
        // Race-list matches logged at turns 23 and 24 (1080x1920): row 1 a double-star Pre-OP, row 2 a single-star G1 the old rule dropped.
        val anchors = mergePredictionAnchors(listOf(Point(881.0, 1197.0)), listOf(Point(881.0, 1244.0), Point(881.0, 1427.0)))
        assertEquals(listOf(PredictionTier.DOUBLE, PredictionTier.SINGLE), anchors.map { it.tier })
        assertEquals(1, enterablePredictionAnchors(anchors, allowSingles = false).size)

        // Goal deadline at the end of turn 24.
        for ((turn, turnsRemaining) in listOf(23 to 1, 24 to 0)) {
            val allowSingles = admitsSingleStarRowsForGradedGoal(true, near(turnsRemaining), turnsRemaining, countdownReadable = true)
            val enterable = enterablePredictionAnchors(anchors, allowSingles)
            assertEquals(2, enterable.size, "turn $turn")
            assertEquals(1427.0, enterable[1].location.y, "turn $turn")
        }
    }

    @Test
    @DisplayName("Once G1-filtered, the single-star G1 is the pick; a double-star G1 still outranks it")
    fun g1FilteredSingleIsPicked() {
        assertEquals(0, indexOfBestByTierThenFans(listOf(RaceDetails(7000, false, predictionTier = PredictionTier.SINGLE))))
        val bothG1 =
            listOf(
                RaceDetails(7000, false, predictionTier = PredictionTier.SINGLE),
                RaceDetails(6500, true),
            )
        assertEquals(1, indexOfBestByTierThenFans(bothG1))
    }

    // ////////////////////////////////////////////////////////////////////////////////////////////
    // minimumGoalGrade / countsForGoalGrade / goalGradeLabel

    @Test
    @DisplayName("Each read goal tier maps to its minimum grade; an unread tier has none")
    fun goalTierMinimumGrades() {
        assertEquals(RaceGrade.PRE_OP, minimumGoalGrade(GoalCriteriaTier.PRE_OP_OR_ABOVE))
        assertEquals(RaceGrade.G3, minimumGoalGrade(GoalCriteriaTier.G3_OR_ABOVE))
        assertEquals(RaceGrade.G1, minimumGoalGrade(GoalCriteriaTier.G1_ONLY))
        assertEquals(null, minimumGoalGrade(null))
    }

    @Test
    @DisplayName("A G3-or-above goal counts G3, G2 and G1 races and never an OP or Pre-OP race")
    fun g3GoalNeverCountsOpOrPreOp() {
        val counted = RaceGrade.entries.filter { countsForGoalGrade(it, RaceGrade.G3) }
        assertEquals(listOf(RaceGrade.G3, RaceGrade.G2, RaceGrade.G1), counted)
    }

    @Test
    @DisplayName("A Pre-OP-or-above goal counts Pre-OP through G1 but never a maiden, debut, finale or exhibition race")
    fun preOpGoalCountsGradedRacesOnly() {
        val counted = RaceGrade.entries.filter { countsForGoalGrade(it, RaceGrade.PRE_OP) }
        assertEquals(listOf(RaceGrade.PRE_OP, RaceGrade.OP, RaceGrade.G3, RaceGrade.G2, RaceGrade.G1), counted)
    }

    @Test
    @DisplayName("A G1-only goal counts exactly the races the G1 check counted")
    fun g1GoalCountsOnlyG1() {
        for (grade in RaceGrade.entries) {
            assertEquals(grade == RaceGrade.G1, countsForGoalGrade(grade, RaceGrade.G1), "grade=$grade")
        }
    }

    @Test
    @DisplayName("The race DB query uses the races-table grade spellings, including \"Pre-OP\"")
    fun goalGradeDbLabelsMatchRacesTable() {
        // src/data/races.json, which seeds the races table, spells the grades "Pre-OP", "OP", "G3", "G2" and "G1".
        assertEquals(listOf("Pre-OP", "OP", "G3", "G2", "G1"), goalGradeDbLabels(RaceGrade.PRE_OP))
        assertEquals(listOf("G3", "G2", "G1"), goalGradeDbLabels(RaceGrade.G3))
        assertEquals(listOf("G1"), goalGradeDbLabels(RaceGrade.G1))
    }

    @Test
    @DisplayName("Goal log labels keep the G1 wording and name the other tiers")
    fun goalGradeLabels() {
        assertEquals("G1", goalGradeLabel(RaceGrade.G1))
        assertEquals("G3-or-above", goalGradeLabel(RaceGrade.G3))
        assertEquals("Pre-OP-or-above", goalGradeLabel(RaceGrade.PRE_OP))
    }

    @Test
    @DisplayName("For a G3 goal the OP row is filtered out and the single-star G3 is the pick near the deadline, not far from it")
    fun g3GoalPicksSingleStarG3NearDeadline() {
        // Two rows: an OP race with a double star and a G3 with a single star.
        val anchors = mergePredictionAnchors(listOf(Point(881.0, 1197.0)), listOf(Point(881.0, 1427.0)))
        val grades = listOf(RaceGrade.OP, RaceGrade.G3)
        val races = listOf(RaceDetails(1600, true), RaceDetails(3300, false, predictionTier = PredictionTier.SINGLE))
        val gradedGoal = minimumGoalGrade(GoalCriteriaTier.G3_OR_ABOVE) != null

        fun pick(turnsRemaining: Int): Int? {
            val allowSingles = admitsSingleStarRowsForGradedGoal(gradedGoal, near(turnsRemaining), turnsRemaining, countdownReadable = true)
            val enterable = enterablePredictionAnchors(anchors, allowSingles).map { anchors.indexOf(it) }
            val goalRows = enterable.filter { countsForGoalGrade(grades[it], RaceGrade.G3) }
            if (goalRows.isEmpty()) return null
            return goalRows[indexOfBestByTierThenFans(goalRows.map { races[it] })]
        }

        assertEquals(1, pick(turnsRemaining = 2))
        assertEquals(null, pick(turnsRemaining = FAN_EMERGENCY_TURN_WINDOW + 1))
    }

    // ////////////////////////////////////////////////////////////////////////////////////////////
    // normalizePreferredGrades

    @Test
    @DisplayName("Pre-OP setting labels normalize to RaceGrade.PRE_OP.name so Pre-OP races are not filtered out")
    fun preferredGradesNormalizesPreOpSpelling() {
        val presetGrades = listOf("G1", "G2", "G3", "OP", "Pre-OP")
        val normalized = normalizePreferredGrades(presetGrades)
        assertEquals(listOf("G1", "G2", "G3", "OP", "PRE_OP"), normalized)
        assertTrue(RaceGrade.PRE_OP.name in normalized)
        assertEquals(listOf("PRE_OP", "PRE_OP", "PRE_OP"), normalizePreferredGrades(listOf("Pre-OP", "PRE-OP", " pre-op ")))
        assertEquals(listOf("G1"), normalizePreferredGrades(listOf("", "   ", "G1")))
        // Every DB grade label admitted by Pre-OP-or-above resolves to a real RaceGrade enum name.
        val enumNames = RaceGrade.entries.map { it.name }.toSet()
        assertTrue(normalizePreferredGrades(goalGradeDbLabels(RaceGrade.PRE_OP)).all { it in enumNames })
    }

    @Test
    @DisplayName("Blank, malformed JSON, and non-string preference entries fail open or drop bad tokens")
    fun parsePreferenceListDropsBlankTokens() {
        assertEquals(emptyList<String>(), parsePreferenceList(""))
        assertEquals(emptyList<String>(), parsePreferenceList("   "))
        assertEquals(emptyList<String>(), parsePreferenceList("[]"))
        assertEquals(emptyList<String>(), parsePreferenceList(" , , "))
        assertEquals(emptyList<String>(), parsePreferenceList("[G1"))
        assertEquals(emptyList<String>(), parsePreferenceList("[\"G1\""))
        assertEquals(emptyList<String>(), parsePreferenceList("["))
        assertEquals(emptyList<String>(), parsePreferenceList("{}"))
        assertEquals(emptyList<String>(), parsePreferenceList("[null, 1, true, {}]"))
        assertEquals(listOf("G1", "PRE-OP"), parsePreferenceList("""["G1", null, 2, "Pre-OP", ""]"""))
        assertEquals(listOf("G1", "G2"), parsePreferenceList("G1, G2, "))
    }

    @Test
    @DisplayName("Preferred distances map Short to SPRINT and drop blank tokens")
    fun preferredDistancesNormalizesShortSpelling() {
        val normalized = normalizePreferredDistances(parsePreferenceList("""["Short", "Mile", "Medium", "Long"]"""))
        assertEquals(listOf("SPRINT", "MILE", "MEDIUM", "LONG"), normalized)
        assertTrue(TrackDistance.SPRINT.name in normalized)
        assertEquals(emptyList<String>(), normalizePreferredDistances(listOf("", "   ")))
    }

    @Test
    @DisplayName("Preferred surface fails open on blank, Any or unrecognized values and filters Turf vs Dirt")
    fun preferredSurfaceHandlesBlankAnyAndCase() {
        for (permissive in listOf("", "  ", "Any", "any", " ANY ", "Grass", "All", "null")) {
            assertTrue(matchesPreferredSurface(permissive, TrackSurface.TURF), "permissive=$permissive")
            assertTrue(matchesPreferredSurface(permissive, TrackSurface.DIRT), "permissive=$permissive")
        }
        assertTrue(matchesPreferredSurface("Turf", TrackSurface.TURF))
        assertTrue(matchesPreferredSurface(" turf ", TrackSurface.TURF))
        assertFalse(matchesPreferredSurface("Turf", TrackSurface.DIRT))
        assertTrue(matchesPreferredSurface("Dirt", TrackSurface.DIRT))
        assertFalse(matchesPreferredSurface("Dirt", TrackSurface.TURF))
    }

    @Test
    @DisplayName("filterRacesByCriteria parses and normalizes grades, distances and surface before filtering")
    fun filterRacesByCriteriaUsesNormalizePreferredGrades() {
        var dir: File? = File(System.getProperty("user.dir") ?: ".").absoluteFile
        var racingSource: String? = null
        repeat(8) {
            val f = listOf(
                File(dir, "android/app/src/main/java/com/steve1316/uma_android_automation/bot/Racing.kt"),
                File(dir, "app/src/main/java/com/steve1316/uma_android_automation/bot/Racing.kt"),
                File(dir, "src/main/java/com/steve1316/uma_android_automation/bot/Racing.kt"),
            ).firstOrNull { it.isFile }
            if (f != null && racingSource == null) racingSource = f.readText().replace("\r\n", "\n")
            dir = dir?.parentFile
        }
        val body = requireNotNull(racingSource) { "Racing.kt not found" }
            .substringAfter("private fun filterRacesByCriteria(")
            .substringBefore("\n    /**")
        val normGradeIdx = body.indexOf("val preferredGrades = normalizePreferredGrades(parsePreferenceList(preferredGradesString))")
        val normDistIdx = body.indexOf("val preferredDistances = normalizePreferredDistances(parsePreferenceList(preferredTrackDistanceString))")
        val cmpGradeIdx = body.indexOf("preferredGrades.contains(race.grade.name)")
        val cmpDistIdx = body.indexOf("preferredDistances.contains(race.trackDistance.name)")
        assertTrue(normGradeIdx >= 0, "filterRacesByCriteria must parse and normalize preferredGradesString")
        assertTrue(normDistIdx >= 0, "filterRacesByCriteria must parse and normalize preferredTrackDistanceString")
        assertTrue(cmpGradeIdx > normGradeIdx, "grade normalization must happen before comparing race.grade.name")
        assertTrue(cmpDistIdx > normDistIdx, "distance normalization must happen before comparing race.trackDistance.name")
        assertTrue(body.contains("matchesPreferredSurface(preferredTrackSurfaceString, race.trackSurface)"), "surface check must use matchesPreferredSurface")
        assertFalse(
            body.contains("isRequirementActive || matchesPreferredSurface("),
            "fan or trophy requirements must not bypass preferredTerrain in filterRacesByCriteria",
        )
    }

    @Test
    @DisplayName("Fan emergency prefers preferredTerrain over off-surface races and never admits Turf E-G for a Dirt trainee")
    fun fanEmergencyHonorsPreferredSurfaceBeforeFallback() {
        val turfRace =
            Racing.RaceData(
                name = "Asahi Hai Futurity Stakes",
                grade = RaceGrade.G1,
                fans = 7000,
                nameFormatted = "Asahi Hai Futurity Stakes",
                trackSurface = TrackSurface.TURF,
                trackDistance = TrackDistance.MILE,
                turnNumber = 23,
            )
        val dirtRace =
            Racing.RaceData(
                name = "Cattleya Stakes",
                grade = RaceGrade.OP,
                fans = 1600,
                nameFormatted = "Cattleya Stakes",
                trackSurface = TrackSurface.DIRT,
                trackDistance = TrackDistance.MILE,
                turnNumber = 22,
            )

        // Dual-surface trainee (both Turf and Dirt B+) with preferredTerrain = "Dirt": keeps Dirt when available.
        val preferred = Racing.selectFanEmergencyCandidates(listOf(turfRace, dirtRace), "Dirt") { true }
        assertEquals(listOf(dirtRace), preferred)

        // Dual-surface trainee when only Turf is on screen: falls back to aptitude-qualified Turf to survive the fan goal.
        val fallback = Racing.selectFanEmergencyCandidates(listOf(turfRace), "Dirt") { true }
        assertEquals(listOf(turfRace), fallback)

        // Pure Dirt trainee (Turf E-G fails aptitudeMatches): never enters Turf even when no Dirt race is on screen.
        val pureDirt = Racing.selectFanEmergencyCandidates(listOf(turfRace), "Dirt") { it.trackSurface == TrackSurface.DIRT }
        assertEquals(emptyList<Racing.RaceData>(), pureDirt)

        // Pin that processSmartRacing routes bFanEmergencyActive through selectFanEmergencyCandidates.
        var dir: File? = File(System.getProperty("user.dir") ?: ".").absoluteFile
        var racingSource: String? = null
        repeat(8) {
            val f = listOf(
                File(dir, "android/app/src/main/java/com/steve1316/uma_android_automation/bot/Racing.kt"),
                File(dir, "app/src/main/java/com/steve1316/uma_android_automation/bot/Racing.kt"),
                File(dir, "src/main/java/com/steve1316/uma_android_automation/bot/Racing.kt"),
            ).firstOrNull { it.isFile }
            if (f != null && racingSource == null) racingSource = f.readText().replace("\r\n", "\n")
            dir = dir?.parentFile
        }
        val smartBody = requireNotNull(racingSource).substringAfter("private fun processSmartRacing(").substringBefore("private fun processStandardRacing(")
        assertTrue(
            smartBody.contains("selectFanEmergencyCandidates("),
            "processSmartRacing must honor preferredTerrain during bFanEmergencyActive",
        )
    }

    @Test
    @DisplayName("processStandardRacing honors preferredTerrain on fan-forced races and rejects off-surface Turf E-G rows")
    fun standardRacingHonorsPreferredSurfaceForFanForcedRaces() {
        assertFalse(Racing.isRestrictiveSurfacePreference("Any"))
        assertFalse(Racing.isRestrictiveSurfacePreference(""))
        assertTrue(Racing.isRestrictiveSurfacePreference("Dirt"))
        assertTrue(Racing.isRestrictiveSurfacePreference("Turf"))

        // Mixed Turf + Dirt rows with preferredTerrain = "Dirt": keeps only Dirt.
        assertEquals(
            Racing.StandardRacingSurfaceTier.PREFERRED_OR_UNKNOWN,
            Racing.classifyStandardRacingSurfacePage(
                rowSurfaces = listOf(setOf(TrackSurface.TURF), setOf(TrackSurface.DIRT)),
                surfacePreference = "Dirt",
                allowOffSurfaceFallback = { true },
            ),
        )
        assertEquals(
            listOf(1),
            Racing.selectStandardRacingPreferenceIndices(
                rowSurfaces = listOf(setOf(TrackSurface.TURF), setOf(TrackSurface.DIRT)),
                surfacePreference = "Dirt",
                allowOffSurfaceFallback = { true },
            ),
        )
        // Only Turf visible for a pure Dirt trainee (Turf E-G): rejects off-surface in both live helpers.
        assertEquals(
            Racing.StandardRacingSurfaceTier.NONE,
            Racing.classifyStandardRacingSurfacePage(
                rowSurfaces = listOf(setOf(TrackSurface.TURF)),
                surfacePreference = "Dirt",
                allowOffSurfaceFallback = { surfaces -> TrackSurface.DIRT in surfaces },
            ),
            "classifyStandardRacingSurfacePage must reject off-surface rows below B aptitude",
        )
        assertEquals(
            emptyList<Int>(),
            Racing.selectStandardRacingPreferenceIndices(
                rowSurfaces = listOf(setOf(TrackSurface.TURF)),
                surfacePreference = "Dirt",
                allowOffSurfaceFallback = { surfaces -> TrackSurface.DIRT in surfaces },
            ),
            "selectStandardRacingPreferenceIndices must reject off-surface rows below B aptitude",
        )
        // Only Turf visible for a dual-surface trainee (Turf B+): allows fallback in both live helpers.
        assertEquals(
            Racing.StandardRacingSurfaceTier.FALLBACK_B_PLUS,
            Racing.classifyStandardRacingSurfacePage(
                rowSurfaces = listOf(setOf(TrackSurface.TURF)),
                surfacePreference = "Dirt",
                allowOffSurfaceFallback = { true },
            ),
        )
        assertEquals(
            listOf(0),
            Racing.selectStandardRacingPreferenceIndices(
                rowSurfaces = listOf(setOf(TrackSurface.TURF)),
                surfacePreference = "Dirt",
                allowOffSurfaceFallback = { true },
            ),
        )
        // Unresolved OCR row fails open so an unreadable race name never blocks racing.
        assertEquals(
            Racing.StandardRacingSurfaceTier.PREFERRED_OR_UNKNOWN,
            Racing.classifyStandardRacingSurfacePage(
                rowSurfaces = listOf(emptySet()),
                surfacePreference = "Dirt",
                allowOffSurfaceFallback = { false },
            ),
        )
        assertEquals(
            listOf(0),
            Racing.selectStandardRacingPreferenceIndices(
                rowSurfaces = listOf(emptySet()),
                surfacePreference = "Dirt",
                allowOffSurfaceFallback = { false },
            ),
        )

        // Pin that processStandardRacing wires selectStandardRacingPreferenceIndices.
        var dir: File? = File(System.getProperty("user.dir") ?: ".").absoluteFile
        var racingSource: String? = null
        repeat(8) {
            val f = listOf(
                File(dir, "android/app/src/main/java/com/steve1316/uma_android_automation/bot/Racing.kt"),
                File(dir, "app/src/main/java/com/steve1316/uma_android_automation/bot/Racing.kt"),
                File(dir, "src/main/java/com/steve1316/uma_android_automation/bot/Racing.kt"),
            ).firstOrNull { it.isFile }
            if (f != null && racingSource == null) racingSource = f.readText().replace("\r\n", "\n")
            dir = dir?.parentFile
        }
        val standardBody = requireNotNull(racingSource).substringAfter("private fun processStandardRacing(").substringBefore("private fun processGrandConcertForcedFanRace(")
        assertTrue(
            standardBody.contains("selectStandardRacingPreferenceIndices("),
            "processStandardRacing must enforce preferredTerrain and preferredDistances on fan-forced races",
        )
    }

    @Test
    @DisplayName("G1-only trophy eligibility skips turns with no G1 races unless regular/smart racing applies and honors repeat warning")
    fun g1TrophyTurnEligibilityRespectsAvailabilityAndRepeatWarning() {
        assertFalse(isG1TrophyTurnEligible(hasG1RacesAtTurn = false, isRegularRacingDay = false, isSmartRacingDay = false, raceRepeatWarningCheck = false))
        assertTrue(isG1TrophyTurnEligible(hasG1RacesAtTurn = true, isRegularRacingDay = false, isSmartRacingDay = false, raceRepeatWarningCheck = false))
        assertFalse(isG1TrophyTurnEligible(hasG1RacesAtTurn = true, isRegularRacingDay = false, isSmartRacingDay = false, raceRepeatWarningCheck = true))
        assertTrue(isG1TrophyTurnEligible(hasG1RacesAtTurn = false, isRegularRacingDay = true, isSmartRacingDay = false, raceRepeatWarningCheck = false))
        assertTrue(isG1TrophyTurnEligible(hasG1RacesAtTurn = false, isRegularRacingDay = false, isSmartRacingDay = true, raceRepeatWarningCheck = false))
        assertFalse(isG1TrophyTurnEligible(hasG1RacesAtTurn = false, isRegularRacingDay = true, isSmartRacingDay = false, raceRepeatWarningCheck = true))
    }

    @Test
    @DisplayName("checkEligibilityToStartExtraRacingProcess enforces Trackblazer hard restrictions before requirement arms and keeps G1 gate reachable")
    fun extraRaceEligibilityEnforcesTrackblazerRestrictionsAndKeepsG1GateReachable() {
        var dir: File? = File(System.getProperty("user.dir") ?: ".").absoluteFile
        var racingSource: String? = null
        repeat(8) {
            val f = listOf(
                File(dir, "android/app/src/main/java/com/steve1316/uma_android_automation/bot/Racing.kt"),
                File(dir, "app/src/main/java/com/steve1316/uma_android_automation/bot/Racing.kt"),
                File(dir, "src/main/java/com/steve1316/uma_android_automation/bot/Racing.kt"),
            ).firstOrNull { it.isFile }
            if (f != null && racingSource == null) racingSource = f.readText().replace("\r\n", "\n")
            dir = dir?.parentFile
        }
        val body = requireNotNull(racingSource) { "Racing.kt not found" }
            .substringAfter("fun checkEligibilityToStartExtraRacingProcess(")
            .substringBefore("\n    /**")
        val trackblazerIdx = body.indexOf("if (game.scenario == \"Trackblazer\") {")
        val repeatGuardIdx = body.indexOf("if (!enableForceRacing && raceRepeatWarningCheck)", trackblazerIdx)
        val resultPtsArmIdx = body.indexOf("hasInsufficientGoalRacePtsRequirement = true")
        val fanEmergencyIdx = body.indexOf("if (bFanEmergencyActive) {", trackblazerIdx)
        val reqIdx = body.indexOf("if (requirementForcesExtraRace(")
        val g1GateIdx = body.indexOf("hasGoalGradeRacesAtTurn(campaign.date.day, RaceGrade.G1)")
        assertTrue(trackblazerIdx in 0 until reqIdx, "Trackblazer Finals/Summer/locked-button guards must run before requirementForcesExtraRace")
        assertTrue(repeatGuardIdx in trackblazerIdx until resultPtsArmIdx, "Trackblazer proactive Result-Pts flag must arm only after Finals/Summer/locked/repeat guards clear")
        assertTrue(resultPtsArmIdx < fanEmergencyIdx, "Trackblazer proactive Result-Pts arming must stay inside the Trackblazer branch")
        assertTrue(body.substring(fanEmergencyIdx, reqIdx).contains("return enableForceRacing || !raceRepeatWarningCheck"), "fan emergency must not weaken enableForceRacing")
        assertTrue(g1GateIdx > reqIdx, "G1-only trophy gate must live inside the reachable requirementForcesExtraRace branch")
        assertFalse(body.contains("Force racing or requirement is active so eligibility will be true."), "blanket early return that hid G1 and repeat checks must stay removed")
    }

    @Test
    @DisplayName("nextSmartRaceDay uses absolute career turn across writes and comparisons, never turnsRemaining")
    fun nextSmartRaceDayUsesAbsoluteCareerTurnConsistently() {
        assertFalse(isSmartRaceDay(null, currentTurn = 30))
        assertFalse(isSmartRaceDay(nextSmartRaceTurn = 30, currentTurn = 29))
        assertTrue(isSmartRaceDay(nextSmartRaceTurn = 30, currentTurn = 30))
        assertFalse(isSmartRaceDay(nextSmartRaceTurn = 30, currentTurn = 5), "turns-remaining countdown must not match an absolute turn number")

        var dir: File? = File(System.getProperty("user.dir") ?: ".").absoluteFile
        var racingSource: String? = null
        repeat(8) {
            val f = listOf(
                File(dir, "android/app/src/main/java/com/steve1316/uma_android_automation/bot/Racing.kt"),
                File(dir, "app/src/main/java/com/steve1316/uma_android_automation/bot/Racing.kt"),
                File(dir, "src/main/java/com/steve1316/uma_android_automation/bot/Racing.kt"),
            ).firstOrNull { it.isFile }
            if (f != null && racingSource == null) racingSource = f.readText().replace("\r\n", "\n")
            dir = dir?.parentFile
        }
        val src = requireNotNull(racingSource) { "Racing.kt not found" }
        assertFalse(src.contains("nextSmartRaceDay = turnsRemaining"), "nextSmartRaceDay must never be written as turnsRemaining")
        assertFalse(src.contains("nextSmartRaceDay == turnsRemaining"), "nextSmartRaceDay must never be compared against turnsRemaining")
        val checkBody = src.substringAfter("fun checkEligibilityToStartExtraRacingProcess(").substringBefore("\n    /**")
        assertEquals(2, Regex("nextSmartRaceDay = campaign\\.date\\.day").findAll(checkBody).count())
        assertEquals(2, Regex("isSmartRaceDay\\(nextSmartRaceDay, campaign\\.date\\.day\\)").findAll(checkBody).count())
    }

    @Test
    @DisplayName("resolveMandatoryTappedRaceGradeAndFans disambiguates shared courses by fans and fails closed when ambiguous")
    fun resolveMandatoryTappedRaceGradeAndFansHandlesSharedCoursesSafely() {
        val okaSho =
            Racing.RaceData(
                name = "Oka Sho",
                grade = RaceGrade.G1,
                fans = 10500,
                nameFormatted = "Hanshin Turf 1600m (Mile) Right / Outer",
                trackSurface = TrackSurface.TURF,
                trackDistance = TrackDistance.MILE,
                turnNumber = 31,
            )
        val arlingtonCup =
            Racing.RaceData(
                name = "Arlington Cup",
                grade = RaceGrade.G3,
                fans = 3800,
                nameFormatted = "Hanshin Turf 1600m (Mile) Right / Outer",
                trackSurface = TrackSurface.TURF,
                trackDistance = TrackDistance.MILE,
                turnNumber = 31,
            )
        val sharedCourse = listOf(arlingtonCup, okaSho)

        // Single unambiguous row records its grade and fans directly.
        assertEquals(RaceGrade.G1 to 10500, Racing.resolveMandatoryTappedRaceGradeAndFans(listOf(okaSho)))
        // Shared course disambiguated by the tapped row's observed fans.
        assertEquals(RaceGrade.G1 to 10500, Racing.resolveMandatoryTappedRaceGradeAndFans(sharedCourse, observedFans = 10500))
        // Mis-tapped G3 row on turn 31 records G3, never G1.
        assertEquals(RaceGrade.G3 to 3800, Racing.resolveMandatoryTappedRaceGradeAndFans(sharedCourse, observedFans = 3800))
        // Unreadable or non-matching fans on a differing-grade shared course fails closed to null grade.
        assertEquals(null to 0, Racing.resolveMandatoryTappedRaceGradeAndFans(sharedCourse, observedFans = -1))
        assertEquals(null to 0, Racing.resolveMandatoryTappedRaceGradeAndFans(sharedCourse, observedFans = null))
        assertEquals(null to 0, Racing.resolveMandatoryTappedRaceGradeAndFans(sharedCourse, observedFans = 99999))
        // Unreadable row course text fails closed.
        assertEquals(null to 0, Racing.resolveMandatoryTappedRaceGradeAndFans(emptyList(), observedFans = 10500))

        // Full mandatory tapped resolution stages telemetry and display name from tappedMatches, never the plan.
        val resolvedOka = Racing.resolveMandatoryTappedRace(31, sharedCourse, Racing.LookupTier.EXACT, observedFans = 10500)
        assertEquals(RaceGrade.G1, resolvedOka.grade)
        assertEquals(10500, resolvedOka.fans)
        assertEquals("Oka Sho", resolvedOka.displayName)
        assertEquals(EnteredRace(31, EnteredRaceResolution.EXACT, EnteredRacePath.PLANNED_MANDATORY, name = "Oka Sho", matchCount = 1), resolvedOka.enteredRace)

        val resolvedArlington = Racing.resolveMandatoryTappedRace(31, sharedCourse, Racing.LookupTier.EXACT, observedFans = 3800)
        assertEquals(RaceGrade.G3, resolvedArlington.grade)
        assertEquals(3800, resolvedArlington.fans)
        assertEquals("Arlington Cup", resolvedArlington.displayName)
        assertEquals(EnteredRace(31, EnteredRaceResolution.EXACT, EnteredRacePath.PLANNED_MANDATORY, name = "Arlington Cup", matchCount = 1), resolvedArlington.enteredRace)

        val resolvedAmbiguous = Racing.resolveMandatoryTappedRace(31, sharedCourse, Racing.LookupTier.EXACT, observedFans = null)
        assertEquals(null, resolvedAmbiguous.grade)
        assertEquals(0, resolvedAmbiguous.fans)
        assertEquals("Arlington Cup or Oka Sho", resolvedAmbiguous.displayName)
        assertEquals(EnteredRace(31, EnteredRaceResolution.AMBIGUOUS_SET, EnteredRacePath.PLANNED_MANDATORY, name = null, matchCount = 2), resolvedAmbiguous.enteredRace)

        val resolvedFuzzySingle = Racing.resolveMandatoryTappedRace(31, listOf(okaSho), Racing.LookupTier.FUZZY, observedFans = null)
        assertEquals(EnteredRace(31, EnteredRaceResolution.FUZZY, EnteredRacePath.PLANNED_MANDATORY, name = "Oka Sho", matchCount = 1), resolvedFuzzySingle.enteredRace)

        val resolvedUnread = Racing.resolveMandatoryTappedRace(31, emptyList(), Racing.LookupTier.NONE, observedFans = 10500)
        assertEquals(null, resolvedUnread.grade)
        assertEquals(0, resolvedUnread.fans)
        assertEquals(null, resolvedUnread.displayName)
        assertEquals(EnteredRace(31, EnteredRaceResolution.UNRESOLVED, EnteredRacePath.PLANNED_MANDATORY, name = null, matchCount = null), resolvedUnread.enteredRace)
    }

    @Test
    @DisplayName("mandatory smart race path verifies the tapped row before staging telemetry, race line, and grade")
    fun mandatorySmartRacePathSetsLastRaceGradeAndFans() {
        var dir: File? = File(System.getProperty("user.dir") ?: ".").absoluteFile
        var racingSource: String? = null
        repeat(8) {
            val f = listOf(
                File(dir, "android/app/src/main/java/com/steve1316/uma_android_automation/bot/Racing.kt"),
                File(dir, "app/src/main/java/com/steve1316/uma_android_automation/bot/Racing.kt"),
                File(dir, "src/main/java/com/steve1316/uma_android_automation/bot/Racing.kt"),
            ).firstOrNull { it.isFile }
            if (f != null && racingSource == null) racingSource = f.readText().replace("\r\n", "\n")
            dir = dir?.parentFile
        }
        val smartBody = requireNotNull(racingSource) { "Racing.kt not found" }
            .substringAfter("private fun processSmartRacing(")
        val blockStart = smartBody.indexOf("if (mandatoryExtraRaceData != null) {")
        assertTrue(blockStart >= 0)
        val blockEnd = smartBody.indexOf("if (currentRaces.isEmpty()) {", blockStart)
        assertTrue(blockEnd > blockStart)
        val block = smartBody.substring(blockStart, blockEnd)
        val selectStart = block.indexOf("fun findPlannedRow(): Point? {")
        assertTrue(selectStart >= 0)
        val beforeSelect = block.substring(0, selectStart)
        assertFalse(beforeSelect.contains("stagedExtraRaceEntry"), "must not stage enteredRace before tapping")
        assertFalse(beforeSelect.contains("stageRaceLine("), "must not stage race line before tapping")
        assertFalse(block.contains("lastRaceGrade = mandatoryExtraRaceData.grade"), "must not blindly trust the planned race grade")
        assertTrue(block.contains("return selectedRow to resolveMandatoryTappedRace(campaign.date.day, tappedMatches, tappedLookupTier, observedFans)"))
        // Identity, grade, fans and the race line are stored only below the refusal of an unproven selection.
        val refusal = block.indexOf("if (resolved == null || isOtherRace) {")
        assertTrue(refusal in (selectStart + 1) until block.indexOf("lastRaceGrade = resolved.grade"))
        assertTrue(block.substring(refusal, block.indexOf("lastRaceGrade = resolved.grade")).contains("return false"))
        assertTrue(block.contains("lastRaceGrade = resolved.grade"))
        assertTrue(block.contains("lastRaceFans = resolved.fans"))
        assertTrue(block.contains("stagedExtraRaceEntry = resolved.enteredRace"))
        assertTrue(block.contains("stageRaceLine(mandatoryExtraRaceData.name, resolved.grade, resolved.fans, plainPlannedReason(campaign.date.day, game.scenario))"), "the line never names a race outside the plan")
        assertEquals(2, Regex("return selectMandatoryRace\\(\\) == true").findAll(block).count(), "both equal-fans branches must route through selectMandatoryRace")
        assertEquals(1, Regex("""\(selectMandatoryRace\(\) \?: if""").findAll(block).count(), "and so must the usual one")
        // Only selectMandatoryRace itself should contain bare `return true`.
        assertEquals(1, Regex("\\breturn true\\b").findAll(block).count())
    }

    @Test
    @DisplayName("standard racing preferred-terrain page classifier rejects unusable off-surface goal rows and admits preferred or unreadable rows")
    fun standardRacingSurfaceScrollRespectsGoalGradeAndUnreadableRows() {
        // Unusable (< B aptitude) off-surface goal-grade row MUST classify as NONE so a Dirt G1
        // further down stays reachable for a Turf E-G dirt specialist.
        assertEquals(
            Racing.StandardRacingSurfaceTier.NONE,
            Racing.classifyStandardRacingSurfacePage(
                rowSurfaces = listOf(setOf(TrackSurface.TURF)),
                surfacePreference = "Dirt",
                rowMeetsGoalGrade = listOf(true),
                requireGoalGrade = true,
                allowOffSurfaceFallback = { false },
            ),
            "Turf G1 with < B Turf aptitude must classify as NONE, not stop Dirt G1 search",
        )
        // A non-goal Dirt OP next to an unusable Turf G1 must also classify as NONE.
        assertEquals(
            Racing.StandardRacingSurfaceTier.NONE,
            Racing.classifyStandardRacingSurfacePage(
                rowSurfaces = listOf(setOf(TrackSurface.TURF), setOf(TrackSurface.DIRT)),
                surfacePreference = "Dirt",
                rowMeetsGoalGrade = listOf(true, false),
                requireGoalGrade = true,
                allowOffSurfaceFallback = { TrackSurface.DIRT in it },
            ),
            "non-goal Dirt OP must not satisfy a G1 goal page",
        )
        // A page where NO row meets the required goal grade must admit nothing, never falling back to all rows.
        assertEquals(
            Racing.StandardRacingSurfaceTier.NONE,
            Racing.classifyStandardRacingSurfacePage(
                rowSurfaces = listOf(setOf(TrackSurface.DIRT), setOf(TrackSurface.TURF)),
                surfacePreference = "Dirt",
                rowMeetsGoalGrade = listOf(false, false),
                requireGoalGrade = true,
                allowOffSurfaceFallback = { true },
                allowForceFallback = true,
            ),
            "requireGoalGrade = true must return NONE when zero rows meet goal grade",
        )
        assertEquals(
            emptyList<Int>(),
            Racing.selectStandardRacingPreferenceIndices(
                rowSurfaces = listOf(setOf(TrackSurface.DIRT), setOf(TrackSurface.TURF)),
                surfacePreference = "Dirt",
                rowMeetsGoalGrade = listOf(false, false),
                requireGoalGrade = true,
                allowOffSurfaceFallback = { true },
                allowForceFallback = true,
            ),
            "goal pool must admit goal-grade rows only and never fall back to non-goal rows",
        )
        // A visible Dirt G1 satisfies both goal grade and preferred surface: PREFERRED_OR_UNKNOWN.
        assertEquals(
            Racing.StandardRacingSurfaceTier.PREFERRED_OR_UNKNOWN,
            Racing.classifyStandardRacingSurfacePage(
                rowSurfaces = listOf(setOf(TrackSurface.DIRT)),
                surfacePreference = "Dirt",
                rowMeetsGoalGrade = listOf(true),
                requireGoalGrade = true,
                allowOffSurfaceFallback = { false },
            ),
        )
        // OCR miss (empty lookup) when no goal grade is required: fail open as PREFERRED_OR_UNKNOWN.
        assertEquals(
            Racing.StandardRacingSurfaceTier.PREFERRED_OR_UNKNOWN,
            Racing.classifyStandardRacingSurfacePage(
                rowSurfaces = listOf(emptySet(), setOf(TrackSurface.TURF)),
                surfacePreference = "Dirt",
                allowOffSurfaceFallback = { false },
            ),
        )
        // Known off-surface page with B+ aptitude and no goal grade: FALLBACK_B_PLUS (still scrolls to look for Dirt).
        assertEquals(
            Racing.StandardRacingSurfaceTier.FALLBACK_B_PLUS,
            Racing.classifyStandardRacingSurfacePage(
                rowSurfaces = listOf(setOf(TrackSurface.TURF)),
                surfacePreference = "Dirt",
                allowOffSurfaceFallback = { true },
            ),
        )
        // Preferred surface already visible: PREFERRED_OR_UNKNOWN (no scroll needed).
        assertEquals(
            Racing.StandardRacingSurfaceTier.PREFERRED_OR_UNKNOWN,
            Racing.classifyStandardRacingSurfacePage(
                rowSurfaces = listOf(setOf(TrackSurface.TURF), setOf(TrackSurface.DIRT)),
                surfacePreference = "Dirt",
                allowOffSurfaceFallback = { false },
            ),
        )
    }

    @Test
    @DisplayName("surface page search returns to best B+ off-surface page when scrolling down lands on an empty or unusable page")
    fun standardRacingSurfacePageSearchReturnsToBestFallbackPage() {
        data class FakePage(val id: Int, val surfaces: List<Set<TrackSurface>>, val goalFlags: List<Boolean> = emptyList())

        // Case 1 (no goal grade): page 0 has B+ Turf, page 1 has no enterable rows -> must scroll back up to page 0.
        val pagesEmptyBottom = listOf(FakePage(0, listOf(setOf(TrackSurface.TURF))), FakePage(1, emptyList()))
        var idx = 0
        var scrollUps = 0
        val res1 =
            Racing.searchStandardRacingPagesForSurface(
                initialPage = pagesEmptyBottom[0],
                evaluateTier = { p ->
                    Racing.classifyStandardRacingSurfacePage(
                        rowSurfaces = p.surfaces,
                        surfacePreference = "Dirt",
                        allowOffSurfaceFallback = { TrackSurface.TURF in it || TrackSurface.DIRT in it },
                    )
                },
                scrollDown = {
                    if (idx + 1 < pagesEmptyBottom.size) pagesEmptyBottom[++idx] else pagesEmptyBottom[idx]
                },
                scrollUp = {
                    scrollUps++
                    if (idx > 0) pagesEmptyBottom[--idx] else pagesEmptyBottom[idx]
                },
                samePage = { a, b -> a.id == b.id },
            )
        assertEquals(0, res1.page.id, "Must return to page 0 with B+ off-surface race instead of stopping on empty page 1")
        assertEquals(Racing.StandardRacingSurfaceTier.FALLBACK_B_PLUS, res1.tier)
        assertEquals(1, scrollUps)

        // Case 2 (goal grade, Dirt specialist with Turf < B): page 0 has Turf G1, page 1 has Dirt G1 -> finds page 1.
        val pagesDirtG1Below =
            listOf(
                FakePage(0, listOf(setOf(TrackSurface.TURF)), listOf(true)),
                FakePage(1, listOf(setOf(TrackSurface.DIRT)), listOf(true)),
            )
        idx = 0
        val res2 =
            Racing.searchStandardRacingPagesForSurface(
                initialPage = pagesDirtG1Below[0],
                evaluateTier = { p ->
                    Racing.classifyStandardRacingSurfacePage(
                        rowSurfaces = p.surfaces,
                        surfacePreference = "Dirt",
                        rowMeetsGoalGrade = p.goalFlags,
                        requireGoalGrade = true,
                        allowOffSurfaceFallback = { TrackSurface.DIRT in it },
                    )
                },
                scrollDown = {
                    if (idx + 1 < pagesDirtG1Below.size) pagesDirtG1Below[++idx] else pagesDirtG1Below[idx]
                },
                scrollUp = {
                    if (idx > 0) pagesDirtG1Below[--idx] else pagesDirtG1Below[idx]
                },
                samePage = { a, b -> a.id == b.id },
            )
        assertEquals(1, res2.page.id, "Dirt specialist must scroll past unusable Turf G1 to find Dirt G1 on page 1")
        assertEquals(Racing.StandardRacingSurfaceTier.PREFERRED_OR_UNKNOWN, res2.tier)

        // Case 3 (goal grade, dual-surface trainee): page 0 has Turf G1 (B+), page 1 has only Dirt OP -> returns to page 0.
        val pagesOnlyTurfG1 =
            listOf(
                FakePage(0, listOf(setOf(TrackSurface.TURF)), listOf(true)),
                FakePage(1, listOf(setOf(TrackSurface.DIRT)), listOf(false)),
            )
        idx = 0
        val res3 =
            Racing.searchStandardRacingPagesForSurface(
                initialPage = pagesOnlyTurfG1[0],
                evaluateTier = { p ->
                    Racing.classifyStandardRacingSurfacePage(
                        rowSurfaces = p.surfaces,
                        surfacePreference = "Dirt",
                        rowMeetsGoalGrade = p.goalFlags,
                        requireGoalGrade = true,
                        allowOffSurfaceFallback = { true },
                    )
                },
                scrollDown = {
                    if (idx + 1 < pagesOnlyTurfG1.size) pagesOnlyTurfG1[++idx] else pagesOnlyTurfG1[idx]
                },
                scrollUp = {
                    if (idx > 0) pagesOnlyTurfG1[--idx] else pagesOnlyTurfG1[idx]
                },
                samePage = { a, b -> a.id == b.id },
            )
        assertEquals(0, res3.page.id, "Dual-surface trainee must return to page 0 Turf G1 when no Dirt G1 sits further down")
        assertEquals(Racing.StandardRacingSurfaceTier.FALLBACK_B_PLUS, res3.tier)

        // Case 4 (3 pages): page 0 is Turf < B (NONE), page 1 is B+ Turf (FALLBACK_B_PLUS), page 2 is Turf < B (NONE).
        // Must scroll back up to middle best page 1, not stay on page 2 and not overshoot to page 0.
        val pagesBestMiddle =
            listOf(
                FakePage(0, listOf(setOf(TrackSurface.TURF)), listOf(false)),
                FakePage(1, listOf(setOf(TrackSurface.TURF)), listOf(true)),
                FakePage(2, listOf(setOf(TrackSurface.TURF)), listOf(false)),
            )
        idx = 0
        var middleScrollUps = 0
        val res4 =
            Racing.searchStandardRacingPagesForSurface(
                initialPage = pagesBestMiddle[0],
                evaluateTier = { p ->
                    Racing.classifyStandardRacingSurfacePage(
                        rowSurfaces = p.surfaces,
                        surfacePreference = "Dirt",
                        rowMeetsGoalGrade = p.goalFlags,
                        requireGoalGrade = true,
                        allowOffSurfaceFallback = { true },
                    )
                },
                scrollDown = {
                    if (idx + 1 < pagesBestMiddle.size) pagesBestMiddle[++idx] else pagesBestMiddle[idx]
                },
                scrollUp = {
                    middleScrollUps++
                    if (idx > 0) pagesBestMiddle[--idx] else pagesBestMiddle[idx]
                },
                samePage = { a, b -> a.id == b.id },
            )
        assertEquals(1, res4.page.id, "Must scroll back up to the best fallback page (page 1)")
        assertEquals(Racing.StandardRacingSurfaceTier.FALLBACK_B_PLUS, res4.tier)
        assertEquals(1, middleScrollUps)

        // Pin that processStandardRacing wires searchStandardRacingPagesForSurface with scrollDown=false recovery.
        var dir: File? = File(System.getProperty("user.dir") ?: ".").absoluteFile
        var racingSource: String? = null
        repeat(8) {
            val f = listOf(
                File(dir, "android/app/src/main/java/com/steve1316/uma_android_automation/bot/Racing.kt"),
                File(dir, "app/src/main/java/com/steve1316/uma_android_automation/bot/Racing.kt"),
                File(dir, "src/main/java/com/steve1316/uma_android_automation/bot/Racing.kt"),
            ).firstOrNull { it.isFile }
            if (f != null && racingSource == null) racingSource = f.readText().replace("\r\n", "\n")
            dir = dir?.parentFile
        }
        val standardBody = requireNotNull(racingSource).substringAfter("private fun processStandardRacing(").substringBefore("private fun processGrandConcertForcedFanRace(")
        assertTrue(standardBody.contains("searchStandardRacingPagesForSurface("), "processStandardRacing must use searchStandardRacingPagesForSurface")
        assertTrue(standardBody.contains("scrollRaceListAndRedetectAnchors(scrollDown = false"), "processStandardRacing must scroll back up to recover best fallback page")
        assertTrue(standardBody.contains("rowMeetsGoalGrade = goalFlagsOf(rowRaces)"), "processStandardRacing must pass rowMeetsGoalGrade during surface search")
        assertTrue(
            standardBody.contains("val rowMeetsGoalGrade = goalFlagsOf(rowRaces)") &&
                standardBody.contains("selectStandardRacingPreferenceIndices(") &&
                standardBody.contains("rowMeetsGoalGrade = rowMeetsGoalGrade,") &&
                standardBody.contains("requireGoalGrade = minimumGrade != null,"),
            "processStandardRacing must wire rowMeetsGoalGrade and requireGoalGrade into selectStandardRacingPreferenceIndices",
        )
    }

    @Test
    @DisplayName("single-row standard racing path carries lastRaceGrade and lastRaceFans so G1Only retries stay allowed")
    fun singleRowStandardRacingCarriesLastRaceGradeAndFans() {
        val g1Race =
            Racing.RaceData(
                name = "February Stakes",
                grade = RaceGrade.G1,
                fans = 12000,
                nameFormatted = "Tokyo Dirt 1600m (Mile) Left",
                trackSurface = TrackSurface.DIRT,
                trackDistance = TrackDistance.MILE,
                turnNumber = 52,
            )
        val g3Race =
            Racing.RaceData(
                name = "Diamond Stakes",
                grade = RaceGrade.G3,
                fans = 4300,
                nameFormatted = "Tokyo Turf 3400m (Long) Left",
                trackSurface = TrackSurface.TURF,
                trackDistance = TrackDistance.LONG,
                turnNumber = 52,
            )

        val (g1Grade, g1Fans) = Racing.sharedGradeAndFans(listOf(g1Race))
        assertEquals(RaceGrade.G1, g1Grade)
        assertEquals(12000, g1Fans)
        assertTrue(
            Racing.alarmClockPurchaseAllowed("G1Only", g1Grade, lostGoalRace = false),
            "Filtered-to-one G1 race must allow G1Only Alarm Clock retry once lastRaceGrade is recorded",
        )

        val (ambiguousGrade, ambiguousFans) = Racing.sharedGradeAndFans(listOf(g1Race, g3Race))
        assertEquals(null, ambiguousGrade)
        assertEquals(null, ambiguousFans)
        assertFalse(
            Racing.alarmClockPurchaseAllowed("G1Only", ambiguousGrade, lostGoalRace = false),
            "Ambiguous mixed-grade lookup must fail closed for G1Only Alarm Clock policy",
        )

        var dir: File? = File(System.getProperty("user.dir") ?: ".").absoluteFile
        var racingSource: String? = null
        repeat(8) {
            val f = listOf(
                File(dir, "android/app/src/main/java/com/steve1316/uma_android_automation/bot/Racing.kt"),
                File(dir, "app/src/main/java/com/steve1316/uma_android_automation/bot/Racing.kt"),
                File(dir, "src/main/java/com/steve1316/uma_android_automation/bot/Racing.kt"),
            ).firstOrNull { it.isFile }
            if (f != null && racingSource == null) racingSource = f.readText().replace("\r\n", "\n")
            dir = dir?.parentFile
        }
        val singleRowBlock =
            requireNotNull(racingSource)
                .substringAfter("if (maxCount == 1) {")
                .substringBefore("// Select each anchor row directly:")
        assertTrue(singleRowBlock.contains("sharedGradeAndFans("), "maxCount == 1 path must resolve grade and fans via sharedGradeAndFans")
        val noGoalSplit = "            } else {\n                if (hasTrophyRequirement) {"
        assertTrue(singleRowBlock.contains(noGoalSplit), "maxCount == 1 must keep separate goal-grade and no-goal branches")
        val goalBranch = singleRowBlock.substringAfter("if (minimumGrade != null) {").substringBefore(noGoalSplit)
        val noGoalBranch = singleRowBlock.substringAfter(noGoalSplit)
        assertTrue(goalBranch.contains("lastRaceGrade = selectedGrade"), "goal-grade single-row branch must record lastRaceGrade")
        assertTrue(goalBranch.contains("lastRaceFans = selectedFans ?: 0"), "goal-grade single-row branch must record lastRaceFans")
        assertTrue(noGoalBranch.contains("lastRaceGrade = selectedGrade"), "no-goal single-row branch must record lastRaceGrade")
        assertTrue(noGoalBranch.contains("lastRaceFans = selectedFans ?: 0"), "no-goal single-row branch must record lastRaceFans")
        assertTrue(
            noGoalBranch.contains("stageRaceLine(plainRaceNames(raceDataList), selectedGrade, selectedFans ?: 0, requirementReason())"),
            "no-goal single-row branch must stage resolved race grade and fans",
        )
        assertEquals(2, Regex("lastRaceGrade = selectedGrade").findAll(singleRowBlock).count(), "both single-row branches must set lastRaceGrade")
        assertEquals(2, Regex("lastRaceFans = selectedFans \\?: 0").findAll(singleRowBlock).count(), "both single-row branches must set lastRaceFans")
        assertFalse(
            singleRowBlock.contains("stageRaceLine(null, null, 0,"),
            "maxCount == 1 path must stage the resolved race grade and fans instead of dropping them to null/0",
        )
    }

    @Test
    @DisplayName("standard racing honors restrictive preferredDistances locks for voluntary races and falls back on hard requirements")
    fun standardRacingHonorsPreferredDistancesLocks() {
        // Parsing and restrictiveness: Short maps to SPRINT; all 4 or empty is non-restrictive.
        val shortOnly = Racing.normalizedPreferredDistanceSet("""["Short"]""")
        assertEquals(setOf(TrackDistance.SPRINT), shortOnly)
        assertTrue(Racing.isRestrictiveDistancePreference(shortOnly))
        assertFalse(Racing.isRestrictiveDistancePreference(Racing.normalizedPreferredDistanceSet("""["Short","Mile","Medium","Long"]""")))
        assertFalse(Racing.isRestrictiveDistancePreference(Racing.normalizedPreferredDistanceSet("[]")))

        // Voluntary race (allowDistanceFallback = false): keeps Short, drops Medium/Long; skips when only off-distance rows exist.
        assertEquals(
            listOf(1),
            Racing.selectStandardRacingPreferenceIndices(
                rowSurfaces = listOf(setOf(TrackSurface.TURF), setOf(TrackSurface.TURF)),
                surfacePreference = "Any",
                rowDistances = listOf(setOf(TrackDistance.MEDIUM), setOf(TrackDistance.SPRINT)),
                preferredDistances = shortOnly,
                allowDistanceFallback = false,
            ),
        )
        assertEquals(
            emptyList<Int>(),
            Racing.selectStandardRacingPreferenceIndices(
                rowSurfaces = listOf(setOf(TrackSurface.TURF), setOf(TrackSurface.TURF)),
                surfacePreference = "Any",
                rowDistances = listOf(setOf(TrackDistance.MEDIUM), setOf(TrackDistance.LONG)),
                preferredDistances = shortOnly,
                allowDistanceFallback = false,
            ),
            "Voluntary extra races must skip off-distance rows when a distance lock is active",
        )
        // Hard requirement active (allowDistanceFallback = true): falls back so a fan or trophy goal is never missed.
        assertEquals(
            listOf(0, 1),
            Racing.selectStandardRacingPreferenceIndices(
                rowSurfaces = listOf(setOf(TrackSurface.TURF), setOf(TrackSurface.TURF)),
                surfacePreference = "Any",
                rowDistances = listOf(setOf(TrackDistance.MEDIUM), setOf(TrackDistance.LONG)),
                preferredDistances = shortOnly,
                allowDistanceFallback = true,
            ),
        )
        // OCR miss (empty distance set) fails open.
        assertEquals(
            listOf(0),
            Racing.selectStandardRacingPreferenceIndices(
                rowSurfaces = listOf(setOf(TrackSurface.TURF), setOf(TrackSurface.TURF)),
                surfacePreference = "Any",
                rowDistances = listOf(emptySet(), setOf(TrackDistance.MEDIUM)),
                preferredDistances = shortOnly,
                allowDistanceFallback = false,
            ),
        )

        // Multi-page search scrolls past Medium page 0 to find Short page 1 for a Short-locked trainee.
        data class DistPage(val id: Int, val surfaces: List<Set<TrackSurface>>, val distances: List<Set<TrackDistance>>)
        val pages =
            listOf(
                DistPage(0, listOf(setOf(TrackSurface.TURF)), listOf(setOf(TrackDistance.MEDIUM))),
                DistPage(1, listOf(setOf(TrackSurface.TURF)), listOf(setOf(TrackDistance.SPRINT))),
            )
        var pageIdx = 0
        val res =
            Racing.searchStandardRacingPagesForSurface(
                initialPage = pages[0],
                evaluateTier = { p ->
                    Racing.classifyStandardRacingSurfacePage(
                        rowSurfaces = p.surfaces,
                        surfacePreference = "Turf",
                        rowDistances = p.distances,
                        preferredDistances = shortOnly,
                        allowDistanceFallback = false,
                    )
                },
                scrollDown = { if (pageIdx + 1 < pages.size) pages[++pageIdx] else pages[pageIdx] },
                scrollUp = { if (pageIdx > 0) pages[--pageIdx] else pages[pageIdx] },
                samePage = { a, b -> a.id == b.id },
            )
        assertEquals(1, res.page.id, "Short-locked trainee must scroll past Medium page 0 to find Short page 1")
        assertEquals(Racing.StandardRacingSurfaceTier.PREFERRED_OR_UNKNOWN, res.tier)

        // Pin processStandardRacing wiring for preferredDistances.
        var dir: File? = File(System.getProperty("user.dir") ?: ".").absoluteFile
        var racingSource: String? = null
        repeat(8) {
            val f = listOf(
                File(dir, "android/app/src/main/java/com/steve1316/uma_android_automation/bot/Racing.kt"),
                File(dir, "app/src/main/java/com/steve1316/uma_android_automation/bot/Racing.kt"),
                File(dir, "src/main/java/com/steve1316/uma_android_automation/bot/Racing.kt"),
            ).firstOrNull { it.isFile }
            if (f != null && racingSource == null) racingSource = f.readText().replace("\r\n", "\n")
            dir = dir?.parentFile
        }
        val standardBody = requireNotNull(racingSource).substringAfter("private fun processStandardRacing(").substringBefore("private fun processGrandConcertForcedFanRace(")
        assertTrue(standardBody.contains("normalizedPreferredDistanceSet(preferredTrackDistanceString)"))
        assertTrue(standardBody.contains("selectStandardRacingPreferenceIndices("))
        assertTrue(standardBody.contains("allowDistanceFallback = requirementActive || enableForceRacing"))
        assertTrue(standardBody.contains("allowForceFallback = enableForceRacing"))
        assertFalse(
            standardBody.contains("val requirementActive ="),
            "processStandardRacing must use member requirementActive so bFanEmergencyActive enables off-distance fallback",
        )
        val reqActiveGetter =
            requireNotNull(racingSource)
                .substringAfter("private val requirementActive: Boolean")
                .substringBefore("private fun requirementReason(")
        assertTrue(
            reqActiveGetter.contains("fanRequirementForcesRace") &&
                reqActiveGetter.contains("hasTrophyRequirement") &&
                reqActiveGetter.contains("hasInsufficientGoalRacePtsRequirement") &&
                reqActiveGetter.contains("bFanEmergencyActive"),
            "Racing.requirementActive must include fanRequirementForcesRace, hasTrophyRequirement, hasInsufficientGoalRacePtsRequirement, and bFanEmergencyActive",
        )
    }

    @Test
    @DisplayName("joint standard racing preference filter preserves graded goal race under distance lock and keeps mixed surface/distance fallback")
    fun jointStandardRacingPreferenceFilterMatchesPageClassification() {
        val shortOnly = setOf(TrackDistance.SPRINT)

        // With preferredTerrain = Any, preferredDistances = Short, and a G1 goal active,
        // [G1 Medium, OP Short] must keep row 0 (G1 Medium) rather than dropping it for OP Short.
        val goalTier =
            Racing.classifyStandardRacingSurfacePage(
                rowSurfaces = listOf(setOf(TrackSurface.TURF), setOf(TrackSurface.TURF)),
                surfacePreference = "Any",
                rowMeetsGoalGrade = listOf(true, false),
                requireGoalGrade = true,
                allowOffSurfaceFallback = { true },
                rowDistances = listOf(setOf(TrackDistance.MEDIUM), setOf(TrackDistance.SPRINT)),
                preferredDistances = shortOnly,
                allowDistanceFallback = true,
            )
        val goalIndices =
            Racing.selectStandardRacingPreferenceIndices(
                rowSurfaces = listOf(setOf(TrackSurface.TURF), setOf(TrackSurface.TURF)),
                surfacePreference = "Any",
                rowMeetsGoalGrade = listOf(true, false),
                requireGoalGrade = true,
                allowOffSurfaceFallback = { true },
                rowDistances = listOf(setOf(TrackDistance.MEDIUM), setOf(TrackDistance.SPRINT)),
                preferredDistances = shortOnly,
                allowDistanceFallback = true,
            )
        assertEquals(Racing.StandardRacingSurfaceTier.FALLBACK_DISTANCE, goalTier)
        assertEquals(listOf(0), goalIndices, "G1 Medium goal race must be kept instead of non-goal OP Short")

        // On a voluntary race with preferredTerrain = Turf and preferredDistances = Short,
        // Row 0 = (Turf, Medium) and Row 1 = (Dirt B+, Short) must keep Row 1, matching page classification.
        val mixedTier =
            Racing.classifyStandardRacingSurfacePage(
                rowSurfaces = listOf(setOf(TrackSurface.TURF), setOf(TrackSurface.DIRT)),
                surfacePreference = "Turf",
                allowOffSurfaceFallback = { true },
                rowDistances = listOf(setOf(TrackDistance.MEDIUM), setOf(TrackDistance.SPRINT)),
                preferredDistances = shortOnly,
                allowDistanceFallback = false,
            )
        val mixedIndices =
            Racing.selectStandardRacingPreferenceIndices(
                rowSurfaces = listOf(setOf(TrackSurface.TURF), setOf(TrackSurface.DIRT)),
                surfacePreference = "Turf",
                allowOffSurfaceFallback = { true },
                rowDistances = listOf(setOf(TrackDistance.MEDIUM), setOf(TrackDistance.SPRINT)),
                preferredDistances = shortOnly,
                allowDistanceFallback = false,
            )
        assertEquals(Racing.StandardRacingSurfaceTier.FALLBACK_B_PLUS, mixedTier)
        assertEquals(listOf(1), mixedIndices, "B+ Dirt Short row must be kept when Turf row is off-distance")
    }

    @Test
    @DisplayName("terrain and distance search stops on a page with no enterable rows and scrolls only when rows are rejected by preference")
    fun standardRacingSearchStopsOnEmptyPageAndScrollsWhenRowsRejected() {
        data class Page(val id: Int, val surfaces: List<Set<TrackSurface>>, val distances: List<Set<TrackDistance>>)

        // Case 1: Page 0 has no enterable rows at all (empty) while Page 1 has a matching race.
        // Must NOT scroll down: keep the old stop-and-train behavior.
        val emptyStart = listOf(Page(0, emptyList(), emptyList()), Page(1, listOf(setOf(TrackSurface.DIRT)), listOf(setOf(TrackDistance.MILE))))
        var downCalls = 0
        val emptyRes =
            Racing.searchStandardRacingPagesForSurface(
                initialPage = emptyStart[0],
                hasEnterableRows = { it.surfaces.isNotEmpty() },
                evaluateTier = { p ->
                    Racing.classifyStandardRacingSurfacePage(
                        rowSurfaces = p.surfaces,
                        surfacePreference = "Dirt",
                        allowOffSurfaceFallback = { false },
                        rowDistances = p.distances,
                        preferredDistances = setOf(TrackDistance.MILE),
                        allowDistanceFallback = false,
                    )
                },
                scrollDown = {
                    downCalls++
                    emptyStart[1]
                },
                scrollUp = { emptyStart[0] },
                samePage = { a, b -> a.id == b.id },
            )
        assertEquals(0, downCalls, "Page with no enterable rows must not scroll down")
        assertEquals(0, emptyRes.page.id)
        assertEquals(Racing.StandardRacingSurfaceTier.NONE, emptyRes.tier)

        // Case 2: Page 0 has enterable rows rejected by terrain/distance preference, Page 1 matches.
        // Must scroll down and find Page 1.
        val rejectedStart =
            listOf(
                Page(0, listOf(setOf(TrackSurface.TURF)), listOf(setOf(TrackDistance.LONG))),
                Page(1, listOf(setOf(TrackSurface.DIRT)), listOf(setOf(TrackDistance.MILE))),
            )
        var idx = 0
        var rejectedDownCalls = 0
        val rejectedRes =
            Racing.searchStandardRacingPagesForSurface(
                initialPage = rejectedStart[0],
                hasEnterableRows = { it.surfaces.isNotEmpty() },
                evaluateTier = { p ->
                    Racing.classifyStandardRacingSurfacePage(
                        rowSurfaces = p.surfaces,
                        surfacePreference = "Dirt",
                        allowOffSurfaceFallback = { false },
                        rowDistances = p.distances,
                        preferredDistances = setOf(TrackDistance.MILE),
                        allowDistanceFallback = false,
                    )
                },
                scrollDown = {
                    rejectedDownCalls++
                    if (idx + 1 < rejectedStart.size) rejectedStart[++idx] else rejectedStart[idx]
                },
                scrollUp = { if (idx > 0) rejectedStart[--idx] else rejectedStart[idx] },
                samePage = { a, b -> a.id == b.id },
            )
        assertEquals(1, rejectedDownCalls, "Page with enterable rows rejected by preference must scroll down")
        assertEquals(1, rejectedRes.page.id)
        assertEquals(Racing.StandardRacingSurfaceTier.PREFERRED_OR_UNKNOWN, rejectedRes.tier)

        // Case 3: Mid-search empty page stops scrolling down even when a preferred race sits beyond it.
        // Page 0 = rejected enterable row, Page 1 = no enterable rows, Page 2 = matching Dirt Mile.
        val midEmpty =
            listOf(
                Page(0, listOf(setOf(TrackSurface.TURF)), listOf(setOf(TrackDistance.LONG))),
                Page(1, emptyList(), emptyList()),
                Page(2, listOf(setOf(TrackSurface.DIRT)), listOf(setOf(TrackDistance.MILE))),
            )
        var midIdx = 0
        var midDownCalls = 0
        val midRes =
            Racing.searchStandardRacingPagesForSurface(
                initialPage = midEmpty[0],
                hasEnterableRows = { it.surfaces.isNotEmpty() },
                evaluateTier = { p ->
                    Racing.classifyStandardRacingSurfacePage(
                        rowSurfaces = p.surfaces,
                        surfacePreference = "Dirt",
                        allowOffSurfaceFallback = { false },
                        rowDistances = p.distances,
                        preferredDistances = setOf(TrackDistance.MILE),
                        allowDistanceFallback = false,
                    )
                },
                scrollDown = {
                    midDownCalls++
                    if (midIdx + 1 < midEmpty.size) midEmpty[++midIdx] else midEmpty[midIdx]
                },
                scrollUp = { if (midIdx > 0) midEmpty[--midIdx] else midEmpty[midIdx] },
                samePage = { a, b -> a.id == b.id },
            )
        assertEquals(1, midDownCalls, "Mid-search page with no enterable rows must stop scrolling down before Page 2")
        assertEquals(1, midRes.page.id, "Must stop on empty Page 1 and never advance to Page 2")
        assertEquals(Racing.StandardRacingSurfaceTier.NONE, midRes.tier)

        // Case 4: Mid-search empty page after a fallback Page 0 stops before Page 2 and scrolls back to Page 0.
        val midEmptyWithFallback =
            listOf(
                Page(0, listOf(setOf(TrackSurface.TURF)), listOf(setOf(TrackDistance.MILE))),
                Page(1, emptyList(), emptyList()),
                Page(2, listOf(setOf(TrackSurface.DIRT)), listOf(setOf(TrackDistance.MILE))),
            )
        var fbIdx = 0
        var fbDownCalls = 0
        var fbUpCalls = 0
        val fbRes =
            Racing.searchStandardRacingPagesForSurface(
                initialPage = midEmptyWithFallback[0],
                hasEnterableRows = { it.surfaces.isNotEmpty() },
                evaluateTier = { p ->
                    Racing.classifyStandardRacingSurfacePage(
                        rowSurfaces = p.surfaces,
                        surfacePreference = "Dirt",
                        allowOffSurfaceFallback = { true },
                        rowDistances = p.distances,
                        preferredDistances = setOf(TrackDistance.MILE),
                        allowDistanceFallback = false,
                    )
                },
                scrollDown = {
                    fbDownCalls++
                    if (fbIdx + 1 < midEmptyWithFallback.size) midEmptyWithFallback[++fbIdx] else midEmptyWithFallback[fbIdx]
                },
                scrollUp = {
                    fbUpCalls++
                    if (fbIdx > 0) midEmptyWithFallback[--fbIdx] else midEmptyWithFallback[fbIdx]
                },
                samePage = { a, b -> a.id == b.id },
            )
        assertEquals(1, fbDownCalls, "Must stop downward scroll on empty Page 1 instead of continuing to Page 2")
        assertEquals(1, fbUpCalls, "Must scroll back up from empty Page 1 to fallback Page 0")
        assertEquals(0, fbRes.page.id)
        assertEquals(Racing.StandardRacingSurfaceTier.FALLBACK_B_PLUS, fbRes.tier)

        // Wiring pin: processStandardRacing gates the search on initialEnterable.isNotEmpty() and passes hasEnterableRows.
        var dir: File? = File(System.getProperty("user.dir") ?: ".").absoluteFile
        var racingSource: String? = null
        repeat(8) {
            val f = listOf(
                File(dir, "android/app/src/main/java/com/steve1316/uma_android_automation/bot/Racing.kt"),
                File(dir, "app/src/main/java/com/steve1316/uma_android_automation/bot/Racing.kt"),
                File(dir, "src/main/java/com/steve1316/uma_android_automation/bot/Racing.kt"),
            ).firstOrNull { it.isFile }
            if (f != null && racingSource == null) racingSource = f.readText().replace("\r\n", "\n")
            dir = dir?.parentFile
        }
        val standardBody = requireNotNull(racingSource).substringAfter("private fun processStandardRacing(").substringBefore("private fun processGrandConcertForcedFanRace(")
        assertTrue(standardBody.contains("if ((restrictiveSurface || restrictiveDistance) && initialEnterable.isNotEmpty())"))
        assertTrue(standardBody.contains("hasEnterableRows = { (_, rowRaces) -> rowRaces.isNotEmpty() }"))
    }

    @Test
    @DisplayName("surface and distance fallbacks occupy distinct tiers so neither masks the other")
    fun surfaceAndDistanceFallbacksHaveDistinctTiers() {
        val mileOnly = setOf(TrackDistance.MILE)
        val tierBPlus =
            Racing.classifyStandardRacingSurfacePage(
                rowSurfaces = listOf(setOf(TrackSurface.DIRT)),
                surfacePreference = "Turf",
                allowOffSurfaceFallback = { true },
                rowDistances = listOf(setOf(TrackDistance.MILE)),
                preferredDistances = mileOnly,
                allowDistanceFallback = true,
            )
        val tierDistance =
            Racing.classifyStandardRacingSurfacePage(
                rowSurfaces = listOf(setOf(TrackSurface.TURF)),
                surfacePreference = "Turf",
                allowOffSurfaceFallback = { true },
                rowDistances = listOf(setOf(TrackDistance.LONG)),
                preferredDistances = mileOnly,
                allowDistanceFallback = true,
            )
        val tierBoth =
            Racing.classifyStandardRacingSurfacePage(
                rowSurfaces = listOf(setOf(TrackSurface.DIRT)),
                surfacePreference = "Turf",
                allowOffSurfaceFallback = { true },
                rowDistances = listOf(setOf(TrackDistance.LONG)),
                preferredDistances = mileOnly,
                allowDistanceFallback = true,
            )
        assertEquals(Racing.StandardRacingSurfaceTier.FALLBACK_B_PLUS, tierBPlus)
        assertEquals(Racing.StandardRacingSurfaceTier.FALLBACK_DISTANCE, tierDistance)
        assertEquals(Racing.StandardRacingSurfaceTier.FALLBACK_SURFACE_AND_DISTANCE, tierBoth)
        assertTrue(tierBPlus.ordinal > tierDistance.ordinal, "B+ off-surface at preferred distance outranks unguarded off-distance")
        assertTrue(tierDistance.ordinal > tierBoth.ordinal, "single-axis fallback outranks dual fallback")

        // When both appear on one page, row selection keeps only the higher tier (B+ off-surface at preferred distance).
        val chosen =
            Racing.selectStandardRacingPreferenceIndices(
                rowSurfaces = listOf(setOf(TrackSurface.TURF), setOf(TrackSurface.DIRT), setOf(TrackSurface.DIRT)),
                surfacePreference = "Turf",
                allowOffSurfaceFallback = { true },
                rowDistances = listOf(setOf(TrackDistance.LONG), setOf(TrackDistance.MILE), setOf(TrackDistance.LONG)),
                preferredDistances = mileOnly,
                allowDistanceFallback = true,
            )
        assertEquals(listOf(1), chosen, "FALLBACK_B_PLUS row must win over FALLBACK_DISTANCE and FALLBACK_SURFACE_AND_DISTANCE rows")
    }

    @Test
    @DisplayName("Force Racing overrides terrain and distance locks when nothing passes while still preferring matching races")
    fun forceRacingOverridesTerrainAndDistanceLocksWhenNothingPasses() {
        val mileOnly = setOf(TrackDistance.MILE)

        // Dirt specialist (Turf < B) with preferredTerrain = Dirt and preferredDistances = Mile
        // facing only a Turf Long race: normal racing rejects it, Force Racing enters it.
        assertEquals(
            Racing.StandardRacingSurfaceTier.NONE,
            Racing.classifyStandardRacingSurfacePage(
                rowSurfaces = listOf(setOf(TrackSurface.TURF)),
                surfacePreference = "Dirt",
                allowOffSurfaceFallback = { false },
                rowDistances = listOf(setOf(TrackDistance.LONG)),
                preferredDistances = mileOnly,
                allowDistanceFallback = false,
                allowForceFallback = false,
            ),
        )
        assertEquals(
            emptyList<Int>(),
            Racing.selectStandardRacingPreferenceIndices(
                rowSurfaces = listOf(setOf(TrackSurface.TURF)),
                surfacePreference = "Dirt",
                allowOffSurfaceFallback = { false },
                rowDistances = listOf(setOf(TrackDistance.LONG)),
                preferredDistances = mileOnly,
                allowDistanceFallback = false,
                allowForceFallback = false,
            ),
        )

        assertEquals(
            Racing.StandardRacingSurfaceTier.FORCE_FALLBACK,
            Racing.classifyStandardRacingSurfacePage(
                rowSurfaces = listOf(setOf(TrackSurface.TURF)),
                surfacePreference = "Dirt",
                allowOffSurfaceFallback = { false },
                rowDistances = listOf(setOf(TrackDistance.LONG)),
                preferredDistances = mileOnly,
                allowDistanceFallback = true,
                allowForceFallback = true,
            ),
        )
        assertEquals(
            listOf(0),
            Racing.selectStandardRacingPreferenceIndices(
                rowSurfaces = listOf(setOf(TrackSurface.TURF)),
                surfacePreference = "Dirt",
                allowOffSurfaceFallback = { false },
                rowDistances = listOf(setOf(TrackDistance.LONG)),
                preferredDistances = mileOnly,
                allowDistanceFallback = true,
                allowForceFallback = true,
            ),
            "Force Racing must fall back to the enterable race when no race satisfies terrain/distance locks",
        )

        // When a matching race sits on page 1, Force Racing still scrolls past FORCE_FALLBACK page 0 to pick it.
        data class Page(val id: Int, val surfaces: List<Set<TrackSurface>>, val distances: List<Set<TrackDistance>>)
        val pages =
            listOf(
                Page(0, listOf(setOf(TrackSurface.TURF)), listOf(setOf(TrackDistance.LONG))),
                Page(1, listOf(setOf(TrackSurface.DIRT)), listOf(setOf(TrackDistance.MILE))),
            )
        var idx = 0
        val res =
            Racing.searchStandardRacingPagesForSurface(
                initialPage = pages[0],
                hasEnterableRows = { it.surfaces.isNotEmpty() },
                evaluateTier = { p ->
                    Racing.classifyStandardRacingSurfacePage(
                        rowSurfaces = p.surfaces,
                        surfacePreference = "Dirt",
                        allowOffSurfaceFallback = { false },
                        rowDistances = p.distances,
                        preferredDistances = mileOnly,
                        allowDistanceFallback = true,
                        allowForceFallback = true,
                    )
                },
                scrollDown = { if (idx + 1 < pages.size) pages[++idx] else pages[idx] },
                scrollUp = { if (idx > 0) pages[--idx] else pages[idx] },
                samePage = { a, b -> a.id == b.id },
            )
        assertEquals(1, res.page.id, "Force Racing must still prefer matching Dirt Mile on page 1 over Turf Long on page 0")
        assertEquals(Racing.StandardRacingSurfaceTier.PREFERRED_OR_UNKNOWN, res.tier)

        // When requireGoalGrade is true and the goal-grade row fails terrain/distance locks,
        // Force Racing fallback must stay strictly inside the goal-grade pool and never admit non-goal rows.
        assertEquals(
            Racing.StandardRacingSurfaceTier.FORCE_FALLBACK,
            Racing.classifyStandardRacingSurfacePage(
                rowSurfaces = listOf(setOf(TrackSurface.TURF), setOf(TrackSurface.TURF)),
                surfacePreference = "Dirt",
                rowMeetsGoalGrade = listOf(true, false),
                requireGoalGrade = true,
                allowOffSurfaceFallback = { false },
                rowDistances = listOf(setOf(TrackDistance.LONG), setOf(TrackDistance.LONG)),
                preferredDistances = mileOnly,
                allowDistanceFallback = true,
                allowForceFallback = true,
            ),
        )
        assertEquals(
            listOf(0),
            Racing.selectStandardRacingPreferenceIndices(
                rowSurfaces = listOf(setOf(TrackSurface.TURF), setOf(TrackSurface.TURF)),
                surfacePreference = "Dirt",
                rowMeetsGoalGrade = listOf(true, false),
                requireGoalGrade = true,
                allowOffSurfaceFallback = { false },
                rowDistances = listOf(setOf(TrackDistance.LONG), setOf(TrackDistance.LONG)),
                preferredDistances = mileOnly,
                allowDistanceFallback = true,
                allowForceFallback = true,
            ),
            "Force Racing fallback must return only goal-grade row 0, never non-goal row 1",
        )
        assertEquals(
            listOf(0),
            Racing.selectStandardRacingPreferenceIndices(
                rowSurfaces = listOf(setOf(TrackSurface.TURF), setOf(TrackSurface.DIRT)),
                surfacePreference = "Dirt",
                rowMeetsGoalGrade = listOf(true, false),
                requireGoalGrade = true,
                allowOffSurfaceFallback = { false },
                rowDistances = listOf(setOf(TrackDistance.LONG), setOf(TrackDistance.MILE)),
                preferredDistances = mileOnly,
                allowDistanceFallback = true,
                allowForceFallback = true,
            ),
            "Force Racing fallback must still keep only goal-grade row 0 even when a non-goal row matches terrain and distance",
        )
    }

    @Test
    @DisplayName("surface page search retries a failed upward swipe once before giving up")
    fun standardRacingSurfacePageSearchRetriesFailedScrollUpOnce() {
        data class FakePage(val id: Int, val surfaces: List<Set<TrackSurface>>)

        val pages = listOf(FakePage(0, listOf(setOf(TrackSurface.TURF))), FakePage(1, emptyList()))

        // Case 1: first scrollUp returns null (dropped swipe), retry succeeds -> recovers page 0.
        var idx = 0
        var upCalls = 0
        val recoveredNull =
            Racing.searchStandardRacingPagesForSurface(
                initialPage = pages[0],
                hasEnterableRows = { it.surfaces.isNotEmpty() },
                evaluateTier = { p ->
                    Racing.classifyStandardRacingSurfacePage(
                        rowSurfaces = p.surfaces,
                        surfacePreference = "Dirt",
                        allowOffSurfaceFallback = { true },
                    )
                },
                scrollDown = { if (idx + 1 < pages.size) pages[++idx] else pages[idx] },
                scrollUp = {
                    upCalls++
                    if (upCalls == 1) null else pages[--idx]
                },
                samePage = { a, b -> a.id == b.id },
            )
        assertEquals(0, recoveredNull.page.id, "A single dropped upward swipe must retry once and recover page 0")
        assertEquals(Racing.StandardRacingSurfaceTier.FALLBACK_B_PLUS, recoveredNull.tier)
        assertEquals(2, upCalls)

        // Case 2: first scrollUp returns samePage (unmoved swipe), retry succeeds -> recovers page 0.
        idx = 0
        upCalls = 0
        val recoveredNoOp =
            Racing.searchStandardRacingPagesForSurface(
                initialPage = pages[0],
                hasEnterableRows = { it.surfaces.isNotEmpty() },
                evaluateTier = { p ->
                    Racing.classifyStandardRacingSurfacePage(
                        rowSurfaces = p.surfaces,
                        surfacePreference = "Dirt",
                        allowOffSurfaceFallback = { true },
                    )
                },
                scrollDown = { if (idx + 1 < pages.size) pages[++idx] else pages[idx] },
                scrollUp = {
                    upCalls++
                    if (upCalls == 1) pages[idx] else pages[--idx]
                },
                samePage = { a, b -> a.id == b.id },
            )
        assertEquals(0, recoveredNoOp.page.id, "A single unmoved upward swipe must retry once and recover page 0")
        assertEquals(Racing.StandardRacingSurfaceTier.FALLBACK_B_PLUS, recoveredNoOp.tier)
        assertEquals(2, upCalls)

        // Case 3: two consecutive failed upward swipes stop cleanly after the single retry.
        idx = 0
        upCalls = 0
        val stuckUp =
            Racing.searchStandardRacingPagesForSurface(
                initialPage = pages[0],
                hasEnterableRows = { it.surfaces.isNotEmpty() },
                evaluateTier = { p ->
                    Racing.classifyStandardRacingSurfacePage(
                        rowSurfaces = p.surfaces,
                        surfacePreference = "Dirt",
                        allowOffSurfaceFallback = { true },
                    )
                },
                scrollDown = { if (idx + 1 < pages.size) pages[++idx] else pages[idx] },
                scrollUp = {
                    upCalls++
                    null
                },
                samePage = { a, b -> a.id == b.id },
            )
        assertEquals(1, stuckUp.page.id)
        assertEquals(2, upCalls, "Must stop after retrying one consecutive failed upward swipe")
    }

    @Test
    @DisplayName("surface page search recovers last usable page when scroll-back drifts onto a page with no usable row")
    fun standardRacingSurfacePageSearchRecoversFromDriftedEmptyScrollBack() {
        data class Page(val id: Int, val surfaces: List<Set<TrackSurface>>, val distances: List<Set<TrackDistance>>)

        val mileOnly = setOf(TrackDistance.MILE)
        val page0BPlus = Page(0, listOf(setOf(TrackSurface.DIRT)), listOf(setOf(TrackDistance.MILE)))
        val page1Dist = Page(1, listOf(setOf(TrackSurface.TURF)), listOf(setOf(TrackDistance.LONG)))
        val driftedEmpty = Page(99, emptyList(), emptyList())

        // Case 1: Page 0 = FALLBACK_B_PLUS, Page 1 = FALLBACK_DISTANCE.
        // Scroll-back from Page 1 lands on a drifted empty page on swipe 1, then fails twice.
        // Must swipe back down to recover Page 1 instead of returning the drifted NONE page.
        var current = page0BPlus
        var downCount = 0
        var upCount = 0
        val res1 =
            Racing.searchStandardRacingPagesForSurface(
                initialPage = current,
                hasEnterableRows = { it.surfaces.isNotEmpty() },
                evaluateTier = { p ->
                    Racing.classifyStandardRacingSurfacePage(
                        rowSurfaces = p.surfaces,
                        surfacePreference = "Turf",
                        allowOffSurfaceFallback = { true },
                        rowDistances = p.distances,
                        preferredDistances = mileOnly,
                        allowDistanceFallback = true,
                    )
                },
                scrollDown = { from ->
                    downCount++
                    when (from.id) {
                        0 -> {
                            current = page1Dist
                            current
                        }
                        99 -> {
                            current = page1Dist
                            current
                        }
                        else -> from
                    }
                },
                scrollUp = {
                    upCount++
                    if (upCount == 1) {
                        current = driftedEmpty
                        current
                    } else {
                        null
                    }
                },
                samePage = { a, b -> a.id == b.id },
            )
        assertEquals(1, res1.page.id, "Must scroll back down from drifted empty page to usable Page 1")
        assertEquals(Racing.StandardRacingSurfaceTier.FALLBACK_DISTANCE, res1.tier)
        assertEquals(3, upCount, "1 drifted swipe + 2 failed swipes before exiting scroll-up")
        assertEquals(3, downCount, "1 initial scroll-down + 1 bottom check + 1 recovery scroll-down")

        // Case 2: Page 0 = FALLBACK_B_PLUS, Page 1 = FALLBACK_DISTANCE, Page 2 = NONE (empty).
        // Scroll-up passes Page 1 (usable), then drifts past it onto driftedEmpty and runs out of swipes.
        // Must swipe back down to recover Page 1.
        val page2Empty = Page(2, emptyList(), emptyList())
        var stage = 0
        var upCalls2 = 0
        var downCalls2 = 0
        val res2 =
            Racing.searchStandardRacingPagesForSurface(
                initialPage = page0BPlus,
                hasEnterableRows = { it.surfaces.isNotEmpty() },
                evaluateTier = { p ->
                    Racing.classifyStandardRacingSurfacePage(
                        rowSurfaces = p.surfaces,
                        surfacePreference = "Turf",
                        allowOffSurfaceFallback = { true },
                        rowDistances = p.distances,
                        preferredDistances = mileOnly,
                        allowDistanceFallback = true,
                    )
                },
                scrollDown = { from ->
                    downCalls2++
                    when (from.id) {
                        0 -> page1Dist
                        1 -> page2Empty
                        99 -> page1Dist
                        else -> from
                    }
                },
                scrollUp = {
                    upCalls2++
                    when (stage++) {
                        0 -> page1Dist
                        1 -> driftedEmpty
                        else -> null
                    }
                },
                samePage = { a, b -> a.id == b.id },
            )
        assertEquals(1, res2.page.id, "Must recover intermediate usable Page 1 after overshooting onto drifted empty page")
        assertEquals(Racing.StandardRacingSurfaceTier.FALLBACK_DISTANCE, res2.tier)
        assertEquals(3, downCalls2, "2 initial down swipes + 1 recovery down swipe")
        assertEquals(4, upCalls2, "1 up to Page 1 + 1 drifted up + 2 failed up swipes")

        // Case 3: Mid-search empty-page stop with NO usable page seen on the way up.
        // Page 0 = FALLBACK_B_PLUS, Page 1 = NONE (empty, stops down-search with currentTier = NONE).
        // Scroll-up overshoots Page 0 onto driftedEmpty (lastUsableUpStep stays -1), then fails twice.
        // Must still swipe back down to recover Page 0 instead of returning driftedEmpty.
        val page1Empty = Page(1, emptyList(), emptyList())
        var upCalls3 = 0
        var downCalls3 = 0
        val res3 =
            Racing.searchStandardRacingPagesForSurface(
                initialPage = page0BPlus,
                hasEnterableRows = { it.surfaces.isNotEmpty() },
                evaluateTier = { p ->
                    Racing.classifyStandardRacingSurfacePage(
                        rowSurfaces = p.surfaces,
                        surfacePreference = "Turf",
                        allowOffSurfaceFallback = { true },
                        rowDistances = p.distances,
                        preferredDistances = mileOnly,
                        allowDistanceFallback = true,
                    )
                },
                scrollDown = { from ->
                    downCalls3++
                    when (from.id) {
                        0 -> page1Empty
                        99 -> page0BPlus
                        else -> from
                    }
                },
                scrollUp = {
                    upCalls3++
                    if (upCalls3 == 1) driftedEmpty else null
                },
                samePage = { a, b -> a.id == b.id },
            )
        assertEquals(0, res3.page.id, "Must swipe back down after mid-search empty-page stop even when scroll-up never saw a usable page")
        assertEquals(Racing.StandardRacingSurfaceTier.FALLBACK_B_PLUS, res3.tier)
        assertEquals(2, downCalls3, "1 initial down swipe onto empty page + 1 recovery down swipe")
        assertEquals(3, upCalls3, "1 drifted up swipe + 2 failed up swipes")

        // Case 4: Mid-search empty-page stop where scroll-up immediately fails twice (upSwipesSucceeded == 0)
        // must NOT issue pointless recovery down-swipes.
        var upCalls4 = 0
        var downCalls4 = 0
        val res4 =
            Racing.searchStandardRacingPagesForSurface(
                initialPage = page0BPlus,
                hasEnterableRows = { it.surfaces.isNotEmpty() },
                evaluateTier = { p ->
                    Racing.classifyStandardRacingSurfacePage(
                        rowSurfaces = p.surfaces,
                        surfacePreference = "Turf",
                        allowOffSurfaceFallback = { true },
                        rowDistances = p.distances,
                        preferredDistances = mileOnly,
                        allowDistanceFallback = true,
                    )
                },
                scrollDown = { from ->
                    downCalls4++
                    if (from.id == 0) page1Empty else from
                },
                scrollUp = {
                    upCalls4++
                    null
                },
                samePage = { a, b -> a.id == b.id },
            )
        assertEquals(1, res4.page.id)
        assertEquals(Racing.StandardRacingSurfaceTier.NONE, res4.tier)
        assertEquals(1, downCalls4, "No recovery down-swipe when zero upward swipes succeeded")
        assertEquals(2, upCalls4)

        // Case 5: Recovery swipe budget tracks the last usable upward step (lastUsableUpStep = 1),
        // not step 0: after stepping up to usable Page 1 (step 1) and drifting through 2 empty pages
        // (steps 2 and 3, exhausting maxUpSwipes = 3), recovery caps at (3 - 1) + 1 = 3 down-swipes.
        val driftedEmpty2 = Page(98, emptyList(), emptyList())
        var stage5 = 0
        var downCalls5 = 0
        var recoveryDownIdx = 0
        val recoveryEmptyPages = (200..210).map { Page(it, emptyList(), emptyList()) }
        val res5 =
            Racing.searchStandardRacingPagesForSurface(
                initialPage = page0BPlus,
                hasEnterableRows = { it.surfaces.isNotEmpty() },
                evaluateTier = { p ->
                    Racing.classifyStandardRacingSurfacePage(
                        rowSurfaces = p.surfaces,
                        surfacePreference = "Turf",
                        allowOffSurfaceFallback = { true },
                        rowDistances = p.distances,
                        preferredDistances = mileOnly,
                        allowDistanceFallback = true,
                    )
                },
                scrollDown = { from ->
                    downCalls5++
                    when (from.id) {
                        0 -> page1Dist
                        1 -> page2Empty
                        else -> recoveryEmptyPages[recoveryDownIdx++]
                    }
                },
                scrollUp = {
                    when (stage5++) {
                        0 -> page1Dist
                        1 -> driftedEmpty
                        else -> driftedEmpty2
                    }
                },
                samePage = { a, b -> a.id == b.id },
            )
        assertEquals(Racing.StandardRacingSurfaceTier.NONE, res5.tier)
        assertEquals(3, recoveryDownIdx, "recovery budget must be (upSwipesSucceeded - lastUsableUpStep) + 1 = 3, not 4")
        assertEquals(5, downCalls5, "2 initial down swipes + 3 bounded recovery down swipes")
    }

    @Test
    @DisplayName("standard racing preferred-terrain filter preserves B+ off-surface graded-goal race over preferred-surface non-goal race")
    fun standardRacingSurfaceFilterPreservesOffSurfaceGoalGradeRace() {
        // Row 0 is a Turf G1 (meets goal), Row 1 is a Dirt OP (does not meet goal).
        // A dual-surface trainee (Turf A, Dirt A) with preferredTerrain = "Dirt" must keep Row 0
        // rather than letting Row 1 drop the only goal-grade race on screen.
        val dualSurfaceTier =
            Racing.classifyStandardRacingSurfacePage(
                rowSurfaces = listOf(setOf(TrackSurface.TURF), setOf(TrackSurface.DIRT)),
                surfacePreference = "Dirt",
                rowMeetsGoalGrade = listOf(true, false),
                requireGoalGrade = true,
                allowOffSurfaceFallback = { surfaces -> TrackSurface.TURF in surfaces || TrackSurface.DIRT in surfaces },
            )
        val dualSurface =
            Racing.selectStandardRacingPreferenceIndices(
                rowSurfaces = listOf(setOf(TrackSurface.TURF), setOf(TrackSurface.DIRT)),
                surfacePreference = "Dirt",
                rowMeetsGoalGrade = listOf(true, false),
                requireGoalGrade = true,
                allowOffSurfaceFallback = { surfaces -> TrackSurface.TURF in surfaces || TrackSurface.DIRT in surfaces },
            )
        assertEquals(Racing.StandardRacingSurfaceTier.FALLBACK_B_PLUS, dualSurfaceTier)
        assertEquals(listOf(0), dualSurface, "B+ off-surface goal-grade row must not be dropped for a non-goal preferred-surface row")

        // When both Turf G1 and Dirt G1 meet the goal grade, Dirt G1 still wins.
        val bothGoalGrade =
            Racing.selectStandardRacingPreferenceIndices(
                rowSurfaces = listOf(setOf(TrackSurface.TURF), setOf(TrackSurface.DIRT)),
                surfacePreference = "Dirt",
                rowMeetsGoalGrade = listOf(true, true),
                requireGoalGrade = true,
                allowOffSurfaceFallback = { true },
            )
        assertEquals(listOf(1), bothGoalGrade, "preferred surface still wins among goal-grade rows")

        // A Turf E-G dirt specialist must still reject the off-surface Turf G1 when aptitude is below B.
        val dirtOnlyTier =
            Racing.classifyStandardRacingSurfacePage(
                rowSurfaces = listOf(setOf(TrackSurface.TURF), setOf(TrackSurface.DIRT)),
                surfacePreference = "Dirt",
                rowMeetsGoalGrade = listOf(true, false),
                requireGoalGrade = true,
                allowOffSurfaceFallback = { surfaces -> TrackSurface.DIRT in surfaces },
            )
        val dirtOnly =
            Racing.selectStandardRacingPreferenceIndices(
                rowSurfaces = listOf(setOf(TrackSurface.TURF), setOf(TrackSurface.DIRT)),
                surfacePreference = "Dirt",
                rowMeetsGoalGrade = listOf(true, false),
                requireGoalGrade = true,
                allowOffSurfaceFallback = { surfaces -> TrackSurface.DIRT in surfaces },
            )
        assertEquals(Racing.StandardRacingSurfaceTier.NONE, dirtOnlyTier, "off-surface goal row below B aptitude must classify as NONE")
        assertEquals(emptyList<Int>(), dirtOnly, "off-surface row below B aptitude is never entered")
    }

    @Test
    @DisplayName("isSameStandardRacingPage treats two anchorless pages as distinct so scroll recovery continues")
    fun anchorlessPagesAreDistinctDuringScrollRecovery() {
        val anchorA = org.opencv.core.Point(100.0, 500.0)
        val anchorB = org.opencv.core.Point(100.0, 700.0)

        // Two anchorless pages must never compare equal.
        assertFalse(
            Racing.isSameStandardRacingPage(emptyList(), emptyList(), emptyList(), emptyList()),
            "two empty/anchorless pages must be treated as distinct",
        )
        // Non-empty identical pages still compare equal.
        assertTrue(
            Racing.isSameStandardRacingPage(listOf(anchorA), listOf(emptyList()), listOf(anchorA), listOf(emptyList())),
        )
        // Different anchor positions compare distinct.
        assertFalse(
            Racing.isSameStandardRacingPage(listOf(anchorA), listOf(emptyList()), listOf(anchorB), listOf(emptyList())),
        )

        // End-to-end with searchStandardRacingPagesForSurface: scrolling down hits an anchorless
        // page, then scrolling up passes another anchorless frame before landing back on the
        // initial usable fallback page. Because anchorless pages are distinct, scroll-up does not
        // abort early as a duplicate page.
        val usablePage = listOf(anchorA) to listOf(emptyList<Racing.RaceData>())
        val emptyPage1 = emptyList<org.opencv.core.Point>() to emptyList<List<Racing.RaceData>>()
        val emptyPage2 = emptyList<org.opencv.core.Point>() to emptyList<List<Racing.RaceData>>()
        var upCalls = 0
        val result =
            Racing.searchStandardRacingPagesForSurface(
                initialPage = usablePage,
                maxScrollAttempts = 3,
                hasEnterableRows = { it.first.isNotEmpty() },
                evaluateTier = { if (it.first.isNotEmpty()) Racing.StandardRacingSurfaceTier.FALLBACK_B_PLUS else Racing.StandardRacingSurfaceTier.NONE },
                scrollDown = { emptyPage1 },
                scrollUp = {
                    upCalls++
                    if (upCalls == 1) emptyPage2 else usablePage
                },
                samePage = { a, b -> Racing.isSameStandardRacingPage(a.first, a.second, b.first, b.second) },
            )
        assertEquals(Racing.StandardRacingSurfaceTier.FALLBACK_B_PLUS, result.tier)
        assertEquals(usablePage, result.page)
        assertEquals(2, upCalls)

        // Wiring check: processStandardRacing passes isSameStandardRacingPage as samePage.
        var dir: File? = File(System.getProperty("user.dir") ?: ".").absoluteFile
        var racingSource: String? = null
        repeat(8) {
            val f = listOf(
                File(dir, "android/app/src/main/java/com/steve1316/uma_android_automation/bot/Racing.kt"),
                File(dir, "app/src/main/java/com/steve1316/uma_android_automation/bot/Racing.kt"),
                File(dir, "src/main/java/com/steve1316/uma_android_automation/bot/Racing.kt"),
            ).firstOrNull { it.isFile }
            if (f != null && racingSource == null) racingSource = f.readText().replace("\r\n", "\n")
            dir = dir?.parentFile
        }
        assertTrue(
            requireNotNull(racingSource).contains("isSameStandardRacingPage(a.first.map { it.location }, a.second, b.first.map { it.location }, b.second)"),
            "processStandardRacing must use isSameStandardRacingPage for samePage",
        )
    }
}
