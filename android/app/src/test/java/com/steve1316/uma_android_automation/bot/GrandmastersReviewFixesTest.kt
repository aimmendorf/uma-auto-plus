package com.steve1316.uma_android_automation.bot

import com.steve1316.uma_android_automation.bot.campaigns.GrandmastersPgIdentityState
import com.steve1316.uma_android_automation.bot.campaigns.GrandmastersWisdomLifecycleState
import com.steve1316.uma_android_automation.bot.campaigns.PostAbsorbTreeCloseOutcome
import com.steve1316.uma_android_automation.bot.campaigns.PostAcceptAbsorbResult
import com.steve1316.uma_android_automation.bot.campaigns.WisdomResolutionMode
import com.steve1316.uma_android_automation.bot.campaigns.chooseGrandmastersAncestorsEventOptionForContext
import com.steve1316.uma_android_automation.bot.campaigns.closeInsightTreeAfterAbsorb
import com.steve1316.uma_android_automation.bot.campaigns.evaluatePostAbsorbMainOrRaceDayFrame
import com.steve1316.uma_android_automation.bot.campaigns.evaluateSidebarSlotRead
import com.steve1316.uma_android_automation.bot.campaigns.finalizeWisdomAbsorbAfterAccept
import com.steve1316.uma_android_automation.bot.campaigns.resolveAndDecideGrandmastersWisdom
import com.steve1316.uma_android_automation.bot.campaigns.resolvePendingTrainingShardsForEvent
import com.steve1316.uma_android_automation.bot.campaigns.settleAfterInsightTreeClose
import com.steve1316.uma_android_automation.bot.campaigns.shouldAllowGrandmastersUrgentPgDate
import com.steve1316.uma_android_automation.types.Mood
import com.steve1316.uma_android_automation.types.StatName
import com.steve1316.uma_android_automation.utils.FragmentRead
import com.steve1316.uma_android_automation.utils.FragmentStat
import com.steve1316.uma_android_automation.utils.GoddessColor
import com.steve1316.uma_android_automation.utils.GrandmastersTrainingFragmentAccumulator
import com.steve1316.uma_android_automation.utils.SparkPixelSampler
import com.steve1316.uma_android_automation.utils.grandmastersWisdomReadyOnMain
import com.steve1316.uma_android_automation.utils.grandmastersWisdomReadyOnRaceDay
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import java.io.File

@DisplayName("Grandmasters scenario mechanics and policy regression suite")
class GrandmastersReviewFixesTest {
    private fun findRepoFile(relativePath: String): File {
        var dir: File? = File(System.getProperty("user.dir") ?: ".").absoluteFile
        repeat(8) {
            val candidate = File(dir, relativePath)
            if (candidate.isFile) return candidate
            dir = dir?.parentFile
        }
        error("File not found: $relativePath")
    }

    @Nested
    @DisplayName("Wisdom lifecycle & turnAdvanceEpoch")
    inner class WisdomLifecycleFixes {
        @Test
        fun `only a reopened tree needs settle polls and a fade timeout fails closed`() {
            val closed = PostAbsorbTreeCloseOutcome.CLOSED_REOPENED_TREE
            val timedOut = PostAbsorbTreeCloseOutcome.TIMED_OUT
            for (readyAt in listOf(1, 3, 5)) {
                var waits = 0
                var checks = 0
                assertEquals(closed, settleAfterInsightTreeClose(closed, { waits++ }, { ++checks == readyAt }))
                assertEquals(readyAt, waits)
                assertEquals(readyAt, checks)
            }
            var waits = 0
            assertEquals(timedOut, settleAfterInsightTreeClose(closed, { waits++ }, { false }))
            assertEquals(5, waits)
            for (outcome in listOf(timedOut, PostAbsorbTreeCloseOutcome.DID_NOT_REOPEN)) {
                assertEquals(outcome, settleAfterInsightTreeClose(outcome, { error("extra wait") }, { error("extra frame") }))
            }
        }

        @Test
        fun `M1 latches failed absorb on unobserved day and never defers Blue or Yellow when day is unobserved`() {
            val state = GrandmastersWisdomLifecycleState()

            // M1: Do not defer Blue/Yellow when day <= 0.
            assertFalse(
                state.shouldDeferBlueYellow(
                    readyColor = GoddessColor.BLUE,
                    day = -1,
                    isRaceDay = false,
                    isFinaleRaceDay = false,
                ),
            )
            assertFalse(
                state.shouldDeferBlueYellow(
                    readyColor = GoddessColor.YELLOW,
                    day = 0,
                    isRaceDay = false,
                    isFinaleRaceDay = false,
                ),
            )

            // M1: Failed absorb (deferred or Main Red) with day = -1 must latch same-turn epoch so re-tick does not loop.
            state.latchHeldOrFailed(epoch = 5L, day = -1, countHold = false)
            assertTrue(
                state.isSameTurnHeldOrAttempted(epoch = 5L, day = -1),
                "Same-turn re-tick after failed absorb on unobserved day must be latched",
            )

            // Advancing the monotonic epoch clears the same-turn latch even if day is still unobserved.
            assertFalse(state.isSameTurnHeldOrAttempted(epoch = 6L, day = -1))
        }

        @Test
        fun `M2 clears activeWisdomColor on epoch advance, stale-day advance, and resetDailyFlags even when absorbed on unobserved day`() {
            // Case 1: Absorbed on day = -1, then epoch advances to next turn (still day = -1 or day = 30).
            val state1 = GrandmastersWisdomLifecycleState()
            state1.recordAbsorbed(GoddessColor.RED, epoch = 10L, day = -1)
            assertEquals(GoddessColor.RED, state1.activeWisdomColor)
            state1.maybeClearActiveWisdom(epoch = 10L, day = -1)
            assertEquals(GoddessColor.RED, state1.activeWisdomColor, "Same epoch must keep active wisdom")
            state1.maybeClearActiveWisdom(epoch = 11L, day = 30)
            assertNull(state1.activeWisdomColor, "Advancing epoch must clear active wisdom absorbed on day=-1")

            // Case 2: Mid-career stale-day OCR miss (absorbed on day = 73 epoch 20, next turn OCR still reads 73 at epoch 21).
            val state2 = GrandmastersWisdomLifecycleState()
            state2.recordAbsorbed(GoddessColor.YELLOW, epoch = 20L, day = 73)
            state2.maybeClearActiveWisdom(epoch = 21L, day = 73)
            assertNull(state2.activeWisdomColor, "Advancing epoch must clear active wisdom even when OCR repeats stale day 73")

            // Case 3: resetDailyFlags() clears active wisdom directly.
            val state3 = GrandmastersWisdomLifecycleState()
            state3.recordAbsorbed(GoddessColor.BLUE, epoch = 30L, day = 40)
            state3.onResetDailyFlags()
            assertNull(state3.activeWisdomColor, "resetDailyFlags() must clear active wisdom")
        }

        @Test
        fun `m9 caches peeked color per epoch and slots so same-turn re-ticks never reopen Insight Tree`() {
            val tieSlots =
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
            val state = GrandmastersWisdomLifecycleState()
            var openCount = 0
            var closeCount = 0

            val first =
                resolveAndDecideGrandmastersWisdom(
                    slots = tieSlots,
                    peekWhenUnreadable = true,
                    decide = { color, filled ->
                        GrandmastersAbsorbVerdict(GrandmastersAbsorbDecision.HOLD, "blue_yellow_defer_to_training_board", "defer $color $filled")
                    },
                    openInsightTree = { openCount++ },
                    readOpenTreeColor = { GoddessColor.YELLOW },
                    closeOpenTreeIfPresent = {
                        closeCount++
                        true
                    },
                )
            state.cachePeekColor(epoch = 7L, slots = tieSlots, color = first.resolvedColor)
            assertEquals(1, openCount)
            assertEquals(1, closeCount)

            val cached = state.cachedPeekColorFor(epoch = 7L, slots = tieSlots)
            assertEquals(GoddessColor.YELLOW, cached, "Peeked color must be cached for matching epoch and slots")
            assertNull(state.cachedPeekColorFor(epoch = 8L, slots = tieSlots), "Peek cache must invalidate on epoch advance")

            // Same-turn re-tick with cachedPeekColor must not re-open or re-close the Insight Tree.
            val second =
                resolveAndDecideGrandmastersWisdom(
                    slots = tieSlots,
                    peekWhenUnreadable = true,
                    cachedPeekColor = cached,
                    decide = { color, filled ->
                        GrandmastersAbsorbVerdict(GrandmastersAbsorbDecision.HOLD, "blue_yellow_defer_to_training_board", "defer $color $filled")
                    },
                    openInsightTree = { openCount++ },
                    readOpenTreeColor = { error("Must not re-read open tree on cached same-turn re-tick") },
                    closeOpenTreeIfPresent = {
                        closeCount++
                        true
                    },
                )
            assertEquals(WisdomResolutionMode.PEEKED_COIN_FLIP_TIE, second.mode)
            assertEquals(GoddessColor.YELLOW, second.resolvedColor)
            assertFalse(second.treeOpenedForPeek)
            assertEquals(1, openCount, "Cached same-turn re-tick must not re-open Insight Tree")
            assertEquals(1, closeCount, "Cached same-turn re-tick must not re-close Insight Tree")
        }

        @Test
        fun `m10 counts consecutive holds off epoch on unobserved days and preserves hold count across 1-frame pulsing-pill miss`() {
            val state = GrandmastersWisdomLifecycleState()
            // Two consecutive holds across unobserved days (day = -1) on epochs 3 and 4.
            state.latchHeldOrFailed(epoch = 3L, day = -1, countHold = true)
            state.latchHeldOrFailed(epoch = 3L, day = -1, countHold = true) // same-turn re-tick must not double-count
            assertEquals(1, state.consecutiveWisdomHoldTurns)

            state.latchHeldOrFailed(epoch = 4L, day = -1, countHold = true)
            assertEquals(2, state.consecutiveWisdomHoldTurns)

            // 1-frame pulsing-pill miss on epoch 5 while sidebar still shows 8/8 slots -> MUST NOT zero hold counter!
            state.onNotWisdomReady(slotsObserved = true, filledCount = 8)
            assertEquals(2, state.consecutiveWisdomHoldTurns, "1-frame pill miss with 8/8 slots must preserve consecutiveWisdomHoldTurns")

            // Unobserved sidebar (e.g. race-day layout where slots unreadable) -> MUST NOT zero hold counter!
            state.onNotWisdomReady(slotsObserved = false, filledCount = 0)
            assertEquals(2, state.consecutiveWisdomHoldTurns, "Unobserved sidebar must preserve consecutiveWisdomHoldTurns")

            // Observed sidebar with < 8 slots -> Wisdom is genuinely gone, reset to 0.
            state.onNotWisdomReady(slotsObserved = true, filledCount = 2)
            assertEquals(0, state.consecutiveWisdomHoldTurns)
        }

        @Test
        fun `consumption survives close timeout but a bare accept never counts`() {
            var recorded = false
            val result =
                finalizeWisdomAbsorbAfterAccept(
                    onAcceptConfirmed = { recorded = true },
                    closeAfterAbsorb = { PostAbsorbTreeCloseOutcome.TIMED_OUT },
                    consumptionObserved = { true },
                )
            assertEquals(PostAcceptAbsorbResult.ABSORBED_CLOSE_TIMED_OUT, result)
            assertTrue(recorded)
            for (outcome in PostAbsorbTreeCloseOutcome.values()) {
                val absent = finalizeWisdomAbsorbAfterAccept({ error("tap-only credit") }, { outcome }, { false })
                assertEquals(PostAcceptAbsorbResult.NOT_ABSORBED, absent)
            }
        }

        @Test
        fun `post absorb visibility and readiness share one captured bitmap`() {
            val gm = findRepoFile("android/app/src/main/java/com/steve1316/uma_android_automation/bot/campaigns/Grandmasters.kt").readText()
            val poll =
                gm.substringAfter("private fun absorbFromOpenInsightTree(): Boolean {")
                    .substringAfter("isMainOrRaceDayVisible = {").substringBefore("tapCloseTree = {")
            assertEquals(1, Regex("""getSourceBitmap\(""").findAll(poll).count())
            assertTrue(poll.contains("val frameBmp = game.imageUtils.getSourceBitmap()"), "Capture a single post-accept frame")
            assertTrue(poll.contains("checkMainScreen(frameBmp)"))
            assertTrue(poll.contains("checkMandatoryRacePrepScreen(frameBmp)"))
            assertTrue(poll.contains("SparkPixelSampler { x, y -> frameBmp.getPixel(x, y) }"))
            assertTrue(poll.contains("evaluatePostAbsorbMainOrRaceDayFrame("))
            assertTrue(poll.contains("frameBmp.width") && poll.contains("frameBmp.height"))
            assertFalse(poll.contains("checkMainScreen()") || poll.contains("checkMandatoryRacePrepScreen()"))
        }

        private val mainReady =
            SparkPixelSampler { x, y ->
                when {
                    x in 580..750 && y in 1605..1622 && (x % 8 < 4) -> 0xFFFFFFFF.toInt()
                    x in 545..785 && y in 1590..1640 -> 0xFFD75564.toInt()
                    else -> 0
                }
            }
        private val raceReady =
            SparkPixelSampler { x, y ->
                when {
                    x in 815..975 && y in 1536..1553 && (x % 8 < 4) -> 0xFFFFFFFF.toInt()
                    x in 780..1005 && y in 1522..1570 -> 0xFFD75564.toInt()
                    else -> 0
                }
            }

        @Test
        fun `main cleared uses only the main pill even when the race region is pink`() {
            assertFalse(grandmastersWisdomReadyOnMain(raceReady, 1080, 1920))
            assertTrue(grandmastersWisdomReadyOnRaceDay(raceReady, 1080, 1920))
            val frame = evaluatePostAbsorbMainOrRaceDayFrame(true, false, raceReady, 1080, 1920)
            assertTrue(frame.visible)
            assertTrue(frame.consumed)
        }

        @Test
        fun `race prep cleared uses only the race pill even when the main region is pink`() {
            assertTrue(grandmastersWisdomReadyOnMain(mainReady, 1080, 1920))
            assertFalse(grandmastersWisdomReadyOnRaceDay(mainReady, 1080, 1920))
            val frame = evaluatePostAbsorbMainOrRaceDayFrame(false, true, mainReady, 1080, 1920)
            assertTrue(frame.visible)
            assertTrue(frame.consumed)
        }

        @Test
        fun `lit main or race pill refuses consumption on the corresponding screen`() {
            val main = evaluatePostAbsorbMainOrRaceDayFrame(true, false, mainReady, 1080, 1920)
            val race = evaluatePostAbsorbMainOrRaceDayFrame(false, true, raceReady, 1080, 1920)
            assertTrue(main.visible && race.visible)
            assertFalse(main.consumed)
            assertFalse(race.consumed)
        }

        @Test
        fun `transition without either screen cannot turn missing pink pixels into credit`() {
            val blank = SparkPixelSampler { _, _ -> 0 }
            val frame = evaluatePostAbsorbMainOrRaceDayFrame(false, false, blank, 1080, 1920)
            assertFalse(frame.visible)
            assertFalse(frame.consumed)
        }

        @Test
        fun `DID_NOT_REOPEN credits absorb once when main screen confirms wisdom cleared and refuses credit when still ready`() {
            var recordedCount = 0
            var consumed = false
            var closeOutcome: PostAbsorbTreeCloseOutcome? = null
            val positive =
                finalizeWisdomAbsorbAfterAccept(
                    onAcceptConfirmed = { recordedCount++ },
                    closeAfterAbsorb = {
                        closeOutcome =
                            closeInsightTreeAfterAbsorb(
                                initialWait = {},
                                pollWait = {},
                                isInsightTreeOpen = { false },
                                isMainOrRaceDayVisible = {
                                    val frame = evaluatePostAbsorbMainOrRaceDayFrame(true, false, raceReady, 1080, 1920)
                                    consumed = frame.consumed
                                    frame.visible
                                },
                                tapCloseTree = { error("tree did not reopen; must not tap close") },
                            )
                        closeOutcome!!
                    },
                    consumptionObserved = { consumed },
                )
            assertEquals(PostAbsorbTreeCloseOutcome.DID_NOT_REOPEN, closeOutcome)
            assertEquals(PostAcceptAbsorbResult.ABSORBED_AND_CLOSED, positive)
            assertEquals(1, recordedCount, "Positive DID_NOT_REOPEN consumption must credit onAcceptConfirmed exactly once")

            // Negative contrast: tree did not reopen and main is visible, but Wisdom ready stayed active -> no credit.
            var negativeRecorded = false
            var negativeConsumed = false
            var negativeCloseOutcome: PostAbsorbTreeCloseOutcome? = null
            val negative =
                finalizeWisdomAbsorbAfterAccept(
                    onAcceptConfirmed = { negativeRecorded = true },
                    closeAfterAbsorb = {
                        negativeCloseOutcome =
                            closeInsightTreeAfterAbsorb(
                                initialWait = {},
                                pollWait = {},
                                isInsightTreeOpen = { false },
                                isMainOrRaceDayVisible = {
                                    val frame = evaluatePostAbsorbMainOrRaceDayFrame(true, false, mainReady, 1080, 1920)
                                    negativeConsumed = frame.consumed
                                    frame.visible
                                },
                                tapCloseTree = { error("tree did not reopen; must not tap close") },
                            )
                        negativeCloseOutcome!!
                    },
                    consumptionObserved = { negativeConsumed },
                )
            assertEquals(PostAbsorbTreeCloseOutcome.DID_NOT_REOPEN, negativeCloseOutcome)
            assertEquals(PostAcceptAbsorbResult.NOT_ABSORBED, negative)
            assertFalse(negativeRecorded, "DID_NOT_REOPEN without observed consumption must not credit absorb")
        }

        @Test
        fun `m8 enables peekWhenUnreadable on Main screen entry`() {
            val gmSrc = findRepoFile("android/app/src/main/java/com/steve1316/uma_android_automation/bot/campaigns/Grandmasters.kt").readText()
            val mainEntryFn = gmSrc.substringAfter("override fun onMainScreenEntry(").substringBefore("private fun recordAbsorbedWisdom(")
            assertTrue(
                mainEntryFn.contains("peekWhenUnreadable = true"),
                "Grandmasters.onMainScreenEntry() must pass peekWhenUnreadable = true (m8)",
            )
        }
    }

    @Nested
    @DisplayName("Turn 77 and pre-summer forced-Wit deferred Wisdom")
    inner class Turn77AndForcedWitFixes {
        @Test
        fun `M3 always absorbs ready Blue and Yellow on turn 77 even when board has 0 eligible trainings`() {
            for (color in listOf(GoddessColor.BLUE, GoddessColor.YELLOW)) {
                val emptyBoardVerdict =
                    GrandmastersPolicy.decideWisdomAbsorb(
                        GrandmastersWisdomDecisionInput(
                            readyColor = color,
                            slotsFilled = 8,
                            day = 77,
                            energyPercent = 15,
                            isRaceDayMain = false,
                            isRestingOrInfirmaryTurn = true,
                            boardSummary = GrandmastersBoardSummary(eligibleCount = 0),
                        ),
                    )
                assertEquals(GrandmastersAbsorbDecision.ABSORB, emptyBoardVerdict.decision, "T77 $color must absorb even with 0 eligible trainings")
                assertEquals("blue_yellow_absorb_final_training_turn", emptyBoardVerdict.rule)

                // Pre-deferral on Main: T77 absorbs directly instead of deferring to Training.
                val state = GrandmastersWisdomLifecycleState()
                assertFalse(
                    state.shouldDeferBlueYellow(readyColor = color, day = 77, isRaceDay = false, isFinaleRaceDay = false),
                    "T77 $color should absorb directly on Main rather than deferring",
                )
                assertTrue(
                    state.shouldDeferBlueYellow(readyColor = color, day = 76, isRaceDay = false, isFinaleRaceDay = false),
                    "T76 $color must still defer to live Training board analysis",
                )

                // Keep simple/safe: non-T77 rest/infirmary turns and race days still HOLD Blue/Yellow.
                val restDayVerdict =
                    GrandmastersPolicy.decideWisdomAbsorb(
                        GrandmastersWisdomDecisionInput(
                            readyColor = color,
                            slotsFilled = 8,
                            day = 48,
                            energyPercent = 15,
                            isRaceDayMain = false,
                            isRestingOrInfirmaryTurn = true,
                            boardSummary = GrandmastersBoardSummary(eligibleCount = 0),
                        ),
                    )
                assertEquals(GrandmastersAbsorbDecision.HOLD, restDayVerdict.decision, "Non-T77 rest/infirmary must still hold $color")
                assertEquals("blue_yellow_hold_rest_or_infirmary", restDayVerdict.rule)
            }
        }

        @Test
        fun `M3 Training evaluates deferred Blue or Yellow Wisdom on pre-summer forced Wit turns`() {
            val trainingSrc = findRepoFile("android/app/src/main/java/com/steve1316/uma_android_automation/bot/Training.kt").readText()
            val deferredBlock =
                trainingSrc
                    .substringAfter("evaluate any deferred Blue/Yellow Divine Wisdom")
                    .substringBefore("DeferredGrandmastersWisdomOutcome.BACKED_OUT_TO_MAIN_FAILED")
            assertTrue(
                deferredBlock.contains("forceStat == StatName.WIT"),
                "Training.kt must evaluate deferred Blue/Yellow Wisdom when forceStat == StatName.WIT",
            )
            assertTrue(
                deferredBlock.contains("if (forceStat != null) forceStat else recommendTraining"),
                "Re-entering Training after deferred absorb on forced-Wit must preserve forceStat",
            )
        }
    }

    @Nested
    @DisplayName("Sidebar fragment slot read validation")
    inner class SidebarReadHonestyFixes {
        private val r = GoddessColor.RED
        private val b = GoddessColor.BLUE
        private val y = GoddessColor.YELLOW

        @Test
        fun `M4 rejects low-res frames and wisdomReady with fewer than 8 slots`() {
            val lowRes =
                evaluateSidebarSlotRead(
                    width = 540,
                    height = 960,
                    rawSlots = List(8) { null },
                    wisdomReady = false,
                    prevObserved = false,
                    prevObservedSlots = List(8) { null },
                    sameTurn = false,
                    absorbedSince = false,
                )
            assertFalse(lowRes.slotsObserved, "Frames smaller than 720x1280 must not be marked slotsObserved")
            assertFalse(lowRes.shouldUpdateTrackedStats)

            val hiddenOnFinale =
                evaluateSidebarSlotRead(
                    width = 1080,
                    height = 1920,
                    rawSlots = List(8) { null },
                    wisdomReady = true,
                    prevObserved = true,
                    prevObservedSlots = listOf(r, b, y, r, b, y, r, b),
                    sameTurn = false,
                    absorbedSince = false,
                )
            assertFalse(hiddenOnFinale.slotsObserved, "wisdomReady with < 8 slots (e.g. hidden Finale panel) must be unobserved")
            assertFalse(hiddenOnFinale.shouldUpdateTrackedStats, "Unobserved read must preserve trackedShardStats")
        }

        @Test
        fun `M4 rejects implausible same-turn or impossible-to-clear slot drops while preserving trackedShardStats`() {
            val prevFive = listOf(r, b, y, r, b, null, null, null)
            val sameTurnDrop =
                evaluateSidebarSlotRead(
                    width = 1080,
                    height = 1920,
                    rawSlots = List(8) { null },
                    wisdomReady = false,
                    prevObserved = true,
                    prevObservedSlots = prevFive,
                    sameTurn = true,
                    absorbedSince = false,
                )
            assertFalse(sameTurnDrop.slotsObserved, "Same-turn drop without absorb must mark slots unobserved")
            assertFalse(sameTurnDrop.shouldUpdateTrackedStats)
            assertEquals(prevFive, sameTurnDrop.observedSlots, "Previous slots must be preserved for next plausibility check")

            val prevFour = listOf(r, b, y, r, null, null, null, null)
            val impossibleDropNextTurn =
                evaluateSidebarSlotRead(
                    width = 1080,
                    height = 1920,
                    rawSlots = listOf(r, b, y, null, null, null, null, null),
                    wisdomReady = false,
                    prevObserved = true,
                    prevObservedSlots = prevFour,
                    sameTurn = false,
                    absorbedSince = false,
                )
            assertFalse(impossibleDropNextTurn.slotsObserved, "4/8 cannot complete & clear in 1 turn (4+3 < 8); drop must be unobserved")
            assertFalse(impossibleDropNextTurn.shouldUpdateTrackedStats)

            // Valid clear after recorded absorb MUST be accepted.
            val afterAbsorb =
                evaluateSidebarSlotRead(
                    width = 1080,
                    height = 1920,
                    rawSlots = List(8) { null },
                    wisdomReady = false,
                    prevObserved = true,
                    prevObservedSlots = prevFive,
                    sameTurn = true,
                    absorbedSince = true,
                )
            assertTrue(afterAbsorb.slotsObserved)
            assertTrue(afterAbsorb.shouldUpdateTrackedStats)
            assertEquals(List(8) { null }, afterAbsorb.observedSlots)
        }
    }

    @Nested
    @DisplayName("P&G date pacing precedence, identity detection, and resume handling")
    inner class PgPacingAndIdentityFixes {
        @Test
        fun `only unlock establishes a zero baseline and never resets a reconciled count`() {
            val state = GrandmastersPgIdentityState()
            state.onGroupSupportObserved()
            state.onRecreationDateIconSeen()
            assertNull(state.observedPgDatesCompleted(false))
            state.onSupportEventRecognized("", "Goddess See, Goddess Do")
            assertEquals(0, state.observedPgDatesCompleted(false))
            state.onGroupEventProgressSynced(5, 3)
            state.onSupportEventRecognized("", "Goddess See, Goddess Do")
            assertEquals(3, state.observedPgDatesCompleted(false))
        }

        @Test
        fun `resume probes only an eligible Main once per career even on unreadable progress`() {
            val state = GrandmastersPgIdentityState()
            var probes = 0
            var screens = 0
            fun reconcile(fresh: Boolean = false, day: Int = 45, race: Boolean = false, icon: Boolean = true, read: Pair<Int, Int>? = 3 to 5) =
                state.reconcileResumedDates(fresh, day, race, { screens++; icon }, { probes++; read })

            reconcile() // No group identity.
            state.onGroupSupportObserved()
            reconcile(fresh = true)
            reconcile(day = 0)
            reconcile(day = GrandmastersMechanics.SUMMER_CAMP_TURNS.first())
            reconcile(race = true)
            assertEquals(0, screens)
            reconcile(icon = false)
            assertEquals(0, probes)
            assertEquals(3, reconcile())
            repeat(3) { reconcile(read = 0 to 5) }
            state.onSupportEventRecognized("", "Goddess See, Goddess Do")
            assertEquals(3, state.observedPgDatesCompleted(false))
            assertEquals(1, probes)

            state.resetForFreshCareer()
            state.onGroupSupportObserved()
            assertEquals(5, reconcile(read = 5 to 5))
            assertNull(reconcile())
            assertEquals(5, state.observedPgDatesCompleted(false))
            assertEquals(2, probes)

            for (bad in listOf(null, 3 to 7, 6 to 5, -1 to 5)) {
                state.resetForFreshCareer()
                state.onGroupSupportObserved()
                val before = probes
                reconcile(read = bad)
                repeat(3) { reconcile() }
                assertEquals(before + 1, probes)
                assertNull(state.observedPgDatesCompleted(false))
            }
            state.resetForFreshCareer()
            state.onSupportEventRecognized("", "Goddess See, Goddess Do")
            val before = probes
            reconcile()
            assertEquals(before, probes)
        }

        @Test
        fun `M5 blocks URGENT P&G date when user schedule is active, abandoned with held final, scheduled race, force racing, or injured`() {
            // Active user dating schedule must never be overridden on unpinned turns.
            assertFalse(
                shouldAllowGrandmastersUrgentPgDate(
                    isScheduleActive = true,
                    enableDatingSchedule = true,
                    allowFinalOutingNow = false,
                    pgDatesCompleted = 2,
                    pgTotalOutings = 5,
                    cachedScheduledRaceDay = false,
                    enableForceRacing = false,
                    hasNegativeStatus = false,
                    pgDateChainIncompatible = false,
                ),
            )
            // Abandoned schedule with 4/5 done and final outing still held must not open/close dialog every turn.
            assertFalse(
                shouldAllowGrandmastersUrgentPgDate(
                    isScheduleActive = false,
                    enableDatingSchedule = true,
                    allowFinalOutingNow = false,
                    pgDatesCompleted = 4,
                    pgTotalOutings = 5,
                    cachedScheduledRaceDay = false,
                    enableForceRacing = false,
                    hasNegativeStatus = false,
                    pgDateChainIncompatible = false,
                ),
            )
            // Scheduled race day, force racing, negative status, and incompatible chain must all block URGENT DATE.
            assertFalse(shouldAllowGrandmastersUrgentPgDate(false, false, true, 2, 5, cachedScheduledRaceDay = true, enableForceRacing = false, hasNegativeStatus = false, pgDateChainIncompatible = false))
            assertFalse(shouldAllowGrandmastersUrgentPgDate(false, false, true, 2, 5, cachedScheduledRaceDay = false, enableForceRacing = true, hasNegativeStatus = false, pgDateChainIncompatible = false))
            assertFalse(shouldAllowGrandmastersUrgentPgDate(false, false, true, 2, 5, cachedScheduledRaceDay = false, enableForceRacing = false, hasNegativeStatus = true, pgDateChainIncompatible = false))
            assertFalse(shouldAllowGrandmastersUrgentPgDate(false, false, true, 2, 5, cachedScheduledRaceDay = false, enableForceRacing = false, hasNegativeStatus = false, pgDateChainIncompatible = true))

            // Clean unblocked turn allows URGENT DATE.
            assertTrue(shouldAllowGrandmastersUrgentPgDate(false, false, true, 2, 5, cachedScheduledRaceDay = false, enableForceRacing = false, hasNegativeStatus = false, pgDateChainIncompatible = false))
        }

        @Test
        fun `M6 disables 5-date pacing for non-5-outing chains and distinguishes Pal-only or Team Sirius decks from P&G`() {
            // Non-5-outing date chain (e.g. Team Sirius with 7 outings) must return UNKNOWN from evaluatePgDatePacing.
            assertEquals(
                PgDatePacingStatus.UNKNOWN,
                GrandmastersPolicy.evaluatePgDatePacing(
                    turn = 60,
                    pgDatesCompleted = 2,
                    pgTotalOutings = 7,
                ),
            )

            // Pal-only deck (e.g. Tazuna/Riko/Light Hello): IconRecreationDate alone without P&G event or group support
            // must NEVER mark pgDatesUnlockedObserved = true.
            val palState = GrandmastersPgIdentityState()
            palState.onRecreationDateIconSeen()
            assertNull(palState.observedPgDatesUnlocked(recreationOutingsStarted = 0), "Pal-only IconRecreationDate must not imply P&G dates unlocked")
            assertFalse(palState.canUsePgDatingRules(), "Pal-only deck must not trigger P&G dating rules")

            // Team Sirius (group support observed, then OCR syncs 7 total outings): marks incompatible and disables P&G chase & NY +19.
            val siriusState = GrandmastersPgIdentityState()
            siriusState.onGroupSupportObserved()
            assertTrue(siriusState.pgChaseEnabled(), "Early-turn optimistic default allows IconStatBlockGroup chase before contradiction")
            siriusState.onGroupEventProgressSynced(totalOutings = 7)
            assertTrue(siriusState.pgDateChainIncompatible)
            assertFalse(siriusState.pgChaseEnabled(), "Incompatible 7-outing chain must disable P&G chase")
            assertEquals(false, siriusState.observedPgDatesUnlocked(recreationOutingsStarted = 1), "Incompatible chain must disable Classic NY +19 P&G assumption")

            // Genuine P&G deck confirmed via support events.
            val pgState = GrandmastersPgIdentityState()
            pgState.onSupportEventRecognized("Progenitors and Guides", "Goddess See, Goddess Do")
            assertTrue(pgState.pgSupportConfirmed)
            assertEquals(true, pgState.observedPgDatesUnlocked(recreationOutingsStarted = 0))
            assertTrue(pgState.canUsePgDatingRules())

            // When pgChaseEnabled == false, scoreTrainingOffer produces zero pgChaseDelta even with hasGroupSupport = true.
            val incompatibleCtx =
                GrandmastersPolicyContext(
                    turn = 30,
                    rawSlots = listOf(GoddessColor.RED, GoddessColor.BLUE),
                    slotsObserved = true,
                    goddessLevels = mapOf(GoddessColor.RED to 1, GoddessColor.BLUE to 1, GoddessColor.YELLOW to 1),
                    pgDatesUnlocked = false,
                    pgChaseEnabled = false,
                )
            val grpOpt =
                Training.TrainingOption(
                    name = StatName.SPEED,
                    statGains = mapOf(StatName.SPEED to 20),
                    failureChance = 0,
                    relationshipBars = arrayListOf(),
                    numRainbow = 0,
                    gmFragment = FragmentRead(GoddessColor.BLUE, FragmentStat.SPEED, isDouble = false),
                    hasGroupSupport = true,
                )
            val bd = GrandmastersPolicy.scoreTrainingOffer(incompatibleCtx, grpOpt)
            assertEquals(0.0, bd.pgChaseDelta, 1e-12, "Incompatible group card must receive 0.0 pgChaseDelta")
        }

        @Test
        fun `M8 never fabricates pgDatesCompleted on resumed career before partner-dialog OCR sync`() {
            val state = GrandmastersPgIdentityState()
            // Resumed career (careerLaunched = false), 1 outing started this session, OCR NOT synced -> must stay null.
            assertNull(
                state.observedPgDatesCompleted(careerLaunched = false),
                "Resumed career without OCR sync must not fabricate pgDatesCompleted from per-run counter",
            )
            // A fresh career has a known baseline. Taps do not count as progress.
            assertEquals(0, state.observedPgDatesCompleted(careerLaunched = true))
            // After OCR sync on resume -> trusted.
            state.onGroupEventProgressSynced(totalOutings = 5, completed = 3)
            assertEquals(3, state.observedPgDatesCompleted(careerLaunched = false))
            for (read in listOf(3, 2, -1, 6)) {
                state.onGroupEventProgressSynced(5, read)
                assertEquals(3, state.observedPgDatesCompleted(false))
            }
            state.resetForFreshCareer()
            for (read in 1..5) {
                state.onGroupEventProgressSynced(5, read)
                assertEquals(read, state.observedPgDatesCompleted(true))
            }
            state.resetForFreshCareer()
            assertNull(state.observedPgDatesCompleted(false))
        }

        @Test
        fun `confirmed P&G requires two consecutive incompatible outing counts to latch and recovers on 5 outings or unlock event`() {
            val state = GrandmastersPgIdentityState()
            state.onSupportEventRecognized("Progenitors and Guides", "A Moment with the Goddesses")
            assertTrue(state.pgSupportConfirmed)

            // Single noisy incompatible read does not latch incompatibility.
            state.onGroupEventProgressSynced(totalOutings = 4)
            assertFalse(state.pgDateChainIncompatible)
            assertTrue(state.canUsePgDatingRules())

            // Two consecutive incompatible reads latch incompatibility.
            state.onGroupEventProgressSynced(totalOutings = 4)
            assertTrue(state.pgDateChainIncompatible)
            assertFalse(state.canUsePgDatingRules())

            // Subsequent valid 5-outing read clears incompatibility and restores unlocked state.
            state.onGroupEventProgressSynced(totalOutings = 5)
            assertFalse(state.pgDateChainIncompatible)
            assertTrue(state.pgDatesUnlockedObserved)
            assertTrue(state.canUsePgDatingRules())

            // Even on an unconfirmed deck latched by a 7-outing read, the unlock event clears incompatibility.
            val unconfirmed = GrandmastersPgIdentityState()
            unconfirmed.onGroupEventProgressSynced(totalOutings = 7)
            assertTrue(unconfirmed.pgDateChainIncompatible)
            unconfirmed.onSupportEventRecognized("", "Goddess See, Goddess Do")
            assertFalse(unconfirmed.pgDateChainIncompatible)
            assertTrue(unconfirmed.pgDatesUnlockedObserved)
        }

        @Test
        fun `onRecreationDateStarted tracks launched 0-5 dates with total cap and unlocks compatible P&G`() {
            val state = GrandmastersPgIdentityState()
            state.onGroupSupportObserved()
            assertEquals(0, state.observedPgDatesCompleted(careerLaunched = true))
            assertFalse(state.pgDatesUnlockedObserved)

            // Non-positive outing counts are ignored.
            state.onRecreationDateStarted(outingsStarted = 0, careerLaunched = true)
            state.onRecreationDateStarted(outingsStarted = -1, careerLaunched = true)
            assertEquals(0, state.observedPgDatesCompleted(careerLaunched = true))
            assertFalse(state.pgDatesUnlockedObserved)

            // Fresh career advances 1..5 and marks unlocked.
            for (count in 1..GrandmastersMechanics.PG_DATES.size) {
                state.onRecreationDateStarted(outingsStarted = count, careerLaunched = true)
                assertEquals(count, state.observedPgDatesCompleted(careerLaunched = true))
                assertTrue(state.pgDatesUnlockedObserved)
            }

            // Additional starts cap at observed total (5).
            state.onRecreationDateStarted(outingsStarted = 6, careerLaunched = true)
            assertEquals(GrandmastersMechanics.PG_DATES.size, state.observedPgDatesCompleted(careerLaunched = true))

            // Unknown -> launched jump also caps at observed total.
            val jumped = GrandmastersPgIdentityState()
            jumped.onSupportEventRecognized("Progenitors and Guides", "A Moment with the Goddesses")
            jumped.onRecreationDateStarted(outingsStarted = 8, careerLaunched = true)
            assertEquals(GrandmastersMechanics.PG_DATES.size, jumped.observedPgDatesCompleted(careerLaunched = true))
            assertTrue(jumped.pgDatesUnlockedObserved)

            // Known confirmedDates higher than outingsStarted advances by +1 (maxOf(old + 1, outingsStarted)).
            val synced = GrandmastersPgIdentityState()
            synced.onGroupSupportObserved()
            synced.onGroupEventProgressSynced(totalOutings = 5, completed = 3)
            synced.onRecreationDateStarted(outingsStarted = 1, careerLaunched = true)
            assertEquals(4, synced.observedPgDatesCompleted(careerLaunched = true))
        }

        @Test
        fun `onRecreationDateStarted handles resumed known, resumed unknown, incompatible, and Pal-only decks`() {
            // Resumed career with unknown progress: stays null, marks unlocked if compatible.
            val resumedUnknown = GrandmastersPgIdentityState()
            resumedUnknown.onGroupSupportObserved()
            resumedUnknown.onRecreationDateStarted(outingsStarted = 1, careerLaunched = false)
            assertNull(resumedUnknown.observedPgDatesCompleted(careerLaunched = false))
            assertTrue(resumedUnknown.pgDatesUnlockedObserved)

            // Resumed career with known OCR-synced progress: increments by +1 (never trusting raw outingsStarted) and caps at total.
            val resumedKnown = GrandmastersPgIdentityState()
            resumedKnown.onGroupSupportObserved()
            resumedKnown.onGroupEventProgressSynced(totalOutings = 5, completed = 2)
            resumedKnown.onRecreationDateStarted(outingsStarted = 1, careerLaunched = false)
            assertEquals(3, resumedKnown.observedPgDatesCompleted(careerLaunched = false))
            resumedKnown.onRecreationDateStarted(outingsStarted = 5, careerLaunched = false)
            assertEquals(4, resumedKnown.observedPgDatesCompleted(careerLaunched = false))
            resumedKnown.onRecreationDateStarted(outingsStarted = 3, careerLaunched = false)
            assertEquals(5, resumedKnown.observedPgDatesCompleted(careerLaunched = false))
            resumedKnown.onRecreationDateStarted(outingsStarted = 4, careerLaunched = false)
            assertEquals(5, resumedKnown.observedPgDatesCompleted(careerLaunched = false))

            // Incompatible non-5-outing group chain (e.g. Team Sirius 7 outings): no-op.
            val incompatible = GrandmastersPgIdentityState()
            incompatible.onGroupSupportObserved()
            incompatible.onGroupEventProgressSynced(totalOutings = 7)
            assertTrue(incompatible.pgDateChainIncompatible)
            incompatible.onRecreationDateStarted(outingsStarted = 1, careerLaunched = true)
            assertNull(incompatible.observedPgDatesCompleted(careerLaunched = true))
            assertFalse(incompatible.pgDatesUnlockedObserved)

            // Single noisy non-5 total OCR read on a confirmed P&G run (below 2-read incompatible threshold) must never regress confirmedDates.
            val noisyTotal = GrandmastersPgIdentityState()
            noisyTotal.onSupportEventRecognized("Progenitors and Guides", "Goddess See, Goddess Do")
            noisyTotal.onGroupEventProgressSynced(totalOutings = 5, completed = 4)
            noisyTotal.onGroupEventProgressSynced(totalOutings = 3, completed = 1)
            assertFalse(noisyTotal.pgDateChainIncompatible)
            noisyTotal.onRecreationDateStarted(outingsStarted = 5, careerLaunched = true)
            assertEquals(4, noisyTotal.observedPgDatesCompleted(careerLaunched = true))

            // Pal-only deck (neither P&G nor group support observed): no-op.
            val palOnly = GrandmastersPgIdentityState()
            palOnly.onRecreationDateStarted(outingsStarted = 1, careerLaunched = true)
            assertNull(palOnly.observedPgDatesUnlocked(recreationOutingsStarted = 0))
            assertFalse(palOnly.pgDatesUnlockedObserved)
        }

        @Test
        fun `URGENT_DEADLINE pre-training gate enforces turn wall, mandatory and summer turns, energy 70-71, and mood`() {
            // Pacing classification remains intact (turn 34 with 0 dates is still URGENT_DEADLINE).
            assertEquals(
                PgDatePacingStatus.URGENT_DEADLINE,
                GrandmastersPolicy.evaluatePgDatePacing(turn = 34, pgDatesCompleted = 0),
            )

            // Non-URGENT_DEADLINE statuses never force pre-training even with low energy / low mood near T77.
            for (status in listOf(
                PgDatePacingStatus.UNKNOWN,
                PgDatePacingStatus.COMPLETE,
                PgDatePacingStatus.HOLD_FOR_PURE_PASSION,
                PgDatePacingStatus.ON_PACE,
                PgDatePacingStatus.BEHIND_PACE,
            )) {
                assertFalse(
                    GrandmastersPolicy.shouldForceUrgentPgDatePreTraining(
                        pacing = status,
                        turn = 75,
                        pgDatesCompleted = 4,
                        energy = 40,
                        mood = Mood.AWFUL,
                    ),
                    "Status $status must not force pre-training P&G date",
                )
            }

            // Energy boundary: 70 forces, 71 defers (far from turn wall, GREAT mood).
            assertTrue(
                GrandmastersPolicy.shouldForceUrgentPgDatePreTraining(
                    pacing = PgDatePacingStatus.URGENT_DEADLINE,
                    turn = 34,
                    pgDatesCompleted = 0,
                    energy = 70,
                    mood = Mood.GREAT,
                ),
            )
            assertFalse(
                GrandmastersPolicy.shouldForceUrgentPgDatePreTraining(
                    pacing = PgDatePacingStatus.URGENT_DEADLINE,
                    turn = 34,
                    pgDatesCompleted = 0,
                    energy = 71,
                    mood = Mood.GREAT,
                ),
            )

            // Mood boundary: GREAT defers (at energy 80, far from turn wall); below GREAT forces.
            assertFalse(
                GrandmastersPolicy.shouldForceUrgentPgDatePreTraining(
                    pacing = PgDatePacingStatus.URGENT_DEADLINE,
                    turn = 34,
                    pgDatesCompleted = 0,
                    energy = 80,
                    mood = Mood.GREAT,
                ),
            )
            for (mood in listOf(Mood.GOOD, Mood.NORMAL, Mood.BAD, Mood.AWFUL)) {
                assertTrue(
                    GrandmastersPolicy.shouldForceUrgentPgDatePreTraining(
                        pacing = PgDatePacingStatus.URGENT_DEADLINE,
                        turn = 34,
                        pgDatesCompleted = 0,
                        energy = 80,
                        mood = mood,
                    ),
                    "Mood $mood (< GREAT) must force pre-training on URGENT_DEADLINE",
                )
            }

            // Turn wall: availableTurns <= remainingDates + 2.
            // With 4/5 done (remainingDates = 1), wall is availableTurns <= 3.
            // T74 -> {74, 75, 76, 77} = 4 turns -> defer; T75 -> {75, 76, 77} = 3 turns -> force.
            assertEquals(4, GrandmastersPolicy.countAvailablePgDateTurns(turn = 74))
            assertEquals(3, GrandmastersPolicy.countAvailablePgDateTurns(turn = 75))
            assertFalse(
                GrandmastersPolicy.shouldForceUrgentPgDatePreTraining(
                    pacing = PgDatePacingStatus.URGENT_DEADLINE,
                    turn = 74,
                    pgDatesCompleted = 4,
                    energy = 80,
                    mood = Mood.GREAT,
                ),
            )
            assertTrue(
                GrandmastersPolicy.shouldForceUrgentPgDatePreTraining(
                    pacing = PgDatePacingStatus.URGENT_DEADLINE,
                    turn = 75,
                    pgDatesCompleted = 4,
                    energy = 80,
                    mood = Mood.GREAT,
                ),
            )

            // Mandatory race on T76 reduces T74..77 from 4 to 3 available turns -> hits wall and forces.
            assertEquals(3, GrandmastersPolicy.countAvailablePgDateTurns(turn = 74, mandatoryRaceTurns = setOf(76)))
            assertTrue(
                GrandmastersPolicy.shouldForceUrgentPgDatePreTraining(
                    pacing = PgDatePacingStatus.URGENT_DEADLINE,
                    turn = 74,
                    pgDatesCompleted = 4,
                    energy = 80,
                    mood = Mood.GREAT,
                    mandatoryRaceTurns = setOf(76),
                ),
            )

            // Summer camp turns (61..64) and mandatory races both reduce availableTurns.
            // T60..77 has 18 turns minus 4 Senior Summer turns (61..64) = 14 available turns.
            assertEquals(14, GrandmastersPolicy.countAvailablePgDateTurns(turn = 60))
            // With 0/5 done (remainingDates = 5), wall is availableTurns <= 7.
            val sixMandatory = setOf(65, 67, 69, 71, 73, 75) // 14 - 6 = 8 available (> 7)
            val sevenMandatory = sixMandatory + 77 // 14 - 7 = 7 available (<= 7)
            assertEquals(8, GrandmastersPolicy.countAvailablePgDateTurns(turn = 60, mandatoryRaceTurns = sixMandatory))
            assertEquals(7, GrandmastersPolicy.countAvailablePgDateTurns(turn = 60, mandatoryRaceTurns = sevenMandatory))
            assertFalse(
                GrandmastersPolicy.shouldForceUrgentPgDatePreTraining(
                    pacing = PgDatePacingStatus.URGENT_DEADLINE,
                    turn = 60,
                    pgDatesCompleted = 0,
                    energy = 80,
                    mood = Mood.GREAT,
                    mandatoryRaceTurns = sixMandatory,
                ),
            )
            assertTrue(
                GrandmastersPolicy.shouldForceUrgentPgDatePreTraining(
                    pacing = PgDatePacingStatus.URGENT_DEADLINE,
                    turn = 60,
                    pgDatesCompleted = 0,
                    energy = 80,
                    mood = Mood.GREAT,
                    mandatoryRaceTurns = sevenMandatory,
                ),
            )
        }

        @Test
        fun `Campaign and Grandmasters wire onRecreationDateStarted and URGENT_DEADLINE deferral`() {
            val campaign = findRepoFile("android/app/src/main/java/com/steve1316/uma_android_automation/bot/Campaign.kt").readText().replace("\r\n", "\n")
            assertTrue(campaign.contains("protected open fun onRecreationDateStarted(outingsStarted: Int) {}"))
            val increments = Regex("""recreationOutingsStarted\+\+\n\s*onRecreationDateStarted\(recreationOutingsStarted\)""").findAll(campaign).count()
            assertEquals(2, increments, "Both recreationOutingsStarted++ paths must immediately call onRecreationDateStarted")

            val gm = findRepoFile("android/app/src/main/java/com/steve1316/uma_android_automation/bot/campaigns/Grandmasters.kt").readText().replace("\r\n", "\n")
            val overrideBody = gm.substringAfter("override fun onRecreationDateStarted(outingsStarted: Int) {").substringBefore("override fun grandmastersPolicyContext(")
            assertTrue(overrideBody.contains("pgIdentity.onRecreationDateStarted(outingsStarted, careerLaunched = game.careerLaunched)"))
            assertTrue(overrideBody.contains("recreationChainComplete = true"))

            val shouldRecBody = gm.substringAfter("override fun shouldDoRecreationToday(sourceBitmap: Bitmap?): Boolean {").substringBefore("override fun shouldAttemptDateDuringEnergyRecovery(")
            assertTrue(shouldRecBody.contains("shouldForceUrgentPgDatePreTraining("))
            assertTrue(shouldRecBody.contains("[GRANDMASTERS] [DATE_PACING]"))
        }
    }

    @Nested
    @DisplayName("Multi-frame x2 fragment voting across tab switches")
    inner class MultiFrameX2VotingFixes {
        @Test
        fun `M7 blocks single-frame x2 false positives on 5-tab scans while accepting 2-of-4 agreeing unselected votes`() {
            // 5-tab scan: SPEED has a single unselected false-positive x2 on tab 1; STAMINA has a selected-tab false-positive x2;
            // POWER has a real x2 seen on 2 unselected frames.
            val acc = GrandmastersTrainingFragmentAccumulator()
            val tabs = StatName.entries
            tabs.forEachIndexed { tabIdx, selectedStat ->
                val frame =
                    mapOf(
                        StatName.SPEED to
                            FragmentRead(
                                GoddessColor.BLUE,
                                stat = if (selectedStat == StatName.SPEED) null else FragmentStat.SPEED,
                                isDouble = tabIdx == 1, // only 1 unselected frame -> false positive
                            ),
                        StatName.STAMINA to
                            FragmentRead(
                                GoddessColor.RED,
                                stat = if (selectedStat == StatName.STAMINA) null else FragmentStat.STAMINA,
                                isDouble = selectedStat == StatName.STAMINA, // selected-only false positive
                            ),
                        StatName.POWER to
                            FragmentRead(
                                GoddessColor.YELLOW,
                                stat = if (selectedStat == StatName.POWER) null else FragmentStat.POWER,
                                isDouble = tabIdx == 0 || tabIdx == 4, // 2 agreeing unselected frames -> real x2
                            ),
                        StatName.GUTS to
                            FragmentRead(
                                GoddessColor.BLUE,
                                stat = if (selectedStat == StatName.GUTS) null else FragmentStat.GUTS,
                                isDouble = false,
                            ),
                        StatName.WIT to
                            FragmentRead(
                                GoddessColor.RED,
                                stat = if (selectedStat == StatName.WIT) null else FragmentStat.WIT,
                                isDouble = false,
                            ),
                    )
                acc.addFrame(frame, selectedStat = selectedStat)
            }
            val resolved = acc.resolve()
            assertEquals(FragmentRead(GoddessColor.BLUE, FragmentStat.SPEED, isDouble = false), resolved[StatName.SPEED], "1/4 unselected x2 vote must be rejected")
            assertEquals(FragmentRead(GoddessColor.RED, FragmentStat.STAMINA, isDouble = false), resolved[StatName.STAMINA], "Selected-only x2 vote when unselected frames exist must be rejected")
            assertEquals(FragmentRead(GoddessColor.YELLOW, FragmentStat.POWER, isDouble = true), resolved[StatName.POWER], "2/4 agreeing unselected x2 votes must be accepted")
        }

        @Test
        fun `M7 preserves 1-of-1 unselected reads on 2-tab scans and selected-tab fallback on singleTraining`() {
            // 2-tab scan: STAMINA has 1 unselected read (x2=true) and 1 selected read (x2=false) -> 1/1 unselected wins.
            val twoTab = GrandmastersTrainingFragmentAccumulator()
            twoTab.addFrame(
                mapOf(
                    StatName.SPEED to FragmentRead(GoddessColor.BLUE, stat = null, isDouble = false),
                    StatName.STAMINA to FragmentRead(GoddessColor.RED, stat = FragmentStat.STAMINA, isDouble = true),
                ),
                selectedStat = StatName.SPEED,
            )
            twoTab.addFrame(
                mapOf(
                    StatName.SPEED to FragmentRead(GoddessColor.BLUE, stat = FragmentStat.SPEED, isDouble = false),
                    StatName.STAMINA to FragmentRead(GoddessColor.RED, stat = null, isDouble = false),
                ),
                selectedStat = StatName.STAMINA,
            )
            val resolvedTwoTab = twoTab.resolve()
            assertEquals(FragmentRead(GoddessColor.RED, FragmentStat.STAMINA, isDouble = true), resolvedTwoTab[StatName.STAMINA])
            assertEquals(FragmentRead(GoddessColor.BLUE, FragmentStat.SPEED, isDouble = false), resolvedTwoTab[StatName.SPEED])

            // 1-tab singleTraining scan: selected facility has unselectedCount == 0 -> falls back to selected-tab x2.
            val singleTab = GrandmastersTrainingFragmentAccumulator()
            singleTab.addFrame(
                mapOf(StatName.SPEED to FragmentRead(GoddessColor.BLUE, stat = null, isDouble = true)),
                selectedStat = StatName.SPEED,
            )
            assertEquals(FragmentRead(GoddessColor.BLUE, stat = null, isDouble = true), singleTab.resolve()[StatName.SPEED])
        }
    }

    @Nested
    @DisplayName("wisdomBlocking event fallback & T77 x1+P&G completion tempo")
    inner class MinorAndNitFixes {
        @Test
        fun `m1 returns null from chooseGrandmastersAncestorsEventOption when wisdomBlocking so TrainingEvent uses stat scoring`() {
            val readyCtx =
                GrandmastersPolicyContext(
                    turn = 30,
                    rawSlots = List(8) { GoddessColor.BLUE },
                    slotsObserved = true,
                    wisdomReady = true,
                )
            assertNull(
                chooseGrandmastersAncestorsEventOptionForContext(readyCtx),
                "Ready Wisdom blocks shards; event hook must return null for normal stat/SP fallback",
            )

            val activeCtx =
                GrandmastersPolicyContext(
                    turn = 30,
                    rawSlots = List(8) { null },
                    slotsObserved = true,
                    activeWisdomColor = GoddessColor.YELLOW,
                )
            assertNull(
                chooseGrandmastersAncestorsEventOptionForContext(activeCtx),
                "Active Wisdom blocks shards; event hook must return null for normal stat/SP fallback",
            )
        }

        @Test
        fun `m2 projects just-executed training fragments into Ancestors event tree and defers when training fills slot 8`() {
            val single =
                resolvePendingTrainingShardsForEvent(
                    slotsObserved = true,
                    lastSlotReadEpoch = 12L,
                    lastExecutedTrainingEpoch = 12L,
                    currentEpoch = 12L,
                    lastExecutedOffer = FragmentRead(GoddessColor.RED, FragmentStat.SPEED, isDouble = false),
                    wisdomBlocking = false,
                )
            assertEquals(listOf(GoddessColor.RED) to true, single)

            val doubled =
                resolvePendingTrainingShardsForEvent(
                    slotsObserved = true,
                    lastSlotReadEpoch = 12L,
                    lastExecutedTrainingEpoch = 12L,
                    currentEpoch = 12L,
                    lastExecutedOffer = FragmentRead(GoddessColor.YELLOW, FragmentStat.WIT, isDouble = true),
                    wisdomBlocking = false,
                )
            assertEquals(listOf(GoddessColor.YELLOW, GoddessColor.YELLOW) to true, doubled)

            // Stale training from an earlier turn or missing badge must fail safe to unknown.
            assertEquals(
                emptyList<GoddessColor>() to false,
                resolvePendingTrainingShardsForEvent(true, 12L, 11L, 12L, FragmentRead(GoddessColor.RED, null, false), false),
            )
            assertEquals(
                emptyList<GoddessColor>() to false,
                resolvePendingTrainingShardsForEvent(true, 12L, 12L, 12L, null, false),
            )

            // With 3 pre-training slots (Slot 1 = RED) + 1 just-clicked YELLOW shard = 4 slots filled,
            // the Ancestors event pick directly occupies Slot 5 (the right-half anchor). Exact simulation must run.
            val slot4Ctx =
                GrandmastersPolicyContext(
                    turn = 14,
                    rawSlots = listOf(GoddessColor.RED, GoddessColor.BLUE, GoddessColor.YELLOW, null, null, null, null, null),
                    slotsObserved = true,
                    goddessLevels = mapOf(GoddessColor.RED to 1, GoddessColor.BLUE to 0, GoddessColor.YELLOW to 0),
                )
            val simulated =
                chooseGrandmastersAncestorsEventOptionForContext(
                    ctx = slot4Ctx,
                    pendingTrainingShards = listOf(GoddessColor.YELLOW),
                    pendingTrainingShardsKnown = true,
                )
            assertNotNull(simulated)
            assertTrue(simulated!!.usedExactSimulation, "Known pending training shards must enable exact tree simulation")
            assertEquals("exact_tree_simulation", simulated.reason)

            // When 7 slots were filled before training and training adds 1 shard (completing slot 8),
            // any event shard overflows, so the hook must return null for stat/SP scoring.
            val slot7Ctx =
                GrandmastersPolicyContext(
                    turn = 30,
                    rawSlots = listOf(GoddessColor.BLUE, GoddessColor.RED, GoddessColor.YELLOW, GoddessColor.BLUE, GoddessColor.RED, GoddessColor.YELLOW, GoddessColor.BLUE, null),
                    slotsObserved = true,
                )
            assertNull(
                chooseGrandmastersAncestorsEventOptionForContext(
                    ctx = slot7Ctx,
                    pendingTrainingShards = listOf(GoddessColor.RED),
                    pendingTrainingShardsKnown = true,
                ),
                "When the just-clicked training already completes slot 8, Ancestors event should defer to stat/SP scoring",
            )
        }

        @Test
        fun `n2 awards full completion tempo credit on turn 77 when x1 plus P&G finishes the tree`() {
            // Turn 77, 6/8 slots filled (Blue locked SAME_ANCHOR so dvBase == dvPg == 0.0 -> isolates extraTempo + PG_EVENT_UTILITY).
            val ctx =
                GrandmastersPolicyContext(
                    turn = 77,
                    rawSlots = listOf(GoddessColor.BLUE, GoddessColor.RED, GoddessColor.YELLOW, GoddessColor.RED, GoddessColor.BLUE, GoddessColor.YELLOW),
                    slotsObserved = true,
                    goddessLevels = mapOf(GoddessColor.RED to 3, GoddessColor.BLUE to 3, GoddessColor.YELLOW to 3),
                    pgDatesUnlocked = true,
                    purePassionActive = true,
                )
            val option =
                Training.TrainingOption(
                    name = StatName.SPEED,
                    statGains = mapOf(StatName.SPEED to 25),
                    failureChance = 0,
                    relationshipBars = arrayListOf(),
                    numRainbow = 0,
                    gmFragment = FragmentRead(GoddessColor.RED, FragmentStat.SPEED, isDouble = false),
                    hasGroupSupport = true,
                )
            val bd = GrandmastersPolicy.scoreTrainingOffer(ctx, option)
            val wTempo = GrandmastersPolicy.fragmentTempoWeight(77)
            // baseTransition adds 1 shard leaving remainingSlots == 1; P&G adds the 8th shard and completes the tree -> (1 + 1) * wTempo + PG_EVENT_UTILITY.
            val expectedPgChase = 2.0 * wTempo + GrandmastersPolicy.PG_EVENT_UTILITY
            assertEquals(expectedPgChase, bd.pgChaseDelta, 1e-6, "T77 x1+P&G completion must award (fragmentsAdded + 1) * wTempo")

            // When all 5/5 P&G dates are complete, utility tapers from 5.0 to PG_EVENT_UTILITY_POST_DATES while preserving completion tempo.
            val bdDatesDone = GrandmastersPolicy.scoreTrainingOffer(ctx.copy(pgDatesCompleted = 5), option)
            assertEquals(2.0 * wTempo + GrandmastersPolicy.PG_EVENT_UTILITY_POST_DATES, bdDatesDone.pgChaseDelta, 1e-6)

            // When the Knowledge Tree can no longer complete on Turn 77 (e.g. only 3/8 slots filled), P&G and target deltas must zero out.
            val unreachableCtx = ctx.copy(rawSlots = listOf(GoddessColor.BLUE, GoddessColor.RED, GoddessColor.YELLOW), pgDatesCompleted = 5)
            val bdUnreachable = GrandmastersPolicy.scoreTrainingOffer(unreachableCtx, option)
            assertEquals(0.0, bdUnreachable.baseTempoDelta, 1e-6)
            assertEquals(0.0, bdUnreachable.baseGoddessTargetDelta, 1e-6)
            assertEquals(0.0, bdUnreachable.pgChaseDelta, 1e-6)
        }

        @Test
        fun `checkCampaignSpecificConditions does not run full-screen ML Kit OCR on every non-main frame`() {
            val gm = findRepoFile("android/app/src/main/java/com/steve1316/uma_android_automation/bot/campaigns/Grandmasters.kt").readText().replace("\r\n", "\n")
            val body = gm.substringAfter("override fun checkCampaignSpecificConditions(): Boolean {").substringBefore("override fun onMainScreenEntry()")
            assertFalse(body.contains("observeResult("), "checkCampaignSpecificConditions runs on every unknown/transition frame and must not invoke full-screen ML Kit OCR")
        }

        @Test
        fun `Campaign shares one high-water threshold from reset through fresh confirmation`() {
            val source = findRepoFile("android/app/src/main/java/com/steve1316/uma_android_automation/bot/Campaign.kt").readText()
            val checks = source.substringAfter("open fun performGlobalChecks(): Boolean {").substringBefore("checkConfiguredTurnStops(")
            val reset = checks.indexOf("trainee.skillPoints < effectiveThreshold")
            assertTrue(checks.indexOf("effectiveHighWaterThreshold(") in 0 until reset)
            for (call in listOf("shouldRearmGrandmastersVelocityRamp(", "decideSkillCheck(")) {
                val args = checks.substringAfter(call, "").substringBefore(")")
                assertTrue(args.contains("highWaterThreshold = effectiveThreshold"), call)
            }
            assertTrue(checks.contains("SkillCheckTrigger.HIGH_WATER && confirmHighWaterCrossing(effectiveThreshold)"))
            val confirmation = source.substringAfter("private fun confirmHighWaterCrossing(threshold: Int)").substringBefore("SkillPointConfirmation.CONFIRMED")
            assertTrue(confirmation.contains("confirmHighWater(fresh, threshold)"))
            // An aborted re-check can report no owned-chain count. It must not reuse an expired cooldown.
            val dispatch = checks.substringAfter("confirmHighWaterCrossing(effectiveThreshold)", "")
            val handle = dispatch.indexOf("handleSkillListScreen(PLAN_SKILL_POINT_CHECK, SkillCheckTrigger.HIGH_WATER)")
            assertTrue(dispatch.indexOf("gmVelocityRampLastCheckDay = date.day") in 0 until handle)
        }

        @Test
        fun `only confirmed chains count toward completion and pending non-velocity plans keep the ramp open`() {
            val plan = findRepoFile("android/app/src/main/java/com/steve1316/uma_android_automation/bot/SkillPlan.kt").readText()
            val commit = plan.substringAfter("val committed: Boolean = skillList.confirmAndExit()").substringBefore("recordSkillSpend(")
            val uncommittedBranch = commit.substringAfter("if (!serverCommitted)").substringBefore("val commitSummary =")
            assertFalse(uncommittedBranch.contains("updateGrandmastersVelocityRampState("))
            val committedBranch = commit.substringAfter("if (serverCommitted)")
            assertTrue(committedBranch.contains("confirmedObservedSkills += commitSummary.confirmedNames"))
            assertTrue(plan.contains("sessionGmVelocityChainsOwned = countDistinctVelocityChains(ownedNames, dataOf, chains)"))
            assertEquals(5, SkillPlan.GRANDMASTERS_MID_CAREER_VELOCITY_TARGET)
            val campaign = findRepoFile("android/app/src/main/java/com/steve1316/uma_android_automation/bot/Campaign.kt").readText()
            val completion = campaign.substringAfter("val ownedChains = skillPlan.sessionGmVelocityChainsOwned").substringBefore("gmVelocityRampComplete = true")
            assertTrue(completion.contains("ownedChains >= SkillPlan.GRANDMASTERS_MID_CAREER_VELOCITY_TARGET && !skillPlan.sessionGmHasPendingNonVelocityPlan"))
        }

        @Test
        fun `SkillPlan updates velocity ramp state after committing newly bought skills`() {
            val sp = findRepoFile("android/app/src/main/java/com/steve1316/uma_android_automation/bot/SkillPlan.kt").readText().replace("\r\n", "\n")
            val commitBlock = sp.substringAfter("val committed: Boolean = skillList.confirmAndExit()").substringBefore("recordSkillSpend(")
            val publishIdx = commitBlock.indexOf("finalizeSkillPlanCommit(")
            val addIdx = commitBlock.indexOf("confirmedObservedSkills += commitSummary.confirmedNames")
            val updateIdx = commitBlock.indexOf("updateGrandmastersVelocityRampState(")
            assertTrue(publishIdx in 0 until addIdx && addIdx < updateIdx, "committed buys must be finalized and merged into confirmedObservedSkills before updateGrandmastersVelocityRampState")
        }
    }
}
