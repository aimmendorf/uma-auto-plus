package com.steve1316.uma_android_automation.bot.campaigns

import android.content.Context
import android.graphics.Bitmap
import com.steve1316.automation_library.utils.MessageLog
import com.steve1316.automation_library.utils.SettingsHelper
import com.steve1316.uma_android_automation.MainActivity
import com.steve1316.uma_android_automation.StartModule
import com.steve1316.uma_android_automation.bot.Campaign
import com.steve1316.uma_android_automation.bot.DeferredGrandmastersWisdomOutcome
import com.steve1316.uma_android_automation.bot.DialogHandlerResult
import com.steve1316.uma_android_automation.bot.Game
import com.steve1316.uma_android_automation.bot.GrandConcertFanFacts
import com.steve1316.uma_android_automation.bot.GrandmastersAbsorbDecision
import com.steve1316.uma_android_automation.bot.GrandmastersAbsorbInput
import com.steve1316.uma_android_automation.bot.GrandmastersAbsorbPolicy
import com.steve1316.uma_android_automation.bot.GrandmastersAbsorbVerdict
import com.steve1316.uma_android_automation.bot.GrandmastersActivityKind
import com.steve1316.uma_android_automation.bot.GrandmastersBoardSummary
import com.steve1316.uma_android_automation.bot.GrandmastersEventChoiceResult
import com.steve1316.uma_android_automation.bot.GrandmastersFanRoute
import com.steve1316.uma_android_automation.bot.GrandmastersFragmentContext
import com.steve1316.uma_android_automation.bot.GrandmastersKnowledgeTree
import com.steve1316.uma_android_automation.bot.GrandmastersMechanics
import com.steve1316.uma_android_automation.bot.GrandmastersNonTrainingAction
import com.steve1316.uma_android_automation.bot.GrandmastersPolicy
import com.steve1316.uma_android_automation.bot.GrandmastersPolicyContext
import com.steve1316.uma_android_automation.bot.GrandmastersRaceObservations
import com.steve1316.uma_android_automation.bot.GrandmastersState
import com.steve1316.uma_android_automation.bot.GrandmastersTreeResolution
import com.steve1316.uma_android_automation.bot.GrandmastersWisdomDecisionInput
import com.steve1316.uma_android_automation.bot.GrandConcertFanPressure
import com.steve1316.uma_android_automation.bot.MainScreenAction
import com.steve1316.uma_android_automation.bot.PgDatePacingStatus
import com.steve1316.uma_android_automation.utils.readGrandmastersMainOffers
import com.steve1316.uma_android_automation.bot.RaceScreenAbortGuard
import com.steve1316.uma_android_automation.bot.Racing
import com.steve1316.uma_android_automation.bot.ScenarioState
import com.steve1316.uma_android_automation.bot.Training
import com.steve1316.uma_android_automation.bot.TrainingEvent
import com.steve1316.uma_android_automation.bot.deOutfitTraineeName
import com.steve1316.uma_android_automation.bot.recreationButtonsForScenario
import com.steve1316.uma_android_automation.components.ButtonBack
import com.steve1316.uma_android_automation.components.ButtonCancel
import com.steve1316.uma_android_automation.components.ButtonClose
import com.steve1316.uma_android_automation.components.ButtonNext
import com.steve1316.uma_android_automation.components.ButtonRace
import com.steve1316.uma_android_automation.components.ButtonRestAndRecreation
import com.steve1316.uma_android_automation.components.ButtonTryAgain
import com.steve1316.uma_android_automation.components.DialogInterface
import com.steve1316.uma_android_automation.components.DialogUtils
import com.steve1316.uma_android_automation.components.DialogWisdomAcquired
import com.steve1316.uma_android_automation.components.IconOneFreePerDayTooltip
import com.steve1316.uma_android_automation.components.IconRaceDayRibbon
import com.steve1316.uma_android_automation.components.IconRecreationDate
import com.steve1316.uma_android_automation.types.Mood
import com.steve1316.uma_android_automation.types.StatName
import com.steve1316.uma_android_automation.utils.FragmentRead
import com.steve1316.uma_android_automation.utils.FragmentSlotState
import com.steve1316.uma_android_automation.utils.FragmentStat
import com.steve1316.uma_android_automation.utils.GoddessColor
import com.steve1316.uma_android_automation.utils.GrandmastersGeometry
import com.steve1316.uma_android_automation.utils.GrandmastersTryAgainAction
import com.steve1316.uma_android_automation.utils.ScreenBand
import com.steve1316.uma_android_automation.utils.SparkPixelSampler
import com.steve1316.uma_android_automation.utils.decideGrandmastersTryAgain
import com.steve1316.uma_android_automation.utils.gameY
import com.steve1316.uma_android_automation.utils.grandmastersAbsorbConfirmPresent
import com.steve1316.uma_android_automation.utils.grandmastersAbsorbDisabled
import com.steve1316.uma_android_automation.utils.grandmastersInsightTreeLearnable
import com.steve1316.uma_android_automation.utils.grandmastersInsightTreePresent
import com.steve1316.uma_android_automation.utils.grandmastersSpecialRaceMainPresent
import com.steve1316.uma_android_automation.utils.grandmastersWisdomAcquiredDialogPresent
import com.steve1316.uma_android_automation.utils.grandmastersWisdomReadyLayoutOnMain
import com.steve1316.uma_android_automation.utils.grandmastersWisdomReadyOnMain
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
    internal override var raceObservations = GrandmastersRaceObservations()
        private set
    internal override val specialRaceResult: Boolean get() = inSpecialRace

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
        raceObservations = GrandmastersRaceObservations()
        debutPayout = null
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
        lastObservedSlots = List(GrandmastersKnowledgeTree.MAX_SHARD_SLOTS) { null }
        lastSlotsObserved = false
        lastSlotReadEpoch = -1L
        absorbedSinceLastSlotRead = false
        lastWisdomReady = false
        lastConfirmedTreeColor = null
        lastAcceptEpoch = null
        wisdomState.resetForFreshCareer()
        pgIdentity.resetForFreshCareer()
        passion.clear()
        recreationOutingsStarted = 0
        recreationChainComplete = false
        gmVelocityRampComplete = false
        gmVelocityRampLastCheckDay = null
        lastExecutedTrainingOffer = null
        lastExecutedTrainingDay = -1
        trackedShardStats.fill(null)
        trackedGoddessLevels =
            mutableMapOf(
                GoddessColor.RED to 0,
                GoddessColor.BLUE to 0,
                GoddessColor.YELLOW to 0,
            )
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
        passion.clear()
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

    /** Monotonic-epoch Wisdom lifecycle state (active wisdom, holds, deferral, and same-turn peek/attempt latches). */
    private val wisdomState = GrandmastersWisdomLifecycleState()

    /** Mirrors the last held-wisdom day for direct lifecycle inspection and reset on [onWisdomAbsorbed]. */
    private var lastWisdomHeldDay: Int = -1

    /** P&G support-card identity and 5-date progress tracker (guards Pal-only and non-5-outing group decks). */
    private val pgIdentity = GrandmastersPgIdentityState()
    private val passion = PassionObservation()

    // Results can also be non-support events, without a choice or a card owner.
    // The reward table in onTrainingEventResolved describes possibilities, never effects.
    private fun observeResult(bitmap: Bitmap) {
        if (bitmap.width <= 0 || bitmap.height <= 0) return passion.clear()
        val text = try {
            game.imageUtils.performOCROnRegion(
                bitmap, 0, 0, bitmap.width, bitmap.height, useThreshold = false,
                useGrayscale = false, scale = 1.0, ocrEngine = "mlkit", debugName = "gm_event_effect",
            )
        } catch (e: InterruptedException) {
            passion.clear()
            throw e
        } catch (_: RuntimeException) {
            return passion.clear()
        }
        if (passion.observe(text, turnAdvanceEpoch)) {
            MessageLog.i(TAG, "[GRANDMASTERS] P&G effect observed, active=${passion.read(turnAdvanceEpoch)}")
        }
    }

    override fun handleTrainingEvent() {
        super.handleTrainingEvent()
        if (!checkTrainingEventScreen()) observeResult(game.imageUtils.getSourceBitmap())
    }

    /** Last training fragment badge actually executed on the current turn, used to project post-training events. */
    private var lastExecutedTrainingOffer: FragmentRead? = null
    private var lastExecutedTrainingDay: Int = -1
    private var lastExecutedTrainingEpoch: Long = -1L

    /** Per-slot tracked [FragmentStat] for Senior `tabletTargetStatBonus`; stays all-null on resumed careers. */
    private val trackedShardStats: MutableList<FragmentStat?> = MutableList(GrandmastersKnowledgeTree.MAX_SHARD_SLOTS) { null }

    /** Latest sidebar shard read observed at the main-screen boundary (for pure [GrandmastersState] snapshots). */
    private var lastObservedSlots: List<GoddessColor?> = List(GrandmastersKnowledgeTree.MAX_SHARD_SLOTS) { null }
    private var lastSlotsObserved: Boolean = false
    private var lastSlotReadEpoch: Long = -1L
    private var absorbedSinceLastSlotRead: Boolean = false
    private var lastWisdomReady: Boolean = false
    private var lastConfirmedTreeColor: GoddessColor? = null
    private var lastAcceptEpoch: Long? = null
    private var pendingAbsorbOnAccept: ((GoddessColor?) -> Unit)? = null

    /**
     * Tracked per-goddess Insight Levels (`0..5`). Initialized only on a freshly launched career;
     * stays null on mid-career resumes rather than fabricating `0/0/0`.
     */
    private var trackedGoddessLevels: MutableMap<GoddessColor, Int>? =
        if (game.careerLaunched) {
            mutableMapOf(
                GoddessColor.RED to 0,
                GoddessColor.BLUE to 0,
                GoddessColor.YELLOW to 0,
            )
        } else {
            null
        }

    override fun resetDailyFlags() {
        super.resetDailyFlags()
        mainOffers = null
        lastExecutedTrainingOffer = null
        lastExecutedTrainingEpoch = -1L
        wisdomState.onResetDailyFlags()
    }

    private var mainOffers: Map<GrandmastersActivityKind, com.steve1316.uma_android_automation.utils.FragmentRead?>? = null

    private var debutPayout: Int? = null

    override fun considerFanRaceDeferral(): Boolean {
        if (!racing.hasFanRequirement || racing.hasTrophyRequirement || racing.hasInsufficientGoalRacePtsRequirement) return false
        if (!date.dayObserved || !date.lastUpdateSucceeded || !date.lastUpdateDayExact || bNeedToCheckFans || !trainee.bHasUpdatedAptitudes) return false
        val match = goalChainFacts?.match(trainee.name) as? GrandConcertFanFacts.Match.Matched ?: return false
        val rows = racing.raceCalendar.groupBy({ it.turnNumber }) {
            GrandConcertFanPressure.RaceRow(it.grade, it.fans, racing.worstRaceAptitude(it))
        }
        val ctx = grandmastersPolicyContext(emptyMap(),emptyMap())
        val route = GrandmastersFanRoute.afterTraining(ctx, trainee.fans, match.facts, rows, debutPayout) ?: return false
        MessageLog.i(TAG,"[GM_FANS] day=${ctx.turn} fans=${trainee.fans} energy=${ctx.energy} offers=${ctx.nonTrainingFragments} afterTraining=$route defer=${route.defer}")
        return route.defer
    }

    private fun mandatoryRaceTurnsForTrainee(): Set<Int> {
        val match = goalChainFacts?.match(trainee.name) as? GrandConcertFanFacts.Match.Matched ?: return emptySet()
        return match.facts.mandatoryGates.mapTo(mutableSetOf()) { it.turn }
    }

    private fun observedPgDatesCompleted(): Int? =
        pgIdentity.observedPgDatesCompleted(game.careerLaunched)

    private fun observedPgTotalOutings(): Int = pgIdentity.observedPgTotalOutings()

    private fun observedPgDatesUnlocked(): Boolean? = pgIdentity.observedPgDatesUnlocked(recreationOutingsStarted)

    override fun onGroupSupportObserved() {
        pgIdentity.onGroupSupportObserved()
    }

    override fun onSupportEventRecognized(supportName: String, eventTitle: String) {
        pgIdentity.onSupportEventRecognized(supportName, eventTitle)
    }

    private fun turnsUntilNextMandatoryRace(day: Int): Int? {
        if (day <= 0) return null
        return GrandmastersKnowledgeTree.forecastNextCareerRace(
            currentTurn = day,
            rawSlots = lastObservedSlots,
            mandatoryRaceTurns = mandatoryRaceTurnsForTrainee(),
            wisdomBlocking = lastWisdomReady || wisdomState.activeWisdomColor != null,
        ).turnsUntilRace
    }

    override fun onRecreationChainProgressSynced(completed: Int, total: Int) {
        pgIdentity.onGroupEventProgressSynced(total, completed)
    }

    override fun onRecreationCompletionObserved() {
        if (pgIdentity.confirmCompletedChain()) MessageLog.i(TAG, "[RECREATION_DATE] Confirmed P&G completion from the game label.")
    }

    override fun onRecreationDateStarted(outingsStarted: Int) {
        pgIdentity.onRecreationDateStarted(outingsStarted, careerLaunched = game.careerLaunched)
        val total = observedPgTotalOutings()
        val completed = observedPgDatesCompleted()
        if (total == GrandmastersMechanics.PG_DATES.size && completed == GrandmastersMechanics.PG_DATES.size) {
            recreationChainComplete = true
        }
    }

    override fun grandmastersPolicyContext(
        currentStats: Map<StatName, Int>,
        statTargets: Map<StatName, Int>,
    ): GrandmastersPolicyContext {
        val day = if (date.dayObserved) date.day else -1
        val tabletBonus =
            if (currentStats.isNotEmpty() && statTargets.isNotEmpty()) {
                GrandmastersPolicy.computeTabletTargetStatBonus(lastObservedSlots, trackedShardStats, currentStats, statTargets)
            } else {
                0
            }
        return GrandmastersPolicyContext(
            turn = day,
            rawSlots = lastObservedSlots,
            slotsObserved = lastSlotsObserved,
            wisdomReady = lastWisdomReady,
            activeWisdomColor = wisdomState.activeWisdomColor,
            goddessLevels = trackedGoddessLevels?.toMap(),
            energy = trainee.energy,
            mood = trainee.mood,
            hasNegativeStatus = trainee.currentNegativeStatuses.isNotEmpty(),
            pgDatesUnlocked = observedPgDatesUnlocked(),
            pgDatesCompleted = observedPgDatesCompleted(),
            pgTotalOutings = observedPgTotalOutings(),
            purePassionActive = passion.read(turnAdvanceEpoch).takeUnless { pgIdentity.pgDateChainIncompatible },
            enableDatingSchedule = enableDatingSchedule,
            purePassionTurn = purePassionTurn,
            mandatoryRaceTurns = mandatoryRaceTurnsForTrainee(),
            nonTrainingFragments = mainOffers.takeIf { lastSlotReadEpoch == turnAdvanceEpoch && !absorbedSinceLastSlotRead },
            // Keep safe Infirmary fallback until per-goddess partner-row selection is implemented and verified.
            godolphinDateAvailable = false,
            consecutiveWisdomHoldTurns = wisdomState.consecutiveWisdomHoldTurns,
            tabletTargetStatBonus = tabletBonus,
            pgChaseEnabled = pgIdentity.pgChaseEnabled(),
        )
    }

    override fun chooseGrandmastersAncestorsEventOption(): GrandmastersEventChoiceResult? {
        val ctx = grandmastersPolicyContext()
        val (pendingShards, pendingKnown) =
            resolvePendingTrainingShardsForEvent(
                slotsObserved = lastSlotsObserved,
                lastSlotReadEpoch = lastSlotReadEpoch,
                lastExecutedTrainingEpoch = lastExecutedTrainingEpoch,
                currentEpoch = turnAdvanceEpoch,
                lastExecutedOffer = lastExecutedTrainingOffer,
                wisdomBlocking = ctx.wisdomBlocking,
            )
        return chooseGrandmastersAncestorsEventOptionForContext(
            ctx = ctx,
            pendingTrainingShards = pendingShards,
            pendingTrainingShardsKnown = pendingKnown,
        )
    }

    override fun onTrainingExecuted(selected: StatName, option: Training.TrainingOption?) {
        val currentDate: com.steve1316.uma_android_automation.types.GameDate? = date
        val ws: GrandmastersWisdomLifecycleState? = wisdomState
        val observedSlots: List<GoddessColor?>? = lastObservedSlots
        val shardStats: MutableList<FragmentStat?>? = trackedShardStats
        val day = if (currentDate != null && currentDate.dayObserved) currentDate.day else -1
        lastExecutedTrainingDay = day
        lastExecutedTrainingEpoch = turnAdvanceEpoch
        val fragment = option?.gmFragment ?: turnTrainingFragments?.get(selected)
        lastExecutedTrainingOffer = fragment
        if (fragment != null &&
            !lastWisdomReady &&
            ws?.activeWisdomColor == null &&
            lastSlotsObserved &&
            observedSlots != null &&
            shardStats != null &&
            !GrandmastersKnowledgeTree.hasUnreadableGap(observedSlots)
        ) {
            val filledBefore = observedSlots.count { it != null }
            val shardsToAdd = if (fragment.isDouble) 2 else 1
            for (k in 0 until shardsToAdd) {
                val idx = filledBefore + k
                if (idx < shardStats.size) {
                    shardStats[idx] = fragment.stat
                }
            }
        }
        if (carriedFragmentSlotsObserved && !wisdomReadyHeldThisTurn) {
            carriedFragmentSlots = projectSlotsAfterTraining(carriedFragmentSlots, fragment)
            carriedFragmentSlotStates = carriedFragmentSlots.map { FragmentSlotState.fromGoddessColorOrEmpty(it) }
        }
        clearAbsorbedWisdomHold()
        turnTrainingFragments = null
    }

    override fun shouldForcePreSummerPrep(): Boolean = false

    override fun shouldRecoverMood(sourceBitmap: Bitmap): Boolean =
        GrandmastersPolicy.shouldRecoverMoodInGrandmasters(
            mood = trainee.mood,
            moodFloor = moodFloor,
            firstTrainingCheck = training.firstTrainingCheck,
            recreationAttemptFailedThisTurn = recreationAttemptFailedThisTurn,
            recreationChainComplete = recreationChainComplete,
            recreationDateCompleted = recreationDateCompleted,
            canUsePgDatingRules = pgIdentity.canUsePgDatingRules(),
            energy = trainee.energy,
            isSummerRestAndRec = { ButtonRestAndRecreation.check(game.imageUtils, sourceBitmap = sourceBitmap) },
            hasRecreationDateIcon = { IconRecreationDate.check(game.imageUtils, sourceBitmap = sourceBitmap) },
            shouldAttemptDate = { shouldAttemptDateDuringMoodRecovery(sourceBitmap, moodFloor) },
        )

    /** Read the outer popup only. Never enter the partner picker or start an outing for a sync. */
    private fun readResumedPgProgress(): Pair<Int, Int>? {
        if (recreationButtonsForScenario(game.scenario).none { it.click(game.imageUtils) }) return null
        game.wait(1.0)
        try {
            return game.imageUtils.countEventProgressChevrons(game.imageUtils.getSourceBitmap())
        } finally {
            ButtonCancel.click(game.imageUtils, tries = 3)
            game.wait(game.dialogWaitDelay)
            if (!checkMainScreen()) {
                recreationAttemptFailedThisTurn = true
                MessageLog.w(TAG, "[GRANDMASTERS] Main not confirmed after Recreation progress check.")
            }
        }
    }

    override fun shouldDoRecreationToday(sourceBitmap: Bitmap?): Boolean {
        if (!recreationChainComplete && !recreationDateCompleted && !recreationAttemptFailedThisTurn) {
            pgIdentity.reconcileResumedDates(
                careerLaunched = game.careerLaunched,
                turn = if (date.dayObserved) date.day else 0,
                raceDay = cachedMandatoryRaceDay || cachedScheduledRaceDay || racing.enableForceRacing,
                dateAvailableOnMain = {
                    val frame = sourceBitmap ?: game.imageUtils.getSourceBitmap()
                    checkMainScreen(frame) && !IconRaceDayRibbon.check(game.imageUtils, sourceBitmap = frame) &&
                        !ButtonRestAndRecreation.check(game.imageUtils, sourceBitmap = frame) &&
                        IconRecreationDate.check(game.imageUtils, sourceBitmap = frame)
                },
                readProgress = ::readResumedPgProgress,
            )?.let { completed ->
                recreationOutingsStarted = completed
                recreationTotalOutingsKnown = observedPgTotalOutings()
                recreationChainComplete = completed == recreationTotalOutingsKnown
                MessageLog.i(TAG, "[GRANDMASTERS] Resumed P&G progress: $completed/$recreationTotalOutingsKnown.")
            }
        }
        if (recreationChainComplete || recreationDateCompleted || recreationAttemptFailedThisTurn) return false
        if (super.shouldDoRecreationToday(sourceBitmap)) return true
        if (!pgIdentity.canUsePgDatingRules()) return false
        if (
            !shouldAllowGrandmastersUrgentPgDate(
                isScheduleActive = isScheduleActive(),
                enableDatingSchedule = enableDatingSchedule,
                allowFinalOutingNow = allowFinalOutingNow(),
                pgDatesCompleted = observedPgDatesCompleted(),
                pgTotalOutings = observedPgTotalOutings(),
                cachedScheduledRaceDay = cachedScheduledRaceDay,
                enableForceRacing = racing.enableForceRacing,
                hasNegativeStatus = trainee.currentNegativeStatuses.isNotEmpty(),
                pgDateChainIncompatible = pgIdentity.pgDateChainIncompatible,
            )
        ) {
            return false
        }
        if (!date.dayObserved || date.day <= 0 || date.day in GrandmastersMechanics.SUMMER_CAMP_TURNS) return false
        if (!date.bIsPreDebut && !trainee.bHasCompletedMaidenRace) return false
        if (racing.hasFanRequirement || racing.hasTrophyRequirement || racing.hasInsufficientGoalRacePtsRequirement) return false

        val completed = observedPgDatesCompleted()
        val total = observedPgTotalOutings()
        val mandatoryRaceTurns = mandatoryRaceTurnsForTrainee()
        val pacing =
            GrandmastersPolicy.evaluatePgDatePacing(
                turn = date.day,
                pgDatesCompleted = completed,
                pgTotalOutings = total,
                enableDatingSchedule = enableDatingSchedule,
                purePassionTurn = purePassionTurn,
                mandatoryRaceTurns = mandatoryRaceTurns,
            )
        if (pacing != PgDatePacingStatus.URGENT_DEADLINE) return false
        if (
            !GrandmastersPolicy.shouldForceUrgentPgDatePreTraining(
                pacing = pacing,
                turn = date.day,
                pgDatesCompleted = completed,
                pgTotalOutings = total,
                energy = trainee.energy,
                mood = trainee.mood,
                mandatoryRaceTurns = mandatoryRaceTurns,
            )
        ) {
            MessageLog.i(
                TAG,
                "[GRANDMASTERS] [DATE_PACING] Deferring urgent P&G date on turn ${date.day} " +
                    "(completed=$completed/$total, energy=${trainee.energy}, mood=${trainee.mood}).",
            )
            return false
        }

        val bitmap = sourceBitmap ?: game.imageUtils.getSourceBitmap()
        if (cachedMandatoryRaceDay || IconRaceDayRibbon.check(game.imageUtils, sourceBitmap = bitmap)) return false
        if (!IconRecreationDate.check(game.imageUtils, sourceBitmap = bitmap)) return false
        pgIdentity.onRecreationDateIconSeen()
        MessageLog.i(
            TAG,
            "[GRANDMASTERS] [DATE_PACING] Triggering P&G date on turn ${date.day} " +
                "(completed=${observedPgDatesCompleted()}/${observedPgTotalOutings()}, status=$pacing).",
        )
        return true
    }

    override fun shouldAttemptDateDuringEnergyRecovery(bitmap: Bitmap): Boolean {
        pgIdentity.onRecreationDateIconSeen()
        if (!pgIdentity.canUsePgDatingRules()) {
            return super.shouldAttemptDateDuringEnergyRecovery(bitmap)
        }
        val ctx = grandmastersPolicyContext()
        val ranked =
            GrandmastersPolicy.rankNonTrainingActions(
                ctx = ctx,
                available = setOf(GrandmastersNonTrainingAction.PG_DATE, GrandmastersNonTrainingAction.REST),
                moodFloor = moodFloor,
            )
        val top = ranked.firstOrNull()
        val allowDate = top?.action == GrandmastersNonTrainingAction.PG_DATE
        MessageLog.i(
            TAG,
            "[GRANDMASTERS] [NON_TRAINING] Energy recovery ranking: ${ranked.joinToString(" > ") { it.reason }} -> useDate=$allowDate.",
        )
        return allowDate
    }

    override fun shouldAttemptDateDuringMoodRecovery(bitmap: Bitmap, targetMood: Mood): Boolean {
        pgIdentity.onRecreationDateIconSeen()
        if (!pgIdentity.canUsePgDatingRules()) {
            return super.shouldAttemptDateDuringMoodRecovery(bitmap, targetMood)
        }
        val ctx = grandmastersPolicyContext()
        val ranked =
            GrandmastersPolicy.rankNonTrainingActions(
                ctx = ctx,
                available = setOf(GrandmastersNonTrainingAction.PG_DATE, GrandmastersNonTrainingAction.NON_DATE_REC),
                moodFloor = targetMood,
            )
        val top = ranked.firstOrNull()
        val allowDate = top?.action == GrandmastersNonTrainingAction.PG_DATE
        MessageLog.i(
            TAG,
            "[GRANDMASTERS] [NON_TRAINING] Mood recovery ranking (target=$targetMood): ${ranked.joinToString(" > ") { it.reason }} -> useDate=$allowDate.",
        )
        return allowDate
    }

    override fun maybeAbsorbDeferredGrandmastersWisdom(boardSummary: GrandmastersBoardSummary): DeferredGrandmastersWisdomOutcome {
        val color = wisdomState.deferredWisdomColor ?: return DeferredGrandmastersWisdomOutcome.NOT_APPLICABLE
        val day = if (date.dayObserved) date.day else -1
        if (!lastWisdomReady || wisdomState.isSameTurnHeldOrAttempted(turnAdvanceEpoch, day)) {
            wisdomState.clearDeferred()
            return DeferredGrandmastersWisdomOutcome.NOT_APPLICABLE
        }
        val currentStats = trainee.stats.asMap()
        val statTargets = trainee.getStatTargetsByDistance()
        val tabletBonus = GrandmastersPolicy.computeTabletTargetStatBonus(lastObservedSlots, trackedShardStats, currentStats, statTargets)
        val verdict =
            GrandmastersPolicy.decideWisdomAbsorb(
                GrandmastersWisdomDecisionInput(
                    readyColor = color,
                    slotsFilled = wisdomState.deferredWisdomSlotsFilled.coerceIn(0, GrandmastersKnowledgeTree.MAX_SHARD_SLOTS),
                    day = day,
                    energyPercent = trainee.energy,
                    isRaceDayMain = false,
                    isRestingOrInfirmaryTurn = boardSummary.eligibleCount == 0 && day != 77,
                    isGmFinaleRaceDay = false,
                    goddessLevels = trackedGoddessLevels?.toMap(),
                    pgDatesUnlocked = observedPgDatesUnlocked() == true,
                    turnsUntilMandatoryRace = turnsUntilNextMandatoryRace(day),
                    consecutiveHoldTurns = wisdomState.consecutiveWisdomHoldTurns,
                    tabletTargetStatBonus = tabletBonus,
                    boardSummary = boardSummary,
                ),
            )
        MessageLog.i(TAG, verdict.logLine)
        if (verdict.decision == GrandmastersAbsorbDecision.HOLD) {
            wisdomState.latchHeldOrFailed(turnAdvanceEpoch, day, countHold = true)
            wisdomState.clearDeferred()
            return DeferredGrandmastersWisdomOutcome.HELD_ON_TRAINING
        }

        wisdomState.clearDeferred()
        ButtonBack.click(game.imageUtils)
        game.wait(1.0)
        if (!checkMainScreen()) {
            ButtonBack.click(game.imageUtils)
            game.wait(1.0)
        }
        if (!checkMainScreen()) {
            MessageLog.w(TAG, "[GRANDMASTERS] [ABSORB] Could not confirm Main screen after backing out of Training for deferred $color Wisdom.")
            wisdomState.latchHeldOrFailed(turnAdvanceEpoch, day, countHold = false)
            return DeferredGrandmastersWisdomOutcome.BACKED_OUT_TO_MAIN_FAILED
        }
        val mainBmp = game.imageUtils.getSourceBitmap()
        tapMapped(GrandmastersGeometry.TREE_BUTTON_NORMAL_X, GrandmastersGeometry.TREE_BUTTON_NORMAL_Y, ScreenBand.BOTTOM, mainBmp.width, mainBmp.height)
        game.wait(1.2, skipWaitingForLoading = true)
        pendingAbsorbOnAccept = { confirmedColor -> recordAbsorbedWisdom(confirmedColor ?: color, day) }
        return if (absorbFromOpenInsightTree()) {
            DeferredGrandmastersWisdomOutcome.ABSORBED_ON_MAIN
        } else {
            wisdomState.latchHeldOrFailed(turnAdvanceEpoch, day, countHold = false)
            DeferredGrandmastersWisdomOutcome.BACKED_OUT_TO_MAIN_FAILED
        }
    }

    override fun scenarioStateSnapshot(): ScenarioState =
        GrandmastersState.snapshot(
            fragmentSlots = lastObservedSlots,
            slotsObserved = lastSlotsObserved,
            wisdomReady = lastWisdomReady,
            activeWisdomColor = wisdomState.activeWisdomColor,
            goddessLevels = trackedGoddessLevels,
            pgDatesCompleted = observedPgDatesCompleted(),
        )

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
        if (debutPayout == null && game.careerLaunched && date.day == 13 && date.lastUpdateSucceeded && date.lastUpdateDayExact &&
            !bNeedToCheckFans && trainee.bHasCompletedMaidenRace && trainee.fans > 1
        ) debutPayout = trainee.fans - 1
        inSpecialRace = false
        setPendingSpecialRace(false)
        specialRaceEntryGuard.recordSuccess()
        specialRaceRunAbortGuard.reset()
        val bitmap = game.imageUtils.getSourceBitmap()
        val sampler = SparkPixelSampler { x, y -> bitmap.getPixel(x, y) }
        val day = if (date.dayObserved) date.day else -1
        wisdomState.maybeClearActiveWisdom(turnAdvanceEpoch, day)
        if (!pgIdentity.pgDatesUnlockedObserved && !recreationDateCompleted && IconRecreationDate.check(game.imageUtils, sourceBitmap = bitmap)) {
            pgIdentity.onRecreationDateIconSeen()
        }
        val slotStates = readGrandmastersFragmentSlotStates(sampler, bitmap.width, bitmap.height)
        val treeLayout = grandmastersWisdomReadyLayoutOnMain(sampler, bitmap.width, bitmap.height)
        val wisdomReady = treeLayout != null
        applyMainScreenFragmentObservation(slotStates, wisdomReadyPillPresent = wisdomReady)
        val slots = readGrandmastersFragmentSlots(sampler, bitmap.width, bitmap.height)
        mainOffers = readGrandmastersMainOffers(sampler, bitmap.width, bitmap.height)
        val slotUpdate =
            evaluateSidebarSlotRead(
                width = bitmap.width,
                height = bitmap.height,
                rawSlots = slots,
                wisdomReady = wisdomReady,
                prevObserved = lastSlotsObserved,
                prevObservedSlots = lastObservedSlots,
                sameTurn = lastSlotReadEpoch == turnAdvanceEpoch,
                absorbedSince = absorbedSinceLastSlotRead,
            )
        lastObservedSlots = slotUpdate.observedSlots
        lastSlotsObserved = slotUpdate.slotsObserved
        lastWisdomReady = wisdomReady
        if (slotUpdate.slotsObserved) {
            lastSlotReadEpoch = turnAdvanceEpoch
            absorbedSinceLastSlotRead = false
        }
        if (slotUpdate.shouldUpdateTrackedStats) {
            if (GrandmastersKnowledgeTree.hasUnreadableGap(lastObservedSlots)) {
                trackedShardStats.fill(null)
            } else {
                for (i in trackedShardStats.indices) {
                    if (lastObservedSlots[i] == null) trackedShardStats[i] = null
                }
            }
        }
        if (treeLayout == null) {
            val filledCount = lastObservedSlots.count { it != null }
            wisdomState.onNotWisdomReady(slotsObserved = lastSlotsObserved, filledCount = filledCount)
            return
        }
        wisdomReadyHeldThisTurn = true
        val (treeTapX, treeTapY) = mainTreeTapPoint(treeLayout)
        // If a prior turn deferred Blue/Yellow and chose a non-training action (Rest/Date/Rec/Race), count that hold once.
        wisdomState.flushPriorDeferredHoldIfTurnChanged(turnAdvanceEpoch, day)
        if (wisdomState.isSameTurnHeldOrAttempted(turnAdvanceEpoch, day)) return

        val isRaceDay = cachedMandatoryRaceDay || cachedScheduledRaceDay
        val isFinaleRaceDay = date.bIsFinaleSeason && isRaceDay
        var peekedBmp: Bitmap? = null
        var peekedSampler: SparkPixelSampler? = null
        val cachedPeek = wisdomState.cachedPeekColorFor(turnAdvanceEpoch, slots)
        val outcome =
            resolveAndDecideGrandmastersWisdom(
                slots = slots,
                peekWhenUnreadable = true,
                cachedPeekColor = cachedPeek,
                decide = { readyColor, slotsFilled ->
                    if (wisdomState.shouldDeferBlueYellow(readyColor, day, isRaceDay, isFinaleRaceDay)) {
                        GrandmastersAbsorbVerdict(
                            decision = GrandmastersAbsorbDecision.HOLD,
                            rule = DEFER_BLUE_YELLOW_TO_TRAINING_RULE,
                            logLine =
                                "[GRANDMASTERS] [ABSORB] Deferring ${readyColor!!.name}(${readyColor.displayName}) Wisdom " +
                                    "decision to Training board analysis (slots=$slotsFilled/8 day=$day " +
                                    "energy=${trainee.energy}% holds=${wisdomState.consecutiveWisdomHoldTurns}).",
                        )
                    } else {
                        GrandmastersPolicy.decideWisdomAbsorb(
                            GrandmastersWisdomDecisionInput(
                                readyColor = readyColor,
                                slotsFilled = slotsFilled,
                                day = day,
                                energyPercent = trainee.energy,
                                isRaceDayMain = isRaceDay,
                                isGmFinaleRaceDay = isFinaleRaceDay,
                                goddessLevels = trackedGoddessLevels?.toMap(),
                                pgDatesUnlocked = observedPgDatesUnlocked() == true,
                                turnsUntilMandatoryRace = turnsUntilNextMandatoryRace(day),
                                consecutiveHoldTurns = wisdomState.consecutiveWisdomHoldTurns,
                            ),
                        )
                    }
                },
                openInsightTree = {
                    tapMapped(treeTapX, treeTapY, ScreenBand.BOTTOM, bitmap.width, bitmap.height)
                    game.wait(1.2, skipWaitingForLoading = true)
                },
                readOpenTreeColor = {
                    val treeBmp = game.imageUtils.getSourceBitmap()
                    val treeSampler = SparkPixelSampler { x, y -> treeBmp.getPixel(x, y) }
                    peekedBmp = treeBmp
                    peekedSampler = treeSampler
                    readGrandmastersInsightTreeWisdomColor(treeSampler, treeBmp.width, treeBmp.height)
                },
                closeOpenTreeIfPresent = {
                    val closeBmp = peekedBmp ?: game.imageUtils.getSourceBitmap()
                    val closeSampler = peekedSampler ?: SparkPixelSampler { x, y -> closeBmp.getPixel(x, y) }
                    closeInsightTreeIfOpen(closeSampler, closeBmp.width, closeBmp.height) {
                        closeInsightTree(closeBmp.width, closeBmp.height)
                    }
                },
            )
        if (outcome.treeOpenedForPeek && outcome.resolvedColor != null) {
            wisdomState.cachePeekColor(turnAdvanceEpoch, slots, outcome.resolvedColor)
        }
        if (outcome.mode == WisdomResolutionMode.PEEKED_COIN_FLIP_TIE) {
            MessageLog.i(
                TAG,
                "[GRANDMASTERS] [ABSORB] 50/50 Knowledge Tree tie (${outcome.resolution.tiedColors.joinToString("/") { it.name }}); " +
                    "peeked Insight Tree -> ${outcome.resolvedColor?.name ?: "UNKNOWN"}.",
            )
        }
        MessageLog.i(TAG, outcome.verdict.logLine)
        if (outcome.verdict.rule == DEFER_BLUE_YELLOW_TO_TRAINING_RULE) {
            wisdomState.recordDeferred(
                color = outcome.resolvedColor,
                epoch = turnAdvanceEpoch,
                day = day,
                slotsFilled = if (outcome.resolution.isComplete) outcome.resolution.filledCount else GrandmastersKnowledgeTree.MAX_SHARD_SLOTS,
            )
        } else if (outcome.verdict.decision == GrandmastersAbsorbDecision.ABSORB) {
            if (!outcome.treeOpenedForPeek) {
                tapMapped(treeTapX, treeTapY, ScreenBand.BOTTOM, bitmap.width, bitmap.height)
                game.wait(1.2, skipWaitingForLoading = true)
            }
            pendingAbsorbOnAccept = { confirmedColor -> recordAbsorbedWisdom(confirmedColor ?: outcome.resolvedColor, day) }
            if (absorbFromOpenInsightTree()) {
                // Darley's Wisdom restores energy and mood; refresh before decideNextAction() picks Rest vs Train.
                trainee.updateEnergy(game.imageUtils)
                trainee.updateMood(game.imageUtils)
            } else {
                wisdomState.latchHeldOrFailed(turnAdvanceEpoch, day, countHold = false)
            }
        } else {
            wisdomState.latchHeldOrFailed(turnAdvanceEpoch, day, countHold = outcome.resolvedColor != null)
        }
    }

    private fun recordAbsorbedWisdom(color: GoddessColor?, day: Int) {
        lastObservedSlots = List(GrandmastersKnowledgeTree.MAX_SHARD_SLOTS) { null }
        trackedShardStats.fill(null)
        absorbedSinceLastSlotRead = true
        lastWisdomReady = false
        wisdomState.recordAbsorbed(color, turnAdvanceEpoch, day)
        if (color != null) {
            trackedGoddessLevels?.let { levels ->
                val cur = levels[color] ?: 0
                levels[color] = (cur + 1).coerceAtMost(GrandmastersMechanics.MAX_INSIGHT_LEVEL)
            }
        }
        onWisdomAbsorbed()
    }

    override fun handleRaceEvents(isScheduledRace: Boolean): Boolean {
        inSpecialRace = false
        setPendingSpecialRace(false)
        specialRaceRunAbortGuard.reset()
        maybeAbsorbWisdomOnRaceDay()
        if (wisdomDialogStillOpen()) return false
        val didRace = super.handleRaceEvents(isScheduledRace)
        if (didRace) clearAbsorbedWisdomHold()
        return didRace
    }

    private fun wisdomDialogStillOpen(): Boolean {
        val bmp = game.imageUtils.getSourceBitmap()
        val pixels = SparkPixelSampler { x, y -> bmp.getPixel(x, y) }
        return grandmastersInsightTreePresent(pixels, bmp.width, bmp.height) ||
            grandmastersAbsorbConfirmPresent(pixels, bmp.width, bmp.height) ||
            grandmastersWisdomAcquiredDialogPresent(pixels, bmp.width, bmp.height)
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
        // A forced race can skip the normal main-screen date update. updateDate's
        // Boolean means changed, not successful, so inspect the observation itself.
        updateDate(isOnMainScreen = false)
        if (!date.lastUpdateSucceeded || !date.dayObserved || !date.lastUpdateDayExact) {
            MessageLog.w(TAG, "[GRANDMASTERS] [ABSORB] Race opportunity unknown: no fresh exact date.")
            return
        }
        val day = date.day
        wisdomState.maybeClearActiveWisdom(turnAdvanceEpoch, day)
        if (wisdomState.activeWisdomColor != null || lastAcceptEpoch == turnAdvanceEpoch) return
        val bitmap = game.imageUtils.getSourceBitmap()
        val sampler = SparkPixelSampler { x, y -> bitmap.getPixel(x, y) }
        if (!grandmastersWisdomReadyOnRaceDay(sampler, bitmap.width, bitmap.height)) {
            MessageLog.i(TAG, "[GRANDMASTERS] [ABSORB] day=$day race: no ready badge observed.")
            return
        }
        wisdomReadyHeldThisTurn = true
        val slots = readGrandmastersFragmentSlots(sampler, bitmap.width, bitmap.height)
        var peekedBmp: Bitmap? = null
        var peekedSampler: SparkPixelSampler? = null
        // On GM Finale race day (hidden left Fragments panel) or a 50/50 Knowledge Tree tie,
        // peek at the Insight Tree to read the actual ready goddess before deciding absorb vs. hold.
        val outcome =
            resolveAndDecideGrandmastersWisdom(
                slots = slots,
                peekWhenUnreadable = true,
                decide = { readyColor, slotsFilled ->
                    GrandmastersPolicy.decideWisdomAbsorb(
                        GrandmastersWisdomDecisionInput(
                            readyColor = readyColor,
                            slotsFilled = slotsFilled,
                            day = day,
                            energyPercent = trainee.energy,
                            isRaceDayMain = true,
                            isGmFinaleRaceDay = date.bIsFinaleSeason,
                            goddessLevels = trackedGoddessLevels?.toMap(),
                            pgDatesUnlocked = observedPgDatesUnlocked() == true,
                            turnsUntilMandatoryRace = turnsUntilNextMandatoryRace(day),
                            consecutiveHoldTurns = wisdomState.consecutiveWisdomHoldTurns,
                        ),
                    )
                },
                openInsightTree = {
                    tapMapped(GrandmastersGeometry.TREE_BUTTON_RACEDAY_X, GrandmastersGeometry.TREE_BUTTON_RACEDAY_Y, ScreenBand.BOTTOM, bitmap.width, bitmap.height)
                    game.wait(1.2, skipWaitingForLoading = true)
                },
                readOpenTreeColor = {
                    val treeBmp = game.imageUtils.getSourceBitmap()
                    val treeSampler = SparkPixelSampler { x, y -> treeBmp.getPixel(x, y) }
                    peekedBmp = treeBmp
                    peekedSampler = treeSampler
                    readGrandmastersInsightTreeWisdomColor(treeSampler, treeBmp.width, treeBmp.height)
                },
                closeOpenTreeIfPresent = {
                    val closeBmp = peekedBmp ?: game.imageUtils.getSourceBitmap()
                    val closeSampler = peekedSampler ?: SparkPixelSampler { x, y -> closeBmp.getPixel(x, y) }
                    closeInsightTreeIfOpen(closeSampler, closeBmp.width, closeBmp.height) {
                        closeInsightTree(closeBmp.width, closeBmp.height)
                    }
                },
            )
        if (outcome.mode == WisdomResolutionMode.PEEKED_COIN_FLIP_TIE) {
            MessageLog.i(
                TAG,
                "[GRANDMASTERS] [ABSORB] Race-day 50/50 Knowledge Tree tie (${outcome.resolution.tiedColors.joinToString("/") { it.name }}); " +
                    "peeked Insight Tree -> ${outcome.resolvedColor?.name ?: "UNKNOWN"}.",
            )
        }
        MessageLog.i(TAG, outcome.verdict.logLine)
        if (outcome.verdict.decision == GrandmastersAbsorbDecision.ABSORB) {
            pendingAbsorbOnAccept = { confirmedColor -> recordAbsorbedWisdom(confirmedColor ?: outcome.resolvedColor, day) }
            if (outcome.treeOpenedForPeek) {
                absorbFromOpenInsightTree()
            } else {
                tapMapped(GrandmastersGeometry.TREE_BUTTON_RACEDAY_X, GrandmastersGeometry.TREE_BUTTON_RACEDAY_Y, ScreenBand.BOTTOM, bitmap.width, bitmap.height)
                game.wait(1.2, skipWaitingForLoading = true)
                absorbFromOpenInsightTree()
            }
        }
    }

    private fun absorbFromOpenInsightTree(): Boolean {
        lastConfirmedTreeColor = null
        try {
            if (lastAcceptEpoch == turnAdvanceEpoch) {
                val b = game.imageUtils.getSourceBitmap()
                closeInsightTreeIfOpen(SparkPixelSampler { x, y -> b.getPixel(x, y) }, b.width, b.height) {
                    closeInsightTree(b.width, b.height)
                }
                return false
            }
            var treeSeen = false
            for (attempt in 1..3) {
                val bmp = game.imageUtils.getSourceBitmap()
                val sampler = SparkPixelSampler { x, y -> bmp.getPixel(x, y) }
                if (grandmastersInsightTreePresent(sampler, bmp.width, bmp.height)) {
                    treeSeen = true
                    lastConfirmedTreeColor = readGrandmastersInsightTreeWisdomColor(sampler, bmp.width, bmp.height)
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

            // Reserve this attempt before tapping. A dialog click is not proof of consumption.
            for (attempt in 1..3) {
                val bmp = game.imageUtils.getSourceBitmap()
                val sampler = SparkPixelSampler { x, y -> bmp.getPixel(x, y) }
                if (grandmastersAbsorbConfirmPresent(sampler, bmp.width, bmp.height)) {
                    lastAcceptEpoch = turnAdvanceEpoch
                    tapMapped(GrandmastersGeometry.ABSORB_CONFIRM_ACCEPT_X, GrandmastersGeometry.ABSORB_CONFIRM_BUTTON_Y, ScreenBand.DIALOG, bmp.width, bmp.height)
                    var consumed = false
                    var closeOutcome = PostAbsorbTreeCloseOutcome.TIMED_OUT
                    val result = finalizeWisdomAbsorbAfterAccept(
                        consumptionObserved = { consumed },
                        onAcceptConfirmed = {
                            val cb = pendingAbsorbOnAccept
                            pendingAbsorbOnAccept = null
                            if (cb != null) {
                                cb.invoke(lastConfirmedTreeColor)
                            } else {
                                onWisdomAbsorbed()
                            }
                        },
                        closeAfterAbsorb = {
                            closeOutcome =
                                closeInsightTreeAfterAbsorb(
                                    initialWait = { game.wait(1.5, skipWaitingForLoading = true) },
                                    pollWait = { game.wait(0.8, skipWaitingForLoading = true) },
                                    isInsightTreeOpen = {
                                        val pollBmp = game.imageUtils.getSourceBitmap()
                                        val pollSampler = SparkPixelSampler { x, y -> pollBmp.getPixel(x, y) }
                                        val open = grandmastersInsightTreePresent(pollSampler, pollBmp.width, pollBmp.height)
                                        if (open && lastConfirmedTreeColor != null &&
                                            grandmastersAbsorbDisabled(pollSampler, pollBmp.width, pollBmp.height) &&
                                            readGrandmastersInsightTreeWisdomColor(pollSampler, pollBmp.width, pollBmp.height) == lastConfirmedTreeColor
                                        ) consumed = true
                                        open
                                    },
                                    isMainOrRaceDayVisible = {
                                        val frameBmp = game.imageUtils.getSourceBitmap()
                                        val main = checkMainScreen(frameBmp)
                                        val frame =
                                            evaluatePostAbsorbMainOrRaceDayFrame(
                                                main = main,
                                                raceDay = !main && checkMandatoryRacePrepScreen(frameBmp),
                                                sampler = SparkPixelSampler { x, y -> frameBmp.getPixel(x, y) },
                                                width = frameBmp.width,
                                                height = frameBmp.height,
                                            )
                                        if (frame.consumed) consumed = true
                                        frame.visible
                                    },
                                    tapCloseTree = {
                                        val closeBmp = game.imageUtils.getSourceBitmap()
                                        closeInsightTree(closeBmp.width, closeBmp.height)
                                    },
                                )
                            closeOutcome = settleAfterInsightTreeClose(
                                outcome = closeOutcome,
                                waitForFrame = { game.wait(0.2, skipWaitingForLoading = true) },
                                isReady = {
                                    val frame = game.imageUtils.getSourceBitmap()
                                    checkMainScreen(frame) || checkMandatoryRacePrepScreen(frame)
                                },
                            )
                            closeOutcome
                        },
                    )
                    if (result == PostAcceptAbsorbResult.NOT_ABSORBED) {
                        MessageLog.w(TAG, "[GRANDMASTERS] [ABSORB] Accept sent, consumption unverified; not crediting or repeating.")
                        return false
                    }
                    MessageLog.i(TAG, "[GRANDMASTERS] [ABSORB] Observed learnable → inactive button for $lastConfirmedTreeColor.")
                    when (closeOutcome) {
                        PostAbsorbTreeCloseOutcome.CLOSED_REOPENED_TREE ->
                            MessageLog.i(TAG, "[GRANDMASTERS] [ABSORB] Closed reopened Active Insight Tree.")
                        PostAbsorbTreeCloseOutcome.DID_NOT_REOPEN ->
                            MessageLog.i(TAG, "[GRANDMASTERS] [ABSORB] Insight Tree did not reopen; main screen already visible.")
                        PostAbsorbTreeCloseOutcome.TIMED_OUT -> {
                            MessageLog.w(TAG, "[GRANDMASTERS] [ABSORB] Post-absorb Insight Tree close timed out; skipping energy/mood refresh.")
                            return false
                        }
                    }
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
        } finally {
            pendingAbsorbOnAccept = null
        }
    }

    /**
     * Clears ready-wisdom tracking after a successful absorption. The game keeps all 8 Insight
     * Tree slots filled until the absorb turn ends, so [carriedFragmentSlots] stays intact for the
     * rest of this turn's training scan and Progenitors event checks.
     */
    internal fun onWisdomAbsorbed() {
        lastWisdomHeldDay = -1
        wisdomState?.clearHold()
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
        onTrainingExecuted(statName, null)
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
        if (!inSpecialRace) maybeAbsorbWisdomOnRaceDay()
        if (wisdomDialogStillOpen()) return false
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

        /** Internal rule token when Blue/Yellow Wisdom defers from main-screen entry to live Training board analysis. */
        private const val DEFER_BLUE_YELLOW_TO_TRAINING_RULE = "blue_yellow_defer_to_training_board"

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

internal enum class WisdomResolutionMode {
    /** Sidebar slots deterministically fixed the ready Wisdom color without opening the Insight Tree. */
    DETERMINISTIC_SIDEBAR,

    /** Sidebar slots were an exact 50/50 coin-flip tie; peeked at the open Insight Tree. */
    PEEKED_COIN_FLIP_TIE,

    /** Sidebar slots were incomplete/hidden (e.g., GM Finale race day); peeked at the open Insight Tree. */
    PEEKED_UNREADABLE_SIDEBAR,

    /** Sidebar slots were incomplete/unreadable on a path that does not peek; held safely. */
    UNREADABLE_SIDEBAR_NO_PEEK,
}

internal data class WisdomPeekAndDecideResult(
    val mode: WisdomResolutionMode,
    val resolution: GrandmastersTreeResolution,
    val resolvedColor: GoddessColor?,
    val verdict: GrandmastersAbsorbVerdict,
    val treeOpenedForPeek: Boolean,
    val closedTreeOnHold: Boolean,
)

/**
 * Resolves the ready Divine Wisdom color using Layer 1 [GrandmastersKnowledgeTree.resolve].
 *
 * Unlike left-biased prediction, an exact 50/50 [GrandmastersResolutionOutcome.COIN_FLIP_TIE]
 * opens the Insight Tree to read the real ready goddess before running [decide], and closes the
 * modal cleanly via [closeOpenTreeIfPresent] if the verdict is [GrandmastersAbsorbDecision.HOLD].
 */
internal fun resolveAndDecideGrandmastersWisdom(
    slots: List<GoddessColor?>,
    peekWhenUnreadable: Boolean,
    decide: (readyColor: GoddessColor?, slotsFilled: Int) -> GrandmastersAbsorbVerdict,
    openInsightTree: () -> Unit,
    readOpenTreeColor: () -> GoddessColor?,
    closeOpenTreeIfPresent: () -> Boolean,
    cachedPeekColor: GoddessColor? = null,
): WisdomPeekAndDecideResult {
    val resolution = GrandmastersKnowledgeTree.resolve(slots)
    val sidebarColor = if (resolution.isComplete && !resolution.isTie) resolution.guaranteedWinner else null
    val shouldPeek = resolution.isTie || (sidebarColor == null && peekWhenUnreadable)
    if (!shouldPeek) {
        val mode =
            if (sidebarColor != null) {
                WisdomResolutionMode.DETERMINISTIC_SIDEBAR
            } else {
                WisdomResolutionMode.UNREADABLE_SIDEBAR_NO_PEEK
            }
        val verdict = decide(sidebarColor, resolution.filledCount)
        return WisdomPeekAndDecideResult(
            mode = mode,
            resolution = resolution,
            resolvedColor = sidebarColor,
            verdict = verdict,
            treeOpenedForPeek = false,
            closedTreeOnHold = false,
        )
    }

    val slotsForVerdict = if (resolution.isComplete) resolution.filledCount else GrandmastersKnowledgeTree.MAX_SHARD_SLOTS
    val peekMode = if (resolution.isTie) WisdomResolutionMode.PEEKED_COIN_FLIP_TIE else WisdomResolutionMode.PEEKED_UNREADABLE_SIDEBAR
    if (cachedPeekColor != null) {
        val verdict = decide(cachedPeekColor, slotsForVerdict)
        return WisdomPeekAndDecideResult(
            mode = peekMode,
            resolution = resolution,
            resolvedColor = cachedPeekColor,
            verdict = verdict,
            treeOpenedForPeek = false,
            closedTreeOnHold = false,
        )
    }

    openInsightTree()
    val treeColor = readOpenTreeColor()
    val verdict = decide(treeColor, slotsForVerdict)
    val closedTree =
        if (verdict.decision == GrandmastersAbsorbDecision.HOLD) {
            closeOpenTreeIfPresent()
        } else {
            false
        }
    return WisdomPeekAndDecideResult(
        mode = peekMode,
        resolution = resolution,
        resolvedColor = treeColor,
        verdict = verdict,
        treeOpenedForPeek = true,
        closedTreeOnHold = closedTree,
    )
}

internal enum class PostAcceptAbsorbResult {
    /** Absorb confirmed and reopened Insight Tree closed (or did not reopen). */
    ABSORBED_AND_CLOSED,

    /** Consumption observed, but post-absorb tree close timed out (skip energy/mood refresh). */
    ABSORBED_CLOSE_TIMED_OUT,

    /** Absorb was never confirmed (tree not learnable or confirm dialog timed out). */
    NOT_ABSORBED,
}

/**
 * Coordinates post-Accept confirmation recording and post-absorb Insight Tree closing.
 * Require a post-tap observation, independent of whether the modal subsequently closes.
 */
internal fun finalizeWisdomAbsorbAfterAccept(
    onAcceptConfirmed: () -> Unit,
    closeAfterAbsorb: () -> PostAbsorbTreeCloseOutcome,
    consumptionObserved: () -> Boolean,
): PostAcceptAbsorbResult {
    val close = closeAfterAbsorb()
    if (!consumptionObserved()) return PostAcceptAbsorbResult.NOT_ABSORBED
    onAcceptConfirmed()
    return when (close) {
        PostAbsorbTreeCloseOutcome.CLOSED_REOPENED_TREE,
        PostAbsorbTreeCloseOutcome.DID_NOT_REOPEN,
        -> PostAcceptAbsorbResult.ABSORBED_AND_CLOSED
        PostAbsorbTreeCloseOutcome.TIMED_OUT -> PostAcceptAbsorbResult.ABSORBED_CLOSE_TIMED_OUT
    }
}

/**
 * Pure per-career Divine Wisdom lifecycle state (active wisdom, hold counter, deferral, and
 * same-turn peek/attempt latches) keyed on monotonic [Campaign.turnAdvanceEpoch] so date OCR
 * misses never cause same-turn infinite loops, stale active-wisdom lockouts, or dropped holds.
 */
internal class GrandmastersWisdomLifecycleState {
    var activeWisdomColor: GoddessColor? = null
        private set
    var activeWisdomDay: Int = -1
        private set
    var activeWisdomEpoch: Long = -1L
        private set
    var lastWisdomHeldDay: Int = -1
        private set
    var lastWisdomHeldEpoch: Long = -1L
        private set
    var consecutiveWisdomHoldTurns: Int = 0
        private set
    var lastWisdomHoldCountedDay: Int = -1
        private set
    var lastWisdomHoldCountedEpoch: Long = -1L
        private set
    var deferredWisdomColor: GoddessColor? = null
        private set
    var deferredWisdomDay: Int = -1
        private set
    var deferredWisdomEpoch: Long = -1L
        private set
    var deferredWisdomSlotsFilled: Int = 0
        private set
    var cachedPeekEpoch: Long = -1L
        private set
    var cachedPeekSlots: List<GoddessColor?>? = null
        private set
    var cachedPeekColor: GoddessColor? = null
        private set

    fun resetForFreshCareer() {
        activeWisdomColor = null
        activeWisdomDay = -1
        activeWisdomEpoch = -1L
        lastWisdomHeldDay = -1
        lastWisdomHeldEpoch = -1L
        consecutiveWisdomHoldTurns = 0
        lastWisdomHoldCountedDay = -1
        lastWisdomHoldCountedEpoch = -1L
        clearDeferred()
        clearPeekCache()
    }

    fun onResetDailyFlags() {
        activeWisdomColor = null
        activeWisdomDay = -1
        activeWisdomEpoch = -1L
    }

    fun clearDeferred() {
        deferredWisdomColor = null
        deferredWisdomDay = -1
        deferredWisdomEpoch = -1L
        deferredWisdomSlotsFilled = 0
    }

    fun clearPeekCache() {
        cachedPeekEpoch = -1L
        cachedPeekSlots = null
        cachedPeekColor = null
    }

    fun maybeClearActiveWisdom(epoch: Long, day: Int) {
        if (activeWisdomColor == null) return
        val epochChanged = epoch != activeWisdomEpoch
        val observedDayChanged = day > 0 && activeWisdomDay > 0 && day != activeWisdomDay
        if (epochChanged || observedDayChanged) {
            activeWisdomColor = null
            activeWisdomDay = -1
            activeWisdomEpoch = -1L
        }
    }

    fun isSameTurnHeldOrAttempted(epoch: Long, day: Int): Boolean =
        lastWisdomHeldEpoch >= 0L && epoch == lastWisdomHeldEpoch

    fun shouldDeferBlueYellow(
        readyColor: GoddessColor?,
        day: Int,
        isRaceDay: Boolean,
        isFinaleRaceDay: Boolean,
    ): Boolean =
        (readyColor == GoddessColor.BLUE || readyColor == GoddessColor.YELLOW) &&
            day > 0 &&
            day != 77 &&
            !(isRaceDay || isFinaleRaceDay)

    fun cachedPeekColorFor(epoch: Long, slots: List<GoddessColor?>): GoddessColor? {
        val color = cachedPeekColor ?: return null
        if (epoch != cachedPeekEpoch) return null
        return if (cachedPeekSlots == GrandmastersKnowledgeTree.normalizeSlots(slots)) color else null
    }

    fun cachePeekColor(epoch: Long, slots: List<GoddessColor?>, color: GoddessColor?) {
        if (color == null) return
        cachedPeekEpoch = epoch
        cachedPeekSlots = GrandmastersKnowledgeTree.normalizeSlots(slots)
        cachedPeekColor = color
    }

    fun onNotWisdomReady(slotsObserved: Boolean, filledCount: Int) {
        val absorbed = activeWisdomColor != null
        if (absorbed || (slotsObserved && filledCount < GrandmastersKnowledgeTree.MAX_SHARD_SLOTS)) {
            consecutiveWisdomHoldTurns = 0
            lastWisdomHoldCountedDay = -1
            lastWisdomHoldCountedEpoch = -1L
        }
        clearDeferred()
    }

    fun flushPriorDeferredHoldIfTurnChanged(epoch: Long, day: Int) {
        if (deferredWisdomColor != null && deferredWisdomEpoch >= 0L && deferredWisdomEpoch != epoch) {
            recordHold(deferredWisdomEpoch, deferredWisdomDay)
            clearDeferred()
        }
    }

    fun recordDeferred(color: GoddessColor?, epoch: Long, day: Int, slotsFilled: Int) {
        deferredWisdomColor = color
        deferredWisdomEpoch = epoch
        deferredWisdomDay = day
        deferredWisdomSlotsFilled = slotsFilled
    }

    fun recordHold(epoch: Long, day: Int) {
        if (epoch != lastWisdomHoldCountedEpoch) {
            consecutiveWisdomHoldTurns++
            lastWisdomHoldCountedEpoch = epoch
            lastWisdomHoldCountedDay = day
        }
    }

    fun latchHeldOrFailed(epoch: Long, day: Int, countHold: Boolean) {
        lastWisdomHeldEpoch = epoch
        lastWisdomHeldDay = day
        if (countHold) {
            recordHold(epoch, day)
        }
    }

    fun clearHold() {
        lastWisdomHeldDay = -1
        lastWisdomHeldEpoch = -1L
    }

    fun recordAbsorbed(color: GoddessColor?, epoch: Long, day: Int) {
        activeWisdomColor = color
        activeWisdomDay = day
        activeWisdomEpoch = epoch
        lastWisdomHeldDay = -1
        lastWisdomHeldEpoch = -1L
        consecutiveWisdomHoldTurns = 0
        lastWisdomHoldCountedDay = -1
        lastWisdomHoldCountedEpoch = -1L
        clearDeferred()
        clearPeekCache()
    }
}

internal data class SidebarSlotUpdateResult(
    val slotsObserved: Boolean,
    val observedSlots: List<GoddessColor?>,
    val shouldUpdateTrackedStats: Boolean,
)

/** Evaluates whether a main-screen sidebar fragment read is plausible and honest to record. */
internal fun evaluateSidebarSlotRead(
    width: Int,
    height: Int,
    rawSlots: List<GoddessColor?>,
    wisdomReady: Boolean,
    prevObserved: Boolean,
    prevObservedSlots: List<GoddessColor?>,
    sameTurn: Boolean,
    absorbedSince: Boolean,
): SidebarSlotUpdateResult {
    val prevNormalized = GrandmastersKnowledgeTree.normalizeSlots(prevObservedSlots)
    if (width < 720 || height < 1280) {
        return SidebarSlotUpdateResult(
            slotsObserved = false,
            observedSlots = prevNormalized,
            shouldUpdateTrackedStats = false,
        )
    }
    val normalized = GrandmastersKnowledgeTree.normalizeSlots(rawSlots)
    val filledCount = normalized.count { it != null }
    if (wisdomReady && filledCount < GrandmastersKnowledgeTree.MAX_SHARD_SLOTS) {
        return SidebarSlotUpdateResult(
            slotsObserved = false,
            observedSlots = prevNormalized,
            shouldUpdateTrackedStats = false,
        )
    }
    val prevFilled = prevNormalized.count { it != null }
    if (prevObserved && !absorbedSince && filledCount < prevFilled) {
        val impossibleToClearInOneTurn = prevFilled + 3 < GrandmastersKnowledgeTree.MAX_SHARD_SLOTS
        if (sameTurn || impossibleToClearInOneTurn) {
            return SidebarSlotUpdateResult(
                slotsObserved = false,
                observedSlots = prevNormalized,
                shouldUpdateTrackedStats = false,
            )
        }
    }
    return SidebarSlotUpdateResult(
        slotsObserved = true,
        observedSlots = normalized,
        shouldUpdateTrackedStats = true,
    )
}

/**
 * Evaluates whether Grandmasters' urgent P&G date pacing gate is allowed to override the main-screen action
 * (extracted for direct unit testing of schedule-precedence and abandoned-schedule guards).
 */
internal fun shouldAllowGrandmastersUrgentPgDate(
    isScheduleActive: Boolean,
    enableDatingSchedule: Boolean,
    allowFinalOutingNow: Boolean,
    pgDatesCompleted: Int?,
    pgTotalOutings: Int,
    cachedScheduledRaceDay: Boolean,
    enableForceRacing: Boolean,
    hasNegativeStatus: Boolean,
    pgDateChainIncompatible: Boolean,
): Boolean {
    if (pgDateChainIncompatible) return false
    if (isScheduleActive) return false
    if (cachedScheduledRaceDay || enableForceRacing || hasNegativeStatus) return false
    if (enableDatingSchedule && !allowFinalOutingNow && (pgDatesCompleted ?: 0) >= pgTotalOutings - 1) return false
    return true
}

/**
 * Pure P&G identity and dating-progress tracker (guards Pal-only and non-5-outing group decks).
 */
internal class GrandmastersPgIdentityState {
    private var resumeProbeAttempted = false
    private var confirmedDates: Int? = null
    var pgSupportConfirmed: Boolean = false
        private set
    var groupSupportObserved: Boolean = false
        private set
    var pgDatesUnlockedObserved: Boolean = false
        private set
    var pgDateChainIncompatible: Boolean = false
        private set
    var pgProgressSyncedByOcr: Boolean = false
        private set
    var recreationTotalOutingsKnown: Int = GrandmastersMechanics.PG_DATES.size
        private set
    private var consecutiveIncompatibleTotalReads: Int = 0

    fun resetForFreshCareer() {
        pgSupportConfirmed = false
        resumeProbeAttempted = false
        confirmedDates = null
        groupSupportObserved = false
        pgDatesUnlockedObserved = false
        pgDateChainIncompatible = false
        pgProgressSyncedByOcr = false
        consecutiveIncompatibleTotalReads = 0
        recreationTotalOutingsKnown = GrandmastersMechanics.PG_DATES.size
    }

    fun onGroupSupportObserved() {
        groupSupportObserved = true
    }

    fun onSupportEventRecognized(supportName: String, eventTitle: String) {
        val isPgSupport = supportName.contains("progenitors and guides", ignoreCase = true)
        val isUnlockEvent = eventTitle.contains("goddess see, goddess do", ignoreCase = true)
        val isAncestorsEvent = TrainingEvent.isGrandmastersAncestorsEventTitle(eventTitle)
        if (isPgSupport || isUnlockEvent || isAncestorsEvent) {
            pgSupportConfirmed = true
        }
        if (isUnlockEvent) {
            if (confirmedDates == null) confirmedDates = 0
            pgDateChainIncompatible = false
            consecutiveIncompatibleTotalReads = 0
            pgDatesUnlockedObserved = true
        }
    }

    /** Reserve the single probe before opening Recreation. A failed read is not evidence of zero dates. */
    fun reconcileResumedDates(
        careerLaunched: Boolean,
        turn: Int,
        raceDay: Boolean,
        dateAvailableOnMain: () -> Boolean,
        readProgress: () -> Pair<Int, Int>?,
    ): Int? {
        if (careerLaunched || confirmedDates != null || resumeProbeAttempted || !canUsePgDatingRules()) return null
        if (turn <= 0 || turn in GrandmastersMechanics.SUMMER_CAMP_TURNS || raceDay || !dateAvailableOnMain()) return null
        resumeProbeAttempted = true
        val (completed, total) = readProgress() ?: return null
        if (total != GrandmastersMechanics.PG_DATES.size || completed !in 0..total) return null
        onGroupEventProgressSynced(total, completed)
        return confirmedDates
    }

    fun onGroupEventProgressSynced(totalOutings: Int, completed: Int? = null) {
        if (completed != null && completed !in 0..totalOutings) return
        if (totalOutings == GrandmastersMechanics.PG_DATES.size && completed != null) {
            confirmedDates = maxOf(confirmedDates ?: 0, completed)
        }
        pgProgressSyncedByOcr = true
        recreationTotalOutingsKnown = totalOutings
        if (totalOutings == GrandmastersMechanics.PG_DATES.size) {
            consecutiveIncompatibleTotalReads = 0
            pgDateChainIncompatible = false
            if (pgSupportConfirmed || groupSupportObserved) {
                pgDatesUnlockedObserved = true
            }
        } else {
            consecutiveIncompatibleTotalReads++
            if (!pgSupportConfirmed || consecutiveIncompatibleTotalReads >= 2) {
                pgDateChainIncompatible = true
                pgDatesUnlockedObserved = false
            }
        }
    }

    fun onRecreationDateIconSeen() {
        if (!pgDateChainIncompatible && (pgSupportConfirmed || groupSupportObserved)) {
            pgDatesUnlockedObserved = true
        }
    }

    fun onRecreationDateStarted(outingsStarted: Int, careerLaunched: Boolean) {
        if (!canUsePgDatingRules() || outingsStarted <= 0) return
        val total = observedPgTotalOutings()
        val current = confirmedDates
        confirmedDates =
            when {
                current != null -> maxOf(current, maxOf(current + 1, if (careerLaunched) outingsStarted else 0).coerceAtMost(total))
                careerLaunched -> outingsStarted.coerceAtMost(total)
                else -> null
            }
        if (!pgDateChainIncompatible) {
            pgDatesUnlockedObserved = true
        }
    }

    /** A generic complete badge alone doesn't identify a particular support or the chain length. */
    fun confirmCompletedChain(): Boolean {
        val total = GrandmastersMechanics.PG_DATES.size
        if (!pgSupportConfirmed || pgDateChainIncompatible || !pgProgressSyncedByOcr || recreationTotalOutingsKnown != total ||
            confirmedDates == null || confirmedDates == total) return false
        confirmedDates = total
        return true
    }

    fun canUsePgDatingRules(): Boolean = !pgDateChainIncompatible && (pgSupportConfirmed || groupSupportObserved)

    fun pgChaseEnabled(): Boolean = !pgDateChainIncompatible

    fun observedPgDatesCompleted(careerLaunched: Boolean): Int? = when {
        pgDateChainIncompatible -> null
        confirmedDates != null -> confirmedDates
        careerLaunched -> 0
        else -> null
    }

    fun observedPgTotalOutings(): Int =
        if (pgProgressSyncedByOcr) recreationTotalOutingsKnown else GrandmastersMechanics.PG_DATES.size

    fun observedPgDatesUnlocked(recreationOutingsStarted: Int): Boolean? =
        when {
            pgDateChainIncompatible -> false
            pgDatesUnlockedObserved -> true
            recreationOutingsStarted > 0 && canUsePgDatingRules() -> true
            else -> null
        }
}

/**
 * Projects fragments awarded by a training just executed on [currentEpoch] before the sidebar has
 * refreshed on the main screen. Fails closed (`pendingKnown = false`) whenever the slot read or
 * training badge is stale, missing, or blocked by Wisdom so callers fall back safely.
 */
internal fun resolvePendingTrainingShardsForEvent(
    slotsObserved: Boolean,
    lastSlotReadEpoch: Long,
    lastExecutedTrainingEpoch: Long,
    currentEpoch: Long,
    lastExecutedOffer: FragmentRead?,
    wisdomBlocking: Boolean,
): Pair<List<GoddessColor>, Boolean> {
    if (wisdomBlocking || !slotsObserved || lastSlotReadEpoch != currentEpoch) {
        return emptyList<GoddessColor>() to false
    }
    if (lastExecutedTrainingEpoch != currentEpoch || lastExecutedOffer == null) {
        return emptyList<GoddessColor>() to false
    }
    val count = if (lastExecutedOffer.isDouble) 2 else 1
    return List(count) { lastExecutedOffer.color } to true
}

/** Resolves *A Change of Pace with the Goddesses* option choice, or null when deferring to normal stat/SP scoring. */
internal fun chooseGrandmastersAncestorsEventOptionForContext(
    ctx: GrandmastersPolicyContext,
    pendingTrainingShards: List<GoddessColor> = emptyList(),
    pendingTrainingShardsKnown: Boolean = false,
): GrandmastersEventChoiceResult? {
    if (ctx.wisdomBlocking) return null
    val normalizedSlots = GrandmastersKnowledgeTree.normalizeSlots(ctx.rawSlots)
    if (pendingTrainingShardsKnown &&
        ctx.slotsObserved &&
        !GrandmastersKnowledgeTree.hasUnreadableGap(normalizedSlots) &&
        normalizedSlots.count { it != null } + pendingTrainingShards.size >= GrandmastersKnowledgeTree.MAX_SHARD_SLOTS
    ) {
        // The just-executed training already filled slot 8; event shards overflow, so defer to stat/SP scoring.
        return null
    }
    return GrandmastersPolicy.chooseAncestorsEventColor(
        ctx = ctx,
        pendingTrainingShards = pendingTrainingShards,
        pendingTrainingShardsKnown = pendingTrainingShardsKnown,
    )
}

internal data class PostAbsorbFrame(val visible: Boolean, val consumed: Boolean)

/** Missing pink pixels mean consumption only on a recognized screen, in that screen's pill region. */
internal fun evaluatePostAbsorbMainOrRaceDayFrame(
    main: Boolean,
    raceDay: Boolean,
    sampler: SparkPixelSampler,
    width: Int,
    height: Int,
): PostAbsorbFrame =
    when {
        main -> PostAbsorbFrame(visible = true, consumed = !grandmastersWisdomReadyOnMain(sampler, width, height))
        raceDay -> PostAbsorbFrame(visible = true, consumed = !grandmastersWisdomReadyOnRaceDay(sampler, width, height))
        else -> PostAbsorbFrame(visible = false, consumed = false)
    }

internal enum class PostAbsorbTreeCloseOutcome {
    /** Reopened Active Insight Tree was detected and closed. */
    CLOSED_REOPENED_TREE,

    /** Main or race-day screen was already visible; the Insight Tree did not reopen. */
    DID_NOT_REOPEN,

    /** Neither the Insight Tree nor the main screen appeared within the poll budget. */
    TIMED_OUT,
}

/** Tree disappearance alone can be a fading modal. Readiness must not change the consumption observation. */
internal fun settleAfterInsightTreeClose(
    outcome: PostAbsorbTreeCloseOutcome,
    waitForFrame: () -> Unit,
    isReady: () -> Boolean,
): PostAbsorbTreeCloseOutcome {
    if (outcome != PostAbsorbTreeCloseOutcome.CLOSED_REOPENED_TREE) return outcome
    repeat(5) {
        waitForFrame()
        if (isReady()) return outcome
    }
    return PostAbsorbTreeCloseOutcome.TIMED_OUT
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
