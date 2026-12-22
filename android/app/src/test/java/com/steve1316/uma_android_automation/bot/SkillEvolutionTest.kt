package com.steve1316.uma_android_automation.bot

import com.steve1316.uma_android_automation.BetweenRunRecovery
import com.steve1316.uma_android_automation.CareerLaunchNavigator.LaunchScreenState
import com.steve1316.uma_android_automation.PostEvolutionCutInStep
import com.steve1316.uma_android_automation.PostRunRedetects
import com.steve1316.uma_android_automation.components.ButtonCancel
import com.steve1316.uma_android_automation.components.ButtonConfirm
import com.steve1316.uma_android_automation.components.DialogObjects
import com.steve1316.uma_android_automation.components.DialogSkillEvolution
import com.steve1316.uma_android_automation.components.DialogUtils
import com.steve1316.uma_android_automation.detectSkillEvolutionScreen
import com.steve1316.uma_android_automation.postEvolutionCutInStep
import com.steve1316.uma_android_automation.utils.FixturePng
import com.steve1316.uma_android_automation.utils.PostCareerScreenProbes
import com.steve1316.uma_android_automation.utils.SparkPixelSampler
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import java.io.File
import kotlin.math.abs

@DisplayName("Skill Evolution dialog")
class SkillEvolutionTest {
    private val white = rgb(248, 248, 248)
    private val green = rgb(120, 200, 20)
    private val grey = rgb(175, 175, 175)
    private val orange = rgb(245, 185, 70)
    private val pink = rgb(245, 170, 210)

    private fun rgb(r: Int, g: Int, b: Int): Int = (0xFF shl 24) or (r shl 16) or (g shl 8) or b

    private fun canvas(width: Int = 1080, height: Int = 1920, fill: Int = white): IntArray = IntArray(width * height) { fill }

    private fun fillRect(buf: IntArray, width: Int, height: Int, x0: Int, y0: Int, x1: Int, y1: Int, color: Int) {
        val sx0 = x0.coerceIn(0, width - 1)
        val sx1 = x1.coerceIn(0, width - 1)
        val sy0 = y0.coerceIn(0, height - 1)
        val sy1 = y1.coerceIn(0, height - 1)
        for (y in sy0..sy1) {
            val row = y * width
            for (x in sx0..sx1) buf[row + x] = color
        }
    }

    private fun samplerOf(buf: IntArray, width: Int): SparkPixelSampler = SparkPixelSampler { x, y -> buf[y * width + x] }

    private fun drawBlock(
        buf: IntArray,
        width: Int,
        height: Int,
        topY: Int,
        optionCount: Int,
        selectedOptionIndex: Int? = null,
        dontEvolveSelected: Boolean = false,
    ): List<Int> {
        // Current skill orange card.
        fillRect(buf, width, height, 120, topY, 960, topY + 95, orange)
        // Green down arrows centred below the current skill.
        fillRect(buf, width, height, 495, topY + 110, 585, topY + 145, green)
        val optionCenters = mutableListOf<Int>()
        var y = topY + 165
        for (i in 0 until optionCount) {
            fillRect(buf, width, height, 240, y, 950, y + 95, pink)
            val cy = y + 48
            optionCenters += cy
            if (selectedOptionIndex == i) {
                fillRect(buf, width, height, 155, cy - 18, 191, cy + 18, green)
            }
            y += 115
        }
        // "Don't evolve" row at the end of the block.
        val dontCy = y + 40
        if (dontEvolveSelected) {
            fillRect(buf, width, height, 155, dontCy - 18, 191, dontCy + 18, green)
        }
        optionCenters += dontCy
        return optionCenters
    }

    private class FakeSkillEvolutionDevice(
        private val pages: MutableList<MutableList<FakeBlock>>,
        private val readableCards: Boolean = true,
        private val hasFollowUpConfirm: Boolean = false,
        private val confirmCloseDelayFrames: Int = 0,
        private val optionTapApplies: Boolean = true,
        private val dontEvolveTapApplies: Boolean = true,
        private val interruptBeforeConfirmOnCapture: Int? = null,
        private var followUpPendingFrames: Int = 0,
        private val followUpEvolves: Boolean = false,
        private val followUpTapsNeeded: Int = 1,
        private val throwAfterConfirm: Boolean = false,
        private val confirmTapDispatched: Boolean = true,
        private val onConfirmTap: (Boolean) -> Boolean = { it },
    ) : SkillEvolutionDevice {
        data class FakeBlock(
            val skillName: String,
            val optionY: Double,
            val dontEvolveY: Double,
            var selectedOption: Boolean = false,
            var selectedDontEvolve: Boolean = false,
        )

        var currentPage = 0
        var dialogOpen = true
        var followUpOpen = false
        var remainingCloseDelayFrames = 0
        var totalWaitSeconds = 0.0
        var captureCount = 0
        val taps = mutableListOf<Triple<Double, Double, String>>()
        var confirmTaps = 0
        var followUpTaps = 0
        var scrollDowns = 0
        var scrollToTops = 0

        private fun allSelected(): Boolean = pages.flatten().all { it.selectedOption || it.selectedDontEvolve }

        override fun captureFrame(): SkillEvolutionFrame {
            captureCount++
            check(!throwAfterConfirm || confirmTaps == 0) { "capture failed" }
            if (interruptBeforeConfirmOnCapture != null && captureCount >= interruptBeforeConfirmOnCapture) {
                return SkillEvolutionFrame(
                    isSkillEvolutionDialog = false,
                    isFollowUpConfirmDialog = true,
                    confirmEnabled = true,
                    blocks = emptyList(),
                    dontEvolveRows = emptyList(),
                )
            }
            if (remainingCloseDelayFrames > 0) {
                remainingCloseDelayFrames--
                if (remainingCloseDelayFrames == 0) {
                    dialogOpen = false
                    if (hasFollowUpConfirm) followUpOpen = true
                }
            }
            if (!dialogOpen && followUpOpen && followUpPendingFrames > 0) {
                followUpPendingFrames--
                return SkillEvolutionFrame(
                    isSkillEvolutionDialog = false,
                    isFollowUpConfirmDialog = false,
                    confirmEnabled = false,
                    blocks = emptyList(),
                    dontEvolveRows = emptyList(),
                    isFollowUpPending = true,
                )
            }
            if (!dialogOpen) {
                return SkillEvolutionFrame(
                    isSkillEvolutionDialog = false,
                    isFollowUpConfirmDialog = followUpOpen,
                    confirmEnabled = false,
                    blocks = emptyList(),
                    dontEvolveRows = emptyList(),
                    followUpEvolves = followUpOpen && followUpEvolves,
                )
            }
            val visible = pages[currentPage]
            val blocks =
                if (readableCards) {
                    visible.map { EvolutionBlockOption(173.0, it.optionY, it.selectedOption, it.skillName) }
                } else {
                    emptyList()
                }
            val dontRows = visible.map { DontEvolveRow(173.0, it.dontEvolveY, it.selectedDontEvolve, blockAlreadySelected = it.selectedOption) }
            val sig = "p=$currentPage|en=${allSelected()}|" + visible.joinToString(",") { "${it.skillName}:${it.selectedOption}:${it.selectedDontEvolve}" }
            return SkillEvolutionFrame(
                isSkillEvolutionDialog = true,
                isFollowUpConfirmDialog = false,
                confirmEnabled = allSelected(),
                blocks = blocks,
                dontEvolveRows = dontRows,
                frameSignature = sig,
            )
        }

        override fun pressOption(x: Double, y: Double, label: String): Boolean {
            taps += Triple(x, y, label)
            val visible = pages[currentPage]
            val opt = visible.firstOrNull { abs(it.optionY - y) <= 25.0 }
            if (opt != null) {
                if (optionTapApplies) {
                    opt.selectedOption = true
                    opt.selectedDontEvolve = false
                }
                return true
            }
            val dont = visible.firstOrNull { abs(it.dontEvolveY - y) <= 25.0 }
            if (dont != null) {
                if (dontEvolveTapApplies) {
                    dont.selectedDontEvolve = true
                    dont.selectedOption = false
                }
                return true
            }
            return true
        }

        override fun tapConfirm(): Boolean {
            confirmTaps++
            if (!confirmTapDispatched) return onConfirmTap(false)
            if (allSelected()) {
                if (confirmCloseDelayFrames > 0) {
                    // Add 1 so N captures see the dialog still open and capture N+1 sees it closed.
                    remainingCloseDelayFrames = confirmCloseDelayFrames + 1
                } else {
                    dialogOpen = false
                    if (hasFollowUpConfirm) followUpOpen = true
                }
            }
            return onConfirmTap(true)
        }

        override fun tapFollowUpConfirm(): Boolean {
            followUpTaps++
            if (followUpTaps >= followUpTapsNeeded) followUpOpen = false
            return true
        }

        override fun scrollDown(): Boolean {
            scrollDowns++
            if (currentPage + 1 < pages.size) currentPage++
            return true
        }

        override fun scrollToTop(): Boolean {
            scrollToTops++
            currentPage = 0
            return true
        }

        override fun waitSeconds(seconds: Double) {
            totalWaitSeconds += seconds
        }

        var stopRequested = false

        override fun shouldStop(): Boolean = stopRequested
    }

    @Nested
    @DisplayName("Recognition and button state")
    inner class RecognitionTests {
        @Test
        fun `DialogSkillEvolution is registered and does not collide with any other dialog title`() {
            assertEquals(DialogSkillEvolution, DialogObjects.map["skill_evolution"])
            assertEquals("Skill Evolution", DialogSkillEvolution.title)
            assertEquals(ButtonCancel, DialogSkillEvolution.closeButton)
            assertEquals(ButtonConfirm, DialogSkillEvolution.okButton)
            assertEquals(listOf(ButtonCancel, ButtonConfirm), DialogSkillEvolution.buttons)
            assertEquals(DialogSkillEvolution.title, DialogUtils.matchDialogTitle("Skill Evolution"))
            for (other in DialogObjects.items.filter { it != DialogSkillEvolution }) {
                assertFalse(DialogUtils.matchDialogTitle(other.title) == DialogSkillEvolution.title, other.title)
            }
        }

        @Test
        fun `isSkillEvolutionTitle accepts OCR variations and rejects unrelated titles`() {
            for (good in listOf("Skill Evolution", "SKILL EVOLUTION", "Skill Ev0lution", "Skil Evolution")) {
                assertTrue(isSkillEvolutionTitle(good), good)
            }
            for (bad in listOf(
                null,
                "",
                "Skill Details",
                "Skills Learned",
                "Confirmation",
                "Career Complete",
                "Skill Evolution Confirmation",
                "Confirm Skill Evolution",
                "Skill Evolution Complete",
                "Skill Evolution Details",
                "Evolution Skill",
            )) {
                assertFalse(isSkillEvolutionTitle(bad), "$bad")
            }
        }

        @Test
        fun `isDontEvolveText matches the fallback row and ignores skill names`() {
            for (good in listOf("Don't evolve", "Dont evolve", "Do not evolve", "Don't evoIve")) {
                assertTrue(isDontEvolveText(good), good)
            }
            for (bad in listOf("", "Glittering Star", "Skill Evolution", "Select skill evolutions.")) {
                assertFalse(isDontEvolveText(bad), bad)
            }
        }

        @Test
        fun `Confirm button classifier tells enabled green from greyed out`() {
            val enabledBuf = canvas()
            fillRect(enabledBuf, 1080, 1920, 560, 1680, 960, 1775, green)
            assertTrue(isSkillEvolutionConfirmEnabled(samplerOf(enabledBuf, 1080), 1080, 1920, 760.0, 1728.0))

            val disabledBuf = canvas()
            fillRect(disabledBuf, 1080, 1920, 560, 1680, 960, 1775, grey)
            assertFalse(isSkillEvolutionConfirmEnabled(samplerOf(disabledBuf, 1080), 1080, 1920, 760.0, 1728.0))
        }
    }

    @Nested
    @DisplayName("Layout analysis")
    inner class LayoutAnalysisTests {
        @Test
        fun `picks the first pink evolution option directly under the green arrows and never Don't evolve`() {
            val buf = canvas()
            val ys = drawBlock(buf, 1080, 1920, topY = 300, optionCount = 2)
            val ocr =
                listOf(
                    EvolutionOcrBlock(320, 370, 260, "Original Gold Skill"),
                    EvolutionOcrBlock(ys[0] - 20, ys[0] + 20, 260, "Glittering Star"),
                    EvolutionOcrBlock(ys[1] - 20, ys[1] + 20, 260, "Alternate Evolution"),
                    EvolutionOcrBlock(ys[2] - 20, ys[2] + 20, 260, "Don't evolve"),
                )
            val (blocks, dontRows) = analyzeSkillEvolutionFrame(samplerOf(buf, 1080), 1080, 1920, ocr, listTopY = 260, listBottomY = 1470)
            assertEquals(1, blocks.size)
            assertEquals("Glittering Star", blocks[0].skillName)
            assertFalse(blocks[0].selected)
            assertTrue(abs(blocks[0].tapY - ys[0]) <= 12.0, "expected first option y=${ys[0]}, got ${blocks[0].tapY}")
            assertEquals(1, dontRows.size)
            assertTrue(abs(dontRows[0].tapY - ys[2]) <= 12.0)
        }

        @Test
        fun `detects two blocks on one frame with independent selection states`() {
            val buf = canvas()
            val ys1 = drawBlock(buf, 1080, 1920, topY = 280, optionCount = 1, selectedOptionIndex = 0)
            val ys2 = drawBlock(buf, 1080, 1920, topY = 760, optionCount = 1, selectedOptionIndex = null)
            val ocr =
                listOf(
                    EvolutionOcrBlock(ys1[0] - 20, ys1[0] + 20, 260, "Glittering Star"),
                    EvolutionOcrBlock(ys1[1] - 20, ys1[1] + 20, 260, "Don't evolve"),
                    EvolutionOcrBlock(ys2[0] - 20, ys2[0] + 20, 260, "Lightning Step"),
                    EvolutionOcrBlock(ys2[1] - 20, ys2[1] + 20, 260, "Don't evolve"),
                )
            val (blocks, dontRows) = analyzeSkillEvolutionFrame(samplerOf(buf, 1080), 1080, 1920, ocr, listTopY = 260, listBottomY = 1470)
            assertEquals(2, blocks.size)
            assertEquals("Glittering Star", blocks[0].skillName)
            assertTrue(blocks[0].selected)
            assertEquals("Lightning Step", blocks[1].skillName)
            assertFalse(blocks[1].selected)
            assertEquals(2, dontRows.size)
        }

        @Test
        fun `unreadable cards still surface Don't evolve rows for the fallback and ignore tall merged OCR blocks`() {
            val buf = canvas()
            val ocr =
                listOf(
                    EvolutionOcrBlock(620, 660, 260, "Don't evolve"),
                    EvolutionOcrBlock(1120, 1160, 260, "Don't evolve"),
                    // Merged paragraph / full-crop block taller than a single row must be ignored.
                    EvolutionOcrBlock(300, 1400, 260, "Don't evolve\nSelect skill evolutions."),
                )
            val (blocks, dontRows) = analyzeSkillEvolutionFrame(samplerOf(buf, 1080), 1080, 1920, ocr, listTopY = 260, listBottomY = 1470)
            assertTrue(blocks.isEmpty())
            assertEquals(2, dontRows.size)
        }

        @Test
        fun `radio selection detection works across horizontal offsets in the left radio strip`() {
            val buf = canvas()
            // Place a green selected radio at x = 115 (58px left of default 173px) and another at x = 215 (42px right).
            fillRect(buf, 1080, 1920, 97, 482, 133, 518, green)
            fillRect(buf, 1080, 1920, 197, 782, 233, 818, green)
            assertTrue(isEvolutionRadioSelected(samplerOf(buf, 1080), 1080, 1920, 173.0, 500))
            assertTrue(isEvolutionRadioSelected(samplerOf(buf, 1080), 1080, 1920, 173.0, 800))
            assertFalse(isEvolutionRadioSelected(samplerOf(buf, 1080), 1080, 1920, 173.0, 1100))
        }

        @Test
        fun `follow-up filter rejects managed between-run dialogs and purchase prompts`() {
            assertTrue(isAllowedSkillEvolutionFollowUpTitle("Confirmation"))
            assertTrue(isAllowedSkillEvolutionFollowUpTitle(null))
            assertFalse(isAllowedSkillEvolutionFollowUpTitle("Skill Evolution"))
            assertFalse(isAllowedSkillEvolutionFollowUpTitle("Data Update"))
            assertFalse(isAllowedSkillEvolutionFollowUpTitle("Application Updated"))
            assertFalse(isAllowedSkillEvolutionFollowUpTitle("Date Changed"))
            assertFalse(isAllowedSkillEvolutionFollowUpTitle("Session Error"))
            assertFalse(isAllowedSkillEvolutionFollowUpTitle("Purchase Carats"))
            assertFalse(isAllowedSkillEvolutionFollowUpTitle("Age Confirmation"))
        }

        private fun loadPostCareerFixture(name: String): FixturePng {
            val stream = requireNotNull(javaClass.getResourceAsStream("/fixtures/postcareer/$name.png")) { "missing fixture postcareer/$name.png" }
            return stream.use { FixturePng.read(it) }
        }

        @Test
        fun `real two-skill top capture targets the left radio circle for block 1 and skips the bottom-clipped block 2`() {
            val img = loadPostCareerFixture("skill_evolution_two_top")
            val sampler = SparkPixelSampler { x, y -> img.getRGB(x, y) }
            val ocr =
                listOf(
                    EvolutionOcrBlock(620, 665, 290, "Very Important Positioning"),
                    EvolutionOcrBlock(885, 925, 180, "Don't evolve"),
                    EvolutionOcrBlock(1430, 1470, 290, "Speedy Santa"),
                )
            val (blocks, dontRows) = analyzeSkillEvolutionFrame(sampler, img.width, img.height, ocr, listTopY = 260, listBottomY = 1555)
            assertEquals(1, blocks.size, "Bottom-clipped second block must wait for scroll instead of emitting a truncated tap target: $blocks")
            assertEquals("Very Important Positioning", blocks[0].skillName)
            assertTrue(blocks[0].tapX in 70.0..125.0, "Tap X must land inside the left radio circle (59..132), got ${blocks[0].tapX}")
            assertTrue(abs(blocks[0].tapY - 702.0) <= 15.0, "Expected block 1 center near 702, got ${blocks[0].tapY}")
            assertFalse(blocks[0].selected)
            assertEquals(1, dontRows.size)
            assertFalse(dontRows[0].selected)
            assertTrue(dontRows[0].tapX in 85.0..140.0, "Don't evolve tap X should stay in radio column, got ${dontRows[0].tapX}")
        }

        @Test
        fun `real two-skill scrolled capture exposes block 2 in the radio column and detects block 1 selection`() {
            val img = loadPostCareerFixture("skill_evolution_two_scrolled")
            val sampler = SparkPixelSampler { x, y -> img.getRGB(x, y) }
            val ocr =
                listOf(
                    EvolutionOcrBlock(430, 475, 290, "Very Important Positioning"),
                    EvolutionOcrBlock(690, 730, 180, "Don't evolve"),
                    EvolutionOcrBlock(1245, 1290, 290, "Speedy Santa"),
                )
            val (blocks, dontRows) = analyzeSkillEvolutionFrame(sampler, img.width, img.height, ocr, listTopY = 260, listBottomY = 1555)
            assertEquals(2, blocks.size, "Both full pink evolution cards must be detected after scrolling: $blocks")
            assertEquals("Speedy Santa", blocks[1].skillName)
            assertTrue(blocks[1].tapX in 70.0..125.0, "Block 2 tap X must land inside the left radio circle (59..132), got ${blocks[1].tapX}")
            assertTrue(abs(blocks[1].tapY - 1326.0) <= 15.0, "Expected block 2 center near 1326, got ${blocks[1].tapY}")
            assertFalse(blocks[1].selected)
            assertEquals(1, dontRows.size)
            assertTrue(dontRows[0].selected, "Selected green radio dot at x=72..118, y=710 must be detected")
        }
    }

    @Nested
    @DisplayName("Runner flows")
    inner class RunnerTests {
        @Test
        fun `one-skill case selects the first evolution option, confirms, handles follow-up, and logs CAREER_END`() {
            val device =
                FakeSkillEvolutionDevice(
                    pages = mutableListOf(mutableListOf(FakeSkillEvolutionDevice.FakeBlock("Glittering Star", optionY = 510.0, dontEvolveY = 740.0))),
                    hasFollowUpConfirm = true,
                )
            val logs = mutableListOf<String>()
            val outcome = SkillEvolutionRunner.resolve(device) { logs += it }
            assertEquals(SkillEvolutionOutcome.Confirmed, outcome)
            assertEquals(1, device.taps.size)
            assertEquals("skill_evolution_option", device.taps[0].third)
            assertEquals(510.0, device.taps[0].second)
            assertEquals(1, device.confirmTaps)
            assertEquals(1, device.followUpTaps)
            assertTrue(logs.any { it.contains("[CAREER_END]") && it.contains("Glittering Star") }, logs.toString())
            assertTrue(logs.any { it.contains("[CAREER_END]") && it.contains("follow-up") }, logs.toString())
        }

        @Test
        fun `two-skill case on one screen selects both evolution options before confirming`() {
            val device =
                FakeSkillEvolutionDevice(
                    pages =
                        mutableListOf(
                            mutableListOf(
                                FakeSkillEvolutionDevice.FakeBlock("Glittering Star", optionY = 480.0, dontEvolveY = 620.0),
                                FakeSkillEvolutionDevice.FakeBlock("Lightning Step", optionY = 980.0, dontEvolveY = 1120.0),
                            ),
                        ),
                )
            val logs = mutableListOf<String>()
            val outcome = SkillEvolutionRunner.resolve(device) { logs += it }
            assertEquals(SkillEvolutionOutcome.Confirmed, outcome)
            assertEquals(listOf(480.0, 980.0), device.taps.map { it.second })
            assertEquals(0, device.scrollDowns)
            assertEquals(1, device.confirmTaps)
            assertTrue(logs.any { it.contains("[CAREER_END]") && it.contains("Glittering Star") })
            assertTrue(logs.any { it.contains("[CAREER_END]") && it.contains("Lightning Step") })
        }

        @Test
        fun `two-skill case across scroll selects block 1, scrolls, selects block 2, and confirms`() {
            val device =
                FakeSkillEvolutionDevice(
                    pages =
                        mutableListOf(
                            mutableListOf(FakeSkillEvolutionDevice.FakeBlock("Glittering Star", optionY = 500.0, dontEvolveY = 720.0)),
                            mutableListOf(FakeSkillEvolutionDevice.FakeBlock("Lightning Step", optionY = 520.0, dontEvolveY = 740.0)),
                        ),
                )
            val logs = mutableListOf<String>()
            val outcome = SkillEvolutionRunner.resolve(device) { logs += it }
            assertEquals(SkillEvolutionOutcome.Confirmed, outcome)
            assertEquals(1, device.scrollDowns)
            assertEquals(listOf(500.0, 520.0), device.taps.map { it.second })
            assertEquals(1, device.confirmTaps)
            assertTrue(logs.any { it.contains("[CAREER_END]") && it.contains("Glittering Star") })
            assertTrue(logs.any { it.contains("[CAREER_END]") && it.contains("Lightning Step") })
        }

        @Test
        fun `unreadable evolution cards fall back to Don't evolve across blocks and still confirm`() {
            val device =
                FakeSkillEvolutionDevice(
                    pages =
                        mutableListOf(
                            mutableListOf(FakeSkillEvolutionDevice.FakeBlock("Hidden 1", optionY = 500.0, dontEvolveY = 720.0)),
                            mutableListOf(FakeSkillEvolutionDevice.FakeBlock("Hidden 2", optionY = 520.0, dontEvolveY = 740.0)),
                        ),
                    readableCards = false,
                )
            val logs = mutableListOf<String>()
            val outcome = SkillEvolutionRunner.resolve(device) { logs += it }
            assertEquals(SkillEvolutionOutcome.FallbackConfirmed, outcome)
            assertEquals(listOf(720.0, 740.0), device.taps.map { it.second })
            assertTrue(device.taps.all { it.third == "skill_evolution_dont_evolve" })
            assertEquals(1, device.confirmTaps)
            assertTrue(logs.any { it.contains("[CAREER_END]") && it.contains("falling back to \"Don't evolve\"") }, logs.toString())
            assertEquals(2, logs.count { it.contains("[CAREER_END]") && it.contains("selected \"Don't evolve\"") })
        }

        @Test
        fun `user stop exits immediately without tapping or confirming`() {
            val device =
                FakeSkillEvolutionDevice(
                    pages = mutableListOf(mutableListOf(FakeSkillEvolutionDevice.FakeBlock("Glittering Star", optionY = 500.0, dontEvolveY = 720.0))),
                ).apply { stopRequested = true }
            val outcome = SkillEvolutionRunner.resolve(device) {}
            assertEquals(SkillEvolutionOutcome.LeftDialog, outcome)
            assertTrue(device.taps.isEmpty())
            assertEquals(0, device.confirmTaps)
        }

        @Test
        fun `delayed close after Confirm waits through server latency and succeeds`() {
            val device =
                FakeSkillEvolutionDevice(
                    pages = mutableListOf(mutableListOf(FakeSkillEvolutionDevice.FakeBlock("Glittering Star", optionY = 500.0, dontEvolveY = 720.0))),
                    confirmCloseDelayFrames = 14,
                )
            val outcome = SkillEvolutionRunner.resolve(device) {}
            assertEquals(SkillEvolutionOutcome.Confirmed, outcome)
            assertEquals(1, device.confirmTaps)
            assertTrue(device.totalWaitSeconds >= 7.0, "Expected >= 7s wait, got ${device.totalWaitSeconds}")
        }

        @Test
        fun `dialog stuck open after Confirm fails after roughly ten seconds of bounded polling`() {
            val device =
                FakeSkillEvolutionDevice(
                    pages = mutableListOf(mutableListOf(FakeSkillEvolutionDevice.FakeBlock("Glittering Star", optionY = 500.0, dontEvolveY = 720.0))),
                    confirmCloseDelayFrames = 100,
                )
            val outcome = SkillEvolutionRunner.resolve(device) {}
            assertTrue(outcome is SkillEvolutionOutcome.Failed, "Expected failure, got $outcome")
            assertEquals(1, device.confirmTaps)
            // Initial option tap (0.6s) + post-Confirm wait (~10s).
            val postConfirmWait = device.totalWaitSeconds - 0.6
            assertTrue(postConfirmWait in 9.5..11.5, "Expected ~10s post-Confirm wait, got $postConfirmWait")
        }

        @Test
        fun `non-evolution dialog appearing before Confirm returns LeftDialog without tapping Confirm`() {
            // Simulates a Data Update or unrelated dialog taking over before Confirm is tapped,
            // both on entry and mid-selection after an option tap.
            val immediate =
                FakeSkillEvolutionDevice(
                    pages = mutableListOf(mutableListOf(FakeSkillEvolutionDevice.FakeBlock("Glittering Star", optionY = 500.0, dontEvolveY = 720.0))),
                    interruptBeforeConfirmOnCapture = 1,
                )
            assertEquals(SkillEvolutionOutcome.LeftDialog, SkillEvolutionRunner.resolve(immediate) {})
            assertEquals(0, immediate.confirmTaps)
            assertEquals(0, immediate.followUpTaps)
            assertTrue(immediate.taps.isEmpty())

            val midSelection =
                FakeSkillEvolutionDevice(
                    pages =
                        mutableListOf(
                            mutableListOf(
                                FakeSkillEvolutionDevice.FakeBlock("Glittering Star", optionY = 480.0, dontEvolveY = 620.0),
                                FakeSkillEvolutionDevice.FakeBlock("Lightning Step", optionY = 980.0, dontEvolveY = 1120.0),
                            ),
                        ),
                    interruptBeforeConfirmOnCapture = 2,
                )
            assertEquals(SkillEvolutionOutcome.LeftDialog, SkillEvolutionRunner.resolve(midSelection) {})
            assertEquals(1, midSelection.taps.size)
            assertEquals(0, midSelection.confirmTaps)
            assertEquals(0, midSelection.followUpTaps)
        }

        @Test
        fun `repeated ineffective evolution option taps switch to fallback after two tries`() {
            val device =
                FakeSkillEvolutionDevice(
                    pages = mutableListOf(mutableListOf(FakeSkillEvolutionDevice.FakeBlock("Glittering Star", optionY = 500.0, dontEvolveY = 720.0))),
                    optionTapApplies = false,
                    dontEvolveTapApplies = true,
                )
            val outcome = SkillEvolutionRunner.resolve(device) {}
            assertEquals(SkillEvolutionOutcome.FallbackConfirmed, outcome)
            assertEquals(2, device.taps.count { it.third == "skill_evolution_option" })
            assertEquals(1, device.taps.count { it.third == "skill_evolution_dont_evolve" })
            assertEquals(1, device.confirmTaps)
        }

        @Test
        fun `repeated ineffective fallback taps fail after two tries instead of exhausting step limit`() {
            val device =
                FakeSkillEvolutionDevice(
                    pages = mutableListOf(mutableListOf(FakeSkillEvolutionDevice.FakeBlock("Hidden 1", optionY = 500.0, dontEvolveY = 720.0))),
                    readableCards = false,
                    dontEvolveTapApplies = false,
                )
            val outcome = SkillEvolutionRunner.resolve(device) {}
            assertTrue(outcome is SkillEvolutionOutcome.Failed, "Expected failure, got $outcome")
            assertTrue((outcome as SkillEvolutionOutcome.Failed).reason.contains("Don't evolve"), outcome.reason)
            assertEquals(2, device.taps.count { it.third == "skill_evolution_dont_evolve" })
            assertEquals(0, device.confirmTaps)
        }

        @Test
        fun `two-skill live capture flow selects block 1 at real radio column, scrolls for block 2, and confirms without fallback`() {
            val topImg = requireNotNull(javaClass.getResourceAsStream("/fixtures/postcareer/skill_evolution_two_top.png")).use { FixturePng.read(it) }
            val scrolledImg = requireNotNull(javaClass.getResourceAsStream("/fixtures/postcareer/skill_evolution_two_scrolled.png")).use { FixturePng.read(it) }
            var page = 0
            var block1Evolved = false
            var block1Dont = false
            var block2Evolved = false
            var block2Dont = false
            var dialogOpen = true
            var scrolls = 0
            var confirms = 0
            val taps = mutableListOf<Triple<Double, Double, String>>()

            val device =
                object : SkillEvolutionDevice {
                    private fun allChosen(): Boolean = (block1Evolved || block1Dont) && (block2Evolved || block2Dont)

                    override fun captureFrame(): SkillEvolutionFrame {
                        if (!dialogOpen) {
                            return SkillEvolutionFrame(false, false, false, emptyList(), emptyList())
                        }
                        val img = if (page == 0) topImg else scrolledImg
                        // Overlay live radio selection states on top of the real capture pixels.
                        val sampler =
                            SparkPixelSampler { x, y ->
                                val radioX = x in 72..118
                                if (page == 0) {
                                    when {
                                        block1Evolved && radioX && y in 682..722 -> green
                                        block1Dont && radioX && y in 885..925 -> green
                                        else -> img.getRGB(x, y)
                                    }
                                } else {
                                    when {
                                        // Clear the baked-in Don't evolve dot from the failure capture unless block1Dont is chosen.
                                        !block1Dont && radioX && y in 685..735 -> white
                                        block1Evolved && radioX && y in 490..530 -> green
                                        block2Evolved && radioX && y in 1306..1346 -> green
                                        block2Dont && radioX && y in 1506..1546 -> green
                                        else -> img.getRGB(x, y)
                                    }
                                }
                            }
                        val ocr =
                            if (page == 0) {
                                listOf(
                                    EvolutionOcrBlock(620, 665, 290, "Very Important Positioning"),
                                    EvolutionOcrBlock(885, 925, 180, "Don't evolve"),
                                    EvolutionOcrBlock(1430, 1470, 290, "Speedy Santa"),
                                )
                            } else {
                                listOf(
                                    EvolutionOcrBlock(430, 475, 290, "Very Important Positioning"),
                                    EvolutionOcrBlock(690, 730, 180, "Don't evolve"),
                                    EvolutionOcrBlock(1245, 1290, 290, "Speedy Santa"),
                                    EvolutionOcrBlock(1506, 1546, 180, "Don't evolve"),
                                )
                            }
                        val (blocks, dontRows) = analyzeSkillEvolutionFrame(sampler, img.width, img.height, ocr, listTopY = 260, listBottomY = 1555)
                        val sig = "p=$page|b1=$block1Evolved/$block1Dont|b2=$block2Evolved/$block2Dont"
                        return SkillEvolutionFrame(true, false, allChosen(), blocks, dontRows, sig)
                    }

                    override fun pressOption(x: Double, y: Double, label: String): Boolean {
                        taps += Triple(x, y, label)
                        // Real evolution cards only toggle when the left radio circle (x=59..132) is tapped;
                        // "Don't evolve" is a full-width clickable row.
                        val inRadioCircle = x in 59.0..132.0
                        if (page == 0) {
                            if (inRadioCircle && abs(y - 702.0) <= 40.0) {
                                block1Evolved = true
                                block1Dont = false
                            } else if (abs(y - 905.0) <= 35.0) {
                                block1Dont = true
                                block1Evolved = false
                            }
                        } else {
                            if (inRadioCircle && abs(y - 510.0) <= 40.0) {
                                block1Evolved = true
                                block1Dont = false
                            } else if (abs(y - 710.0) <= 35.0) {
                                block1Dont = true
                                block1Evolved = false
                            } else if (inRadioCircle && abs(y - 1326.0) <= 40.0) {
                                block2Evolved = true
                                block2Dont = false
                            } else if (abs(y - 1526.0) <= 35.0) {
                                block2Dont = true
                                block2Evolved = false
                            }
                        }
                        return true
                    }

                    override fun tapConfirm(): Boolean {
                        confirms++
                        if (allChosen()) dialogOpen = false
                        return true
                    }

                    override fun tapFollowUpConfirm(): Boolean = true

                    override fun scrollDown(): Boolean {
                        scrolls++
                        page = 1
                        return true
                    }

                    override fun scrollToTop(): Boolean {
                        page = 0
                        return true
                    }

                    override fun waitSeconds(seconds: Double) {}
                }

            val outcome = SkillEvolutionRunner.resolve(device) {}
            assertEquals(SkillEvolutionOutcome.Confirmed, outcome, "Both evolutions must confirm without falling back; taps=$taps")
            assertTrue(block1Evolved && !block1Dont, "Block 1 must stay evolved")
            assertTrue(block2Evolved && !block2Dont, "Block 2 must be evolved after scrolling")
            assertEquals(1, scrolls)
            assertEquals(1, confirms)
            assertEquals(0, taps.count { it.third == "skill_evolution_dont_evolve" })
        }

        @Test
        fun `per-block fallback preserves already-evolved block 1 when block 2 is unreadable`() {
            var block1Evolved = false
            var block1Dont = false
            var block2Dont = false
            var dialogOpen = true
            val taps = mutableListOf<Triple<Double, Double, String>>()

            val device =
                object : SkillEvolutionDevice {
                    private fun allChosen(): Boolean = (block1Evolved || block1Dont) && block2Dont

                    override fun captureFrame(): SkillEvolutionFrame {
                        if (!dialogOpen) return SkillEvolutionFrame(false, false, false, emptyList(), emptyList())
                        val buf = canvas()
                        val ys1 =
                            drawBlock(
                                buf,
                                1080,
                                1920,
                                topY = 280,
                                optionCount = 1,
                                selectedOptionIndex = if (block1Evolved) 0 else null,
                                dontEvolveSelected = block1Dont,
                            )
                        // Block 2 has an unreadable card (no pink band), only its "Don't evolve" row at y=1120.
                        if (block2Dont) {
                            fillRect(buf, 1080, 1920, 155, 1102, 191, 1138, green)
                        }
                        val ocr =
                            listOf(
                                EvolutionOcrBlock(ys1[0] - 20, ys1[0] + 20, 260, "Very Important Positioning"),
                                EvolutionOcrBlock(ys1[1] - 20, ys1[1] + 20, 260, "Don't evolve"),
                                EvolutionOcrBlock(1100, 1140, 260, "Don't evolve"),
                            )
                        val (blocks, dontRows) = analyzeSkillEvolutionFrame(samplerOf(buf, 1080), 1080, 1920, ocr, listTopY = 260, listBottomY = 1555)
                        val sig = "b1=$block1Evolved/$block1Dont|b2=$block2Dont"
                        return SkillEvolutionFrame(true, false, allChosen(), blocks, dontRows, sig)
                    }

                    override fun pressOption(x: Double, y: Double, label: String): Boolean {
                        taps += Triple(x, y, label)
                        when {
                            abs(y - 493.0) <= 30.0 -> {
                                block1Evolved = true
                                block1Dont = false
                            }
                            abs(y - 600.0) <= 30.0 -> {
                                block1Dont = true
                                block1Evolved = false
                            }
                            abs(y - 1120.0) <= 30.0 -> {
                                block2Dont = true
                            }
                        }
                        return true
                    }

                    override fun tapConfirm(): Boolean {
                        if (allChosen()) dialogOpen = false
                        return true
                    }

                    override fun tapFollowUpConfirm(): Boolean = true

                    override fun scrollDown(): Boolean = true

                    override fun scrollToTop(): Boolean = true

                    override fun waitSeconds(seconds: Double) {}
                }

            val outcome = SkillEvolutionRunner.resolve(device) {}
            assertEquals(SkillEvolutionOutcome.FallbackConfirmed, outcome)
            assertTrue(block1Evolved && !block1Dont, "Fallback must not overwrite already-evolved block 1; taps=$taps")
            assertTrue(block2Dont, "Fallback must still select Don't evolve for unreadable block 2")
            val dontTaps = taps.filter { it.third == "skill_evolution_dont_evolve" }
            assertEquals(1, dontTaps.size, "Only block 2 should receive a Don't evolve tap: $dontTaps")
            assertTrue(abs(dontTaps[0].second - 1120.0) <= 20.0)
        }

        @Test
        fun `mid-scroll frame with only previous Don't evolve and a bottom-clipped next block scrolls instead of falling back`() {
            var page = 0
            var block2Evolved = false
            var block2Dont = false
            var dialogOpen = true
            var scrolls = 0
            val taps = mutableListOf<Triple<Double, Double, String>>()

            val device =
                object : SkillEvolutionDevice {
                    private fun allChosen(): Boolean = block2Evolved || block2Dont

                    override fun captureFrame(): SkillEvolutionFrame {
                        if (!dialogOpen) return SkillEvolutionFrame(false, false, false, emptyList(), emptyList())
                        val buf = canvas()
                        val ocr =
                            if (page == 0) {
                                // Block 1's arrow/pink scrolled above listTopY; only its Don't evolve row (y=360) and
                                // Block 2's arrow (1325..1352) + bottom-clipped pink card (1400..1555, height 156) are visible.
                                fillRect(buf, 1080, 1920, 495, 1325, 585, 1355, green)
                                fillRect(buf, 1080, 1920, 158, 1400, 950, 1555, pink)
                                listOf(
                                    EvolutionOcrBlock(340, 380, 180, "Don't evolve"),
                                    EvolutionOcrBlock(1430, 1470, 290, "Clipped Skill"),
                                )
                            } else {
                                // After scrolling, Block 2's full 245px card sits cleanly at 900..1145.
                                fillRect(buf, 1080, 1920, 495, 825, 585, 855, green)
                                fillRect(buf, 1080, 1920, 158, 900, 950, 1145, pink)
                                if (block2Evolved) fillRect(buf, 1080, 1920, 72, 1002, 118, 1042, green)
                                if (block2Dont) fillRect(buf, 1080, 1920, 72, 1210, 118, 1250, green)
                                listOf(
                                    EvolutionOcrBlock(940, 980, 290, "Clipped Skill"),
                                    EvolutionOcrBlock(1210, 1250, 180, "Don't evolve"),
                                )
                            }
                        val analysis = analyzeSkillEvolutionFrameDetailed(samplerOf(buf, 1080), 1080, 1920, ocr, listTopY = 260, listBottomY = 1555)
                        val sig = "p=$page|b2=$block2Evolved/$block2Dont"
                        return SkillEvolutionFrame(
                            isSkillEvolutionDialog = true,
                            isFollowUpConfirmDialog = false,
                            confirmEnabled = allChosen(),
                            blocks = analysis.blocks,
                            dontEvolveRows = analysis.dontEvolveRows,
                            frameSignature = sig,
                            hasClippedBlock = analysis.hasClippedBlock,
                        )
                    }

                    override fun pressOption(x: Double, y: Double, label: String): Boolean {
                        taps += Triple(x, y, label)
                        if (page == 1) {
                            if (x in 59.0..132.0 && abs(y - 1022.0) <= 40.0) {
                                block2Evolved = true
                            } else if (abs(y - 1230.0) <= 35.0) {
                                block2Dont = true
                            }
                        }
                        return true
                    }

                    override fun tapConfirm(): Boolean {
                        if (allChosen()) dialogOpen = false
                        return true
                    }

                    override fun tapFollowUpConfirm(): Boolean = true

                    override fun scrollDown(): Boolean {
                        scrolls++
                        page = 1
                        return true
                    }

                    override fun scrollToTop(): Boolean {
                        page = 0
                        return true
                    }

                    override fun waitSeconds(seconds: Double) {}
                }

            val outcome = SkillEvolutionRunner.resolve(device) {}
            assertEquals(SkillEvolutionOutcome.Confirmed, outcome, "Must scroll to reveal clipped block instead of falling back; taps=$taps")
            assertTrue(block2Evolved && !block2Dont)
            assertEquals(1, scrolls)
            assertEquals(0, taps.count { it.third == "skill_evolution_dont_evolve" })
        }

        @Test
        fun `green evolved-skill icon inside pink card never reads as a selected radio`() {
            val buf = canvas()
            // Green down arrows centered below current skill, followed by a pink evolution card at x=158..950.
            fillRect(buf, 1080, 1920, 495, 510, 585, 545, green)
            fillRect(buf, 1080, 1920, 158, 590, 950, 815, pink)
            // Bright green passive-skill icon inside the pink card (x=176..256), with the radio at x=96 unselected.
            fillRect(buf, 1080, 1920, 176, 650, 256, 755, green)
            val ocr =
                listOf(
                    EvolutionOcrBlock(625, 670, 290, "Green Passive Evolution"),
                    EvolutionOcrBlock(885, 925, 180, "Don't evolve"),
                )
            val unselected = analyzeSkillEvolutionFrameDetailed(samplerOf(buf, 1080), 1080, 1920, ocr, listTopY = 260, listBottomY = 1555)
            assertEquals(1, unselected.blocks.size)
            assertFalse(unselected.blocks[0].selected, "Green skill icon inside the pink card must not read as a selected radio")
            assertEquals(1, unselected.dontEvolveRows.size)
            assertFalse(unselected.dontEvolveRows[0].blockAlreadySelected, "Green skill icon must not mark blockAlreadySelected")

            // Once the actual radio circle at x=72..118 turns green, both selected and blockAlreadySelected read true.
            fillRect(buf, 1080, 1920, 72, 682, 118, 722, green)
            val selected = analyzeSkillEvolutionFrameDetailed(samplerOf(buf, 1080), 1080, 1920, ocr, listTopY = 260, listBottomY = 1555)
            assertTrue(selected.blocks[0].selected, "Selected radio circle to the left of the card must still read true")
            assertTrue(selected.dontEvolveRows[0].blockAlreadySelected)
        }

        @Test
        fun `evolveSkills false selects Don't evolve across pages without tapping evolution options`() {
            val device =
                FakeSkillEvolutionDevice(
                    pages =
                        mutableListOf(
                            mutableListOf(FakeSkillEvolutionDevice.FakeBlock("Glittering Star", optionY = 500.0, dontEvolveY = 720.0)),
                            mutableListOf(FakeSkillEvolutionDevice.FakeBlock("Lightning Step", optionY = 520.0, dontEvolveY = 740.0)),
                        ),
                    hasFollowUpConfirm = true,
                )
            val logs = mutableListOf<String>()
            val outcome = SkillEvolutionRunner.resolve(device, evolveSkills = false) { logs += it }
            assertEquals(SkillEvolutionOutcome.Confirmed, outcome)
            assertEquals(listOf(720.0, 740.0), device.taps.map { it.second })
            assertTrue(device.taps.all { it.third == "skill_evolution_dont_evolve" }, "Must tap only Don't evolve: ${device.taps}")
            assertEquals(1, device.scrollDowns)
            assertEquals(1, device.confirmTaps)
            assertEquals(1, device.followUpTaps)
            assertTrue(logs.any { it.contains("Evolve Skills On Completion is off") }, logs.toString())
            assertTrue(logs.none { it.contains("(fallback)") }, logs.toString())
        }

        @Test
        fun `Don't evolve template matches supply rows missed by OCR and deduplicate against OCR hits`() {
            val img = requireNotNull(javaClass.getResourceAsStream("/fixtures/postcareer/skill_evolution_two_scrolled.png")).use { FixturePng.read(it) }
            val sampler = SparkPixelSampler { x, y -> img.getRGB(x, y) }
            // Omit OCR for the first "Don't evolve" row (y=710) and include OCR for the second (y=1526);
            // pass template centers for both plus an out-of-viewport point above listTopY.
            val ocr =
                listOf(
                    EvolutionOcrBlock(430, 475, 290, "Very Important Positioning"),
                    EvolutionOcrBlock(1245, 1290, 290, "Speedy Santa"),
                    EvolutionOcrBlock(1506, 1546, 180, "Don't evolve"),
                )
            val templatePoints =
                listOf(
                    287.0 to 120.0,
                    287.0 to 710.0,
                    287.0 to 1528.0,
                )
            val analysis =
                analyzeSkillEvolutionFrameDetailed(
                    sampler,
                    img.width,
                    img.height,
                    ocr,
                    listTopY = 260,
                    listBottomY = 1555,
                    dontEvolveTemplatePoints = templatePoints,
                )
            assertEquals(2, analysis.dontEvolveRows.size, "Expected 1 template-supplied + 1 deduplicated OCR row: ${analysis.dontEvolveRows}")
            assertTrue(abs(analysis.dontEvolveRows[0].tapY - 710.0) <= 5.0)
            assertTrue(analysis.dontEvolveRows[0].tapX in 85.0..140.0, "Template tapX should land in radio column: ${analysis.dontEvolveRows[0].tapX}")
            assertTrue(analysis.dontEvolveRows[0].selected, "Template-supplied row at y=710 must read the green selected radio dot")
            assertTrue(abs(analysis.dontEvolveRows[1].tapY - 1526.0) <= 5.0)
            assertFalse(analysis.dontEvolveRows[1].selected)
        }
    }

    @Test
    fun `CareerLaunchNavigator detects SKILL_EVOLUTION_DIALOG and SKILL_EVOLUTION_CUT_IN before POST_RUN_RESULTS and taps through CoordinateTap`() {
        var dir: File? = File(System.getProperty("user.dir") ?: ".").absoluteFile
        var navFile: File? = null
        repeat(8) {
            val candidate =
                listOf(
                    File(dir, "android/app/src/main/java/com/steve1316/uma_android_automation/CareerLaunchNavigator.kt"),
                    File(dir, "app/src/main/java/com/steve1316/uma_android_automation/CareerLaunchNavigator.kt"),
                    File(dir, "src/main/java/com/steve1316/uma_android_automation/CareerLaunchNavigator.kt"),
                ).firstOrNull { it.isFile }
            if (candidate != null && navFile == null) navFile = candidate
            dir = dir?.parentFile
        }
        val src = requireNotNull(navFile) { "CareerLaunchNavigator.kt not found" }.readText().replace("\r\n", "\n")
        val detect = src.substringAfter("private fun detectScreenState(").substringBefore("private fun handleState(")
        val betweenRunIdx = detect.indexOf("readBetweenRunDialog(")
        val evoIdx = detect.indexOf("return LaunchScreenState.SKILL_EVOLUTION_DIALOG")
        val cutInIdx = detect.indexOf("return LaunchScreenState.SKILL_EVOLUTION_CUT_IN")
        val postRunIdx = detect.indexOf("return LaunchScreenState.POST_RUN_RESULTS")
        assertTrue(betweenRunIdx in 0 until evoIdx && evoIdx < cutInIdx && cutInIdx < postRunIdx, "Skill Evolution states must sit between readBetweenRunDialog and POST_RUN_RESULTS")
        assertTrue(src.contains("LaunchScreenState.SKILL_EVOLUTION_DIALOG -> handleSkillEvolutionDialog()"))
        assertTrue(src.contains("LaunchScreenState.SKILL_EVOLUTION_CUT_IN -> handleSkillEvolutionCutIn()"))
        val handler = src.substringAfter("private fun handleSkillEvolutionDialog()").substringBefore("private fun isTrainingSelection(")
        assertTrue(handler.contains("CoordinateTap.tap(gestureUtils, x, y, label)"))
        assertTrue(handler.contains("SettingsHelper.getBooleanSetting(\"runQueue\", \"evolveSkillsOnCompletion\", true)"))
        assertTrue(handler.contains("LabelSkillDontEvolve.findAll(iu, sourceBitmap = bitmap)"))
        assertTrue(handler.contains("SkillEvolutionRunner.resolve(device, evolveSkills = evolveSkills, "))
        val cutInHandler = src.substringAfter("private fun handleSkillEvolutionCutIn()").substringBefore("private fun isTrainingSelection(")
        assertTrue(cutInHandler.contains("postEvolutionCutInStep(isSkillEvolutionCutIn(bitmap))"))
        assertTrue(cutInHandler.contains("CoordinateTap.tap("))
    }

    @Nested
    @DisplayName("Follow-up dialog that commits the evolutions")
    inner class FollowUpTests {
        private fun oneSkill() = mutableListOf(mutableListOf(FakeSkillEvolutionDevice.FakeBlock("Frontier Spirit", optionY = 480.0, dontEvolveY = 620.0)))

        private fun fixture(dir: String, name: String): FixturePng =
            requireNotNull(javaClass.getResourceAsStream("/fixtures/$dir/$name.png")) { "missing fixture $dir/$name.png" }.use { FixturePng.read(it) }

        private fun evolves(dir: String, name: String): Boolean {
            val img = fixture(dir, name)
            return skillEvolutionFollowUpEvolves(SparkPixelSampler { x, y -> img.getRGB(x, y) }, img.width, img.height, 160, 1555)
        }

        @Test
        fun `a follow-up whose Confirm is not drawn yet is waited for and confirmed`() {
            for (pendingFrames in listOf(1, 5)) {
                val device = FakeSkillEvolutionDevice(oneSkill(), hasFollowUpConfirm = true, followUpPendingFrames = pendingFrames, followUpEvolves = true)
                val logs = mutableListOf<String>()
                assertEquals(SkillEvolutionOutcome.Confirmed, SkillEvolutionRunner.resolve(device) { logs += it })
                assertEquals(1, device.followUpTaps, "pending frames: $pendingFrames")
                assertTrue(logs.any { it.contains("confirmed follow-up dialog") })
            }
        }

        @Test
        fun `a follow-up that never draws its button hands back once, then ends with a clear reason`() {
            val picks = SkillEvolutionPicks()
            val failures =
                List(2) {
                    val device = FakeSkillEvolutionDevice(oneSkill(), hasFollowUpConfirm = true, followUpPendingFrames = Int.MAX_VALUE)
                    val outcome = SkillEvolutionRunner.resolve(device) {}
                    assertEquals(SkillEvolutionOutcome.FollowUpOpen, outcome)
                    assertEquals(0, device.followUpTaps)
                    assertTrue(device.captureCount in 20..30, "captures: ${device.captureCount}")
                    picks.failureAfter(outcome)
                }
            assertEquals(listOf(null, SKILL_EVOLUTION_FOLLOW_UP_STUCK), failures)
        }

        @Test
        fun `a follow-up ready only on the last looks is handed back, not failed`() {
            // 19 looks after Confirm, then the final capture.
            fun run(pending: Int, tapsNeeded: Int): Pair<SkillEvolutionOutcome, Int> {
                val device = FakeSkillEvolutionDevice(oneSkill(), hasFollowUpConfirm = true, followUpPendingFrames = pending, followUpTapsNeeded = tapsNeeded)
                return SkillEvolutionRunner.resolve(device) {} to device.followUpTaps
            }
            assertEquals(SkillEvolutionOutcome.Confirmed to 1, run(pending = 18, tapsNeeded = 1), "ready on look 19 and closed by the final capture")
            assertEquals(SkillEvolutionOutcome.FollowUpOpen to 1, run(pending = 18, tapsNeeded = 2), "ready on look 19 and still closing on the final capture")
            assertEquals(SkillEvolutionOutcome.FollowUpOpen to 0, run(pending = 19, tapsNeeded = 1), "ready on the final capture")
        }

        @Test
        fun `with the setting off an evolving follow-up ready on the final capture is refused, not handed back`() {
            val device = FakeSkillEvolutionDevice(oneSkill(), hasFollowUpConfirm = true, followUpPendingFrames = 19, followUpEvolves = true)
            assertTrue(SkillEvolutionRunner.resolve(device, evolveSkills = false) {} is SkillEvolutionOutcome.Failed)
            assertEquals(0, device.followUpTaps)
        }

        private fun refuses(picks: SkillEvolutionPicks, evolveSkills: Boolean = true) =
            refusesSkillEvolutionConfirm(evolveSkills, picks.confirmed, evolves = { true }, confirmVisible = { true })

        @Test
        fun `a capture that throws after Confirm leaves the follow-up confirmable`() {
            for (evolveSkills in listOf(true, false)) {
                val picks = SkillEvolutionPicks()
                val device = FakeSkillEvolutionDevice(oneSkill(), throwAfterConfirm = true, onConfirmTap = { picks.onConfirmTap(it, evolveSkills) })
                assertTrue(runCatching { SkillEvolutionRunner.resolve(device, evolveSkills) {} }.isFailure)
                assertEquals(1, device.confirmTaps)
                assertEquals(!evolveSkills, refuses(picks, evolveSkills), "setting on: $evolveSkills")
            }
        }

        @Test
        fun `a Confirm tap that did not land does not count as confirmed picks`() {
            val picks = SkillEvolutionPicks()
            val refused = FakeSkillEvolutionDevice(oneSkill(), confirmTapDispatched = false, onConfirmTap = { picks.onConfirmTap(it, true) })
            assertTrue(SkillEvolutionRunner.resolve(refused) {} is SkillEvolutionOutcome.Failed)
            assertTrue(refuses(picks))

            // Sent but lost: the main dialog is still up, so the navigator enters it again.
            picks.onConfirmTap(tapped = true, evolveSkills = true)
            picks.enterDialog()
            assertTrue(refuses(picks))
        }

        @Test
        fun `the runner clears earlier picks only when its own first look still shows the main dialog`() {
            // Confirm landed, a capture threw, and the follow-up came up before the runner looked again.
            val landed = SkillEvolutionPicks().apply { onConfirmTap(tapped = true, evolveSkills = true) }
            val followUp = FakeSkillEvolutionDevice(oneSkill(), hasFollowUpConfirm = true, followUpEvolves = true)
            followUp.dialogOpen = false
            followUp.followUpOpen = true
            assertEquals(SkillEvolutionOutcome.LeftDialog, SkillEvolutionRunner.resolve(followUp, onMainDialog = landed::enterDialog) {})
            assertFalse(refuses(landed), "the follow-up belongs to the bot's own Confirm")

            // The tap was lost: the main dialog is still there, and stopping before the next Confirm leaves nothing confirmed.
            val lost = SkillEvolutionPicks().apply { onConfirmTap(tapped = true, evolveSkills = true) }
            val stillMain = FakeSkillEvolutionDevice(oneSkill(), confirmTapDispatched = false)
            assertTrue(SkillEvolutionRunner.resolve(stillMain, onMainDialog = lost::enterDialog) {} is SkillEvolutionOutcome.Failed)
            assertTrue(refuses(lost))
        }

        @Test
        fun `the runner's own Confirm tap outlives its look at the main dialog, a tap or first look that throws adds nothing`() {
            fun run(picks: SkillEvolutionPicks, device: FakeSkillEvolutionDevice) = runCatching { SkillEvolutionRunner.resolve(device, onMainDialog = picks::enterDialog) {} }

            val confirmed = SkillEvolutionPicks()
            assertTrue(run(confirmed, FakeSkillEvolutionDevice(oneSkill(), onConfirmTap = { confirmed.onConfirmTap(it, true) })).isSuccess)
            assertFalse(refuses(confirmed), "Confirm landed")

            val landed = SkillEvolutionPicks()
            assertTrue(run(landed, FakeSkillEvolutionDevice(oneSkill(), throwAfterConfirm = true, onConfirmTap = { landed.onConfirmTap(it, true) })).isFailure)
            assertFalse(refuses(landed), "the capture after Confirm threw")

            // An earlier Confirm: kept while nothing new is seen, dropped once the main dialog is seen again.
            val unseen = SkillEvolutionPicks().apply { onConfirmTap(tapped = true, evolveSkills = true) }
            assertTrue(run(unseen, FakeSkillEvolutionDevice(oneSkill(), throwAfterConfirm = true).apply { confirmTaps = 1 }).isFailure)
            assertFalse(refuses(unseen), "the first look threw")
            val seen = SkillEvolutionPicks().apply { onConfirmTap(tapped = true, evolveSkills = true) }
            assertTrue(run(seen, FakeSkillEvolutionDevice(oneSkill(), onConfirmTap = { error("tap failed") })).isFailure)
            assertTrue(refuses(seen), "the tap threw")
        }

        @Test
        fun `leaving the dialog before Confirm does not count as confirmed picks`() {
            val picks = SkillEvolutionPicks()
            val device = FakeSkillEvolutionDevice(oneSkill(), onConfirmTap = { picks.onConfirmTap(it, true) }).apply { stopRequested = true }
            val outcome = SkillEvolutionRunner.resolve(device) {}
            assertEquals(SkillEvolutionOutcome.LeftDialog, outcome)
            assertEquals(null, picks.failureAfter(outcome))
            assertTrue(refuses(picks))
        }

        @Test
        fun `a frame with the Confirmation title and no readable button is pending`() {
            fun frame(hasDialog: Boolean = true, title: String? = "Confirmation", confirm: Boolean = false, ok: Boolean = false) =
                skillEvolutionFollowUpFrame(hasDialog, title, confirm, okVisible = { ok }, evolves = { true })
            assertTrue(frame().isFollowUpPending)
            assertFalse(frame().isFollowUpConfirmDialog)
            assertFalse(frame().followUpEvolves)
            for (ready in listOf(frame(confirm = true), frame(ok = true), frame(title = null, confirm = true))) {
                assertTrue(ready.isFollowUpConfirmDialog && ready.followUpEvolves && !ready.isFollowUpPending)
            }
            for (other in listOf(frame(hasDialog = false), frame(title = null), frame(title = "Connection Error", confirm = true))) {
                assertFalse(other.isFollowUpPending || other.isFollowUpConfirmDialog)
            }
        }

        @Test
        fun `the generic handler refuses only a visible Confirm on a screen that evolves`() {
            for (evolves in listOf(true, false)) {
                for (confirm in listOf(true, false)) {
                    assertEquals(evolves && confirm, refusesSkillEvolutionConfirm(true, false, { evolves }, { confirm }))
                    assertFalse(refusesSkillEvolutionConfirm(true, true, { evolves }, { confirm }))
                }
            }
        }

        @Test
        fun `a post-run screen gets three looks in a row until a reset`() {
            val looks = PostRunRedetects()
            assertEquals(listOf(true, true, true, false, false), List(5) { looks.tryAgain() })
            looks.reset()
            assertTrue(looks.tryAgain())
            assertEquals(1, looks.used)
        }

        @Test
        fun `with the setting off an evolving follow-up is never confirmed`() {
            val evolving = FakeSkillEvolutionDevice(oneSkill(), hasFollowUpConfirm = true, followUpEvolves = true)
            assertTrue(SkillEvolutionRunner.resolve(evolving, evolveSkills = false) {} is SkillEvolutionOutcome.Failed)
            assertEquals(0, evolving.followUpTaps)

            val plain = FakeSkillEvolutionDevice(oneSkill(), hasFollowUpConfirm = true, followUpEvolves = false)
            assertEquals(SkillEvolutionOutcome.Confirmed, SkillEvolutionRunner.resolve(plain, evolveSkills = false) {})
            assertEquals(1, plain.followUpTaps)
        }

        @Test
        fun `the live follow-up reads as evolving and ordinary post-run screens do not`() {
            assertTrue(evolves("postcareer", "skill_evolution_follow_up"))
            val postCareer =
                "career_rank rewards_support_cards event_points_rewards_summary quit_game_dialog " +
                    "skill_evolution_cutin_sliding skill_evolution_cutin_second"
            val sparks =
                "sparks_screen confirmation_original confirm_reroll_dialog sparks_rerolled_result keep_confirmation_plain " +
                    "keep_confirmation_medium3 umamusume_details rating_record spark_selection_intro"
            val others = postCareer.split(" ").map { "postcareer" to it } + sparks.split(" ").map { "sparks" to it }
            for ((dir, name) in others) assertFalse(evolves(dir, name), name)
        }

        @Test
        fun `only the exact Confirmation title waits as a pending follow-up`() {
            assertTrue(isSkillEvolutionFollowUpTitle("Confirmation"))
            for (title in listOf(null, "", "Skill Evolution", "Connection Error", "Date Changed", "Purchase Carats", "Epithet")) assertFalse(isSkillEvolutionFollowUpTitle(title), "$title")
        }

        @Test
        fun `the generic handler may confirm evolutions only with the setting on and picks the runner confirmed`() {
            assertTrue(mayConfirmSkillEvolutionFollowUp(evolveSkills = true, picksConfirmed = true))
            assertFalse(mayConfirmSkillEvolutionFollowUp(evolveSkills = false, picksConfirmed = true))
            assertFalse(mayConfirmSkillEvolutionFollowUp(evolveSkills = true, picksConfirmed = false))
            assertFalse(mayConfirmSkillEvolutionFollowUp(evolveSkills = false, picksConfirmed = false))
        }

        @Test
        fun `the generic handler guards evolutions before its buttons and looks again before failing without one`() {
            val path = "java/com/steve1316/uma_android_automation/CareerLaunchNavigator.kt"
            val nav =
                generateSequence(File(System.getProperty("user.dir") ?: ".").absoluteFile) { it.parentFile }
                    .flatMap { dir -> sequenceOf("android/app/src/main", "app/src/main", "src/main").map { File(dir, "$it/$path") } }
                    .first { it.isFile }
                    .readText()
                    .replace("\r\n", "\n")
            val handler = nav.substringAfter("private fun handlePostRunResults()").substringBefore("private fun redetectPostRun(")
            val guard =
                handler.indexOf(
                    "if (refusesSkillEvolutionConfirm(evolveSkills, skillEvolutionPicks.confirmed, " +
                        "{ showsEvolutionsToConfirm(bitmap) }, { ButtonConfirm.check(iu, sourceBitmap = bitmap) })) {\n",
                )
            assertTrue(guard in 0 until handler.indexOf("ButtonNext.check(iu, sourceBitmap = bitmap) ->"))
            val redetect = handler.indexOf("if (redetectPostRun(\"no button on the current screen\")) return TransitionResult.Continue")
            assertTrue(redetect in 0 until handler.indexOf("could not click any advancement button"))
            assertTrue(nav.contains("        if (!postRunRedetects.tryAgain()) return false\n"))
            assertEquals(2, Regex("\n +postRunRedetects.reset\\(\\)\n").findAll(nav).count(), "a state change and a click")
            assertEquals(1, nav.split("skillEvolutionPicks::enterDialog").size - 1)
            assertFalse(nav.contains("skillEvolutionPicks.enterDialog()"), "only the runner's own look may clear the picks")
            for (
            call in listOf(
                "        postRunRedetects = PostRunRedetects()\n        skillEvolutionPicks = SkillEvolutionPicks()\n",
                "SkillEvolutionRunner.resolve(device, evolveSkills = evolveSkills, onMainDialog = skillEvolutionPicks::enterDialog) { MessageLog.i(TAG, it) }\n",
                "override fun tapConfirm(): Boolean = skillEvolutionPicks.onConfirmTap(ButtonConfirm.click(iu), evolveSkills)\n",
                "return skillEvolutionFollowUpFrame(hasDialog, title, confirmReady, { ButtonOk.check(iu, sourceBitmap = bitmap) }, { showsEvolutionsToConfirm(bitmap) })\n",
                "val failure = skillEvolutionPicks.failureAfter(outcome) ?: return TransitionResult.Continue\n",
                "if (currentState == LaunchScreenState.SKILL_EVOLUTION_DIALOG && skillEvolutionPicks.followUpLeftOpen) {\n",
            )
            ) {
                assertEquals(2, nav.split(call).size, call)
            }
        }

        @Test
        fun `a detected dialog that closed into the cut-ins is looked at again and both cut-ins are tapped`() {
            // 2026-12-21: detection read the closing follow-up, the handler already saw the first cut-in.
            var cutInTaps = 0
            for (name in listOf("skill_evolution_cutin_sliding", "skill_evolution_cutin_second", "career_rank")) {
                val img = fixture("postcareer", name)
                val cutIn = PostCareerScreenProbes.isSkillEvolutionCutIn(SparkPixelSampler { x, y -> img.getRGB(x, y) }, img.width, img.height)
                val state = detectSkillEvolutionScreen(careerLaunchInitiated = false, isDialog = { false }, isCutIn = { cutIn })
                if (state == LaunchScreenState.SKILL_EVOLUTION_CUT_IN && postEvolutionCutInStep(cutIn) == PostEvolutionCutInStep.TAP) cutInTaps++
            }
            assertEquals(2, cutInTaps)
        }
    }

    @Nested
    @DisplayName("Skill Evolution cut-in classification and consecutive evolutions")
    inner class CutInTests {
        private fun loadFixture(dir: String, name: String): FixturePng {
            val stream = requireNotNull(javaClass.getResourceAsStream("/fixtures/$dir/$name.png")) { "missing fixture $dir/$name.png" }
            return stream.use { FixturePng.read(it) }
        }

        private fun detectFromFixture(dir: String, name: String, careerLaunchInitiated: Boolean = false): LaunchScreenState? {
            val img = loadFixture(dir, name)
            val sampler = SparkPixelSampler { x, y -> img.getRGB(x, y) }
            return detectSkillEvolutionScreen(
                careerLaunchInitiated = careerLaunchInitiated,
                isDialog = { false },
                isCutIn = { PostCareerScreenProbes.isSkillEvolutionCutIn(sampler, img.width, img.height) },
            )
        }

        @Test
        fun `detects both live cut-in screenshots standalone and ignores them after career launch starts`() {
            assertEquals(LaunchScreenState.SKILL_EVOLUTION_CUT_IN, detectFromFixture("postcareer", "skill_evolution_cutin_now"))
            assertEquals(LaunchScreenState.SKILL_EVOLUTION_CUT_IN, detectFromFixture("postcareer", "skill_evolution_cutin_tap"))
            assertEquals(null, detectFromFixture("postcareer", "skill_evolution_cutin_now", careerLaunchInitiated = true))
            assertEquals(null, detectFromFixture("postcareer", "skill_evolution_cutin_tap", careerLaunchInitiated = true))
            assertEquals(PostEvolutionCutInStep.TAP, postEvolutionCutInStep(stillCutIn = true))
            assertEquals(PostEvolutionCutInStep.SKIP_ALREADY_GONE, postEvolutionCutInStep(stillCutIn = false))
        }

        @Test
        fun `two evolutions in a row confirm both skills and tap through both consecutive cut-ins to the next screen`() {
            val device =
                FakeSkillEvolutionDevice(
                    pages =
                        mutableListOf(
                            mutableListOf(
                                FakeSkillEvolutionDevice.FakeBlock("Flash of Greatness", optionY = 480.0, dontEvolveY = 620.0),
                                FakeSkillEvolutionDevice.FakeBlock("Glittering Star", optionY = 980.0, dontEvolveY = 1120.0),
                            ),
                        ),
                    hasFollowUpConfirm = true,
                )
            assertEquals(SkillEvolutionOutcome.Confirmed, SkillEvolutionRunner.resolve(device) {})
            assertEquals(2, device.taps.count { it.third == "skill_evolution_option" })
            assertEquals(1, device.confirmTaps)
            assertEquals(1, device.followUpTaps)

            val recovery = BetweenRunRecovery(coldStartOnHome = false, previousCareerComplete = true, finalizeToHome = false, campaignOwnsCareer = false)
            recovery.onScreen(LaunchScreenState.SKILL_EVOLUTION_DIALOG)

            // Two consecutive evolution cut-ins (plus an extra tap frame on the first) followed by Sparks.
            val frames =
                listOf(
                    "postcareer" to "skill_evolution_cutin_now",
                    "postcareer" to "skill_evolution_cutin_tap",
                    "postcareer" to "skill_evolution_cutin_now",
                    "postcareer" to "skill_evolution_cutin_tap",
                    "sparks" to "sparks_screen",
                )
            var currentState = LaunchScreenState.SKILL_EVOLUTION_DIALOG
            var stuckCount = 0
            var cutInTaps = 0
            var reachedNextScreen = false

            for ((dir, name) in frames) {
                val detected = detectFromFixture(dir, name)
                if (detected == LaunchScreenState.SKILL_EVOLUTION_CUT_IN) {
                    recovery.onScreen(detected)
                    assertFalse(recovery.noCareerInFlight(false), "Career-end cut-in must keep noCareerInFlight false")
                    stuckCount = if (detected == currentState) stuckCountAfter(stuckCount, null, null) else 0
                    currentState = detected
                    assertTrue(stuckCount < 7, "Two consecutive cut-ins must stay below stuck rebind threshold, got $stuckCount")
                    assertEquals(PostEvolutionCutInStep.TAP, postEvolutionCutInStep(stillCutIn = true))
                    cutInTaps++
                } else {
                    reachedNextScreen = true
                    assertEquals(null, detected)
                    assertEquals(PostEvolutionCutInStep.SKIP_ALREADY_GONE, postEvolutionCutInStep(stillCutIn = false))
                    break
                }
            }

            assertTrue(reachedNextScreen, "Navigator must reach the next known screen after both cut-ins")
            assertEquals(4, cutInTaps)
        }
    }
}
