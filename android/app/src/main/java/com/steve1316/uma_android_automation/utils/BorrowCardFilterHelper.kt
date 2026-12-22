package com.steve1316.uma_android_automation.utils

import org.json.JSONObject
import kotlin.math.roundToInt

enum class BorrowFilterResult {
    APPLIED,
    EMPTY_POOL,
    DIALOG_FAILED,
}

/**
 * Pure geometry, specialty lookup, and checkbox resolution for Umamusume's
 * 1080x1920 Borrow Card picker (ported from `uma-it-bot/support_deck.rs` + `nav.rs`).
 *
 * General-purpose: card specialties are loaded from the master catalog asset
 * `support_card_types.json`; no account- or card-specific values are hardcoded.
 */
object BorrowCardFilterHelper {
    // --- Borrow Card modal controls (1080x1920, measured live) ---
    const val BORROW_SORT_PILL_X = 700.0
    const val BORROW_SORT_PILL_Y = 1620.0
    const val BORROW_SORT_DIR_X = 910.0
    const val BORROW_SORT_DIR_Y = 1620.0
    const val BORROW_REFRESH_X = 977.0
    const val BORROW_REFRESH_Y = 1510.0

    /**
     * Bounded refresh budget for strict pinned borrow (initial filtered scan + up to 20 refreshes = 21 passes).
     * Refreshes cost negligible monies and keep the SSR + specialty filter active, so 20 retries reliably
     * locate a followed friend's MLB card while preventing an infinite loop if the card is truly absent.
     */
    const val PINNED_BORROW_MAX_REFRESHES = 20
    private const val FILTER_OPEN_ATTEMPTS = 3

    enum class Step {
        FILL,
        REPLACE,
        PINNED_CONFLICT,
        READY,
    }

    fun nextStep(
        smart: Boolean,
        preferredName: String?,
        empty: Boolean,
        duplicate: Boolean,
        traineeConflict: Boolean,
        forced: Boolean,
    ): Step {
        val conflict = smart && (duplicate || traineeConflict || forced)
        return when {
            conflict && !canReplaceBorrow(preferredName) -> Step.PINNED_CONFLICT
            empty -> Step.FILL
            conflict -> Step.REPLACE
            else -> Step.READY
        }
    }

    fun canReplaceBorrow(preferredName: String?): Boolean = preferredName.isNullOrBlank()

    fun confirmDescending(readDirection: () -> String, flip: () -> Unit): Boolean =
        when (normalizeCardKey(readDirection())) {
            "desc" -> true
            "asc" -> {
                flip()
                normalizeCardKey(readDirection()) == "desc"
            }
            else -> false
        }

    /** The filter survives refreshes, but an empty pool cancels it. Only a verified pool can be scanned. */
    fun <T : Any> searchPinned(
        specialty: String?,
        applyFilter: (String) -> BorrowFilterResult,
        ensureDesc: () -> Boolean,
        scan: (Int) -> T?,
        refresh: () -> Unit,
        stop: (String) -> T,
    ): T {
        if (specialty.isNullOrBlank()) return stop("unknown or ambiguous specialty")
        var needsFilter = true
        for (attempt in 0..PINNED_BORROW_MAX_REFRESHES) {
            if (attempt > 0) refresh()
            if (needsFilter) {
                var result = BorrowFilterResult.DIALOG_FAILED
                for (open in 1..FILTER_OPEN_ATTEMPTS) {
                    result = applyFilter(specialty)
                    if (result != BorrowFilterResult.DIALOG_FAILED) break
                }
                when (result) {
                    BorrowFilterResult.DIALOG_FAILED -> return stop("could not verify SSR + $specialty filter")
                    BorrowFilterResult.EMPTY_POOL -> continue
                    BorrowFilterResult.APPLIED -> needsFilter = false
                }
            }
            if (!ensureDesc()) return stop("could not confirm Desc sort")
            scan(attempt)?.let { return it }
        }
        return stop("not found after $PINNED_BORROW_MAX_REFRESHES refreshes")
    }

    // --- Display Settings -> Filter tab (1080x1920, measured live) ---
    const val FILTER_TAB_X = 780.0
    const val FILTER_TAB_Y = 205.0
    const val FILTER_RESET_X = 885.0
    const val FILTER_RESET_Y = 1595.0
    const val FILTER_CANCEL_X = 295.0
    const val FILTER_OK_X = 780.0
    const val FILTER_FOOTER_Y = 1775.0

    // --- 3-column fallback checkbox centers (1080x1920) ---
    private const val COL0_X = 106
    private const val COL1_X = 446
    private const val COL2_X = 782

    fun normalizeCardKey(text: String): String =
        text.lowercase().filter { it.isLetterOrDigit() }

    private val bracketedCardPattern = Regex("""^\s*\[([^\]]+)\]\s+(.+?)\s*$""")

    private fun canonicalConfusables(s: String): String =
        s
            .replace('1', 'l')
            .replace('i', 'l')
            .replace('0', 'o')

    /**
     * Matches a Borrow Card picker OCR row against a pinned preference (e.g.
     * `"[Wave of Gratitude] Fine Motion"`).
     *
     * Live OCR frequently corrupts the closing `]` bracket between the outfit line and character
     * line into an alphanumeric glyph (`l`, `1`, `I`, `D1`), which breaks a strict contiguous
     * substring check. For `[Epithet] Character` preferences, match the normalized epithet and
     * character in order with a small (`0..6` char) bridge for bracket/glyph noise plus `1/i/l`
     * and `0/o` confusables, while still rejecting any different epithet or character.
     */
    fun matchesPinnedRow(rowText: String, pinnedName: String): Boolean {
        val normRow = normalizeCardKey(rowText)
        val normPref = normalizeCardKey(pinnedName)
        if (normPref.isEmpty() || normRow.isEmpty()) return false
        if (normRow.contains(normPref)) return true

        val confRow = canonicalConfusables(normRow)
        val confPref = canonicalConfusables(normPref)
        if (confRow.contains(confPref)) return true

        val parsed = bracketedCardPattern.matchEntire(pinnedName) ?: return false
        val epithet = canonicalConfusables(normalizeCardKey(parsed.groupValues[1]))
        val character = canonicalConfusables(normalizeCardKey(parsed.groupValues[2]))
        if (epithet.isEmpty() || character.isEmpty()) return false

        var searchFrom = 0
        while (searchFrom <= confRow.length - epithet.length) {
            val epIdx = confRow.indexOf(epithet, searchFrom)
            if (epIdx < 0) return false
            val afterEp = epIdx + epithet.length
            val maxCharStart = (afterEp + 6).coerceAtMost(confRow.length)
            val chIdx = confRow.indexOf(character, afterEp)
            if (chIdx in afterEp..maxCharStart) return true
            searchFrom = epIdx + 1
        }
        return false
    }

    /** Parses `assets/support_card_types.json` (`{ normalizedFullName: supportType }`). */
    fun parseCatalogJson(rawJson: String): Map<String, String> {
        if (rawJson.isBlank()) return emptyMap()
        return try {
            val obj = JSONObject(rawJson)
            val out = HashMap<String, String>(obj.length())
            val keys = obj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val v = obj.optString(k, "").trim()
                if (k.isNotBlank() && v.isNotBlank()) {
                    out[k] = v
                }
            }
            out
        } catch (_: Exception) {
            emptyMap()
        }
    }

    /**
     * Resolves a support card's specialty label (`Speed`, `Stamina`, `Power`, `Guts`, `Wit`, `Pal`, `Group`)
     * from the master catalog map. A missing or ambiguous specialty blocks a pinned scan.
     */
    fun resolveSpecialty(cardName: String, catalog: Map<String, String>): String? {
        val key = normalizeCardKey(cardName)
        if (key.isEmpty() || catalog.isEmpty()) return null
        catalog[key]?.let { return it }

        // Fallback: substring match if all matching entries share one unique specialty.
        val matches = catalog.entries.filter { (k, _) -> k.contains(key) || key.contains(k) }.map { it.value }.distinct()
        return matches.singleOrNull()
    }

    /**
     * Resolves the checkbox center `(bx, by)` for a Rarity (`R`/`SR`/`SSR`) or Specialty
     * (`Speed`/`Stamina`/`Power`/`Guts`/`Wit`/`Pal`/`Group`) option inside `Display Settings -> Filter`.
     * Anchors off OCR word left-edge when visible; falls back to the calibrated 3-column grid.
     */
    fun resolveFilterCheckbox(
        ocrLines: List<Triple<Int, Int, String>>, // (leftX, centerY, text)
        label: String,
        isRarity: Boolean,
        frameHeight: Int = 1920,
    ): Pair<Int, Int>? {
        val want = normalizeCardKey(label)
        if (want.isEmpty()) return null

        val scale = frameHeight / 1920.0
        val calibrated: Pair<Int, Int>? =
            when (want) {
                "r" -> COL0_X to (415.0 * scale).roundToInt()
                "sr" -> COL1_X to (415.0 * scale).roundToInt()
                "ssr" -> COL2_X to (415.0 * scale).roundToInt()
                "speed" -> COL0_X to (625.0 * scale).roundToInt()
                "stamina" -> COL1_X to (625.0 * scale).roundToInt()
                "power" -> COL2_X to (625.0 * scale).roundToInt()
                "guts" -> COL0_X to (735.0 * scale).roundToInt()
                "wit" -> COL1_X to (735.0 * scale).roundToInt()
                "pal" -> COL2_X to (735.0 * scale).roundToInt()
                "group" -> COL0_X to (850.0 * scale).roundToInt()
                else -> null
            }

        val yLo = (frameHeight * if (isRarity) 14 else 24) / 100
        val yHi = (frameHeight * if (isRarity) 32 else 60) / 100
        val leftOffset = (frameHeight * if (isRarity) 0.033 else 0.058).roundToInt()

        val hit =
            ocrLines.firstOrNull { (_, cy, rawText) ->
                val norm = normalizeCardKey(rawText)
                val textOk =
                    if (want.length <= 3) {
                        norm == want
                    } else {
                        norm == want || norm.endsWith(want) || norm.startsWith(want)
                    }
                textOk && cy in yLo..yHi
            }
        if (hit != null) {
            val ocrBx = (hit.first - leftOffset).coerceIn(40, 1000)
            val ocrBy = hit.second
            if (calibrated != null) {
                // Keep OCR refinement strictly inside the checkbox box: if ML Kit merges the
                // specialty icon into the text block (shifting hit.first left), snap back to the
                // calibrated column center rather than tapping the empty dialog border.
                val maxDx = (36.0 * scale).roundToInt()
                val maxDy = (45.0 * scale).roundToInt()
                val bx = if (kotlin.math.abs(ocrBx - calibrated.first) <= maxDx) ocrBx else calibrated.first
                val by = if (kotlin.math.abs(ocrBy - calibrated.second) <= maxDy) ocrBy else calibrated.second
                return bx to by
            }
            return ocrBx to ocrBy
        }

        // Fixed 3-column layout fallback for 1080x1920.
        return calibrated
    }

    /** True when the Borrow Card list body shows an empty-filter notice. */
    fun isEmptyBorrowListText(rawOcr: String): Boolean {
        val norm = normalizeCardKey(rawOcr)
        return norm.contains("nomatching") ||
            norm.contains("noapplicable") ||
            norm.contains("nosupportcard") ||
            norm.contains("nocards")
    }
}
