/**
 * Component interfaces: thin wrappers around `CustomImageUtils` for finding and clicking the various component types.
 */

package com.steve1316.uma_android_automation.components

import android.graphics.Bitmap
import androidx.core.graphics.createBitmap
import com.steve1316.automation_library.utils.BotService
import com.steve1316.automation_library.utils.MyAccessibilityService
import com.steve1316.uma_android_automation.StartModule
import com.steve1316.uma_android_automation.bot.DialogHandler
import com.steve1316.uma_android_automation.bot.DialogHandlerResult
import com.steve1316.uma_android_automation.bot.OwnUiForeground
import com.steve1316.uma_android_automation.utils.CanonicalScreen
import com.steve1316.uma_android_automation.utils.CustomImageUtils
import com.steve1316.uma_android_automation.utils.ProgressTracker
import com.steve1316.uma_android_automation.utils.tapCanonical
import org.opencv.core.Point

/**
 * Defines various screen regions.
 *
 * Used to refine search areas during OCR for performance.
 */
object Region {
    val topHalf: IntArray = intArrayOf(0, 0, CanonicalScreen.width, CanonicalScreen.height / 2)
    val topQuarter: IntArray = intArrayOf(0, 0, CanonicalScreen.width, CanonicalScreen.height / 4)
    val bottomHalf: IntArray = intArrayOf(0, CanonicalScreen.height / 2, CanonicalScreen.width, CanonicalScreen.height / 2)
    val bottomQuarter: IntArray = intArrayOf(0, CanonicalScreen.height / 4, CanonicalScreen.width, CanonicalScreen.height / 4)
    val middle: IntArray = intArrayOf(0, CanonicalScreen.height / 4, CanonicalScreen.width, CanonicalScreen.height / 2)
    val leftHalf: IntArray = intArrayOf(0, 0, CanonicalScreen.width / 2, CanonicalScreen.height)
    val rightHalf: IntArray = intArrayOf(CanonicalScreen.width / 2, 0, CanonicalScreen.width / 2, CanonicalScreen.height)
    val threeQuarterRight: IntArray = intArrayOf((CanonicalScreen.width * 0.625).toInt(), 0, (CanonicalScreen.width * 0.375).toInt(), CanonicalScreen.height)
    val topRightThird: IntArray = intArrayOf(CanonicalScreen.width - (CanonicalScreen.width / 3), 0, CanonicalScreen.width / 3, CanonicalScreen.height - (CanonicalScreen.height / 3))

    /**
     * Where the persistent Skip pill's templates can legitimately match, scaled from its 1080x1920
     * baseline and clamped to the screen. Narrower than [bottomHalf]: the wider search let the launch
     * Quick Mode dialog's "Quick" button clear the match threshold and misread as a pill state.
     */
    val persistentSkipPill: IntArray = persistentSkipPillRegion(CanonicalScreen.width, CanonicalScreen.height)
}

/**
 * The scaling and clamping arithmetic behind [Region.persistentSkipPill], factored out so it is
 * testable at arbitrary resolutions independent of [Region]'s process-wide, initialize-once state.
 */
internal fun persistentSkipPillRegion(displayWidth: Int, displayHeight: Int): IntArray {
    val x = (203 * displayWidth) / 1080
    val y = (1771 * displayHeight) / 1920
    val w = (362 * displayWidth) / 1080
    val h = minOf((149 * displayHeight) / 1920, displayHeight - y)
    return intArrayOf(x, y, w, h)
}

/**
 * Defines a template image file and provides helpful functions.
 *
 * @property path The relative path to the template image file within the /assets folder.
 * @property region The screen region to search within, formatted as [x, y, width, height]. Defaults to the full screen if not specified.
 * @property confidence The threshold (0.0, 1.0] required for a match. Defaults to 0.0 which uses the default confidence value.
 */
data class Template(val path: String, val region: IntArray = intArrayOf(0, 0, 0, 0), val confidence: Double = 0.0) {
    /** The directory portion of the path, excluding the filename. */
    val dirname: String
        get() = path.substringBeforeLast('/')

    /** The filename portion of the path, excluding the directory. */
    val basename: String
        get() = path.substringAfterLast('/')

    /**
     * Returns this template's bitmap.
     *
     * @param imageUtils A reference to a CustomImageUtils instance.
     * @return The bitmap for this template, or null if it could not be loaded.
     */
    fun getBitmap(imageUtils: CustomImageUtils): Bitmap? {
        return imageUtils.getTemplateBitmap(path.substringAfterLast('/'), "images/" + path.substringBeforeLast('/'))
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (javaClass != other?.javaClass) return false

        other as Template

        if (path != other.path) return false
        if (!region.contentEquals(other.region)) return false
        if (confidence != other.confidence) return false
        return true
    }

    override fun hashCode(): Int {
        var result = path.hashCode()
        result = 31 * result + region.contentHashCode()
        result = 31 * result + confidence.hashCode()
        return result
    }
}

/**
 * Defines the most basic component.
 *
 * Contains functions used by all types of components such as finding and clicking on the component.
 */
interface BaseComponentInterface {
    /**
     * Checks if the component is on screen.
     *
     * @param imageUtils A reference to a CustomImageUtils instance.
     * @param region The screen region to search in.
     * @param sourceBitmap Optional bitmap to search. Avoids us having to capture a new screenshot which can improve performance.
     * @param tries The number of attempts when searching for this image.
     * @param confidence The threshold (0.0, 1.0] to use when performing OCR.
     * @return True if the component exists on screen.
     */
    fun check(imageUtils: CustomImageUtils, region: IntArray? = null, sourceBitmap: Bitmap? = null, tries: Int = 1, confidence: Double? = null): Boolean

    /**
     * Whether the component is in a disabled state. Most components have no disabled state and need not override this.
     *
     * Base implementation compares luminance between template and the on-screen bitmap. Not all components are merely
     * darkened when disabled (e.g. the shop's Exchange button isn't a grayscale version of its enabled form), so those
     * can't be distinguished with a single template.
     *
     * @param imageUtils A reference to a CustomImageUtils instance.
     * @param sourceBitmap The source bitmap to search within.
     * @return Whether this component is disabled. Returns null if not found or on any error, so we don't mistake an
     *    error for a valid clickable button.
     */
    fun checkDisabled(imageUtils: CustomImageUtils, sourceBitmap: Bitmap? = null): Boolean? {
        return null
    }

    /**
     * Gets the location of the component on screen.
     *
     * Mostly a wrapper around [CustomImageUtils.findImage].
     *
     * @param imageUtils A reference to a CustomImageUtils instance.
     * @param region The screen region to search in.
     * @param tries The number of attempts when searching for this image.
     * @param confidence The threshold (0.0, 1.0] to use when performing OCR.
     * @return If the component was detected, then the Point and the screenshot bitmap are returned. Otherwise, null and the screenshot bitmap are returned.
     */
    fun find(imageUtils: CustomImageUtils, region: IntArray? = null, tries: Int = 1, confidence: Double? = null): Pair<Point?, Bitmap>

    /**
     * Gets the location of the component within a source bitmap.
     *
     * Mostly a wrapper around [CustomImageUtils.findImageWithBitmap].
     *
     * @param imageUtils A reference to a CustomImageUtils instance.
     * @param sourceBitmap The source bitmap to search within for the component.
     * @param region The screen region to search in.
     * @param confidence The threshold (0.0, 1.0] to use when performing OCR.
     * @return If the component was detected, returns the Point. Else returns null.
     */
    fun findImageWithBitmap(imageUtils: CustomImageUtils, sourceBitmap: Bitmap, region: IntArray? = null, confidence: Double? = null): Point?

    /**
     * Attempts to click on the component.
     *
     * @param imageUtils A reference to a CustomImageUtils instance.
     * @param region The screen region to search in.
     * @param tries The number of attempts when searching for this image.
     * @param confidence The threshold (0.0, 1.0] to use when performing OCR.
     * @return True if the component was detected and clicked.
     */
    fun click(
        imageUtils: CustomImageUtils,
        region: IntArray? = null,
        sourceBitmap: Bitmap? = null,
        tries: Int = 1,
        taps: Int = 1,
        confidence: Double? = null,
        expectedGeneration: Long? = null,
        isStopped: () -> Boolean = ::isStopOrInterruptRequested,
    ): Boolean

    /**
     * Performs a tap on the screen at the coordinates and then will wait until the game processes the server request and gets a response back.
     *
     * @param x The x-coordinate.
     * @param y The y-coordinate.
     * @param imageName The template image name to use for tap location randomization.
     * @param taps The number of taps.
     */
    fun tap(x: Double, y: Double, imageName: String? = null, taps: Int = 1): Boolean {
        if (OwnUiForeground.waitForGame()) return false
        return tapDispatched(x, y, imageName, taps = taps)
    }

    /**
     * Dispatches a tap without waiting for own UI. Callers must already have guarded against
     * own UI (either via [tap] or by aborting on hold in [dispatchValidatedComponentClick]).
     */
    fun tapDispatched(x: Double, y: Double, imageName: String? = null, taps: Int = 1): Boolean =
        dispatchTapAndRecord(
            dispatch = { MyAccessibilityService.getInstance().tapCanonical(x, y, imageName, taps = taps) },
            onDispatched = {
                ProgressTracker.noteAction()
            },
        )
}

/**
 * Runs [dispatch] and invokes [onDispatched] only when the tap gesture was actually accepted,
 * so rejected taps while accessibility is dead do not inflate action counts or freeze detection.
 */
internal inline fun dispatchTapAndRecord(
    dispatch: () -> Boolean,
    onDispatched: () -> Unit,
): Boolean {
    val tapped = dispatch()
    if (tapped) {
        onDispatched()
    }
    return tapped
}

/**
 * Dispatches a component click after template lookup, returning false and skipping [afterTap] when
 * lookup missed, own UI entered or flickered across lookup (generation changed), or the underlying
 * tap gesture was rejected. Waits for the game to return to foreground before returning false when
 * own UI is still in front so callers do not spin tightly while our UI is open.
 */
internal fun <P> dispatchComponentClick(
    point: P?,
    performTap: (P) -> Boolean,
    afterTap: () -> Unit = {},
    startGeneration: Long? = null,
    currentGeneration: () -> Long = { OwnUiForeground.generation() },
    ownUiInFront: () -> Boolean = { OwnUiForeground.resumed },
    waitForGame: () -> Boolean = { OwnUiForeground.waitForGame() },
    isStopped: () -> Boolean = ::isStopOrInterruptRequested,
): Boolean {
    if (point == null || isStopped()) return false
    if (startGeneration != null && (ownUiInFront() || currentGeneration() != startGeneration)) {
        if (ownUiInFront()) waitForGame()
        return false
    }
    if (isStopped()) return false
    if (!performTap(point)) return false
    afterTap()
    return true
}

/**
 * Dispatches a click against a pre-validated frame only if [findPoint] succeeds, no stop arrived
 * during template lookup, and game foreground was never lost (so a replacement dialog cannot
 * receive stale coordinates).
 */
internal fun <P> dispatchValidatedComponentClick(
    isStopped: () -> Boolean,
    ownUiInFront: () -> Boolean,
    waitForGame: () -> Boolean,
    findPoint: () -> P?,
    performTap: (P) -> Boolean,
    foregroundGeneration: () -> Long = { 0L },
    expectedGeneration: Long? = null,
): Boolean {
    val startGen = expectedGeneration ?: foregroundGeneration()
    if (isStopped() || ownUiInFront() || foregroundGeneration() != startGen) return false
    val point = findPoint() ?: return false
    if (isStopped() || ownUiInFront() || foregroundGeneration() != startGen) return false
    if (waitForGame()) return false
    if (isStopped() || ownUiInFront() || foregroundGeneration() != startGen) return false
    return performTap(point)
}

/**
 * This is an interface for the most common components seen throughout the game.
 *
 * These components are simple and only ever have a single design so they only require a single template image to find.
 */
interface ComponentInterface : BaseComponentInterface {
    val template: Template

    /** How much darker than the template (0-1 luminance) the on-screen component must be for [checkDisabled]. */
    val disabledLuminanceTolerance: Double
        get() = 0.05

    override fun find(imageUtils: CustomImageUtils, region: IntArray?, tries: Int, confidence: Double?): Pair<Point?, Bitmap> {
        return imageUtils.findImage(
            template.path,
            region = region ?: template.region,
            tries = tries,
            confidence = confidence ?: template.confidence,
            suppressError = true,
        )
    }

    override fun findImageWithBitmap(imageUtils: CustomImageUtils, sourceBitmap: Bitmap, region: IntArray?, confidence: Double?): Point? {
        // If we are searching within a cropped bitmap (like an entry bitmap), we should default to searching the entire bitmap
        // if no specific region is provided. This prevents out-of-bounds errors from default regions intended for full-screen use.
        // Width is `<` not `!=`: some devices' ImageReader appends row-stride padding columns on the right, making a genuine
        // full-screen capture slightly WIDER than displayWidth. Dropping the region for that case lost the half-screen
        // restriction and let corner templates cross-match into the wrong half. Only a narrower bitmap is a real crop.
        val searchRegion =
            if (region == null && (sourceBitmap.width < CanonicalScreen.width || sourceBitmap.height != CanonicalScreen.height)) {
                intArrayOf(0, 0, 0, 0)
            } else {
                region ?: template.region
            }

        return imageUtils.findImageWithBitmap(
            templateName = template.path,
            sourceBitmap = sourceBitmap,
            region = searchRegion,
            customConfidence = confidence ?: template.confidence,
            suppressError = true,
        )
    }

    /**
     * Finds all occurrences of the component on screen.
     *
     * @param imageUtils A reference to a CustomImageUtils instance.
     * @param region The screen region to search in.
     * @param confidence The threshold (0.0, 1.0] to use when performing image matching.
     * @param ignoreDisabled Whether to drop disabled items from the list of results.
     * @return A list of Points where the component was found.
     */
    fun findAll(imageUtils: CustomImageUtils, region: IntArray? = null, sourceBitmap: Bitmap? = null, confidence: Double? = null, ignoreDisabled: Boolean = false): ArrayList<Point> {
        val bitmap: Bitmap = sourceBitmap ?: imageUtils.getSourceBitmap()

        // If we are searching within a cropped bitmap (like an entry bitmap), we should default to searching the entire bitmap
        // if no specific region is provided. Width is `<` not `!=` so a row-stride-padded (wider-than-displayWidth)
        // full-screen capture keeps its region instead of being mistaken for a crop. See findImageWithBitmap above.
        val searchRegion =
            if (region == null && (bitmap.width < CanonicalScreen.width || bitmap.height != CanonicalScreen.height)) {
                intArrayOf(0, 0, 0, 0)
            } else {
                region ?: template.region
            }

        val points: ArrayList<Point> =
            imageUtils.findAllWithBitmap(
                template.path,
                region = searchRegion,
                sourceBitmap = bitmap,
                customConfidence = (confidence ?: template.confidence),
            )

        if (!ignoreDisabled) {
            return points
        }

        val templateBitmap: Bitmap = template.getBitmap(imageUtils)!!
        val enabledPoints: List<Point> =
            points.mapNotNull {
                val x: Int = (it.x - (templateBitmap.width / 2)).toInt()
                val y: Int = (it.y - (templateBitmap.height / 2)).toInt()
                val cropped: Bitmap? =
                    imageUtils.createSafeBitmap(
                        bitmap,
                        x,
                        y,
                        templateBitmap.width,
                        templateBitmap.height,
                        "component: findAll enabled",
                    )
                if (cropped == null) {
                    null
                } else if (checkDisabled(imageUtils, cropped) == true) {
                    null
                } else {
                    it
                }
            }.sortedBy { it.y }

        return ArrayList(enabledPoints)
    }

    /**
     * Finds all occurrences of the component within a source bitmap.
     *
     * @param imageUtils A reference to a CustomImageUtils instance.
     * @param sourceBitmap The source bitmap to search within.
     * @param region The screen region to search in.
     * @param confidence The threshold (0.0, 1.0] to use when performing image matching.
     * @return A list of Points where the component was found.
     */
    fun findAllWithBitmap(imageUtils: CustomImageUtils, sourceBitmap: Bitmap, region: IntArray? = null, confidence: Double? = null): ArrayList<Point> {
        return imageUtils.findAllWithBitmap(template.path, sourceBitmap = sourceBitmap, region = region ?: template.region, customConfidence = (confidence ?: template.confidence))
    }

    override fun check(imageUtils: CustomImageUtils, region: IntArray?, sourceBitmap: Bitmap?, tries: Int, confidence: Double?): Boolean {
        return if (sourceBitmap == null) {
            find(imageUtils = imageUtils, region = region ?: template.region, tries = tries, confidence = confidence ?: template.confidence).first != null
        } else {
            findImageWithBitmap(imageUtils = imageUtils, region = region ?: template.region, sourceBitmap = sourceBitmap, confidence = confidence ?: template.confidence) != null
        }
    }

    /**
     * Checks if the component is on screen, shrinking the template by each factor in [shrinkFactors] until one matches.
     *
     * Use this for text the game shrinks to fit a fixed-width slot, where the on-screen size no longer matches the captured template. Ordinary components should keep using [check], which only
     * probes the captured size.
     *
     * @param imageUtils A reference to a CustomImageUtils instance.
     * @param sourceBitmap The source bitmap to search within.
     * @param shrinkFactors The factors to shrink the template by, in the order they should be attempted.
     * @param region The screen region to search in.
     * @param confidence The threshold (0.0, 1.0] required for a match.
     * @return The factor that matched, or null if the component was not found at any of them.
     */
    fun checkAtScales(imageUtils: CustomImageUtils, sourceBitmap: Bitmap, shrinkFactors: List<Double>, region: IntArray? = null, confidence: Double? = null): Double? =
        matchAtScales(imageUtils, sourceBitmap, shrinkFactors, region, confidence)?.first

    /** Like [checkAtScales], but returns where the component matched. */
    fun findAtScales(imageUtils: CustomImageUtils, sourceBitmap: Bitmap, shrinkFactors: List<Double>, region: IntArray? = null, confidence: Double? = null): Point? =
        matchAtScales(imageUtils, sourceBitmap, shrinkFactors, region, confidence)?.second

    private fun matchAtScales(imageUtils: CustomImageUtils, sourceBitmap: Bitmap, shrinkFactors: List<Double>, region: IntArray?, confidence: Double?): Pair<Double, Point>? {
        val templateBitmap: Bitmap = template.getBitmap(imageUtils) ?: return null
        return imageUtils.matchTemplateAtScales(
            sourceBitmap = sourceBitmap,
            templateBitmap = templateBitmap,
            templateName = template.path,
            shrinkFactors = shrinkFactors,
            region = region ?: template.region,
            customConfidence = confidence ?: template.confidence,
        )
    }

    /**
     * Checks if the component is in a disabled state.
     *
     * @param imageUtils See [BaseComponentInterface.checkDisabled]
     * @param sourceBitmap See [BaseComponentInterface.checkDisabled]
     * @return See [BaseComponentInterface.checkDisabled]
     */
    override fun checkDisabled(imageUtils: CustomImageUtils, sourceBitmap: Bitmap?): Boolean? {
        val sourceBitmap: Bitmap = sourceBitmap ?: imageUtils.getSourceBitmap()
        val templateBitmap: Bitmap = template.getBitmap(imageUtils)!!
        val point: Point = findImageWithBitmap(imageUtils, sourceBitmap = sourceBitmap) ?: return null

        val bitmap: Bitmap? =
            imageUtils.createSafeBitmap(
                sourceBitmap,
                (point.x - (templateBitmap.width / 2)).toInt(),
                (point.y - (templateBitmap.height / 2)).toInt(),
                templateBitmap.width,
                templateBitmap.height,
                "checkDisabled cropped",
            )
        if (bitmap == null) {
            return null
        }
        val res: Int = imageUtils.compareBitmapLuminance(bitmap, templateBitmap, tolerance = disabledLuminanceTolerance)
        // If templateBitmap is darker than the detected bitmap, we return true.
        return res > 0
    }

    override fun click(
        imageUtils: CustomImageUtils,
        region: IntArray?,
        sourceBitmap: Bitmap?,
        tries: Int,
        taps: Int,
        confidence: Double?,
        expectedGeneration: Long?,
        isStopped: () -> Boolean,
    ): Boolean {
        if (isStopped()) return false
        val startGen = expectedGeneration ?: OwnUiForeground.generation()
        val point =
            if (sourceBitmap == null) {
                find(imageUtils = imageUtils, region = region ?: template.region, tries = tries, confidence = confidence ?: template.confidence).first
            } else {
                findImageWithBitmap(imageUtils = imageUtils, region = region, sourceBitmap = sourceBitmap, confidence = confidence ?: template.confidence)
            }
        return dispatchComponentClick(
            point = point,
            performTap = { point -> tap(point.x, point.y, template.path, taps = taps) },
            startGeneration = startGen,
            isStopped = isStopped,
        )
    }

    /**
     * Clicks a component only if [isStopped] stays false both before and after template lookup,
     * preventing a late tap when a Stop, Skip, or interrupt arrives during template matching.
     */
    fun clickIfNotStopped(
        imageUtils: CustomImageUtils,
        isStopped: () -> Boolean = ::isGestureAborted,
        region: IntArray? = null,
        sourceBitmap: Bitmap? = null,
        tries: Int = 1,
        taps: Int = 1,
        confidence: Double? = null,
        onTapStarted: () -> Unit = {},
    ): Boolean =
        dispatchStopCheckedComponentClick(
            isStopped = isStopped,
            findPoint = {
                if (sourceBitmap == null) {
                    find(imageUtils = imageUtils, region = region ?: template.region, tries = tries, confidence = confidence ?: template.confidence).first
                } else {
                    findImageWithBitmap(imageUtils = imageUtils, region = region, sourceBitmap = sourceBitmap, confidence = confidence ?: template.confidence)
                }
            },
            performTap = { point ->
                if (OwnUiForeground.waitForGame()) return@dispatchStopCheckedComponentClick false
                if (isStopped()) return@dispatchStopCheckedComponentClick false
                onTapStarted()
                tapDispatched(point.x, point.y, template.path, taps = taps)
            },
        )

    /**
     * Clicks a component located on a pre-validated [sourceBitmap], aborting with zero gesture if
     * [isStopped] triggers during lookup or if [OwnUiForeground] held (indicating the screen may
     * have changed since [sourceBitmap] was captured).
     */
    fun clickValidated(
        imageUtils: CustomImageUtils,
        sourceBitmap: Bitmap,
        isStopped: () -> Boolean,
        region: IntArray? = null,
        taps: Int = 1,
        confidence: Double? = null,
        expectedGeneration: Long? = null,
    ): Boolean =
        dispatchValidatedComponentClick(
            isStopped = isStopped,
            ownUiInFront = { OwnUiForeground.resumed },
            waitForGame = { OwnUiForeground.waitForGame() },
            findPoint = {
                findImageWithBitmap(imageUtils = imageUtils, region = region, sourceBitmap = sourceBitmap, confidence = confidence ?: template.confidence)
            },
            performTap = { point ->
                tapDispatched(point.x, point.y, template.path, taps = taps)
            },
            foregroundGeneration = { OwnUiForeground.generation() },
            expectedGeneration = expectedGeneration,
        )
}

interface ButtonInterface : ComponentInterface {
    /**
     * Attempts to click on the component.
     *
     * @param imageUtils A reference to a CustomImageUtils instance.
     * @param region The screen region to search in.
     * @param tries The number of attempts when searching for this image.
     * @param confidence The threshold (0.0, 1.0] to use when performing OCR.
     * @param handleDialogs An optional reference to the [DialogHandler.handleDialogs] function. Defaults to null. If specified, then the handleDialogs function will be called after the click action
     *    takes place.
     * @param bTriggersLoading Whether clicking this button triggers a connection to the game server. This argument is passed to the [handleDialogs] call. This argument is ignored if [handleDialogs]
     *    is null.
     * @return True if the component was detected and clicked.
     */
    fun click(
        imageUtils: CustomImageUtils,
        region: IntArray? = null,
        sourceBitmap: Bitmap? = null,
        tries: Int = 1,
        taps: Int = 1,
        confidence: Double? = null,
        handleDialogs: ((dialog: DialogInterface?, args: Map<String, Any>) -> DialogHandlerResult)? = null,
        bTriggersLoading: Boolean = false,
        expectedGeneration: Long? = null,
        isStopped: () -> Boolean = ::isStopOrInterruptRequested,
    ): Boolean {
        if (isStopped()) return false
        val startGen = expectedGeneration ?: OwnUiForeground.generation()
        val point =
            if (sourceBitmap == null) {
                find(imageUtils = imageUtils, region = region ?: template.region, tries = tries, confidence = confidence ?: template.confidence).first
            } else {
                findImageWithBitmap(imageUtils = imageUtils, region = region ?: template.region, sourceBitmap = sourceBitmap, confidence = confidence ?: template.confidence)
            }
        return dispatchComponentClick(
            point = point,
            performTap = { point -> tap(point.x, point.y, template.path, taps = taps) },
            afterTap = {
                if (handleDialogs != null) {
                    handleDialogs(
                        null,
                        mapOf<String, Any>(
                            "bShouldWait" to true,
                            "bShouldWaitForLoading" to bTriggersLoading,
                        ),
                    )
                }
            },
            startGeneration = startGen,
            isStopped = isStopped,
        )
    }
}

/**
 * A component with multiple possible designs, each needing its own template to detect reliably.
 *
 * E.g. a button whose image background varies: one template per design.
 */
interface ComplexComponentInterface : BaseComponentInterface {
    val templates: List<Template>

    override fun find(imageUtils: CustomImageUtils, region: IntArray?, tries: Int, confidence: Double?): Pair<Point?, Bitmap> {
        for (template in templates) {
            val result: Pair<Point?, Bitmap> =
                imageUtils.findImage(template.path, region = region ?: template.region, tries = tries, confidence = confidence ?: template.confidence, suppressError = true)
            if (result.first != null) {
                return result
            }
        }
        return Pair(null, imageUtils.getSourceBitmap())
    }

    override fun findImageWithBitmap(imageUtils: CustomImageUtils, sourceBitmap: Bitmap, region: IntArray?, confidence: Double?): Point? {
        // Width is `<` not `!=`: a row-stride-padded full-screen capture is wider than displayWidth but still genuine,
        // so it must keep its region. See the matching note in ComponentInterface.findImageWithBitmap.
        val searchRegion =
            if (region == null && (sourceBitmap.width < CanonicalScreen.width || sourceBitmap.height != CanonicalScreen.height)) {
                intArrayOf(0, 0, 0, 0)
            } else {
                region
            }

        for (template in templates) {
            val result: Point? =
                imageUtils.findImageWithBitmap(
                    template.path,
                    sourceBitmap,
                    searchRegion ?: template.region,
                    customConfidence = confidence ?: template.confidence,
                    suppressError = true,
                )
            if (result != null) {
                return result
            }
        }
        return null
    }

    /**
     * Finds all occurrences of the components on screen.
     *
     * @param imageUtils A reference to a CustomImageUtils instance.
     * @param region The screen region to search in.
     * @param confidence The threshold (0.0, 1.0] to use when performing image matching.
     * @param ignoreDisabled Whether to drop disabled items from the list of results.
     * @return A list of Points where the component was found.
     */
    fun findAll(imageUtils: CustomImageUtils, region: IntArray? = null, sourceBitmap: Bitmap? = null, confidence: Double? = null, ignoreDisabled: Boolean = false): ArrayList<Point> {
        val res: MutableList<Point> = mutableListOf()
        val bitmap: Bitmap = sourceBitmap ?: imageUtils.getSourceBitmap()

        for (template in templates) {
            val points: ArrayList<Point> =
                imageUtils.findAllWithBitmap(
                    template.path,
                    region = region ?: template.region,
                    sourceBitmap = bitmap,
                    customConfidence = (confidence ?: template.confidence),
                )

            if (!ignoreDisabled) {
                res.addAll(points)
                continue
            }

            val templateBitmap: Bitmap = template.getBitmap(imageUtils)!!
            val enabledPoints: List<Point> =
                points.mapNotNull {
                    val x: Int = (it.x - (templateBitmap.width / 2)).toInt()
                    val y: Int = (it.y - (templateBitmap.height / 2)).toInt()
                    val cropped: Bitmap? =
                        imageUtils.createSafeBitmap(
                            bitmap,
                            x,
                            y,
                            templateBitmap.width,
                            templateBitmap.height,
                            "component: findAll enabled",
                        )
                    if (cropped == null) {
                        null
                    } else if (checkDisabled(imageUtils, cropped) == true) {
                        null
                    } else {
                        it
                    }
                }
            res.addAll(enabledPoints)
        }

        return ArrayList(res.sortedBy { it.y })
    }

    override fun check(imageUtils: CustomImageUtils, region: IntArray?, sourceBitmap: Bitmap?, tries: Int, confidence: Double?): Boolean {
        for (template in templates) {
            val found: Boolean =
                if (sourceBitmap == null) {
                    find(imageUtils = imageUtils, region = region ?: template.region, tries = tries, confidence = confidence ?: template.confidence).first != null
                } else {
                    findImageWithBitmap(imageUtils = imageUtils, region = region ?: template.region, sourceBitmap = sourceBitmap, confidence = confidence ?: template.confidence) != null
                }
            if (!found) {
                return false
            }
        }

        return true
    }

    override fun click(
        imageUtils: CustomImageUtils,
        region: IntArray?,
        sourceBitmap: Bitmap?,
        tries: Int,
        taps: Int,
        confidence: Double?,
        expectedGeneration: Long?,
        isStopped: () -> Boolean,
    ): Boolean {
        if (isStopped()) return false
        val startGen = expectedGeneration ?: OwnUiForeground.generation()
        var resultTemplate: Template? = null
        var resultPoint: Point? = null
        for (template in templates) {
            resultPoint =
                if (sourceBitmap == null) {
                    imageUtils.findImage(
                        templateName = template.path,
                        region = region ?: template.region,
                        tries = tries,
                        confidence = confidence ?: template.confidence,
                        suppressError = true,
                    ).first
                } else {
                    imageUtils.findImageWithBitmap(
                        templateName = template.path,
                        region = region ?: template.region,
                        sourceBitmap = sourceBitmap,
                        customConfidence = confidence ?: template.confidence,
                        suppressError = true,
                    )
                }
            if (resultPoint != null) {
                resultTemplate = template
                break
            }
        }

        // Failed to find any of the templates on the screen.
        if (resultPoint == null || resultTemplate == null) {
            return false
        }

        return dispatchComponentClick(
            point = resultPoint,
            performTap = { tap(it.x, it.y, resultTemplate.path, taps = taps) },
            startGeneration = startGen,
            isStopped = isStopped,
        )
    }
}

/**
 * A button with multiple states, only one active at a time. Like `ComplexComponentInterface` but it matches a logical
 * OR across templates rather than requiring all of them.
 */
interface MultiStateButtonInterface : ComplexComponentInterface {
    override fun find(imageUtils: CustomImageUtils, region: IntArray?, tries: Int, confidence: Double?): Pair<Point?, Bitmap> {
        for (template in templates) {
            val (point, bitmap) =
                imageUtils.findImage(template.path, region = region ?: template.region, tries = tries, confidence = confidence ?: template.confidence, suppressError = true)
            if (point != null) {
                return Pair(point, bitmap)
            }
        }
        return Pair(null, createBitmap(1, 1))
    }
}

/** True when a user/bot Stop or thread interrupt has requested an abort. */
internal fun isStopOrInterruptRequested(): Boolean =
    StartModule.queueStopRequested ||
        Thread.currentThread().isInterrupted

/** True when the bot service is not running, a Stop was requested, or the thread is interrupted (ignores queue skip). */
internal fun isHardStopped(): Boolean =
    !BotService.isRunning ||
        isStopOrInterruptRequested()

/** True when a stop, queue skip, or thread interrupt has aborted pending gesture dispatch. */
internal fun isGestureAborted(): Boolean =
    isHardStopped() ||
        StartModule.queueSkipRequested

/**
 * Looks up a click target and dispatches it only when [isStopped] stays false and foreground
 * generation stays unchanged before lookup and again right before tap dispatch.
 */
internal fun <P> dispatchStopCheckedComponentClick(
    isStopped: () -> Boolean,
    findPoint: () -> P?,
    performTap: (P) -> Boolean,
    currentGeneration: () -> Long = { OwnUiForeground.generation() },
    ownUiInFront: () -> Boolean = { OwnUiForeground.resumed },
    waitForGame: () -> Boolean = { OwnUiForeground.waitForGame() },
): Boolean {
    if (isStopped()) return false
    if (ownUiInFront()) {
        waitForGame()
        return false
    }
    val startGen = currentGeneration()
    val point = findPoint() ?: return false
    if (isStopped()) return false
    if (ownUiInFront() || currentGeneration() != startGen) {
        if (ownUiInFront()) waitForGame()
        return false
    }
    return performTap(point)
}
