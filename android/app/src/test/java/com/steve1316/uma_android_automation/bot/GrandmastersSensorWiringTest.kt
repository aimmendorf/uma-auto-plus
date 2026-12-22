package com.steve1316.uma_android_automation.bot

import com.steve1316.uma_android_automation.bot.campaigns.WisdomResolutionMode
import com.steve1316.uma_android_automation.bot.campaigns.closeInsightTreeIfOpen
import com.steve1316.uma_android_automation.bot.campaigns.resolveAndDecideGrandmastersWisdom
import com.steve1316.uma_android_automation.types.GameDate
import com.steve1316.uma_android_automation.types.Mood
import com.steve1316.uma_android_automation.types.StatName
import com.steve1316.uma_android_automation.types.Trainee
import com.steve1316.uma_android_automation.utils.CustomImageUtils
import com.steve1316.uma_android_automation.utils.FixturePng
import com.steve1316.uma_android_automation.utils.FragmentRead
import com.steve1316.uma_android_automation.utils.FragmentStat
import com.steve1316.uma_android_automation.utils.GoddessColor
import com.steve1316.uma_android_automation.utils.SparkPixelSampler
import com.steve1316.uma_android_automation.utils.mergeGrandmastersFragmentRead
import com.steve1316.uma_android_automation.utils.mergeGrandmastersTrainingFragments
import com.steve1316.uma_android_automation.utils.readGrandmastersInsightTreeWisdomColor
import com.steve1316.uma_android_automation.utils.readGrandmastersTrainingFragments
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.opencv.core.Point
import java.io.File

@DisplayName("Grandmasters sensor wiring, tie-peek, diagnostics, and non-GM invariance")
class GrandmastersSensorWiringTest {
    private fun loadFixture(name: String): FixturePng {
        val stream =
            requireNotNull(javaClass.getResourceAsStream("/fixtures/grandmasters/$name.png")) {
                "missing fixture: /fixtures/grandmasters/$name.png"
            }
        return stream.use { FixturePng.read(it) }
    }

    private fun sampler(png: FixturePng): SparkPixelSampler = SparkPixelSampler { x, y -> png.getRGB(x, y) }

    private fun option(
        name: StatName,
        gains: Map<StatName, Int> = mapOf(name to 15),
        bars: ArrayList<CustomImageUtils.BarFillResult> = arrayListOf(),
        gmFragment: FragmentRead? = null,
        hasGroupSupport: Boolean = false,
    ): Training.TrainingOption =
        Training.TrainingOption(
            name = name,
            statGains = gains,
            failureChance = 0,
            relationshipBars = bars,
            numRainbow = 0,
            gmFragment = gmFragment,
            hasGroupSupport = hasGroupSupport,
        )

    @Nested
    @DisplayName("tab-switch training fragment merging")
    inner class FragmentMerging {
        @Test
        fun `recovers initially-selected tab stat icon and preserves x2 across tab switches`() {
            // Tab 0 (SPEED selected): SPEED has null stat because its selected badge shifted upward;
            // STAMINA has x2 caught on frame 0; WIT is temporarily occluded (null).
            val tab0: Map<StatName, FragmentRead?> =
                mapOf(
                    StatName.SPEED to FragmentRead(GoddessColor.BLUE, stat = null, isDouble = false),
                    StatName.STAMINA to FragmentRead(GoddessColor.RED, stat = FragmentStat.STAMINA, isDouble = true),
                    StatName.POWER to FragmentRead(GoddessColor.YELLOW, stat = FragmentStat.POWER, isDouble = false),
                    StatName.GUTS to FragmentRead(GoddessColor.BLUE, stat = null, isDouble = false),
                    StatName.WIT to null,
                )

            // Tab 1 (STAMINA selected): SPEED drops down and reveals its SPEED icon; STAMINA's selected badge
            // drops its stat icon and misses x2; WIT is now visible with SKILL_POINTS x2; GUTS glyph stays unreadable.
            val tab1: Map<StatName, FragmentRead?> =
                mapOf(
                    StatName.SPEED to FragmentRead(GoddessColor.BLUE, stat = FragmentStat.SPEED, isDouble = false),
                    StatName.STAMINA to FragmentRead(GoddessColor.RED, stat = null, isDouble = false),
                    StatName.POWER to FragmentRead(GoddessColor.YELLOW, stat = FragmentStat.POWER, isDouble = false),
                    StatName.GUTS to FragmentRead(GoddessColor.BLUE, stat = null, isDouble = false),
                    StatName.WIT to FragmentRead(GoddessColor.RED, stat = FragmentStat.SKILL_POINTS, isDouble = true),
                )

            val afterTab0 = mergeGrandmastersTrainingFragments(emptyMap(), tab0, incomingSelectedStat = StatName.SPEED)
            assertNull(afterTab0[StatName.SPEED]?.stat)
            assertNull(afterTab0[StatName.WIT])

            val afterTab1 = mergeGrandmastersTrainingFragments(afterTab0, tab1, incomingSelectedStat = StatName.STAMINA)
            assertEquals(FragmentRead(GoddessColor.BLUE, FragmentStat.SPEED, false), afterTab1[StatName.SPEED])
            assertEquals(FragmentRead(GoddessColor.RED, FragmentStat.STAMINA, true), afterTab1[StatName.STAMINA])
            assertEquals(FragmentRead(GoddessColor.YELLOW, FragmentStat.POWER, false), afterTab1[StatName.POWER])
            // GUTS stat remained unreadable on both frames: must stay honestly null.
            assertEquals(FragmentRead(GoddessColor.BLUE, null, false), afterTab1[StatName.GUTS])
            assertEquals(FragmentRead(GoddessColor.RED, FragmentStat.SKILL_POINTS, true), afterTab1[StatName.WIT])
        }

        @Test
        fun `recovers missing stat on real fixture read while keeping unreadable icons honestly null`() {
            val png = loadFixture("training_all_three_colors")
            val framePowerSelected = readGrandmastersTrainingFragments(sampler(png), png.width, png.height, selectedIndex = 2)
            assertEquals(GoddessColor.BLUE, framePowerSelected[StatName.POWER]?.color)
            assertNull(framePowerSelected[StatName.POWER]?.stat)

            // Simulate the subsequent tab switch revealing POWER's unselected badge stat icon.
            val subsequentTabRead =
                framePowerSelected + (StatName.POWER to FragmentRead(GoddessColor.BLUE, FragmentStat.POWER, isDouble = false))
            val merged =
                mergeGrandmastersTrainingFragments(
                    accumulated = mergeGrandmastersTrainingFragments(emptyMap(), framePowerSelected, incomingSelectedStat = StatName.POWER),
                    incoming = subsequentTabRead,
                    incomingSelectedStat = StatName.GUTS,
                )

            assertEquals(FragmentRead(GoddessColor.BLUE, FragmentStat.GUTS, false), merged[StatName.SPEED])
            assertEquals(FragmentRead(GoddessColor.RED, FragmentStat.STAMINA, false), merged[StatName.STAMINA])
            assertEquals(FragmentRead(GoddessColor.BLUE, FragmentStat.POWER, false), merged[StatName.POWER])
            assertEquals(FragmentRead(GoddessColor.YELLOW, FragmentStat.SPEED, false), merged[StatName.GUTS])
            assertEquals(FragmentRead(GoddessColor.RED, FragmentStat.SPEED, false), merged[StatName.WIT])
        }

        @Test
        fun `prefers unselected full-badge read over noisy cropped selected-tab color disagreement`() {
            val noisySelected = FragmentRead(GoddessColor.RED, stat = null, isDouble = false)
            val cleanUnselected = FragmentRead(GoddessColor.BLUE, stat = FragmentStat.WIT, isDouble = true)

            val resolved =
                mergeGrandmastersFragmentRead(
                    existing = noisySelected,
                    incoming = cleanUnselected,
                    existingFromSelected = true,
                    incomingFromSelected = false,
                )
            assertEquals(cleanUnselected, resolved)

            // Conversely, a later noisy selected-tab read must not overwrite a clean unselected read.
            val kept =
                mergeGrandmastersFragmentRead(
                    existing = cleanUnselected,
                    incoming = noisySelected,
                    existingFromSelected = false,
                    incomingFromSelected = true,
                )
            assertEquals(cleanUnselected, kept)
        }

        @Test
        fun `leaves all facilities null when no fragment badges are readable (e g Wisdom ready or active)`() {
            val blank = SparkPixelSampler { _, _ -> 0xFF000000.toInt() }
            val pass1 = readGrandmastersTrainingFragments(blank, 1080, 1920, selectedIndex = 0)
            val pass2 = readGrandmastersTrainingFragments(blank, 1080, 1920, selectedIndex = 1)
            val merged =
                mergeGrandmastersTrainingFragments(
                    mergeGrandmastersTrainingFragments(emptyMap(), pass1, incomingSelectedStat = StatName.SPEED),
                    pass2,
                    incomingSelectedStat = StatName.STAMINA,
                )
            assertEquals(StatName.entries.toSet(), merged.keys)
            assertTrue(merged.values.all { it == null })
        }
    }

    @Nested
    @DisplayName("group support bar detection")
    inner class GroupSupportDetection {
        @Test
        fun `detects group stat block without matching regular or trainer blocks`() {
            val speedBar = CustomImageUtils.BarFillResult(StatName.SPEED, 60.0, 3, "green", CustomImageUtils.StatBlock(StatName.SPEED.name, Point(100.0, 100.0)))
            val trainerBar = CustomImageUtils.BarFillResult(StatName.SPEED, 80.0, 4, "orange", CustomImageUtils.StatBlock("trainer_support", Point(100.0, 200.0), "Yayoi Akikawa"))
            val groupBar = CustomImageUtils.BarFillResult(StatName.SPEED, 40.0, 2, "blue", CustomImageUtils.StatBlock("group", Point(100.0, 300.0)))

            assertFalse(speedBar.isGroupSupport)
            assertFalse(trainerBar.isGroupSupport)
            assertTrue(groupBar.isGroupSupport)

            assertFalse(Training.hasGroupSupportBar(listOf(speedBar, trainerBar)))
            assertTrue(Training.hasGroupSupportBar(listOf(speedBar, groupBar)))
        }
    }

    @Nested
    @DisplayName("COIN_FLIP_TIE Insight Tree peek and clean close")
    inner class CoinFlipTiePeek {
        // Slot 1 = YELLOW (3 total), Slot 5 = RED (3 total), BLUE (2 total) -> exact 50/50 COIN_FLIP_TIE.
        private val yellowRedTieSlots =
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

        // Slot 1 = BLUE (3 total), Slot 5 = RED (3 total), YELLOW (2 total) -> exact 50/50 COIN_FLIP_TIE.
        private val blueRedTieSlots =
            listOf(
                GoddessColor.BLUE,
                GoddessColor.YELLOW,
                GoddessColor.BLUE,
                GoddessColor.RED,
                GoddessColor.RED,
                GoddessColor.BLUE,
                GoddessColor.YELLOW,
                GoddessColor.RED,
            )

        @Test
        fun `peeks open Insight Tree on normal-turn COIN_FLIP_TIE and closes cleanly when real color is held`() {
            val redTree = loadFixture("insight_tree_red_learnable")
            val redTreeSampler = sampler(redTree)
            var openTaps = 0
            var closeTaps = 0

            // Day 22 is inside Red's hold window before GR (turn 24), whereas Yellow would absorb immediately.
            // Peeking must discover the real RED Wisdom and HOLD + close cleanly via closeInsightTreeIfOpen.
            val result =
                resolveAndDecideGrandmastersWisdom(
                    slots = yellowRedTieSlots,
                    peekWhenUnreadable = false,
                    decide = { readyColor, slotsFilled ->
                        GrandmastersAbsorbPolicy.decide(
                            GrandmastersAbsorbInput(
                                readyColor = readyColor,
                                slotsFilled = slotsFilled,
                                day = 22,
                                energyPercent = 70,
                            ),
                        )
                    },
                    openInsightTree = { openTaps++ },
                    readOpenTreeColor = { readGrandmastersInsightTreeWisdomColor(redTreeSampler, redTree.width, redTree.height) },
                    closeOpenTreeIfPresent = { closeInsightTreeIfOpen(redTreeSampler, redTree.width, redTree.height) { closeTaps++ } },
                )

            assertEquals(WisdomResolutionMode.PEEKED_COIN_FLIP_TIE, result.mode)
            assertTrue(result.resolution.isTie)
            assertEquals(GoddessColor.RED, result.resolvedColor)
            assertEquals(GrandmastersAbsorbDecision.HOLD, result.verdict.decision)
            assertEquals("red_hold_for_scenario_race", result.verdict.rule)
            assertTrue(result.treeOpenedForPeek)
            assertTrue(result.closedTreeOnHold)
            assertEquals(1, openTaps)
            assertEquals(1, closeTaps)
        }

        @Test
        fun `peeks open Insight Tree on normal-turn COIN_FLIP_TIE and keeps tree open when real color absorbs`() {
            val yellowTree = loadFixture("insight_tree_yellow_learnable")
            val yellowTreeSampler = sampler(yellowTree)
            var openTaps = 0
            var closeTaps = 0

            val result =
                resolveAndDecideGrandmastersWisdom(
                    slots = yellowRedTieSlots,
                    peekWhenUnreadable = false,
                    decide = { readyColor, slotsFilled ->
                        GrandmastersAbsorbPolicy.decide(
                            GrandmastersAbsorbInput(
                                readyColor = readyColor,
                                slotsFilled = slotsFilled,
                                day = 22,
                                energyPercent = 70,
                            ),
                        )
                    },
                    openInsightTree = { openTaps++ },
                    readOpenTreeColor = { readGrandmastersInsightTreeWisdomColor(yellowTreeSampler, yellowTree.width, yellowTree.height) },
                    closeOpenTreeIfPresent = { closeInsightTreeIfOpen(yellowTreeSampler, yellowTree.width, yellowTree.height) { closeTaps++ } },
                )

            assertEquals(WisdomResolutionMode.PEEKED_COIN_FLIP_TIE, result.mode)
            assertEquals(GoddessColor.YELLOW, result.resolvedColor)
            assertEquals(GrandmastersAbsorbDecision.ABSORB, result.verdict.decision)
            assertTrue(result.treeOpenedForPeek)
            assertFalse(result.closedTreeOnHold)
            assertEquals(1, openTaps)
            assertEquals(0, closeTaps)
        }

        @Test
        fun `peeks open Insight Tree on race-day COIN_FLIP_TIE so real Red absorbs and real Blue holds and closes`() {
            val redTree = loadFixture("insight_tree_red_learnable")
            val redSampler = sampler(redTree)
            var redCloseTaps = 0

            // Left-biased predictWisdomColor would have guessed BLUE (slot 1) and held on race day!
            val redResult =
                resolveAndDecideGrandmastersWisdom(
                    slots = blueRedTieSlots,
                    peekWhenUnreadable = true,
                    decide = { readyColor, slotsFilled ->
                        GrandmastersAbsorbPolicy.decide(
                            GrandmastersAbsorbInput(
                                readyColor = readyColor,
                                slotsFilled = slotsFilled,
                                day = 24,
                                energyPercent = 60,
                                isRaceDayMain = true,
                            ),
                        )
                    },
                    openInsightTree = {},
                    readOpenTreeColor = { readGrandmastersInsightTreeWisdomColor(redSampler, redTree.width, redTree.height) },
                    closeOpenTreeIfPresent = { closeInsightTreeIfOpen(redSampler, redTree.width, redTree.height) { redCloseTaps++ } },
                )

            assertEquals(WisdomResolutionMode.PEEKED_COIN_FLIP_TIE, redResult.mode)
            assertEquals(GoddessColor.RED, redResult.resolvedColor)
            assertEquals(GrandmastersAbsorbDecision.ABSORB, redResult.verdict.decision)
            assertEquals(0, redCloseTaps)

            val blueTree = loadFixture("insight_tree_blue_learnable")
            val blueSampler = sampler(blueTree)
            var blueCloseTaps = 0
            val blueResult =
                resolveAndDecideGrandmastersWisdom(
                    slots = blueRedTieSlots,
                    peekWhenUnreadable = true,
                    decide = { readyColor, slotsFilled ->
                        GrandmastersAbsorbPolicy.decide(
                            GrandmastersAbsorbInput(
                                readyColor = readyColor,
                                slotsFilled = slotsFilled,
                                day = 24,
                                energyPercent = 60,
                                isRaceDayMain = true,
                            ),
                        )
                    },
                    openInsightTree = {},
                    readOpenTreeColor = { readGrandmastersInsightTreeWisdomColor(blueSampler, blueTree.width, blueTree.height) },
                    closeOpenTreeIfPresent = { closeInsightTreeIfOpen(blueSampler, blueTree.width, blueTree.height) { blueCloseTaps++ } },
                )

            assertEquals(WisdomResolutionMode.PEEKED_COIN_FLIP_TIE, blueResult.mode)
            assertEquals(GoddessColor.BLUE, blueResult.resolvedColor)
            assertEquals(GrandmastersAbsorbDecision.HOLD, blueResult.verdict.decision)
            assertTrue(blueResult.closedTreeOnHold)
            assertEquals(1, blueCloseTaps)
        }

        @Test
        fun `never issues a blind Close tap when COIN_FLIP_TIE peek fails to open the Insight Tree`() {
            val finaleMain = loadFixture("main_gm_finale_race_day")
            val mainSampler = sampler(finaleMain)
            var closeTaps = 0

            val result =
                resolveAndDecideGrandmastersWisdom(
                    slots = yellowRedTieSlots,
                    peekWhenUnreadable = false,
                    decide = { readyColor, slotsFilled ->
                        GrandmastersAbsorbPolicy.decide(
                            GrandmastersAbsorbInput(
                                readyColor = readyColor,
                                slotsFilled = slotsFilled,
                                day = 22,
                                energyPercent = 70,
                            ),
                        )
                    },
                    openInsightTree = {},
                    readOpenTreeColor = { readGrandmastersInsightTreeWisdomColor(mainSampler, finaleMain.width, finaleMain.height) },
                    closeOpenTreeIfPresent = { closeInsightTreeIfOpen(mainSampler, finaleMain.width, finaleMain.height) { closeTaps++ } },
                )

            assertEquals(WisdomResolutionMode.PEEKED_COIN_FLIP_TIE, result.mode)
            assertNull(result.resolvedColor)
            assertEquals(GrandmastersAbsorbDecision.HOLD, result.verdict.decision)
            assertEquals("unreadable_color", result.verdict.rule)
            assertFalse(result.closedTreeOnHold)
            assertEquals(0, closeTaps)
        }

        @Test
        fun `does not peek Insight Tree when sidebar slots deterministically fix the winner`() {
            val deterministicBlue =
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
            var openTaps = 0

            val result =
                resolveAndDecideGrandmastersWisdom(
                    slots = deterministicBlue,
                    peekWhenUnreadable = false,
                    decide = { readyColor, slotsFilled ->
                        GrandmastersAbsorbPolicy.decide(
                            GrandmastersAbsorbInput(
                                readyColor = readyColor,
                                slotsFilled = slotsFilled,
                                day = 22,
                                energyPercent = 70,
                            ),
                        )
                    },
                    openInsightTree = { openTaps++ },
                    readOpenTreeColor = { error("must not peek on deterministic sidebar") },
                    closeOpenTreeIfPresent = { error("must not close on deterministic sidebar") },
                )

            assertEquals(WisdomResolutionMode.DETERMINISTIC_SIDEBAR, result.mode)
            assertEquals(GoddessColor.BLUE, result.resolvedColor)
            assertEquals(GrandmastersAbsorbDecision.ABSORB, result.verdict.decision)
            assertFalse(result.treeOpenedForPeek)
            assertEquals(0, openTaps)
        }

        @Test
        fun `pins both onMainScreenEntry and maybeAbsorbWisdomOnRaceDay to guard Tree Close with closeInsightTreeIfOpen`() {
            var dir: File? = File(System.getProperty("user.dir") ?: ".").absoluteFile
            var gmFile: File? = null
            repeat(8) {
                val candidate = File(dir, "android/app/src/main/java/com/steve1316/uma_android_automation/bot/campaigns/Grandmasters.kt")
                if (candidate.isFile && gmFile == null) gmFile = candidate
                dir = dir?.parentFile
            }
            val src = requireNotNull(gmFile) { "Grandmasters.kt not found" }.readText()
            val mainEntryFn = src.substringAfter("override fun onMainScreenEntry(").substringBefore("private fun recordAbsorbedWisdom(")
            val raceDayFn = src.substringAfter("private fun maybeAbsorbWisdomOnRaceDay(").substringBefore("private fun absorbFromOpenInsightTree(")
            assertTrue(mainEntryFn.contains("closeInsightTreeIfOpen("), "onMainScreenEntry must guard Tree Close with closeInsightTreeIfOpen")
            assertTrue(raceDayFn.contains("closeInsightTreeIfOpen("), "maybeAbsorbWisdomOnRaceDay must guard Tree Close with closeInsightTreeIfOpen")
        }
    }

    @Nested
    @DisplayName("diagnostics formatting, DecisionTrace schema compatibility, and non-GM invariance")
    inner class DiagnosticsAndNonGmInvariance {
        @Test
        fun `formats compact per-facility Grandmasters offer summary cleanly`() {
            val options =
                mapOf(
                    StatName.SPEED to option(StatName.SPEED, gmFragment = FragmentRead(GoddessColor.BLUE, FragmentStat.GUTS, false)),
                    StatName.STAMINA to option(StatName.STAMINA, gmFragment = FragmentRead(GoddessColor.RED, FragmentStat.STAMINA, true), hasGroupSupport = true),
                    StatName.POWER to option(StatName.POWER, gmFragment = FragmentRead(GoddessColor.BLUE, null, false)),
                    StatName.GUTS to option(StatName.GUTS, gmFragment = null, hasGroupSupport = true),
                    StatName.WIT to option(StatName.WIT, gmFragment = null, hasGroupSupport = false),
                )

            assertEquals(
                "SPEED=BLUE(GUTS) STAMINA=RED(STA)x2+GRP POWER=BLUE(?) GUTS=-+GRP WIT=-",
                Training.formatGrandmastersOffersSummary(options),
            )
            assertEquals("RED(SP)x2", Training.formatGrandmastersOfferToken(FragmentRead(GoddessColor.RED, FragmentStat.SKILL_POINTS, true), hasGroupSupport = false))
        }

        @Test
        fun `preserves TrainingOption defaults, equality, and non-GM DecisionTrace byte invariance`() {
            val defaultOpt = option(StatName.SPEED)
            assertNull(defaultOpt.gmFragment)
            assertFalse(defaultOpt.hasGroupSupport)

            val withFrag = option(StatName.SPEED, gmFragment = FragmentRead(GoddessColor.RED, FragmentStat.SPEED, false))
            val withGroup = option(StatName.SPEED, hasGroupSupport = true)
            assertNotEquals(defaultOpt, withFrag)
            assertNotEquals(defaultOpt, withGroup)
            assertNotEquals(withFrag, withGroup)

            val date = GameDate(day = 29).apply { dayObserved = true }
            val trainee = Trainee().apply {
                energy = 70
                mood = Mood.GOOD
            }

            // Non-GM trace candidate omits gmFragment and hasGroupSupport completely.
            val nonGmTracer = DecisionTracer()
            nonGmTracer.startTurn(date = date, trainee = trainee)
            nonGmTracer.recordActionChoice(MainScreenAction.TRAIN, "default action")
            nonGmTracer.recordTrainingSelection(
                selected = StatName.SPEED,
                source = SelectionSource.ANALYSIS,
                reason = "won analysis",
                pickedEvidence = Training.trainingCandidateEvidence(defaultOpt),
            )
            val nonGmRecord = DecisionTrace.buildRecord(timestamp = 1L, evidence = nonGmTracer.turnEvidence(), scenario = "URA Finale")
            assertEquals(1, nonGmRecord.getInt("v"))
            val nonGmCandidates = nonGmRecord.getJSONArray("candidates")
            val nonGmSpeed =
                (0 until nonGmCandidates.length())
                    .map { nonGmCandidates.getJSONObject(it) }
                    .first { it.getString("type") == "training" && it.getString("id") == "SPEED" }
            assertFalse(nonGmSpeed.has("gmFragment"))
            assertFalse(nonGmSpeed.has("hasGroupSupport"))

            // Grandmasters trace candidate serializes observed fragment and group support additively.
            val gmOpt = option(StatName.WIT, gmFragment = FragmentRead(GoddessColor.RED, FragmentStat.SKILL_POINTS, isDouble = true), hasGroupSupport = true)
            val gmPartialOpt = option(StatName.POWER, gmFragment = FragmentRead(GoddessColor.YELLOW, stat = null, isDouble = false), hasGroupSupport = false)
            val gmTracer = DecisionTracer()
            gmTracer.startTurn(date = date, trainee = trainee)
            gmTracer.recordActionChoice(MainScreenAction.TRAIN, "default action")
            gmTracer.recordTrainingSelection(
                selected = StatName.WIT,
                source = SelectionSource.ANALYSIS,
                reason = "won analysis",
                runnerUps =
                    listOf(
                        DecisionTracer.TrainingRunnerUp(
                            stat = StatName.POWER,
                            rejected = false,
                            reason = "outscored",
                            score = 10.0,
                            evidence = Training.trainingCandidateEvidence(gmPartialOpt),
                        ),
                    ),
                pickedEvidence = Training.trainingCandidateEvidence(gmOpt),
            )
            val gmRecord = DecisionTrace.buildRecord(timestamp = 1L, evidence = gmTracer.turnEvidence(), scenario = GrandmastersScenario.KEY)
            assertEquals(1, gmRecord.getInt("v"))
            val gmCandidates = gmRecord.getJSONArray("candidates")
            val byId =
                (0 until gmCandidates.length())
                    .map { gmCandidates.getJSONObject(it) }
                    .filter { it.getString("type") == "training" }
                    .associateBy { it.getString("id") }

            val witFrag = byId.getValue("WIT").getJSONObject("gmFragment")
            assertEquals("RED", witFrag.getString("color"))
            assertEquals("SKILL_POINTS", witFrag.getString("stat"))
            assertTrue(witFrag.getBoolean("isDouble"))
            assertTrue(byId.getValue("WIT").getBoolean("hasGroupSupport"))

            val pwrFrag = byId.getValue("POWER").getJSONObject("gmFragment")
            assertEquals("YELLOW", pwrFrag.getString("color"))
            assertFalse(pwrFrag.has("stat"), "unreadable stat icon must be omitted, not fabricated")
            assertFalse(pwrFrag.has("isDouble"), "false isDouble stays omitted")
            assertFalse(byId.getValue("POWER").has("hasGroupSupport"))
        }

        @Test
        fun `non-GM scoring is strictly invariant when Grandmasters sensor metadata is attached`() {
            val baseOpt = option(StatName.SPEED, gains = mapOf(StatName.SPEED to 20, StatName.POWER to 8))
            val gmDecoratedOpt =
                option(
                    StatName.SPEED,
                    gains = mapOf(StatName.SPEED to 20, StatName.POWER to 8),
                    gmFragment = FragmentRead(GoddessColor.RED, FragmentStat.SPEED, isDouble = true),
                    hasGroupSupport = true,
                )

            val date = GameDate(day = 31).apply { dayObserved = true }
            for (scenario in listOf("URA Finale", "Unity Cup", "Trackblazer", "Grand Concert")) {
                val cfgBase =
                    Training.TrainingConfig(
                        currentStats = StatName.entries.associateWith { 400 },
                        statPrioritization = StatName.entries,
                        statTargets = StatName.entries.associateWith { 1000 },
                        currentDate = date,
                        scenario = scenario,
                        enableRainbowTrainingBonus = true,
                        focusOnSparkStatTarget = emptyList(),
                        blacklist = emptyList(),
                        disableTrainingOnMaxedStat = false,
                        trainingOptions = listOf(baseOpt),
                        skillHintsPerLocation = emptyMap(),
                    )
                val cfgDecorated = cfgBase.copy(trainingOptions = listOf(gmDecoratedOpt))

                assertEquals(
                    Training.calculateRawTrainingScore(cfgBase, baseOpt),
                    Training.calculateRawTrainingScore(cfgDecorated, gmDecoratedOpt),
                    1e-9,
                    "Grandmasters sensor metadata must not alter live scoring for $scenario",
                )
                assertEquals(
                    Training.scoreFriendshipTraining(baseOpt, scenario),
                    Training.scoreFriendshipTraining(gmDecoratedOpt, scenario),
                    1e-9,
                    "Grandmasters sensor metadata must not alter friendship scoring for $scenario",
                )
            }
        }
    }
}
