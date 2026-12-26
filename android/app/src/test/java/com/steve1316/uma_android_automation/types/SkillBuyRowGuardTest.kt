package com.steve1316.uma_android_automation.types

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.opencv.core.Point
import java.io.File

@DisplayName("Skill buy row guards")
class SkillBuyRowGuardTest {
    private val lowerVersions: Map<String, String> =
        mapOf(
            "Clairvoyance" to "Hawkeye",
            "Corner Recovery ◎" to "Corner Recovery ○",
            "Corner Recovery ○" to "Corner Recovery ×",
            "Long Straightaways ◎" to "Long Straightaways ○",
            "Long Straightaways ○" to "Blast Forward",
        )
    private val golds: Set<String> = setOf("Clairvoyance", "Blast Forward")

    private fun covered(name: String): Set<String> = namesCoveredByVerifiedBuy(name, { it in golds }) { lowerVersions[it] }

    @Nested
    @DisplayName("ownedAfterScan() and namesCoveredByVerifiedBuy()")
    inner class StaleFrameTests {
        @Test
        fun `a white read as not obtained from a frame captured before its gold's verified buy stays obtained`() {
            val owned = covered("Clairvoyance")
            assertTrue(ownedAfterScan(scanObtained = false, name = "Hawkeye", ownedThisSession = owned))
        }

        @Test
        fun `an unrelated skill keeps its scan value`() {
            val owned = covered("Clairvoyance")
            assertFalse(ownedAfterScan(scanObtained = false, name = "Swinging Maestro", ownedThisSession = owned))
            assertTrue(ownedAfterScan(scanObtained = true, name = "Swinging Maestro", ownedThisSession = owned))
        }

        @Test
        fun `a fresh obtained read stays obtained`() {
            assertTrue(ownedAfterScan(scanObtained = true, name = "Hawkeye", ownedThisSession = emptySet()))
        }

        @Test
        fun `a verified buy covers itself and every lower version, never a higher one`() {
            assertEquals(setOf("Corner Recovery ○", "Corner Recovery ×"), covered("Corner Recovery ○"))
            assertEquals(setOf("Corner Recovery ◎", "Corner Recovery ○", "Corner Recovery ×"), covered("Corner Recovery ◎"))
        }

        @Test
        fun `a gold listed below its whites is never covered by a white's buy`() {
            assertEquals(setOf("Long Straightaways ○"), covered("Long Straightaways ○"))
            assertEquals(setOf("Long Straightaways ◎", "Long Straightaways ○"), covered("Long Straightaways ◎"))
            assertEquals(setOf("Blast Forward"), covered("Blast Forward"))
        }

        @Test
        fun `a looping chain still ends`() {
            assertEquals(setOf("A", "B"), namesCoveredByVerifiedBuy("A", { false }) { if (it == "A") "B" else "A" })
        }
    }

    @Nested
    @DisplayName("skillUpTapTargetOrSkip()")
    inner class NoPlusTests {
        @Test
        fun `no (+) in the band means no tap, one log line and a dead-tap record`() {
            val dead: MutableSet<String> = mutableSetOf()
            val logs: MutableList<String> = mutableListOf()
            assertNull(skillUpTapTargetOrSkip("Hawkeye", emptyList(), Point(976.0, 1193.0), dead) { logs.add(it) })
            assertEquals(setOf("Hawkeye"), dead)
            assertEquals(1, logs.size)
            assertTrue(logs.single().contains("no (+) on the row"))
        }

        @Test
        fun `a (+) in the band is tapped at the match nearest the computed point`() {
            val dead: MutableSet<String> = mutableSetOf()
            val logs: MutableList<String> = mutableListOf()
            val target = skillUpTapTargetOrSkip("Hawkeye", listOf(Point(976.0, 1240.0), Point(976.0, 1210.0)), Point(976.0, 1193.0), dead) { logs.add(it) }
            assertEquals(Point(976.0, 1210.0), target)
            assertTrue(dead.isEmpty())
            assertTrue(logs.isEmpty())
        }
    }

    @Nested
    @DisplayName("Skill scan speed and lossless accuracy guards")
    inner class ScanSpeedGuards {
        @Test
        fun `shouldScanTitleGlyphs skips 3-template matching only on exact non-tiered skills and never on tiered or noisy reads`() {
            val allSkills =
                setOf(
                    "Swinging Maestro",
                    "Victory Cheer!",
                    "Firm Conditions ○",
                    "Firm Conditions ◎",
                    "Firm Conditions ×",
                    "Corner Recovery ○",
                    "Corner Recovery ◎",
                )
            val tieredBases = extractTieredBaseNames(allSkills)
            assertEquals(setOf("Firm Conditions", "Corner Recovery"), tieredBases)

            // Exact non-tiered skills skip glyph template matching cleanly.
            assertFalse(shouldScanTitleGlyphs("Swinging Maestro", "Swinging Maestro", allSkills, tieredBases))
            assertFalse(shouldScanTitleGlyphs("Victory Cheer!", "Victory Cheer!", allSkills, tieredBases))

            // Tiered bases (even if OCR dropped or garbled the glyph) ALWAYS scan glyphs.
            assertTrue(shouldScanTitleGlyphs("Firm Conditions", "Firm Conditions", allSkills, tieredBases))
            assertTrue(shouldScanTitleGlyphs("Firm Conditions O", "Firm Conditions", allSkills, tieredBases))
            assertTrue(shouldScanTitleGlyphs("Corner Recovery 0", "Corner Recovery", allSkills, tieredBases))

            // Unknown / noisy OCR reads ALWAYS scan glyphs.
            assertTrue(shouldScanTitleGlyphs("Swinging Maestr0", "Swinging Maestr", allSkills, tieredBases))
        }

        @Test
        fun `shipped skills table has zero exact-name overlaps with tiered bases`() {
            var dir: File? = File(System.getProperty("user.dir") ?: ".").absoluteFile
            val rel = "src/data/skills.json"
            while (dir != null && !File(dir, rel).isFile) dir = dir.parentFile
            val json = org.json.JSONObject(File(dir ?: throw AssertionError("$rel not found"), rel).readText())
            val names = json.keys().asSequence().map { json.getJSONObject(it).optString("name_en") }.filter { it.isNotEmpty() }.toSet()
            val tieredBases = extractTieredBaseNames(names)
            assertTrue(tieredBases.isNotEmpty())
            assertEquals(emptySet<String>(), tieredBases.intersect(names))
        }

        @Test
        fun `isRowRelevantToBuyTargets skips unrelated resolved skills while keeping targets, chains, and null OCR`() {
            val chains =
                mapOf(
                    "Firm Conditions ×" to listOf("Firm Conditions ×", "Firm Conditions ○", "Firm Conditions ◎", "Firm Course Menace"),
                    "Firm Conditions ○" to listOf("Firm Conditions ×", "Firm Conditions ○", "Firm Conditions ◎", "Firm Course Menace"),
                    "Firm Conditions ◎" to listOf("Firm Conditions ×", "Firm Conditions ○", "Firm Conditions ◎", "Firm Course Menace"),
                    "Firm Course Menace" to listOf("Firm Conditions ×", "Firm Conditions ○", "Firm Conditions ◎", "Firm Course Menace"),
                    "Corner Recovery ○" to listOf("Corner Recovery ○", "Swinging Maestro"),
                    "Swinging Maestro" to listOf("Corner Recovery ○", "Swinging Maestro"),
                    "Focus" to listOf("Focus", "Concentration"),
                )
            val targets = setOf("Swinging Maestro", "Firm Conditions ◎")

            // Exact targets, chain prerequisites, negative twins, and unreadable (null) OCR stay relevant.
            assertTrue(isRowRelevantToBuyTargets("Swinging Maestro", targets) { chains[it].orEmpty() })
            assertTrue(isRowRelevantToBuyTargets("Corner Recovery ○", targets) { chains[it].orEmpty() })
            assertTrue(isRowRelevantToBuyTargets("Firm Conditions ○", targets) { chains[it].orEmpty() })
            assertTrue(isRowRelevantToBuyTargets("Firm Conditions ×", targets) { chains[it].orEmpty() })
            assertTrue(isRowRelevantToBuyTargets(null, targets) { chains[it].orEmpty() })

            // Unrelated resolved skills are skipped without price OCR.
            assertFalse(isRowRelevantToBuyTargets("Focus", targets) { chains[it].orEmpty() })
            assertFalse(isRowRelevantToBuyTargets("Unstoppable", targets) { chains[it].orEmpty() })
        }

        @Test
        fun `SkillList, SkillListEntry, and SkillPlan wire fast-path guards without weakening buy verification`() {
            var dir: File? = File(System.getProperty("user.dir") ?: ".").absoluteFile
            val base = "android/app/src/main/java/com/steve1316/uma_android_automation"
            while (dir != null && !File(dir, "$base/types/SkillList.kt").isFile) dir = dir.parentFile
            val root = dir ?: throw AssertionError("$base not found")
            val skillListSrc = File(root, "$base/types/SkillList.kt").readText().replace("\r\n", "\n")
            val entrySrc = File(root, "$base/types/SkillListEntry.kt").readText().replace("\r\n", "\n")
            val planSrc = File(root, "$base/bot/SkillPlan.kt").readText().replace("\r\n", "\n")

            assertTrue(skillListSrc.contains("if (skillUpLoc == null) IconObtainedPill.findImageWithBitmap"))
            assertTrue(skillListSrc.contains("shouldScanTitleGlyphs(skillName, baseName, entries.keys, tieredSkillBaseNames)"))
            assertTrue(skillListSrc.contains("isRowRelevantToBuyTargets(cachedCanonical, targetSkillNames)"))
            assertTrue(entrySrc.contains("ignoreWaiting = true"))
            assertTrue(planSrc.contains("targetSkillNames = targetNames"))
            assertTrue(planSrc.contains("onSkippedNonTarget ="))
        }
    }

    @Nested
    @DisplayName("SkillList wiring")
    inner class WiringTests {
        // SkillList needs a live Game, so its call sites are pinned by source.
        private val src: String by lazy {
            var dir: File? = File(System.getProperty("user.dir") ?: ".").absoluteFile
            val rel = "android/app/src/main/java/com/steve1316/uma_android_automation/types/SkillList.kt"
            while (dir != null && !File(dir, rel).isFile) dir = dir.parentFile
            File(dir ?: throw AssertionError("$rel not found"), rel).readText()
        }

        private fun body(signature: String): String {
            val start = src.indexOf(signature)
            assertTrue(start >= 0, signature)
            return src.substring(start, src.indexOf("\n    }", start))
        }

        @Test
        fun `both scan paths apply the owned-this-session set`() {
            for (fn in listOf("fun analyzeSkillListEntry(", "fun analyzeSkillListEntryThreadSafe(")) {
                assertTrue(body(fn).contains("entry.setObtainedByScan(ownedAfterScan(bIsObtained, entry.name, ownedThisSession))"), fn)
            }
        }

        @Test
        fun `only a verified buy feeds the set, and the plan reset keeps it`() {
            assertTrue(body("fun buySkill(").contains("return commitVerifiedBuy(entry, spBefore, result)"))
            val buy = body("internal fun commitVerifiedBuy(")
            val verified = buy.indexOf("entry.markObtained()")
            assertTrue(verified >= 0 && buy.indexOf("ownedThisSession += namesCoveredByVerifiedBuy(highest.name, { entries[it]?.skillData?.bIsGold == true })") > verified)
            assertEquals(1, Regex("ownedThisSession \\+=").findAll(src).count())
            assertTrue(body("fun sellAllSkills(").contains("name !in ownedThisSession"))
        }

        @Test
        fun `a row without a (+) returns before the tap and the zero-landing read`() {
            val buy = body("fun buySkill(")
            val skip = buy.indexOf("relocateSkillUpButton(name, skillUpButtonLocation) ?: return null")
            assertTrue(skip >= 0 && skip < buy.indexOf("val zeroLandingCheckable") && skip < buy.indexOf("entry.buy(tapTarget)"))
            assertTrue(body("private fun relocateSkillUpButton(").contains("?: return null"))
        }

        @Test
        fun `confirmAndExitSkillList never presses Back after a failed Confirm and treats unsaved exit dialog as uncommitted`() {
            // Case 1: Confirm click fails on all attempts -> Back is NEVER tapped and result is false.
            var backClicksOnFailedConfirm = 0
            var confirmAttempts = 0
            val failedConfirm =
                confirmAndExitSkillList(
                    maxAttempts = 3,
                    clickConfirm = {
                        confirmAttempts++
                        false
                    },
                    waitAfterConfirm = {},
                    drainDialogs = { emptyList() },
                    clickBack = {
                        backClicksOnFailedConfirm++
                        true
                    },
                    waitAfterBack = {},
                    waitSettle = {},
                    isStillOnSkillList = { true },
                )
            assertFalse(failedConfirm, "rejected Confirm clicks must return false")
            assertEquals(3, confirmAttempts)
            assertEquals(0, backClicksOnFailedConfirm, "Back must never be tapped when Confirm failed")

            // Case 2: Confirm click returned true, but Back summoned skill_list_confirm_exit -> returns false (uncommitted).
            var drainRound = 0
            val unsavedExit =
                confirmAndExitSkillList(
                    maxAttempts = 3,
                    clickConfirm = { true },
                    waitAfterConfirm = {},
                    drainDialogs = {
                        drainRound++
                        if (drainRound == 2) listOf("skill_list_confirm_exit") else emptyList()
                    },
                    clickBack = { true },
                    waitAfterBack = {},
                    waitSettle = {},
                    isStillOnSkillList = { false },
                )
            assertFalse(unsavedExit, "post-Back skill_list_confirm_exit proves picks were uncommitted and must return false")

            // Case 3: Confirm fails once, succeeds on attempt 2, Back exits cleanly without unsaved prompt -> returns true.
            var retryAttempt = 0
            var exited = false
            val recoveredOnRetry =
                confirmAndExitSkillList(
                    maxAttempts = 3,
                    clickConfirm = {
                        retryAttempt++
                        retryAttempt >= 2
                    },
                    waitAfterConfirm = {},
                    drainDialogs = { listOf("skills_learned") },
                    clickBack = {
                        exited = true
                        true
                    },
                    waitAfterBack = {},
                    waitSettle = {},
                    isStillOnSkillList = { !exited },
                )
            assertTrue(recoveredOnRetry, "Confirm succeeding on retry and exiting cleanly must return true")
            assertEquals(2, retryAttempt)

            // Case 4: Attempt 1 confirms purchases (drains skills_learned, Confirm now greyed out), Back misses on attempt 1 ->
            // attempt 2 must still retry Back without requiring Confirm again and return true once exited.
            var case4Confirms = 0
            var case4Backs = 0
            var case4Exited = false
            val retriedBackAfterCommit =
                confirmAndExitSkillList(
                    maxAttempts = 3,
                    clickConfirm = {
                        case4Confirms++
                        case4Confirms == 1
                    },
                    waitAfterConfirm = {},
                    drainDialogs = { if (case4Confirms == 1 && case4Backs == 0) listOf("skills_learned") else emptyList() },
                    clickBack = {
                        case4Backs++
                        if (case4Backs >= 2) case4Exited = true
                        case4Backs >= 2
                    },
                    waitAfterBack = {},
                    waitSettle = {},
                    isStillOnSkillList = { !case4Exited },
                )
            assertTrue(retriedBackAfterCommit, "missed Back after confirmed purchase must retry Back even when Confirm is now disabled")
            assertEquals(1, case4Confirms, "Confirm must not be required again after purchase dialogs already ran")
            assertEquals(2, case4Backs)
        }

        @Test
        fun `confirmAndExitSkillList blocks Back on empty drain, requires skills_learned to skip Confirm, honours stop, and cancelAndExitSkillList rejects failed Back`() {
            // 1. Accepted Confirm + rejected Learn (empty drain) must NEVER tap Back or commit.
            var backsOnEmptyDrain = 0
            val emptyDrainResult =
                confirmAndExitSkillList(
                    maxAttempts = 3,
                    clickConfirm = { true },
                    waitAfterConfirm = {},
                    drainDialogs = { emptyList() },
                    clickBack = {
                        backsOnEmptyDrain++
                        true
                    },
                    waitAfterBack = {},
                    waitSettle = {},
                    isStillOnSkillList = { false },
                )
            assertFalse(emptyDrainResult, "empty purchase dialog drain must not commit")
            assertEquals(0, backsOnEmptyDrain, "empty purchase dialog drain must never reach Back")

            // 2. Seeing skill_list_confirmation without skills_learned must NOT mark purchases committed on retry.
            var confirmCount = 0
            var drainCount = 0
            val confirmationOnlyRetry =
                confirmAndExitSkillList(
                    maxAttempts = 2,
                    clickConfirm = {
                        confirmCount++
                        true
                    },
                    waitAfterConfirm = {},
                    drainDialogs = {
                        drainCount++
                        if (drainCount == 1) listOf("skill_list_confirmation") else emptyList()
                    },
                    clickBack = { false },
                    waitAfterBack = {},
                    waitSettle = {},
                    isStillOnSkillList = { true },
                )
            assertFalse(confirmationOnlyRetry)
            assertEquals(2, confirmCount, "skill_list_confirmation alone must not skip Confirm on retry")

            // 3. Stop raised before Back prevents tapping Back in confirmAndExitSkillList, while onServerCommitted still records skills_learned.
            var stopped = false
            var backsAfterStop = 0
            var serverCommittedNotified = false
            val stoppedResult =
                confirmAndExitSkillList(
                    maxAttempts = 2,
                    clickConfirm = { true },
                    waitAfterConfirm = {},
                    drainDialogs = {
                        stopped = true
                        listOf("skills_learned")
                    },
                    clickBack = {
                        backsAfterStop++
                        true
                    },
                    waitAfterBack = {},
                    waitSettle = {},
                    isStillOnSkillList = { false },
                    isStopped = { stopped },
                    onServerCommitted = { serverCommittedNotified = true },
                )
            assertFalse(stoppedResult)
            assertEquals(0, backsAfterStop, "stop raised before Back must suppress Back tap")
            assertTrue(serverCommittedNotified, "skills_learned must notify onServerCommitted even when exit fails")

            // 4. cancelAndExitSkillList must never return true when Back click was rejected, even if two visibility probes miss.
            var cancelBacks = 0
            val failedBackCancel =
                cancelAndExitSkillList(
                    maxAttempts = 2,
                    clickReset = { true },
                    clickBack = {
                        cancelBacks++
                        false
                    },
                    drainDialogs = {},
                    waitAfterReset = {},
                    waitAfterBack = {},
                    waitSettle = {},
                    isStillOnSkillList = { false },
                )
            assertFalse(failedBackCancel, "rejected Back in cancelAndExitSkillList must never report exited")
            assertEquals(2, cancelBacks)

            // 5. confirmAndExit uses a dialog-free isStillOnSkillList check that treats any visible dialog banner as still on screen.
            var dir: java.io.File? = java.io.File(System.getProperty("user.dir") ?: ".").absoluteFile
            var skillListFile: java.io.File? = null
            repeat(8) {
                val f = java.io.File(dir, "android/app/src/main/java/com/steve1316/uma_android_automation/types/SkillList.kt")
                if (f.isFile) skillListFile = f
                dir = dir?.parentFile
            }
            val src = skillListFile!!.readText().replace("\r\n", "\n")
            val confirmFn = src.substringAfter("fun confirmAndExit(): Boolean {").substringBefore("fun cancelAndExit(): Boolean {")
            assertFalse(confirmFn.contains("isStillOnSkillList = { checkSkillListScreen() }"), "confirmAndExit must not call dialog-dismissing checkSkillListScreen inside isStillOnSkillList")
            assertTrue(confirmFn.contains("isSkillListScreenVisible(b) || DialogUtils.check(game.imageUtils, sourceBitmap = b)"))
            assertTrue(confirmFn.contains("isStopped = {"))
        }
    }
}
