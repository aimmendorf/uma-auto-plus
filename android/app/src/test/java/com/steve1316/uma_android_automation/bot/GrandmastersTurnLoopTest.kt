package com.steve1316.uma_android_automation.bot

import com.steve1316.uma_android_automation.CareerLaunchNavigator
import com.steve1316.uma_android_automation.bot.campaigns.Grandmasters
import com.steve1316.uma_android_automation.components.ButtonTryAgain
import com.steve1316.uma_android_automation.components.ButtonViewResults
import com.steve1316.uma_android_automation.bot.campaigns.PostAbsorbTreeCloseOutcome
import com.steve1316.uma_android_automation.bot.campaigns.SpecialRaceEntryGuard
import com.steve1316.uma_android_automation.bot.campaigns.applySpecialRaceStateOnInit
import com.steve1316.uma_android_automation.bot.campaigns.closeInsightTreeAfterAbsorb
import com.steve1316.uma_android_automation.bot.campaigns.encodePendingSpecialRace
import com.steve1316.uma_android_automation.bot.campaigns.executeGrandmastersTryAgain
import com.steve1316.uma_android_automation.bot.campaigns.parsePendingSpecialRaceState
import com.steve1316.uma_android_automation.bot.campaigns.resolveGrandmastersDialogResult
import com.steve1316.uma_android_automation.bot.campaigns.resolveSpecialRaceFlagAfterExit
import com.steve1316.uma_android_automation.bot.campaigns.restoreSpecialRaceFlagOnInit
import com.steve1316.uma_android_automation.bot.campaigns.specialRaceMarkerCoversRetries
import com.steve1316.uma_android_automation.bot.campaigns.specialRaceRunCompleted
import com.steve1316.uma_android_automation.bot.campaigns.specialRaceTraineeToken
import com.steve1316.uma_android_automation.components.ButtonRecreation
import com.steve1316.uma_android_automation.components.ButtonRecreationGrandmasters
import com.steve1316.uma_android_automation.components.DialogInterface
import com.steve1316.uma_android_automation.components.DialogSongAcquired
import com.steve1316.uma_android_automation.components.DialogTryAgain
import com.steve1316.uma_android_automation.components.DialogUtils
import com.steve1316.uma_android_automation.components.DialogWisdomAcquired
import com.steve1316.uma_android_automation.types.GameDate
import com.steve1316.uma_android_automation.types.RaceGrade
import com.steve1316.uma_android_automation.utils.FixturePng
import com.steve1316.uma_android_automation.utils.GoddessColor
import com.steve1316.uma_android_automation.utils.GrandmastersTryAgainAction
import com.steve1316.uma_android_automation.utils.SparkPixelSampler
import com.steve1316.uma_android_automation.utils.decideGrandmastersTryAgain
import com.steve1316.uma_android_automation.utils.grandmastersSpecialRaceMainPresent
import com.steve1316.uma_android_automation.utils.grandmastersThoseWhoRanBeforeCharmedRows
import com.steve1316.uma_android_automation.utils.grandmastersThoseWhoRanBeforeScreenPresent
import com.steve1316.uma_android_automation.utils.grandmastersViewResultsLocked
import com.steve1316.uma_android_automation.utils.parseThoseWhoRanBeforeRowGoddess
import com.steve1316.uma_android_automation.utils.selectThoseWhoRanBeforeOption
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import java.io.File

@DisplayName("Grandmasters turn loop, special races, finale, and Try Again handling")
class GrandmastersTurnLoopTest {
    private fun loadFixture(dir: String, name: String): FixturePng {
        val stream =
            requireNotNull(javaClass.getResourceAsStream("/fixtures/$dir/$name.png")) {
                "missing fixture: /fixtures/$dir/$name.png"
            }
        return stream.use { FixturePng.read(it) }
    }

    private fun sampler(png: FixturePng): SparkPixelSampler = SparkPixelSampler { x, y -> png.getRGB(x, y) }

    @Nested
    @DisplayName("special race main screen probe (GR / WBC / SWBC)")
    inner class SpecialRaceMain {
        @Test
        fun `matches Growth Race, WBC, and SWBC special race day main screens`() {
            for (name in listOf("special_race_gr_main", "special_race_wbc_main", "special_race_swbc_main")) {
                val png = loadFixture("grandmasters", name)
                assertTrue(grandmastersSpecialRaceMainPresent(sampler(png), png.width, png.height), name)
            }
        }

        @Test
        fun `rejects normal main screens, GM finale race day, dialogs, and non-GM fixtures`() {
            for (name in listOf(
                "main_turn_predebut",
                "main_gm_phase_5turns",
                "main_gm_finale_race_day",
                "try_again_gm_dialog",
                "event_those_who_ran_before",
                "paddock_wbc_locked",
            )) {
                val png = loadFixture("grandmasters", name)
                assertFalse(grandmastersSpecialRaceMainPresent(sampler(png), png.width, png.height), name)
            }
            val quit = loadFixture("postcareer", "quit_game_dialog")
            assertFalse(grandmastersSpecialRaceMainPresent(sampler(quit), quit.width, quit.height))
        }
    }

    @Nested
    @DisplayName("paddock View Results lock probe")
    inner class ViewResultsLock {
        @Test
        fun `detects locked View Results on WBC, SWBC, and Grandmasters finale paddocks`() {
            for (name in listOf("paddock_wbc_locked", "paddock_swbc_locked", "paddock_gm_locked")) {
                val png = loadFixture("grandmasters", name)
                assertTrue(grandmastersViewResultsLocked(sampler(png), png.width, png.height), name)
            }
        }

        @Test
        fun `reports unlocked on Growth Race paddock and non-paddock screens`() {
            val gr = loadFixture("grandmasters", "paddock_gr_unlocked")
            assertFalse(grandmastersViewResultsLocked(sampler(gr), gr.width, gr.height))

            for (name in listOf("main_turn_predebut", "special_race_wbc_main", "try_again_gm_dialog")) {
                val png = loadFixture("grandmasters", name)
                assertFalse(grandmastersViewResultsLocked(sampler(png), png.width, png.height), name)
            }
        }
    }

    @Nested
    @DisplayName("5-turn GM phase calendar and Those Who Ran Before goddess choice")
    inner class FinaleAndGoddessChoice {
        @Test
        fun `maps GM Underway remaining turns 5 to 0 to turns 73 to 78 and leaves unreadable turns inexact`() {
            assertEquals(73, GameDate.parseGrandmastersFinaleDay(5))
            assertEquals(74, GameDate.parseGrandmastersFinaleDay(4))
            assertEquals(75, GameDate.parseGrandmastersFinaleDay(3))
            assertEquals(76, GameDate.parseGrandmastersFinaleDay(2))
            assertEquals(77, GameDate.parseGrandmastersFinaleDay(1))
            assertEquals(78, GameDate.parseGrandmastersFinaleDay(0))
            assertNull(GameDate.parseGrandmastersFinaleDay(-1))
            assertNull(GameDate.parseGrandmastersFinaleDay(6))

            val exact =
                GameDate.resolveFinalsDayRead(
                    dayString = "GM Underway",
                    scenario = GrandmastersScenario.KEY,
                    readTrackblazerText = { null },
                    readGoalText = { "" },
                    readTurnsRemaining = { 5 },
                )
            assertEquals(73, exact.day)
            assertTrue(exact.exact)

            val inexact =
                GameDate.resolveFinalsDayRead(
                    dayString = "GM Underway",
                    scenario = GrandmastersScenario.KEY,
                    readTrackblazerText = { null },
                    readGoalText = { "" },
                    readTurnsRemaining = { -1 },
                )
            assertEquals(73, inexact.day)
            assertFalse(inexact.exact)
        }

        @Test
        fun `recognizes Those Who Ran Before fixture and detects the Level 4+ charmed goddess row`() {
            val event = loadFixture("grandmasters", "event_those_who_ran_before")
            assertTrue(grandmastersThoseWhoRanBeforeScreenPresent(sampler(event), event.width, event.height))
            assertEquals(setOf(0), grandmastersThoseWhoRanBeforeCharmedRows(sampler(event), event.width, event.height))

            val main = loadFixture("grandmasters", "main_gm_phase_5turns")
            assertFalse(grandmastersThoseWhoRanBeforeScreenPresent(sampler(main), main.width, main.height))
        }

        @Test
        fun `selects highest Insight Level row on Those Who Ran Before and breaks exact level ties by Red then Yellow then Blue`() {
            // Game sorts rows descending by Insight Level (Row 0 = max). When levels are unknown (resume),
            // always prefer the topmost charmed row (or Row 0) rather than dropping to Row 1/2.
            assertEquals(0, selectThoseWhoRanBeforeOption(setOf(0, 1, 2)))
            assertEquals(0, selectThoseWhoRanBeforeOption(setOf(0, 1)))
            assertEquals(0, selectThoseWhoRanBeforeOption(setOf(0, 2)))
            assertEquals(0, selectThoseWhoRanBeforeOption(setOf(0)))
            assertEquals(0, selectThoseWhoRanBeforeOption(emptySet()))

            // Unique highest level (e.g. Red Lv5 on Row 0 vs Yellow Lv4 on Row 1, both charmed):
            // must pick Row 0 (Lv5) and NEVER downgrade to Row 1 (Lv4).
            assertEquals(
                0,
                selectThoseWhoRanBeforeOption(
                    charmedRows = setOf(0, 1),
                    goddessLevels = mapOf(GoddessColor.RED to 5, GoddessColor.YELLOW to 4, GoddessColor.BLUE to 1),
                    rowColors = listOf(GoddessColor.RED, GoddessColor.YELLOW, GoddessColor.BLUE),
                ),
            )

            // Exact top-level tie (Blue Lv5 Row 0 vs Red Lv5 Row 1): breaks tie in favor of Red (Row 1).
            assertEquals(
                1,
                selectThoseWhoRanBeforeOption(
                    charmedRows = setOf(0, 1),
                    goddessLevels = mapOf(GoddessColor.RED to 5, GoddessColor.BLUE to 5, GoddessColor.YELLOW to 1),
                    rowColors = listOf(GoddessColor.BLUE, GoddessColor.RED, GoddessColor.YELLOW),
                ),
            )

            // Tie between Blue Lv5 Row 0 and Yellow Lv5 Row 1 (Red Lv3 on Row 2): must NOT pick Row 2 Red!
            assertEquals(
                1,
                selectThoseWhoRanBeforeOption(
                    charmedRows = setOf(0, 1),
                    goddessLevels = mapOf(GoddessColor.RED to 3, GoddessColor.BLUE to 5, GoddessColor.YELLOW to 5),
                    rowColors = listOf(GoddessColor.BLUE, GoddessColor.YELLOW, GoddessColor.RED),
                ),
            )

            // Row title OCR parser recognizes all three goddess names despite OCR noise.
            assertEquals(GoddessColor.RED, parseThoseWhoRanBeforeRowGoddess("Darley Arabian"))
            assertEquals(GoddessColor.YELLOW, parseThoseWhoRanBeforeRowGoddess("Byerley Turk"))
            assertEquals(GoddessColor.BLUE, parseThoseWhoRanBeforeRowGoddess("Godolphin Barb"))
            assertEquals(null, parseThoseWhoRanBeforeRowGoddess("???"))
        }
    }

    @Nested
    @DisplayName("Try Again Alarm Clock safety for non-fatal Grandmasters races")
    inner class TryAgainPolicy {
        @Test
        fun `never spends an Alarm Clock when retries are disabled and cancels cleanly`() {
            assertEquals(
                GrandmastersTryAgainAction.CANCEL_AND_CONTINUE,
                decideGrandmastersTryAgain(
                    isNonFatalScenarioRace = true,
                    disableRaceRetries = true,
                    enableFreeRaceRetry = false,
                    freeRetryShown = true,
                    alarmClockPolicySkipped = false,
                    retriesThisRace = 0,
                    raceRetriesRemaining = 3,
                    maxRetriesPerRace = 2,
                ),
            )
            assertEquals(
                GrandmastersTryAgainAction.CANCEL_AND_CONTINUE,
                decideGrandmastersTryAgain(
                    isNonFatalScenarioRace = true,
                    disableRaceRetries = true,
                    enableFreeRaceRetry = true,
                    freeRetryShown = false,
                    alarmClockPolicySkipped = false,
                    retriesThisRace = 0,
                    raceRetriesRemaining = 3,
                    maxRetriesPerRace = 2,
                ),
            )
        }

        @Test
        fun `uses daily free retry only when enabled, shown, and within remaining budget`() {
            assertEquals(
                GrandmastersTryAgainAction.USE_FREE_RETRY,
                decideGrandmastersTryAgain(
                    isNonFatalScenarioRace = true,
                    disableRaceRetries = true,
                    enableFreeRaceRetry = true,
                    freeRetryShown = true,
                    alarmClockPolicySkipped = false,
                    retriesThisRace = 0,
                    raceRetriesRemaining = 3,
                    maxRetriesPerRace = 2,
                ),
            )
            assertEquals(
                GrandmastersTryAgainAction.CANCEL_AND_CONTINUE,
                decideGrandmastersTryAgain(
                    isNonFatalScenarioRace = true,
                    disableRaceRetries = true,
                    enableFreeRaceRetry = true,
                    freeRetryShown = true,
                    alarmClockPolicySkipped = true,
                    retriesThisRace = 0,
                    raceRetriesRemaining = 3,
                    maxRetriesPerRace = 2,
                ),
            )
            assertEquals(
                GrandmastersTryAgainAction.CANCEL_AND_CONTINUE,
                decideGrandmastersTryAgain(
                    isNonFatalScenarioRace = true,
                    disableRaceRetries = true,
                    enableFreeRaceRetry = true,
                    freeRetryShown = true,
                    alarmClockPolicySkipped = false,
                    retriesThisRace = 0,
                    raceRetriesRemaining = 0,
                    maxRetriesPerRace = 2,
                ),
            )
        }

        @Test
        fun `spends Alarm Clock only within retry budget and cancels when exhausted or declined by policy`() {
            assertEquals(
                GrandmastersTryAgainAction.USE_ALARM_CLOCK,
                decideGrandmastersTryAgain(
                    isNonFatalScenarioRace = true,
                    disableRaceRetries = false,
                    enableFreeRaceRetry = false,
                    freeRetryShown = false,
                    alarmClockPolicySkipped = false,
                    retriesThisRace = 0,
                    raceRetriesRemaining = 2,
                    maxRetriesPerRace = 1,
                ),
            )
            assertEquals(
                GrandmastersTryAgainAction.CANCEL_AND_CONTINUE,
                decideGrandmastersTryAgain(
                    isNonFatalScenarioRace = true,
                    disableRaceRetries = false,
                    enableFreeRaceRetry = false,
                    freeRetryShown = false,
                    alarmClockPolicySkipped = false,
                    retriesThisRace = 1,
                    raceRetriesRemaining = 2,
                    maxRetriesPerRace = 1,
                ),
            )
            assertEquals(
                GrandmastersTryAgainAction.CANCEL_AND_CONTINUE,
                decideGrandmastersTryAgain(
                    isNonFatalScenarioRace = true,
                    disableRaceRetries = false,
                    enableFreeRaceRetry = false,
                    freeRetryShown = false,
                    alarmClockPolicySkipped = true,
                    retriesThisRace = 0,
                    raceRetriesRemaining = 2,
                    maxRetriesPerRace = 2,
                ),
            )
        }

        @Test
        fun `defers normal career goal races to standard Campaign handling`() {
            assertEquals(
                GrandmastersTryAgainAction.DEFER_TO_STANDARD,
                decideGrandmastersTryAgain(
                    isNonFatalScenarioRace = false,
                    disableRaceRetries = true,
                    enableFreeRaceRetry = false,
                    freeRetryShown = false,
                    alarmClockPolicySkipped = false,
                    retriesThisRace = 0,
                    raceRetriesRemaining = 0,
                    maxRetriesPerRace = 1,
                ),
            )
        }

        @Test
        fun `stuck free Try Again dialog with failed or ineffective OK tap keeps retry budget bounded and raceRetries non-negative`() {
            // Case 1: OK tap fails across 5 passes while the Try Again dialog remains open.
            var raceRetries = 1
            var retriesThisRace = 0
            repeat(5) {
                val handled =
                    executeGrandmastersTryAgain(
                        action = GrandmastersTryAgainAction.USE_FREE_RETRY,
                        getRaceRetries = { raceRetries },
                        setRaceRetries = { raceRetries = it },
                        getRetriesThisRace = { retriesThisRace },
                        setRetriesThisRace = { retriesThisRace = it },
                        tapFreeRetryOk = { false },
                        tapAlarmClockTryAgain = { false },
                        tapCancel = { false },
                        waitAfterTap = {},
                        isTryAgainStillOpen = { true },
                    )
                assertTrue(handled)
            }
            assertEquals(0, retriesThisRace, "Failed OK tap must not inflate retriesThisRace / race timeout budget")
            assertEquals(1, raceRetries, "Failed OK tap must not decrement raceRetries or drive it negative")

            // Case 2: OK tap returns true, but Try Again dialog stays open on screen.
            repeat(5) {
                executeGrandmastersTryAgain(
                    action = GrandmastersTryAgainAction.USE_FREE_RETRY,
                    getRaceRetries = { raceRetries },
                    setRaceRetries = { raceRetries = it },
                    getRetriesThisRace = { retriesThisRace },
                    setRetriesThisRace = { retriesThisRace = it },
                    tapFreeRetryOk = { true },
                    tapAlarmClockTryAgain = { false },
                    tapCancel = { false },
                    waitAfterTap = {},
                    isTryAgainStillOpen = { true },
                )
            }
            assertEquals(0, retriesThisRace, "Unclosed Try Again dialog must not inflate retriesThisRace")
            assertEquals(1, raceRetries, "Unclosed Try Again dialog must not decrement raceRetries")

            // Case 3: OK tap actually dismisses Try Again; counters update once and raceRetries never goes below 0.
            raceRetries = 0
            executeGrandmastersTryAgain(
                action = GrandmastersTryAgainAction.USE_FREE_RETRY,
                getRaceRetries = { raceRetries },
                setRaceRetries = { raceRetries = it },
                getRetriesThisRace = { retriesThisRace },
                setRetriesThisRace = { retriesThisRace = it },
                tapFreeRetryOk = { true },
                tapAlarmClockTryAgain = { false },
                tapCancel = { false },
                waitAfterTap = {},
                isTryAgainStillOpen = { false },
            )
            assertEquals(1, retriesThisRace)
            assertEquals(0, raceRetries, "raceRetries must clamp at 0 and never go negative")

            // Pin that Grandmasters.handleScenarioTryAgain delegates to executeGrandmastersTryAgain.
            val gmFile =
                run {
                    var dir: File? = File(System.getProperty("user.dir") ?: ".").absoluteFile
                    repeat(8) {
                        val candidate = File(dir, "android/app/src/main/java/com/steve1316/uma_android_automation/bot/campaigns/Grandmasters.kt")
                        if (candidate.isFile) return@run candidate
                        dir = dir?.parentFile
                    }
                    error("Grandmasters.kt not found")
                }
            val tryAgainFn = gmFile.readText().substringAfter("override fun handleScenarioTryAgain(").substringBefore("companion object")
            assertTrue(tryAgainFn.contains("executeGrandmastersTryAgain("), "handleScenarioTryAgain must delegate to executeGrandmastersTryAgain")
        }

        @Test
        fun `Alarm Clock retry counts on tap so slow dialog close never overspends raceRetries or maxRetriesPerRace`() {
            // Budget 1 via raceRetries = 1 (with maxRetriesPerRace = 3): even if the dialog still reads open
            // 0.5 s after the tap, a second pass must cancel instead of issuing a second Alarm Clock tap.
            var raceRetries = 1
            var retriesThisRace = 0
            var alarmClockTaps = 0
            var cancelTaps = 0
            repeat(3) {
                val action =
                    decideGrandmastersTryAgain(
                        isNonFatalScenarioRace = true,
                        disableRaceRetries = false,
                        enableFreeRaceRetry = false,
                        freeRetryShown = false,
                        alarmClockPolicySkipped = false,
                        retriesThisRace = retriesThisRace,
                        raceRetriesRemaining = raceRetries,
                        maxRetriesPerRace = 3,
                    )
                executeGrandmastersTryAgain(
                    action = action,
                    getRaceRetries = { raceRetries },
                    setRaceRetries = { raceRetries = it },
                    getRetriesThisRace = { retriesThisRace },
                    setRetriesThisRace = { retriesThisRace = it },
                    tapFreeRetryOk = { false },
                    tapAlarmClockTryAgain = {
                        alarmClockTaps++
                        true
                    },
                    tapCancel = {
                        cancelTaps++
                        true
                    },
                    waitAfterTap = {},
                    isTryAgainStillOpen = { true },
                )
            }
            assertEquals(1, alarmClockTaps, "Budget of 1 raceRetry must never issue more than 1 Alarm Clock tap")
            assertEquals(2, cancelTaps, "Subsequent passes after budget 1 is spent must cancel")
            assertEquals(0, raceRetries)
            assertEquals(1, retriesThisRace)

            // Budget 1 via maxRetriesPerRace = 1 (with raceRetries = 3): still at most 1 Alarm Clock tap.
            raceRetries = 3
            retriesThisRace = 0
            alarmClockTaps = 0
            cancelTaps = 0
            repeat(3) {
                val action =
                    decideGrandmastersTryAgain(
                        isNonFatalScenarioRace = true,
                        disableRaceRetries = false,
                        enableFreeRaceRetry = false,
                        freeRetryShown = false,
                        alarmClockPolicySkipped = false,
                        retriesThisRace = retriesThisRace,
                        raceRetriesRemaining = raceRetries,
                        maxRetriesPerRace = 1,
                    )
                executeGrandmastersTryAgain(
                    action = action,
                    getRaceRetries = { raceRetries },
                    setRaceRetries = { raceRetries = it },
                    getRetriesThisRace = { retriesThisRace },
                    setRetriesThisRace = { retriesThisRace = it },
                    tapFreeRetryOk = { false },
                    tapAlarmClockTryAgain = {
                        alarmClockTaps++
                        true
                    },
                    tapCancel = {
                        cancelTaps++
                        true
                    },
                    waitAfterTap = {},
                    isTryAgainStillOpen = { true },
                )
            }
            assertEquals(1, alarmClockTaps, "maxRetriesPerRace = 1 must never issue more than 1 Alarm Clock tap")
            assertEquals(2, cancelTaps)
            assertEquals(2, raceRetries)
            assertEquals(1, retriesThisRace)

            // A failed Alarm Clock tap (button missing) must roll back counters and re-persist 0.
            raceRetries = 2
            retriesThisRace = 0
            val missedTapEvents = mutableListOf<String>()
            executeGrandmastersTryAgain(
                action = GrandmastersTryAgainAction.USE_ALARM_CLOCK,
                getRaceRetries = { raceRetries },
                setRaceRetries = { raceRetries = it },
                getRetriesThisRace = { retriesThisRace },
                setRetriesThisRace = { retriesThisRace = it },
                persistRetryCount = {
                    missedTapEvents += "persist:$it"
                    true
                },
                tapFreeRetryOk = { false },
                tapAlarmClockTryAgain = {
                    missedTapEvents += "tap_miss"
                    false
                },
                tapCancel = { false },
                waitAfterTap = {},
                isTryAgainStillOpen = { true },
            )
            assertEquals(2, raceRetries)
            assertEquals(0, retriesThisRace)
            assertEquals(listOf("persist:1", "tap_miss", "persist:0"), missedTapEvents)

            // Order proof: Alarm Clock retry must persist the incremented count STRICTLY BEFORE tapping Try Again.
            raceRetries = 3
            retriesThisRace = 0
            val orderEvents = mutableListOf<String>()
            executeGrandmastersTryAgain(
                action = GrandmastersTryAgainAction.USE_ALARM_CLOCK,
                getRaceRetries = { raceRetries },
                setRaceRetries = { raceRetries = it },
                getRetriesThisRace = { retriesThisRace },
                setRetriesThisRace = { retriesThisRace = it },
                persistRetryCount = {
                    orderEvents += "persist:$it"
                    true
                },
                tapFreeRetryOk = { false },
                tapAlarmClockTryAgain = {
                    orderEvents += "tap"
                    true
                },
                tapCancel = {
                    orderEvents += "cancel"
                    true
                },
                waitAfterTap = {},
                isTryAgainStillOpen = { false },
            )
            assertEquals(listOf("persist:1", "tap"), orderEvents, "Grandmasters Alarm Clock retry must persist before tapping Try Again")
            assertEquals(2, raceRetries)
            assertEquals(1, retriesThisRace)

            // Failed persist proof: if writing the retry count to SQLite fails, decline the retry tap,
            // roll back counters, and tap Cancel so no unpersisted Alarm Clock spend occurs.
            raceRetries = 3
            retriesThisRace = 0
            val failedWriteEvents = mutableListOf<String>()
            executeGrandmastersTryAgain(
                action = GrandmastersTryAgainAction.USE_ALARM_CLOCK,
                getRaceRetries = { raceRetries },
                setRaceRetries = { raceRetries = it },
                getRetriesThisRace = { retriesThisRace },
                setRetriesThisRace = { retriesThisRace = it },
                persistRetryCount = {
                    failedWriteEvents += "persist_fail:$it"
                    false
                },
                tapFreeRetryOk = { false },
                tapAlarmClockTryAgain = {
                    failedWriteEvents += "tap"
                    true
                },
                tapCancel = {
                    failedWriteEvents += "cancel"
                    true
                },
                waitAfterTap = {},
                isTryAgainStillOpen = { false },
            )
            assertEquals(listOf("persist_fail:1", "cancel"), failedWriteEvents, "failed persist must skip Try Again tap and fail closed with Cancel")
            assertEquals(3, raceRetries)
            assertEquals(0, retriesThisRace)
        }
    }

    @Nested
    @DisplayName("Infirmary brightness, special race routing, and Wisdom Acquired dialog")
    inner class TurnSafetyGuards {
        private fun findAssetFile(relativePath: String): File {
            var dir: File? = File(System.getProperty("user.dir") ?: ".").absoluteFile
            repeat(8) {
                val candidate =
                    listOf(
                        File(dir, "android/app/src/main/assets/$relativePath"),
                        File(dir, "app/src/main/assets/$relativePath"),
                        File(dir, "src/main/assets/$relativePath"),
                    ).firstOrNull { it.isFile }
                if (candidate != null) return candidate
                dir = dir?.parentFile
            }
            error("asset not found: $relativePath")
        }

        private fun meanLuminance(png: FixturePng, x0: Int, y0: Int, x1: Int, y1: Int): Double {
            var sum = 0.0
            var count = 0
            for (y in y0 until y1) {
                for (x in x0 until x1) {
                    val argb = png.getRGB(x, y)
                    val r = ((argb ushr 16) and 0xFF) / 255.0
                    val g = ((argb ushr 8) and 0xFF) / 255.0
                    val b = (argb and 0xFF) / 255.0
                    sum += 0.299 * r + 0.587 * g + 0.114 * b
                    count++
                }
            }
            return sum / count
        }

        @Test
        fun `infirmary_grandmasters template has enabled brightness so healthy main screen reads disabled`() {
            val tmpl = findAssetFile("images/components/button/infirmary_grandmasters.png").inputStream().use { FixturePng.read(it) }
            val main = loadFixture("grandmasters", "main_turn_predebut")
            val tmplLum = meanLuminance(tmpl, 0, 0, tmpl.width, tmpl.height)
            val disabledCropLum = meanLuminance(main, 90, 1734, 235, 1770)
            assertTrue(tmplLum >= 0.65, "Enabled infirmary template luminance must be >= 0.65, got $tmplLum")
            assertTrue(
                disabledCropLum < tmplLum - 0.15,
                "Disabled Infirmary crop ($disabledCropLum) must be well below template ($tmplLum) so checkDisabled() returns true",
            )
        }

        @Test
        fun `Wisdom Acquired dialog title never collides with Song Acquired`() {
            assertEquals("Wisdom Acquired!", DialogUtils.matchDialogTitle("Wisdom Acquired!"))
            assertEquals("Wisdom Acquired!", DialogUtils.matchDialogTitle("Wisdom Acquired"))
            assertNotEquals(DialogSongAcquired.title, DialogUtils.matchDialogTitle("Wisdom Acquired!"))
            assertEquals(DialogSongAcquired.title, DialogUtils.matchDialogTitle("Song Acquired"))
        }

        @Test
        fun `Wisdom Acquired stylized dialog resolves through titleFromPixels so getTitle logs no ERROR`() {
            for (name in listOf("wisdom_acquired_blue", "wisdom_acquired_red", "wisdom_acquired_yellow")) {
                val img = loadFixture("grandmasters", name)
                val sampler = SparkPixelSampler { x, y -> img.getRGB(x, y) }
                assertEquals(
                    DialogWisdomAcquired.title,
                    DialogUtils.titleFromPixels(sampler),
                    "expected DialogUtils.titleFromPixels to resolve $name",
                )
                assertEquals(
                    DialogWisdomAcquired.title,
                    DialogUtils.titleOrPixelFallback(readTitle = null, sampler = sampler),
                    "OCR miss on stylized $name must fall back to Wisdom Acquired! title",
                )
            }
            for (other in listOf("absorb_confirm_blue", "try_again_gm_dialog", "complete_career_confirm", "continue_career_gm")) {
                val img = loadFixture("grandmasters", other)
                val sampler = SparkPixelSampler { x, y -> img.getRGB(x, y) }
                assertNull(
                    DialogUtils.titleFromPixels(sampler),
                    "ordinary GM dialog $other must stay null in titleFromPixels",
                )
            }
            val dialogSrc = findSourceFile("android/app/src/main/java/com/steve1316/uma_android_automation/components/Dialog.kt").readText().replace("\r\n", "\n")
            assertTrue(
                dialogSrc.contains("if (logOnMiss && titleFromPixels(bitmap) == null) {"),
                "DialogUtils.readTitle must suppress ERROR log whenever titleFromPixels recognizes the dialog",
            )
        }

        @Test
        fun `Grandmasters overrides mandatory race prep bypass, main screen entry, and dialog handling`() {
            // Special races (GR/WBC/SWBC) show IconRaceDayRibbon and must bypass Campaign.checkMandatoryRacePrepScreen.
            assertEquals(Grandmasters::class.java, Grandmasters::class.java.getDeclaredMethod("checkMandatoryRacePrepScreen").declaringClass)
            // Normal-turn Wisdom absorb must run in onMainScreenEntry (after date/energy updates), not onBeforeMainScreenUpdate.
            assertEquals(Grandmasters::class.java, Grandmasters::class.java.getDeclaredMethod("onMainScreenEntry").declaringClass)
            // Wisdom Acquired! dialog must be handled by Grandmasters.handleDialogs after super.handleDialogs.
            assertEquals(
                Grandmasters::class.java,
                Grandmasters::class.java.getDeclaredMethod("handleDialogs", DialogInterface::class.java, Map::class.java).declaringClass,
            )
        }

        @Test
        fun `Wisdom Acquired dialog returned as Unhandled by super handleDialogs is intercepted without recovery`() {
            var closedDialog: DialogInterface? = null
            val handled =
                resolveGrandmastersDialogResult(DialogHandlerResult.Unhandled(DialogWisdomAcquired)) {
                    closedDialog = it
                }
            assertEquals(DialogHandlerResult.Handled(DialogWisdomAcquired), handled)
            assertEquals(DialogWisdomAcquired, closedDialog)

            // Deferred, NoDialogDetected, and unrelated Unhandled dialogs pass through untouched.
            var called = false
            assertEquals(
                DialogHandlerResult.Deferred(DialogWisdomAcquired),
                resolveGrandmastersDialogResult(DialogHandlerResult.Deferred(DialogWisdomAcquired)) { called = true },
            )
            assertEquals(
                DialogHandlerResult.NoDialogDetected,
                resolveGrandmastersDialogResult(DialogHandlerResult.NoDialogDetected) { called = true },
            )
            assertEquals(
                DialogHandlerResult.Unhandled(DialogTryAgain),
                resolveGrandmastersDialogResult(DialogHandlerResult.Unhandled(DialogTryAgain)) { called = true },
            )
            assertFalse(called)

            // Grandmasters.handleDialogs must delegate to super.handleDialogs first (single getDialog read)
            // instead of calling DialogUtils.getDialog before super and leaking Unhandled(DialogWisdomAcquired).
            val gmSrc = findSourceFile("android/app/src/main/java/com/steve1316/uma_android_automation/bot/campaigns/Grandmasters.kt").readText().replace("\r\n", "\n")
            val handleBlock = gmSrc.substringAfter("override fun handleDialogs(").substringBefore("override fun checkCampaignSpecificConditions(")
            assertTrue(
                handleBlock.contains("resolveGrandmastersDialogResult(super.handleDialogs(dialog, args))"),
                "Grandmasters.handleDialogs must delegate to super.handleDialogs once and intercept Unhandled(wisdom_acquired)",
            )
            assertFalse(
                handleBlock.contains("DialogUtils.getDialog("),
                "Grandmasters.handleDialogs must not run a pre-super DialogUtils.getDialog that causes a double read",
            )
        }

        @Test
        fun `lost special race after a G1 goal race resets grade, fans, and skipped flag so G1Only never spends carats`() {
            // Simulate stale state left behind by Late Dec Arima Kinen (G1 goal race) with a prior declined purchase.
            val state =
                Racing.RaceAttemptState(
                    lastRaceGrade = RaceGrade.G1,
                    lastRaceFans = 30000,
                    bAlarmClockPolicySkippedThisRace = true,
                    retriesThisRace = 2,
                    bRunningGoalRace = true,
                    bRetryingLostGoalRace = true,
                    pendingRaceLine = "Arima Kinen",
                )
            // Before reset, stale G1 would allow G1Only/G1AndFinale/GoalRaces to tap OK on Purchase Alarm Clock.
            assertTrue(Racing.alarmClockPurchaseAllowed("G1Only", state.lastRaceGrade, state.bRetryingLostGoalRace))
            assertTrue(Racing.alarmClockPurchaseAllowed("G1AndFinale", state.lastRaceGrade, state.bRetryingLostGoalRace))
            assertTrue(Racing.alarmClockPurchaseAllowed("GoalRaces", state.lastRaceGrade, state.bRetryingLostGoalRace))

            // After Grandmasters special-race reset, GR/WBC/SWBC carry no G1/Finale/goal grade and never buy Carats under G1Only/G1AndFinale/GoalRaces.
            Racing.resetStateForSpecialRace(state)
            assertNull(state.lastRaceGrade)
            assertEquals(0, state.lastRaceFans)
            assertFalse(state.bAlarmClockPolicySkippedThisRace)
            assertEquals(0, state.retriesThisRace)
            assertFalse(state.bRunningGoalRace)
            assertFalse(state.bRetryingLostGoalRace)
            assertNull(state.pendingRaceLine)
            assertFalse(Racing.alarmClockPurchaseAllowed("G1Only", state.lastRaceGrade, state.bRetryingLostGoalRace))
            assertFalse(Racing.alarmClockPurchaseAllowed("G1AndFinale", state.lastRaceGrade, state.bRetryingLostGoalRace))
            assertFalse(Racing.alarmClockPurchaseAllowed("GoalRaces", state.lastRaceGrade, state.bRetryingLostGoalRace))
            assertFalse(Racing.alarmClockPurchaseAllowed("Never", state.lastRaceGrade, state.bRetryingLostGoalRace))
            assertTrue(Racing.alarmClockPurchaseAllowed("Always", state.lastRaceGrade, state.bRetryingLostGoalRace))
            // A prior race's declined purchase must not block the special race's first allowed Alarm Clock retry.
            assertEquals(
                GrandmastersTryAgainAction.USE_ALARM_CLOCK,
                decideGrandmastersTryAgain(
                    isNonFatalScenarioRace = true,
                    disableRaceRetries = false,
                    enableFreeRaceRetry = false,
                    freeRetryShown = false,
                    alarmClockPolicySkipped = state.bAlarmClockPolicySkippedThisRace,
                    retriesThisRace = state.retriesThisRace,
                    raceRetriesRemaining = 3,
                    maxRetriesPerRace = 1,
                ),
            )
            // Pin that Grandmasters.runSpecialRace resets Racing state before tapping Race and
            // persists special-race / active-attempt state ONLY AFTER Race Details confirmation succeeds.
            val gmFile = findSourceFile("android/app/src/main/java/com/steve1316/uma_android_automation/bot/campaigns/Grandmasters.kt")
            val runSpecial = gmFile.readText().substringAfter("private fun runSpecialRace(").substringBefore("override fun handleScenarioTryAgain(")
            val resetIdx = runSpecial.indexOf("racing.resetForSpecialRace(preserveRetries = preserveRetries)")
            val tapIdx = runSpecial.indexOf("tapMapped(GrandmastersGeometry.SPECIAL_RACE_BUTTON_X")
            val confirmedIdx = runSpecial.indexOf("specialRaceEntryGuard.recordSuccess()")
            val pendingIdx = runSpecial.indexOf("setPendingSpecialRace(true)")
            val beginIdx = runSpecial.indexOf("racing.beginActiveRaceAttempt(runningGoalRace = false, finaleSeason = false, grade = null)")
            assertTrue(resetIdx in 0 until tapIdx, "runSpecialRace must reset Racing state before tapping the special race button")
            assertTrue(confirmedIdx in tapIdx until pendingIdx && pendingIdx < beginIdx, "runSpecialRace must persist pending special race and active attempt only after Race Details confirmation")
            assertTrue(runSpecial.contains("val preserveRetries = inSpecialRace && (restoredSpecialRaceRetries > 0 || racing.retriesThisRace > 0 || racing.bAlarmClockPolicySkippedThisRace)"))

            // Legacy 2-part special-race rows without an explicit retry count must NOT grant active race context.
            val nowMs = 1_700_000_000_000L
            assertFalse(
                specialRaceMarkerCoversRetries(
                    inMemoryPending = false,
                    inMemoryTrainee = "",
                    inMemoryAtMs = 0L,
                    persistedRaw = "1:${nowMs - 60_000L}",
                    currentTrainee = "Oguri_Cap",
                    nowMs = nowMs,
                ),
                "legacy 2-part special-race row lacks a retry count and must not bypass uncovered Try Again fail-closed",
            )
            assertTrue(
                specialRaceMarkerCoversRetries(
                    inMemoryPending = false,
                    inMemoryTrainee = "",
                    inMemoryAtMs = 0L,
                    persistedRaw = "1:${nowMs - 60_000L}:1:Oguri_Cap",
                    currentTrainee = "Oguri_Cap",
                    nowMs = nowMs,
                ),
                "modern 4-part special-race row carries an explicit retry count",
            )

            // Wiring: both init and restorePendingSpecialRaceForResumedCareer must gate hasActiveRaceContext
            // on specialRaceMarkerCoversRetries, and handleScenarioTryAgain must wire persistRetryCount
            // to both persistActiveRaceAttemptProgress and setPendingSpecialRace before tapping.
            val gmText = gmFile.readText().replace("\r\n", "\n")
            val initBlock = gmText.substringAfter("init {").substringBefore("internal fun resetSpecialRaceStateForFreshCareer()")
            assertTrue(
                initBlock.contains("specialRaceMarkerCoversRetries(") &&
                    initBlock.indexOf("specialRaceMarkerCoversRetries(") < initBlock.indexOf("racing.attemptState.hasActiveRaceContext = true"),
                "Grandmasters.init must gate hasActiveRaceContext on specialRaceMarkerCoversRetries",
            )
            val restoreFn = gmText.substringAfter("internal fun restorePendingSpecialRaceForResumedCareer()").substringBefore("private fun setPendingSpecialRace(")
            assertTrue(
                restoreFn.contains("specialRaceMarkerCoversRetries(") &&
                    restoreFn.indexOf("specialRaceMarkerCoversRetries(") < restoreFn.indexOf("racing.attemptState.hasActiveRaceContext = true"),
                "restorePendingSpecialRaceForResumedCareer must gate hasActiveRaceContext on specialRaceMarkerCoversRetries",
            )
            val tryAgainFn = gmText.substringAfter("override fun handleScenarioTryAgain(").substringBefore("companion object {")
            assertTrue(
                tryAgainFn.contains("persistRetryCount = {") &&
                    tryAgainFn.contains("val savedAttempt = racing.persistActiveRaceAttemptProgress()") &&
                    tryAgainFn.contains("if (!savedAttempt)") &&
                    tryAgainFn.contains("setPendingSpecialRace(true, retriesUsed = it)") &&
                    tryAgainFn.contains("savedAttempt && savedSpecial"),
                "handleScenarioTryAgain must wire persistRetryCount to active-attempt and special-race writes before tapping",
            )
        }

        @Test
        fun `repeated failed special race entries trip the clean stop cap and never loop indefinitely`() {
            val guard = SpecialRaceEntryGuard(maxFailures = 4)
            assertFalse(guard.recordFailure())
            assertFalse(guard.recordFailure())
            assertFalse(guard.recordFailure())
            guard.recordSuccess()
            assertEquals(0, guard.consecutiveFailures)
            repeat(3) { assertFalse(guard.recordFailure()) }
            assertTrue(guard.recordFailure(), "4th consecutive failed special race entry must stop cleanly")

            val gmFile = findSourceFile("android/app/src/main/java/com/steve1316/uma_android_automation/bot/campaigns/Grandmasters.kt")
            val runSpecial = gmFile.readText().substringAfter("private fun runSpecialRace(").substringBefore("override fun handleScenarioTryAgain(")
            assertTrue(runSpecial.contains("specialRaceEntryGuard.recordFailure()"), "runSpecialRace must bound failed entries")
            assertTrue(runSpecial.contains("specialRaceEntryGuard.recordSuccess()"), "runSpecialRace must reset guard on entry")
            assertTrue(runSpecial.contains("throw InterruptedException("), "cap overflow must stop cleanly while keeping the career")
            assertFalse(runSpecial.contains("markCareerForceEnded"), "clean stop on special race entry cap must keep the career intact")
        }

        @Test
        fun `special race days enforce Stop Before Finals, Stop at Date, Stop on Mandatory Race, and career observation before tapping Race`() {
            var scenarioChecked = false
            var careerObserved = false
            var turnFlagsReset = false
            var dateUpdated = false

            // 1. Stop Before Finals (e.g., SWBC right after Senior Late Dec turn 72).
            val finalsOutcome =
                evaluateSpecialRacePreChecks(
                    enableStopBeforeFinals = true,
                    enableStopAtDate = false,
                    enableStopOnMandatoryRace = false,
                    isFinaleSeason = false,
                    onCheckScenario = { scenarioChecked = true },
                    onMarkCareerObserved = { careerObserved = true },
                    onResetTurnFlags = { turnFlagsReset = true },
                    onTryUpdateDate = { dateUpdated = true },
                    readDateFresh = { true },
                    onCheckFinalsStop = { fresh -> fresh && shouldStopBeforeFinals(currentDay = 72, initialTurn = 1, dateReadFresh = fresh) },
                    onCheckStopAtDate = { false },
                )
            assertEquals(SpecialRacePreCheckOutcome.STOP_BEFORE_FINALS, finalsOutcome)
            assertTrue(scenarioChecked && careerObserved && turnFlagsReset && dateUpdated)

            // 2. Stop at Date (e.g., Junior Late Dec GR at turn 24).
            val stopAtDateOutcome =
                evaluateSpecialRacePreChecks(
                    enableStopBeforeFinals = false,
                    enableStopAtDate = true,
                    enableStopOnMandatoryRace = false,
                    isFinaleSeason = false,
                    onCheckScenario = {},
                    onMarkCareerObserved = {},
                    onResetTurnFlags = {},
                    onTryUpdateDate = {},
                    readDateFresh = { true },
                    onCheckFinalsStop = { false },
                    onCheckStopAtDate = { fresh -> fresh },
                )
            assertEquals(SpecialRacePreCheckOutcome.STOP_AT_DATE, stopAtDateOutcome)

            // 3. Stop on Mandatory Race.
            val mandatoryStopOutcome =
                evaluateSpecialRacePreChecks(
                    enableStopBeforeFinals = false,
                    enableStopAtDate = false,
                    enableStopOnMandatoryRace = true,
                    isFinaleSeason = false,
                    onCheckScenario = {},
                    onMarkCareerObserved = {},
                    onResetTurnFlags = {},
                    onTryUpdateDate = {},
                    readDateFresh = { false },
                    onCheckFinalsStop = { false },
                    onCheckStopAtDate = { false },
                )
            assertEquals(SpecialRacePreCheckOutcome.STOP_ON_MANDATORY_RACE, mandatoryStopOutcome)

            // 4. Proceeds when no stop setting fires.
            val proceedOutcome =
                evaluateSpecialRacePreChecks(
                    enableStopBeforeFinals = false,
                    enableStopAtDate = false,
                    enableStopOnMandatoryRace = false,
                    isFinaleSeason = false,
                    onCheckScenario = {},
                    onMarkCareerObserved = {},
                    onResetTurnFlags = {},
                    onTryUpdateDate = {},
                    readDateFresh = { true },
                    onCheckFinalsStop = { false },
                    onCheckStopAtDate = { false },
                )
            assertEquals(SpecialRacePreCheckOutcome.PROCEED, proceedOutcome)

            // Pin that Grandmasters.runSpecialRace invokes runSpecialRacePreChecks() before tapping Race.
            val gmFile = findSourceFile("android/app/src/main/java/com/steve1316/uma_android_automation/bot/campaigns/Grandmasters.kt")
            val runSpecial = gmFile.readText().substringAfter("private fun runSpecialRace(").substringBefore("override fun handleScenarioTryAgain(")
            val preCheckIdx = runSpecial.indexOf("runSpecialRacePreChecks()")
            val tapIdx = runSpecial.indexOf("tapMapped(GrandmastersGeometry.SPECIAL_RACE_BUTTON_X")
            assertTrue(preCheckIdx in 0 until tapIdx, "runSpecialRace must run stop pre-checks before tapping the special race button")
        }

        @Test
        fun `special race pre-checks preserve prior exact turn on dateless screens without clobbering exactness`() {
            var ocrUpdateAttempts = 0
            var dateExact = true
            val outcome =
                evaluateSpecialRacePreChecks(
                    enableStopBeforeFinals = false,
                    enableStopAtDate = true,
                    enableStopOnMandatoryRace = false,
                    isFinaleSeason = false,
                    dayAlreadyObserved = true,
                    onCheckScenario = {},
                    onMarkCareerObserved = {},
                    onResetTurnFlags = {},
                    onTryUpdateDate = {
                        ocrUpdateAttempts++
                        dateExact = false
                    },
                    readDateFresh = { specialRaceDateIsFresh(lastUpdateSucceeded = false, dayObserved = true, lastUpdateDayExact = dateExact) },
                    onCheckFinalsStop = { false },
                    onCheckStopAtDate = { fresh -> fresh },
                )
            assertEquals(0, ocrUpdateAttempts, "dateless special race screen must not re-OCR when day was already observed")
            assertTrue(dateExact, "prior exact turn flag must stay intact so queueStopTurn and log text keep the exact turn")
            assertEquals(SpecialRacePreCheckOutcome.STOP_AT_DATE, outcome)

            // An unobserved or inexact prior date never passes as fresh.
            assertFalse(specialRaceDateIsFresh(lastUpdateSucceeded = false, dayObserved = true, lastUpdateDayExact = false))
            assertFalse(specialRaceDateIsFresh(lastUpdateSucceeded = false, dayObserved = false, lastUpdateDayExact = true))
            assertTrue(specialRaceDateIsFresh(lastUpdateSucceeded = true, dayObserved = false, lastUpdateDayExact = false))

            val campaignFile = findSourceFile("android/app/src/main/java/com/steve1316/uma_android_automation/bot/Campaign.kt")
            val preCheckBody = campaignFile.readText().substringAfter("protected fun runSpecialRacePreChecks()").substringBefore("private fun produceGoalSnapshotIfDue(")
            assertTrue(preCheckBody.contains("dayAlreadyObserved = date.dayObserved"))
            assertTrue(preCheckBody.contains("specialRaceDateIsFresh(date.lastUpdateSucceeded, date.dayObserved, date.lastUpdateDayExact)"))
        }

        @Test
        fun `Campaign handleTryAgainDialog invokes handleScenarioTryAgain before disableRaceRetries abort`() {
            var fallbackCalled = false
            val handled =
                dispatchTryAgainWithScenarioHook(DialogHandlerResult.Handled(DialogTryAgain)) {
                    fallbackCalled = true
                    throw IllegalStateException("Standard mandatory-race abort must not run when scenario hook handles Try Again")
                }
            assertEquals(DialogHandlerResult.Handled(DialogTryAgain), handled)
            assertFalse(fallbackCalled)

            val deferred =
                dispatchTryAgainWithScenarioHook(null) {
                    fallbackCalled = true
                    DialogHandlerResult.Handled(DialogTryAgain)
                }
            assertEquals(DialogHandlerResult.Handled(DialogTryAgain), deferred)
            assertTrue(fallbackCalled)

            val campaignFile = findSourceFile("android/app/src/main/java/com/steve1316/uma_android_automation/bot/Campaign.kt")
            val handleTryAgain = campaignFile.readText().substringAfter("private fun handleTryAgainDialog(").substringBefore("open fun onAfterTurnStartUpdates(")
            val dispatchIdx = handleTryAgain.indexOf("dispatchTryAgainWithScenarioHook(handleScenarioTryAgain(dialog, args))")
            val disableIdx = handleTryAgain.indexOf("if (racing.disableRaceRetries)")
            assertTrue(dispatchIdx in 0 until disableIdx, "Campaign.handleTryAgainDialog must wrap standard handling inside dispatchTryAgainWithScenarioHook(handleScenarioTryAgain(dialog, args))")
            assertFalse(handleTryAgain.contains("{ null }"), "Campaign.handleTryAgainDialog must pass the real standard fallback block to dispatchTryAgainWithScenarioHook")
            assertEquals(
                Grandmasters::class.java,
                Grandmasters::class.java.getDeclaredMethod("handleScenarioTryAgain", DialogInterface::class.java, Map::class.java).declaringClass,
                "Grandmasters must override Campaign.handleScenarioTryAgain",
            )
        }

        @Test
        fun `Racing finaleGradeAndFans marks Grandmasters finale race as FINALE with 30000 fans`() {
            assertEquals(RaceGrade.FINALE to 30000, Racing.finaleGradeAndFans(GrandmastersScenario.KEY, isFinaleSeason = true, day = 78))
            assertEquals(RaceGrade.FINALE to 30000, Racing.finaleGradeAndFans(GrandmastersScenario.KEY, isFinaleSeason = true, day = 77))
            assertNull(Racing.finaleGradeAndFans(GrandmastersScenario.KEY, isFinaleSeason = false, day = 72))
            assertEquals(RaceGrade.FINALE to 10000, Racing.finaleGradeAndFans("Trackblazer", isFinaleSeason = true, day = 73))
            assertEquals(RaceGrade.FINALE to 30000, Racing.finaleGradeAndFans("Trackblazer", isFinaleSeason = true, day = 75))
            assertNull(Racing.finaleGradeAndFans("URA Finale", isFinaleSeason = true, day = 78))

            val racingFile = findSourceFile("android/app/src/main/java/com/steve1316/uma_android_automation/bot/Racing.kt")
            val mandatoryFn = racingFile.readText().substringAfter("private fun handleMandatoryRace(").substringBefore("private fun handleExtraRace(")
            assertTrue(mandatoryFn.contains("finaleGradeAndFans(game.scenario, campaign.date.bIsFinaleSeason, campaign.date.day)"))
        }

        @Test
        fun `non-Grandmasters scenarios only look up ButtonRecreation once`() {
            for (scenario in listOf("URA Finale", "Unity Cup", "Trackblazer", "Grand Concert", "")) {
                assertEquals(listOf(ButtonRecreation), recreationButtonsForScenario(scenario), "unexpected buttons for $scenario")
            }
            assertEquals(
                listOf(ButtonRecreationGrandmasters, ButtonRecreation),
                recreationButtonsForScenario(GrandmastersScenario.KEY),
            )

            // Non-GM scenarios must not double-check or double-click ButtonRecreation through a fallback branch.
            val campaignSrc = findSourceFile("android/app/src/main/java/com/steve1316/uma_android_automation/bot/Campaign.kt").readText()
            assertFalse(campaignSrc.contains("recreationButton.check("), "Campaign must iterate recreationButtons instead of checking recreationButton + ButtonRecreation")
            assertFalse(campaignSrc.contains("recreationButton.click("), "Campaign must iterate recreationButtons instead of clicking recreationButton + ButtonRecreation")
            assertTrue(campaignSrc.contains("recreationButtons.any { it.check("))
            assertTrue(campaignSrc.contains("recreationButtons.none { it.click("))
            assertTrue(campaignSrc.contains("recreationButtons.any { it.click("))
        }

        @Test
        fun `post-absorb close helper closes reopened Active Insight Tree and handles non-reopen cleanly on training and race days`() {
            // Case 1: Banner plays on poll 1, Active Insight Tree reopens on poll 2 -> closes once and returns.
            var initialWaits = 0
            var pollWaits = 0
            var closeTaps = 0
            var treeChecks = 0
            val closedOutcome =
                closeInsightTreeAfterAbsorb(
                    initialWait = { initialWaits++ },
                    pollWait = { pollWaits++ },
                    isInsightTreeOpen = {
                        treeChecks++
                        treeChecks == 2
                    },
                    isMainOrRaceDayVisible = { false },
                    tapCloseTree = { closeTaps++ },
                )
            assertEquals(PostAbsorbTreeCloseOutcome.CLOSED_REOPENED_TREE, closedOutcome)
            assertEquals(1, initialWaits)
            assertEquals(1, pollWaits)
            assertEquals(1, closeTaps, "reopened Active Insight Tree must be closed")

            // Case 2: First Close tap is absorbed by animation (tree still open) -> retries Close once.
            var retryCloseTaps = 0
            val retriedOutcome =
                closeInsightTreeAfterAbsorb(
                    initialWait = {},
                    pollWait = {},
                    isInsightTreeOpen = { retryCloseTaps < 2 },
                    isMainOrRaceDayVisible = { false },
                    tapCloseTree = { retryCloseTaps++ },
                )
            assertEquals(PostAbsorbTreeCloseOutcome.CLOSED_REOPENED_TREE, retriedOutcome)
            assertEquals(2, retryCloseTaps, "must retry Close once if tree remains open after first tap")

            // Case 3: Tree does not reopen (main or race-day screen is already visible) -> returns early without tapping Close.
            var nonReopenPolls = 0
            var nonReopenCloses = 0
            val noReopenOutcome =
                closeInsightTreeAfterAbsorb(
                    initialWait = {},
                    pollWait = { nonReopenPolls++ },
                    isInsightTreeOpen = { false },
                    isMainOrRaceDayVisible = { true },
                    tapCloseTree = { nonReopenCloses++ },
                )
            assertEquals(PostAbsorbTreeCloseOutcome.DID_NOT_REOPEN, noReopenOutcome)
            assertEquals(0, nonReopenPolls, "must exit immediately when main or race-day screen is visible")
            assertEquals(0, nonReopenCloses, "must never tap Close blindly when the tree did not reopen")

            // Case 4: Neither tree nor main screen appears within poll budget -> exits cleanly without tapping Close.
            var timeoutPolls = 0
            var timeoutCloses = 0
            val timeoutOutcome =
                closeInsightTreeAfterAbsorb(
                    initialWait = {},
                    pollWait = { timeoutPolls++ },
                    isInsightTreeOpen = { false },
                    isMainOrRaceDayVisible = { false },
                    tapCloseTree = { timeoutCloses++ },
                    maxPolls = 4,
                )
            assertEquals(PostAbsorbTreeCloseOutcome.TIMED_OUT, timeoutOutcome)
            assertEquals(3, timeoutPolls)
            assertEquals(0, timeoutCloses)

            // Case 5: Tree stays open even after two Close taps -> reports TIMED_OUT instead of CLOSED_REOPENED_TREE.
            var stuckCloseTaps = 0
            val stuckOpenOutcome =
                closeInsightTreeAfterAbsorb(
                    initialWait = {},
                    pollWait = {},
                    isInsightTreeOpen = { true },
                    isMainOrRaceDayVisible = { false },
                    tapCloseTree = { stuckCloseTaps++ },
                )
            assertEquals(PostAbsorbTreeCloseOutcome.TIMED_OUT, stuckOpenOutcome, "tree still open after two Close taps must report TIMED_OUT")
            assertEquals(2, stuckCloseTaps, "must attempt Close twice before reporting TIMED_OUT")

            // Wiring: both training-day (onMainScreenEntry) and race-day (maybeAbsorbWisdomOnRaceDay) paths
            // route through absorbFromOpenInsightTree(), which calls closeInsightTreeAfterAbsorb() after confirmation.
            val gmSrc = findSourceFile("android/app/src/main/java/com/steve1316/uma_android_automation/bot/campaigns/Grandmasters.kt").readText().replace("\r\n", "\n")
            val trainingEntry = gmSrc.substringAfter("override fun onMainScreenEntry()").substringBefore("override fun handleRaceEvents(")
            assertTrue(
                trainingEntry.indexOf("absorbFromOpenInsightTree()") in 0 until trainingEntry.indexOf("trainee.updateEnergy"),
                "training-day absorb must close the reopened tree inside absorbFromOpenInsightTree() before reading energy/mood",
            )
            val raceDayAbsorb = gmSrc.substringAfter("private fun maybeAbsorbWisdomOnRaceDay()").substringBefore("private fun absorbFromOpenInsightTree()")
            assertEquals(
                2,
                Regex("absorbFromOpenInsightTree\\(\\)").findAll(raceDayAbsorb).count(),
                "both race-day absorb branches (peek and predicted) must go through absorbFromOpenInsightTree()",
            )
            val absorbFn = gmSrc.substringAfter("private fun absorbFromOpenInsightTree(): Boolean").substringBefore("private fun closeInsightTree(")
            val confirmTapIdx = absorbFn.indexOf("ABSORB_CONFIRM_ACCEPT_X")
            val closeCallIdx = absorbFn.indexOf("closeInsightTreeAfterAbsorb(")
            val timedOutReturnIdx = absorbFn.indexOf("PostAbsorbTreeCloseOutcome.TIMED_OUT ->")
            val returnTrueIdx = absorbFn.indexOf("return true")
            assertTrue(confirmTapIdx in 0 until closeCallIdx, "must poll and close the reopened Insight Tree after confirming absorb")
            assertTrue(closeCallIdx < returnTrueIdx, "must close the reopened Insight Tree before returning true")
            assertTrue(
                timedOutReturnIdx in closeCallIdx until returnTrueIdx &&
                    absorbFn.substring(timedOutReturnIdx, returnTrueIdx).contains("return false"),
                "TIMED_OUT must return false so callers do not read energy/mood over an unclosed modal",
            )
            assertTrue(absorbFn.contains("grandmastersInsightTreePresent("), "must probe for reopened Active Insight Tree")
            val visibility = absorbFn.substringAfter("isMainOrRaceDayVisible = {").substringBefore("tapCloseTree = {")
            assertTrue(
                visibility.contains("val frameBmp = game.imageUtils.getSourceBitmap()") &&
                    visibility.contains("checkMainScreen(frameBmp)") &&
                    visibility.contains("checkMandatoryRacePrepScreen(frameBmp)") &&
                    visibility.contains("frame.visible"),
                "must stop polling early when the same frame shows Main or Mandatory Race Prep",
            )
        }

        @Test
        fun `inSpecialRace stays armed across an interrupted special race and survives queue Start and process death`() {
            // Interrupted after Race Details entry (e.g. stall restart): stays true for resumed Try Again.
            assertTrue(resolveSpecialRaceFlagAfterExit(entered = true, completed = false))
            // Completed cleanly or never entered Race Details: clears to false.
            assertFalse(resolveSpecialRaceFlagAfterExit(entered = true, completed = true))
            assertFalse(resolveSpecialRaceFlagAfterExit(entered = false, completed = false))

            // Real queue Start order: cold-start probe builds Game(careerInFlight=false, careerLaunched=false)
            // before the resumed run builds Game(careerInFlight=true, careerLaunched=false). The probe must NOT
            // wipe pendingSpecialRace, and a process death restores it from persisted queueState.
            val t0 = 1_000_000L
            val persisted = encodePendingSpecialRace(active = true, nowMs = t0)
            assertTrue(parsePendingSpecialRaceState(persisted, nowMs = t0 + 60_000L).active)
            assertFalse(parsePendingSpecialRaceState(persisted, nowMs = t0 + Grandmasters.SPECIAL_RACE_PENDING_MAX_AGE_MS + 1L).active)
            assertFalse(parsePendingSpecialRaceState(encodePendingSpecialRace(active = false, nowMs = t0), nowMs = t0).active)
            assertFalse(parsePendingSpecialRaceState(null, nowMs = t0).active)

            // Step 1: cold-start probe in a fresh process (inMemoryPending = false, persisted = active).
            val (probeInSpecial, pendingAfterProbe, _) =
                applySpecialRaceStateOnInit(
                    careerInFlight = false,
                    careerLaunched = false,
                    inMemoryPending = false,
                    inMemoryRetries = 0,
                    persistedRaw = persisted,
                    currentTrainee = "",
                    nowMs = t0 + 10_000L,
                )
            assertFalse(probeInSpecial, "cold-start probe itself is not in a special race")
            assertTrue(pendingAfterProbe, "cold-start probe must NOT clear the pending special-race flag")

            // Step 2: real resumed Game(careerInFlight=true) on the same Start restores inSpecialRace = true.
            val (resumedInSpecial, pendingAfterResume, _) =
                applySpecialRaceStateOnInit(
                    careerInFlight = true,
                    careerLaunched = false,
                    inMemoryPending = pendingAfterProbe,
                    inMemoryRetries = 0,
                    persistedRaw = persisted,
                    currentTrainee = "",
                    nowMs = t0 + 15_000L,
                )
            assertTrue(resumedInSpecial, "resumed Game after cold-start probe and process death must restore inSpecialRace = true")
            assertTrue(pendingAfterResume)

            // Step 3: a newly launched career clears any stale pending flag.
            val (freshLaunchInSpecial, pendingAfterFreshLaunch, _) =
                applySpecialRaceStateOnInit(
                    careerInFlight = false,
                    careerLaunched = true,
                    inMemoryPending = true,
                    inMemoryRetries = 0,
                    persistedRaw = persisted,
                    currentTrainee = "",
                    nowMs = t0 + 20_000L,
                )
            assertFalse(freshLaunchInSpecial)
            assertFalse(pendingAfterFreshLaunch, "a freshly launched career clears any stale special-race flag")

            // Wiring: Campaign.process routes standalone races through overridable handleStandaloneRace(),
            // Grandmasters init never clears pendingSpecialRace on !inSpecialRace (only on game.careerLaunched),
            // and onMainScreenEntry / handleRaceEvents / completion all clear both inSpecialRace and persisted state.
            val campaignSrc = findSourceFile("android/app/src/main/java/com/steve1316/uma_android_automation/bot/Campaign.kt").readText()
            assertTrue(campaignSrc.contains("protected open fun handleStandaloneRace(): Boolean = racing.handleStandaloneRace()"))
            val gmSrc = findSourceFile("android/app/src/main/java/com/steve1316/uma_android_automation/bot/campaigns/Grandmasters.kt").readText().replace("\r\n", "\n")
            val initBlock = gmSrc.substringAfter("init {").substringBefore("private fun setPendingSpecialRace")
            assertFalse(initBlock.contains("if (!inSpecialRace)"), "init must never wipe pendingSpecialRace on a cold-start probe Game")
            assertTrue(initBlock.contains("applySpecialRaceStateOnInit("), "init must delegate directly to applySpecialRaceStateOnInit")
            assertTrue(initBlock.contains("StartModule.queueStateValue(game.myContext, SPECIAL_RACE_PENDING_KEY)"))
            assertTrue(initBlock.contains("if (game.careerLaunched) {\n            setPendingSpecialRace(pendingAfterInit, retriesUsed = 0)"))
            assertTrue(gmSrc.contains("inSpecialRace = resolveSpecialRaceFlagAfterExit(entered = entered, completed = completed)"))
            // Failed runRaceWithRetries or failed finalizeRaceResults must keep inSpecialRace armed,
            // skip post-race Next/Close taps, and return false to Campaign.process().
            assertTrue(specialRaceRunCompleted(raceCompleted = true, resultsFinalized = true))
            assertFalse(specialRaceRunCompleted(raceCompleted = true, resultsFinalized = false))
            assertFalse(specialRaceRunCompleted(raceCompleted = false, resultsFinalized = false))
            assertTrue(resolveSpecialRaceFlagAfterExit(entered = true, completed = specialRaceRunCompleted(true, false)))
            val runSpecialBody = gmSrc.substringAfter("private fun runSpecialRace(").substringBefore("override fun handleScenarioTryAgain(")
            val finalizeIdx = runSpecialBody.indexOf("val resultsFinalized = if (raceCompleted) racing.finalizeRaceResults(isExtra = false) else false")
            val completedIdx = runSpecialBody.indexOf("completed = specialRaceRunCompleted(raceCompleted = raceCompleted, resultsFinalized = resultsFinalized)")
            val failReturnIdx = runSpecialBody.indexOf("if (!completed) {")
            val postLoopIdx = runSpecialBody.indexOf("for (step in 1..4) {")
            assertTrue(
                finalizeIdx in 0 until completedIdx &&
                    completedIdx < failReturnIdx &&
                    failReturnIdx < postLoopIdx,
                "runSpecialRace must check finalizeRaceResults and return false before post-race Next/Close taps on failure",
            )
            assertTrue(runSpecialBody.substring(failReturnIdx, postLoopIdx).contains("return false"))
            assertTrue(gmSrc.contains("override fun handleStandaloneRace(): Boolean"))
            val mainEntry = gmSrc.substringAfter("override fun onMainScreenEntry()").substringBefore("override fun handleRaceEvents")
            assertTrue(mainEntry.contains("inSpecialRace = false") && mainEntry.contains("setPendingSpecialRace(false)"), "main-screen entry clears special-race flag")
            val raceEvents = gmSrc.substringAfter("override fun handleRaceEvents(").substringBefore("override fun handleStandaloneRace")
            assertTrue(raceEvents.contains("inSpecialRace = false") && raceEvents.contains("setPendingSpecialRace(false)"), "standard race entry clears special-race flag")
        }

        @Test
        fun `special-race retry count and trainee identity survive process death and never leak across trainees`() {
            val t0 = 2_000_000L
            val persisted = encodePendingSpecialRace(active = true, nowMs = t0, retriesUsed = 1, trainee = "Oguri_Cap")

            // Same trainee after process death (inMemoryPending = false, inMemoryRetries = 0): restores both flag and retriesUsed = 1.
            val parsedSame = parsePendingSpecialRaceState(persisted, nowMs = t0 + 30_000L, currentTrainee = "Oguri_Cap")
            assertTrue(parsedSame.active)
            assertEquals(1, parsedSame.retriesUsed)
            assertEquals("Oguri_Cap", parsedSame.trainee)

            // Cold-start probe followed by resumed Game in a fresh process keeps retriesUsed = 1 intact.
            val (probeFlag, probePending, probeRetries) =
                applySpecialRaceStateOnInit(
                    careerInFlight = false,
                    careerLaunched = false,
                    inMemoryPending = false,
                    inMemoryRetries = 0,
                    persistedRaw = persisted,
                    currentTrainee = "Oguri_Cap",
                    nowMs = t0 + 40_000L,
                )
            assertFalse(probeFlag)
            assertTrue(probePending)
            assertEquals(1, probeRetries)

            val (resumedFlag, resumedPending, resumedRetries) =
                applySpecialRaceStateOnInit(
                    careerInFlight = true,
                    careerLaunched = false,
                    inMemoryPending = false,
                    inMemoryRetries = 0,
                    persistedRaw = persisted,
                    currentTrainee = "Oguri_Cap",
                    nowMs = t0 + 45_000L,
                )
            assertTrue(resumedFlag)
            assertTrue(resumedPending)
            assertEquals(1, resumedRetries)

            // With maxRetriesPerRace = 1 and retries restored across process death, Try Again must decline.
            val postCrashDecision =
                decideGrandmastersTryAgain(
                    isNonFatalScenarioRace = true,
                    disableRaceRetries = false,
                    enableFreeRaceRetry = false,
                    freeRetryShown = false,
                    alarmClockPolicySkipped = false,
                    retriesThisRace = resumedRetries,
                    raceRetriesRemaining = 3,
                    maxRetriesPerRace = 1,
                )
            assertEquals(GrandmastersTryAgainAction.CANCEL_AND_CONTINUE, postCrashDecision)

            // Different trainee (cross-process or same-process) rejects the stale special-race marker and retries.
            val parsedOther = parsePendingSpecialRaceState(persisted, nowMs = t0 + 45_000L, currentTrainee = "Gold_Ship")
            assertFalse(parsedOther.active, "different trainee must not inherit a stale special-race marker")
            assertEquals(0, parsedOther.retriesUsed)
            val (otherFlag, otherPending, otherRetries) =
                applySpecialRaceStateOnInit(
                    careerInFlight = true,
                    careerLaunched = false,
                    inMemoryPending = true,
                    inMemoryRetries = 1,
                    inMemoryTrainee = "Oguri_Cap",
                    persistedRaw = persisted,
                    currentTrainee = "Gold_Ship",
                    nowMs = t0 + 45_000L,
                )
            assertFalse(otherFlag, "same-process trainee switch must not inherit a different trainee's special-race marker")
            assertFalse(otherPending)
            assertEquals(0, otherRetries)

            // Legacy `"1:<atMs>"` format remains backward-compatible with retriesUsed = 0.
            val legacy = parsePendingSpecialRaceState("1:$t0", nowMs = t0 + 10_000L, currentTrainee = "Oguri_Cap")
            assertTrue(legacy.active)
            assertEquals(0, legacy.retriesUsed)

            // Freshly launched career clears both flag and retry count.
            val (launchFlag, launchPending, launchRetries) =
                applySpecialRaceStateOnInit(
                    careerInFlight = false,
                    careerLaunched = true,
                    inMemoryPending = true,
                    inMemoryRetries = 1,
                    inMemoryTrainee = "Oguri_Cap",
                    persistedRaw = persisted,
                    currentTrainee = "Oguri_Cap",
                    nowMs = t0 + 50_000L,
                )
            assertFalse(launchFlag)
            assertFalse(launchPending)
            assertEquals(0, launchRetries)

            // Wiring: handleStandaloneRace seeds racing.retriesThisRace from restoredSpecialRaceRetries,
            // init restores racing.retriesThisRace immediately before any dialog can run,
            // and handleScenarioTryAgain persists updated retriesThisRace and keeps preserveRetries armed.
            val gmSrc = findSourceFile("android/app/src/main/java/com/steve1316/uma_android_automation/bot/campaigns/Grandmasters.kt").readText().replace("\r\n", "\n")
            val initBlock = gmSrc.substringAfter("init {").substringBefore("private fun setPendingSpecialRace")
            assertTrue(
                initBlock.contains("if (restoredInSpecial && restoredSpecialRaceRetries > 0) {\n            racing.retriesThisRace = maxOf(racing.retriesThisRace, restoredSpecialRaceRetries)\n            racing.resetForSpecialRace(preserveRetries = true)\n        }"),
                "init must restore racing.retriesThisRace and preserveRetries immediately before tryHandleAllDialogs can run on an open Try Again dialog",
            )
            val standalone = gmSrc.substringAfter("override fun handleStandaloneRace(): Boolean").substringBefore("private fun maybeAbsorbWisdomOnRaceDay")
            assertTrue(standalone.contains("if (restoredSpecialRaceRetries > racing.retriesThisRace)"))
            assertTrue(standalone.contains("racing.retriesThisRace = restoredSpecialRaceRetries"))
            val tryAgainBlock = gmSrc.substringAfter("override fun handleScenarioTryAgain(").substringBefore("companion object")
            assertTrue(tryAgainBlock.contains("setPendingSpecialRace(true, retriesUsed = it)"))
            assertTrue(tryAgainBlock.contains("racing.resetForSpecialRace(preserveRetries = true)"))
        }

        @Test
        fun `outfit preset, base preset, and no-preset tokens match across both restart and same-process queue retry`() {
            val t0 = 3_000_000L

            // 1. Outfit preset: appliedPresetTrainee has "[Peak Blue] Biwa Hayahide", OCR trainee.name has "Biwa_Hayahide".
            val outfitWriteToken = specialRaceTraineeToken("[Peak Blue] Biwa Hayahide", "", ocrTraineeName = "Biwa_Hayahide")
            val outfitInitToken = specialRaceTraineeToken("[Peak Blue] Biwa Hayahide", "", ocrTraineeName = "")
            assertEquals("Biwa_Hayahide", outfitWriteToken)
            assertEquals(outfitWriteToken, outfitInitToken)
            val outfitPersisted = encodePendingSpecialRace(active = true, nowMs = t0, retriesUsed = 1, trainee = outfitWriteToken)
            // After process restart (in-memory cleared, persisted only):
            val (outfitRestartFlag, outfitRestartPending, outfitRestartRetries) =
                applySpecialRaceStateOnInit(
                    careerInFlight = true,
                    careerLaunched = false,
                    inMemoryPending = false,
                    inMemoryRetries = 0,
                    inMemoryTrainee = "",
                    persistedRaw = outfitPersisted,
                    currentTrainee = outfitInitToken,
                    nowMs = t0 + 30_000L,
                )
            assertTrue(outfitRestartFlag, "outfit preset special race must survive restart")
            assertTrue(outfitRestartPending)
            assertEquals(1, outfitRestartRetries)
            // Same-process queue retry (in-memory carries token even without persisted row):
            val (outfitRetryFlag, _, outfitRetryRetries) =
                applySpecialRaceStateOnInit(
                    careerInFlight = true,
                    careerLaunched = false,
                    inMemoryPending = true,
                    inMemoryRetries = 1,
                    inMemoryTrainee = outfitWriteToken,
                    persistedRaw = null,
                    currentTrainee = outfitInitToken,
                    nowMs = t0 + 30_000L,
                )
            assertTrue(outfitRetryFlag, "outfit preset special race must survive same-process queue retry")
            assertEquals(1, outfitRetryRetries)
            // Legacy saved "[Peak_Blue]_Biwa_Hayahide" token also matches normalized init token:
            val (legacyOutfitFlag, _, legacyOutfitRetries) =
                applySpecialRaceStateOnInit(
                    careerInFlight = true,
                    careerLaunched = false,
                    inMemoryPending = true,
                    inMemoryRetries = 1,
                    inMemoryTrainee = "[Peak_Blue]_Biwa_Hayahide",
                    persistedRaw = encodePendingSpecialRace(active = true, nowMs = t0, retriesUsed = 1, trainee = "[Peak_Blue]_Biwa_Hayahide"),
                    currentTrainee = "[Peak Blue] Biwa Hayahide",
                    nowMs = t0 + 30_000L,
                )
            assertTrue(legacyOutfitFlag)
            assertEquals(1, legacyOutfitRetries)

            // 2. Base-card preset:
            val baseWrite = specialRaceTraineeToken("Biwa Hayahide", "", ocrTraineeName = "Biwa_Hayahide")
            val baseInit = specialRaceTraineeToken("Biwa Hayahide", "", ocrTraineeName = "")
            assertEquals(baseWrite, baseInit)
            val (baseFlag, _, baseRetries) =
                applySpecialRaceStateOnInit(
                    careerInFlight = true,
                    careerLaunched = false,
                    inMemoryPending = true,
                    inMemoryRetries = 1,
                    inMemoryTrainee = baseWrite,
                    persistedRaw = encodePendingSpecialRace(active = true, nowMs = t0, retriesUsed = 1, trainee = baseWrite),
                    currentTrainee = baseInit,
                    nowMs = t0 + 30_000L,
                )
            assertTrue(baseFlag)
            assertEquals(1, baseRetries)

            // 3. No preset with custom profile AND no preset with blank default profile:
            val customWrite = specialRaceTraineeToken("", "GM_Runs", ocrTraineeName = "Biwa_Hayahide")
            val customInit = specialRaceTraineeToken("", "GM_Runs", ocrTraineeName = "")
            assertEquals("GM_Runs", customWrite)
            assertEquals(customWrite, customInit)
            val (customFlag, _, customRetries) =
                applySpecialRaceStateOnInit(
                    careerInFlight = true,
                    careerLaunched = false,
                    inMemoryPending = true,
                    inMemoryRetries = 1,
                    inMemoryTrainee = customWrite,
                    persistedRaw = encodePendingSpecialRace(active = true, nowMs = t0, retriesUsed = 1, trainee = customWrite),
                    currentTrainee = customInit,
                    nowMs = t0 + 30_000L,
                )
            assertTrue(customFlag)
            assertEquals(1, customRetries)

            val noPresetWrite = specialRaceTraineeToken("", "", ocrTraineeName = "Biwa_Hayahide")
            val noPresetInit = specialRaceTraineeToken("", "", ocrTraineeName = "")
            assertEquals("Biwa_Hayahide", noPresetWrite)
            assertEquals("", noPresetInit)
            val (noPresetFlag, _, noPresetRetries) =
                applySpecialRaceStateOnInit(
                    careerInFlight = true,
                    careerLaunched = false,
                    inMemoryPending = true,
                    inMemoryRetries = 1,
                    inMemoryTrainee = noPresetWrite,
                    persistedRaw = encodePendingSpecialRace(active = true, nowMs = t0, retriesUsed = 1, trainee = noPresetWrite),
                    currentTrainee = noPresetInit,
                    nowMs = t0 + 30_000L,
                )
            assertTrue(noPresetFlag)
            assertEquals(1, noPresetRetries)

            // 4. Restart directly onto an open Try Again dialog after 1 retry already spent:
            // init restores retriesThisRace = 1 before tryHandleAllDialogs() runs, so Try Again declines.
            assertEquals(
                GrandmastersTryAgainAction.CANCEL_AND_CONTINUE,
                decideGrandmastersTryAgain(
                    isNonFatalScenarioRace = outfitRestartFlag,
                    disableRaceRetries = false,
                    enableFreeRaceRetry = true,
                    freeRetryShown = true,
                    alarmClockPolicySkipped = false,
                    retriesThisRace = outfitRestartRetries,
                    raceRetriesRemaining = 3,
                    maxRetriesPerRace = 1,
                ),
                "restarting on an open Try Again dialog after 1 retry already spent must not allow a second retry",
            )
            // Both write and init sides in Grandmasters.kt must use specialRaceTraineeToken.
            val gmSrc = findSourceFile("android/app/src/main/java/com/steve1316/uma_android_automation/bot/campaigns/Grandmasters.kt").readText().replace("\r\n", "\n")
            val writeFn = gmSrc.substringAfter("private fun currentSpecialRaceTraineeToken()").substringBefore("init {")
            val initFn = gmSrc.substringAfter("init {").substringBefore("private fun setPendingSpecialRace")
            assertTrue(writeFn.contains("specialRaceTraineeToken("), "write side must use specialRaceTraineeToken")
            assertTrue(initFn.contains("specialRaceTraineeToken("), "init side must use specialRaceTraineeToken")

            // 5. Cold-launched career (careerInFlight = true, careerLaunched = true) must never restore inSpecialRace,
            //    and Game.start() must clear live Grandmasters instance fields when navigation launches a fresh career.
            val (coldLaunchedFlag, coldLaunchedPending, coldLaunchedRetries) =
                applySpecialRaceStateOnInit(
                    careerInFlight = true,
                    careerLaunched = true,
                    inMemoryPending = true,
                    inMemoryRetries = 1,
                    inMemoryTrainee = outfitWriteToken,
                    persistedRaw = outfitPersisted,
                    currentTrainee = outfitInitToken,
                    nowMs = t0 + 30_000L,
                )
            assertFalse(coldLaunchedFlag, "a freshly launched career must never inherit inSpecialRace even when careerInFlight is true")
            assertFalse(coldLaunchedPending)
            assertEquals(0, coldLaunchedRetries)

            // 6. Startup on an open Try Again dialog (single-run or queue) must classify as ACTIVE_TRAINING_MENU
            //    via ButtonTryAgain so navigation hands off to Grandmasters instead of failing UNKNOWN, and
            //    Game.start() must restore pending special-race state on resumed non-launched runs (enableRunQueue = false).
            val tryAgainFixture = loadFixture("grandmasters", "try_again_gm_dialog")
            val tryAgainTemplate =
                findSourceFile("android/app/src/main/assets/images/${ButtonTryAgain.template.path}.png")
                    .inputStream()
                    .use { FixturePng.read(it) }
            val matchScore = bestBottomHalfNcc(tryAgainFixture, tryAgainTemplate)
            assertTrue(matchScore >= 0.85, "expected ButtonTryAgain match on try_again_gm_dialog.png, got $matchScore")
            val nonTryAgainFixture = loadFixture("grandmasters", "main_turn_predebut")
            val negScore = bestBottomHalfNcc(nonTryAgainFixture, tryAgainTemplate)
            assertTrue(negScore < 0.7, "ButtonTryAgain must not false-match main_turn_predebut.png, got $negScore")
            assertTrue(
                CareerLaunchNavigator.isPositiveCareerSignalState(CareerLaunchNavigator.LaunchScreenState.ACTIVE_TRAINING_MENU),
                "ACTIVE_TRAINING_MENU from open Try Again counts as a positive career signal",
            )

            val navSrc = findSourceFile("android/app/src/main/java/com/steve1316/uma_android_automation/CareerLaunchNavigator.kt").readText().replace("\r\n", "\n")
            val activeMenuDetect = navSrc.substringAfter("ButtonTraining.check(iu, sourceBitmap = bitmap) ||").substringBefore("return LaunchScreenState.ACTIVE_TRAINING_MENU")
            assertTrue(
                activeMenuDetect.contains("ButtonTryAgain.check(iu, sourceBitmap = bitmap)"),
                "CareerLaunchNavigator must classify an open Try Again dialog as ACTIVE_TRAINING_MENU so startup hands it to Campaign/Grandmasters",
            )
            assertTrue(
                activeMenuDetect.contains("ButtonChangeRunningStyle.check(iu, sourceBitmap = bitmap)") &&
                    activeMenuDetect.contains("ButtonViewResults.check(iu, sourceBitmap = bitmap)"),
                "CareerLaunchNavigator must classify race paddock screens as ACTIVE_TRAINING_MENU for direct standalone handoff",
            )
            val viewResultsTemplate =
                findSourceFile("android/app/src/main/assets/images/${ButtonViewResults.template.path}.png")
                    .inputStream()
                    .use { FixturePng.read(it) }
            for (paddockName in listOf("paddock_gr_unlocked", "paddock_wbc_locked", "paddock_swbc_locked", "paddock_gm_locked")) {
                val paddockScore = bestBottomHalfNcc(loadFixture("grandmasters", paddockName), viewResultsTemplate)
                assertTrue(paddockScore >= 0.80, "ButtonViewResults must match $paddockName.png (>= 0.80), got $paddockScore")
            }
            assertTrue(
                bestBottomHalfNcc(nonTryAgainFixture, viewResultsTemplate) < 0.60,
                "ButtonViewResults must stay negative on main_turn_predebut.png",
            )
            val campaignSrcForRacing = findSourceFile("android/app/src/main/java/com/steve1316/uma_android_automation/bot/Campaign.kt").readText().replace("\r\n", "\n")
            val checkRacingBody = campaignSrcForRacing.substringAfter("open fun checkRacingScreen(): Boolean {").substringBefore("open fun checkEndScreen(): Boolean {")
            assertTrue(
                checkRacingBody.contains("ButtonChangeRunningStyle.check(game.imageUtils) || ButtonViewResults.check(game.imageUtils)"),
                "Campaign.checkRacingScreen must accept both Change Running Style and View Results paddock anchors",
            )

            val gameSrc = findSourceFile("android/app/src/main/java/com/steve1316/uma_android_automation/bot/Game.kt").readText().replace("\r\n", "\n")
            val launchResetBlock = gameSrc.substringAfter("if (navResult.careerLaunched) {").substringBefore("if (navResult.scenarioPicked")
            assertTrue(
                launchResetBlock.contains("(task as? Grandmasters)?.resetSpecialRaceStateForFreshCareer()"),
                "Game.start must clear live Grandmasters special-race instance fields when navigation launches a fresh career",
            )
            val preTaskStart = gameSrc.substringAfter("RunConfigSnapshot.armFromSettings(").substringBefore("val taskResult: TaskResult = task.start(")
            assertTrue(
                preTaskStart.contains("if (!careerLaunched) {\n                (task as? Grandmasters)?.restorePendingSpecialRaceForResumedCareer()\n            }"),
                "Game.start must restore pending special-race state before task.start() when entering a resumed non-launched career (including queue-disabled single runs)",
            )

            // 7. Cold restart directly on the Grandmasters finale Try Again dialog (before any main-screen
            //    date read, so date.dayObserved == false and date.bIsFinaleSeason == false) restores
            //    bRunningFinaleRace = true from ActiveRaceAttemptRecord, keeping the loss non-fatal
            //    under disableRaceRetries = true (CANCEL_AND_CONTINUE, no MANDATORY_RACE_LOST / throw)
            //    and capping retries at maxRetriesPerRace when retriesThisRace == 1.
            val finaleRec =
                Racing.Companion.ActiveRaceAttemptRecord(
                    scenario = "Grandmasters",
                    trainee = "seiun sky",
                    turn = 78,
                    retriesThisRace = 0,
                    alarmClockSkipped = false,
                    runningGoalRace = true,
                    finaleSeason = true,
                    raceGrade = RaceGrade.FINALE,
                    atMs = t0,
                )
            val restoredFinale =
                Racing.matchingActiveRaceAttemptRecord(
                    inMemory = null,
                    persistedRaw = Racing.encodeActiveRaceAttemptRecord(finaleRec),
                    scenario = "Grandmasters",
                    currentTrainee = "Seiun Sky",
                    nowMs = t0 + 45_000L,
                )
            assertTrue(restoredFinale?.finaleSeason == true)
            assertEquals(RaceGrade.FINALE, restoredFinale?.raceGrade)
            assertEquals(
                GrandmastersTryAgainAction.CANCEL_AND_CONTINUE,
                decideGrandmastersTryAgain(
                    isNonFatalScenarioRace = restoredFinale!!.finaleSeason,
                    disableRaceRetries = true,
                    enableFreeRaceRetry = false,
                    freeRetryShown = false,
                    alarmClockPolicySkipped = restoredFinale.alarmClockSkipped,
                    retriesThisRace = restoredFinale.retriesThisRace,
                    raceRetriesRemaining = 3,
                    maxRetriesPerRace = 1,
                ),
                "restarted Grandmasters finale with disableRaceRetries=true must cancel cleanly as non-fatal instead of force-ending",
            )
            val tryAgainHook = gmSrc.substringAfter("override fun handleScenarioTryAgain(").substringBefore("companion object {")
            assertTrue(
                tryAgainHook.contains("val nonFatalRace = inSpecialRace || racing.bRunningFinaleRace || (date.bIsFinaleSeason && racing.hasActiveRaceContext)"),
                "Grandmasters Try Again hook must recognize restored finale races before the first date read while requiring active race context for date-based finale detection",
            )

            // 8. In-memory special-race marker obeys the same 24h expiry window as the persisted marker.
            val (expiredMemFlag, _, expiredMemRetries) =
                applySpecialRaceStateOnInit(
                    careerInFlight = true,
                    careerLaunched = false,
                    inMemoryPending = true,
                    inMemoryRetries = 1,
                    inMemoryTrainee = "seiun sky",
                    persistedRaw = "",
                    currentTrainee = "Seiun Sky",
                    nowMs = t0 + Grandmasters.SPECIAL_RACE_PENDING_MAX_AGE_MS + 1L,
                    inMemoryAtMs = t0,
                )
            assertFalse(expiredMemFlag, "expired >24h in-memory special-race marker must not restore")
            assertEquals(0, expiredMemRetries)
        }

        private fun bestBottomHalfNcc(screen: FixturePng, template: FixturePng): Double {
            fun luma(img: FixturePng): DoubleArray {
                val out = DoubleArray(img.width * img.height)
                for (y in 0 until img.height) {
                    for (x in 0 until img.width) {
                        val c = img.getRGB(x, y)
                        out[y * img.width + x] = (((c ushr 16) and 0xFF) * 299 + ((c ushr 8) and 0xFF) * 587 + (c and 0xFF) * 114) / 1000.0
                    }
                }
                return out
            }
            val t = luma(template)
            val tw = template.width
            val th = template.height
            var tMean = 0.0
            for (v in t) tMean += v
            tMean /= t.size
            var tDenom = 0.0
            val tZero = DoubleArray(t.size) { i -> (t[i] - tMean).also { tDenom += it * it } }
            val s = luma(screen)
            val sw = screen.width
            val yStart = screen.height / 2
            var best = -1.0
            for (y in yStart..(screen.height - th) step 4) {
                for (x in 0..(sw - tw) step 4) {
                    var sum = 0.0
                    for (ty in 0 until th) {
                        val row = (y + ty) * sw + x
                        for (tx in 0 until tw) sum += s[row + tx]
                    }
                    val sMean = sum / t.size
                    var num = 0.0
                    var sDenom = 0.0
                    for (ty in 0 until th) {
                        val sRow = (y + ty) * sw + x
                        val tRow = ty * tw
                        for (tx in 0 until tw) {
                            val d = s[sRow + tx] - sMean
                            num += d * tZero[tRow + tx]
                            sDenom += d * d
                        }
                    }
                    val score = if (sDenom > 0.0 && tDenom > 0.0) num / kotlin.math.sqrt(sDenom * tDenom) else 0.0
                    if (score > best) best = score
                }
            }
            return best
        }

        @Test
        fun `resumed special race preserves retriesThisRace so retry cap cannot be exceeded by one`() {
            val state =
                Racing.RaceAttemptState(
                    lastRaceGrade = RaceGrade.G1,
                    lastRaceFans = 30_000,
                    bAlarmClockPolicySkippedThisRace = true,
                    retriesThisRace = 1,
                    bRunningGoalRace = true,
                    bRetryingLostGoalRace = true,
                    pendingRaceLine = "stale",
                )
            // Resumed special race clears stale grade/fans/goal flags while keeping retriesThisRace
            // and bAlarmClockPolicySkippedThisRace so a declined purchase does not re-open on restart.
            Racing.resetStateForSpecialRace(state, preserveRetries = true)
            assertEquals(1, state.retriesThisRace, "resumed special race must keep retriesThisRace so maxRetriesPerRace is not exceeded")
            assertNull(state.lastRaceGrade)
            assertEquals(0, state.lastRaceFans)
            assertFalse(state.bRunningGoalRace)
            assertTrue(state.bAlarmClockPolicySkippedThisRace, "resumed special race must preserve alarmClockSkipped across paddock resume")

            // With maxRetriesPerRace = 1 and retriesThisRace preserved at 1, Try Again must decline.
            val decision =
                decideGrandmastersTryAgain(
                    isNonFatalScenarioRace = true,
                    disableRaceRetries = false,
                    enableFreeRaceRetry = false,
                    freeRetryShown = false,
                    alarmClockPolicySkipped = false,
                    retriesThisRace = state.retriesThisRace,
                    raceRetriesRemaining = 3,
                    maxRetriesPerRace = 1,
                )
            assertEquals(GrandmastersTryAgainAction.CANCEL_AND_CONTINUE, decision)

            // Fresh special race resets retriesThisRace and alarmClockSkipped.
            Racing.resetStateForSpecialRace(state, preserveRetries = false)
            assertEquals(0, state.retriesThisRace)
            assertFalse(state.bAlarmClockPolicySkippedThisRace)

            // Wiring: Grandmasters.handleStandaloneRace passes preserveRetries = true and runRaceWithRetries honors it.
            val gmSrc = findSourceFile("android/app/src/main/java/com/steve1316/uma_android_automation/bot/campaigns/Grandmasters.kt").readText().replace("\r\n", "\n")
            val standalone = gmSrc.substringAfter("override fun handleStandaloneRace(): Boolean").substringBefore("private fun maybeAbsorbWisdomOnRaceDay")
            assertTrue(standalone.contains("racing.resetForSpecialRace(preserveRetries = true)"))
            val racingSrc = findSourceFile("android/app/src/main/java/com/steve1316/uma_android_automation/bot/Racing.kt").readText().replace("\r\n", "\n")
            val runLoop = racingSrc.substringAfter("fun runRaceWithRetries(): Boolean {").substringBefore("private fun tapRaceDayButton(")
            assertTrue(runLoop.contains("val preserveRetries = preserveRetriesOnNextStandaloneRun.also { preserveRetriesOnNextStandaloneRun = false }"))
            assertTrue(runLoop.contains("if (!preserveRetries) {\n            retriesThisRace = 0\n        }"))
        }

        @Test
        fun `Grandmasters runs the injury check on finale turns 73 to 77 instead of skipping for finals`() {
            for (day in 73..77) {
                assertFalse(
                    Grandmasters.shouldSkipInjuryCheckForDay(day),
                    "Grandmasters turn $day has an Infirmary and must run the injury check",
                )
            }
            assertTrue(
                Grandmasters.shouldSkipInjuryCheckForDay(78),
                "Grandmasters turn 78 is the finale race day with no Infirmary",
            )

            val campaignSrc = findSourceFile("android/app/src/main/java/com/steve1316/uma_android_automation/bot/Campaign.kt").readText()
            assertTrue(campaignSrc.contains("protected open fun shouldSkipInjuryCheckForFinals(): Boolean = checkFinals()"))
            val injuryBlock =
                campaignSrc
                    .substringAfter("val skipInjuryForFinals = shouldSkipInjuryCheckForFinals()")
                    .substringBefore("if (hasInjury) {")
            assertTrue(injuryBlock.contains("if (skipInjuryForFinals) {") && injuryBlock.contains("checkInjury(sourceBitmap)"))

            val gmSrc = findSourceFile("android/app/src/main/java/com/steve1316/uma_android_automation/bot/campaigns/Grandmasters.kt").readText().replace("\r\n", "\n")
            assertTrue(gmSrc.contains("override fun shouldSkipInjuryCheckForFinals(): Boolean = shouldSkipInjuryCheckForDay(date.day)"))
        }

        @Test
        fun `Grandmasters captures finale races and wins in career-end telemetry`() {
            val gmSrc = findSourceFile("android/app/src/main/java/com/steve1316/uma_android_automation/bot/campaigns/Grandmasters.kt").readText().replace("\r\n", "\n")
            assertTrue(
                gmSrc.contains("override val capturesFinaleWins: Boolean = true"),
                "Grandmasters must enable capturesFinaleWins so finaleRaces and finaleWins are recorded at career end",
            )
            val racingSrc = findSourceFile("android/app/src/main/java/com/steve1316/uma_android_automation/bot/Racing.kt").readText()
            assertTrue(
                racingSrc.contains("if (lastRaceGrade == RaceGrade.FINALE && campaign.capturesFinaleWins)") &&
                    racingSrc.contains("campaign.noteFinaleRaceResult(wonFinaleRace)"),
                "finalizeRaceResults must record finale races and wins when capturesFinaleWins is enabled",
            )
            // Verify career-end record classification for a won and lost single-race Grandmasters finale.
            val gmOutcome = classifyCareerOutcome(TaskResultCode.TASK_RESULT_COMPLETE, careerForceEnded = false)
            assertEquals("COMPLETED", gmOutcome)
            assertEquals("WIN", classifyCareerQuality(gmOutcome, finaleRaces = 1, finaleWins = 1))
            assertEquals("FINALE_LOST", classifyCareerQuality(gmOutcome, finaleRaces = 1, finaleWins = 0))
        }

        @Test
        fun `Grandmasters goddess choice title match requires OCR confidence at or above minimumConfidence`() {
            assertFalse(
                TrainingEvent.isGrandmastersGoddessTitleMatch(
                    eventTitle = "Those Who Ran Before",
                    confidence = 0.79,
                    minimumConfidence = 0.80,
                ),
                "sub-threshold OCR match must not trigger goddess choice by title alone",
            )
            assertTrue(
                TrainingEvent.isGrandmastersGoddessTitleMatch(
                    eventTitle = "Those Who Ran Before",
                    confidence = 0.80,
                    minimumConfidence = 0.80,
                ),
                "title match at the confidence floor must pass",
            )
            assertFalse(
                TrainingEvent.isGrandmastersGoddessTitleMatch(
                    eventTitle = "Another Three-Option Event",
                    confidence = 1.0,
                    minimumConfidence = 0.80,
                ),
            )
            val eventSrc = findSourceFile("android/app/src/main/java/com/steve1316/uma_android_automation/bot/TrainingEvent.kt").readText().replace("\r\n", "\n")
            assertTrue(
                eventSrc.contains("isGrandmastersGoddessTitleMatch(eventTitle, confidence, trainingEventRecognizer.minimumConfidence)"),
                "isGrandmastersGoddessChoiceEvent must check confidence against trainingEventRecognizer.minimumConfidence",
            )
            assertTrue(
                eventSrc.contains("isGrandmastersGoddessChoiceEvent(eventTitle, confidence)"),
                "handleTrainingEvent must pass the recognizer confidence into isGrandmastersGoddessChoiceEvent",
            )
        }

        @Test
        fun `repeated post-entry special race failures yield to unknown-screen recovery instead of looping`() {
            val guard = RaceScreenAbortGuard()
            assertFalse(guard.isExhausted())
            assertFalse(guard.recordAbort(), "first post-entry special race abort still allows one retry")
            assertTrue(guard.recordAbort(), "second consecutive abort exhausts the guard so Campaign recovery escalates")
            guard.syncRestartAttempts(1)
            assertFalse(guard.isExhausted(), "game restart grants one bounded post-restart retry")
            assertTrue(guard.recordAbort(), "failing again after restart returns to recovery escalation")
            guard.syncRestartAttempts(0)
            guard.syncRestartAttempts(1)
            assertTrue(guard.isExhausted(), "post-restart retry stays bounded to one across restart-counter resets")
            guard.reset()
            assertFalse(guard.isExhausted())

            val gmSrc = findSourceFile("android/app/src/main/java/com/steve1316/uma_android_automation/bot/campaigns/Grandmasters.kt").readText().replace("\r\n", "\n")
            val checkSpecific = gmSrc.substringAfter("override fun checkCampaignSpecificConditions(): Boolean {").substringBefore("override fun onMainScreenEntry()")
            assertTrue(checkSpecific.contains("specialRaceRunAbortGuard.syncRestartAttempts(gameRestartAttemptsThisEpisode)"))
            assertTrue(checkSpecific.contains("if (specialRaceRunAbortGuard.isExhausted())"))
            val runSpecial = gmSrc.substringAfter("private fun runSpecialRace(").substringBefore("override fun handleScenarioTryAgain(")
            val failBlock = runSpecial.substringAfter("if (!completed) {").substringBefore("return false")
            assertTrue(failBlock.contains("specialRaceRunAbortGuard.recordAbort()"), "failed post-entry special race must advance specialRaceRunAbortGuard")
            assertTrue(runSpecial.contains("resetRaceScreenAbortGuards()"), "completed special race must reset abort guards")
        }

        @Test
        fun `Campaign handleDialogs suppresses Unknown dialog warning when Grandmasters claims Wisdom Acquired`() {
            val campaignSrc = findSourceFile("android/app/src/main/java/com/steve1316/uma_android_automation/bot/Campaign.kt").readText().replace("\r\n", "\n")
            val elseBlock = campaignSrc.substringAfter("else -> {\n                if (!isScenarioHandledDialog(result.dialog.name)) {").substringBefore("return DialogHandlerResult.Unhandled(result.dialog)")
            assertTrue(elseBlock.contains("Unknown dialog"), "unknown-dialog warning must be gated behind !isScenarioHandledDialog(result.dialog.name)")
            assertTrue(campaignSrc.contains("protected open fun isScenarioHandledDialog(name: String): Boolean = false"))
            val gmSrc = findSourceFile("android/app/src/main/java/com/steve1316/uma_android_automation/bot/campaigns/Grandmasters.kt").readText().replace("\r\n", "\n")
            assertTrue(gmSrc.contains("override fun isScenarioHandledDialog(name: String): Boolean = name == DialogWisdomAcquired.name"))
        }

        private fun findSourceFile(relativePath: String): File {
            var dir: File? = File(System.getProperty("user.dir") ?: ".").absoluteFile
            repeat(8) {
                val candidate = File(dir, relativePath)
                if (candidate.isFile) return candidate
                dir = dir?.parentFile
            }
            error("source not found: $relativePath")
        }
    }
}
