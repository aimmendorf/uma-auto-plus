package com.steve1316.uma_android_automation.bot

import android.graphics.Bitmap
import android.os.SystemClock
import android.util.Log
import com.steve1316.automation_library.utils.BotService
import com.steve1316.automation_library.utils.DiscordUtils
import com.steve1316.automation_library.utils.MessageLog
import com.steve1316.automation_library.utils.SettingsHelper
import com.steve1316.uma_android_automation.MainActivity
import com.steve1316.uma_android_automation.SessionTally
import com.steve1316.uma_android_automation.StartModule
import com.steve1316.uma_android_automation.bot.campaigns.GrandConcert
import com.steve1316.uma_android_automation.components.ButtonCancel
import com.steve1316.uma_android_automation.components.ButtonLearn
import com.steve1316.uma_android_automation.components.ButtonOk
import com.steve1316.uma_android_automation.components.ButtonRaceRecommendationsCenterStage
import com.steve1316.uma_android_automation.components.ButtonRetry
import com.steve1316.uma_android_automation.components.Checkbox
import com.steve1316.uma_android_automation.components.DialogFollowTrainer
import com.steve1316.uma_android_automation.components.DialogInterface
import com.steve1316.uma_android_automation.components.DialogUtils
import com.steve1316.uma_android_automation.components.isGestureAborted
import com.steve1316.uma_android_automation.components.IconHorseshoe
import com.steve1316.uma_android_automation.components.LabelRecreationUmamusume
import com.steve1316.uma_android_automation.components.RadioCareerQuickShortenAllEvents
import com.steve1316.uma_android_automation.components.RadioPortrait
import com.steve1316.uma_android_automation.types.BoundingBox
import com.steve1316.uma_android_automation.utils.SparkPixelSampler
import com.steve1316.uma_android_automation.utils.grandConcertLessonConfirmationPresent
import com.steve1316.uma_android_automation.utils.isMappedSurface
import org.opencv.core.Point

/** Represents the result of a dialog handling operation. */
sealed class DialogHandlerResult {
    /** Indicates that the dialog was successfully detected and handled. */
    data class Handled(val dialog: DialogInterface) : DialogHandlerResult()

    /** Indicates that a dialog was detected but no handling logic was found for it. */
    data class Unhandled(val dialog: DialogInterface) : DialogHandlerResult()

    /** Indicates that a dialog was detected but handling was deferred to the calling function. */
    data class Deferred(val dialog: DialogInterface) : DialogHandlerResult()

    /** Indicates that no dialog popups were detected on the screen. */
    data object NoDialogDetected : DialogHandlerResult()
}

/**
 * One connection outage, on the monotonic clock so a device clock change cannot stretch or cut it.
 * Ends after a main-loop iteration that sees no Connection or Download Error.
 */
class ConnectionOutageBudget(private val now: () -> Long = { SystemClock.elapsedRealtime() }) {
    sealed interface Decision {
        data class Retry(val waitMs: Long, val attempt: Int, val elapsedMs: Long) : Decision

        data class GiveUp(val elapsedMs: Long, val attempts: Int) : Decision
    }

    companion object {
        /** Outage the run rides out mid-career: the career is saved server-side and past outages (around the daily reset) passed within minutes. An estimate. */
        const val OUTAGE_BUDGET_MS: Long = 20 * 60_000L

        val RETRY_BACKOFF_MS: List<Long> = listOf(0L, 30_000L, 60_000L, 120_000L)

        fun backoffFor(attemptIndex: Int): Long = RETRY_BACKOFF_MS[attemptIndex.coerceIn(0, RETRY_BACKOFF_MS.lastIndex)]
    }

    private var episodeStartMs: Long? = null
    private var attempts = 0
    private var errorSeenThisIteration = false

    /** True while an outage is open: a Connection or Download Error was seen and no clean iteration has followed. */
    val inOutage: Boolean get() = episodeStartMs != null

    fun onError(): Decision {
        val t = now()
        val start = episodeStartMs ?: t.also { episodeStartMs = it }
        errorSeenThisIteration = true
        val elapsed = t - start
        if (elapsed >= OUTAGE_BUDGET_MS) return Decision.GiveUp(elapsed, attempts)
        val wait = minOf(backoffFor(attempts), OUTAGE_BUDGET_MS - elapsed)
        attempts++
        return Decision.Retry(wait, attempts, elapsed)
    }

    fun beginIteration() {
        errorSeenThisIteration = false
    }

    fun endIterationNormally() {
        if (!errorSeenThisIteration) {
            episodeStartMs = null
            attempts = 0
        }
    }
}

/**
 * Base class for handling various dialogs in the game.
 *
 * This class centralizes all dialog handling logic from different bot modules to provide a single, maintainable source of truth for dialog interactions.
 *
 * Example usage:
 * ```kotlin
 * // Basic usage
 * val (handled, dialog) = game.task.handleDialogs()
 *
 * // Usage with arguments
 * val args = mapOf("overrideIgnoreConsecutiveRaceWarning" to true)
 * game.task.handleDialogs(args = args)
 * ```
 *
 * @property game Reference to the bot's [Game] instance for state access and utilities.
 */
open class DialogHandler(val game: Game) {
    private var dataDownloadOkMisses = 0

    /** Name of a turn-advancing recovery dialog whose confirm tap succeeded during the current [handleDialogs] call. */
    private var lastConfirmedRecoveryDialogName: String? = null

    /** Pending recovery dialog waiting for visual banner closure; shared with [Task.tryHandleAllDialogs] and direct [handleDialogs] callers. */
    internal val pendingRecoveryDialog = PendingRecoveryDialog()

    /** True while [Task.tryHandleAllDialogs] owns reconciliation so nested [handleDialogs] calls do not double-reconcile. */
    protected var insideTryHandleAllDialogsLoop: Boolean = false

    /** Called when a direct [handleDialogs] caller observes a previously confirmed recovery dialog has closed cleanly. */
    protected open fun onDirectRecoveryDialogReconciled(dialogName: String) {
        return
    }

    /** Name of a turn-advancing recovery dialog explicitly cancelled/closed during the current [handleDialogs] call. */
    private var lastCancelledRecoveryDialogName: String? = null

    internal fun consumeConfirmedRecoveryDialogName(): String? {
        val name = lastConfirmedRecoveryDialogName
        lastConfirmedRecoveryDialogName = null
        return name
    }

    internal fun consumeCancelledRecoveryDialogName(): String? {
        val name = lastCancelledRecoveryDialogName
        lastCancelledRecoveryDialogName = null
        return name
    }

    protected fun markRecoveryDialogCancelled(dialogName: String) {
        lastCancelledRecoveryDialogName = dialogName
        if (pendingRecoveryDialog.name == dialogName) {
            pendingRecoveryDialog.name = null
        }
    }

    companion object {
        private val TAG: String = "[${MainActivity.loggerTag}]${this::class.simpleName}"

        /** Accepting dialog handlers that belong only to Career runs and must never press OK/Confirm from misc tasks. */
        internal val CAMPAIGN_ONLY_ACCEPTING_DIALOGS: Set<String> =
            setOf(
                "concert_skip_confirmation",
                "infirmary",
                "no_retries",
                "overwrite",
                "quick_mode_settings",
                "race_details",
                "race_playback",
                "race_recommendations",
                "recreation",
                "rest",
                "rest_and_recreation",
                "skill_list_confirmation",
                "skill_list_confirm_exit",
            )

        internal fun declineCampaignAlarmClock(
            dialog: DialogInterface,
            closeDialog: () -> Boolean,
            markSkipped: () -> Unit,
        ): DialogHandlerResult {
            if (!closeDialog()) return DialogHandlerResult.Unhandled(dialog)
            markSkipped()
            return DialogHandlerResult.Handled(dialog)
        }
    }

    /**
     * Detects and handles any dialog popups.
     *
     * This is the centralized implementation that handles generic, campaign, racing, and skill-related dialogs. To prevent the bot from moving too fast, a 500ms delay is added whenever a dialog is
     * closed. This gives the dialog animation time to finish.
     *
     * List of valid arguments passed to the [args] parameter:
     * - `bShouldWait`: Whether to add a delay before handling the dialog.
     * - `bShouldWaitForLoading`: Whether to wait for the game to load or connect to the server prior to checking.
     * - `dialogNameToDefer`: A single dialog name to not handle here and instead return to the caller.
     * - `dialogNamesToDefer`: A list of dialog names to not handle here and instead return to the caller.
     * - `bShouldDefer`: Whether to not handle ANY dialogs and instead return them to the caller.
     *
     * @param dialog An optional dialog to evaluate. This allows chaining dialog handler calls for improved performance.
     * @param args Optional arguments mapping for dialog handling behavior.
     * @return The [DialogHandlerResult] for this operation.
     */
    open fun handleDialogs(dialog: DialogInterface? = null, args: Map<String, Any> = mapOf()): DialogHandlerResult {
        lastConfirmedRecoveryDialogName = null
        lastCancelledRecoveryDialogName = null
        val bShouldWait = args["bShouldWait"] as? Boolean ?: false
        val bShouldWaitForLoading = args["bShouldWaitForLoading"] as? Boolean ?: false
        if (bShouldWait || bShouldWaitForLoading) {
            Log.d(
                TAG,
                "[DEBUG] handleDialogs:: Waiting before handling dialog due to passed args: dialogWaitDelay=${game.dialogWaitDelay}, bShouldWait=$bShouldWait, bShouldWaitForLoading=$bShouldWaitForLoading",
            )
            game.wait(game.dialogWaitDelay, skipWaitingForLoading = !bShouldWaitForLoading)
        }

        val dialog: DialogInterface? = dialog ?: DialogUtils.getDialog(game.imageUtils)
        if (dialog == null) {
            Log.d(TAG, "[DEBUG] handleDialogs:: No dialog found.")
            reconcileDirectHandleDialogs(
                insideLoop = insideTryHandleAllDialogsLoop,
                pendingState = pendingRecoveryDialog,
                isDialogBannerVisible = { DialogUtils.check(game.imageUtils) },
                onReconciled = ::onDirectRecoveryDialogReconciled,
            )
            dataDownloadOkMisses = 0
            return DialogHandlerResult.NoDialogDetected
        }
        if (dialog.name != "data_download") dataDownloadOkMisses = 0

        Log.d(TAG, "[DEBUG] handleDialogs:: Handle dialog: ${dialog.name}")

        val dialogNameToDefer: String? = args["dialogNameToDefer"] as? String ?: null
        val dialogNamesToDefer: List<String> = args["dialogNamesToDefer"] as? List<String> ?: listOf()
        var bShouldDefer = args["bShouldDefer"] as? Boolean ?: false
        if (dialogNamesToDefer.contains(dialog.name) || dialogNameToDefer == dialog.name) {
            bShouldDefer = true
        }

        if (bShouldDefer) {
            Log.d(TAG, "[DEBUG] handleDialogs:: Dialog handling deferred to calling function.")
            return DialogHandlerResult.Deferred(dialog)
        }

        if (game.task !is Campaign && dialog.name in CAMPAIGN_ONLY_ACCEPTING_DIALOGS) {
            return DialogHandlerResult.Unhandled(dialog)
        }

        when (dialog.name) {
            // Generic Dialogs.
            "connection_error", "download_error" -> {
                handleConnectionError(dialog)
            }

            "data_download" -> {
                handleDataDownload(dialog)
            }

            "display_settings" -> {
                dialog.close(game.imageUtils)
            }

            "help_and_glossary" -> {
                dialog.close(game.imageUtils)
            }

            "notices" -> {
                // Daily-reset announcements (00:00 JST) pop up mid-career on any screen.
                dialog.close(game.imageUtils)
            }

            "date_changed" -> {
                // Midnight date-rollover popup, OK only; unhandled it spins recovery until the watchdog kills an overnight run.
                dialog.ok(game.imageUtils)
            }

            "event_home" -> {
                dialog.close(game.imageUtils)
            }

            "story_unlocked" -> {
                // A trainee's story episode unlocks after a Team Trials match; Close keeps it unwatched and the task goes on.
                dialog.close(game.imageUtils)
            }

            "obtain_outfit" -> {
                dialog.close(game.imageUtils)
            }

            "rewards_collected", "all_rewards_earned" -> {
                dialog.close(game.imageUtils)
            }

            "session_error", "session_verification_error" -> {
                stopForSessionError(dialog)
            }

            // Racing Dialogs.
            "overwrite" -> {
                dialog.ok(game.imageUtils)
            }

            "race_playback" -> {
                // Select portrait mode to prevent game from switching to landscape.
                RadioPortrait.click(game.imageUtils)

                // Click the checkbox to prevent this popup in the future.
                Checkbox.click(game.imageUtils)
                dialog.ok(game.imageUtils)
            }

            "runners" -> {
                dialog.close(game.imageUtils)
            }

            "schedule_cancellation" -> {
                dialog.close(game.imageUtils)
            }

            "schedule_race" -> {
                dialog.close(game.imageUtils)
            }

            "trophy_won" -> {
                dialog.close(game.imageUtils)
            }

            "unlock_requirements" -> {
                dialog.close(game.imageUtils)
            }

            "active_concert_bonuses", "bonuses_updated" -> {
                dialog.close(game.imageUtils)
            }

            "agenda_details" -> {
                dialog.close(game.imageUtils)
            }

            "bonus_umamusume_details" -> {
                dialog.close(game.imageUtils)
            }

            "career" -> {
                dialog.close(game.imageUtils)
            }

            "career_event_details" -> {
                dialog.close(game.imageUtils)
            }

            "career_profile" -> {
                dialog.close(game.imageUtils)
            }

            "choices" -> {
                dialog.close(game.imageUtils)
            }

            "concert_skip_confirmation" -> {
                // Click the checkbox to prevent this popup in the future.
                Checkbox.click(game.imageUtils)
                dialog.ok(game.imageUtils)
            }

            "epithets" -> {
                dialog.close(game.imageUtils)
            }

            "fans" -> {
                dialog.close(game.imageUtils)
            }

            "featured_cards" -> {
                dialog.close(game.imageUtils)
            }

            "follow_trainer" -> {
                // Shown after a run when Auto-Fill borrowed a card from a new trainer, at no predictable time. Dismiss it
                // so the run continues to a known screen.
                DialogFollowTrainer.dismissButtons.firstOrNull { it.click(game.imageUtils) }
            }

            "give_up" -> {
                dialog.close(game.imageUtils)
            }

            "goals" -> {
                dialog.close(game.imageUtils)
            }

            "infirmary" -> {
                lastConfirmedRecoveryDialogName =
                    handleRecoveryDialogAction(
                        dialogName = dialog.name,
                        hasTraineeRow = { false },
                        clickTraineeRow = { false },
                        clickOk = { dialog.ok(game.imageUtils) },
                        clickClose = { dialog.close(game.imageUtils) },
                        waitForLoading = { game.waitForLoading() },
                    )
            }

            "log" -> {
                dialog.close(game.imageUtils)
            }

            "menu" -> {
                dialog.close(game.imageUtils)
            }

            "mood_effect" -> {
                dialog.close(game.imageUtils)
            }

            "my_agendas" -> {
                dialog.close(game.imageUtils)
            }

            "no_retries" -> {
                dialog.ok(game.imageUtils)
            }

            "options" -> {
                dialog.close(game.imageUtils)
            }

            "perks" -> {
                dialog.close(game.imageUtils)
            }

            "placing" -> {
                dialog.close(game.imageUtils)
            }

            "purchase_alarm_clock" -> {
                // Player ran out of free Alarm Clocks for the career. The game offers to buy one
                // for 10 carats. Decision is driven by `racing.alarmClockPolicy` and the grade
                // of the most recent race (tracked on Racing.lastRaceGrade):
                //   - "Never"        -> always cancel.
                //   - "GoalRaces"    -> spend only to retry a lost goal race.
                //   - "G1Only"       -> spend only if last race was G1.
                //   - "G1AndFinale"  -> spend for G1 or any scenario finale race (RaceGrade.FINALE: turns 73-75 in URA Finale, Unity Cup, Trackblazer, Grand Concert; turn 78 in Grandmasters).
                //   - "Always"       -> always spend.
                // Falls back to "Never" for unknown policies or if race grade is somehow unavailable
                // (e.g., misc tasks where this dialog shouldn't fire anyway).
                if (game.task !is Campaign) {
                    MessageLog.i(TAG, "[DIALOG] Purchase Alarm Clock reached a non-career task; closing without spending Carats.")
                    if (!dialog.close(game.imageUtils)) {
                        return DialogHandlerResult.Unhandled(dialog)
                    }
                    return DialogHandlerResult.Handled(dialog)
                }
                val disableRaceRetries = SettingsHelper.getBooleanSetting("racing", "disableRaceRetries", false)
                val policy = SettingsHelper.getStringSetting("racing", "alarmClockPolicy", "Never")
                val grade = (game.task as? Campaign)?.getActiveRaceGradeForAlarmClock()
                val lostGoalRace = (game.task as? Campaign)?.isRetryingLostGoalRace() ?: false
                val shouldSpend = Racing.alarmClockPurchaseAllowed(policy, grade, lostGoalRace, disableRaceRetries)
                if (shouldSpend) {
                    MessageLog.i(TAG, "[DIALOG] Out of free Alarm Clocks. Spending 10 carats to retry (policy='$policy', grade=$grade, lostGoalRace=$lostGoalRace).")
                    dialog.ok(game.imageUtils)
                } else {
                    MessageLog.i(
                        TAG,
                        "[DIALOG] Out of free Alarm Clocks. Skipping carats spend (disableRaceRetries=$disableRaceRetries, policy='$policy', grade=$grade, lostGoalRace=$lostGoalRace). Continuing without retry.",
                    )
                    // Flag this race's retry as exhausted only once Cancel actually closed the popup, or the loop
                    // cancel popup -> retry screen -> tap retry -> popup reopens never exits. Routed through a public Campaign method since racing is `protected`.
                    val declineResult =
                        declineCampaignAlarmClock(
                            dialog = dialog,
                            closeDialog = { dialog.close(game.imageUtils) },
                            markSkipped = { (game.task as? Campaign)?.markAlarmClockPolicySkipped() },
                        )
                    if (declineResult !is DialogHandlerResult.Handled) return declineResult
                }
            }

            "purchase_daily_race_ticket" -> {
                MessageLog.i(TAG, "[DIALOG] Purchase Daily Race Ticket reached dialog handler; closing without spending Carats.")
                if (!dialog.close(game.imageUtils)) {
                    return DialogHandlerResult.Unhandled(dialog)
                }
                return DialogHandlerResult.Handled(dialog)
            }

            "quick_mode_settings" -> {
                val bbox =
                    BoundingBox(
                        x = game.imageUtils.relX(0.0, 160),
                        y = game.imageUtils.relY(0.0, 770),
                        w = game.imageUtils.relWidth(70),
                        h = game.imageUtils.relHeight(460),
                    )
                val optionLocations: ArrayList<Point> =
                    IconHorseshoe.findAll(
                        game.imageUtils,
                        region = bbox.toIntArray(),
                        confidence = 0.0,
                    )

                if (optionLocations.size == 4) {
                    Log.d(TAG, "[DEBUG] handleDialogs:: quick_mode_settings: Using findAll method.")
                    val loc: Point = optionLocations[1]
                    game.tap(loc.x, loc.y, IconHorseshoe.template.path)
                } else {
                    Log.d(TAG, "[DEBUG] handleDialogs:: quick_mode_settings: Using image OCR method.")
                    // Fallback to image detection.
                    RadioCareerQuickShortenAllEvents.click(game.imageUtils)
                }

                dialog.ok(game.imageUtils)
            }

            "race_details" -> {
                if (game.task !is Campaign) {
                    return DialogHandlerResult.Unhandled(dialog)
                }
                dialog.ok(game.imageUtils)
            }

            "race_recommendations" -> {
                ButtonRaceRecommendationsCenterStage.click(game.imageUtils)
                Checkbox.click(game.imageUtils)
                dialog.ok(game.imageUtils)
            }

            "recreation", "rest", "rest_and_recreation" -> {
                // Two dialogs share the "Recreation" title: the classic confirmation and the Pal-card partner picker,
                // which has no OK button (the clicks below silently no-op and the campaign loops). With partner rows
                // visible, take the trainee outing: always selectable, unlike the Pal row, dark once its event chain completes.
                lastConfirmedRecoveryDialogName =
                    handleRecoveryDialogAction(
                        dialogName = dialog.name,
                        hasTraineeRow = { LabelRecreationUmamusume.check(game.imageUtils) },
                        clickTraineeRow = { LabelRecreationUmamusume.click(game.imageUtils) },
                        clickOk = { dialog.ok(game.imageUtils) },
                        clickClose = { dialog.close(game.imageUtils) },
                        waitForLoading = { game.waitForLoading() },
                        onCancelled = { markRecoveryDialogCancelled(it) },
                    )
            }

            "scheduled_races" -> {
                dialog.close(game.imageUtils)
            }

            "schedule_settings" -> {
                dialog.close(game.imageUtils)
            }

            "skill_details" -> {
                dialog.close(game.imageUtils)
            }

            "song_acquired" -> {
                dialog.close(game.imageUtils)
            }

            "spark_details" -> {
                dialog.close(game.imageUtils)
            }

            "sparks" -> {
                dialog.close(game.imageUtils)
            }

            "team_info" -> {
                dialog.close(game.imageUtils)
            }

            "unity_cup_available" -> {
                dialog.close(game.imageUtils)
            }

            "unmet_requirements" -> {
                dialog.close(game.imageUtils)
            }

            // Skill List Dialogs.
            "skill_list_confirmation" -> {
                if (game.task !is Campaign) {
                    return DialogHandlerResult.Unhandled(dialog)
                }
                // Only the lesson spend loop, after its verify-before-Learn gate, may press a Grand Concert lesson Learn.
                if (grandConcertLessonConfirmationShowing()) {
                    MessageLog.w(TAG, "[GRAND_CONCERT] A lesson Learn dialog reached the generic dialog handler. Cancelling it; only the lesson spend loop learns.")
                    dialog.close(game.imageUtils)
                    game.wait(0.8)
                    return DialogHandlerResult.Handled(dialog)
                }
                var learnCaptureGen = 0L
                val learned =
                    confirmValidatedSkillListLearn(
                        isStopped = ::isGestureAborted,
                        capture = {
                            learnCaptureGen = OwnUiForeground.generation()
                            game.imageUtils.getSourceBitmap()
                        },
                        inspect = { freshBitmap ->
                            val bannerUp = DialogUtils.check(game.imageUtils, sourceBitmap = freshBitmap)
                            val title =
                                if (bannerUp) {
                                    try {
                                        DialogUtils.getTitle(game.imageUtils, freshBitmap, logOnMiss = false)
                                    } catch (e: InterruptedException) {
                                        throw e
                                    } catch (_: Exception) {
                                        null
                                    }
                                } else {
                                    null
                                }
                            SkillListLearnDialogRead(
                                bannerVisible = bannerUp,
                                dialogTitle = title,
                                isGrandConcertLesson = grandConcertLessonConfirmationShowing(freshBitmap),
                                hasLearn = bannerUp && ButtonLearn.check(game.imageUtils, sourceBitmap = freshBitmap),
                                hasCancel = bannerUp && ButtonCancel.check(game.imageUtils, sourceBitmap = freshBitmap),
                            )
                        },
                        clickLearn = { validatedBitmap ->
                            ButtonLearn.clickValidated(
                                imageUtils = game.imageUtils,
                                sourceBitmap = validatedBitmap,
                                isStopped = ::isGestureAborted,
                                expectedGeneration = learnCaptureGen,
                            )
                        },
                    )
                if (!learned) {
                    return DialogHandlerResult.Unhandled(dialog)
                }

                // This dialog takes longer to close than others. Add an extra delay to make sure we don't skip anything.
                game.wait(1.0)
            }

            "skill_list_confirm_exit" -> {
                if (game.task !is Campaign) {
                    return DialogHandlerResult.Unhandled(dialog)
                }
                var exitCaptureGen = 0L
                val confirmed =
                    confirmValidatedSkillListExit(
                        isStopped = ::isGestureAborted,
                        capture = {
                            exitCaptureGen = OwnUiForeground.generation()
                            game.imageUtils.getSourceBitmap()
                        },
                        inspect = { freshBitmap ->
                            val bannerUp = DialogUtils.check(game.imageUtils, sourceBitmap = freshBitmap)
                            val title =
                                if (bannerUp) {
                                    try {
                                        DialogUtils.getTitle(game.imageUtils, freshBitmap, logOnMiss = false)
                                    } catch (e: InterruptedException) {
                                        throw e
                                    } catch (_: Exception) {
                                        null
                                    }
                                } else {
                                    null
                                }
                            SkillListExitDialogRead(
                                bannerVisible = bannerUp,
                                dialogTitle = title,
                                hasOk = bannerUp && ButtonOk.check(game.imageUtils, sourceBitmap = freshBitmap),
                                hasCancel = bannerUp && ButtonCancel.check(game.imageUtils, sourceBitmap = freshBitmap),
                            )
                        },
                        clickOk = { validatedBitmap ->
                            ButtonOk.clickValidated(
                                imageUtils = game.imageUtils,
                                sourceBitmap = validatedBitmap,
                                isStopped = ::isGestureAborted,
                                expectedGeneration = exitCaptureGen,
                            )
                        },
                    )
                if (!confirmed) {
                    return DialogHandlerResult.Unhandled(dialog)
                }
            }

            "skills_learned" -> {
                dialog.close(game.imageUtils)
            }

            else -> {
                // Shared-dialog level (deepest in the chain): not a cross-cutting dialog, so it cascades up to the owning
                // campaign handler. DEBUG, not WARN: the real "nobody handled it" warning comes from the most-derived else.
                Log.d(TAG, "[DEBUG] handleDialogs:: Dialog \"${dialog.name}\" is not a shared dialog; cascading to the campaign handler.")
                return DialogHandlerResult.Unhandled(dialog)
            }
        }

        if (lastConfirmedRecoveryDialogName != null) {
            pendingRecoveryDialog.name = lastConfirmedRecoveryDialogName
        }

        game.wait(0.5)
        return DialogHandlerResult.Handled(dialog)
    }

    /** Accepts the Data Download prompt with OK, never Cancel, and starts the no-tap wait while it runs ([Game.dataDownloadActive]). */
    private fun handleDataDownload(dialog: DialogInterface) {
        if (!ButtonOk.click(game.imageUtils)) {
            dataDownloadOkMisses++
            if (dataDownloadOkMisses >= Game.DATA_DOWNLOAD_OK_MISS_LIMIT) stopForDataDownloadPrompt(dialog)
            MessageLog.w(TAG, "[DIALOG] ${dialog.title} shows no OK button ($dataDownloadOkMisses/${Game.DATA_DOWNLOAD_OK_MISS_LIMIT}). Leaving it up.")
            return
        }
        dataDownloadOkMisses = 0
        game.dataDownloadAcceptedAtMs = SystemClock.elapsedRealtime()
        MessageLog.i(TAG, "[DIALOG] ${dialog.title}: tapped OK. Waiting up to ${Game.LOADING_HARD_LIMIT_MS / 60_000} minutes for the game data, tapping nothing.")
    }

    private fun grandConcertLessonConfirmationShowing(sourceBitmap: Bitmap? = null): Boolean {
        if (!GrandConcert.isGrandConcert(game.scenario)) return false
        val bitmap = sourceBitmap ?: game.imageUtils.getSourceBitmap()
        if (!isMappedSurface(bitmap.width, bitmap.height)) return false
        return grandConcertLessonConfirmationPresent(SparkPixelSampler { x, y -> bitmap.getPixel(x, y) }, bitmap.width, bitmap.height)
    }

    /** Stops the run with its own reason after [Game.DATA_DOWNLOAD_OK_MISS_LIMIT] looks without an OK button, rather than let the dialog streak end it as dead gestures. Taps nothing. */
    private fun stopForDataDownloadPrompt(dialog: DialogInterface): Nothing {
        val reason = "The game asked to download additional data, and the ${dialog.title} prompt's OK button was not found. Answer the prompt in the game (OK, or Title Screen for a data update), let any download finish, then press Start again."
        StartModule.queueStopKey = "DATA_DOWNLOAD_PROMPT"
        StartModule.queueStopReason = reason
        StartModule.queueStopRequested = true
        MessageLog.e(TAG, "[DIALOG] $reason")
        throw InterruptedException(reason)
    }

    /** Stops the run with its own reason. Taps nothing; between runs with a career in flight the same dialog stops with this key. */
    private fun stopForSessionError(dialog: DialogInterface): Nothing {
        val reason = "The game showed ${dialog.title} and needs to go back to its title screen. Tap Title Screen in the game, wait for its home screen, then press Start again."
        StartModule.queueStopKey = "SESSION_EXPIRED"
        StartModule.queueStopReason = reason
        StartModule.queueStopRequested = true
        MessageLog.e(TAG, "[DIALOG] $reason")
        throw InterruptedException(reason)
    }

    /**
     * Retry only, after the budget's pause. Title Screen is never tapped mid-career (it abandons the loaded
     * career). A dialog with no Retry stays up and keeps counting against the budget.
     */
    private fun handleConnectionError(dialog: DialogInterface) {
        when (val decision = game.connectionBudget.onError()) {
            is ConnectionOutageBudget.Decision.Retry -> {
                if (decision.attempt == 1) SessionTally.connectionHolds.incrementAndGet()
                val outageSeconds = decision.elapsedMs / 1000
                if (decision.waitMs > 0) {
                    MessageLog.w(TAG, "[CONNECTION] ${dialog.title} (attempt ${decision.attempt}, outage ${outageSeconds}s so far). Waiting ${decision.waitMs / 1000}s before Retry.")
                    game.wait(decision.waitMs / 1000.0, skipWaitingForLoading = true)
                } else {
                    MessageLog.w(TAG, "[CONNECTION] ${dialog.title} (attempt ${decision.attempt}). Tapping Retry.")
                }
                if (!ButtonRetry.click(game.imageUtils)) {
                    MessageLog.w(TAG, "[CONNECTION] ${dialog.title} shows no Retry button. Leaving it up; the outage budget keeps counting.")
                }
                game.wait(0.5)
            }
            is ConnectionOutageBudget.Decision.GiveUp -> {
                val reason =
                    "The game could not reconnect: ${dialog.title} for ${decision.elapsedMs / 60_000} minutes over ${decision.attempts} retries. " +
                        "Stopping the run as a connection error."
                MessageLog.e(TAG, "[CONNECTION] $reason")
                if (DiscordUtils.enableDiscordNotifications) {
                    DiscordUtils.queue.add("```diff\n- ${MessageLog.getSystemTimeString()} $reason\n```")
                }
                game.connectionLostReason = reason
                throw ConnectionLostException(reason)
            }
        }
    }
}

/**
 * Executes a turn-advancing recovery dialog action ("rest", "recreation", "rest_and_recreation")
 * and returns the dialog name only when the confirming tap succeeded (never on close/cancel or failed click).
 */
internal fun handleRecoveryDialogAction(
    dialogName: String,
    hasTraineeRow: () -> Boolean,
    clickTraineeRow: () -> Boolean,
    clickCheckbox: () -> Boolean = { false },
    clickOk: () -> Boolean,
    clickClose: () -> Boolean,
    waitForLoading: () -> Unit,
    onCancelled: (String) -> Unit = {},
): String? =
    when (dialogName) {
        "recreation" -> {
            if (hasTraineeRow()) {
                val confirmed = clickTraineeRow()
                if (!confirmed && clickClose()) onCancelled(dialogName)
                waitForLoading()
                if (confirmed) dialogName else null
            } else {
                // Leave the game's "Do not show again" box unticked so the player's Options > Career confirmation setting stays intact.
                if (clickOk()) dialogName else null
            }
        }

        "rest", "infirmary", "rest_and_recreation" -> {
            if (clickOk()) dialogName else null
        }

        else -> null
    }

/**
 * Reconciles a pending confirmed recovery dialog for direct [DialogHandler.handleDialogs] callers
 * once no dialog is detected and no dialog banner remains visible. Skipped while
 * [Task.tryHandleAllDialogs] is driving the loop so reconciliation never fires twice.
 */
internal fun reconcileDirectHandleDialogs(
    insideLoop: Boolean,
    pendingState: PendingRecoveryDialog,
    isDialogBannerVisible: () -> Boolean,
    onReconciled: (String) -> Unit,
) {
    if (insideLoop) return
    val pending = pendingState.name ?: return
    if (isDialogBannerVisible()) return
    pendingState.name = null
    onReconciled(pending)
}
