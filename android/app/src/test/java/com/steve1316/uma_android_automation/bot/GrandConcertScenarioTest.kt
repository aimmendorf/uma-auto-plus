package com.steve1316.uma_android_automation.bot

import com.steve1316.uma_android_automation.types.StatName
import com.steve1316.uma_android_automation.utils.QuickModeOption
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import java.io.File

/** Matches the start of the next class-level method at the standard four-space indent, used by
 * `functionBody` to bound a source slice to one method's extent instead of a fixed length. */
private val NEXT_METHOD = Regex("""\n {4}(private |internal |protected |public )?fun \w""")

/**
 * The Grand Concert scenario model: key normalization, caps, the manual-handoff contract, the
 * Quick Mode planner, and the read-only decision engine.
 */
@DisplayName("Grand Concert scenario model")
class GrandConcertScenarioTest {
    @Nested
    @DisplayName("scenario key and aliases")
    inner class Key {
        @Test
        fun `every accepted spelling normalizes to the one canonical key`() {
            val spellings =
                listOf(
                    "Grand Concert",
                    "Grand Live",
                    "Our Grand Concert",
                    "Brighter Together Our Grand Concert",
                    "Brighter Together! Our Grand Concert",
                    "Brighter Together: Our Grand Concert",
                    "  brighter together our grand concert  ",
                    "BRIGHTER TOGETHER OUR GRAND CONCERT",
                    "grand live",
                )
            for (s in spellings) {
                assertEquals(GrandConcertScenario.KEY, GrandConcertScenario.normalizeScenarioKey(s), s)
                assertTrue(GrandConcertScenario.matches(s), s)
            }
        }

        @Test
        fun `other scenarios pass through untouched`() {
            for (s in listOf("URA Finale", "Unity Cup", "Trackblazer", "Daily Races", "Team Trials")) {
                assertEquals(s, GrandConcertScenario.normalizeScenarioKey(s))
                assertFalse(GrandConcertScenario.matches(s))
            }
        }

        @Test
        fun `blank and null stay distinguishable from a real scenario`() {
            assertEquals("", GrandConcertScenario.normalizeScenarioKey(null))
            assertEquals("", GrandConcertScenario.normalizeScenarioKey("   "))
            assertFalse(GrandConcertScenario.matches(null))
            assertFalse(GrandConcertScenario.matches(""))
        }

        @Test
        fun `the canonical key is itself an accepted alias, so normalizing is idempotent`() {
            assertEquals(
                GrandConcertScenario.KEY,
                GrandConcertScenario.normalizeScenarioKey(GrandConcertScenario.normalizeScenarioKey("Grand Live")),
            )
        }

        @Test
        fun `an unrelated scenario that merely contains a word is not matched`() {
            assertFalse(GrandConcertScenario.matches("Grand Masters"))
            assertFalse(GrandConcertScenario.matches("Concert Hall"))
        }
    }

    @Nested
    @DisplayName("stat caps")
    inner class Caps {
        @Test
        fun `base caps match the Global denominators observed on 2026-07-23`() {
            assertEquals(1600, GrandConcertScenario.baseStatCap(StatName.SPEED))
            assertEquals(1300, GrandConcertScenario.baseStatCap(StatName.STAMINA))
            assertEquals(1300, GrandConcertScenario.baseStatCap(StatName.POWER))
            assertEquals(1500, GrandConcertScenario.baseStatCap(StatName.GUTS))
            assertEquals(1300, GrandConcertScenario.baseStatCap(StatName.WIT))
        }

        @Test
        fun `the shared scenario cap seam returns the same caps under every alias`() {
            for (alias in listOf("Grand Concert", "Grand Live", "Brighter Together Our Grand Concert")) {
                assertEquals(1600, Training.getScenarioStatCap(alias, StatName.SPEED), alias)
                assertEquals(1500, Training.getScenarioStatCap(alias, StatName.GUTS), alias)
                assertEquals(1300, Training.getScenarioStatCap(alias, StatName.WIT), alias)
            }
        }

        @Test
        fun `caps for the other scenarios are unchanged`() {
            assertEquals(1400, Training.getScenarioStatCap("URA Finale", StatName.SPEED))
            assertEquals(1800, Training.getScenarioStatCap("Unity Cup", StatName.WIT))
            assertEquals(1300, Training.getScenarioStatCap("Unity Cup", StatName.SPEED))
            assertEquals(1900, Training.getScenarioStatCap("Trackblazer", StatName.STAMINA))
            assertEquals(1500, Training.getScenarioStatCap("Trackblazer", StatName.WIT))
            assertEquals(1200, Training.getScenarioStatCap("Trackblazer", StatName.SPEED))
        }

        @Test
        fun `an inherited cap above the base is not clamped by the base cap`() {
            // A linked career was observed at 1641 Speed. The cap seam returns the BASE, and the
            // stat reader rejects only values above the cap it is given, so the base must not sit
            // below what a real career can legitimately show... which is exactly why the reader
            // takes maxOf(scenarioCap, manualCap) and why this test documents the interaction.
            val base = Training.getScenarioStatCap(GrandConcertScenario.KEY, StatName.SPEED)
            assertTrue(base >= 1600, "base Speed cap must not sit below the observed 1600 floor")
        }
    }

    @Nested
    @DisplayName("concert schedule from master data")
    inner class ConcertSchedule {
        @Test
        fun `the five concert turns are Global-confirmed from the master database`() {
            assertEquals(listOf(24, 36, 48, 60, 72), GrandConcertScenario.CONCERT_TURNS.value)
            assertEquals(5, GrandConcertScenario.CONCERT_TURNS.value.size)
            assertEquals(72, GrandConcertScenario.CONCERT_TURNS.value.last())
            assertEquals(Provenance.GLOBAL_CONFIRMED, GrandConcertScenario.CONCERT_TURNS.provenance)
        }

        @Test
        fun `the Grand Concert song threshold is twenty, Global-confirmed and distinct from the community 18`() {
            assertEquals(20, GrandConcertScenario.GRAND_CONCERT_SONG_THRESHOLD.value)
            assertEquals(Provenance.GLOBAL_CONFIRMED, GrandConcertScenario.GRAND_CONCERT_SONG_THRESHOLD.provenance)
            // The community "learned songs" reporting target is intentionally a different number (18),
            // because total setlist size and learned-song count may not coincide.
            assertEquals(18, GrandConcertPolicy.SPECIAL_SONG_TARGET.value)
        }
    }

    @Nested
    @DisplayName("manual handoff")
    inner class Handoff {
        @Test
        fun `a handoff never permits a game relaunch, because the game is alive`() {
            for (reason in GrandConcertHandoffReason.entries) {
                val h = GrandConcertHandoff(reason)
                assertTrue(h.gameIsAlive, reason.name)
                assertFalse(h.permitsGameRelaunch, reason.name)
                assertFalse(h.permitsGenericClick, reason.name)
                assertTrue(h.preservesCareer, reason.name)
            }
        }

        @Test
        fun `the player message names the screen, the preservation, and the resume path`() {
            val msg = GrandConcertHandoff(GrandConcertHandoffReason.CONCERT_NOT_AUTOMATED).playerMessage()
            assertTrue(msg.contains("career is preserved", ignoreCase = true), msg)
            assertTrue(msg.contains("press Start to resume", ignoreCase = true), msg)
        }

        @Test
        fun `repeated handoffs are independent and carry no accumulated state`() {
            val a = GrandConcertHandoff(GrandConcertHandoffReason.UNRECOGNIZED_SCENARIO_SCREEN, "turn 5")
            val b = GrandConcertHandoff(GrandConcertHandoffReason.CONCERT_NOT_AUTOMATED, "turn 24")
            assertTrue(a.preservesCareer && b.preservesCareer)
            assertFalse(a.permitsGameRelaunch || b.permitsGameRelaunch)
            assertTrue(b.playerMessage().contains("turn 24"))
        }
    }

    @Nested
    @DisplayName("Quick Mode planner")
    inner class QuickMode {
        @Test
        fun `with nothing configured it hands off instead of choosing for the player`() {
            for (unset in listOf(null, "", "   ", "nonsense")) {
                val action = QuickModePlanner.plan(unset, 0)
                assertTrue(action is QuickModeAction.HandOff, "input=$unset gave $action")
                assertEquals(
                    GrandConcertHandoffReason.QUICK_MODE_UNCONFIGURED,
                    (action as QuickModeAction.HandOff).handoff.reason,
                )
                assertFalse(
                    action.handoff.screenNote.orEmpty().contains("Grand Concert"),
                    "Quick Mode applies to every scenario, so handoff wording must not name Grand Concert",
                )
            }
        }

        @Test
        fun `an unreadable dialog hands off rather than guessing the current selection`() {
            val action = QuickModePlanner.plan(QuickModeOption.SHORTEN_ALL.wire, null)
            assertTrue(action is QuickModeAction.HandOff)
            assertEquals(
                GrandConcertHandoffReason.QUICK_MODE_UNREADABLE,
                (action as QuickModeAction.HandOff).handoff.reason,
            )
        }

        @Test
        fun `an already-correct selection confirms without tapping a row`() {
            assertEquals(QuickModeAction.ConfirmOnly, QuickModePlanner.plan(QuickModeOption.DONT_USE.wire, 0))
            assertEquals(QuickModeAction.ConfirmOnly, QuickModePlanner.plan(QuickModeOption.TRAINEE_ONLY.wire, 3))
        }

        @Test
        fun `a different selection targets exactly the configured row`() {
            assertEquals(QuickModeAction.Select(1), QuickModePlanner.plan(QuickModeOption.SHORTEN_ALL.wire, 0))
            assertEquals(QuickModeAction.Select(2), QuickModePlanner.plan(QuickModeOption.SCENARIO_ONLY.wire, 3))
        }

        @Test
        fun `the four options map to the four rows in dialog order`() {
            assertEquals(0, QuickModeOption.DONT_USE.rowIndex)
            assertEquals(1, QuickModeOption.SHORTEN_ALL.rowIndex)
            assertEquals(2, QuickModeOption.SCENARIO_ONLY.rowIndex)
            assertEquals(3, QuickModeOption.TRAINEE_ONLY.rowIndex)
            assertEquals(4, QuickModeOption.entries.size)
        }

        @Test
        fun `wire values round-trip and are stable`() {
            for (o in QuickModeOption.entries) {
                assertEquals(o, QuickModeOption.fromWire(o.wire))
            }
            assertNull(QuickModeOption.fromWire("shorten_everything"))
        }
    }

    @Nested
    @DisplayName("source guards")
    inner class SourceGuard {
        private fun source(relative: String): String {
            val f = File(kotlinRoot(), relative)
            require(f.isFile) { "missing ${f.path}" }
            return f.readText().replace("\r\n", "\n")
        }

        private fun kotlinRoot(): File {
            var dir: File? = File(System.getProperty("user.dir") ?: ".")
            repeat(5) {
                val a = File(dir, "src/main/java/com/steve1316/uma_android_automation")
                if (a.isDirectory) return a
                val b = File(dir, "android/app/src/main/java/com/steve1316/uma_android_automation")
                if (b.isDirectory) return b
                dir = dir?.parentFile
            }
            error("could not locate the Kotlin source root")
        }

        /** Resolves a path under the app's assets directory, so a test can assert a template the
         * code references is actually shipped rather than only declared. */
        private fun assetFile(relative: String): File {
            var dir: File? = File(System.getProperty("user.dir") ?: ".")
            repeat(5) {
                val a = File(dir, "src/main/assets")
                if (a.isDirectory) return File(a, relative)
                val b = File(dir, "android/app/src/main/assets")
                if (b.isDirectory) return File(b, relative)
                dir = dir?.parentFile
            }
            error("could not locate the assets root")
        }

        /**
         * Slices [source] from [signature] up to (but excluding) the next sibling method
         * declared at the same four-space indent, or end of file if [signature] is the last one.
         * Line endings are normalized to LF before slicing, so the same semantic window comes
         * back on a CRLF Windows checkout and an LF checkout alike. This replaced a fixed
         * 6000-character window that measured a different byte offset under each line ending and
         * would clip the target text once the function grew past it (observed on a CRLF checkout
         * with the race-day exit branch: window end ~6022, marker just past it).
         */
        private fun functionBody(source: String, signature: String): String {
            val normalized = source.replace("\r\n", "\n")
            val start = normalized.indexOf(signature)
            require(start >= 0) { "missing signature: $signature" }
            val bodyStart = start + signature.length
            val nextSibling = NEXT_METHOD.find(normalized, bodyStart)
            val end = nextSibling?.range?.first ?: normalized.length
            return normalized.substring(start, end)
        }

        @Test
        fun `the scenario dispatches to its own campaign class under the canonical key`() {
            val game = source("bot/Game.kt")
            assertTrue(game.contains("GrandConcertScenario.KEY -> GrandConcert(this)"), "dispatch entry missing")
            assertTrue(
                game.contains("GrandConcertScenario.normalizeScenarioKey(diagnosticSelection?.scenario ?: SettingsHelper.getStringSetting(\"general\", \"scenario\"))"),
                "the scenario string must be normalized before dispatch",
            )
        }

        @Test
        fun `an unknown scenario still aborts rather than defaulting to a campaign`() {
            val game = source("bot/Game.kt")
            assertTrue(game.contains("else -> stopForUnknownScenario(scenario)"), "unknown-scenario abort was removed")
        }

        /**
         * The point-income training bias only works if all three wiring points survive: the
         * per-facility panel read inside the analysis loop, the context handoff from the campaign
         * into the scoring config, and the multiplier inside the raw-score pipeline. Each is a
         * single line a refactor could drop without any compile error changing behavior for the
         * other scenarios, so they are pinned here.
         */
        @Test
        fun `the training loop reads the point panel and the scorer consumes the campaign context`() {
            val training = source("bot/Training.kt")
            assertTrue(
                training.contains("gcTrainingReader.readFacilityPanel(sourceBitmap)"),
                "the per-facility panel read left the analysis loop",
            )
            assertTrue(
                training.contains("campaign.grandConcertPointContext(gcTurnBalances)"),
                "recommendTraining no longer asks the campaign for the point context",
            )
            assertTrue(
                training.contains("totalScore *= calculateGrandConcertPointMultiplier(config, training)"),
                "the point multiplier left the raw-score pipeline",
            )
            val campaign = source("bot/campaigns/GrandConcert.kt")
            assertTrue(
                campaign.contains("override fun grandConcertPointContext"),
                "GrandConcert no longer overrides the point-context hook",
            )
            assertTrue(
                campaign.contains("rememberLessonState(it)"),
                "the settled list read no longer refreshes the point-steering lesson state",
            )
            // The next-song lookahead excludes the current song only while it is actually on offer; a
            // stale target during a gate phase (lastOfferHadSong == false) stays eligible.
            assertTrue(
                campaign.contains("lastSongTargetTitle.takeIf { lastOfferHadSong }"),
                "the next-song lookahead no longer gates the current-song exclusion on lastOfferHadSong",
            )
        }

        /**
         * The per-turn PP-income record ([GrandConcertPointIncome]) is Grand Concert only. Its emit
         * in the shared training loop is guarded on a non-null point context, and the base campaign
         * hook returns null for every other scenario, so no non-Grand-Concert career can ever produce
         * a `[GC_PP_INCOME]` line. Both halves of that guarantee are single lines a refactor could
         * drop, so they are pinned.
         */
        @Test
        fun `the point-income record is emitted only on the Grand Concert path`() {
            val training = source("bot/Training.kt")
            assertTrue(
                training.contains("GrandConcertPointIncome.format("),
                "the income record no longer formats through GrandConcertPointIncome",
            )
            assertTrue(
                training.contains("if (gcPoints != null && trainingSelected != null) {"),
                "the income emit lost its non-null Grand Concert context guard",
            )
            val campaign = source("bot/Campaign.kt")
            assertTrue(
                campaign.contains("open fun grandConcertPointContext(balances: Map<PerformancePointType, Int?>?): GrandConcertPointContext? = null"),
                "the base point-context hook no longer returns null for non-Grand-Concert scenarios",
            )
        }

        /**
         * The spend loop's two cadence behaviors: the pre-concert hold (a revealed song carries
         * across the concert as next cycle's first lesson credit, and any purchase would refresh
         * it away) and the milestone song target feeding both the song-first pick and the
         * point-bias context. Single lines a refactor could silently drop.
         */
        @Test
        fun `the spend loop holds before a concert and chases the milestone cadence`() {
            val campaign = source("bot/campaigns/GrandConcert.kt")
            assertTrue(campaign.contains("Pre-concert hold"), "the pre-concert purchase hold left spendVisit")
            assertTrue(
                campaign.contains("cycleSongTarget = GrandConcertPolicy.songTargetForCycle"),
                "the lesson context no longer carries the cycle's milestone target",
            )
            assertTrue(
                campaign.contains("purchasedFloor = GrandConcertPolicy.songTargetForCycle(concertsPassed)"),
                "the point-bias context no longer chases the milestone target",
            )
            // Strictly-before boundary: the concert turn belongs to the ENDING cycle. The <=
            // variant reset the song counter on the concert day before the concert ran (live,
            // 2026-07-27: entered logging 0 songs with 2 bought).
            val cycle = source("bot/GrandConcertCycle.kt")
            assertTrue(
                cycle.contains("CONCERT_TURNS.lastOrNull { it < dateDay }"),
                "the cycle boundary regressed to including the concert day",
            )
            assertFalse(
                (campaign + cycle).contains("CONCERT_TURNS.lastOrNull { it <= "),
                "the early-reset cycle boundary is back",
            )
            assertFalse(
                campaign.contains("CONCERT_TURNS.count { it <= day }"),
                "a concert-count site regressed to including the concert day",
            )
        }

        /**
         * The queue and rotation gates were removed once the scenario stopped needing a supervisor:
         * careers play the Lesson shop, all five concerts, the career-end sequence and the spark
         * selection unattended, and the navigator pages the carousel to Grand Concert like any other
         * scenario. This asserts they stay removed, and that the carousel branch they depend on is
         * still present, so the queue can never be re-enabled without a way to launch the career.
         */
        @Test
        fun `the queue and rotation gates are gone and the carousel can reach this scenario`() {
            val start = source("StartModule.kt")
            assertFalse(start.contains("queueSupported"), "the queue capability gate is back")
            val rotationIdx = start.indexOf("fun loadRotationConfig()")
            assertTrue(rotationIdx >= 0, "loadRotationConfig went missing")
            val rotationBody = start.substring(rotationIdx, minOf(start.length, rotationIdx + 1200))
            assertFalse(rotationBody.contains("GrandConcertScenario.matches"), "the rotation gate is back")

            val nav = source("CareerLaunchNavigator.kt")
            assertTrue(
                nav.contains("GrandConcertScenario.matches(target) -> LabelScenarioSelectGrandConcert"),
                "the scenario carousel has no Grand Concert branch, so a queue could never launch one",
            )
        }

        /**
         * The Complete Career screen routes to the campaign so its Lessons drain can run, but
         * ACTIVE_TRAINING_MENU is a terminal success state, so that routing is only safe while a
         * campaign is actually coming back for the screen. Two passes have no campaign behind them:
         * the finalize-to-home pass and the queue's between-run pass. Missing the second cost a whole
         * queued run on 2026-07-26 (navigation reported success without launching, run 2 attached to
         * the finished career and wrote a phantom CAREER_END at turn=1 with run 1's exact stats).
         */
        @Test
        fun `the Complete Career routing is gated on a campaign actually driving it`() {
            val nav = source("CareerLaunchNavigator.kt")
            assertTrue(
                nav.contains("val campaignWillDriveThisScreen = !finalizeToHomeMode && !previousCareerCompleteMode"),
                "the Complete Career routing must require BOTH no-campaign flags to be clear",
            )
            assertTrue(
                nav.contains(
                    "if (campaignWillDriveThisScreen &&\n            GrandConcert.supportsScreen(bitmap.width, bitmap.height) &&\n            grandConcertCareerCompleteScreenPresent(",
                ),
                "the routing no longer consults the combined guard",
            )
        }

        @Test
        fun `the queue tells the navigator when the previous career is already finished`() {
            val start = source("StartModule.kt")
            assertTrue(
                start.contains("navigateWithDeadline(nextReuse, previousCareerComplete = careerFinished, careerInFlight = careerInSlot)"),
                "the between-run navigation must declare that the previous career is complete when it is",
            )
            // The cold-start pass must NOT claim it: a career launched there is driven by a campaign
            // afterwards, and the Lessons drain on a resumed end screen still belongs to it.
            val coldStart = start.substringAfter("val navResult = navigateWithDeadline(coldStartReuse")
            assertFalse(
                coldStart.take(80).contains("previousCareerComplete"),
                "the cold-start pass must not declare the previous career complete",
            )
        }

        @Test
        fun `the scenario select label points at a template that actually ships`() {
            val label = source("components/Label.kt")
            assertTrue(label.contains("object LabelScenarioSelectGrandConcert"), "the carousel label is missing")
            val asset = assetFile("images/components/label/scenario_select_grand_concert.png")
            assertTrue(asset.isFile, "carousel template asset is missing at ${asset.path}")
            assertTrue(asset.length() > 0, "carousel template asset is empty")
        }

        @Test
        fun `the tutorial log names the running scenario, not Unity Cup`() {
            val event = source("bot/TrainingEvent.kt")
            assertTrue(event.contains("Tutorial event detected for \${game.scenario}."))
            assertFalse(event.contains("Tutorial event detected for Unity Cup"))
        }

        @Test
        fun `the campaign class claims no finale-win capture it cannot read`() {
            val campaign = source("bot/campaigns/GrandConcert.kt")
            assertTrue(campaign.contains("override val capturesFinaleWins: Boolean = false"))
        }

        @Test
        fun `the campaign ships no Lesson or concert screen handler yet`() {
            val campaign = source("bot/campaigns/GrandConcert.kt")
            for (forbidden in listOf("ButtonConfirm", "ButtonNext", "ButtonOk", "gestureUtils.tap", "gestureUtils.swipe")) {
                assertFalse(campaign.contains(forbidden), "the campaign must not tap anything yet, found: $forbidden")
            }
        }

        /**
         * The concert escort must accept a mandatory race day as a successful exit: Sakura
         * Bakushin O's CBC Sho landed on the turn her turn-60 concert ended (2026-07-26 23:45),
         * the Race Day banner replaced the Training layout, checkMainScreen missed the variant,
         * and the escort handed a perfectly healthy career to the player after burning its
         * whole budget. The main loop owns race days.
         */
        @Test
        fun `the concert escort exits successfully onto a mandatory race day`() {
            val campaign = source("bot/campaigns/GrandConcert.kt")
            val escortBody = functionBody(campaign, "private fun runConcertEscort()")
            assertTrue(
                escortBody.contains("IconRaceDayRibbon.check"),
                "the escort no longer recognises the race-day career screen as an exit",
            )
            assertTrue(
                escortBody.contains("a mandatory race day follows and the main loop owns it"),
                "the race-day exit must return the turn to the main loop",
            )
        }

        @Test
        fun `the concert escort skips a menu-button performance through the menu's Skip`() {
            val campaign = source("bot/campaigns/GrandConcert.kt")
            val escortBody = functionBody(campaign, "private fun runConcertEscort()")
            val direct = escortBody.indexOf("grandConcertPlaybackSkipPresent(sampler, bitmap.width, bitmap.height) ->")
            val menuSkip = escortBody.indexOf("grandConcertPlaybackMenuSkipPresent(sampler, bitmap.width, bitmap.height) && menuSkips < MAX_PLAYBACK_MENU_TAPS ->")
            val menuOpen = escortBody.indexOf("grandConcertPlaybackMenuButtonPresent(sampler, bitmap.width, bitmap.height) && menuOpens < MAX_PLAYBACK_MENU_TAPS ->")
            assertTrue(direct in 0 until menuSkip && menuSkip < menuOpen, "direct skip, then the open menu's Skip, then opening the menu")

            val skipBranch = escortBody.substring(menuSkip, menuOpen)
            assertEquals(1, Regex("""\btap\(""").findAll(skipBranch).count(), "one tap in the menu Skip branch")
            assertTrue(skipBranch.contains("tap(GrandConcertEscort.MENU_SKIP_X, GrandConcertEscort.MENU_SKIP_Y, ScreenBand.BOTTOM, \"gc_concert_menu_skip\")"))
            assertTrue(skipBranch.contains("menuSkips++") && skipBranch.contains("if (playbackControlsPresent())"), "counted and verified")

            val openBranch = escortBody.substring(menuOpen).substringBefore("grandConcertResultNextPresent(sampler, bitmap.width, bitmap.height) ->")
            assertEquals(1, Regex("""\btap\(""").findAll(openBranch).count(), "one tap in the menu button branch")
            assertTrue(openBranch.contains("tap(GrandConcertEscort.PLAYBACK_MENU_X, GrandConcertEscort.PLAYBACK_MENU_Y, ScreenBand.BOTTOM, \"gc_concert_menu\")"))
            assertTrue(openBranch.contains("menuOpens++"))

            assertTrue(campaign.contains("private const val MAX_PLAYBACK_MENU_TAPS = 3"))
            val notice = escortBody.indexOf("DialogUtils.getTitle(game.imageUtils, bitmap, logOnMiss = false) == DialogSongAcquired.title ->")
            assertTrue(notice > escortBody.indexOf("IconRaceDayRibbon.check"), "the notice check runs only after every exit")
        }

        @Test
        fun `functionBody finds its marker under both CRLF and LF line endings`() {
            val lf =
                "class Sample {\n" +
                    "    private fun target(): Boolean {\n" +
                    "        val marker = \"inside\"\n" +
                    "        return true\n" +
                    "    }\n" +
                    "\n" +
                    "    private fun next(): Boolean {\n" +
                    "        return false\n" +
                    "    }\n" +
                    "}\n"
            val crlf = lf.replace("\n", "\r\n")

            assertTrue(functionBody(lf, "private fun target()").contains("inside"))
            assertTrue(functionBody(crlf, "private fun target()").contains("inside"))
        }

        @Test
        fun `functionBody stays bounded to the target method after it grows past the old fixed window`() {
            val padding = "        val padding = 0\n".repeat(400) // ~9600 chars, past the old 6000-char window
            val grown =
                "class Sample {\n" +
                    "    private fun target(): Boolean {\n" +
                    "        val marker = \"inside\"\n" +
                    padding +
                    "        return true\n" +
                    "    }\n" +
                    "\n" +
                    "    private fun next(): Boolean {\n" +
                    "        return false\n" +
                    "    }\n" +
                    "}\n"

            val body = functionBody(grown, "private fun target()")
            assertTrue(body.contains("inside"), "the marker must still be found once the function outgrows a fixed-length window")
            assertTrue(body.contains("return true"), "the slice must reach the actual end of the target function")
            assertFalse(body.contains("private fun next"), "the slice leaked into the next sibling method")
            assertFalse(body.contains("return false"), "the slice leaked into the next sibling method's body")
        }

        /**
         * The 2026-07-26 career-end incident, part 1: the Complete Career screen fades in, the
         * scenario pixel probe recognises it before the complete_career button template clears
         * its confidence gate, and the campaign-specific fallback used to win that race and hand
         * the career off with every skill point unspent. The probe must feed checkEndScreen (so
         * both detectors reach the one good path), and the fallback handoff must stay deleted.
         */
        @Test
        fun `career-end detection runs through checkEndScreen and the fallback handoff stays deleted`() {
            val campaign = source("bot/campaigns/GrandConcert.kt")
            val endScreenIdx = campaign.indexOf("override fun checkEndScreen()")
            assertTrue(endScreenIdx >= 0, "the campaign no longer overrides checkEndScreen")
            val endScreenBody = campaign.substring(endScreenIdx, minOf(campaign.length, endScreenIdx + 700))
            assertTrue(
                endScreenBody.contains("grandConcertCareerCompleteScreenPresent"),
                "checkEndScreen must consult the scenario probe alongside the shared template",
            )
            assertFalse(
                source("bot/GrandConcertPolicy.kt").contains("CAREER_COMPLETE_NOT_AUTOMATED("),
                "the Complete Career handoff reason is back - the fade-in race would stall careers again",
            )
        }

        /**
         * Part 2: the drain itself must stay retryable. A drain that never saw the Lessons list
         * (fade-in frame, tap landed on nothing) must not consume the once-per-career flag,
         * because a skipped drain expires the leftover performance points at Finish.
         */
        @Test
        fun `a drain that never saw the list does not consume the once-only flag`() {
            val campaign = source("bot/campaigns/GrandConcert.kt")
            assertTrue(
                campaign.contains("careerEndDrainDone = spent >= 0"),
                "the drain flag must key on the list actually having been seen",
            )
            assertTrue(campaign.contains("DRAIN_LIST_NEVER_SEEN = -1"), "the never-seen sentinel is gone")
        }

        /**
         * Part 3: the plan-and-buy rounds. The scan can list an already-owned skill as buyable;
         * the DP then plans that phantom, its taps die, and a single-plan session used to end
         * "satisfied" while real candidates sat unbought - which the finalization guard then
         * correctly refused to Finish over, stalling the queue. The session must re-plan over
         * the live budget with dead-tapped names excluded from every candidate source.
         */
        @Test
        fun `the skill session re-plans after refused taps instead of concluding satisfied`() {
            val plan = source("bot/SkillPlan.kt")
            assertTrue(plan.contains("for (planRound in 1..maxPlanRounds)"), "the plan-round loop is gone")
            assertTrue(
                plan.contains("if (!bIsCareerComplete) break"),
                "extra plan rounds must stay career-end only - mid-career leftover SP is deliberate reserve, not a defect",
            )
            val deadTapFilters = Regex("""!in skillList\.deadTapSkills""").findAll(plan).count()
            assertTrue(
                deadTapFilters >= 4,
                "dead-tapped names must be excluded from the knapsack, the fallback, the buy callback, and the pass filter (found $deadTapFilters)",
            )
            assertTrue(
                plan.contains("deadTapExhausted = name in skillList.deadTapSkills"),
                "the finalization evidence no longer records dead-tapped rows",
            )
            assertTrue(
                source("types/SkillList.kt").contains("deadTapSkills.add(name)"),
                "buySkill no longer records refused taps",
            )
        }

        @Test
        fun `career-end lesson drain runs before skill plan check so disabling careerComplete still drains and retries failed list opens`() {
            // Behavioral checks on GrandConcert.runCareerEndDrainStep:
            // 1. Failed fade-in drain (-1) returns shouldReturnAndRecheck=true with drainDone=false so next tick retries before Skills.
            var drainCalls = 0
            val miss1 =
                com.steve1316.uma_android_automation.bot.campaigns.GrandConcert.runCareerEndDrainStep(
                    alreadyDone = false,
                    attempts = 0,
                    maxAttempts = 3,
                    screenPresent = true,
                    drain = {
                        drainCalls++
                        -1
                    },
                )
            assertTrue(miss1.shouldReturnAndRecheck)
            assertFalse(miss1.drainDone)
            assertEquals(1, miss1.nextAttempts)

            // 2. Second attempt succeeds (spent = 2) -> drainDone = true, third tick returns shouldReturnAndRecheck = false (moves on to Skills / Details).
            val hit =
                com.steve1316.uma_android_automation.bot.campaigns.GrandConcert.runCareerEndDrainStep(
                    alreadyDone = miss1.drainDone,
                    attempts = miss1.nextAttempts,
                    maxAttempts = 3,
                    screenPresent = true,
                    drain = {
                        drainCalls++
                        2
                    },
                )
            assertTrue(hit.shouldReturnAndRecheck)
            assertTrue(hit.drainDone)
            assertEquals(2, hit.nextAttempts)

            val done =
                com.steve1316.uma_android_automation.bot.campaigns.GrandConcert.runCareerEndDrainStep(
                    alreadyDone = hit.drainDone,
                    attempts = hit.nextAttempts,
                    maxAttempts = 3,
                    screenPresent = true,
                    drain = { error("must not re-run drain after completion") },
                )
            assertFalse(done.shouldReturnAndRecheck)
            assertTrue(done.drainDone)
            assertEquals(2, drainCalls)

            // 3. Exhausting maxAttempts stops retrying so career completion never wedges.
            val exhausted =
                com.steve1316.uma_android_automation.bot.campaigns.GrandConcert.runCareerEndDrainStep(
                    alreadyDone = false,
                    attempts = 3,
                    maxAttempts = 3,
                    screenPresent = true,
                    drain = { error("must not drain past maxAttempts") },
                )
            assertFalse(exhausted.shouldReturnAndRecheck)
            assertFalse(exhausted.drainDone)

            val campaignSrc = source("bot/Campaign.kt")
            val endBranch = campaignSrc.substringAfter("} else if (checkEndScreen()) {").substringBefore("// Perform a final update of the fan count.")
            val prepareIdx = endBranch.indexOf("if (prepareCareerEnd())")
            val skillPlanIdx = endBranch.indexOf("skillPlan.skillPlans[\"careerComplete\"]")
            assertTrue(
                prepareIdx in 0 until skillPlanIdx,
                "Campaign.process checkEndScreen must run prepareCareerEnd() before checking whether the careerComplete skill plan is enabled",
            )
            val gcSrc = source("bot/campaigns/GrandConcert.kt")
            assertTrue(gcSrc.contains("override fun prepareCareerEnd(): Boolean"), "GrandConcert must override prepareCareerEnd()")
            val openSkillsBody = gcSrc.substringAfter("override fun openCareerEndSkillScreen() {").substringBefore("private fun readLessonListSettled(")
            assertFalse(
                openSkillsBody.contains("drainLessonsAtCareerComplete()"),
                "openCareerEndSkillScreen must not own the drain so failed drains retry via prepareCareerEnd before opening Skills",
            )
        }

        @Test
        fun `career-end lesson drain retries transient probe misses and failed learns and checks Complete Career on exit`() {
            // 1. Transient screen probe miss on Complete Career retries instead of bypassing straight into Skills / Details.
            val probeMiss =
                com.steve1316.uma_android_automation.bot.campaigns.GrandConcert.runCareerEndDrainStep(
                    alreadyDone = false,
                    attempts = 0,
                    maxAttempts = 3,
                    screenPresent = false,
                    drain = { error("must not invoke drain when Complete Career probe missed") },
                )
            assertTrue(probeMiss.shouldReturnAndRecheck, "probe miss must request a recheck before Skills opens")
            assertFalse(probeMiss.drainDone)
            assertEquals(1, probeMiss.nextAttempts)

            // 2. Exhausting maxAttempts on repeated probe misses stops retrying cleanly.
            val probeExhausted =
                com.steve1316.uma_android_automation.bot.campaigns.GrandConcert.runCareerEndDrainStep(
                    alreadyDone = false,
                    attempts = 3,
                    maxAttempts = 3,
                    screenPresent = false,
                    drain = { error("must not invoke drain past maxAttempts") },
                )
            assertFalse(probeExhausted.shouldReturnAndRecheck)
            assertFalse(probeExhausted.drainDone)

            // 3. A failed Learn that bought 0 lessons keeps the drain retryable (-1), whereas 0 purchases with no failure marks done (0).
            assertEquals(
                -1,
                com.steve1316.uma_android_automation.bot.campaigns.GrandConcert.careerEndDrainResult(
                    purchases = 0,
                    abortedOnFailedLearn = true,
                ),
            )
            assertEquals(
                0,
                com.steve1316.uma_android_automation.bot.campaigns.GrandConcert.careerEndDrainResult(
                    purchases = 0,
                    abortedOnFailedLearn = false,
                ),
            )
            assertEquals(
                2,
                com.steve1316.uma_android_automation.bot.campaigns.GrandConcert.careerEndDrainResult(
                    purchases = 2,
                    abortedOnFailedLearn = true,
                ),
            )

            // 4. Failed tap on Complete Career classifies as ROLLBACK_NOT_OPENED (skips exitLessonShop).
            assertEquals(
                com.steve1316.uma_android_automation.bot.campaigns.GrandConcert.LessonShopVisitOutcome.ROLLBACK_NOT_OPENED,
                com.steve1316.uma_android_automation.bot.campaigns.GrandConcert.classifyLessonShopOpenResult(
                    tapDispatched = false,
                    listOpened = false,
                    stillOnMainScreen = true,
                ),
            )

            val gcSrc = source("bot/campaigns/GrandConcert.kt")
            val prepareBody = gcSrc.substringAfter("override fun prepareCareerEnd(): Boolean {").substringBefore("override fun openCareerEndSkillScreen()")
            assertFalse(
                prepareBody.contains("if (!grandConcertCareerCompleteScreenPresent(sampler, bitmap.width, bitmap.height)) return false"),
                "prepareCareerEnd must delegate screen-probe misses to runCareerEndDrainStep instead of returning false immediately",
            )
            val drainBody = gcSrc.substringAfter("private fun drainLessonsAtCareerComplete(): Int {").substringBefore("override fun performTurnStartUpdates(")
            assertTrue(drainBody.contains("classifyLessonShopOpenResult("))
            assertTrue(drainBody.contains("exitLessonShop { isGrandConcertCareerCompletePresent() }"))
            assertTrue(drainBody.contains("careerEndDrainResult("))
        }

        @Test
        fun `career-end late-opening Lessons and stray Lesson list recover cleanly without livelocking`() {
            var exits = 0
            assertTrue(
                com.steve1316.uma_android_automation.bot.campaigns.GrandConcert.recoverStrayLessonList(
                    listPresent = true,
                    exitList = { exits++ },
                    isStillOnList = { false },
                ),
                "a stray open Lesson list that exits cleanly must return true",
            )
            assertEquals(1, exits)

            assertFalse(
                com.steve1316.uma_android_automation.bot.campaigns.GrandConcert.recoverStrayLessonList(
                    listPresent = true,
                    exitList = { exits++ },
                    isStillOnList = { true },
                ),
                "when taps cannot leave a stray Lesson list, recovery must return false so unknown-screen escalation still fires",
            )
            assertEquals(2, exits)

            assertFalse(
                com.steve1316.uma_android_automation.bot.campaigns.GrandConcert.recoverStrayLessonList(
                    listPresent = false,
                    exitList = { exits++ },
                    isStillOnList = { false },
                ),
                "when no Lesson list is present, exitList must not be called",
            )
            assertEquals(2, exits)

            val gcSrc = source("bot/campaigns/GrandConcert.kt")
            val drainBody = gcSrc.substringAfter("private fun drainLessonsAtCareerComplete(): Int {").substringBefore("override fun performTurnStartUpdates(")
            val rollbackBranch = drainBody.substringAfter("LessonShopVisitOutcome.ROLLBACK_NOT_OPENED -> {").substringBefore("LessonShopVisitOutcome.EXIT_UNREADABLE -> {")
            assertTrue(
                rollbackBranch.contains("confirmLateLessonShopOpen(") && rollbackBranch.contains("recovery.exitLessonShop { recovery.isCareerCompletePresent() }"),
                "career-end ROLLBACK_NOT_OPENED must recheck for a late-opening Lesson list and close it before returning sentinel",
            )
            val campaignSpecific = gcSrc.substringAfter("override fun checkCampaignSpecificConditions(): Boolean {").substringBefore("private fun logHypeAtEntry(")
            assertTrue(
                campaignSpecific.contains("recoverStrayLessonList("),
                "checkCampaignSpecificConditions must include a stray Lesson list exit backstop",
            )
            val defaultDevice = gcSrc.substringAfter("private fun defaultLessonRecoveryDevice(): LessonRecoveryDevice =").substringBefore("override fun checkCampaignSpecificConditions(): Boolean {")
            assertTrue(defaultDevice.contains("checkMainScreen()"))
            assertTrue(defaultDevice.contains("isGrandConcertCareerCompletePresent()"))
            assertTrue(defaultDevice.contains("isGrandConcertLessonListPresent()"))
            assertTrue(defaultDevice.contains("this@GrandConcert.exitLessonShop(isReturned)"))
        }

        private fun loadGrandConcertFrame(name: String): com.steve1316.uma_android_automation.bot.campaigns.GrandConcert.SampledFrame {
            val stream = requireNotNull(javaClass.classLoader?.getResourceAsStream("fixtures/grandconcert/$name")) { "missing fixture $name" }
            val image = stream.use { com.steve1316.uma_android_automation.utils.FixturePng.read(it) }
            val sampler = com.steve1316.uma_android_automation.utils.SparkPixelSampler { x, y -> image.getRGB(x, y) }
            return com.steve1316.uma_android_automation.bot.campaigns.GrandConcert.SampledFrame(sampler, image.width, image.height)
        }

        private fun allocateGrandConcert(): com.steve1316.uma_android_automation.bot.campaigns.GrandConcert {
            val unsafeClass = Class.forName("sun.misc.Unsafe")
            val theUnsafe = unsafeClass.getDeclaredField("theUnsafe").apply { isAccessible = true }.get(null)
            return unsafeClass
                .getMethod("allocateInstance", Class::class.java)
                .invoke(theUnsafe, com.steve1316.uma_android_automation.bot.campaigns.GrandConcert::class.java)
                as com.steve1316.uma_android_automation.bot.campaigns.GrandConcert
        }

        @Test
        fun `checkCampaignSpecificConditions exits a stray Lesson list only when present and confirmed returned to a career screen`() {
            val songListFrame = loadGrandConcertFrame("song_list.png")
            val mainFrame = loadGrandConcertFrame("career_main_turn1.png")
            val prevW = com.steve1316.automation_library.data.SharedData.displayWidth
            val prevH = com.steve1316.automation_library.data.SharedData.displayHeight
            com.steve1316.automation_library.data.SharedData.displayWidth = 1080
            com.steve1316.automation_library.data.SharedData.displayHeight = 1920
            try {
                fun runCase(
                    frame: com.steve1316.uma_android_automation.bot.campaigns.GrandConcert.SampledFrame,
                    mainAfter: Boolean,
                    completeAfter: Boolean,
                    stillOnList: Boolean,
                ): Pair<Boolean, Int> {
                    val gc = allocateGrandConcert()
                    var exitCalls = 0
                    var exitReturnCheck: Boolean? = null
                    gc.lessonRecoveryDeviceOverride =
                        object : com.steve1316.uma_android_automation.bot.campaigns.GrandConcert.LessonRecoveryDevice {
                            override fun captureFrame() = frame
                            override fun isMainScreen() = mainAfter
                            override fun isCareerCompletePresent() = completeAfter
                            override fun isLessonListPresent() = stillOnList
                            override fun tapCareerCompleteLessons() = false
                            override fun readLessonList() = null
                            override fun waitSeconds(seconds: Double) {}
                            override fun exitLessonShop(isReturned: () -> Boolean) {
                                exitCalls++
                                exitReturnCheck = isReturned()
                            }
                        }
                    val handled = gc.checkCampaignSpecificConditions()
                    if (exitCalls > 0) {
                        assertEquals(mainAfter || completeAfter, exitReturnCheck, "exitLessonShop return check must consult main and career-complete screens")
                    }
                    return handled to exitCalls
                }

                // 1. Stray Lesson list exiting to Main confirms recovery.
                assertEquals(true to 1, runCase(songListFrame, mainAfter = true, completeAfter = false, stillOnList = false))
                // 2. Stray Lesson list exiting to Complete Career confirms recovery.
                assertEquals(true to 1, runCase(songListFrame, mainAfter = false, completeAfter = true, stillOnList = false))
                // 3. Still on Lesson list after exit fails recovery so unknown-screen escalation still fires.
                assertEquals(false to 1, runCase(songListFrame, mainAfter = false, completeAfter = false, stillOnList = true))
                // 4. Unknown screen after exit (list absent, but neither Main nor Complete Career present) must NOT count as recovered.
                assertEquals(false to 1, runCase(songListFrame, mainAfter = false, completeAfter = false, stillOnList = false))
                // 5. Normal Main screen (no Lesson list) never invokes exitLessonShop.
                assertEquals(false to 0, runCase(mainFrame, mainAfter = true, completeAfter = false, stillOnList = false))
            } finally {
                com.steve1316.automation_library.data.SharedData.displayWidth = prevW
                com.steve1316.automation_library.data.SharedData.displayHeight = prevH
            }
        }

        @Test
        fun `prepareCareerEnd closes a late-opening Lesson list on ROLLBACK_NOT_OPENED only after a dispatched tap and positive list recheck`() {
            val prevW = com.steve1316.automation_library.data.SharedData.displayWidth
            val prevH = com.steve1316.automation_library.data.SharedData.displayHeight
            com.steve1316.automation_library.data.SharedData.displayWidth = 1080
            com.steve1316.automation_library.data.SharedData.displayHeight = 1920
            try {
                fun runCareerEndCase(
                    tapDispatched: Boolean,
                    completeReads: List<Boolean>,
                    recheckListPresent: Boolean,
                ): Triple<Boolean, Int, List<Double>> {
                    val gc = allocateGrandConcert()
                    var completeIdx = 0
                    var exitCalls = 0
                    val waits = mutableListOf<Double>()
                    gc.lessonRecoveryDeviceOverride =
                        object : com.steve1316.uma_android_automation.bot.campaigns.GrandConcert.LessonRecoveryDevice {
                            override fun captureFrame() = loadGrandConcertFrame("career_complete.png")
                            override fun isMainScreen() = false
                            override fun isCareerCompletePresent(): Boolean = completeReads.getOrElse(completeIdx++) { completeReads.last() }
                            override fun isLessonListPresent() = recheckListPresent
                            override fun tapCareerCompleteLessons() = tapDispatched
                            override fun readLessonList() = null
                            override fun waitSeconds(seconds: Double) {
                                waits += seconds
                            }
                            override fun exitLessonShop(isReturned: () -> Boolean) {
                                exitCalls++
                            }
                        }
                    val recheck = gc.prepareCareerEnd()
                    return Triple(recheck, exitCalls, waits)
                }

                // 1. Dispatched tap, still on Complete Career initially (ROLLBACK_NOT_OPENED), then recheck sees Complete gone and Lesson list present -> closes shop.
                val (lateRecheck, lateExits, lateWaits) =
                    runCareerEndCase(
                        tapDispatched = true,
                        completeReads = listOf(true, true, false),
                        recheckListPresent = true,
                    )
                assertTrue(lateRecheck, "late-opening drain retry must return true to recheck")
                assertEquals(1, lateExits, "late-opening Lesson list on ROLLBACK_NOT_OPENED must call exitLessonShop")
                assertEquals(listOf(1.5, 0.5), lateWaits)

                // 2. Complete Career disappeared on recheck, but Lesson list is NOT present (e.g. covering dialog) -> must NOT call exitLessonShop.
                val (noListRecheck, noListExits, noListWaits) =
                    runCareerEndCase(
                        tapDispatched = true,
                        completeReads = listOf(true, true, false),
                        recheckListPresent = false,
                    )
                assertTrue(noListRecheck)
                assertEquals(0, noListExits, "must not close Lesson shop when recheck does not confirm Lesson list presence")
                assertEquals(listOf(1.5, 0.5), noListWaits)

                // 3. Unsent tap (tapped == false) -> never waits or closes shop even if recheck would report list present.
                val (unsentRecheck, unsentExits, unsentWaits) =
                    runCareerEndCase(
                        tapDispatched = false,
                        completeReads = listOf(true, false),
                        recheckListPresent = true,
                    )
                assertTrue(unsentRecheck)
                assertEquals(0, unsentExits, "unsent tap must never invoke late-open exitLessonShop")
                assertEquals(emptyList<Double>(), unsentWaits)
            } finally {
                com.steve1316.automation_library.data.SharedData.displayWidth = prevW
                com.steve1316.automation_library.data.SharedData.displayHeight = prevH
            }
        }
    }
}
