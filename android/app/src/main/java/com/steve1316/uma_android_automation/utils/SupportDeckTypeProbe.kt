package com.steve1316.uma_android_automation.utils

import kotlin.math.roundToInt

/**
 * OCR-free reader for 6-slot career-start Support Formation deck type counts.
 *
 * Gates strictly on the 6-slot Support Formation chrome (green Deck header, pink Friends slot-6
 * footer, light Reset button, green Auto-Fill button, and white legend strip) so 5-card deck-editor
 * screens and unrelated screens (Veteran details, race details, inspiration lists, goals) return
 * null immediately. Reads the 7 active/muted legend icons (Speed, Stamina, Power, Guts, Wit,
 * Friend, Group) and the 6 card top-right type badges, cross-checking every type against the legend.
 *
 * When both Power and Friend legends are active simultaneously (those two badges share yellow-orange),
 * [PixelDeckTypeRead.exactCounts] is null and [resolveDeckTypeCounts] accepts a partial pixel read
 * only when an exact OCR row agrees with every resolved stat and the active legend.
 */
object SupportDeckTypeProbe {
    const val STAT_COUNT = 5
    const val LEGEND_COUNT = 7
    const val LEGEND_POWER_INDEX = 2
    const val LEGEND_FRIEND_INDEX = 5
    const val LEGEND_GROUP_INDEX = 6

    private const val DECK_HEADER_X = 350
    private const val DECK_HEADER_Y = 365
    private const val FRIENDS_BAR_LEFT_X = 750
    private const val FRIENDS_BAR_RIGHT_X = 960
    private const val FRIENDS_BAR_Y = 1200
    private const val RESET_BTN_X = 150
    private const val AUTO_FILL_BTN_X = 620
    private const val ACTION_BTN_Y = 1375

    private const val FIRST_SLOT_BADGE_X = 335
    private const val FIRST_SLOT_BADGE_Y = 450
    private const val SLOT_COL_PITCH = 318
    private const val SLOT_ROW_PITCH = 410

    private const val FIRST_LEGEND_X = 251
    private const val LEGEND_PITCH_X = 96
    private const val LEGEND_Y = 1262
    private const val LEGEND_BG_BOTTOM_Y = 1332
    // White panel flanks left and right of the 7 legend icons; immune to Scenario Link card glow bleeding down from row 2.
    private val LEGEND_PANEL_FLANK_POINTS =
        arrayOf(
            130 to 1262,
            170 to 1262,
            910 to 1262,
            950 to 1262,
            130 to 1300,
            950 to 1300,
        )

    private const val FIRST_PAGE_DOT_X = 432
    private const val PAGE_DOT_PITCH_X = 24
    private const val PAGE_DOT_Y = 1442
    private const val PAGE_DOT_COUNT = 10

    enum class CardSlotType {
        SPEED,
        STAMINA,
        POWER_OR_FRIEND,
        GUTS,
        WIT,
        GROUP,
        EMPTY_OR_UNKNOWN,
    }

    /**
     * Result of reading a verified 6-slot Support Formation screen:
     * - [activeLegend]: 7 booleans `[Speed, Stamina, Power, Guts, Wit, Friend, Group]`.
     * - [partialCounts]: 5 nullable stat counts `[Speed..Wit]`; an entry is null only when both
     *   Power and Friend legends are active simultaneously.
     * - [powerOrFriendCount]: number of yellow-orange card badges seen across slots 0..5.
     * - [exactCounts]: non-null when all 5 stat counts resolved unambiguously and agreed with
     *   [activeLegend] across all 7 types.
     */
    data class PixelDeckTypeRead(
        val activeLegend: BooleanArray,
        val partialCounts: Array<Int?>,
        val powerOrFriendCount: Int,
        val exactCounts: IntArray?,
    ) {
        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (other !is PixelDeckTypeRead) return false
            return activeLegend.contentEquals(other.activeLegend) &&
                partialCounts.contentEquals(other.partialCounts) &&
                powerOrFriendCount == other.powerOrFriendCount &&
                (exactCounts == null && other.exactCounts == null || exactCounts != null && other.exactCounts != null && exactCounts.contentEquals(other.exactCounts))
        }

        override fun hashCode(): Int {
            var result = activeLegend.contentHashCode()
            result = 31 * result + partialCounts.contentHashCode()
            result = 31 * result + powerOrFriendCount
            result = 31 * result + (exactCounts?.contentHashCode() ?: 0)
            return result
        }
    }

    private fun mapX(x1080: Int, width: Int): Int =
        (x1080 * width / 1080.0).roundToInt().coerceIn(0, (width - 1).coerceAtLeast(0))

    private fun mapY(y1920: Int, width: Int, height: Int, offsetY1080: Double? = null): Int =
        if (offsetY1080 != null) {
            ((y1920 + offsetY1080) * (width / 1080.0)).roundToInt().coerceIn(0, (height - 1).coerceAtLeast(0))
        } else {
            gameY(y1920.toDouble(), ScreenBand.MIDDLE, width, height).roundToInt().coerceIn(0, (height - 1).coerceAtLeast(0))
        }

    private fun patchMeanRgb(
        sampler: SparkPixelSampler,
        cx1080: Int,
        cy1080: Int,
        width: Int,
        height: Int,
        offsetY1080: Double? = null,
    ): Triple<Int, Int, Int> {
        var rSum = 0
        var gSum = 0
        var bSum = 0
        var count = 0
        for (dy in -4..4 step 2) {
            val py = mapY(cy1080 + dy, width, height, offsetY1080)
            for (dx in -4..4 step 2) {
                val px = mapX(cx1080 + dx, width)
                val argb = sampler.argb(px, py)
                rSum += (argb shr 16) and 0xFF
                gSum += (argb shr 8) and 0xFF
                bSum += argb and 0xFF
                count++
            }
        }
        return Triple(rSum / count, gSum / count, bSum / count)
    }

    private fun isDeckHeaderGreen(r: Int, g: Int, b: Int): Boolean =
        g >= 170 && g - r >= 80 && g - b >= 80

    private fun isSixSlotSupportFormationAt(
        sampler: SparkPixelSampler,
        width: Int,
        height: Int,
        offsetY1080: Double?,
    ): Boolean {
        val (dhR, dhG, dhB) = patchMeanRgb(sampler, DECK_HEADER_X, DECK_HEADER_Y, width, height, offsetY1080)
        if (!isDeckHeaderGreen(dhR, dhG, dhB)) return false

        val (flR, flG, flB) = patchMeanRgb(sampler, FRIENDS_BAR_LEFT_X, FRIENDS_BAR_Y, width, height, offsetY1080)
        val (frR, frG, frB) = patchMeanRgb(sampler, FRIENDS_BAR_RIGHT_X, FRIENDS_BAR_Y, width, height, offsetY1080)
        val leftPink = flR >= 220 && flB >= 120 && flR - flG >= 100 && flB - flG >= 25
        val rightPink = frR >= 220 && frB >= 120 && frR - frG >= 100 && frB - frG >= 25
        if (!leftPink || !rightPink) return false

        val (rstR, rstG, rstB) = patchMeanRgb(sampler, RESET_BTN_X, ACTION_BTN_Y, width, height, offsetY1080)
        if (!(minOf(rstR, rstG, rstB) >= 215 && maxOf(rstR, rstG, rstB) - minOf(rstR, rstG, rstB) <= 25)) return false

        val (afR, afG, afB) = patchMeanRgb(sampler, AUTO_FILL_BTN_X, ACTION_BTN_Y, width, height, offsetY1080)
        if (!(afG >= 170 && afG - afR >= 40 && afG - afB >= 120)) return false

        var whiteBottomCols = 0
        val legendBottomY = mapY(LEGEND_BG_BOTTOM_Y, width, height, offsetY1080)
        for (i in 0 until LEGEND_COUNT) {
            val cx = mapX(FIRST_LEGEND_X + i * LEGEND_PITCH_X, width)
            if (isPanelWhite(sampler.argb(cx, legendBottomY))) {
                whiteBottomCols++
            }
        }
        if (whiteBottomCols < 5) return false

        var whiteFlanks = 0
        for ((fx1080, fy1080) in LEGEND_PANEL_FLANK_POINTS) {
            if (isPanelWhite(sampler.argb(mapX(fx1080, width), mapY(fy1080, width, height, offsetY1080)))) {
                whiteFlanks++
            }
        }
        return whiteFlanks >= 5
    }

    /**
     * Resolves whether the frame passes the 6-slot Support Formation chrome gate and its canonical
     * 1080-wide vertical offset. On 16:9 and shorter screens (`refHeight <= 1921`), only the exact
     * default mapping is checked so off-formation 16:9 frames undergo no search. On taller screens
     * (19.5:9 / 20:9 / 21:9 at any width), the panel stays at uniform width scale shifted vertically
     * by `(topInset + extra) / 2` in canonical 1080-wide pixels; we anchor first on a 36..84 px
     * green Deck header band inside the valid cutout window (giving sub-pixel centering even when
     * `screenTopInset` is 0 or slightly differs from the game's window inset) and require all five
     * chrome checks to pass together, falling back to the direct `(screenTopInset + extra) / 2`
     * offset if no header run matched.
     */
    private fun resolveFormationOffsetY1080(sampler: SparkPixelSampler, width: Int, height: Int): Pair<Boolean, Double?> {
        if (width < 360 || height < 640) return false to null
        val scale = width / 1080.0
        val refHeight = height / scale
        if (refHeight <= 1921.0) {
            return isSixSlotSupportFormationAt(sampler, width, height, offsetY1080 = null) to null
        }

        val extra = refHeight - 1920.0
        val x = mapX(DECK_HEADER_X, width)
        // Include >= 40 px margin beyond the 30 px header half-height on both ends so neither inset=0
        // nor large cutouts (up to 240 canonical px) clip the 60 px green Deck header bar.
        val minY1080 = (DECK_HEADER_Y + extra / 2.0 - 40.0).roundToInt().coerceAtLeast(0)
        val maxY1080 = (DECK_HEADER_Y + (extra + 240.0) / 2.0 + 40.0).roundToInt().coerceAtMost(refHeight.roundToInt() - 1)
        var runStart = -1
        var runEnd = -1
        for (y1080 in minY1080..maxY1080) {
            val py = (y1080 * scale).roundToInt().coerceIn(0, height - 1)
            val argb = sampler.argb(x, py)
            val r = (argb shr 16) and 0xFF
            val g = (argb shr 8) and 0xFF
            val b = argb and 0xFF
            if (isDeckHeaderGreen(r, g, b)) {
                if (runStart < 0) {
                    runStart = y1080
                    runEnd = y1080
                } else if (y1080 <= runEnd + 2) {
                    runEnd = y1080
                } else {
                    val runHeight = runEnd - runStart + 1
                    if (runHeight in 36..84) {
                        val candidateOffset = (runStart + runEnd) / 2.0 - DECK_HEADER_Y
                        if (isSixSlotSupportFormationAt(sampler, width, height, candidateOffset)) {
                            return true to candidateOffset
                        }
                    }
                    runStart = y1080
                    runEnd = y1080
                }
            }
        }
        if (runStart >= 0) {
            val runHeight = runEnd - runStart + 1
            if (runHeight in 36..84) {
                val candidateOffset = (runStart + runEnd) / 2.0 - DECK_HEADER_Y
                if (isSixSlotSupportFormationAt(sampler, width, height, candidateOffset)) {
                    return true to candidateOffset
                }
            }
        }

        // screenTopInset is already stored in canonical 1080-wide pixels (see ScreenBands.rememberScreenTopInset).
        val baseOffset = (screenTopInset.toDouble() + extra) / 2.0
        if (isSixSlotSupportFormationAt(sampler, width, height, baseOffset)) {
            return true to baseOffset
        }
        return false to null
    }

    /**
     * True only on the 6-slot career-start Support Formation screen. Requires the green Deck header,
     * the pink Friends bar under slot 6 (absent on 5-card deck-editor screens), the white Reset
     * button, the green Auto-Fill button, and the white legend strip flanks.
     */
    fun isSixSlotSupportFormation(sampler: SparkPixelSampler, width: Int, height: Int): Boolean =
        resolveFormationOffsetY1080(sampler, width, height).first

    private fun readActiveLegendAt(
        sampler: SparkPixelSampler,
        width: Int,
        height: Int,
        offsetY1080: Double?,
    ): BooleanArray? {
        val active = BooleanArray(LEGEND_COUNT)
        for (i in 0 until LEGEND_COUNT) {
            val cx1080 = FIRST_LEGEND_X + i * LEGEND_PITCH_X
            var brightSatPixels = 0
            for (dy in -20..20 step 4) {
                val py = mapY(LEGEND_Y + dy, width, height, offsetY1080)
                for (dx in -20..20 step 4) {
                    val px = mapX(cx1080 + dx, width)
                    val argb = sampler.argb(px, py)
                    val r = (argb shr 16) and 0xFF
                    val g = (argb shr 8) and 0xFF
                    val b = argb and 0xFF
                    val maxCh = maxOf(r, g, b)
                    val sat = maxCh - minOf(r, g, b)
                    if (maxCh >= 170 && sat >= 90) {
                        brightSatPixels++
                    }
                }
            }
            active[i] = brightSatPixels >= 8
        }
        return if (active.any { it }) active else null
    }

    /**
     * Detects which of the 7 legend icons (Speed, Stamina, Power, Guts, Wit, Friend, Group) are
     * active (count >= 1) vs muted (count == 0). Returns null when the screen is not a 6-slot
     * Support Formation screen or no legend icon reads active.
     */
    fun readActiveLegend(sampler: SparkPixelSampler, width: Int, height: Int): BooleanArray? {
        val (matched, offsetY1080) = resolveFormationOffsetY1080(sampler, width, height)
        if (!matched) return null
        return readActiveLegendAt(sampler, width, height, offsetY1080)
    }

    private fun classifyCardSlotAt(
        sampler: SparkPixelSampler,
        width: Int,
        height: Int,
        slotIndex: Int,
        offsetY1080: Double?,
    ): CardSlotType {
        if (slotIndex !in 0..5 || width < 360 || height < 640) return CardSlotType.EMPTY_OR_UNKNOWN
        val cx1080 = FIRST_SLOT_BADGE_X + SLOT_COL_PITCH * (slotIndex % 3)
        val cy1080 = FIRST_SLOT_BADGE_Y + SLOT_ROW_PITCH * (slotIndex / 3)
        val votes = IntArray(6)
        var totalSat = 0
        for (dy in -16..16 step 4) {
            val py = mapY(cy1080 + dy, width, height, offsetY1080)
            for (dx in -16..16 step 4) {
                val px = mapX(cx1080 + dx, width)
                val argb = sampler.argb(px, py)
                val r = (argb shr 16) and 0xFF
                val g = (argb shr 8) and 0xFF
                val b = argb and 0xFF
                val sat = maxOf(r, g, b) - minOf(r, g, b)
                if (sat < 75) continue
                totalSat++
                val bucket = classifyBadgePixel(r, g, b)
                if (bucket >= 0) votes[bucket]++
            }
        }
        if (totalSat < 12) return CardSlotType.EMPTY_OR_UNKNOWN
        var bestIdx = -1
        var bestVotes = 0
        for (i in votes.indices) {
            if (votes[i] > bestVotes) {
                bestVotes = votes[i]
                bestIdx = i
            }
        }
        if (bestIdx < 0 || bestVotes < 12 || bestVotes * 100 < totalSat * 60) {
            return CardSlotType.EMPTY_OR_UNKNOWN
        }
        return when (bestIdx) {
            0 -> CardSlotType.SPEED
            1 -> CardSlotType.STAMINA
            2 -> CardSlotType.POWER_OR_FRIEND
            3 -> CardSlotType.GUTS
            4 -> CardSlotType.WIT
            5 -> CardSlotType.GROUP
            else -> CardSlotType.EMPTY_OR_UNKNOWN
        }
    }

    /** Classifies the top-right type badge of support card slot [slotIndex] (0..5, left-to-right, top-to-bottom). */
    fun classifyCardSlot(sampler: SparkPixelSampler, width: Int, height: Int, slotIndex: Int): CardSlotType {
        val (matched, offsetY1080) = resolveFormationOffsetY1080(sampler, width, height)
        return classifyCardSlotAt(sampler, width, height, slotIndex, if (matched) offsetY1080 else null)
    }

    /** Result of [readDeckWithReason]: either a verified [PixelDeckTypeRead] or the specific reason it failed closed. */
    data class DeckTypeReadResult(
        val read: PixelDeckTypeRead?,
        val failureReason: String?,
    )

    private val LEGEND_LABELS = arrayOf("spd", "sta", "pwr", "grt", "wit", "frd", "grp")

    private fun formatActiveLegend(activeLegend: BooleanArray): String =
        LEGEND_LABELS.indices.filter { activeLegend[it] }.joinToString(",") { LEGEND_LABELS[it] }.ifEmpty { "none" }

    /**
     * Reads the active legend and all 6 card slots on a verified 6-slot Support Formation screen,
     * cross-checking all 7 types against the legend row. Returns a specific [DeckTypeReadResult.failureReason]
     * whenever the screen fails the chrome gate, legend read, or slot-to-legend cross-check.
     */
    fun readDeckWithReason(sampler: SparkPixelSampler, width: Int, height: Int): DeckTypeReadResult {
        val (matched, offsetY1080) = resolveFormationOffsetY1080(sampler, width, height)
        if (!matched) {
            return DeckTypeReadResult(null, "chrome gate failed (not 6-slot Support Formation)")
        }
        val activeLegend = readActiveLegendAt(sampler, width, height, offsetY1080)
            ?: return DeckTypeReadResult(null, "no active type legend icons read")
        var speed = 0
        var stamina = 0
        var powerOrFriend = 0
        var guts = 0
        var wit = 0
        var group = 0
        for (slot in 0 until 6) {
            when (classifyCardSlotAt(sampler, width, height, slot, offsetY1080)) {
                CardSlotType.SPEED -> speed++
                CardSlotType.STAMINA -> stamina++
                CardSlotType.POWER_OR_FRIEND -> powerOrFriend++
                CardSlotType.GUTS -> guts++
                CardSlotType.WIT -> wit++
                CardSlotType.GROUP -> group++
                CardSlotType.EMPTY_OR_UNKNOWN -> Unit
            }
        }

        val powerActive = activeLegend[LEGEND_POWER_INDEX]
        val friendActive = activeLegend[LEGEND_FRIEND_INDEX]
        val groupActive = activeLegend[LEGEND_GROUP_INDEX]

        // Cross-check non-ambiguous types against their legend icons; any disagreement fails closed.
        if ((speed > 0) != activeLegend[0] ||
            (stamina > 0) != activeLegend[1] ||
            (guts > 0) != activeLegend[3] ||
            (wit > 0) != activeLegend[4] ||
            (group > 0) != groupActive
        ) {
            return DeckTypeReadResult(
                null,
                "slot badges disagreed with legend (spd=$speed sta=$stamina pf=$powerOrFriend grt=$guts wit=$wit grp=$group; legend=${formatActiveLegend(activeLegend)})",
            )
        }

        val powerOrFriendOk =
            when {
                !powerActive && !friendActive -> powerOrFriend == 0
                powerActive && friendActive -> powerOrFriend >= 2
                else -> powerOrFriend >= 1
            }
        if (!powerOrFriendOk) {
            return DeckTypeReadResult(
                null,
                "power/friend badges ($powerOrFriend) disagreed with legend (pwr=$powerActive frd=$friendActive)",
            )
        }

        val totalCards = speed + stamina + powerOrFriend + guts + wit + group
        val activeTypesCount = activeLegend.count { it }
        if (totalCards !in 1..6 || totalCards < activeTypesCount) {
            return DeckTypeReadResult(
                null,
                "classified card count out of range (total=$totalCards activeTypes=$activeTypesCount)",
            )
        }

        val power: Int? =
            when {
                !powerActive -> 0
                !friendActive -> powerOrFriend
                else -> null
            }
        val partial = arrayOf<Int?>(speed, stamina, power, guts, wit)
        val exact = if (power != null) intArrayOf(speed, stamina, power, guts, wit) else null
        return DeckTypeReadResult(
            read =
                PixelDeckTypeRead(
                    activeLegend = activeLegend,
                    partialCounts = partial,
                    powerOrFriendCount = powerOrFriend,
                    exactCounts = exact,
                ),
            failureReason = null,
        )
    }

    /**
     * Reads the active legend and all 6 card slots on a verified 6-slot Support Formation screen,
     * cross-checking all 7 types against the legend row. Returns null on non-formation screens or
     * whenever any slot count contradicts its active/muted legend icon.
     */
    fun readDeck(sampler: SparkPixelSampler, width: Int, height: Int): PixelDeckTypeRead? =
        readDeckWithReason(sampler, width, height).read

    /**
     * Resolves final 5-stat counts from [pixelRead] and an optional exact OCR read [ocrCounts].
     * Never trusts a partial pixel count on its own: when [pixelRead.exactCounts] is null (Power
     * and Friend both active), returns [ocrCounts] only if [ocrCounts] is an exact 5-stat array
     * that agrees with every resolved stat, the active legend, and `1 <= power < powerOrFriendCount`.
     */
    fun resolveDeckTypeCounts(pixelRead: PixelDeckTypeRead?, ocrCounts: IntArray?): IntArray? {
        if (pixelRead == null) return null
        if (pixelRead.exactCounts != null) return pixelRead.exactCounts
        if (ocrCounts == null || ocrCounts.size != STAT_COUNT) return null
        for (i in 0 until STAT_COUNT) {
            val c = ocrCounts[i]
            if (c !in 0..6) return null
            if ((c > 0) != pixelRead.activeLegend[i]) return null
            val resolved = pixelRead.partialCounts[i]
            if (resolved != null && resolved != c) return null
        }
        val power = ocrCounts[LEGEND_POWER_INDEX]
        if (power !in 1 until pixelRead.powerOrFriendCount) return null
        return ocrCounts.copyOf()
    }

    private fun dotPatchMeanRgb(
        sampler: SparkPixelSampler,
        cx1080: Int,
        cy1080: Int,
        width: Int,
        height: Int,
        offsetY1080: Double?,
    ): Triple<Int, Int, Int> {
        var rSum = 0
        var gSum = 0
        var bSum = 0
        var count = 0
        for (dy in -2..2 step 2) {
            val py = mapY(cy1080 + dy, width, height, offsetY1080)
            for (dx in -2..2 step 2) {
                val px = mapX(cx1080 + dx, width)
                val argb = sampler.argb(px, py)
                rSum += (argb shr 16) and 0xFF
                gSum += (argb shr 8) and 0xFF
                bSum += argb and 0xFF
                count++
            }
        }
        return Triple(rSum / count, gSum / count, bSum / count)
    }

    /** Outcome of sampling the 10-dot Support Formation page indicator. */
    sealed class DeckDotProbeResult {
        /** Verified 6-slot Support Formation with exactly 1 active green dot and 9 inactive brown dots. */
        data class Active(val slot: Int) : DeckDotProbeResult()

        /** Screen did not pass the 6-slot Support Formation chrome gate. */
        data object NotSupportFormation : DeckDotProbeResult()

        /** Verified Support Formation whose dot bar contradicts a single active deck (2+ green dots or 10 brown dots). */
        data class Contradictory(val activeSlots: Set<Int>, val inactiveSlots: Set<Int>) : DeckDotProbeResult()

        /** Verified Support Formation where one or more dots could not be classified cleanly. */
        data class Unreadable(val activeSlots: Set<Int>, val inactiveSlots: Set<Int>) : DeckDotProbeResult()
    }

    /**
     * Samples the 10 page-indicator dots below Reset / Auto-Fill on a Support Formation screen and
     * distinguishes a non-formation screen, a contradictory dot bar, and an unreadable/occluded dot
     * bar instead of collapsing all three into null.
     */
    fun probeActiveDeckDot(sampler: SparkPixelSampler, width: Int, height: Int): DeckDotProbeResult {
        val (matched, offsetY1080) = resolveFormationOffsetY1080(sampler, width, height)
        if (!matched) return DeckDotProbeResult.NotSupportFormation
        val activeSlots = mutableSetOf<Int>()
        val inactiveSlots = mutableSetOf<Int>()
        var unclassified = 0
        for (i in 0 until PAGE_DOT_COUNT) {
            val (r, g, b) = dotPatchMeanRgb(sampler, FIRST_PAGE_DOT_X + i * PAGE_DOT_PITCH_X, PAGE_DOT_Y, width, height, offsetY1080)
            val isActiveGreen = g >= 180 && r in 100..205 && b <= 80 && g - r >= 35 && g - b >= 120
            val isInactiveBrown = r in 80..170 && g in 35..110 && b <= 70 && r - g >= 30 && g - b >= 15
            when {
                isActiveGreen -> activeSlots += i + 1
                isInactiveBrown -> inactiveSlots += i + 1
                else -> unclassified++
            }
        }
        return when {
            activeSlots.size > 1 -> DeckDotProbeResult.Contradictory(activeSlots, inactiveSlots)
            unclassified == 0 && activeSlots.size == 1 -> DeckDotProbeResult.Active(activeSlots.single())
            unclassified == 0 -> DeckDotProbeResult.Contradictory(activeSlots, inactiveSlots)
            else -> DeckDotProbeResult.Unreadable(activeSlots, inactiveSlots)
        }
    }

    /**
     * Reads the active 1..10 deck slot from the 10 page-indicator dots below Reset / Auto-Fill on
     * a verified 6-slot Support Formation screen. Fails closed (null) unless the Support Formation
     * chrome matches and all 10 dots classify cleanly as exactly 1 active green dot and 9 inactive
     * brown dots.
     */
    fun readActiveDeckDot(sampler: SparkPixelSampler, width: Int, height: Int): Int? =
        (probeActiveDeckDot(sampler, width, height) as? DeckDotProbeResult.Active)?.slot

    private fun isPanelWhite(argb: Int): Boolean {
        val r = (argb shr 16) and 0xFF
        val g = (argb shr 8) and 0xFF
        val b = argb and 0xFF
        return r >= 220 && g >= 220 && b >= 220
    }

    /** Returns bucket index: 0=Speed, 1=Stamina, 2=Power/Friend, 3=Guts, 4=Wit, 5=Group, -1=none. */
    private fun classifyBadgePixel(r: Int, g: Int, b: Int): Int =
        when {
            b >= 200 && g >= 130 && r <= 135 && (b - r) >= 100 -> 0
            g >= 160 && b in 100..205 && r <= 110 && (g - r) >= 85 -> 4
            g >= 155 && r in 55..185 && b <= 100 && (g - b) >= 100 && (g - r) >= 35 -> 5
            r >= 205 && g in 135..230 && b <= 95 && (r - b) >= 130 -> 2
            r >= 205 && g in 90..165 && b in 65..140 && (r - b) >= 95 && (r - g) >= 75 && (b - g) <= 15 -> 1
            r >= 205 && g in 65..170 && b in 125..220 && (r - g) >= 75 && (b - g) >= 18 -> 3
            else -> -1
        }
}
