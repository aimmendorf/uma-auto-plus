package com.steve1316.uma_android_automation.utils

import org.json.JSONObject
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

/** Which tab inside Umamusume's Legacy Picker holds a target parent. */
enum class LegacySource {
    VETERAN,
    GUEST,
}

/**
 * Config-driven target for one Legacy slot (Slot 1 or Slot 2) on `LEGACY_SELECT_SCREEN`.
 *
 * General-purpose: no account-specific names or IDs live in code. Callers specify either:
 * - [ratingScore] for a veteran (exact rating via `View Sparks Off` + `Rating Desc`),
 * - [trainerName] (for `GUEST` slots, located via `Umamusume Details` header OCR and cached by
 *   rating score for the rest of the session), optionally with an exact rating.
 */
data class LegacyTarget(
    val source: LegacySource = LegacySource.VETERAN,
    val ratingScore: Int = 0,
    val trainerName: String = "",
    val umaName: String = "",
    val blueSpark: String = "",
    val pinkSpark: String = "",
) {
    val isConfigured: Boolean
        get() = ratingScore > 0 || trainerName.isNotBlank()

    fun describe(): String {
        val parts = mutableListOf(source.name.lowercase())
        if (ratingScore > 0) parts += "rating=$ratingScore"
        if (trainerName.isNotBlank()) parts += "trainer='$trainerName'"
        if (umaName.isNotBlank()) parts += "uma='$umaName'"
        if (blueSpark.isNotBlank()) parts += "blue=$blueSpark"
        if (pinkSpark.isNotBlank()) parts += "pink=$pinkSpark"
        return parts.joinToString(", ")
    }
}

enum class TrainerMatchStrength { NONE, CONFUSABLE, EXACT }

enum class LegacyCardState {
    SELECTABLE,
    SELECTED,
    BLOCKED,
}

data class LegacyGridCell(
    val score: Int,
    val cx: Int,
    val pillCy: Int,
    val portraitCy: Int,
    val state: LegacyCardState,
)

/**
 * Scroll command for `LegacyPicker` touch swipes on 1080x1920.
 * [scrollDownList] = true swipes finger UP (moves down toward lower ratings under Rating Desc).
 */
data class LegacyScrollStep(
    val scrollDownList: Boolean,
    val dragPx: Int,
    val durationMs: Long,
)

/** Outcome of resolving non-blocked visible Legacy Picker cells matching a target rating score. */
sealed class LegacyRatingCellResolution {
    data class Unique(val cell: LegacyGridCell) : LegacyRatingCellResolution()

    data class Ambiguous(val candidates: List<LegacyGridCell>) : LegacyRatingCellResolution()

    data object NotFound : LegacyRatingCellResolution()

    data object Unverified : LegacyRatingCellResolution()
}

/**
 * Pure geometry, OCR parsing, pixel checks, and directional search for Umamusume's
 * 1080x1920 Legacy Select + Legacy Picker screens.
 */
object LegacyParentPicker {
    // --- Legacy Select summary coordinates (1080x1920) ---
    const val SUMMARY_RESET_X = 285.0
    const val SUMMARY_RESET_Y = 1465.0
    const val SUMMARY_SLOT1_EMPTY_X = 165.0
    const val SUMMARY_SLOT1_EMPTY_Y = 1190.0
    const val SUMMARY_SLOT1_CHANGE_X = 265.0
    const val SUMMARY_SLOT1_CHANGE_Y = 1335.0
    const val SUMMARY_SLOT2_EMPTY_X = 675.0
    const val SUMMARY_SLOT2_EMPTY_Y = 1190.0
    const val SUMMARY_SLOT2_CHANGE_X = 790.0
    const val SUMMARY_SLOT2_CHANGE_Y = 1335.0

    // --- Legacy Picker tabs & bottom bar (1080x1920) ---
    const val TAB_VETERAN_X = 270.0
    const val TAB_GUESTS_X = 790.0
    const val TAB_Y = 980.0
    const val VIEW_SPARKS_X = 165.0
    const val VIEW_SPARKS_Y = 1488.0
    const val FILTERS_X = 495.0
    const val FILTERS_Y = 1488.0
    const val SORT_FIELD_X = 742.0
    const val SORT_FIELD_Y = 1488.0
    const val SORT_DIR_X = 968.0
    const val SORT_DIR_Y = 1488.0
    const val PICKER_BACK_X = 105.0
    const val PICKER_CONFIRM_X = 500.0
    const val PICKER_FOOTER_Y = 1615.0

    // --- Display Settings (Sort / Filter) dialog (1080x1920) ---
    const val SORT_DIALOG_FILTER_TAB_X = 780.0
    const val SORT_DIALOG_FILTER_TAB_Y = 205.0
    const val SORT_DIALOG_RATING_X = 190.0
    const val SORT_DIALOG_RATING_Y = 415.0
    const val SORT_DIALOG_OK_X = 780.0
    const val SORT_DIALOG_OK_Y = 1775.0
    const val FILTER_DIALOG_RESET_X = 885.0
    const val FILTER_DIALOG_RESET_Y = 1595.0

    // --- Guest Borrow Confirmation dialog ("Borrow this Legacy?") (1080x1920) ---
    const val GUEST_BORROW_OK_X = 775.0
    const val GUEST_BORROW_OK_Y = 1252.0

    // --- Umamusume Details popup (1080x1920) ---
    const val DETAILS_CLOSE_X = 540.0
    const val DETAILS_CLOSE_Y = 1775.0
    const val DETAILS_NEXT_ARROW_X = 1048.0
    const val DETAILS_NEXT_ARROW_Y = 683.0
    const val SKILL_DETAILS_CLOSE_X = 540.0
    const val SKILL_DETAILS_CLOSE_Y = 1255.0

    // --- 5-column grid layout (1080x1920, measured live) ---
    val GRID_COL_X: IntArray = intArrayOf(126, 333, 534, 735, 936)
    const val GRID_TOP_Y = 1045
    const val GRID_SAFE_BOTTOM_Y = 1448
    const val CANONICAL_ROW0_PILL_Y = 1266
    const val CANONICAL_ROW0_PORTRAIT_Y = 1165
    const val PILL_TO_PORTRAIT_DY = 101
    const val ROW_PITCH_PX = 230
    const val PILL_HALF_W = 72
    const val PILL_HALF_H = 22
    const val MIN_SAFE_PORTRAIT_Y = 1110
    const val MAX_SAFE_PORTRAIT_Y = 1400
    const val ROW_STEP_DRAG_PX = 185
    const val ROW_STEP_DURATION_MS = 850L

    /**
     * True when any visible non-blocked match for [targetScore] sits in a top-clipped row whose
     * portrait is scrolled above the viewport (risking mis-presses, hidden red banners, or tap misses).
     */
    fun needsTopUncoverScroll(cells: List<LegacyGridCell>, targetScore: Int): Boolean =
        cells.any { it.score == targetScore && it.state != LegacyCardState.BLOCKED && it.portraitCy < MIN_SAFE_PORTRAIT_Y }

    /**
     * Safe touch Y inside a visible card's bounds. For unclipped rows returns `portraitCy` clamped
     * into `[MIN_SAFE_PORTRAIT_Y, MAX_SAFE_PORTRAIT_Y]`; for clipped top rows stays strictly above
     * the card's rating pill bottom so long-presses and taps can never spill onto the row below.
     */
    fun safeCardTouchY(cell: LegacyGridCell): Int {
        if (cell.portraitCy >= MIN_SAFE_PORTRAIT_Y) {
            return cell.portraitCy.coerceIn(MIN_SAFE_PORTRAIT_Y, MAX_SAFE_PORTRAIT_Y)
        }
        val visibleTop = GRID_TOP_Y + 8
        val visibleBottom = (cell.pillCy - 4).coerceAtLeast(visibleTop)
        return ((visibleTop + visibleBottom) / 2).coerceIn(visibleTop, MAX_SAFE_PORTRAIT_Y)
    }

    /** Session-wide cache of resolved guest `normalizedTrainerName -> ratingScore` for instant reuse. */
    private val sessionGuestRatingCache = java.util.concurrent.ConcurrentHashMap<String, Int>()

    fun cachedGuestRating(trainerName: String): Int? =
        normalizeToken(trainerName).takeIf { it.isNotEmpty() }?.let { sessionGuestRatingCache[it] }

    fun cacheGuestRating(trainerName: String, ratingScore: Int) {
        val key = normalizeToken(trainerName)
        if (key.isNotEmpty() && ratingScore in 300..40_000) {
            sessionGuestRatingCache[key] = ratingScore
        }
    }

    fun invalidateGuestRating(trainerName: String) {
        val key = normalizeToken(trainerName)
        if (key.isNotEmpty()) {
            sessionGuestRatingCache.remove(key)
        }
    }

    fun clearSessionCache() {
        sessionGuestRatingCache.clear()
    }

    /**
     * Resolves visible non-blocked cells matching [targetScore] without ever guessing on duplicates.
     * Callers with no trainer identity (e.g. rating-only veteran picks) must fail closed on [Ambiguous].
     */
    fun resolveRatingCell(cells: List<LegacyGridCell>, targetScore: Int): LegacyRatingCellResolution {
        val matches = cells.filter { it.score == targetScore && it.state != LegacyCardState.BLOCKED }
        return when (matches.size) {
            0 -> LegacyRatingCellResolution.NotFound
            1 -> LegacyRatingCellResolution.Unique(matches[0])
            else -> LegacyRatingCellResolution.Ambiguous(matches)
        }
    }

    /** Equal ratings include blocked cards. Only inspected identities distinguish similar guest windows. */
    class RatingProgress(private val targetScore: Int) {
        private var previousScores = emptyList<Int>()
        private var previousTrainers = emptyList<String>()
        var stalls = 0
            private set
        var inBlock = false
            private set

        fun advance(cells: List<LegacyGridCell>, inspectedTrainers: List<String>): Boolean {
            val scores = cells.map { it.score }
            if (targetScore in scores) {
                inBlock = true
            } else if (inBlock && scores.isNotEmpty()) {
                return false
            }
            val trainers = inspectedTrainers.map { normalizeToken(it) }
            stalls = if (scores.isNotEmpty() && scores == previousScores && trainers == previousTrainers) stalls + 1 else 0
            previousScores = scores
            previousTrainers = trainers
            return stalls < 3
        }
    }

    data class RatingWindow(val cells: List<LegacyGridCell>, val viewport: String = "") {
        fun rowAt(hit: LegacyGridCell): List<Triple<Int, Int, LegacyCardState>> = cells.filter { it.pillCy == hit.pillCy }.map { Triple(it.cx, it.score, it.state) }

        fun sortedDescending(): Boolean = cells.isNotEmpty() && cells.zipWithNext().all { (a, b) -> a.score >= b.score }
    }

    /**
     * A local Unique is provisional at either open edge. Follow the sorted block one row at a time,
     * checking even windows containing only blocked matches. Never return pre-scroll tap coordinates.
     * The caller supplies fresh observations; tests can replay the same moves without an Android UI.
     */
    fun resolveRatingCell(
        initial: RatingWindow,
        targetScore: Int,
        moveRow: (down: Boolean) -> RatingWindow,
    ): LegacyRatingCellResolution {
        val local = resolveRatingCell(initial.cells, targetScore)
        if (local !is LegacyRatingCellResolution.Unique) return local
        if (!initial.sortedDescending()) return LegacyRatingCellResolution.Unverified
        var window = initial
        var hit = local.cell
        val anchor = initial.rowAt(hit)
        var remainingMoves = 40
        for (down in listOf(true, false)) {
            fun edgeScore(): Int = if (down) window.cells.last().score else window.cells.first().score
            val initialEdge = if (down) initial.cells.last() else initial.cells.first()
            if (initialEdge.score != targetScore) continue
            var visible = true
            var stalls = 0
            while (edgeScore() == targetScore && stalls < 3) {
                if (remainingMoves-- <= 0) return LegacyRatingCellResolution.Unverified
                val next = moveRow(down)
                if (!next.sortedDescending()) return LegacyRatingCellResolution.Unverified
                if (next == window) {
                    stalls++
                    continue
                }
                stalls = 0
                window = next
                when (val found = resolveRatingCell(window.cells, targetScore)) {
                    is LegacyRatingCellResolution.Ambiguous -> return found
                    is LegacyRatingCellResolution.Unique -> {
                        // An overlapping row moves up on a downward peek and vice versa. An equal
                        // score at the same screen position on a changed page is not proof of overlap.
                        val other = found.cell
                        val shift = if (down) hit.pillCy - other.pillCy else other.pillCy - hit.pillCy
                        if (!visible || other.cx != hit.cx || shift !in 1..ROW_PITCH_PX || window.rowAt(other) != anchor) {
                            return LegacyRatingCellResolution.Ambiguous(listOf(hit, other))
                        }
                        hit = other
                    }
                    LegacyRatingCellResolution.NotFound -> visible = false
                    LegacyRatingCellResolution.Unverified -> return found
                }
                val wrongDirection = if (down) edgeScore() > targetScore else edgeScore() < targetScore
                if (wrongDirection) return LegacyRatingCellResolution.Unverified
            }

            // If the hit scrolled out, reverse until that same column is visible again. Loss of
            // the anchor, unreadable OCR, and exhaustion are failures, never permission to guess.
            while (!visible) {
                if (remainingMoves-- <= 0) return LegacyRatingCellResolution.Unverified
                window = moveRow(!down)
                if (!window.sortedDescending()) return LegacyRatingCellResolution.Unverified
                when (val restored = resolveRatingCell(window.cells, targetScore)) {
                    is LegacyRatingCellResolution.Unique -> {
                        if (restored.cell.cx != hit.cx || window.rowAt(restored.cell) != anchor) {
                            return LegacyRatingCellResolution.Ambiguous(listOf(hit, restored.cell))
                        }
                        hit = restored.cell
                        visible = true
                    }
                    LegacyRatingCellResolution.NotFound -> {
                        if (window.cells.none { it.score == targetScore }) return LegacyRatingCellResolution.Unverified
                    }
                    else -> return restored
                }
            }
        }
        return LegacyRatingCellResolution.Unique(hit)
    }

    /** Only exact identity ends a search early. A second fallback must not hide a later exact hit. */
    private class GuestMatches<T : Any>(private val wantedTrainer: String) {
        private val confusables = mutableSetOf<T>()

        fun observe(trainerOcr: String, key: T): TrainerMatchStrength {
            val strength = classifyTrainerDetailsMatch(trainerOcr, wantedTrainer)
            if (strength == TrainerMatchStrength.CONFUSABLE) confusables += key
            return strength
        }

        fun uniqueFallback(): T? = confusables.singleOrNull()
    }

    /**
     * Inspect the contiguous Rating Desc block, including blocked-only rows. A guest can reappear
     * in overlapping windows, so track the unfolded trainer token and column, not its moving Y.
     * Never return a tap location from a window we have already scrolled away from.
     */
    fun selectVerifiedGuestCandidate(
        initial: List<LegacyGridCell>,
        targetScore: Int,
        wantedTrainer: String,
        moveRow: (down: Boolean) -> List<LegacyGridCell>,
        verifyCell: (LegacyGridCell) -> Pair<String, Int>?,
    ): LegacyGridCell? {
        if (targetScore <= 0 || initial.none { it.score == targetScore }) return null
        val matches = GuestMatches<Pair<String, Int>>(wantedTrainer)
        var cells = initial
        var down = cells.first().score != targetScore
        val needLowerEdge = cells.last().score == targetScore
        var progress = RatingProgress(targetScore)
        var returning = false
        var incomplete = false

        repeat(80) {
            if (cells.isEmpty() || !cells.zipWithNext().all { (a, b) -> a.score >= b.score }) return null
            val inspected = mutableListOf<String>()
            val visible = mutableMapOf<Pair<String, Int>, LegacyGridCell>()
            for (cell in cells) {
                if (cell.score != targetScore || cell.state == LegacyCardState.BLOCKED) continue
                val details = verifyCell(cell) ?: return null
                val token = normalizeToken(extractTrainerName(details.first))
                inspected += token
                if (token.isEmpty() || details.second <= 0) incomplete = true
                if (details.second != targetScore) continue
                val key = token to cell.cx
                when (matches.observe(details.first, key)) {
                    TrainerMatchStrength.EXACT -> return cell
                    TrainerMatchStrength.CONFUSABLE -> if (visible.put(key, cell) != null) incomplete = true
                    TrainerMatchStrength.NONE -> Unit
                }
            }

            val advancing = progress.advance(cells, inspected)
            val edge = if (down) cells.last().score else cells.first().score
            val passedBlock = if (down) edge < targetScore else edge > targetScore
            if (returning) {
                if (incomplete) return null
                val key = matches.uniqueFallback() ?: return null
                visible[key]?.let { return it }
                if (!advancing || passedBlock) return null
            } else if (edge != targetScore || !advancing) {
                if (edge != targetScore && !passedBlock) return null
                // A search can land in the middle. Check the upper edge first, then the lower.
                if (down || !needLowerEdge) {
                    if (incomplete) return null
                    val key = matches.uniqueFallback() ?: return null
                    visible[key]?.let { return it }
                    returning = true
                }
                down = !down
                progress = RatingProgress(targetScore)
            }
            cells = moveRow(down)
        }
        return null
    }

    /** Resolve a fresh Details '>' sweep. Interrupted scans cannot establish a unique fallback. */
    fun resolveGuestDetailsRating(wantedTrainer: String, readStep: (Int) -> Pair<String, Int>?): Int? {
        val matches = GuestMatches<Pair<String, Int>>(wantedTrainer)
        val seen = mutableSetOf<Pair<String, Int>>()
        for (step in 0 until 80) {
            val (ocr, rating) = readStep(step) ?: return null
            val token = normalizeToken(extractTrainerName(ocr))
            val key = token to rating
            if (token.isNotEmpty() && !seen.add(key)) return matches.uniqueFallback()?.second?.takeIf { it > 0 }
            // An unreadable provisional rating cannot win, but must not hide a later exact trainer.
            if (matches.observe(ocr, key) == TrainerMatchStrength.EXACT) return rating.takeIf { it > 0 }
        }
        return null
    }

    // Do not drop misconfigured guests during parsing: the navigator must report a failed selection.
    fun hasRequiredIdentity(target: LegacyTarget): Boolean = target.source != LegacySource.GUEST || target.trainerName.isNotBlank()

    fun normalizeToken(text: String): String = text.lowercase().filter { it.isLetterOrDigit() }

    /** Parses a JSON string for one LegacyTarget (blank / invalid JSON returns null). */
    fun parseLegacyTarget(rawJson: String?, defaultSource: LegacySource): LegacyTarget? {
        val trimmed = rawJson?.trim().orEmpty()
        if (trimmed.isEmpty() || trimmed == "null" || trimmed == "{}") return null
        return try {
            val obj = JSONObject(trimmed)
            val srcStr = obj.optString("source", "").trim().lowercase()
            val source =
                when (srcStr) {
                    "guest", "guests" -> LegacySource.GUEST
                    "veteran", "own", "owned" -> LegacySource.VETERAN
                    else -> defaultSource
                }
            val rating = obj.optInt("ratingScore", 0).takeIf { it in 300..40_000 } ?: 0
            val trainer = obj.optString("trainerName", "").trim()
            val uma = obj.optString("umaName", "").trim()
            val blue = obj.optString("blueSpark", "").trim().uppercase()
            val pink = obj.optString("pinkSpark", "").trim().uppercase()
            LegacyTarget(
                source = source,
                ratingScore = rating,
                trainerName = trainer,
                umaName = uma,
                blueSpark = blue,
                pinkSpark = pink,
            ).takeIf { it.isConfigured }
        } catch (_: Exception) {
            null
        }
    }

    /** Serializes a LegacyTarget to compact JSON for queueState persistence. */
    fun toJson(target: LegacyTarget?): String {
        if (target == null || !target.isConfigured) return ""
        return JSONObject().apply {
            put("source", if (target.source == LegacySource.GUEST) "guest" else "veteran")
            if (target.ratingScore > 0) put("ratingScore", target.ratingScore)
            if (target.trainerName.isNotBlank()) put("trainerName", target.trainerName)
            if (target.umaName.isNotBlank()) put("umaName", target.umaName)
            if (target.blueSpark.isNotBlank()) put("blueSpark", target.blueSpark)
            if (target.pinkSpark.isNotBlank()) put("pinkSpark", target.pinkSpark)
        }.toString()
    }

    /**
     * Parses a veteran/guest rating score from an OCR string (e.g. `"20,456"`, `"17456"`, `"9,890"`).
     * Strict: rejects noisy garbage so we never click the wrong veteran on a misread.
     */
    fun parseRatingScore(rawOcr: String): Int? {
        val trimmed = rawOcr.trim()
        if (trimmed.isEmpty()) return null
        val compact = trimmed.replace(" ", "")
        val digits = compact.filter { it.isDigit() }
        if (digits.length !in 3..5) return null
        // Allow at most 2 non-digit chars (e.g. comma/period) alongside the digits.
        if (digits.length + 2 < compact.length) return null
        val value = digits.toIntOrNull() ?: return null
        return value.takeIf { it in 300..40_000 }
    }

    /**
     * Locates horizontal rating-pill bottom borders in the Legacy Picker grid (ported from
     * `uma-it-bot/nav.rs::pill_bottoms`, calibrated for 1080x1920).
     *
     * Returns sorted pill-center Y coordinates inside `(topY + 12)..bottomY`.
     */
    fun findRatingPillCenterYs(
        width: Int,
        height: Int,
        lumaAt: (x: Int, y: Int) -> Int,
        colCenters: IntArray = GRID_COL_X,
        topY: Int = GRID_TOP_Y,
        bottomY: Int = GRID_SAFE_BOTTOM_Y,
    ): List<Int> {
        if (width < 600 || height < 1200) return listOf(CANONICAL_ROW0_PILL_Y)
        val scale = height / 1920.0
        val halfW = (46.0 * scale).roundToInt().coerceAtLeast(16)
        val up = (18.0 * scale).roundToInt().coerceAtLeast(10)
        val scanTop = topY.coerceIn(0, height - 1)
        val scanBot = bottomY.coerceIn(scanTop + up + 4, height)
        val rows = scanBot - scanTop
        if (rows <= up + 4) return listOf(CANONICAL_ROW0_PILL_Y)

        val clusters = mutableListOf<Pair<Int, MutableSet<Int>>>()
        for ((colIdx, rawCx) in colCenters.withIndex()) {
            val cx = (rawCx * width / 1080.0).roundToInt()
            val x0 = (cx - halfW).coerceAtLeast(0)
            val x1 = (cx + halfW).coerceAtMost(width)
            if (x1 <= x0 + 8) continue

            val lo = IntArray(rows)
            val hi = IntArray(rows)
            val mean = DoubleArray(rows)
            val span = (x1 - x0).toDouble()
            for (r in 0 until rows) {
                val y = scanTop + r
                var mn = 255
                var mx = 0
                var sum = 0
                for (x in x0 until x1) {
                    val v = lumaAt(x, y)
                    if (v < mn) mn = v
                    if (v > mx) mx = v
                    sum += v
                }
                lo[r] = mn
                hi[r] = mx
                mean[r] = sum / span
            }

            for (i in up until rows) {
                if (hi[i] - lo[i] > 16) continue
                if (mean[i] !in 185.0..244.0) continue
                if (hi[i - 2] < 245) continue
                if (max(mean[i - 1], mean[i - 2]) < mean[i] + 12.0) continue

                var innerLo = 255
                var innerHi = 0
                for (k in (i - up) until (i - 3)) {
                    if (lo[k] < innerLo) innerLo = lo[k]
                    if (hi[k] > innerHi) innerHi = hi[k]
                }
                if (innerLo >= 185 || innerHi < 245) continue

                val yb = scanTop + i
                val existing = clusters.firstOrNull { abs(it.first - yb) <= 12 }
                if (existing != null) {
                    existing.second += colIdx
                } else {
                    clusters += yb to mutableSetOf(colIdx)
                }
            }
        }

        val pitch = (ROW_PITCH_PX * scale).roundToInt()
        val consensus = clusters.filter { it.second.size >= 2 }
        val bottoms =
            if (consensus.isNotEmpty()) {
                clusters
                    .filter { (y, cols) ->
                        cols.size >= 2 ||
                            consensus.any { (anchorY, _) ->
                                val dist = abs(y - anchorY)
                                val mod = dist % pitch
                                mod <= 16 || pitch - mod <= 16
                            }
                    }.map { it.first }
                    .toMutableList()
            } else {
                clusters.map { it.first }.toMutableList()
            }
        val base = bottoms.toList()
        for (r in base) {
            for (other in listOf(r - pitch, r + pitch)) {
                if (other > scanTop + up && other < scanBot && bottoms.none { abs(it - other) <= 14 }) {
                    bottoms += other
                }
            }
        }

        val centerOffset = (15.0 * scale).roundToInt()
        val centers =
            bottoms
                .sorted()
                .map { (it - centerOffset).coerceIn(scanTop + 12, scanBot - 12) }
                .distinct()
        return if (centers.isNotEmpty()) centers else listOf((CANONICAL_ROW0_PILL_Y * scale).roundToInt())
    }

    /**
     * True when the specific grid slot at `(cx, pillCy)` renders a rating pill (either a normal
     * bright white pill or a dimmed `! Duplicate` / `! Trainee` pill). Rejects the top-left
     * `Remove` tile and empty trailing cells so digit OCR never hallucinates out-of-order scores.
     */
    fun hasRatingPillAt(
        width: Int,
        height: Int,
        lumaAt: (x: Int, y: Int) -> Int,
        cx: Int,
        pillCy: Int,
    ): Boolean {
        if (width < 600 || height < 1200) return true
        val scale = height / 1920.0
        val halfW = (46.0 * scale).roundToInt().coerceAtLeast(16)
        val up = (18.0 * scale).roundToInt().coerceAtLeast(10)
        val expectedBottom = (pillCy + 15.0 * scale).roundToInt()
        val scaledCx = (cx * width / 1080.0).roundToInt()
        val x0 = (scaledCx - halfW).coerceAtLeast(0)
        val x1 = (scaledCx + halfW).coerceAtMost(width)
        if (x1 <= x0 + 8) return false
        val span = (x1 - x0).toDouble()

        for (yb in (expectedBottom - 4)..(expectedBottom + 4)) {
            if (yb - up < 0 || yb >= height) continue
            var mn = 255
            var mx = 0
            var sum = 0
            var m1Sum = 0
            var m2Sum = 0
            var p2Hi = 0
            for (x in x0 until x1) {
                val v = lumaAt(x, yb)
                if (v < mn) mn = v
                if (v > mx) mx = v
                sum += v
                m1Sum += lumaAt(x, yb - 1)
                val v2 = lumaAt(x, yb - 2)
                m2Sum += v2
                if (v2 > p2Hi) p2Hi = v2
            }
            val avg = sum / span
            val m1 = m1Sum / span
            val m2 = m2Sum / span
            if (mx - mn > 16) continue
            if (avg !in 115.0..244.0) continue
            if (p2Hi < 150) continue
            if (max(m1, m2) < avg + 10.0) continue

            var inLo = 255
            var inHi = 0
            for (yy in (yb - up) until (yb - 3)) {
                for (x in x0 until x1) {
                    val vi = lumaAt(x, yy)
                    if (vi < inLo) inLo = vi
                    if (vi > inHi) inHi = vi
                }
            }
            if (inLo < 185 && (inHi - inLo) >= 80) return true
        }
        return false
    }

    /**
     * Decides the next touch swipe for locating [targetScore] in a sorted Legacy Picker grid.
     * Under `Rating Desc` (`isAsc = false`):
     * - `target < minVisible` -> scroll down the list (drag finger UP).
     * - `target > maxVisible` -> scroll up the list (drag finger DOWN).
     * - `minVisible <= target <= maxVisible` -> short half-row scroll down to expose clipped Row 1.
     */
    fun chooseRatingScrollStep(
        targetScore: Int,
        visibleScores: List<Int>,
        isAsc: Boolean = false,
    ): LegacyScrollStep {
        val maxOpt = visibleScores.maxOrNull()
        val cleanMin = maxOpt?.let { mx -> visibleScores.filter { it * 3 >= mx }.minOrNull() }
        if (maxOpt == null || cleanMin == null) {
            return LegacyScrollStep(scrollDownList = true, dragPx = ROW_STEP_DRAG_PX, durationMs = ROW_STEP_DURATION_MS)
        }
        return when {
            targetScore < cleanMin -> {
                val gap = cleanMin - targetScore
                val (drag, duration) =
                    when {
                        gap > 2500 -> 520 to 450L
                        gap > 1000 -> 380 to 450L
                        gap > 350 -> 260 to 650L
                        else -> ROW_STEP_DRAG_PX to 800L
                    }
                LegacyScrollStep(scrollDownList = !isAsc, dragPx = drag, durationMs = duration)
            }
            targetScore > maxOpt -> {
                val gap = targetScore - maxOpt
                val (drag, duration) =
                    when {
                        gap > 2500 -> 520 to 450L
                        gap > 1000 -> 380 to 450L
                        gap > 350 -> 260 to 650L
                        else -> ROW_STEP_DRAG_PX to 800L
                    }
                LegacyScrollStep(scrollDownList = isAsc, dragPx = drag, durationMs = duration)
            }
            else -> {
                // Target falls inside the visible min..max bracket (often sitting in occluded Row 1).
                LegacyScrollStep(scrollDownList = true, dragPx = 155, durationMs = 800L)
            }
        }
    }

    private val trainerField = Regex("""Trainer\s+(.+)""", RegexOption.IGNORE_CASE)

    /**
     * Locates the left X coordinate (relative to the `Trainer <Name> (i)` crop region) of the
     * circular dark-slate `(i)` info-button ring so OCR crops strictly to the left of `(i)` and
     * never glues `i` / `i)` / `)` onto trainer names (e.g. `Trainer Moxannai`).
     */
    fun findTrainerInfoIconLeftX(
        width: Int,
        height: Int,
        rgbAt: (x: Int, y: Int) -> Triple<Int, Int, Int>,
        minLeftX: Int = 170,
    ): Int? {
        if (width < 240 || height < 40) return null
        val coolCounts = IntArray(width)
        val startX = minLeftX.coerceIn(0, width - 1)
        for (x in startX until width) {
            var count = 0
            for (y in 0 until height) {
                val (r, g, b) = rgbAt(x, y)
                val luma = (r * 77 + g * 150 + b * 29) shr 8
                if (luma < 135 && b >= r - 2) count++
            }
            coolCounts[x] = count
        }
        val minArc = (height * 10 / 70).coerceAtLeast(6)
        val minSpanPx = (height * 40 / 70).coerceAtLeast(24)
        val maxSpanPx = (height * 62 / 70).coerceAtLeast(36)
        for (left in startX until (width - minSpanPx)) {
            if (coolCounts[left] < minArc) continue
            for (span in minSpanPx..maxSpanPx) {
                val right = left + span
                if (right >= width) break
                if (coolCounts[right] < minArc) continue
                var ringCols = 0
                for (x in left..right) {
                    if (coolCounts[x] >= 4) ringCols++
                }
                if (ringCols * 4 >= (span + 1) * 3) {
                    return (left - 2).coerceAtLeast(minLeftX)
                }
            }
        }
        return null
    }
    private val infoIcon =
        Regex(
            """\s*(?:[\(\[\{]\s*[i1l!|j]\s*[\)\]\}]?|[i1l!|j]\s*[\)\]\}]|[ⓘℹ①©®])[\s\p{Punct}]*$""",
            RegexOption.IGNORE_CASE,
        )
    private val trailingUnbalancedCloseBracket = Regex("""\s*[\)\]\}]\s*$""")
    private val trailingBareInfoGlyph = Regex("""\s+[i!|©®]$""", RegexOption.IGNORE_CASE)

    /** Only a single labelled line establishes identity. Never strip an actual final letter i. */
    fun extractTrainerName(detailsOcr: String): String {
        val name = detailsOcr.lineSequence().mapNotNull { trainerField.matchEntire(it.trim())?.groupValues?.get(1) }.singleOrNull()
        return name?.replace(infoIcon, "")?.trim().orEmpty()
    }

    fun matchesTrainerDetails(
        detailsOcr: String,
        wantedTrainer: String,
        wantedUma: String = "",
    ): Boolean = classifyTrainerDetailsMatch(detailsOcr, wantedTrainer, wantedUma) != TrainerMatchStrength.NONE

    fun classifyTrainerDetailsMatch(
        detailsOcr: String,
        wantedTrainer: String,
        wantedUma: String = "",
    ): TrainerMatchStrength {
        val rawExtracted = extractTrainerName(detailsOcr)
        val extracted = normalizeToken(rawExtracted)
        val wanted = normalizeToken(wantedTrainer)
        if (wanted.isEmpty() || extracted.isEmpty()) return TrainerMatchStrength.NONE
        val normUma = normalizeToken(wantedUma)
        if (normUma.isNotEmpty() && !canonicalConfusables(normalizeToken(detailsOcr)).contains(canonicalConfusables(normUma))) {
            return TrainerMatchStrength.NONE
        }
        if (extracted == wanted) return TrainerMatchStrength.EXACT
        if (canonicalConfusables(extracted) == canonicalConfusables(wanted)) return TrainerMatchStrength.CONFUSABLE
        val rawLineValue =
            detailsOcr.lineSequence().mapNotNull { trainerField.matchEntire(it.trim())?.groupValues?.get(1) }.singleOrNull()?.trim().orEmpty()
        if (rawLineValue.isNotEmpty() && rawLineValue.none { it == '(' || it == '[' || it == '{' }) {
            val withoutCloseBracket = normalizeToken(rawLineValue.replace(trailingUnbalancedCloseBracket, ""))
            if (withoutCloseBracket.isNotEmpty() && withoutCloseBracket != extracted) {
                if (withoutCloseBracket == wanted) return TrainerMatchStrength.CONFUSABLE
                if (canonicalConfusables(withoutCloseBracket) == canonicalConfusables(wanted)) return TrainerMatchStrength.CONFUSABLE
            }
        }
        val withoutBareInfo = normalizeToken(rawExtracted.replace(trailingBareInfoGlyph, ""))
        if (withoutBareInfo.isNotEmpty() &&
            withoutBareInfo != extracted &&
            canonicalConfusables(withoutBareInfo) == canonicalConfusables(wanted)
        ) {
            return TrainerMatchStrength.CONFUSABLE
        }
        return TrainerMatchStrength.NONE
    }

    /** Checks whether a card's `View Sparks On` blue/pink spark OCR matches the optional filter. */
    fun matchesSparkPreFilter(sparkOcr: String, wantedBlue: String, wantedPink: String): Boolean {
        val norm = normalizeToken(sparkOcr)
        if (wantedBlue.isNotBlank()) {
            val b = normalizeToken(wantedBlue)
            val aliases =
                when (b) {
                    "spd", "speed" -> listOf("spd", "speed")
                    "sta", "stamina" -> listOf("sta", "stamina")
                    "pwr", "pow", "power" -> listOf("pwr", "pow", "power")
                    "gut", "guts" -> listOf("gut", "guts")
                    "wit" -> listOf("wit")
                    else -> listOf(b)
                }
            if (norm.isNotEmpty() && aliases.none { norm.contains(it) }) return false
        }
        if (wantedPink.isNotBlank()) {
            val p = normalizeToken(wantedPink)
            val aliases =
                when (p) {
                    "med", "medium" -> listOf("med", "medium")
                    "turf" -> listOf("turf")
                    "dirt" -> listOf("dirt")
                    "spr", "sprint" -> listOf("spr", "sprint")
                    "mile" -> listOf("mile")
                    "long" -> listOf("long")
                    "front" -> listOf("front")
                    "pace" -> listOf("pace")
                    "late" -> listOf("late")
                    "end" -> listOf("end")
                    else -> listOf(p)
                }
            if (norm.isNotEmpty() && aliases.none { norm.contains(it) }) return false
        }
        return true
    }

    /** True when a patch around `(cx, cy)` has Umamusume's bright lime-green active button/tab fill. */
    fun isGreenLit(
        width: Int,
        height: Int,
        rgbAt: (x: Int, y: Int) -> Triple<Int, Int, Int>,
        cx: Int,
        cy: Int,
        halfBox: Int = 14,
    ): Boolean {
        val x0 = (cx - halfBox).coerceAtLeast(0)
        val x1 = (cx + halfBox).coerceAtMost(width - 1)
        val y0 = (cy - halfBox).coerceAtLeast(0)
        val y1 = (cy + halfBox).coerceAtMost(height - 1)
        if (x1 <= x0 || y1 <= y0) return false
        var green = 0
        var total = 0
        for (y in y0..y1 step 2) {
            for (x in x0..x1 step 2) {
                val (r, g, b) = rgbAt(x, y)
                total++
                if (g >= 150 && g > r + 20 && g > b + 35) green++
            }
        }
        return total > 0 && green * 100 >= total * 25
    }

    /** True when the banner above a portrait at `(cx, portraitCy)` carries a red `! Duplicate` / `! Trainee` tag. */
    fun hasRedBlockedBanner(
        width: Int,
        height: Int,
        rgbAt: (x: Int, y: Int) -> Triple<Int, Int, Int>,
        cx: Int,
        portraitCy: Int,
    ): Boolean {
        val x0 = (cx - 70).coerceAtLeast(0)
        val x1 = (cx + 70).coerceAtMost(width - 1)
        val y0 = (portraitCy - 102).coerceAtLeast(0)
        val y1 = (portraitCy - 66).coerceAtMost(height - 1)
        if (x1 <= x0 || y1 <= y0) return false
        var red = 0
        var total = 0
        for (y in y0..y1 step 2) {
            for (x in x0..x1 step 3) {
                val (r, g, b) = rgbAt(x, y)
                total++
                if (r >= 195 && r > g + 75 && r > b + 75) red++
            }
        }
        return total > 0 && red * 100 >= total * 22
    }

    private fun canonicalConfusables(s: String): String =
        s
            .replace('1', 'l')
            .replace('i', 'l')
            .replace('0', 'o')
}
