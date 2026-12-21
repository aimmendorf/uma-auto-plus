package com.steve1316.uma_android_automation.bot.campaigns

import android.content.Context
import android.graphics.Bitmap
import com.steve1316.uma_android_automation.BuildConfig
import com.steve1316.uma_android_automation.StartModule
import com.steve1316.automation_library.data.SharedData
import com.steve1316.automation_library.utils.MessageLog
import com.steve1316.uma_android_automation.bot.Campaign
import com.steve1316.uma_android_automation.bot.CampaignBreakpointException
import com.steve1316.uma_android_automation.bot.ConcertSegment
import com.steve1316.uma_android_automation.bot.Game
import com.steve1316.uma_android_automation.bot.LessonCardKind
import com.steve1316.uma_android_automation.bot.GrandConcertCycle
import com.steve1316.uma_android_automation.bot.GrandConcertPreDebutTracker
import com.steve1316.uma_android_automation.bot.GrandConcertFanFacts
import com.steve1316.uma_android_automation.bot.GrandConcertFanPolicy
import com.steve1316.uma_android_automation.bot.GrandConcertFanPressure
import com.steve1316.uma_android_automation.bot.GrandConcertFanRequirement
import com.steve1316.uma_android_automation.bot.GrandConcertHandoff
import com.steve1316.uma_android_automation.bot.GrandConcertHandoffReason
import com.steve1316.uma_android_automation.bot.GrandConcertLessonReader
import com.steve1316.uma_android_automation.bot.GrandConcertPointContext
import com.steve1316.uma_android_automation.bot.GrandConcertPointDemand
import com.steve1316.uma_android_automation.bot.GrandConcertPolicy
import com.steve1316.uma_android_automation.bot.GrandConcertScenario
import com.steve1316.uma_android_automation.bot.GrandConcertSkillEconomy
import com.steve1316.uma_android_automation.bot.LaunchTransactionGate
import com.steve1316.uma_android_automation.bot.GrandConcertSongCatalog
import com.steve1316.uma_android_automation.bot.GrandConcertState
import com.steve1316.uma_android_automation.bot.HypeTier
import com.steve1316.uma_android_automation.bot.LearnVerdict
import com.steve1316.uma_android_automation.bot.LessonList
import com.steve1316.uma_android_automation.bot.LessonOfferLine
import com.steve1316.uma_android_automation.bot.LessonListCard
import com.steve1316.uma_android_automation.bot.LessonScoreContext
import com.steve1316.uma_android_automation.bot.MainScreenAction
import com.steve1316.uma_android_automation.bot.RaceFallbackOutcome
import com.steve1316.uma_android_automation.bot.PerformancePointType
import com.steve1316.uma_android_automation.bot.PerformancePointVector
import com.steve1316.uma_android_automation.bot.Racing
import com.steve1316.uma_android_automation.bot.ScenarioState
import com.steve1316.uma_android_automation.types.Mood
import com.steve1316.uma_android_automation.components.ButtonBack
import com.steve1316.uma_android_automation.components.ButtonCancel
import com.steve1316.uma_android_automation.components.ButtonClose
import com.steve1316.uma_android_automation.components.DialogBonusesUpdated
import com.steve1316.uma_android_automation.components.DialogSongAcquired
import com.steve1316.uma_android_automation.components.DialogUtils
import com.steve1316.uma_android_automation.components.IconRaceDayRibbon
import com.steve1316.uma_android_automation.types.StatName
import com.steve1316.uma_android_automation.utils.CanonicalScreen
import com.steve1316.uma_android_automation.utils.GrandConcertCareerComplete
import com.steve1316.uma_android_automation.utils.GrandConcertEscort
import com.steve1316.uma_android_automation.utils.GrandCutsceneCheckbox
import com.steve1316.uma_android_automation.utils.GrandConcertLessonGeometry
import com.steve1316.uma_android_automation.utils.GrandConcertTheme
import com.steve1316.uma_android_automation.utils.LessonSlotState
import com.steve1316.uma_android_automation.utils.ScreenBand
import com.steve1316.uma_android_automation.utils.SparkPixelSampler
import com.steve1316.uma_android_automation.utils.gameY
import com.steve1316.uma_android_automation.utils.isMappedSurface
import com.steve1316.uma_android_automation.utils.grandConcertActiveBonusesPanelPresent
import com.steve1316.uma_android_automation.utils.grandConcertCareerCompleteScreenPresent
import com.steve1316.uma_android_automation.utils.grandConcertConcertConfirmPresent
import com.steve1316.uma_android_automation.utils.grandConcertConcertPendingScreenPresent
import com.steve1316.uma_android_automation.utils.grandConcertCutsceneCheckboxState
import com.steve1316.uma_android_automation.utils.grandConcertDialogHeaderPresent
import com.steve1316.uma_android_automation.utils.grandConcertLessonListPresent
import com.steve1316.uma_android_automation.utils.grandConcertLessonSlotState
import com.steve1316.uma_android_automation.utils.grandConcertOnStagePresent
import com.steve1316.uma_android_automation.utils.grandConcertPendingHypeTier
import com.steve1316.uma_android_automation.utils.grandConcertPlaybackMenuButtonPresent
import com.steve1316.uma_android_automation.utils.grandConcertPlaybackMenuSkipPresent
import com.steve1316.uma_android_automation.utils.grandConcertPlaybackSkipPresent
import com.steve1316.uma_android_automation.utils.grandConcertResultNextPresent
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Grand Concert scenario ("Grand Live"): the shared [Campaign] loop plus the Lesson shop, concert escort, and
 * career-end drain.
 * Unknown screens end in a career-preserving handoff, not a relaunch: the game is alive, and a stray Confirm/Next/OK
 * can spend points or skip a concert irrecoverably.
 */
class GrandConcert(game: Game) : Campaign(game) {
    /** No finale-win banner is claimed: the finale has not been captured, so no win/lose signal is recorded. */
    override val capturesFinaleWins: Boolean = false

    /** Reads the live Lesson list into telemetry. Never taps - navigation stays here in the campaign. */
    private val lessonReader = GrandConcertLessonReader(game)

    /** Read from the Training instance so a rotation resync, which rebuilds Training, updates it too. */
    private val statPriority: List<StatName>
        get() = training.statPrioritization

    /**
     * Committed fan facts, loaded once; null when missing or malformed (fan-pressure telemetry then reports UNKNOWN).
     */
    private val fanFacts: GrandConcertFanFacts?
        get() = goalChainFacts

    private var lessonVisitsThisRun = 0

    /**
     * Last turn whose shop visit found nothing to buy: the offer only changes on a new turn or a restock. day<=1 (date
     * not read yet) never blocks.
     */
    private var lastNoBuyVisitDay = -1

    private var lastLessonVisitDay = -1
    private var lessonVisitStateRestored = false
    private var restoredLessonVisitTrainee = ""

    /** Tracks pre-debut turns (1..12) when Grand Concert's HUD shows "Pre-Debut" without a remaining-turn counter. */
    private val preDebutTracker = GrandConcertPreDebutTracker(isFreshCareer = { game.careerLaunched })

    /** Songs bought this concert cycle (a floor on the true count, so the deadline term can only overestimate urgency) and the visit's turn. */
    private val cycle = GrandConcertCycle(onStepMoved = { preDebutTracker.noteStepAdvanced(); invalidateDateAfterTurnAdvance() })

    /**
     * Songs bought across the career (milestone telemetry); a floor on the true total, like the cycle
     * counter.
     */
    private var songsBoughtThisCareer = 0

    /**
     * Escort attempts spent on the pending concert. A give-up is a recognition miss, not a timeout (concerts finish in
     * 28-37s of a ~100s budget), and re-entering is safe because the escort only taps identified screens.
     */
    private var concertEscortAttempts = 0

    /**
     * Turn, fans and assumed capacity of the last race forced by fan pressure; its payout is measured on the next turn
     * once the fans are re-read.
     */
    private var fanPressureRaceTurn: Int? = null
    private var fansBeforeFanPressureRace = 0
    private var assumedFanPressurePayout = 0.0
    private val fanPressureRacePayouts = ArrayDeque<Pair<Int, Double>>()

    // The turn-start requirement thread reads these and can outlive its 5 s latch: written payouts stay on the main thread.
    @Volatile private var fanPayoutsBelowAssumption = false

    /** The fan count read on turn 13 or 14, before any race but the debut can open: the debut payout. */
    @Volatile private var debutFans: Int? = null

    @Volatile private var fanRequirementRearmedTurn = -1

    @Volatile private var lastCapacityCheck: GrandConcertFanPressure.CapacityCheck? = null

    /**
     * Cheapest unscheduled song with a readable cost, kept across turns so the training scorer can steer point income.
     */
    private var lastSongTargetCost: PerformancePointVector? = null
    private var lastSongTargetTitle: String? = null

    /**
     * Cheapest readable unscheduled technique cost, and whether a readable song was on offer: lets the scorer demand
     * gate-advancing technique colors while the song gate is closed.
     */
    private var lastGateTechniqueCost: PerformancePointVector? = null
    private var lastOfferHadSong: Boolean = false

    /** Titles of songs bought this career (observation only), used for the next-song lookahead. */
    private val purchasedSongTitles = mutableSetOf<String>()

    private var careerEndDrainDone = false
    private var careerEndDrainAttempts = 0

    private val skillEconomy = GrandConcertSkillEconomy()

    /** Successful Skill Points reads when the pending concert began: a later count proves the turn-start update read a fresh value. */
    private var skillPointsReadsAtConcert = 0

    /** Telemetry never changes a turn: any failure is dropped, but an interrupt (stop or watchdog) must still reach the loop. */
    private inline fun observe(block: () -> Unit) {
        try {
            block()
        } catch (e: InterruptedException) {
            throw e
        } catch (_: Exception) {
        }
    }

    /** Stops before any Grand Concert probe or tap on a screen its geometry was not measured on; the career is kept in the game. */
    private fun stopOnUnsupportedScreen() {
        if (supportsScreen(SharedData.displayWidth, SharedData.displayHeight)) return
        val reason = "$UNSUPPORTED_SCREEN_MESSAGE The career is kept in the game."
        MessageLog.e(TAG, "[GRAND_CONCERT] $reason")
        StartModule.queueStopKey = "GRAND_CONCERT_SCREEN_UNSUPPORTED"
        StartModule.queueStopReason = reason
        StartModule.queueStopRequested = true
        throw InterruptedException(reason)
    }

    /**
     * The Grand finale's confirmation (cutscene checkbox), ON STAGE and the playback menu are measured on the mapped surfaces only.
     * Elsewhere a concert the turn cannot prove to be one of the first four is left to the player before any tap.
     */
    private fun stopBeforeUnmeasuredFinale(
        width: Int,
        height: Int,
    ) {
        if (finaleMeasuredOn(width, height)) return
        if (!finaleCannotBeRuledOut(date.dayObserved, date.day)) return
        val handoff =
            handOffToPlayer(
                GrandConcertHandoffReason.CONCERT_NOT_AUTOMATED,
                "this may be the Grand Concert finale, which is not supported on a ${width}x$height screen yet, so play this concert in the game; " +
                    "last turn read: ${if (date.dayObserved) date.day else "none"}",
            )
        throw CampaignBreakpointException(handoff.playerMessage())
    }

    private fun finaleMeasuredOn(
        width: Int,
        height: Int,
    ): Boolean = isMappedSurface(width, height)

    /**
     * Typed stop for a screen the bot cannot drive: stop rather than relaunch or tap a generic Confirm that could spend
     * points.
     */
    fun handOffToPlayer(reason: GrandConcertHandoffReason, screenNote: String? = null, evidenceScreenshot: String? = null): GrandConcertHandoff {
        val handoff = GrandConcertHandoff(reason, screenNote, evidenceScreenshot)
        MessageLog.w(TAG, "[GRAND_CONCERT] ${handoff.playerMessage()}")
        return handoff
    }

    /**
     * Includes the scenario's pixel probe beside the shared complete_career template: the probe can hit the fade-in
     * frame before the template clears its 0.8 gate, and the old fallback then handed the career off with skill points
     * unspent.
     */
    override fun checkEndScreen(): Boolean {
        stopOnUnsupportedScreen()
        if (super.checkEndScreen()) return true
        val bitmap = game.imageUtils.getSourceBitmap()
        val sampler = SparkPixelSampler { x, y -> bitmap.getPixel(x, y) }
        if (grandConcertCareerCompleteScreenPresent(sampler, bitmap.width, bitmap.height)) {
            MessageLog.i(TAG, "[GRAND_CONCERT] [CAREER_COMPLETE] Complete Career screen recognised by the scenario probe (button template not yet matched).")
            return true
        }
        return false
    }

    internal data class SampledFrame(
        val sampler: SparkPixelSampler,
        val width: Int,
        val height: Int,
    )

    internal interface LessonRecoveryDevice {
        fun captureFrame(): SampledFrame

        fun isMainScreen(): Boolean

        fun isCareerCompletePresent(): Boolean

        fun isLessonListPresent(): Boolean

        fun tapCareerCompleteLessons(): Boolean

        fun readLessonList(): LessonList?

        fun waitSeconds(seconds: Double)

        fun exitLessonShop(isReturned: () -> Boolean)
    }

    internal var lessonRecoveryDeviceOverride: LessonRecoveryDevice? = null

    private fun lessonRecoveryDevice(): LessonRecoveryDevice = lessonRecoveryDeviceOverride ?: defaultLessonRecoveryDevice()

    private fun defaultLessonRecoveryDevice(): LessonRecoveryDevice =
        object : LessonRecoveryDevice {
            override fun captureFrame(): SampledFrame {
                val frame = game.imageUtils.getSourceBitmap()
                return SampledFrame(SparkPixelSampler { x, y -> frame.getPixel(x, y) }, frame.width, frame.height)
            }

            override fun isMainScreen(): Boolean = checkMainScreen()

            override fun isCareerCompletePresent(): Boolean = isGrandConcertCareerCompletePresent()

            override fun isLessonListPresent(): Boolean = isGrandConcertLessonListPresent()

            override fun tapCareerCompleteLessons(): Boolean =
                tap(GrandConcertCareerComplete.LESSONS_X, GrandConcertCareerComplete.LESSONS_Y, ScreenBand.BOTTOM, "gc_career_complete_lessons")

            override fun readLessonList(): LessonList? = readLessonListSettled()

            override fun waitSeconds(seconds: Double) {
                game.wait(seconds)
            }

            override fun exitLessonShop(isReturned: () -> Boolean) {
                this@GrandConcert.exitLessonShop(isReturned)
            }
        }

    /**
     * Owns the concert-pending screen; any unrecognized escort state ends in a career-preserving handoff. Complete
     * Career is handled earlier by [checkEndScreen].
     */
    override fun checkCampaignSpecificConditions(): Boolean {
        stopOnUnsupportedScreen()
        val recovery = lessonRecoveryDevice()
        val bitmap = recovery.captureFrame()
        val sampler = bitmap.sampler

        if (grandConcertConcertPendingScreenPresent(sampler, bitmap.width, bitmap.height)) {
            stopBeforeUnmeasuredFinale(bitmap.width, bitmap.height)
            concertEscortAttempts++
            if (concertEscortAttempts == 1) {
                observe {
                    skillPointsReadsAtConcert = trainee.skillPointsReads
                    skillEconomy.noteConcertStart(
                        date.day.takeIf { date.dayObserved },
                        cycle.songsThisCycle,
                        songsBoughtThisCareer,
                        trainee.skillPoints.takeIf { trainee.skillPointsReads > 0 },
                    )
                }
                observe { logHypeAtEntry(grandConcertPendingHypeTier(sampler, bitmap.width, bitmap.height)) }
            }
            MessageLog.i(
                TAG,
                "[GRAND_CONCERT] [CONCERT] Concert-pending screen detected; running the concert escort " +
                    "(attempt $concertEscortAttempts of $MAX_CONCERT_ESCORT_ATTEMPTS).",
            )
            if (runConcertEscort()) {
                concertEscortAttempts = 0
                cycle.noteConcertPerformed(date.day.takeIf { date.dayObserved })?.let { turn ->
                    MessageLog.i(TAG, "[GRAND_CONCERT] [LESSON_BUY] New concert cycle (turn ${turn + 1}); song counter reset after the turn-$turn concert.")
                }
                invalidateDateAfterTurnAdvance()
                return true
            }
            if (concertEscortAttempts < MAX_CONCERT_ESCORT_ATTEMPTS) {
                MessageLog.w(
                    TAG,
                    "[GRAND_CONCERT] [CONCERT] Escort attempt $concertEscortAttempts did not finish the concert. " +
                        "Settling ${CONCERT_ESCORT_RETRY_WAIT}s and re-entering; the career is untouched.",
                )
                game.wait(CONCERT_ESCORT_RETRY_WAIT)
                return true
            }
            val handoff =
                handOffToPlayer(
                    GrandConcertHandoffReason.CONCERT_NOT_AUTOMATED,
                    "the concert flow reached a screen the escort does not know after $concertEscortAttempts attempts; finish it manually",
                )
            throw CampaignBreakpointException(handoff.playerMessage())
        }

        // No concert pending: reset the budget so the next concert does not inherit a spent attempt.
        concertEscortAttempts = 0
        if (
            recoverStrayLessonList(
                listPresent = grandConcertLessonListPresent(sampler, bitmap.width, bitmap.height),
                exitList = {
                    MessageLog.w(TAG, "[GRAND_CONCERT] [LESSON_READ] Stray Lesson list detected outside shop visit; closing back to career screen.")
                    recovery.exitLessonShop { recovery.isMainScreen() || recovery.isCareerCompletePresent() }
                },
                isReturnedToCareerScreen = { recovery.isMainScreen() || recovery.isCareerCompletePresent() },
                isStillOnList = { recovery.isLessonListPresent() },
            )
        ) {
            return true
        }
        return false
    }

    /** The game's own answer to whether Great Success is secured, beside the bot's count, which is only a floor (free songs, restarts). */
    private fun logHypeAtEntry(hype: HypeTier) {
        val songs = cycle.songsThisCycle
        MessageLog.i(TAG, "[GRAND_CONCERT] [CONCERT] Hype at entry: ${hype.label} (bot count $songs).")
        if (hype == HypeTier.MILD && songs >= GrandConcertPolicy.GREAT_SUCCESS_SONG_FLOOR.value) {
            MessageLog.w(TAG, "[GRAND_CONCERT] [CONCERT] The screen shows Mild Hype but the bot counted $songs new song(s) this cycle.")
        }
    }

    /**
     * Runs one concert from the pending screen back to a screen the main loop can drive. Every tap is gated on a probe
     * for its screen, unrecognized frames only wait, and an exhausted budget returns false for a career-preserving
     * handoff. A Training Event (New Year after a Late Dec concert) is a successful exit.
     */
    private fun runConcertEscort(): Boolean {
        // Logged for the analysis scripts: this count decides the result tier.
        MessageLog.i(
            TAG,
            "[GRAND_CONCERT] [CONCERT] Entering the concert with ${cycle.songsThisCycle} new song(s) this cycle " +
                "(Great Success needs ${GrandConcertPolicy.GREAT_SUCCESS_SONG_FLOOR.value}; career purchased total " +
                "$songsBoughtThisCareer).",
        )
        tap(GrandConcertEscort.CONCERT_BUTTON_X, GrandConcertEscort.CONCERT_BUTTON_Y, ScreenBand.BOTTOM, "gc_concert_open")
        game.wait(1.2)

        var confirmSeen = false
        for (attempt in 1..3) {
            val bitmap = game.imageUtils.getSourceBitmap()
            if (grandConcertConcertConfirmPresent(SparkPixelSampler { x, y -> bitmap.getPixel(x, y) }, bitmap.width, bitmap.height)) {
                confirmSeen = true
                break
            }
            game.wait(1.0)
        }
        if (!confirmSeen) {
            MessageLog.w(TAG, "[GRAND_CONCERT] [CONCERT] The start confirmation dialog did not appear; aborting the escort without further taps.")
            return false
        }
        MessageLog.i(TAG, "[GRAND_CONCERT] [CONCERT] Start confirmation recognised; starting the concert.")
        if (!startConcertFromConfirm()) return false

        var ticks = 0
        var menuOpens = 0
        var menuSkips = 0
        while (ticks++ < MAX_ESCORT_TICKS) {
            val bitmap = game.imageUtils.getSourceBitmap()
            val sampler = SparkPixelSampler { x, y -> bitmap.getPixel(x, y) }
            val finaleMeasured = finaleMeasuredOn(bitmap.width, bitmap.height)
            when {
                grandConcertPlaybackSkipPresent(sampler, bitmap.width, bitmap.height) -> {
                    MessageLog.i(TAG, "[GRAND_CONCERT] [CONCERT] Playback detected; skipping the performance.")
                    tap(GrandConcertEscort.SKIP_GLYPH_X, GrandConcertEscort.SKIP_GLYPH_Y, ScreenBand.BOTTOM, "gc_concert_skip")
                    game.wait(2.0)
                }
                // With a menu button in the skip disc, a tap there only toggles the menu: tap the Skip entry once the menu shows it, never Rotate.
                finaleMeasured && grandConcertPlaybackMenuSkipPresent(sampler, bitmap.width, bitmap.height) && menuSkips < MAX_PLAYBACK_MENU_TAPS -> {
                    menuSkips++
                    MessageLog.i(TAG, "[GRAND_CONCERT] [CONCERT] Performance menu open; tapping its Skip (try $menuSkips of $MAX_PLAYBACK_MENU_TAPS).")
                    tap(GrandConcertEscort.MENU_SKIP_X, GrandConcertEscort.MENU_SKIP_Y, ScreenBand.BOTTOM, "gc_concert_menu_skip")
                    game.wait(2.0)
                    if (playbackControlsPresent()) {
                        MessageLog.w(TAG, "[GRAND_CONCERT] [CONCERT] The performance is still showing after its menu Skip.")
                    } else {
                        MessageLog.i(TAG, "[GRAND_CONCERT] [CONCERT] Performance skipped from its menu.")
                    }
                }
                finaleMeasured && grandConcertPlaybackMenuButtonPresent(sampler, bitmap.width, bitmap.height) && menuOpens < MAX_PLAYBACK_MENU_TAPS -> {
                    menuOpens++
                    MessageLog.i(TAG, "[GRAND_CONCERT] [CONCERT] Playback shows a menu button, not Skip; opening the menu (try $menuOpens of $MAX_PLAYBACK_MENU_TAPS).")
                    tap(GrandConcertEscort.PLAYBACK_MENU_X, GrandConcertEscort.PLAYBACK_MENU_Y, ScreenBand.BOTTOM, "gc_concert_menu")
                    game.wait(1.0)
                }
                grandConcertResultNextPresent(sampler, bitmap.width, bitmap.height) -> {
                    tap(GrandConcertEscort.NEXT_BUTTON_X, GrandConcertEscort.NEXT_BUTTON_Y, ScreenBand.BOTTOM, "gc_concert_next")
                    game.wait(1.5)
                }
                // The yellow title script is checked too: "Confirm Playback" and "skip the concert?" share the green band and button.
                DialogUtils.titleFromPixels(bitmap) == DialogBonusesUpdated.title -> {
                    // Close dismisses the queued-bonus notice; Confirm opens the Active Concert Bonuses panel.
                    MessageLog.i(TAG, "[GRAND_CONCERT] [CONCERT] Bonuses Updated acknowledgment; closing.")
                    tap(GrandConcertEscort.BONUSES_CLOSE_X, GrandConcertEscort.BONUSES_CLOSE_Y, ScreenBand.DIALOG, "gc_concert_bonuses_close")
                    game.wait(1.2)
                }
                grandConcertActiveBonusesPanelPresent(sampler, bitmap.width, bitmap.height) -> {
                    // Defensive: the detail panel behind the Bonuses Updated dialog's Confirm.
                    MessageLog.i(TAG, "[GRAND_CONCERT] [CONCERT] Active Concert Bonuses panel; closing.")
                    tap(GrandConcertEscort.ACTIVE_BONUSES_CLOSE_X, GrandConcertEscort.ACTIVE_BONUSES_CLOSE_Y, ScreenBand.DIALOG, "gc_concert_active_bonuses_close")
                    game.wait(1.2)
                }
                finaleMeasured && grandConcertOnStagePresent(sampler, bitmap.width, bitmap.height) -> {
                    // The Grand's "ON STAGE!" huddle: one tap on the medallion proceeds.
                    MessageLog.i(TAG, "[GRAND_CONCERT] [CONCERT] ON STAGE huddle; tapping to proceed.")
                    tap(GrandConcertEscort.ON_STAGE_TAP_X, GrandConcertEscort.ON_STAGE_TAP_Y, ScreenBand.MIDDLE, "gc_concert_on_stage")
                    game.wait(2.0)
                }
                grandConcertConcertConfirmPresent(sampler, bitmap.width, bitmap.height) -> {
                    // Start confirmation back mid-flow: a tap was swallowed or an interstitial bounced the game back.
                    MessageLog.i(TAG, "[GRAND_CONCERT] [CONCERT] Start confirmation reappeared; driving it again.")
                    if (!startConcertFromConfirm()) return false
                }
                checkMainScreen() -> {
                    MessageLog.i(TAG, "[GRAND_CONCERT] [CONCERT] Concert complete; back on the career screen.")
                    return true
                }
                checkTrainingEventScreen() -> {
                    MessageLog.i(TAG, "[GRAND_CONCERT] [CONCERT] Concert complete; a trainee event follows and the main loop owns it.")
                    return true
                }
                IconRaceDayRibbon.check(game.imageUtils, sourceBitmap = bitmap) -> {
                    // A mandatory race day can land on the turn a concert ends and swaps the Training
                    // layout for the Race Day banner; the main loop owns it, so exit successfully. The icon
                    // check is used directly because checkMandatoryRacePrepScreen can tap Back.
                    MessageLog.i(TAG, "[GRAND_CONCERT] [CONCERT] Concert complete; a mandatory race day follows and the main loop owns it.")
                    return true
                }
                // A performance the account had never played unlocks its song after the skip.
                DialogUtils.getTitle(game.imageUtils, bitmap, logOnMiss = false) == DialogSongAcquired.title -> {
                    MessageLog.i(TAG, "[GRAND_CONCERT] [CONCERT] Song Acquired notice; closing.")
                    DialogSongAcquired.close(game.imageUtils)
                    game.wait(1.2)
                }
                else -> game.wait(1.0)
            }
        }
        MessageLog.w(TAG, "[GRAND_CONCERT] [CONCERT] Escort budget exhausted on an unrecognised screen.")
        return false
    }

    private fun playbackControlsPresent(): Boolean {
        val bitmap = game.imageUtils.getSourceBitmap()
        val sampler = SparkPixelSampler { x, y -> bitmap.getPixel(x, y) }
        return grandConcertPlaybackSkipPresent(sampler, bitmap.width, bitmap.height) ||
            finaleMeasuredOn(bitmap.width, bitmap.height) &&
                (grandConcertPlaybackMenuButtonPresent(sampler, bitmap.width, bitmap.height) || grandConcertPlaybackMenuSkipPresent(sampler, bitmap.width, bitmap.height))
    }

    /**
     * Drives an open start confirmation to completion: checks the cutscene-skip box (verified by the green
     * glyph) on the Grand finale variant, taps Start, and confirms the dialog is gone. The heavier dialog
     * swallowed a single fire-and-forget Start tap.
     */
    private fun startConcertFromConfirm(): Boolean {
        for (attempt in 1..4) {
            val bitmap = game.imageUtils.getSourceBitmap()
            val sampler = SparkPixelSampler { x, y -> bitmap.getPixel(x, y) }
            if (!grandConcertConcertConfirmPresent(sampler, bitmap.width, bitmap.height)) return true
            when (if (finaleMeasuredOn(bitmap.width, bitmap.height)) grandConcertCutsceneCheckboxState(sampler, bitmap.width, bitmap.height) else GrandCutsceneCheckbox.ABSENT) {
                GrandCutsceneCheckbox.UNCHECKED -> {
                    MessageLog.i(TAG, "[GRAND_CONCERT] [CONCERT] Grand finale confirm: checking the cutscene-skip box.")
                    tap(GrandConcertEscort.GRAND_CONFIRM_CHECKBOX_X, GrandConcertEscort.GRAND_CONFIRM_CHECKBOX_Y, ScreenBand.DIALOG, "gc_grand_cutscene_skip")
                    game.wait(0.8)
                }
                GrandCutsceneCheckbox.CHECKED, GrandCutsceneCheckbox.ABSENT -> {
                    tap(GrandConcertEscort.CONFIRM_START_X, GrandConcertEscort.CONFIRM_START_Y, ScreenBand.DIALOG, "gc_concert_start")
                    game.wait(2.0)
                }
            }
        }
        MessageLog.w(TAG, "[GRAND_CONCERT] [CONCERT] The start confirmation did not leave after repeated taps; aborting the escort.")
        return false
    }

    /**
     * Drains leftover performance points through Lessons at Complete Career before either the optional
     * `careerComplete` skill plan or final Details capture runs. Bounded retries let a fade-in miss
     * retry on the next tick before Skills opens.
     */
    override fun prepareCareerEnd(): Boolean {
        stopOnUnsupportedScreen()
        if (careerEndDrainDone || careerEndDrainAttempts >= MAX_CAREER_END_DRAIN_ATTEMPTS) return false
        val screenPresent = lessonRecoveryDevice().isCareerCompletePresent()
        val step =
            runCareerEndDrainStep(
                alreadyDone = careerEndDrainDone,
                attempts = careerEndDrainAttempts,
                maxAttempts = MAX_CAREER_END_DRAIN_ATTEMPTS,
                screenPresent = screenPresent,
                drain = {
                    MessageLog.i(
                        TAG,
                        "[GRAND_CONCERT] [CAREER_COMPLETE] Draining leftover performance points before career completion " +
                            "(attempt ${careerEndDrainAttempts + 1}/$MAX_CAREER_END_DRAIN_ATTEMPTS).",
                    )
                    val spent = drainLessonsAtCareerComplete()
                    careerEndDrainDone = spent >= 0
                    spent
                },
            )
        careerEndDrainAttempts = step.nextAttempts
        careerEndDrainDone = step.drainDone
        if (!careerEndDrainDone && careerEndDrainAttempts >= MAX_CAREER_END_DRAIN_ATTEMPTS) {
            MessageLog.w(TAG, "[GRAND_CONCERT] [CAREER_COMPLETE] Could not open career-end Lessons after $MAX_CAREER_END_DRAIN_ATTEMPTS attempts; continuing career completion.")
        }
        return step.shouldReturnAndRecheck
    }

    private fun isGrandConcertCareerCompletePresent(): Boolean {
        val bitmap = game.imageUtils.getSourceBitmap()
        val sampler = SparkPixelSampler { x, y -> bitmap.getPixel(x, y) }
        return grandConcertCareerCompleteScreenPresent(sampler, bitmap.width, bitmap.height)
    }

    /**
     * The URA Learn-button template does not exist on the Complete Career screen: open Skills via the screen's own
     * button. Other layouts use the shared entry.
     */
    override fun openCareerEndSkillScreen() {
        stopOnUnsupportedScreen()
        val bitmap = game.imageUtils.getSourceBitmap()
        val sampler = SparkPixelSampler { x, y -> bitmap.getPixel(x, y) }
        if (!grandConcertCareerCompleteScreenPresent(sampler, bitmap.width, bitmap.height)) {
            super.openCareerEndSkillScreen()
            return
        }
        MessageLog.i(TAG, "[GRAND_CONCERT] [CAREER_COMPLETE] Opening the skill screen via the Complete Career layout's Skills button.")
        tap(GrandConcertCareerComplete.SKILLS_X, GrandConcertCareerComplete.SKILLS_Y, ScreenBand.BOTTOM, "gc_career_complete_skills")
    }

    /**
     * Re-reads while the trio is incomplete: the list paints top-down, so an early read returns one card and blanks,
     * which looks like a short offer and once ended a drain with points unspent. Keeps the best attempt so a genuinely
     * short list still proceeds.
     */
    private fun readLessonListSettled(): LessonList? {
        var best: LessonList? = null
        for (attempt in 1..LESSON_LIST_READ_ATTEMPTS) {
            val list = lessonReader.readLessonList(game.imageUtils.getSourceBitmap())
            if (list != null && (best == null || list.cards.count { it.readable } > best!!.cards.count { it.readable })) {
                best = list
            }
            if (best?.complete == true) break
            if (attempt < LESSON_LIST_READ_ATTEMPTS) {
                MessageLog.i(
                    TAG,
                    "[GRAND_CONCERT] [LESSON_READ] Offer incomplete on read $attempt " +
                        "(${best?.cards?.count { it.readable } ?: 0}/3 cards readable); re-reading after a settle wait.",
                )
                game.wait(1.0)
            }
        }
        best?.let { rememberLessonState(it) }
        return best
    }

    /** Remembers the scorer's point-steering inputs from a settled read. Reads only; changes no purchase decision. */
    private fun rememberLessonState(list: LessonList) {
        val readableUnscheduled = list.cards.filter { it.readable && it.scheduled != true }
        val song = readableUnscheduled.filter { it.kind == LessonCardKind.SONG }.minByOrNull { it.cost.total() ?: Int.MAX_VALUE }
        lastOfferHadSong = song != null
        if (song != null) {
            lastSongTargetCost = song.cost
            lastSongTargetTitle = song.title
            MessageLog.i(
                TAG,
                "[GRAND_CONCERT] [LESSON_READ] Point-steering target: \"${song.title}\" " +
                    "cost=${PerformancePointType.entries.joinToString("/") { "${it.displayName.take(2)}${song.cost[it]}" }}",
            )
        }
        lastGateTechniqueCost =
            readableUnscheduled.filter { it.kind == LessonCardKind.TECHNIQUE }.minByOrNull { it.cost.total() ?: Int.MAX_VALUE }?.cost
    }

    /**
     * End-of-career Lessons drain: the guarded spend loop in career-complete scoring with stop line 1 (expiring points
     * have no opportunity cost), then back to Complete Career. Returns lessons learned, or [DRAIN_LIST_NEVER_SEEN] so
     * the caller keeps the drain retryable.
     */
    private fun drainLessonsAtCareerComplete(): Int {
        val recovery = lessonRecoveryDevice()
        val tapped = recovery.tapCareerCompleteLessons()
        val list =
            if (tapped) {
                recovery.waitSeconds(1.5)
                recovery.readLessonList()
            } else {
                null
            }
        val stillOnComplete = list == null && (!tapped || recovery.isCareerCompletePresent())
        when (classifyLessonShopOpenResult(tapDispatched = tapped, listOpened = list != null, stillOnMainScreen = stillOnComplete)) {
            LessonShopVisitOutcome.ROLLBACK_NOT_OPENED -> {
                if (
                    tapped &&
                    confirmLateLessonShopOpen(
                        waitBeforeRecheck = { recovery.waitSeconds(0.5) },
                        isMainScreen = { recovery.isCareerCompletePresent() },
                        isLessonListPresent = { recovery.isLessonListPresent() },
                    )
                ) {
                    MessageLog.w(
                        TAG,
                        "[GRAND_CONCERT] [CAREER_COMPLETE] The Lessons shop finished opening late from Complete Career; closing back before retrying drain.",
                    )
                    recovery.exitLessonShop { recovery.isCareerCompletePresent() }
                } else {
                    MessageLog.w(
                        TAG,
                        "[GRAND_CONCERT] [CAREER_COMPLETE] The Lessons shop did not open from Complete Career (tapped=$tapped); keeping drain retryable.",
                    )
                }
                return DRAIN_LIST_NEVER_SEEN
            }
            LessonShopVisitOutcome.EXIT_UNREADABLE -> {
                // "Did not open" is inferred from an empty read; a missed tap and an unparseable layout need opposite
                // fixes, so capture the frame to tell them apart.
                val shot =
                    try {
                        val filename = "gc_drain_no_lessons_${SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())}"
                        game.imageUtils.saveBitmap(filename = filename, fullRes = true)
                        "$filename.png"
                    } catch (e: Exception) {
                        "unsaved (${e.message})"
                    }
                MessageLog.w(
                    TAG,
                    "[GRAND_CONCERT] [CAREER_COMPLETE] The Lessons list could not be read from the Complete Career screen " +
                        "(tapped ${GrandConcertCareerComplete.LESSONS_X}, ${GrandConcertCareerComplete.LESSONS_Y}); " +
                        "the drain stays retryable. Frame: $shot",
                )
                exitLessonShop { isGrandConcertCareerCompletePresent() }
                return DRAIN_LIST_NEVER_SEEN
            }
            LessonShopVisitOutcome.SPEND_AND_EXIT -> {
                val openedList = requireNotNull(list)
                val context = LessonScoreContext(careerComplete = true, energyPercent = trainee.energy, statPriority = statPriority)
                lessonReader.logLessonList(openedList)
                logLessonScores(openedList, context)
                val outcome =
                    spendVisit(
                        openedList,
                        context,
                        MAX_PURCHASES_CAREER_COMPLETE,
                        GrandConcertPolicy.SPEND_MIN_SCORE_CAREER_COMPLETE,
                        stage = null,
                    )
                exitLessonShop { isGrandConcertCareerCompletePresent() }
                return careerEndDrainResult(outcome.purchases, outcome.abortedOnFailedLearn)
            }
        }
    }

    override fun performTurnStartUpdates(sourceBitmap: Bitmap) {
        super.performTurnStartUpdates(sourceBitmap)
        observe {
            // The base update keeps the previous value when its read fails; only a read counted since the concert began is trusted.
            skillEconomy.closeConcert { if (trainee.skillPointsReads > skillPointsReadsAtConcert) trainee.skillPoints else -1 }
            if (date.dayObserved) {
                skillEconomy.noteTurn(date.day)
                skillEconomy.noteSongTotal(date.day, songsBoughtThisCareer)
            }
        }
    }

    override fun onSkillBought(name: String, spPaid: Int, gold: Boolean) {
        observe { skillEconomy.noteBuy(name, spPaid, date.day.takeIf { date.dayObserved }, gold) }
    }

    override fun onSkillOffered(name: String, price: Int, discountPct: Int, scanComplete: Boolean) {
        observe { skillEconomy.noteSkillOffered(name, price, discountPct, date.day.takeIf { date.dayObserved }, scanComplete) }
    }

    override fun onTrainingEventResolved(title: String, owner: String, option: Int, rewardLines: List<String>) {
        observe { skillEconomy.noteEvent(date.day.takeIf { date.dayObserved }, title, owner, option, rewardLines) }
    }

    /** One `gc_skill_econ` record per career plus its log line. The final skill list is the Details read; its unique level proves that read landed. */
    override fun scenarioCareerEndRecord(fp: String, trainee: String, scenario: String, outcome: String): JSONObject? {
        val detailsRead = this.trainee.uniqueSkillLevel > 0 && this.trainee.ownedSkillNames.isNotEmpty()
        val record =
            skillEconomy.buildRecord(
                timestamp = System.currentTimeMillis(),
                app = BuildConfig.VERSION_NAME,
                fp = fp,
                trainee = trainee,
                scenario = scenario,
                outcome = outcome,
                turn = date.day.takeIf { date.dayObserved },
                launchTransactionId = LaunchTransactionGate.active?.id,
                finalSkills = if (detailsRead) this.trainee.ownedSkillNames.toList() else null,
                uniqueLevel = this.trainee.uniqueSkillLevel,
                skillPtsEnd = this.trainee.skillPoints.takeIf { this.trainee.skillPointsReads > 0 },
                isGold = { game.skillDatabase.getSkillData(it)?.bIsGold == true },
                chainOf = { game.skillDatabase.skillUpgradeChains[it].orEmpty() },
            )
        MessageLog.i(TAG, GrandConcertSkillEconomy.logLine(record))
        return record
    }

    /**
     * Performance-point balances are omitted: they are only read during training-screen analysis, so surfacing them
     * here would fabricate state.
     */
    override fun scenarioStateSnapshot(): ScenarioState {
        return GrandConcertState(
            songsBoughtThisCycle = cycle.songsThisCycle,
            songsBoughtThisCareer = songsBoughtThisCareer,
            lastConcertBoundary = cycle.lastConcertTurn,
        )
    }

    internal fun resetLessonVisitStateForFreshCareer() {
        lessonVisitsThisRun = 0
        lastNoBuyVisitDay = -1
        lastLessonVisitDay = -1
        lessonVisitStateRestored = true
        restoredLessonVisitTrainee = ""
    }

    private fun persistLessonVisitState() {
        observe {
            StartModule.setQueueStateValue(
                game.myContext,
                LESSON_VISIT_STATE_KEY,
                encodeLessonVisitState(
                    visits = lessonVisitsThisRun,
                    lastNoBuyVisitDay = lastNoBuyVisitDay,
                    savedAtMs = System.currentTimeMillis(),
                    trainee = trainee.name.ifBlank { restoredLessonVisitTrainee },
                    lastVisitDay = lastLessonVisitDay,
                ),
            )
        }
    }

    private fun validateRestoredLessonVisitTrainee() {
        val savedTrainee = restoredLessonVisitTrainee
        val currentTrainee = trainee.name.trim()
        if (savedTrainee.isBlank() || currentTrainee.isBlank()) return
        if (shouldClearRestoredLessonVisitForTrainee(savedTrainee, currentTrainee)) {
            lessonVisitsThisRun = 0
            lastNoBuyVisitDay = -1
            lastLessonVisitDay = -1
            restoredLessonVisitTrainee = ""
            observe { clearPersistedLessonVisitState(game.myContext) }
            MessageLog.i(TAG, "[GRAND_CONCERT] [LESSON_READ] Cleared restored lesson visit state after trainee mismatch ($savedTrainee vs $currentTrainee).")
        } else {
            restoredLessonVisitTrainee = ""
        }
    }

    private fun restoreLessonVisitStateIfNeeded() {
        if (lessonVisitStateRestored) return
        if (!date.dayObserved || !date.lastUpdateDayExact) return
        lessonVisitStateRestored = true
        var raw: String? = null
        observe { raw = StartModule.queueStateValue(game.myContext, LESSON_VISIT_STATE_KEY) }
        val restored =
            restoreLessonVisitStateForResume(
                raw = raw,
                freshCareer = game.careerLaunched,
                currentTrainee = trainee.name,
                observedDay = date.day,
            )
        if (restored != null) {
            lessonVisitsThisRun = restored.visits
            lastNoBuyVisitDay = restored.lastNoBuyVisitDay
            lastLessonVisitDay = restored.lastVisitDay
            restoredLessonVisitTrainee = restored.trainee
            validateRestoredLessonVisitTrainee()
            MessageLog.i(
                TAG,
                "[GRAND_CONCERT] [LESSON_READ] Restored lesson visit state on resume: " +
                    "visits=$lessonVisitsThisRun/$MAX_LESSON_VISITS_PER_RUN, lastNoBuyVisitDay=$lastNoBuyVisitDay.",
            )
        } else if (!raw.isNullOrBlank()) {
            observe { clearPersistedLessonVisitState(game.myContext) }
        }
    }

    override fun onAfterTurnStartUpdates() {
        super.onAfterTurnStartUpdates()
        validateRestoredLessonVisitTrainee()
    }

    override fun onCareerReenteredFromLobby() {
        lastNoBuyVisitDay = -1
        if (lessonVisitStateRestored) {
            persistLessonVisitState()
        } else {
            var raw: String? = null
            observe { raw = StartModule.queueStateValue(game.myContext, LESSON_VISIT_STATE_KEY) }
            clearNoBuyDayInPersistedLessonVisitState(raw)?.let { updated ->
                observe { StartModule.setQueueStateValue(game.myContext, LESSON_VISIT_STATE_KEY, updated) }
            }
        }
    }

    /**
     * Per-turn Lesson-shop visit. Any read failure, mismatch, or unexpected screen aborts without another tap; the
     * shop's own Back is the way out. Bounded by [MAX_LESSON_VISITS_PER_RUN] and [MAX_PURCHASES_PER_VISIT].
     */
    override fun onBeforeMainScreenUpdate() {
        stopOnUnsupportedScreen()
        validateRestoredLessonVisitTrainee()
        if (lessonVisitsThisRun >= MAX_LESSON_VISITS_PER_RUN) return
        if (!bHasCheckedDateThisTurn || !date.dayObserved || !date.lastUpdateSucceeded || cycle.hasPendingAdvance()) {
            if (updateDate(isOnMainScreen = true)) {
                pendingPreUpdateDateChange = true
            }
            if (date.lastUpdateSucceeded) {
                bPreHookDateReadFresh = true
            }
        }
        syncCycleToDate()
        restoreLessonVisitStateIfNeeded()
        validateRestoredLessonVisitTrainee()
        if (lessonVisitsThisRun >= MAX_LESSON_VISITS_PER_RUN) return
        val visitDay = cycle.visitTurn(date.day)
        if (
            !shouldOpenLessonShopForDate(
                date.dayObserved,
                date.lastUpdateDayExact,
                date.lastUpdateSucceeded,
                visitDay,
                lastNoBuyVisitDay,
                lessonVisitsThisRun,
                MAX_LESSON_VISITS_PER_RUN,
                lastVisitedDay = lastLessonVisitDay,
                observedDay = date.day,
                pendingTurnAdvance = cycle.hasPendingAdvance(),
            )
        ) {
            return
        }

        gateLessonShopWithTurnStops(
            dateReadFresh = date.lastUpdateSucceeded,
            checkTurnStops = { checkConfiguredTurnStops(dateReadFresh = date.lastUpdateSucceeded) },
        ) {
            val careerBitmap = game.imageUtils.getSourceBitmap()
            val sampler = SparkPixelSampler { x, y -> careerBitmap.getPixel(x, y) }
            val slot = grandConcertLessonSlotState(sampler, careerBitmap.width, careerBitmap.height)
            if (slot != LessonSlotState.UNLOCKED && slot != LessonSlotState.UNLOCKED_SCHEDULED) {
                return
            }

            val prevVisits = lessonVisitsThisRun
            val prevLessonVisitDay = lastLessonVisitDay
            lessonVisitsThisRun++
            lastLessonVisitDay = visitDay
            persistLessonVisitState()
            MessageLog.i(
                TAG,
                "[GRAND_CONCERT] [LESSON_READ] Lessons button state=$slot; opening shop for visit " +
                    "$lessonVisitsThisRun/$MAX_LESSON_VISITS_PER_RUN on turn $visitDay.",
            )
            val rollbackVisit: () -> Unit = {
                lessonVisitsThisRun = prevVisits
                lastLessonVisitDay = prevLessonVisitDay
                persistLessonVisitState()
            }
            val tapped =
                runLessonShopTapWithPreDispatchRollback(
                    dispatchTap = { tapWithoutWait(GrandConcertTheme.LESSON_SLOT_X, GrandConcertTheme.LESSON_SLOT_Y, ScreenBand.BOTTOM, "gc_open_lessons") },
                    afterDispatch = {
                        game.wait(0.20)
                        game.waitForLoading()
                    },
                    rollback = rollbackVisit,
                )
            val list =
                if (tapped) {
                    game.wait(1.0)
                    readLessonListSettled()
                } else {
                    null
                }
            when (
                classifyLessonShopOpenResult(
                    tapDispatched = tapped,
                    listOpened = list != null,
                    stillOnMainScreen = list == null && (!tapped || checkMainScreen()),
                )
            ) {
                LessonShopVisitOutcome.SPEND_AND_EXIT -> {
                    val context = buildLessonContext(visitDay)
                    lessonReader.logLessonList(list!!)
                    logLessonScores(list, context)
                    val stage = if (visitDay > 1) CONCERT_TURNS.count { it < visitDay } + 1 else null
                    spendVisit(list, context, MAX_PURCHASES_PER_VISIT, GrandConcertPolicy.SPEND_MIN_SCORE, stage)
                    // spendVisit() already loops through restocked offers inside this single visit (up to MAX_PURCHASES_PER_VISIT),
                    // so close this turn unconditionally rather than reopening after mid-turn dialogs or a Stop/Start resume.
                    lastNoBuyVisitDay = visitDay
                    lastLessonVisitDay = visitDay
                    persistLessonVisitState()
                    exitLessonShop()
                }
                LessonShopVisitOutcome.ROLLBACK_NOT_OPENED -> {
                    if (
                        tapped &&
                        confirmLateLessonShopOpen(
                            waitBeforeRecheck = { game.wait(0.5) },
                            isMainScreen = { checkMainScreen() },
                            isLessonListPresent = { isGrandConcertLessonListPresent() },
                        )
                    ) {
                        MessageLog.w(TAG, "[GRAND_CONCERT] [LESSON_READ] Lesson shop finished opening after initial read window; closing back to the career screen.")
                        exitLessonShop()
                    } else {
                        rollbackVisit()
                        MessageLog.w(TAG, "[GRAND_CONCERT] [LESSON_READ] Lesson shop did not open (tapped=$tapped); rolled back visit count for turn $visitDay.")
                    }
                }
                LessonShopVisitOutcome.EXIT_UNREADABLE -> {
                    MessageLog.w(TAG, "[GRAND_CONCERT] [LESSON_READ] Lesson list did not open or was unreadable; clawing back to the career screen.")
                    exitLessonShop()
                }
            }
        }
    }

    /** A date read past a concert proves it was performed; covers an escort that did not see the concert finish. */
    private fun syncCycleToDate() {
        cycle.syncToDate(date.day)?.let { MessageLog.i(TAG, "[GRAND_CONCERT] [LESSON_BUY] New concert cycle (turn ${date.day}); song counter reset.") }
    }

    private fun buildLessonContext(turn: Int): LessonScoreContext {
        // turn<=1 means the date is not read yet (a real turn 1 cannot reach the shop): score without turn context, not
        // as pre-1st-concert, which inflated a song to 365.
        if (turn <= 1) {
            return LessonScoreContext(songsLearnedThisCycle = cycle.songsThisCycle, energyPercent = trainee.energy, statPriority = statPriority)
        }
        val turnsUntilConcert = GrandConcertCycle.turnsUntilConcert(turn)
        val segment =
            when {
                turn <= 24 -> ConcertSegment.BEFORE_PROMO_1
                turn <= 36 -> ConcertSegment.BEFORE_PROMO_2
                turn <= 48 -> ConcertSegment.BEFORE_PROMO_3
                turn <= 60 -> ConcertSegment.BEFORE_PROMO_4
                else -> ConcertSegment.BEFORE_GRAND
            }
        return LessonScoreContext(
            songsLearnedThisCycle = cycle.songsThisCycle,
            cycleSongTarget = GrandConcertPolicy.songTargetForCycle(CONCERT_TURNS.count { it < turn }),
            turnsUntilConcert = turnsUntilConcert,
            turnsAfterNextConcert = turnsUntilConcert?.let { (CAREER_END_TURN - (turn + it)).coerceAtLeast(0) },
            segment = segment,
            energyPercent = trainee.energy,
            statPriority = statPriority,
        )
    }

    /**
     * Point-economy context for the training scorer: caps from concerts performed (200 base, +50 each,
     * research-confirmed, never OCR'd) and the per-type deficit toward the cheapest song. A type with an unreadable
     * balance or cost is omitted so the scorer never biases on a guess.
     */
    override fun grandConcertPointContext(balances: Map<PerformancePointType, Int?>?): GrandConcertPointContext? {
        syncCycleToDate()
        val day = date.day
        if (!date.dayObserved) return null
        val concertsPassed = CONCERT_TURNS.count { it < day }
        val caps = PerformancePointType.entries.associateWith { 200 + 50 * concertsPassed }
        val balancesMap = balances ?: emptyMap()
        val expectedSongsByNow = GrandConcertPolicy.PURCHASED_SONG_TARGETS.take(concertsPassed).sum()

        // The current-song-only demand went blind in technique-gate phases and did not prepare for the next song when
        // behind cadence. The lookahead is one step (cheapest unpurchased song in the stage catalog), only while
        // behind.
        val behindTotal = songsBoughtThisCareer < expectedSongsByNow
        val nextSongCost =
            if (behindTotal) {
                // Exclude the current target while it is on offer (still "unpurchased" until bought) so the lookahead
                // does not double-count it; in a gate phase the stale target may be the next song.
                val excludeCurrent = lastSongTargetTitle.takeIf { lastOfferHadSong }
                GrandConcertSongCatalog.cheapestUnpurchasedInStage(concertsPassed + 1, purchasedSongTitles, excludeCurrent)?.cost
            } else {
                null
            }
        val demand =
            GrandConcertPointDemand.merge(
                currentSongCost = lastSongTargetCost,
                gateTechniqueCost = lastGateTechniqueCost,
                offerHadSong = lastOfferHadSong,
                nextSongCost = nextSongCost,
                balances = balancesMap,
            )

        return GrandConcertPointContext(
            balances = balancesMap,
            caps = caps,
            deficit = demand.deficit,
            songsBoughtThisCycle = cycle.songsThisCycle,
            purchasedFloor = GrandConcertPolicy.songTargetForCycle(concertsPassed),
            // The concert turn's training pays out after that concert, so the scorer counts down to the one after it.
            turnsUntilConcert = CONCERT_TURNS.firstOrNull { it > day }?.let { it - day },
            songTargetTitle = lastSongTargetTitle,
            songsBoughtThisCareer = songsBoughtThisCareer,
            // Cadence total a healthy run has by the start of this cycle; behind it, the bias stays armed after the
            // cycle floor is met.
            expectedSongsByNow = expectedSongsByNow,
            currentSongDemand = demand.currentSongDemand,
            gateTechniqueDemand = demand.gateTechniqueDemand,
            nextSongDemand = demand.nextSongDemand,
        )
    }

    /**
     * A fan requirement may yield to a training turn while the remaining race turns still cover every unmet goal and gate
     * on a conservative payout ([GrandConcertFanPressure.capacityCheck]); anything unknown races. Only the fan arm is
     * eligible; [GC_FAN] logs the snapshot and decision every turn.
     */
    override fun considerFanRaceDeferral(): Boolean {
        if (!racing.hasFanRequirement || racing.hasTrophyRequirement || racing.hasInsufficientGoalRacePtsRequirement) return false
        val concertBehindPace = grandConcertPointContext(null)?.behindPace ?: false
        recordFanPressurePayout()
        val paidLow = GrandConcertFanPressure.payoutsBelowAssumption(fanPressureRacePayouts)
        fanPayoutsBelowAssumption = paidLow

        val snapshot = GrandConcertFanPressure.evaluate(fanFacts, trainee.name, date.day, trainee.fans)
        lastFanSnapshot = snapshot
        val check = fanCapacityCheck()
        val decision = GrandConcertFanPolicy.decide(fanRequirementActive = true, check, paidLow)
        MessageLog.i(TAG, GrandConcertFanPressure.telemetryLine(snapshot, check, concertBehindPace, decision, paidLow, rearmed = fanRequirementRearmedTurn == date.day))
        if (GrandConcertFanPolicy.forcesRace(decision) && fanPressureRaceTurn == null) {
            fanPressureRaceTurn = date.day
            fansBeforeFanPressureRace = trainee.fans
            assumedFanPressurePayout = check.todayCapacity
        }
        return decision == GrandConcertFanPolicy.FanRaceDecision.DEFER_TO_TRAINING
    }

    /**
     * Records the last forced race's payout against its assumed capacity once this turn's fans are re-read; a later or
     * stale read would mix in other races. Main thread only: the turn-start re-arm reads [fanPayoutsBelowAssumption].
     */
    private fun recordFanPressurePayout() {
        val raceTurn = fanPressureRaceTurn ?: return
        if (date.day == raceTurn || (date.day == raceTurn + 1 && bNeedToCheckFans)) return
        if (date.day == raceTurn + 1 && assumedFanPressurePayout > 0.0) {
            fanPressureRacePayouts.addLast(trainee.fans - fansBeforeFanPressureRace to assumedFanPressurePayout)
            if (fanPressureRacePayouts.size > 2) fanPressureRacePayouts.removeFirst()
        }
        fanPressureRaceTurn = null
    }

    /** Capacity of every unmet fan requirement from the race data and the trainee's aptitudes; fails safe while aptitudes are unread. */
    private fun fanCapacityCheck(): GrandConcertFanPressure.CapacityCheck {
        if (debutFans == null && date.day in 13..14 && !bNeedToCheckFans && trainee.fans > 1) debutFans = trainee.fans
        val fanBonus = GrandConcertFanPressure.fanBonus(debutFans)
        val check =
            if (!trainee.bHasUpdatedAptitudes) {
                GrandConcertFanPressure.CapacityCheck.failSafe(date.day, "aptitudes-unread", fanBonus)
            } else {
                val rows =
                    racing.raceCalendar.groupBy({ it.turnNumber }) {
                        GrandConcertFanPressure.RaceRow(it.grade, it.fans, racing.worstRaceAptitude(it))
                    }
                GrandConcertFanPressure.capacityCheck(fanFacts, trainee.name, date.day, trainee.fans, rows, fanBonus)
            }
        lastCapacityCheck = check
        return check
    }

    /** The fan snapshot the last [considerFanRaceDeferral] decided on, kept so the race line names that turn's target and not an older one. */
    private var lastFanSnapshot: GrandConcertFanPressure.Snapshot? = null

    /** A turn that raced without the fan check (a popup or Force Racing) reads the same pure snapshot from the facts now. */
    override fun fanRaceReasonForLine(): String {
        val snapshot = lastFanSnapshot?.takeIf { it.currentTurn == date.day } ?: GrandConcertFanPressure.evaluate(fanFacts, trainee.name, date.day, trainee.fans)
        val binding = (lastCapacityCheck?.takeIf { it.turn == date.day } ?: fanCapacityCheck()).binding
        val laterShortfall = binding?.takeIf { !it.hasSlack && it.requirement.turn != snapshot.effectiveTurn }?.let { it.deficit to it.requirement.turn }
        return Racing.plainFanSnapshotReason(snapshot, laterShortfall)
    }

    /**
     * Fan requirement from the committed route facts, not the dead race_criteria_fans template: the earliest
     * goal-or-gate period at or after this turn, active while its threshold is unmet, or re-armed when a later
     * requirement has lost its slack. No screen reads.
     */
    override fun currentFanRequirementFromScenarioFacts(): GrandConcertFanRequirement.Result {
        val scope = GrandConcertFanRequirement.evaluate(fanFacts, trainee.name, date.day, trainee.fans)
        if (scope !is GrandConcertFanRequirement.Result.Inactive) return scope
        val result = GrandConcertFanRequirement.rearm(scope, fanCapacityCheck(), fanPayoutsBelowAssumption)
        if (result is GrandConcertFanRequirement.Result.Active) fanRequirementRearmedTurn = date.day
        return result
    }

    /**
     * Greedy spend loop with a stop rule over an open lesson list. Two concert protections precede the greedy pick:
     * [GrandConcertPolicy.chooseSongFirst] under the three-song floor, and the technique reserve
     * [GrandConcertPolicy.TECH_RESERVE_TOTAL] while a concert remains. [stage] is the concert cycle (1-5) whose songs the next trio can
     * draw, or null when the turn is unknown.
     */
    private fun spendVisit(initialList: LessonList, initialContext: LessonScoreContext, maxPurchases: Int, minScore: Int, stage: Int?): SpendVisitOutcome {
        var purchases = 0
        var gateAdvances = 0
        var abortedOnFailedLearn = false
        var list = initialList
        var context = initialContext
        while (purchases < maxPurchases) {
            // Pre-concert hold: with the Great Success songs secured on the concert turn, a purchase is a net loss: an unbought
            // revealed song survives as the next cycle's first credit, a purchase refreshes the trio away, and technique progress
            // resets at the concert. Checked each iteration so securing the 3rd song mid-visit stops immediately.
            if (shouldHoldPreConcert(context)) {
                val action = if (purchases == 0) "this visit buys nothing" else "ending this visit"
                MessageLog.i(
                    TAG,
                    "[GRAND_CONCERT] [LESSON_BUY] Pre-concert hold: ${context.songsLearnedThisCycle} song(s) secured and the concert " +
                        "is this turn, so $action (a revealed song carries across the concert; a purchase would " +
                        "refresh it away).",
                )
                break
            }
            // A partially readable offer does not veto the visit: affordability is proven per card.
            if (!list.complete) {
                MessageLog.i(
                    TAG,
                    "[GRAND_CONCERT] [LESSON_BUY] Offer partially readable; considering only the readable cards.",
                )
            }
            val report = GrandConcertPolicy.describeLessonOffer(list, HypeTier.UNKNOWN, context)
            val urgent =
                (context.songsLearnedThisCycle ?: 0) < GrandConcertPolicy.GREAT_SUCCESS_SONG_FLOOR.value &&
                    (context.turnsUntilConcert ?: Int.MAX_VALUE) <= 5
            val reserveActive = !context.careerComplete && context.turnsUntilConcert != null
            var gateAdvance = false
            val cycleTarget = context.cycleSongTarget ?: GrandConcertPolicy.GREAT_SUCCESS_SONG_FLOOR.value
            val songPick = GrandConcertPolicy.chooseSongFirst(report, context.songsLearnedThisCycle, cycleTarget, list.balances.total())
            if (songPick != null) {
                val milestone = (context.songsLearnedThisCycle ?: 0) >= GrandConcertPolicy.GREAT_SUCCESS_SONG_FLOOR.value
                MessageLog.i(
                    TAG,
                    "[GRAND_CONCERT] [LESSON_BUY] Song-first: ${context.songsLearnedThisCycle}/$cycleTarget new songs this cycle" +
                        (if (milestone) " (milestone extra; the technique reserve stays intact)" else "") +
                        ", so \"${songPick.title}\" is bought regardless of its score (${songPick.score}).",
                )
            }
            val nextSongCosts = GrandConcertPolicy.nextSongCosts(list, stage, purchasedSongTitles)
            val songTargetCost = nextSongCosts.minByOrNull { it.total() ?: Int.MAX_VALUE }
            var pick = songPick
            if (pick == null) {
                pick =
                    GrandConcertPolicy.chooseSpend(
                        report,
                        minScore,
                        list.balances.total(),
                        reserveActive,
                        songTargetCost = songTargetCost,
                        balances = list.balances,
                        nextSongCosts = nextSongCosts,
                    )
                logSparedTypes(pick, GrandConcertPolicy.chooseSpend(report, minScore, list.balances.total(), reserveActive, songTargetCost, list.balances))
            }
            if (pick == null) {
                pick =
                    GrandConcertPolicy.chooseGateAdvance(
                        report,
                        minScore,
                        urgent,
                        totalBalance = list.balances.total(),
                        reserveActive = reserveActive,
                        songTargetCost = songTargetCost,
                        balances = list.balances,
                        nextSongCosts = nextSongCosts,
                    )
                gateAdvance = pick != null
                logSparedTypes(
                    pick,
                    GrandConcertPolicy.chooseGateAdvance(report, minScore, urgent, list.balances.total(), reserveActive, songTargetCost, list.balances),
                )
            }
            if (pick == null) {
                MessageLog.i(
                    TAG,
                    "[GRAND_CONCERT] [LESSON_BUY] Stop rule: no affordable offer at or above score $minScore and no gate advance " +
                        "(${report.ranked.joinToString { "\"${it.title}\" s=${it.score} a=${it.affordable}" }}).",
                )
                break
            }
            if (gateAdvance) {
                MessageLog.i(
                    TAG,
                    "[GRAND_CONCERT] [LESSON_BUY] Gate advance: no song offered and nothing clears $minScore, so buying the " +
                        "cheapest technique to keep the song gate moving.",
                )
            }
            val intended = list.cards.first { it.slot == pick.slot }
            if (!attemptLearn(intended, pick.score)) {
                abortedOnFailedLearn = true
                break
            }
            purchases++
            if (gateAdvance) gateAdvances++
            if (intended.kind == LessonCardKind.SONG) {
                cycle.noteSongBought()
                songsBoughtThisCareer++
                intended.title?.let { purchasedSongTitles.add(it) }
                context = contextAfterSongBought(context, cycle.songsThisCycle)
            }

            game.wait(1.2)
            // Re-read through the settle loop: the list repaints top-down after a buy, and a single early read ended a
            // career-end drain after one purchase.
            val next = readLessonListSettled()
            if (next == null) {
                MessageLog.w(TAG, "[GRAND_CONCERT] [LESSON_BUY] The list did not return after learning; ending the visit.")
                break
            }
            verifyReceipt(list, intended, next)
            lessonReader.logLessonList(next)
            logLessonScores(next, context)
            list = next
        }
        if (purchases > 0) {
            MessageLog.i(TAG, "[GRAND_CONCERT] [LESSON_BUY] Learned $purchases lesson(s) this visit.")
        }
        return SpendVisitOutcome(purchases, gateAdvances, abortedOnFailedLearn)
    }

    private data class SpendVisitOutcome(val purchases: Int, val gateAdvances: Int, val abortedOnFailedLearn: Boolean = false)

    /** Names the technique the score or cost order would have bought when sparing the next song's types changed the pick. */
    private fun logSparedTypes(pick: LessonOfferLine?, byOrder: LessonOfferLine?) {
        if (pick == null || byOrder == null || pick.slot == byOrder.slot) return
        MessageLog.i(TAG, "[GRAND_CONCERT] [LESSON_BUY] Sparing the next song's point types: \"${pick.title}\" instead of \"${byOrder.title}\".")
    }

    override fun resolveParsedDateDay(parsedDay: Int, exact: Boolean): Int = preDebutTracker.resolveParsedDay(parsedDay, exact)

    override fun isInexactPreDebutTurnReliableForStop(): Boolean = preDebutTracker.isFreshTrackedTurn()

    /** The visit hook runs before this read: a step that moved the turn since the last read means the hook saw the previous turn's date. */
    override fun updateDate(isOnMainScreen: Boolean): Boolean {
        val prevDay = date.day
        val prevObserved = date.dayObserved
        val superChanged = super.updateDate(isOnMainScreen)
        val changed = preDebutTracker.onDateRead(date, prevDay, prevObserved, superChanged)
        if (preDebutTracker.active && changed) {
            if (preDebutTracker.isFreshTrackedTurn()) {
                MessageLog.i(TAG, "[GRAND_CONCERT] [PRE_DEBUT] Pre-debut date read has no turn counter; tracking internal $date.")
            } else {
                MessageLog.i(TAG, "[GRAND_CONCERT] [PRE_DEBUT] Resumed pre-debut date read has no turn counter; staying in pre-debut until an exact date read.")
            }
        }
        if (date.lastUpdateSucceeded) {
            cycle.noteDateRead()
        }
        if (shouldClampLessonVisitMarks(date.lastUpdateSucceeded, date.lastUpdateDayExact)) {
            lastNoBuyVisitDay = cycle.noBuyMarkAfterDateRead(lastNoBuyVisitDay, date.day)
            lastLessonVisitDay = cycle.noBuyMarkAfterDateRead(lastLessonVisitDay, date.day)
        }
        return changed
    }

    // The turn is marked from each step whose result says the turn moved, also outside executeAction (a race day, a mood recovery).

    override fun checkInjury(sourceBitmap: Bitmap?): Boolean = cycle.trackStep(date.day, { it && bInfirmaryVisitUsedTurn }) { super.checkInjury(sourceBitmap) }

    override fun handleRaceEvents(isScheduledRace: Boolean): Boolean = cycle.trackStep(date.day, { it }) { super.handleRaceEvents(isScheduledRace) }

    override fun handleRaceEventFallback(): RaceFallbackOutcome = cycle.trackStep(date.day, { it.turnAdvanced }) { super.handleRaceEventFallback() }

    override fun recoverEnergy(sourceBitmap: Bitmap?): Boolean =
        cycle.trackStep(date.day, { it }, authoritative = true) { super.recoverEnergy(sourceBitmap) }

    override fun recoverMood(sourceBitmap: Bitmap?, targetMood: Mood): Boolean =
        cycle.trackStep(date.day, { it }, authoritative = true) { super.recoverMood(sourceBitmap, targetMood) }

    override fun handleRecreationDate(recoverMoodIfCompleted: Boolean, allowFinalOuting: Boolean, doDateRecreation: Boolean): Boolean =
        cycle.trackStep(date.day, { it }) { super.handleRecreationDate(recoverMoodIfCompleted, allowFinalOuting, doDateRecreation) }

    override fun executeAction(action: MainScreenAction, bIsScheduledRaceDay: Boolean): Boolean =
        cycle.trackStep(date.day, { it && action == MainScreenAction.TRAIN && bLastTrainingTurnAdvanced }) { super.executeAction(action, bIsScheduledRaceDay) }

    override fun onRecoveryDialogCompletedTurn(dialogName: String) {
        super.onRecoveryDialogCompletedTurn(dialogName)
        cycle.noteTurnAdvanced(cycle.visitTurn(date.day))
    }

    /**
     * Tap the card, verify the confirmation dialog names exactly the intended card, and only then tap Learn. Every
     * other outcome cancels, so a mis-tap or mis-read costs at most a Cancel.
     */
    private fun attemptLearn(intended: LessonListCard, score: Int): Boolean {
        MessageLog.i(
            TAG,
            "[GRAND_CONCERT] [LESSON_BUY] Attempting slot ${intended.slot} \"${intended.title}\" (${intended.kind}, score=$score).",
        )
        tap(540, GrandConcertLessonGeometry.CARD_HEADER_YS[intended.slot] + 120, ScreenBand.MIDDLE, "gc_lesson_card")
        game.wait(1.0)

        var confirmation = lessonReader.readConfirmation(game.imageUtils.getSourceBitmap())
        if (confirmation == null) {
            game.wait(0.8)
            confirmation = lessonReader.readConfirmation(game.imageUtils.getSourceBitmap())
        }
        if (confirmation == null) {
            MessageLog.w(TAG, "[GRAND_CONCERT] [LESSON_BUY] No confirmation dialog appeared; aborting the attempt without further taps.")
            return false
        }
        if (confirmation.isSchedule) {
            MessageLog.w(TAG, "[GRAND_CONCERT] [LESSON_BUY] Got the SCHEDULE dialog (card not affordable after all); cancelling.")
            tapCancel()
            return false
        }
        val verdict = confirmation.verifyAgainst(intended)
        if (verdict != LearnVerdict.EXACT_MATCH) {
            MessageLog.w(
                TAG,
                "[GRAND_CONCERT] [LESSON_BUY] Verification $verdict: dialog says \"${confirmation.title}\"/${confirmation.kind}, " +
                    "intended \"${intended.title}\"/${intended.kind}; cancelling.",
            )
            tapCancel()
            return false
        }

        tap(GrandConcertLessonGeometry.CONFIRM_AFFIRMATIVE_X, GrandConcertLessonGeometry.CONFIRM_AFFIRMATIVE_Y, ScreenBand.DIALOG, "gc_lesson_learn")
        game.wait(1.6)
        val after = game.imageUtils.getSourceBitmap()
        val stillUp = grandConcertDialogHeaderPresent(SparkPixelSampler { x, y -> after.getPixel(x, y) }, after.width, after.height)
        if (stillUp) {
            MessageLog.w(TAG, "[GRAND_CONCERT] [LESSON_BUY] The dialog is still up after Learn; not tapping again this visit.")
            return false
        }
        MessageLog.i(TAG, "[GRAND_CONCERT] [LESSON_BUY] Learned \"${intended.title}\".")
        observe { skillEconomy.noteLesson(date.day.takeIf { date.dayObserved }, intended.title.orEmpty(), intended.kind.name) }
        return true
    }

    private fun tapCancel() {
        tap(GrandConcertLessonGeometry.CONFIRM_CANCEL_X, GrandConcertLessonGeometry.CONFIRM_CANCEL_Y, ScreenBand.DIALOG, "gc_lesson_cancel")
        game.wait(0.8)
    }

    /**
     * Purchase receipt: where before, cost, and after all read, before minus cost must equal after. A mismatch is
     * logged, never acted on, so OCR noise cannot poison a verified purchase.
     */
    private fun verifyReceipt(before: LessonList, bought: LessonListCard, after: LessonList) {
        for (type in PerformancePointType.entries) {
            val b = before.balances[type] ?: continue
            val c = bought.cost[type] ?: continue
            val a = after.balances[type] ?: continue
            if (b - c != a) {
                MessageLog.w(
                    TAG,
                    "[GRAND_CONCERT] [LESSON_BUY] Receipt mismatch on ${type.displayName}: $b - $c != $a " +
                        "(an OCR misread or an unexpected spend).",
                )
            }
        }
    }

    /**
     * Returns to the career screen from the Lesson list without spending: the list's Back, then generic
     * Back/Cancel/Close (none confirm a learn or schedule).
     */
    private fun exitLessonShop(isReturned: () -> Boolean = ::checkMainScreen) {
        tap(GrandConcertLessonGeometry.LIST_BACK_X, GrandConcertLessonGeometry.LIST_BACK_Y, ScreenBand.BOTTOM, "gc_lesson_back")
        game.wait(1.0)
        if (isReturned()) return
        ButtonCancel.click(game.imageUtils)
        game.wait(0.5)
        ButtonBack.click(game.imageUtils)
        game.wait(0.5)
        ButtonClose.click(game.imageUtils)
        game.wait(0.5)
    }

    private fun isGrandConcertLessonListPresent(): Boolean {
        val bitmap = game.imageUtils.getSourceBitmap()
        val sampler = SparkPixelSampler { x, y -> bitmap.getPixel(x, y) }
        return grandConcertLessonListPresent(sampler, bitmap.width, bitmap.height)
    }

    /** A point measured on 1080x1920, tapped where its band puts it on this screen. */
    private fun tap(
        x: Int,
        y: Int,
        band: ScreenBand,
        label: String,
    ) = game.tapCoordinate(x.toDouble(), gameY(y.toDouble(), band, CanonicalScreen.width, CanonicalScreen.height), label)

    private fun tapWithoutWait(
        x: Int,
        y: Int,
        band: ScreenBand,
        label: String,
    ) = game.tapCoordinate(x.toDouble(), gameY(y.toDouble(), band, CanonicalScreen.width, CanonicalScreen.height), label, ignoreWaiting = true)

    private fun logLessonScores(list: LessonList, context: LessonScoreContext) {
        val report = GrandConcertPolicy.describeLessonOffer(list, HypeTier.UNKNOWN, context)
        report.ranked.forEach { line ->
            val costText =
                line.rawCost?.let { c ->
                    PerformancePointType.entries.joinToString(",") { "${it.displayName.take(2)}:${c[it] ?: "?"}" }
                } ?: "unreadable"
            MessageLog.i(
                TAG,
                "[GRAND_CONCERT] [LESSON_SCORE] #${line.slot} \"${line.title}\" ${line.kind} score=${line.score} " +
                    "affordable=${line.affordable ?: "unknown"}${if (line.scheduled) " scheduled" else ""} " +
                    "cost=$costText costTotal=${line.rawCostTotal ?: "?"}",
            )
        }
        report.notes.forEach { MessageLog.i(TAG, "[GRAND_CONCERT] [LESSON_SCORE] note: $it") }
        report.missingEvidence.forEach { MessageLog.w(TAG, "[GRAND_CONCERT] [LESSON_SCORE] missing: $it") }
    }

    internal data class CareerEndDrainStepResult(
        val shouldReturnAndRecheck: Boolean,
        val drainDone: Boolean,
        val nextAttempts: Int,
    )

    internal enum class LessonShopVisitOutcome {
        ROLLBACK_NOT_OPENED,
        EXIT_UNREADABLE,
        SPEND_AND_EXIT,
    }

    companion object {
        /**
         * The five concert turns (Junior Late Dec through Senior Late Dec); JP_CONFIRMED spacing corroborated by live
         * careers.
         */
        private val CONCERT_TURNS = listOf(24, 36, 48, 60, 72)

        /** Final career turn (runway estimate, last-turn skill spend): GameDate runs 1-72 plus the 73-75 finale season. */
        internal const val CAREER_END_TURN = 75

        /** How many times a lesson-list read is retried while the trio is still incomplete. */
        private const val LESSON_LIST_READ_ATTEMPTS = 3

        /**
         * Runaway guard on shop visits per run (40 proved too tight live; the per-turn no-buy gate keeps the normal
         * rate near one per turn).
         */
        private const val MAX_LESSON_VISITS_PER_RUN = 120

        /** Per-visit purchase bound for the mid-career loop. */
        private const val MAX_PURCHASES_PER_VISIT = 4

        /**
         * Purchase bound for the career-end drain, sized for the worst observed leftover (227 of one type funds nine
         * cheap techniques); a runaway backstop.
         */
        private const val MAX_PURCHASES_CAREER_COMPLETE = 30

        /**
         * [drainLessonsAtCareerComplete] sentinel: the list never appeared, so the caller must keep the drain
         * retryable.
         */
        private const val DRAIN_LIST_NEVER_SEEN = -1

        /** Escort loop budget: playback plus a handful of result screens fits well inside this. */
        private const val MAX_ESCORT_TICKS = 40

        private const val MAX_PLAYBACK_MENU_TAPS = 3

        /**
         * Escort re-entries per pending concert before handing over: a preserved career blocks the single career slot,
         * so a give-up once left a queue dead for hours.
         */
        private const val MAX_CONCERT_ESCORT_ATTEMPTS = 3

        /** Settle time between escort attempts, so a mid-animation frame is not re-read instantly. */
        private const val CONCERT_ESCORT_RETRY_WAIT = 3.0

        /**
         * The turn is only read on the career screen, so a concert-pending screen still shows the turn before it: 23/24 for the 1st
         * concert, 59/60 for the 4th, 71/72 for the finale. Anything past the 4th concert's turn, or unread, may be the finale.
         */
        fun finaleCannotBeRuledOut(
            dayObserved: Boolean,
            day: Int,
        ): Boolean = !dayObserved || day !in 2..CONCERT_TURNS[CONCERT_TURNS.size - 2]

        /**
         * True when the mid-career Lesson shop may open on this tick. Requires a fresh, exact date
         * read (blocking inferred pre-debut Turn 12 reads, unreadable dates, and stale pre-recovery
         * dates) and enforces the per-run cap and same-turn no-buy guard. Career-complete draining
         * ([drainLessonsAtCareerComplete]) intentionally runs on the dateless Complete Career
         * screen without calling this gate.
         */
        internal fun shouldOpenLessonShopForDate(
            dayObserved: Boolean,
            dayExact: Boolean,
            dateReadFresh: Boolean,
            visitDay: Int,
            lastNoBuyVisitDay: Int,
            visitsThisRun: Int,
            maxVisits: Int = MAX_LESSON_VISITS_PER_RUN,
            lastVisitedDay: Int = lastNoBuyVisitDay,
            observedDay: Int = visitDay,
            pendingTurnAdvance: Boolean = false,
        ): Boolean =
            dayObserved &&
                dayExact &&
                dateReadFresh &&
                !pendingTurnAdvance &&
                visitDay == observedDay &&
                visitsThisRun < maxVisits &&
                !(visitDay > 1 && (visitDay == lastNoBuyVisitDay || visitDay == lastVisitedDay))

        /** Convenience for callers that only have the raw settings string. */
        fun isGrandConcert(scenario: String?): Boolean = GrandConcertScenario.matches(scenario)

        /** True on the concert turn once the Great Success song floor is secured, so any further purchase refreshes away a carry-over song. */
        internal fun shouldHoldPreConcert(context: LessonScoreContext): Boolean =
            !context.careerComplete &&
                (context.songsLearnedThisCycle ?: 0) >= GrandConcertPolicy.GREAT_SUCCESS_SONG_FLOOR.value &&
                (context.turnsUntilConcert ?: Int.MAX_VALUE) <= 0

        /** Advances [LessonScoreContext.songsLearnedThisCycle] after a mid-visit song buy so later iterations see live cycle progress. */
        internal fun contextAfterSongBought(
            context: LessonScoreContext,
            songsThisCycle: Int,
        ): LessonScoreContext =
            if (context.careerComplete || context.songsLearnedThisCycle == null) {
                context
            } else {
                context.copy(songsLearnedThisCycle = songsThisCycle)
            }

        /** Same 24-hour freshness window as saved queue state so a stale lesson-visit record never leaks across days. */
        internal const val LESSON_VISIT_STATE_KEY = "grandConcertLessonVisitState"
        internal const val LESSON_VISIT_STATE_MAX_AGE_MS: Long = 24 * 60 * 60 * 1000L

        internal data class LessonVisitState(
            val visits: Int,
            val lastNoBuyVisitDay: Int,
            val savedAtMs: Long,
            val trainee: String,
            val lastVisitDay: Int = lastNoBuyVisitDay,
        )

        internal fun encodeLessonVisitState(
            visits: Int,
            lastNoBuyVisitDay: Int,
            savedAtMs: Long,
            trainee: String,
            lastVisitDay: Int = lastNoBuyVisitDay,
        ): String {
            val cleanTrainee = trainee.replace('|', ' ').replace('\n', ' ').replace('\r', ' ').trim()
            return "${visits.coerceAtLeast(0)}|$lastNoBuyVisitDay|$savedAtMs|$lastVisitDay|$cleanTrainee"
        }

        internal fun parseLessonVisitState(
            raw: String?,
            nowMs: Long = System.currentTimeMillis(),
        ): LessonVisitState? {
            if (raw.isNullOrBlank()) return null
            val parts = raw.split('|', limit = 5)
            if (parts.size < 3) return null
            val visits = parts[0].toIntOrNull()?.takeIf { it >= 0 } ?: return null
            val lastNoBuy = parts[1].toIntOrNull()?.takeIf { it == -1 || it in 1..CAREER_END_TURN } ?: return null
            val savedAtMs = parts[2].toLongOrNull()?.takeIf { it > 0L } ?: return null
            if (nowMs - savedAtMs > LESSON_VISIT_STATE_MAX_AGE_MS || savedAtMs > nowMs + 60_000L) return null
            val lastVisitDay: Int
            val trainee: String
            if (parts.size >= 5) {
                lastVisitDay = parts[3].toIntOrNull()?.takeIf { it == -1 || it in 1..CAREER_END_TURN } ?: return null
                trainee = parts[4].trim()
            } else {
                lastVisitDay = lastNoBuy
                trainee = parts.getOrNull(3)?.trim().orEmpty()
            }
            return LessonVisitState(
                visits = visits,
                lastNoBuyVisitDay = lastNoBuy,
                savedAtMs = savedAtMs,
                trainee = trainee,
                lastVisitDay = lastVisitDay,
            )
        }

        internal fun shouldClearRestoredLessonVisitForTrainee(
            restoredTrainee: String,
            observedTrainee: String,
        ): Boolean =
            restoredTrainee.isNotBlank() &&
                observedTrainee.isNotBlank() &&
                !restoredTrainee.trim().equals(observedTrainee.trim(), ignoreCase = true)

        internal fun clearNoBuyDayInPersistedLessonVisitState(
            raw: String?,
            nowMs: Long = System.currentTimeMillis(),
        ): String? {
            val saved = parseLessonVisitState(raw, nowMs) ?: return null
            return encodeLessonVisitState(
                visits = saved.visits,
                lastNoBuyVisitDay = -1,
                savedAtMs = nowMs,
                trainee = saved.trainee,
                lastVisitDay = saved.lastVisitDay,
            )
        }

        internal fun restoreLessonVisitStateForResume(
            raw: String?,
            freshCareer: Boolean,
            currentTrainee: String,
            observedDay: Int?,
            nowMs: Long = System.currentTimeMillis(),
        ): LessonVisitState? {
            if (freshCareer) return null
            val saved = parseLessonVisitState(raw, nowMs) ?: return null
            if (shouldClearRestoredLessonVisitForTrainee(saved.trainee, currentTrainee)) {
                return null
            }
            val highWaterDay = maxOf(saved.lastNoBuyVisitDay, saved.lastVisitDay)
            if (observedDay != null && observedDay > 1 && highWaterDay > 1 && observedDay < highWaterDay) {
                return null
            }
            return saved
        }

        internal fun clearPersistedLessonVisitState(context: Context) {
            StartModule.setQueueStateValue(context, LESSON_VISIT_STATE_KEY, "")
        }

        internal fun careerEndDrainResult(
            purchases: Int,
            abortedOnFailedLearn: Boolean,
        ): Int = if (purchases == 0 && abortedOnFailedLearn) DRAIN_LIST_NEVER_SEEN else purchases

        private const val MAX_CAREER_END_DRAIN_ATTEMPTS = 3

        internal fun runCareerEndDrainStep(
            alreadyDone: Boolean,
            attempts: Int,
            maxAttempts: Int,
            screenPresent: Boolean,
            drain: () -> Int,
        ): CareerEndDrainStepResult {
            if (alreadyDone || attempts >= maxAttempts) {
                return CareerEndDrainStepResult(shouldReturnAndRecheck = false, drainDone = alreadyDone, nextAttempts = attempts)
            }
            val nextAttempts = attempts + 1
            if (!screenPresent) {
                return CareerEndDrainStepResult(shouldReturnAndRecheck = true, drainDone = false, nextAttempts = nextAttempts)
            }
            val spent = drain()
            return CareerEndDrainStepResult(shouldReturnAndRecheck = true, drainDone = spent >= 0, nextAttempts = nextAttempts)
        }

        internal fun classifyLessonShopOpenResult(
            tapDispatched: Boolean,
            listOpened: Boolean,
            stillOnMainScreen: Boolean,
        ): LessonShopVisitOutcome =
            when {
                !tapDispatched -> LessonShopVisitOutcome.ROLLBACK_NOT_OPENED
                listOpened -> LessonShopVisitOutcome.SPEND_AND_EXIT
                stillOnMainScreen -> LessonShopVisitOutcome.ROLLBACK_NOT_OPENED
                else -> LessonShopVisitOutcome.EXIT_UNREADABLE
            }

        /**
         * Rolls back the pre-persisted lesson visit if [dispatchTap] throws [InterruptedException]
         * before gesture dispatch returns (for example inside foreground or run-liveness checks).
         * Library tap() also sleeps 0.10 s after dispatchGesture returns, so an interrupt inside
         * that short window rolls back the visit as well.
         * Post-tap waiting runs in [afterDispatch] outside the rollback catch so an interrupt after
         * a dispatched tap keeps the persisted visit intact.
         */
        internal fun runLessonShopTapWithPreDispatchRollback(
            dispatchTap: () -> Boolean,
            afterDispatch: () -> Unit,
            rollback: () -> Unit,
        ): Boolean {
            val tapped =
                try {
                    dispatchTap()
                } catch (e: InterruptedException) {
                    rollback()
                    throw e
                }
            if (tapped) {
                afterDispatch()
            }
            return tapped
        }

        /**
         * Rechecks once after a short delay when a dispatched shop tap still saw Main on the first
         * check; returns true when Main disappeared (the shop finished opening late).
         */
        internal fun confirmLateLessonShopOpen(
            waitBeforeRecheck: () -> Unit,
            isMainScreen: () -> Boolean,
            isLessonListPresent: () -> Boolean = { true },
        ): Boolean {
            waitBeforeRecheck()
            return !isMainScreen() && isLessonListPresent()
        }

        internal fun recoverStrayLessonList(
            listPresent: Boolean,
            exitList: () -> Unit,
            isStillOnList: () -> Boolean,
            isReturnedToCareerScreen: () -> Boolean = { true },
        ): Boolean {
            if (!listPresent) return false
            exitList()
            return !isStillOnList() && isReturnedToCareerScreen()
        }

        internal fun shouldClampLessonVisitMarks(
            dateReadFresh: Boolean,
            dateDayExact: Boolean,
        ): Boolean = dateReadFresh && dateDayExact

        internal inline fun gateLessonShopWithTurnStops(
            dateReadFresh: Boolean,
            checkTurnStops: (Boolean) -> Unit,
            openShop: () -> Unit,
        ) {
            checkTurnStops(dateReadFresh)
            openShop()
        }

        /** Every Grand Concert screen the bot drives, the finale included, is measured on the mapped surfaces. */
        fun supportsScreen(
            width: Int,
            height: Int,
        ): Boolean = isMappedSurface(width, height)

        const val UNSUPPORTED_SCREEN_MESSAGE = "Grand Concert is not supported on this screen size yet (it needs a screen 1080 pixels wide and at least 1920 tall)."
    }
}
