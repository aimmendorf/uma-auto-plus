package com.steve1316.uma_android_automation

import com.steve1316.uma_android_automation.bot.RosterEntryDiagnostics
import com.steve1316.uma_android_automation.bot.RosterEntryObservation
import com.steve1316.uma_android_automation.utils.DETAIL_TITLE_H
import com.steve1316.uma_android_automation.utils.DETAIL_TITLE_W
import com.steve1316.uma_android_automation.utils.DETAIL_TITLE_X
import com.steve1316.uma_android_automation.utils.DETAIL_TITLE_Y
import com.steve1316.uma_android_automation.utils.FixturePng
import com.steve1316.uma_android_automation.utils.SparkPixelSampler
import com.steve1316.uma_android_automation.utils.classifyRankMedalDetailed
import com.steve1316.uma_android_automation.utils.resolveVeteranRank
import org.json.JSONObject
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.File

class PostCareerActualScoreTest {
    private fun source(file: String): String {
        val path = "android/app/src/main/java/com/steve1316/uma_android_automation/$file.kt"
        return generateSequence(File(System.getProperty("user.dir") ?: ".").absoluteFile) { it.parentFile }
            .map { File(it, path) }.first { it.isFile }.readText().replace("\r\n", "\n")
    }

    @Test
    fun `the existing Details frame is read before every card dismissal`() {
        val body = source("CareerLaunchNavigator").substringAfter("private fun handlePostRunResults()")
            .substringBefore("private fun handleCareerCompleteDialog()")
        val title = body.indexOf("isUmamusumeDetailsScreen(bitmap)")
        val capture = body.indexOf("capturePostCareerActualScore(")
        val read = body.indexOf("readFinishedObservation(bitmap, includeCareerInfo = false)")
        val stash = body.indexOf("StartModule.lastCareerEndActualScore =")
        val append = body.indexOf("OutcomeCorpus.append(")
        assertTrue(title >= 0 && title < capture && capture < read && read < stash && stash < append)
        for (dismiss in listOf("ButtonClose.check(", "ButtonCloseDialog.check(", "ButtonCloseWide.click(", "\"umamusume_details_close\"")) {
            assertTrue(body.indexOf(dismiss) > append, "capture before $dismiss")
        }
        val observation = body.substring(title, append)
        assertFalse(Regex("""\b(tap|click|swipe|getSourceBitmap|waitSafe|sleep)\(""").containsMatchIn(observation))
        assertEquals(1, Regex("readFinishedObservation\\(").findAll(body).count())
    }

    @Test
    fun `each sparks handoff also attaches actuals to exactly the same run and sequence`() {
        val start = source("StartModule")
        val sites =
            Regex("""attachCareerEndSparks\((ledger, [^\n)]+)\)(?:\s*\})?\n\s*(?:dupSparksOwnerRun\?\.let \{ owner -> )?attachCareerEndActualScore\(\1\)""")
                .findAll(start)
                .toList()
        assertEquals(5, sites.size)
        assertEquals("ledger, owner, seqAfterInitialDuplicate", sites.first().groupValues[1])
        assertTrue(start.substringAfter("if (!sessionActive.compareAndSet(false, true))").substringBefore("val ledger = SessionLedger(")
            .contains("lastCareerEndActualScore = null"))
    }

    private fun header(
        score: Int? = 12_345,
        rank: String? = "S",
        rejected: String? = null,
        visualRank: String? = null,
        rankFamily: String? = null,
    ) =
        RosterEntryObservation(
            character = null, outfit = null, rank = rank, rating = score,
            stats = emptyList(), statGrades = emptyList(), aptitudes = emptyList(), favoriteState = "unknown",
            diagnostics = RosterEntryDiagnostics(
                rankFamily = rankFamily,
                visualRank = visualRank,
                rankRejectReason = rejected,
            ),
        )

    @Test
    fun `post-run only, once per sequence across ticks, skip and resume`() {
        val events = mutableListOf<String>()
        var stash: CareerEndActualScore? = null
        fun tick(seq: Long, finished: Boolean = true, details: Boolean = true) {
            capturePostCareerActualScore(finished, seq, stash, { events.add("check"); details }) {
                events.add("read")
                header()
            }?.let { stash = it; events.add("stash") }
            events.add("advance")
        }
        tick(0)
        tick(1, finished = false)
        tick(1, details = false)
        assertEquals(listOf("advance", "advance", "check", "advance"), events)
        assertNull(stash)
        events.clear()
        tick(1)
        tick(1)
        tick(1, finished = false)
        assertEquals(listOf("check", "read", "stash", "advance", "advance", "advance"), events)
        assertNull(actualScoreForRun(null, stash))
        assertEquals(CareerEndActualScore(1, 12_345, "S"), stash)
        tick(2)
        assertEquals(CareerEndActualScore(2, 12_345, "S"), stash)
        stash = null
        tick(2)
        assertEquals(3, events.count { it == "read" })
    }

    @Test
    fun `disputed and incomplete headers produce an explicit null pair, not an estimate`() {
        for (obs in listOf(header(null), header(0), header(-1), header(rank = null), header(rank = "  "), header(rejected = "disputed"), header(score = 18_828, rank = null, rejected = "disputed"))) {
            val result = capturePostCareerActualScore(true, 7, null, { true }) { obs }!!
            assertEquals(CareerEndActualScore(7, null, null), result)
            val row = careerActualJson(result, 123L, null, null, null)
            for (key in listOf("actualScore", "actualRank", "launchTransactionId", "trainee", "scenario")) {
                assertTrue(row.has(key) && row.isNull(key), key)
            }
            assertFalse(row.has("estScore"))
        }
    }

    @Test
    fun `SS and higher observed scores map via scoreToRankLabel when medal is unresolved or provisional`() {
        val cases = listOf(
            // Real SS/SS+ medals are gold (measured 38.4 deg -> rankFamily = "S", visualRank = null, visual_family_unresolved).
            Triple(17_500, "SS", "S" to "visual_family_unresolved"),
            Triple(18_720, "SS", "S" to "visual_family_unresolved"),
            Triple(19_400, "SS+", "S" to "visual_family_unresolved"),
            Triple(19_599, "SS+", "S" to "visual_family_unresolved"),
            // Real UG/UF/UE medals are iridescent blue-violet (measured 257.6..261.7 deg -> rankFamily = "F", visual_family_unresolved).
            Triple(19_600, "UG", "F" to "visual_family_unresolved"),
            Triple(21_635, "UG5", "F" to "visual_family_unresolved"),
            Triple(25_376, "UF3", "F" to "visual_family_unresolved"),
            Triple(29_356, "UE", "F" to "visual_family_unresolved"),
            // Uncalibrated/provisional non-A/S families above 19,599 also resolve cleanly.
            Triple(21_635, "UG5", null to "visual_family_unresolved"),
            Triple(25_376, "UF3", "E" to null),
            Triple(25_376, "UF3", "B" to null),
            Triple(29_356, "UE", null to "visual_family_unresolved"),
        )
        for ((score, expectedRank, familyAndReject) in cases) {
            val (rankFamily, rejectReason) = familyAndReject
            val obs = header(
                score = score,
                rank = null,
                rejected = rejectReason,
                visualRank = null,
                rankFamily = rankFamily,
            )
            val result = capturePostCareerActualScore(true, 9, null, { true }) { obs }!!
            assertEquals(
                CareerEndActualScore(9, score, expectedRank),
                result,
                "score=$score rankFamily=$rankFamily rejectReason=$rejectReason",
            )
        }
    }

    @Test
    fun `above 17499 fails closed when a calibrated medal contradicts the score`() {
        // Reproducer: OCR prepends a digit (12,345 -> 112,345) on a real A+ card.
        val aPlusContradiction = capturePostCareerActualScore(true, 9, null, { true }) {
            header(
                score = 112_345,
                rank = null,
                rejected = "visual_rating_mismatch",
                visualRank = "A+",
                rankFamily = "A",
            )
        }!!
        assertEquals(CareerEndActualScore(9, null, null), aPlusContradiction)

        // Any calibrated lower-tier visual match (A, A+, S, S+) fails closed on rating or family mismatch.
        for (score in listOf(17_500, 18_828, 112_345)) {
            for (reason in listOf("visual_rating_mismatch", "visual_family_mismatch")) {
                for (visualRank in listOf("A", "A+", "S", "S+")) {
                    val obs = header(
                        score = score,
                        rank = null,
                        rejected = reason,
                        visualRank = visualRank,
                        rankFamily = visualRank.first().toString(),
                    )
                    assertEquals(
                        CareerEndActualScore(9, null, null),
                        capturePostCareerActualScore(true, 9, null, { true }) { obs },
                        "score=$score reason=$reason visualRank=$visualRank",
                    )
                }
            }
        }

        // Any populated header.rank or diagnostics.visualRank, calibrated lower-tier medal colour family (A/S)
        // even without visualRank, or non-visual reject still fails closed above 17,499.
        val contradictions = listOf(
            header(score = 112_345, rank = "A+", rejected = null, visualRank = "A+", rankFamily = "A"),
            header(score = 18_828, rank = null, rejected = null, visualRank = "S+", rankFamily = "S"),
            header(score = 18_828, rank = null, rejected = "visual_family_unresolved", visualRank = "S+", rankFamily = "S"),
            header(score = 18_828, rank = "S+", rejected = "visual_family_unresolved", visualRank = null, rankFamily = "S"),
            header(score = 18_828, rank = null, rejected = "visual_rating_mismatch", visualRank = null, rankFamily = "S"),
            header(score = 18_828, rank = null, rejected = "visual_family_mismatch", visualRank = null, rankFamily = "A"),
            // Orange A medal never contradicts SS+ or higher; gold S medal contradicts UG+ (>= 19,600).
            header(score = 112_345, rank = null, rejected = "visual_family_unresolved", visualRank = null, rankFamily = "A"),
            header(score = 18_720, rank = null, rejected = "visual_family_unresolved", visualRank = null, rankFamily = "A"),
            header(score = 19_600, rank = null, rejected = "visual_family_unresolved", visualRank = null, rankFamily = "S"),
            header(score = 20_500, rank = null, rejected = null, visualRank = null, rankFamily = "A"),
            header(score = 21_635, rank = null, rejected = "visual_family_unresolved", visualRank = null, rankFamily = "S"),
            header(score = 25_376, rank = null, rejected = "visual_family_unresolved", visualRank = null, rankFamily = "S"),
        )
        for (obs in contradictions) {
            assertEquals(
                CareerEndActualScore(9, null, null),
                capturePostCareerActualScore(true, 9, null, { true }) { obs },
                "obs=$obs",
            )
        }
    }

    @Test
    fun `six-digit scores are treated as unreadable even with unresolved high-tier medal`() {
        for (score in listOf(100_000, 112_345, 118_828, 999_999)) {
            for (familyAndReject in listOf("D" to "visual_family_unresolved", "B" to null, null to "visual_family_unresolved", "A" to "visual_family_unresolved")) {
                val (family, reject) = familyAndReject
                val obs = header(
                    score = score,
                    rank = null,
                    rejected = reject,
                    visualRank = null,
                    rankFamily = family,
                )
                assertEquals(
                    CareerEndActualScore(10, null, null),
                    capturePostCareerActualScore(true, 10, null, { true }) { obs },
                    "score=$score family=$family reject=$reject",
                )
            }
        }
        // Highest valid 5-digit score still resolves when medal is uncalibrated.
        val maxFiveDigit = capturePostCareerActualScore(true, 10, null, { true }) {
            header(score = 99_999, rank = null, rejected = "visual_family_unresolved", visualRank = null, rankFamily = null)
        }!!
        assertEquals(99_999, maxFiveDigit.actualScore)
        assertFalse(maxFiveDigit.actualRank.isNullOrBlank())
    }

    @Test
    fun `resolveVeteranRank outputs flow end-to-end into capturePostCareerActualScore`() {
        fun fromMedal(visualRank: String?, visualFamily: Char?, rating: Int): CareerEndActualScore {
            val resolution = resolveVeteranRank(visualRank, visualFamily, rating)
            val obs = header(
                score = rating,
                rank = resolution.rank,
                rejected = resolution.rejectReason,
                visualRank = visualRank,
                rankFamily = visualFamily?.toString(),
            )
            return capturePostCareerActualScore(true, 12, null, { true }) { obs }!!
        }

        assertEquals(CareerEndActualScore(12, null, null), fromMedal("A+", 'A', 112_345))
        assertEquals(CareerEndActualScore(12, null, null), fromMedal("S+", 'S', 116_500))
        assertEquals(CareerEndActualScore(12, null, null), fromMedal("S+", 'S', 18_720))
        assertEquals(CareerEndActualScore(12, null, null), fromMedal("A+", 'S', 18_720))
        assertEquals(CareerEndActualScore(12, null, null), fromMedal(null, 'A', 112_345))
        assertEquals(CareerEndActualScore(12, null, null), fromMedal(null, 'A', 18_720))
        assertEquals(CareerEndActualScore(12, null, null), fromMedal(null, 'S', 19_600))
        assertEquals(CareerEndActualScore(12, null, null), fromMedal(null, 'S', 21_635))
        assertEquals(CareerEndActualScore(12, null, null), fromMedal(null, 'F', 118_828))
        assertEquals(CareerEndActualScore(12, 18_720, "SS"), fromMedal(null, 'S', 18_720))
        assertEquals(CareerEndActualScore(12, 19_400, "SS+"), fromMedal(null, 'S', 19_400))
        assertEquals(CareerEndActualScore(12, 21_635, "UG5"), fromMedal(null, 'F', 21_635))
        assertEquals(CareerEndActualScore(12, 25_376, "UF3"), fromMedal(null, 'F', 25_376))
        assertEquals(CareerEndActualScore(12, 29_356, "UE"), fromMedal(null, 'F', 29_356))
        assertEquals(CareerEndActualScore(12, 25_376, "UF3"), fromMedal(null, null, 25_376))
        assertEquals(CareerEndActualScore(12, 12_345, "A+"), fromMedal("A+", 'A', 12_345))
    }

    @Test
    fun `17499 boundary stays strict on visual mismatches and missing rank`() {
        val valid = capturePostCareerActualScore(true, 9, null, { true }) {
            header(score = 17_499, rank = "S+", rejected = null)
        }!!
        assertEquals(CareerEndActualScore(9, 17_499, "S+"), valid)

        val strictRejects = listOf(
            header(score = 17_499, rank = null, rejected = null),
            header(score = 17_499, rank = null, rejected = "visual_rating_mismatch"),
            header(score = 17_499, rank = null, rejected = "visual_family_mismatch"),
            header(score = 17_499, rank = null, rejected = "visual_family_unresolved"),
            header(score = 17_499, rank = "S+", rejected = "visual_rating_mismatch"),
            header(score = 17_499, rank = "S+", rejected = "visual_family_mismatch"),
            header(score = 17_499, rank = "S+", rejected = "visual_family_unresolved"),
        )
        for (obs in strictRejects) {
            val result = capturePostCareerActualScore(true, 9, null, { true }) { obs }!!
            assertEquals(CareerEndActualScore(9, null, null), result, "obs=$obs")
        }
    }

    @Test
    fun `null or non-positive rating stays null even with visual reject reasons`() {
        for (score in listOf(null, 0, -1, -18_828)) {
            for (reason in listOf(null, "visual_rating_mismatch", "visual_family_mismatch", "visual_family_unresolved")) {
                val obs = header(score = score, rank = "SS", rejected = reason)
                val result = capturePostCareerActualScore(true, 11, null, { true }) { obs }!!
                assertEquals(CareerEndActualScore(11, null, null), result, "score=$score reason=$reason")
            }
        }
    }

    @Test
    fun `details title band scales from 1080x1920 and falls back in order`() {
        assertEquals(
            OcrRegionPx(DETAIL_TITLE_X, DETAIL_TITLE_Y, DETAIL_TITLE_W, DETAIL_TITLE_H),
            scaleDetailsTitleBand(1080, 1920),
        )
        assertEquals(OcrRegionPx(0, 80, 1440, 106), scaleDetailsTitleBand(1440, 2560))
        assertEquals(OcrRegionPx(0, 40, 720, 53), scaleDetailsTitleBand(720, 1280))

        val calls = mutableListOf<String>()
        assertTrue(
            isUmamusumeDetailsTitle(
                readFast = { calls.add("fast"); "Umamusume Details" },
                readThresholdGrayscaleBand = { calls.add("thresh"); "" },
                readMlKitBand = { calls.add("mlkit"); "" },
            ),
        )
        assertEquals(listOf("fast"), calls)

        calls.clear()
        assertTrue(
            isUmamusumeDetailsTitle(
                readFast = { calls.add("fast"); "" },
                readThresholdGrayscaleBand = { calls.add("thresh"); "DETAILS" },
                readMlKitBand = { calls.add("mlkit"); "" },
            ),
        )
        assertEquals(listOf("fast", "thresh"), calls)

        calls.clear()
        assertTrue(
            isUmamusumeDetailsTitle(
                readFast = { calls.add("fast"); error("ocr fail") },
                readThresholdGrayscaleBand = { calls.add("thresh"); "no match" },
                readMlKitBand = { calls.add("mlkit"); "Umamusume Details" },
            ),
        )
        assertEquals(listOf("fast", "thresh", "mlkit"), calls)

        calls.clear()
        assertFalse(
            isUmamusumeDetailsTitle(
                readFast = { calls.add("fast"); "" },
                readThresholdGrayscaleBand = { calls.add("thresh"); "" },
                readMlKitBand = { calls.add("mlkit"); "Rewards Collected" },
            ),
        )
        assertEquals(listOf("fast", "thresh", "mlkit"), calls)

        val stop = InterruptedException("stop")
        calls.clear()
        assertSame(
            stop,
            assertThrows(InterruptedException::class.java) {
                isUmamusumeDetailsTitle(
                    readFast = { calls.add("fast"); throw stop },
                    readThresholdGrayscaleBand = { calls.add("thresh"); "DETAIL" },
                    readMlKitBand = { calls.add("mlkit"); "DETAIL" },
                )
            },
        )
        assertEquals(listOf("fast"), calls)
    }

    @Test
    fun `null actual score or rank logs compact diagnostics without changing JSONL schema`() {
        val diag = RosterEntryDiagnostics(
            rawRatingOcr = " 112,345\nnoise ",
            rankFamily = "A",
            visualRank = "A+",
            rankRejectReason = "visual_rating_mismatch",
        )
        val missing = CareerEndActualScore(7, null, null)
        val line = careerActualLogLine(missing, diag)
        assertFalse(line.contains('\n'))
        assertTrue(line.contains("[CAREER_ACTUAL] seq=7 actualScore=null actualRank=null"))
        assertTrue(line.contains("rawRatingOcr=\"112,345 noise\""))
        assertTrue(line.contains("visualRank=A+"))
        assertTrue(line.contains("rankFamily=A"))
        assertTrue(line.contains("rankRejectReason=visual_rating_mismatch"))

        val completeLine = careerActualLogLine(CareerEndActualScore(7, 18_828, "SS"), diag)
        assertEquals("[CAREER_ACTUAL] seq=7 actualScore=18828 actualRank=SS", completeLine)

        val row = careerActualJson(missing, 123L, "tx", "runner", "scenario")
        assertFalse(row.has("rawRatingOcr"))
        assertFalse(row.has("visualRank"))
        assertFalse(row.has("rankFamily"))
        assertFalse(row.has("rankRejectReason"))
    }

    @Test
    fun `one auxiliary row identifies the finished career and its observation`() {
        val result = capturePostCareerActualScore(true, 7, null, { true }) { header() }!!
        val row = JSONObject(careerActualJson(result, 123L, "tx", "runner", "scenario").toString())
        assertEquals("career_actual", row.getString("type"))
        assertEquals(123L, row.getLong("ts"))
        assertEquals(7L, row.getLong("seq"))
        assertEquals("tx", row.getString("launchTransactionId"))
        assertEquals("runner", row.getString("trainee"))
        assertEquals("scenario", row.getString("scenario"))
        assertEquals(12_345, row.getInt("actualScore"))
        assertEquals("S", row.getString("actualRank"))
    }

    @Test
    fun `reader failure still advances and is not retried on the next tick`() {
        var stash: CareerEndActualScore? = null
        val events = mutableListOf<String>()
        repeat(2) {
            capturePostCareerActualScore(true, 5, stash, { true }) {
                events.add("read")
                error("unreadable frame")
            }?.let { stash = it }
            events.add("close")
        }
        assertEquals(CareerEndActualScore(5, null, null), stash)
        assertEquals(listOf("read", "close", "close"), events)
    }

    @Test
    fun `real SS through UE Details fixtures resolve end-to-end through classifyRankMedalDetailed and fail closed on mismatches`() {
        fun readFixture(fixtureName: String, rating: Int): Pair<com.steve1316.uma_android_automation.utils.RankMedalRead, CareerEndActualScore> {
            val stream = requireNotNull(javaClass.getResourceAsStream("/fixtures/veteranroster/$fixtureName")) {
                "missing fixture $fixtureName"
            }
            val png = stream.use { FixturePng.read(it) }
            val medal = classifyRankMedalDetailed(SparkPixelSampler { x, y -> png.getRGB(x, y) })
            val resolution = resolveVeteranRank(medal.tier, medal.family, rating)
            val obs = header(
                score = rating,
                rank = resolution.rank,
                rejected = resolution.rejectReason,
                visualRank = medal.tier,
                rankFamily = medal.family?.toString(),
            )
            val actual = capturePostCareerActualScore(true, 15, null, { true }) { obs }!!
            return medal to actual
        }

        val accepted = listOf(
            Triple("veteran_ss_details_top.png", 18_720, Pair('S', "SS")),
            Triple("veteran_ssplus_details_top.png", 19_299, Pair('S', "SS+")),
            Triple("veteran_ug5_details_top.png", 21_635, Pair('F', "UG5")),
            Triple("veteran_uf3_details_top.png", 25_376, Pair('F', "UF3")),
            Triple("veteran_ue_details_top.png", 29_356, Pair('F', "UE")),
        )
        for ((fixture, rating, expected) in accepted) {
            val (expectedFamily, expectedRank) = expected
            val (medal, actual) = readFixture(fixture, rating)
            assertNull(medal.tier, "$fixture should stay visually uncalibrated")
            assertEquals(expectedFamily, medal.family, "$fixture colour family")
            assertEquals(CareerEndActualScore(15, rating, expectedRank), actual, "$fixture actual score")
        }

        // Real gold SS/SS+ pixels still reject bogus UG+ ratings (>= 19,600), and real calibrated A+/S+ pixels reject SS/UG+ ratings.
        assertEquals(CareerEndActualScore(15, null, null), readFixture("veteran_ss_details_top.png", 21_635).second)
        assertEquals(CareerEndActualScore(15, null, null), readFixture("veteran_ssplus_details_top.png", 19_600).second)
        assertEquals(CareerEndActualScore(15, null, null), readFixture("veteran_aplus_a_details_top.png", 18_720).second)
        assertEquals(CareerEndActualScore(15, null, null), readFixture("veteran_splus_a_details_top.png", 18_720).second)
        assertEquals(CareerEndActualScore(15, null, null), readFixture("veteran_splus_a_details_top.png", 21_635).second)
    }

    @Test
    fun `cancellation propagates rather than becoming a missing score`() {
        val stop = InterruptedException("stop")
        assertSame(stop, assertThrows(InterruptedException::class.java) {
            capturePostCareerActualScore(true, 5, null, { true }) { throw stop }
        })
    }
}
