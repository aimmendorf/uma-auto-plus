package com.steve1316.uma_android_automation.bot.campaigns

import com.steve1316.uma_android_automation.bot.MainScreenAction
import com.steve1316.uma_android_automation.bot.Training
import com.steve1316.uma_android_automation.types.StatName
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import java.io.File

@DisplayName("Trackblazer Good-Luck Charm energy suppression")
class TrackblazerCharmSuppressionTest {
    @Test
    fun `conserving Charm on a low-gain turn does not suppress energy items`() {
        assertFalse(
            isCharmPlannedThisTurn(
                usedCharmToday = false,
                day = 25,
                failureChance = 35,
                charmCount = 1,
                conserveTrainingEffectItems = true,
            ),
        )
    }

    @Test
    fun `eligible Charm in inventory suppresses energy items on high-failure turns`() {
        assertTrue(
            isCharmPlannedThisTurn(
                usedCharmToday = false,
                day = 13,
                failureChance = 20,
                charmCount = 1,
                conserveTrainingEffectItems = false,
            ),
        )
    }

    @Test
    fun `already queued Charm still suppresses energy items`() {
        assertTrue(
            isCharmPlannedThisTurn(
                usedCharmToday = true,
                day = 25,
                failureChance = 5,
                charmCount = 0,
                conserveTrainingEffectItems = true,
            ),
        )
    }

    @Test
    fun `pre-debut, low failure chance or empty Charm stock do not suppress energy items`() {
        assertFalse(isCharmPlannedThisTurn(usedCharmToday = false, day = 12, failureChance = 30, charmCount = 1, conserveTrainingEffectItems = false))
        assertFalse(isCharmPlannedThisTurn(usedCharmToday = false, day = 20, failureChance = 19, charmCount = 1, conserveTrainingEffectItems = false))
        assertFalse(isCharmPlannedThisTurn(usedCharmToday = false, day = 20, failureChance = 30, charmCount = 0, conserveTrainingEffectItems = false))
    }

    @Test
    fun `handleInlineUsage routes charmBeingUsedThisTurn through isCharmPlannedThisTurn`() {
        val source = source("android/app/src/main/java/com/steve1316/uma_android_automation/bot/campaigns/Trackblazer.kt")
        val start = source.indexOf("private fun handleInlineUsage(")
        assertTrue(start > 0)
        val end = source.indexOf("private fun shouldConserveTrainingEffectItems(", start)
        val body = source.substring(start, end)
        assertTrue(body.contains("isCharmPlannedThisTurn("))
        assertTrue(body.contains("conserveTrainingEffectItems = conserveTrainingEffectItems"))
    }

    @Test
    fun `uncharmed training over the failure limit requires revalidation`() {
        assertTrue(needsUncharmedRevalidation(StatName.SPEED, usedCharmToday = false, selectedExceedsFailureLimit = true))
        assertFalse(needsUncharmedRevalidation(StatName.SPEED, usedCharmToday = true, selectedExceedsFailureLimit = true))
        assertFalse(needsUncharmedRevalidation(StatName.SPEED, usedCharmToday = false, selectedExceedsFailureLimit = false))
        assertFalse(needsUncharmedRevalidation(null, usedCharmToday = false, selectedExceedsFailureLimit = true))
    }

    @Test
    fun `effectiveFailureChanceLimit applies risky threshold only when enabled and main gain meets floor`() {
        assertEquals(20, Training.effectiveFailureChanceLimit(mainStatGain = 35, maximumFailureChance = 20, enableRiskyTraining = false, riskyTrainingMinStatGain = 30, riskyTrainingMaxFailureChance = 35))
        assertEquals(20, Training.effectiveFailureChanceLimit(mainStatGain = 29, maximumFailureChance = 20, enableRiskyTraining = true, riskyTrainingMinStatGain = 30, riskyTrainingMaxFailureChance = 35))
        assertEquals(35, Training.effectiveFailureChanceLimit(mainStatGain = 30, maximumFailureChance = 20, enableRiskyTraining = true, riskyTrainingMinStatGain = 30, riskyTrainingMaxFailureChance = 35))
    }

    @Test
    fun `exceedsFailureThreshold keeps exact limit and flags limit plus one or unreadable failure chance`() {
        assertFalse(Training.exceedsFailureThreshold(failureChance = 20, mainStatGain = 25, maximumFailureChance = 20, enableRiskyTraining = false, riskyTrainingMinStatGain = 30, riskyTrainingMaxFailureChance = 35))
        assertTrue(Training.exceedsFailureThreshold(failureChance = 21, mainStatGain = 25, maximumFailureChance = 20, enableRiskyTraining = false, riskyTrainingMinStatGain = 30, riskyTrainingMaxFailureChance = 35))
        assertTrue(Training.exceedsFailureThreshold(failureChance = -1, mainStatGain = 25, maximumFailureChance = 20, enableRiskyTraining = false, riskyTrainingMinStatGain = 30, riskyTrainingMaxFailureChance = 35))
        // Risky training raises the bar only when main gain meets the floor.
        assertFalse(Training.exceedsFailureThreshold(failureChance = 35, mainStatGain = 30, maximumFailureChance = 20, enableRiskyTraining = true, riskyTrainingMinStatGain = 30, riskyTrainingMaxFailureChance = 35))
        assertTrue(Training.exceedsFailureThreshold(failureChance = 36, mainStatGain = 30, maximumFailureChance = 20, enableRiskyTraining = true, riskyTrainingMinStatGain = 30, riskyTrainingMaxFailureChance = 35))
        assertTrue(Training.exceedsFailureThreshold(failureChance = 21, mainStatGain = 29, maximumFailureChance = 20, enableRiskyTraining = true, riskyTrainingMinStatGain = 30, riskyTrainingMaxFailureChance = 35))
    }

    @Test
    fun `handleTrackblazerTraining revalidates before items when no charm is planned and reads failure chance from skipped trainings too`() {
        val source = source("android/app/src/main/java/com/steve1316/uma_android_automation/bot/campaigns/Trackblazer.kt")
        val revalidateStart = source.indexOf("private fun revalidateIfUncharmed(")
        assertTrue(revalidateStart > 0)
        val start = source.indexOf("private fun handleTrackblazerTraining(): Boolean {", revalidateStart)
        assertTrue(start > revalidateStart)
        val revalidateBody = source.substring(revalidateStart, start)
        assertTrue(revalidateBody.contains("if (!training.analysisCompleted)"), "early-aborted re-analysis must not return stale over-limit picks")
        assertTrue(revalidateBody.contains("private fun revalidateBeforeItemsIfNoCharmPlanned("))
        assertTrue(revalidateBody.contains("if (!charmPlanned)"))

        val end = source.indexOf("override fun onScheduledRacePrepScreen()", start)
        assertTrue(end > start)
        val body = source.substring(start, end)
        assertEquals(3, Regex("revalidateBeforeItemsIfNoCharmPlanned\\(").findAll(body).count(), "all 3 paths must revalidate before useItems when no charm is planned")
        assertEquals(3, Regex("revalidateIfUncharmed\\(").findAll(body).count(), "irregular, initial, and Reset Whistle paths must all keep post-useItems phantom-charm revalidation")
        assertTrue(body.contains("bHasCheckedIrregularTrainingThisTurn = true"), "irregular back-out must mark irregular training checked for this turn")
        assertTrue(body.contains("val hasCharmForWhistle ="), "Reset Whistle must recompute charm availability from currentInventory")
        assertFalse(body.contains("training.analyzeTrainings(mapOf(\"ignoreFailureChance\" to hasCharm))\n                        trainingSelected = training.recommendTraining(forceSelection = whistleForcesTraining)"))
        assertTrue(body.contains("whistleWasForced && !bUsedCharmToday") && body.contains("forcedFailBeforeItems >= 50"))

        // Whistle forced picks come from skippedTrainingMap, so Trackblazer must use failureChanceFor everywhere.
        assertFalse(source.contains("training.trainingMap[trainingSelected]?.failureChance"), "must read accepted and skipped trainings via failureChanceFor")
        assertTrue(source.contains("training.failureChanceFor(trainingSelected)"))

        val trainingSrc = source("android/app/src/main/java/com/steve1316/uma_android_automation/bot/Training.kt")
        assertTrue(trainingSrc.contains("(trainingMap[it] ?: skippedTrainingMap[it])?.failureChance"))
        assertTrue(trainingSrc.contains("val option = trainingMap[statName] ?: skippedTrainingMap[statName] ?: return false"))
    }

    @Test
    fun `null picks skip useItems and force training refuses missing analysis or restricted facilities`() {
        assertEquals(null, forceTrainingRefusalReason(null, isBlacklisted = false, isRestricted = false, analysisCompleted = true, hasCachedAnalysis = true))
        assertEquals("failure 18% > 15%", forceTrainingRefusalReason("failure 18% > 15%", isBlacklisted = false, isRestricted = false, analysisCompleted = true, hasCachedAnalysis = true))
        assertEquals("blacklisted", forceTrainingRefusalReason(null, isBlacklisted = true, isRestricted = false, analysisCompleted = true, hasCachedAnalysis = true))
        assertEquals("restricted", forceTrainingRefusalReason(null, isBlacklisted = false, isRestricted = true, analysisCompleted = true, hasCachedAnalysis = true))
        assertEquals("no current analysis", forceTrainingRefusalReason(null, isBlacklisted = false, isRestricted = false, analysisCompleted = false, hasCachedAnalysis = true))
        assertEquals("no current analysis", forceTrainingRefusalReason(null, isBlacklisted = false, isRestricted = false, analysisCompleted = true, hasCachedAnalysis = false))

        val source = source("android/app/src/main/java/com/steve1316/uma_android_automation/bot/campaigns/Trackblazer.kt")
        val start = source.indexOf("private fun handleTrackblazerTraining(): Boolean {")
        val end = source.indexOf("override fun onScheduledRacePrepScreen()", start)
        val body = source.substring(start, end)
        // Every useItems call in handleTrackblazerTraining must sit behind trainingSelected != null so a rejected null pick never clears skippedTrainingMap.
        assertTrue(body.contains("if (date.day >= 13 && trainingSelected != null) {\n                useItems(trainee, trainingSelected, requireCharmForTraining = irregularRequireCharm)"))
        assertTrue(body.contains("if (date.day >= 13 && trainingSelected != null) {\n            useItems(trainee, trainingSelected, requireCharmForTraining = initialRequireCharm)"))
        assertTrue(body.contains("if (trainingSelected != null) {\n                            useItems(trainee, trainingSelected, requireCharmForTraining = whistleRequireCharm)"))
        assertTrue(body.contains("forceTrainingRefusalReason("))
    }

    @Test
    fun `missing required charm aborts staged item spend before confirm and failed confirm clicks return false`() {
        assertTrue(shouldAbortUncharmedItemPass(requireCharmForTraining = true, usedCharmToday = false, itemsUsedCount = 2))
        assertFalse(shouldAbortUncharmedItemPass(requireCharmForTraining = true, usedCharmToday = true, itemsUsedCount = 2))
        assertFalse(shouldAbortUncharmedItemPass(requireCharmForTraining = false, usedCharmToday = false, itemsUsedCount = 2))
        assertFalse(shouldAbortUncharmedItemPass(requireCharmForTraining = true, usedCharmToday = false, itemsUsedCount = 0))

        // Confirm Use failure closes dialog without calling Use Training Items or Cancel.
        val steps1 = mutableListOf<String>()
        assertEquals(
            ItemDialogConfirmOutcome.CLOSED_WITHOUT_CONFIRMING,
            confirmItemDialogClicks(
                clickConfirmUse = { steps1.add("confirmUse:fail"); false },
                clickUseItems = { steps1.add("useItems"); true },
                waitDialog = { steps1.add("wait") },
                clickCancel = { steps1.add("cancel"); true },
                clickClose = { steps1.add("close"); true },
                isItemDialogOpen = { steps1.add("recheck"); true },
            ),
        )
        assertEquals(listOf("confirmUse:fail", "close", "wait"), steps1)

        // Use Training Items failure cancels the confirmation modal and closes the items dialog.
        val steps2 = mutableListOf<String>()
        assertEquals(
            ItemDialogConfirmOutcome.CLOSED_WITHOUT_CONFIRMING,
            confirmItemDialogClicks(
                clickConfirmUse = { steps2.add("confirmUse:ok"); true },
                clickUseItems = { steps2.add("useItems:fail"); false },
                waitDialog = { steps2.add("wait") },
                clickCancel = { steps2.add("cancel"); true },
                clickClose = { steps2.add("close"); true },
                isItemDialogOpen = { steps2.add("recheck"); true },
            ),
        )
        assertEquals(listOf("confirmUse:ok", "wait", "useItems:fail", "cancel", "wait", "close", "wait"), steps2)

        // Both clicks succeeding returns CONFIRMED without cancelling or closing prematurely.
        val steps3 = mutableListOf<String>()
        assertEquals(
            ItemDialogConfirmOutcome.CONFIRMED,
            confirmItemDialogClicks(
                clickConfirmUse = { steps3.add("confirmUse:ok"); true },
                clickUseItems = { steps3.add("useItems:ok"); true },
                waitDialog = { steps3.add("wait") },
                clickCancel = { steps3.add("cancel"); true },
                clickClose = { steps3.add("close"); true },
                isItemDialogOpen = { steps3.add("recheck"); true },
            ),
        )
        assertEquals(listOf("confirmUse:ok", "wait", "useItems:ok"), steps3)

        val source = source("android/app/src/main/java/com/steve1316/uma_android_automation/bot/campaigns/Trackblazer.kt")
        val confirmStart = source.indexOf("private fun confirmAndCloseItemDialog(")
        val confirmEnd = source.indexOf("private fun clickItemPlusButton(", confirmStart)
        val confirmBody = source.substring(confirmStart, confirmEnd)
        assertTrue(confirmBody.contains("confirmItemDialogClicks("))
        assertTrue(confirmBody.contains("ItemDialogConfirmOutcome.DIALOG_STILL_OPEN ->"))
        assertTrue(confirmBody.contains("bStopItemUseThisTurn = true"))
        val manageStart = source.indexOf("fun manageInventoryItems(")
        val manageEnd = source.indexOf("private fun getStatusEffectName(", manageStart)
        val manageBody = source.substring(manageStart, manageEnd)
        assertTrue(manageBody.contains("shouldAbortUncharmedItemPass(requireCharmForTraining, bUsedCharmToday, itemsUsedCount)"))
    }

    @Test
    fun `failed cleanup after failed Use Training Items re-checks screen and stops item use without confirming`() {
        // Every cleanup click fails and the dialog is still open -> DIALOG_STILL_OPEN.
        val stepsStillOpen = mutableListOf<String>()
        assertEquals(
            ItemDialogConfirmOutcome.DIALOG_STILL_OPEN,
            confirmItemDialogClicks(
                clickConfirmUse = { stepsStillOpen.add("confirmUse:ok"); true },
                clickUseItems = { stepsStillOpen.add("useItems:fail"); false },
                waitDialog = { stepsStillOpen.add("wait") },
                clickCancel = { stepsStillOpen.add("cancel:fail"); false },
                clickClose = { stepsStillOpen.add("close:fail"); false },
                isItemDialogOpen = { stepsStillOpen.add("recheck:open"); true },
            ),
        )
        assertEquals(listOf("confirmUse:ok", "wait", "useItems:fail", "cancel:fail", "close:fail", "recheck:open"), stepsStillOpen)

        // Cleanup clicks fail but the dialog already closed on its own -> CLOSED_WITHOUT_CONFIRMING.
        val stepsClosed = mutableListOf<String>()
        assertEquals(
            ItemDialogConfirmOutcome.CLOSED_WITHOUT_CONFIRMING,
            confirmItemDialogClicks(
                clickConfirmUse = { stepsClosed.add("confirmUse:ok"); true },
                clickUseItems = { stepsClosed.add("useItems:fail"); false },
                waitDialog = { stepsClosed.add("wait") },
                clickCancel = { stepsClosed.add("cancel:fail"); false },
                clickClose = { stepsClosed.add("close:fail"); false },
                isItemDialogOpen = { stepsClosed.add("recheck:closed"); false },
            ),
        )
        assertEquals(listOf("confirmUse:ok", "wait", "useItems:fail", "cancel:fail", "close:fail", "recheck:closed"), stepsClosed)

        // Partial cleanup (Cancel succeeds, Close fails, dialog still open) -> DIALOG_STILL_OPEN.
        val stepsPartial = mutableListOf<String>()
        assertEquals(
            ItemDialogConfirmOutcome.DIALOG_STILL_OPEN,
            confirmItemDialogClicks(
                clickConfirmUse = { stepsPartial.add("confirmUse:ok"); true },
                clickUseItems = { stepsPartial.add("useItems:fail"); false },
                waitDialog = { stepsPartial.add("wait") },
                clickCancel = { stepsPartial.add("cancel:ok"); true },
                clickClose = { stepsPartial.add("close:fail"); false },
                isItemDialogOpen = { stepsPartial.add("recheck:open"); true },
            ),
        )
        assertEquals(listOf("confirmUse:ok", "wait", "useItems:fail", "cancel:ok", "wait", "close:fail", "recheck:open"), stepsPartial)

        // Confirm Use fails and Close fails while dialog remains open -> DIALOG_STILL_OPEN.
        val stepsConfirmFail = mutableListOf<String>()
        assertEquals(
            ItemDialogConfirmOutcome.DIALOG_STILL_OPEN,
            confirmItemDialogClicks(
                clickConfirmUse = { stepsConfirmFail.add("confirmUse:fail"); false },
                clickUseItems = { stepsConfirmFail.add("useItems"); true },
                waitDialog = { stepsConfirmFail.add("wait") },
                clickCancel = { stepsConfirmFail.add("cancel"); true },
                clickClose = { stepsConfirmFail.add("close:fail"); false },
                isItemDialogOpen = { stepsConfirmFail.add("recheck:open"); true },
            ),
        )
        assertEquals(listOf("confirmUse:fail", "close:fail", "recheck:open"), stepsConfirmFail)

        // Generic handleDialogs() must never confirm an unexpected Confirm Use modal; only explicit Exchange Complete quick-use may.
        assertTrue(shouldConfirmUseDialog(explicitConfirmUse = true))
        assertFalse(shouldConfirmUseDialog(explicitConfirmUse = false))

        // Verify wiring in Trackblazer.kt across dialog handler, turn reset, item entrypoints, race flow, and training flow.
        val source = source("android/app/src/main/java/com/steve1316/uma_android_automation/bot/campaigns/Trackblazer.kt")
        val confirmDialogBranchStart = source.indexOf("\"confirm_use\" -> {")
        val confirmDialogBranchEnd = source.indexOf("\"shop\" -> {", confirmDialogBranchStart)
        assertTrue(confirmDialogBranchStart > 0 && confirmDialogBranchEnd > confirmDialogBranchStart)
        val confirmDialogBranch = source.substring(confirmDialogBranchStart, confirmDialogBranchEnd)
        assertTrue(confirmDialogBranch.contains("shouldConfirmUseDialog(explicitConfirmUse = (dialog === DialogConfirmUse))"))
        assertTrue(confirmDialogBranch.contains("result.dialog.close(game.imageUtils)"))

        val resetStart = source.indexOf("override fun resetDailyFlags()")
        val resetEnd = source.indexOf("override fun scenarioStateSnapshot()", resetStart)
        assertTrue(source.substring(resetStart, resetEnd).contains("bStopItemUseThisTurn = false"))

        val raceStart = source.indexOf("override fun handleRaceEvents(")
        val raceEnd = source.indexOf("override fun resetDailyFlags()", raceStart)
        val raceBody = source.substring(raceStart, raceEnd)
        val useRaceCallIdx = raceBody.indexOf("useRaceItems(raceData.grade, raceData.fans)")
        val raceDialogCheckIdx = raceBody.indexOf("if (bStopItemUseThisTurn && isItemDialogStillOpen())", useRaceCallIdx.coerceAtLeast(0))
        val raceTapIdx = raceBody.indexOf("game.tap(suitableRaceLocation.x", useRaceCallIdx.coerceAtLeast(0))
        assertTrue(useRaceCallIdx > 0 && raceDialogCheckIdx > useRaceCallIdx && raceTapIdx > raceDialogCheckIdx)

        val dialogCheckRegex = Regex("if \\(bStopItemUseThisTurn && isItemDialogStillOpen\\(\\)\\)")

        val decideStart = source.indexOf("override fun decideNextAction(): MainScreenAction {")
        val decideEnd = source.indexOf("override fun executeAction(", decideStart)
        val decideBody = source.substring(decideStart, decideEnd)
        val decideMatches = dialogCheckRegex.findAll(decideBody).map { it.range.first }.toList()
        assertEquals(2, decideMatches.size, "decideNextAction must guard both function entry and post-emergency-recovery cleanup")
        val summerIdx = decideBody.indexOf("if (date.isSummer()")
        val emergencyConfirmIdx = decideBody.indexOf("confirmAndCloseItemDialog(itemsUsed.size)")
        val postEmergencyEnergyIdx = decideBody.indexOf("if (trainee.energy > 10)", emergencyConfirmIdx.coerceAtLeast(0))
        assertTrue(decideMatches[0] in 0 until summerIdx, "top-of-function dialog guard must precede Summer and Finale checks")
        assertTrue(decideBody.substring(decideMatches[0], summerIdx).contains("return MainScreenAction.NONE"))
        assertTrue(decideMatches[1] in (emergencyConfirmIdx + 1) until postEmergencyEnergyIdx, "post-emergency dialog guard must sit after confirmAndCloseItemDialog")
        assertTrue(decideBody.substring(decideMatches[1], postEmergencyEnergyIdx).contains("return MainScreenAction.NONE"))
        assertTrue(decideBody.contains("if (conserveItem != null && !bStopItemUseThisTurn)"))
        assertTrue(decideBody.contains("val hasCharmAvailable = !bUsedCharmToday && !bStopItemUseThisTurn &&"))

        val useRaceStart = source.indexOf("private fun useRaceItems(")
        assertTrue(source.substring(useRaceStart, useRaceStart + 250).contains("bStopItemUseThisTurn"))
        val manageStart = source.indexOf("fun manageInventoryItems(")
        val manageEnd = source.indexOf("private fun getStatusEffectName(", manageStart)
        val manageBody = source.substring(manageStart, manageEnd)
        assertTrue(manageBody.substring(0, 300).contains("bStopItemUseThisTurn"))
        assertTrue(manageBody.contains("else if (isItemDialogStillOpen())"))
        val useItemsStart = source.indexOf("private fun useItems(")
        assertTrue(source.substring(useItemsStart, useItemsStart + 200).contains("bStopItemUseThisTurn"))
        val trainStart = source.indexOf("private fun handleTrackblazerTraining(): Boolean {")
        val trainEnd = source.indexOf("override fun onScheduledRacePrepScreen()", trainStart)
        val trainBody = source.substring(trainStart, trainEnd)
        assertFalse(trainBody.contains("if (bStopItemUseThisTurn) return false"), "must check isItemDialogStillOpen() to avoid a same-turn livelock once the dialog is dismissed")
        assertEquals(8, dialogCheckRegex.findAll(trainBody).count(), "handleTrackblazerTraining must guard every post-item-dialog point")
        val enterTrainingIdx = trainBody.indexOf("if (!ButtonTraining.click(game.imageUtils))")
        val whistleCheckIdx = trainBody.indexOf("if (date.day >= 13 && !bUsedWhistleToday")
        val whistleElseConfirmFailIdx = trainBody.indexOf("} else if (bWhistleQueued) {", whistleCheckIdx.coerceAtLeast(0))
        val whistleElseNoItemIdx = trainBody.indexOf("MessageLog.i(TAG, \"[TRACKBLAZER] No Reset Whistles found in inventory.\")", whistleElseConfirmFailIdx.coerceAtLeast(0))
        val finalExecIdx = trainBody.indexOf("// Final Training Execution.", whistleElseNoItemIdx.coerceAtLeast(0))
        assertEquals(2, dialogCheckRegex.findAll(trainBody.substring(0, enterTrainingIdx)).count(), "irregular training branch needs 2 open-dialog exits")
        assertEquals(2, dialogCheckRegex.findAll(trainBody.substring(enterTrainingIdx, whistleCheckIdx)).count(), "initial training pass needs 2 open-dialog exits")
        assertEquals(2, dialogCheckRegex.findAll(trainBody.substring(whistleCheckIdx, whistleElseConfirmFailIdx)).count(), "whistle confirmed pass needs 2 open-dialog exits")
        assertEquals(1, dialogCheckRegex.findAll(trainBody.substring(whistleElseConfirmFailIdx, whistleElseNoItemIdx)).count(), "whistle confirm-failed branch needs 1 open-dialog exit")
        assertEquals(1, dialogCheckRegex.findAll(trainBody.substring(whistleElseNoItemIdx, finalExecIdx)).count(), "whistle missing-item cleanup branch needs 1 open-dialog exit")
    }

    @Test
    fun `manageInventoryItems abort branch, follow-up useItems passes, and force-training restricted guard are wired`() {
        val source = source("android/app/src/main/java/com/steve1316/uma_android_automation/bot/campaigns/Trackblazer.kt")

        // A failed required charm discards staged items and restores state without confirming, and useItems forwards the flag.
        val manageStart = source.indexOf("fun manageInventoryItems(")
        val manageEnd = source.indexOf("private fun getStatusEffectName(", manageStart)
        val manageBody = source.substring(manageStart, manageEnd)
        val abortHeader = "if (!bDryRun && shouldAbortUncharmedItemPass(requireCharmForTraining, bUsedCharmToday, itemsUsedCount)) {"
        val confirmElseHeader = "} else if (itemsUsedCount > 0 && !bDryRun) {"
        val abortIdx = manageBody.indexOf(abortHeader)
        val confirmElseIdx = manageBody.indexOf(confirmElseHeader, abortIdx.coerceAtLeast(0))
        assertTrue(abortIdx > 0 && confirmElseIdx > abortIdx, "abort branch must sit in an exclusive if/else-if ahead of item confirmation")
        val abortBranch = manageBody.substring(abortIdx, confirmElseIdx)
        assertTrue(abortBranch.contains("ButtonClose.click("))
        assertFalse(abortBranch.contains("confirmAndCloseItemDialog("))
        assertFalse(abortBranch.contains("traceItemsUsed("))
        assertFalse(abortBranch.contains("clearAnalysisCache("))
        assertTrue(abortBranch.contains("currentInventory = TrackblazerShopList.returnItemsToInventory(currentInventory, itemsUsedWithReasons.map { it.first })"))
        assertTrue(abortBranch.contains("trainee?.energy = initialEnergy"))
        assertTrue(abortBranch.contains("trainee?.mood = initialMood"))
        assertTrue(abortBranch.contains("trainee?.megaphoneTurnCounter = initialMegaphoneTurnCounter"))
        assertTrue(abortBranch.contains("bUsedCharmToday = initialUsedCharmToday"))

        val useItemsStart = source.indexOf("private fun useItems(")
        val useItemsEnd = source.indexOf("fun getInventorySummary(", useItemsStart)
        assertTrue(useItemsStart > 0 && useItemsEnd > useItemsStart)
        val useItemsBody = source.substring(useItemsStart, useItemsEnd)
        assertTrue(useItemsBody.contains("manageInventoryItems(trainee, trainingSelected, requireCharmForTraining = requireCharmForTraining)"))

        // After a safe revalidated pick when no charm applied, all three training paths run a follow-up useItems pass.
        val trainStart = source.indexOf("private fun handleTrackblazerTraining(): Boolean {")
        val trainEnd = source.indexOf("override fun onScheduledRacePrepScreen()", trainStart)
        val trainBody = source.substring(trainStart, trainEnd)
        assertTrue(trainBody.contains("val irregularRequireCharm = irregularExceededLimit && !bUsedCharmToday"))
        assertTrue(trainBody.contains("val initialRequireCharm = initialExceededLimit && !bUsedCharmToday"))
        assertTrue(trainBody.contains("val whistleRequireCharm = (if (whistleWasForced) forcedFailBeforeItems >= 50 else whistleExceededLimit) && !bUsedCharmToday"))

        val irregularRevalIdx = trainBody.indexOf("trainingSelected = revalidateIfUncharmed(trainingSelected, irregularExceededLimit, irregularFail, isIrregularEvaluation = true)")
        val irregularFollowUpIdx =
            trainBody.indexOf(
                "if (date.day >= 13 && irregularRequireCharm && !bUsedCharmToday && trainingSelected != null) {\n                useItems(trainee, trainingSelected)\n            }",
            )
        assertTrue(irregularRevalIdx > 0 && irregularFollowUpIdx > irregularRevalIdx, "irregular path must run follow-up useItems after revalidation")

        val initialRevalIdx = trainBody.indexOf("trainingSelected = revalidateIfUncharmed(trainingSelected, initialExceededLimit, initialFail)")
        val initialFollowUpIdx =
            trainBody.indexOf(
                "if (date.day >= 13 && initialRequireCharm && !bUsedCharmToday && trainingSelected != null) {\n            useItems(trainee, trainingSelected)\n        }",
            )
        assertTrue(initialRevalIdx > 0 && initialFollowUpIdx > initialRevalIdx, "initial path must run follow-up useItems after revalidation")

        val whistleRevalIdx = trainBody.indexOf("trainingSelected = revalidateIfUncharmed(trainingSelected, whistleExceededLimit, whistleFail)")
        val whistleFollowUpIdx =
            trainBody.indexOf(
                "if (whistleRequireCharm && !bUsedCharmToday && trainingSelected != null) {\n                                useItems(trainee, trainingSelected)\n                            }",
            )
        assertTrue(whistleRevalIdx > 0 && whistleFollowUpIdx > whistleRevalIdx, "whistle path must run follow-up useItems after revalidation")

        // Force-training checks skipped reason, blacklist, restricted facilities, and analysis freshness before executing.
        val refusalIdx = trainBody.indexOf("forceTrainingRefusalReason(")
        val refusalCheckIdx = trainBody.indexOf("if (forceRefusal != null) {", refusalIdx.coerceAtLeast(0))
        val forcedExecIdx = trainBody.indexOf("training.executeTraining(forcedStat)", refusalCheckIdx.coerceAtLeast(0))
        assertTrue(refusalIdx > 0 && refusalCheckIdx > refusalIdx && forcedExecIdx > refusalCheckIdx)
        val refusalCall = trainBody.substring(refusalIdx, refusalCheckIdx)
        assertTrue(refusalCall.contains("skippedReason = training.skippedTrainingMap[forcedStat]?.skipReason"))
        assertTrue(refusalCall.contains("isBlacklisted = forcedStat in training.blacklist"))
        assertTrue(refusalCall.contains("isRestricted = forcedStat in training.restrictedTrainingNames"))
        assertTrue(refusalCall.contains("analysisCompleted = training.analysisCompleted"))
        assertTrue(refusalCall.contains("hasCachedAnalysis = training.cachedAnalysisResults != null"))
    }

    @Test
    fun `turn-end counters tick only when training or action actually advanced the turn`() {
        assertTrue(
            shouldAdvanceTrackblazerTurnCounters(
                actionExecuted = true,
                action = MainScreenAction.TRAIN,
                energyRecoveryFailed = false,
                turnAdvanced = true,
            ),
        )
        assertFalse(
            shouldAdvanceTrackblazerTurnCounters(
                actionExecuted = true,
                action = MainScreenAction.TRAIN,
                energyRecoveryFailed = false,
                turnAdvanced = false,
            ),
        )
        assertFalse(
            shouldAdvanceTrackblazerTurnCounters(
                actionExecuted = true,
                action = MainScreenAction.NONE,
                energyRecoveryFailed = false,
                turnAdvanced = true,
            ),
        )
        assertFalse(
            shouldAdvanceTrackblazerTurnCounters(
                actionExecuted = true,
                action = MainScreenAction.REST,
                energyRecoveryFailed = true,
                turnAdvanced = true,
            ),
        )
        assertFalse(
            shouldAdvanceTrackblazerTurnCounters(
                actionExecuted = false,
                action = MainScreenAction.TRAIN,
                energyRecoveryFailed = false,
                turnAdvanced = true,
            ),
        )

        val source = source("android/app/src/main/java/com/steve1316/uma_android_automation/bot/campaigns/Trackblazer.kt")
        val execStart = source.indexOf("override fun executeAction(action: MainScreenAction")
        val execEnd = source.indexOf("override fun onRaceWin()", execStart)
        assertTrue(execStart > 0 && execEnd > execStart)
        val execBody = source.substring(execStart, execEnd)
        assertTrue(execBody.contains("turnAdvancedThisAction = true"))
        assertTrue(execBody.contains("turnAdvancedThisAction = advanced"))
        assertTrue(execBody.contains("if (shouldAdvanceTrackblazerTurnCounters(result, action, energyRecoveryFailedThisAction, turnAdvancedThisAction))"))
        assertTrue(execBody.substringAfter("if (shouldAdvanceTrackblazerTurnCounters(").contains("turnAdvancedThisAction = false"))

        val fallbackStart = source.indexOf("override fun handleRaceEventFallback()")
        val fallbackEnd = source.indexOf("override fun handleRaceEvents(", fallbackStart)
        assertTrue(fallbackStart > 0 && fallbackEnd > fallbackStart)
        val fallbackBody = source.substring(fallbackStart, fallbackEnd)
        assertTrue(fallbackBody.contains("if (!advanced) turnAdvancedThisAction = false"))
    }

    @Test
    fun `stopped item use falls back to normal mood recovery instead of deferring to cupcakes`() {
        // When item use is stopped for the turn, item mood recovery is unavailable (null lets Campaign.shouldRecoverMood decide).
        assertEquals(null, trackblazerMoodRecoveryDecision(stopItemUseThisTurn = true, energy = 40, hasMoodItems = true))
        assertEquals(null, trackblazerMoodRecoveryDecision(stopItemUseThisTurn = true, energy = 80, hasMoodItems = true))
        assertEquals(null, trackblazerMoodRecoveryDecision(stopItemUseThisTurn = true, energy = 40, hasMoodItems = false))

        // Normal turns preserve item-aware mood recovery behavior.
        assertEquals(false, trackblazerMoodRecoveryDecision(stopItemUseThisTurn = false, energy = 40, hasMoodItems = true))
        assertEquals(true, trackblazerMoodRecoveryDecision(stopItemUseThisTurn = false, energy = 40, hasMoodItems = false))
        assertEquals(true, trackblazerMoodRecoveryDecision(stopItemUseThisTurn = false, energy = 70, hasMoodItems = true))

        val source = source("android/app/src/main/java/com/steve1316/uma_android_automation/bot/campaigns/Trackblazer.kt")
        val moodStart = source.indexOf("override fun shouldRecoverMoodFromItems(")
        val moodEnd = source.indexOf("override fun handleRaceEventFallback()", moodStart)
        assertTrue(moodStart > 0 && moodEnd > moodStart)
        val moodBody = source.substring(moodStart, moodEnd)
        assertTrue(moodBody.contains("trackblazerMoodRecoveryDecision(bStopItemUseThisTurn, trainee.energy, hasMoodItems)"))
    }

    @Test
    fun `failed Trackblazer mood recovery keeps consecutiveRaceCount and failed delegated actions do not tick turn counters`() {
        var resetLogged: Int? = null
        val (failedRecovery, keptStreak) =
            applyTrackblazerMoodRecovery(
                currentConsecutiveRaceCount = 3,
                performRecovery = { false },
                onReset = { resetLogged = it },
            )
        assertFalse(failedRecovery)
        assertEquals(3, keptStreak, "failed mood recovery must keep consecutiveRaceCount intact")
        assertEquals(null, resetLogged)

        val (succeededRecovery, clearedStreak) =
            applyTrackblazerMoodRecovery(
                currentConsecutiveRaceCount = 3,
                performRecovery = { true },
                onReset = { resetLogged = it },
            )
        assertTrue(succeededRecovery)
        assertEquals(0, clearedStreak, "successful mood recovery resets consecutiveRaceCount to 0")
        assertEquals(3, resetLogged)

        // Delegated actions whose turn did not advance (failed forcedWit, DATE, RECOVER_MOOD, RACE fallback) must not advance counters.
        for (action in listOf(MainScreenAction.TRAIN, MainScreenAction.DATE, MainScreenAction.RECOVER_MOOD, MainScreenAction.RACE, MainScreenAction.REST)) {
            assertFalse(
                shouldAdvanceTrackblazerTurnCounters(
                    actionExecuted = true,
                    action = action,
                    energyRecoveryFailed = false,
                    turnAdvanced = false,
                ),
                "unadvanced $action must not advance megaphone or shop counters",
            )
        }

        // Verify Trackblazer.executeAction propagates Campaign.bLastActionTurnAdvanced on delegated branches and clears it on tick
        // so recursive RECOVER_MOOD -> TRAIN ticks once and failed delegated actions do not tick.
        val tbSource = source("android/app/src/main/java/com/steve1316/uma_android_automation/bot/campaigns/Trackblazer.kt")
        val recoverBody = tbSource.substringAfter("override fun recoverMood(").substringBefore("override fun handleRecreationDate(")
        assertTrue(recoverBody.contains("applyTrackblazerMoodRecovery("), "Trackblazer.recoverMood must gate consecutiveRaceCount reset on recovery success")

        val execBody = tbSource.substringAfter("override fun executeAction(action: MainScreenAction").substringBefore("override fun onRaceWin()")
        assertEquals(
            2,
            Regex("turnAdvancedThisAction = bLastActionTurnAdvanced").findAll(execBody).count(),
            "both delegated super.executeAction branches (forcedWit and else) must sync turnAdvancedThisAction from bLastActionTurnAdvanced",
        )
        assertTrue(
            execBody.substringAfter("if (shouldAdvanceTrackblazerTurnCounters(").contains("bLastActionTurnAdvanced = false"),
            "consuming a counter tick must clear bLastActionTurnAdvanced so recursive RECOVER_MOOD -> TRAIN never double-ticks",
        )

        val campaignSource = source("android/app/src/main/java/com/steve1316/uma_android_automation/bot/Campaign.kt")
        val baseExecBody = campaignSource.substringAfter("open fun executeAction(action: MainScreenAction").substringBefore("private val careerLogStartIndex")
        assertTrue(baseExecBody.contains("bLastActionTurnAdvanced = false"), "Campaign.executeAction resets bLastActionTurnAdvanced on entry")
        assertTrue(baseExecBody.contains("bLastActionTurnAdvanced = outcome.turnAdvanced"))
        assertTrue(baseExecBody.contains("bLastActionTurnAdvanced = turnAdvanced"))
        assertTrue(baseExecBody.contains("bLastActionTurnAdvanced = rested"))
        assertTrue(baseExecBody.contains("bLastActionTurnAdvanced = true"))
        assertTrue(baseExecBody.contains("bLastActionTurnAdvanced = started"))
    }

    @Test
    fun `Trackblazer resets consecutiveRaceCount on train or date or infirmary, ticks shop on mandatory and standalone races, and rejects failed item taps`() {
        assertTrue(shouldResetConsecutiveRacesForAction(MainScreenAction.TRAIN))
        assertTrue(shouldResetConsecutiveRacesForAction(MainScreenAction.DATE))
        assertTrue(shouldResetConsecutiveRacesForAction(MainScreenAction.REST))
        assertTrue(shouldResetConsecutiveRacesForAction(MainScreenAction.RECOVER_MOOD))
        assertFalse(shouldResetConsecutiveRacesForAction(MainScreenAction.RACE))
        assertFalse(shouldResetConsecutiveRacesForAction(MainScreenAction.NONE))

        // MegaphoneTurnTracker.lastTickAdvancedTurn deduplicates shop counter ticks across executeAction(RACE) and Finale turns even when no megaphone is active.
        val tracker = MegaphoneTurnTracker()
        tracker.beginAction()
        tracker.tick(currentTurns = 0, day = 20, fromMandatoryRace = true)
        assertTrue(tracker.lastTickAdvancedTurn, "mandatory race inside executeAction ticks the real turn once")
        tracker.tick(currentTurns = 0, day = 20, fromMandatoryRace = false)
        assertFalse(tracker.lastTickAdvancedTurn, "outer executeAction end-of-turn must not double-tick shop counter after mandatory race")
        tracker.endAction()

        tracker.onNewTurn()
        tracker.beginAction()
        tracker.tick(currentTurns = 0, day = 73, fromMandatoryRace = false)
        assertTrue(tracker.lastTickAdvancedTurn, "Finale day 73 training ticks the turn once")
        tracker.endAction()
        tracker.tick(currentTurns = 0, day = 73, fromMandatoryRace = true)
        assertFalse(tracker.lastTickAdvancedTurn, "Finale day 73 mandatory race on the same day must not double-tick shop counter")

        val tbSrc = source("android/app/src/main/java/com/steve1316/uma_android_automation/bot/campaigns/Trackblazer.kt")
        assertTrue(tbSrc.contains("shouldResetConsecutiveRacesForAction(action) && consecutiveRaceCount > 0"))
        assertTrue(tbSrc.contains("override fun handleStandaloneRace(): Boolean"))
        assertTrue(tbSrc.contains("override fun onInfirmaryVisitCompletedTurn()"))
        assertTrue(tbSrc.contains("if (megaphoneTurnTracker.lastTickAdvancedTurn)"))

        // Rejected item plus tap in Trackblazer.clickItemPlusButton and TrackblazerShopList.useItems must not stage items or Charm.
        val plusFn = tbSrc.substringAfter("private fun clickItemPlusButton(").substringBefore("private fun revalidateIfUncharmed(")
        assertTrue(
            plusFn.contains("if (!game.tap(entry.bbox.x + plusPoint.x, entry.bbox.y + plusPoint.y))"),
            "clickItemPlusButton must check game.tap() Boolean before decrementing inventory or returning true",
        )
        val shopSrc = source("android/app/src/main/java/com/steve1316/uma_android_automation/types/TrackblazerShopList.kt")
        assertTrue(
            shopSrc.contains("if (!game.tap(entry.bbox.x + plusPoint.x, entry.bbox.y + plusPoint.y))"),
            "TrackblazerShopList.useItems must check game.tap() Boolean before recording an item as used",
        )
    }

    private fun source(relative: String): String {
        var dir: File? = File(System.getProperty("user.dir") ?: ".").absoluteFile
        while (dir != null) {
            val file = File(dir, relative)
            if (file.isFile) return file.readText().replace("\r\n", "\n")
            dir = dir.parentFile
        }
        error("source file not found: $relative")
    }
}
