package com.steve1316.uma_android_automation.bot.campaigns

import android.graphics.Bitmap
import android.util.Log
import com.steve1316.automation_library.utils.MessageLog
import com.steve1316.automation_library.utils.SettingsHelper
import com.steve1316.uma_android_automation.bot.Campaign
import com.steve1316.uma_android_automation.bot.DecisionTracer
import com.steve1316.uma_android_automation.bot.DialogHandlerResult
import com.steve1316.uma_android_automation.bot.EnteredRace
import com.steve1316.uma_android_automation.bot.Game
import com.steve1316.uma_android_automation.bot.MainScreenAction
import com.steve1316.uma_android_automation.bot.RaceFallbackOutcome
import com.steve1316.uma_android_automation.bot.ScenarioState
import com.steve1316.uma_android_automation.bot.SelectionSource
import com.steve1316.uma_android_automation.bot.TrackblazerState
import com.steve1316.uma_android_automation.components.ButtonBack
import com.steve1316.uma_android_automation.components.ButtonCancel
import com.steve1316.uma_android_automation.components.ButtonClose
import com.steve1316.uma_android_automation.components.ButtonConfirmUse
import com.steve1316.uma_android_automation.components.ButtonHomeFullStats
import com.steve1316.uma_android_automation.components.ButtonOk
import com.steve1316.uma_android_automation.components.ButtonRaceDayRace
import com.steve1316.uma_android_automation.components.ButtonRaceListFullStats
import com.steve1316.uma_android_automation.components.ButtonRaces
import com.steve1316.uma_android_automation.components.ButtonShopTrackblazer
import com.steve1316.uma_android_automation.components.ButtonSkillUp
import com.steve1316.uma_android_automation.components.ButtonTraining
import com.steve1316.uma_android_automation.components.ButtonTrainingItems
import com.steve1316.uma_android_automation.components.ButtonUseTrainingItems
import com.steve1316.uma_android_automation.components.DialogConfirmUse
import com.steve1316.uma_android_automation.components.DialogExchangeComplete
import com.steve1316.uma_android_automation.components.DialogInterface
import com.steve1316.uma_android_automation.components.DialogTrainingItems
import com.steve1316.uma_android_automation.components.DialogUtils
import com.steve1316.uma_android_automation.components.IconGoalRibbon
import com.steve1316.uma_android_automation.components.IconRaceDayRibbon
import com.steve1316.uma_android_automation.components.IconRaceListPredictionDoubleStar
import com.steve1316.uma_android_automation.components.IconTrainingEventHorseshoe
import com.steve1316.uma_android_automation.components.IconUnityCupTutorialHeader
import com.steve1316.uma_android_automation.components.LabelScheduledRace
import com.steve1316.uma_android_automation.types.DateMonth
import com.steve1316.uma_android_automation.types.DatePhase
import com.steve1316.uma_android_automation.types.DateYear
import com.steve1316.uma_android_automation.types.Mood
import com.steve1316.uma_android_automation.types.NegativeStatus
import com.steve1316.uma_android_automation.types.PositiveStatus
import com.steve1316.uma_android_automation.types.RaceGrade
import com.steve1316.uma_android_automation.types.ScannedItem
import com.steve1316.uma_android_automation.types.StatName
import com.steve1316.uma_android_automation.types.TrackblazerShopList
import com.steve1316.uma_android_automation.types.Trainee
import com.steve1316.uma_android_automation.utils.ProgressTracker
import com.steve1316.uma_android_automation.utils.ScrollListEntry
import com.steve1316.uma_android_automation.utils.StatusBoard
import org.json.JSONArray
import org.opencv.core.Point

/**
 * Handles the Trackblazer scenario with scenario-specific logic and handling.
 *
 * @property game The [Game] instance for interacting with the game state.
 */
class Trackblazer(game: Game) : Campaign(game) {
    /** Flag indicating if the tutorial has been disabled. */
    private var tutorialDisabled = false

    /** Representation of the item shop list along with the mapping of items to their price and effect. */
    private val shopList: TrackblazerShopList = TrackblazerShopList(game)

    init {
        shopList.getInventorySummaryCallback = { getInventorySummary() }
    }

    /** Current number of coins available to spend in the shop. */
    var shopCoins: Int = 0

    /** Map representing the current inventory of items. */
    var currentInventory: Map<String, Int> = mapOf()

    /** Map representing the mapping of bad condition items to their enums. */
    val badConditionMap =
        mapOf(
            "Fluffy Pillow" to NegativeStatus.NIGHT_OWL.statusName,
            "Pocket Planner" to NegativeStatus.SLACKER.statusName,
            "Rich Hand Cream" to NegativeStatus.SKIN_OUTBREAK.statusName,
            "Smart Scale" to NegativeStatus.SLOW_METABOLISM.statusName,
            "Aroma Diffuser" to NegativeStatus.MIGRAINE.statusName,
            "Practice Drills DVD" to NegativeStatus.PRACTICE_POOR.statusName,
        )

    /** Map representing the mapping of good condition items to their enums. */
    val goodConditionMap =
        mapOf(
            "Pretty Mirror" to PositiveStatus.CHARMING.statusName,
            "Reporter's Binoculars" to PositiveStatus.HOT_TOPIC.statusName,
            "Master Practice Guide" to PositiveStatus.PRACTICE_PERFECT.statusName,
            "Scholar's Hat" to PositiveStatus.FAST_LEARNER.statusName,
        )

    /** The limit for consecutive races before the bot should stop and recover. */
    private val consecutiveRacesLimit: Int = SettingsHelper.getIntSetting("scenarioOverrides", "trackblazerConsecutiveRacesLimit", 2)

    /** List of race grades that trigger a shop check afterward. */
    private val shopCheckGrades: List<RaceGrade> =
        try {
            val gradesString = SettingsHelper.getStringSetting("scenarioOverrides", "trackblazerShopCheckGrades", "[\"G1\",\"G2\",\"G3\"]")
            val jsonArray = JSONArray(gradesString)
            val grades = mutableListOf<RaceGrade>()
            for (i in 0 until jsonArray.length()) {
                val gradeName = jsonArray.getString(i)
                val grade = RaceGrade.fromName(gradeName)
                if (grade != null) {
                    grades.add(grade)
                }
            }
            grades
        } catch (e: Exception) {
            Log.e(TAG, "[ERROR] shopCheckGrades:: Failed to parse shopCheckGrades setting: ${e.message}")
            listOf(RaceGrade.G1, RaceGrade.G2, RaceGrade.G3)
        }

    /** Tracks the number of consecutive races performed. */
    private var consecutiveRaceCount: Int = 0

    private var energyRecoveryFailedThisAction: Boolean = false

    private var turnAdvancedThisAction: Boolean = true

    private val megaphoneTurnTracker = MegaphoneTurnTracker()

    /** Flag to prevent double incrementing the counter when OCR already updated it. */
    private var counterUpdatedByOCR: Boolean = false

    /** Whether the Reset Whistle has been used this turn. */
    private var bUsedWhistleToday: Boolean = false

    /** Set when a failed item-confirm cleanup leaves the Training Items / Confirm Use dialog open; stops further item use this turn without confirming. */
    private var bStopItemUseThisTurn: Boolean = false

    /** Whether the Good-Luck Charm has been used this turn. */
    private var bUsedCharmToday: Boolean = false

    /** Whether Royal Kale Juice was queued this inventory pass (reset each pass); fires a cupcake to offset its -1 mood. */
    private var bKaleJuiceQueuedThisPass: Boolean = false

    /** Whether a race hammer has been used this turn. */
    private var bUsedHammerToday: Boolean = false

    /** Flag indicating that the bot decided to train instead of running extra races due to high stat gains. */
    private var bIsIrregularTraining: Boolean = false

    /** Tracks whether the inventory has been synced at least once during this session. */
    private var bInventorySynced: Boolean = false

    /** Flag to track when a shop check should be performed after a race. */
    private var bShouldCheckShop: Boolean = false

    /** Flag to track if the first-time Shop check for the session has been performed. */
    private var bInitialShopCheckPerformed: Boolean = false

    /** Flag indicating if the bot has checked for Irregular Training during the current turn. */
    private var bHasCheckedIrregularTrainingThisTurn: Boolean = false

    /** True once a training ran this turn: Summer/Finale branches return TRAIN unconditionally and would double-train on re-landing. Cleared in [resetDailyFlags]. */
    private var bCompletedTrainingThisTurn: Boolean = false

    /** Mapping of energy-restoring items to their gain values. */
    private val energyGains =
        mapOf(
            "Royal Kale Juice" to 100,
            "Vita 65" to 65,
            "Vita 40" to 40,
            "Vita 20" to 20,
            "Energy Drink MAX" to 5,
        )

    /** Threshold for energy level to use energy items. */
    private var energyThresholdToUseEnergyItems: Int = SettingsHelper.getIntSetting("scenarioOverrides", "trackblazerEnergyThreshold", 40)

    /** Whether the Reset Whistle forces training. */
    private val whistleForcesTraining: Boolean = SettingsHelper.getBooleanSetting("scenarioOverrides", "trackblazerWhistleForcesTraining", true)

    /** Whether to enable Irregular Training in between races during Trackblazer. */
    private val enableIrregularTraining: Boolean = SettingsHelper.getBooleanSetting("scenarioOverrides", "trackblazerEnableIrregularTraining", false)

    /** Ordered list of energy items from lowest to highest gain, used for conservation priority. */
    private val energyItemConservationOrder = listOf("Energy Drink MAX", "Vita 20", "Vita 40", "Vita 65")

    /** Flag to bypass conservation and force-use the reserved energy item. */
    private var bForceUseReservedItem: Boolean = false

    /** Below NORMAL mood, training resources refuse to fire when main-stat gain is under this floor. */
    private val lowMainStatGainItemFloor: Int = SettingsHelper.getIntSetting("scenarioOverrides", "trackblazerLowMainStatGainItemFloor", 15)

    /** Per-tier minimum main-stat gain before each megaphone is spent; mood-independent, stacks on [lowMainStatGainItemFloor]. 0 = always allowed. */
    private val megaphoneThresholds: Map<String, Int> =
        mapOf(
            "Empowering Megaphone" to SettingsHelper.getIntSetting("scenarioOverrides", "trackblazerSkipEmpoweringMegaphoneBelowGain", 0),
            "Motivating Megaphone" to SettingsHelper.getIntSetting("scenarioOverrides", "trackblazerSkipMotivatingMegaphoneBelowGain", 0),
            "Coaching Megaphone" to SettingsHelper.getIntSetting("scenarioOverrides", "trackblazerSkipCoachingMegaphoneBelowGain", 0),
        )

    /** The frequency to check the shop after a race. */
    private val shopCheckFrequency: Int = SettingsHelper.getIntSetting("scenarioOverrides", "trackblazerShopCheckFrequency", 1)

    /** Tracks the number of days since the last race for shop check frequency. */
    private var shopCheckCounter: Int = 0

    /** Recreation dates used this career; caps Rio Kashimoto decks (~5 recs) so one is saved for Senior-year mood. */
    private var recreationUsedCount: Int = 0

    /** Soft cap on non-Senior energy-recovery recreations (past it the caller falls back to Rest); mood-recovery calls are never gated. */
    private val recreationUsageCapBeforeSenior: Int = 4

    // //////////////////////////////////////////////////////////////////////////////////////////////////
    // //////////////////////////////////////////////////////////////////////////////////////////////////
    // Debug Tests

    /**
     * Starts debug tests for the Trackblazer campaign.
     *
     * @return True if any tests were run, false otherwise.
     */
    override fun startTests(): Boolean {
        if (super.startTests()) return true

        val fnMap: Map<String, () -> Unit> =
            mapOf(
                "debugMode_startTrackblazerRaceSelectionTest" to ::startTrackblazerRaceSelectionTest,
                "debugMode_startTrackblazerInventorySyncTest" to ::startTrackblazerInventorySyncTest,
                "debugMode_startTrackblazerBuyItemsTest" to ::startTrackblazerBuyItemsTest,
            )

        return game.diagnosticSelection?.dispatch(fnMap) ?: false
    }

    /**
     * Debug test for Trackblazer's race selection logic.
     */
    fun startTrackblazerRaceSelectionTest() {
        MessageLog.i(TAG, "\n[TEST] Now beginning Trackblazer race selection test.")

        val sourceBitmap = game.imageUtils.getSourceBitmap()

        // If on Main Screen, navigate to the Race List screen first.
        if (checkMainScreen()) {
            MessageLog.i(TAG, "[TEST] Currently on Main Screen. Navigating to Race List...")
            if (!ButtonRaces.click(game.imageUtils, sourceBitmap = sourceBitmap) && !ButtonRaceDayRace.click(game.imageUtils, sourceBitmap = sourceBitmap)) {
                MessageLog.e(TAG, "[ERROR] startTrackblazerRaceSelectionTest:: Failed to click Races button.")
                return
            }
            game.wait(1.0)

            // Handle any consecutive race warning dialogs that might pop up.
            handleDialogs(args = mapOf("overrideIgnoreConsecutiveRaceWarning" to true))
        }

        // Now check if we are on the Race List screen.
        if (ButtonRaceListFullStats.check(game.imageUtils)) {
            // Update the date first for racing logic.
            updateDate(isOnMainScreen = false)

            MessageLog.i(TAG, "[TEST] Currently on Race List screen. Calling findSuitableTrackblazerRace($consecutiveRaceCount)...")
            val result = racing.findSuitableTrackblazerRace(consecutiveRaceCount)

            if (result != null) {
                val (point, raceData) = result
                MessageLog.i(TAG, "[TEST] Selection Finalized: ${raceData.name} (${raceData.grade}) at (${point.x}, ${point.y}).")
            } else {
                MessageLog.i(TAG, "[TEST] findSuitableTrackblazerRace returned null. No suitable races found.")
            }
        } else {
            MessageLog.e(TAG, "[ERROR] startTrackblazerRaceSelectionTest:: Not on Main Screen or Race List screen. Ending test.")
        }
    }

    /**
     * Debug test for Trackblazer's inventory sync logic.
     */
    fun startTrackblazerInventorySyncTest() {
        MessageLog.i(TAG, "\n[TEST] Now beginning Trackblazer inventory sync test.")

        // If on Main Screen, open Training Items.
        if (checkMainScreen()) {
            MessageLog.i(TAG, "[TEST] Currently on Main Screen. Opening Training Items...")
            if (shopList.openTrainingItemsDialog()) {
                MessageLog.i(TAG, "[TEST] Training Items dialog opened. Calling manageInventoryItems with bDryRun = true and bQuickUseOnly = true...")
                manageInventoryItems(bQuickUseOnly = true, bDryRun = true)
            } else {
                MessageLog.e(TAG, "[ERROR] startTrackblazerInventorySyncTest:: Failed to open Training Items dialog.")
            }
        } else if (ButtonClose.check(game.imageUtils)) {
            // Assume we are already in some dialog, possibly training items.
            MessageLog.i(TAG, "[TEST] Close button detected. Assuming Training Items dialog is open. Calling manageInventoryItems...")
            manageInventoryItems(bQuickUseOnly = true, bDryRun = true)
        } else {
            MessageLog.e(TAG, "[ERROR] startTrackblazerInventorySyncTest:: Not on Main Screen or in a dialog. Ending test.")
        }
    }

    /**
     * Debug test for Trackblazer's buying process logic.
     */
    fun startTrackblazerBuyItemsTest() {
        MessageLog.i(TAG, "\n[TEST] Now beginning Trackblazer buy items test.")

        // If on Main Screen, open the Shop.
        if (checkMainScreen()) {
            MessageLog.i(TAG, "[TEST] Currently on Main Screen. Opening Shop...")
            openShop()
            game.wait(1.0)
        }

        // Check if we are in the Shop.
        if (ButtonTrainingItems.check(game.imageUtils)) {
            MessageLog.i(TAG, "[TEST] Shop detected. Calling buyItems with bDryRun = true...")
            buyItems(bDryRun = true)
        } else {
            MessageLog.e(TAG, "[ERROR] startTrackblazerBuyItemsTest:: Shop not detected. Ending test.")
        }
    }

    // //////////////////////////////////////////////////////////////////////////////////////////////////
    // //////////////////////////////////////////////////////////////////////////////////////////////////

    override fun handleDialogs(dialog: DialogInterface?, args: Map<String, Any>): DialogHandlerResult {
        val result: DialogHandlerResult = super.handleDialogs(dialog, args)
        if (result !is DialogHandlerResult.Unhandled) {
            return result
        }

        when (result.dialog.name) {
            "exchange_complete" -> {
                val boughtItems = args["itemsBought"] as? List<String> ?: emptyList()
                val quickUseItemsOnly = boughtItems.filter { shopList.shopItems[it]?.isQuickUsage == true }

                // With the game's Pro Shop auto-use option on, the game tags some rows "Used"; only those count as used, the rest is queued.
                val bConfirmUseShown =
                    quickUseItemsOnly.isNotEmpty() &&
                        (ButtonConfirmUse.check(game.imageUtils) || TrackblazerShopList.awaitDialog({ ButtonConfirmUse.check(game.imageUtils) }, { game.wait(it, skipWaitingForLoading = true) }))
                val (usedTagNames, unreadableUsedTags) = if (quickUseItemsOnly.isNotEmpty()) shopList.readUsedTagNames() else Pair(emptyList(), 0)
                val (autoUsedItems, remainingQuickUse) = TrackblazerShopList.splitAutoUsedPurchase(boughtItems, quickUseItemsOnly, usedTagNames)
                if (autoUsedItems.isNotEmpty()) {
                    MessageLog.i(TAG, "[TRACKBLAZER] The game used these items automatically on exchange: ${autoUsedItems.joinToString(", ")}.")
                    autoUsedItems.forEach { useInventoryItem(it) }
                    traceItemsUsed(autoUsedItems.map { it to "Used automatically by the game on exchange." })
                }
                if (unreadableUsedTags > 0) {
                    MessageLog.w(TAG, "[WARN] handleDialogs:: $unreadableUsedTags row(s) tagged Used could not be read. Their items stay counted as held.")
                }

                if (quickUseItemsOnly.isNotEmpty() && remainingQuickUse.isEmpty()) {
                    result.dialog.close(game.imageUtils)
                } else if (quickUseItemsOnly.isNotEmpty() && !bConfirmUseShown) {
                    MessageLog.w(TAG, "[WARN] handleDialogs:: The Exchange Complete item list could not be read. Leaving ${remainingQuickUse.joinToString(", ")} counted as held.")
                    result.dialog.close(game.imageUtils)
                } else if (quickUseItemsOnly.isNotEmpty()) {
                    MessageLog.i(TAG, "[TRACKBLAZER] Quick-use items were purchased. Navigating and queuing for usage...")
                    val usedItems = shopList.useSpecificItems(remainingQuickUse, bUseAll = true, reason = "Quick-use after purchase.")
                    usedItems.forEach { useInventoryItem(it.first) }
                    traceItemsUsed(usedItems)

                    if (usedItems.isEmpty()) {
                        // Nothing queued, so Confirm Use is greyed out and tapping it would do nothing.
                        MessageLog.i(TAG, "[TRACKBLAZER] No quick-use item could be queued, so Confirm Use stays greyed out. Closing dialog...")
                        result.dialog.close(game.imageUtils)
                    } else if (result.dialog.ok(game.imageUtils)) {
                        // That tapped the "Confirm Use" button on the "Exchange Complete" dialog.
                        game.wait(0.5)
                        // This clicks the "Use Training Items" button on the "Confirm Use" dialog.
                        handleDialogs(DialogConfirmUse)
                        // This clicks the "Close" button on the "Exchange Complete" dialog after handling quick-use.
                        result.dialog.close(game.imageUtils)
                    } else {
                        // Fallback to closing the dialog if "Confirm Use" button was not found.
                        MessageLog.i(TAG, "[TRACKBLAZER] Quick-use items were identified but the \"Confirm Use\" button was not found. Closing dialog...")
                        result.dialog.close(game.imageUtils)
                    }
                } else {
                    MessageLog.i(TAG, "[TRACKBLAZER] No quick-use items were purchased. Closing dialog...")
                    result.dialog.close(game.imageUtils)
                }
            }

            "confirm_use" -> {
                if (shouldConfirmUseDialog(explicitConfirmUse = (dialog === DialogConfirmUse))) {
                    result.dialog.ok(game.imageUtils)
                } else {
                    MessageLog.w(TAG, "[WARN] handleDialogs:: Unexpected Confirm Use dialog detected; cancelling without spending items.")
                    result.dialog.close(game.imageUtils)
                }
            }

            "shop" -> {
                // Once it gets to Junior Year Early July, the shop will be unlocked for use.
                // But the date update has not happened yet, so we need to check for the previous date instead.
                if (date.year == DateYear.JUNIOR && date.month == DateMonth.JUNE && date.phase == DatePhase.LATE) {
                    MessageLog.i(TAG, "[TRACKBLAZER] Shop unlocked! Initiating the first time buying process.")
                } else {
                    MessageLog.i(TAG, "[TRACKBLAZER] Shop discount detected! Initiating buying process.")
                }

                if (result.dialog.ok(game.imageUtils)) {
                    game.wait(game.dialogWaitDelay)

                    val enteredShop = isInShop()
                    val flags = shopFlagsAfterDialogTap(enteredShop, shopCheckCounter, bInitialShopCheckPerformed)
                    bShouldCheckShop = flags.first
                    shopCheckCounter = flags.second
                    bInitialShopCheckPerformed = flags.third

                    if (!enteredShop) {
                        MessageLog.w(TAG, "[TRACKBLAZER] The Shop did not open after tapping the Shop dialog button. The shop check stays pending for the main screen.")
                        return DialogHandlerResult.Handled(result.dialog)
                    }

                    game.wait(0.5)
                    buyItems()
                    return DialogHandlerResult.Handled(result.dialog)
                } else {
                    MessageLog.e(TAG, "[ERROR] handleDialogs:: Failed to click the OK button on the Shop dialog.")
                    return DialogHandlerResult.Unhandled(result.dialog)
                }
            }

            "training_items" -> {
                MessageLog.i(TAG, "[TRACKBLAZER] Training Items dialog detected. Closing it as it is not currently being handled by a specific process.")
                result.dialog.close(game.imageUtils)
            }

            else -> {
                Log.w(TAG, "[WARN] handleDialogs:: Unknown dialog \"${result.dialog.name}\" detected so it will not be handled.")
                return DialogHandlerResult.Unhandled(result.dialog)
            }
        }

        game.wait(0.5)
        return DialogHandlerResult.Handled(result.dialog)
    }

    override fun handleTrainingEvent() {
        if (!tutorialDisabled) {
            tutorialDisabled =
                if (IconUnityCupTutorialHeader.check(game.imageUtils)) {
                    // If the tutorial is detected, select the second option to close it.
                    MessageLog.i(TAG, "[TRACKBLAZER] Detected tutorial for Trackblazer. Closing it now.")
                    val trainingOptionLocations: ArrayList<Point> = IconTrainingEventHorseshoe.findAll(game.imageUtils)
                    if (trainingOptionLocations.size >= 2) {
                        game.tap(trainingOptionLocations[1].x, trainingOptionLocations[1].y, IconTrainingEventHorseshoe.template.path)
                        true
                    } else {
                        MessageLog.w(TAG, "[WARN] handleTrainingEvent:: Could not find training options to dismiss tutorial.")
                        false
                    }
                } else {
                    MessageLog.i(TAG, "[TRACKBLAZER] Tutorial must have already been dismissed.")
                    super.handleTrainingEvent()
                    true
                }
        } else {
            super.handleTrainingEvent()
        }
    }

    override fun recoverEnergy(sourceBitmap: Bitmap?): Boolean {
        val recovered = super.recoverEnergy(sourceBitmap)
        if (recovered) {
            MessageLog.i(TAG, "[TRACKBLAZER] Resetting $consecutiveRaceCount consecutive race counts due to energy recovery.")
            consecutiveRaceCount = 0
        } else {
            energyRecoveryFailedThisAction = true
        }
        return recovered
    }

    override fun recoverMood(sourceBitmap: Bitmap?, targetMood: Mood): Boolean {
        val (recovered, updatedCount) =
            applyTrackblazerMoodRecovery(
                currentConsecutiveRaceCount = consecutiveRaceCount,
                performRecovery = { super.recoverMood(sourceBitmap, targetMood) },
                onReset = { previous ->
                    MessageLog.i(TAG, "[TRACKBLAZER] Resetting $previous consecutive race counts due to mood recovery.")
                },
            )
        consecutiveRaceCount = updatedCount
        return recovered
    }

    /** Recreation budget: keeps one rec for Senior-year mood by gating energy-recovery calls; mood-recovery calls always pass. */
    override fun handleRecreationDate(recoverMoodIfCompleted: Boolean, allowFinalOuting: Boolean, doDateRecreation: Boolean): Boolean {
        val isMoodRecovery = recoverMoodIfCompleted
        val isSenior = date.year == DateYear.SENIOR
        // A scheduled outing (DATE under an active dating schedule) is user-pinned, so it skips the energy budget.
        val isScheduledOuting = doDateRecreation && isScheduleActive()
        if (!isMoodRecovery && !isScheduledOuting && !isSenior && recreationUsedCount >= recreationUsageCapBeforeSenior) {
            MessageLog.i(
                TAG,
                "[TRACKBLAZER] Recreation budget exhausted ($recreationUsedCount/$recreationUsageCapBeforeSenior) in ${date.year} on energy-recovery call. Reserving remaining rec(s) for Senior-year mood management. Falling back to rest.",
            )
            return false
        }

        val success = super.handleRecreationDate(recoverMoodIfCompleted, allowFinalOuting, doDateRecreation)
        if (success) {
            recreationUsedCount++
            MessageLog.i(TAG, "[TRACKBLAZER] Recreation used. Total this career: $recreationUsedCount.")
        }
        return success
    }

    override fun onConsecutiveRaceWarningDetected(dialog: DialogInterface, args: Map<String, Any>) {
        val okButtonLocation: Point? = ButtonOk.find(game.imageUtils).first

        if (okButtonLocation != null) {
            val ocrText =
                game.imageUtils.performOCRFromReference(
                    okButtonLocation,
                    offsetX = -560,
                    offsetY = -525,
                    width = game.imageUtils.relWidth(690),
                    height = game.imageUtils.relHeight(50),
                    useThreshold = true,
                    useGrayscale = true,
                    scale = 2.0,
                    ocrEngine = "mlkit",
                    debugName = "TrackblazerConsecutiveRaceOCR",
                )

            Log.d(TAG, "[DEBUG] onConsecutiveRaceWarningDetected:: OCR text from consecutive warning: \"$ocrText\"")

            // toIntOrNull: a >10-digit OCR misread overflows Int and toInt() would throw.
            val match = Regex("""([0-9]+)""").find(ocrText)
            val ocrCount = match?.groups?.get(1)?.value?.toIntOrNull() ?: -1

            if (ocrCount != -1) {
                Log.d(TAG, "[DEBUG] onConsecutiveRaceWarningDetected:: OCR detected a count of $ocrCount consecutive races.")

                // Trust OCR as the primary source of truth if it successfully parses a number.
                consecutiveRaceCount = ocrCount
                counterUpdatedByOCR = true
            } else {
                MessageLog.w(TAG, "[WARN] onConsecutiveRaceWarningDetected:: Failed to parse consecutive race count from OCR. Counter will be incremented after race.")
            }
        } else {
            MessageLog.e(TAG, "[ERROR] onConsecutiveRaceWarningDetected:: Failed to find ButtonOk on consecutive race warning screen. Counter will be incremented after race.")
        }

        MessageLog.i(TAG, "[TRACKBLAZER] Current consecutive race count: $consecutiveRaceCount.")
    }

    override fun shouldAllowConsecutiveRace(args: Map<String, Any>): Boolean {
        // Block racing at 0-1 energy with 3+ consecutive races to avoid -30 stat penalty.
        // User can opt out via racing.ignoreLowEnergyRacingBlock setting if they accept the risk.
        if (trainee.energy <= 1 && consecutiveRaceCount >= 3) {
            if (racing.ignoreLowEnergyRacingBlock) {
                MessageLog.w(
                    TAG,
                    "[WARN] shouldAllowConsecutiveRace:: Energy critically low (${trainee.energy}%) with $consecutiveRaceCount consecutive races, but ignoreLowEnergyRacingBlock is enabled. Allowing race.",
                )
            } else {
                val conserveItem = energyItemConservationOrder.firstOrNull { (currentInventory[it] ?: 0) > 0 }
                if (conserveItem != null) {
                    MessageLog.w(
                        TAG,
                        "[WARN] shouldAllowConsecutiveRace:: Energy critically low but $conserveItem exists in inventory. This should have been used in decideNextAction(). Blocking race as safety net.",
                    )
                } else {
                    MessageLog.w(
                        TAG,
                        "[WARN] shouldAllowConsecutiveRace:: Energy is critically low (${trainee.energy}%) with $consecutiveRaceCount consecutive races. Blocking to avoid possible -30 stat penalty.",
                    )
                }
                racing.encounteredRacingPopup = false
                return false
            }
        }

        // A -30 stat penalty can apply starting from 3 consecutive races.
        if (consecutiveRaceCount >= 3) {
            MessageLog.w(TAG, "[WARN] shouldAllowConsecutiveRace:: Current consecutive race count is $consecutiveRaceCount. Note that a -30 stat penalty can apply starting from 3 consecutive races!")
        }

        // Edge case: if there is only 1 turn left before a mandatory race, we can safely race
        // even if it would exceed the limit.
        val turnsRemaining = game.imageUtils.determineTurnsRemainingBeforeNextGoal()
        StatusBoard.goal(date.day, turnsRemaining)
        val onlyOneTurnLeft = turnsRemaining == 1

        // Late December is the last racing opportunity before a mandatory goal race, so ignore the limit.
        val isLateDecember = date.month == DateMonth.DECEMBER && date.phase == DatePhase.LATE

        if (consecutiveRaceCount < (consecutiveRacesLimit + 1) || onlyOneTurnLeft || isLateDecember) {
            if (isLateDecember && consecutiveRaceCount >= (consecutiveRacesLimit + 1)) {
                MessageLog.i(
                    TAG,
                    "[TRACKBLAZER] Consecutive race count $consecutiveRaceCount >= ${consecutiveRacesLimit + 1}, but it is Late December. Ignoring limit to maximize races before mandatory goal race.",
                )
            } else if (onlyOneTurnLeft && consecutiveRaceCount >= (consecutiveRacesLimit + 1)) {
                MessageLog.i(
                    TAG,
                    "[TRACKBLAZER] Consecutive race count $consecutiveRaceCount >= ${consecutiveRacesLimit + 1}, but only 1 turn remains before mandatory race. Racing is safe. Continuing.",
                )
            } else {
                MessageLog.i(TAG, "[TRACKBLAZER] Consecutive race count $consecutiveRaceCount < ${consecutiveRacesLimit + 1}. Continuing.")
            }
            return true
        } else {
            MessageLog.w(TAG, "[WARN] shouldAllowConsecutiveRace:: Consecutive race count $consecutiveRaceCount >= ${consecutiveRacesLimit + 1}. Aborting racing.")
            racing.encounteredRacingPopup = false
            return false
        }
    }

    override fun shouldRecoverMoodFromItems(sourceBitmap: Bitmap): Boolean? {
        val hasMoodItems =
            currentInventory.any { (name, count) ->
                count > 0 && (name == "Berry Sweet Cupcake" || name == "Plain Cupcake")
            }

        val decision = trackblazerMoodRecoveryDecision(bStopItemUseThisTurn, trainee.energy, hasMoodItems)
        when {
            decision == null ->
                MessageLog.i(
                    TAG,
                    "[TRACKBLAZER] Item use is stopped for this turn; falling back to normal mood recovery check (mood=${trainee.mood}, energy=${trainee.energy}%).",
                )
            trainee.energy >= 70 ->
                // If energy is high, we prefer to rest/recover mood naturally to save items.
                MessageLog.i(TAG, "[TRACKBLAZER] Mood is ${trainee.mood} and energy is ${trainee.energy}% (>= 70%). Attempting to recover mood via rest/recreation (saving items).")
            !hasMoodItems ->
                // If energy is low, we prefer to use items. If no items are available, we must rest/recover mood manually as a fallback.
                MessageLog.i(TAG, "[TRACKBLAZER] Mood is ${trainee.mood} and energy is ${trainee.energy}% (< 70%). No mood items are available. Attempting to recover mood via rest/recreation...")
        }
        return decision
    }

    override fun handleRaceEventFallback(): RaceFallbackOutcome {
        if (racing.detectedMandatoryRaceCheck) {
            return super.handleRaceEventFallback()
        }
        ButtonBack.click(game.imageUtils)
        ButtonCancel.click(game.imageUtils)
        ButtonClose.click(game.imageUtils)
        game.wait(1.0)
        val advanced = handleTrackblazerTraining()
        if (!advanced) turnAdvancedThisAction = false
        return RaceFallbackOutcome(shouldStopForMandatoryRace = false, turnAdvanced = advanced)
    }

    override fun handleRaceEvents(isScheduledRace: Boolean): Boolean {
        counterUpdatedByOCR = false

        // Captured before entry so the recorded race keeps its real identity and lookup provenance; null for scheduled and mandatory-ribbon races.
        var tbSelectedEnteredRace: EnteredRace? = null

        // If it's not a scheduled race, we need to apply Trackblazer-specific filtering.
        if (!isScheduledRace) {
            val sourceBitmap = game.imageUtils.getSourceBitmap()

            // Check if we're at a mandatory race screen first (IconRaceDayRibbon or IconGoalRibbon).
            // If we are, we should treat it as a mandatory race and NOT an extra race.
            if (IconRaceDayRibbon.check(game.imageUtils, sourceBitmap = sourceBitmap) || IconGoalRibbon.check(game.imageUtils, sourceBitmap = sourceBitmap)) {
                MessageLog.i(TAG, "[TRACKBLAZER] Mandatory race ribbon detected. Processing as mandatory race.")
                val result = super.handleRaceEvents(true)
                // Mandatory races can bypass executeAction(), so tick both megaphone and shop counters here at most once per real turn.
                if (result) {
                    val updated = megaphoneTurnTracker.tick(trainee.megaphoneTurnCounter, date.day, fromMandatoryRace = true)
                    if (updated != null) {
                        trainee.megaphoneTurnCounter = updated
                        MessageLog.i(TAG, "[TRACKBLAZER] Megaphone duration reduced. Turns remaining: ${trainee.megaphoneTurnCounter}.")
                    }
                    if (megaphoneTurnTracker.lastTickAdvancedTurn) {
                        advanceShopCheckCounter()
                    }
                }
                return result
            }

            MessageLog.i(TAG, "[TRACKBLAZER] Checking for suitable races.")
            // We need to enter the race list to check for predictions and grades.
            // Try both standard Races button and the Race Day variant.
            if (!ButtonRaces.click(game.imageUtils, sourceBitmap = sourceBitmap) && !ButtonRaceDayRace.click(game.imageUtils, sourceBitmap = sourceBitmap)) {
                MessageLog.e(TAG, "[ERROR] handleRaceEvents:: Failed to click Races button.")
                return false
            }
            game.wait(1.0)

            // Handle any consecutive race warning dialogs that might pop up after clicking "Races".
            val dialogResult = handleDialogs()
            if (dialogResult is DialogHandlerResult.Handled &&
                dialogResult.dialog.name == "consecutive_race_warning" &&
                !(racing.enableForceRacing || racing.ignoreConsecutiveRaceWarning) &&
                consecutiveRaceCount > consecutiveRacesLimit &&
                game.imageUtils.determineTurnsRemainingBeforeNextGoal() != 1
            ) {
                MessageLog.i(TAG, "[TRACKBLAZER] Consecutive race warning obeyed. Aborting racing.")
                // Back off the race list so the next handleMainScreen can pass checkMainScreen.
                ButtonBack.click(game.imageUtils)
                game.wait(0.5)
                return false
            }

            val suitableRaceResult = racing.findSuitableTrackblazerRace(consecutiveRaceCount)
            if (suitableRaceResult != null) {
                val suitableRaceLocation = suitableRaceResult.point
                val raceData = suitableRaceResult.raceData
                MessageLog.i(TAG, "[TRACKBLAZER] Found suitable race: ${raceData.name} (${raceData.grade}). Processing items.")

                // Use race-related items (Hammers, Glow Sticks).
                // Skip OP, Pre-debut, and Maiden races as hammers provide no benefit for those grades.
                if (raceData.grade == RaceGrade.G1 || raceData.grade == RaceGrade.G2 || raceData.grade == RaceGrade.G3) {
                    useRaceItems(raceData.grade, raceData.fans)
                    if (bStopItemUseThisTurn && isItemDialogStillOpen()) {
                        MessageLog.w(TAG, "[WARN] handleRaceEvents:: Item dialog remained open after race item cleanup; deferring race tap.")
                        return false
                    }
                } else {
                    MessageLog.i(TAG, "[TRACKBLAZER] Non-G1/G2/G3 race detected (${raceData.grade}). Skipping race item usage.")
                }

                racing.lastRaceGrade = raceData.grade
                tbSelectedEnteredRace = suitableRaceResult.enteredRace
                racing.stageTrackblazerRaceLine(raceData, consecutiveRaceCount)
                game.tap(suitableRaceLocation.x, suitableRaceLocation.y, IconRaceListPredictionDoubleStar.template.path, ignoreWaiting = true)
                game.wait(0.5)
            } else {
                MessageLog.i(TAG, "[TRACKBLAZER] No suitable races found. Backing out and training.")
                ButtonBack.click(game.imageUtils)
                game.wait(0.5)
                return false
            }
        }

        val result = super.handleRaceEvents(isScheduledRace)
        if (result) {
            tbSelectedEnteredRace?.let { recordEnteredRace(it) }
            if (!counterUpdatedByOCR) {
                consecutiveRaceCount++
                MessageLog.i(TAG, "[TRACKBLAZER] Incremented consecutive race count to $consecutiveRaceCount.")
            } else {
                MessageLog.i(TAG, "[TRACKBLAZER] Consecutive race count was already updated by OCR: $consecutiveRaceCount.")
            }

            // Check if we should perform a shop check after this race.
            // Any graded race defined in the settings or any scheduled race should trigger a shop check.
            if (isScheduledRace || shopCheckGrades.contains(racing.lastRaceGrade)) {
                if (shopCheckFrequency <= 1) {
                    if (isScheduledRace) {
                        MessageLog.i(TAG, "[TRACKBLAZER] Scheduled race completed. Shop check will be performed on main screen.")
                    } else {
                        MessageLog.i(TAG, "[TRACKBLAZER] Graded race detected (${racing.lastRaceGrade}). Shop check will be performed on main screen.")
                    }
                    bShouldCheckShop = true
                } else if (shopCheckCounter == 0) {
                    MessageLog.i(TAG, "[TRACKBLAZER] Race completed. Starting shop check counter at 1. Frequency: $shopCheckFrequency.")
                    shopCheckCounter = 1
                }
            }
        }
        return result
    }

    override fun resetDailyFlags() {
        bUsedWhistleToday = false
        bUsedCharmToday = false
        bUsedHammerToday = false
        bStopItemUseThisTurn = false
        bIsIrregularTraining = false
        bHasCheckedIrregularTrainingThisTurn = false
        bCompletedTrainingThisTurn = false
        megaphoneTurnTracker.onNewTurn()
        training.clearAnalysisCache()
    }

    /** Shadow CareerState scenario payload; megaphone turns live on the trainee, not here. */
    override fun scenarioStateSnapshot(): ScenarioState {
        return TrackblazerState.snapshot(
            shopCoins = shopCoins,
            inventory = currentInventory,
            consecutiveRaceCount = consecutiveRaceCount,
            consecutiveRaceCountObserved = counterUpdatedByOCR,
            usedWhistleToday = bUsedWhistleToday,
            usedCharmToday = bUsedCharmToday,
            usedHammerToday = bUsedHammerToday,
            recreationUsedCount = recreationUsedCount,
            megaphoneTurnCounter = trainee.megaphoneTurnCounter,
        )
    }

    override fun onBeforeMainScreenUpdate() {
        // Buy items if a shop check is pending after a race.
        if (bShouldCheckShop) {
            MessageLog.i(TAG, "[TRACKBLAZER] Pending shop check detected! Checking Shop for new items...")
            game.wait(0.5)
            if (openShop()) {
                bShouldCheckShop = false
                buyItems(bAfterRacePurchase = true)
            } else {
                MessageLog.w(TAG, "[WARN] onBeforeMainScreenUpdate:: Failed to open the shop despite pending shop check.")
                // A misfired shop entry can leave a partial shop dialog; back out to the main screen and clear the pending flag so it cannot loop.
                bShouldCheckShop = false
                ButtonBack.click(game.imageUtils)
                game.wait(0.5)
                ButtonCancel.click(game.imageUtils)
                game.wait(0.5)
                ButtonClose.click(game.imageUtils)
                game.wait(0.5)
            }
        }
    }

    override fun onMainScreenEntry() {
        // Before taking any action, check for items to use.
        // This handles Stats, Energy, Mood, and Bad Conditions.
        // Training items are only available starting Turn 13 (Junior Year Early July).
        if (date.day >= 13) {
            if (!bInitialShopCheckPerformed) {
                MessageLog.i(TAG, "[TRACKBLAZER] Performing first-time Shop check for the session...")
                if (openShop()) {
                    buyItems()
                    bInitialShopCheckPerformed = true
                }
            }

            useItems(trainee)
        }
    }

    override fun performMoodRecovery(sourceBitmap: Bitmap, targetMood: Mood): Boolean {
        // If we don't have Cupcakes, we fall back to the standard recovery method.
        return recoverMood(sourceBitmap, targetMood = targetMood)
    }

    /** A scheduled agenda or mandatory/goal race this turn: live checks OR cached turn-start flags, so one missed read cannot skip a race. */
    private fun isRaceCommitmentTurn(): Boolean {
        return cachedMandatoryRaceDay ||
            cachedScheduledRaceDay ||
            cachedGoalRibbonDay ||
            LabelScheduledRace.check(game.imageUtils) ||
            IconRaceDayRibbon.check(game.imageUtils) ||
            IconGoalRibbon.check(game.imageUtils)
    }

    override fun decideNextAction(): MainScreenAction {
        if (bStopItemUseThisTurn && isItemDialogStillOpen()) {
            MessageLog.w(TAG, "[WARN] decideNextAction:: Item dialog is still open after failed cleanup; deferring to dialog dismissal.")
            return MainScreenAction.NONE
        }

        // Summer Training: Train during July and August in Classic/Senior.
        if (date.isSummer() && !(racing.skipSummerTrainingForAgenda && racing.enableUserInGameRaceAgenda)) {
            if (bCompletedTrainingThisTurn) {
                MessageLog.i(TAG, "[TRACKBLAZER] Summer training already completed this turn. Deferring to the race/rest flow.")
                return super.decideNextAction()
            }
            // A skipped agenda race costs more than one camp training.
            if (isRaceCommitmentTurn()) {
                MessageLog.i(TAG, "[TRACKBLAZER] Scheduled/mandatory race this summer turn. Deferring to the race flow instead of camp training.")
                return super.decideNextAction()
            }
            MessageLog.i(TAG, "[TRACKBLAZER] It is Summer. Prioritizing training.")
            decisionTracer?.recordActionChoice(MainScreenAction.TRAIN, "Trackblazer: Summer training (July/August)")
            return MainScreenAction.TRAIN
        }

        // Finale: Train during the final 3 turns (Qualifier, Semifinal, Finals).
        if (date.bIsFinaleSeason && date.day >= 73) {
            if (bCompletedTrainingThisTurn) {
                MessageLog.i(TAG, "[TRACKBLAZER] Finale training already completed this turn. Deferring to the race/rest flow.")
                return super.decideNextAction()
            }
            MessageLog.i(TAG, "[TRACKBLAZER] It is the Finale. Prioritizing training.")
            decisionTracer?.recordActionChoice(MainScreenAction.TRAIN, "Trackblazer: Finale training (turns 73-75)")
            return MainScreenAction.TRAIN
        }

        // A pinned recreation outing outranks everything below except mandatory goal races (checked in shouldDoRecreationToday).
        if (shouldDoRecreationToday()) {
            MessageLog.i(TAG, "[TRACKBLAZER] Dating schedule: pinned recreation turn ${date.day}. Performing the scheduled outing.")
            decisionTracer?.recordActionChoice(MainScreenAction.DATE, "Trackblazer: dating schedule pinned recreation turn ${date.day}")
            return MainScreenAction.DATE
        }

        // Junior turns 13-14 have only OP-grade races (Rival Races unlock at turn 15), so train to build bonds; a scheduled Agenda race wins.
        val isPostDebutBondWindow =
            date.year == DateYear.JUNIOR && date.month == DateMonth.JULY
        if (isPostDebutBondWindow && !LabelScheduledRace.check(game.imageUtils)) {
            MessageLog.i(TAG, "[TRACKBLAZER] Post-debut bond-building window (Junior July, no rival races yet). Prioritizing training.")
            decisionTracer?.recordActionChoice(MainScreenAction.TRAIN, "Trackblazer: post-debut bond-building window (Junior July)")
            return MainScreenAction.TRAIN
        }

        // Avoid racing and training analysis at low energy with 3+ consecutive races to prevent
        // -30 stat penalty. Energy items were already attempted in onMainScreenEntry().
        // However, if a Good-Luck Charm is available, allow training analysis since the charm
        // can bypass high failure chances that come with low energy.
        val hasCharmAvailable = !bUsedCharmToday && !bStopItemUseThisTurn && (currentInventory["Good-Luck Charm"] ?: 0) > 0
        if (trainee.energy <= 10 && consecutiveRaceCount >= 3 && !hasCharmAvailable) {
            // A skipped agenda race costs more than the -30 low-energy penalty.
            if (isRaceCommitmentTurn()) {
                MessageLog.i(TAG, "[TRACKBLAZER] Scheduled/mandatory race detected at low energy. Racing anyway - the race outranks the consecutive-race energy guard.")
                decisionTracer?.recordActionChoice(MainScreenAction.RACE, "Trackblazer: scheduled/mandatory race overrides the low-energy rest guard")
                return MainScreenAction.RACE
            }
            // Before resting, attempt to use a conserved energy item for emergency race recovery.
            val conserveItem = energyItemConservationOrder.firstOrNull { (currentInventory[it] ?: 0) > 0 }
            if (conserveItem != null && !bStopItemUseThisTurn) {
                MessageLog.i(
                    TAG,
                    "[TRACKBLAZER] Energy is low (${trainee.energy}%) with $consecutiveRaceCount consecutive races. Using conserved $conserveItem for emergency recovery.",
                )
                if (shopList.openTrainingItemsDialog()) {
                    bForceUseReservedItem = true
                    val itemsUsed = shopList.useSpecificItems(listOf(conserveItem), reason = "Emergency race recovery to avoid -30 stat penalty.")
                    bForceUseReservedItem = false
                    if (itemsUsed.isEmpty()) {
                        closeItemDialogOrStopTurn()
                    } else if (confirmAndCloseItemDialog(itemsUsed.size)) {
                        itemsUsed.forEach { (name, _) ->
                            val gain = energyGains[name] ?: 0
                            val oldEnergy = trainee.energy
                            trainee.energy = (trainee.energy + gain).coerceAtMost(100)
                            useInventoryItem(name)
                            MessageLog.i(TAG, "[TRACKBLAZER] Emergency recovery: $oldEnergy% -> ${trainee.energy}%.")
                        }
                        traceItemsUsed(itemsUsed)
                    }
                }
                if (bStopItemUseThisTurn && isItemDialogStillOpen()) {
                    MessageLog.w(TAG, "[WARN] decideNextAction:: Item dialog remained open after emergency recovery cleanup; deferring to dialog dismissal.")
                    return MainScreenAction.NONE
                }

                if (trainee.energy > 10) {
                    MessageLog.i(TAG, "[TRACKBLAZER] Energy recovered to ${trainee.energy}%. Resuming normal decision flow.")
                    // Fall through to normal racing/training logic below.
                } else {
                    MessageLog.w(TAG, "[WARN] decideNextAction:: Energy still low (${trainee.energy}%) after emergency recovery. Resting.")
                    decisionTracer?.recordActionChoice(MainScreenAction.REST, "Trackblazer: energy still low (${trainee.energy}%) after emergency recovery")
                    return MainScreenAction.REST
                }
            } else {
                MessageLog.w(
                    TAG,
                    "[WARN] decideNextAction:: Energy is low (${trainee.energy}%) with $consecutiveRaceCount consecutive races and no energy items available. Resting to avoid -30 stat penalty.",
                )
                decisionTracer?.recordActionChoice(
                    MainScreenAction.REST,
                    "Trackblazer: energy ${trainee.energy}% with $consecutiveRaceCount consecutive races, no energy items",
                )
                return MainScreenAction.REST
            }
        }

        if (enableIrregularTraining && date.year > DateYear.JUNIOR && !bHasCheckedIrregularTrainingThisTurn) {
            val isScheduledRace = LabelScheduledRace.check(game.imageUtils)
            val isMandatoryRace = IconRaceDayRibbon.check(game.imageUtils) || IconGoalRibbon.check(game.imageUtils)

            // Also require the cached turn-start flags: one missed live read must not let an irregular-training hijack override a mandatory/scheduled race.
            if (!isScheduledRace && !isMandatoryRace && !cachedMandatoryRaceDay && !cachedScheduledRaceDay && !cachedGoalRibbonDay) {
                // Skip irregular training evaluation when energy is depleted and no charm can offset the failure chance.
                if (trainee.energy <= 0 && !hasCharmAvailable) {
                    MessageLog.i(TAG, "[TRACKBLAZER] Skipping Irregular Training evaluation as energy is ${trainee.energy}% with no Good-Luck Charm available.")
                    bHasCheckedIrregularTrainingThisTurn = true
                } else if (ButtonTraining.click(game.imageUtils)) {
                    game.wait(game.dialogWaitDelay)

                    val isIrregularEvaluation = true
                    val hasCharm = !bUsedCharmToday && !bStopItemUseThisTurn && (currentInventory["Good-Luck Charm"] ?: 0) > 0
                    training.analyzeTrainings(mapOf("ignoreFailureChance" to hasCharm, "isIrregularEvaluation" to isIrregularEvaluation))

                    val bestTraining = training.recommendTraining(isIrregularEvaluation = isIrregularEvaluation)
                    if (bestTraining != null && training.lastSelectionSource != SelectionSource.ANALYSIS) {
                        MessageLog.i(TAG, "[TRACKBLAZER] Pre-screen evaluation used fallback (${training.lastSelectionSource}): $bestTraining.")
                    }

                    if (bestTraining != null) {
                        // Stay on the training screen in order to perform the training.
                        MessageLog.i(TAG, "[TRACKBLAZER] Valid Irregular Training found ($bestTraining). Hijacking turn.")

                        bIsIrregularTraining = true
                        decisionTracer?.recordActionChoice(MainScreenAction.TRAIN, "Trackblazer: irregular training hijack ($bestTraining)")
                        return MainScreenAction.TRAIN
                    } else {
                        MessageLog.i(TAG, "[TRACKBLAZER] No valid Irregular Training found. Backing out to resume racing logic.")
                        ButtonBack.click(game.imageUtils)
                        game.wait(game.dialogWaitDelay)

                        // Mark that we've checked for Irregular Training this turn to avoid looping.
                        bHasCheckedIrregularTrainingThisTurn = true
                    }
                } else {
                    // Mark done for this turn to avoid a tight retry loop.
                    MessageLog.w(
                        TAG,
                        "[WARN] decideNextAction:: Irregular Training evaluation could not click ButtonTraining. Skipping this turn's check.",
                    )
                    bHasCheckedIrregularTrainingThisTurn = true
                }
            }
        }

        // Otherwise, use base class decision logic.
        return super.decideNextAction()
    }

    override fun executeAction(action: MainScreenAction, bIsScheduledRaceDay: Boolean): Boolean {
        megaphoneTurnTracker.beginAction()
        try {
            energyRecoveryFailedThisAction = false
            turnAdvancedThisAction = true
            val result =
                when (action) {
                    MainScreenAction.TRAIN -> {
                        if (bForcedWitTraining) {
                            super.executeAction(action, bIsScheduledRaceDay).also {
                                turnAdvancedThisAction = bLastActionTurnAdvanced
                            }
                        } else {
                            MessageLog.i(TAG, "[TRACKBLAZER] Decision made to train.")
                            StatusBoard.action("training", null)
                            val advanced = handleTrackblazerTraining()
                            bHasCheckedDateThisTurn = false
                            // This fast path skips super.executeAction, so rearm the base CareerState here (also covers the virtual RECOVER_MOOD -> TRAIN redispatch).
                            if (advanced) armCareerStateForNewTurn()
                            bLastActionTurnAdvanced = advanced
                            turnAdvancedThisAction = advanced
                            true
                        }
                    }

                    else -> {
                        super.executeAction(action, bIsScheduledRaceDay).also {
                            turnAdvancedThisAction = bLastActionTurnAdvanced
                        }
                    }
                }

            // A failed energy recovery or an unadvanced action did not end the turn, so the megaphone and shop counters keep their turn.
            if (shouldAdvanceTrackblazerTurnCounters(result, action, energyRecoveryFailedThisAction, turnAdvancedThisAction)) {
                // Consume both turn-advance latches so recursive executeAction(RECOVER_MOOD -> TRAIN) never ticks counters twice.
                turnAdvancedThisAction = false
                bLastActionTurnAdvanced = false
                if (shouldResetConsecutiveRacesForAction(action) && consecutiveRaceCount > 0) {
                    MessageLog.i(TAG, "[TRACKBLAZER] Resetting $consecutiveRaceCount consecutive race counts after $action completed.")
                    consecutiveRaceCount = 0
                }
                advanceEndOfTurnCounters()
            }

            return result
        } finally {
            megaphoneTurnTracker.endAction()
        }
    }

    override fun handleStandaloneRace(): Boolean {
        val raced = super.handleStandaloneRace()
        if (raced) {
            consecutiveRaceCount++
            advanceEndOfTurnCounters()
        }
        return raced
    }

    override fun onInfirmaryVisitCompletedTurn() {
        super.onInfirmaryVisitCompletedTurn()
        if (consecutiveRaceCount > 0) {
            MessageLog.i(TAG, "[TRACKBLAZER] Resetting $consecutiveRaceCount consecutive race counts after Infirmary visit completed.")
            consecutiveRaceCount = 0
        }
        advanceEndOfTurnCounters()
    }

    private fun advanceShopCheckCounter() {
        if (shopCheckCounter > 0) {
            shopCheckCounter++
            if (shopCheckCounter >= shopCheckFrequency) {
                MessageLog.i(TAG, "[TRACKBLAZER] Shop check frequency reached ($shopCheckCounter / $shopCheckFrequency). Shop check will be performed on main screen.")
                bShouldCheckShop = true
                shopCheckCounter = 0
            } else {
                MessageLog.i(TAG, "[TRACKBLAZER] Shop check counter: $shopCheckCounter / $shopCheckFrequency. Next check in ${shopCheckFrequency - shopCheckCounter} day(s).")
            }
        }
    }

    private fun advanceEndOfTurnCounters() {
        // Turn is over, decrement megaphone and shop counters at most once per real turn.
        val updated = megaphoneTurnTracker.tick(trainee.megaphoneTurnCounter, date.day, fromMandatoryRace = false)
        if (updated != null) {
            trainee.megaphoneTurnCounter = updated
            MessageLog.i(TAG, "[TRACKBLAZER] Megaphone duration reduced. Turns remaining: ${trainee.megaphoneTurnCounter}.")
        }
        if (megaphoneTurnTracker.lastTickAdvancedTurn) {
            advanceShopCheckCounter()
        }
    }

    override fun onRecoveryDialogCompletedTurn(dialogName: String) {
        super.onRecoveryDialogCompletedTurn(dialogName)
        if (consecutiveRaceCount > 0) {
            MessageLog.i(TAG, "[TRACKBLAZER] Resetting $consecutiveRaceCount consecutive race counts after recovery dialog \"$dialogName\" completed.")
            consecutiveRaceCount = 0
        }
        advanceEndOfTurnCounters()
    }

    override fun onRaceWin() {
        MessageLog.i(TAG, "[TRACKBLAZER] Rival Race win detected via post-race popup.")
        if (shopCheckFrequency <= 1) {
            bShouldCheckShop = true
        } else if (shopCheckCounter == 0) {
            MessageLog.i(TAG, "[TRACKBLAZER] Rival Race win detected. Starting shop check counter at 1. Frequency: $shopCheckFrequency.")
            shopCheckCounter = 1
        }
    }

    // //////////////////////////////////////////////////////////////////////////////////////////////////
    // //////////////////////////////////////////////////////////////////////////////////////////////////

    /**
     * Checks whether the Shop screen is open, retrying while the screen is still sliding in.
     *
     * @param tries The number of frames to check, 0.5 seconds apart.
     * @return True if the Shop screen is open, false otherwise.
     */
    private fun isInShop(tries: Int = 5): Boolean =
        awaitShopOpen(
            tries,
            {
                // ButtonTrainingItems also matches Main's quick-access button, so ButtonHomeFullStats (Main only) rules that out on the same frame.
                val sourceBitmap = game.imageUtils.getSourceBitmap()
                ButtonTrainingItems.check(game.imageUtils, sourceBitmap = sourceBitmap) && !ButtonHomeFullStats.check(game.imageUtils, sourceBitmap = sourceBitmap)
            },
            { game.wait(0.5) },
        )

    /**
     * Opens the Shop UI.
     *
     * @param tries The number of scan attempts to perform to find the shop button.
     * @return True if the shop was opened successfully, false otherwise.
     */
    fun openShop(tries: Int = 5): Boolean {
        StatusBoard.action("shop", null)
        // ButtonTrainingItems can also match the Main screen's quick-access button, so ButtonHomeFullStats (Main only) disambiguates.
        if (ButtonTrainingItems.check(game.imageUtils) && !ButtonHomeFullStats.check(game.imageUtils)) {
            return true
        }

        if (ButtonShopTrackblazer.click(game.imageUtils, tries = tries)) {
            game.wait(game.dialogWaitDelay)

            // A shop dialog can intercept the tap; dismiss it and re-verify before reporting success.
            val detectedDialog = DialogUtils.getDialog(game.imageUtils)
            if (detectedDialog != null && detectedDialog.name == "shop") {
                MessageLog.i(TAG, "[TRACKBLAZER] Shop dialog intercepted the shop button. Entering via dialog...")
                if (detectedDialog.ok(game.imageUtils)) {
                    game.wait(game.dialogWaitDelay)
                }
            }

            if (isInShop()) {
                return true
            }

            MessageLog.e(TAG, "[ERROR] openShop:: Clicked the shop button but the Training Items screen never opened.")
            return false
        }

        val detectedDialog = DialogUtils.getDialog(game.imageUtils)
        if (detectedDialog != null && detectedDialog.name == "shop") {
            MessageLog.i(TAG, "[TRACKBLAZER] Shop dialog detected while trying to open the shop. Entering via dialog...")
            if (detectedDialog.ok(game.imageUtils)) {
                game.wait(game.dialogWaitDelay)
                return isInShop()
            }
        }

        MessageLog.e(TAG, "[ERROR] openShop:: Unable to open the Shop due to failing to find its button.")
        return false
    }

    /**
     * Reads the Shop Coins amount via OCR and updates our internal count.
     *
     * @return True if the Shop Coins amount was updated successfully, false otherwise.
     */
    fun updateShopCoins(): Boolean {
        MessageLog.i(TAG, "[TRACKBLAZER] Updating current amount of Shop Coins...")
        game.wait(1.0)
        val (trainingItemsButtonLocation, sourceBitmap) = ButtonTrainingItems.find(game.imageUtils, tries = 30)
        if (trainingItemsButtonLocation == null) {
            MessageLog.e(TAG, "[ERROR] updateShopCoins:: Failed to find Training Items button.")
            return false
        }
        val coinText =
            game.imageUtils.performOCROnRegion(
                sourceBitmap,
                game.imageUtils.relX(trainingItemsButtonLocation.x, -35),
                game.imageUtils.relY(trainingItemsButtonLocation.y, 80),
                game.imageUtils.relWidth(180),
                game.imageUtils.relHeight(65),
                useThreshold = false,
                useGrayscale = true,
                scale = 2.0,
                ocrEngine = "mlkit",
                debugName = "ShopCoins",
            )

        try {
            val cleanedText = coinText.replace(Regex("[^0-9]"), "")
            if (cleanedText.isEmpty()) {
                MessageLog.w(TAG, "[WARN] updateShopCoins:: Parsed empty string for Shop Coins from raw text: \"$coinText\".")
            } else {
                shopCoins = cleanedText.toInt()
                MessageLog.i(TAG, "[INFO] Current Shop Coins: $shopCoins (Raw OCR text: \"$coinText\")")
            }
        } catch (_: NumberFormatException) {
            MessageLog.e(TAG, "[ERROR] updateShopCoins:: Failed to parse Shop Coins from OCR text: \"$coinText\".")
        }

        return true
    }

    /**
     * Starts the process to buy items from the Shop.
     *
     * @param priorityList An ordered list of item names to buy. Defaults to an empty list.
     * @param bDryRun If true, only logs intentions without performing any clicks.
     * @param bAfterRacePurchase If true, indicates this process was triggered by a post-race shop check.
     */
    fun buyItems(priorityList: List<String> = listOf(), bDryRun: Boolean = false, bAfterRacePurchase: Boolean = false) {
        val finalPriorityList = priorityList.ifEmpty { getPriorityList() }

        if (bAfterRacePurchase) {
            MessageLog.i(TAG, "[TRACKBLAZER] Buying extra items after participating in a race...")
        }
        MessageLog.i(TAG, "[TRACKBLAZER] Initiating buying process.")

        // Update current coins via OCR before buying.
        if (!updateShopCoins()) {
            MessageLog.w(TAG, "[TRACKBLAZER] Aborting buying process due to failed Shop Coins update.")
            return
        }
        MessageLog.i(TAG, "[TRACKBLAZER] Initial Shop Coins: $shopCoins")

        // If the shop coins are 0, it is possible that the OCR failed to read them correctly.
        // In this case, we will initiate a "Force Purchase" process to attempt to buy items until we can't anymore.
        val bForcePurchase = shopCoins == 0
        if (bForcePurchase) {
            MessageLog.i(TAG, "[TRACKBLAZER] Shop coins read as 0. This may be an OCR failure. Initiating Force Purchase mode.")
        }

        val inventoryLimits =
            finalPriorityList.associateWith { itemName ->
                val itemCount = currentInventory[itemName] ?: 0
                val isBadConditionItem = badConditionMap.containsKey(itemName) || itemName == "Miracle Cure"
                val isGoodConditionItem = goodConditionMap.containsKey(itemName)

                val maxLimit =
                    if (isBadConditionItem || isGoodConditionItem) {
                        // Stockpile items go before the "already have one" guard, which would otherwise stop the stockpile at 1.
                        if (isBadConditionItem && (itemName == "Miracle Cure" || itemName == "Rich Hand Cream")) {
                            5
                        } else if (itemCount >= 1) {
                            0
                        } else {
                            // Check if the condition is active/inactive.
                            if (isBadConditionItem) {
                                val condition = badConditionMap[itemName]
                                if (condition != null && trainee.currentNegativeStatuses.contains(condition)) {
                                    1
                                } else {
                                    0
                                }
                            } else {
                                val condition = goodConditionMap[itemName]
                                if (condition != null && !trainee.currentPositiveStatuses.contains(condition)) {
                                    1
                                } else {
                                    0
                                }
                            }
                        }
                    } else {
                        5
                    }

                (maxLimit - itemCount).coerceAtLeast(0)
            }

        val filteredPriorityList = finalPriorityList.filter { (inventoryLimits[it] ?: 0) > 0 }

        if (filteredPriorityList.isEmpty()) {
            MessageLog.v(TAG, getInventorySummary(withDividers = true))
        } else if (bDryRun) {
            shopList.buyItems(filteredPriorityList, shopCoins, inventoryLimits, bDryRun = true, bForcePurchase = bForcePurchase)
            return
        }

        val itemsBought = shopList.buyItems(filteredPriorityList, shopCoins, inventoryLimits, bForcePurchase = bForcePurchase)
        if (itemsBought.isNotEmpty()) {
            // Update internal inventory.
            val nextInventory = currentInventory.toMutableMap()
            itemsBought.forEach { itemName ->
                nextInventory[itemName] = (nextInventory[itemName] ?: 0) + 1
            }
            currentInventory = nextInventory.toMap()

            // Handle "Exchange Complete" dialog.
            if (handleDialogs(DialogExchangeComplete, args = mapOf("itemsBought" to itemsBought)) is DialogHandlerResult.Handled) {
                MessageLog.i(TAG, "[TRACKBLAZER] Successfully handled \"Exchange Complete\" dialog.")

                // Update internal coins count via OCR after purchase.
                updateShopCoins()
                MessageLog.i(TAG, "[TRACKBLAZER] Remaining Shop Coins: $shopCoins")

                ButtonBack.click(game.imageUtils)
                game.wait(2.0)
            }
        }

        // Exit the Shop to return to the Main screen.
        MessageLog.i(TAG, "[TRACKBLAZER] Shop process complete. Returning up to the previous screen.")
        ButtonBack.click(game.imageUtils)
        game.wait(1.0)
    }

    /**
     * Generates a priority list of items to buy based on current state and rules.
     *
     * @return An ordered list of item names.
     */
    private fun getPriorityList(): List<String> {
        val topStats = training.statPrioritization.take(3)
        val priorityList = mutableListOf<String>()

        // 1. Top Tier Priorities (Good-Luck Charms, Hammers, Glow Sticks, Priority heals, Priority Energy/Bond).
        priorityList.add("Good-Luck Charm")
        priorityList.add("Master Cleat Hammer")
        priorityList.add("Artisan Cleat Hammer")
        priorityList.add("Glow Sticks")

        // 1b. Summer Camp Prep Window: before Classic/Senior camp, promote training-effect items and the energy combo above stat scrolls. Duplicate later entries are idempotent.
        val isPreSummerCampWindow = isInPreSummerCampPrepWindow()
        if (isPreSummerCampWindow) {
            MessageLog.i(TAG, "[TRACKBLAZER] Pre-summer-camp prep window active. Promoting training-effect and energy-combo items to top priority.")
            priorityList.add("Empowering Megaphone")
            priorityList.add("Motivating Megaphone")
            topStats.forEach { stat ->
                val ankleWeight =
                    when (stat) {
                        StatName.SPEED -> "Speed Ankle Weights"
                        StatName.STAMINA -> "Stamina Ankle Weights"
                        StatName.POWER -> "Power Ankle Weights"
                        StatName.GUTS -> "Guts Ankle Weights"
                        else -> null
                    }
                if (ankleWeight != null) priorityList.add(ankleWeight)
            }
            priorityList.add("Reset Whistle")
            priorityList.add("Royal Kale Juice")
            priorityList.add("Plain Cupcake")
        }

        priorityList.add("Royal Kale Juice")
        priorityList.add("Grilled Carrots")
        priorityList.add("Rich Hand Cream")
        priorityList.add("Miracle Cure")

        // 2. Stats (Excluding Notepads).
        val statsOrdered = listOf("Scroll", "Manual")
        val statNamesOrdered = listOf("Speed", "Stamina", "Power", "Guts", "Wit")
        statsOrdered.forEach { type ->
            statNamesOrdered.forEach { name ->
                priorityList.add("$name $type")
            }
        }

        // 3. Energy + Mood.
        priorityList.add("Vita 65")
        priorityList.add("Vita 40")
        priorityList.add("Vita 20")
        priorityList.add("Berry Sweet Cupcake")
        priorityList.add("Plain Cupcake")

        // 4. Training Effects (Megaphones and specific Ankle Weights).
        priorityList.add("Empowering Megaphone")
        priorityList.add("Motivating Megaphone")
        topStats.forEach { stat ->
            val ankleWeight =
                when (stat) {
                    StatName.SPEED -> "Speed Ankle Weights"
                    StatName.STAMINA -> "Stamina Ankle Weights"
                    StatName.POWER -> "Power Ankle Weights"
                    StatName.GUTS -> "Guts Ankle Weights"
                    else -> null
                }
            if (ankleWeight != null) priorityList.add(ankleWeight)
        }
        priorityList.add("Coaching Megaphone")
        priorityList.add("Reset Whistle")

        // 5. Heal Bad Conditions (Non-priority ones, limit 1 logic is handled in buyItems()).
        priorityList.add("Fluffy Pillow")
        priorityList.add("Pocket Planner")
        priorityList.add("Smart Scale")
        priorityList.add("Aroma Diffuser")
        priorityList.add("Practice Drills DVD")

        // 6. Training Facilities (Top 3 stats only).
        topStats.forEach { stat ->
            val trainingApp =
                when (stat) {
                    StatName.SPEED -> "Speed Training Application"
                    StatName.STAMINA -> "Stamina Training Application"
                    StatName.POWER -> "Power Training Application"
                    StatName.GUTS -> "Guts Training Application"
                    StatName.WIT -> "Wit Training Application"
                }
            priorityList.add(trainingApp)
        }

        // 7. Other Energy Items.
        // Energy Drink MAX EX is deliberately absent: nothing consumes it. It is not in
        // energyItemNames or energyGains, it is not a stat or heal item, and no handleInlineUsage
        // branch matches it, so a bought copy sits in the bag forever. Listing it here only mattered
        // while trackblazerExcludedItems hid it by default; anyone editing that list would have
        // bought up to 5 at 50 coins for nothing. Wire up a usage path before adding it back.
        priorityList.add("Energy Drink MAX")

        // 8. Good Condition Items
        priorityList.add("Pretty Mirror")
        priorityList.add("Reporter's Binoculars")
        priorityList.add("Master Practice Guide")
        priorityList.add("Scholar's Hat")

        return priorityList
    }

    /** Classic/Senior June, the month before camp: stock Megaphones, Ankle Weights, Reset Whistles and the Kale + Cupcake combo. */
    private fun isInPreSummerCampPrepWindow(): Boolean {
        val isTargetYear = date.year == DateYear.CLASSIC || date.year == DateYear.SENIOR
        val isPrepMonth = date.month == DateMonth.JUNE
        return isTargetYear && isPrepMonth
    }

    /**
     * Decrements an item's count in the internal inventory.
     *
     * @param itemName The name of the item used.
     */
    private fun useInventoryItem(itemName: String) {
        val nextInventory = currentInventory.toMutableMap()
        val count = nextInventory[itemName] ?: 0
        if (count > 0) {
            nextInventory[itemName] = count - 1
            MessageLog.i(TAG, "[TRACKBLAZER] Decremented $itemName. Remaining: ${nextInventory[itemName]}.")
        }
        currentInventory = nextInventory.toMap()
    }

    /** Records items just used on the decision trace; Good-Luck Charm and Reset Whistle have their own records. */
    private fun traceItemsUsed(items: List<Pair<String, String>>) {
        for ((name, reason) in items) {
            when (name) {
                "Good-Luck Charm" -> decisionTracer?.recordCharmGate(queued = true)
                "Reset Whistle" -> Unit
                else -> decisionTracer?.recordItemDecision(name, DecisionTracer.ItemVerdict.USED, reason)
            }
        }
    }

    /** Re-checks the current screen to see whether the Confirm Use or Training Items dialog is still open. */
    private fun isItemDialogStillOpen(): Boolean {
        val bitmap = game.imageUtils.getSourceBitmap()
        if (ButtonUseTrainingItems.check(game.imageUtils, sourceBitmap = bitmap) ||
            ButtonConfirmUse.check(game.imageUtils, sourceBitmap = bitmap)
        ) {
            return true
        }
        val name = DialogUtils.getDialog(game.imageUtils, bitmap = bitmap)?.name
        return name == DialogConfirmUse.name || name == DialogTrainingItems.name
    }

    /** Closes the Training Items dialog, or stops item use for this turn if the dialog stays open after a failed close. */
    private fun closeItemDialogOrStopTurn(tries: Int = 5) {
        if (ButtonClose.click(game.imageUtils, tries = tries)) {
            game.wait(game.dialogWaitDelay)
        } else if (isItemDialogStillOpen()) {
            bStopItemUseThisTurn = true
            MessageLog.w(TAG, "[WARN] closeItemDialogOrStopTurn:: Training Items dialog remained open after failed close; stopping item use for this turn without confirming.")
        }
    }

    /**
     * Confirms the usage of items and closes the Training Items dialog.
     *
     * @param itemsUsedCount The number of items used during this pass to determine the animation delay.
     * @return False if Confirm Use was greyed out or either confirmation click failed without applying items.
     */
    private fun confirmAndCloseItemDialog(itemsUsedCount: Int = 1): Boolean {
        if (ButtonConfirmUse.checkDisabled(game.imageUtils) == true) {
            MessageLog.w(TAG, "[WARN] confirmAndCloseItemDialog:: Confirm Use is greyed out, so no item was queued. Closing the dialog without confirming.")
            closeItemDialogOrStopTurn()
            return false
        }
        MessageLog.i(TAG, "[TRACKBLAZER] Confirming usage of $itemsUsedCount items.")
        val outcome =
            confirmItemDialogClicks(
                clickConfirmUse = { ButtonConfirmUse.click(game.imageUtils, tries = 5) },
                clickUseItems = { ButtonUseTrainingItems.click(game.imageUtils, tries = 5) },
                waitDialog = { game.wait(game.dialogWaitDelay) },
                clickCancel = { ButtonCancel.click(game.imageUtils, tries = 5) },
                clickClose = { ButtonClose.click(game.imageUtils, tries = 5) },
                isItemDialogOpen = { isItemDialogStillOpen() },
                onConfirmUseFailed = {
                    MessageLog.w(TAG, "[WARN] confirmAndCloseItemDialog:: Failed to click Confirm Use. Closing the dialog without confirming.")
                },
                onUseItemsFailed = {
                    MessageLog.w(TAG, "[WARN] confirmAndCloseItemDialog:: Failed to click Use Training Items. Cancelling confirmation and closing dialog.")
                },
            )
        when (outcome) {
            ItemDialogConfirmOutcome.CONFIRMED -> Unit
            ItemDialogConfirmOutcome.CLOSED_WITHOUT_CONFIRMING -> return false
            ItemDialogConfirmOutcome.DIALOG_STILL_OPEN -> {
                bStopItemUseThisTurn = true
                MessageLog.w(TAG, "[WARN] confirmAndCloseItemDialog:: Item dialog is still open after failed cleanup; stopping item use for this turn without confirming.")
                return false
            }
        }

        // Lengthy delay here for the animation to finish.
        // We increase the delay by a second for each additional item to be used after 3 items.
        val animationDelay = if (itemsUsedCount > 3) 4.0 + (itemsUsedCount - 3) else 4.0
        MessageLog.i(TAG, "[TRACKBLAZER] Waiting for animation to finish (Delay: $animationDelay seconds).")
        game.wait(animationDelay)

        // Finalize by closing the dialog.
        MessageLog.i(TAG, "[TRACKBLAZER] Closing training items dialog.")
        if (ButtonClose.check(game.imageUtils, tries = 50)) {
            game.wait(1.0)
            ButtonClose.click(game.imageUtils)
            game.wait(1.0)
        }

        // Clear the training analysis cache so that the bot re-evaluates the training options if it re-enters the training screen.
        training.clearAnalysisCache()
        return true
    }

    /**
     * Clicks the plus button for an item in the item list and updates inventory.
     *
     * @param itemName The name of the item.
     * @param entry The ScrollListEntry of the item.
     * @param logMessage The message to log when clicking.
     * @param nextInventory The current inventory map being updated during this pass.
     * @param recheck If true, captures a fresh crop of the entry to re-verify the button state.
     * @param reason Optional reason for using the item.
     * @return True if the button was clicked, false otherwise.
     */
    private fun clickItemPlusButton(itemName: String, entry: ScrollListEntry, logMessage: String, nextInventory: MutableMap<String, Int>, recheck: Boolean = false, reason: String? = null): Boolean {
        val bitmapToUse: Bitmap =
            if (recheck) {
                // Let button states update (cupcakes enable after Kale Juice is queued) before the fresh crop.
                game.wait(0.3)
                val source = game.imageUtils.getSourceBitmap()
                game.imageUtils.createSafeBitmap(source, entry.bbox.x, entry.bbox.y, entry.bbox.w, entry.bbox.h, "recheck item")
            } else {
                entry.bitmap
            } ?: return false

        if (ButtonSkillUp.checkDisabled(game.imageUtils, bitmapToUse) == true) {
            if (recheck) MessageLog.w(TAG, "[TRACKBLAZER] \"$itemName\" still reads disabled on recheck. Skipping it.")
            return false
        }

        val plusPoint = ButtonSkillUp.findImageWithBitmap(game.imageUtils, bitmapToUse)
        if (plusPoint != null) {
            MessageLog.i(TAG, logMessage)
            if (!game.tap(entry.bbox.x + plusPoint.x, entry.bbox.y + plusPoint.y)) {
                MessageLog.w(TAG, "[TRACKBLAZER] Tap on \"$itemName\" plus button was rejected; not counting item as staged.")
                return false
            }

            // Update the provided inventory map.
            val count = nextInventory[itemName] ?: 0
            if (count > 0) {
                nextInventory[itemName] = count - 1
                MessageLog.i(TAG, "[TRACKBLAZER] Decremented $itemName. Remaining: ${nextInventory[itemName]}.")
            }

            return true
        }
        return false
    }

    /**
     * Re-analyzes and re-recommends trainings with `ignoreFailureChance = false` when a selected training exceeded the
     * failure limit before [useItems] ran and no Good-Luck Charm was actually applied this turn (phantom cached stock,
     * conserved charm, below-20% gap, or confirm rollback). [selectedExceededLimit] and [selectedFail] must be snapshotted
     * before [useItems] because confirming any non-charm item clears `trainingMap`.
     */
    private fun revalidateIfUncharmed(
        trainingSelected: StatName?,
        selectedExceededLimit: Boolean,
        selectedFail: Int,
        isIrregularEvaluation: Boolean = false,
    ): StatName? {
        if (
            !needsUncharmedRevalidation(
                trainingSelected = trainingSelected,
                usedCharmToday = bUsedCharmToday,
                selectedExceedsFailureLimit = selectedExceededLimit,
            )
        ) {
            return trainingSelected
        }
        MessageLog.w(
            TAG,
            "[WARN] $trainingSelected ($selectedFail% fail) exceeded failure limit with no Good-Luck Charm applied. Re-analyzing trainings without ignoring failure chance.",
        )
        training.analyzeTrainings(mapOf("ignoreFailureChance" to false, "isIrregularEvaluation" to isIrregularEvaluation))
        if (!training.analysisCompleted) {
            MessageLog.w(TAG, "[WARN] Re-analysis without Good-Luck Charm did not complete. Abandoning $trainingSelected.")
            return null
        }
        return training.recommendTraining(isIrregularEvaluation = isIrregularEvaluation)
    }

    /**
     * Revalidates an over-limit pick before [useItems] whenever no Good-Luck Charm is planned for it (no stock,
     * conserved, pre-debut, or below 20% failure chance) so Ankle Weights and Megaphones are never spent on a pick
     * that revalidation will drop or replace. Returns the pick and its pre-item failure-limit snapshot for the
     * post-[useItems] phantom-charm safety check.
     */
    private fun revalidateBeforeItemsIfNoCharmPlanned(
        trainingSelected: StatName?,
        isIrregularEvaluation: Boolean = false,
    ): Triple<StatName?, Boolean, Int> {
        if (trainingSelected == null) return Triple(null, false, -1)
        var selected: StatName? = trainingSelected
        var exceededLimit = training.exceedsFailureThreshold(trainingSelected)
        var failChance = training.failureChanceFor(trainingSelected) ?: -1
        if (exceededLimit) {
            val charmPlanned =
                isCharmPlannedThisTurn(
                    usedCharmToday = bUsedCharmToday,
                    day = date.day,
                    failureChance = failChance,
                    charmCount = if (bStopItemUseThisTurn) 0 else currentInventory["Good-Luck Charm"] ?: 0,
                    conserveTrainingEffectItems = shouldConserveTrainingEffectItems(trainingSelected, trainee),
                )
            if (!charmPlanned) {
                selected = revalidateIfUncharmed(trainingSelected, selectedExceededLimit = true, selectedFail = failChance, isIrregularEvaluation = isIrregularEvaluation)
                exceededLimit = selected != null && training.exceedsFailureThreshold(selected)
                failChance = training.failureChanceFor(selected) ?: -1
            }
        }
        return Triple(selected, exceededLimit, failChance)
    }

    /**
     * Handles the specialized training process for Trackblazer, including item usage.
     */
    private fun handleTrackblazerTraining(): Boolean {
        MessageLog.i(TAG, "[TRACKBLAZER] Starting specialized Training process.")
        var advanced = false

        // Fast path: Already on the training screen from irregular training evaluation.
        if (bIsIrregularTraining) {
            MessageLog.i(TAG, "[TRACKBLAZER] Using existing irregular training analysis (already on Training screen).")
            var trainingSelected: StatName? = training.recommendTraining(isIrregularEvaluation = true)
            if (trainingSelected != null && training.lastSelectionSource != SelectionSource.ANALYSIS) {
                MessageLog.i(TAG, "[TRACKBLAZER] On-screen evaluation used fallback (${training.lastSelectionSource}): $trainingSelected.")
            }

            // Revalidate before useItems() when no charm is planned (avoids spending Ankle Weights / Megaphone on a dropped pick),
            // and snapshot failure-limit state before useItems() clears trainingMap.
            val (preValidatedIrregular, irregularExceededLimit, irregularFail) =
                revalidateBeforeItemsIfNoCharmPlanned(trainingSelected, isIrregularEvaluation = true)
            trainingSelected = preValidatedIrregular
            val irregularRequireCharm = irregularExceededLimit && !bUsedCharmToday
            // Skip useItems() on a null pick so confirming a non-training item cannot wipe skippedTrainingMap before recovery/force checks.
            if (date.day >= 13 && trainingSelected != null) {
                useItems(trainee, trainingSelected, requireCharmForTraining = irregularRequireCharm)
            }
            if (bStopItemUseThisTurn && isItemDialogStillOpen()) {
                decisionTracer?.markTrainingAbortedForRetry(trainingSelected, "item dialog stayed open")
                bIsIrregularTraining = false
                return false
            }
            trainingSelected = revalidateIfUncharmed(trainingSelected, irregularExceededLimit, irregularFail, isIrregularEvaluation = true)
            if (date.day >= 13 && irregularRequireCharm && !bUsedCharmToday && trainingSelected != null) {
                useItems(trainee, trainingSelected)
            }
            if (bStopItemUseThisTurn && isItemDialogStillOpen()) {
                decisionTracer?.markTrainingAbortedForRetry(trainingSelected, "item dialog stayed open")
                bIsIrregularTraining = false
                return false
            }

            if (trainingSelected != null) {
                if (training.executeTraining(trainingSelected)) {
                    bCompletedTrainingThisTurn = true
                    training.firstTrainingCheck = false
                    advanced = true
                }
            } else {
                MessageLog.w(TAG, "[WARN] handleTrackblazerTraining:: Irregular training became unavailable after item check. Backing out.")
                ButtonBack.click(game.imageUtils)
                game.wait(game.dialogWaitDelay)
            }

            bHasCheckedIrregularTrainingThisTurn = true
            bIsIrregularTraining = false
            return advanced
        }

        // Enter the Training screen.
        if (!ButtonTraining.click(game.imageUtils)) {
            MessageLog.e(TAG, "[ERROR] handleTrackblazerTraining:: Failed to enter Training screen.")
            return false
        }
        game.wait(0.5)

        // Initial Training Analysis.
        val hasCharm = date.day >= 13 && !bUsedCharmToday && !bStopItemUseThisTurn && (currentInventory["Good-Luck Charm"] ?: 0) > 0
        training.analyzeTrainings(mapOf("ignoreFailureChance" to hasCharm))
        var trainingSelected: StatName? = training.recommendTraining()
        if (trainingSelected != null && training.lastSelectionSource != SelectionSource.ANALYSIS) {
            MessageLog.i(TAG, "[TRACKBLAZER] Initial training selection used fallback (${training.lastSelectionSource}): $trainingSelected.")
        }

        // Revalidate before useItems() when no charm is planned, and snapshot failure-limit state before useItems() clears trainingMap.
        val (preValidatedInitial, initialExceededLimit, initialFail) = revalidateBeforeItemsIfNoCharmPlanned(trainingSelected)
        trainingSelected = preValidatedInitial
        val initialRequireCharm = initialExceededLimit && !bUsedCharmToday
        // Skip useItems() on a null pick so confirming a non-training item cannot wipe skippedTrainingMap or cachedAnalysisResults.
        if (date.day >= 13 && trainingSelected != null) {
            useItems(trainee, trainingSelected, requireCharmForTraining = initialRequireCharm)
        }
        if (bStopItemUseThisTurn && isItemDialogStillOpen()) {
            decisionTracer?.markTrainingAbortedForRetry(trainingSelected, "item dialog stayed open")
            return false
        }
        trainingSelected = revalidateIfUncharmed(trainingSelected, initialExceededLimit, initialFail)
        if (date.day >= 13 && initialRequireCharm && !bUsedCharmToday && trainingSelected != null) {
            useItems(trainee, trainingSelected)
        }
        if (bStopItemUseThisTurn && isItemDialogStillOpen()) {
            decisionTracer?.markTrainingAbortedForRetry(trainingSelected, "item dialog stayed open")
            return false
        }

        // Reset Whistle Check: Use if recommendations are poor.
        // We define "poor" as no training being selected or certain other conditions.
        // Block whistling during irregular training evaluations, and after a read that stopped early: no selection then says nothing about the trainings.
        if (date.day >= 13 && !bUsedWhistleToday && trainingSelected == null && !bIsIrregularTraining && !training.needsEnergyRecovery && training.analysisCompleted && !bStopItemUseThisTurn) {
            val hasWhistle = (currentInventory["Reset Whistle"] ?: 0) > 0

            // Below NORMAL mood a reshuffle won't recover the capped gains, so refuse the Whistle if enough non-blacklisted trainings are already low-gain (0 -> 3-of-5, 1 -> 2-of-4, 2+ -> 1).
            val whistleGateBlocks =
                if (trainee.mood < Mood.NORMAL) {
                    val blacklistSize = training.blacklist.filterNotNull().size
                    val requiredLowGainCount = (3 - blacklistSize).coerceAtLeast(1)
                    val results = training.cachedAnalysisResults ?: emptyList()
                    val nonBlacklisted = results.filter { it.name !in training.blacklist }
                    val lowGainCount = nonBlacklisted.count { (it.statGains[it.name] ?: 0) < lowMainStatGainItemFloor }
                    val blocks = lowGainCount >= requiredLowGainCount
                    if (blocks) {
                        MessageLog.i(
                            TAG,
                            "[TRACKBLAZER] Refusing Reset Whistle reshuffle: mood=${trainee.mood}, $lowGainCount of ${nonBlacklisted.size} non-blacklisted trainings have main gain below floor ($lowMainStatGainItemFloor). Reshuffling won't recover from the mood penalty.",
                        )
                    }
                    blocks
                } else {
                    false
                }

            if (whistleGateBlocks) {
                // Whistle usage was skipped such that trainingSelected stays null and the existing recovery branch below fires.
                decisionTracer?.recordWhistleOutcome(DecisionTracer.WhistleVerdict.BLOCKED, "Mood ${trainee.mood} with most trainings below the main-gain floor.")
            } else if (hasWhistle) {
                MessageLog.i(TAG, "[TRACKBLAZER] No suitable training found. Using Reset Whistle.")
                if (shopList.openTrainingItemsDialog()) {
                    val bWhistleQueued = shopList.useSpecificItems(listOf("Reset Whistle"), reason = "No suitable training found.").isNotEmpty()
                    if (bWhistleQueued && confirmAndCloseItemDialog(1)) {
                        useInventoryItem("Reset Whistle")
                        bUsedWhistleToday = true

                        // Re-analyze after shuffle using live charm stock (the initial item pass may have cleared a phantom charm).
                        val hasCharmForWhistle = date.day >= 13 && !bUsedCharmToday && !bStopItemUseThisTurn && (currentInventory["Good-Luck Charm"] ?: 0) > 0
                        MessageLog.i(TAG, "[TRACKBLAZER] Re-analyzing trainings after Reset Whistle.")
                        training.analyzeTrainings(mapOf("ignoreFailureChance" to hasCharmForWhistle))
                        trainingSelected = training.recommendTraining(forceSelection = whistleForcesTraining)
                        var forcedFailBeforeItems = 0
                        when {
                            trainingSelected == null ->
                                MessageLog.i(TAG, "[TRACKBLAZER] Reset Whistle re-analysis returned no training; nothing to execute.")
                            training.lastSelectionSource == SelectionSource.FORCED_FROM_SKIPPED -> {
                                // The forced pick came from the rejected pool and the charm gates would suppress the charm, so it is a near-certain failure; abandon it and let recovery take Rest/Recreation.
                                val forcedCandidate = training.cachedAnalysisResults?.firstOrNull { it.name == trainingSelected }
                                val forcedFail = forcedCandidate?.failureChance ?: 0
                                forcedFailBeforeItems = forcedFail
                                val forcedMainGain = forcedCandidate?.statGains?.get(trainingSelected) ?: 0
                                val charmAvailable = (currentInventory["Good-Luck Charm"] ?: 0) > 0
                                val charmWouldFire =
                                    charmAvailable &&
                                        !bUsedCharmToday &&
                                        forcedFail >= 20 &&
                                        !shouldConserveTrainingEffectItems(trainingSelected, trainee) &&
                                        forcedMainGain >= lowMainStatGainItemFloor
                                if (!charmWouldFire && forcedFail >= 50) {
                                    MessageLog.i(
                                        TAG,
                                        "[TRACKBLAZER] Skipping Whistle force-pick: $trainingSelected at $forcedFail% fail with no Good-Luck Charm. Falling back to recovery.",
                                    )
                                    trainingSelected = null
                                } else {
                                    MessageLog.i(
                                        TAG,
                                        "[TRACKBLAZER] Reset Whistle re-analysis still rejected all trainings; Whistle Forces Training is enabled, " +
                                            "so executing forced pick: $trainingSelected. Megaphone (if available) will be applied to this forced selection.",
                                    )
                                }
                            }
                            training.lastSelectionSource != SelectionSource.ANALYSIS ->
                                MessageLog.i(TAG, "[TRACKBLAZER] Reset Whistle re-analysis used fallback (${training.lastSelectionSource}): $trainingSelected.")
                            else ->
                                MessageLog.i(TAG, "[TRACKBLAZER] Reset Whistle re-analysis selected: $trainingSelected.")
                        }
                        decisionTracer?.recordWhistleOutcome(DecisionTracer.WhistleVerdict.USED, "No suitable training found.", postRollSelection = trainingSelected)

                        // Revalidate non-forced picks before useItems() when no charm is planned, and snapshot failure-limit state before useItems() clears trainingMap.
                        val whistleWasForced = training.lastSelectionSource == SelectionSource.FORCED_FROM_SKIPPED
                        val (preValidatedWhistle, whistleExceededLimit, whistleFail) =
                            if (whistleWasForced) {
                                Triple(
                                    trainingSelected,
                                    trainingSelected != null && training.exceedsFailureThreshold(trainingSelected),
                                    training.failureChanceFor(trainingSelected) ?: -1,
                                )
                            } else {
                                revalidateBeforeItemsIfNoCharmPlanned(trainingSelected)
                            }
                        trainingSelected = preValidatedWhistle
                        val whistleRequireCharm = (if (whistleWasForced) forcedFailBeforeItems >= 50 else whistleExceededLimit) && !bUsedCharmToday
                        // Perform another consolidated item usage pass only when a training is selected.
                        if (trainingSelected != null) {
                            useItems(trainee, trainingSelected, requireCharmForTraining = whistleRequireCharm)
                        }
                        if (bStopItemUseThisTurn && isItemDialogStillOpen()) return false
                        if (trainingSelected != null && whistleWasForced && !bUsedCharmToday) {
                            if (forcedFailBeforeItems >= 50) {
                                MessageLog.w(
                                    TAG,
                                    "[WARN] Skipping Whistle force-pick $trainingSelected ($forcedFailBeforeItems% fail): Good-Luck Charm was not applied. Falling back to recovery.",
                                )
                                trainingSelected = null
                            }
                        } else {
                            trainingSelected = revalidateIfUncharmed(trainingSelected, whistleExceededLimit, whistleFail)
                            if (whistleRequireCharm && !bUsedCharmToday && trainingSelected != null) {
                                useItems(trainee, trainingSelected)
                            }
                            if (bStopItemUseThisTurn && isItemDialogStillOpen()) return false
                        }
                    } else if (bWhistleQueued) {
                        MessageLog.w(TAG, "[WARN] handleTrackblazerTraining:: The Reset Whistle was not used because item confirmation did not complete.")
                        if (bStopItemUseThisTurn && isItemDialogStillOpen()) return false
                    } else {
                        MessageLog.i(TAG, "[TRACKBLAZER] No Reset Whistles found in inventory.")
                        decisionTracer?.recordWhistleOutcome(DecisionTracer.WhistleVerdict.NOT_IN_INVENTORY, "None found in the items dialog.")
                        closeItemDialogOrStopTurn()
                        if (bStopItemUseThisTurn && isItemDialogStillOpen()) return false
                    }
                }
            } else {
                MessageLog.i(TAG, "[TRACKBLAZER] No suitable training found and no Reset Whistles in cached inventory or all are disabled.")
                decisionTracer?.recordWhistleOutcome(DecisionTracer.WhistleVerdict.NOT_IN_INVENTORY, "None in the inventory.")
            }
        } else if (training.needsEnergyRecovery && trainingSelected == null) {
            MessageLog.i(TAG, "[TRACKBLAZER] Skipping Reset Whistle as energy recovery is needed, not a training re-roll.")
            decisionTracer?.recordWhistleOutcome(DecisionTracer.WhistleVerdict.NOT_ELIGIBLE, "Energy recovery is needed, not a re-roll.")
        }

        // Final Training Execution.
        if (trainingSelected != null) {
            if (training.executeTraining(trainingSelected)) {
                bCompletedTrainingThisTurn = true
                training.firstTrainingCheck = false
                advanced = true
            }
        } else {
            // Resting is 62.5% chance of +50 energy; Shrine (clears status conditions) is 30% in recreation.
            if (trainee.mood <= Mood.NORMAL || trainee.energy <= 50) {
                MessageLog.i(TAG, "[TRACKBLAZER] Still no suitable training found. Backing out for recovery.")
                advanced = recoverInsteadOfTraining("No suitable training")
            } else {
                // Force a training (Wit if stat reductions are at risk, else Speed); 80 Energy suits Wit since post events may add energy.
                val forcedStat =
                    if (trainee.energy >= 80 && trainee.currentNegativeStatuses.isEmpty()) {
                        StatName.SPEED
                    } else {
                        StatName.WIT
                    }

                // Never force-train a stat that was rejected, blacklisted, restricted, or lacks a current analysis read.
                val forceRefusal =
                    forceTrainingRefusalReason(
                        skippedReason = training.skippedTrainingMap[forcedStat]?.skipReason,
                        isBlacklisted = forcedStat in training.blacklist,
                        isRestricted = forcedStat in training.restrictedTrainingNames,
                        analysisCompleted = training.analysisCompleted,
                        hasCachedAnalysis = training.cachedAnalysisResults != null,
                    )
                if (forceRefusal != null) {
                    MessageLog.w(
                        TAG,
                        "[WARN] handleTrackblazerTraining:: Cannot force $forcedStat training ($forceRefusal). Backing out for recovery instead.",
                    )
                    advanced = recoverInsteadOfTraining("Cannot force $forcedStat training ($forceRefusal)")
                } else {
                    MessageLog.i(
                        TAG,
                        "[TRACKBLAZER] Still no suitable training found. Energy (${trainee.energy}%) and Mood (${trainee.mood}) are sufficient. Forcing $forcedStat training.",
                    )
                    if (training.executeTraining(forcedStat)) {
                        bCompletedTrainingThisTurn = true
                        training.firstTrainingCheck = false
                        advanced = true
                    }
                }
            }
        }

        bIsIrregularTraining = false
        return advanced
    }

    /** Leaves the Training screen and spends the turn on mood or energy recovery. [reason] goes to the decision trace. */
    private fun recoverInsteadOfTraining(reason: String): Boolean {
        if (!ButtonBack.click(game.imageUtils)) return false
        game.wait(1.0)
        if (!checkMainScreen()) return false

        val tapsBefore = ProgressTracker.taps()
        val recovery =
            recoverTurnWithoutTraining(
                mood = trainee.mood,
                energy = trainee.energy,
                recoverMood = {
                    MessageLog.i(TAG, "[TRACKBLAZER] Mood is ${trainee.mood}. Attempting to recover mood.")
                    recoverMood()
                },
                turnUnspent = {
                    // Without a tap the Main screen is proof enough. After one, the outing may still be opening, so the turn must read unchanged.
                    if (ProgressTracker.taps() == tapsBefore) checkMainScreen() else turnMovedSince(date.day, trainee.energy, trainee.mood) == false
                },
                recoverEnergy = {
                    MessageLog.i(TAG, "[TRACKBLAZER] Energy is ${trainee.energy}%. Attempting to recover energy.")
                    recoverEnergy()
                },
            ) ?: return false
        decisionTracer?.recordRecoveryExecuted(recovery, "$reason; mood ${trainee.mood}, energy ${trainee.energy}%.")
        training.firstTrainingCheck = false
        return true
    }

    /**
     * Executes the logic meant for the Race Prep screen of scheduled races,
     * specifically to use race items if appropriate.
     */
    override fun onScheduledRacePrepScreen() {
        var grade = racing.lastRaceGrade
        var fans = racing.lastRaceFans

        // For Finale races (turns 73, 74, 75), manually set the grade to G1 and appropriate fans.
        // This ensures the racing item logic is triggered for these mandatory races.
        if (date.bIsFinaleSeason && (date.day == 73 || date.day == 74 || date.day == 75)) {
            grade = RaceGrade.G1
            racing.lastRaceGrade = RaceGrade.FINALE
            fans = if (date.day == 75) 30000 else 10000
        }

        if (grade != null && (grade == RaceGrade.G1 || grade == RaceGrade.G2 || grade == RaceGrade.G3)) {
            MessageLog.i(TAG, "[TRACKBLAZER] Executing scheduled race item logic on Race Prep screen.")
            useRaceItems(grade, fans)
        }
    }

    /**
     * Uses race-related items (Hammers, Glow Sticks) based on the race grade and fan count.
     *
     * @param grade The grade of the detected race.
     * @param fans The number of fans awarded by the race.
     */
    private fun useRaceItems(grade: RaceGrade, fans: Int) {
        if (date.day < 13 || bUsedHammerToday || bStopItemUseThisTurn) {
            if (bUsedHammerToday) {
                MessageLog.i(TAG, "[TRACKBLAZER] Already used a race item today.")
            } else if (bStopItemUseThisTurn) {
                MessageLog.w(TAG, "[WARN] useRaceItems:: Item use is stopped for this turn after an unclosed item dialog.")
            }
            return
        }

        val masterHammerCount = currentInventory["Master Cleat Hammer"] ?: 0
        val artisanHammerCount = currentInventory["Artisan Cleat Hammer"] ?: 0
        val glowSticksCount = currentInventory["Glow Sticks"] ?: 0

        val hasMasterHammer =
            if (date.day == 73) {
                // Twinkle Climax race 1 of 3: need >=3 to chain through all 3.
                masterHammerCount >= 3
            } else if (date.day == 74) {
                // Race 2 of 3: need >=2 (this one and the Final).
                masterHammerCount >= 2
            } else if (date.day == 75) {
                // Final: use the last reserved hammer.
                masterHammerCount >= 1
            } else {
                // Pre-climax: hoard 3 Masters for the Twinkle Climax races (highest stat return per hammer); spend extras (4+) on regular G1s.
                masterHammerCount > 3
            }
        val hasArtisanHammer =
            if (date.day == 73) {
                // Save the last Artisan Cleat Hammer for the Semi-Final and Final (turns 74-75).
                artisanHammerCount >= 2
            } else {
                artisanHammerCount > 0
            }
        val hasGlowSticks =
            if (date.day in 73..74) {
                // Save the last Glow Stick for the Finals (turn 75).
                glowSticksCount >= 2
            } else {
                glowSticksCount > 0
            }

        val hammerToUse =
            if (grade == RaceGrade.G1) {
                if (hasMasterHammer) {
                    "Master Cleat Hammer"
                } else if (hasArtisanHammer) {
                    "Artisan Cleat Hammer"
                } else {
                    null
                }
            } else if (grade == RaceGrade.G2 || grade == RaceGrade.G3) {
                if (hasArtisanHammer) "Artisan Cleat Hammer" else null
            } else {
                null
            }

        val useGlowSticks =
            if (date.day >= 73) {
                // During Finale races (turns 73-75), ignore the standard 20k fan requirement.
                grade == RaceGrade.G1 && hasGlowSticks
            } else {
                grade == RaceGrade.G1 && fans >= 20000 && hasGlowSticks
            }

        if (hammerToUse != null || useGlowSticks) {
            MessageLog.i(TAG, "[TRACKBLAZER] Suitable race items found in inventory (Hammer: $hammerToUse, Glow Sticks: $useGlowSticks). Opening Training Items dialog.")
            if (shopList.openTrainingItemsDialog()) {
                val itemsToUseList = mutableListOf<String>()
                if (hammerToUse != null) itemsToUseList.add(hammerToUse)
                if (useGlowSticks) itemsToUseList.add("Glow Sticks")

                // Pass the reasoning and trigger a single consolidated usage summary.
                val itemsUsed = shopList.useSpecificItems(itemsToUseList, bUseAll = false, reason = "Race bonus for $grade.")

                if (itemsUsed.isNotEmpty()) {
                    MessageLog.i(TAG, "[TRACKBLAZER] Queued ${itemsUsed.size} race items for $grade ($fans fans). Confirming usage.")
                    if (confirmAndCloseItemDialog(itemsUsed.size)) {
                        itemsUsed.forEach { (name, _) -> useInventoryItem(name) }
                        traceItemsUsed(itemsUsed)
                        bUsedHammerToday = true
                    }
                } else {
                    closeItemDialogOrStopTurn()
                }
            }
        } else {
            if (date.day == 73 && (masterHammerCount > 0 || artisanHammerCount > 0 || glowSticksCount > 0)) {
                MessageLog.i(
                    TAG,
                    "[TRACKBLAZER] Conserving race items for Semi-Final/Final (turns 74-75). " +
                        "Hammer: ${masterHammerCount + artisanHammerCount}, Glow Sticks: $glowSticksCount.",
                )
            } else {
                MessageLog.i(TAG, "[TRACKBLAZER] No relevant race items in cached inventory for $grade.")
            }
        }
    }

    /**
     * Orchestrates the usage of items based on dynamic conditions and updates internal inventory.
     * Consolidates synchronization and item usage into a single pass for efficiency.
     *
     * @param trainee Reference to the trainee's state. If provided, conditional items will be used.
     * @param trainingSelected The stat name of the selected training to help with item usage (e.g. Ankle Weights).
     * @param bQuickUseOnly If true, only items marked for quick use will be used.
     * @param bDryRun If true, only logs intentions without performing any clicks.
     * @param requireCharmForTraining If true, abort without confirming staged items when Good-Luck Charm was not queued.
     */
    fun manageInventoryItems(
        trainee: Trainee? = null,
        trainingSelected: StatName? = null,
        bQuickUseOnly: Boolean = false,
        bDryRun: Boolean = false,
        requireCharmForTraining: Boolean = false,
    ) {
        if ((date.day < 13 || bStopItemUseThisTurn) && !bDryRun) return

        MessageLog.i(TAG, "[TRACKBLAZER] Starting inventory management pass.")
        bKaleJuiceQueuedThisPass = false
        val initialEnergy = trainee?.energy ?: 0
        val initialMood = trainee?.mood ?: Mood.NORMAL
        val initialMegaphoneTurnCounter = trainee?.megaphoneTurnCounter ?: 0
        val initialUsedCharmToday = bUsedCharmToday
        val nextInventory = currentInventory.toMutableMap()
        val scannedItemsList = mutableListOf<ScannedItem>()
        var itemsUsedCount = 0
        var wasEarlyExit = false

        // To improve efficiency, we identify which items we are actually interested in based on our cached inventory.
        // If we have a cached inventory and have seen all items of interest, we can exit the scroll loop early.
        val remainingItemsOfInterest =
            if (currentInventory.isNotEmpty()) {
                val failureChance = training.failureChanceFor(trainingSelected) ?: 0
                val neededWeight =
                    when (trainingSelected) {
                        StatName.SPEED -> "Speed Ankle Weights"
                        StatName.STAMINA -> "Stamina Ankle Weights"
                        StatName.POWER -> "Power Ankle Weights"
                        StatName.GUTS -> "Guts Ankle Weights"
                        else -> ""
                    }

                currentInventory
                    .filter { (name, count) ->
                        if (count <= 0) return@filter false

                        val info = shopList.shopItems[name]
                        val isStat = info?.category == "Stats"
                        val isBad = info?.category == "Heal Bad Conditions"
                        val isQuick = info?.isQuickUsage == true
                        val isEnergy = shopList.energyItemNames.contains(name) || name == "Royal Kale Juice"
                        val isMood = name == "Berry Sweet Cupcake" || name == "Plain Cupcake"
                        val isMegaphone = name == "Empowering Megaphone" || name == "Motivating Megaphone" || name == "Coaching Megaphone"
                        val isAnkleWeight = name == neededWeight
                        val isCharm = name == "Good-Luck Charm" && failureChance >= 20

                        // Determine if this item is actually useful right now.
                        // isBad items are also isQuick, but they must clear the condition-match gate; let the isBad clause own them.
                        val isUseful =
                            isStat ||
                                (isBad && trainee != null && canHealActiveNegativeStatus(name, trainee)) ||
                                (isQuick && !isBad) ||
                                (isEnergy && trainee != null && trainee.energy <= 100) ||
                                // We might want any energy item if not full.
                                // Cupcakes stay of interest even at GREAT mood so the scan still reaches their rows
                                // after Kale Juice is queued; they no longer ride the isQuick clause above.
                                (isMood && trainee != null) ||
                                (isMegaphone && trainee != null && trainingSelected != null && trainee.megaphoneTurnCounter == 0 && !shouldConserveTrainingEffectItems(trainingSelected, trainee)) ||
                                (isAnkleWeight && trainee != null && trainingSelected != null) ||
                                (isCharm && trainee != null && trainingSelected != null && !shouldConserveTrainingEffectItems(trainingSelected, trainee))

                        isUseful
                    }.keys
                    .toMutableSet()
            } else {
                mutableSetOf()
            }

        if (remainingItemsOfInterest.isEmpty() && bInventorySynced) {
            MessageLog.i(TAG, "[TRACKBLAZER] No items of interest found in cached inventory and already synced. Skipping scan.")
        } else if (remainingItemsOfInterest.isNotEmpty()) {
            MessageLog.i(TAG, "[TRACKBLAZER] Items of interest for this pass: ${remainingItemsOfInterest.joinToString(", ")}.")
        }

        val itemsUsedWithReasons = mutableListOf<Pair<String, String>>()
        val itemNameMapInManage = mutableMapOf<Int, String>()
        // Snapshot at pass start so earlier items raising `trainee.energy` do not close the threshold gate.
        val passStartEnergy = trainee?.energy ?: 0
        shopList.processItemsWithFallback(
            bRequireTrainingItemsDialog = true,
            keyExtractor = { entry ->
                val name = shopList.getShopItemName(entry, ButtonSkillUp.checkDisabled(game.imageUtils, entry.bitmap) == true)
                if (name != null) itemNameMapInManage[entry.index] = name
                name
            },
        ) { entry ->
            val isDisabled = ButtonSkillUp.checkDisabled(game.imageUtils, entry.bitmap) == true
            val itemName = itemNameMapInManage[entry.index] ?: shopList.getShopItemName(entry, isDisabled)

            if (itemName != null) {
                Log.d(TAG, "[DEBUG] buyItems:: Detected item \"$itemName\" (Disabled: $isDisabled) at index ${entry.index}.")
                scannedItemsList.add(ScannedItem(entry, itemName, isDisabled))

                // Sync Inventory.
                val amount = shopList.getItemAmount(entry, isDisabled)
                nextInventory[itemName] = amount

                // Inline usage logic.
                if (!bDryRun) {
                    val isStat = shopList.statItemNames.contains(itemName)
                    val isBad = shopList.badConditionHealItemNames.contains(itemName)
                    val itemInfo = shopList.shopItems[itemName]
                    val isQuick = itemInfo != null && itemInfo.isQuickUsage

                    if (bQuickUseOnly) {
                        if (isQuick && !isDisabled) {
                            if (clickItemPlusButton(itemName, entry, "[TRACKBLAZER] Using quick-use item: \"$itemName\".", nextInventory)) {
                                itemsUsedCount++
                                val reason =
                                    when {
                                        isStat -> "Marked as quick-use."
                                        itemInfo?.category == "Bond" -> "Marked as quick-use."
                                        itemInfo?.category == "Get Good Conditions" -> "Acquired good condition: ${getStatusEffectName(itemName)}."
                                        else -> "Marked as quick-use."
                                    }
                                itemsUsedWithReasons.add(itemName to reason)
                            }
                        }
                    } else {
                        if (isStat && !isDisabled) {
                            var clicks = 0
                            while (true) {
                                val reason = "Marked as quick-use."
                                if (clickItemPlusButton(itemName, entry, "[TRACKBLAZER] Queuing stat item: \"$itemName\".", nextInventory, recheck = clicks > 0, reason = reason)) {
                                    itemsUsedCount++
                                    clicks++
                                    itemsUsedWithReasons.add(itemName to reason)
                                    if (clicks >= 5) break
                                    game.wait(0.2)
                                } else {
                                    break
                                }
                            }
                        } else if (isBad && !isDisabled && trainee?.currentNegativeStatuses?.isNotEmpty() == true) {
                            val reason = "Healed status effect: ${trainee.currentNegativeStatuses.joinToString(", ")}."
                            if (clickItemPlusButton(itemName, entry, "[TRACKBLAZER] Queuing bad condition item: \"$itemName\".", nextInventory, reason = reason)) {
                                itemsUsedCount++
                                itemsUsedWithReasons.add(itemName to reason)
                            }
                        } else if (isQuick && !isDisabled) {
                            val reason =
                                when {
                                    itemInfo?.category == "Bond" -> "Marked as quick-use."
                                    itemInfo?.category == "Get Good Conditions" -> "Acquired status effect: ${getStatusEffectName(itemName)}."
                                    else -> "Marked as quick-use."
                                }
                            if (clickItemPlusButton(itemName, entry, "[TRACKBLAZER] Queuing quick-use item: \"$itemName\".", nextInventory, reason = reason)) {
                                itemsUsedCount++
                                itemsUsedWithReasons.add(itemName to reason)
                                if (itemName == "Energy Drink MAX") {
                                    trainee?.energy = (trainee?.energy ?: 100) + 5
                                }
                            }
                        } else if (trainee != null) {
                            // Handle Energy, Mood, Ankle Weights, Charm, Megaphones, etc.
                            val reason = handleInlineUsage(trainee, itemName, entry, isDisabled, trainingSelected, nextInventory, remainingItemsOfInterest, passStartEnergy)
                            if (reason != null) {
                                itemsUsedCount++
                                itemsUsedWithReasons.add(itemName to reason)
                            }
                        }
                    }
                }

                if (remainingItemsOfInterest.contains(itemName)) {
                    remainingItemsOfInterest.remove(itemName)
                }
            } else {
                MessageLog.w(TAG, "[WARN] manageInventoryItems:: Failed to detect item name at index ${entry.index}.")
            }

            // Early exit if we've seen all items of interest.
            // We only allow early exit if the inventory has already been fully synced.
            if (remainingItemsOfInterest.isEmpty() && bInventorySynced) {
                MessageLog.i(TAG, "[TRACKBLAZER] All items of interest processed. Exiting scan early.")
                wasEarlyExit = true
                true
            } else {
                false
            }
        }

        // Finalize Sync.
        if (!wasEarlyExit) {
            val scannedItemNames = scannedItemsList.map { it.itemName }.toSet()
            nextInventory.keys.forEach { name ->
                if (!scannedItemNames.contains(name) && (nextInventory[name] ?: 0) > 0) {
                    nextInventory[name] = 0
                }
            }
        }
        currentInventory = nextInventory.toMap()
        bInventorySynced = true

        // Log reasoning for item usage decisions made during this pass, incorporating the inventory summary.
        if (trainee != null || bDryRun) {
            val stateContext =
                if (trainee != null) {
                    val failureChance = training.failureChanceFor(trainingSelected) ?: 0
                    buildString {
                        val stateList = listOf("Energy=$initialEnergy%", "Mood=$initialMood", "Megaphone Turn=$initialMegaphoneTurnCounter", "Coins=$shopCoins")
                        appendLine("Current State: ${stateList.joinToString(", ")}")
                        if (trainingSelected != null) {
                            val failureInfo = if (failureChance > 0) " (Fail: $failureChance%)" else ""
                            append("Selected Training: $trainingSelected$failureInfo")
                        }
                    }.trimEnd()
                } else {
                    null
                }
            shopList.printItemUsageSummary(itemsUsedWithReasons, stateContext)
        }

        if (!bDryRun && shouldAbortUncharmedItemPass(requireCharmForTraining, bUsedCharmToday, itemsUsedCount)) {
            MessageLog.w(
                TAG,
                "[WARN] manageInventoryItems:: Good-Luck Charm was required for $trainingSelected but was not queued; closing dialog without confirming $itemsUsedCount staged item(s).",
            )
            if (ButtonClose.click(game.imageUtils, tries = 30)) {
                game.wait(game.dialogWaitDelay)
            } else if (isItemDialogStillOpen()) {
                bStopItemUseThisTurn = true
                MessageLog.w(TAG, "[WARN] manageInventoryItems:: Training Items dialog remained open after abort close failed; stopping item use for this turn without confirming.")
            }
            // Discard staged inventory and state edits without clearing training analysis cache.
            currentInventory = TrackblazerShopList.returnItemsToInventory(currentInventory, itemsUsedWithReasons.map { it.first })
            trainee?.energy = initialEnergy
            trainee?.mood = initialMood
            trainee?.megaphoneTurnCounter = initialMegaphoneTurnCounter
            bUsedCharmToday = initialUsedCharmToday
        } else if (itemsUsedCount > 0 && !bDryRun) {
            if (confirmAndCloseItemDialog(itemsUsedCount)) {
                traceItemsUsed(itemsUsedWithReasons)
            } else {
                // Nothing was used: undo what this pass counted as used.
                currentInventory = TrackblazerShopList.returnItemsToInventory(currentInventory, itemsUsedWithReasons.map { it.first })
                trainee?.energy = initialEnergy
                trainee?.mood = initialMood
                trainee?.megaphoneTurnCounter = initialMegaphoneTurnCounter
                bUsedCharmToday = initialUsedCharmToday
            }
        } else if (!bDryRun) {
            closeItemDialogOrStopTurn(tries = 30)
        }
    }

    /**
     * Map item names to their specific good status effect names.
     *
     * @param itemName The name of the item.
     * @return The status effect name.
     */
    private fun getStatusEffectName(itemName: String): String {
        return when (itemName) {
            "Pretty Mirror" -> "Charming ○"
            "Reporter's Binoculars" -> "Hot Topic"
            "Master Practice Guide" -> "Practice Perfect ○"
            "Scholar's Hat" -> "Fast Learner"
            else -> "null"
        }
    }

    /**
     * Handles usage of a specific item discovered during the scan loop.
     *
     * @param trainee Reference to the trainee's state.
     * @param itemName The name of the item detected.
     * @param entry The ScrollListEntry of the item.
     * @param isDisabled Whether the item is disabled in the UI.
     * @param trainingSelected The stat name of the selected training.
     * @param nextInventory The updated inventory map reflecting changes in this pass.
     * @param remainingItemsOfInterest The set of items we are still looking for.
     * @param passStartEnergy Trainee energy snapshotted at the start of the pass; used by the
     *   energy-item threshold gate so it does not close mid-pass after earlier items raise energy.
     * @return The specific reason why the item was used, or null if not used.
     */
    private fun handleInlineUsage(
        trainee: Trainee,
        itemName: String,
        entry: ScrollListEntry,
        isDisabled: Boolean,
        trainingSelected: StatName?,
        nextInventory: MutableMap<String, Int>,
        remainingItemsOfInterest: Set<String>,
        passStartEnergy: Int,
    ): String? {
        // Cupcakes scanned before Kale Juice was queued read as disabled; bypass the early return so the recheck bitmap decides.
        val isCupcake = itemName == "Berry Sweet Cupcake" || itemName == "Plain Cupcake"
        if (isDisabled && !(isCupcake && bKaleJuiceQueuedThisPass)) {
            MessageLog.v(TAG, "[TRACKBLAZER] Item \"$itemName\" read as disabled in dialog, so skipping its usage.")
            return null
        }

        // Ankle Weights Check.
        if (date.day >= 13 && trainingSelected != null) {
            val neededWeight =
                when (trainingSelected) {
                    StatName.SPEED -> "Speed Ankle Weights"
                    StatName.STAMINA -> "Stamina Ankle Weights"
                    StatName.POWER -> "Power Ankle Weights"
                    StatName.GUTS -> "Guts Ankle Weights"
                    else -> ""
                }
            if (itemName == neededWeight) {
                val reason = "Boosting $trainingSelected training gains."
                if (clickItemPlusButton(itemName, entry, "[TRACKBLAZER] Queuing $itemName via inline pass.", nextInventory, reason = reason)) {
                    return reason
                }
            }
        }

        // Good-Luck Charm Check.
        val failureChance = training.failureChanceFor(trainingSelected) ?: 0
        val conserveTrainingEffectItems = shouldConserveTrainingEffectItems(trainingSelected, trainee)
        if (date.day >= 13 && !bUsedCharmToday && failureChance >= 20 && itemName == "Good-Luck Charm") {
            // Below NORMAL mood the multiplier caps gain, so conserve the Charm for a higher-gain turn.
            if (conserveTrainingEffectItems) {
                val selectedMainGain = training.cachedAnalysisResults?.firstOrNull { it.name == trainingSelected }?.statGains?.get(trainingSelected) ?: 0
                MessageLog.i(
                    TAG,
                    "[TRACKBLAZER] Skipping Good-Luck Charm: mood=${trainee.mood}, selected $trainingSelected main gain ($selectedMainGain) below floor ($lowMainStatGainItemFloor). Conserving Charm for a higher-gain turn.",
                )
                decisionTracer?.recordCharmGate(queued = false, blockingGate = "main gain below the item floor")
                return null
            }
            val reason = "Setting training failure chance to 0%."
            if (clickItemPlusButton(itemName, entry, "[TRACKBLAZER] Queuing Good-Luck Charm via inline pass.", nextInventory, reason = reason)) {
                bUsedCharmToday = true
                return reason
            }
        }

        // A queued Good-Luck Charm sets failure to 0% regardless of energy, so energy items would be wasted.
        val charmBeingUsedThisTurn =
            isCharmPlannedThisTurn(
                usedCharmToday = bUsedCharmToday,
                day = date.day,
                failureChance = failureChance,
                charmCount = nextInventory["Good-Luck Charm"] ?: 0,
                conserveTrainingEffectItems = conserveTrainingEffectItems,
            )

        // Energy Items Check.
        if (!charmBeingUsedThisTurn && passStartEnergy <= energyThresholdToUseEnergyItems && shopList.energyItemNames.contains(itemName)) {
            // Always keep the last unit of the lowest-level energy item for emergency race recovery.
            if (!bForceUseReservedItem) {
                val conserveItem = energyItemConservationOrder.firstOrNull { (nextInventory[it] ?: 0) > 0 }
                if (conserveItem == itemName && (nextInventory[itemName] ?: 0) <= 1) {
                    MessageLog.i(TAG, "[TRACKBLAZER] Conserving last $itemName for emergency race recovery.")
                    return null
                }
            }

            if (isBestEnergyItemToUse(trainee, itemName, nextInventory, remainingItemsOfInterest)) {
                val gain = energyGains[itemName] ?: 0
                val reason = "Restored energy (current: ${trainee.energy}%, pass start: $passStartEnergy%) because it fell below the $energyThresholdToUseEnergyItems% threshold."
                if (clickItemPlusButton(itemName, entry, "[TRACKBLAZER] Queuing $itemName for use (Energy: ${trainee.energy}%, Gain: +$gain).", nextInventory, reason = reason)) {
                    val oldEnergy = trainee.energy
                    trainee.energy = (trainee.energy + gain).coerceAtMost(100)
                    MessageLog.i(TAG, "[TRACKBLAZER] Trainee energy updated: $oldEnergy% -> ${trainee.energy}%.")
                    return reason
                }
            }
        }

        // Royal Kale Juice Check (also skipped when Charm is being used).
        if (!charmBeingUsedThisTurn && itemName == "Royal Kale Juice") {
            val hasMoodItems = nextInventory.any { (name, count) -> count > 0 && (name == "Berry Sweet Cupcake" || name == "Plain Cupcake") }
            val moodConditionMet = trainee.energy <= 20 || hasMoodItems || trainee.mood == Mood.AWFUL
            val shouldUse = isBestEnergyItemToUse(trainee, itemName, nextInventory, remainingItemsOfInterest) && moodConditionMet

            if (shouldUse) {
                val oldEnergy = trainee.energy
                val reason =
                    if (oldEnergy <= 20) {
                        "Restored energy (current: $oldEnergy%) as a last resort (below 20%)."
                    } else {
                        "Restored energy (current: $oldEnergy%) while having mood recovery items available to offset the Mood decrease."
                    }
                if (clickItemPlusButton(itemName, entry, "[TRACKBLAZER] Queuing $itemName for use (Energy: ${trainee.energy}%, Mood: ${trainee.mood}).", nextInventory, reason = reason)) {
                    val oldMood = trainee.mood
                    trainee.energy = (trainee.energy + 100).coerceAtMost(100)
                    trainee.mood = trainee.mood.decrement()
                    bKaleJuiceQueuedThisPass = true
                    MessageLog.i(TAG, "[TRACKBLAZER] Trainee energy and mood updated: $oldEnergy% -> ${trainee.energy}%, $oldMood -> ${trainee.mood}.")
                    return reason
                }
            }
        }

        // Mood Items Check.
        // The Kale-Juice-queued clause fires a cupcake in the same pass to offset the -1 mood
        // penalty. Without it the `mood <= NORMAL && energy < 70` gate stays shut after Kale
        // Juice (mood drops to GOOD, energy jumps to 100), wasting the conserved reserve.
        val moodDroppedByKaleJuice = isCupcake && bKaleJuiceQueuedThisPass
        val shouldUseMoodItem = (trainee.mood <= Mood.NORMAL && trainee.energy < 70) || moodDroppedByKaleJuice
        if (shouldUseMoodItem && isCupcake) {
            // Keep at least 1 cupcake in case Kale Juice is bought later (prefer conserving Plain, since Kale is -1 mood); bypassed when Kale was queued this pass.
            if (!bKaleJuiceQueuedThisPass) {
                val plainCount = nextInventory["Plain Cupcake"] ?: 0
                val berryCount = nextInventory["Berry Sweet Cupcake"] ?: 0
                val shouldConserve =
                    (itemName == "Plain Cupcake" && plainCount <= 1) ||
                        (itemName == "Berry Sweet Cupcake" && berryCount <= 1 && plainCount == 0)
                if (shouldConserve) {
                    MessageLog.i(TAG, "[TRACKBLAZER] Conserving last $itemName for potential Royal Kale Juice usage.")
                    return null
                }
            }

            // Recheck reads a fresh bitmap when Kale Juice was queued this pass; the captured one shows the pre-Juice disabled state.
            val reason =
                if (moodDroppedByKaleJuice) {
                    "Offsetting Royal Kale Juice's -1 mood penalty (mood: ${trainee.mood} post-Juice)."
                } else {
                    "Recovering mood (current: ${trainee.mood}, energy: ${trainee.energy}% < 70%)."
                }
            if (clickItemPlusButton(itemName, entry, "[TRACKBLAZER] Queuing $itemName for mood recovery.", nextInventory, recheck = moodDroppedByKaleJuice, reason = reason)) {
                val oldMood = trainee.mood
                // Cupcakes are additive (Plain +1, Berry Sweet +2) and Mood.increment() caps at GREAT, so over-stacking is safe.
                trainee.mood = trainee.mood.increment()
                if (itemName == "Berry Sweet Cupcake") {
                    trainee.mood = trainee.mood.increment()
                }
                // Clear the flag so a second cupcake does not double-spend.
                if (moodDroppedByKaleJuice) bKaleJuiceQueuedThisPass = false
                MessageLog.i(TAG, "[TRACKBLAZER] Trainee mood updated: $oldMood -> ${trainee.mood}.")
                return reason
            }
        }

        // Megaphone Check.
        val megaphoneNames = listOf("Empowering Megaphone", "Motivating Megaphone", "Coaching Megaphone")
        if (trainee.megaphoneTurnCounter == 0 && trainingSelected != null && megaphoneNames.contains(itemName)) {
            // Below NORMAL mood the multiplier caps gain, and megaphones span several turns, so conserve for a better turn.
            if (shouldConserveTrainingEffectItems(trainingSelected, trainee)) {
                val selectedMainGain = training.cachedAnalysisResults?.firstOrNull { it.name == trainingSelected }?.statGains?.get(trainingSelected) ?: 0
                MessageLog.i(
                    TAG,
                    "[TRACKBLAZER] Skipping $itemName: mood=${trainee.mood}, selected $trainingSelected main gain ($selectedMainGain) below floor ($lowMainStatGainItemFloor). Conserving Megaphone for a higher-gain turn.",
                )
                return null
            }

            val selectedMainGain = training.cachedAnalysisResults?.firstOrNull { it.name == trainingSelected }?.statGains?.get(trainingSelected) ?: 0
            val threshold = megaphoneThresholds[itemName] ?: 0
            if (selectedMainGain < threshold) {
                MessageLog.i(
                    TAG,
                    "[TRACKBLAZER] Skipping $itemName: selected $trainingSelected main gain ($selectedMainGain) below its threshold ($threshold). A lower-tier megaphone may still be used this turn.",
                )
                return null
            }

            // Fire only the best eligible tier: hold this one if a stronger megaphone is on hand and clears its threshold.
            val bestEligible = MegaphoneSelection.bestEligibleMegaphone(selectedMainGain, nextInventory, megaphoneThresholds)
            if (bestEligible != itemName) {
                return null
            }

            val reason = "Increasing training gains for the next few turns."
            if (clickItemPlusButton(itemName, entry, "[TRACKBLAZER] Queuing best eligible megaphone: \"$itemName\".", nextInventory, reason = reason)) {
                trainee.megaphoneTurnCounter = MegaphoneSelection.durationFor(itemName)
                return reason
            }
        }

        return null
    }

    /**
     * Returns the energy item currently conserved as the last-resort emergency-race-recovery stash.
     * Mirrors the conservation logic in `isBestEnergyItemToUse` so the dialog-open gate predicts the
     * same outcome: if the only energy item is the conserved one, the dialog would pick nothing, so
     * skip it.
     *
     * @param inventory The inventory snapshot to evaluate.
     * @return The conserved item name, or `null` if conservation is bypassed or none is conservable.
     */
    private fun getConservedEnergyItem(inventory: Map<String, Int>): String? {
        if (bForceUseReservedItem) return null
        return energyItemConservationOrder.firstOrNull { (inventory[it] ?: 0) > 0 }
    }

    /**
     * Conserve training-effect items (Megaphones, Good-Luck Charm) this turn when mood is below NORMAL
     * AND the selected training's main gain is below the floor. Mirrors the inline checks in
     * `handleInlineUsage()` so the Training Items dialog can be short-circuited upfront.
     *
     * @param trainingSelected The training about to execute (null = no selection).
     * @param trainee The current trainee snapshot (mood is read).
     * @return True if Megaphone/Charm should be skipped this turn.
     */
    private fun shouldConserveTrainingEffectItems(trainingSelected: StatName?, trainee: Trainee?): Boolean {
        if (trainingSelected == null || trainee == null) return false
        if (trainee.mood >= Mood.NORMAL) return false
        val selectedMainGain = training.cachedAnalysisResults?.firstOrNull { it.name == trainingSelected }?.statGains?.get(trainingSelected) ?: 0
        return selectedMainGain < lowMainStatGainItemFloor
    }

    /**
     * True when the heal item targets at least one active negative status. Miracle Cure heals every
     * status; every other `badConditionMap` entry heals exactly one. Used to short-circuit the
     * Training Items dialog when no item can clear an active condition.
     *
     * @param itemName The name of the item to check.
     * @param trainee The current trainee snapshot (currentNegativeStatuses is read).
     * @return True if the item can heal an active negative status; false otherwise.
     */
    private fun canHealActiveNegativeStatus(itemName: String, trainee: Trainee): Boolean {
        if (itemName == "Miracle Cure") return true
        val target = badConditionMap[itemName] ?: return false
        return trainee.currentNegativeStatuses.contains(target)
    }

    private fun useItems(trainee: Trainee, trainingSelected: StatName? = null, requireCharmForTraining: Boolean = false) {
        if (date.day < 13 || bStopItemUseThisTurn) return

        val needSync = !bInventorySynced
        val conservedEnergyItem = getConservedEnergyItem(currentInventory)
        val hasEnergyItems =
            currentInventory.any { (name, count) ->
                val effectiveCount = if (name == conservedEnergyItem) count - 1 else count
                effectiveCount > 0 && shopList.energyItemNames.contains(name)
            } ||
                ((currentInventory["Royal Kale Juice"] ?: 0) > 0)
        val hasMoodItems = currentInventory.any { (name, count) -> count > 0 && (name == "Berry Sweet Cupcake" || name == "Plain Cupcake") }
        val hasBadConditionItems = currentInventory.any { (name, count) -> count > 0 && shopList.badConditionHealItemNames.contains(name) && canHealActiveNegativeStatus(name, trainee) }
        val hasStatItems = currentInventory.any { (name, count) -> count > 0 && shopList.statItemNames.contains(name) }

        val skipTrainingEffectItems = shouldConserveTrainingEffectItems(trainingSelected, trainee)
        val selectedMainGainForMegaphone =
            if (trainingSelected != null) training.cachedAnalysisResults?.firstOrNull { it.name == trainingSelected }?.statGains?.get(trainingSelected) ?: 0 else 0
        val hasMegaphones =
            !skipTrainingEffectItems &&
                trainingSelected != null &&
                trainee.megaphoneTurnCounter == 0 &&
                MegaphoneSelection.bestEligibleMegaphone(selectedMainGainForMegaphone, currentInventory, megaphoneThresholds) != null
        val hasAnkleWeights =
            trainingSelected != null &&
                currentInventory.any { (name, count) ->
                    count > 0 &&
                        name ==
                        when (trainingSelected) {
                            StatName.SPEED -> "Speed Ankle Weights"
                            StatName.STAMINA -> "Stamina Ankle Weights"
                            StatName.POWER -> "Power Ankle Weights"
                            StatName.GUTS -> "Guts Ankle Weights"
                            else -> ""
                        }
                }
        val failureChance = training.failureChanceFor(trainingSelected) ?: 0
        val hasCharm = !skipTrainingEffectItems && trainingSelected != null && !bUsedCharmToday && failureChance >= 20 && (currentInventory["Good-Luck Charm"] ?: 0) > 0

        val potentialUse =
            (trainee.energy <= energyThresholdToUseEnergyItems && hasEnergyItems) ||
                (trainee.mood <= Mood.NORMAL && trainee.energy < 70 && hasMoodItems) ||
                (trainee.currentNegativeStatuses.isNotEmpty() && hasBadConditionItems) ||
                hasStatItems ||
                hasMegaphones ||
                hasAnkleWeights ||
                hasCharm

        if (needSync || potentialUse) {
            val reasons = mutableListOf<String>()
            if (needSync) reasons.add("Sync needed")
            if (trainee.energy <= energyThresholdToUseEnergyItems && hasEnergyItems) reasons.add("Low energy")
            if (trainee.mood <= Mood.NORMAL && trainee.energy < 70 && hasMoodItems) reasons.add("Low mood")
            if (trainee.currentNegativeStatuses.isNotEmpty() && hasBadConditionItems) reasons.add("Bad conditions")
            if (hasStatItems) reasons.add("Stat items available")
            if (hasMegaphones) reasons.add("Megaphone available")
            if (hasAnkleWeights) reasons.add("Ankle weights available")
            if (hasCharm) reasons.add("Good-luck charm available")

            MessageLog.i(TAG, "[TRACKBLAZER] Opening Training Items dialog (${reasons.joinToString(", ")})...")
            if (shopList.openTrainingItemsDialog()) {
                manageInventoryItems(trainee, trainingSelected, requireCharmForTraining = requireCharmForTraining)
            }
        } else {
            MessageLog.i(TAG, "[TRACKBLAZER] Skipping Training Items dialog as no relevant items are in the cached inventory.")
        }
    }

    /**
     * Returns a formatted summary of the current inventory categorized with item amounts.
     *
     * @param withDividers If true, includes the standard "Current Inventory" dividers and footer.
     * @return Formatted inventory summary string.
     */
    fun getInventorySummary(withDividers: Boolean = false): String {
        // Group items by category from the central shopItems mapping.
        val inventoryByCategory =
            currentInventory.filter { it.value > 0 }.keys.groupBy { itemName ->
                shopList.shopItems[itemName]?.category ?: "Other"
            }

        val summary =
            if (withDividers) {
                StringBuilder("\n============== Current Inventory ==============\n")
            } else {
                StringBuilder("\n[Current Inventory]\n")
            }

        var hasItems = false

        // Sort categories to maintain consistent order (Stats first, then others).
        val categoryOrder = listOf("Stats", "Energy and Motivation", "Bond", "Get Good Conditions", "Heal Bad Conditions", "Training Facilities", "Training Effects", "Races")
        val sortedCategories =
            inventoryByCategory.keys.sortedWith(
                compareBy { category ->
                    val index = categoryOrder.indexOf(category)
                    if (index == -1) categoryOrder.size else index
                },
            )

        sortedCategories.forEach { category ->
            val items = inventoryByCategory[category] ?: emptyList()
            if (items.isNotEmpty()) {
                summary.append("\n$category\n")
                items.sorted().forEach { name ->
                    summary.append("- $name: ${currentInventory[name]}\n")
                }
                hasItems = true
            }
        }

        if (!hasItems) {
            if (bInventorySynced) {
                summary.append("\nInventory is empty.\n")
            } else {
                summary.append("\nInventory has not been scanned yet.\n")
            }
        }

        if (withDividers) {
            summary.append("\n===============================================")
        }

        return summary.toString()
    }

    /**
     * Whether the current energy item belongs in the best combination of available energy items. Greedy
     * maximization with a small overshoot above 100% allowed, so a larger combined gain (Vita 65 + 40 =
     * 105) beats a strictly-under-100 one (65 + 20 = 85).
     *
     * @param trainee The trainee's current state.
     * @param itemName The name of the item being considered.
     * @param nextInventory The current inventory counts reflecting changes in this pass.
     * @param remainingItemsOfInterest The set of items we still expect to encounter in the current pass.
     * @return True if this item should be used, false otherwise.
     */
    private fun isBestEnergyItemToUse(trainee: Trainee, itemName: String, nextInventory: Map<String, Int>, remainingItemsOfInterest: Set<String>): Boolean {
        val currentGain = energyGains[itemName] ?: return false
        val currentEnergy = trainee.energy

        val hasMoodItems = nextInventory.any { (name, count) -> count > 0 && (name == "Berry Sweet Cupcake" || name == "Plain Cupcake") }
        val isKaleJuiceUsable = currentEnergy <= 20 || hasMoodItems || trainee.mood == Mood.AWFUL

        // Royal Kale Juice "Last Resort" logic: If energy is very low, we prioritize Kale Juice over everything.
        // It gives 100, so any other energy item used first would be wasted.
        if (currentEnergy <= 20 && isKaleJuiceUsable) {
            val hasKaleJuice =
                (itemName == "Royal Kale Juice") ||
                    (nextInventory["Royal Kale Juice"] ?: 0) > 0 ||
                    remainingItemsOfInterest.contains("Royal Kale Juice")
            if (hasKaleJuice) {
                return itemName == "Royal Kale Juice"
            }
        }

        // Collect all available energy items from this scan pass.
        // Always reserve one unit of the lowest-tier item for emergency race recovery, unless force-override is active.
        val availableEnergyItems = mutableListOf<Int>()
        val conserveItem = if (!bForceUseReservedItem) energyItemConservationOrder.firstOrNull { (nextInventory[it] ?: 0) > 0 } else null
        remainingItemsOfInterest.forEach { name ->
            val gain = energyGains[name]
            if (gain != null) {
                // If this is Kale Juice, only include it if it's usable.
                if (name == "Royal Kale Juice" && !isKaleJuiceUsable) return@forEach

                var count = (nextInventory[name] ?: 0)

                if (name == conserveItem && count > 0) {
                    count--
                }

                repeat(count) { availableEnergyItems.add(gain) }
            }
        }

        // Safety net: if the current item was not counted via remainingItemsOfInterest (already-removed edge case),
        // make sure the greedy sees it as an available option.
        if (!remainingItemsOfInterest.contains(itemName)) {
            availableEnergyItems.add(currentGain)
        }

        // Sort gains descending for greedy selection.
        availableEnergyItems.sortDescending()

        // Greedy with soft overshoot: prefer combinations that approach 100% even if they exceed it by up to 10.
        // This prefers Vita 65 + Vita 40 (= 105) over Vita 65 + Vita 20 (= 85) so we don't leave ~15% on the table.
        val overshootCap = 110
        var simulatedEnergy = currentEnergy
        val pickedEnergyItems = mutableListOf<Int>()
        for (gain in availableEnergyItems) {
            if (simulatedEnergy + gain <= overshootCap) {
                simulatedEnergy += gain
                pickedEnergyItems.add(gain)
            }
        }

        // If currentGain was one of the picked items, use it.
        return pickedEnergyItems.contains(currentGain)
    }
}

/** Polls [onShopFrame] up to [tries] times, calling [pause] between frames, so a shop still sliding in is not mistaken for a failed entry. */
internal fun awaitShopOpen(tries: Int, onShopFrame: () -> Boolean, pause: () -> Unit): Boolean {
    repeat(tries) { attempt ->
        if (onShopFrame()) return true
        if (attempt < tries - 1) pause()
    }
    return false
}

/** Shop check state after tapping the Shop dialog button: (shouldCheckShop, shopCheckCounter, initialShopCheckPerformed). A tap that never opened the shop keeps the check pending. */
internal fun shopFlagsAfterDialogTap(enteredShop: Boolean, shopCheckCounter: Int, initialShopCheckPerformed: Boolean): Triple<Boolean, Int, Boolean> =
    if (enteredShop) Triple(false, 0, true) else Triple(true, shopCheckCounter, initialShopCheckPerformed)

/** True when a Good-Luck Charm is already queued or will be queued this turn, making energy recovery redundant. */
internal fun isCharmPlannedThisTurn(
    usedCharmToday: Boolean,
    day: Int,
    failureChance: Int,
    charmCount: Int,
    conserveTrainingEffectItems: Boolean,
): Boolean =
    usedCharmToday ||
        (day >= 13 && failureChance >= 20 && charmCount > 0 && !conserveTrainingEffectItems)

/**
 * True when a training selected under `ignoreFailureChance = true` must be re-validated without ignoring failure chance:
 * no Good-Luck Charm was actually applied this turn (phantom cached stock, conserved, disabled, below 20%, or confirm failed),
 * yet the selected training exceeds the active failure-chance limit.
 */
internal fun needsUncharmedRevalidation(
    trainingSelected: StatName?,
    usedCharmToday: Boolean,
    selectedExceedsFailureLimit: Boolean,
): Boolean = trainingSelected != null && !usedCharmToday && selectedExceedsFailureLimit

/**
 * Reason a Trackblazer fallback force-training must be refused, or null when a fresh analysis
 * confirmed the stat is eligible (not skipped, blacklisted, or restricted).
 */
internal fun forceTrainingRefusalReason(
    skippedReason: String?,
    isBlacklisted: Boolean,
    isRestricted: Boolean,
    analysisCompleted: Boolean,
    hasCachedAnalysis: Boolean,
): String? =
    when {
        skippedReason != null -> skippedReason
        isBlacklisted -> "blacklisted"
        isRestricted -> "restricted"
        !analysisCompleted || !hasCachedAnalysis -> "no current analysis"
        else -> null
    }

/**
 * True when a consolidated item pass staged items (such as Megaphones or Ankle Weights) for a
 * high-failure training that required a Good-Luck Charm, yet the charm was not queued. Closing
 * without confirming discards the staged items instead of spending them on a pick about to drop.
 */
internal fun shouldAbortUncharmedItemPass(
    requireCharmForTraining: Boolean,
    usedCharmToday: Boolean,
    itemsUsedCount: Int,
): Boolean = requireCharmForTraining && !usedCharmToday && itemsUsedCount > 0

/** Result of the two-step Training Items confirmation (Confirm Use -> Use Training Items). */
internal enum class ItemDialogConfirmOutcome {
    CONFIRMED,
    CLOSED_WITHOUT_CONFIRMING,
    DIALOG_STILL_OPEN,
}

/**
 * Tracks Trackblazer megaphone duration decrements so a real turn ticks at most once.
 *
 * Turns 73-75 (Climax/Finale) execute both a main-screen action and a mandatory race on the same
 * real turn; [lastTickedFinaleDay] prevents the paired mandatory race from ticking a second time.
 * Re-entrant or nested `executeAction` -> `handleRaceEvents` paths are also guarded by
 * [actionDepth] and [handledInCurrentAction].
 */
internal class MegaphoneTurnTracker {
    private var lastTickedFinaleDay: Int = -1
    private var actionDepth: Int = 0
    private var handledInCurrentAction: Boolean = false

    fun onNewTurn() {
        lastTickedFinaleDay = -1
    }

    fun beginAction() {
        if (actionDepth == 0) handledInCurrentAction = false
        actionDepth++
    }

    fun endAction() {
        if (actionDepth > 0) actionDepth--
        if (actionDepth == 0) handledInCurrentAction = false
    }

    /**
     * Decrements [currentTurns] by 1 if the megaphone has not already ticked on this real turn.
     * Returns the updated turns remaining, or `null` when no decrement occurred.
     */
    /** True when the most recent [tick] call represents a newly completed real turn (used to deduplicate shop ticks too). */
    var lastTickAdvancedTurn: Boolean = false
        private set

    fun tick(
        currentTurns: Int,
        day: Int,
        fromMandatoryRace: Boolean,
    ): Int? {
        if (actionDepth > 0 && handledInCurrentAction) {
            lastTickAdvancedTurn = false
            return null
        }
        if (day >= 73 && day == lastTickedFinaleDay) {
            if (actionDepth > 0) handledInCurrentAction = true
            if (fromMandatoryRace) lastTickedFinaleDay = -1
            lastTickAdvancedTurn = false
            return null
        }
        if (actionDepth > 0) handledInCurrentAction = true
        lastTickedFinaleDay = if (!fromMandatoryRace && day >= 73) day else -1
        lastTickAdvancedTurn = true
        return if (currentTurns > 0) currentTurns - 1 else null
    }
}

/**
 * Whether Trackblazer's end-of-turn megaphone and shop counters should tick after [Trackblazer.executeAction].
 * A failed energy recovery or a training pass that exited without advancing the turn keeps the current turn's counters intact.
 */
internal fun shouldAdvanceTrackblazerTurnCounters(
    actionExecuted: Boolean,
    action: MainScreenAction,
    energyRecoveryFailed: Boolean,
    turnAdvanced: Boolean,
): Boolean = actionExecuted && action != MainScreenAction.NONE && !energyRecoveryFailed && turnAdvanced

/**
 * Resets Trackblazer's consecutive race streak on mood recovery only when the recovery actually
 * succeeded, so a missed Recreation tap never clears the streak.
 */
internal fun shouldResetConsecutiveRacesForAction(action: MainScreenAction): Boolean =
    action == MainScreenAction.TRAIN ||
        action == MainScreenAction.DATE ||
        action == MainScreenAction.REST ||
        action == MainScreenAction.RECOVER_MOOD

/**
 * Spends a turn no training is good enough for. Mood goes first when it is low and energy allows; when that did not use the turn (it may refuse
 * before the first training) energy recovery follows, or the bot would read the same turn until it stops.
 *
 * @param turnUnspent Asked between the two recoveries, so one turn never gets two actions.
 * @return The recovery that used the turn, as the decision trace names it, or null when none did.
 */
internal fun recoverTurnWithoutTraining(
    mood: Mood,
    energy: Int,
    recoverMood: () -> Boolean,
    turnUnspent: () -> Boolean,
    recoverEnergy: () -> Boolean,
): String? {
    if (mood == Mood.AWFUL || (mood <= Mood.NORMAL && energy >= 20)) {
        if (recoverMood()) return "RECOVER_MOOD"
        if (!turnUnspent()) return null
    }
    return if (recoverEnergy()) "RECOVER_ENERGY" else null
}

internal fun applyTrackblazerMoodRecovery(
    currentConsecutiveRaceCount: Int,
    performRecovery: () -> Boolean,
    onReset: (Int) -> Unit = {},
): Pair<Boolean, Int> {
    val recovered = performRecovery()
    if (!recovered) return false to currentConsecutiveRaceCount
    onReset(currentConsecutiveRaceCount)
    return true to 0
}

/**
 * Trackblazer's item-aware mood recovery decision: returns `null` when item use is stopped for
 * the turn so the normal [Campaign.shouldRecoverMood] path decides, `true` when energy is high
 * or no mood cupcakes are stocked, and `false` when stocked cupcakes will handle low-energy mood.
 */
internal fun trackblazerMoodRecoveryDecision(
    stopItemUseThisTurn: Boolean,
    energy: Int,
    hasMoodItems: Boolean,
): Boolean? =
    when {
        stopItemUseThisTurn -> null
        energy >= 70 -> true
        !hasMoodItems -> true
        else -> false
    }

/**
 * Only an explicit [DialogConfirmUse] call (from Exchange Complete quick-use) may confirm items
 * via [Trackblazer.handleDialogs]; generic dialog sweeps always cancel instead of spending items.
 */
internal fun shouldConfirmUseDialog(explicitConfirmUse: Boolean): Boolean = explicitConfirmUse

/**
 * Runs the two-step Training Items confirmation (Confirm Use -> Use Training Items) and closes
 * open modals if either click fails. When cleanup clicks fail, re-checks whether the dialog is
 * still open so the caller can stop item use for this turn without confirming.
 */
internal fun confirmItemDialogClicks(
    clickConfirmUse: () -> Boolean,
    clickUseItems: () -> Boolean,
    waitDialog: () -> Unit,
    clickCancel: () -> Boolean,
    clickClose: () -> Boolean,
    isItemDialogOpen: () -> Boolean = { false },
    onConfirmUseFailed: () -> Unit = {},
    onUseItemsFailed: () -> Unit = {},
): ItemDialogConfirmOutcome {
    if (!clickConfirmUse()) {
        onConfirmUseFailed()
        val closed = clickClose()
        if (closed) waitDialog()
        return if (!closed && isItemDialogOpen()) {
            ItemDialogConfirmOutcome.DIALOG_STILL_OPEN
        } else {
            ItemDialogConfirmOutcome.CLOSED_WITHOUT_CONFIRMING
        }
    }
    waitDialog()
    if (!clickUseItems()) {
        onUseItemsFailed()
        val cancelled = clickCancel()
        if (cancelled) waitDialog()
        val closed = clickClose()
        if (closed) waitDialog()
        return if ((!cancelled || !closed) && isItemDialogOpen()) {
            ItemDialogConfirmOutcome.DIALOG_STILL_OPEN
        } else {
            ItemDialogConfirmOutcome.CLOSED_WITHOUT_CONFIRMING
        }
    }
    return ItemDialogConfirmOutcome.CONFIRMED
}
