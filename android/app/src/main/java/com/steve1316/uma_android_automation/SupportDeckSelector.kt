package com.steve1316.uma_android_automation

/**
 * Pure launch-safety policy for explicit saved-support-formation selection.
 *
 * Why this exists: with Auto-Fill off the navigator leaves whatever support formation the
 * career-start Support Formation screen currently shows, and the game defaults that screen to the
 * last deck actually used in a career. On 2026-08-13 a mission retry that required the hand-built
 * mission formation (Deck 5) launched on the game's default (Deck 2) instead -- Auto-Fill off and
 * Smart Borrow both worked, but nothing selected or positively verified the OWNED five-card
 * formation, and leaving Deck 5 active only in the separate Edit Support Deck editor does not make
 * it the career-start default. The wrong-deck career had to be caught by eye after it started.
 *
 * This object holds the pure decisions that make an explicit "require Deck N" contract enforceable
 * and JUnit-testable without a device: parsing the visible "Deck N" label into an exact identity,
 * the shortest-path step toward the requested deck, and the bounded read -> navigate -> re-read loop
 * that either reaches the requested deck or fails closed. Reads and taps are injected, so the loop
 * is exercised with fakes; the navigator wires the real OCR + arrow taps. An unknown or wrong deck
 * is always an [Outcome.Blocked], never a best-effort pass: Start Career must be unreachable unless
 * the active deck is exactly the requested one.
 */
internal object SupportDeckSelector {
    /** Saved support-formation slots the game exposes on the deck selector. */
    const val MIN_DECK = 1
    const val MAX_DECK = 10

    /**
     * Bound on deck-arrow steps. Ten decks with no wraparound means the farthest legal move is
     * [MAX_DECK] - [MIN_DECK] = 9 taps; the margin covers a stray re-read before the run fails closed
     * rather than looping. Exceeding it is a [Outcome.Blocked], never a silent give-up-and-proceed.
     */
    const val MAX_STEPS = 12

    /** More looks after an unreadable one ([readLookingAgain]). */
    const val LOOK_AGAIN_MAX = 2
    const val LOOK_AGAIN_SECONDS = 1.0

    /** Which deck-selector arrow to tap to move one step toward the requested deck. */
    enum class Direction { LEFT, RIGHT }

    /** The terminal result of trying to make the requested deck the active one. */
    sealed class Outcome {
        /** The active deck is exactly the requested deck (a fresh read confirmed it). */
        object Verified : Outcome()

        /** The requested deck could not be positively verified; the caller must refuse Start Career. */
        data class Blocked(val reason: String) : Outcome()
    }

    /**
     * The deck this launch must select, or null when no explicit deck is configured. The setting uses
     * 0 as its off sentinel (valid deck slots are 1..10), so 0 -> null (legacy behavior). A non-zero
     * value is returned as-is -- even an out-of-range one -- so the caller runs [run], which fails
     * closed on the invalid request instead of silently clamping it to a real deck or ignoring it.
     */
    fun requestedIndexOrNull(rawSetting: Int): Int? = rawSetting.takeIf { it != 0 }

    /**
     * Resolves the required deck for a launch. When trainee rotation is active and the slot carries a
     * non-zero override (`general.appliedRotationSupportDeckIndex`), that override takes precedence;
     * otherwise the queue's `runQueue.supportDeckIndex` applies. Non-rotation runs ignore any stale
     * rotation override.
     */
    fun resolveRequestedIndex(
        rotationActive: Boolean,
        rotationDeckIndex: Int,
        queueDeckIndex: Int,
    ): Int? =
        if (rotationActive && rotationDeckIndex != 0) {
            requestedIndexOrNull(rotationDeckIndex)
        } else {
            requestedIndexOrNull(queueDeckIndex)
        }

    private val deckLabelRegex = Regex("""deck\s*(10|[1-9])(?![\dlLiI|oO/])(?!\s*[\dlLiI|/])(?!\s+[oO](?:\s|$|\d))""", RegexOption.IGNORE_CASE)
    private val deckOneGlyphRegex = Regex("""(?i:deck)\s*[lI|](?=(?:\s|$))(?!\s*[\dlLiI|/])(?!\s+[oO](?:\s|$|\d))""")
    private val malformedDeckNumericOrGlyphRegex =
        Regex(
            """(?i:deck)\s*(?:0\d*|[oO]\d+|1[1-9]|[2-9]\d|\d{3,}|""" +
                """10(?:\s*[\dlLiI|/]|[oO]|\s+[oO](?=\s|$|\d))|""" +
                """1(?:\s+[\dlLiI|/]|[lLiI|oO/]|\s+[oO](?=\s|$|\d))|""" +
                """[2-9](?:\s*[\dlLiI|/]|[oO]|\s+[oO](?=\s|$|\d))|""" +
                """[lI|](?:[\dlI|/]|[oO](?=\s|$|\d)|\s+[\dlLiI|/]|(?:\s+[oO](?=\s|$|\d))))""",
        )
    private val hardMalformedDeckRegex =
        Regex(
            """(?i:deck)\s*(?:0\d*|[oO]\d+|1[1-9]|[2-9]\d|\d{3,}|""" +
                """(?:10|[1-9])(?:\s*\||\s+\d)|""" +
                """[lI|](?:[\dlI|/]|[oO](?=\s|$|\d)|\s+[\dlLiI|/]|(?:\s+[oO](?=\s|$|\d))))""",
        )
    private val suffixedDeckNumberRegex = Regex("""(?i:deck)\s*(10|[1-9])(?![0-9])""")

    private fun suffixedDeckNumberOrNull(ocrText: String): Int? {
        if (hardMalformedDeckRegex.containsMatchIn(ocrText)) return null
        val distinct = suffixedDeckNumberRegex.findAll(ocrText).mapNotNull { it.groupValues[1].toIntOrNull() }.toSet()
        if (distinct.size != 1) return null
        if (deckOneGlyphRegex.containsMatchIn(ocrText)) return null
        return distinct.single()
    }

    internal fun hasStandaloneDeckOneGlyph(ocrText: String): Boolean =
        !hasMalformedDeckLabel(ocrText) && deckLabelRegex.find(ocrText) == null && deckOneGlyphRegex.containsMatchIn(ocrText)

    internal fun hasMalformedDeckLabel(ocrText: String): Boolean {
        if (malformedDeckNumericOrGlyphRegex.containsMatchIn(ocrText)) return true
        val distinctMatches = deckLabelRegex.findAll(ocrText).mapNotNull { it.groupValues[1].toIntOrNull() }.toSet()
        if (distinctMatches.size > 1) return true
        if (distinctMatches.isNotEmpty() && deckOneGlyphRegex.containsMatchIn(ocrText)) return true
        return false
    }

    /**
     * Parse the OCR of the deck-selector label into an exact 1..10 identity. Requires a recognizable
     * "Deck" token immediately before the number, so a stray count elsewhere in the crop cannot be
     * read as the deck; a number outside 1..10, a leading zero ("Deck 01"), a trailing or
     * space-separated digit/lookalike suffix, conflicting/mixed deck reads ("Deck 01 Deck 2"), a
     * missing token, or an empty read is UNKNOWN (null).
     * Accepts a standalone `l`, `I`, or `|` directly after "Deck" as `1` only when [dotDeck] also
     * reads `1` (corroborating the common OCR misread of "Deck 1"), while rejecting repeated bars,
     * split digits, words, punctuation suffixes, and uncorroborated glyphs when page dots are null.
     * No fuzzy nearest-deck: an unreadable label fails closed upstream, it never guesses.
     */
    fun parseDeckLabel(ocrText: String, dotDeck: Int? = null): Int? {
        if (hasMalformedDeckLabel(ocrText)) return null
        val match = deckLabelRegex.find(ocrText)
        if (match != null) {
            val parsed = match.groupValues[1].toIntOrNull() ?: return null
            return if (parsed in MIN_DECK..MAX_DECK) parsed else null
        }
        return if (dotDeck == MIN_DECK && deckOneGlyphRegex.containsMatchIn(ocrText)) MIN_DECK else null
    }

    /**
     * Reconciles the OCR deck label with the 10-dot page indicator. Page dots are the authority when
     * present: when both read a deck they must agree (any disagreement fails closed as null); a
     * standalone Deck-1 lookalike glyph in [ocrText] is accepted only when [dotDeck] is `1`; a
     * suffixed `"Deck N ..."` label (such as `"Deck 3 Long"`, `"Deck 3i"`, `"Deck 3O"`, `"Deck 3/0"`)
     * is accepted when [dotDeck] proves deck `N` and fails closed when the label's number differs
     * from [dotDeck] or when [dotDeck] is null; out-of-range, leading-zero, pipe/split-digit, or
     * conflicting multi-deck reads always fail closed; when a deck has a custom name without a deck
     * number or empty OCR, the verified page-dot index supplies its exact 1..10 slot.
     */
    fun resolveDeckIdentity(ocrDeck: Int?, dotDeck: Int?, ocrText: String = ""): Int? {
        if (ocrText.isNotEmpty() && hasMalformedDeckLabel(ocrText)) {
            if (dotDeck != null) {
                val suffixed = suffixedDeckNumberOrNull(ocrText)
                if (suffixed != null && suffixed == dotDeck) return dotDeck
            }
            return null
        }
        if (ocrText.isNotEmpty() && hasStandaloneDeckOneGlyph(ocrText)) {
            return if (dotDeck == MIN_DECK) MIN_DECK else null
        }
        return when {
            ocrDeck != null && dotDeck != null -> if (ocrDeck == dotDeck) ocrDeck else null
            ocrDeck != null -> ocrDeck
            else -> dotDeck
        }
    }

    /**
     * Reconciles [ocrText] with the structured [SupportDeckTypeProbe.DeckDotProbeResult].
     * Fails closed (null) on non-Support-Formation screens, contradictory dot bars (2+ active
     * green dots or 10 inactive brown dots), or unreadable dot bars whose visible dots contradict
     * the parsed OCR deck.
     */
    internal fun resolveDeckIdentity(
        ocrText: String,
        dotProbe: com.steve1316.uma_android_automation.utils.SupportDeckTypeProbe.DeckDotProbeResult,
    ): Int? =
        when (dotProbe) {
            is com.steve1316.uma_android_automation.utils.SupportDeckTypeProbe.DeckDotProbeResult.Active ->
                resolveDeckIdentity(parseDeckLabel(ocrText, dotProbe.slot), dotProbe.slot, ocrText)
            com.steve1316.uma_android_automation.utils.SupportDeckTypeProbe.DeckDotProbeResult.NotSupportFormation,
            is com.steve1316.uma_android_automation.utils.SupportDeckTypeProbe.DeckDotProbeResult.Contradictory,
            -> null
            is com.steve1316.uma_android_automation.utils.SupportDeckTypeProbe.DeckDotProbeResult.Unreadable -> {
                val ocrDeck = parseDeckLabel(ocrText, dotDeck = null)
                val resolved = resolveDeckIdentity(ocrDeck, dotDeck = null, ocrText = ocrText) ?: return null
                if (dotProbe.activeSlots.any { it != resolved } || resolved in dotProbe.inactiveSlots) {
                    null
                } else {
                    resolved
                }
            }
        }

    /** The arrow to tap to move one step from [current] toward [requested], or null when already there. */
    fun stepToward(current: Int, requested: Int): Direction? =
        when {
            current == requested -> null
            current < requested -> Direction.RIGHT
            else -> Direction.LEFT
        }

    /**
     * One [read], then up to [LOOK_AGAIN_MAX] more while it comes back null (unreadable), [pause] before each. Any value ends
     * it, a wrong one too, and a stop ends it without another look.
     */
    internal fun <T : Any> readLookingAgain(
        pause: () -> Unit,
        stopped: () -> Boolean,
        read: () -> T?,
    ): T? {
        var value = read()
        var looks = 0
        while (value == null && looks < LOOK_AGAIN_MAX && !stopped()) {
            looks++
            pause()
            value = read()
        }
        return value
    }

    /**
     * Read the active deck, navigate toward [requested] with bounded arrow taps -- re-reading fresh
     * after every tap -- and return [Outcome.Verified] only when a fresh read equals [requested].
     * Fails closed on: an out-of-range request, an unreadable deck (initial or after a tap), a tap
     * that does not change the number (a stalled or boundary arrow), or exceeding [maxSteps].
     *
     * @param readDeck reads the currently-visible deck number; null when unreadable or ambiguous.
     * @param tapArrow taps the given selector arrow and lets the UI settle before the next read.
     */
    fun run(
        requested: Int,
        readDeck: () -> Int?,
        tapArrow: (Direction) -> Unit,
        maxSteps: Int = MAX_STEPS,
    ): Outcome {
        if (requested !in MIN_DECK..MAX_DECK) {
            return Outcome.Blocked("requested deck $requested is outside the valid range $MIN_DECK..$MAX_DECK")
        }
        var current = readDeck() ?: return Outcome.Blocked("the active deck number could not be read")
        var steps = 0
        while (current != requested) {
            if (steps >= maxSteps) {
                return Outcome.Blocked("did not reach Deck $requested within $maxSteps arrow steps (stuck reading Deck $current)")
            }
            val direction = stepToward(current, requested) ?: break
            tapArrow(direction)
            steps++
            val next = readDeck() ?: return Outcome.Blocked("the active deck number could not be read after navigation")
            if (next == current) {
                return Outcome.Blocked("deck navigation stalled at Deck $current (the arrow did not change the deck)")
            }
            current = next
        }
        return Outcome.Verified
    }
}
