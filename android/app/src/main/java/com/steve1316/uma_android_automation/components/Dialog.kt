/**
 * Defines Dialog components.
 *
 * A dialog is just any pop-up window on the screen. These typically have one or two buttons.
 *
 * Adding a New Dialog:
 *
 * After creating your DialogInterface object, you must add this object to the [DialogObjects.items] list. Please add it in alphabetical order for readability.
 *
 * Example usage:
 *
 * // Call the centralized handler through the campaign or game. val result: DialogHandlerResult = campaign.handleDialogs()
 *
 * // Or pass arguments via the map. campaign.handleDialogs(args = mapOf("overrideIgnoreConsecutiveRaceWarning" to true))
 *
 * Example usage:
 * ```
 * // Call the centralized handler through the campaign or game.
 * val result: DialogHandlerResult = campaign.handleDialogs()
 *
 * // Or pass arguments via the map.
 * campaign.handleDialogs(args = mapOf("overrideIgnoreConsecutiveRaceWarning" to true))
 *
 * // Example of how logic is implemented within a DialogHandler:
 * open fun handleDialogs(dialog: DialogInterface? = null, args: Map<String, Any> = mapOf()): DialogHandlerResult {
 *     val dialog = dialog ?: DialogUtils.getDialog(game.imageUtils) ?: return DialogHandlerResult.NoDialogDetected
 *     when (dialog.name) {
 *         "open_soon" -> {
 *             game.notificationMessage = "open_soon"
 *             MessageLog.i(TAG, "\n[DIALOG] Open Soon!")
 *             dialog.close(game.imageUtils)
 *         }
 *         "continue_career" -> {
 *             dialog.close(imageUtils=game.imageUtils)
 *             MessageLog.i(TAG, "\n[DIALOG] Continue Career")
 *         }
 *         else -> {
 *             MessageLog.i(TAG, "\n[DIALOG] ${dialog.name}")
 *             dialog.close(imageUtils=game.imageUtils)
 *             return DialogHandlerResult.Unhandled(dialog)
 *         }
 *     }
 *     return DialogHandlerResult.Handled(dialog)
 * }
 * ```
 */

package com.steve1316.uma_android_automation.components

import android.graphics.Bitmap
import com.steve1316.automation_library.utils.MessageLog
import com.steve1316.automation_library.utils.TextUtils
import com.steve1316.uma_android_automation.MainActivity
import com.steve1316.uma_android_automation.StartModule
import com.steve1316.uma_android_automation.components.BaseComponentInterface
import com.steve1316.uma_android_automation.types.BoundingBox
import com.steve1316.uma_android_automation.utils.CanonicalScreen
import com.steve1316.uma_android_automation.utils.CustomImageUtils
import com.steve1316.uma_android_automation.utils.ScreenBand
import com.steve1316.uma_android_automation.utils.SparkPixelSampler
import com.steve1316.uma_android_automation.utils.grandConcertBonusesUpdatedPresent
import com.steve1316.uma_android_automation.utils.grandmastersWisdomAcquiredDialogPresent
import com.steve1316.uma_android_automation.utils.isMappedSurface
import com.steve1316.uma_android_automation.utils.onScreen
import org.opencv.core.Point

/** Utility class for detecting and handling dialogs in the game. */
object DialogUtils {
    private val TAG: String = "[${MainActivity.loggerTag}]DialogUtils"

    /** List of templates used to detect the title bar gradient of a dialog. */
    private val titleGradientTemplates: List<String> =
        listOf(
            // The legacy _0/_1 swatches only weakly correlate (~0.70 CCOEFF, below the 0.8 threshold)
            // with the current header rendering, so getTitle found no title bar and detection of every
            // title dialog broke. This recaptured swatch is listed first so the strong match wins.
            "components/dialog/dialog_title_gradient_2",
            "components/dialog/dialog_title_gradient_0",
            "components/dialog/dialog_title_gradient_1",
            // Not a gradient: the first-win "TROPHY WON!" popup uses a green celebration banner
            // as its header, so without this anchor neither check() nor getTitle can see the
            // popup at all and it rides the unknown-screen recovery instead (~100s of race
            // budget burned after a first-time race win). Last so standard dialogs match first.
            "components/label/trophy_won",
        )

    /** List of dialogs that are considered dangerous because they may involve real-world purchases. Detection of these dialogs will cause the bot to stop immediately. */
    private val dangerousDialogs: List<DialogInterface> =
        listOf(
            DialogAgeConfirmation,
            DialogPurchaseCarats,
        )

    /**
     * Fixed confidence bar for the Home screen's dialog-banner guard so lowering
     * `debug.templateMatchConfidence` (0.5-1.0) never lets legacy `dialog_title_gradient_1`
     * (~0.74-0.77 on real Home frames) fire a false dialog hit and block launches.
     */
    internal const val HOME_DIALOG_BANNER_CONFIDENCE: Double = 0.8

    /**
     * Check if any dialog is currently displayed on the screen.
     *
     * Restricts the search to [Region.topHalf] since title-gradient banners always render in the
     * upper portion - roughly halving template-matching cost on every Campaign.process() iteration.
     *
     * @param imageUtils The CustomImageUtils instance used to find the dialog.
     * @param tries The number of times to attempt to find the image (only honored when
     *   sourceBitmap is null; retrying a fixed bitmap would re-check identical pixels).
     * @param sourceBitmap Optional pre-captured screen bitmap. When provided, all template
     *   checks share it instead of taking a fresh screenshot per template.
     * @param customConfidence Optional fixed confidence threshold (> 0.0 overrides the player's
     *   `debug.templateMatchConfidence` slider).
     * @return True if a dialog was detected, false otherwise.
     */
    @JvmOverloads
    fun check(
        imageUtils: CustomImageUtils,
        tries: Int = 1,
        sourceBitmap: Bitmap? = null,
        customConfidence: Double = 0.0,
    ): Boolean {
        if (sourceBitmap != null) {
            for (template in titleGradientTemplates) {
                if (imageUtils.findImageWithBitmap(
                        template,
                        sourceBitmap,
                        region = Region.topHalf,
                        customConfidence = customConfidence,
                        suppressError = true,
                    ) != null
                ) {
                    return true
                }
            }
            return titleFromPixels(sourceBitmap) != null
        }

        var loc: Point? = null
        for (template in titleGradientTemplates) {
            // Search for the dialog title gradient templates.
            loc = imageUtils.findImage(template, region = Region.topHalf, tries = tries, confidence = customConfidence, suppressError = true).first
            if (loc != null) {
                break
            }
        }
        return loc != null || titleFromPixels(imageUtils.getSourceBitmap()) != null
    }

    /**
     * Names dialogs whose stylized headers OCR cannot reliably read:
     * - Grand Concert "Bonuses Updated!" (yellow script on a green band; the band and button match
     *   ordinary centred dialogs, so the yellow script share must also pass)
     * - Grandmasters "Wisdom Acquired!" (stylized header over the goddess card + Close/Confirm row)
     *
     * Returning the canonical title here lets [readTitle] suppress false `[ERROR] getTitle` logs
     * and lets [getDialog] resolve the dialog directly on the first pass.
     */
    fun titleFromPixels(bitmap: Bitmap): String? {
        if (!isMappedSurface(bitmap.width, bitmap.height)) return null
        return titleFromPixels(SparkPixelSampler { x, y -> bitmap.getPixel(x, y) }.onScreen(ScreenBand.DIALOG, bitmap.width, bitmap.height))
    }

    fun titleFromPixels(sampler: SparkPixelSampler): String? =
        when {
            grandConcertBonusesUpdatedPresent(sampler) && bonusesUpdatedScriptShare(sampler) >= BONUSES_SCRIPT_MIN_SHARE ->
                DialogBonusesUpdated.title
            grandmastersWisdomAcquiredDialogPresent(sampler, 1080, 1920) ->
                DialogWisdomAcquired.title
            else -> null
        }

    internal fun titleOrPixelFallback(readTitle: String?, sampler: SparkPixelSampler): String? = readTitle ?: titleFromPixels(sampler)

    /** Share of the title band that is yellow-green: ~0.13 on the popup, 0.0 on ordinary dialog headers. */
    private fun bonusesUpdatedScriptShare(sampler: SparkPixelSampler): Double {
        var hits = 0
        var total = 0
        for (y in 525..655 step 4) {
            for (x in 110..985 step 4) {
                val argb = sampler.argb(x, y)
                val r = (argb shr 16) and 0xFF
                val g = (argb shr 8) and 0xFF
                val b = argb and 0xFF
                if (r > 200 && g > 235 && b < 130) hits++
                total++
            }
        }
        return hits.toDouble() / total
    }

    private const val BONUSES_SCRIPT_MIN_SHARE = 0.05

    /**
     * Get the title bar text of any dialog currently on the screen.
     *
     * @param imageUtils The CustomImageUtils instance used to find the dialog.
     * @param bitmap Optional bitmap to use when looking for a dialog. If not specified, a screenshot will be taken and used instead.
     * @param logOnMiss Whether an unmatched title logs at ERROR. The between-run read hits this on
     * every unlisted banner it sees, once per tick, so it passes false to keep that noise out of the
     * log without changing what happens in-career, where an ERROR here is still worth a look.
     * @return The text of the dialog's title bar if one was found, else NULL.
     */
    fun getTitle(imageUtils: CustomImageUtils, bitmap: Bitmap? = null, logOnMiss: Boolean = true): String? {
        val bitmap: Bitmap = bitmap ?: imageUtils.getSourceBitmap()
        return readTitle(imageUtils, bitmap, logOnMiss) ?: titleFromPixels(bitmap)
    }

    internal data class DialogBannerMatch(
        val location: Point,
        val templateWidth: Int,
        val templateHeight: Int,
    )

    /**
     * Groups dialog title-banner hits into vertical row clusters so repeated horizontal hits on one
     * banner stay one dialog while stacked modals at distinct Y coordinates form separate clusters.
     */
    internal fun clusterBannerRows(
        matches: List<DialogBannerMatch>,
        rowTolerancePx: Double = 60.0,
    ): List<List<DialogBannerMatch>> {
        if (matches.isEmpty()) return emptyList()
        val sorted = matches.sortedBy { it.location.y }
        val clusters = mutableListOf<MutableList<DialogBannerMatch>>()
        for (match in sorted) {
            val last = clusters.lastOrNull()
            if (last != null && kotlin.math.abs(match.location.y - last.first().location.y) <= rowTolerancePx) {
                last += match
            } else {
                clusters += mutableListOf(match)
            }
        }
        return clusters
    }

    /**
     * Picks the active dialog banner from vertical [clusters]. When [rejectStacked] is true and
     * multiple vertical banner rows are visible, returns null so callers such as Multi-Race confirm
     * refuse to act on a stacked modal. Otherwise selects the brightest cluster so an undimmed
     * foreground modal beats a dimmed background dialog under brightness-invariant template matching.
     */
    internal fun resolveBannerClustersForTitleRead(
        clusters: List<List<DialogBannerMatch>>,
        rejectStacked: Boolean,
        screenWidth: Int = 1080,
        meanLuminanceAt: (DialogBannerMatch) -> Double,
    ): DialogBannerMatch? {
        if (clusters.isEmpty()) return null
        if (rejectStacked && clusters.size > 1) return null
        val reps =
            clusters.map { cluster ->
                cluster.minBy { match ->
                    val x = match.location.x - (match.templateWidth / 2.0)
                    minOf(x, screenWidth - x).coerceAtLeast(0.0)
                }
            }
        if (reps.size == 1) return reps.first()
        return reps.maxByOrNull { meanLuminanceAt(it) }
    }

    private fun meanBannerLuminance(bitmap: Bitmap, match: DialogBannerMatch): Double {
        val halfW = (match.templateWidth / 2).coerceAtLeast(1)
        val halfH = (match.templateHeight / 2).coerceAtLeast(1)
        val left = (match.location.x.toInt() - halfW).coerceIn(0, (bitmap.width - 1).coerceAtLeast(0))
        val top = (match.location.y.toInt() - halfH).coerceIn(0, (bitmap.height - 1).coerceAtLeast(0))
        val right = (match.location.x.toInt() + halfW).coerceIn(left, (bitmap.width - 1).coerceAtLeast(0))
        val bottom = (match.location.y.toInt() + halfH).coerceIn(top, (bitmap.height - 1).coerceAtLeast(0))
        var sum = 0.0
        var count = 0
        for (py in top..bottom step 4) {
            for (px in left..right step 4) {
                val argb = bitmap.getPixel(px, py)
                val r = (argb shr 16) and 0xFF
                val g = (argb shr 8) and 0xFF
                val b = argb and 0xFF
                sum += 0.299 * r + 0.587 * g + 0.114 * b
                count++
            }
        }
        return if (count > 0) sum / count else 0.0
    }

    private fun collectGradientBannerClusters(imageUtils: CustomImageUtils, bitmap: Bitmap): List<List<DialogBannerMatch>> {
        val matches = mutableListOf<DialogBannerMatch>()
        for (template in titleGradientTemplates) {
            if (template == "components/label/trophy_won") continue
            val hits = imageUtils.findAllWithBitmap(template, sourceBitmap = bitmap, region = Region.topHalf)
            if (hits.isEmpty()) continue
            val templateBitmap = imageUtils.getTemplateBitmap(template.substringAfterLast('/'), "images/" + template.substringBeforeLast('/')) ?: continue
            val (w, h) =
                try {
                    templateBitmap.width to templateBitmap.height
                } finally {
                    if (!templateBitmap.isRecycled) {
                        templateBitmap.recycle()
                    }
                }
            for (hit in hits) {
                matches += DialogBannerMatch(hit, w, h)
            }
        }
        val rowTolerancePx = (bitmap.height * 0.032).coerceAtLeast(36.0)
        return clusterBannerRows(matches, rowTolerancePx = rowTolerancePx)
    }

    /** True when two or more vertically separated dialog title banners are visible simultaneously (stacked modals). */
    internal fun hasStackedDialogBanners(imageUtils: CustomImageUtils, bitmap: Bitmap): Boolean =
        collectGradientBannerClusters(imageUtils, bitmap).size > 1

    private fun readTitle(imageUtils: CustomImageUtils, bitmap: Bitmap, logOnMiss: Boolean): String? {
        val clusters = collectGradientBannerClusters(imageUtils, bitmap)
        val banner =
            resolveBannerClustersForTitleRead(clusters, rejectStacked = false, screenWidth = bitmap.width) {
                meanBannerLuminance(bitmap, it)
            }
        if (banner == null) {
            // The trophy banner anchor names its dialog outright: the "TROPHY WON!" WordArt
            // defeats OCR (reads empty, tripping the empty-text bail below), so the popup
            // can never be identified through the text pipeline.
            val trophyHit =
                imageUtils.findImageWithBitmap(
                    "components/label/trophy_won",
                    sourceBitmap = bitmap,
                    suppressError = true,
                )
            return if (trophyHit != null) DialogTrophyWon.title else null
        }

        // Calculate the top-left coordinates and the bounding box of the title.
        val x = banner.location.x - (banner.templateWidth / 2.0)
        val y = banner.location.y - (banner.templateHeight / 2.0)

        // The title bar's gradient pattern repeats, so a template match can land anywhere along
        // the bar rather than strictly at its left edge. The bar is horizontally centered, so
        // reflect the detected edge around the screen center to recover the true (smaller) left
        // edge. Keeps the already-correct case unchanged while preventing the negative width
        // (clamped to a useless 1px OCR region) when the match lands right of center.
        val leftEdgeX = minOf(x, CanonicalScreen.width - x)

        val bbox =
            BoundingBox(
                imageUtils.relX(leftEdgeX, 0),
                imageUtils.relY(y, 0),
                imageUtils.relWidth((CanonicalScreen.width - (leftEdgeX * 2)).toInt()),
                imageUtils.relHeight(banner.templateHeight),
            )

        // Perform OCR on the identified title region.
        var text: String =
            imageUtils.performOCROnRegion(
                bitmap,
                bbox.x,
                bbox.y,
                bbox.w,
                bbox.h,
                useThreshold = true,
                useGrayscale = true,
                scale = 1.0,
                ocrEngine = "mlkit",
                debugName = "dialogTitle",
            )

        // Low-contrast banners blank out or fragment under thresholding (for example reading "" or
        // garbled "A R" on a ~222-gray banner below the 230 ocrThreshold). Retry without
        // thresholding on an empty or unmatched read so the engine reads the grayscale banner directly.
        fun readTitleWithoutThreshold(): String =
            imageUtils.performOCROnRegion(
                bitmap,
                bbox.x,
                bbox.y,
                bbox.w,
                bbox.h,
                useThreshold = false,
                useGrayscale = true,
                scale = 1.0,
                ocrEngine = "mlkit",
                debugName = "dialogTitleNoThreshold",
            )

        var retriedWithoutThreshold = false
        if (text == "") {
            text = readTitleWithoutThreshold()
            retriedWithoutThreshold = true
        }

        if (text == "") {
            return null
        }

        // Perform fuzzy matching against known dialog titles.
        val match: String? = matchDialogTitle(text)
        if (match != null) {
            return match
        }
        if (!retriedWithoutThreshold) {
            val fallbackMatch = resolveDialogTitleFallback(text, ::readTitleWithoutThreshold)
            if (fallbackMatch != null) {
                return fallbackMatch
            }
        }

        // Attempt to find known titles with different fonts if detection fails.
        if (match == null) {
            val croppedBitmap: Bitmap? =
                imageUtils.createSafeBitmap(
                    bitmap,
                    bbox.x,
                    bbox.y,
                    bbox.w,
                    bbox.h,
                    "Dialog::getTitle cropped",
                )
            if (croppedBitmap == null) {
                return null
            }

            // Check for the "Trophy Won" dialog as a special case.
            if (LabelTrophyWonDialogTitle.check(imageUtils, sourceBitmap = croppedBitmap)) {
                return DialogTrophyWon.title
            }

            if (logOnMiss && titleFromPixels(bitmap) == null) {
                MessageLog.e(TAG, "[ERROR] getTitle:: Failed to match any dialogs to the extracted title: $text")
            } else {
                MessageLog.v(TAG, "[INFO] getTitle:: Failed to match any dialogs to the extracted title: $text")
            }
            return null
        }

        return match
    }

    /**
     * Retries title matching on an unthresholded grayscale read when the thresholded pass returned
     * unmatched noise (e.g. "A R"). Returns the matched canonical dialog title, or null if the
     * unthresholded read is also blank or unmatched.
     */
    internal fun resolveDialogTitleFallback(
        thresholdedText: String,
        readUnthresholded: () -> String,
        matchTitle: (String) -> String? = ::matchDialogTitle,
    ): String? {
        if (thresholdedText.isNotEmpty() && matchTitle(thresholdedText) != null) {
            return matchTitle(thresholdedText)
        }
        val fallback = readUnthresholded()
        if (fallback.isEmpty()) return null
        return matchTitle(fallback)
    }

    /**
     * Reads raw OCR candidates from the topmost visible dialog title banner without restricting
     * matches to [DialogObjects.items]. Returns an empty list when no banner is found or OCR
     * produces no text, or [DialogTrophyWon.title] when the trophy header anchor matches.
     */
    internal fun readDialogBannerTexts(imageUtils: CustomImageUtils, bitmap: Bitmap): List<String> {
        val clusters = collectGradientBannerClusters(imageUtils, bitmap)
        if (clusters.isEmpty()) {
            val trophyHit = imageUtils.findImageWithBitmap("components/label/trophy_won", sourceBitmap = bitmap, suppressError = true)
            return if (trophyHit != null) listOf(DialogTrophyWon.title) else emptyList()
        }
        val banner =
            resolveBannerClustersForTitleRead(clusters, rejectStacked = true, screenWidth = bitmap.width) {
                meanBannerLuminance(bitmap, it)
            } ?: return emptyList()
        val x = banner.location.x - (banner.templateWidth / 2.0)
        val y = banner.location.y - (banner.templateHeight / 2.0)
        val leftEdgeX = minOf(x, CanonicalScreen.width - x)
        val bbox =
            BoundingBox(
                imageUtils.relX(leftEdgeX, 0),
                imageUtils.relY(y, 0),
                imageUtils.relWidth((CanonicalScreen.width - (leftEdgeX * 2)).toInt()),
                imageUtils.relHeight(banner.templateHeight),
            )
        val results = mutableListOf<String>()
        val thresholded =
            imageUtils.performOCROnRegion(
                bitmap,
                bbox.x,
                bbox.y,
                bbox.w,
                bbox.h,
                useThreshold = true,
                useGrayscale = true,
                scale = 1.0,
                ocrEngine = "mlkit",
                debugName = "dialogTitle",
            ).trim()
        if (thresholded.isNotEmpty()) results += thresholded
        val raw =
            imageUtils.performOCROnRegion(
                bitmap,
                bbox.x,
                bbox.y,
                bbox.w,
                bbox.h,
                useThreshold = false,
                useGrayscale = true,
                scale = 1.0,
                ocrEngine = "mlkit",
                debugName = "dialogTitleNoThreshold",
            ).trim()
        if (raw.isNotEmpty() && raw !in results) results += raw
        return results
    }

    /** The known dialog title [text] reads as, or null. */
    internal fun matchDialogTitle(text: String): String? {
        val match = TextUtils.matchStringInList(text, DialogObjects.items.map { it.title }) ?: return null
        // Jaro-Winkler's prefix boost carries any "Event ..." title to Event Home (0.81 to 0.90), so it needs a closer read.
        if (match == DialogEventHome.title) return TextUtils.matchStringInList(text, listOf(match), threshold = 0.95)
        // The Daily Races "Race Results" screen scores 0.88 against Race Details and was closed as that dialog.
        if (match == DialogRaceDetails.title) return TextUtils.matchStringInList(text, listOf(match), threshold = 0.95)
        // Truncated multi-word OCR of "Final Confirmation" or "Age Confirmation" (or a merged prefix) must not match
        // "Confirmation", while single-token OCR variants within 1 character of the title still resolve.
        if (match == DialogSkillListConfirmation.title) {
            val trimmed = text.trim()
            return if (!trimmed.any { it.isWhitespace() } && kotlin.math.abs(trimmed.length - match.length) <= 1) match else null
        }
        return match
    }

    /**
     * Stop the bot if the specified dialog is in the hardcoded [dangerousDialogs] list.
     *
     * Some dialogs are dangerous because they could lead to real-world purchases. Each one stops the bot with its own reason, without a tap.
     *
     * @param dialog The dialog to check.
     */
    private fun handleDangerousDialogs(dialog: DialogInterface) {
        if (dialog == DialogApplicationUpdated) stopForGameUpdate()
        if (dialog == DialogDataUpdate) stopForDataUpdate()
        if (dialog in dangerousDialogs) stopForPurchasePrompt(dialog)
    }

    /** Stops the run on a Carat purchase or age check. Nothing is tapped: either can lead to a real-money purchase. */
    fun stopForPurchasePrompt(dialog: DialogInterface): Nothing {
        val reason = "The game opened ${dialog.title}, which can lead to a real-money purchase, so the bot stopped without touching it. Close it in the game, then press Start again."
        StartModule.queueStopKey = "PURCHASE_PROMPT"
        StartModule.queueStopReason = reason
        StartModule.queueStopRequested = true
        MessageLog.e(TAG, "[DIALOG] $reason")
        throw InterruptedException(reason)
    }

    /** True when the game's forced update prompt is up. The title is read only under a dialog banner. */
    fun gameUpdatePromptShown(imageUtils: CustomImageUtils, bitmap: Bitmap? = null): Boolean {
        val bitmap: Bitmap = bitmap ?: imageUtils.getSourceBitmap()
        return check(imageUtils, sourceBitmap = bitmap) && getTitle(imageUtils, bitmap, logOnMiss = false) == DialogApplicationUpdated.title
    }

    /** Stops the run on the game's forced update prompt. Its only button opens the store app, so nothing is tapped. */
    fun stopForGameUpdate(): Nothing {
        val reason = "The game asks to be updated from the store. Update the game, then press Start again."
        StartModule.queueStopKey = "GAME_UPDATE_REQUIRED"
        StartModule.queueStopReason = reason
        StartModule.queueStopRequested = true
        MessageLog.e(TAG, "[DIALOG] $reason")
        throw InterruptedException(reason)
    }

    /**
     * Stops the run on the game's Data Update prompt. Its only button, Title Screen, leaves the loaded
     * career, and the download screens after it are not recognised, so nothing is tapped.
     */
    fun stopForDataUpdate(): Nothing {
        val reason = "The game has new data and needs to go back to its title screen to download it. Tap Title Screen in the game, let the download finish, then press Start again."
        StartModule.queueStopKey = "DATA_UPDATE"
        StartModule.queueStopReason = reason
        StartModule.queueStopRequested = true
        MessageLog.e(TAG, "[DIALOG] $reason")
        throw InterruptedException(reason)
    }

    /**
     * Detect and return the [DialogInterface] currently visible on the screen.
     *
     * @param imageUtils The CustomImageUtils instance used to find the dialog.
     * @param bitmap Optional bitmap to use when looking for a dialog. If not specified, a screenshot will be taken and used instead.
     * @return The [DialogInterface] if one was found, else NULL.
     */
    fun getDialog(imageUtils: CustomImageUtils, bitmap: Bitmap? = null): DialogInterface? {
        val bitmap: Bitmap = bitmap ?: imageUtils.getSourceBitmap()
        val title: String = getTitle(imageUtils, bitmap) ?: return null

        // Filter the list of known dialogs for any matches by title.
        val matches: List<DialogInterface> = DialogObjects.items.filter { it.title == title }

        if (matches.isEmpty()) {
            // Throw an exception if getTitle returns a title that is not in our known list.
            throw IllegalStateException("getTitle returned an invalid title: $title")
        }

        if (matches.size == 1) {
            // Handle dangerous dialogs before returning the single match.
            handleDangerousDialogs(matches[0])
            return matches[0]
        }

        // Handle duplicates by checking if the dialog's buttons match what is on screen.
        if (matches.size > 1) {
            for (dialog in matches) {
                if (dialog.buttons.all { button -> button.check(imageUtils, sourceBitmap = bitmap) }) {
                    handleDangerousDialogs(dialog)
                    return dialog
                }
            }
        }

        MessageLog.e(TAG, "[ERROR] getDialog:: Multiple dialogs match the detected title ($title). However, we failed to match any of them to the buttons in the dialog on the screen.")
        return null
    }
}

/** Define the key components and functions for interacting with Dialogs. */
interface DialogInterface {
    /** A unique name used to identify this dialog. */
    val name: String

    /** The on-screen title of the dialog. Multiple dialogs may have the same title. */
    val title: String

    /** List of all the button components within the dialog. If there is a button used to close the dialog, then it MUST be the first entry in this list. */
    val buttons: List<BaseComponentInterface>

    /** The button used primarily to close the dialog. If not specified, the first button in the buttons list will be used. */
    val closeButton: BaseComponentInterface?

    /** The button typically used to accept the dialog. If there is only one button in the dialog, then this may be set to that button. */
    val okButton: BaseComponentInterface?

    /**
     * Close the dialog by clicking the close button.
     *
     * If no close button is specified, then the first button in the [buttons] list is treated as the close button and is clicked.
     *
     * @param imageUtils A reference to a CustomImageUtils instance.
     * @param tries The number of attempts when searching for the button.
     * @return True if the close button was found and clicked.
     */
    fun close(imageUtils: CustomImageUtils, tries: Int = 1): Boolean =
        close(imageUtils = imageUtils, tries = tries, isStopped = ::isStopOrInterruptRequested)

    fun close(
        imageUtils: CustomImageUtils,
        tries: Int = 1,
        isStopped: () -> Boolean,
    ): Boolean {
        if (closeButton == null) {
            return buttons.getOrNull(0)?.click(imageUtils = imageUtils, tries = tries, isStopped = isStopped) ?: false
        }
        return closeButton?.click(imageUtils = imageUtils, tries = tries, isStopped = isStopped) ?: false
    }

    /**
     * Close the dialog by clicking the OK button.
     *
     * If no OK button is defined for this dialog, then the [close] function is called instead.
     *
     * @param imageUtils A reference to a CustomImageUtils instance.
     * @param tries The number of attempts when searching for the button.
     * @return True if the OK button was found and clicked.
     */
    fun ok(imageUtils: CustomImageUtils, tries: Int = 1): Boolean {
        if (okButton == null) {
            return if (buttons.size == 1) {
                close(imageUtils = imageUtils, tries = tries)
            } else {
                false
            }
        }
        return okButton?.click(imageUtils = imageUtils, tries = tries) ?: false
    }
}

/** Store the list of all dialog objects and a mapping of them for easy access. */
object DialogObjects {
    /** List of all [DialogInterface] objects. */
    val items: List<DialogInterface> =
        listOf(
            DialogAccountLink,
            DialogActiveConcertBonuses,
            DialogAgeConfirmation,
            DialogAgendaDetails,
            DialogApplicationUpdated,
            DialogAutoFill,
            DialogAutoSelect,
            DialogAllRewardsEarned,
            DialogBonusesUpdated,
            DialogBonusUmamusumeDetails,
            DialogBorrowCard,
            DialogBorrowCardConfirmation,
            DialogCareer,
            DialogCareerComplete,
            DialogCareerEventDetails,
            DialogCareerProfile,
            DialogChoices,
            DialogChooseRecreationPartner,
            DialogCompleteCareer,
            DialogConcertSkipConfirmation,
            DialogConfirmAutoSelect,
            DialogConfirmExchange,
            DialogConfirmRestoreRP,
            DialogConfirmUse,
            DialogConnectionError,
            DialogConsecutiveRaceWarning,
            DialogContinueCareer,
            DialogDailySale,
            DialogDataDownload,
            DialogDataUpdate,
            DialogDateChanged,
            DialogDisplaySettings,
            DialogDownloadError,
            DialogEpithet,
            DialogEpithets,
            DialogEventHome,
            DialogExchangeComplete,
            DialogExternalLink,
            DialogFans,
            DialogFeaturedCards,
            DialogFinalConfirmation,
            DialogFollowTrainer,
            DialogGiveUp,
            DialogGoalNotReached,
            DialogGoals,
            DialogHelpAndGlossary,
            DialogInfirmary,
            DialogInsufficientFans,
            DialogInsufficientGoalRaceResultPts,
            DialogItemsSelected,
            DialogLog,
            DialogMenu,
            DialogMoodEffect,
            DialogMyAgendas,
            DialogNewScenario,
            DialogNoRetries,
            DialogNotices,
            DialogObtainOutfit,
            DialogOpenSoon,
            DialogOptions,
            DialogOverwrite,
            DialogPerks,
            DialogPlacing,
            DialogPresents,
            DialogPurchaseAlarmClock,
            DialogPurchaseCarats,
            DialogPurchaseDailyRaceTicket,
            DialogQuickModeSettings,
            DialogRaceDetails,
            DialogRacePlayback,
            DialogRaceRecommendations,
            DialogRecreation,
            DialogRegistrationComplete,
            DialogRequestFulfilled,
            DialogRest,
            DialogRestAndRecreation,
            DialogRewardsCollected,
            DialogRunners,
            DialogScheduleRace,
            DialogScheduleCancellation,
            DialogScheduledRaceAvailable,
            DialogScheduledRaces,
            DialogScheduleSettings,
            DialogSessionError,
            DialogSessionVerificationError,
            DialogShop,
            DialogSkillDetails,
            DialogSkillEvolution,
            DialogSkillListConfirmation,
            DialogSkillListConfirmExit,
            DialogSkillsLearned,
            DialogSongAcquired,
            DialogSparkDetails,
            DialogSparks,
            DialogSpecialMissions,
            DialogStrategy,
            DialogStoryUnlocked,
            DialogTeamInfo,
            DialogTrophyWon,
            DialogTrainingItems,
            DialogTryAgain,
            DialogUmamusumeClass,
            DialogUmamusumeDetails,
            DialogUnityCupAvailable,
            DialogUnityCupConfirmation,
            DialogUnlockRequirements,
            DialogUnmetRequirements,
            DialogViewStory,
            DialogWisdomAcquired,
        )

    /** Mapping of each [DialogInterface]'s name to the interface object. */
    val map: Map<String, DialogInterface> = items.associateBy { it.name }
}

// =========================
//      DIALOG OBJECTS
// =========================

/** Title Screen.
 *
 * This dialog also has an "Account Link" button, but we never want to allow the bot to click that, so we won't add it.
 */
object DialogAccountLink : DialogInterface {
    override val name: String = "account_link"
    override val title: String = "Account Link"
    override val closeButton = null
    override val okButton = null
    override val buttons: List<BaseComponentInterface> =
        listOf(
            ButtonLater,
        )
}

/** Grand Concert. The detail panel behind the Bonuses Updated dialog's Confirm; only Close leaves it. */
object DialogActiveConcertBonuses : DialogInterface {
    override val name: String = "active_concert_bonuses"
    override val title: String = "Active Concert Bonuses"
    override val closeButton = null
    override val okButton = null
    override val buttons: List<BaseComponentInterface> =
        listOf(
            ButtonClose,
        )
}

/** Anywhere (ALWAYS THROW ERROR).
 *
 * This dialog has two different OK buttons: ButtonEnter and ButtonOk.
 * However since we never want to handle those buttons, we won't even add them in here.
 */
object DialogAgeConfirmation : DialogInterface {
    override val name: String = "age_confirmation"
    override val title: String = "Age Confirmation"
    override val closeButton = null
    override val okButton = null
    override val buttons: List<BaseComponentInterface> =
        listOf(
            ButtonCancel,
        )
}

/** Career */
object DialogAgendaDetails : DialogInterface {
    override val name: String = "agenda_details"
    override val title: String = "Agenda Details"
    override val closeButton = null
    override val okButton = null
    override val buttons: List<BaseComponentInterface> =
        listOf(
            ButtonClose,
        )
}

/** Anywhere: the game's forced update prompt. Its only button, "To Store", opens the store app, so it lists no button to press. */
object DialogApplicationUpdated : DialogInterface {
    override val name: String = "application_updated"
    override val title: String = "Application Updated"
    override val closeButton = null
    override val okButton = null
    override val buttons: List<BaseComponentInterface> = emptyList()
}

/** Career (Unity Cup) */
object DialogAutoFill : DialogInterface {
    override val name: String = "auto_fill"
    override val title: String = "Auto-Fill"
    override val closeButton = null
    override val okButton: BaseComponentInterface = ButtonEditTeam
    override val buttons: List<BaseComponentInterface> =
        listOf(
            ButtonClose,
            ButtonEditTeam,
        )
}

/** Career Selection */
object DialogAutoSelect : DialogInterface {
    override val name: String = "auto_select"
    override val title: String = "Auto-Select"
    override val closeButton = null
    override val okButton: BaseComponentInterface = ButtonOk
    override val buttons: List<BaseComponentInterface> =
        listOf(
            ButtonCancel,
            ButtonOk,
            Checkbox,
        )
}

/** Career Launch (Quick Mode prompt) */
object DialogQuickModeSettings : DialogInterface {
    override val name: String = "quick_mode_settings"
    override val title: String = "Quick Mode Settings"
    override val closeButton = null
    override val okButton: BaseComponentInterface = ButtonConfirm
    override val buttons: List<BaseComponentInterface> = listOf(ButtonConfirm)
}

/** Career (event only) */
object DialogAllRewardsEarned : DialogInterface {
    override val name: String = "all_rewards_earned"
    override val title: String = "ALL REWARDS EARNED!"
    override val closeButton = null
    override val okButton = null
    override val buttons: List<BaseComponentInterface> =
        listOf(
            ButtonClose,
        )
}

/** Career -> Career Profile dialog. */
object DialogBonusUmamusumeDetails : DialogInterface {
    override val name: String = "bonus_umamusume_details"
    override val title: String = "Bonus Umamusume Details"
    override val closeButton = null
    override val okButton = null
    override val buttons: List<BaseComponentInterface> =
        listOf(
            ButtonClose,
        )
}

/** Grand Concert. Close dismisses it; Confirm only opens the Active Concert Bonuses panel, so it is never pressed. */
object DialogBonusesUpdated : DialogInterface {
    override val name: String = "bonuses_updated"
    override val title: String = "Bonuses Updated"
    override val closeButton = null
    override val okButton = null
    override val buttons: List<BaseComponentInterface> =
        listOf(
            ButtonClose,
        )
}

/** Career Selection */
object DialogBorrowCard : DialogInterface {
    override val name: String = "borrow_card"
    override val title: String = "Borrow Card"
    override val closeButton = null
    override val okButton = null
    override val buttons: List<BaseComponentInterface> =
        listOf(
            ButtonClose,
        )
}

/** Career Selection */
object DialogBorrowCardConfirmation : DialogInterface {
    override val name: String = "borrow_card_confirmation"
    override val title: String = "Confirmation"
    override val closeButton = null
    override val okButton: BaseComponentInterface = ButtonOk
    override val buttons: List<BaseComponentInterface> =
        listOf(
            ButtonClose,
            ButtonOk,
        )
}

/** Career */
object DialogCareer : DialogInterface {
    override val name: String = "career"
    override val title: String = "Career"
    override val closeButton = null
    override val okButton = null
    override val buttons: List<BaseComponentInterface> =
        listOf(
            ButtonClose,
        )
}

/** Career */
object DialogCareerComplete : DialogInterface {
    override val name: String = "career_complete"
    override val title: String = "Career Complete"
    override val closeButton = null
    override val okButton: BaseComponentInterface = ButtonEditTeam
    override val buttons: List<BaseComponentInterface> =
        listOf(
            ButtonToHome,
            ButtonClose,
            ButtonEditTeam,
        )

    // This dialog is unique in that there are two versions of it.
    // The dialog's close button can be one of two different buttons:
    // "To Home" and "Close"
    override fun close(imageUtils: CustomImageUtils, tries: Int, isStopped: () -> Boolean): Boolean {
        if (ButtonToHome.click(imageUtils = imageUtils, tries = tries, isStopped = isStopped)) {
            return true
        }

        return ButtonClose.click(imageUtils = imageUtils, tries = tries, isStopped = isStopped)
    }
}

/** Career (training event effects). */
object DialogChoices : DialogInterface {
    override val name: String = "choices"
    override val title: String = "Choices"
    override val closeButton = null
    override val okButton = null
    override val buttons: List<BaseComponentInterface> =
        listOf(
            ButtonClose,
        )
}

/** Career */
object DialogChooseRecreationPartner : DialogInterface {
    override val name: String = "choose_recreation_partner"
    override val title: String = "Choose Recreation Partner"
    override val closeButton: BaseComponentInterface = ButtonCancel
    override val okButton = null
    override val buttons: List<BaseComponentInterface> =
        listOf(
            ButtonCancel,
        )
}

/** Career (yes this is different from above...). */
object DialogCompleteCareer : DialogInterface {
    override val name: String = "complete_career"
    override val title: String = "Complete Career"
    override val closeButton = null
    override val okButton: BaseComponentInterface = ButtonFinish
    override val buttons: List<BaseComponentInterface> =
        listOf(
            ButtonCancel,
            ButtonFinish,
        )
}

/** Career */
object DialogConcertSkipConfirmation : DialogInterface {
    override val name: String = "concert_skip_confirmation"
    override val title: String = "Confirmation"
    override val closeButton = null
    override val okButton: BaseComponentInterface = ButtonOk
    override val buttons: List<BaseComponentInterface> =
        listOf(
            ButtonCancel,
            ButtonOk,
            Checkbox,
        )
}

/** Career Selection */
object DialogConfirmAutoSelect : DialogInterface {
    override val name: String = "confirm_auto_select"
    override val title: String = "Confirm Auto-Select"
    override val closeButton = null
    override val okButton: BaseComponentInterface = ButtonOk
    override val buttons: List<BaseComponentInterface> =
        listOf(
            ButtonCancel,
            ButtonOk,
            Checkbox,
        )
}

/** Main Screen */
object DialogConfirmExchange : DialogInterface {
    override val name: String = "confirm_exchange"
    override val title: String = "Confirm Exchange"
    override val closeButton = null
    override val okButton = null
    override val buttons: List<BaseComponentInterface> =
        listOf(
            ButtonClose,
        )
}

/** Career (Trackblazer) */
object DialogConfirmUse : DialogInterface {
    override val name: String = "confirm_use"
    override val title: String = "Confirm Use"
    override val closeButton = null
    override val okButton: BaseComponentInterface = ButtonUseTrainingItems
    override val buttons: List<BaseComponentInterface> =
        listOf(
            ButtonCancel,
            ButtonUseTrainingItems,
        )
}

/** Anywhere */
object DialogConnectionError : DialogInterface {
    override val name: String = "connection_error"
    override val title: String = "Connection Error"
    override val closeButton = null
    override val okButton = ButtonRetry
    override val buttons: List<BaseComponentInterface> =
        listOf(
            ButtonTitleScreen,
            ButtonRetry,
        )

    // This dialog is unique in that there are two versions of it.
    // The dialog can have either a single button ("Title Screen") or
    // two buttons ("Title Screen" and "Retry"). ok() taps Retry only:
    // Title Screen abandons the loaded career, so it is never a fallback.
}

/** Career */
object DialogConsecutiveRaceWarning : DialogInterface {
    override val name: String = "consecutive_race_warning"
    override val title: String = "Warning"
    override val closeButton = null
    override val okButton = ButtonOk
    override val buttons: List<BaseComponentInterface> =
        listOf(
            ButtonCancel,
            ButtonOk,
        )
}

/** Main Screen */
object DialogContinueCareer : DialogInterface {
    override val name: String = "continue_career"
    override val title: String = "Continue Career"
    override val closeButton = null
    override val okButton = ButtonResume
    override val buttons: List<BaseComponentInterface> =
        listOf(
            ButtonCancel,
            ButtonResume,
        )
}

/** Team Trials */
object DialogConfirmRestoreRP : DialogInterface {
    override val name: String = "confirm_restore_rp"
    override val title: String = "Confirm"
    override val closeButton = null
    override val okButton: BaseComponentInterface = ButtonRestore
    override val buttons: List<BaseComponentInterface> =
        listOf(
            ButtonNo,
            ButtonRestore,
        )
}

/** Team Trials, Special Events, Daily Races. */
object DialogDailySale : DialogInterface {
    override val name: String = "daily_sale"
    override val title: String = "Daily Sale"
    override val closeButton = null
    override val okButton: BaseComponentInterface = ButtonShop
    override val buttons: List<BaseComponentInterface> =
        listOf(
            ButtonCancel,
            ButtonShop,
        )
}

/**
 * Title screen or login, after a game patch: "Additional data (N MB) needs to be downloaded." OK
 * downloads game data and spends nothing; Cancel is never pressed.
 */
object DialogDataDownload : DialogInterface {
    override val name: String = "data_download"
    override val title: String = "Data Download"
    override val closeButton = null
    override val okButton: BaseComponentInterface = ButtonOk
    override val buttons: List<BaseComponentInterface> =
        listOf(
            ButtonCancel,
            ButtonOk,
        )
}

/** Anywhere: new game data is out. Its only button, "Title Screen", leaves the current screen, so it lists no button to press. */
object DialogDataUpdate : DialogInterface {
    override val name: String = "data_update"
    override val title: String = "Data Update"
    override val closeButton = null
    override val okButton = null
    override val buttons: List<BaseComponentInterface> = emptyList()
}

/** Anywhere */
object DialogDateChanged : DialogInterface {
    override val name: String = "date_changed"
    override val title: String = "Date Changed"
    override val closeButton = null
    override val okButton = null
    override val buttons: List<BaseComponentInterface> =
        listOf(
            ButtonOk,
        )
}

/** Anywhere */
object DialogDisplaySettings : DialogInterface {
    override val name: String = "display_settings"
    override val title: String = "Display Settings"
    override val closeButton = null
    override val okButton: BaseComponentInterface = ButtonOk
    override val buttons: List<BaseComponentInterface> =
        listOf(
            ButtonCancel,
            ButtonOk,
        )
}

/** Title Screen (only?) */
object DialogDownloadError : DialogInterface {
    override val name: String = "download_error"
    override val title: String = "Download Error"
    override val closeButton = null
    override val okButton: BaseComponentInterface = ButtonRetry
    override val buttons: List<BaseComponentInterface> =
        listOf(
            ButtonTitleScreen,
            ButtonRetry,
        )
}

/** Career End */
object DialogEpithet : DialogInterface {
    override val name: String = "epithet"
    override val title: String = "Epithet"
    override val closeButton = null
    override val okButton = null
    override val buttons: List<BaseComponentInterface> =
        listOf(
            ButtonConfirmExclamation,
            Checkbox,
        )
}

// This is the dialog opened from the Epithets button in DialogMenu.

/** Career DialogMenu -> Epithets button. */
object DialogEpithets : DialogInterface {
    override val name: String = "epithets"
    override val title: String = "Epithets"
    override val closeButton = null
    override val okButton = null
    override val buttons: List<BaseComponentInterface> =
        listOf(
            ButtonClose,
        )
}

/**
 * Home, while a story event runs: "Return to the event home screen?" with Cancel and Event Home.
 * Cancel is its only listed button, so close and ok never leave for the event screen.
 */
object DialogEventHome : DialogInterface {
    override val name: String = "event_home"
    override val title: String = "Event Home"
    override val closeButton = null
    override val okButton = null
    override val buttons: List<BaseComponentInterface> =
        listOf(
            ButtonCancel,
        )
}

/** Career (Trackblazer) */
object DialogExchangeComplete : DialogInterface {
    override val name: String = "exchange_complete"
    override val title: String = "Exchange Complete"
    override val closeButton: BaseComponentInterface = ButtonClose
    override val okButton: BaseComponentInterface = ButtonConfirmUse
    override val buttons: List<BaseComponentInterface> =
        listOf(
            ButtonClose,
            ButtonConfirmUse,
        )
}

/** Main Screen */
object DialogExternalLink : DialogInterface {
    override val name: String = "external_link"
    override val title: String = "External Link"
    override val closeButton = null
    override val okButton: BaseComponentInterface = ButtonOk
    override val buttons: List<BaseComponentInterface> =
        listOf(
            ButtonCancel,
            ButtonOk,
        )
}

/** Career DialogGoals */
object DialogFans : DialogInterface {
    override val name: String = "fans"
    override val title: String = "Fans"
    override val closeButton = null
    override val okButton = null
    override val buttons: List<BaseComponentInterface> =
        listOf(
            ButtonClose,
        )
}

/** Career */
object DialogFeaturedCards : DialogInterface {
    override val name: String = "featured_cards"
    override val title: String = "Featured Cards"
    override val closeButton = null
    override val okButton = null
    override val buttons: List<BaseComponentInterface> =
        listOf(
            ButtonClose,
        )
}

/** Career Selection */
object DialogFinalConfirmation : DialogInterface {
    override val name: String = "final_confirmation"
    override val title: String = "Final Confirmation"
    override val closeButton = null
    override val okButton: BaseComponentInterface = ButtonStartCareer
    override val buttons: List<BaseComponentInterface> =
        listOf(
            ButtonCancel,
            ButtonStartCareer,
        )
}

/** Career */
object DialogFollowTrainer : DialogInterface {
    override val name: String = "follow_trainer"
    override val title: String = "Follow Trainer"
    override val closeButton = null
    override val okButton: BaseComponentInterface = ButtonFollow
    override val buttons: List<BaseComponentInterface> =
        listOf(
            ButtonCancel,
            ButtonFollow,
        )

    /** Cancel, or Close on the variant shown when that trainer is at maximum followers, which has no other button. Never Follow: following changes the account. */
    val dismissButtons: List<ButtonInterface> = listOf(ButtonCancel, ButtonClose)
}

/** Career */
object DialogGiveUp : DialogInterface {
    override val name: String = "give_up"
    override val title: String = "Give Up"
    override val closeButton = null
    override val okButton: BaseComponentInterface = ButtonGiveUp
    override val buttons: List<BaseComponentInterface> =
        listOf(
            ButtonCancel,
            ButtonGiveUp,
        )
}

/** Career */
object DialogGoalNotReached : DialogInterface {
    override val name: String = "goal_not_reached"
    override val title: String = "Goal Not Reached"
    override val closeButton = null
    override val okButton: BaseComponentInterface = ButtonRace
    override val buttons: List<BaseComponentInterface> =
        listOf(
            ButtonCancel,
            ButtonRace,
        )
}

/** Career */
object DialogGoals : DialogInterface {
    override val name: String = "goals"
    override val title: String = "Goals"
    override val closeButton = null
    override val okButton = null
    override val buttons: List<BaseComponentInterface> =
        listOf(
            ButtonClose,
        )
}

/** Anywhere (from options dialog). */
object DialogHelpAndGlossary : DialogInterface {
    override val name: String = "help_and_glossary"
    override val title: String = "Help & Glossary"
    override val closeButton = null
    override val okButton = null
    override val buttons: List<BaseComponentInterface> =
        listOf(
            ButtonClose,
        )
}

/** Career */
object DialogInfirmary : DialogInterface {
    override val name: String = "infirmary"
    override val title: String = "Infirmary"
    override val closeButton = null
    override val okButton: BaseComponentInterface = ButtonOk
    override val buttons: List<BaseComponentInterface> =
        listOf(
            ButtonCancel,
            ButtonOk,
            Checkbox,
        )
}

/** Career */
object DialogInsufficientFans : DialogInterface {
    override val name: String = "insufficient_fans"
    override val title: String = "Insufficient Fans"
    override val closeButton = null
    override val okButton: BaseComponentInterface = ButtonRace
    override val buttons: List<BaseComponentInterface> =
        listOf(
            ButtonCancel,
            ButtonRace,
        )
}

/** Career (Trackblazer) */
object DialogInsufficientGoalRaceResultPts : DialogInterface {
    override val name: String = "insufficient_goal_race_result_pts"
    override val title: String = "Insufficient Goal Race Result Pts"
    override val closeButton: BaseComponentInterface = ButtonCancel
    override val okButton: BaseComponentInterface = ButtonRace
    override val buttons: List<BaseComponentInterface> =
        listOf(
            ButtonCancel,
            ButtonRace,
        )
}

/** Team Trials, Special Events, Daily Races. */
object DialogItemsSelected : DialogInterface {
    override val name: String = "items_selected"
    override val title: String = "Items Selected"
    override val closeButton = null
    override val okButton: BaseComponentInterface = ButtonRaceExclamationShiftedUp
    override val buttons: List<BaseComponentInterface> =
        listOf(
            ButtonCancel,
            ButtonRaceExclamationShiftedUp,
        )
}

/** Career */
object DialogLog : DialogInterface {
    override val name: String = "log"
    override val title: String = "Log"
    override val closeButton = null
    override val okButton = null
    override val buttons: List<BaseComponentInterface> =
        listOf(
            ButtonClose,
        )
}

/** Career */
object DialogMenu : DialogInterface {
    override val name: String = "menu"
    override val title: String = "Menu"
    override val closeButton = null
    override val okButton = null
    override val buttons: List<BaseComponentInterface> =
        listOf(
            ButtonClose,
            ButtonOptions,
            ButtonSaveAndExit,
            ButtonGiveUp,
        )
}

/** Career */
object DialogMoodEffect : DialogInterface {
    override val name: String = "mood_effect"
    override val title: String = "Mood Effect"
    override val closeButton = null
    override val okButton = null
    override val buttons: List<BaseComponentInterface> =
        listOf(
            ButtonClose,
        )
}

/** Career */
object DialogMyAgendas : DialogInterface {
    override val name: String = "my_agendas"
    override val title: String = "My Agendas"
    override val closeButton = null
    override val okButton = null
    override val buttons: List<BaseComponentInterface> =
        listOf(
            ButtonClose,
        )
}

/** Career */
object DialogNoRetries : DialogInterface {
    override val name: String = "no_retries"
    override val title: String = "No Retries"
    override val closeButton = null
    override val okButton = null
    override val buttons: List<BaseComponentInterface> =
        listOf(
            ButtonEndCareer,
        )
}

/** Scenario Select, the first time an account opens a scenario: "A new scenario has been added!" with Close only. */
object DialogNewScenario : DialogInterface {
    override val name: String = "new_scenario"
    override val title: String = "New Scenario"
    override val closeButton = null
    override val okButton = null
    override val buttons: List<BaseComponentInterface> =
        listOf(
            ButtonClose,
        )
}

/** Main Screen - also pops mid-career at the daily reset (00:00 JST) with the day's announcements. */
object DialogNotices : DialogInterface {
    override val name: String = "notices"
    override val title: String = "Notices"
    override val closeButton = null
    override val okButton = null
    override val buttons: List<BaseComponentInterface> =
        listOf(
            ButtonCloseWide,
            ButtonClose,
        )

    // The dialog uses the wide list-dialog Close that the standard template does not match.
    override fun close(imageUtils: CustomImageUtils, tries: Int, isStopped: () -> Boolean): Boolean {
        if (ButtonCloseWide.click(imageUtils = imageUtils, tries = tries, isStopped = isStopped)) {
            return true
        }

        return ButtonClose.click(imageUtils = imageUtils, tries = tries, isStopped = isStopped)
    }
}

/** Missions: a Collect All that grants an outfit shows this, with Close only, instead of Rewards Collected. */
object DialogObtainOutfit : DialogInterface {
    override val name: String = "obtain_outfit"
    override val title: String = "Obtain Outfit"
    override val closeButton: BaseComponentInterface = ButtonClose
    override val okButton = null
    override val buttons: List<BaseComponentInterface> = listOf(ButtonClose)
}

/** Shop (only when clicking inactive daily sales button). */
object DialogOpenSoon : DialogInterface {
    override val name: String = "open_soon"
    override val title: String = "Open Soon!"
    override val closeButton = null
    override val okButton = null
    override val buttons: List<BaseComponentInterface> =
        listOf(
            ButtonClose,
        )
}

/** Card details */
object DialogCareerEventDetails : DialogInterface {
    override val name: String = "career_event_details"
    override val title: String = "Career Event Details"
    override val closeButton = null
    override val okButton = null
    override val buttons: List<BaseComponentInterface> =
        listOf(
            ButtonClose,
        )
}

/** Career */
object DialogCareerProfile : DialogInterface {
    override val name: String = "career_profile"
    override val title: String = "Career Profile"
    override val closeButton = null
    override val okButton = null
    override val buttons: List<BaseComponentInterface> =
        listOf(
            ButtonClose,
        )
}

/** Anywhere */
object DialogOptions : DialogInterface {
    override val name: String = "options"
    override val title: String = "Options"
    override val closeButton = null

    // The Save button has no template capture yet, so only Cancel is declared; ok() then falls
    // back to close(), which is all the handler does with this dialog.
    override val okButton = null
    override val buttons: List<BaseComponentInterface> = listOf(ButtonCancel)
}

/** Career -> Agenda */
object DialogOverwrite : DialogInterface {
    override val name: String = "overwrite"
    override val title: String = "Overwrite"
    override val closeButton = null
    override val okButton: ComponentInterface = ButtonOverwrite
    override val buttons: List<ComponentInterface> =
        listOf(
            ButtonCancel,
            ButtonOverwrite,
        )
}

/** Career -> Career Profile dialog. */
object DialogPerks : DialogInterface {
    override val name: String = "perks"
    override val title: String = "Perks"
    override val closeButton = null
    override val okButton = null
    override val buttons: List<BaseComponentInterface> =
        listOf(
            ButtonClose,
        )
}

/** Career -> DialogTryAgain */
object DialogPlacing : DialogInterface {
    override val name: String = "placing"
    override val title: String = "Placing"
    override val closeButton = null
    override val okButton = null
    override val buttons: List<BaseComponentInterface> =
        listOf(
            ButtonClose,
        )
}

/** Main Screen (I think?). */
object DialogPresents : DialogInterface {
    override val name: String = "presents"
    override val title: String = "Presents"
    override val closeButton = null
    override val okButton: BaseComponentInterface = ButtonCollectAll
    override val buttons: List<BaseComponentInterface> =
        listOf(
            ButtonClose,
            ButtonCollectAll,
        )
}

/**
 * Career.
 *
 * Two variants exist depending on the player's carat count:
 *  - If the player has carats, the dialog shows ButtonOk which spends 10 carats to buy a clock.
 *  - If the player has 0 carats, the dialog instead shows a "Purchase Carats" button (handled
 *    elsewhere via DialogPurchaseCarats); we never want to humor that.
 *
 * The DialogHandler decides whether to take ButtonOk or ButtonCancel here based on the
 * `racing.spendCaratsForAlarmClocks` user setting. Both are listed in `buttons` so the
 * matcher can resolve either one on screen.
 */
object DialogPurchaseAlarmClock : DialogInterface {
    override val name: String = "purchase_alarm_clock"
    override val title: String = "Purchase Alarm Clock"
    override val closeButton = null
    override val okButton: BaseComponentInterface = ButtonOk
    override val buttons: List<BaseComponentInterface> =
        listOf(
            ButtonCancel,
            ButtonOk,
        )
}

/** Anywhere (ALWAYS THROW ERROR). */
object DialogPurchaseCarats : DialogInterface {
    override val name: String = "purchase_carats"
    override val title: String = "Purchase Carats"
    override val closeButton = null
    override val okButton = null
    override val buttons: List<BaseComponentInterface> =
        listOf(
            ButtonClose,
        )
}

/** Daily Races */
object DialogPurchaseDailyRaceTicket : DialogInterface {
    override val name: String = "purchase_daily_race_ticket"
    override val title: String = "Purchase Daily Race Ticket"
    override val closeButton = null
    override val okButton: BaseComponentInterface = ButtonOk
    override val buttons: List<BaseComponentInterface> =
        listOf(
            ButtonCancel,
            ButtonOk,
        )
}

/** Daily Races, Special Events, and Career. */
object DialogRaceDetails : DialogInterface {
    override val name: String = "race_details"
    override val title: String = "Race Details"
    override val closeButton = null
    override val okButton = null
    override val buttons: List<BaseComponentInterface> =
        listOf(
            ButtonCancel,
            ButtonRace,
            ButtonRaceExclamation,
        )

    // This dialog is unique in that there are three variants of it.
    // The normal race details dialog has a "Race!" button whereas
    // the career version just has a "Race" button. There is also
    // an informational version that only has a "Close" button.
    override fun ok(imageUtils: CustomImageUtils, tries: Int): Boolean {
        if (ButtonRaceExclamation.click(imageUtils = imageUtils, tries = tries)) {
            return true
        }

        if (ButtonRace.click(imageUtils = imageUtils, tries = tries)) {
            return true
        }

        return ButtonClose.click(imageUtils = imageUtils, tries = tries)
    }
}

/** Career */
object DialogRacePlayback : DialogInterface {
    override val name: String = "race_playback"
    override val title: String = "Race Playback"
    override val closeButton = null
    override val okButton: BaseComponentInterface = ButtonOk
    override val buttons: List<BaseComponentInterface> =
        listOf(
            ButtonCancel,
            ButtonOk,
            Checkbox,
            RadioLandscape,
            RadioPortrait,
        )
}

/** Career */
object DialogRaceRecommendations : DialogInterface {
    override val name: String = "race_recommendations"
    override val title: String = "Race Recommendations"
    override val closeButton = null
    override val okButton: BaseComponentInterface = ButtonConfirm
    override val buttons: List<BaseComponentInterface> =
        listOf(
            ButtonConfirm,
            ButtonRaceRecommendationsCenterStage,
            ButtonRaceRecommendationsPathToFame,
            ButtonRaceRecommendationsForgeYourOwnPath,
            Checkbox,
        )
}

/** Career */
object DialogRecreation : DialogInterface {
    override val name: String = "recreation"
    override val title: String = "Recreation"
    override val closeButton = null
    override val okButton: BaseComponentInterface = ButtonOk
    override val buttons: List<BaseComponentInterface> =
        listOf(
            ButtonCancel,
            ButtonOk,
            Checkbox,
        )
}

/** Anywhere */
object DialogRegistrationComplete : DialogInterface {
    override val name: String = "registration_complete"
    override val title: String = "Registration Complete"
    override val closeButton = null
    override val okButton = null
    override val buttons: List<BaseComponentInterface> =
        listOf(
            ButtonClose,
        )
}

/** Transfer Requests */
object DialogRequestFulfilled : DialogInterface {
    override val name: String = "request_fulfilled"
    override val title: String = "REQUEST FULFILLED"
    override val closeButton = null
    override val okButton = null
    override val buttons: List<BaseComponentInterface> =
        listOf(
            ButtonClose,
        )
}

/** Career */
object DialogRest : DialogInterface {
    override val name: String = "rest"
    override val title: String = "Rest"
    override val closeButton = null
    override val okButton: BaseComponentInterface = ButtonOk
    override val buttons: List<BaseComponentInterface> =
        listOf(
            ButtonCancel,
            ButtonOk,
            Checkbox,
        )
}

/** Career */
object DialogRestAndRecreation : DialogInterface {
    // This one doesn't have a checkbox to not ask again for some reason.
    override val name: String = "rest_and_recreation"
    override val title: String = "Rest & Recreation"
    override val closeButton = null
    override val okButton: BaseComponentInterface = ButtonOk
    override val buttons: List<BaseComponentInterface> =
        listOf(
            ButtonCancel,
            ButtonOk,
        )
}

/** Main Screen, Special Events. */
object DialogRewardsCollected : DialogInterface {
    override val name: String = "rewards_collected"
    override val title: String = "Rewards Collected"
    override val closeButton = null
    override val okButton = null
    override val buttons: List<BaseComponentInterface> =
        listOf(
            ButtonClose,
        )
}

/** Career -> Race screens. */
object DialogRunners : DialogInterface {
    override val name: String = "runners"
    override val title: String = "Runners"
    override val closeButton = null
    override val okButton = null
    override val buttons: List<BaseComponentInterface> =
        listOf(
            ButtonClose,
        )
}

/** Career -> Agenda */
object DialogScheduleRace : DialogInterface {
    override val name: String = "schedule_race"
    override val title: String = "Schedule Race"
    override val closeButton = null
    override val okButton = null
    override val buttons: List<ComponentInterface> =
        listOf(
            ButtonClose,
        )
}

/** Career -> Agenda */
object DialogScheduleCancellation : DialogInterface {
    override val name: String = "schedule_cancellation"
    override val title: String = "Schedule Cancellation"
    override val closeButton = null
    override val okButton = null
    override val buttons: List<ComponentInterface> =
        listOf(
            ButtonClose,
        )
}

/** Career */
object DialogScheduledRaceAvailable : DialogInterface {
    override val name: String = "scheduled_race_available"
    override val title: String = "Scheduled Race Available"
    override val closeButton = null
    override val okButton: BaseComponentInterface = ButtonRace
    override val buttons: List<BaseComponentInterface> =
        listOf(
            ButtonClose,
            ButtonRace,
        )
}

/** Career */
object DialogScheduledRaces : DialogInterface {
    override val name: String = "scheduled_races"
    override val title: String = "Scheduled Races"
    override val closeButton = null
    override val okButton = null
    override val buttons: List<BaseComponentInterface> =
        listOf(
            ButtonClose,
        )
}

/** Career */
object DialogScheduleSettings : DialogInterface {
    override val name: String = "schedule_settings"
    override val title: String = "Schedule Settings"
    override val closeButton = null
    override val okButton: BaseComponentInterface = ButtonSaveSchedule
    override val buttons: List<BaseComponentInterface> =
        listOf(
            ButtonCancel,
            ButtonSaveSchedule,
        )
}

/** Anywhere */
object DialogSessionError : DialogInterface {
    override val name: String = "session_error"
    override val title: String = "Session Error"
    override val closeButton = null
    override val okButton = null
    override val buttons: List<BaseComponentInterface> =
        listOf(
            ButtonTitleScreen,
        )
}

/** Anywhere: the game failed its session check (seen at an event rotation). Same single Title Screen button as Session Error. */
object DialogSessionVerificationError : DialogInterface {
    override val name: String = "session_verification_error"
    override val title: String = "Session Verification Error"
    override val closeButton = null
    override val okButton = null
    override val buttons: List<BaseComponentInterface> =
        listOf(
            ButtonTitleScreen,
        )
}

/** Career (Trackblazer) */
object DialogShop : DialogInterface {
    override val name: String = "shop"
    override val title: String = "Shop"
    override val closeButton = null
    override val okButton: BaseComponentInterface = ButtonShop
    override val buttons: List<BaseComponentInterface> =
        listOf(
            ButtonClose,
            ButtonShop,
        )
}

/** Anywhere */
object DialogSkillDetails : DialogInterface {
    override val name: String = "skill_details"
    override val title: String = "Skill Details"
    override val closeButton = null
    override val okButton = null
    override val buttons: List<BaseComponentInterface> =
        listOf(
            ButtonClose,
        )
}

/** Post-career Skill Evolution dialog (game 1.36.0+): Cancel and Confirm (enabled once every evolvable skill has a selection). */
object DialogSkillEvolution : DialogInterface {
    override val name: String = "skill_evolution"
    override val title: String = "Skill Evolution"
    override val closeButton: BaseComponentInterface = ButtonCancel
    override val okButton: BaseComponentInterface = ButtonConfirm
    override val buttons: List<BaseComponentInterface> =
        listOf(
            ButtonCancel,
            ButtonConfirm,
        )
}

/** Career */
object DialogSkillListConfirmation : DialogInterface {
    override val name: String = "skill_list_confirmation"
    override val title: String = "Confirmation"
    override val closeButton = null
    override val okButton: BaseComponentInterface = ButtonLearn
    override val buttons: List<BaseComponentInterface> =
        listOf(
            ButtonCancel,
            ButtonLearn,
        )
}

/** Career */
object DialogSkillListConfirmExit : DialogInterface {
    override val name: String = "skill_list_confirm_exit"
    override val title: String = "Confirm"
    override val closeButton = null
    override val okButton: BaseComponentInterface = ButtonOk
    override val buttons: List<BaseComponentInterface> =
        listOf(
            ButtonCancel,
            ButtonOk,
        )
}

/** Career */
object DialogSkillsLearned : DialogInterface {
    override val name: String = "skills_learned"
    override val title: String = "Skills Learned"
    override val closeButton = null
    override val okButton = null
    override val buttons: List<BaseComponentInterface> =
        listOf(
            ButtonClose,
        )
}

/** Career */
object DialogSongAcquired : DialogInterface {
    override val name: String = "song_acquired"
    override val title: String = "Song Acquired"
    override val closeButton = null
    override val okButton = null
    override val buttons: List<BaseComponentInterface> =
        listOf(
            ButtonClose,
        )
}

/** Career (legacy uma details). */
object DialogSparkDetails : DialogInterface {
    override val name: String = "spark_details"
    override val title: String = "Spark Details"
    override val closeButton = null
    override val okButton = null
    override val buttons: List<BaseComponentInterface> =
        listOf(
            ButtonClose,
        )
}

/** Career -> Career Profile dialog. */
object DialogSparks : DialogInterface {
    override val name: String = "sparks"
    override val title: String = "Sparks"
    override val closeButton = null
    override val okButton = null
    override val buttons: List<BaseComponentInterface> =
        listOf(
            ButtonClose,
        )
}

/** Main Screen, Special Events. */
object DialogSpecialMissions : DialogInterface {
    override val name: String = "special_missions"
    override val title: String = "Special Missions"
    override val closeButton = null
    override val okButton: BaseComponentInterface = ButtonCollectAll
    override val buttons: List<BaseComponentInterface> =
        listOf(
            ButtonOk,
            ButtonCollectAll,
        )
}

/** Race Screen */
object DialogStrategy : DialogInterface {
    override val name: String = "strategy"
    override val title: String = "Strategy"
    override val closeButton = null
    override val okButton: BaseComponentInterface = ButtonConfirm
    override val buttons: List<BaseComponentInterface> =
        listOf(
            ButtonCancel,
            ButtonConfirm,
            ButtonRaceStrategyFront,
            ButtonRaceStrategyPace,
            ButtonRaceStrategyLate,
            ButtonRaceStrategyEnd,
        )
}

/** Team Trials after a match, and the Main Screen at the end of a career: a trainee's story episode unlocked. */
object DialogStoryUnlocked : DialogInterface {
    override val name: String = "story_unlocked"
    override val title: String = "Story Unlocked"
    override val closeButton: BaseComponentInterface = ButtonClose
    override val okButton = null
    override val buttons: List<BaseComponentInterface> =
        listOf(
            ButtonClose,
            ButtonToHome,
        )
}

/** Career (Unity Cup) */
object DialogTeamInfo : DialogInterface {
    override val name: String = "team_info"
    override val title: String = "Team Info"
    override val closeButton = null
    override val okButton: BaseComponentInterface = ButtonEditTeam
    override val buttons: List<BaseComponentInterface> =
        listOf(
            ButtonClose,
            ButtonEditTeam,
        )
}

/** Career */
object DialogTrophyWon : DialogInterface {
    override val name: String = "trophy_won"
    override val title: String = "TROPHY WON!"
    override val closeButton = null
    override val okButton = null
    override val buttons: List<BaseComponentInterface> =
        listOf(
            ButtonClose,
        )
}

/** Career */
object DialogTryAgain : DialogInterface {
    override val name: String = "try_again"
    override val title: String = "Try Again"
    override val closeButton = null
    override val okButton: BaseComponentInterface = ButtonTryAgain
    override val buttons: List<BaseComponentInterface> =
        listOf(
            ButtonCancel,
            ButtonTryAgain,
        )
}

/** Career */
object DialogUmamusumeClass : DialogInterface {
    override val name: String = "umamusume_class"
    override val title: String = "Umamusume Class"
    override val closeButton = null
    override val okButton = null
    override val buttons: List<BaseComponentInterface> =
        listOf(
            ButtonClose,
        )
}

/** Career */
object DialogUmamusumeDetails : DialogInterface {
    override val name: String = "umamusume_details"
    override val title: String = "Umamusume Details"
    override val closeButton = null
    override val okButton = null
    override val buttons: List<BaseComponentInterface> =
        listOf(
            ButtonClose,
        )
}

/** Career (Unity Cup) */
object DialogUnityCupAvailable : DialogInterface {
    override val name: String = "unity_cup_available"
    override val title: String = "Unity Cup Available"
    override val closeButton = null
    override val okButton = null
    override val buttons: List<BaseComponentInterface> =
        listOf(
            ButtonClose,
        )
}

/** Career (Unity Cup) */
object DialogUnityCupConfirmation : DialogInterface {
    override val name: String = "unity_cup_confirmation"
    override val title: String = "Confirmation"
    override val closeButton = null
    override val okButton: BaseComponentInterface = ButtonBeginShowdown
    override val buttons: List<BaseComponentInterface> =
        listOf(
            ButtonCancel,
            ButtonBeginShowdown,
        )
}

/** Race Screen */
object DialogUnlockRequirements : DialogInterface {
    override val name: String = "unlock_requirements"
    override val title: String = "Unlock Requirements"
    override val closeButton = null
    override val okButton = null
    override val buttons: List<BaseComponentInterface> =
        listOf(
            ButtonClose,
        )
}

object DialogUnmetRequirements : DialogInterface {
    override val name: String = "unmet_requirements"
    override val title: String = "Unmet Requirements"
    override val closeButton = null
    override val okButton: BaseComponentInterface = ButtonRace
    override val buttons: List<BaseComponentInterface> =
        listOf(
            ButtonCancel,
            ButtonRace,
        )
}

/** Main Screen, end of career. */
object DialogViewStory : DialogInterface {
    override val name: String = "view_story"
    override val title: String = "View Story"
    override val closeButton = null
    override val okButton: BaseComponentInterface = ButtonOk
    override val buttons: List<BaseComponentInterface> =
        listOf(
            ButtonCancel,
            ButtonOk,
            RadioLandscape,
            RadioPortrait,
            RadioVoiceOff,
        )
}

/** Trackblazer */
object DialogTrainingItems : DialogInterface {
    override val name: String = "training_items"
    override val title: String = "Training Items"
    override val closeButton: BaseComponentInterface = ButtonClose
    override val okButton: BaseComponentInterface = ButtonConfirmUse
    override val buttons: List<BaseComponentInterface> =
        listOf(
            ButtonClose,
            ButtonConfirmUse,
        )
}

/** Career (Grandmasters) */
object DialogWisdomAcquired : DialogInterface {
    override val name: String = "wisdom_acquired"
    override val title: String = "Wisdom Acquired!"
    override val closeButton: BaseComponentInterface = ButtonClose
    override val okButton: BaseComponentInterface = ButtonConfirm
    override val buttons: List<BaseComponentInterface> =
        listOf(
            ButtonClose,
            ButtonConfirm,
        )
}
