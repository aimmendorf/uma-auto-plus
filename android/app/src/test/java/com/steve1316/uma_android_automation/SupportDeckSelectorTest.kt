package com.steve1316.uma_android_automation

import com.steve1316.uma_android_automation.utils.FixturePng
import com.steve1316.uma_android_automation.utils.SparkPixelSampler
import com.steve1316.uma_android_automation.utils.SupportDeckTypeProbe
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import java.io.File
import kotlin.math.roundToInt

/**
 * Explicit saved-support-formation selection safety.
 *
 * A mission retry that required the hand-built Deck 5 launched on the game's default Deck 2, because
 * Auto-Fill off leaves whatever formation the career-start screen shows and nothing selected/verified
 * the owned five-card deck (2026-08-13). The pure [SupportDeckSelector] decisions are pinned here, and
 * source guards prove the navigator wires them so Start Career is unreachable unless the active deck is
 * exactly the requested one, before AND after the borrow.
 */
@DisplayName("Support deck selection safety")
class SupportDeckSelectorTest {
    /** Feeds [SupportDeckSelector.run] a scripted sequence of deck reads. */
    private fun scriptedReads(vararg values: Int?): () -> Int? {
        val iterator = values.iterator()
        return { if (iterator.hasNext()) iterator.next() else error("readDeck called more times than scripted") }
    }

    @Nested
    @DisplayName("requestedIndexOrNull (0 = off sentinel)")
    inner class RequestedIndex {
        @Test
        fun `zero means no explicit deck (legacy behavior)`() {
            assertNull(SupportDeckSelector.requestedIndexOrNull(0))
        }

        @Test
        fun `a valid deck is carried through`() {
            assertEquals(5, SupportDeckSelector.requestedIndexOrNull(5))
            assertEquals(1, SupportDeckSelector.requestedIndexOrNull(1))
            assertEquals(10, SupportDeckSelector.requestedIndexOrNull(10))
        }

        @Test
        fun `an out-of-range non-zero value is carried through, not clamped or ignored`() {
            // The caller runs run(), which fails closed on the invalid request. Silent clamp/ignore
            // would launch a wrong deck, which is exactly what this feature prevents.
            assertEquals(11, SupportDeckSelector.requestedIndexOrNull(11))
            assertEquals(-1, SupportDeckSelector.requestedIndexOrNull(-1))
        }

        @Test
        fun `rotation override wins when rotation is active and non-zero, else queue deck applies`() {
            assertEquals(4, SupportDeckSelector.resolveRequestedIndex(rotationActive = true, rotationDeckIndex = 4, queueDeckIndex = 2))
            assertEquals(2, SupportDeckSelector.resolveRequestedIndex(rotationActive = true, rotationDeckIndex = 0, queueDeckIndex = 2))
            assertNull(SupportDeckSelector.resolveRequestedIndex(rotationActive = true, rotationDeckIndex = 0, queueDeckIndex = 0))
            assertEquals(11, SupportDeckSelector.resolveRequestedIndex(rotationActive = true, rotationDeckIndex = 11, queueDeckIndex = 2))
        }

        @Test
        fun `non-rotation runs ignore any leftover rotation support deck override`() {
            assertEquals(2, SupportDeckSelector.resolveRequestedIndex(rotationActive = false, rotationDeckIndex = 4, queueDeckIndex = 2))
            assertNull(SupportDeckSelector.resolveRequestedIndex(rotationActive = false, rotationDeckIndex = 4, queueDeckIndex = 0))
        }
    }

    @Nested
    @DisplayName("parseDeckLabel (exact identity, no fuzzy)")
    inner class ParseDeckLabel {
        @Test
        fun `reads a clean Deck N label and accepts standalone Deck 1 glyphs only with dot 1`() {
            assertEquals(2, SupportDeckSelector.parseDeckLabel("Deck 2"))
            assertEquals(5, SupportDeckSelector.parseDeckLabel("Deck 5"))
            assertEquals(10, SupportDeckSelector.parseDeckLabel("Deck 10"))
            assertEquals(1, SupportDeckSelector.parseDeckLabel("Deck 1"))
            for (glyphLabel in listOf("Deck l", "Deck I", "Deck |", "Deckl", "Deck l\nStart Career")) {
                assertNull(SupportDeckSelector.parseDeckLabel(glyphLabel), "$glyphLabel must be null when dotDeck is null")
                assertNull(SupportDeckSelector.parseDeckLabel(glyphLabel, dotDeck = 2), "$glyphLabel must be null when dotDeck is not 1")
                assertEquals(1, SupportDeckSelector.parseDeckLabel(glyphLabel, dotDeck = 1), "$glyphLabel must resolve to 1 when dotDeck is 1")
            }
        }

        @Test
        fun `rejects lookalike letters, repeated bars, leading zeros, split digits, and digit-lookalike suffixes`() {
            val malformedNumericOrGlyph =
                listOf(
                    "Deck 0",
                    "Deck 01",
                    "Deck 11",
                    "Deck l0",
                    "Deck I1",
                    "Deck ||",
                    "Deck I|",
                    "Deck l|",
                    "Deck l 2",
                    "Deck I 0",
                    "Deck l\n3",
                    "Deck I/",
                    "Deck 7l",
                    "Deck 7 l",
                    "Deck 7 I",
                    "Deck 1|",
                    "Deck 1 |",
                    "Deck 1 0",
                )
            for (raw in malformedNumericOrGlyph) {
                assertNull(SupportDeckSelector.parseDeckLabel(raw), "expected null with null dots for '$raw'")
                assertNull(SupportDeckSelector.parseDeckLabel(raw, dotDeck = 1), "malformed '$raw' must not match Deck 1 even with dot 1")
                assertNull(
                    SupportDeckSelector.resolveDeckIdentity(SupportDeckSelector.parseDeckLabel(raw, dotDeck = null), dotDeck = null, ocrText = raw),
                    "expected null reconciled identity with null dots for '$raw'",
                )
                assertNull(
                    SupportDeckSelector.resolveDeckIdentity(SupportDeckSelector.parseDeckLabel(raw, dotDeck = 1), dotDeck = 1, ocrText = raw),
                    "malformed '$raw' must fail closed even when page dot reads 1",
                )
            }
            for (nonDeck in listOf("Deck list", "Deck Info", "Deck L", "Deck i", "fan farmin")) {
                assertNull(SupportDeckSelector.parseDeckLabel(nonDeck), "expected null with null dots for '$nonDeck'")
                assertNull(SupportDeckSelector.parseDeckLabel(nonDeck, dotDeck = 1), "non-deck '$nonDeck' must not parse as Deck 1")
                assertNull(
                    SupportDeckSelector.resolveDeckIdentity(SupportDeckSelector.parseDeckLabel(nonDeck, dotDeck = null), dotDeck = null, ocrText = nonDeck),
                    "expected null reconciled identity with null dots for '$nonDeck'",
                )
            }
        }

        @Test
        fun `is case-insensitive and tolerates missing space and surrounding noise`() {
            assertEquals(5, SupportDeckSelector.parseDeckLabel("DECK 5"))
            assertEquals(5, SupportDeckSelector.parseDeckLabel("deck5"))
            assertEquals(3, SupportDeckSelector.parseDeckLabel("Deck 3\nStart Career"))
            assertEquals(3, SupportDeckSelector.parseDeckLabel("xDeck 3x"))
        }

        @Test
        fun `an out-of-range number is UNKNOWN, not clamped`() {
            assertNull(SupportDeckSelector.parseDeckLabel("Deck 0"))
            assertNull(SupportDeckSelector.parseDeckLabel("Deck 11"))
            assertNull(SupportDeckSelector.parseDeckLabel("Deck 12"))
            assertNull(SupportDeckSelector.parseDeckLabel("Deck 17"))
            assertNull(SupportDeckSelector.parseDeckLabel("Deck 100"))
        }

        @Test
        fun `a bare number with no Deck token is UNKNOWN (a stray count is not the deck)`() {
            assertNull(SupportDeckSelector.parseDeckLabel("5"))
            assertNull(SupportDeckSelector.parseDeckLabel("x2"))
        }

        @Test
        fun `empty or token-only reads are UNKNOWN`() {
            assertNull(SupportDeckSelector.parseDeckLabel(""))
            assertNull(SupportDeckSelector.parseDeckLabel("Deck"))
            assertNull(SupportDeckSelector.parseDeckLabel("Support Formation"))
        }
    }

    @Nested
    @DisplayName("page-dot fallback and identity reconciliation (fail closed)")
    inner class PageDotIdentity {
        private fun loadFixture(relative: String): FixturePng {
            val stream = requireNotNull(javaClass.getResourceAsStream("/fixtures/$relative")) { "missing fixture $relative" }
            return stream.use { FixturePng.read(it) }
        }

        private fun scaledSampler(img: FixturePng, targetW: Int, targetH: Int): SparkPixelSampler =
            SparkPixelSampler { x, y ->
                val sx = (x * img.width.toDouble() / targetW).roundToInt().coerceIn(0, img.width - 1)
                val sy = (y * img.height.toDouble() / targetH).roundToInt().coerceIn(0, img.height - 1)
                img.getRGB(sx, sy)
            }

        @Test
        fun `resolveDeckIdentity agrees, requires dot 1 for Deck 1 glyphs, falls back to dots on renamed decks, and fails closed on contradiction`() {
            assertEquals(1, SupportDeckSelector.resolveDeckIdentity(ocrDeck = 1, dotDeck = 1, ocrText = "Deck 1"))
            assertEquals(1, SupportDeckSelector.resolveDeckIdentity(ocrDeck = null, dotDeck = 1, ocrText = "fan farmin"))
            assertEquals(7, SupportDeckSelector.resolveDeckIdentity(ocrDeck = 7, dotDeck = null, ocrText = "Deck 7"))
            assertNull(SupportDeckSelector.resolveDeckIdentity(ocrDeck = 2, dotDeck = 1, ocrText = "Deck 2"))
            assertNull(SupportDeckSelector.resolveDeckIdentity(ocrDeck = null, dotDeck = null))
            for (raw in listOf("Deck l", "Deck ||", "Deck I|", "Deck l 2", "Deck I 0")) {
                val parsed = SupportDeckSelector.parseDeckLabel(raw, dotDeck = null)
                assertNull(SupportDeckSelector.resolveDeckIdentity(parsed, dotDeck = null, ocrText = raw), "null dots + '$raw' must fail closed")
                val outcome =
                    SupportDeckSelector.run(
                        requested = 1,
                        readDeck = { SupportDeckSelector.resolveDeckIdentity(parsed, dotDeck = null, ocrText = raw) },
                        tapArrow = {},
                    )
                assertTrue(outcome is SupportDeckSelector.Outcome.Blocked, "null dots + '$raw' must block Deck 1 selection")
            }
            assertEquals(
                1,
                SupportDeckSelector.resolveDeckIdentity(
                    SupportDeckSelector.parseDeckLabel("Deck l", dotDeck = 1),
                    dotDeck = 1,
                    ocrText = "Deck l",
                ),
            )
            assertNull(
                SupportDeckSelector.resolveDeckIdentity(
                    SupportDeckSelector.parseDeckLabel("Deck l", dotDeck = 2),
                    dotDeck = 2,
                    ocrText = "Deck l",
                ),
                "standalone Deck 1 glyph must fail closed when page dot reads another deck",
            )
            // Upper-case L / lower-case i / O / slash trailing lookalikes and mixed/conflicting deck reads fail closed even with a dot.
            for (raw in listOf(
                "Deck 7 L",
                "Deck 7 i",
                "Deck 7L",
                "Deck 7i",
                "Deck 10 L",
                "Deck 1/0",
                "Deck 1 / 0",
                "Deck 1O",
                "Deck 1o",
                "Deck 1 O",
                "Deck 10O",
                "Deck 10/10",
                "Deck O1",
                "Deck lO",
                "Deck I/0",
                "Deck 01 Deck 2",
                "Deck 11 Deck 2",
                "Deck 1 Deck 2",
                "Deck 2 Deck 7",
                "Deck 2 Deck l",
            )) {
                assertNull(SupportDeckSelector.parseDeckLabel(raw, dotDeck = null), "'$raw' must not parse without dots")
                assertNull(SupportDeckSelector.parseDeckLabel(raw, dotDeck = 2), "'$raw' must not parse with dot 2")
                assertNull(
                    SupportDeckSelector.resolveDeckIdentity(SupportDeckSelector.parseDeckLabel(raw, dotDeck = null), dotDeck = null, ocrText = raw),
                    "malformed or conflicting '$raw' must fail closed without dots",
                )
                assertNull(
                    SupportDeckSelector.resolveDeckIdentity(SupportDeckSelector.parseDeckLabel(raw, dotDeck = 2), dotDeck = 2, ocrText = raw),
                    "malformed or conflicting '$raw' must fail closed even when dot reads 2",
                )
            }
            assertEquals(10, SupportDeckSelector.parseDeckLabel("Deck 10", dotDeck = null))
            assertEquals(10, SupportDeckSelector.resolveDeckIdentity(10, dotDeck = 10, ocrText = "Deck 10"))
            for (customName in listOf("Deck list", "Deck long", "Deck one", "Deck of cards")) {
                assertEquals(
                    2,
                    SupportDeckSelector.resolveDeckIdentity(
                        SupportDeckSelector.parseDeckLabel(customName, dotDeck = 2),
                        dotDeck = 2,
                        ocrText = customName,
                    ),
                    "custom name '$customName' must still resolve via the verified page dot",
                )
            }
        }

        @Test
        fun `suffixed Deck N labels accept matching page dots and fail closed on different or missing dots`() {
            val suffixedDeck3 = listOf("Deck 3 Long", "Deck 3i", "Deck 3O", "Deck 3/0")
            for (raw in suffixedDeck3) {
                assertEquals(
                    3,
                    SupportDeckSelector.resolveDeckIdentity(
                        SupportDeckSelector.parseDeckLabel(raw, dotDeck = 3),
                        dotDeck = 3,
                        ocrText = raw,
                    ),
                    "'$raw' must resolve to 3 when page dots prove deck 3",
                )
                assertEquals(
                    3,
                    SupportDeckSelector.resolveDeckIdentity(raw, SupportDeckTypeProbe.DeckDotProbeResult.Active(3)),
                    "'$raw' with Active(3) must resolve to 3",
                )
                assertNull(
                    SupportDeckSelector.resolveDeckIdentity(
                        SupportDeckSelector.parseDeckLabel(raw, dotDeck = 4),
                        dotDeck = 4,
                        ocrText = raw,
                    ),
                    "'$raw' must fail closed when page dots prove deck 4",
                )
                assertNull(
                    SupportDeckSelector.resolveDeckIdentity(raw, SupportDeckTypeProbe.DeckDotProbeResult.Active(4)),
                    "'$raw' with Active(4) must fail closed",
                )
                assertNull(
                    SupportDeckSelector.parseDeckLabel(raw, dotDeck = null),
                    "'$raw' must not parse without page dots",
                )
                assertNull(
                    SupportDeckSelector.resolveDeckIdentity(
                        SupportDeckSelector.parseDeckLabel(raw, dotDeck = null),
                        dotDeck = null,
                        ocrText = raw,
                    ),
                    "'$raw' must fail closed with null dots",
                )
                assertNull(
                    SupportDeckSelector.resolveDeckIdentity(
                        raw,
                        SupportDeckTypeProbe.DeckDotProbeResult.Unreadable(activeSlots = emptySet(), inactiveSlots = emptySet()),
                    ),
                    "'$raw' must fail closed when dots are unreadable",
                )
                assertNull(
                    SupportDeckSelector.resolveDeckIdentity(raw, SupportDeckTypeProbe.DeckDotProbeResult.NotSupportFormation),
                    "'$raw' must fail closed off Support Formation",
                )
            }
        }

        @Test
        fun `renamed Deck 1 capture with masked top HUD resolves to Deck 1 via page dots at 720p, 1080p, and 1440p`() {
            val img = loadFixture("traineeindeck/deck1_renamed_masked.png")
            assertEquals(1080, img.width)
            assertEquals(1920, img.height)
            // Confirm top HUD band (y = 0..225) is solid black with no identifying account data.
            for (y in listOf(0, 60, 120, 180, 225)) {
                for (x in 0 until img.width step 40) {
                    assertEquals(0xFF000000.toInt(), img.getRGB(x, y), "expected masked black pixel at ($x,$y)")
                }
            }
            assertNull(SupportDeckSelector.parseDeckLabel("fan farmin"))
            val sampler = SparkPixelSampler { x, y -> img.getRGB(x, y) }
            assertEquals(1, SupportDeckTypeProbe.readActiveDeckDot(sampler, img.width, img.height))
            assertEquals(1, SupportDeckSelector.resolveDeckIdentity(SupportDeckSelector.parseDeckLabel("fan farmin"), SupportDeckTypeProbe.readActiveDeckDot(sampler, img.width, img.height)))
            assertEquals(1, SupportDeckTypeProbe.readActiveDeckDot(scaledSampler(img, 720, 1280), 720, 1280))
            assertEquals(1, SupportDeckTypeProbe.readActiveDeckDot(scaledSampler(img, 1440, 2560), 1440, 2560))
        }

        @Test
        fun `tall 20x9 phone Support Formation resolves Deck 7 via formation gate and page dots while non-formation tall frames fail closed`() {
            val img = loadFixture("traineeindeck/deck7_tall_20x9_masked.png")
            assertEquals(1080, img.width)
            assertEquals(2316, img.height)
            // Confirm top HUD band (y = 0..315) is solid black with no identifying account data.
            for (y in listOf(0, 80, 160, 240, 315)) {
                for (x in 0 until img.width step 40) {
                    assertEquals(0xFF000000.toInt(), img.getRGB(x, y), "expected masked black pixel at ($x,$y)")
                }
            }
            val sampler = SparkPixelSampler { x, y -> img.getRGB(x, y) }
            val priorInset = com.steve1316.uma_android_automation.utils.screenTopInset
            try {
                // Works both when screenTopInset is uninitialized (0) and when set to the measured phone inset (94).
                for (inset in listOf(0, 94)) {
                    com.steve1316.uma_android_automation.utils.screenTopInset = inset
                    assertTrue(
                        SupportDeckTypeProbe.isSixSlotSupportFormation(sampler, img.width, img.height),
                        "20:9 Support Formation must pass chrome gate with topInset=$inset",
                    )
                    assertEquals(
                        SupportDeckTypeProbe.DeckDotProbeResult.Active(7),
                        SupportDeckTypeProbe.probeActiveDeckDot(sampler, img.width, img.height),
                        "20:9 Support Formation must read active dot 7 with topInset=$inset",
                    )
                    assertEquals(7, CareerLaunchNavigator.readDeckIdentityFromScreen({ "Deck 7" }, sampler, img.width, img.height).second)
                    assertEquals(7, CareerLaunchNavigator.readDeckIdentityFromScreen({ "Speed Farm" }, sampler, img.width, img.height).second)
                    assertEquals(7, CareerLaunchNavigator.readDeckIdentityFromScreen({ "" }, sampler, img.width, img.height).second)
                    assertNull(
                        CareerLaunchNavigator.readDeckIdentityFromScreen({ "Deck 6" }, sampler, img.width, img.height).second,
                        "OCR/dot disagreement must still fail closed on 20:9 phones",
                    )
                }

                // Also works on non-1080-wide tall 20:9 phones (720x1544, 2/3 scale) across zero and non-zero canonical insets.
                for (inset in listOf(0, 24, 94)) {
                    com.steve1316.uma_android_automation.utils.screenTopInset = inset
                    assertEquals(
                        SupportDeckTypeProbe.DeckDotProbeResult.Active(7),
                        SupportDeckTypeProbe.probeActiveDeckDot(scaledSampler(img, 720, 1544), 720, 1544),
                        "scaled 720x1544 20:9 Support Formation must resolve Deck 7 with topInset=$inset",
                    )
                }

                // Cutout-less tall phone (actualInset=0, panel shifted up by 47 px) with stale screenTopInset=94
                // must not clip the 60 px green header run or misread dots as Unreadable.
                com.steve1316.uma_android_automation.utils.screenTopInset = 94
                val noCutoutTallSampler =
                    SparkPixelSampler { x, y ->
                        val sy = (y + 47).coerceIn(0, img.height - 1)
                        img.getRGB(x, sy)
                    }
                assertEquals(
                    SupportDeckTypeProbe.DeckDotProbeResult.Active(7),
                    SupportDeckTypeProbe.probeActiveDeckDot(noCutoutTallSampler, img.width, img.height),
                    "cutout-less 20:9 frame with stale screenTopInset=94 must center cleanly on the header band and read Deck 7",
                )

                // Non-formation 20:9 screen (e.g. Friends pink bar missing or unrelated screen padded to 1080x2316) stays fail closed.
                val withoutFriendsBar =
                    SparkPixelSampler { x, y ->
                        if (y in 1390..1490) 0xFFFFFFFF.toInt() else img.getRGB(x, y)
                    }
                assertFalse(SupportDeckTypeProbe.isSixSlotSupportFormation(withoutFriendsBar, img.width, img.height))
                assertEquals(
                    SupportDeckTypeProbe.DeckDotProbeResult.NotSupportFormation,
                    SupportDeckTypeProbe.probeActiveDeckDot(withoutFriendsBar, img.width, img.height),
                )
                assertNull(CareerLaunchNavigator.readDeckIdentityFromScreen({ "Deck 7" }, withoutFriendsBar, img.width, img.height).second)

                val borrowPicker = loadFixture("traineeindeck/borrow_picker_duplicate_support.png")
                val tallBorrowPicker =
                    SparkPixelSampler { x, y ->
                        val sy = (y - 200).coerceIn(0, borrowPicker.height - 1)
                        borrowPicker.getRGB(x, sy)
                    }
                assertFalse(SupportDeckTypeProbe.isSixSlotSupportFormation(tallBorrowPicker, 1080, 2316))
                assertNull(CareerLaunchNavigator.readDeckIdentityFromScreen({ "Deck 7" }, tallBorrowPicker, 1080, 2316).second)
            } finally {
                com.steve1316.uma_android_automation.utils.screenTopInset = priorInset
            }
        }

        @Test
        fun `16x9 Support Formation Deck 9 with bottom-row Scenario Link glow and Deck 10 step sequence resolve cleanly`() {
            val img = loadFixture("traineeindeck/deck9_scenario_link_glow_masked.png")
            assertEquals(1080, img.width)
            assertEquals(1920, img.height)
            // Confirm top HUD band (y = 0..225) is solid black with no identifying account data.
            for (y in listOf(0, 60, 120, 180, 225)) {
                for (x in 0 until img.width step 40) {
                    assertEquals(0xFF000000.toInt(), img.getRGB(x, y), "expected masked black pixel at ($x,$y)")
                }
            }
            val sampler = SparkPixelSampler { x, y -> img.getRGB(x, y) }
            assertTrue(
                SupportDeckTypeProbe.isSixSlotSupportFormation(sampler, img.width, img.height),
                "Deck 9 with Scenario Link card glow must pass the 6-slot Support Formation gate",
            )
            assertEquals(
                SupportDeckTypeProbe.DeckDotProbeResult.Active(9),
                SupportDeckTypeProbe.probeActiveDeckDot(sampler, img.width, img.height),
            )
            assertEquals(9, CareerLaunchNavigator.readDeckIdentityFromScreen({ "Deck 9" }, sampler, img.width, img.height).second)
            assertEquals(9, CareerLaunchNavigator.readDeckIdentityFromScreen({ "" }, sampler, img.width, img.height).second)
            assertNull(
                CareerLaunchNavigator.readDeckIdentityFromScreen({ "Deck 8" }, sampler, img.width, img.height).second,
                "OCR/dot disagreement must still fail closed on Deck 9",
            )
            assertEquals(9, SupportDeckTypeProbe.readActiveDeckDot(scaledSampler(img, 720, 1280), 720, 1280))
            assertEquals(9, SupportDeckTypeProbe.readActiveDeckDot(scaledSampler(img, 1440, 2560), 1440, 2560))

            // Even if all three bottom-row cards emit a Scenario Link glow down to y=1228 on Deck 10,
            // the white bottom legend band and side flanks stay clean and Deck 10 resolves cleanly.
            val allBottomGlowDeck10 =
                SparkPixelSampler { x, y ->
                    when {
                        y in 1218..1230 && x in 200..880 -> 0xFF84EDCC.toInt()
                        // Swap active dot from 9 (x=624) to 10 (x=648).
                        x in 618..630 && y in 1436..1448 -> 0xFF794016.toInt()
                        x in 642..654 && y in 1436..1448 -> 0xFF9CDE18.toInt()
                        else -> img.getRGB(x, y)
                    }
                }
            assertEquals(
                SupportDeckTypeProbe.DeckDotProbeResult.Active(10),
                SupportDeckTypeProbe.probeActiveDeckDot(allBottomGlowDeck10, img.width, img.height),
            )
            assertEquals(10, CareerLaunchNavigator.readDeckIdentityFromScreen({ "Deck 10" }, allBottomGlowDeck10, img.width, img.height).second)

            // Stepping from Deck 10 -> Deck 9 (real glow frame) -> ... -> Deck 5 and Deck 5 -> 4 -> 3 both verify cleanly.
            val deck5Img = loadFixture("traineeindeck/deck2_speed4_stamina2.png")
            fun deckFrameSampler(slot: Int): SparkPixelSampler =
                when (slot) {
                    10 -> allBottomGlowDeck10
                    9 -> sampler
                    else -> {
                        val activeX = 432 + (slot - 1) * 24
                        SparkPixelSampler { x, y ->
                            when {
                                // Clear Deck 2's active dot (x=456) and light target slot dot.
                                x in 450..462 && y in 1436..1448 -> 0xFF794016.toInt()
                                x in (activeX - 6)..(activeX + 6) && y in 1436..1448 -> 0xFF9CDE18.toInt()
                                else -> deck5Img.getRGB(x, y)
                            }
                        }
                    }
                }

            val highSteps = mutableListOf(10, 9, 8, 7, 6, 5).iterator()
            val highTaps = mutableListOf<SupportDeckSelector.Direction>()
            val highOutcome =
                SupportDeckSelector.run(
                    requested = 5,
                    readDeck = {
                        val slot = highSteps.next()
                        CareerLaunchNavigator.readDeckIdentityFromScreen(
                            { "Deck $slot" },
                            deckFrameSampler(slot),
                            img.width,
                            img.height,
                        ).second
                    },
                    tapArrow = { highTaps.add(it) },
                )
            assertTrue(highOutcome is SupportDeckSelector.Outcome.Verified, "10 -> 5 sequence must verify across Deck 9 glow")
            assertEquals(List(5) { SupportDeckSelector.Direction.LEFT }, highTaps)

            val lowSteps = mutableListOf(5, 4, 3).iterator()
            val lowTaps = mutableListOf<SupportDeckSelector.Direction>()
            val lowOutcome =
                SupportDeckSelector.run(
                    requested = 3,
                    readDeck = {
                        val slot = lowSteps.next()
                        CareerLaunchNavigator.readDeckIdentityFromScreen(
                            { "Deck $slot" },
                            deckFrameSampler(slot),
                            img.width,
                            img.height,
                        ).second
                    },
                    tapArrow = { lowTaps.add(it) },
                )
            assertTrue(lowOutcome is SupportDeckSelector.Outcome.Verified, "5 -> 3 sequence must verify")
            assertEquals(List(2) { SupportDeckSelector.Direction.LEFT }, lowTaps)

            // Painted non-white flanks beside the legend strip must still fail closed.
            val nonWhiteFlanks =
                SparkPixelSampler { x, y ->
                    if (y in 1255..1310 && (x in 110..190 || x in 890..970)) 0xFF334455.toInt() else img.getRGB(x, y)
                }
            assertFalse(SupportDeckTypeProbe.isSixSlotSupportFormation(nonWhiteFlanks, img.width, img.height))
            assertEquals(
                SupportDeckTypeProbe.DeckDotProbeResult.NotSupportFormation,
                SupportDeckTypeProbe.probeActiveDeckDot(nonWhiteFlanks, img.width, img.height),
            )
        }

        @Test
        fun `existing Support Formation captures read their exact active deck slot from the page dots`() {
            val expected =
                mapOf(
                    "traineeindeck/deck2_speed4_stamina2.png" to 2,
                    "traineeindeck/support_formation_valid.png" to 7,
                    "traineeindeck/trainee_in_deck_before_borrow.png" to 7,
                    "traineeindeck/trainee_in_deck_slot2.png" to 7,
                    "traineeindeck/trainee_in_deck_slot4.png" to 7,
                )
            for ((path, want) in expected) {
                val img = loadFixture(path)
                val sampler = SparkPixelSampler { x, y -> img.getRGB(x, y) }
                assertEquals(want, SupportDeckTypeProbe.readActiveDeckDot(sampler, img.width, img.height), "wrong active deck dot on $path")
            }
        }

        @Test
        fun `corrupted, covered, duplicate, or missing dots and non-formation screens fail closed`() {
            val img = loadFixture("traineeindeck/deck1_renamed_masked.png")
            // Covered dot 5 (white overlay at x=528, y=1442): fails closed.
            val coveredDot =
                SparkPixelSampler { x, y ->
                    if (x in 520..536 && y in 1434..1450) 0xFFFFFFFF.toInt() else img.getRGB(x, y)
                }
            assertNull(SupportDeckTypeProbe.readActiveDeckDot(coveredDot, img.width, img.height))
            // Two active green dots (dot 1 and dot 3): fails closed.
            val twoGreenDots =
                SparkPixelSampler { x, y ->
                    if (x in 474..486 && y in 1436..1448) 0xFF9CDE18.toInt() else img.getRGB(x, y)
                }
            assertNull(SupportDeckTypeProbe.readActiveDeckDot(twoGreenDots, img.width, img.height))
            // Zero active green dots (dot 1 painted inactive brown): fails closed.
            val zeroGreenDots =
                SparkPixelSampler { x, y ->
                    if (x in 426..438 && y in 1436..1448) 0xFF794016.toInt() else img.getRGB(x, y)
                }
            assertNull(SupportDeckTypeProbe.readActiveDeckDot(zeroGreenDots, img.width, img.height))

            // Non-formation screens must return null even if a valid 10-dot indicator row is painted onto them.
            val borrowPicker = loadFixture("traineeindeck/borrow_picker_duplicate_support.png")
            assertNull(SupportDeckTypeProbe.readActiveDeckDot(SparkPixelSampler { x, y -> borrowPicker.getRGB(x, y) }, borrowPicker.width, borrowPicker.height))
            val borrowPickerWithPaintedDots =
                SparkPixelSampler { x, y ->
                    if (y in 1430..1455) img.getRGB(x, y) else borrowPicker.getRGB(x, y)
                }
            assertNull(
                SupportDeckTypeProbe.readActiveDeckDot(borrowPickerWithPaintedDots, borrowPicker.width, borrowPicker.height),
                "non-formation screen with a valid 10-dot row painted in must still fail closed via the 6-slot Support Formation gate",
            )
            assertNull(
                CareerLaunchNavigator.readDeckIdentityFromScreen({ "" }, borrowPickerWithPaintedDots, borrowPicker.width, borrowPicker.height).second,
                "navigator deck read must reject a non-formation screen even when valid page dots are present",
            )
            assertNull(
                CareerLaunchNavigator.readDeckIdentityFromScreen({ "Deck 7" }, borrowPickerWithPaintedDots, borrowPicker.width, borrowPicker.height).second,
                "navigator deck read must reject valid numeric OCR on a non-formation screen",
            )
            assertNull(
                CareerLaunchNavigator.readDeckIdentityFromScreen({ "Deck 7" }, twoGreenDots, img.width, img.height).second,
                "navigator deck read must reject valid numeric OCR when two dots are active green",
            )
            assertNull(
                CareerLaunchNavigator.readDeckIdentityFromScreen({ "Deck 7" }, zeroGreenDots, img.width, img.height).second,
                "navigator deck read must reject valid numeric OCR when all 10 dots are inactive brown",
            )
            assertNull(
                CareerLaunchNavigator.readDeckIdentityFromScreen({ "Deck 7" }, coveredDot, img.width, img.height).second,
                "navigator deck read must reject 'Deck 7' when dot 5 is occluded and visible dot 1 is active green / dot 7 is inactive brown",
            )
            assertEquals(
                1,
                CareerLaunchNavigator.readDeckIdentityFromScreen({ "Deck 1" }, coveredDot, img.width, img.height).second,
                "clean numeric OCR matching the visible active dot on a verified formation with one unrelated occluded dot remains accepted",
            )
            assertEquals(
                7,
                SupportDeckSelector.resolveDeckIdentity(
                    "Deck 7",
                    SupportDeckTypeProbe.DeckDotProbeResult.Unreadable(activeSlots = emptySet(), inactiveSlots = emptySet()),
                ),
                "verified Support Formation with all dots occluded still allows clean numeric OCR",
            )
        }

        @Test
        fun `navigator readDeckNumberWithRaw returns page-dot identity when OCR gives no number and fails closed on disagreement`() {
            val img = loadFixture("traineeindeck/deck1_renamed_masked.png")
            val formationSampler = SparkPixelSampler { x, y -> img.getRGB(x, y) }

            val renamedRead =
                CareerLaunchNavigator.readDeckIdentityFromScreen(
                    ocrLabel = { "fan farmin" },
                    sampler = formationSampler,
                    width = img.width,
                    height = img.height,
                )
            assertEquals("fan farmin", renamedRead.first)
            assertEquals(1, renamedRead.second, "navigator deck read must return the page-dot deck when OCR yields a custom deck name")

            val ocrFailureRead =
                CareerLaunchNavigator.readDeckIdentityFromScreen(
                    ocrLabel = { throw RuntimeException("OCR failed") },
                    sampler = formationSampler,
                    width = img.width,
                    height = img.height,
                )
            assertEquals("", ocrFailureRead.first)
            assertEquals(1, ocrFailureRead.second, "navigator deck read must fall back to verified page dots when OCR returns empty")

            val contradictedRead =
                CareerLaunchNavigator.readDeckIdentityFromScreen(
                    ocrLabel = { "Deck 2" },
                    sampler = formationSampler,
                    width = img.width,
                    height = img.height,
                )
            assertNull(contradictedRead.second, "navigator deck read must fail closed when OCR and page dots disagree")

            val nav = sourceFile("CareerLaunchNavigator.kt").readText().replace("\r\n", "\n")
            val fn = nav.substringAfter("private fun readDeckNumberWithRaw(").substringBefore("private fun tapDeckArrow(")
            assertTrue(
                fn.contains("return readDeckIdentityFromScreen("),
                "readDeckNumberWithRaw must delegate directly to readDeckIdentityFromScreen",
            )
            assertTrue(
                fn.contains("formatDeckReadLogLine(raw, dotProbe, resolved)"),
                "readDeckNumberWithRaw must log the dot probe result on every support deck read",
            )

            val deck9Img = loadFixture("traineeindeck/deck9_scenario_link_glow_masked.png")
            val logged = mutableListOf<String>()
            CareerLaunchNavigator.readDeckIdentityFromScreen(
                ocrLabel = { "Deck 9" },
                sampler = SparkPixelSampler { x, y -> deck9Img.getRGB(x, y) },
                width = deck9Img.width,
                height = deck9Img.height,
                onRead = { raw, dotProbe, resolved ->
                    logged += CareerLaunchNavigator.formatDeckReadLogLine(raw, dotProbe, resolved)
                },
            )
            assertEquals(listOf("[SUPPORT_DECK] read raw='Deck 9' dots=Active(9) resolved=9"), logged)
            assertEquals(
                "[SUPPORT_DECK] read raw='Deck 9' dots=NotSupportFormation resolved=null",
                CareerLaunchNavigator.formatDeckReadLogLine(
                    "Deck 9",
                    SupportDeckTypeProbe.DeckDotProbeResult.NotSupportFormation,
                    null,
                ),
            )
            assertEquals(
                "[SUPPORT_DECK] read raw='Deck 9' dots=Contradictory(active=[1, 9], inactive=[2]) resolved=null",
                CareerLaunchNavigator.formatDeckReadLogLine(
                    "Deck 9",
                    SupportDeckTypeProbe.DeckDotProbeResult.Contradictory(setOf(1, 9), setOf(2)),
                    null,
                ),
            )
            assertEquals(
                "[SUPPORT_DECK] read raw='Deck 9' dots=Unreadable(active=[], inactive=[1]) resolved=9",
                CareerLaunchNavigator.formatDeckReadLogLine(
                    "Deck 9",
                    SupportDeckTypeProbe.DeckDotProbeResult.Unreadable(emptySet(), setOf(1)),
                    9,
                ),
            )
        }

        @Test
        fun `build-aware owned-deck contradiction blocks with REQUIRED_DECK and surfaces failed Friends-slot rollback`() {
            val deckContradictionPre =
                LaunchPreconditions(
                    intentPresent = true,
                    intentBuildAware = true,
                    freshLocateUnique = true,
                    borrowSelected = true,
                    borrowIdentityVerified = true,
                    ownedDeckIntact = false,
                    upstreamLaunchGatesHeld = true,
                    onSupportFormation = true,
                    startCareerPresent = true,
                    noDebugConflict = true,
                )
            val deckContradictionLaunch =
                BuildAwareLaunchResult(
                    state = BuildAwareLaunchGate.evaluate(deckContradictionPre),
                    preconditions = deckContradictionPre,
                    furthestStage = BuildAwareLaunchGate.furthestStageReached(deckContradictionPre),
                    slotCommitted = true,
                    deckNumberAtStart = 1,
                    deckNumberAtEnd = null,
                    reason = "precondition unmet",
                )

            val rolledBackFailure = CareerLaunchNavigator.buildBlockedBuildAwareFailure(deckContradictionLaunch, requiredDeck = 1, rollbackSucceeded = true)
            assertEquals("REQUIRED_DECK", rolledBackFailure.reasonKey, "post-borrow deck contradiction must carry REQUIRED_DECK reasonKey")
            assertTrue(rolledBackFailure.reason.contains("unreadable or disagreed with page dots"), rolledBackFailure.reason)
            assertTrue(rolledBackFailure.recommendedAction.contains("Confirm Deck 1 is selected"), rolledBackFailure.recommendedAction)
            assertFalse(rolledBackFailure.recommendedAction.contains("smart_borrow_intent.json"), rolledBackFailure.recommendedAction)

            val failedRollback = CareerLaunchNavigator.buildBlockedBuildAwareFailure(deckContradictionLaunch, requiredDeck = 1, rollbackSucceeded = false)
            assertEquals("REQUIRED_DECK", failedRollback.reasonKey)
            assertTrue(failedRollback.reason.contains("rollback did not clear the Friends slot"), failedRollback.reason)
            assertTrue(failedRollback.recommendedAction.contains("check or clear the Friends slot"), failedRollback.recommendedAction)

            // Non-deck build-aware blocks keep empty reasonKey and intent-refresh guidance while still surfacing failed rollback.
            val unverifiedBorrowPre = deckContradictionPre.copy(borrowIdentityVerified = false, ownedDeckIntact = true)
            val unverifiedBorrowLaunch =
                BuildAwareLaunchResult(
                    state = BuildAwareLaunchGate.evaluate(unverifiedBorrowPre),
                    preconditions = unverifiedBorrowPre,
                    furthestStage = BuildAwareLaunchGate.furthestStageReached(unverifiedBorrowPre),
                    slotCommitted = true,
                    deckNumberAtStart = 1,
                    deckNumberAtEnd = 1,
                    reason = "borrow unverified",
                )
            val nonDeckCleanRollback = CareerLaunchNavigator.buildBlockedBuildAwareFailure(unverifiedBorrowLaunch, requiredDeck = 1, rollbackSucceeded = true)
            assertEquals("", nonDeckCleanRollback.reasonKey)
            assertTrue(nonDeckCleanRollback.recommendedAction.contains("smart_borrow_intent.json"))
            val nonDeckFailedRollback = CareerLaunchNavigator.buildBlockedBuildAwareFailure(unverifiedBorrowLaunch, requiredDeck = 1, rollbackSucceeded = false)
            assertTrue(nonDeckFailedRollback.recommendedAction.contains("check or clear the Friends slot"))
        }

        @Test
        fun `debugDeckNumberRead reports reconciled production identity on renamed decks and flags OCR vs page-dot contradictions`() {
            val img = loadFixture("traineeindeck/deck1_renamed_masked.png")
            val formationSampler = SparkPixelSampler { x, y -> img.getRGB(x, y) }

            val renamedLines =
                CareerLaunchNavigator.formatDeckNumberDiagnosticLines(
                    ocrLabel = { "fan farmin" },
                    sampler = formationSampler,
                    width = img.width,
                    height = img.height,
                    boxX = 85,
                    boxY = 339,
                    boxW = 220,
                    boxH = 65,
                )
            assertTrue(renamedLines[1].contains("ocrDeck=null dotDeck=1 resolved=1"), renamedLines[1])
            assertTrue(renamedLines[2].contains("no OCR box tuning needed"), renamedLines[2])
            assertFalse(renamedLines[2].contains("deckNumberBox*"), renamedLines[2])

            val contradictionLines =
                CareerLaunchNavigator.formatDeckNumberDiagnosticLines(
                    ocrLabel = { "Deck 2" },
                    sampler = formationSampler,
                    width = img.width,
                    height = img.height,
                    boxX = 85,
                    boxY = 339,
                    boxW = 220,
                    boxH = 65,
                )
            assertTrue(contradictionLines[1].contains("ocrDeck=2 dotDeck=1 resolved=null"), contradictionLines[1])
            assertTrue(contradictionLines[2].contains("contradiction fails closed in production"), contradictionLines[2])
            assertFalse(contradictionLines[2].contains("deckNumberBox*"), contradictionLines[2])

            // Off Support Formation: guidance names the Support Formation geometry check instead of malformed OCR.
            val nonFormationSampler = SparkPixelSampler { _, _ -> 0xFF000000.toInt() }
            val nonFormationLines =
                CareerLaunchNavigator.formatDeckNumberDiagnosticLines(
                    ocrLabel = { "Deck 1" },
                    sampler = nonFormationSampler,
                    width = img.width,
                    height = img.height,
                    boxX = 85,
                    boxY = 339,
                    boxW = 220,
                    boxH = 65,
                )
            assertTrue(
                nonFormationLines[2].contains("Blocked: current screen failed Support Formation geometry check."),
                nonFormationLines[2],
            )
            assertFalse(nonFormationLines[2].contains("rejected as malformed"), nonFormationLines[2])

            // Contradictory page dots (two active green dots on a valid Support Formation): guidance names contradictory dots.
            val contradictorySampler =
                SparkPixelSampler { x, y ->
                    // Paint page dot slot 2 (x=456, y=1442) with slot 1's active green pixel so slots 1 and 2 are both active.
                    if (x in 450..462 && y in 1436..1448) img.getRGB(432, 1442) else img.getRGB(x, y)
                }
            val contradictoryDotLines =
                CareerLaunchNavigator.formatDeckNumberDiagnosticLines(
                    ocrLabel = { "Deck 1" },
                    sampler = contradictorySampler,
                    width = img.width,
                    height = img.height,
                    boxX = 85,
                    boxY = 339,
                    boxW = 220,
                    boxH = 65,
                )
            assertTrue(
                contradictoryDotLines[2].contains("Blocked: Support Formation page dots were contradictory ("),
                contradictoryDotLines[2],
            )
            assertFalse(contradictoryDotLines[2].contains("rejected as malformed"), contradictoryDotLines[2])
        }

        @Test
        fun `Start Career retries on Support Formation re-verify deck identity and fail closed if the deck drifted or became unreadable`() {
            // Legacy path: first tap requires verification when unverified; any retry after an ineffective tap (attempts >= 1) forces a fresh read.
            assertTrue(CareerLaunchNavigator.shouldReverifyLegacyPostBorrowDeck(postBorrowVerified = false, startCareerClickAttempts = 0))
            assertFalse(CareerLaunchNavigator.shouldReverifyLegacyPostBorrowDeck(postBorrowVerified = true, startCareerClickAttempts = 0))
            assertTrue(
                CareerLaunchNavigator.shouldReverifyLegacyPostBorrowDeck(postBorrowVerified = true, startCareerClickAttempts = 1),
                "ineffective Start Career tap must invalidate cached post-borrow deck verification before retrying",
            )

            // Build-aware path: cached READY_TO_START_CAREER stays intact only when the live deck still matches deckNumberAtEnd and requiredDeck.
            val readyPre =
                LaunchPreconditions(
                    intentPresent = true,
                    intentBuildAware = true,
                    freshLocateUnique = true,
                    borrowSelected = true,
                    borrowIdentityVerified = true,
                    ownedDeckIntact = true,
                    upstreamLaunchGatesHeld = true,
                    onSupportFormation = true,
                    startCareerPresent = true,
                    noDebugConflict = true,
                )
            val readyLaunch =
                BuildAwareLaunchResult(
                    state = BuildAwareLaunchGate.evaluate(readyPre),
                    preconditions = readyPre,
                    furthestStage = BuildAwareLaunchGate.furthestStageReached(readyPre),
                    slotCommitted = true,
                    deckNumberAtStart = 2,
                    deckNumberAtEnd = 2,
                )
            assertTrue(BuildAwareLaunchGate.canStartCareer(readyLaunch.state))
            assertNull(CareerLaunchNavigator.revokeCachedBuildAwareReadyIfDeckDrifted(readyLaunch, currentDeck = 2, requiredDeck = 2))
            assertNull(CareerLaunchNavigator.revokeCachedBuildAwareReadyIfDeckDrifted(readyLaunch, currentDeck = 2, requiredDeck = null))

            val drifted = CareerLaunchNavigator.revokeCachedBuildAwareReadyIfDeckDrifted(readyLaunch, currentDeck = 3, requiredDeck = 2)
            assertTrue(drifted != null && !BuildAwareLaunchGate.canStartCareer(drifted.state))
            assertEquals("REQUIRED_DECK", CareerLaunchNavigator.buildBlockedBuildAwareFailure(drifted!!, requiredDeck = 2, rollbackSucceeded = true).reasonKey)

            val unreadable = CareerLaunchNavigator.revokeCachedBuildAwareReadyIfDeckDrifted(readyLaunch, currentDeck = null, requiredDeck = null)
            assertTrue(unreadable != null && !BuildAwareLaunchGate.canStartCareer(unreadable.state))
            assertEquals("REQUIRED_DECK", CareerLaunchNavigator.buildBlockedBuildAwareFailure(unreadable!!, requiredDeck = null, rollbackSucceeded = true).reasonKey)

            // READY-but-wrong-deck failure must surface a failed borrow rollback in both reason and recommendedAction.
            val cleanWrongDeck = CareerLaunchNavigator.buildReadyWrongDeckFailure(deckNumberAtEnd = 3, requiredDeck = 1, slotCommitted = true, rollbackSucceeded = true)
            assertEquals("REQUIRED_DECK", cleanWrongDeck.reasonKey)
            assertFalse(cleanWrongDeck.reason.contains("rollback did not clear the Friends slot"))
            assertFalse(cleanWrongDeck.recommendedAction.contains("check or clear the Friends slot"))

            val failedWrongDeck = CareerLaunchNavigator.buildReadyWrongDeckFailure(deckNumberAtEnd = 3, requiredDeck = 1, slotCommitted = true, rollbackSucceeded = false)
            assertEquals("REQUIRED_DECK", failedWrongDeck.reasonKey)
            assertTrue(failedWrongDeck.reason.contains("rollback did not clear the Friends slot"), failedWrongDeck.reason)
            assertTrue(failedWrongDeck.recommendedAction.contains("check or clear the Friends slot"), failedWrongDeck.recommendedAction)

            // Call-site pins: both legacy and build-aware Start Career retry paths call the deck re-verify helpers, and READY-wrong-deck checks rolledBack.
            val navSrc = sourceFile("CareerLaunchNavigator.kt").readText().replace("\r\n", "\n")
            val legacyHandler = navSrc.substringAfter("private fun handleSupportDeckScreen(").substringBefore("private fun handleBuildAwareLaunch(")
            assertTrue(legacyHandler.contains("shouldReverifyLegacyPostBorrowDeck(supportDeckPostBorrowVerified, startCareerClickAttempts)"))
            val buildHandler = navSrc.substringAfter("private fun handleBuildAwareLaunch(").substringBefore("private fun runBorrowStep(")
            assertTrue(buildHandler.contains("revokeCachedBuildAwareReadyIfDeckDrifted(existing, currentDeck, requiredDeck)"))
            assertTrue(buildHandler.contains("buildReadyWrongDeckFailure(launch.deckNumberAtEnd, requiredDeck, launch.slotCommitted, rolledBack)"))
            assertEquals("committed borrow rolled back (empty=true)", CareerLaunchNavigator.formatBorrowRollbackLogStatus(true))
            assertEquals("committed borrow rollback failed (empty=false)", CareerLaunchNavigator.formatBorrowRollbackLogStatus(false))
            assertFalse(buildHandler.contains("committed borrow rolled back (empty=\$rolled)"), "failed rollback must not log 'rolled back'")
        }
    }

    @Nested
    @DisplayName("stepToward (shortest linear path)")
    inner class StepToward {
        @Test
        fun `moves right toward a higher deck and left toward a lower one`() {
            assertEquals(SupportDeckSelector.Direction.RIGHT, SupportDeckSelector.stepToward(2, 5))
            assertEquals(SupportDeckSelector.Direction.LEFT, SupportDeckSelector.stepToward(5, 2))
        }

        @Test
        fun `is null when already on the requested deck`() {
            assertNull(SupportDeckSelector.stepToward(5, 5))
        }
    }

    @Nested
    @DisplayName("run (bounded read -> navigate -> verify, fail closed)")
    inner class Run {
        @Test
        fun `already on the requested deck verifies with no navigation`() {
            val taps = mutableListOf<SupportDeckSelector.Direction>()
            val outcome = SupportDeckSelector.run(5, scriptedReads(5), { taps.add(it) })
            assertTrue(outcome is SupportDeckSelector.Outcome.Verified)
            assertTrue(taps.isEmpty())
        }

        @Test
        fun `navigates up from the default deck to the requested one`() {
            val taps = mutableListOf<SupportDeckSelector.Direction>()
            val outcome = SupportDeckSelector.run(5, scriptedReads(2, 3, 4, 5), { taps.add(it) })
            assertTrue(outcome is SupportDeckSelector.Outcome.Verified)
            assertEquals(listOf(SupportDeckSelector.Direction.RIGHT, SupportDeckSelector.Direction.RIGHT, SupportDeckSelector.Direction.RIGHT), taps)
        }

        @Test
        fun `navigates down in the opposite direction`() {
            val taps = mutableListOf<SupportDeckSelector.Direction>()
            val outcome = SupportDeckSelector.run(2, scriptedReads(5, 4, 3, 2), { taps.add(it) })
            assertTrue(outcome is SupportDeckSelector.Outcome.Verified)
            assertEquals(listOf(SupportDeckSelector.Direction.LEFT, SupportDeckSelector.Direction.LEFT, SupportDeckSelector.Direction.LEFT), taps)
        }

        @Test
        fun `an unreadable initial deck blocks with no navigation`() {
            val taps = mutableListOf<SupportDeckSelector.Direction>()
            val outcome = SupportDeckSelector.run(5, scriptedReads(null), { taps.add(it) })
            assertTrue(outcome is SupportDeckSelector.Outcome.Blocked)
            assertTrue(taps.isEmpty())
        }

        @Test
        fun `an unreadable deck after a tap blocks`() {
            val outcome = SupportDeckSelector.run(5, scriptedReads(2, 3, null), {})
            assertTrue(outcome is SupportDeckSelector.Outcome.Blocked)
        }

        @Test
        fun `a stalled arrow (number does not change) blocks`() {
            val outcome = SupportDeckSelector.run(5, scriptedReads(2, 2), {})
            assertTrue(outcome is SupportDeckSelector.Outcome.Blocked)
            assertTrue((outcome as SupportDeckSelector.Outcome.Blocked).reason.contains("stalled"))
        }

        @Test
        fun `an out-of-range request blocks immediately (config fail closed)`() {
            val zeroTaps = mutableListOf<SupportDeckSelector.Direction>()
            assertTrue(SupportDeckSelector.run(0, scriptedReads(2), { zeroTaps.add(it) }) is SupportDeckSelector.Outcome.Blocked)
            assertTrue(zeroTaps.isEmpty())
            assertTrue(SupportDeckSelector.run(11, scriptedReads(2), {}) is SupportDeckSelector.Outcome.Blocked)
            assertTrue(SupportDeckSelector.run(-1, scriptedReads(2), {}) is SupportDeckSelector.Outcome.Blocked)
        }

        @Test
        fun `exceeding the step bound blocks rather than looping`() {
            val outcome = SupportDeckSelector.run(5, scriptedReads(2, 3, 4), { }, maxSteps = 2)
            assertTrue(outcome is SupportDeckSelector.Outcome.Blocked)
        }
    }

    @Nested
    @DisplayName("looking again at an unreadable number")
    inner class LookingAgain {
        private var looks = 0
        private var pauses = 0
        private var stopped = false

        private fun reader(vararg values: Int?): () -> Int? {
            val reads = values.toMutableList()
            return {
                looks++
                reads.removeAt(0)
            }
        }

        private fun look(read: () -> Int?): Int? = SupportDeckSelector.readLookingAgain(pause = { pauses++ }, stopped = { stopped }, read = read)

        private fun select(requested: Int, read: () -> Int?, taps: MutableList<SupportDeckSelector.Direction>) =
            SupportDeckSelector.run(requested, { look(read) }, { taps.add(it) })

        @Test
        fun `an unreadable first look, then the required deck, verifies without a tap`() {
            val taps = mutableListOf<SupportDeckSelector.Direction>()
            assertEquals(SupportDeckSelector.Outcome.Verified, select(5, reader(null, 5), taps))
            assertTrue(taps.isEmpty())
            assertEquals(2 to 1, looks to pauses)
        }

        @Test
        fun `an unreadable look after an arrow tap is repeated without another tap`() {
            val taps = mutableListOf<SupportDeckSelector.Direction>()
            assertEquals(SupportDeckSelector.Outcome.Verified, select(5, reader(4, null, null, 5), taps))
            assertEquals(listOf(SupportDeckSelector.Direction.RIGHT), taps)
        }

        @Test
        fun `three unreadable looks block`() {
            val taps = mutableListOf<SupportDeckSelector.Direction>()
            assertTrue(select(5, reader(null, null, null, 5), taps) is SupportDeckSelector.Outcome.Blocked)
            assertEquals(3 to 2, looks to pauses)
            assertTrue(taps.isEmpty())
        }

        @Test
        fun `a wrong number that was read gets no second look`() {
            assertEquals(4, look(reader(4, 5)))
            assertEquals(1 to 0, looks to pauses)
        }

        @Test
        fun `a stop ends the looking`() {
            stopped = true
            assertEquals(null, look(reader(null, 5)))
            assertEquals(1 to 0, looks to pauses)
        }
    }

    @Nested
    @DisplayName("navigator wiring (source guard)")
    inner class NavigatorWiring {
        @Test
        fun `every deck read that decides a launch looks again on fresh captures, and only looks`() {
            assertTrue(deckHandler().contains("readDeck = { lookAgain { readDeckNumber(iu.getSourceBitmap()) } }"), "first look and after an arrow tap")
            assertTrue(deckHandler().contains("lookAgain { readDeckNumber(frame ?: iu.getSourceBitmap()).also { frame = null } }"), "after the borrow")
            assertTrue(nav.contains("val currentDeck = lookAgain { readDeckNumber(iu.getSourceBitmap()) }"), "the build-aware retry")
            val helper = nav.substringAfter("private fun <T : Any> lookAgain(read: () -> T?): T? =").substringBefore("\n\n")
            assertTrue(helper.contains("pause = { waitSafe(SupportDeckSelector.LOOK_AGAIN_SECONDS) }, stopped = ::isHardStopped"))
            assertFalse(helper.contains("tap", ignoreCase = true) || helper.contains("click"))
        }

        @Test
        fun `an unreadable Final Confirmation mode is looked at again on a fresh capture, a read one is taken at once`() {
            val mode = nav.substringAfter("private fun readFinalConfirmationMode(): FinalConfirmationMode =").substringBefore("\n\n")
            assertTrue(mode.indexOf("lookAgain {") in 0 until mode.indexOf("iu.getSourceBitmap()"), "each look captures")
            assertTrue(mode.contains(".takeUnless { it == FinalConfirmationMode.MODE_UNRECOGNIZED }"), "only an unrecognized mode is looked at again")
            assertTrue(mode.contains("} ?: FinalConfirmationMode.MODE_UNRECOGNIZED"), "still refused after the last look")
        }

        private val nav by lazy { sourceFile("CareerLaunchNavigator.kt").readText().replace("\r\n", "\n") }

        private fun deckHandler(): String {
            val start = nav.indexOf("private fun handleSupportDeckScreen(")
            assertTrue(start >= 0, "handleSupportDeckScreen exists")
            val end = nav.indexOf("\n    private fun ", start + 1)
            return nav.substring(start, if (end >= 0) end else nav.length)
        }

        @Test
        fun `navigate resolves the required deck through the selector, reset per attempt`() {
            assertTrue(nav.contains("SupportDeckSelector.requestedIndexOrNull("), "the required deck is derived through the pure gate")
            assertTrue(nav.contains("SupportDeckSelector.resolveRequestedIndex("), "navigate must resolve per-rotation deck overrides through the selector")
            assertTrue(nav.contains("appliedRotationSupportDeckIndex"), "navigate must read the rotation deck override")
            assertTrue(nav.contains("supportDeckPreBorrowVerified = false"), "pre-borrow verification is reset per navigate()")
            assertTrue(nav.contains("supportDeckPostBorrowVerified = false"), "post-borrow verification is reset per navigate()")
        }

        @Test
        fun `StartModule syncs rotation support deck overrides at both resync and run-apply sites and resets them on non-rotation runs`() {
            val startSrc = sourceFile("StartModule.kt").readText().replace("\r\n", "\n")
            val syncCall = "setAppliedRotationSupportDeckIndex(context, rotation.supportDeckForIndex(index))"
            val resyncFn = startSrc.substringAfter("fun resyncRotationOntoCareer(").substringBefore("\n        /**")
            val applyFn = startSrc.substringAfter("private fun applyRotationForRun(").substringBefore("\n    /**")
            assertTrue(resyncFn.contains(syncCall), "resyncRotationOntoCareer must sync appliedRotationSupportDeckIndex")
            assertTrue(applyFn.contains(syncCall), "applyRotationForRun must sync appliedRotationSupportDeckIndex")
            assertEquals(2, Regex(Regex.escape(syncCall)).findAll(startSrc).count(), "both rotation deck sync sites must stay wired")
            assertTrue(startSrc.contains("if (!(enableRunQueue && rotation.enabled)) {\n                    setAppliedRotationSupportDeckIndex(context, 0)"))
        }

        @Test
        fun `the deck-selection gate runs in the support deck handler via the pure selector`() {
            assertTrue(deckHandler().contains("SupportDeckSelector.run("), "the handler drives the bounded selector")
        }

        @Test
        fun `the deck gate precedes Auto-Fill so a required deck is never auto-filled over`() {
            val handler = deckHandler()
            val gate = handler.indexOf("SupportDeckSelector.run(")
            val autoFill = handler.indexOf("ButtonAutoFill")
            assertTrue(gate in 0 until autoFill, "the explicit-deck selection precedes the Auto-Fill click path")
        }

        @Test
        fun `Auto-Fill is suppressed when an explicit deck is required`() {
            val handler = deckHandler()
            // The Auto-Fill click is guarded so it cannot fire while a required deck owns the slots.
            assertTrue(handler.contains("requiredDeck == null") || handler.contains("requestedSupportDeckIndex == null"), "the Auto-Fill path is gated on no explicit deck being required")
            assertTrue(handler.contains("[SUPPORT_DECK] Auto-Fill suppressed"), "the suppression is logged, never silent")
        }

        @Test
        fun `the handler re-verifies the deck after the borrow before Start Career`() {
            val handler = deckHandler()
            val postRead = handler.indexOf("supportDeckPostBorrowVerified")
            assertTrue(postRead >= 0 && handler.contains("readDeckNumber("), "a post-borrow deck read gates the Start Career click")
        }

        @Test
        fun `both Start-Career gates fail closed without full verification`() {
            // Support deck handler: the click is gated on both verifications.
            assertTrue(deckHandler().contains("supportDeckPreBorrowVerified") && deckHandler().contains("supportDeckPostBorrowVerified"))
            // Pre-Run Confirmation: a defense-in-depth gate before the final Start Career tap.
            val conf = nav.indexOf("private fun handlePreRunConfirmation(")
            assertTrue(conf >= 0)
            val gate = nav.indexOf("supportDeckPostBorrowVerified", conf)
            val click = nav.indexOf("Clicking 'Start Career!'", conf)
            assertTrue(gate in conf until click, "the explicit-deck check precedes the final Start Career tap")
        }

        @Test
        fun `borrow picker round-trips reset post-borrow deck verification so Start Career cannot trust a stale deck read`() {
            val replaceBody = nav.substringAfter("private fun performBorrowReplacement(").substringBefore("\n    /**")
            val replaceReset = replaceBody.indexOf("supportDeckPostBorrowVerified = false")
            val replaceOpen = replaceBody.indexOf("borrow_slot_reopen")
            assertTrue(
                replaceReset in 0 until replaceOpen,
                "performBorrowReplacement must reset supportDeckPostBorrowVerified before reopening the Borrow Card picker",
            )
            val fillBody = nav.substringAfter("private fun fillEmptyFriendSlot(").substringBefore("private fun performBorrowReplacement(")
            val fillReset = fillBody.indexOf("supportDeckPostBorrowVerified = false")
            val fillOpen = fillBody.indexOf("IconFriendSlotEmpty.click(")
            assertTrue(
                fillReset in 0 until fillOpen,
                "fillEmptyFriendSlot must reset supportDeckPostBorrowVerified before opening the Borrow Card picker",
            )
        }

        @Test
        fun `the deck gate does not depend on reuseLastLaunchSetup to run`() {
            // The gate keys on the required deck, not the reuse flag, so reuse cannot bypass it.
            val handler = deckHandler()
            val gate = handler.indexOf("SupportDeckSelector.run(")
            assertTrue(gate >= 0)
            val guard = handler.lastIndexOf("if (", gate)
            val guardLine = handler.substring(guard, gate)
            assertFalse(guardLine.contains("reuseLastLaunchSetup"), "the selector's guard is the required deck, not the reuse flag")
        }
    }

    @Nested
    @DisplayName("deck-number OCR geometry (source guard)")
    inner class DeckNumberGeometry {
        private val nav by lazy { sourceFile("CareerLaunchNavigator.kt").readText().replace("\r\n", "\n") }

        private fun fractionOf(name: String): Float =
            Regex("private val $name = ([0-9.]+)f").find(nav)?.groupValues?.get(1)?.toFloat()
                ?: error("missing constant $name")

        @Test
        fun `the corrected rowY fraction replaced the too-low 0_20 estimate`() {
            // 0.20 put the box top at y=384, ~40px below the label; 0.177 lifts it to y~339 so the
            // full "Deck N" text is captured (2026-08-13 real-screen calibration).
            assertEquals(0.177f, fractionOf("deckNumberRowYFraction"), 0.0001f)
        }

        @Test
        fun `the OCR box contains the measured Deck N label on a 1080x1920 capture`() {
            // Measured on the real Support Formation screen: "Deck N" label at x[85..300], y[345..400].
            val w = 1080
            val h = 1920
            val boxW = (w * fractionOf("deckNumberBoxW")).toInt()
            val boxH = (h * fractionOf("deckNumberBoxH")).toInt()
            val x0 = (w * fractionOf("deckNumberColFraction")).toInt() - boxW / 2
            val x1 = x0 + boxW
            val y0 = (h * fractionOf("deckNumberRowYFraction")).toInt()
            val y1 = y0 + boxH
            // The corrected box fully contains the label height (the fixed dimension) and its right
            // edge, with its left edge at the measured (approximate) label left.
            assertTrue(y0 <= 345, "box top $y0 must sit at or above the label top (345)")
            assertTrue(y1 >= 400, "box bottom $y1 must sit at or below the label bottom (400)")
            assertTrue(x1 >= 300, "box right $x1 must cover the label right (300)")
            assertTrue(x0 <= 88, "box left $x0 must be at the label left (~85)")
        }
    }

    private fun sourceFile(relative: String): File = File(kotlinRoot(), relative).also { require(it.isFile) { "missing ${it.path}" } }

    private fun kotlinRoot(): File {
        var dir: File? = File(System.getProperty("user.dir") ?: ".")
        repeat(5) {
            val a = File(dir, "src/main/java/com/steve1316/uma_android_automation")
            if (a.isDirectory) return a
            val b = File(dir, "android/app/src/main/java/com/steve1316/uma_android_automation")
            if (b.isDirectory) return b
            dir = dir?.parentFile
        }
        throw IllegalStateException("could not locate the Kotlin source root from ${System.getProperty("user.dir")}")
    }
}
