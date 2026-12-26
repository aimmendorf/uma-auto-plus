package com.steve1316.uma_android_automation.utils

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.util.Log
import androidx.core.graphics.createBitmap
import androidx.core.graphics.scale
import com.google.mlkit.vision.common.InputImage
import com.steve1316.automation_library.data.SharedData
import com.steve1316.automation_library.utils.BotService
import com.steve1316.automation_library.utils.ImageUtils
import com.steve1316.automation_library.utils.MediaProjectionService
import com.steve1316.automation_library.utils.MessageLog
import com.steve1316.automation_library.utils.SettingsHelper
import com.steve1316.uma_android_automation.MainActivity
import com.steve1316.uma_android_automation.StartModule
import com.steve1316.uma_android_automation.bot.Game
import com.steve1316.uma_android_automation.bot.GrandConcertScenario
import com.steve1316.uma_android_automation.bot.GrandmastersScenario
import com.steve1316.uma_android_automation.bot.SKILL_POINTS_UNREADABLE
import com.steve1316.uma_android_automation.bot.parseSkillPointsText
import com.steve1316.uma_android_automation.components.ButtonRaceListFullStats
import com.steve1316.uma_android_automation.components.ComponentInterface
import com.steve1316.uma_android_automation.components.IconEnergyBarLeftPart
import com.steve1316.uma_android_automation.components.IconEnergyBarRightPart0
import com.steve1316.uma_android_automation.components.IconEnergyBarRightPart1
import com.steve1316.uma_android_automation.components.IconEventTitleSpacer
import com.steve1316.uma_android_automation.components.IconRaceDayRibbon
import com.steve1316.uma_android_automation.components.IconRaceListPredictionDoubleStar
import com.steve1316.uma_android_automation.components.IconRaceListPredictionSingleStar
import com.steve1316.uma_android_automation.components.IconRecreationDateOpen
import com.steve1316.uma_android_automation.components.IconStatBlockGroup
import com.steve1316.uma_android_automation.components.IconStatBlockGuts
import com.steve1316.uma_android_automation.components.IconStatBlockPower
import com.steve1316.uma_android_automation.components.IconStatBlockSpeed
import com.steve1316.uma_android_automation.components.IconStatBlockStamina
import com.steve1316.uma_android_automation.components.IconStatBlockTrainer
import com.steve1316.uma_android_automation.components.IconStatBlockWit
import com.steve1316.uma_android_automation.components.IconStatSupportEtsukoOtonashi
import com.steve1316.uma_android_automation.components.IconStatSupportRikoKashimoto
import com.steve1316.uma_android_automation.components.IconStatSupportYayoiAkikawa
import com.steve1316.uma_android_automation.components.IconUnityCupSpiritExplosion
import com.steve1316.uma_android_automation.components.IconUnityCupSpiritTraining
import com.steve1316.uma_android_automation.components.LabelEnergy
import com.steve1316.uma_android_automation.components.LabelEventProgress
import com.steve1316.uma_android_automation.components.LabelHomeMenu
import com.steve1316.uma_android_automation.components.LabelRivalRacer
import com.steve1316.uma_android_automation.components.LabelStatMaxed
import com.steve1316.uma_android_automation.components.LabelStatTableHeaderSkillPoints
import com.steve1316.uma_android_automation.components.LabelStatTrackSurface
import com.steve1316.uma_android_automation.components.LabelTrainingFailureChance
import com.steve1316.uma_android_automation.components.Region
import com.steve1316.uma_android_automation.types.BoundingBox
import com.steve1316.uma_android_automation.types.PredictionTier
import com.steve1316.uma_android_automation.types.StatName
import org.opencv.android.Utils
import org.opencv.core.*
import org.opencv.imgcodecs.Imgcodecs
import org.opencv.imgproc.Imgproc
import java.io.File
import java.lang.Integer.max
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import java.util.concurrent.locks.LockSupport
import kotlin.collections.component1
import kotlin.collections.component2
import kotlin.math.abs
import kotlin.math.sqrt
import kotlin.random.Random
import kotlin.text.replace

// //////////////////////////////////////////////////////////////////////////////////////////////////
// //////////////////////////////////////////////////////////////////////////////////////////////////
// Rainbow-ring detection constants

// The support face circles (findSupportFaceCircles) and the debug annotate crop (debugRainbowDetection) both scan the top-right third of the screen down to this fraction of the height.
// The rest of the rainbow-ring tuning (glow HSV bands, Hough params) lives as locals in the detector functions since each is used in only one place.
private const val RAINBOW_SUPPORT_REGION_HEIGHT_FRACTION = 0.75

/**
 * Whether the three rainbow-glow hue fractions indicate a rainbow ring. A ring is present only when all three pastel hues (green, cyan, pink) each exceed the presence floor, which is
 * the signature that separates a real rainbow glow from a background that happens to be one of those colors. Pure so it is unit-testable without OpenCV.
 *
 * @param greenFraction Fraction of annulus pixels in the green hue band.
 * @param cyanFraction Fraction of annulus pixels in the cyan hue band.
 * @param pinkFraction Fraction of annulus pixels in the pink hue band.
 * @param minFraction The presence floor a hue must exceed to count.
 * @return The number of the three hues that are present (a ring needs all three).
 */
internal fun rainbowHuesPresent(greenFraction: Double, cyanFraction: Double, pinkFraction: Double, minFraction: Double = 0.03): Int =
    listOf(greenFraction, cyanFraction, pinkFraction).count { it > minFraction }

/**
 * Returns the key with the highest score, but only if that score clears the floor. This is the argmax that replaces the old first-match-wins loop for aptitude letter detection, so a lower-ranked
 * letter that merely clears the confidence floor can no longer win over the true best match. Pure so it is unit-testable without OpenCV.
 *
 * @param scores Map of candidate keys to their template-match correlation scores.
 * @param floor The minimum score the winner must reach to be accepted.
 * @return The key with the highest score at or above [floor], or null if the map is empty or the best score is below the floor.
 */
internal fun <K> argMaxAboveFloor(scores: Map<K, Double>, floor: Double): K? {
    val best = scores.maxByOrNull { it.value } ?: return null
    return if (best.value >= floor) best.key else null
}

/**
 * Reconciles an extra-race fan OCR string against the known fan values for the current turn's races.
 *
 * The digits-only Tesseract pass on the Extra Races card can misread a leading '+' as '4' and append a single
 * trailing glyph as a stray digit (e.g. "+6,700" -> "467002", "+10,000" -> "100001"). Candidates are checked
 * by fewest digit changes (exact match, then 1 stray digit at either end, then 2 stray digits), and same-tier
 * ambiguity or unknown values stay raw.
 */
internal fun reconcileExtraRaceFans(rawText: String, turnFanValues: Set<Int>): Int {
    val cleaned = rawText.replace(Regex("[^0-9]"), "")
    val rawInt = cleaned.toIntOrNull() ?: return -1
    if (turnFanValues.isEmpty() || rawInt in turnFanValues) return rawInt

    fun matchInTurn(slice: String): Int? {
        if (slice.isEmpty() || slice[0] == '0') return null
        val value = slice.toIntOrNull() ?: return null
        return value.takeIf { it in turnFanValues }
    }

    // Prefer the fewest digit changes: 1 stray digit (trailing or leading '4') before 2 stray digits.
    if (cleaned.length >= 2) {
        val singleEdit = linkedSetOf<Int>()
        matchInTurn(cleaned.dropLast(1))?.let { singleEdit.add(it) }
        if (cleaned.startsWith('4')) {
            matchInTurn(cleaned.drop(1))?.let { singleEdit.add(it) }
        }
        if (singleEdit.size == 1) return singleEdit.single()
        if (singleEdit.size > 1) return rawInt
    }

    if (cleaned.startsWith('4') && cleaned.length >= 3) {
        matchInTurn(cleaned.substring(1, cleaned.length - 1))?.let { return it }
    }

    return rawInt
}

// Unscaled, the Details dialog stat read lost everything after a leading "1" in 34 of 152 live reads; the main screen reads the same digits at 2x and lost 0 of 727.
internal const val DIALOG_STAT_READ_SCALE = 2.0
internal const val DIALOG_STAT_REREAD_SCALE = 3.0

/** One ML Kit text block: its bounding box in the read bitmap's pixels, and its text. */
internal class OcrTextBlock(val top: Int, val bottom: Int, val left: Int, val text: String)

/**
 * All blocks' text in reading order, joined with spaces. Blocks that overlap vertically by at least half the shorter one form a line (separate blocks
 * on one line can have slightly different tops), read left to right; lines read top to bottom.
 */
internal fun readingOrderText(blocks: List<OcrTextBlock>): String {
    val lines = mutableListOf<MutableList<OcrTextBlock>>()
    for (block in blocks.sortedBy { it.top }) {
        val line = lines.lastOrNull()
        if (line != null && onSameLine(line, block)) line.add(block) else lines.add(mutableListOf(block))
    }
    return lines.joinToString(" ") { line -> line.sortedBy { it.left }.joinToString(" ") { it.text.trim() } }.trim()
}

private fun onSameLine(line: List<OcrTextBlock>, block: OcrTextBlock): Boolean {
    val top = line.minOf { it.top }
    val bottom = line.maxOf { it.bottom }
    val overlap = minOf(bottom, block.bottom) - maxOf(top, block.top)
    return overlap * 2 >= minOf(bottom - top, block.bottom - block.top).coerceAtLeast(1)
}

/**
 * Starts an asynchronous read and waits for its result, which arrives whole through `publish` (or not at all through `fail`). Null on timeout: a late
 * result is ignored, never read half-added. An interrupt (a Stop or the watchdog) propagates.
 */
internal fun <T> awaitWholeResult(
    timeoutMs: Long,
    start: (publish: (List<T>) -> Unit, fail: () -> Unit) -> Unit,
): List<T>? {
    val result = AtomicReference<List<T>>(emptyList())
    val latch = CountDownLatch(1)
    start({
        result.set(it)
        latch.countDown()
    }, { latch.countDown() })
    return if (latch.await(timeoutMs, TimeUnit.MILLISECONDS)) result.get() else null
}

/** A block this close to a Details cell crop's top or bottom edge was cut by the crop. */
internal const val DETAILS_CELL_EDGE_PX = 2

/**
 * A Details cell's text. With more than one block, a block touching the crop's top or bottom edge is a clipped line of the neighbouring row: joined
 * in front of the cell's own name it leads the fuzzy match to a different skill, so only the blocks inside the crop are read.
 */
internal fun detailsCellText(blocks: List<OcrTextBlock>, height: Int): String =
    readingOrderText(if (blocks.size <= 1) blocks else blocks.filter { it.top > DETAILS_CELL_EDGE_PX && it.bottom < height - DETAILS_CELL_EDGE_PX })

/**
 * A scrollbar rail and its thumb are tall, narrow, vertical slivers, and nothing else in the scrollbar's column is. Hue and saturation are deliberately left unconstrained in
 * [CustomImageUtils.detectScrollBar] so the near-grey widget survives device rendering variance, so this shape gate is what keeps a pale badge or a rounded card corner from being crowned the
 * largest contour and returned as the bar. Measured on the reference device: the rail is 10x607 and the thumb 10x425, so both clear the 2:1 ratio by a wide margin. Pure so it is unit-testable
 * without OpenCV.
 *
 * @param width The bounding-rect width of the candidate contour.
 * @param height The bounding-rect height of the candidate contour.
 * @return True when the contour is tall and narrow enough to be a scrollbar sliver.
 */
internal fun isPlausibleScrollBarShape(width: Int, height: Int): Boolean = height > width * 2

/** Utility functions for image processing via CV like OpenCV. */
class CustomImageUtils(context: Context, private val game: Game) : ImageUtils(context) {
    /** OCR threshold for text recognition. */
    private val threshold: Int = SettingsHelper.getIntSetting("debug", "ocrThreshold")

    /** Whether debug mode is enabled for additional logging and saving debugging images to storage. */
    override var debugMode: Boolean = SettingsHelper.getBooleanSetting("debug", "enableDebugMode")

    /** Template matching confidence threshold. Defaults to 0.8 if setting is missing/empty. */
    override var confidence: Double =
        SettingsHelper.getStringSetting("debug", "templateMatchConfidence").toDoubleOrNull() ?: 0.8

    /** Custom scale factor for template matching. Defaults to 1.0 if setting is missing/empty. */
    override var customScale: Double =
        SettingsHelper.getStringSetting("debug", "templateMatchCustomScale").toDoubleOrNull() ?: 1.0

    /** The library's capture, sampled for the detect-only frozen-frame measure ([ProgressTracker.noteCapture]). */
    override fun getSourceBitmap(saveImage: Boolean): Bitmap {
        // Once capture stops the library keeps returning its last cached frame, which would drive
        // taps on a screen nobody can see (live 2026-09-28: 67 blind taps after the notification's Stop).
        if (!MediaProjectionService.isRunning) {
            StartModule.stopForLostCapture()
            throw InterruptedException("Screen capture stopped")
        }
        val bitmap = toCanonicalWidth(cropToScreenWidth(super.getSourceBitmap(saveImage), SharedData.displayWidth))
        ProgressTracker.noteCapture(bitmap)
        // Never collect while holding the OCR lock: a GC with finalizers can take hundreds of ms.
        RssGc.shared.noteCapture(mayCollect = !Thread.holdsLock(ocrLock))
        return bitmap
    }

    @Volatile
    private var lastCrop: Pair<Bitmap, Bitmap>? = null

    /** The library sizes its Bitmap by the ImageReader row stride, which phones pad past the screen (1088 for 1080); the padding columns are not screen. */
    private fun cropToScreenWidth(
        capture: Bitmap,
        screenWidth: Int,
    ): Bitmap {
        if (!capturePaddedPastScreen(capture.width, screenWidth)) return capture
        lastCrop?.let { (source, cropped) -> if (source === capture) return cropped }
        val cropped = Bitmap.createBitmap(capture, 0, 0, screenWidth, capture.height)
        lastCrop = capture to cropped
        return cropped
    }

    @Volatile
    private var lastCanonical: Pair<Bitmap, Bitmap>? = null

    /** A capture of any width read at [CANONICAL_WIDTH]; a 1080-wide capture is returned as it is. */
    private fun toCanonicalWidth(capture: Bitmap): Bitmap =
        toCanonicalCapture(capture, capture.width, capture.height) { width, height ->
            lastCanonical?.let { (source, scaled) -> if (source === capture) return@toCanonicalCapture scaled }
            val source = Mat()
            val resized = Mat()
            try {
                Utils.bitmapToMat(capture, source)
                val interpolation = if (capture.width > width) Imgproc.INTER_AREA else Imgproc.INTER_LINEAR
                Imgproc.resize(source, resized, Size(width.toDouble(), height.toDouble()), 0.0, 0.0, interpolation)
                val scaled = createBitmap(width, height)
                Utils.matToBitmap(resized, scaled)
                lastCanonical = capture to scaled
                scaled
            } finally {
                source.release()
                resized.release()
            }
        }

    /** Every crop, region and band is computed on the canonical capture, so the library's device size is the canonical one. */
    override val displayWidth: Int get() = CanonicalScreen.width
    override val displayHeight: Int get() = CanonicalScreen.height

    /** Offsets are canonical already. The library would scale them by raw width / 1080 and stretch heights by H/2340 on any other width. */
    override fun relWidth(oldX: Int): Int = oldX

    override fun relHeight(oldY: Int): Int = oldY

    /**
     * The Wit cell is the stat table's last column: a full-width crop ends 8 px past the table's
     * outer border, which Tesseract reads as a trailing 1 (Trackblazer WIT 136 read as 1361). On
     * 121 captured frames across Trackblazer, URA and Unity Cup the digits end by column 81 and the
     * border starts at column 92.
     */
    private val witMainScreenCropWidth = 88

    /** Maximum allowed value for a single stat. */
    private val manualStatCap: Int = SettingsHelper.getIntSetting("training", "manualStatCap")

    /**
     * Plausibility ceiling for a stat OCR read: the scenario's base cap for the stat plus headroom
     * for inherited blue-spark cap bonuses (the in-game cap renders above the base, e.g. 1448 on a
     * 1400-cap URA run), or the manual cap when the user set it higher. Reads above this are OCR
     * misreads, not real values - but a flat 1200 here froze every stat reading past 1200 once the
     * July 2026 rebalance raised the caps.
     */
    private fun statReadCeiling(statName: StatName): Int =
        maxOf(com.steve1316.uma_android_automation.bot.Training.getScenarioStatCap(game.scenario, statName), manualStatCap) + 100

    /** Whether to use YOLOv8 for stat detection. */
    private val useYolo: Boolean get() = SettingsHelper.getBooleanSetting("training", "enableYoloStatDetection")

    /**
     * Defines the details of a race.
     *
     * @property fans The number of fans awarded by the race.
     * @property hasDoublePredictions Whether the race has double circle predictions.
     * @property isRival Whether the race features a rival Umamusume.
     * @property predictionTier The fan-prediction tier of the race-list entry. Defaults to a value
     *    consistent with [hasDoublePredictions] for callers that don't detect single stars.
     */
    data class RaceDetails(
        val fans: Int,
        val hasDoublePredictions: Boolean,
        val isRival: Boolean = false,
        val predictionTier: PredictionTier = if (hasDoublePredictions) PredictionTier.DOUBLE else PredictionTier.NONE,
    )

    /**
     * Defines a block of stat information on the screen.
     *
     * @property name The name of the stat or icon.
     * @property point The screen coordinates of the stat block.
     * @property trainerName The name of the trainer associated with this block, if any.
     */
    data class StatBlock(val name: String, val point: Point, val trainerName: String? = null)

    /**
     * Defines the configuration for a single row of stat gain detection.
     *
     * @property startX The starting X-coordinate of the row.
     * @property startY The starting Y-coordinate of the row.
     * @property width The width of the detection region.
     * @property height The height of the detection region.
     * @property rowName The human-readable name of the row (e.g., "row 1").
     * @property templateSuffix The suffix to append to template names for this row (e.g., "_mini").
     * @property glyphPitch Distance between the row's glyph centres at 1080 px width.
     */
    data class StatGainRowConfig(val startX: Int, val startY: Int, val width: Int, val height: Int, val rowName: String, val templateSuffix: String, val glyphPitch: Int)

    /**
     * Defines the result of analyzing a relationship or energy bar.
     *
     * @property statName The name of the stat associated with this bar.
     * @property fillPercent The percentage of the bar that is filled.
     * @property filledSegments The number of discrete segments filled (0-5).
     * @property dominantColor The dominant color of the bar (e.g., "orange", "blue").
     * @property statBlock The underlying stat block used for analysis, if any.
     */
    data class BarFillResult(val statName: StatName, val fillPercent: Double, val filledSegments: Int, val dominantColor: String, val statBlock: StatBlock? = null) {
        /** Whether this bar belongs to a trainer support character. */
        val isTrainerSupport: Boolean
            get() = statBlock != null && statBlock.name == "trainer_support"

        /** Whether this bar belongs to a group support card (detected via [IconStatBlockGroup]). */
        val isGroupSupport: Boolean
            get() = statBlock != null && statBlock.name == "group"

        /** The name of the trainer associated with this bar. */
        val trainerName: String?
            get() = statBlock?.trainerName
    }

    /**
     * Result of the rainbow-ring detector for one circular anchor (a support face circle or a training button).
     *
     * @property huesPresent How many of the three pastel glow hues (green, cyan, pink) are present in the annulus.
     * @property greenFraction Fraction of annulus pixels in the green hue band.
     * @property cyanFraction Fraction of annulus pixels in the cyan hue band.
     * @property pinkFraction Fraction of annulus pixels in the pink hue band.
     * @property brightChromaticFraction Fraction of annulus pixels that are bright and saturated (debug metric; 0.0 outside debug mode).
     */
    data class RainbowRingResult(val huesPresent: Int, val greenFraction: Double, val cyanFraction: Double, val pinkFraction: Double, val brightChromaticFraction: Double) {
        /**
         * Whether the annulus shows a rainbow glow: all three pastel hues co-present (huesPresent == 3) and one of them vividly dominant (>= 0.08; measured true rings had a dominant hue
         * >= 0.096 versus a 0.058 false positive). Validated at 100% on the labeled training-screen dataset.
         */
        val isRainbow: Boolean
            get() = huesPresent >= 3 && maxOf(greenFraction, cyanFraction, pinkFraction) >= 0.08
    }

    /**
     * Defines the result of analyzing Spirit Explosion gauges.
     *
     * @property numGaugesCanFill Number of gauges that can be filled by this training.
     * @property numGaugesReadyToBurst Number of gauges that are already full and ready to burst.
     */
    data class SpiritGaugeResult(val numGaugesCanFill: Int, val numGaugesReadyToBurst: Int)

    /**
     * Defines the result of detecting stat gains from a training session.
     *
     * @property statGains Mapping of stat names to their detected integer gain values.
     * @property rowValuesMap Mapping of stat names to individual row values (for multi-row scenarios).
     * @property correctedStats List of stats that required value correction during detection.
     * @property goldStats Stats whose gains were drawn in gold (the training takes them past 1200).
     */
    data class StatGainResult(
        val statGains: Map<StatName, Int>,
        val rowValuesMap: Map<StatName, List<Int>>,
        val correctedStats: List<StatName> = emptyList(),
        val goldStats: Set<StatName> = emptySet(),
    )

    companion object {
        private val TAG: String = "[${MainActivity.loggerTag}]CustomImageUtils"

        /**
         * Serializes every Tesseract OCR call. TessBaseAPI / tessDigitsBaseAPI are NOT thread-safe,
         * and the training-analysis pipeline runs OCR on parallel threads (Training.kt CountDownLatch
         * blocks). Two threads hitting the shared engine race on the internal Leptonica Pix and
         * double-free it -> native SIGABRT (Scudo "invalid chunk state when deallocating"). One
         * process-wide lock around every Tesseract entry point removes the race; YOLO/template work
         * stays parallel. Held only around a leaf OCR call (never across a wait/join), so it cannot
         * deadlock.
         */
        private val ocrLock = Any()

        /** Tesseract calls running or waiting for [ocrLock]; a re-creation waits for zero. */
        private val ocrCallsInFlight = AtomicInteger(0)

        /** Runs one Tesseract call under [lock], counted in [inFlight] from before it waits for the lock until it leaves. */
        internal inline fun <T> runOcrCall(lock: Any, inFlight: AtomicInteger, block: () -> T): T {
            inFlight.incrementAndGet()
            try {
                return synchronized(lock) { block() }
            } finally {
                inFlight.decrementAndGet()
            }
        }

        /** Runs [block] under [lock], or returns [fallback] without touching an engine once the pair was [released]. */
        internal inline fun <T> runOcrUnlessReleased(lock: Any, inFlight: AtomicInteger, released: AtomicBoolean, fallback: T, block: () -> T): T =
            runOcrCall(lock, inFlight) { if (released.get()) fallback else block() }

        /** A normal read takes well under a second; only leftover reads from finished threads are waited for. */
        private const val RELEASE_WAIT_MS = 2_000L

        /**
         * Marks the pair [released], so no later call reaches an engine, then recycles both under [lock] once no Tesseract call is
         * running or waiting. Returns false when the pair was released before, or when OCR stayed busy for [waitMs]: a wedged native
         * read holds [lock] for good, so that pair is left to the finalizer instead of hanging the owner.
         * Android's finalizer frees an engine nobody recycled, and a native free slower than its 10 s watchdog ends the bot.
         */
        internal fun <E> releaseEnginesOnce(lock: Any, inFlight: AtomicInteger, released: AtomicBoolean, waitMs: Long, engines: () -> Pair<E, E>, recycle: (E) -> Unit): Boolean {
            if (!released.compareAndSet(false, true)) return false
            if (!awaitOcrIdle(inFlight, waitMs)) return false
            synchronized(lock) {
                val (text, digits) = engines()
                try {
                    recycle(text)
                } finally {
                    recycle(digits)
                }
            }
            return true
        }

        /** Waits up to [waitMs] for [inFlight] to reach zero. Parks rather than sleeps, so a stop's interrupt neither ends the wait nor is lost. */
        internal fun awaitOcrIdle(inFlight: AtomicInteger, waitMs: Long): Boolean {
            val deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(waitMs)
            var interrupted = false
            try {
                while (inFlight.get() > 0) {
                    val left = deadline - System.nanoTime()
                    if (left <= 0) return false
                    LockSupport.parkNanos(minOf(left, TimeUnit.MILLISECONDS.toNanos(10)))
                    if (Thread.interrupted()) interrupted = true
                }
                return true
            } finally {
                if (interrupted) Thread.currentThread().interrupt()
            }
        }

        /**
         * Runs [swap] under [lock] only when no Tesseract call is running or waiting; otherwise returns false without waiting.
         * Every engine access reads the engine fields inside the same lock, so a call that starts after the swap uses the new engines.
         */
        internal fun reinitWhenOcrIdle(lock: Any, inFlight: AtomicInteger, swap: () -> Unit): Boolean {
            if (inFlight.get() > 0) return false
            synchronized(lock) {
                if (inFlight.get() > 0) return false
                swap()
                return true
            }
        }

        /**
         * Runs [init], which replaces the engine pair in place, and keeps the new pair only when [ready] accepts both. Otherwise, or
         * when anything is thrown (an OutOfMemoryError included), it frees whatever [init] built, puts the old pair back and throws.
         * The old pair is freed only after the new one passed.
         */
        internal fun <E : Any> replaceEngines(read: () -> Pair<E, E>, write: (Pair<E, E>) -> Unit, init: () -> Unit, ready: (E) -> Boolean, recycle: (E) -> Unit) {
            val old = read()
            try {
                init()
                val fresh = read()
                check(ready(fresh.first) && ready(fresh.second)) { "the new Tesseract engines did not initialise" }
            } catch (t: Throwable) {
                val built = read()
                if (built.first !== old.first) runCatching { recycle(built.first) }
                if (built.second !== old.second) runCatching { recycle(built.second) }
                write(old)
                throw t
            }
            recycle(old.first)
            recycle(old.second)
        }

        /**
         * Pure retry-ladder logic behind [retryOcrOnMisread], extracted here so JUnit can exercise the
         * bounds without a Context. Runs [attempt] once at increment 0, then re-runs with +5 increments
         * while the NEXT effective threshold (baseThreshold + increment) stays below 255 - a 255
         * THRESH_BINARY pass blacks out every pixel, so such an attempt is guaranteed garbage - and
         * [maxSteps] is not exhausted. Returns the first acceptable result; on exhaustion returns the
         * FIRST attempt's result, which used the least-degraded binarization.
         */
        fun <T> runOcrRetryLadder(baseThreshold: Int, maxSteps: Int, isAcceptable: (T) -> Boolean, attempt: (thresholdIncrement: Double) -> T): T {
            val first = attempt(0.0)
            if (isAcceptable(first)) return first
            var increment = 0.0
            var steps = 0
            while (steps < maxSteps && (255.0 - baseThreshold - (increment + 5.0)) > 0.0) {
                increment += 5.0
                steps++
                val result = attempt(increment)
                if (isAcceptable(result)) return result
            }
            return first
        }

        /**
         * Seconds to let the failure bubble finish rendering before spending the next read attempt.
         * See [runFailureChanceReads].
         */
        const val FAILURE_CHANCE_RETRY_PACE: Double = 0.5

        /**
         * Pure retry loop behind [findTrainingFailureChance], extracted here so JUnit can exercise the
         * pacing and the short-circuit without a Context. Runs [attempt] (1-indexed) until it returns a
         * valid read, which is returned immediately, and reports each invalid one to [onInvalid].
         *
         * [pace] runs ONLY between a failed attempt and the next one. A failed read usually means the
         * bubble is mid-render right after a loading/"Connecting" round-trip: waitForLoading() has
         * already returned but the panel has not redrawn, so back-to-back retries re-read the same blank
         * region and burned the whole budget in ~250ms - the turn then lost its training analysis. Never
         * paced before the first attempt or after a success (that would tax the common path), and never
         * after the last attempt (no read left to benefit from it).
         *
         * @param tries The read budget; clamped to at least 1.
         * @param attempt Performs read number `i`; returns [INVALID_FAILURE_CHANCE] when it failed.
         * @param onInvalid Reports failed attempt number `i` (logging).
         * @param pace Waits out the render gap between attempts.
         * @return The first valid read, or [INVALID_FAILURE_CHANCE] when every attempt failed.
         */
        fun runFailureChanceReads(tries: Int, attempt: (attemptNumber: Int) -> Int, onInvalid: (attemptNumber: Int) -> Unit, pace: () -> Unit): Int {
            val budget: Int = maxOf(1, tries)
            for (i in 1..budget) {
                val result: Int = attempt(i)
                // Stop on the first valid read. The loop used to run all `tries` and keep the LAST
                // result, so a later failed attempt silently clobbered an earlier good read.
                if (result != INVALID_FAILURE_CHANCE) return result
                onInvalid(i)
                if (i < budget) pace()
            }
            return INVALID_FAILURE_CHANCE
        }

        /** Sentinel for a failure-chance read that could not be trusted (bubble missing, OCR garbage, >100%). */
        const val INVALID_FAILURE_CHANCE: Int = -1

        private val PERCENT_DIGITS_REGEX = Regex("""(\d+)\s*%""")
        private val DIGITS_REGEX = Regex("""\d+""")

        /**
         * Parses a failure chance bubble read: the digits right before the "%" sign, else the first digit run. OCR adds stray
         * glyphs around the number ("5 14%"), so joining every digit made values like 514.
         *
         * A value above 100 is rejected, never trimmed: a digit-drop "correction" once turned a real 55% with a stray leading 1
         * into a trusted 15% and the bot trained into the risk.
         *
         * @param requirePercent True to reject a read with no "%" sign. ML Kit reads a 0% bubble as "U70", for example.
         * @return The failure chance (0-100), or null when nothing valid was read.
         */
        fun parseFailureChance(text: String, requirePercent: Boolean): Int? {
            val normalized = text.lowercase().replace("o", "0").replace("failure", "")
            PERCENT_DIGITS_REGEX.find(normalized)?.let { return it.groupValues[1].toIntOrNull()?.takeIf { value -> value <= 100 } }
            if (requirePercent) return null
            return DIGITS_REGEX.find(normalized)?.value?.toIntOrNull()?.takeIf { it <= 100 }
        }

        /**
         * Parses the unmet-fan shortfall from a goal-criteria line ("Criteria: 1,223 fan(s) to go").
         * Null when no number precedes a "fan" token - "Entry criteria met!" and unrelated text
         * parse to null. OCR regularly mangles the "(s)" suffix, so only the "fan" stem is required.
         */
        fun parseFanShortfall(text: String): Int? =
            Regex("([0-9][0-9,]*)\\s*fan", RegexOption.IGNORE_CASE)
                .find(text)?.groupValues?.get(1)?.replace(",", "")?.toIntOrNull()

        @Volatile
        private var yoloDetectorInstance: YoloDetector? = null

        /**
         * Returns the singleton YoloDetector instance, initializing it if necessary.
         *
         * @param context Android context for asset loading.
         * @return The YoloDetector instance.
         */
        fun getYoloDetector(context: Context): YoloDetector =
            yoloDetectorInstance ?: synchronized(this) {
                yoloDetectorInstance ?: YoloDetector(context).also { yoloDetectorInstance = it }
            }
    }

    init {
        initTesseract("eng.traineddata")
        SharedData.templateSubfolderPathName = "images/"

        // Library 2.5.7 moved matchFilePath to internal filesDir/temp. UMA Auto+ keeps this debug/fixture
        // path on external app storage so /triage fixtures, stuck screenshots, and the Remote Log Viewer's
        // debug images stay adb-pullable without root; this is the same directory LogStreamServer serves.
        // Restore it here, after the superclass constructor has set the library default.
        val externalTemp = File(context.getExternalFilesDir(null), "temp")
        externalTemp.mkdirs()
        matchFilePath = externalTemp.absolutePath
    }

    private val tesseractReleased = AtomicBoolean(false)

    private inline fun <T> withEngines(fallback: T, block: () -> T): T = runOcrUnlessReleased(ocrLock, ocrCallsInFlight, tesseractReleased, fallback, block)

    /** Frees both Tesseract engines on this thread once their owner is done; OCR on this instance afterwards reads nothing. */
    fun releaseTesseract() {
        releaseEnginesOnce(ocrLock, ocrCallsInFlight, tesseractReleased, RELEASE_WAIT_MS, { tessBaseAPI to tessDigitsBaseAPI }, { it.recycle() })
    }

    /**
     * Replaces both Tesseract engines with fresh ones and frees the old ones, only while no Tesseract call is running or
     * waiting. Returns false when OCR was busy. Throws when the new engines failed; the old ones are back in place then.
     */
    fun reinitTesseractWhenIdle(): Boolean =
        reinitWhenOcrIdle(ocrLock, ocrCallsInFlight) {
            if (tesseractReleased.get()) return@reinitWhenOcrIdle
            replaceEngines(
                read = { tessBaseAPI to tessDigitsBaseAPI },
                write = { (text, digits) ->
                    tessBaseAPI = text
                    tessDigitsBaseAPI = digits
                },
                // The library's initTesseract ignores init()'s result; an engine whose native init failed reports no language.
                init = { initTesseract("eng.traineddata") },
                ready = { it.initLanguagesAsString == "eng" },
                recycle = { it.recycle() },
            )
        }

    // //////////////////////////////////////////////////////////////////////////////////////////////////
    // //////////////////////////////////////////////////////////////////////////////////////////////////

    private val textScaleFallback = TextScaleFallback()

    /**
     * The library's match, then for a [TextScaleFallback] template that missed at 1.0 the same frame at the fallback
     * scales. Only the default single-scale lookup of a 1080-wide screen; scale tests and custom scales are unchanged.
     */
    override fun match(
        sourceBitmap: Bitmap,
        templateBitmap: Bitmap,
        templateName: String,
        region: IntArray,
        useSingleScale: Boolean,
        customConfidence: Double,
        testScale: Double,
    ): Pair<Boolean, Point?> {
        val result = super.match(sourceBitmap, templateBitmap, templateName, region, useSingleScale, customConfidence, testScale)
        if (testScale != 0.0 || customScale != 1.0 || !is1080p) return result
        if (result.first) {
            textScaleFallback.matchedAtFullSize(templateName)
            return result
        }
        val hit =
            textScaleFallback.afterMiss(templateName) { scale, minConfidence ->
                val retryConfidence = minConfidence?.let { maxOf(if (customConfidence == 0.0) confidence else customConfidence, it) } ?: customConfidence
                super.match(sourceBitmap, templateBitmap, templateName, region, useSingleScale, retryConfidence, scale).takeIf { it.first }
            } ?: return result
        if (hit.firstOfRun) {
            MessageLog.i(TAG, "[LAYOUT] Text scale ${hit.scale}: \"${templateName.substringAfterLast('/')}\" matched only below full size, so this screen draws some text smaller than 1080x1920.")
        }
        if (hit.opensGate) {
            MessageLog.i(TAG, "[LAYOUT] Text draws smaller here, scaled retries on for ${TextScaleFallback.ALLOWED.size} text templates.")
        }
        return hit.value
    }

    /**
     * Measures on the current frame whether this device draws text smaller than 1080x1920, sets
     * [TextScaleFallback.textShrinks] for this run, and returns the log line. Only where [match] retries at all.
     */
    fun measureTextScale(): String {
        if (customScale != 1.0 || !is1080p) {
            TextScaleFallback.resetGate()
            return "[LAYOUT] Text scale not measured: scaled retries only run on 1080-wide screens without a manual scale."
        }
        val anchors = listOf(LabelHomeMenu.template, LabelStatTableHeaderSkillPoints.template).associateBy { it.path }
        return try {
            val frame = getSourceBitmap()
            TextScaleFallback.measureAtStart(confidence) { path -> anchors[path]?.let { textScaleScores(frame, it.path, it.region) } }
        } catch (e: InterruptedException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "measureTextScale failed", e)
            TextScaleFallback.resetGate()
            TextScaleFallback.NOT_MEASURED
        }
    }

    /** The best TM_CCOEFF_NORMED score of [templateName] in [region] at each of [TextScaleFallback.GATE_SCALES], scaled like the library's match. */
    private fun textScaleScores(
        sourceBitmap: Bitmap,
        templateName: String,
        region: IntArray,
    ): Map<Double, Double>? {
        val template = getTemplateBitmap(templateName.substringAfterLast('/'), "images/" + templateName.substringBeforeLast('/')) ?: return null
        val crop =
            if (region.contentEquals(intArrayOf(0, 0, 0, 0))) {
                sourceBitmap
            } else {
                createSafeBitmap(sourceBitmap, region[0], region[1], region[2], region[3], "text scale region")
            }
        if (crop == null) {
            template.recycle()
            return null
        }
        val sourceMat = Mat()
        try {
            Utils.bitmapToMat(crop, sourceMat)
            Imgproc.cvtColor(sourceMat, sourceMat, Imgproc.COLOR_BGR2GRAY)
            return TextScaleFallback.GATE_SCALES.associateWith { scale ->
                val scaled = if (scale == 1.0) template else template.scale((template.width * scale).toInt(), (template.height * scale).toInt())
                val templateMat = Mat()
                try {
                    Utils.bitmapToMat(scaled, templateMat)
                    Imgproc.cvtColor(templateMat, templateMat, Imgproc.COLOR_BGR2GRAY)
                    if (templateMat.cols() > sourceMat.cols() || templateMat.rows() > sourceMat.rows()) return@associateWith 0.0
                    val resultMat = Mat()
                    Imgproc.matchTemplate(sourceMat, templateMat, resultMat, Imgproc.TM_CCOEFF_NORMED)
                    Core.minMaxLoc(resultMat).maxVal.also { resultMat.release() }
                } finally {
                    templateMat.release()
                    if (scaled !== template) scaled.recycle()
                }
            }
        } finally {
            sourceMat.release()
            if (crop !== sourceBitmap) crop.recycle()
            template.recycle()
        }
    }

    /** Converts this bitmap to a new OpenCV [Mat]. */
    private fun Bitmap.toMat(): Mat {
        val mat = Mat()
        Utils.bitmapToMat(this, mat)
        return mat
    }

    /**
     * Finds all occurrences of an image using a provided source bitmap.
     *
     * Useful for parallel processing to avoid exceeding the maximum image buffer.
     *
     * @param templateName The filename of the template image.
     * @param sourceBitmap The source bitmap to search within.
     * @param region Region (x, y, width, height) of the source to match. Defaults to (0, 0, 0, 0) for full image.
     * @param customConfidence Optional confidence threshold override. Defaults to 0.0.
     * @return An array of points for all occurrences found.
     */
    fun findAllWithBitmap(templateName: String, sourceBitmap: Bitmap, region: IntArray = intArrayOf(0, 0, 0, 0), customConfidence: Double = 0.0): ArrayList<Point> {
        var templateBitmap: Bitmap? = null
        context.assets?.open("images/$templateName.png").use { inputStream ->
            templateBitmap = BitmapFactory.decodeStream(inputStream)
        }
        val localTemplate: Bitmap = templateBitmap ?: return arrayListOf()

        try {
            val matchLocations = matchAll(sourceBitmap, localTemplate, region = region, customConfidence = customConfidence)

            // Sort the match locations by ascending x and y coordinates.
            matchLocations.sortBy { it.x }
            matchLocations.sortBy { it.y }

            if (debugMode) {
                MessageLog.d(TAG, "[DEBUG] findAllWithBitmap:: Found match locations for $templateName: $matchLocations.")
            } else {
                Log.d(TAG, "[DEBUG] findAllWithBitmap:: Found match locations for $templateName: $matchLocations.")
            }

            return matchLocations
        } finally {
            // Free the decoded template bitmap. Without this, every template check leaks a
            // small native allocation; over multi-hour queued sessions this accumulates and
            // can trigger OOM / LMK kills even though the Java heap stays healthy.
            if (!localTemplate.isRecycled) {
                localTemplate.recycle()
            }
        }
    }

    /**
     * Finds a single occurrence of an image using a provided source bitmap.
     *
     * Useful for parallel processing to avoid exceeding the maximum image buffer.
     *
     * @param templateName The filename of the template image.
     * @param sourceBitmap The source bitmap to search within.
     * @param region Region (x, y, width, height) of the source to match. Defaults to (0, 0, 0, 0) for full search.
     * @param customConfidence Optional confidence threshold override. Defaults to 0.0.
     * @param suppressError Whether to suppress error logging if not found. Defaults to false.
     * @return The location of the first occurrence found, or null if missing.
     */
    fun findImageWithBitmap(templateName: String, sourceBitmap: Bitmap, region: IntArray = intArrayOf(0, 0, 0, 0), customConfidence: Double = 0.0, suppressError: Boolean = false): Point? {
        var templateBitmap: Bitmap? = null
        context.assets?.open("images/$templateName.png").use { inputStream ->
            templateBitmap = BitmapFactory.decodeStream(inputStream)
        }
        val localTemplate: Bitmap = templateBitmap ?: return null

        try {
            val matchLocation = match(sourceBitmap, localTemplate, templateName, region = region, customConfidence = customConfidence).second
            if (matchLocation == null && !suppressError) {
                if (debugMode) {
                    MessageLog.e(TAG, "[ERROR] findImageWithBitmap:: Could not find $templateName in the provided source bitmap.")
                } else {
                    Log.e(TAG, "[ERROR] findImageWithBitmap:: Could not find $templateName in the provided source bitmap.")
                }
            }
            return matchLocation
        } finally {
            // Free the decoded template bitmap. Without this, every template check leaks a
            // small native allocation; over multi-hour queued sessions this accumulates and
            // can trigger OOM / LMK kills even though the Java heap stays healthy.
            if (!localTemplate.isRecycled) {
                localTemplate.recycle()
            }
        }
    }

    /**
     * Matches an already-loaded template against a source bitmap, shrinking the template by each factor in turn until one matches.
     *
     * A template can never be found when the game renders its text smaller than the captured asset, which is what happens to text the game shrinks to fit a fixed-width slot. Each factor is applied
     * to the template bitmap up front rather than passed to `match()` as a test scale, so that `match()` still layers its own device scaling on top. Forcing a test scale would bypass that and break
     * every non-1080p device, where the baseline scale is not 1.0 to begin with.
     *
     * @param sourceBitmap The source bitmap to search within.
     * @param templateBitmap The template to look for, already decoded by the caller.
     * @param templateName The template's name, used only for match logging.
     * @param shrinkFactors The factors to shrink the template by, in the order they should be attempted. The first one that matches wins.
     * @param region Region (x, y, width, height) of the source to match. Defaults to (0, 0, 0, 0) for full search.
     * @param customConfidence Optional confidence threshold override. Defaults to 0.0.
     * @return The factor that matched and the match location, or null if none of them did.
     */
    fun matchTemplateAtScales(
        sourceBitmap: Bitmap,
        templateBitmap: Bitmap,
        templateName: String,
        shrinkFactors: List<Double>,
        region: IntArray = intArrayOf(0, 0, 0, 0),
        customConfidence: Double = 0.0,
    ): Pair<Double, Point>? {
        shrinkFactors.forEach { factor ->
            // factor == 1.0 reuses the caller's cached base template untouched; any other factor makes a fresh scaled copy. That copy must be freed once the match returns, or a full unknown-tier
            // sweep leaks one small bitmap per factor every turn over a multi-hour queue - the same native-allocation creep the template recycle in findImageWithBitmap above exists to prevent.
            val shrunkTemplate =
                if (factor == 1.0) templateBitmap else templateBitmap.scale((templateBitmap.width * factor).toInt(), (templateBitmap.height * factor).toInt())
            try {
                val location = match(sourceBitmap, shrunkTemplate, templateName, region = region, customConfidence = customConfidence).second
                if (location != null) return Pair(factor, location)
            } finally {
                if (factor != 1.0 && !shrunkTemplate.isRecycled) shrunkTemplate.recycle()
            }
        }

        return null
    }

    /**
     * Finds the best-matching candidate template within a cropped cell by argmax over correlation scores.
     *
     * Unlike the first-match-wins loop it replaces, this scores every candidate template and returns the one with the highest TM_CCOEFF_NORMED correlation, so a lower-ranked template that merely
     * clears the confidence floor can no longer shadow the true best match. The cell is normalized to the 1080p reference crop size so the reference-sized templates match at scale 1.0 on any device.
     *
     * @param sourceBitmap The cropped cell bitmap containing a single glyph.
     * @param candidates Map of candidate keys to the [ComponentInterface] whose template represents each.
     * @param referenceWidth The 1080p reference width of the crop, used to normalize the cell before matching.
     * @param referenceHeight The 1080p reference height of the crop, used to normalize the cell before matching.
     * @param minConfidence The minimum correlation the winner must reach. Defaults to the global template-match confidence.
     * @return The best-matching key, or null if no candidate template reached [minConfidence].
     */
    fun <K> findBestTemplateMatch(sourceBitmap: Bitmap, candidates: Map<K, ComponentInterface>, referenceWidth: Int, referenceHeight: Int, minConfidence: Double = confidence): K? {
        // Normalize the cell to the reference crop size so the fixed reference-sized templates match at scale 1.0 regardless of device resolution.
        val normalizedCell: Bitmap =
            if (sourceBitmap.width != referenceWidth || sourceBitmap.height != referenceHeight) sourceBitmap.scale(referenceWidth, referenceHeight) else sourceBitmap

        val sourceMat = Mat()
        Utils.bitmapToMat(normalizedCell, sourceMat)
        Imgproc.cvtColor(sourceMat, sourceMat, Imgproc.COLOR_BGR2GRAY)

        val scores = mutableMapOf<K, Double>()
        for ((key, component) in candidates) {
            val templateBitmap: Bitmap = component.template.getBitmap(this) ?: continue
            val templateMat = Mat()
            Utils.bitmapToMat(templateBitmap, templateMat)
            Imgproc.cvtColor(templateMat, templateMat, Imgproc.COLOR_BGR2GRAY)

            // Skip templates larger than the cell to avoid an invalid matchTemplate call.
            if (templateMat.cols() <= sourceMat.cols() && templateMat.rows() <= sourceMat.rows()) {
                val resultMat = Mat()
                Imgproc.matchTemplate(sourceMat, templateMat, resultMat, Imgproc.TM_CCOEFF_NORMED)
                scores[key] = Core.minMaxLoc(resultMat).maxVal
                resultMat.release()
            }
            templateMat.release()
        }
        sourceMat.release()

        return argMaxAboveFloor(scores, minConfidence)
    }

    // //////////////////////////////////////////////////////////////////////////////////////////////////
    // //////////////////////////////////////////////////////////////////////////////////////////////////
    // Training Event Helper Functions

    /**
     * Performs OCR detection on the training event title.
     *
     * @param increment Optional threshold adjustment value. Defaults to 0.0.
     * @return The detected event title, or an empty string if detection fails.
     */
    fun findEventTitle(increment: Double = 0.0): String {
        val sourceBitmap: Bitmap = getSourceBitmap()

        // Acquire the location of the energy text image.
        val matchLocation: Point? = LabelEnergy.findImageWithBitmap(this, sourceBitmap = sourceBitmap)
        if (matchLocation == null) {
            MessageLog.w(TAG, "[WARN] findEventTitle:: Could not proceed with OCR text detection due to not being able to find the energy template on the source image.")
            return ""
        }

        // Use the match location acquired from finding the energy text image and acquire the (x, y) coordinates of the event title container right below the location of the energy text image.
        val newX: Int = max(0, matchLocation.x.toInt() - relWidth(125))
        val newY: Int = max(0, matchLocation.y.toInt() + relHeight(116))
        var croppedBitmap: Bitmap? = createSafeBitmap(sourceBitmap, newX, newY, relWidth(645), relHeight(65), "findEventTitle crop")
        if (croppedBitmap == null) {
            MessageLog.e(TAG, "[ERROR] findEventTitle:: Failed to create cropped bitmap for text detection")
            return ""
        }

        val tempImage = Mat()
        Utils.bitmapToMat(croppedBitmap, tempImage)
        if (debugMode) Imgcodecs.imwrite("$matchFilePath/debugEventTitleText.png", tempImage)

        // Now see if it is necessary to shift the cropped region over by 70 pixels or not to account for certain events.
        croppedBitmap =
            if (IconEventTitleSpacer.check(this, sourceBitmap = croppedBitmap, region = intArrayOf(0, 0, 0, 0))) {
                Log.d(TAG, "[DEBUG] findEventTitle:: Shifting the region over by 70 pixels!")
                createSafeBitmap(sourceBitmap, relX(newX.toDouble(), 70), newY, 645 - 70, 65, "findEventTitle shifted crop") ?: croppedBitmap
            } else {
                Log.d(TAG, "[DEBUG] findEventTitle:: Do not need to shift.")
                croppedBitmap
            }

        // Make the cropped screenshot grayscale.
        val cvImage = Mat()
        Utils.bitmapToMat(croppedBitmap, cvImage)
        Imgproc.cvtColor(cvImage, cvImage, Imgproc.COLOR_BGR2GRAY)

        // Save the cropped image before converting it to black and white in order to troubleshoot issues related to differing device sizes and cropping.
        if (debugMode) Imgcodecs.imwrite("$matchFilePath/debugEventTitleText_afterCrop.png", cvImage)

        // Thresh the grayscale cropped image to make it black and white.
        val bwImage = Mat()
        Imgproc.threshold(cvImage, bwImage, threshold.toDouble() + increment, 255.0, Imgproc.THRESH_BINARY)
        if (debugMode) Imgcodecs.imwrite("$matchFilePath/debugEventTitleText_afterThreshold.png", bwImage)

        // Convert the Mat directly to Bitmap and then pass it to the text reader.
        val resultBitmap = createBitmap(bwImage.cols(), bwImage.rows())
        Utils.matToBitmap(bwImage, resultBitmap)
        var result = ""
        withEngines(Unit) {
            tessBaseAPI.setImage(resultBitmap)
            try {
                // Finally, detect text on the cropped region.
                result = tessBaseAPI.utF8Text
                MessageLog.i(TAG, "[INFO] Detected event title text with Tesseract: $result")
            } catch (e: Exception) {
                MessageLog.e(TAG, "[ERROR] Cannot perform OCR: ${e.stackTraceToString()}")
            }
            tessBaseAPI.clear()
        }
        tempImage.release()
        cvImage.release()
        bwImage.release()

        return result
    }

    // //////////////////////////////////////////////////////////////////////////////////////////////////
    // //////////////////////////////////////////////////////////////////////////////////////////////////
    // Training Helper Functions

    /**
     * Finds the failure percentage chance for the currently selected training.
     *
     * @param sourceBitmap Optional source bitmap to use. Defaults to null.
     * @param trainingSelectionLocation Optional point location of the training selection icon. Defaults to null.
     * @param tries The number of retry attempts to make. Defaults to 1.
     * @param region Where a self-captured frame is searched for the bubble's label; null searches the template's own region.
     * @return Integer representing the failure percentage, or -1 if detection fails.
     */
    fun findTrainingFailureChance(sourceBitmap: Bitmap? = null, trainingSelectionLocation: Point? = null, tries: Int = 1, region: IntArray? = null): Int {
        // The frame the last attempt read, so a miss saves what the OCR saw rather than a later capture.
        var readBitmap: Bitmap? = sourceBitmap
        fun detectTrainingFailureChance(sourceBitmap: Bitmap? = null, trainingSelectionLocation: Point? = null): Int {
            // Crop the source screenshot to hold the success percentage only.
            // Delay for failure bubble tween.
            game.waitForLoading()

            val (trainingSelectionLocation, sourceBitmap) =
                if (sourceBitmap == null && trainingSelectionLocation == null) {
                    LabelTrainingFailureChance.find(this, region = region)
                } else {
                    Pair(trainingSelectionLocation, sourceBitmap)
                }
            readBitmap = sourceBitmap

            if (trainingSelectionLocation == null) {
                // Distinguish this "bubble not located" miss (template/region) from the OCR-garbage
                // miss logged below, so a failure can be root-caused.
                Log.w(TAG, "[WARN] findTrainingFailureChance:: LabelTrainingFailureChance not found - the failure-% bubble could not be located on this screen.")
                return -1
            }

            // Determine crop region and small adjustments for improved OCR rates.
            val (offsetX, offsetY, width, height) = listOf(-50, 10, relWidth(100), relHeight(55))

            // Perform OCR with 2x scaling and no thresholding.
            val detectedText =
                performOCROnRegion(
                    sourceBitmap!!,
                    relX(trainingSelectionLocation.x, offsetX),
                    relY(trainingSelectionLocation.y, offsetY),
                    width,
                    height,
                    useThreshold = false,
                    useGrayscale = true,
                    scale = 2.0,
                    ocrEngine = "mlkit",
                    debugName = "TrainingFailureChance",
                )

            // A read with no "%" is never trusted: the retry loop takes a fresh frame, and a per-tile miss leaves that facility out.
            val value = parseFailureChance(detectedText, requirePercent = true)
            val oneLine = detectedText.replace("\n", " ")
            if ('%' !in detectedText) {
                val unsigned = parseFailureChance(detectedText, requirePercent = false) ?: "nothing"
                MessageLog.i(TAG, "[TRAINING] Failure chance read \"$oneLine\" has no % sign. Rejected it (without the sign it reads as $unsigned).")
            } else if (value == null) {
                MessageLog.w(TAG, "[WARN] findTrainingFailureChance:: No failure chance of 0 to 100% in \"$oneLine\"; treating it as an invalid read.")
            }
            return value ?: INVALID_FAILURE_CHANCE
        }

        val tries: Int = maxOf(1, tries)
        val result: Int =
            runFailureChanceReads(
                tries = tries,
                // We only use the passed parameters on the first iteration since if
                // we have to retry, then we want a new source bitmap.
                attempt = { i ->
                    if (i == 1) {
                        detectTrainingFailureChance(sourceBitmap, trainingSelectionLocation)
                    } else {
                        detectTrainingFailureChance()
                    }
                },
                onInvalid = { i ->
                    MessageLog.w(TAG, "[WARN] findTrainingFailureChance:: Failed to detect training failure chance (attempt $i of $tries)")
                },
                pace = { game.wait(FAILURE_CHANCE_RETRY_PACE) },
            )

        if (result == -1 && debugMode) {
            // Debug Mode only: a full frame per miss. The frame saved is the one the OCR read, so a miss
            // (Trackblazer overlays / shifted bubble / OCR garbage) can be root-caused from it. Best-effort and non-fatal.
            try {
                val missName = "training_failurechance_miss_${System.currentTimeMillis()}"
                saveBitmap(bitmap = readBitmap, filename = missName, fullRes = true)
                MessageLog.w(TAG, "[WARN] findTrainingFailureChance:: All $tries detection attempt(s) failed; saved the frame read as $missName.png for diagnosis.")
            } catch (_: Exception) {
            }
        } else if (result == -1) {
            MessageLog.w(TAG, "[WARN] findTrainingFailureChance:: All $tries detection attempt(s) failed.")
        }

        if (debugMode) {
            MessageLog.i(TAG, "[INFO] Failure chance of '$result'% at $trainingSelectionLocation")
        } else {
            Log.i(TAG, "[INFO] Failure chance of '$result'% at $trainingSelectionLocation")
        }
        return result
    }

    /**
     * Analyzes relationship bars for the currently selected training.
     *
     * @param sourceBitmap Optional source bitmap to use. Defaults to null.
     * @param statName The stat name associated with the selected training.
     * @param scenario The current game scenario for specialized trainer detection.
     * @return A list of BarFillResult objects for each detected relationship bar.
     */
    fun analyzeRelationshipBars(sourceBitmap: Bitmap? = null, statName: StatName, scenario: String? = null): ArrayList<BarFillResult> {
        // Take a single screenshot first to avoid buffer overflow.
        val sourceBitmap = sourceBitmap ?: getSourceBitmap()

        val latch = CountDownLatch(6)

        val statBlockComponentMap: Map<String, ComponentInterface> =
            mapOf(
                StatName.SPEED.name to IconStatBlockSpeed,
                StatName.STAMINA.name to IconStatBlockStamina,
                StatName.POWER.name to IconStatBlockPower,
                StatName.GUTS.name to IconStatBlockGuts,
                StatName.WIT.name to IconStatBlockWit,
                "trainer" to IconStatBlockTrainer,
                "group" to IconStatBlockGroup,
            )

        val statSupportComponentMap: Map<String, ComponentInterface> =
            mapOf(
                "stat_support_etsuko_otonashi" to IconStatSupportEtsukoOtonashi,
                "stat_support_riko_kashimoto" to IconStatSupportRikoKashimoto,
                "stat_support_yayoi_akikawa" to IconStatSupportYayoiAkikawa,
            )

        var allStatBlocks: MutableList<StatBlock> = mutableListOf()
        val blockMap = ConcurrentHashMap<String, ArrayList<Point>>()
        val threads = mutableListOf<Thread>()

        for ((name, component) in statBlockComponentMap) {
            val thread =
                Thread {
                    try {
                        blockMap[name] = component.findAll(this, sourceBitmap = sourceBitmap, region = Region.topRightThird)
                    } catch (_: InterruptedException) {
                    } finally {
                        latch.countDown()
                    }
                }.apply { isDaemon = true }
            threads.add(thread)
            thread.start()
        }

        // Wait for all threads to complete.
        try {
            latch.await(10, TimeUnit.SECONDS)
        } catch (_: InterruptedException) {
            MessageLog.e(TAG, "[ERROR] analyzeRelationshipBars:: Parallel findAll operations timed out.")
        }

        threads.forEach { it.join() }

        // Combine all results.
        for ((blockName, blocks) in blockMap) {
            blocks.forEach { block ->
                allStatBlocks.add(StatBlock(blockName, block))
            }
        }

        // Check for scenario-specific trainer supports that do NOT show up with stat_trainer_block.
        // At most one trainer support can appear per training option.
        val foundTrainerBlock = blockMap["trainer"]?.isNotEmpty() == true
        if (scenario != null) {
            // Define scenario-specific trainer support assets.
            val trainerSupportAssets: List<Triple<String, String, Boolean>> =
                when (scenario) {
                    "URA Finale" -> {
                        listOf(
                            Triple("stat_support_etsuko_otonashi", "Etsuko Otonashi", false),
                            Triple("stat_support_yayoi_akikawa", "Yayoi Akikawa", false),
                        )
                    }

                    "Unity Cup" -> {
                        listOf(
                            Triple("stat_support_etsuko_otonashi", "Etsuko Otonashi", false),
                            // Riko Kashimoto can also show up as a support card support with stat_trainer_block.
                            Triple("stat_support_riko_kashimoto", "Riko Kashimoto", true),
                        )
                    }

                    "Trackblazer" -> {
                        listOf(
                            Triple("stat_support_etsuko_otonashi", "Etsuko Otonashi", false),
                            Triple("stat_support_yayoi_akikawa", "Yayoi Akikawa", false),
                        )
                    }

                    else -> {
                        emptyList()
                    }
                }

            // Filter out trainers that also show with stat_trainer_block if one was already found.
            val trainersToSearch =
                if (foundTrainerBlock) {
                    trainerSupportAssets.filter { !it.third }
                } else {
                    trainerSupportAssets
                }

            // Search for trainer supports. At most one can appear at a time for any one training option.
            for ((assetName, trainerName, _) in trainersToSearch) {
                // We need to hardcode these values so if we fail to fetch the value then that is a programmer error.
                val component: ComponentInterface = statSupportComponentMap[assetName]!!
                val trainerLocation = component.findImageWithBitmap(this, sourceBitmap = sourceBitmap, region = Region.topRightThird)
                if (trainerLocation != null) {
                    // Store the actual center location. The processing loop will use a different offset for trainer_support.
                    allStatBlocks.add(StatBlock("trainer_support", trainerLocation, trainerName))

                    // Only one trainer support can appear per training option.
                    break
                }
            }
        }

        // Filter out duplicates based on exact coordinate matches.
        allStatBlocks =
            allStatBlocks.distinctBy {
                "${it.point.x},${it.point.y}"
            }.toMutableList()

        // Sort the combined stat blocks by ascending y-coordinate.
        allStatBlocks.sortBy { it.point.y }

        // Define HSV color ranges.
        val blueLower = Scalar(10.0, 150.0, 150.0)
        val blueUpper = Scalar(25.0, 255.0, 255.0)
        val greenLower = Scalar(40.0, 150.0, 150.0)
        val greenUpper = Scalar(80.0, 255.0, 255.0)
        val orangeLower = Scalar(100.0, 150.0, 150.0)
        val orangeUpper = Scalar(130.0, 255.0, 255.0)

        val results = arrayListOf<BarFillResult>()

        for ((index, statBlock) in allStatBlocks.withIndex()) {
            if (debugMode) MessageLog.d(TAG, "[DEBUG] analyzeRelationshipBars:: Processing stat block #${index + 1} (${statBlock.name}) at position: (${statBlock.point.x}, ${statBlock.point.y})")

            // Use different offsets based on block type.
            // Stat blocks: relationship bar is at offset (-9, 107) from detected location.
            // Trainer supports: relationship bar is at offset (-50, 55) from icon center.
            val (offsetX, offsetY) =
                if (statBlock.name == "trainer_support") {
                    Pair(-50, 55)
                } else {
                    Pair(-9, 107)
                }

            val croppedBitmap = createSafeBitmap(sourceBitmap, relX(statBlock.point.x, offsetX), relY(statBlock.point.y, offsetY), 111, 13, "analyzeRelationshipBars stat block ${index + 1}")
            if (croppedBitmap == null) {
                MessageLog.e(TAG, "[ERROR] analyzeRelationshipBars:: Failed to create cropped bitmap for stat block #${index + 1}.")
                continue
            }

            if (LabelStatMaxed.check(this, sourceBitmap = croppedBitmap)) {
                // Skip if the relationship bar is already maxed.
                if (debugMode) {
                    MessageLog.d(TAG, "[DEBUG] analyzeRelationshipBars:: Relationship bar #${index + 1} is full.")
                }
                results.add(BarFillResult(statName, 100.0, 5, "orange", statBlock))
                continue
            }

            val barMat = Mat()
            Utils.bitmapToMat(croppedBitmap, barMat)

            // Convert to RGB and then to HSV for better color detection.
            val rgbMat = Mat()
            Imgproc.cvtColor(barMat, rgbMat, Imgproc.COLOR_BGR2RGB)
            if (debugMode) Imgcodecs.imwrite("$matchFilePath/debug_relationshipBar${index + 1}AfterRGB.png", rgbMat)
            val hsvMat = Mat()
            Imgproc.cvtColor(rgbMat, hsvMat, Imgproc.COLOR_RGB2HSV)

            val blueMask = Mat()
            val greenMask = Mat()
            val orangeMask = Mat()

            // Count the pixels for each color.
            Core.inRange(hsvMat, blueLower, blueUpper, blueMask)
            Core.inRange(hsvMat, greenLower, greenUpper, greenMask)
            Core.inRange(hsvMat, orangeLower, orangeUpper, orangeMask)
            val bluePixels = Core.countNonZero(blueMask)
            val greenPixels = Core.countNonZero(greenMask)
            val orangePixels = Core.countNonZero(orangeMask)

            // Sum the colored pixels.
            val totalColoredPixels = bluePixels + greenPixels + orangePixels
            val totalPixels = barMat.rows() * barMat.cols()

            // Estimate the fill percentage based on the total colored pixels.
            val fillPercent =
                if (totalPixels > 0) {
                    (totalColoredPixels.toDouble() / totalPixels.toDouble()) * 100.0
                } else {
                    0.0
                }

            // Estimate the filled segments (each segment is about 20% of the whole bar).
            val filledSegments = (fillPercent / 20).coerceAtMost(5.0).toInt()

            // Determine dominant color, but normalize to "none" if fill is essentially 0%.
            val dominantColor =
                if (fillPercent < 1.0) {
                    "none"
                } else {
                    when {
                        orangePixels > greenPixels && orangePixels > bluePixels -> "orange"
                        greenPixels > bluePixels -> "green"
                        bluePixels > 0 -> "blue"
                        else -> "unknown"
                    }
                }

            blueMask.release()
            greenMask.release()
            orangeMask.release()
            hsvMat.release()
            rgbMat.release()
            barMat.release()

            if (debugMode) {
                MessageLog.d(
                    TAG,
                    "[DEBUG] analyzeRelationshipBars:: Relationship bar #${index + 1} is ${
                        decimalFormat.format(
                            fillPercent,
                        )
                    }% filled with $filledSegments filled segments and the dominant color is $dominantColor",
                )
            }
            results.add(BarFillResult(statName, fillPercent, filledSegments, dominantColor, statBlock))
        }

        return results
    }

    /**
     * Detects a rainbow glow ring in the annulus just outside a circular anchor (a support face circle). The glow sweeps bright pastel green, cyan, and pink around the circle, so the
     * annulus is masked, converted to HSV, and each pastel hue band's pixel fraction is measured; [RainbowRingResult.isRainbow] then applies the all-three-hues-plus-dominance rule.
     *
     * @param sourceBitmap The full-screen source bitmap.
     * @param centerX The anchor circle's center x in full-screen pixels.
     * @param centerY The anchor circle's center y in full-screen pixels.
     * @param radius The anchor circle's radius in pixels.
     * @return A [RainbowRingResult] with the per-hue fractions and the ring verdict. All-zero when the crop could not be taken.
     */
    fun detectRainbowRing(sourceBitmap: Bitmap, centerX: Int, centerY: Int, radius: Int): RainbowRingResult {
        // Rainbow glow calibration. The glow sweeps bright pastel green, cyan, and pink, so require a minimum saturation/value and match each hue band in the annulus. Hue bands are true
        // OpenCV HSV (0-179) from the RGBA->RGB->HSV path below (NOT the BGR->RGB->HSV path the relationship-bar code uses, which swaps red and blue and is not what these bands expect).
        val annulusInnerPad = 1
        val annulusOuterPad = 22
        val minSaturation = 50.0
        val minValue = 165.0
        val greenHueLow = 45.0
        val greenHueHigh = 82.0
        val cyanHueLow = 84.0
        val cyanHueHigh = 104.0
        val pinkHueLow = 148.0
        val pinkHueHigh = 173.0

        val outerRadius = radius + annulusOuterPad
        val side = outerRadius * 2
        val cropped =
            createSafeBitmap(sourceBitmap, centerX - outerRadius, centerY - outerRadius, side, side, "detectRainbowRing") ?: return RainbowRingResult(0, 0.0, 0.0, 0.0, 0.0)

        val rgbaMat = cropped.toMat()
        val rgbMat = Mat()
        Imgproc.cvtColor(rgbaMat, rgbMat, Imgproc.COLOR_RGBA2RGB)
        val hsvMat = Mat()
        Imgproc.cvtColor(rgbMat, hsvMat, Imgproc.COLOR_RGB2HSV)

        // Build the glow annulus mask (outer filled circle minus inner filled circle), centered in the crop.
        val cropCenter = Point(outerRadius.toDouble(), outerRadius.toDouble())
        val annulusMask = Mat.zeros(hsvMat.size(), CvType.CV_8UC1)
        Imgproc.circle(annulusMask, cropCenter, outerRadius, Scalar(255.0), -1)
        Imgproc.circle(annulusMask, cropCenter, radius + annulusInnerPad, Scalar(0.0), -1)
        val annulusTotal = Core.countNonZero(annulusMask)
        if (annulusTotal <= 0) {
            listOf(rgbaMat, rgbMat, hsvMat, annulusMask).forEach { it.release() }
            return RainbowRingResult(0, 0.0, 0.0, 0.0, 0.0)
        }

        // Bright and saturated pixels only (the glow is luminous), intersected with the annulus. This fraction feeds only the debug log and an unused result field, so compute it only in
        // debug mode - it is an extra inRange + bitwise_and + countNonZero per circle on the per-turn hot path otherwise.
        val brightChromaticFraction =
            if (debugMode) {
                val brightMask = Mat()
                Core.inRange(hsvMat, Scalar(0.0, minSaturation, minValue), Scalar(179.0, 255.0, 255.0), brightMask)
                Core.bitwise_and(brightMask, annulusMask, brightMask)
                val fraction = Core.countNonZero(brightMask).toDouble() / annulusTotal
                brightMask.release()
                fraction
            } else {
                0.0
            }

        // Fraction of annulus pixels in each rainbow hue band (bright and saturated).
        fun hueFraction(low: Double, high: Double): Double {
            val hueMask = Mat()
            Core.inRange(hsvMat, Scalar(low, minSaturation, minValue), Scalar(high, 255.0, 255.0), hueMask)
            Core.bitwise_and(hueMask, annulusMask, hueMask)
            val fraction = Core.countNonZero(hueMask).toDouble() / annulusTotal
            hueMask.release()
            return fraction
        }
        val greenFraction = hueFraction(greenHueLow, greenHueHigh)
        val cyanFraction = hueFraction(cyanHueLow, cyanHueHigh)
        val pinkFraction = hueFraction(pinkHueLow, pinkHueHigh)

        listOf(rgbaMat, rgbMat, hsvMat, annulusMask).forEach { it.release() }

        val huesPresent = rainbowHuesPresent(greenFraction, cyanFraction, pinkFraction)
        val result = RainbowRingResult(huesPresent, greenFraction, cyanFraction, pinkFraction, brightChromaticFraction)
        if (debugMode) {
            MessageLog.d(
                TAG,
                "[DEBUG] detectRainbowRing:: center=($centerX,$centerY) r=$radius green=${decimalFormat.format(
                    greenFraction,
                )} cyan=${decimalFormat.format(
                    cyanFraction,
                )} pink=${decimalFormat.format(pinkFraction)} bright=${decimalFormat.format(brightChromaticFraction)} huesPresent=$huesPresent isRainbow=${result.isRainbow}",
            )
        }
        return result
    }

    /**
     * Locates the support face circles in the top-right of the training screen using HoughCircles. The support cards' portrait circles are the anchors the rainbow-ring detector
     * scans, so only the top-right third of the screen (down to [RAINBOW_SUPPORT_REGION_HEIGHT_FRACTION] of its height) is searched.
     *
     * @param sourceBitmap The full-screen source bitmap.
     * @return A list of (centerX, centerY, radius) in full-screen pixels for each detected circle.
     */
    private fun findSupportFaceCircles(sourceBitmap: Bitmap): List<IntArray> {
        val regionX = displayWidth - displayWidth / 3
        val regionHeight = (displayHeight * RAINBOW_SUPPORT_REGION_HEIGHT_FRACTION).toInt()
        val roi = createSafeBitmap(sourceBitmap, regionX, 0, displayWidth / 3, regionHeight, "findSupportFaceCircles") ?: return emptyList()

        val rgbaMat = roi.toMat()
        val grayMat = Mat()
        Imgproc.cvtColor(rgbaMat, grayMat, Imgproc.COLOR_RGBA2GRAY)
        Imgproc.medianBlur(grayMat, grayMat, 5)

        // HoughCircles tuning for the support face circles. Radii and spacing are for the 1080-wide baseline and scaled by the actual display width.
        val houghDp = 1.2
        val minDist = 70.0
        val houghParam1 = 90.0
        val houghParam2 = 42.0
        val minRadius = 44
        val maxRadius = 72

        val scale = displayWidth.toDouble() / 1080.0
        val circles = Mat()
        Imgproc.HoughCircles(
            grayMat,
            circles,
            Imgproc.HOUGH_GRADIENT,
            houghDp,
            minDist * scale,
            houghParam1,
            houghParam2,
            (minRadius * scale).toInt(),
            (maxRadius * scale).toInt(),
        )

        val result = mutableListOf<IntArray>()
        for (i in 0 until circles.cols()) {
            val circle = circles.get(0, i) ?: continue
            result.add(intArrayOf((circle[0] + regionX).toInt(), circle[1].toInt(), circle[2].toInt()))
        }
        listOf(rgbaMat, grayMat, circles).forEach { it.release() }
        return result
    }

    /**
     * Counts the rainbow trainings on the current training screen. A support face circle with a rainbow glow ring means that support's friendship training is available on the
     * currently selected training, which is what the training scorer's numRainbow measures.
     *
     * @param sourceBitmap Optional source bitmap to use. Defaults to null.
     * @return The number of support face circles showing a rainbow glow ring.
     */
    fun countRainbowTrainings(sourceBitmap: Bitmap? = null): Int {
        val bitmap = sourceBitmap ?: getSourceBitmap()
        return findSupportFaceCircles(bitmap).count { circle -> detectRainbowRing(bitmap, circle[0], circle[1], circle[2]).isRainbow }
    }

    /**
     * Debug helper that runs the rainbow-ring detector on every support face circle on the current screen, logs the per-circle hue metrics, and saves an annotated crop of the
     * support region plus a text dump of the metrics. Not used in the bot loop.
     *
     * @param sourceBitmap Optional source bitmap to use. Defaults to null.
     * @return A human-readable summary of the detection metrics.
     */
    fun debugRainbowDetection(sourceBitmap: Bitmap? = null): String {
        val bitmap = sourceBitmap ?: getSourceBitmap()
        val regionX = displayWidth - displayWidth / 3
        val annotated =
            createSafeBitmap(bitmap, regionX, 0, displayWidth / 3, (displayHeight * RAINBOW_SUPPORT_REGION_HEIGHT_FRACTION).toInt(), "debugRainbowDetection annotate")?.toMat()

        val sb = StringBuilder("\n========== Rainbow Detection Debug ==========\n")
        var rainbowCount = 0
        for (circle in findSupportFaceCircles(bitmap)) {
            val (centerX, centerY, radius) = Triple(circle[0], circle[1], circle[2])
            val ring = detectRainbowRing(bitmap, centerX, centerY, radius)
            if (ring.isRainbow) rainbowCount++
            sb.appendLine(
                "circle=($centerX,$centerY r$radius) green=${decimalFormat.format(
                    ring.greenFraction,
                )} cyan=${decimalFormat.format(ring.cyanFraction)} pink=${decimalFormat.format(ring.pinkFraction)} huesPresent=${ring.huesPresent} -> rainbow=${ring.isRainbow}",
            )
            if (annotated != null) {
                val color = if (ring.isRainbow) Scalar(0.0, 255.0, 0.0) else Scalar(0.0, 0.0, 255.0)
                val drawCenter = Point((centerX - regionX).toDouble(), centerY.toDouble())
                Imgproc.circle(annotated, drawCenter, radius, color, 3)
                Imgproc.putText(annotated, "${ring.huesPresent}", Point(drawCenter.x - 10, drawCenter.y + 8), Imgproc.FONT_HERSHEY_SIMPLEX, 1.0, color, 3)
            }
        }
        sb.appendLine("Derived numRainbow (support circles with a ring): $rainbowCount")
        if (annotated != null) {
            Imgcodecs.imwrite("$matchFilePath/debugRainbowDetection.png", annotated)
            annotated.release()
        }
        // Also persist the metrics as text so threshold tuning can be done off a saved run.
        try {
            File("$matchFilePath/debugRainbowDetection.txt").writeText(sb.toString())
        } catch (e: Exception) {
            MessageLog.e(TAG, "[ERROR] debugRainbowDetection:: Failed to write metrics text: ${e.message}")
        }
        MessageLog.i(TAG, sb.toString())
        return sb.toString()
    }

    /**
     * Analyzes Spirit Explosion gauges for the Unity Cup scenario.
     *
     * @param sourceBitmap Optional source bitmap to use. Defaults to null.
     * @return A [SpiritGaugeResult] containing fill status and readiness, or null if no gauges found.
     */
    fun analyzeSpiritExplosionGauges(sourceBitmap: Bitmap? = null): SpiritGaugeResult? {
        // Take a single screenshot first to avoid buffer overflow.
        var currentBitmap = sourceBitmap ?: getSourceBitmap()

        // Find all Spirit Training icons (there may be multiple for the currently selected training).
        var spiritTrainingIcons: ArrayList<Point> = IconUnityCupSpiritTraining.findAll(this, sourceBitmap = currentBitmap, confidence = 0.9)

        // If no gauges detected, try one more time after a short delay just in case the icon was bouncing.
        if (spiritTrainingIcons.isEmpty()) {
            try {
                Thread.sleep(150)
            } catch (e: InterruptedException) {
                Thread.currentThread().interrupt()
                return null
            }

            // Take a new screenshot for the retry.
            currentBitmap = getSourceBitmap()

            spiritTrainingIcons = IconUnityCupSpiritTraining.findAll(this, sourceBitmap = currentBitmap, confidence = 0.9)
            if (spiritTrainingIcons.isEmpty()) {
                return null
            }
        }

        // Find all Spirit Explosion icons to determine burst readiness.
        val spiritExplosionIcons: ArrayList<Point> = IconUnityCupSpiritExplosion.findAll(this, sourceBitmap = currentBitmap, confidence = 0.9)

        // Analyze all gauges for all spirit training icons to count how many can be filled.
        var numGaugesCanFill = 0
        for ((index, iconLocation) in spiritTrainingIcons.withIndex()) {
            // Gauge is located to the left of the icon. Analyze the gauge region.
            // The gauge is gray inside (same gray as relationship bars), no dividers.
            // We need to calculate the percentage fill: gray pixels vs other colors (white, blue, etc.).
            val gaugeStartX = relX(iconLocation.x, -175)
            val gaugeStartY = relY(iconLocation.y, 85)
            val gaugeWidth = relWidth(30)
            val gaugeHeight = relHeight(40)
            Log.d(
                TAG,
                "[DEBUG] analyzeSpiritExplosionGauges:: Spirit Training icon location: (${iconLocation.x}, ${iconLocation.y}), gauge starting at ($gaugeStartX, $gaugeStartY), width: $gaugeWidth, height: $gaugeHeight",
            )

            val gaugeBitmap = createSafeBitmap(currentBitmap, gaugeStartX, gaugeStartY, gaugeWidth, gaugeHeight, "analyzeSpiritExplosionGauges") ?: continue

            val gaugeMat = Mat()
            Utils.bitmapToMat(gaugeBitmap, gaugeMat)
            if (debugMode) Imgcodecs.imwrite("$matchFilePath/debug_spiritExplosionGauge${index + 1}.png", gaugeMat)

            // Convert to RGB and then to HSV for better color detection.
            val rgbMat = Mat()
            Imgproc.cvtColor(gaugeMat, rgbMat, Imgproc.COLOR_BGR2RGB)
            val hsvMat = Mat()
            Imgproc.cvtColor(rgbMat, hsvMat, Imgproc.COLOR_RGB2HSV)

            // Define gray color range (same as relationship bars gray).
            // Gray typically has low saturation and medium value.
            val grayLower = Scalar(0.0, 0.0, 50.0)
            val grayUpper = Scalar(180.0, 50.0, 200.0)

            val grayMask = Mat()
            Core.inRange(hsvMat, grayLower, grayUpper, grayMask)
            val grayPixels = Core.countNonZero(grayMask)

            val totalPixels = gaugeMat.rows() * gaugeMat.cols()
            // Gray pixels represent the unfilled portion, so filled pixels = total - gray.
            val filledPixels = totalPixels - grayPixels
            val fillPercent =
                if (totalPixels > 0) {
                    (filledPixels.toDouble() / totalPixels.toDouble()) * 100.0
                } else {
                    0.0
                }

            // Round to nearest threshold: 0%, 25%, 50%, 75%, 100%.
            val roundedFillPercent =
                when {
                    fillPercent < 12.5 -> 0.0
                    fillPercent < 37.5 -> 25.0
                    fillPercent < 62.5 -> 50.0
                    fillPercent < 87.5 -> 75.0
                    else -> 100.0
                }

            // Count gauges that can be filled.
            if (roundedFillPercent < 100.0) {
                numGaugesCanFill++
            }

            Log.d(TAG, "[DEBUG] analyzeSpiritExplosionGauges:: Spirit Explosion Gauge at (${iconLocation.x}, ${iconLocation.y}): ${decimalFormat.format(roundedFillPercent)}% filled")

            grayMask.release()
            hsvMat.release()
            rgbMat.release()
            gaugeMat.release()
        }

        return SpiritGaugeResult(numGaugesCanFill, spiritExplosionIcons.size)
    }

    /**
     * Reads a single stat value from the Main screen or Aptitude dialog.
     *
     * @param statName The name of the stat to read.
     * @param sourceBitmap Optional source bitmap to use. Defaults to null.
     * @param skillPointsLocation Optional point location of the skill points icon. Defaults to null.
     * @param isAptitudeDialog Whether reading from the Aptitude dialog instead of the Main screen.
     * @param lastVerified The last verified value of this stat in THIS career, or <= 0 when none
     *   exists yet. Used only to reject implausible drops (see [StatReadPlausibility]); the caller
     *   owns the value, so it resets with the career's [Trainee].
     * @param floorRejections Receives the read if the floor rejected it, keyed by stat.
     * @return The integer value of the stat, or -1 if detection fails.
     */
    fun determineSingleStatValue(
        statName: StatName,
        sourceBitmap: Bitmap? = null,
        skillPointsLocation: Point? = null,
        isAptitudeDialog: Boolean = false,
        lastVerified: Int = -1,
        floorRejections: MutableMap<StatName, Int>? = null,
    ): Int {
        val (finalLocation, finalSourceBitmap) =
            if (sourceBitmap == null && skillPointsLocation == null) {
                if (isAptitudeDialog) {
                    LabelStatTrackSurface.find(this)
                } else {
                    LabelStatTableHeaderSkillPoints.find(this)
                }
            } else {
                Pair(skillPointsLocation, sourceBitmap)
            }

        if (finalLocation == null || finalSourceBitmap == null) {
            MessageLog.e(TAG, "[ERROR] determineSingleStatValue:: Could not start the process of detecting stat value for $statName.")
            return -1
        }

        // Each stat is evenly spaced at 170 pixel intervals starting at offset -862 for the main screen.
        // For the aptitude dialog, each stat is spaced at 200 pixel intervals starting at offset 10 from LabelStatTrackSurface top-left.
        val index = statName.ordinal
        val offsetX: Int
        val offsetY: Int
        val width: Int
        val height: Int

        if (isAptitudeDialog) {
            // Get the template bitmap to find its top-left corner from the center point.
            val templateBitmap = LabelStatTrackSurface.template.getBitmap(this)
            if (templateBitmap == null) {
                MessageLog.e(TAG, "[ERROR] determineSingleStatValue:: Could not get template bitmap for LabelStatTrackSurface.")
                return -1
            }

            val halfW = templateBitmap.width / 2
            val halfH = templateBitmap.height / 2

            offsetX = -halfW + 10 + (index * 200)
            offsetY = -halfH - 110
            width = 105
            height = 40
        } else {
            offsetX = -860 + (index * 170)
            offsetY = 20
            width = if (statName == StatName.WIT) witMainScreenCropWidth else 100
            height = 50
        }

        // Perform OCR with no thresholding (stats are on solid background).
        val text =
            performOCROnRegion(
                finalSourceBitmap,
                relX(finalLocation.x, offsetX),
                relY(finalLocation.y, offsetY),
                relWidth(width),
                relHeight(height),
                useThreshold = false,
                useGrayscale = true,
                scale = 2.0,
                ocrEngine = "tesseract_digits",
                debugName = "${statName}StatValue",
            )

        // Parse the text.
        Log.d(TAG, "[DEBUG] determineSingleStatValue:: Detected number of stats for $statName from Tesseract before formatting: $text")
        if (text.lowercase().contains("max") || text.lowercase().contains("ax")) {
            // MAX means at-cap - but clamp to the LARGER of the caps plus the blue-spark headroom:
            // inherited sparks raise the personal cap above the base scenario cap, so a maxed
            // spark-raised stat can legitimately read past it. With no digits alongside the MAX,
            // the base cap is recorded as the best available approximation (the true personal cap
            // is unknowable when parents are borrowed).
            val maxedCap = maxOf(com.steve1316.uma_android_automation.bot.Training.getScenarioStatCap(game.scenario, statName), manualStatCap)
            Log.d(TAG, "[DEBUG] determineSingleStatValue:: $statName seems to be maxed out. Setting it to $maxedCap.")
            val cleanedText = text.replace(Regex("[^0-9]"), "")
            return try {
                cleanedText.toInt().coerceIn(0, maxedCap + com.steve1316.uma_android_automation.bot.Training.SPARK_CAP_HEADROOM)
            } catch (_: NumberFormatException) {
                maxedCap
            }
        } else {
            Log.d(TAG, "[DEBUG] determineSingleStatValue:: Converting $text to integer for $statName stat value")
            val parsed = StatReadPlausibility.parseStatDigits(text) ?: return -1
            // Reject implausible reads so the threaded path cannot leak an over-cap misread into
            // the stat mismatch-recovery logic. Scenario-aware: rejecting at a flat 1200 would
            // freeze every legitimate reading past 1200 under the raised caps.
            val effectiveCap = statReadCeiling(statName)
            if (parsed > effectiveCap) {
                Log.d(TAG, "[DEBUG] determineSingleStatValue:: Parsed value $parsed for $statName exceeds stat cap $effectiveCap, likely an OCR misread. Rejecting.")
                return -1
            }
            // The same rejection in the other direction: a dropped leading digit reads far BELOW the
            // last verified value, and the caller's consistency rule would promote it to trusted on
            // the second identical read. Returning the -1 sentinel keeps the last verified value,
            // because updateStats never trusts a value below 1.
            if (StatReadPlausibility.isImplausibleDrop(parsed, lastVerified)) {
                MessageLog.w(
                    TAG,
                    "[WARN] determineSingleStatValue:: [STAT_FLOOR] Rejected $statName read of $parsed: more than " +
                        "${StatReadPlausibility.MAX_SINGLE_EVENT_DROP} below the last verified $lastVerified. Keeping $lastVerified.",
                )
                floorRejections?.put(statName, parsed)
                return -1
            }
            return parsed.coerceAtLeast(0)
        }
    }

    /**
     * Reads all five stat values from the Main screen or Aptitude dialog.
     *
     * @param sourceBitmap Optional source bitmap to use. Defaults to null.
     * @param skillPointsLocation Optional point location of the skill points icon. Defaults to null.
     * @param isAptitudeDialog Whether reading from the Aptitude dialog instead of the Main screen.
     * @param lastVerified Last verified value per stat in THIS career; a stat missing from the map
     *   (or <= 0) has no baseline yet. Used only to reject implausible drops, exactly as in
     *   [determineSingleStatValue] - this is the sequential fallback for the same read.
     * @param floorRejections Receives each read the floor rejected, keyed by stat.
     * @return A map of stat names to their detected integer values.
     */
    fun determineStatValues(
        sourceBitmap: Bitmap? = null,
        skillPointsLocation: Point? = null,
        isAptitudeDialog: Boolean = false,
        lastVerified: Map<StatName, Int> = emptyMap(),
        floorRejections: MutableMap<StatName, Int>? = null,
    ): Map<StatName, Int> {
        val (finalLocation, finalSourceBitmap) =
            if (sourceBitmap == null && skillPointsLocation == null) {
                if (isAptitudeDialog) {
                    LabelStatTrackSurface.find(this)
                } else {
                    LabelStatTableHeaderSkillPoints.find(this)
                }
            } else {
                Pair(skillPointsLocation, sourceBitmap)
            }

        val result: MutableMap<StatName, Int> = mutableMapOf()

        if (finalLocation != null && finalSourceBitmap != null) {
            // Process all stats at once using the mapping.
            StatName.entries.forEachIndexed { index, statName ->
                // Each stat is evenly spaced.
                val offsetX: Int
                val offsetY: Int
                val width: Int
                val height: Int

                if (isAptitudeDialog) {
                    // Get the template bitmap to find its top-left corner from the center point.
                    val templateBitmap = LabelStatTrackSurface.template.getBitmap(this)
                    if (templateBitmap == null) {
                        MessageLog.e(TAG, "[ERROR] determineStatValues:: Could not get template bitmap for LabelStatTrackSurface.")
                        return@forEachIndexed
                    }

                    val halfW = templateBitmap.width / 2
                    val halfH = templateBitmap.height / 2

                    offsetX = -halfW + 10 + (index * 200)
                    offsetY = -halfH - 110
                    width = 105
                    height = 40
                } else {
                    // Minor adjustments for OCR accuracy.
                    offsetX = -862 + (index * 170)
                    offsetY = 20
                    width = if (statName == StatName.WIT) witMainScreenCropWidth else 98
                    height = 50
                }

                // Perform OCR with no thresholding (stats are on solid background).
                fun readStat(scale: Double): Int {
                    val text =
                        performOCROnRegion(
                            finalSourceBitmap,
                            relX(finalLocation.x, offsetX),
                            relY(finalLocation.y, offsetY),
                            relWidth(width),
                            relHeight(height),
                            useThreshold = false,
                            useGrayscale = true,
                            scale = scale,
                            ocrEngine = "tesseract_digits",
                            debugName = "${statName}StatValue",
                        )

                    // Parse the text.
                    Log.d(TAG, "[DEBUG] determineStatValues:: Raw OCR text for $statName: '$text' (length: ${text.length})")

                    if (text.lowercase().contains("max") || text.lowercase().contains("ax")) {
                        // Same maxOf semantics as determineSingleStatValue's MAX branch: the 1200 manual
                        // default must not mask a higher scenario cap.
                        val maxedCap = maxOf(com.steve1316.uma_android_automation.bot.Training.getScenarioStatCap(game.scenario, statName), manualStatCap)
                        Log.d(TAG, "[DEBUG] determineStatValues:: $statName seems to be maxed out. Setting it to $maxedCap.")
                        return maxedCap
                    }
                    return try {
                        val numbers = StatReadPlausibility.statNumbers(text)
                        val cap = statReadCeiling(statName)

                        if (numbers.isEmpty()) {
                            MessageLog.w(TAG, "[WARN] determineStatValues:: No numbers found in '$text' for $statName")
                            -1
                        } else {
                            // Values exceeding the cap are OCR misreads.
                            val best = StatReadPlausibility.bestInRange(numbers, cap)
                            if (best == null) {
                                Log.d(TAG, "[DEBUG] determineStatValues:: All parsed numbers $numbers for $statName exceed stat cap $cap, likely an OCR misread. Rejecting.")
                                -1
                            } else {
                                val baseline = lastVerified[statName] ?: -1
                                if (StatReadPlausibility.isImplausibleDrop(best, baseline)) {
                                    // Same floor as determineSingleStatValue; see StatReadPlausibility.
                                    MessageLog.w(
                                        TAG,
                                        "[WARN] determineStatValues:: [STAT_FLOOR] Rejected $statName read of $best: more than " +
                                            "${StatReadPlausibility.MAX_SINGLE_EVENT_DROP} below the last verified $baseline. Keeping $baseline.",
                                    )
                                    floorRejections?.put(statName, best)
                                    -1
                                } else {
                                    best
                                }
                            }
                        }
                    } catch (e: Exception) {
                        MessageLog.e(TAG, "[ERROR] determineStatValues:: Failed to parse '$text' for $statName: ${e.message}")
                        -1
                    }
                }

                var value = readStat(if (isAptitudeDialog) DIALOG_STAT_READ_SCALE else 1.0)
                if (isAptitudeDialog && StatReadPlausibility.needsDialogReread(value)) {
                    val reread = readStat(DIALOG_STAT_REREAD_SCALE)
                    MessageLog.i(TAG, "[INFO] determineStatValues:: $statName dialog read gave $value; the ${DIALOG_STAT_REREAD_SCALE}x re-read gave $reread.")
                    if (!StatReadPlausibility.needsDialogReread(reread)) {
                        value = reread
                        floorRejections?.remove(statName)
                    }
                }
                result[statName] = value
            }
        } else {
            MessageLog.e(TAG, "[ERROR] determineStatValues:: Could not start the process of detecting stat values.")
        }

        return result.toMap()
    }

    /**
     * Determines the stat gain values from a training session.
     *
     * Uses template matching to identify individual digits and the "+" sign in the stat gain area. Supports multi-row detection for specialized scenarios.
     *
     * @param trainingName The name of the training being analyzed.
     * @param sourceBitmap Optional source bitmap to use. Defaults to null.
     * @param skillPointsLocation Optional point location of the skill points icon. Defaults to null.
     * @return A StatGainResult containing detected gains per stat.
     */
    fun determineStatGainFromTraining(trainingName: StatName, sourceBitmap: Bitmap? = null, skillPointsLocation: Point? = null): StatGainResult {
        // Scenario-specific checks.
        val useTwoRows = game.scenario != "URA Finale"

        // Determine all template suffixes needed for this scenario.
        val templateSuffixes =
            if (useTwoRows) {
                listOf("_mini", "_mini_bold")
            } else {
                listOf("")
            }
        val baseTemplates = listOf("+", "0", "1", "2", "3", "4", "5", "6", "7", "8", "9")
        // Define a mapping of training types to their stat indices
        val trainingStatMap =
            mapOf(
                StatName.SPEED to listOf(StatName.SPEED, StatName.POWER),
                StatName.STAMINA to listOf(StatName.STAMINA, StatName.GUTS),
                StatName.POWER to listOf(StatName.STAMINA, StatName.POWER),
                StatName.GUTS to listOf(StatName.SPEED, StatName.POWER, StatName.GUTS),
                StatName.WIT to listOf(StatName.SPEED, StatName.WIT),
            )

        val (skillPointsLocation, sourceBitmap) =
            if (sourceBitmap == null && skillPointsLocation == null) {
                LabelStatTableHeaderSkillPoints.find(this)
            } else {
                Pair(skillPointsLocation, sourceBitmap)
            }

        val threadSafeResults = ConcurrentHashMap<StatName, Int>()
        // Initialize all stat keys with default value 0 to ensure map completeness even if threads return early.
        StatName.entries.forEach { statName ->
            threadSafeResults[statName] = 0
        }
        // Store row values to log them sequentially after threads complete.
        val rowValuesMap = Collections.synchronizedMap(mutableMapOf<StatName, List<Int>>())
        val goldStats = ConcurrentHashMap.newKeySet<StatName>()

        if (skillPointsLocation != null) {
            // Preload all template bitmaps for all suffixes to avoid thread contention.
            val templateBitmaps = mutableMapOf<String, Bitmap?>()
            for (suffix in templateSuffixes) {
                for (baseTemplate in baseTemplates) {
                    val templateName = baseTemplate + suffix
                    context.assets?.open("images/$templateName.png").use { inputStream ->
                        templateBitmaps[templateName] = BitmapFactory.decodeStream(inputStream)
                    }
                }
            }

            // Process all stats in parallel using threads.
            val statLatch = CountDownLatch(5)
            for (statName in StatName.entries) {
                Thread {
                    try {
                        // Stop the Thread early if the selected Training would not offer stats for the stat to be checked.
                        // Speed gives Speed and Power
                        // Stamina gives Stamina and Guts
                        // Power gives Stamina and Power
                        // Guts gives Speed, Power and Guts
                        // Wits gives Speed and Wits
                        val validStatNames: List<StatName> = trainingStatMap[trainingName] ?: return@Thread
                        if (statName !in validStatNames) {
                            return@Thread
                        }

                        // Check if bot is still running before starting work.
                        if (!BotService.isRunning) {
                            return@Thread
                        }

                        // All stats are evenly spaced at 180 pixel intervals.
                        val xOffset = statName.ordinal * 180

                        // Determine crop regions based on campaign.
                        val firstRowStartX = relX(skillPointsLocation.x, -934 + xOffset)
                        val firstRowStartY =
                            if (useTwoRows) {
                                relY(skillPointsLocation.y, -65)
                            } else {
                                relY(skillPointsLocation.y, -103)
                            }

                        // Build the row configurations based on the current scenario.
                        val rows =
                            if (useTwoRows) {
                                // For some scenarios, stats are in two rows on top of each other.
                                // First row uses "_mini" suffix, second row uses "_mini_bold" suffix.
                                val row2Offset = if (game.scenario == "Trackblazer") -60 else -55
                                val secondRowStartY = relY(firstRowStartY.toDouble(), row2Offset)
                                listOf(
                                    StatGainRowConfig(firstRowStartX, firstRowStartY, relWidth(150), relHeight(55), "row 1", "_mini", StatGainDigits.GLYPH_PITCH_ROW_1),
                                    StatGainRowConfig(firstRowStartX, secondRowStartY, relWidth(150), relHeight(55), "row 2", "_mini_bold", StatGainDigits.GLYPH_PITCH_ROW_2),
                                )
                            } else {
                                // Default: single row.
                                listOf(
                                    StatGainRowConfig(firstRowStartX, firstRowStartY, relWidth(150), relHeight(82), "", "", StatGainDigits.GLYPH_PITCH_SINGLE_ROW),
                                )
                            }

                        // Track all Mat objects for cleanup.
                        val matObjects = mutableListOf<Mat>()
                        var processingFailed = false

                        // Track row information and matches for debug visualization.
                        data class RowDebugInfo(val bitmap: Bitmap, val config: StatGainRowConfig, val matches: MutableMap<String, MutableList<Point>>)

                        val rowDebugInfo = mutableListOf<RowDebugInfo>()

                        try {
                            // Process each row.
                            for (row in rows) {
                                if (!BotService.isRunning) {
                                    processingFailed = true
                                    break
                                }

                                // Create bitmap for this row.
                                val rowBitmap = createSafeBitmap(sourceBitmap!!, row.startX, row.startY, row.width, row.height, "determineStatGainFromTraining $statName ${row.rowName}".trim())
                                if (rowBitmap == null) {
                                    Log.e(TAG, "[ERROR] determineStatGainFromTraining:: Failed to create cropped bitmap for $statName stat gain detection from $trainingName training ${row.rowName}.")
                                    threadSafeResults[statName] = 0
                                    processingFailed = true
                                    return@Thread
                                }

                                // Initialize row-specific matches for debug visualization.
                                // Use templates with the row's specific suffix.
                                val rowTemplates = baseTemplates.map { it + row.templateSuffix }
                                val rowMatches = mutableMapOf<String, MutableList<Point>>()
                                rowTemplates.forEach { template ->
                                    rowMatches[template] = mutableListOf()
                                }

                                // Check again before expensive operations.
                                if (!BotService.isRunning) {
                                    processingFailed = true
                                    return@Thread
                                }

                                // Convert to Mat and then turn it to grayscale.
                                val rowMat = Mat()
                                Utils.bitmapToMat(rowBitmap, rowMat)
                                matObjects.add(rowMat)

                                val rowGray = Mat()
                                Imgproc.cvtColor(rowMat, rowGray, Imgproc.COLOR_BGR2GRAY)
                                matObjects.add(rowGray)

                                val rowWorking = Mat()
                                rowGray.copyTo(rowWorking)
                                matObjects.add(rowWorking)

                                // Check again before starting template processing loop.
                                if (!BotService.isRunning) {
                                    threadSafeResults[statName] = 0
                                    processingFailed = true
                                    return@Thread
                                }

                                val effectType = if (statName == trainingName) "main-effect" else "side-effect"
                                val trainingContext = "${trainingName.name} training for ${statName.name} $effectType"

                                // Process results based on detection method.
                                if (useYolo) {
                                    val yolo = getYoloDetector(context)
                                    val detections = yolo.detect(rowBitmap)

                                    // Parse YOLO detections into rowMatches for compatibility with constructIntegerFromMatches and debug visualization.
                                    val sortedDetections = detections.sortedBy { it.x }
                                    var resultString = ""
                                    for (detection in sortedDetections) {
                                        val label = detection.label
                                        resultString += label

                                        // Fake a template matching result by populating rowMatches.
                                        // The constructIntegerFromMatches logic expects a template name including suffix.
                                        val templateName = label + row.templateSuffix
                                        if (!rowMatches.containsKey(templateName)) {
                                            rowMatches[templateName] = mutableListOf()
                                        }
                                        // We use the coordinates from YOLO (scaled back to rowBitmap space or just the raw detection coords).
                                        rowMatches[templateName]?.add(Point(detection.x.toDouble(), detection.y.toDouble()))
                                    }

                                    if (resultString.isNotEmpty()) {
                                        Log.i(TAG, "[YOLO] Detections for $statName ${row.rowName}: $resultString")
                                    }
                                } else {
                                    val rowScores = mutableListOf<StatGainDigits.TemplateMatch>()
                                    // Process templates for this row using the row's specific suffix.
                                    for (templateName in rowTemplates) {
                                        // Check before each template processing operation.
                                        if (!BotService.isRunning) {
                                            processingFailed = true
                                            break
                                        }
                                        val templateBitmap = templateBitmaps[templateName]
                                        if (templateBitmap != null) {
                                            val processedMatches =
                                                processStatGainTemplateWithTransparency(
                                                    templateName,
                                                    templateBitmap,
                                                    rowWorking,
                                                    mutableMapOf<String, MutableList<Point>>().apply {
                                                        rowTemplates.forEach { t -> this[t] = mutableListOf() }
                                                    },
                                                    row.rowName,
                                                    trainingContext,
                                                    rowScores,
                                                )
                                            // Store original matches for this row (for debug visualization).
                                            processedMatches[templateName]?.forEach { point ->
                                                rowMatches[templateName]?.add(point)
                                            }
                                        } else {
                                            Log.e(TAG, "[ERROR] determineStatGainFromTraining:: Could not load template \"$templateName\" to process stat gains for $trainingName training.")
                                        }
                                    }

                                    val kept = StatGainDigits.keepBestPerGlyph(rowScores, relWidth(StatGainDigits.SAME_GLYPH_MAX_DX).toDouble())
                                    val onGrid = StatGainDigits.onPlusGrid(kept, relWidth(row.glyphPitch).toDouble(), relWidth(StatGainDigits.GRID_MAX_DX).toDouble())

                                    fun describe(matches: List<StatGainDigits.TemplateMatch>) = matches.map { "${it.template}@${it.x.toInt()}=${"%.3f".format(it.score)}" }
                                    if (kept.size < rowScores.size) {
                                        val dropped = describe(rowScores.filter { it !in kept })
                                        Log.d(TAG, "[DEBUG] determineStatGainFromTraining:: Dropped $dropped on already matched glyphs, keeping ${describe(kept)} for $trainingContext ${row.rowName}.")
                                    }
                                    if (onGrid.size < kept.size) {
                                        val offGrid = describe(kept.filter { it !in onGrid })
                                        Log.d(TAG, "[DEBUG] determineStatGainFromTraining:: Dropped $offGrid off the glyph grid of the \"+\" for $trainingContext ${row.rowName}.")
                                    }
                                    if (onGrid.size < rowScores.size) {
                                        rowMatches.forEach { (template, points) -> points.retainAll { point -> onGrid.any { it.template == template && it.x == point.x } } }
                                    }
                                }

                                // Store row bitmap, config, and matches for debug visualization.
                                rowDebugInfo.add(RowDebugInfo(rowBitmap, row, rowMatches))
                            }
                        } finally {
                            // Clean up all Mat objects.
                            matObjects.forEach { it.release() }
                        }

                        if (processingFailed) {
                            return@Thread
                        }

                        // Gold gains past 1200 are unreadable by the templates above: re-read each row from the stat's actual 169 px column.
                        val bitmap = sourceBitmap!!
                        val sampler = SparkPixelSampler { x, y -> bitmap.getPixel(x, y) }
                        val columnLeft =
                            relX(
                                skillPointsLocation.x,
                                StatGainDigits.FIRST_COLUMN_CENTER_FROM_SKILL_POINTS + statName.ordinal * StatGainDigits.COLUMN_PITCH - StatGainDigits.COLUMN_WIDTH / 2,
                            )
                        val columnWidth = relWidth(StatGainDigits.COLUMN_WIDTH)
                        val pixelRows =
                            rows.map { row ->
                                val top = row.startY - relHeight(5)
                                val height = row.height + relHeight(5)
                                if (columnLeft < 0 || top < 0 || columnLeft + columnWidth > bitmap.width || top + height > bitmap.height) {
                                    null
                                } else {
                                    StatGainDigits.readRow(sampler, columnLeft, top, columnWidth, height)
                                }
                            }

                        val rowValues =
                            rowDebugInfo.mapIndexed { index, rowInfo ->
                                val logLabel = if (rows.size > 1) "for ${rowInfo.config.rowName}" else "for stat $statName"
                                StatGainDigits.resolveRowValue(constructIntegerFromMatches(rowInfo.matches, logLabel), pixelRows[index])
                            }
                        if (rows.size > 1) {
                            rowValuesMap[statName] = rowValues
                        }
                        val finalValue = rowValues.sum()
                        if (pixelRows.any { it?.gold == true }) {
                            goldStats.add(statName)
                            if (pixelRows.any { it?.gold == true && it.value == null }) {
                                MessageLog.w(TAG, "[TRAINING] The $statName gain on $trainingName training is drawn in gold but its digits could not be read, so it counts as $finalValue.")
                            } else {
                                Log.d(TAG, "[DEBUG] determineStatGainFromTraining:: Read gold $statName gain rows ${pixelRows.map { it?.value }} for $trainingName training.")
                            }
                        }
                        threadSafeResults[statName] = finalValue

                        // Draw final visualization with all matches for this region.
                        if (debugMode) {
                            // Save separate debug images for each row.
                            for ((rowIndex, rowInfo) in rowDebugInfo.withIndex()) {
                                val resultMat = Mat()
                                Utils.bitmapToMat(rowInfo.bitmap, resultMat)

                                // Draw matches for this row using the stored row-specific matches.
                                // Use the row's template suffix to get the correct templates.
                                val rowTemplates = baseTemplates.map { it + rowInfo.config.templateSuffix }
                                rowTemplates.forEach { templateName ->
                                    rowInfo.matches[templateName]?.forEach { point ->
                                        val templateBitmap = templateBitmaps[templateName]
                                        if (templateBitmap != null) {
                                            val templateWidth = templateBitmap.width
                                            val templateHeight = templateBitmap.height

                                            // Calculate the bounding box coordinates.
                                            val x1 = (point.x - templateWidth / 2).toInt()
                                            val y1 = (point.y - templateHeight / 2).toInt()
                                            val x2 = (point.x + templateWidth / 2).toInt()
                                            val y2 = (point.y + templateHeight / 2).toInt()

                                            // Draw the bounding box.
                                            Imgproc.rectangle(resultMat, Point(x1.toDouble(), y1.toDouble()), Point(x2.toDouble(), y2.toDouble()), Scalar(0.0, 0.0, 0.0), 2)

                                            // Add text label.
                                            Imgproc.putText(resultMat, templateName, point, Imgproc.FONT_HERSHEY_SIMPLEX, 0.5, Scalar(0.0, 0.0, 0.0), 1)
                                        }
                                    }
                                }

                                // Generate filename with row identifier if multiple rows exist.
                                val rowSuffix =
                                    if (rows.size > 1) {
                                        if (rowInfo.config.rowName.isNotEmpty()) {
                                            "_${rowInfo.config.rowName}"
                                        } else {
                                            "_row${rowIndex + 1}"
                                        }
                                    } else {
                                        ""
                                    }
                                Imgcodecs.imwrite("$matchFilePath/debug_${trainingName}TrainingStatGain_${statName}$rowSuffix.png", resultMat)
                                resultMat.release()
                            }
                        }
                    } catch (_: InterruptedException) {
                    } catch (e: Exception) {
                        Log.e(TAG, "[ERROR] determineStatGainFromTraining:: Error processing stat $statName for $trainingName training: ${e.stackTraceToString()}")
                        threadSafeResults[statName] = 0
                    } finally {
                        // Always clean up resources, even if interrupted.
                        statLatch.countDown()
                    }
                }.apply { isDaemon = true }.start()
            }

            // Wait for all threads to complete.
            try {
                statLatch.await(30, TimeUnit.SECONDS)
            } catch (_: InterruptedException) {
                MessageLog.e(TAG, "[ERROR] determineStatGainFromTraining:: Stat processing timed out for $trainingName training.")
            }

            // Check if bot is still running.
            if (!BotService.isRunning) {
                return StatGainResult(threadSafeResults.toMap(), rowValuesMap.toMap(), goldStats = goldStats.toSet())
            }

            // Return results with row values map for logging in Training.kt after threads complete.
            return StatGainResult(threadSafeResults.toMap(), rowValuesMap.toMap(), goldStats = goldStats.toSet())
        } else {
            MessageLog.e(TAG, "[ERROR] determineStatGainFromTraining:: Could not find the skill points location to start determining stat gains for $trainingName training.")
        }

        return StatGainResult(threadSafeResults.toMap(), emptyMap())
    }

    /**
     * Processes a single template with transparency to find all valid matches in the working matrix through a multi-stage algorithm.
     *
     * The algorithm uses two validation criteria:
     * - Pixel match ratio: Ensures sufficient pixel-level similarity.
     * - Correlation coefficient: Validates statistical correlation between template and matched region.
     *
     * @param templateName Name of the template being processed (used for logging and debugging).
     * @param templateBitmap Bitmap of the template image (must have 4-channel RGBA format with transparency).
     * @param workingMat Working matrix to search in (grayscale source image).
     * @param matchResults Map to store match results, organized by template name.
     * @param rowName The name of the row being processed (e.g., "row 1", "row 2").
     * @param trainingContext The training context (e.g., "SPEED training for POWER side effect").
     * @param scores Receives each valid match with its pixel correlation.
     * @return The modified matchResults mapping containing all valid matches found for this template
     */
    private fun processStatGainTemplateWithTransparency(
        templateName: String,
        templateBitmap: Bitmap,
        workingMat: Mat,
        matchResults: MutableMap<String, MutableList<Point>>,
        rowName: String = "",
        trainingContext: String = "",
        scores: MutableList<StatGainDigits.TemplateMatch>,
    ): MutableMap<String, MutableList<Point>> {
        // These values have been tested for the best results against the dynamic background.
        val matchConfidence = 0.9
        val minPixelMatchRatio = 0.1
        val minPixelCorrelation = 0.85
        val equalGrayLevels = StatGainDigits.equalGrayLevels(CanonicalScreen.resized)

        // Convert template to Mat and then to grayscale.
        val templateMat = Mat()
        val templateGray = Mat()
        Utils.bitmapToMat(templateBitmap, templateMat)
        Imgproc.cvtColor(templateMat, templateGray, Imgproc.COLOR_BGR2GRAY)

        // Check if template has an alpha channel (transparency).
        if (templateMat.channels() != 4) {
            Log.e(TAG, "[ERROR] processStatGainTemplateWithTransparency:: Template \"$templateName\" is not transparent and is a requirement.")
            templateMat.release()
            templateGray.release()
            return matchResults
        }

        // Extract alpha channel for the alpha mask.
        val alphaChannels = ArrayList<Mat>()
        Core.split(templateMat, alphaChannels)
        val alphaMask = alphaChannels[3] // Alpha channel is the 4th channel.

        // Create binary mask for non-transparent pixels.
        val validPixels = Mat()
        Core.compare(alphaMask, Scalar(0.0), validPixels, Core.CMP_GT)
        val alphaPixels = ByteArray(alphaMask.total().toInt()).also { alphaMask.get(0, 0, it) }

        // Check transparency ratio.
        val nonZeroPixels = Core.countNonZero(alphaMask)
        val totalPixels = alphaMask.rows() * alphaMask.cols()
        val transparencyRatio = nonZeroPixels.toDouble() / totalPixels
        if (transparencyRatio < 0.1) {
            Log.w(TAG, "[WARN] processStatGainTemplateWithTransparency:: Template \"$templateName\" appears to be mostly transparent!")
            alphaChannels.forEach { it.release() }
            validPixels.release()
            alphaMask.release()
            templateMat.release()
            templateGray.release()
            return matchResults
        }

        // //////////////////////////////////////////////////////////////////
        // //////////////////////////////////////////////////////////////////

        val result = Mat()
        try {
            Imgproc.matchTemplate(workingMat, templateGray, result, Imgproc.TM_CCORR_NORMED, alphaMask)
            val scoreMap = FloatArray(result.total().toInt()).also { result.get(0, 0, it) }
            val h = templateGray.rows()
            val w = templateGray.cols()
            // If it found the + symbol, then there is no need to look for additional pluses.
            val stopAfterFirst = templateName in listOf("+", "+_mini")
            StatGainDigits.searchPeaks(scoreMap, result.cols(), w, h, matchConfidence, stopAfterFirst) { x, y ->
                if (!BotService.isRunning) {
                    throw InterruptedException()
                }
                var failedPixelMatchRatio = false
                var failedPixelCorrelation = false

                // Extract the matched region from the source image.
                val matchedRegion = Mat(workingMat, Rect(x, y, w, h))

                // Create masked versions of the template and matched region using only non-transparent pixels.
                val templateValid = Mat()
                val regionValid = Mat()
                templateGray.copyTo(templateValid, validPixels)
                matchedRegion.copyTo(regionValid, validPixels)

                // For the first test, the share of pixels whose gray is within equalGrayLevels of the template's.
                val difference = Mat()
                Core.absdiff(matchedRegion, templateGray, difference)
                val differences = ByteArray(difference.total().toInt()).also { difference.get(0, 0, it) }
                difference.release()
                val equalPixels = StatGainDigits.withinGrayLevels(differences, equalGrayLevels)
                val pixelMatchRatio = StatGainDigits.equalRatio(templateName, equalPixels, alphaPixels)
                if (pixelMatchRatio < minPixelMatchRatio) {
                    failedPixelMatchRatio = true
                }

                // Extract pixel values into double arrays for correlation calculation.
                val templateValidMat = Mat()
                val regionValidMat = Mat()
                templateValid.convertTo(templateValidMat, CvType.CV_64F)
                regionValid.convertTo(regionValidMat, CvType.CV_64F)
                val templateArray = DoubleArray(templateValid.total().toInt())
                val regionArray = DoubleArray(regionValid.total().toInt())
                templateValidMat.get(0, 0, templateArray)
                regionValidMat.get(0, 0, regionArray)

                // For the second test, validate the match quality by performing correlation calculation.
                val pixelCorrelation = calculateCorrelation(templateArray, regionArray)
                if (pixelCorrelation < minPixelCorrelation) {
                    failedPixelCorrelation = true
                }

                matchedRegion.release()
                templateValid.release()
                regionValid.release()
                templateValidMat.release()
                regionValidMat.release()

                // If both tests passed, then the match is valid.
                if (failedPixelMatchRatio || failedPixelCorrelation) {
                    return@searchPeaks false
                }
                val centerX = x + (w / 2)
                val centerY = y + (h / 2)

                // Check for overlap with existing matches within 10 pixels on both axes.
                val hasOverlap =
                    matchResults.values.flatten().any { existingPoint ->
                        val existingX = existingPoint.x
                        val existingY = existingPoint.y

                        // Check if the new match overlaps with existing match within 10 pixels.
                        val xOverlap = kotlin.math.abs(centerX - existingX) < 10
                        val yOverlap = kotlin.math.abs(centerY - existingY) < 10

                        xOverlap && yOverlap
                    }
                if (hasOverlap) {
                    return@searchPeaks false
                }
                val rowSuffix =
                    if (trainingContext.isNotEmpty() && rowName.isNotEmpty()) {
                        " for $trainingContext $rowName"
                    } else if (trainingContext.isNotEmpty()) {
                        " for $trainingContext"
                    } else if (rowName.isNotEmpty()) {
                        " for $rowName"
                    } else {
                        ""
                    }
                Log.d(TAG, "[DEBUG] processStatGainTemplateWithTransparency:: Found valid match for template \"$templateName\" at ($centerX, $centerY)$rowSuffix.")
                matchResults[templateName]?.add(Point(centerX.toDouble(), centerY.toDouble()))
                scores.add(StatGainDigits.TemplateMatch(templateName, centerX.toDouble(), pixelCorrelation))
                true
            }
        } finally {
            // Always clean up resources, even if InterruptedException is thrown.
            result.release()
            alphaChannels.forEach { it.release() }
            validPixels.release()
            alphaMask.release()
            templateMat.release()
            templateGray.release()
        }

        // //////////////////////////////////////////////////////////////////
        // //////////////////////////////////////////////////////////////////

        return matchResults
    }

    /**
     * Constructs an integer value from a set of template matching results.
     *
     * Analyzes the spatial arrangement of detected digits and symbols to reconstruct the final numeric value.
     *
     * @param matchResults Map of template names to their match locations.
     * @param logLabel Optional label for logging purposes.
     * @return The constructed integer value, or 0 if no matches found.
     */
    private fun constructIntegerFromMatches(matchResults: Map<String, MutableList<Point>>, logLabel: String = ""): Int {
        // Collect all matches with their template names.
        val allMatches = mutableListOf<Pair<String, Point>>()
        matchResults.forEach { (templateName, points) ->
            points.forEach { point ->
                allMatches.add(Pair(templateName, point))
            }
        }

        val logSuffix = if (logLabel.isNotEmpty()) " $logLabel" else ""

        if (allMatches.isEmpty()) {
            Log.w(TAG, "[WARN] constructIntegerFromMatches:: No matches found to construct integer value$logSuffix.")
            return 0
        }

        // Sort matches by x-coordinate (left to right).
        allMatches.sortBy { it.second.x }
        Log.d(TAG, "[DEBUG] constructIntegerFromMatches:: Sorted matches$logSuffix: ${allMatches.map { "${it.first}@(${it.second.x}, ${it.second.y})" }}")

        // Measured on template centres; YOLO reports top-left corners, which glyph heights move.
        val onLine = if (useYolo) allMatches else StatGainDigits.onBaseline(allMatches, relHeight(StatGainDigits.BASELINE_MAX_DY).toDouble())
        if (onLine.size < allMatches.size) {
            Log.d(TAG, "[DEBUG] constructIntegerFromMatches:: Dropped ${(allMatches - onLine.toSet()).map { "${it.first}@(${it.second.x}, ${it.second.y})" }} off the digits' line$logSuffix.")
        }

        // Construct the string representation by extracting the character part from template names (removing suffixes like "_mini").
        // Template names can be "+", "0"-"9" or "+_mini", "0_mini"-"9_mini", so we extract the first character.
        val constructedString = onLine.joinToString("") { it.first[0].toString() }
        Log.d(TAG, "[DEBUG] constructIntegerFromMatches:: Constructed string$logSuffix: \"$constructedString\".")

        // Extract the numeric part and convert to integer.
        return try {
            if (constructedString == "+") {
                Log.w(TAG, "[WARN] constructIntegerFromMatches:: Constructed string$logSuffix was just the plus sign. Setting the result to 0.")
                return 0
            }

            val plusIndex = constructedString.indexOf('+')
            val numericPart =
                if (plusIndex != -1 && plusIndex < constructedString.length - 1) {
                    constructedString.substring(plusIndex + 1)
                } else {
                    constructedString
                }

            val result = numericPart.toInt()

            // Correct stat gains that exceed +100 by dropping the third digit.
            // The max stat gain per training is +100, so higher values indicate a false 3rd digit detection.
            val correctedResult =
                if (result > 100) {
                    val corrected = result / 10
                    Log.d(TAG, "[DEBUG] constructIntegerFromMatches:: Corrected stat gain$logSuffix from $result to $corrected (dropped false 3rd digit).")
                    corrected
                } else {
                    result
                }

            Log.d(TAG, "[DEBUG] constructIntegerFromMatches:: Successfully constructed integer value: $correctedResult from \"$constructedString\"$logSuffix.")
            correctedResult
        } catch (e: NumberFormatException) {
            Log.e(TAG, "[ERROR] constructIntegerFromMatches:: Could not convert \"$constructedString\" to integer for stat gain$logSuffix: ${e.stackTraceToString()}")
            0
        }
    }

    /**
     * Calculates the Pearson correlation coefficient between two arrays of pixel values.
     *
     * The Pearson correlation coefficient measures the linear correlation between two variables, ranging from -1 (perfect negative correlation) to +1 (perfect positive correlation). A value of 0
     * indicates no linear correlation.
     *
     * @param array1 First array of pixel values from the template image.
     * @param array2 Second array of pixel values from the matched region.
     * @return Correlation coefficient between -1.0 and +1.0, or 0.0 if arrays are invalid
     */
    private fun calculateCorrelation(array1: DoubleArray, array2: DoubleArray): Double {
        if (array1.size != array2.size || array1.isEmpty()) {
            return 0.0
        }

        val n = array1.size
        val sum1 = array1.sum()
        val sum2 = array2.sum()
        val sum1Sq = array1.sumOf { it * it }
        val sum2Sq = array2.sumOf { it * it }
        val pSum = array1.zip(array2).sumOf { it.first * it.second }

        // Calculate the numerator: n*Σ(xy) - Σx*Σy
        val num = pSum - (sum1 * sum2 / n)
        // Calculate the denominator: sqrt((n*Σx² - (Σx)²) * (n*Σy² - (Σy)²))
        val den = sqrt((sum1Sq - sum1 * sum1 / n) * (sum2Sq - sum2 * sum2 / n))

        // Return the correlation coefficient, handling division by zero.
        return if (den == 0.0) 0.0 else num / den
    }

    // //////////////////////////////////////////////////////////////////////////////////////////////////
    // //////////////////////////////////////////////////////////////////////////////////////////////////
    // Date Helper Functions

    /**
     * Determines the number of turns remaining before the next scenario goal.
     *
     * @return The number of turns remaining, or -1 if detection fails.
     */
    fun determineTurnsRemainingBeforeNextGoal(): Int {
        // Grand Concert: the turn-box "N turns left" digit misreads under threshold OCR (live: a single
        // "8" read as "38"), which is worse than a safe standdown, and the URA region otherwise lands on
        // GC's "Concert in N" banner. Return -1 (stands down the deadline/fan-emergency racing logic).
        // When GC racing matters, derive turns-to-goal from the now-working date + concert schedule
        // instead of this indicator; that is more reliable than OCRing the gradient digits.
        if (GrandConcertScenario.matches(game.scenario)) return -1

        val (energyTextLocation, sourceBitmap) = LabelEnergy.find(this)

        if (energyTextLocation != null) {
            // Determine crop region based on the current scenario.
            // Grand Concert's turn-box "N turns left" sits where Unity Cup's does (both add top-left
            // panels URA lacks); the URA region (-246,-100) instead lands on GC's "Concert in N" banner
            // and read the label, not a number. Share the Unity Cup region, which frames the digits.
            val (offsetX, offsetY, width, height) =
                if (game.scenario == "Unity Cup" || GrandConcertScenario.matches(game.scenario) || GrandmastersScenario.matches(game.scenario)) {
                    listOf(-260, -137, relWidth(100), relHeight(80))
                } else {
                    listOf(-246, -100, relWidth(140), relHeight(95))
                }

            // Perform OCR with 2x scaling; retry with a relaxed threshold when the read has neither a
            // digit nor Race Day text. A silent misread here returns -1, which stands down the
            // fan-emergency and goal-deadline logic for the whole turn - the emergency window is only a
            // few turns wide, so each recovered read matters.
            val detectedText =
                retryOcrOnMisread(isAcceptable = { text ->
                    val lower = text.lowercase()
                    text.any(Char::isDigit) || lower.contains("ace") || lower.contains("da")
                }) { thresholdIncrement ->
                    performOCROnRegion(
                        sourceBitmap,
                        relX(energyTextLocation.x, offsetX),
                        relY(energyTextLocation.y, offsetY),
                        width,
                        height,
                        useThreshold = true,
                        useGrayscale = true,
                        scale = 2.0,
                        ocrEngine = "tesseract_digits",
                        debugName = "DayForExtraRace",
                        thresholdIncrement = thresholdIncrement,
                    )
                }

            // Parse the result.
            val result =
                try {
                    if (detectedText.lowercase().contains("ace") || detectedText.lowercase().contains("da")) {
                        // This is "Race Day", so there are 0 turns left before the mandatory race.
                        MessageLog.i(TAG, "[INFO] Detected Race Day for extra racing: $detectedText")
                        0
                    } else if (GrandmastersScenario.matches(game.scenario) &&
                        !detectedText.any(Char::isDigit) &&
                        (detectedText.lowercase().contains("goal") || IconRaceDayRibbon.check(this, sourceBitmap = sourceBitmap))
                    ) {
                        // Grandmasters Finale Race Day shows "GOAL" (no digits) in the turn box alongside the Race Day ribbon.
                        MessageLog.i(TAG, "[INFO] Detected Grandmasters GOAL Race Day for extra racing: $detectedText")
                        0
                    } else {
                        val cleanedResult = detectedText.replace(Regex("[^0-9]"), "")
                        MessageLog.i(TAG, "[INFO] Detected day for extra racing: $detectedText")
                        cleanedResult.toInt()
                    }
                } catch (_: NumberFormatException) {
                    MessageLog.e(TAG, "[ERROR] determineTurnsRemainingBeforeNextGoal:: Could not convert \"$detectedText\" to integer for the turns remaining.")
                    -1
                }

            return result
        }

        return -1
    }

    /**
     * Extracts the current date string from the screen.
     *
     * @param isOnMainScreen Whether detection is performed on the Main screen.
     * @return The detected date string, or an empty string if detection fails.
     */
    fun determineDayString(isOnMainScreen: Boolean = false): String {
        var result = ""

        // Skip this check if we know we're on the Main screen.
        if (!isOnMainScreen) {
            val (raceStatusLocation, sourceBitmap) = ButtonRaceListFullStats.find(this)
            if (raceStatusLocation != null) {
                // Perform OCR with thresholding (date text is on solid white background).
                MessageLog.i(TAG, "[INFO] Detecting date from the Race List screen.")
                result =
                    performOCROnRegion(
                        sourceBitmap,
                        relX(raceStatusLocation.x, -170),
                        relY(raceStatusLocation.y, 105),
                        relWidth(640),
                        relHeight(70),
                        useThreshold = true,
                        useGrayscale = true,
                        scale = 1.0,
                        ocrEngine = "mlkit",
                        debugName = "dateString",
                    )
                if (result != "") {
                    MessageLog.v(TAG, "[INFO] Detected date: $result")

                    if (debugMode) {
                        MessageLog.d(TAG, "[DEBUG] determineDayString:: Date string detected to be at \"$result\".")
                    } else {
                        Log.d(TAG, "[DEBUG] determineDayString:: Date string detected to be at \"$result\".")
                    }

                    return result
                }
            }
        }

        // Main screen detection path.
        val (energyLocation, sourceBitmap) = LabelEnergy.find(this)
        // Grand Concert shifts the date banner right of the Energy label (its top-left carries the Hype
        // panel, turn box, and goal), so the URA offset (-268) window ends mid-date and OCR read only
        // "Classic". The Unity Cup -40 offset already spans the full date, so Grand Concert shares it.
        val offsetX =
            if (game.scenario == "Unity Cup" || GrandConcertScenario.matches(game.scenario) || GrandmastersScenario.matches(game.scenario)) {
                -40
            } else {
                -268
            }

        if (energyLocation != null) {
            // Perform OCR with no thresholding (date text is on moving background).
            MessageLog.i(TAG, "[INFO] Detecting date from the Main screen.")
            result =
                performOCROnRegion(
                    sourceBitmap,
                    relX(energyLocation.x, offsetX),
                    relY(energyLocation.y, -180),
                    relWidth(308),
                    relHeight(35),
                    useThreshold = false,
                    useGrayscale = true,
                    scale = 1.0,
                    ocrEngine = "mlkit",
                    debugName = "dateString",
                )
        }

        if (result != "") {
            MessageLog.v(TAG, "[INFO] Detected date: $result")

            if (debugMode) {
                MessageLog.d(TAG, "[DEBUG] determineDayString:: Date string detected to be at \"$result\".")
            } else {
                Log.d(TAG, "[DEBUG] determineDayString:: Date string detected to be at \"$result\".")
            }

            return result
        } else {
            MessageLog.e(TAG, "[ERROR] determineDayString:: Could not start the process of detecting the date string.")
        }

        return ""
    }

    // //////////////////////////////////////////////////////////////////////////////////////////////////
    // //////////////////////////////////////////////////////////////////////////////////////////////////
    // Main Screen Helper Functions

    /**
     * Determines the current number of skill points.
     *
     * @param sourceBitmap Optional source bitmap to use. Defaults to null.
     * @param skillPointsLocation Optional point location of the skill points icon. Defaults to null.
     * @return The number of skill points, or -1 if detection fails.
     */
    fun determineSkillPoints(sourceBitmap: Bitmap? = null, skillPointsLocation: Point? = null): Int {
        val (skillPointsLocation, sourceBitmap) =
            if (skillPointsLocation == null) {
                LabelStatTableHeaderSkillPoints.find(this)
            } else if (sourceBitmap == null) {
                Pair(skillPointsLocation, getSourceBitmap())
            } else {
                Pair(skillPointsLocation, sourceBitmap)
            }

        if (skillPointsLocation == null) {
            MessageLog.e(TAG, "[ERROR] determineSkillPoints:: skillPointsLocation is null.")
            return -1
        }

        // Determine crop region.
        val (offsetX, offsetY, width, height) = listOf(-70, 28, relWidth(135), relHeight(70))

        // Deliberately NOT wired into retryOcrOnMisread: a missed read returns -1, which
        // updateSkillPoints maps to keep-last-known-good and the next turn's read self-heals - but a
        // harsher binarization can fragment digits into a partial read ("45" from a true 450) that no
        // cheap predicate can tell from a real value, and a wrong SP value mis-arms the skill-point
        // buy wave (or trips the skill-point-check stop in the plan-disabled configuration).
        val detectedText =
            performOCROnRegion(
                sourceBitmap,
                relX(skillPointsLocation.x, offsetX),
                relY(skillPointsLocation.y, offsetY),
                width,
                height,
                useThreshold = true,
                useGrayscale = true,
                scale = 1.0,
                ocrEngine = "mlkit",
                debugName = "SkillPoints",
            )

        // Parse the result. parseSkillPointsText refuses a read carrying more than one number instead
        // of concatenating their digits, which is how a true 71 became a >=350 false high-water trigger.
        Log.d(TAG, "[DEBUG] determineSkillPoints:: Detected number of skill points before formatting: $detectedText")
        val parsed: Int = parseSkillPointsText(detectedText)
        if (parsed == SKILL_POINTS_UNREADABLE) {
            // Rare and self-healing (the caller keeps the last known good value), but it is the only
            // signal that the crop is drifting, so it goes to the message log rather than logcat.
            MessageLog.w(TAG, "[SKILLS] Skill Point read refused - not a single number: \"$detectedText\". Keeping the last known value.")
        }
        return parsed
    }

    /**
     * Detects the number of fans from the Umamusume Class dialog.
     *
     * @param bitmap The source bitmap to analyze.
     * @return The number of fans if successful, or null if detection fails.
     */
    fun getUmamusumeClassDialogFanCount(bitmap: Bitmap): Int? {
        val cvImage = Mat()
        Utils.bitmapToMat(bitmap, cvImage)
        // Convert to grayscale.
        Utils.bitmapToMat(bitmap, cvImage)
        Imgproc.cvtColor(cvImage, cvImage, Imgproc.COLOR_BGR2GRAY)
        if (debugMode) Imgcodecs.imwrite("$matchFilePath/debugGetUmamusumeClassDialogFanCount_afterCrop.png", cvImage)

        // Convert the Mat directly to Bitmap and then pass it to the text reader.
        var resultBitmap = createBitmap(cvImage.cols(), cvImage.rows())
        Utils.matToBitmap(cvImage, resultBitmap)

        // Thresh the grayscale cropped image to make it black and white.
        val bwImage = Mat()
        Imgproc.threshold(cvImage, bwImage, threshold.toDouble(), 255.0, Imgproc.THRESH_BINARY)
        if (debugMode) Imgcodecs.imwrite("$matchFilePath/debugGetUmamusumeClassDialogFanCount_afterThreshold.png", bwImage)

        resultBitmap = createBitmap(bwImage.cols(), bwImage.rows())
        Utils.matToBitmap(bwImage, resultBitmap)
        var result = "empty!"
        withEngines(Unit) {
            tessDigitsBaseAPI.setImage(resultBitmap)
            try {
                // Finally, detect text on the cropped region.
                result = tessDigitsBaseAPI.utF8Text
            } catch (e: Exception) {
                MessageLog.e(TAG, "[ERROR] getUmamusumeClassDialogFanCount:: Cannot perform OCR with Tesseract: ${e.stackTraceToString()}")
            }
            tessDigitsBaseAPI.clear()
        }
        cvImage.release()
        bwImage.release()

        // Format the string to be converted to an integer.
        MessageLog.d(TAG, "[DEBUG] getUmamusumeClassDialogFanCount:: Detected number of fans from Tesseract before formatting: $result")
        result =
            result
                .replace(",", "")
                .replace(".", "")
                .replace("+", "")
                .replace("-", "")
                .replace(">", "")
                .replace("<", "")
                .replace("(", "")
                .replace("人", "")
                .replace("ォ", "")
                .replace("fans", "").trim()

        try {
            Log.d(TAG, "[DEBUG] getUmamusumeClassDialogFanCount:: Converting $result to integer for fans")
            val cleanedResult = result.replace(Regex("[^0-9]"), "").toInt()
            return cleanedResult
        } catch (_: NumberFormatException) {
            return null
        }
    }

    /**
     * Calculates the filled percentage of the energy bar.
     *
     * @return The filled percentage (0-100), or null if the bar is not detected.
     */
    fun analyzeEnergyBar(): Int? {
        val templateBitmap: Bitmap = LabelEnergy.template.getBitmap(this)!!
        val (energyTextLocation, sourceBitmap) = LabelEnergy.find(this)
        if (energyTextLocation == null) {
            MessageLog.e(TAG, "[ERROR] analyzeEnergyBar:: Failed to find the text location of the energy bar.")
            return null
        }

        // Get top right of energyText.
        var x: Int = relX(energyTextLocation.x, templateBitmap.width / 2)
        var y: Int = relY(energyTextLocation.y, -(templateBitmap.height / 2))
        var w: Int = relWidth(550)
        var h: Int = relHeight(75)

        // Crop just the energy bar in the image.
        // This crop extends to the right beyond the energy bar a bit since the bar is able to grow.
        var croppedBitmap = createSafeBitmap(sourceBitmap, x, y, w, h, "analyzeEnergyBar:: Crop energy bar.")
        if (croppedBitmap == null) {
            MessageLog.e(TAG, "[ERROR] analyzeEnergyBar:: Failed to crop the bitmap of the energy bar.")
            return null
        }

        // Now find the left and right brackets of the energy bar to refine our cropped region.
        val energyBarLeftPartTemplateBitmap: Bitmap? = IconEnergyBarLeftPart.template.getBitmap(this)
        if (energyBarLeftPartTemplateBitmap == null) {
            MessageLog.e(TAG, "[ERROR] analyzeEnergyBar:: Failed to find the template bitmap for the left part of the energy bar.")
            return null
        }

        val leftPartLocation: Point? = IconEnergyBarLeftPart.findImageWithBitmap(this, sourceBitmap = croppedBitmap, region = intArrayOf(0, 0, 0, 0))
        if (leftPartLocation == null) {
            MessageLog.e(TAG, "[ERROR] analyzeEnergyBar:: Failed to find the location of the left part of the energy bar.")
            return null
        }

        // The right side of the energy bar looks very different depending on whether the max energy has been increased. Thus, we need to look for one of two bitmaps.
        var energyBarRightPartTemplateBitmap: Bitmap? = IconEnergyBarRightPart0.template.getBitmap(this)
        var rightPartLocation: Point?
        if (energyBarRightPartTemplateBitmap == null) {
            energyBarRightPartTemplateBitmap = IconEnergyBarRightPart1.template.getBitmap(this)
            if (energyBarRightPartTemplateBitmap == null) {
                MessageLog.e(TAG, "[ERROR] analyzeEnergyBar:: Failed to find the template bitmap for the right part of the energy bar.")
                return null
            }
            rightPartLocation = IconEnergyBarRightPart1.findImageWithBitmap(this, sourceBitmap = croppedBitmap, region = intArrayOf(0, 0, 0, 0))
        } else {
            rightPartLocation = IconEnergyBarRightPart0.findImageWithBitmap(this, sourceBitmap = croppedBitmap, region = intArrayOf(0, 0, 0, 0))
        }

        if (rightPartLocation == null) {
            MessageLog.e(TAG, "[ERROR] analyzeEnergyBar:: Failed to find the location of the right part of the energy bar.")
            return null
        }

        // Crop the energy bar further to refine the cropped region so that we can measure the length of the bar.
        // This crop is just a single pixel high line at the center of the bounding region.
        val left: Int = relX(leftPartLocation.x, energyBarLeftPartTemplateBitmap.width / 2)
        val right: Int = relX(rightPartLocation.x, -(energyBarRightPartTemplateBitmap.width / 2))
        x = left
        y = relHeight(croppedBitmap.height / 2)
        w = relWidth(right - left)
        h = 1

        croppedBitmap = createSafeBitmap(croppedBitmap, x, y, w, h, "analyzeEnergyBar:: Refine cropped energy bar.")
        if (croppedBitmap == null) {
            MessageLog.e(TAG, "[ERROR] analyzeEnergyBar:: Failed to refine the cropped bitmap region of the energy bar.")
            return null
        }

        // HSV color range for gray portion of energy bar.
        val grayLower = Scalar(0.0, 0.0, 116.0)
        val grayUpper = Scalar(180.0, 255.0, 118.0)
        val colorLower = Scalar(5.0, 0.0, 120.0)
        val colorUpper = Scalar(180.0, 255.0, 255.0)

        // Convert the cropped region to HSV
        val barMat = Mat()
        Utils.bitmapToMat(croppedBitmap, barMat)
        val hsvMat = Mat()
        Imgproc.cvtColor(barMat, hsvMat, Imgproc.COLOR_BGR2HSV)

        // Create masks for the gray and color portions of the image.
        val grayMask = Mat()
        val colorMask = Mat()
        Core.inRange(hsvMat, grayLower, grayUpper, grayMask)
        Core.inRange(hsvMat, colorLower, colorUpper, colorMask)

        // Calculate ratio of color and gray pixels.
        val grayPixels = Core.countNonZero(grayMask)
        val colorPixels = Core.countNonZero(colorMask)
        val totalPixels = grayPixels + colorPixels

        var fillPercent = 0.0
        if (totalPixels > 0) {
            fillPercent = (colorPixels.toDouble() / totalPixels.toDouble()) * 100.0
        }
        val result: Int = fillPercent.toInt().coerceIn(0, 100)

        barMat.release()
        hsvMat.release()
        grayMask.release()
        colorMask.release()

        Log.d(TAG, "[DEBUG] analyzeEnergyBar:: Results of energy bar analysis: Gray pixels=$grayPixels, Color pixels=$colorPixels, Energy=$result")
        return result
    }

    /**
     * Detects the current scenario goal text using OCR.
     *
     * @return The detected goal text, or an empty string if detection fails.
     */
    fun getGoalText(): String {
        val bbox =
            BoundingBox(
                x = relX(0.0, 365),
                y =
                    if (isMappedSurface(displayWidth, displayHeight)) {
                        gameY(110.0, ScreenBand.TOP, displayWidth, displayHeight).toInt()
                    } else {
                        relY(0.0, 110)
                    },
                w = relWidth(550),
                h = relHeight(40),
            )
        val sourceBitmap = getSourceBitmap()

        // Perform OCR with 2x scaling and no thresholding.
        val result =
            performOCROnRegion(
                sourceBitmap,
                bbox.x,
                bbox.y,
                bbox.w,
                bbox.h,
                useThreshold = false,
                useGrayscale = true,
                scale = 1.0,
                ocrEngine = "mlkit",
                debugName = "GoalText",
            )

        if (debugMode) {
            MessageLog.d(TAG, "[DEBUG] getGoalText:: Detected text: $result")
        } else {
            Log.d(TAG, "[DEBUG] getGoalText:: Detected text: $result")
        }

        return result
    }

    /**
     * Reads the goal bar's criteria line (directly under the goal title) and returns the unmet fan
     * shortfall it shows, or null when the line is absent, unreadable, or reads as criteria-met.
     *
     * Race goals gated on a fan count show e.g. "Criteria: 1,223 fan(s) to go" here while the goal
     * title itself never mentions fans - the goal class the title-based fan-emergency arm cannot
     * see (a King Halo career trained through every turn and force-ended 1,223 fans short of the
     * Satsuki Sho entry gate).
     */
    fun getGoalCriteriaFanShortfall(): Int? {
        val sourceBitmap = getSourceBitmap()
        val text =
            performOCROnRegion(
                sourceBitmap,
                relX(0.0, 365),
                relY(0.0, 150),
                relWidth(550),
                relHeight(45),
                useThreshold = false,
                useGrayscale = true,
                scale = 1.0,
                ocrEngine = "mlkit",
                debugName = "GoalCriteria",
            )
        Log.d(TAG, "[DEBUG] getGoalCriteriaFanShortfall:: Detected text: $text")
        // Require the read to look like a criteria line ("Criteria: ... to go") before parsing:
        // count-based goals render their own progress on this line, and a number there must not
        // arm the emergency when a mangled title read let this arm run for a non-criteria goal.
        if (!text.contains("criteria", ignoreCase = true) &&
            !Regex("""to\s*go""", RegexOption.IGNORE_CASE).containsMatchIn(text)
        ) {
            return null
        }
        return parseFanShortfall(text)
    }

    // //////////////////////////////////////////////////////////////////////////////////////////////////
    // //////////////////////////////////////////////////////////////////////////////////////////////////
    // Racing Helper Functions

    /**
     * Extracts the race name from the race selection screen using OCR.
     *
     * @param extraRaceLocation The screen location of the race entry.
     * @param frame The capture [extraRaceLocation] was found on; a new one is taken when null.
     * @return The detected race name, or an empty string if detection fails.
     */
    fun extractRaceName(extraRaceLocation: Point, frame: Bitmap? = null): String {
        try {
            // One capture shared across all retry attempts: the anchor point was located on THIS frame,
            // and race-list rows can still settle between attempts - a fresh capture per retry could OCR
            // a different row's name under the stale coordinates and pass the non-blank check.
            val sourceBitmap = frame ?: getSourceBitmap()
            val detectedText =
                retryOcrOnMisread(isAcceptable = { it.isNotBlank() }) { thresholdIncrement ->
                    performOCRFromReference(
                        referencePoint = extraRaceLocation,
                        offsetX = -455,
                        offsetY = -105,
                        width = relWidth(585),
                        height = relHeight(45),
                        useThreshold = true,
                        useGrayscale = true,
                        scale = 2.0,
                        ocrEngine = "mlkit",
                        debugName = "extractRaceName",
                        thresholdIncrement = thresholdIncrement,
                        sourceBitmap = sourceBitmap,
                    )
                }

            // Ensure forward slashes are surrounded by spaces.
            val refinedResult = detectedText.replace(Regex("""\s*/\s*"""), " / ").trim()
            MessageLog.i(TAG, "[INFO] Extracted race name: \"$refinedResult\"")
            return refinedResult
        } catch (e: Exception) {
            MessageLog.e(TAG, "[ERROR] extractRaceName:: Exception during race name extraction: ${e.message}")
            return ""
        }
    }

    /**
     * Determines the agenda header text associated with each race list button.
     *
     * @param sourceBitmap The source bitmap to analyze.
     * @param loadListButtonLocations List of screen locations for the buttons.
     * @return A map of button locations to their corresponding agenda text (e.g., "Agenda 1").
     */
    fun determineAgendaHeaderMappings(sourceBitmap: Bitmap, loadListButtonLocations: ArrayList<Point>): Map<Point, String> {
        val mappings = mutableMapOf<Point, String>()

        // Offset from button to header text (relative to 1080x2340 baseline).
        val offsetX = -830
        val offsetY = -190
        val cropWidth = relWidth(250)
        val cropHeight = relHeight(35)

        for ((index, buttonLocation) in loadListButtonLocations.withIndex()) {
            val headerX = relX(buttonLocation.x, offsetX)
            val headerY = relY(buttonLocation.y, offsetY)

            // Perform OCR on the header region.
            val detectedText =
                performOCROnRegion(
                    sourceBitmap,
                    headerX,
                    headerY,
                    cropWidth,
                    cropHeight,
                    useThreshold = true,
                    useGrayscale = true,
                    scale = 2.0,
                    ocrEngine = "mlkit",
                    debugName = "AgendaHeader${index + 1}",
                )

            // Clean up the detected text and remove any OCR noise characters like '|' or '!'.
            var cleanedText = detectedText.replace("|", "").replace("!", "").trim()

            // Handle OCR edge case: "Agenda I" should be "Agenda 1".
            if (cleanedText.equals("Agenda I", ignoreCase = true)) {
                cleanedText = "Agenda 1"
            }

            if (cleanedText.isNotEmpty()) {
                mappings[buttonLocation] = cleanedText
                if (debugMode) {
                    MessageLog.d(TAG, "[DEBUG] determineAgendaHeaderMappings:: Agenda header #${index + 1} at button ($buttonLocation): \"$cleanedText\"")
                } else {
                    Log.d(TAG, "[DEBUG] determineAgendaHeaderMappings:: Agenda header #${index + 1} at button ($buttonLocation): \"$cleanedText\"")
                }
            }
        }

        return mappings
    }

    /**
     * Determines the number of fans given by an extra race if it matches predictions.
     *
     * @param extraRaceLocation The screen location of the extra race.
     * @param sourceBitmap The source bitmap to analyze.
     * @param forceRacing Whether to skip the double star prediction check. Defaults to false.
     * @param turnFanValues Known fan rewards for races on the current turn, used to reconcile stray OCR digits when unambiguous.
     * @return RaceDetails containing the detected fan count and other race info.
     */
    fun determineExtraRaceFans(
        extraRaceLocation: Point,
        sourceBitmap: Bitmap,
        forceRacing: Boolean = false,
        turnFanValues: Set<Int> = emptySet(),
    ): RaceDetails {
        // Check for Rival status.
        val rivalCheck =
            if (game.scenario == "Trackblazer") {
                val rivalBitmap =
                    createSafeBitmap(
                        sourceBitmap,
                        relX(extraRaceLocation.x, -165),
                        relY(extraRaceLocation.y, -165),
                        relWidth(320),
                        relHeight(80),
                        "determineExtraRaceFans rival",
                    )
                if (rivalBitmap != null) {
                    LabelRivalRacer.check(this, sourceBitmap = rivalBitmap, region = intArrayOf(0, 0, 0, 0))
                } else {
                    false
                }
            } else {
                false
            }

        // Crop the source screenshot to show only the fan amount and the predictions.
        val croppedBitmap =
            createSafeBitmap(
                sourceBitmap,
                relX(extraRaceLocation.x, -173),
                relY(extraRaceLocation.y, -106),
                relWidth(163),
                relHeight(96),
                "determineExtraRaceFans prediction",
            )
        if (croppedBitmap == null) {
            MessageLog.e(TAG, "[ERROR] determineExtraRaceFans:: Failed to create cropped bitmap for extra race prediction detection.")
            return RaceDetails(-1, false, rivalCheck)
        }

        val cvImage = Mat()
        Utils.bitmapToMat(croppedBitmap, cvImage)
        if (debugMode) Imgcodecs.imwrite("$matchFilePath/debugExtraRacePrediction.png", cvImage)

        // Determine the prediction tier of the extra race. The double-star template also matches
        // the top two stars of a triple-star stack, so check it first; only fall back to the
        // single-star template when no double match exists.
        val predictionTier =
            when {
                IconRaceListPredictionDoubleStar.check(this, sourceBitmap = croppedBitmap, region = intArrayOf(0, 0, 0, 0)) -> PredictionTier.DOUBLE
                IconRaceListPredictionSingleStar.check(this, sourceBitmap = croppedBitmap, region = intArrayOf(0, 0, 0, 0)) -> PredictionTier.SINGLE
                else -> PredictionTier.NONE
            }
        val predictionCheck = predictionTier == PredictionTier.DOUBLE

        return if (forceRacing || predictionTier != PredictionTier.NONE) {
            if (debugMode && !forceRacing) {
                MessageLog.d(TAG, "[DEBUG] determineExtraRaceFans:: This race has $predictionTier predictions. Now checking how many fans this race gives.")
            } else if (debugMode) {
                MessageLog.d(
                    TAG,
                    "[DEBUG] determineExtraRaceFans:: Check for double predictions was skipped due to the force racing flag being enabled. Now checking how many fans this race gives.",
                )
            }

            // Crop the source screenshot to show only the fans.
            var xOffset = -625
            var yOffset = -75
            if (game.scenario == "Trackblazer") {
                xOffset = -580
                yOffset = -50
            }
            val croppedBitmap2 =
                createSafeBitmap(
                    sourceBitmap,
                    relX(extraRaceLocation.x, xOffset),
                    relY(extraRaceLocation.y, yOffset),
                    relWidth(250),
                    relHeight(35),
                    "determineExtraRaceFans fans",
                )
            if (croppedBitmap2 == null) {
                MessageLog.e(TAG, "[ERROR] determineExtraRaceFans:: Failed to create cropped bitmap for extra race fans detection.")
                return RaceDetails(-1, predictionCheck, rivalCheck, predictionTier)
            }

            // Make the cropped screenshot grayscale.
            Utils.bitmapToMat(croppedBitmap2, cvImage)
            Imgproc.cvtColor(cvImage, cvImage, Imgproc.COLOR_BGR2GRAY)
            if (debugMode) Imgcodecs.imwrite("$matchFilePath/debugExtraRaceFans_afterCrop.png", cvImage)

            // Convert the Mat directly to Bitmap and then pass it to the text reader.
            var resultBitmap = createBitmap(cvImage.cols(), cvImage.rows())
            Utils.matToBitmap(cvImage, resultBitmap)

            // Thresh the grayscale cropped image to make it black and white.
            val bwImage = Mat()
            Imgproc.threshold(cvImage, bwImage, threshold.toDouble(), 255.0, Imgproc.THRESH_BINARY)
            if (debugMode) Imgcodecs.imwrite("$matchFilePath/debugExtraRaceFans_afterThreshold.png", bwImage)

            resultBitmap = createBitmap(bwImage.cols(), bwImage.rows())
            Utils.matToBitmap(bwImage, resultBitmap)
            var result = ""
            withEngines(Unit) {
                tessDigitsBaseAPI.setImage(resultBitmap)
                try {
                    // Finally, detect text on the cropped region.
                    result = tessDigitsBaseAPI.utF8Text
                } catch (e: Exception) {
                    MessageLog.e(TAG, "[ERROR] determineExtraRaceFans:: Cannot perform OCR with Tesseract: ${e.stackTraceToString()}")
                }
                tessDigitsBaseAPI.clear()
            }
            cvImage.release()
            bwImage.release()

            // Format the string to be converted to an integer.
            MessageLog.i(TAG, "[INFO] determineExtraRaceFans:: Detected number of fans from Tesseract before formatting: $result")
            val rawFans = reconcileExtraRaceFans(result, emptySet())
            if (rawFans == -1) {
                return RaceDetails(-1, predictionCheck, rivalCheck, predictionTier)
            }
            val reconciledFans = reconcileExtraRaceFans(result, turnFanValues)
            if (reconciledFans != rawFans) {
                MessageLog.i(TAG, "[INFO] determineExtraRaceFans:: Reconciled OCR fans $rawFans -> $reconciledFans against turn race catalog.")
            } else {
                Log.d(TAG, "[DEBUG] determineExtraRaceFans:: Converting $result to integer for fans ($reconciledFans)")
            }
            RaceDetails(reconciledFans, predictionCheck, rivalCheck, predictionTier)
        } else {
            Log.d(TAG, "[DEBUG] determineExtraRaceFans:: This race has no prediction icon (single or double).")
            RaceDetails(-1, false, rivalCheck)
        }
    }

    // //////////////////////////////////////////////////////////////////
    // //////////////////////////////////////////////////////////////////
    // OCR Helper Functions

    /**
     * Performs OCR on a cropped region by filtering pixels matching a specific RGB color.
     *
     * Instead of the standard grayscale + threshold preprocessing, this method isolates text by selecting only pixels within a tolerance of the target color.
     *
     * Matching pixels become black (text) and all other pixels become white (background). This is useful for reading text that has a uniform character color but may be surrounded by borders or
     * backgrounds of different colors.
     *
     * @param sourceBitmap The source image to crop from.
     * @param x The x-coordinate of the crop region.
     * @param y The y-coordinate of the crop region.
     * @param width The width of the crop region.
     * @param height The height of the crop region.
     * @param targetR The red component (0-255) of the target text color.
     * @param targetG The green component (0-255) of the target text color.
     * @param targetB The blue component (0-255) of the target text color.
     * @param tolerance The per-channel tolerance for color matching. Defaults to 15.
     * @param scale Scale factor to apply before OCR. Defaults to 2.0.
     * @param debugName Optional name for debug image saving. Defaults to "colorOCR".
     * @return The detected text string or empty string if OCR fails.
     */
    fun findTextByColor(
        sourceBitmap: Bitmap,
        x: Int,
        y: Int,
        width: Int,
        height: Int,
        targetR: Int,
        targetG: Int,
        targetB: Int,
        tolerance: Int = 15,
        scale: Double = 2.0,
        debugName: String = "colorOCR",
    ): String {
        var result = ""

        // Crop the source bitmap.
        val croppedBitmap = createSafeBitmap(sourceBitmap, x, y, width, height, "findTextByColor crop")
        if (croppedBitmap == null) {
            MessageLog.e(TAG, "[ERROR] findTextByColor:: Failed to create cropped bitmap.")
            return ""
        }

        // Convert to Mat.
        val cvImage = Mat()
        Utils.bitmapToMat(croppedBitmap, cvImage)

        // Save the cropped image for debugging.
        if (debugMode) {
            Imgcodecs.imwrite("$matchFilePath/debug_${debugName}_cropped.png", cvImage)
        }

        // Convert from RGBA to RGB for consistent color processing.
        val rgbImage = Mat()
        Imgproc.cvtColor(cvImage, rgbImage, Imgproc.COLOR_RGBA2RGB)

        // Define the lower and upper bounds for the target color with tolerance.
        val lowerBound =
            Scalar(
                maxOf(0, targetR - tolerance).toDouble(),
                maxOf(0, targetG - tolerance).toDouble(),
                maxOf(0, targetB - tolerance).toDouble(),
            )
        val upperBound =
            Scalar(
                minOf(255, targetR + tolerance).toDouble(),
                minOf(255, targetG + tolerance).toDouble(),
                minOf(255, targetB + tolerance).toDouble(),
            )

        // Create a mask where pixels matching the target color are white (255) and everything else is black (0).
        val colorMask = Mat()
        Core.inRange(rgbImage, lowerBound, upperBound, colorMask)

        // Invert the mask so text pixels become black and background becomes white.
        // This matches the expected input format for OCR engines.
        val invertedMask = Mat()
        Core.bitwise_not(colorMask, invertedMask)

        // Save the filtered image for debugging.
        if (debugMode) {
            Imgcodecs.imwrite("$matchFilePath/debug_${debugName}_colorFiltered.png", invertedMask)
        }

        // Convert the processed Mat to Bitmap and apply scaling.
        val clampedScale = max(0, scale.toInt()).toDouble().coerceAtLeast(1.0)
        val baseBitmap = createBitmap(invertedMask.cols(), invertedMask.rows())
        Utils.matToBitmap(invertedMask, baseBitmap)
        val finalBitmap =
            if (clampedScale != 1.0) {
                baseBitmap.scale((baseBitmap.width * clampedScale).toInt(), (baseBitmap.height * clampedScale).toInt())
            } else {
                baseBitmap
            }

        // Run ML Kit text recognition.
        val inputImage: InputImage = InputImage.fromBitmap(finalBitmap, 0)
        val latch = CountDownLatch(1)
        var mlKitFailed = false

        googleTextRecognizer.process(inputImage)
            .addOnSuccessListener { text ->
                if (text.textBlocks.isNotEmpty()) {
                    // Concatenate all detected text blocks.
                    result = text.textBlocks.joinToString(" ") { it.text }
                }
                latch.countDown()
            }
            .addOnFailureListener { exception ->
                MessageLog.e(TAG, "[ERROR] findTextByColor:: ML Kit failed: ${exception.message}")
                mlKitFailed = true
                latch.countDown()
            }

        // Wait for the async operation to complete.
        try {
            latch.await(5, TimeUnit.SECONDS)
        } catch (_: InterruptedException) {
            MessageLog.e(TAG, "[ERROR] findTextByColor:: ML Kit operation timed out.")
        }

        // Fallback to Tesseract if ML Kit failed.
        if (mlKitFailed || result.isEmpty()) {
            Log.d(TAG, "[DEBUG] findTextByColor:: Falling back to Tesseract.")
            withEngines(Unit) {
                tessBaseAPI.setImage(finalBitmap)
                try {
                    result = tessBaseAPI.utF8Text
                } catch (e: Exception) {
                    MessageLog.e(TAG, "[ERROR] findTextByColor:: Tesseract OCR failed: ${e.message}")
                }
                tessBaseAPI.stop()
                tessBaseAPI.clear()
            }
        }

        if (debugMode) {
            Log.d(TAG, "[DEBUG] findTextByColor:: Detected text: \"$result\".")
        }

        // Clean up Mats.
        cvImage.release()
        rgbImage.release()
        colorMask.release()
        invertedMask.release()

        return result.trim()
    }

    /**
     * Reads a whole bitmap the way `performOCROnRegion(useThreshold = false, ocrEngine = "mlKit")` does (grayscale, scaled, Tesseract when ML Kit finds nothing),
     * but keeps every ML Kit block: ML Kit can put the short second line of a wrapped name into its own block, and the library keeps only the last one.
     *
     * @param bitmap The image to read.
     * @param scale Scale factor applied before OCR. Defaults to 2.0.
     * @return The blocks found (in [bitmap]'s pixels), a single Tesseract block when ML Kit read nothing or timed out, or an empty list.
     * @throws InterruptedException When the thread is interrupted while ML Kit reads.
     */
    internal fun readAllTextBlocks(bitmap: Bitmap, scale: Double = 2.0, lineLevel: Boolean = false): List<OcrTextBlock> =
        withEngines(emptyList()) {
            val rgba = Mat()
            val gray = Mat()
            val grayBitmap =
                try {
                    Utils.bitmapToMat(bitmap, rgba)
                    Imgproc.cvtColor(rgba, gray, Imgproc.COLOR_RGB2GRAY)
                    createBitmap(gray.cols(), gray.rows()).also { Utils.matToBitmap(gray, it) }
                } finally {
                    rgba.release()
                    gray.release()
                }
            val input = if (scale != 1.0) grayBitmap.scale((grayBitmap.width * scale).toInt(), (grayBitmap.height * scale).toInt()) else grayBitmap

            val read =
                awaitWholeResult<OcrTextBlock>(5_000L) { publish, fail ->
                    googleTextRecognizer.process(InputImage.fromBitmap(input, 0))
                        .addOnSuccessListener { text ->
                            val items =
                                if (lineLevel) {
                                    text.textBlocks.flatMap { block ->
                                        block.lines.map { line ->
                                            val box = line.boundingBox
                                            OcrTextBlock(
                                                ((box?.top ?: 0) / scale).toInt(),
                                                ((box?.bottom ?: 0) / scale).toInt(),
                                                ((box?.left ?: 0) / scale).toInt(),
                                                line.text,
                                            )
                                        }
                                    }
                                } else {
                                    text.textBlocks.map { block ->
                                        val box = block.boundingBox
                                        OcrTextBlock(((box?.top ?: 0) / scale).toInt(), ((box?.bottom ?: 0) / scale).toInt(), ((box?.left ?: 0) / scale).toInt(), block.text)
                                    }
                                }
                            publish(items)
                        }.addOnFailureListener { exception ->
                            Log.e(TAG, "[ERROR] readAllTextBlocks:: ML Kit failed: ${exception.message}")
                            fail()
                        }
                } ?: emptyList<OcrTextBlock>().also { Log.e(TAG, "[ERROR] readAllTextBlocks:: ML Kit timed out.") }
            if (read.isNotEmpty() || lineLevel) return@withEngines read

            val text =
                try {
                    tessBaseAPI.setImage(input)
                    tessBaseAPI.utF8Text ?: ""
                } catch (e: Exception) {
                    Log.e(TAG, "[ERROR] readAllTextBlocks:: Tesseract OCR failed: ${e.message}")
                    ""
                } finally {
                    tessBaseAPI.stop()
                    tessBaseAPI.clear()
                }
            if (text.isBlank()) emptyList() else listOf(OcrTextBlock(0, bitmap.height, 0, text))
        }

    /**
     * Performs OCR on a specific region of a bitmap with optional preprocessing.
     *
     * @param sourceBitmap The source image to analyze.
     * @param x The starting X-coordinate of the region.
     * @param y The starting Y-coordinate of the region.
     * @param width The width of the region.
     * @param height The height of the region.
     * @param useThreshold Whether to apply binary thresholding. Defaults to true.
     * @param useGrayscale Whether to convert to grayscale. Defaults to true.
     * @param scale Scaling factor to apply to the region. Defaults to 1.0.
     * @param ocrEngine The OCR engine to use ("tesseract", "mlkit", "tesseract_digits").
     * @param debugName Optional name for debug image logging.
     * @param thresholdIncrement Amount added to the base binarization threshold; used by the
     *   retryOcrOnMisread ladder. Defaults to 0.
     * @return The detected text, or an empty string if OCR fails.
     */
    fun performOCROnRegion(
        sourceBitmap: Bitmap,
        x: Int,
        y: Int,
        width: Int,
        height: Int,
        useThreshold: Boolean = true,
        useGrayscale: Boolean = true,
        scale: Double = 1.0,
        ocrEngine: String = "tesseract",
        debugName: String = "",
        thresholdIncrement: Double = 0.0,
    ): String {
        // Bitmap.createBitmap throws IllegalArgumentException when the crop is out of bounds, which
        // happens when the caller is on the wrong screen (e.g. shop screen while assuming main, so
        // date-region offsets land outside the bitmap). Returning empty turns the crash into a
        // recoverable OCR miss that the caller retries once screen-state detection re-converges.
        if (x < 0 ||
            y < 0 ||
            width <= 0 ||
            height <= 0 ||
            x + width > sourceBitmap.width ||
            y + height > sourceBitmap.height
        ) {
            MessageLog.w(
                TAG,
                "[WARN] performOCROnRegion:: Invalid crop region for \"$debugName\" - " +
                    "x=$x y=$y w=$width h=$height vs source ${sourceBitmap.width}x${sourceBitmap.height}. " +
                    "Returning empty result instead of crashing. (Caller likely on the wrong screen.)",
            )
            return ""
        }

        // Perform OCR using findText() from ImageUtils. Serialized via ocrLock: findText drives the
        // shared, non-thread-safe Tesseract engine and this runs from parallel training-analysis
        // threads, so unsynchronized concurrent calls double-free the Leptonica Pix (native SIGABRT).
        return withEngines("") {
            findText(
                cropRegion = intArrayOf(x, y, width, height),
                grayscale = useGrayscale,
                thresh = useThreshold,
                threshold = threshold.toDouble() + thresholdIncrement,
                thresholdMax = 255.0,
                scale = scale,
                sourceBitmap = sourceBitmap,
                detectDigitsOnly = ocrEngine == "tesseract_digits",
                debugName = debugName,
            )
        }
    }

    /**
     * Performs OCR on a custom region using a reference point.
     *
     * @param referencePoint The point to base the relative coordinates on.
     * @param offsetX The X-offset from the reference point.
     * @param offsetY The Y-offset from the reference point.
     * @param width The width of the region.
     * @param height The height of the region.
     * @param useThreshold Whether to apply binary thresholding. Defaults to true.
     * @param useGrayscale Whether to convert to grayscale. Defaults to true.
     * @param scale The scaling factor to apply. Defaults to 1.0.
     * @param ocrEngine The OCR engine to use. Defaults to "tesseract".
     * @param debugName Optional name for debug image logging.
     * @param thresholdIncrement Amount added to the base binarization threshold; used by the
     *   retryOcrOnMisread ladder. Defaults to 0.
     * @param sourceBitmap Optional pre-captured frame; when null a fresh screenshot is taken. Pass one
     *   when retrying against a reference point located on an earlier frame.
     * @return The detected text, or an empty string if OCR fails.
     */
    fun performOCRFromReference(
        referencePoint: Point,
        offsetX: Int,
        offsetY: Int,
        width: Int,
        height: Int,
        useThreshold: Boolean = true,
        useGrayscale: Boolean = true,
        scale: Double = 1.0,
        ocrEngine: String = "tesseract",
        debugName: String = "",
        thresholdIncrement: Double = 0.0,
        sourceBitmap: Bitmap? = null,
    ): String {
        val bitmap = sourceBitmap ?: getSourceBitmap()
        val finalX = relX(referencePoint.x, offsetX)
        val finalY = relY(referencePoint.y, offsetY)

        return performOCROnRegion(
            bitmap,
            finalX,
            finalY,
            width,
            height,
            useThreshold,
            useGrayscale,
            scale,
            ocrEngine,
            debugName,
            thresholdIncrement,
        )
    }

    /** Cap on threshold-relaxation steps for [retryOcrOnMisread] - bounds the extra OCR passes a
     * genuinely blank region (e.g. the bot OCR'ing mid screen-transition) can trigger before giving up. */
    private val maxOcrRetrySteps: Int = 8

    /**
     * Re-runs an OCR [attempt] with a progressively relaxed binarization threshold when the first read
     * is unacceptable (e.g. blank, or no digit where one is expected), recovering threshold-sensitive
     * misreads. Each retry adds 5 to the base threshold, capped by [maxOcrRetrySteps] and stopping
     * before the effective threshold reaches 255 (an all-black binarization). Zero extra cost when the
     * first read is already good. Returns the first acceptable result, otherwise the FIRST attempt's
     * result - later attempts use progressively blacker binarizations, so on total failure the earliest
     * read carries the most information.
     *
     * @param isAcceptable predicate deciding whether a result is a good read.
     * @param attempt one OCR pass given the threshold increment to add on top of the base. Only matters
     *   for callers passing useThreshold=true; for colour / no-threshold reads the increment is inert
     *   unless the caller maps it onto another knob (see extractTrainingLevel's colour tolerance).
     */
    fun <T> retryOcrOnMisread(isAcceptable: (T) -> Boolean, attempt: (thresholdIncrement: Double) -> T): T =
        runOcrRetryLadder(threshold, maxOcrRetrySteps, isAcceptable, attempt)

    /**
     * Extract the displayed training level (1-5) from the currently selected training panel.
     *
     * The label appears as "Speed Lvl 4", "Stamina Lvl 2", etc., in white characters on a solid colored
     * background at a fixed offset from the Energy label.
     *
     * @param sourceBitmap The current screenshot.
     * @param energyAnchor The Point returned by `LabelEnergy.find().first` for the same bitmap.
     * @return The parsed level (1-5), or null if OCR or parsing failed.
     */
    fun extractTrainingLevel(sourceBitmap: Bitmap, energyAnchor: Point): Int? {
        val x = relX(energyAnchor.x, -140)
        val y = relY(energyAnchor.y, 65)
        val width = relWidth(240)
        val height = relHeight(40)
        val levelPattern = Regex("""Lvl\s*([1-5])""", RegexOption.IGNORE_CASE)
        // Colour read, so the ladder's threshold increment maps onto the colour tolerance instead:
        // each retry widens the white-match window. A missed read here silently drops the Year-2+
        // training-level weighting for the facility.
        val rawText =
            retryOcrOnMisread(isAcceptable = { levelPattern.containsMatchIn(it) }) { thresholdIncrement ->
                findTextByColor(
                    sourceBitmap = sourceBitmap,
                    x = x,
                    y = y,
                    width = width,
                    height = height,
                    targetR = 255,
                    targetG = 255,
                    targetB = 255,
                    tolerance = 30 + thresholdIncrement.toInt(),
                    scale = 2.0,
                    debugName = "trainingLevel",
                )
            }
        if (rawText.isEmpty()) return null
        val match = levelPattern.find(rawText) ?: return null
        return match.groupValues.getOrNull(1)?.toIntOrNull()
    }

    // //////////////////////////////////////////////////////////////////////////////////////////////////
    // //////////////////////////////////////////////////////////////////////////////////////////////////
    // Misc Helper Functions

    /**
     * Saves a bitmap for debugging purposes.
     *
     * @param bitmap The bitmap to save. If null, a new screenshot is taken.
     * @param filename The name of the file to save (without extension).
     * @param fullRes Whether to save at full JPEG quality (100). Defaults to false.
     */
    fun saveBitmap(bitmap: Bitmap? = null, filename: String, fullRes: Boolean = false) {
        val bitmap = bitmap ?: getSourceBitmap()
        val tempImage = Mat()
        Utils.bitmapToMat(bitmap, tempImage)
        if (fullRes) {
            val params = MatOfInt(Imgcodecs.IMWRITE_JPEG_QUALITY, 100)
            Imgcodecs.imwrite("$matchFilePath/$filename.png", tempImage, params)
            params.release()
        } else {
            Imgcodecs.imwrite("$matchFilePath/$filename.png", tempImage)
        }
        tempImage.release()
    }

    /**
     * Fixture capture: saves the current frame plus a JSON sidecar describing what the bot
     * read or decided, under matchFilePath/fixtures, to build an offline replay-test corpus. No-ops
     * unless this is a debug build or the Debug Mode setting is on, and swallows every error - a
     * capture must never interrupt an unattended run. Uses android.util.Log (not MessageLog) so a
     * failure here can never touch the logging lock.
     *
     * @param trigger Short label for the capture point; also the filename prefix (e.g. "unknown_t42").
     * @param bitmap The frame to save. If null, a fresh screenshot is taken.
     * @param sidecar Key/value state to record alongside the frame (turn, stats, what was read, etc.).
     */
    fun saveFixture(trigger: String, bitmap: Bitmap?, sidecar: Map<String, Any?>) {
        if (!com.steve1316.uma_android_automation.BuildConfig.DEBUG && !debugMode) return
        try {
            val frame = bitmap ?: getSourceBitmap()
            val dir = java.io.File("$matchFilePath/fixtures")
            dir.mkdirs()
            // Cap the corpus: every capture is a full-frame PNG, and with Debug Mode reachable in
            // release a long queue session would otherwise fill the device.
            if ((dir.listFiles()?.size ?: 0) >= 500) return
            val base = "${trigger}_${System.currentTimeMillis()}_${Random.nextInt(1000)}"
            java.io.FileOutputStream(java.io.File(dir, "$base.png")).use { out ->
                frame.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
            val json = org.json.JSONObject()
            json.put("trigger", trigger)
            for ((key, value) in sidecar) {
                json.put(key, value ?: org.json.JSONObject.NULL)
            }
            java.io.File(dir, "$base.json").writeText(json.toString(2))
        } catch (t: Throwable) {
            Log.w("FixtureCapture", "fixture capture failed (non-fatal): ${t.message}")
        }
    }

    /**
     * Draws bounding boxes on a bitmap and saves it as a debug image.
     *
     * @param bitmap The source bitmap to draw on.
     * @param bboxes The list of bounding boxes to visualize.
     * @param filename The output filename.
     */
    fun saveDebugImageWithBboxes(bitmap: Bitmap, bboxes: List<BoundingBox>, filename: String) {
        val mat = Mat()
        Utils.bitmapToMat(bitmap, mat)

        for (bbox in bboxes) {
            val pt1 = Point(bbox.x.toDouble(), bbox.y.toDouble())
            val pt2 = Point((bbox.x + bbox.w).toDouble(), (bbox.y + bbox.h).toDouble())
            // Draw a green rectangle.
            Imgproc.rectangle(mat, pt1, pt2, Scalar(0.0, 255.0, 0.0), 5)
        }

        Imgcodecs.imwrite("$matchFilePath/$filename.png", mat)
        mat.release()
    }

    /**
     * Saves a cropped portion of a bitmap for debugging.
     *
     * @param bitmap The bitmap to crop and save. If null, a new screenshot is taken.
     * @param filename The output filename.
     * @param bbox The region to crop.
     */
    fun saveBitmapWithBbox(bitmap: Bitmap? = null, filename: String, bbox: BoundingBox) {
        val bitmap = bitmap ?: getSourceBitmap()
        val croppedBitmap = createSafeBitmap(bitmap, bbox.x, bbox.y, bbox.w, bbox.h, "saveBitmapWithBbox(filename=$filename, bbox=$bbox)")
        saveBitmap(bitmap = croppedBitmap, filename = filename)
    }

    /**
     * Crops a bitmap to the specified bounding box.
     *
     * This is a wrapper around [ImageUtils.createSafeBitmap].
     *
     * @param sourceBitmap The bitmap to crop.
     * @param bbox The bounding box defining the crop region.
     * @param context Debugging context string for error logging.
     * @return The cropped bitmap, or null if cropping fails.
     */
    fun createSafeBitmap(sourceBitmap: Bitmap, bbox: BoundingBox, context: String): Bitmap? {
        return createSafeBitmap(sourceBitmap, bbox.x, bbox.y, bbox.w, bbox.h, context)
    }

    /**
     * Captures a screenshot of the specified region.
     *
     * This is a wrapper around [ImageUtils.getRegionBitmap].
     *
     * @param bbox The bounding box defining the screenshot region.
     * @return The captured bitmap region.
     */
    fun getRegionBitmap(bbox: BoundingBox): Bitmap {
        return getRegionBitmap(x = bbox.x, y = bbox.y, w = bbox.w, h = bbox.h)
    }

    /**
     * Compares two bitmaps using Structural Similarity Index (SSIM).
     *
     * @param bitmap1 The first bitmap for comparison.
     * @param bitmap2 The bitmap to compare against.
     * @return Similarity score between 0.0 and 1.0 with higher values indicating greater similarity.
     */
    fun compareBitmapsSSIM(bitmap1: Bitmap, bitmap2: Bitmap): Double {
        // Ensure bitmaps are same size for SSIM comparison.
        if (bitmap1.width != bitmap2.width || bitmap1.height != bitmap2.height) {
            return 0.0
        }

        val mat1 = Mat()
        val mat2 = Mat()
        Utils.bitmapToMat(bitmap1, mat1)
        Utils.bitmapToMat(bitmap2, mat2)

        val grayMat1 = Mat()
        val grayMat2 = Mat()
        Imgproc.cvtColor(mat1, grayMat1, Imgproc.COLOR_BGR2GRAY)
        Imgproc.cvtColor(mat2, grayMat2, Imgproc.COLOR_BGR2GRAY)

        // No SSIM in the core Java/Kotlin bindings, so this uses a simplified pixel difference
        // instead of true SSIM.

        val diff = Mat()
        Core.absdiff(grayMat1, grayMat2, diff)
        val nonZeroPixels = Core.countNonZero(diff)

        val totalPixels = grayMat1.rows() * grayMat1.cols()
        val similarityScore = 1.0 - (nonZeroPixels.toDouble() / totalPixels.toDouble())

        // A score near 1.0 means very similar.

        mat1.release()
        mat2.release()
        grayMat1.release()
        grayMat2.release()
        diff.release()

        return similarityScore
    }

    /**
     * Converts Convex Hull indices to actual points.
     *
     * @param contour The contour to apply this translation to.
     * @param hullIndices The indices to convert.
     * @return The [MatOfPoint] containing the converted points.
     */
    private fun getHullFromIndices(contour: MatOfPoint, hullIndices: MatOfInt): MatOfPoint {
        val points = contour.toArray()
        val hullPoints = hullIndices.toArray().map { points[it] }
        return MatOfPoint(*hullPoints.toTypedArray())
    }

    /**
     * Detects rectangles with rounded corners on the screen.
     *
     * @param bitmap Optional bitmap to analyze. If null, a screenshot is used.
     * @param region Optional bounding box to limit detection area.
     * @param minArea Minimum area for detected rectangles.
     * @param maxArea Maximum area for detected rectangles.
     * @param blurSize Gaussian blur kernel size (positive odd integer). Defaults to 5.
     * @param epsilonScalar Precision factor for shape approximation. Defaults to 0.02.
     * @param cannyLowerThreshold Lower threshold for Canny edge detection.
     * @param cannyUpperThreshold Upper threshold for Canny edge detection.
     * @param bUseAdaptiveThreshold Whether to use adaptive thresholding instead of Canny.
     * @param adaptiveThresholdBlockSize Neighborhood size for adaptive thresholding.
     * @param adaptiveThresholdConstant Constant subtracted from adaptive threshold mean.
     * @return A list of BoundingBox objects for detected rectangles, sorted by Y-position.
     */
    fun detectRoundedRectangles(
        bitmap: Bitmap? = null,
        region: BoundingBox? = null,
        minArea: Int? = null,
        maxArea: Int? = null,
        blurSize: Int = 5,
        epsilonScalar: Double = 0.02,
        cannyLowerThreshold: Int = 30,
        cannyUpperThreshold: Int = 50,
        bUseAdaptiveThreshold: Boolean = false,
        adaptiveThresholdBlockSize: Int = 11,
        adaptiveThresholdConstant: Double = 2.0,
    ): List<BoundingBox> {
        val bitmap: Bitmap =
            if (region == null) {
                bitmap ?: getSourceBitmap()
            } else if (bitmap == null) {
                createSafeBitmap(
                    getSourceBitmap(),
                    region,
                    "detectRoundedRectangles",
                )!!
            } else {
                createSafeBitmap(bitmap, region, "detectRoundedRectangles") ?: getSourceBitmap()
            }

        // Input sanitization

        val cannyLowerThreshold: Double = cannyLowerThreshold.coerceIn(0, 255).toDouble()
        val cannyUpperThreshold: Double = cannyUpperThreshold.coerceIn(0, 255).toDouble()

        val screenArea: Int = displayWidth * displayHeight
        val minArea: Int = (minArea ?: 0).coerceIn(0, screenArea)
        val maxArea: Int = (maxArea ?: screenArea).coerceIn(minArea, screenArea)

        if (minArea > maxArea) {
            throw IllegalArgumentException("minArea ($minArea) > maxArea ($maxArea)")
        }

        if (blurSize <= 0 || blurSize % 2 == 0) {
            throw IllegalArgumentException("blurSize must be a positive odd integer. Got: $blurSize.")
        }

        val blurKernel = Size(blurSize.toDouble(), blurSize.toDouble())

        val result: MutableList<BoundingBox> = mutableListOf()

        val srcImage = Mat()
        Utils.bitmapToMat(bitmap, srcImage)

        val image = Mat()
        Imgproc.cvtColor(srcImage, image, Imgproc.COLOR_RGB2GRAY)
        Imgproc.GaussianBlur(image, image, blurKernel, 0.0)
        if (bUseAdaptiveThreshold) {
            Imgproc.adaptiveThreshold(
                image,
                image,
                255.0, // maxValue
                Imgproc.ADAPTIVE_THRESH_GAUSSIAN_C,
                Imgproc.THRESH_BINARY_INV,
                adaptiveThresholdBlockSize, // blockSize (must be odd)
                adaptiveThresholdConstant, // C (constant to subtract)
            )
        } else {
            Imgproc.Canny(
                image,
                image,
                cannyLowerThreshold,
                cannyUpperThreshold,
                3,
                false,
            )
        }

        if (debugMode) {
            val resultBitmap = createBitmap(image.cols(), image.rows())
            Utils.matToBitmap(image, resultBitmap)
            saveBitmap(resultBitmap, "detectRoundedRectangles_canny", fullRes = true)
        }

        val contours: MutableList<MatOfPoint> = mutableListOf()
        val hierarchy = Mat()
        Imgproc.findContours(
            image,
            contours,
            hierarchy,
            Imgproc.RETR_EXTERNAL,
            Imgproc.CHAIN_APPROX_SIMPLE,
        )

        for (cnt in contours) {
            val area = Imgproc.contourArea(cnt)

            // Filter out contours with invalid areas.
            if (area < minArea || area > maxArea) {
                continue
            }

            // Use convex hull to ignore rounded corners.
            val hullPoints = MatOfInt()
            Imgproc.convexHull(cnt, hullPoints)
            // Convert hull indices back to MatOfPoint.
            val hullContour = getHullFromIndices(cnt, hullPoints)

            // Approximate shape.
            val approx = MatOfPoint2f()
            val cnt2f = MatOfPoint2f(*hullContour.toArray())
            val peri = Imgproc.arcLength(cnt2f, true)
            Imgproc.approxPolyDP(cnt2f, approx, epsilonScalar * peri, true)

            // Check for four vertices.
            if (approx.total() == 4L) {
                val rect = Imgproc.boundingRect(cnt)
                if (debugMode) {
                    Imgproc.rectangle(srcImage, rect.tl(), rect.br(), Scalar(0.0, 255.0, 0.0), 2)
                }
                result.add(BoundingBox(rect.x, rect.y, rect.width, rect.height))
            }

            // Free memory for each mat.
            hullPoints.release()
            hullContour.release()
            approx.release()
            cnt2f.release()
        }

        if (debugMode) {
            val resultBitmap = createBitmap(srcImage.cols(), srcImage.rows())
            Imgproc.cvtColor(srcImage, srcImage, Imgproc.COLOR_BGR2RGB)
            Utils.matToBitmap(srcImage, resultBitmap)
            saveBitmap(resultBitmap, "detectRoundedRectangles", fullRes = true)
        }

        // Free memory for each mat.
        contours.forEach { it.release() }
        contours.clear()
        hierarchy.release()
        image.release()
        srcImage.release()

        return result.toList()
    }

    /**
     * Robustly detects generic rectangles on the screen.
     *
     * Useful for detecting items against a uniform background using flood fill.
     *
     * @param bitmap Optional bitmap to analyze. If null, a screenshot is used.
     * @param region Optional bounding box to limit detection area.
     * @param minArea Minimum area for detected rectangles.
     * @param maxArea Maximum area for detected rectangles.
     * @param blurSize Gaussian blur kernel size (positive odd integer). Defaults to 7.
     * @param epsilonScalar Precision factor for shape approximation. Defaults to 0.02.
     * @param fillSeedPoint Seed point for the flood fill background removal.
     * @param fillLoDiffValue Lower difference threshold for flood fill.
     * @param fillUpDiffValue Upper difference threshold for flood fill.
     * @param morphKernelSize Kernel size for morphology operations.
     * @param bIgnoreOverflowYAxis Whether to ignore rectangles overflowing the Y-axis.
     * @param bIgnoreOverflowXAxis Whether to ignore rectangles overflowing the X-axis.
     * @return A list of BoundingBox objects for detected rectangles, sorted by Y-position.
     */
    fun detectRectanglesGeneric(
        bitmap: Bitmap? = null,
        region: BoundingBox? = null,
        minArea: Int? = null,
        maxArea: Int? = null,
        blurSize: Int = 7,
        epsilonScalar: Double = 0.02,
        fillSeedPoint: Point = Point(10.0, 10.0),
        fillLoDiffValue: Int = 1,
        fillUpDiffValue: Int = 1,
        morphKernelSize: Int = 100,
        bIgnoreOverflowYAxis: Boolean = true,
        bIgnoreOverflowXAxis: Boolean = true,
    ): List<BoundingBox> {
        val bitmap: Bitmap =
            if (region == null) {
                bitmap ?: getSourceBitmap()
            } else if (bitmap == null) {
                createSafeBitmap(
                    getSourceBitmap(),
                    region,
                    "detectRectanglesGeneric",
                )!!
            } else {
                createSafeBitmap(bitmap, region, "detectRectanglesGeneric") ?: getSourceBitmap()
            }

        // Input sanitization

        val screenArea: Int = displayWidth * displayHeight
        val minArea: Int = (minArea ?: 0).coerceIn(0, screenArea)
        val maxArea: Int = (maxArea ?: screenArea).coerceIn(minArea, screenArea)

        if (minArea > maxArea) {
            throw IllegalArgumentException("minArea ($minArea) > maxArea ($maxArea)")
        }

        if (blurSize <= 0 || blurSize % 2 == 0) {
            throw IllegalArgumentException("blurSize must be a positive odd integer. Got: $blurSize.")
        }

        val blurKernel = Size(blurSize.toDouble(), blurSize.toDouble())

        val fillLoDiffValue: Int = fillLoDiffValue.coerceIn(0, 255)
        val loDiff = Scalar(fillLoDiffValue.toDouble(), fillLoDiffValue.toDouble(), fillLoDiffValue.toDouble())

        val fillUpDiffValue: Int = fillUpDiffValue.coerceIn(0, 255)
        val upDiff = Scalar(fillUpDiffValue.toDouble(), fillUpDiffValue.toDouble(), fillUpDiffValue.toDouble())

        val morphKernelSize: Int = morphKernelSize.coerceIn(0, 250)
        val morphKernel =
            Imgproc.getStructuringElement(
                Imgproc.MORPH_RECT,
                Size(morphKernelSize.toDouble(), morphKernelSize.toDouble()),
            )

        val result: MutableList<BoundingBox> = mutableListOf()

        val srcImage = Mat()
        Utils.bitmapToMat(bitmap, srcImage)

        val image = Mat()
        Imgproc.cvtColor(srcImage, image, Imgproc.COLOR_RGB2GRAY)
        Imgproc.GaussianBlur(image, image, blurKernel, 0.0)

        val rect = Rect()
        val fillColor = Scalar(0.0, 0.0, 0.0)
        Imgproc.floodFill(
            image,
            Mat(),
            fillSeedPoint,
            fillColor,
            rect,
            loDiff,
            upDiff,
        )

        if (debugMode) {
            val resultBitmap = createBitmap(image.cols(), image.rows())
            Utils.matToBitmap(image, resultBitmap)
            saveBitmap(resultBitmap, "detectRectanglesGeneric_floodFill", fullRes = true)
        }

        // Set all non-black pixels to white.
        val blackMask = Mat()
        Core.compare(image, fillColor, blackMask, Core.CMP_EQ)
        val nonBlackMask = Mat()
        Core.bitwise_not(blackMask, nonBlackMask)
        image.setTo(Scalar(255.0, 255.0, 255.0), nonBlackMask)
        blackMask.release()
        nonBlackMask.release()

        if (debugMode) {
            val resultBitmap = createBitmap(image.cols(), image.rows())
            Utils.matToBitmap(image, resultBitmap)
            saveBitmap(resultBitmap, "detectRectanglesGeneric_masked", fullRes = true)
        }

        Imgproc.morphologyEx(image, image, Imgproc.MORPH_OPEN, morphKernel)

        if (debugMode) {
            val resultBitmap = createBitmap(image.cols(), image.rows())
            Utils.matToBitmap(image, resultBitmap)
            saveBitmap(resultBitmap, "detectRectanglesGeneric_opened", fullRes = true)
        }

        // Invert binary image.
        // Core.bitwise_not(image, image)

        val contours: MutableList<MatOfPoint> = mutableListOf()
        val hierarchy = Mat()
        Imgproc.findContours(
            image,
            contours,
            hierarchy,
            Imgproc.RETR_EXTERNAL,
            Imgproc.CHAIN_APPROX_SIMPLE,
        )

        for (cnt in contours) {
            val area = Imgproc.contourArea(cnt)

            // Filter out contours with invalid areas.
            if (area < minArea || area > maxArea) {
                continue
            }

            // Use convex hull to ignore rounded corners.
            val hullPoints = MatOfInt()
            Imgproc.convexHull(cnt, hullPoints)
            // Convert hull indices back to MatOfPoint
            val hullContour = getHullFromIndices(cnt, hullPoints)

            // Approximate shape.
            val approx = MatOfPoint2f()
            val cnt2f = MatOfPoint2f(*hullContour.toArray())
            val peri = Imgproc.arcLength(cnt2f, true)
            Imgproc.approxPolyDP(cnt2f, approx, epsilonScalar * peri, true)

            // Check for four vertices.
            if (approx.total() == 4L) {
                val rect = Imgproc.boundingRect(cnt)

                // Do not include any rects that are touching the bounding region.
                if (bIgnoreOverflowYAxis) {
                    if (rect.y <= 0 || rect.y + rect.height >= bitmap.height - 1) {
                        continue
                    }
                }

                if (bIgnoreOverflowXAxis) {
                    if (rect.x <= 0 || rect.x + rect.width >= bitmap.width - 1) {
                        continue
                    }
                }

                if (debugMode) {
                    Imgproc.rectangle(srcImage, rect.tl(), rect.br(), Scalar(0.0, 255.0, 0.0), 2)
                }
                result.add(BoundingBox(rect.x, rect.y, rect.width, rect.height))
            }

            // Free memory for each mat.
            hullPoints.release()
            hullContour.release()
            approx.release()
            cnt2f.release()
        }

        if (debugMode) {
            val resultBitmap = createBitmap(srcImage.cols(), srcImage.rows())
            Imgproc.cvtColor(srcImage, srcImage, Imgproc.COLOR_BGR2RGB)
            Utils.matToBitmap(srcImage, resultBitmap)
            saveBitmap(resultBitmap, "detectRectanglesGeneric_result", fullRes = true)
        }

        // Free memory for each mat.
        contours.forEach { it.release() }
        contours.clear()
        hierarchy.release()
        image.release()
        srcImage.release()

        return result.toList()
    }

    /**
     * Converts an RGB hex string to an HSV Scalar.
     *
     * Supports colors in "#RRGGBB" format.
     *
     * @return An OpenCV Scalar containing HSV values (H: 0-179, S: 0-255, V: 0-255).
     */
    fun String.hexRGBToHSVScalar(): Scalar {
        val colorInt = Color.parseColor(this)
        val r = Color.red(colorInt)
        val g = Color.green(colorInt)
        val b = Color.blue(colorInt)

        val bgrColor = Scalar(b.toDouble(), g.toDouble(), r.toDouble())

        val bgrMat = Mat(1, 1, CvType.CV_8UC3, bgrColor)
        val hsvMat = Mat()

        Imgproc.cvtColor(bgrMat, hsvMat, Imgproc.COLOR_BGR2HSV)
        val res = Scalar(hsvMat.get(0, 0))

        bgrMat.release()
        hsvMat.release()

        return res
    }

    /**
     * Converts standardized HSV ranges to OpenCV's internal range.
     *
     * Normalizes H (0-360) to 0-179, and S/V (0-100) to 0-255.
     *
     * @param h The standardized hue value (0-360).
     * @param s The standardized saturation value (0-100).
     * @param v The standardized value/brightness value (0-100).
     * @return An HSV Scalar optimized for OpenCV processing.
     */
    fun standardHsvToOpenCvHsvScalar(h: Int, s: Int, v: Int): Scalar {
        val newH: Int = (h / 2.0).toInt().coerceIn(0, 179)
        val newS: Int = ((s / 100.0) * 255.0).toInt().coerceIn(0, 255)
        val newV: Int = ((v / 100.0) * 255.0).toInt().coerceIn(0, 255)

        return Scalar(newH.toDouble(), newS.toDouble(), newV.toDouble())
    }

    /**
     * Detects a scrollbar and its thumb on the screen.
     *
     * @param bitmap Optional bitmap to analyze. If null, a screenshot is used.
     * @param region Optional bounding box to limit detection area.
     * @param minArea Minimum area for detected components.
     * @param maxArea Maximum area for detected components.
     * @param morphCloseKernelSize Kernel size for morphology operations.
     * @return A pair containing the scrollbar's full [BoundingBox] and its thumb's [BoundingBox].
     */
    fun detectScrollBar(bitmap: Bitmap? = null, region: BoundingBox? = null, minArea: Int? = null, maxArea: Int? = null, morphCloseKernelSize: Int = 10): Pair<BoundingBox?, BoundingBox?> {
        val bitmap: Bitmap =
            if (region == null) {
                bitmap ?: getSourceBitmap()
            } else if (bitmap == null) {
                createSafeBitmap(
                    getSourceBitmap(),
                    region,
                    "detectScrollBar",
                )!!
            } else {
                // Crop failure must bail, not fall back to the full frame: the caller re-adds the region
                // origin onto our result, so a full-frame bbox would get double-offset into garbage coords.
                createSafeBitmap(bitmap, region, "detectScrollBar") ?: return Pair(null, null)
            }

        // Input sanitization

        val screenArea: Int = displayWidth * displayHeight
        val minArea: Int = (minArea ?: 0).coerceIn(0, screenArea)
        val maxArea: Int = (maxArea ?: screenArea).coerceIn(minArea, screenArea)

        if (minArea > maxArea) {
            throw IllegalArgumentException("minArea ($minArea) > maxArea ($maxArea)")
        }

        val morphCloseKernelSize: Int = morphCloseKernelSize.coerceIn(0, 250)
        val morphCloseKernel =
            Imgproc.getStructuringElement(
                Imgproc.MORPH_RECT,
                Size(morphCloseKernelSize.toDouble(), morphCloseKernelSize.toDouble()),
            )

        val morphOpenKernel = Imgproc.getStructuringElement(Imgproc.MORPH_RECT, Size(5.0, 5.0))

        val srcImage = Mat()
        Utils.bitmapToMat(bitmap, srcImage)

        val hsvImage = Mat()
        Imgproc.cvtColor(srcImage, hsvImage, Imgproc.COLOR_RGB2HSV)

        if (debugMode) {
            val resultBitmap = createBitmap(hsvImage.cols(), hsvImage.rows())
            Utils.matToBitmap(hsvImage, resultBitmap)
            saveBitmap(resultBitmap, "detectScrollBar_hsvImage", fullRes = true)
        }

        // The rail and the thumb are both near-greys, and hue on a near-grey is numerically unstable - it is a ratio over a channel spread of only 10-22, so a single unit of difference swings it
        // by several degrees. The old windows pinned hue to a 2-degree band and pinned saturation and value to the exact values one device produced, leaving ZERO margin: the rail measured H=126
        // S=12 V=219 against a window of H[125..126] S[10..12] V[216..219], sitting on the upper edge of all three. Any device rendering a single unit higher - a wide-gamut panel, a night-light
        // filter, vendor colour processing - lost the scrollbar entirely, which is why detection worked for some users and not others on identical screen sizes.
        //
        // So hue is dropped: it carries no information here. Value does the work instead, and it separates all three things cleanly - the panel behind the scrollbar is near-white (measured V=241
        // and V=249), the rail sits at V=219 and the thumb at V=142, so the two windows below are disjoint from each other and from the backdrop. Saturation is left wide open on purpose: it is as
        // unstable as hue on a near-grey (the rail's brightest channel is its blue one, so a blue-reducing night filter collapses its channel spread and its saturation with it), so pinning it would
        // just reintroduce the same cliff on a different axis. Shape is what rejects anything else that happens to be this bright - see detectFromMask.
        val thumbColorRange: Pair<Scalar, Scalar> =
            Pair(
                Scalar(0.0, 25.0, 115.0), // approx #787388, measured H=127 S=40 V=142
                Scalar(179.0, 60.0, 170.0),
            )

        val barColorRange: Pair<Scalar, Scalar> =
            Pair(
                Scalar(0.0, 5.0, 205.0), // approx #d3d1db, measured H=126 S=12 V=219
                Scalar(179.0, 70.0, 232.0),
            )

        val combinedColorRange: List<Pair<Scalar, Scalar>> =
            listOf(
                thumbColorRange,
                barColorRange,
            )

        /**
         * Generates a mask from an HSV image using the given color range.
         *
         * @param hsvImage The HSV image used to generate the mask.
         * @param colorRanges A list of pairs of RGB hex color strings. The first item in each pair is the lower bound and the second item is the upper bound. Colors within this range in [hsvImage]
         *    will be masked.
         * @return The generated mask Mat. Make sure to release this Mat when done.
         */
        fun extractMask(hsvImage: Mat, colorRanges: List<Pair<Scalar, Scalar>>): Mat {
            val mask = Mat.zeros(hsvImage.size(), CvType.CV_8UC1)
            for ((lower, upper) in colorRanges) {
                val tmpMask = Mat()
                Core.inRange(hsvImage, lower, upper, tmpMask)
                Core.bitwise_or(mask, tmpMask, mask)
                tmpMask.release()
            }

            Imgproc.morphologyEx(mask, mask, Imgproc.MORPH_OPEN, morphOpenKernel)
            Imgproc.morphologyEx(mask, mask, Imgproc.MORPH_CLOSE, morphCloseKernel)
            return mask
        }

        val barMask: Mat =
            extractMask(
                hsvImage,
                combinedColorRange,
            )
        if (debugMode) {
            val resultBitmap = createBitmap(barMask.cols(), barMask.rows())
            Utils.matToBitmap(barMask, resultBitmap)
            saveBitmap(resultBitmap, "detectScrollBar_barMask", fullRes = true)
        }

        val thumbMask: Mat =
            extractMask(
                hsvImage,
                listOf(thumbColorRange),
            )
        if (debugMode) {
            val resultBitmap = createBitmap(thumbMask.cols(), thumbMask.rows())
            Utils.matToBitmap(thumbMask, resultBitmap)
            saveBitmap(resultBitmap, "detectScrollBar_thumbMask", fullRes = true)
        }

        /**
         * Detects part of a scrollbar in the given mask.
         *
         * @param mask The masked image to find a scrollbar within.
         * @param minArea The smallest area allowed for the scrollbar.
         * @param maxArea The largest area allowed for the scrollbar.
         * @param debugString String used for debugging and saving debug images.
         * @return The BoundingBox of the detected scrollbar on success. Otherwise, null.
         */
        fun detectFromMask(mask: Mat, minArea: Int, maxArea: Int, debugString: String = ""): BoundingBox? {
            val debugImage = Mat()
            Utils.bitmapToMat(bitmap, debugImage)

            val contours: MutableList<MatOfPoint> = mutableListOf()
            val hierarchy = Mat()
            Imgproc.findContours(
                mask,
                contours,
                hierarchy,
                Imgproc.RETR_EXTERNAL,
                Imgproc.CHAIN_APPROX_SIMPLE,
            )

            val result: MutableList<Pair<BoundingBox, Double>> = mutableListOf()
            for (cnt in contours) {
                val area = Imgproc.contourArea(cnt)

                // Filter out contours with invalid areas.
                if (area < minArea || area > maxArea) {
                    continue
                }

                val rect = Imgproc.boundingRect(cnt)

                // With hue and saturation deliberately unconstrained, this shape gate is what stops a pale badge or a rounded card corner from being returned as the bar. See isPlausibleScrollBarShape.
                if (!isPlausibleScrollBarShape(rect.width, rect.height)) {
                    continue
                }

                // Do not include any rects that are touching the bounding region.
                if (rect.x <= 0 ||
                    rect.y <= 0 ||
                    rect.x + rect.width >= bitmap.width - 1 ||
                    rect.y + rect.height >= bitmap.height - 1
                ) {
                    continue
                }

                if (debugMode) {
                    Imgproc.rectangle(debugImage, rect.tl(), rect.br(), Scalar(0.0, 255.0, 0.0), 2)
                }

                result.add(
                    Pair(
                        BoundingBox(rect.x, rect.y, rect.width, rect.height),
                        area,
                    ),
                )
            }

            if (debugMode) {
                val resultBitmap = createBitmap(debugImage.cols(), debugImage.rows())
                Imgproc.cvtColor(debugImage, debugImage, Imgproc.COLOR_BGR2RGB)
                Utils.matToBitmap(debugImage, resultBitmap)
                saveBitmap(resultBitmap, "detectScrollBar_$debugString", fullRes = true)
            }

            contours.forEach { it.release() }
            contours.clear()
            hierarchy.release()
            debugImage.release()

            return result.maxByOrNull { it.second }?.first
        }

        val bboxBar: BoundingBox? =
            detectFromMask(
                barMask,
                minArea = minArea,
                maxArea = maxArea,
                debugString = "bar",
            )
        if (bboxBar == null && debugMode) {
            MessageLog.i(TAG, "[INFO] No scrollbar detected.")
            val resultBitmap = createBitmap(srcImage.cols(), srcImage.rows())
            Imgproc.cvtColor(srcImage, srcImage, Imgproc.COLOR_BGR2RGB)
            Utils.matToBitmap(srcImage, resultBitmap)
            saveBitmap(resultBitmap, "detectScrollBar_FAILED", fullRes = true)
        }

        val bboxThumb: BoundingBox? =
            detectFromMask(
                thumbMask,
                minArea = 100,
                maxArea = maxArea,
                debugString = "thumb",
            )
        if (bboxThumb == null && debugMode) {
            MessageLog.i(TAG, "[INFO] No scrollbar thumb detected.")
            val resultBitmap = createBitmap(srcImage.cols(), srcImage.rows())
            Imgproc.cvtColor(srcImage, srcImage, Imgproc.COLOR_BGR2RGB)
            Utils.matToBitmap(srcImage, resultBitmap)
            saveBitmap(resultBitmap, "detectScrollBar_thumb_FAILED", fullRes = true)
        }

        // Free memory for each mat.
        barMask.release()
        thumbMask.release()
        hsvImage.release()
        srcImage.release()
        morphOpenKernel.release()
        morphCloseKernel.release()

        if (debugMode) {
            MessageLog.d(TAG, "[DEBUG] detectScrollBar:: Results: bboxBar=$bboxBar, bboxThumb=$bboxThumb")
        }
        return Pair(bboxBar, bboxThumb)
    }

    /**
     * Reads the recreation "Event Progress" chain position by segmenting the chevron row to the right of the [LabelEventProgress] pill.
     * Each outing is one chevron: a filled (blue) chevron is completed and a hollow (gray) one is pending, giving `(completed, total)`
     * (e.g. one blue before four gray -> `1/5`). Works for chevron-only group/pal cards that display no "X/Y" text.
     */
    fun countEventProgressChevrons(sourceBitmap: Bitmap? = null): Pair<Int, Int>? {
        val currentBitmap = sourceBitmap ?: getSourceBitmap()
        val pill = LabelEventProgress.findImageWithBitmap(this, sourceBitmap = currentBitmap)
        if (pill == null) {
            MessageLog.w(TAG, "[WARN] countEventProgressChevrons:: Could not find the Event Progress pill. Falling back to X/Y OCR or per-run counter.")
            return null
        }
        val pillTemplate = LabelEventProgress.template.getBitmap(this)
        if (pillTemplate == null) {
            MessageLog.w(TAG, "[WARN] countEventProgressChevrons:: Could not load the Event Progress template. Falling back to X/Y OCR or per-run counter.")
            return null
        }

        val rowStartX = relX(0.0, (pill.x + pillTemplate.width / 2.0).toInt() + 12).coerceIn(0, (currentBitmap.width - 1).coerceAtLeast(0))
        val rowStartY = relY(pill.y, -40).coerceAtLeast(0)
        val rowHeight = relHeight(80)
        var rowEndX = minOf(currentBitmap.width - relWidth(96), rowStartX + relWidth(520))
        val openIcon = IconRecreationDateOpen.findImageWithBitmap(this, sourceBitmap = currentBitmap)
        if (openIcon != null && abs(openIcon.y - pill.y) <= relHeight(96)) {
            val openTemplate = IconRecreationDateOpen.template.getBitmap(this)
            if (openTemplate != null) {
                val openLeft = relX(0.0, (openIcon.x - openTemplate.width / 2.0).toInt() - 8)
                if (openLeft > rowStartX) {
                    rowEndX = minOf(rowEndX, openLeft)
                }
            }
        }
        val rowWidth = rowEndX - rowStartX
        if (rowWidth < relWidth(28)) return null

        val rowBitmap = createSafeBitmap(currentBitmap, rowStartX, rowStartY, rowWidth, rowHeight, "countEventProgressChevrons") ?: return null

        val blueLower = Scalar(90.0, 80.0, 80.0)
        val blueUpper = Scalar(125.0, 255.0, 255.0)
        val minColumnPixels = 5
        val minRunWidth = relWidth(28)
        val maxRunWidth = relWidth(96)

        val rgbaMat = Mat()
        val rgbMat = Mat()
        val hsvMat = Mat()
        val chevronMask = Mat()
        val blueMask = Mat()
        val chevronColumns = Mat()
        val blueColumns = Mat()
        val sums: IntArray
        val blueSums: IntArray
        try {
            if (debugMode) {
                saveBitmap(bitmap = rowBitmap, filename = "debug_eventProgressRow", fullRes = true)
            }
            Utils.bitmapToMat(rowBitmap, rgbaMat)
            Imgproc.cvtColor(rgbaMat, rgbMat, Imgproc.COLOR_RGBA2RGB)
            Imgproc.cvtColor(rgbMat, hsvMat, Imgproc.COLOR_RGB2HSV)
            Core.inRange(hsvMat, Scalar(0.0, 0.0, 95.0), Scalar(179.0, 50.0, 225.0), chevronMask)
            Core.inRange(hsvMat, blueLower, blueUpper, blueMask)
            Core.bitwise_or(chevronMask, blueMask, chevronMask)

            Core.reduce(chevronMask, chevronColumns, 0, Core.REDUCE_SUM, CvType.CV_32S)
            sums = IntArray(chevronMask.cols()).also { chevronColumns.get(0, 0, it) }
            Core.reduce(blueMask, blueColumns, 0, Core.REDUCE_SUM, CvType.CV_32S)
            blueSums = IntArray(blueMask.cols()).also { blueColumns.get(0, 0, it) }
        } finally {
            listOf(rgbaMat, rgbMat, hsvMat, chevronMask, blueMask, chevronColumns, blueColumns).forEach { it.release() }
            rowBitmap.recycle()
        }

        val progress =
            classifyChevronProgress(
                sums,
                blueSums,
                minColumnPixels = minColumnPixels,
                minRunWidth = minRunWidth,
                maxRunWidth = maxRunWidth,
            )
        if (progress == null) {
            MessageLog.w(
                TAG,
                "[WARN] countEventProgressChevrons:: Found Event Progress pill at (${pill.x.toInt()}, ${pill.y.toInt()}) but did not segment >=2 chevrons in " +
                    "[$rowStartX, $rowStartY, $rowWidth, $rowHeight]. Falling back to X/Y OCR or per-run counter.",
            )
            return null
        }

        MessageLog.d(TAG, "[DEBUG] countEventProgressChevrons:: segmented chevron progress -> ${progress.first}/${progress.second}.")
        return progress
    }

    /**
     * Calculates the relative luminance at a specific pixel in a bitmap.
     *
     * @param x The X-coordinate of the pixel.
     * @param y The Y-coordinate of the pixel.
     * @param bitmap The bitmap to analyze. If null, a screenshot is used.
     * @return The luminance value between 0.0 (dark) and 1.0 (bright).
     */
    fun getLuminanceAtCoordinates(x: Int, y: Int, bitmap: Bitmap? = null): Double {
        val bitmap: Bitmap = bitmap ?: getSourceBitmap()
        val pixel = bitmap.getPixel(x, y)
        val r = Color.red(pixel)
        val g = Color.green(pixel)
        val b = Color.blue(pixel)
        // https://en.wikipedia.org/wiki/Relative_luminance
        val luminance = (0.2126 * r + 0.7152 * g + 0.0722 * b) / 255.0
        return luminance
    }

    /**
     * Compares the average luminance of two bitmaps using random sampling.
     *
     * @param a The first bitmap for comparison.
     * @param b The bitmap to compare against.
     * @param samples The number of pixel samples to take. Defaults to 100.
     * @param tolerance The margin of error for the comparison. Defaults to 0.05.
     * @return -1 if [a] is brighter, 1 if [b] is brighter, or 0 if they are similar.
     */
    fun compareBitmapLuminance(a: Bitmap, b: Bitmap, samples: Int = 100, tolerance: Double = 0.05): Int {
        if (a.width != b.width || a.height != b.height) {
            return 0
        }

        var lumA = 0.0
        var lumB = 0.0

        // Clamp number of samples based on bitmap size.
        val samples: Int = minOf(samples, a.width * a.height)

        for (i in 0 until samples) {
            // We want to sample at the same coordinates for each bitmap.
            val x = Random.nextInt(0, a.width)
            val y = Random.nextInt(0, a.height)

            lumA += getLuminanceAtCoordinates(x, y, a)
            lumB += getLuminanceAtCoordinates(x, y, b)
        }

        lumA /= samples
        lumB /= samples

        return if (lumA < lumB - tolerance) {
            1
        } else if (lumB < lumA - tolerance) {
            -1
        } else {
            0
        }
    }
}

/**
 * Groups column sums of a 0/255 mask into runs of consecutive active columns, dropping any run narrower than [minRunWidth] or wider than [maxRunWidth].
 * Pure helper for [CustomImageUtils.countEventProgressChevrons].
 */
internal fun segmentChevronRuns(
    columnSums: IntArray,
    minColumnPixels: Int,
    minRunWidth: Int,
    maxRunWidth: Int = Int.MAX_VALUE,
): List<IntRange> {
    val minColumnSum = minColumnPixels * 255
    val runs = mutableListOf<IntRange>()
    var x = 0
    while (x < columnSums.size) {
        if (columnSums[x] < minColumnSum) {
            x++
            continue
        }
        val start = x
        while (x < columnSums.size && columnSums[x] >= minColumnSum) x++
        val runWidth = x - start
        if (runWidth in minRunWidth..maxRunWidth) runs.add(start until x)
    }
    return runs
}

/**
 * Classifies segmented chevron runs into `(completed, total)` while enforcing blue-before-gray monotonicity.
 * Requires between [minTotalChevrons] and [maxTotalChevrons] runs so a single-step row or border artifact never overwrites a multi-outing chain length.
 */
internal fun classifyChevronProgress(
    totalSums: IntArray,
    blueSums: IntArray,
    minColumnPixels: Int = 3,
    minRunWidth: Int = 24,
    blueRunFractionMin: Double = 0.5,
    minTotalChevrons: Int = 2,
    maxRunWidth: Int = 100,
    maxTotalChevrons: Int = 10,
): Pair<Int, Int>? {
    if (totalSums.size != blueSums.size || totalSums.isEmpty()) return null
    val runs = segmentChevronRuns(totalSums, minColumnPixels, minRunWidth, maxRunWidth)
    if (runs.size !in minTotalChevrons..maxTotalChevrons) return null
    val blueFlags =
        runs.map { run ->
            val total = run.sumOf { totalSums[it] }
            total > 0 && run.sumOf { blueSums[it] }.toDouble() / total >= blueRunFractionMin
        }
    var sawGray = false
    for (isBlue in blueFlags) {
        if (!isBlue) {
            sawGray = true
        } else if (sawGray) {
            return null
        }
    }
    return blueFlags.count { it } to runs.size
}
