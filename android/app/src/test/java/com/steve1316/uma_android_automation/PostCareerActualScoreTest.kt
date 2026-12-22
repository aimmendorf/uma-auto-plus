package com.steve1316.uma_android_automation

import com.steve1316.uma_android_automation.bot.RosterEntryDiagnostics
import com.steve1316.uma_android_automation.bot.RosterEntryObservation
import com.steve1316.uma_android_automation.utils.DETAIL_TITLE_H
import com.steve1316.uma_android_automation.utils.DETAIL_TITLE_W
import com.steve1316.uma_android_automation.utils.DETAIL_TITLE_X
import com.steve1316.uma_android_automation.utils.DETAIL_TITLE_Y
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
        val sites = Regex("""attachCareerEndSparks\((ledger, [^\n]+)\)\n\s*attachCareerEndActualScore\(\1\)""").findAll(start).toList()
        assertEquals(5, sites.size)
        assertEquals("ledger, owner, seqAfterInitialDuplicate", sites.first().groupValues[1])
        assertTrue(start.substringAfter("if (!admitted)").substringBefore("val ledger = SessionLedger(")
            .contains("lastCareerEndActualScore = null"))
    }

    private fun header(score: Int? = 12_345, rank: String? = "S", rejected: String? = null) =
        RosterEntryObservation(
            character = null, outfit = null, rank = rank, rating = score,
            stats = emptyList(), statGrades = emptyList(), aptitudes = emptyList(), favoriteState = "unknown",
            diagnostics = RosterEntryDiagnostics(rankRejectReason = rejected),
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
    fun `SS and higher observed scores prioritize scoreToRankLabel across all visual mismatches`() {
        val cases = listOf(
            17_500 to "SS",
            18_828 to "SS",
            19_400 to "SS+",
            20_500 to "UG2",
            25_500 to "UF3",
            30_007 to "UE2",
        )
        val visualReasons = listOf(null, "visual_rating_mismatch", "visual_family_mismatch", "visual_family_unresolved")
        for ((score, expectedRank) in cases) {
            for (reason in visualReasons) {
                for (visualRank in listOf(null, "S+")) {
                    val obs = header(score = score, rank = visualRank, rejected = reason)
                    val result = capturePostCareerActualScore(true, 9, null, { true }) { obs }!!
                    assertEquals(
                        CareerEndActualScore(9, score, expectedRank),
                        result,
                        "score=$score visualRank=$visualRank reason=$reason",
                    )
                }
            }
        }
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
            rawRatingOcr = " 18,828\nnoise ",
            visualRank = "S+",
            rankRejectReason = "visual_rating_mismatch",
        )
        val missing = CareerEndActualScore(7, null, null)
        val line = careerActualLogLine(missing, diag)
        assertFalse(line.contains('\n'))
        assertTrue(line.contains("[CAREER_ACTUAL] seq=7 actualScore=null actualRank=null"))
        assertTrue(line.contains("rawRatingOcr=\"18,828 noise\""))
        assertTrue(line.contains("visualRank=S+"))
        assertTrue(line.contains("rankRejectReason=visual_rating_mismatch"))

        val completeLine = careerActualLogLine(CareerEndActualScore(7, 18_828, "SS"), diag)
        assertEquals("[CAREER_ACTUAL] seq=7 actualScore=18828 actualRank=SS", completeLine)

        val row = careerActualJson(missing, 123L, "tx", "runner", "scenario")
        assertFalse(row.has("rawRatingOcr"))
        assertFalse(row.has("visualRank"))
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
    fun `cancellation propagates rather than becoming a missing score`() {
        val stop = InterruptedException("stop")
        assertSame(stop, assertThrows(InterruptedException::class.java) {
            capturePostCareerActualScore(true, 5, null, { true }) { throw stop }
        })
    }
}
