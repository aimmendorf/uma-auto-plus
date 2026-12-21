package com.steve1316.uma_android_automation.bot.misc

import android.graphics.Bitmap
import com.steve1316.automation_library.utils.MessageLog
import com.steve1316.automation_library.utils.SettingsHelper
import com.steve1316.uma_android_automation.bot.CoordinateTap
import com.steve1316.uma_android_automation.bot.Game
import com.steve1316.uma_android_automation.bot.OwnUiForeground
import com.steve1316.uma_android_automation.bot.TaskResult
import com.steve1316.uma_android_automation.bot.TaskResultCode
import com.steve1316.uma_android_automation.components.ButtonCancel
import com.steve1316.uma_android_automation.components.ButtonClose
import com.steve1316.uma_android_automation.components.ButtonMenuBarHomeSelected
import com.steve1316.uma_android_automation.components.ButtonMenuBarRaceSelected
import com.steve1316.uma_android_automation.components.ButtonNext
import com.steve1316.uma_android_automation.components.ButtonNextWithImage
import com.steve1316.uma_android_automation.components.ButtonNo
import com.steve1316.uma_android_automation.components.ButtonRaceExclamationShiftedUp
import com.steve1316.uma_android_automation.components.ButtonRestore
import com.steve1316.uma_android_automation.components.ButtonSeeAllRaceResults
import com.steve1316.uma_android_automation.components.ButtonSkip
import com.steve1316.uma_android_automation.components.ButtonTeamRace
import com.steve1316.uma_android_automation.components.ButtonTeamTrials
import com.steve1316.uma_android_automation.components.ComponentInterface
import com.steve1316.uma_android_automation.components.DialogItemsSelected
import com.steve1316.uma_android_automation.components.DialogUtils
import com.steve1316.uma_android_automation.components.LabelDailySale
import com.steve1316.uma_android_automation.components.LabelItemsSelected
import com.steve1316.uma_android_automation.components.LabelTeamTrials
import com.steve1316.uma_android_automation.components.LabelWithEveryWin
import com.steve1316.uma_android_automation.components.Region
import com.steve1316.uma_android_automation.components.isGestureAborted
import com.steve1316.uma_android_automation.utils.ScreenBand
import com.steve1316.uma_android_automation.utils.SparkPixelSampler
import com.steve1316.uma_android_automation.utils.TeamTrialsGeometry
import com.steve1316.uma_android_automation.utils.findOpponentCardCentres
import com.steve1316.uma_android_automation.utils.gameY
import com.steve1316.uma_android_automation.utils.parseRpCount
import com.steve1316.uma_android_automation.utils.quickModePillOn
import com.steve1316.uma_android_automation.utils.readRpPips
import com.steve1316.uma_android_automation.utils.teamRaceGreyed
import com.steve1316.uma_android_automation.utils.teamTrialsClassResult
import com.steve1316.uma_android_automation.utils.teamTrialsHighScoreBanner
import kotlin.math.roundToInt
import kotlin.random.Random

/**
 * Team Trials: Race tab -> Team Trials -> Team Race -> pick opponent -> Team Preview -> Items Selected
 * -> Race! (1 RP) -> standby -> See All Race Results -> Skip -> result screens -> back on Team Trials home.
 * Loops until the RP pips read 0 or [maxMatchesPerSession], then returns to Home. Opponents are listed
 * strongest to weakest, so the default `opponentPick` BOTTOM is the easiest fight. Under BOTTOM or RANDOM an opponent
 * with the "With Every Win!" bonus is picked instead; TOP and MIDDLE keep their row. RP is never restored.
 */
class TeamTrialsTask(game: Game) : MiscTask(game) {
    enum class TeamTrialsScreenState {
        HOME_SCREEN,

        RACE_TAB,

        TEAM_TRIALS_HOME,

        SELECT_OPPONENT,

        TEAM_PREVIEW,

        ITEMS_SELECTED_POPUP,

        RESTORE_RP_PROMPT,

        DAILY_SALE_POPUP,

        STANDBY,

        RESULT_REVEAL,

        POST_MATCH_RESULTS,

        HIGH_SCORE_BANNER,

        CLASS_RESULT,

        UNKNOWN,
    }

    enum class OpponentPick {
        TOP,

        MIDDLE,

        BOTTOM,

        /** One of the three rows at random each match, for variety. */
        RANDOM,
        ;

        /** Row index (0 = top) of the three listed opponents. */
        fun rowIndex(rng: Random = Random.Default): Int =
            when (this) {
                TOP -> 0
                MIDDLE -> 1
                BOTTOM -> 2
                RANDOM -> rng.nextInt(3)
            }

        companion object {
            fun fromSetting(raw: String): OpponentPick = entries.firstOrNull { it.name == raw.trim().uppercase() } ?: BOTTOM
        }
    }

    enum class ItemsSelectedAction {
        TAP_RACE,
        HANDLE_OTHER_DIALOG,
        WAIT,
    }

    enum class PostMatchAction(val waitSeconds: Double) {
        CANCEL(2.0),
        CLOSE(2.0),
        NEXT_WITH_IMAGE(2.5),
        NEXT(2.0),
        WAIT(2.0),
    }

    companion object {
        /**
         * Refuses an "Items Selected" title read when stacked dialog banners are present (for example
         * when a dimmer covering modal lets the underlying Items Selected banner win luminance), while
         * still passing through an identified covering dialog title so the dialog handler can act on it.
         */
        internal fun teamTrialsItemsDialogTitle(topDialogTitle: String?, stackedBanners: Boolean): String? =
            if (stackedBanners && topDialogTitle == DialogItemsSelected.title) null else topDialogTitle

        /** Only commits Race! on Items Selected when the fresh frame's top dialog title is still Items Selected. */
        internal fun itemsSelectedAction(topDialogTitle: String?): ItemsSelectedAction =
            when {
                topDialogTitle == DialogItemsSelected.title -> ItemsSelectedAction.TAP_RACE
                topDialogTitle != null -> ItemsSelectedAction.HANDLE_OTHER_DIALOG
                else -> ItemsSelectedAction.WAIT
            }

        internal fun runItemsSelectedStep(
            topDialogTitle: String?,
            tapRace: () -> Boolean,
            handleOtherDialog: () -> Boolean,
            onCommitted: () -> Unit,
        ): ItemsSelectedAction {
            val action = itemsSelectedAction(topDialogTitle)
            when (action) {
                ItemsSelectedAction.TAP_RACE -> {
                    if (tapRace()) onCommitted()
                }
                ItemsSelectedAction.HANDLE_OTHER_DIALOG -> handleOtherDialog()
                ItemsSelectedAction.WAIT -> Unit
            }
            return action
        }

        internal fun resolvePostMatchAction(
            isVisible: (ComponentInterface) -> Boolean = { false },
            tryClick: (ComponentInterface) -> Boolean,
        ): PostMatchAction {
            if (isVisible(ButtonCancel)) return if (tryClick(ButtonCancel)) PostMatchAction.CANCEL else PostMatchAction.WAIT
            if (isVisible(ButtonClose)) return if (tryClick(ButtonClose)) PostMatchAction.CLOSE else PostMatchAction.WAIT
            return when {
                tryClick(ButtonCancel) -> PostMatchAction.CANCEL
                tryClick(ButtonClose) -> PostMatchAction.CLOSE
                tryClick(ButtonNextWithImage) -> PostMatchAction.NEXT_WITH_IMAGE
                tryClick(ButtonNext) -> PostMatchAction.NEXT
                else -> PostMatchAction.WAIT
            }
        }

        /** These are named states, not dismissed by the shared handler; every other frame, UNKNOWN included, is offered to it first. */
        internal fun ownDialog(state: TeamTrialsScreenState): Boolean =
            state == TeamTrialsScreenState.ITEMS_SELECTED_POPUP ||
                state == TeamTrialsScreenState.RESTORE_RP_PROMPT ||
                state == TeamTrialsScreenState.DAILY_SALE_POPUP ||
                state == TeamTrialsScreenState.HIGH_SCORE_BANNER ||
                state == TeamTrialsScreenState.CLASS_RESULT

        /** Only a screen right after the standby or the reveal can be a splash; any other unknown screen, a dialog included, is never tapped. */
        internal fun splashTapAllowed(
            matchInProgress: Boolean,
            consecutiveUnknowns: Int,
            lastKnownState: String,
        ): Boolean =
            matchInProgress &&
                consecutiveUnknowns >= 2 &&
                (lastKnownState == TeamTrialsScreenState.STANDBY.name || lastKnownState == TeamTrialsScreenState.RESULT_REVEAL.name)

        /** A player who picked a row did it on purpose; only BOTTOM and RANDOM give way to the bonus opponent. */
        internal fun bonusMayOverride(pick: OpponentPick): Boolean = pick == OpponentPick.BOTTOM || pick == OpponentPick.RANDOM

        /** The banner sits at the bottom of its card, so its row is the lowest card centre above it. */
        internal fun bonusRow(
            centres: List<Int>,
            bannerY: Double,
        ): Int? = centres.indexOfLast { it < bannerY }.takeIf { it >= 0 }

        /** The banner plays a ~2 second entry animation, so it is looked for that long. */
        const val BONUS_BANNER_WAIT_MS: Long = 2000

        /** One grey frame may be the button fading in, and a false Tallying skips the day's matches, so it takes two Team Trials home frames in a row. */
        internal fun tallyingConfirmed(
            greyed: Boolean,
            greyedAtIteration: Int?,
            iteration: Int,
        ): Boolean = greyed && greyedAtIteration == iteration - 1

        const val TALLYING_REASON = "Team Trials is tallying this week's results; Team Race opens again after it ends."
    }

    private val opponentPick: OpponentPick =
        OpponentPick.fromSetting(SettingsHelper.getStringSetting("miscTeamTrials", "opponentPick", "BOTTOM"))

    private val maxMatchesPerSession: Int =
        SettingsHelper.getIntSetting("miscTeamTrials", "maxMatchesPerSession", 5)

    /** Matches committed with Race! (each spent 1 RP). */
    private var matchesCompleted: Int = 0

    private var matchInProgress: Boolean = false

    private var quickModeChecked: Boolean = false

    /** Set when no further match will start; the task then walks back to Home. */
    private var finishReason: String? = null

    /** Iteration whose Team Trials home showed Team Race greyed out; null when the last one did not. */
    private var teamRaceGreyedAt: Int? = null

    override fun process(): TaskResult? {
        checkSafetyRails()?.let { return it }

        val sourceBitmap = captureSourceBitmap()
        val currentState = detectScreenState(sourceBitmap)
        trackProgress(currentState.name, currentState == TeamTrialsScreenState.UNKNOWN)

        MessageLog.v(TAG, "[STATE] iter=$iterationsCompleted state=$currentState matches=$matchesCompleted")

        if (!ownDialog(currentState) && handleIncidentalPopups()) {
            return null
        }

        return when (currentState) {
            TeamTrialsScreenState.HOME_SCREEN -> handleHomeScreen()

            TeamTrialsScreenState.RACE_TAB -> {
                handleRaceTab()
                null
            }

            TeamTrialsScreenState.TEAM_TRIALS_HOME -> {
                handleTeamTrialsHome(sourceBitmap)
                null
            }

            TeamTrialsScreenState.SELECT_OPPONENT -> {
                handleSelectOpponent(sourceBitmap)
                null
            }

            TeamTrialsScreenState.TEAM_PREVIEW -> {
                handleTeamPreview()
                null
            }

            TeamTrialsScreenState.ITEMS_SELECTED_POPUP -> {
                handleItemsSelected()
                null
            }

            TeamTrialsScreenState.RESTORE_RP_PROMPT -> {
                handleRestoreRpPrompt()
                null
            }

            TeamTrialsScreenState.DAILY_SALE_POPUP -> {
                handleDailySalePopup("[TEAM_TRIALS]")
                null
            }

            TeamTrialsScreenState.STANDBY -> {
                handleStandby(sourceBitmap)
                null
            }

            TeamTrialsScreenState.RESULT_REVEAL -> {
                handleResultReveal()
                null
            }

            TeamTrialsScreenState.POST_MATCH_RESULTS -> {
                handlePostMatchResults()
                null
            }

            TeamTrialsScreenState.HIGH_SCORE_BANNER -> {
                handleHighScoreBanner(sourceBitmap)
                null
            }

            TeamTrialsScreenState.CLASS_RESULT -> {
                handleClassResult(sourceBitmap)
                null
            }

            TeamTrialsScreenState.UNKNOWN -> {
                handleUnknown(sourceBitmap)
                null
            }
        }
    }

    private fun sampler(bitmap: Bitmap): SparkPixelSampler = SparkPixelSampler { x, y -> bitmap.getPixel(x, y) }

    private fun detectScreenState(sourceBitmap: Bitmap): TeamTrialsScreenState {
        // It covers the results screens, whose header and Next can still match under it.
        if (matchInProgress && teamTrialsHighScoreBanner(sampler(sourceBitmap), sourceBitmap.width, sourceBitmap.height)) {
            return TeamTrialsScreenState.HIGH_SCORE_BANNER
        }

        // Once a week the first entry shows the class result (retention, demotion or promotion) rewards over the blurred
        // Team Trials home: no header, no nav.
        if (!matchInProgress && teamTrialsClassResult(sampler(sourceBitmap), sourceBitmap.width, sourceBitmap.height)) {
            return TeamTrialsScreenState.CLASS_RESULT
        }

        if (LabelDailySale.check(game.imageUtils, sourceBitmap = sourceBitmap)) {
            return TeamTrialsScreenState.DAILY_SALE_POPUP
        }

        if (ButtonRestore.check(game.imageUtils, sourceBitmap = sourceBitmap) && ButtonNo.check(game.imageUtils, sourceBitmap = sourceBitmap)) {
            return TeamTrialsScreenState.RESTORE_RP_PROMPT
        }

        // The label scores just under its 0.9 on the phone; the dialog's own Race! button is the steadier signal.
        if (LabelItemsSelected.check(game.imageUtils, sourceBitmap = sourceBitmap) ||
            ButtonRaceExclamationShiftedUp.check(game.imageUtils, sourceBitmap = sourceBitmap)
        ) {
            return TeamTrialsScreenState.ITEMS_SELECTED_POPUP
        }

        if (findOpponentCardCentres(sampler(sourceBitmap), sourceBitmap.width, sourceBitmap.height) != null) {
            return TeamTrialsScreenState.SELECT_OPPONENT
        }

        // The Team Race button is only visible outside the sub-screens.
        if (ButtonTeamRace.check(game.imageUtils, sourceBitmap = sourceBitmap)) {
            return TeamTrialsScreenState.TEAM_TRIALS_HOME
        }

        if (ButtonSeeAllRaceResults.check(game.imageUtils, sourceBitmap = sourceBitmap)) {
            return TeamTrialsScreenState.STANDBY
        }

        // Skip shows only during the result reveal (the per-race list and the WIN/LOSE/DRAW splash).
        if (ButtonSkip.check(game.imageUtils, sourceBitmap = sourceBitmap)) {
            return TeamTrialsScreenState.RESULT_REVEAL
        }

        // Team Trials header label: catch-all for any TT screen not detected above. It must come BEFORE the
        // bottom-nav fallbacks: the Race tab is highlighted on every TT screen, so otherwise Team Preview and
        // post-match screens read as RACE_TAB and the bot loops clicking the TT tile. [matchInProgress] tells pre from post-match.
        if (LabelTeamTrials.check(game.imageUtils, sourceBitmap = sourceBitmap, region = Region.topHalf)) {
            return if (matchInProgress) {
                TeamTrialsScreenState.POST_MATCH_RESULTS
            } else {
                TeamTrialsScreenState.TEAM_PREVIEW
            }
        }

        // RACE FINISHED and WINNINGS have no header, only a Next.
        if (matchInProgress &&
            (
                ButtonNext.check(game.imageUtils, sourceBitmap = sourceBitmap, region = Region.bottomHalf) ||
                    ButtonNextWithImage.check(game.imageUtils, sourceBitmap = sourceBitmap, region = Region.bottomHalf)
            )
        ) {
            return TeamTrialsScreenState.POST_MATCH_RESULTS
        }

        if (ButtonMenuBarRaceSelected.check(game.imageUtils, sourceBitmap = sourceBitmap, region = Region.bottomHalf)) {
            return TeamTrialsScreenState.RACE_TAB
        }

        if (ButtonMenuBarHomeSelected.check(game.imageUtils, sourceBitmap = sourceBitmap, region = Region.bottomHalf)) {
            return TeamTrialsScreenState.HOME_SCREEN
        }

        return TeamTrialsScreenState.UNKNOWN
    }

    // ------------------------------------------------------------------------
    // Per-state handlers
    // ------------------------------------------------------------------------

    private fun handleHomeScreen(): TaskResult? {
        finishReason?.let { reason ->
            MessageLog.i(TAG, "[TEAM_TRIALS] Back on Home after $matchesCompleted match(es): $reason")
            return TaskResult.Success(TaskResultCode.TASK_RESULT_COMPLETE, "TeamTrialsTask completed. Matches run this session: $matchesCompleted. $reason")
        }
        tapRaceTab()
        return null
    }

    private fun handleRaceTab() {
        if (finishReason != null) {
            goHome()
            return
        }
        MessageLog.v(TAG, "[STATE] handleRaceTab:: clicking Team Trials tile.")
        if (ButtonTeamTrials.click(game.imageUtils)) {
            game.wait(2.5)
        } else {
            MessageLog.w(TAG, "[WARN] handleRaceTab:: Team Trials tile not found.")
            game.wait(1.0)
        }
    }

    /** RP from the top-bar pips, or the "n/5" counter by OCR when the pips do not read. */
    private fun readRp(bitmap: Bitmap): Int? {
        readRpPips(sampler(bitmap), bitmap.width, bitmap.height)?.let { return it }
        val raw =
            try {
                game.imageUtils.performOCROnRegion(
                    bitmap,
                    770,
                    gameY(52.0, ScreenBand.TOP, bitmap.width, bitmap.height).toInt(),
                    110,
                    40,
                    scale = 3.0,
                    debugName = "team_trials_rp",
                )
            } catch (e: InterruptedException) {
                throw e
            } catch (_: Exception) {
                ""
            }
        return parseRpCount(raw).also { MessageLog.i(TAG, "[TEAM_TRIALS] RP pips unreadable; counter OCR \"$raw\" -> $it.") }
    }

    private fun teamRaceGreyedOn(bitmap: Bitmap): Boolean {
        val label = ButtonTeamRace.findImageWithBitmap(game.imageUtils, bitmap) ?: return false
        return teamRaceGreyed(sampler(bitmap), bitmap.width, bitmap.height, label.x.roundToInt(), label.y.roundToInt())
    }

    private fun handleTeamTrialsHome(bitmap: Bitmap) {
        matchInProgress = false
        quickModeChecked = false

        if (finishReason == null && matchesCompleted >= maxMatchesPerSession) {
            finishReason = "Reached the per-session cap of $maxMatchesPerSession matches."
        }
        if (finishReason == null) {
            val greyed = teamRaceGreyedOn(bitmap)
            if (tallyingConfirmed(greyed, teamRaceGreyedAt, iterationsCompleted)) {
                MessageLog.i(TAG, "[TEAM_TRIALS] Team Race is greyed out on two frames in a row; ending Team Trials for this run.")
                finishReason = TALLYING_REASON
            }
            teamRaceGreyedAt = if (greyed) iterationsCompleted else null
        }
        if (finishReason == null) {
            val rp = readRp(bitmap)
            MessageLog.i(TAG, "[TEAM_TRIALS] RP read on the Team Trials home: ${rp ?: "unreadable"}.")
            // An unreadable RP still tries Team Race: at 0 RP the game offers a restore, which is declined.
            if (rp == 0) finishReason = "No RP left."
        }
        if (finishReason != null) {
            goHome()
            return
        }

        MessageLog.v(TAG, "[STATE] handleTeamTrialsHome:: starting match ${matchesCompleted + 1}/$maxMatchesPerSession.")
        if (ButtonTeamRace.click(game.imageUtils)) {
            game.wait(2.5)
        } else {
            MessageLog.w(TAG, "[WARN] handleTeamTrialsHome:: Team Race button click failed.")
            game.wait(1.5)
        }
    }

    /** Opponent tile art is randomised, so the cards are found by their white bodies and tapped at their centres. */
    private fun handleSelectOpponent(bitmap: Bitmap) {
        val centres = findOpponentCardCentres(sampler(bitmap), bitmap.width, bitmap.height) ?: return
        val bonus = if (bonusMayOverride(opponentPick)) withEveryWinRow(bitmap, centres) else null
        val row = bonus ?: opponentPick.rowIndex()
        val x = bitmap.width / 2.0
        val y = centres[row].toDouble()
        val why = if (bonus != null) "\"With Every Win!\" bonus, setting $opponentPick" else "setting $opponentPick"
        MessageLog.i(TAG, "[TEAM_TRIALS] Opponent row ${row + 1} of 3 ($why) at ($x, $y).")
        CoordinateTap.tap(game.gestureUtils, x, y, "select_opponent_row_${row + 1}")
        game.wait(2.5)
    }

    /** Row of the card with the "With Every Win!" banner, or null when none shows within [BONUS_BANNER_WAIT_MS]. The cards hold still, so [centres] stay valid. */
    private fun withEveryWinRow(
        first: Bitmap,
        centres: List<Int>,
    ): Int? {
        val deadline = System.currentTimeMillis() + BONUS_BANNER_WAIT_MS
        var frame = first
        while (true) {
            LabelWithEveryWin.findImageWithBitmap(game.imageUtils, frame)?.let { return bonusRow(centres, it.y) }
            if (System.currentTimeMillis() >= deadline) return null
            game.wait(0.25, skipWaitingForLoading = true)
            frame = game.imageUtils.getSourceBitmap()
        }
    }

    private fun handleTeamPreview() {
        MessageLog.v(TAG, "[STATE] handleTeamPreview:: clicking Next to advance to item picker.")
        if (ButtonNextWithImage.click(game.imageUtils)) {
            game.wait(2.0)
        } else if (ButtonNext.click(game.imageUtils)) {
            game.wait(2.0)
        } else {
            MessageLog.w(TAG, "[WARN] handleTeamPreview:: no Next button found.")
            game.wait(1.5)
        }
    }

    internal interface TeamTrialsItemsDevice {
        fun captureFreshFrame(): Any?

        fun readTopDialogTitle(frame: Any?): String?

        fun tapRace(frame: Any?): Boolean

        fun handleOtherDialog(): Boolean

        fun waitSeconds(seconds: Double)
    }

    private fun defaultItemsDevice(): TeamTrialsItemsDevice =
        object : TeamTrialsItemsDevice {
            override fun captureFreshFrame(): Any {
                val captureGen = OwnUiForeground.generation()
                return Pair(game.imageUtils.getSourceBitmap(), captureGen)
            }

            override fun readTopDialogTitle(frame: Any?): String? {
                val (freshBitmap, _) = frame as Pair<*, *>
                val stackedBanners = DialogUtils.hasStackedDialogBanners(game.imageUtils, freshBitmap as Bitmap)
                val title = DialogUtils.getTitle(game.imageUtils, freshBitmap as Bitmap, logOnMiss = false)
                return teamTrialsItemsDialogTitle(title, stackedBanners)
            }

            override fun tapRace(frame: Any?): Boolean {
                val (rawBitmap, rawGen) = frame as Pair<*, *>
                val freshBitmap = rawBitmap as Bitmap
                val captureGen = rawGen as Long
                MessageLog.v(TAG, "[STATE] handleItemsSelected:: skipping item picker, clicking Race!.")
                return CoordinateTap.tapTemplateOrCoordinateFallback(
                    captureGeneration = captureGen,
                    findTemplatePoint = { ButtonRaceExclamationShiftedUp.findImageWithBitmap(game.imageUtils, sourceBitmap = freshBitmap) },
                    tapTemplatePoint = { ButtonRaceExclamationShiftedUp.click(game.imageUtils, sourceBitmap = freshBitmap, expectedGeneration = captureGen, isStopped = ::isGestureAborted) },
                    fallbackCoordinateTap = {
                        val y = gameY(TeamTrialsGeometry.ITEMS_RACE_Y.toDouble(), ScreenBand.DIALOG, freshBitmap.width, freshBitmap.height)
                        CoordinateTap.tapIfForegroundUnchanged(
                            game.gestureUtils,
                            TeamTrialsGeometry.ITEMS_RACE_X.toDouble(),
                            y,
                            "items_selected_race_confirm",
                            captureGeneration = captureGen,
                            isStopped = ::isGestureAborted,
                        ) != null
                    },
                    isStopped = ::isGestureAborted,
                )
            }

            override fun handleOtherDialog(): Boolean = handleIncidentalPopups()

            override fun waitSeconds(seconds: Double) {
                game.wait(seconds)
            }
        }

    /** No item is picked. Only taps Race! when the fresh frame's top dialog title is still Items Selected. */
    internal fun handleItemsSelected(device: TeamTrialsItemsDevice = defaultItemsDevice()) {
        val freshFrame = device.captureFreshFrame()
        val topDialogTitle = device.readTopDialogTitle(freshFrame)
        var raceDispatched = false
        val action =
            runItemsSelectedStep(
                topDialogTitle = topDialogTitle,
                tapRace = {
                    device.tapRace(freshFrame).also { raceDispatched = it }
                },
                handleOtherDialog = {
                    MessageLog.w(TAG, "[WARN] handleItemsSelected:: top dialog is \"$topDialogTitle\", not Items Selected; routing to dialog handler.")
                    device.handleOtherDialog()
                },
                onCommitted = {
                    if (!matchInProgress) {
                        matchInProgress = true
                        matchesCompleted += 1
                        MessageLog.i(TAG, "[TEAM_TRIALS] Match $matchesCompleted committed (1 RP).")
                    }
                },
            )
        when (action) {
            ItemsSelectedAction.TAP_RACE ->
                if (raceDispatched) {
                    device.waitSeconds(3.0)
                } else {
                    recordNoTapWait()
                    MessageLog.w(TAG, "[WARN] handleItemsSelected:: Race! tap did not dispatch; waiting before retry.")
                    device.waitSeconds(1.5)
                }
            ItemsSelectedAction.HANDLE_OTHER_DIALOG -> Unit
            ItemsSelectedAction.WAIT -> {
                recordNoTapWait()
                MessageLog.w(TAG, "[WARN] handleItemsSelected:: top dialog title unreadable on fresh frame; waiting instead of tapping Race!.")
                device.waitSeconds(1.5)
            }
        }
    }

    /** RP is never restored, with items or Carats. */
    private fun handleRestoreRpPrompt() {
        MessageLog.i(TAG, "[TEAM_TRIALS] The game offered an RP restore; declining.")
        finishReason = "No RP left; restore declined."
        if (ButtonNo.click(game.imageUtils)) {
            game.wait(2.0)
        } else {
            MessageLog.w(TAG, "[WARN] handleRestoreRpPrompt:: No button not found; retrying.")
            game.wait(1.5)
        }
    }

    private fun handleStandby(bitmap: Bitmap) {
        if (!quickModeChecked) {
            quickModeChecked = true
            if (quickModePillOn(sampler(bitmap), bitmap.width, bitmap.height)) {
                MessageLog.v(TAG, "[TEAM_TRIALS] Quick Mode is ON.")
            } else {
                // The OFF pill has not been captured, so it is not toggled blind.
                MessageLog.w(TAG, "[TEAM_TRIALS] Quick Mode pill did not read ON; leaving it as is.")
            }
        }
        MessageLog.v(TAG, "[STATE] handleStandby:: See All Race Results.")
        if (!ButtonSeeAllRaceResults.click(game.imageUtils, region = Region.bottomHalf)) {
            val y = gameY(TeamTrialsGeometry.SEE_ALL_Y.toDouble(), ScreenBand.BOTTOM, bitmap.width, bitmap.height)
            CoordinateTap.tap(game.gestureUtils, TeamTrialsGeometry.SEE_ALL_X.toDouble(), y, "see_all_race_results_coord_fallback")
        }
        game.wait(2.5)
    }

    private fun handleResultReveal() {
        MessageLog.v(TAG, "[STATE] handleResultReveal:: Skip.")
        if (ButtonSkip.click(game.imageUtils)) {
            game.wait(2.0)
        } else {
            game.wait(1.0)
        }
    }

    /** Post-match tail: RACE FINISHED Next, rewards Next, WINNINGS Next, then the chibi Next (not Race Again) to TT home. */
    private fun handlePostMatchResults() {
        val captureGen = OwnUiForeground.generation()
        val freshBitmap = game.imageUtils.getSourceBitmap()
        val action =
            resolvePostMatchAction(
                isVisible = { it.check(game.imageUtils, sourceBitmap = freshBitmap, region = Region.bottomHalf) },
                tryClick = { it.click(game.imageUtils, sourceBitmap = freshBitmap, region = Region.bottomHalf, expectedGeneration = captureGen) },
            )
        when (action) {
            PostMatchAction.CANCEL -> MessageLog.v(TAG, "[STATE] handlePostMatchResults:: dismissing popup via Cancel.")
            PostMatchAction.CLOSE -> MessageLog.v(TAG, "[STATE] handlePostMatchResults:: dismissing popup via Close.")
            PostMatchAction.NEXT_WITH_IMAGE -> MessageLog.v(TAG, "[STATE] handlePostMatchResults:: clicked chibi Next.")
            PostMatchAction.NEXT -> MessageLog.v(TAG, "[STATE] handlePostMatchResults:: clicked generic Next.")
            PostMatchAction.WAIT -> MessageLog.w(TAG, "[WARN] handlePostMatchResults:: no advance button found; waiting.")
        }
        game.wait(action.waitSeconds)
    }

    /** The weekly high score banner advances to the results on a tap, as its "TAP" prompt asks. */
    private fun handleHighScoreBanner(bitmap: Bitmap) {
        MessageLog.i(TAG, "[TEAM_TRIALS] New weekly high score banner; tapping past it.")
        val y = gameY(TeamTrialsGeometry.HIGH_SCORE_TAP_Y.toDouble(), ScreenBand.BOTTOM, bitmap.width, bitmap.height)
        CoordinateTap.tap(game.gestureUtils, TeamTrialsGeometry.HIGH_SCORE_TAP_X.toDouble(), y, "high_score_banner_tap")
        game.wait(2.0)
    }

    /** The weekly class result rewards close with Next, which leads to the Team Trials home. */
    private fun handleClassResult(bitmap: Bitmap) {
        MessageLog.i(TAG, "[TEAM_TRIALS] Weekly class result rewards; closing them with Next.")
        if (!ButtonNext.click(game.imageUtils, sourceBitmap = bitmap, region = Region.bottomHalf)) {
            val y = gameY(TeamTrialsGeometry.CLASS_RESULT_NEXT_Y.toDouble(), ScreenBand.BOTTOM, bitmap.width, bitmap.height)
            CoordinateTap.tap(game.gestureUtils, TeamTrialsGeometry.CLASS_RESULT_NEXT_X.toDouble(), y, "class_result_next_tap")
        }
        game.wait(2.0)
    }

    /** A result splash that showed no Skip advances on a tap at its "TAP" prompt. */
    private fun handleUnknown(bitmap: Bitmap) {
        if (splashTapAllowed(matchInProgress, consecutiveUnknowns, lastKnownStateName)) {
            val y = gameY(TeamTrialsGeometry.SPLASH_TAP_Y.toDouble(), ScreenBand.BOTTOM, bitmap.width, bitmap.height)
            CoordinateTap.tap(game.gestureUtils, TeamTrialsGeometry.SPLASH_TAP_X.toDouble(), y, "result_splash_tap")
        }
        game.wait(1.5)
    }
}
