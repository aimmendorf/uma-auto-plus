package com.steve1316.uma_android_automation.utils

import com.steve1316.uma_android_automation.bot.HypeTier
import com.steve1316.uma_android_automation.bot.LessonCardKind
import com.steve1316.uma_android_automation.bot.PerformancePointType

/**
 * Pixel probes and geometry for the Grand Concert scenario ("Brighter Together Our Grand
 * Concert", community name "Grand Live"), added to Global on 2026-07-22 22:00 UTC.
 *
 * Every constant here was measured on the maintainer's own launch-night captures at
 * 1080x1920 (see src/test/resources/fixtures/grandconcert/PROVENANCE.md) and is pinned by
 * fixture tests, following the same Android-free pattern as [SparkScreenProbes]: the runtime
 * wraps a Bitmap in a [SparkPixelSampler], the JUnit fixtures wrap a decoded PNG. Probes that take the
 * capture size read their points in the [ScreenBand] measured on a tall phone (fixtures/tallphone).
 *
 * Scope discipline: only screens the maintainer has actually captured are probed here. An
 * unknown screen must stay unknown and reach the manual-handoff boundary instead of being
 * driven blind.
 */

/** Measured geometry of the mandatory "Quick Mode Settings" dialog shown when a career starts.
 * The dialog is new to the maintainer's captures (it is a general game feature rather than a
 * Grand Concert one), and it blocks career start until a choice is confirmed. */
object QuickModeGeometry {
    /** Green title band ("Quick Mode Settings"), measured (152, 215, 62). */
    const val HEADER_X = 540
    const val HEADER_Y = 491

    /** Radio-button column and the four row centers (pitch ~121 px). */
    const val RADIO_X = 104
    val ROW_YS = listOf(818, 941, 1062, 1182)

    /** Wide green Confirm button, measured (166, 220, 76). */
    const val CONFIRM_X = 540
    const val CONFIRM_Y = 1377

    /** The dialog dims its backdrop to pure black, unlike every in-career dialog, which is the
     * cheapest structural signal that this specific dialog is up. */
    const val BACKDROP_X = 540
    const val BACKDROP_Y = 200

    /** OCR band for the dialog title, used to positively identify the dialog by text. */
    val TITLE_OCR_REGION = intArrayOf(240, 455, 600, 76)

    /** OCR band for one option row's label (x offset past the radio button). */
    fun optionOcrRegion(index: Int): IntArray = intArrayOf(230, ROW_YS[index] - 32, 700, 64)
}

/** The four Quick Mode choices, in the order the dialog lists them. [wire] is the persisted
 * settings value and must not change once shipped. */
enum class QuickModeOption(val wire: String, val label: String) {
    DONT_USE("dont_use", "Don't use Quick Mode"),
    SHORTEN_ALL("shorten_all", "Shorten all events"),
    SCENARIO_ONLY("scenario_only", "Only shorten scenario events"),
    TRAINEE_ONLY("trainee_only", "Only shorten trainee events"),
    ;

    val rowIndex: Int get() = entries.indexOf(this)

    companion object {
        fun fromWire(wire: String?): QuickModeOption? = entries.firstOrNull { it.wire == wire?.trim() }
    }
}

/** Dialog header / title-band green, measured (152, 215, 62) on both Quick Mode captures. */
private fun isDialogGreen(r: Int, g: Int, b: Int): Boolean = g >= 150 && g - r >= 40 && g - b >= 100

/** Wide advance-button green, measured (166, 220, 76). */
private fun isButtonGreen(r: Int, g: Int, b: Int): Boolean = g >= 180 && r <= 210 && g - r >= 30 && g - b >= 80

/** A selected radio reads (133..135, 206..207, 34..35); an unselected one reads (217..218,
 * 216..217, 221..222). The two populations are separated by ~180 in the blue channel and by
 * the green-minus-blue sign, so no ambiguous band is needed here. */
private fun isRadioSelected(r: Int, g: Int, b: Int): Boolean = g >= 170 && g - b >= 100 && g - r >= 40

private fun isRadioUnselected(r: Int, g: Int, b: Int): Boolean = r >= 190 && g >= 190 && b >= 190

/** Near-black dimmed backdrop (0, 0, 0) behind the Quick Mode card. */
private fun isBlackBackdrop(r: Int, g: Int, b: Int): Boolean = r <= 24 && g <= 24 && b <= 24

/**
 * Structural signature of the Quick Mode Settings dialog: the green title band, the pale card
 * body, four radio slots that each read as exactly one of selected/unselected, the wide green
 * Confirm, and the pure-black backdrop above the card.
 */
fun quickModeDialogPresent(sampler: SparkPixelSampler): Boolean {
    val (hr, hg, hb) = meanRgb(sampler, QuickModeGeometry.HEADER_X, QuickModeGeometry.HEADER_Y)
    if (!isDialogGreen(hr, hg, hb)) return false
    val (br, bg, bb) = meanRgb(sampler, QuickModeGeometry.BACKDROP_X, QuickModeGeometry.BACKDROP_Y)
    if (!isBlackBackdrop(br, bg, bb)) return false
    val (cr, cg, cb) = meanRgb(sampler, QuickModeGeometry.CONFIRM_X, QuickModeGeometry.CONFIRM_Y)
    if (!isButtonGreen(cr, cg, cb)) return false
    return QuickModeGeometry.ROW_YS.all { y ->
        val (r, g, b) = meanRgb(sampler, QuickModeGeometry.RADIO_X, y)
        isRadioSelected(r, g, b) || isRadioUnselected(r, g, b)
    }
}

/**
 * Which Quick Mode row is currently selected, or null when the rows do not read as exactly one
 * selection. Null is the safe answer: the caller must never confirm a dialog whose state it
 * cannot prove, and must never infer "probably the first one".
 */
fun quickModeSelectedIndex(sampler: SparkPixelSampler): Int? {
    val selected =
        QuickModeGeometry.ROW_YS.indices.filter { i ->
            val (r, g, b) = meanRgb(sampler, QuickModeGeometry.RADIO_X, QuickModeGeometry.ROW_YS[i])
            isRadioSelected(r, g, b)
        }
    return selected.singleOrNull()
}

/** Geometry for the Grand Concert career screen's scenario button. */
object GrandConcertTheme {
    /** The locked scenario button ("?") sits between Recreation and Races on the career screen's
     * second action row. Only its LOCKED appearance has been captured. */
    const val LESSON_SLOT_X = 663
    const val LESSON_SLOT_Y = 1690
}

private const val GC_TALL_CAPTURE_SCAN_MAX_OFFSET = 240
private const val GC_TALL_CAPTURE_SCAN_STEP = 6

private fun gcScaleX(x1080: Int, width: Int): Int =
    (x1080 * width / 1080.0).toInt().coerceIn(0, (width - 1).coerceAtLeast(0))

private fun gcClampedMeanRgb(
    sampler: SparkPixelSampler,
    cx: Int,
    cy: Int,
    width: Int,
    height: Int,
): Triple<Int, Int, Int> {
    var rSum = 0
    var gSum = 0
    var bSum = 0
    for (dy in -2..2) {
        val py = (cy + dy).coerceIn(0, height - 1)
        for (dx in -2..2) {
            val px = (cx + dx).coerceIn(0, width - 1)
            val argb = sampler.argb(px, py)
            rSum += (argb ushr 16) and 0xFF
            gSum += (argb ushr 8) and 0xFF
            bSum += argb and 0xFF
        }
    }
    return Triple(rSum / 25, gSum / 25, bSum / 25)
}

private fun grandConcertCareerMarkersAt(
    sampler: SparkPixelSampler,
    width: Int,
    height: Int,
    canonicalYOffset: Int,
): Boolean {
    val scale = width / 1080.0
    fun yAt(y1080: Int): Int = ((y1080 + canonicalYOffset) * scale).toInt()
    if (yAt(975) >= height) return false
    val (tr, tg, tb) = gcClampedMeanRgb(sampler, gcScaleX(GrandConcertHypeGauge.TITLE_X, width), yAt(GrandConcertHypeGauge.TITLE_Y), width, height)
    if (!(tb >= 220 && tr >= 170 && tb - tg >= 30 && tr - tg >= 10)) return false
    val (hr, hg, hb) = gcClampedMeanRgb(sampler, gcScaleX(GrandConcertTrainingGeometry.PANEL_HEADER_X, width), yAt(GrandConcertTrainingGeometry.PANEL_HEADER_Y), width, height)
    if (!(hr in 160..210 && hg in 130..180 && hb >= 225)) return false
    val checks =
        listOf<(Int, Int, Int) -> Boolean>(
            { r, g, b -> b >= 210 && g in 150..210 && r <= 110 },
            { r, g, b -> r >= 225 && g <= 120 && b in 80..140 },
            { r, g, b -> r >= 225 && g in 105..165 && b in 160..220 },
            { r, g, b -> r >= 220 && g in 160..215 && b in 90..150 },
            { r, g, b -> r in 135..195 && g <= 150 && b >= 220 },
        )
    var ok = 0
    for (i in 0..4) {
        val (r, g, b) = gcClampedMeanRgb(sampler, gcScaleX(GrandConcertTrainingGeometry.PERF_TAB_X - 2, width), yAt(GrandConcertTrainingGeometry.PANEL_CHIP_YS[i]), width, height)
        if (checks[i](r, g, b)) ok++
    }
    return ok >= 4
}

/**
 * True when two independent Grand-Concert-only main-screen markers are both present in the top
 * band: the Performance Points panel (lavender header plus at least four of the five Da/Pa/Vo/Vi/Co
 * colour chips in vertical order) and the Hype Level title band. Sits well above the bottom action
 * row and does not depend on the seasonal stat-row colour, so an animated chibi covering the Races
 * button during Summer Camp still proves Grand Concert without false-matching Trackblazer's pink
 * stat header or any non-GC screen. On tall captures whose stored cutout inset is stale, scans
 * bounded top-band offsets requiring both markers at the same offset.
 */
fun grandConcertCareerScreenMarkersPresent(
    screen: SparkPixelSampler,
    width: Int = 1080,
    height: Int = 1920,
): Boolean {
    if (width < 500 || height < 1000) return false
    if (grandConcertPerformancePanelPresent(screen, width, height) &&
        grandConcertHypeGaugePresent(screen.onScreen(ScreenBand.TOP, width, height))
    ) {
        return true
    }
    val ref16x9Height = (width * 1920L / 1080L).toInt()
    if (height > ref16x9Height) {
        val maxCanonicalOffset = (((height - ref16x9Height) * 1080.0 / width).toInt()).coerceAtMost(GC_TALL_CAPTURE_SCAN_MAX_OFFSET)
        var offset = 0
        while (offset <= maxCanonicalOffset) {
            if (grandConcertCareerMarkersAt(screen, width, height, canonicalYOffset = offset)) return true
            offset += GC_TALL_CAPTURE_SCAN_STEP
        }
        if (maxCanonicalOffset % GC_TALL_CAPTURE_SCAN_STEP != 0 &&
            grandConcertCareerMarkersAt(screen, width, height, canonicalYOffset = maxCanonicalOffset)
        ) {
            return true
        }
    }
    return false
}

/** Observed state of the scenario / Lessons button on the career screen. All four states now
 * have a real launch-night capture (LOCKED on turn 1; UNLOCKED_SCHEDULED after a song was
 * scheduled). UNLOCKED (unlocked, nothing scheduled yet) has no dedicated capture, so it is
 * detected by composition - lit button, no Scheduled badge - and is proven by the pure
 * classifier rather than a fixture; that gap is documented in PROVENANCE. */
enum class LessonSlotState {
    /** Grey, unsaturated disc: the scenario mechanic has not unlocked yet. */
    LOCKED,

    /** The Lessons button is lit, with nothing scheduled. */
    UNLOCKED,

    /** The Lessons button is lit and carries a pink "Scheduled" badge (a lesson is queued). */
    UNLOCKED_SCHEDULED,

    /** Unreadable. Must NOT be coerced to LOCKED. */
    UNKNOWN,
}

/** The pink "Scheduled" badge above the Lessons button, measured (255, 105, 154). */
const val LESSON_SCHEDULED_BADGE_X = 663
const val LESSON_SCHEDULED_BADGE_Y = 1610

/** The song-note (♪) marker to the right of the Lessons label when a lesson is scheduled,
 * measured (216, 130, 210). */
const val LESSON_NOTE_MARKER_X = 760
const val LESSON_NOTE_MARKER_Y = 1655

private fun isScheduledBadgePink(r: Int, g: Int, b: Int): Boolean = r >= 230 && g <= 150 && b in 110..200 && r - g >= 90

/** True when the pink "Scheduled" badge is present above the Lessons button. Detected
 * independently of the button state so the two signals cannot mask each other. */
fun grandConcertScheduledBadgePresent(sampler: SparkPixelSampler): Boolean {
    val (r, g, b) = meanRgb(sampler, LESSON_SCHEDULED_BADGE_X, LESSON_SCHEDULED_BADGE_Y)
    return isScheduledBadgePink(r, g, b)
}

/** True when the scheduled song-note marker is present by the Lessons label. */
fun grandConcertLessonNoteMarkerPresent(sampler: SparkPixelSampler): Boolean {
    val (r, g, b) = meanRgb(sampler, LESSON_NOTE_MARKER_X, LESSON_NOTE_MARKER_Y)
    // Magenta/purple note glyph: red and blue elevated, green suppressed.
    return r >= 170 && b >= 170 && r - g >= 50 && b - g >= 50
}

/**
 * Reads the scenario / Lessons button slot into one of the four states. The locked disc is a flat
 * mid-grey (measured (99, 97, 100)); the unlocked Lessons button reads much lighter (measured
 * (186, 188, 205)). The Scheduled badge, checked independently, upgrades UNLOCKED to
 * UNLOCKED_SCHEDULED. A too-dark-to-be-lit but not-grey sample is UNKNOWN, never coerced to
 * LOCKED.
 */
fun grandConcertLessonSlotState(
    screen: SparkPixelSampler,
    width: Int = 1080,
    height: Int = 1920,
): LessonSlotState {
    val sampler = screen.onScreen(ScreenBand.BOTTOM, width, height)
    val (r, g, b) = meanRgb(sampler, GrandConcertTheme.LESSON_SLOT_X, GrandConcertTheme.LESSON_SLOT_Y)
    val maxC = maxOf(r, g, b)
    val minC = minOf(r, g, b)
    val lit = maxC >= 150
    if (lit) {
        return if (grandConcertScheduledBadgePresent(sampler)) LessonSlotState.UNLOCKED_SCHEDULED else LessonSlotState.UNLOCKED
    }
    val greyish = (maxC - minC) <= 18
    val midLuma = maxC in 60..149
    return if (greyish && midLuma) LessonSlotState.LOCKED else LessonSlotState.UNKNOWN
}

/**
 * The Lesson list and Concert-Info screen geometry, measured on the 2026-07-23 captures. These
 * screens are ultimately distinguished by their header OCR text; the pixel probes here corroborate
 * the layout so a fixture can pin it and a mis-detection fails a test instead of a career.
 */
object GrandConcertLessonGeometry {
    /** The dialog family (Confirmation / Schedule / Scheduling Complete / Concert Info) shares a
     * bright green header band, measured (130, 206, 11) at x=180. The full-screen dialogs put it at
     * the very top; the smaller Scheduling Complete dialog puts it mid-screen. */
    const val HEADER_GREEN_X = 180
    const val HEADER_TOP_Y = 88
    const val HEADER_MID_Y = 610

    /** The Lesson list's dark-blue top band (its "Performance Points" pill sits on it), measured
     * (44, 60, 121). */
    const val LIST_TOP_BAND_X = 180
    const val LIST_TOP_BAND_Y = 78

    /** The five balance badges across the top of the lesson list. */
    val BALANCE_BADGE_XS = listOf(120, 305, 490, 675, 860)
    const val BALANCE_ROW_Y = 185

    /** Card header centres (green=technique, purple=song), the gold "Learnable!" marker above the
     * kind badge, and the coloured/greyed cost strip. */
    val CARD_HEADER_YS = listOf(375, 783, 1190)
    val CARD_LEARNABLE_YS = listOf(338, 746, 1154)
    val CARD_COST_STRIP_YS = listOf(675, 1083, 1490)
    const val CARD_KIND_BADGE_X = 880
    const val CARD_COST_STRIP_X = 460

    /** The red "Not enough performance points" band, present only on the Schedule dialog. */
    const val SHORTFALL_BAND_Y = 1596
    const val SHORTFALL_X_START = 300
    const val SHORTFALL_X_END = 780

    /** Concert Info's pale-green "Set List" sub-header, measured (225, 243, 202). */
    const val CONCERT_SETLIST_HEADER_X = 60
    const val CONCERT_SETLIST_HEADER_Y = 826

    /** The Lesson list's bottom-left "Back" button, its own exit to the career screen. Measured on
     * song_list.png. This is the read-only prowl's safe way out: it leaves the shop without learning
     * or scheduling, unlike a stray tap on a card or the Learn/Schedule button. */
    const val LIST_BACK_X = 125
    const val LIST_BACK_Y = 1848

    // OCR regions (x, y, w, h) on 1080x1920, read live.
    val LIST_HEADER_OCR_REGION = intArrayOf(0, 10, 360, 60)
    val DIALOG_HEADER_OCR_REGION = intArrayOf(300, 66, 480, 62)
    fun balanceOcrRegion(i: Int): IntArray = intArrayOf(BALANCE_BADGE_XS[i] + 40, BALANCE_ROW_Y - 30, 110, 60)
    fun cardTitleOcrRegion(i: Int): IntArray = intArrayOf(80, CARD_HEADER_YS[i] - 30, 640, 60)
    fun cardMasteryOcrRegion(i: Int): IntArray = intArrayOf(400, CARD_HEADER_YS[i] + 98, 620, 60)
    fun cardConcertOcrRegion(i: Int): IntArray = intArrayOf(400, CARD_HEADER_YS[i] + 200, 620, 60)

    /** One of card [card]'s five per-type cost cells (type 0..4 = Da, Pa, Vo, Vi, Co). The cost strip
     * spans x[300,1020] in five even 144px cells; the number sits in the right half of each. Width 68
     * (not the full cell) so the rightmost Co cell clears the strip's rounded purple border, which was
     * bleeding into the crop and nulling the Co read on affordable cards. Cost digits are high-contrast
     * dark-brown on an affordable card; an unaffordable card greys them out and OCR of those is best
     * effort, but the decider skips unaffordable cards anyway. */
    fun cardCostCellOcrRegion(card: Int, type: Int): IntArray =
        intArrayOf(300 + 144 * type + 66, CARD_COST_STRIP_YS[card] - 28, 68, 58)

    val POINTS_LEFT_OVER_OCR_REGION = intArrayOf(170, 1500, 740, 60)

    /** The learn/schedule confirmation dialog. The card title is OCR'd for the caller's verifyAgainst
     * gate and the kind pill corroborates it; the "Confirmation" vs "Schedule" header uses
     * DIALOG_HEADER_OCR_REGION, and the affordable-vs-shortfall split uses
     * grandConcertScheduleShortfallPresent. Measured on the 2026-07-24 song-confirm capture. */
    val CONFIRM_TITLE_OCR_REGION = intArrayOf(90, 150, 660, 70)
    val CONFIRM_KIND_PILL_OCR_REGION = intArrayOf(760, 150, 250, 60)
    const val CONFIRM_KIND_PILL_X = 885
    const val CONFIRM_KIND_PILL_Y = 180

    /** The two confirmation buttons: the green Learn/Schedule (bottom-right) and Cancel (bottom-left). */
    const val CONFIRM_AFFIRMATIVE_X = 775
    const val CONFIRM_AFFIRMATIVE_Y = 1772
    const val CONFIRM_CANCEL_X = 300
    const val CONFIRM_CANCEL_Y = 1772

    val CONCERT_INDEX_OCR_REGION = intArrayOf(300, 185, 480, 90)
    val CONCERT_HYPE_OCR_REGION = intArrayOf(380, 305, 320, 62)
    val CONCERT_SONGS_OCR_REGION = intArrayOf(620, 388, 140, 56)
}

/** Bright green dialog header, measured (130, 206, 11): green dominant, red mid, blue near zero. */
private fun isLessonDialogGreen(r: Int, g: Int, b: Int): Boolean = g >= 170 && g - r >= 55 && g - b >= 130

/** True when the Lesson list is on screen: the dark-blue top band plus ANY card header that reads
 * as a technique (green) or song (purple) card.
 *
 * Any of the three headers proves the list; requiring specifically card 0 cost a real career-end
 * drain twice on 2026-07-26. The career-end list greys out a whole unaffordable card (header
 * included), card 0 happened to be unaffordable, its header read UNKNOWN, and "the list did not
 * open" fired with the list fully painted and a Learnable card sitting in slot 2
 * (fixture technique_list_career_end_dimmed). */
fun grandConcertLessonListPresent(
    sampler: SparkPixelSampler,
    width: Int = 1080,
    height: Int = 1920,
): Boolean {
    val (tr, tg, tb) = meanRgb(sampler.onScreen(ScreenBand.TOP, width, height), GrandConcertLessonGeometry.LIST_TOP_BAND_X, GrandConcertLessonGeometry.LIST_TOP_BAND_Y)
    val darkBlueTop = tb >= 100 && tb - tr >= 40 && tb - tg >= 30 && tr < 120
    if (!darkBlueTop) return false
    return GrandConcertLessonGeometry.CARD_HEADER_YS.indices.any {
        grandConcertLessonCardKind(sampler, it, width, height) != LessonCardKind.UNKNOWN
    }
}

/** True when a full-screen lesson/concert dialog (Confirmation / Schedule / Concert Info) is up:
 * the green header band at the very top. */
fun grandConcertDialogHeaderPresent(
    screen: SparkPixelSampler,
    width: Int = 1080,
    height: Int = 1920,
): Boolean {
    val sampler = screen.onScreen(ScreenBand.DIALOG, width, height)
    val (r, g, b) = meanRgb(sampler, GrandConcertLessonGeometry.HEADER_GREEN_X, GrandConcertLessonGeometry.HEADER_TOP_Y)
    return isLessonDialogGreen(r, g, b)
}

/** The skill list's Learn "Confirmation" shares the header, but its row under the pill is grey (241, 241, 241) against (150, 219, 70) / (171, 130, 245). */
fun grandConcertLessonConfirmationPresent(
    sampler: SparkPixelSampler,
    width: Int = 1080,
    height: Int = 1920,
): Boolean {
    if (!grandConcertDialogHeaderPresent(sampler, width, height)) return false
    val (r, g, b) = meanRgb(sampler.onScreen(ScreenBand.DIALOG, width, height), GrandConcertLessonGeometry.CONFIRM_KIND_PILL_X, GrandConcertLessonGeometry.CONFIRM_KIND_PILL_Y)
    return maxOf(r, g, b) - minOf(r, g, b) >= 60
}

/** True when the "Scheduling Complete" dialog is up: the green header sits mid-screen (a smaller
 * centred dialog over the dimmed list) rather than at the very top. */
fun grandConcertSchedulingCompletePresent(sampler: SparkPixelSampler): Boolean {
    val (tr, tg, tb) = meanRgb(sampler, GrandConcertLessonGeometry.HEADER_GREEN_X, GrandConcertLessonGeometry.HEADER_TOP_Y)
    val (mr, mg, mb) = meanRgb(sampler, GrandConcertLessonGeometry.HEADER_GREEN_X, GrandConcertLessonGeometry.HEADER_MID_Y)
    return !isLessonDialogGreen(tr, tg, tb) && isLessonDialogGreen(mr, mg, mb)
}

/** True when the Schedule dialog's red "Not enough performance points" shortfall band is present -
 * the signal that separates the unaffordable Schedule dialog from the affordable Learn dialog. */
fun grandConcertScheduleShortfallPresent(
    screen: SparkPixelSampler,
    width: Int = 1080,
    height: Int = 1920,
): Boolean {
    val sampler = screen.onScreen(ScreenBand.DIALOG, width, height)
    var hits = 0
    var x = GrandConcertLessonGeometry.SHORTFALL_X_START
    while (x <= GrandConcertLessonGeometry.SHORTFALL_X_END) {
        val p = sampler.argb(x, GrandConcertLessonGeometry.SHORTFALL_BAND_Y)
        val r = (p shr 16) and 0xFF
        val g = (p shr 8) and 0xFF
        val b = p and 0xFF
        if (r > 180 && g < 130 && b < 110) hits++
        x += 6
    }
    return hits >= 10
}

/** True when the Concert Info screen is up: its top green header plus the pale-green "Set List"
 * sub-header. */
fun grandConcertConcertInfoPresent(sampler: SparkPixelSampler): Boolean {
    if (!grandConcertDialogHeaderPresent(sampler)) return false
    val (r, g, b) = meanRgb(sampler, GrandConcertLessonGeometry.CONCERT_SETLIST_HEADER_X, GrandConcertLessonGeometry.CONCERT_SETLIST_HEADER_Y)
    // Pale green sub-header: green elevated over red and blue, but far paler than the top band.
    return g >= 210 && g - b >= 25 && g - r >= 10
}

/** The kind of a lesson-list card from its header-bar colour: green bar = technique, purple bar =
 * song. Returns UNKNOWN when neither.
 *
 * The bar carries white title text, so a single fixed sample point lands on a letter for long titles
 * (e.g. "Zero Is Where the Center Stands!") and misreads as UNKNOWN. Instead the whole bar row is
 * polled and only the SATURATED pixels are averaged: the bar colour is saturated while the white text
 * and the pale kind pill are not, so the average is the bar colour regardless of where the text sits. */
fun grandConcertLessonCardKind(
    screen: SparkPixelSampler,
    cardIndex: Int,
    width: Int = 1080,
    height: Int = 1920,
): LessonCardKind {
    val sampler = screen.onScreen(ScreenBand.MIDDLE, width, height)
    if (cardIndex !in GrandConcertLessonGeometry.CARD_HEADER_YS.indices) return LessonCardKind.UNKNOWN
    val y = GrandConcertLessonGeometry.CARD_HEADER_YS[cardIndex]
    var rs = 0
    var gs = 0
    var bs = 0
    var n = 0
    var x = 80
    while (x <= 860) {
        val (r, g, b) = meanRgb(sampler, x, y)
        if (maxOf(r, g, b) - minOf(r, g, b) >= 40) {
            rs += r
            gs += g
            bs += b
            n++
        }
        x += 20
    }
    if (n < 4) return LessonCardKind.UNKNOWN
    val r = rs / n
    val g = gs / n
    val b = bs / n
    return when {
        g >= 170 && g - b >= 60 && g - r >= 20 -> LessonCardKind.TECHNIQUE
        b >= 190 && b - g >= 20 && r >= 140 -> LessonCardKind.SONG
        // Career-end grey-out tiers: the career-end list dims a whole unaffordable card to
        // roughly 0.6x brightness with the hue preserved, which drops the header below the
        // absolute gates above while the channel differences survive. Measured dim technique
        // headers (101,138,65) and (97,137,58) against bright 215-222 on the same frame
        // (fixture technique_list_career_end_dimmed). The dim song tier is scaled from the
        // bright song numbers (172,144,235), not yet observed dim in the wild. Both tiers
        // hold zero false positives across every grandconcert fixture (2026-07-26 sweep).
        g in 110..169 && g - b >= 45 && g - r >= 25 -> LessonCardKind.TECHNIQUE
        b in 110..189 && b - g >= 10 && b - r >= 25 && r >= 80 -> LessonCardKind.SONG
        else -> LessonCardKind.UNKNOWN
    }
}

/** True when card [cardIndex] is affordable, read from its cost strip: an affordable strip is
 * bright coloured (max channel high), an unaffordable one is darkened. The gold "Learnable!"
 * marker is the corroborating signal in [grandConcertCardLearnableMarker]. */
fun grandConcertCardAffordable(sampler: SparkPixelSampler, cardIndex: Int): Boolean {
    if (cardIndex !in GrandConcertLessonGeometry.CARD_COST_STRIP_YS.indices) return false
    val (r, g, b) = meanRgb(sampler, GrandConcertLessonGeometry.CARD_COST_STRIP_X, GrandConcertLessonGeometry.CARD_COST_STRIP_YS[cardIndex])
    return maxOf(r, g, b) >= 200
}

/** True when card [cardIndex] shows the gold "Learnable!" marker above its kind badge. */
fun grandConcertCardLearnableMarker(sampler: SparkPixelSampler, cardIndex: Int): Boolean {
    if (cardIndex !in GrandConcertLessonGeometry.CARD_LEARNABLE_YS.indices) return false
    val (r, g, b) = meanRgb(sampler, GrandConcertLessonGeometry.CARD_KIND_BADGE_X, GrandConcertLessonGeometry.CARD_LEARNABLE_YS[cardIndex])
    // Gold marker text: red and green high, blue low (measured (203, 161, 64)).
    return r >= 180 && g >= 140 && b <= 110 && r - b >= 90
}

/**
 * Geometry and probes for the Grand Concert TRAINING screen (facility selected, preview shown).
 * Measured on the 2026-07-23 capture MuMu-20260723-022350-839.png (Guts Lvl 1 selected). All
 * coordinates are 1080x1920.
 *
 * The load-bearing probe here is [selectedTrainingPerformanceRows]: the performance type a
 * training grants is RANDOM PER TURN, so it is read from the screen (which Performance Points
 * row carries the gold "+N" gain annotation) rather than inferred from the facility. This is the
 * pixel half of the same rule the model enforces in GrandConcertFacilityModel.
 */
object GrandConcertTrainingGeometry {
    /** The five Performance Points rows in the left panel, top to bottom: Da, Pa, Vo, Vi, Co. The
     * row order is fixed and is how a row maps to a [PerformancePointType]. */
    val PERF_ROW_YS = listOf(575, 672, 772, 868, 965)
    val PERF_ROW_TYPES =
        listOf(
            PerformancePointType.DANCE,
            PerformancePointType.PASSION,
            PerformancePointType.VOCAL,
            PerformancePointType.VISUAL,
            PerformancePointType.COMPOSURE,
        )

    /** The coloured type tab on the left edge of each performance row (used to cross-check the
     * row order against the tab colour). */
    const val PERF_TAB_X = 48

    /** The full box a "+N" gain glyph occupies relative to its row's y. The glyph is a warm
     * gradient (gold at the top fading to red-orange at the bottom) and its baseline floats up
     * to ~45 px above the row line (measured across the 2026-07-27 telemetry corpus: 0008_POWER
     * put the whole glyph at rowY-41..rowY+13), so a single-line scan at the row y grazes the
     * faded edge and misses. The box is scanned per-pixel instead. */
    const val PERF_GAIN_BOX_X_START = 195
    const val PERF_GAIN_BOX_X_END = 335
    const val PERF_GAIN_BOX_Y_ABOVE = 45
    const val PERF_GAIN_BOX_Y_BELOW = 25

    /** Minimum warm-pixel samples (stride 2) for a row box to count as carrying a gain glyph.
     * Corpus calibration over 1150 row boxes: the smallest real one-digit glyph measures 81+,
     * so 90 keeps every observed glyph. Warm alone is NOT sufficient - see the white floor. */
    const val PERF_GAIN_MIN_WARM_SAMPLES = 90

    /** Minimum white-outline samples that must accompany the warm fill. Warm background art can
     * flood a row box (the launch fixture's trainee wears a red jacket right of the panel: warm
     * 164 on a row with no gain; Bakushin's stage art reads warm 315), but art has no thick
     * white outline: measured art tops out at 37 white samples while the faintest real glyph
     * reads 115+, so 100 sits in a 3x gap. */
    const val PERF_GAIN_MIN_WHITE_SAMPLES = 100

    /** Pink "Performance Points" header band centre, flat (183, 155, 249) on every capture. */
    const val PANEL_HEADER_X = 105
    const val PANEL_HEADER_Y = 492

    /** The coloured type chips on the panel's left edge, top to bottom Da/Pa/Vo/Vi/Co. Measured
     * pixel-identical across launch-night and 2026-07-27 telemetry frames. */
    val PANEL_CHIP_YS = listOf(580, 676, 772, 868, 964)

    /** The five facility buttons' per-turn type-icon centres (the small coloured hex badge on the
     * upper-left of each button). The SELECTED facility hides its badge behind the training's
     * special-effect art, so its type is read from the gain annotation instead. */
    val FACILITY_ICON_POINTS =
        listOf(
            StatNameSlot.SPEED to (100 to 1502),
            StatNameSlot.STAMINA to (286 to 1502),
            StatNameSlot.POWER to (474 to 1502),
            StatNameSlot.GUTS to (690 to 1480),
            StatNameSlot.WIT to (853 to 1502),
        )

    /** The blue "Failure N%" pill above the facility row. */
    const val FAILURE_PILL_X = 730
    const val FAILURE_PILL_Y = 1415

    // OCR regions (x, y, width, height) on 1080x1920, fed to the live OCR path. The fixture tests
    // pin that each stays in-frame and sits on the right content; the numbers themselves are read
    // live, matching how every other OCR region in this codebase is handled.
    val FAILURE_OCR_REGION = intArrayOf(640, 1392, 180, 60)
    val SELECTED_FACILITY_BANNER_OCR_REGION = intArrayOf(150, 300, 620, 48)

    /** The balance VALUE digits only. The "/N" cap line sits directly below (measured: value
     * digits span rowY-38..rowY+10, the cap line rowY+15..rowY+45), and the original 62-tall
     * region caught both: a small value like "5" OCR'd as the cap ("200"), which zeroed every
     * deficit the training bias needed and disarmed the point steering on the 2026-07-27
     * validation run. The region now ends at rowY+6, clear of the cap line by 9 px. */
    fun perfBalanceOcrRegion(rowIndex: Int): IntArray = intArrayOf(72, PERF_ROW_YS[rowIndex] - 38, 108, 44)

    fun perfMorePillOcrRegion(rowIndex: Int): IntArray = intArrayOf(70, PERF_ROW_YS[rowIndex] - 72, 130, 40)

    /** OCR band for the floating "+N" gain amount beside row [rowIndex], sized to the measured
     * glyph box (see [PERF_GAIN_BOX_Y_ABOVE]). */
    fun perfGainAmountOcrRegion(rowIndex: Int): IntArray = intArrayOf(185, PERF_ROW_YS[rowIndex] - 48, 165, 78)
}

/** A facility slot, kept probe-local so the Android-free probe layer does not depend on the
 * bot's StatName enum ordering. Maps to StatName by name in the caller. */
enum class StatNameSlot { SPEED, STAMINA, POWER, GUTS, WIT }

/** Blue "Failure" pill background, measured (14, 150, 252). */
private fun isFailurePillBlue(r: Int, g: Int, b: Int): Boolean = b >= 200 && b - r >= 120 && g in 110..210

/** True when the training screen's Failure pill is present where expected. Cheap structural
 * confirmation that a training preview is actually on screen before trusting the OCR regions. */
fun grandConcertTrainingFailurePillPresent(sampler: SparkPixelSampler): Boolean {
    val (r, g, b) = meanRgb(sampler, GrandConcertTrainingGeometry.FAILURE_PILL_X, GrandConcertTrainingGeometry.FAILURE_PILL_Y)
    return isFailurePillBlue(r, g, b)
}

/** A "+N" gain-glyph fill pixel. The glyph is a warm vertical gradient, gold (253, 198, 117) at
 * the top fading to red-orange (240, 113, 80) at the bottom, so the test spans the whole warm
 * family; the white outline (g > 235) and the blue-leaning art behind the panel both fail it.
 * The original launch-night calibration only saw the gold mid-band and silently missed glyphs
 * sampled on their red half - measured 2026-07-27 when the telemetry corpus read zero gains on
 * frames whose "+N" was plainly visible. */
private fun isGainWarm(r: Int, g: Int, b: Int): Boolean = r >= 225 && b <= 175 && r - b >= 60 && g <= 235

/**
 * The Performance Points rows that carry a "+N" gain annotation, i.e. the type(s) the currently
 * selected training grants this turn. Normally one row (single type); two when friendship
 * training splits the gain. Read from the screen precisely because the mapping is not fixed to
 * the facility.
 *
 * Detection is a per-pixel count over each row's measured glyph box (the glyph floats above the
 * row line and grades gold to red, so a single-line single-hue scan misses; see
 * [GrandConcertTrainingGeometry.PERF_GAIN_BOX_Y_ABOVE]) and a row must show BOTH the warm fill
 * and the glyph's thick white outline - warm background art (a red jacket, stage lighting) has
 * no outline and is rejected by the white floor. At most two rows are returned, best counts
 * first, because a training never grants more than two types; any third candidate is art noise
 * by construction.
 */
fun selectedTrainingPerformanceRows(
    screen: SparkPixelSampler,
    width: Int = 1080,
    height: Int = 1920,
): List<Int> {
    val sampler = screen.onScreen(ScreenBand.TOP, width, height)
    val counted = mutableListOf<Pair<Int, Int>>()
    for (i in GrandConcertTrainingGeometry.PERF_ROW_YS.indices) {
        val y = GrandConcertTrainingGeometry.PERF_ROW_YS[i]
        var warm = 0
        var white = 0
        var oy = y - GrandConcertTrainingGeometry.PERF_GAIN_BOX_Y_ABOVE
        while (oy <= y + GrandConcertTrainingGeometry.PERF_GAIN_BOX_Y_BELOW) {
            var ox = GrandConcertTrainingGeometry.PERF_GAIN_BOX_X_START
            while (ox <= GrandConcertTrainingGeometry.PERF_GAIN_BOX_X_END) {
                val p = sampler.argb(ox, oy)
                val r = (p shr 16) and 0xFF
                val g = (p shr 8) and 0xFF
                val b = p and 0xFF
                if (isGainWarm(r, g, b)) {
                    warm++
                } else if (r >= 236 && g >= 236 && b >= 231) {
                    white++
                }
                ox += 2
            }
            oy += 2
        }
        if (warm >= GrandConcertTrainingGeometry.PERF_GAIN_MIN_WARM_SAMPLES &&
            white >= GrandConcertTrainingGeometry.PERF_GAIN_MIN_WHITE_SAMPLES
        ) {
            counted.add(i to warm)
        }
    }
    return counted.sortedByDescending { it.second }.take(2).map { it.first }.sorted()
}

/** True when the training screen's Performance Points panel is on screen: the pink header band
 * plus at least four of the five coloured type chips on the panel's left edge (one chip may be
 * grazed by a floating overlay without invalidating the panel). This is the structural gate for
 * every panel read; the Failure-pill probe is NOT suitable because the pill follows the selected
 * facility across the screen. */
fun grandConcertPerformancePanelPresent(
    screen: SparkPixelSampler,
    width: Int = 1080,
    height: Int = 1920,
): Boolean {
    val sampler = screen.onScreen(ScreenBand.TOP, width, height)
    val (hr, hg, hb) = meanRgb(sampler, GrandConcertTrainingGeometry.PANEL_HEADER_X, GrandConcertTrainingGeometry.PANEL_HEADER_Y)
    if (!(hr in 160..210 && hg in 130..180 && hb >= 225)) return false
    val checks =
        listOf<(Int, Int, Int) -> Boolean>(
            { r, g, b -> b >= 210 && g in 150..210 && r <= 110 },
            { r, g, b -> r >= 225 && g <= 120 && b in 80..140 },
            { r, g, b -> r >= 225 && g in 105..165 && b in 160..220 },
            { r, g, b -> r >= 220 && g in 160..215 && b in 90..150 },
            { r, g, b -> r in 135..195 && g <= 150 && b >= 220 },
        )
    var ok = 0
    for (i in 0..4) {
        val (r, g, b) = meanRgb(sampler, GrandConcertTrainingGeometry.PERF_TAB_X - 2, GrandConcertTrainingGeometry.PANEL_CHIP_YS[i])
        if (checks[i](r, g, b)) ok++
    }
    return ok >= 4
}

/** The performance type(s) the selected training grants this turn, mapped from the annotated
 * rows. Empty when none could be read. */
fun selectedTrainingPerformanceTypes(sampler: SparkPixelSampler): List<PerformancePointType> =
    selectedTrainingPerformanceRows(sampler).map { GrandConcertTrainingGeometry.PERF_ROW_TYPES[it] }

/**
 * Classifies a performance-type icon colour into its [PerformancePointType]. Thresholds measured
 * on the five live icons: Dance blue (37..90, 150..180, 228..250), Passion red (255, 93, 89),
 * Vocal pink (255, 138, 193), Visual yellow (237, 171, 40), Composure violet (170, 140, 243).
 * Returns null on an unsaturated or ambiguous sample rather than guessing.
 */
fun classifyPerformanceIconColor(r: Int, g: Int, b: Int): PerformancePointType? {
    if (maxOf(r, g, b) - minOf(r, g, b) < 45) return null
    // VOCAL (pink) must be tested before COMPOSURE (violet): both are blue-elevated, but pink
    // keeps red high (r >= 225) while violet lets blue dominate red (b - r >= 40). Testing
    // COMPOSURE first would swallow pink.
    return when {
        r >= 220 && g < 135 && b < 135 -> PerformancePointType.PASSION
        b >= 200 && r < 160 && g < 190 -> PerformancePointType.DANCE
        r >= 225 && b >= 150 && r - g >= 70 && b > g -> PerformancePointType.VOCAL
        b >= 195 && b - r >= 40 -> PerformancePointType.COMPOSURE
        r >= 200 && g >= 135 && b < 110 -> PerformancePointType.VISUAL
        else -> null
    }
}

/** The per-turn performance type shown on each facility button, by facility slot. A facility
 * whose badge is hidden (the selected one) or unreadable maps to null. This is the direct pixel
 * evidence that the per-turn mapping is read from the screen, not assumed. */
fun grandConcertFacilityIconTypes(sampler: SparkPixelSampler): Map<StatNameSlot, PerformancePointType?> {
    val out = LinkedHashMap<StatNameSlot, PerformancePointType?>()
    for ((slot, xy) in GrandConcertTrainingGeometry.FACILITY_ICON_POINTS) {
        val dominant = dominantSaturated(sampler, xy.first, xy.second, 14)
        out[slot] = dominant?.let { classifyPerformanceIconColor(it.first, it.second, it.third) }
    }
    return out
}

/** The mean of the saturated pixels in a window, used for the small hex badges: a single
 * strongest-pixel sample grabs whatever edge pixel is most saturated (the red art abutting the
 * Wit badge fooled it), whereas the badge dominates its own window, so its mean is stable.
 * Null when too few pixels clear the saturation floor to be a real badge. */
private fun dominantSaturated(sampler: SparkPixelSampler, cx: Int, cy: Int, rad: Int): Triple<Int, Int, Int>? {
    var rs = 0
    var gs = 0
    var bs = 0
    var n = 0
    var oy = -rad
    while (oy <= rad) {
        var ox = -rad
        while (ox <= rad) {
            val p = sampler.argb(cx + ox, cy + oy)
            val r = (p shr 16) and 0xFF
            val g = (p shr 8) and 0xFF
            val b = p and 0xFF
            if (maxOf(r, g, b) - minOf(r, g, b) >= 55) {
                rs += r
                gs += g
                bs += b
                n++
            }
            ox += 2
        }
        oy += 2
    }
    return if (n >= 12) Triple(rs / n, gs / n, bs / n) else null
}

/** The "Hype Level" gauge that appears at the top-left of the career screen once the scenario
 * mechanic is active (the purple titled gauge, measured (211, 191, 255) title over a violet
 * gauge). Structural presence only. */
object GrandConcertHypeGauge {
    const val TITLE_X = 120
    const val TITLE_Y = 305
    val TITLE_OCR_REGION = intArrayOf(20, 285, 210, 44)
}

fun grandConcertHypeGaugePresent(sampler: SparkPixelSampler): Boolean {
    val (r, g, b) = meanRgb(sampler, GrandConcertHypeGauge.TITLE_X, GrandConcertHypeGauge.TITLE_Y)
    // Pale violet title band: blue highest, red elevated, green suppressed relative to blue.
    return b >= 220 && r >= 170 && b - g >= 30 && r - g >= 10
}

/**
 * The "Complete Career" screen a finished (or failed) Grand Concert career lands on. None of the
 * shared screen checks recognise it and the URA career-end template scores ~0.55 on it, so before
 * this probe existed the run spiraled through the unknown-screen ladder here (observed 2026-07-23,
 * twelve consecutive unknown-screen ticks on a failed Tosen Jordan career).
 *
 * Anchors, all measured on the career_complete.png fixture (the bot's own RGB-verified capture):
 * the flat purple "Remaining Performance Points" banner fill, the five balance-type icons sitting
 * between the white rows of the balance strip, and the pink Complete Career button. Position
 * separates this from the lesson list, which shows the same balance-strip artwork near the top of
 * the screen rather than at y ~1350.
 */
object GrandConcertCareerComplete {
    /** Interior points of the purple banner, avoiding the white label text. */
    val BANNER_POINTS = listOf(400 to 1250, 540 to 1250, 700 to 1250, 400 to 1290, 540 to 1290, 700 to 1290)

    /** Centre of each balance-type icon in the strip, in row order Da, Pa, Vo, Vi, Co. */
    val ICON_CELLS =
        listOf(
            (112 to 1352) to PerformancePointType.DANCE,
            (306 to 1355) to PerformancePointType.PASSION,
            (498 to 1352) to PerformancePointType.VOCAL,
            (684 to 1354) to PerformancePointType.VISUAL,
            (868 to 1352) to PerformancePointType.COMPOSURE,
        )

    /** Interior of the pink Complete Career button. */
    val COMPLETE_BUTTON_POINTS = listOf(450 to 1630, 540 to 1630, 630 to 1630)

    /** The Lessons button on THIS screen (bottom right, magenta interior (233, 92, 243)). Not the
     * career main screen's scenario slot, which sits elsewhere. */
    const val LESSONS_X = 900
    const val LESSONS_Y = 1615

    /** The Skills button on THIS screen (bottom left, cyan interior (53, 202, 220)). The URA
     * career-end Learn-button template does not exist on this layout. */
    const val SKILLS_X = 175
    const val SKILLS_Y = 1585
}

/**
 * The concert-pending screen ("Nth Concert" with the Goal ribbon over the Concert button), where
 * the career waits for the player to run a concert. Anchors measured identically on the 2nd and
 * 3rd Concert captures: the flat purple "Hype Level" banner (the same (183, 150, 255) asset the
 * Complete Career screen uses, but at y ~500 instead of ~1270) and the red Goal ribbon. The
 * concert-number text deliberately plays no part, so one probe covers all five concerts.
 */
object GrandConcertConcertPending {
    val HYPE_BANNER_POINTS = listOf(440 to 500, 540 to 500, 640 to 500, 440 to 516, 540 to 516, 640 to 516)

    /** Corners of the Goal ribbon, avoiding the folded/darker centre. */
    val GOAL_RIBBON_POINTS = listOf(700 to 1495, 840 to 1495, 700 to 1505, 840 to 1505)
}

fun grandConcertConcertPendingScreenPresent(
    sampler: SparkPixelSampler,
    width: Int = 1080,
    height: Int = 1920,
): Boolean {
    val top = sampler.onScreen(ScreenBand.TOP, width, height)
    val bottom = sampler.onScreen(ScreenBand.BOTTOM, width, height)
    val banner =
        GrandConcertConcertPending.HYPE_BANNER_POINTS.count { (x, y) ->
            val (r, g, b) = meanRgb(top, x, y)
            b >= 225 && b - g >= 70 && r in 150..215
        } >= 5
    if (!banner) return false
    val ribbon =
        GrandConcertConcertPending.GOAL_RIBBON_POINTS.count { (x, y) ->
            val (r, g, b) = meanRgb(bottom, x, y)
            r >= 225 && g <= 95 && b <= 95
        } >= 3
    return ribbon
}

/**
 * The band behind the pending screen's tier text: Great Hype is a pale rainbow (green over blue by 46 or more), Mild Hype pale violet
 * (blue over green by 10 or more, blue 230 or more). Measured on grandconcert/concert_pending and tallphone grand_pending (Great),
 * tallphone concert_pending and concert4_pending (Mild); a vote, because sparkles move single points (one Mild point on an unmasked phone
 * frame read blue over green by only 7).
 */
object GrandConcertPendingHype {
    const val BAND_Y = 575
    val BAND_XS = listOf(300, 320, 340, 740, 760, 780)
    const val MIN_VOTES = 4
}

/** No Hype was never captured, so anything but the two measured bands reads UNKNOWN. Gated on the pending probe: the band alone matches green dialog buttons. */
fun grandConcertPendingHypeTier(
    sampler: SparkPixelSampler,
    width: Int = 1080,
    height: Int = 1920,
): HypeTier {
    if (!grandConcertConcertPendingScreenPresent(sampler, width, height)) return HypeTier.UNKNOWN
    val top = sampler.onScreen(ScreenBand.TOP, width, height)
    val band = GrandConcertPendingHype.BAND_XS.map { meanRgb(top, it, GrandConcertPendingHype.BAND_Y) }
    return when {
        band.count { (_, g, b) -> g - b >= 30 && b >= 120 } >= GrandConcertPendingHype.MIN_VOTES -> HypeTier.GREAT
        band.count { (_, g, b) -> b - g >= 8 && b >= 215 } >= GrandConcertPendingHype.MIN_VOTES -> HypeTier.MILD
        else -> HypeTier.UNKNOWN
    }
}

/**
 * The concert escort's screen states, all measured on the 2026-07-24 3rd Concert captures. The
 * escort only ever taps a control whose screen probe passed on the current frame; everything else
 * waits and eventually hands off.
 */
object GrandConcertEscort {
    /** The Concert button on the pending screen (tap target only; the probe is the pending screen). */
    const val CONCERT_BUTTON_X = 765
    const val CONCERT_BUTTON_Y = 1635

    /** "Ready to start the concert?" dialog: green header band and the green Start button. */
    val CONFIRM_HEADER_POINTS = listOf(300 to 490, 780 to 490)
    val CONFIRM_START_POINTS = listOf(700 to 1377, 850 to 1377)
    const val CONFIRM_START_X = 775
    const val CONFIRM_START_Y = 1377

    /** The playback skip control: a white disc at the bottom right with a brown glyph. */
    const val SKIP_GLYPH_X = 1000
    const val SKIP_GLYPH_Y = 1850
    val SKIP_DISC_WHITE_POINTS = listOf(975 to 1870, 1025 to 1840)

    /** The menu and close glyphs that can take the same disc have no ink on the skip glyph's bar. */
    val SKIP_GLYPH_BAR_POINTS = listOf(1001 to 1815, 1001 to 1827, 1001 to 1839)

    /** Some performances show a three-bar menu button in the skip disc; a tap opens a Skip/Rotate pill and turns it into a close cross. */
    val PLAYBACK_MENU_BAR_POINTS = listOf(955 to 1804, 1000 to 1804, 955 to 1826, 1000 to 1826, 955 to 1850, 1000 to 1850)
    val PLAYBACK_MENU_GAP_POINTS = listOf(977 to 1815, 977 to 1838)
    const val PLAYBACK_MENU_X = 977
    const val PLAYBACK_MENU_Y = 1826

    val PLAYBACK_MENU_CROSS_INK_POINTS = listOf(977 to 1826)
    val PLAYBACK_MENU_CROSS_CLEAR_POINTS = listOf(955 to 1826, 1000 to 1826)
    val MENU_SKIP_GLYPH_INK_POINTS = listOf(996 to 1536, 996 to 1548, 996 to 1561, 958 to 1548, 977 to 1548)
    val MENU_SKIP_GLYPH_CLEAR_POINTS = listOf(966 to 1560, 985 to 1560, 977 to 1515, 977 to 1630)

    /** Label region (x, y, width, height); the ink minimum is below 395 on the capture and above 0 with the menu closed. */
    val MENU_SKIP_LABEL_REGION = intArrayOf(950, 1588, 56, 31)
    const val MENU_SKIP_LABEL_MIN_INK = 120
    const val MENU_SKIP_X = 977
    const val MENU_SKIP_Y = 1548

    /** The green Next button shared by the result banner and the schedule overview. */
    val NEXT_BUTTON_GREEN_POINTS = listOf(420 to 1668, 660 to 1668)
    const val NEXT_BUTTON_X = 540
    const val NEXT_BUTTON_Y = 1668

    /** The "Bonuses Updated!" acknowledgment that follows a concert once queued concert bonuses
     * activate (Close / Confirm over the career screen). Close DISMISSES it; Confirm opens the
     * Active Concert Bonuses detail panel instead (learned the hard way on the second validation
     * career's first concert, where the escort confirmed itself onto the panel). */
    val BONUSES_CONFIRM_POINTS = listOf(700 to 1250, 850 to 1250)
    const val BONUSES_CLOSE_X = 300
    const val BONUSES_CLOSE_Y = 1250

    /** The "Active Concert Bonuses" detail panel (green title band, Close-only). Reached via the
     * Bonuses Updated dialog's Confirm; closed with its wide white Close button. The purple
     * "Bonus Effects" band is the discriminator against the lesson Learn dialog, whose card
     * header band sits at the same height as this panel's title. */
    val ACTIVE_BONUSES_TITLE_POINTS = listOf(150 to 490, 930 to 490)
    val ACTIVE_BONUSES_EFFECTS_BAND_POINTS = listOf(300 to 577, 780 to 577)
    val ACTIVE_BONUSES_CLOSE_POINTS = listOf(420 to 1378, 660 to 1378)
    const val ACTIVE_BONUSES_CLOSE_X = 540
    const val ACTIVE_BONUSES_CLOSE_Y = 1378

    /** The Grand Concert's "ON STAGE!" huddle (the scenario's Inspiration-style interstitial):
     * a vivid pink-purple medallion centred at (540, 1100). One tap on it proceeds. */
    val ON_STAGE_MEDALLION_POINTS = listOf(460 to 1100, 540 to 1030, 620 to 1100, 540 to 1170)
    const val ON_STAGE_TAP_X = 540
    const val ON_STAGE_TAP_Y = 1100

    /** The Grand finale's start confirmation is taller than the numbered concerts' and carries a
     * "Skip the Grand Concert cutscene" checkbox. The purple "Hype Level" banner above the
     * checkbox marks the variant; the points sit in the banner's side margins because the white
     * banner text washes out a neighborhood mean taken through it. The checkbox glyph means
     * (211,212,212) unchecked and (157,211,77) checked on the finale captures. */
    val GRAND_CONFIRM_HYPE_BANNER_POINTS = listOf(452 to 982, 628 to 982)
    const val GRAND_CONFIRM_CHECKBOX_X = 258
    const val GRAND_CONFIRM_CHECKBOX_Y = 1185
}

/** Escort-dialog green: the same family as the lesson dialogs' header and affirmative. */
private fun isEscortGreen(r: Int, g: Int, b: Int): Boolean = g >= 180 && g - r >= 55 && g - b >= 120

/** True when the "Ready to start the concert?" confirmation dialog is up: its green header band
 * (vertically centred, unlike the full-height lesson dialogs) plus the green Start button. */
fun grandConcertConcertConfirmPresent(
    screen: SparkPixelSampler,
    width: Int = 1080,
    height: Int = 1920,
): Boolean {
    val sampler = screen.onScreen(ScreenBand.DIALOG, width, height)
    val header =
        GrandConcertEscort.CONFIRM_HEADER_POINTS.count { (x, y) ->
            val (r, g, b) = meanRgb(sampler, x, y)
            isEscortGreen(r, g, b)
        } == 2
    if (!header) return false
    return GrandConcertEscort.CONFIRM_START_POINTS.count { (x, y) ->
        val (r, g, b) = meanRgb(sampler, x, y)
        isEscortGreen(r, g, b)
    } == 2
}

/** State of the Grand finale confirm's cutscene-skip checkbox. ABSENT on the numbered concerts'
 * dialog, which has no Hype Level banner and no checkbox. */
enum class GrandCutsceneCheckbox { ABSENT, UNCHECKED, CHECKED }

/** Reads the cutscene-skip checkbox on an open start confirmation. The purple Hype Level banner
 * gates the read so the numbered concerts' shorter dialog reports ABSENT; the checkbox itself is
 * classified by its glyph color (gray unchecked, escort-green checked). */
fun grandConcertCutsceneCheckboxState(
    screen: SparkPixelSampler,
    width: Int = 1080,
    height: Int = 1920,
): GrandCutsceneCheckbox {
    val sampler = screen.onScreen(ScreenBand.DIALOG, width, height)
    val banner =
        GrandConcertEscort.GRAND_CONFIRM_HYPE_BANNER_POINTS.count { (x, y) ->
            val (r, g, b) = meanRgb(sampler, x, y)
            b >= 225 && b - g >= 70 && r in 150..215
        } == 2
    if (!banner) return GrandCutsceneCheckbox.ABSENT
    // The white box around the glyph dilutes the mean below the escort-green thresholds, so the
    // checked state gets its own softer classifier (checked mean (157,211,77), unchecked gray).
    val (r, g, b) = meanRgb(sampler, GrandConcertEscort.GRAND_CONFIRM_CHECKBOX_X, GrandConcertEscort.GRAND_CONFIRM_CHECKBOX_Y)
    val checked = g >= 180 && g - b >= 90 && g - r >= 35
    return if (checked) GrandCutsceneCheckbox.CHECKED else GrandCutsceneCheckbox.UNCHECKED
}

/** The 3D scene is too dynamic to anchor on, so playback is identified by the skip disc; the glyph's bar keeps the menu and close buttons from reading as a skip. */
fun grandConcertPlaybackSkipPresent(
    screen: SparkPixelSampler,
    width: Int = 1080,
    height: Int = 1920,
): Boolean {
    val sampler = screen.onScreen(ScreenBand.BOTTOM, width, height)
    val glyph = dominantSaturated(sampler, GrandConcertEscort.SKIP_GLYPH_X, GrandConcertEscort.SKIP_GLYPH_Y, 12)
    val brown = glyph != null && glyph.first >= 100 && glyph.first - glyph.third >= 60 && glyph.second in 40..110
    if (!brown) return false
    return skipDiscWhite(sampler) && allGlyphBrown(sampler, GrandConcertEscort.SKIP_GLYPH_BAR_POINTS)
}

fun grandConcertPlaybackMenuButtonPresent(
    screen: SparkPixelSampler,
    width: Int = 1080,
    height: Int = 1920,
): Boolean {
    val sampler = screen.onScreen(ScreenBand.BOTTOM, width, height)
    return skipDiscWhite(sampler) &&
        allGlyphBrown(sampler, GrandConcertEscort.PLAYBACK_MENU_BAR_POINTS) &&
        allGlyphClear(sampler, GrandConcertEscort.PLAYBACK_MENU_GAP_POINTS)
}

fun grandConcertPlaybackMenuSkipPresent(
    screen: SparkPixelSampler,
    width: Int = 1080,
    height: Int = 1920,
): Boolean {
    val sampler = screen.onScreen(ScreenBand.BOTTOM, width, height)
    val cross =
        skipDiscWhite(sampler) &&
            allGlyphBrown(sampler, GrandConcertEscort.PLAYBACK_MENU_CROSS_INK_POINTS) &&
            allGlyphClear(sampler, GrandConcertEscort.PLAYBACK_MENU_CROSS_CLEAR_POINTS)
    if (!cross) return false
    if (!allGlyphBrown(sampler, GrandConcertEscort.MENU_SKIP_GLYPH_INK_POINTS)) return false
    if (!allGlyphClear(sampler, GrandConcertEscort.MENU_SKIP_GLYPH_CLEAR_POINTS)) return false
    val (x0, y0, w, h) = GrandConcertEscort.MENU_SKIP_LABEL_REGION
    var ink = 0
    for (y in y0 until y0 + h) {
        for (x in x0 until x0 + w) {
            val p = sampler.argb(x, y)
            if (isGlyphBrown(red(p), green(p), blue(p))) ink++
        }
    }
    return ink >= GrandConcertEscort.MENU_SKIP_LABEL_MIN_INK
}

/** Glyph brown is lighter at the top of a glyph than at its foot. */
private fun isGlyphBrown(r: Int, g: Int, b: Int): Boolean = r >= 100 && r - b >= 80 && g in 40..130

private fun allGlyphBrown(sampler: SparkPixelSampler, points: List<Pair<Int, Int>>): Boolean =
    points.all { (x, y) ->
        val (r, g, b) = meanRgb(sampler, x, y)
        isGlyphBrown(r, g, b)
    }

private fun allGlyphClear(sampler: SparkPixelSampler, points: List<Pair<Int, Int>>): Boolean =
    points.all { (x, y) ->
        val (r, g, b) = meanRgb(sampler, x, y)
        minOf(r, g, b) >= 225
    }

private fun skipDiscWhite(sampler: SparkPixelSampler): Boolean = allGlyphClear(sampler, GrandConcertEscort.SKIP_DISC_WHITE_POINTS)

/** True when a concert result screen's green Next button is present (the Great/Success banner and
 * the schedule overview share the same control). */
fun grandConcertResultNextPresent(
    sampler: SparkPixelSampler,
    width: Int = 1080,
    height: Int = 1920,
): Boolean {
    val bottom = sampler.onScreen(ScreenBand.BOTTOM, width, height)
    return GrandConcertEscort.NEXT_BUTTON_GREEN_POINTS.count { (x, y) ->
        val (r, g, b) = meanRgb(bottom, x, y)
        isEscortGreen(r, g, b)
    } == 2
}

/** True when the "ON STAGE!" huddle is up: all four medallion points read the vivid pink-purple
 * disc. Observed on the Grand Concert (the finale's Inspiration-style interstitial); one tap on
 * the medallion proceeds to playback. */
fun grandConcertOnStagePresent(
    screen: SparkPixelSampler,
    width: Int = 1080,
    height: Int = 1920,
): Boolean {
    val sampler = screen.onScreen(ScreenBand.MIDDLE, width, height)
    return GrandConcertEscort.ON_STAGE_MEDALLION_POINTS.count { (x, y) ->
        val (r, g, b) = meanRgb(sampler, x, y)
        r >= 200 && b >= 230 && r - g >= 25 && b - g >= 25
    } == 4
}

/** True when the post-concert "Bonuses Updated!" acknowledgment is up: its green title band (a
 * softer gradient green than the dialog headers) plus the green Confirm at its own height. */
fun grandConcertBonusesUpdatedPresent(
    screen: SparkPixelSampler,
    width: Int = 1080,
    height: Int = 1920,
): Boolean {
    val sampler = screen.onScreen(ScreenBand.DIALOG, width, height)
    val title =
        listOf(540 to 655, 880 to 610).count { (x, y) ->
            val (r, g, b) = meanRgb(sampler, x, y)
            g >= 170 && g - b >= 60 && g - r >= 40
        } == 2
    if (!title) return false
    return GrandConcertEscort.BONUSES_CONFIRM_POINTS.count { (x, y) ->
        val (r, g, b) = meanRgb(sampler, x, y)
        isEscortGreen(r, g, b)
    } == 2
}

/** True when the "Active Concert Bonuses" detail panel is up: the strong green title band at its
 * own height plus the wide WHITE Close button (which separates it from the Start confirmation,
 * whose button at a similar height is green). */
fun grandConcertActiveBonusesPanelPresent(
    screen: SparkPixelSampler,
    width: Int = 1080,
    height: Int = 1920,
): Boolean {
    val sampler = screen.onScreen(ScreenBand.DIALOG, width, height)
    val title =
        GrandConcertEscort.ACTIVE_BONUSES_TITLE_POINTS.count { (x, y) ->
            val (r, g, b) = meanRgb(sampler, x, y)
            isEscortGreen(r, g, b)
        } == 2
    if (!title) return false
    val effectsBand =
        GrandConcertEscort.ACTIVE_BONUSES_EFFECTS_BAND_POINTS.count { (x, y) ->
            val (r, g, b) = meanRgb(sampler, x, y)
            b >= 225 && b - g >= 70 && r in 150..215
        } == 2
    if (!effectsBand) return false
    return GrandConcertEscort.ACTIVE_BONUSES_CLOSE_POINTS.count { (x, y) ->
        val (r, g, b) = meanRgb(sampler, x, y)
        minOf(r, g, b) >= 225
    } == 2
}

fun grandConcertCareerCompleteScreenPresent(
    screen: SparkPixelSampler,
    width: Int = 1080,
    height: Int = 1920,
): Boolean {
    val sampler = screen.onScreen(ScreenBand.BOTTOM, width, height)
    // Banner: flat (183, 150, 255) fill; require most points so one text stroke cannot veto.
    val banner =
        GrandConcertCareerComplete.BANNER_POINTS.count { (x, y) ->
            val (r, g, b) = meanRgb(sampler, x, y)
            b >= 225 && b - g >= 70 && r in 150..215
        } >= 4
    if (!banner) return false

    // Balance-type icons: each cell's saturated-pixel mean must classify as its expected type
    // (the icons carry white glyph text, so a plain point mean washes out - the saturated mean is
    // what the facility badges already use). Four of five, so one glare cannot veto the screen.
    val icons =
        GrandConcertCareerComplete.ICON_CELLS.count { (xy, expected) ->
            val dominant = dominantSaturated(sampler, xy.first, xy.second, 20)
            dominant?.let { classifyPerformanceIconColor(it.first, it.second, it.third) } == expected
        }
    if (icons < 4) return false

    val pinkButton =
        GrandConcertCareerComplete.COMPLETE_BUTTON_POINTS.count { (x, y) ->
            val (r, g, b) = meanRgb(sampler, x, y)
            r >= 225 && g in 70..160 && b in 110..200 && r - g >= 90
        } >= 2
    return pinkButton
}
