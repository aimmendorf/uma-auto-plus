package com.steve1316.uma_android_automation.bot

import com.steve1316.uma_android_automation.bot.campaigns.closeInsightTreeIfOpen
import com.steve1316.uma_android_automation.types.StatName
import com.steve1316.uma_android_automation.utils.FixturePng
import com.steve1316.uma_android_automation.utils.FragmentStat
import com.steve1316.uma_android_automation.utils.GoddessColor
import com.steve1316.uma_android_automation.utils.GrandmastersGeometry
import com.steve1316.uma_android_automation.utils.GrandmastersMainTreeLayout
import com.steve1316.uma_android_automation.utils.SparkPixelSampler
import com.steve1316.uma_android_automation.utils.grandmastersAbsorbConfirmPresent
import com.steve1316.uma_android_automation.utils.grandmastersInsightTreeLearnable
import com.steve1316.uma_android_automation.utils.grandmastersInsightTreePresent
import com.steve1316.uma_android_automation.utils.grandmastersWisdomAcquiredDialogPresent
import com.steve1316.uma_android_automation.utils.grandmastersWisdomReadyLayoutOnMain
import com.steve1316.uma_android_automation.utils.grandmastersWisdomReadyOnMain
import com.steve1316.uma_android_automation.utils.grandmastersWisdomReadyOnRaceDay
import com.steve1316.uma_android_automation.utils.predictWisdomColor
import com.steve1316.uma_android_automation.utils.readGrandmastersFragmentSlots
import com.steve1316.uma_android_automation.utils.readGrandmastersInsightTreeWisdomColor
import com.steve1316.uma_android_automation.utils.readGrandmastersTrainingFragments
import com.steve1316.uma_android_automation.utils.readGrandmastersWisdomAcquiredColor
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test

@DisplayName("Grandmasters fragment/Wisdom readers and MVP absorb policy")
class GrandmastersFragmentTest {
    private fun loadFixture(dir: String, name: String): FixturePng {
        val stream =
            requireNotNull(javaClass.getResourceAsStream("/fixtures/$dir/$name.png")) {
                "missing fixture: /fixtures/$dir/$name.png"
            }
        return stream.use { FixturePng.read(it) }
    }

    private fun sampler(png: FixturePng): SparkPixelSampler = SparkPixelSampler { x, y -> png.getRGB(x, y) }

    @Nested
    @DisplayName("tree slots and Divine Wisdom color prediction")
    inner class TreeSlots {
        @Test
        fun `reads empty, partial, and full 8-slot Fragments sidebars accurately`() {
            val empty = loadFixture("grandmasters", "main_turn_predebut")
            val emptySlots = readGrandmastersFragmentSlots(sampler(empty), empty.width, empty.height)
            assertEquals(List(8) { null }, emptySlots)
            assertNull(predictWisdomColor(emptySlots))

            val four = loadFixture("grandmasters", "main_gm_phase_5turns")
            val fourSlots = readGrandmastersFragmentSlots(sampler(four), four.width, four.height)
            assertEquals(
                listOf(GoddessColor.RED, GoddessColor.YELLOW, GoddessColor.YELLOW, GoddessColor.YELLOW, null, null, null, null),
                fourSlots,
            )
            assertNull(predictWisdomColor(fourSlots))

            val full = loadFixture("grandmasters", "main_wisdom_ready_8slots")
            val fullSlots = readGrandmastersFragmentSlots(sampler(full), full.width, full.height)
            assertEquals(
                listOf(
                    GoddessColor.BLUE,
                    GoddessColor.YELLOW,
                    GoddessColor.YELLOW,
                    GoddessColor.RED,
                    GoddessColor.BLUE,
                    GoddessColor.RED,
                    GoddessColor.YELLOW,
                    GoddessColor.RED,
                ),
                fullSlots,
            )
            assertEquals(GoddessColor.BLUE, predictWisdomColor(fullSlots))
        }

        @Test
        fun `unreadable or hidden Grandmasters sidebar slots never count as free slots and Wisdom Ready vetoes free slots`() {
            val empty = loadFixture("grandmasters", "main_turn_predebut")
            val emptyStates = com.steve1316.uma_android_automation.utils.readGrandmastersFragmentSlotStates(sampler(empty), empty.width, empty.height)
            assertEquals(List(8) { com.steve1316.uma_android_automation.utils.FragmentSlotState.EMPTY }, emptyStates)
            assertEquals(8, com.steve1316.uma_android_automation.bot.campaigns.freeGrandmastersFragmentSlotCount(emptyStates))

            val four = loadFixture("grandmasters", "main_gm_phase_5turns")
            val fourStates = com.steve1316.uma_android_automation.utils.readGrandmastersFragmentSlotStates(sampler(four), four.width, four.height)
            assertEquals(
                listOf(
                    com.steve1316.uma_android_automation.utils.FragmentSlotState.RED,
                    com.steve1316.uma_android_automation.utils.FragmentSlotState.YELLOW,
                    com.steve1316.uma_android_automation.utils.FragmentSlotState.YELLOW,
                    com.steve1316.uma_android_automation.utils.FragmentSlotState.YELLOW,
                    com.steve1316.uma_android_automation.utils.FragmentSlotState.EMPTY,
                    com.steve1316.uma_android_automation.utils.FragmentSlotState.EMPTY,
                    com.steve1316.uma_android_automation.utils.FragmentSlotState.EMPTY,
                    com.steve1316.uma_android_automation.utils.FragmentSlotState.EMPTY,
                ),
                fourStates,
            )
            assertEquals(4, com.steve1316.uma_android_automation.bot.campaigns.freeGrandmastersFragmentSlotCount(fourStates))

            val full = loadFixture("grandmasters", "main_wisdom_ready_8slots")
            val fullStates = com.steve1316.uma_android_automation.utils.readGrandmastersFragmentSlotStates(sampler(full), full.width, full.height)
            assertEquals(0, com.steve1316.uma_android_automation.bot.campaigns.freeGrandmastersFragmentSlotCount(fullStates))

            // Hidden sidebar on Finale race day and occluded/blank/flat-grey frames must read UNREADABLE, never EMPTY.
            val hidden = loadFixture("grandmasters", "main_gm_finale_race_day")
            val hiddenStates = com.steve1316.uma_android_automation.utils.readGrandmastersFragmentSlotStates(sampler(hidden), hidden.width, hidden.height)
            assertTrue(hiddenStates.any { it == com.steve1316.uma_android_automation.utils.FragmentSlotState.UNREADABLE })
            assertNull(com.steve1316.uma_android_automation.bot.campaigns.freeGrandmastersFragmentSlotCount(hiddenStates))

            for (solid in listOf(0xFF000000.toInt(), 0xFFFFFFFF.toInt(), 0xFFD8D8D8.toInt())) {
                val solidStates = com.steve1316.uma_android_automation.utils.readGrandmastersFragmentSlotStates(SparkPixelSampler { _, _ -> solid }, 1080, 1920)
                assertEquals(List(8) { com.steve1316.uma_android_automation.utils.FragmentSlotState.UNREADABLE }, solidStates)
                assertNull(com.steve1316.uma_android_automation.bot.campaigns.freeGrandmastersFragmentSlotCount(solidStates))
            }

            // 7 filled slots plus 1 unreadable trailing slot must return null (not 1 free slot).
            val sevenPlusUnreadable =
                List(7) { com.steve1316.uma_android_automation.utils.FragmentSlotState.RED } +
                    listOf(com.steve1316.uma_android_automation.utils.FragmentSlotState.UNREADABLE)
            assertNull(com.steve1316.uma_android_automation.bot.campaigns.freeGrandmastersFragmentSlotCount(sevenPlusUnreadable))
            // Wisdom Ready vetoes free slots to 0 even if a sidebar slot was unreadable or empty.
            assertEquals(0, com.steve1316.uma_android_automation.bot.campaigns.freeGrandmastersFragmentSlotCount(sevenPlusUnreadable, wisdomReady = true))
            assertEquals(0, com.steve1316.uma_android_automation.bot.campaigns.freeGrandmastersFragmentSlotCount(fourStates, wisdomReady = true))

            val gmSrc = repoFile("android/app/src/main/java/com/steve1316/uma_android_automation/bot/campaigns/Grandmasters.kt").readText().replace("\r\n", "\n")
            val onMainBody = gmSrc.substringAfter("override fun onMainScreenEntry() {").substringBefore("override fun handleRaceEvents(")
            assertFalse(
                onMainBody.contains("carriedFragmentSlotsObserved = true"),
                "onMainScreenEntry must only mark fragment slots observed when all 8 sidebar slots read cleanly",
            )
            assertTrue(onMainBody.contains("readGrandmastersFragmentSlotStates("))
            assertTrue(onMainBody.contains("wisdomReadyHeldThisTurn = true"))
        }

        @Test
        fun `predicts Wisdom color from row-2 crystals and plurality across all 8 fragments, returning null on coin-flip ties and resolving from dialog or tree`() {
            // Row-2 crystals: slot 0 = YELLOW, slot 4 = RED; counts: Y=2, R=4, B=2 -> RED wins.
            val redMajority =
                listOf(
                    GoddessColor.YELLOW,
                    GoddessColor.BLUE,
                    GoddessColor.YELLOW,
                    GoddessColor.BLUE,
                    GoddessColor.RED,
                    GoddessColor.RED,
                    GoddessColor.RED,
                    GoddessColor.RED,
                )
            assertEquals(GoddessColor.RED, predictWisdomColor(redMajority))

            // Row-2 crystals: slot 0 = YELLOW, slot 4 = RED; tie Y=3, R=3, B=2 -> coin flip in game, so prediction returns null.
            val tieYellowLeft =
                listOf(
                    GoddessColor.YELLOW,
                    GoddessColor.BLUE,
                    GoddessColor.YELLOW,
                    GoddessColor.RED,
                    GoddessColor.RED,
                    GoddessColor.YELLOW,
                    GoddessColor.BLUE,
                    GoddessColor.RED,
                )
            assertNull(predictWisdomColor(tieYellowLeft))

            // Tie slots (3 red, 3 blue, slots 1/5 red and blue) must NOT predict RED for a hold decision;
            // the real color read from "Wisdom Acquired!" or the Insight Tree decides whether to absorb or hold.
            val tieRedBlue =
                listOf(
                    GoddessColor.RED,
                    GoddessColor.YELLOW,
                    GoddessColor.RED,
                    GoddessColor.YELLOW,
                    GoddessColor.BLUE,
                    GoddessColor.RED,
                    GoddessColor.BLUE,
                    GoddessColor.BLUE,
                )
            assertNull(predictWisdomColor(tieRedBlue), "tied 3 red / 3 blue slots must not predict RED")

            // When the coin flip landed on Blue (or Yellow on the Insight Tree fixture), turn 46 (2 before 48) absorbs immediately instead of holding as fake RED.
            val yellowTree = loadFixture("grandmasters", "insight_tree_yellow_learnable")
            val treeObserved = readGrandmastersInsightTreeWisdomColor(sampler(yellowTree), yellowTree.width, yellowTree.height)
            assertEquals(GoddessColor.YELLOW, treeObserved)
            val resolvedNonRed = com.steve1316.uma_android_automation.utils.resolveReadyWisdomColor(tieRedBlue, GoddessColor.BLUE)
            assertEquals(GoddessColor.BLUE, resolvedNonRed)
            val nonRedVerdict =
                GrandmastersAbsorbPolicy.decide(
                    GrandmastersAbsorbInput(
                        readyColor = resolvedNonRed,
                        slotsFilled = 8,
                        day = 46,
                        energyPercent = 70,
                    ),
                )
            assertEquals(GrandmastersAbsorbDecision.ABSORB, nonRedVerdict.decision, "tied slots resolved as BLUE must absorb instead of holding as fake RED")
            assertNotEquals("red_hold_for_scenario_race", nonRedVerdict.rule)

            // When the real "Wisdom Acquired!" dialog read RED, resolveReadyWisdomColor carries RED and holds for turn 48.
            val acquiredRed = loadFixture("grandmasters", "wisdom_acquired_red")
            val dialogObserved = readGrandmastersWisdomAcquiredColor(sampler(acquiredRed), acquiredRed.width, acquiredRed.height)
            assertEquals(GoddessColor.RED, dialogObserved)
            val resolvedRed = com.steve1316.uma_android_automation.utils.resolveReadyWisdomColor(tieRedBlue, dialogObserved)
            assertEquals(GoddessColor.RED, resolvedRed)
            val redVerdict =
                GrandmastersAbsorbPolicy.decide(
                    GrandmastersAbsorbInput(
                        readyColor = resolvedRed,
                        slotsFilled = 8,
                        day = 46,
                        energyPercent = 70,
                    ),
                )
            assertEquals(GrandmastersAbsorbDecision.HOLD, redVerdict.decision)
            assertEquals("red_hold_for_scenario_race", redVerdict.rule)
        }
    }

    @Nested
    @DisplayName("training action fragment badges and x2 markers")
    inner class TrainingBadges {
        @Test
        fun `reads goddess colors, stat icons, and non-x2 state on all three goddess colors`() {
            val png = loadFixture("grandmasters", "training_all_three_colors")
            val reads = readGrandmastersTrainingFragments(sampler(png), png.width, png.height, selectedIndex = 2)
            assertEquals(GoddessColor.BLUE, reads[StatName.SPEED]?.color)
            assertEquals(FragmentStat.GUTS, reads[StatName.SPEED]?.stat)
            assertEquals(false, reads[StatName.SPEED]?.isDouble)

            assertEquals(GoddessColor.RED, reads[StatName.STAMINA]?.color)
            assertEquals(FragmentStat.STAMINA, reads[StatName.STAMINA]?.stat)
            assertEquals(false, reads[StatName.STAMINA]?.isDouble)

            assertEquals(GoddessColor.BLUE, reads[StatName.POWER]?.color)
            assertEquals(false, reads[StatName.POWER]?.isDouble)

            assertEquals(GoddessColor.YELLOW, reads[StatName.GUTS]?.color)
            assertEquals(FragmentStat.SPEED, reads[StatName.GUTS]?.stat)
            assertEquals(false, reads[StatName.GUTS]?.isDouble)

            assertEquals(GoddessColor.RED, reads[StatName.WIT]?.color)
            assertEquals(FragmentStat.SPEED, reads[StatName.WIT]?.stat)
            assertEquals(false, reads[StatName.WIT]?.isDouble)
        }

        @Test
        fun `detects x2 markers on both unselected and selected training facilities without false positives on Guts`() {
            val witX2 = loadFixture("grandmasters", "training_wit_x2")
            val witReads = readGrandmastersTrainingFragments(sampler(witX2), witX2.width, witX2.height, selectedIndex = 0)
            assertEquals(false, witReads[StatName.STAMINA]?.isDouble)
            assertEquals(false, witReads[StatName.POWER]?.isDouble)
            assertEquals(false, witReads[StatName.GUTS]?.isDouble)
            assertEquals(true, witReads[StatName.WIT]?.isDouble)
            assertEquals(GoddessColor.RED, witReads[StatName.WIT]?.color)
            assertEquals(FragmentStat.SKILL_POINTS, witReads[StatName.WIT]?.stat)

            val summerX2 = loadFixture("grandmasters", "training_summer_x2")
            val summerReads = readGrandmastersTrainingFragments(sampler(summerX2), summerX2.width, summerX2.height, selectedIndex = 0)
            assertEquals(true, summerReads[StatName.SPEED]?.isDouble)
            assertEquals(GoddessColor.RED, summerReads[StatName.SPEED]?.color)
            assertEquals(false, summerReads[StatName.STAMINA]?.isDouble)
            assertEquals(GoddessColor.BLUE, summerReads[StatName.STAMINA]?.color)
            assertEquals(FragmentStat.WIT, summerReads[StatName.STAMINA]?.stat)
            assertEquals(false, summerReads[StatName.GUTS]?.isDouble)
            assertEquals(true, summerReads[StatName.WIT]?.isDouble)
            assertEquals(GoddessColor.RED, summerReads[StatName.WIT]?.color)
        }

        @Test
        fun `fails safe with null fragment reads on an unreadable non-training frame`() {
            val blank = SparkPixelSampler { _, _ -> 0xFF000000.toInt() }
            val reads = readGrandmastersTrainingFragments(blank, 1080, 1920)
            assertTrue(reads.values.all { it == null })
        }
    }

    @Nested
    @DisplayName("Wisdom Ready pill, Wisdom Acquired dialog, Insight Tree, and Absorb Confirm")
    inner class WisdomDialogs {
        @Test
        fun `detects Wisdom Ready pink pill on normal main and race-day main without false positives`() {
            val readyMain = loadFixture("grandmasters", "main_wisdom_ready_8slots")
            assertTrue(grandmastersWisdomReadyOnMain(sampler(readyMain), readyMain.width, readyMain.height))
            assertFalse(grandmastersWisdomReadyOnRaceDay(sampler(readyMain), readyMain.width, readyMain.height))

            val readyRace = loadFixture("grandmasters", "main_raceday_wisdom_ready")
            assertTrue(grandmastersWisdomReadyOnRaceDay(sampler(readyRace), readyRace.width, readyRace.height))
            assertFalse(grandmastersWisdomReadyOnMain(sampler(readyRace), readyRace.width, readyRace.height))

            val readyFinale = loadFixture("grandmasters", "main_gm_finale_race_day")
            assertTrue(grandmastersWisdomReadyOnRaceDay(sampler(readyFinale), readyFinale.width, readyFinale.height))

            val notReady = loadFixture("grandmasters", "main_turn_predebut")
            assertFalse(grandmastersWisdomReadyOnMain(sampler(notReady), notReady.width, notReady.height))
            assertFalse(grandmastersWisdomReadyOnRaceDay(sampler(notReady), notReady.width, notReady.height))
        }

        @Test
        fun `detects Wisdom Ready pink pill on summer camp main frames and routes tap to camp Tree`() {
            fun bottomCropSampler(img: FixturePng): SparkPixelSampler =
                SparkPixelSampler { x, y ->
                    val cy = y - 1560
                    if (cy in 0 until img.height && x in 0 until img.width) img.getRGB(x, cy) else 0xFF000000.toInt()
                }

            fun scaled720BottomCrop(img: FixturePng): SparkPixelSampler =
                SparkPixelSampler { x, y ->
                    val sx = (x * 1080L / 720L).toInt().coerceIn(0, 1079)
                    val sy = (y * 1920L / 1280L).toInt().coerceIn(0, 1919)
                    val cy = sy - 1560
                    if (cy in 0 until img.height && sx in 0 until img.width) img.getRGB(sx, cy) else 0xFF000000.toInt()
                }

            val campReady1 = loadFixture("grandmasters", "main_camp_wisdom_ready_1_bottom")
            val campReady2 = loadFixture("grandmasters", "main_camp_wisdom_ready_2_bottom")
            val campNotReady = loadFixture("grandmasters", "main_camp_not_ready_bottom")
            val normalReady = loadFixture("grandmasters", "main_wisdom_ready_8slots")
            val raceReady = loadFixture("grandmasters", "main_raceday_wisdom_ready")

            assertTrue(grandmastersWisdomReadyOnMain(bottomCropSampler(campReady1), 1080, 1920))
            assertTrue(grandmastersWisdomReadyOnMain(bottomCropSampler(campReady2), 1080, 1920))
            assertFalse(grandmastersWisdomReadyOnMain(bottomCropSampler(campNotReady), 1080, 1920))
            assertFalse(grandmastersWisdomReadyOnRaceDay(bottomCropSampler(campReady1), 1080, 1920))

            assertEquals(GrandmastersMainTreeLayout.CAMP, grandmastersWisdomReadyLayoutOnMain(bottomCropSampler(campReady1), 1080, 1920))
            assertEquals(GrandmastersMainTreeLayout.CAMP, grandmastersWisdomReadyLayoutOnMain(bottomCropSampler(campReady2), 1080, 1920))
            assertEquals(GrandmastersMainTreeLayout.CAMP, grandmastersWisdomReadyLayoutOnMain(scaled720BottomCrop(campReady1), 720, 1280))
            assertEquals(GrandmastersMainTreeLayout.NORMAL, grandmastersWisdomReadyLayoutOnMain(sampler(normalReady), normalReady.width, normalReady.height))
            assertNull(grandmastersWisdomReadyLayoutOnMain(bottomCropSampler(campNotReady), 1080, 1920))
            assertNull(grandmastersWisdomReadyLayoutOnMain(sampler(raceReady), raceReady.width, raceReady.height))

            assertEquals(GrandmastersGeometry.TREE_BUTTON_CAMP_X, GrandmastersMainTreeLayout.CAMP.buttonX)
            assertEquals(GrandmastersGeometry.TREE_BUTTON_CAMP_Y, GrandmastersMainTreeLayout.CAMP.buttonY)
            assertEquals(GrandmastersGeometry.TREE_BUTTON_NORMAL_X, GrandmastersMainTreeLayout.NORMAL.buttonX)
            assertEquals(GrandmastersGeometry.TREE_BUTTON_NORMAL_Y, GrandmastersMainTreeLayout.NORMAL.buttonY)

            // Camp turns follow the normal absorb policy: Blue/Yellow absorb when training, Red absorbs outside hold window.
            val campBlue =
                GrandmastersAbsorbPolicy.decide(
                    GrandmastersAbsorbInput(
                        readyColor = GoddessColor.BLUE,
                        slotsFilled = 8,
                        day = 63,
                        energyPercent = 65,
                    ),
                )
            assertEquals(GrandmastersAbsorbDecision.ABSORB, campBlue.decision)
            val campRed =
                GrandmastersAbsorbPolicy.decide(
                    GrandmastersAbsorbInput(
                        readyColor = GoddessColor.RED,
                        slotsFilled = 8,
                        day = 63,
                        energyPercent = 37,
                    ),
                )
            assertEquals(GrandmastersAbsorbDecision.ABSORB, campRed.decision)
            assertEquals("red_absorb_outside_hold_window", campRed.rule)

            // Shape-aware negative controls: scattered pink outfit pixels or a narrow vertical pink stripe with >1500
            // hits in the camp box must return null without a solid >= 130 px horizontal pill band.
            val scatteredPinkOutfit =
                SparkPixelSampler { x, y ->
                    val inCampBand = x in 420..660 && y in 1590..1640
                    if (inCampBand && ((x / 2) % 3 != 0)) 0xFFE6308A.toInt() else 0xFFFFFFFF.toInt()
                }
            assertNull(
                grandmastersWisdomReadyLayoutOnMain(scatteredPinkOutfit, 1080, 1920),
                "scattered pink pixels without a solid horizontal pill run must not trigger Wisdom Ready",
            )
            val verticalPinkStripe =
                SparkPixelSampler { x, y ->
                    if (x in 460..540 && y in 1590..1640) 0xFFE6308A.toInt() else 0xFFFFFFFF.toInt()
                }
            assertNull(
                grandmastersWisdomReadyLayoutOnMain(verticalPinkStripe, 1080, 1920),
                "an 80 px vertical pink patch must not match the 130+ px Wisdom Ready pill",
            )
            // Wide solid pink character outfit spanning the entire normal and camp pill band (has >= 130 px solid
            // magenta rows across the full height, but zero white-on-pink "Wisdom Ready" letter strokes) must return null.
            val wideSolidPinkOutfit =
                SparkPixelSampler { x, y ->
                    if (x in 420..785 && y in 1590..1640) 0xFFFF3275.toInt() else 0xFF222222.toInt()
                }
            assertNull(
                grandmastersWisdomReadyLayoutOnMain(wideSolidPinkOutfit, 1080, 1920),
                "wide solid pink outfit without white pill text must return null",
            )
            assertFalse(
                grandmastersWisdomReadyOnRaceDay(
                    SparkPixelSampler { x, y ->
                        if (x in 780..1005 && y in 1522..1570) 0xFFFF3275.toInt() else 0xFF222222.toInt()
                    },
                    1080,
                    1920,
                ),
                "wide solid pink outfit in the race-day Tree box must return false",
            )
            // Pink outfit with a single broad white trim stripe (2 transitions per row, not >= 10 letter strokes) must also return null.
            val pinkOutfitWithWhiteStripe =
                SparkPixelSampler { x, y ->
                    when {
                        x in 640..690 && y in 1608..1626 -> 0xFFFFFFFF.toInt()
                        x in 545..785 && y in 1590..1640 -> 0xFFFF3275.toInt()
                        else -> 0xFF222222.toInt()
                    }
                }
            assertNull(
                grandmastersWisdomReadyLayoutOnMain(pinkOutfitWithWhiteStripe, 1080, 1920),
                "pink outfit with a single white stripe must not fool the letter-stroke interior check",
            )
            // Overlap dominance margin: when both boxes satisfy shape+mass, CAMP wins only at >= 1.5x NORMAL hits.
            assertEquals(
                GrandmastersMainTreeLayout.NORMAL,
                com.steve1316.uma_android_automation.utils.resolveWisdomReadyMainLayout(
                    normalHits = 1200,
                    normalSolidRows = 6,
                    campHits = 1400,
                    campSolidRows = 6,
                    minHits = 1000,
                ),
            )
            assertEquals(
                GrandmastersMainTreeLayout.CAMP,
                com.steve1316.uma_android_automation.utils.resolveWisdomReadyMainLayout(
                    normalHits = 1000,
                    normalSolidRows = 6,
                    campHits = 1500,
                    campSolidRows = 6,
                    minHits = 1000,
                ),
            )

            // Literal tap coordinates and both peek/absorb call sites in Grandmasters.onMainScreenEntry.
            assertEquals(540 to 1715, com.steve1316.uma_android_automation.bot.campaigns.mainTreeTapPoint(GrandmastersMainTreeLayout.CAMP))
            assertEquals(663 to 1720, com.steve1316.uma_android_automation.bot.campaigns.mainTreeTapPoint(GrandmastersMainTreeLayout.NORMAL))
            val gmSrc = repoFile("android/app/src/main/java/com/steve1316/uma_android_automation/bot/campaigns/Grandmasters.kt").readText().replace("\r\n", "\n")
            val onMainBody = gmSrc.substringAfter("override fun onMainScreenEntry() {").substringBefore("override fun handleRaceEvents(")
            assertTrue(onMainBody.contains("grandmastersWisdomReadyLayoutOnMain(sampler, bitmap.width, bitmap.height)"))
            assertTrue(onMainBody.contains("val (treeTapX, treeTapY) = mainTreeTapPoint(treeLayout)"))
            assertEquals(2, Regex(Regex.escape("tapMapped(treeTapX, treeTapY, ScreenBand.BOTTOM, bitmap.width, bitmap.height)")).findAll(onMainBody).count())
            assertFalse(onMainBody.contains("TREE_BUTTON_NORMAL_X"), "onMainScreenEntry must never hardcode TREE_BUTTON_NORMAL_X")
        }

        @Test
        fun `detects Wisdom Acquired dialog and reads Blue, Red, and Yellow goddess colors with zero collision on Quit dialog`() {
            val blue = loadFixture("grandmasters", "wisdom_acquired_blue")
            assertTrue(grandmastersWisdomAcquiredDialogPresent(sampler(blue), blue.width, blue.height))
            assertEquals(GoddessColor.BLUE, readGrandmastersWisdomAcquiredColor(sampler(blue), blue.width, blue.height))

            val red = loadFixture("grandmasters", "wisdom_acquired_red")
            assertTrue(grandmastersWisdomAcquiredDialogPresent(sampler(red), red.width, red.height))
            assertEquals(GoddessColor.RED, readGrandmastersWisdomAcquiredColor(sampler(red), red.width, red.height))

            val yellow = loadFixture("grandmasters", "wisdom_acquired_yellow")
            assertTrue(grandmastersWisdomAcquiredDialogPresent(sampler(yellow), yellow.width, yellow.height))
            assertEquals(GoddessColor.YELLOW, readGrandmastersWisdomAcquiredColor(sampler(yellow), yellow.width, yellow.height))

            val quit = loadFixture("postcareer", "quit_game_dialog")
            assertFalse(grandmastersWisdomAcquiredDialogPresent(sampler(quit), quit.width, quit.height))
        }

        @Test
        fun `distinguishes Learnable vs Active Insight Tree and reads all three Wisdom colors plus Absorb Confirm`() {
            val blueTree = loadFixture("grandmasters", "insight_tree_blue_learnable")
            assertTrue(grandmastersInsightTreePresent(sampler(blueTree), blueTree.width, blueTree.height))
            assertTrue(grandmastersInsightTreeLearnable(sampler(blueTree), blueTree.width, blueTree.height))
            assertEquals(GoddessColor.BLUE, readGrandmastersInsightTreeWisdomColor(sampler(blueTree), blueTree.width, blueTree.height))

            val redTree = loadFixture("grandmasters", "insight_tree_red_learnable")
            assertTrue(grandmastersInsightTreeLearnable(sampler(redTree), redTree.width, redTree.height))
            assertEquals(GoddessColor.RED, readGrandmastersInsightTreeWisdomColor(sampler(redTree), redTree.width, redTree.height))

            val yellowTree = loadFixture("grandmasters", "insight_tree_yellow_learnable")
            assertTrue(grandmastersInsightTreeLearnable(sampler(yellowTree), yellowTree.width, yellowTree.height))
            assertEquals(GoddessColor.YELLOW, readGrandmastersInsightTreeWisdomColor(sampler(yellowTree), yellowTree.width, yellowTree.height))

            val activeTree = loadFixture("grandmasters", "insight_tree_blue_active")
            assertTrue(grandmastersInsightTreePresent(sampler(activeTree), activeTree.width, activeTree.height))
            assertFalse(grandmastersInsightTreeLearnable(sampler(activeTree), activeTree.width, activeTree.height))

            val confirm = loadFixture("grandmasters", "absorb_confirm_blue")
            assertTrue(grandmastersAbsorbConfirmPresent(sampler(confirm), confirm.width, confirm.height))
            assertFalse(grandmastersAbsorbConfirmPresent(sampler(blueTree), blueTree.width, blueTree.height))
        }

        @Test
        fun `GM finale race day frame never receives a blind Insight Tree Close tap when Tree did not open`() {
            val finaleMain = loadFixture("grandmasters", "main_gm_finale_race_day")
            val finaleSampler = sampler(finaleMain)
            assertNull(readGrandmastersInsightTreeWisdomColor(finaleSampler, finaleMain.width, finaleMain.height))
            var closeTaps = 0
            assertFalse(
                closeInsightTreeIfOpen(finaleSampler, finaleMain.width, finaleMain.height) { closeTaps++ },
                "Must not tap Close on GM finale race day main screen when Insight Tree is not open",
            )
            assertEquals(0, closeTaps)

            val blueTree = loadFixture("grandmasters", "insight_tree_blue_learnable")
            assertTrue(closeInsightTreeIfOpen(sampler(blueTree), blueTree.width, blueTree.height) { closeTaps++ })
            assertEquals(1, closeTaps)

            // Pin that Grandmasters.maybeAbsorbWisdomOnRaceDay uses closeInsightTreeIfOpen rather than an unguarded closeInsightTree.
            var dir: java.io.File? = java.io.File(System.getProperty("user.dir") ?: ".").absoluteFile
            var gmFile: java.io.File? = null
            repeat(8) {
                val c = java.io.File(dir, "android/app/src/main/java/com/steve1316/uma_android_automation/bot/campaigns/Grandmasters.kt")
                if (c.isFile && gmFile == null) gmFile = c
                dir = dir?.parentFile
            }
            val raceDayFn = requireNotNull(gmFile).readText().substringAfter("private fun maybeAbsorbWisdomOnRaceDay(").substringBefore("private fun absorbFromOpenInsightTree(")
            assertTrue(raceDayFn.contains("closeInsightTreeIfOpen("), "maybeAbsorbWisdomOnRaceDay must guard Tree Close with closeInsightTreeIfOpen")
        }

        @Test
        fun `Insight Tree and Absorb Confirm probes match only their own screens across all fixtures`() {
            val treePositiveFixtures =
                setOf(
                    "insight_tree_blue_learnable.png",
                    "insight_tree_red_learnable.png",
                    "insight_tree_yellow_learnable.png",
                    "insight_tree_blue_active.png",
                )
            val confirmPositiveFixtures = setOf("absorb_confirm_blue.png")
            val fixtureDir = java.io.File(requireNotNull(javaClass.getResource("/fixtures/grandmasters")).toURI())
            val fixturePngs = fixtureDir.listFiles { f -> f.isFile && f.extension == "png" }?.sortedBy { it.name }.orEmpty()
            assertTrue(fixturePngs.size >= 34, "Expected committed grandmasters fixtures, found ${fixturePngs.size}")
            for (file in fixturePngs) {
                val png = file.inputStream().use { FixturePng.read(it) }
                val s = sampler(png)
                assertEquals(
                    file.name in treePositiveFixtures,
                    grandmastersInsightTreePresent(s, png.width, png.height),
                    "Insight Tree probe mismatch on fixture ${file.name}",
                )
                assertEquals(
                    file.name in confirmPositiveFixtures,
                    grandmastersAbsorbConfirmPresent(s, png.width, png.height),
                    "Absorb Confirm probe mismatch on fixture ${file.name}",
                )
            }
        }
    }

    @Nested
    @DisplayName("plain MVP absorb policy")
    inner class AbsorbPolicy {
        @Test
        fun `absorbs Blue and Yellow when ready on a training turn, and holds when resting or on race day`() {
            for (color in listOf(GoddessColor.BLUE, GoddessColor.YELLOW)) {
                val absorb =
                    GrandmastersAbsorbPolicy.decide(
                        GrandmastersAbsorbInput(
                            readyColor = color,
                            slotsFilled = 8,
                            day = 15,
                            energyPercent = 70,
                        ),
                    )
                assertEquals(GrandmastersAbsorbDecision.ABSORB, absorb.decision, "$color on training turn")
                assertTrue(absorb.logLine.contains("[GRANDMASTERS]"), absorb.logLine)

                val holdRest =
                    GrandmastersAbsorbPolicy.decide(
                        GrandmastersAbsorbInput(
                            readyColor = color,
                            slotsFilled = 8,
                            day = 15,
                            energyPercent = 20,
                            isRestingOrInfirmaryTurn = true,
                        ),
                    )
                assertEquals(GrandmastersAbsorbDecision.HOLD, holdRest.decision, "$color when resting")

                val holdRace =
                    GrandmastersAbsorbPolicy.decide(
                        GrandmastersAbsorbInput(
                            readyColor = color,
                            slotsFilled = 8,
                            day = 24,
                            energyPercent = 70,
                            isRaceDayMain = true,
                        ),
                    )
                assertEquals(GrandmastersAbsorbDecision.HOLD, holdRace.decision, "$color on race day")
            }
        }

        @Test
        fun `holds Red near GR, WBC, SWBC, and GM finale and absorbs Red on race-day main screen`() {
            for (day in listOf(21, 45, 70, 76)) {
                val hold =
                    GrandmastersAbsorbPolicy.decide(
                        GrandmastersAbsorbInput(
                            readyColor = GoddessColor.RED,
                            slotsFilled = 8,
                            day = day,
                            energyPercent = 65,
                        ),
                    )
                assertEquals(GrandmastersAbsorbDecision.HOLD, hold.decision, "Red hold on turn $day")
            }

            val absorbRace =
                GrandmastersAbsorbPolicy.decide(
                    GrandmastersAbsorbInput(
                        readyColor = GoddessColor.RED,
                        slotsFilled = 8,
                        day = 48,
                        energyPercent = 65,
                        isRaceDayMain = true,
                    ),
                )
            assertEquals(GrandmastersAbsorbDecision.ABSORB, absorbRace.decision)
            assertTrue(absorbRace.logLine.contains("[GRANDMASTERS]"))

            val absorbFinale =
                GrandmastersAbsorbPolicy.decide(
                    GrandmastersAbsorbInput(
                        readyColor = GoddessColor.RED,
                        slotsFilled = 8,
                        day = 78,
                        energyPercent = 80,
                        isRaceDayMain = true,
                        isGmFinaleRaceDay = true,
                    ),
                )
            assertEquals(GrandmastersAbsorbDecision.ABSORB, absorbFinale.decision)

            val absorbOutside =
                GrandmastersAbsorbPolicy.decide(
                    GrandmastersAbsorbInput(
                        readyColor = GoddessColor.RED,
                        slotsFilled = 8,
                        day = 30,
                        energyPercent = 55,
                    ),
                )
            assertEquals(GrandmastersAbsorbDecision.ABSORB, absorbOutside.decision)
        }

        @Test
        fun `holds safely when ready Wisdom color is unreadable`() {
            val verdict =
                GrandmastersAbsorbPolicy.decide(
                    GrandmastersAbsorbInput(
                        readyColor = null,
                        slotsFilled = 8,
                        day = 30,
                        energyPercent = 80,
                    ),
                )
            assertEquals(GrandmastersAbsorbDecision.HOLD, verdict.decision)
            assertTrue(verdict.logLine.contains("[GRANDMASTERS]"))
        }

        @Test
        fun `absorbs Red on Late Dec scenario-race turns even without a goal race that turn`() {
            for (day in listOf(24, 48, 72)) {
                val verdict =
                    GrandmastersAbsorbPolicy.decide(
                        GrandmastersAbsorbInput(
                            readyColor = GoddessColor.RED,
                            slotsFilled = 8,
                            day = day,
                            energyPercent = 65,
                            isRaceDayMain = false,
                        ),
                    )
                assertEquals(GrandmastersAbsorbDecision.ABSORB, verdict.decision, "Red must absorb on turn $day before standalone special race")
            }
        }
    }

    @Nested
    @DisplayName("720x1280 scaled resolution parity")
    inner class ScaledResolution {
        private fun scaled720(png: FixturePng): SparkPixelSampler =
            SparkPixelSampler { x, y ->
                val sx = (x * png.width / 720).coerceIn(0, png.width - 1)
                val sy = (y * png.height / 1280).coerceIn(0, png.height - 1)
                png.getRGB(sx, sy)
            }

        @Test
        fun `fragment slots, training badges, Wisdom Ready, Wisdom Acquired, and Insight Tree work at 720x1280`() {
            val readyMain = loadFixture("grandmasters", "main_wisdom_ready_8slots")
            val slots720 = readGrandmastersFragmentSlots(scaled720(readyMain), 720, 1280)
            assertEquals(GoddessColor.BLUE, predictWisdomColor(slots720), "720p slots: $slots720")
            assertTrue(grandmastersWisdomReadyOnMain(scaled720(readyMain), 720, 1280))

            val readyRace = loadFixture("grandmasters", "main_raceday_wisdom_ready")
            assertTrue(grandmastersWisdomReadyOnRaceDay(scaled720(readyRace), 720, 1280))

            val acquiredRed = loadFixture("grandmasters", "wisdom_acquired_red")
            assertTrue(grandmastersWisdomAcquiredDialogPresent(scaled720(acquiredRed), 720, 1280))
            assertEquals(GoddessColor.RED, readGrandmastersWisdomAcquiredColor(scaled720(acquiredRed), 720, 1280))

            val yellowTree = loadFixture("grandmasters", "insight_tree_yellow_learnable")
            assertEquals(GoddessColor.YELLOW, readGrandmastersInsightTreeWisdomColor(scaled720(yellowTree), 720, 1280))

            val training = loadFixture("grandmasters", "training_all_three_colors")
            val reads720 = readGrandmastersTrainingFragments(scaled720(training), 720, 1280, selectedIndex = 2)
            assertEquals(GoddessColor.BLUE, reads720[StatName.SPEED]?.color)
            assertEquals(GoddessColor.RED, reads720[StatName.STAMINA]?.color)
            assertEquals(GoddessColor.BLUE, reads720[StatName.POWER]?.color)
            assertEquals(GoddessColor.YELLOW, reads720[StatName.GUTS]?.color)
            assertEquals(GoddessColor.RED, reads720[StatName.WIT]?.color)
        }
    }

    @Nested
    @DisplayName("Progenitors and Guides fragment steering")
    inner class ProgenitorsFragmentSteering {
        private val eventTitle = "A Change of Pace with the Goddesses\nRandomly after training (repeatable)"
        private val shippedRewards =
            listOf(
                "Skill points +4 / +9\nGain a red fragment\n(random) Get Pure Passion: Progenitors and Guides status\nProgenitors and Guides bond +5",
                "Speed +4\n(random) Skill points +4\nGain a blue fragment\n(random) Get Pure Passion: Progenitors and Guides status\nProgenitors and Guides bond +5",
                "Stamina +4\n(random) Skill points +4\nGain a yellow fragment\n(random) Get Pure Passion: Progenitors and Guides status\nProgenitors and Guides bond +5",
            )
        // Under typical Speed-prioritized stat weights, Blue (Speed +4 -> ~104) beats Yellow (Stamina +4 -> ~14) and Red (Skill points +4/+9 -> ~13).
        private val typicalStatWeights = listOf(13, 104, 14)

        @Test
        fun `4 slots filled with slot 1 red on turn 69 (3 before 72) picks the red option instead of stat-weighted blue`() {
            val fourSlotsRedLead =
                listOf(
                    GoddessColor.RED,
                    GoddessColor.BLUE,
                    GoddessColor.YELLOW,
                    GoddessColor.BLUE,
                    null,
                    null,
                    null,
                    null,
                )
            // Without tree steering, stat weights pick option 1 (Blue).
            assertEquals(1, typicalStatWeights.indexOf(typicalStatWeights.max()))
            assertEquals(
                0,
                com.steve1316.uma_android_automation.utils.selectProgenitorsFragmentEventOption(
                    eventTitle = eventTitle,
                    eventRewards = shippedRewards,
                    selectionWeights = typicalStatWeights,
                    slots = fourSlotsRedLead,
                    day = 69,
                ),
                "4 slots filled with slot 1 red on turn 69 must pick the red option (index 0)",
            )
        }

        @Test
        fun `steers slots 1, 5, and live 6-8 counts inside and outside pre-48 and pre-72 windows while leaving slots 2-4 and clinched trees to stat weights`() {
            // Slot 1 (0 filled): picks Red inside pre-48 (turn 45) and pre-72 (turn 68) windows, keeps stat weighting outside (turn 30).
            val emptyTree = List<GoddessColor?>(8) { null }
            assertEquals(0, com.steve1316.uma_android_automation.utils.selectProgenitorsFragmentEventOption(eventTitle, shippedRewards, typicalStatWeights, emptyTree, day = 45))
            assertEquals(0, com.steve1316.uma_android_automation.utils.selectProgenitorsFragmentEventOption(eventTitle, shippedRewards, typicalStatWeights, emptyTree, day = 68))
            assertNull(com.steve1316.uma_android_automation.utils.selectProgenitorsFragmentEventOption(eventTitle, shippedRewards, typicalStatWeights, emptyTree, day = 30))

            // Slots 2-4 (1..3 filled): always return null so normal stat weighting decides.
            for (filled in 1..3) {
                val partial = List(8) { idx -> if (idx < filled) GoddessColor.RED else null }
                assertNull(
                    com.steve1316.uma_android_automation.utils.selectProgenitorsFragmentEventOption(eventTitle, shippedRewards, typicalStatWeights, partial, day = 69),
                    "filled=$filled must keep stat weighting",
                )
            }

            // Slot 5 outside the red window locks slot 1's colour (Yellow -> index 2); inside the pre-48/pre-72 red window
            // slot 5 overrides a non-red slot 1 (Blue -> Red, index 0) to prepare for WBC/SWBC.
            val fourYellowFirst = listOf(GoddessColor.YELLOW, GoddessColor.BLUE, GoddessColor.RED, GoddessColor.BLUE, null, null, null, null)
            assertEquals(2, com.steve1316.uma_android_automation.utils.selectProgenitorsFragmentEventOption(eventTitle, shippedRewards, typicalStatWeights, fourYellowFirst, day = 30))
            val fourBlueFirst = listOf(GoddessColor.BLUE, GoddessColor.BLUE, GoddessColor.YELLOW, GoddessColor.BLUE, null, null, null, null)
            assertEquals(0, com.steve1316.uma_android_automation.utils.selectProgenitorsFragmentEventOption(eventTitle, shippedRewards, typicalStatWeights, fourBlueFirst, day = 45))
            assertEquals(0, com.steve1316.uma_android_automation.utils.selectProgenitorsFragmentEventOption(eventTitle, shippedRewards, typicalStatWeights, fourBlueFirst, day = 69))
            assertEquals(1, com.steve1316.uma_android_automation.utils.selectProgenitorsFragmentEventOption(eventTitle, shippedRewards, typicalStatWeights, fourBlueFirst, day = 30))

            // Wiring pin: TrainingEvent consults campaign.selectScenarioEventOptionOverride and Grandmasters routes it through selectProgenitorsFragmentEventOption.
            val trainingEventSrc = repoFile("android/app/src/main/java/com/steve1316/uma_android_automation/bot/TrainingEvent.kt").readText().replace("\r\n", "\n")
            assertTrue(trainingEventSrc.contains("campaign.selectScenarioEventOptionOverride(eventTitle, eventRewards, selectionWeight)"))
            val gmSrc = repoFile("android/app/src/main/java/com/steve1316/uma_android_automation/bot/campaigns/Grandmasters.kt").readText().replace("\r\n", "\n")
            assertTrue(gmSrc.contains("override fun selectScenarioEventOptionOverride(") && gmSrc.contains("selectProgenitorsFragmentEventOption(eventTitle, eventRewards, selectionWeights, carriedFragmentSlots, day)"))

            // Slots 6-8 when slot 1 == slot 5 (already locked) or when one colour already clinched majority -> null (stat weighting).
            val lockedRed = listOf(GoddessColor.RED, GoddessColor.BLUE, GoddessColor.YELLOW, GoddessColor.BLUE, GoddessColor.RED, null, null, null)
            assertNull(com.steve1316.uma_android_automation.utils.selectProgenitorsFragmentEventOption(eventTitle, shippedRewards, typicalStatWeights, lockedRed, day = 70))
            val clinchedAtSlot8 = listOf(GoddessColor.BLUE, GoddessColor.BLUE, GoddessColor.BLUE, GoddessColor.BLUE, GoddessColor.YELLOW, GoddessColor.YELLOW, GoddessColor.RED, null)
            assertNull(com.steve1316.uma_android_automation.utils.selectProgenitorsFragmentEventOption(eventTitle, shippedRewards, typicalStatWeights, clinchedAtSlot8, day = 30))

            // Live slot 7 count (slot 1 RED = 1, slot 5 YELLOW = 2, 2 empty slots left):
            // inside pre-72 window picks RED (0); outside window picks leading YELLOW (2).
            val liveSix = listOf(GoddessColor.RED, GoddessColor.BLUE, GoddessColor.BLUE, GoddessColor.BLUE, GoddessColor.YELLOW, GoddessColor.YELLOW, null, null)
            assertEquals(0, com.steve1316.uma_android_automation.utils.selectProgenitorsFragmentEventOption(eventTitle, shippedRewards, typicalStatWeights, liveSix, day = 70))
            assertEquals(2, com.steve1316.uma_android_automation.utils.selectProgenitorsFragmentEventOption(eventTitle, shippedRewards, typicalStatWeights, liveSix, day = 30))

            // Post-training projection: 3 slots filled on main screen + 1 single training fragment advances carried slots to 4 filled (slot 5 next),
            // and x2 training badge advances 2 slots.
            val threeOnMain = listOf(GoddessColor.RED, GoddessColor.YELLOW, GoddessColor.YELLOW, null, null, null, null, null)
            val afterSingleTrain =
                com.steve1316.uma_android_automation.utils.projectSlotsAfterTraining(
                    threeOnMain,
                    com.steve1316.uma_android_automation.utils.FragmentRead(GoddessColor.BLUE, FragmentStat.SPEED, isDouble = false),
                )
            assertEquals(4, afterSingleTrain.count { it != null })
            assertEquals(0, com.steve1316.uma_android_automation.utils.selectProgenitorsFragmentEventOption(eventTitle, shippedRewards, typicalStatWeights, afterSingleTrain, day = 69))

            val afterDoubleTrain =
                com.steve1316.uma_android_automation.utils.projectSlotsAfterTraining(
                    threeOnMain,
                    com.steve1316.uma_android_automation.utils.FragmentRead(GoddessColor.BLUE, FragmentStat.SPEED, isDouble = true),
                )
            assertEquals(5, afterDoubleTrain.count { it != null })

            // Non-Progenitors events are untouched.
            assertNull(
                com.steve1316.uma_android_automation.utils.selectProgenitorsFragmentEventOption(
                    "The Goddesses Rest\nAfter first training",
                    listOf("Energy +7\nAll stats +2"),
                    listOf(100),
                    fourSlotsRedLeadOr(fourYellowFirst),
                    day = 69,
                ),
            )
        }

        @Test
        fun `absorbing Divine Wisdom keeps all eight fragment slots filled until the end of the absorb turn`() {
            val unsafeClass = Class.forName("sun.misc.Unsafe")
            val theUnsafe = unsafeClass.getDeclaredField("theUnsafe").apply { isAccessible = true }.get(null)
            val gm =
                unsafeClass.getMethod("allocateInstance", Class::class.java)
                    .invoke(theUnsafe, com.steve1316.uma_android_automation.bot.campaigns.Grandmasters::class.java)
                    as com.steve1316.uma_android_automation.bot.campaigns.Grandmasters
            val fullSlots =
                listOf(
                    GoddessColor.BLUE,
                    GoddessColor.YELLOW,
                    GoddessColor.YELLOW,
                    GoddessColor.RED,
                    GoddessColor.BLUE,
                    GoddessColor.RED,
                    GoddessColor.YELLOW,
                    GoddessColor.RED,
                )
            val slotsField = com.steve1316.uma_android_automation.bot.campaigns.Grandmasters::class.java.getDeclaredField("carriedFragmentSlots").apply { isAccessible = true }
            val slotStatesField = com.steve1316.uma_android_automation.bot.campaigns.Grandmasters::class.java.getDeclaredField("carriedFragmentSlotStates").apply { isAccessible = true }
            val observedField = com.steve1316.uma_android_automation.bot.campaigns.Grandmasters::class.java.getDeclaredField("carriedFragmentSlotsObserved").apply { isAccessible = true }
            val heldDayField = com.steve1316.uma_android_automation.bot.campaigns.Grandmasters::class.java.getDeclaredField("lastWisdomHeldDay").apply { isAccessible = true }
            val colorField = com.steve1316.uma_android_automation.bot.campaigns.Grandmasters::class.java.getDeclaredField("lastAcquiredWisdomColor").apply { isAccessible = true }
            val badgesField = com.steve1316.uma_android_automation.bot.campaigns.Grandmasters::class.java.getDeclaredField("turnTrainingFragments").apply { isAccessible = true }
            slotsField.set(gm, fullSlots)
            slotStatesField.set(gm, fullSlots.map { com.steve1316.uma_android_automation.utils.FragmentSlotState.fromGoddessColorOrEmpty(it) })
            observedField.setBoolean(gm, true)
            heldDayField.setInt(gm, 45)
            colorField.set(gm, GoddessColor.RED)
            badgesField.set(gm, mapOf(StatName.SPEED to com.steve1316.uma_android_automation.utils.FragmentRead(GoddessColor.RED, FragmentStat.SPEED, isDouble = true)))

            gm.onWisdomAbsorbed()

            assertEquals(-1, heldDayField.getInt(gm))
            assertNull(colorField.get(gm))
            @Suppress("UNCHECKED_CAST")
            val afterSlots = slotsField.get(gm) as List<GoddessColor?>
            assertEquals(fullSlots, afterSlots, "absorbing Divine Wisdom must keep all 8 slots filled for the rest of the absorb turn")
            assertEquals(0, gm.grandmastersFragmentContext()?.freeSlots, "absorb turn must still report 0 free fragment slots")
            assertNull(
                com.steve1316.uma_android_automation.utils.selectProgenitorsFragmentEventOption(
                    eventTitle,
                    shippedRewards,
                    typicalStatWeights,
                    afterSlots,
                    day = 45,
                ),
                "a still-full 8/8 tree on the absorb turn must not steer Progenitors as an empty slot-1 tree",
            )

            val gmSrc = repoFile("android/app/src/main/java/com/steve1316/uma_android_automation/bot/campaigns/Grandmasters.kt").readText().replace("\r\n", "\n")
            val absorbBody = gmSrc.substringAfter("private fun absorbFromOpenInsightTree(): Boolean {").substringBefore("internal fun onWisdomAbsorbed()")
            assertTrue(absorbBody.contains("onWisdomAbsorbed()"))
            assertFalse(
                absorbBody.contains("carriedFragmentSlots = List(8) { null }"),
                "absorbing Divine Wisdom does not clear the 8-slot tree until the turn ends",
            )
        }

        @Test
        fun `Wisdom Ready veto blocks training fragment projection and Progenitors steering on a contradictory sidebar`() {
            val unsafeClass = Class.forName("sun.misc.Unsafe")
            val theUnsafe = unsafeClass.getDeclaredField("theUnsafe").apply { isAccessible = true }.get(null)
            val gmClass = com.steve1316.uma_android_automation.bot.campaigns.Grandmasters::class.java
            val gm = unsafeClass.getMethod("allocateInstance", Class::class.java).invoke(theUnsafe, gmClass) as com.steve1316.uma_android_automation.bot.campaigns.Grandmasters

            val contradictorySlots =
                listOf(
                    GoddessColor.BLUE,
                    GoddessColor.YELLOW,
                    GoddessColor.RED,
                    null,
                    null,
                    null,
                    null,
                    null,
                )
            val slotsField = gmClass.getDeclaredField("carriedFragmentSlots").apply { isAccessible = true }
            val slotStatesField = gmClass.getDeclaredField("carriedFragmentSlotStates").apply { isAccessible = true }
            val observedField = gmClass.getDeclaredField("carriedFragmentSlotsObserved").apply { isAccessible = true }
            val heldField = gmClass.getDeclaredField("wisdomReadyHeldThisTurn").apply { isAccessible = true }
            val badgesField = gmClass.getDeclaredField("turnTrainingFragments").apply { isAccessible = true }
            val dateField = Campaign::class.java.getDeclaredField("date").apply { isAccessible = true }

            slotsField.set(gm, contradictorySlots)
            slotStatesField.set(gm, contradictorySlots.map { com.steve1316.uma_android_automation.utils.FragmentSlotState.fromGoddessColorOrEmpty(it) })
            observedField.setBoolean(gm, true)
            heldField.setBoolean(gm, true)
            badgesField.set(gm, mapOf(StatName.SPEED to com.steve1316.uma_android_automation.utils.FragmentRead(GoddessColor.BLUE, FragmentStat.SPEED, isDouble = false)))
            dateField.set(
                gm,
                com.steve1316.uma_android_automation.types.GameDate(45).apply {
                    dayObserved = true
                },
            )

            gm.onTrainingExecuted(StatName.SPEED)
            @Suppress("UNCHECKED_CAST")
            val afterTraining = slotsField.get(gm) as List<GoddessColor?>
            assertEquals(3, afterTraining.count { it != null }, "Wisdom Ready veto must block projecting a 4th fragment onto a contradictory sidebar")

            // Even with 4 coloured + 4 EMPTY (slot 5 next), Wisdom Ready must veto Progenitors steering.
            val fourSlots =
                listOf(
                    GoddessColor.BLUE,
                    GoddessColor.YELLOW,
                    GoddessColor.RED,
                    GoddessColor.BLUE,
                    null,
                    null,
                    null,
                    null,
                )
            slotsField.set(gm, fourSlots)
            slotStatesField.set(gm, fourSlots.map { com.steve1316.uma_android_automation.utils.FragmentSlotState.fromGoddessColorOrEmpty(it) })
            assertNull(
                gm.selectScenarioEventOptionOverride(eventTitle, shippedRewards, typicalStatWeights),
                "Wisdom Ready veto must disable Progenitors event steering on a contradictory sidebar",
            )
            // Control: when Wisdom Ready is NOT held, Progenitors steers slot 5 to Red (index 0) on day 45.
            heldField.setBoolean(gm, false)
            assertEquals(0, gm.selectScenarioEventOptionOverride(eventTitle, shippedRewards, typicalStatWeights))
        }

        @Test
        fun `absorb hold clears after a turn-advancing action even when date OCR fails or repeats, and stays armed on same-turn re-entry without observed day`() {
            val unsafeClass = Class.forName("sun.misc.Unsafe")
            val theUnsafe = unsafeClass.getDeclaredField("theUnsafe").apply { isAccessible = true }.get(null)
            val gmClass = com.steve1316.uma_android_automation.bot.campaigns.Grandmasters::class.java
            val gm = unsafeClass.getMethod("allocateInstance", Class::class.java).invoke(theUnsafe, gmClass) as com.steve1316.uma_android_automation.bot.campaigns.Grandmasters
            val dateField = Campaign::class.java.getDeclaredField("date").apply { isAccessible = true }
            val badgesField = gmClass.getDeclaredField("turnTrainingFragments").apply { isAccessible = true }

            val fullStates =
                listOf(
                    com.steve1316.uma_android_automation.utils.FragmentSlotState.BLUE,
                    com.steve1316.uma_android_automation.utils.FragmentSlotState.YELLOW,
                    com.steve1316.uma_android_automation.utils.FragmentSlotState.RED,
                    com.steve1316.uma_android_automation.utils.FragmentSlotState.BLUE,
                    com.steve1316.uma_android_automation.utils.FragmentSlotState.YELLOW,
                    com.steve1316.uma_android_automation.utils.FragmentSlotState.RED,
                    com.steve1316.uma_android_automation.utils.FragmentSlotState.BLUE,
                    com.steve1316.uma_android_automation.utils.FragmentSlotState.RED,
                )
            val fourStates =
                listOf(
                    com.steve1316.uma_android_automation.utils.FragmentSlotState.BLUE,
                    com.steve1316.uma_android_automation.utils.FragmentSlotState.YELLOW,
                    com.steve1316.uma_android_automation.utils.FragmentSlotState.RED,
                    com.steve1316.uma_android_automation.utils.FragmentSlotState.BLUE,
                    com.steve1316.uma_android_automation.utils.FragmentSlotState.EMPTY,
                    com.steve1316.uma_android_automation.utils.FragmentSlotState.EMPTY,
                    com.steve1316.uma_android_automation.utils.FragmentSlotState.EMPTY,
                    com.steve1316.uma_android_automation.utils.FragmentSlotState.EMPTY,
                )
            val oneBadge = mapOf(StatName.SPEED to com.steve1316.uma_android_automation.utils.FragmentRead(GoddessColor.BLUE, FragmentStat.SPEED, isDouble = false))

            // Case 1: Absorb on turn 45, re-enter main on the same turn before acting (veto stays active),
            // then train (turn advances) and enter turn 46 while updateDate() fails (date.day stays 45).
            dateField.set(
                gm,
                com.steve1316.uma_android_automation.types.GameDate(45).apply {
                    dayObserved = true
                    lastUpdateSucceeded = true
                    lastUpdateDayExact = true
                },
            )
            gm.applyMainScreenFragmentObservation(fullStates, wisdomReadyPillPresent = true)
            gm.onWisdomAbsorbed()
            gm.applyMainScreenFragmentObservation(fourStates, wisdomReadyPillPresent = false)
            assertTrue(gm.wisdomReadyHeldThisTurn, "same-turn re-entry after absorb must keep wisdomReadyHeldThisTurn armed")
            badgesField.set(gm, oneBadge)
            assertEquals(0, gm.grandmastersFragmentContext()?.freeSlots)

            // Training executes on turn 45 (still vetoed on turn 45, then clears same-turn absorb carry for turn 46).
            gm.onTrainingExecuted(StatName.SPEED)
            assertNull(gm.selectScenarioEventOptionOverride(eventTitle, shippedRewards, typicalStatWeights), "post-action event on absorb turn still sees full tree")

            // Next turn: updateDate() failed so date.day is still 45 (lastUpdateSucceeded = false).
            dateField.set(
                gm,
                com.steve1316.uma_android_automation.types.GameDate(45).apply {
                    dayObserved = true
                    lastUpdateSucceeded = false
                    lastUpdateDayExact = false
                },
            )
            gm.applyMainScreenFragmentObservation(fourStates, wisdomReadyPillPresent = false)
            assertFalse(gm.wisdomReadyHeldThisTurn, "next turn after training must clear absorb veto even when updateDate() fails and repeats day 45")
            badgesField.set(gm, oneBadge)
            assertEquals(4, gm.grandmastersFragmentContext()?.freeSlots)
            assertEquals(0, gm.selectScenarioEventOptionOverride(eventTitle, shippedRewards, typicalStatWeights))

            // Case 2: Repeated inexact GM Finale day 73 across two turns does not carry veto after turn advance.
            dateField.set(
                gm,
                com.steve1316.uma_android_automation.types.GameDate(73).apply {
                    dayObserved = true
                    lastUpdateSucceeded = true
                    lastUpdateDayExact = false
                },
            )
            gm.applyMainScreenFragmentObservation(fullStates, wisdomReadyPillPresent = true)
            gm.onWisdomAbsorbed()
            gm.onTrainingExecuted(StatName.SPEED)
            gm.applyMainScreenFragmentObservation(fourStates, wisdomReadyPillPresent = false)
            assertFalse(gm.wisdomReadyHeldThisTurn, "next turn on repeated inexact Finale day 73 must not carry prior absorb veto")

            // Case 3: Absorb on a turn with dayObserved == false must still preserve same-turn veto on re-entry.
            dateField.set(
                gm,
                com.steve1316.uma_android_automation.types.GameDate(1).apply {
                    dayObserved = false
                    lastUpdateSucceeded = false
                    lastUpdateDayExact = false
                },
            )
            gm.applyMainScreenFragmentObservation(fullStates, wisdomReadyPillPresent = true)
            gm.onWisdomAbsorbed()
            gm.applyMainScreenFragmentObservation(fourStates, wisdomReadyPillPresent = false)
            assertTrue(gm.wisdomReadyHeldThisTurn, "same-turn re-entry after absorb must stay armed even when date.dayObserved is false")
            gm.onTrainingExecuted(StatName.SPEED)
            gm.applyMainScreenFragmentObservation(fourStates, wisdomReadyPillPresent = false)
            assertFalse(gm.wisdomReadyHeldThisTurn, "turn advance clears absorb veto even when date.dayObserved remained false")

            // Case 4: Infirmary visit and recovery dialog turn-completion hooks also clear the absorb hold.
            Campaign::class.java
                .getDeclaredField("careerStateLatch")
                .apply { isAccessible = true }
                .set(gm, com.steve1316.uma_android_automation.bot.CareerStateTurnLatch())
            Campaign::class.java
                .getDeclaredField("unmovedEnergyRecoveries")
                .apply { isAccessible = true }
                .set(gm, com.steve1316.uma_android_automation.bot.UnmovedEnergyRecoveries())
            val infirmaryDone = gmClass.getDeclaredMethod("onInfirmaryVisitCompletedTurn").apply { isAccessible = true }
            val recoveryDone = gmClass.getDeclaredMethod("onRecoveryDialogCompletedTurn", String::class.java).apply { isAccessible = true }
            gm.applyMainScreenFragmentObservation(fullStates, wisdomReadyPillPresent = true)
            gm.onWisdomAbsorbed()
            infirmaryDone.invoke(gm)
            gm.applyMainScreenFragmentObservation(fourStates, wisdomReadyPillPresent = false)
            assertFalse(gm.wisdomReadyHeldThisTurn, "infirmary completion must clear the absorb veto for the next turn")

            gm.applyMainScreenFragmentObservation(fullStates, wisdomReadyPillPresent = true)
            gm.onWisdomAbsorbed()
            recoveryDone.invoke(gm, "rest")
            gm.applyMainScreenFragmentObservation(fourStates, wisdomReadyPillPresent = false)
            assertFalse(gm.wisdomReadyHeldThisTurn, "recovery dialog completion must clear the absorb veto for the next turn")

            val gmSrc = repoFile("android/app/src/main/java/com/steve1316/uma_android_automation/bot/campaigns/Grandmasters.kt").readText().replace("\r\n", "\n")
            val executeFn = gmSrc.substringAfter("override fun executeAction(").substringBefore("override fun onInfirmaryVisitCompletedTurn()")
            assertTrue(
                executeFn.contains("if (bLastActionTurnAdvanced) clearAbsorbedWisdomHold()"),
                "Grandmasters.executeAction must clear the absorbed-wisdom hold whenever the action advances the turn",
            )
        }

        private fun fourSlotsRedLeadOr(fallback: List<GoddessColor?>): List<GoddessColor?> = fallback
    }

    private fun repoFile(relative: String): java.io.File {
        var dir: java.io.File? = java.io.File(System.getProperty("user.dir") ?: ".").absoluteFile
        repeat(8) {
            val candidate = java.io.File(dir, relative)
            if (candidate.isFile) return candidate
            dir = dir?.parentFile
        }
        error("missing $relative")
    }
}
