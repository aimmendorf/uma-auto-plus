package com.steve1316.uma_android_automation.utils

import com.steve1316.uma_android_automation.types.StatName
import com.steve1316.uma_android_automation.bot.GrandmastersActivityKind
import kotlin.math.abs
import kotlin.math.sqrt

enum class GoddessColor(val displayName: String) {
    RED("Darley Arabian"),
    BLUE("Godolphin Barb"),
    YELLOW("Byerley Turk"),
}

/** Observed state of one left-sidebar Fragments slot, distinguishing confirmed empty diamonds from occluded or unreadable slots. */
enum class FragmentSlotState {
    RED,
    BLUE,
    YELLOW,
    EMPTY,
    UNREADABLE,
    ;

    fun toGoddessColorOrNull(): GoddessColor? =
        when (this) {
            RED -> GoddessColor.RED
            BLUE -> GoddessColor.BLUE
            YELLOW -> GoddessColor.YELLOW
            EMPTY, UNREADABLE -> null
        }

    companion object {
        fun fromGoddessColorOrEmpty(color: GoddessColor?): FragmentSlotState =
            when (color) {
                GoddessColor.RED -> RED
                GoddessColor.BLUE -> BLUE
                GoddessColor.YELLOW -> YELLOW
                null -> EMPTY
            }
    }
}

enum class FragmentStat {
    SPEED,
    STAMINA,
    POWER,
    GUTS,
    WIT,
    SKILL_POINTS,
}

data class FragmentRead(
    val color: GoddessColor,
    val stat: FragmentStat?,
    val isDouble: Boolean,
)

/**
 * Pixel probes, verified 1080x1920 geometry, and pure policy helpers for Grandmasters screens.
 * Every probe runs through [SparkPixelSampler] so runtime bitmaps and JUnit PNG fixtures execute
 * the exact same code path.
 */
object GrandmastersGeometry {
    /** Special-race main screen (GR / WBC / SWBC) Race Day button center. */
    const val SPECIAL_RACE_BUTTON_X = 710
    const val SPECIAL_RACE_BUTTON_Y = 1620

    /** Main screen Tree button center (normal 4-button row, summer camp 3-button row, vs race-day layout). */
    const val TREE_BUTTON_NORMAL_X = 663
    const val TREE_BUTTON_NORMAL_Y = 1720
    const val TREE_BUTTON_CAMP_X = 540
    const val TREE_BUTTON_CAMP_Y = 1715
    const val TREE_BUTTON_RACEDAY_X = 894
    const val TREE_BUTTON_RACEDAY_Y = 1660

    /** Wisdom Acquired! dialog buttons (Close left, Confirm right). */
    const val WISDOM_DIALOG_CLOSE_X = 300
    const val WISDOM_DIALOG_CONFIRM_X = 775
    const val WISDOM_DIALOG_BUTTON_Y = 1250

    /** Insight Tree popup buttons (Close left, Absorb right). */
    const val TREE_CLOSE_X = 300
    const val TREE_ABSORB_X = 770
    const val TREE_BUTTON_Y = 1770

    /** Absorb Confirmation dialog buttons (Close left, Absorb right). */
    const val ABSORB_CONFIRM_CLOSE_X = 300
    const val ABSORB_CONFIRM_ACCEPT_X = 775
    const val ABSORB_CONFIRM_BUTTON_Y = 1375

    /** Paddock View Results gold padlock bounding box (top-left corner of the locked button). */
    const val PADLOCK_X_MIN = 225
    const val PADLOCK_X_MAX = 270
    const val PADLOCK_Y_MIN = 1690
    const val PADLOCK_Y_MAX = 1740

    /** Option row top Y coordinates on "Those Who Ran Before" (Godolphin, Darley, Byerley). */
    val GODDESS_CHOICE_ROW_TOP_YS = listOf(874, 1072, 1270)

    /** 8 left-sidebar Fragments panel slot boxes (4 rows x 2 cols, left-to-right, top-to-bottom). */
    val SIDEBAR_SLOT_BOXES =
        listOf(
            intArrayOf(43, 622, 108, 673),
            intArrayOf(136, 622, 201, 673),
            intArrayOf(43, 712, 108, 763),
            intArrayOf(136, 712, 201, 763),
            intArrayOf(43, 804, 108, 855),
            intArrayOf(136, 804, 201, 855),
            intArrayOf(43, 895, 108, 946),
            intArrayOf(136, 895, 201, 946),
        )

    /** Horizontal badge bounds (x0, x1) for each training facility in Speed..Wit order. */
    val TRAINING_BADGE_XS =
        listOf(
            StatName.SPEED to (62 to 126),
            StatName.STAMINA to (252 to 316),
            StatName.POWER to (446 to 510),
            StatName.GUTS to (638 to 702),
            StatName.WIT to (828 to 892),
        )
}

val GRANDMASTERS_GODDESS_CHOICE_NAMES = listOf("Godolphin Barb", "Darley Arabian", "Byerley Turk")

// Compact 12x12 bbox-centered white glyph masks (0..9 scale) calibrated from clean GM training badges.
private val STAT_ICON_TEMPLATES: Map<FragmentStat, FloatArray> =
    mapOf(
        FragmentStat.SPEED to decodeDigitTemplate("000005631000000007999862000003468999000039753245000059999961111289999991999999999980999999999960136899999930875325789910014687423500000012578300"),
        FragmentStat.STAMINA to decodeDigitTemplate("500000000000003531003430049997189994089999799998199999999999189999999999089999999997049999999994018999999981002899999930000289998200000016961000"),
        FragmentStat.POWER to decodeDigitTemplate("200269950000000899980000004999960000006453100000018830000000039940000000059930001100089930279971299930899998599991999999699993899999699998799997"),
        FragmentStat.GUTS to decodeDigitTemplate("300000610000000001840000000003970000000018992600000179994871001899999995006999999997008998999999009992867999007980340897003992010893000285003970"),
        FragmentStat.WIT to decodeDigitTemplate("400001110000000379986300038999999985699999999999258999999983013146664544049986565234069999996012089999991681089999980992014899981993000013422993"),
        FragmentStat.SKILL_POINTS to decodeDigitTemplate("000000000510000000002970000410028996000630001950001970000410007994000001179999510598699999845621029999787169007434431173007042140000007344132600"),
    )

// Compact 24x16 grayscale template for the "x2" double-fragment marker (0..9 scale).
private val X2_TEMPLATE: FloatArray =
    decodeDigitTemplate(
        "999987789767898768954677999999998689999976975477977787776699778986886467777656765688557985886546689868976655558985885643769989867975688866985663857999669856888658976565965888579568865589976556856888756478644445986656558878854688766664886665478747874688888874885665466445664566666664885566444575445444444446985466999999999999999999955556888878888877999999854545777777777634899999974446",
    )

private fun decodeDigitTemplate(digits: String): FloatArray = FloatArray(digits.length) { (digits[it] - '0') / 9f }

private fun ncc(a: FloatArray, b: FloatArray): Double {
    val n = a.size
    var ma = 0.0
    var mb = 0.0
    for (i in 0 until n) {
        ma += a[i]
        mb += b[i]
    }
    ma /= n
    mb /= n
    var num = 0.0
    var da = 0.0
    var db = 0.0
    for (i in 0 until n) {
        val va = a[i] - ma
        val vb = b[i] - mb
        num += va * vb
        da += va * va
        db += vb * vb
    }
    val denom = sqrt(da * db)
    return if (denom < 1e-6) -1.0 else num / denom
}

private fun gmMeanRgb(sampler: SparkPixelSampler, x: Int, y: Int, width: Int, height: Int): Triple<Int, Int, Int> {
    var rs = 0
    var gs = 0
    var bs = 0
    var count = 0
    for (dy in -1..1) {
        val py = (y + dy).coerceIn(0, height - 1)
        for (dx in -1..1) {
            val px = (x + dx).coerceIn(0, width - 1)
            val argb = sampler.argb(px, py)
            rs += (argb ushr 16) and 0xFF
            gs += (argb ushr 8) and 0xFF
            bs += argb and 0xFF
            count++
        }
    }
    return Triple(rs / count, gs / count, bs / count)
}

private fun gmScaleX(x: Int, width: Int): Int = (x * width / 1080.0).toInt().coerceIn(0, width - 1)

private fun gmScaleY(y: Int, band: ScreenBand, width: Int, height: Int): Int =
    gameY(y.toDouble(), band, width, height).toInt().coerceIn(0, height - 1)

private fun isGmHeaderCoralBar(r: Int, g: Int, b: Int): Boolean =
    r >= 205 && g >= 55 && b >= 45 && r - g >= 95 && r - b >= 95 && abs(g - b) <= 25

private fun isGmGoalCoralFill(r: Int, g: Int, b: Int): Boolean =
    r >= 200 && g >= 55 && b >= 45 && r - g >= 100 && r - b >= 100 && abs(g - b) <= 25

private fun isGmSubCalendarWarmFill(r: Int, g: Int, b: Int): Boolean =
    r >= 150 && g >= 55 && b >= 45 && r - g >= 55 && r - b >= 70 && g >= b && g - b <= 35

private fun isGmGoalCardWhite(r: Int, g: Int, b: Int): Boolean =
    r >= 235 && g >= 235 && b >= 235

private fun isGcLavenderGoalBadge(r: Int, g: Int, b: Int): Boolean =
    b >= 215 && r in 130..210 && g in 115..195 && b - r >= 45 && b - g >= 60 && r >= g - 10 && r - g <= 35

private fun isUnityCupCyanGoalBadge(r: Int, g: Int, b: Int): Boolean =
    b >= 200 && g >= 115 && r <= 95 && b > g && g - r >= 55 && b - r >= 120

private fun isCoralOrOrangeGoalBadge(r: Int, g: Int, b: Int): Boolean =
    r >= 200 && g in 55..155 && b in 45..130 && r >= g && g >= b - 15 && r - g >= 100 && r - b >= 100

private fun isTrackblazerYellowGoalBadge(r: Int, g: Int, b: Int): Boolean =
    r >= 200 && g in 150..225 && b <= 75 && r - g in 15..75 && r - b >= 150 && g - b >= 110

private fun isStockSkinGreenGoalBadge(r: Int, g: Int, b: Int): Boolean =
    g >= 170 && r in 45..160 && b in 45..155 && g - r >= 45 && g - b >= 45

private fun isStockSkinPinkGoalBadge(r: Int, g: Int, b: Int): Boolean =
    r >= 220 && g in 75..160 && b in 145..225 && r - g >= 75 && b - g >= 35

/**
 * Matches only real uncovered Goal-badge palettes at (295, 165): Grand Concert lavender, Unity Cup
 * cyan, Grandmasters coral, URA Finale orange, Trackblazer golden yellow, and stock-skin URA
 * trainee green/pink badges. Saturated primary covers (pure blue/red/yellow), muted chromatic cards
 * (such as a warm salmon event card), dark/light heads-up cards, and white modals all fail so a
 * covered Goal badge never reads header-clear.
 */
private fun isGoalBadgeUncovered(r: Int, g: Int, b: Int): Boolean =
    isGcLavenderGoalBadge(r, g, b) ||
        isUnityCupCyanGoalBadge(r, g, b) ||
        isCoralOrOrangeGoalBadge(r, g, b) ||
        isTrackblazerYellowGoalBadge(r, g, b) ||
        isStockSkinGreenGoalBadge(r, g, b) ||
        isStockSkinPinkGoalBadge(r, g, b)

/** Blank left calendar-card corner, Goal-badge anchor, upper-right clearance margin (above Trackblazer's Result Pts gauge), and Grandmasters header lower-right Goal margin (below upper status toasts). */
internal const val GM_CALENDAR_CARD_WHITE_X = 42
internal const val GM_CALENDAR_CARD_WHITE_Y = 180
internal const val GM_GOAL_BADGE_X = 295
internal const val GM_GOAL_BADGE_Y = 165
internal const val GM_GOAL_CARD_WHITE_X = 880
internal const val GM_GOAL_CARD_WHITE_Y = 115
internal const val GM_HEADER_GOAL_WHITE_X = 860
internal const val GM_HEADER_GOAL_WHITE_Y = 182

private const val TALL_CAPTURE_SCAN_MAX_OFFSET = 240
private const val TALL_CAPTURE_SCAN_STEP = 6

private fun scenarioTopHeaderClearAt(
    sampler: SparkPixelSampler,
    width: Int,
    height: Int,
    canonicalYOffset: Int,
    requireBorders: Boolean,
): Boolean {
    val scale = width / 1080.0
    fun yAt(y1080: Int): Int = ((y1080 + canonicalYOffset) * scale).toInt()
    if (yAt(205) >= height) return false
    val (lr, lg, lb) = gmMeanRgb(sampler, gmScaleX(GM_CALENDAR_CARD_WHITE_X, width), yAt(GM_CALENDAR_CARD_WHITE_Y), width, height)
    if (!isGmGoalCardWhite(lr, lg, lb)) return false
    val (gr, gg, gb) = gmMeanRgb(sampler, gmScaleX(GM_GOAL_BADGE_X, width), yAt(GM_GOAL_BADGE_Y), width, height)
    if (!isGoalBadgeUncovered(gr, gg, gb)) return false
    val (wr, wg, wb) = gmMeanRgb(sampler, gmScaleX(GM_GOAL_CARD_WHITE_X, width), yAt(GM_GOAL_CARD_WHITE_Y), width, height)
    if (!isGmGoalCardWhite(wr, wg, wb)) return false
    if (!requireBorders) return true
    val (btr, btg, btb) = gmMeanRgb(sampler, gmScaleX(600, width), yAt(110), width, height)
    if (minOf(btr, btg, btb) >= 220) return false
    val (bbr, bbg, bbb) = gmMeanRgb(sampler, gmScaleX(600, width), yAt(200), width, height)
    return minOf(bbr, bbg, bbb) < 225
}

/**
 * True when the left calendar card (42, 180), chromatic Goal badge (295, 165), and upper-right
 * Goal-card margin (880, 115) in the top band read clear, meaning no heads-up notification,
 * partial left/right cover, Connecting banner, or modal scrim is covering the top chrome. On tall
 * screens whose stored cutout inset is stale, falls back to scanning bounded offsets with
 * Goal-card border guards.
 */
fun scenarioTopBandGoalCardWhite(
    screen: SparkPixelSampler,
    width: Int = 1080,
    height: Int = 1920,
): Boolean {
    if (width < 500 || height < 250) return false
    val mapped = screen.onScreen(ScreenBand.TOP, width, height)
    if (scenarioTopHeaderClearAt(mapped, width, height, canonicalYOffset = 0, requireBorders = false)) return true
    val ref16x9Height = (width * 1920L / 1080L).toInt()
    if (height > ref16x9Height) {
        val maxCanonicalOffset = (((height - ref16x9Height) * 1080.0 / width).toInt()).coerceAtMost(TALL_CAPTURE_SCAN_MAX_OFFSET)
        var offset = 0
        while (offset <= maxCanonicalOffset) {
            if (scenarioTopHeaderClearAt(screen, width, height, canonicalYOffset = offset, requireBorders = true)) return true
            offset += TALL_CAPTURE_SCAN_STEP
        }
        if (maxCanonicalOffset % TALL_CAPTURE_SCAN_STEP != 0 &&
            scenarioTopHeaderClearAt(screen, width, height, canonicalYOffset = maxCanonicalOffset, requireBorders = true)
        ) {
            return true
        }
    }
    return false
}

private fun grandmastersTopHeaderAt(
    sampler: SparkPixelSampler,
    width: Int,
    height: Int,
    canonicalYOffset: Int,
): Boolean {
    val scale = width / 1080.0
    fun yAt(y1080: Int): Int = ((y1080 + canonicalYOffset) * scale).toInt()
    if (yAt(235) >= height) return false
    val (br, bg, bb) = gmMeanRgb(sampler, gmScaleX(115, width), yAt(78), width, height)
    if (!isGmHeaderCoralBar(br, bg, bb)) return false
    val (gr, gg, gb) = gmMeanRgb(sampler, gmScaleX(295, width), yAt(165), width, height)
    if (!isGmGoalCoralFill(gr, gg, gb)) return false
    val (sr, sg, sb) = gmMeanRgb(sampler, gmScaleX(42, width), yAt(230), width, height)
    if (!isGmSubCalendarWarmFill(sr, sg, sb)) return false
    val (wr, wg, wb) = gmMeanRgb(sampler, gmScaleX(GM_HEADER_GOAL_WHITE_X, width), yAt(GM_HEADER_GOAL_WHITE_Y), width, height)
    return isGmGoalCardWhite(wr, wg, wb)
}

private fun grandConcertTopHeaderAt(
    sampler: SparkPixelSampler,
    width: Int,
    height: Int,
    canonicalYOffset: Int,
): Boolean {
    val scale = width / 1080.0
    fun yAt(y1080: Int): Int = ((y1080 + canonicalYOffset) * scale).toInt()
    if (yAt(205) >= height) return false
    val (br, bg, bb) = gmMeanRgb(sampler, gmScaleX(115, width), yAt(78), width, height)
    if (!isGcLavenderGoalBadge(br, bg, bb)) return false
    val (gr, gg, gb) = gmMeanRgb(sampler, gmScaleX(GM_GOAL_BADGE_X, width), yAt(GM_GOAL_BADGE_Y), width, height)
    if (!isGcLavenderGoalBadge(gr, gg, gb)) return false
    val (lr, lg, lb) = gmMeanRgb(sampler, gmScaleX(GM_CALENDAR_CARD_WHITE_X, width), yAt(GM_CALENDAR_CARD_WHITE_Y), width, height)
    if (!isGmGoalCardWhite(lr, lg, lb)) return false
    val (wr, wg, wb) = gmMeanRgb(sampler, gmScaleX(GM_GOAL_CARD_WHITE_X, width), yAt(GM_GOAL_CARD_WHITE_Y), width, height)
    return isGmGoalCardWhite(wr, wg, wb)
}

/**
 * True when Grand Concert's lavender top-band career chrome (lavender calendar header bar at
 * (115, 78) and lavender Goal badge at (295, 165) beside white calendar/Goal margins) is present.
 * Proves Grand Concert positively on turn 1 before the Performance Points panel and Hype Level
 * gauge unlock, without trusting a non-lavender clear header from another scenario.
 */
fun grandConcertTopHeaderPresent(
    screen: SparkPixelSampler,
    width: Int = 1080,
    height: Int = 1920,
): Boolean {
    if (width < 500 || height < 200) return false
    val mapped = screen.onScreen(ScreenBand.TOP, width, height)
    if (grandConcertTopHeaderAt(mapped, width, height, canonicalYOffset = 0)) return true
    val ref16x9Height = (width * 1920L / 1080L).toInt()
    if (height > ref16x9Height) {
        val maxCanonicalOffset = (((height - ref16x9Height) * 1080.0 / width).toInt()).coerceAtMost(TALL_CAPTURE_SCAN_MAX_OFFSET)
        var offset = 0
        while (offset <= maxCanonicalOffset) {
            if (grandConcertTopHeaderAt(screen, width, height, canonicalYOffset = offset)) return true
            offset += TALL_CAPTURE_SCAN_STEP
        }
        if (maxCanonicalOffset % TALL_CAPTURE_SCAN_STEP != 0 &&
            grandConcertTopHeaderAt(screen, width, height, canonicalYOffset = maxCanonicalOffset)
        ) {
            return true
        }
    }
    return false
}

private fun isTreeCrystalYellow(r: Int, g: Int, b: Int): Boolean =
    r >= 210 && g >= 140 && b <= 120 && r - b >= 110

private fun isTreeCrystalBlue(r: Int, g: Int, b: Int): Boolean =
    b >= 180 && b - r >= 75 && g >= 70

private fun isTreeCoralBase(r: Int, g: Int, b: Int): Boolean =
    r >= 200 && g <= 105 && b <= 105 && r - g >= 115 && abs(g - b) <= 25

private fun grandmastersTreeSlotAt(
    screen: SparkPixelSampler,
    width: Int,
    height: Int,
    leftX0: Int,
    leftX1: Int,
    rightX0: Int,
    rightX1: Int,
    crystalY0: Int,
    crystalY1: Int,
    baseX0: Int,
    baseX1: Int,
    baseY0: Int,
    baseY1: Int,
): Boolean {
    val scale = width / 1080.0
    val ref16x9Height = (width * 1920L / 1080L).toInt()
    val bottomExtraY = (height - ref16x9Height).coerceAtLeast(0)
    fun sx(x1080: Int): Int = (x1080 * scale).toInt().coerceIn(0, width - 1)
    fun sy(y1920: Int): Int = (bottomExtraY + (y1920 * scale).toInt()).coerceIn(0, height - 1)

    var leftYellow = 0
    var leftBlue = 0
    var rightBlue = 0
    var rightYellow = 0
    for (y in crystalY0..crystalY1 step 4) {
        val py = sy(y)
        for (x in leftX0..leftX1 step 4) {
            val argb = screen.argb(sx(x), py)
            val r = (argb ushr 16) and 0xFF
            val g = (argb ushr 8) and 0xFF
            val b = argb and 0xFF
            if (isTreeCrystalYellow(r, g, b)) leftYellow++
            if (isTreeCrystalBlue(r, g, b)) leftBlue++
        }
        for (x in rightX0..rightX1 step 4) {
            val argb = screen.argb(sx(x), py)
            val r = (argb ushr 16) and 0xFF
            val g = (argb ushr 8) and 0xFF
            val b = argb and 0xFF
            if (isTreeCrystalBlue(r, g, b)) rightBlue++
            if (isTreeCrystalYellow(r, g, b)) rightYellow++
        }
    }
    if (leftYellow < 25 || rightBlue < 45 || leftBlue > 10 || rightYellow > 25) return false

    var coralBase = 0
    var whiteLabel = 0
    for (y in baseY0..baseY1 step 4) {
        val py = sy(y)
        for (x in baseX0..baseX1 step 4) {
            val argb = screen.argb(sx(x), py)
            val r = (argb ushr 16) and 0xFF
            val g = (argb ushr 8) and 0xFF
            val b = argb and 0xFF
            if (isTreeCoralBase(r, g, b)) coralBase++
            if (isGmGoalCardWhite(r, g, b)) whiteLabel++
        }
    }
    return coralBase >= 150 && whiteLabel >= 30
}

/**
 * True when the Grandmasters Tree button's lower crystals (gold left, blue right) and coral-red
 * white-labelled base show in either the normal-turn or race-day slot. Survives the pink "Wisdom
 * Ready" badge and pulse animation that hide the top edge from [ButtonTreeGrandmasters] template
 * matching, while staying negative on locked "?" slots and every other scenario's bottom row.
 */
fun grandmastersTreeButtonPresent(
    screen: SparkPixelSampler,
    width: Int = 1080,
    height: Int = 1920,
): Boolean {
    if (width < 500 || height < 800) return false
    // Normal-turn Tree button (center ~663, 1720)
    if (grandmastersTreeSlotAt(screen, width, height, 565, 635, 690, 760, 1655, 1735, 575, 750, 1725, 1790)) return true
    // Race-day Tree button (center ~894, 1660)
    return grandmastersTreeSlotAt(screen, width, height, 810, 875, 920, 985, 1580, 1645, 820, 970, 1645, 1705)
}

/**
 * True when the Grandmasters top-band career chrome is present: the coral-red calendar header strip,
 * the coral-red Goal/EX badge beside an undimmed white Goal card, and the warm coral/reddish
 * sub-calendar pill ("?" on turns 1-2 before the Insight Tree unlocks, "Until GR"/"Until WBC"/
 * "Until SWBC" or "FINISHED" on turns 3-78). Proves Grandmasters on turns 1-2 while the bottom-row
 * Tree slot is still a padlocked grey "?" shared with Grand Concert and Trackblazer, without
 * matching URA Finale, Unity Cup, Trackblazer, or Grand Concert career screens.
 */
fun grandmastersCareerScreenMarkersPresent(
    screen: SparkPixelSampler,
    width: Int = 1080,
    height: Int = 1920,
): Boolean {
    if (width < 500 || height < 250) return false
    val mapped = screen.onScreen(ScreenBand.TOP, width, height)
    if (grandmastersTopHeaderAt(mapped, width, height, canonicalYOffset = 0)) return true
    val ref16x9Height = (width * 1920L / 1080L).toInt()
    if (height > ref16x9Height) {
        val maxCanonicalOffset = (((height - ref16x9Height) * 1080.0 / width).toInt()).coerceAtMost(TALL_CAPTURE_SCAN_MAX_OFFSET)
        var offset = 0
        while (offset <= maxCanonicalOffset) {
            if (grandmastersTopHeaderAt(screen, width, height, canonicalYOffset = offset)) return true
            offset += TALL_CAPTURE_SCAN_STEP
        }
        if (maxCanonicalOffset % TALL_CAPTURE_SCAN_STEP != 0 &&
            grandmastersTopHeaderAt(screen, width, height, canonicalYOffset = maxCanonicalOffset)
        ) {
            return true
        }
    }
    return false
}

/** Counts Red (Darley), Blue (Godolphin), and Yellow (Byerley) HSV pixels inside a box (step=2). */
private fun countGoddessHsv(
    sampler: SparkPixelSampler,
    x0: Int,
    y0: Int,
    x1: Int,
    y1: Int,
    step: Int = 2,
): Triple<Int, Int, Int> {
    var red = 0
    var blue = 0
    var yellow = 0
    for (y in y0..y1 step step) {
        for (x in x0..x1 step step) {
            val argb = sampler.argb(x, y)
            val r = (argb ushr 16) and 0xFF
            val g = (argb ushr 8) and 0xFF
            val b = argb and 0xFF
            val mx = maxOf(r, g, b)
            val mn = minOf(r, g, b)
            val delta = mx - mn
            if (mx < 120 || delta == 0) continue
            val s = delta * 255 / mx
            if (s < 90) continue
            // OpenCV-style Hue in [0, 180)
            val hDeg =
                when (mx) {
                    r -> 60.0 * (((g - b).toDouble() / delta) % 6.0)
                    g -> 60.0 * ((b - r).toDouble() / delta + 2.0)
                    else -> 60.0 * ((r - g).toDouble() / delta + 4.0)
                }
            val h180 = ((if (hDeg < 0.0) hDeg + 360.0 else hDeg) / 2.0)
            when {
                h180 <= 12.0 || h180 >= 162.0 -> red++
                h180 in 95.0..130.0 -> blue++
                h180 in 15.0..38.0 && s >= 110 && mx >= 140 -> yellow++
            }
        }
    }
    return Triple(red, blue, yellow)
}

private fun dominantGoddessColor(red: Int, blue: Int, yellow: Int, minCount: Int, minRatio: Double = 1.6): GoddessColor? {
    val entries = listOf(GoddessColor.RED to red, GoddessColor.BLUE to blue, GoddessColor.YELLOW to yellow).sortedByDescending { it.second }
    val top = entries[0]
    val second = entries[1]
    if (top.second < minCount) return null
    if (second.second > 0 && top.second < second.second * minRatio) return null
    return top.first
}

/**
 * Predicts the Divine Wisdom color produced by an 8-fragment Insight Tree when deterministic.
 * Row-1 crystals take the left parent of each pair (slots 0, 2, 4, 6); row-2 crystals take slots 0
 * and 4. If both row-2 crystals match, that goddess wins; otherwise whichever of those two colors
 * appears more often across all 8 fragments wins (third color ignored). On an equal count between
 * distinct row-2 colors, the game flips a coin, so prediction returns null and callers read the
 * actual goddess from the "Wisdom Acquired!" dialog or the Insight Tree.
 */
fun predictWisdomColor(slots: List<GoddessColor?>): GoddessColor? {
    if (slots.size != 8 || slots.any { it == null }) return null
    val filled = slots.map { it!! }
    val leftRow2 = filled[0]
    val rightRow2 = filled[4]
    if (leftRow2 == rightRow2) return leftRow2
    val leftCount = filled.count { it == leftRow2 }
    val rightCount = filled.count { it == rightRow2 }
    if (leftCount == rightCount) return null
    return if (rightCount > leftCount) rightRow2 else leftRow2
}

/**
 * Resolves the ready Divine Wisdom color from deterministic 8-slot prediction first, falling back
 * to the actual goddess color read from the "Wisdom Acquired!" dialog or an Insight Tree peek when
 * the 8-slot count is tied (or when the sidebar is hidden on Finale race day).
 */
fun resolveReadyWisdomColor(
    slots: List<GoddessColor?>,
    observedDialogOrTreeColor: GoddessColor?,
): GoddessColor? = predictWisdomColor(slots) ?: observedDialogOrTreeColor

internal const val PROGENITORS_FRAGMENT_EVENT_PREFIX = "A Change of Pace with the Goddesses"

/**
 * True inside the 7-turn fragment-building windows immediately preceding turns 48 (Classic Arima
 * Kinen / WBC) and 72 (Senior Arima Kinen / SWBC): turns 41-47 and 65-71.
 */
fun isInProgenitorsRedWindow(day: Int): Boolean =
    day > 0 && ((48 - day) in 1..7 || (72 - day) in 1..7)

/**
 * Projects the 8-slot Fragments tree after a committed training grants [fragment] (1 copy normally,
 * 2 copies on an x2 badge), leaving an already-full 8/8 tree or null [fragment] unchanged.
 */
fun projectSlotsAfterTraining(
    slots: List<GoddessColor?>,
    fragment: FragmentRead?,
): List<GoddessColor?> {
    if (slots.size != 8 || fragment == null) return slots
    val firstEmpty = slots.indexOfFirst { it == null }
    if (firstEmpty < 0) return slots
    val copies = if (fragment.isDouble) 2 else 1
    val updated = slots.toMutableList()
    for (offset in 0 until copies) {
        val idx = firstEmpty + offset
        if (idx >= 8) break
        updated[idx] = fragment.color
    }
    return updated
}

/**
 * Chooses the fragment colour for "A Change of Pace with the Goddesses" in Grandmasters when the
 * next fragment lands in 1-based slot 1 (index 0) or slot 5 (index 4), or decides the count
 * between the slot-1 and slot-5 colours (indices 5..7 while `slot1 != slot5` and neither has
 * clinched a majority over the remaining empty slots). Returns null when normal stat weighting
 * should stay in charge (slots 2-4, full or clinched tree, or malformed slot list).
 */
fun chooseProgenitorsFragmentColor(
    slots: List<GoddessColor?>,
    day: Int,
    tieBreakColor: (GoddessColor, GoddessColor) -> GoddessColor = { c1, _ -> c1 },
): GoddessColor? {
    if (slots.size != 8) return null
    val nextIndex = slots.indexOfFirst { it == null }
    if (nextIndex < 0) return null
    if (slots.subList(nextIndex, 8).any { it != null }) return null
    val wantRed = isInProgenitorsRedWindow(day)
    return when (nextIndex) {
        0 -> if (wantRed) GoddessColor.RED else null
        in 1..3 -> null
        4 -> {
            val c1 = slots[0] ?: return null
            if (wantRed) GoddessColor.RED else c1
        }
        in 5..7 -> {
            val c1 = slots[0] ?: return null
            val c5 = slots[4] ?: return null
            if (c1 == c5) return null
            val count1 = slots.count { it == c1 }
            val count5 = slots.count { it == c5 }
            val remaining = 8 - nextIndex
            if (kotlin.math.abs(count1 - count5) > remaining) return null
            when {
                wantRed && (c1 == GoddessColor.RED || c5 == GoddessColor.RED) -> GoddessColor.RED
                count1 > count5 -> c1
                count5 > count1 -> c5
                else -> tieBreakColor(c1, c5)
            }
        }
        else -> null
    }
}

internal fun parseEventOptionFragmentColor(rewardText: String): GoddessColor? {
    val lower = rewardText.lowercase()
    return when {
        lower.contains("gain a red fragment") -> GoddessColor.RED
        lower.contains("gain a blue fragment") -> GoddessColor.BLUE
        lower.contains("gain a yellow fragment") -> GoddessColor.YELLOW
        else -> null
    }
}

fun selectProgenitorsFragmentEventOption(
    eventTitle: String,
    eventRewards: List<String>,
    selectionWeights: List<Int>,
    slots: List<GoddessColor?>,
    day: Int,
): Int? {
    if (!eventTitle.startsWith(PROGENITORS_FRAGMENT_EVENT_PREFIX, ignoreCase = true)) return null
    if (eventRewards.isEmpty() || selectionWeights.size != eventRewards.size) return null
    val indexByColor = LinkedHashMap<GoddessColor, Int>()
    eventRewards.forEachIndexed { idx, reward ->
        parseEventOptionFragmentColor(reward)?.let { color ->
            indexByColor.putIfAbsent(color, idx)
        }
    }
    if (indexByColor.size < 3) return null
    val desired =
        chooseProgenitorsFragmentColor(slots, day) { c1, c5 ->
            val w1 = selectionWeights.getOrElse(indexByColor.getValue(c1)) { 0 }
            val w5 = selectionWeights.getOrElse(indexByColor.getValue(c5)) { 0 }
            if (w5 > w1) c5 else c1
        } ?: return null
    return indexByColor[desired]
}

private fun gmScaledCount(baseAt1080: Int, width: Int): Int {
    val scale = width / 1080.0
    return (baseAt1080 * scale * scale).toInt().coerceAtLeast(1)
}

/**
 * True when a sidebar slot box matches the unoccluded empty Fragments diamond: a light neutral
 * grey fill (~216 RGB, low saturation) framed by its thin white outer bezel, with no dark scrim.
 */
private fun isEmptyGrandmastersSidebarSlot(
    sampler: SparkPixelSampler,
    x0: Int,
    y0: Int,
    x1: Int,
    y1: Int,
    step: Int = 2,
): Boolean {
    var total = 0
    var emptyGrey = 0
    var whiteBorder = 0
    var dark = 0
    for (y in y0..y1 step step) {
        for (x in x0..x1 step step) {
            val argb = sampler.argb(x, y)
            val r = (argb ushr 16) and 0xFF
            val g = (argb ushr 8) and 0xFF
            val b = argb and 0xFF
            val mx = maxOf(r, g, b)
            val mn = minOf(r, g, b)
            val s = if (mx > 0) (mx - mn) * 255 / mx else 0
            total++
            if (mx in 175..234 && s <= 25) emptyGrey++
            if (mn >= 235) whiteBorder++
            if (mx < 80) dark++
        }
    }
    if (total == 0 || dark > 0) return false
    return emptyGrey * 100 >= total * 55 && whiteBorder * 100 in (total * 4)..(total * 35)
}

/** Reads the 8 slots of the left Fragments sidebar with explicit [FragmentSlotState.EMPTY] vs [FragmentSlotState.UNREADABLE] states. */
fun readGrandmastersFragmentSlotStates(sampler: SparkPixelSampler, width: Int, height: Int): List<FragmentSlotState> {
    if (width < 720 || height < 1280) return List(8) { FragmentSlotState.UNREADABLE }
    val minHits = gmScaledCount(120, width)
    return GrandmastersGeometry.SIDEBAR_SLOT_BOXES.map { box ->
        val x0 = gmScaleX(box[0], width)
        val y0 = gmScaleY(box[1], ScreenBand.MIDDLE, width, height)
        val x1 = gmScaleX(box[2], width)
        val y1 = gmScaleY(box[3], ScreenBand.MIDDLE, width, height)
        val (r, b, y) = countGoddessHsv(sampler, x0, y0, x1, y1, step = 2)
        when (dominantGoddessColor(r, b, y, minCount = minHits)) {
            GoddessColor.RED -> FragmentSlotState.RED
            GoddessColor.BLUE -> FragmentSlotState.BLUE
            GoddessColor.YELLOW -> FragmentSlotState.YELLOW
            null -> if (isEmptyGrandmastersSidebarSlot(sampler, x0, y0, x1, y1, step = 2)) FragmentSlotState.EMPTY else FragmentSlotState.UNREADABLE
        }
    }
}

/** Reads the 8 slots of the left Fragments sidebar (null for empty or unreadable slots). */
fun readGrandmastersFragmentSlots(sampler: SparkPixelSampler, width: Int, height: Int): List<GoddessColor?> =
    readGrandmastersFragmentSlotStates(sampler, width, height).map { it.toGoddessColorOrNull() }

private fun classifyBadgeStatIcon(sampler: SparkPixelSampler, x0: Int, y0: Int, x1: Int, y1: Int, width: Int): FragmentStat? {
    val w = x1 - x0
    val h = y1 - y0
    if (w < 8 || h < 8) return null
    val mask = BooleanArray(w * h)
    var minX = w
    var maxX = -1
    var minY = h
    var maxY = -1
    var whiteCount = 0
    for (dy in 0 until h) {
        val py = y0 + dy
        for (dx in 0 until w) {
            val argb = sampler.argb(x0 + dx, py)
            val r = (argb ushr 16) and 0xFF
            val g = (argb ushr 8) and 0xFF
            val b = argb and 0xFF
            if (r >= 205 && g >= 205 && b >= 205) {
                mask[dy * w + dx] = true
                whiteCount++
                if (dx < minX) minX = dx
                if (dx > maxX) maxX = dx
                if (dy < minY) minY = dy
                if (dy > maxY) maxY = dy
            }
        }
    }
    if (whiteCount < gmScaledCount(20, width) || maxX - minX < 4 || maxY - minY < 4) return null
    val bw = maxX - minX + 1
    val bh = maxY - minY + 1
    val sampled = FloatArray(144)
    for (gy in 0 until 12) {
        val sy0 = minY + gy * bh / 12
        val sy1 = (minY + (gy + 1) * bh / 12).coerceAtLeast(sy0 + 1).coerceAtMost(maxY + 1)
        for (gx in 0 until 12) {
            val sx0 = minX + gx * bw / 12
            val sx1 = (minX + (gx + 1) * bw / 12).coerceAtLeast(sx0 + 1).coerceAtMost(maxX + 1)
            var hits = 0
            var total = 0
            for (sy in sy0 until sy1) {
                for (sx in sx0 until sx1) {
                    if (mask[sy * w + sx]) hits++
                    total++
                }
            }
            sampled[gy * 12 + gx] = if (total > 0) hits.toFloat() / total else 0f
        }
    }
    var bestStat: FragmentStat? = null
    var bestScore = -1.0
    for ((stat, tmpl) in STAT_ICON_TEMPLATES) {
        val sc = ncc(sampled, tmpl)
        if (sc > bestScore) {
            bestScore = sc
            bestStat = stat
        }
    }
    return if (bestScore >= 0.60) bestStat else null
}

private fun detectX2Marker(
    sampler: SparkPixelSampler,
    x0: Int,
    y0: Int,
    x1: Int,
    y1: Int,
    width: Int,
    height: Int,
): Boolean {
    val tw = (56 * width / 1080.0).toInt().coerceAtLeast(24)
    val th = (36 * width / 1080.0).toInt().coerceAtLeast(16)
    val rw = (x1 - x0).coerceAtLeast(0)
    val rh = (y1 - y0).coerceAtLeast(0)
    if (rw < tw || rh < th) return false
    // Pre-extract ROI grayscale luminance once so sliding-window NCC stays fast (<0.5ms).
    val gray = FloatArray(rw * rh)
    for (dy in 0 until rh) {
        val py = (y0 + dy).coerceIn(0, height - 1)
        for (dx in 0 until rw) {
            val argb = sampler.argb((x0 + dx).coerceIn(0, width - 1), py)
            val r = (argb ushr 16) and 0xFF
            val g = (argb ushr 8) and 0xFF
            val b = argb and 0xFF
            gray[dy * rw + dx] = (0.299f * r + 0.587f * g + 0.114f * b) / 255f
        }
    }
    val patch = FloatArray(24 * 16)
    var best = -1.0
    for (sy in 0..(rh - th) step 2) {
        for (sx in 0..(rw - tw) step 2) {
            for (gy in 0 until 16) {
                val py0 = sy + gy * th / 16
                val py1 = (sy + (gy + 1) * th / 16).coerceAtLeast(py0 + 1).coerceAtMost(sy + th)
                for (gx in 0 until 24) {
                    val px0 = sx + gx * tw / 24
                    val px1 = (sx + (gx + 1) * tw / 24).coerceAtLeast(px0 + 1).coerceAtMost(sx + tw)
                    var sum = 0f
                    var cnt = 0
                    for (py in py0 until py1) {
                        val rowOff = py * rw
                        for (px in px0 until px1) {
                            sum += gray[rowOff + px]
                            cnt++
                        }
                    }
                    patch[gy * 24 + gx] = if (cnt > 0) sum / cnt else 0f
                }
            }
            val sc = ncc(patch, X2_TEMPLATE)
            if (sc > best) best = sc
            if (best >= 0.52) return true
        }
    }
    return best >= 0.52
}

/**
 * Reads the fragment badge (goddess color, stat symbol, and x2 double flag) for each training
 * facility on the Grandmasters training screen. Unreadable badges return null for that facility
 * and never block the turn.
 */
fun readGrandmastersTrainingFragments(
    sampler: SparkPixelSampler,
    width: Int,
    height: Int,
    selectedIndex: Int? = null,
): Map<StatName, FragmentRead?> {
    if (width < 720 || height < 1280) return StatName.entries.associateWith { null }
    val out = LinkedHashMap<StatName, FragmentRead?>(5)
    GrandmastersGeometry.TRAINING_BADGE_XS.forEachIndexed { idx, (statName, xPair) ->
        val (bx0Raw, bx1Raw) = xPair
        val isSelected = selectedIndex == idx
        val by0Raw = if (isSelected) 1450 else 1512
        val by1Raw = if (isSelected) 1495 else 1574
        val x0 = gmScaleX(bx0Raw, width)
        val x1 = gmScaleX(bx1Raw, width)
        val y0 = gmScaleY(by0Raw, ScreenBand.BOTTOM, width, height)
        val y1 = gmScaleY(by1Raw, ScreenBand.BOTTOM, width, height)
        val (r, b, y) = countGoddessHsv(sampler, x0, y0, x1, y1, step = 2)
        val color = dominantGoddessColor(r, b, y, minCount = gmScaledCount(if (isSelected) 160 else 250, width))
        if (color == null) {
            out[statName] = null
        } else {
            val iconStat =
                if (isSelected) {
                    null
                } else {
                    classifyBadgeStatIcon(
                        sampler,
                        gmScaleX(bx0Raw + 10, width),
                        gmScaleY(1524, ScreenBand.BOTTOM, width, height),
                        gmScaleX(bx0Raw + 54, width),
                        gmScaleY(1564, ScreenBand.BOTTOM, width, height),
                        width,
                    )
                }
            val isDouble =
                detectX2Marker(
                    sampler,
                    gmScaleX((bx0Raw - 12).coerceAtLeast(0), width),
                    gmScaleY(1445, ScreenBand.BOTTOM, width, height),
                    gmScaleX((bx1Raw + 34).coerceAtMost(1079), width),
                    gmScaleY(1595, ScreenBand.BOTTOM, width, height),
                    width,
                    height,
                )
            out[statName] = FragmentRead(color = color, stat = iconStat, isDouble = isDouble)
        }
    }
    return out
}

/** Main buttons only, not the prediction stars on the race list. Unknown is not a double. */
internal fun readGrandmastersMainOffers(sampler: SparkPixelSampler, width: Int, height: Int): Map<GrandmastersActivityKind,FragmentRead?> {
    if (width < 720 || height < 1280 || grandmastersWisdomReadyOnMain(sampler,width,height)) return emptyMap()
    fun x(v: Int) = gmScaleX(v, width)
    fun y(v: Int) = gmScaleY(v, ScreenBand.BOTTOM, width, height)
    fun read(left: Int, top: Int): FragmentRead? {
        if (y(top) < 0 || y(top + 94) >= height) return null
        val (r,b,gold) = countGoddessHsv(sampler,x(left),y(top),x(left+66),y(top+66),step=2)
        val color = dominantGoddessColor(r,b,gold,minCount=gmScaledCount(250,width)) ?: return null
        val double = detectX2Marker(sampler,x(left-8),y(top-12),x(left+104),y(top+94),width,height)
        return FragmentRead(color,null,double)
    }
    return mapOf(GrandmastersActivityKind.REST to read(34,1394), GrandmastersActivityKind.RECREATION to read(288,1600),
        GrandmastersActivityKind.RACE to read(784,1600))
}

/**
 * Merges a single facility's [FragmentRead] across consecutive training-screen tab captures.
 *
 * When a facility tab is selected, its badge shifts upward and [readGrandmastersTrainingFragments]
 * leaves [FragmentRead.stat] null. Switching to any other tab reveals the unselected badge so
 * merging recovers [FragmentRead.stat] and preserves a detected [FragmentRead.isDouble] flag
 * while keeping genuinely unreadable icons null.
 */
fun mergeGrandmastersFragmentRead(
    existing: FragmentRead?,
    incoming: FragmentRead?,
    existingFromSelected: Boolean = false,
    incomingFromSelected: Boolean = false,
): FragmentRead? {
    if (incoming == null) return existing
    if (existing == null) return incoming
    if (existing.color == incoming.color) {
        return FragmentRead(
            color = existing.color,
            stat = existing.stat ?: incoming.stat,
            isDouble = existing.isDouble || incoming.isDouble,
        )
    }
    val preferIncoming =
        (existingFromSelected && !incomingFromSelected) ||
            (existing.stat == null && incoming.stat != null)
    return if (preferIncoming) incoming else existing
}

/**
 * Merges a per-tab [readGrandmastersTrainingFragments] capture [incoming] into [accumulated],
 * preserving all five [StatName] entries in canonical order without mutating inputs.
 */
fun mergeGrandmastersTrainingFragments(
    accumulated: Map<StatName, FragmentRead?>,
    incoming: Map<StatName, FragmentRead?>,
    incomingSelectedStat: StatName? = null,
): Map<StatName, FragmentRead?> {
    val merged = LinkedHashMap<StatName, FragmentRead?>(StatName.entries.size)
    for (stat in StatName.entries) {
        val prev = accumulated[stat]
        val next = incoming[stat]
        merged[stat] =
            mergeGrandmastersFragmentRead(
                existing = prev,
                incoming = next,
                existingFromSelected = prev != null && prev.stat == null,
                incomingFromSelected = incomingSelectedStat == stat,
            )
    }
    return merged
}

/**
 * Multi-frame accumulator for Grandmasters training fragment badges across tab switches.
 *
 * Recovers stat icons from unselected tab captures and applies unselected-first voting for
 * [FragmentRead.isDouble]: requires `>= 2` agreeing unselected votes when `>= 2` unselected reads
 * were captured (blocking single-frame false positives on 5-tab scans), accepts `1/1` when only
 * one unselected read exists, and falls back to the selected-tab read only when no unselected
 * reads exist (e.g. `singleTraining`).
 */
class GrandmastersTrainingFragmentAccumulator {
    private class FacilityVotes {
        var resolvedColor: GoddessColor? = null
        var resolvedFromSelected: Boolean = true
        var resolvedStat: FragmentStat? = null
        val unselectedByColor: MutableMap<GoddessColor, Int> = mutableMapOf()
        val unselectedX2ByColor: MutableMap<GoddessColor, Int> = mutableMapOf()
        val selectedByColor: MutableMap<GoddessColor, Int> = mutableMapOf()
        val selectedX2ByColor: MutableMap<GoddessColor, Int> = mutableMapOf()
    }

    private val votesByStat: Map<StatName, FacilityVotes> = StatName.entries.associateWith { FacilityVotes() }

    fun addFrame(incoming: Map<StatName, FragmentRead?>, selectedStat: StatName? = null) {
        for (stat in StatName.entries) {
            val read = incoming[stat] ?: continue
            val isSelected = selectedStat == stat
            val bucket = votesByStat.getValue(stat)

            if (isSelected) {
                bucket.selectedByColor[read.color] = (bucket.selectedByColor[read.color] ?: 0) + 1
                if (read.isDouble) {
                    bucket.selectedX2ByColor[read.color] = (bucket.selectedX2ByColor[read.color] ?: 0) + 1
                }
            } else {
                bucket.unselectedByColor[read.color] = (bucket.unselectedByColor[read.color] ?: 0) + 1
                if (read.isDouble) {
                    bucket.unselectedX2ByColor[read.color] = (bucket.unselectedX2ByColor[read.color] ?: 0) + 1
                }
            }

            val existingColor = bucket.resolvedColor
            if (existingColor == null) {
                bucket.resolvedColor = read.color
                bucket.resolvedFromSelected = isSelected
                bucket.resolvedStat = read.stat
            } else if (existingColor == read.color) {
                if (!isSelected) bucket.resolvedFromSelected = false
                if (bucket.resolvedStat == null && read.stat != null) {
                    bucket.resolvedStat = read.stat
                }
            } else {
                val preferIncoming =
                    (bucket.resolvedFromSelected && !isSelected) ||
                        (bucket.resolvedStat == null && read.stat != null)
                if (preferIncoming) {
                    bucket.resolvedColor = read.color
                    bucket.resolvedFromSelected = isSelected
                    bucket.resolvedStat = read.stat
                }
            }
        }
    }

    fun resolve(): Map<StatName, FragmentRead?> {
        val out = LinkedHashMap<StatName, FragmentRead?>(StatName.entries.size)
        for (stat in StatName.entries) {
            val bucket = votesByStat.getValue(stat)
            val color = bucket.resolvedColor
            if (color == null) {
                out[stat] = null
            } else {
                val unselectedCount = bucket.unselectedByColor[color] ?: 0
                val unselectedX2 = bucket.unselectedX2ByColor[color] ?: 0
                val selectedX2 = bucket.selectedX2ByColor[color] ?: 0
                val isDouble =
                    when {
                        unselectedCount >= 2 -> unselectedX2 >= 2
                        unselectedCount == 1 -> unselectedX2 >= 1
                        else -> selectedX2 >= 1
                    }
                out[stat] = FragmentRead(color = color, stat = bucket.resolvedStat, isDouble = isDouble)
            }
        }
        return out
    }
}

private data class WisdomPinkPillMeasurement(
    val hits: Int,
    val solidRows: Int,
    val textRows: Int,
)

private fun isWisdomPillPink(r: Int, g: Int, b: Int): Boolean = r >= 215 && g <= 85 && b >= 100

private fun measureWisdomPinkPill(
    sampler: SparkPixelSampler,
    x0: Int,
    y0: Int,
    x1: Int,
    y1: Int,
    minRunPx: Int,
    minWhiteInRow: Int,
): WisdomPinkPillMeasurement {
    var hits = 0
    var solidRows = 0
    var textRows = 0
    for (y in y0..y1 step 2) {
        var currentRun = 0
        var maxRowRun = 0
        var firstPinkX = -1
        var lastPinkX = -1
        var whiteBetweenPink = 0
        var pendingWhite = 0
        var transitions = 0
        var prevPink = false
        for (x in x0..x1 step 2) {
            val argb = sampler.argb(x, y)
            val r = (argb ushr 16) and 0xFF
            val g = (argb ushr 8) and 0xFF
            val b = argb and 0xFF
            val pink = isWisdomPillPink(r, g, b)
            if (x > x0 && pink != prevPink) transitions++
            prevPink = pink
            if (pink) {
                hits++
                if (firstPinkX < 0) firstPinkX = x
                lastPinkX = x
                whiteBetweenPink += pendingWhite
                pendingWhite = 0
                currentRun += 2
                if (currentRun > maxRowRun) maxRowRun = currentRun
            } else {
                currentRun = 0
                if (firstPinkX >= 0 && r >= 210 && g >= 210 && b >= 210) {
                    pendingWhite++
                }
            }
        }
        if (maxRowRun >= minRunPx) solidRows++
        val pinkSpan = if (firstPinkX >= 0) lastPinkX - firstPinkX else 0
        if (pinkSpan >= minRunPx && whiteBetweenPink >= minWhiteInRow && transitions >= 10) {
            textRows++
        }
    }
    return WisdomPinkPillMeasurement(hits = hits, solidRows = solidRows, textRows = textRows)
}

/** Main-screen Tree button layout where the "Wisdom Ready" pill is currently lit. */
enum class GrandmastersMainTreeLayout(
    val buttonX: Int,
    val buttonY: Int,
) {
    NORMAL(GrandmastersGeometry.TREE_BUTTON_NORMAL_X, GrandmastersGeometry.TREE_BUTTON_NORMAL_Y),
    CAMP(GrandmastersGeometry.TREE_BUTTON_CAMP_X, GrandmastersGeometry.TREE_BUTTON_CAMP_Y),
}

/**
 * Resolves the main-screen Tree layout from measured normal and camp pill boxes.
 * Each candidate requires pixel mass, solid horizontal magenta cap rows, and white-text-on-magenta
 * interior rows ("Wisdom Ready"), rejecting solid pink character outfits; CAMP overrides NORMAL
 * only when NORMAL is invalid or CAMP leads by at least 1.5x.
 */
internal fun resolveWisdomReadyMainLayout(
    normalHits: Int,
    normalSolidRows: Int,
    campHits: Int,
    campSolidRows: Int,
    minHits: Int,
    minSolidRows: Int = 4,
    normalTextRows: Int = 4,
    campTextRows: Int = 4,
    minTextRows: Int = 4,
): GrandmastersMainTreeLayout? {
    val normalValid = normalHits >= minHits && normalSolidRows >= minSolidRows && normalTextRows >= minTextRows
    val campValid = campHits >= minHits && campSolidRows >= minSolidRows && campTextRows >= minTextRows
    return when {
        campValid && (!normalValid || campHits * 2 >= normalHits * 3) -> GrandmastersMainTreeLayout.CAMP
        normalValid -> GrandmastersMainTreeLayout.NORMAL
        else -> null
    }
}

/**
 * Returns which main-screen Tree layout ([GrandmastersMainTreeLayout.NORMAL] 4-button row or
 * [GrandmastersMainTreeLayout.CAMP] 3-button summer camp row) currently displays the lit magenta
 * "Wisdom Ready" pill, or null when neither pill box matches the pill caps, white text interior,
 * and mass.
 */
fun grandmastersWisdomReadyLayoutOnMain(
    sampler: SparkPixelSampler,
    width: Int,
    height: Int,
): GrandmastersMainTreeLayout? {
    if (width < 720 || height < 1280) return null
    val y0 = gmScaleY(1590, ScreenBand.BOTTOM, width, height)
    val y1 = gmScaleY(1640, ScreenBand.BOTTOM, width, height)
    val minRunPx = (130 * width) / 1080
    val minWhiteInRow = maxOf(4, (10 * width) / 1080)
    val normal = measureWisdomPinkPill(sampler, gmScaleX(545, width), y0, gmScaleX(785, width), y1, minRunPx, minWhiteInRow)
    val camp = measureWisdomPinkPill(sampler, gmScaleX(420, width), y0, gmScaleX(660, width), y1, minRunPx, minWhiteInRow)
    return resolveWisdomReadyMainLayout(
        normalHits = normal.hits,
        normalSolidRows = normal.solidRows,
        campHits = camp.hits,
        campSolidRows = camp.solidRows,
        minHits = gmScaledCount(1000, width),
        normalTextRows = normal.textRows,
        campTextRows = camp.textRows,
    )
}

/** True when the magenta "Wisdom Ready" pill is lit above the Tree button on the normal or summer camp main screen. */
fun grandmastersWisdomReadyOnMain(sampler: SparkPixelSampler, width: Int, height: Int): Boolean =
    grandmastersWisdomReadyLayoutOnMain(sampler, width, height) != null

/** True when the magenta "Wisdom Ready" pill is lit above the right-side Tree button on a race-day main screen. */
fun grandmastersWisdomReadyOnRaceDay(sampler: SparkPixelSampler, width: Int, height: Int): Boolean {
    if (width < 720 || height < 1280) return false
    val minRunPx = (130 * width) / 1080
    val minWhiteInRow = maxOf(4, (10 * width) / 1080)
    val measured =
        measureWisdomPinkPill(
            sampler,
            gmScaleX(780, width),
            gmScaleY(1522, ScreenBand.BOTTOM, width, height),
            gmScaleX(1005, width),
            gmScaleY(1570, ScreenBand.BOTTOM, width, height),
            minRunPx,
            minWhiteInRow,
        )
    return measured.hits >= gmScaledCount(1000, width) && measured.solidRows >= 4 && measured.textRows >= 4
}

private fun isGmDialogGreen(r: Int, g: Int, b: Int): Boolean = g >= 180 && g - r >= 40 && g - b >= 120

private fun isGmDialogWhite(r: Int, g: Int, b: Int): Boolean = r >= 225 && g >= 225 && b >= 225

/**
 * True when the turn-start "Wisdom Acquired!" popup is showing (green header, white body, Close +
 * Confirm buttons, and a saturated goddess star portrait in the center).
 */
fun grandmastersWisdomAcquiredDialogPresent(sampler: SparkPixelSampler, width: Int, height: Int): Boolean {
    if (width < 720 || height < 1280) return false
    val (hr, hg, hb) = gmMeanRgb(sampler, gmScaleX(120, width), gmScaleY(620, ScreenBand.DIALOG, width, height), width, height)
    if (!isGmDialogGreen(hr, hg, hb)) return false
    val (br, bg, bb) = gmMeanRgb(sampler, gmScaleX(150, width), gmScaleY(1000, ScreenBand.DIALOG, width, height), width, height)
    if (!isGmDialogWhite(br, bg, bb)) return false
    val (cr, cg, cb) = gmMeanRgb(sampler, gmScaleX(200, width), gmScaleY(1250, ScreenBand.DIALOG, width, height), width, height)
    if (!isGmDialogWhite(cr, cg, cb)) return false
    val (kr, kg, kb) = gmMeanRgb(sampler, gmScaleX(640, width), gmScaleY(1250, ScreenBand.DIALOG, width, height), width, height)
    if (!isGmDialogGreen(kr, kg, kb)) return false
    return readGrandmastersWisdomAcquiredColor(sampler, width, height) != null
}

/** Reads the goddess color from the center star portrait of an open "Wisdom Acquired!" dialog. */
fun readGrandmastersWisdomAcquiredColor(sampler: SparkPixelSampler, width: Int, height: Int): GoddessColor? {
    if (width < 720 || height < 1280) return null
    val (r, b, y) =
        countGoddessHsv(
            sampler,
            gmScaleX(430, width),
            gmScaleY(740, ScreenBand.DIALOG, width, height),
            gmScaleX(650, width),
            gmScaleY(1010, ScreenBand.DIALOG, width, height),
            step = 3,
        )
    return dominantGoddessColor(r, b, y, minCount = gmScaledCount(1200, width))
}

/** True when the full-screen Insight Tree modal is open (undimmed header, slate backdrop, Close + Absorb). */
fun grandmastersInsightTreePresent(sampler: SparkPixelSampler, width: Int, height: Int): Boolean {
    if (width < 720 || height < 1280) return false
    val (hr, hg, hb) = gmMeanRgb(sampler, gmScaleX(120, width), gmScaleY(95, ScreenBand.TOP, width, height), width, height)
    if (!isGmDialogGreen(hr, hg, hb) || hb > 45) return false
    val (cr, cg, cb) = gmMeanRgb(sampler, gmScaleX(200, width), gmScaleY(1770, ScreenBand.BOTTOM, width, height), width, height)
    if (!isGmDialogWhite(cr, cg, cb)) return false
    val (ar, ag, ab) = gmMeanRgb(sampler, gmScaleX(640, width), gmScaleY(1770, ScreenBand.BOTTOM, width, height), width, height)
    // Absorb button is either bright green (Learnable!) or muted dark green (empty / Active!).
    if (!(ag >= 110 && ag - ab >= 80 && ag - ar >= 30)) return false
    val (lr, lg, lb) = gmMeanRgb(sampler, gmScaleX(150, width), gmScaleY(500, ScreenBand.MIDDLE, width, height), width, height)
    val leftSlate = lr in 65..125 && lg in 70..130 && lb in 90..150 && lb > lr
    if (!leftSlate) return false
    val (rr, rg, rb) = gmMeanRgb(sampler, gmScaleX(930, width), gmScaleY(500, ScreenBand.MIDDLE, width, height), width, height)
    return rr in 65..125 && rg in 70..130 && rb in 90..150 && rb > rr
}

/** True when the open Insight Tree's Absorb button is enabled ("Learnable!"). */
fun grandmastersInsightTreeLearnable(sampler: SparkPixelSampler, width: Int, height: Int): Boolean {
    if (!grandmastersInsightTreePresent(sampler, width, height)) return false
    val (ar, ag, ab) = gmMeanRgb(sampler, gmScaleX(640, width), gmScaleY(1770, ScreenBand.BOTTOM, width, height), width, height)
    return isGmDialogGreen(ar, ag, ab)
}

/** The dimmed green Absorb button, not merely the absence of green on a covered or stale tree. */
fun grandmastersAbsorbDisabled(sampler: SparkPixelSampler, width: Int, height: Int): Boolean {
    if (!grandmastersInsightTreePresent(sampler, width, height) || grandmastersAbsorbConfirmPresent(sampler, width, height)) return false
    return listOf(640, 885).all { x ->
        val (r, g, b) = gmMeanRgb(sampler, gmScaleX(x, width), gmScaleY(1770, ScreenBand.BOTTOM, width, height), width, height)
        r in 50..100 && g in 98..150 && b < 30 && g - r > 28
    }
}

/** Reads the goddess color of the Divine Wisdom node inside an open Insight Tree. */
fun readGrandmastersInsightTreeWisdomColor(sampler: SparkPixelSampler, width: Int, height: Int): GoddessColor? {
    if (!grandmastersInsightTreePresent(sampler, width, height)) return null
    val (r, b, y) =
        countGoddessHsv(
            sampler,
            gmScaleX(400, width),
            gmScaleY(520, ScreenBand.TOP, width, height),
            gmScaleX(680, width),
            gmScaleY(700, ScreenBand.TOP, width, height),
            step = 3,
        )
    return dominantGoddessColor(r, b, y, minCount = gmScaledCount(500, width))
}

/** True when the Absorb Confirmation dialog is open over the dimmed Insight Tree. */
fun grandmastersAbsorbConfirmPresent(sampler: SparkPixelSampler, width: Int, height: Int): Boolean {
    if (width < 720 || height < 1280) return false
    val (hr, hg, hb) = gmMeanRgb(sampler, gmScaleX(120, width), gmScaleY(490, ScreenBand.DIALOG, width, height), width, height)
    if (!isGmDialogGreen(hr, hg, hb)) return false
    val (cr, cg, cb) = gmMeanRgb(sampler, gmScaleX(200, width), gmScaleY(1376, ScreenBand.DIALOG, width, height), width, height)
    if (!isGmDialogWhite(cr, cg, cb)) return false
    val (ar, ag, ab) = gmMeanRgb(sampler, gmScaleX(640, width), gmScaleY(1376, ScreenBand.DIALOG, width, height), width, height)
    if (!isGmDialogGreen(ar, ag, ab)) return false
    // Require the dimmed Insight Tree header and top bar behind the modal so unrelated
    // dialogs (Try Again, Race Details, Continue Career, Complete Career) never false-positive.
    val (tr, tg, tb) = gmMeanRgb(sampler, gmScaleX(120, width), gmScaleY(95, ScreenBand.TOP, width, height), width, height)
    val washedTreeHeader = tg >= 195 && tg - tr >= 30 && tg - tb >= 100 && tb in 55..135
    if (!washedTreeHeader) return false
    val (pr, pg, pb) = gmMeanRgb(sampler, gmScaleX(540, width), gmScaleY(180, ScreenBand.TOP, width, height), width, height)
    return pr in 185..235 && pg in 165..215 && pb in 165..215 && pr - pg in 5..30
}

/**
 * Recognizes the standalone Grandmasters special race day main screen (Growth Race, WBC, SWBC),
 * which removes the turn/energy header and shows only Skills (left) and the pink GR/WBC/SWBC
 * Race Day button (right).
 */
fun grandmastersSpecialRaceMainPresent(sampler: SparkPixelSampler, width: Int, height: Int): Boolean {
    if (width < 720 || height < 1280) return false
    val (r1, g1, b1) = gmMeanRgb(sampler, gmScaleX(180, width), gmScaleY(1660, ScreenBand.BOTTOM, width, height), width, height)
    val (r2, g2, b2) = gmMeanRgb(sampler, gmScaleX(420, width), gmScaleY(1660, ScreenBand.BOTTOM, width, height), width, height)
    val skillsCyan = (g1 >= 170 && b1 >= 190 && r1 <= 90) && (g2 >= 170 && b2 >= 190 && r2 <= 100)
    if (!skillsCyan) return false

    val (rr1, rg1, rb1) = gmMeanRgb(sampler, gmScaleX(640, width), gmScaleY(1510, ScreenBand.BOTTOM, width, height), width, height)
    val (rr2, rg2, rb2) = gmMeanRgb(sampler, gmScaleX(840, width), gmScaleY(1510, ScreenBand.BOTTOM, width, height), width, height)
    val ribbonRed = (rr1 >= 200 && rg1 <= 90 && rb1 <= 90) && (rr2 >= 170 && rg2 <= 90 && rb2 <= 90)
    if (!ribbonRed) return false

    val (pr, pg, pb) = gmMeanRgb(sampler, gmScaleX(860, width), gmScaleY(1660, ScreenBand.BOTTOM, width, height), width, height)
    val btnPink = pr >= 220 && pb >= 130 && pr - pg >= 90
    if (!btnPink) return false

    val (fr, fg, fb) = gmMeanRgb(sampler, gmScaleX(965, width), gmScaleY(1215, ScreenBand.BOTTOM, width, height), width, height)
    return fr >= 235 && fg >= 235 && fb >= 235
}

/**
 * True when the paddock View Results button shows the gold padlock and darkened disabled body
 * (WBC, SWBC, and Grandmasters finale paddocks). False on unlocked Growth Race and normal races.
 */
fun grandmastersViewResultsLocked(sampler: SparkPixelSampler, width: Int, height: Int): Boolean {
    if (width < 720 || height < 1280) return false
    val (br, bg, bb) = gmMeanRgb(sampler, gmScaleX(340, width), gmScaleY(1715, ScreenBand.BOTTOM, width, height), width, height)
    val darkGreyBody = br <= 180 && bg <= 180 && bb <= 180 && abs(br - bg) <= 15 && abs(bg - bb) <= 15
    if (!darkGreyBody) return false

    val x0 = gmScaleX(GrandmastersGeometry.PADLOCK_X_MIN, width)
    val x1 = gmScaleX(GrandmastersGeometry.PADLOCK_X_MAX, width)
    val y0 = gmScaleY(GrandmastersGeometry.PADLOCK_Y_MIN, ScreenBand.BOTTOM, width, height)
    val y1 = gmScaleY(GrandmastersGeometry.PADLOCK_Y_MAX, ScreenBand.BOTTOM, width, height)
    var goldCount = 0
    for (y in y0..y1 step 2) {
        for (x in x0..x1 step 2) {
            val argb = sampler.argb(x, y)
            val r = (argb ushr 16) and 0xFF
            val g = (argb ushr 8) and 0xFF
            val b = argb and 0xFF
            if (r >= 210 && g >= 160 && b <= 90) goldCount++
        }
    }
    return goldCount >= gmScaledCount(6, width)
}

/**
 * True when the screen shows the Grandmasters 3-goddess choice Main Scenario Event
 * ("Those Who Ran Before"): red FINISHED box at top-left, bright green Main Scenario Event
 * banner, and three white option cards.
 */
fun grandmastersThoseWhoRanBeforeScreenPresent(sampler: SparkPixelSampler, width: Int, height: Int): Boolean {
    if (width < 720 || height < 1280) return false
    val (fr, fg, fb) = gmMeanRgb(sampler, gmScaleX(115, width), gmScaleY(225, ScreenBand.TOP, width, height), width, height)
    if (!(fr >= 190 && fg <= 110 && fb <= 110)) return false

    val (g1r, g1g, g1b) = gmMeanRgb(sampler, gmScaleX(600, width), gmScaleY(390, ScreenBand.TOP, width, height), width, height)
    val (g2r, g2g, g2b) = gmMeanRgb(sampler, gmScaleX(700, width), gmScaleY(390, ScreenBand.TOP, width, height), width, height)
    val mseGreen = (g1g >= 180 && g1g - g1b >= 130 && g1r <= 170) && (g2g >= 180 && g2g - g2b >= 130 && g2r <= 170)
    if (!mseGreen) return false

    return GrandmastersGeometry.GODDESS_CHOICE_ROW_TOP_YS.all { topY ->
        val (r, g, b) = gmMeanRgb(sampler, gmScaleX(540, width), gmScaleY(topY + 14, ScreenBand.MIDDLE, width, height), width, height)
        r >= 235 && g >= 235 && b >= 235
    }
}

/**
 * Returns the 0-based indices of rows on "Those Who Ran Before" (0=Godolphin, 1=Darley, 2=Byerley)
 * displaying the Level 4+ goddess charm icon beside the horseshoe.
 */
fun grandmastersThoseWhoRanBeforeCharmedRows(sampler: SparkPixelSampler, width: Int, height: Int): Set<Int> {
    if (width < 720 || height < 1280) return emptySet()
    val charmed = mutableSetOf<Int>()
    val x0 = gmScaleX(135, width)
    val x1 = gmScaleX(220, width)
    GrandmastersGeometry.GODDESS_CHOICE_ROW_TOP_YS.forEachIndexed { idx, topY ->
        val y0 = gmScaleY(topY + 25, ScreenBand.MIDDLE, width, height)
        val y1 = gmScaleY(topY + 115, ScreenBand.MIDDLE, width, height)
        var saturated = 0
        for (y in y0..y1 step 2) {
            for (x in x0..x1 step 2) {
                val argb = sampler.argb(x, y)
                val r = (argb ushr 16) and 0xFF
                val g = (argb ushr 8) and 0xFF
                val b = argb and 0xFF
                val mx = maxOf(r, g, b)
                val mn = minOf(r, g, b)
                if (mx > 40 && (mx - mn) * 255 / mx >= 60) saturated++
            }
        }
        // Charmed row carries a bright oval emblem (~1050+ sampled pixels at 1080p); uncharmed text-only rows read ~240.
        if (saturated >= gmScaledCount(500, width)) charmed.add(idx)
    }
    return charmed
}

/**
 * Returns `[x, y, width, height]` of the goddess-name text strip on row [rowIndex] (`0..2`) of
 * "Those Who Ran Before", scaled for a [width]x[height] frame.
 */
fun grandmastersThoseWhoRanBeforeRowTitleBounds(rowIndex: Int, width: Int, height: Int): IntArray {
    val topY = GrandmastersGeometry.GODDESS_CHOICE_ROW_TOP_YS[rowIndex]
    val rx = gmScaleX(220, width)
    val ry = gmScaleY(topY + 25, ScreenBand.MIDDLE, width, height)
    val rw = (gmScaleX(760, width) - rx).coerceAtLeast(1)
    val rh = (gmScaleY(topY + 115, ScreenBand.MIDDLE, width, height) - ry).coerceAtLeast(1)
    return intArrayOf(rx, ry, rw, rh)
}

/**
 * Maps OCR text from a "Those Who Ran Before" option row to its [GoddessColor].
 * Tolerates minor OCR noise by matching distinctive substrings of each goddess's name.
 */
fun parseThoseWhoRanBeforeRowGoddess(ocrText: String): GoddessColor? {
    val norm = ocrText.lowercase().filter { it.isLetter() }
    return when {
        "darley" in norm || "arabian" in norm -> GoddessColor.RED
        "byerley" in norm || "turk" in norm -> GoddessColor.YELLOW
        "godolphin" in norm || "barb" in norm -> GoddessColor.BLUE
        else -> null
    }
}

/**
 * Chooses the 0-based option row index on "Those Who Ran Before".
 *
 * The game sorts the three rows dynamically in descending Insight Level order (Row 0 = highest
 * Insight Level, Row 2 = lowest), NOT in a fixed goddess order. Therefore:
 * 1. When one goddess strictly leads in [goddessLevels], always pick Row 0 (guaranteed max level).
 * 2. When 2+ goddesses are tied at the top Insight Level, break the tie strictly among those top
 *    tied rows (`0 until tiedTopCount`) using [rowColors] in preference order
 *    Darley (RED) > Byerley (YELLOW) > Godolphin (BLUE), falling back to Row 0.
 * 3. When [goddessLevels] is unavailable (e.g. mid-career resume), pick the topmost charmed row
 *    (`charmedRows.minOrNull() ?: 0`), which is guaranteed to hold the maximum Insight Level.
 */
fun selectThoseWhoRanBeforeOption(
    charmedRows: Set<Int>,
    goddessLevels: Map<GoddessColor, Int>? = null,
    rowColors: List<GoddessColor?> = emptyList(),
): Int {
    if (goddessLevels != null) {
        val clampedLevels = GoddessColor.entries.map { (goddessLevels[it] ?: 0).coerceIn(0, 5) }
        val maxLevel = clampedLevels.maxOrNull() ?: 0
        val tiedTopCount = clampedLevels.count { it == maxLevel }.coerceIn(1, 3)
        if (tiedTopCount == 1) {
            return 0
        }
        val topRows = 0 until tiedTopCount
        val tiePreference = listOf(GoddessColor.RED, GoddessColor.YELLOW, GoddessColor.BLUE)
        for (preferred in tiePreference) {
            val matchIdx = topRows.firstOrNull { idx -> rowColors.getOrNull(idx) == preferred }
            if (matchIdx != null) return matchIdx
        }
        return charmedRows.filter { it in topRows }.minOrNull() ?: 0
    }
    return charmedRows.filter { it in 0..2 }.minOrNull() ?: 0
}

/** Action for the auto-opening Try Again dialog on a non-fatal Grandmasters special/finale race loss. */
enum class GrandmastersTryAgainAction {
    USE_FREE_RETRY,
    USE_ALARM_CLOCK,
    CANCEL_AND_CONTINUE,
    DEFER_TO_STANDARD,
}

/**
 * Decides how Grandmasters handles the Try Again dialog while strictly respecting Alarm Clock settings.
 * A loss on GR, WBC, SWBC, or the Grandmasters finale is non-fatal (cancelling continues the career),
 * so declining a retry must cancel cleanly without aborting the career or spending an Alarm Clock.
 */
fun decideGrandmastersTryAgain(
    isNonFatalScenarioRace: Boolean,
    disableRaceRetries: Boolean,
    enableFreeRaceRetry: Boolean,
    freeRetryShown: Boolean,
    alarmClockPolicySkipped: Boolean,
    retriesThisRace: Int,
    raceRetriesRemaining: Int,
    maxRetriesPerRace: Int,
): GrandmastersTryAgainAction {
    if (!isNonFatalScenarioRace) return GrandmastersTryAgainAction.DEFER_TO_STANDARD
    if (disableRaceRetries) {
        return if (enableFreeRaceRetry && freeRetryShown && !alarmClockPolicySkipped && raceRetriesRemaining > 0) {
            GrandmastersTryAgainAction.USE_FREE_RETRY
        } else {
            GrandmastersTryAgainAction.CANCEL_AND_CONTINUE
        }
    }
    if (alarmClockPolicySkipped) return GrandmastersTryAgainAction.CANCEL_AND_CONTINUE
    val allowed = retriesThisRace < maxRetriesPerRace && raceRetriesRemaining > 0
    return if (allowed) GrandmastersTryAgainAction.USE_ALARM_CLOCK else GrandmastersTryAgainAction.CANCEL_AND_CONTINUE
}
