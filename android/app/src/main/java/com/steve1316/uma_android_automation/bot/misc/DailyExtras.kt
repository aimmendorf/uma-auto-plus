package com.steve1316.uma_android_automation.bot.misc

import android.graphics.Bitmap
import com.steve1316.automation_library.utils.MessageLog
import com.steve1316.automation_library.utils.SettingsHelper
import com.steve1316.uma_android_automation.MainActivity
import com.steve1316.uma_android_automation.bot.Game
import com.steve1316.uma_android_automation.bot.OwnUiForeground
import com.steve1316.uma_android_automation.components.ButtonBack
import com.steve1316.uma_android_automation.components.ButtonCancel
import com.steve1316.uma_android_automation.components.ButtonClose
import com.steve1316.uma_android_automation.components.ButtonClubItemRequest
import com.steve1316.uma_android_automation.components.ButtonCollectAll
import com.steve1316.uma_android_automation.components.ButtonConfirm
import com.steve1316.uma_android_automation.components.ButtonDailySales
import com.steve1316.uma_android_automation.components.ButtonDailySalesReset
import com.steve1316.uma_android_automation.components.ButtonExchange
import com.steve1316.uma_android_automation.components.ButtonHomeClub
import com.steve1316.uma_android_automation.components.ButtonHomePresents
import com.steve1316.uma_android_automation.components.ButtonHomeShop
import com.steve1316.uma_android_automation.components.ButtonHomeSpecialMissions
import com.steve1316.uma_android_automation.components.ButtonItemRequestSashTab
import com.steve1316.uma_android_automation.components.ButtonItemRequestShoesTab
import com.steve1316.uma_android_automation.components.ButtonMenuBarHomeSelected
import com.steve1316.uma_android_automation.components.ButtonOkDialog
import com.steve1316.uma_android_automation.components.ButtonSelectAll
import com.steve1316.uma_android_automation.components.ButtonSkip
import com.steve1316.uma_android_automation.components.ButtonSpecialMissionsTabDaily
import com.steve1316.uma_android_automation.components.ButtonSpecialMissionsTabMain
import com.steve1316.uma_android_automation.components.ButtonSpecialMissionsTabSpecial
import com.steve1316.uma_android_automation.components.ButtonSpecialMissionsTabTitles
import com.steve1316.uma_android_automation.components.ComponentInterface
import com.steve1316.uma_android_automation.components.DialogAgeConfirmation
import com.steve1316.uma_android_automation.components.DialogApplicationUpdated
import com.steve1316.uma_android_automation.components.DialogConfirmExchange
import com.steve1316.uma_android_automation.components.DialogDataUpdate
import com.steve1316.uma_android_automation.components.DialogExchangeComplete
import com.steve1316.uma_android_automation.components.DialogObjects
import com.steve1316.uma_android_automation.components.DialogObtainOutfit
import com.steve1316.uma_android_automation.components.DialogPurchaseCarats
import com.steve1316.uma_android_automation.components.DialogRewardsCollected
import com.steve1316.uma_android_automation.components.DialogUtils
import com.steve1316.uma_android_automation.components.LabelClubMenu
import com.steve1316.uma_android_automation.components.LabelConfirmRequestHeader
import com.steve1316.uma_android_automation.components.LabelDailySalesPrompt
import com.steve1316.uma_android_automation.components.LabelHomeShopDailyBadge
import com.steve1316.uma_android_automation.components.LabelItemRequestExpired
import com.steve1316.uma_android_automation.components.LabelItemRequestHeader
import com.steve1316.uma_android_automation.components.LabelItemRequestHeld
import com.steve1316.uma_android_automation.components.LabelItemRequestMaxDonations
import com.steve1316.uma_android_automation.components.LabelItemRequestNotice
import com.steve1316.uma_android_automation.components.LabelItemRequestSelectPrompt
import com.steve1316.uma_android_automation.components.LabelMissionsHeader
import com.steve1316.uma_android_automation.components.LabelPresentsHeader
import com.steve1316.uma_android_automation.components.LabelRewardsCollectedHeader
import com.steve1316.uma_android_automation.utils.ScreenBand
import com.steve1316.uma_android_automation.utils.editDistance
import com.steve1316.uma_android_automation.utils.gameY
import com.steve1316.uma_android_automation.utils.swipeCanonical
import org.opencv.core.Point

/** The Club item request picker offers only these: five shoes and the Winner's Sashes. */
object ClubRequestItems {
    const val LOWEST_HELD_SASH = "Lowest held Winner's Sash"

    val SHOES: List<String> = listOf("Sprint Racing Shoes", "Mile Racing Shoes", "Medium Racing Shoes", "Long Racing Shoes", "Dirt Racing Shoes")

    val SASHES: List<String> =
        listOf(
            "February S.",
            "Takamatsunomiya Kinen",
            "Osaka Hai",
            "Oka Sho",
            "Satsuki Sho",
            "Tenno Sho (Spring)",
            "NHK Mile C.",
            "Victoria Mile",
            "Japanese Oaks",
            "Japanese Derby",
            "Yasuda Kinen",
            "Takarazuka Kinen",
            "Sprinters S.",
            "Shuka Sho",
            "Kikuka Sho",
            "Tenno Sho (Autumn)",
            "Mile Ch.",
            "Queen Elizabeth II Cup",
            "Japan Cup",
            "Champions Cup",
            "Hanshin J.F.",
            "Asahi Hai F.S.",
            "Arima Kinen",
            "Hopeful S.",
            "Japan Dirt Derby",
            "JBC Sprint",
            "JBC Classic",
            "JBC Ladies' Classic",
            "Teio Sho",
            "Tokyo Daishoten",
            "Kawasaki Kinen",
            "Zen-Nippon Junior Yushun",
            "Kashiwa Kinen",
            "M.C. Nambu Hai",
        ).map { "$it Winner's Sash" }

    fun isShoes(item: String): Boolean = normalizeItemName(item).endsWith("racingshoes")
}

/** Lower-case letters and digits only, so OCR that drops punctuation or spaces still compares equal. */
internal fun normalizeItemName(name: String): String = name.lowercase().replace(Regex("[^a-z0-9]"), "")

/** ML Kit sometimes drops or confuses the Roman numeral II in Queen Elizabeth II Cup ("I", "Il", "IIl", "I1"). */
private val QUEEN_ELIZABETH_ROMAN_RE = Regex("^queenelizabeth[il1]{1,3}cup")

private val ITEM_ENDINGS = listOf("winnerssash", "racingshoes")

/** [read] is [wanted] with one letter of its shared ending misread ("Winne's Sash"); the race or distance part that tells items apart must be read in full. */
private fun endingMisread(read: String, wanted: String): Boolean {
    val ending = ITEM_ENDINGS.firstOrNull(wanted::endsWith) ?: return false
    val name = wanted.removeSuffix(ending)
    return read.startsWith(name) && editDistance(read.removePrefix(name), ending) <= 1
}

/**
 * Whether an OCR'd row title is [target]. Two dropped leading characters still match (a crop edge can cut a first letter),
 * but not a read that is also a front crop of three or more letters of another catalog name ("ka Sho" fits Oka, Shuka and Kikuka).
 * One misread letter in the shared "Winner's Sash" or "Racing Shoes" ending also matches.
 */
internal fun matchItemName(ocr: String, target: String): Boolean {
    val read = normalizeItemName(ocr).replaceFirst(QUEEN_ELIZABETH_ROMAN_RE, "queenelizabethiicup")
    val wanted = normalizeItemName(target)
    if (endingMisread(read, wanted)) return true
    if (read.isEmpty() || !wanted.endsWith(read) || wanted.length - read.length > 2) return false
    if (read == wanted) return true
    return (ClubRequestItems.SHOES + ClubRequestItems.SASHES).map(::normalizeItemName).none { it != wanted && it.endsWith(read) && it.length - read.length >= 3 }
}

/** The catalog name an OCR'd row title stands for, or null. A sash the catalog lacks (a game update) also reads as null and is left out of the read. */
internal fun itemNameFromTitle(ocr: String): String? = (ClubRequestItems.SHOES + ClubRequestItems.SASHES).firstOrNull { matchItemName(ocr, it) }

internal fun isSashName(item: String): Boolean = normalizeItemName(item).endsWith("winnerssash")

/** The "Held" count of a picker row: its digits, ignoring thousands separators, or null when no plausible number was read. */
internal fun parseHeldCount(ocr: String): Int? {
    val digits = ocr.filter(Char::isDigit)
    return if (digits.length in 1..6) digits.toInt() else null
}

/** One row of the item picker as read. */
internal data class PickerRow(val name: String, val held: Int?)

/** A full read of one picker tab; [complete] only when every catalog sash was read with a consistent count. [conflicts] holds the first count and the largest later count of each sash read with different ones. */
internal data class PickerScan(val rows: List<PickerRow>, val complete: Boolean, val endReached: Boolean = complete, val conflicts: Map<String, Pair<Int, Int>> = emptyMap())

/** The title and "Held" text of each row in view on one screenful, top to bottom. */
internal typealias PickerPage = List<Pair<String, String>>

/**
 * Merges screenfuls into one read. The end is two pages with nothing new. Complete means every catalog sash was read
 * with a count and no sash was read twice with different counts. An unreadable title or a page without overlap does not
 * matter once the whole catalog is in hand: a row that misreads on one screenful is read right on the next.
 */
internal fun mergePickerPages(pages: List<PickerPage>): PickerScan {
    val rows = mutableListOf<PickerRow>()
    val conflicts = linkedMapOf<String, Pair<Int, Int>>()
    var stalePages = 0
    for (page in pages) {
        var newRows = 0
        for ((title, heldText) in page) {
            val name = itemNameFromTitle(title) ?: continue
            val held = parseHeldCount(heldText)
            val seen = rows.indexOfFirst { it.name == name }
            when {
                seen < 0 -> {
                    rows += PickerRow(name, held)
                    newRows++
                }
                rows[seen].held == null -> rows[seen] = PickerRow(name, held)
                held != null && held != rows[seen].held -> conflicts[name] = rows[seen].held!! to maxOf(conflicts[name]?.second ?: held, held)
            }
        }
        stalePages = if (newRows == 0) stalePages + 1 else 0
    }
    return PickerScan(rows, complete = catalogRead(rows) && conflicts.isEmpty(), endReached = stalePages >= 2, conflicts = conflicts)
}

private fun catalogRead(rows: List<PickerRow>): Boolean = rows.map { it.name }.toSet() == ClubRequestItems.SASHES.toSet() && rows.all { it.held != null }

/** One debug line per screenful: its rows with counts, how many rows it shares with the page before, and any title that is no known item. */
internal fun pickerPageSummary(page: PickerPage, previous: PickerPage?): String {
    val names = page.map { (title, _) -> itemNameFromTitle(title) }
    val rows = page.zip(names).joinToString { (row, name) -> "${name?.removeSuffix(" Winner's Sash") ?: "?"}=${parseHeldCount(row.second) ?: "?"}" }
    val before = previous?.mapNotNull { (title, _) -> itemNameFromTitle(title) }.orEmpty().toSet()
    val unknown = page.zip(names).filter { it.second == null }.map { "\"${it.first.first}\"" }
    return "rows [$rows]" + (if (previous == null) "" else ", overlap ${names.count { it != null && it in before }}") + if (unknown.isEmpty()) "" else ", unknown ${unknown.joinToString()}"
}

/**
 * The sash with the fewest held, or null unless every row of a complete scan is a sash with a count.
 * A shoe row means the Sash tab tap missed. Ties keep the list's order.
 */
internal fun lowestHeldItem(scan: PickerScan): String? {
    if (!scan.complete || scan.rows.isEmpty() || scan.rows.any { it.held == null || !isSashName(it.name) }) return null
    return scan.rows.minByOrNull { it.held!! }?.name
}

/** Adds the readable counts of [items] on [page] to [found], keeping the larger when a row is seen twice. */
internal fun noteRereads(found: MutableMap<String, Int>, page: PickerPage, items: List<String>) {
    for ((title, heldText) in page) {
        val name = itemNameFromTitle(title)?.takeIf { it in items } ?: continue
        parseHeldCount(heldText)?.let { found.merge(name, it, ::maxOf) }
    }
}

/**
 * Reads each sash that showed different counts once more and keeps the largest of its reads: a count read too high can only
 * skip the sash, so the largest read never makes it the fewest. Null unless the rest of the catalog was read.
 */
private fun settleConflicts(scan: PickerScan, reread: (List<String>) -> Map<String, Int?>, lines: MutableList<String>): PickerScan? {
    if (!catalogRead(scan.rows)) return null
    val again = reread(scan.conflicts.keys.toList())
    val rows =
        scan.rows.map { row ->
            val (a, b) = scan.conflicts[row.name] ?: return@map row
            val third = again[row.name]
            val largest = maxOf(a, b, third ?: 0)
            lines += "Winner's Sash ${row.name.removeSuffix(" Winner's Sash")} was read $a and $b on different pages and ${third ?: "?"} the third time, the largest ($largest) is used."
            row.copy(held = largest)
        }
    return scan.copy(rows = rows, complete = true, conflicts = emptyMap())
}

/**
 * The sash to request, and the log lines of the counts the second reads changed. A sash with two disagreeing counts is settled
 * first, then the two lowest counts are read again; a count that differs the second time becomes the larger of the two, since a
 * misread only drops a digit.
 */
internal fun lowestAfterReread(scan: PickerScan, reread: (List<String>) -> Map<String, Int?>): Pair<String, List<String>>? {
    val lines = mutableListOf<String>()
    val settled = if (scan.conflicts.isEmpty()) scan else settleConflicts(scan, reread, lines) ?: return null
    val first = lowestHeldItem(settled) ?: return null
    val held = settled.rows.associate { it.name to it.held!! }
    val lowest = settled.rows.sortedBy { it.held!! }.take(2).map { it.name }
    val again = reread(lowest)
    val changed = lowest.filter { name -> again[name]?.let { it != held[name] } == true }
    if (changed.isEmpty()) return first to lines
    val fixed = settled.rows.map { if (it.name in changed) it.copy(held = maxOf(it.held!!, again.getValue(it.name)!!)) else it }
    lines += "Winner's Sash counts read differently the second time, the larger one is used: " + changed.joinToString { "${it.removeSuffix(" Winner's Sash")} ${held[it]} then ${again[it]}" } + "."
    return (lowestHeldItem(settled.copy(rows = fixed)) ?: first) to lines
}

/** Digits of a Monies amount, ignoring thousands separators, or null when no plausible number was read. */
internal fun parseMonies(ocr: String): Int? {
    val digits = ocr.filter(Char::isDigit)
    return if (digits.length in 1..9) digits.toInt() else null
}

/** Why the selection must not be confirmed, or null when the cost bar's [total] is above 0 and the held [balance] covers it. */
internal fun saleTotalProblem(total: Int?, balance: Int?): String? =
    when {
        total == null || balance == null -> "the cost bar could not be read"
        total <= 0 -> "the selection costs nothing"
        total > balance -> "it costs $total Monies and $balance are held"
        else -> null
    }

internal enum class ExtrasScreen {
    HOME,
    CLUB,
    /** The monthly "CLUB RANKING RESULTS!" full-screen popup shown on the first Club visit of a new month. */
    CLUB_RANKING_RESULTS,
    ITEM_REQUEST_ENDED,
    ITEM_REQUEST_PICKER,

    /** The Item Request dialog with neither an ended result nor the picker: a request still running. */
    ITEM_REQUEST_OTHER,

    /** The notice "It hasn't been 8 hours since your last request.", closed with OK. */
    ITEM_REQUEST_TOO_SOON,
    CONFIRM_REQUEST,
    PRESENTS,
    REWARDS_COLLECTED,

    /** The Obtain Outfit popup a Collect All shows for an outfit reward, in place of Rewards Collected. */
    OUTFIT_OBTAINED,
    MISSIONS,
    SPENDING_DIALOG,
    SHOP_MENU,
    DAILY_SALES,

    /** The Daily Sales purchase dialog: accepted only by the Daily Sales part, cancelled like a spending dialog everywhere else. */
    CONFIRM_EXCHANGE,
    EXCHANGE_COMPLETE,

    /** The game's forced update prompt: the step stops on it, tapping nothing. */
    GAME_UPDATE_PROMPT,

    /** The game's Data Update prompt: the step stops on it, tapping nothing. */
    DATA_UPDATE_PROMPT,

    /** The Carat purchase prompt: the step stops on it, tapping nothing. */
    PURCHASE_CARATS_PROMPT,

    /** The age confirmation prompt: the step stops on it, tapping nothing. */
    AGE_CONFIRMATION_PROMPT,
    UNKNOWN,
}

internal enum class ExtrasTarget {
    CLUB_BUTTON,
    ITEM_REQUEST_BUTTON,
    MISSIONS_BUTTON,
    PRESENTS_BUTTON,
    MISSIONS_TAB_DAILY,
    MISSIONS_TAB_MAIN,
    MISSIONS_TAB_TITLES,
    MISSIONS_TAB_SPECIAL,
    COLLECT_ALL,
    CLOSE,
    CANCEL,
    CONFIRM,
    OK,
    BACK,
    HOME_TAB,
    SHOP_BUTTON,
    DAILY_SALES_BANNER,
    SELECT_ALL,
    RESET,
    EXCHANGE,

    /** The green bottom-centre Close button on the monthly "CLUB RANKING RESULTS!" popup (never Rewards). */
    CLUB_RANKING_CLOSE,

    /** The ">>" of the game's login reward screens after the daily reset. */
    SKIP,
}

/** The game side of [DailyExtras]. One implementation drives the game; the tests drive a scripted fake. */
internal interface ExtrasDevice {
    fun screen(checkClubRankingPopup: Boolean = false): ExtrasScreen

    /** Taps [target]; false when it is not on screen. */
    fun press(target: ExtrasTarget): Boolean

    /** Opens the Shoes or Winner's Sash tab of the picker. */
    fun openPickerTab(shoes: Boolean)

    fun scanPicker(): PickerScan

    /** The "Held" count of each named sash read again from fresh screenshots; the larger of its sightings, and a sash with no readable count is absent. */
    fun rereadHeld(items: List<String>): Map<String, Int?>

    /** Taps the picker row of [item]; false when no row reads as it. */
    fun tapPickerRow(item: String): Boolean

    /** The item name the Confirm Request dialog shows, or null when unreadable. */
    fun confirmRequestItem(): String?

    /** False when Collect All is greyed out, null when that cannot be told. */
    fun collectAllEnabled(): Boolean?

    /** Whether Home's Shop button shows the "Daily" badge; null while the button is not drawn. */
    fun shopBadge(): Boolean?

    /** The cost bar under the Daily Sales list: the selection's total and the Monies held. */
    fun costBar(): Pair<Int?, Int?>

    fun pause(seconds: Double)

    /** Saves the current frame for a failure report. */
    fun saveFrame(name: String) {}
}

/**
 * Collects Daily Missions and the present box, makes the Club item request and buys the Daily Sales, from Home and back to Home.
 * It never donates and confirms only the item request and a Daily Sales purchase paid in Monies; any other spending dialog is cancelled.
 */
internal class DailyExtras(
    private val device: ExtrasDevice,
    private val collectRewards: Boolean,
    private val clubRequest: Boolean,
    private val requestItem: String,
    private val buyDailySales: Boolean = false,
    private val clockMs: () -> Long = System::currentTimeMillis,
    private val log: (String) -> Unit = {},
) {
    companion object {
        /** Polls of about a second each before a screen counts as missing. */
        const val SCREEN_POLLS = 15

        /** A Collect All that pays nothing opens no popup; this many polls tell the two apart. */
        const val REWARD_POLLS = 5

        /** Presents collects at most 100 gifts per tap. */
        const val MAX_PRESENT_COLLECTS = 3

        /** Home shows before its buttons finish drawing; polls of about a second for a Home button. */
        const val HOME_BUTTON_POLLS = 6

        /** Leaving Club for Home can be slow, so the way back is bounded by time as well as rounds. */
        const val BACK_HOME_MILLIS = 20_000L
        const val BACK_HOME_ROUNDS = 10

        private val MISSION_TABS =
            listOf(
                "Daily" to ExtrasTarget.MISSIONS_TAB_DAILY,
                "Main" to ExtrasTarget.MISSIONS_TAB_MAIN,
                "Titles" to ExtrasTarget.MISSIONS_TAB_TITLES,
                "Special" to ExtrasTarget.MISSIONS_TAB_SPECIAL,
            )

        private val SPENDING_SCREENS = setOf(ExtrasScreen.SPENDING_DIALOG, ExtrasScreen.CONFIRM_EXCHANGE)
    }

    private var spendingDialogsCancelled = 0

    /** Runs the enabled parts and returns one note per part. */
    fun run(): List<String> {
        if (awaitScreen(ExtrasScreen.HOME, polls = 3) != ExtrasScreen.HOME) return listOf("not on Home, skipped")
        // Best-proven screens first, so a part that strands the step costs the fewest others.
        val parts = mutableListOf<Pair<String, () -> String>>()
        if (clubRequest) parts += "Club" to ::club
        if (collectRewards) {
            parts += "Presents" to ::presents
            parts += "Missions" to ::missions
        }
        if (buyDailySales) parts += "Daily Sales" to ::dailySales
        val notes = mutableListOf<String>()
        for ((name, body) in parts) {
            val note = body()
            log("$name: $note")
            // Every part starts from Home; off Home the step stops rather than tap on a screen it does not know.
            if (!backToHome()) {
                notes += "$name: $note; could not get back to Home, stopped"
                break
            }
            notes += "$name: $note"
        }
        if (spendingDialogsCancelled > 0) notes += "cancelled $spendingDialogsCancelled spending dialog(s)"
        return notes
    }

    /** Collect All covers the visible tab only: collects the opened tab, then each tab by its template. */
    private fun missions(): String {
        if (!pressOnHome(ExtrasTarget.MISSIONS_BUTTON)) return "Missions button not found"
        if (awaitScreen(ExtrasScreen.MISSIONS) != ExtrasScreen.MISSIONS) return "Missions screen did not appear"
        val results = mutableListOf("the opened tab" to collect(ExtrasScreen.MISSIONS))
        // A tab template is the unselected look, so the selected tab misses it: a second pass reaches it once another tab is selected.
        var pending = MISSION_TABS
        repeat(2) {
            val missed = mutableListOf<Pair<String, ExtrasTarget>>()
            for ((name, target) in pending) {
                if (device.press(target)) results += name to collect(ExtrasScreen.MISSIONS) else missed += name to target
            }
            pending = missed
        }
        device.press(ExtrasTarget.BACK)
        val collected = results.filter { it.second == "collected" }.map { it.first }
        val problems = results.filter { it.second != "collected" && it.second != "nothing to collect" }.map { "${it.first}: ${it.second}" }
        val notFound = pending.map { "${it.first} tab not found" }
        val parts = listOfNotNull(if (collected.isEmpty()) null else "collected on ${collected.joinToString()}") + problems + notFound
        return if (parts.isEmpty()) "nothing to collect" else parts.joinToString("; ")
    }

    private fun presents(): String {
        if (!pressOnHome(ExtrasTarget.PRESENTS_BUTTON)) return "Presents button not found"
        if (awaitScreen(ExtrasScreen.PRESENTS) != ExtrasScreen.PRESENTS) return "Presents did not open"
        var note = "nothing to collect"
        for (round in 1..MAX_PRESENT_COLLECTS) {
            val result = collect(ExtrasScreen.PRESENTS)
            if (result != "collected") {
                if (round == 1) note = result
                break
            }
            note = "collected"
        }
        device.press(ExtrasTarget.CLOSE)
        return note
    }

    /** Taps Collect All on [home] and closes the Rewards Collected popup. */
    private fun collect(home: ExtrasScreen): String {
        if (device.collectAllEnabled() == false) return "nothing to collect"
        if (!device.press(ExtrasTarget.COLLECT_ALL)) return "Collect All not found"
        when (awaitAny(ExtrasScreen.REWARDS_COLLECTED, ExtrasScreen.OUTFIT_OBTAINED, polls = REWARD_POLLS)) {
            ExtrasScreen.REWARDS_COLLECTED -> device.press(ExtrasTarget.CLOSE)
            ExtrasScreen.OUTFIT_OBTAINED -> {
                device.press(ExtrasTarget.CLOSE)
                // Other rewards of the same tap may still show Rewards Collected after it.
                if (awaitAny(ExtrasScreen.REWARDS_COLLECTED, home, polls = REWARD_POLLS) == ExtrasScreen.REWARDS_COLLECTED) device.press(ExtrasTarget.CLOSE)
            }
            else -> return "nothing to collect"
        }
        return if (awaitScreen(home) == home) "collected" else "collected, then lost the screen"
    }

    private fun club(): String {
        if (!pressOnHome(ExtrasTarget.CLUB_BUTTON)) return "Club button not found"
        var screen = awaitAny(ExtrasScreen.CLUB, ExtrasScreen.CLUB_RANKING_RESULTS, polls = 20, checkClubRankingPopup = true)
        if (screen == ExtrasScreen.CLUB_RANKING_RESULTS) {
            log("Club ranking results popup appeared; closing it.")
            if (!device.press(ExtrasTarget.CLUB_RANKING_CLOSE)) return "Club ranking results popup did not close"
            screen = awaitScreen(ExtrasScreen.CLUB, polls = 20)
        }
        if (screen != ExtrasScreen.CLUB) return "Club screen did not appear"
        // A finished request shows its result first; closing it frees the slot, then the button opens the picker.
        // An unrecognised request may be an expired one whose label was missed: closing collects it, so reopen once.
        var ended = false
        var reopened = false
        repeat(3) {
            if (!device.press(ExtrasTarget.ITEM_REQUEST_BUTTON)) return "Item Request button not found"
            when (awaitAny(ExtrasScreen.ITEM_REQUEST_ENDED, ExtrasScreen.ITEM_REQUEST_PICKER, ExtrasScreen.ITEM_REQUEST_OTHER, ExtrasScreen.ITEM_REQUEST_TOO_SOON)) {
                ExtrasScreen.ITEM_REQUEST_ENDED -> {
                    log("The last item request has ended; closing its result.")
                    device.press(ExtrasTarget.CLOSE)
                    if (awaitScreen(ExtrasScreen.CLUB) != ExtrasScreen.CLUB) return "Club screen did not come back after the ended request"
                    if (ended) return "no item picker after closing the ended request"
                    ended = true
                }

                ExtrasScreen.ITEM_REQUEST_PICKER -> return request()

                ExtrasScreen.ITEM_REQUEST_OTHER -> {
                    device.press(ExtrasTarget.CLOSE)
                    if (reopened || awaitScreen(ExtrasScreen.CLUB) != ExtrasScreen.CLUB) return "a request is still running"
                    reopened = true
                }

                ExtrasScreen.ITEM_REQUEST_TOO_SOON -> {
                    // The game allows one request per 8 hours and this one was made less than that ago.
                    val note = "no request: it has not been 8 hours since the last one"
                    if (!device.press(ExtrasTarget.OK)) return "$note, and its dialog would not close"
                    return if (awaitScreen(ExtrasScreen.CLUB) == ExtrasScreen.CLUB) note else "$note, then lost the screen"
                }

                else -> return "Item Request did not open"
            }
        }
        return "no item picker after closing the ended request"
    }

    /** Picks the item and confirms only when the Confirm Request dialog names that item. */
    private fun request(): String {
        val item =
            if (requestItem == ClubRequestItems.LOWEST_HELD_SASH) {
                device.openPickerTab(shoes = false)
                val scan = device.scanPicker()
                log("Winner's Sash held counts: " + scan.rows.joinToString { "${it.name}=${it.held ?: "?"}" } + if (scan.complete) "" else if (scan.conflicts.isEmpty()) " (incomplete, ${scan.rows.size} of ${ClubRequestItems.SASHES.size} read)" else " (${scan.rows.size} of ${ClubRequestItems.SASHES.size} read, ${scan.conflicts.size} read with different counts)")
                val (lowest, lines) = lowestAfterReread(scan, device::rereadHeld) ?: return cancelPicker("the Winner's Sash list was not fully read")
                lines.forEach(log)
                lowest
            } else {
                device.openPickerTab(shoes = ClubRequestItems.isShoes(requestItem))
                requestItem
            }
        if (!device.tapPickerRow(item)) return cancelPicker("$item is not in the picker")
        if (awaitScreen(ExtrasScreen.CONFIRM_REQUEST, polls = 5) != ExtrasScreen.CONFIRM_REQUEST) return cancelPicker("Confirm Request did not open for $item")
        val shown = device.confirmRequestItem()
        if (shown == null || !matchItemName(shown, item)) {
            device.press(ExtrasTarget.CANCEL)
            return cancelPicker("Confirm Request showed \"${shown ?: "?"}\" instead of $item")
        }
        device.press(ExtrasTarget.CONFIRM)
        return if (awaitScreen(ExtrasScreen.CLUB) == ExtrasScreen.CLUB) "requested $item" else "confirmed $item, then lost the screen"
    }

    /**
     * Buys the whole Daily Sales list when Home's Shop shows the "Daily" badge. Daily Sales items are always priced in Monies,
     * so the list is not read: the cost bar after Select All must show a total above 0 that the held Monies cover.
     */
    private fun dailySales(): String {
        val badge = awaitShopBadge() ?: return "Shop button not found"
        if (!badge) return "no Daily badge on the Shop"
        if (!device.press(ExtrasTarget.SHOP_BUTTON)) return "Shop button not found"
        if (awaitScreen(ExtrasScreen.SHOP_MENU) != ExtrasScreen.SHOP_MENU) return "the Shop did not open"
        if (!device.press(ExtrasTarget.DAILY_SALES_BANNER) || awaitScreen(ExtrasScreen.DAILY_SALES) != ExtrasScreen.DAILY_SALES) return "Daily Sales did not open"
        if (!device.press(ExtrasTarget.SELECT_ALL)) return "nothing bought: Select All not found"
        var bar = device.costBar()
        if ((bar.first ?: 0) <= 0) {
            // A Select All tapped as the list opens can be ignored, or the total drawn late: read again, then tap once more.
            log("Daily Sales: the first Select All showed no total")
            device.pause(1.0)
            bar = device.costBar()
            if ((bar.first ?: 0) <= 0) {
                device.press(ExtrasTarget.SELECT_ALL)
                bar = device.costBar()
            }
        }
        val (total, balance) = bar
        saleTotalProblem(total, balance)?.let {
            device.press(ExtrasTarget.RESET)
            return "nothing bought: $it"
        }
        if (!device.press(ExtrasTarget.CONFIRM)) {
            device.press(ExtrasTarget.RESET)
            return "nothing bought: Confirm not found"
        }
        if (awaitScreen(ExtrasScreen.CONFIRM_EXCHANGE, polls = 5) != ExtrasScreen.CONFIRM_EXCHANGE) return "nothing bought: no Confirm Exchange dialog after Confirm"
        if (!device.press(ExtrasTarget.EXCHANGE)) return "nothing bought: Exchange not found"
        if (awaitScreen(ExtrasScreen.EXCHANGE_COMPLETE) != ExtrasScreen.EXCHANGE_COMPLETE) return "Exchange pressed for $total Monies, but no Exchange Complete was seen"
        device.press(ExtrasTarget.CLOSE)
        return "bought everything selected for $total Monies"
    }

    /** Home draws its buttons late: waits for the Shop button, then reads its badge. */
    private fun awaitShopBadge(): Boolean? {
        repeat(HOME_BUTTON_POLLS) {
            device.shopBadge()?.let { return it }
            device.pause(1.0)
        }
        return null
    }

    private fun cancelPicker(reason: String): String {
        if (awaitScreen(ExtrasScreen.ITEM_REQUEST_PICKER, polls = 3) == ExtrasScreen.ITEM_REQUEST_PICKER) device.press(ExtrasTarget.CANCEL)
        return "no request: $reason"
    }

    /**
     * Leaves any screen of this step for Home: closes dialogs with Close or Cancel, then Back or the Home tab.
     * The game can still be moving when a button is missing, so a round that pressed nothing waits a second and the
     * loop runs until [BACK_HOME_MILLIS] pass; a failure logs every round and keeps one frame.
     */
    private fun backToHome(): Boolean {
        val started = clockMs()
        val rounds = mutableListOf<String>()
        while (rounds.size < BACK_HOME_ROUNDS && clockMs() - started < BACK_HOME_MILLIS) {
            val screen = awaitAny(*ExtrasScreen.entries.filter { it != ExtrasScreen.UNKNOWN && it != ExtrasScreen.CLUB_RANKING_RESULTS }.toTypedArray(), polls = 3)
            if (screen == ExtrasScreen.HOME) return true
            val pressed =
                when (screen) {
                    ExtrasScreen.CLUB -> device.press(ExtrasTarget.HOME_TAB)
                    ExtrasScreen.MISSIONS, ExtrasScreen.SHOP_MENU, ExtrasScreen.DAILY_SALES -> device.press(ExtrasTarget.BACK)
                    ExtrasScreen.CONFIRM_REQUEST, ExtrasScreen.ITEM_REQUEST_PICKER, ExtrasScreen.SPENDING_DIALOG, ExtrasScreen.CONFIRM_EXCHANGE -> device.press(ExtrasTarget.CANCEL)
                    ExtrasScreen.ITEM_REQUEST_TOO_SOON -> device.press(ExtrasTarget.OK)
                    // Close, Cancel, Back and the login rewards' ">>" never accept anything; an unknown screen gets nothing else.
                    else -> device.press(ExtrasTarget.CLOSE) || device.press(ExtrasTarget.CANCEL) || device.press(ExtrasTarget.BACK) || device.press(ExtrasTarget.SKIP)
                }
            rounds += "${screen ?: "unknown"}: ${if (pressed) "pressed" else "nothing to press"}"
            if (!pressed) device.pause(1.0)
        }
        if (awaitScreen(ExtrasScreen.HOME, polls = 5) == ExtrasScreen.HOME) return true
        log("Could not get back to Home after ${(clockMs() - started) / 1000} s: ${rounds.joinToString("; ")}")
        device.saveFrame("extras_not_home")
        return false
    }

    private fun pressOnHome(target: ExtrasTarget): Boolean {
        repeat(HOME_BUTTON_POLLS) {
            if (device.press(target)) return true
            device.pause(1.0)
        }
        return false
    }

    private fun awaitScreen(screen: ExtrasScreen, polls: Int = SCREEN_POLLS): ExtrasScreen? = awaitAny(screen, polls = polls)

    /** Polls until one of [screens] shows, cancelling spending dialogs on the way; null when none showed. */
    private fun awaitAny(vararg screens: ExtrasScreen, polls: Int = SCREEN_POLLS, checkClubRankingPopup: Boolean = false): ExtrasScreen? {
        repeat(polls) {
            val now = device.screen(checkClubRankingPopup)
            when (now) {
                ExtrasScreen.GAME_UPDATE_PROMPT -> DialogUtils.stopForGameUpdate()
                ExtrasScreen.DATA_UPDATE_PROMPT -> DialogUtils.stopForDataUpdate()
                ExtrasScreen.PURCHASE_CARATS_PROMPT -> DialogUtils.stopForPurchasePrompt(DialogPurchaseCarats)
                ExtrasScreen.AGE_CONFIRMATION_PROMPT -> DialogUtils.stopForPurchasePrompt(DialogAgeConfirmation)
                else -> Unit
            }
            if (now in SPENDING_SCREENS && now !in screens) {
                spendingDialogsCancelled++
                log("A spending dialog appeared; cancelling it.")
                if (!device.press(ExtrasTarget.CANCEL)) device.press(ExtrasTarget.CLOSE)
            } else if (now in screens) {
                return now
            }
            device.pause(1.0)
        }
        return null
    }
}

/** Measured on 1080x1920 picker frames, from the centre of a row's "Held" pill. */
private const val ROW_TITLE_DX = -90
private const val ROW_TITLE_DY = -79
private const val ROW_TITLE_W = 720
private const val ROW_TITLE_H = 45
private const val ROW_HELD_DX = 115
private const val ROW_HELD_DY = -26
private const val ROW_HELD_W = 170
private const val ROW_HELD_H = 52
private const val ROW_TAP_DX = 130
private const val ROW_TAP_DY = -57

/** From the centre of the "Confirm Request" title: the item name line of its card. */
private const val CONFIRM_ITEM_DX = -296
private const val CONFIRM_ITEM_DY = 117
private const val CONFIRM_ITEM_W = 760
private const val CONFIRM_ITEM_H = 50

/** The list shows rows between the tabs and the sort buttons; from the "Select an item" prompt, pills above this offset have their title in view. */
private const val LIST_TOP_FROM_PROMPT = -1330
private const val LIST_BOTTOM_FROM_PROMPT = -140

/** About three 214 px rows per slow swipe, so pages overlap even when the list coasts (LIVE frames showed a fast swipe skip a row). */
private const val SWIPE_FROM_PROMPT = -400
private const val SWIPE_TO_PROMPT = -1040
private const val SWIPE_MS = 1200L
private const val MAX_PICKER_PAGES = 20

/** From the prompt's centre: the selection total and the Monies held in the cost bar. */
private const val COST_BAR_DY = 49
private const val COST_BAR_H = 50
private const val COST_BAR_W = 300
private const val COST_BAR_TOTAL_DX = -305
private const val COST_BAR_HELD_DX = 210

/** From the Home Shop button's centre: the band its "Daily" badge sits in. */
private const val SHOP_BADGE_HALF_W = 90
private const val SHOP_BADGE_TOP = -130
private const val SHOP_BADGE_H = 100

/** Dialogs that would spend RP, money or items; the Home steps cancel them. Purchase Carats and Age Confirmation stop the run instead. */
internal val SPENDING_DIALOG_NAMES =
    setOf("confirm_exchange", "confirm_restore_rp", "daily_sale", "purchase_alarm_clock", "purchase_daily_race_ticket", "shop")

internal val EXTRAS_STOP_SCREENS =
    setOf(ExtrasScreen.GAME_UPDATE_PROMPT, ExtrasScreen.DATA_UPDATE_PROMPT, ExtrasScreen.PURCHASE_CARATS_PROMPT, ExtrasScreen.AGE_CONFIRMATION_PROMPT)

/** What a dialog title stands for: a stop-on-sight prompt (update, data update, Carat purchase, age check), the Rewards Collected popup, Obtain Outfit, Daily Sales purchase dialogs, or a cancellable spending dialog. */
internal fun extrasDialogScreen(title: String?): ExtrasScreen? =
    when {
        title == null -> null
        title == DialogApplicationUpdated.title -> ExtrasScreen.GAME_UPDATE_PROMPT
        title == DialogDataUpdate.title -> ExtrasScreen.DATA_UPDATE_PROMPT
        title == DialogPurchaseCarats.title -> ExtrasScreen.PURCHASE_CARATS_PROMPT
        title == DialogAgeConfirmation.title -> ExtrasScreen.AGE_CONFIRMATION_PROMPT
        title == DialogRewardsCollected.title -> ExtrasScreen.REWARDS_COLLECTED
        title == DialogObtainOutfit.title -> ExtrasScreen.OUTFIT_OBTAINED
        title == DialogConfirmExchange.title -> ExtrasScreen.CONFIRM_EXCHANGE
        title == DialogExchangeComplete.title -> ExtrasScreen.EXCHANGE_COMPLETE
        DialogObjects.items.any { it.title == title && it.name in SPENDING_DIALOG_NAMES } -> ExtrasScreen.SPENDING_DIALOG
        else -> null
    }

/** Measured on 1080x1920 frames: the green Close button at the bottom centre of the monthly Club Ranking Results popup. */
private const val CLUB_RANKING_CLOSE_X = 540.0
private const val CLUB_RANKING_CLOSE_Y = 1765.0

/** Matches OCR of the monthly "CLUB RANKING RESULTS!" popup header while rejecting plain Club Ranking, Rewards, or Race Results text. */
internal fun isClubRankingResultsTitle(ocr: String): Boolean {
    val clean = ocr.lowercase().replace(Regex("[^a-z0-9\\s]"), " ").replace(Regex("\\s+"), " ").trim()
    if (clean.isEmpty()) return false
    if (clean.replace(" ", "").contains("clubrankingresults")) return true
    val words = clean.split(" ")
    val hasClub = words.any { it == "club" || (it.length in 3..5 && editDistance(it, "club") <= 1) }
    val hasRanking = words.any { it == "ranking" || (it.length in 6..8 && editDistance(it, "ranking") <= 1) }
    val hasResults = words.any { it == "results" || (it.length in 6..8 && editDistance(it, "results") <= 1) }
    return hasClub && hasRanking && hasResults
}

/** Taps Close on the monthly Club Ranking Results popup only after confirming the current frame still matches it. */
internal fun closeClubRankingResultsIfShown(currentScreen: () -> ExtrasScreen, tapClose: () -> Unit): Boolean {
    if (currentScreen() != ExtrasScreen.CLUB_RANKING_RESULTS) return false
    tapClose()
    return true
}

/**
 * Classifies one frame for [DailyExtras]. Stop-on-sight dialogs win ahead of every screen label
 * because a Carat purchase, age check, or update prompt can sit over an open screen whose header
 * remains visible behind the dimmed overlay.
 */
internal fun extrasScreenOf(
    dialogScreen: () -> ExtrasScreen?,
    shows: (ComponentInterface) -> Boolean,
    showsHomePresents: () -> Boolean = { shows(ButtonHomePresents) },
    checkClubRankingPopup: Boolean = false,
    showsClubRankingPopup: () -> Boolean = { false },
): ExtrasScreen {
    val dialog = dialogScreen()
    if (dialog in EXTRAS_STOP_SCREENS) return dialog!!
    return when {
        shows(LabelConfirmRequestHeader) -> ExtrasScreen.CONFIRM_REQUEST
        shows(LabelRewardsCollectedHeader) -> ExtrasScreen.REWARDS_COLLECTED
        shows(LabelItemRequestExpired) || shows(LabelItemRequestMaxDonations) -> ExtrasScreen.ITEM_REQUEST_ENDED
        shows(LabelItemRequestSelectPrompt) -> ExtrasScreen.ITEM_REQUEST_PICKER
        shows(LabelItemRequestHeader) -> ExtrasScreen.ITEM_REQUEST_OTHER
        shows(LabelItemRequestNotice) && shows(ButtonOkDialog) -> ExtrasScreen.ITEM_REQUEST_TOO_SOON
        shows(LabelPresentsHeader) -> ExtrasScreen.PRESENTS
        shows(LabelMissionsHeader) -> ExtrasScreen.MISSIONS
        shows(LabelClubMenu) -> ExtrasScreen.CLUB
        shows(LabelDailySalesPrompt) -> ExtrasScreen.DAILY_SALES
        shows(ButtonDailySales) -> ExtrasScreen.SHOP_MENU
        showsHomePresents() && shows(ButtonMenuBarHomeSelected) -> ExtrasScreen.HOME
        dialog != null -> dialog
        checkClubRankingPopup && showsClubRankingPopup() -> ExtrasScreen.CLUB_RANKING_RESULTS
        else -> ExtrasScreen.UNKNOWN
    }
}

/** Drives [DailyExtras] on the game. Templates and offsets come from 1080x1920 Global frames. */
internal class GameExtrasDevice(private val game: Game) : ExtrasDevice {
    private val imageUtils get() = game.imageUtils

    override fun screen(checkClubRankingPopup: Boolean): ExtrasScreen =
        classifyScreen(imageUtils.getSourceBitmap(), checkClubRankingPopup)

    private fun classifyScreen(bitmap: Bitmap, checkClubRankingPopup: Boolean): ExtrasScreen =
        extrasScreenOf(
            dialogScreen = { dialogScreen(bitmap) },
            shows = { bitmap.shows(it) },
            showsHomePresents = { ButtonHomePresents.check(imageUtils, sourceBitmap = bitmap, confidence = 0.9) },
            checkClubRankingPopup = checkClubRankingPopup,
            showsClubRankingPopup = { isClubRankingResultsPopup(bitmap) },
        )

    private fun Bitmap.shows(component: ComponentInterface): Boolean = component.check(imageUtils, sourceBitmap = this)

    /** Reads the dialog title quietly: most unknown frames are transitions, not dialogs. */
    private fun dialogScreen(bitmap: Bitmap): ExtrasScreen? = extrasDialogScreen(DialogUtils.getTitle(imageUtils, bitmap, logOnMiss = false))

    /** Checks the upper title band for the monthly "CLUB RANKING RESULTS!" full-screen popup when no known template matched. */
    private fun isClubRankingResultsPopup(bitmap: Bitmap): Boolean {
        if (bitmap.width <= 0 || bitmap.height <= 0) return false
        val top = gameY(100.0, ScreenBand.TOP, bitmap.width, bitmap.height).toInt().coerceIn(0, (bitmap.height - 1).coerceAtLeast(0))
        val bottom = gameY(560.0, ScreenBand.DIALOG, bitmap.width, bitmap.height).toInt().coerceIn(top + 1, bitmap.height)
        val left = (bitmap.width * 0.08).toInt()
        val width = (bitmap.width * 0.84).toInt().coerceAtLeast(1)
        val height = (bottom - top).coerceAtLeast(1)
        val text =
            imageUtils.performOCROnRegion(
                bitmap,
                left,
                top,
                width,
                height,
                useThreshold = false,
                useGrayscale = false,
                scale = 1.0,
                ocrEngine = "mlkit",
                debugName = "club_ranking_results_title",
            )
        return isClubRankingResultsTitle(text)
    }

    override fun press(target: ExtrasTarget): Boolean {
        val clicked =
            when (target) {
                ExtrasTarget.CLUB_BUTTON -> ButtonHomeClub.click(imageUtils)
                ExtrasTarget.ITEM_REQUEST_BUTTON -> ButtonClubItemRequest.click(imageUtils)
                ExtrasTarget.MISSIONS_BUTTON -> ButtonHomeSpecialMissions.click(imageUtils, confidence = 0.9)
                ExtrasTarget.PRESENTS_BUTTON -> ButtonHomePresents.click(imageUtils, confidence = 0.9)
                ExtrasTarget.MISSIONS_TAB_DAILY -> ButtonSpecialMissionsTabDaily.click(imageUtils)
                ExtrasTarget.MISSIONS_TAB_MAIN -> ButtonSpecialMissionsTabMain.click(imageUtils)
                ExtrasTarget.MISSIONS_TAB_TITLES -> ButtonSpecialMissionsTabTitles.click(imageUtils)
                ExtrasTarget.MISSIONS_TAB_SPECIAL -> ButtonSpecialMissionsTabSpecial.click(imageUtils)
                ExtrasTarget.COLLECT_ALL -> ButtonCollectAll.click(imageUtils)
                ExtrasTarget.CLOSE -> ButtonClose.click(imageUtils)
                ExtrasTarget.CANCEL -> ButtonCancel.click(imageUtils)
                ExtrasTarget.CONFIRM -> ButtonConfirm.click(imageUtils)
                ExtrasTarget.OK -> ButtonOkDialog.click(imageUtils)
                ExtrasTarget.BACK -> ButtonBack.click(imageUtils)
                ExtrasTarget.HOME_TAB -> ButtonMenuBarHomeSelected.click(imageUtils)
                ExtrasTarget.SHOP_BUTTON -> ButtonHomeShop.click(imageUtils)
                ExtrasTarget.DAILY_SALES_BANNER -> ButtonDailySales.click(imageUtils)
                ExtrasTarget.SELECT_ALL -> ButtonSelectAll.click(imageUtils)
                ExtrasTarget.RESET -> ButtonDailySalesReset.click(imageUtils)
                ExtrasTarget.EXCHANGE -> ButtonExchange.click(imageUtils)
                ExtrasTarget.CLUB_RANKING_CLOSE -> {
                    val bitmap = imageUtils.getSourceBitmap()
                    closeClubRankingResultsIfShown(
                        currentScreen = { classifyScreen(bitmap, checkClubRankingPopup = true) },
                        tapClose = {
                            val x = bitmap.width * (CLUB_RANKING_CLOSE_X / 1080.0)
                            val y = gameY(CLUB_RANKING_CLOSE_Y, ScreenBand.BOTTOM, bitmap.width, bitmap.height)
                            game.tapCoordinate(x, y, "club_ranking_close")
                        },
                    )
                }
                ExtrasTarget.SKIP -> ButtonSkip.click(imageUtils)
            }
        if (clicked) game.wait(1.0)
        return clicked
    }

    override fun saveFrame(name: String) {
        runCatching { imageUtils.saveBitmap(filename = name, fullRes = true) }
    }

    override fun openPickerTab(shoes: Boolean) {
        // Each tab template is the unselected look, so it matches only while the other tab is open.
        if ((if (shoes) ButtonItemRequestShoesTab else ButtonItemRequestSashTab).click(imageUtils)) game.wait(1.0)
    }

    override fun scanPicker(): PickerScan {
        scrollPickerToTop()
        val pages = mutableListOf<PickerPage>()
        while (pages.size < MAX_PICKER_PAGES) {
            val page = readVisibleRows()
            MessageLog.d(TAG, "[DAILY_EXTRAS] Picker page ${pages.size + 1}: ${pickerPageSummary(page, pages.lastOrNull())}")
            pages += page
            if (mergePickerPages(pages).endReached || !swipePicker(up = true)) break
        }
        return mergePickerPages(pages)
    }

    override fun rereadHeld(items: List<String>): Map<String, Int?> {
        scrollPickerToTop()
        val found = mutableMapOf<String, Int>()
        val pages = mutableListOf<PickerPage>()
        while (pages.size < MAX_PICKER_PAGES) {
            val page = readVisibleRows()
            pages += page
            noteRereads(found, page, items)
            if (found.keys.containsAll(items) || mergePickerPages(pages).endReached || !swipePicker(up = true)) break
        }
        return found
    }

    override fun tapPickerRow(item: String): Boolean {
        scrollPickerToTop()
        var lastTitles: List<String>? = null
        repeat(MAX_PICKER_PAGES) {
            val bitmap = imageUtils.getSourceBitmap()
            val pills = visiblePills(bitmap) ?: return false
            val titles = pills.map { readTitle(it, bitmap) }
            pills.zip(titles).firstOrNull { (_, title) -> matchItemName(title, item) }?.let { (pill, _) ->
                MessageLog.i(TAG, "[DAILY_EXTRAS] Picking $item.")
                game.tap(imageUtils.relX(pill.x, ROW_TAP_DX).toDouble(), imageUtils.relY(pill.y, ROW_TAP_DY).toDouble())
                return true
            }
            if (titles == lastTitles) return false
            lastTitles = titles
            if (!swipePicker(up = true)) return false
        }
        return false
    }

    override fun confirmRequestItem(): String? {
        val bitmap = imageUtils.getSourceBitmap()
        val header = LabelConfirmRequestHeader.findImageWithBitmap(imageUtils, bitmap) ?: return null
        // The item name sits on the first line of the card under the header.
        val text =
            imageUtils.performOCRFromReference(
                header,
                CONFIRM_ITEM_DX,
                CONFIRM_ITEM_DY,
                imageUtils.relWidth(CONFIRM_ITEM_W),
                imageUtils.relHeight(CONFIRM_ITEM_H),
                useThreshold = false,
                debugName = "club_confirm_item",
                sourceBitmap = bitmap,
            )
        return text.takeIf { it.isNotBlank() }
    }

    override fun collectAllEnabled(): Boolean? = ButtonCollectAll.checkDisabled(imageUtils)?.not()

    override fun shopBadge(): Boolean? {
        val bitmap = imageUtils.getSourceBitmap()
        val shop = ButtonHomeShop.findImageWithBitmap(imageUtils, bitmap) ?: return null
        val above = intArrayOf(imageUtils.relX(shop.x, -SHOP_BADGE_HALF_W), imageUtils.relY(shop.y, SHOP_BADGE_TOP), imageUtils.relWidth(2 * SHOP_BADGE_HALF_W), imageUtils.relHeight(SHOP_BADGE_H))
        return LabelHomeShopDailyBadge.check(imageUtils, region = above, sourceBitmap = bitmap)
    }

    override fun costBar(): Pair<Int?, Int?> {
        val bitmap = imageUtils.getSourceBitmap()
        val prompt = LabelDailySalesPrompt.findImageWithBitmap(imageUtils, bitmap) ?: return null to null

        fun read(dx: Int, name: String): Int? =
            parseMonies(
                imageUtils.performOCRFromReference(
                    prompt,
                    dx,
                    COST_BAR_DY,
                    imageUtils.relWidth(COST_BAR_W),
                    imageUtils.relHeight(COST_BAR_H),
                    useThreshold = false,
                    ocrEngine = "tesseract_digits",
                    debugName = name,
                    sourceBitmap = bitmap,
                ),
            )
        return read(COST_BAR_TOTAL_DX, "daily_sales_total") to read(COST_BAR_HELD_DX, "daily_sales_held")
    }

    override fun pause(seconds: Double) = game.wait(seconds)

    /** Title and held-count text of every row whose title is in view, top to bottom. */
    private fun readVisibleRows(): List<Pair<String, String>> {
        val bitmap = imageUtils.getSourceBitmap()
        val pills = visiblePills(bitmap) ?: return emptyList()
        return pills.map { pill ->
            val held =
                imageUtils.performOCRFromReference(
                    pill,
                    ROW_HELD_DX,
                    ROW_HELD_DY,
                    imageUtils.relWidth(ROW_HELD_W),
                    imageUtils.relHeight(ROW_HELD_H),
                    useThreshold = false,
                    ocrEngine = "tesseract_digits",
                    debugName = "club_row_held",
                    sourceBitmap = bitmap,
                )
            Pair(readTitle(pill, bitmap), held)
        }
    }

    private fun readTitle(pill: Point, bitmap: Bitmap): String =
        imageUtils.performOCRFromReference(
            pill,
            ROW_TITLE_DX,
            ROW_TITLE_DY,
            imageUtils.relWidth(ROW_TITLE_W),
            imageUtils.relHeight(ROW_TITLE_H),
            useThreshold = false,
            debugName = "club_row_title",
            sourceBitmap = bitmap,
        )

    /** "Held" pills whose row title is fully in view, top to bottom; null when the picker prompt is not on screen. */
    private fun visiblePills(bitmap: Bitmap): List<Point>? {
        val prompt = LabelItemRequestSelectPrompt.findImageWithBitmap(imageUtils, bitmap) ?: return null
        val top = imageUtils.relY(prompt.y, LIST_TOP_FROM_PROMPT)
        val bottom = imageUtils.relY(prompt.y, LIST_BOTTOM_FROM_PROMPT)
        return LabelItemRequestHeld.findAll(imageUtils, sourceBitmap = bitmap).filter { it.y.toInt() in top..bottom }.sortedBy { it.y }
    }

    /** One swipe through the list; up = toward later rows. False when the picker is not on screen. */
    private fun swipePicker(up: Boolean): Boolean {
        val prompt = LabelItemRequestSelectPrompt.findImageWithBitmap(imageUtils, imageUtils.getSourceBitmap()) ?: return false
        val x = prompt.x.toFloat()
        val near = imageUtils.relY(prompt.y, SWIPE_FROM_PROMPT).toFloat()
        val far = imageUtils.relY(prompt.y, SWIPE_TO_PROMPT).toFloat()
        val (start, end) = if (up) near to far else far to near
        OwnUiForeground.waitForGame()
        game.gestureUtils.swipeCanonical(x, start, x, end, SWIPE_MS)
        game.wait(1.0)
        return true
    }

    private fun scrollPickerToTop() {
        var lastFirst: String? = null
        repeat(MAX_PICKER_PAGES) {
            val bitmap = imageUtils.getSourceBitmap()
            val first = visiblePills(bitmap)?.firstOrNull()?.let { readTitle(it, bitmap) } ?: return
            if (first == lastFirst) return
            lastFirst = first
            if (!swipePicker(up = false)) return
        }
    }

    companion object {
        private val TAG: String = "[${MainActivity.loggerTag}]DailyExtras"

        /** Reads the settings and runs the step; null when no part is enabled. */
        fun runFromSettings(game: Game): List<String>? {
            val collectRewards = SettingsHelper.getBooleanSetting("misc", "collectDailyRewards", false)
            val clubRequest = SettingsHelper.getBooleanSetting("misc", "enableClubItemRequest", false)
            val buyDailySales = SettingsHelper.getBooleanSetting("misc", "buyDailySales", false)
            if (!collectRewards && !clubRequest && !buyDailySales) return null
            val item = SettingsHelper.getStringSetting("misc", "clubRequestItem", ClubRequestItems.LOWEST_HELD_SASH)
            MessageLog.i(TAG, "[DAILY_EXTRAS] Rewards=$collectRewards, Club request=$clubRequest ($item), Daily Sales=$buyDailySales.")
            return DailyExtras(GameExtrasDevice(game), collectRewards, clubRequest, item, buyDailySales) { MessageLog.i(TAG, "[DAILY_EXTRAS] $it") }.run()
        }
    }
}
