package com.steve1316.uma_android_automation.bot

import com.steve1316.uma_android_automation.types.Mood
import com.steve1316.uma_android_automation.utils.FixturePng
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import java.io.File

/** A low-energy recovery that does not move the turn is reported as failed, retried once with Rest alone, then stops the run instead of looping. */
@DisplayName("Energy recovery must move the turn")
class EnergyRecoveryTest {
    private class Stopped(message: String) : RuntimeException(message)

    private class Screen(
        var outingStarts: Boolean = false,
        var restFound: Boolean = true,
        var turnMoves: Boolean? = false,
        var raceDay: Boolean = false,
    ) {
        val calls = mutableListOf<String>()
        val warnings = mutableListOf<String>()

        fun recover(day: Int, unmoved: UnmovedEnergyRecoveries): Boolean =
            recoverEnergyAndConfirmTurn(
                day = day,
                unmoved = unmoved,
                tryOuting = {
                    calls += "outing"
                    outingStarts
                },
                rest = {
                    calls += "rest"
                    restFound
                },
                raceDay = { raceDay },
                turnMoved = {
                    calls += "turnMoved"
                    turnMoves
                },
                warn = { warnings += it },
                reopenFrozenGame = { false },
                stop = { throw Stopped(it) },
            )
    }

    @Nested
    @DisplayName("the decision")
    inner class Decision {
        @Test
        fun `an outing back-out followed by Rest on an unchanged screen is not a success`() {
            val screen = Screen(outingStarts = false, turnMoves = false)
            val unmoved = UnmovedEnergyRecoveries()
            assertFalse(screen.recover(30, unmoved))
            assertEquals(listOf("outing", "rest", "turnMoved"), screen.calls)
            assertEquals(1, unmoved.on(30))
            assertTrue(screen.warnings.single().contains("unchanged"))
        }

        @Test
        fun `a second try on the same date skips the outing and goes straight to Rest`() {
            val screen = Screen(turnMoves = false)
            val unmoved = UnmovedEnergyRecoveries()
            screen.recover(30, unmoved)
            screen.calls.clear()
            screen.turnMoves = true
            assertTrue(screen.recover(30, unmoved))
            assertEquals(listOf("rest", "turnMoved"), screen.calls)
        }

        @Test
        fun `a second unmoved recovery on the same date stops the run instead of looping`() {
            val screen = Screen(turnMoves = false)
            val unmoved = UnmovedEnergyRecoveries()
            assertFalse(screen.recover(30, unmoved))
            val stop = assertThrows(Stopped::class.java) { screen.recover(30, unmoved) }
            assertTrue(stop.message!!.contains("turn 30"))
            assertFalse(screen.calls.drop(3).contains("outing"))
        }

        @Test
        fun `a missing Rest button on an unchanged screen counts as unmoved, and the second one stops`() {
            val screen = Screen(restFound = false)
            val unmoved = UnmovedEnergyRecoveries()
            assertFalse(screen.recover(30, unmoved))
            assertEquals(listOf("outing", "rest", "turnMoved"), screen.calls)
            assertThrows(Stopped::class.java) { screen.recover(30, unmoved) }
        }

        @Test
        fun `an outing that read as not started but opened its event is a move, not a missing Rest`() {
            // Live t43, t52, t57: "Popup still open ... Treating the date as completed", no Rest button, then the Light Hello event.
            val screen = Screen(outingStarts = false, restFound = false, turnMoves = true)
            val unmoved = UnmovedEnergyRecoveries()
            assertTrue(screen.recover(43, unmoved))
            assertEquals(0, unmoved.on(43))
            assertTrue(screen.warnings.isEmpty())
        }

        @Test
        fun `a missing Rest button on a race day does not look at the turn, and a repeat on the same turn is bounded`() {
            val screen = Screen(restFound = false, raceDay = true)
            val unmoved = UnmovedEnergyRecoveries()
            assertFalse(screen.recover(43, unmoved))
            assertFalse("turnMoved" in screen.calls)
            assertTrue(screen.warnings.first().contains("race day"))
            // A ribbon the turn-start read keeps missing would send the bot back here; the third time stops instead of looping.
            assertFalse(screen.recover(43, unmoved))
            assertThrows(Stopped::class.java) { screen.recover(43, unmoved) }
        }

        @Test
        fun `a declined outing keeps the energy proof, so a dropped Rest after it is proven unmoved, not unconfirmed`() {
            val unmoved = UnmovedEnergyRecoveries()
            var mainScreenChecked = false
            val started = outingStarted(handlerStarted = false) {
                mainScreenChecked = true
                true
            }
            assertFalse(started)
            assertTrue(mainScreenChecked)
            val baseline = 20.takeUnless { started }
            val moved =
                recoverEnergyAndConfirmTurn(
                    day = 12,
                    unmoved = unmoved,
                    tryOuting = { false },
                    rest = { true },
                    raceDay = { false },
                    turnMoved = { confirmTurnMoved(12, baseline, Mood.NORMAL, read = { TurnScreen(mainScreen = true, day = 12, energy = 20) }, wait = {}) },
                    warn = {},
                    reopenFrozenGame = { false },
                    stop = { throw Stopped(it) },
                )
            assertFalse(moved, "proven unmoved returns false; with the baseline dropped it read as unconfirmed (true)")
        }

        @Test
        fun `an outing counts as started when the handler says so or when its event hides the main screen`() {
            assertTrue(outingStarted(handlerStarted = true) { error("not asked when the handler started it") })
            assertTrue(outingStarted(handlerStarted = false) { false })
            assertFalse(outingStarted(handlerStarted = false) { true })
        }

        @Test
        fun `a started outing or Rest that moves the turn succeeds and counts nothing`() {
            val unmoved = UnmovedEnergyRecoveries()
            val outing = Screen(outingStarts = true, turnMoves = true)
            assertTrue(outing.recover(30, unmoved))
            assertEquals(listOf("outing", "turnMoved"), outing.calls)
            assertTrue(Screen(turnMoves = true).recover(30, unmoved))
            assertEquals(0, unmoved.on(30))
        }

        @Test
        fun `an unconfirmed recovery does not count as a turn advance, skips the outing next, and the third one in a row stops`() {
            val screen = Screen(turnMoves = null)
            val unmoved = UnmovedEnergyRecoveries()
            assertFalse(screen.recover(30, unmoved))
            assertTrue(screen.warnings.single().contains("could not be confirmed"))
            screen.calls.clear()
            assertFalse(screen.recover(30, unmoved))
            assertEquals(listOf("rest", "turnMoved"), screen.calls)
            val stop = assertThrows(Stopped::class.java) { screen.recover(30, unmoved) }
            assertTrue(stop.message!!.contains("after 3 tries"))
        }

        @Test
        fun `one unconfirmed and one unchanged recovery do not stop yet, a third try does`() {
            val screen = Screen(turnMoves = null)
            val unmoved = UnmovedEnergyRecoveries()
            assertFalse(screen.recover(30, unmoved))
            screen.turnMoves = false
            assertFalse(screen.recover(30, unmoved))
            screen.turnMoves = null
            assertThrows(Stopped::class.java) { screen.recover(30, unmoved) }
        }

        @Test
        fun `a proven move or an executed training ends the run of failures, on the same date too`() {
            val screen = Screen(turnMoves = false)
            val unmoved = UnmovedEnergyRecoveries()
            screen.recover(30, unmoved)
            screen.turnMoves = true
            assertTrue(screen.recover(30, unmoved))
            assertEquals(0, unmoved.on(30))
            screen.turnMoves = false
            screen.recover(30, unmoved)
            unmoved.clear()
            screen.calls.clear()
            assertFalse(screen.recover(30, unmoved))
            assertEquals(listOf("outing", "rest", "turnMoved"), screen.calls)
        }

        @Test
        fun `an untapped recovery whose turn change is unconfirmed returns false so it never counts as a turn advance`() {
            val screen = Screen(outingStarts = false, restFound = false, turnMoves = null)
            val unmoved = UnmovedEnergyRecoveries()
            assertFalse(screen.recover(12, unmoved), "neither outing nor Rest was tapped and move was unconfirmed")
            assertEquals(listOf("outing", "rest", "turnMoved"), screen.calls)
            assertEquals(1, unmoved.on(12))
        }

        @Test
        fun `Rest tapped with confirmation dialog still open does not advance turn or arm pre-debut backtracker`() {
            val backtracker = InexactPreDebutStopBacktracker()
            val latch = CareerStateTurnLatch { backtracker.noteTurnAdvanced() }
            backtracker.noteInexactPreDebutObserved()
            val unmoved = UnmovedEnergyRecoveries()
            val moved =
                recoverEnergyAndConfirmTurn(
                    day = 12,
                    unmoved = unmoved,
                    tryOuting = { false },
                    rest = { true },
                    raceDay = { false },
                    turnMoved = {
                        confirmTurnMoved(
                            day = 12,
                            energyBefore = 40,
                            moodBefore = null,
                            read = { TurnScreen(mainScreen = false, dialog = true) },
                            wait = {},
                        )
                    },
                    warn = {},
                    reopenFrozenGame = { false },
                    stop = { throw Stopped(it) },
                )
            latch.armForNewTurnIf(moved)
            assertFalse(moved, "an open Rest confirmation dialog after missed OK taps must not report a turn advance")
            assertEquals(0, backtracker.priorObservedTurns(), "unconfirmed Rest must not arm pre-debut turn tracking")
            assertEquals(1, unmoved.on(12))
        }

        @Test
        fun `a new date starts the count again`() {
            val screen = Screen(turnMoves = false)
            val unmoved = UnmovedEnergyRecoveries()
            screen.recover(30, unmoved)
            screen.calls.clear()
            assertFalse(screen.recover(31, unmoved))
            assertEquals(listOf("outing", "rest", "turnMoved"), screen.calls)
            assertEquals(1, unmoved.on(31))
            assertEquals(1, unmoved.on(30), "an earlier date is not a new turn")
        }
    }

    @Nested
    @DisplayName("the turn check")
    inner class TurnCheck {
        private fun check(
            vararg screens: TurnScreen,
            day: Int = 30,
            energyBefore: Int? = 20,
            moodBefore: Mood? = Mood.NORMAL,
        ): Pair<Boolean?, Int> {
            var reads = 0
            var waits = 0
            val result = confirmTurnMoved(day, energyBefore, moodBefore, read = { screens[minOf(reads++, screens.size - 1)] }, wait = { waits++ })
            assertEquals(reads - 1, waits, "one wait between reads")
            return result to reads
        }

        private val unchanged = TurnScreen(mainScreen = true, day = 30, energy = 21)
        private val transition = TurnScreen(mainScreen = false)

        @Test
        fun `a later date, a training event or risen energy is a moved turn`() {
            assertEquals(true to 1, check(TurnScreen(mainScreen = true, day = 31, energy = 20)))
            assertEquals(true to 1, check(TurnScreen(mainScreen = false, trainingEvent = true)))
            assertEquals(true to 1, check(TurnScreen(mainScreen = true, day = 30, energy = 50)))
            assertEquals(true to 3, check(transition, transition, TurnScreen(mainScreen = true, day = 31)))
        }

        @Test
        fun `energy that did not rise on every read is an unmoved turn, after every read`() {
            assertEquals(false to TURN_CHECK_UNCHANGED_READS, check(unchanged))
            assertEquals(true to 2, check(unchanged, TurnScreen(mainScreen = true, day = 30, energy = 52)))
        }

        @Test
        fun `an event takes precedence over a dialog on the same read, and a dialog alone ends the poll`() {
            assertEquals(true to 1, check(TurnScreen(mainScreen = false, eventScene = true, dialog = true)))
            assertEquals(null to 1, check(TurnScreen(mainScreen = false, trainingEvent = false, eventScene = false, dialog = true)))
        }

        @Test
        fun `without a pre-tap mood a mood read proves nothing`() {
            val betterMood = TurnScreen(mainScreen = true, day = 12, energy = 20, mood = Mood.GREAT)
            assertEquals(null to TURN_CHECK_MAX_READS, check(betterMood, day = 12, energyBefore = null, moodBefore = null))
        }

        @Test
        fun `unchanged reads count only in a row on a settled main screen`() {
            assertEquals(null to TURN_CHECK_MAX_READS, check(unchanged, transition, unchanged, transition, unchanged, transition))
            assertEquals(false to 5, check(unchanged, transition, unchanged, unchanged, unchanged))
            assertEquals(null to TURN_CHECK_MAX_READS, check(unchanged, unchanged, transition))
        }

        @Test
        fun `a dialog left open is not proof the turn moved, and waiting longer cannot settle it`() {
            assertEquals(null to 1, check(TurnScreen(mainScreen = false, dialog = true)))
        }

        @Test
        fun `a transition is waited out until the screen settles`() {
            // Live t18: a Rest's connection wait and result scene outlasted the old four reads.
            val settled = check(transition, transition, transition, transition, transition, transition, TurnScreen(mainScreen = true, day = 31, energy = 96))
            assertEquals(true to 7, settled)
            assertEquals(null to TURN_CHECK_MAX_READS, check(transition))
        }

        @Test
        fun `an event cutscene after the tap is a moved turn`() {
            // Live t18, t22, t64: the Rest led to an event cutscene that only the main loop advances.
            assertEquals(true to 3, check(transition, transition, TurnScreen(mainScreen = false, eventScene = true)))
        }

        @Test
        fun `an outing is judged by mood, date or its event, never by energy`() {
            val sameEnergy = TurnScreen(mainScreen = true, day = 12, energy = 20, mood = Mood.NORMAL)
            assertEquals(null to TURN_CHECK_MAX_READS, check(sameEnergy, day = 12, energyBefore = null))
            assertEquals(true to 1, check(TurnScreen(mainScreen = true, day = 12, energy = 20, mood = Mood.GOOD), day = 12, energyBefore = null))
        }

        @Test
        fun `the same date with an unreadable energy bar proves nothing either way`() {
            assertEquals(null to TURN_CHECK_MAX_READS, check(TurnScreen(mainScreen = true, day = 30)))
            assertEquals(null to TURN_CHECK_MAX_READS, check(unchanged, energyBefore = null))
            assertEquals(null to TURN_CHECK_MAX_READS, check(unchanged, transition))
        }

        @Test
        fun `a backward date or a read fallback is not a move`() {
            // Turn 74 or 75 whose finale read fails comes back as 73.
            assertEquals(false to TURN_CHECK_UNCHANGED_READS, check(TurnScreen(mainScreen = true, day = 73, energy = 20), day = 74))
            // A failed pre-debut turns-left read comes back as 12.
            assertEquals(false to TURN_CHECK_UNCHANGED_READS, check(TurnScreen(mainScreen = true, day = 12, energy = 20), day = 5))
            assertEquals(null to TURN_CHECK_MAX_READS, check(TurnScreen(mainScreen = true, day = 73), day = 72))
        }
    }

    @Nested
    @DisplayName("a date read that cannot see the turn change")
    inner class StuckDate {
        /** Real turns on a screen whose date read never changes: each Rest that lands raises the energy bar by [restGain]. */
        private fun restsInARow(
            stuckDay: Int,
            rests: Int,
            restGain: Int,
            energyBeforeRest: Int = 5,
        ): List<Boolean> {
            val unmoved = UnmovedEnergyRecoveries()
            var energy = 0
            return (1..rests).map {
                // Each real turn between the rests spends energy again (a low-energy turn is why the bot rests).
                energy = energyBeforeRest
                val before = energy
                recoverEnergyAndConfirmTurn(
                    day = stuckDay,
                    unmoved = unmoved,
                    tryOuting = { false },
                    rest = {
                        energy = (energy + restGain).coerceAtMost(100)
                        true
                    },
                    raceDay = { false },
                    turnMoved = { confirmTurnMoved(stuckDay, before, null, read = { TurnScreen(mainScreen = true, day = stuckDay, energy = energy) }, wait = {}) },
                    warn = {},
                    reopenFrozenGame = { false },
                    stop = { throw Stopped(it) },
                )
            }
        }

        @Test
        fun `Grand Concert pre-debut, where every turn reads as 12, never stops on rests that land`() {
            assertEquals(List(5) { true }, restsInARow(stuckDay = 12, rests = 5, restGain = 30))
        }

        @Test
        fun `a finale read stuck on its default 73 never stops on rests that land`() {
            assertEquals(List(3) { true }, restsInARow(stuckDay = 73, rests = 3, restGain = 30))
        }

        @Test
        fun `on a stuck date, Rest taps that never land still stop`() {
            assertThrows(Stopped::class.java) { restsInARow(stuckDay = 12, rests = 2, restGain = 0) }
        }

        @Test
        fun `on a stuck date, two Rests that land on a nearly full bar do not stop`() {
            // 95 to 100 cannot show the proof margin, so each Rest is unconfirmed (does not count as a proven turn advance), never proven unmoved.
            assertEquals(List(2) { false }, restsInARow(stuckDay = 12, rests = 2, restGain = 30, energyBeforeRest = 95))
        }

        @Test
        fun `a read flipping to a fallback date and back does not reset the bound`() {
            val screen = Screen(turnMoves = false)
            val unmoved = UnmovedEnergyRecoveries()
            assertFalse(screen.recover(5, unmoved))
            assertEquals(1, unmoved.on(12), "a fallback 12 is not a later turn")
            assertThrows(Stopped::class.java) { screen.recover(12, unmoved) }

            val unconfirmed = Screen(turnMoves = null)
            val bound = UnmovedEnergyRecoveries()
            unconfirmed.recover(5, bound)
            unconfirmed.recover(12, bound)
            assertThrows(Stopped::class.java) { unconfirmed.recover(5, bound) }
        }
    }

    @Nested
    @DisplayName("the campaign wiring")
    inner class Wiring {
        private val body by lazy {
            val campaign = sourceFile("bot/Campaign.kt").readText().replace("\r\n", "\n")
            val start = campaign.indexOf("open fun recoverEnergy(")
            campaign.substring(start, campaign.indexOf("\n    }\n", start))
        }

        @Test
        fun `Rest is found on a fresh capture after the outing popup backs out`() {
            val backOut = body.indexOf("bitmap = game.imageUtils.getSourceBitmap()")
            assertTrue(backOut > body.indexOf("handleRecreationDate("), "the recapture follows the outing attempt")
            assertTrue(body.indexOf("game.waitForLoading()") in body.indexOf("handleRecreationDate(") until backOut, "it waits for the popup to close first")
            assertTrue(body.contains("ButtonRest.click(game.imageUtils, sourceBitmap = bitmap)"))
            assertFalse(body.contains("sourceBitmap = sourceBitmap"), "nothing is found on the pre-popup capture")
        }

        @Test
        fun `a recreation date that cannot start is closed and not reopened on the same turn`() {
            val campaign = sourceFile("bot/Campaign.kt").readText().replace("\r\n", "\n")
            val handler = campaign.indexOf("open fun handleRecreationDate(")
            val failed = campaign.indexOf("Failed to find a way to start the recreation date", handler)
            assertTrue(failed > handler)
            // The open popup would take the next Rest tap as a backdrop tap.
            val branch = campaign.substring(failed, campaign.indexOf("\n                }\n", failed))
            assertTrue(branch.contains("if (!ButtonCancel.click("), "the branch closes the popup and knows when it could not")
            assertTrue(branch.contains("MessageLog.w("), "a missing Cancel is named in the log")
            assertTrue(branch.contains("recreationAttemptFailedThisTurn = true"), "the branch latches the failure for the turn")

            fun body(function: String): String {
                val start = campaign.indexOf(function)
                return campaign.substring(start, campaign.indexOf("\n    }\n", start))
            }

            fun dateGuard(function: String): String = body(function).lines().single { it.contains("IconRecreationDate.check(") }
            val energyGuard = dateGuard("open fun recoverEnergy(")
            assertTrue(energyGuard.contains("|| recreationAttemptFailedThisTurn ||"), "energy recovery skips the failed date")
            assertTrue(dateGuard("open fun recoverMood(").contains("!recreationAttemptFailedThisTurn"), "mood recovery skips the failed date")

            // The same mood pass falls through to the trainee recreation instead of reporting a recovery after the Cancel.
            val mood = body("open fun recoverMood(")
            val traineeBranch = mood.indexOf("} else", mood.indexOf("Successfully recovered mood via recreation date"))
            assertTrue(mood.substring(traineeBranch, mood.indexOf('\n', traineeBranch)).contains("recreationAttemptFailedThisTurn"))
            // That tap waits out the popup's close and finds Recreation on a fresh capture, and the log does not call a failed date completed.
            val recreationTap = mood.indexOf("recreationButtons.none { it.click(game.imageUtils")
            assertTrue(mood.indexOf("game.wait(game.dialogWaitDelay)", traineeBranch) in traineeBranch until recreationTap, "it settles before the tap")
            assertTrue(mood.indexOf("game.imageUtils.getSourceBitmap()", traineeBranch) in traineeBranch until recreationTap, "it taps on a fresh capture")
            assertFalse(mood.substring(recreationTap, mood.indexOf('\n', recreationTap)).contains("sourceBitmap = sourceBitmap"))
            assertTrue(mood.substring(traineeBranch).contains("could not be started"), "a failed date is named as such")

            // Partner selection via ScrollList must also verify a row was actually tapped and latch
            // recreationAttemptFailedThisTurn before cancelling, so an empty scan backs out cleanly
            // instead of leaving the dialog open or looping recoverMood to the same-turn cap.
            val partnerBranch = campaign.substring(campaign.indexOf("IconRecreationDateOpen.click(", handler), failed)
            assertTrue(partnerBranch.contains("var dateRowTapped = false"))
            assertTrue(partnerBranch.contains("dateRowTapped = true"))
            assertTrue(partnerBranch.contains("if (bResult && dateRowTapped)"), "empty ScrollList pass must never report a started date")
            val partnerFailure = partnerBranch.substringAfter("Failed to find any date progress labels in the partner selection dialog.")
            assertTrue(partnerFailure.contains("recreationAttemptFailedThisTurn = true"), "empty partner selection must latch failure for recoverMood fallback")
            assertTrue(partnerFailure.contains("cancelPartnerDialog()"))
            val missingTraineeFailure = partnerBranch.substringAfter("Could not find the trainee recreation option.").substringBefore("} else {")
            assertTrue(missingTraineeFailure.contains("recreationAttemptFailedThisTurn = true"), "missing trainee option must latch failure for recoverMood fallback")

            // Closing Choose Recreation Partner returns to the outer Recreation popup; cancelPartnerDialog
            // must also dismiss that outer popup when the trainee row is still visible, or recoverEnergy
            // misses Rest and DialogHandler spends the turn on a normal trainee recreation instead.
            val cancelHelper =
                campaign.substring(
                    campaign.indexOf("private fun cancelPartnerDialog(): Boolean"),
                    campaign.indexOf("protected fun allowFinalOutingNow()"),
                )
            assertTrue(cancelHelper.contains("dismissPartnerDialog("), "cancelPartnerDialog delegates to dismissPartnerDialog")
            assertTrue(cancelHelper.contains("ButtonCancel.click(game.imageUtils, tries = 3)"), "cancels through ButtonCancel with retries")
            assertTrue(cancelHelper.contains("game.wait(game.dialogWaitDelay)"), "waits for close animation before re-checking")
            assertTrue(cancelHelper.contains("LabelRecreationUmamusume.check("), "checks whether the outer Recreation popup is still visible")
            assertTrue(cancelHelper.contains("isPartnerPickerOpen ="), "verifies Choose Recreation Partner actually closed")

            val openPartnerDialogCase =
                campaign.substringAfter("\"choose_recreation_partner\" -> {").substringBefore("\"continue_career\" -> {")
            assertTrue(
                openPartnerDialogCase.contains("cancelPartnerDialogConfirmed()"),
                "Campaign.handleDialogs must close both layers via cancelPartnerDialogConfirmed so tryHandleAllDialogs never hits Recreation",
            )
            assertFalse(
                openPartnerDialogCase.contains("result.dialog.close("),
                "single-layer dialog.close would expose the outer Recreation popup to DialogHandler",
            )
        }

        @Test
        fun `dismissPartnerDialog retries a dropped first or second Cancel until the Main screen returns`() {
            // Simulate a dropped first Cancel (partner picker stays open on try 1) AND a missed
            // second Cancel (outer Recreation stays open on try 1) before both close cleanly.
            var dialogDepth = 2
            var firstLayerDrops = 1
            var outerLayerDrops = 1
            var cancels = 0

            val started =
                dismissPartnerDialog(
                    clickCancel = {
                        cancels++
                        when (dialogDepth) {
                            2 -> {
                                if (firstLayerDrops > 0) {
                                    firstLayerDrops--
                                    false
                                } else {
                                    dialogDepth = 1
                                    true
                                }
                            }
                            1 -> {
                                if (outerLayerDrops > 0) {
                                    outerLayerDrops--
                                    true // tap fired mid-animation and dropped
                                } else {
                                    dialogDepth = 0
                                    true
                                }
                            }
                            else -> true
                        }
                    },
                    waitAfterCancel = {},
                    isOuterRecreationOpen = { dialogDepth == 1 },
                    isPartnerPickerOpen = { dialogDepth == 2 },
                )

            assertFalse(started)
            assertEquals(0, dialogDepth, "both layers close despite dropped Cancel taps on each layer")
            assertEquals(4, cancels, "two tries for partner picker plus two tries for outer Recreation")
        }

        @Test
        fun `dismissPartnerDialog bounds retries when Cancel can never close a stuck dialog`() {
            var cancels = 0
            assertFalse(
                dismissPartnerDialog(
                    clickCancel = {
                        cancels++
                        false
                    },
                    waitAfterCancel = {},
                    isOuterRecreationOpen = { true },
                    isPartnerPickerOpen = { true },
                ),
            )
            assertEquals(MAX_PARTNER_DIALOG_CANCEL_ATTEMPTS * 2, cancels)
        }

        @Test
        fun `dismissPartnerDialog closes the outer Recreation popup so energy recovery reaches Rest instead of trainee recreation`() {
            // 2 = Choose Recreation Partner, 1 = outer Recreation popup (trainee row visible), 0 = Main screen.
            var dialogDepth = 2
            var cancels = 0
            var waits = 0
            var restTapped = false
            val warnings = mutableListOf<String>()

            val recovered =
                recoverEnergyAndConfirmTurn(
                    day = 60,
                    unmoved = UnmovedEnergyRecoveries(),
                    tryOuting = {
                        dismissPartnerDialog(
                            clickCancel = {
                                cancels++
                                if (dialogDepth > 0) dialogDepth--
                                true
                            },
                            waitAfterCancel = { waits++ },
                            isOuterRecreationOpen = { dialogDepth == 1 },
                        )
                    },
                    rest = {
                        if (dialogDepth == 0) {
                            restTapped = true
                            true
                        } else {
                            false
                        }
                    },
                    raceDay = { false },
                    turnMoved = {
                        confirmTurnMoved(
                            day = 60,
                            energyBefore = 25,
                            moodBefore = Mood.GREAT,
                            read = {
                                if (dialogDepth > 0) {
                                    TurnScreen(mainScreen = false, dialog = true)
                                } else {
                                    TurnScreen(mainScreen = true, day = 61, energy = 75, mood = Mood.GREAT)
                                }
                            },
                            wait = {},
                        )
                    },
                    warn = { warnings.add(it) },
                    reopenFrozenGame = { false },
                    stop = { throw AssertionError("unexpected stop: $it") },
                )

            assertTrue(recovered, "energy recovery completes cleanly via Rest after closing both dialogs")
            assertEquals(0, dialogDepth, "both inner partner picker and outer Recreation popup are closed")
            assertEquals(2, cancels, "Cancel is tapped twice when the outer Recreation popup stays open")
            assertEquals(2, waits)
            assertTrue(restTapped, "Rest runs on the Main screen instead of missing and leaving DialogHandler to run Recreation")
            assertTrue(warnings.isEmpty(), "no unconfirmed-recovery warning when Main screen is restored before Rest")
        }

        @Test
        fun `recovery dialog confirmed later by DialogHandler reconciles turn state once and skips failed or closed attempts`() {
            // Tick 1: recoverEnergy misses Rest OK and leaves the Rest dialog open; unmovedEnergyRecoveries counts 1.
            val unmoved = UnmovedEnergyRecoveries()
            val tick1Recovered =
                recoverEnergyAndConfirmTurn(
                    day = 18,
                    unmoved = unmoved,
                    tryOuting = { false },
                    rest = { true },
                    raceDay = { false },
                    turnMoved = { false },
                    warn = {},
                    reopenFrozenGame = { false },
                    stop = { throw AssertionError("unexpected stop: $it") },
                )
            assertFalse(tick1Recovered)

            // Tick 2: DialogHandler handles "rest" via handleRecoveryDialogAction and loop exits cleanly on NoDialogDetected.
            var lastConfirmed: String? = null
            var restOpen = true
            val reconciled = mutableListOf<String>()
            val grandConcertMoves = mutableListOf<Int>()
            val cycle = GrandConcertCycle(onStepMoved = { grandConcertMoves.add(1) })
            val backtracker = InexactPreDebutStopBacktracker()
            val latch = CareerStateTurnLatch { backtracker.noteTurnAdvanced() }
            latch.markTracerWindowOpened()

            val handled =
                runHandleAllDialogsLoop(
                    timeoutMs = 5000,
                    handleOne = {
                        if (restOpen) {
                            lastConfirmed =
                                handleRecoveryDialogAction(
                                    dialogName = "rest",
                                    hasTraineeRow = { false },
                                    clickTraineeRow = { false },
                                    clickCheckbox = { true },
                                    clickOk = {
                                        restOpen = false
                                        true
                                    },
                                    clickClose = { false },
                                    waitForLoading = {},
                                )
                            DialogHandlerResult.Handled(com.steve1316.uma_android_automation.components.DialogRest)
                        } else {
                            DialogHandlerResult.NoDialogDetected
                        }
                    },
                    consumeConfirmedRecoveryDialogName = {
                        val value = lastConfirmed
                        lastConfirmed = null
                        value
                    },
                    onRecoveryDialogCompletedTurn = { dialogName ->
                        reconciled.add(dialogName)
                        latch.armForNewTurn()
                        unmoved.clear()
                        cycle.noteTurnAdvanced(cycle.visitTurn(18))
                    },
                )

            assertTrue(handled)
            assertEquals(listOf("rest"), reconciled, "confirmed rest dialog must reconcile exactly once")
            assertEquals(1, backtracker.priorObservedTurns(), "pre-debut backtracker must count the completed rest turn")
            assertEquals(1, grandConcertMoves.size, "Grand Concert cycle must fire onStepMoved once")
            assertEquals(19, cycle.visitTurn(18), "Grand Concert visitTurn must advance to turn 19")

            // Negative case 1: Rest OK fails -> dialog closes or times out without confirmation -> never reconciles.
            var failedConfirmed: String? = null
            var failRound = 0
            val failedReconciled = mutableListOf<String>()
            runHandleAllDialogsLoop(
                timeoutMs = 5000,
                handleOne = {
                    if (failRound++ == 0) {
                        failedConfirmed =
                            handleRecoveryDialogAction(
                                dialogName = "rest",
                                hasTraineeRow = { false },
                                clickTraineeRow = { false },
                                clickCheckbox = { true },
                                clickOk = { false },
                                clickClose = { false },
                                waitForLoading = {},
                            )
                        DialogHandlerResult.Handled(com.steve1316.uma_android_automation.components.DialogRest)
                    } else {
                        DialogHandlerResult.NoDialogDetected
                    }
                },
                consumeConfirmedRecoveryDialogName = {
                    val value = failedConfirmed
                    failedConfirmed = null
                    value
                },
                onRecoveryDialogCompletedTurn = { failedReconciled.add(it) },
            )
            assertTrue(failedReconciled.isEmpty(), "failed Rest OK tap must never reconcile a turn advance")

            // Negative case 2: Recreation trainee row click fails and falls back to dialog.close() -> never reconciles.
            var closedInsteadOfConfirmed = false
            val closedResult =
                handleRecoveryDialogAction(
                    dialogName = "recreation",
                    hasTraineeRow = { true },
                    clickTraineeRow = { false },
                    clickCheckbox = { false },
                    clickOk = { false },
                    clickClose = {
                        closedInsteadOfConfirmed = true
                        true
                    },
                    waitForLoading = {},
                )
            assertTrue(closedInsteadOfConfirmed)
            assertEquals(null, closedResult, "closing Recreation after failed trainee tap must not mark a turn advance")

            // Negative case 3: timeout before NoDialogDetected -> dialog may still be open -> never reconciles.
            var clock = 0L
            val timedOutReconciled = mutableListOf<String>()
            runHandleAllDialogsLoop(
                timeoutMs = 100,
                nowMs = { clock },
                handleOne = {
                    clock += 200L
                    DialogHandlerResult.Handled(com.steve1316.uma_android_automation.components.DialogRest)
                },
                consumeConfirmedRecoveryDialogName = { "rest" },
                onRecoveryDialogCompletedTurn = { timedOutReconciled.add(it) },
            )
            assertTrue(timedOutReconciled.isEmpty(), "dialog loop timeout must not reconcile an unclosed dialog")

            // Verify production wiring across Campaign, GrandConcert, and Trackblazer.
            val campaignSrc = sourceFile("bot/Campaign.kt").readText().replace("\r\n", "\n")
            val gcSrc = sourceFile("bot/campaigns/GrandConcert.kt").readText().replace("\r\n", "\n")
            val tbSrc = sourceFile("bot/campaigns/Trackblazer.kt").readText().replace("\r\n", "\n")
            assertTrue(campaignSrc.contains("override fun onRecoveryDialogCompletedTurn(dialogName: String)"))
            assertTrue(gcSrc.contains("override fun onRecoveryDialogCompletedTurn(dialogName: String)"))
            assertTrue(tbSrc.contains("override fun onRecoveryDialogCompletedTurn(dialogName: String)"))
        }

        @Test
        fun `dialog recovery reconciliation requires visual dialog banner closed and survives timeout or unhandled dialog without double-firing`() {
            // 1. Dispatch confirmed rest, then OCR fails while dialog banner is still visible -> no premature advance.
            val ocrPending = PendingRecoveryDialog()
            val ocrReconciled = mutableListOf<String>()
            var bannerVisible = true
            var ocrCall = 0
            runHandleAllDialogsLoop(
                timeoutMs = 5000,
                handleOne = {
                    if (ocrCall++ == 0) {
                        DialogHandlerResult.Handled(com.steve1316.uma_android_automation.components.DialogRest)
                    } else {
                        DialogHandlerResult.NoDialogDetected
                    }
                },
                consumeConfirmedRecoveryDialogName = { if (ocrCall == 1) "rest" else null },
                isDialogBannerVisible = { bannerVisible },
                pendingState = ocrPending,
                onRecoveryDialogCompletedTurn = { ocrReconciled.add(it) },
            )
            assertTrue(ocrReconciled.isEmpty(), "OCR miss while dialog banner is still visible must not advance the turn")
            assertEquals("rest", ocrPending.name)

            // Once the banner actually clears, reconciliation fires exactly once and clears pending state.
            bannerVisible = false
            runHandleAllDialogsLoop(
                timeoutMs = 5000,
                handleOne = { DialogHandlerResult.NoDialogDetected },
                consumeConfirmedRecoveryDialogName = { null },
                isDialogBannerVisible = { bannerVisible },
                pendingState = ocrPending,
                onRecoveryDialogCompletedTurn = { ocrReconciled.add(it) },
            )
            runHandleAllDialogsLoop(
                timeoutMs = 5000,
                handleOne = { DialogHandlerResult.NoDialogDetected },
                consumeConfirmedRecoveryDialogName = { null },
                isDialogBannerVisible = { bannerVisible },
                pendingState = ocrPending,
                onRecoveryDialogCompletedTurn = { ocrReconciled.add(it) },
            )
            assertEquals(listOf("rest"), ocrReconciled, "reconciliation must fire once after banner clears and never double-fire")
            assertEquals(null, ocrPending.name)

            // 2. Real confirmation survives a dialog loop timeout and reconciles on the next clean exit.
            val timeoutPending = PendingRecoveryDialog()
            val timeoutReconciled = mutableListOf<String>()
            var clock = 0L
            runHandleAllDialogsLoop(
                timeoutMs = 100,
                nowMs = { clock },
                handleOne = {
                    clock += 200L
                    DialogHandlerResult.Handled(com.steve1316.uma_android_automation.components.DialogRest)
                },
                consumeConfirmedRecoveryDialogName = { "rest" },
                isDialogBannerVisible = { false },
                pendingState = timeoutPending,
                onRecoveryDialogCompletedTurn = { timeoutReconciled.add(it) },
            )
            assertTrue(timeoutReconciled.isEmpty(), "timeout itself must not reconcile before seeing no dialog")
            assertEquals("rest", timeoutPending.name)

            runHandleAllDialogsLoop(
                timeoutMs = 5000,
                handleOne = { DialogHandlerResult.NoDialogDetected },
                consumeConfirmedRecoveryDialogName = { null },
                isDialogBannerVisible = { false },
                pendingState = timeoutPending,
                onRecoveryDialogCompletedTurn = { timeoutReconciled.add(it) },
            )
            assertEquals(listOf("rest"), timeoutReconciled, "genuine confirmation must survive a loop timeout")

            // 3. Real confirmation survives an unhandled dialog exception and a fading-dialog failed retry tap.
            val unhandledPending = PendingRecoveryDialog()
            val unhandledReconciled = mutableListOf<String>()
            var unhandledStep = 0
            try {
                runHandleAllDialogsLoop(
                    timeoutMs = 5000,
                    handleOne = {
                        when (unhandledStep++) {
                            0 -> DialogHandlerResult.Handled(com.steve1316.uma_android_automation.components.DialogRest)
                            1 -> DialogHandlerResult.Handled(com.steve1316.uma_android_automation.components.DialogRest)
                            else -> DialogHandlerResult.Unhandled(com.steve1316.uma_android_automation.components.DialogConnectionError)
                        }
                    },
                    consumeConfirmedRecoveryDialogName = { if (unhandledStep == 1) "rest" else null },
                    isDialogBannerVisible = { false },
                    pendingState = unhandledPending,
                    onRecoveryDialogCompletedTurn = { unhandledReconciled.add(it) },
                )
                assertTrue(false, "expected IllegalStateException for unhandled dialog")
            } catch (_: IllegalStateException) {
                // Expected.
            }
            assertEquals("rest", unhandledPending.name, "failed retry tap and unhandled dialog must keep pending confirmation")
            runHandleAllDialogsLoop(
                timeoutMs = 5000,
                handleOne = { DialogHandlerResult.NoDialogDetected },
                consumeConfirmedRecoveryDialogName = { null },
                isDialogBannerVisible = { false },
                pendingState = unhandledPending,
                onRecoveryDialogCompletedTurn = { unhandledReconciled.add(it) },
            )
            assertEquals(listOf("rest"), unhandledReconciled)

            val taskSrc = sourceFile("bot/Task.kt").readText().replace("\r\n", "\n")
            assertTrue(taskSrc.contains("isDialogBannerVisible = { DialogUtils.check(game.imageUtils) }"))
            assertTrue(taskSrc.contains("pendingState = pendingRecoveryDialog"))
        }

        @Test
        fun `direct handleDialogs reconciles infirmary and recovery dialogs once after banner clears and Campaign clears forcedTargetMood`() {
            // 1. handleRecoveryDialogAction marks infirmary only when OK succeeded.
            assertEquals(
                "infirmary",
                handleRecoveryDialogAction(
                    dialogName = "infirmary",
                    hasTraineeRow = { false },
                    clickTraineeRow = { false },
                    clickCheckbox = { true },
                    clickOk = { true },
                    clickClose = { false },
                    waitForLoading = {},
                ),
            )
            assertEquals(
                null,
                handleRecoveryDialogAction(
                    dialogName = "infirmary",
                    hasTraineeRow = { false },
                    clickTraineeRow = { false },
                    clickCheckbox = { true },
                    clickOk = { false },
                    clickClose = { false },
                    waitForLoading = {},
                ),
            )

            // 2. Direct handleDialogs reconciles once when not inside tryHandleAllDialogs and banner is gone.
            val pending = PendingRecoveryDialog(name = "infirmary")
            val reconciled = mutableListOf<String>()
            // Inside tryHandleAllDialogs loop: skipped so the outer loop owns reconciliation.
            reconcileDirectHandleDialogs(
                insideLoop = true,
                pendingState = pending,
                isDialogBannerVisible = { false },
                onReconciled = { reconciled.add(it) },
            )
            assertTrue(reconciled.isEmpty())
            assertEquals("infirmary", pending.name)

            // Direct caller while banner still visible: held until banner closes.
            reconcileDirectHandleDialogs(
                insideLoop = false,
                pendingState = pending,
                isDialogBannerVisible = { true },
                onReconciled = { reconciled.add(it) },
            )
            assertTrue(reconciled.isEmpty())
            assertEquals("infirmary", pending.name)

            // Direct caller once banner clears: reconciles once and clears pending.
            reconcileDirectHandleDialogs(
                insideLoop = false,
                pendingState = pending,
                isDialogBannerVisible = { false },
                onReconciled = { reconciled.add(it) },
            )
            reconcileDirectHandleDialogs(
                insideLoop = false,
                pendingState = pending,
                isDialogBannerVisible = { false },
                onReconciled = { reconciled.add(it) },
            )
            assertEquals(listOf("infirmary"), reconciled)
            assertEquals(null, pending.name)

            // 3. Verify Campaign.onRecoveryDialogCompletedTurn clears forcedTargetMood and DialogHandler wires infirmary + direct reconcile.
            val campaignSrc = sourceFile("bot/Campaign.kt").readText().replace("\r\n", "\n")
            val recoveryBody =
                campaignSrc
                    .substringAfter("override fun onRecoveryDialogCompletedTurn(dialogName: String) {")
                    .substringBefore("\n    }\n")
            assertTrue(recoveryBody.contains("forcedTargetMood = null"), "late recovery reconciliation must clear forcedTargetMood")

            val dialogSrc = sourceFile("bot/DialogHandler.kt").readText().replace("\r\n", "\n")
            assertTrue(dialogSrc.contains("reconcileDirectHandleDialogs("))
            val infirmaryBranch = dialogSrc.substringAfter("\"infirmary\" -> {").substringBefore("\"log\" -> {")
            assertTrue(infirmaryBranch.contains("handleRecoveryDialogAction("))
        }

        @Test
        fun `explicit recovery dialog cancel clears pending confirmation while fading retry keeps it`() {
            // 1. Pass 1 confirms "recreation", Pass 2 sees it still open and closes it via clickClose -> must NOT reconcile.
            val cancelPending = PendingRecoveryDialog()
            val cancelReconciled = mutableListOf<String>()
            var lastConfirmed: String? = null
            var lastCancelled: String? = null
            var step = 0
            runHandleAllDialogsLoop(
                timeoutMs = 5000,
                handleOne = {
                    when (step++) {
                        0 -> {
                            lastConfirmed =
                                handleRecoveryDialogAction(
                                    dialogName = "recreation",
                                    hasTraineeRow = { true },
                                    clickTraineeRow = { true },
                                    clickCheckbox = { false },
                                    clickOk = { false },
                                    clickClose = { false },
                                    waitForLoading = {},
                                    onCancelled = { lastCancelled = it },
                                )
                            DialogHandlerResult.Handled(com.steve1316.uma_android_automation.components.DialogRecreation)
                        }
                        1 -> {
                            lastConfirmed =
                                handleRecoveryDialogAction(
                                    dialogName = "recreation",
                                    hasTraineeRow = { true },
                                    clickTraineeRow = { false },
                                    clickCheckbox = { false },
                                    clickOk = { false },
                                    clickClose = { true },
                                    waitForLoading = {},
                                    onCancelled = { lastCancelled = it },
                                )
                            DialogHandlerResult.Handled(com.steve1316.uma_android_automation.components.DialogRecreation)
                        }
                        else -> DialogHandlerResult.NoDialogDetected
                    }
                },
                consumeConfirmedRecoveryDialogName = { lastConfirmed.also { lastConfirmed = null } },
                consumeCancelledRecoveryDialogName = { lastCancelled.also { lastCancelled = null } },
                isDialogBannerVisible = { false },
                pendingState = cancelPending,
                onRecoveryDialogCompletedTurn = { cancelReconciled.add(it) },
            )
            assertTrue(cancelReconciled.isEmpty(), "explicit close cancel must clear pending recovery confirmation")
            assertEquals(null, cancelPending.name)

            // 2. Choose Recreation Partner cancel also clears pending "recreation" confirmation.
            val partnerPending = PendingRecoveryDialog(name = "recreation")
            val partnerReconciled = mutableListOf<String>()
            var partnerStep = 0
            var partnerCancelled: String? = null
            runHandleAllDialogsLoop(
                timeoutMs = 5000,
                handleOne = {
                    if (partnerStep++ == 0) {
                        partnerCancelled = "recreation"
                        DialogHandlerResult.Handled(com.steve1316.uma_android_automation.components.DialogChooseRecreationPartner)
                    } else {
                        DialogHandlerResult.NoDialogDetected
                    }
                },
                consumeConfirmedRecoveryDialogName = { null },
                consumeCancelledRecoveryDialogName = { partnerCancelled.also { partnerCancelled = null } },
                isDialogBannerVisible = { false },
                pendingState = partnerPending,
                onRecoveryDialogCompletedTurn = { partnerReconciled.add(it) },
            )
            assertTrue(partnerReconciled.isEmpty(), "choose_recreation_partner cancel must clear pending recreation confirmation")
            assertEquals(null, partnerPending.name)

            // 3. Positive control: fading dialog after real confirmation where clickClose misses (button gone) still reconciles once.
            val fadePending = PendingRecoveryDialog()
            val fadeReconciled = mutableListOf<String>()
            var fadeConfirmed: String? = null
            var fadeCancelled: String? = null
            var fadeStep = 0
            runHandleAllDialogsLoop(
                timeoutMs = 5000,
                handleOne = {
                    when (fadeStep++) {
                        0 -> {
                            fadeConfirmed =
                                handleRecoveryDialogAction(
                                    dialogName = "recreation",
                                    hasTraineeRow = { true },
                                    clickTraineeRow = { true },
                                    clickCheckbox = { false },
                                    clickOk = { false },
                                    clickClose = { false },
                                    waitForLoading = {},
                                    onCancelled = { fadeCancelled = it },
                                )
                            DialogHandlerResult.Handled(com.steve1316.uma_android_automation.components.DialogRecreation)
                        }
                        1 -> {
                            fadeConfirmed =
                                handleRecoveryDialogAction(
                                    dialogName = "recreation",
                                    hasTraineeRow = { true },
                                    clickTraineeRow = { false },
                                    clickCheckbox = { false },
                                    clickOk = { false },
                                    clickClose = { false },
                                    waitForLoading = {},
                                    onCancelled = { fadeCancelled = it },
                                )
                            DialogHandlerResult.Handled(com.steve1316.uma_android_automation.components.DialogRecreation)
                        }
                        else -> DialogHandlerResult.NoDialogDetected
                    }
                },
                consumeConfirmedRecoveryDialogName = { fadeConfirmed.also { fadeConfirmed = null } },
                consumeCancelledRecoveryDialogName = { fadeCancelled.also { fadeCancelled = null } },
                isDialogBannerVisible = { false },
                pendingState = fadePending,
                onRecoveryDialogCompletedTurn = { fadeReconciled.add(it) },
            )
            assertEquals(listOf("recreation"), fadeReconciled, "fading dialog where Close did not fire must still reconcile once")

            val taskSrc = sourceFile("bot/Task.kt").readText().replace("\r\n", "\n")
            val dialogSrc = sourceFile("bot/DialogHandler.kt").readText().replace("\r\n", "\n")
            val campaignSrc = sourceFile("bot/Campaign.kt").readText().replace("\r\n", "\n")
            assertTrue(taskSrc.contains("consumeCancelledRecoveryDialogName = ::consumeCancelledRecoveryDialogName"))
            assertTrue(dialogSrc.contains("onCancelled = { markRecoveryDialogCancelled(it) }"))
            assertTrue(campaignSrc.contains("markRecoveryDialogCancelled(\"recreation\")"))
        }

        @Test
        fun `pending recovery dialog with banner still visible returns true and waits instead of falling through`() {
            val pending = PendingRecoveryDialog(name = "rest")
            val reconciled = mutableListOf<String>()
            var waited = 0
            val handled =
                runHandleAllDialogsLoop(
                    timeoutMs = 5000,
                    handleOne = { DialogHandlerResult.NoDialogDetected },
                    consumeConfirmedRecoveryDialogName = { null },
                    isDialogBannerVisible = { true },
                    pendingState = pending,
                    onBannerStillVisible = { waited++ },
                    onRecoveryDialogCompletedTurn = { reconciled.add(it) },
                )
            assertTrue(handled, "must return true so Campaign.process does not act on top of a visible recovery dialog banner")
            assertEquals(1, waited, "must pause briefly while the recovery dialog banner is still visible")
            assertEquals("rest", pending.name)
            assertTrue(reconciled.isEmpty())

            val taskSrc = sourceFile("bot/Task.kt").readText().replace("\r\n", "\n")
            assertTrue(taskSrc.contains("onBannerStillVisible = { game.wait(0.5) }"))
        }

        @Test
        fun `dismissPartnerDialog taps Cancel only once when the first Cancel already returns to the Main screen`() {
            var dialogDepth = 1
            var cancels = 0
            var waits = 0

            val started =
                dismissPartnerDialog(
                    clickCancel = {
                        cancels++
                        if (dialogDepth > 0) dialogDepth--
                        true
                    },
                    waitAfterCancel = { waits++ },
                    isOuterRecreationOpen = { dialogDepth > 0 },
                )

            assertFalse(started)
            assertEquals(0, dialogDepth)
            assertEquals(1, cancels, "no second Cancel tap when the outer Recreation popup is not shown")
            assertEquals(1, waits)
        }

        @Test
        fun `Event Progress tap polls for modal close so a fading Recreation popup does not mark the Pal chain completed`() {
            // Immediate close after initial post-tap settle needs zero extra waits.
            var immediateWaits = 0
            assertTrue(
                awaitEventProgressPopupClosed(
                    isPopupStillOpen = { false },
                    waitSettle = { immediateWaits++ },
                ),
            )
            assertEquals(0, immediateWaits)

            // Modal still visible on polls 1 and 2 while fading into the outing cutscene, gone on poll 3 -> started (true).
            var openFramesLeft = 2
            var fadeWaits = 0
            assertTrue(
                awaitEventProgressPopupClosed(
                    isPopupStillOpen = {
                        if (openFramesLeft > 0) {
                            openFramesLeft--
                            true
                        } else {
                            false
                        }
                    },
                    waitSettle = { fadeWaits++ },
                ),
            )
            assertEquals(2, fadeWaits, "waits between open reads until the Recreation modal finishes closing")

            // Genuinely completed Pal row stays open across every poll -> unselectable (false).
            var stuckChecks = 0
            var stuckWaits = 0
            assertFalse(
                awaitEventProgressPopupClosed(
                    isPopupStillOpen = {
                        stuckChecks++
                        true
                    },
                    waitSettle = { stuckWaits++ },
                ),
            )
            assertEquals(EVENT_PROGRESS_CLOSE_POLLS, stuckChecks)
            assertEquals(EVENT_PROGRESS_CLOSE_POLLS - 1, stuckWaits)

            val campaign = sourceFile("bot/Campaign.kt").readText().replace("\r\n", "\n")
            val handler = campaign.indexOf("open fun handleRecreationDate(")
            val eventProgressBranch =
                campaign.substring(
                    campaign.indexOf("} else if (LabelEventProgress.click(game.imageUtils)) {", handler),
                    campaign.indexOf("Failed to find a way to start the recreation date", handler),
                )
            assertTrue(
                eventProgressBranch.contains("val closeCheckWait = maxOf(game.dialogWaitDelay, 0.5)") &&
                    eventProgressBranch.indexOf("game.wait(closeCheckWait)") < eventProgressBranch.indexOf("!awaitEventProgressPopupClosed("),
                "Event Progress tap must settle before polling LabelRecreationUmamusume so an immediate post-tap frame cannot latch completion",
            )
            assertTrue(
                eventProgressBranch.contains("!awaitEventProgressPopupClosed(") &&
                    eventProgressBranch.contains("isPopupStillOpen = { LabelRecreationUmamusume.check(game.imageUtils) }"),
                "handleRecreationDate must poll awaitEventProgressPopupClosed before latching recreationDateCompleted and recreationChainComplete",
            )
        }

        @Test
        fun `partner selection dialog uses dialog scroll-list corner anchors so lower partner rows stay inside the list bbox`() {
            val crop = loadFixturePng("fixtures/grandmasters/recreation_dialog_list_crop.png")
            val defaultTopLeft = loadAssetPng("components/icon/scroll_list_top_left.png")
            val defaultBottomRight = loadAssetPng("components/icon/scroll_list_bottom_right.png")
            val dialogTopLeft = loadAssetPng("components/icon/dialog_scroll_list_top_left.png")
            val dialogBottomRight = loadAssetPng("components/icon/dialog_scroll_list_bottom_right.png")

            // Default full-screen scroll-list corners false-match Row 1's pill/card border above the 0.80 bar,
            // collapsing bboxList to Row 1 alone so ScrollList.detectEntries drops lower partner rows once Row 1 is complete.
            val badTl = bestGrayNccMatch(crop, defaultTopLeft, minX = 0, maxXExclusive = crop.width / 2)
            val badBr = bestGrayNccMatch(crop, defaultBottomRight, minX = crop.width / 2, maxXExclusive = crop.width)
            assertTrue(badTl.score >= 0.80 && badBr.score >= 0.80, "default corners cross-match inside the dialog row (${badTl.score}, ${badBr.score})")
            val badY0 = badTl.centerY - (defaultTopLeft.height / 2)
            val badY1 = badBr.centerY + (defaultBottomRight.height / 2)
            val badHeight = kotlin.math.abs(badY1 - badY0)
            assertTrue(badHeight < 250, "default corners collapse the modal list height to Row 1 ($badHeight px)")
            assertTrue(
                badY0 + badHeight + 150 < 410,
                "collapsed bbox + 150px padding (${badY0 + badHeight + 150}) excludes Row 2 (~415) and Row 3 (~640)",
            )

            // Dialog scroll-list corners match the modal list well corners and admit every visible partner row.
            val goodTl = bestGrayNccMatch(crop, dialogTopLeft, minX = 0, maxXExclusive = crop.width / 2)
            val goodBr = bestGrayNccMatch(crop, dialogBottomRight, minX = crop.width / 2, maxXExclusive = crop.width)
            assertTrue(goodTl.score >= 0.98 && goodBr.score >= 0.98, "dialog corners match modal list well (${goodTl.score}, ${goodBr.score})")
            val goodX0 = goodTl.centerX - (dialogTopLeft.width / 2)
            val goodY0 = goodTl.centerY - (dialogTopLeft.height / 2)
            val goodX1 = goodBr.centerX + (dialogBottomRight.width / 2)
            val goodY1 = goodBr.centerY + (dialogBottomRight.height / 2)
            val goodWidth = kotlin.math.abs(goodX1 - goodX0)
            val goodHeight = kotlin.math.abs(goodY1 - goodY0)
            assertTrue(goodWidth >= 1000 && goodHeight >= 700, "dialog corners span the full modal scroll well (${goodWidth}x$goodHeight)")
            assertTrue(goodY0 + goodHeight + 150 >= 755, "full modal scroll well admits Row 2 and Row 3 chevrons")

            val campaign = sourceFile("bot/Campaign.kt").readText().replace("\r\n", "\n")
            val handler = campaign.indexOf("open fun handleRecreationDate(")
            val scrollCall =
                campaign.substring(
                    campaign.indexOf("ScrollList.processWithFallback(", handler),
                    campaign.indexOf("if (bResult && dateRowTapped)", handler),
                )
            assertTrue(
                scrollCall.contains("listTopLeftComponent = IconDialogScrollListTopLeft") &&
                    scrollCall.contains("listBottomRightComponent = IconDialogScrollListBottomRight"),
                "handleRecreationDate must pass IconDialogScrollListTopLeft and IconDialogScrollListBottomRight to ScrollList.processWithFallback",
            )
        }

        @Test
        fun `completed group date chain marks completion and backs out without scanning chevrons`() {
            assertFalse(isGroupDateChainComplete(completed = 0, total = 0), "unknown total never marks complete")
            assertFalse(isGroupDateChainComplete(completed = 3, total = 5))
            assertFalse(isGroupDateChainComplete(completed = 4, total = 5))
            assertTrue(isGroupDateChainComplete(completed = 5, total = 5))
            assertTrue(isGroupDateChainComplete(completed = 6, total = 5))

            val campaign = sourceFile("bot/Campaign.kt").readText().replace("\r\n", "\n")
            val handler = campaign.indexOf("open fun handleRecreationDate(")
            val groupBranch =
                campaign.substring(
                    campaign.indexOf("getGroupEventProgress(", handler),
                    campaign.indexOf("ScrollList.processWithFallback(", handler),
                )
            assertTrue(
                groupBranch.contains("isGroupDateChainComplete(recreationOutingsStarted, recreationTotalOutingsKnown)") &&
                    groupBranch.contains("recreationDateCompleted = true") &&
                    groupBranch.contains("recreationChainComplete = true"),
                "completed group progress must mark the chain done before ScrollList scans for chevrons",
            )
        }

        @Test
        fun `success goes through the turn check and the stop uses the campaign breakpoint`() {
            assertTrue(body.contains("recoverEnergyAndConfirmTurn("))
            assertTrue(body.contains("turnMoved = { turnMovedSince(day, energyBefore.takeUnless { outingOpened }, moodBefore).also { moved = it } }"))
            // Only a started outing drops the energy proof; a declined one is decided by whether the main screen came back.
            assertFalse(body.contains(".also { outingOpened = true }"))
            assertTrue(body.contains("outingOpened = outingStarted(handlerStarted = false) { checkMainScreen() }"))
            assertTrue(body.contains("throw CampaignBreakpointException(reason)"))
        }

        @Test
        fun `a pass whose date did not change still refreshes the energy the failure-chance check reads`() {
            val campaign = sourceFile("bot/Campaign.kt").readText().replace("\r\n", "\n")
            val gate = campaign.indexOf("if (dateChanged || !trainee.bHasUpdatedStats) {")
            val hook = campaign.indexOf("onAfterTurnStartUpdates()\n            } else {", gate)
            assertTrue(hook > gate, "the turn-start update block has an else branch")
            assertTrue(campaign.indexOf("trainee.updateEnergy(game.imageUtils)", hook) in hook until campaign.indexOf("\n            }\n", hook + 40))
        }

        @Test
        fun `the forced Finale Wit training clears the streak like an executed training`() {
            val training = sourceFile("bot/Training.kt").readText().replace("\r\n", "\n")
            val forced = training.indexOf("Successfully forced Wit training during the Finale")
            val fallback = training.indexOf("Could not find Wit training button", forced)
            assertTrue(training.indexOf("campaign.clearUnmovedEnergyRecoveries()", forced) in forced until fallback)
        }

        @Test
        fun `every main-screen pass emits its decision report, so a stop cannot strand a deferred one`() {
            val campaign = sourceFile("bot/Campaign.kt").readText().replace("\r\n", "\n")
            assertFalse(campaign.contains("energyRecoveryLeftTurnOpen"))
            val pass = campaign.substring(campaign.indexOf("val actionExecuted = executeAction(action, cachedScheduledRaceDay)"))
            assertTrue(pass.substringBefore("return actionExecuted").trimEnd().endsWith("decisionTracer?.emit()"))
        }
    }

    private data class NccMatch(
        val score: Double,
        val centerX: Int,
        val centerY: Int,
    )

    private fun loadFixturePng(resourcePath: String): FixturePng {
        val stream = requireNotNull(javaClass.classLoader?.getResourceAsStream(resourcePath)) { "missing fixture $resourcePath" }
        return stream.use { FixturePng.read(it) }
    }

    private fun loadAssetPng(relativePath: String): FixturePng {
        var dir: File? = File(System.getProperty("user.dir") ?: ".").absoluteFile
        repeat(8) {
            for (candidate in listOf(File(dir, "android/app/src/main/assets/images/$relativePath"), File(dir, "src/main/assets/images/$relativePath"))) {
                if (candidate.isFile) return candidate.inputStream().use { FixturePng.read(it) }
            }
            dir = dir?.parentFile
        }
        throw AssertionError("missing asset $relativePath")
    }

    private fun bestGrayNccMatch(
        haystack: FixturePng,
        needle: FixturePng,
        minX: Int,
        maxXExclusive: Int,
    ): NccMatch {
        fun luma(argb: Int): Double {
            val r = (argb ushr 16) and 0xFF
            val g = (argb ushr 8) and 0xFF
            val b = argb and 0xFF
            return 0.299 * r + 0.587 * g + 0.114 * b
        }
        val hw = haystack.width
        val hh = haystack.height
        val hayLuma = DoubleArray(hw * hh)
        for (y in 0 until hh) {
            val row = y * hw
            for (x in 0 until hw) {
                hayLuma[row + x] = luma(haystack.getRGB(x, y))
            }
        }
        val nw = needle.width
        val nh = needle.height
        val n = nw * nh
        val tmpl = DoubleArray(n)
        var tMean = 0.0
        for (y in 0 until nh) {
            for (x in 0 until nw) {
                val v = luma(needle.getRGB(x, y))
                tmpl[y * nw + x] = v
                tMean += v
            }
        }
        tMean /= n
        var tVar = 0.0
        for (i in 0 until n) {
            val d = tmpl[i] - tMean
            tmpl[i] = d
            tVar += d * d
        }
        var bestScore = -1.0
        var bestOx = minX
        var bestOy = 0
        val lastOx = (maxXExclusive - nw).coerceAtLeast(minX)
        for (oy in 0..(hh - nh)) {
            for (ox in minX..lastOx) {
                var sMean = 0.0
                for (y in 0 until nh) {
                    val hRow = (oy + y) * hw + ox
                    for (x in 0 until nw) {
                        sMean += hayLuma[hRow + x]
                    }
                }
                sMean /= n
                var num = 0.0
                var sVar = 0.0
                for (y in 0 until nh) {
                    val hRow = (oy + y) * hw + ox
                    val tRow = y * nw
                    for (x in 0 until nw) {
                        val sd = hayLuma[hRow + x] - sMean
                        num += sd * tmpl[tRow + x]
                        sVar += sd * sd
                    }
                }
                val denom = kotlin.math.sqrt(sVar * tVar)
                if (denom > 1e-6) {
                    val score = num / denom
                    if (score > bestScore) {
                        bestScore = score
                        bestOx = ox
                        bestOy = oy
                    }
                }
            }
        }
        return NccMatch(
            score = bestScore,
            centerX = bestOx + (nw / 2),
            centerY = bestOy + (nh / 2),
        )
    }

    private fun sourceFile(relative: String): File = File(kotlinRoot(), relative).also { require(it.isFile) { "missing ${it.path}" } }

    @Test
    fun `missed partner cancel does not clear pending recovery and unclosed Event Progress dialog reports cleanup failure`() {
        // 1. Missed Cancel on Choose Recreation Partner must return false so pending recovery is not wrongly cancelled.
        assertFalse(
            cancelPartnerDialogConfirmed(
                clickCancel = { false },
                waitAfterCancel = {},
                isOuterRecreationOpen = { true },
                isPartnerPickerOpen = { true },
                maxAttemptsPerLayer = 2,
            ),
            "missed Cancel clicks must not confirm partner-dialog dismissal",
        )
        // Successful Cancel that closes both layers returns true.
        var pickerOpen = true
        var outerOpen = true
        assertTrue(
            cancelPartnerDialogConfirmed(
                clickCancel = {
                    if (pickerOpen) {
                        pickerOpen = false
                    } else {
                        outerOpen = false
                    }
                    true
                },
                waitAfterCancel = {},
                isOuterRecreationOpen = { outerOpen },
                isPartnerPickerOpen = { pickerOpen },
            ),
            "verified dismissal of both layers must return true",
        )

        // 2. Event Progress outing cleanup whose Cancel and Close both miss reports cleanup failure.
        var cleanupFailedCalls = 0
        val counted =
            completeEventProgressDateOuting(
                dialogStillOpen = { true },
                stillOnMainScreen = { true },
                closeOpenDialog = { false },
                onCleanupFailed = { cleanupFailedCalls++ },
            )
        assertFalse(counted)
        assertEquals(1, cleanupFailedCalls, "unclosed dialog after Event Progress cleanup must invoke onCleanupFailed")

        // 3. Production wiring in Campaign.kt gates markRecoveryDialogCancelled on cancelPartnerDialogConfirmed()
        // and blocks fallback Rest and Recreation when a dialog remains visible.
        val campaignSrc = sourceFile("bot/Campaign.kt").readText().replace("\r\n", "\n")
        assertTrue(campaignSrc.contains("if (cancelPartnerDialogConfirmed()) {\n                    markRecoveryDialogCancelled(\"recreation\")"))
        assertTrue(campaignSrc.contains("if (DialogUtils.check(game.imageUtils, sourceBitmap = bitmap)) {"))
        assertTrue(campaignSrc.contains("if (dateAvailable && DialogUtils.check(game.imageUtils, sourceBitmap = recreationBitmap)) {"))
        assertTrue(campaignSrc.contains("!DialogUtils.check(game.imageUtils)"))
    }

    @Test
    fun `recovery dialogs confirm with OK without ticking Do not show again checkbox`() {
        var checkboxClicks = 0
        var okClicks = 0
        for (dialogName in listOf("rest", "recreation", "infirmary", "rest_and_recreation")) {
            val confirmed =
                handleRecoveryDialogAction(
                    dialogName = dialogName,
                    hasTraineeRow = { false },
                    clickTraineeRow = { false },
                    clickCheckbox = {
                        checkboxClicks++
                        true
                    },
                    clickOk = {
                        okClicks++
                        true
                    },
                    clickClose = { false },
                    waitForLoading = {},
                )
            assertEquals(dialogName, confirmed, "$dialogName confirmation should still return its dialog name")
        }
        assertEquals(0, checkboxClicks, "Rest, Recreation, and Infirmary handlers must never tick Do not show again")
        assertEquals(4, okClicks)

        val dialogSrc = sourceFile("bot/DialogHandler.kt").readText().replace("\r\n", "\n")
        val infirmaryBranch = dialogSrc.substringAfter("\"infirmary\" -> {").substringBefore("\"log\" -> {")
        val recoveryBranch = dialogSrc.substringAfter("\"recreation\", \"rest\", \"rest_and_recreation\" -> {").substringBefore("\"scheduled_races\" -> {")
        assertFalse(infirmaryBranch.contains("Checkbox.click"), "infirmary dialog handler must not click Checkbox")
        assertFalse(recoveryBranch.contains("Checkbox.click"), "recreation/rest dialog handler must not click Checkbox")
    }

    private fun kotlinRoot(): File {
        var dir: File? = File(System.getProperty("user.dir") ?: ".")
        repeat(5) {
            val a = File(dir, "src/main/java/com/steve1316/uma_android_automation")
            if (a.isDirectory) return a
            val b = File(dir, "android/app/src/main/java/com/steve1316/uma_android_automation")
            if (b.isDirectory) return b
            dir = dir?.parentFile
        }
        throw IllegalStateException("could not locate the Kotlin source root from ${System.getProperty("user.dir")}")
    }
}
