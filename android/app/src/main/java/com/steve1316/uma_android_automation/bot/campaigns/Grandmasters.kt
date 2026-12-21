package com.steve1316.uma_android_automation.bot.campaigns

import android.content.Context
import com.steve1316.automation_library.utils.MessageLog
import com.steve1316.automation_library.utils.SettingsHelper
import com.steve1316.uma_android_automation.MainActivity
import com.steve1316.uma_android_automation.StartModule
import com.steve1316.uma_android_automation.bot.Campaign
import com.steve1316.uma_android_automation.bot.deOutfitTraineeName
import com.steve1316.uma_android_automation.bot.DialogHandlerResult
import com.steve1316.uma_android_automation.bot.Game
import com.steve1316.uma_android_automation.bot.GrandmastersAbsorbDecision
import com.steve1316.uma_android_automation.bot.GrandmastersAbsorbInput
import com.steve1316.uma_android_automation.bot.GrandmastersAbsorbPolicy
import com.steve1316.uma_android_automation.bot.GrandmastersFragmentContext
import com.steve1316.uma_android_automation.bot.MainScreenAction
import com.steve1316.uma_android_automation.bot.RaceScreenAbortGuard
import com.steve1316.uma_android_automation.bot.Racing
import com.steve1316.uma_android_automation.components.ButtonClose
import com.steve1316.uma_android_automation.components.ButtonNext
import com.steve1316.uma_android_automation.components.ButtonRace
import com.steve1316.uma_android_automation.components.ButtonTryAgain
import com.steve1316.uma_android_automation.components.DialogInterface
import com.steve1316.uma_android_automation.components.DialogUtils
import com.steve1316.uma_android_automation.components.DialogWisdomAcquired
import com.steve1316.uma_android_automation.components.IconOneFreePerDayTooltip
import android.graphics.Bitmap
import com.steve1316.uma_android_automation.types.StatName
import com.steve1316.uma_android_automation.utils.FragmentRead
import com.steve1316.uma_android_automation.utils.FragmentSlotState
import com.steve1316.uma_android_automation.utils.GoddessColor
import com.steve1316.uma_android_automation.utils.GrandmastersGeometry
import com.steve1316.uma_android_automation.utils.GrandmastersTryAgainAction
import com.steve1316.uma_android_automation.utils.ScreenBand
import com.steve1316.uma_android_automation.utils.SparkPixelSampler
import com.steve1316.uma_android_automation.utils.decideGrandmastersTryAgain
import com.steve1316.uma_android_automation.utils.gameY
import com.steve1316.uma_android_automation.utils.grandmastersAbsorbConfirmPresent
import com.steve1316.uma_android_automation.utils.grandmastersInsightTreeLearnable
import com.steve1316.uma_android_automation.utils.grandmastersInsightTreePresent
import com.steve1316.uma_android_automation.utils.grandmastersSpecialRaceMainPresent
import com.steve1316.uma_android_automation.utils.grandmastersWisdomAcquiredDialogPresent
import com.steve1316.uma_android_automation.utils.grandmastersWisdomReadyLayoutOnMain
import com.steve1316.uma_android_automation.utils.grandmastersWisdomReadyOnRaceDay
import com.steve1316.uma_android_automation.utils.predictWisdomColor
import com.steve1316.uma_android_automation.utils.projectSlotsAfterTraining
import com.steve1316.uma_android_automation.utils.readGrandmastersFragmentSlotStates
import com.steve1316.uma_android_automation.utils.readGrandmastersFragmentSlots
import com.steve1316.uma_android_automation.utils.readGrandmastersInsightTreeWisdomColor
import com.steve1316.uma_android_automation.utils.readGrandmastersTrainingFragments
import com.steve1316.uma_android_automation.utils.readGrandmastersWisdomAcquiredColor
import com.steve1316.uma_android_automation.utils.resolveReadyWisdomColor
import com.steve1316.uma_android_automation.utils.selectProgenitorsFragmentEventOption

/**
 * Grandmasters scenario ("Grandmasters: Legacies Immortal"): extends the shared [Campaign] loop
 * with post-Late-Dec special races (GR, WBC, SWBC), the 5-turn Grandmasters phase and finale,
 * alarm-clock-safe Try Again handling for non-fatal scenario races, and MVP Divine Wisdom
 * reading and absorption.
 */
class Grandmasters(game: Game) : Campaign(game) {
    override val capturesFinaleWins: Boolean = true

    /** True while driving a standalone post-Late-Dec special race (GR, WBC, or SWBC). */
    private var inSpecialRace: Boolean = false

    /** Per-race retry count restored from persisted special-race state across a restart or queue retry. */
    private var restoredSpecialRaceRetries: Int = 0

    /** Bounds repeated failed post-entry special-race runs so a stuck playback or finalize yields to recovery. */
    private val specialRaceRunAbortGuard = RaceScreenAbortGuard()

    /** Carried 8-slot Fragments sidebar state from the main screen (projected forward on training) for event steering. */
    internal var carriedFragmentSlots: List<GoddessColor?> = List(8) { null }

    /** Tri-state sidebar read distinguishing confirmed empty diamonds from occluded or unreadable slots. */
    internal var carriedFragmentSlotStates: List<FragmentSlotState> = List(8) { FragmentSlotState.UNREADABLE }

    /** True once [onMainScreenEntry] observed all 8 Fragments sidebar slots cleanly in this career session. */
    internal var carriedFragmentSlotsObserved: Boolean = false

    /** True when the main screen showed the Wisdom Ready pill this turn (tree is full until turn end). */
    internal var wisdomReadyHeldThisTurn: Boolean = false

    /** True after Divine Wisdom is absorbed on the current turn so same-turn main-screen re-entry preserves the full-tree veto until a turn-advancing action runs. */
    internal var wisdomAbsorbedThisTurn: Boolean = false

    /** Exact fresh turn number when [onWisdomAbsorbed] fired, used as a secondary clear when an exact date change proves the turn moved. */
    private var wisdomAbsorbedExactDay: Int = -1

    /** Passive per-turn training badge read used to advance [carriedFragmentSlots] before post-training events fire. */
    private var turnTrainingFragments: Map<StatName, FragmentRead?>? = null

    /** Actual goddess color observed on the "Wisdom Acquired!" dialog or Insight Tree peek (resolves coin-flip ties). */
    internal var lastAcquiredWisdomColor: GoddessColor? = null

    override fun resetRaceScreenAbortGuards() {
        super.resetRaceScreenAbortGuards()
        specialRaceRunAbortGuard.reset()
    }

    private fun currentSpecialRaceTraineeToken(): String =
        specialRaceTraineeToken(
            appliedPresetTrainee = SettingsHelper.getStringSetting("general", "appliedPresetTrainee"),
            currentProfileName = SettingsHelper.getStringSetting("misc", "currentProfileName"),
            ocrTraineeName = trainee.name,
        )

    init {
        val rawPersisted = StartModule.queueStateValue(game.myContext, SPECIAL_RACE_PENDING_KEY)
        val currentTrainee =
            specialRaceTraineeToken(
                appliedPresetTrainee = SettingsHelper.getStringSetting("general", "appliedPresetTrainee"),
                currentProfileName = SettingsHelper.getStringSetting("misc", "currentProfileName"),
            )
        val (restoredInSpecial, pendingAfterInit, restoredRetries) =
            applySpecialRaceStateOnInit(
                careerInFlight = game.careerInFlight,
                careerLaunched = game.careerLaunched,
                inMemoryPending = pendingSpecialRace,
                inMemoryRetries = pendingSpecialRaceRetries,
                inMemoryTrainee = pendingSpecialRaceTrainee,
                persistedRaw = rawPersisted,
                currentTrainee = currentTrainee,
                nowMs = System.currentTimeMillis(),
                inMemoryAtMs = pendingSpecialRaceAtMs,
            )
        inSpecialRace = restoredInSpecial
        restoredSpecialRaceRetries = if (restoredInSpecial) restoredRetries else 0
        // Apply restored retry count immediately in init before Campaign.process() can run
        // tryHandleAllDialogs() on an already-open Try Again dialog after a restart.
        if (restoredInSpecial && restoredSpecialRaceRetries > 0) {
            racing.retriesThisRace = maxOf(racing.retriesThisRace, restoredSpecialRaceRetries)
            racing.resetForSpecialRace(preserveRetries = true)
        }
        if (restoredInSpecial &&
            specialRaceMarkerCoversRetries(
                inMemoryPending = pendingSpecialRace,
                inMemoryTrainee = pendingSpecialRaceTrainee,
                inMemoryAtMs = pendingSpecialRaceAtMs,
                persistedRaw = rawPersisted,
                currentTrainee = currentTrainee,
                nowMs = System.currentTimeMillis(),
            )
        ) {
            racing.attemptState.hasActiveRaceContext = true
        }
        // Never wipe pendingSpecialRace on a cold-start probe Game(careerInFlight = false,
        // careerLaunched = false) built by CareerLaunchNavigator.ensureInitialised() before the
        // run's own Game. Clear only on positive evidence (a newly launched career, main-screen
        // entry, standard race entry, or special-race completion).
        if (game.careerLaunched) {
            setPendingSpecialRace(pendingAfterInit, retriesUsed = 0)
        }
    }

    /** Clears live instance special-race state when [Game.start] launches a fresh career after init. */
    internal fun resetSpecialRaceStateForFreshCareer() {
        inSpecialRace = false
        restoredSpecialRaceRetries = 0
        specialRaceRunAbortGuard.reset()
        racing.resetForSpecialRace(preserveRetries = false)
        carriedFragmentSlots = List(8) { null }
        carriedFragmentSlotStates = List(8) { FragmentSlotState.UNREADABLE }
        carriedFragmentSlotsObserved = false
        wisdomReadyHeldThisTurn = false
        clearAbsorbedWisdomHold()
        turnTrainingFragments = null
        lastAcquiredWisdomColor = null
    }

    override fun onActiveRaceAttemptCleared() {
        if (inSpecialRace || pendingSpecialRace || restoredSpecialRaceRetries > 0) {
            inSpecialRace = false
            restoredSpecialRaceRetries = 0
            setPendingSpecialRace(false)
        }
    }

    /**
     * Restores persisted or in-memory special-race state when [Game.start] enters a resumed career
     * without launching a new one (covers queue-disabled single-run restarts where `careerInFlight`
     * started false in `init` because the queue cold-start probe did not run).
     */
    internal fun restorePendingSpecialRaceForResumedCareer() {
        if (inSpecialRace || game.careerLaunched) return
        val rawPersisted = StartModule.queueStateValue(game.myContext, SPECIAL_RACE_PENDING_KEY)
        val currentTrainee =
            specialRaceTraineeToken(
                appliedPresetTrainee = SettingsHelper.getStringSetting("general", "appliedPresetTrainee"),
                currentProfileName = SettingsHelper.getStringSetting("misc", "currentProfileName"),
                ocrTraineeName = trainee.name,
            )
        val (restoredInSpecial, _, restoredRetries) =
            applySpecialRaceStateOnInit(
                careerInFlight = true,
                careerLaunched = false,
                inMemoryPending = pendingSpecialRace,
                inMemoryRetries = pendingSpecialRaceRetries,
                inMemoryTrainee = pendingSpecialRaceTrainee,
                persistedRaw = rawPersisted,
                currentTrainee = currentTrainee,
                nowMs = System.currentTimeMillis(),
                inMemoryAtMs = pendingSpecialRaceAtMs,
            )
        if (restoredInSpecial) {
            inSpecialRace = true
            restoredSpecialRaceRetries = restoredRetries
            if (restoredRetries > 0) {
                racing.retriesThisRace = maxOf(racing.retriesThisRace, restoredRetries)
                racing.resetForSpecialRace(preserveRetries = true)
            }
            if (specialRaceMarkerCoversRetries(
                    inMemoryPending = pendingSpecialRace,
                    inMemoryTrainee = pendingSpecialRaceTrainee,
                    inMemoryAtMs = pendingSpecialRaceAtMs,
                    persistedRaw = rawPersisted,
                    currentTrainee = currentTrainee,
                    nowMs = System.currentTimeMillis(),
                )
            ) {
                racing.attemptState.hasActiveRaceContext = true
            }
        }
    }

    private fun setPendingSpecialRace(active: Boolean, retriesUsed: Int = if (active) maxOf(restoredSpecialRaceRetries, racing.retriesThisRace) else 0): Boolean {
        val clampedRetries = if (active) retriesUsed.coerceAtLeast(0) else 0
        val traineeToken = if (active) currentSpecialRaceTraineeToken() else ""
        val nowMs = System.currentTimeMillis()
        val persisted =
            StartModule.setQueueStateValue(
                game.myContext,
                SPECIAL_RACE_PENDING_KEY,
                encodePendingSpecialRace(active, nowMs, clampedRetries, traineeToken),
            )
        if (!active || persisted) {
            pendingSpecialRace = active
            pendingSpecialRaceRetries = clampedRetries
            pendingSpecialRaceTrainee = traineeToken
            pendingSpecialRaceAtMs = if (active) nowMs else 0L
            if (!active) restoredSpecialRaceRetries = 0
        }
        return persisted
    }

    /** Turn on which a held Wisdom was already checked so the bot does not reopen the Tree repeatedly. */
    private var lastWisdomHeldDay: Int = -1

    /** Bounds consecutive failed GR/WBC/SWBC Race Details entries so a stuck special race stops cleanly. */
    private val specialRaceEntryGuard: SpecialRaceEntryGuard = SpecialRaceEntryGuard()

    override fun shouldSkipInjuryCheckForFinals(): Boolean = shouldSkipInjuryCheckForDay(date.day)

    override fun checkMandatoryRacePrepScreen(): Boolean {
        val bitmap = game.imageUtils.getSourceBitmap()
        val sampler = SparkPixelSampler { x, y -> bitmap.getPixel(x, y) }
        // GR, WBC, and SWBC display IconRaceDayRibbon on a standalone screen with no Race List;
        // bypass Campaign's mandatory race prep so checkCampaignSpecificConditions() runs runSpecialRace().
        if (grandmastersSpecialRaceMainPresent(sampler, bitmap.width, bitmap.height)) {
            return false
        }
        return super.checkMandatoryRacePrepScreen()
    }

    override fun isScenarioHandledDialog(name: String): Boolean = name == DialogWisdomAcquired.name

    override fun handleDialogs(dialog: DialogInterface?, args: Map<String, Any>): DialogHandlerResult =
        resolveGrandmastersDialogResult(super.handleDialogs(dialog, args)) { resolved ->
            val dialogBitmap = game.imageUtils.getSourceBitmap()
            val dialogSampler = SparkPixelSampler { x, y -> dialogBitmap.getPixel(x, y) }
            readGrandmastersWisdomAcquiredColor(dialogSampler, dialogBitmap.width, dialogBitmap.height)?.let {
                lastAcquiredWisdomColor = it
            }
            MessageLog.i(TAG, "[GRANDMASTERS] Closed \"Wisdom Acquired!\" dialog; deferring absorb decision to main screen.")
            if (!resolved.close(game.imageUtils)) {
                tapMapped(
                    GrandmastersGeometry.WISDOM_DIALOG_CLOSE_X,
                    GrandmastersGeometry.WISDOM_DIALOG_BUTTON_Y,
                    ScreenBand.DIALOG,
                    dialogBitmap.width,
                    dialogBitmap.height,
                )
            }
            game.wait(1.0, skipWaitingForLoading = true)
        }

    override fun checkCampaignSpecificConditions(): Boolean {
        val bitmap = game.imageUtils.getSourceBitmap()
        val sampler = SparkPixelSampler { x, y -> bitmap.getPixel(x, y) }
        if (grandmastersWisdomAcquiredDialogPresent(sampler, bitmap.width, bitmap.height)) {
            // Pixel-probe fallback when dialog OCR misses "Wisdom Acquired!": capture the real goddess color, then close.
            readGrandmastersWisdomAcquiredColor(sampler, bitmap.width, bitmap.height)?.let {
                lastAcquiredWisdomColor = it
            }
            MessageLog.i(TAG, "[GRANDMASTERS] Closed \"Wisdom Acquired!\" dialog via pixel fallback; deferring absorb decision to main screen.")
            tapMapped(GrandmastersGeometry.WISDOM_DIALOG_CLOSE_X, GrandmastersGeometry.WISDOM_DIALOG_BUTTON_Y, ScreenBand.DIALOG, bitmap.width, bitmap.height)
            game.wait(1.0, skipWaitingForLoading = true)
            return true
        }
        if (grandmastersSpecialRaceMainPresent(sampler, bitmap.width, bitmap.height)) {
            specialRaceRunAbortGuard.syncRestartAttempts(gameRestartAttemptsThisEpisode)
            if (specialRaceRunAbortGuard.isExhausted()) {
                MessageLog.w(TAG, "[WARN] checkCampaignSpecificConditions:: Skipping Grandmasters special-race re-entry after repeated post-entry aborts so unknown-screen recovery can escalate.")
                return false
            }
            return runSpecialRace(bitmap.width, bitmap.height)
        }
        return false
    }

    override fun onMainScreenEntry() {
        inSpecialRace = false
        setPendingSpecialRace(false)
        specialRaceEntryGuard.recordSuccess()
        specialRaceRunAbortGuard.reset()
        val bitmap = game.imageUtils.getSourceBitmap()
        val sampler = SparkPixelSampler { x, y -> bitmap.getPixel(x, y) }
        val slotStates = readGrandmastersFragmentSlotStates(sampler, bitmap.width, bitmap.height)
        val treeLayout = grandmastersWisdomReadyLayoutOnMain(sampler, bitmap.width, bitmap.height)
        applyMainScreenFragmentObservation(slotStates, wisdomReadyPillPresent = treeLayout != null)
        if (treeLayout == null) {
            return
        }
        wisdomReadyHeldThisTurn = true
        val day = if (date.dayObserved) date.day else -1
        if (day > 0 && day == lastWisdomHeldDay) return
        val slots = carriedFragmentSlots

        val (treeTapX, treeTapY) = mainTreeTapPoint(treeLayout)
        var readyColor = resolveReadyWisdomColor(slots, lastAcquiredWisdomColor)
        var treeOpenedForPeek = false
        if (readyColor == null) {
            tapMapped(treeTapX, treeTapY, ScreenBand.BOTTOM, bitmap.width, bitmap.height)
            game.wait(1.2, skipWaitingForLoading = true)
            val treeBmp = game.imageUtils.getSourceBitmap()
            val treeSampler = SparkPixelSampler { x, y -> treeBmp.getPixel(x, y) }
            readyColor = readGrandmastersInsightTreeWisdomColor(treeSampler, treeBmp.width, treeBmp.height)
            if (readyColor != null) lastAcquiredWisdomColor = readyColor
            treeOpenedForPeek = true
        }
        val restingTurn = trainee.energy in 0 until REST_ENERGY_THRESHOLD
        val isRaceDay = cachedMandatoryRaceDay || cachedScheduledRaceDay
        val verdict =
            GrandmastersAbsorbPolicy.decide(
                GrandmastersAbsorbInput(
                    readyColor = readyColor,
                    slotsFilled = slots.count { it != null },
                    day = day,
                    energyPercent = trainee.energy,
                    isRaceDayMain = isRaceDay,
                    isRestingOrInfirmaryTurn = restingTurn,
                    isGmFinaleRaceDay = date.bIsFinaleSeason && isRaceDay,
                ),
            )
        MessageLog.i(TAG, verdict.logLine)
        if (verdict.decision == GrandmastersAbsorbDecision.ABSORB) {
            if (!treeOpenedForPeek) {
                tapMapped(treeTapX, treeTapY, ScreenBand.BOTTOM, bitmap.width, bitmap.height)
                game.wait(1.2, skipWaitingForLoading = true)
            }
            if (absorbFromOpenInsightTree()) {
                // Darley's Wisdom restores energy and mood; refresh before decideNextAction() picks Rest vs Train.
                trainee.updateEnergy(game.imageUtils)
                trainee.updateMood(game.imageUtils)
            }
        } else {
            if (treeOpenedForPeek) {
                val peekBmp = game.imageUtils.getSourceBitmap()
                val peekSampler = SparkPixelSampler { x, y -> peekBmp.getPixel(x, y) }
                closeInsightTreeIfOpen(peekSampler, peekBmp.width, peekBmp.height) {
                    closeInsightTree(peekBmp.width, peekBmp.height)
                }
            }
            if (day > 0) {
                lastWisdomHeldDay = day
            }
        }
    }

    override fun handleRaceEvents(isScheduledRace: Boolean): Boolean {
        inSpecialRace = false
        setPendingSpecialRace(false)
        specialRaceRunAbortGuard.reset()
        maybeAbsorbWisdomOnRaceDay()
        val didRace = super.handleRaceEvents(isScheduledRace)
        if (didRace) clearAbsorbedWisdomHold()
        return didRace
    }

    override fun handleStandaloneRace(): Boolean {
        if (inSpecialRace) {
            if (restoredSpecialRaceRetries > racing.retriesThisRace) {
                racing.retriesThisRace = restoredSpecialRaceRetries
            }
            MessageLog.i(TAG, "[GRANDMASTERS] Resuming in-progress special race (GR/WBC/SWBC); keeping special-race retry handling active (retriesUsed=${racing.retriesThisRace}).")
            racing.resetForSpecialRace(preserveRetries = true)
        }
        val succeeded = super.handleStandaloneRace()
        if (succeeded) {
            clearAbsorbedWisdomHold()
            if (inSpecialRace) {
                inSpecialRace = false
                setPendingSpecialRace(false, retriesUsed = 0)
            }
        }
        return succeeded
    }

    /**
     * Checks for a ready Divine Wisdom on the race-day main screen before entering a mandatory/finale
     * race (Darley's +35% race stat bonus applies when absorbed from the main screen before racing).
     */
    private fun maybeAbsorbWisdomOnRaceDay() {
        val bitmap = game.imageUtils.getSourceBitmap()
        val sampler = SparkPixelSampler { x, y -> bitmap.getPixel(x, y) }
        if (!grandmastersWisdomReadyOnRaceDay(sampler, bitmap.width, bitmap.height)) return

        val day = if (date.dayObserved) date.day else -1
        wisdomReadyHeldThisTurn = true
        val slots = readGrandmastersFragmentSlots(sampler, bitmap.width, bitmap.height)
        val predicted = resolveReadyWisdomColor(slots, lastAcquiredWisdomColor)

        // When the left Fragments panel is hidden (GM Finale race day) or the 8-slot count is tied without a dialog read,
        // peek at the Insight Tree to read the ready goddess directly.
        if (predicted == null) {
            tapMapped(GrandmastersGeometry.TREE_BUTTON_RACEDAY_X, GrandmastersGeometry.TREE_BUTTON_RACEDAY_Y, ScreenBand.BOTTOM, bitmap.width, bitmap.height)
            game.wait(1.2, skipWaitingForLoading = true)
            val treeBmp = game.imageUtils.getSourceBitmap()
            val treeSampler = SparkPixelSampler { x, y -> treeBmp.getPixel(x, y) }
            val treeColor = readGrandmastersInsightTreeWisdomColor(treeSampler, treeBmp.width, treeBmp.height)
            if (treeColor != null) lastAcquiredWisdomColor = treeColor
            val verdict =
                GrandmastersAbsorbPolicy.decide(
                    GrandmastersAbsorbInput(
                        readyColor = treeColor,
                        slotsFilled = 8,
                        day = day,
                        energyPercent = trainee.energy,
                        isRaceDayMain = true,
                        isGmFinaleRaceDay = date.bIsFinaleSeason,
                    ),
                )
            MessageLog.i(TAG, verdict.logLine)
            if (verdict.decision == GrandmastersAbsorbDecision.ABSORB) {
                absorbFromOpenInsightTree()
            } else {
                closeInsightTreeIfOpen(treeSampler, treeBmp.width, treeBmp.height) {
                    closeInsightTree(treeBmp.width, treeBmp.height)
                }
            }
            return
        }

        val verdict =
            GrandmastersAbsorbPolicy.decide(
                GrandmastersAbsorbInput(
                    readyColor = predicted,
                    slotsFilled = slots.count { it != null },
                    day = day,
                    energyPercent = trainee.energy,
                    isRaceDayMain = true,
                    isGmFinaleRaceDay = date.bIsFinaleSeason,
                ),
            )
        MessageLog.i(TAG, verdict.logLine)
        if (verdict.decision == GrandmastersAbsorbDecision.ABSORB) {
            tapMapped(GrandmastersGeometry.TREE_BUTTON_RACEDAY_X, GrandmastersGeometry.TREE_BUTTON_RACEDAY_Y, ScreenBand.BOTTOM, bitmap.width, bitmap.height)
            game.wait(1.2, skipWaitingForLoading = true)
            absorbFromOpenInsightTree()
        }
    }

    private fun absorbFromOpenInsightTree(): Boolean {
        var treeSeen = false
        for (attempt in 1..3) {
            val bmp = game.imageUtils.getSourceBitmap()
            val sampler = SparkPixelSampler { x, y -> bmp.getPixel(x, y) }
            if (grandmastersInsightTreePresent(sampler, bmp.width, bmp.height)) {
                treeSeen = true
                if (!grandmastersInsightTreeLearnable(sampler, bmp.width, bmp.height)) {
                    MessageLog.i(TAG, "[GRANDMASTERS] [ABSORB] Insight Tree is not Learnable; closing cleanly.")
                    closeInsightTree(bmp.width, bmp.height)
                    return false
                }
                tapMapped(GrandmastersGeometry.TREE_ABSORB_X, GrandmastersGeometry.TREE_BUTTON_Y, ScreenBand.BOTTOM, bmp.width, bmp.height)
                game.wait(1.2, skipWaitingForLoading = true)
                break
            }
            game.wait(0.8, skipWaitingForLoading = true)
        }
        if (!treeSeen) return false

        // Confirm the Absorb Confirmation dialog, then wait for the absorb banner and close the
        // reopened Active Insight Tree so callers never act with the modal covering the screen.
        for (attempt in 1..3) {
            val bmp = game.imageUtils.getSourceBitmap()
            val sampler = SparkPixelSampler { x, y -> bmp.getPixel(x, y) }
            if (grandmastersAbsorbConfirmPresent(sampler, bmp.width, bmp.height)) {
                tapMapped(GrandmastersGeometry.ABSORB_CONFIRM_ACCEPT_X, GrandmastersGeometry.ABSORB_CONFIRM_BUTTON_Y, ScreenBand.DIALOG, bmp.width, bmp.height)
                MessageLog.i(TAG, "[GRANDMASTERS] [ABSORB] Confirmed Divine Wisdom absorption.")
                val outcome =
                    closeInsightTreeAfterAbsorb(
                        initialWait = { game.wait(1.5, skipWaitingForLoading = true) },
                        pollWait = { game.wait(0.8, skipWaitingForLoading = true) },
                        isInsightTreeOpen = {
                            val pollBmp = game.imageUtils.getSourceBitmap()
                            val pollSampler = SparkPixelSampler { x, y -> pollBmp.getPixel(x, y) }
                            grandmastersInsightTreePresent(pollSampler, pollBmp.width, pollBmp.height)
                        },
                        isMainOrRaceDayVisible = { checkMainScreen() || super.checkMandatoryRacePrepScreen() },
                        tapCloseTree = {
                            val closeBmp = game.imageUtils.getSourceBitmap()
                            closeInsightTree(closeBmp.width, closeBmp.height)
                        },
                    )
                when (outcome) {
                    PostAbsorbTreeCloseOutcome.CLOSED_REOPENED_TREE ->
                        MessageLog.i(TAG, "[GRANDMASTERS] [ABSORB] Closed reopened Active Insight Tree.")
                    PostAbsorbTreeCloseOutcome.DID_NOT_REOPEN ->
                        MessageLog.i(TAG, "[GRANDMASTERS] [ABSORB] Insight Tree did not reopen; main screen already visible.")
                    PostAbsorbTreeCloseOutcome.TIMED_OUT -> {
                        MessageLog.w(TAG, "[GRANDMASTERS] [ABSORB] Post-absorb Insight Tree close timed out; skipping energy/mood refresh.")
                        return false
                    }
                }
                onWisdomAbsorbed()
                return true
            }
            game.wait(0.8, skipWaitingForLoading = true)
        }
        // Close the Insight Tree if Absorb Confirmation never opened so callers do not act on a modal.
        val afterBmp = game.imageUtils.getSourceBitmap()
        val afterSampler = SparkPixelSampler { x, y -> afterBmp.getPixel(x, y) }
        if (grandmastersInsightTreePresent(afterSampler, afterBmp.width, afterBmp.height)) {
            MessageLog.w(TAG, "[GRANDMASTERS] [ABSORB] Absorb confirmation timed out; closing Insight Tree.")
            closeInsightTree(afterBmp.width, afterBmp.height)
        }
        return false
    }

    /**
     * Clears ready-wisdom tracking after a successful absorption. The game keeps all 8 Insight
     * Tree slots filled until the absorb turn ends, so [carriedFragmentSlots] stays intact for the
     * rest of this turn's training scan and Progenitors event checks.
     */
    internal fun onWisdomAbsorbed() {
        lastWisdomHeldDay = -1
        lastAcquiredWisdomColor = null
        wisdomAbsorbedThisTurn = true
        wisdomAbsorbedExactDay = exactFreshObservedDay()
    }

    internal fun clearAbsorbedWisdomHold() {
        wisdomAbsorbedThisTurn = false
        wisdomAbsorbedExactDay = -1
    }

    private fun exactFreshObservedDay(): Int {
        val currentDate: com.steve1316.uma_android_automation.types.GameDate? = date
        return if (currentDate != null && currentDate.dayObserved && currentDate.lastUpdateSucceeded && currentDate.lastUpdateDayExact && currentDate.day > 0) {
            currentDate.day
        } else {
            -1
        }
    }

    internal fun applyMainScreenFragmentObservation(
        slotStates: List<FragmentSlotState>,
        wisdomReadyPillPresent: Boolean,
    ) {
        val slots = slotStates.map { it.toGoddessColorOrNull() }
        carriedFragmentSlotStates = slotStates
        carriedFragmentSlots = slots
        carriedFragmentSlotsObserved = slotStates.none { it == FragmentSlotState.UNREADABLE }
        val exactDay = exactFreshObservedDay()
        if (wisdomAbsorbedThisTurn && wisdomAbsorbedExactDay > 0 && exactDay > 0 && exactDay != wisdomAbsorbedExactDay) {
            clearAbsorbedWisdomHold()
        }
        wisdomReadyHeldThisTurn = wisdomAbsorbedThisTurn || wisdomReadyPillPresent
        turnTrainingFragments = null
        if (!wisdomReadyPillPresent) {
            lastAcquiredWisdomColor = null
        }
    }

    override fun executeAction(action: MainScreenAction, bIsScheduledRaceDay: Boolean): Boolean {
        val executed = super.executeAction(action, bIsScheduledRaceDay)
        if (bLastActionTurnAdvanced) clearAbsorbedWisdomHold()
        return executed
    }

    override fun onInfirmaryVisitCompletedTurn() {
        super.onInfirmaryVisitCompletedTurn()
        clearAbsorbedWisdomHold()
    }

    override fun onRecoveryDialogCompletedTurn(dialogName: String) {
        super.onRecoveryDialogCompletedTurn(dialogName)
        clearAbsorbedWisdomHold()
    }

    override fun onCareerReenteredFromLobby() {
        super.onCareerReenteredFromLobby()
        clearAbsorbedWisdomHold()
    }

    private fun closeInsightTree(width: Int, height: Int) {
        tapMapped(GrandmastersGeometry.TREE_CLOSE_X, GrandmastersGeometry.TREE_BUTTON_Y, ScreenBand.BOTTOM, width, height)
        game.wait(1.0, skipWaitingForLoading = true)
    }

    private fun tapMapped(x1080: Int, y1920: Int, band: ScreenBand, width: Int, height: Int) {
        val tapX = x1080 * width / 1080.0
        val tapY = gameY(y1920.toDouble(), band, width, height)
        game.tap(tapX, tapY)
    }

    override fun onTrainingFacilityAnalyzed(
        statName: StatName,
        selectedIndex: Int,
        sourceBitmap: Bitmap,
    ) {
        val existing = turnTrainingFragments
        if (existing == null) {
            turnTrainingFragments =
                readGrandmastersTrainingFragments(
                    sampler = SparkPixelSampler { x, y -> sourceBitmap.getPixel(x, y) },
                    width = sourceBitmap.width,
                    height = sourceBitmap.height,
                    selectedIndex = selectedIndex,
                )
            return
        }
        if (existing.values.none { it == null || it.stat == null }) return
        val fresh =
            readGrandmastersTrainingFragments(
                sampler = SparkPixelSampler { x, y -> sourceBitmap.getPixel(x, y) },
                width = sourceBitmap.width,
                height = sourceBitmap.height,
                selectedIndex = selectedIndex,
            )
        turnTrainingFragments = mergeGrandmastersTrainingFragments(existing, fresh)
    }

    override fun grandmastersFragmentContext(): GrandmastersFragmentContext? {
        if (!carriedFragmentSlotsObserved && !wisdomReadyHeldThisTurn) return null
        val badges = turnTrainingFragments ?: return null
        if (badges.values.all { it == null }) return null
        val freeSlots = freeGrandmastersFragmentSlotCount(carriedFragmentSlotStates, wisdomReadyHeldThisTurn) ?: return null
        return GrandmastersFragmentContext(badges = badges, freeSlots = freeSlots)
    }

    override fun onTrainingExecuted(statName: StatName) {
        if (carriedFragmentSlotsObserved && !wisdomReadyHeldThisTurn) {
            carriedFragmentSlots = projectSlotsAfterTraining(carriedFragmentSlots, turnTrainingFragments?.get(statName))
            carriedFragmentSlotStates = carriedFragmentSlots.map { FragmentSlotState.fromGoddessColorOrEmpty(it) }
        }
        clearAbsorbedWisdomHold()
        turnTrainingFragments = null
    }

    override fun selectScenarioEventOptionOverride(
        eventTitle: String,
        eventRewards: List<String>,
        selectionWeights: List<Int>,
    ): Int? {
        if (!carriedFragmentSlotsObserved || wisdomReadyHeldThisTurn) return null
        val day = if (date.dayObserved) date.day else -1
        val chosen = selectProgenitorsFragmentEventOption(eventTitle, eventRewards, selectionWeights, carriedFragmentSlots, day) ?: return null
        MessageLog.i(
            TAG,
            "[GRANDMASTERS] [PROGENITORS] Steered fragment event option=${chosen + 1} for slots=${carriedFragmentSlots.count { it != null }}/8 on day=$day.",
        )
        return chosen
    }

    /**
     * Drives a standalone GR / WBC / SWBC special race day from its main screen through direct
     * Race Details (there is no Race List screen), paddock/race, results, and the post-race
     * Special Race Progress / GM tutorial screen.
     */
    private fun runSpecialRace(width: Int, height: Int): Boolean {
        MessageLog.i(TAG, "[GRANDMASTERS] Special race day (GR/WBC/SWBC) detected; running pre-race stop checks.")
        runSpecialRacePreChecks()
        // Clear stale grade, fans, goal-race, and retry-declined flags from the prior race so a lost
        // GR/WBC/SWBC never inherits G1/goal status and buys an Alarm Clock with Carats against policy.
        // Preserve restored special-race retries or a declined-purchase flag if re-entering an already-started special race.
        val preserveRetries = inSpecialRace && (restoredSpecialRaceRetries > 0 || racing.retriesThisRace > 0 || racing.bAlarmClockPolicySkippedThisRace)
        if (preserveRetries) {
            racing.retriesThisRace = maxOf(racing.retriesThisRace, restoredSpecialRaceRetries)
        } else {
            restoredSpecialRaceRetries = 0
        }
        racing.resetForSpecialRace(preserveRetries = preserveRetries)
        inSpecialRace = true
        var entered = false
        var completed = false
        try {
            tapMapped(GrandmastersGeometry.SPECIAL_RACE_BUTTON_X, GrandmastersGeometry.SPECIAL_RACE_BUTTON_Y, ScreenBand.BOTTOM, width, height)
            game.wait(1.5, skipWaitingForLoading = true)

            // Special races open Race Details directly (no Race List): confirm entry with the green Race button.
            for (attempt in 1..4) {
                if (ButtonRace.click(game.imageUtils)) {
                    MessageLog.i(TAG, "[GRANDMASTERS] Confirmed special race entry from Race Details.")
                    entered = true
                    break
                }
                game.wait(1.0, skipWaitingForLoading = true)
            }
            if (!entered) {
                if (specialRaceEntryGuard.recordFailure()) {
                    val reason =
                        "Grandmasters special race Race Details did not open after " +
                            "${specialRaceEntryGuard.maxFailures} consecutive attempts. Stopping so the career stays intact."
                    MessageLog.e(TAG, "[GRANDMASTERS] $reason")
                    StartModule.queueStopKey = "GRANDMASTERS_SPECIAL_RACE_STUCK"
                    StartModule.queueStopReason = reason
                    StartModule.queueStopRequested = true
                    throw InterruptedException(reason)
                }
                MessageLog.w(
                    TAG,
                    "[GRANDMASTERS] Special race Race Details confirmation did not appear " +
                        "(attempt ${specialRaceEntryGuard.consecutiveFailures}/${specialRaceEntryGuard.maxFailures}); returning to main loop.",
                )
                return true
            }
            specialRaceEntryGuard.recordSuccess()
            // Persist special-race and active-attempt records only after Race Details entry is confirmed
            // so failed entry attempts never leave a stray active record for a race that never started.
            setPendingSpecialRace(true)
            racing.beginActiveRaceAttempt(runningGoalRace = false, finaleSeason = false, grade = null)

            game.waitForLoading()
            val raceCompleted = racing.runRaceWithRetries()
            val resultsFinalized = if (raceCompleted) racing.finalizeRaceResults(isExtra = false) else false
            completed = specialRaceRunCompleted(raceCompleted = raceCompleted, resultsFinalized = resultsFinalized)
            if (!completed) {
                specialRaceRunAbortGuard.recordAbort()
                MessageLog.w(
                    TAG,
                    "[GRANDMASTERS] Special race did not complete cleanly (raceCompleted=$raceCompleted, resultsFinalized=$resultsFinalized); keeping special-race state armed and reporting failure.",
                )
                return false
            }
            clearAbsorbedWisdomHold()
            resetRaceScreenAbortGuards()
            // Advance Special Race Progress (Next) or the Grandmasters tutorial overlay (Close) if shown right after.
            game.wait(1.5, skipWaitingForLoading = true)
            for (step in 1..4) {
                if (checkMainScreen() || checkTrainingEventScreen() || checkEndScreen()) break
                when {
                    ButtonNext.click(game.imageUtils) -> {
                        MessageLog.i(TAG, "[GRANDMASTERS] Advanced post-special-race progress screen (Next).")
                        game.wait(1.5, skipWaitingForLoading = true)
                    }
                    ButtonClose.click(game.imageUtils) -> {
                        MessageLog.i(TAG, "[GRANDMASTERS] Closed post-special-race overlay (Close).")
                        game.wait(1.5, skipWaitingForLoading = true)
                    }
                    else -> break
                }
            }
            return true
        } finally {
            inSpecialRace = resolveSpecialRaceFlagAfterExit(entered = entered, completed = completed)
            setPendingSpecialRace(inSpecialRace)
        }
    }

    /**
     * Handles the auto-opening Try Again dialog on non-fatal Grandmasters races (GR, WBC, SWBC, and
     * the Grandmasters finale). Strictly follows the user's Alarm Clock / retry settings and never
     * spends an Alarm Clock without permission or aborts the career on Cancel.
     */
    override fun handleScenarioTryAgain(dialog: DialogInterface, args: Map<String, Any>): DialogHandlerResult? {
        val nonFatalRace = inSpecialRace || racing.bRunningFinaleRace || (date.bIsFinaleSeason && racing.hasActiveRaceContext)
        val freeRetryShown = IconOneFreePerDayTooltip.check(game.imageUtils)
        val action =
            decideGrandmastersTryAgain(
                isNonFatalScenarioRace = nonFatalRace,
                disableRaceRetries = racing.disableRaceRetries,
                enableFreeRaceRetry = racing.enableFreeRaceRetry,
                freeRetryShown = freeRetryShown,
                alarmClockPolicySkipped = racing.bAlarmClockPolicySkippedThisRace,
                retriesThisRace = racing.retriesThisRace,
                raceRetriesRemaining = racing.raceRetries,
                maxRetriesPerRace = racing.maxRetriesPerRace,
            )
        val policy = SettingsHelper.getStringSetting("racing", "alarmClockPolicy", "Never")
        when (action) {
            GrandmastersTryAgainAction.DEFER_TO_STANDARD -> return null
            GrandmastersTryAgainAction.USE_FREE_RETRY -> {
                MessageLog.i(TAG, "[GRANDMASTERS] Scenario race loss: using daily free race retry.")
            }
            GrandmastersTryAgainAction.USE_ALARM_CLOCK -> {
                val raceLimit = Racing.raceRetryLimit(false, racing.retriesThisRace, racing.raceRetries, racing.maxRetriesPerRace)
                MessageLog.i(
                    TAG,
                    "[GRANDMASTERS] " +
                        Racing.raceRetryText(freeRetryShown, racing.retriesThisRace + 1, raceLimit, (racing.raceRetries - 1).coerceAtLeast(0), policy, racing.lastRaceGrade, false),
                )
            }
            GrandmastersTryAgainAction.CANCEL_AND_CONTINUE -> {
                MessageLog.i(
                    TAG,
                    "[GRANDMASTERS] Scenario race Try Again declined per retry/Alarm Clock settings " +
                        "(disableRaceRetries=${racing.disableRaceRetries}, retriesThisRace=${racing.retriesThisRace}, " +
                        "raceRetries=${racing.raceRetries}, policy=$policy); tapping Cancel and continuing career.",
                )
            }
        }
        val handled =
            executeGrandmastersTryAgain(
                action = action,
                getRaceRetries = { racing.raceRetries },
                setRaceRetries = { racing.raceRetries = it },
                getRetriesThisRace = { racing.retriesThisRace },
                setRetriesThisRace = { racing.retriesThisRace = it },
                persistRetryCount = {
                    val savedAttempt = racing.persistActiveRaceAttemptProgress()
                    val savedSpecial =
                        if (!savedAttempt) {
                            false
                        } else if (inSpecialRace) {
                            val ok = setPendingSpecialRace(true, retriesUsed = it)
                            if (ok) racing.resetForSpecialRace(preserveRetries = true)
                            ok
                        } else {
                            true
                        }
                    if (!savedAttempt || !savedSpecial) {
                        MessageLog.w(TAG, "[GRANDMASTERS] Failed to persist Try Again retry count before tapping; declining retry to prevent overspend.")
                    }
                    savedAttempt && savedSpecial
                },
                tapFreeRetryOk = { dialog.ok(game.imageUtils) },
                tapAlarmClockTryAgain = {
                    game.wait(0.5)
                    ButtonTryAgain.click(game.imageUtils)
                },
                tapCancel = { dialog.close(game.imageUtils) },
                waitAfterTap = { game.wait(0.5) },
                isTryAgainStillOpen = { DialogUtils.getDialog(game.imageUtils)?.name == "try_again" },
            )
        return if (handled) DialogHandlerResult.Handled(dialog) else null
    }

    companion object {
        private val TAG: String = "[${MainActivity.loggerTag}]Grandmasters"

        /** Energy threshold below which a turn is treated as a likely Rest turn when deciding Blue/Yellow absorbs. */
        private const val REST_ENERGY_THRESHOLD = 35

        /** Maximum consecutive failed Race Details entries on GR/WBC/SWBC before stopping cleanly. */
        internal const val MAX_SPECIAL_RACE_ENTRY_FAILURES = 4

        /** Survives a mid-special-race run retry or process death so a resumed Grandmasters instance keeps special-race Try Again handling. */
        @Volatile
        internal var pendingSpecialRace: Boolean = false

        /** Per-race retry count paired with [pendingSpecialRace] so a process death or queue retry never exceeds maxRetriesPerRace. */
        @Volatile
        internal var pendingSpecialRaceRetries: Int = 0

        /** Trainee identity paired with [pendingSpecialRace] so a resumed different trainee never inherits a stale special-race marker. */
        @Volatile
        internal var pendingSpecialRaceTrainee: String = ""

        /** Timestamp paired with [pendingSpecialRace] so an in-memory marker obeys the same 24h expiry window. */
        @Volatile
        internal var pendingSpecialRaceAtMs: Long = 0L

        /** Queue-state key persisting [pendingSpecialRace] across process deaths. */
        internal const val SPECIAL_RACE_PENDING_KEY = "gmPendingSpecialRace"

        /** Same 24-hour freshness window as saved queue state so a stale flag never leaks to a later day. */
        internal const val SPECIAL_RACE_PENDING_MAX_AGE_MS: Long = 24 * 60 * 60 * 1000L

        /** Grandmasters turns 73-77 are normal training turns with an Infirmary; only turn 78 (finale race day) skips it. */
        internal fun shouldSkipInjuryCheckForDay(day: Int): Boolean = day >= 78

        /** Clears in-memory and persisted special-race state when a fresh career is launched after init. */
        internal fun clearPendingSpecialRace(context: Context) {
            pendingSpecialRace = false
            pendingSpecialRaceRetries = 0
            pendingSpecialRaceTrainee = ""
            pendingSpecialRaceAtMs = 0L
            StartModule.setQueueStateValue(context, SPECIAL_RACE_PENDING_KEY, encodePendingSpecialRace(false, System.currentTimeMillis(), 0, ""))
        }
    }
}

/** Bounds consecutive failed GR/WBC/SWBC Race Details entries so a stuck special race stops cleanly instead of looping until timeout. */
internal class SpecialRaceEntryGuard(val maxFailures: Int = Grandmasters.MAX_SPECIAL_RACE_ENTRY_FAILURES) {
    var consecutiveFailures: Int = 0
        private set

    /** Returns true once consecutive failed entries reach [maxFailures] and the run must stop cleanly. */
    fun recordFailure(): Boolean {
        consecutiveFailures++
        return consecutiveFailures >= maxFailures
    }

    fun recordSuccess() {
        consecutiveFailures = 0
    }
}

/**
 * True only when BOTH race execution and results finalization succeeded; failing either keeps
 * `inSpecialRace` armed in `finally`, skips post-race Next/Close taps, and reports false.
 */
internal fun specialRaceRunCompleted(raceCompleted: Boolean, resultsFinalized: Boolean): Boolean =
    raceCompleted && resultsFinalized

/**
 * Whether [Grandmasters] should keep its special-race flag armed when exiting `runSpecialRace`:
 * stays true if Race Details entry succeeded and the race did not finish cleanly (e.g. a stall
 * restart or interrupt) so a resumed paddock or Try Again dialog still uses Grandmasters handling.
 */
internal fun resolveSpecialRaceFlagAfterExit(entered: Boolean, completed: Boolean): Boolean = entered && !completed

/** Restores the special-race flag on a fresh [Grandmasters] instance only when resuming an in-flight career. */
internal fun restoreSpecialRaceFlagOnInit(careerInFlight: Boolean, pendingSpecialRace: Boolean): Boolean =
    careerInFlight && pendingSpecialRace

/** Persisted special-race marker carrying active state, timestamp, retries used, and optional trainee identity. */
internal data class SpecialRacePendingState(
    val active: Boolean,
    val atMs: Long,
    val retriesUsed: Int = 0,
    val trainee: String = "",
    val hasExplicitRetryCount: Boolean = false,
)

/** Encodes [pendingSpecialRace], its per-race retry count, and optional trainee identity for persistence in `queueState`. */
internal fun encodePendingSpecialRace(
    active: Boolean,
    nowMs: Long,
    retriesUsed: Int = 0,
    trainee: String = "",
): String =
    if (active) "1:$nowMs:${retriesUsed.coerceAtLeast(0)}:${trainee.trim()}" else "0"

/**
 * Canonical trainee token for Grandmasters special-race state so write-time and `init`-time
 * compute the same identity across outfit presets (`"[Peak Blue] Biwa Hayahide"`), base-card
 * presets, and custom profiles.
 */
internal fun specialRaceTraineeToken(
    appliedPresetTrainee: String,
    currentProfileName: String,
    ocrTraineeName: String = "",
): String {
    val raw =
        appliedPresetTrainee
            .ifBlank { currentProfileName }
            .ifBlank { ocrTraineeName }
            .trim()
    if (raw.isEmpty()) return ""
    return deOutfitTraineeName(raw.replace('_', ' ')).trim().replace(Regex("\\s+"), "_")
}

/** Normalizes any stored or incoming trainee token (including legacy `[Outfit]_Name` rows) for comparison. */
private fun normalizeSpecialRaceTraineeToken(token: String): String {
    val trimmed = token.trim()
    if (trimmed.isEmpty()) return ""
    return deOutfitTraineeName(trimmed.replace('_', ' ')).trim().replace(Regex("\\s+"), "_")
}

/**
 * Parses persisted `queueState` value for [Grandmasters.SPECIAL_RACE_PENDING_KEY]. Accepts both the
 * legacy `"1:<atMs>"` form and `"1:<atMs>:<retriesUsed>:<trainee>"`, expires after 24 hours, and
 * rejects a marker whose saved trainee differs from [currentTrainee] when both are non-blank.
 */
internal fun parsePendingSpecialRaceState(
    raw: String?,
    nowMs: Long,
    currentTrainee: String = "",
): SpecialRacePendingState {
    if (raw.isNullOrBlank() || !raw.startsWith("1:")) return SpecialRacePendingState(false, 0L, 0, "")
    val parts = raw.split(':', limit = 4)
    val atMs = parts.getOrNull(1)?.toLongOrNull() ?: return SpecialRacePendingState(false, 0L, 0, "")
    if (nowMs - atMs !in 0..Grandmasters.SPECIAL_RACE_PENDING_MAX_AGE_MS) return SpecialRacePendingState(false, 0L, 0, "")
    val parsedRetries = parts.getOrNull(2)?.toIntOrNull()
    val hasExplicitRetryCount = parsedRetries != null && parsedRetries >= 0
    val retries = parsedRetries?.coerceAtLeast(0) ?: 0
    val savedTrainee = normalizeSpecialRaceTraineeToken(parts.getOrNull(3).orEmpty())
    val normCurrent = normalizeSpecialRaceTraineeToken(currentTrainee)
    if (savedTrainee.isNotEmpty() && normCurrent.isNotEmpty() && savedTrainee != normCurrent) {
        return SpecialRacePendingState(false, 0L, 0, "")
    }
    return SpecialRacePendingState(
        active = true,
        atMs = atMs,
        retriesUsed = retries,
        trainee = savedTrainee,
        hasExplicitRetryCount = hasExplicitRetryCount,
    )
}

/**
 * True when in-memory special-race state or a modern 4-part persisted special-race row carries an
 * explicit retry count for [currentTrainee]. Legacy 2-part `"1:<atMs>"` rows carry no retry count
 * and therefore do not grant active race context to bypass uncovered Try Again fail-closed guards.
 */
internal fun specialRaceMarkerCoversRetries(
    inMemoryPending: Boolean,
    inMemoryTrainee: String,
    inMemoryAtMs: Long,
    persistedRaw: String?,
    currentTrainee: String,
    nowMs: Long,
): Boolean {
    val normCurrent = normalizeSpecialRaceTraineeToken(currentTrainee)
    val normInMemory = normalizeSpecialRaceTraineeToken(inMemoryTrainee)
    val inMemoryFresh = inMemoryAtMs == 0L || nowMs - inMemoryAtMs in 0..Grandmasters.SPECIAL_RACE_PENDING_MAX_AGE_MS
    val inMemoryMatches = inMemoryPending && inMemoryFresh && (normInMemory.isEmpty() || normCurrent.isEmpty() || normInMemory == normCurrent)
    if (inMemoryMatches) return true
    val persisted = parsePendingSpecialRaceState(persistedRaw, nowMs, normCurrent)
    return persisted.active && persisted.hasExplicitRetryCount
}

/**
 * Pure initialization for [Grandmasters] special-race flag and retry count across the real queue
 * Start order: a cold-start probe builds `Game(careerInFlight = false, careerLaunched = false)`
 * before the run's own resumed `Game(careerInFlight = true, careerLaunched = false)`. The probe
 * must NOT clear the pending state, while a newly launched career (`careerLaunched = true`) clears
 * both flag and retry count.
 */
internal fun applySpecialRaceStateOnInit(
    careerInFlight: Boolean,
    careerLaunched: Boolean,
    inMemoryPending: Boolean,
    inMemoryRetries: Int,
    persistedRaw: String?,
    currentTrainee: String,
    nowMs: Long,
    inMemoryTrainee: String = "",
    inMemoryAtMs: Long = 0L,
): Triple<Boolean, Boolean, Int> {
    val normCurrent = normalizeSpecialRaceTraineeToken(currentTrainee)
    val normInMemory = normalizeSpecialRaceTraineeToken(inMemoryTrainee)
    val inMemoryFresh = inMemoryAtMs == 0L || nowMs - inMemoryAtMs in 0..Grandmasters.SPECIAL_RACE_PENDING_MAX_AGE_MS
    val inMemoryMatches = inMemoryPending && inMemoryFresh && (normInMemory.isEmpty() || normCurrent.isEmpty() || normInMemory == normCurrent)
    val persisted = parsePendingSpecialRaceState(persistedRaw, nowMs, normCurrent)
    val effectivePending = inMemoryMatches || persisted.active
    val effectiveRetries =
        if (effectivePending) {
            maxOf(if (inMemoryMatches) inMemoryRetries.coerceAtLeast(0) else 0, persisted.retriesUsed)
        } else {
            0
        }
    val restoredInSpecial = restoreSpecialRaceFlagOnInit(careerInFlight && !careerLaunched, effectivePending)
    val pendingAfterInit = if (careerLaunched) false else effectivePending
    val retriesAfterInit = if (careerLaunched) 0 else effectiveRetries
    return Triple(restoredInSpecial, pendingAfterInit, retriesAfterInit)
}

/** Taps Insight Tree Close only when the Insight Tree modal is actually open on screen. */
internal fun closeInsightTreeIfOpen(
    sampler: SparkPixelSampler,
    width: Int,
    height: Int,
    tapClose: () -> Unit,
): Boolean {
    if (!grandmastersInsightTreePresent(sampler, width, height)) return false
    tapClose()
    return true
}

internal enum class PostAbsorbTreeCloseOutcome {
    /** Reopened Active Insight Tree was detected and closed. */
    CLOSED_REOPENED_TREE,

    /** Main or race-day screen was already visible; the Insight Tree did not reopen. */
    DID_NOT_REOPEN,

    /** Neither the Insight Tree nor the main screen appeared within the poll budget. */
    TIMED_OUT,
}

/**
 * After confirming Divine Wisdom absorption, waits briefly for the absorb banner, then polls for
 * the reopened Active Insight Tree and closes it so callers never read energy/mood or enter
 * training/racing with the modal covering the screen. Exits early when the main or race-day screen
 * is already visible (tree did not reopen), and bounds polling cleanly when neither appears.
 */
internal fun closeInsightTreeAfterAbsorb(
    initialWait: () -> Unit,
    pollWait: () -> Unit,
    isInsightTreeOpen: () -> Boolean,
    isMainOrRaceDayVisible: () -> Boolean,
    tapCloseTree: () -> Unit,
    maxPolls: Int = 8,
): PostAbsorbTreeCloseOutcome {
    initialWait()
    for (poll in 1..maxPolls) {
        if (isInsightTreeOpen()) {
            tapCloseTree()
            if (isInsightTreeOpen()) {
                tapCloseTree()
                if (isInsightTreeOpen()) {
                    return PostAbsorbTreeCloseOutcome.TIMED_OUT
                }
            }
            return PostAbsorbTreeCloseOutcome.CLOSED_REOPENED_TREE
        }
        if (isMainOrRaceDayVisible()) {
            return PostAbsorbTreeCloseOutcome.DID_NOT_REOPEN
        }
        if (poll < maxPolls) {
            pollWait()
        }
    }
    return PostAbsorbTreeCloseOutcome.TIMED_OUT
}

/**
 * Executes a non-fatal Grandmasters Try Again action.
 * - Free retries count only after the dialog closes so a stuck free dialog never inflates
 *   [retriesThisRace] (which scales the race timeout budget).
 * - Alarm Clock retries count as soon as the tap is issued so a slow dialog dismissal never
 *   triggers a second spend past [raceRetries] or [maxRetriesPerRace].
 */
internal fun executeGrandmastersTryAgain(
    action: GrandmastersTryAgainAction,
    getRaceRetries: () -> Int,
    setRaceRetries: (Int) -> Unit,
    getRetriesThisRace: () -> Int,
    setRetriesThisRace: (Int) -> Unit,
    tapFreeRetryOk: () -> Boolean,
    tapAlarmClockTryAgain: () -> Boolean,
    tapCancel: () -> Boolean,
    waitAfterTap: () -> Unit,
    isTryAgainStillOpen: () -> Boolean,
    persistRetryCount: (Int) -> Boolean = { true },
): Boolean {
    when (action) {
        GrandmastersTryAgainAction.DEFER_TO_STANDARD -> return false
        GrandmastersTryAgainAction.USE_FREE_RETRY -> {
            val tapped = tapFreeRetryOk()
            waitAfterTap()
            if (tapped && !isTryAgainStillOpen()) {
                val nextRetries = getRetriesThisRace() + 1
                setRaceRetries((getRaceRetries() - 1).coerceAtLeast(0))
                setRetriesThisRace(nextRetries)
                persistRetryCount(nextRetries)
            }
            return true
        }
        GrandmastersTryAgainAction.USE_ALARM_CLOCK -> {
            val prevRaceRetries = getRaceRetries()
            val prevRetriesThisRace = getRetriesThisRace()
            val nextRetriesThisRace = prevRetriesThisRace + 1
            setRaceRetries((prevRaceRetries - 1).coerceAtLeast(0))
            setRetriesThisRace(nextRetriesThisRace)
            if (!persistRetryCount(nextRetriesThisRace)) {
                setRaceRetries(prevRaceRetries)
                setRetriesThisRace(prevRetriesThisRace)
                tapCancel()
                waitAfterTap()
                return true
            }
            val tapped = tapAlarmClockTryAgain()
            if (!tapped) {
                setRaceRetries(prevRaceRetries)
                setRetriesThisRace(prevRetriesThisRace)
                persistRetryCount(prevRetriesThisRace)
            }
            waitAfterTap()
            return true
        }
        GrandmastersTryAgainAction.CANCEL_AND_CONTINUE -> {
            tapCancel()
            waitAfterTap()
            return true
        }
    }
}

/** Returns the count of empty trailing fragment slots (0..8), or null if a partial sidebar read left a gap. */
internal fun freeGrandmastersFragmentSlots(slots: List<GoddessColor?>): Int? {
    val nextEmpty = slots.indexOfFirst { it == null }
    if (nextEmpty < 0) return 0
    if (slots.subList(nextEmpty, slots.size).any { it != null }) return null
    return slots.size - nextEmpty
}

/**
 * Returns the count of confirmed trailing [FragmentSlotState.EMPTY] slots (0..8). Returns 0 when
 * [wisdomReady] is true (all 8 slots are full until turn end), and null when any slot is
 * [FragmentSlotState.UNREADABLE] or an empty slot precedes a filled slot.
 */
internal fun freeGrandmastersFragmentSlotCount(
    slotStates: List<FragmentSlotState>,
    wisdomReady: Boolean = false,
): Int? {
    if (wisdomReady) return 0
    if (slotStates.size != 8 || slotStates.any { it == FragmentSlotState.UNREADABLE }) return null
    val nextEmpty = slotStates.indexOfFirst { it == FragmentSlotState.EMPTY }
    if (nextEmpty < 0) return 0
    if (slotStates.subList(nextEmpty, slotStates.size).any { it != FragmentSlotState.EMPTY }) return null
    return slotStates.size - nextEmpty
}

/** Backfills tiles that were null or lacked stat icon metadata on the initial raised-tile frame using a subsequent unselected-tile read. */
internal fun mergeGrandmastersTrainingFragments(
    existing: Map<StatName, FragmentRead?>,
    fresh: Map<StatName, FragmentRead?>,
): Map<StatName, FragmentRead?> =
    existing.mapValues { (stat, badge) ->
        val freshBadge = fresh[stat]
        when {
            badge == null -> freshBadge
            badge.stat == null && freshBadge != null -> freshBadge.copy(isDouble = badge.isDouble || freshBadge.isDouble)
            else -> badge
        }
    }

/** Returns the 1080x1920 Tree button tap coordinates for [layout] (camp 3-button row vs normal 4-button row). */
internal fun mainTreeTapPoint(layout: com.steve1316.uma_android_automation.utils.GrandmastersMainTreeLayout): Pair<Int, Int> =
    layout.buttonX to layout.buttonY

/**
 * Intercepts an unhandled [DialogWisdomAcquired] returned by [Campaign.handleDialogs] after a
 * single [DialogUtils.getDialog] read so a dialog that finishes opening mid-call never escapes to
 * unhandled-dialog recovery.
 */
internal fun resolveGrandmastersDialogResult(
    superResult: DialogHandlerResult,
    onWisdomAcquired: (DialogInterface) -> Unit,
): DialogHandlerResult =
    if (superResult is DialogHandlerResult.Unhandled && superResult.dialog.name == DialogWisdomAcquired.name) {
        onWisdomAcquired(superResult.dialog)
        DialogHandlerResult.Handled(superResult.dialog)
    } else {
        superResult
    }
