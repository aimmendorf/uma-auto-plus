package com.steve1316.uma_android_automation.types

import android.graphics.Bitmap
import android.util.Log
import com.steve1316.automation_library.utils.BotService
import com.steve1316.automation_library.utils.MessageLog
import com.steve1316.uma_android_automation.MainActivity
import com.steve1316.uma_android_automation.StartModule
import com.steve1316.uma_android_automation.bot.BuyTapLook
import com.steve1316.uma_android_automation.bot.BuyTapResult
import com.steve1316.uma_android_automation.bot.Campaign
import com.steve1316.uma_android_automation.bot.DialogHandlerResult
import com.steve1316.uma_android_automation.bot.Game
import com.steve1316.uma_android_automation.bot.OwnUiForeground
import com.steve1316.uma_android_automation.bot.nextTierAlsoCharged
import com.steve1316.uma_android_automation.bot.parseSkillListPointsText
import com.steve1316.uma_android_automation.bot.sanitizeOcrExcerpt
import com.steve1316.uma_android_automation.bot.skillNameAliasesFor
import com.steve1316.uma_android_automation.bot.tapUntilBought
import com.steve1316.uma_android_automation.components.*
import com.steve1316.uma_android_automation.types.BoundingBox
import com.steve1316.uma_android_automation.types.RunningStyle
import com.steve1316.uma_android_automation.types.SkillData
import com.steve1316.uma_android_automation.types.SkillListEntry
import com.steve1316.uma_android_automation.types.TrackDistance
import com.steve1316.uma_android_automation.types.TrackSurface
import com.steve1316.uma_android_automation.utils.CAREER_END_SCAN_BUDGET_MS
import com.steve1316.uma_android_automation.utils.CanonicalScreen
import com.steve1316.uma_android_automation.utils.MAX_PROCESS_TIME_DEFAULT_MS
import com.steve1316.uma_android_automation.utils.ScanTermination
import com.steve1316.uma_android_automation.utils.ScrollList
import com.steve1316.uma_android_automation.utils.ScrollListEntry
import com.steve1316.uma_android_automation.utils.SparkPixelSampler
import com.steve1316.uma_android_automation.utils.blue
import com.steve1316.uma_android_automation.utils.detailsCellText
import com.steve1316.uma_android_automation.utils.green
import com.steve1316.uma_android_automation.utils.red
import com.steve1316.uma_android_automation.utils.swipeCanonical
import org.opencv.core.Point
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

/** A callback that fires whenever we detect an entry in the skill list. */
fun interface OnEntryDetectedCallback {
    /**
     * Executes when an entry is detected in the skill list.
     *
     * @param skillList A reference to the [SkillList] instance which fired this callback.
     * @param entry The [SkillListEntry] instance which was detected.
     * @param skillUpButtonLocation The screen location of the [ButtonSkillUp] for this entry.
     *
     * @return Early exit flag. A value of True is used to exit from the entry detection
     * loop early.
     */
    fun onEntryDetected(skillList: SkillList, entry: SkillListEntry, skillUpButtonLocation: Point): Boolean
}

/**
 * Strips a trailing rank glyph that OCR misread as a letter ("O"/"x") or left as stray noise,
 * returning the base name. Glyphs are stored in the database as " <glyph>" with a leading space,
 * so the base must have the misread char removed.
 *
 * @param name The raw skill name that may carry a trailing misread glyph.
 * @return The base skill name with the trailing glyph noise removed.
 */
fun stripTrailingGlyphNoise(name: String): String {
    var s: String = name.trimEnd()
    // Glued misread glyph, e.g. "SomethingO".
    if (s.length >= 2 && (s.endsWith("O") || s.endsWith("x")) && s[s.length - 2] != ' ') {
        s = s.dropLast(1)
    }
    // Standalone trailing letter/digit preceded by a space, e.g. "Something O".
    if (s.isNotEmpty() && s.last().isLetterOrDigit() && (s.length == 1 || s[s.length - 2] == ' ')) {
        s = s.dropLast(1).trimEnd()
    }
    return s
}

/** Number of skill rows visible at once on the Umamusume Details "Skills" tab before it scrolls. */
private const val VISIBLE_SKILL_ROWS = 5

/** Maximum number of scroll passes when reading the Skills tab (bounds trainees with many skills). */
private const val MAX_SKILL_SCROLLS = 10

/** How far the evolve ribbon search band reaches above and below a row card's top edge. The ribbon starts ~12 px above the card. */
private const val EVOLVE_RIBBON_REACH_Y = 40

/** How far the evolve ribbon search band reaches left of the card's left edge, and its right edge past it. */
private const val EVOLVE_RIBBON_LEFT_X = 48
private const val EVOLVE_RIBBON_RIGHT_X = 340

/**
 * Returns the frame region to search for a Skills list row's evolve ribbon. The ribbon overlaps
 * the card's top edge, so it falls outside the row's own crop.
 */
internal fun evolveRibbonBand(entryBbox: BoundingBox, frameWidth: Int, frameHeight: Int): BoundingBox {
    val left = (entryBbox.x - EVOLVE_RIBBON_LEFT_X).coerceAtLeast(0)
    val right = (entryBbox.x + EVOLVE_RIBBON_RIGHT_X).coerceAtMost(frameWidth)
    val top = (entryBbox.y - EVOLVE_RIBBON_REACH_Y).coerceAtLeast(0)
    val bottom = (entryBbox.y + EVOLVE_RIBBON_REACH_Y).coerceAtMost(frameHeight)
    return BoundingBox(x = left, y = top, w = right - left, h = bottom - top)
}

/**
 * The result of reading the Umamusume Details "Skills" tab.
 *
 * @property skillNames Canonical names of the owned skills, without the trainee's own unique.
 * @property uniqueLevel The unique skill's level read from the first cell, or 0 when unread.
 */
data class DetailsSkillsResult(val skillNames: List<String>, val uniqueLevel: Int, val uniqueName: String? = null)

/** The unique scores through its level bonus, and its name matches its inherited version's row, so counting it as owned too scores it twice. */
internal fun ownedSkillsWithoutUnique(names: Collection<String>, uniqueName: String?): List<String> = names.filter { it != uniqueName }

/** Identity of an unreadable unnamed row in a skill scan: its list position plus immediate decoded neighbours. */
internal data class UnnamedRowSignature(
    val listPosition: Int,
    val leftAnchor: String?,
    val rightAnchor: String?,
) {
    fun formatSummary(): String = "pos=$listPosition(left=${leftAnchor ?: "top"},right=${rightAnchor ?: "bottom"})"
}

/**
 * Career-scoped memory of unnamed row failures across completed planning scans so a single
 * unreadable row that fails unnamed at the same list position with the same neighbours in every
 * complete scan (while every other row decodes) does not stall career finalization, and each
 * ignored or waived row is logged once.
 */
internal class SkillScanUnnamedHistory {
    private var consistentUnnamedRows: Set<UnnamedRowSignature>? = null
    private val loggedPersistentRows: MutableSet<UnnamedRowSignature> = mutableSetOf()
    private val loggedObtainedPositions: MutableSet<Int> = mutableSetOf()

    /** Unnamed rows that failed at the same position and neighbours in every prior complete scan of this career. */
    val priorConsistentUnnamedRows: Set<UnnamedRowSignature>
        get() = consistentUnnamedRows ?: emptySet()

    fun recordCompleteScan(decodedCount: Int, unnamedRows: Set<UnnamedRowSignature>) {
        if (decodedCount <= 0) return
        val current = consistentUnnamedRows
        consistentUnnamedRows = if (current == null) unnamedRows.toSet() else current.intersect(unnamedRows)
    }

    fun shouldLogPersistentRow(row: UnnamedRowSignature): Boolean = loggedPersistentRows.add(row)

    fun shouldLogObtainedPosition(position: Int): Boolean = loggedObtainedPositions.add(position)
}

/**
 * Tracks rows offered during one [SkillList.parseSkillListEntries] scroll pass so completeness
 * requires both reaching the end of the list and decoding every buyable offered row.
 *
 * Rows that show only the Obtained pill cannot be acted on and are ignored. A named or unnamed
 * failure on one frame clears if a later frame decodes the row (via overlap retry or adjacent
 * decoded anchors when the row was not simply missed between them). When every other row decodes
 * in a [ScanTermination.COMPLETE] scan, at most one unnamed failure matching the exact position
 * and neighbours from every prior complete scan may be waived.
 */
internal class SkillScanRowTracker {
    private class UnnamedFailure(
        var listPosition: Int,
        val rawKey: String?,
        var leftAnchor: String? = null,
        var rightAnchor: String? = null,
        var resolved: Boolean = false,
        var seenBuyable: Boolean = false,
    ) {
        fun signature(): UnnamedRowSignature = UnnamedRowSignature(listPosition, leftAnchor, rightAnchor)
    }

    private sealed interface FrameSlot {
        val rawKey: String?
        val isOverlapSlot: Boolean
        val isOverlapRetry: Boolean
        val assignedPosition: Int?
        val consumedAtRecord: Boolean

        data class Decoded(
            val name: String,
            override val rawKey: String? = null,
            override val isOverlapSlot: Boolean = false,
            override val isOverlapRetry: Boolean = false,
            override val assignedPosition: Int? = null,
            override val consumedAtRecord: Boolean = false,
        ) : FrameSlot

        data class Obtained(
            val name: String?,
            override val rawKey: String? = null,
            override val isOverlapSlot: Boolean = false,
            override val isOverlapRetry: Boolean = false,
            override val assignedPosition: Int? = null,
            override val consumedAtRecord: Boolean = true,
            val canResolveOwnOverlap: Boolean = false,
        ) : FrameSlot

        data class NamedFailed(
            val name: String,
            override val rawKey: String? = null,
            override val isOverlapSlot: Boolean = false,
            override val isOverlapRetry: Boolean = false,
            override val assignedPosition: Int? = null,
            override val consumedAtRecord: Boolean = false,
        ) : FrameSlot

        data class UnnamedFailed(
            val entry: UnnamedFailure,
            override val isOverlapRetry: Boolean = false,
        ) : FrameSlot {
            override val rawKey: String?
                get() = entry.rawKey
            override val isOverlapSlot: Boolean
                get() = isOverlapRetry
            override val assignedPosition: Int
                get() = entry.listPosition
            override val consumedAtRecord: Boolean
                get() = false
        }
    }

    private val decodedNames: MutableSet<String> = mutableSetOf()
    private val decodedKeys: MutableSet<String> = mutableSetOf()
    private val rawKeyToDecodedName: MutableMap<String, String> = mutableMapOf()
    private val canonicalToDecodedName: MutableMap<String, String> = mutableMapOf()
    private val failedNames: MutableSet<String> = mutableSetOf()
    private val failedNamedRawKeys: MutableSet<String> = mutableSetOf()
    private val buyableFailedNames: MutableSet<String> = mutableSetOf()
    private val buyableFailedRawKeys: MutableSet<String> = mutableSetOf()
    private val consumedResolverNames: MutableSet<String> = mutableSetOf()
    private val unnamedFailures: MutableList<UnnamedFailure> = mutableListOf()
    private val currentFrameSlots: MutableList<FrameSlot> = mutableListOf()
    private var previousFrameSlots: List<FrameSlot> = emptyList()
    private val obtainedIgnoredListPositions: MutableSet<Int> = linkedSetOf()
    private var nextListPosition: Int = 0

    val decodedCount: Int
        get() = decodedNames.size

    val ignoredObtainedPositions: Set<Int>
        get() = obtainedIgnoredListPositions.toSet()

    val unresolvedNamedTitles: Set<String>
        get() = failedNames.filterTo(linkedSetOf()) { it !in decodedKeys }

    val unresolvedUnnamedRows: Set<UnnamedRowSignature>
        get() = unnamedFailures.filter { !it.resolved }.mapTo(linkedSetOf()) { it.signature() }

    val unresolvedUnnamedPositions: Set<Int>
        get() = unnamedFailures.filter { !it.resolved }.mapTo(linkedSetOf()) { it.listPosition }

    fun shouldRetryOverlap(rawKey: String?, canonicalName: String? = null): Boolean {
        val hasUnresolvedUnnamed = rawKey != null && unnamedFailures.any { !it.resolved && it.rawKey == rawKey }
        if (hasUnresolvedUnnamed) return true
        if (canonicalName != null && canonicalName in decodedKeys) return false
        if (rawKey != null && rawKey in decodedKeys) return false
        return (rawKey != null && rawKey in failedNamedRawKeys) || (canonicalName != null && canonicalName in failedNames)
    }

    fun recordOverlapAnchor(canonicalName: String?, rawKey: String? = null) {
        val resolvedName =
            (rawKey?.let { rawKeyToDecodedName[it] })
                ?: (canonicalName?.let { canonicalToDecodedName[it] })
                ?: canonicalName
        currentFrameSlots.add(
            if (resolvedName != null) {
                FrameSlot.Decoded(resolvedName, rawKey, isOverlapSlot = true, consumedAtRecord = true)
            } else {
                FrameSlot.Obtained(null, rawKey, isOverlapSlot = true, consumedAtRecord = true)
            },
        )
    }

    fun record(
        cachedTitle: String?,
        decodedName: String?,
        isObtained: Boolean = false,
        rawKey: String? = null,
        isOverlapRetry: Boolean = false,
        hasSkillUp: Boolean = false,
    ) {
        if (decodedName != null) {
            val alreadySeen = decodedName in decodedNames
            val resolvedNamedFailure =
                decodedName in failedNames ||
                    (cachedTitle != null && cachedTitle in failedNames) ||
                    (rawKey != null && rawKey in failedNamedRawKeys)
            val alreadyCounted = alreadySeen || resolvedNamedFailure
            decodedNames.add(decodedName)
            decodedKeys.add(decodedName)
            canonicalToDecodedName[decodedName] = decodedName
            if (cachedTitle != null) {
                decodedKeys.add(cachedTitle)
                canonicalToDecodedName[cachedTitle] = decodedName
            }
            if (rawKey != null) {
                decodedKeys.add(rawKey)
                rawKeyToDecodedName[rawKey] = decodedName
            }
            failedNames.remove(decodedName)
            buyableFailedNames.remove(decodedName)
            if (cachedTitle != null) {
                failedNames.remove(cachedTitle)
                buyableFailedNames.remove(cachedTitle)
            }
            if (rawKey != null) {
                failedNamedRawKeys.remove(rawKey)
                buyableFailedRawKeys.remove(rawKey)
            }
            if (resolvedNamedFailure) {
                consumedResolverNames.add(decodedName)
                if (cachedTitle != null) consumedResolverNames.add(cachedTitle)
            }
            val assignedPosition = if (!isOverlapRetry && !alreadyCounted) nextListPosition++ else null
            currentFrameSlots.add(
                FrameSlot.Decoded(
                    decodedName,
                    rawKey,
                    isOverlapRetry,
                    isOverlapRetry,
                    assignedPosition,
                    consumedAtRecord = resolvedNamedFailure,
                ),
            )
        } else if (isObtained) {
            val blockedByBuyableFailure =
                (cachedTitle != null && cachedTitle in buyableFailedNames) ||
                    (rawKey != null && rawKey in buyableFailedRawKeys)
            val resolvedNamedFailure =
                !blockedByBuyableFailure &&
                    ((cachedTitle != null && cachedTitle in failedNames) ||
                        (rawKey != null && rawKey in failedNamedRawKeys))
            val alreadyCounted =
                blockedByBuyableFailure ||
                    resolvedNamedFailure ||
                    (cachedTitle != null && cachedTitle in decodedKeys) ||
                    (rawKey != null && rawKey in decodedKeys)
            val canResolveOwnOverlap =
                !blockedByBuyableFailure &&
                    isOverlapRetry &&
                    !alreadyCounted &&
                    (cachedTitle == null || cachedTitle !in consumedResolverNames)
            val pos = nextListPosition
            if (cachedTitle != null) {
                consumedResolverNames.add(cachedTitle)
                if (!blockedByBuyableFailure) {
                    decodedKeys.add(cachedTitle)
                    failedNames.remove(cachedTitle)
                }
            }
            if (rawKey != null && !blockedByBuyableFailure) {
                decodedKeys.add(rawKey)
                failedNamedRawKeys.remove(rawKey)
            }
            val assignedPosition =
                if (!alreadyCounted && !isOverlapRetry) {
                    obtainedIgnoredListPositions.add(pos)
                    nextListPosition++
                } else {
                    null
                }
            currentFrameSlots.add(
                FrameSlot.Obtained(
                    cachedTitle,
                    rawKey,
                    isOverlapRetry,
                    isOverlapRetry,
                    assignedPosition,
                    consumedAtRecord = true,
                    canResolveOwnOverlap = canResolveOwnOverlap,
                ),
            )
        } else if (cachedTitle != null) {
            if (cachedTitle in decodedKeys) {
                currentFrameSlots.add(
                    FrameSlot.Decoded(
                        canonicalToDecodedName[cachedTitle] ?: cachedTitle,
                        rawKey,
                        isOverlapRetry,
                        isOverlapRetry,
                        null,
                        consumedAtRecord = true,
                    ),
                )
                return
            }
            val alreadyFailed = cachedTitle in failedNames || (rawKey != null && rawKey in failedNamedRawKeys)
            failedNames.add(cachedTitle)
            if (rawKey != null) failedNamedRawKeys.add(rawKey)
            if (hasSkillUp) {
                buyableFailedNames.add(cachedTitle)
                if (rawKey != null) buyableFailedRawKeys.add(rawKey)
            }
            val assignedPosition = if (!isOverlapRetry && !alreadyFailed) nextListPosition++ else null
            currentFrameSlots.add(FrameSlot.NamedFailed(cachedTitle, rawKey, isOverlapRetry, isOverlapRetry, assignedPosition))
        } else {
            val failure = UnnamedFailure(listPosition = nextListPosition++, rawKey = rawKey, seenBuyable = hasSkillUp)
            unnamedFailures.add(failure)
            currentFrameSlots.add(FrameSlot.UnnamedFailed(failure, isOverlapRetry))
        }
    }

    private fun priorOverlapUnnamedAt(frameIndex: Int, overlapCount: Int): UnnamedFailure? {
        if (frameIndex >= overlapCount || overlapCount > previousFrameSlots.size) return null
        val priorIndex = previousFrameSlots.size - overlapCount + frameIndex
        return (previousFrameSlots.getOrNull(priorIndex) as? FrameSlot.UnnamedFailed)?.entry
    }

    private fun normalizeKeyForTitleMatch(text: String): String {
        var s = stripTrailingGlyphNoise(text).trim()
        for (glyph in TIER_GLYPHS) {
            s = s.removeSuffix(glyph)
        }
        return s.removeSuffix(" ☆").trim().lowercase()
    }

    private fun rawKeyMatchesSingleTitle(trimmedKey: String, trimmedTitle: String): Boolean {
        if (trimmedKey.isEmpty() || trimmedTitle.isEmpty()) return false
        if (!trimmedKey.any { it.isLetterOrDigit() }) return false
        if (trimmedKey.equals(trimmedTitle, ignoreCase = true)) return true
        val cleanKey = normalizeKeyForTitleMatch(trimmedKey)
        val cleanTitle = normalizeKeyForTitleMatch(trimmedTitle)
        if (cleanKey.isEmpty() || cleanTitle.isEmpty()) return false
        return cleanKey == cleanTitle || (cleanKey.length >= 4 && cleanTitle.startsWith(cleanKey))
    }

    private fun rawKeyMatchesTitle(rawKey: String, title: String): Boolean {
        val trimmedKey = rawKey.trim()
        val trimmedTitle = title.trim()
        if (rawKeyMatchesSingleTitle(trimmedKey, trimmedTitle)) return true
        return skillNameAliasesFor(trimmedTitle).any { alias -> rawKeyMatchesSingleTitle(trimmedKey, alias.trim()) }
    }

    private fun isSlotConsumed(index: Int, slot: FrameSlot, consumedFrameIndices: Set<Int>): Boolean {
        if (slot.consumedAtRecord || index in consumedFrameIndices) return true
        val name =
            when (slot) {
                is FrameSlot.Decoded -> slot.name
                is FrameSlot.Obtained -> slot.name
                is FrameSlot.NamedFailed -> slot.name
                else -> null
            }
        return name != null && name in consumedResolverNames
    }

    private fun markSlotConsumed(index: Int, slot: FrameSlot, consumedFrameIndices: MutableSet<Int>) {
        consumedFrameIndices.add(index)
        when (slot) {
            is FrameSlot.Decoded -> consumedResolverNames.add(slot.name)
            is FrameSlot.Obtained -> slot.name?.let { consumedResolverNames.add(it) }
            is FrameSlot.NamedFailed -> consumedResolverNames.add(slot.name)
            is FrameSlot.UnnamedFailed -> Unit
        }
    }

    fun endFrame() {
        if (currentFrameSlots.isEmpty()) return

        val overlapCount = currentFrameSlots.indexOfFirst { !it.isOverlapSlot }.let { if (it < 0) currentFrameSlots.size else it }
        val frameUnnamed = mutableListOf<UnnamedFailure>()
        for (i in currentFrameSlots.indices) {
            val slot = currentFrameSlots[i]
            if (slot is FrameSlot.UnnamedFailed) {
                val entry = slot.entry
                val left = currentFrameSlots.getOrNull(i - 1)
                val right = currentFrameSlots.getOrNull(i + 1)
                if (entry.leftAnchor == null && left is FrameSlot.Decoded) entry.leftAnchor = left.name
                if (entry.rightAnchor == null && right is FrameSlot.Decoded) entry.rightAnchor = right.name
                frameUnnamed.add(entry)
            }
        }

        val frameUnnamedSet = frameUnnamed.toSet()
        val initialFramePositions = frameUnnamed.associateWith { it.listPosition }
        val consumedResolverIndices = mutableSetOf<Int>()

        // Clear a single prior unnamed failure when an overlap retry proves it is the same physical row
        // (matching raw key, non-contradicting anchors, plus shared anchor, multi-slot anchorless overlap, or matching title)
        // or when raw key AND both frame anchors match.
        for (i in currentFrameSlots.indices) {
            val slot = currentFrameSlots[i]
            val slotRawKey = slot.rawKey ?: continue
            if (slot is FrameSlot.UnnamedFailed) continue
            val slotConsumed = isSlotConsumed(i, slot, consumedResolverIndices)
            val allowOwnOverlapOnly =
                slotConsumed &&
                    slot is FrameSlot.Obtained &&
                    slot.canResolveOwnOverlap &&
                    i !in consumedResolverIndices
            if (slotConsumed && !allowOwnOverlapOnly) continue
            val leftName = (currentFrameSlots.getOrNull(i - 1) as? FrameSlot.Decoded)?.name
            val rightName = (currentFrameSlots.getOrNull(i + 1) as? FrameSlot.Decoded)?.name
            val hasAnchor = leftName != null || rightName != null
            val priorOverlap = if (slot.isOverlapRetry) priorOverlapUnnamedAt(i, overlapCount) else null
            val slotTitle =
                when (slot) {
                    is FrameSlot.Decoded -> slot.name
                    is FrameSlot.NamedFailed -> slot.name
                    is FrameSlot.Obtained -> slot.name
                    else -> null
                }
            val matchedOverlap =
                priorOverlap?.takeIf { prior ->
                    val anchorsCompatible =
                        (prior.leftAnchor == null || leftName == null || prior.leftAnchor == leftName) &&
                            (prior.rightAnchor == null || rightName == null || prior.rightAnchor == rightName)
                    val sharedAnchor =
                        (prior.leftAnchor != null && prior.leftAnchor == leftName) ||
                            (prior.rightAnchor != null && prior.rightAnchor == rightName)
                    val anchorlessSingletonPrior =
                        prior.leftAnchor == null &&
                            prior.rightAnchor == null &&
                            previousFrameSlots.size == 1
                    val bothAnchorlessInSameSlot =
                        prior.leftAnchor == null &&
                            prior.rightAnchor == null &&
                            leftName == null &&
                            rightName == null &&
                            (overlapCount >= 2 || (previousFrameSlots.size == 1 && currentFrameSlots.size == 1))
                    val titleMatchesRawKey = slotTitle != null && rawKeyMatchesTitle(slotRawKey, slotTitle)
                    !prior.resolved &&
                        prior !in frameUnnamedSet &&
                        !(allowOwnOverlapOnly && (anchorlessSingletonPrior || prior.seenBuyable)) &&
                        prior.rawKey == slotRawKey &&
                        anchorsCompatible &&
                        (sharedAnchor || bothAnchorlessInSameSlot || titleMatchesRawKey)
                }
            val matchedPrior =
                if (allowOwnOverlapOnly) {
                    matchedOverlap
                } else {
                    matchedOverlap
                        ?: if (hasAnchor) {
                            unnamedFailures.firstOrNull { prior ->
                                !prior.resolved &&
                                    prior !in frameUnnamedSet &&
                                    prior.rawKey == slotRawKey &&
                                    prior.leftAnchor == leftName &&
                                    prior.rightAnchor == rightName
                            }
                        } else {
                            null
                        }
                }
            if (matchedPrior != null) {
                markSlotConsumed(i, slot, consumedResolverIndices)
                matchedPrior.resolved = true
                slot.assignedPosition?.let { decrementPositionsAfter(it, frameUnnamedSet, initialFramePositions) }
            }
        }

        // Merge a repeated unnamed failure from a dropped swipe or overlap retry only when both anchors match
        // or the overlap slot has shared-anchor (or multi-slot anchorless) position evidence.
        for (i in currentFrameSlots.indices) {
            val slot = currentFrameSlots[i]
            if (slot !is FrameSlot.UnnamedFailed) continue
            val candidate = slot.entry
            if (candidate.resolved) continue
            val hasAnchor = candidate.leftAnchor != null || candidate.rightAnchor != null
            val priorOverlap = if (slot.isOverlapRetry) priorOverlapUnnamedAt(i, overlapCount) else null
            val matchedOverlap =
                priorOverlap?.takeIf { prior ->
                    val anchorsCompatible =
                        (prior.leftAnchor == null || candidate.leftAnchor == null || prior.leftAnchor == candidate.leftAnchor) &&
                            (prior.rightAnchor == null || candidate.rightAnchor == null || prior.rightAnchor == candidate.rightAnchor)
                    val sharedAnchor =
                        (prior.leftAnchor != null && prior.leftAnchor == candidate.leftAnchor) ||
                            (prior.rightAnchor != null && prior.rightAnchor == candidate.rightAnchor)
                    val bothAnchorlessInSameSlot =
                        prior.leftAnchor == null &&
                            prior.rightAnchor == null &&
                            candidate.leftAnchor == null &&
                            candidate.rightAnchor == null &&
                            (overlapCount >= 2 || (previousFrameSlots.size == 1 && currentFrameSlots.size == 1))
                    prior !== candidate &&
                        !prior.resolved &&
                        prior !in frameUnnamedSet &&
                        candidate.rawKey != null &&
                        prior.rawKey == candidate.rawKey &&
                        anchorsCompatible &&
                        (sharedAnchor || bothAnchorlessInSameSlot)
                }
            val duplicate =
                matchedOverlap
                    ?: if (hasAnchor) {
                        unnamedFailures.firstOrNull { prior ->
                            prior !== candidate &&
                                !prior.resolved &&
                                prior !in frameUnnamedSet &&
                                prior.leftAnchor == candidate.leftAnchor &&
                                prior.rightAnchor == candidate.rightAnchor &&
                                (candidate.rawKey == null || prior.rawKey == null || prior.rawKey == candidate.rawKey)
                        }
                    } else {
                        null
                    }
            if (duplicate != null) {
                if (candidate.leftAnchor != null) duplicate.leftAnchor = candidate.leftAnchor
                if (candidate.rightAnchor != null) duplicate.rightAnchor = candidate.rightAnchor
                if (candidate.seenBuyable) duplicate.seenBuyable = true
                candidate.resolved = true
                currentFrameSlots[i] = FrameSlot.UnnamedFailed(duplicate, slot.isOverlapRetry)
                decrementPositionsAfter(initialFramePositions.getValue(candidate), frameUnnamedSet, initialFramePositions)
            }
        }

        // Resolve prior-frame unnamed failures whose neighboring decoded anchor now sits next to a readable row,
        // without resolving when the opposite anchor immediately borders it (meaning row detection skipped the row).
        // Each readable slot may resolve at most one unnamed failure, preferring an exact raw-key match first.
        for (requireMatchingRawKey in listOf(true, false)) {
            for (prior in unnamedFailures) {
                if (prior.resolved || prior in frameUnnamedSet) continue
                if (requireMatchingRawKey && prior.rawKey == null) continue
                val resolvedByLeft: Pair<Int, FrameSlot>? =
                    prior.leftAnchor?.let { anchor ->
                        currentFrameSlots.indices.firstNotNullOfOrNull { i ->
                            val nextIndex = i + 1
                            val slot = currentFrameSlots[i]
                            val nextSlot = currentFrameSlots.getOrNull(nextIndex) ?: return@firstNotNullOfOrNull null
                            if (isSlotConsumed(nextIndex, nextSlot, consumedResolverIndices)) return@firstNotNullOfOrNull null
                            val nextName =
                                when (nextSlot) {
                                    is FrameSlot.Decoded -> nextSlot.name
                                    is FrameSlot.Obtained -> nextSlot.name
                                    else -> null
                                }
                            val rawKeyOk = !requireMatchingRawKey || nextSlot.rawKey == prior.rawKey
                            val validReplacement =
                                slot is FrameSlot.Decoded &&
                                    slot.name == anchor &&
                                    (nextSlot is FrameSlot.Decoded || nextSlot is FrameSlot.Obtained) &&
                                    rawKeyOk &&
                                    !(prior.rightAnchor != null && nextName == prior.rightAnchor)
                            if (validReplacement) nextIndex to nextSlot else null
                        }
                    }
                val resolvedByRight: Pair<Int, FrameSlot>? =
                    prior.rightAnchor?.let { anchor ->
                        currentFrameSlots.indices.firstNotNullOfOrNull { i ->
                            val prevIndex = i - 1
                            val slot = currentFrameSlots[i]
                            val prevSlot = currentFrameSlots.getOrNull(prevIndex) ?: return@firstNotNullOfOrNull null
                            if (isSlotConsumed(prevIndex, prevSlot, consumedResolverIndices)) return@firstNotNullOfOrNull null
                            val prevName =
                                when (prevSlot) {
                                    is FrameSlot.Decoded -> prevSlot.name
                                    is FrameSlot.Obtained -> prevSlot.name
                                    else -> null
                                }
                            val rawKeyOk = !requireMatchingRawKey || prevSlot.rawKey == prior.rawKey
                            val validReplacement =
                                slot is FrameSlot.Decoded &&
                                    slot.name == anchor &&
                                    (prevSlot is FrameSlot.Decoded || prevSlot is FrameSlot.Obtained) &&
                                    rawKeyOk &&
                                    !(prior.leftAnchor != null && prevName == prior.leftAnchor)
                            if (validReplacement) prevIndex to prevSlot else null
                        }
                    }
                val resolved = resolvedByLeft ?: resolvedByRight
                if (resolved != null) {
                    val (resolvedIdx, resolvedSlot) = resolved
                    markSlotConsumed(resolvedIdx, resolvedSlot, consumedResolverIndices)
                    prior.resolved = true
                    resolvedSlot.assignedPosition?.let { decrementPositionsAfter(it, frameUnnamedSet, initialFramePositions) }
                }
            }
        }

        previousFrameSlots = currentFrameSlots.toList()
        currentFrameSlots.clear()
    }

    private fun decrementPositionsAfter(
        removedInitialPos: Int,
        frameUnnamedSet: Set<UnnamedFailure>,
        initialFramePositions: Map<UnnamedFailure, Int>,
    ) {
        if (nextListPosition > 0) nextListPosition--
        for (entry in frameUnnamedSet) {
            val initialPos = initialFramePositions[entry] ?: entry.listPosition
            if (!entry.resolved && initialPos > removedInitialPos) {
                entry.listPosition--
            }
        }
    }

    /** Single unresolved unnamed row in a complete scan where every other row decoded cleanly, or null. */
    fun waiverCandidateUnnamedRow(termination: ScanTermination): UnnamedRowSignature? {
        if (!termination.isComplete() || decodedCount <= 0 || unresolvedNamedTitles.isNotEmpty()) return null
        val currentUnnamed = unresolvedUnnamedRows
        return if (currentUnnamed.size == 1) currentUnnamed.single() else null
    }

    fun persistentWaivedUnnamedRow(
        termination: ScanTermination,
        priorConsistentUnnamedRows: Set<UnnamedRowSignature>,
    ): UnnamedRowSignature? {
        if (priorConsistentUnnamedRows.isEmpty()) return null
        return waiverCandidateUnnamedRow(termination)?.takeIf { it in priorConsistentUnnamedRows }
    }

    fun effectiveUnresolvedCount(
        termination: ScanTermination,
        priorConsistentUnnamedRows: Set<UnnamedRowSignature> = emptySet(),
    ): Int {
        val waived = persistentWaivedUnnamedRow(termination, priorConsistentUnnamedRows)
        return unresolvedNamedTitles.size + unresolvedUnnamedRows.size - if (waived != null) 1 else 0
    }

    val unresolvedCount: Int
        get() = unresolvedNamedTitles.size + unresolvedUnnamedRows.size
}

/** True only when the scroll reached the end of the list and every buyable offered row decoded cleanly. */
internal fun isSkillScanComplete(termination: ScanTermination, skippedRowCount: Int): Boolean =
    termination.isComplete() && skippedRowCount == 0

/** Trust the Obtained pill only when no Skill Up button was found on that row. */
internal fun isObtainedOnlySkillRow(hasSkillUp: Boolean, hasObtainedPill: Boolean): Boolean =
    hasObtainedPill && !hasSkillUp

/** Formats the per-complete-planning-scan `[SKILLS]` log line for a single unnamed waiver candidate. */
internal fun formatWaiverCandidateLog(candidate: UnnamedRowSignature, waived: Boolean): String {
    val leftDesc = candidate.leftAnchor ?: "top"
    val rightDesc = candidate.rightAnchor ?: "bottom"
    return "[SKILLS] Skill scan waiver candidate: pos=${candidate.listPosition} (neighbours: left=$leftDesc, right=$rightDesc, waived=$waived)."
}

internal const val SKILL_LIST_LOAD_MAX_ATTEMPTS = 5
internal const val SKILL_LIST_LOAD_RETRY_DELAY_S = 0.5
internal const val CANCEL_AND_EXIT_MAX_ATTEMPTS = 4

/** Retries [create] up to [maxAttempts] times with [waitBetween] between misses while the skill list finishes animating in. */
internal fun <T : Any> awaitSkillListReady(
    maxAttempts: Int = SKILL_LIST_LOAD_MAX_ATTEMPTS,
    create: () -> T?,
    waitBetween: () -> Unit,
): T? {
    val attempts = maxAttempts.coerceAtLeast(1)
    for (attempt in 1..attempts) {
        create()?.let { return it }
        if (attempt < attempts) waitBetween()
    }
    return null
}

/**
 * Resets selections, taps Back, drains dialogs, and verifies the skill list screen actually left
 * (with a settle re-check so a transition frame cannot masquerade as an exit), retrying up to
 * [maxAttempts] times.
 */
internal fun cancelAndExitSkillList(
    maxAttempts: Int = CANCEL_AND_EXIT_MAX_ATTEMPTS,
    clickReset: () -> Boolean,
    clickBack: () -> Boolean,
    drainDialogs: () -> Unit,
    waitAfterReset: () -> Unit,
    waitAfterBack: () -> Unit,
    waitSettle: () -> Unit,
    isStillOnSkillList: () -> Boolean,
    onRetry: (Int) -> Unit = {},
    isStopped: () -> Boolean = { false },
): Boolean {
    val attempts = maxAttempts.coerceAtLeast(1)
    for (attempt in 1..attempts) {
        if (isStopped()) return false
        if (clickReset()) {
            if (isStopped()) return false
            waitAfterReset()
        }
        if (isStopped()) return false
        val backClicked = clickBack()
        if (isStopped()) return false
        if (!backClicked) {
            if (attempt < attempts) onRetry(attempt)
            continue
        }
        waitAfterBack()
        if (isStopped()) return false
        drainDialogs()
        if (isStopped()) return false
        waitSettle()
        if (!isStillOnSkillList()) {
            waitSettle()
            if (!isStillOnSkillList()) return true
        }
        if (attempt < attempts) onRetry(attempt)
    }
    return false
}

private val TIER_GLYPHS = listOf(" ×", " ○", " ◎")

/** The read is a strict prefix of a matched name 5+ characters longer: the cell's wrapped second line was clipped. */
internal fun isTruncatedDetailsRead(
    base: String,
    matchedBase: String,
): Boolean = base.length + 5 <= matchedBase.length && matchedBase.startsWith(base, ignoreCase = true)

private fun skillFamily(name: String): String = TIER_GLYPHS.fold(name) { n, g -> n.removeSuffix(g) }

// A glyph-free name ranks with ○.
private fun skillTier(name: String): Int = TIER_GLYPHS.indexOfFirst { name.endsWith(it) }.let { if (it < 0) 1 else it }

/** A Details read can miss a skill's glyph, a verified buy cannot: each read skill takes the highest tier the bot bought in its family. */
internal fun withPurchasedTiers(read: List<String>, purchased: Collection<String>): List<String> {
    val bestBought = purchased.groupBy(::skillFamily).mapValues { (_, names) -> names.maxBy(::skillTier) }
    return read.map { name -> bestBought[skillFamily(name)]?.takeIf { skillTier(it) > skillTier(name) } ?: name }
}

/** The game never shows two tiers of one family, so a glyph clipped in one scroll pass must not add a second, lower entry. */
internal fun oneTierPerFamily(names: Collection<String>): List<String> = names.groupBy(::skillFamily).values.map { tiers -> tiers.maxBy(::skillTier) }

/** Score floor for the Details tier glyphs: 0.797 was the lowest true glyph and 0.654 the highest glyph-free cell on the measured frames. */
internal const val DETAILS_GLYPH_MIN_CONFIDENCE = 0.75

private val DETAILS_SKILL_GLYPHS: Map<String, ComponentInterface> =
    mapOf("◎" to IconDetailsSkillDoubleCircle, "○" to IconDetailsSkillCircle, "×" to IconDetailsSkillX)

/** The Learn list draws its title glyph at about 0.95x the templates, where none clears 0.69 (upstream 1cf83139b, measured at 1080x1920). */
internal const val SKILL_LIST_GLYPH_UPSCALE = 1 / 0.95

/** Upstream measured the right glyph at 0.94-0.96, the wrong circle at most 0.71 and a glyph-free title about 0.62 at [SKILL_LIST_GLYPH_UPSCALE]. */
internal const val SKILL_LIST_GLYPH_MIN_CONFIDENCE = 0.85

private val SKILL_LIST_GLYPHS: Map<ComponentInterface, ComponentInterface> =
    listOf(IconSkillTitleDoubleCircle, IconSkillTitleCircle, IconSkillTitleX).associateWith { it }

/** A row cropped from a frame captured before a verified buy still shows its (+), and the game never un-selects a skill mid-session. */
internal fun ownedAfterScan(scanObtained: Boolean, name: String, ownedThisSession: Set<String>): Boolean = scanObtained || name in ownedThisSession

/**
 * Once an in-place ○ is owned its row offers the ◎ upgrade, but the title still reads as ○ and the tap charges the ◎ price. The row
 * is the ◎ when the ○ is already owned or the read price is above any ○ price yet within the ◎ cost.
 */
internal fun inPlaceUpgradeRowName(row: SkillData, upgrade: SkillData?, price: Int, rowObtained: Boolean, owned: Set<String>): String {
    if (rowObtained || upgrade == null || !row.bIsInPlace || !upgrade.bIsInPlace) return row.name
    if (!row.name.endsWith(" ○") || !upgrade.name.endsWith(" ◎")) return row.name
    val priceOnlyFitsUpgrade: Boolean = price > row.cost && price <= upgrade.cost
    return if (row.name in owned || priceOnlyFitsUpgrade) upgrade.name else row.name
}

/** An in-place ◎ row only shows once its ○ is owned, so a ◎ title proves the ○ even when no ○ was ever read. */
internal fun inPlaceRowProvesOwnedPrev(row: SkillData, prev: SkillData?): Boolean =
    prev != null && row.bIsInPlace && prev.bIsInPlace && row.name.endsWith(" ◎") && prev.name.endsWith(" ○") && prev.upgrade == row.id

/**
 * A ○/◎ title whose glyph OCR dropped fuzzy-matches its × twin, which sorts first. A × never shows above its cost while a ○ (at most
 * 40% off) does in every chain but one, so a dearer × read is the ○ row and [inPlaceUpgradeRowName] then decides ○ or ◎.
 */
internal fun negativeTwinRowName(row: SkillData, upgrade: SkillData?, price: Int, rowObtained: Boolean): String =
    if (!rowObtained && row.bIsNegative && upgrade != null && upgrade.id == row.upgrade && !upgrade.bIsNegative && price > row.cost) upgrade.name else row.name

/** The bought skill plus every lower version in its chain, which the game completes with it; a gold below a white is inverted data and stays buyable. */
internal fun namesCoveredByVerifiedBuy(name: String, isGold: (String) -> Boolean, lowerVersionOf: (String) -> String?): Set<String> {
    val names: MutableSet<String> = linkedSetOf()
    var current: String? = name
    while (current != null && names.add(current)) {
        val lower: String? = lowerVersionOf(current)
        current = if (lower != null && isGold(lower) && !isGold(current)) null else lower
    }
    return names
}

/** The row's (+) nearest [computed], or null when its band holds none: a tap on the computed point has never registered a buy. */
internal fun skillUpTapTargetOrSkip(name: String, bandMatches: List<Point>, computed: Point, deadTapSkills: MutableSet<String>, warn: (String) -> Unit): Point? {
    val nearest: Point? = bandMatches.minByOrNull { kotlin.math.abs(it.y - computed.y) }
    if (nearest == null) {
        deadTapSkills.add(name)
        warn("[WARN] buySkill:: \"$name\" has no (+) on the row within ±50px of y=${computed.y.toInt()}; not tapping. Excluded from re-planning this session.")
    }
    return nearest
}

/** Wait before each look at the Skill List after a Skill Up tap. */
private const val BUY_TAP_LOOK_DELAY_S = 0.5

/** One skill a verified buy paid for, and the Skill Points it took. */
data class SkillCharge(val entry: SkillListEntry, val points: Int)

/** The card around a row's (+), for a (+) centre in the same coordinates. */
private fun skillRowBox(skillUp: Point): BoundingBox =
    BoundingBox(
        x = (skillUp.x - (CanonicalScreen.width * 0.86)).toInt(),
        y = (skillUp.y - (CanonicalScreen.height * 0.0583)).toInt(),
        w = (CanonicalScreen.width * 0.91).toInt(),
        h = (CanonicalScreen.height * 0.12).toInt(),
    )

/**
 * True when a row read again still offers the planned tier. The price tells the tiers apart (6 or more points between neighbours; a computed
 * price may be off by one) and the name tells the rows apart. A glyph can go unread, but one above the planned tier always refuses.
 */
internal fun rowOffersPlannedTier(planned: String, plannedPrice: Int, readTitle: String, readSkill: String?, readPrice: Int): Boolean {
    if (readSkill == null || skillFamily(readSkill) != skillFamily(planned)) return false
    if (kotlin.math.abs(readPrice - plannedPrice) > 1) return false
    return TIER_GLYPHS.none { readTitle.endsWith(it) } || skillTier(readTitle) <= skillTier(planned)
}

/**
 * Lossless fast-path for Learn-list title glyph template matching: only run the 3 upscaled OpenCV
 * `○`/`◎`/`×` templates when the base name belongs to a tiered skill family or the raw OCR text
 * is not already an exact match in [exactSkillNames]. Across all shipped skills, exact non-tiered
 * names have zero overlap with tiered bases, so skipping glyph matching on exact non-tiered reads
 * cannot misclassify a tiered skill.
 */
internal fun shouldScanTitleGlyphs(
    rawSkillName: String,
    baseName: String,
    exactSkillNames: Set<String>,
    tieredBaseNames: Set<String>,
): Boolean {
    if (baseName in tieredBaseNames || rawSkillName in tieredBaseNames) return true
    return rawSkillName !in exactSkillNames
}

/** Extracts every base skill name that has at least one `○`, `◎`, or `×` tiered entry in [skillNames]. */
internal fun extractTieredBaseNames(skillNames: Collection<String>): Set<String> {
    val result = HashSet<String>()
    for (name in skillNames) {
        for (glyph in TIER_GLYPHS) {
            if (name.endsWith(glyph)) {
                result.add(name.removeSuffix(glyph))
                break
            }
        }
    }
    return result
}

/**
 * Computes the title OCR crop within a skill card bitmap (`entry.bitmap` or `(+)`-anchored
 * `croppedSkillBox`). Starting at `4.5%` height clears the `"Ready to evolve!"` / `"Evolvable"`
 * ribbon's bottom overhang on anchored cards (6px on 230px) while staying clear of all title
 * ascenders (`>= 13px` on 230px, `>= 25px` on 250px); stopping at `31.5%` excludes the top of
 * description line 1 (`~81px` on 250px).
 */
internal fun skillTitleCropBox(bitmapWidth: Int, bitmapHeight: Int): BoundingBox =
    BoundingBox(
        x = (bitmapWidth * 0.142).toInt(),
        y = (bitmapHeight * 0.045).toInt(),
        w = (bitmapWidth * 0.57).toInt(),
        h = (bitmapHeight * 0.270).toInt(),
    )

private val EVOLVE_RIBBON_ONLY_LINE =
    Regex("(?i)^(?:r[ea]{1,2}dy\\s+to\\s+|to\\s+)?(?:ev[o0][l1i]v\\w*|v[o0][l1i]ve)[!1|]*$")
private val EVOLVE_RIBBON_PARTIAL_PREFIX_LINE = Regex("(?i)^r[ea]{1,2}dy\\s+to$")
private val EVOLVE_RIBBON_INLINE_PREFIX =
    Regex("(?i)^(?:r[ea]{1,2}dy\\s+to\\s+|to\\s+)?(?:ev[o0][l1i]v(?:e[!1|]*|ab[l1i]e)|v[o0][l1i]ve[!1|]*)\\s+")
private val EVOLVE_RIBBON_INLINE_SUFFIX =
    Regex("(?i)\\s+(?:r[ea]{1,2}dy\\s+to\\s+|to\\s+)?(?:ev[o0][l1i]v(?:e[!1|]*|ab[l1i]e)|v[o0][l1i]ve[!1|]*)$")

/**
 * Strips `"Ready to evolve!"` / `"Evolvable"` ribbon text artifacts that leak into title OCR
 * (multi-line or same-line prefix/suffix) without touching any legitimate skill name.
 */
internal fun stripEvolveRibbonNoise(raw: String): String {
    val keptLines =
        raw.split('\n', '\r')
            .map { it.trim() }
            .filter { line ->
                line.isNotEmpty() &&
                    !EVOLVE_RIBBON_ONLY_LINE.matches(line) &&
                    !EVOLVE_RIBBON_PARTIAL_PREFIX_LINE.matches(line)
            }
    var cleaned = keptLines.joinToString(" ").trim()
    while (true) {
        val next = cleaned.replaceFirst(EVOLVE_RIBBON_INLINE_PREFIX, "").trim()
        if (next == cleaned) break
        cleaned = next
    }
    cleaned = cleaned.replaceFirst(EVOLVE_RIBBON_INLINE_SUFFIX, "").trim()
    return cleaned.ifEmpty { raw.trim() }
}

/**
 * Upper bound on the screen SP price a row resolved to [skillData] can legitimately display
 * AFTER [resolveInPlaceUpgradeRow] has already promoted in-place `○ -> ◎` and `× -> ○` rows.
 *
 * A standalone non-gold white/inherited skill with no prerequisites (`downgradeCosts.isEmpty()`)
 * can only be discounted (`<= skillData.cost`), never bundled above its own base cost — catching
 * misreads where a bundled gold skill (e.g., 276-360 SP) fuzzy-matches a 160-180 SP white skill.
 */
internal fun maxPlausibleScreenPriceForRow(
    skillData: SkillData,
    downgradeCosts: List<Int>,
    hasUnreleasedInPlaceUpgrade: Boolean = false,
): Int =
    when {
        skillData.bIsInPlace -> if (hasUnreleasedInPlaceUpgrade) skillData.cost * 2 else skillData.cost
        downgradeCosts.isNotEmpty() -> skillData.cost + downgradeCosts.sum()
        skillData.bIsGold -> skillData.cost * 2
        else -> skillData.cost
    }

/**
 * True when [analyzeSkillListEntry] must discard the raw `entry.bitmap` cached title and re-OCR
 * directly from the `(+)`-anchored `croppedSkillBox`.
 *
 * Triggers when:
 * 1. No cached title resolved (`cachedCanonical == null`).
 * 2. An evolve ribbon (`READY` or `EVOLVABLE`) is present on the row and the raw read did not
 *    exact-match a gold skill (ribbon contour expansion shifts `entry.bitmap` upward and can
 *    corrupt any evolved skill title into an unrelated white skill).
 * 3. The row is unobtained and its parsed screen price exceeds [maxPlausiblePrice] for the
 *    cached skill (mathematically impossible for standalone white skills).
 */
internal fun shouldReocrSkillRowTitle(
    cachedCanonical: String?,
    cachedRawTitle: String?,
    cachedIsGold: Boolean,
    evolveState: SkillEvolveState,
    bIsObtained: Boolean,
    parsedPrice: Int?,
    maxPlausiblePrice: Int?,
): Boolean {
    if (cachedCanonical == null) return true
    if (evolveState != SkillEvolveState.NONE && (!cachedIsGold || cachedRawTitle != cachedCanonical)) return true
    if (!bIsObtained && parsedPrice != null && maxPlausiblePrice != null && parsedPrice > maxPlausiblePrice) return true
    return false
}

/**
 * True when a row during a buy pass should undergo full button + price analysis rather than being
 * skipped as a non-target skill. Uncertain (`null`) OCR always returns `true` so a target is never
 * missed on a noisy title read; any member of a target skill's upgrade/downgrade chain (e.g.
 * `Corner Recovery ○` / `Firm Conditions ○` / `Right-Handed ×`) also returns `true`.
 */
internal fun isRowRelevantToBuyTargets(
    canonicalTitle: String?,
    targetNames: Set<String>,
    chainNamesOf: (String) -> Collection<String>,
): Boolean {
    if (canonicalTitle == null) return true
    if (canonicalTitle in targetNames) return true
    return chainNamesOf(canonicalTitle).any { it in targetNames }
}

/**
 * Handles all interactions with the skill list screen and manages the [Trainee]'s skill data.
 *
 * This class provides functionality to detect available skills, parse their details (name, price),
 * purchase skills, and filter the skill list based on various criteria like running style or track aptitude.
 *
 * @param game Reference to the bot's core [Game] instance.
 * @param campaign Reference to the current training scenario [Campaign] instance.
 */
class SkillList(private val game: Game, private val campaign: Campaign) {
    companion object {
        private val TAG: String = "[${MainActivity.loggerTag}]SkillList"
    }

    /** A mapping of skill names to their corresponding [SkillListEntry] objects. */
    private var entries: Map<String, SkillListEntry> = generateSkillListEntries()

    /** Precomputed base names of skills that have `○`, `◎`, or `×` variants in [entries]. */
    private val tieredSkillBaseNames: Set<String> = extractTieredBaseNames(entries.keys)

    /** Precomputed gold skill names for constrained re-matching when a row carries an evolve ribbon. */
    private val goldSkillNames: Set<String> = entries.values.filter { it.skillData.bIsGold }.mapTo(HashSet()) { it.name }

    /** The current amount of skill points available to spend. */
    var skillPoints: Int = 0
        private set

    /** The current scan frame, kept so a row's evolve ribbon can be read above its card. Null outside a scan. */
    private var frameBitmap: Bitmap? = null

    /** Skills whose Skill Up tap ran [buySkill]'s full retry budget this session without Skill
     * Points ever moving. The game refused the purchase: the row is owned, disabled, or not
     * genuinely on offer (the career-end scan listed four already-owned skills as buyable on
     * 2026-07-26, and every one of them dead-tapped). The planner must not plan these again
     * this session, and the finalization evidence excludes them under an explicit reason
     * instead of counting them as spendable candidates forever. */
    val deadTapSkills: MutableSet<String> = mutableSetOf()

    /** Names that verified buys this session made owned; never plan-simulation flags. */
    private val ownedThisSession: MutableSet<String> = mutableSetOf()

    /** In-place ○ names already logged by [resolveInPlaceUpgradeRow] this session. */
    private val upgradeRowsLogged: MutableSet<String> = mutableSetOf()

    /** Canonical skill name parsed by the latest [analyzeSkillListEntry] call, retained when price OCR fails. */
    private var lastAnalyzedSkillName: String? = null

    private sealed interface ScrollEntryOutcome {
        data class Decoded(val entry: SkillListEntry, val point: Point, val preUpgradeName: String?) : ScrollEntryOutcome
        data class IgnoredObtained(val canonicalTitle: String?) : ScrollEntryOutcome
        data class Failed(val canonicalTitle: String?, val hasSkillUp: Boolean = false) : ScrollEntryOutcome
    }

    /** Why the most recent [parseSkillListEntries] scroll pass ended. The finalization guard
     * needs this to distinguish "no candidates remain" from "the scan never covered the whole
     * list"; only [ScanTermination.COMPLETE] is a positive end-of-list proof. */
    var lastScanTermination: ScanTermination = ScanTermination.FAILED
        private set

    /** Offered rows in the most recent [parseSkillListEntries] scroll pass whose decoding failed
     * without later succeeding on another frame. Non-zero means an affordable skill may have been
     * missed even if the scroll reached the bottom. */
    var lastScanSkippedRowCount: Int = 0
        private set

    /** The single persistent unreadable unnamed row waived in the most recent [parseSkillListEntries] pass, or null. */
    internal var lastScanWaivedUnnamedRow: UnnamedRowSignature? = null
        private set

    /** Convenience view of [lastScanTermination] and [lastScanSkippedRowCount] for the completeness evidence. */
    val lastScanComplete: Boolean
        get() = isSkillScanComplete(lastScanTermination, lastScanSkippedRowCount)

    /** Budget for a full list read, in milliseconds. Defaults to the ordinary list budget; the
     * career-end session raises it to [CAREER_END_SCAN_BUDGET_MS] because that list is long
     * enough to need it, and the finalization guard can only approve a proven-complete read. */
    var scanBudgetMs: Int = MAX_PROCESS_TIME_DEFAULT_MS

    // //////////////////////////////////////////////////////////////////////////////////////////////////
    // //////////////////////////////////////////////////////////////////////////////////////////////////
    // Debug Tests

    /**
     * Populates the skill list with mock data for testing and debugging.
     *
     * This data mimics a real skill list state, including obtained status and prices.
     *
     * @return A mapping of skill names to [SkillListEntry] objects.
     */
    fun parseMockSkillListEntries(): Map<String, SkillListEntry> {
        val mockSkills: Map<String, Int> =
            mapOf(
                "Warning Shot!" to -1,
                "Triumphant Pulse" to 120,
                "Kyoto Racecourse ○" to 63,
                "Standard Distance ○" to 63,
                "Summer Runner ○" to 81,
                "Cloudy Days ○" to 81,
                "Professor of Curvature" to 279,
                "Corner Adept ○" to 117,
                "Swinging Maestro" to 323,
                "Corner Recovery ○" to 170,
                "Straightaway Acceleration" to 119,
                "Calm in a Crowd" to 153,
                "Nimble Navigator" to 135,
                "Homestretch Haste" to 153,
                "Up-Tempo" to 104,
                "Steadfast" to 144,
                "Extra Tank" to 96,
                "Frenzied Pace Chasers" to 104,
                "Medium Straightaways ○" to 60,
                "Keeping the Lead" to 128,
                "Pressure" to 128,
                "Pace Chaser Corners ○" to 91,
                "Straight Descent" to 78,
                "Hydrate" to 144,
                "Late Surger Straightaways ○" to 84,
                "Fighter" to 84,
                "I Can See Right Through You" to 110,
                "Highlander" to 128,
                "Uma Stan" to 160,
                "Ignited Spirit SPD" to 180,
            )

        // Validate mock names against the database.
        val fixedSkills: MutableMap<String, Int> = mutableMapOf()
        for ((name, price) in mockSkills) {
            val fixedName: String? = game.skillDatabase.checkSkillName(name, fuzzySearch = true)
            if (fixedName == null) {
                Log.e(TAG, "[ERROR] parseMockSkillListEntries:: Skill \"$name\" not found in database.")
                return emptyMap()
            }
            // Ensure the entry exists in our current map.
            val entry: SkillListEntry? = entries[fixedName]
            if (entry == null) {
                Log.e(TAG, "[ERROR] parseMockSkillListEntries:: Skill \"$name\" not found in initialized entries.")
                return emptyMap()
            }
            fixedSkills[fixedName] = price
        }

        // Build the result map with updated entry states.
        val result: MutableMap<String, SkillListEntry> = mutableMapOf()
        for ((name, price) in fixedSkills) {
            val entry = entries[name]!!
            // Update the entry's availability.
            entry.bIsObtained = price <= 0
            entry.bIsVirtual = false
            // Update price based on mock data.
            entry.updateScreenPrice(price)
            result[name] = entry
        }

        return result.toMap()
    }

    // //////////////////////////////////////////////////////////////////////////////////////////////////
    // //////////////////////////////////////////////////////////////////////////////////////////////////

    /**
     * Creates a mapping of all possible skill names to their corresponding [SkillListEntry] objects.
     *
     * This function populates the initial skill mapping using the skill database. It ensures that
     * skill upgrade chains (e.g., "Hanshin Racecourse ○" -> "Hanshin Racecourse ◎") are correctly linked using
     * [SkillListEntry.prev] and `next` pointers to facilitate automated upgrade logic.
     *
     * All entries created here are initially marked as "virtual" until they are detected on-screen.
     *
     * @return A mapping of skill names to [SkillListEntry] objects.
     */
    private fun generateSkillListEntries(): Map<String, SkillListEntry> {
        // Retrieve the set of unique skill upgrade chains from the database.
        val upgradeChains: List<List<String>> = game.skillDatabase.skillUpgradeChains.values.toList().toSet().toList()

        val result: MutableMap<String, SkillListEntry> = mutableMapOf()

        for (chain in upgradeChains) {
            var prevEntry: SkillListEntry? = null
            for (name in chain) {
                // Skip if this skill name has already been processed in another chain context.
                if (name in result) {
                    continue
                }

                val skillData: SkillData? = game.skillDatabase.getSkillData(name)
                if (skillData == null) {
                    MessageLog.e(TAG, "[ERROR] generateSkillListEntries:: Failed to get skill data for \"$name\".")
                    continue
                }

                // Instantiate the entry. Since we haven't scanned the UI yet, it is marked as virtual.
                // We pass prevEntry to establish the link in the upgrade chain.
                val entry = SkillListEntry(game, campaign, skillData, bIsVirtual = true, prev = prevEntry)

                // Add to our mapping for quick lookup by name.
                result[name] = entry

                // Set this as the previous entry for the next skill in the chain.
                prevEntry = entry
            }
        }
        return result
    }

    /**
     * Extracts text from a specific bitmap region using OCR.
     *
     * @param bitmap The bitmap to perform OCR on.
     * @return The extracted text string, or an empty string if detection fails.
     */
    private fun extractText(bitmap: Bitmap): String {
        try {
            // Perform OCR using the ML Kit engine.
            val detectedText =
                game.imageUtils.performOCROnRegion(
                    bitmap,
                    0,
                    0,
                    bitmap.width,
                    bitmap.height,
                    useThreshold = false,
                    useGrayscale = true,
                    scale = 2.0,
                    ocrEngine = "mlKit",
                    debugName = "analyzeSkillListEntry::extractText",
                )
            return detectedText
        } catch (e: Exception) {
            MessageLog.e(TAG, "[ERROR] extractText:: Exception during text extraction: ${e.message}")
            return ""
        }
    }

    /** Raw text of the latest [detectSkillPoints] OCR, for the refused-purchase log: a misread balance is otherwise undiagnosable. */
    private var lastSkillPointsOcrText: String = ""

    /** One multi-block Details cell is logged per read (the career end creates a fresh [SkillList]). */
    private var loggedMultiBlockCell = false

    /**
     * Detects the current skill points from the Skill List screen.
     *
     * @param bitmap Optional [Bitmap] used for detection. If null, a new screenshot is taken.
     * @return The detected skill points as an Integer, or null if detection fails. Never the previous value: an
     *   unreadable read can mean the balance just reached 0.
     */
    fun detectSkillPoints(bitmap: Bitmap? = null): Int? {
        lastSkillPointsOcrText = ""
        val srcBitmap: Bitmap = bitmap ?: game.imageUtils.getSourceBitmap()

        // Two color variants of the Skill Points banner: legacy yellow-green and the
        // post-Trackblazer-refresh teal/mint (career-end and possibly elsewhere). Same shape/size,
        // so we try each: strict confidence first, then relaxed 0.60 fallback per variant.
        val v1Bitmap: Bitmap? = LabelSkillListScreenSkillPoints.template.getBitmap(game.imageUtils)
        val v2Bitmap: Bitmap? = LabelSkillListScreenSkillPointsV2.template.getBitmap(game.imageUtils)
        if (v1Bitmap == null && v2Bitmap == null) {
            MessageLog.e(TAG, "[ERROR] detectSkillPoints:: Failed to load both Skill Points label template bitmaps.")
            return null
        }

        var point: Point? = null
        var templateBitmap: Bitmap? = null
        val variants =
            listOf(
                Triple("v1", LabelSkillListScreenSkillPoints, v1Bitmap),
                Triple("v2", LabelSkillListScreenSkillPointsV2, v2Bitmap),
            )
        // Pass 1: every variant at strict confidence before any relaxed match. The legacy v1
        // template loosely matches the teal/mint v2 banner at the 0.60 relaxed threshold, so a
        // per-variant strict-then-relaxed-then-break loop accepts v1's relaxed match and breaks
        // before v2's strict match is tried, discarding the high-confidence anchor. Searching all
        // strict first lets the variant that actually matches the banner win.
        for ((_, component, tmplBitmap) in variants) {
            if (tmplBitmap == null) continue
            val strict = component.findImageWithBitmap(game.imageUtils, srcBitmap)
            if (strict != null) {
                point = strict
                templateBitmap = tmplBitmap
                break
            }
        }
        // Pass 2: only if NO variant matched strictly, fall back to the 0.60 relaxed threshold.
        if (point == null) {
            for ((label, component, tmplBitmap) in variants) {
                if (tmplBitmap == null) continue
                val relaxed = component.findImageWithBitmap(game.imageUtils, srcBitmap, confidence = 0.60)
                if (relaxed != null) {
                    MessageLog.w(TAG, "[WARN] detectSkillPoints:: SkillPoints label ($label) matched only at relaxed threshold (no variant matched strictly); using fallback location.")
                    point = relaxed
                    templateBitmap = tmplBitmap
                    break
                }
            }
        }
        if (point == null || templateBitmap == null) {
            MessageLog.e(TAG, "[ERROR] detectSkillPoints:: Failed to find Skill Points label (tried both v1+v2 templates at strict and relaxed thresholds).")
            return null
        }

        // Define the region containing the points number next to the label.
        val bbox =
            BoundingBox(
                x = (point.x + templateBitmap.width).toInt(),
                y = (point.y - templateBitmap.height).toInt(),
                w = (templateBitmap.width * 1.5).toInt(),
                h = (templateBitmap.height * 2),
            )

        // Crop the points region and perform OCR.
        val skillPointsBitmap: Bitmap? = game.imageUtils.createSafeBitmap(srcBitmap, bbox, "skillPointsBitmap")
        if (skillPointsBitmap == null) {
            MessageLog.e(TAG, "[ERROR] detectSkillPoints:: Failed to createSafeBitmap for skill points.")
            return null
        }

        val skillPointsString: String = extractText(skillPointsBitmap)
        lastSkillPointsOcrText = skillPointsString
        val read: Int? = parseSkillListPointsText(skillPointsString)
        if (read == null) {
            MessageLog.w(TAG, "[SKILLS] detectSkillPoints:: refused a Skill Points read with no digits (raw OCR: \"${sanitizeOcrExcerpt(skillPointsString)}\").")
            return null
        }
        skillPoints = read
        return read
    }

    /**
     * Commits the selected skill purchases and exits the [SkillList] screen, verifying the exit.
     *
     * A fire-and-forget version (ignore Confirm result, two blind dialog passes, then Back) silently
     * lost purchases: when the purchase-confirmation dialog went unrecognized, the Back acted as
     * Cancel and the bot reported success while the game stayed on the Learn screen with every
     * selection uncommitted. Each attempt is now verified by confirming the skill list screen is gone.
     *
     * @return True if the purchases were committed and the screen was exited, false otherwise.
     */
    /** True when the most recent [confirmAndExit] observed `skills_learned` (purchases committed on the server, even if Back failed). */
    internal var lastConfirmCommittedOnServer: Boolean = false
        private set

    /** True when the most recent [confirmAndExit] positively proved nothing is selected on the Skill List. */
    internal var lastConfirmEmptySelection: Boolean = false
        private set

    internal interface ConfirmAndExitSeam {
        fun foregroundGeneration(): Long

        fun ownUiInFront(): Boolean

        fun clickConfirm(): Boolean

        fun waitAfterConfirm()

        fun handleDialogStep(): DialogHandlerResult

        fun isDialogVisible(): Boolean

        fun clickBack(): Boolean

        fun waitAfterBack()

        fun waitSettle()

        fun isStillOnSkillListOrDialog(): Boolean

        fun isCleanSkillListWithoutDialog(): Boolean

        /** True only when the screen itself shows that no skill is selected. */
        fun isNothingSelected(): Boolean = false

        fun isStopped(): Boolean

        fun onConfirmFailed(maxAttempts: Int)
    }

    internal var testConfirmSeam: ConfirmAndExitSeam? = null
    internal var testCancelAndExit: (() -> Boolean)? = null

    fun confirmAndExit(): Boolean {
        return confirmAndExitWith(testConfirmSeam ?: defaultConfirmSeam())
    }

    /** The proof [confirmAndExit] needs before a Reset: three looks in a row show no pick. Waits out a screen that is still fading in. */
    internal fun provesNothingSelected(): Boolean {
        val seam = testConfirmSeam ?: defaultConfirmSeam()
        var emptyLooks = 0
        repeat(6) {
            if (seam.isStopped()) return false
            emptyLooks = if (seam.isNothingSelected()) emptyLooks + 1 else 0
            if (emptyLooks == 3) return true
            seam.waitSettle()
        }
        return false
    }

    private fun defaultConfirmSeam(): ConfirmAndExitSeam =
        object : ConfirmAndExitSeam {
            override fun foregroundGeneration(): Long = OwnUiForeground.generation()

            override fun ownUiInFront(): Boolean = OwnUiForeground.resumed

            override fun clickConfirm(): Boolean = ButtonConfirm.clickIfNotStopped(game.imageUtils, isStopped = ::isGestureAborted)

            override fun waitAfterConfirm() = game.wait(game.dialogWaitDelay, skipWaitingForLoading = true)

            override fun handleDialogStep(): DialogHandlerResult = campaign.handleDialogs()

            override fun isDialogVisible(): Boolean = DialogUtils.check(game.imageUtils)

            override fun clickBack(): Boolean = ButtonBack.clickIfNotStopped(game.imageUtils, isStopped = ::isGestureAborted)

            override fun waitAfterBack() = game.wait(1.0, skipWaitingForLoading = true)

            override fun waitSettle() = game.wait(0.5, skipWaitingForLoading = true)

            override fun isStillOnSkillListOrDialog(): Boolean {
                val b = game.imageUtils.getSourceBitmap()
                return isSkillListScreenVisible(b) || DialogUtils.check(game.imageUtils, sourceBitmap = b)
            }

            override fun isCleanSkillListWithoutDialog(): Boolean {
                if (OwnUiForeground.resumed) return false
                val b = game.imageUtils.getSourceBitmap()
                return !DialogUtils.check(game.imageUtils, sourceBitmap = b) && isSkillListScreenVisible(b)
            }

            override fun isNothingSelected(): Boolean {
                val b = game.imageUtils.getSourceBitmap()
                val confirm = ButtonConfirm.findImageWithBitmap(game.imageUtils, sourceBitmap = b) ?: return false
                val reset = ButtonReset.findImageWithBitmap(game.imageUtils, sourceBitmap = b) ?: return false
                return isSkillListSelectionEmpty({ x, y -> b.getPixel(x, y) }, b.width, b.height, confirm.x.toInt(), confirm.y.toInt(), reset.x.toInt(), reset.y.toInt())
            }

            override fun isStopped(): Boolean = isGestureAborted()

            override fun onConfirmFailed(maxAttempts: Int) {
                game.imageUtils.saveBitmap(filename = "confirm_and_exit_stuck", fullRes = true)
                MessageLog.e(TAG, "[ERROR] confirmAndExit:: Failed to commit and exit the skill list screen after $maxAttempts attempts. Purchases may be uncommitted.")
            }
        }

    internal fun confirmAndExitWith(seam: ConfirmAndExitSeam): Boolean {
        lastConfirmCommittedOnServer = false
        lastConfirmEmptySelection = false
        val maxAttempts = 3
        var sawUnhandledOrVisibleDialog = false
        val committed =
            confirmAndExitSkillList(
                maxAttempts = maxAttempts,
                clickConfirm = {
                    val genBefore = seam.foregroundGeneration()
                    seam.clickConfirm() && !seam.ownUiInFront() && seam.foregroundGeneration() == genBefore
                },
                waitAfterConfirm = { seam.waitAfterConfirm() },
                drainDialogs = {
                    sawUnhandledOrVisibleDialog = false
                    val names = mutableListOf<String>()
                    var rounds = 0
                    while (rounds < 4) {
                        if (seam.isStopped()) break
                        when (val res = seam.handleDialogStep()) {
                            is DialogHandlerResult.Handled -> {
                                names.add(res.dialog.name)
                                rounds++
                                seam.waitAfterConfirm()
                            }
                            is DialogHandlerResult.Unhandled,
                            is DialogHandlerResult.Deferred,
                            -> {
                                sawUnhandledOrVisibleDialog = true
                                break
                            }
                            DialogHandlerResult.NoDialogDetected -> break
                        }
                    }
                    if (!sawUnhandledOrVisibleDialog && !seam.isStopped() && seam.isDialogVisible()) {
                        sawUnhandledOrVisibleDialog = true
                    }
                    names
                },
                clickBack = { seam.clickBack() },
                waitAfterBack = { seam.waitAfterBack() },
                waitSettle = { seam.waitSettle() },
                isStillOnSkillList = { seam.isStillOnSkillListOrDialog() },
                isStopped = { seam.isStopped() },
                onServerCommitted = { lastConfirmCommittedOnServer = true },
                sawUnhandledOrVisibleDialog = { sawUnhandledOrVisibleDialog },
                foregroundGeneration = { seam.foregroundGeneration() },
                ownUiInFront = { seam.ownUiInFront() },
                isCleanSkillListWithoutDialog = { seam.isCleanSkillListWithoutDialog() },
                isNothingSelected = { seam.isNothingSelected() },
                onEmptySelectionConfirmed = { lastConfirmEmptySelection = true },
                onConfirmMissing = { attempt ->
                    MessageLog.w(TAG, "[WARN] confirmAndExit:: Confirm button not found or rejected on attempt $attempt; retrying without pressing Back.")
                },
                onUnsavedExitDialog = { attempt ->
                    MessageLog.w(TAG, "[WARN] confirmAndExit:: Unsaved-picks exit prompt appeared after Back on attempt $attempt; purchases were not committed.")
                },
                onRetry = { attempt ->
                    MessageLog.w(TAG, "[WARN] confirmAndExit:: Still on the skill list screen after attempt $attempt; retrying...")
                },
                onSucceeded = { attempt ->
                    if (attempt > 1) {
                        MessageLog.i(TAG, "[SKILLS] confirmAndExit:: Purchases committed and screen exited on attempt $attempt.")
                    }
                },
            )
        if (!committed) {
            seam.onConfirmFailed(maxAttempts)
        }
        return committed
    }

    /** Resets all unconfirmed skill purchases and exits the [SkillList] screen, retrying until the screen leaves. */
    fun cancelAndExit(): Boolean {
        testCancelAndExit?.let { return it() }
        val exited =
            cancelAndExitSkillList(
                clickReset = { ButtonReset.clickIfNotStopped(game.imageUtils, isStopped = ::isGestureAborted) },
                clickBack = { ButtonBack.clickIfNotStopped(game.imageUtils, isStopped = ::isGestureAborted) },
                drainDialogs = {
                    var rounds = 0
                    while (rounds < 4 && !isGestureAborted() && campaign.handleDialogs() is DialogHandlerResult.Handled) {
                        rounds++
                        game.wait(game.dialogWaitDelay, skipWaitingForLoading = true)
                    }
                },
                waitAfterReset = { game.wait(0.3, skipWaitingForLoading = true) },
                waitAfterBack = { game.wait(game.dialogWaitDelay, skipWaitingForLoading = true) },
                waitSettle = { game.wait(0.5, skipWaitingForLoading = true) },
                isStillOnSkillList = { isSkillListScreenVisible() },
                onRetry = { attempt ->
                    MessageLog.w(TAG, "[WARN] cancelAndExit:: Still on the skill list screen after attempt $attempt; retrying...")
                },
                isStopped = ::isGestureAborted,
            )
        if (!exited) {
            game.imageUtils.saveBitmap(filename = "cancel_and_exit_stuck", fullRes = true)
            MessageLog.e(TAG, "[ERROR] cancelAndExit:: Failed to exit the skill list screen after $CANCEL_AND_EXIT_MAX_ATTEMPTS attempts.")
        }
        return exited
    }

    /**
     * Opens the full stats dialog and parses it to update [Trainee] aptitudes.
     *
     * This ensures the bot knows the current running style and track aptitudes, which are
     * crucial for correctly evaluating the utility of specific skills.
     */
    fun checkStats() {
        ButtonSkillListFullStats.click(game.imageUtils)
        game.wait(game.dialogWaitDelay, skipWaitingForLoading = true)
        campaign.handleDialogs()
    }

    /**
     * Extracts the skill name (title) from a cropped skill list entry [Bitmap].
     *
     * This function uses OCR to read the skill name and also checks for special icons
     * ([IconSkillTitleDoubleCircle], [IconSkillTitleCircle], [IconSkillTitleX]) that might be present at the end of the title.
     *
     * @param bitmap A [Bitmap] containing a single cropped skill list entry.
     * @param debugString Identifier string for debugging files.
     * @return The detected skill name, or null if detection fails.
     */
    fun getSkillListEntryTitle(bitmap: Bitmap? = null, debugString: String = ""): String? {
        val srcBitmap: Bitmap = bitmap ?: game.imageUtils.getSourceBitmap()

        // Define the region within the entry where the title is located.
        val bbox = skillTitleCropBox(srcBitmap.width, srcBitmap.height)

        // Crop the title region and perform OCR.
        val croppedTitle = game.imageUtils.createSafeBitmap(srcBitmap, bbox, "bboxTitle_$debugString")
        if (croppedTitle == null) {
            Log.e(TAG, "[ERROR] getSkillListEntryTitle:: createSafeBitmap for croppedTitle returned null.")
            return null
        }
        if (game.debugMode) {
            game.imageUtils.saveBitmap(croppedTitle, filename = "bboxTitle_$debugString")
        }

        var skillName: String = stripEvolveRibbonNoise(extractText(croppedTitle))
        if (skillName == "") {
            Log.e(TAG, "[ERROR] getSkillListEntryTitle:: Failed to extract skill name string via OCR.")
            return null
        }

        // Handle cases where the capital "I" is misread as a lowercase "l".
        skillName = skillName.replace(Regex("\\bl\\b"), "I")

        // Strip the "Remove" prefix used for negative skill titles before glyph handling so the
        // base name is clean. The database stores the base skill name without this prefix.
        if (skillName.startsWith("remove", ignoreCase = true)) {
            skillName = skillName.drop("remove".length).trim()
        }

        // The base skill name with any trailing misread-glyph letter removed. The database
        // stores glyphs as " <glyph>" with a leading space.
        val baseName: String = stripTrailingGlyphNoise(skillName)

        // Detect special icons (◎, ○, ×) that indicate skill levels or status. Only run the 3
        // upscaled OpenCV glyph templates when this title can belong to a tiered family or did not
        // already exact-match a known non-tiered skill in the database.
        var iconChar = ""
        if (shouldScanTitleGlyphs(skillName, baseName, entries.keys, tieredSkillBaseNames)) {
            val glyphScale: Double = SKILL_LIST_GLYPH_UPSCALE * 1080.0 / CanonicalScreen.width
            val match: ComponentInterface? =
                game.imageUtils.findBestTemplateMatch(
                    croppedTitle,
                    SKILL_LIST_GLYPHS,
                    (croppedTitle.width * glyphScale).toInt(),
                    (croppedTitle.height * glyphScale).toInt(),
                    SKILL_LIST_GLYPH_MIN_CONFIDENCE,
                )

            iconChar =
                when (match) {
                    IconSkillTitleDoubleCircle -> "◎"
                    IconSkillTitleCircle -> "○"
                    IconSkillTitleX -> "×"
                    else -> ""
                }
        }

        // Template match found no glyph, but OCR left a trailing letter that is really a misread
        // rank glyph: ○ reads as "O"/"0", × as "x"/"X". OCR has no stable misread for ◎, so only the templates find it.
        // Only accept the recovery when "<base> <glyph>" is a real skill so a legitimate name
        // ending in a letter is not mangled.
        if (iconChar.isEmpty()) {
            val candidateGlyph: String =
                when (skillName.trimEnd().lastOrNull()) {
                    'O', '0' -> "○"
                    'x', 'X' -> "×"
                    else -> ""
                }
            if (candidateGlyph.isNotEmpty() && baseName.isNotEmpty() && game.skillDatabase.checkSkillName("$baseName $candidateGlyph") != null) {
                iconChar = candidateGlyph
            } else if (baseName != skillName &&
                baseName.isNotEmpty() &&
                game.skillDatabase.checkSkillName(skillName) == null &&
                game.skillDatabase.checkSkillName(baseName) != null
            ) {
                // Recovery failed but the stripped base is a real skill while the raw read is
                // not: the trailing letter was OCR noise, so return the base name as documented
                // instead of the noisy read.
                skillName = baseName
            }
        }

        // If a glyph was resolved (template match or recovery), re-append it with a leading
        // space to match the database formatting.
        if (iconChar.isNotEmpty()) {
            skillName = "$baseName $iconChar"
        }

        return skillName
    }

    // //////////////////////////////////////////////////////////////////////////////////////////////////
    // //////////////////////////////////////////////////////////////////////////////////////////////////
    // Umamusume Details "Skills" tab reader (owned skills for the estimated rank)

    /**
     * Reads the trainee's currently-owned skills from the Umamusume Details dialog's "Skills" tab. Assumes the dialog is already open (header stats and aptitudes were read on the
     * default Conditions tab). Switches to the Skills tab, OCRs each cell of the 2-column grid, fuzzy-matches names to the skill database, scrolls for trainees with 10+ skills,
     * and reads the unique skill's level from the first cell. Cell geometry is fractions of the display, measured from a 1080x1920 capture.
     *
     * @return The owned skill names and the unique level.
     */
    fun parseDetailsSkillsTab(): DetailsSkillsResult {
        // Switch from the default Conditions tab to the Skills tab (a fixed position in the modal).
        game.tapCoordinate(CanonicalScreen.width * 0.736, CanonicalScreen.height * 0.496, "details_skills_tab")
        game.wait(0.5, skipWaitingForLoading = true)

        val ownedNames = LinkedHashSet<String>()
        var uniqueLevel = 0
        var uniqueName: String? = null
        var emptyPasses = 0
        for (pass in 0..MAX_SKILL_SCROLLS) {
            val bitmap = game.imageUtils.getSourceBitmap()
            var newFound = 0
            for (row in 0 until VISIBLE_SKILL_ROWS) {
                for (col in 0 until 2) {
                    val name = readDetailsSkillCell(bitmap, row, col, pass) ?: continue
                    if (pass == 0 && row == 0 && col == 0) uniqueName = name
                    if (ownedNames.add(name)) newFound++
                }
            }
            if (pass == 0) uniqueLevel = readUniqueSkillLevel(bitmap)
            // Stop only after two consecutive passes reveal nothing new, so a single fling that settles mid-row (its cells straddle the grid and read as empty) does not end the scan
            // early and drop the rows still below it.
            emptyPasses = if (newFound == 0) emptyPasses + 1 else 0
            if (pass > 0 && emptyPasses >= 2) break
            scrollSkillsPanel()
        }

        val skills = ownedSkillsWithoutUnique(oneTierPerFamily(ownedNames), uniqueName)
        MessageLog.i(TAG, "[INFO] Read ${skills.size} owned skills plus the unique \"${uniqueName ?: "unread"}\" (Lvl $uniqueLevel): ${skills.joinToString(", ")}")
        return DetailsSkillsResult(skills, uniqueLevel, uniqueName)
    }

    /**
     * OCRs and database-matches one skill cell of the Details "Skills" tab.
     *
     * @param bitmap The current screen bitmap.
     * @param row The 0-indexed grid row.
     * @param col The grid column (0 = left, 1 = right).
     * @param pass The 0-indexed scroll pass; scrolled passes shift the crop down to follow the settled list.
     * @return The canonical skill name, or null when the cell is empty or unmatched.
     */
    private fun readDetailsSkillCell(bitmap: Bitmap, row: Int, col: Int, pass: Int): String? {
        val w = CanonicalScreen.width.toDouble()
        val h = CanonicalScreen.height.toDouble()
        val x0 = if (col == 0) 118 else 622
        // The unique skill (row 0, col 0) shows "Lvl N" on the right, so its name region stops short to avoid reading the level.
        val x1 =
            when {
                col == 0 && row == 0 -> 410
                col == 0 -> 505
                else -> 1010
            }
        // Page 0 sits on the grid, but after a swipe the list settles ~40px low, so shift only the scrolled passes down to pull a wrapped name's second line into the crop without
        // clipping the tops of the aligned first-page rows.
        val yTop = 1036 + row * 112 + (if (pass == 0) 0 else 40)
        val bbox =
            BoundingBox(
                x = (w * x0 / 1080.0).toInt(),
                y = (h * yTop / 1920.0).toInt(),
                w = (w * (x1 - x0) / 1080.0).toInt(),
                // Tall enough to capture a name that wraps to two lines (e.g. "Pace Chaser Straightaways").
                h = (h * 100 / 1920.0).toInt(),
            )
        val crop = game.imageUtils.createSafeBitmap(bitmap, bbox, "detailsSkill_${row}_$col") ?: return null
        if (game.debugMode) game.imageUtils.saveBitmap(crop, "detailsSkill_${row}_$col")

        val blocks =
            try {
                game.imageUtils.readAllTextBlocks(crop)
            } catch (e: InterruptedException) {
                throw e
            } catch (e: Exception) {
                MessageLog.e(TAG, "[ERROR] readDetailsSkillCell:: Exception during text extraction: ${e.message}")
                emptyList()
            }
        if (blocks.size > 1 && !loggedMultiBlockCell) {
            loggedMultiBlockCell = true
            MessageLog.i(TAG, "[SKILLS] A Details skill cell came back as ${blocks.size} text blocks (${blocks.joinToString(" | ") { it.text.replace("\n", " ") }}); reading the ones inside the cell together.")
        }
        // Collapse the newline between wrapped lines into a single space so a two-line name matches its one-line database key.
        val text = detailsCellText(blocks, crop.height).replace(Regex("\\s+"), " ").replace(Regex("\\bl\\b"), "I")
        if (text.length < 2) return null
        val base = stripTrailingGlyphNoise(text.replace(Regex("[○◎×]"), " ").trim())
        if (base.length < 2) return null
        var name = game.skillDatabase.checkSkillName(base, fuzzySearch = true) ?: return null
        // The fuzzy match ignores the tier, so the glyph beside the name decides it. Width-only normalization keeps the glyph's size on taller screens.
        val glyph: String? =
            game.imageUtils.findBestTemplateMatch(crop, DETAILS_SKILL_GLYPHS, x1 - x0, (crop.height * 1080.0 / w).roundToInt(), DETAILS_GLYPH_MIN_CONFIDENCE)
        val tiered: String? = glyph?.let { game.skillDatabase.checkSkillName("${skillFamily(name)} $it") }
        if (tiered != null) {
            name = tiered
        } else if (name.trimEnd().endsWith("×") && !isNegativeSkillCell(bitmap, row, col)) {
            // The database stores +/-/upgraded variants as "<name> ○ / ◎ / ×". A skill on the Skills tab is positive unless it sits on a purple (negative) tile, so a non-purple
            // tile must never resolve to the "×" (negative) variant just because the base fuzzy-matched it. Default the positive correction to the base "○" (upgraded "◎" is rarer).
            name = game.skillDatabase.checkSkillName("$base ○", fuzzySearch = true)
                ?: game.skillDatabase.checkSkillName("$base ◎", fuzzySearch = true)
                ?: name
        }
        // Reject a truncated read: if the OCR base is a strict prefix of a longer matched skill (5+ chars shorter), the cell's wrapped second line was clipped and the fuzzy match
        // grabbed a shorter same-prefix skill (e.g. "Pace Chaser" -> "Pace Chaser Savvy"). Returning null lets a better-aligned scroll pass read the full name instead of locking in
        // the wrong one.
        val matchedBase = stripTrailingGlyphNoise(name.replace(Regex("[○◎×]"), " ").trim())
        if (isTruncatedDetailsRead(base, matchedBase)) return null
        return name
    }

    /**
     * Detects whether a Skills-tab cell holds a negative skill, identified by its purple tile (positive skills use gold / silver / rainbow tiles).
     *
     * @param bitmap The current screen bitmap.
     * @param row The 0-indexed grid row.
     * @param col The grid column (0 = left, 1 = right).
     * @return True when the cell background reads as purple.
     */
    private fun isNegativeSkillCell(bitmap: Bitmap, row: Int, col: Int): Boolean {
        val w = CanonicalScreen.width.toDouble()
        val h = CanonicalScreen.height.toDouble()
        val sx = (w * (if (col == 0) 470 else 990) / 1080.0).toInt()
        val sy = (h * (1050 + row * 112) / 1920.0).toInt()
        val patchW = (w * 40 / 1080.0).toInt()
        val patchH = (h * 40 / 1920.0).toInt()
        var r = 0L
        var g = 0L
        var b = 0L
        var n = 0
        for (y in 0 until patchH step 3) {
            for (x in 0 until patchW step 3) {
                if (sx + x < bitmap.width && sy + y < bitmap.height) {
                    val px = bitmap.getPixel(sx + x, sy + y)
                    r += (px shr 16) and 0xFF
                    g += (px shr 8) and 0xFF
                    b += px and 0xFF
                    n++
                }
            }
        }
        if (n == 0) return false
        val avgR = (r / n).toInt()
        val avgG = (g / n).toInt()
        val avgB = (b / n).toInt()
        // A negative tile is violet: blue and red both sit clearly above green. Gold, silver, and rainbow positive tiles do not.
        return avgB > avgR && avgR > avgG && (avgB - avgG) > 45
    }

    /**
     * OCRs the unique skill's level from the "Lvl N" region of the first Skills-tab cell.
     *
     * @param bitmap The current screen bitmap.
     * @return The unique skill level, or 0 when unread.
     */
    private fun readUniqueSkillLevel(bitmap: Bitmap): Int {
        // The unique level is a single digit shown as "Lvl N"; crop tightly on just the number and read it at high scale so ML Kit does not drop it.
        val w = CanonicalScreen.width.toDouble()
        val h = CanonicalScreen.height.toDouble()
        val text =
            game.imageUtils.performOCROnRegion(
                bitmap,
                (w * 493 / 1080.0).toInt(),
                (h * 1052 / 1920.0).toInt(),
                (w * 46 / 1080.0).toInt(),
                (h * 48 / 1920.0).toInt(),
                useThreshold = false,
                useGrayscale = true,
                scale = 3.0,
                ocrEngine = "mlKit",
                debugName = "detailsUniqueLevel",
            )
        // Levels are 1-6, so take the last digit to shrug off any stray "Lvl" characters that bled into the crop.
        return text.filter { it.isDigit() }.lastOrNull()?.digitToIntOrNull() ?: 0
    }

    /** Swipes up within the skills panel to reveal the next page of skills (for trainees with 10+ skills). */
    private fun scrollSkillsPanel() {
        val cx = (CanonicalScreen.width / 2).toFloat()
        OwnUiForeground.waitForGame()
        // A short, slow swipe (~1.7 rows) reduces fling and heavily overlaps the previous page, so every skill passes through the visible area at several sub-row offsets across
        // passes - on at least one of which a two-line name is aligned enough to read fully rather than clipped.
        game.gestureUtils.swipeCanonical(cx, (CanonicalScreen.height * 0.66).toFloat(), cx, (CanonicalScreen.height * 0.56).toFloat(), 700L)
        game.wait(0.5, skipWaitingForLoading = true)
    }

    /**
     * Extracts the skill price from a cropped skill list entry [Bitmap].
     *
     * @param bitmap A [Bitmap] containing a single cropped skill list entry.
     * @param debugString Identifier string for debugging files.
     * @return The extracted price as an Integer, or null if detection fails.
     */
    fun getSkillListEntryPrice(bitmap: Bitmap? = null, debugString: String = ""): Int? {
        val srcBitmap: Bitmap = bitmap ?: game.imageUtils.getSourceBitmap()

        // Define the region within the entry where the price value is located.
        val bbox =
            BoundingBox(
                x = (srcBitmap.width * 0.7935).toInt(),
                y = (srcBitmap.height * 0.372).toInt(),
                w = (srcBitmap.width * 0.1068).toInt(),
                h = (srcBitmap.height * 0.251).toInt(),
            )

        // Crop the price region and perform OCR.
        val croppedPrice = game.imageUtils.createSafeBitmap(srcBitmap, bbox, "bboxPrice_$debugString")
        if (croppedPrice == null) {
            Log.e(TAG, "[ERROR] getSkillListEntryPrice:: createSafeBitmap for croppedPrice returned null.")
            return null
        }

        if (game.debugMode) {
            game.imageUtils.saveBitmap(croppedPrice, filename = "bboxPrice_$debugString")
        }

        // Extract text and parse the integer value.
        val price: Int? = extractText(croppedPrice).replace("[^0-9]".toRegex(), "").toIntOrNull()

        if (price == null) {
            Log.e(TAG, "[ERROR] getSkillListEntryPrice:: Failed to extract skill price from string.")
            return null
        }

        return price
    }

    /**
     * Extracts and processes all information for a single skill list entry.
     *
     * This function uses parallel threads to perform OCR on the skill name and price
     * simultaneously, using a [CountDownLatch] to synchronize the results.
     *
     * @param bitmap A [Bitmap] containing a single cropped skill list entry.
     * @param bIsObtained Whether the skill has already been purchased.
     * @param debugString Identifier string for debugging files.
     * @param cachedTitle Optional pre-detected title to avoid redundant OCR.
     * @return The updated [SkillListEntry] object, or null if analysis fails.
     */
    private fun maxPlausiblePriceForEntry(entry: SkillListEntry): Int {
        val downgradeCosts = entry.getDowngrades().map { it.baseCost }
        val hasUnreleasedInPlaceUpgrade = entry.bIsInPlace && entry.next == null && entry.skillData.upgrade != null
        return maxPlausibleScreenPriceForRow(entry.skillData, downgradeCosts, hasUnreleasedInPlaceUpgrade)
    }

    private fun resolveTitleWithConstraints(
        rawTitle: String,
        evolveState: SkillEvolveState,
        bIsObtained: Boolean,
        parsedPrice: Int?,
    ): String? {
        if (evolveState != SkillEvolveState.NONE) {
            val priceFeasibleGolds =
                if (!bIsObtained && parsedPrice != null && parsedPrice > 0) {
                    goldSkillNames.filterTo(HashSet()) { name ->
                        val e = entries[name]
                        e != null && parsedPrice <= maxPlausiblePriceForEntry(e)
                    }
                } else {
                    emptySet()
                }
            val directGold = game.skillDatabase.checkSkillNameInSubset(rawTitle, goldSkillNames, fuzzySearch = true)
            if (directGold != null) {
                val directEntry = entries[directGold]
                val directPlausible = bIsObtained || parsedPrice == null || directEntry == null || parsedPrice <= maxPlausiblePriceForEntry(directEntry)
                if (directPlausible) return directGold
            }
            if (priceFeasibleGolds.isNotEmpty()) {
                game.skillDatabase.checkSkillNameInSubset(rawTitle, priceFeasibleGolds, fuzzySearch = true)?.let { return it }
            }
            if (directGold != null) return directGold
        }
        if (!bIsObtained && parsedPrice != null && parsedPrice > 0) {
            val priceFeasible =
                entries.values
                    .filter { parsedPrice <= maxPlausiblePriceForEntry(it) }
                    .mapTo(HashSet()) { it.name }
            if (priceFeasible.isNotEmpty()) {
                game.skillDatabase.checkSkillNameInSubset(rawTitle, priceFeasible, fuzzySearch = true)?.let { return it }
            }
        }
        return game.skillDatabase.checkSkillName(rawTitle, fuzzySearch = true)
    }

    fun analyzeSkillListEntry(
        bitmap: Bitmap,
        bIsObtained: Boolean,
        debugString: String = "",
        cachedTitle: String? = null,
        cachedCanonicalTitle: String? = null,
        evolveState: SkillEvolveState = SkillEvolveState.NONE,
    ): SkillListEntry? {
        lastAnalyzedSkillName = null
        // The cached title is raw OCR text from entry.bitmap; reuse a pre-resolved canonical match
        // when it passes evolve-ribbon and price-coherence checks, otherwise re-OCR from the
        // (+)-anchored croppedSkillBox so a protruding evolve ribbon cannot corrupt the title.
        var skillName: String? = cachedCanonicalTitle ?: cachedTitle?.let { game.skillDatabase.checkSkillName(it, fuzzySearch = true) }
        val cachedEntryBeforePrice: SkillListEntry? = skillName?.let { entries[it] }
        val needsUpfrontTitleOcr: Boolean =
            shouldReocrSkillRowTitle(
                cachedCanonical = skillName,
                cachedRawTitle = cachedTitle,
                cachedIsGold = cachedEntryBeforePrice?.skillData?.bIsGold == true,
                evolveState = evolveState,
                bIsObtained = bIsObtained,
                parsedPrice = null,
                maxPlausiblePrice = null,
            )
        var skillPrice: Int? = null
        var freshTitleRaw: String? = null

        if (!needsUpfrontTitleOcr) {
            // Single task: avoid allocating a daemon Thread + CountDownLatch(1) on the hot path.
            skillPrice = if (bIsObtained) 0 else getSkillListEntryPrice(bitmap, debugString)
        } else {
            val latch = CountDownLatch(2)

            Thread {
                try {
                    freshTitleRaw = getSkillListEntryTitle(bitmap, debugString)
                    if (freshTitleRaw == null) {
                        Log.e(TAG, "[ERROR] analyzeSkillListEntry:: getSkillListEntryTitle() returned null.")
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "[ERROR] analyzeSkillListEntry:: Error processing skill name: ${e.stackTraceToString()}")
                } finally {
                    latch.countDown()
                }
            }.apply { isDaemon = true }.start()

            Thread {
                try {
                    // If the skill is already obtained, the price is effectively 0 for the purpose of purchase logic.
                    val tmpSkillPrice: Int? = if (bIsObtained) 0 else getSkillListEntryPrice(bitmap, debugString)
                    if (tmpSkillPrice == null) {
                        Log.e(TAG, "[ERROR] analyzeSkillListEntry:: getSkillListEntryPrice() returned null.")
                        return@Thread
                    }
                    skillPrice = tmpSkillPrice
                } catch (e: Exception) {
                    Log.e(TAG, "[ERROR] analyzeSkillListEntry:: Error processing skill price: ${e.stackTraceToString()}")
                } finally {
                    latch.countDown()
                }
            }.apply { isDaemon = true }.start()

            // Wait for both extraction operations to complete or timeout.
            try {
                latch.await(3, TimeUnit.SECONDS)
            } catch (_: InterruptedException) {
                Log.e(TAG, "[ERROR] analyzeSkillListEntry:: Parallel analysis timed out.")
            }

            val raw = freshTitleRaw
            if (raw != null) {
                val recovered = resolveTitleWithConstraints(raw, evolveState, bIsObtained, skillPrice)
                if (recovered != null) {
                    if (skillName != null && recovered != skillName) {
                        MessageLog.i(
                            TAG,
                            "[SKILLS] Re-read row title from anchored box (evolve=$evolveState, price=$skillPrice): cached=\"$skillName\" -> \"$recovered\" (raw=\"${sanitizeOcrExcerpt(raw)}\").",
                        )
                    }
                    skillName = recovered
                } else if (evolveState != SkillEvolveState.NONE) {
                    // Refuse to fall back to a non-gold cached title on a row with an evolve ribbon.
                    skillName = null
                }
            } else if (evolveState != SkillEvolveState.NONE) {
                skillName = null
            }
        }

        // Price-coherence guard for the cached fast path: if the resolved row's price exceeds its
        // maximum possible cost (e.g. a bundled gold row misread as a 160 SP white skill), re-OCR
        // from the anchored box and resolve against price-feasible skills.
        val fastPathName = skillName
        val fastPathPrice = skillPrice
        if (!needsUpfrontTitleOcr && fastPathName != null && fastPathPrice != null && !bIsObtained) {
            val resolvedForCheck = resolveInPlaceUpgradeRow(fastPathName, fastPathPrice, bIsObtained)
            val entryForCheck = entries[resolvedForCheck]
            val maxPlausible = entryForCheck?.let { maxPlausiblePriceForEntry(it) }
            if (shouldReocrSkillRowTitle(
                    cachedCanonical = resolvedForCheck,
                    cachedRawTitle = cachedTitle,
                    cachedIsGold = entryForCheck?.skillData?.bIsGold == true,
                    evolveState = evolveState,
                    bIsObtained = bIsObtained,
                    parsedPrice = fastPathPrice,
                    maxPlausiblePrice = maxPlausible,
                )
            ) {
                val anchoredRaw = getSkillListEntryTitle(bitmap, debugString)
                val recovered = anchoredRaw?.let { resolveTitleWithConstraints(it, evolveState, bIsObtained, fastPathPrice) }
                if (recovered != null) {
                    if (recovered != fastPathName) {
                        MessageLog.i(
                            TAG,
                            "[SKILLS] Price-guard re-read row title from anchored box (price=$fastPathPrice > max=$maxPlausible for \"$resolvedForCheck\"): -> \"$recovered\" (raw=\"${sanitizeOcrExcerpt(anchoredRaw)}\").",
                        )
                    }
                    skillName = recovered
                }
            }
        }

        // Validate results.
        val parsedName: String =
            skillName ?: run {
                MessageLog.e(TAG, "[ERROR] analyzeSkillListEntry:: Failed to parse skillName.")
                return null
            }
        lastAnalyzedSkillName = parsedName

        val parsedPrice: Int =
            skillPrice ?: run {
                MessageLog.e(TAG, "[ERROR] analyzeSkillListEntry:: Failed to detect skillPrice.")
                return null
            }

        // Lookup the resulting entry in our mapping.
        val rowName: String = resolveInPlaceUpgradeRow(parsedName, parsedPrice, bIsObtained)
        val entry: SkillListEntry? = entries[rowName]
        if (entry == null) {
            MessageLog.e(TAG, "[ERROR] analyzeSkillListEntry:: Failed to find \"$rowName\" in entries mapping.")
            return null
        }

        // Update the entry's status and detected price.
        entry.setObtainedByScan(ownedAfterScan(bIsObtained, entry.name, ownedThisSession))
        entry.bIsVirtual = false
        entry.updateScreenPrice(parsedPrice)

        return entry
    }

    /**
     * Applies [negativeTwinRowName], then [inPlaceUpgradeRowName], to a parsed row. On resolution the ○ is obtained and, like any in-place level its upgrade
     * replaced on screen, virtual, so the planner never offers it again even after a plan reset sells it.
     */
    private fun resolveInPlaceUpgradeRow(readName: String, price: Int, rowObtained: Boolean): String {
        val read: SkillListEntry = entries[readName] ?: return readName
        val name: String = negativeTwinRowName(read.skillData, read.next?.skillData, price, rowObtained)
        if (name != readName && upgradeRowsLogged.add(readName)) {
            MessageLog.i(TAG, "[SKILLS] \"$readName\" row price $price is above its cost ${read.skillData.cost}: reading the row as \"$name\".")
        }
        val row: SkillListEntry = entries[name] ?: return name
        val prev: SkillListEntry? = row.prev
        if (prev != null && !prev.bIsObtained && inPlaceRowProvesOwnedPrev(row.skillData, prev.skillData)) {
            // Marked like a resolved ○ below, so the ◎ rates only its own gain over the ○ and a plan reset keeps the ○.
            prev.setObtainedByScan(true)
            prev.bIsVirtual = true
        }
        val owned: Set<String> = campaign.trainee.ownedSkillNames + ownedThisSession
        val upgrade: SkillListEntry? = row.next
        if (upgrade == null) {
            // An unreleased upgrade ends the chain by design, so only a row that looks like its upgrade is worth a line.
            val looksUpgraded: Boolean = name in owned || price > row.skillData.cost
            if (!rowObtained && row.bIsInPlace && row.skillData.upgrade != null && looksUpgraded && upgradeRowsLogged.add(name)) {
                MessageLog.w(TAG, "[SKILLS] \"$name\" is owned or priced above its cost, but its upgrade id ${row.skillData.upgrade} is missing from the skill data; reading its row as \"$name\".")
            }
            return name
        }
        val resolved: String = inPlaceUpgradeRowName(row.skillData, upgrade.skillData, price, rowObtained, owned)
        if (resolved == name) return name
        row.setObtainedByScan(true)
        row.bIsVirtual = true
        if (upgradeRowsLogged.add(name)) {
            MessageLog.i(TAG, "[SKILLS] \"$name\" is owned or its row price $price is above its cost ${row.skillData.cost}: reading the row as its upgrade \"$resolved\".")
        }
        return resolved
    }

    /**
     * Extracts and processes information for a single skill list entry in a thread-safe (synchronous) manner.
     *
     * This version is used when the caller is already running in a background thread
     * and requires a synchronous result.
     *
     * @param bitmap A [Bitmap] containing a single cropped skill list entry.
     * @param bIsObtained Whether the skill has already been purchased.
     * @param debugString Identifier string for debugging files.
     * @return The updated [SkillListEntry] object, or null if analysis fails.
     */
    fun analyzeSkillListEntryThreadSafe(bitmap: Bitmap, bIsObtained: Boolean, debugString: String = ""): SkillListEntry? {
        // Synchronously extract the skill name.
        var skillName: String? = getSkillListEntryTitle(bitmap, debugString)
        if (skillName == null) {
            MessageLog.e(TAG, "[ERROR] analyzeSkillListEntryThreadSafe:: getSkillListEntryTitle() returned null.")
            return null
        }
        skillName = game.skillDatabase.checkSkillName(skillName, fuzzySearch = true)

        // Synchronously extract the skill price if not already obtained.
        val skillPrice: Int? = if (bIsObtained) 0 else getSkillListEntryPrice(bitmap, debugString)
        if (skillPrice == null) {
            MessageLog.e(TAG, "[ERROR] analyzeSkillListEntryThreadSafe:: getSkillListEntryPrice() returned null.")
            return null
        }

        val rowName: String? = skillName?.let { resolveInPlaceUpgradeRow(it, skillPrice, bIsObtained) }
        val entry: SkillListEntry? = entries[rowName]
        if (entry == null) {
            MessageLog.e(TAG, "[ERROR] analyzeSkillListEntryThreadSafe:: Failed to find \"$rowName\" in entries mapping.")
            return null
        }

        // Update the entry with detected data.
        entry.setObtainedByScan(ownedAfterScan(bIsObtained, entry.name, ownedThisSession))
        entry.bIsVirtual = false
        entry.updateScreenPrice(skillPrice)

        return entry
    }

    /**
     * Reads a row's evolve ribbon from the current scan frame. Only gold skills with an evolution show one.
     */
    private fun readEvolveState(entry: ScrollListEntry): SkillEvolveState {
        val frame: Bitmap = frameBitmap ?: return SkillEvolveState.NONE
        val band: Bitmap =
            game.imageUtils.createSafeBitmap(frame, evolveRibbonBand(entry.bbox, frame.width, frame.height), "evolveRibbon_${entry.index}")
                ?: return SkillEvolveState.NONE
        return try {
            when {
                LabelSkillReadyToEvolve.findImageWithBitmap(game.imageUtils, sourceBitmap = band) != null -> SkillEvolveState.READY
                LabelSkillEvolvable.findImageWithBitmap(game.imageUtils, sourceBitmap = band) != null -> SkillEvolveState.EVOLVABLE
                else -> SkillEvolveState.NONE
            }
        } finally {
            if (band !== frame) band.recycle()
        }
    }

    /**
     * Processes a single entry detected by the [ScrollList].
     *
     * This function locates the [ButtonSkillUp] or [IconObtainedPill] within the entry's [Bitmap]
     * to refine the bounding box and extract the skill's details.
     *
     * @param entry The [ScrollListEntry] object containing the detected entry's [Bitmap] and bounding box.
     * @param cachedTitle Optional pre-detected title to avoid redundant OCR.
     * @param readEvolveRibbon Whether to scan the frame band above this row for an evolve ribbon.
     * @return The [ScrollEntryOutcome] describing whether the row decoded, was ignored as obtained, or failed.
     */
    private fun onScrollListEntry(
        entry: ScrollListEntry,
        cachedTitle: String? = null,
        cachedCanonicalTitle: String? = null,
        readEvolveRibbon: Boolean = false,
        preReadEvolveState: SkillEvolveState? = null,
    ): ScrollEntryOutcome {
        // Search for the Skill Up (+) button first; only probe ObtainedPill when (+) is absent
        // because isObtainedOnlySkillRow is always false whenever Skill Up is present.
        val skillUpLoc: Point? = ButtonSkillUp.findImageWithBitmap(game.imageUtils, sourceBitmap = entry.bitmap)
        val obtainedPillLoc: Point? =
            if (skillUpLoc == null) IconObtainedPill.findImageWithBitmap(game.imageUtils, sourceBitmap = entry.bitmap) else null
        val resolvedCachedCanonical: String? =
            cachedCanonicalTitle ?: cachedTitle?.let { game.skillDatabase.checkSkillName(it, fuzzySearch = true) }

        // If neither is found, the entry bitmap is likely invalid or misaligned.
        if (skillUpLoc == null && obtainedPillLoc == null) {
            MessageLog.e(TAG, "[ERROR] onScrollListEntry:: Could not find SkillUp or ObtainedPill in bitmap for entry #${entry.index}.")
            if (game.debugMode) {
                game.imageUtils.saveBitmap(entry.bitmap, "SkillList_${entry.index}")
            }
            return ScrollEntryOutcome.Failed(resolvedCachedCanonical, hasSkillUp = false)
        }

        val bIsObtained: Boolean = isObtainedOnlySkillRow(hasSkillUp = skillUpLoc != null, hasObtainedPill = obtainedPillLoc != null)
        // Get the local coordinates relative to the entry's own bitmap.
        val localPoint: Point = skillUpLoc ?: obtainedPillLoc ?: throw IllegalStateException("onScrollListEntry:: SkillUp and ObtainedPill locations are both null.")

        // Refine the bounding box for the skill info region.
        // We use known offsets from the detected button/icon locations to crop precisely.
        val bboxSkillBox =
            if (bIsObtained) {
                BoundingBox(
                    x = (localPoint.x - (CanonicalScreen.width * 0.77)).toInt(),
                    y = (localPoint.y - (CanonicalScreen.height * 0.0599)).toInt(),
                    w = (CanonicalScreen.width * 0.91).toInt(),
                    h = (CanonicalScreen.height * 0.12).toInt(),
                )
            } else {
                skillRowBox(localPoint)
            }

        // Crop the refined skill box for analysis.
        val croppedSkillBox = game.imageUtils.createSafeBitmap(entry.bitmap, bboxSkillBox, "bboxSkillBox_${entry.index}")
        if (croppedSkillBox == null) {
            MessageLog.e(TAG, "[ERROR] onScrollListEntry:: createSafeBitmap for skillBoxBitmap returned null.")
            return if (bIsObtained) ScrollEntryOutcome.IgnoredObtained(resolvedCachedCanonical) else ScrollEntryOutcome.Failed(resolvedCachedCanonical, hasSkillUp = skillUpLoc != null)
        }
        if (game.debugMode) {
            game.imageUtils.saveBitmap(croppedSkillBox, filename = "bboxSkillBox_${entry.index}")
        }

        // Read the evolve ribbon BEFORE analyzing the row so a ribbon-corrupted raw title cannot
        // impersonate a white skill and bypass gold-tier anchored re-OCR.
        val detectedEvolveState: SkillEvolveState =
            preReadEvolveState ?: if (readEvolveRibbon) readEvolveState(entry) else SkillEvolveState.NONE

        // Analyze the entry to extract name, price, and status.
        val skillListEntry: SkillListEntry? =
            analyzeSkillListEntry(croppedSkillBox, bIsObtained, "${entry.index}", cachedTitle, resolvedCachedCanonical, detectedEvolveState)
        if (skillListEntry == null) {
            MessageLog.e(TAG, "[ERROR] onScrollListEntry:: (${entry.index}) analysis returned null SkillListEntry.")
            val resolvedCanonical = lastAnalyzedSkillName ?: resolvedCachedCanonical
            return if (bIsObtained) ScrollEntryOutcome.IgnoredObtained(resolvedCanonical) else ScrollEntryOutcome.Failed(resolvedCanonical, hasSkillUp = skillUpLoc != null)
        }

        if (readEvolveRibbon && skillListEntry.skillData.bIsGold) {
            skillListEntry.evolveState = detectedEvolveState
            if (skillListEntry.evolveState == SkillEvolveState.READY) {
                MessageLog.i(TAG, "[SKILLS] Ready to evolve: ${skillListEntry.name} (${skillListEntry.screenPrice} SP)")
            }
        }

        // Translate the local bitmap point back to global screen space coordinates.
        val point = Point(localPoint.x + entry.bbox.x, localPoint.y + entry.bbox.y)

        return ScrollEntryOutcome.Decoded(skillListEntry, point, lastAnalyzedSkillName ?: resolvedCachedCanonical)
    }

    /**
     * Parses the entire skill list on the screen to detect all available entries.
     *
     * This function uses a [ScrollList] to iterate through the UI, extracting titles
     * and prices for each visible skill.
     *
     * @param bUseMockData If True, returns predefined mock skill data instead of scanning the screen.
     * @param scanHistory Optional career-scoped history of unnamed failures across complete planning scans.
     * @param targetSkillNames Optional buy-pass target skill names; when provided, rows whose resolved title
     *   and entire upgrade chain are disjoint from [targetSkillNames] skip button/price OCR completely.
     * @param onSkippedNonTarget Optional callback invoked for each non-target row skipped during a buy pass;
     *   return `true` to stop the pass early (e.g. when no remaining target fits the live SP budget).
     * @param onEntry Optional callback fired for each detected entry during the scan.
     * @return A mapping of all detected skill names to their [SkillListEntry] objects.
     */
    internal fun parseSkillListEntries(
        bUseMockData: Boolean = false,
        scanHistory: SkillScanUnnamedHistory? = null,
        targetSkillNames: Set<String>? = null,
        onSkippedNonTarget: (() -> Boolean)? = null,
        onEntry: OnEntryDetectedCallback? = null,
    ): Map<String, SkillListEntry> {
        if (bUseMockData) {
            Log.d(TAG, "[DEBUG] parseSkillListEntries:: Using mock skill list entries.")
            return parseMockSkillListEntries()
        }

        lastScanTermination = ScanTermination.FAILED
        lastScanSkippedRowCount = 0
        lastScanWaivedUnnamedRow = null

        // Wait briefly for the list frame to finish animating in before giving up on bounds detection.
        val list: ScrollList? =
            awaitSkillListReady(
                create = { ScrollList.create(game) },
                waitBetween = {
                    MessageLog.w(TAG, "[SKILLS] parseSkillListEntries:: ScrollList bounds not ready yet; waiting before retry.")
                    game.wait(SKILL_LIST_LOAD_RETRY_DELAY_S, skipWaitingForLoading = true)
                },
            )
        if (list == null) {
            MessageLog.e(TAG, "[ERROR] parseSkillListEntries:: Failed to instantiate ScrollList.")
            return emptyMap()
        }

        // Cache raw OCR titles and their canonical DB resolutions for this scan so fuzzy matching
        // runs at most once per distinct OCR string across overlap checks and row decoding.
        val skillTitleMap = mutableMapOf<Int, String>()
        val canonicalTitleCache = HashMap<String, String?>()
        fun resolveCanonicalTitle(rawTitle: String?): String? {
            if (rawTitle == null) return null
            return if (canonicalTitleCache.containsKey(rawTitle)) {
                canonicalTitleCache[rawTitle]
            } else {
                game.skillDatabase.checkSkillName(rawTitle, fuzzySearch = true).also { canonicalTitleCache[rawTitle] = it }
            }
        }
        val retriedOverlapIndices = mutableSetOf<Int>()
        val rowTracker = SkillScanRowTracker()
        val targetHasGoldSkill: Boolean =
            targetSkillNames?.any { name ->
                val e = entries[name]
                e?.skillData?.bIsGold == true || e?.evolveState != SkillEvolveState.NONE
            } == true
        try {
            list.process(
                maxTimeMs = scanBudgetMs,
                entryComponent = ButtonSkillUp,
                bForceComponentDetection = false,
                logDiagnostics = scanBudgetMs >= CAREER_END_SCAN_BUDGET_MS && onEntry == null,
                keyExtractor = { entry ->
                    val title = getSkillListEntryTitle(entry.bitmap)
                    if (title != null) skillTitleMap[entry.index] = title
                    title
                },
                shouldRetryOverlap = { entry, rawKey ->
                    val cleanRawKey = rawKey.takeUnless { it.startsWith("UNKNOWN_") }
                    val canonical = resolveCanonicalTitle(cleanRawKey)
                    if (rowTracker.shouldRetryOverlap(cleanRawKey, canonical)) {
                        retriedOverlapIndices.add(entry.index)
                        true
                    } else {
                        rowTracker.recordOverlapAnchor(canonical, cleanRawKey)
                        false
                    }
                },
                onFrameStart = { bitmap -> frameBitmap = bitmap },
                onFrameEnd = { rowTracker.endFrame() },
            ) { _, entry: ScrollListEntry ->
                // Process each entry bitmap found by the ScrollList.
                val cachedTitle: String? = skillTitleMap[entry.index]
                val cachedCanonical: String? = resolveCanonicalTitle(cachedTitle)
                val isOverlapRetry: Boolean = retriedOverlapIndices.remove(entry.index)
                var pass2EvolveState: SkillEvolveState? = null
                if (targetSkillNames != null &&
                    !isRowRelevantToBuyTargets(cachedCanonical, targetSkillNames) { entries[it]?.getVersionNames() ?: emptyList() }
                ) {
                    // When a buy pass targets any gold/evolve-capable skill, check for an evolve
                    // ribbon before skipping a non-target row so a ribbon-corrupted raw title
                    // cannot hide a planned evolved skill during purchase.
                    val ribbon = if (targetHasGoldSkill) readEvolveState(entry) else SkillEvolveState.NONE
                    if (ribbon == SkillEvolveState.NONE) {
                        rowTracker.record(
                            cachedTitle = cachedCanonical,
                            decodedName = cachedCanonical,
                            isObtained = entries[cachedCanonical]?.bIsObtained == true,
                            rawKey = cachedTitle,
                            isOverlapRetry = isOverlapRetry,
                        )
                        return@process onSkippedNonTarget?.invoke() ?: false
                    }
                    pass2EvolveState = ribbon
                }
                when (
                    val outcome =
                        onScrollListEntry(
                            entry = entry,
                            cachedTitle = cachedTitle,
                            cachedCanonicalTitle = cachedCanonical,
                            readEvolveRibbon = onEntry == null,
                            preReadEvolveState = pass2EvolveState,
                        )
                ) {
                    is ScrollEntryOutcome.Decoded -> {
                        rowTracker.record(
                            cachedTitle = outcome.preUpgradeName,
                            decodedName = outcome.entry.name,
                            isObtained = outcome.entry.bIsObtained,
                            rawKey = cachedTitle,
                            isOverlapRetry = isOverlapRetry,
                        )
                        if (onEntry != null) onEntry.onEntryDetected(this, outcome.entry, outcome.point) else false
                    }
                    is ScrollEntryOutcome.IgnoredObtained -> {
                        rowTracker.record(
                            cachedTitle = outcome.canonicalTitle,
                            decodedName = null,
                            isObtained = true,
                            rawKey = cachedTitle,
                            isOverlapRetry = isOverlapRetry,
                        )
                        false
                    }
                    is ScrollEntryOutcome.Failed -> {
                        rowTracker.record(
                            cachedTitle = outcome.canonicalTitle,
                            decodedName = null,
                            isObtained = false,
                            rawKey = cachedTitle,
                            isOverlapRetry = isOverlapRetry,
                            hasSkillUp = outcome.hasSkillUp,
                        )
                        false
                    }
                }
            }
        } finally {
            frameBitmap = null
        }
        rowTracker.endFrame()
        lastScanTermination = list.lastTermination
        val priorConsistent = scanHistory?.priorConsistentUnnamedRows ?: emptySet()
        val waiverCandidate = rowTracker.waiverCandidateUnnamedRow(lastScanTermination)
        val waivedRow = rowTracker.persistentWaivedUnnamedRow(lastScanTermination, priorConsistent)
        lastScanWaivedUnnamedRow = waivedRow
        lastScanSkippedRowCount = rowTracker.effectiveUnresolvedCount(lastScanTermination, priorConsistent)

        for (pos in rowTracker.ignoredObtainedPositions) {
            if (scanHistory?.shouldLogObtainedPosition(pos) == true) {
                MessageLog.i(TAG, "[SKILLS] Ignoring unreadable already-obtained skill row at list position $pos.")
            }
        }
        if (scanHistory != null && waiverCandidate != null) {
            MessageLog.i(TAG, formatWaiverCandidateLog(waiverCandidate, waived = waivedRow != null))
        }
        if (waivedRow != null && scanHistory?.shouldLogPersistentRow(waivedRow) == true) {
            val leftDesc = waivedRow.leftAnchor ?: "top"
            val rightDesc = waivedRow.rightAnchor ?: "bottom"
            MessageLog.i(
                TAG,
                "[SKILLS] Waiving persistent unreadable skill row at list position ${waivedRow.listPosition} (neighbours: left=$leftDesc, right=$rightDesc); skill points may stay unspent.",
            )
        }
        if (lastScanTermination.isComplete()) {
            scanHistory?.recordCompleteScan(rowTracker.decodedCount, rowTracker.unresolvedUnnamedRows)
        }

        MessageLog.i(
            TAG,
            "[SKILLS] Skill list scan finished: termination=$lastScanTermination, skippedRows=$lastScanSkippedRowCount, budget=${scanBudgetMs}ms, entries=${entries.count { !it.value.bIsVirtual }}.",
        )

        return entries
    }

    /** Read-only check for the [SkillList] screen without dismissing dialogs. */
    fun isSkillListScreenVisible(bitmap: Bitmap? = null): Boolean {
        val srcBitmap: Bitmap = bitmap ?: game.imageUtils.getSourceBitmap()

        // Full Stats button stays at the global confidence threshold so the dual check still rejects
        // unrelated screens. The Skill Points label can match below threshold across its yellow-green
        // vs teal/mint variants, so use a lowered threshold and try the v2 (teal) template too.
        val labelConfidence = 0.60
        val labelMatched =
            LabelSkillListScreenSkillPoints.check(game.imageUtils, sourceBitmap = srcBitmap, confidence = labelConfidence) ||
                LabelSkillListScreenSkillPointsV2.check(game.imageUtils, sourceBitmap = srcBitmap, confidence = labelConfidence)
        return ButtonSkillListFullStats.check(game.imageUtils, sourceBitmap = srcBitmap) && labelMatched
    }

    /**
     * Checks whether the current screen is the [SkillList] screen.
     *
     * @param bitmap Optional [Bitmap] used for detection. If null, a screenshot is taken.
     * @return True if on the [SkillList] screen, False otherwise.
     */
    fun checkSkillListScreen(bitmap: Bitmap? = null): Boolean {
        val srcBitmap: Bitmap = bitmap ?: game.imageUtils.getSourceBitmap()

        if (isSkillListScreenVisible(srcBitmap)) {
            return true
        }

        // Try to handle any blocking dialogs that might be active on this screen.
        if (campaign.handleDialogs() !is DialogHandlerResult.Handled) {
            return false
        }

        // Re-check if we are at the SkillList screen after handling dialogs.
        return isSkillListScreenVisible(game.imageUtils.getSourceBitmap())
    }

    /**
     * Checks whether the current screen is the [SkillList] screen at the end of career completion.
     *
     * This screen looks identical but might lack certain UI buttons like the message log.
     *
     * @param bitmap Optional [Bitmap] used for detection. If null, a screenshot is taken.
     * @return True if on the career completion [SkillList] screen, False otherwise.
     */
    fun checkCareerCompleteSkillListScreen(bitmap: Bitmap? = null): Boolean {
        val srcBitmap: Bitmap = bitmap ?: game.imageUtils.getSourceBitmap()
        return (!ButtonLog.check(game.imageUtils, sourceBitmap = srcBitmap) && checkSkillListScreen(srcBitmap))
    }

    /**
     * Executes the purchase of a skill: taps the Skill Up (+) button, verifies the tap registered,
     * and only then commits it and decrements the committed-spend budget.
     *
     * Verification uses the global Skill Points drop ([detectSkillPoints]); [tapUntilBought] decides
     * when a tap may be repeated. The budget ([skillPoints]) tracks
     * committed spend and decrements per verified buy regardless of whether the on-screen total moves
     * on selection or only at Confirm; the true post-Confirm SP is reconciled separately after Confirm.
     *
     * @param name The name of the skill to purchase.
     * @param skillUpButtonLocation The screen location where the [ButtonSkillUp] was detected.
     * @return What the verified purchase paid for: the skill, plus its next tier if that was bought with it. Null if not found,
     *   unaffordable, the row has no (+), or no buy could be verified.
     */
    fun buySkill(name: String, skillUpButtonLocation: Point): List<SkillCharge>? {
        val entry: SkillListEntry? = entries[name]
        if (entry == null) {
            MessageLog.w(TAG, "[WARN] buySkill:: Skill \"$name\" not found in initialized entries mapping.")
            return null
        }

        // Affordability is checked against the committed-spend budget (decremented per verified buy below).
        if (entry.screenPrice > skillPoints) {
            MessageLog.w(TAG, "[WARN] buySkill:: Insufficient skill points (${skillPoints}pt) to buy \"$name\" (${entry.screenPrice}pt).")
            return null
        }

        val spBefore: Int = skillPoints

        // Verify the tap via the Skill Points drop. The per-skill "−" selected-state was dropped as a
        // signal: it is always present on a skill row, so it false-positives (it masked a genuinely
        // missed tap on the career-end screen while SP stayed put).
        // NB: detectSkillPoints() also mutates skillPoints as a side effect, so we set the budget
        // explicitly on every exit path below to keep it tracking committed spend.
        //
        // Correct the (+) tap target first: the per-entry card crop used to compute
        // skillUpButtonLocation can clip the bottom of the (+) on the v1.22.0 career-end "Learn"
        // layout, shifting the in-crop template match upward so the computed point lands ~34px above
        // the real button and the tap registers nothing. Re-find the (+) on the full screen within
        // this row's narrow Y band - where the button is unclipped - and tap its true center.
        val tapTarget: Point = relocateSkillUpButton(name, skillUpButtonLocation) ?: return null
        // A buy landing on exactly 0 leaves no readable digit, so the row's (+) vanishing is the fallback signal.
        val zeroLandingCheckable: Boolean = entry.screenPrice == spBefore && isSkillUpButtonAt(tapTarget)

        val result: BuyTapResult =
            tapUntilBought(spBefore, entry.screenPrice, tap = { entry.buy(tapTarget) }) {
                game.wait(BUY_TAP_LOOK_DELAY_S, skipWaitingForLoading = true)
                val frame: Bitmap = game.imageUtils.getSourceBitmap()
                BuyTapLook(
                    points = detectSkillPoints(frame),
                    skillUpVisible = { !zeroLandingCheckable || isSkillUpButtonAt(tapTarget, frame) },
                    rowStillPlanned = { isRowStillPlanned(entry, tapTarget, frame) },
                )
            }
        if (result !is BuyTapResult.Bought) {
            skillPoints = spBefore // no verified buy -> budget unchanged
            deadTapSkills.add(name)
            val reason: String =
                if (result is BuyTapResult.Missed) {
                    "did NOT register after repeated attempts: Skill Points did not drop"
                } else {
                    "could not be checked, so it was not repeated: Skill Points or the row could not be read as unchanged"
                }
            MessageLog.e(
                TAG,
                "[ERROR] buySkill:: \"$name\" tap at (${tapTarget.x.toInt()}, ${tapTarget.y.toInt()}) $reason ($spBefore -> ${result.pointsRead ?: "unreadable"}). " +
                    "NOT counted as bought; excluded from re-planning this session. " +
                    "Last Skill Points OCR: \"${sanitizeOcrExcerpt(lastSkillPointsOcrText)}\".",
            )
            return null
        }
        return commitVerifiedBuy(entry, spBefore, result)
    }

    /** Marks what a verified buy of [entry] really bought as owned and sets the budget. A charge for two tiers owns both. */
    internal fun commitVerifiedBuy(entry: SkillListEntry, spBefore: Int, bought: BuyTapResult.Bought): List<SkillCharge> {
        val name: String = entry.name
        val plannedPrice: Int = entry.screenPrice
        val spAfter: Int? = bought.pointsRead
        val spent: Int? = spAfter?.let { spBefore - it }
        val nextTier: SkillListEntry? =
            entry.next?.takeIf { entry.bIsInPlace && it.bIsInPlace && !it.bIsObtained && spent != null && nextTierAlsoCharged(spent, plannedPrice, it.screenPrice) }
        // Reconcile the budget with the screen: the parsed price can drift from the actual
        // charge as discount tiers shift with accumulated purchases, which once made the committed
        // tracker refuse an affordable skill (tracker at 42, screen at 55).
        skillPoints = if (nextTier != null && spAfter != null) spAfter else bought.balance
        entry.markObtained()
        nextTier?.markObtained()
        val highest: SkillListEntry = nextTier ?: entry
        ownedThisSession += namesCoveredByVerifiedBuy(highest.name, { entries[it]?.skillData?.bIsGold == true }) { entries[it]?.prev?.name }
        if (spAfter == null) {
            MessageLog.i(TAG, "[SKILLS] buySkill:: \"$name\" spent the whole balance: Skill Points unreadable and its (+) is gone or disabled, so counted as bought with 0 left.")
        }

        if (nextTier != null) {
            MessageLog.w(TAG, "[WARN] buySkill:: Buying \"$name\" also bought its next tier \"${nextTier.name}\": $spent Skill Points spent instead of $plannedPrice. Both count as owned.")
        } else if (spent != null && spent != plannedPrice) {
            MessageLog.d(
                TAG,
                "[DEBUG] buySkill:: \"$name\" screen SP moved $spent vs expected $plannedPrice " +
                    "(discount/OCR drift; committed-spend used for budget).",
            )
        }
        MessageLog.i(
            TAG,
            "[INFO] Verified buy \"$name\": committed SP $spBefore -> $skillPoints (screen reads ${spAfter ?: "unreadable"}).",
        )
        val total: Int = spBefore - skillPoints
        return if (nextTier == null) listOf(SkillCharge(entry, total)) else listOf(SkillCharge(entry, plannedPrice), SkillCharge(nextTier, total - plannedPrice))
    }

    /** Whether the row whose (+) sits at [skillUp] still offers [entry] in [frame]. A row that cannot be read is no proof. */
    private fun isRowStillPlanned(entry: SkillListEntry, skillUp: Point, frame: Bitmap): Boolean {
        val row: Bitmap = game.imageUtils.createSafeBitmap(frame, skillRowBox(skillUp), "buyTapRow") ?: return false
        val price: Int = getSkillListEntryPrice(row, "buyTapRow") ?: return false
        val title: String = getSkillListEntryTitle(row, "buyTapRow") ?: return false
        return rowOffersPlannedTier(entry.name, entry.screenPrice, title, game.skillDatabase.checkSkillName(title, fuzzySearch = true), price)
    }

    /**
     * Re-locates the Skill Up (+) button on the full screen near a computed tap point.
     *
     * The per-entry card crop used to derive the tap point can clip the (+) button on the v1.22.0
     * career-end "Learn" layout, shifting the in-crop template match upward so the tap lands above
     * the button. A full-screen template match within a narrow Y band around the computed point
     * recovers the button's true center (the (+) is unclipped in full context).
     *
     * @param name The skill on this row; recorded as dead-tapped when the band holds no (+).
     * @param computed The tap point computed from the entry crop.
     * @return The full-screen-detected (+) center nearest [computed], or null if none found.
     */
    private fun relocateSkillUpButton(name: String, computed: Point): Point? {
        val bandTop: Int = (computed.y - 50).toInt().coerceAtLeast(0)
        val band: IntArray = intArrayOf(0, bandTop, CanonicalScreen.width, 100)
        val nearest: Point =
            skillUpTapTargetOrSkip(name, ButtonSkillUp.findAll(game.imageUtils, region = band), computed, deadTapSkills) { MessageLog.w(TAG, it) }
                ?: return null
        if (kotlin.math.abs(nearest.y - computed.y) > 2.0) {
            MessageLog.v(
                TAG,
                "[SKILLS] relocateSkillUpButton:: corrected (+) tap from (${computed.x.toInt()},${computed.y.toInt()}) to (${nearest.x.toInt()},${nearest.y.toInt()}).",
            )
        }
        return nearest
    }

    /**
     * True while an enabled (+) sits within a tight band around [point]; a wider band could catch a neighbouring row's button.
     * A greyed (+) still matches the template, and after a buy that spends the whole balance the row's (+) may stay greyed rather than vanish.
     */
    private fun isSkillUpButtonAt(point: Point, frame: Bitmap? = null): Boolean {
        val region: IntArray = intArrayOf((point.x - 60).toInt().coerceAtLeast(0), (point.y - 30).toInt().coerceAtLeast(0), 120, 60)
        return ButtonSkillUp.findAll(game.imageUtils, region = region, sourceBitmap = frame, ignoreDisabled = true).isNotEmpty()
    }

    /**
     * Resets the in-memory "obtained" state set during plan simulation, effectively "selling" any
     * unconfirmed purchases. Pure model operation - no taps are issued.
     *
     * @param preserve Skill names whose obtained state is screen-confirmed (Obtained pill detected
     *   during the read pass) and must NOT be reset - clearing them corrupts upgrade-chain pricing
     *   and ownership reads when re-entering the career-end skill screen. Names verified-bought this session, with the
     *   lower versions they completed, are always kept.
     */
    fun sellAllSkills(preserve: Set<String> = emptySet()) {
        val protectedNames: Set<String> = preserve + ownedThisSession
        for ((name, entry) in getObtainedSkills()) {
            if (name !in preserve && name !in ownedThisSession) {
                entry.sell(protectedNames)
            }
        }
    }

    /**
     * Retrieves all skills known to the bot.
     *
     * This includes skills that are currently available in the UI as well as virtual skills
     * (not yet detected but known to exist in the database).
     *
     * @return A mapping of skill names to [SkillListEntry] objects.
     */
    fun getAllSkills(): Map<String, SkillListEntry> {
        return entries
    }

    /**
     * Retrieves all skills that are currently available for purchase in the skill list.
     *
     * @return A mapping of available skill names to [SkillListEntry] objects.
     */
    fun getAvailableSkills(): Map<String, SkillListEntry> {
        return entries.filterValues { it.bIsAvailable }
    }

    /**
     * Retrieves all virtual skills (skills not currently present in the UI list).
     *
     * @return A mapping of virtual skill names to [SkillListEntry] objects.
     */
    fun getVirtualSkills(): Map<String, SkillListEntry> {
        return getUnobtainedSkills(includeVirtual = true).filterValues { it.bIsVirtual }
    }

    /**
     * Retrieves all skills that have been successfully purchased.
     *
     * @return A mapping of obtained skill names to [SkillListEntry] objects.
     */
    fun getObtainedSkills(): Map<String, SkillListEntry> {
        return getAllSkills().filterValues { it.bIsObtained }
    }

    /**
     * Retrieves all skills that have not yet been purchased.
     *
     * @param includeVirtual Whether to include virtual skills in the results.
     * @return A mapping of unobtained skill names to [SkillListEntry] objects.
     */
    fun getUnobtainedSkills(includeVirtual: Boolean = false): Map<String, SkillListEntry> {
        val src: Map<String, SkillListEntry> = if (includeVirtual) getAllSkills() else getAvailableSkills()
        return src.filterValues { !it.bIsObtained }
    }

    /**
     * Retrieves all negative (purple) skills.
     *
     * @param includeVirtual Whether to include virtual skills in the results.
     * @return A mapping of negative skill names to [SkillListEntry] objects.
     */
    fun getNegativeSkills(includeVirtual: Boolean = false): Map<String, SkillListEntry> {
        val src: Map<String, SkillListEntry> = if (includeVirtual) getAllSkills() else getAvailableSkills()
        return src.filterValues { it.bIsNegative }
    }

    /**
     * Retrieves all inherited unique skills.
     *
     * @param includeVirtual Whether to include virtual skills in the results.
     * @return A mapping of inherited unique skill names to [SkillListEntry] objects.
     */
    fun getInheritedUniqueSkills(includeVirtual: Boolean = false): Map<String, SkillListEntry> {
        val src: Map<String, SkillListEntry> = if (includeVirtual) getAllSkills() else getAvailableSkills()
        return src.filterValues { it.bIsInheritedUnique }
    }

    /**
     * Retrieves all skills restricted to a specific [RunningStyle].
     *
     * @param runningStyle The optional [RunningStyle] to filter by. If null, returns all skills with ANY running style restricted.
     * @param includeVirtual Whether to include virtual skills in the results.
     * @return A mapping of running style restricted skill names to [SkillListEntry] objects.
     */
    fun getRunningStyleSkills(runningStyle: RunningStyle? = null, includeVirtual: Boolean = false): Map<String, SkillListEntry> {
        val src: Map<String, SkillListEntry> = if (includeVirtual) getAllSkills() else getAvailableSkills()
        // If null, then we want to return all skills that have any running style.
        if (runningStyle == null) {
            return src.filterValues { it.runningStyle != null }
        }
        return src.filterValues { it.runningStyle == runningStyle }
    }

    /**
     * Retrieves all skills restricted to a specific [TrackDistance].
     *
     * @param trackDistance The optional [TrackDistance] to filter by. If null, returns all skills with ANY track distance restricted.
     * @param includeVirtual Whether to include virtual skills in the results.
     * @return A mapping of track distance restricted skill names to [SkillListEntry] objects.
     */
    fun getTrackDistanceSkills(trackDistance: TrackDistance? = null, includeVirtual: Boolean = false): Map<String, SkillListEntry> {
        val src: Map<String, SkillListEntry> = if (includeVirtual) getAllSkills() else getAvailableSkills()
        // If null, then we want to return all skills that have any track distance.
        if (trackDistance == null) {
            return src.filterValues { it.trackDistance != null }
        }
        return src.filterValues { it.trackDistance == trackDistance }
    }

    /**
     * Retrieves all skills restricted to a specific [TrackSurface].
     *
     * @param trackSurface The optional [TrackSurface] to filter by. If null, returns all skills with ANY track surface restricted.
     * @param includeVirtual Whether to include virtual skills in the results.
     * @return A mapping of track surface restricted skill names to [SkillListEntry] objects.
     */
    fun getTrackSurfaceSkills(trackSurface: TrackSurface? = null, includeVirtual: Boolean = false): Map<String, SkillListEntry> {
        val src: Map<String, SkillListEntry> = if (includeVirtual) getAllSkills() else getAvailableSkills()
        // If null, then we want to return all skills that have any track surface.
        if (trackSurface == null) {
            return src.filterValues { it.trackSurface != null }
        }
        return src.filterValues { it.trackSurface == trackSurface }
    }

    /**
     * Retrieves all available skills along with their potential virtual upgrades.
     *
     * This expands the available skill list to include virtual entries that represent legitimate
     * next-steps in the upgrade chain for available skills.
     *
     * @return A mapping of skill names to [SkillListEntry] objects.
     */
    fun getAvailableSkillsWithVirtualUpgrades(): Map<String, SkillListEntry> {
        val result: MutableMap<String, SkillListEntry> = getAvailableSkills().toMutableMap()
        val entriesToAdd: MutableMap<String, SkillListEntry> = mutableMapOf()

        for (entry in result.values) {
            val upgrades: List<SkillListEntry> = entry.getUpgrades()
            for (upgrade in upgrades) {
                entriesToAdd[upgrade.name] = upgrade
            }
        }
        return result + entriesToAdd
    }

    /**
     * Retrieves a single [SkillListEntry] by its name.
     *
     * @param name The name of the skill to look up.
     * @return The [SkillListEntry] if found, otherwise null.
     */
    fun getEntry(name: String): SkillListEntry? {
        val result: SkillListEntry? = entries[name]
        if (result == null) {
            MessageLog.w(TAG, "[WARN] getEntry:: No entry found for \"$name\".")
        }
        return result
    }

    /**
     * Prints the details of all skills currently in the list to the [MessageLog].
     *
     * @param skillListEntries Optional custom mapping to print. If null, defaults to available skills.
     * @param verbose If True, prints comprehensive entry details. Otherwise, only names and prices.
     */
    fun printSkillListEntries(skillListEntries: Map<String, SkillListEntry>? = null, verbose: Boolean = false) {
        val entriesToPrint: Map<String, SkillListEntry> = skillListEntries ?: getAvailableSkills()
        MessageLog.v(TAG, "============== Skill List Entries =============")
        for ((name, entry) in entriesToPrint) {
            val entryString: String =
                if (verbose) {
                    "$entry"
                } else {
                    val virtualFlag: String = if (entry.bIsVirtual) " (virtual)" else ""
                    "${entry.price}$virtualFlag"
                }
            MessageLog.v(TAG, "\t$name: $entryString")
        }
        MessageLog.v(TAG, "===============================================")
    }
}

/**
 * True when the Learn screen's Confirm pill is darkened, which the game does only while no skill is selected. The
 * Reset pill must still be white, so a dimmed screen does not count. Points are the two labels' centres.
 *
 * Measured on 1080 px wide MuMu frames: green 118-137 dark, 190-220 with a pick; Reset 231 or more in every channel.
 */
internal fun isSkillListSelectionEmpty(sampler: SparkPixelSampler, width: Int, height: Int, confirmX: Int, confirmY: Int, resetX: Int, resetY: Int): Boolean {
    val scale = width / 1080.0

    fun allAround(centreX: Int, centreY: Int, offsets: List<Int>, matches: (Int) -> Boolean): Boolean =
        offsets.all { dx ->
            listOf(-24, 0, 24).all { dy ->
                val x = centreX + (dx * scale).roundToInt()
                val y = centreY + (dy * scale).roundToInt()
                x in 0 until width && y in 0 until height && matches(sampler.argb(x, y))
            }
        }

    return allAround(confirmX, confirmY, listOf(-180, -150, -120, 120, 150, 180)) { green(it) in 90..165 && green(it) > red(it) && green(it) - blue(it) >= 50 } &&
        allAround(resetX, resetY, listOf(-95, -80, 80, 95)) { minOf(red(it), green(it), blue(it)) >= 225 }
}

/**
 * Pure driver for [SkillList.confirmAndExit].
 * Never presses Back after a failed Confirm click (which would open the unsaved-picks discard prompt),
 * and treats any post-Back `skill_list_confirm_exit` dialog as an uncommitted failure.
 */
internal fun confirmAndExitSkillList(
    maxAttempts: Int = 3,
    clickConfirm: () -> Boolean,
    waitAfterConfirm: () -> Unit,
    drainDialogs: () -> List<String>,
    clickBack: () -> Boolean,
    waitAfterBack: () -> Unit,
    waitSettle: () -> Unit,
    isStillOnSkillList: () -> Boolean,
    onConfirmMissing: (Int) -> Unit = {},
    onUnsavedExitDialog: (Int) -> Unit = {},
    onRetry: (Int) -> Unit = {},
    onSucceeded: (Int) -> Unit = {},
    isStopped: () -> Boolean = { false },
    onServerCommitted: () -> Unit = {},
    onDialogSeen: () -> Unit = {},
    sawUnhandledOrVisibleDialog: () -> Boolean = { false },
    foregroundGeneration: () -> Long = { 0L },
    ownUiInFront: () -> Boolean = { false },
    isCleanSkillListWithoutDialog: () -> Boolean = { true },
    isNothingSelected: () -> Boolean = { false },
    onEmptySelectionConfirmed: () -> Unit = {},
): Boolean {
    var purchasesCommittedOnEarlierAttempt = false
    var anyConfirmMissedOrRejected = false
    var anyDialogSeen = false
    var anyForegroundInterrupted = false
    var cleanEmptyConfirmAttempts = 0
    for (attempt in 1..maxAttempts) {
        if (isStopped()) return false
        if (!purchasesCommittedOnEarlierAttempt) {
            val genBefore = foregroundGeneration()
            if (!clickConfirm()) {
                anyConfirmMissedOrRejected = true
                onConfirmMissing(attempt)
                waitAfterConfirm()
                continue
            }
            if (isStopped()) return false
            waitAfterConfirm()
            if (isStopped()) return false
            val fgChanged = ownUiInFront() || foregroundGeneration() != genBefore
            if (fgChanged) anyForegroundInterrupted = true
            val purchaseDialogs = drainDialogs()
            val dialogObserved = purchaseDialogs.isNotEmpty() || sawUnhandledOrVisibleDialog()
            if (dialogObserved) {
                anyDialogSeen = true
                onDialogSeen()
            }
            if (purchaseDialogs.contains("skills_learned")) {
                purchasesCommittedOnEarlierAttempt = true
                onServerCommitted()
            }
            if (isStopped()) return false
            if (!purchasesCommittedOnEarlierAttempt && !purchaseDialogs.contains("skill_list_confirmation")) {
                if (!dialogObserved && !fgChanged && isCleanSkillListWithoutDialog() && isNothingSelected()) {
                    cleanEmptyConfirmAttempts++
                }
                onRetry(attempt)
                continue
            }
        } else {
            drainDialogs()
            if (isStopped()) return false
        }

        if (isStopped()) return false
        val backClicked = clickBack()
        if (isStopped()) return false
        if (!backClicked) {
            onRetry(attempt)
            continue
        }
        waitAfterBack()
        if (isStopped()) return false
        val postBackDialogs = drainDialogs()
        if (postBackDialogs.isNotEmpty() || sawUnhandledOrVisibleDialog()) {
            anyDialogSeen = true
        }
        if (postBackDialogs.contains("skills_learned")) {
            onDialogSeen()
            purchasesCommittedOnEarlierAttempt = true
            onServerCommitted()
        }
        if (isStopped()) return false
        if (postBackDialogs.contains("skill_list_confirm_exit")) {
            onDialogSeen()
            onUnsavedExitDialog(attempt)
            return false
        }
        waitSettle()
        if (isStopped()) return false

        if (!isStillOnSkillList()) {
            waitSettle()
            if (isStopped()) return false
            if (!isStillOnSkillList()) {
                onSucceeded(attempt)
                return true
            }
        }
        onRetry(attempt)
    }
    if (!isStopped() &&
        !purchasesCommittedOnEarlierAttempt &&
        !anyDialogSeen &&
        !anyConfirmMissedOrRejected &&
        !anyForegroundInterrupted &&
        cleanEmptyConfirmAttempts == maxAttempts
    ) {
        onEmptySelectionConfirmed()
    }
    return false
}
