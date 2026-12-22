package com.steve1316.uma_android_automation.utils

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.File

class BorrowCardFilterHelperTest {
    @Test
    fun onlyUnpinnedConflictsAllowReplacement() {
        assertFalse(BorrowCardFilterHelper.canReplaceBorrow("Pinned"))
        assertTrue(BorrowCardFilterHelper.canReplaceBorrow(null))
        assertTrue(BorrowCardFilterHelper.canReplaceBorrow("  "))
    }

    @Test
    fun ascendingRequiresAFreshUnambiguousDescendingRead() {
        var flips = 0

        fun confirmed(vararg reads: String): Boolean {
            val remaining = reads.iterator()
            return BorrowCardFilterHelper.confirmDescending({ remaining.next() }, { flips++ })
        }
        assertTrue(confirmed("Desc"))
        assertFalse(confirmed(""))
        assertFalse(confirmed("Asc Desc"))
        assertFalse(confirmed("Description"))
        assertEquals(0, flips)
        assertTrue(confirmed("Asc", "DESC"))
        assertFalse(confirmed("Asc", "Asc"))
        assertFalse(confirmed("Asc", ""))
        assertEquals(3, flips)
    }

    @Test
    fun missingSpecialtyFilterOrDirectionCannotReachTheWalker() {
        var opens = 0
        val ambiguous = BorrowCardFilterHelper.resolveSpecialty("shared", mapOf("sharedone" to "Wit", "sharedtwo" to "Speed"))

        fun attempt(specialty: String?, result: BorrowFilterResult, desc: Boolean): String =
            BorrowCardFilterHelper.searchPinned(
                specialty,
                applyFilter = {
                    opens++
                    result
                },
                ensureDesc = { desc },
                scan = { error("walked without verified settings") },
                refresh = { error("refreshed instead of stopping") },
                stop = { "stop" },
            )
        assertEquals("stop", attempt(ambiguous, BorrowFilterResult.APPLIED, true))
        assertEquals("stop", attempt(null, BorrowFilterResult.APPLIED, true))
        assertEquals(0, opens)
        assertEquals("stop", attempt("Wit", BorrowFilterResult.DIALOG_FAILED, true))
        assertEquals(3, opens)
        assertEquals("stop", attempt("Wit", BorrowFilterResult.APPLIED, false))
    }

    @Test
    fun retryFilterWithoutWalkingOrSpendingRefreshesThenCheckEachPool() {
        val filters = listOf(BorrowFilterResult.DIALOG_FAILED, BorrowFilterResult.EMPTY_POOL, BorrowFilterResult.APPLIED).iterator()
        var refreshes = 0
        var sorts = 0
        val scans = mutableListOf<Int>()
        val result =
            BorrowCardFilterHelper.searchPinned(
                "Wit",
                applyFilter = { filters.next() },
                ensureDesc = { ++sorts == 1 },
                scan = {
                    scans.add(it)
                    null
                },
                refresh = { refreshes++ },
                stop = { it },
            )
        assertTrue(result.contains("Desc"))
        assertEquals(listOf(1), scans)
        assertEquals(2, refreshes)
        assertEquals(2, sorts)
    }

    @Test
    fun initialPoolPlusExactlyTwentyRefreshesCanFindLastPoolOrStop() {
        for (lastPoolHit in listOf(true, false)) {
            var refreshes = 0
            val scans = mutableListOf<Int>()
            val result =
                BorrowCardFilterHelper.searchPinned(
                    "Speed",
                    applyFilter = { BorrowFilterResult.APPLIED },
                    ensureDesc = { true },
                    scan = { pass ->
                        scans.add(pass)
                        if (lastPoolHit && pass == 20) "picked" else null
                    },
                    refresh = { refreshes++ },
                    stop = { "stop" },
                )
            assertEquals(if (lastPoolHit) "picked" else "stop", result)
            assertEquals((0..20).toList(), scans)
            assertEquals(20, refreshes)
        }
    }

    @Test
    fun emptyFilteredPoolsAlsoStopAtTwentyRefreshes() {
        var refreshes = 0
        var attempts = 0
        val stopped =
            BorrowCardFilterHelper.searchPinned(
                "Speed",
                applyFilter = {
                    attempts++
                    BorrowFilterResult.EMPTY_POOL
                },
                ensureDesc = { error("sorted an empty pool") },
                scan = { error("scanned an empty pool") },
                refresh = { refreshes++ },
                stop = { true },
            )
        assertTrue(stopped)
        assertEquals(21, attempts)
        assertEquals(20, refreshes)
    }

    @Test
    fun duplicateTraineeAndForcedConflictsStopPinnedSelectionEvenWhenSlotLooksEmpty() {
        for (empty in listOf(false, true)) {
            for ((duplicate, trainee, forced) in listOf(Triple(true, false, false), Triple(false, true, false), Triple(false, false, true))) {
                assertEquals(
                    BorrowCardFilterHelper.Step.PINNED_CONFLICT,
                    BorrowCardFilterHelper.nextStep(true, "CardA", empty, duplicate, trainee, forced),
                )
                for (blank in listOf(null, "  ")) {
                    assertEquals(
                        if (empty) BorrowCardFilterHelper.Step.FILL else BorrowCardFilterHelper.Step.REPLACE,
                        BorrowCardFilterHelper.nextStep(true, blank, empty, duplicate, trainee, forced),
                    )
                }
            }
        }
        assertEquals(BorrowCardFilterHelper.Step.FILL, BorrowCardFilterHelper.nextStep(true, "CardA", true, false, false, false))
        assertEquals(BorrowCardFilterHelper.Step.READY, BorrowCardFilterHelper.nextStep(false, "CardA", false, true, false, false))
    }

    private fun navigatorSource(): String {
        var dir: File? = File(System.getProperty("user.dir") ?: ".")
        repeat(5) {
            val direct = File(dir, "src/main/java/com/steve1316/uma_android_automation/CareerLaunchNavigator.kt")
            if (direct.isFile) return direct.readText().replace("\r\n", "\n")
            val fromRoot = File(dir, "android/app/src/main/java/com/steve1316/uma_android_automation/CareerLaunchNavigator.kt")
            if (fromRoot.isFile) return fromRoot.readText().replace("\r\n", "\n")
            dir = dir?.parentFile
        }
        error("Could not locate CareerLaunchNavigator.kt")
    }

    @Test
    fun `pinned borrow uses bounded refresh budget and fails closed without random fallback`() {
        assertTrue(
            BorrowCardFilterHelper.PINNED_BORROW_MAX_REFRESHES == 20,
            "Pinned borrow refresh budget must be bounded to prevent infinite loops while giving enough passes to hit a followed MLB card",
        )
        val nav = navigatorSource()
        val fill = nav.substringAfter("private fun fillEmptyFriendSlot(").substringBefore("private fun performBorrowReplacement(")
        assertTrue(
            fill.contains(
                "if (pinnedBorrowName != null && SettingsHelper.getBooleanSetting(\"runQueue\", \"enableSmartBorrow\", true)) {\n" +
                    "                return tryPinnedBorrowWithFilterAndRefresh(pinnedBorrowName)",
            ),
            "Configured preferredBorrowName must route strictly to tryPinnedBorrowWithFilterAndRefresh without falling through to Smart Borrow",
        )
        assertTrue(fill.contains("trySmartBorrowPick()"), "Blank preferredBorrowName must continue using Smart Borrow")

        val pinned = nav.substringAfter("private fun tryPinnedBorrowWithFilterAndRefresh(").substringBefore("/** The rotation switch this launch owes")
        assertTrue(pinned.contains("BorrowCardFilterHelper.PINNED_BORROW_MAX_REFRESHES"), "Pinned borrow must use the bounded PINNED_BORROW_MAX_REFRESHES budget")
        assertTrue(pinned.contains("reasonKey = \"BORROW_NEEDS_HAND\""), "Exhausted pinned borrow must fail closed with BORROW_NEEDS_HAND")
        assertFalse(pinned.contains("trySmartBorrowPick("), "Exhausted pinned borrow must never fall back to Smart Borrow")
    }

    @Test
    fun `resolveSpecialty finds exact and normalized cards from catalog`() {
        val catalog =
            BorrowCardFilterHelper.parseCatalogJson(
                """{"testoneCardA":"Guts","testonecarda":"Guts","testtwocardb":"Wit","testthreecardc":"Speed"}""",
            )
        assertEquals("Guts", BorrowCardFilterHelper.resolveSpecialty("[Test, One] Card A", catalog))
        assertEquals("Wit", BorrowCardFilterHelper.resolveSpecialty("[Test Two] Card B", catalog))
        assertEquals("Speed", BorrowCardFilterHelper.resolveSpecialty("[Test Three] Card C", catalog))
        assertNull(BorrowCardFilterHelper.resolveSpecialty("Unknown Card Name", catalog))
    }

    @Test
    fun `resolveFilterCheckbox anchors off OCR left edge and falls back to 3-column grid`() {
        val lines =
            listOf(
                Triple(845, 412, "SSR"),
                Triple(215, 740, "Guts"),
            )
        val ssr = BorrowCardFilterHelper.resolveFilterCheckbox(lines, "SSR", isRarity = true)
        val guts = BorrowCardFilterHelper.resolveFilterCheckbox(lines, "Guts", isRarity = false)
        assertEquals(782 to 412, ssr)
        assertEquals(104 to 740, guts)

        val fallbackWit = BorrowCardFilterHelper.resolveFilterCheckbox(emptyList(), "Wit", isRarity = false)
        assertEquals(446 to 735, fallbackWit)

        // Regression: ML Kit including the Speed specialty icon at leftX=154 must snap to COL0_X (106),
        // never to the empty dialog border at x=43.
        val iconMergedSpeed = BorrowCardFilterHelper.resolveFilterCheckbox(listOf(Triple(154, 627, "Speed")), "Speed", isRarity = false)
        assertEquals(106 to 627, iconMergedSpeed)

        // Clean text leftX=215 stays inside Speed's checkbox (215 - 111 = 104, within 36 px of 106).
        val cleanSpeed = BorrowCardFilterHelper.resolveFilterCheckbox(listOf(Triple(215, 627, "Speed")), "Speed", isRarity = false)
        assertEquals(104 to 627, cleanSpeed)
    }

    @Test
    fun `isEmptyBorrowListText matches empty pool notices only`() {
        assertTrue(BorrowCardFilterHelper.isEmptyBorrowListText("No matching support cards found."))
        assertTrue(BorrowCardFilterHelper.isEmptyBorrowListText("No applicable cards."))
        assertFalse(BorrowCardFilterHelper.isEmptyBorrowListText("[Test, One] Card A"))
    }

    @Test
    fun `matchesPinnedRow tolerates corrupted closing brackets and confusables without false matches`() {
        val target = "[Wave of Gratitude] Fine Motion"
        assertTrue(BorrowCardFilterHelper.matchesPinnedRow("[Wave of Gratitude]\nFine Motion", target))
        // Live Tesseract reads often turn the closing ']' into 'l', '1', 'I', or 'D1'.
        assertTrue(BorrowCardFilterHelper.matchesPinnedRow("[Wave of Gratitudel\nFine Motion", target))
        assertTrue(BorrowCardFilterHelper.matchesPinnedRow("[Wave of Gratitude1\nFine Motion", target))
        assertTrue(BorrowCardFilterHelper.matchesPinnedRow("[Wave of GratitudeD1\nFine Motion", target))
        assertTrue(BorrowCardFilterHelper.matchesPinnedRow("OwnerPrefix [Wave of GratitudeI\nF1ne Motion", target))
        assertTrue(
            BorrowCardFilterHelper.matchesPinnedRow(
                "[Touching Sleeves Is Good Luck! D1 Matikanefukukitaru",
                "[Touching Sleeves Is Good Luck! ♪] Matikanefukukitaru",
            ),
        )
        // Different epithet or different character must still fail closed.
        assertFalse(BorrowCardFilterHelper.matchesPinnedRow("[Tracen Academy]\nFine Motion", target))
        assertFalse(BorrowCardFilterHelper.matchesPinnedRow("[Grma, Ramen]\nFine Motion", target))
        assertFalse(BorrowCardFilterHelper.matchesPinnedRow("[Wave of Gratitude]\nMejiro Ramonu", target))
        assertFalse(BorrowCardFilterHelper.matchesPinnedRow("[Wave of Gratitude] SomethingElseHere Fine Motion", target))
        assertFalse(BorrowCardFilterHelper.matchesPinnedRow("[Wave of Gratitude]\nFine Motion", ""))

        val scan = navigatorSource().substringAfter("private fun scanPinnedBorrowPool(").substringBefore("/** The rotation switch this launch owes")
        assertTrue(scan.contains("BorrowCardFilterHelper.matchesPinnedRow("), "Pinned borrow scan must use bracket-tolerant matchesPinnedRow")
    }
}
