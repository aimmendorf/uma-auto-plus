package com.steve1316.uma_android_automation.bot

import com.steve1316.uma_android_automation.BetweenRunDialog
import com.steve1316.uma_android_automation.components.DialogAgeConfirmation
import com.steve1316.uma_android_automation.components.DialogPurchaseCarats
import com.steve1316.uma_android_automation.components.DialogSkillListConfirmation
import com.steve1316.uma_android_automation.utils.SparkPixelSampler
import com.steve1316.uma_android_automation.utils.editDistance
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

/** Text block returned by full-dialog OCR in screen pixel coordinates. */
internal data class EvolutionOcrBlock(
    val top: Int,
    val bottom: Int,
    val left: Int,
    val text: String,
) {
    val centerY: Int get() = (top + bottom) / 2
}

/** First selectable evolution option for one evolvable skill block (directly under its green down arrows). */
internal data class EvolutionBlockOption(
    val tapX: Double,
    val tapY: Double,
    val selected: Boolean,
    val skillName: String?,
)

/** One "Don't evolve" radio row visible inside the Skill Evolution dialog. */
internal data class DontEvolveRow(
    val tapX: Double,
    val tapY: Double,
    val selected: Boolean,
    val blockAlreadySelected: Boolean = false,
)

/** Snapshot of one frame while handling the post-career Skill Evolution dialog. */
internal data class SkillEvolutionFrame(
    val isSkillEvolutionDialog: Boolean,
    val isFollowUpConfirmDialog: Boolean,
    val confirmEnabled: Boolean,
    val blocks: List<EvolutionBlockOption>,
    val dontEvolveRows: List<DontEvolveRow>,
    val frameSignature: String = "",
    val hasClippedBlock: Boolean = false,
    /** The follow-up dialog is up but its button does not read yet (still opening, or under the tap effect). */
    val isFollowUpPending: Boolean = false,
    /** The follow-up dialog lists at least one evolution ([skillEvolutionFollowUpEvolves]). */
    val followUpEvolves: Boolean = false,
)

/** Detailed output of [analyzeSkillEvolutionFrameDetailed]. */
internal data class SkillEvolutionFrameAnalysis(
    val blocks: List<EvolutionBlockOption>,
    val dontEvolveRows: List<DontEvolveRow>,
    val hasClippedBlock: Boolean,
)

internal sealed interface SkillEvolutionOutcome {
    data object Confirmed : SkillEvolutionOutcome

    data object FallbackConfirmed : SkillEvolutionOutcome

    data object LeftDialog : SkillEvolutionOutcome

    /** The looks ran out with the follow-up dialog still up: the navigator takes it from there. */
    data object FollowUpOpen : SkillEvolutionOutcome

    data class Failed(val reason: String) : SkillEvolutionOutcome
}

/** Device abstraction for [SkillEvolutionRunner] so the flow is unit-testable without OpenCV or Android UI. */
internal interface SkillEvolutionDevice {
    fun captureFrame(): SkillEvolutionFrame

    fun pressOption(x: Double, y: Double, label: String): Boolean

    fun tapConfirm(): Boolean

    fun tapFollowUpConfirm(): Boolean

    fun scrollDown(): Boolean

    fun scrollToTop(): Boolean

    fun waitSeconds(seconds: Double)

    fun shouldStop(): Boolean = false
}

/**
 * Only non-managed, non-purchase dialogs may be confirmed as a post-Confirm Skill Evolution
 * follow-up; managed [BetweenRunDialog] titles (updates, connection errors, date changed) and
 * purchase/age prompts must yield back to the navigator's main loop.
 */
internal fun isAllowedSkillEvolutionFollowUpTitle(title: String?): Boolean {
    if (isSkillEvolutionTitle(title)) return false
    if (BetweenRunDialog.forTitle(title) != null) return false
    if (title == DialogPurchaseCarats.title || title == DialogAgeConfirmation.title) return false
    return true
}

/** True for the title of the "Proceed with the selected evolutions?" dialog. */
internal fun isSkillEvolutionFollowUpTitle(title: String?): Boolean = title == DialogSkillListConfirmation.title

/** An evolution is confirmed only with the setting on and picks the runner itself confirmed. */
internal fun mayConfirmSkillEvolutionFollowUp(evolveSkills: Boolean, picksConfirmed: Boolean): Boolean = evolveSkills && picksConfirmed

/** True when the generic post-run handler must leave a Confirm alone: it commits evolutions the bot may not confirm. */
internal fun refusesSkillEvolutionConfirm(evolveSkills: Boolean, picksConfirmed: Boolean, evolves: () -> Boolean, confirmVisible: () -> Boolean): Boolean =
    !mayConfirmSkillEvolutionFollowUp(evolveSkills, picksConfirmed) && evolves() && confirmVisible()

/** The runner's reading of a frame without the Skill Evolution dialog. */
internal fun skillEvolutionFollowUpFrame(
    hasDialog: Boolean,
    title: String?,
    confirmReady: Boolean,
    okVisible: () -> Boolean,
    evolves: () -> Boolean,
): SkillEvolutionFrame {
    val ready = hasDialog && isAllowedSkillEvolutionFollowUpTitle(title) && (confirmReady || okVisible())
    return SkillEvolutionFrame(
        isSkillEvolutionDialog = false,
        isFollowUpConfirmDialog = ready,
        confirmEnabled = false,
        blocks = emptyList(),
        dontEvolveRows = emptyList(),
        isFollowUpPending = hasDialog && !ready && isSkillEvolutionFollowUpTitle(title),
        followUpEvolves = ready && evolves(),
    )
}

/** What one navigation knows about its own Skill Evolution picks. */
internal class SkillEvolutionPicks {
    /** The runner tapped Confirm on its picks with the setting on. */
    var confirmed = false
        private set

    /** The runner handed back an open follow-up dialog; it may do so once per navigation. */
    var followUpLeftOpen = false
        private set

    /** The runner sees the main dialog before its own Confirm, so any earlier Confirm tap did not land. */
    fun enterDialog() {
        confirmed = false
    }

    /** Recorded at the tap: a later capture may throw, and the follow-up is still the bot's own. */
    fun onConfirmTap(tapped: Boolean, evolveSkills: Boolean): Boolean {
        confirmed = tapped && evolveSkills
        return tapped
    }

    /** The reason to fail the navigation after [outcome], or null to go on. */
    fun failureAfter(outcome: SkillEvolutionOutcome): String? =
        when (outcome) {
            is SkillEvolutionOutcome.Failed -> outcome.reason
            SkillEvolutionOutcome.FollowUpOpen -> {
                val again = followUpLeftOpen
                followUpLeftOpen = true
                if (again) SKILL_EVOLUTION_FOLLOW_UP_STUCK else null
            }
            SkillEvolutionOutcome.Confirmed, SkillEvolutionOutcome.FallbackConfirmed, SkillEvolutionOutcome.LeftDialog -> null
        }
}

internal const val SKILL_EVOLUTION_FOLLOW_UP_STUCK = "The skill evolution confirmation dialog stayed open and could not be confirmed."

/** Matches OCR of the exact green "Skill Evolution" header while rejecting follow-up confirmations and other dialogs. */
internal fun isSkillEvolutionTitle(raw: String?): Boolean {
    if (raw.isNullOrBlank()) return false
    val clean = raw.lowercase().replace(Regex("[^a-z0-9\\s]"), " ").replace(Regex("\\s+"), " ").trim()
    if (clean.isEmpty()) return false
    if (clean == "skill evolution" || clean == "skillevolution") return true
    val words = clean.split(" ")
    if (words.size != 2) return false
    val firstIsSkill = words[0] == "skill" || (words[0].length in 4..6 && editDistance(words[0], "skill") <= 1)
    val secondIsEvolution = words[1] == "evolution" || (words[1].length in 8..10 && editDistance(words[1], "evolution") <= 1)
    return firstIsSkill && secondIsEvolution
}

/** Matches OCR of the last radio row ("Don't evolve") in a Skill Evolution block. */
internal fun isDontEvolveText(raw: String): Boolean {
    val clean = raw.lowercase().replace(Regex("[^a-z\\s]"), "").replace(Regex("\\s+"), " ").trim()
    if (clean.isEmpty()) return false
    val compact = clean.replace(" ", "")
    if (compact.contains("dontevolve") || compact.contains("donotevolve")) return true
    val words = clean.split(" ")
    val hasDont = words.any { it == "dont" || it == "don" || it == "not" }
    val hasEvolve = words.any { it == "evolve" || (it.length in 5..7 && editDistance(it, "evolve") <= 1) }
    return hasDont && hasEvolve
}

/** Filters footer instructions inside the Skill Evolution dialog so they are never logged as a skill name. */
internal fun isEvolutionInstructionText(raw: String): Boolean {
    val clean = raw.lowercase().replace(Regex("[^a-z\\s]"), " ").replace(Regex("\\s+"), " ").trim()
    return clean.contains("select skill") || clean.contains("make selections") || clean.contains("can be evolved")
}

private fun rgbRed(rgb: Int): Int = (rgb shr 16) and 0xFF

private fun rgbGreen(rgb: Int): Int = (rgb shr 8) and 0xFF

private fun rgbBlue(rgb: Int): Int = rgb and 0xFF

private fun isEvolutionGreen(rgb: Int): Boolean {
    val r = rgbRed(rgb)
    val g = rgbGreen(rgb)
    val b = rgbBlue(rgb)
    return g >= 140 && g - r >= 25 && g - b >= 35
}

private fun isEvolutionPink(rgb: Int): Boolean {
    val r = rgbRed(rgb)
    val g = rgbGreen(rgb)
    val b = rgbBlue(rgb)
    return r >= 205 && b >= 145 && r - g >= 18 && b - g >= 8
}

/**
 * Classifies whether the Skill Evolution dialog's bottom Confirm button is enabled (bright green fill)
 * or greyed out (desaturated muted fill). Sampling skips the white centre label text.
 */
internal fun isSkillEvolutionConfirmEnabled(
    sampler: SparkPixelSampler,
    width: Int,
    height: Int,
    cx: Double,
    cy: Double,
): Boolean {
    if (width <= 0 || height <= 0) return false
    val scale = width / 1080.0
    val dxs = listOf(-110, -75, -40, 0, 40, 75, 110)
    val dys = listOf(-26, -18, 18, 26)
    var total = 0
    var green = 0
    for (dx in dxs) {
        for (dy in dys) {
            val sx = (cx + dx * scale).roundToInt()
            val sy = (cy + dy * scale).roundToInt()
            if (sx !in 0 until width || sy !in 0 until height) continue
            total++
            if (isEvolutionGreen(sampler.argb(sx, sy))) green++
        }
    }
    return total > 0 && green.toDouble() / total.toDouble() >= 0.30
}

/**
 * Checks whether the left-column radio button strip around [centerY] shows a bright green selected
 * radio cluster. Scans across the left radio strip (5.5% to 24% of screen width, bounded left of
 * [maxRightX] when the card's left edge is known so green skill icons inside a pink evolution card
 * can never read as a selected radio).
 */
internal fun isEvolutionRadioSelected(
    sampler: SparkPixelSampler,
    width: Int,
    height: Int,
    radioX: Double,
    centerY: Int,
    maxRightX: Int? = null,
): Boolean {
    if (width <= 0 || height <= 0) return false
    val scale = width / 1080.0
    val yRadius = max(12, (20 * scale).roundToInt())
    val step = max(2, (4 * scale).roundToInt())
    val stripLeft = minOf((width * 0.055).roundToInt(), (radioX - 18 * scale).roundToInt()).coerceIn(0, width - 1)
    val unboundedRight = maxOf((width * 0.24).roundToInt(), (radioX + 18 * scale).roundToInt())
    val stripRight = (if (maxRightX != null) minOf(unboundedRight, maxRightX) else unboundedRight).coerceIn(stripLeft, width - 1)
    val winHalfX = max(10, (14 * scale).roundToInt())
    var cx = stripLeft + winHalfX
    while (cx <= stripRight - winHalfX) {
        var total = 0
        var green = 0
        var dy = -yRadius
        while (dy <= yRadius) {
            val sy = centerY + dy
            if (sy in 0 until height) {
                var dx = -winHalfX
                while (dx <= winHalfX) {
                    val sx = cx + dx
                    if (sx in 0 until width) {
                        total++
                        if (isEvolutionGreen(sampler.argb(sx, sy))) green++
                    }
                    dx += step
                }
            }
            dy += step
        }
        if (total > 0 && green.toDouble() / total.toDouble() >= 0.18) return true
        cx += max(6, (10 * scale).roundToInt())
    }
    return false
}

private fun clusterRows(rows: List<Int>, maxGap: Int, minHeight: Int, maxHeight: Int = Int.MAX_VALUE): List<IntRange> {
    if (rows.isEmpty()) return emptyList()
    val bands = mutableListOf<IntRange>()
    var start = rows[0]
    var prev = rows[0]
    for (i in 1 until rows.size) {
        val y = rows[i]
        if (y - prev <= maxGap) {
            prev = y
        } else {
            val h = prev - start + 1
            if (h in minHeight..maxHeight) bands += start..prev
            start = y
            prev = y
        }
    }
    val h = prev - start + 1
    if (h in minHeight..maxHeight) bands += start..prev
    return bands
}

/**
 * Finds the first evolution option of each visible evolvable skill block (green down arrows followed
 * immediately by a pink evolution card, never "Don't evolve") as well as every visible "Don't evolve"
 * radio row for the unreadable-card fallback.
 */
internal fun analyzeSkillEvolutionFrame(
    sampler: SparkPixelSampler,
    width: Int,
    height: Int,
    ocrBlocks: List<EvolutionOcrBlock>,
    listTopY: Int,
    listBottomY: Int,
    dontEvolveTemplatePoints: List<Pair<Double, Double>> = emptyList(),
): Pair<List<EvolutionBlockOption>, List<DontEvolveRow>> {
    val result =
        analyzeSkillEvolutionFrameDetailed(
            sampler,
            width,
            height,
            ocrBlocks,
            listTopY,
            listBottomY,
            dontEvolveTemplatePoints = dontEvolveTemplatePoints,
        )
    return result.blocks to result.dontEvolveRows
}

internal fun analyzeSkillEvolutionFrameDetailed(
    sampler: SparkPixelSampler,
    width: Int,
    height: Int,
    ocrBlocks: List<EvolutionOcrBlock>,
    listTopY: Int,
    listBottomY: Int,
    dontEvolveTemplatePoints: List<Pair<Double, Double>> = emptyList(),
): SkillEvolutionFrameAnalysis {
    if (width <= 0 || height <= 0 || listTopY >= listBottomY) {
        return SkillEvolutionFrameAnalysis(emptyList(), emptyList(), hasClippedBlock = false)
    }
    val scale = width / 1080.0
    val top = listTopY.coerceIn(0, height - 1)
    val bottom = listBottomY.coerceIn(top, height - 1)
    val radioX = width * 0.16

    // 1. Locate green down-arrow clusters near horizontal centre of the dialog.
    val arrowXStart = (width * 0.43).roundToInt().coerceIn(0, width - 1)
    val arrowXEnd = (width * 0.57).roundToInt().coerceIn(arrowXStart, width - 1)
    val arrowStepX = max(2, (4 * scale).roundToInt())
    val arrowStepY = max(2, (3 * scale).roundToInt())
    val arrowRows = mutableListOf<Int>()
    var y = top
    while (y <= bottom) {
        var total = 0
        var green = 0
        var x = arrowXStart
        while (x <= arrowXEnd) {
            total++
            if (isEvolutionGreen(sampler.argb(x, y))) green++
            x += arrowStepX
        }
        if (total > 0 && green.toDouble() / total.toDouble() >= 0.18) arrowRows += y
        y += arrowStepY
    }
    val arrowBands =
        clusterRows(
            rows = arrowRows,
            maxGap = max(6, (14 * scale).roundToInt()),
            minHeight = max(8, (12 * scale).roundToInt()),
            maxHeight = max(40, (110 * scale).roundToInt()),
        )

    // 2. Locate pink evolution skill cards across the right side of each option row.
    val pinkXStart = (width * 0.24).roundToInt().coerceIn(0, width - 1)
    val pinkXEnd = (width * 0.86).roundToInt().coerceIn(pinkXStart, width - 1)
    val pinkStepX = max(4, (16 * scale).roundToInt())
    val pinkStepY = max(2, (4 * scale).roundToInt())
    val pinkRows = mutableListOf<Int>()
    y = top
    while (y <= bottom) {
        var total = 0
        var pink = 0
        var x = pinkXStart
        while (x <= pinkXEnd) {
            total++
            if (isEvolutionPink(sampler.argb(x, y))) pink++
            x += pinkStepX
        }
        if (total > 0 && pink.toDouble() / total.toDouble() >= 0.15) pinkRows += y
        y += pinkStepY
    }
    val pinkBands =
        clusterRows(
            rows = pinkRows,
            maxGap = max(8, (18 * scale).roundToInt()),
            minHeight = max(20, (36 * scale).roundToInt()),
        )

    // 3. Collect visible single-line "Don't evolve" radio rows from OCR, rejecting tall merged blocks.
    val dedupeGap = max(20, (40 * scale).roundToInt())
    val maxSingleRowHeight = max(50, (90 * scale).roundToInt())
    val minRadioX = width * 0.085
    val maxRadioX = width * 0.22
    val rawDontEvolveRows = mutableListOf<DontEvolveRow>()
    for (block in ocrBlocks.sortedBy { it.centerY }) {
        val cy = block.centerY
        val boxHeight = block.bottom - block.top
        if (cy !in top..bottom || boxHeight <= 0 || boxHeight > maxSingleRowHeight || !isDontEvolveText(block.text)) continue
        if (rawDontEvolveRows.any { abs(it.tapY - cy) < dedupeGap }) continue
        val anchoredTapX =
            if (block.left > (width * 0.14).roundToInt()) {
                (block.left - 70.0 * scale).coerceIn(minRadioX, maxRadioX)
            } else {
                radioX
            }
        rawDontEvolveRows +=
            DontEvolveRow(
                tapX = anchoredTapX,
                tapY = cy.toDouble(),
                selected = isEvolutionRadioSelected(sampler, width, height, anchoredTapX, cy),
            )
    }
    // Supplement OCR with direct template matches for the "Don't evolve" label (center ~287px at 1080p,
    // 220px wide, so left edge is ~110px left of center and radio circle sits ~70px further left).
    for ((px, py) in dontEvolveTemplatePoints.sortedBy { it.second }) {
        val cy = py.roundToInt()
        if (cy !in top..bottom) continue
        if (rawDontEvolveRows.any { abs(it.tapY - cy) < dedupeGap }) continue
        val anchoredTapX = (px - 180.0 * scale).coerceIn(minRadioX, maxRadioX)
        rawDontEvolveRows +=
            DontEvolveRow(
                tapX = anchoredTapX,
                tapY = cy.toDouble(),
                selected = isEvolutionRadioSelected(sampler, width, height, anchoredTapX, cy),
            )
    }
    rawDontEvolveRows.sortBy { it.tapY }

    // 4. Pair each green arrow band with the first pink evolution card directly underneath it.
    val maxArrowGap = max(60, (240 * scale).roundToInt())
    val bottomClipMargin = max(8, (16 * scale).roundToInt())
    val minFullCardHeight = max(120, (190 * scale).roundToInt())
    val leftEdgeStart = (width * 0.08).roundToInt().coerceIn(0, width - 1)
    val leftEdgeEnd = (width * 0.35).roundToInt().coerceIn(leftEdgeStart, width - 1)
    val leftEdgeStepX = max(1, (2 * scale).roundToInt())
    val leftEdgeStepY = max(4, (8 * scale).roundToInt())
    fun medianPinkLeftEdge(band: IntRange): Int? {
        val leftXs = mutableListOf<Int>()
        var rowY = band.first
        while (rowY <= band.last) {
            var x = leftEdgeStart
            while (x <= leftEdgeEnd) {
                if (isEvolutionPink(sampler.argb(x, rowY))) {
                    leftXs += x
                    break
                }
                x += leftEdgeStepX
            }
            rowY += leftEdgeStepY
        }
        return if (leftXs.isNotEmpty()) leftXs.sorted()[leftXs.size / 2] else null
    }
    val blockOptions = mutableListOf<EvolutionBlockOption>()
    var hasClippedBlock = false
    for (idx in arrowBands.indices) {
        val arrow = arrowBands[idx]
        val nextArrowTop = arrowBands.getOrNull(idx + 1)?.first ?: (bottom + 1)
        val firstPink =
            pinkBands.firstOrNull { band ->
                band.first >= arrow.last &&
                    band.first < nextArrowTop &&
                    band.first - arrow.last <= maxArrowGap
            } ?: continue
        // Never cross over a "Don't evolve" row into a different block.
        val crossedDontEvolve = rawDontEvolveRows.any { row -> row.tapY > arrow.last && row.tapY < firstPink.first }
        if (crossedDontEvolve) continue
        // Skip cards clipped off the bottom of the scroll viewport so the runner scrolls them into view first.
        val isBottomClipped = firstPink.last >= bottom - bottomClipMargin && (firstPink.last - firstPink.first) < minFullCardHeight
        if (isBottomClipped) {
            hasClippedBlock = true
            continue
        }
        val optionCenterY = (firstPink.first + firstPink.last) / 2
        val medianPinkLeftX = medianPinkLeftEdge(firstPink)
        // Radio circles sit ~62px left of the pink evolution card edge (x=96 when card starts at x=158).
        val optionTapX =
            if (medianPinkLeftX != null) {
                (medianPinkLeftX - 62.0 * scale).coerceIn(width * 0.08, width * 0.16)
            } else {
                radioX
            }
        val radioMaxRightX = medianPinkLeftX?.let { (it - 8 * scale).roundToInt() }
        val labelMargin = max(6, (12 * scale).roundToInt())
        val skillName =
            ocrBlocks
                .filter { b ->
                    b.centerY in (firstPink.first - labelMargin)..(firstPink.last + labelMargin) &&
                        !isDontEvolveText(b.text) &&
                        !isEvolutionInstructionText(b.text) &&
                        b.text.isNotBlank()
                }.sortedBy { it.top }
                .joinToString(" ") { it.text.replace(Regex("\\s+"), " ").trim() }
                .takeIf { it.isNotBlank() }
        blockOptions +=
            EvolutionBlockOption(
                tapX = optionTapX,
                tapY = optionCenterY.toDouble(),
                selected = isEvolutionRadioSelected(sampler, width, height, optionTapX, optionCenterY, maxRightX = radioMaxRightX),
                skillName = skillName,
            )
    }

    val dontEvolveRows =
        rawDontEvolveRows.map { row ->
            val selectedOptionAbove =
                blockOptions.any { opt ->
                    opt.selected &&
                        opt.tapY < row.tapY &&
                        arrowBands.none { arrow -> arrow.first > opt.tapY && arrow.last < row.tapY } &&
                        rawDontEvolveRows.none { other -> other.tapY > opt.tapY && other.tapY < row.tapY }
                }
            val selectedPinkAbove =
                !selectedOptionAbove &&
                    pinkBands.any { band ->
                        val cy = (band.first + band.last) / 2
                        val maxRight = medianPinkLeftEdge(band)?.let { (it - 8 * scale).roundToInt() }
                        band.last < row.tapY &&
                            arrowBands.none { arrow -> arrow.first > band.last && arrow.last < row.tapY } &&
                            rawDontEvolveRows.none { other -> other.tapY > band.last && other.tapY < row.tapY } &&
                            isEvolutionRadioSelected(sampler, width, height, row.tapX, cy, maxRightX = maxRight)
                    }
            row.copy(blockAlreadySelected = selectedOptionAbove || selectedPinkAbove)
        }

    return SkillEvolutionFrameAnalysis(
        blocks = blockOptions,
        dontEvolveRows = dontEvolveRows,
        hasClippedBlock = hasClippedBlock,
    )
}

/**
 * True when the frame lists an evolution, as the follow-up dialog does: five evenly spaced green down
 * arrows over a pink card. The arrow row is required because Sparks screens also show green over pink.
 */
internal fun skillEvolutionFollowUpEvolves(sampler: SparkPixelSampler, width: Int, height: Int, listTopY: Int, listBottomY: Int): Boolean {
    if (width <= 0 || height <= 0) return false
    val rows = listTopY.coerceAtLeast(0)..listBottomY.coerceAtMost(height - 1)
    if ((rows step 3).none { isFiveArrowRow(sampler, width, it) }) return false
    return analyzeSkillEvolutionFrameDetailed(sampler, width, height, emptyList(), listTopY, listBottomY).blocks.isNotEmpty()
}

/** Measured at 1080 wide: arrows up to 50 px wide, centres 77 px apart. */
private fun isFiveArrowRow(sampler: SparkPixelSampler, width: Int, y: Int): Boolean {
    val scale = width / 1080.0
    val centers = mutableListOf<Double>()
    var runStart = -1
    for (x in (324 * scale).toInt()..(756 * scale).toInt()) {
        val green = isEvolutionGreen(sampler.argb(x, y))
        if (green && runStart < 0) runStart = x
        if (!green && runStart >= 0) {
            if ((x - runStart) / scale !in 9.0..60.0) return false
            centers += (runStart + x) / 2.0 / scale
            runStart = -1
        }
    }
    return runStart < 0 && centers.size == 5 && centers.zipWithNext { a, b -> b - a }.all { it in 68.0..86.0 }
}

/**
 * Drives the post-career Skill Evolution dialog: selects the first evolution option for every
 * evolvable skill (scrolling as needed) when [evolveSkills] is true, or "Don't evolve" for every
 * skill when false, confirms once Confirm enables, and handles any follow-up confirmation dialog.
 * Falls back to selecting "Don't evolve" when evolution options cannot be read. [resolve] reports each
 * look at the main dialog before Confirm through its onMainDialog parameter.
 */
internal object SkillEvolutionRunner {
    private const val MAX_SCROLLS = 6
    private const val MAX_STEPS = 24
    // 0.8s initial pause + 19 * 0.5s = 10.3s max wait for server response after Confirm.
    private const val FOLLOW_UP_POLLS = 19
    private const val EVOLVES_WITH_SETTING_OFF = "Evolve Skills On Completion is off, but the game asks to confirm evolutions."

    fun resolve(
        device: SkillEvolutionDevice,
        evolveSkills: Boolean = true,
        onMainDialog: () -> Unit = {},
        log: (String) -> Unit,
    ): SkillEvolutionOutcome {
        var fallbackMode = !evolveSkills
        var fallbackLogged = !evolveSkills
        var scrollsDone = 0
        var staleScrolls = 0
        var lastScrollSignature = ""
        var lastTapY: Double? = null
        var repeatsAtSameY = 0
        var anyEvolutionScroll = false

        if (!evolveSkills) {
            log("[CAREER_END] Skill Evolution: Evolve Skills On Completion is off; selecting \"Don't evolve\".")
        }

        fun switchToFallback() {
            if (fallbackMode) return
            fallbackMode = true
            if (!fallbackLogged) {
                fallbackLogged = true
                log("[CAREER_END] Skill Evolution: could not read all evolution options; falling back to \"Don't evolve\".")
            }
            if (anyEvolutionScroll) {
                device.scrollToTop()
                device.waitSeconds(0.5)
            }
            scrollsDone = 0
            staleScrolls = 0
            lastScrollSignature = ""
            lastTapY = null
            repeatsAtSameY = 0
        }

        fun confirmAndHandleFollowUp(isFallback: Boolean): SkillEvolutionOutcome {
            if (device.shouldStop()) return SkillEvolutionOutcome.LeftDialog
            if (!device.tapConfirm()) {
                return SkillEvolutionOutcome.Failed("Skill Evolution Confirm button could not be tapped.")
            }
            log(
                when {
                    isFallback -> "[CAREER_END] Skill Evolution: tapped Confirm (fallback)."
                    !evolveSkills -> "[CAREER_END] Skill Evolution: tapped Confirm (\"Don't evolve\")."
                    else -> "[CAREER_END] Skill Evolution: tapped Confirm."
                },
            )
            device.waitSeconds(0.8)
            repeat(FOLLOW_UP_POLLS) {
                if (device.shouldStop()) return SkillEvolutionOutcome.LeftDialog
                val after = device.captureFrame()
                if (after.isFollowUpConfirmDialog) {
                    if (device.shouldStop()) return SkillEvolutionOutcome.LeftDialog
                    if (after.followUpEvolves && !evolveSkills) {
                        return SkillEvolutionOutcome.Failed(EVOLVES_WITH_SETTING_OFF)
                    }
                    if (device.tapFollowUpConfirm()) {
                        log("[CAREER_END] Skill Evolution: confirmed follow-up dialog.")
                    }
                    device.waitSeconds(0.8)
                } else if (after.isFollowUpPending) {
                    device.waitSeconds(0.5)
                } else if (!after.isSkillEvolutionDialog) {
                    return if (isFallback) SkillEvolutionOutcome.FallbackConfirmed else SkillEvolutionOutcome.Confirmed
                } else {
                    device.waitSeconds(0.5)
                }
            }
            if (device.shouldStop()) return SkillEvolutionOutcome.LeftDialog
            val finalFrame = device.captureFrame()
            return when {
                finalFrame.followUpEvolves && !evolveSkills -> SkillEvolutionOutcome.Failed(EVOLVES_WITH_SETTING_OFF)
                finalFrame.isFollowUpConfirmDialog || finalFrame.isFollowUpPending -> {
                    log("[CAREER_END] Skill Evolution: the follow-up dialog is still open; handing back to the navigator.")
                    SkillEvolutionOutcome.FollowUpOpen
                }
                !finalFrame.isSkillEvolutionDialog ->
                    if (isFallback) SkillEvolutionOutcome.FallbackConfirmed else SkillEvolutionOutcome.Confirmed
                else -> SkillEvolutionOutcome.Failed("Skill Evolution dialog stayed open after tapping Confirm.")
            }
        }

        for (step in 0 until MAX_STEPS) {
            if (device.shouldStop()) return SkillEvolutionOutcome.LeftDialog
            val frame = device.captureFrame()
            if (!frame.isSkillEvolutionDialog) {
                // Never confirm an unrelated dialog that appeared before Confirm was tapped; hand back to the navigator.
                return SkillEvolutionOutcome.LeftDialog
            }
            onMainDialog()

            if (frame.confirmEnabled) {
                return confirmAndHandleFollowUp(isFallback = evolveSkills && fallbackMode)
            }

            if (!fallbackMode) {
                val unselected = frame.blocks.firstOrNull { !it.selected }
                if (unselected != null) {
                    if (lastTapY != null && abs(lastTapY!! - unselected.tapY) <= 15.0) {
                        repeatsAtSameY++
                    } else {
                        lastTapY = unselected.tapY
                        repeatsAtSameY = 1
                    }
                    if (repeatsAtSameY > 2) {
                        switchToFallback()
                        continue
                    }
                    if (device.shouldStop()) return SkillEvolutionOutcome.LeftDialog
                    val label = unselected.skillName ?: "option 1"
                    if (device.pressOption(unselected.tapX, unselected.tapY, "skill_evolution_option")) {
                        log("[CAREER_END] Skill Evolution: selected evolution option \"$label\".")
                    }
                    staleScrolls = 0
                    device.waitSeconds(0.6)
                    continue
                }

                // Unreadable evolution options when "Don't evolve" rows are visible (and no clipped block is waiting for scroll): fall back immediately.
                if (frame.blocks.isEmpty() && !frame.hasClippedBlock && frame.dontEvolveRows.isNotEmpty()) {
                    switchToFallback()
                    continue
                }

                if (scrollsDone < MAX_SCROLLS && staleScrolls < 2) {
                    if (frame.frameSignature.isNotEmpty() && frame.frameSignature == lastScrollSignature) {
                        staleScrolls++
                    } else {
                        lastScrollSignature = frame.frameSignature
                        staleScrolls = 0
                    }
                    if (staleScrolls >= 2) {
                        switchToFallback()
                        continue
                    }
                    if (device.shouldStop()) return SkillEvolutionOutcome.LeftDialog
                    device.scrollDown()
                    scrollsDone++
                    anyEvolutionScroll = true
                    lastTapY = null
                    repeatsAtSameY = 0
                    device.waitSeconds(0.6)
                    continue
                }

                switchToFallback()
                continue
            }

            // Fallback or explicit "Don't evolve" mode: select "Don't evolve" for blocks without a selection.
            val unselectedFallback = frame.dontEvolveRows.firstOrNull { !it.selected && !it.blockAlreadySelected }
            if (unselectedFallback != null) {
                if (lastTapY != null && abs(lastTapY!! - unselectedFallback.tapY) <= 15.0) {
                    repeatsAtSameY++
                } else {
                    lastTapY = unselectedFallback.tapY
                    repeatsAtSameY = 1
                }
                if (repeatsAtSameY > 2) {
                    val modeLabel = if (evolveSkills) "fallback " else ""
                    return SkillEvolutionOutcome.Failed("Skill Evolution ${modeLabel}tap did not select \"Don't evolve\".")
                }
                if (device.shouldStop()) return SkillEvolutionOutcome.LeftDialog
                if (device.pressOption(unselectedFallback.tapX, unselectedFallback.tapY, "skill_evolution_dont_evolve")) {
                    val suffix = if (evolveSkills) " (fallback)" else ""
                    log("[CAREER_END] Skill Evolution: selected \"Don't evolve\"$suffix.")
                }
                staleScrolls = 0
                device.waitSeconds(0.6)
                continue
            }

            if (scrollsDone < MAX_SCROLLS && staleScrolls < 2) {
                if (frame.frameSignature.isNotEmpty() && frame.frameSignature == lastScrollSignature) {
                    staleScrolls++
                } else {
                    lastScrollSignature = frame.frameSignature
                    staleScrolls = 0
                }
                if (staleScrolls >= 2) {
                    val modeLabel = if (evolveSkills) "fallback " else ""
                    return SkillEvolutionOutcome.Failed("Skill Evolution dialog could not enable Confirm after ${modeLabel}scroll.")
                }
                if (device.shouldStop()) return SkillEvolutionOutcome.LeftDialog
                device.scrollDown()
                scrollsDone++
                lastTapY = null
                repeatsAtSameY = 0
                device.waitSeconds(0.6)
                continue
            }

            return SkillEvolutionOutcome.Failed("Skill Evolution dialog could not enable Confirm.")
        }

        return SkillEvolutionOutcome.Failed("Skill Evolution dialog exceeded step limit.")
    }
}
